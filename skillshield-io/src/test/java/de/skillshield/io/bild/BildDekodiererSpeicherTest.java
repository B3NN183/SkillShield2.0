package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BoeseBilder.Boese;
import de.skillshield.io.bild.Graustufen.Graubild;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Speicher und Bildschirm (datei-import-screenshots T-7, AK-39, AK-58, V-12 Dekodier-Teil): Ein Bild mit genau 25
 * Millionen Pixeln wird in der Speichereinstellung des Testlaufs dekodiert und in Graustufen gewandelt, ohne
 * {@code OutOfMemoryError}; der Spitzenverbrauch des Java-Heaps steht in {@code target/datei-messung}. Der Test setzt
 * {@code java.awt.headless}; ob der Prozess wirklich ohne Bildschirm laeuft, haengt von der Reihenfolge der Testklassen
 * ab und wird hier nicht behauptet (AK-58: {@code BildDekodiererWaechterTest} prueft, dass die Produktklassen keine
 * Bildschirmklassen benutzen; der Lauf in der zweiten JVM ist Sache von T-12). Nach dem Gebrauch werden Kernbytes und
 * Grauwerte ueberschrieben.
 */
class BildDekodiererSpeicherTest {

    private static final long MIB = 1L << 20;
    private static final long GIB = 1L << 30;
    private static final long NANOS_JE_MS = 1_000_000L;
    private static final int KANTE = 5000;

    @BeforeAll
    static void ohneBildschirm() {
        System.setProperty("java.awt.headless", "true");
    }

    private static long heapSpitze() {
        long summe = 0;
        for (MemoryPoolMXBean p : ManagementFactory.getMemoryPoolMXBeans()) {
            if (p.getType() == MemoryType.HEAP && p.getPeakUsage() != null) {
                summe += p.getPeakUsage().getUsed();
            }
        }
        return summe;
    }

    private static void spitzeZuruecksetzen() {
        System.gc();
        for (MemoryPoolMXBean p : ManagementFactory.getMemoryPoolMXBeans()) {
            if (p.getType() == MemoryType.HEAP) {
                p.resetPeakUsage();
            }
        }
    }

    private static void messe(String name, String endung, byte[] datei, List<String> bericht)
            throws DateiAbgelehnt {
        spitzeZuruecksetzen();
        long start = System.nanoTime();
        Kernbild k = VorpruefungHilfe.pruefen(endung, datei, VorpruefungHilfe.frist(120));
        long nachVorpruefung = System.nanoTime();
        BufferedImage bild = BildDekodierer.dekodieren(k, VorpruefungHilfe.frist(120));
        long nachDekodieren = System.nanoTime();
        Graubild g = Graustufen.aus(bild, Graustufen.faktor(bild.getWidth(), bild.getHeight()),
                VorpruefungHilfe.frist(120));
        long ende = System.nanoTime();
        long spitze = heapSpitze();
        assertEquals(KANTE, g.breite(), name);
        assertEquals(KANTE, g.hoehe(), name);
        assertEquals(1, Graustufen.faktor(KANTE, KANTE), "bei genau MAX_PIXEL gilt Faktor 1");
        assertEquals((long) KANTE * KANTE, g.grau().length, name);
        k.ueberschreiben();
        g.ueberschreiben();
        for (int i = 0; i < k.kernbytes().length; i += 4099) {
            assertEquals(0, k.kernbytes()[i]);
        }
        for (int i = 0; i < g.grau().length; i += 4099) {
            assertEquals(0, g.grau()[i]);
        }
        bericht.add(name + ": Datei " + datei.length / MIB + " MiB, Typ des Bildes " + bild.getType()
                + ", Spitze des Java-Heaps " + spitze / MIB + " MiB, Vorpruefung "
                + (nachVorpruefung - start) / NANOS_JE_MS + " ms, Dekodieren "
                + (nachDekodieren - nachVorpruefung) / NANOS_JE_MS + " ms, Graustufen "
                + (ende - nachDekodieren) / NANOS_JE_MS + " ms");
    }

    @Test
    void fuenfundzwanzigMegapixel_passenInDenSpeicher_ohneBildschirm() throws DateiAbgelehnt {
        List<String> bericht = new ArrayList<>();
        bericht.add("Bericht T-7 (AK-39, AK-58): 25 000 000 Pixel, Vorpruefung, Dekodieren, Graustufen");
        bericht.add("Hoechster Heap des Laufs (Runtime.maxMemory): " + Runtime.getRuntime().maxMemory() / MIB + " MiB");
        Boese grau = DekodierHilfe.boese("masse-5000x5000-png");
        messe("PNG grau 8 Bit " + KANTE + "x" + KANTE, "png", grau.datei().get(), bericht);
        long spitzeGrau = heapSpitze();
        byte[] ycbcr = Jpeg.baseline(KANTE, KANTE, 3).bytes();
        assertTrue(ycbcr.length < 10 * MIB, "die Datei bleibt unter der Dateigrenze: " + ycbcr.length);
        messe("JPEG YCbCr " + KANTE + "x" + KANTE, "jpg", ycbcr, bericht);
        long spitze = Math.max(spitzeGrau, heapSpitze());
        bericht.add("Spitze ueber beide Faelle: " + spitze / MIB + " MiB");
        DateiTestHilfe.schreibeMessung("bild-t7-speicher.txt", bericht);
        assertTrue(spitze < Runtime.getRuntime().maxMemory(), "Spitze " + spitze / MIB + " MiB");
        assertTrue(spitze < GIB, "unter 1 GiB: " + spitze / MIB + " MiB");
    }
}
