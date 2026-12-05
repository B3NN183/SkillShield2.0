package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.alleKomponenten;
import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.BegriffeSwingAufbau.Aufbau;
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
 * Die Liste "Eigene Begriffe" ohne Fenster (eigene-begriffe T-5; AK-39, AK-40, AK-41, AK-42): reiner Text (auch fuer
 * {@code <b>x</b>} ueber ein direkt gebautes Modell, P-8), kein {@code TransferHandler} mit Export, "Entfernen ..."
 * nur mit Auswahl, Rueckfrage, Zahl, Leertext. Die Rueckfrage selbst und das Schreiben liegen in der
 * {@link Begriffsliste} (T-4); hier wird gezeigt, dass das Panel sie ruft und danach neu liest.
 */
class BegriffeListePanelTest {

    private static final String HTML = "<html><img src=\"http://example.org/bild.png\">";

    /** Eine Quelle im Speicher: feste Zeilen, zaehlt Aufrufe, entfernt wirklich. */
    private static final class TestQuelle implements BegriffeListePanel.Quelle {
        final List<Begriffsliste.Zeile> zeilen = new ArrayList<>();
        final List<Integer> entfernt = new ArrayList<>();
        int lesungen;
        boolean wirft;
        boolean bestaetigt = true;

        TestQuelle(String... begriffe) {
            for (String b : begriffe) {
                zeilen.add(new Begriffsliste.Zeile(b, "Programm"));
            }
        }

        @Override
        public List<Begriffsliste.Zeile> zeilen() {
            lesungen++;
            return List.copyOf(zeilen);
        }

        @Override
        public String entfernen(int index) {
            if (wirft) {
                throw new IndexOutOfBoundsException("Index 7");
            }
            if (!bestaetigt) {
                return "";
            }
            entfernt.add(index);
            zeilen.remove(index);
            return "entfernt";
        }
    }

    private static BegriffeListePanel panel(TestQuelle quelle, int[] geschlossen) {
        return edt(() -> new BegriffeListePanel(quelle, () -> geschlossen[0]++));
    }

    private static void keinHtml(JComponent c) {
        assertEquals(Boolean.TRUE, c.getClientProperty("html.disable"), c.getName());
        assertNull(c.getClientProperty(BasicHTML.propertyKey), c.getName());
    }

    // ------------------------------------------------------------------------------------ Darstellung

    @Test
    void zeilenZeigenBegriffUndArtAlsText_auchBeiHtmlAehnlichenBegriffen() {
        TestQuelle quelle = new TestQuelle("<b>x</b>", HTML + "</html>", "ArvisPro");
        BegriffeListePanel p = panel(quelle, new int[1]);
        edt(() -> {
            JList<Begriffsliste.Zeile> liste = p.liste();
            assertEquals(3, liste.getModel().getSize());
            for (int i = 0; i < 3; i++) {
                Component zelle = liste.getCellRenderer().getListCellRendererComponent(liste,
                        liste.getModel().getElementAt(i), i, false, false);
                keinHtml((JComponent) zelle);
                String erwartet = quelle.zeilen.get(i).begriff() + " (Programm)";
                assertTrue(((JLabel) zelle).getText().equals(erwartet), "Zeile " + i + " als Text");
            }
            keinHtml(liste);
            assertNull(liste.getToolTipText(null), "nie ein Tooltip aus dem Zeileninhalt");
        });
    }

    @Test
    void zahlUndLeertext() {
        BegriffeListePanel voll = panel(new TestQuelle("ArvisPro", "Kupferlotse7"), new int[1]);
        BegriffeListePanel leer = panel(new TestQuelle(), new int[1]);
        edt(() -> {
            assertEquals(Texte.begriffeZahl(2), voll.zahlEtikett().getText());
            assertFalse(voll.leerEtikett().isVisible(), "mit Begriffen kein Leertext");
            assertEquals(Texte.begriffeZahl(0), leer.zahlEtikett().getText());
            assertTrue(leer.leerEtikett().isVisible());
            assertEquals(Texte.KEINE_EIGENEN_BEGRIFFE, leer.leerEtikett().getText());
            assertEquals(0, leer.liste().getModel().getSize());
            assertFalse(leer.entfernenKnopf().isEnabled());
            keinHtml(voll.zahlEtikett());
            keinHtml(leer.leerEtikett());
        });
    }

    // ------------------------------------------------------------------------------------ Kopieren

