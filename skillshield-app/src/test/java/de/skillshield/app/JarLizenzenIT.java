package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.Test;

/**
 * Lizenztexte der Bibliotheken in der startbaren JAR (datei-import-pdf T-1, Plan D-25, V-15, AK-45, AK-46): Die
 * Eintraege {@code META-INF/LICENSE} der drei PDFBox-JARs und von FlatLaf heissen gleich; ohne Gegenmassnahme gewaenne
 * beim Zusammenfuehren still der erste. Geprueft wird: {@code META-INF/LICENSE} der JAR ist byte-gleich zu dem von
 * FlatLaf (und damit {@code Lizenz-FlatLaf.txt} im Paket richtig), die Originaleintraege der vier Bibliotheken
 * ({@code NOTICE}, {@code DEPENDENCIES}, {@code LICENSE.txt}, {@code NOTICE.txt}) stehen nicht unter ihrem Namen in
 * der JAR, und unter {@code META-INF/lizenzen/} liegen alle Lizenz- und NOTICE-Texte vollstaendig, byte-gleich zu den
 * Eintraegen der Bibliotheks-JARs und zu den Kopien in {@code src/main/lizenzen}. Laeuft nach {@code package}
 * (Lauf {@code jar-tests}); heisst {@code ...IT}, weil die JAR vorher nicht existiert (Abweichung vom Namen im Plan).
 */
class JarLizenzenIT {

    /** Ziel in der JAR, Quellklasse, Name des Eintrags in der Bibliothek, Kopie unter {@code src/main/lizenzen}. */
    private record Eintrag(String imJar, Class<?> klasse, String imOriginal, String kopie) { }

    private static final List<Eintrag> EINTRAEGE = List.of(
            new Eintrag("META-INF/lizenzen/pdfbox/pdfbox/LICENSE", org.apache.pdfbox.pdmodel.PDDocument.class,
                    "META-INF/LICENSE", "pdfbox/LICENSE"),
            new Eintrag("META-INF/lizenzen/pdfbox/pdfbox/NOTICE", org.apache.pdfbox.pdmodel.PDDocument.class,
                    "META-INF/NOTICE", "pdfbox/NOTICE"),
            new Eintrag("META-INF/lizenzen/pdfbox/fontbox/LICENSE", org.apache.fontbox.ttf.TrueTypeFont.class,
                    "META-INF/LICENSE", "fontbox/LICENSE"),
            new Eintrag("META-INF/lizenzen/pdfbox/fontbox/NOTICE", org.apache.fontbox.ttf.TrueTypeFont.class,
                    "META-INF/NOTICE", "fontbox/NOTICE"),
            new Eintrag("META-INF/lizenzen/pdfbox/pdfbox-io/LICENSE", org.apache.pdfbox.io.RandomAccessRead.class,
                    "META-INF/LICENSE", "pdfbox-io/LICENSE"),
            new Eintrag("META-INF/lizenzen/pdfbox/pdfbox-io/NOTICE", org.apache.pdfbox.io.RandomAccessRead.class,
                    "META-INF/NOTICE", "pdfbox-io/NOTICE"),
            new Eintrag("META-INF/lizenzen/commons-logging/LICENSE.txt",
                    org.apache.commons.logging.LogFactory.class, "META-INF/LICENSE.txt",
                    "commons-logging/LICENSE.txt"),
            new Eintrag("META-INF/lizenzen/commons-logging/NOTICE.txt", org.apache.commons.logging.LogFactory.class,
                    "META-INF/NOTICE.txt", "commons-logging/NOTICE.txt"),
            // Erweitert durch datei-import-screenshots T-2 (D-31, AK-51): Lizenztexte von JNA (Apache-2.0, F-10)
            new Eintrag("META-INF/lizenzen/jna/LICENSE", com.sun.jna.Native.class, "META-INF/LICENSE",
                    "jna/LICENSE"),
            new Eintrag("META-INF/lizenzen/jna/AL2.0", com.sun.jna.Native.class, "META-INF/AL2.0", "jna/AL2.0"));

    private static Path jarPfad() {
        String wert = System.getProperty("skillshield.jar");
        assertTrue(wert != null && Files.isRegularFile(Path.of(wert)),
                "skillshield.jar fehlt (nur im Lauf jar-tests nach package vorhanden)");
        return Path.of(wert);
    }

