package de.skillshield.core.recognizer.geheimnis;

import static de.skillshield.core.SynthetischeGeheimnisse.P1;
import static de.skillshield.core.SynthetischeGeheimnisse.P2;
import static de.skillshield.core.SynthetischeGeheimnisse.P3;
import static de.skillshield.core.SynthetischeGeheimnisse.P6;
import static de.skillshield.core.SynthetischeGeheimnisse.P_GEHEIM;
import static de.skillshield.core.SynthetischeGeheimnisse.P_LEERZEICHEN_OHNE;
import static de.skillshield.core.SynthetischeGeheimnisse.P_SEMIKOLON;
import static de.skillshield.core.SynthetischeGeheimnisse.T;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Verbindungszeichenfolgen und Kommandozeile (Plan geheimnisse-erkennung, T-8): AK-24 (ODBC/ADO), AK-25 (Oracle-Form),
 * AK-26 (Punkt im Ziel, bekannte Grenze G-6), AK-27 (Kommandozeile), AK-28 (URLs mit Zugangsdaten), dazu die
 * Attributpaare und die Azure-Schluessel des Nachtrags. Alle Tests laufen gegen {@code TextScanner.standard()};
 * Funde werden mit Typ, Bereich, Konfidenz und Quelle verglichen. Meldungen nennen nur Fall-Nummern und Zahlen, nie
 * einen Text oder Wert (Plan Kapitel 6.1).
 */
class VerbindungTest {

    private static final TextScanner STANDARD = TextScanner.standard();
    private static final String VERBINDUNG = "passwort-verbindung";
    private static final String KONTEXT = "passwort-kontext";
    private static final String TOKEN_QUELLE = "token-kontext";
    private static final String AT = "@";

    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();

