package de.skillshield.ui.swing;

import de.skillshield.ui.logik.Bedienzustand;
import de.skillshield.ui.logik.Funktion;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToolTip;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Kleine Bausteine der Bereiche. Jede Komponente, die Text anzeigt, bekommt {@code html.disable}: Swing deutet Text,
 * der mit {@code <html>} beginnt, sonst als HTML, und {@code <img src=...>} löste einen Netzzugriff aus
 * (Sicherheitsvorgabe 3). Festtexte der Oberfläche sind betroffen, damit keine Ausnahme vergessen wird.
 */
final class Bausteine {

    /** Schlüssel der Client-Property, mit der Swing die HTML-Deutung für eine Komponente abschaltet. */
    static final String HTML_AUS = "html.disable";

    private Bausteine() {
    }

    /** Schaltet die HTML-Deutung der Komponente ab. */
    static <T extends JComponent> T htmlAus(T komponente) {
        komponente.putClientProperty(HTML_AUS, Boolean.TRUE);
        return komponente;
    }

    /**
     * Etikett, deren Text und Tooltip nie als HTML gedeutet werden. Das Etikett wird leer angelegt,
     * {@code html.disable} gesetzt und erst dann der Text: Der Konstruktor mit Text legt die HTML-Ansicht sonst
     * vor dem Abschalten an.
     */
    static JLabel etikett(String text, String name) {
        JLabel etikett = htmlAus(new Etikett());
        etikett.setText(text);
        etikett.setName(name);
        return etikett;
    }

    /** Schaltfläche; wie {@link #etikett}: leer anlegen, HTML abschalten, erst dann den Text setzen. */
    static JButton knopf(String text, String name, Runnable aktion) {
        JButton knopf = htmlAus(new Knopf());
        knopf.setText(text);
        knopf.setName(name);
        knopf.addActionListener(e -> aktion.run());
        return knopf;
    }

    /**
     * Setzt Sperrgrund als Tooltip und als zugängliche Beschreibung, wenn die Funktion gesperrt ist, sonst beides
     * zurück (AK-48). Der Grund ist immer ein fester Text aus {@code Texte}, nie Anwenderinhalt.
     */
    static void sperrgrund(JComponent komponente, Bedienzustand zustand, Funktion funktion) {
        String grund = zustand.istAktiv(funktion) ? null : zustand.sperrgrund().get(funktion);
        komponente.setToolTipText(grund);
        komponente.getAccessibleContext().setAccessibleDescription(grund);
    }

    /** Schaltfläche, deren Tooltip nie als HTML gedeutet wird (die Property liegt am {@code JToolTip}). */
    private static final class Knopf extends JButton {
        @Override
        public JToolTip createToolTip() {
            return htmlAus(super.createToolTip());
        }
    }

    /** Etikett, deren Tooltip nie als HTML gedeutet wird (wie {@link Knopf}; die Property liegt am Tooltip). */
    private static final class Etikett extends JLabel {
        @Override
        public JToolTip createToolTip() {
            return htmlAus(super.createToolTip());
        }
    }

    /** Menüeintrag, dessen Text nie als HTML gedeutet wird (leer anlegen, HTML abschalten, dann den Text setzen). */
    static JMenuItem menueeintrag(String text) {
        JMenuItem eintrag = htmlAus(new JMenuItem());
        eintrag.setText(text);
        return eintrag;
    }

    static JScrollPane scroll(Component inhalt, String name) {
        JScrollPane scroll = new JScrollPane(inhalt);
        scroll.setName(name);
        return scroll;
    }

    /** Kopfzeile eines Bereichs: Überschrift links, Schaltflächen rechts. */
    static JPanel kopfzeile(JLabel ueberschrift, JComponent... knoepfe) {
        JPanel rechts = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        for (JComponent knopf : knoepfe) {
            rechts.add(knopf);
        }
        JPanel zeile = new JPanel(new BorderLayout(8, 0));
        zeile.add(ueberschrift, BorderLayout.WEST);
        zeile.add(rechts, BorderLayout.EAST);
        return zeile;
    }

    /** Rahmen mit Innenabstand für einen Bereich. */
    static void innenabstand(JComponent bereich) {
        bereich.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
    }

    /** Zellendarstellung der Fundtabelle: Text, nie HTML. */
    static final class TabellenText extends DefaultTableCellRenderer {
        TabellenText() {
            htmlAus(this);
        }

        /** Vergisst den Text der zuletzt gezeichneten Zelle (der Renderer ist ein {@code JLabel}). */
        void zuruecksetzen() {
            setText("");
            setIcon(null);
        }
    }

    /** Zeilendarstellung der Liste "Nicht zurückübersetzt": Text, nie HTML. */
    static final class ListenText extends DefaultListCellRenderer {
        ListenText() {
            htmlAus(this);
        }

        /** Vergisst den Text der zuletzt gezeichneten Zeile (der Renderer ist ein {@code JLabel}). */
        void zuruecksetzen() {
            setText("");
            setIcon(null);
        }
    }
}
