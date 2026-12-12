package de.skillshield.io.office;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Strenger Leser fuer ZIP-Archive aus dem Arbeitsspeicher (datei-import-stufe1 T-4, OF-1 a, D-27; AK-20 bis AK-26).
 * Er benutzt nur {@link Inflater} und {@link CRC32} des JDK, keinen Archiv-Strom und keine Archiv-Datei, und entpackt
 * nie auf die Platte. Jeder Fehler ist ein {@link DateiAbgelehnt} mit festem Wert; Namen, Inhalt und Meldungen des
 * JDK werden nie weitergereicht (D-27).
 *
 * <p><b>Regeln</b> (die erste verletzte Regel gewinnt; die Reihenfolge steht im Plan, Kap. 6.2):
 * <ol>
 * <li>Anfang {@code D0 CF 11 E0 A1 B1 1A E1} (alte Binaerkennung, auch passwortgeschuetzte Dateien): M-8. Kein
 * lokaler Kopf {@code PK 03 04} am Anfang, kein Endsatz im letzten Teil der Datei: M-7.</li>
 * <li>Der Endsatz {@code PK 05 06} steht am Ende, die Kommentarlaenge passt genau bis zum Dateiende, das Verzeichnis
 * endet unmittelbar vor ihm; Daten hinter dem Ende, eine Scheibennummer ungleich null, eine ZIP64-Marke: M-11. Mehr als
 * {@value #MAX_EINTRAEGE} Eintraege: M-10.</li>
 * <li>Je Verzeichniseintrag: Verschluesselungsbit oder AES-Zusatzfeld: M-8; Methode nur 0 und 8, sonst M-11; Name nur
 * druckbares ASCII ohne Rueckwaertsschraegstrich, Doppelpunkt und NUL, ohne fuehrenden Schraegstrich, ohne leeres,
 * {@code .}- oder {@code ..}-Segment (also auch kein Verzeichniseintrag), ohne Doppelung (Gross-/Kleinschreibung
 * zaehlt nicht): M-11.</li>
 * <li>Der lokale Kopf jedes Eintrags stimmt mit dem Verzeichnis ueberein (Name, Methode, Flags, CRC, Groessen, bei
 * gesetztem Bit 3 mit dem Datenbeschreiber); die Eintraege belegen den Bereich vor dem Verzeichnis lueckenlos und
 * ohne Ueberlappung (kein Eintrag nur im Kopf, nur im Verzeichnis oder versteckt dazwischen): M-11.</li>
 * <li>Entpacken mit {@code Inflater(true)}: gezaehlt wird am Ausgang des Inflaters, nie nach Kopfangaben; mehr als
 * {@value #MAX_ENTPACKT_EINTRAG} Byte je Eintrag oder {@value #MAX_ENTPACKT_GESAMT} Byte gesamt: M-10, nach
 * hoechstens Grenze plus einem Byte. Ein entpackter Teil, der mit {@code PK 03 04} oder {@code PK 05 06} beginnt: M-10.
 * Beschaedigter Datenstrom, falsche Groesse oder falsche CRC-32-Pruefsumme: M-7.</li>
 * </ol>
 *
 * <p>Zusatzfelder und Eintragskommentare des Verzeichnisses werden gelesen, auf Aufbau geprueft und nie
 * weitergegeben; die Ausgabe schreibt {@link ZipSchreiber} ohne sie (AK-32). Bekannte Grenze G-21: ZIP64,
 * Verzeichniseintraege und Namen mit Nicht-ASCII-Zeichen werden abgelehnt.
 */
public final class ZipLeser {

    /** Hoechstzahl der Eintraege (D-5, M-10). */
    public static final int MAX_EINTRAEGE = 300;

    /** Hoechstzahl entpackter Byte je Eintrag (D-5, M-10). */
    public static final int MAX_ENTPACKT_EINTRAG = 16_777_216;

    /** Hoechstzahl entpackter Byte ueber alle Eintraege (D-5, M-10). */
    public static final int MAX_ENTPACKT_GESAMT = 33_554_432;

    private static final int MAX_NAME = 255;
    /** Kennung des lokalen Kopfes (geteilt mit {@link ZipSchreiber}). */
    static final int SIG_LOKAL = 0x04034B50;
    /** Kennung eines Verzeichniseintrags. */
    static final int SIG_VERZEICHNIS = 0x02014B50;
    /** Kennung des Endsatzes. */
    static final int SIG_ENDE = 0x06054B50;
    private static final int SIG_ZIP64_ORT = 0x07064B50;
    private static final int SIG_BESCHREIBER = 0x08074B50;
    /** Laenge des lokalen Kopfes ohne Name und Zusatzfeld. */
    static final int LOKAL_KOPF_LAENGE = 30;
    /** Laenge eines Verzeichniseintrags ohne Name, Zusatzfeld und Kommentar. */
    static final int VERZEICHNIS_EINTRAG_LAENGE = 46;
    /** Laenge des Endsatzes ohne Kommentar. */
    static final int ENDSATZ_LAENGE = 22;
    /** Laengster Archivkommentar. */
    private static final int MAX_KOMMENTAR = 65_535;
    private static final int FLAG_VERSCHLUESSELT = 1;
    private static final int FLAG_STARK = 1 << 6;
    private static final int FLAG_MASKIERT = 1 << 13;
    private static final int FLAG_BESCHREIBER = 8;
    /** Methode: gespeichert. */
    static final int METHODE_GESPEICHERT = 0;
    /** Methode: Deflate. */
    static final int METHODE_DEFLATE = 8;
    private static final int METHODE_AES = 99;
    /** Versionsangabe, die der Schreiber setzt (2.0). */
    static final int VERSION = 20;
    private static final long ZIP64_MARKE = 0xFFFFFFFFL;
    private static final int ZIP64_MARKE_16 = 0xFFFF;
    private static final int FELD_ZIP64 = 0x0001;
    private static final int FELD_AES = 0x9901;
    private static final int PUFFER = 65_536;

    private ZipLeser() {
    }

    /** Ein entpackter Teil. {@code toString()} nennt weder Namen noch Inhalt. */
    public record Teil(String name, byte[] daten) {
        @Override
        public String toString() {
            return "Teil[" + daten.length + " Byte]";
        }
    }

    /** Zwischenwerte eines Verzeichniseintrags. */
    private static final class Eintrag {
        byte[] nameBytes;
        int flags;
        int methode;
        long crc;
        long cSize;
        long uSize;
        int kopfOffset;
        int regionEnde;
    }

    /**
     * Liest das Archiv vollstaendig.
     *
     * @param archiv die Bytes der Datei
     * @return die Teile in der Reihenfolge des Verzeichnisses
     * @throws DateiAbgelehnt M-7, M-8, M-10 oder M-11
     */
    public static List<Teil> lesen(byte[] archiv) throws DateiAbgelehnt {
        return lesen(archiv, new long[1]);
    }

    /** Wie {@link #lesen(byte[])}; {@code gezaehlt[0]} erhaelt die Zahl der insgesamt entpackten Byte (Messung). */
    static List<Teil> lesen(byte[] archiv, long[] gezaehlt) throws DateiAbgelehnt {
        gezaehlt[0] = 0;
        try {
            return lesenIntern(archiv, gezaehlt);
        } catch (RuntimeException e) {
            // S-3: jeder uebersehene Randfall gilt als unzulaessiger Aufbau, nie als eigener Fehlertext
            throw new DateiAbgelehnt(Ablehnung.ARCHIVAUFBAU);
        }
    }

    private static List<Teil> lesenIntern(byte[] a, long[] gezaehlt) throws DateiAbgelehnt {
        pruefeKennung(a);
        int ende = endsatzPosition(a);
        int disk = u16(a, ende + 4);
        int verzeichnisDisk = u16(a, ende + 6);
        int zahl = u16(a, ende + 8);
        int zahlGesamt = u16(a, ende + 10);
        long verzeichnisGroesse = u32(a, ende + 12);
        long verzeichnisStart = u32(a, ende + 16);
        if (disk != 0 || verzeichnisDisk != 0) {
            throw aufbau();
        }
        boolean zip64Ort = ende >= 20 && u32(a, ende - 20) == (SIG_ZIP64_ORT & ZIP64_MARKE);
        if (zip64Ort || zahl == ZIP64_MARKE_16 || zahlGesamt == ZIP64_MARKE_16 || verzeichnisGroesse == ZIP64_MARKE
                || verzeichnisStart == ZIP64_MARKE || zahl != zahlGesamt) {
            throw aufbau();
        }
        if (zahl > MAX_EINTRAEGE) {
            throw new DateiAbgelehnt(Ablehnung.ARCHIVGRENZEN);
        }
        if (verzeichnisStart + verzeichnisGroesse != ende) {
            throw aufbau();
        }
        int verzeichnis = (int) verzeichnisStart;
        Eintrag[] eintraege = new Eintrag[zahl];
        Set<String> namen = new HashSet<>();
        int pos = verzeichnis;
        for (int i = 0; i < zahl; i++) {
            Eintrag e = new Eintrag();
            pos = verzeichnisEintrag(a, pos, ende, e);
            String klein = kleinSchreibung(e.nameBytes);
            if (!namen.add(klein)) {
                throw aufbau();
            }
            eintraege[i] = e;
        }
        if (pos != ende) {
            throw aufbau();
        }
        int[] kopfDatenStart = new int[zahl];
        for (int i = 0; i < zahl; i++) {
            kopfDatenStart[i] = lokalerKopf(a, eintraege[i], verzeichnis);
        }
        pruefeLueckenlos(eintraege, verzeichnis);
        List<Teil> teile = new ArrayList<>(zahl);
        for (int i = 0; i < zahl; i++) {
            Eintrag e = eintraege[i];
            byte[] daten = entpacken(a, kopfDatenStart[i], e, gezaehlt);
            teile.add(new Teil(new String(e.nameBytes, StandardCharsets.US_ASCII), daten));
        }
        return teile;
    }

    // ------------------------------------------------------------------ Kennung und Endsatz

    private static DateiAbgelehnt aufbau() {
        return new DateiAbgelehnt(Ablehnung.ARCHIVAUFBAU);
    }

    private static void pruefeKennung(byte[] a) throws DateiAbgelehnt {
        byte[] alt = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
        if (a.length >= alt.length && Arrays.equals(Arrays.copyOf(a, alt.length), alt)) {
            throw new DateiAbgelehnt(Ablehnung.GESCHUETZT);
        }
        if (a.length < ENDSATZ_LAENGE || a[0] != 'P' || a[1] != 'K' || a[2] != 3 || a[3] != 4) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
    }

    private static int endsatzPosition(byte[] a) throws DateiAbgelehnt {
        int kleinste = Math.max(0, a.length - ENDSATZ_LAENGE - MAX_KOMMENTAR);
        for (int i = a.length - ENDSATZ_LAENGE; i >= kleinste; i--) {
            if (u32(a, i) == (SIG_ENDE & ZIP64_MARKE)) {
                int kommentar = u16(a, i + 20);
                if (i + ENDSATZ_LAENGE + kommentar != a.length) {
                    throw aufbau();
                }
                return i;
            }
        }
        throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
    }

    // ------------------------------------------------------------------ Verzeichnis

    private static int verzeichnisEintrag(byte[] a, int pos, int ende, Eintrag e) throws DateiAbgelehnt {
        if (pos < 0 || pos + VERZEICHNIS_EINTRAG_LAENGE > ende || u32(a, pos) != (SIG_VERZEICHNIS & ZIP64_MARKE)) {
            throw aufbau();
        }
        e.flags = u16(a, pos + 8);
        e.methode = u16(a, pos + 10);
        e.crc = u32(a, pos + 16);
        e.cSize = u32(a, pos + 20);
        e.uSize = u32(a, pos + 24);
        int nameLaenge = u16(a, pos + 28);
        int extraLaenge = u16(a, pos + 30);
        int kommentarLaenge = u16(a, pos + 32);
        int scheibe = u16(a, pos + 34);
        long kopf = u32(a, pos + 42);
        long naechster = (long) pos + VERZEICHNIS_EINTRAG_LAENGE + nameLaenge + extraLaenge + kommentarLaenge;
        if (naechster > ende) {
            throw aufbau();
        }
        // M-8 vor allem anderen: verschluesselt (Bit 0, starke Verschluesselung Bit 6, maskierte Koepfe Bit 13)
        if ((e.flags & (FLAG_VERSCHLUESSELT | FLAG_STARK | FLAG_MASKIERT)) != 0) {
            throw new DateiAbgelehnt(Ablehnung.GESCHUETZT);
        }
        pruefeZusatzfelder(a, pos + VERZEICHNIS_EINTRAG_LAENGE + nameLaenge, extraLaenge);
        if (e.methode == METHODE_AES) {
            throw new DateiAbgelehnt(Ablehnung.GESCHUETZT);
        }
        if (e.methode != METHODE_GESPEICHERT && e.methode != METHODE_DEFLATE) {
            throw aufbau();
        }
        if (scheibe != 0 || e.cSize == ZIP64_MARKE || e.uSize == ZIP64_MARKE || kopf == ZIP64_MARKE) {
            throw aufbau();
        }
        e.nameBytes = Arrays.copyOfRange(a, pos + VERZEICHNIS_EINTRAG_LAENGE,
                pos + VERZEICHNIS_EINTRAG_LAENGE + nameLaenge);
        if (!nameZulaessig(e.nameBytes)) {
            throw aufbau();
        }
        if (e.cSize > ende || kopf >= ende) {
            throw aufbau();
        }
        e.kopfOffset = (int) kopf;
        return (int) naechster;
    }

    /** Prueft den Aufbau der Zusatzfelder; AES-Feld ist M-8, ZIP64-Feld und kaputter Aufbau sind M-11. */
    private static void pruefeZusatzfelder(byte[] a, int start, int laenge) throws DateiAbgelehnt {
        int off = 0;
        while (off < laenge) {
            if (off + 4 > laenge) {
                throw aufbau();
            }
            int id = u16(a, start + off);
            int feld = u16(a, start + off + 2);
            if (off + 4 + feld > laenge) {
                throw aufbau();
            }
            if (id == FELD_AES) {
                throw new DateiAbgelehnt(Ablehnung.GESCHUETZT);
            }
            if (id == FELD_ZIP64) {
                throw aufbau();
            }
            off += 4 + feld;
        }
    }

    /** Ob der Name ein zulaessiger Teilname ist (nur druckbares ASCII, keine Sonderzeichen, keine leeren Segmente). */
    static boolean nameZulaessig(byte[] name) {
        if (name.length == 0 || name.length > MAX_NAME || name[0] == '/') {
            return false;
        }
        int segmentStart = 0;
        for (int i = 0; i <= name.length; i++) {
            boolean ende = i == name.length;
            if (!ende) {
                int b = name[i];
                if (b < 0x20 || b > 0x7E || b == '\\' || b == ':') {
                    return false;
                }
            }
            if (ende || name[i] == '/') {
                int laenge = i - segmentStart;
                if (laenge == 0) {
                    return false;
                }
                boolean punkt = name[segmentStart] == '.';
                if (punkt && (laenge == 1 || laenge == 2 && name[segmentStart + 1] == '.')) {
                    return false;
                }
                segmentStart = i + 1;
            }
        }
        return true;
    }

    private static String kleinSchreibung(byte[] name) {
        char[] c = new char[name.length];
        for (int i = 0; i < name.length; i++) {
            int b = name[i];
            c[i] = (char) (b >= 'A' && b <= 'Z' ? b + 32 : b);
        }
        return new String(c);
    }

    // ------------------------------------------------------------------ lokale Koepfe

    /** Prueft den lokalen Kopf gegen das Verzeichnis; liefert den Beginn der Daten und setzt das Ende des Bereichs. */
    private static int lokalerKopf(byte[] a, Eintrag e, int verzeichnis) throws DateiAbgelehnt {
        int p = e.kopfOffset;
        if ((long) p + LOKAL_KOPF_LAENGE > verzeichnis || u32(a, p) != (SIG_LOKAL & ZIP64_MARKE)) {
            throw aufbau();
        }
        int flags = u16(a, p + 6);
        int methode = u16(a, p + 8);
        long crc = u32(a, p + 14);
        long cSize = u32(a, p + 18);
        long uSize = u32(a, p + 22);
        int nameLaenge = u16(a, p + 26);
        int extraLaenge = u16(a, p + 28);
        long datenStart = (long) p + LOKAL_KOPF_LAENGE + nameLaenge + extraLaenge;
        if (datenStart > verzeichnis) {
            throw aufbau();
        }
        if (nameLaenge != e.nameBytes.length
                || !Arrays.equals(Arrays.copyOfRange(a, p + LOKAL_KOPF_LAENGE, p + LOKAL_KOPF_LAENGE + nameLaenge),
                        e.nameBytes)) {
            throw aufbau();
        }
        pruefeZusatzfelder(a, p + LOKAL_KOPF_LAENGE + nameLaenge, extraLaenge);
        if (flags != e.flags || methode != e.methode) {
            throw aufbau();
        }
        boolean beschreiber = (e.flags & FLAG_BESCHREIBER) != 0;
        if (beschreiber) {
            if (!passt(crc, e.crc) || !passt(cSize, e.cSize) || !passt(uSize, e.uSize)) {
                throw aufbau();
            }
        } else if (crc != e.crc || cSize != e.cSize || uSize != e.uSize) {
            throw aufbau();
        }
        long datenEnde = datenStart + e.cSize;
        if (datenEnde > verzeichnis) {
            throw aufbau();
        }
        long regionEnde = datenEnde;
        if (beschreiber) {
            regionEnde = beschreiberEnde(a, (int) datenEnde, verzeichnis, e);
        }
        e.regionEnde = (int) regionEnde;
        return (int) datenStart;
    }

    /** Im Kopf darf bei gesetztem Bit 3 der Wert 0 stehen; sonst muss er dem Verzeichnis gleichen. */
    private static boolean passt(long kopf, long verzeichnis) {
        return kopf == 0 || kopf == verzeichnis;
    }

    /** Liest den Datenbeschreiber (mit oder ohne Kennung) und vergleicht ihn mit dem Verzeichnis. */
    private static long beschreiberEnde(byte[] a, int start, int verzeichnis, Eintrag e) throws DateiAbgelehnt {
        if ((long) start + 12 > verzeichnis) {
            throw aufbau();
        }
        if (start + 16 <= verzeichnis && u32(a, start) == (SIG_BESCHREIBER & ZIP64_MARKE)
                && u32(a, start + 4) == e.crc && u32(a, start + 8) == e.cSize && u32(a, start + 12) == e.uSize) {
            return (long) start + 16;
        }
        if (u32(a, start) == e.crc && u32(a, start + 4) == e.cSize && u32(a, start + 8) == e.uSize) {
            return (long) start + 12;
        }
        throw aufbau();
    }

    /** Die Eintraege decken {@code [0, verzeichnis)} genau einmal ab, ohne Luecke und ohne Ueberlappung. */
    private static void pruefeLueckenlos(Eintrag[] eintraege, int verzeichnis) throws DateiAbgelehnt {
        Integer[] reihenfolge = new Integer[eintraege.length];
        for (int i = 0; i < reihenfolge.length; i++) {
            reihenfolge[i] = i;
        }
        Arrays.sort(reihenfolge, (x, y) -> Integer.compare(eintraege[x].kopfOffset, eintraege[y].kopfOffset));
        int erwartet = 0;
        for (Integer i : reihenfolge) {
            if (eintraege[i].kopfOffset != erwartet) {
                throw aufbau();
            }
            erwartet = eintraege[i].regionEnde;
        }
        if (erwartet != verzeichnis) {
            throw aufbau();
        }
    }

    // ------------------------------------------------------------------ Entpacken

    private static byte[] entpacken(byte[] a, int start, Eintrag e, long[] gesamt) throws DateiAbgelehnt {
        long grenzeGesamt = MAX_ENTPACKT_GESAMT - gesamt[0];
        int erlaubt = (int) Math.min(MAX_ENTPACKT_EINTRAG, grenzeGesamt);
        byte[] daten;
        if (e.methode == METHODE_GESPEICHERT) {
            if (e.cSize > erlaubt) {
                throw new DateiAbgelehnt(Ablehnung.ARCHIVGRENZEN);
            }
            daten = Arrays.copyOfRange(a, start, start + (int) e.cSize);
            gesamt[0] += daten.length;
        } else {
            daten = aufblasen(a, start, (int) e.cSize, erlaubt, e.uSize, gesamt);
        }
        if (daten.length >= 4 && daten[0] == 'P' && daten[1] == 'K'
                && (daten[2] == 3 && daten[3] == 4 || daten[2] == 5 && daten[3] == 6)) {
            throw new DateiAbgelehnt(Ablehnung.ARCHIVGRENZEN);
        }
        if (daten.length != e.uSize) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
        CRC32 pruefsumme = new CRC32();
        pruefsumme.update(daten, 0, daten.length);
        if (pruefsumme.getValue() != e.crc) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
        return daten;
    }

    /** Entpackt mit {@code Inflater(true)}; hoert nach {@code erlaubt + 1} Byte Ausgabe auf (M-10). */
    private static byte[] aufblasen(byte[] a, int start, int laenge, int erlaubt, long angegeben, long[] gesamt)
            throws DateiAbgelehnt {
        Inflater inflater = new Inflater(true);
        int n = 0;
        try {
            inflater.setInput(a, start, laenge);
            byte[] aus = new byte[(int) Math.min(Math.max(angegeben, 16), 1 << 20)];
            byte[] puffer = new byte[PUFFER];
            while (!inflater.finished()) {
                int frei = (int) Math.min(puffer.length, (long) erlaubt + 1 - n);
                int gelesen = inflater.inflate(puffer, 0, frei);
                if (gelesen > 0) {
                    if (n + gelesen > aus.length) {
                        aus = Arrays.copyOf(aus, (int) Math.min((long) aus.length * 2 + gelesen, erlaubt + 1L));
                    }
                    System.arraycopy(puffer, 0, aus, n, gelesen);
                    n += gelesen;
                    if (n > erlaubt) {
                        throw new DateiAbgelehnt(Ablehnung.ARCHIVGRENZEN);
                    }
                } else if (!inflater.finished() && (inflater.needsInput() || inflater.needsDictionary())) {
                    throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
                }
            }
            if (inflater.getRemaining() != 0) {
                throw aufbau();
            }
            return n == aus.length ? aus : Arrays.copyOf(aus, n);
        } catch (DataFormatException e) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        } finally {
            gesamt[0] += n;
            inflater.end();
        }
    }

    // ------------------------------------------------------------------ Bytes

    private static int u16(byte[] a, int i) {
        return (a[i] & 0xFF) | (a[i + 1] & 0xFF) << 8;
    }

    private static long u32(byte[] a, int i) {
        return (a[i] & 0xFFL) | (a[i + 1] & 0xFFL) << 8 | (a[i + 2] & 0xFFL) << 16 | (a[i + 3] & 0xFFL) << 24;
    }
}
