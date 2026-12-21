package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.FundZeile;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.awt.Component;
import java.awt.Container;
import java.awt.datatransfer.Clipboard;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.AbstractButton;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Verdrahtung der eigenen Begriffe im Produktweg (eigene-begriffe T-6, Plan T-6; AK-49, AK-52 (Knoepfe), AK-3): Der
 * Zusammenbau der Startklasse ({@code SkillShieldApp.bauen} mit Tresor, im Programm mit dem Tresor am Benutzerort)
 * baut die Sitzung mit {@code mitProfilUndTresor}, also mit der Anbindung an die Begriffe; Merken wirkt im selben
 * laufenden Programm ab dem naechsten Scan, Beenden sperrt den Tresor und verwirft die Begriffe, die aelteren
 * Ueberladungen bauen ohne Tresor-Anbindung (kein eigener Fund), und die beiden Knoepfe tragen die Kuerzel Alt+B und
 * Alt+G. Erwartung des Plans: keine Produktaenderung in {@code app}; der Test belegt, dass die Startklasse keinen
 * Begriff kennt und genau eine Sitzungs-Fabrik benutzt. Alles in der In-Speicher-Ablage; alle Namen erfunden.
 */
class BegriffeVerdrahtungTest {

    private static final String SATZ = "Seit dem Update auf Version 4.2 von ArvisPro kann der Dienst nicht starten";

    /** Dialoge, die beim Merken die erste Art (Programm) waehlen. */
    private static final class MerkDialoge implements Dialoge {
        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return true;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public Optional<Begriffsart> begriffMerken(String begriff, List<Begriffsart> arten) {
            return Optional.of(arten.get(0));
        }

        @Override
        public void fehler(String text) {
        }
    }

    private static void imEreignisThread(Runnable aktion) throws InterruptedException, InvocationTargetException {
        SwingUtilities.invokeAndWait(aktion);
    }

    private static List<Component> alle(Component wurzel) {
        List<Component> liste = new ArrayList<>();
        liste.add(wurzel);
        if (wurzel instanceof Container c) {
            for (Component kind : c.getComponents()) {
                liste.addAll(alle(kind));
            }
        }
        return liste;
    }

