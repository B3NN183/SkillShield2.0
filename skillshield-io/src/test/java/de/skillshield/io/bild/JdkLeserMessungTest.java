package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import de.skillshield.io.bild.BoeseBilder.Boese;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.junit.jupiter.api.Test;

/**
 * Messung des JDK-Lesers (datei-import-screenshots T-3, V-11 und der Dekodier-Teil von V-12, Plan Kap. 13): (a) prueft
 * der PNG-Leser des JDK die CRC-32? (b) ist ein abgeschnittenes JPEG nur eine Warnung? (c) legt
 * {@code ImageIO.createImageInputStream} eine Zwischenspeicher-Datei an, und wo? (d) Zeit und Speicher bei 25
 * Megapixeln. Alle Dateien liegen im Speicher oder unter {@code target}; vor jeder Messung des Zwischenspeichers wird
 * der Ordner des Zwischenspeichers auf einen Ordner unter {@code target} gelegt, damit nichts im Temp-Ordner des
 * Benutzers entsteht. Die Werte schreibt der Test nach {@code target/datei-messung/bild-t3-jdk-leser.txt}; die
 * Aussagen, auf die der Plan sich stuetzt (Vorpruefung muss selbst pruefen), sind als Pruefungen festgehalten.
 */
class JdkLeserMessungTest {

    private static final Path ZWISCHEN = Path.of("target", "bild-zwischenspeicher");
    private static final long MIB = 1L << 20;

    private static Boese boese(String name) {
        return BoeseBilder.alle().stream().filter(b -> b.name().equals(name)).findFirst().orElseThrow();
    }

    private static JdkLeser.Ergebnis lese(String name) {
        Boese b = boese(name);
        return JdkLeser.lese(b.datei().get(), b.endung().equals("png"));
    }

    /** Voreinstellung des JDK, gelesen bevor {@link JdkLeser} sie ausschaltet (nur im ersten Test der JVM gueltig). */
    private static final boolean VOREINSTELLUNG_ZWISCHENSPEICHER = ImageIO.getUseCache();

    private static final List<String> bericht = new ArrayList<>();

    private static void zeile(String s) {
        bericht.add(s);
    }

    private static void schreibe() {
        DateiTestHilfe.schreibeMessung("bild-t3-jdk-leser.txt", new ArrayList<>(bericht));
    }

    // ------------------------------------------------------------------------------------------- V-11

    @Test
    void v11a_pngLeserPruefungCrc() {
        List<String> gelesen = new ArrayList<>();
        for (String n : List.of("crc-falsch-idat", "crc-falsch-ihdr", "crc-falsch-nebenblock", "crc-falsch-iend")) {
            JdkLeser.Ergebnis e = lese(n);
            zeile("V-11a " + n + ": " + e.zeile());
            if (e.art() == JdkLeser.Art.GELESEN) {
                gelesen.add(n);
            }
        }
        zeile("V-11a vom JDK-PNG-Leser trotz falscher CRC gelesen: " + gelesen);
        schreibe();
        // Messwert (Temurin 21.0.13, V-11 bestaetigt): der PNG-Leser des JDK prueft keine CRC-32, kein Block mit
        // falscher Pruefsumme wird abgelehnt. Die Vorpruefung des Produkts muss deshalb jede CRC selbst pruefen (D-20).
        assertEquals(List.of("crc-falsch-idat", "crc-falsch-ihdr", "crc-falsch-nebenblock", "crc-falsch-iend"), gelesen,
                "der JDK-Leser liest Bloecke mit falscher Pruefsumme ohne Meldung");
    }

    @Test
    void v11b_abgeschnittenesJpeg_warnungOderAusnahme() {
        JdkLeser.Ergebnis j = lese("abgeschnitten-jpeg");
        JdkLeser.Ergebnis p = lese("abgeschnitten-png");
        JdkLeser.Ergebnis ohneEoi = lese("ohne-eoi");
        zeile("V-11b abgeschnitten-jpeg: " + j.zeile());
        zeile("V-11b abgeschnitten-png: " + p.zeile());
        zeile("V-11b ohne-eoi: " + ohneEoi.zeile());
        schreibe();
        // Der Leser liefert ein Bild und meldet hoechstens eine Warnung (oder lehnt ab): beides ist ohne die eigene
        // Vorpruefung (EOI Pflicht) und den Warnungs-Listener kein Schutz.
        // Messwert (Temurin 21.0.13, V-11 bestaetigt): fehlt das Ende, liefert der Leser das Bild und meldet nur eine
        // Warnung. Ohne den Warnungs-Listener und die Pflicht zum EOI in der Vorpruefung wuerde ein abgeschnittenes
        // JPEG halb gelesen (AK-11).
        assertEquals(JdkLeser.Art.GELESEN, ohneEoi.art(), ohneEoi.zeile());
        assertTrue(ohneEoi.warnungen() >= 1, ohneEoi.zeile());
        assertEquals(JdkLeser.Art.GELESEN, j.art(), j.zeile());
        assertTrue(j.warnungen() >= 1, "ein abgeschnittenes JPEG wird nur mit einer Warnung gelesen: " + j.zeile());
        assertEquals(JdkLeser.Art.ABGELEHNT, p.art(), "ein in den Bilddaten abgeschnittenes PNG lehnt der Leser ab");
    }

