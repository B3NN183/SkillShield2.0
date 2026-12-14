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
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter fuer den Schutz des Benutzerprofils bei Tests mit PDFBox (datei-import-pdf T-1, V-4, erweitert in T-2 nach
 * dem Hinweis von security): Die Standardzuordnung der Bibliothek liest die Schriften des Benutzers und schreibt
 * {@code .pdfbox.cache} in den Benutzerordner. Jede Testdatei in allen fuenf Modulen, die PDFBox laedt oder eine
 * Schriftzuordnung anstoesst, muss {@code PdfSchriftMapper.installieren()} oder
 * {@code PdfSchriftMapper.schriftenOhneSystem()} aufrufen. Gesucht wird im Quelltext ohne Kommentare und ohne
 * Zeichenketten (ein Wort in einem Kommentar oder einer Zeichenkette ist weder Ladeaufruf noch Schutz),
 * leerraumtolerant und auch in voll qualifizierter Schreibweise ({@code new org.apache.pdfbox.pdfparser.PDFParser
 * (...)}), mit statisch importiertem {@code loadPDF}, als Methodenreferenz ({@code Loader::loadPDF},
 * {@code PDFParser::new}, {@code PDFTextStripper::new}), seit datei-import-pdf T-4 (N-12) auch {@code new
 * PDDocument(...)} und die Durchgaenge aus {@code PdfMessEngines} ({@code TextDurchgang}, {@code ZeichenDurchgang},
 * {@code DoOhneBild}), sowie fuer {@code PDFRenderer},
 * {@code FontMappers.instance()},
 * {@code PDFontFactory.createFont}, {@code PDTrueTypeFont.load} und {@code PDType1CFont}. Die Ausnahmen gelten
 * nach Pfad relativ zum Modul ({@code skillshield-io/de/skillshield/io/pdf/PdfMessEngines.java}), nicht nach
 * Dateiname: reine Hilfsklassen ohne Ladeaufruf ({@code PdfMessEngines}, {@code PdfSchriftMapper}) und dieser Test. Der
 * Test prueft das Vorhandensein des Aufrufs, nicht dessen Reihenfolge im Quelltext; die Reihenfolge sichern die
 * Ladehilfen ({@code PdfMessHilfe}, {@code PdfPruefLese}), die vor jedem Laden aufrufen.
 */
class PdfSchriftMapperWaechterTest {

    /** Aufrufe, die PDFBox laden oder eine Schriftzuordnung anstossen (leerraumtolerant, auch voll qualifiziert). */
    private static final List<Pattern> LADEN = List.of(
            Pattern.compile("\\bnew\\s+(?:[\\w$]+\\s*\\.\\s*)*PDFParser\\s*\\("),
            Pattern.compile("\\bloadPDF\\s*\\("),
            Pattern.compile("\\bnew\\s+(?:[\\w$]+\\s*\\.\\s*)*PDFTextStripper(?:ByArea)?\\s*\\("),
            Pattern.compile("\\bPDType1Font\\s*\\("),
            Pattern.compile("\\bPDType0Font\\s*\\.\\s*load"),
            Pattern.compile("\\bnew\\s+(?:[\\w$]+\\s*\\.\\s*)*PDFRenderer\\s*\\("),
            Pattern.compile("\\bFontMappers\\s*\\.\\s*instance\\s*\\("),
            Pattern.compile("::\\s*loadPDF\\b"),
            Pattern.compile("\\bPDFParser\\s*::\\s*new\\b"),
            Pattern.compile("\\bPDFTextStripper(?:ByArea)?\\s*::\\s*new\\b"),
            Pattern.compile("\\bPDFRenderer\\s*::\\s*new\\b"),
            Pattern.compile("\\bPDFontFactory\\s*\\.\\s*createFont\\b"),
            Pattern.compile("\\bPDTrueTypeFont\\s*\\.\\s*load\\w*\\s*\\("),
            Pattern.compile("\\bPDType1CFont\\b"),
            Pattern.compile("\\bPDCIDFontType[02]\\w*\\s*\\("),
            // Erweitert durch datei-import-pdf T-4 (N-12, security-Hinweis zu T-2): ein Dokument von Hand und die
            // Durchgaenge und Hilfen aus PdfMessEngines stossen die Schriftzuordnung ebenfalls an.
            Pattern.compile("\\bnew\\s+(?:[\\w$]+\\s*\\.\\s*)*PDDocument\\s*\\("),
            Pattern.compile("\\bPDDocument\\s*::\\s*new\\b"),
            Pattern.compile("\\bnew\\s+(?:[\\w$]+\\s*\\.\\s*)*(?:TextDurchgang|ZeichenDurchgang|DoOhneBild|Nichts)"
                    + "\\s*\\("),
            Pattern.compile("\\b(?:TextDurchgang|ZeichenDurchgang|DoOhneBild)\\s*::\\s*new\\b"),
            Pattern.compile("\\bPdfMessEngines\\s*\\.\\s*\\w+\\s*::\\s*new\\b")
    );

