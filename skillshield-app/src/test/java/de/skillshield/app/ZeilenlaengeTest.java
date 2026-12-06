package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Keine Quelltextzeile ueber 120 Zeichen in {@code src/main/java} aller Module (einsatzreife T-2, AK-1, Plan 1.6).
 * Gezaehlt werden Zeichen (Unicode-Codepunkte), nicht Bytes: Ein Umlaut zaehlt als eins. Tests, Skripte und das
 * Startskript sind nicht Teil dieser Pruefung.
 *
 * <p><b>Ausnahmeliste (A-1, eingefroren):</b> In vier Quelltexten der Erkenner stehen 11 lange Zeilen. Dieses Feature
 * aendert keinen Erkenner (AK-49, E-4); drei der Dateien stehen im Kern-Siegel. Fuer diese vier Dateien gilt die
 * Hoechstzahl der Zeilen; die Liste darf nur kleiner werden, nie groesser, und keine weitere Datei darf dazukommen.
 * Alle anderen Dateien, darunter {@code Sitzung.java}, haben 0 Zeilen ueber 120 Zeichen.
 */
class ZeilenlaengeTest {

    /** Hoechste Zeilenlaenge in Zeichen. */
    static final int HOECHSTENS = 120;

    /** Eingefroren (A-1): Dateiname und Hoechstzahl der Zeilen ueber 120 Zeichen; zusammen 11. */
    private static final Map<String, Integer> AUSNAHMEN = Map.of(
            "Ipv4Recognizer.java", 1,
            "UrlRecognizer.java", 6,
            "KvNumberScanner.java", 3,
            "OdbcRegel.java", 1);

    /** Die Quellordner aller Module, vom Arbeitsordner {@code skillshield-app} aus. */
    private static List<Path> quellordner() throws IOException {
        List<Path> ordner = new ArrayList<>();
        try (Stream<Path> module = Files.list(Path.of(".."))) {
            for (Path modul : module.filter(p -> p.getFileName().toString().startsWith("skillshield-")).toList()) {
                Path main = modul.resolve(Path.of("src", "main", "java"));
                if (Files.isDirectory(main)) {
                    ordner.add(main);
                }
            }
        }
        return ordner;
    }

    /** Anzahl der Zeilen mit mehr als {@link #HOECHSTENS} Zeichen (Codepunkte) im Text. */
    static long langeZeilen(String text) {
        return text.lines().filter(z -> z.codePointCount(0, z.length()) > HOECHSTENS).count();
    }

    /** Nummern der Zeilen (ab 1) mit mehr als {@link #HOECHSTENS} Zeichen. */
    private static List<Integer> nummern(List<String> zeilen) {
        List<Integer> nummern = new ArrayList<>();
        for (int i = 0; i < zeilen.size(); i++) {
            String zeile = zeilen.get(i);
            if (zeile.codePointCount(0, zeile.length()) > HOECHSTENS) {
                nummern.add(i + 1);
            }
        }
        return nummern;
    }

    @Test
    void keineQuelltextzeileUeber120Zeichen_ausserDerEingefrorenenAusnahmeliste() throws IOException {
        Map<String, List<Integer>> ueberschreitungen = new TreeMap<>();
        int dateien = 0;
        for (Path ordner : quellordner()) {
            try (Stream<Path> baum = Files.walk(ordner)) {
                for (Path datei : baum.filter(p -> p.toString().endsWith(".java")).toList()) {
                    dateien++;
                    List<Integer> lang = nummern(Files.readAllLines(datei));
                    if (!lang.isEmpty()) {
                        ueberschreitungen.put(ordner.getParent().getParent().getParent().getFileName() + "/"
                                + ordner.relativize(datei).toString().replace('\\', '/'), lang);
                    }
                }
            }
        }
        assertTrue(dateien > 100, "die Quelltexte aller Module wurden gefunden: " + dateien);

        List<String> verstoesse = new ArrayList<>();
        for (Map.Entry<String, List<Integer>> eintrag : ueberschreitungen.entrySet()) {
            String name = eintrag.getKey().substring(eintrag.getKey().lastIndexOf('/') + 1);
            int erlaubt = AUSNAHMEN.getOrDefault(name, 0);
            if (eintrag.getValue().size() > erlaubt) {
                verstoesse.add(eintrag.getKey() + " Zeilen " + eintrag.getValue() + " (erlaubt " + erlaubt + ")");
            }
        }
        // Die Hoechstzahlen je Datei (zusammen 11) sind eingefroren; mehr als erlaubt ist ein Verstoss.
        assertEquals(List.of(), verstoesse, "Zeilen ueber " + HOECHSTENS + " Zeichen");
    }

    @Test
    void sitzungHatKeineLangeZeileMehr() throws IOException {
        Path sitzung = Path.of("..", "skillshield-ui", "src", "main", "java", "de", "skillshield", "ui", "logik",
                "Sitzung.java");
        assertEquals(List.of(), nummern(Files.readAllLines(sitzung)), "Zeilen ueber 120 Zeichen in Sitzung.java");
    }

    @Test
    void ausnahmelisteIstEingefroren_vierErkennerdateienMitZusammenElfZeilen() {
        assertEquals(4, AUSNAHMEN.size());
        assertEquals(11, AUSNAHMEN.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(Map.of("Ipv4Recognizer.java", 1, "UrlRecognizer.java", 6, "KvNumberScanner.java", 3,
                "OdbcRegel.java", 1), AUSNAHMEN);
    }

    // ------------------------------------------------------------------ Selbsttests der Zaehlung

    @Test
    void selbsttest_eineZeileMit121ZeichenSchlaegtAn_eineMit120Nicht() {
        assertEquals(1, langeZeilen("a".repeat(121)));
        assertEquals(0, langeZeilen("a".repeat(120)));
        assertEquals(1, langeZeilen("kurz\n" + "b".repeat(121) + "\nkurz"));
        assertEquals(0, langeZeilen(""));
    }

    @Test
    void selbsttest_umlauteZaehlenAlsEinZeichen() {
        String umlaut = Character.toString(0xE4);
        String umlaute120 = umlaut.repeat(120);
        String umlaute121 = umlaut.repeat(121);
        assertTrue(umlaute120.getBytes(StandardCharsets.UTF_8).length > HOECHSTENS,
                "als Bytes waeren es mehr als 120");
        assertEquals(0, langeZeilen(umlaute120), "120 Umlaute sind 120 Zeichen");
        assertEquals(1, langeZeilen(umlaute121), "121 Umlaute sind 121 Zeichen");
    }

    @Test
    void selbsttest_zeilenendenNachWindowsUndUnixZaehlenNichtMit() {
        assertEquals(0, langeZeilen("a".repeat(120) + "\r\n" + "b".repeat(120) + "\n"));
        assertEquals(2, langeZeilen("a".repeat(121) + "\r\n" + "b".repeat(121) + "\r\n"));
        assertFalse(nummern(List.of("a".repeat(120), "b")).contains(1));
        assertEquals(List.of(2), nummern(List.of("a", "b".repeat(121))));
    }
}
