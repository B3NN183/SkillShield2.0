package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Generator des Features oracle-passwortluecke (Plan Kapitel 9, T-1; Anforderung AK-15): {@value #ANZAHL} Zeilen aus
 * Positiv- und Negativbausteinen mit fester Startzahl {@value #SEED}. Der Sollwert ergibt sich aus der Bauweise, nie
 * aus einem Scanner.
 *
 * <ul>
 * <li><b>Positiv</b> (rund 60 %): {@code [Vorspann]Anker [k Optionen] [Anfuehrung]Benutzer/Passwort@Ziel[Rest]} mit
 * k = 0 bis 8, Ankern in drei Schreibweisen (klein, GROSS, Gross), ohne, mit {@code "} und mit {@code '}, Benutzern
 * mit {@code _}, {@code $}, {@code #}, Passwoertern aus {@link SynthetischeGeheimnisse}, Zielen mit und ohne Port und
 * Punkt. Sollwert: Das Passwort ist geschuetzt ({@link Text#schutzStart()} bis {@link Text#schutzEnde()}).</li>
 * <li><b>Neun Optionen</b> (rund 10 %): dieselbe Bauweise mit k = 9. Sollwert: kein Passwortfund (Grenze B-1).</li>
 * <li><b>Negativ</b> (rund 30 %): Bausteine der acht Gruppen (a) bis (h) des Negativkorpus (Anker ohne Passwort,
 * {@code /nolog} und {@code / as sysdba}, Skriptaufrufe, Zeichenfolgen ohne Anker, Versionsangaben, Platzhalter, Zeilen
 * mit Datum und Ticketnummer, Fliesstext mit Anfuehrungszeichen), je mit 0 bis 9 Optionen und ohne oder mit
 * Anfuehrung. Sollwert: kein PASSWORT-Fund und kein Host- oder Dienstfund der Oracle-Regel. Kein Ziel hat einen Port
 * und keiner einen Punkt (Plan D-10).</li>
 * </ul>
 * Zu jeder Negativzeile gibt es einen {@link Text#zwilling() Zwilling} ohne Optionen: Er ist rein aus der Bauweise
 * entstanden und liefert im Scanner vor dem Feature keinen Fund der Oracle-Regeln; das ist der Beleg, dass der Baustein
 * selbst negativ ist und nicht erst die Optionen oder die Anfuehrung.
 *
 * <p>Alle Werte sind erfunden. Das {@code @}-Zeichen steht getrennt ({@link SynthetischeServer#AT}). Eingefroren ab
 * Abnahme T-1 samt Siegel (Plan D-12).
 */
final class OracleGenerator {

    static final long SEED = 20261210L;
    static final int ANZAHL = 100_000;

    /** Gruppen der Zeilen; {@link #POSITIV} und {@link #NEUN} sind die ersten beiden, dann (a) bis (h). */
    static final String POSITIV = "positiv";
    static final String NEUN = "neun";
    static final List<String> GRUPPEN = List.of("a", "b", "c", "d", "e", "f", "g", "h");

    /**
     * Eine Zeile.
     *
     * @param text         der Text
     * @param gruppe       {@link #POSITIV}, {@link #NEUN} oder (a) bis (h)
     * @param schutzStart  Beginn des geschuetzten Passworts, bei Negativzeilen und k = 9 -1
     * @param schutzEnde   Ende des geschuetzten Passworts, sonst -1
     * @param optionen     die Zahl der Optionen (0 bis 9)
     * @param anfuehrung   0 ohne, 1 {@code "}, 2 {@code '} unmittelbar vor dem Benutzer (nur Positivzeilen)
     * @param punkt        {@code true}, wenn das Ziel einen Punkt hat
     * @param zwilling     die Negativzeile ohne Optionen, sonst {@code null}
     */
    record Text(String text, String gruppe, int schutzStart, int schutzEnde, int optionen, int anfuehrung,
            boolean punkt, String zwilling) {

        boolean positiv() {
            return schutzStart >= 0;
        }

        /** {@code true}, wenn die Zeile mindestens drei Optionen oder eine Anfuehrung vor dem Benutzer hat. */
        boolean betroffen() {
            return optionen >= 3 || anfuehrung != 0;
        }

        /**
         * {@code true}, wenn der Benutzer {@code u$er1} ist: Der Bestandsfund Pfad ({@code pfad-umgebung}) deckt dann
         * schon heute die Zeichenfolge (Messung T-1).
         */
        boolean dollar() {
            return text.contains("$er1/");
        }

        /** Nur Gruppe und Zahlen, nie der Text. */
        @Override
        public String toString() {
            return "Text[" + gruppe + ",k=" + optionen + ",q=" + anfuehrung + "]";
        }
    }

    private static final String AT = SynthetischeServer.AT;
    private static final List<String> ANKER_WORT = List.of("sqlplus", "sqlldr", "expdp", "impdp");
    private static final List<String> ANKER_BEFEHL = List.of("connect", "conn");
    private static final List<String> OPTIONEN = List.of("-S", "-L", "-M", "-a", "-b", "-c", "-d", "-e", "-f",
            "-silent", "-nolog", "-R");
    private static final List<String> BENUTZER = List.of("scott", "system", "app_user", "u$er1", "ora#adm", "svc_db",
            "Hr");
    private static final List<String> PASSWOERTER = List.of(SynthetischeGeheimnisse.P1, SynthetischeGeheimnisse.P2,
            SynthetischeGeheimnisse.P3, SynthetischeGeheimnisse.P6, SynthetischeGeheimnisse.P7,
            SynthetischeGeheimnisse.P_DOLLAR, SynthetischeGeheimnisse.P_HUNTER, SynthetischeGeheimnisse.P_ORACLE);
    private static final List<String> ZIELE = List.of("dbx:1521/ABRX", "dbsrv-ora01:1521/ABRPROD", "ORCL", "dbx",
            "db01.kvbsp.local:1521/ABRPROD", "dbsrv-ora01.kvbsp.local");
    private static final List<String> VORSPANN_WORT = List.of("", "", "", "SQL> ", "$ ", "Aufruf: ", "Im Ticket: ",
            "Dann lief ");
    private static final List<String> VORSPANN_BEFEHL = List.of("", "", "SQL> ", "$ ", "# ");
    private static final List<String> REST = List.of("", "", "", " as sysdba", " directory=dump_dir", " > out.log");
    private static final List<String> NEGATIV_HOSTS = List.of("dbx", "ORCL", "db01", "dbsrv-ora01");
    private static final List<String> FREMDE_WERKZEUGE = List.of("tnsping", "ssh", "mysqlplus", "sqlplusx",
            "connection", "reconnect", "isql", "sqlplus2");

    private OracleGenerator() {
    }

    /** Die Zeilen des Generators ({@value #ANZAHL} Zeilen, Startzahl {@value #SEED}). */
    static List<Text> lauf() {
        return lauf(SEED, ANZAHL);
    }

    /** Die ersten {@code anzahl} Zeilen zur Startzahl {@code seed}. */
    static List<Text> lauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<Text> liste = new ArrayList<>(anzahl);
        for (int i = 0; i < anzahl; i++) {
            int wurf = r.nextInt(100);
            if (wurf < 60) {
                liste.add(positiv(r, r.nextInt(9), POSITIV));
            } else if (wurf < 70) {
                liste.add(positiv(r, 9, NEUN));
            } else {
                liste.add(negativ(r, GRUPPEN.get(r.nextInt(GRUPPEN.size()))));
            }
        }
        return List.copyOf(liste);
    }

    private static <T> T wahl(Random r, List<T> liste) {
        return liste.get(r.nextInt(liste.size()));
    }

    private static String optionen(Random r, int k) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < k; i++) {
            sb.append(' ').append(wahl(r, OPTIONEN));
        }
        return sb.toString();
    }

    private static String schreibung(Random r, String wort) {
        switch (r.nextInt(3)) {
            case 0:
                return wort;
            case 1:
                return wort.toUpperCase(Locale.ROOT);
            default:
                return Character.toUpperCase(wort.charAt(0)) + wort.substring(1);
        }
    }

    private static String quote(int art) {
        return art == 1 ? "\"" : art == 2 ? "'" : "";
    }

    private static Text positiv(Random r, int k, String gruppe) {
        boolean befehl = r.nextInt(4) == 0;
        String anker = schreibung(r, befehl ? wahl(r, ANKER_BEFEHL) : wahl(r, ANKER_WORT));
        String vorn = befehl ? wahl(r, VORSPANN_BEFEHL) : wahl(r, VORSPANN_WORT);
        int q = r.nextInt(3) == 0 ? 1 + r.nextInt(2) : 0;
        String benutzer = wahl(r, BENUTZER);
        String pw = wahl(r, PASSWOERTER);
        String ziel = wahl(r, ZIELE);
        String rest = wahl(r, REST);
        StringBuilder sb = new StringBuilder(vorn).append(anker).append(optionen(r, k)).append(' ').append(quote(q))
                .append(benutzer).append('/');
        int start = sb.length();
        sb.append(pw);
        int ende = sb.length();
        sb.append(AT).append(ziel);
        boolean schliessen = q != 0 && r.nextInt(10) < 7;
        if (q != 0 && schliessen && r.nextBoolean()) {
            sb.append(quote(q)).append(rest);
        } else {
            sb.append(rest);
            if (schliessen) {
                sb.append(quote(q));
            }
        }
        boolean punkt = ziel.indexOf('.') >= 0;
        boolean schutz = k <= 8;
        return new Text(sb.toString(), gruppe, schutz ? start : -1, schutz ? ende : -1, k, q, punkt, null);
    }

    private static Text negativ(Random r, String gruppe) {
        int k = r.nextInt(10);
        int q = r.nextInt(3);
        boolean befehl = r.nextInt(4) == 0;
        String anker = schreibung(r, befehl ? wahl(r, ANKER_BEFEHL) : wahl(r, ANKER_WORT));
        String vorn = befehl ? wahl(r, VORSPANN_BEFEHL) : wahl(r, VORSPANN_WORT);
        String opt = optionen(r, k);
        String host = wahl(r, NEGATIV_HOSTS);
        String benutzer = wahl(r, BENUTZER);
        String[] teile;
        switch (gruppe) {
            case "a":
                teile = r.nextBoolean() ? new String[] {vorn + anker, opt, " " + quote(q) + benutzer + AT + host
                        + quote(q)} : new String[] {vorn + anker, opt, " " + quote(q) + benutzer + quote(q)};
                break;
            case "b":
                String[] formen = {"/nolog", "/ as sysdba", "/@" + host, "/ as sysdba "};
                teile = new String[] {vorn + anker, opt, " " + quote(q) + wahl(r, List.of(formen)) + quote(q)};
                break;
            case "c":
                String[] skripte = {AT + "skript.sql", AT + AT + "x.sql", AT + "C:\\sql\\a.sql",
                    AT + "/opt/sql/b.sql"};
                teile = new String[] {vorn + anker, opt, " " + quote(q) + wahl(r, List.of(skripte)) + quote(q)};
                break;
            case "d":
                String tool = wahl(r, FREMDE_WERKZEUGE);
                String[] fremde = {"a/b@c", benutzer + "/" + wahl(r, PASSWOERTER) + AT + host, "/opt/oracle/bin",
                    "x/y"};
                teile = new String[] {vorn + tool, opt, " " + quote(q) + wahl(r, List.of(fremde)) + quote(q)};
                break;
            case "e":
                String[] versionen = {"-V", "-version", "-v", "-h"};
                teile = new String[] {vorn + anker, opt, " " + wahl(r, List.of(versionen))};
                break;
            case "f":
                String[] platzhalter = {"<passwort>", "***", "${DB_PASS}", "%DB_PASS%", "<pw>", "xxx"};
                teile = new String[] {vorn + anker, opt, " " + quote(q) + benutzer + "/" + wahl(r, List.of(platzhalter))
                    + AT + host + quote(q)};
                break;
            case "g":
                String[] kennungen = {"CHG0012345", "INC0004711", "RITM0001234", "SD-4711"};
                String[] daten = {"12.02.2026", "2026-02-12", "03.11.2026 14:30"};
                teile = new String[] {"Ticket " + wahl(r, List.of(kennungen)) + " vom " + wahl(r, List.of(daten))
                    + ": " + vorn.replace("Dann lief ", "") + anker, opt, " " + quote(q) + benutzer + AT + host
                    + quote(q) + " gestartet"};
                break;
            default:
                return fliesstext(r, k, anker, opt);
        }
        String text = teile[0] + teile[1] + teile[2];
        String zwilling = teile[0] + teile[2];
        return new Text(text, gruppe, -1, -1, k, q, false, zwilling);
    }

    /** Gruppe (h): Fliesstext mit Anfuehrungszeichen und den Woertern der Anker (kein Aufruf). */
    private static Text fliesstext(Random r, int k, String anker, String opt) {
        String[] saetze = {"Bitte \"%A\" nicht mehr benutzen", "Der Befehl \"%A\" fehlt in der Liste",
            "Er sagte \"%A\" und ging", "Das Wort '%A' steht im Text", "%A%O \"Hilfe\" aufrufen",
            "%A%O \"Datei/Seite\" lesen", "%A%O 'Hilfe' lesen", "%A%O \"Handbuch\" oeffnen",
            "Die Option \"-S\" von %A ist leise"};
        String satz = wahl(r, List.of(saetze));
        boolean mitOptionen = satz.contains("%O");
        String text = satz.replace("%A", anker).replace("%O", opt);
        String zwilling = satz.replace("%A", anker).replace("%O", "");
        return new Text(text, "h", -1, -1, mitOptionen ? k : 0, 1, false, mitOptionen ? zwilling : text);
    }
}
