package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Das Startskript ohne passendes Java (einsatzreife T-4, AK-17): {@code SkillShield.cmd} aus dem Paket, in einer Kopie
 * im Ordner {@code Test Ordner aeoeue} (Leerzeichen und Umlaute), mit {@code cmd.exe /d /s /c} gestartet. Der Suchpfad
 * ist nur {@code System32} (kein Java) bzw. ein vorhandenes Java vor Version 21 plus {@code System32}; die Eingabe
 * kommt aus einer leeren Datei, damit {@code pause} nicht haengt; Frist 30 Sekunden. Erwartet wird der Rueckgabewert
 * 1, die Namen "Java 21" und {@code winget install EclipseAdoptium.Temurin.21.JRE} im Text und keine JVM-Meldung
 * ("Exception", "Error:"). Bei einem alten Java nennt der Text die gefundene Version.
 *
 * <p>Das Programm selbst startet in diesen Faellen nie; es oeffnet kein Fenster. Temp, Heim und die Variablen
 * {@code LOCALAPPDATA} und {@code APPDATA} zeigen auf Ordner unter {@code target/hauptprobe}; der echte
 * Benutzerordner wird nicht angefasst. Ein altes Java wird nur im Suchpfad gesucht ({@code release}-Datei lesen) und
 * nur fuer {@code java -version} durch das Skript gestartet. Gibt es auf dem Rechner kein Java vor 21, meldet der
 * Test "uebersprungen" (nicht geprueft), nicht "bestanden". Laeuft im Lauf {@code jar-tests}.
 */
class StartskriptOhneJavaIT {

    private static final Duration FRIST = Duration.ofSeconds(30);
    private static final String BEFEHL = "winget install EclipseAdoptium.Temurin.21.JRE";

