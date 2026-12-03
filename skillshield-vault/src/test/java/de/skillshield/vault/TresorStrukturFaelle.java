package de.skillshield.vault;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Katalog der Strukturfaelle (tresor-grundlage T-2, Plan 7.3; AK-9, AK-19, AK-21). Jeder Fall ist eine Datei, aus dem
 * eingefrorenen Formatvektor ({@link TresorTestdaten#formatvektor100k()}, 77 Byte) abgeleitet, mit der Erwartung der
 * Spezifikation: {@link Erwartung#NICHT_LESBAR} ist ein Verstoss gegen die Strukturregeln (Plan 1.3, Punkt 2), der
 * ohne jede Schluesselableitung zu "nicht lesbar" fuehren muss; {@link Erwartung#STRUKTUR_LESBAR} sind die
 * Grenzwerte, die die Strukturpruefung bestehen muessen (Gegenstueck, damit ein Pruefling, der alles ablehnt,
 * auffaellt).
 * Zusaetzlich {@link #klartextFaelle()}: mit gueltigem Schluessel geschriebene Dateien, deren Klartext gegen die
 * Regeln verstoesst und nach der Entschluesselung "nicht lesbar" ergeben muessen (Plan 1.3, Punkt 5).
 *
 * <p>Der Katalog ist ab Abnahme von T-2 eingefroren (Plan 6.2): Zahl und Inhalt der Faelle stehen im Siegel
 * {@code TresorPruefstandTest.SIEGEL_STRUKTURFAELLE}. Alle Dateien sind synthetisch; Meldungen nennen nur die Fall-ID.
 */
public final class TresorStrukturFaelle {

    /** Erwartung der Spezifikation fuer die Strukturpruefung. */
    public enum Erwartung { NICHT_LESBAR, STRUKTUR_LESBAR }

    /** Ein Strukturfall; {@code toString()} nennt nur die ID. */
    public record Fall(String id, byte[] datei, Erwartung erwartung) {
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }
    }

    /** Eine mit gueltigem Schluessel (Passwort A, Formatvektor-Salt und -Nonce, 100 000) geschriebene Datei. */
    public record KlartextFall(String id, byte[] datei) {
        @Override
        public String toString() {
            return "KlartextFall[" + id + "]";
        }
    }

    /** Eine gueltige Datei an der Grenze der Regeln samt dem Inhalt, den sie ergeben muss. */
    public record GueltigerFall(String id, byte[] datei, SortedMap<String, byte[]> eintraege) {
        @Override
        public String toString() {
            return "GueltigerFall[" + id + "]";
        }
    }

    private static final int OFFSET_VERSION = 8;
    private static final int OFFSET_VERFAHREN = 10;
    private static final int OFFSET_ITERATIONEN = 11;
    private static final int OFFSET_LAENGE = 43;

    private TresorStrukturFaelle() {
    }

    private static byte[] zahl32(long wert) {
        return new byte[] {(byte) (wert >>> 24), (byte) (wert >>> 16), (byte) (wert >>> 8), (byte) wert};
    }

    private static byte[] mitBytes(byte[] vorlage, int offset, byte... wert) {
        byte[] b = vorlage.clone();
        System.arraycopy(wert, 0, b, offset, wert.length);
        return b;
    }

    private static void nicht(List<Fall> liste, String id, byte[] datei) {
        liste.add(new Fall(id, datei, Erwartung.NICHT_LESBAR));
    }

    private static void lesbar(List<Fall> liste, String id, byte[] datei) {
        liste.add(new Fall(id, datei, Erwartung.STRUKTUR_LESBAR));
    }

    /** Kopf des Formatvektors mit anderer Iterationszahl und Laenge, gefolgt von {@code rest} Byte (Muster). */
    private static byte[] mitKopfUndRest(long iterationen, long laenge, int rest) {
        byte[] kopf = ReferenzTresor.kopf(iterationen, TresorTestdaten.formatSalt(), TresorTestdaten.formatNonce(),
                laenge);
        byte[] datei = Arrays.copyOf(kopf, kopf.length + rest);
        for (int i = 0; i < rest; i++) {
            datei[kopf.length + i] = (byte) (i * 7 + 3);
        }
        return datei;
    }

    /** Der vollstaendige Katalog der Strukturfaelle in fester Reihenfolge. */
    public static List<Fall> alle() {
        byte[] v = TresorTestdaten.formatvektor100k();
        List<Fall> f = new ArrayList<>();

        lesbar(f, "formatvektor-unveraendert", v);
        lesbar(f, "formatvektor-1000000-iterationen", TresorTestdaten.formatvektor1M());

        // Kennung: jede Position, ein Bit gedreht; dazu Kleinschreibung
        for (int i = 0; i < 8; i++) {
            byte[] b = v.clone();
            b[i] ^= 0x01;
            nicht(f, "kennung-position-" + i, b);
        }
        nicht(f, "kennung-kleinbuchstaben", mitBytes(v, 0, "skshtres".getBytes(StandardCharsets.US_ASCII)));

        // Formatversion
        nicht(f, "version-0", mitBytes(v, OFFSET_VERSION, (byte) 0, (byte) 0));
        nicht(f, "version-2", mitBytes(v, OFFSET_VERSION, (byte) 0, (byte) 2));
        nicht(f, "version-65535", mitBytes(v, OFFSET_VERSION, (byte) 0xFF, (byte) 0xFF));
        nicht(f, "version-256", mitBytes(v, OFFSET_VERSION, (byte) 1, (byte) 0));
        nicht(f, "version-257", mitBytes(v, OFFSET_VERSION, (byte) 1, (byte) 1));

        // Verfahrenskennung
        nicht(f, "verfahren-0", mitBytes(v, OFFSET_VERFAHREN, (byte) 0));
        nicht(f, "verfahren-2", mitBytes(v, OFFSET_VERFAHREN, (byte) 2));
        nicht(f, "verfahren-255", mitBytes(v, OFFSET_VERFAHREN, (byte) 0xFF));

        // Iterationszahl, vorzeichenlos gelesen
        nicht(f, "iterationen-99999", mitBytes(v, OFFSET_ITERATIONEN, zahl32(99_999)));
        nicht(f, "iterationen-1000001", mitBytes(v, OFFSET_ITERATIONEN, zahl32(1_000_001)));
        nicht(f, "iterationen-0", mitBytes(v, OFFSET_ITERATIONEN, zahl32(0)));
        nicht(f, "iterationen-4294967295", mitBytes(v, OFFSET_ITERATIONEN, zahl32(0xFFFFFFFFL)));
        nicht(f, "iterationen-2147483648", mitBytes(v, OFFSET_ITERATIONEN, zahl32(0x80000000L)));
        nicht(f, "iterationen-2147483647", mitBytes(v, OFFSET_ITERATIONEN, zahl32(0x7FFFFFFFL)));
        nicht(f, "iterationen-4294867296", mitBytes(v, OFFSET_ITERATIONEN, zahl32(0xFFFE7960L)));
        lesbar(f, "iterationen-100001", mitBytes(v, OFFSET_ITERATIONEN, zahl32(100_001)));
        lesbar(f, "iterationen-550000", mitBytes(v, OFFSET_ITERATIONEN, zahl32(550_000)));
        lesbar(f, "iterationen-999999", mitBytes(v, OFFSET_ITERATIONEN, zahl32(999_999)));
        lesbar(f, "iterationen-1000000", mitBytes(v, OFFSET_ITERATIONEN, zahl32(1_000_000)));

        // Chiffratlaenge im Kopf passt nicht zur Dateigroesse
        nicht(f, "laenge-zu-gross-31", mitBytes(v, OFFSET_LAENGE, zahl32(31)));
        nicht(f, "laenge-zu-klein-29", mitBytes(v, OFFSET_LAENGE, zahl32(29)));
        nicht(f, "laenge-0", mitBytes(v, OFFSET_LAENGE, zahl32(0)));
        nicht(f, "laenge-15", mitBytes(v, OFFSET_LAENGE, zahl32(15)));
        nicht(f, "laenge-16-bei-77-byte", mitBytes(v, OFFSET_LAENGE, zahl32(16)));
        nicht(f, "laenge-4294967295", mitBytes(v, OFFSET_LAENGE, zahl32(0xFFFFFFFFL)));
        nicht(f, "laenge-2147483648", mitBytes(v, OFFSET_LAENGE, zahl32(0x80000000L)));

        // Abgeschnitten: jede Laenge von 0 bis Ende minus 1
        for (int n = 0; n < v.length; n++) {
            nicht(f, "abgeschnitten-" + n, Arrays.copyOf(v, n));
        }

        // Angehaengt: ein bis 1 000 Byte
        for (int n = 1; n <= 1000; n++) {
            byte[] b = Arrays.copyOf(v, v.length + n);
            for (int i = 0; i < n; i++) {
                b[v.length + i] = (byte) (i * 31 + 5);
            }
            nicht(f, "angehaengt-" + n, b);
        }

        // Grenzen der Dateigroesse
        nicht(f, "62-byte-mit-1000000-iterationen", mitKopfUndRest(1_000_000, 15, 15));
        nicht(f, "62-byte-mit-laenge-16", mitKopfUndRest(1_000_000, 16, 15));
        lesbar(f, "63-byte-kleinste-datei", mitKopfUndRest(100_000, 16, 16));
        lesbar(f, "63-byte-kleinste-datei-1000000", mitKopfUndRest(1_000_000, 16, 16));
        lesbar(f, "1049232-byte-groesste-datei", mitKopfUndRest(100_000, 1_049_185, 1_049_185));
        nicht(f, "1049233-byte-laenge-1049186", mitKopfUndRest(100_000, 1_049_186, 1_049_186));
        nicht(f, "1049600-byte", mitKopfUndRest(100_000, 1_049_600 - 47, 1_049_600 - 47));
        nicht(f, "1049601-byte", mitKopfUndRest(100_000, 1_049_601 - 47, 1_049_601 - 47));
        nicht(f, "1049601-byte-laenge-wie-formatvektor", Arrays.copyOf(v, 1_049_601));
        return f;
    }

    /** Siegel (SHA-256, Hex) ueber ID, Erwartung und Inhalt aller Faelle von {@link #alle()} in Reihenfolge. */
    public static String siegel() {
        MessageDigest md = TresorTestdaten.sha256();
        for (Fall fall : alle()) {
            TresorTestdaten.mitLaenge(md, fall.id().getBytes(StandardCharsets.US_ASCII));
            md.update((byte) fall.erwartung().ordinal());
            TresorTestdaten.mitLaenge(md, fall.datei());
        }
        return TresorTestdaten.hexVon(md.digest());
    }

    /** Siegel (SHA-256, Hex) ueber ID und Inhalt aller Faelle von {@link #klartextFaelle()} in Reihenfolge. */
    public static String klartextSiegel() {
        MessageDigest md = TresorTestdaten.sha256();
        for (KlartextFall fall : klartextFaelle()) {
            TresorTestdaten.mitLaenge(md, fall.id().getBytes(StandardCharsets.US_ASCII));
            TresorTestdaten.mitLaenge(md, fall.datei());
        }
        return TresorTestdaten.hexVon(md.digest());
    }

    // ------------------------------------------------------------------------------------ gueltige Grenzfaelle

    private static byte[] zufallsdaten(int laenge, long seed) {
        byte[] b = new byte[laenge];
        new Random(seed).nextBytes(b);
        return b;
    }

    private static void gueltig(List<GueltigerFall> liste, String id, SortedMap<String, byte[]> eintraege) {
        byte[] datei = ReferenzTresor.bauen(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                TresorTestdaten.formatNonce(), TresorTestdaten.TEST_ITERATIONEN, eintraege);
        liste.add(new GueltigerFall(id, datei, eintraege));
    }

    /**
     * Gueltige Dateien an den Grenzen der Regeln (Plan 1.2, AK-23): ein zu strenges Produkt faellt damit auf.
     * Jede muss strukturell lesbar sein und mit Passwort A (100 000 Iterationen) genau den angegebenen Inhalt ergeben:
     * leerer Tresor (64 Byte); ein Eintrag mit Namen {@code a} und leeren Daten; Name mit 32 Zeichen aus Buchstaben,
     * Ziffern und Bindestrichen; ein Eintrag mit genau 1 048 576 Byte; 16 Eintraege mit 32-Zeichen-Namen und
     * zusammen genau 1 048 576 Byte Daten, das ist die groesste gueltige Datei (1 049 232 Byte).
     */
    public static List<GueltigerFall> gueltigeFaelle() {
        List<GueltigerFall> f = new ArrayList<>();
        gueltig(f, "gueltig-leerer-tresor", new TreeMap<>());

        SortedMap<String, byte[]> einfach = new TreeMap<>();
        einfach.put("a", new byte[0]);
        gueltig(f, "gueltig-name-a-leere-daten", einfach);

        SortedMap<String, byte[]> langerName = new TreeMap<>();
        langerName.put("a-09-az-0123456789abcdefghijklmn".substring(0, 32), zufallsdaten(300, 1L));
        gueltig(f, "gueltig-name-32-zeichen-mit-bindestrich-und-ziffern", langerName);

        SortedMap<String, byte[]> einMib = new TreeMap<>();
        einMib.put("probe", zufallsdaten(1_048_576, 2L));
        gueltig(f, "gueltig-ein-eintrag-genau-1-mib", einMib);

        SortedMap<String, byte[]> sechzehn = new TreeMap<>();
        for (int i = 0; i < 16; i++) {
            String name = (char) ('a' + i) + "-09-az-0123456789abcdefghijklmnopqrstuvwxyz";
            sechzehn.put(name.substring(0, 32), zufallsdaten(65_536, 10L + i));
        }
        gueltig(f, "gueltig-16-eintraege-32-zeichen-namen-groesste-datei", sechzehn);
        return f;
    }

    /** Siegel (SHA-256, Hex) ueber ID und Datei aller Faelle von {@link #gueltigeFaelle()} in Reihenfolge. */
    public static String gueltigeSiegel() {
        MessageDigest md = TresorTestdaten.sha256();
        for (GueltigerFall fall : gueltigeFaelle()) {
            TresorTestdaten.mitLaenge(md, fall.id().getBytes(StandardCharsets.US_ASCII));
            TresorTestdaten.mitLaenge(md, fall.datei());
        }
        return TresorTestdaten.hexVon(md.digest());
    }

    // ------------------------------------------------------------------------------------ Klartextfaelle

    private static byte[] eintrag(byte[] name, long datenlaenge, byte[] daten) {
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        aus.write(name.length);
        aus.writeBytes(name);
        aus.writeBytes(zahl32(datenlaenge));
        aus.writeBytes(daten);
        return aus.toByteArray();
    }

    private static byte[] eintrag(String name, byte[] daten) {
        return eintrag(name.getBytes(StandardCharsets.ISO_8859_1), daten.length, daten);
    }

    private static byte[] klartext(int anzahl, byte[]... eintraege) {
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        aus.write(anzahl);
        for (byte[] e : eintraege) {
            aus.writeBytes(e);
        }
        return aus.toByteArray();
    }

    private static void klartextFall(List<KlartextFall> liste, String id, byte[] klartext) {
        byte[] datei = ReferenzTresor.bauenAusKlartext(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                TresorTestdaten.formatNonce(), TresorTestdaten.TEST_ITERATIONEN, klartext);
        liste.add(new KlartextFall(id, datei));
    }

    /** Dateien mit gueltigem Schluessel, aber verstossendem Klartext; alle muessen "nicht lesbar" ergeben. */
    public static List<KlartextFall> klartextFaelle() {
        byte[] leer = new byte[0];
        byte[] abc = TresorTestdaten.formatDaten();
        List<KlartextFall> f = new ArrayList<>();
        klartextFall(f, "klartext-leer", leer);
        klartextFall(f, "klartext-ein-eintrag-fehlt", new byte[] {1});
        klartextFall(f, "klartext-null-eintraege-mit-nachlauf", new byte[] {0, 0});
        klartextFall(f, "klartext-255-eintraege", new byte[] {(byte) 0xFF});
        byte[][] siebzehn = new byte[17][];
        for (int i = 0; i < 17; i++) {
            siebzehn[i] = eintrag(String.valueOf((char) ('a' + i)), leer);
        }
        klartextFall(f, "klartext-17-eintraege", klartext(17, siebzehn));
        klartextFall(f, "klartext-doppelter-name", klartext(2, eintrag("a", abc), eintrag("a", abc)));
        klartextFall(f, "klartext-namen-absteigend", klartext(2, eintrag("b", abc), eintrag("a", abc)));
        klartextFall(f, "klartext-namenslaenge-0", klartext(1, eintrag(new byte[0], 0, leer)));
        klartextFall(f, "klartext-name-grossbuchstabe", klartext(1, eintrag("A", abc)));
        klartextFall(f, "klartext-name-beginnt-mit-ziffer", klartext(1, eintrag("1a", abc)));
        klartextFall(f, "klartext-name-unterstrich", klartext(1, eintrag("a_b", abc)));
        klartextFall(f, "klartext-name-33-zeichen", klartext(1, eintrag("a".repeat(33), abc)));
        byte[] umlautName = {(byte) 0xC3, (byte) 0xA4};
        klartextFall(f, "klartext-name-nicht-ascii", klartext(1, eintrag(umlautName, 3, abc)));
        klartextFall(f, "klartext-datenlaenge-groesser-als-rest", klartext(1, eintrag("a".getBytes(
                StandardCharsets.US_ASCII), 5, new byte[] {1, 2})));
        klartextFall(f, "klartext-datenlaenge-4294967295", klartext(1, eintrag("a".getBytes(
                StandardCharsets.US_ASCII), 0xFFFFFFFFL, abc)));
        byte[] gueltig = klartext(1, eintrag("probe", abc));
        klartextFall(f, "klartext-nachlauf-nach-letztem-eintrag", Arrays.copyOf(gueltig, gueltig.length + 1));
        byte[] gross = new byte[524_289];
        klartextFall(f, "klartext-summe-ueber-1-mib", klartext(2, eintrag("a", gross), eintrag("b", gross)));
        return f;
    }
}
