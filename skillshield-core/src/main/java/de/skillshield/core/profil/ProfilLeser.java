package de.skillshield.core.profil;

import de.skillshield.core.model.FindingType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Prueft den Inhalt einer Profildatei (Bytes) und liefert einen {@link ProfilZustand}. Das Format (D-3 bis D-8), die
 * Fehlerarten (D-9) und die Zeichenklassen stehen in der Paketbeschreibung. Die Klasse greift nicht auf Dateien zu
 * und kennt kein Netzwerk; sie benutzt kein Logging und keine regulaeren Ausdruecke.
 *
 * <h2>Pruefreihenfolge (Plan 1.6)</h2>
 * <ol>
 * <li>Mehr als {@link #MAX_BYTES} Byte: genau ein Fehler {@link Fehlerart#DATEI_ZU_GROSS}, Ende.</li>
 * <li>Ein Byte-Order-Mark am Anfang wird uebersprungen.</li>
 * <li>Zerlegen am Byte LF (in UTF-8 kommt es nie innerhalb einer Mehrbytefolge vor; deshalb ist die Zeilennummer
 * eines ungueltigen Bytes die Zeile, in der es steht). Je Zeile ab 1: ein CR unmittelbar vor dem LF oder, ohne
 * LF, am Dateiende gilt als Teil des Zeilenendes und wird entfernt, jedes andere CR ist ein Fehler; strenge
 * UTF-8-Dekodierung von Hand (ungueltige Startbytes, fehlende oder ueberzaehlige Folgebytes, ueberlange Formen,
 * Ersatzzeichen-Haelften, Werte ueber U+10FFFF, Steuerzeichen ausser Tabulator);
 * mehr als {@link #MAX_ZEILE} Codepoints; Einordnung als Leerzeile, Kommentar, Abschnittskopf, Eintrag;
 * inhaltliche Pruefung mit hoechstens einem Fehler je Zeile.</li>
 * <li>Dateiende: Abschnitt ohne Art (Zeile seines Kopfs); fehlende Kopfangabe (ein Fehler an Zeile 1). Es gilt
 * hoechstens ein Fehler je Zeile: Die Meldung zur fehlenden Kopfangabe entfaellt, wenn Zeile 1 schon einen Fehler
 * hat oder vor dem ersten Abschnitt eine Zeile nicht lesbar war, weil die Angabe dort gestanden haben kann.</li>
 * <li>Alle Fehler stabil nach Zeile sortieren, die ersten {@link #MAX_GEMELDET} melden; {@code weitere} ist wahr,
 * wenn es mehr gab. Der Fehler {@link Fehlerart#ZU_VIELE_EINTRAEGE} steht einmal an der Zeile des 2 001. Eintrags;
 * weitere Eintraege werden noch geprueft, aber nicht mehr gezaehlt.</li>
 * </ol>
 * Ein Fehler irgendwo ergibt {@link ProfilZustand#fehlerhaft(List, boolean)}; es gibt kein halb geladenes Profil
 * (ganz oder gar nicht, G-14: auch ein einzelner Tippfehler sperrt den Scan). Meldungen bestehen nur aus der
 * Zeilennummer und der Fehlerart. Die Laufzeit ist linear in der Dateigroesse: ein Durchlauf ueber die Bytes, eine
 * Hash-Menge fuer die Dublettenpruefung, Sortierung der Fehler.
 *
 * <p>Bekannte Grenzen (je ein Test {@code bekannteGrenze...} in {@code ProfilLeserFormatTest}): G-1 nur die Arten
 * {@code wort}, {@code praefix}, {@code muster}; G-2 nur ganze Einzelwoerter; G-13 keine Kommentare am Zeilenende;
 * G-14 jeder Fehler sperrt den Scan.
 */
public final class ProfilLeser {

    /** Hoechste Dateigroesse in Byte (256 KiB). */
    public static final int MAX_BYTES = 262_144;
    /** Hoechste Zeilenlaenge in Codepoints, ohne Zeilenende. */
    public static final int MAX_ZEILE = 512;
    /** Hoechste Zahl der Eintraege (Zeilen mit einer Art). */
    public static final int MAX_EINTRAEGE = 2_000;
    /** Hoechste Zahl gemeldeter Fehler. */
    public static final int MAX_GEMELDET = 10;

    private static final int MAX_NAME = 60;
    private static final int MAX_ANZEIGE = 40;
    private static final int MAX_KONTEXT = 64;
    private static final int MAX_AUSSER = 128;
    private static final int MAX_EINTRAG = 128;
    private static final int MAX_STERNE = 3;
    private static final int MIN_FESTE = 2;
    private static final int BOM_LAENGE = 3;
    private static final int PRUEFSUMME_ZEICHEN = 64;
    private static final byte LF = 0x0A;
    private static final byte CR = 0x0D;

    /**
     * Die eingebauten Typen und der Typ der manuellen Markierung (D-7). Kommt ein neuer eingebauter Typ hinzu (etwa
     * mit den Features zu Servern, Konten und Datenbankobjekten), ist er hier nachzutragen; der Abgleichtest
     * {@code ak38_dieGesperrtenTypnamenDeckenAlleTypenDesBestands} in {@code ProfilLeserFormatTest} haelt die Liste
     * gegen die Typen des Bestands.
     */
    private static final Set<String> EINGEBAUTE_TYPEN = Set.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR",
            "BSNR", "PASSWORT", "TOKEN", "TEXT");

    private ProfilLeser() {
    }

    /**
     * Prueft den Dateiinhalt.
     *
     * @param daten      die Bytes der Datei, hoechstens eine Grenze plus ein Byte gelesen vom Aufrufer
     * @param pruefsumme SHA-256 der Dateibytes, 64 Hexzeichen (Gross- oder Kleinbuchstaben; gespeichert wird die
     *                   Fassung in Kleinbuchstaben)
     * @return der Zustand {@code GELADEN} oder {@code FEHLERHAFT}, nie {@code KEIN_PROFIL}
     * @throws NullPointerException     wenn ein Argument {@code null} ist (Meldung {@code daten} bzw.
     *                                  {@code pruefsumme})
     * @throws IllegalArgumentException wenn die Pruefsumme nicht aus genau 64 Hexzeichen besteht (Meldung
     *                                  {@code pruefsumme}); eine andere Ausnahme gibt es nicht
     */
    public static ProfilZustand lesen(byte[] daten, String pruefsumme) {
        Objects.requireNonNull(daten, "daten");
        Objects.requireNonNull(pruefsumme, "pruefsumme");
        String hex = kleinHex(pruefsumme);
        if (daten.length > MAX_BYTES) {
            return ProfilZustand.fehlerhaft(List.of(new ProfilFehler(0, Fehlerart.DATEI_ZU_GROSS)), false);
        }
        Lauf lauf = new Lauf();
        int n = daten.length;
        int pos = hatBom(daten) ? BOM_LAENGE : 0;
        int nummer = 0;
        StringBuilder zeile = new StringBuilder();
        while (true) {
            nummer++;
            int ende = pos;
            while (ende < n && daten[ende] != LF) {
                ende++;
            }
            lauf.zeile(daten, pos, ende, nummer, zeile);
            // Endet die Datei mit LF, folgt keine weitere (leere) Zeile
            if (ende + 1 >= n) {
                break;
            }
            pos = ende + 1;
        }
        lauf.dateiende();
        List<ProfilFehler> alle = lauf.fehler;
        if (alle.isEmpty()) {
            return ProfilZustand.geladen(lauf.name, lauf.eintraege, hex, lauf.abschnitte());
        }
        alle.sort(Comparator.comparingInt(ProfilFehler::zeile));
        List<ProfilFehler> gemeldet = new ArrayList<>(alle.subList(0, Math.min(MAX_GEMELDET, alle.size())));
        return ProfilZustand.fehlerhaft(gemeldet, alle.size() > MAX_GEMELDET);
    }

    private static boolean hatBom(byte[] d) {
        return d.length >= BOM_LAENGE && (d[0] & 0xFF) == 0xEF && (d[1] & 0xFF) == 0xBB && (d[2] & 0xFF) == 0xBF;
    }

    /** Prueft 64 Hexzeichen und liefert sie in Kleinbuchstaben. */
    private static String kleinHex(String s) {
        if (s.length() != PRUEFSUMME_ZEICHEN) {
            throw new IllegalArgumentException("pruefsumme");
        }
        StringBuilder b = new StringBuilder(PRUEFSUMME_ZEICHEN);
        for (int i = 0; i < PRUEFSUMME_ZEICHEN; i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'F') {
                c = (char) (c - 'A' + 'a');
            } else if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                throw new IllegalArgumentException("pruefsumme");
            }
            b.append(c);
        }
        return b.toString();
    }

    /**
     * Strenge UTF-8-Dekodierung der Bytes {@code von} bis {@code bis} (ausschliesslich) in den Puffer.
     *
     * @return {@code false} beim ersten Fehler (ungueltige Folge oder Steuerzeichen ausser Tabulator)
     */
    static boolean dekodiere(byte[] d, int von, int bis, StringBuilder aus) {
        int i = von;
        while (i < bis) {
            int b = d[i] & 0xFF;
            int cp = b;
            int laenge = 1;
            if (b >= 0x80) {
                int folge = folgeLaenge(b);
                if (folge == 0 || i + folge >= bis) {
                    return false;
                }
                cp = b & (0x3F >> folge);
                for (int k = 1; k <= folge; k++) {
                    int c = d[i + k] & 0xFF;
                    if (!folgeByteGueltig(b, k, c)) {
                        return false;
                    }
                    cp = (cp << 6) | (c & 0x3F);
                }
                laenge = folge + 1;
            }
            if (cp != '\t' && Character.getType(cp) == Character.CONTROL) {
                return false;
            }
            aus.appendCodePoint(cp);
            i += laenge;
        }
        return true;
    }

    /** Zahl der Folgebytes zu einem Startbyte ab 0x80; 0, wenn das Byte kein gueltiger Start ist. */
    private static int folgeLaenge(int start) {
        if (start >= 0xC2 && start <= 0xDF) {
            return 1;
        }
        if (start >= 0xE0 && start <= 0xEF) {
            return 2;
        }
        if (start >= 0xF0 && start <= 0xF4) {
            return 3;
        }
        return 0;
    }

    /**
     * Ob das {@code k}-te Folgebyte ({@code k} ab 1) zum Startbyte passt: 80 bis BF, am ersten Folgebyte enger bei
     * E0 (keine ueberlange Form), ED (keine Ersatzzeichen-Haelften), F0 (keine ueberlange Form) und F4 (hoechstens
     * U+10FFFF).
     */
    private static boolean folgeByteGueltig(int start, int k, int c) {
        int unten = 0x80;
        int oben = 0xBF;
        if (k == 1) {
            if (start == 0xE0) {
                unten = 0xA0;
            } else if (start == 0xED) {
                oben = 0x9F;
            } else if (start == 0xF0) {
                unten = 0x90;
            } else if (start == 0xF4) {
                oben = 0x8F;
            }
        }
        return c >= unten && c <= oben;
    }

    // ------------------------------------------------------------------ Eintragspruefung

    private static boolean wortGueltig(String w) {
        int n = ProfilZeichen.laenge(w);
        return n >= 3 && n <= MAX_EINTRAG && ProfilZeichen.nurWortzeichen(w) && w.charAt(0) != '-'
                && w.charAt(w.length() - 1) != '-';
    }

    private static boolean praefixGueltig(String p) {
        int n = ProfilZeichen.laenge(p);
        return n >= 2 && n <= MAX_EINTRAG && ProfilZeichen.nurWortzeichen(p) && p.charAt(0) != '-';
    }

    private static boolean musterGueltig(String m) {
        int n = ProfilZeichen.laenge(m);
        if (n < 1 || n > MAX_EINTRAG || m.charAt(0) == '-' || m.charAt(m.length() - 1) == '-') {
            return false;
        }
        int sterne = 0;
        int feste = 0;
        for (int i = 0; i < m.length();) {
            int cp = m.codePointAt(i);
            if (cp == '*') {
                sterne++;
            } else if (!ProfilZeichen.musterPlatzhalter(cp)) {
                if (!ProfilZeichen.wortzeichen(cp)) {
                    return false;
                }
                feste++;
            }
            i += Character.charCount(cp);
        }
        return sterne <= MAX_STERNE && feste >= MIN_FESTE;
    }

    /** Zerlegt eine Liste am Komma; getrimmte Elemente, ein leeres Element macht die Liste ungueltig (null). */
    private static Set<String> wortListe(String wert, int hoechstens) {
        Set<String> menge = new LinkedHashSet<>();
        int start = 0;
        while (true) {
            int komma = wert.indexOf(',', start);
            String teil = ProfilZeichen.trimmen(wert.substring(start, komma < 0 ? wert.length() : komma));
            int n = ProfilZeichen.laenge(teil);
            if (n < 1 || n > hoechstens || !ProfilZeichen.nurWortzeichen(teil)) {
                return null;
            }
            menge.add(ProfilZeichen.falte(teil));
            if (komma < 0) {
                return menge;
            }
            start = komma + 1;
        }
    }

    // ------------------------------------------------------------------ Lauf

    /** Ein Abschnitt in Arbeit; {@code typ} ist {@code null}, wenn der Abschnittskopf fehlerhaft ist. */
    private static final class Kasten {
        final int zeile;
        final String typ;
        final Set<String> optionen = new HashSet<>();
        boolean hatArt;
        double konfidenz = Abschnitt.WAHRSCHEINLICH;
        Abschnitt.Schreibweise schreibweise = Abschnitt.Schreibweise.GENAU;
        Set<String> kontext = Set.of();
        Set<String> ausser = Set.of();
        String anzeige;
        final List<String> woerter = new ArrayList<>();
        final List<String> praefixe = new ArrayList<>();
        final List<String> muster = new ArrayList<>();

        Kasten(int zeile, String typ) {
            this.zeile = zeile;
            this.typ = typ;
        }
    }

    /** Zustand eines Prueflaufs. */
    private static final class Lauf {
        final List<ProfilFehler> fehler = new ArrayList<>();
        final List<Kasten> kaesten = new ArrayList<>();
        final Set<String> typen = new HashSet<>();
        final Set<String> eintragsSchluessel = new HashSet<>();
        Kasten aktuell;
        boolean versionGesehen;
        boolean nameGesehen;
        boolean kopfUnlesbar;
        String name = "";
        int eintraege;

        private void fehler(int nummer, Fehlerart art) {
            fehler.add(new ProfilFehler(nummer, art));
        }

        /**
         * Eine Zeile, deren Inhalt nicht gelesen werden kann. Vor dem ersten Abschnitt koennte sie eine Kopfangabe
         * gewesen sein; dann wird die Angabe am Dateiende nicht zusaetzlich als fehlend gemeldet.
         */
        private void unlesbar(int nummer, Fehlerart art) {
            if (aktuell == null) {
                kopfUnlesbar = true;
            }
            fehler(nummer, art);
        }

        void zeile(byte[] daten, int von, int ende, int nummer, StringBuilder puffer) {
            int bis = ende;
            if (bis > von && daten[bis - 1] == CR) {
                bis--;
            }
            puffer.setLength(0);
            if (!dekodiere(daten, von, bis, puffer)) {
                unlesbar(nummer, Fehlerart.UNGUELTIGES_ZEICHEN);
                return;
            }
            if (puffer.codePointCount(0, puffer.length()) > MAX_ZEILE) {
                unlesbar(nummer, Fehlerart.ZEILE_ZU_LANG);
                return;
            }
            String t = ProfilZeichen.trimmen(puffer.toString());
            if (t.isEmpty() || t.charAt(0) == '#') {
                return;
            }
            if (t.length() >= 2 && t.charAt(0) == '[' && t.charAt(t.length() - 1) == ']') {
                kopf(nummer, t.substring(1, t.length() - 1));
                return;
            }
            int gleich = t.indexOf('=');
            if (gleich < 0) {
                fehler(nummer, Fehlerart.ZEILE_UNVERSTAENDLICH);
                return;
            }
            eintrag(nummer, ProfilZeichen.trimmen(t.substring(0, gleich)),
                    ProfilZeichen.trimmen(t.substring(gleich + 1)));
        }

        private void kopf(int nummer, String typname) {
            if (!FindingType.isValidName(typname)) {
                aktuell = new Kasten(nummer, null);
                fehler(nummer, Fehlerart.UNGUELTIGER_TYPNAME);
            } else if (EINGEBAUTE_TYPEN.contains(typname)) {
                aktuell = new Kasten(nummer, null);
                fehler(nummer, Fehlerart.EINGEBAUTER_TYPNAME);
            } else if (!typen.add(typname)) {
                aktuell = new Kasten(nummer, null);
                fehler(nummer, Fehlerart.ABSCHNITT_DOPPELT);
            } else {
                aktuell = new Kasten(nummer, typname);
                kaesten.add(aktuell);
            }
        }

        private void eintrag(int nummer, String schluessel, String wert) {
            switch (schluessel) {
                case "profil-version", "profil-name" -> kopfangabe(nummer, schluessel, wert);
                case "domaene" -> fehler(nummer, Fehlerart.ART_NICHT_UNTERSTUETZT);
                case "wort", "praefix", "muster" -> art(nummer, schluessel, wert);
                case "stufe", "kontext", "schreibweise", "ausser", "anzeige" -> option(nummer, schluessel, wert);
                default -> fehler(nummer, Fehlerart.UNBEKANNTER_SCHLUESSEL);
            }
        }

        private void kopfangabe(int nummer, String schluessel, String wert) {
            if (aktuell != null) {
                fehler(nummer, Fehlerart.KOPFANGABE);
                return;
            }
            if (schluessel.equals("profil-version")) {
                boolean doppelt = versionGesehen;
                versionGesehen = true;
                if (doppelt || !wert.equals("1")) {
                    fehler(nummer, Fehlerart.KOPFANGABE);
                }
                return;
            }
            boolean doppelt = nameGesehen;
            nameGesehen = true;
            int n = ProfilZeichen.laenge(wert);
            if (doppelt || n < 1 || n > MAX_NAME || !ProfilZeichen.nurNamenszeichen(wert)) {
                fehler(nummer, Fehlerart.KOPFANGABE);
            } else {
                name = wert;
            }
        }

        private void art(int nummer, String art, String wert) {
            if (aktuell == null) {
                fehler(nummer, Fehlerart.EINTRAG_VOR_ABSCHNITT);
                return;
            }
            aktuell.hatArt = true;
            eintraege++;
            if (eintraege == MAX_EINTRAEGE + 1) {
                fehler(nummer, Fehlerart.ZU_VIELE_EINTRAEGE);
                return;
            }
            boolean gueltig = switch (art) {
                case "wort" -> wortGueltig(wert);
                case "praefix" -> praefixGueltig(wert);
                default -> musterGueltig(wert);
            };
            if (!gueltig) {
                fehler(nummer, Fehlerart.UNGUELTIGER_EINTRAG);
                return;
            }
            if (!eintragsSchluessel.add(art.charAt(0) + ":" + ProfilZeichen.falte(wert))) {
                fehler(nummer, Fehlerart.DOPPELTER_EINTRAG);
                return;
            }
            if (aktuell.typ != null) {
                switch (art) {
                    case "wort" -> aktuell.woerter.add(wert);
                    case "praefix" -> aktuell.praefixe.add(wert);
                    default -> aktuell.muster.add(wert);
                }
            }
        }

        private void option(int nummer, String schluessel, String wert) {
            if (aktuell == null) {
                fehler(nummer, Fehlerart.EINTRAG_VOR_ABSCHNITT);
                return;
            }
            if (!aktuell.optionen.add(schluessel)) {
                fehler(nummer, Fehlerart.OPTION_DOPPELT);
                return;
            }
            if (!optionSetzen(aktuell, schluessel, wert)) {
                fehler(nummer, Fehlerart.UNGUELTIGER_OPTIONSWERT);
            }
        }

        private static boolean optionSetzen(Kasten k, String schluessel, String wert) {
            switch (schluessel) {
                case "stufe" -> {
                    switch (wert) {
                        case "sicher" -> k.konfidenz = Abschnitt.SICHER;
                        case "wahrscheinlich" -> k.konfidenz = Abschnitt.WAHRSCHEINLICH;
                        case "fraglich" -> k.konfidenz = Abschnitt.FRAGLICH;
                        default -> {
                            return false;
                        }
                    }
                }
                case "schreibweise" -> {
                    switch (wert) {
                        case "genau" -> k.schreibweise = Abschnitt.Schreibweise.GENAU;
                        case "egal" -> k.schreibweise = Abschnitt.Schreibweise.EGAL;
                        case "gross" -> k.schreibweise = Abschnitt.Schreibweise.GROSS;
                        default -> {
                            return false;
                        }
                    }
                }
                case "kontext" -> {
                    Set<String> liste = wortListe(wert, MAX_KONTEXT);
                    if (liste == null) {
                        return false;
                    }
                    k.kontext = liste;
                }
                case "ausser" -> {
                    Set<String> liste = wortListe(wert, MAX_AUSSER);
                    if (liste == null) {
                        return false;
                    }
                    k.ausser = liste;
                }
                case "anzeige" -> {
                    int n = ProfilZeichen.laenge(wert);
                    if (n < 1 || n > MAX_ANZEIGE || !ProfilZeichen.nurNamenszeichen(wert)) {
                        return false;
                    }
                    k.anzeige = wert;
                }
                default -> throw new IllegalStateException("Option");
            }
            return true;
        }

        void dateiende() {
            for (Kasten k : kaesten) {
                if (!k.hatArt) {
                    fehler(k.zeile, Fehlerart.ABSCHNITT_OHNE_EINTRAG);
                }
            }
            // Hoechstens ein Fehler je Zeile: hat Zeile 1 schon einen Fehler, entfaellt die Meldung zur fehlenden
            // Kopfangabe (die Angabe kann dort gestanden haben)
            if ((!versionGesehen || !nameGesehen) && !kopfUnlesbar && !fehlerInZeile1()) {
                fehler(1, Fehlerart.KOPFANGABE);
            }
        }

        private boolean fehlerInZeile1() {
            for (ProfilFehler f : fehler) {
                if (f.zeile() == 1) {
                    return true;
                }
            }
            return false;
        }

        List<Abschnitt> abschnitte() {
            List<Abschnitt> liste = new ArrayList<>();
            for (Kasten k : kaesten) {
                liste.add(new Abschnitt(k.typ, k.konfidenz, k.schreibweise, k.kontext, k.ausser,
                        k.anzeige == null ? k.typ : k.anzeige, k.woerter, k.praefixe, k.muster));
            }
            return liste;
        }
    }
}