    private static List<String> dateien(Path ordner) throws IOException {
        if (!Files.isDirectory(ordner)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void v11c_zwischenspeicherDerEingabestroeme() throws IOException {
        Files.createDirectories(ZWISCHEN);
        boolean cacheVorher = ImageIO.getUseCache();
        File ordnerVorher = ImageIO.getCacheDirectory();
        zeile("V-11c Voreinstellung des JDK (vor JdkLeser, nur bei isoliertem Lauf dieser Klasse gueltig): useCache="
                + VOREINSTELLUNG_ZWISCHENSPEICHER);
        zeile("V-11c Stand beim Start des Tests: useCache=" + cacheVorher + " cacheDirectory="
                + (ordnerVorher == null ? "null (Temp-Ordner des Benutzers)" : "gesetzt"));
        byte[] png = Png.grau(40, 30).bytes();
        try {
            // Erst den Ordner auf target legen, dann erst einen Strom erzeugen: nichts im Temp-Ordner des Benutzers.
            ImageIO.setCacheDirectory(ZWISCHEN.toFile());
            ImageIO.setUseCache(true);
            List<String> vorher = dateien(ZWISCHEN);
            String artMit;
            List<String> waehrendMit;
            try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(png))) {
                artMit = in.getClass().getSimpleName();
                waehrendMit = dateien(ZWISCHEN);
            }
            List<String> nachherMit = dateien(ZWISCHEN);
            zeile("V-11c useCache=true: Strom=" + artMit + " Dateien im Zwischenordner waehrend=" + waehrendMit.size()
                    + " nach dem Schliessen=" + nachherMit.size() + " (vorher " + vorher.size() + ")");

            ImageIO.setUseCache(false);
            String artOhne;
            List<String> waehrendOhne;
            try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(png))) {
                artOhne = in.getClass().getSimpleName();
                waehrendOhne = dateien(ZWISCHEN);
            }
            zeile("V-11c useCache=false: Strom=" + artOhne + " Dateien waehrend=" + waehrendOhne.size());

            ImageIO.setUseCache(true);
            ImageIO.read(new ByteArrayInputStream(png));
            zeile("V-11c ImageIO.read(InputStream) mit useCache=true: Dateien danach=" + dateien(ZWISCHEN).size());

