package de.skillshield.io.bild;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;

/**
 * Ein im Test gezeichnetes Graubild mit synthetischem Text fuer die Messungen von datei-import-screenshots T-2 (D-18:
 * logische Schrift des JDK, ohne Bildschirm). Der Text ist erfunden und enthaelt weder Namen noch lange Zifferfolgen.
 * Das Ergebnis sind nur Grauwerte (1 Byte je Pixel, Zeilenlaenge gleich Breite). Nur Testcode.
 */
public final class MessBild {

    /** Die erste Probezeile, nach der die Messung im erkannten Text sucht. */
    public static final String ZEILE_1 = "Der Server meldet ein Zertifikat";

    /** Die zweite Probezeile. */
    public static final String ZEILE_2 = "Konto beispiel_nutzer wurde gesperrt";

    /**
     * Grauwerte eines Bildes.
     *
     * @param grau Grauwerte, Zeile fuer Zeile
     * @param breite Breite in Pixeln
     * @param hoehe Hoehe in Pixeln
     */
    public record Bild(byte[] grau, int breite, int hoehe) {
        /** Nur Zahlen. */
        @Override
        public String toString() {
            return "Bild " + breite + "x" + hoehe;
        }
    }

    private MessBild() { }

    /** Weisser Grund, schwarzer Text, eine Zeile unter der anderen. */
    public static Bild text(int schriftgroesse, String... zeilen) {
        int rand = schriftgroesse;
        int laengste = 0;
        for (String zeile : zeilen) {
            laengste = Math.max(laengste, zeile.length());
        }
        int breite = Math.max(schriftgroesse * 24, (int) (schriftgroesse * 0.65 * laengste) + 2 * rand);
        int hoehe = rand * 2 + (int) (schriftgroesse * 1.6) * zeilen.length;
        BufferedImage bild = new BufferedImage(breite, hoehe, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = bild.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, breite, hoehe);
            g.setColor(Color.BLACK);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, schriftgroesse));
            int y = rand + schriftgroesse;
            for (String zeile : zeilen) {
                g.drawString(zeile, rand, y);
                y += (int) (schriftgroesse * 1.6);
            }
        } finally {
            g.dispose();
        }
        byte[] daten = ((DataBufferByte) bild.getRaster().getDataBuffer()).getData();
        return new Bild(daten.clone(), breite, hoehe);
    }

    /** Das Standardbild der Messungen (zwei Zeilen). */
    public static Bild standard() {
        return text(40, ZEILE_1, ZEILE_2);
    }

    /** Ein grosses Bild mit vielen Zeilen (fuer Zeitgrenze und Rechenlast). */
    public static Bild gross(int zeilen) {
        String[] t = new String[zeilen];
        for (int i = 0; i < zeilen; i++) {
            t[i] = ZEILE_1 + " " + ZEILE_2 + " " + (i % 7);
        }
        return text(28, t);
    }
}
