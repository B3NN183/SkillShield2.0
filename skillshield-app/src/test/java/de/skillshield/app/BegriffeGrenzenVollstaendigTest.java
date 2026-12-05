package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Jede bekannte Grenze G-1 bis G-12 der eigenen Begriffe hat mindestens einen Test {@code bekannteGrenze_gN_...}
 * (eigene-begriffe T-6; AK-56, Plan Kapitel 10). Gesucht wird in den benannten Testdateien der Module core und ui; die
 * Grenzen des Tresors und der Profildatei haben eigene Nummern in anderen Dateien und zaehlen hier nicht. Dazu nennt
 * das Javadoc der Produktklassen des Features (der Kern und die Logik der Oberflaeche) jede Grenze G-1 bis G-12 und
 * jede Entscheidung D-1 bis D-14 mindestens einmal. Der Test liest nur Quelltext.
 */
class BegriffeGrenzenVollstaendigTest {

    /** Die Testdateien der eigenen Begriffe (Modul, Pfad unter {@code src/test/java/de/skillshield}). */
    private static final Map<String, List<String>> TESTS = Map.of(
            "core", List.of("core/profil/BegriffeGrenzenTest.java"),
            "ui", List.of("ui/logik/SitzungBegriffeTest.java", "ui/logik/BegriffsbedienungTest.java"));

    /** Die Produktklassen des Features, deren Javadoc die Grenzen und Entscheidungen nennt. */
    private static final Map<String, List<String>> PRODUKT = Map.of(
            "core", List.of("core/profil/EigeneBegriffe.java", "core/profil/package-info.java"),
            "ui", List.of("ui/logik/Begriffsbedienung.java", "ui/logik/Begriffsliste.java",
                    "ui/logik/Begriffsart.java", "ui/logik/Begriffszustand.java", "ui/logik/Dialoge.java",
                    "ui/logik/Sitzung.java", "ui/logik/Texte.java"));

    private static final int ANZAHL_GRENZEN = 12;
    private static final int ANZAHL_ENTSCHEIDUNGEN = 14;
    private static final Pattern GRENZE = Pattern.compile("void\\s+bekannteGrenze_g(\\d+)[a-z]?_\\w*\\s*\\(");

    private static Path pfad(String modul, String datei) {
        return Path.of("..", "skillshield-" + modul, "src", "test", "java", "de", "skillshield").resolve(datei);
    }

    private static Path produktPfad(String modul, String datei) {
        return Path.of("..", "skillshield-" + modul, "src", "main", "java", "de", "skillshield").resolve(datei);
    }

    private static Map<Integer, List<String>> gefundeneTests() throws IOException {
        Map<Integer, List<String>> ergebnis = new TreeMap<>();
        for (Map.Entry<String, List<String>> modul : TESTS.entrySet()) {
            for (String datei : modul.getValue()) {
                Path pfad = pfad(modul.getKey(), datei);
                assertTrue(Files.isRegularFile(pfad), datei + " fehlt");
                Matcher m = GRENZE.matcher(Files.readString(pfad, StandardCharsets.UTF_8));
                while (m.find()) {
                    ergebnis.computeIfAbsent(Integer.parseInt(m.group(1)), k -> new ArrayList<>())
                            .add(pfad.getFileName().toString());
                }
            }
        }
        return ergebnis;
    }

    private static String produktText() throws IOException {
        StringBuilder alles = new StringBuilder();
        for (Map.Entry<String, List<String>> modul : PRODUKT.entrySet()) {
            for (String datei : modul.getValue()) {
                Path pfad = produktPfad(modul.getKey(), datei);
                assertTrue(Files.isRegularFile(pfad), datei + " fehlt");
                alles.append(Files.readString(pfad, StandardCharsets.UTF_8)).append('\n');
            }
        }
        return alles.toString();
    }

    private static boolean genannt(String text, String kuerzel, int nummer) {
        return Pattern.compile("\\b" + kuerzel + "-" + nummer + "\\b").matcher(text).find();
    }

    @Test
    void jedeGrenzeG1BisG12HatMindestensEinenTestBekannteGrenze() throws IOException {
        Map<Integer, List<String>> gefunden = gefundeneTests();

        List<Integer> ohneTest = new ArrayList<>();
        for (int n = 1; n <= ANZAHL_GRENZEN; n++) {
            if (!gefunden.containsKey(n)) {
                ohneTest.add(n);
            }
        }
        assertEquals(List.of(), ohneTest, "Grenzen ohne Test bekannteGrenze_gN: " + gefunden.keySet());
    }

    @Test
    void esGibtKeinenTestZuEinerGrenzeJenseitsVonG12() throws IOException {
        assertEquals(new TreeSet<Integer>(), gefundeneTests().keySet().stream().filter(n -> n > ANZAHL_GRENZEN)
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new)));
    }

    @Test
    void dasJavadocDerProduktklassenNenntJedeGrenzeUndJedeEntscheidung() throws IOException {
        String text = produktText();
        List<String> fehlt = new ArrayList<>();
        for (int n = 1; n <= ANZAHL_GRENZEN; n++) {
            if (!genannt(text, "G", n)) {
                fehlt.add("G-" + n);
            }
        }
        for (int n = 1; n <= ANZAHL_ENTSCHEIDUNGEN; n++) {
            if (!genannt(text, "D", n)) {
                fehlt.add("D-" + n);
            }
        }
        assertEquals(List.of(), fehlt, "im Javadoc der Produktklassen nicht genannt");
    }
}
