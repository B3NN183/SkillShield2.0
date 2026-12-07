package de.skillshield.app.paket;

import java.awt.Component;
import java.awt.Container;
import java.awt.FocusTraversalPolicy;
import java.awt.GraphicsConfiguration;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JViewport;

/**
 * Die reinen Messungen der Ersatzpruefungen (einsatzreife T-6, AK-33, AK-35, AK-36; nur Testcode, steht in der
 * {@code agent.jar}): Sie haengen an keinem Fenster und sind deshalb im normalen Build testbar ({@code
 * ErsatzmessungTest}); die Szenarien {@code ERSATZ} und {@code ERSATZ_SKALIERT} wenden sie im echten Fenster an. Alle
 * Meldungen sind feste Zeilen mit Bauteilnamen, nie ein Text der Anwenderin.
 */
final class Ersatzmessung {

    /** Breite des Randstreifens in Pixeln, in dem sich das Bild mit Fokus vom Bild ohne Fokus unterscheiden muss. */
    static final int RAND = 3;

    private Ersatzmessung() {
    }

    // ------------------------------------------------------------------ AK-33: Lage der Rueckfrage

    /**
     * Die Lage der Rueckfrage zum Entfernen eines Begriffs (A-2): Sie gehoert dem Dialog "Eigene Begriffe", ist
     * sichtbar und modal, liegt vollstaendig im sichtbaren Bildschirmbereich und ueberlappt den Dialog; der Dialog
     * bleibt dahinter sichtbar.
     *
     * @return die Maengel; leer, wenn alles stimmt
     */
    static List<String> lageDerRueckfrage(Rectangle frage, Rectangle dialog, Rectangle bildschirm,
                                          boolean frageSichtbar, boolean frageModal, boolean eignerIstDialog,
                                          boolean dialogSichtbar) {
        List<String> maengel = new ArrayList<>();
        if (!frageSichtbar) {
            maengel.add("Rueckfrage nicht sichtbar");
        }
        if (!frageModal) {
            maengel.add("Rueckfrage nicht modal");
        }
        if (!eignerIstDialog) {
            maengel.add("Rueckfrage gehoert nicht dem Dialog");
        }
        if (!dialogSichtbar) {
            maengel.add("Dialog nicht mehr sichtbar");
        }
        if (frage.isEmpty() || !bildschirm.contains(frage)) {
            maengel.add("Rueckfrage nicht vollstaendig im sichtbaren Bereich");
        }
        if (!frage.intersects(dialog)) {
            maengel.add("Rueckfrage ueberlappt den Dialog nicht");
        }
        return maengel;
    }

    /** Der sichtbare Bereich des Bildschirms des Fensters: seine Flaeche ohne Taskleiste und andere Raender. */
    static Rectangle sichtbarerBereich(Window fenster) {
        GraphicsConfiguration konfiguration = fenster.getGraphicsConfiguration();
        Rectangle flaeche = konfiguration.getBounds();
        Insets rand = Toolkit.getDefaultToolkit().getScreenInsets(konfiguration);
        return new Rectangle(flaeche.x + rand.left, flaeche.y + rand.top, flaeche.width - rand.left - rand.right,
                flaeche.height - rand.top - rand.bottom);
    }

    // ------------------------------------------------------------------ AK-35: Fokusrahmen

    /** Die Tab-Folge des Panels in der Reihenfolge der Fokuspolitik (jedes Element einmal). */
    static List<Component> tabFolge(Container panel) {
        FocusTraversalPolicy politik = panel.getFocusTraversalPolicy();
        List<Component> folge = new ArrayList<>();
        Component erste = politik.getFirstComponent(panel);
        Component c = erste;
        while (c != null && !folge.contains(c) && folge.size() < 200) {
            folge.add(c);
            c = politik.getComponentAfter(panel, c);
        }
        return folge;
    }

    /**
     * Das Bauteil, an dessen Rand der Fokus sichtbar wird: ein Feld, eine Tabelle oder eine Liste in einem Rollbereich
     * zeigt ihn am Rahmen des Rollbereichs, alles andere an sich selbst.
     */
    static JComponent rahmenZiel(Component element) {
        if (element.getParent() instanceof JViewport ansicht && ansicht.getParent() instanceof JScrollPane scroll) {
            return scroll;
        }
        return (JComponent) element;
    }

    /** Zeichnet das Bauteil in ein Bild seiner Groesse (nur auf dem Ereignis-Thread). */
    static BufferedImage zeichne(JComponent bauteil) {
        BufferedImage bild = new BufferedImage(Math.max(1, bauteil.getWidth()), Math.max(1, bauteil.getHeight()),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bild.createGraphics();
        try {
            bauteil.paint(g);
        } finally {
            g.dispose();
        }
        return bild;
    }

    /**
     * Ob sich die beiden Bilder im Randstreifen der Breite {@link #RAND} in mindestens einem Bildpunkt unterscheiden
     * (AK-35); Unterschiede innerhalb zaehlen nicht (ein blinkender Cursor).
     *
     * @throws IllegalArgumentException wenn die Bilder verschieden gross sind
     */
    static boolean randUnterschied(BufferedImage mit, BufferedImage ohne) {
        if (mit.getWidth() != ohne.getWidth() || mit.getHeight() != ohne.getHeight()) {
            throw new IllegalArgumentException("Bildgroesse");
        }
        for (int y = 0; y < mit.getHeight(); y++) {
            for (int x = 0; x < mit.getWidth(); x++) {
                boolean imRand = x < RAND || y < RAND || x >= mit.getWidth() - RAND || y >= mit.getHeight() - RAND;
                if (imRand && mit.getRGB(x, y) != ohne.getRGB(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ AK-36: Alt-Kuerzel

    /** Alle Schaltflaechen mit Alt-Kuerzel im Baum, in der Reihenfolge des Baums. */
    static List<AbstractButton> kuerzelKnoepfe(Container wurzel) {
        List<AbstractButton> knoepfe = new ArrayList<>();
        sammle(wurzel, knoepfe);
        return knoepfe;
    }

    private static void sammle(Container wurzel, List<AbstractButton> knoepfe) {
        for (Component kind : wurzel.getComponents()) {
            if (kind instanceof AbstractButton knopf && knopf.getMnemonic() != 0) {
                knoepfe.add(knopf);
            }
            if (kind instanceof Container container) {
                sammle(container, knoepfe);
            }
        }
    }

    /**
     * Die Struktur der Alt-Kuerzel (AK-36): Der Kuerzelbuchstabe steht in der Beschriftung, der Unterstreichungsindex
     * ist gesetzt und zeigt auf diesen Buchstaben.
     */
    static List<String> kuerzelStruktur(Container wurzel) {
        List<String> maengel = new ArrayList<>();
        for (AbstractButton knopf : kuerzelKnoepfe(wurzel)) {
            String text = knopf.getText();
            String name = knopf.getName();
            int index = knopf.getDisplayedMnemonicIndex();
            int kuerzel = knopf.getMnemonic();
            String buchstabe = new String(Character.toChars(kuerzel));
            if (text == null || text.toUpperCase(java.util.Locale.ROOT).indexOf(buchstabe) < 0) {
                maengel.add(name + ": Kuerzelbuchstabe nicht in der Beschriftung");
            } else if (index < 0 || index >= text.length()
                    || !String.valueOf(text.charAt(index)).equalsIgnoreCase(buchstabe)) {
                maengel.add(name + ": Unterstreichungsindex nicht gesetzt oder falsch");
            }
        }
        return maengel;
    }
}
