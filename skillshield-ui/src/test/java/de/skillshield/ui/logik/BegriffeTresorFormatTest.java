package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.NAME;
import static de.skillshield.ui.logik.BegriffeTestAufbau.ablageMit;
import static de.skillshield.ui.logik.BegriffeTestAufbau.entsperrt;
import static de.skillshield.ui.logik.BegriffeTestAufbau.sitzung;
import static de.skillshield.ui.logik.BegriffeTestAufbau.stelle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Das Format des Eintrags {@code begriffe} ueber den Tresor (eigene-begriffe T-4, AK-22, AK-46 Tresor-Roundtrip mit 500
 * Begriffen; OF-9): Nach dem Merken von {@code ArvisPro} (Programm) und {@code SRV-APP07} (Server), in dieser
 * Reihenfolge, sind die vom Tresor gelieferten Bytes Inhalt E1; ein neu entsperrter Tresor liefert dieselben Bytes und
 * dieselben Begriffe, auch bei 500 Begriffen, bei Umlauten und bei einem Zeichen ausserhalb der Grundebene. Der Tresor
 * ist ein In-Speicher-Tresor mit Testiterationen; alle Begriffe sind erfunden; Bytes werden nur ueber
 * {@code assertTrue(...equals..., "Fall")} verglichen.
 */
class BegriffeTresorFormatTest {

    private final BegriffeDialoge dialoge = new BegriffeDialoge();

    private static byte[] eintrag(Tresor tresor) {
        return tresor.eintragLesen(NAME).inhalt().orElse(null);
    }

    private static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    private void merken(Sitzung s, String text, String wort, int art) {
        Attrappen.scannen(s, text);
        dialoge.artIndex = art;
        int[] stelle = stelle(text, wort);
        s.begriffMerken(stelle[0], stelle[1]);
    }

    @Test
    void ak22_nachDemMerkenInDieserReihenfolge_sindDieBytesImTresorInhaltE1_undNachNeuEntsperrenGleich() {
        SpeicherAblage ablage = ablageMit(null);
        Tresor tresor = entsperrt(ablage);
        Sitzung s = sitzung(tresor, dialoge);

        merken(s, "Seit dem Update von ArvisPro gibt es Fehler", "ArvisPro", BegriffeTestAufbau.PROGRAMM);
        merken(s, "Der Dienst auf SRV-APP07 antwortet nicht", "SRV-APP07", BegriffeTestAufbau.SERVER);

        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        assertTrue(gleich(EigeneBegriffeTestdaten.e1(), eintrag(tresor)), "AK-22: Bytes im Tresor sind Inhalt E1");
        byte[] lesbar = eintrag(tresor);
        assertFalse(lesbar.length >= 3 && lesbar[0] == (byte) 0xEF && lesbar[1] == (byte) 0xBB, "kein BOM");
        for (byte b : lesbar) {
            assertTrue(b != '\r', "kein CR");
        }

        // neu entsperren (neuer Tresor auf derselben Ablage, neue Sitzung): gleicher Inhalt, gleiche Begriffe
        Tresor neu = entsperrt(ablage);
        assertTrue(gleich(EigeneBegriffeTestdaten.e1(), eintrag(neu)), "nach dem Neu-Entsperren derselbe Inhalt");
        Sitzung zweite = sitzung(neu, dialoge);
        assertEquals("Eigene Begriffe: 2", zweite.begriffeanzeige());
        EigeneBegriffe gelesen = EigeneBegriffe.lesen(eintrag(neu)).orElseThrow();
        assertEquals(2, gelesen.anzahl());
        EigeneBegriffe.Begriff erster = gelesen.begriffe().get(0);
        EigeneBegriffe.Begriff zweiter = gelesen.begriffe().get(1);
        assertTrue(erster.wort().equals("SRV-APP07") && erster.typ().equals("HOST"), "Begriff 1");
        assertTrue(zweiter.wort().equals("ArvisPro") && zweiter.typ().equals("PROGRAMM"), "Begriff 2");
    }

    @Test
    void ak22_ak46_fuenfhundertBegriffeEinzelnGemerkt_bytesGleichDemKanonischenInhalt_undNeuEntsperrtGleich() {
        SpeicherAblage ablage = ablageMit(null);
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);
        List<Eintrag> satz = EigeneBegriffeTestdaten.satz500();

