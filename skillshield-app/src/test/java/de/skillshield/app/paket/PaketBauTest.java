package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Selbsttests des Paketbaus (einsatzreife T-4): {@link PaketBauSchritt#bauen} an einer Attrappe unter
 * {@code @TempDir}. Belegt, dass nur {@code target/SkillShield} geloescht und geschrieben wird, dass das Loeschen
 * keinem Verweis folgt, dass ein falsches Ziel oder eine fehlende Quelle vor dem Loeschen abbricht und dass
 * {@code Stand.txt} die Pruefsumme der kopierten JAR nennt. Alle Daten sind erfunden; nichts liegt ausserhalb von
 * {@code @TempDir}.
 */
class PaketBauTest {

    private static final byte[] LIZENZ = "Apache License (Attrappe)\n".getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path wurzel;

    private Path jar() throws IOException {
        Path jar = wurzel.resolve("target").resolve("skillshield.jar");
        Files.createDirectories(jar.getParent());
        try (OutputStream aus = Files.newOutputStream(jar); JarOutputStream jaraus = new JarOutputStream(aus)) {
            jaraus.putNextEntry(new JarEntry("META-INF/LICENSE"));
            jaraus.write(LIZENZ);
            jaraus.closeEntry();
        }
        return jar;
    }

    private Path skript() throws IOException {
        Path skript = wurzel.resolve("target").resolve("SkillShield.cmd");
        Files.createDirectories(skript.getParent());
        return Files.write(skript, "@echo off\r\n".getBytes(StandardCharsets.ISO_8859_1));
    }

    private Path quellen() throws IOException {
        Path ordner = Files.createDirectories(wurzel.resolve("docs").resolve("betrieb"));
        for (PaketBauSchritt.Kopie kopie : PaketBauSchritt.ANLEITUNGEN) {
            Files.writeString(ordner.resolve(kopie.quelle()), "Inhalt von " + kopie.quelle() + "\r\n" + (char) 0xE4
                    + "\n", StandardCharsets.UTF_8);
        }
        return ordner;
    }

    private Path ziel() {
        return wurzel.resolve("target").resolve("SkillShield");
    }

    /** Die Attrappe statt jlink: legt ein kleines Bild mit bin/javaw.exe, release und legal an. */
    private static final PaketBauSchritt.Laufzeitbauer ATTRAPPE = ziel -> {
        Files.createDirectories(ziel.resolve("bin"));
        Files.writeString(ziel.resolve("bin").resolve("java.exe"), "attrappe");
        Files.writeString(ziel.resolve("bin").resolve("javaw.exe"), "attrappe");
        Files.createDirectories(ziel.resolve("legal"));
        Files.writeString(ziel.resolve("legal").resolve("LICENSE"), "attrappe");
        Files.writeString(ziel.resolve("release"), "IMPLEMENTOR=\"x\"\nJAVA_VERSION=\"21.0.99\"\n",
                StandardCharsets.ISO_8859_1);
    };

    /** Baut mit dem Ziel als erwartetem Ordner (die Namenspruefung bleibt echt; die Lage prueft ein eigener Test). */
    private static void bauenMit(Path jar, Path skript, Path ziel, Path quellen, String version, LocalDate datum)
            throws IOException {
        PaketBauSchritt.bauen(jar, skript, ziel, ziel, quellen, version, datum, ATTRAPPE);
    }

    @Test
    void fremdesTargetSkillShieldAusserhalbDesModuls_wirdAbgelehnt_nichtsWirdGeloescht() throws IOException {
        Path erwartet = Files.createDirectories(wurzel.resolve("modul").resolve("target")).resolve("SkillShield");
        Path fremd = Files.createDirectories(wurzel.resolve("fremd").resolve("target").resolve("SkillShield"));
        Path inhalt = Files.writeString(fremd.resolve("wichtig.txt"), "x");

        assertThrows(IllegalArgumentException.class, () -> PaketBauSchritt.bauen(jar(), skript(), fremd, erwartet,
                quellen(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE));
        assertTrue(Files.exists(inhalt), "im fremden Ordner wurde nichts geloescht");
        assertFalse(Files.exists(erwartet), "auch der erwartete Ordner wurde nicht angelegt");
        // der erwartete Pfad selbst wird gebaut
        PaketBauSchritt.bauen(jar(), skript(), erwartet, erwartet, quellen(), "1", LocalDate.of(2026, 1, 1),
                ATTRAPPE);
        assertEquals(11, namen(erwartet).size()); // zehn Dateien und der Ordner laufzeit (installationspaket T-2)
        assertTrue(Files.exists(inhalt), "der fremde Ordner blieb unberuehrt");
    }

    @Test
    void targetIstEineJunction_wirdAbgelehnt_dasZielDerJunctionBleibt() throws Exception {
        Path echt = Files.createDirectories(wurzel.resolve("echt").resolve("SkillShield"));
        Path inhalt = Files.writeString(echt.resolve("wichtig.txt"), "x");
        Path modul = Files.createDirectories(wurzel.resolve("modul"));
        junction(modul.resolve("target"), echt.getParent());
        Path ziel = modul.resolve("target").resolve("SkillShield");

        assertThrows(IllegalArgumentException.class, () -> PaketBauSchritt.bauen(jar(), skript(), ziel, ziel,
                quellen(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE));
        assertTrue(Files.exists(inhalt), "hinter der Junction wurde nichts geloescht");
    }

    private static List<String> namen(Path ordner) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void bauen_erzeugtGenauDieZehnDateienUndDenLaufzeitOrdner_byteGleich_undStandNenntPruefsummeUndJavaVersion()
            throws IOException {
        Path jar = jar();
        bauenMit(jar, skript(), ziel(), quellen(), "1.2.3", LocalDate.of(2026, 12, 7));

        // Umgestellt durch einsatzreife T-7: acht -> neun Dateien (neu: Erste-Schritte.txt)
        // Erweitert durch datei-import-stufe1 T-8: neun -> zehn Dateien (neu: Anleitung-Dateien.txt)
        // Erweitert durch installationspaket T-2: dazu der Ordner laufzeit
        assertEquals(List.of("Anleitung-Dateien.txt", "Anleitung-Eigene-Begriffe.txt",
                "Anleitung-Profil-fuer-Administratoren.txt", "Anleitung-Tresor.txt", "Beispiel-Profil.txt",
                "Erste-Schritte.txt", "Lizenz-FlatLaf.txt", "SkillShield.cmd", "Stand.txt", "laufzeit",
                "skillshield.jar"), namen(ziel()));
        assertTrue(Files.isRegularFile(ziel().resolve("laufzeit").resolve("bin").resolve("javaw.exe")));
        assertArrayEquals(Files.readAllBytes(jar), Files.readAllBytes(ziel().resolve("skillshield.jar")));
        assertArrayEquals(Files.readAllBytes(wurzel.resolve("target").resolve("SkillShield.cmd")),
                Files.readAllBytes(ziel().resolve("SkillShield.cmd")));
        assertArrayEquals(LIZENZ, Files.readAllBytes(ziel().resolve("Lizenz-FlatLaf.txt")));
        for (PaketBauSchritt.Kopie kopie : PaketBauSchritt.ANLEITUNGEN) {
            assertArrayEquals(Files.readAllBytes(quellen().resolve(kopie.quelle())),
                    Files.readAllBytes(ziel().resolve(kopie.ziel())), kopie.ziel());
        }
        String stand = Files.readString(ziel().resolve("Stand.txt"), StandardCharsets.UTF_8);
        assertEquals("SkillShield\nVersion: 1.2.3\nStand: 2026-12-07\nSHA-256 skillshield.jar: "
                + PaketBauSchritt.sha256(ziel().resolve("skillshield.jar")) + "\nJava-Laufzeit: 21.0.99\n", stand);
        assertFalse(stand.contains("\r"), "nur LF");
    }

    @Test
    void bauen_ersetztEinenVorhandenenOrdner_ohneReste() throws IOException {
        Files.createDirectories(ziel().resolve("unterordner"));
        Files.writeString(ziel().resolve("alt.txt"), "alt");
        Files.writeString(ziel().resolve("unterordner").resolve("auch-alt.txt"), "alt");

        bauenMit(jar(), skript(), ziel(), quellen(), "1", LocalDate.of(2026, 1, 1));

        assertEquals(11, namen(ziel()).size()); // zehn Dateien und der Ordner laufzeit (installationspaket T-2)
        assertFalse(Files.exists(ziel().resolve("alt.txt")));
        assertFalse(Files.exists(ziel().resolve("unterordner")));
    }

    @Test
    void bauen_folgtKeinerJunction_imOrdner_dasZielBleibt() throws Exception {
        Path fremd = Files.createDirectories(wurzel.resolve("fremdes-ziel"));
        Path datei = Files.writeString(fremd.resolve("bleibt.txt"), "x");
        Files.createDirectories(ziel());
        junction(ziel().resolve("verweis"), fremd);

        bauenMit(jar(), skript(), ziel(), quellen(), "1", LocalDate.of(2026, 1, 1));

        assertTrue(Files.exists(datei), "der Inhalt des Ziels der Junction bleibt");
        assertFalse(Files.exists(ziel().resolve("verweis")), "der Verweis selbst ist weg");
        assertEquals(11, namen(ziel()).size()); // zehn Dateien und der Ordner laufzeit (installationspaket T-2)
    }

    @Test
    void bauen_istDerZielordnerSelbstEineJunction_bleibtDasZielUnberuehrt() throws Exception {
        Path fremd = Files.createDirectories(wurzel.resolve("fremdes-ziel"));
        Path datei = Files.writeString(fremd.resolve("bleibt.txt"), "x");
        Files.createDirectories(wurzel.resolve("target"));
        junction(ziel(), fremd);

        bauenMit(jar(), skript(), ziel(), quellen(), "1", LocalDate.of(2026, 1, 1));

        assertTrue(Files.exists(datei), "die Datei im Ziel der Junction bleibt");
        assertEquals(List.of("bleibt.txt"), namen(fremd), "in das Ziel der Junction wurde nichts geschrieben");
        assertEquals(11, namen(ziel()).size()); // zehn Dateien und der Ordner laufzeit (installationspaket T-2)
    }

    private static void junction(Path link, Path ziel) throws Exception {
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "Junctions gibt es nur unter Windows");
        String cmd = Path.of(System.getenv("SystemRoot"), "System32", "cmd.exe").toString();
        Process p = new ProcessBuilder(cmd, "/d", "/c", "mklink", "/J", link.toString(), ziel.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        assumeTrue(p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0, "Junction nicht anlegbar");
    }

    @Test
    void zielAusserhalbVonTargetSkillShield_wirdVorDemLoeschenAbgelehnt() throws IOException {
        Path anderer = Files.createDirectories(wurzel.resolve("target").resolve("Anderer"));
        Path ohneTarget = Files.createDirectories(wurzel.resolve("daten").resolve("SkillShield"));
        Path tiefer = Files.createDirectories(wurzel.resolve("target").resolve("x").resolve("SkillShield"));
        Path inhalt = Files.writeString(anderer.resolve("wichtig.txt"), "x");
        Files.writeString(ohneTarget.resolve("wichtig.txt"), "x");
        Files.writeString(tiefer.resolve("wichtig.txt"), "x");

        for (Path ziel : new Path[] {anderer, ohneTarget, tiefer, wurzel.resolve("target"), wurzel.getRoot(),
                ziel().resolve("..").resolve("Anderer")}) {
            assertThrows(IllegalArgumentException.class,
                    () -> bauenMit(jar(), skript(), ziel, quellen(), "1", LocalDate.of(2026, 1, 1)),
                    ziel.toString().length() + " Zeichen");
        }
        assertTrue(Files.exists(inhalt));
        assertTrue(Files.exists(ohneTarget.resolve("wichtig.txt")));
        assertTrue(Files.exists(tiefer.resolve("wichtig.txt")));
    }

    @Test
    void jarOhneLizenz_oderFehlendeQuelle_brichtVorDemLoeschenAb_derBisherigeOrdnerBleibt() throws IOException {
        Path altesPaket = Files.createDirectories(ziel());
        Path alt = Files.writeString(altesPaket.resolve("alt.txt"), "alt");
        Path ohneLizenz = wurzel.resolve("target").resolve("ohne.jar");
        try (OutputStream aus = Files.newOutputStream(ohneLizenz); JarOutputStream jar = new JarOutputStream(aus)) {
            jar.putNextEntry(new JarEntry("a.txt"));
            jar.closeEntry();
        }
        assertThrows(IllegalStateException.class,
                () -> bauenMit(ohneLizenz, skript(), ziel(), quellen(), "1", LocalDate.of(2026, 1, 1)));
        Path quellenOrdner = quellen();
        Files.delete(quellenOrdner.resolve("tresor-anleitung.md"));
        assertThrows(IllegalStateException.class,
                () -> bauenMit(jar(), skript(), ziel(), quellenOrdner, "1", LocalDate.of(2026, 1, 1)));
        assertTrue(Files.exists(alt), "der bisherige Ordner blieb unveraendert");
    }

    @Test
    void laufzeitbauer_bekommtDenNochNichtVorhandenenOrdnerLaufzeit_undWirdVorFehlernNichtAufgerufen()
            throws IOException {
        List<Path> ziele = new java.util.ArrayList<>();
        PaketBauSchritt.Laufzeitbauer merkend = ziel -> {
            assertFalse(Files.exists(ziel), "jlink braucht ein Ziel, das es noch nicht gibt");
            ziele.add(ziel);
            ATTRAPPE.bauen(ziel);
        };
        Files.createDirectories(ziel());
        Files.writeString(ziel().resolve("alt.txt"), "alt");
        PaketBauSchritt.bauen(jar(), skript(), ziel(), ziel(), quellen(), "1", LocalDate.of(2026, 1, 1), merkend);
        assertEquals(List.of(ziel().resolve("laufzeit")), ziele);

        Path quellenOrdner = quellen();
        Files.delete(quellenOrdner.resolve("tresor-anleitung.md"));
        assertThrows(IllegalStateException.class, () -> PaketBauSchritt.bauen(jar(), skript(), ziel(), ziel(),
                quellenOrdner, "1", LocalDate.of(2026, 1, 1), merkend));
        assertThrows(IllegalArgumentException.class, () -> PaketBauSchritt.bauen(jar(), skript(), ziel(), ziel(),
                quellen(), " ", LocalDate.of(2026, 1, 1), merkend));
        assertEquals(1, ziele.size(), "bei einem Fehler vor dem Loeschen wurde keine Laufzeit gebaut");
        assertTrue(Files.isRegularFile(ziel().resolve("laufzeit").resolve("bin").resolve("javaw.exe")),
                "der bisherige Ordner blieb unveraendert");
    }

    @Test
    void laufzeitOhneJavawOderOhneJavaVersion_scheitertMitSatzDerDenTeilNennt() throws IOException {
        PaketBauSchritt.Laufzeitbauer ohneJavaw = ziel -> Files.createDirectories(ziel.resolve("bin"));
        IllegalStateException a = assertThrows(IllegalStateException.class, () -> PaketBauSchritt.bauen(jar(),
                skript(), ziel(), ziel(), quellen(), "1", LocalDate.of(2026, 1, 1), ohneJavaw));
        assertTrue(a.getMessage().contains("laufzeit/bin/javaw.exe"), a.getMessage());

        PaketBauSchritt.Laufzeitbauer ohneVersion = ziel -> {
            ATTRAPPE.bauen(ziel);
            Files.writeString(ziel.resolve("release"), "JAVA_RUNTIME_VERSION=\"21.0.99+9\"\n");
        };
        IllegalStateException b = assertThrows(IllegalStateException.class, () -> PaketBauSchritt.bauen(jar(),
                skript(), ziel(), ziel(), quellen(), "1", LocalDate.of(2026, 1, 1), ohneVersion));
        assertTrue(b.getMessage().contains("JAVA_VERSION"), b.getMessage());
    }

    @Test
    void javaVersion_liestDieZeileJavaVersionOhneAnfuehrungszeichen_nichtJavaRuntimeVersion() throws IOException {
        Path ordner = Files.createDirectories(wurzel.resolve("l"));
        Files.writeString(ordner.resolve("release"), "JAVA_RUNTIME_VERSION=\"1.2.3\"\nJAVA_VERSION=\"21.0.13\"\n"
                + "MODULES=\"java.base\"\n", StandardCharsets.ISO_8859_1);
        assertEquals("21.0.13", PaketBauSchritt.javaVersion(ordner));
        assertThrows(IllegalStateException.class, () -> PaketBauSchritt.javaVersion(wurzel.resolve("gibt-es-nicht")));
    }

    @Test
    void laufzeitModule_sindDieFuenfDesPlans_ohneJavaInstrument_dasProbebildHatEsDazu() {
        assertEquals(List.of("java.base", "java.desktop", "java.logging", "jdk.localedata", "jdk.accessibility"),
                PaketBauSchritt.LAUFZEIT_MODULE);
        assertFalse(PaketBauSchritt.LAUFZEIT_MODULE.contains("java.instrument"));
        assertEquals(6, Laufzeitbild.MODULE.size());
        assertTrue(Laufzeitbild.MODULE.containsAll(PaketBauSchritt.LAUFZEIT_MODULE));
        assertTrue(Laufzeitbild.MODULE.contains("java.instrument"));
    }

    @Test
    void versionMitZeilenumbruchOderLeer_wirdAbgelehnt() throws IOException {
        for (String version : new String[] {null, "", " ", "1\nSHA-256 skillshield.jar: 00", "1\r2"}) {
            assertThrows(IllegalArgumentException.class, () -> bauenMit(jar(), skript(), ziel(),
                    quellen(), version, LocalDate.of(2026, 1, 1)));
        }
        assertFalse(Files.exists(ziel()), "nichts wurde gebaut");
    }
}
