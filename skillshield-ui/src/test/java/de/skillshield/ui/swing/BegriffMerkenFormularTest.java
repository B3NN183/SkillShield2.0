package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.alleKomponenten;
import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Texte;
import java.awt.Component;
import java.awt.datatransfer.Clipboard;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.KeyStroke;
import javax.swing.TransferHandler;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.jupiter.api.Test;

/**
 * Das Formular "Begriff merken" ohne Fenster (eigene-begriffe T-5; AK-13, AK-14, AK-48): keine Vorauswahl, "Merken"
 * erst nach der Wahl, Esc und Schliessen sind Abbrechen, zugaengliche Namen ohne den Begriff, HTML aus, kein Kopieren.
 * Nur am Fenster pruefbar (siehe {@code BegriffDialogTest}): dass der Fokus in der Liste beginnt und dass der Dialog
 * modal ueber dem Hauptfenster erscheint.
 */
class BegriffMerkenFormularTest {

    private static final String HTML = "<html><img src=\"http://example.org/bild.png\">";
    private static final List<Begriffsart> ARTEN = Begriffsart.zurWahl(ProfilZustand.keinProfil());

    /** Merkt, was das Formular meldet. */
    private static final class Ergebnis {
        final List<Begriffsart> gemerkt = new ArrayList<>();
        int abgebrochen;
    }

    private static BegriffMerkenFormular formular(String begriff, List<Begriffsart> arten, Ergebnis e) {
        return edt(() -> new BegriffMerkenFormular(begriff, arten, e.gemerkt::add, () -> e.abgebrochen++));
    }

    private static void sperreOderKeinHtml(JComponent c) {
        assertEquals(Boolean.TRUE, c.getClientProperty("html.disable"), c.getName());
        assertNull(c.getClientProperty(BasicHTML.propertyKey), c.getName());
    }

    // ------------------------------------------------------------------------------------ Wahl

