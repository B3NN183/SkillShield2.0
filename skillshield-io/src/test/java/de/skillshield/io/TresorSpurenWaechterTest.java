package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Waechter gegen Spuren des Tresors (tresor-grundlage T-5, Plan 7.4, AK-24, AK-32): (a) Die Testquellen aller Module
 * benutzen den Ort des Benutzers (die Fabrik der Ablage am Benutzerort) nur in {@code TresorAblageOrtTest} (reine
 * Pfadrechnung) und in der Probe der zweiten JVM ({@code AblageProbe}; ab T-7 zusaetzlich die Tresor-Probe in app);
 * (b) im Repository
 * (ohne {@code target} und {@code .git}) gibt es nie eine Datei {@code skillshield-tresor.bin} oder eine
 * Zwischendatei nach dem Namensmuster. Die Suche nach dem Wort arbeitet ueber ganze Woerter, nach Normalisierung von
 * Leerraum um den Punkt; der Test selbst baut das gesuchte Wort aus zwei Teilen zusammen, damit er sich nicht selbst
 * findet. Ein Sicherheitsnetz gegen Versehen, kein Beweis (Reflection mit zusammengesetzten Namen erkennt er nicht).
 */
class TresorSpurenWaechterTest {

    private static final List<String> MODULE = List.of("core", "io", "vault", "ui", "app");

    /**
     * Die Dateien, die den Ort des Benutzers benutzen duerfen. {@code TresorProbe.java} (zweite JVM in app, T-7)
     * benutzt ihn ueber die Verdrahtung des Programms in {@code SkillShieldApp}, nicht selbst.
     */
    static final Set<String> ERLAUBT = Set.of("TresorAblageOrtTest.java", "AblageProbe.java", "TresorProbe.java");

    /** Die erlaubten Dateien in app, die den Ort nur ueber die Verdrahtung des Programms nutzen. */
    private static final Set<String> IN_APP = Set.of("TresorProbe.java");

    private static final String WORT = "amBenutzer" + "ort";

    /** Die Verdrahtung des Programms am Benutzerort (app); in Testquellen nur die Probe der zweiten JVM darf sie rufen. */
    private static final String VERDRAHTUNG = "tresor" + "Oeffnen";
    private static final String DATEI = "skillshield-" + "tresor.bin";