    private static Path paket() {
        String ordner = System.getProperty("skillshield.paket");
        assumeTrue(ordner != null, "nur im Lauf jar-tests nach package (skillshield.paket fehlt)");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "SkillShield.cmd laeuft nur unter Windows");
        Path paket = Path.of(ordner);
        assertTrue(Files.isDirectory(paket), "der Auslieferungsordner fehlt (Ausfuehrung paket-bauen)");
        return paket;
    }

    private static Path system32() {
        return Path.of(System.getenv("SystemRoot"), "System32");
    }

    /** Startet {@code SkillShield.cmd} aus dem Probeordner mit genau diesem Suchpfad; liefert den Lauf. */
    private static StartketteIT.Lauf starteSkript(Probenumgebung umgebung, String name, String suchpfad)
            throws IOException, InterruptedException {
        Path skript = umgebung.probeordner().resolve("SkillShield.cmd");
        assertTrue(Files.isRegularFile(skript), "SkillShield.cmd im Probeordner");
        return StartketteIT.starte(umgebung, name, List.of(system32().resolve("cmd.exe").toString(), "/d", "/s", "/c",
                "\"\"" + skript + "\"\""), Map.of("PATH", suchpfad), FRIST);
    }

    private static String text(Path datei) throws IOException {
        return Files.readString(datei, StandardCharsets.ISO_8859_1);
    }

    /** Keine JVM-Meldung und kein Absturz: weder in der Ausgabe noch als Absturzdatei. */
    private static void keineJvmMeldung(String ausgabe, String fehler, Probenumgebung umgebung) throws IOException {
        for (String text : List.of(ausgabe, fehler)) {
            assertFalse(text.contains("Exception"), "keine Ausnahme-Meldung");
            assertFalse(text.contains("Error:"), "keine JVM-Fehlermeldung");
            assertFalse(text.contains("java.lang"), "keine Java-Klasse in der Meldung");
        }
        assertEquals("", fehler.strip(), "nichts in der Fehlerausgabe");
        try (var dateien = Files.walk(umgebung.wurzel())) {
            assertTrue(dateien.noneMatch(p -> p.getFileName().toString().startsWith("hs_err")),
                    "keine Absturzdatei einer JVM");
        }
    }

    /**
     * Der Satz, den {@code SkillShield.cmd} (Zeile "Gefunden wurde Java %JAVAVERSION%, ...") bei zu altem Java
     * ausgibt: die volle Versionszeichenfolge aus {@code java -version} (bei Java 8 {@code 1.8.0_292}, nicht
     * "8"), die {@code JAVA_VERSION} der {@code release}-Datei ohne Anfuehrungszeichen entspricht.
     */
    static String meldungGefunden(String version) {
        return "Gefunden wurde Java " + version + ",";
    }

    /** Die Hauptversion aus einem Versionstext ({@code 17.0.16} gibt 17, {@code 1.8.0_292} gibt 8); sonst -1. */
    static int hauptversion(String version) {
        String[] teile = version.strip().split("[.\\-+_]");
        try {
            int erste = Integer.parseInt(teile[0]);
            return erste == 1 && teile.length > 1 ? Integer.parseInt(teile[1]) : erste;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Die {@code JAVA_VERSION} aus der Datei {@code release} neben dem {@code bin}-Ordner; leer, wenn es keine gibt. */
    static Optional<String> versionAusRelease(Path bin) throws IOException {
        Path release = bin.getParent() == null ? null : bin.getParent().resolve("release");
        if (release == null || !Files.isRegularFile(release)) {
            return Optional.empty();
        }
        for (String zeile : Files.readAllLines(release, StandardCharsets.ISO_8859_1)) {
            if (zeile.startsWith("JAVA_VERSION=")) {
                return Optional.of(zeile.substring("JAVA_VERSION=".length()).replace("\"", "").strip());
            }
        }
        return Optional.empty();
    }

    /** Das erste {@code bin} im Suchpfad mit {@code java.exe} und {@code javaw.exe} und einer Version vor 21. */
    private static Optional<Path> aeltereJavaBin() throws IOException {
        return aeltereJavaBin(System.getenv("PATH"));
    }

    /**
     * Wie {@link #aeltereJavaBin()} fuer einen gegebenen Suchpfad; nur absolute Eintraege zaehlen (ein relativer
     * Eintrag haengt vom Arbeitsverzeichnis ab und wird nie gelesen).
     */
    static Optional<Path> aeltereJavaBin(String pfad) throws IOException {
        if (pfad == null) {
            return Optional.empty();
        }
        for (String eintrag : pfad.split(";")) {
            if (eintrag.isBlank()) {
                continue;
            }
            Path bin;
            try {
                bin = Path.of(eintrag.strip());
            } catch (InvalidPathException e) {
                continue;
            }
            if (!bin.isAbsolute()) {
                continue;
            }
            if (Files.isRegularFile(bin.resolve("java.exe")) && Files.isRegularFile(bin.resolve("javaw.exe"))) {
                Optional<String> version = versionAusRelease(bin);
                if (version.isPresent() && hauptversion(version.get()) > 0 && hauptversion(version.get()) < 21) {
                    return Optional.of(bin);
                }
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ AK-17

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void keinJavaImSuchpfad_code1_nenntJava21UndInstallationsbefehl_ohneJvmMeldung() throws Exception {
        Path paket = paket();
        assumeFalse(Files.exists(system32().resolve("java.exe")) || Files.exists(system32().resolve("javaw.exe")),
                "System32 enthaelt ein Java: der Fall ist hier nicht nachstellbar");
        try (Probenumgebung umgebung = Probenumgebung.anlegen(paket, "startskript-ohne-java")) {
            long start = System.nanoTime();
            StartketteIT.Lauf lauf = starteSkript(umgebung, "ohneJava", system32().toString());
            long dauerMs = (System.nanoTime() - start) / 1_000_000;

            String aus = text(lauf.aus());
            assertEquals(1, lauf.code(), "Rueckgabewert ohne Java");
            assertTrue(aus.contains("Java 21"), "nennt Java 21");
            assertTrue(aus.contains(BEFEHL), "nennt den Installationsbefehl");
            assertFalse(aus.contains("zu alt"), "es ist kein altes Java, sondern keines");
            keineJvmMeldung(aus, text(lauf.fehler()), umgebung);
            assertTrue(dauerMs < FRIST.toMillis(), "endet in unter 30 Sekunden");
            assertEquals(List.of(), spuren(umgebung.fallenLokal()), "Fallenordner LOCALAPPDATA bleibt leer");
            assertEquals(List.of(), spuren(umgebung.fallenRoaming()), "Fallenordner APPDATA bleibt leer");
            assertFalse(Files.exists(Probenumgebung.tresorordner(umgebung.heim())), "kein Tresorordner im Heim");
        }
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void javaZuAlt_code1_nenntDieGefundeneVersionUndInstallationsbefehl_ohneJvmMeldung() throws Exception {
        Path paket = paket();
        Optional<Path> alt = aeltereJavaBin();
        assumeTrue(alt.isPresent(), "nicht geprueft: im Suchpfad liegt kein Java vor Version 21");
        String version = versionAusRelease(alt.get()).orElseThrow();
        try (Probenumgebung umgebung = Probenumgebung.anlegen(paket, "startskript-zu-alt")) {
            StartketteIT.Lauf lauf = starteSkript(umgebung, "zuAlt", alt.get() + ";" + system32());

            String aus = text(lauf.aus());
            assertEquals(1, lauf.code(), "Rueckgabewert bei zu altem Java");
            assertTrue(aus.contains("zu alt"), "sagt, dass die Version zu alt ist");
            assertTrue(aus.contains(meldungGefunden(version)), "nennt die gefundene Version");
            assertTrue(aus.contains("Java 21"), "nennt Java 21");
            assertTrue(aus.contains(BEFEHL), "nennt den Installationsbefehl");
            keineJvmMeldung(aus, text(lauf.fehler()), umgebung);
            assertEquals(List.of(), spuren(umgebung.fallenLokal()), "Fallenordner LOCALAPPDATA bleibt leer");
            assertEquals(List.of(), spuren(umgebung.fallenRoaming()), "Fallenordner APPDATA bleibt leer");
        }
    }

    private static List<Path> spuren(Path ordner) throws IOException {
        try (var s = Files.walk(ordner)) {
            return s.filter(p -> !p.equals(ordner)).toList();
        }
    }

    // ------------------------------------------------------------------ Selbsttests der Hilfen

    @Test
    void selbsttest_hauptversion() {
        assertEquals(17, hauptversion("17.0.16"));
        assertEquals(8, hauptversion("1.8.0_292"));
        assertEquals(21, hauptversion("21-ea"));
        assertEquals(21, hauptversion("21+35"));
        assertEquals(-1, hauptversion("abc"));
        assertEquals(-1, hauptversion(""));
    }

    @Test
    void selbsttest_meldungGefunden_nenntBeiJava8DieVolleVersion_wieDasSkriptSieAusgibt() throws IOException {
        // das Skript gibt "Gefunden wurde Java %JAVAVERSION%, gebraucht wird ..." aus (Zeile 68)
        String skript = Files.readString(Path.of("src", "main", "start", "SkillShield.cmd"),
                StandardCharsets.ISO_8859_1);
        assertTrue(skript.contains("echo Gefunden wurde Java %JAVAVERSION%, gebraucht"), "Wortlaut des Skripts");
        assertEquals("Gefunden wurde Java 1.8.0_292,", meldungGefunden("1.8.0_292"));
        assertEquals("Gefunden wurde Java 17.0.16,", meldungGefunden("17.0.16"));
        assertEquals(8, hauptversion("1.8.0_292"));
    }

    @Test
    void selbsttest_aeltereJavaBin_nimmtNurAbsoluteEintraegeMitJavaVor21(@TempDir Path ordner) throws IOException {
        Path jdk17 = jdkAttrappe(ordner.resolve("jdk17"), "17.0.16");
        Path jdk21 = jdkAttrappe(ordner.resolve("jdk21"), "21.0.1");
        Path jdk8 = jdkAttrappe(ordner.resolve("jdk8"), "1.8.0_292");
        assertEquals(Optional.empty(), aeltereJavaBin(null));
        assertEquals(Optional.empty(), aeltereJavaBin(jdk21.toString() + ";;"));
        assertEquals(Optional.of(jdk17), aeltereJavaBin(jdk21 + ";" + jdk17 + ";" + jdk8));
        assertEquals(Optional.of(jdk8), aeltereJavaBin(jdk8.toString()));
        assertEquals(Optional.empty(), aeltereJavaBin("relativ\\bin;bin"), "relative Eintraege zaehlen nicht");
        // ein relativer Eintrag, der vom Arbeitsverzeichnis aus auf das alte Java zeigt, wird ignoriert
        Path arbeit = Path.of("").toAbsolutePath();
        boolean gleicheWurzel = arbeit.getRoot() != null && arbeit.getRoot().equals(jdk17.getRoot());
        if (gleicheWurzel) {
            Path relativ = arbeit.relativize(jdk17);
            assertFalse(relativ.isAbsolute());
            assertEquals(Optional.empty(), aeltereJavaBin(relativ.toString()), "relativ auf ein altes Java: ignoriert");
        }
    }

    private static Path jdkAttrappe(Path jdk, String version) throws IOException {
        Path bin = Files.createDirectories(jdk.resolve("bin"));
        Files.writeString(bin.resolve("java.exe"), "x");
        Files.writeString(bin.resolve("javaw.exe"), "x");
        Files.writeString(jdk.resolve("release"), "JAVA_VERSION=\"" + version + "\"\n", StandardCharsets.ISO_8859_1);
        return bin;
    }

    @Test
    void selbsttest_versionAusRelease(@TempDir Path ordner) throws IOException {
        Path bin = Files.createDirectories(ordner.resolve("jdk").resolve("bin"));
        assertEquals(Optional.empty(), versionAusRelease(bin), "ohne release-Datei");
        Files.writeString(ordner.resolve("jdk").resolve("release"), "IMPLEMENTOR=\"x\"\nJAVA_VERSION=\"17.0.16\"\n",
                StandardCharsets.ISO_8859_1);
        assertEquals(Optional.of("17.0.16"), versionAusRelease(bin));
    }
}
