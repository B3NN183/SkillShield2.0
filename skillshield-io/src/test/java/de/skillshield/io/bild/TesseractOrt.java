package de.skillshield.io.bild;

import com.sun.jna.Native;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

/**
 * Der feste Ort von Tesseract auf dem Pruefrechner und die Kopie von {@code jnidispatch.dll} fuer die Messungen von
 * datei-import-screenshots T-2 (D-23, F-11). Nur Testcode: Der Ort ist Konstante, keine Umgebungsvariable und keine
 * Eigenschaft fliesst ein. {@code jnidispatch.dll} liegt dort nicht; die Messungen legen eine Kopie aus dem
 * JNA-JAR in einen Ordner unter {@code target} und zeigen JNA dorthin (Ersatz fuer den festen Ort, den nur die IT
 * einrichten kann). Es wird nichts nach {@code C:\Program Files} geschrieben.
 */
public final class TesseractOrt {

    /** Ordner der Programmbibliothek und ihrer DLLs. */
    public static final Path ORDNER = Path.of("C:\\Program Files\\Tesseract-OCR");

    /** Name der Programmbibliothek. */
    public static final String BIBLIOTHEK = "libtesseract-5.dll";

    /** Eintrag der nativen Datei von JNA fuer Windows 64 Bit im JNA-JAR. */
    private static final String JNIDISPATCH_IM_JAR = "com/sun/jna/win32-x86-64/jnidispatch.dll";

    private TesseractOrt() { }

    /** Pfad der Programmbibliothek. */
    public static Path bibliothek() {
        return ORDNER.resolve(BIBLIOTHEK);
    }

    /** Ordner der Sprachmodelle. */
    public static Path tessdata() {
        return ORDNER.resolve("tessdata");
    }

    /** Ob Programmbibliothek und die Modelle {@code deu} und {@code eng} am festen Ort liegen (nur Dateiattribute). */
    public static boolean vorhanden() {
        return Files.isRegularFile(bibliothek())
                && Files.isRegularFile(tessdata().resolve("deu.traineddata"))
                && Files.isRegularFile(tessdata().resolve("eng.traineddata"));
    }

    /** Der Fundort des JNA-JAR (Klasse wird nur gefunden, nicht initialisiert). */
    public static Path jnaJar() throws java.net.URISyntaxException {
        return Path.of(Native.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    /**
     * Legt {@code jnidispatch.dll} (Windows 64 Bit) aus dem JNA-JAR in den Zielordner (unter {@code target}).
     *
     * @return der Ordner (fuer {@code jna.boot.library.path})
     */
    public static Path jnidispatchKopie(Path zielOrdner) throws IOException, java.net.URISyntaxException {
        Files.createDirectories(zielOrdner);
        Path ziel = zielOrdner.resolve("jnidispatch.dll");
        try (JarFile jar = new JarFile(jnaJar().toFile())) {
            ZipEntry e = jar.getEntry(JNIDISPATCH_IM_JAR);
            if (e == null) {
                throw new IOException("jnidispatch.dll fehlt im JNA-JAR");
            }
            try (InputStream in = jar.getInputStream(e)) {
                Files.write(ziel, in.readAllBytes());
            }
        }
        return zielOrdner;
    }
}
