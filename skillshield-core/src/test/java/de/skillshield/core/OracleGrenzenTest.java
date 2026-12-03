package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen der Oracle-Regel (Plan server-hosts-erkennung, T-5; Anforderung G-1, G-6, G-10, G-12, G-14,
 * G-17, AK-22, AK-53): je ein Test {@code bekannteGrenze...}. Alle Namen und Passwoerter sind erfunden; Meldungen
 * nennen nie einen Text.
 */
class OracleGrenzenTest {

    private static final ServerRecognizer ERKENNER = new ServerRecognizer();
    private static final String AT = SynthetischeServer.AT;
    private static final String THIN = "jdbc:oracle:thin:" + AT;
    private static final String FQDN = SynthetischeServer.FQDN;
    private static final String DIENST = SynthetischeServer.DIENST;
    private static final String P3 = SynthetischeServer.P3;

    private static List<String> quellen(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(f.type().name() + ":" + f.originalValue() + ":" + f.source());
        }
        return liste;
    }

    /** Fundliste ohne Werte: {@code Typ[start,ende)|Konfidenz|Quelle} je Fund. */
    private static List<String> form(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(f.type().name() + "[" + f.start() + "," + f.end() + ")|" + f.confidence() + "|" + f.source());
        }
        return liste;
    }

    private static boolean ohneJdbcFund(String text) {
        return ERKENNER.detect(text).stream().noneMatch(f -> f.source().startsWith("jdbc-"));
    }

    /** G-1: jdbc:postgresql:// und jdbc:sqlserver:// bleiben URL-Funde, ohne HOST und DBDIENST. */
    @Test
    void bekannteGrenze_g1_postgresqlUndSqlserverBleibenUrlFunde() {
        for (String text : List.of("jdbc:postgresql://" + FQDN + ":5432/abr",
                "jdbc:sqlserver://host.kvbsp.local:1433;databaseName=x")) {
            List<Finding> funde = TextScanner.standard().scan(text);
            assertTrue(TextScannerStandServer.ALT.scan(text).equals(funde), "wie vor dem Feature");
            assertEquals(1, funde.size());
            assertEquals(FindingType.URL, funde.get(0).type());
        }
    }

    /** G-6: ohne Port und bei TNS-Alias kein Fund; das Passwort davor bleibt ein Fund des Bestands. */
    @Test
    void bekannteGrenze_g6_ohnePortUndTnsAlias_keinFund_passwortBleibt() {
        for (String text : List.of(THIN + "dbsrv-ora01", THIN + "ORCL", "sqlplus scott/" + P3 + AT + "ORCL",
                "sqlplus scott/" + P3 + AT + "dbsrv-ora01")) {
            assertTrue(ohneJdbcFund(text));
            assertEquals(List.of(), ERKENNER.detect(text));
        }
        String text = "sqlplus scott/" + P3 + AT + "ORCL";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertTrue(TextScannerStandServer.ALT.scan(text).equals(funde), "wie vor dem Feature");
        assertEquals("PASSWORT", funde.get(0).type().name());
    }

    /**
     * G-10 (AK-22): Die Oracle-Form mit Punkt im Ziel bleibt der bestehende EMAIL-Fund; der Host darin hat keinen
     * eigenen Platzhalter, der Dienst hinter dem EMAIL-Fund bleibt ein Fund (Lueckenregel); ohne Port nichts.
     */
    @Test
    void bekannteGrenze_g10_oracleFormMitPunktImZiel_bleibtEmail_dienstHinterDemFundBleibt() {
        String text = "sqlplus scott/" + P3 + AT + FQDN + ":1521/" + DIENST;
        List<Finding> alt = TextScannerStandServer.ALT.scan(text);
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(1, alt.size());
        assertEquals(FindingType.EMAIL, alt.get(0).type());
        assertTrue(neu.containsAll(alt), "der bestehende Fund ist feldgleich");
        assertEquals(List.of("DBDIENST:" + DIENST + ":jdbc-dienst"),
                quellen(ServerPruefstand.serverFunde(neu)), "kein HOST-Fund, nur der Dienst");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, neu);
        assertFalse(p.text().contains(P3), "das Passwort steht nicht im Klartext");
        assertFalse(p.text().contains(FQDN), "der Host steht nicht im Klartext");
        assertFalse(p.text().contains(DIENST), "der Dienst steht nicht im Klartext");
        // ohne Port: der ganze Text ist der EMAIL-Fund, nichts kommt hinzu
        String ohnePort = "sqlplus scott/" + P3 + AT + "orcl.kvbsp.local";
        // Umgestellt durch server-hosts-erkennung T-6 (Nachtrag zu T-5, Punkt 7): Vergleich ueber Typ, Bereich,
        // Konfidenz und Quelle statt ueber die Fundlisten mit Passwortwerten
        assertEquals(form(TextScannerStandServer.ALT.scan(ohnePort)), form(TextScanner.standard().scan(ohnePort)));
    }

    /** G-12: Nur ASCII; ein Name mit Umlaut ist kein Fund und kein Teilfund. */
    @Test
    void bekannteGrenze_g12_umlautInHostOderDienst_keinFundUndKeinTeilfund() {
        String ue = String.valueOf((char) 0xFC);
        assertEquals(List.of(), ERKENNER.detect(THIN + "dbsrv-or" + ue + "a:1521/" + DIENST), "Umlaut im Host");
        assertEquals(List.of("HOST:db01:jdbc-host"), quellen(ERKENNER.detect(THIN + "db01:1521/ABR" + ue + "X")),
                "Umlaut im Dienst: nur der Host");
        assertEquals(List.of("HOST:db01:jdbc-host"), quellen(ERKENNER.detect(THIN + "db01:1521/" + ue + "ABR")),
                "Umlaut am Anfang des Dienstes");
    }

    /** G-14: Standardnamen und Platzhalter bleiben stehen; ein Platzhalter als Host verhindert das Lesen des Ziels. */
    @Test
    void bekannteGrenze_g14_standardnamenUndPlatzhalterBleibenStehen() {
        assertEquals(List.of("HOST:dbsrv-ora01:jdbc-host"),
                quellen(ERKENNER.detect(THIN + "dbsrv-ora01:1521/ORCL")));
        assertEquals(List.of(), ERKENNER.detect(THIN + "localhost:1521/XE"));
        assertEquals(List.of(), ERKENNER.detect(THIN + "<host>:1521/" + DIENST), "Platzhalter-Host: auch kein Dienst");
        assertEquals(List.of(), ERKENNER.detect(THIN + "${DB_HOST}:1521/" + DIENST));
    }

    /** G-17: Ein TNS-Deskriptor wird von der Oracle-Regel nicht erfasst. */
    @Test
    void bekannteGrenze_g17_tnsDeskriptorWirdNichtErfasst() {
        String text = "sqlplus scott/" + P3 + AT + "(DESCRIPTION=(ADDRESS=(PROTOCOL=TCP)(HOST=" + FQDN
                + ")(PORT=1521)))";
        assertTrue(ohneJdbcFund(text));
        // der Name ist hier nur ein FQDN im freien Text (Quelle fqdn), kein Fund der Oracle-Regel
        assertEquals(List.of("HOST:" + FQDN + ":fqdn"), quellen(ERKENNER.detect(text)));
    }

    /**
     * G-18: Ein Passwort in Anfuehrungszeichen mit @ oder / darin wird von der Oracle-Regel nicht gelesen; Host und
     * Dienst bleiben im Klartext, das Passwort schuetzt die Geheimnis-Erkennung.
     */
    @Test
    void bekannteGrenze_g18_passwortInAnfuehrungszeichenMitAtDarin_keinOracleFund() {
        String text = "sqlplus scott/\"a" + AT + "b\"" + AT + "db01:1521/" + DIENST;
        assertTrue(ohneJdbcFund(text));
        // Das Passwort ist ein PASSWORT-Fund der Geheimnis-Erkennung und deckt die ganze Passwortstelle ab.
        int von = text.indexOf("a" + AT + "b");
        List<Finding> passwoerter = TextScanner.standard().scan(text).stream()
                .filter(f -> f.type().equals(new FindingType("PASSWORT"))).toList();
        assertEquals(1, passwoerter.size(), "ein PASSWORT-Fund");
        assertTrue(passwoerter.get(0).start() <= von && von + 3 <= passwoerter.get(0).end(),
                "Passwortstelle abgedeckt, Bereich " + passwoerter.get(0).start() + "-" + passwoerter.get(0).end());
        assertTrue(passwoerter.get(0).source().startsWith("passwort"), "Quelle der Geheimnis-Erkennung");
    }
}
