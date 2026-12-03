package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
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
 * Tests der ODBC/ADO-Regel im {@link ServerRecognizer} (Plan server-hosts-erkennung, T-6; Anforderung AK-17 bis
 * AK-20, AK-35 ODBC-Teil, AK-38 bis AK-42 ODBC-Teil, AK-48 ODBC-Teil): Schluessel und Namensgrenze, zweites Paar,
 * Zeilengrenzen, Werte (Praefix, Anhang, Form {@code host:port/dienst}), Wert-Test, Vorrang vor der FQDN-Regel,
 * Pseudonymisierung. Die bekannten Grenzen stehen in {@code OdbcGrenzenTest}. Alle Namen und Passwoerter sind
 * erfunden; Meldungen nennen nie einen Text.
 */
class OdbcRegelTest {

    private static final ServerRecognizer ERKENNER = new ServerRecognizer();
    private static final String P1 = SynthetischeServer.P1;

    /** Kurzform der Funde des Erkenners: {@code TYP:Wert:Quelle}. */
    private static List<String> kurz(String text) {
        List<String> liste = new ArrayList<>();
        for (Finding f : ERKENNER.detect(text)) {
            assertTrue(f.originalValue().equals(text.substring(f.start(), f.end())), "Teilstring-Invariante");
            liste.add(f.type().name() + ":" + f.originalValue() + ":" + f.source());
        }
        return liste;
    }

    private static String h(String wert) {
        return "HOST:" + wert + ":odbc-host";
    }

    private static String d(String wert) {
        return "DBDIENST:" + wert + ":odbc-dienst";
    }

