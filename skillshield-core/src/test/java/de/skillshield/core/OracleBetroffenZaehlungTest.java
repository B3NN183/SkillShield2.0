package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.recognizer.OracleStand;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Zaehlung der betroffenen Zeilen (Plan Kapitel 4, OF-6; T-1): Je Textmenge von {@link OracleMengen} (alle Texte, auch
 * die der Generatoren vollstaendig) und je Testdatei der Module core, io, vault, ui und app zaehlt der Test die Zeilen,
 * fuer die {@link OracleStand#betroffen(String)} gilt (Anker und mindestens drei Optionen oder Anfuehrung vor einem
 * Buchstaben). In Testdateien wird vor der Pruefung {@code \"} zu {@code "} aufgeloest; die neuen Dateien dieses
 * Features, ihre Ressourcen unter {@code oracle/} und die Kopien unter {@code standoracle} zaehlen nicht
 * ({@link #FEATURE_DATEIEN}). Jede
 * Menge und jede Datei mit einer Zahl groesser 0 ist die Liste der Stellen, die der engineer in T-2 pruefen muss (Plan
 * Kapitel 6: erwarten sie "kein Fund", ist die Erwartung umzustellen). Die Zahlen stehen fest in {@link #MENGEN} und
 * {@link #DATEIEN}; ein Eintrag mit 0 steht nicht darin. Die Mengen sind eingefroren; die Dateizahlen sind der Stand
 * T-1 und aendern sich in T-2 nur mit Begruendung im Bericht. Der Bericht {@code target/oracle-betroffen.txt} nennt
 * nur Namen und Zahlen.
 */
class OracleBetroffenZaehlungTest {

    /** Betroffene Zeilen je Textmenge (nicht genannte Mengen: 0). */
    static final Map<String, Integer> MENGEN = Map.of("oracle-generator", 76_558, "oracle-negativkorpus", 105,
            "oracle-positivkorpus", 91);

    /**
     * Betroffene Zeilen je Testdatei (Modul/Pfad ab {@code src/test}; nicht genannte Dateien: 0). Die sechs Stellen
     * sind die des Plans (Kapitel 6, Nr. 1 bis 6): {@code OracleAnkerAbgleichTest} (Z. 96),
     * {@code OracleRegelTest} (Z. 247), {@code VerbindungTest} (Z. 310 und 565), {@code PasswortGrenzenTest}
     * (Z. 592), {@code VerbindungVergleichT7Test} (Z. 505, Baustein {@code sqlplus -a -b -c }).
     */
    // Umgestellt durch oracle-passwortluecke T-2 (Stand T-1: OracleAnkerAbgleichTest 1, OracleRegelTest 1,
    // VerbindungVergleichT7Test 1, PasswortGrenzenTest 1, VerbindungTest 2): Die sechs Stellen sind umgestellt
    // (PasswortGrenzenTest hat nur noch die maskierte Anfuehrung, 0 betroffene Zeilen); die Zahlen steigen, weil die
    // umgestellten Tests nun Positivfaelle mit drei bis acht Optionen und Anfuehrung nennen und KlartextFreiheitTest
    // die neuen Formen (AK-24) prueft. Keine neue Stelle mit der Erwartung "kein Fund".
    static final Map<String, Integer> DATEIEN = Map.of(
            "skillshield-core/java/de/skillshield/core/KlartextFreiheitTest.java", 5,
            "skillshield-core/java/de/skillshield/core/OracleAnkerAbgleichTest.java", 2,
            "skillshield-core/java/de/skillshield/core/OracleRegelTest.java", 6,
            "skillshield-core/java/de/skillshield/core/VerbindungVergleichT7Test.java", 3,
            "skillshield-core/java/de/skillshield/core/recognizer/geheimnis/VerbindungTest.java", 11);

    /**
     * Die Dateien dieses Features (neu in T-1 bis T-3), sie zaehlen nicht. Die bestehenden Dateien
     * {@code OracleRegelTest}, {@code OracleGrenzenTest} und {@code OracleAnkerAbgleichTest} zaehlen mit.
     */
    private static final java.util.Set<String> FEATURE_DATEIEN = java.util.Set.of("OracleStand.java",
            "OracleKopieTest.java", "OracleVorabMessungTest.java", "OracleVorabIst.java", "OracleDifferenzTest.java",
            "OracleMehrzeitMessungTest.java", "OracleGrenzlastEingaben.java", "OracleGrenzlastTest.java",
            "OraclePruefstand.java", "OraclePruefstandTest.java", "OraclePositivKorpus.java", "OracleGenerator.java",
            "OracleMengen.java", "OracleBetroffenZaehlungTest.java", "OraclePasswortGrenzenTest.java",
            "OracleAbgleichKorpusTest.java", "OracleDokumenteTest.java", "OracleOptionenMengeTest.java");

    private static final List<String> MODULE = List.of("skillshield-core", "skillshield-io", "skillshield-vault",
            "skillshield-ui", "skillshield-app");

    /** Die Zahl der Zeilen des Textes, fuer die das Pruefwort gilt. */
    static int zaehle(String text) {
        int n = 0;
        for (String zeile : text.split("\\R", -1)) {
            if (OracleStand.betroffen(zeile)) {
                n++;
            }
        }
        return n;
    }

    static Map<String, Integer> zaehleMengen() {
        Map<String, Integer> m = new TreeMap<>();
        for (OracleMengen.Menge menge : OracleMengen.alle()) {
            int n = 0;
            for (String text : menge.texte().get()) {
                n += zaehle(text);
            }
            if (n > 0) {
                m.put(menge.name(), n);
            }
        }
        return m;
    }

    private static Path wurzel() {
        Path p = Path.of("").toAbsolutePath().normalize();
        for (; p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("skillshield-core").resolve("src"))) {
                return p;
            }
        }
        throw new IllegalStateException("Projektwurzel nicht gefunden");
    }

    static Map<String, Integer> zaehleDateien() {
        Map<String, Integer> m = new TreeMap<>();
        Path wurzel = wurzel();
        for (String modul : MODULE) {
            Path basis = wurzel.resolve(modul).resolve("src").resolve("test");
            if (!Files.isDirectory(basis)) {
                continue;
            }
            try (Stream<Path> s = Files.walk(basis)) {
                for (Path p : s.filter(q -> Files.isRegularFile(q, LinkOption.NOFOLLOW_LINKS)).sorted().toList()) {
                    String rel = modul + "/" + basis.relativize(p).toString().replace('\\', '/');
                    String name = p.getFileName().toString();
                    if (FEATURE_DATEIEN.contains(name) || rel.contains("/standoracle/")
                            || rel.contains("/resources/de/skillshield/core/oracle/") || !textDatei(name)) {
                        continue;
                    }
                    String text = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                    int n = zaehle(name.endsWith(".java") ? javaQuelltext(text) : text);
                    if (n > 0) {
                        m.put(rel, n);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return m;
    }

    /**
     * Der Quelltext, wie ihn ein Literal darstellt: {@code \"} wird zu {@code "}, die Begrenzer der Literale
     * (unmaskierte Anfuehrungszeichen) werden zu Leerzeichen. Sonst sahe {@code List.of("sqlplus -S", "CONNECT")} wie
     * eine Anfuehrung vor einem Buchstaben aus.
     */
    static String javaQuelltext(String text) {
        return text.replace("\\\"", "\u0001").replace('"', ' ').replace('\u0001', '"');
    }

    private static boolean textDatei(String name) {
        return name.endsWith(".java") || name.endsWith(".txt") || name.endsWith(".md");
    }

    @Test
    void mengen_zahlenStehenFest() throws IOException {
        Map<String, Integer> ist = zaehleMengen();
        schreibe("mengen", ist);
        assertEquals(MENGEN, ist);
    }

    @Test
    void dateien_zahlenStehenFest() throws IOException {
        Map<String, Integer> ist = zaehleDateien();
        schreibe("dateien", ist);
        assertEquals(DATEIEN, ist);
    }

    private static void schreibe(String art, Map<String, Integer> zahlen) throws IOException {
        StringBuilder sb = new StringBuilder();
        zahlen.forEach((k, v) -> sb.append(k).append(" = ").append(v).append('\n'));
        Path ziel = Path.of("target", "oracle-betroffen-" + art + ".txt");
        Files.createDirectories(ziel.getParent());
        Files.writeString(ziel, sb.toString(), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_zaehle_zaehltNurBetroffeneZeilen() {
        String text = "sqlplus -S -L -M a\nsqlplus -S a\nx\nsqlplus \"scott/y\"";
        assertEquals(2, zaehle(text));
        assertEquals(0, zaehle(""));
        assertEquals(0, zaehle("sqlplus -S -L scott/x"));
    }

    @Test
    void gegenprobe_zaehleDateien_findetEscapesImQuelltext() {
        String quelltext = "keinFund(\"Anfuehrung\", \"sqlplus \\\"scott/x\\\"\");";
        assertEquals(1, zaehle(javaQuelltext(quelltext)), "mit aufgeloestem Escape");
        assertEquals(0, zaehle(quelltext), "ohne Aufloesen wird die Zeile nicht erkannt");
        assertEquals(1, zaehle(javaQuelltext("f(\"sqlplus -S -L -M \" + ziel)")), "drei Optionen im Literal");
        assertEquals(0, zaehle(javaQuelltext("List.of(\"sqlplus\", \"sqlplus -S\", \"CONNECT\")")),
                "Literalbegrenzer sind keine Anfuehrung");
    }

    @Test
    void gegenprobe_dieZaehlungKenntDieBeidenMangelStellenDesPlans() {
        Map<String, Integer> dateien = zaehleDateien();
        assertTrue(dateien.keySet().stream().anyMatch(k -> k.endsWith("recognizer/geheimnis/VerbindungTest.java")));
        assertTrue(dateien.keySet().stream().anyMatch(k -> k.endsWith("OracleRegelTest.java")),
                "OracleRegelTest hat Zeilen mit sqlplus -S -L -M");
        assertFalse(dateien.keySet().stream().anyMatch(k -> k.contains("Oracle") && k.contains("OracleVorab")),
                "neue Oracle-Dateien zaehlen nicht");
        assertEquals(new ArrayList<>(dateien.keySet()).stream().sorted().toList(), new ArrayList<>(dateien.keySet()));
    }
}
