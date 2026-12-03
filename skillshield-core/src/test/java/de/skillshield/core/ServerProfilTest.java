package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.ServerTypen;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Zusammenspiel der FQDN-Regel mit dem Profil (Plan server-hosts-erkennung, T-4; Anforderung AK-30, AK-31 und AK-33
 * FQDN-Teil, AK-34, G-3 mit Profil, G-5; D-11 bis D-13). Profil B ist das Beispielprofil der Pruefstaende
 * ({@code profil-b.txt}: {@code [HOST]} mit den Praefixen {@code srv-} und {@code dbsrv-}). Der Oracle-Teil von AK-31,
 * AK-32 und AK-33 folgt in T-5. Alle Namen sind erfunden; Meldungen nennen nie einen Text.
 */
class ServerProfilTest {

    private static final String FQDN = SynthetischeServer.FQDN;
    private static final String KURZ = SynthetischeServer.KURZNAME;
    private static final String PROFIL_KOPF = "profil-version = 1\nprofil-name = Beispiel-KV\n";

    private static List<Finding> mitProfilB(String text) {
        return ProfilPruefstand.ECHT.apply(ProfilPruefstand.profilB()).apply(text);
    }

    private static List<Finding> ohneProfil(String text) {
        return TextScanner.standard().scan(text);
    }

    private static ProfilZustand profil(String... zeilen) {
        return ProfilLeser.lesen((PROFIL_KOPF + String.join("\n", zeilen) + "\n").getBytes(StandardCharsets.UTF_8),
                "ab".repeat(32));
    }

    private static List<Finding> mitProfil(ProfilZustand zustand, String text) {
        return new ProfilScanner(TextScanner.standard(), zustand.erkenner()).scan(text);
    }

