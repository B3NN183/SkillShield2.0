package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.SwingAttrappen.Aufbau;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JScrollBar;
import javax.swing.JTable;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.jupiter.api.Test;

/**
 * HTML ist abgeschaltet (Sicherheitsvorgabe 3): Swing deutet Text, der mit {@code <html>} beginnt, in Beschriftungen,
 * Tabellenzellen und Listen als HTML, und {@code <img src=...>} löste einen Netzzugriff aus. Geprüft wird mit
 * Eingabe, Fundwert und KI-Antwort der Form {@code <html><img src=...>} (Adresse nur example.org): Die
 * Renderer-Komponenten haben {@code html.disable}, und es entsteht keine HTML-View.
 */
class HtmlAbschaltungTest {

    private static final String HTML = "<html><img src=\"http://example.org/bild.png\">";

    private static void sammeln(Component wurzel, List<JComponent> aus) {
        if (wurzel instanceof JComponent komponente) {
            aus.add(komponente);
        }
        if (wurzel instanceof Container container) {
            for (Component kind : container.getComponents()) {
                sammeln(kind, aus);
            }
        }
    }

    private static void keineHtmlView(JComponent komponente) {
        assertEquals(Boolean.TRUE, komponente.getClientProperty("html.disable"), komponente.getName());
        assertNull(komponente.getClientProperty(BasicHTML.propertyKey), komponente.getName());
    }

    @Test
    void fundtextUndPlatzhalterZellenOhneHtml() {
        Aufbau a = new Aufbau();
        String eingabe = HTML + " Ende";
        a.scannen(eingabe);
        edt(() -> {
            a.panel.eingabeBereich().eingabe().select(0, HTML.length());
            a.panel.markieren();
            JTable tabelle = a.panel.fundeBereich().tabelle();
            int zeile = -1;
            for (int i = 0; i < tabelle.getRowCount(); i++) {
                if (String.valueOf(tabelle.getValueAt(i, 2)).startsWith("<html>")) {
                    zeile = i;
                }
            }
            assertTrue(zeile >= 0, "ein Fundtext beginnt mit <html>");
            for (int spalte = 0; spalte < tabelle.getColumnCount(); spalte++) {
                Component zelle = tabelle.prepareRenderer(tabelle.getCellRenderer(zeile, spalte), zeile, spalte);
                if (spalte > 0) {
                    keineHtmlView((JComponent) zelle);
                }
            }
            JLabel text = (JLabel) tabelle.prepareRenderer(tabelle.getCellRenderer(zeile, 2), zeile, 2);
            assertTrue(text.getText().startsWith("<html>"), "der Text wird als Text gezeigt");
        });
    }

    @Test
    void listenzeilenOhneHtmlAuchBeiHtmlText() {
        Aufbau a = new Aufbau();
        edt(() -> {
            JList<String> liste = a.panel.antwortBereich().liste();
            liste.setListData(new String[] {HTML + "</html>", "[[X_1]] an Position 1: unbekannt"});
            for (int i = 0; i < 2; i++) {
                Component zelle = liste.getCellRenderer()
                        .getListCellRendererComponent(liste, liste.getModel().getElementAt(i), i, false, false);
                keineHtmlView((JComponent) zelle);
            }
        });
    }

    @Test
    void kiAntwortMitHtmlLandetNurAlsTextImErgebnis() {
        Aufbau a = new Aufbau();
        a.scannen("Mail mustermann@example.org");
        edt(() -> {
            a.panel.fuerKiKopieren();
            a.panel.antwortBereich().antwort().setText(HTML + " [[EMAIL_1]]");
            a.panel.zurueckuebersetzen();
            assertEquals(HTML + " mustermann@example.org", a.panel.antwortBereich().ergebnis().getText());
            JList<String> liste = a.panel.antwortBereich().liste();
            for (int i = 0; i < liste.getModel().getSize(); i++) {
                keineHtmlView((JComponent) liste.getCellRenderer().getListCellRendererComponent(
                        liste, liste.getModel().getElementAt(i), i, false, false));
            }
        });
    }

    @Test
    void jedeEtikettUndSchaltflaecheHatHtmlAbgeschaltetUndKeinEditorPaneIstDa() {
        Aufbau a = new Aufbau();
        List<JComponent> alle = new ArrayList<>();
        edt(() -> sammeln(a.panel, alle));
        int geprueft = 0;
        for (JComponent c : alle) {
            if ((c instanceof JLabel || c instanceof JButton || c instanceof JList)
                    && !(c.getParent() instanceof JScrollBar)) {
                keineHtmlView(c);
                geprueft++;
            }
            assertFalse(c instanceof JEditorPane, c.getName());
        }
        assertTrue(geprueft >= 12, "zu wenige Komponenten geprüft: " + geprueft);
    }

    @Test
    void renderMitHtmlEingabeInDerStatusleisteBleibtText() {
        // Die Statusleiste zeigt nur feste Texte; selbst ein erzwungener HTML-Text würde nicht gedeutet.
        Aufbau a = new Aufbau();
        edt(() -> {
            JLabel meldung = (JLabel) a.panel.komponente("statusMeldung");
            meldung.setText(HTML);
            assertNull(meldung.getClientProperty(BasicHTML.propertyKey));
        });
    }

    @Test
    void dialogtexteSindFesteTexteOhneHtml() {
        for (Rueckfrage frage : Rueckfrage.values()) {
            assertFalse(frage.text().contains("<"), frage.name());
        }
    }

