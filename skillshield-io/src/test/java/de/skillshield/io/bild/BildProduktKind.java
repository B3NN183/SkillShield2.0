package de.skillshield.io.bild;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Hauptklasse der zweiten JVM der Messungen mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 6 und 7; AK-23,
 * AK-74): liest Bilddateien ueber {@link BildDatei} mit der {@link TesseractAnbindung} des Produkts und schreibt je
 * Bild nur eine Zeile mit Name der Datei, Ausgang (GELADEN oder M-Nummer), einem Abdruck des Textes (SHA-256, nie der
 * Text), der Zahl der Zeichen und der Dauer; am Ende die Spitzen von Heap und Zahl der haengenden Faeden. Aufruf:
 * {@code <Ausgabedatei> <Bilddatei>...}. Alle Pfade muessen unter {@code target/datei-messung/t13} des Arbeitsordners
 * liegen, sonst bricht der Prozess ab. Der Prozess schreibt nur die Ausgabedatei. Nur Testcode.
 */
public final class BildProduktKind {

    /** Der Arbeitsordner der Messungen, relativ zum Modulordner. */
    static final Path ARBEIT = Path.of("target", "datei-messung", "t13");

    private static final int PNG_KENNUNG = 0x89;
    private static final int ABDRUCK_LAENGE = 16;
    private static final long NANOS_JE_MILLIS = 1_000_000L;
    private static final String SPITZE = "SPITZE";

    private BildProduktKind() { }

    private static Path unterArbeitsordner(String pfad) {
        Path p = Path.of(pfad).toAbsolutePath().normalize();
        if (!p.startsWith(ARBEIT.toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("Pfad liegt nicht im Arbeitsordner der Messung");
        }
        return p;
    }

    private static String abdruck(String text) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h).substring(0, ABDRUCK_LAENGE);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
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

    /** Einstiegspunkt der zweiten JVM. */
    public static void main(String[] args) throws IOException {
        Path aus = unterArbeitsordner(args[0]);
        de.skillshield.io.Texterkennung erkennung = BildPruefbilder.texterkennungAm(TesseractOrt.ORDNER);
        List<String> zeilen = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            Path datei = unterArbeitsordner(args[i]);
            byte[] bytes = Files.readAllBytes(datei);
            Dateiformat format = bytes.length > 0 && (bytes[0] & 0xFF) == PNG_KENNUNG ? Dateiformat.PNG
                    : Dateiformat.JPEG;
            long t0 = System.nanoTime();
            String ausgang = "GELADEN";
            String text = "";
            try {
                text = BildDatei.lesen(bytes, format, erkennung).text();
            } catch (DateiAbgelehnt e) {
                ausgang = "M-" + e.grund().nummer();
            }
            long ms = (System.nanoTime() - t0) / NANOS_JE_MILLIS;
            zeilen.add(datei.getFileName() + "\t" + ausgang + "\t" + abdruck(text) + "\t" + text.length() + "\t" + ms);
        }
        zeilen.add(SPITZE + "\t" + heapSpitze() + "\t" + Runtime.getRuntime().maxMemory() + "\t"
                + Runtime.getRuntime().availableProcessors() + "\t" + BildDatei.haengende());
        Files.write(aus, (String.join("\n", zeilen) + "\n").getBytes(StandardCharsets.UTF_8));
        // ein haengender Erkennungsfaden ist ein Daemon; der Prozess endet trotzdem sofort
        System.exit(0);
    }
}
