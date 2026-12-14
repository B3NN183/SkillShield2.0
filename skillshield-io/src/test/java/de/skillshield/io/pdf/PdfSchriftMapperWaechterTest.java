package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter fuer den Schutz des Benutzerprofils bei Tests mit PDFBox (datei-import-pdf T-1, V-4, Security-Hinweis):
 * Die Standardzuordnung der Bibliothek liest die Schriften des Benutzers und schreibt {@code .pdfbox.cache} in den
 * Benutzerordner. Jede Testdatei in io, ui und app, die PDFBox laedt (Aufruf von {@code new PDFParser},
 * {@code Loader.loadPDF}, {@code new PDFTextStripper}, Erzeugen einer Schrift), muss
 * {@code PdfSchriftMapper.installieren()} oder {@code PdfSchriftMapper.schriftenOhneSystem()} aufrufen. Die
 * Ladehilfe {@code PdfMessHilfe} tut das in jedem Ladeaufruf selbst. Ausgenommen sind nur reine Hilfsklassen ohne
 * Ladeaufruf ({@code PdfMessEngines}, die nur Unterklassen enthaelt; {@code PdfSchriftMapper} selbst) und dieser Test.
 * Der Test prueft das Vorhandensein des Aufrufs, nicht dessen Reihenfolge im Quelltext; die Reihenfolge sichert die
 * Ladehilfe, die vor jedem Laden aufruft.
 */
class PdfSchriftMapperWaechterTest {

    private static final List<String> LADEN = List.of("new PDFParser(", "Loader.loadPDF(", "new PDFTextStripper(",
            "PDType1Font(", "PDType0Font.load");
    private static final List<String> AUSNAHMEN = List.of("PdfMessEngines.java", "PdfSchriftMapper.java",
            "PdfSchriftMapperWaechterTest.java");

    static List<String> verstoesse(String datei, String text) {
        List<String> v = new ArrayList<>();
        boolean laedt = LADEN.stream().anyMatch(text::contains);
        boolean schuetzt = text.contains("PdfSchriftMapper.installieren()")
                || text.contains("PdfSchriftMapper.schriftenOhneSystem()");
        if (laedt && !schuetzt && !AUSNAHMEN.contains(datei)) {
            v.add(datei + ": laedt PDFBox ohne PdfSchriftMapper");
        }
        return v;
    }

    private static List<String> pruefe(Path wurzel) {
        List<String> alle = new ArrayList<>();
        if (!Files.isDirectory(wurzel)) {
            return alle;
        }
        try (Stream<Path> s = Files.walk(wurzel)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                alle.addAll(verstoesse(p.getFileName().toString(), Files.readString(p, StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return alle;
    }

    @Test
    void jedeTestdateiMitPdfboxLadeaufrufSchuetztDasProfil() {
        assertTrue(Files.isDirectory(Path.of("src", "test", "java")), "Test laeuft im Modulordner");
        List<String> v = new ArrayList<>();
        for (String modul : List.of("skillshield-io", "skillshield-ui", "skillshield-app", "skillshield-core",
                "skillshield-vault")) {
            v.addAll(pruefe(Path.of("..", modul, "src", "test", "java")));
        }
        assertEquals(List.of(), v);
    }

    @Test
    void selbsttest_ohneSchutzWirdErkannt_mitSchutzNicht() {
        assertFalse(verstoesse("A.java", "x = new PDFParser(r);").isEmpty());
        assertFalse(verstoesse("A.java", "Loader.loadPDF(b);").isEmpty());
        assertTrue(verstoesse("A.java", "PdfSchriftMapper.installieren(); Loader.loadPDF(b);").isEmpty());
        assertTrue(verstoesse("A.java", "kein Laden").isEmpty());
    }
}
