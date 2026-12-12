package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.alleKomponenten;
import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.swing.DateiAblaufTest.DateiDialoge;
import de.skillshield.ui.swing.SwingAttrappen.TestZwischenablage;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import org.junit.jupiter.api.Test;

/**
 * datei-import-stufe1 T-3, D-28 und AK-73 ohne Bildschirm: Alt-Kürzel D, H und U, Tastenkürzel Strg+O, Strg+S und
 * Strg+Umschalt+D, Kollisionsfreiheit mit allen bestehenden Kürzeln, die Lage der drei Knöpfe in der Tab-Reihenfolge
 * (die alte Reihenfolge bleibt als Teilfolge unverändert) und dass ein Kürzel bei gesperrter Funktion weder einen
 * Dialog noch eine Meldung auslöst.
 */
class DateiTastaturTest {

    private static final KeyStroke STRG_O = KeyStroke.getKeyStroke("ctrl O");
    private static final KeyStroke STRG_S = KeyStroke.getKeyStroke("ctrl S");
    private static final KeyStroke STRG_UMSCHALT_D = KeyStroke.getKeyStroke("ctrl shift D");

    /** Die Tab-Reihenfolge vor dem Feature (17 Elemente, Stand eigene-begriffe T-5). */
    private static final List<String> ALTE_REIHENFOLGE = List.of("eingabe", "scannen", "funde", "alleAnwaehlen",
            "markieren", "begriffMerken", "textFuerKi", "fuerKiKopieren", "antwort", "zurueckuebersetzen", "ergebnis",
            "ergebnisKopieren", "nichtZurueckuebersetzt", "zuruecksetzen", "beenden", "tresor", "begriffe");

    private static final class Aufbau {
        final DateiDialoge dialoge = new DateiDialoge();
        final Sitzung sitzung;
        final HauptPanel panel;

        Aufbau() {
            TestZwischenablage ablage = new TestZwischenablage();
            Object[] teile = edt(() -> {
                Sitzung s = new Sitzung(TextScanner.standard()::scan, ablage, dialoge);
                HauptPanel p = new HauptPanel(s, ablage, dialoge, () -> { }, SwingAttrappen.synchron(),
                        (sitzung, auftrag) -> { });
                return new Object[] {s, p};
            });
            sitzung = (Sitzung) teile[0];
            panel = (HauptPanel) teile[1];
        }
    }

    private static void tasteImFenster(Aufbau a, KeyStroke taste) {
        Object name = a.panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(taste);
        assertNotNull(name, "keine Fensterbindung für " + taste);
        Action aktion = a.panel.getActionMap().get(name);
        if (aktion.isEnabled()) {
            aktion.actionPerformed(new ActionEvent(a.panel, ActionEvent.ACTION_PERFORMED, "taste"));
        }
    }

    @Test
    void dieMnemonicsDHUstehenInDerBeschriftungUndSindEindeutig() {
        Aufbau a = new Aufbau();
        edt(() -> {
            JButton oeffnen = a.panel.eingabeBereich().oeffnen();
            JButton speichern = a.panel.kiTextBereich().speichern();
            JButton zurueck = a.panel.antwortBereich().dateiZurueck();
            assertEquals(KeyEvent.VK_D, oeffnen.getMnemonic());
            assertEquals(KeyEvent.VK_H, speichern.getMnemonic());
            assertEquals(KeyEvent.VK_U, zurueck.getMnemonic());
            for (JButton knopf : List.of(oeffnen, speichern, zurueck)) {
                int index = knopf.getDisplayedMnemonicIndex();
                assertTrue(index >= 0, knopf.getName());
                assertEquals(Character.toUpperCase(knopf.getText().charAt(index)),
                        Character.toUpperCase((char) knopf.getMnemonic()), knopf.getName());
            }
            Set<Integer> codes = new HashSet<>();
            for (Component k : alleKomponenten(a.panel)) {
                if (k instanceof JButton b && !SwingAttrappen.istRollbalkenTeil(k) && b.getMnemonic() != 0) {
                    assertTrue(codes.add(b.getMnemonic()), b.getName() + ": Kürzel doppelt");
                }
                if (k instanceof JLabel l && l.getDisplayedMnemonic() != 0) {
                    assertTrue(codes.add(l.getDisplayedMnemonic()), l.getName() + ": Kürzel doppelt");
                }
            }
            for (int bestehend : List.of(KeyEvent.VK_S, KeyEvent.VK_A, KeyEvent.VK_M, KeyEvent.VK_K, KeyEvent.VK_R,
                    KeyEvent.VK_T, KeyEvent.VK_Z, KeyEvent.VK_E, KeyEvent.VK_O, KeyEvent.VK_B, KeyEvent.VK_G)) {
                assertTrue(codes.contains(bestehend), "bestehendes Kürzel bleibt: " + bestehend);
            }
            assertEquals(18, codes.size());
        });
    }

