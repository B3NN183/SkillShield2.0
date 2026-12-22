package de.skillshield.io.bild;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * Testhilfe fuer die Pruefung des festen Ortes (datei-import-screenshots T-8, installationspaket T-3): ein
 * nachgestellter Ort und eine Abfrage, die die Zahl der Anfragen zaehlt und das Fehlschlagen einer Groessenabfrage
 * einstellbar macht. Rechte und Besitzer gibt es seit installationspaket T-3 nicht mehr. Nur Testcode.
 */
final class OrtTestHilfe {

    /** Die Abfrage: echte Dateiattribute fuer Vorhandensein und Groesse, dazu ein Zaehler und eine Fehlerstelle. */
    static final class Abfrage implements OrtPruefung.Abfrage {
        final Set<Path> groesseWirft = new HashSet<>();
        final Set<Path> gefragt = new HashSet<>();
        /** Die Zahl aller Abfragen an diese Attrappe (AK-33/AK-20: vor dem ersten Erkennen 0). */
        int anfragen;

        @Override
        public boolean istDatei(Path p) {
            anfragen++;
            gefragt.add(p);
            return Files.isRegularFile(p);
        }

        @Override
        public boolean istOrdner(Path p) {
            anfragen++;
            gefragt.add(p);
            return Files.isDirectory(p);
        }

        @Override
        public long groesse(Path p) throws IOException {
            anfragen++;
            gefragt.add(p);
            if (groesseWirft.contains(p)) {
                throw new IOException("Attrappe");
            }
            return Files.size(p);
        }
    }

    private OrtTestHilfe() { }

    /** Legt einen vollstaendigen, erfundenen Ort an: Programmbibliothek, {@code jnidispatch.dll} und zwei Modelle. */
    static Path ortAnlegen(Path wurzel) throws IOException {
        Files.createDirectories(wurzel.resolve("tessdata"));
        for (String name : new String[] {"libtesseract-5.dll", "jnidispatch.dll", "tessdata/deu.traineddata",
            "tessdata/eng.traineddata"}) {
            Files.write(wurzel.resolve(name), new byte[] {1, 2, 3});
        }
        return wurzel;
    }
}
