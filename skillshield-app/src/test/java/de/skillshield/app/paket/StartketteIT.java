package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.spi.ToolProvider;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die Startkette ohne Fenster (einsatzreife T-1: Messung V-1 und V-2, AK-19 und AK-20 als Machbarkeit; ab T-5
 * Regressionstest): Skript, Laufzeitbild, Probe-Agent und Programm, immer mit {@code -Djava.awt.headless=true}. Das
 * Programm meldet dann "kein Bildschirm" und endet mit Code 2; es oeffnet nie ein Fenster. Der Agent belegt, dass
 * {@code user.home} das Wegwerf-Heim ist, bevor das Programm etwas liest; der echte Tresorordner des Benutzers wird nur
 * als Metadaten-Schnappschuss vor und nach dem Lauf verglichen (AK-19).
 *
 * <p>Laeuft nur im Lauf {@code jar-tests} nach {@code package} (Systemeigenschaften {@code skillshield.jar},
 * {@code skillshield.cmd}, {@code skillshield.testclasses}); sonst meldet die Klasse "uebersprungen". Alle Dateien
 * liegen unter {@code target/hauptprobe}. Die Ergebnisdatei des Agenten enthaelt nur Schrittnamen. Die Messwerte
 * (Dauer in Millisekunden) stehen als Zeilen {@code MESSUNG ...} in der Ausgabe des Laufs.
 */
class StartketteIT {

    private static final Duration FRIST_PROZESS = Duration.ofSeconds(60);
    private static final Duration FRIST_BILD = Duration.ofSeconds(60);

    /** Die vier Optionen aus der {@code start}-Zeile von {@code SkillShield.cmd}. */
    private static final List<String> SKRIPT_OPTIONEN = List.of("-XX:-UsePerfData", "-XX:+DisableAttachMechanism",
            "-XX:ErrorFile=NUL", "-XX:-CreateCoredumpOnCrash");

    /** Umgestellt durch einsatzreife T-4: von private auf paketintern (StartskriptUnvollstaendigIT nutzt starte). */
    record Lauf(int code, Path aus, Path fehler) { }

