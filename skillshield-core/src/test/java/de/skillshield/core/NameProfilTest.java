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
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.Reidentifier;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Zusammenspiel der Funde der Quelle {@code name-anrede} mit dem Profil (Plan personennamen-erkennung, T-3;
 * Anforderung AK-15, D-11, D-14): Steht ein Name im Profil, liefert {@code Herr <Name>} den Profil-Fund und keinen
 * NAME-Fund; ein Abschnitt {@code [NAME]} ist gueltig, ein Profil kann die Funde dieses Features weder abschalten
 * noch aendern ({@code ausser} bleibt ohne Wirkung auf sie); Profil B laedt mit gleichem Ergebnis; ohne Datei und im
 * Zustand "ohne Profil fortgefahren" gilt der Scan ohne Profil. Die Rollenwort-Faelle (AK-15) folgen in T-4. Alle
 * Namen stammen aus {@link SynthetischeNamen}; Meldungen nennen nie einen Text.
 */
class NameProfilTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String PROFIL_KOPF = "profil-version = 1\nprofil-name = Beispiel-KV\n";
    private static final String PRUEFSUMME = "ab".repeat(32);

    private static ProfilZustand profil(String... zeilen) {
        return ProfilLeser.lesen((PROFIL_KOPF + String.join("\n", zeilen) + "\n").getBytes(StandardCharsets.UTF_8),
                PRUEFSUMME);
    }

    private static List<Finding> mitProfil(ProfilZustand zustand, String text) {
        return new ProfilScanner(TextScanner.standard(), zustand.erkenner()).scan(text);
    }

    private static List<Finding> mitProfilB(String text) {
        return ProfilPruefstand.ECHT.apply(ProfilPruefstand.profilB()).apply(text);
    }

    private static List<Finding> ohneProfil(String text) {
        return TextScanner.standard().scan(text);
    }

    private static List<Finding> nameFunde(List<Finding> funde) {
        return funde.stream().filter(NameStand::istNameFund).toList();
    }

    // ------------------------------------------------------------------ AK-15: Profil-Fund vor NAME

    @Test
    void ak15_nameImProfilAlsProgramm_herrName_liefertDenProfilFundUndKeinenNameFund() {
        String text = "Herr " + B + " ruft an";
        ProfilZustand zustand = profil("[PROGRAMM]", "anzeige = Programm", "stufe = sicher", "wort = " + B);
        assertEquals(ProfilZustand.Art.GELADEN, zustand.art());
        List<Finding> funde = mitProfil(zustand, text);
        assertEquals(1, funde.size());
        assertEquals(new FindingType("PROGRAMM"), funde.get(0).type());
        assertTrue(funde.get(0).source().startsWith("profil-"), "Quelle des Profils");
        assertEquals(B, funde.get(0).originalValue());
        assertEquals(List.of(), nameFunde(funde));
        assertEquals(1, nameFunde(ohneProfil(text)).size(), "ohne Profil ist es ein NAME-Fund");
    }

    @Test
    void ak15_profilFundTeilweiseImName_deRestBleibtEinNameFund_jedePositionGeschuetzt() {
        String text = "Herr " + SynthetischeNamen.ANNA + " " + B + " ruft an";
        List<Finding> funde = mitProfil(profil("[PROGRAMM]", "stufe = sicher", "wort = " + B), text);
        assertEquals(2, funde.size());
        assertEquals(SynthetischeNamen.ANNA + " ", funde.get(0).originalValue());
        assertEquals("name-anrede", funde.get(0).source());
        assertEquals(B, funde.get(1).originalValue());
        assertTrue(funde.get(1).source().startsWith("profil-"));
    }

    // ------------------------------------------------------------------ AK-15: [NAME]-Abschnitt

    @Test
    void ak15_abschnittName_istGueltig_keinFehlerEingebauterTypname() {
        ProfilZustand zustand = profil("[NAME]", "stufe = sicher", "wort = " + F);
        assertEquals(ProfilZustand.Art.GELADEN, zustand.art(), "[NAME] ist kein gesperrter Typname");
        assertEquals(List.of(), zustand.fehler());
    }

    @Test
    void ak15_profilFundVomTypName_bleibtEinProfilFund_unddiesesFeaturesFundIstNurDerRest() {
        String text = "Herr " + B + " und Frau " + F;
        List<Finding> funde = mitProfil(profil("[NAME]", "stufe = sicher", "wort = " + B), text);
        assertEquals(2, funde.size());
        assertTrue(funde.get(0).source().startsWith("profil-"), "der Profil-Fund mit dem Typ NAME");
        assertEquals("NAME", funde.get(0).type().name());
        assertFalse(NameStand.istNameFund(funde.get(0)), "ein Profil-Fund zaehlt nicht als Fund des Features");
        assertEquals("name-anrede", funde.get(1).source(), "der Fund des Features");
        assertEquals(F, funde.get(1).originalValue());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertEquals("Herr [[NAME_1]] und Frau [[NAME_2]]", p.text(), "ein Zaehler fuer beide");
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
    }

    @Test
    void ak15_einAusserEintragImAbschnittName_aendertKeinenFundDesFeatures() {
        String text = "Herr " + B + " ruft an";
        ProfilZustand mitAusser = profil("[NAME]", "stufe = sicher", "praefix = Beisp", "ausser = " + B);
        assertEquals(ProfilZustand.Art.GELADEN, mitAusser.art());
        List<Finding> funde = mitProfil(mitAusser, text);
        assertEquals(ohneProfil(text), funde, "der ausgenommene Name bleibt ein Fund dieses Features");
        assertEquals(1, nameFunde(funde).size());
        ProfilZustand ohneAusser = profil("[NAME]", "stufe = sicher", "praefix = Beisp");
        List<Finding> mitPraefix = mitProfil(ohneAusser, text);
        assertEquals(List.of(), nameFunde(mitPraefix), "ohne ausser besetzt der Profil-Fund die Stelle (D-11)");
        assertEquals(1, mitPraefix.size());
        assertEquals(B, mitPraefix.get(0).originalValue());
    }

    // ------------------------------------------------------------------ AK-15: Profil B, ohne Datei

    @Test
    void ak15_profilBLaedtUnveraendert_gleichePruefsummeGleicheEintraege() {
        ProfilZustand b = ProfilLeser.lesen(ProfilPruefstand.profilB(), PRUEFSUMME);
        assertEquals(ProfilZustand.Art.GELADEN, b.art());
        assertEquals("Beispiel-KV", b.name());
        assertEquals(PRUEFSUMME, b.pruefsumme());
        assertEquals(List.of(), b.fehler());
        ProfilZustand nochmal = ProfilLeser.lesen(ProfilPruefstand.profilB(), PRUEFSUMME);
        assertEquals(b.eintraege(), nochmal.eintraege());
        assertTrue(b.eintraege() > 0, "Profil B hat Eintraege");
    }

    @Test
    void ak15_mitUndOhneProfilB_gleicheNameFunde() {
        for (String text : List.of("Sehr geehrter Herr " + B + ", vielen Dank.", "Frau " + F + " und Dr. "
                + SynthetischeNamen.TESTMANN, "Kollege " + SynthetischeNamen.CARL_TESTMANN + ": Server ok")) {
            List<Finding> ohne = nameFunde(ohneProfil(text));
            assertFalse(ohne.isEmpty(), "der Text hat Funde des Features");
            assertEquals(ohne, nameFunde(mitProfilB(text)), "Typ, Bereich, Konfidenz, Quelle gleich");
        }
    }

    @Test
    void ak15_ohneDateiUndOhneProfilFortgefahren_gleichDemScanOhneProfil_einschliesslichNameFunde() {
        String text = "Herr " + B + " und Frau " + F + ", Kollegin " + SynthetischeNamen.MUSTERFRAU;
        List<Finding> standard = ohneProfil(text);
        assertEquals(3, nameFunde(standard).size());
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, ProfilZustand.keinProfil().art());
        assertEquals(standard, TextScanner.standard().scan(text), "ohne Datei");
        assertEquals(standard, new ProfilScanner(TextScanner.standard(), t -> List.of()).scan(text),
                "leerer Profil-Erkenner (ohne Profil fortgefahren)");
    }
}
