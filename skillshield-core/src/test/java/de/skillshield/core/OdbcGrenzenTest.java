package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen der ODBC/ADO-Regel (Plan server-hosts-erkennung, T-6; Anforderung G-2, G-4, G-7, G-12, G-13,
 * G-14, G-16, AK-53): je ein Test {@code bekannteGrenze...}. Alle Namen und Passwoerter sind erfunden; Meldungen
 * nennen nie einen Text.
 */
class OdbcGrenzenTest {

    private static final ServerRecognizer ERKENNER = new ServerRecognizer();
    private static final String P1 = SynthetischeServer.P1;

    private static List<String> kurz(String text) {
        List<String> liste = new ArrayList<>();
        for (Finding f : ERKENNER.detect(text)) {
            liste.add(f.type().name() + ":" + f.originalValue() + ":" + f.source());
        }
        return liste;
    }

    private static boolean ohneOdbcFund(String text) {
        return ERKENNER.detect(text).stream().noneMatch(f -> f.source().startsWith("odbc-"));
    }

    /**
     * G-2: In einer Verbindungszeichenfolge ist jeder Host ein Fund, auch mit zwei Labels oder ohne Suffix; im freien
     * Text bleiben Zwei-Label-Namen kein Fund.
     */
    @Test
    void bekannteGrenze_g2_zweiLabelUndKurznameInDerZeichenfolgeEinFund_imFreienTextNicht() {
        assertEquals(List.of("HOST:srv01.local:odbc-host", "DBDIENST:Demo:odbc-dienst"),
                kurz("Server=srv01.local;Database=Demo"));
        assertEquals(List.of("HOST:db01:odbc-host", "DBDIENST:Demo:odbc-dienst"), kurz("Server=db01;Database=Demo"));
        assertEquals(List.of(), kurz("Der Name srv01.local steht im Text, ebenso fileserver.lan."));
    }

    /** G-4: Ohne zweites Paar in derselben Zeile und Kurzname ohne Suffix im freien Text kein Fund. */
    @Test
    void bekannteGrenze_g4_ohneZweitesPaarUndKurznameImFreienText_keinFund() {
        assertTrue(ohneOdbcFund("Setzen Sie Server=db01 in der Verbindungszeichenfolge"));
        assertTrue(ohneOdbcFund("Server=db01;"));
        assertTrue(ohneOdbcFund("Server=db01;\nDatabase=Demo"));
        assertEquals(List.of(), kurz("Server: SRV-APP07"));
        assertEquals(List.of(), kurz("Der Wert steht auf dbsrv-ora01 im Satz."));
    }

    /** G-7: Instanzname, Port und andere Schluessel sind nicht erfasst; Instanz und Port bleiben stehen. */
    @Test
    void bekannteGrenze_g7_instanzPortUndAndereSchluesselBleibenStehen() {
        String text = "Server=db01\\SQLEXPRESS,1433;Database=Demo";
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(2, funde.size());
        assertEquals(text.indexOf("db01"), funde.get(0).start());
        assertEquals(text.indexOf("db01") + 4, funde.get(0).end(), "der Host endet vor dem Backslash");
        for (String schluessel : List.of("Addr", "Address", "Network Address", "Service Name", "SID", "Dbq")) {
            assertTrue(ohneOdbcFund(schluessel + "=dbsrv-ora01;Encrypt=yes"), schluessel);
        }
        assertTrue(ohneOdbcFund("host=db01 port=5432"), "andere Zeichenfolge-Formate (PostgreSQL-Schluesselform)");
    }

    /** G-12: Nur ASCII-Namen; ein Name mit Umlaut ist kein Fund und kein Teilfund. */
    @Test
    void bekannteGrenze_g12_umlautInHostOderDienst_keinFundUndKeinTeilfund() {
        String ue = String.valueOf((char) 0xFC);
        assertEquals(List.of("DBDIENST:Demo:odbc-dienst"), kurz("Server=db" + ue + "01;Database=Demo"), "Host");
        assertEquals(List.of("HOST:db01:odbc-host"), kurz("Server=db01;Database=Dem" + ue), "Dienst");
        assertEquals(List.of("HOST:db01:odbc-host"), kurz("Server=db01;Database=" + ue + "Demo"), "Dienst, Anfang");
        // der Schluessel mit Umlaut davor ist kein Schluessel
        assertEquals(List.of(), kurz("B" + ue + "roServer=db01;Encrypt=yes"));
    }

    /** G-13: Ein Wert an einer zweiten Stelle ohne Schluessel bleibt dort stehen. */
    @Test
    void bekannteGrenze_g13_wertAnZweiterStelleOhneSchluesselBleibtStehen() {
        String text = "Server=db01;Database=Demo;\nDer Server db01 und die Datenbank Demo antworten nicht.";
        assertEquals(List.of("HOST:db01:odbc-host", "DBDIENST:Demo:odbc-dienst"), kurz(text));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue(p.text().contains("Der Server db01 und die Datenbank Demo antworten nicht."), "zweite Stelle");
    }

