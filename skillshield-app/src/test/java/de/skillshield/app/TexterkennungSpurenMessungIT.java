package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.TesseractOrt;
import de.skillshield.io.bild.TesseractProbe;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [T] Spurenmessung der Texterkennung in zweiten JVMs (datei-import-screenshots T-2; V-2 bis V-7, V-9, V-10; Messung zu
 * AK-33, AK-34, AK-54, AK-55, AK-56). Arbeits-, Temp- und Heim-Ordner jeder JVM sind leer und liegen im
 * {@code @TempDir}; {@code LOCALAPPDATA} und {@code APPDATA} zeigen auf einen Fallenordner. Standardausgabe und
 * Standardfehlerausgabe der JVM gehen auf Prozessebene in Dateien (damit auch native Ausgaben erfasst sind). Der Test
 * gehoert in den Lauf {@code jar-tests}, weil er die fertige {@code skillshield.jar} (mit den Shade-Filtern fuer JNA)
 * als Klassenpfad braucht. Er braucht Tesseract mit {@code deu} und {@code eng} am festen Ort und wird ohne sie als
 * "uebersprungen" gezaehlt. {@code jnidispatch.dll} kommt als Kopie aus dem JNA-JAR in einen Ordner im
 * {@code @TempDir}; geschrieben wird nur dort, nie nach {@code C:\Program Files}. Bericht:
 * {@code target/datei-messung/texterkennung-spuren-messung.txt}.
 */
class TexterkennungSpurenMessungIT {

    private static final List<String> BERICHT = new ArrayList<>();

    private static final List<String> NETZ_TOKEN = List.of("ws2_32", "wsock32", "winhttp", "wininet", "libcurl",
            "mswsock", "iphlpapi", "dnsapi");

    @TempDir
    static Path wurzel;

    private static Path jnaOrt;
    private static Path modelle;
    private static int zaehler;

    @BeforeAll
    static void vorbereiten() throws Exception {
        Assumptions.assumeTrue(TesseractOrt.vorhanden(), "Tesseract mit deu und eng liegt nicht am festen Ort");
        Assumptions.assumeTrue(System.getProperty("skillshield.jar") != null
                && Files.isRegularFile(Path.of(System.getProperty("skillshield.jar"))),
                "skillshield.jar fehlt (nur im Lauf jar-tests nach package vorhanden)");
        jnaOrt = TesseractOrt.jnidispatchKopie(wurzel.resolve("jna-ort"));
        modelle = Files.createDirectory(wurzel.resolve("modelle"));
        Files.createDirectory(modelle.resolve("leer"));
        byte[] muell = "kein Sprachmodell, nur Text".repeat(80).getBytes(StandardCharsets.UTF_8);
        for (String n : List.of("muell", "null", "abgeschnitten", "manipuliert")) {
            Files.createDirectory(modelle.resolve(n));
        }
        for (String sprache : List.of("deu", "eng")) {
            Path echt = TesseractOrt.tessdata().resolve(sprache + ".traineddata");
            Files.write(modelle.resolve("muell").resolve(sprache + ".traineddata"), muell);
            Files.write(modelle.resolve("null").resolve(sprache + ".traineddata"), new byte[0]);
            byte[] alles = Files.readAllBytes(echt);
            Files.write(modelle.resolve("abgeschnitten").resolve(sprache + ".traineddata"),
                    Arrays.copyOf(alles, 1_000_000));
            byte[] m = alles.clone();
            Arrays.fill(m, 1_000_000, 1_004_096, (byte) 0xFF);
            Files.write(modelle.resolve("manipuliert").resolve(sprache + ".traineddata"), m);
        }
    }

