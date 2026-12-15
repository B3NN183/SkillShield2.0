package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Klassenpfad nach dem Einbinden von JNA (datei-import-screenshots T-2, N-3 Nr. 1, AK-51): Von Tess4J und den Paketen,
 * die seine POM nennt, ist nichts im Klassenpfad von skillshield-app (auch nicht im Test-Klassenpfad), PDFBox gibt es
 * nur einmal (3.0.5), JNA nur in der freigegebenen Fassung 5.19.1. Geprueft werden die Namen der JAR-Dateien (ueber
 * die Manifeste) und die Ladbarkeit einzelner Klassen; es wird keine Klasse initialisiert. Der Gegenstand ist der
 * Maven-Klassenpfad ({@code mvn dependency:tree} zeigt dasselbe); die startbare JAR prueft {@link TexterkennungJarIT}.
 */
class TexterkennungKlassenpfadTest {

    private static List<String> jarNamen() throws IOException {
        List<String> namen = new ArrayList<>();
        for (URL url : Collections.list(TexterkennungKlassenpfadTest.class.getClassLoader()
                .getResources("META-INF/MANIFEST.MF"))) {
            String s = url.toString();
            int bis = s.indexOf(".jar!");
            if (bis > 0) {
                namen.add(s.substring(s.lastIndexOf('/', bis) + 1, bis + 4));
            }
        }
        return namen;
    }

    @Test
    void kein_Tess4J_keinZusatzpaketDerPom_imKlassenpfad() throws IOException {
        List<String> verboten = new ArrayList<>();
        for (String n : jarNamen()) {
            for (String teil : List.of("tess4j", "lept4j", "slf4j", "logback", "jai-imageio", "commons-io",
                    "jboss-vfs", "jbig2", "pdfbox-tools", "jna-platform")) {
                if (n.startsWith(teil)) {
                    verboten.add(n);
                }
            }
        }
        assertEquals(List.of(), verboten);
    }

    @Test
    void pdfboxNurEinmalInDerFreigegebenenFassung_jnaInDerFreigegebenen() throws IOException {
        List<String> namen = jarNamen();
        assertEquals(List.of("pdfbox-3.0.5.jar"), namen.stream().filter(n -> n.startsWith("pdfbox-3")).toList());
        assertEquals(1, namen.stream().filter(n -> n.startsWith("pdfbox-io-")).count());
        assertEquals(List.of("jna-5.19.1.jar"), namen.stream().filter(n -> n.startsWith("jna-")).toList());
    }

    @Test
    void klassenDerAusgeschlossenenPaketeLassenSichNichtLaden() {
        ClassLoader l = TexterkennungKlassenpfadTest.class.getClassLoader();
        for (String name : List.of("net.sourceforge.tess4j.ITessAPI", "net.sourceforge.tess4j.util.LoadLibs",
                "net.sourceforge.lept4j.Pix", "org.slf4j.LoggerFactory", "org.apache.commons.io.FileUtils",
                "org.jboss.vfs.VFS", "com.github.jaiimageio.impl.plugins.tiff.TIFFImageReader",
                "com.sun.jna.platform.win32.Kernel32")) {
            assertThrows(ClassNotFoundException.class, () -> Class.forName(name, false, l), name);
        }
    }
}
