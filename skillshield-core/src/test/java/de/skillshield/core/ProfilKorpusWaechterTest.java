package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Waechter fuer die Dateien unter {@code src/test/resources/de/skillshield/core/profil/} (Plan profil-grundlage,
 * Kapitel 7.2, T-2; Anforderung AK-61). Jede Datei dort muss strikt als UTF-8 ohne BOM lesbar sein und darf keine
 * E-Mail-Adresse mit nicht reservierter Endung, keine IPv4 ausserhalb der Dokumentationsnetze und keine Form nach
 * AK-50 der Geheimnis-Erkennung (JWT, privater PEM-Kopf, Praefix-Token) enthalten; die Regeln sind die von
 * {@link GeheimnisKorpusWaechterTest}, die Zeilen werden mit denselben Hilfsmethoden geprueft. Ziffernketten prueft
 * der bestehende Waechter {@code TestdatenSynthetischTest}, der auch die Ressourcen liest; er bleibt unveraendert und
 * bekommt keine Ausnahme.
 *
 * <p>Dazu gilt AK-61: Im Repository liegt ausserhalb von {@code target} (und {@code .git}) keine Datei mit dem Namen
 * {@code skillshield-profil.txt}; Testprofile haben andere Namen. Meldungen nennen Datei, Zeile und Art, nie den Wert.
 */
class ProfilKorpusWaechterTest {

    private static final Path PROFILE = Path.of("src", "test", "resources", "de", "skillshield", "core", "profil");
    private static final String VERBOTENER_NAME = "skillshield-profil.txt";

    private static List<Path> dateien() {
        assertTrue(Files.isDirectory(PROFILE), "Verzeichnis der Profile fehlt");
        try (Stream<Path> s = Files.walk(PROFILE)) {
            return s.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Pfade (relativ zur Wurzel, mit Schraegstrich) aller Dateien mit dem verbotenen Namen ausserhalb von target. */
    static List<String> verbotene(Path wurzel) {
        List<String> gefunden = new ArrayList<>();
        try {
            Files.walkFileTree(wurzel, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    String name = dir.getFileName() == null ? "" : dir.getFileName().toString();
                    if (!dir.equals(wurzel) && (name.equals("target") || name.equals(".git"))) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    // Windows unterscheidet Gross- und Kleinschreibung nicht: auch Skillshield-Profil.txt zaehlt
                    if (file.getFileName().toString().equalsIgnoreCase(VERBOTENER_NAME)) {
                        gefunden.add(wurzel.relativize(file).toString().replace('\\', '/'));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return gefunden;
    }

    private static Path projektWurzel() {
        for (Path p = Path.of("").toAbsolutePath().normalize(); p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("skillshield-core").resolve("src"))) {
                return p;
            }
        }
        throw new IllegalStateException("Projektwurzel (Verzeichnis mit skillshield-core/src) nicht gefunden");
    }

    // ------------------------------------------------------------------ Lauf ueber die Dateien

    @Test
    void profilDateien_strengesUtf8OhneBom_keineVerbotenenFormen() throws IOException {
        List<Path> dateien = dateien();
        List<String> namen = dateien.stream().map(p -> p.getFileName().toString()).toList();
        assertEquals(List.of("negativkorpus.txt", "profil-a.txt", "profil-b.txt"), namen);
        List<String> meldungen = new ArrayList<>();
        for (Path datei : dateien) {
            String name = datei.getFileName().toString();
            String text = SynthetischeGeheimnisse.dekodiere(Files.readAllBytes(datei), name);
            meldungen.addAll(GeheimnisKorpusWaechterTest.pruefeText(name, text));
        }
        assertEquals(List.of(), meldungen);
    }

    @Test
    void repository_hatKeineDateiSkillshieldProfilTxt_ausserhalbVonTarget() {
        assertEquals(List.of(), verbotene(projektWurzel()));
    }

    // ------------------------------------------------------------------ Selbsttests

    @Test
    void selbsttest_verbotenerDateiname_wirdGemeldet_targetUndGitWerdenUebergangen(@TempDir Path wurzel)
            throws IOException {
        Files.createDirectories(wurzel.resolve("app"));
        Files.createDirectories(wurzel.resolve("modul/target"));
        Files.createDirectories(wurzel.resolve(".git"));
        Files.writeString(wurzel.resolve("modul/target/" + VERBOTENER_NAME), "x");
        Files.writeString(wurzel.resolve(".git/" + VERBOTENER_NAME), "x");
        Files.writeString(wurzel.resolve("app/profil-a.txt"), "x");
        assertEquals(List.of(), verbotene(wurzel));
        Files.writeString(wurzel.resolve("app/" + VERBOTENER_NAME), "x");
        Files.writeString(wurzel.resolve(VERBOTENER_NAME), "x");
        assertEquals(List.of("app/" + VERBOTENER_NAME, VERBOTENER_NAME),
                verbotene(wurzel).stream().sorted().toList());
        // eigene Ordner, damit die Namen auch auf Dateisystemen ohne Unterscheidung nicht zusammenfallen
        Files.createDirectories(wurzel.resolve("g1"));
        Files.createDirectories(wurzel.resolve("g2"));
        Files.writeString(wurzel.resolve("g1/Skillshield-Profil.txt"), "x");
        Files.writeString(wurzel.resolve("g2/SKILLSHIELD-PROFIL.TXT"), "x");
        assertEquals(4, verbotene(wurzel).size(), "Dateinamen werden ohne Gross-/Kleinschreibung verglichen");
    }

    @Test
    void selbsttest_emailUndIpv4_werdenGemeldet_ohneWert() {
        String mail = "erika" + "@" + "praxis-beispiel" + "." + "de";
        assertEquals(List.of("d:2: E-Mail-Adresse mit nicht reservierter Endung"),
                GeheimnisKorpusWaechterTest.pruefeText("d", "ok\n" + mail));
        assertEquals(List.of("d:1: IPv4 ausserhalb der Dokumentationsnetze"),
                GeheimnisKorpusWaechterTest.pruefeText("d", "Server 10." + "20.30.47 antwortet"));
        assertEquals(List.of(),
                GeheimnisKorpusWaechterTest.pruefeText("d", "Server 192.0.2.47 und a" + "@" + "b.example"));
    }
}
