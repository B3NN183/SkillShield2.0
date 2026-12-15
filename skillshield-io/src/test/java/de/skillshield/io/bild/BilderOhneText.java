package de.skillshield.io.bild;

import de.skillshield.io.bild.PruefbildMaler.Format;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Die 20 Pruefbilder ohne Text (datei-import-screenshots T-4, AK-26 [T]): einfarbig weiss, schwarz und grau,
 * Verlaeufe, Linien und Kreise, Schachbretter, farbiges und graues Rauschen, sehr kleine Muster, ein Bild mit "Text"
 * nur aus Linien (Siebensegmentziffern, ohne Schrift), Streifen, Balken ohne Beschriftung, eine Wellenlinie,
 * Farbfelder und eine Kreuzschraffur. Alles ist aus Flaechen, Linien und Zufallswerten mit festem Start gezeichnet,
 * keine Schrift (die Bilder sind darum von den Schriften des Rechners unabhaengig). Sollwert fuer das Produkt: kein
 * Text, also M-3 oder M-26; gemessen wird erst ab T-5.
 */
final class BilderOhneText {

    /**
     * Ein Bild ohne Text.
     *
     * @param nr Nummer ab 1
     * @param name Kennung (benennt die Art)
     * @param breite Breite in Pixeln
     * @param hoehe Hoehe in Pixeln
     * @param format PNG oder JPEG 75
     * @param zeichnung die Zeichenfunktion
     */
    record OhneText(int nr, String name, int breite, int hoehe, Format format, Consumer<Graphics2D> zeichnung) {

        /** Die Parameter als feste Zeichenfolge (fuer das Siegel). */
        String kennung() {
            return name + "/" + breite + "x" + hoehe + "/" + format;
        }

        /** Die Bytes des Bildes. */
        byte[] bytes() {
            if (zeichnung == null) {
                return rauschen(nr, breite, hoehe, format);
            }
            return PruefbildMaler.zeichneFlaeche(breite, hoehe, format, zeichnung);
        }
    }

    private BilderOhneText() { }

    private static Consumer<Graphics2D> einfarbig(int rgb, int b, int h) {
        return g -> {
            g.setColor(new Color(rgb));
            g.fillRect(0, 0, b, h);
        };
    }

    /** Fuellt mit Hintergrund und gibt dem Inhalt ein Werkzeug mit Kantenglaettung. */
    private static Consumer<Graphics2D> auf(int hintergrund, int b, int h, Consumer<Graphics2D> inhalt) {
        return g -> {
            g.setColor(new Color(hintergrund));
            g.fillRect(0, 0, b, h);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            inhalt.accept(g);
        };
    }

    private static Consumer<Graphics2D> schachbrett(int feld, int b, int h) {
        return g -> {
            for (int y = 0; y * feld < h; y++) {
                for (int x = 0; x * feld < b; x++) {
                    g.setColor((x + y) % 2 == 0 ? Color.BLACK : Color.WHITE);
                    g.fillRect(x * feld, y * feld, feld, feld);
                }
            }
        };
    }

    /** Eine Siebensegmentziffer aus Linien (kein Zeichen einer Schrift): Segmente a bis g als Bitmaske. */
    private static void ziffer(Graphics2D g, int x, int y, int mass, int maske) {
        int[][] segmente = {{0, 0, 1, 0}, {1, 0, 1, 1}, {1, 1, 1, 2}, {0, 2, 1, 2}, {0, 1, 0, 2}, {0, 0, 0, 1},
            {0, 1, 1, 1}};
        for (int i = 0; i < 7; i++) {
            if ((maske & (1 << i)) != 0) {
                int[] s = segmente[i];
                g.drawLine(x + s[0] * mass, y + s[1] * mass, x + s[2] * mass, y + s[3] * mass);
            }
        }
    }

