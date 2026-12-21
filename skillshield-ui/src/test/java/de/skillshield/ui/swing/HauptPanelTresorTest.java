package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static de.skillshield.ui.swing.SwingAttrappen.synchron;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.swing.SwingAttrappen.TestZwischenablage;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import org.junit.jupiter.api.Test;

/**
 * Tresor in der Statuszeile des Hauptpanels (tresor-grundlage T-6; AK-1, AK-8, AK-34, AK-46): Etikett, Knopf
 * "Tresor ...", Kuerzel Alt+O, Menue je Zustand, Tab-Reihenfolge, Startdialog ueber die Sitzung. Alles headless.
 *
 * <p>Nur am Fenster pruefbar (nicht hier): dass das Menue ueber dem Knopf erscheint ({@code tresorMenueOeffnen}
 * braucht einen sichtbaren Knopf), die sichtbare Breite der Statuszeile bei 900 px und der sichtbare Fokusrahmen.
 */
class HauptPanelTresorTest {

    /** Dialoge, die Start und Handlungen merken. */
    private static final class MerkDialoge implements Dialoge {
        final List<TresorHandlung> handlungen = new ArrayList<>();
        int starts;

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return false;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public void fehler(String text) {
        }

        @Override
        public void tresorStart(Tresorbedienung bedienung) {
            starts++;
        }

        @Override
        public void tresorDialog(Tresorbedienung bedienung, TresorHandlung handlung) {
            handlungen.add(handlung);
        }
    }

    private static final class Aufbau {
        final MerkDialoge dialoge = new MerkDialoge();
        final Sitzung sitzung;
        final HauptPanel panel;

