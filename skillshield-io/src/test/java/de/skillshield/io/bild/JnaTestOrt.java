package de.skillshield.io.bild;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Der Ort von {@code jnidispatch.dll} fuer die Tests von datei-import-screenshots T-8 (N-41 Nr. 1): Solange die IT die
 * Datei nicht am festen Ort abgelegt hat, liegt eine byte-gleiche Kopie aus dem JNA-JAR unter {@code target}. Die Hilfe
 * zeigt JNA (ueber die vier festen Eigenschaften) dorthin, bevor die erste JNA-Klasse laedt. Nur Testcode; geschrieben
 * wird nur unter {@code target}, nie am festen Ort und nie in einen Ordner, der nach dem Test geloescht wird (eine
 * geladene DLL laesst sich unter Windows nicht loeschen).
 */
final class JnaTestOrt {

    private static final Path ORDNER = Path.of("target", "datei-messung", "t8", "jna-ort");
    private static Path bereit;

    private JnaTestOrt() { }

    /** Der absolute Ordner mit der Kopie; legt sie an, wenn sie fehlt, und stellt JNA darauf ein. */
    static synchronized Path ordner() throws IOException {
        if (bereit == null) {
            Path ordner = ORDNER.toAbsolutePath();
            if (!Files.isRegularFile(ordner.resolve("jnidispatch.dll"))) {
                try {
                    TesseractOrt.jnidispatchKopie(ordner);
                } catch (URISyntaxException e) {
                    throw new IOException("Fundort von JNA nicht lesbar");
                }
            }
            TesseractProbe.jnaEinstellen(ordner);
            bereit = ordner;
        }
        return bereit;
    }

    /** Ob {@code jnidispatch.dll} am festen Ort liegt (nur Dateiattribut; dann laeuft der Standardweg). */
    static boolean amFestenOrt() {
        return Files.isRegularFile(TesseractOrt.ORDNER.resolve("jnidispatch.dll"));
    }
}
