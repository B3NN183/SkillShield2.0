package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die Java-Laufzeit aus dem Paket, erste Stufe ohne Bild (installationspaket T-2, AK-10, AK-13, AK-25, AK-26): Der
 * Probeordner {@code Test Ordner (aeoeue)} enthaelt eine Kopie der obersten Dateien des Pakets und von
 * {@code laufzeit}. Gestartet wird {@code laufzeit\bin\java.exe -Djava.awt.headless=true -jar skillshield.jar} mit
 * dem Suchpfad nur {@code System32}, Heim, Temp, {@code LOCALAPPDATA} und {@code APPDATA} auf Wegwerf- und
 * Fallenordnern. Erwartet sind Rueckgabewert 2 und genau die eine Zeile "SkillShield benoetigt eine grafische
 * Oberflaeche." auf der Fehlerausgabe, nichts auf der Standardausgabe, keine Aenderung am Probeordner und leere
 * Fallenordner.
 *
 * <p>Laeuft nur im Lauf {@code jar-tests} nach dem Paketbau ({@code skillshield.paket} und
 * {@code skillshield.testclasses} gesetzt); sonst "uebersprungen". Kein Fenster, kein Zugriff auf den Benutzerordner
 * (das Heim ist das Wegwerf-Heim). Die zweite Stufe mit Texterkennung kommt mit T-3.
 */
class PaketLaufzeitIT {

    private static final Duration FRIST = Duration.ofSeconds(60);
    private static final Path SKRIPT_QUELLE = Path.of("src", "main", "start", "SkillShield.cmd");

    /** Der feste Text ohne Bildschirm (wie {@code SkillShieldApp.KEIN_BILDSCHIRM}, dort nicht sichtbar). */
    private static final String KEIN_BILDSCHIRM = "SkillShield benötigt eine grafische Oberfläche.";

    private static Path paket() {
        String ordner = System.getProperty("skillshield.paket");
        assumeTrue(ordner != null && System.getProperty("skillshield.testclasses") != null,
                "nur im Lauf jar-tests nach dem Paketbau (skillshield.paket oder skillshield.testclasses fehlt)");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "die Laufzeit im Paket ist fuer Windows");
        Path paket = Path.of(ordner);
        assertTrue(Files.isDirectory(paket.resolve("laufzeit")), "die Laufzeit im Paket fehlt (paket-bauen)");
        return paket;
    }

    /** Relativer Pfad, Art, Groesse und Aenderungszeit aller Eintraege (nur Metadaten, sortiert, ohne Verweise). */
    private static List<String> schnappschuss(Path ordner) throws IOException {
        List<String> eintraege = new ArrayList<>();
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                eintraege.add(ordner.relativize(p) + "|" + (a.isDirectory() ? "Ordner" : "Datei") + "|" + a.size() + "|"
                        + a.lastModifiedTime().toMillis());
            }
        }
        return eintraege.stream().sorted().toList();
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.MINUTES)
    void ohneBildschirm_mitDerLaufzeitAusDemPaket_code2_nurDerFesteSatz_nichtsGeschrieben() throws Exception {
        Path paket = paket();
        Probenumgebung.Schnappschuss vorherEcht = Probenumgebung.echterBereich();
        try (Probenumgebung umgebung = Probenumgebung.anlegen(paket, "paket-laufzeit")) {
            umgebung.kopiereOrdner(paket.resolve("laufzeit"));
            Path ordner = umgebung.probeordner();
            assertTrue(ordner.getFileName().toString().contains("(") && ordner.toString().contains(" "),
                    "der Probeordner hat Leerzeichen und Klammern");
            Path java = ordner.resolve("laufzeit").resolve("bin").resolve("java.exe");
            assertTrue(Files.isRegularFile(java), "java.exe der Laufzeit im Probeordner");
            List<String> vorher = schnappschuss(ordner);

            // Die vier Optionen des Startskripts gehoeren dazu (ohne -XX:-UsePerfData legt die JVM Dateien in Temp an).
            List<String> befehl = new ArrayList<>(List.of(java.toString()));
            befehl.addAll(StartketteIT.optionenAusStartskript(SKRIPT_QUELLE));
            befehl.addAll(List.of("-Djava.awt.headless=true", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
                    "-Duser.home=" + umgebung.heim(), "-Djava.io.tmpdir=" + umgebung.temp(), "-jar",
                    ordner.resolve("skillshield.jar").toString()));

            StartketteIT.Lauf lauf = StartketteIT.starte(umgebung, "laufzeit-ohne-bildschirm", befehl,
                    Map.of("PATH", Path.of(System.getenv("SystemRoot"), "System32").toString()), FRIST,
                    umgebung.ausgaben());

            assertEquals(2, lauf.code(), "Rueckgabewert ohne Bildschirm");
            assertEquals("", Files.readString(lauf.aus(), StandardCharsets.UTF_8), "nichts auf der Standardausgabe");
            assertEquals(KEIN_BILDSCHIRM + System.lineSeparator(), Files.readString(lauf.fehler(),
                    StandardCharsets.UTF_8), "genau die eine Zeile auf der Fehlerausgabe");
            assertEquals(vorher, schnappschuss(ordner), "der Probeordner blieb unveraendert");
            assertEquals(1, schnappschuss(umgebung.fallenLokal()).size(), "Fallenordner LOCALAPPDATA leer");
            assertEquals(1, schnappschuss(umgebung.fallenRoaming()).size(), "Fallenordner APPDATA leer");
            assertFalse(Files.exists(Probenumgebung.tresorordner(umgebung.heim())), "kein Tresorordner im Heim");
            try (Stream<Path> temp = Files.list(umgebung.temp())) {
                assertEquals(List.of(), temp.toList(), "Temp bleibt leer");
            }
        }
        assertEquals(vorherEcht, Probenumgebung.echterBereich(), "der echte Bereich blieb unveraendert");
    }
}