            schreibe();
            assertTrue(artMit.contains("FileCache"), "mit Zwischenspeicher legt createImageInputStream eine Datei an: "
                    + artMit);
            assertEquals(1, waehrendMit.size() - vorher.size(), "eine Zwischendatei, solange der Strom offen ist");
            assertTrue(artOhne.contains("MemoryCache"), "ohne Zwischenspeicher nur Speicher: " + artOhne);
            assertEquals(0, waehrendOhne.size() - vorher.size());
        } finally {
            ImageIO.setUseCache(cacheVorher);
            ImageIO.setCacheDirectory(ordnerVorher);
            ImageIO.setUseCache(false);
        }
        assertFalse(ImageIO.getUseCache(), "JdkLeser und Produkt lesen nur aus dem Speicher");
    }

    @Test
    void v11d_jdkLeserBenutztNurSpeicherStroeme_keineDateiImZwischenordner() throws IOException {
        Files.createDirectories(ZWISCHEN);
        List<String> vorher = dateien(ZWISCHEN);
        Boese b = boese("masse-20x20-png");
        JdkLeser.Ergebnis e = JdkLeser.lese(b.datei().get(), true);
        assertEquals(JdkLeser.Art.GELESEN, e.art());
        assertEquals(vorher, dateien(ZWISCHEN));
        ImageReader r = JdkLeser.leser(true);
        assertNotNull(r);
        assertEquals("com.sun.imageio.plugins.png.PNGImageReaderSpi", r.getOriginatingProvider().getClass().getName());
        r.dispose();
        ImageReader rj = JdkLeser.leser(false);
        assertNotNull(rj);
        assertEquals("com.sun.imageio.plugins.jpeg.JPEGImageReaderSpi",
                rj.getOriginatingProvider().getClass().getName());
        rj.dispose();
    }

    // ------------------------------------------------------------------------------------------- V-12

    /** Misst die groesste belegte Heap-Menge, solange der Aufrufer arbeitet (Abtastung alle 5 ms). */
    private static final class Spitze implements AutoCloseable {
        private volatile boolean laeuft = true;
        private volatile long max;
        private final Thread t;

        Spitze() {
            System.gc();
            Runtime rt = Runtime.getRuntime();
            max = rt.totalMemory() - rt.freeMemory();
            t = new Thread(() -> {
                while (laeuft) {
                    long benutzt = rt.totalMemory() - rt.freeMemory();
                    if (benutzt > max) {
                        max = benutzt;
                    }
                    try {
                        Thread.sleep(5);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }, "spitze");
            t.setDaemon(true);
            t.start();
        }

        long mib() {
            return max / MIB;
        }

        @Override
        public void close() {
            laeuft = false;
            try {
                t.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static byte[] png25(int farbtyp, int bittiefe, int interlace) {
        return Png.neu(5000, 5000, farbtyp, bittiefe, interlace).bytes();
    }

    /** Liest, wandelt in Graustufen und meldet Zahlen; faengt zu wenig Speicher ab (V-12, F-13). */
    private static String messeVolleDekodierung(String name, byte[] datei, boolean png) {
        long maxHeap = Runtime.getRuntime().maxMemory() / MIB;
        BufferedImage[] bild = new BufferedImage[1];
        String ergebnis;
        try (Spitze spitze = new Spitze()) {
            long t0 = System.nanoTime();
            JdkLeser.Ergebnis e = JdkLeser.lese(datei, png, bild);
            long t1 = System.nanoTime();
            if (e.art() != JdkLeser.Art.GELESEN) {
                ergebnis = name + ": " + e.zeile();
            } else {
                String typ = "Bildtyp=" + bild[0].getType() + " Raster=" + bild[0].getRaster().getDataBuffer()
                        .getClass().getSimpleName();
                byte[] grau = JdkLeser.grau(bild[0]);
                long t2 = System.nanoTime();
                ergebnis = name + ": gelesen " + e.breite() + "x" + e.hoehe() + " " + typ + " dateiMiB="
                        + datei.length / MIB + " dekodierenMs=" + (t1 - t0) / 1_000_000 + " grauMs="
                        + (t2 - t1) / 1_000_000 + " grauBytes=" + grau.length + " warnungen=" + e.warnungen();
            }
            bild[0] = null;
            ergebnis += " spitzeHeapMiB=" + spitze.mib() + " maxHeapMiB=" + maxHeap;
        } catch (OutOfMemoryError oom) {
            bild[0] = null;
            ergebnis = name + ": OutOfMemoryError bei maxHeapMiB=" + maxHeap;
        }
        System.gc();
        return ergebnis;
    }

    @Test
    void v12_fuenfundzwanzigMegapixel_dekodierenUndGraustufen() {
        long maxHeap = Runtime.getRuntime().maxMemory() / MIB;
        zeile("V-12 maxHeapMiB der Test-JVM=" + maxHeap);
        List<String> ergebnisse = new ArrayList<>();
        ergebnisse.add(messeVolleDekodierung("png-grau-8-25MP", png25(0, 8, 0), true));
        ergebnisse.add(messeVolleDekodierung("png-grau-8-adam7-25MP", png25(0, 8, 1), true));
        ergebnisse.add(messeVolleDekodierung("png-rgb-8-25MP", png25(2, 8, 0), true));
        ergebnisse.add(messeVolleDekodierung("png-rgba-8-25MP", png25(6, 8, 0), true));
        ergebnisse.add(messeVolleDekodierung("png-rgba-16-25MP", png25(6, 16, 0), true));
        ergebnisse.add(messeVolleDekodierung("jpeg-grau-25MP", Jpeg.baseline(5000, 5000, 1).bytes(), false));
        ergebnisse.add(messeVolleDekodierung("jpeg-ycbcr-25MP", Jpeg.baseline(5000, 5000, 3).bytes(), false));
        ergebnisse.forEach(JdkLeserMessungTest::zeile);
        schreibe();
        // Der Messtest selbst muss das 25-MP-Graubild immer schaffen; Zeile 2 bis 7 stehen im Bericht. Ein
        // OutOfMemoryError ist ein Messwert (Plan F-13: MAX_PIXEL senken), kein Testfehler, ausser bei grossem Heap.
        assertTrue(ergebnisse.get(0).contains("gelesen 5000x5000"), ergebnisse.get(0));
        if (maxHeap >= 2048) {
            ergebnisse.forEach(z -> assertFalse(z.contains("OutOfMemoryError"), z));
        }
    }
}
