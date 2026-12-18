package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateien;
import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import de.skillshield.io.bild.BildKindStart.Lauf;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * [T] Laufzeit mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 7; AK-74, AK-39, G-123): Ein Bild mit 1.920
 * mal 1.080 Pixeln wird in hoechstens 15 Sekunden geladen (Halt, wenn nicht; in T-5 1,4 s), ein Bild mit
 * 25.000.000 Pixeln, duenn beschrieben, in hoechstens 60 Sekunden (in T-5 3,1 s). Ein 25-Megapixel-Bild, dicht
 * beschrieben, braucht in T-5 rund 285 Sekunden zum Erkennen: Das Produkt bricht nach der Frist von 60 Sekunden mit
 * M-21 ab ({@link #bekannteGrenzeG123_eineVolleSeiteIn25MegapixelnWirdNachDerFristMitM21Abgelehnt}), ohne Absturz und
 * ohne Speichermangel (kein {@code OutOfMemoryError}: die Spitze des Heaps liegt weit unter der Grenze; ein
 * Speichermangel wuerde ebenfalls zu M-21 fuehren und wird darum an der Dauer und am Heap unterschieden). Die grossen
 * Bilder laufen in einer zweiten JVM mit {@code -Xmx1g} (der Standard des Programms), nur mit
 * {@code -Dskillshield.guete.voll=true}. Zeiten stehen einzeln in den Berichten {@code laufzeit-*.txt} unter
 * {@code target/datei-messung/t13}; sie gelten nur fuer den leeren Pruef-PC. Einen echt haengenden nativen Aufruf
 * (G-116) kann dieser Test nicht herstellen: nicht geprueft.
 */
class BildLaufzeitTest {

    private static final long MAX_FULL_HD_MILLIS = 15_000;
    private static final long MAX_25MP_MILLIS = 60_000;
    private static final long FRIST_MILLIS = BildDatei.MAX_DAUER_SEKUNDEN * 1_000L;
    /** Die Frist plus der Nachlauf von 2 Sekunden der Fassade und eine Reserve fuer das Aufraeumen. */
    private static final long MAX_NACH_FRIST_MILLIS = FRIST_MILLIS + 10_000;
    private static final int MIN_ZEICHEN = 1_000;
    private static final long MIB = 1024L * 1024;
    private static final int PROZESS_MINUTEN = 6;
    private static final String XMX = "1g";
    private static final int HEAP_ANTEIL_GRENZE = 2;

    private static Path schreibe(String name, byte[] bytes) throws IOException {
        Path ordner = Files.createDirectories(BildProduktKind.ARBEIT.resolve("gross"));
        return Files.write(ordner.resolve(name), bytes);
    }

    private static String umgebung() {
        Runtime rt = Runtime.getRuntime();
        return "Betriebssystem " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + ", JDK " + System.getProperty("java.vendor") + " " + System.getProperty("java.version")
                + ", Prozessoren der JVM " + rt.availableProcessors();
    }

    @Test
    void fullHdMitEtwa500Woertern_wirdInHoechstens15SekundenGeladen_AK74() {
        EchteErkennung.voraussetzung();
        byte[] bild = GuetemessungGrossbild.fullHd();
        long t0 = System.nanoTime();
        Produkt kalt = BildGueteLauf.lese(bild, "fullhd");
        long kaltMs = (System.nanoTime() - t0) / 1_000_000;
        long t1 = System.nanoTime();
        Produkt warm = BildGueteLauf.lese(bild, "fullhd");
        long warmMs = (System.nanoTime() - t1) / 1_000_000;
        BildGueteLauf.bericht("laufzeit-fullhd.txt", List.of(umgebung(),
                "Full HD " + GuetemessungGrossbild.FHD_BREITE + "x" + GuetemessungGrossbild.FHD_HOEHE + " mit dem "
                        + "Produkt (T-5: 1,4 s): erster Aufruf mit Laden der Bibliothek " + kaltMs
                        + " ms, zweiter Aufruf " + warmMs + " ms, erkannte Woerter " + kalt.woerter() + ", Zeichen "
                        + kalt.text().length()));
        assertEquals(Ausgang.GELADEN, kalt.ausgang());
        assertEquals(Ausgang.GELADEN, warm.ausgang());
        assertTrue(kalt.text().length() > MIN_ZEICHEN, "es wurde Text gelesen (wie in T-5: mehr als 1000 Zeichen)");
        assertTrue(kaltMs <= MAX_FULL_HD_MILLIS, "Halt: Full HD dauert laenger als 15 s (AK-74)");
        assertTrue(warmMs <= MAX_FULL_HD_MILLIS, "Halt: Full HD (zweiter Aufruf) dauert laenger als 15 s");
    }

    @Test
    void fuenfundzwanzigMegapixelDuennBeschrieben_wirdInHoechstens60SekundenGeladen_AK74() throws IOException {
        EchteErkennung.voraussetzung();
        Assumptions.assumeTrue(BildGueteLauf.voll(),
                "25-Megapixel-Laeufe nur mit -D" + BildGueteLauf.EIGENSCHAFT_VOLL + "=true (uebersprungen)");
        byte[] bild = GuetemessungGrossbild.megapixel25Duenn();
        assertTrue(bild.length <= Dateien.MAX_BILDDATEI, "die Datei liegt unter der Grenze von M-4");
        Lauf l = BildKindStart.starte("mp-duenn", XMX, Map.of(), PROZESS_MINUTEN, List.of(schreibe("duenn.png", bild)));
        BildKindStart.Zeile z = l.zeilen().get(0);
        BildGueteLauf.bericht("laufzeit-25mp-duenn.txt", List.of(umgebung(),
                "25 Megapixel duenn mit dem Produkt (T-5: 3,1 s): Ausgang " + z.ausgang() + ", Dauer " + z.millis()
                        + " ms, Zeichen " + z.zeichen() + ", Dateigroesse Bytes " + bild.length + ", Heap-Spitze MiB "
                        + l.heapSpitze() / MIB + ", Heap-Grenze MiB " + l.heapMax() / MIB));
        assertEquals("GELADEN", z.ausgang(), "das duenn beschriebene Bild wird geladen");
        assertEquals(0, l.heimEintraege(), "der Heim-Ordner der zweiten JVM bleibt leer");
        assertTrue(z.millis() <= MAX_25MP_MILLIS, "Halt: 25 Megapixel (duenn) dauern laenger als 60 s (AK-74)");
        assertTrue(l.heapSpitze() < l.heapMax() / HEAP_ANTEIL_GRENZE, "kein Speichermangel (AK-39)");
    }

    @Test
    void bekannteGrenzeG123_eineVolleSeiteIn25MegapixelnWirdNachDerFristMitM21Abgelehnt() throws IOException {
        EchteErkennung.voraussetzung();
        Assumptions.assumeTrue(BildGueteLauf.voll(),
                "der Lauf dauert ueber 60 s: nur mit -D" + BildGueteLauf.EIGENSCHAFT_VOLL + "=true (uebersprungen)");
        byte[] bild = GuetemessungGrossbild.megapixel25Dicht();
        assertTrue(bild.length <= Dateien.MAX_BILDDATEI, "die Datei liegt unter der Grenze von M-4");
        Lauf l = BildKindStart.starte("mp-dicht", XMX, Map.of(), PROZESS_MINUTEN, List.of(schreibe("dicht.png", bild)));
        BildKindStart.Zeile z = l.zeilen().get(0);
        BildGueteLauf.bericht("laufzeit-25mp-dicht.txt", List.of(umgebung(),
                "25 Megapixel dicht mit dem Produkt (T-5: Erkennen allein 284,7 s, Vorgabe 60 s): Ausgang "
                        + z.ausgang() + ", Dauer bis zur Ablehnung " + z.millis() + " ms (Frist " + FRIST_MILLIS
                        + " ms), haengende Erkennungsfaeden danach " + l.haengende() + ", Dateigroesse Bytes "
                        + bild.length + ", Heap-Spitze MiB " + l.heapSpitze() / MIB + ", Heap-Grenze MiB "
                        + l.heapMax() / MIB + ", Dauer des ganzen Prozesses " + l.wandMillis() + " ms"));
        assertEquals("M-21", z.ausgang(), "die volle Seite wird nach der Frist mit M-21 abgelehnt (G-123)");
        assertTrue(z.millis() >= FRIST_MILLIS - 1_000, "die Ablehnung kommt erst nach der Frist, nicht vorher");
        assertTrue(z.millis() <= MAX_NACH_FRIST_MILLIS, "die Ablehnung kommt kurz nach der Frist");
        assertEquals(0, l.haengende(), "die native Erkennung wurde ueber den Monitor abgebrochen");
        assertEquals(0, l.heimEintraege(), "der Heim-Ordner der zweiten JVM bleibt leer");
        assertTrue(l.heapSpitze() < l.heapMax() / HEAP_ANTEIL_GRENZE, "kein Speichermangel: M-21 kam von der Frist");
    }
}
