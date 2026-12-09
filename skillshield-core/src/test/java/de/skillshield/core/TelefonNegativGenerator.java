package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Negativ-Generator (Plan telefonnummern-erkennung, Kapitel 7.3, T-2; Anforderung AK-24): zwei Laeufe zu je 100 000
 * zufaelligen Saetzen, in denen kein Fund dieses Features entstehen darf.
 * <ol>
 * <li>{@link #wortlauf()}: Woerter der synthetischen Wortliste ({@code geheimnis/wortliste.txt}, ohne die Eintraege,
 * die Kontextwoerter sind: {@code Telefon}, {@code phone}), dazu Versionsnummern, Datumsangaben, Uhrzeiten, Ticket-,
 * Incident- und Change-Nummern, IP-Adressen mit Port, Betraege, Groessenangaben, Hex-Zeichenfolgen, GUIDs,
 * nationale Nummern <b>ohne</b> Kontextwort und Zahlen mit Plus ({@link WortArt}); kein Rahmensatz enthaelt ein
 * Kontextwort.</li>
 * <li>{@link #kontextlauf()}: ein Kontextwort aus D-4 oder D-5 vor einem Wert, der D-4, D-5 oder D-8 verletzt
 * ({@link KontextArt}): zu wenige Ziffern, ueber 17 Ziffern, Datumsform (auch mit Uhrzeit dahinter), Punkt oder
 * Doppelpunkt als Trenner, angehaengter oder vorangestellter Buchstabe, Wort dazwischen, Zeilenumbruch dazwischen.</li>
 * </ol>
 * Nationale Nummern entstehen aus den erlaubten Anfaengen ({@link TelefonPositivGenerator}); eine Gruppe
 * {@code 0049} wird zu {@code 0048} geaendert, damit keine Gruppe als Landesvorwahl gelesen wird. Keine
 * Zeichenfolge enthaelt ein {@code @}; Plus-Zahlen beginnen nie mit {@code +49} und mehr als vier weiteren Ziffern.
 *
 * <p>Der Generator ist deterministisch (feste Seeds); ein kurzer Lauf ist Praefix des laengeren. Eingefroren ab
 * Abnahme T-2 samt Seeds, Listen und Reihenfolge der Zufallsaufrufe (die Siegel in {@code TelefonGeneratorTest}
 * sichern das).
 */
final class TelefonNegativGenerator {

    /** Fester Seed des Wortlaufs. */
    static final long SEED_WORT = 20261209L;

    /** Fester Seed des Kontextlaufs. */
    static final long SEED_KONTEXT = 20261210L;

    /** Zahl der erzeugten Saetze je Lauf (AK-24). */
    static final int ANZAHL = 100_000;

    /** Zahl der ersten Saetze, ueber die das kurze Siegel gebildet wird. */
    static final int SIEGEL_ANZAHL = 1000;

    /** Die Arten der Saetze des Wortlaufs. */
    enum WortArt {
        WORTSATZ, VERSION, DATUM, UHRZEIT, KENNUNG, IP_PORT, BETRAG, GROESSE, HEX, GUID, NATIONAL, PLUSZAHL
    }

    /** Die Arten der Saetze des Kontextlaufs. */
    enum KontextArt {
        ZU_WENIG, ZU_VIEL, DATUM, TRENNER, BUCHSTABE, WORT, ZEILENUMBRUCH
    }

    private static final String AE = String.valueOf((char) 0xE4);
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String W = "{W}";
    private static final String HEX = "0123456789abcdef";

    private static final List<String> RAHMEN = List.of(W, "Hinweis: " + W, "Im Ticket steht " + W + ".",
            "Siehe " + W + " im Wiki.", "Bitte " + W + " pr" + UE + "fen.", "Der Wert " + W + " ist bekannt.",
            "(" + W + ")", "\"" + W + "\"", "Zeile 1: " + W, "Fehler bei " + W + ", bitte melden.",
            "Kommentar: " + W + " wurde ge" + AE + "ndert.", W + " und danach Neustart.", "Notiz " + W + ";",
            "Beim Start von " + W + " erscheint eine Warnung.", "Das Problem betrifft " + W + " nicht.",
            "Danke f" + UE + "r " + W + "!", "Ist das " + W + "?", W + ".");

    private static final List<String> KENNUNG_VORSILBEN = List.of("CHG", "INC", "REQ", "PRB", "TASK");

    private static final List<String> NETZE = List.of("192.0.2.", "198.51.100.", "203.0.113.");

    private static final List<String> EINHEITEN = List.of(" MB", " GB", " KB", " TB", " Stueck", " Prozent",
            " Minuten", " Sekunden", " Zeilen");

    private static final List<String> VERSION_VORSILBEN = List.of("", "", "v", "Version ", "Build ", "Release ");

    private static final List<String> VERSION_ENDUNGEN = List.of("", "", "", "-rc1", "-beta2", "-SNAPSHOT");

    private static final List<String> PLUS_ENDUNGEN = List.of(" Tage", "%", " Zeilen", " Grad", " Punkte",
            " Prozent");

    private static final List<String> PLUS49_ENDUNGEN = List.of(" Tage", "%", ",90 EUR", " Euro", " / -12", ".5",
            " Prozent", " Zeilen", "x", "abc");

    private static final List<String> NEWLINES = List.of("\n", "\r\n", "\r", String.valueOf((char) 0x2028),
            String.valueOf((char) 0x85), "\n\n");

    private static final List<String> NACHSILBEN = List.of("a", "x", "abc", "_x", "b2", "xyz", "Z", "e", AE);

    private static final Set<String> KONTEXT_WOERTER = Set.copyOf(alleKontextwoerter());

    /** Das Ergebnis eines Laufs mit der Zahl der Saetze je Art. */
    record Lauf(List<String> texte, int[] jeArt) {

        /** Nur Zahlen, nie ein Text. */
        @Override
        public String toString() {
            return "Lauf[texte=" + texte.size() + "]";
        }
    }

    private TelefonNegativGenerator() {
    }

    private static List<String> alleKontextwoerter() {
        List<String> alle = new ArrayList<>(TelefonPruefstand.KONTEXT_D4);
        alle.addAll(TelefonPruefstand.KONTEXT_D5);
        return alle;
    }

    /** Die Woerter der Wortliste ohne die Eintraege, die ein Kontextwort sind (Dateireihenfolge, ohne Doppelte). */
    static List<String> woerter() {
        List<String> liste = new ArrayList<>();
        for (String wort : GeheimnisNegativGenerator.woerter()) {
            if (!KONTEXT_WOERTER.contains(wort.toLowerCase(Locale.ROOT))) {
                liste.add(wort);
            }
        }
        return List.copyOf(liste);
    }

    // ------------------------------------------------------------------ Wortlauf

    /** Erzeugt {@link #ANZAHL} Saetze des Wortlaufs mit dem festen Seed. */
    static Lauf wortlauf() {
        return wortlauf(SEED_WORT, ANZAHL);
    }

    /** Erzeugt {@code anzahl} Saetze des Wortlaufs; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf wortlauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<String> woerter = woerter();
        List<String> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[WortArt.values().length];
        for (int i = 0; i < anzahl; i++) {
            WortArt art = WortArt.values()[r.nextInt(WortArt.values().length)];
            String wert = wortWert(r, art, woerter);
            texte.add(RAHMEN.get(r.nextInt(RAHMEN.size())).replace(W, wert));
            jeArt[art.ordinal()]++;
        }
        return new Lauf(texte, jeArt);
    }

    private static String zweistellig(int n) {
        return String.format("%02d", n);
    }

    private static String wortsatz(Random r, List<String> woerter, int min, int spanne) {
        int n = min + r.nextInt(spanne);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(woerter.get(r.nextInt(woerter.size())));
        }
        return sb.toString();
    }

    private static String version(Random r) {
        StringBuilder sb = new StringBuilder(VERSION_VORSILBEN.get(r.nextInt(VERSION_VORSILBEN.size())));
        int teile = 2 + r.nextInt(3);
        for (int i = 0; i < teile; i++) {
            if (i > 0) {
                sb.append('.');
            }
            sb.append(r.nextInt(i == teile - 1 && teile == 4 ? 99999 : 100));
        }
        return sb.append(VERSION_ENDUNGEN.get(r.nextInt(VERSION_ENDUNGEN.size()))).toString();
    }

    private static String datum(Random r) {
        String tag = zweistellig(1 + r.nextInt(28));
        String monat = zweistellig(1 + r.nextInt(12));
        int jahr = 1990 + r.nextInt(46);
        switch (r.nextInt(6)) {
            case 0:
                return tag + "." + monat + "." + jahr;
            case 1:
                return jahr + "-" + monat + "-" + tag;
            case 2:
                return tag + "-" + monat + "-" + jahr;
            case 3:
                return tag + "/" + monat + "/" + jahr;
            case 4:
                return jahr + "/" + monat + "/" + tag;
            default:
                return jahr + "-" + monat + "-" + tag + "T" + uhrzeit(r, true);
        }
    }

    private static String uhrzeit(Random r, boolean sekunden) {
        String s = zweistellig(r.nextInt(24)) + ":" + zweistellig(r.nextInt(60));
        return sekunden ? s + ":" + zweistellig(r.nextInt(60)) : s;
    }

    private static String kennung(Random r) {
        switch (r.nextInt(5)) {
            case 0:
                return "#" + (10000 + r.nextInt(90000));
            case 1:
                return KENNUNG_VORSILBEN.get(r.nextInt(KENNUNG_VORSILBEN.size())) + String.format("%07d",
                        r.nextInt(10_000_000));
            case 2:
                return "KVBSP-" + (1000 + r.nextInt(9000));
            case 3:
                return "ITSM-" + (10000 + r.nextInt(90000));
            default:
                return "Ticket #" + (1000 + r.nextInt(99000));
        }
    }

    private static String ipPort(Random r) {
        String ip = NETZE.get(r.nextInt(NETZE.size())) + (1 + r.nextInt(254));
        switch (r.nextInt(3)) {
            case 0:
                return ip + ":" + (1 + r.nextInt(65535));
            case 1:
                return "Port " + (1 + r.nextInt(65535));
            default:
                return ip;
        }
    }

    private static String betrag(Random r) {
        int cent = r.nextInt(100);
        if (r.nextBoolean()) {
            return (1 + r.nextInt(999)) + "." + String.format("%03d", r.nextInt(1000)) + "," + zweistellig(cent)
                    + " EUR";
        }
        return r.nextInt(1000) + "," + zweistellig(cent) + " EUR";
    }

    private static String groesse(Random r) {
        String einheit = EINHEITEN.get(r.nextInt(EINHEITEN.size()));
        return r.nextBoolean() ? (1 + r.nextInt(9999)) + einheit : r.nextInt(100) + "," + r.nextInt(10) + einheit;
    }

    private static String hex(Random r, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append(HEX.charAt(r.nextInt(16)));
        }
        return sb.toString();
    }

    private static String hexwert(Random r) {
        return r.nextBoolean() ? "0x" + hex(r, 8).toUpperCase(Locale.ROOT) : hex(r, 8 + r.nextInt(17));
    }

    private static String guid(Random r) {
        return hex(r, 8) + "-" + hex(r, 4) + "-" + hex(r, 4) + "-" + hex(r, 4) + "-" + hex(r, 12);
    }

    private static String pluszahl(Random r) {
        switch (r.nextInt(3)) {
            case 0:
                return "+" + (1 + r.nextInt(30)) + PLUS_ENDUNGEN.get(r.nextInt(PLUS_ENDUNGEN.size()));
            case 1:
                return "+49" + PLUS49_ENDUNGEN.get(r.nextInt(PLUS49_ENDUNGEN.size()));
            default:
                return "+123" + TelefonPositivGenerator.zufallsZiffern(r, 3 + r.nextInt(3));
        }
    }

    private static String wortWert(Random r, WortArt art, List<String> woerter) {
        switch (art) {
            case WORTSATZ:
                return wortsatz(r, woerter, 3, 6);
            case VERSION:
                return version(r);
            case DATUM:
                return datum(r);
            case UHRZEIT:
                return uhrzeit(r, r.nextBoolean());
            case KENNUNG:
                return kennung(r);
            case IP_PORT:
                return ipPort(r);
            case BETRAG:
                return betrag(r);
            case GROESSE:
                return groesse(r);
            case HEX:
                return hexwert(r);
            case GUID:
                return guid(r);
            case NATIONAL:
                return TelefonPositivGenerator.nationalNummer(r, 6 + r.nextInt(12), r.nextInt(5) == 0);
            default:
                return pluszahl(r);
        }
    }

    // ------------------------------------------------------------------ Kontextlauf

    /** Erzeugt {@link #ANZAHL} Saetze des Kontextlaufs mit dem festen Seed. */
    static Lauf kontextlauf() {
        return kontextlauf(SEED_KONTEXT, ANZAHL);
    }

    /** Erzeugt {@code anzahl} Saetze des Kontextlaufs; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf kontextlauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<String> woerter = woerter();
        List<String> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[KontextArt.values().length];
        for (int i = 0; i < anzahl; i++) {
            KontextArt art = KontextArt.values()[r.nextInt(KontextArt.values().length)];
            boolean durchwahl = art != KontextArt.TRENNER && r.nextInt(10) < 2;
            String wort = TelefonPositivGenerator.kontextwort(r,
                    durchwahl ? TelefonPruefstand.KONTEXT_D5 : TelefonPruefstand.KONTEXT_D4);
            String kontext = wort + TelefonPositivGenerator.luecke(r);
            String satz = kontext + kontextWert(r, art, durchwahl, woerter);
            String rahmen = TelefonPositivGenerator.RAHMEN_KONTEXT.get(
                    r.nextInt(TelefonPositivGenerator.RAHMEN_KONTEXT.size()));
            texte.add(rahmen.replace("{K}", satz));
            jeArt[art.ordinal()]++;
        }
        return new Lauf(texte, jeArt);
    }

    private static String kontextWert(Random r, KontextArt art, boolean durchwahl, List<String> woerter) {
        switch (art) {
            case ZU_WENIG:
                return zuWenig(r, durchwahl);
            case ZU_VIEL:
                return TelefonPositivGenerator.gruppiere(r, TelefonPositivGenerator.entschaerfe(
                        TelefonPositivGenerator.ziffernMit(r, List.of("0123", "03023125", "0391123"),
                                18 + r.nextInt(13))), false);
            case DATUM:
                return datumMitUhrzeit(r);
            case TRENNER:
                return trenner(r);
            case BUCHSTABE:
                return buchstabe(r);
            case WORT:
                return wortsatz(r, woerter, 1, 2) + (r.nextBoolean() ? ": " : " ") + national(r);
            default:
                return NEWLINES.get(r.nextInt(NEWLINES.size())) + national(r);
        }
    }

    private static String national(Random r) {
        return TelefonPositivGenerator.nationalNummer(r, 6 + r.nextInt(12), false);
    }

    private static String zuWenig(Random r, boolean durchwahl) {
        if (durchwahl) {
            return TelefonPositivGenerator.zufallsZiffern(r, 1 + r.nextInt(2));
        }
        int n = 1 + r.nextInt(5);
        String ziffern = TelefonPositivGenerator.zufallsZiffern(r, n);
        if (n >= 4 && r.nextBoolean()) {
            return ziffern.substring(0, 2) + " " + ziffern.substring(2);
        }
        return ziffern;
    }

    private static String datumMitUhrzeit(Random r) {
        String tag = zweistellig(1 + r.nextInt(28));
        String monat = zweistellig(1 + r.nextInt(12));
        int jahr = 1990 + r.nextInt(46);
        String trenner = r.nextBoolean() ? "-" : "/";
        String datum;
        switch (r.nextInt(4)) {
            case 0:
                datum = tag + trenner + monat + trenner + jahr;
                break;
            case 1:
                datum = jahr + trenner + monat + trenner + tag;
                break;
            case 2:
                datum = tag + "-" + monat + "-" + jahr;
                break;
            default:
                datum = jahr + "/" + monat + "/" + tag;
                break;
        }
        switch (r.nextInt(3)) {
            case 0:
                return datum;
            case 1:
                return datum + " " + uhrzeit(r, false);
            default:
                return datum + " " + uhrzeit(r, true);
        }
    }

    private static String trenner(Random r) {
        switch (r.nextInt(8)) {
            case 0:
                return uhrzeit(r, false);
            case 1:
                return uhrzeit(r, true);
            case 2:
                return zweistellig(1 + r.nextInt(28)) + "." + zweistellig(1 + r.nextInt(12)) + "." + (1990
                        + r.nextInt(46));
            case 3:
                return r.nextInt(100) + "." + r.nextInt(100) + "." + r.nextInt(100);
            case 4:
                return (1 + r.nextInt(99)) + "," + zweistellig(r.nextInt(100));
            case 5:
                return NETZE.get(r.nextInt(NETZE.size())) + (1 + r.nextInt(254));
            case 6:
                return TelefonPositivGenerator.zufallsZiffern(r, 4 + r.nextInt(2)) + "." + r.nextInt(1000);
            default:
                return (1 + r.nextInt(9)) + "." + String.format("%03d", r.nextInt(1000)) + ","
                        + zweistellig(r.nextInt(100));
        }
    }

    private static String buchstabe(Random r) {
        String nummer = national(r);
        switch (r.nextInt(4)) {
            case 0:
            case 1:
                return nummer + NACHSILBEN.get(r.nextInt(NACHSILBEN.size()));
            case 2:
                return "x" + nummer;
            default:
                return "0x" + hex(r, 8).toUpperCase(Locale.ROOT);
        }
    }
}
