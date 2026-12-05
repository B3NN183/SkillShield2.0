package de.skillshield.ui.swing;

import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Texte;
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
import javax.swing.AbstractAction;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;

/**
 * Die Liste "Eigene Begriffe" (eigene-begriffe T-5, Plan 1.9; AK-39 bis AK-42): die gemerkten Begriffe mit ihrer Art
 * als reiner Text (Renderer ohne HTML), die Zahl, "Entfernen …" (nur mit Auswahl; die Rückfrage mit der Vorgabe
 * "Abbrechen" stellt die {@link Begriffsliste}) und "Schließen". Ohne Begriffe zeigt die Liste den Leertext. Das Panel
 * ist ohne Fenster testbar; der modale Rahmen ist {@link BegriffDialog}. Öffnen und Schließen schreiben nichts; das
 * Panel hat keine Logik der Begriffe, es zeigt nur die {@link Quelle} und ruft ihr Entfernen.
 *
 * <p>Die Begriffe stehen nur als Text der Zeilen. Es gibt keinen {@code TransferHandler} mit Export und kein Ziehen
 * (kein Kopieren eines Begriffs in die Zwischenablage, S-2), keinen Tooltip aus dem Zeileninhalt und keinen
 * zugänglichen Namen oder Titel mit einem Begriff; {@link #toString()} nennt keinen Begriff.
 */
final class BegriffeListePanel extends JPanel {

    /** Aktionsname der Esc-Taste. */
    static final String ESC_AKTION = "skillshield-begriffe-schliessen";

    /** Was das Panel braucht: die Zeilen und das Entfernen; im Produkt die {@link Begriffsliste}. */
    interface Quelle {
        /** Die Zeilen in Anzeigereihenfolge (liest bei jedem Aufruf den aktuellen Stand). */
        List<Begriffsliste.Zeile> zeilen();

        /** Entfernt die Zeile {@code index} nach der Rückfrage; liefert die Meldung (leer, wenn nichts geschah). */
        String entfernen(int index);
    }

    /** Die Quelle des Produkts: die {@link Begriffsliste} der Sitzung. */
    static Quelle von(Begriffsliste liste) {
        Objects.requireNonNull(liste, "liste");
        return new Quelle() {
            @Override
            public List<Begriffsliste.Zeile> zeilen() {
                return liste.zeilen();
            }

            @Override
            public String entfernen(int index) {
                return liste.entfernen(index);
            }
        };
    }

    private final Quelle quelle;
    private final Runnable schliessenAktion;
    private final DefaultListModel<Begriffsliste.Zeile> modell = new DefaultListModel<>();
    private final JList<Begriffsliste.Zeile> liste;
    private final JLabel zahl = Bausteine.etikett("", "begriffeZahl");
    private final JLabel leer = Bausteine.etikett(Texte.KEINE_EIGENEN_BEGRIFFE, "begriffeLeer");
    private final JButton entfernenKnopf;
    private final JButton schliessenKnopf;

    /**
     * @param quelle   Zeilen und Entfernen
     * @param schliessen wird bei "Schließen", Esc und Schließen des Rahmens gerufen
     */
    BegriffeListePanel(Quelle quelle, Runnable schliessen) {
        super(new GridBagLayout());
        this.quelle = Objects.requireNonNull(quelle, "quelle");
        this.schliessenAktion = Objects.requireNonNull(schliessen, "schliessen");
        setName("begriffeListePanel");
        getAccessibleContext().setAccessibleName(Texte.TITEL_BEGRIFFE);

        liste = Bausteine.htmlAus(new JList<>(modell) {
            /** Nie ein Tooltip aus dem Zeileninhalt: Swing fragt sonst den Renderer. */
            @Override
            public String getToolTipText(MouseEvent e) {
                return null;
            }
        });
        liste.setName("begriffeListe");
        liste.setCellRenderer(new ZeilenText());
        liste.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        liste.setDragEnabled(false);
        liste.getAccessibleContext().setAccessibleName(Texte.NAME_BEGRIFFE_LISTE);
        Textaktionen.sperre(liste);
        liste.addListSelectionListener(e -> entfernenFreigeben());
        zahl.getAccessibleContext().setAccessibleName(Texte.NAME_BEGRIFFE_ZAHL);
        leer.getAccessibleContext().setAccessibleName(Texte.NAME_BEGRIFFE_LEER);
        entfernenKnopf = Bausteine.knopf(Texte.ENTFERNEN_KNOPF, "begriffeEntfernen", this::entfernen);
        schliessenKnopf = Bausteine.knopf(Texte.SCHLIESSEN, "begriffeSchliessen", this::schliessen);
        entfernenKnopf.getAccessibleContext().setAccessibleName(Texte.ENTFERNEN_KNOPF);
        schliessenKnopf.getAccessibleContext().setAccessibleName(Texte.SCHLIESSEN);
        zahl.setLabelFor(liste);
        aufbauen();
        escBelegen();
        neuLaden();
    }

