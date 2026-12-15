package de.skillshield.io.bild;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.event.IIOReadUpdateListener;
import javax.imageio.event.IIOReadWarningListener;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * Der unabhaengige Fremdleser fuer die Selbstpruefung und die Messungen von T-3 (AK-77, V-11, V-12): liest Bytes mit
 * dem Bildpaket des JDK, so wie der Plan den Dekodierer vorsieht (D-21): Leser nach Anbieterklasse gewaehlt, Eingabe
 * nur {@link MemoryCacheImageInputStream} ueber ein {@link ByteArrayInputStream}, nie {@code ImageIO.read} und nie
 * {@code ImageIO.createImageInputStream}, Metadaten ignoriert, Warnungen und gemeldete Pixel gezaehlt. Nur diese
 * Testhilfe und die Messtests benutzen das Bildpaket; die Baukaesten der Pruefdateien tun es nicht (AK-78). Das
 * Ergebnis traegt nie Bildinhalt oder Ausnahmetext, nur Zahlen und den Klassennamen einer Ausnahme.
 */
final class JdkLeser {

    /** Was das Lesen ergeben hat. */
    enum Art {
        /** Das Bild wurde gelesen. */
        GELESEN,
        /** Nur die Masse wurden gelesen (Kopf), kein Pixel. */
        NUR_MASSE,
        /** Der Leser lehnte ab (Ausnahme). */
        ABGELEHNT,
        /** Kein passender Leser des JDK. */
        KEIN_LESER,
        /** Die Frist lief ab. */
        ZEIT,
        /** Nicht genug Speicher. */
        SPEICHER
    }

    /**
     * Das Ergebnis eines Lesens.
     *
     * @param art Art
     * @param breite Breite oder 0
     * @param hoehe Hoehe oder 0
     * @param warnungen Zahl der Warnungen des Lesers
     * @param gemeldeterPixel Summe der Pixel aus den Aktualisierungsmeldungen (0 bei NUR_MASSE)
     * @param ausnahme einfacher Klassenname der Ausnahme oder {@code -}
     * @param nanos Dauer
     */
    record Ergebnis(Art art, int breite, int hoehe, int warnungen, long gemeldeterPixel, String ausnahme, long nanos) {
        /** Eine Zeile aus Zahlen und Kennungen. */
        String zeile() {
            return art + " " + breite + "x" + hoehe + " warnungen=" + warnungen + " gemeldet=" + gemeldeterPixel
                    + " ausnahme=" + ausnahme + " ms=" + nanos / 1_000_000;
        }
    }

    private static final String SPI_PNG = "com.sun.imageio.plugins.png.PNGImageReaderSpi";
    private static final String SPI_JPEG = "com.sun.imageio.plugins.jpeg.JPEGImageReaderSpi";

    static {
        // Kein Zwischenspeicher auf der Platte: der Leser bekommt ohnehin nur einen Speicher-Strom.
        ImageIO.setUseCache(false);
    }

    private JdkLeser() { }

    /** Der Leser des JDK fuer das Format, nach der Klasse des Anbieters gewaehlt; {@code null}, wenn keiner da ist. */
    static ImageReader leser(boolean png) {
        Iterator<ImageReader> it = ImageIO.getImageReadersByFormatName(png ? "png" : "jpeg");
        while (it.hasNext()) {
            ImageReader r = it.next();
            if (r.getOriginatingProvider().getClass().getName().equals(png ? SPI_PNG : SPI_JPEG)) {
                return r;
            }
        }
        return null;
    }

    /** Liest nur die Masse. */
    static Ergebnis masse(byte[] bytes, boolean png) {
        return lese(bytes, png, false, 20_000);
    }

    /** Liest das Bild vollstaendig (Index 0), ohne das Bild zu behalten. */
    static Ergebnis lese(byte[] bytes, boolean png) {
        return lese(bytes, png, true, 20_000);
    }

