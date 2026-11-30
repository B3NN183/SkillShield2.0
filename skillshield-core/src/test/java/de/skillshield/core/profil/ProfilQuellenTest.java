package de.skillshield.core.profil;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * Wachter ueber die Quelldateien unter {@code core/profil/} (Plan, Nachtrag nach T-1, Punkt 4 b; AK-56): Jede Datei
 * deklariert das Paket {@code de.skillshield.core.profil}, und der Produktcode des Pakets benutzt keine regulaeren
 * Ausdruecke (kein Regex-Paket, keine Zeichenketten-Methoden, die einen Ausdruck auswerten). Die Pruefung liest
 * Quelltext und ist Testcode.
 */
class ProfilQuellenTest {

    private static final Path ORDNER = Path.of("src", "main", "java", "de", "skillshield", "core", "profil");
    private static final String PAKET = "de.skillshield.core.profil";
    private static final List<String> REGEX_MERKMALE = List.of("java.util.regex", "Pattern", "Matcher", ".matches(",
            ".split(", ".replaceAll(", ".replaceFirst(", ".splitAsStream(", "String.format(");

    private static List<Path> dateien() {
        assertTrue(Files.isDirectory(ORDNER), "Ordner fehlt");
        try (Stream<Path> s = Files.walk(ORDNER)) {
            return s.filter(Files::isRegularFile).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String lies(Path p) {
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Die erste Anweisung der Datei, die mit {@code package} beginnt, ohne Kommentare davor; sonst {@code null}. */
    static String paketDeklaration(String text) {
        for (String zeile : text.replace("\r\n", "\n").split("\n", -1)) {
            String t = zeile.strip();
            if (t.startsWith("package ") && t.endsWith(";")) {
                return t.substring("package ".length(), t.length() - 1).strip();
            }
        }
        return null;
    }

    static List<String> regexMerkmale(String text) {
        List<String> gefunden = new ArrayList<>();
        for (String m : REGEX_MERKMALE) {
            if (text.contains(m)) {
                gefunden.add(m);
            }
        }
        return gefunden;
    }

    @Test
    void jedeDateiUnterCoreProfilDeklariertDasPaketDeCoreProfil() {
        List<Path> dateien = dateien();
        assertTrue(dateien.size() >= 7, "Dateien: " + dateien.size());
        List<String> namen = dateien.stream().map(p -> p.getFileName().toString()).toList();
        for (String erwartet : List.of("package-info.java", "Fehlerart.java", "ProfilFehler.java",
                "ProfilZustand.java", "ProfilLeser.java", "Abschnitt.java", "ProfilZeichen.java")) {
            assertTrue(namen.contains(erwartet), "Datei fehlt: " + erwartet);
        }
        for (Path p : dateien) {
            assertTrue(p.getFileName().toString().endsWith(".java"), "nur Quelldateien: " + p.getFileName());
            assertEquals(PAKET, paketDeklaration(lies(p)), p.getFileName().toString());
        }
    }

    @Test
    void produktcodeDesPaketsBenutztKeineRegulaerenAusdruecke() {
        for (Path p : dateien()) {
            assertEquals(List.of(), regexMerkmale(lies(p)), p.getFileName().toString());
        }
    }

    @Test
    void produktcodeDesPaketsHatKeineZeileUeber120ZeichenUndNurLfZeilenenden() {
        for (Path p : dateien()) {
            String text = lies(p);
            assertTrue(!text.contains("\r"), "LF: " + p.getFileName());
            for (String zeile : text.split("\n", -1)) {
                assertTrue(zeile.length() <= 120, "Zeilenlaenge: " + p.getFileName());
            }
        }
    }

    @Test
    void selbsttest_paketUndRegexErkennung() {
        assertEquals(PAKET, paketDeklaration("/** x */\npackage de.skillshield.core.profil;\n"));
        assertEquals("de.andere", paketDeklaration("package de.andere;\nclass A { }\n"));
        assertEquals(null, paketDeklaration("class A { }\n"));
        assertEquals(List.of(".split("), regexMerkmale("String[] a = s.split(\",\");"));
        assertEquals(List.of(), regexMerkmale("int a = 1;"));
        assertEquals(List.of("Pattern"), regexMerkmale("Pattern p;"));
    }
}
