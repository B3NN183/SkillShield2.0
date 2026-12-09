package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import de.skillshield.core.recognizer.telefon.TelefonTypen;
import de.skillshield.core.reidentify.Reidentifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Zusammenspiel der Funde des Features mit dem Profil (Plan telefonnummern-erkennung, T-4; Anforderung AK-20, AK-21,
 * D-3, D-10): Ein Profil kann die Funde dieses Features weder abschalten noch aendern; ein Profil-Abschnitt
 * {@code [TELEFON]} ist gueltig; ein {@code ausser}-Eintrag darin aendert nur Profil-Funde; ein Profil-Fund, der ganz
 * in einem Fund des Features liegt, entfaellt, ein teilweise ueberlappter bleibt als Teilstueck, ein Profil-Fund ohne
 * Ueberlappung bleibt unveraendert; ohne Datei und im Zustand "ohne Profil fortgefahren" gilt der Scan ohne Profil.
 * Alle Nummern sind erfunden; Meldungen nennen nie einen Text.
 */
class TelefonProfilTest {

    private static final String N2 = SynthetischeTelefon.N2;
    private static final String N3 = SynthetischeTelefon.N3;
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

    private static List<Finding> telefonFunde(List<Finding> funde) {
        return funde.stream().filter(TelefonStand::istTelefonFund).toList();
    }

    // ------------------------------------------------------------------ AK-21

    @Test
    void ak21_mitUndOhneProfilB_gleicheFundeDesFeatures_telTextUndLandesvorwahl() {
        for (String text : List.of("Melder Anna Beispielfrau, Tel. " + N2, "Bitte unter " + N3 + " zur" + (char) 0xFC
                + "ckrufen.", "Fax " + SynthetischeTelefon.N1 + ", Durchwahl 4567")) {
            List<Finding> ohne = telefonFunde(ohneProfil(text));
            assertFalse(ohne.isEmpty(), "der Text hat Funde des Features");
            assertEquals(ohne, telefonFunde(mitProfilB(text)), "Typ, Bereich, Konfidenz, Quelle gleich");
        }
    }

    @Test
    void ak21_profilBLaedtUnveraendert_gleichePruefsummeGleicheEintraege() {
        ProfilZustand b = ProfilLeser.lesen(ProfilPruefstand.profilB(), "ab".repeat(32));
        assertEquals(ProfilZustand.Art.GELADEN, b.art());
        assertEquals("Beispiel-KV", b.name());
        assertEquals("ab".repeat(32), b.pruefsumme());
        assertEquals(List.of(), b.fehler());
    }

    @Test
    void ak21_abschnittTelefon_istGueltig_keinFehlerEingebauterTypname() {
        ProfilZustand zustand = profil("[TELEFON]", "stufe = sicher", "wort = Hotline");
        assertEquals(ProfilZustand.Art.GELADEN, zustand.art(), "[TELEFON] ist kein gesperrter Typname");
        assertEquals(List.of(), zustand.fehler());
    }