    /** G-14: Standardnamen und Platzhalter bleiben stehen, auch wenn sie in einer Organisation echte Namen waeren. */
    @Test
    void bekannteGrenze_g14_standardnamenUndPlatzhalterBleibenStehen() {
        for (String dienst : List.of("master", "model", "msdb", "tempdb", "postgres", "template1", "mysql", "sys",
                "system", "xe", "xepdb1", "orcl", "orclcdb", "orclpdb1", "freepdb1", "MASTER", "TempDB", "ORCL")) {
            assertTrue(ohneOdbcFund("Server=<host>;Database=" + dienst + ";Encrypt=yes"), dienst);
        }
        for (String host : List.of("localhost", "LocalHost", "(local)", "(LOCAL)", ServerPruefstand.LOOPBACK,
                "192.0.2.10", ".",
                "<host>", "${DB_HOST}", "$(DB_HOST)", "%DB_HOST%", "*", "[host]", "{x}")) {
            assertTrue(ohneOdbcFund("Server=" + host + ";Database=master"), host);
        }
    }

    /**
     * G-16: Ein ODBC-Wert in geschweiften Klammern mit {@code ;} darin wird am {@code ;} geteilt, weil die Regel die
     * Klammern nicht kennt. Ein Klammerwert hinter einem Schluessel ist ein Platzhalter; ein Paar mit Schluessel
     * hinter dem {@code ;} im Klammerwert wird ausgewertet.
     */
    @Test
    void bekannteGrenze_g16_wertInGeschweiftenKlammernMitSemikolonWirdAmSemikolonGeteilt() {
        // Der Klammerwert hinter einem Host-Schluessel ist ein Platzhalter: kein Host; der Rest hinter dem ; ist
        // kein Paar mit Schluessel; das Database-Paar bleibt ein Fund.
        assertEquals(List.of("DBDIENST:Demo:odbc-dienst"), kurz("Server={db;01};Database=Demo"));
        // Ein Paar mit Schluessel im Klammerwert eines anderen Schluessels wird ausgewertet.
        assertEquals(List.of("HOST:db01:odbc-host", "DBDIENST:Demo:odbc-dienst"),
                kurz("Pwd={x;Server=db01;y};Database=Demo"));
        // Ein Wert, der mit der schliessenden Klammer endet, hat ein Zeichen ausserhalb der Menge: kein Fund.
        assertEquals(List.of("DBDIENST:Demo:odbc-dienst"), kurz("Driver={SQL;Server=db01};Database=Demo"));
        // Ein Wert am Zeilenende mit Anfuehrungszeichen oder Komma dahinter hat ein Zeichen ausserhalb der Menge.
        assertEquals(List.of("HOST:db01:odbc-host"), kurz("cs: \"Server=db01;Database=Demo\""));
        assertEquals(List.of("HOST:db01:odbc-host"), kurz("Server=db01;Database=Demo,"));
        // Das Passwort in Klammern mit ; bleibt Sache der Geheimnis-Erkennung (Fund wie vor dem Feature).
        String text = "Server=db01;Database=Demo;Pwd={" + P1 + "}";
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(form(TextScannerStandServer.ALT.scan(text)),
                form(neu.stream().filter(f -> !ServerPruefstand.istServerFund(f)).toList()));
    }

    /**
     * G-16a (Stand T-6): Ein Host als letztes Paar der Zeile mit {@code "} dahinter, Werte in Anfuehrungszeichen und
     * ein Leerzeichen vor dem Port sind kein Fund; das jeweils andere Paar bleibt Fund. Mit abschliessendem
     * {@code ;} vor dem Anfuehrungszeichen ist der Dienst ein Fund.
     */
    @Test
    void bekannteGrenze_g16a_hostAlsLetztesPaarAnfuehrungszeichenUndLeerzeichenVorDemPort_keinFund() {
        assertEquals(List.of("DBDIENST:Demo:odbc-dienst"), kurz("cs: \"Database=Demo;Server=db01\""),
                "Host als letztes Paar vor dem Anfuehrungszeichen");
        assertEquals(List.of("DBDIENST:Demo:odbc-dienst"), kurz("Server=\"db01\";Database=Demo"),
                "Host in Anfuehrungszeichen");
        assertTrue(ohneOdbcFund("Server='db01';Database='Demo'"), "Werte in einfachen Anfuehrungszeichen");
        assertEquals(List.of("DBDIENST:Demo:odbc-dienst"), kurz("Server = tcp:db01 , 1433;Database=Demo"),
                "Leerzeichen vor dem Port");
        assertEquals(List.of("HOST:db01:odbc-host", "DBDIENST:Demo:odbc-dienst"),
                kurz("cs: \"Server=db01;Database=Demo;\""), "mit abschliessendem Semikolon ist der Dienst Fund");
    }

    /**
     * G-16b (Stand T-6): Die Kurzform {@code host/dienst} ohne Port im ODBC-Wert ({@code Data Source=db01/ABRPROD})
     * liefert weder Host noch Dienst: {@code host:port/dienst} wird nur mit Port gelesen, der einfache Host darf kein
     * {@code /} enthalten.
     */
    @Test
    void bekannteGrenze_g16b_oracleKurzformOhnePortImOdbcWert_keinFund() {
        assertEquals(List.of(), kurz("Data Source=db01/ABRPROD;User Id=u"));
        assertTrue(ohneOdbcFund("Data Source=db01/ABRPROD;User Id=u"));
    }

    private static List<String> form(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(f.type().name() + "[" + f.start() + "," + f.end() + ")|" + f.confidence() + "|" + f.source());
        }
        return liste;
    }
}
