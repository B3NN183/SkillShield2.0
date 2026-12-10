package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Positivkorpus des Features oracle-passwortluecke (Plan Kapitel 9, T-1; Anforderung AK-14, AK-5): synthetische
 * Aufrufe mit Anker, 0 bis 8 Optionen, mit und ohne Anfuehrungszeichen um die Angabe, Benutzern mit {@code _},
 * {@code $}, {@code #}, Passwoertern mit Sonderzeichen, Zielen mit und ohne Punkt und Port, Anker in mehreren
 * Schreibweisen (Plan D-9 a bis e). Jeder Fall nennt Fall-ID, Kategorie, den Text, den geschuetzten Teil
 * ({@link Fall#schutz()}: das Passwort, in der Kategorie {@link #NUR_ZIEL} der Host), die Zahl der Optionen und die Art
 * der Anfuehrung. Ein Fall ist <b>betroffen</b>, wenn er mindestens drei Optionen oder eine Anfuehrung hat; der
 * Pruefstand haelt das gegen {@code OracleStand.betroffen} fest.
 *
 * <p>Alle Werte sind erfunden: Beispielpasswoerter stammen aus {@link SynthetischeGeheimnisse}, das {@code @}-Zeichen
 * steht getrennt ({@link SynthetischeServer#AT}), Hostnamen nur mit {@code kvbsp.local}. Meldungen nennen nur die
 * Fall-ID.
 *
 * <p>Eingefroren ab Abnahme T-1 (Plan D-12): Ein Treffer im Korpus aendert die Regel, nie den Korpus.
 */
final class OraclePositivKorpus {

    static final String OPTIONEN = "OPTIONEN";
    static final String ANKER = "ANKER";
    static final String DOTZIEL = "DOTZIEL";
    static final String BENUTZER = "BENUTZER";
    static final String PASSWORT = "PASSWORT";
    static final String SCHREIBUNG = "SCHREIBUNG";
    static final String PROMPT = "PROMPT";
    static final String ENDE = "ENDE";
    static final String GRENZE = "GRENZE";
    static final String NUR_ZIEL = "NUR_ZIEL";
    static final String OHNE_PORT = "OHNE_PORT";

    static final List<String> KATEGORIEN = List.of(OPTIONEN, ANKER, DOTZIEL, BENUTZER, PASSWORT, SCHREIBUNG, PROMPT,
            ENDE, GRENZE, NUR_ZIEL, OHNE_PORT);

    private static final String AT = SynthetischeServer.AT;
    private static final String P = SynthetischeGeheimnisse.P_ORACLE;
    private static final String HOST = "dbx";
    private static final String ZIEL = HOST + ":1521/ABRX";
    private static final String HOST_PUNKT = "dbsrv-ora01." + SynthetischeServer.DOMAENE;
    private static final String ZIEL_PUNKT = HOST_PUNKT + ":1521/" + SynthetischeServer.DIENST;
    private static final List<String> OPTIONSWOERTER = List.of("-S", "-L", "-M", "-a", "-b", "-c", "-d", "-e");

    /**
     * Ein Fall des Positivkorpus.
     *
     * @param id         Fall-ID (Kategorie und laufende Nummer), die einzige Angabe in Testmeldungen
     * @param kategorie  eine der {@link #KATEGORIEN}
     * @param text       der Text (steht nie in einer Meldung)
     * @param schutz     der Teil des Textes, der geschuetzt sein muss (kommt genau einmal im Text vor)
     * @param optionen   die Zahl der Optionen zwischen Anker und Angabe
     * @param anfuehrung 0 ohne, 1 mit {@code "}, 2 mit {@code '} unmittelbar vor dem Benutzer
     * @param punkt      {@code true}, wenn das Ziel einen Punkt hat (E-Mail-Fund wie G-6)
     */
    record Fall(String id, String kategorie, String text, String schutz, int optionen, int anfuehrung,
            boolean punkt) {

        /** Nur die ID, nie Text oder Werte. */
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }

        /** {@code true}, wenn der Fall mindestens drei Optionen oder eine Anfuehrung hat. */
        boolean betroffen() {
            return optionen >= 3 || anfuehrung != 0;
        }

        /**
         * {@code true}, wenn der Benutzer ein {@code $} enthaelt ({@code app$x}): Der Bestandsfund Pfad
         * ({@code pfad-umgebung}, Umgebungsvariable {@code $x/...}) deckt dann schon heute die Zeichenfolge (Messung
         * T-1).
         */
        boolean dollar() {
            return text.contains("$x/");
        }

        /** {@code true}, wenn der geschuetzte Teil das Passwort ist (sonst der Host). */
        boolean istPasswort() {
            return !NUR_ZIEL.equals(kategorie);
        }
    }

    private OraclePositivKorpus() {
    }

    private static String optionen(int k) {
        return k == 0 ? "" : " " + String.join(" ", OPTIONSWOERTER.subList(0, k));
    }

    private static String quote(int art) {
        return art == 1 ? "\"" : art == 2 ? "'" : "";
    }

    /** Baut {@code anker [optionen] [q]benutzer/passwort@ziel[tail][q]}. */
    private static String zeile(String vorn, String anker, int k, int q, String angabe, String tail,
            boolean schliessen) {
        return vorn + anker + optionen(k) + " " + quote(q) + angabe + tail + (schliessen ? quote(q) : "");
    }

    private static String angabe(String benutzer, String pw, String ziel) {
        return benutzer + "/" + pw + AT + ziel;
    }

    private static void fall(List<Fall> liste, String kat, String text, String schutz, int k, int q, boolean punkt) {
        int nr = 1;
        for (Fall f : liste) {
            if (f.kategorie().equals(kat)) {
                nr++;
            }
        }
        liste.add(new Fall(kat + "-" + String.format("%02d", nr), kat, text, schutz, k, q, punkt));
    }

    /** Die Faelle des Positivkorpus in fester Reihenfolge. */
    static List<Fall> faelle() {
        List<Fall> f = new ArrayList<>();
        String konto = angabe("scott", P, ZIEL);
        String kontoPunkt = angabe("scott", P, ZIEL_PUNKT);
        // OPTIONEN: k = 0 bis 8, ohne, mit " und mit ' (AK-1 bis AK-3, AK-6, AK-8)
        for (int k = 0; k <= 8; k++) {
            for (int q = 0; q <= 2; q++) {
                fall(f, OPTIONEN, zeile("", "sqlplus", k, q, konto, "", true), P, k, q, false);
            }
        }
        // ANKER: sechs Anker, k = 0, 3 und 8 ohne Anfuehrung, k = 0 mit Anfuehrung (AK-4, AK-7)
        for (String anker : List.of("sqlplus", "sqlldr", "expdp", "impdp", "connect", "conn")) {
            for (int k : new int[] {0, 3, 8}) {
                fall(f, ANKER, zeile("", anker, k, 0, konto, "", true), P, k, 0, false);
            }
            fall(f, ANKER, zeile("", anker, 0, 1, konto, "", true), P, 0, 1, false);
        }
        // DOTZIEL: Punkt im Hostnamen, der Bestandsfund E-Mail deckt die Zeichenfolge (V-2, OF-5, G-6)
        for (int k : new int[] {0, 3, 8}) {
            for (int q = 0; q <= 2; q++) {
                fall(f, DOTZIEL, zeile("", "sqlplus", k, q, kontoPunkt, "", true), P, k, q, true);
            }
        }
        // BENUTZER: Unterstrich, Dollar, Raute
        for (String benutzer : List.of("u_ser", "app$x", "ora#1")) {
            fall(f, BENUTZER, zeile("", "sqlplus", 3, 0, angabe(benutzer, P, ZIEL), "", true), P, 3, 0, false);
            fall(f, BENUTZER, zeile("", "sqlplus", 0, 1, angabe(benutzer, P, ZIEL), "", true), P, 0, 1, false);
        }
        // PASSWORT: Sonderzeichen in Passwoertern
        for (String pw : List.of(SynthetischeGeheimnisse.P1, SynthetischeGeheimnisse.P2, SynthetischeGeheimnisse.P3,
                SynthetischeGeheimnisse.P6, SynthetischeGeheimnisse.P7, SynthetischeGeheimnisse.P_DOLLAR,
                SynthetischeGeheimnisse.P_HUNTER)) {
            fall(f, PASSWORT, zeile("", "sqlplus", 4, 0, angabe("scott", pw, ZIEL), "", true), pw, 4, 0, false);
        }
        for (String pw : List.of(SynthetischeGeheimnisse.P1, SynthetischeGeheimnisse.P2,
                SynthetischeGeheimnisse.P_DOLLAR)) {
            fall(f, PASSWORT, zeile("", "sqlplus", 0, 1, angabe("scott", pw, ZIEL), "", true), pw, 0, 1, false);
        }
        // SCHREIBUNG: Gross- und Kleinschreibung des Ankers
        for (String anker : List.of("SQLPLUS", "Sqlplus", "EXPDP", "Conn")) {
            fall(f, SCHREIBUNG, zeile("", anker, 3, 0, konto, "", true), P, 3, 0, false);
        }
        fall(f, SCHREIBUNG, zeile("", "SQLPLUS", 0, 1, konto, "", true), P, 0, 1, false);
        fall(f, SCHREIBUNG, zeile("", "Sqlplus", 5, 2, konto, "", true), P, 5, 2, false);
        // PROMPT: Eingabeaufforderung vor dem Anker
        for (String prompt : List.of("SQL> ", "$ ", "# ")) {
            fall(f, PROMPT, zeile(prompt, "conn", 3, 0, konto, "", true), P, 3, 0, false);
        }
        fall(f, PROMPT, zeile("$ ", "sqlplus", 0, 1, konto, "", true), P, 0, 1, false);
        // ENDE: Zeichenfolge hinter dem Ziel und fehlendes schliessendes Zeichen (AK-7, AK-9, AK-10)
        fall(f, ENDE, zeile("", "expdp", 0, 1, angabe("system", P, ZIEL), "\" directory=dump_dir", false), P, 0, 1,
                false);
        fall(f, ENDE, zeile("", "sqlplus", 0, 1, konto, " as sysdba", true), P, 0, 1, false);
        fall(f, ENDE, zeile("", "sqlplus", 0, 1, konto, "", false), P, 0, 1, false);
        fall(f, ENDE, zeile("", "sqlplus", 3, 2, konto, "", false), P, 3, 2, false);
        // GRENZE: Passwort in Anfuehrung (G-18) und Anfuehrung um die ganze Angabe mit Passwort in Anfuehrung (D-9 e)
        String pwAt = SynthetischeGeheimnisse.P_ORACLE_MIT_AT;
        fall(f, GRENZE, "sqlplus scott/\"" + pwAt + "\"" + AT + ZIEL, pwAt, 0, 0, false);
        fall(f, GRENZE, "sqlplus -S -L -M scott/\"" + pwAt + "\"" + AT + ZIEL, pwAt, 3, 0, false);
        fall(f, GRENZE, "sqlplus \"scott/\"" + pwAt + "\"" + AT + ZIEL + "\"", pwAt, 0, 1, false);
        // NUR_ZIEL: Benutzer mit @ ohne Passwort (P-4); geschuetzt ist der Host (D-10)
        for (int k : new int[] {0, 3, 8}) {
            for (int q = 0; q <= 1; q++) {
                fall(f, NUR_ZIEL, zeile("", "sqlplus", k, q, "scott" + AT + ZIEL, "", true), HOST, k, q, false);
            }
        }
        for (int q = 0; q <= 1; q++) {
            fall(f, NUR_ZIEL, zeile("", "sqlplus", 3, q, "scott" + AT + ZIEL_PUNKT, "", true), HOST_PUNKT, 3, q,
                    true);
        }
        // OHNE_PORT: Ziel ohne Port, nur das Passwort ist ein Fund (Host und Dienst brauchen den Port)
        for (int q = 0; q <= 1; q++) {
            fall(f, OHNE_PORT, zeile("", "sqlplus", 3, q, angabe("scott", P, "ORCL"), "", true), P, 3, q, false);
        }
        return List.copyOf(f);
    }
}