    @Test
    void ak21_profilFundVomTypTelefon_teiltDenPlatzhalterZaehlerMitDemFundDesFeatures() {
        String text = "Hotline erreichbar unter Tel. " + N2;
        List<Finding> funde = mitProfil(profil("[TELEFON]", "stufe = sicher", "wort = Hotline"), text);
        assertEquals(2, funde.size());
        assertEquals(TelefonTypen.TELEFON, funde.get(0).type());
        assertTrue(funde.get(0).source().startsWith("profil-"), "der Profil-Fund");
        assertEquals(TelefonRecognizer.QUELLE_KONTEXT, funde.get(1).source(), "der Fund des Features");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue("[[TELEFON_1]] erreichbar unter Tel. [[TELEFON_2]]".equals(p.text()), "ein Zaehler, zwei Werte");
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    @Test
    void ak21_einAusserEintragImAbschnittTelefon_aendertKeinenFundDesFeatures() {
        String text = "Hotline erreichbar unter Tel. " + N2;
        ProfilZustand mitAusser = profil("[TELEFON]", "stufe = sicher", "praefix = Hot", "ausser = Hotline");
        assertEquals(ProfilZustand.Art.GELADEN, mitAusser.art());
        List<Finding> funde = mitProfil(mitAusser, text);
        assertEquals(ohneProfil(text), funde, "der Profil-Fund ist ausgenommen, der Fund des Features bleibt");
        assertEquals(1, telefonFunde(funde).size());
        ProfilZustand ohneAusser = profil("[TELEFON]", "stufe = sicher", "praefix = Hot");
        assertEquals(telefonFunde(ohneProfil(text)), telefonFunde(mitProfil(ohneAusser, text)),
                "ohne ausser: der Fund des Features bleibt gleich");
    }

    @Test
    void ak21_ohneDateiUndOhneProfilFortgefahren_gleichDemScanOhneProfil_einschliesslichDerFundeDesFeatures() {
        String text = "Tel. " + N2 + ", Fax " + SynthetischeTelefon.N1 + ", " + N3;
        List<Finding> standard = ohneProfil(text);
        assertEquals(3, telefonFunde(standard).size());
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, ProfilZustand.keinProfil().art());
        assertEquals(standard, TextScanner.standard().scan(text), "ohne Datei");
        assertEquals(standard, new ProfilScanner(TextScanner.standard(), t -> List.of()).scan(text),
                "leerer Profil-Erkenner (ohne Profil fortgefahren)");
    }

    // ------------------------------------------------------------------ AK-20, D-10

    /** Ein kuenstlicher Profil-Erkenner: ein Fund ueber {@code wert} samt Zeichen davor und dahinter. */
    private static Recognizer profilFund(String wert, int zusatzVorn, int zusatzHinten) {
        return t -> {
            List<Finding> liste = new ArrayList<>();
            int von = t.indexOf(wert);
            if (von >= 0) {
                int s = von - zusatzVorn;
                int e = von + wert.length() + zusatzHinten;
                liste.add(new Finding(new FindingType("PROGRAMM"), t.substring(s, e), s, e, 0.95, "profil-wort"));
            }
            return liste;
        };
    }

    @Test
    void ak20_profilFundGanzImFundDesFeatures_entfaellt_derFundDesFeaturesBleibt() {
        String text = "Tel. " + N2 + " ende";
        List<Finding> funde = new ProfilScanner(TextScanner.standard(), profilFund("23125", 0, 0)).scan(text);
        assertEquals(ohneProfil(text), funde, "der Profil-Fund liegt ganz im Fund des Features und entfaellt");
    }

    @Test
    void ak20_profilFundOhneUeberlappung_bleibtUnveraendert() {
        String text = "Dienst ArvisPro und Tel. " + N2;
        List<Finding> funde = new ProfilScanner(TextScanner.standard(), profilFund("ArvisPro", 0, 0)).scan(text);
        assertEquals(2, funde.size());
        assertEquals("profil-wort", funde.get(0).source());
        assertEquals(telefonFunde(ohneProfil(text)), telefonFunde(funde));
    }

    @Test
    void ak20_profilFundTeilweiseUeberlappt_jedePositionBleibtGeschuetzt_derFundDesFeaturesBleibt() {
        String text = "Tel. " + N2 + " Herr Muster";
        // der Profil-Fund beginnt in der Nummer und reicht ueber sie hinaus
        List<Finding> funde = new ProfilScanner(TextScanner.standard(), profilFund("23125-123", 0, 5)).scan(text);
        assertEquals(telefonFunde(ohneProfil(text)), telefonFunde(funde), "der Fund des Features bleibt");
        assertTrue(funde.size() >= 2, "ein Teilstueck des Profil-Fundes bleibt");
        BitSet geschuetzt = new BitSet();
        funde.forEach(f -> geschuetzt.set(f.start(), f.end()));
        int von = text.indexOf("23125-123");
        for (int p = von; p < von + 9 + 5; p++) {
            assertTrue(geschuetzt.get(p), "Position " + (p - von) + " geschuetzt");
        }
        for (Finding f : funde) {
            assertFalse(Finding.SOURCE_MERGED.equals(f.source()), "kein zusammengelegter Fund");
        }
    }
}