    private static byte[] eintrag(Path jar, String name) throws IOException {
        try (JarFile f = new JarFile(jar.toFile())) {
            ZipEntry e = f.getEntry(name);
            if (e == null) {
                return null;
            }
            try (InputStream in = f.getInputStream(e)) {
                return in.readAllBytes();
            }
        }
    }

    private static Path jarDerKlasse(Class<?> c) throws Exception {
        return Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    @Test
    void metaInfLicense_istDieVonFlatLaf_unverfaelscht() throws Exception {
        byte[] flatlaf = eintrag(jarDerKlasse(com.formdev.flatlaf.FlatLightLaf.class), "META-INF/LICENSE");
        assertNotNull(flatlaf, "FlatLaf liefert META-INF/LICENSE");
        assertArrayEquals(flatlaf, eintrag(jarPfad(), "META-INF/LICENSE"),
                "META-INF/LICENSE der startbaren JAR ist byte-gleich zu dem von FlatLaf");
    }

    @Test
    void lizenzUndNoticeDerVierBibliotheken_stehenVollstaendigUnterEigenenNamen() throws Exception {
        List<String> fehler = new ArrayList<>();
        for (Eintrag e : EINTRAEGE) {
            byte[] original = eintrag(jarDerKlasse(e.klasse()), e.imOriginal());
            byte[] inJar = eintrag(jarPfad(), e.imJar());
            byte[] kopie = Files.readAllBytes(Path.of("src", "main", "lizenzen", e.kopie()));
            if (original == null || inJar == null || original.length == 0) {
                fehler.add(e.imJar() + ": fehlt");
            } else if (!java.util.Arrays.equals(original, inJar) || !java.util.Arrays.equals(original, kopie)) {
                fehler.add(e.imJar() + ": nicht byte-gleich");
            }
        }
        assertEquals(List.of(), fehler);
    }

    @Test
    void originalnamenDerBibliotheken_stehenNichtInDerJar() throws Exception {
        Map<String, String> verboten = Map.of(
                "META-INF/NOTICE", "NOTICE der PDFBox-JARs",
                "META-INF/DEPENDENCIES", "DEPENDENCIES der PDFBox-JARs",
                "META-INF/LICENSE.txt", "LICENSE.txt von commons-logging",
                "META-INF/NOTICE.txt", "NOTICE.txt von commons-logging",
                // Erweitert durch datei-import-screenshots T-2: die Lizenzdateien von JNA
                "META-INF/AL2.0", "AL2.0 von JNA",
                "META-INF/LGPL2.1", "LGPL2.1 von JNA (gewaehlt ist Apache-2.0, F-10)");
        for (Map.Entry<String, String> v : verboten.entrySet()) {
            assertFalse(eintrag(jarPfad(), v.getKey()) != null, v.getValue() + " darf nicht unter dem Originalnamen "
                    + "stehen (sie wuerden sich mit anderen gleichnamigen Eintraegen mischen)");
        }
    }

    @Test
    void keineDoppeltenEintraegeUndKeineLogbindungenOderOptionalenTeile() throws Exception {
        List<String> namen = new ArrayList<>();
        try (JarFile jar = new JarFile(jarPfad().toFile())) {
            jar.stream().map(ZipEntry::getName).forEach(namen::add);
        }
        assertEquals(namen.size(), namen.stream().distinct().count(), "doppelte Eintraege");
        for (String n : namen) {
            assertFalse(n.startsWith("org/bouncycastle/") || n.startsWith("org/apache/logging/")
                    || n.startsWith("org/slf4j/") || n.startsWith("org/apache/log4j/"),
                    "AK-45: keine optionale Abhaengigkeit und keine Protokollbindung in der JAR: " + n);
        }
        assertTrue(namen.contains("org/apache/pdfbox/pdmodel/PDDocument.class"));
        assertTrue(namen.contains("org/apache/fontbox/ttf/TrueTypeFont.class"));
        assertTrue(namen.contains("org/apache/pdfbox/io/RandomAccessRead.class"));
        assertTrue(namen.contains("org/apache/commons/logging/LogFactory.class"));
        assertTrue(namen.contains("org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf"),
                "die eingebaute Ersatzschrift ist in der JAR");
    }
}
