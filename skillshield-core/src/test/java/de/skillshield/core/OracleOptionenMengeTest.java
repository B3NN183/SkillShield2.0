package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.OracleStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.geheimnis.PasswortRecognizer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Die feste Menge "Optionen mit Geheimnis oder Ziel" (oracle-passwortluecke, Durchlauf 2; Maengel S-1 und S-2 der
 * Sicherheitspruefung; siehe architektur.md, "Nachtrag zu T-2", Nr. 5 bis 9; die Grenze B-8 steht in Nr. 7): Sie
 * enthaelt alle sechs Anker, null bis neun Optionen, sieben Optionsarten ({@code --pwd=}, {@code --pass=},
 * {@code --password=}, {@code --passwd=}, JDBC-URL mit und ohne Passwort, eine harmlose Option) an
 * der ersten und an der letzten Stelle der Optionskette, ohne und mit {@code "} oder {@code '} vor dem Benutzer. Der
 * Vergleich alt gegen neu ({@link OracleDifferenzTest#vergleiche}) hat dieselben Regeln wie dort: kein Fund von
 * {@link OracleStand#ALT} verschwindet oder aendert sich, kein Zeichen wird frei, Zusatzfunde sind erlaubt in
 * betroffenen Zeilen oder in einer Option (dritte Art). Die benannten Tests belegen die Faelle der
 * Sicherheitspruefung einzeln; die Gegenprobe zeigt, dass der Vergleich mit dem Stand von Durchlauf 1 (Optionen
 * werden uebersprungen) anschlaegt. Alle Werte sind erfunden; Meldungen nennen nie einen Text.
 */
class OracleOptionenMengeTest {

    private static final String AT = SynthetischeServer.AT;
    private static final String P = SynthetischeGeheimnisse.P_ORACLE;
    private static final String W = SynthetischeGeheimnisse.P1;
    private static final String ZIEL = "dbx:1521/ABRX";
    private static final List<String> ANKER = List.of("sqlplus", "sqlldr", "expdp", "impdp", "connect", "conn");
    private static final List<String> HARMLOS = List.of("-a", "-b", "-c", "-d", "-e", "-f", "-g", "-h", "-i");
    private static final List<String> ARTEN = List.of("--pwd=" + W, "--pass=" + W, "--password=" + W,
            "--passwd=" + W, "-url=jdbc:oracle:thin:scott/" + W + AT + "dbx2:1521/XY",
            "-url=jdbc:oracle:thin:" + AT + "dbx2:1521/XY", "-x");

    /** Zahl der Texte der Menge (Stand Durchlauf 2). */
    static final int TEXTE = 2160;

    static List<String> menge() {
        List<String> liste = new ArrayList<>();
        for (String anker : ANKER) {
            for (String q : List.of("", "\"", "'")) {
                liste.add(anker + " " + q + "scott/" + P + AT + ZIEL);
            }
            for (int k = 1; k <= 9; k++) {
                for (String art : ARTEN) {
                    for (int stelle = 1; stelle <= (k == 1 ? 1 : 2); stelle++) {
                        int pos = stelle == 1 ? 1 : k;
                        StringBuilder sb = new StringBuilder(anker);
                        for (int i = 1; i <= k; i++) {
                            sb.append(' ').append(i == pos ? art : HARMLOS.get(i - 1));
                        }
                        String kopf = sb.toString();
                        for (String q : List.of("", "\"", "'")) {
                            liste.add(kopf + " " + q + "scott/" + P + AT + ZIEL);
                        }
                    }
                }
            }
        }
        return liste;
    }

    private static List<Finding> alt(String text) {
        return OracleStand.ALT.scan(text);
    }

    private static List<Finding> neu(String text) {
        return TextScanner.standard().scan(text);
    }

    private static boolean gedeckt(List<Finding> funde, String text, String wert) {
        int von = text.indexOf(wert);
        assertTrue(von >= 0, "Wert nicht im Text");
        for (int i = von; i < von + wert.length(); i++) {
            boolean frei = true;
            for (Finding f : funde) {
                if (f.start() <= i && i < f.end()) {
                    frei = false;
                }
            }
            if (frei) {
                return false;
            }
        }
        return true;
    }

    private static boolean hatQuelle(List<Finding> funde, String quelle) {
        return funde.stream().anyMatch(f -> f.source().equals(quelle));
    }

    // ------------------------------------------------------------------ Die Menge

    @Test
    void menge_hatFesteZahl_undJedeZeileEinzigartig() {
        List<String> m = menge();
        assertEquals(TEXTE, m.size());
        assertEquals(TEXTE, m.stream().distinct().count());
    }

    private static OracleDifferenzTest.Messung vergleiche(Function<String, List<Finding>> alt,
            Function<String, List<Finding>> neu) {
        return OracleDifferenzTest.vergleiche("oracle-optionen", menge(), alt, neu);
    }

    @Test
    void altGegenNeu_ohneProfil_keinVerstoss_zahlenFest() {
        OracleDifferenzTest.Messung m = vergleiche(OracleStand.ALT::scan, TextScanner.standard()::scan);
        assertEquals(List.of(), m.verstoesse().subList(0, Math.min(20, m.verstoesse().size())), "Verstoesse");
        assertEquals(ZUSAETZLICH, m.zusaetzlich(), "Zusatzfunde");
        assertEquals(OPTIONSFUNDE, m.optionsfunde(), "davon Optionsfunde (dritte Art)");
        assertEquals(0, m.aufwertungen(), "Aufwertungen");
    }

    @Test
    void altGegenNeu_mitProfilB_keinVerstoss() {
        Recognizer profil = ProfilLeser.lesen(ProfilPruefstand.bytes(OracleDifferenzTest.PROFIL_B), "ab".repeat(32))
                .erkenner();
        OracleDifferenzTest.Messung m = vergleiche(OracleStand.altMitProfil(profil),
                new ProfilScanner(TextScanner.standard(), profil)::scan);
        assertEquals(List.of(), m.verstoesse().subList(0, Math.min(20, m.verstoesse().size())), "Verstoesse");
    }

    /** Zusatzfunde der Menge (alle Arten) und davon die dritte Art; gemessen in Durchlauf 2. */
    static final int ZUSAETZLICH = 5400;
    static final int OPTIONSFUNDE = 72;

    // ------------------------------------------------------------------ Gegenproben

    /** Der Stand von Durchlauf 1: Funde in einer Option werden nicht mehr geliefert (Optionen uebersprungen). */
    private static List<Finding> ohneOptionsfunde(String text) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : neu(text)) {
            if (!OracleDifferenzTest.inOption(text, f.start())) {
                liste.add(f);
            }
        }
        return liste;
    }

    @Test
    void gegenprobe_scannerDerDieOptionenUeberspringt_schlaegtAn() {
        OracleDifferenzTest.Messung m = vergleiche(OracleStand.ALT::scan, OracleOptionenMengeTest::ohneOptionsfunde);
        assertFalse(m.verstoesse().isEmpty(), "der Vergleich muss den Verlust in den Optionen melden");
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("fehlt oder ist veraendert")));
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        OracleDifferenzTest.Messung m = vergleiche(OracleStand.ALT::scan, OracleOptionenMengeTest::ohneOptionsfunde);
        for (String s : m.verstoesse()) {
            assertFalse(s.contains(W) || s.contains(P) || s.contains("scott"), "Inhalt in der Meldung");
        }
    }

    // ------------------------------------------------------------------ Ueberlappung mit einem ALT-Fund (S-5)

    /**
     * Bekannte Auswirkung (Nachtrag zu T-2, Nr. 5 bis 10; Abweichung vom Wortlaut AK-16 und AK-17): Ueberlappt das
     * neue Oracle-Passwort einen ALT-Fund, legt die Vereinigung beide zu einem groesseren Fund zusammen (Erweiterung
     * statt Feldgleichheit, nie weniger Schutz). Erwartung je Fall: Abdeckung neu enthaelt die von alt, kein Zeichen
     * des Geheimnisses ist frei, die Funde sind sortiert und ueberlappungsfrei, die Rueckuebersetzung ist
     * byte-gleich.
     */
    private static void pruefeErweiterung(String id, String text, String geheimnis) {
        List<Finding> a = alt(text);
        List<Finding> n = neu(text);
        boolean[] abdeckungNeu = new boolean[text.length()];
        for (Finding f : n) {
            for (int i = f.start(); i < f.end(); i++) {
                abdeckungNeu[i] = true;
            }
        }
        for (Finding f : a) {
            for (int i = f.start(); i < f.end(); i++) {
                assertTrue(abdeckungNeu[i], id + ": Zeichen von alt nicht mehr geschuetzt");
            }
        }
        int von = text.indexOf(geheimnis);
        assertTrue(von >= 0, id + ": Geheimnis nicht im Text");
        for (int i = von; i < von + geheimnis.length(); i++) {
            assertTrue(abdeckungNeu[i], id + ": Zeichen des Geheimnisses frei");
        }
        for (int i = 1; i < n.size(); i++) {
            assertTrue(n.get(i - 1).end() <= n.get(i).start(), id + ": Funde ueberlappen oder sind nicht sortiert");
        }
        de.skillshield.core.pseudonymize.PseudonymizationResult p =
                new de.skillshield.core.pseudonymize.Pseudonymizer().pseudonymize(text, n);
        assertFalse(p.text().contains(geheimnis), id + ": Klartext in der Ausgabe");
        assertEquals(text, new de.skillshield.core.reidentify.Reidentifier().restore(p.text(), p.mapping()).text(),
                id + ": Rueckuebersetzung");
    }

    /** Was bei der Ueberlappung mit einem ALT-Fund entsteht: ein zusammengelegter Fund und/oder ein Typwechsel. */
    private static void pruefeAusgang(String id, String text, boolean zusammengelegt, boolean typwechsel) {
        List<Finding> a = alt(text);
        List<Finding> n = neu(text);
        assertEquals(zusammengelegt, hatQuelle(n, "zusammengelegt"), id + ": Fund mit Quelle zusammengelegt");
        boolean gewechselt = false;
        for (Finding x : a) {
            for (Finding y : n) {
                if (y.start() <= x.start() && x.end() <= y.end() && !y.type().equals(x.type())) {
                    gewechselt = true;
                }
            }
        }
        assertEquals(typwechsel, gewechselt, id + ": Typwechsel eines ALT-Funds");
        if (!zusammengelegt && !typwechsel) {
            assertTrue(n.containsAll(a), id + ": getrennte Funde, jeder ALT-Fund feldgleich");
        }
    }

    /**
     * Sechs feste Faelle der bekannten Auswirkung (S-5) und zwei, die den Typwechsel treffen. Je Fall steht fest, was
     * entsteht: Drei der sechs ersten ergeben einen zusammengelegten Fund (Quelle {@code zusammengelegt}), drei
     * bleiben getrennte Funde; ein Typwechsel TOKEN zu PASSWORT kommt in ihnen nicht vor. Die beiden letzten Faelle
     * (Passwort in Anfuehrung mit einem {@code --token=} darin; {@code conn}-Zeile mit {@code --token=} als Passwort)
     * wechseln den Typ eines ALT-Funds zu PASSWORT, einmal ohne und einmal mit zusammengelegtem Fund. Je Fall gilt:
     * Abdeckung neu enthaelt die von alt, kein Zeichen des Geheimnisses ist frei, die Funde sind sortiert und
     * ueberlappungsfrei, die Rueckuebersetzung ist byte-gleich.
     */
    @Test
    void s5_ueberlappungMitAltFund_neuDecktMindestensSoVielWieAlt_keinZeichenFrei_roundtripByteGleich() {
        String ziel = AT + "dbx:1521/ABRX";
        record Fall(String id, String text, String geheimnis, boolean zusammengelegt, boolean typwechsel) { }
        List<Fall> faelle = List.of(
                new Fall("pwd mit Passwort in Anfuehrung (zusammengelegt)",
                        "sqlplus -a -b -c --pwd U1/\"in q\"" + ziel, "in q", true, false),
                new Fall("password mit Passwort in Anfuehrung (zusammengelegt)",
                        "sqlplus -a -b -c --password U1/\"in q\"" + ziel, "in q", true, false),
                new Fall("Passwort mit Anfuehrung, Semikolon und ODBC-Schluessel (getrennt)",
                        "sqlplus -a -b -c scott/x\"Pwd=abc;a=b" + ziel, "x\"Pwd=abc;a=b", false, false),
                new Fall("Passwort sieht wie --token aus (zusammengelegt, TOKEN bleibt TOKEN)",
                        "sqlplus -a -b -c scott/--token=Abcdefgh12345" + ziel, "--token=Abcdefgh12345", true, false),
                new Fall("Passwort sieht wie --password aus (getrennt)",
                        "sqlplus -a -b -c scott/--password=Abcdefgh12345" + ziel, "--password=Abcdefgh12345",
                        false, false),
                new Fall("mit Anfuehrung vor dem Benutzer (getrennt)",
                        "sqlplus -a 'scott/x\"Pwd=abc;a=b" + ziel, "x\"Pwd=abc;a=b", false, false),
                new Fall("Typwechsel TOKEN zu PASSWORT, ein Fund ersetzt den alten (nicht zusammengelegt)",
                        "sqlplus -a -b -c scott/\"in --token=Abcdefgh12345 q\"" + ziel,
                        "in --token=Abcdefgh12345 q", false, true),
                new Fall("Typwechsel TOKEN zu PASSWORT und zusammengelegt (conn mit --token als Passwort)",
                        "conn -c=0 --token=Abcdefgh12345 --pwd --client-secret=Qwertzuiop987 "
                                + "sys/--token=Zyxwvuts4321" + AT + "ORCL\" as sysdba",
                        "--token=Zyxwvuts4321", true, true));
        assertEquals(3, faelle.subList(0, 6).stream().filter(Fall::zusammengelegt).count(), "drei von sechs");
        for (Fall f : faelle) {
            pruefeErweiterung(f.id(), f.text(), f.geheimnis());
            pruefeAusgang(f.id(), f.text(), f.zusammengelegt(), f.typwechsel());
        }
    }

    // ------------------------------------------------------------------ Die Faelle der Sicherheitspruefung

    private static void geschuetztWieAlt(String id, String text, String wert) {
        List<Finding> n = neu(text);
        assertTrue(gedeckt(n, text, wert), id + ": Wert nicht gedeckt");
        for (Finding f : alt(text)) {
            assertTrue(n.contains(f), id + ": ALT-Fund fehlt oder ist veraendert");
        }
    }

    @Test
    void s1_expdp_dreiOptionen_pwdInDerOption_bleibtGeschuetzt() {
        String text = "expdp -a -b -c --pwd=" + W + " scott/" + P + AT + ZIEL;
        assertTrue(gedeckt(alt(text), text, W), "Voraussetzung: ALT schuetzt es");
        geschuetztWieAlt("expdp --pwd", text, W);
        assertTrue(gedeckt(neu(text), text, P), "Passwort der Verbindung");
    }

    @Test
    void s1_sqlplus_dreiOptionen_passInDerOption_bleibtGeschuetzt() {
        String text = "sqlplus -a -b -c --pass=" + W + " scott/" + P + AT + ZIEL;
        assertTrue(gedeckt(alt(text), text, W), "Voraussetzung: ALT schuetzt es");
        geschuetztWieAlt("sqlplus --pass", text, W);
    }

    @Test
    void s1_sqlplus_dreiOptionen_pwdMitTnsAlias_bleibtGeschuetzt() {
        String text = "sqlplus -a -b -c --pwd=" + W + " scott/" + P + AT + "ORCL";
        assertTrue(gedeckt(alt(text), text, W), "Voraussetzung: ALT schuetzt es");
        geschuetztWieAlt("sqlplus --pwd ORCL", text, W);
        assertTrue(gedeckt(neu(text), text, P), "Passwort der Verbindung");
    }

    @Test
    void s1_sqlplus_dreiOptionen_urlOptionMitPasswort_bleibtGeschuetzt() {
        String text = "sqlplus -a -b -c -url=jdbc:oracle:thin:scott/" + W + AT + "dbx2:1521/XY scott/" + P + AT + ZIEL;
        assertTrue(gedeckt(alt(text), text, W), "Voraussetzung: ALT schuetzt es");
        geschuetztWieAlt("sqlplus -url", text, W);
        assertTrue(gedeckt(neu(text), text, P), "Passwort der Verbindung");
    }

    @Test
    void s1_passwordUndPasswd_dreiOptionen_quelleBleibtPasswortVerbindung_feldgleichMitAlt() {
        for (String opt : List.of("--password=", "--passwd=")) {
            String text = "sqlplus -a -b -c " + opt + W + " scott/" + P + AT + ZIEL;
            List<Finding> a = alt(text);
            assertTrue(hatQuelle(a, "passwort-verbindung"), opt + ": Voraussetzung");
            geschuetztWieAlt(opt, text, W);
            for (Finding f : neu(text)) {
                if (f.start() <= text.indexOf(W) && text.indexOf(W) < f.end()) {
                    assertEquals("passwort-verbindung", f.source(), opt + ": Quelle");
                }
            }
        }
    }

    @Test
    void s1_nullBisZweiOptionenMitAnfuehrung_geheimnisInDerOption_bleibtGeschuetzt() {
        // mit Anfuehrung las der alte Stand den Oracle-Aufruf gar nicht, die Optionen liefen durch die Kommandozeile
        for (String text : List.of("sqlplus -a --pwd=" + W + " \"scott/" + P + AT + ZIEL,
                "sqlplus -a --password=" + W + " 'scott/" + P + AT + ZIEL,
                "sqlplus --pass=" + W + " \"scott/" + P + AT + ZIEL)) {
            geschuetztWieAlt("Anfuehrung", text, W);
            assertTrue(gedeckt(neu(text), text, P), "Passwort der Verbindung");
        }
    }

    @Test
    void s2_hostUndDienstInEinerUrlOption_bleibenErhalten_inBeidenRegeln() {
        for (String url : List.of("-url=jdbc:oracle:thin:" + AT + "dbx2:1521/XY",
                "-url=jdbc:oracle:thin:scott/" + W + AT + "dbx2:1521/XY")) {
            String text = "sqlplus -a -b -c " + url + " scott/" + P + AT + ZIEL;
            List<Finding> n = neu(text);
            assertTrue(gedeckt(n, text, "dbx2"), "Host dbx2");
            assertTrue(gedeckt(n, text, "XY"), "Dienst XY");
            List<Finding> server = new ServerRecognizer().detect(text);
            assertTrue(gedeckt(server, text, "dbx2") && gedeckt(server, text, "XY"), "ServerRecognizer");
            for (Finding f : alt(text)) {
                assertTrue(n.contains(f), "ALT-Fund fehlt oder ist veraendert");
            }
            assertEquals(server.stream().sorted((x, y) -> Integer.compare(x.start(), y.start())).toList(), server,
                    "sortiert");
            if (url.contains("scott/")) {
                assertEquals(1, new PasswortRecognizer().detect(text).stream()
                        .filter(f -> f.originalValue().equals(W)).count(), "Passwort der URL einmal");
            }
        }
    }

    @Test
    void s2_nullBisZweiOptionen_hostUndDienstInDerUrlOption_dritteArt() {
        String text = "sqlplus -a -url=jdbc:oracle:thin:" + AT + "dbx2:1521/XY scott/" + P + AT + ZIEL;
        assertFalse(gedeckt(alt(text), text, "dbx2"), "Voraussetzung: ALT verlor es (Altbestand)");
        assertTrue(gedeckt(neu(text), text, "dbx2") && gedeckt(neu(text), text, "XY"), "neu gefunden");
    }
}