    private static Consumer<Graphics2D> liniensschrift(int b, int h) {
        int[] masken = {0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F};
        return auf(0xFFFFFF, b, h, g -> {
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke(3f));
            for (int zeile = 0; zeile < 3; zeile++) {
                for (int i = 0; i < 10; i++) {
                    ziffer(g, 20 + i * 36, 20 + zeile * 70, 22, masken[(i + zeile * 3) % 10]);
                }
            }
        });
    }

    /** Alle 20 Bilder in fester Reihenfolge. */
    static List<OhneText> alle() {
        List<OhneText> l = new ArrayList<>();
        int b = 400;
        int h = 240;
        l.add(new OhneText(1, "einfarbig-weiss", b, h, Format.PNG, einfarbig(0xFFFFFF, b, h)));
        l.add(new OhneText(2, "einfarbig-schwarz", b, h, Format.PNG, einfarbig(0x000000, b, h)));
        l.add(new OhneText(3, "einfarbig-grau", b, h, Format.PNG, einfarbig(0x808080, b, h)));
        l.add(new OhneText(4, "einfarbig-hellblau-jpeg", b, h, Format.JPEG75, einfarbig(0xA8C8F0, b, h)));
        l.add(new OhneText(5, "verlauf-waagerecht", b, h, Format.PNG, g -> {
            g.setPaint(new GradientPaint(0, 0, Color.BLACK, b, 0, Color.WHITE));
            g.fillRect(0, 0, b, h);
        }));
        l.add(new OhneText(6, "verlauf-senkrecht", b, h, Format.PNG, g -> {
            g.setPaint(new GradientPaint(0, 0, new Color(0x204080), 0, h, new Color(0xF0E0A0)));
            g.fillRect(0, 0, b, h);
        }));
        l.add(new OhneText(7, "verlauf-diagonal-bunt-jpeg", b, h, Format.JPEG75, g -> {
            g.setPaint(new GradientPaint(0, 0, new Color(0xD02040), b, h, new Color(0x20C0A0)));
            g.fillRect(0, 0, b, h);
        }));
        l.add(new OhneText(8, "linien-und-kreise", b, h, Format.PNG, auf(0xFFFFFF, b, h, g -> {
            g.setColor(new Color(0x303030));
            g.setStroke(new BasicStroke(2f));
            for (int i = 0; i < 12; i++) {
                g.drawLine(i * 35, 0, b - i * 20, h);
                g.drawOval(30 + i * 28, 40 + (i % 4) * 30, 50 + i * 3, 50 + i * 3);
            }
        })));
        l.add(new OhneText(9, "konzentrische-kreise", b, h, Format.PNG, auf(0xFFFFFF, b, h, g -> {
            g.setColor(Color.BLACK);
            for (int r = 8; r < 200; r += 12) {
                g.drawOval(b / 2 - r, h / 2 - r, 2 * r, 2 * r);
            }
        })));
        l.add(new OhneText(10, "schachbrett-gross", b, h, Format.PNG, schachbrett(40, b, h)));
        l.add(new OhneText(11, "schachbrett-klein", b, h, Format.PNG, schachbrett(4, b, h)));
        l.add(new OhneText(12, "rauschen-farbig-jpeg", b, h, Format.JPEG75, null));
        l.add(new OhneText(13, "rauschen-grau", b, h, Format.PNG, null));
        l.add(new OhneText(14, "sehr-kleine-muster", b, h, Format.PNG, g -> {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, b, h);
            g.setColor(Color.BLACK);
            for (int y = 0; y < h; y += 3) {
                for (int x = (y / 3) % 2 * 2; x < b; x += 4) {
                    g.fillRect(x, y, 1, 1);
                }
            }
        }));
        l.add(new OhneText(15, "text-nur-aus-linien", b, h, Format.PNG, liniensschrift(b, h)));
        l.add(new OhneText(16, "streifen-diagonal", b, h, Format.PNG, auf(0xF0F0F0, b, h, g -> {
            g.setColor(new Color(0x405060));
            g.setStroke(new BasicStroke(6f));
            for (int x = -h; x < b; x += 24) {
                g.drawLine(x, h, x + h, 0);
            }
        })));
        l.add(new OhneText(17, "balken-ohne-beschriftung", b, h, Format.PNG, auf(0xFFFFFF, b, h, g -> {
            int[] hoehen = {40, 90, 130, 70, 160, 110, 50, 140, 100, 30};
            for (int i = 0; i < hoehen.length; i++) {
                g.setColor(new Color(0x3060A0));
                g.fillRect(20 + i * 36, h - 20 - hoehen[i], 26, hoehen[i]);
            }
        })));
        l.add(new OhneText(18, "wellenlinie", b, h, Format.PNG, auf(0xFFFFFF, b, h, g -> {
            g.setColor(new Color(0xA02020));
            g.setStroke(new BasicStroke(3f));
            int vx = 0;
            int vy = h / 2;
            for (int x = 1; x < b; x++) {
                int y = h / 2 + (int) (60 * Math.sin(x / 18.0));
                g.drawLine(vx, vy, x, y);
                vx = x;
                vy = y;
            }
        })));
        l.add(new OhneText(19, "farbfelder", b, h, Format.PNG, g -> {
            int[] farben = {0xE03030, 0x30A030, 0x3030E0, 0xE0E030, 0x30E0E0, 0xE030E0, 0x808080, 0xF0F0F0};
            for (int i = 0; i < farben.length; i++) {
                g.setColor(new Color(farben[i]));
                g.fillRect((i % 4) * (b / 4), (i / 4) * (h / 2), b / 4, h / 2);
            }
        }));
        l.add(new OhneText(20, "kreuzschraffur-dunkel-jpeg", b, h, Format.JPEG75, auf(0x202020, b, h, g -> {
            g.setColor(new Color(0x808080));
            for (int x = -h; x < b; x += 8) {
                g.drawLine(x, 0, x + h, h);
                g.drawLine(x + h, 0, x, h);
            }
        })));
        return l;
    }

    /** Das Rauschen der Bilder 12 und 13 (feste Startzahl): Bytes. */
    static byte[] rauschen(int nr, int b, int h, Format format) {
        Random r = new Random(20261215L + nr);
        return PruefbildMaler.zeichnePixel(b, h, format, (x, y) -> {
            int v = r.nextInt(0x1000000);
            return nr == 13 ? (v & 0xFF) * 0x010101 : v;
        });
    }
}
