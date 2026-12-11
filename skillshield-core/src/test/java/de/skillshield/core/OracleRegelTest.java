package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import de.skillshield.core.recognizer.server.ServerTypen;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests der Oracle-Regel im {@link ServerRecognizer} (Plan server-hosts-erkennung, T-5; Anforderung AK-11 bis AK-16,
 * AK-21, AK-35 Oracle-Teil, AK-38 bis AK-42 Oracle-Teil, AK-44 Oracle-Teil, AK-48 Oracle-Teil): Fund und Fundgrenzen
 * von Host und Dienst, Formvarianten, Benutzer und Passwort, Kommandozeilen, Port, Wert-Test, Anker und ihre
 * Grenzen, Weitersuche hinter dem Anker, Vorrang vor der FQDN-Regel, Pseudonymisierung. Die bekannten Grenzen stehen
 * in {@code OracleGrenzenTest}. Alle Namen und Passwoerter sind erfunden ({@code kvbsp}, Beispielpasswoerter der
 * Testhilfe); Meldungen nennen nie einen Text.
 */
class OracleRegelTest {

    private static final ServerRecognizer ERKENNER = new ServerRecognizer();
    private static final String AT = SynthetischeServer.AT;
    private static final String THIN = "jdbc:oracle:thin:" + AT;
    private static final String FQDN = SynthetischeServer.FQDN;
    private static final String DIENST = SynthetischeServer.DIENST;
    private static final String P3 = SynthetischeServer.P3;

    /** Kurzform der Funde des Erkenners: {@code TYP:Wert:Quelle}. */
    private static List<String> kurz(String text) {
        List<String> liste = new ArrayList<>();
        for (Finding f : ERKENNER.detect(text)) {
            assertTrue(f.originalValue().equals(text.substring(f.start(), f.end())), "Teilstring-Invariante");
            liste.add(f.type().name() + ":" + f.originalValue() + ":" + f.source());
        }
        return liste;
    }

