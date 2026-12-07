package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die Steuerung der zweiten JVM, soweit sie ohne Bildschirm pruefbar ist (einsatzreife T-5, AK-19, AK-20, AK-21):
 * der Kontrollschritt mit dem Laufzeitbild und mit den Optionen der direkten Starts, der Abbruch in {@code premain} bei
 * falschem Heim fuer jedes Szenario mit Fenster (Code 3, bevor das Produkt etwas liest) und das Verhalten ohne
 * Bildschirm (die Zeile {@code nicht-geprueft}, das Programm endet mit Code 2). Es oeffnet sich nie ein Fenster: Jeder
 * Start laeuft mit {@code -Djava.awt.headless=true} oder endet vor dem Produkt.
 *
 * <p>Laeuft nur im Lauf {@code jar-tests} nach {@code package} (Systemeigenschaften {@code skillshield.jar},
 * {@code skillshield.cmd}, {@code skillshield.testclasses}). Alle Dateien liegen unter {@code target/hauptprobe}.
 */
// Die 60 Sekunden der Klasse verlangt der Waechter BildschirmZeitgrenzeTest (T-2). Jede Testmethode ueberschreibt sie
// mit einem hoeheren Wert (hoechstens 15 Minuten, Plan OF-10); eine neue Methode ohne eigenen Wert erbt 60 s.
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ProbestartIT {

    private static final Duration FRIST = Duration.ofMinutes(2);

    @BeforeAll
    static void voraussetzungen() {
        assumeTrue(System.getProperty("skillshield.jar") != null && System.getProperty("skillshield.cmd") != null
                && System.getProperty("skillshield.testclasses") != null,
                "nur im Lauf jar-tests nach package (Systemeigenschaften fehlen)");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "SkillShield.cmd laeuft nur unter Windows");
    }

    /** Die Umgebung aus dem Paket (oder, ohne Paket, aus den gebauten Dateien); der Probeordner hat die Dateien. */
    static Probenumgebung umgebung(String name) throws IOException {
        String paket = System.getProperty("skillshield.paket");
        Path jar = Path.of(System.getProperty("skillshield.jar"));
        Probenumgebung umgebung = Probenumgebung.anlegen(paket != null ? Path.of(paket) : jar.getParent().resolve(
                "SkillShield"), name);
        for (Path quelle : List.of(jar, Path.of(System.getProperty("skillshield.cmd")))) {
            if (!Files.exists(umgebung.probeordner().resolve(quelle.getFileName().toString()))) {
                umgebung.kopiere(quelle);
            }
        }
        return umgebung;
    }

    // ------------------------------------------------------------------ die Agent-JAR (AK-20)

    /**
     * Die {@code agent.jar} enthaelt nur Klassen, das Manifest und das erfundene Referenz-Ticket als Ressource (Plan
     * 1.3), keine Testbibliothek; alle ihre Klassen laden mit nichts als {@code skillshield.jar} daneben (so laeuft sie
     * in der zweiten JVM). Das Ticket in der Ressource ist gleich der Testfassung.
     */
    @Test
    @Timeout(value = 5, unit = TimeUnit.MINUTES)
    void agentJar_nurKlassen_ladenAlleOhneJUnit_mitDerProduktJarDaneben() throws Exception {
        try (Probenumgebung umgebung = umgebung("agent")) {
            Path agent = AgentJar.bauen(umgebung.wurzel().resolve("agent.jar"));
            try (JarFile datei = new JarFile(agent.toFile())) {
                List<String> namen = datei.stream().map(JarEntry::getName).toList();
                assertTrue(namen.stream().allMatch(n -> n.endsWith(".class") || n.startsWith("META-INF/")
                        || n.equals("referenz-ticket.txt")), "nur Klassen, Manifest und Ticket: " + namen.size());
                assertTrue(namen.contains("referenz-ticket.txt"), "das Ticket liegt als Ressource in der agent.jar");
                try (java.io.InputStream in = datei.getInputStream(datei.getEntry("referenz-ticket.txt"))) {
                    assertTrue(ReferenzTicketStand.ticket().equals(new String(in.readAllBytes(),
                            StandardCharsets.UTF_8)), "Ressource gleich der Testfassung");
                }
                assertEquals("de.skillshield.app.paket.ProbeAgent",
                        datei.getManifest().getMainAttributes().getValue("Premain-Class"));
                assertFalse(namen.stream().anyMatch(n -> n.startsWith("org/junit/")), "keine Testbibliothek");
            }
            URL[] adressen = {agent.toUri().toURL(), Path.of(System.getProperty("skillshield.jar")).toUri().toURL()};
            try (URLClassLoader lader = new URLClassLoader(adressen, ClassLoader.getPlatformClassLoader())) {
                for (String name : List.of("de.skillshield.app.paket.ProbeAgent", "de.skillshield.app.paket.Szenarien",
                        "de.skillshield.app.paket.Bedienung", "de.skillshield.app.paket.Bedienung$ProbeFehler",
                        "de.skillshield.app.paket.Auftrag", "de.skillshield.app.paket.Szenario",
                        "de.skillshield.app.paket.Protokoll", "de.skillshield.app.paket.Klartextsuche",
                        "de.skillshield.app.paket.ReferenzTicketStand", "de.skillshield.app.paket.Probenumgebung",
                        // Umgestellt durch einsatzreife T-6: die Klassen der Fehlerfaelle und Ersatzpruefungen
                        "de.skillshield.app.paket.Fehlerdaten", "de.skillshield.app.paket.Statuszeilenpruefung",
                        "de.skillshield.app.paket.Ersatzmessung",
                        "de.skillshield.app.HeimSicherung", "de.skillshield.app.TresorProbe",
                        "de.skillshield.vault.TresorTestdaten")) {
                    assertNotNull(Class.forName(name, true, lader), name);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Prozesse des Bildes beenden (S1, S7)

    /** Ein harmloser Prozess, der nur wartet (eigene Hauptklasse, laeuft in der JVM des Laufzeitbildes). */
    public static final class Schlaefer {
        public static void main(String[] args) throws InterruptedException {
            Thread.sleep(120_000);
        }
    }

    /**
     * Beenden ueber den Programmpfad: Ein Prozess der {@code javaw.exe} eines Bildes wird beendet, ein gleichzeitig
     * laufender Prozess einer anderen {@code javaw.exe} (die des JDK) bleibt unberuehrt.
     */
    @Test
    @Timeout(value = 5, unit = TimeUnit.MINUTES)
    void beendeProgramme_beendetNurDieJavawDesBildes_nichtDieDesJdk() throws Exception {
        assumeTrue(Laufzeitbild.moeglich(), "jlink oder jmods fehlen in diesem JDK");
        try (Probenumgebung umgebung = umgebung("beenden")) {
            assumeTrue(umgebung.leerzeichenfrei(), "Pfad der Probe enthaelt Leerzeichen (jlink --add-options)");
            Path bild = Laufzeitbild.bauen(umgebung.wurzel().resolve("minibild"), List.of("java.base"), "-Dprobe=1");
            Path javawBild = bild.resolve("bin").resolve("javaw.exe");
            Path javawJdk = Path.of(System.getProperty("java.home"), "bin", "javaw.exe");
            String klassen = System.getProperty("skillshield.testclasses");
            Process imBild = new ProcessBuilder(javawBild.toString(), "-cp", klassen,
                    Schlaefer.class.getName()).start();
            Process imJdk = new ProcessBuilder(javawJdk.toString(), "-cp", klassen,
                    Schlaefer.class.getName()).start();
            try {
                Thread.sleep(1500);
                assertTrue(imBild.isAlive() && imJdk.isAlive(), "beide Prozesse laufen");
                assertTrue(Probestart.istProgramm(imBild.toHandle(), javawBild));
                assertFalse(Probestart.istProgramm(imJdk.toHandle(), javawBild));

                assertEquals(1, Probestart.beendeProgramme(javawBild), "genau ein Prozess des Bildes");

                assertTrue(imBild.waitFor(30, TimeUnit.SECONDS), "der Prozess des Bildes ist beendet");
                assertTrue(imJdk.isAlive(), "der Prozess des JDK laeuft weiter");
            } finally {
                imJdk.destroyForcibly();
                imBild.destroyForcibly();
                // Erst wenn beide wirklich beendet sind, gibt Windows die Dateien des Bildes zum Loeschen frei.
                imJdk.waitFor(30, TimeUnit.SECONDS);
                imBild.waitFor(30, TimeUnit.SECONDS);
                Thread.sleep(2000);
            }
        }
    }

    // ------------------------------------------------------------------ Kontrollschritt (AK-19)

    /**
     * Gegenprobe zu S1: Ein Bild ohne eingebautes {@code -Duser.home} (ohne eigenes {@code -Duser.home} beim Aufruf)
     * laeuft mit dem echten Heim; der Agent bricht mit Code 3 ab, der Kontrollschritt scheitert, und im Probeheim
     * liegt nichts.
     */
    @Test
    @Timeout(value = 10, unit = TimeUnit.MINUTES)
    void kontrollschritt_bildOhneEingebautesHeim_scheitertMitCode3() throws Exception {
        assumeTrue(Laufzeitbild.moeglich(), "jlink oder jmods fehlen in diesem JDK");
        Probenumgebung.Schnappschuss vorher = Probenumgebung.echterBereich();
        try (Probenumgebung umgebung = umgebung("kontrolle-ohne-heim")) {
            assumeTrue(umgebung.leerzeichenfrei(), "Pfad der Probe enthaelt Leerzeichen (jlink --add-options)");
            Path bild = Probestart.bildBauen(umgebung, "bild-ohne-heim", false);

            IllegalStateException fehler = assertThrows(IllegalStateException.class,
                    () -> Probestart.kontrollschrittMitBild(umgebung, bild));

            assertEquals("Kontrollschritt: Rueckgabewert 3", fehler.getMessage());
            assertFalse(Files.exists(umgebung.tresordatei()), "im Probeheim liegt nichts");
        }
        assertEquals(vorher, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.MINUTES)
    void kontrollschritt_mitLaufzeitbild_undMitDenOptionenDerDirektenStarts_tresorImProbeheim_echterBereichGleich()
            throws Exception {
        assumeTrue(Laufzeitbild.moeglich(), "jlink oder jmods fehlen in diesem JDK");
        Probenumgebung.Schnappschuss vorher = Probenumgebung.echterBereich();
        try (Probenumgebung umgebung = umgebung("kontrolle")) {
            assumeTrue(umgebung.leerzeichenfrei(), "Pfad der Probe enthaelt Leerzeichen (jlink --add-options)");
            Path bild = Probestart.bildBauen(umgebung);

            Probestart.kontrollschrittMitBild(umgebung, bild);
            assertFalse(Files.exists(umgebung.tresordatei()), "nach dem Kontrollschritt ist der Tresor geleert");
            Probestart.kontrollschrittDirekt(umgebung);
            assertFalse(Files.exists(umgebung.tresordatei()), "nach dem Kontrollschritt ist der Tresor geleert");

            // Der Agent im Bild hat das Heim geprueft und nichts weiter getan (Szenario KONTROLLE).
            List<String> zeilen = Protokoll.lesen(umgebung.ausgaben().resolve("kontrolle-bild.ergebnis.txt"));
            assertEquals(List.of("ok heim", "ok geladen"), zeilen.subList(0, 2), "Zeilen: " + zeilen);
            assertTrue(zeilen.contains("ok bild"), "die JVM stammt aus dem Bild; Zeilen: " + zeilen);
            assertFalse(Protokoll.hatMangel(zeilen), "Zeilen: " + zeilen);
        }
        assertEquals(vorher, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
    }

    /**
     * Gegenprobe: Landet der Tresor nicht im Wegwerf-Heim der Umgebung (hier schreibt das Programm in ein anderes
     * Heim unterhalb von {@code target/hauptprobe}), scheitert der Kontrollschritt, statt zu bestehen.
     */
    @Test
    @Timeout(value = 10, unit = TimeUnit.MINUTES)
    void kontrollschritt_landetDerTresorNichtImProbeheim_scheitertNichtUebersprungen() throws Exception {
        try (Probenumgebung umgebung = umgebung("kontrolle-falsch")) {
            Path anderes = Files.createDirectories(umgebung.wurzel().resolve("anderes-heim"));
            Files.createDirectories(Probenumgebung.tresorordner(anderes).getParent());
            List<String> optionen = List.of("-Duser.home=" + anderes);
            Path java = Path.of(System.getProperty("java.home"), "bin", "java.exe");

            IllegalStateException fehler = assertThrows(IllegalStateException.class,
                    () -> umgebung.kontrollschritt(java, optionen));

            assertEquals("Kontrollschritt: Tresordatei liegt nicht im Wegwerf-Heim", fehler.getMessage());
            assertFalse(Files.exists(umgebung.tresordatei()), "im Probeheim liegt nichts");
        }
    }

    // ------------------------------------------------------------------ Abbruch bei falschem Heim (AK-19)

    @Test
    @Timeout(value = 10, unit = TimeUnit.MINUTES)
    void falschesHeim_jedesSzenarioMitFenster_endetMitCode3_bevorDasProduktLaeuft() throws Exception {
        Probenumgebung.Schnappschuss vorher = Probenumgebung.echterBereich();
        try (Probenumgebung umgebung = umgebung("abbruch")) {
            Path anderes = Files.createDirectories(umgebung.wurzel().resolve("anderes-heim"));
            for (Szenario s : Szenario.values()) {
                if (!s.mitFenster()) {
                    continue;
                }
                // Das spaetere -Duser.home gewinnt: Die JVM laeuft mit einem anderen Heim als der Auftrag erwartet.
                // headless=true: In diesem Test (normaler Build) darf nie ein Fenster aufgehen koennen.
                Probestart.Ergebnis e = Probestart.direkt(umgebung, s,
                        List.of("-Djava.awt.headless=true", "-Duser.home=" + anderes), FRIST);
                assertEquals(3, e.code(), s + ": Abbruch der Sicherung; Schritte: " + e.schritte());
                assertEquals(List.of("abbruch heim"), e.schritte(), s.toString());
                assertTrue(Files.readString(e.standardausgabe(), StandardCharsets.UTF_8).isEmpty(),
                        s + ": keine Ausgabe");
                assertFalse(Files.readString(e.fehlerausgabe(), StandardCharsets.UTF_8).contains("grafische"),
                        s + ": das Produkt darf nicht gelaufen sein");
            }
            assertFalse(Files.exists(umgebung.tresordatei()), "nichts angelegt");
        }
        assertEquals(vorher, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
    }

    // ------------------------------------------------------------------ ohne Bildschirm (AK-21)

    @Test
    @Timeout(value = 10, unit = TimeUnit.MINUTES)
    void ohneBildschirm_jedesSzenarioMitFenster_meldetNichtGeprueft_nieBestanden_unddasProduktEndetMitCode2()
            throws Exception {
        try (Probenumgebung umgebung = umgebung("ohne-bildschirm")) {
            for (Szenario s : Szenario.values()) {
                if (!s.mitFenster()) {
                    continue;
                }
                Probestart.Ergebnis e = Probestart.direkt(umgebung, s, List.of("-Djava.awt.headless=true"), FRIST);
                assertEquals(2, e.code(), s + ": Rueckgabewert ohne Bildschirm; Schritte: " + e.schritte());
                assertTrue(e.schritte().contains("nicht-geprueft szenario: kein Bildschirm"), s + ": " + e.schritte());
                assertFalse(e.schritte().contains("ok ende"), s + ": ohne Bildschirm nie bestanden");
                assertTrue(e.schritte().stream().noneMatch(z -> z.startsWith("fehler")),
                        s + ": Agent startet ohne Fehler (Ticket aus der Ressource im Probeordner): " + e.schritte());
                assertTrue(e.schritte().stream().noneMatch(z -> z.startsWith("ok ") && !z.equals("ok heim")
                        && !z.equals("ok geladen") && !z.startsWith("ok prozess") && !z.startsWith("ok launcher")),
                        s + ": kein Schritt des Szenarios darf laufen: " + e.schritte());
                assertTrue(Files.readString(e.fehlerausgabe(), StandardCharsets.UTF_8).contains("grafische"),
                        s + ": das Programm meldet 'kein Bildschirm'");
            }
            assertFalse(Files.exists(umgebung.tresordatei()));
        }
    }
}