    private static List<Path> testQuellen(String modul) throws IOException {
        Path wurzel = Path.of("..", "skillshield-" + modul, "src", "test");
        List<Path> dateien = new ArrayList<>();
        if (!Files.isDirectory(wurzel)) {
            return dateien;
        }
        Files.walkFileTree(wurzel, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path datei, BasicFileAttributes attribute) {
                if (datei.toString().endsWith(".java")) {
                    dateien.add(datei);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return dateien;
    }

    /** Vorkommen des Wortes als ganzes Wort, nach Entfernen von Leerraum um Punkte. */
    static int vorkommen(String text, String wort) {
        String t = text.replaceAll("\\s*\\.\\s*", ".");
        int anzahl = 0;
        for (int i = t.indexOf(wort); i >= 0; i = t.indexOf(wort, i + 1)) {
            boolean links = i == 0 || !Character.isJavaIdentifierPart(t.charAt(i - 1));
            int ende = i + wort.length();
            boolean rechts = ende >= t.length() || !Character.isJavaIdentifierPart(t.charAt(ende));
            if (links && rechts) {
                anzahl++;
            }
        }
        return anzahl;
    }

    static List<String> aufrufer(String modul, Path datei, String text) {
        List<String> fund = new ArrayList<>();
        if (vorkommen(text, WORT) > 0 && !ERLAUBT.contains(datei.getFileName().toString())) {
            fund.add(modul + "/" + datei.getFileName());
        }
        return fund;
    }

    /** Wie {@link #aufrufer}, aber fuer die Verdrahtung des Programms am Benutzerort (nur {@code TresorProbe}). */
    static List<String> verdrahtungsAufrufer(String modul, Path datei, String text) {
        List<String> fund = new ArrayList<>();
        if (vorkommen(text, VERDRAHTUNG) > 0 && !IN_APP.contains(datei.getFileName().toString())) {
            fund.add(modul + "/" + datei.getFileName());
        }
        return fund;
    }

    /** Alle Dateien unter der Wurzel mit dem Namen der Tresordatei oder dem Zwischenmuster, ohne target und .git. */
    static List<String> dateienImRepository(Path wurzel) throws IOException {
        List<String> fund = new ArrayList<>();
        Files.walkFileTree(wurzel, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path ordner, BasicFileAttributes attribute) {
                String name = ordner.getFileName() == null ? "" : ordner.getFileName().toString();
                return name.equals("target") || name.equals(".git") ? FileVisitResult.SKIP_SUBTREE
                        : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path datei, BasicFileAttributes attribute) {
                String name = datei.getFileName().toString();
                if (name.equals(DATEI) || TresorSchreibstelle.istZwischendateiname(name)) {
                    fund.add(wurzel.relativize(datei).toString());
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return fund;
    }

    // ------------------------------------------------------------------ die echten Quellen

    @Test
    void testquellenAllerModule_benutzenDenBenutzerortNurInDenBenanntenDateien() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        int dateien = 0;
        for (String modul : MODULE) {
            for (Path datei : testQuellen(modul)) {
                dateien++;
                String text = Files.readString(datei, StandardCharsets.UTF_8);
                verstoesse.addAll(aufrufer(modul, datei, text));
                verstoesse.addAll(verdrahtungsAufrufer(modul, datei, text));
            }
        }
        assertTrue(dateien > 50, "es wurden Testquellen gefunden: " + dateien);
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void dieBenanntenDateienExistieren_undNutzenDenBenutzerortWirklich() throws IOException {
        for (String name : ERLAUBT) {
            if (IN_APP.contains(name)) {
                Path datei = Path.of("..", "skillshield-app", "src", "test", "java", "de", "skillshield", "app", name);
                assertTrue(Files.isRegularFile(datei), name + " fehlt");
                assertTrue(vorkommen(Files.readString(datei, StandardCharsets.UTF_8), VERDRAHTUNG) > 0,
                        name + " benutzt die Verdrahtung des Programms");
                continue;
            }
            Path datei = Path.of("src", "test", "java", "de", "skillshield", "io", name);
            assertTrue(Files.isRegularFile(datei), name + " fehlt");
            assertTrue(vorkommen(Files.readString(datei, StandardCharsets.UTF_8), WORT) > 0, name);
        }
    }

    @Test
    void imRepositoryGibtEsKeineTresordateiUndKeineZwischendatei() throws IOException {
        Path wurzel = Path.of("..").toAbsolutePath().normalize();
        assertTrue(Files.isDirectory(wurzel.resolve("skillshield-io")), "Wurzel des Repositorys gefunden");

        assertEquals(List.of(), dateienImRepository(wurzel));
    }

    // ------------------------------------------------------------------ Selbsttests

    @Test
    void selbsttest_dieSucheNachDemBenutzerortSchlaegtAn_auchBeiLeerraum() {
        Path fremd = Path.of("Fremd.java");
        assertEquals(List.of("io/Fremd.java"), aufrufer("io", fremd, "TresorAblage." + WORT + "();"));
        assertEquals(List.of("io/Fremd.java"), aufrufer("io", fremd, "TresorAblage\n  . " + WORT + " ()"));
        assertEquals(List.of("io/Fremd.java"), aufrufer("io", fremd, "Supplier<?> s = TresorAblage::" + WORT + ";"));
        assertEquals(List.of(), aufrufer("io", Path.of("TresorAblageOrtTest.java"), "TresorAblage." + WORT + "();"));
        assertEquals(List.of(), aufrufer("io", Path.of("AblageProbe.java"), "TresorAblage." + WORT + "();"));
        assertEquals(List.of(), aufrufer("io", fremd, "meine" + WORT + "X(); " + WORT + "Neu();"), "ganze Woerter");
        assertEquals(List.of(), aufrufer("io", fremd, "nichts"));
    }

    @Test
    void selbsttest_dieSucheNachDerVerdrahtungSchlaegtAn_nurDieProbeDarf() {
        String aufruf = "SkillShieldApp." + VERDRAHTUNG + "();";
        assertEquals(List.of("app/SkillShieldAppTest.java"),
                verdrahtungsAufrufer("app", Path.of("SkillShieldAppTest.java"), aufruf));
        assertEquals(List.of("app/Fremd.java"),
                verdrahtungsAufrufer("app", Path.of("Fremd.java"), "SkillShieldApp::" + VERDRAHTUNG));
        assertEquals(List.of(), verdrahtungsAufrufer("app", Path.of("TresorProbe.java"), aufruf));
        assertEquals(List.of(), verdrahtungsAufrufer("app", Path.of("Fremd.java"), "mein" + VERDRAHTUNG + "X()"),
                "ganze Woerter");
        assertEquals(List.of(), verdrahtungsAufrufer("app", Path.of("Fremd.java"), "nichts"));
    }

    @Test
    void selbsttest_dieSucheImRepositoryFindetDateiUndZwischendatei_ausserhalbVonTargetUndGit(
            @TempDir Path ordner) throws IOException {
        Files.createDirectories(ordner.resolve("a").resolve("b"));
        Files.createDirectories(ordner.resolve("target"));
        Files.createDirectories(ordner.resolve(".git"));
        Files.write(ordner.resolve("a").resolve("b").resolve(DATEI), new byte[] {1});
        Files.write(ordner.resolve("a").resolve("skillshield-tresor.bin.0123456789abcdef.neu"), new byte[] {1});
        Files.write(ordner.resolve("a").resolve("skillshield-tresor.bin.alt"), new byte[] {1});
        Files.write(ordner.resolve("target").resolve(DATEI), new byte[] {1});
        Files.write(ordner.resolve(".git").resolve(DATEI), new byte[] {1});

        List<String> fund = dateienImRepository(ordner);

        assertEquals(2, fund.size(), fund.toString());
        assertTrue(fund.stream().anyMatch(f -> f.endsWith(DATEI)), "die Tresordatei wird gefunden");
        assertTrue(fund.stream().anyMatch(f -> f.endsWith(".neu")), "die Zwischendatei wird gefunden");
        assertEquals(List.of(), dateienImRepository(Files.createDirectory(ordner.resolve("leer"))));
    }
}