    /**
     * Fundliste ohne Werte: {@code Typ[start,ende)|Konfidenz|Quelle} je Fund. Umgestellt durch
     * server-hosts-erkennung T-6 (Nachtrag zu T-5, Punkt 7, security niedrig): Vergleiche von Fundlisten mit
     * Passwortfunden zeigen bei einem Fehlschlag nur Typ, Bereich, Konfidenz und Quelle, nie einen Wert.
     */
    private static List<String> form(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(f.type().name() + "[" + f.start() + "," + f.end() + ")|" + f.confidence() + "|" + f.source());
        }
        return liste;
    }

    private static List<String> hostUndDienst(String host, String dienst) {
        List<String> liste = new ArrayList<>();
        if (host != null) {
            liste.add("HOST:" + host + ":jdbc-host");
        }
        if (dienst != null) {
            liste.add("DBDIENST:" + dienst + ":jdbc-dienst");
        }
        return liste;
    }

    // ------------------------------------------------------------------ AK-11: Referenz

    @Test
    void ak11_referenz_genauZweiFundeMitTypBereichKonfidenzStufeUndQuelle() {
        String text = "Verbindung: " + THIN + FQDN + ":1521/" + DIENST + ", Schema ABR_STAGE.";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(2, funde.size());
        Finding host = funde.get(0);
        assertEquals(ServerTypen.HOST, host.type());
        assertEquals(text.indexOf(FQDN), host.start());
        assertEquals(text.indexOf(FQDN) + FQDN.length(), host.end());
        assertTrue(FQDN.equals(host.originalValue()), "Originalwert Host");
        assertEquals(0.95, host.confidence());
        assertEquals(ConfidenceLevel.SICHER, host.level());
        assertEquals("jdbc-host", host.source());
        assertEquals(ServerRecognizer.QUELLE_JDBC_HOST, host.source());
        Finding dienst = funde.get(1);
        assertEquals(ServerTypen.DBDIENST, dienst.type());
        assertEquals(text.indexOf(DIENST), dienst.start());
        assertEquals(text.indexOf(DIENST) + DIENST.length(), dienst.end());
        assertTrue(DIENST.equals(dienst.originalValue()), "Originalwert Dienst");
        assertEquals(0.95, dienst.confidence());
        assertEquals(ConfidenceLevel.SICHER, dienst.level());
        assertEquals("jdbc-dienst", dienst.source());
        assertEquals(ServerRecognizer.QUELLE_JDBC_DIENST, dienst.source());
    }

    @Test
    void ak11_pseudonymisiert_schemaUndPortBleiben_nummernZaehlenUeberAlleTypen() {
        String text = THIN + FQDN + ":1521/" + DIENST;
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        // P-1: der Zaehler gilt ueber alle Typen, also HOST_1 und DBDIENST_2 (nicht DBDIENST_1)
        assertTrue("jdbc:oracle:thin:@[[HOST_1]]:1521/[[DBDIENST_2]]".equals(p.text()), "Platzhalter");
        ReidentificationResult zurueck = new Reidentifier().restore(p.text(), p.mapping());
        assertTrue(text.equals(zurueck.text()), "Roundtrip");
    }

    @Test
    void ak11_derFqdnImOracleZielKommtNurAusDerOracleRegel_nichtAusDerFqdnRegel() {
        List<Finding> funde = ERKENNER.detect(THIN + FQDN + ":1521/" + DIENST);
        assertEquals(2, funde.size(), "kein zweiter Kandidat ueber denselben Bereich");
        assertEquals("jdbc-host", funde.get(0).source());
    }

    // ------------------------------------------------------------------ AK-12: Formvarianten

    @Test
    void ak12_doppelterSchraegstrichBleibtStehen() {
        String text = THIN + "//dbsrv-ora01:1521/" + DIENST;
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz(text));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("jdbc:oracle:thin:@//[[HOST_1]]:1521/[[DBDIENST_2]]".equals(p.text()), "// bleibt");
    }

    @Test
    void ak12_sidMitDoppelpunkt() {
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz(THIN + "dbsrv-ora01:1521:" + DIENST));
    }

    @Test
    void ak12_grossUndKleinschreibungDesAnkers() {
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST),
                kurz("JDBC:ORACLE:THIN:" + AT + "dbsrv-ora01:1521/" + DIENST));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST),
                kurz("Jdbc:Oracle:Thin:" + AT + "dbsrv-ora01:1521/" + DIENST));
    }

    @Test
    void ak12_ociAnker() {
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST),
                kurz("jdbc:oracle:oci:" + AT + "dbsrv-ora01:1521/" + DIENST));
    }

    @Test
    void ak12_dienstnameMitPunktenIstEinFundUeberDenGanzenNamen() {
        String name = DIENST + ".kvbsp.local";
        assertEquals(hostUndDienst("dbsrv-ora01", name), kurz(THIN + "dbsrv-ora01:1521/" + name));
    }

    @Test
    void ak12_nurHostUndPort_genauEinFundHost() {
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz(THIN + "dbsrv-ora01:1521"));
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz("Das Ziel " + THIN + "dbsrv-ora01:1521 laeuft."));
    }

    @ParameterizedTest
    @ValueSource(strings = {",", ".", ")", ";", " Schema X", "\"", "'", "\n", ". Danach"})
    void ak12_zeichenHinterDemDienstGehoertNichtZumFund(String nachher) {
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("(" + THIN + "dbsrv-ora01:1521/" + DIENST + nachher));
    }

    @Test
    void ak12_abschliessendePunkteGehoerenNichtZumDienst() {
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz(THIN + "dbsrv-ora01:1521/" + DIENST + "."));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz(THIN + "dbsrv-ora01:1521/" + DIENST + "..."));
    }

    @Test
    void ak12_dienstMitDollarUndRaute() {
        assertEquals(hostUndDienst("dbsrv-ora01", "ABR$PROD"), kurz(THIN + "dbsrv-ora01:1521/ABR$PROD"));
        assertEquals(hostUndDienst("dbsrv-ora01", "ABR#PROD-2"), kurz(THIN + "dbsrv-ora01:1521/ABR#PROD-2"));
    }

    @Test
    void ak12_hostMitUnterstrichUndSuffix() {
        assertEquals(hostUndDienst("db_ora-01.kvbsp.lan", DIENST), kurz(THIN + "db_ora-01.kvbsp.lan:1521/" + DIENST));
    }

    @Test
    void ak12_hostOhneSuffixUndMitEinemLabel_istInDerVerbindungEinFund() {
        // G-2: in der Verbindungszeichenfolge ist jeder Host ein Fund, auch ohne Suffix
        assertEquals(hostUndDienst("db01", DIENST), kurz(THIN + "db01:1521/" + DIENST));
        assertEquals(hostUndDienst("srv01.local", DIENST), kurz(THIN + "srv01.local:1521/" + DIENST));
    }

    // ------------------------------------------------------------------ AK-13, AK-14: Benutzer, Kommandozeile

    @Test
    void ak13_mitBenutzerUndPasswort_dreiFunde_passwortUnveraendert() {
        String text = "jdbc:oracle:thin:scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST;
        List<Finding> alt = TextScannerStandServer.ALT.scan(text);
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(3, neu.size());
        assertTrue(neu.containsAll(alt), "der PASSWORT-Fund ist feldgleich");
        assertEquals(1, alt.size());
        assertEquals("PASSWORT", alt.get(0).type().name());
        assertTrue(P3.equals(alt.get(0).originalValue()), "Passwort");
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz(text));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, neu);
        assertTrue("jdbc:oracle:thin:scott/[[PASSWORT_1]]@[[HOST_2]]:1521/[[DBDIENST_3]]".equals(p.text()),
                "scott, / und @ bleiben");
        assertFalse(p.text().contains(P3), "kein Klartext-Passwort");
    }

    @ParameterizedTest
    @ValueSource(strings = {"sqlplus", "sqlplus -S", "CONNECT", "expdp", "sqlldr", "impdp", "conn", "SQLPLUS",
            "sqlplus -S -L", "Sqlplus"})
    void ak14_kommandozeilen_dreiFunde_passwortHostUndDienst(String anker) {
        String text = anker + " scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST;
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(3, funde.size());
        assertEquals(List.of("PASSWORT", "HOST", "DBDIENST"), funde.stream().map(f -> f.type().name()).toList());
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz(text));
        assertTrue(TextScannerStandServer.ALT.scan(text).equals(funde.subList(0, 1)), "PASSWORT feldgleich");
    }

    @Test
    void ak14_ohneAnker_keinHostUndKeinDienst() {
        assertEquals(List.of(), kurz("scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST));
        assertEquals(List.of(), kurz("pfad/name" + AT + "host:1521/x"));
        assertEquals(List.of(), kurz("Zeile " + AT + "dbsrv-ora01:1521/" + DIENST));
    }

    @Test
    void ak14_benutzerOhnePasswort_zaehltWieMitPasswort_p4() {
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus scott" + AT + "dbsrv-ora01:1521/" + DIENST));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST),
                kurz("jdbc:oracle:thin:scott" + AT + "dbsrv-ora01:1521/" + DIENST));
    }

    @Test
    void ak14_skriptaufrufOhneBenutzerIstKeinZiel() {
        assertEquals(List.of(), kurz("sqlplus " + AT + "skript.sql"));
        assertEquals(List.of(), kurz("sqlplus -S " + AT + "abfrage.sql"));
        assertEquals(List.of(), kurz("sqlplus " + AT + "dbsrv-ora01:1521/" + DIENST));
    }

    @Test
    void ak14_bisAchtOptionen_neunOptionenSindKeinZiel() {
        // Umgestellt durch oracle-passwortluecke T-2: alt hoechstens zwei Optionen (drei: leer); neu 3 und 8 Optionen
        // geben Host und Dienst, neun sind leer.
        String ziel = "scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST;
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus -S -L " + ziel));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus -S -L -M " + ziel));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus -a -b -c -d -e -f -g -h " + ziel));
        assertEquals(List.of(), kurz("sqlplus -a -b -c -d -e -f -g -h -i " + ziel));
    }

    @Test
    void ak14_anfuehrungVorDemBenutzer_passwortEndetAmZeichen() {
        String ziel = "scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST;
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus \"" + ziel + "\""));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus -S -L -M '" + ziel));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus \"scott" + AT + "dbsrv-ora01:1521/" + DIENST));
        assertEquals(List.of(), kurz("sqlplus \"scott/" + P3 + "\"" + AT + "dbsrv-ora01:1521/" + DIENST));
        assertEquals(List.of(), kurz("sqlplus \\\"" + ziel));
        assertEquals(List.of(), kurz("sqlplus \" " + ziel));
        assertEquals(List.of(), kurz("sqlplus \"\"" + ziel));
    }

    @Test
    void ak14_optionMitHoechstens65Zeichen() {
        String ziel = "scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST;
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus -" + "x".repeat(64) + " " + ziel));
        assertEquals(List.of(), kurz("sqlplus -" + "x".repeat(65) + " " + ziel));
    }

    @Test
    void ak14_wortAnkerBrauchtLeerraumDerselbenZeile() {
        String ziel = "scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST;
        assertEquals(List.of(), kurz("sqlplus" + ziel), "kein Leerraum");
        assertEquals(List.of(), kurz("sqlplus\n" + ziel), "Zeilenumbruch");
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus \t " + ziel), "Leerraum und Tabulator");
    }

    @Test
    void ak14_wortAnkerBrauchtEinGanzesWort() {
        String ziel = " scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST;
        assertEquals(List.of(), kurz("mysqlplus" + ziel));
        assertEquals(List.of(), kurz("sqlplusx" + ziel));
        assertEquals(List.of(), kurz("_sqlplus" + ziel));
        assertEquals(List.of(), kurz("-sqlplus" + ziel));
        assertEquals(List.of(), kurz("sqlplus_" + ziel));
        assertEquals(List.of(), kurz("sqlplus-" + ziel));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("Aufruf: sqlplus" + ziel));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("(sqlplus" + ziel + ")"));
    }

    @Test
    void ak14_jdbcAnkerBrauchtKeinWortzeichenDavor() {
        assertEquals(List.of(), kurz("xjdbc:oracle:thin:" + AT + "dbsrv-ora01:1521/" + DIENST));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("url=" + THIN + "dbsrv-ora01:1521/" + DIENST));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("\"" + THIN + "dbsrv-ora01:1521/" + DIENST + "\""));
    }

    @Test
    void ak14_benutzerUndPasswortGrenzen() {
        String ziel = AT + "dbsrv-ora01:1521/" + DIENST;
        String benutzer30 = "u" + "a".repeat(29);
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus " + benutzer30 + "/pw" + ziel));
        assertEquals(List.of(), kurz("sqlplus " + benutzer30 + "a/pw" + ziel), "Benutzer mit 31 Zeichen");
        assertEquals(List.of(), kurz("sqlplus 1scott/pw" + ziel), "Benutzer beginnt mit einer Ziffer");
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus s_c$o#tt1/pw" + ziel));
        assertEquals(hostUndDienst("dbsrv-ora01", DIENST), kurz("sqlplus scott/" + "p".repeat(128) + ziel));
        assertEquals(List.of(), kurz("sqlplus scott/" + "p".repeat(129) + ziel), "Passwort mit 129 Zeichen");
        assertEquals(List.of(), kurz("sqlplus scott/" + ziel), "leeres Passwort");
        assertEquals(List.of(), kurz("sqlplus scott/pw word" + ziel), "Leerraum im Passwort");
    }

    // ------------------------------------------------------------------ AK-15: ohne Port

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:oracle:thin:@dbsrv-ora01", "jdbc:oracle:oci:@dbsrv-ora01", "sqlplus scott/Pw@ORCL",
            "sqlplus scott@ORCL", "jdbc:oracle:thin:@dbsrv-ora01:abc/x", "jdbc:oracle:thin:@dbsrv-ora01:/x",
            "jdbc:oracle:thin:@dbsrv-ora01/x"})
    void ak15_ohnePort_keinHostUndKeinDienst(String text) {
        assertEquals(List.of(), kurz(text));
    }

    @Test
    void ak15_dasPasswortBleibtEinFundDerGeheimnisErkennung() {
        String text = "sqlplus scott/" + P3 + AT + "ORCL";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(1, funde.size());
        assertEquals("PASSWORT", funde.get(0).type().name());
        assertEquals(form(TextScannerStandServer.ALT.scan(text)), form(funde));
    }

    @Test
    void ak15_portMitUngueltigerZiffernzahlOderNachfolger() {
        assertEquals(List.of(), kurz(THIN + "dbsrv-ora01:123456/" + DIENST), "sechs Ziffern");
        assertEquals(List.of(), kurz(THIN + "dbsrv-ora01:1521x"), "Buchstabe hinter dem Port");
        assertEquals(List.of(), kurz(THIN + "dbsrv-ora01:1521_x"), "Unterstrich hinter dem Port");
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz(THIN + "dbsrv-ora01:65535"));
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz(THIN + "dbsrv-ora01:1"));
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz(THIN + "dbsrv-ora01:1521 ist das Ziel"));
    }

    // ------------------------------------------------------------------ AK-16: Platzhalter, Variablen, Standardwerte

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:oracle:thin:@<host>:1521/<dienst>", "jdbc:oracle:thin:@${DB_HOST}:1521/${DB_SERVICE}",
            "jdbc:oracle:thin:@%DB_HOST%:1521/x", "jdbc:oracle:thin:@[[HOST_1]]:1521/[[DBDIENST_2]]",
            "jdbc:oracle:thin:@$(DB):1521/x", "jdbc:oracle:thin:@{{ host }}:1521/x", "jdbc:oracle:thin:@*:1521/x"})
    void ak16_platzhalterUndVariablen_keinHostUndKeinDienst(String text) {
        assertEquals(List.of(), kurz(text));
    }

    @Test
    void ak16_localhostUndStandardname_einzelnKeinFund() {
        assertEquals(hostUndDienst(null, null), kurz(THIN + "localhost:1521/XE"));
        assertEquals(hostUndDienst(null, DIENST), kurz(THIN + "localhost:1521/" + DIENST), "Dienst bleibt Fund");
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz(THIN + "dbsrv-ora01:1521/orcl"), "Host bleibt Fund");
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz(THIN + "dbsrv-ora01:1521/ORCL"));
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz(THIN + "dbsrv-ora01:1521:XEPDB1"));
        assertEquals(hostUndDienst("dbsrv-ora01", null), kurz(THIN + "dbsrv-ora01:1521/FreePDB1"));
    }

    @Test
    void ak16_loopbackUndIpv4AlsHost_keinHostFund_derIpv4FundDesBestandsBleibt() {
        String loopback = ServerPruefstand.LOOPBACK;
        String text = THIN + loopback + ":1521/ORCL";
        assertEquals(List.of(), kurz(text));
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(TextScannerStandServer.ALT.scan(text), funde, "alles wie vor dem Feature");
        assertEquals(1, funde.size());
        assertEquals(FindingType.IP, funde.get(0).type());
        assertEquals(List.of(), kurz(THIN + "192.0.2.10:1521/ORCL"));
    }

    @Test
    void ipv6InKlammernAlsHost_keinHostKandidat_dienstWirdGelesen() {
        String v6 = "[2001:db8::12]";
        assertEquals(hostUndDienst(null, DIENST), kurz(THIN + v6 + ":1521/" + DIENST));
        assertEquals(hostUndDienst(null, DIENST), kurz(THIN + "//" + v6 + ":1521/" + DIENST));
        assertEquals(hostUndDienst(null, DIENST), kurz(THIN + v6 + ":1521:" + DIENST));
        assertEquals(hostUndDienst(null, DIENST),
                kurz("sqlplus scott/" + P3 + AT + v6 + ":1521/" + DIENST));
        assertEquals(hostUndDienst(null, DIENST), kurz("conn scott" + AT + v6 + ":1521/" + DIENST));
        assertEquals(hostUndDienst(null, DIENST), kurz("expdp -x scott/" + P3 + AT + v6 + ":1521/" + DIENST));
        // ohne Dienst, ohne Port, Standardname: nichts
        assertEquals(List.of(), kurz(THIN + v6 + ":1521"));
        assertEquals(List.of(), kurz(THIN + v6 + "/" + DIENST));
        assertEquals(List.of(), kurz(THIN + v6 + ":1521/ORCL"));
        // die IPv6 bleibt Fund des IPv6-Erkenners, daneben der Dienst, ohne Ueberlappung und ohne Zusammenlegen
        List<Finding> funde = TextScanner.standard().scan(THIN + v6 + ":1521/" + DIENST);
        assertEquals(List.of("IP:ipv6", "DBDIENST:jdbc-dienst"), funde.stream()
                .map(f -> f.type().name() + ":" + f.source()).toList());
        assertTrue(funde.get(0).end() <= funde.get(1).start(), "keine Ueberlappung");
    }

    @Test
    void ipv6InKlammern_formGrenzen() {
        assertEquals(List.of(), kurz(THIN + "[]:1521/" + DIENST), "leer");
        assertEquals(List.of(), kurz(THIN + "[2001:db8::12:1521/" + DIENST), "ohne schliessende Klammer");
        assertEquals(List.of(), kurz(THIN + "[xyz]:1521/" + DIENST), "keine IPv6-Zeichen");
        assertEquals(List.of(), kurz(THIN + "[2001:db8::12]/" + DIENST), "ohne Port");
        assertEquals(List.of(), kurz(THIN + "[[HOST_1]]:1521/" + DIENST), "Platzhalter bleibt kein Fund");
        assertEquals(hostUndDienst(null, DIENST), kurz(THIN + "[" + "1".repeat(46) + "]:1521/" + DIENST));
        assertEquals(List.of(), kurz(THIN + "[" + "1".repeat(47) + "]:1521/" + DIENST), "zu lang");
    }

    @Test
    void ak16_schonErsetzterText_erzeugtKeinenNeuenFund() {
        String text = THIN + FQDN + ":1521/" + DIENST;
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertEquals(List.of(), TextScanner.standard().scan(p.text()));
    }

    // ------------------------------------------------------------------ AK-21: Zeichenfolgen mit ://

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:postgresql://dbsrv-ora01.kvbsp.local:5432/abr",
            "jdbc:sqlserver://host.kvbsp.local:1433;databaseName=x", "https://wiki.kvbsp.local/x"})
    void ak21_zeichenfolgenMitDoppelpunktSchraegstriche_einUrlFundWieVorDemFeature(String text) {
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(TextScannerStandServer.ALT.scan(text), neu);
        assertEquals(1, neu.size());
        assertEquals(FindingType.URL, neu.get(0).type());
        assertEquals(List.of(), ServerPruefstand.serverFunde(neu));
    }

    // ------------------------------------------------------------------ Weitersuche, Vorrang, mehrere Funde

    @Test
    void weitersuche_hinterDemAnker_nichtHinterDemZiel_g14KleinesBeispiel() {
        String baustein = THIN + "a:1/";
        // je Baustein ein Host, der Dienst ist der Anfang des naechsten Bausteins (jdbc); der letzte hat keinen
        List<String> erwartet = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            erwartet.add("HOST:a:jdbc-host");
            if (i < 2) {
                erwartet.add("DBDIENST:jdbc:jdbc-dienst");
            }
        }
        assertEquals(erwartet, kurz(baustein.repeat(3)));
        assertEquals(2 * 3 - 1, ERKENNER.detect(baustein.repeat(3)).size(), "2n - 1");
    }

    @Test
    void weitersuche_ankerOhneZielBeendetDieSucheNicht() {
        assertEquals(hostUndDienst("db01", "x"), kurz(THIN + THIN + "db01:1521/x"));
        assertEquals(hostUndDienst("db01", "x"), kurz("sqlplus sqlplus s" + AT + "db01:1521/x"));
    }

    @Test
    void mehrereFundeInEinerZeileUndUeberZeilen() {
        String text = "Quelle " + THIN + "db01:1521/QUELLE und Ziel " + THIN + "db02:1521/ZIEL.";
        assertEquals(List.of("HOST:db01:jdbc-host", "DBDIENST:QUELLE:jdbc-dienst", "HOST:db02:jdbc-host",
                "DBDIENST:ZIEL:jdbc-dienst"), kurz(text));
        String zeilen = THIN + "db01:1521/QUELLE\n" + THIN + "db02:1521/ZIEL";
        assertEquals(4, ERKENNER.detect(zeilen).size());
    }

    @Test
    void vorrang_oracleVorFqdn_dienstnameMitSuffixIstEinDienstFund() {
        String name = DIENST + ".kvbsp.local";
        List<Finding> funde = ERKENNER.detect(THIN + "db01:1521/" + name);
        assertEquals(2, funde.size());
        assertEquals("jdbc-host", funde.get(0).source());
        assertEquals("jdbc-dienst", funde.get(1).source());
        assertTrue(name.equals(funde.get(1).originalValue()), "ganzer Name, kein FQDN-Kandidat");
    }

    @Test
    void vorrang_einFqdnAusserhalbDesZielsBleibtEinFqdnFund() {
        String text = "Auf " + FQDN + " laeuft " + THIN + "db01:1521/" + DIENST + ".";
        assertEquals(List.of("HOST:" + FQDN + ":fqdn", "HOST:db01:jdbc-host", "DBDIENST:" + DIENST + ":jdbc-dienst"),
                kurz(text));
    }

    @Test
    void ausgabeIstSortiertUndUeberlappungsfrei() {
        String text = FQDN + " " + THIN + FQDN + ":1521/" + DIENST + ".kvbsp.local app01.kvbsp.lan sqlplus u/p" + AT
                + "h:1/x";
        List<Finding> funde = ERKENNER.detect(text);
        assertTrue(funde.size() >= 6, "Zahl der Funde");
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "Ueberlappung bei " + i);
        }
    }

    @Test
    void gleicherTextGleicheFundliste() {
        String text = "Aufruf sqlplus scott/" + P3 + AT + FQDN + ":1521/" + DIENST + " und " + THIN + "db01:1521/x";
        assertEquals(ERKENNER.detect(text), ERKENNER.detect(text));
    }

    // ------------------------------------------------------------------ Bestand, Mensch entscheidet, Randfaelle

    @Test
    void bestandUnveraendert_ohneDieFundeDesFeaturesIstDieListeDieVonVorDemFeature() {
        String text = "Verbindung: " + THIN + FQDN + ":1521/" + DIENST + ", Ticket #48213, 192.0.2.10 und "
                + "sqlplus scott/" + P3 + AT + "dbsrv-ora01:1521/" + DIENST;
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(form(TextScannerStandServer.ALT.scan(text)),
                form(neu.stream().filter(f -> !ServerPruefstand.istServerFund(f)).toList()));
        assertEquals(4, ServerPruefstand.serverFunde(neu).size());
    }

    @Test
    void passwortMitPasswortKontextwortUndOracleZielInDerselbenZeile_beideFundartenBleiben() {
        String text = "Passwort: " + SynthetischeServer.P1 + " und " + THIN + "db01:1521/" + DIENST;
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(form(TextScannerStandServer.ALT.scan(text)),
                form(neu.stream().filter(f -> !ServerPruefstand.istServerFund(f)).toList()));
        assertEquals(2, ServerPruefstand.serverFunde(neu).size());
    }

    @Test
    void mensch_entscheidet_nichtUebergebeneFundeBleibenKlartext() {
        String text = THIN + "db01:1521/" + DIENST;
        List<Finding> funde = TextScanner.standard().scan(text);
        PseudonymizationResult nurHost = new Pseudonymizer().pseudonymize(text, funde.subList(0, 1));
        assertTrue(("jdbc:oracle:thin:@[[HOST_1]]:1521/" + DIENST).equals(nurHost.text()), "Dienst abgewaehlt");
        PseudonymizationResult keiner = new Pseudonymizer().pseudonymize(text, List.of());
        assertTrue(text.equals(keiner.text()), "alles abgewaehlt");
    }

    @Test
    void randfaelle_leerNullLeerraumUndSurrogate() {
        assertEquals(List.of(), ERKENNER.detect(""));
        assertEquals(List.of(), ERKENNER.detect("   \n\t "));
        NullPointerException e = assertThrows(NullPointerException.class, () -> ERKENNER.detect(null));
        assertEquals("text", e.getMessage());
        String emoji = new String(Character.toChars(0x1F600));
        String text = emoji + THIN + "db01:1521/" + DIENST + emoji;
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(2, funde.size());
        assertTrue("db01".equals(funde.get(0).originalValue()), "Host");
        assertTrue(DIENST.equals(funde.get(1).originalValue()), "Dienst");
        assertEquals(List.of("HOST:db01:jdbc-host"), kurz(THIN + "db01:1521/" + emoji), "Emoji statt Dienst");
        assertEquals(List.of("HOST:db01:jdbc-host"), kurz(THIN + "db01:1521" + emoji), "Emoji hinter dem Port");
    }

    @Test
    void roundtrip_mitUndOhnePasswort_zeichengleich() {
        for (String text : List.of(THIN + FQDN + ":1521/" + DIENST, "sqlplus scott/" + P3 + AT + "db01:1521/x1",
                "a " + THIN + "db01:1521\n" + THIN + "db02:1521/" + DIENST + "!")) {
            List<Finding> funde = TextScanner.standard().scan(text);
            PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
            ReidentificationResult zurueck = new Reidentifier().restore(p.text(), p.mapping());
            assertTrue(text.equals(zurueck.text()), "Roundtrip");
            assertTrue(zurueck.unresolved().isEmpty(), "unaufgeloeste Platzhalter");
        }
    }

    @Test
    void laufzeit_langeEingabenOhneZiel_sindLinear() {
        String text = ("sqlplus " + "u".repeat(29) + "/" + "p".repeat(100) + " ").repeat(5000);
        long start = System.nanoTime();
        assertEquals(List.of(), ERKENNER.detect(text));
        assertTrue(System.nanoTime() - start < 2_000_000_000L, "Laufzeit");
    }
}
