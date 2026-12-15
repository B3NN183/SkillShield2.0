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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter fuer {@code pdf/PdfLeser.java} (datei-import-pdf Plan Kap. 9, OF-4, D-16, D-23, N-8, AK-47): In der einzigen
 * Klasse mit Bibliotheksnamen steht genau ein Ladeaufruf aus {@code byte[]}, streng ({@code parse(false)}) und mit
 * reiner Speicher-Zwischenablage; im statischen Initialisierer stehen zuerst die drei Protokoll-Abschaltungen, dann die
 * eigene Schriftzuordnung. Verboten sind alle Wege, die eine Datei oeffnen, speichern, darstellen, entschluesseln,
 * ein Bild entpacken, einen Anhang oeffnen, das Netz oder einen Prozess benutzen oder etwas ausgeben. Gesucht wird im
 * Quelltext ohne Kommentare und ohne Zeichenketten und mit Wortgrenzen; jede Regel hat einen Selbsttest. Alle anderen
 * Klassen des Pakets kennen die Bibliothek nicht und geben nichts aus.
 */
class PdfWaechterTest {

    private static final Path PAKET = Path.of("src", "main", "java", "de", "skillshield", "io", "pdf");

    /** Verbotene Namen; {@code \b} Wortgrenze, {@code \w*} beliebige Fortsetzung des Namens. */
    private static final List<String> VERBOTEN = List.of("File", "Path", "Paths", "Files", "\\w*File\\w*",
            "\\w*MemoryMapped\\w*", "\\w*TempFile\\w*", "\\w*ScratchFile\\w*", "setupMixed", "save\\w*",
            "PDFRenderer", "\\w*Printer\\w*", "getXFA", "PDXFAResource", "\\w*FDF\\w*", "getEmbeddedFile\\w*",
            "PDImageXObject", "getImage\\w*", "createInputStream", "createRawInputStream", "createOutputStream",
            "createRawOutputStream", "toByteArray", "decrypt\\w*", "StandardDecryptionMaterial",
            "FileSystemFontProvider", "ProcessBuilder", "Runtime", "Desktop", "printStackTrace", "getResource\\w*");

    /** Verbotene Zeichenfolgen mit Punkt (Namensraeume, Standardstroeme). */
    private static final List<String> VERBOTEN_PUNKT = List.of("java\\s*\\.\\s*net\\b", "System\\s*\\.\\s*out\\b",
            "System\\s*\\.\\s*err\\b");

    /** Die Regeln, die fuer jede Klasse des Pakets gelten. */
    private static final List<String> AUCH_ANDERE = List.of("java\\s*\\.\\s*net\\b", "System\\s*\\.\\s*out\\b",
            "System\\s*\\.\\s*err\\b", "printStackTrace", "ProcessBuilder", "Runtime", "Desktop", "getResource\\w*");

