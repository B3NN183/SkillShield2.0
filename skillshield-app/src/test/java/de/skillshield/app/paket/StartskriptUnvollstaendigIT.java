package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Das Startskript bei unvollstaendigem Programmordner (installationspaket T-2, AK-11, AK-13, AK-14, AK-17, AK-36;
 * ersetzt {@code StartskriptOhneJavaIT}): {@code SkillShield.cmd} aus {@code src/main/start}, kopiert in den
 * Probeordner {@code Test Ordner (aeoeue)} (Leerzeichen, Klammern, Umlaute), gestartet mit
 * {@code cmd.exe /d /s /c}. Die Eingabe kommt aus einer leeren Datei, damit {@code pause} nicht haengt; Frist 30
 * Sekunden. Erwartet wird in jedem Fall der Rueckgabewert 1 (er belegt, dass der Zweig mit {@code start} nicht lief,
 * denn dieser endet mit 0), der Satz zum Entpacken, keine JVM-Meldung und kein Pfad in der Ausgabe; Ordner,
 * Fallenordner und Heim bleiben unveraendert.
 *
 * <p>Das Programm startet in diesen Faellen nie; es oeffnet kein Fenster. Temp, Heim und die Variablen
 * {@code LOCALAPPDATA} und {@code APPDATA} zeigen auf Ordner unter {@code target/hauptprobe}; der echte
 * Benutzerordner wird nicht angefasst. Die Tests zum Text des Skripts lesen nur die Quelldatei.
 */
class StartskriptUnvollstaendigIT {

    private static final Duration FRIST = Duration.ofSeconds(30);
    private static final Path SKRIPT_QUELLE = Path.of("src", "main", "start", "SkillShield.cmd");

