package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.Test;

/**
 * Inhalt der startbaren JAR nach dem Einbinden von JNA (datei-import-screenshots T-2, D-31, N-3 Nr. 1; AK-51, AK-54):
 * Keine native Datei (JNA entpackte sonst {@code jnidispatch.dll} in den Temp-Ordner, V-3), kein Paket von Tess4J oder
 * eines seiner Zusatzpakete (alle sind ausgeschlossen), keine zweite PDFBox, kein Sprachmodell. Laeuft nach
 * {@code package} (Lauf {@code jar-tests}); heisst {@code ...IT}, weil die JAR vorher nicht existiert.
 */
class TexterkennungJarIT {

    /** Eintragsanfaenge, die nicht in der JAR stehen duerfen (Tess4J und alles, was seine POM nennt). */
    private static final List<String> AUSGESCHLOSSEN = List.of("net/sourceforge/", "org/slf4j/",
            "org/apache/commons/io/", "org/jboss/", "com/github/jaiimageio/", "com/ochafik/",
            "org/apache/pdfbox/tools/", "org/apache/pdfbox/jbig2/",
            "META-INF/maven/net.sourceforge.tess4j/", "META-INF/maven/net.sourceforge.lept4j/",
            "META-INF/maven/commons-io/", "META-INF/maven/org.slf4j/", "META-INF/maven/org.jboss/",
            "META-INF/maven/com.github.jai-imageio/", "tessdata/");

    private static List<String> namen() throws IOException {
        String wert = System.getProperty("skillshield.jar");
        assertTrue(wert != null && Files.isRegularFile(Path.of(wert)),
                "skillshield.jar fehlt (nur im Lauf jar-tests nach package vorhanden)");
        List<String> namen = new ArrayList<>();
        try (JarFile jar = new JarFile(wert)) {
            jar.stream().map(ZipEntry::getName).forEach(namen::add);
        }
        return namen;
    }

    @Test
    void keineNativeDateiInDerJar_nichtVonJnaUndNichtVonSonstwem() throws IOException {
        List<String> native_ = namen().stream().filter(n -> {
            String k = n.toLowerCase(Locale.ROOT);
            return k.endsWith(".dll") || k.endsWith(".so") || k.endsWith(".jnilib") || k.endsWith(".dylib")
                    || k.endsWith(".a") || k.endsWith(".exe") || k.contains("jnidispatch");
        }).toList();
        assertEquals(List.of(), native_, "D-31: keine native Datei in der JAR (FlatLaf ist schon ausgeschlossen)");
    }

    @Test
    void jnaIstDrin_dieAusgeschlossenenZusatzpaketeVonTess4JNicht() throws IOException {
        List<String> namen = namen();
        assertTrue(namen.contains("com/sun/jna/Native.class"), "JNA ist in der JAR");
        assertTrue(namen.contains("com/sun/jna/Library.class"));
        List<String> da = new ArrayList<>();
        for (String n : namen) {
            for (String a : AUSGESCHLOSSEN) {
                if (n.startsWith(a)) {
                    da.add(n);
                }
            }
        }
        assertEquals(List.of(), da, "AK-51: ausgeschlossene Pakete und Tess4J selbst sind nicht in der JAR");
    }

    @Test
    void keineSprachmodelle_keineTraineddata() throws IOException {
        assertEquals(List.of(), namen().stream().filter(n -> n.endsWith(".traineddata")).toList());
    }

    @Test
    void keineZweiteFassungDerPdfBibliothek_jedeKlasseNurEinmal() throws IOException {
        // Die Fassung 3.0.5 sichern der Klassenpfad-Test (ein Jar, feste Version) und die Positivliste; hier zaehlt
        // die JAR: Eine zweite Fassung brachte doppelte Eintraege mit (Shade nimmt dann nur den ersten).
        List<String> namen = namen();
        assertEquals(namen.size(), namen.stream().distinct().count(), "doppelte Eintraege");
        assertTrue(namen.contains("org/apache/pdfbox/pdmodel/PDDocument.class"));
    }
}
