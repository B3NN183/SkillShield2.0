package de.skillshield.ui.swing;

import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import javax.swing.JToolTip;
import javax.swing.UIManager;

/**
 * Fester, umbrechender Hinweistext (Dauerhinweise AK-21 und AK-40, Leer-Texte): ein nicht bearbeitbares Textfeld
 * ohne Rahmen. Ein Textfeld statt eines {@code JLabel}, damit der Text umbricht und nie als HTML gedeutet wird.
 * Es ist nicht kopierbar ({@link Textaktionen.Rolle#HINWEIS}) und nimmt keinen Fokus (OF-5, T-7: kein eigener
 * Tab-Halt; für Hilfstechnik ist er ein eigenes Objekt mit festem zugänglichem Namen, und die Dauerhinweise stehen
 * zusätzlich als Beschreibung am zugehörigen Bedienelement).
 *
 * <p>Zwei Verwendungen (einsatzreife T-6): die Dauerhinweise der Bereiche (Breite des Elternteils, mindestens zwei
 * Zeilen) und der Profilstatus der Statusleiste ({@link #Hinweistext(String, String, String, Kontext, int, int)}: eine
 * Zeile, wenn der Text kurz ist, sonst umbrochen auf höchstens die angegebene Breite; der Text wird nie gekürzt).
 */
final class Hinweistext extends TextBereich {

    /** Zusätzliche Breite, die der Cursor am Zeilenende braucht (Swing bricht sonst genau am Rand um). */
    private static final int CURSOR_REST = 4;

    /** Höchstbreite in Pixeln; 0: Breite des Elternteils. */
    private final int hoechstbreite;

    Hinweistext(String name, String text, String zugaenglicherName, Kontext kontext) {
        this(name, text, zugaenglicherName, kontext, 2, 0);
    }

    /**
     * @param zeilen        Mindestzahl der Zeilen
     * @param hoechstbreite größte bevorzugte Breite in Pixeln; ist der Text einzeilig breiter, bricht er um und die
     *                      bevorzugte Höhe wächst (0: Breite des Elternteils wie bei den Hinweisen der Bereiche)
     */
    Hinweistext(String name, String text, String zugaenglicherName, Kontext kontext, int zeilen, int hoechstbreite) {
        super(name, zeilen);
        this.hoechstbreite = hoechstbreite;
        if (hoechstbreite > 0) {
            setColumns(0);
        }
        Bausteine.htmlAus(this);
        getAccessibleContext().setAccessibleName(zugaenglicherName);
        setText(text);
        setEditable(false);
        setFocusable(false);
        setOpaque(false);
        setBorder(null);
        Color farbe = UIManager.getColor("Label.foreground");
        if (farbe != null) {
            setForeground(farbe);
        }
        Textaktionen.installiere(this, Textaktionen.Rolle.HINWEIS, kontext);
    }

    /**
     * Höhe passend zur Breite des Elternteils: Ein umbrechendes Textfeld kennt seine Breite sonst nicht und
     * meldet eine riesige Höhe (jedes Zeichen eine Zeile). Mit Höchstbreite: die Breite des einzeiligen Textes,
     * höchstens die Höchstbreite, und die Höhe des Textes in dieser Breite.
     */
    @Override
    public Dimension getPreferredSize() {
        if (hoechstbreite > 0) {
            Insets rand = getInsets();
            int einzeilig = getFontMetrics(getFont()).stringWidth(getText()) + rand.left + rand.right + CURSOR_REST;
            int breite = Math.max(1, Math.min(hoechstbreite, einzeilig));
            setSize(breite, rand.top + rand.bottom + 1);
            return new Dimension(breite, super.getPreferredSize().height);
        }
        Container eltern = getParent();
        if (eltern != null && eltern.getWidth() > 0) {
            Insets rand = eltern.getInsets();
            int breite = eltern.getWidth() - rand.left - rand.right;
            if (breite > 0) {
                setSize(breite, 1);
            }
        }
        return super.getPreferredSize();
    }

    /** Ein Tooltip ist nie HTML (wie bei den Etiketten der Oberfläche). */
    @Override
    public JToolTip createToolTip() {
        return Bausteine.htmlAus(super.createToolTip());
    }
}