    @BeforeAll
    static void voraussetzungen() {
        assumeTrue(System.getProperty("skillshield.jar") != null && System.getProperty("skillshield.cmd") != null
                && System.getProperty("skillshield.testclasses") != null,
                "nur im Lauf jar-tests nach package (Systemeigenschaften fehlen)");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "SkillShield.cmd laeuft nur unter Windows");
    }

    // ------------------------------------------------------------------ Hilfen

    private static Path jar() {
        return Path.of(System.getProperty("skillshield.jar"));
    }

    private static Path skript() {
        return Path.of(System.getProperty("skillshield.cmd"));
    }

    private static Probenumgebung umgebung(String name) throws IOException {
        Probenumgebung umgebung = Probenumgebung.anlegen(jar().getParent().resolve("SkillShield"), name);
        // Gibt es den Paketordner schon (ab T-4), hat anlegen ihn kopiert; sonst kommen die gebauten Dateien hinein.
        for (Path quelle : List.of(jar(), skript())) {
            if (!Files.exists(umgebung.probeordner().resolve(quelle.getFileName().toString()))) {
                umgebung.kopiere(quelle);
            }
        }
        return umgebung;
    }

    /** Vergleich ohne Inhalt in der Meldung: nur die Zahl der Eintraege des echten Bereichs (AK-19). */
    private static void echterBereichGleich(Probenumgebung.Schnappschuss vorher) {
        Probenumgebung.Schnappschuss nachher = Probenumgebung.echterBereich();
        assertTrue(vorher.equals(nachher), "echter Bereich unterscheidet sich (Eintraege vorher "
                + vorher.eintraege().size() + ", nachher " + nachher.eintraege().size() + ")");
    }

    /** Die Optionen der {@code start}-Zeile von {@code SkillShield.cmd} (die Woerter, die mit -XX: beginnen). */
    static List<String> optionenAusStartskript(Path cmd) throws IOException {
        for (String zeile : Files.readAllLines(cmd, StandardCharsets.ISO_8859_1)) {
            if (zeile.startsWith("start \"\" ")) {
                List<String> optionen = new ArrayList<>();
                for (String wort : zeile.split(" ")) {
                    if (wort.startsWith("-XX:")) {
                        optionen.add(wort);
                    }
                }
                return optionen;
            }
        }
        throw new IllegalStateException("Startzeile fehlt");
    }

    private static String mitSchraegstrich(Path pfad) {
        return pfad.toString().replace('\\', '/');
    }

    /** Schreibt den Auftrag fuer den Agenten (Properties, UTF-8); {@code bild} darf {@code null} sein. */
    private static Path auftragSchreiben(Probenumgebung umgebung, String name, String heimText, Path ergebnis,
                                         String bild) throws IOException {
        Properties auftrag = new Properties();
        auftrag.setProperty("szenario", ProbeAgent.START_OHNE_FENSTER);
        auftrag.setProperty("heim", heimText);
        auftrag.setProperty("echt", System.getProperty("user.home"));
        auftrag.setProperty("ergebnis", ergebnis.toString());
        if (bild != null) {
            auftrag.setProperty("bild", bild);
        }
        Path datei = umgebung.ausgaben().resolve(name + ".auftrag");
        try (Writer schreiber = Files.newBufferedWriter(datei, StandardCharsets.UTF_8)) {
            auftrag.store(schreiber, null);
        }
        return datei;
    }

    private static List<String> schritte(Path ergebnis) throws IOException {
        return Files.exists(ergebnis) ? Files.readAllLines(ergebnis, StandardCharsets.UTF_8) : List.of();
    }

    /**
     * Startet einen Prozess in der Wegwerf-Umgebung: leere Eingabe, Ausgaben in Dateien, Zeitgrenze.
     * Umgestellt durch einsatzreife T-4: von private auf paketintern (Wiederverwendung in
     * StartskriptUnvollstaendigIT); bei Zeitueberschreitung werden vor dem Prozess auch seine Kindprozesse beendet.
     */
    static Lauf starte(Probenumgebung umgebung, String name, List<String> befehl,
                               Map<String, String> umgebungsvariablen, Duration frist)
            throws IOException, InterruptedException {
        return starte(umgebung, name, befehl, umgebungsvariablen, frist, umgebung.ausgaben());
    }

    /**
     * Wie {@link #starte(Probenumgebung, String, List, Map, Duration)}, mit frei waehlbarem Arbeitsordner.
     * Umgestellt durch einsatzreife T-5: Ueberladung mit Arbeitsordner ({@code Probestart} startet die zweite JVM im
     * Modulordner, damit {@code ReferenzTicketStand} das Referenz-Ticket relativ lesen kann); das Verhalten der
     * bisherigen Aufrufe (Arbeitsordner = Ausgabeordner) ist unveraendert.
     */
    static Lauf starte(Probenumgebung umgebung, String name, List<String> befehl,
                       Map<String, String> umgebungsvariablen, Duration frist, Path arbeitsordner)
            throws IOException, InterruptedException {
        Path aus = umgebung.ausgaben().resolve(name + ".aus.txt");
        Path fehler = umgebung.ausgaben().resolve(name + ".fehler.txt");
        Path leer = Files.writeString(umgebung.ausgaben().resolve(name + ".eingabe.txt"), "");
        ProcessBuilder bauer = new ProcessBuilder(befehl).directory(arbeitsordner.toFile())
                .redirectInput(ProcessBuilder.Redirect.from(leer.toFile()))
                .redirectOutput(aus.toFile()).redirectError(fehler.toFile());
        for (String variable : List.of("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS", "JAVA_HOME",
                "CLASSPATH")) {
            bauer.environment().remove(variable);
        }
        bauer.environment().put("TEMP", umgebung.temp().toString());
        bauer.environment().put("TMP", umgebung.temp().toString());
        bauer.environment().put("USERPROFILE", umgebung.heim().toString());
        bauer.environment().put("LOCALAPPDATA", umgebung.fallenLokal().toString());
        bauer.environment().put("APPDATA", umgebung.fallenRoaming().toString());
        bauer.environment().putAll(umgebungsvariablen);
        Process prozess = bauer.start();
        boolean fertig;
        try {
            fertig = prozess.waitFor(frist.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            // Umgestellt durch einsatzreife T-5: Bei Unterbrechung wird der Prozess samt Kindern beendet.
            prozess.descendants().forEach(ProcessHandle::destroyForcibly);
            prozess.destroyForcibly();
            throw e;
        }
        if (!fertig) {
            // Umgestellt durch einsatzreife T-4: auch die Kindprozesse beenden (cmd.exe startet z. B. javaw).
            prozess.descendants().forEach(ProcessHandle::destroyForcibly);
            prozess.destroyForcibly();
            prozess.waitFor(10, TimeUnit.SECONDS);
            throw new IllegalStateException("Prozess " + name + " hat die Zeitgrenze ueberschritten");
        }
        return new Lauf(prozess.exitValue(), aus, fehler);
    }

    private static void beendeFallsLaeuft(long pid) {
        ProcessHandle.of(pid).ifPresent(ProcessHandle::destroyForcibly);
    }

    private static long prozessnummer(List<String> schritte) {
        for (String zeile : schritte) {
            if (zeile.startsWith("ok prozess ")) {
                return Long.parseLong(zeile.substring("ok prozess ".length()).trim());
            }
        }
        return -1;
    }

    private static boolean enthaeltFehlerzeile(List<String> schritte) {
        return schritte.stream().anyMatch(z -> z.startsWith("fehler") || z.startsWith("abbruch"));
    }

    // ------------------------------------------------------------------ V-2 und Skript

    @Test
    void startskriptNenntGenauDieVierOptionen() throws IOException {
        assertEquals(SKRIPT_OPTIONEN, optionenAusStartskript(skript()));
    }

    @Test
    @Timeout(value = 3, unit = TimeUnit.MINUTES)
    void jdepsVerlangtKeinModulAusserhalbDerListeDesBildes() throws IOException {
        ToolProvider jdeps = ToolProvider.findFirst("jdeps").orElse(null);
        assumeTrue(jdeps != null, "jdeps nicht im JDK");
        StringWriter ausgabe = new StringWriter();
        int code;
        try (PrintWriter schreiber = new PrintWriter(ausgabe)) {
            code = jdeps.run(schreiber, schreiber, "--multi-release", "21", "--print-module-deps",
                    "--ignore-missing-deps", jar().toString());
        }
        assertEquals(0, code, "jdeps Rueckgabewert");
        String letzte = ausgabe.toString().lines().filter(z -> !z.isBlank()).reduce((a, b) -> b).orElse("");
        List<String> module = List.of(letzte.trim().split(","));
        System.out.println("MESSUNG jdeps-module=" + String.join(",", module));
        assertTrue(Laufzeitbild.MODULE.containsAll(module), "jdeps verlangt Module ausserhalb der Liste des Bildes");
    }

    // ------------------------------------------------------------------ direkter Start (JDK der Testlaufs)

    private List<String> direkterBefehl(Probenumgebung umgebung, Path agent, Path auftrag, String heimText,
                                        Path jarImProbeordner) throws IOException {
        List<String> befehl = new ArrayList<>();
        befehl.add(Path.of(System.getProperty("java.home"), "bin", "java.exe").toString());
        befehl.addAll(optionenAusStartskript(skript()));
        befehl.add("-Djava.awt.headless=true");
        befehl.add("-Dstdout.encoding=UTF-8");
        befehl.add("-Dstderr.encoding=UTF-8");
        befehl.add("-Djava.io.tmpdir=" + umgebung.temp());
        befehl.add("-Duser.home=" + heimText);
        befehl.add("-javaagent:" + agent + "=" + auftrag);
        befehl.add("-jar");
        befehl.add(jarImProbeordner.toString());
        return befehl;
    }

    @Test
    @Timeout(value = 3, unit = TimeUnit.MINUTES)
    void direkterStart_ohneBildschirm_code2_agentLaedt_heimStimmt_keinTresor_echterBereichUnveraendert()
            throws Exception {
        Probenumgebung.Schnappschuss vorher = Probenumgebung.echterBereich();
        System.out.println("MESSUNG echterBereich vorhanden=" + vorher.vorhanden() + " eintraege="
                + vorher.eintraege().size());
        try (Probenumgebung umgebung = umgebung("startkette-direkt")) {
            Path agent = AgentJar.bauen(umgebung.wurzel().resolve("agent.jar"));
            Path ergebnis = umgebung.ausgaben().resolve("direkt.ergebnis.txt");
            String heimText = umgebung.heim().toString();
            Path auftrag = auftragSchreiben(umgebung, "direkt", heimText, ergebnis, null);

            long start = System.nanoTime();
            Lauf lauf = starte(umgebung, "direkt", direkterBefehl(umgebung, agent, auftrag, heimText,
                    umgebung.probeordner().resolve("skillshield.jar")), Map.of(), FRIST_PROZESS);
            long dauerMs = (System.nanoTime() - start) / 1_000_000;

            List<String> schritte = schritte(ergebnis);
            System.out.println("MESSUNG direkterStart-dauer-ms=" + dauerMs + " code=" + lauf.code());
            assertEquals(2, lauf.code(), "Rueckgabewert ohne Bildschirm; Schritte: " + schritte);
            assertEquals("ok heim", schritte.get(0), "Schritte: " + schritte);
            assertEquals("ok geladen", schritte.get(1), "Schritte: " + schritte);
            assertTrue(schritte.contains("ok kein-tresor"), "Schritte: " + schritte);
            assertEquals("ok ende", schritte.get(schritte.size() - 1), "Schritte: " + schritte);
            assertFalse(enthaeltFehlerzeile(schritte), "Schritte: " + schritte);
            assertTrue(Files.readString(lauf.fehler(), StandardCharsets.UTF_8).contains("grafische"),
                    "das Programm lief nach dem Agenten und meldete 'kein Bildschirm'");
            assertFalse(Files.exists(umgebung.tresordatei()), "kein Tresor im Wegwerf-Heim");
            assertFalse(Files.exists(Probenumgebung.tresorordner(umgebung.heim())), "kein Tresorordner im Heim");
            assertTrue(spuren(umgebung.fallenLokal()).isEmpty() && spuren(umgebung.fallenRoaming()).isEmpty(),
                    "Fallenordner bleiben leer");
        }
        echterBereichGleich(vorher);
    }

    @Test
    @Timeout(value = 3, unit = TimeUnit.MINUTES)
    void direkterStart_mitFalschemHeim_endetMitCode3_bevorDasProduktLaeuft() throws Exception {
        Probenumgebung.Schnappschuss vorher = Probenumgebung.echterBereich();
        try (Probenumgebung umgebung = umgebung("startkette-abbruch")) {
            Path agent = AgentJar.bauen(umgebung.wurzel().resolve("agent.jar"));
            Path ergebnis = umgebung.ausgaben().resolve("abbruch.ergebnis.txt");
            Path anderes = Files.createDirectories(umgebung.wurzel().resolve("anderes-heim"));
            // erwartet wird das Wegwerf-Heim, gestartet wird mit einem anderen Ordner als user.home
            Path auftrag = auftragSchreiben(umgebung, "abbruch", umgebung.heim().toString(), ergebnis, null);

            Lauf lauf = starte(umgebung, "abbruch", direkterBefehl(umgebung, agent, auftrag, anderes.toString(),
                    umgebung.probeordner().resolve("skillshield.jar")), Map.of(), FRIST_PROZESS);

            List<String> schritte = schritte(ergebnis);
            assertEquals(3, lauf.code(), "Abbruch der Sicherung; Schritte: " + schritte);
            assertEquals(List.of("abbruch heim"), schritte);
            assertFalse(Files.readString(lauf.fehler(), StandardCharsets.UTF_8).contains("grafische"),
                    "das Produkt darf nicht gelaufen sein");
            assertTrue(Files.readString(lauf.aus(), StandardCharsets.UTF_8).isEmpty(), "keine Ausgabe");
        }
        echterBereichGleich(vorher);
    }

    /** Ohne Programm ({@code java -version}, wie die Versionspruefung des Skripts): der Agent prueft nur das Heim. */
    @Test
    @Timeout(value = 3, unit = TimeUnit.MINUTES)
    void versionsabfrage_ohneProgramm_richtigesHeimLaeuft_falschesHeimEndetMitCode3_ohneZeileInDerErgebnisdatei()
            throws Exception {
        try (Probenumgebung umgebung = umgebung("startkette-version")) {
            Path agent = AgentJar.bauen(umgebung.wurzel().resolve("agent.jar"));
            Path ergebnis = umgebung.ausgaben().resolve("version.ergebnis.txt");
            Path auftrag = auftragSchreiben(umgebung, "version", umgebung.heim().toString(), ergebnis, null);
            Path anderes = Files.createDirectories(umgebung.wurzel().resolve("anderes-heim"));
            String java = Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();

            Lauf richtig = starte(umgebung, "versionRichtig", List.of(java, "-Djava.awt.headless=true",
                    "-Duser.home=" + umgebung.heim(), "-javaagent:" + agent + "=" + auftrag, "-version"), Map.of(),
                    FRIST_PROZESS);
            Lauf falsch = starte(umgebung, "versionFalsch", List.of(java, "-Djava.awt.headless=true",
                    "-Duser.home=" + anderes, "-javaagent:" + agent + "=" + auftrag, "-version"), Map.of(),
                    FRIST_PROZESS);

            assertEquals(0, richtig.code(), "java -version mit richtigem Heim");
            assertEquals(3, falsch.code(), "java -version mit falschem Heim endet mit Abbruchcode");
            assertFalse(Files.exists(ergebnis), "ohne Programm schreibt der Agent nichts");
            assertTrue(Files.readString(falsch.fehler(), StandardCharsets.ISO_8859_1).isEmpty(), "keine Ausgabe");
        }
    }

    private static List<Path> spuren(Path ordner) throws IOException {
        try (Stream<Path> s = Files.walk(ordner)) {
            return s.filter(p -> !p.equals(ordner)).toList();
        }
    }

    // ------------------------------------------------------------------ V-1: Skript -> Laufzeitbild -> Agent

    /**
     * Die Kette Skript, Laufzeit im Programmordner, Agent und Programm (installationspaket T-2, AK-10 und AK-11): Das
     * Bild liegt in {@code <Probeordner>/laufzeit}. Der erste Lauf hat nur {@code System32} im Suchpfad (kein
     * installiertes Java), der zweite {@code <Test-JDK>\bin;System32} und {@code JAVA_HOME}. Beide Male stammt die
     * {@code javaw.exe} aus dem Bild ({@code ok bild}).
     */
    @Test
    @Timeout(value = 5, unit = TimeUnit.MINUTES)
    void ueberSkript_startetDieLaufzeitImProgrammordner_ohneJava_undVorEinemFremdenJava() throws Exception {
        assumeTrue(Laufzeitbild.moeglich(), "jlink oder jmods fehlen in diesem JDK");
        Probenumgebung.Schnappschuss vorher = Probenumgebung.echterBereich();
        long pid = -1;
        try (Probenumgebung umgebung = umgebung("startkette-skript")) {
            assumeTrue(umgebung.leerzeichenfrei(), "Pfad der Probe enthaelt Leerzeichen (jlink --add-options)");
            Path agent = AgentJar.bauen(umgebung.wurzel().resolve("agent.jar"));
            Path ergebnis = umgebung.ausgaben().resolve("skript.ergebnis.txt");
            Path bild = umgebung.probeordner().resolve(PaketBauSchritt.NAME_LAUFZEIT);
            String heimText = mitSchraegstrich(umgebung.heim());
            Path auftrag = auftragSchreiben(umgebung, "skript", heimText, ergebnis, mitSchraegstrich(bild));

            long jlinkStart = System.nanoTime();
            Laufzeitbild.bauen(bild, Laufzeitbild.MODULE, "-Duser.home=" + heimText + " -Djava.awt.headless=true"
                    + " -javaagent:" + mitSchraegstrich(agent) + "=" + mitSchraegstrich(auftrag));
            long jlinkMs = (System.nanoTime() - jlinkStart) / 1_000_000;
            System.out.println("MESSUNG jlink-dauer-ms=" + jlinkMs);
            assertTrue(jlinkMs < FRIST_BILD.toMillis(), "jlink braucht weniger als 60 s");
            assertTrue(Files.isRegularFile(bild.resolve("bin").resolve("javaw.exe")), "javaw.exe im Bild");
            assertTrue(Files.isRegularFile(bild.resolve("bin").resolve("java.exe")), "java.exe im Bild");

            // Sicherung vor dem Skript (so ruft das Skript die Versionspruefung auf): Das Bild traegt die Optionen,
            // startet ohne Bildschirm mit dem Wegwerf-Heim, und der Agent prueft dabei nur das Heim (ohne Programm
            // gibt es keine Produktklassen) und schreibt nichts.
            // Umgestellt durch einsatzreife T-2: Kommentar "der Agent tut bei java -version nichts" berichtigt.
            Lauf version = starte(umgebung, "bildversion", List.of(bild.resolve("bin").resolve("java.exe").toString(),
                    "-XshowSettings:properties", "-version"), Map.of(), FRIST_PROZESS);
            // Zeichensatz der Konsole: nur die ASCII-Zeilen der Einstellungen werden gesucht
            String einstellungen = Files.readString(version.fehler(), StandardCharsets.ISO_8859_1);
            List<String> gate = schritte(ergebnis);
            assertEquals(0, version.code(), "java -version im Bild; Schritte: " + gate);
            assertTrue(einstellungen.contains("java.awt.headless = true"), "Bild startet ohne Bildschirm");
            assertTrue(einstellungen.contains("user.home = " + heimText), "Bild setzt user.home auf das Heim");
            assertEquals(List.of(), gate, "ohne Programm tut der Agent nichts");
            Files.deleteIfExists(ergebnis);

            // Die Kette: cmd.exe -> SkillShield.cmd (unveraendert, im Ordner mit Umlauten) -> javaw des Bildes.
            Path system32 = Path.of(System.getenv("SystemRoot")).resolve("System32");
            Path kopie = umgebung.probeordner().resolve("SkillShield.cmd");
            Path jdkBin = Path.of(System.getProperty("java.home"), "bin");
            // Fall 1: kein installiertes Java. Fall 2: ein fremdes Java im Suchpfad und JAVA_HOME gesetzt.
            List<Map<String, String>> faelle = List.of(Map.of("PATH", system32.toString()),
                    Map.of("PATH", jdkBin + ";" + system32, "JAVA_HOME", Path.of(System.getProperty("java.home"))
                            .toString()));
            for (int i = 0; i < faelle.size(); i++) {
                Files.deleteIfExists(ergebnis);
                long kettenStart = System.nanoTime();
                Lauf lauf = starte(umgebung, "skript" + i, List.of(system32.resolve("cmd.exe").toString(), "/d", "/s",
                        "/c", "\"\"" + kopie + "\"\""), faelle.get(i), FRIST_PROZESS);
                long ende = naechsteZeile(ergebnis, "ok ende", FRIST_PROZESS);
                long kettenMs = (ende - kettenStart) / 1_000_000;
                List<String> schritte = schritte(ergebnis);
                pid = prozessnummer(schritte);
                System.out.println("MESSUNG skript" + i + "-dauer-bis-ende-ms=" + kettenMs + " cmd-code="
                        + lauf.code());

                String fall = "Fall " + (i + 1) + "; Schritte: " + schritte;
                assertEquals(0, lauf.code(), "Skript gibt nach dem Start sofort 0 zurueck; " + fall);
                assertTrue(ende > 0, "Agent meldet kein Ende innerhalb der Frist; " + fall);
                assertEquals(List.of("ok heim", "ok geladen"), schritte.subList(0, 2), fall);
                assertTrue(schritte.contains("ok bild"), "javaw stammt aus der Laufzeit im Ordner; " + fall);
                assertTrue(schritte.contains("ok launcher-javaw"), "das Skript startet javaw; " + fall);
                assertTrue(schritte.contains("ok kein-tresor"), fall);
                assertFalse(enthaeltFehlerzeile(schritte), fall);
                assertTrue(pid > 0, "Prozessnummer fehlt; " + fall);
                Optional<ProcessHandle> prozess = ProcessHandle.of(pid);
                if (prozess.isPresent()) {
                    prozess.get().onExit().get(30, TimeUnit.SECONDS);
                }
                assertTrue(ProcessHandle.of(pid).isEmpty(), "der Prozess ist beendet; " + fall);
                pid = -1;
            }
            assertFalse(Files.exists(Probenumgebung.tresorordner(umgebung.heim())), "kein Tresorordner im Heim");
            assertTrue(spuren(umgebung.fallenLokal()).isEmpty() && spuren(umgebung.fallenRoaming()).isEmpty(),
                    "Fallenordner bleiben leer");
        } finally {
            if (pid > 0) {
                beendeFallsLaeuft(pid);
            }
        }
        echterBereichGleich(vorher);
    }

    /** Wartet bis zur Frist auf eine bestimmte Zeile der Ergebnisdatei; liefert die Zeit (nanoTime) oder -1. */
    private static long naechsteZeile(Path ergebnis, String zeile, Duration frist) throws Exception {
        long grenze = System.nanoTime() + frist.toNanos();
        while (System.nanoTime() < grenze) {
            if (schritte(ergebnis).contains(zeile)) {
                return System.nanoTime();
            }
            Thread.sleep(100);
        }
        return -1;
    }
}
