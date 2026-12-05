package de.skillshield.ui.swing;

import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Texte;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.UIManager;

/**
 * Das Formular "Begriff merken" (eigene-begriffe T-5, Plan 1.9; AK-13, AK-14): der markierte Begriff als nicht
 * bearbeitbares Etikett ohne HTML, der Hinweis, dass er ab dem nächsten Scan in jedem Text ersetzt wird, die Liste der
 * Arten <b>ohne Vorauswahl</b> und die Knöpfe "Merken" (erst nach der Wahl bedienbar) und "Abbrechen". Esc und das
 * Schließen des Rahmens sind "Abbrechen"; der Fokus beginnt in der Liste. Das Formular ist ein {@code JPanel} und ohne
 * Fenster testbar; der modale Rahmen ist {@link BegriffDialog}. Es enthält keine Logik der Begriffe: Welche Arten
 * zur Wahl stehen und was mit der Wahl geschieht, bestimmt die Sitzung.
 *
 * <p>Der Begriff steht nur als Text des Etiketts im Formular. Er erscheint in keinem Tooltip, keinem zugänglichen
 * Namen, keiner Beschreibung, keinem Titel und keinem {@link #toString()}, und er lässt sich nicht in die
 * Zwischenablage kopieren (kein {@code TransferHandler} mit Export, kein Ziehen).
 */
final class BegriffMerkenFormular extends JPanel {

    /** Aktionsname der Esc-Taste. */
    static final String ESC_AKTION = "skillshield-begriff-merken-abbrechen";

    private final Consumer<Begriffsart> merkenAktion;
    private final Runnable abbrechenAktion;
    private final JLabel begriff;
    private final JList<Begriffsart> arten;
    private final JButton merkenKnopf;
    private final JButton abbrechenKnopf;
    private boolean erledigt;

    /**
     * @param begriffText   der markierte Begriff (nur zur Anzeige als Text)
     * @param artenZurWahl  die Arten in fester Reihenfolge
     * @param merken        wird mit der gewählten Art gerufen, wenn "Merken" gedrückt wird (der Rahmen schließt)
     * @param abbrechen     wird bei "Abbrechen", Esc und Schließen gerufen
     */
    BegriffMerkenFormular(String begriffText, List<Begriffsart> artenZurWahl, Consumer<Begriffsart> merken,
                          Runnable abbrechen) {
        super(new GridBagLayout());
        Objects.requireNonNull(begriffText, "begriff");
        Objects.requireNonNull(artenZurWahl, "arten");
        this.merkenAktion = Objects.requireNonNull(merken, "merken");
        this.abbrechenAktion = Objects.requireNonNull(abbrechen, "abbrechen");
        setName("begriffMerkenFormular");
        getAccessibleContext().setAccessibleName(Texte.TITEL_BEGRIFF_MERKEN);

        begriff = Bausteine.etikett(begriffText, "begriffMerkenBegriff");
        begriff.setTransferHandler(null);
        begriff.getAccessibleContext().setAccessibleName(Texte.NAME_BEGRIFF_IM_DIALOG);
        begriff.getAccessibleContext().setAccessibleDescription(null);

        arten = Bausteine.htmlAus(new JList<>(artenZurWahl.toArray(new Begriffsart[0])) {
            /** Nie ein Tooltip aus dem Zeileninhalt: Swing fragt sonst den Renderer. */
            @Override
            public String getToolTipText(MouseEvent e) {
                return null;
            }
        });
        arten.setName("begriffMerkenArten");
        arten.setCellRenderer(new ArtText());
        arten.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        arten.clearSelection();
        arten.getAccessibleContext().setAccessibleName(Texte.NAME_ARTEN);
        arten.setDragEnabled(false);
        Textaktionen.sperre(arten);
        arten.addListSelectionListener(e -> merkenFreigeben());
        arten.setVisibleRowCount(Math.max(3, Math.min(artenZurWahl.size(), 8)));

        merkenKnopf = Bausteine.knopf(Texte.MERKEN, "begriffMerkenHauptKnopf", this::merken);
        abbrechenKnopf = Bausteine.knopf(Texte.ABBRECHEN, "begriffMerkenGegenKnopf", this::abbrechen);
        merkenKnopf.getAccessibleContext().setAccessibleName(Texte.MERKEN);
        abbrechenKnopf.getAccessibleContext().setAccessibleName(Texte.ABBRECHEN);
        merkenKnopf.setEnabled(false);
        aufbauen();
        escBelegen();
    }

