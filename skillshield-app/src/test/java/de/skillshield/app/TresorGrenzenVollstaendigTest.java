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
 * Jede bekannte Grenze G-1 bis G-18 des Tresors hat mindestens einen Test {@code bekannteGrenze_gN_...} in den
 * Testklassen des Tresors (tresor-grundlage T-7; AK-39, Plan Kap. 10). Gesucht wird in den benannten Testdateien der
 * Module vault, io, ui und app; die Grenzen anderer Features (zum Beispiel der Profildatei) haben eigene Nummern in
 * anderen Dateien und zaehlen hier nicht. Der Test liest nur Quelltext.
 */
class TresorGrenzenVollstaendigTest {

    /** Die Testdateien des Tresors (Modul, Pfad unter {@code src/test/java/de/skillshield}). */
    private static final Map<String, List<String>> DATEIEN = Map.of(
            "vault", List.of("vault/TresorFormatTest.java", "vault/TresorGrenzenTest.java"),
            "io", List.of("io/TresorAblageOrtTest.java", "io/TresorSchreibstelleTest.java"),
            "ui", List.of("ui/logik/SitzungTresorTest.java"),
            "app", List.of("app/TresorDateiGesamtTest.java"));

    private static final int ANZAHL_GRENZEN = 18;
    private static final Pattern GRENZE = Pattern.compile("void\\s+bekannteGrenze_g(\\d+)[a-z]?_\\w*\\s*\\(");

    /** Grenznummer auf die Namen der Dateien, die einen passenden Test enthalten. */
    private static Map<Integer, List<String>> gefunden() throws IOException {
        Map<Integer, List<String>> ergebnis = new TreeMap<>();
        for (Map.Entry<String, List<String>> modul : DATEIEN.entrySet()) {
            for (String datei : modul.getValue()) {
                Path pfad = Path.of("..", "skillshield-" + modul.getKey(), "src", "test", "java", "de", "skillshield")
                        .resolve(datei);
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

    @Test
    void jedeGrenzeG1BisG18HatMindestensEinenTestBekannteGrenze() throws IOException {
        Map<Integer, List<String>> gefunden = gefunden();

        List<Integer> ohneTest = new ArrayList<>();
        for (int n = 1; n <= ANZAHL_GRENZEN; n++) {
            if (!gefunden.containsKey(n)) {
                ohneTest.add(n);
            }
        }
        assertEquals(List.of(), ohneTest, "Grenzen ohne Test bekannteGrenze_gN: " + gefunden.keySet());
    }

    @Test
    void esGibtKeinenTestZuEinerGrenzeJenseitsVonG18() throws IOException {
        assertEquals(new TreeSet<Integer>(), gefunden().keySet().stream().filter(n -> n > ANZAHL_GRENZEN)
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new)));
    }
}