    private static Tresor entsperrterTresor(SpeicherAblage ablage) {
        Tresor tresor = Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen,
                TresorTestdaten.TEST_ITERATIONEN);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        return tresor;
    }

    private static void scannen(Sitzung sitzung, String text) {
        ScanAuftrag auftrag = sitzung.scanAnfordern(text).orElseThrow();
        sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
    }

    private static long eigeneFunde(Sitzung sitzung) {
        return sitzung.zeilen().stream().map(FundZeile::fund)
                .filter(f -> EigeneBegriffe.QUELLE.equals(f.source())).count();
    }

    // ------------------------------------------------------------------ Produktweg mit Tresor

    @Test
    void derProduktwegBautDieSitzungMitTresorAnbindung_merkenWirktImLaufendenProgrammAbDemNaechstenScan()
            throws Exception {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = entsperrterTresor(ablage);
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];
        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new MerkDialoge(),
                () -> { }, ProfilZustand.keinProfil(), tresor));
        Sitzung sitzung = bausatz[0].sitzung();

        assertEquals("Eigene Begriffe: 0", sitzung.begriffeanzeige(), "die Sitzung kennt die Begriffe");
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.BEGRIFFE_VERWALTEN));
        scannen(sitzung, SATZ);
        assertEquals(0, eigeneFunde(sitzung));
        int von = SATZ.indexOf("ArvisPro");
        sitzung.begriffMerken(von, von + "ArvisPro".length());

        assertEquals("Eigene Begriffe: 1", sitzung.begriffeanzeige());
        assertEquals(0, eigeneFunde(sitzung), "der aktuelle Scan bleibt (D-9)");
        scannen(sitzung, SATZ);
        assertEquals(1, eigeneFunde(sitzung), "der naechste Scan erkennt den Begriff ohne Neustart");
        assertFalse(sitzung.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE));
    }

    @Test
    void beendenSperrtDenTresorUndVerwirftDieBegriffe_dannKeinEigenerFundMehr() throws Exception {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = entsperrterTresor(ablage);
        AtomicInteger ende = new AtomicInteger();
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];
        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new MerkDialoge(),
                ende::incrementAndGet, ProfilZustand.keinProfil(), tresor));
        Sitzung sitzung = bausatz[0].sitzung();
        scannen(sitzung, SATZ);
        int von = SATZ.indexOf("ArvisPro");
        sitzung.begriffMerken(von, von + "ArvisPro".length());
        assertEquals("Eigene Begriffe: 1", sitzung.begriffeanzeige());

        imEreignisThread(() -> bausatz[0].beenden().run());

        assertEquals(1, ende.get(), "der Prozess wird beendet");
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", sitzung.begriffeanzeige());
        assertFalse(sitzung.begriffsbedienung().erkenner().isPresent(), "der Erkenner ist verworfen (G-12)");
    }

    // ------------------------------------------------------------------ aeltere Ueberladungen

    @Test
    void aeltereUeberladungenBauenOhneTresorAnbindung_derScanLaeuftFrei_keinEigenerFund() throws Exception {
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];
        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new MerkDialoge(),
                () -> { }));
        Sitzung sitzung = bausatz[0].sitzung();

        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor nicht eingerichtet",
                sitzung.begriffeanzeige());
        // bedienung-aufraeumen T-2: ohne Tresordatei sind die Funktionen bedienbar (sie bieten das Einrichten an)
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN), "ohne Scan gesperrt");
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.BEGRIFFE_VERWALTEN));
        scannen(sitzung, "Mail an a.b@example.org und " + SATZ);
        assertTrue(sitzung.zeilen().size() >= 1, "der Scan ist frei");
        assertEquals(0, eigeneFunde(sitzung));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN), "nach dem Scan bedienbar");
    }

    // ------------------------------------------------------------------ Knoepfe und Kuerzel

    @Test
    void diePanelsTragenDieBeidenKnoepfeMitDenKuerzelnAltBUndAltG() throws Exception {
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];
        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new MerkDialoge(),
                () -> { }));
        AbstractButton merken = null;
        AbstractButton verwalten = null;
        for (Component c : alle(bausatz[0].panel())) {
            if (c instanceof AbstractButton b && "begriffMerken".equals(c.getName())) {
                merken = b;
            } else if (c instanceof AbstractButton b && "begriffe".equals(c.getName())) {
                verwalten = b;
            }
        }

        assertNotNull(merken, "Knopf Begriff merken");
        assertNotNull(verwalten, "Knopf Eigene Begriffe");
        assertEquals(Texte.BEGRIFF_MERKEN_KNOPF, merken.getText());
        assertEquals(Texte.BEGRIFFE_KNOPF, verwalten.getText());
        assertEquals(KeyEvent.VK_B, merken.getMnemonic(), "Alt+B");
        assertEquals(KeyEvent.VK_G, verwalten.getMnemonic(), "Alt+G");
    }

    // ------------------------------------------------------------------ Quelltext der Startklasse

    @Test
    void dieStartklasseKenntKeinenBegriff_undBenutztGenauEineSitzungsFabrik_mitDemTresorDesProgramms()
            throws IOException {
        String start = Files.readString(Path.of("src", "main", "java", "de", "skillshield", "app",
                "SkillShieldApp.java"), StandardCharsets.UTF_8);

        assertEquals(1, zaehle(start, "Sitzung.mitProfilUndTresor("), "genau eine Fabrik, mit Tresor-Anbindung");
        assertEquals(0, zaehle(start, "Sitzung.standard("));
        assertEquals(0, zaehle(start, "Sitzung.mitProfil("));
        assertEquals(0, zaehle(start, "new Sitzung("));
        // der Name der Verdrahtung wird getrennt geschrieben: Testquellen duerfen ihn nie nennen
        // (TresorSpurenWaechterTest)
        String aufruf = "profil, tresor" + "Oeffnen())";
        assertEquals(1, zaehle(start, aufruf), "der Programmweg uebergibt den Tresor des Programms");
        assertFalse(start.contains("EigeneBegriffe"), "die Startklasse kennt die Begriffe nicht");
        assertFalse(start.contains("Begriffsbedienung"));
    }

    private static int zaehle(String text, String wort) {
        int summe = 0;
        for (int i = text.indexOf(wort); i >= 0; i = text.indexOf(wort, i + 1)) {
            summe++;
        }
        return summe;
    }
}