    @AfterAll
    static void schreiben() throws IOException {
        Path ordner = Path.of("target", "datei-messung");
        Files.createDirectories(ordner);
        Files.write(ordner.resolve("texterkennung-spuren-messung.txt"), (String.join("\n", BERICHT) + "\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    /** Ergebnis einer zweiten JVM. */
    private record Lauf(ZweiteJvm.Ergebnis ergebnis, Map<String, String> werte, List<String> spuren,
            List<String> falle, String klassen, List<String> stderrZeilen) { }

    private static String pfadDerKlasse(Class<?> c) throws Exception {
        return Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
    }

    private static Lauf starte(String modus, boolean mitJar, List<String> jvmOptionen, Map<String, String> umgebung,
            Path ortFuerJna) throws Exception {
        Path lauf = Files.createDirectory(wurzel.resolve("lauf-" + (++zaehler)));
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(lauf.resolve("jvm")));
        // Fallen im Arbeitsordner (S6): dort sucht Windows zuletzt nach DLLs; sie duerfen nie geladen werden
        List<Path> arbeitsFallen = new ArrayList<>();
        if (mitJar) {
            for (String n : List.of("libtesseract-5.dll", "libleptonica-6.dll", "jnidispatch.dll")) {
                arbeitsFallen.add(Files.writeString(lauf.resolve("jvm").resolve("arbeit").resolve(n), "FALLE",
                        StandardCharsets.UTF_8));
            }
        }
        Path falle =Files.createDirectory(lauf.resolve("falle"));
        Path lokal = Files.createDirectory(falle.resolve("local"));
        Path roaming = Files.createDirectory(falle.resolve("roaming"));
        Path spi = Files.createDirectories(lauf.resolve("spi").resolve("META-INF").resolve("services"));
        Files.writeString(spi.resolve("java.net.spi.InetAddressResolverProvider"), "de.skillshield.app.NetzHaken\n",
                StandardCharsets.UTF_8);
        Path klassenLog = lauf.resolve("klassen.log");
        String basis = mitJar ? System.getProperty("skillshield.jar") : TesseractOrt.jnaJar().toString();
        String cp = String.join(java.io.File.pathSeparator, basis, pfadDerKlasse(TesseractProbe.class),
                pfadDerKlasse(TexterkennungSpurenMessung.class), lauf.resolve("spi").toString());
        List<String> args = new ArrayList<>(List.of("-Xlog:class+load=info:file=" + klassenLog));
        args.addAll(jvmOptionen);
        args.addAll(List.of("-cp", cp, "de.skillshield.app.TexterkennungSpurenMessung", modus, jvm.heim().toString(),
                falle.toString(), jvm.heim().resolveSibling("temp").toString(), ortFuerJna.toString(),
                modelle.toString()));
        Map<String, String> env = new LinkedHashMap<>(umgebung);
        env.put("LOCALAPPDATA", lokal.toString());
        env.put("APPDATA", roaming.toString());
        ZweiteJvm.Ergebnis e = jvm.starteGesichert(args, env);
        Map<String, String> werte = new LinkedHashMap<>();
        for (String zeile : e.standardausgabe().split("\\R")) {
            int i = zeile.indexOf('=');
            if (i > 0) {
                werte.put(zeile.substring(0, i), zeile.substring(i + 1));
            }
        }
        List<String> inFalle = new ArrayList<>();
        try (Stream<Path> s = Files.walk(falle)) {
            s.filter(p -> !p.equals(falle) && !p.equals(lokal) && !p.equals(roaming))
                    .forEach(p -> inFalle.add(falle.relativize(p).toString().replace('\\', '/')));
        }
        String klassen = Files.exists(klassenLog) ? Files.readString(klassenLog, StandardCharsets.ISO_8859_1) : "";
        List<String> fehlerZeilen = e.fehlerausgabe().lines().map(String::strip).filter(z -> !z.isEmpty()).toList();
        List<String> spuren = jvm.spurenAusser(arbeitsFallen);
        BERICHT.add("== " + modus + (mitJar ? " (skillshield.jar)" : " (JNA-JAR ohne Filter)") + ": Code " + e.code()
                + ", Werte " + werte + ", Spuren in Arbeit/Temp/Heim " + spuren + ", Spuren im Fallenordner "
                + inFalle + ", stderr " + fehlerZeilen.size() + " Zeilen " + fehlerZeilen);
        return new Lauf(e, werte, spuren, inFalle, klassen, fehlerZeilen);
    }

    private static Lauf lauf(String modus) throws Exception {
        Map<String, String> pfad = Map.of("PATH", "C:\\Windows\\System32;C:\\Windows");
        return starte(modus, true, List.of(), pfad, jnaOrt);
    }

    private static void sauber(Lauf l, String was) {
        assertEquals(0, l.ergebnis().code(), was + ": zweite JVM endet ohne Fehler; " + l.werte());
        assertFalse(l.werte().containsKey("abbruch"), was + ": Umlenkung stimmt");
        assertEquals(List.of(), l.spuren(), was + ": Heim, Temp und Arbeitsordner bleiben leer (AK-54)");
        assertEquals(List.of(), l.falle(), was + ": im Fallenordner (LOCALAPPDATA, APPDATA) nichts angelegt");
        assertEquals("0", l.werte().get("temp.eintraege"), was + ": Temp ist waehrend des Laufs leer");
        assertEquals("0", l.werte().get("heim.eintraege"), was + ": Heim ist waehrend des Laufs leer");
    }

    // ---------------------------------------------------------------------------------------------- V-3 (JNA)

    @Test
    void jna_ohneEinstellungen_packtDieNativeDateiInDenTempOrdnerAus_V3() throws Exception {
        Lauf l = starte("jna-ohne", false, List.of(), Map.of(), jnaOrt);
        assertEquals("ja", l.werte().get("jna.geladen"));
        assertTrue(Integer.parseInt(l.werte().get("temp.eintraege")) > 0,
                "V-3: ohne Einstellungen packt JNA jnidispatch.dll in den Temp-Ordner aus");
    }

    @Test
    void jna_mitFestenEinstellungen_ladetAusDemFestenOrtUndPacktNichtsAus_V3() throws Exception {
        Lauf l = starte("jna-mit", false, List.of(), Map.of(), jnaOrt);
        sauber(l, "jna-mit");
        assertEquals("ja", l.werte().get("jna.geladen"));
        assertEquals("true", l.werte().get("jna.ausOrt"), "jnidispatch.dll kommt aus dem eingestellten Ordner");
    }

    @Test
    void jna_ausDerStartbarenJar_ohneNativeDateiAmOrt_scheitertSauberOhneSpuren() throws Exception {
        Path leer = Files.createDirectory(wurzel.resolve("leerer-ort"));
        Lauf l = starte("jna-kein-ort", true, List.of(), Map.of(), leer);
        sauber(l, "jna-kein-ort");
        assertEquals("Fehler:UnsatisfiedLinkError", l.werte().get("jna.geladen"),
                "ohne native Datei am Ort: Ladefehler, kein Entpacken aus der JAR (die JAR enthaelt keine)");
    }

    // ---------------------------------------------------------------------------------- voller Lauf (V-4, V-6)

    @Test
    void lauf_mitUmgelenkterDiagnose_zweiBilder_nichtsNeuesNirgends_keinNetz_keinKindprozess() throws Exception {
        Lauf l = lauf("lauf:debug");
        sauber(l, "lauf:debug");
        assertEquals("true", l.werte().get("lauf.textErkannt"), "V-4: Erkennen aus der JVM mit schmalem PATH");
        assertEquals("[deu, eng]", l.werte().get("lauf.sprachen").replace("\\", ""));
        assertEquals("0", l.werte().get("lauf.erkennen"));
        assertTrue(Integer.parseInt(l.werte().get("netz.selbsttest.aufloesungen")) >= 1, "der Haken sieht Namen");
        assertTrue(Integer.parseInt(l.werte().get("netz.selbsttest.proxyAuswahl")) >= 1, "der Haken sieht Proxy");
        assertEquals("0", l.werte().get("netz.aufloesungen"), "AK-56: keine Namensaufloesung");
        assertEquals("0", l.werte().get("netz.proxyAuswahl"), "AK-56: keine Verbindung");
        assertEquals("0", l.werte().get("netz.neueKindprozesse"), "AK-56: kein Prozess");
        assertEquals(l.werte().get("kindprozesse.start"), l.werte().get("kindprozesse.ende"));
        assertEquals("true", l.werte().get("jna.ausOrt"));
        assertEquals("[]", l.werte().get("module.weder.TesseractOrdner.noch.Windows"),
                "kein Modul kam von ausserhalb des Tesseract-Ordners und von Windows");
        assertFalse(l.klassen().contains("net.sourceforge.tess4j"), "keine Klasse von Tess4J geladen");
        assertEquals(List.of("--vor-erkennung--", "--nach-erkennung--"), l.stderrZeilen(),
                "AK-55: der Fehlerstrom enthaelt nur die eigenen Marken des Programms");
        BERICHT.add("V-9 Module nach dem Lauf neu: " + l.werte().get("module.neu") + "; Netz-Module neu: "
                + l.werte().get("module.netzNeu"));
    }

    @Test
    void lauf_ohneUmlenkungDerDiagnose_zeigtWasTesseractAufDenFehlerstromSchreibt_V6() throws Exception {
        Lauf l = lauf("lauf");
        sauber(l, "lauf");
        assertEquals("true", l.werte().get("lauf.textErkannt"));
        BERICHT.add("V-6 Fehlerstrom ohne debug_file bei einem normalen Bild: " + l.stderrZeilen());
        // Gemessen: mit der Aufrufreihenfolge SetImage, SetSourceResolution schreibt Tesseract auch ohne debug_file
        // nichts. Bei anderen Bildern (T-5) kann sich das aendern; das Produkt setzt debug_file trotzdem.
        assertEquals(List.of("--vor-erkennung--", "--nach-erkennung--"), l.stderrZeilen());
    }

    @Test
    void kleineBilder_ohneUndMitUmlenkung_V6() throws Exception {
        Lauf ohne = lauf("klein");
        Lauf mit = lauf("klein:debug");
        Lauf still = lauf("klein:debug,still");
        for (Lauf l : List.of(ohne, mit, still)) {
            sauber(l, "klein");
        }
        BERICHT.add("V-6 Mini-Bilder (1x1, 3x3, 64x64): Fehlerstrom ohne Einstellung " + ohne.stderrZeilen().size()
                + " Zeilen, mit debug_file " + mit.stderrZeilen().size() + " Zeilen, mit debug_file und stillem "
                + "Leptonica " + still.stderrZeilen().size() + " Zeilen");
        assertEquals(List.of("--bild-1x1--", "--bild-3x3--", "--bild-64x64--"), still.stderrZeilen(),
                "AK-55: mit debug_file und stillem Leptonica bleibt nur das, was das Programm selbst schrieb");
    }

    // ----------------------------------------------------------------------------------- AK-34 (fester Ort)

    @Test
    void ort_umgebungsvariablenUndEigenschaftenZeigenAufFallen_dieFallenWerdenNichtGenutzt() throws Exception {
        Path falleOrt = Files.createDirectories(wurzel.resolve("falle-ort"));
        Files.writeString(falleOrt.resolve("libtesseract-5.dll"), "FALLE", StandardCharsets.UTF_8);
        Files.writeString(falleOrt.resolve("libleptonica-6.dll"), "FALLE", StandardCharsets.UTF_8);
        Files.writeString(falleOrt.resolve("jnidispatch.dll"), "FALLE", StandardCharsets.UTF_8);
        Path falleModelle = Files.createDirectories(falleOrt.resolve("tessdata"));
        Files.writeString(falleModelle.resolve("deu.traineddata"), "FALLE", StandardCharsets.UTF_8);
        Files.writeString(falleModelle.resolve("eng.traineddata"), "FALLE", StandardCharsets.UTF_8);
        // OPENSSL_*: nur die Variablen sind gesetzt, die Falle hat keinen Inhalt (keine openssl.cnf, kein Modul). Ob
        // libcrypto ueber diese Variablen etwas nachlaedt, ist NICHT gemessen (Auftrag an T-12: echte Falle).
        Map<String, String> umgebung = Map.of("PATH", falleOrt + ";C:\\Windows\\System32;C:\\Windows",
                "TESSDATA_PREFIX", falleOrt.toString(), "TESSDATA", falleModelle.toString(),
                "JNA_LIBRARY_PATH", falleOrt.toString(), "OPENSSL_CONF", falleOrt.resolve("openssl.cnf").toString(),
                "OPENSSL_MODULES", falleOrt.toString(), "OPENSSL_ENGINES", falleOrt.toString());
        List<String> eigenschaften = List.of("-Djna.library.path=" + falleOrt, "-Djava.library.path=" + falleOrt,
                "-Djna.boot.library.path=" + falleOrt, "-Djna.platform.library.path=" + falleOrt,
                "-Djna.tmpdir=" + falleOrt, "-Djna.prefix=" + falleOrt, "-Djna.debug_load=false");
        Lauf l = starte("ort:debug", true, eigenschaften, umgebung, jnaOrt);
        sauber(l, "ort");
        assertEquals("true", l.werte().get("ort.tessdataPrefixGesetzt"), "die Falle war gesetzt");
        assertEquals("true", l.werte().get("lauf.textErkannt"), "Erkennen mit den echten Modellen am festen Ort");
        assertEquals("true", l.werte().get("jna.ausOrt"), "jnidispatch kam aus dem festen Ordner, nicht aus der Falle");
        assertEquals("[]", l.werte().get("module.weder.TesseractOrdner.noch.Windows"),
                "kein geladenes Modul stammt aus dem Fallenordner");
        assertFalse(l.werte().get("module.neu").contains("falle"), "die Fallen-DLLs wurden nicht geladen");
    }

    // ------------------------------------------------------------------------------------------ Fehlerfaelle

    @Test
    void fehlerfaelle_jedeEigeneJvm_nichtsNeuesAufDemRechner() throws Exception {
        for (String fall : List.of("leer", "muell", "null", "abgeschnitten", "manipuliert")) {
            Lauf l = lauf("fehler:" + fall);
            BERICHT.add("Fehlerfall " + fall + ": Code " + l.ergebnis().code() + ", init "
                    + l.werte().get("fehler.init") + ", Sprachen " + l.werte().get("fehler.sprachen"));
            assertEquals(List.of(), l.spuren(), fall + ": keine Spur auch im Fehlerfall (AK-54)");
            assertEquals(List.of(), l.falle(), fall + ": nichts im Fallenordner");
            if (fall.equals("manipuliert")) {
                // Gemessen: Heap-Korruption (Windows-Code 0xC0000374, als Exit-Code negativ), ein Absturz des
                // Prozesses ohne Java-Ausnahme. Der genaue Code ist nicht als stabil belegt (nur ein Rechner,
                // wenige Laeufe): geprueft wird nur "Prozess endet nicht normal und meldet kein Ergebnis" (G-113, S-1).
                assertTrue(l.ergebnis().code() != 0, "manipuliertes Modell: Prozess endet nicht normal");
                assertFalse(l.werte().containsKey("fehler.ende"), "kein Ergebnis aus dem abgestuerzten Prozess");
            }
            if (fall.equals("abgeschnitten")) {
                assertEquals(0, l.ergebnis().code(), "abgeschnittenes Modell: kein Absturz");
                assertEquals("-1", l.werte().get("fehler.init"), "abgeschnittenes Modell: Init meldet -1");
            }
            if (fall.equals("leer") || fall.equals("muell") || fall.equals("null")) {
                assertEquals(0, l.ergebnis().code(), fall + ": " + l.werte());
                assertTrue(!"0".equals(l.werte().get("fehler.init"))
                        || !"[deu, eng]".equals(l.werte().get("fehler.sprachen").replace("\\", "")),
                        fall + ": das Programm kann den Fehler erkennen (Rueckgabe oder Liste der Sprachen)");
            }
        }
    }

    // ------------------------------------------------------------------------ V-9 (Dateiliste, nur Namen)

    @Test
    void festerOrt_dateiliste_undNetzImporteDerDlls_nurNamen() throws IOException {
        List<String> dlls = new ArrayList<>();
        List<String> mitNetz = new ArrayList<>();
        try (Stream<Path> s = Files.list(TesseractOrt.ORDNER)) {
            for (Path p : s.filter(f -> f.getFileName().toString().endsWith(".dll")).sorted().toList()) {
                dlls.add(p.getFileName() + " " + Files.size(p));
                String text = new String(Files.readAllBytes(p), StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
                List<String> treffer = NETZ_TOKEN.stream().filter(text::contains).toList();
                if (!treffer.isEmpty()) {
                    mitNetz.add(p.getFileName() + " " + treffer);
                }
            }
        }
        BERICHT.add("V-9 DLLs am festen Ort (Name Bytes): " + dlls);
        BERICHT.add("V-9/F-17 DLLs, in deren Bytes ein Netzwerk-Name steht (Namens-Suche, kein Import-Beleg): "
                + mitNetz);
        try (Stream<Path> s = Files.list(TesseractOrt.tessdata())) {
            BERICHT.add("tessdata (Name Bytes): " + s.sorted().map(p -> {
                try {
                    return p.getFileName() + " " + Files.size(p);
                } catch (IOException e) {
                    return p.getFileName() + " ?";
                }
            }).toList());
        }
        BERICHT.add("jnidispatch.dll am festen Ort vorhanden (F-11): "
                + dlls.stream().anyMatch(d -> d.startsWith("jnidispatch.dll")));
        assertTrue(dlls.stream().anyMatch(d -> d.startsWith("libtesseract-5.dll")));
        assertFalse(dlls.stream().anyMatch(d -> d.startsWith("libcurl")), "keine libcurl am festen Ort");
    }
}
