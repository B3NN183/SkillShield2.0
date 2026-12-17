package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.BildProbeQuellen;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [L] Die Liste der Bildleser des JDK und die Ablehnung eines fremden Anbieters (datei-import-screenshots T-12a;
 * N-72, N-80 Nr. 3, N-81, N-125 Nr. 1). Es wird nie echt erkannt: Geladen wird mit fester Ausgabe der Texterkennung.
 * Der fremde Anbieter hat denselben Klassennamen wie der PNG-Anbieter des JDK, liegt aber in einem anderen Klassenlader
 * und damit in einem anderen Modul; er wird zur Laufzeit übersetzt (mit {@code --patch-module}, sonst verweigert der
 * Übersetzer den Paketnamen) und in einer zweiten JVM angemeldet. Die Probe zählt, wie oft er einen Leser erzeugen
 * sollte; sie prüft den Zähler selbst mit einem absichtlichen Aufruf.
 */
class BildLeserIT {

    private static final String QUELLE_FREMD = """
            package com.sun.imageio.plugins.png;

            import java.io.IOException;
            import java.util.Locale;
            import javax.imageio.ImageReader;
            import javax.imageio.spi.ImageReaderSpi;
            import javax.imageio.stream.ImageInputStream;

            public class PNGImageReaderSpi extends ImageReaderSpi {
                public static int erzeugt;

                public PNGImageReaderSpi() {
                    super("fremd", "1", new String[] {"png"}, new String[] {"png"}, new String[] {"image/png"},
                            "fremd.Leser", new Class<?>[] {ImageInputStream.class}, null, false, null, null, null,
                            null, false, null, null, null, null);
                }

                @Override
                public boolean canDecodeInput(Object s) {
                    return true;
                }

                @Override
                public ImageReader createReaderInstance(Object e) throws IOException {
                    erzeugt++;
                    throw new IOException();
                }

                @Override
                public String getDescription(Locale l) {
                    return "fremd";
                }
            }
            """;

    @TempDir
    Path wurzel;

    @Test
    void dieAngemeldetenBildleserDesJdkSindAlleImModulDesJdkUndEnthaltenPngUndJpeg() throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));

        ZweiteJvm.Ergebnis e = BildItHilfe.startProbe(jvm, BildItHilfe.klassenpfad(), List.of(),
                BildProbe.MODUS_LESER);

        assertEquals(0, e.code(), e.fehlerausgabe());
        assertEquals("", e.fehlerausgabe());
        List<String> zeilen = e.standardausgabe().lines().toList();
        assertTrue(zeilen.contains("leser=" + BildProbe.ANBIETER_PNG + "|jdk=true"), "PNG-Anbieter des JDK");
        assertTrue(zeilen.contains("leser=com.sun.imageio.plugins.jpeg.JPEGImageReaderSpi|jdk=true"),
                "JPEG-Anbieter des JDK");
        assertTrue(zeilen.stream().allMatch(z -> z.endsWith("|jdk=true")), "kein Leser ausserhalb des JDK: " + zeilen);
        // Gemessen unter Temurin 21.0.13: genau diese sechs Anbieter; eine Aenderung des JDK faellt hier auf
        assertEquals(List.of("BMP", "GIF", "JPEG", "PNG", "TIFF", "WBMP"), zeilen.stream()
                .map(z -> z.substring(z.lastIndexOf('.', z.indexOf("ImageReaderSpi")) + 1,
                        z.indexOf("ImageReaderSpi")))
                .toList(), "die Liste der Bildleser des JDK");
        BildItHilfe.bericht("bild-t12a-leser.txt", zeilen);
    }

    @Test
    void einFremderAnbieterMitDemKlassennamenDesJdkWirdNieBenutztUndOhneJdkAnbieterGibtEsM7() throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "der Test braucht ein JDK mit Compiler");
        Path quelle = Files.createDirectories(wurzel.resolve("fremd-quelle").resolve("com").resolve("sun")
                .resolve("imageio").resolve("plugins").resolve("png"));
        Path datei = Files.writeString(quelle.resolve("PNGImageReaderSpi.java"), QUELLE_FREMD,
                StandardCharsets.UTF_8);
        Path klassen = Files.createDirectory(wurzel.resolve("fremd-klassen"));
        int code = compiler.run(null, null, null, "--patch-module", "java.desktop=" + wurzel.resolve("fremd-quelle"),
                "-d", klassen.toString(), datei.toString());
        assertEquals(0, code, "der fremde Anbieter laesst sich uebersetzen");
        Path bilder = Files.createDirectory(wurzel.resolve("bilder"));
        Files.write(bilder.resolve("basis.png"), BildProbeQuellen.pngEinfach());
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));

        ZweiteJvm.Ergebnis e = BildItHilfe.startProbe(jvm, BildItHilfe.klassenpfad(), List.of(),
                BildProbe.MODUS_FREMD, klassen.toString(), bilder.toString());

        assertEquals(0, e.code(), e.fehlerausgabe());
        assertEquals("", e.standardausgabe());
        assertEquals("", e.fehlerausgabe());
        assertEquals(List.of(), jvm.spuren(), "nichts in Arbeits-, Temp- und Heimordner");
    }
}