    /** Der Schutz: ein echter Aufruf im Code (nicht im Kommentar oder in einer Zeichenkette). */
    private static final Pattern SCHUTZ = Pattern.compile(
            "\\bPdfSchriftMapper\\s*\\.\\s*(?:installieren|schriftenOhneSystem)\\s*\\(\\s*\\)");

    /** Ausnahmen nach Pfad: {@code <modul>/<Pfad unter src/test/java>}. */
    private static final Set<String> AUSNAHMEN = Set.of(
            "skillshield-io/de/skillshield/io/pdf/PdfMessEngines.java",
            "skillshield-io/de/skillshield/io/pdf/PdfSchriftMapper.java",
            "skillshield-io/de/skillshield/io/pdf/PdfSchriftMapperWaechterTest.java");

    /**
     * Entfernt Kommentare ({@code //}, {@code /* *}{@code /}) und Inhalte von Zeichen-, Zeichenketten- und
     * Textblock-Literalen; die Zeilenumbrueche bleiben.
     */
    static String ohneKommentareUndTexte(String q) {
        StringBuilder b = new StringBuilder(q.length());
        int i = 0;
        int n = q.length();
        while (i < n) {
            char c = q.charAt(i);
            if (c == '/' && i + 1 < n && q.charAt(i + 1) == '/') {
                while (i < n && q.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < n && q.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < n && !(q.charAt(i) == '*' && q.charAt(i + 1) == '/')) {
                    if (q.charAt(i) == '\n') {
                        b.append('\n');
                    }
                    i++;
                }
                i = Math.min(n, i + 2);
                b.append(' ');
            } else if (c == '"' && q.startsWith("\"\"\"", i)) {
                i += 3;
                while (i < n && !q.startsWith("\"\"\"", i)) {
                    if (q.charAt(i) == '\\') {
                        i++;
                    }
                    if (i < n && q.charAt(i) == '\n') {
                        b.append('\n');
                    }
                    i++;
                }
                i = Math.min(n, i + 3);
                b.append("\"\"");
            } else if (c == '"' || c == '\'') {
                char ende = c;
                i++;
                while (i < n && q.charAt(i) != ende && q.charAt(i) != '\n') {
                    if (q.charAt(i) == '\\') {
                        i++;
                    }
                    i++;
                }
                i = Math.min(n, i + 1);
                b.append(ende).append(ende);
            } else {
                b.append(c);
                i++;
            }
        }
        return b.toString();
    }

    /** Verstoesse einer Datei: {@code pfad} ist {@code <modul>/<Pfad unter src/test/java>}. */
    static List<String> verstoesse(String pfad, String text) {
        List<String> v = new ArrayList<>();
        if (AUSNAHMEN.contains(pfad)) {
            return v;
        }
        String code = ohneKommentareUndTexte(text);
        boolean laedt = LADEN.stream().anyMatch(p -> p.matcher(code).find());
        boolean schuetzt = SCHUTZ.matcher(code).find();
        if (laedt && !schuetzt) {
            v.add(pfad + ": laedt PDFBox ohne PdfSchriftMapper");
        }
        return v;
    }

    private static List<String> pruefe(String modul, Path wurzel) {
        List<String> alle = new ArrayList<>();
        if (!Files.isDirectory(wurzel)) {
            return alle;
        }
        try (Stream<Path> s = Files.walk(wurzel)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                String relativ = wurzel.relativize(p).toString().replace('\\', '/');
                alle.addAll(verstoesse(modul + "/" + relativ, Files.readString(p, StandardCharsets.UTF_8)));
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
            v.addAll(pruefe(modul, Path.of("..", modul, "src", "test", "java")));
        }
        assertEquals(List.of(), v);
    }