        for (int i = 0; i < satz.size(); i++) {
            Eintrag e = satz.get(i);
            Tresorbedienung.Antwort antwort = b.merken(e.wort(), new Begriffsart(e.art().typ(), e.art().anzeige()));
            assertTrue(antwort.erfolg(), "Begriff " + i);
        }

        assertEquals(500, b.anzahl());
        assertTrue(gleich(EigeneBegriffeTestdaten.inhalt500(), eintrag(tresor)), "500 Begriffe: kanonische Bytes");
        Tresor neu = entsperrt(ablage);
        assertTrue(gleich(EigeneBegriffeTestdaten.inhalt500(), eintrag(neu)), "nach dem Neu-Entsperren gleich");
        Begriffsbedienung gelesen = new Begriffsbedienung(neu);
        assertEquals(500, gelesen.anzahl());
        // der 501. wird abgelehnt, der Eintrag bleibt byte-gleich
        assertTrue(gelesen.pruefeNeu("EinFuenfhunderterstes7").isPresent());
        assertEquals(EigeneBegriffe.Ablehnung.GRENZE_ERREICHT, gelesen.pruefeNeu("EinFuenfhunderterstes7").get());
    }

    @Test
    void ak22_fuenfhundertBegriffeAlsEinInhalt_geschriebenNeuEntsperrtGelesen_alleErkannt() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.inhalt500());
        Tresor neu = entsperrt(ablage);
        assertTrue(gleich(EigeneBegriffeTestdaten.inhalt500(), eintrag(neu)), "der Tresor liefert die Bytes gleich");
        Begriffsbedienung b = new Begriffsbedienung(neu);
        assertEquals(500, b.anzahl());
        for (Eintrag e : EigeneBegriffeTestdaten.satz500()) {
            assertEquals(1, b.erkenner().orElseThrow().detect("Der Satz " + e.wort() + " endet").size(), "Erkennung");
        }
    }

    @Test
    void ak22_umlauteUndZeichenAusserhalbDerGrundebene_ueberschreibenUndNeuEntsperren() {
        String umlaut = "Größenordnung";
        String ausserhalb = "Wort" + Character.toString(0x20000) + Character.toString(0x20001) + "X";
        SpeicherAblage ablage = ablageMit(null);
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);
        assertTrue(b.merken(umlaut, new Begriffsart("PROJEKT", "Projekt")).erfolg());
        assertTrue(b.merken(ausserhalb, new Begriffsart("KONTO", "Konto")).erfolg());

        Tresor neu = entsperrt(ablage);
        EigeneBegriffe gelesen = EigeneBegriffe.lesen(eintrag(neu)).orElseThrow();
        assertEquals(2, gelesen.anzahl());
        assertTrue(gelesen.begriffe().stream().anyMatch(x -> x.wort().equals(umlaut)), "Umlaute");
        assertTrue(gelesen.begriffe().stream().anyMatch(x -> x.wort().equals(ausserhalb)), "ausserhalb der Grundebene");
        Begriffsbedienung neuB = new Begriffsbedienung(neu);
        assertEquals(1, neuB.erkenner().orElseThrow().detect("Das " + umlaut + " gilt").size());
        assertEquals(1, neuB.erkenner().orElseThrow().detect("Das " + ausserhalb.toUpperCase() + " gilt").size());
        assertTrue(gleich(gelesen.inhalt(), eintrag(neu)), "das Programm schreibt ohne Verlust");
    }

    @Test
    void jederVomProgrammGeschriebeneEintragBestehtDiePruefung_nachMerkenUndEntfernen() {
        SpeicherAblage ablage = ablageMit(null);
        Tresor tresor = entsperrt(ablage);
        Begriffsbedienung b = new Begriffsbedienung(tresor);
        for (int i = 0; i < 30; i++) {
            Begriffsart art = new Begriffsart(i % 2 == 0 ? "PROGRAMM" : "KONTO", i % 2 == 0 ? "Programm" : "Konto");
            assertTrue(b.merken("Wort" + i + "Qz", art).erfolg());
            assertTrue(EigeneBegriffe.lesen(eintrag(tresor)).isPresent(), "nach Merken " + i);
        }
        for (int i = 0; i < 30; i += 3) {
            assertTrue(b.entfernen("Wort" + i + "Qz").erfolg());
            assertTrue(EigeneBegriffe.lesen(eintrag(tresor)).isPresent(), "nach Entfernen " + i);
        }
        assertEquals(20, b.anzahl());
        assertEquals(TresorErgebnis.OK, tresor.eintragLesen(NAME).ergebnis());
    }
}
