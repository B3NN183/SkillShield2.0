package de.skillshield.io.bild;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Hauptklasse der zweiten JVM der Guetemessung (datei-import-screenshots T-5, V-8, V-12): erkennt Pruefbilder mit einer
 * Einstellung und schreibt je Bild nur Zahlen und einen Abdruck des Textes (nie den Text), am Ende die Spitzenwerte des
 * Prozesses. Aufruf: {@code <Einstellung> <Ausgabedatei> <Bilddatei>...}. Nur Testcode; sie schreibt nur in die
 * genannte Ausgabedatei unter {@code target}.
 */
public final class OcrKindProzess {

    private OcrKindProzess() { }

    /** Ein Pfad aus den Argumenten muss unter dem Arbeitsordner der Messung liegen, sonst bricht der Prozess ab. */
    private static Path unterArbeitsordner(String pfad) {
        Path p = Path.of(pfad).toAbsolutePath().normalize();
        if (!p.startsWith(OcrMessHilfe.ARBEIT.toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("Pfad liegt nicht im Arbeitsordner der Messung");
        }
        return p;
    }

    /** Einstiegspunkt der zweiten JVM. */
    public static void main(String[] args) throws IOException {
        // Erst die Programmbibliothek laden (stellt JNA ein, bevor irgendeine JNA-Klasse laedt), dann der Rest.
        OcrMessHilfe.api();
        OcrMessHilfe.Einstellung e = OcrMessHilfe.Einstellung.aus(args[0]);
        Path aus = unterArbeitsordner(args[1]);
        List<String> zeilen = new ArrayList<>();
        for (int i = 2; i < args.length; i++) {
            Path datei = unterArbeitsordner(args[i]);
            long t0 = System.nanoTime();
            OcrMessHilfe.Grau grau = OcrMessHilfe.ausBytes(OcrMessHilfe.lies(datei));
            long t1 = System.nanoTime();
            OcrMessHilfe.Erkannt r = OcrMessHilfe.erkenne(e, grau);
            zeilen.add(datei.getFileName() + "\t" + grau.breite() + "x" + grau.hoehe() + "\t"
                    + OcrMessHilfe.abdruck(r.text()) + "\t" + r.text().length() + "\t" + (t1 - t0) / 1_000_000 + "\t"
                    + r.nanosVorbereitung() / 1_000_000 + "\t" + r.nanosErkennen() / 1_000_000);
        }
        long[] spitzen = OcrMessHilfe.prozessSpitzen();
        zeilen.add("SPITZE\t" + (spitzen.length == 2 ? spitzen[0] + "\t" + spitzen[1] : "-\t-") + "\t"
                + OcrMessHilfe.heapSpitze() + "\t" + Runtime.getRuntime().maxMemory() + "\t"
                + Runtime.getRuntime().availableProcessors());
        Files.write(aus, (String.join("\n", zeilen) + "\n").getBytes(StandardCharsets.UTF_8));
    }
}