    private void aufbauen() {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(4, 8, 4, 8);
        c.gridy = 0;
        add(zahl, c);
        c.gridy = 1;
        add(leer, c);
        c.gridy = 2;
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        add(Bausteine.scroll(liste, "begriffeScroll"), c);
        c.gridy = 3;
        c.gridwidth = 1;
        c.weightx = 1;
        c.weighty = 0;
        c.fill = GridBagConstraints.NONE;
        c.anchor = GridBagConstraints.EAST;
        c.gridx = 0;
        add(entfernenKnopf, c);
        c.gridx = 1;
        c.weightx = 0;
        add(schliessenKnopf, c);
        setPreferredSize(new Dimension(Math.max(460, getPreferredSize().width),
                Math.max(300, getPreferredSize().height)));
    }

    private void escBelegen() {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), ESC_AKTION);
        getActionMap().put(ESC_AKTION, new AbstractAction(ESC_AKTION) {
            @Override
            public void actionPerformed(ActionEvent e) {
                schliessen();
            }
        });
    }

    // ------------------------------------------------------------------------------------ Bedienung

    /** Liest die Zeilen neu aus der Quelle und zeigt Zahl oder Leertext; die Auswahl entfällt. */
    void neuLaden() {
        List<Begriffsliste.Zeile> zeilen = quelle.zeilen();
        modell.clear();
        for (Begriffsliste.Zeile zeile : zeilen) {
            modell.addElement(zeile);
        }
        zahl.setText(Texte.begriffeZahl(zeilen.size()));
        leer.setVisible(zeilen.isEmpty());
        entfernenFreigeben();
    }

    /** "Entfernen …" ist nur mit gewählter Zeile bedienbar. */
    private void entfernenFreigeben() {
        entfernenKnopf.setEnabled(liste.getSelectedIndex() >= 0);
    }

    /**
     * "Entfernen …": ruft das Entfernen der gewählten Zeile (die Rückfrage stellt die Quelle) und liest danach die
     * Liste neu. Ohne Auswahl geschieht nichts. Eine Ausnahme der Quelle wird nicht weitergegeben; die Liste wird
     * dann nur neu gelesen (keine Meldung mit Inhalt).
     */
    void entfernen() {
        int index = liste.getSelectedIndex();
        if (index < 0) {
            return;
        }
        try {
            quelle.entfernen(index);
        } catch (RuntimeException e) {
            // Die Zeile gibt es nicht mehr: nur neu lesen. Die Meldung der Ausnahme könnte einen Begriff enthalten.
            neuLaden();
            return;
        }
        neuLaden();
        liste.requestFocusInWindow();
    }

    /** "Schließen", Esc und Schließen des Rahmens. */
    void schliessen() {
        schliessenAktion.run();
    }

    /** Setzt den Fokus in die Liste, ohne Begriffe auf "Schließen". */
    void fokusAnfang() {
        if (modell.isEmpty()) {
            schliessenKnopf.requestFocusInWindow();
        } else {
            liste.requestFocusInWindow();
        }
    }

    /** Vergisst die Begriffe in Modell und Renderer (nach dem Schließen). */
    void leeren() {
        modell.clear();
        liste.setCellRenderer(new ZeilenText());
    }

    JList<Begriffsliste.Zeile> liste() {
        return liste;
    }

    JLabel zahlEtikett() {
        return zahl;
    }

    JLabel leerEtikett() {
        return leer;
    }

    JButton entfernenKnopf() {
        return entfernenKnopf;
    }

    JButton schliessenKnopf() {
        return schliessenKnopf;
    }

    /** Nur der Klassenname und die Zahl, nie ein Begriff. */
    @Override
    public String toString() {
        return "BegriffeListePanel[anzahl=" + modell.getSize() + "]";
    }

    /** Zeilendarstellung: "Begriff (Art)" als Text, nie HTML. */
    private static final class ZeilenText extends DefaultListCellRenderer {
        ZeilenText() {
            Bausteine.htmlAus(this);
        }

        @Override
        public Component getListCellRendererComponent(JList<?> liste, Object wert, int index, boolean gewaehlt,
                                                      boolean fokus) {
            String text = wert instanceof Begriffsliste.Zeile z ? z.begriff() + " (" + z.art() + ")" : "";
            return super.getListCellRendererComponent(liste, text, index, gewaehlt, fokus);
        }
    }
}