    @Test
    void keinTransferHandlerMitExport_keinZiehen_keinKopierenInDieZwischenablage() {
        BegriffeListePanel p = panel(new TestQuelle("ArvisPro"), new int[1]);
        edt(() -> {
            JList<Begriffsliste.Zeile> liste = p.liste();
            TransferHandler uebertragung = liste.getTransferHandler();
            assertNotNull(uebertragung);
            assertEquals(TransferHandler.NONE, uebertragung.getSourceActions(liste));
            assertFalse(liste.getDragEnabled());
            liste.setSelectedIndex(0);
            Clipboard probe = new Clipboard("probe");
            uebertragung.exportToClipboard(liste, probe, TransferHandler.COPY);
            uebertragung.exportToClipboard(liste, probe, TransferHandler.MOVE);
            for (String name : Textaktionen.KOPIEREN) {
                liste.getActionMap().get(name).actionPerformed(new ActionEvent(liste, ActionEvent.ACTION_PERFORMED,
                        name));
            }
            for (String name : Textaktionen.AUSSCHNEIDEN) {
                liste.getActionMap().get(name).actionPerformed(new ActionEvent(liste, ActionEvent.ACTION_PERFORMED,
                        name));
            }
            assertNull(probe.getContents(null), "es wurde nichts abgelegt");
            assertEquals(1, liste.getModel().getSize(), "Ausschneiden entfernt nichts");
        });
    }

    // ------------------------------------------------------------------------------------ Entfernen

    @Test
    void entfernenIstNurMitAuswahlBedienbar() {
        TestQuelle quelle = new TestQuelle("ArvisPro", "Kupferlotse7");
        BegriffeListePanel p = panel(quelle, new int[1]);
        edt(() -> {
            assertFalse(p.entfernenKnopf().isEnabled(), "ohne Auswahl gesperrt");
            p.entfernen();
            assertEquals(List.of(), quelle.entfernt, "ohne Auswahl wird nichts entfernt");
            p.liste().setSelectedIndex(1);
            assertTrue(p.entfernenKnopf().isEnabled());
            p.liste().clearSelection();
            assertFalse(p.entfernenKnopf().isEnabled());
            assertEquals("Entfernen …", p.entfernenKnopf().getText());
        });
    }

    @Test
    void entfernenRuftDieQuelleUndLiestDanachNeu_dieZahlSinkt() {
        TestQuelle quelle = new TestQuelle("ArvisPro", "Kupferlotse7");
        BegriffeListePanel p = panel(quelle, new int[1]);
        edt(() -> {
            int vorher = quelle.lesungen;
            p.liste().setSelectedIndex(0);
            p.entfernenKnopf().doClick();
            assertEquals(List.of(0), quelle.entfernt);
            assertEquals(vorher + 1, quelle.lesungen, "danach wird neu gelesen");
            assertEquals(1, p.liste().getModel().getSize());
            assertEquals(Texte.begriffeZahl(1), p.zahlEtikett().getText());
            assertEquals(-1, p.liste().getSelectedIndex(), "die Auswahl entfaellt");
            assertFalse(p.entfernenKnopf().isEnabled());
        });
    }

    @Test
    void wirdNichtBestaetigt_bleibtDieListeUnveraendert() {
        TestQuelle quelle = new TestQuelle("ArvisPro", "Kupferlotse7");
        quelle.bestaetigt = false;
        BegriffeListePanel p = panel(quelle, new int[1]);
        edt(() -> {
            p.liste().setSelectedIndex(0);
            p.entfernenKnopf().doClick();
            assertEquals(2, p.liste().getModel().getSize());
            assertEquals(Texte.begriffeZahl(2), p.zahlEtikett().getText());
        });
    }

    @Test
    void eineAusnahmeDerQuelleWirdNichtWeitergegeben_dieListeWirdNeuGelesen() {
        TestQuelle quelle = new TestQuelle("ArvisPro");
        quelle.wirft = true;
        BegriffeListePanel p = panel(quelle, new int[1]);
        edt(() -> {
            int vorher = quelle.lesungen;
            p.liste().setSelectedIndex(0);
            p.entfernen();
            assertEquals(vorher + 1, quelle.lesungen);
            assertEquals(1, p.liste().getModel().getSize());
        });
    }

