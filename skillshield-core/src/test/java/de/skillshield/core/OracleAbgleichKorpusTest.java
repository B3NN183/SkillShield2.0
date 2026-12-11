package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.OraclePositivKorpus.Fall;
import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.geheimnis.PasswortRecognizer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Abgleich beider Oracle-Regeln und Gleichheitsregel fuer die Anfuehrung ueber den Positivkorpus und den Generator
 * (Plan oracle-passwortluecke, D-7, D-9, T-2; Anforderung AK-5, AK-11):
 * <ul>
 * <li>Die Verbindungsregel (Passwort) und die Oracle-Regel (Host, Dienst) arbeiten an denselben Zeilen: In jeder
 * Positivzeile mit Port im Ziel, in der ein Passwort steht, findet der {@code PasswortRecognizer} das Passwort und
 * der {@code ServerRecognizer} Host und Dienst; in jeder Negativzeile findet keiner etwas.</li>
 * <li>Gleichheitsregel (D-9): Fuer jede Angabe X ohne Anfuehrungszeichen hat {@code anker "X"} (und {@code 'X'}) im
 * Scan dieselben Funde wie {@code anker X}, nur um ein Zeichen verschoben (Typ, Wert, Quelle, Konfidenz; ein Fund,
 * der vor der Angabe beginnt, bleibt an seiner Stelle).</li>
 * </ul>
 * Meldungen nennen nur Fall-Kennungen und Zahlen, nie einen Text.
 */
class OracleAbgleichKorpusTest {

    private static final PasswortRecognizer PASSWORT = new PasswortRecognizer();
    private static final ServerRecognizer SERVER = new ServerRecognizer();
    private static final TextScanner SCANNER = TextScanner.standard();
    private static final int GENERATOR_TEXTE = 20_000;

    private static boolean hatPasswort(String text) {
        return PASSWORT.detect(text).stream().anyMatch(f -> f.source().equals("passwort-verbindung"));
    }

    private static boolean hatZiel(String text) {
        return SERVER.detect(text).stream()
                .anyMatch(f -> f.source().equals("jdbc-host") || f.source().equals("jdbc-dienst"));
    }

    /** Die Stelle des Benutzernamens: hinter dem letzten Leerzeichen vor dem Schutzbereich (Passwort). */
    private static int benutzerStart(String text, int schutzStart) {
        return text.lastIndexOf(' ', schutzStart) + 1;
    }

    private static String gleichheitsFehler(String ort, String text, int stelle) {
        for (String q : List.of("\"", "'")) {
            String mit = text.substring(0, stelle) + q + text.substring(stelle);
            List<Finding> a = SCANNER.scan(text);
            List<Finding> b = SCANNER.scan(mit);
            if (a.size() != b.size()) {
                return ort + ": Zahl der Funde " + a.size() + " gegen " + b.size() + " mit " + q;
            }
            for (int i = 0; i < a.size(); i++) {
                Finding x = a.get(i);
                Finding y = b.get(i);
                int s = x.start() >= stelle ? 1 : 0;
                int e = x.end() > stelle ? 1 : 0;
                if (!x.type().equals(y.type()) || !x.originalValue().equals(y.originalValue())
                        || !x.source().equals(y.source()) || x.confidence() != y.confidence()
                        || x.start() + s != y.start() || x.end() + e != y.end()) {
                    return ort + ": Fund " + i + " (" + x.type().name() + ") weicht mit " + q + " ab";
                }
            }
        }
        return null;
    }

    @Test
    void positivkorpus_beideRegelnArbeitenAnDenselbenZeilen() {
        List<String> fehler = new ArrayList<>();
        int geprueft = 0;
        for (Fall f : OraclePositivKorpus.faelle()) {
            if (OraclePositivKorpus.NUR_ZIEL.equals(f.kategorie())
                    || OraclePositivKorpus.OHNE_PORT.equals(f.kategorie())) {
                continue;
            }
            geprueft++;
            // G-18 (Passwort in Anfuehrung mit @): die Oracle-Regel liest das Passwort nicht, Host und Dienst bleiben
            boolean ziel = !OraclePositivKorpus.GRENZE.equals(f.kategorie());
            if (!hatPasswort(f.text()) || hatZiel(f.text()) != ziel) {
                fehler.add(f.id());
            }
        }
        assertEquals(List.of(), fehler, "Fall ohne Passwortfund oder ohne Host und Dienst");
        assertTrue(geprueft > 80, "geprueft: " + geprueft);
    }