    private static List<Finding> geheimnisse(String text) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : STANDARD.scan(text)) {
            if (GeheimnisTypen.istGeheimnistyp(f.type())) {
                liste.add(f);
            }
        }
        return liste;
    }

    private static Finding erwartet(FindingType typ, String text, String wert, int ab, double konfidenz,
            String quelle) {
        int start = text.indexOf(wert, ab);
        assertTrue(start >= 0, "Wert steht im Text");
        return new Finding(typ, wert, start, start + wert.length(), konfidenz, quelle);
    }

    /** Genau ein Geheimnis-Fund ueber {@code wert} (erstes Vorkommen ab {@code ab}). */
    private static void genau(String id, String text, String wert, int ab, FindingType typ, double konfidenz,
            String quelle) {
        assertEquals(List.of(erwartet(typ, text, wert, ab, konfidenz, quelle)), geheimnisse(text), id);
    }

    private static void passwort(String id, String text, String wert) {
        genau(id, text, wert, 0, GeheimnisTypen.PASSWORT, 0.95, VERBINDUNG);
    }

    private static void token(String id, String text, String wert) {
        genau(id, text, wert, 0, GeheimnisTypen.TOKEN, 0.95, TOKEN_QUELLE);
    }

    private static void keinFund(String id, String text) {
        assertEquals(List.of(), geheimnisse(text), id);
    }

    private static String pseudo(String text) {
        // Umgestellt durch server-hosts-erkennung T-6: alt: pseudonymisiert wurden alle Funde von standard(); neu: nur
        // die Funde ohne die sechs Quellen des Features (Plan 6.4): Die ODBC-Zeichenfolgen dieses Tests (Server=...;
        // Database=...) liefern jetzt zusaetzlich HOST- und DBDIENST-Funde; die Erwartungen bleiben unveraendert.
        PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text,
                de.skillshield.core.recognizer.ServerStand.ohneServerFunde(STANDARD.scan(text)));
        assertTrue(text.equals(REIDENTIFIER.restore(p.text(), p.mapping()).text()), "Roundtrip");
        return p.text();
    }

    // ------------------------------------------------------------------ AK-24 (ODBC/ADO)

    @Test
    void ak24_odbcMitZweitemPaar_einFundUeberDenWert_quellePasswortVerbindung() {
        passwort("AK-24a", "Driver={X};Server=Beispiel;Database=Demo;Uid=u;Pwd=" + P1 + ";", P1);
        passwort("AK-24b", "Server=Beispiel;Password=" + P3 + ";Database=Demo", P3);
        passwort("AK-24c", "Server=Beispiel;Pwd=" + P_GEHEIM + ";", P_GEHEIM);
        passwort("AK-24d", "Server=Beispiel;Pwd=" + P_LEERZEICHEN_OHNE + ";", P_LEERZEICHEN_OHNE);
        passwort("AK-24e", "Server=Beispiel;Pwd='" + P_SEMIKOLON + "'", P_SEMIKOLON);
        passwort("AK-24f", "Server=Beispiel;PWD={" + P_SEMIKOLON + "}", P_SEMIKOLON);
        passwort("AK-24g", "Server=Beispiel;Uid=u;Passwd=" + P2, P2);
        passwort("AK-24h", "Server=Beispiel;Pwd=\"" + P2 + "\";x=1", P2);
        passwort("AK-24i", "Server=Beispiel; Password = " + P1 + " ;Database=Demo", P1);
    }

    @Test
    void ak24_odbc_keinFundBeiLeerMaskeVariable() {
        keinFund("AK-24 leer", "Server=Beispiel;Pwd=;");
        keinFund("AK-24 Variable", "Server=Beispiel;Pwd=${PW};");
        keinFund("AK-24 Maske", "Server=Beispiel;Pwd=xxxxxx;");
        keinFund("AK-24 leere Anfuehrung", "Server=Beispiel;Pwd='';Database=Demo");
        keinFund("AK-24 Platzhalter", "Server=Beispiel;Pwd=<Passwort>;Database=Demo");
        keinFund("AK-24 Prozent", "Server=Beispiel;Password=%PW%;Database=Demo");
        keinFund("AK-24 ersetzt", "Server=Beispiel;Password=[[PASSWORT_1]];Database=Demo");
    }

    @Test
    void ak24_odbcOhneZweitesPaar_dieAllgemeineRegelMitVollemWerttest() {
        keinFund("AK-24 geheim", "Password=" + P_GEHEIM);
        genau("AK-24 P1 allein", "Password=" + P1, P1, 0, GeheimnisTypen.PASSWORT, 0.95, KONTEXT);
        keinFund("AK-24 Pwd mit Semikolon allein", "Pwd=" + P_GEHEIM + ";");
        // ein Paar, dessen Name selbst ein Schluessel ist, zaehlt nicht als zweites Paar
        List<Finding> funde = geheimnisse("pw=" + P1 + "; pwd=" + P2);
        assertEquals(2, funde.size(), "zwei Funde");
        assertTrue(funde.stream().allMatch(f -> f.source().equals(KONTEXT)), "beide aus der Kontextregel");
    }

    @Test
    void ak24_odbc_derRestHinterDemWertBleibt_strukturerhalten() {
        String text = "Server=Beispiel;Password=" + P3 + ";Database=Demo";
        assertTrue("Server=Beispiel;Password=[[PASSWORT_1]];Database=Demo".equals(pseudo(text)), "Struktur");
        String xml = "<add name=\"Default\" connectionString=\"Server=a;Uid=u;Pwd=" + P2 + "\" providerName=\"x\" />";
        assertTrue(("<add name=\"Default\" connectionString=\"Server=a;Uid=u;Pwd=[[PASSWORT_1]]\" "
                + "providerName=\"x\" />").equals(pseudo(xml)), "Attribut");
        passwort("Attribut", xml, P2);
        String json = "{\"Default\": \"Server=a;Uid=u;Pwd=" + P2 + "\", \"Other\": \"x\"}";
        passwort("JSON", json, P2);
    }

    @Test
    void odbc_wertAufDerNaechstenZeile_gilt_dieAllgemeineRegel() {
        String text = "Server=a;Pwd=\n" + P1;
        genau("Umbruch", text, P1, 0, GeheimnisTypen.PASSWORT, 0.80, KONTEXT);
    }

    @Test
    void odbc_schluesselNichtAmPaaranfang_oderOhneGleichheitszeichen_istKeinOdbcFund() {
        // hinter einem Wort: der Schluessel steht nicht am Anfang eines Paars; die Kontextregel gilt wie bisher
        List<Finding> a = geheimnisse("Server=a;Das Pwd=" + P1 + ";");
        assertEquals(1, a.size(), "Kontextregel");
        assertEquals(KONTEXT, a.get(0).source(), "Quelle");
        keinFund("Doppelpunkt", "Server=a;Pwd: " + P_GEHEIM + ";");
        // hinter einem geschlossenen Anfuehrungszeichen mit Leerraum ist es kein Paaranfang
        keinFund("nach Anfuehrung", "x=\"a\" Pwd=" + P_GEHEIM + ";");
    }

    @Test
    void odbc_gleichheitszeichenImWertInAnfuehrung_machtKeineZeichenfolge_dieKontextregelGilt() {
        // Der Positiv-Generator (AK-38) enthaelt Werte mit = in Anfuehrungszeichen: Die Zeile hat kein zweites Paar.
        for (String text : List.of("Pwd = \"x=" + P2 + "\"", "password = \"" + P2 + "=\" (siehe Tresor)",
                "Password = \"a=" + P1 + "\" und danach neu starten")) {
            List<Finding> funde = geheimnisse(text);
            assertEquals(1, funde.size(), "Zahl");
            assertEquals(KONTEXT, funde.get(0).source(), "Quelle");
        }
    }

    @Test
    void odbc_wertUeber256Zeichen_dieKontextregelGiltWieBisher() {
        String lang = "a1".repeat(200);
        List<Finding> funde = geheimnisse("Server=a;Pwd=" + lang + ";x=1");
        assertEquals(1, funde.size(), "ein Fund");
        assertEquals(KONTEXT, funde.get(0).source(), "Quelle");
    }

    @Test
    void odbc_wertAmEndeEinesAttributs_endetVorDemSchliessendenAnfuehrungszeichen() {
        String text = "<add connectionString=\"Server=a;Uid=u;Pwd=" + P2 + "\" />";
        passwort("Attribut ohne Semikolon", text, P2);
        // ohne zweites Paar (die Zeile beginnt mit < und nicht mit einem Namen) gilt die allgemeine Regel
        genau("Attribut ohne zweites Paar", "<add connectionString=\"Server=a;Pwd=" + P2 + "\" />", P2, 0,
                GeheimnisTypen.PASSWORT, 0.95, KONTEXT);
        assertTrue(("<add connectionString=\"Server=a;Pwd=[[PASSWORT_1]]\" />")
                .equals(pseudo("<add connectionString=\"Server=a;Pwd=" + P2 + "\" />")), "Struktur ohne zweites Paar");
        String einfach = "x='Server=a;Pwd=" + P2 + "' rest";
        passwort("einfache Anfuehrung", einfach, P2);
    }

    // ------------------------------------------------------------------ Azure (AccountKey, SharedAccessKey)

    @Test
    void azure_accountKeyUndSharedAccessKey_einTokenFundUeberDenWert() {
        String konto = "DefaultEndpointsProtocol=https;AccountName=demo;AccountKey=" + T
                + ";EndpointSuffix=core.windows.net";
        token("AccountKey", konto, T);
        String bus = "Endpoint=example.invalid;SharedAccessKeyName=send;SharedAccessKey=" + T;
        token("SharedAccessKey", bus, T);
        keinFund("AccountKey Platzhalter", "AccountName=demo;AccountKey=<key>;EndpointSuffix=core.windows.net");
        keinFund("SharedAccessKeyName allein", "Endpoint=sb://example.invalid/;SharedAccessKeyName=send");
        assertTrue(("DefaultEndpointsProtocol=https;AccountName=demo;AccountKey=[[TOKEN_1]];"
                + "EndpointSuffix=core.windows.net").equals(pseudo(konto)), "Struktur");
    }

    @Test
    void bekannteGrenze_g4_serviceBusEndpointMitSchema_derUrlFundDecktDenSchluessel() {
        // G-4: Beginnt die Zeichenfolge mit Endpoint=sb://..., erfasst der bestehende URL-Erkenner die ganze Zeile bis
        // zum Leerraum; der Schluessel ist im URL-Fund geschuetzt, es entsteht kein TOKEN-Fund (Struktur geht
        // verloren).
        String bus = "Endpoint=sb://example.invalid/;SharedAccessKeyName=send;SharedAccessKey=" + T;
        assertEquals(List.of(), geheimnisse(bus), "kein Geheimnis-Fund");
        int start = bus.indexOf(T);
        List<Finding> funde = STANDARD.scan(bus);
        assertEquals(1, funde.size(), "ein URL-Fund");
        assertTrue(funde.get(0).start() <= start && start + T.length() <= funde.get(0).end(), "deckt den Schluessel");
        assertTrue(!pseudo(bus).contains(T), "pseudonymisiert");
    }

    @Test
    void bekannteGrenze_g20_odbcPlatzhalterMitSonderzeichen_istEinFund() {
        // G-20 gilt auch hinter dem Schluessel einer Zeichenfolge: Ein Wert wie @@DB_PWD@@ ist keine Maske nach W5.
        List<Finding> funde = geheimnisse("Server=db01;Database=Demo;Uid=svc_x;Pwd=@@DB_PWD@@;");
        assertEquals(1, funde.size(), "Zahl");
        assertEquals(VERBINDUNG, funde.get(0).source(), "Quelle");
    }

    @Test
    void bekannteGrenze_accountKeyOhneZweitesPaar_istKeinStamm_keinFund() {
        // Entscheidung zu T-8: accountkey ist kein Stamm der Kontextregel. Mit dem Stamm verlor der Zufallslauf in 18
        // von 120 000 Texten eine von T-7 geschuetzte Position (das Kontextwort als Wert verbraucht den Kontext).
        keinFund("AccountKey mit Doppelpunkt", "AccountKey: " + T);
        keinFund("AccountKey allein", "AccountKey=" + T);
        keinFund("account_key", "account_key: " + T);
    }

    /**
     * Bekannte Grenze (T-9, Mischmenge): Die Anker der Verbindungsregel ({@code --password}, {@code sqlplus},
     * {@code conn}) brauchen Leerraum oder den Zeilenanfang davor; ohne Leerraum an ein Vorwort geklebt
     * ({@code x.json--password Wert}) ist es kein Fund. Gegenproben mit Leerzeichen sind Funde.
     */
    @Test
    void bekannteGrenze_ankerOhneLeerraumDavor_keinFund() {
        assertTrue(!gedeckt("x.json--password " + P1, P1), "--password an ein Vorwort geklebt");
        assertTrue(!gedeckt("a.cfg--password " + P1, P1), "--password an eine Datei geklebt");
        assertTrue(!gedeckt("x.jsonsqlplus scott/" + P1 + AT + "ORCL", P1), "sqlplus geklebt");
        assertTrue(!gedeckt("x.jsonconn scott/" + P1 + AT + "ORCL", P1), "conn geklebt");
        assertTrue(gedeckt("a.cfg --password " + P1, P1), "Gegenprobe --password mit Leerzeichen");
        assertTrue(gedeckt("abc sqlplus scott/" + P1 + AT + "ORCL", P1), "Gegenprobe sqlplus mit Leerzeichen");
    }

    private static boolean gedeckt(String text, String wert) {
        int p = text.indexOf(wert);
        for (Finding f : geheimnisse(text)) {
            if (f.start() <= p && f.end() >= p + wert.length()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Bekannte Grenze (T-9, security; "T-9: AccountKey hinter Text in derselben Zeile"): Ein Azure-Schluessel in der
     * Form {@code Server=a;AccountKey=Wert;} bleibt lesbar, wenn in derselben Zeile Text davor steht. Ursache: Die
     * Verbindungsregel liest Paare ab dem Zeilenanfang, und ein Paarname besteht nur aus Buchstaben, Ziffern,
     * Leerzeichen, {@code _} und {@code -}; steht vor {@code Server=a} ein Wort mit Satzzeichen ({@code Hinweis: },
     * {@code a.cfg }, {@code a, }, URL, IP, E-Mail), wird der erste Paarname ungueltig, das zweite Paar
     * ({@code AccountKey=}) fehlt und es gibt keinen Fund. Nicht betroffen sind volle Azure-Zeichenfolgen mit
     * {@code DefaultEndpointsProtocol} und {@code EndpointSuffix}, {@code Pwd}/{@code Password} mit einem Paar
     * dahinter und der Zeilenanfang. Behebung (Paarnamen ab dem letzten Leerraum oder Satzzeichen lesen) waere
     * Produktcode und ist ein Folgethema.
     */
    @Test
    void bekannteGrenze_accountKeyMitTextVorDerZeichenfolge_keinFund() {
        String paar = "Server=a;AccountKey=" + T + ";";
        List<String> mitText = List.of("Hinweis: " + paar, "a.cfg " + paar,
                "Verbindung: AccountName=a;AccountKey=" + T + ";", "Siehe Ticket 4711. " + paar, "a, " + paar,
                "https://host.example/x " + paar, "svc_x" + AT + "host.example " + paar);
        for (int i = 0; i < mitText.size(); i++) {
            assertTrue(!gedeckt(mitText.get(i), T), "Fall " + i + ": Schluessel bleibt lesbar");
        }
        // Gegenproben: Zeilenanfang, volle Azure-Zeichenfolge, Pwd mit Paar dahinter, Text ohne Satzzeichen davor,
        // weiteres Paar hinter dem Schluessel
        assertTrue(!gedeckt("a.cfg" + paar, T), "A2: Server=a an das Vorwort geklebt");
        assertTrue(gedeckt("abc" + paar, T), "Gegenprobe zu A2: Buchstaben davor, Paarname bleibt gueltig");
        assertTrue(gedeckt(paar, T), "Zeilenanfang");
        assertTrue(gedeckt("Hinweis: DefaultEndpointsProtocol=https;AccountName=a;AccountKey=" + T
                + ";EndpointSuffix=core.example", T), "volle Azure-Zeichenfolge");
        assertTrue(gedeckt("Hinweis: Server=a;Pwd=" + P1 + ";Database=b", P1), "Pwd mit Paar dahinter");
        assertTrue(gedeckt("Hinweis " + paar, T), "Text ohne Satzzeichen davor");
        assertTrue(gedeckt("Hinweis: Server=a;AccountKey=" + T + ";Database=b;", T), "Paar dahinter");
    }

    // ------------------------------------------------------------------ AK-25 und AK-26 (Oracle-Form)

    @Test
    void ak25_oracleForm_einFundUeberDasPasswort_benutzerAtUndZielBleiben() {
        String[] texte = {"jdbc:oracle:thin:scott/" + P3 + AT + "dbsrv-ora01:1521/dienst",
            "sqlplus scott/" + P3 + AT + "ORCL", "sqlplus -S scott/" + P3 + AT + "ORCL",
            "CONNECT scott/" + P3 + AT + "ORCL", "jdbc:oracle:oci:scott/" + P3 + AT + "dbsrv-ora01",
            "sqlplus -S -L scott/" + P3 + AT + "ORCL", "conn hr/" + P3 + AT + "ORCL",
            "expdp system/" + P3 + AT + "ORCL directory=dump_dir"};
        for (int i = 0; i < texte.length; i++) {
            passwort("AK-25 Fall " + i, texte[i], P3);
        }
        keinFund("AK-25 ohne Anker", "scott/" + P3 + AT + "ORCL");
        keinFund("AK-25 ohne Benutzer", "jdbc:oracle:thin:" + AT + "dbsrv-ora01.kvbsp.local:1521/ABRPROD");
        String text = "sqlplus scott/" + P3 + AT + "ORCL";
        assertTrue(("sqlplus scott/[[PASSWORT_1]]" + AT + "ORCL").equals(pseudo(text)), "Struktur");
    }

    @Test
    void oracleForm_grenzenDerFormUndDesAnkers() {
        // Umgestellt durch oracle-passwortluecke T-2: alt keinFund("drei Optionen", ...); neu Fund bis acht Optionen,
        // die alte Erwartung (kein Fund) gilt jetzt fuer neun Optionen.
        passwort("drei Optionen", "sqlplus -a -b -c scott/" + P3 + AT + "ORCL", P3);
        passwort("acht Optionen", "sqlplus -a -b -c -d -e -f -g -h scott/" + P3 + AT + "ORCL", P3);
        keinFund("neun Optionen", "sqlplus -a -b -c -d -e -f -g -h -i scott/" + P3 + AT + "ORCL");
        keinFund("ohne Ziel", "sqlplus scott/" + P3 + AT);
        keinFund("Ziel mit Leerraum", "sqlplus scott/" + P3 + AT + " ORCL");
        keinFund("Benutzer mit 31 Zeichen", "sqlplus " + "u".repeat(31) + "/" + P3 + AT + "ORCL");
        passwort("Benutzer mit 30 Zeichen", "sqlplus " + "u".repeat(30) + "/" + P3 + AT + "ORCL", P3);
        keinFund("Maske", "sqlplus scott/xxxxxx" + AT + "ORCL");
        keinFund("Platzhalter", "sqlplus scott/***" + AT + "ORCL");
        keinFund("Anker als Teil eines Worts", "xsqlplus scott/" + P3 + AT + "ORCL");
        keinFund("Benutzer beginnt mit Ziffer", "sqlplus 1scott/" + P3 + AT + "ORCL");
        String zu = "p".repeat(129) + "1";
        keinFund("Passwort ueber 128 Zeichen", "sqlplus scott/" + zu + AT + "ORCL");
    }

    // AK-26 (Oracle-Form mit Punkt im Ziel): als bekannteGrenze_g6_... in PasswortGrenzenTest festgehalten.

    @Test
    void oracleForm_passwortInDoppeltenAnfuehrungszeichen_einFundUeberDenInhalt() {
        passwort("Anfuehrung", "sqlplus scott/\"" + P2 + "\"" + AT + "ORCL", P2);
        passwort("Anfuehrung mit Schraegstrich und At", "sqlplus scott/\"ab/c" + AT + "d1x\"" + AT + "ORCL",
                "ab/c" + AT + "d1x");
        passwort("Anfuehrung mit Leerzeichen", "sqlplus scott/\"Wolke Fuchs 7x\"" + AT + "ORCL", "Wolke Fuchs 7x");
        assertTrue(("sqlplus scott/\"[[PASSWORT_1]]\"" + AT + "ORCL")
                .equals(pseudo("sqlplus scott/\"" + P2 + "\"" + AT + "ORCL")), "Struktur");
        keinFund("leer", "sqlplus scott/\"\"" + AT + "ORCL");
        keinFund("ohne Ziel", "sqlplus scott/\"" + P2 + "\"" + AT);
        keinFund("ohne schliessendes Zeichen", "sqlplus scott/\"" + P2 + AT + "ORCL");
        keinFund("Maske", "sqlplus scott/\"xxxxxx\"" + AT + "ORCL");
    }

    @Test
    void odbc_anfuehrungszeichenImWert_keinePositionVonT7WirdFrei_nurDerRestHinterDemSemikolon() {
        String w = "Ab%sc9xYzQw";
        String[] texte = {"$cs = 'Server=a;Database=b;Pwd=" + w.formatted("''") + ";'",
            "EXEC sp_x 'Server=a;Database=b;Pwd=" + w.formatted("''") + ";'",
            "var cs = \"Server=a;Database=b;Pwd=" + w.formatted("\\\"") + ";\"",
            "Dim cs = \"Server=a;Database=b;Pwd=" + w.formatted("\"\"") + ";\"",
            "Server=a;Database=Kunde's DB;Pwd=" + w.formatted("'") + ";",
            "Server=a;Pwd=" + w.formatted("'") + ";Database=b", "Server=a;Pwd=" + w.formatted("\"") + ";Database=b",
            "Server=a;Pwd=''" + P2 + ";Database=b", "Server=a;Pwd=\"\"" + P2 + ";Database=b",
            "Server=a;Pwd =''@@DB_PWD@@;Database=b", "Server=a;SharedAccessKey=\"\"" + T + ";x=1",
            "Server=a;Pwd=\"" + P1 + "\"Rt5Lm9;Database=b", "Server=a;Pwd=x;Database=b"};
        for (int i = 0; i < texte.length; i++) {
            String text = texte[i];
            BitSet t7 = new BitSet();
            BitSet neu = new BitSet();
            for (Finding f : new PasswortRecognizerStandT7().detect(text)) {
                t7.set(f.start(), f.end());
            }
            for (Finding f : new TokenRecognizerStandT7().detect(text)) {
                t7.set(f.start(), f.end());
            }
            for (Finding f : geheimnisse(text)) {
                neu.set(f.start(), f.end());
            }
            t7.andNot(neu);
            // frei wird hoechstens der Rest ab dem Semikolon hinter dem Wert
            int schluessel = Math.max(text.indexOf("Pwd"), text.indexOf("SharedAccessKey"));
            int wertAnfang = text.indexOf('=', schluessel);
            int semi = text.indexOf(';', wertAnfang);
            // bei einer Anfuehrung vor dem Wert (Fall 11) beginnt der Wert erst hinter ihr, das Semikolon bleibt gleich
            for (int p = t7.nextSetBit(0); p >= 0; p = t7.nextSetBit(p + 1)) {
                assertTrue(p >= semi, "Fall " + i + ": Wertposition frei bei " + p);
            }
            assertTrue(!neu.isEmpty(), "Fall " + i + ": ein Fund");
        }
    }

    /** Scanner mit den acht Bestandserkennern und den T-7-Kopien der beiden Geheimnis-Erkenner. */
    private static TextScanner scannerT7() {
        List<Recognizer> liste = new ArrayList<>(STANDARD.recognizers().subList(0, 8));
        liste.add(new PasswortRecognizerStandT7());
        liste.add(new TokenRecognizerStandT7());
        return new TextScanner(liste);
    }

    private static boolean gedeckt(TextScanner scanner, String text, String wert) {
        int start = text.indexOf(wert);
        BitSet bits = new BitSet();
        for (Finding f : scanner.scan(text)) {
            if (GeheimnisTypen.istGeheimnistyp(f.type())) {
                bits.set(f.start(), f.end());
            }
        }
        return start >= 0 && bits.get(start, start + wert.length()).cardinality() == wert.length();
    }

    @Test
    void odbc_zweitesGeheimnisHinterDemSemikolon_istGeschuetzt() {
        String[] texte = {
            "Server=db01;Database=App;User Id=svc;Password=" + P1 + ";CertificatePassword=" + P2 + ";",
            "Host=db01;Username=svc;Password=" + P1 + ";SslPassword=" + P2 + ";Database=app",
            "Server=db01;Pwd=" + P1 + ";DbPassword=" + P2,
            "Server=db01;Pwd=" + P1 + ";Database=b;Passwort=" + P2,
            "Server=db01;Pwd=" + P1 + ";Database=b;Kennwort=" + P2,
            "Server=db01;Pwd=" + P1 + ";Database=b;--password " + P2,
            "Server=a;Pwd=aaaa;Database=b;Kennwort=" + P2,
            "Server=a;Password=aaaa;SslPassword=" + P2};
        TextScanner t7 = scannerT7();
        for (int i = 0; i < texte.length; i++) {
            assertTrue(gedeckt(STANDARD, texte[i], P2), "Fall " + i + ": zweites Geheimnis ungeschuetzt");
            if (i < 6) {
                assertTrue(gedeckt(STANDARD, texte[i], P1), "Fall " + i + ": erstes Geheimnis ungeschuetzt");
            }
        }
        assertTrue(gedeckt(t7, texte[0], P2), "T-7 schuetzte das zweite Geheimnis in Fall 0");
    }

    @Test
    void bekannteGrenze_zweitesGeheimnisHinterPlatzhalterWert_bleibtLesbar() {
        // Grenze, vom Nutzer angenommen, siehe architektur.md, Abnahme von T-8: Beginnt ein ODBC-Wert mit einem
        // Platzhalter- oder Maskenzeichen, entsteht kein Kandidat und der Rest hinter dem ; wird nicht neu gelesen.
        // Ein zweites Geheimnis in derselben Zeichenfolge bleibt lesbar. Eine spaetere Behebung muss diesen Test
        // bewusst umstellen.
        String[] texte = {"Password=${DB_PW};CertificatePassword=" + P2,
            "Password=%DB_PW%;SslPassword=" + P2 + ";Database=app", "Pwd=[PW];SslPassword=" + P2,
            "Pwd={x};SslPassword=" + P2};
        for (int i = 0; i < texte.length; i++) {
            assertTrue(!gedeckt(STANDARD, texte[i], P2), "Fall " + i + ": das zweite Geheimnis ist heute ungeschuetzt");
        }
        String token = "Server=a;SharedAccessKey=<Platzhalter>;Pwd=;token=" + T;
        assertTrue(!gedeckt(STANDARD, token, T), "Token-Schluessel: das zweite Geheimnis ist heute ungeschuetzt");
    }

    @Test
    void oracleForm_connectUndConnInProsa_keinFund_amZeilenanfangUndHinterPromptEiner() {
        keinFund("Prosa mit Anfuehrung", "Bitte connect mit/\"Admin\"" + AT + "Team abstimmen.");
        keinFund("Prosa mit Leerzeichen im Passwort", "Wir connect Vertrieb/\"Q4 Planung\"" + AT + "Montag");
        keinFund("conn in Prosa", "Hinweis: conn A/\"B\"" + AT + "C");
        keinFund("connect in Prosa ohne Anfuehrung", "Wir connect scott/" + P3 + AT + "ORCL jetzt");
        passwort("Zeilenanfang", "connect scott/" + P3 + AT + "ORCL", P3);
        passwort("nach Leerraum", "   conn scott/" + P3 + AT + "ORCL", P3);
        passwort("hinter SQL>", "SQL> connect scott/" + P3 + AT + "ORCL", P3);
        passwort("hinter RMAN>", "RMAN> connect hr/" + P3 + AT + "ORCL", P3);
        passwort("hinter >", "> conn scott/\"" + P2 + "\"" + AT + "ORCL", P2);
        passwort("hinter Shell-Prompt $", "$ connect scott/" + P3 + AT + "ORCL", P3);
        passwort("hinter Shell-Prompt #", "# conn scott/" + P3 + AT + "ORCL", P3);
        passwort("zweite Zeile", "x\nconnect scott/" + P3 + AT + "ORCL", P3);
        passwort("sqlplus bleibt uneingeschraenkt", "Bitte sqlplus scott/" + P3 + AT + "ORCL starten", P3);
    }

    @Test
    void odbc_wertAusEinemEinzelnenZeichen_istEinFund() {
        passwort("ein Zeichen", "Server=a;Pwd=x;Database=b", "x");
    }
    // ------------------------------------------------------------------ AK-27 (Kommandozeile)

    @Test
    void ak27_kommandozeile_einFundUeberDenWert() {
        passwort("AK-27a", "--password=" + P1, P1);
        passwort("AK-27b", "--password " + P1, P1);
        passwort("AK-27c", "--passwd=" + P1, P1);
        passwort("AK-27 pwd", "--pwd=" + P1, P1);
        passwort("AK-27 pass", "--pass " + P1, P1);
        passwort("AK-27 Anfuehrung", "tool --password \"" + P2 + "\" --verbose", P2);
        passwort("AK-27 einfache Anfuehrung", "tool --password='" + P2 + "'", P2);
        passwort("AK-27 mitten in der Zeile", "tool --user svc_x --password=" + P1 + " --verbose", P1);
        passwort("AK-27 gross", "--PASSWORD=" + P1, P1);
        passwort("AK-27 sechs Zeichen", "--password=" + P6, P6);
        token("AK-27d", "--client-secret=" + T, T);
        token("AK-27e", "--token " + T, T);
        token("AK-27f", "--api-key=" + T, T);
        token("AK-27 secret", "--secret=" + T, T);
        token("AK-27 access-token", "--access-token " + T, T);
        token("AK-27 apikey", "--apikey=" + T, T);
        token("AK-27 curl", "curl --api-key " + T + " https://example.invalid/x", T);
    }

    @Test
    void ak27_kommandozeile_konfidenzUndQuelle() {
        assertEquals(List.of(new Finding(GeheimnisTypen.PASSWORT, P6, 11, 11 + P6.length(), 0.95, VERBINDUNG)),
                geheimnisse("--password=" + P6), "sechs Zeichen sind sicher");
        assertEquals(List.of(new Finding(GeheimnisTypen.PASSWORT, P1, 11, 22, 0.95, VERBINDUNG)),
                geheimnisse("--password=" + P1), "Quelle passwort-verbindung statt passwort-kontext");
    }

    @Test
    void ak27_kommandozeile_keinFund() {
        keinFund("AK-27g", "--password-file /etc/x");
        keinFund("AK-27h", "-p " + P1);
        keinFund("AK-27i", "--password=${PW}");
        keinFund("AK-27j", "--password");
        keinFund("AK-27k", "--password -v");
        keinFund("AK-27 zwei Leerzeichen", "--password  " + P1);
        keinFund("AK-27 Zeilenumbruch", "--password\n" + P1);
        // mit Leerzeichen hinter dem Gleichheitszeichen gilt die Kontextregel (K1) wie bisher
        genau("AK-27 Gleichheit mit Leerzeichen", "--password= " + P1, P1, 0, GeheimnisTypen.PASSWORT, 0.95, KONTEXT);
        keinFund("AK-27 Option ohne Strich", "password " + P1);
        keinFund("AK-27 ein Strich", "-password " + P1);
        keinFund("AK-27 drei Striche", "---password " + P1);
        keinFund("AK-27 Wortteil davor", "x--password " + P1);
        keinFund("AK-27 passwordx", "--passwordx " + P1);
        keinFund("AK-27 token-file", "--token-file " + P1);
        keinFund("AK-27 Maske", "--password=******");
        keinFund("AK-27 Fachbegriff", "--password SHA-256");
        keinFund("AK-27 nur Buchstaben", "--password prompt");
    }

    // ------------------------------------------------------------------ AK-28 (URLs)

    @Test
    void ak28_urlMitZugangsdaten_einUrlFundUndKeinKlartext() {
        String[] texte = {"https://svc_x:" + P1 + AT + "host.example/pfad", "ftp://u:" + P1 + AT + "host.example",
            "jdbc:postgresql://host.example/db?user=u&password=" + P1};
        for (int i = 0; i < texte.length; i++) {
            List<Finding> funde = STANDARD.scan(texte[i]);
            assertTrue(funde.stream().anyMatch(f -> f.type().name().equals("URL")), "AK-28 URL " + i);
            assertTrue(!pseudo(texte[i]).contains(P1), "AK-28 Klartext " + i);
        }
    }

    // ------------------------------------------------------------------ Attributpaare

    @Test
    void attributpaar_keyUndNameMitPasswortOderTokenName_einFundUeberDenWert() {
        passwort("key", "<add key=\"DbPassword\" value=\"" + P2 + "\" />", P2);
        passwort("name", "<property name=\"password\" value=\"" + P2 + "\"/>", P2);
        passwort("einfache Anfuehrung", "<add key='db.passwort' value='" + P2 + "' />", P2);
        passwort("pwd", "<add key=\"pwd\" value=\"" + P2 + "\" />", P2);
        passwort("Wert mit Leerzeichen", "<add key=\"Password\" value=\"Wolke Fuchs 7x!\" />", "Wolke Fuchs 7x!");
        token("Token", "<add key=\"ApiToken\" value=\"" + T + "\" />", T);
        token("Secret", "<add key=\"client_secret\" value=\"" + T + "\" />", T);
        String sechs = "<add key=\"DbPassword\" value=\"" + P6 + "\" />";
        genau("sechs Zeichen: 0,80", sechs, P6, 0, GeheimnisTypen.PASSWORT, 0.80, VERBINDUNG);
        assertTrue(("<add key=\"DbPassword\" value=\"[[PASSWORT_1]]\" />")
                .equals(pseudo("<add key=\"DbPassword\" value=\"" + P2 + "\" />")), "Struktur");
    }

    @Test
    void attributpaar_keinFund() {
        keinFund("leer", "<add key=\"DbPassword\" value=\"\" />");
        keinFund("Variable", "<add key=\"DbPassword\" value=\"${DB_PASS}\" />");
        keinFund("Maske", "<add key=\"DbPassword\" value=\"******\" />");
        keinFund("Name ohne Kontextwort", "<add key=\"PasswordPolicy\" value=\"" + P2 + "\" />");
        keinFund("Name endet auf Url", "<add key=\"ResetPasswordUrl\" value=\"" + P2 + "\" />");
        keinFund("andere Attribute", "<add key=\"DbPassword\" other=\"x\" value=\"" + P2 + "\" />");
        keinFund("value zuerst", "<add value=\"" + P2 + "\" key=\"DbPassword\" />");
        keinFund("nur Buchstaben", "<add key=\"DbPassword\" value=\"geheim\" />");
        keinFund("Zahl", "<add key=\"PasswordMinLength\" value=\"12\" />");
        keinFund("ohne value", "<add key=\"DbPassword\" />");
        keinFund("Wort key ohne Anfuehrung", "key=DbPassword value=" + P2);
    }

    // ------------------------------------------------------------------ Bekannte Fehlalarm-Klasse und Grenzen

    @Test
    void bekannteGrenze_odbcWertMitWortenIstEinFund_auchSiehe() {
        // D-12: Der halbe Wert-Test (nicht leer, keine Maske) gilt, weil die Schreibweise eindeutig ist. Ein Wort wie
        // "siehe Tresor" ist deshalb ein Fund (Fehlalarm, Risiko 2 des Plans); der Nutzer kann abwaehlen.
        List<Finding> funde = geheimnisse("Server=db01;Pwd=siehe Tresor;Database=Demo");
        assertEquals(1, funde.size(), "Zahl");
        assertEquals(VERBINDUNG, funde.get(0).source(), "Quelle");
    }

    @Test
    void oracleMitAnfuehrungszeichenUmDieZeichenfolge_passwortIstFund_maskierteUndGetrennteNicht() {
        // Umgestellt durch oracle-passwortluecke T-2: alt keinFund("Anfuehrung", ...); neu Fund (D-9 a). Die alte
        // Erwartung (kein Fund) gilt jetzt fuer maskiertes, von Leerraum gefolgtes und doppeltes Zeichen (B-4).
        passwort("Anfuehrung", "sqlplus \"scott/" + P3 + AT + "ORCL\"", P3);
        passwort("Anfuehrung ohne Ende", "sqlplus \"scott/" + P3 + AT + "dbx:1521/ABRX", P3);
        passwort("einfaches Zeichen", "sqlplus 'scott/" + P3 + AT + "ORCL'", P3);
        passwort("mit Optionen", "sqlplus -S -L -M \"scott/" + P3 + AT + "ORCL\"", P3);
        passwort("as sysdba", "sqlplus \"scott/" + P3 + AT + "ORCL as sysdba\"", P3);
        keinFund("maskiert", "sqlplus \\\"scott/" + P3 + AT + "ORCL");
        keinFund("Leerraum nach dem Zeichen", "sqlplus \" scott/" + P3 + AT + "ORCL");
        keinFund("zwei Zeichen", "sqlplus \"\"scott/" + P3 + AT + "ORCL");
        keinFund("Passwort endet am Zeichen", "sqlplus \"scott/" + P3 + "\"" + AT + "ORCL");
        keinFund("Ziel nur das Zeichen", "sqlplus \"scott/" + P3 + AT + "\"");
        keinFund("Ziel mit Leerraum", "sqlplus \"scott/" + P3 + AT + " ORCL");
    }

    @Test
    void gemischt_mehrereFormenInEinemText_jedeEinzeln() {
        String text = "tool --password=" + P1 + " --token " + T + "\nServer=a;Pwd=" + P2 + ";x=1\nsqlplus u/" + P3
                + AT + "ORCL";
        List<Finding> funde = geheimnisse(text);
        assertEquals(4, funde.size(), "vier Funde");
        BitSet frei = new BitSet();
        for (Finding f : funde) {
            assertTrue(!frei.get(f.start()) && !frei.get(f.end() - 1), "ueberlappt");
            frei.set(f.start(), f.end());
        }
        assertTrue(!pseudo(text).contains(P1) && !pseudo(text).contains(P2) && !pseudo(text).contains(P3)
                && !pseudo(text).contains(T), "kein Klartext");
    }
}
