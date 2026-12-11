package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.OraclePositivKorpus.Fall;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.OracleStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Grenzen B-1 bis B-7 der Oracle-Form und Pseudonymisierung der Funde (Feature oracle-passwortluecke, Plan T-2;
 * Anforderung AK-1 bis AK-11, AK-21 bis AK-23): je ein Test {@code bekannteGrenze_b1...} bis {@code ..._b7...}, dazu
 * die Randfaelle, die Pseudonymisierung mit und ohne abgewaehlten Fund und die Rueckuebersetzung ueber den ganzen
 * Positivkorpus. Alle Werte sind erfunden; Meldungen nennen nur Fall-Kennungen, Typen und Bereiche, nie einen Text.
 */
class OraclePasswortGrenzenTest {

    private static final TextScanner SCANNER = TextScanner.standard();
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();
    private static final String AT = SynthetischeServer.AT;
    private static final String P = SynthetischeGeheimnisse.P_ORACLE;
    private static final String ZIEL = "dbx:1521/ABRX";
    private static final String ZIEL_PUNKT = "dbsrv-ora01.kvbsp.local:1521/ABRPROD";

    private static List<Finding> funde(String text, String typ) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : SCANNER.scan(text)) {
            if (f.type().name().equals(typ)) {
                liste.add(f);
            }
        }
        return liste;
    }

    private static boolean gedeckt(String text, String wert) {
        int von = text.indexOf(wert);
        assertTrue(von >= 0, "Wert nicht im Text");
        boolean[] frei = new boolean[wert.length()];
        for (Finding f : SCANNER.scan(text)) {
            for (int i = Math.max(f.start(), von); i < Math.min(f.end(), von + wert.length()); i++) {
                frei[i - von] = true;
            }
        }
        for (boolean b : frei) {
            if (!b) {
                return false;
            }
        }
        return true;
    }

    private static final String W = SynthetischeGeheimnisse.P1;

    private static void keinPasswortFund(String id, String text) {
        assertEquals(0, funde(text, "PASSWORT").size(), id + ": PASSWORT-Fund");
        assertEquals(0, funde(text, "HOST").size(), id + ": HOST-Fund");
        assertEquals(0, funde(text, "DBDIENST").size(), id + ": DBDIENST-Fund");
    }

    private static void passwortFund(String id, String text) {
        List<Finding> p = funde(text, "PASSWORT");
        assertEquals(1, p.size(), id + ": Zahl der PASSWORT-Funde");
        assertEquals(text.indexOf(P), p.get(0).start(), id + ": Beginn");
        assertEquals(text.indexOf(P) + P.length(), p.get(0).end(), id + ": Ende");
        assertEquals("passwort-verbindung", p.get(0).source(), id + ": Quelle");
        assertEquals(0.95, p.get(0).confidence(), 0.0, id + ": Konfidenz");
    }

    // ------------------------------------------------------------------ B-1 bis B-7

    @Test
    void bekannteGrenze_b1_mehrAlsAchtOptionen_keinFund() {
        String neun = "sqlplus -a -b -c -d -e -f -g -h -i scott/" + P + AT + ZIEL;
        keinPasswortFund("B-1 neun Optionen", neun);
        assertEquals(List.of(), SCANNER.scan(neun), "B-1: ohne Punkt gar kein Fund");
        passwortFund("B-1 Gegenprobe acht Optionen", "sqlplus -a -b -c -d -e -f -g -h scott/" + P + AT + ZIEL);
    }

    @Test
    void bekannteGrenze_b2_optionMitEigenemWert_keinFund() {
        keinPasswortFund("B-2 Option mit Wert", "sqlplus -c wert scott/" + P + AT + ZIEL);
        keinPasswortFund("B-2 Option mit Wert, Anfuehrung", "sqlplus -c wert \"scott/" + P + AT + ZIEL);
    }

    @Test
    void bekannteGrenze_b3_anfuehrungNurVorDemBenutzer_passwortEndetAmOeffnendenZeichen() {
        keinPasswortFund("B-3 Passwort in Anfuehrung vor dem Zeichen", "sqlplus \"scott/" + P + "\"" + AT + ZIEL);
        keinPasswortFund("B-3 einfaches Zeichen", "sqlplus 'scott/" + P + "'" + AT + ZIEL);
        passwortFund("B-3 Gegenprobe ohne Zeichen hinter dem Passwort", "sqlplus \"scott/" + P + AT + ZIEL);
        passwortFund("B-3 Gegenprobe Zeichen hinter dem Ziel", "sqlplus \"scott/" + P + AT + ZIEL + "\"");
    }

    @Test
    void bekannteGrenze_b4_maskiertesLeerraumOderDoppeltesZeichenVorDemBenutzer_keinFund() {
        keinPasswortFund("B-4 maskiert", "sqlplus \\\"scott/" + P + AT + ZIEL);
        keinPasswortFund("B-4 Leerraum nach dem Zeichen", "sqlplus \" scott/" + P + AT + ZIEL);
        keinPasswortFund("B-4 zwei Zeichen", "sqlplus \"\"scott/" + P + AT + ZIEL);
        keinPasswortFund("B-4 zwei gemischte Zeichen", "sqlplus '\"scott/" + P + AT + ZIEL);
        keinPasswortFund("B-4 Zeichen vor Ziffer", "sqlplus \"1scott/" + P + AT + ZIEL);
        keinPasswortFund("B-4 Zeichen nach einer Option mit Wert", "sqlplus -c wert \"scott/" + P + AT + ZIEL);
    }

    @Test
    void bekannteGrenze_b5_passwortMitLeerraumOhneAnfuehrung_keinFund() {
        keinPasswortFund("B-5 Leerraum im Passwort", "sqlplus scott/Wolke Fuchs7" + AT + ZIEL);
        keinPasswortFund("B-5 Leerraum im Passwort, Anfuehrung", "sqlplus \"scott/Wolke Fuchs7" + AT + ZIEL);
    }

    @Test
    void bekannteGrenze_b6_punktImZiel_beimEmailFund_dasPasswortIstGedeckt() {
        for (String text : List.of("sqlplus -a -b -c scott/" + P + AT + ZIEL_PUNKT,
                "sqlplus \"scott/" + P + AT + ZIEL_PUNKT + "\"", "sqlplus 'scott/" + P + AT + ZIEL_PUNKT)) {
            assertEquals(0, funde(text, "PASSWORT").size(), "B-6: kein PASSWORT-Fund");
            assertEquals(1, funde(text, "EMAIL").size(), "B-6: EMAIL-Fund");
            assertTrue(gedeckt(text, P), "B-6: Passwort gedeckt");
            assertFalse(PSEUDONYMIZER.pseudonymize(text, SCANNER.scan(text)).text().contains(P), "B-6: Klartext");
        }
        String mitAnfuehrung = "sqlplus \"scott/" + P + AT + ZIEL_PUNKT;
        assertEquals(mitAnfuehrung.indexOf("scott"), funde(mitAnfuehrung, "EMAIL").get(0).start(),
                "B-6: der EMAIL-Fund beginnt hinter dem oeffnenden Zeichen");
    }

    @Test
    void bekannteGrenze_b7_dollarImBenutzernamen_bleibtBeimPfadFund_dasPasswortIstGedeckt() {
        for (String text : List.of("sqlplus app$x/" + P + AT + ZIEL, "sqlplus -a -b -c -d app$x/" + P + AT + ZIEL,
                "sqlplus \"app$x/" + P + AT + ZIEL)) {
            assertEquals(0, funde(text, "PASSWORT").size(), "B-7: kein PASSWORT-Fund");
            assertEquals(1, funde(text, "PFAD").size(), "B-7: PFAD-Fund");
            assertEquals("pfad-umgebung", funde(text, "PFAD").get(0).source(), "B-7: Quelle");
            assertTrue(gedeckt(text, P), "B-7: Passwort gedeckt");
            assertFalse(PSEUDONYMIZER.pseudonymize(text, SCANNER.scan(text)).text().contains(P), "B-7: Klartext");
        }
    }

    @Test
    void bekannteGrenze_b8_nullBisZweiOptionen_geheimnisInEinerOptionVorDemOracleTreffer_bleibtOffen() {
        // Altbestand: Nach einem Oracle-Treffer ohne Anfuehrung und mit hoechstens zwei Optionen geht die Suche hinter
        // dem Passwort weiter; die Option davor wird nicht gelesen. Neu wie alt (kein Fund ueber der Option).
        for (String text : List.of("sqlplus --pwd=" + W + " scott/" + P + AT + ZIEL,
                "sqlplus -a --pass=" + W + " scott/" + P + AT + ZIEL,
                "sqlplus -a --pwd=" + W + " scott/" + P + AT + "ORCL",
                "sqlplus -a -url=jdbc:oracle:thin:scott/" + W + AT + "dbx2:1521/XY scott/" + P + AT + ZIEL)) {
            assertFalse(gedeckt(text, W), "B-8: Option geschuetzt");
            assertTrue(SCANNER.scan(text).containsAll(OracleStand.ALT.scan(text)), "B-8: jeder ALT-Fund bleibt");
            assertTrue(gedeckt(text, P), "B-8: Passwort der Verbindung geschuetzt");
        }
        // ab drei Optionen und mit Anfuehrung ist die Option geschuetzt
        assertTrue(gedeckt("sqlplus -a -b -c --pwd=" + W + " scott/" + P + AT + ZIEL, W));
        assertTrue(gedeckt("sqlplus -a --pwd=" + W + " \"scott/" + P + AT + ZIEL, W));
    }

    @Test
    void bekannteGrenze_b9_fliesstextInAnfuehrungMitSchraegstrichUndAt_istEinFund_wieOhneAnfuehrung() {
        // bekannter Fehlalarm: Fliesstext in Anfuehrung hinter einem Anker sieht aus wie Benutzer/Passwort@Ziel
        String[][] paare = {{"Bitte sqlplus \"Wort/Wort@Wort\" eingeben", "Bitte sqlplus Wort/Wort@Wort"},
            {"sqlplus -x -y -z \"und/oder@beide\"", "sqlplus -x -y -z und/oder@beide"},
            {"sqlplus 'Ein/Aus@Taste'", "sqlplus Ein/Aus@Taste"}};
        for (String[] f : paare) {
            assertEquals(1, funde(f[0], "PASSWORT").size(), "B-9: Fund mit Anfuehrung");
            assertEquals(1, funde(f[1], "PASSWORT").size(), "B-9: wie ohne Anfuehrung");
        }
    }

    @Test
    void bekannteGrenze_b10_anfuehrungOhneZielOderOhneAt_keinFund_wieAlt() {
        for (String text : List.of("sqlplus \"scott/" + P + AT + "\"", "sqlplus \"scott/" + P + "\"",
                "sqlplus 'scott/" + P + AT + "'", "sqlplus 'scott/" + P + "'")) {
            assertEquals(0, funde(text, "PASSWORT").size(), "B-10: PASSWORT");
            assertEquals(OracleStand.ALT.scan(text), SCANNER.scan(text), "B-10: wie alt");
        }
    }

    // ------------------------------------------------------------------ Zeilenumbruch (R-2)

    @Test
    void zeilenumbruch_beendetOptionskette_anfuehrungUndBenutzerAufVerschiedenenZeilen_keinFund() {
        for (String text : List.of("sqlplus -a\nscott/" + P + AT + ZIEL, "sqlplus \"\nscott/" + P + AT + ZIEL,
                "sqlplus -a -b -c\n-d scott/" + P + AT + ZIEL, "sqlplus -a -b -c -d\nscott/" + P + AT + ZIEL,
                "sqlplus\nscott/" + P + AT + ZIEL, "sqlplus -a -b -c \"\nscott/" + P + AT + ZIEL,
                "sqlplus 'scott\n/" + P + AT + ZIEL, "sqlplus \"scott/" + P + "\n" + AT + ZIEL,
                "sqlplus -a\r\nscott/" + P + AT + ZIEL)) {
            keinPasswortFund("Zeilenumbruch", text);
        }
    }

    // ------------------------------------------------------------------ AK-1 bis AK-11: Beispiele

    @Test
    void anfuehrungUndOptionen_beispiele_einPasswortFundNurUeberDemPasswort() {
        List<String> texte = List.of("sqlplus -S -L -M scott/" + P + AT + ZIEL, "sqlplus \"scott/" + P + AT + ZIEL,
                "sqlplus 'scott/" + P + AT + ZIEL, "expdp \"system/" + P + AT + ZIEL + "\" directory=dump_dir",
                "sqlplus -S -L -M \"scott/" + P + AT + ZIEL + "\"", "sqlplus \"scott/" + P + AT + ZIEL + " as sysdba\"",
                "SQL> conn \"scott/" + P + AT + ZIEL, "jdbc:oracle:thin:\"scott/" + P + AT + ZIEL);
        for (int i = 0; i < texte.size(); i++) {
            passwortFund("Beispiel " + i, texte.get(i));
            assertEquals(2, funde(texte.get(i), "HOST").size() + funde(texte.get(i), "DBDIENST").size(),
                    "Beispiel " + i + ": Host und Dienst");
        }
    }

    @Test
    void anfuehrungUmDieAngabe_gleichheitsregel_gleicheFundeNurVerschoben() {
        String ohne = "sqlplus -S scott/" + P + AT + ZIEL + " as sysdba";
        for (String q : List.of("\"", "'")) {
            String mit = "sqlplus -S " + q + "scott/" + P + AT + ZIEL + " as sysdba";
            List<Finding> a = SCANNER.scan(ohne);
            List<Finding> b = SCANNER.scan(mit);
            assertEquals(a.size(), b.size(), "Zahl");
            for (int i = 0; i < a.size(); i++) {
                assertEquals(a.get(i).type(), b.get(i).type(), "Typ");
                assertEquals(a.get(i).originalValue(), b.get(i).originalValue(), "Wert");
                assertEquals(a.get(i).source(), b.get(i).source(), "Quelle");
                assertEquals(a.get(i).confidence(), b.get(i).confidence(), 0.0, "Konfidenz");
                assertEquals(a.get(i).start() + 1, b.get(i).start(), "Beginn um 1 verschoben");
                assertEquals(a.get(i).end() + 1, b.get(i).end(), "Ende um 1 verschoben");
            }
        }
    }

    @Test
    void passwortInAnfuehrung_g18_unveraendert_auchMitAeussererAnfuehrung() {
        String innen = "sqlplus scott/\"a@b\"" + AT + ZIEL;
        String aussen = "sqlplus \"scott/\"a@b\"" + AT + ZIEL + "\"";
        for (String text : List.of(innen, aussen)) {
            List<Finding> p = funde(text, "PASSWORT");
            assertEquals(1, p.size(), "G-18: PASSWORT");
            assertEquals(text.indexOf("a@b"), p.get(0).start(), "G-18: Beginn");
            assertEquals(text.indexOf("a@b") + 3, p.get(0).end(), "G-18: Ende");
            assertEquals(0, funde(text, "HOST").size() + funde(text, "DBDIENST").size(), "G-18: Host und Dienst");
        }
    }

    // ------------------------------------------------------------------ AK-21: Randfaelle

    @Test
    void randfaelle_keineAusnahmeKeinFund() {
        List<String> texte = new ArrayList<>(List.of("", "sqlplus", "sqlplus ", "sqlplus \"", "sqlplus '",
                "sqlplus \"s", "sqlplus \"scott", "sqlplus \"scott/", "sqlplus \"scott/" + P,
                "sqlplus \"scott/" + P + AT,
                "sqlplus -S -L -M", "sqlplus -S -L -M \"", "sqlplus -S -L -M scott/", "\"", "'\"'"));
        texte.add("sqlplus " + "-a ".repeat(10_000) + "scott/" + P + AT + ZIEL);
        texte.add("sqlplus " + "\"".repeat(10_000));
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            List<Finding> liste = assertDoesNotThrow(() -> SCANNER.scan(text), "Randfall " + i);
            assertEquals(List.of(), liste, "Randfall " + i + ": kein Fund");
        }
    }

    // ------------------------------------------------------------------ AK-22, AK-23: Pseudonymisierung, Roundtrip

    @Test
    void positivkorpus_pseudonymisiert_ohneKlartext_undRueckuebersetzungByteGleich() {
        int geprueft = 0;
        for (Fall f : OraclePositivKorpus.faelle()) {
            List<Finding> funde = SCANNER.scan(f.text());
            PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(f.text(), funde);
            if (f.istPasswort()) {
                assertFalse(p.text().contains(f.schutz()), f.id() + ": Passwort im Klartext");
            }
            assertEquals(f.text(), REIDENTIFIER.restore(p.text(), p.mapping()).text(), f.id() + ": Roundtrip");
            geprueft++;
        }
        assertEquals(OraclePositivKorpus.faelle().size(), geprueft);
    }

    @Test
    void positivkorpus_ohneAbwaehlung_dieStrukturBleibtStehen_anfuehrungUndBenutzer() {
        for (Fall f : OraclePositivKorpus.faelle()) {
            if (!f.istPasswort() || f.punkt() || f.dollar() || OraclePositivKorpus.GRENZE.equals(f.kategorie())) {
                continue; // G-18 (Passwort in Anfuehrung): der Platzhalter steht hinter dem Anfuehrungszeichen
            }
            List<Finding> funde = SCANNER.scan(f.text());
            PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(f.text(), funde);
            int von = f.text().indexOf(f.schutz());
            String davor = f.text().substring(0, von);
            assertTrue(p.text().contains("/[[PASSWORT_"), f.id() + ": Platzhalter hinter dem Schraegstrich");
            assertEquals(davor, p.text().substring(0, davor.length()), f.id() + ": Text vor dem Passwort");
        }
    }

    @Test
    void positivkorpus_abgewaehlterFund_bleibtKlartext_restSchuetzt_roundtripByteGleich() {
        for (Fall f : OraclePositivKorpus.faelle()) {
            if (!f.istPasswort() || f.punkt() || f.dollar()) {
                continue;
            }
            int von = f.text().indexOf(f.schutz());
            int bis = von + f.schutz().length();
            List<Finding> rest = new ArrayList<>();
            for (Finding x : SCANNER.scan(f.text())) {
                if (!(x.start() < bis && von < x.end() && x.type().name().equals("PASSWORT"))) {
                    rest.add(x);
                }
            }
            PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(f.text(), rest);
            assertTrue(p.text().contains(f.schutz()), f.id() + ": abgewaehltes Passwort bleibt stehen");
            assertEquals(f.text(), REIDENTIFIER.restore(p.text(), p.mapping()).text(), f.id() + ": Roundtrip");
        }
    }
}