    @Test
    void selbsttest_ohneSchutzWirdErkannt_mitSchutzNicht() {
        assertFalse(verstoesse("m/A.java", "x = new PDFParser(r);").isEmpty());
        assertFalse(verstoesse("m/A.java", "Loader.loadPDF(b);").isEmpty());
        assertTrue(verstoesse("m/A.java", "PdfSchriftMapper.installieren(); Loader.loadPDF(b);").isEmpty());
        assertTrue(verstoesse("m/A.java", "PdfSchriftMapper.schriftenOhneSystem(); new PDFParser(r);").isEmpty());
        assertTrue(verstoesse("m/A.java", "kein Laden").isEmpty());
    }

    @Test
    void selbsttest_vollQualifizierteAufrufeUndLeerraumWerdenErkannt() {
        assertFalse(verstoesse("m/A.java", "new org.apache.pdfbox.pdfparser.PDFParser(r);").isEmpty());
        assertFalse(verstoesse("m/A.java", "new org . apache.pdfbox.pdfparser.PDFParser (r);").isEmpty());
        assertFalse(verstoesse("m/A.java", "new\n  PDFParser\n(r);").isEmpty());
        assertFalse(verstoesse("m/A.java", "org.apache.pdfbox.Loader.loadPDF (b);").isEmpty());
        assertFalse(verstoesse("m/A.java", "Loader . loadPDF(b);").isEmpty());
        assertFalse(verstoesse("m/A.java", "new org.apache.pdfbox.text.PDFTextStripper (  );").isEmpty());
        assertFalse(verstoesse("m/A.java", "PDType0Font . load(d, s);").isEmpty());
    }

    @Test
    void selbsttest_staticImportVonLoadPdf() {
        assertFalse(verstoesse("m/A.java",
                "import static org.apache.pdfbox.Loader.loadPDF;\nclass A { void f() { loadPDF(b); } }").isEmpty());
    }

    @Test
    void selbsttest_rendererUndSchriftzuordnungWerdenErfasst() {
        assertFalse(verstoesse("m/A.java", "new PDFRenderer(d);").isEmpty());
        assertFalse(verstoesse("m/A.java", "new org.apache.pdfbox.rendering.PDFRenderer (d);").isEmpty());
        assertFalse(verstoesse("m/A.java", "FontMappers.instance();").isEmpty());
        assertFalse(verstoesse("m/A.java", "FontMappers . instance ( );").isEmpty());
        assertTrue(verstoesse("m/A.java", "PdfSchriftMapper.installieren(); FontMappers.instance();").isEmpty());
    }

    @Test
    void selbsttest_methodenreferenzenUndWeitereSchriftEinstiegspunkte() {
        assertFalse(verstoesse("m/A.java", "Function<byte[], PDDocument> f = Loader::loadPDF;").isEmpty());
        assertFalse(verstoesse("m/A.java", "f = org.apache.pdfbox.Loader :: loadPDF;").isEmpty());
        assertFalse(verstoesse("m/A.java", "Function<RandomAccessRead, PDFParser> f = PDFParser::new;").isEmpty());
        assertFalse(verstoesse("m/A.java", "Supplier<PDFTextStripper> s = PDFTextStripper :: new;").isEmpty());
        assertFalse(verstoesse("m/A.java", "Function<PDDocument, PDFRenderer> r = PDFRenderer::new;").isEmpty());
        assertFalse(verstoesse("m/A.java", "PDFontFactory.createFont(d);").isEmpty());
        assertFalse(verstoesse("m/A.java", "PDTrueTypeFont . load (d, f, e);").isEmpty());
        assertFalse(verstoesse("m/A.java", "PDType1CFont f = null;").isEmpty());
        assertFalse(verstoesse("m/A.java", "new PDCIDFontType2 (d, c);").isEmpty());
        assertTrue(verstoesse("m/A.java", "PdfSchriftMapper.installieren(); f = PDFParser::new;").isEmpty());
        assertTrue(verstoesse("m/A.java", "// f = PDFParser::new;").isEmpty());
    }

