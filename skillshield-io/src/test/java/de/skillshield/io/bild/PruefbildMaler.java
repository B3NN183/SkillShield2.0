package de.skillshield.io.bild;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Der Maler der gezeichneten Pruefbilder (datei-import-screenshots T-4, Plan D-29, AK-76): zeichnet bekannten,
 * erfundenen Text mit Java 2D (ohne Bildschirm, logische Schriften "Dialog" und "Monospaced", Graustufen-
 * Kantenglaettung) und schreibt PNG oder JPEG (Qualitaet 75) mit dem Schreiber des JDK, ohne Metadaten ausser den
 * Pflichtfeldern (kein Textblock, keine Zeitangabe, keine Aufloesungsangabe, kein Programmname; die Selbstpruefung
 * belegt das an den Bytes).
 * Neben {@code JdkLeser} und {@code JdkLeserMessungTest} ist das die einzige Testquelle mit dem Bildpaket des JDK
 * (Plan N-10 Nr. 2); der Baukasten der boesen Dateien benutzt es nie.
 *
 * <p><b>Schrift und Betriebssystem.</b> Wie ein gezeichnetes Bild aussieht, haengt von den Schriften des Rechners ab.
 * Darum siegelt der Pruefstand nur Soll-Texte, Parameter und Marken, nie die gezeichneten Bytes; Masse und Bytes
 * stehen im Bericht zusammen mit Betriebssystem, JDK und einem Schriftabdruck ({@link #schriftabdruck()}). Kann die
 * gewaehlte Schrift ein Zeichen des Soll-Textes nicht darstellen, bricht das Zeichnen ab (Ausnahme ohne Text), statt
 * ein Ersatzzeichen zu zeichnen: Ein Bild, das den Soll-Text nicht zeigt, ist kein Pruefbild.
 */
final class PruefbildMaler {

    /** Dateiformat des Bildes. */
    enum Format { PNG, JPEG75 }

    /** Farben: Vordergrund auf Hintergrund. */
    enum Farben {
        DUNKEL_AUF_HELL(0x202020, 0xF8F8F8),
        HELL_AUF_DUNKEL(0xE6E6E6, 0x1E1E1E);

        private final int vorne;
        private final int hinten;

        Farben(int vorne, int hinten) {
            this.vorne = vorne;
            this.hinten = hinten;
        }

        int vorne() {
            return vorne;
        }

        int hinten() {
            return hinten;
        }
    }

    /** Hintergrund. */
    enum Grund { EINFARBIG, MUSTER }

    /**
     * Die Zeichenparameter (alles, was neben dem Text das Bild bestimmt und von der Schrift unabhaengig ist).
     *
     * @param schrift logische Schrift ({@code Dialog} oder {@code Monospaced})
     * @param groesse Schriftgroesse in Punkt (gleich Pixel, 72 Punkt je Zoll des Zeichenraums)
     * @param fett fett?
     * @param farben Vorder- und Hintergrund
     * @param grund einfarbig oder mit Muster
     * @param format PNG oder JPEG 75
     * @param rand Rand in Pixeln
     * @param abstand Zeilenabstand in Prozent der Schriftgroesse
     */
    record Parameter(String schrift, int groesse, boolean fett, Farben farben, Grund grund, Format format, int rand,
            int abstand) {

        /** Parameter mit der Voreinstellung fuer Rand (gleich der Schriftgroesse) und Zeilenabstand (150 Prozent). */
        static Parameter von(String schrift, int groesse, Farben farben, Format format) {
            return new Parameter(schrift, groesse, false, farben, Grund.EINFARBIG, format, groesse, 150);
        }

        Parameter mitGrund(Grund neu) {
            return new Parameter(schrift, groesse, fett, farben, neu, format, rand, abstand);
        }

        Parameter mitFormat(Format neu) {
            return new Parameter(schrift, groesse, fett, farben, grund, neu, rand, abstand);
        }

        /** Eine feste Zeichenfolge aus allen Feldern (fuer das Siegel). */
        String kennung() {
            return schrift + "/" + groesse + (fett ? "b" : "") + "/" + farben + "/" + grund + "/" + format + "/r"
                    + rand + "/a" + abstand;
        }
    }

    /**
     * Ein gezeichnetes Bild.
     *
     * @param bytes die Datei
     * @param breite Breite in Pixeln
     * @param hoehe Hoehe in Pixeln
     * @param parameter die Parameter
     * @param zeilen der Soll-Text (eine Zeile je Zeile des Bildes)
     */
    record Gezeichnet(byte[] bytes, int breite, int hoehe, Parameter parameter, List<String> zeilen) {
        /** Nur Zahlen und Parameter, nie Text. */
        @Override
        public String toString() {
            return "Gezeichnet " + breite + "x" + hoehe + " " + parameter.kennung();
        }
    }

    static {
        System.setProperty("java.awt.headless", "true");
        ImageIO.setUseCache(false);
    }

    private PruefbildMaler() { }

    private static Font schrift(Parameter p) {
        return new Font(p.schrift(), p.fett() ? Font.BOLD : Font.PLAIN, p.groesse());
    }

    private static Graphics2D werkzeug(BufferedImage bild) {
        Graphics2D g = bild.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        return g;
    }

    private static void pruefeDarstellbar(Font font, String text) {
        if (font.canDisplayUpTo(text) != -1) {
            throw new IllegalStateException("Die Schrift kann ein Zeichen des Soll-Textes nicht darstellen");
        }
    }

    /** Zeichnet die Zeilen untereinander; der Soll-Text ist genau {@code zeilen}. */
    static Gezeichnet zeichne(List<String> zeilen, Parameter p) {
        List<String[]> paare = new ArrayList<>();
        for (String z : zeilen) {
            paare.add(new String[] {z, null});
        }
        return zeichneTabelle(paare, p);
    }

    /**
     * Zeichnet Zeilen, von denen manche zwei Spalten haben: {@code {beschriftung, wert}} steht in zwei Spalten
     * (Beschriftung links, Wert rechts, beide auf derselben Grundlinie), {@code {text, null}} in einer. Der Soll-Text
     * einer Zeile mit zwei Spalten ist {@code beschriftung + " " + wert}.
     */
    static Gezeichnet zeichneTabelle(List<String[]> paare, Parameter p) {
        if (paare.isEmpty()) {
            throw new IllegalArgumentException("keine Zeilen");
        }
        Font font = schrift(p);
        BufferedImage messbild = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D m = werkzeug(messbild);
        m.setFont(font);
        FontMetrics fm = m.getFontMetrics();
        int spalte2 = 0;
        List<String> soll = new ArrayList<>();
        for (String[] z : paare) {
            pruefeDarstellbar(font, z[0]);
            if (z[1] != null) {
                pruefeDarstellbar(font, z[1]);
                spalte2 = Math.max(spalte2, fm.stringWidth(z[0]));
                soll.add(z[0] + " " + z[1]);
            } else {
                soll.add(z[0]);
            }
        }
        spalte2 += 2 * p.groesse();
        int breite = 0;
        for (String[] z : paare) {
            int w = z[1] != null ? spalte2 + fm.stringWidth(z[1]) : fm.stringWidth(z[0]);
            breite = Math.max(breite, w);
        }
        breite += 2 * p.rand();
        int zeile = Math.max(1, Math.round(p.groesse() * p.abstand() / 100f));
        int hoehe = 2 * p.rand() + zeile * paare.size();
        int steigung = fm.getAscent();
        int hoeheSchrift = fm.getAscent() + fm.getDescent();
        m.dispose();

        BufferedImage bild = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = werkzeug(bild);
        try {
            fuelleGrund(g, breite, hoehe, p);
            g.setFont(font);
            g.setColor(new Color(p.farben().vorne()));
            int y = p.rand();
            for (String[] z : paare) {
                int grundlinie = y + (zeile - hoeheSchrift) / 2 + steigung;
                g.drawString(z[0], p.rand(), grundlinie);
                if (z[1] != null) {
                    g.drawString(z[1], p.rand() + spalte2, grundlinie);
                }
                y += zeile;
            }
        } finally {
            g.dispose();
        }
        return new Gezeichnet(schreibe(bild, p.format()), breite, hoehe, p, List.copyOf(soll));
    }

    /** Fuellt den Hintergrund; das Muster sind feine, kontrastarme Linien (kein Text, keine Schrift). */
    static void fuelleGrund(Graphics2D g, int breite, int hoehe, Parameter p) {
        g.setColor(new Color(p.farben().hinten()));
        g.fillRect(0, 0, breite, hoehe);
        if (p.grund() == Grund.MUSTER) {
            boolean hell = p.farben() == Farben.DUNKEL_AUF_HELL;
            g.setColor(hell ? new Color(0xD8D8E8) : new Color(0x38384A));
            for (int x = -hoehe; x < breite; x += 9) {
                g.drawLine(x, 0, x + hoehe, hoehe);
            }
            g.setColor(hell ? new Color(0xE4E8D8) : new Color(0x30403A));
            for (int y = 4; y < hoehe; y += 13) {
                g.drawLine(0, y, breite, y);
            }
        }
    }

    /** Schreibt das Bild mit dem JDK-Schreiber, nur in den Speicher, ohne Metadaten (Standardwerte des Schreibers). */
    static byte[] schreibe(BufferedImage bild, Format format) {
        String name = format == Format.PNG ? "png" : "jpeg";
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName(name);
        if (!it.hasNext()) {
            throw new IllegalStateException("Kein Schreiber fuer " + name.toUpperCase(Locale.ROOT));
        }
        ImageWriter w = it.next();
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream strom = new MemoryCacheImageOutputStream(aus)) {
            ImageWriteParam param = w.getDefaultWriteParam();
            if (format == Format.JPEG75) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(0.75f);
            }
            w.setOutput(strom);
            w.write(null, new IIOImage(bild, null, null), param);
        } catch (IOException e) {
            throw new UncheckedIOException("Schreiben des Pruefbildes fehlgeschlagen", e);
        } finally {
            w.dispose();
        }
        return aus.toByteArray();
    }

    /** Ein Bild einer beliebigen Zeichenfunktion (fuer die Bilder ohne Text). */
    static byte[] zeichneFlaeche(int breite, int hoehe, Format format, java.util.function.Consumer<Graphics2D> inhalt) {
        BufferedImage bild = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = werkzeug(bild);
        try {
            inhalt.accept(g);
        } finally {
            g.dispose();
        }
        return schreibe(bild, format);
    }

    /** Ein Bild aus einzelnen Pixelwerten ({@code argb} gibt den Wert je Punkt). */
    static byte[] zeichnePixel(int breite, int hoehe, Format format,
            java.util.function.BiFunction<Integer, Integer, Integer> argb) {
        BufferedImage bild = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < hoehe; y++) {
            for (int x = 0; x < breite; x++) {
                bild.setRGB(x, y, argb.apply(x, y));
            }
        }
        return schreibe(bild, format);
    }

    /**
     * Ein Schriftabdruck fuer den Bericht: die Breite einer festen Probezeile in beiden logischen Schriften bei 12
     * Punkt. Aendert sich eine Schrift des Rechners, aendert sich der Abdruck (und mit ihm jedes gezeichnete Bild).
     */
    static String schriftabdruck() {
        BufferedImage messbild = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = werkzeug(messbild);
        try {
            StringBuilder b = new StringBuilder();
            for (String name : List.of(Font.DIALOG, Font.MONOSPACED)) {
                Font f = new Font(name, Font.PLAIN, 12);
                g.setFont(f);
                b.append(name).append(':').append(f.getFontName(Locale.ROOT)).append(':')
                        .append(g.getFontMetrics().stringWidth("Größe Wmi 0123 CHG")).append(' ');
            }
            return b.toString().strip();
        } finally {
            g.dispose();
        }
    }
}