    private static Path paket() {
        String ordner = System.getProperty("skillshield.paket");
        assumeTrue(ordner != null, "nur im Lauf jar-tests nach package (skillshield.paket fehlt)");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "SkillShield.cmd laeuft nur unter Windows");
        return Path.of(ordner);
    }

    private static Path system32() {
        return Path.of(System.getenv("SystemRoot"), "System32");
    }

    /** Eine Umgebung, deren Probeordner nur {@code SkillShield.cmd} enthaelt (die Quelle des Pakets, byte-gleich). */
    private static Probenumgebung umgebungNurMitSkript(Path paket, String name) throws IOException {
        // Ein Paketordner, den es nicht gibt: anlegen() kopiert dann nichts, nur der Ort (target/hauptprobe) zaehlt.
        Probenumgebung umgebung = Probenumgebung.anlegen(paket.resolveSibling("gibt-es-nicht"), name);
        umgebung.kopiere(SKRIPT_QUELLE);
        return umgebung;
    }

    /** Startet {@code SkillShield.cmd} aus dem Probeordner mit diesem Suchpfad, Umgebung und Arbeitsordner. */
    private static StartketteIT.Lauf starteSkript(Probenumgebung umgebung, String name, Map<String, String> variablen,
                                                  Path arbeitsordner) throws IOException, InterruptedException {
        Path skript = umgebung.probeordner().resolve("SkillShield.cmd");
        assertTrue(Files.isRegularFile(skript), "SkillShield.cmd im Probeordner");
        return StartketteIT.starte(umgebung, name, List.of(system32().resolve("cmd.exe").toString(), "/d", "/s", "/c",
                "\"\"" + skript + "\"\""), variablen, FRIST, arbeitsordner);
    }

    private static String text(Path datei) throws IOException {
        return Files.readString(datei, StandardCharsets.ISO_8859_1);
    }

    /** Namen, Groessen und SHA-256 aller Dateien und Ordner unterhalb des Ordners (nur Metadaten, sortiert). */
    private static List<String> schnappschuss(Path ordner) throws IOException {
        List<String> eintraege = new ArrayList<>();
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.filter(q -> !q.equals(ordner)).toList()) {
                String relativ = ordner.relativize(p).toString();
                eintraege.add(Files.isRegularFile(p) ? relativ + "|" + Files.size(p) + "|" + PaketBauSchritt.sha256(p)
                        : relativ + "|Ordner");
            }
        }
        return eintraege.stream().sorted().toList();
    }

    /**
     * Die Pruefung der Meldung (AK-11, AK-14, AK-36): Satz zum Entpacken, keine JVM-Meldung und kein Absturz, kein
     * Pfad (weder der des Probeordners noch irgendein Laufwerkspfad) und kein Prozentausdruck in der Ausgabe.
     */
    private static void pruefeMeldung(StartketteIT.Lauf lauf, Probenumgebung umgebung) throws IOException {
        String ausgabe = text(lauf.aus());
        String fehler = text(lauf.fehler());
        assertEquals(1, lauf.code(), "Rueckgabewert bei unvollstaendigem Ordner");
        assertTrue(ausgabe.contains("Der Programmordner ist nicht vollstaendig"), "sagt, was los ist");
        assertTrue(ausgabe.contains("ZIP-Datei zuerst"), "nennt das Entpacken");
        assertTrue(ausgabe.contains("Alle extrahieren"), "nennt den Weg im Explorer");
        assertTrue(ausgabe.contains("Ansprechpartner"), "nennt, wen man fragt");
        for (String teil : List.of(ausgabe, fehler)) {
            assertFalse(teil.contains("Exception"), "keine Ausnahme-Meldung");
            assertFalse(teil.contains("Error:"), "keine JVM-Fehlermeldung");
            assertFalse(teil.contains("java.lang"), "keine Java-Klasse in der Meldung");
            assertFalse(teil.contains("winget"), "kein Installationsbefehl");
            assertFalse(teil.toLowerCase(Locale.ROOT).contains(umgebung.wurzel().toString().toLowerCase(Locale.ROOT)),
                    "kein Pfad der Probe in der Ausgabe");
            assertFalse(teil.matches("(?s).*[A-Za-z]:\\\\.*"), "kein Laufwerkspfad in der Ausgabe");
            assertFalse(teil.contains("%"), "kein Prozentausdruck in der Ausgabe");
        }
        assertEquals("", fehler.strip(), "nichts in der Fehlerausgabe");
        try (Stream<Path> dateien = Files.walk(umgebung.wurzel())) {
            assertTrue(dateien.noneMatch(p -> p.getFileName().toString().startsWith("hs_err")),
                    "keine Absturzdatei einer JVM");
        }
    }

    private static void pruefeKeineSpuren(Probenumgebung umgebung) throws IOException {
        assertEquals(List.of(), schnappschuss(umgebung.fallenLokal()), "Fallenordner LOCALAPPDATA bleibt leer");
        assertEquals(List.of(), schnappschuss(umgebung.fallenRoaming()), "Fallenordner APPDATA bleibt leer");
        assertFalse(Files.exists(Probenumgebung.tresorordner(umgebung.heim())), "kein Tresorordner im Heim");
    }

    // ------------------------------------------------------------------ AK-14

    /** (a) Nur die Startdatei liegt im Ordner, wie nach dem Doppelklick direkt aus der ZIP-Datei. */
    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void nurDieStartdatei_code1_nenntDasEntpacken_ordnerUndFallenBleibenUnveraendert() throws Exception {
        Path paket = paket();
        try (Probenumgebung umgebung = umgebungNurMitSkript(paket, "startskript-nur-cmd")) {
            List<String> vorher = schnappschuss(umgebung.probeordner());
            assertEquals(1, vorher.size(), "im Probeordner liegt nur die Startdatei");
            long start = System.nanoTime();

            StartketteIT.Lauf lauf = starteSkript(umgebung, "nurCmd", Map.of("PATH", system32().toString()),
                    umgebung.ausgaben());

            pruefeMeldung(lauf, umgebung);
            assertTrue((System.nanoTime() - start) / 1_000_000 < FRIST.toMillis(), "endet in unter 30 Sekunden");
            assertEquals(vorher, schnappschuss(umgebung.probeordner()), "der Ordner blieb unveraendert");
            pruefeKeineSpuren(umgebung);
        }
    }

    // ------------------------------------------------------------------ AK-11

    /** (b) Die JAR liegt da, die Laufzeit fehlt; ein Java im Suchpfad und {@code JAVA_HOME} werden nicht benutzt. */
    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void jarOhneLaufzeit_trotzFremdemJavaUndJavaHome_gleicheMeldung_code1_keinStart() throws Exception {
        Path paket = paket();
        try (Probenumgebung umgebung = umgebungNurMitSkript(paket, "startskript-ohne-laufzeit")) {
            // Eine Attrappe statt der echten JAR: Das Skript prueft nur das Vorhandensein, und sollte es doch ein
            // Java starten, scheitert der Start an der Attrappe, statt ein Fenster zu oeffnen.
            Files.writeString(umgebung.probeordner().resolve("skillshield.jar"), "attrappe");
            List<String> vorher = schnappschuss(umgebung.probeordner());
            Path jdk = Path.of(System.getProperty("java.home"));

            StartketteIT.Lauf lauf = starteSkript(umgebung, "ohneLaufzeit",
                    Map.of("PATH", jdk.resolve("bin") + ";" + system32(), "JAVA_HOME", jdk.toString()),
                    umgebung.ausgaben());

            pruefeMeldung(lauf, umgebung);
            assertEquals(vorher, schnappschuss(umgebung.probeordner()), "der Ordner blieb unveraendert");
            pruefeKeineSpuren(umgebung);
        }
    }

    // ------------------------------------------------------------------ AK-13

    /** (c) Aufruf aus einem anderen aktuellen Ordner: Das Skript prueft nur den eigenen Ordner, nicht den aktuellen. */
    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void aufrufAusAnderemOrdner_pruefeNurDenEigenenOrdner_nichtDenAktuellen() throws Exception {
        Path paket = paket();
        try (Probenumgebung umgebung = umgebungNurMitSkript(paket, "startskript-anderer-ordner")) {
            Path anderer = Files.createDirectories(umgebung.wurzel().resolve("anderer-ordner"));
            Files.writeString(anderer.resolve("skillshield.jar"), "attrappe");
            Files.createDirectories(anderer.resolve("laufzeit").resolve("bin"));
            List<String> vorher = schnappschuss(umgebung.probeordner());

            StartketteIT.Lauf lauf = starteSkript(umgebung, "andererOrdner", Map.of("PATH", system32().toString()),
                    anderer);

            pruefeMeldung(lauf, umgebung);
            assertEquals(vorher, schnappschuss(umgebung.probeordner()), "der Ordner des Skripts blieb unveraendert");
            pruefeKeineSpuren(umgebung);
        }
    }

    // ------------------------------------------------------------------ Text des Skripts (AK-11, AK-12, AK-17, AK-36)

    private static List<String> zeilen() throws IOException {
        return Files.readAllLines(SKRIPT_QUELLE, StandardCharsets.ISO_8859_1);
    }

    @Test
    void skript_suchtKeinJavaUndRuftKeinNetzprogrammAuf() throws IOException {
        String text = String.join("\n", zeilen());
        for (String verboten : List.of("where", "winget", "curl", "bitsadmin", "powershell", "certutil", "http",
                "JAVA_HOME")) {
            assertFalse(text.toLowerCase(Locale.ROOT).contains(verboten.toLowerCase(Locale.ROOT)),
                    "Startskript enthaelt " + verboten);
        }
    }

    @Test
    void skript_startetNurDieLaufzeitNebenSich_undErstNachBeidenPruefungen() throws IOException {
        List<String> zeilen = zeilen();
        List<String> starts = zeilen.stream().filter(z -> z.startsWith("start \"\" ")).toList();
        assertEquals(1, starts.size(), "genau eine Startzeile");
        assertTrue(starts.get(0).startsWith("start \"\" \"%~dp0laufzeit\\bin\\javaw.exe\" -XX:"),
                "gestartet wird nur die javaw.exe im Ordner laufzeit neben dem Skript");
        int start = zeilen.indexOf(starts.get(0));
        List<Integer> pruefungen = new ArrayList<>();
        for (int i = 0; i < zeilen.size(); i++) {
            if (zeilen.get(i).startsWith("if not exist \"%~dp0") && zeilen.get(i).endsWith("goto unvollstaendig")) {
                pruefungen.add(i);
            }
        }
        assertEquals(2, pruefungen.size(), "je eine Pruefung fuer JAR und javaw.exe");
        assertTrue(pruefungen.stream().allMatch(i -> i < start), "beide Pruefungen stehen vor dem Start");
        assertTrue(zeilen.contains("if not exist \"%~dp0skillshield.jar\" goto unvollstaendig"), "Pruefung der JAR");
        assertTrue(zeilen.contains("if not exist \"%~dp0laufzeit\\bin\\javaw.exe\" goto unvollstaendig"),
                "Pruefung der Laufzeit");
        assertTrue(zeilen.contains("exit /b 1"), "die Meldung endet mit Rueckgabewert 1");
    }

    @Test
    void skript_keineEchoZeileHatEinProzentzeichenOderEinenPfad() throws IOException {
        for (String zeile : zeilen()) {
            if (zeile.startsWith("echo")) {
                assertFalse(zeile.contains("%"), "echo-Zeile mit Prozentzeichen: " + zeile);
                assertFalse(zeile.matches(".*[A-Za-z]:\\\\.*"), "echo-Zeile mit Laufwerkspfad: " + zeile);
                assertFalse(zeile.contains("\\"), "echo-Zeile mit Pfad: " + zeile);
            }
        }
    }
}