    // ------------------------------------------------------------------------------------ Aufbau

    /** Umbrechende, nicht bearbeitbare Textfläche für den festen Hinweis (nie HTML, kein Tab-Halt). */
    private static JTextArea hinweisFlaeche() {
        JTextArea flaeche = new JTextArea(Texte.HINWEIS_BEGRIFF_MERKEN, 2, 36);
        flaeche.setName("begriffMerkenHinweis");
        flaeche.setLineWrap(true);
        flaeche.setWrapStyleWord(true);
        flaeche.setEditable(false);
        flaeche.setFocusable(false);
        flaeche.setOpaque(false);
        flaeche.setBorder(null);
        Color farbe = UIManager.getColor("Label.foreground");
        if (farbe != null) {
            flaeche.setForeground(farbe);
        }
        flaeche.getAccessibleContext().setAccessibleName(Texte.NAME_HINWEIS_BEGRIFF_MERKEN);
        return flaeche;
    }

    private void aufbauen() {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(4, 8, 4, 8);
        c.gridy = 0;
        add(begriff, c);
        c.gridy = 1;
        add(hinweisFlaeche(), c);
        c.gridy = 2;
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        add(Bausteine.scroll(arten, "begriffMerkenScroll"), c);
        c.gridy = 3;
        c.gridwidth = 1;
        c.weightx = 1;
        c.weighty = 0;
        c.fill = GridBagConstraints.NONE;
        c.anchor = GridBagConstraints.EAST;
        c.gridx = 0;
        add(merkenKnopf, c);
        c.gridx = 1;
        c.weightx = 0;
        add(abbrechenKnopf, c);
        setPreferredSize(new Dimension(Math.max(420, getPreferredSize().width), getPreferredSize().height));
    }

    private void escBelegen() {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), ESC_AKTION);
        getActionMap().put(ESC_AKTION, new AbstractAction(ESC_AKTION) {
            @Override
            public void actionPerformed(ActionEvent e) {
                abbrechen();
            }
        });
    }

    // ------------------------------------------------------------------------------------ Bedienung

    /** "Merken" ist erst nach der Wahl einer Art bedienbar (keine Vorauswahl, AK-13). */
    private void merkenFreigeben() {
        merkenKnopf.setEnabled(!erledigt && arten.getSelectedValue() != null);
    }

    /** "Merken": gibt die gewählte Art weiter; ohne Wahl und nach dem Ende geschieht nichts. */
    void merken() {
        Begriffsart gewaehlt = arten.getSelectedValue();
        if (erledigt || gewaehlt == null) {
            return;
        }
        erledigt = true;
        merkenKnopf.setEnabled(false);
        merkenAktion.accept(gewaehlt);
    }

    /** "Abbrechen", Esc und Schließen des Rahmens: nichts wird gemerkt. */
    void abbrechen() {
        if (erledigt) {
            return;
        }
        erledigt = true;
        merkenKnopf.setEnabled(false);
        abbrechenAktion.run();
    }

    /** Setzt den Fokus in die Liste der Arten (Beginn der Bedienung, AK-13). */
    void fokusListe() {
        arten.requestFocusInWindow();
    }

    /** Vergisst den Begriff im Etikett (nach dem Schließen). */
    void leeren() {
        begriff.setText("");
    }

    JLabel begriffEtikett() {
        return begriff;
    }

    JList<Begriffsart> artenListe() {
        return arten;
    }

    JButton merkenKnopf() {
        return merkenKnopf;
    }

    JButton abbrechenKnopf() {
        return abbrechenKnopf;
    }

    /** Nur der Klassenname, nie der Begriff. */
    @Override
    public String toString() {
        return "BegriffMerkenFormular";
    }

    /** Zeilendarstellung der Arten: der Anzeigename als Text, nie HTML. */
    private static final class ArtText extends DefaultListCellRenderer {
        ArtText() {
            Bausteine.htmlAus(this);
        }

        @Override
        public Component getListCellRendererComponent(JList<?> liste, Object wert, int index, boolean gewaehlt,
                                                      boolean fokus) {
            return super.getListCellRendererComponent(liste, wert instanceof Begriffsart a ? a.anzeige() : "",
                    index, gewaehlt, fokus);
        }
    }
}