    static String code(Path datei) {
        try {
            return PdfSchriftMapperWaechterTest.ohneKommentareUndTexte(Files.readString(datei,
                    StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Die Verstoesse im Quelltext {@code code} (schon ohne Kommentare und Zeichenketten). */
    static List<String> verstoesse(String code) {
        List<String> v = new ArrayList<>();
        for (String name : VERBOTEN) {
            if (Pattern.compile("\\b" + name + "\\b").matcher(code).find()) {
                v.add(name);
            }
        }
        for (String p : VERBOTEN_PUNKT) {
            if (Pattern.compile(p).matcher(code).find()) {
                v.add(p);
            }
        }
        return v;
    }

    private static int zahl(String code, String regex) {
        Matcher m = Pattern.compile(regex).matcher(code);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }

    private static final String LESER = code(PAKET.resolve("PdfLeser.java"));

    @Test
    void pdfLeser_hatGenauEinenLadeaufrufAusBytes_streng_mitSpeicherZwischenablage() {
        assertEquals(1, zahl(LESER, "\\bnew\\s+PDFParser\\s*\\("), "genau ein Parser");
        assertEquals(1, zahl(LESER, "\\.\\s*parse\\s*\\(\\s*false\\s*\\)"), "parse(false), nie nachsichtig");
        assertEquals(0, zahl(LESER, "\\.\\s*parse\\s*\\(\\s*true\\s*\\)"));
        assertEquals(0, zahl(LESER, "\\.\\s*parse\\s*\\(\\s*\\)"));
        assertEquals(1, zahl(LESER, "createMemoryOnlyStreamCache\\s*\\("), "Zwischenablage im Arbeitsspeicher");
        assertEquals(0, zahl(LESER, "\\bLoader\\b"), "kein Laden ueber Datei oder Pfad");
        assertEquals(0, zahl(LESER, "\\bPDDocument\\s*\\.\\s*load"));
        assertEquals(1, zahl(LESER, "new\\s+RandomAccessReadBuffer\\s*\\(\\s*b\\s*\\)"), "der Puffer kommt aus byte[]");
    }

    @Test
    void pdfLeser_statischerInitialisierer_erstProtokollAus_dannEigeneSchriftzuordnung() {
        int block = LESER.indexOf("static {");
        assertTrue(block > 0, "statischer Initialisierer");
        String initialisierer = LESER.substring(block, LESER.indexOf("private PdfLeser()"));
        assertEquals(1, zahl(initialisierer, "Level\\.OFF"));
        assertEquals(1, zahl(initialisierer, "setUseParentHandlers\\s*\\(\\s*false\\s*\\)"));
        assertEquals(1, zahl(initialisierer, "LOGGER\\.add\\s*\\("), "starke Referenz auf jeden Logger");
        assertEquals(1, zahl(initialisierer, "FontMappers\\s*\\.\\s*set\\s*\\(\\s*new\\s+Schriftzuordnung\\s*\\("));
        assertTrue(initialisierer.indexOf("Level.OFF") < initialisierer.indexOf("FontMappers"),
                "zuerst das Protokoll, dann die Schriftzuordnung (N-8)");
        // die drei Logger stehen als Zeichenketten im Originaltext (der geprueften Fassung sind sie entzogen)
        try {
            String original = Files.readString(PAKET.resolve("PdfLeser.java"), StandardCharsets.UTF_8);
            for (String n : List.of("org.apache.pdfbox", "org.apache.fontbox", "org.apache.commons.logging")) {
                assertTrue(original.contains("\"" + n + "\""), n);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertEquals(1, zahl(LESER, "FontMappers\\s*\\.\\s*set\\s*\\("), "keine zweite Zuordnung");
        assertEquals(0, zahl(LESER, "FontMappers\\s*\\.\\s*instance\\s*\\("));
    }

    @Test
    void pdfLeser_benutztKeinenVerbotenenWeg_ausserDerEinenRessourceDerErsatzschrift() throws IOException {
        // D-23, N-8: die eigene Schriftzuordnung liest genau eine Ressource, die mitgelieferte Ersatzschrift der JAR
        // der Bibliothek (Abweichung A-T4-1: dafuer braucht LeseStellenTest eine benannte Stelle)
        List<String> v = new ArrayList<>(verstoesse(LESER));
        assertTrue(v.remove("getResource\\w*"), "die Ersatzschrift wird aus der JAR gelesen");
        assertEquals(List.of(), v);
        assertEquals(1, zahl(LESER, "\\bgetResource\\w*"), "genau ein Ressourcenzugriff");
        // der Empfaenger ist eine Klasse aus der JAR der Bibliothek (security-Vorschlag), nicht die eigene
        assertEquals(1, zahl(LESER, "\\bFontMapper\\.class\\.getResourceAsStream\\(ERSATZ\\)"));
        assertEquals(1, zahl(LESER, "private\\s+static\\s+final\\s+String\\s+ERSATZ\\b"));
        String original = Files.readString(PAKET.resolve("PdfLeser.java"), StandardCharsets.UTF_8);
        assertTrue(original.contains("ERSATZ = \"/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf\""));
    }

    /** Die Obergrenze der Zeilen von {@code PdfLeser.java} (datei-import-pdf N-37). */
    static final int MAX_ZEILEN_LESER = 1_200;

    /** Die Zahl der Zeilen eines Textes, wie {@code wc -l} sie zaehlt (ein Zeilenende am Schluss zaehlt nicht mehr). */
    static int zeilen(String text) {
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                n++;
            }
        }
        return n + (text.isEmpty() || text.endsWith("\n") ? 0 : 1);
    }

    @Test
    void pdfLeser_hatHoechstensZwoelfhundertZeilen_neueLogikOhneBibliothekKommtInEigeneKlassen() throws IOException {
        String original = Files.readString(PAKET.resolve("PdfLeser.java"), StandardCharsets.UTF_8);
        assertTrue(zeilen(original) <= MAX_ZEILEN_LESER, "PdfLeser.java hat " + zeilen(original) + " Zeilen");
        // die ausgelagerten Klassen existieren und kennen die Bibliothek nicht (die Regel steht in einem anderen Test)
        for (String name : List.of("PdfGlyphen", "PdfBudget", "PdfZahlen", "PdfEinordnung")) {
            assertTrue(Files.isRegularFile(PAKET.resolve(name + ".java")), name);
        }
        // Selbsttest des Zaehlers
        assertEquals(0, zeilen(""));
        assertEquals(1, zeilen("a"));
        assertEquals(1, zeilen("a\n"));
        assertEquals(2, zeilen("a\nb"));
        assertEquals(3, zeilen("a\n\nb\n"));
        assertTrue(zeilen("x\n".repeat(MAX_ZEILEN_LESER + 1)) > MAX_ZEILEN_LESER, "1 201 Zeilen waeren zu viele");
        assertTrue(zeilen("x\n".repeat(MAX_ZEILEN_LESER)) <= MAX_ZEILEN_LESER, "1 200 Zeilen sind erlaubt");
    }

    @Test
    void pdfLeser_wirftNurUngeprueftAusDenDurchlaeufen_undKenntKeinThreadSleep() {
        assertTrue(LESER.contains("extends RuntimeException"), "Abbruch ist ungeprueft (N-3)");
        assertEquals(0, zahl(LESER, "\\bThread\\s*\\.\\s*sleep\\b"));
    }

    @Test
    void dieUebrigenKlassenDesPakets_kennenDieBibliothekNicht_undGebenNichtsAus() throws IOException {
        List<String> v = new ArrayList<>();
        int dateien = 0;
        try (Stream<Path> s = Files.list(PAKET)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
                dateien++;
                String q = Files.readString(p, StandardCharsets.UTF_8);
                String name = p.getFileName().toString();
                if (!name.equals("PdfLeser.java") && (q.contains("org.apache.") || q.contains("FontMappers"))) {
                    v.add(name + ": kennt die Bibliothek");
                }
                for (String x : verstoesse(code(p))) {
                    // andere Klassen des Pakets: Ausgabe, Netz und Prozesse sind verboten (die Regeln fuer Dateien
                    // und Speichern gelten fuer die Klasse mit der Bibliothek)
                    boolean ersatzschrift = name.equals("PdfLeser.java") && x.startsWith("getResource");
                    if (AUCH_ANDERE.contains(x) && !ersatzschrift) {
                        v.add(name + ": " + x);
                    }
                }
            }
        }
        assertEquals(List.of(), v);
        assertTrue(dateien >= 7, "Klassen des Pakets: " + dateien);
    }

    // ------------------------------------------------------------------------------------------- Selbsttests

    @Test
    void selbsttest_jedeVerboteneRegelWirdErkannt() {
        List<String> faelle = List.of("File f;", "Path p;", "Paths.get(x);", "Files.readAllBytes(p);",
                "new RandomAccessReadBufferedFile(f);", "x.MemoryMappedFile y;", "TempFile t;", "ScratchFile s;",
                "d.setupMixed();", "d.save(o);", "d.saveIncremental(o);", "new PDFRenderer(d);", "PrinterJob j;",
                "x.getXFA();", "PDXFAResource r;", "FDFDocument d;", "XFDFDocument d;", "a.getEmbeddedFile();",
                "PDImageXObject i;", "x.getImage();", "x.createInputStream();", "x.createRawInputStream();",
                "x.createOutputStream();", "x.createRawOutputStream();", "x.toByteArray();", "d.decrypt();",
                "decryptionKey();", "StandardDecryptionMaterial m;", "FileSystemFontProvider p;",
                "new ProcessBuilder(a);", "Runtime.getRuntime();", "Desktop.getDesktop();", "e.printStackTrace();",
                "A.class.getResourceAsStream(x);", "c.getResource(x);", "java.net.URI u;", "java . net . URI u;",
                "System.out.println(x);", "System . err . print(x);");
        for (String f : faelle) {
            assertFalse(verstoesse(f).isEmpty(), "muss erkannt werden: " + f);
        }
    }

    @Test
    void selbsttest_harmlosesWirdNichtErkannt_kommentareUndTexteAuch() {
        assertEquals(List.of(), verstoesse("throw new IllegalStateException(); class A extends RuntimeException { }"));
        assertEquals(List.of(), verstoesse("int pfad = 1; String datei; int gesichert = 0;"));
        String kommentiert = PdfSchriftMapperWaechterTest.ohneKommentareUndTexte(
                "// Files.readAllBytes(p)\n/* d.save(o) */ String s = \"System.out.println\"; int x = 1;");
        assertEquals(List.of(), verstoesse(kommentiert));
        assertEquals(List.of(), verstoesse("COSName.FONT_FILE2; COSName.FONT_FILE;"),
                "Grossgeschriebene Konstanten der Bibliothek sind keine Dateizugriffe");
    }

    @Test
    void selbsttest_dieLadeRegelnZaehlenGenau() {
        String gut = "new PDFParser(new RandomAccessReadBuffer(b), \"\", null, null, "
                + "IOUtils.createMemoryOnlyStreamCache()).parse(false);";
        assertEquals(1, zahl(gut, "\\bnew\\s+PDFParser\\s*\\("));
        assertEquals(1, zahl(gut, "\\.\\s*parse\\s*\\(\\s*false\\s*\\)"));
        assertEquals(1, zahl(gut + gut.replace("false", "true"), "\\.\\s*parse\\s*\\(\\s*true\\s*\\)"));
        assertEquals(2, zahl(gut + gut, "\\bnew\\s+PDFParser\\s*\\("), "zwei Ladeaufrufe waeren ein Verstoss");
    }
}