    @Test
    void keineVorauswahl_unddieFuenfFestenArtenInFesterReihenfolge() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, ARTEN, e);
        edt(() -> {
            assertEquals(-1, f.artenListe().getSelectedIndex(), "keine Vorauswahl");
            assertNull(f.artenListe().getSelectedValue());
            assertEquals(5, f.artenListe().getModel().getSize());
            List<String> anzeigen = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                anzeigen.add(f.artenListe().getModel().getElementAt(i).anzeige());
            }
            assertEquals(List.of("Programm", "Server", "Konto", "Projekt", "Sonstiger Begriff"), anzeigen);
        });
    }

    @Test
    void merkenIstErstNachDerWahlBedienbar_undGibtDieGewaehlteArtWeiter() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, ARTEN, e);
        edt(() -> {
            assertFalse(f.merkenKnopf().isEnabled(), "ohne Wahl gesperrt");
            f.merken();
            assertEquals(0, e.gemerkt.size(), "ohne Wahl wird nichts gemerkt");
            f.artenListe().setSelectedIndex(2);
            assertTrue(f.merkenKnopf().isEnabled());
            f.artenListe().clearSelection();
            assertFalse(f.merkenKnopf().isEnabled(), "ohne Wahl wieder gesperrt");
            f.artenListe().setSelectedIndex(2);
            f.merkenKnopf().doClick();
            assertEquals(1, e.gemerkt.size());
            assertTrue(e.gemerkt.get(0).equals(ARTEN.get(2)), "die gewaehlte Art wird weitergegeben");
            assertEquals(0, e.abgebrochen);
            f.merken();
            f.abbrechen();
            assertEquals(1, e.gemerkt.size(), "nach dem Ende geschieht nichts mehr");
            assertEquals(0, e.abgebrochen);
            assertFalse(f.merkenKnopf().isEnabled());
        });
    }

    @Test
    void abbrechenKnopf_istAbbrechen_undNichtsWirdGemerkt() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, ARTEN, e);
        edt(() -> {
            f.artenListe().setSelectedIndex(0);
            f.abbrechenKnopf().doClick();
            assertEquals(1, e.abgebrochen);
            assertEquals(0, e.gemerkt.size());
            assertEquals("Abbrechen", f.abbrechenKnopf().getText());
            assertEquals("Merken", f.merkenKnopf().getText());
        });
    }

    @Test
    void esc_istAbbrechen_auchMitGewaehlterArt() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, ARTEN, e);
        edt(() -> {
            Object name = f.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                    .get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
            assertNotNull(name, "Esc ist im Fenster gebunden");
            f.artenListe().setSelectedIndex(1);
            f.getActionMap().get(name).actionPerformed(new ActionEvent(f, ActionEvent.ACTION_PERFORMED, "esc"));
            assertEquals(1, e.abgebrochen);
            assertEquals(0, e.gemerkt.size());
        });
    }

    @Test
    void schliessenDesRahmens_istAbbrechen_underNurEinmal() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, ARTEN, e);
        edt(() -> {
            f.abbrechen();
            f.abbrechen();
        });
        assertEquals(1, e.abgebrochen);
    }

    @Test
    void mitAdminProfil_stehenDieArtenDesProfilsDahinter() {
        Ergebnis e = new Ergebnis();
        List<Begriffsart> arten = new ArrayList<>(ARTEN);
        arten.add(new Begriffsart("ROLLE", "Rolle"));
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, arten, e);
        edt(() -> {
            assertEquals(6, f.artenListe().getModel().getSize());
            assertEquals("Rolle", f.artenListe().getModel().getElementAt(5).anzeige());
            assertEquals(-1, f.artenListe().getSelectedIndex());
        });
    }

    // ------------------------------------------------------------------------------------ Darstellung

    @Test
    void derBegriffStehtAlsReinerText_auchWennErWieHtmlAussieht() {
        for (String begriff : List.of("<b>x</b>", HTML + "</html>")) {
            Ergebnis e = new Ergebnis();
            BegriffMerkenFormular f = formular(begriff, ARTEN, e);
            edt(() -> {
                JLabel etikett = f.begriffEtikett();
                assertTrue(etikett.getText().equals(begriff), "der Begriff wird als Text gezeigt");
                sperreOderKeinHtml(etikett);
                assertNull(etikett.getToolTipText());
                assertNull(etikett.createToolTip().getClientProperty(BasicHTML.propertyKey));
                assertEquals(Boolean.TRUE, etikett.createToolTip().getClientProperty("html.disable"));
            });
        }
    }

    @Test
    void dieArtenWerdenAlsTextGezeigt_auchWennDerAnzeigenameWieHtmlAussieht() {
        Ergebnis e = new Ergebnis();
        List<Begriffsart> arten = List.of(new Begriffsart("ROLLE", HTML + "</html>"));
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, arten, e);
        edt(() -> {
            JList<Begriffsart> liste = f.artenListe();
            Component zelle = liste.getCellRenderer().getListCellRendererComponent(liste,
                    liste.getModel().getElementAt(0), 0, false, false);
            sperreOderKeinHtml((JComponent) zelle);
            assertTrue(((JLabel) zelle).getText().equals(HTML + "</html>"), "der Name wird als Text gezeigt");
            sperreOderKeinHtml(liste);
            assertNull(liste.getToolTipText(null), "nie ein Tooltip aus dem Zeileninhalt");
        });
    }

    @Test
    void jedeEtikettUndSchaltflaecheHatHtmlAbgeschaltet() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(HTML + "</html>", ARTEN, e);
        edt(() -> {
            List<String> geprueft = new ArrayList<>();
            for (Component k : alleKomponenten(f)) {
                assertFalse(k instanceof javax.swing.JEditorPane, k.getName());
                if ((k instanceof JLabel || k instanceof javax.swing.JButton)
                        && !SwingAttrappen.istRollbalkenTeil(k)) {
                    sperreOderKeinHtml((JComponent) k);
                    geprueft.add(k.getName());
                }
            }
            assertEquals(List.of("begriffMerkenBegriff", "List.cellRenderer", "begriffMerkenHauptKnopf",
                    "begriffMerkenGegenKnopf"), geprueft, "Begriff, Renderer der Arten, Merken, Abbrechen");
        });
    }

    // ------------------------------------------------------------------------------------ Namen

    @Test
    void zugaenglicheNamenBeschreibungenUndTooltipsNennenNieDenBegriff() {
        String marke = EigeneBegriffeTestdaten.MARKE;
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(marke, ARTEN, e);
        edt(() -> {
            assertEquals(Texte.TITEL_BEGRIFF_MERKEN, f.getAccessibleContext().getAccessibleName());
            assertEquals(Texte.NAME_BEGRIFF_IM_DIALOG, f.begriffEtikett().getAccessibleContext().getAccessibleName());
            assertNull(f.begriffEtikett().getAccessibleContext().getAccessibleDescription());
            assertEquals(Texte.NAME_ARTEN, f.artenListe().getAccessibleContext().getAccessibleName());
            assertEquals(Texte.MERKEN, f.merkenKnopf().getAccessibleContext().getAccessibleName());
            assertEquals(Texte.ABBRECHEN, f.abbrechenKnopf().getAccessibleContext().getAccessibleName());
            for (Component k : alleKomponenten(f)) {
                if (k instanceof JComponent c) {
                    String name = c.getAccessibleContext().getAccessibleName();
                    String beschreibung = c.getAccessibleContext().getAccessibleDescription();
                    assertFalse(c.getName() != null && c.getName().contains(marke), "Komponentenname");
                    assertFalse(name != null && name.contains(marke), c.getName() + ": zugaenglicher Name");
                    assertFalse(beschreibung != null && beschreibung.contains(marke), c.getName() + ": Beschreibung");
                    assertFalse(c.getToolTipText() != null && c.getToolTipText().contains(marke),
                            c.getName() + ": Tooltip");
                }
            }
            assertFalse(f.toString().contains(marke), "toString");
            assertFalse(f.artenListe().getModel().getElementAt(0).toString().contains(marke));
        });
    }

    @Test
    void derHinweisSagtDassDerBegriffAbDemNaechstenScanInJedemTextErsetztWird() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, ARTEN, e);
        edt(() -> {
            javax.swing.JTextArea hinweis = null;
            for (Component k : alleKomponenten(f)) {
                if (k instanceof javax.swing.JTextArea flaeche && "begriffMerkenHinweis".equals(k.getName())) {
                    hinweis = flaeche;
                }
            }
            assertNotNull(hinweis, "der Hinweis ist da");
            assertEquals(Texte.HINWEIS_BEGRIFF_MERKEN, hinweis.getText());
            assertFalse(hinweis.isEditable());
            assertFalse(hinweis.isFocusable(), "kein Tab-Halt");
            assertEquals(Texte.NAME_HINWEIS_BEGRIFF_MERKEN, hinweis.getAccessibleContext().getAccessibleName());
        });
    }

    // ------------------------------------------------------------------------------------ Kopieren

    @Test
    void derBegriffLaesstSichNichtInDieZwischenablageKopieren() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, ARTEN, e);
        edt(() -> {
            assertNull(f.begriffEtikett().getTransferHandler(), "das Etikett hat keine Uebertragung");
            JList<Begriffsart> liste = f.artenListe();
            TransferHandler uebertragung = liste.getTransferHandler();
            assertNotNull(uebertragung);
            assertEquals(TransferHandler.NONE, uebertragung.getSourceActions(liste), "nichts darf gezogen werden");
            assertFalse(liste.getDragEnabled());
            Clipboard probe = new Clipboard("probe");
            uebertragung.exportToClipboard(liste, probe, TransferHandler.COPY);
            liste.setSelectedIndex(0);
            uebertragung.exportToClipboard(liste, probe, TransferHandler.COPY);
            for (String kopieren : Textaktionen.KOPIEREN) {
                liste.getActionMap().get(kopieren).actionPerformed(
                        new ActionEvent(liste, ActionEvent.ACTION_PERFORMED, kopieren));
            }
            assertNull(probe.getContents(null), "es wurde nichts abgelegt");
        });
    }

    @Test
    void dieListeKannDenFokusBekommen_undLeerenVergisstDenBegriff() {
        Ergebnis e = new Ergebnis();
        BegriffMerkenFormular f = formular(EigeneBegriffeTestdaten.MARKE, ARTEN, e);
        edt(() -> {
            assertTrue(f.artenListe().isFocusable());
            assertTrue(f.abbrechenKnopf().isFocusable());
            f.fokusListe();
            f.leeren();
            assertEquals("", f.begriffEtikett().getText(), "nach dem Schliessen vergessen");
        });
    }
}