        Aufbau(Tresor tresor) {
            TestZwischenablage zwischenablage = new TestZwischenablage();
            Object[] teile = edt(() -> {
                Sitzung s = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), tresor, zwischenablage, dialoge);
                HauptPanel p = new HauptPanel(s, zwischenablage, dialoge, () -> { }, synchron());
                return new Object[] {s, p};
            });
            sitzung = (Sitzung) teile[0];
            panel = (HauptPanel) teile[1];
        }

        List<String> menueNamen() {
            return edt(() -> {
                List<String> namen = new ArrayList<>();
                for (Component c : panel.tresorMenue().getComponents()) {
                    namen.add(c.getName());
                }
                return namen;
            });
        }
    }

    // ------------------------------------------------------------------------------------ Etikett

    @Test
    void etikett_zeigtDenTresorzustand() {
        assertEquals(Texte.TRESOR_KEIN, text(new Aufbau(TresorTestAufbau.keinTresor())));
        assertEquals(Texte.TRESOR_GESPERRT, text(new Aufbau(TresorTestAufbau.gesperrt())));
        assertEquals(Texte.TRESOR_ENTSPERRT, text(new Aufbau(TresorTestAufbau.entsperrtLeer())));
        assertEquals(Texte.TRESOR_NICHT_LESBAR_STATUS, text(new Aufbau(TresorTestAufbau.nichtLesbar())));
        assertEquals(Texte.TRESOR_OHNE_FORTGEFAHREN, text(new Aufbau(TresorTestAufbau.ohneTresorFortgefahren())));
    }

    private static String text(Aufbau a) {
        return edt(() -> a.panel.tresorStatusEtikett().getText());
    }

    @Test
    void etikett_folgtDerSitzung_nachTresorGeaendert() {
        Aufbau a = new Aufbau(TresorTestAufbau.gesperrt());
        assertEquals(Texte.TRESOR_GESPERRT, text(a));
        assertTrue(a.sitzung.tresorbedienung().entsperren(TresorTestAufbau.passwortA()).erfolg());
        edt(a.sitzung::tresorGeaendert);
        assertEquals(Texte.TRESOR_ENTSPERRT, text(a));
    }

    @Test
    void etikett_hatNameUndZugaenglichenNamen_keinHtml() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        edt(() -> {
            assertEquals("statusTresor", a.panel.tresorStatusEtikett().getName());
            assertEquals(Texte.NAME_TRESORSTATUS,
                    a.panel.tresorStatusEtikett().getAccessibleContext().getAccessibleName());
            assertEquals(Boolean.TRUE, a.panel.tresorStatusEtikett().getClientProperty("html.disable"));
        });
    }

    @Test
    void statuszeile_linkerTeilHatProfilTresorUndKnopfInDieserReihenfolge() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        edt(() -> {
            Container links = (Container) a.panel.komponente("statusLinks");
            assertNotNull(links);
            // Umgestellt durch eigene-begriffe T-5: Kinder von statusLinks 3 -> 5 (neu "statusBegriffe", "begriffe"
            // hinter "tresor", Plan 8.1)
            assertEquals(List.of("statusProfil", "statusTresor", "tresor", "statusBegriffe", "begriffe"),
                    List.of(links.getComponent(0).getName(), links.getComponent(1).getName(),
                            links.getComponent(2).getName(), links.getComponent(3).getName(),
                            links.getComponent(4).getName()));
            assertEquals(5, links.getComponentCount());
            assertEquals(Texte.NAME_STATUS_LINKS, ((javax.swing.JComponent) links).getAccessibleContext()
                    .getAccessibleName());
        });
    }

    // ------------------------------------------------------------------------------------ Knopf, Kuerzel

    @Test
    void knopf_inJedemZustandBedienbar_mitBeschriftungUndNamen() {
        for (Tresor tresor : List.of(TresorTestAufbau.keinTresor(), TresorTestAufbau.gesperrt(),
                TresorTestAufbau.entsperrtLeer(), TresorTestAufbau.nichtLesbar(),
                TresorTestAufbau.ohneTresorFortgefahren())) {
            Aufbau a = new Aufbau(tresor);
            edt(() -> {
                assertEquals("Tresor …", a.panel.tresorKnopf().getText());
                assertEquals(Texte.TRESOR_KNOPF, a.panel.tresorKnopf().getText());
                assertEquals("tresor", a.panel.tresorKnopf().getName());
                assertTrue(a.panel.tresorKnopf().isEnabled());
                assertEquals(Texte.NAME_TRESOR_KNOPF,
                        a.panel.tresorKnopf().getAccessibleContext().getAccessibleName());
                assertEquals(Boolean.TRUE, a.panel.tresorKnopf().getClientProperty("html.disable"));
            });
        }
    }

    @Test
    void kuerzel_altO_istGebundenUndStehtInDerBeschriftung() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        edt(() -> {
            assertEquals(KeyEvent.VK_O, a.panel.tresorKnopf().getMnemonic());
            int index = a.panel.tresorKnopf().getDisplayedMnemonicIndex();
            assertTrue(index >= 0);
            assertEquals('o', Character.toLowerCase(a.panel.tresorKnopf().getText().charAt(index)));
        });
    }

    @Test
    void tabReihenfolge_tresorKnopfIstDerLetzte_eingabeDerErste() {
        // gesperrt: "Eigene Begriffe" ist gesperrt; ohne Tresordatei ist er bedienbar und steht hinter dem Tresor-Knopf
        Aufbau a = new Aufbau(TresorTestAufbau.gesperrt());
        edt(() -> {
            Fokusreihenfolge politik = (Fokusreihenfolge) a.panel.getFocusTraversalPolicy();
            assertSame(a.panel.tresorKnopf(), politik.getLastComponent(a.panel));
            assertSame(a.panel.beendenKnopf(), politik.getComponentBefore(a.panel, a.panel.tresorKnopf()));
            assertEquals("eingabe", politik.getFirstComponent(a.panel).getName());
            assertEquals("eingabe", politik.getComponentAfter(a.panel, a.panel.tresorKnopf()).getName());
        });
    }

    // ------------------------------------------------------------------------------------ Menue

    @Test
    void menue_jeZustandNurDieErlaubtenHandlungenInFesterReihenfolge() {
        assertEquals(List.of("tresorHandlungEINRICHTEN"), new Aufbau(TresorTestAufbau.keinTresor()).menueNamen());
        assertEquals(List.of("tresorHandlungENTSPERREN", "tresorHandlungZURUECKSETZEN"),
                new Aufbau(TresorTestAufbau.gesperrt()).menueNamen());
        assertEquals(List.of("tresorHandlungPASSWORT_AENDERN", "tresorHandlungZURUECKSETZEN"),
                new Aufbau(TresorTestAufbau.entsperrtLeer()).menueNamen());
        assertEquals(List.of("tresorHandlungZURUECKSETZEN"), new Aufbau(TresorTestAufbau.nichtLesbar()).menueNamen());
        assertEquals(List.of("tresorHandlungEINRICHTEN"),
                new Aufbau(TresorTestAufbau.ohneTresorFortgefahren()).menueNamen());
    }

    @Test
    void menue_eintraegeHabenFesteTexteUndKeinHtml() {
        Aufbau a = new Aufbau(TresorTestAufbau.gesperrt());
        edt(() -> {
            JPopupMenu menue = a.panel.tresorMenue();
            assertEquals(Texte.NAME_TRESOR_MENUE, menue.getAccessibleContext().getAccessibleName());
            assertEquals(2, menue.getComponentCount());
            JMenuItem entsperren = (JMenuItem) menue.getComponent(0);
            JMenuItem zuruecksetzen = (JMenuItem) menue.getComponent(1);
            assertEquals(Texte.MENUE_ENTSPERREN, entsperren.getText());
            assertEquals(Texte.MENUE_ZURUECKSETZEN, zuruecksetzen.getText());
            for (JMenuItem eintrag : List.of(entsperren, zuruecksetzen)) {
                assertEquals(Boolean.TRUE, eintrag.getClientProperty("html.disable"));
                assertEquals(eintrag.getText(), eintrag.getAccessibleContext().getAccessibleName());
                assertFalse(eintrag.getText().contains(TresorTestAufbau.marke()));
            }
        });
    }

    @Test
    void menue_folgtDemZustandNachDemEntsperren() {
        Aufbau a = new Aufbau(TresorTestAufbau.gesperrt());
        assertEquals(List.of("tresorHandlungENTSPERREN", "tresorHandlungZURUECKSETZEN"), a.menueNamen());
        assertTrue(a.sitzung.tresorbedienung().entsperren(TresorTestAufbau.passwortA()).erfolg());
        assertEquals(List.of("tresorHandlungPASSWORT_AENDERN", "tresorHandlungZURUECKSETZEN"), a.menueNamen());
    }

    @Test
    void menueEintrag_ruftDieHandlungUeberDieSitzung() {
        Aufbau a = new Aufbau(TresorTestAufbau.entsperrtLeer());
        edt(() -> {
            JPopupMenu menue = a.panel.tresorMenue();
            ((JMenuItem) menue.getComponent(0)).doClick();
            ((JMenuItem) menue.getComponent(1)).doClick();
        });
        assertEquals(List.of(TresorHandlung.PASSWORT_AENDERN, TresorHandlung.ZURUECKSETZEN), a.dialoge.handlungen);
    }

    // ------------------------------------------------------------------ Erneute Pruefung beim Oeffnen (Plan 1.4)

    private static List<String> namen(JPopupMenu menue) {
        List<String> namen = new ArrayList<>();
        for (Component c : menue.getComponents()) {
            namen.add(c.getName());
        }
        return namen;
    }

    @Test
    void menueOeffnen_dateiVonAussenEingerichtet_zeigtDieNeuenHandlungenUndDenNeuenStatus() {
        TresorTestAufbau.Aussenwelt welt = new TresorTestAufbau.Aussenwelt(new SpeicherAblage());
        Aufbau a = new Aufbau(welt.tresor());
        assertEquals(List.of("tresorHandlungEINRICHTEN"), a.menueNamen());
        assertEquals(Texte.TRESOR_KEIN, text(a));

        welt.vonAussenEinrichten();
        List<String> neu = edt(() -> namen(a.panel.tresorMenueAktualisiert()));

        assertEquals(List.of("tresorHandlungENTSPERREN", "tresorHandlungZURUECKSETZEN"), neu);
        assertEquals(Texte.TRESOR_GESPERRT, text(a), "die Beobachter wurden benachrichtigt");
    }

    @Test
    void menueOeffnen_dateiVonAussenGeloescht_zeigtEinrichten() {
        TresorTestAufbau.Aussenwelt welt = new TresorTestAufbau.Aussenwelt(TresorTestAufbau.ablageMitTresor());
        Aufbau a = new Aufbau(welt.tresor());
        assertEquals(List.of("tresorHandlungENTSPERREN", "tresorHandlungZURUECKSETZEN"), a.menueNamen());

        welt.loeschen();
        List<String> neu = edt(() -> namen(a.panel.tresorMenueAktualisiert()));

        assertEquals(List.of("tresorHandlungEINRICHTEN"), neu);
        assertEquals(Texte.TRESOR_KEIN, text(a));
    }

    @Test
    void menueOeffnen_pruftDieDateiBeiJedemOeffnenErneut() {
        TresorTestAufbau.Aussenwelt welt = new TresorTestAufbau.Aussenwelt(TresorTestAufbau.ablageMitTresor());
        Aufbau a = new Aufbau(welt.tresor());
        int vorher = welt.lesungen();
        edt(() -> a.panel.tresorMenueAktualisiert());
        edt(() -> a.panel.tresorMenueAktualisiert());
        assertEquals(vorher + 2, welt.lesungen());
    }

    @Test
    void menueOeffnen_waehrendEinerLaufendenHandlung_liestNichtUndZeigtDenAltenStand() {
        TresorTestAufbau.Aussenwelt welt = new TresorTestAufbau.Aussenwelt(TresorTestAufbau.ablageMitTresor());
        Aufbau a = new Aufbau(welt.tresor());
        welt.loeschen();
        int vorher = welt.lesungen();
        a.sitzung.tresorbedienung().handlungBeginnt();

        List<String> waehrend = edt(() -> namen(a.panel.tresorMenueAktualisiert()));

        assertEquals(vorher, welt.lesungen(), "waehrend einer Handlung wird nicht gelesen");
        assertEquals(List.of("tresorHandlungENTSPERREN", "tresorHandlungZURUECKSETZEN"), waehrend);
        a.sitzung.tresorbedienung().handlungEndet();
        assertEquals(List.of("tresorHandlungEINRICHTEN"), edt(() -> namen(a.panel.tresorMenueAktualisiert())));
    }

    // ------------------------------------------------------------------------------------ Start

    @Test
    void tresorStart_ruftDenStartdialogDerSitzung() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        edt(a.panel::tresorStart);
        assertEquals(1, a.dialoge.starts);
    }
}