    @Test
    void dieTastenkuerzelHabenDieFestgelegtenTastenUndFunktionen() {
        assertEquals(STRG_O, Tastatur.Kuerzel.DATEI_OEFFNEN.taste);
        assertEquals(STRG_S, Tastatur.Kuerzel.DATEI_SPEICHERN.taste);
        assertEquals(STRG_UMSCHALT_D, Tastatur.Kuerzel.DATEI_ZURUECKUEBERSETZEN.taste);
        assertEquals(Funktion.DATEI_OEFFNEN, Tastatur.Kuerzel.DATEI_OEFFNEN.funktion);
        assertEquals(Funktion.DATEI_SPEICHERN, Tastatur.Kuerzel.DATEI_SPEICHERN.funktion);
        assertEquals(Funktion.DATEI_ZURUECKUEBERSETZEN, Tastatur.Kuerzel.DATEI_ZURUECKUEBERSETZEN.funktion);
    }

    @Test
    void keinKuerzelKollidiertMitEinemAnderen() {
        Set<KeyStroke> tasten = new HashSet<>();
        Set<String> namen = new HashSet<>();
        for (Tastatur.Kuerzel k : Tastatur.Kuerzel.values()) {
            assertTrue(tasten.add(k.taste), "Taste doppelt: " + k);
            assertTrue(namen.add(k.aktionsname), "Aktionsname doppelt: " + k);
        }
        assertEquals(7, tasten.size());
        for (KeyStroke bestehend : List.of(KeyStroke.getKeyStroke("ctrl ENTER"),
                KeyStroke.getKeyStroke("ctrl shift C"), KeyStroke.getKeyStroke("ctrl shift R"),
                KeyStroke.getKeyStroke("ctrl M"))) {
            assertTrue(tasten.contains(bestehend), "bestehende Taste bleibt: " + bestehend);
        }
    }

    @Test
    void dieKuerzelSindImFensterUndInJederFokussierbarenKomponenteGebunden() {
        Aufbau a = new Aufbau();
        edt(() -> {
            for (Tastatur.Kuerzel kuerzel : List.of(Tastatur.Kuerzel.DATEI_OEFFNEN, Tastatur.Kuerzel.DATEI_SPEICHERN,
                    Tastatur.Kuerzel.DATEI_ZURUECKUEBERSETZEN)) {
                assertEquals(kuerzel.aktionsname,
                        a.panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(kuerzel.taste));
                for (Component c : ((Fokusreihenfolge) a.panel.getFocusTraversalPolicy()).reihenfolge()) {
                    JComponent j = (JComponent) c;
                    assertEquals(kuerzel.aktionsname, j.getInputMap(JComponent.WHEN_FOCUSED).get(kuerzel.taste),
                            j.getName() + " " + kuerzel);
                }
            }
        });
    }

    @Test
    void dieAlteTabReihenfolgeBleibtAlsTeilfolgeUnveraendert() {
        Aufbau a = new Aufbau();
        edt(() -> {
            List<String> neu = ((Fokusreihenfolge) a.panel.getFocusTraversalPolicy()).reihenfolge().stream()
                    .map(Component::getName).toList();
            List<String> ohneDatei = new ArrayList<>(neu);
            ohneDatei.removeAll(List.of("dateiOeffnen", "dateiSpeichern", "dateiZurueckuebersetzen"));
            assertEquals(ALTE_REIHENFOLGE, ohneDatei);
            assertEquals(neu.indexOf("scannen") + 1, neu.indexOf("dateiOeffnen"), "direkt hinter Scannen");
            assertEquals(neu.indexOf("fuerKiKopieren") + 1, neu.indexOf("dateiSpeichern"),
                    "direkt hinter Für KI kopieren");
            assertEquals(neu.indexOf("ergebnisKopieren") + 1, neu.indexOf("dateiZurueckuebersetzen"),
                    "direkt hinter Rückübersetzten Text kopieren");
            assertEquals(20, neu.size());
        });
    }

    @Test
    void strgOLoestDasOeffnenAusUndZeigtNurAufAusdruecklichenWunschDenAuswahldialog() {
        Aufbau a = new Aufbau();
        edt(() -> assertEquals(0, a.dialoge.auswahlAufrufe, "ohne Handlung kein Dialog"));

        edt(() -> tasteImFenster(a, STRG_O));

        assertEquals(1, a.dialoge.auswahlAufrufe);
        edt(() -> {
            JComponent eingabe = a.panel.eingabeBereich().eingabe();
            Object name = eingabe.getInputMap(JComponent.WHEN_FOCUSED).get(STRG_O);
            Action aktion = eingabe.getActionMap().get(name);
            aktion.actionPerformed(new ActionEvent(eingabe, ActionEvent.ACTION_PERFORMED, "taste"));
        });
        assertEquals(2, a.dialoge.auswahlAufrufe, "auch aus dem Eingabefeld");
    }

    @Test
    void gesperrteFunktionenTunBeimKuerzelNichts() {
        Aufbau a = new Aufbau();

        edt(() -> {
            assertFalse(a.sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
            assertFalse(a.sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
            tasteImFenster(a, STRG_S);
            tasteImFenster(a, STRG_UMSCHALT_D);
        });

        assertEquals(0, a.dialoge.auswahlAufrufe, "kein Dialog bei gesperrter Funktion");
        assertEquals(List.of(), a.dialoge.fragen);
        assertEquals(List.of(), a.dialoge.fehler);
    }
}