    private static List<String> quellen(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(f.type().name() + ":" + f.originalValue().length() + ":" + f.source());
        }
        return liste;
    }

    // ------------------------------------------------------------------ AK-30: Profil-Hostnamen gehen ueber das Profil

    @Test
    void ak30_ohneProfilKeinFund_mitProfilBJeEinHostFundMitDerQuelleProfilPraefix() {
        String text = "Der Dienst l" + (char) 0xE4 + "uft auf SRV-APP07 und dbsrv-ora01.";
        assertEquals(List.of(), ServerPruefstand.serverFunde(ohneProfil(text)));
        assertEquals(List.of(), ohneProfil(text), "ohne Profil gar kein Fund");
        List<Finding> funde = mitProfilB(text);
        assertEquals(2, funde.size());
        for (Finding f : funde) {
            assertEquals(new FindingType("HOST"), f.type());
            assertEquals("profil-praefix", f.source());
        }
        assertTrue("SRV-APP07".equals(funde.get(0).originalValue()), "erster Fund");
        assertTrue("dbsrv-ora01".equals(funde.get(1).originalValue()), "zweiter Fund");
    }

    @Test
    void ak30_profilBLaedtUnveraendert_hostUndDbdienstSindGueltigeAbschnitte() {
        ProfilZustand b = ProfilLeser.lesen(ProfilPruefstand.profilB(), "ab".repeat(32));
        assertEquals(ProfilZustand.Art.GELADEN, b.art());
        assertEquals("Beispiel-KV", b.name());
        assertEquals("ab".repeat(32), b.pruefsumme());
        ProfilZustand beide = profil("[HOST]", "praefix = srv-", "[DBDIENST]", "praefix = db_", "stufe = sicher");
        assertEquals(ProfilZustand.Art.GELADEN, beide.art(), "[HOST] und [DBDIENST] sind kein gesperrter Typname");
        assertEquals(List.of(), beide.fehler());
    }

    // ------------------------------------------------------------------ AK-31 (FQDN-Teil), AK-33 (FQDN-Teil)

    @Test
    void ak31_gleicheZeichenfolgeAusFqdnUndProfil_gleicherPlatzhalter() {
        String name = "app01.kvbsp.local";
        String text = name + " und " + name;
        Finding fqdn = new Finding(ServerTypen.HOST, name, 0, name.length(), 0.90, "fqdn");
        int zweite = text.lastIndexOf(name);
        Finding profil = new Finding(ServerTypen.HOST, name, zweite, zweite + name.length(), 0.80, "profil-wort");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, List.of(fqdn, profil));
        assertTrue("[[HOST_1]] und [[HOST_1]]".equals(p.text()), "Typ und Wert, nicht die Herkunft");
    }

    @Test
    void ak31_profilBMitFqdnImFreienSatz_derFqdnIstEinFund_derKurznameEntfaellt() {
        String text = "Der Dienst l" + (char) 0xE4 + "uft auf srv-app07.kvbsp.local und SRV-APP07.";
        List<Finding> funde = mitProfilB(text);
        assertEquals(List.of("HOST:" + "srv-app07.kvbsp.local".length() + ":fqdn", "HOST:9:profil-praefix"),
                quellen(funde));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(("Der Dienst l" + (char) 0xE4 + "uft auf [[HOST_1]] und [[HOST_2]].").equals(p.text()),
                "FQDN und Kurzname haben verschiedene Platzhalter");
    }

    @Test
    void ak33_mitUndOhneProfilB_derFqdnImSatzIstDerselbeFund() {
        String text = "Dienst l" + (char) 0xE4 + "uft auf " + FQDN + " seit gestern.";
        List<Finding> ohne = ohneProfil(text);
        assertEquals(1, ohne.size());
        assertEquals(ohne, mitProfilB(text), "Typ, Bereich, Konfidenz, Quelle gleich");
        assertEquals("fqdn", mitProfilB(text).get(0).source());
    }

    @Test
    void ak33_einAusserEintragImAbschnittHostAendertKeinenFundDesFeatures() {
        ProfilZustand mitAusser = profil("[HOST]", "stufe = sicher", "praefix = dbsrv-", "ausser = " + KURZ);
        assertEquals(ProfilZustand.Art.GELADEN, mitAusser.art());
        String text = "Dienst l" + (char) 0xE4 + "uft auf " + FQDN + " seit gestern.";
        assertEquals(ohneProfil(text), mitProfil(mitAusser, text), "Fund des Features unveraendert");
        // das Profil ohne ausser: der Profil-Fund wird vom FQDN verdraengt, der Fund des Features bleibt gleich
        ProfilZustand ohneAusser = profil("[HOST]", "stufe = sicher", "praefix = dbsrv-");
        assertEquals(ohneProfil(text), mitProfil(ohneAusser, text), "Fund des Features unveraendert, ohne ausser");
    }

    // ------------------------------------------------------------------ AK-34: ohne Profil fortgefahren

    @Test
    void ak34_ohneProfilUndMitLeeremProfil_gleicheFundlistenWieStandard_einschliesslichFqdn() {
        String text = "Dienst l" + (char) 0xE4 + "uft auf " + FQDN + " und app01.kvbsp.intern.";
        List<Finding> standard = ohneProfil(text);
        assertEquals(2, ServerPruefstand.serverFunde(standard).size());
        // ohne Datei und ohne Profil fortgefahren gibt es keinen Profil-Erkenner: der Scan ist der Standard-Scan
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, ProfilZustand.keinProfil().art());
        assertEquals(standard, TextScanner.standard().scan(text), "ohne Profil");
        assertEquals(standard, new ProfilScanner(TextScanner.standard(), t -> List.of()).scan(text), "leeres Profil");
        // ausser den Funden dieses Features ist die Liste die von vor dem Feature
        assertEquals(TextScannerStandServer.ALT.scan(text), ServerStand.ohneServerFunde(standard));
    }

    // ------------------------------------------------------------------ G-3 mit Profil, G-5

    /**
     * G-3 (Profil-Teil): Ein Hostname mit Profil-Praefix und einem Suffix ausserhalb der Liste wird nur bis zum Punkt
     * ersetzt; der Rest bleibt sichtbar.
     */
    @Test
    void bekannteGrenze_g3_praefixNameMitFremdemSuffix_wirdNurBisZumPunktErsetzt() {
        String text = "Der Dienst l" + (char) 0xE4 + "uft auf srv-app07.kvbsp.de heute.";
        assertEquals(List.of(), ohneProfil(text));
        List<Finding> funde = mitProfilB(text);
        assertEquals(1, funde.size());
        assertTrue("srv-app07".equals(funde.get(0).originalValue()), "nur bis zum Punkt");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(("Der Dienst l" + (char) 0xE4 + "uft auf [[HOST_1]].kvbsp.de heute.").equals(p.text()),
                "Rest bleibt");
    }

    /**
     * G-5: Der FQDN und sein Kurzname sind verschiedene Zeichenfolgen und haben verschiedene Platzhalter. Mit
     * Profil B steht der Kurzname ausserhalb des FQDN als Profil-Fund da; der Kurzname im FQDN geht im FQDN-Fund
     * auf (Vorrang vor dem Profil).
     */
    @Test
    void bekannteGrenze_g5_kurznameUndFqdnHabenVerschiedenePlatzhalter() {
        String text = "Der Rechner " + FQDN + " heisst kurz " + KURZ + ".";
        List<Finding> funde = mitProfilB(text);
        assertEquals(List.of("HOST:" + FQDN.length() + ":fqdn", "HOST:" + KURZ.length() + ":profil-praefix"),
                quellen(funde));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue("Der Rechner [[HOST_1]] heisst kurz [[HOST_2]].".equals(p.text()), "verschiedene Platzhalter");
        // ohne Profil bleibt der Kurzname stehen
        PseudonymizationResult ohne = new Pseudonymizer().pseudonymize(text, ohneProfil(text));
        assertTrue(("Der Rechner [[HOST_1]] heisst kurz " + KURZ + ".").equals(ohne.text()), "ohne Profil");
    }

    // ------------------------------------------------------------------ T-5: Oracle-Ziel (AK-31, AK-32, AK-33)

    private static final String THIN = "jdbc:oracle:thin:" + SynthetischeServer.AT;
    private static final String DIENST = SynthetischeServer.DIENST;

    @Test
    void ak31_gleicheZeichenfolgeImFreienSatzUndImOracleZiel_gleicherPlatzhalter() {
        String name = "srv-app07.kvbsp.local";
        String text = "Auf " + name + " laeuft " + THIN + name + ":1521/" + DIENST + ".";
        List<Finding> funde = mitProfilB(text);
        assertEquals(List.of("HOST:" + name.length() + ":fqdn", "HOST:" + name.length() + ":jdbc-host",
                "DBDIENST:" + DIENST.length() + ":jdbc-dienst"), quellen(funde));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(("Auf [[HOST_1]] laeuft jdbc:oracle:thin:@[[HOST_1]]:1521/[[DBDIENST_2]].").equals(p.text()),
                "gleicher Wert und Typ, gleicher Platzhalter, gleich welcher Quelle");
    }

    @Test
    void ak32_vorrangVorProfil_oracleZielMitProfilB_genauDieFundeAusAk11_keinProfilFundMitRest() {
        String text = THIN + FQDN + ":1521/" + DIENST;
        List<Finding> funde = mitProfilB(text);
        assertEquals(List.of("HOST:" + FQDN.length() + ":jdbc-host", "DBDIENST:" + DIENST.length() + ":jdbc-dienst"),
                quellen(funde));
        assertEquals(ohneProfil(text), funde, "dieselben Funde wie ohne Profil");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue("jdbc:oracle:thin:@[[HOST_1]]:1521/[[DBDIENST_2]]".equals(p.text()), "kein Rest .kvbsp.local");
    }

    @Test
    void ak32_profilFundOhneUeberlappungBleibtUnveraendert_dbservKurznameImOracleZielOhneSuffixIstEinOracleFund() {
        // ohne Suffix steht der Kurzname ganz im Fund jdbc-host (gleicher Bereich): der Profil-Fund entfaellt
        String text = THIN + KURZ + ":1521/" + DIENST + " und " + KURZ + ".";
        List<Finding> funde = mitProfilB(text);
        assertEquals(List.of("HOST:" + KURZ.length() + ":jdbc-host", "DBDIENST:" + DIENST.length() + ":jdbc-dienst",
                "HOST:" + KURZ.length() + ":profil-praefix"), quellen(funde));
    }

    @Test
    void ak33_mitUndOhneProfilB_derOracleFundIstDerselbe_einAusserEintragAendertNichts() {
        String text = "Verbindung: " + THIN + FQDN + ":1521/" + DIENST + ", Schema X.";
        assertEquals(ohneProfil(text), mitProfilB(text), "Typ, Bereich, Konfidenz, Quelle gleich");
        ProfilZustand mitAusser = profil("[HOST]", "stufe = sicher", "praefix = dbsrv-", "ausser = " + KURZ);
        assertEquals(ohneProfil(text), mitProfil(mitAusser, text), "ausser aendert keinen Fund des Features");
        ProfilZustand dienstProfil = profil("[DBDIENST]", "stufe = sicher", "wort = " + DIENST);
        assertEquals(ohneProfil(text), mitProfil(dienstProfil, text), "ein Profil-Wort ueber den Dienst: Vorrang");
    }

    @Test
    void vorrangVorProfil_profilFundGanzImFqdn_entfaelltOhneRestImKlartext() {
        List<Finding> funde = mitProfilB("Auf " + FQDN + " laeuft der Dienst.");
        assertEquals(1, funde.size());
        assertEquals("fqdn", funde.get(0).source());
        assertTrue(FQDN.equals(funde.get(0).originalValue()), "ganzer FQDN, kein Profil-Fund mit stehendem Rest");
    }
}
