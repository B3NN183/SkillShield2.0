package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Negativ-Generator (Plan server-hosts-erkennung, Kapitel 7.3, T-2; Anforderung AK-39): 100 000 zufaellige Saetze,
 * in denen kein Fund dieses Features entstehen darf (kein HOST, kein DBDIENST, keine IPv6-Adresse). Zehn Arten:
 * <ol>
 * <li>{@link Art#WORTSATZ}: Woerter der synthetischen Wortliste ({@code geheimnis/wortliste.txt}, ohne die fuenf
 * internen Suffixe);</li>
 * <li>{@link Art#DATEINAME}: Dateinamen mit zufaelligen Endungen (nie eines der fuenf Suffixe);</li>
 * <li>{@link Art#BEZEICHNER}: Bezeichner der Form {@code Wort.Wort} und {@code Wort.Wort.Wort};</li>
 * <li>{@link Art#KETTE}: Ketten aus drei bis sechs Labels, deren letztes Label kein internes Suffix ist (reservierte
 * oder Datei-Endungen; bei {@code de}, {@code com}, {@code org}, {@code net} steht davor {@code example} oder
 * {@code kvbsp});</li>
 * <li>{@link Art#VERSION}, {@link Art#DATUM}, {@link Art#NUMMER} (Ticket- und Aenderungsnummern),
 * {@link Art#UHRZEIT};</li>
 * <li>{@link Art#DOPPELPUNKT}: Folgen aus zwei bis sieben Hexadezimal-Gruppen, getrennt durch einzelne Doppelpunkte,
 * ohne {@code ::} (nie acht Gruppen, nie eine IPv6-Adresse);</li>
 * <li>{@link Art#KONTEXT}: Kontextwort ({@code Server}, {@code Host}, ...) mit einem gewoehnlichen Wort.</li>
 * </ol>
 * Jeder Wert steht in einem Rahmensatz. Keine Zeichenfolge enthaelt ein {@code @}, eine IPv4-Adresse oder eine
 * Ziffernfolge ab neun Stellen.
 *
 * <p>Der Generator ist deterministisch (fester Seed {@link #SEED}); ein kurzer Lauf ist Praefix des laengeren. Er
 * enthaelt nur Woerter, Zahlen und Fachformen. Eingefroren ab Abnahme T-2 samt Seed, Listen und Reihenfolge der
 * Zufallsaufrufe (die Siegel in {@code ServerGeneratorTest} sichern das).
 */
final class ServerNegativGenerator {

    /** Fester Seed des Negativ-Generators. */
    static final long SEED = 20261202L;

    /** Zahl der erzeugten Saetze (AK-39). */
    static final int ANZAHL = 100_000;

    /** Zahl der ersten Saetze, ueber die das kurze Siegel gebildet wird. */
    static final int SIEGEL_ANZAHL = 1000;

    /** Die Arten der Saetze. */
    enum Art {
        WORTSATZ, DATEINAME, BEZEICHNER, KETTE, VERSION, DATUM, NUMMER, UHRZEIT, DOPPELPUNKT, KONTEXT
    }

    private static final String AE = String.valueOf((char) 0xE4);
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String W = "{W}";

    private static final Set<String> SUFFIXE = Set.copyOf(SynthetischeServer.SUFFIXE);

    private static final List<String> RAHMEN = List.of(W, "Hinweis: " + W, "Im Ticket steht " + W + ".",
            "Siehe " + W + " im Wiki.", "Bitte " + W + " pr" + UE + "fen.", "Der Wert " + W + " ist bekannt.",
            "(" + W + ")", "\"" + W + "\"", "Zeile 1: " + W, "Fehler bei " + W + ", bitte melden.",
            "Kommentar: " + W + " wurde ge" + AE + "ndert.", W + " und danach Neustart.", "Notiz " + W + ";",
            "Beim Start von " + W + " erscheint eine Warnung.", "Das Problem betrifft " + W + " nicht.",
            "Danke f" + UE + "r " + W + "!", "Ist das " + W + "?", W + ".");

    private static final List<String> ENDUNGEN = List.of("log", "txt", "json", "xml", "csv", "pdf", "docx", "xlsx",
            "bak", "tmp", "cfg", "conf", "ini", "yaml", "yml", "zip", "gz", "tar", "sh", "bat", "ps1", "exe", "dll",
            "jar", "java", "py", "js", "html", "sql", "md", "properties");

    private static final List<String> MITTEL = List.of("config", "settings", "prod", "backup", "override", "old",
            "default", "test", "v2", "final");

    /** Letzte Labels ohne internes Suffix. */
    private static final List<String> LETZTE_LABELS = List.of("example", "invalid", "test", "json", "log", "bak",
            "txt", "xml", "cfg", "tmp", "csv", "zip", "html", "sql", "yaml", "md", "pdf", "de", "com", "org", "net");

    private static final Set<String> OEFFENTLICH = Set.of("de", "com", "org", "net");

    private static final List<String> TICKET_VORSILBEN = List.of("CHG", "INC", "REQ", "PRB", "ITSM", "TASK",
            "KVBSP-", "JIRA-");

    private static final List<String> KONTEXTWOERTER = List.of("Server", "Host", "Rechner", "Datenbankdienst",
            "Datenbank", "Verbindung", "Dienst");

    /** Das Ergebnis eines Laufs mit der Zahl der Saetze je Art. */
    record Lauf(List<String> texte, int[] jeArt) {

        /** Nur Zahlen, nie ein Text. */
        @Override
        public String toString() {
            return "Lauf[texte=" + texte.size() + "]";
        }
    }

    private ServerNegativGenerator() {
    }

    /** Die Woerter der Wortliste ohne die fuenf internen Suffixe (Dateireihenfolge, ohne Doppelte). */
    static List<String> woerter() {
        List<String> liste = new ArrayList<>();
        for (String wort : GeheimnisNegativGenerator.woerter()) {
            if (!SUFFIXE.contains(wort.toLowerCase(Locale.ROOT))) {
                liste.add(wort);
            }
        }
        return List.copyOf(liste);
    }

    /** Die Woerter, die nur aus ASCII-Buchstaben bestehen (fuer Labels und Dateinamen). */
    static List<String> asciiWoerter() {
        List<String> liste = new ArrayList<>();
        for (String wort : woerter()) {
            boolean ascii = true;
            for (int i = 0; i < wort.length(); i++) {
                char c = wort.charAt(i);
                ascii &= (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
            }
            if (ascii) {
                liste.add(wort.toLowerCase(Locale.ROOT));
            }
        }
        return List.copyOf(liste);
    }

    /** Erzeugt {@link #ANZAHL} Saetze mit dem festen Seed. */
    static Lauf lauf() {
        return lauf(SEED, ANZAHL);
    }

    /** Erzeugt {@code anzahl} Saetze mit dem Seed {@code seed}; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf lauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<String> woerter = woerter();
        List<String> ascii = asciiWoerter();
        List<String> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[Art.values().length];
        for (int i = 0; i < anzahl; i++) {
            Art art = Art.values()[r.nextInt(Art.values().length)];
            String wert = wert(r, art, woerter, ascii);
            texte.add(RAHMEN.get(r.nextInt(RAHMEN.size())).replace(W, wert));
            jeArt[art.ordinal()]++;
        }
        return new Lauf(texte, jeArt);
    }

    private static String wert(Random r, Art art, List<String> woerter, List<String> ascii) {
        switch (art) {
            case WORTSATZ:
                return wortsatz(r, woerter);
            case DATEINAME:
                return dateiname(r, ascii);
            case BEZEICHNER:
                return bezeichner(r, ascii);
            case KETTE:
                return kette(r, ascii);
            case VERSION:
                return version(r);
            case DATUM:
                return datum(r);
            case NUMMER:
                return nummer(r);
            case UHRZEIT:
                return uhrzeit(r);
            case DOPPELPUNKT:
                return doppelpunkt(r);
            default:
                return kontext(r, woerter);
        }
    }

    private static String wortsatz(Random r, List<String> woerter) {
        int n = 3 + r.nextInt(7);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(woerter.get(r.nextInt(woerter.size())));
        }
        return sb.toString();
    }

    private static String ziffern(Random r, int laenge) {
        StringBuilder sb = new StringBuilder(laenge);
        for (int i = 0; i < laenge; i++) {
            sb.append((char) ('0' + r.nextInt(10)));
        }
        return sb.toString();
    }

    private static String zweistellig(int zahl) {
        return zahl < 10 ? "0" + zahl : String.valueOf(zahl);
    }

    private static String dateiname(Random r, List<String> ascii) {
        StringBuilder sb = new StringBuilder(ascii.get(r.nextInt(ascii.size())));
        switch (r.nextInt(4)) {
            case 0:
                sb.append('_').append(ziffern(r, 1 + r.nextInt(4)));
                break;
            case 1:
                sb.append('-').append(ascii.get(r.nextInt(ascii.size())));
                break;
            default:
                break;
        }
        if (r.nextInt(4) == 0) {
            sb.append('.').append(MITTEL.get(r.nextInt(MITTEL.size())));
        }
        sb.append('.').append(ENDUNGEN.get(r.nextInt(ENDUNGEN.size())));
        if (r.nextInt(6) == 0) {
            sb.append('.').append(r.nextBoolean() ? "bak" : String.valueOf(1 + r.nextInt(5)));
        }
        return sb.toString();
    }

    private static String grossgeschrieben(String wort) {
        return Character.toUpperCase(wort.charAt(0)) + wort.substring(1);
    }

    private static String bezeichner(Random r, List<String> ascii) {
        int teile = 2 + r.nextInt(2);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < teile; i++) {
            if (i > 0) {
                sb.append('.');
            }
            sb.append(grossgeschrieben(ascii.get(r.nextInt(ascii.size()))));
        }
        return sb.toString();
    }

    private static String label(Random r, List<String> ascii) {
        String wort = ascii.get(r.nextInt(ascii.size()));
        switch (r.nextInt(4)) {
            case 0:
                return wort + ziffern(r, 1 + r.nextInt(2));
            case 1:
                return wort + "-" + ascii.get(r.nextInt(ascii.size()));
            default:
                return wort;
        }
    }

    private static String kette(Random r, List<String> ascii) {
        int labels = 3 + r.nextInt(4);
        String letztes = LETZTE_LABELS.get(r.nextInt(LETZTE_LABELS.size()));
        List<String> teile = new ArrayList<>();
        for (int i = 0; i < labels - 1; i++) {
            teile.add(label(r, ascii));
        }
        if (OEFFENTLICH.contains(letztes)) {
            teile.set(labels - 2, r.nextBoolean() ? "example" : "kvbsp");
        }
        teile.add(letztes);
        String kette = String.join(".", teile);
        return r.nextInt(5) == 0 ? kette.toUpperCase(Locale.ROOT) : kette;
    }

    private static String version(Random r) {
        StringBuilder sb = new StringBuilder();
        if (r.nextBoolean()) {
            sb.append(r.nextBoolean() ? "v" : "Version ");
        }
        sb.append(r.nextInt(21)).append('.').append(r.nextInt(31));
        if (r.nextBoolean()) {
            sb.append('.').append(r.nextInt(100));
        }
        switch (r.nextInt(5)) {
            case 0:
                sb.append("-rc").append(1 + r.nextInt(12));
                break;
            case 1:
                sb.append("-beta").append(1 + r.nextInt(4));
                break;
            case 2:
                sb.append("-SNAPSHOT");
                break;
            default:
                break;
        }
        return sb.toString();
    }

    private static String datum(Random r) {
        int jahr = 2020 + r.nextInt(11);
        int monat = 1 + r.nextInt(12);
        int tag = 1 + r.nextInt(28);
        switch (r.nextInt(4)) {
            case 0:
                return jahr + "-" + zweistellig(monat) + "-" + zweistellig(tag);
            case 1:
                return zweistellig(tag) + "." + zweistellig(monat) + "." + jahr;
            case 2:
                return zweistellig(tag) + "." + zweistellig(monat) + "." + zweistellig(jahr % 100);
            default:
                return jahr + "-" + zweistellig(monat) + "-" + zweistellig(tag) + "T" + zweistellig(r.nextInt(24))
                        + ":" + zweistellig(r.nextInt(60)) + ":" + zweistellig(r.nextInt(60));
        }
    }

    private static String nummer(Random r) {
        switch (r.nextInt(3)) {
            case 0:
                return "Ticket #" + ziffern(r, 4 + r.nextInt(3));
            case 1:
                return TICKET_VORSILBEN.get(r.nextInt(TICKET_VORSILBEN.size())) + ziffern(r, 3 + r.nextInt(5));
            default:
                return "Port " + (1 + r.nextInt(65535));
        }
    }

    private static String uhrzeit(Random r) {
        String zeit = zweistellig(r.nextInt(24)) + ":" + zweistellig(r.nextInt(60));
        switch (r.nextInt(3)) {
            case 0:
                return zeit;
            case 1:
                return zeit + ":" + zweistellig(r.nextInt(60));
            default:
                return zeit + ":" + zweistellig(r.nextInt(60)) + "." + ziffern(r, 3);
        }
    }

    private static String doppelpunkt(Random r) {
        String hex = "0123456789abcdefABCDEF";
        int gruppen = 2 + r.nextInt(6);
        StringBuilder sb = new StringBuilder();
        for (int g = 0; g < gruppen; g++) {
            if (g > 0) {
                sb.append(':');
            }
            int laenge = 1 + r.nextInt(4);
            for (int i = 0; i < laenge; i++) {
                sb.append(hex.charAt(r.nextInt(hex.length())));
            }
        }
        return sb.toString();
    }

    private static String kontext(Random r, List<String> woerter) {
        String k = KONTEXTWOERTER.get(r.nextInt(KONTEXTWOERTER.size()));
        String wort = woerter.get(r.nextInt(woerter.size()));
        switch (r.nextInt(3)) {
            case 0:
                return k + " " + wort;
            case 1:
                return k + ": " + wort;
            default:
                return "Der " + k + " " + wort + " l" + AE + "uft nicht mehr.";
        }
    }
}
