package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.geheimnis.PasswortRecognizer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Abgleich der Anker der Oracle-Regel mit der Verbindungsregel der Geheimnis-Erkennung (Plan
 * server-hosts-erkennung, OF-6, T-5): Fuer jeden Anker, mit und ohne Optionen, gross und klein, findet der
 * {@code PasswortRecognizer} das Passwort und der {@code ServerRecognizer} Host und Dienst in derselben Zeile. Die
 * Anker-Konstanten der Oracle-Regel sind eigene Listen (die Verbindungsregel ist paketintern und versiegelt); dieser
 * Test haelt sie gleich. Die Woerter {@code connect} und {@code conn} stehen am Zeilenanfang (dort wertet die
 * Verbindungsregel sie aus). Alle Werte sind erfunden; Meldungen nennen keinen Text.
 */
class OracleAnkerAbgleichTest {

    private static final String AT = SynthetischeServer.AT;
    private static final String P3 = SynthetischeServer.P3;
    private static final String ZIEL = "dbsrv-ora01:1521/" + SynthetischeServer.DIENST;
    private static final PasswortRecognizer PASSWORT = new PasswortRecognizer();
    private static final ServerRecognizer SERVER = new ServerRecognizer();

    private static final List<String> WORT_ANKER = List.of("sqlplus", "sqlldr", "expdp", "impdp", "connect", "conn");
    private static final List<String> OPTIONEN = List.of("", " -S", " -S -L");

    /** Typ und Bereich der Funde, nie der Wert (Meldungen ohne Klartext). */
    private static List<String> werte(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(f.type().name() + "[" + f.start() + "," + f.end() + ")");
        }
        return liste;
    }

    private static String bereich(String typ, String zeile, String wert) {
        int von = zeile.indexOf(wert);
        return typ + "[" + von + "," + (von + wert.length()) + ")";
    }

    private static String grossKlein(String wort, int variante) {
        switch (variante) {
            case 0:
                return wort;
            case 1:
                return wort.toUpperCase(java.util.Locale.ROOT);
            default:
                return Character.toUpperCase(wort.charAt(0)) + wort.substring(1);
        }
    }

    private static void pruefeZeile(String zeile) {
        assertEquals(List.of(bereich("PASSWORT", zeile, P3)), werte(PASSWORT.detect(zeile)), "Passwort in der Zeile");
        assertEquals(List.of(bereich("HOST", zeile, "dbsrv-ora01"),
                bereich("DBDIENST", zeile, SynthetischeServer.DIENST)),
                werte(SERVER.detect(zeile)), "Host und Dienst in der Zeile");
    }

    @Test
    void wortAnker_mitUndOhneOptionen_grossUndKlein_passwortUndZielInDerselbenZeile() {
        int geprueft = 0;
        for (String anker : WORT_ANKER) {
            for (int v = 0; v < 3; v++) {
                for (String option : OPTIONEN) {
                    pruefeZeile(grossKlein(anker, v) + option + " scott/" + P3 + AT + ZIEL);
                    geprueft++;
                }
            }
        }
        assertEquals(54, geprueft);
    }

    @Test
    void wortAnker_hinterEinemPrompt_beideRegelnFinden() {
        for (String prompt : List.of("SQL> ", "RMAN> ", "$ ", "# ")) {
            pruefeZeile(prompt + "conn scott/" + P3 + AT + ZIEL);
            pruefeZeile(prompt + "sqlplus -S scott/" + P3 + AT + ZIEL);
        }
    }

    @Test
    void jdbcAnker_gleichUndKlein_beideRegelnFinden() {
        for (String anker : List.of("jdbc:oracle:thin:", "jdbc:oracle:oci:", "JDBC:ORACLE:THIN:",
                "Jdbc:Oracle:Oci:")) {
            pruefeZeile(anker + "scott/" + P3 + AT + ZIEL);
        }
    }

    private static String optionen(int k) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < k; i++) {
            sb.append(" -").append((char) ('a' + i));
        }
        return sb.toString();
    }

    // Umgestellt durch oracle-passwortluecke T-2: alte Erwartung (drei Optionen: keine Regel findet) wandert nach
    // neunOptionen_keineRegelFindet; neu: bis acht Optionen finden beide Regeln.
    @Test
    void dreiBisAchtOptionen_beideRegelnFinden() {
        for (int k = 3; k <= 8; k++) {
            pruefeZeile("sqlplus" + optionen(k) + " scott/" + P3 + AT + ZIEL);
        }
        pruefeZeile("sqlplus -S -L -M scott/" + P3 + AT + ZIEL);
    }

    @Test
    void neunOptionen_keineRegelFindet() {
        for (String zeile : List.of("sqlplus" + optionen(9) + " scott/" + P3 + AT + ZIEL,
                "sqlplus -S -L -M -a -b -c -d -e -f scott/" + P3 + AT + ZIEL)) {
            assertEquals(List.of(), SERVER.detect(zeile));
            assertEquals(List.of(), PASSWORT.detect(zeile));
        }
    }

    @Test
    void nullBisNeunOptionen_ohneUndMitAnfuehrung_sechsAnker_dreiSchreibweisen_beideRegelnGleich() {
        int geprueft = 0;
        for (String anker : WORT_ANKER) {
            for (int v = 0; v < 3; v++) {
                for (int k = 0; k <= 9; k++) {
                    for (String q : List.of("", "\"", "'")) {
                        String zeile = grossKlein(anker, v) + optionen(k) + " " + q + "scott/" + P3 + AT + ZIEL;
                        if (k <= 8) {
                            pruefeZeile(zeile);
                        } else {
                            assertEquals(List.of(), SERVER.detect(zeile), "Server, k=9");
                            assertEquals(List.of(), PASSWORT.detect(zeile), "Passwort, k=9");
                        }
                        geprueft++;
                    }
                }
            }
        }
        assertEquals(540, geprueft);
    }

    @Test
    void anfuehrungUmDieAngabe_jdbcAnker_beideRegelnFinden() {
        for (String q : List.of("\"", "'")) {
            pruefeZeile("jdbc:oracle:thin:" + q + "scott/" + P3 + AT + ZIEL);
        }
    }

    @Test
    void ohneAnker_keineRegelFindet() {
        String zeile = "scott/" + P3 + AT + ZIEL;
        assertEquals(List.of(), SERVER.detect(zeile));
        assertEquals(List.of(), PASSWORT.detect(zeile));
    }

    @Test
    void benutzerGrenzen_beideRegelnGleich() {
        String lang = "u" + "a".repeat(30);
        for (String benutzer : List.of("scott", "u" + "a".repeat(29), lang, "1scott")) {
            String zeile = "sqlplus " + benutzer + "/" + P3 + AT + ZIEL;
            assertEquals(PASSWORT.detect(zeile).isEmpty(), SERVER.detect(zeile).isEmpty(),
                    "Benutzer " + benutzer.length());
        }
        assertTrue(SERVER.detect("sqlplus scott/" + P3 + AT + ZIEL).size() == 2);
    }
}