    /** Fundliste ohne Werte: {@code Typ[start,ende)|Konfidenz|Quelle}. */
    private static List<String> form(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(f.type().name() + "[" + f.start() + "," + f.end() + ")|" + f.confidence() + "|" + f.source());
        }
        return liste;
    }

    // ------------------------------------------------------------------ AK-17: Referenz und Schluessel

    @Test
    void ak17_referenz_hostDienstUndDasPasswortDerGeheimnisErkennung() {
        String text = "Driver={X};Server=db01;Database=Demo;Uid=u;Pwd=" + P1 + ";";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(3, funde.size());
        Finding host = funde.get(0);
        assertEquals(ServerTypen.HOST, host.type());
        assertEquals(text.indexOf("db01"), host.start());
        assertEquals(text.indexOf("db01") + 4, host.end());
        assertEquals(0.90, host.confidence());
        assertEquals(ConfidenceLevel.SICHER, host.level());
        assertEquals("odbc-host", host.source());
        assertEquals(ServerRecognizer.QUELLE_ODBC_HOST, host.source());
        Finding dienst = funde.get(1);
        assertEquals(ServerTypen.DBDIENST, dienst.type());
        assertEquals(text.indexOf("Demo"), dienst.start());
        assertEquals(text.indexOf("Demo") + 4, dienst.end());
        assertEquals(0.90, dienst.confidence());
        assertEquals(ConfidenceLevel.SICHER, dienst.level());
        assertEquals("odbc-dienst", dienst.source());
        assertEquals(ServerRecognizer.QUELLE_ODBC_DIENST, dienst.source());
        assertEquals("PASSWORT", funde.get(2).type().name());
        // der PASSWORT-Fund ist der von vor dem Feature (Typ, Bereich, Konfidenz, Quelle)
        assertEquals(form(TextScannerStandServer.ALT.scan(text)), form(funde.subList(2, 3)));
    }

    @Test
    void ak17_pseudonymisiert_schluesselBleiben_nummernZaehlenUeberAlleTypen() {
        String text = "Server=db01;Database=Demo;";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        // P-1: der Zaehler gilt ueber alle Typen, also HOST_1 und DBDIENST_2
        assertTrue("Server=[[HOST_1]];Database=[[DBDIENST_2]];".equals(p.text()), "Platzhalter");
        ReidentificationResult zurueck = new Reidentifier().restore(p.text(), p.mapping());
        assertTrue(text.equals(zurueck.text()), "Roundtrip");
    }

    @Test
    void ak17_dataSourceUndInitialCatalog() {
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Data Source=db01;Initial Catalog=Demo;User Id=u"));
    }

    @Test
    void ak17_hostSchluessel_hostMitFqdn_zweiFundeOhneFqdnFund() {
        String text = "Host=db01.kvbsp.local;Database=Demo";
        assertEquals(List.of(h("db01.kvbsp.local"), d("Demo")), kurz(text));
        // Vorrang ODBC vor FQDN (Plan 1.8): kein zweiter Kandidat ueber denselben Bereich
        assertEquals(2, ERKENNER.detect(text).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SERVER=db01;DATABASE=Demo;", "server=db01;database=Demo;",
            "Data source=db01;initial catalog=Demo;", "DATA SOURCE=db01;INITIAL CATALOG=Demo",
            "hOsT=db01;dAtAbAsE=Demo"})
    void ak17_grossUndKleinschreibungDerSchluessel(String text) {
        assertEquals(List.of(h("db01"), d("Demo")), kurz(text));
    }

    @Test
    void ak17_leerraumUmDasGleichheitszeichenUndInDenWerten() {
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server = db01 ;Database = Demo ;"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server\t=\tdb01;Database=\tDemo"));
    }

    @Test
    void ak17_nurEinWertDesZweitenPaars_einFund() {
        assertEquals(List.of(h("db01")), kurz("Server=db01;Encrypt=yes"));
        assertEquals(List.of(d("Demo")), kurz("Database=Demo;Encrypt=yes"));
        assertEquals(List.of(h("db01")), kurz("Encrypt=yes;Server=db01"));
    }

    @Test
    void ak17_schluesselImText_verbindungMitDoppelpunktDavor() {
        // P-3: der Schluessel ist das Ende des Namens vor dem Gleichheitszeichen
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Verbindung: Server=db01;Database=Demo"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Die Zeichenfolge Server=db01;Database=Demo"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("SQL Server=db01;Database=Demo"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("cs: \"Server=db01;Database=Demo;\""));
    }

    @Test
    void ak17_schluesselMussDenNamenBeenden_undDavorSteht_NamensanfangOderLeerzeichen() {
        assertEquals(List.of(), kurz("Fileserver=x;Encrypt=yes"));
        assertEquals(List.of(), kurz("Hostname=db01;Encrypt=yes"));
        assertEquals(List.of(), kurz("Servername=db01;Encrypt=yes"));
        assertEquals(List.of(), kurz("SQLServer=db01;Encrypt=yes"));
        assertEquals(List.of(), kurz("my-server=db01;Encrypt=yes"));
        assertEquals(List.of(), kurz("my_server=db01;Encrypt=yes"));
        assertEquals(List.of(), kurz("xDatabase=Demo;Encrypt=yes"));
        assertEquals(List.of(h("db01")), kurz("my server=db01;Encrypt=yes"));
    }

    @Test
    void ak17_nameWirdHoechstens32ZeichenRueckwaertsGelesen_keinZuruecklesenDarueber() {
        // Der Namenslauf ist laenger als 32 Zeichen, der Schluessel steht hinter einem Leerzeichen: Fund.
        assertEquals(List.of(h("db01")), kurz("A".repeat(60) + " Server=db01;Encrypt=yes"));
        // Ein Buchstabe unmittelbar vor dem Schluessel: kein Schluessel, auch bei langem Namen.
        assertEquals(List.of(), kurz("x".repeat(60) + "Server=db01;Encrypt=yes"));
        // Ein langer Namenslauf ohne Schluessel am Ende: kein Fund.
        assertEquals(List.of(), kurz("x".repeat(100_000) + "=db01;Encrypt=yes"));
    }

    // ------------------------------------------------------------------ AK-18: Anhang bleibt

    @Test
    void ak18_protokollPraefixUndPortBleiben() {
        String text = "Server=tcp:db01,1433;Database=Demo;";
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(List.of(h("db01"), d("Demo")), kurz(text));
        assertEquals(text.indexOf("db01"), funde.get(0).start());
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server=np:db01;Database=Demo;"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server=lpc:db01;Database=Demo;"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server=TCP:db01;Database=Demo;"));
    }

    @Test
    void ak18_portMitDoppelpunktUndInstanzBleiben() {
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server=db01:1433;Database=Demo;"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server=db01\\SQLEXPRESS;Database=Demo;"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server=db01\\SQLEXPRESS,1433;Database=Demo;"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server=tcp:db01\\SQLEXPRESS;Database=Demo;"));
    }

    @Test
    void ak18_pseudonymisiert_praefixPortUndInstanzStehenByteGleich() {
        String text = "Server=tcp:db01\\SQLEXPRESS,1433;Database=Demo;";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("Server=tcp:[[HOST_1]]\\SQLEXPRESS,1433;Database=[[DBDIENST_2]];".equals(p.text()), "Struktur");
    }

    @Test
    void ak18_formHostPortDienst_wieImOracleZielMitOdbcQuellen() {
        String text = "Data Source=dbsrv-ora01:1521/ABRPROD;Application Name=x";
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(List.of(h("dbsrv-ora01"), d("ABRPROD")), kurz(text));
        assertEquals(0.90, funde.get(0).confidence());
        assertEquals(0.90, funde.get(1).confidence());
        assertEquals(List.of(h("dbsrv-ora01"), d("ABRPROD")), kurz("Data Source=dbsrv-ora01:1521:ABRPROD;Encrypt=yes"));
        assertEquals(List.of(h("dbsrv-ora01"), d("ABRPROD")),
                kurz("Data Source=//dbsrv-ora01:1521/ABRPROD;Encrypt=yes"));
        assertEquals(List.of(h("dbsrv-ora01"), d("ABRPROD")), kurz("Data Source=tcp:dbsrv-ora01:1521/ABRPROD;x=1"));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("Data Source=[[HOST_1]]:1521/[[DBDIENST_2]];Application Name=x".equals(p.text()), "Struktur");
    }

    @Test
    void ak18_formMitStandardDienstOderLeeremDienst_nurDerHost() {
        assertEquals(List.of(h("dbsrv-ora01")), kurz("Data Source=dbsrv-ora01:1521/ORCL;Encrypt=yes"));
        assertEquals(List.of(h("dbsrv-ora01")), kurz("Data Source=dbsrv-ora01:1521/;Encrypt=yes"));
        assertEquals(List.of(h("dbsrv-ora01")), kurz("Data Source=dbsrv-ora01:1521;Encrypt=yes"));
        assertEquals(List.of(d("ABRPROD")), kurz("Data Source=localhost:1521/ABRPROD;Encrypt=yes"));
    }

    @Test
    void ak18_formHatNichtDenGanzenWert_hostEndetAmDoppelpunkt() {
        // Leerzeichen im Dienstteil: die Form passt nicht, der Host endet am ersten Doppelpunkt
        assertEquals(List.of(h("dbsrv-ora01")), kurz("Data Source=dbsrv-ora01:1521/ABR PROD;Encrypt=yes"));
        // sechs Ziffern als Port: keine Form, der Host endet am Doppelpunkt
        assertEquals(List.of(h("dbsrv-ora01")), kurz("Data Source=dbsrv-ora01:123456/ABRPROD;Encrypt=yes"));
    }

    @Test
    void ak18_hostMitKommaOhnePortZiffernBleibtBisZumKomma() {
        assertEquals(List.of(h("db01")), kurz("Server=db01,abc;Encrypt=yes"));
    }

    // ------------------------------------------------------------------ AK-19: zweites Paar

    @ParameterizedTest
    @ValueSource(strings = {"Server=db01", "Server=db01;", "Setzen Sie Server=db01 in der Verbindungszeichenfolge",
            "Database=Demo", "Server=db01;\nDatabase=Demo", "Server=db01;\r\nDatabase=Demo",
            "Server=db01;\rDatabase=Demo", "Die Angabe Server=db01 steht allein in der Zeile."})
    void ak19_ohneZweitesPaarInDerselbenZeile_keinFund(String text) {
        assertEquals(List.of(), kurz(text));
    }

    @Test
    void ak19_auchUnicodeZeilenumbruecheTrennenDieZeilen_keinFund() {
        for (char umbruch : new char[] {(char) 0x85, (char) 0x2028, (char) 0x2029}) {
            assertEquals(List.of(), kurz("Server=db01;" + umbruch + "Database=Demo"), "Umbruch " + (int) umbruch);
        }
    }

    @Test
    void ak19_zeilenumbruchTrenntDieZeilen_jedeZeileWirdFuerSichGeprueft() {
        assertEquals(List.of(h("db01"), d("Demo"), h("db02"), d("Test")),
                kurz("Server=db01;Database=Demo;\nServer=db02;Database=Test;"));
        // eine Zeile mit zwei Paaren, die naechste mit einem: nur die erste wird ausgewertet
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Server=db01;Database=Demo;\r\nServer=db02;\nx"));
    }

    @Test
    void ak19_leerePaareZaehlenAlsPaar_dasZweitePaarMussAberEinNamenszeichenHaben() {
        assertEquals(List.of(h("db01")), kurz("Server=db01;x="));
        assertEquals(List.of(), kurz("Server=db01;=x"), "kein Namenszeichen vor dem Gleichheitszeichen");
        assertEquals(List.of(), kurz("Server=db01;  =x"), "nur Leerzeichen vor dem Gleichheitszeichen");
        assertEquals(List.of(), kurz("Server=db01;(a)=x"), "Klammer ist kein Namenszeichen");
    }

    @Test
    void ak19_wiederholterSchluesselIstEinAbschnittMitEinemPaar() {
        assertEquals(List.of(), kurz("Server=Server=Server="));
        assertEquals(List.of(h("a"), h("a")), kurz("Server=a;Server=a;"));
    }

    // ------------------------------------------------------------------ AK-20: kein Fund

    @ParameterizedTest
    @ValueSource(strings = {"Server=localhost;Database=master;", "Server=.;Database=tempdb",
            "Server=<host>;Database=<db>", "Server=${DB_HOST};Database=${DB_NAME}", "Server=%DB_HOST%;Encrypt=yes",
            "Server=;Database=;", "Server=*;Encrypt=yes", "Server=meine Daten;Encrypt=yes",
            "Server=192.0.2.10;Encrypt=yes", "Server=$(DB_HOST);Database=$(DB_NAME)",
            "Server={{ db_host }};Database={{ db_name }}", "Server=LOCALHOST;Database=Model;Encrypt=yes",
            "Data Source=(local);Initial Catalog=master;Encrypt=yes", "Host=localhost;Database=postgres;Port=5432",
            "Server=localhost;Database=XE;x=1", "Server=localhost;Database=ORCLPDB1;x=1", "Server=[host];x=1"})
    void ak20_werteOhneFund(String text) {
        assertEquals(List.of(), kurz(text));
    }

    @Test
    void ak20_loopbackAlsHost_keinOdbcFund() {
        // die Loopback-Adresse entsteht zur Laufzeit (der Waechter fuer IPv4 laesst sie als Literal nicht zu)
        assertEquals(List.of(), kurz("Server=" + ServerPruefstand.LOOPBACK + ";Encrypt=yes"));
        assertEquals(List.of(d("Demo")), kurz("Server=" + ServerPruefstand.LOOPBACK + ";Database=Demo"));
    }

    @Test
    void ak20_localDerDienstBleibtFund() {
        assertEquals(List.of(d("Demo")), kurz("Server=(local);Database=Demo"));
        assertEquals(List.of(d("Demo")), kurz("Server=localhost;Database=Demo"));
        assertEquals(List.of(d("Demo")), kurz("Server=.;Database=Demo"));
    }

    @Test
    void ak20_loopbackBleibtFundDesIpv4Bestands() {
        String text = "Server=" + ServerPruefstand.LOOPBACK + ";Encrypt=yes";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(form(TextScannerStandServer.ALT.scan(text)), form(funde));
        assertEquals(1, funde.size());
        assertEquals("IP", funde.get(0).type().name());
    }

    @Test
    void ak20_hostUndDienstWertMitJdbcOderUrlWirdNichtAusgewertet() {
        // P-3: Werte mit jdbc: oder :// gehoeren der Oracle-Regel bzw. dem URL-Bestand
        String jdbc = "Server=jdbc:oracle:thin:@db01:1521/ABRPROD;Encrypt=yes";
        assertTrue(ERKENNER.detect(jdbc).stream().noneMatch(f -> f.source().startsWith("odbc-")));
        assertEquals(List.of("HOST:db01:jdbc-host", "DBDIENST:ABRPROD:jdbc-dienst"), kurz(jdbc));
        assertEquals(List.of(d("Demo")), kurz("Server=https://wiki.example/x;Database=Demo"));
        assertEquals(List.of(), kurz("Server=JDBC:x;Encrypt=yes"));
        assertEquals(List.of(), kurz("Database=jdbc:x;Encrypt=yes"));
    }

    // ------------------------------------------------------------------ Grenzen der Werte

    @Test
    void werte_laengenGrenzen_hostBis253_dienstBis128() {
        String host253 = "a".repeat(253);
        assertEquals(List.of(h(host253)), kurz("Server=" + host253 + ";Encrypt=yes"));
        assertEquals(List.of(), kurz("Server=" + "a".repeat(254) + ";Encrypt=yes"));
        String dienst128 = "d".repeat(128);
        assertEquals(List.of(d(dienst128)), kurz("Database=" + dienst128 + ";Encrypt=yes"));
        assertEquals(List.of(), kurz("Database=" + "d".repeat(129) + ";Encrypt=yes"));
    }

    @Test
    void werte_dienstMitSonderzeichenDollarRauteUndPunkt() {
        assertEquals(List.of(d("ABR$PROD-2")), kurz("Database=ABR$PROD-2;Encrypt=yes"));
        assertEquals(List.of(d("ABR#PROD_x.y")), kurz("Initial Catalog=ABR#PROD_x.y;Encrypt=yes"));
    }

    @Test
    void werte_hostMitUnterstrichBindestrichUndPunkten() {
        assertEquals(List.of(h("db_01-a")), kurz("Server=db_01-a;Encrypt=yes"));
        assertEquals(List.of(h("db01.kvbsp.local")), kurz("Server=db01.kvbsp.local;Encrypt=yes"));
        assertEquals(List.of(h("srv01.local"), d("Demo")), kurz("Server=srv01.local;Database=Demo"));
    }

    @Test
    void werte_zeichenAusserhalbDerMenge_keinFundUndKeinTeilfund() {
        assertEquals(List.of(), kurz("Server=db 01;Encrypt=yes"));
        assertEquals(List.of(), kurz("Server=db01 extra;Encrypt=yes"));
        assertEquals(List.of(), kurz("Server=db/01;Encrypt=yes"));
        assertEquals(List.of(), kurz("Server=\"db01\";Encrypt=yes"));
        assertEquals(List.of(), kurz("Database=\"Demo\";Encrypt=yes"));
        assertEquals(List.of(), kurz("Database=Demo Test;Encrypt=yes"));
        assertEquals(List.of(), kurz("Database=Demo=x;Encrypt=yes"));
    }

    @Test
    void werte_standardnamenNurDerDienstWirdVerworfen_nichtDerHostMitGleichemNamen() {
        assertEquals(List.of(h("master")), kurz("Server=master;Encrypt=yes"), "Host master ist ein Host");
        assertEquals(List.of(), kurz("Database=master;Encrypt=yes"));
    }

    // ------------------------------------------------------------------ Anordnung und Mehrfachfunde

    @Test
    void mehrereZeichenfolgenInEinerZeile_jedeEinzeln() {
        assertEquals(List.of(h("db01"), d("Demo"), h("db02")),
                kurz("Server=db01;Database=Demo;Server=db02"));
        assertEquals(List.of(h("db01"), d("Demo"), h("db02"), d("Test")),
                kurz("Server=db01;Database=Demo;Server=db02;Database=Test;"));
    }

    @Test
    void zeilenumbrueche_alleSechsArten_trennenDieZeilen() {
        for (String umbruch : List.of("\n", "\r", "\r\n", String.valueOf((char) 0x85), String.valueOf((char) 0x2028),
                String.valueOf((char) 0x2029))) {
            assertEquals(List.of(h("db01"), d("Demo")),
                    kurz("Server=db01;Database=Demo;" + umbruch + "Server=db02;" + umbruch + "x"),
                    "Umbruch " + (int) umbruch.charAt(0));
        }
    }

    @Test
    void rahmen_anfuehrungszeichenUndKlammernUmDieZeichenfolge() {
        assertEquals(List.of(h("db01"), d("Demo")), kurz("cs: \"Server=db01;Database=Demo;\""));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("(Server=db01;Database=Demo;)"));
        assertEquals(List.of(h("db01"), d("Demo")), kurz("Connection string: Server=db01;Database=Demo;"));
    }

    // ------------------------------------------------------------------ Vorrang, Zusammenspiel, Bestand

    @Test
    void vorrang_oracleVorOdbcVorFqdn_ausgabeSortiertUndUeberlappungsfrei() {
        String text = "Data Source=jdbc:oracle:thin:@" + SynthetischeServer.FQDN + ":1521/" + SynthetischeServer.DIENST
                + ";Server=db01.kvbsp.local;Database=Demo und app01.kvbsp.local";
        List<Finding> funde = ERKENNER.detect(text);
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "Ueberlappung bei " + i);
        }
        assertTrue(funde.stream().anyMatch(f -> f.source().equals("jdbc-host")));
        assertTrue(funde.stream().anyMatch(f -> f.source().equals("odbc-host")));
        assertTrue(funde.stream().anyMatch(f -> f.source().equals("fqdn")), "freier FQDN bleibt");
        // jeder Name steht genau einmal: die Wirte db01.kvbsp.local und dbsrv-ora01.kvbsp.local ohne fqdn-Doppel
        assertEquals(1, funde.stream().filter(f -> f.originalValue().equals("db01.kvbsp.local")).count());
        assertEquals(1, funde.stream().filter(f -> f.originalValue().equals(SynthetischeServer.FQDN)).count());
    }

    /**
     * Eigenschaftstest (Plan T-6): Die Ausgabe des Erkenners ist ueber alle Korpora, die Grenzfaelle und die ersten
     * 20 000 Texte des Verbindungs-Generators sortiert und paarweise ueberlappungsfrei, jeder Fund hat eine der fuenf
     * Quellen mit dem passenden Typ und die Teilstring-Invariante; kein ODBC-Fund ueberlappt einen Oracle-Fund (der
     * Vorrang Oracle vor ODBC vor FQDN macht jede Position hoechstens einem Fund zu eigen).
     */
    @Test
    void ausgabe_istSortiertUeberlappungsfrei_ueberKorporaGrenzfaelleUndVerbindungsGenerator() {
        List<String> texte = new ArrayList<>(ServerPruefstand.negativSaetze());
        for (ServerPositivKorpus.Fall fall : ServerPositivKorpus.faelle()) {
            texte.add(fall.text());
        }
        texte.addAll(ServerPruefstand.grenzfaelle());
        List<ServerPositivGenerator.Text> generiert = ServerPositivGenerator.oracleOdbc().texte();
        for (ServerPositivGenerator.Text t : generiert.subList(0, 20_000)) {
            texte.add(t.text());
        }
        int odbc = 0;
        for (String text : texte) {
            List<Finding> funde = ERKENNER.detect(text);
            for (int i = 0; i < funde.size(); i++) {
                Finding f = funde.get(i);
                boolean host = f.source().equals("fqdn") || f.source().equals("jdbc-host")
                        || f.source().equals("odbc-host");
                boolean dienst = f.source().equals("jdbc-dienst") || f.source().equals("odbc-dienst");
                assertTrue(host || dienst, "Quelle");
                assertEquals(host ? ServerTypen.HOST : ServerTypen.DBDIENST, f.type(), "Typ");
                assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring-Invariante");
                if (i > 0) {
                    assertTrue(funde.get(i - 1).end() <= f.start(), "Ueberlappung oder Reihenfolge");
                }
                odbc += f.source().startsWith("odbc-") ? 1 : 0;
            }
        }
        assertTrue(odbc > 10_000, "zu wenige ODBC-Funde fuer eine Aussage: " + odbc);
    }

    @Test
    void kontextwortPasswortNebenDerZeichenfolge_beideFundartenBleiben_passwortFundUnveraendert() {
        String text = "Passwort: " + P1 + " neben Server=db01;Database=Demo";
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(form(TextScannerStandServer.ALT.scan(text)),
                form(neu.stream().filter(f -> !ServerPruefstand.istServerFund(f)).toList()));
        assertEquals(2, ServerPruefstand.serverFunde(neu).size());
    }

    @Test
    void bestandUnveraendert_ohneDieFundeDesFeaturesIstDieListeDieVonVorDemFeature() {
        String text = "Ticket #48213, 192.0.2.10 und Driver={X};Server=db01;Database=Demo;Uid=u;Pwd=" + P1 + ";";
        List<Finding> neu = TextScanner.standard().scan(text);
        assertEquals(form(TextScannerStandServer.ALT.scan(text)),
                form(neu.stream().filter(f -> !ServerPruefstand.istServerFund(f)).toList()));
        assertEquals(2, ServerPruefstand.serverFunde(neu).size());
    }

    @Test
    void passwortWerte_pwdUndPasswordPaarenBleibenUnveraendert_keinOdbcFundDarauf() {
        for (String text : List.of("Server=db01;Database=Demo;Pwd=" + P1 + ";",
                "Server=db01;Database=Demo;Password=" + P1)) {
            List<Finding> neu = TextScanner.standard().scan(text);
            assertEquals(form(TextScannerStandServer.ALT.scan(text)),
                    form(neu.stream().filter(f -> !ServerPruefstand.istServerFund(f)).toList()));
            assertEquals(1, neu.stream().filter(f -> f.type().name().equals("PASSWORT")).count());
        }
    }

    @Test
    void pseudonymisiertMitPasswort_keinKlartextImErgebnis_roundtripZeichengleich() {
        String text = "Driver={X};Server=db01;Database=Demo;Uid=u;Pwd=" + P1 + ";";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertFalse(p.text().contains("db01"), "Host");
        assertFalse(p.text().contains("Demo"), "Dienst");
        assertFalse(p.text().contains(P1), "Passwort");
        assertTrue(p.text().startsWith("Driver={X};Server=[[HOST_1]];Database=[[DBDIENST_2]];Uid=u;Pwd="), "Struktur");
        ReidentificationResult zurueck = new Reidentifier().restore(p.text(), p.mapping());
        assertTrue(text.equals(zurueck.text()), "Roundtrip");
        assertTrue(zurueck.unresolved().isEmpty(), "unaufgeloeste Platzhalter");
    }

    @Test
    void mensch_entscheidet_nichtUebergebeneFundeBleibenKlartext() {
        String text = "Server=db01;Database=Demo;";
        List<Finding> funde = TextScanner.standard().scan(text);
        PseudonymizationResult nurHost = new Pseudonymizer().pseudonymize(text, funde.subList(0, 1));
        assertTrue("Server=[[HOST_1]];Database=Demo;".equals(nurHost.text()), "nur der Host");
    }

    @Test
    void gleicherWertGleicherTypGleicherPlatzhalter_verschiedeneWerteVerschiedene() {
        String text = "Server=db01;Database=Demo;\nServer=db01;Database=Test;";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("Server=[[HOST_1]];Database=[[DBDIENST_2]];\nServer=[[HOST_1]];Database=[[DBDIENST_3]];"
                .equals(p.text()), "Platzhalter");
    }

    // ------------------------------------------------------------------ Randfaelle und Determinismus

    @Test
    void nullText_nullPointerExceptionMitMeldungText() {
        NullPointerException e = assertThrows(NullPointerException.class, () -> ERKENNER.detect(null));
        assertEquals("text", e.getMessage());
    }

    @Test
    void leererTextUndLeerraum_keinFund() {
        assertEquals(List.of(), ERKENNER.detect(""));
        assertEquals(List.of(), ERKENNER.detect("   \t\n  \r\n "));
        assertEquals(List.of(), ERKENNER.detect(";;;;"));
        assertEquals(List.of(), ERKENNER.detect("====="));
    }

    @Test
    void gleicherTextGleicheFundliste() {
        String text = "x Server=db01;Database=Demo;\nServer=db02;Database=Test; " + SynthetischeServer.FQDN;
        assertEquals(ERKENNER.detect(text), ERKENNER.detect(text));
    }

    @Test
    void emojiVorUndHinterDenWerten_keinFundMitteInEinemSurrogatpaar() {
        String emoji = new String(Character.toChars(0x1F600));
        // vor dem Schluessel: Der Fund bleibt, die Grenzen liegen nie in einem Surrogatpaar
        String text = emoji + "Server=db01;Database=Demo;" + emoji;
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(List.of(h("db01"), d("Demo")), kurz(text), "Emoji am Rand des Textes");
        for (Finding f : funde) {
            assertFalse(Character.isLowSurrogate(text.charAt(f.start())), "Anfang im Surrogatpaar");
            assertFalse(Character.isHighSurrogate(text.charAt(f.end() - 1)), "Ende im Surrogatpaar");
        }
        // im Wert: Zeichen ausserhalb der Menge, kein Fund und kein Teilfund (G-12)
        assertEquals(List.of(), kurz("Server=db01" + emoji + ";Encrypt=yes"));
        assertEquals(List.of(), kurz("Database=" + emoji + "Demo;Encrypt=yes"));
    }
}
