package de.skillshield.io.bild;

import de.skillshield.io.bild.BildFehlalarmKorpus.FehlalarmBild;
import de.skillshield.io.bild.PruefbildMaler.Format;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Die grossen Pruefbilder der Guetemessung von datei-import-screenshots T-5 (AK-39, AK-74, V-12): ein Bild mit 1.920
 * mal 1.080 Pixeln und etwa 500 Woertern und Bilder mit genau 25.000.000 Pixeln (5.000 mal 5.000), duenn und dicht
 * beschrieben. Der Text sind die Zeilen des Fehlalarm-Korpus (erfunden, ohne Fund). Gezeichnet mit Java 2D ohne
 * Bildschirm, geschrieben mit dem Schreiber des Malers als PNG. Nur Testcode.
 */
final class GuetemessungGrossbild {

    /** Breite des Full-HD-Bildes. */
    static final int FHD_BREITE = 1920;
    /** Hoehe des Full-HD-Bildes. */
    static final int FHD_HOEHE = 1080;
    /** Kantenlaenge des 25-Megapixel-Bildes. */
    static final int MP25 = 5000;

    private GuetemessungGrossbild() { }

    /** Die Zeilen des Fehlalarm-Korpus der Reihe nach, bis {@code woerter} Woerter erreicht sind. */
    static List<String> zeilen(int woerter) {
        List<String> l = new ArrayList<>();
        int n = 0;
        for (FehlalarmBild b : BildFehlalarmKorpus.alle()) {
            for (String z : b.zeilen()) {
                if (z.isBlank()) {
                    continue;
                }
                l.add(z);
                n += z.strip().split("\\s+").length;
                if (n >= woerter) {
                    return l;
                }
            }
        }
        return l;
    }

    /** Zeichnet die Zeilen der Reihe nach, bei Bedarf mehrfach, bis das Bild voll ist; PNG-Bytes. */
    static byte[] zeichne(int breite, int hoehe, int groesse, List<String> zeilen, boolean fuellen) {
        BufferedImage bild = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = bild.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0xF8F8F8));
            g.fillRect(0, 0, breite, hoehe);
            g.setColor(new Color(0x202020));
            Font font = new Font("Dialog", Font.PLAIN, groesse);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            int abstand = Math.round(groesse * 1.5f);
            int rand = groesse;
            int y = rand + fm.getAscent();
            int i = 0;
            while (y + fm.getDescent() < hoehe - rand) {
                if (i >= zeilen.size() && !fuellen) {
                    break;
                }
                String z = zeilen.get(i % zeilen.size());
                int x = rand;
                // dicht: Zeile an Zeile in die Breite, bis die Zeile voll ist
                while (x + fm.stringWidth(z) < breite - rand) {
                    g.drawString(z, x, y);
                    if (!fuellen) {
                        break;
                    }
                    x += fm.stringWidth(z) + 2 * groesse;
                    z = zeilen.get((++i) % zeilen.size());
                }
                i++;
                y += abstand;
            }
        } finally {
            g.dispose();
        }
        return PruefbildMaler.schreibe(bild, Format.PNG);
    }

    /** Full HD mit etwa 500 Woertern (13 Punkt, links ausgerichtet). */
    static byte[] fullHd() {
        return zeichne(FHD_BREITE, FHD_HOEHE, 13, zeilen(500), false);
    }

    /** 25 Megapixel, duenn beschrieben: dieselben etwa 500 Woerter in grosser Schrift (40 Punkt). */
    static byte[] megapixel25Duenn() {
        return zeichne(MP25, MP25, 40, zeilen(500), false);
    }

    /** 25 Megapixel, dicht beschrieben: eine volle Seite in 13 Punkt. */
    static byte[] megapixel25Dicht() {
        return zeichne(MP25, MP25, 13, zeilen(500), true);
    }
}
