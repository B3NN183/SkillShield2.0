package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.ui.logik.Texte;
import java.io.IOException;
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
 * Dokumente, Startweg und Javadoc des Features datei-import-pdf (T-7; AK-66 bis AK-69, N-32, N-42, N-50): Der Startweg
 * ({@code SkillShield.cmd}) setzt kein {@code -Xmx} unter 1 GiB; Anleitung und README nennen den Mindest-Heap von 1 GiB
 * und die Grenze G-94 in einfachen Worten; das Javadoc jeder Klasse des Pakets {@code de.skillshield.io.pdf} nennt
 * Entscheidungen (D-n oder N-n) und Grenzen (G-n). Der Test liest nur Dateien und schreibt nichts.
 */
class PdfDokumenteTest {

    private static final Path START = Path.of("..", "skillshield-app", "src", "main", "start", "SkillShield.cmd");
    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "dateien-anleitung.md");
    private static final Path README = Path.of("..", "README.md");
    private static final Path PDF_PAKET = Path.of("..", "skillshield-io", "src", "main", "java", "de", "skillshield",
            "io", "pdf");
    private static final long GIB = 1L << 30;

    private static String lesen(Path datei) throws IOException {
        assertTrue(Files.isRegularFile(datei), "Datei fehlt: " + datei.getFileName());
        return Files.readString(datei, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    // ------------------------------------------------------------------ Startweg (N-32)

    /** Alle Heap-Grenzen, die ein Text setzt, in Byte: {@code -Xmx<n>[k|m|g]} oder {@code -XX:MaxHeapSize=<n>}. */
    static List<Long> heapGrenzen(String text) {
        List<Long> grenzen = new ArrayList<>();
        Matcher m = Pattern.compile("(?i)(?:-Xmx|-XX:MaxHeapSize=)(\\d+)([kmgt]?)").matcher(text);
        while (m.find()) {
            long wert = Long.parseLong(m.group(1));
            long faktor = switch (m.group(2).toLowerCase(java.util.Locale.ROOT)) {
                case "k" -> 1L << 10;
                case "m" -> 1L << 20;
                case "g" -> 1L << 30;
                case "t" -> 1L << 40;
                default -> 1L;
            };
            grenzen.add(wert * faktor);
        }
        return grenzen;
    }

    @Test
    void derStartwegSetztKeinXmxUnter1GiB() throws IOException {
        String text = lesen(START);
        assertTrue(text.contains("-jar \"%~dp0skillshield.jar\""), "es ist der Startweg des Programms");
        for (long grenze : heapGrenzen(text)) {
            assertTrue(grenze >= GIB, "der Startweg setzt eine Heap-Grenze unter 1 GiB: " + grenze);
        }
        assertFalse(Pattern.compile("(?i)-XX:(?:Max|Initial)RAM").matcher(text).find(),
                "keine Begrenzung des nutzbaren Arbeitsspeichers");
        assertFalse(Pattern.compile("(?i)-XX:MaxRAMPercentage").matcher(text).find(),
                "keine Prozentgrenze des Arbeitsspeichers");
    }

    @Test
    void gegenprobe_dieHeapPruefungSchlaegtAnEinemKleinenXmxAn() {
        assertEquals(List.of(), heapGrenzen("start javaw -jar x.jar"));
        assertEquals(List.of(512L << 20), heapGrenzen("javaw -Xmx512m -jar x.jar"));
        assertEquals(List.of(GIB), heapGrenzen("javaw -Xmx1g -jar x.jar"));
        assertEquals(List.of(1_048_576L), heapGrenzen("javaw -XX:MaxHeapSize=1048576 -jar"));
        assertEquals(List.of(256L << 20, 2L * GIB), heapGrenzen("-Xmx256M ... -Xmx2G"));
        assertTrue(heapGrenzen("javaw -Xmx512m").get(0) < GIB, "512 MiB liegen unter 1 GiB");
        assertTrue(heapGrenzen("javaw -Xmx1024m").get(0) >= GIB, "1024 MiB sind 1 GiB");
    }

    // ------------------------------------------------------------------ Dokumente (AK-66, AK-68)

    @Test
    void dieAnleitungNenntDenMindestHeapUndG94InEinfachenWorten() throws IOException {
        String anleitung = ErsteSchritteTest.ascii(lesen(ANLEITUNG)).replaceAll("\\s+", " ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(anleitung, List.of("mindestens 1 GiB Arbeitsspeicher",
                "SkillShield.cmd", "Aendern Sie die Startdatei nicht", "koennen das Programm zum Absturz bringen",
                "Starten Sie es dann neu", "Es gelangt dabei kein Inhalt nach aussen",
                "Die Ausgabe ist immer eine Textdatei, nie eine PDF", "als siebtes Format")), "Anleitung");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(anleitung, List.of("Was nicht geprueft ist",
                "erfundenen PDF-Dateien", "noch nicht gemessen")), "was nicht geprueft ist");
    }

    @Test
    void dieReadmeNenntPdfDenMindestHeapPdfboxUndG94() throws IOException {
        String readme = ErsteSchritteTest.ascii(lesen(README)).replaceAll("\\s+", " ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(readme, List.of("PDF ist das siebte Format",
                "Textdatei (`.txt`)", "Apache PDFBox 3.0.5", "einzige Fremdbibliothek der Dateien",
                "mindestens 1 GiB Arbeitsspeicher fuer Java", "kein `-Xmx` unter 1 GiB", "G-52 bis G-98",
                "G-94", "Absturz", "Nicht geprueft")), "README");
    }

    // ------------------------------------------------------------------ Javadoc (AK-69)

    /** Das Javadoc direkt vor der Klassendeklaration (das erste Block-Javadoc der Datei); leer, wenn es fehlt. */
    static String klassenJavadoc(String quelltext) {
        Pattern danach = Pattern.compile("\\s*(?:@\\w+(?:\\([^)]*\\))?\\s*)*(?:public\\s+|final\\s+|abstract\\s+)*"
                + "(?:class|enum|interface|record)\\s");
        for (int von = quelltext.indexOf("/**"); von >= 0; von = quelltext.indexOf("/**", von + 3)) {
            int bis = quelltext.indexOf("*/", von);
            if (bis < 0) {
                break;
            }
            if (danach.matcher(quelltext.substring(bis + 2)).lookingAt()) {
                return quelltext.substring(von, bis + 2);
            }
        }
        return "";
    }

    @Test
    void dasJavadocJederKlasseDesPdfPaketsNenntEntscheidungenUndGrenzen() throws IOException {
        List<String> ohne = new ArrayList<>();
        int klassen = 0;
        try (Stream<Path> s = Files.list(PDF_PAKET)) {
            for (Path datei : s.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                String name = datei.getFileName().toString();
                if (name.equals("package-info.java")) {
                    continue;
                }
                klassen++;
                String doc = klassenJavadoc(lesen(datei));
                if (!Pattern.compile("\\bD-\\d+").matcher(doc).find()) {
                    ohne.add(name + ": keine Entscheidung D-n");
                }
                if (!Pattern.compile("\\bG-\\d+").matcher(doc).find()) {
                    ohne.add(name + ": keine Grenze G-n");
                }
            }
        }
        assertTrue(klassen >= 12, "Klassen des Pakets: " + klassen);
        assertEquals(List.of(), ohne, "Javadoc ohne D-n oder G-n");
    }

    // ------------------------------------------------------------------ datei-import-screenshots T-14 (AK-79, AK-83)

    private static final Path IO_PAKET = Path.of("..", "skillshield-io", "src", "main", "java", "de", "skillshield",
            "io");

    @Test
    void dieAnleitungNenntDenWegsatzVonM19UndDenMindestHeapAuchFuerBilder() throws IOException {
        String text = lesen(ANLEITUNG);
        String bilder = ErsteSchritteTest.ascii(ErsteSchritteTest.abschnitt(text, "Bilder und Screenshots"))
                .replaceAll("\\s+", " ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(bilder, List.of("mindestens 1 GiB Arbeitsspeicher fuer Java",
                "Aendern Sie die Startdatei `SkillShield.cmd` nicht")), "Mindest-Heap fuer Bilder");
        // Wegsatz von M-19: Programm und Anleitung nennen dieselbe Seite als PNG-Bild; "folgt spaeter" ist weg
        String m19 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, 3));
        assertTrue(m19.contains("Bitte die Seite als PNG-Bild speichern und diese Datei " + (char) 0xF6 + "ffnen."),
                "Wegsatz des Programms");
        assertFalse(m19.contains("folgt sp" + (char) 0xE4 + "ter"), "der alte Wegsatz ist weg");
        String pdf = ErsteSchritteTest.ascii(ErsteSchritteTest.abschnitt(text, "PDF-Dateien"));
        assertTrue(pdf.contains("Speichern Sie die Seite als PNG-Bild und oeffnen Sie diese Datei"), "PDF-Abschnitt");
        assertFalse(ErsteSchritteTest.ascii(text).contains("Texterkennung folgt spaeter"), "alte Aussage");
    }

    /**
     * AK-83: Das Javadoc jeder Klasse des Pakets {@code bild} und der Schnittstelle {@code Texterkennung} nennt
     * Entscheidungen (D-n) und Grenzen (G-n) des Features.
     */
    @Test
    void dasJavadocJederKlasseDesBildPaketsNenntEntscheidungenUndGrenzen() throws IOException {
        List<Path> dateien = new ArrayList<>();
        try (Stream<Path> s = Files.list(IO_PAKET.resolve("bild"))) {
            s.filter(p -> p.toString().endsWith(".java")).sorted().forEach(dateien::add);
        }
        dateien.add(IO_PAKET.resolve("Texterkennung.java"));
        List<String> ohne = new ArrayList<>();
        int klassen = 0;
        for (Path datei : dateien) {
            String name = datei.getFileName().toString();
            if (name.equals("package-info.java")) {
                continue;
            }
            klassen++;
            String doc = klassenJavadoc(lesen(datei));
            if (!Pattern.compile("\\bD-\\d+").matcher(doc).find()) {
                ohne.add(name + ": keine Entscheidung D-n");
            }
            if (!Pattern.compile("\\bG-\\d+").matcher(doc).find()) {
                ohne.add(name + ": keine Grenze G-n");
            }
        }
        assertTrue(klassen >= 15, "Klassen des Pakets bild und Texterkennung: " + klassen);
        assertEquals(List.of(), ohne, "Javadoc ohne D-n oder G-n");
    }

    @Test
    void dieBegruendungVonJfifMehrdeutigNenntDieUnterabtastung() throws IOException {
        String text = lesen(IO_PAKET.resolve("bild").resolve("JpegPruefung.java"));
        int start = text.indexOf("boolean jfifMehrdeutig()");
        assertTrue(start > 0, "die Methode steht da");
        String javadoc = text.substring(text.lastIndexOf("/**", start), start);
        assertTrue(javadoc.contains("Unterabtastung") && javadoc.contains("4:2:0") && javadoc.contains("1x1"),
                "Javadoc von jfifMehrdeutig nennt die Unterabtastung (N-66 Nr. 2)");
    }

    @Test
    void gegenprobe_dieJavadocPruefungSchlaegtAnFehlendenNummernAn() {
        String gut = "package x;\n/**\n * Tut etwas (D-16, G-94).\n */\nfinal class A {\n}\n";
        assertTrue(klassenJavadoc(gut).contains("D-16") && klassenJavadoc(gut).contains("G-94"));
        String ohneGrenze = "/**\n * Tut etwas (D-16).\n */\nfinal class B {\n}\n";
        assertFalse(klassenJavadoc(ohneGrenze).contains("G-"));
        assertEquals("", klassenJavadoc("final class C {\n}\n"), "ohne Javadoc");
        String zweites = "/**\n * (D-1, G-1)\n */\nfinal class D {\n /** Feld G-9 */\n int x;\n}\n";
        assertFalse(klassenJavadoc(zweites).contains("G-9"), "nur das Javadoc der Klasse zaehlt");
    }
}