    /**
     * Erweitert durch datei-import-pdf T-4 (N-12): genau der Fall aus dem security-Hinweis zu T-2 - ein Dokument von
     * Hand ({@code new PDDocument()}) und ein Durchgang aus {@code PdfMessEngines}, ohne die Zuordnung zu schuetzen.
     */
    @Test
    void selbsttest_n12_neuesDokumentUndDurchgaengeAusDenMessEnginesWerdenErkannt() {
        String fall = "PDDocument d = new PDDocument(); d.addPage(new PDPage());\n"
                + "new PdfMessEngines.TextDurchgang(true).lies(d);";
        assertFalse(verstoesse("m/A.java", fall).isEmpty(), "der Fall aus dem security-Hinweis");
        assertTrue(verstoesse("m/A.java", "PdfSchriftMapper.installieren();\n" + fall).isEmpty());
        assertFalse(verstoesse("m/A.java", "PDDocument d = new PDDocument();").isEmpty());
        assertFalse(verstoesse("m/A.java", "new org.apache.pdfbox.pdmodel.PDDocument ( );").isEmpty());
        assertFalse(verstoesse("m/A.java", "new\n PDDocument\n(b);").isEmpty());
        assertFalse(verstoesse("m/A.java", "Supplier<PDDocument> s = PDDocument::new;").isEmpty());
        assertFalse(verstoesse("m/A.java", "new TextDurchgang(false);").isEmpty());
        assertFalse(verstoesse("m/A.java", "new PdfMessEngines.ZeichenDurchgang();").isEmpty());
        assertFalse(verstoesse("m/A.java", "new PdfMessEngines . DoOhneBild (e);").isEmpty());
        assertFalse(verstoesse("m/A.java", "Supplier<Object> s = PdfMessEngines.ZeichenDurchgang::new;").isEmpty());
        assertFalse(verstoesse("m/A.java", "Supplier<Object> s = ZeichenDurchgang :: new;").isEmpty());
        assertTrue(verstoesse("m/A.java", "// new PDDocument();").isEmpty());
        assertTrue(verstoesse("m/A.java", "String s = \"new PDDocument()\";").isEmpty());
        assertTrue(verstoesse("m/A.java", "PdfSchriftMapper.schriftenOhneSystem(); new PDDocument();").isEmpty());
        assertTrue(verstoesse("m/A.java", "var d = PdfMessHilfe.streng(b);").isEmpty(),
                "die Ladehilfen schuetzen selbst");
    }

    @Test
    void selbsttest_nurKommentarOderZeichenketteSchuetztNicht() {
        assertFalse(verstoesse("m/A.java", "// PdfSchriftMapper.installieren();\nnew PDFParser(r);").isEmpty());
        assertFalse(verstoesse("m/A.java", "/* PdfSchriftMapper.installieren(); */ new PDFParser(r);").isEmpty());
        assertFalse(verstoesse("m/A.java", "/** {@code PdfSchriftMapper.installieren()} */\nnew PDFParser(r);")
                .isEmpty());
        assertFalse(verstoesse("m/A.java", "String s = \"PdfSchriftMapper.installieren()\"; new PDFParser(r);")
                .isEmpty());
        assertFalse(verstoesse("m/A.java", "String s = \"\"\"\n PdfSchriftMapper.installieren()\n\"\"\"; "
                + "new PDFParser(r);").isEmpty());
        assertTrue(verstoesse("m/A.java", "PdfSchriftMapper . installieren ( ); new PDFParser(r);").isEmpty(),
                "ein echter Aufruf mit Leerraum schuetzt");
    }

    @Test
    void selbsttest_ladeaufrufNurImKommentarOderInEinerZeichenketteIstKeiner() {
        assertTrue(verstoesse("m/A.java", "// new PDFParser(r);").isEmpty());
        assertTrue(verstoesse("m/A.java", "/* Loader.loadPDF(b); */").isEmpty());
        assertTrue(verstoesse("m/A.java", "String s = \"new PDFParser(\";").isEmpty());
        assertTrue(verstoesse("m/A.java", "String url = \"http://x\"; // new PDFParser(r)").isEmpty());
        assertFalse(verstoesse("m/A.java", "String url = \"http://x\"; new PDFParser(r);").isEmpty(),
                "der doppelte Schraegstrich in einer Zeichenkette beginnt keinen Kommentar");
    }

    @Test
    void selbsttest_ausnahmenGeltenNachPfadNichtNachDateiname() {
        String ausnahme = "skillshield-io/de/skillshield/io/pdf/PdfMessEngines.java";
        assertTrue(verstoesse(ausnahme, "new PDFParser(r);").isEmpty(), "benannter Pfad ist ausgenommen");
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/PdfMessEngines.java", "new PDFParser(r);").isEmpty(),
                "gleicher Dateiname in einem anderen Modul ist nicht ausgenommen");
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/PdfMessEngines.java", "new PDFParser(r);").isEmpty(),
                "gleicher Dateiname in einem anderen Paket ist nicht ausgenommen");
        assertFalse(verstoesse("PdfMessEngines.java", "new PDFParser(r);").isEmpty(), "nur der Dateiname gilt nicht");
    }
}