    /** Mit der echten {@link Begriffsliste} der Sitzung: Rueckfrage, Zahl, Schreiben, Meldung (AK-40, AK-41). */
    @Test
    void mitDerEchtenBegriffslisteDerSitzung_fragtErstUndEntferntNurNachBestaetigung() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        Begriffsliste liste = a.liste();
        assertNotNull(liste, "die Sitzung hat den Dialog angefordert");
        BegriffeListePanel p = edt(() -> new BegriffeListePanel(BegriffeListePanel.von(liste), () -> { }));
        edt(() -> {
            assertEquals(2, p.liste().getModel().getSize());
            assertEquals(Texte.begriffeZahl(2), p.zahlEtikett().getText());
            p.liste().setSelectedIndex(0);
            a.dialoge.entfernenBestaetigt = false;
            p.entfernenKnopf().doClick();
            assertEquals(1, a.dialoge.entfernenFragen, "die Rueckfrage wird gestellt");
            assertEquals(2, p.liste().getModel().getSize(), "Abbrechen: nichts entfernt");
            assertEquals(2, a.sitzung.begriffsbedienung().anzahl());

            p.liste().setSelectedIndex(0);
            a.dialoge.entfernenBestaetigt = true;
            p.entfernenKnopf().doClick();
            assertEquals(2, a.dialoge.entfernenFragen);
            assertEquals(1, p.liste().getModel().getSize());
            assertEquals(Texte.begriffeZahl(1), p.zahlEtikett().getText());
            assertEquals(1, a.sitzung.begriffsbedienung().anzahl());
            assertEquals(Texte.BEGRIFF_ENTFERNT, a.sitzung.statusleiste().meldung());
        });
    }

    // ------------------------------------------------------------------------------------ Schliessen, Namen

    @Test
    void schliessenKnopfUndEsc_schliessen_ohneZuSchreiben() {
        TestQuelle quelle = new TestQuelle("ArvisPro");
        int[] geschlossen = new int[1];
        BegriffeListePanel p = panel(quelle, geschlossen);
        edt(() -> {
            p.schliessenKnopf().doClick();
            assertEquals(1, geschlossen[0]);
            Object name = p.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                    .get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
            assertNotNull(name, "Esc ist im Fenster gebunden");
            p.getActionMap().get(name).actionPerformed(new ActionEvent(p, ActionEvent.ACTION_PERFORMED, "esc"));
            assertEquals(2, geschlossen[0]);
            assertEquals(List.of(), quelle.entfernt, "Oeffnen und Schliessen schreiben nichts");
            assertEquals("Schließen", p.schliessenKnopf().getText());
        });
    }

    @Test
    void zugaenglicheNamenTooltipsUndToStringNennenNieEinenBegriff() {
        String marke = EigeneBegriffeTestdaten.MARKE;
        BegriffeListePanel p = panel(new TestQuelle(marke), new int[1]);
        edt(() -> {
            assertEquals(Texte.TITEL_BEGRIFFE, p.getAccessibleContext().getAccessibleName());
            assertEquals(Texte.NAME_BEGRIFFE_LISTE, p.liste().getAccessibleContext().getAccessibleName());
            assertEquals(Texte.NAME_BEGRIFFE_ZAHL, p.zahlEtikett().getAccessibleContext().getAccessibleName());
            assertEquals(Texte.NAME_BEGRIFFE_LEER, p.leerEtikett().getAccessibleContext().getAccessibleName());
            for (Component k : alleKomponenten(p)) {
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
            assertFalse(p.toString().contains(marke), "toString");
            assertFalse(p.liste().getModel().getElementAt(0).toString().contains(marke), "Zeile.toString");
            assertEquals("BegriffeListePanel[anzahl=1]", p.toString());
        });
    }

    @Test
    void jedeEtikettSchaltflaecheUndListeHatHtmlAbgeschaltet() {
        BegriffeListePanel p = panel(new TestQuelle(HTML + "</html>"), new int[1]);
        edt(() -> {
            int geprueft = 0;
            for (Component k : alleKomponenten(p)) {
                assertFalse(k instanceof javax.swing.JEditorPane, k.getName());
                if ((k instanceof JLabel || k instanceof javax.swing.JButton || k instanceof JList<?>)
                        && !SwingAttrappen.istRollbalkenTeil(k)) {
                    keinHtml((JComponent) k);
                    // der Renderer der Liste haengt erst nach dem ersten Zeichnen im Baum
                    geprueft += "List.cellRenderer".equals(k.getName()) ? 0 : 1;
                }
            }
            assertEquals(5, geprueft, "Zahl, Leertext, Liste, Entfernen, Schliessen");
        });
    }

    @Test
    void leerenVergisstDieBegriffe() {
        BegriffeListePanel p = panel(new TestQuelle("ArvisPro"), new int[1]);
        edt(() -> {
            p.leeren();
            assertEquals(0, p.liste().getModel().getSize());
            p.fokusAnfang();
        });
    }
}
