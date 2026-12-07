package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Die Wegwerf-Umgebung der Proben (einsatzreife T-1): Kopieren aus dem Paket, Loeschen, Schnappschuss. */
class ProbenumgebungTest {

    @TempDir
    Path wurzel;

    private Path paketMit(String... namen) throws IOException {
        Path paket = Files.createDirectories(wurzel.resolve("SkillShield"));
        for (String name : namen) {
            Files.writeString(paket.resolve(name), "inhalt " + name, StandardCharsets.UTF_8);
        }
        return paket;
    }

    @Test
    void paketOrdnerExistiertSchon_dieDateienLiegenImProbeordner_undKopiereErsetztEinGleichnamigesZiel()
            throws IOException {
        Path paket = paketMit("skillshield.jar", "SkillShield.cmd");
        try (Probenumgebung umgebung = Probenumgebung.anlegen(paket, "kopie")) {
            assertTrue(umgebung.wurzel().startsWith(wurzel.resolve("hauptprobe")), "liegt unter hauptprobe");
            assertEquals(List.of("SkillShield.cmd", "skillshield.jar"), namen(umgebung.probeordner()));
            Path neu = Files.writeString(wurzel.resolve("skillshield.jar"), "neuer inhalt");

            Path ziel = umgebung.kopiere(neu);

            assertArrayEquals("neuer inhalt".getBytes(StandardCharsets.UTF_8), Files.readAllBytes(ziel));
            assertEquals(2, namen(umgebung.probeordner()).size(), "keine zweite Datei");
        }
    }

    private static List<String> namen(Path ordner) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void anlegen_ohnePaketOrdner_kopiertNichts_undErsetztEineVorhandeneUmgebung() throws IOException {
        Path paket = wurzel.resolve("SkillShield");
        try (Probenumgebung erste = Probenumgebung.anlegen(paket, "neu")) {
            Path alt = Files.writeString(erste.heim().resolve("rest.txt"), "x");
            assertEquals(List.of(), namen(erste.probeordner()));
            assertTrue(Files.exists(alt));
            try (Probenumgebung zweite = Probenumgebung.anlegen(paket, "neu")) {
                assertFalse(Files.exists(alt), "die vorhandene Umgebung wurde ersetzt");
                assertEquals(erste.wurzel(), zweite.wurzel());
            }
        }
    }

    @Test
    void ungueltigerName_wirdAbgelehnt() {
        Path paket = wurzel.resolve("SkillShield");
        for (String name : new String[] {null, "", "..", "a/b", "a\\b", "x y"}) {
            assertThrows(IllegalArgumentException.class, () -> Probenumgebung.anlegen(paket, name));
        }
    }

    @Test
    void close_folgtKeinerJunction_dasZielBleibt() throws Exception {
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "Junctions gibt es nur unter Windows");
        Path ziel = Files.createDirectories(wurzel.resolve("fremdes-ziel"));
        Path datei = Files.writeString(ziel.resolve("bleibt.txt"), "x");
        Probenumgebung umgebung = Probenumgebung.anlegen(wurzel.resolve("SkillShield"), "junction");
        Path link = umgebung.temp().resolve("verweis");
        // Umgestellt durch einsatzreife T-2: cmd.exe ueber den Suchpfad -> voller Pfad aus SystemRoot und /d (ohne
        // AutoRun-Befehle der Registry), wie in StartketteIT (Nachtrag der Hauptsitzung zu T-2, Punkt 1).
        String cmd = Path.of(System.getenv("SystemRoot"), "System32", "cmd.exe").toString();
        Process p = new ProcessBuilder(cmd, "/d", "/c", "mklink", "/J", link.toString(), ziel.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        assumeTrue(p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0, "Junction nicht anlegbar");

        umgebung.close();

        assertTrue(Files.exists(datei), "der Inhalt des Ziels der Junction bleibt");
        assertFalse(Files.exists(umgebung.wurzel()), "die Umgebung ist weg");
    }

    @Test
    void schnappschuss_toStringNenntNurZahlen() {
        Probenumgebung.Schnappschuss s = new Probenumgebung.Schnappschuss(true,
                List.of("geheimer-name.bin|Datei|123|456"));

        assertFalse(s.toString().contains("geheimer-name"), "kein Eintrag im Text");
        assertTrue(s.toString().contains("eintraege=1"));
    }
}
