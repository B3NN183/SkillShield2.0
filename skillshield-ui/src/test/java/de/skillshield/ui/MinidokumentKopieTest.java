package de.skillshield.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die beiden Kopien von {@code Minidokument} (datei-import-stufe1 T-5, Plan Kap. 8): Das Modul io hat kein Test-JAR,
 * also haben ui und app je eine kleine Kopie des Bausteins; dieser Test vergleicht ihre Quelltexte zeilenweise, ausser
 * der Paketzeile. Zusaetzlich baut er mit der Kopie von ui ein Dokument und prueft, dass es ein Archiv mit den
 * drei Teilen ist (ob io es laedt, zeigen die Tests von {@code Sitzung}). Nur Testcode, nur erfundene Werte.
 */
class MinidokumentKopieTest {

    private static final Path UI = Path.of("src", "test", "java", "de", "skillshield", "ui", "Minidokument.java");
    private static final Path APP = Path.of("..", "skillshield-app", "src", "test", "java", "de", "skillshield",
            "app", "Minidokument.java");

    private static List<String> zeilen(Path datei) throws IOException {
        return Files.readAllLines(datei, StandardCharsets.UTF_8);
    }

    @Test
    void beideKopienSindBisAufDiePaketzeileZeilengleich() throws IOException {
        List<String> ui = zeilen(UI);
        List<String> app = zeilen(APP);

        assertEquals(ui.size(), app.size());
        assertEquals("package de.skillshield.ui;", ui.get(0));
        assertEquals("package de.skillshield.app;", app.get(0));
        for (int i = 1; i < ui.size(); i++) {
            assertEquals(ui.get(i), app.get(i), "Zeile " + (i + 1));
        }
    }

    // Erweitert durch datei-import-stufe1 T-6: auch die Excel-Tabellen des Bausteins sind Archive mit ihren Teilen
    @Test
    void dieExcelTabellenDesMinidokumentsSindArchiveMitDenTeilen() {
        for (byte[] xlsx : List.of(Minidokument.xlsx("eins", "zwei"), Minidokument.xlsxInline("eins"),
                Minidokument.xlsxMitAutor("autor", "eins"), Minidokument.xlsxMitFormel("eins"),
                Minidokument.xlsxMitBlattname("Name", "eins"), Minidokument.xlsxMitAusgeblendetemBlatt("a", "b"))) {
            assertEquals('P', xlsx[0]);
            assertEquals('K', xlsx[1]);
            String roh = new String(xlsx, StandardCharsets.ISO_8859_1);
            for (String name : List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
                    "xl/worksheets/sheet1.xml")) {
                assertTrue(roh.contains(name), name);
            }
        }
    }

    @Test
    void dasMinidokumentIstEinZipMitDenDreiTeilen() throws IOException {
        byte[] docx = Minidokument.docx("eins", "zwei");

        assertTrue(docx.length > 100);
        assertEquals('P', docx[0]);
        assertEquals('K', docx[1]);
        String roh = new String(docx, StandardCharsets.ISO_8859_1);
        for (String name : List.of("[Content_Types].xml", "_rels/.rels", "word/document.xml")) {
            assertTrue(roh.contains(name), name);
        }
    }
}