    @Test
    void generator_positivzeilen_beideRegelnFinden_negativzeilenKeine() {
        List<OracleGenerator.Text> zeilen = OracleGenerator.lauf();
        List<String> fehler = new ArrayList<>();
        int positiv = 0;
        for (int i = 0; i < zeilen.size(); i++) {
            OracleGenerator.Text t = zeilen.get(i);
            if (t.positiv()) {
                positiv++;
                // ohne Port im Ziel liest die Oracle-Regel kein Ziel (G-6), die Passwort-Regel das Passwort
                boolean ziel = t.text().contains(":1521");
                if (!hatPasswort(t.text()) || hatZiel(t.text()) != ziel) {
                    fehler.add("gen#" + i + " k=" + t.optionen());
                }
            } else if (hatPasswort(t.text()) || hatZiel(t.text())) {
                fehler.add("gen#" + i + " k=" + t.optionen());
            }
        }
        assertEquals(List.of(), fehler.subList(0, Math.min(20, fehler.size())), "Abweichungen: " + fehler.size());
        assertTrue(positiv > 50_000, "Positivzeilen: " + positiv);
    }

    @Test
    void zeilenumbruch_beendetOptionskette_inBeidenRegeln_keinFund() {
        String p = SynthetischeGeheimnisse.P_ORACLE;
        String at = SynthetischeServer.AT;
        for (String text : List.of("sqlplus -a\nscott/" + p + at + "dbx:1521/ABRX",
                "sqlplus \"\nscott/" + p + at + "dbx:1521/ABRX", "sqlplus -a -b -c\n-d scott/" + p + at
                        + "dbx:1521/ABRX", "sqlplus -a -b -c -d\r\nscott/" + p + at + "dbx:1521/ABRX",
                "sqlplus 'scott\n/" + p + at + "dbx:1521/ABRX")) {
            assertFalse(hatPasswort(text), "Passwort-Regel");
            assertFalse(hatZiel(text), "Oracle-Regel");
        }
    }

    @Test
    void positivkorpus_gleichheitsregel_anfuehrungVerschiebtDieFundeNurUmEins() {
        List<String> fehler = new ArrayList<>();
        int geprueft = 0;
        for (Fall f : OraclePositivKorpus.faelle()) {
            if (f.anfuehrung() != 0 || !f.istPasswort() || f.text().contains("/\"")) {
                continue;
            }
            geprueft++;
            String s = gleichheitsFehler(f.id(), f.text(), benutzerStart(f.text(), f.text().indexOf(f.schutz())));
            if (s != null) {
                fehler.add(s);
            }
        }
        assertEquals(List.of(), fehler, "Gleichheitsregel verletzt");
        assertTrue(geprueft > 40, "geprueft: " + geprueft);
    }

    @Test
    void generator_gleichheitsregel_anfuehrungVerschiebtDieFundeNurUmEins() {
        List<OracleGenerator.Text> zeilen = OracleGenerator.lauf();
        List<String> fehler = new ArrayList<>();
        int geprueft = 0;
        for (int i = 0; i < Math.min(GENERATOR_TEXTE, zeilen.size()); i++) {
            OracleGenerator.Text t = zeilen.get(i);
            if (!t.positiv() || t.anfuehrung() != 0 || t.text().contains("/\"")) {
                continue;
            }
            geprueft++;
            String s = gleichheitsFehler("gen#" + i, t.text(), benutzerStart(t.text(), t.schutzStart()));
            if (s != null) {
                fehler.add(s);
            }
        }
        assertEquals(List.of(), fehler.subList(0, Math.min(20, fehler.size())), "Abweichungen: " + fehler.size());
        assertTrue(geprueft > 3_000, "geprueft: " + geprueft);
    }
}