    // ---- profil-grundlage T-6 (AK-50, AK-51): Anzeigename als reiner Text

    @Test
    void anzeigenameMitHtmlWirdInDerFundtabelleNurAlsTextGezeigt() {
        de.skillshield.core.model.Finding programm = de.skillshield.core.model.Finding.manual(
                de.skillshield.core.model.FindingType.TEXT, "x", 0, 1);
        de.skillshield.core.model.Finding profilFund = new de.skillshield.core.model.Finding(
                new de.skillshield.core.model.FindingType("PROGRAMM"), "x", 0, 1, 0.95, "profil-wort");
        String anzeigename = HTML + "</html>";

        String beschriftung = de.skillshield.ui.logik.Beschriftungen.typ(profilFund,
                java.util.Map.of("PROGRAMM", anzeigename));

        assertEquals(anzeigename, beschriftung, "der Name wird unveraendert durchgereicht");
        assertEquals("Manuell", de.skillshield.ui.logik.Beschriftungen.typ(programm,
                java.util.Map.of("TEXT", anzeigename)), "eingebaute Beschriftung geht vor");
        edt(() -> {
            JTable tabelle = new JTable(1, 2);
            Component zelle = new Bausteine.TabellenText().getTableCellRendererComponent(tabelle, beschriftung,
                    false, false, 0, 1);
            keineHtmlView((JComponent) zelle);
            assertEquals(anzeigename, ((JLabel) zelle).getText(), "der Text wird als Text gezeigt");
        });
    }

    @Test
    void profilEtikettUndKnopfHabenHtmlAbgeschaltet() {
        ProfilAufbau a = new ProfilAufbau(de.skillshield.ui.ProfilTestdaten.fehlerhaft(1));
        edt(() -> {
            keineHtmlView((JComponent) a.panel.komponente("statusProfil"));
            keineHtmlView(a.panel.profilfehlerKnopf());
            assertNull(a.panel.profilfehlerKnopf().createToolTip().getClientProperty(BasicHTML.propertyKey));
            assertEquals(Boolean.TRUE, a.panel.profilfehlerKnopf().createToolTip().getClientProperty("html.disable"));
        });
    }

    // ---- tresor-grundlage T-6: Tresor-Etikett, -Knopf, -Menue und -Formular ohne HTML

    @Test
    void tresorEtikettKnopfMenueUndFormularHabenHtmlAbgeschaltet() {
        Aufbau a = new Aufbau();
        edt(() -> {
            keineHtmlView((JComponent) a.panel.komponente("statusTresor"));
            keineHtmlView(a.panel.tresorKnopf());
            for (Component eintrag : a.panel.tresorMenue().getComponents()) {
                keineHtmlView((JComponent) eintrag);
            }
        });
        for (TresorFormular.Art art : TresorFormular.Art.values()) {
            TresorFormular formular = edt(() -> new TresorFormular(art,
                    new de.skillshield.ui.logik.Tresorbedienung(de.skillshield.vault.Tresor.ohneDatei()),
                    Texte.ABBRECHEN, TresorFormular.imHintergrund(), () -> { }, () -> { }));
            List<JComponent> alle = new ArrayList<>();
            edt(() -> sammeln(formular, alle));
            int geprueft = 0;
            for (JComponent c : alle) {
                assertFalse(c instanceof JEditorPane, c.getName());
                if (c instanceof JLabel || c instanceof JButton) {
                    keineHtmlView(c);
                    geprueft++;
                }
            }
            assertTrue(geprueft >= 3, "zu wenige Komponenten geprueft: " + geprueft);
        }
    }

    /** Ein Text mit {@code <html>} am Anfang bekommt bei Knopf und Menueeintrag keine HTML-Ansicht (Haertung T-6). */
    @Test
    void knopfUndMenueeintragMitHtmlTextBekommenKeineHtmlAnsicht() {
        edt(() -> {
            JButton knopf = Bausteine.knopf(HTML + "</html>", "probe", () -> { });
            keineHtmlView(knopf);
            assertEquals(HTML + "</html>", knopf.getText(), "der Text bleibt Text");
            assertEquals("probe", knopf.getName());

            javax.swing.JMenuItem eintrag = Bausteine.menueeintrag(HTML + "</html>");
            keineHtmlView(eintrag);
            assertEquals(HTML + "</html>", eintrag.getText(), "der Text bleibt Text");

            JButton fest = Bausteine.knopf("Tresor …", "fest", () -> { });
            assertEquals("Tresor …", fest.getText());
            fest.setMnemonic('O');
            assertEquals('O', fest.getMnemonic());
            assertNull(knopf.createToolTip().getClientProperty(BasicHTML.propertyKey));
            assertEquals(Boolean.TRUE, knopf.createToolTip().getClientProperty("html.disable"));
        });
    }

    @Test
    void tresorFormularZeigtMeldungenNurAlsText() {
        edt(() -> {
            TresorFormular formular = new TresorFormular(TresorFormular.Art.ENTSPERREN,
                    new de.skillshield.ui.logik.Tresorbedienung(de.skillshield.vault.Tresor.ohneDatei()),
                    Texte.ABBRECHEN, TresorFormular.imHintergrund(), () -> { }, () -> { });
            keineHtmlView(formular.gegenKnopf());
            keineHtmlView(formular.wartenEtikett());
            assertNull(formular.meldungFlaeche().getClientProperty(BasicHTML.propertyKey));
            assertNull(formular.hinweisFlaeche().getClientProperty(BasicHTML.propertyKey));
        });
    }
}
