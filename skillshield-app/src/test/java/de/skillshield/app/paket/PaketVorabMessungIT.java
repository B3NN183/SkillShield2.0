package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.skillshield.app.Minidokument;
import de.skillshield.io.PaketVorab;
import de.skillshield.io.pdf.PdfBaukasten;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/**
 * Vorab-Messung von installationspaket T-1 (nur Messen und Einfrieren, keine Aenderung am Produkt). Laeuft nur mit
 * {@code -Dskillshield.messung=installationspaket} im Lauf {@code jar-tests} (braucht {@code skillshield.jar}); sonst
 * meldet die Klasse "uebersprungen". Die Quelle der Texterkennung ({@code C:\Program Files\Tesseract-OCR}) wird nur
 * gelesen. Alles andere liegt unter {@code target/messung}; die zweiten JVMs bekommen ein eigenes Heim, Temp und
 * einen Suchpfad nur mit {@code System32}. Die Rohwerte stehen in {@code target/messung/messung-t1-roh.txt}, die
 * Soll-Liste in {@code texterkennung-soll.txt}, die Texte der Pruefbilder (nur Laenge und SHA-256) in
 * {@code texterkennung-alt.txt}. Alle Bilder und Dokumente sind erfunden; kein erkannter Text wird ausgegeben.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PaketVorabMessungIT {

    private static final String SCHALTER = "skillshield.messung";
    private static final String ORDNERNAME = "Test Ordner (\u00e4\u00f6\u00fc)";
    private static final String ORDNER_ASCII = "Test Ordner (abc)";
    private static final Path QUELLE = PaketVorab.quelle();
    private static final Path MESS = Path.of("target", "messung").toAbsolutePath();
    private static final int ZEITGRENZE = 600;
    private static final long MIB = 1024L * 1024L;
    private static final String DLL_ENDUNG = ".dll";
    private static final String JNI = "jnidispatch.dll";
    private static final String BIBLIOTHEK = "libtesseract-5.dll";
    private static final String PROBE = "de.skillshield.app.PaketVorabProbe";

    /** Die 26 DLLs, die messung-t2.txt (Abschnitt 2) als geladen nennt. */
    private static final List<String> DLLS = List.of("libarchive-13.dll", "libb2-1.dll", "libbz2-1.dll",
            "libcrypto-3-x64.dll", "libdeflate.dll", "libexpat-1.dll", "libgcc_s_seh-1.dll", "libgif-7.dll",
            "libiconv-2.dll", "libjbig-0.dll", "libjpeg-8.dll", "libLerc.dll", "libleptonica-6.dll", "liblz4.dll",
            "liblzma-5.dll", "libopenjp2-7.dll", "libpng16-16.dll", "libsharpyuv-0.dll", "libstdc++-6.dll",
            "libtesseract-5.dll", "libtiff-6.dll", "libwebp-7.dll", "libwebpmux-3.dll", "libwinpthread-1.dll",
            "libzstd.dll", "zlib1.dll");

    /** Die Messdatei, die die fuenf Vergleichswerte (Abschnitte 2 und 6a) enthaelt. */
    private static final Path MESSUNG_T2 = Path.of("..", "docs", "features", "datei-import-screenshots",
            "messung-t2.txt");
    /** Name in der Messdatei, Name im Soll und Muster der Zeile (Gruppe 1 Groesse, Gruppe 2 SHA-256). */
    private static final List<String[]> FUENF = List.of(
            new String[] {BIBLIOTHEK, BIBLIOTHEK, "libtesseract-5\\.dll\\s+(\\d+) Bytes\\s+SHA-256 ([0-9a-f]{64})"},
            new String[] {"libleptonica-6.dll", "libleptonica-6.dll",
                "libleptonica-6\\.dll\\s+(\\d+) Bytes\\s+SHA-256 ([0-9a-f]{64})"},
            new String[] {"tessdata/deu.traineddata", "tessdata/deu.traineddata",
                "tessdata\\\\deu\\.traineddata\\s+(\\d+)\\s+SHA-256 ([0-9a-f]{64})"},
            new String[] {"tessdata/eng.traineddata", "tessdata/eng.traineddata",
                "tessdata\\\\eng\\.traineddata\\s+(\\d+)\\s+SHA-256 ([0-9a-f]{64})"},
            new String[] {JNI, JNI, "(\\d+) Bytes,\\s+SHA-256 ([0-9a-f]{64})"});

    /** Der Wert {@code groesse;sha256} aus messung-t2.txt zum Muster der Zeile. */
    private static String ausT2(String muster) throws IOException {
        String text = Files.readString(MESSUNG_T2, StandardCharsets.UTF_8);
        Matcher m = Pattern.compile(muster).matcher(text);
        assertTrue(m.find(), "Wert fehlt in messung-t2.txt: " + muster);
        return m.group(1) + ";" + m.group(2);
    }

    private static final List<String> MODULE = List.of("java.base", "java.desktop", "java.logging",
            "jdk.localedata", "jdk.accessibility");

    private static final List<String> ROH = new ArrayList<>();
    private static Map<String, String> standVorher;
    private static List<String> soll;
    private static List<String> altZeilen;
    private static Path bilderOrdner;
    private static Path neuerOrt;
    private static Lauf altLauf;

    /** Ergebnis eines Prozesslaufs. */
    private record Lauf(int code, List<String> bericht, String fehler, long millis) { }

    @BeforeAll
    static void voraussetzungen() throws IOException {
        assumeTrue("installationspaket".equals(System.getProperty(SCHALTER)),
                "uebersprungen: nur mit -D" + SCHALTER + "=installationspaket");
        assumeTrue(System.getProperty("skillshield.jar") != null
                && System.getProperty("skillshield.testclasses") != null
                && System.getProperty("skillshield.paket") != null, "nur im Lauf jar-tests nach package");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "nur unter Windows");
        assumeTrue(PaketVorab.quelleVorhanden(), "uebersprungen: die Quelle der Texterkennung liegt nicht am Ort");
        Files.createDirectories(MESS);
    }

    @AfterAll
    static void schreiben() throws IOException {
        if (!ROH.isEmpty()) {
            Files.write(MESS.resolve("messung-t1-roh.txt"), (String.join("\n", ROH) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
        }
    }

    // ------------------------------------------------------------------------------------------------ Hilfen

    private static void roh(String zeile) {
        ROH.add(zeile);
    }

    private static String sha256(Path datei) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(datei)) {
            byte[] puffer = new byte[1 << 20];
            int n;
            while ((n = in.read(puffer)) > 0) {
                md.update(puffer, 0, n);
            }
        }
        return HexFormat.of().formatHex(md.digest());
    }

    private static String teil(Path datei, String relativ) throws Exception {
        return relativ + ";" + Files.size(datei) + ";" + sha256(datei);
    }

    private static void loeschen(Path pfad) throws IOException {
        assertTrue(pfad.toAbsolutePath().normalize().startsWith(MESS), "nur unter target/messung loeschen");
        if (Files.exists(pfad)) {
            try (Stream<Path> s = Files.walk(pfad)) {
                for (Path p : s.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
    }

    private static long groesse(Path ordner) throws IOException {
        try (Stream<Path> s = Files.walk(ordner)) {
            long summe = 0;
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                summe += Files.size(p);
            }
            return summe;
        }
    }

    private static long anzahl(Path ordner) throws IOException {
        try (Stream<Path> s = Files.walk(ordner)) {
            return s.filter(Files::isRegularFile).count();
        }
    }

    private static void kopiereBaum(Path von, Path nach) throws IOException {
        try (Stream<Path> s = Files.walk(von)) {
            for (Path p : s.toList()) {
                Path ziel = nach.resolve(von.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(ziel);
                } else {
                    Files.createDirectories(ziel.getParent());
                    Files.copy(p, ziel);
                }
            }
        }
    }

    private static String mib(long bytes) {
        return String.format(Locale.ROOT, "%.1f MiB", (double) bytes / MIB);
    }

    private static String klein(String pfad) {
        return pfad.replace('/', '\\').toLowerCase(Locale.ROOT);
    }

    private static boolean unter(String pfad, Path wurzel) {
        String w = klein(wurzel.toAbsolutePath().toString());
        return klein(pfad).startsWith(w.endsWith("\\") ? w : w + "\\");
    }

    private static Map<String, String> stand(Path ordner) throws Exception {
        Map<String, String> m = new TreeMap<>();
        for (Path d : List.of(ordner, ordner.resolve("tessdata"))) {
            try (Stream<Path> s = Files.list(d)) {
                for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                    String rel = ordner.relativize(p).toString().replace('\\', '/');
                    m.put(rel, Files.size(p) + ";" + sha256(p));
                }
            }
        }
        return m;
    }

    /** Startet {@code java} der angegebenen Laufzeit mit der Probe; Suchpfad nur System32, eigenes Heim und Temp. */
    private static Lauf starte(Path javaHome, String name, List<String> probeArgs) throws Exception {
        return starte(javaHome, name, List.of(), probeArgs);
    }

    private static Lauf starte(Path javaHome, String name, List<String> jvmOptionen, List<String> probeArgs)
            throws Exception {
        Path wurzel = MESS.resolve("laeufe").resolve(name);
        loeschen(wurzel);
        Path heim = Files.createDirectories(wurzel.resolve("heim"));
        Path temp = Files.createDirectories(wurzel.resolve("temp"));
        Path arbeit = Files.createDirectories(wurzel.resolve("arbeit"));
        Path bericht = wurzel.resolve("bericht.txt");
        String klassenpfad = String.join(File.pathSeparator, System.getProperty("skillshield.jar"),
                System.getProperty("skillshield.testclasses"), codeOrt(PaketVorab.class),
                codeOrt(Minidokument.class));
        List<String> befehl = new ArrayList<>(List.of(javaHome.resolve("bin").resolve("java.exe").toString(),
                "-Djava.awt.headless=true", "-XX:-UsePerfData", "-XX:+DisableAttachMechanism", "-XX:ErrorFile=NUL",
                "-XX:-CreateCoredumpOnCrash", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Xmx1g",
                "-Djava.io.tmpdir=" + temp, "-Duser.home=" + heim));
        befehl.addAll(jvmOptionen);
        befehl.addAll(List.of("-cp", klassenpfad, PROBE));
        befehl.addAll(probeArgs);
        befehl.add(bericht.toString());
        Path eingabe = Files.writeString(wurzel.resolve("eingabe.txt"), "");
        ProcessBuilder pb = new ProcessBuilder(befehl).directory(arbeit.toFile())
                .redirectInput(ProcessBuilder.Redirect.from(eingabe.toFile()))
                .redirectOutput(wurzel.resolve("aus.txt").toFile())
                .redirectError(wurzel.resolve("fehler.txt").toFile());
        String system = System.getenv("SystemRoot");
        pb.environment().clear();
        pb.environment().put("SystemRoot", system);
        pb.environment().put("PATH", system + "\\System32");
        pb.environment().put("TEMP", temp.toString());
        pb.environment().put("TMP", temp.toString());
        pb.environment().put("USERPROFILE", heim.toString());
        pb.environment().put("LOCALAPPDATA", heim.toString());
        pb.environment().put("APPDATA", heim.toString());
        long t0 = System.nanoTime();
        Process p = pb.start();
        try {
            assertTrue(p.waitFor(ZEITGRENZE, TimeUnit.SECONDS), "Zeitgrenze der zweiten JVM: " + name);
        } finally {
            if (p.isAlive()) {
                p.destroyForcibly();
            }
        }
        long millis = (System.nanoTime() - t0) / 1_000_000L;
        List<String> zeilen = Files.exists(bericht) ? Files.readAllLines(bericht, StandardCharsets.UTF_8) : List.of();
        String fehler = Files.readString(wurzel.resolve("fehler.txt"), StandardCharsets.UTF_8).strip();
        roh("lauf." + name + ".code=" + p.exitValue() + " millis=" + millis + " fehlerausgabe=" + fehler.length()
                + (fehler.isEmpty() ? "" : " erste-zeile=" + fehler.lines().findFirst().orElse("")));
        return new Lauf(p.exitValue(), zeilen, fehler, millis);
    }

    private static String codeOrt(Class<?> klasse) throws Exception {
        return Path.of(klasse.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
    }

    private static List<String> werte(Lauf lauf, String vorsatz) {
        return lauf.bericht().stream().filter(z -> z.startsWith(vorsatz)).map(z -> z.substring(vorsatz.length()))
                .toList();
    }

    private static String wert(Lauf lauf, String vorsatz) {
        List<String> l = werte(lauf, vorsatz);
        return l.isEmpty() ? "fehlt" : l.get(0);
    }

    // ------------------------------------------------------------------------------------------------ 1 Inventar

    @Test
    @Order(1)
    void inventarDerQuelle() throws Exception {
        roh("== 1 Inventar der Quelle");
        standVorher = stand(QUELLE);
        roh("quelle.dateien.oberste-ebene-und-tessdata=" + standVorher.size());
        try (Stream<Path> s = Files.list(QUELLE)) {
            roh("quelle.dll-anzahl=" + s.filter(p -> klein(p.toString()).endsWith(DLL_ENDUNG)).count());
        }
        Path jna = PaketVorab.jnidispatchKopie(MESS.resolve("jna"));
        List<String> jnaTeil = List.of(teil(jna.resolve(JNI), JNI));
        roh("jnidispatch.aus-jar=" + jnaTeil.get(0));
        roh("jnidispatch.am-ort=" + standVorher.get(JNI));
        roh("jnidispatch.gleich=" + jnaTeil.get(0).substring(JNI.length() + 1).equals(standVorher.get(JNI)));
        for (String[] f : FUENF) {
            String ist = f[0].equals(JNI) ? jnaTeil.get(0).substring(JNI.length() + 1) : standVorher.get(f[0]);
            String t2 = ausT2(f[2]);
            roh("abgleich.t2." + f[0] + "=" + (ist.equals(t2) ? "gleich" : "ABWEICHUNG"));
            assertEquals(t2, ist, "Wert aus messung-t2.txt: " + f[0]);
        }
        List<String> teile = new ArrayList<>();
        for (String dll : DLLS) {
            assertTrue(standVorher.containsKey(dll), "DLL fehlt in der Quelle: " + dll);
            teile.add(dll + ";" + standVorher.get(dll));
        }
        teile.add(JNI + ";" + jnaTeil.get(0).substring(JNI.length() + 1));
        teile.add("tessdata/deu.traineddata;" + standVorher.get("tessdata/deu.traineddata"));
        teile.add("tessdata/eng.traineddata;" + standVorher.get("tessdata/eng.traineddata"));
        teile.sort(String.CASE_INSENSITIVE_ORDER);
        soll = teile;
        Files.write(MESS.resolve("texterkennung-soll.txt"), (String.join("\n", soll) + "\n")
                .getBytes(StandardCharsets.UTF_8));
        roh("soll.teile=" + soll.size());
        soll.forEach(z -> roh("soll=" + z));
        standVorher.forEach((k, v) -> roh("quelle.datei=" + k + ";" + v.substring(0, v.indexOf(';'))));
        lizenzNamen();
        versionAusgabe();
        importSuche();
    }

    private static void lizenzNamen() throws IOException {
        try (Stream<Path> s = Files.list(QUELLE)) {
            for (Path p : s.sorted().toList()) {
                String n = p.getFileName().toString();
                String k = n.toLowerCase(Locale.ROOT);
                boolean dok = Files.isDirectory(p) ? k.startsWith("doc")
                        : k.endsWith(".txt") || k.endsWith(".md") || k.endsWith(".html") || k.startsWith("license")
                        || k.startsWith("copying");
                if (dok) {
                    roh("quelle.lizenz-oder-doku=" + n + (Files.isDirectory(p) ? "/" : ""));
                }
            }
        }
        Path doc = QUELLE.resolve("doc");
        if (Files.isDirectory(doc)) {
            try (Stream<Path> s = Files.walk(doc)) {
                s.sorted().forEach(p -> roh("quelle.doc-inhalt=" + doc.relativize(p).toString().replace('\\', '/')));
            }
        }
    }

    private static void versionAusgabe() throws Exception {
        Path aus = MESS.resolve("tesseract-version.txt");
        // Bereinigte Umgebung wie in starte(..): eigenes Heim und Temp, Suchpfad nur System32 (die DLLs liegen neben
        // der exe und werden von dort geladen)
        Path heim = Files.createDirectories(MESS.resolve("laeufe").resolve("version").resolve("heim"));
        Path temp = Files.createDirectories(MESS.resolve("laeufe").resolve("version").resolve("temp"));
        ProcessBuilder pb = new ProcessBuilder(QUELLE.resolve("tesseract.exe").toString(), "--version")
                .directory(MESS.toFile()).redirectErrorStream(true).redirectOutput(aus.toFile())
                .redirectInput(ProcessBuilder.Redirect.from(Files.writeString(MESS.resolve("leer.txt"), "").toFile()));
        String system = System.getenv("SystemRoot");
        pb.environment().clear();
        pb.environment().put("SystemRoot", system);
        pb.environment().put("PATH", system + "\\System32");
        pb.environment().put("TEMP", temp.toString());
        pb.environment().put("TMP", temp.toString());
        pb.environment().put("USERPROFILE", heim.toString());
        pb.environment().put("LOCALAPPDATA", heim.toString());
        pb.environment().put("APPDATA", heim.toString());
        Process p = pb.start();
        try {
            assertTrue(p.waitFor(60, TimeUnit.SECONDS), "tesseract --version");
        } finally {
            if (p.isAlive()) {
                p.destroyForcibly();
            }
        }
        roh("tesseract.version.code=" + p.exitValue());
        Files.readAllLines(aus, StandardCharsets.ISO_8859_1).forEach(z -> roh("tesseract.version=" + z.strip()));
    }

    private static void importSuche() throws Exception {
        List<String> marken = List.of("vcruntime", "msvcp", "concrt", "api-ms-win-crt", "ucrtbase", "msvcrt.dll",
                "ws2_32");
        for (String dll : DLLS) {
            String text = new String(Files.readAllBytes(QUELLE.resolve(dll)), StandardCharsets.ISO_8859_1)
                    .toLowerCase(Locale.ROOT);
            List<String> treffer = marken.stream().filter(text::contains).toList();
            roh("zeichenfolgen." + dll + "=" + (treffer.isEmpty() ? "-" : String.join(",", treffer)));
        }
    }

    // ------------------------------------------------------------------------------------------------ 2 alter Ort

    private static Path bilderSchreiben() throws IOException {
        Path ordner = MESS.resolve("bilder");
        loeschen(ordner);
        Files.createDirectories(ordner);
        int i = 0;
        for (PaketVorab.Bild b : PaketVorab.bilder()) {
            boolean png = b.bytes().length > 0 && (b.bytes()[0] & 0xFF) == 0x89;
            String name = String.format(Locale.ROOT, "%03d-%s.%s", i++, b.name().replaceAll("[^A-Za-z0-9._-]", "_"),
                    png ? "png" : "jpg");
            Files.write(ordner.resolve(name), b.bytes());
        }
        return ordner;
    }

    /** Die DLLs aus dem Ordner der Quelle (oder der Kopie) im Lauf, ohne jnidispatch. */
    private static List<String> geladeneDlls(Lauf lauf, Path ordner) {
        return werte(lauf, "modul=").stream().filter(m -> unter(m, ordner))
                .map(m -> m.substring(m.lastIndexOf('\\') + 1)).filter(n -> !n.equalsIgnoreCase(JNI))
                .sorted(String.CASE_INSENSITIVE_ORDER).distinct().toList();
    }

    private static void modulPruefung(String name, Lauf lauf, Path ordner, Path javaHome) {
        Path system = Path.of(System.getenv("SystemRoot"));
        List<String> fremd = new ArrayList<>();
        List<String> vcSystem = new ArrayList<>();
        for (String m : werte(lauf, "modul=")) {
            String n = klein(m.substring(m.lastIndexOf('\\') + 1));
            if (unter(m, system) && n.matches("(vcruntime|msvcp|concrt)\\d.*")) {
                vcSystem.add(m.substring(m.lastIndexOf('\\') + 1));
            }
            if (!unter(m, ordner) && !unter(m, javaHome) && !unter(m, system)) {
                fremd.add(m.substring(m.lastIndexOf('\\') + 1));
            }
        }
        roh("module." + name + ".anzahl=" + werte(lauf, "modul=").size());
        roh("module." + name + ".fremd=" + fremd);
        roh("module." + name + ".vcruntime-aus-system32=" + vcSystem);
        roh("module." + name + ".aus-tesseract-quelle="
                + (ordner.equals(QUELLE) ? "(Quelle selbst)" : werte(lauf, "modul=").stream()
                .anyMatch(m -> unter(m, QUELLE))));
        List<String> dlls = geladeneDlls(lauf, ordner);
        roh("module." + name + ".dlls-aus-ort=" + dlls.size() + " " + dlls);
    }

    @Test
    @Order(2)
    void alterOrt() throws Exception {
        roh("== 2 Standardweg am alten Ort (zwei Laeufe)");
        bilderOrdner = bilderSchreiben();
        roh("bilder.anzahl=" + anzahl(bilderOrdner));
        Path javaHome = Path.of(System.getProperty("java.home"));
        Lauf a = starte(javaHome, "alt-1", List.of("bilder", "standard", "-", bilderOrdner.toString()));
        Lauf b = starte(javaHome, "alt-2", List.of("bilder", "standard", "-", bilderOrdner.toString()));
        assertEquals(0, a.code(), "alt-1 Rueckgabewert: " + a.fehler());
        assertEquals(0, b.code(), "alt-2 Rueckgabewert: " + b.fehler());
        List<String> l1 = werte(a, "bild=");
        List<String> l2 = werte(b, "bild=");
        roh("alt.wiederholbar=" + l1.equals(l2));
        roh("alt.abgelehnt=" + l1.stream().filter(z -> z.contains(";M-")).count() + " von " + l1.size());
        l1.stream().filter(z -> z.contains(";M-")).forEach(z -> roh("alt.abgelehnt.bild=" + z));
        roh("alt.millis-erstes=" + wert(a, "millis.erstes=") + "," + wert(b, "millis.erstes="));
        roh("alt.millis-gesamt=" + wert(a, "millis.gesamt=") + "," + wert(b, "millis.gesamt="));
        altZeilen = l1;
        altLauf = a;
        Files.write(MESS.resolve("texterkennung-alt.txt"), (String.join("\n", l1) + "\n")
                .getBytes(StandardCharsets.UTF_8));
        modulPruefung("alt", a, QUELLE, javaHome);
        List<String> dlls = geladeneDlls(a, QUELLE);
        List<String> erwartet = new ArrayList<>(DLLS);
        erwartet.sort(String.CASE_INSENSITIVE_ORDER);
        roh("alt.dll-liste-gleich-26=" + dlls.equals(erwartet));
        if (!dlls.equals(erwartet)) {
            roh("alt.dll-liste-ist=" + dlls);
        }
        assertTrue(l1.stream().anyMatch(z -> !z.contains(";M-")), "keine Erkennung am alten Ort moeglich");
    }

    // ------------------------------------------------------------------------------------------------ 3 neuer Ort

    @Test
    @Order(3)
    void neuerOrtMitUmlautenUndKlammern() throws Exception {
        neuerOrt = ortMessen("neu", ORDNERNAME);
    }

    @Test
    @Order(4)
    void neuerOrtNurMitKlammern() throws Exception {
        ortMessen("ascii", ORDNER_ASCII);
    }

    /** Kopiert die 29 Teile in {@code target/messung/<name>/texterkennung} und misst dort (zwei Laeufe, tief). */
    private static Path ortMessen(String kennung, String name) throws Exception {
        roh("== 3 Kopie nach target/messung/" + name + "/texterkennung (" + kennung + ")");
        loeschen(MESS.resolve(name));
        Path ort = Files.createDirectories(MESS.resolve(name).resolve("texterkennung"));
        Path tessdata = Files.createDirectories(ort.resolve("tessdata"));
        for (String dll : DLLS) {
            Files.copy(QUELLE.resolve(dll), ort.resolve(dll));
        }
        Files.copy(MESS.resolve("jna").resolve(JNI), ort.resolve(JNI));
        for (String m : List.of("deu.traineddata", "eng.traineddata")) {
            Files.copy(QUELLE.resolve("tessdata").resolve(m), tessdata.resolve(m));
        }
        List<String> kopie = new ArrayList<>();
        for (String z : soll) {
            String rel = z.substring(0, z.indexOf(';'));
            kopie.add(teil(ort.resolve(rel), rel));
        }
        roh(kennung + ".kopie.gleich-soll=" + kopie.equals(soll));
        assertEquals(soll, kopie, "Kopie gleich Soll-Liste");
        roh(kennung + ".kopie.dateien=" + anzahl(ort) + " groesse=" + mib(groesse(ort)) + " bytes=" + groesse(ort));
        Path javaHome = Path.of(System.getProperty("java.home"));
        List<String> args = List.of("bilder", "ort", ort.toString(), bilderOrdner.toString());
        Lauf a = starte(javaHome, kennung + "-1", args);
        Lauf b = starte(javaHome, kennung + "-2", args);
        roh(kennung + ".code=" + a.code() + "," + b.code());
        if (a.code() == 0 && b.code() == 0) {
            vergleichMitAlt(kennung, a, b, ort, javaHome);
        } else {
            roh("HALT." + kennung + ": Standardweg an diesem Ort liefert Code " + a.code());
        }
        tief(javaHome, kennung, ort, "utf8");
        tief(javaHome, kennung, ort, "ansi");
        return ort;
    }

    private static void vergleichMitAlt(String kennung, Lauf a, Lauf b, Path ort, Path javaHome) {
        List<String> l1 = werte(a, "bild=");
        roh(kennung + ".wiederholbar=" + l1.equals(werte(b, "bild=")));
        roh(kennung + ".gleich-alt=" + l1.equals(altZeilen));
        long abweichend = 0;
        for (int i = 0; i < l1.size() && i < altZeilen.size(); i++) {
            if (!l1.get(i).equals(altZeilen.get(i))) {
                abweichend++;
            }
        }
        roh(kennung + ".abweichend=" + abweichend + " von " + l1.size());
        roh(kennung + ".abgelehnt=" + l1.stream().filter(z -> z.contains(";M-")).count());
        l1.stream().filter(z -> z.contains(";M-")).limit(3).forEach(z -> roh(kennung + ".abgelehnt.bild=" + z));
        roh(kennung + ".millis-erstes=" + wert(a, "millis.erstes=") + "," + wert(b, "millis.erstes="));
        roh(kennung + ".millis-gesamt=" + wert(a, "millis.gesamt=") + "," + wert(b, "millis.gesamt="));
        modulPruefung(kennung, a, ort, javaHome);
        roh(kennung + ".dll-liste-gleich-alt=" + geladeneDlls(a, ort).equals(geladeneDlls(altLauf, QUELLE)));
        roh(kennung + ".jnidispatch-aus-kopie=" + werte(a, "modul=").stream()
                .anyMatch(m -> unter(m, ort) && m.toLowerCase(Locale.ROOT).endsWith(JNI)));
    }

    private static void tief(Path javaHome, String kennung, Path ort, String art) throws Exception {
        Lauf l = starte(javaHome, "tief-" + kennung + "-" + art, List.of("tief", ort.toString(), art));
        roh("tief." + kennung + "." + art + ".code=" + l.code());
        for (String k : List.of("kodierung=", "darstellbar=", "version=", "init=", "erkennen=", "text=")) {
            roh("tief." + kennung + "." + art + "." + k + wert(l, k));
        }
    }

    // ------------------------------------------------------------------------------------------------ 4 Laufzeit

    @Test
    @Order(5)
    void laufzeit() throws Exception {
        roh("== 4 Laufzeit (jlink)");
        Path bild = MESS.resolve("laufzeit");
        loeschen(bild);
        Path jmods = Path.of(System.getProperty("java.home"), "jmods");
        roh("jdk.version=" + System.getProperty("java.runtime.version") + " jmods=" + Files.isDirectory(jmods));
        assumeTrue(ToolProvider.findFirst("jlink").isPresent() && Files.isDirectory(jmods), "jlink oder jmods fehlen");
        long t0 = System.nanoTime();
        jlink(bild, true);
        roh("jlink.millis=" + (System.nanoTime() - t0) / 1_000_000L);
        keytoolVergleich(bild);
        roh("laufzeit.groesse=" + mib(groesse(bild)) + " bytes=" + groesse(bild) + " dateien=" + anzahl(bild));
        try (Stream<Path> s = Files.list(bild.resolve("bin"))) {
            s.sorted().forEach(p -> roh("laufzeit.bin=" + p.getFileName() + ";" + p.toFile().length()));
        }
        roh("laufzeit.keytool=" + Files.exists(bild.resolve("bin").resolve("keytool.exe")));
        try (Stream<Path> s = Files.walk(bild)) {
            s.filter(p -> klein(p.getFileName().toString()).matches("(vcruntime|msvcp|concrt).*\\.dll"))
                    .forEach(p -> roh("laufzeit.vc-dll=" + bild.relativize(p) + ";" + p.toFile().length()));
        }
        try (Stream<Path> s = Files.list(bild.resolve("legal"))) {
            roh("laufzeit.legal=" + s.map(p -> p.getFileName().toString()).sorted().toList());
        }
        Files.readAllLines(bild.resolve("release")).stream().filter(z -> z.startsWith("JAVA_RUNTIME_VERSION")
                || z.startsWith("MODULES") || z.startsWith("IMPLEMENTOR")).forEach(z -> roh("laufzeit.release." + z));
        roh("laufzeit.jmods-im-bild=" + Files.exists(bild.resolve("jmods")));
        jdeps();
        probeMitBild(bild);
    }

    private static void jlink(Path ziel, boolean ohneKeytool) {
        Path jmods = Path.of(System.getProperty("java.home"), "jmods");
        List<String> a = new ArrayList<>(List.of("--module-path", jmods.toString(), "--add-modules",
                String.join(",", MODULE), "--include-locales=de,en", "--strip-debug", "--no-header-files",
                "--no-man-pages"));
        if (ohneKeytool) {
            a.add("--exclude-files=**keytool.exe");
        }
        a.addAll(List.of("--output", ziel.toString()));
        StringWriter ausgabe = new StringWriter();
        int code;
        try (PrintWriter w = new PrintWriter(ausgabe)) {
            code = ToolProvider.findFirst("jlink").orElseThrow().run(w, w, a.toArray(String[]::new));
        }
        roh("jlink.code=" + code + (ohneKeytool ? " mit-ausschluss" : " ohne-ausschluss"));
        assertEquals(0, code, "jlink: " + ausgabe);
    }

    /** V-4: Ein zweites Bild ohne die Ausschluss-Option; verglichen werden Dateinamen und Groessen. */
    private static void keytoolVergleich(Path mit) throws IOException {
        Path ohne = MESS.resolve("laufzeit-ohne-ausschluss");
        loeschen(ohne);
        jlink(ohne, false);
        Map<String, Long> a = dateien(mit);
        Map<String, Long> b = dateien(ohne);
        List<String> nurOhne = b.keySet().stream().filter(k -> !a.containsKey(k)).toList();
        List<String> nurMit = a.keySet().stream().filter(k -> !b.containsKey(k)).toList();
        List<String> andere = a.keySet().stream().filter(k -> b.containsKey(k) && !a.get(k).equals(b.get(k)))
                .toList();
        roh("v4.nur-im-bild-ohne-ausschluss=" + nurOhne);
        roh("v4.nur-im-bild-mit-ausschluss=" + nurMit);
        roh("v4.andere-groesse=" + andere);
        roh("v4.groesse-ohne-ausschluss=" + mib(groesse(ohne)) + " dateien=" + anzahl(ohne));
        loeschen(ohne);
    }

    private static Map<String, Long> dateien(Path wurzel) throws IOException {
        Map<String, Long> m = new TreeMap<>();
        try (Stream<Path> s = Files.walk(wurzel)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                m.put(wurzel.relativize(p).toString().replace('\\', '/'), Files.size(p));
            }
        }
        return m;
    }

    private static void jdeps() {
        StringWriter aus = new StringWriter();
        int code;
        try (PrintWriter w = new PrintWriter(aus)) {
            code = ToolProvider.findFirst("jdeps").orElseThrow().run(w, w, "--multi-release", "21",
                    "--ignore-missing-deps", "--print-module-deps", System.getProperty("skillshield.jar"));
        }
        roh("jdeps.code=" + code + " module=" + aus.toString().strip());
    }

    private static void probeMitBild(Path bild) throws Exception {
        Path dok = MESS.resolve("dokumente");
        loeschen(dok);
        Files.createDirectories(dok);
        Files.write(dok.resolve("probe.pdf"), PdfBaukasten.einfach("Der Server meldet ein Zertifikat"));
        Files.write(dok.resolve("probe.docx"), Minidokument.docx("Der Server meldet ein Zertifikat"));
        Files.write(dok.resolve("probe.xlsx"), Minidokument.xlsx("Der Server meldet ein Zertifikat"));
        Files.writeString(dok.resolve("probe.txt"), "Der Server meldet ein Zertifikat\n", StandardCharsets.UTF_8);
        // JNA liest nur fuer die Modulliste der Probe jnidispatch.dll aus der Kopie, nicht aus dem Bild
        List<String> jna = List.of("-Djna.boot.library.path=" + MESS.resolve("jna"), "-Djna.nosys=true",
                "-Djna.noclasspath=true", "-Djna.nounpack=true");
        Lauf l = starte(bild, "laufzeit", jna, List.of("laufzeit", dok.toString()));
        roh("probe.code=" + l.code());
        for (String z : l.bericht()) {
            if (!z.startsWith("modul=")) {
                roh("probe." + z);
            }
        }
        modulPruefung("laufzeit", l, bild, bild);
    }

    // ------------------------------------------------------------------------------------------------ 5 Groesse, ZIP

    @Test
    @Order(6)
    void groesseUndDauer() throws Exception {
        roh("== 5 Groesse und Dauer");
        Path paket = Path.of(System.getProperty("skillshield.paket"));
        Path quelle = MESS.resolve("zipquelle");
        loeschen(quelle);
        Path stamm = Files.createDirectories(quelle.resolve("SkillShield"));
        long t0 = System.nanoTime();
        kopiereBaum(paket, stamm);
        kopiereBaum(MESS.resolve("laufzeit"), stamm.resolve("laufzeit"));
        kopiereBaum(neuerOrt, stamm.resolve("texterkennung"));
        roh("kopie.millis=" + (System.nanoTime() - t0) / 1_000_000L);
        roh("paket.alt.groesse=" + mib(groesse(paket)) + " dateien=" + anzahl(paket));
        roh("paket.laufzeit.groesse=" + mib(groesse(MESS.resolve("laufzeit"))));
        roh("paket.texterkennung.groesse=" + mib(groesse(neuerOrt)));
        roh("ordner.gesamt=" + mib(groesse(stamm)) + " bytes=" + groesse(stamm) + " dateien=" + anzahl(stamm));
        int laengster = 0;
        try (Stream<Path> s = Files.walk(stamm)) {
            for (Path p : s.toList()) {
                laengster = Math.max(laengster, ("SkillShield/" + stamm.relativize(p).toString().replace('\\', '/'))
                        .length());
            }
        }
        roh("pfad.laengster-relativ=" + laengster);
        Path zip = MESS.resolve("SkillShield-messung.zip");
        Files.deleteIfExists(zip);
        t0 = System.nanoTime();
        try (OutputStream o = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(o)) {
            try (Stream<Path> s = Files.walk(stamm)) {
                for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                    z.putNextEntry(new ZipEntry("SkillShield/" + stamm.relativize(p).toString().replace('\\', '/')));
                    Files.copy(p, z);
                    z.closeEntry();
                }
            }
        }
        roh("zip.bau-millis=" + (System.nanoTime() - t0) / 1_000_000L);
        roh("zip.groesse=" + mib(Files.size(zip)) + " bytes=" + Files.size(zip));
        Path entpackt = MESS.resolve("zip-entpackt");
        loeschen(entpackt);
        Path ziel = Files.createDirectories(entpackt.resolve(ORDNERNAME));
        t0 = System.nanoTime();
        try (InputStream in = Files.newInputStream(zip); ZipInputStream z = new ZipInputStream(in)) {
            for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
                Path p = ziel.resolve(e.getName()).normalize();
                assertTrue(p.startsWith(ziel), "Eintrag ausserhalb des Ziels");
                if (!e.isDirectory()) {
                    Files.createDirectories(p.getParent());
                    Files.copy(z, p);
                }
            }
        }
        roh("zip.entpack-millis=" + (System.nanoTime() - t0) / 1_000_000L);
        Path wurzel = ziel.resolve("SkillShield");
        roh("zip.entpackt.gleich-groesse-und-zahl=" + (groesse(wurzel) == groesse(stamm)
                && anzahl(wurzel) == anzahl(stamm)));
        loeschen(entpackt);
        loeschen(quelle);
    }

    // ------------------------------------------------------------------------------------------------ 6 Quelle

    @Test
    @Order(7)
    void quelleUnveraendert() throws Exception {
        roh("== 6 Quelle nach dem Lauf");
        Map<String, String> nachher = stand(QUELLE);
        roh("quelle.unveraendert=" + nachher.equals(standVorher) + " dateien=" + nachher.size());
        assertEquals(standVorher, nachher, "Quelle der Texterkennung veraendert");
    }
}