    /** Liest in einem eigenen Faden mit Frist (die Frist ist ein Messschutz, nicht das Verhalten des Produkts). */
    static Ergebnis lese(byte[] bytes, boolean png, boolean pixel, long fristMillis) {
        AtomicReference<Ergebnis> aus = new AtomicReference<>();
        AtomicReference<ImageReader> aktuell = new AtomicReference<>();
        Thread t = new Thread(() -> aus.set(lese0(bytes, png, pixel, null, aktuell)), "jdk-leser");
        t.setDaemon(true);
        long start = System.nanoTime();
        t.start();
        try {
            t.join(fristMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        Ergebnis e = aus.get();
        if (e == null) {
            ImageReader r = aktuell.get();
            if (r != null) {
                r.abort();
            }
            return new Ergebnis(Art.ZEIT, 0, 0, 0, 0, "-", System.nanoTime() - start);
        }
        return e;
    }

    /** Liest das Bild und gibt es dem Aufrufer (fuer die Speichermessung). */
    static Ergebnis lese(byte[] bytes, boolean png, BufferedImage[] bild) {
        return lese0(bytes, png, true, bild, new AtomicReference<>());
    }

    private static Ergebnis lese0(byte[] bytes, boolean png, boolean pixel, BufferedImage[] bild,
            AtomicReference<ImageReader> aktuell) {
        long start = System.nanoTime();
        ImageReader r = leser(png);
        if (r == null) {
            return new Ergebnis(Art.KEIN_LESER, 0, 0, 0, 0, "-", System.nanoTime() - start);
        }
        aktuell.set(r);
        AtomicInteger warn = new AtomicInteger();
        AtomicLong gemeldet = new AtomicLong();
        int b = 0;
        int h = 0;
        try (MemoryCacheImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            r.setInput(in, true, true);
            r.addIIOReadWarningListener((IIOReadWarningListener) (quelle, text) -> warn.incrementAndGet());
            r.addIIOReadUpdateListener(zaehler(gemeldet));
            b = r.getWidth(0);
            h = r.getHeight(0);
            if (!pixel) {
                return new Ergebnis(Art.NUR_MASSE, b, h, warn.get(), 0, "-", System.nanoTime() - start);
            }
            ImageReadParam p = r.getDefaultReadParam();
            BufferedImage img = r.read(0, p);
            if (bild != null) {
                bild[0] = img;
            }
            return new Ergebnis(Art.GELESEN, img.getWidth(), img.getHeight(), warn.get(), gemeldet.get(), "-",
                    System.nanoTime() - start);
        } catch (OutOfMemoryError e) {
            return new Ergebnis(Art.SPEICHER, b, h, warn.get(), gemeldet.get(), "OutOfMemoryError",
                    System.nanoTime() - start);
        } catch (Throwable e) {
            return new Ergebnis(Art.ABGELEHNT, b, h, warn.get(), gemeldet.get(), e.getClass().getSimpleName(),
                    System.nanoTime() - start);
        } finally {
            r.dispose();
        }
    }

    private static IIOReadUpdateListener zaehler(AtomicLong gemeldet) {
        return new IIOReadUpdateListener() {
            @Override
            public void passStarted(ImageReader q, BufferedImage i, int pass, int minPass, int maxPass, int minX,
                    int minY, int dx, int dy, int[] bands) { }

            @Override
            public void imageUpdate(ImageReader q, BufferedImage i, int minX, int minY, int w, int h, int px, int py,
                    int[] bands) {
                gemeldet.addAndGet((long) w * h);
            }

            @Override
            public void passComplete(ImageReader q, BufferedImage i) { }

            @Override
            public void thumbnailPassStarted(ImageReader q, BufferedImage t, int pass, int minPass, int maxPass,
                    int minX, int minY, int dx, int dy, int[] bands) { }

            @Override
            public void thumbnailUpdate(ImageReader q, BufferedImage t, int minX, int minY, int w, int h, int px,
                    int py, int[] bands) { }

            @Override
            public void thumbnailPassComplete(ImageReader q, BufferedImage t) { }
        };
    }

    /**
     * Graustufen wie der Plan D-22 sie fuer das Produkt vorsieht (Messhilfe): Helligkeit
     * {@code (299 R + 587 G + 114 B + 500) / 1000}, mit Alpha auf Weiss gemischt, zeilenweise aus {@code getRGB}.
     */
    static byte[] grau(BufferedImage bild) {
        int b = bild.getWidth();
        int h = bild.getHeight();
        byte[] aus = new byte[Math.multiplyExact(b, h)];
        int[] zeile = new int[b];
        for (int y = 0; y < h; y++) {
            bild.getRGB(0, y, b, 1, zeile, 0, b);
            for (int x = 0; x < b; x++) {
                int p = zeile[x];
                int a = p >>> 24;
                int yy = (299 * ((p >> 16) & 0xFF) + 587 * ((p >> 8) & 0xFF) + 114 * (p & 0xFF) + 500) / 1000;
                aus[y * b + x] = (byte) ((yy * a + 255 * (255 - a) + 127) / 255);
            }
        }
        return aus;
    }
}
