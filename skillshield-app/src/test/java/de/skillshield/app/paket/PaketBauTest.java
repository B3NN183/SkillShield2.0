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
        bauen(jar, skript, quellen, ziel, ziel, version, datum, ATTRAPPE);
    }

    /** Baut ohne Quelle der Texterkennung (Installation und jnidispatch fehlen: das Paket ist unvollstaendig). */
    private static boolean bauen(Path jar, Path skript, Path betrieb, Path ziel, Path erwartet, String version,
            LocalDate datum, PaketBauSchritt.Laufzeitbauer laufzeit) throws IOException {
        return PaketBauSchritt.bauen(new PaketBauSchritt.Quellen(jar, skript, betrieb, null, null, List.of()), ziel,
                erwartet, version, datum, laufzeit);
    }

    @Test
    void fremdesTargetSkillShieldAusserhalbDesModuls_wirdAbgelehnt_nichtsWirdGeloescht() throws IOException {
        Path erwartet = Files.createDirectories(wurzel.resolve("modul").resolve("target")).resolve("SkillShield");
        Path fremd = Files.createDirectories(wurzel.resolve("fremd").resolve("target").resolve("SkillShield"));
        Path inhalt = Files.writeString(fremd.resolve("wichtig.txt"), "x");

        assertThrows(IllegalArgumentException.class, () -> bauen(jar(), skript(), quellen(), fremd, erwartet,
                "1", LocalDate.of(2026, 1, 1), ATTRAPPE));
        assertTrue(Files.exists(inhalt), "im fremden Ordner wurde nichts geloescht");
        assertFalse(Files.exists(erwartet), "auch der erwartete Ordner wurde nicht angelegt");
        // der erwartete Pfad selbst wird gebaut
        bauen(jar(), skript(), quellen(), erwartet, erwartet, "1", LocalDate.of(2026, 1, 1), ATTRAPPE);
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

        assertThrows(IllegalArgumentException.class, () -> bauen(jar(), skript(), quellen(), ziel, ziel, "1",
                LocalDate.of(2026, 1, 1), ATTRAPPE));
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
                + PaketBauSchritt.sha256(ziel().resolve("skillshield.jar")) + "\nJava-Laufzeit: 21.0.99\n"
                + "Texterkennung: fehlt. Paket unvollständig, nicht weitergeben.\n", stand);
        assertFalse(stand.contains("\r"), "nur LF");
    }

    // ------------------------------------------------------------------ Texterkennung (installationspaket T-3)

    /** Eine erfundene Quelle der Texterkennung: drei Teile (zwei Ordner tief), dazu die Kopie von jnidispatch. */
    private PaketBauSchritt.Quellen mitTexterkennung(Path jar, Path skript, Path betrieb) throws IOException {
        Path tess = Files.createDirectories(wurzel.resolve("tess-quelle").resolve("tessdata"));
        Path jna = Files.createDirectories(wurzel.resolve("jna-quelle"));
        Files.writeString(tess.getParent().resolve("libtesseract-5.dll"), "erfundene Bibliothek");
        Files.writeString(tess.resolve("deu.traineddata"), "erfundenes Modell deu");
        Files.writeString(jna.resolve("jnidispatch.dll"), "erfundene JNA-Datei");
        List<PaketBauSchritt.Teil> soll = new java.util.ArrayList<>();
        for (String pfad : List.of("libtesseract-5.dll", "tessdata/deu.traineddata")) {
            Path datei = tess.getParent().resolve(pfad);
            soll.add(new PaketBauSchritt.Teil(pfad, Files.size(datei), PaketBauSchritt.sha256(datei)));
        }
        soll.add(new PaketBauSchritt.Teil("jnidispatch.dll", Files.size(jna.resolve("jnidispatch.dll")),
                PaketBauSchritt.sha256(jna.resolve("jnidispatch.dll"))));
        return new PaketBauSchritt.Quellen(jar, skript, betrieb, tess.getParent(), jna.resolve("jnidispatch.dll"),
                List.copyOf(soll));
    }

    @Test
    void mitQuelle_liegenDieTeileByteGleichImOrdnerTexterkennung_standNenntJedePruefsumme() throws IOException {
        PaketBauSchritt.Quellen q = mitTexterkennung(jar(), skript(), quellen());

        assertTrue(PaketBauSchritt.bauen(q, ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE));

        Path te = ziel().resolve("texterkennung");
        assertArrayEquals(Files.readAllBytes(q.tesseract().resolve("libtesseract-5.dll")),
                Files.readAllBytes(te.resolve("libtesseract-5.dll")));
        assertArrayEquals(Files.readAllBytes(q.jnidispatch()), Files.readAllBytes(te.resolve("jnidispatch.dll")));
        assertArrayEquals(Files.readAllBytes(q.tesseract().resolve("tessdata").resolve("deu.traineddata")),
                Files.readAllBytes(te.resolve("tessdata").resolve("deu.traineddata")));
        List<String> zeilen = Files.readAllLines(ziel().resolve("Stand.txt"), StandardCharsets.UTF_8);
        assertEquals(PaketBauSchritt.tesseractZeile(), zeilen.get(5));
        assertTrue(zeilen.get(5).startsWith("Tesseract: 5.4.0 "), zeilen.get(5));
        assertEquals("Sprachmodelle: deu, eng", zeilen.get(6));
        for (PaketBauSchritt.Teil t : q.soll()) {
            assertTrue(zeilen.contains("SHA-256 texterkennung/" + t.pfad() + ": " + t.sha256()), t.pfad());
        }
        assertFalse(zeilen.stream().anyMatch(z -> z.startsWith("Texterkennung: fehlt")), "keine Fehlt-Zeile");
        assertTrue(namen(ziel()).contains("texterkennung"));
    }

    @Test
    void ohneQuelle_entstehtDerOrdnerOhneTexterkennung_dieRueckgabeIstFalse_standSagtEs() throws IOException {
        assertFalse(bauen(jar(), skript(), quellen(), ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE));
        assertFalse(Files.exists(ziel().resolve("texterkennung")));
        assertTrue(Files.readString(ziel().resolve("Stand.txt"), StandardCharsets.UTF_8)
                .contains("Texterkennung: fehlt. Paket unvollständig, nicht weitergeben.\n"));
        // auch ein Ordner ohne die Programmbibliothek zaehlt als "Quelle fehlt"
        PaketBauSchritt.Quellen leer = new PaketBauSchritt.Quellen(jar(), skript(), quellen(),
                Files.createDirectories(wurzel.resolve("leer")), null, List.of());
        assertFalse(PaketBauSchritt.bauen(leer, ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE));
    }

    @Test
    void einFalscherTeil_lassenDenBauScheitern_dieMeldungNenntNurDenTeil_derAlteOrdnerBleibt() throws IOException {
        PaketBauSchritt.Quellen q = mitTexterkennung(jar(), skript(), quellen());
        Files.createDirectories(ziel());
        Path alt = Files.writeString(ziel().resolve("alt.txt"), "alt");
        // falsche Pruefsumme (gleiche Groesse)
        Files.writeString(q.tesseract().resolve("tessdata").resolve("deu.traineddata"), "erfundenes Modell XYZ");
        IllegalStateException a = assertThrows(IllegalStateException.class,
                () -> PaketBauSchritt.bauen(q, ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE));
        assertTrue(a.getMessage().contains("tessdata/deu.traineddata"), a.getMessage());
        assertFalse(a.getMessage().contains(wurzel.toString()), "kein Pfad in der Meldung");
        // falsche Groesse
        Files.writeString(q.tesseract().resolve("tessdata").resolve("deu.traineddata"), "kurz");
        assertThrows(IllegalStateException.class,
                () -> PaketBauSchritt.bauen(q, ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE));
        // fehlender Teil
        Files.delete(q.tesseract().resolve("tessdata").resolve("deu.traineddata"));
        assertThrows(IllegalStateException.class,
                () -> PaketBauSchritt.bauen(q, ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE));
        assertTrue(Files.exists(alt), "der bisherige Ordner blieb unveraendert");
    }

    @Test
    void dieQuelleBleibtByteGleich_geschriebenWirdNurImZielOrdner() throws IOException {
        PaketBauSchritt.Quellen q = mitTexterkennung(jar(), skript(), quellen());
        List<String> vorher = namenMitSumme(wurzel.resolve("tess-quelle"));

        PaketBauSchritt.bauen(q, ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ATTRAPPE);

        assertEquals(vorher, namenMitSumme(wurzel.resolve("tess-quelle")), "die Quelle ist byte-gleich");
        assertEquals(List.of("erfundene JNA-Datei"), Files.readAllLines(q.jnidispatch()));
    }

    private static List<String> namenMitSumme(Path ordner) throws IOException {
        List<String> l = new java.util.ArrayList<>();
        try (Stream<Path> s = Files.walk(ordner)) {
            for (Path p : s.sorted().toList()) {
                l.add(ordner.relativize(p) + ":" + (Files.isRegularFile(p) ? PaketBauSchritt.sha256(p) : "Ordner"));
            }
        }
        return l;
    }

    @Test
    void sollListe_liestLfUndCrlf_undLehntFehlerhafteZeilenAb() throws IOException {
        String summe = "a".repeat(64);
        Path lf = Files.writeString(wurzel.resolve("lf.txt"), "x.dll;5;" + summe + "\ntessdata/y;7;" + summe + "\n");
        Path crlf = Files.writeString(wurzel.resolve("crlf.txt"), "x.dll;5;" + summe + "\r\ntessdata/y;7;" + summe
                + "\r\n");
        assertEquals(PaketBauSchritt.sollListe(lf), PaketBauSchritt.sollListe(crlf));
        assertEquals(List.of(new PaketBauSchritt.Teil("x.dll", 5, summe), new PaketBauSchritt.Teil("tessdata/y", 7,
                summe)), PaketBauSchritt.sollListe(lf));
        for (String schlecht : List.of("x.dll;5", "x.dll;fuenf;" + summe, "x.dll;5;" + "g".repeat(64),
                "../x.dll;5;" + summe, "/x.dll;5;" + summe, "a\\b.dll;5;" + summe, ";5;" + summe,
                "C:x.dll;5;" + summe, "a b.dll;5;" + summe, "a*.dll;5;" + summe)) {
            Path datei = Files.writeString(wurzel.resolve("schlecht.txt"), schlecht + "\n");
            assertThrows(IllegalStateException.class, () -> PaketBauSchritt.sollListe(datei), schlecht);
        }
    }

    @Test
    void dieEingefroreneSollListe_hatNeunundzwanzigTeile_dieFuenfWerteAusDerMessungStimmen() throws IOException {
        List<PaketBauSchritt.Teil> soll = PaketBauSchritt.sollListe(PaketBauSchritt.SOLL_LISTE);
        assertEquals(29, soll.size());
        assertEquals(26, soll.stream().filter(t -> t.pfad().endsWith(".dll") && !t.pfad().equals("jnidispatch.dll"))
                .count(), "26 DLLs");
        assertEquals(List.of("tessdata/deu.traineddata", "tessdata/eng.traineddata"),
                soll.stream().map(PaketBauSchritt.Teil::pfad).filter(p -> p.startsWith("tessdata/")).toList());
        assertEquals(29, soll.stream().map(PaketBauSchritt.Teil::pfad).distinct().count(), "jeder Name einmal");
        assertTrue(soll.stream().anyMatch(t -> t.pfad().equals("jnidispatch.dll") && t.groesse() == 273408L));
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
        bauen(jar(), skript(), quellen(), ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), merkend);
        assertEquals(List.of(ziel().resolve("laufzeit")), ziele);

        Path quellenOrdner = quellen();
        Files.delete(quellenOrdner.resolve("tresor-anleitung.md"));
        assertThrows(IllegalStateException.class, () -> bauen(jar(), skript(), quellenOrdner, ziel(), ziel(), "1",
                LocalDate.of(2026, 1, 1), merkend));
        assertThrows(IllegalArgumentException.class, () -> bauen(jar(), skript(), quellen(), ziel(), ziel(), " ",
                LocalDate.of(2026, 1, 1), merkend));
        assertEquals(1, ziele.size(), "bei einem Fehler vor dem Loeschen wurde keine Laufzeit gebaut");
        assertTrue(Files.isRegularFile(ziel().resolve("laufzeit").resolve("bin").resolve("javaw.exe")),
                "der bisherige Ordner blieb unveraendert");
    }

    @Test
    void laufzeitOhneJavawOderOhneJavaVersion_scheitertMitSatzDerDenTeilNennt() throws IOException {
        PaketBauSchritt.Laufzeitbauer ohneJavaw = ziel -> Files.createDirectories(ziel.resolve("bin"));
        IllegalStateException a = assertThrows(IllegalStateException.class, () -> bauen(jar(), skript(), quellen(),
                ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ohneJavaw));
        assertTrue(a.getMessage().contains("laufzeit/bin/javaw.exe"), a.getMessage());

        PaketBauSchritt.Laufzeitbauer ohneVersion = ziel -> {
            ATTRAPPE.bauen(ziel);
            Files.writeString(ziel.resolve("release"), "JAVA_RUNTIME_VERSION=\"21.0.99+9\"\n");
        };
        IllegalStateException b = assertThrows(IllegalStateException.class, () -> bauen(jar(), skript(), quellen(),
                ziel(), ziel(), "1", LocalDate.of(2026, 1, 1), ohneVersion));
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
