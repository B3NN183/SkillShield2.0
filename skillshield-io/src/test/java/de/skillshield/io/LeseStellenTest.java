package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Quelltext-Waechter der Lesestelle (profil-grundlage T-7; AK-53, AK-57): Im Produktivcode aller fuenf Module darf
 * nur {@code ProfilDatei.java} Dateien oeffnen oder Ressourcen lesen; dort sind ausserdem Schreiben, Netzwerk (ausser
 * dem Datentyp {@code java.net.URI}), Arbeitsverzeichnis, Umgebungsvariablen und Systemeigenschaften verboten, und
 * von {@code Files} sind nur {@code readAttributes} und {@code newInputStream} erlaubt, ohne Linkverfolgung.
 *
 * <p>Fuer alle Quellen von skillshield-io gelten ausserdem die allgemeinen Verbote (Netz ausser {@code java.net.URI},
 * Prozesse, Konsole, Umgebungsvariablen, Systemeigenschaften, {@code Desktop}). Der Plan nannte {@code Scanner(} als
 * reinen Teilstring; das traefe {@code KvNumberScanner(} und Prosa wie "Scanner (Teil 1a)". Deshalb sucht der Test
 * {@code new Scanner(}, {@code java.util.Scanner} und {@code Scanner::new}; die Abdeckung ist gleich.
 *
 * <p>Geprueft wird jedes Vorkommen als Teilstring mit Wortgrenze davor, auch in Kommentaren (konservativ). Vor dem
 * Abgleich werden Unicode-Escapes aufgeloest und Leerraum um Punkt und {@code ::} sowie vor {@code (} entfernt. Der
 * Test ist ein Sicherheitsnetz gegen Versehen, kein Beweis: Reflection mit zusammengesetzten Zeichenketten und Aufrufe
 * ueber Hilfsklassen fremder Bibliotheken erkennt er nicht; dafuer gilt die Review-Pflicht. Die Selbsttests zeigen,
 * dass die Suche anschlaegt und nicht zu breit ist.
 */
class LeseStellenTest {

    private static final List<String> MODULE = List.of("core", "io", "vault", "ui", "app");
    private static final String LESESTELLE = "ProfilDatei.java";
    private static final Path LESESTELLE_PFAD = Path.of("src", "main", "java", "de", "skillshield", "io",
            LESESTELLE);

    /** Lese- und Datei-APIs: ausserhalb der Lesestelle verboten. */
    static final List<String> LESE_APIS = List.of("Files.", "FileInputStream", "FileReader", "RandomAccessFile",
            "newByteChannel", "FileChannel", "new Scanner(", "java.util.Scanner", "Scanner::new",
            "getResource", "getSystemResource", "ResourceBundle", "openStream", "openConnection",
            "ImageIO.read", "createImageInputStream", "getImage", "createImage(", "new ImageIcon(", "setPage(",
            "ZipFile", "JarFile", "java.nio.file", "java.io.File", "new File(", "FileSystems", "Paths.",
            "Path.of", "newBufferedReader", "readAllBytes", "readString", "readAllLines");

    /** Davon darf die Lesestelle selbst nur benutzen: den Pfad-Typ und {@code Files} (dort eigens eingeengt). */
    static final Set<String> IN_LESESTELLE_ERLAUBT = Set.of("Files.", "java.nio.file", "Path.of");

    /** Zusaetzlich verboten in der Lesestelle selbst: Schreiben, Ort aus der Umgebung, Systemzugriff. */
    static final List<String> NUR_LESEN_VERBOTEN = List.of("newOutputStream", "FileOutputStream", "FileWriter",
            "PrintWriter", "BufferedWriter", "deleteIfExists", "renameTo", "setLastModified", "createNewFile",
            "user.dir", "System.", "import static", "Class.forName", "getDeclared");

    /** Verboten in allen Quellen von skillshield-io (Netz, Prozesse, Konsole, Umgebung); Netz zusaetzlich per Regex. */
    static final List<String> IO_VERBOTEN = List.of("Socket", "URLConnection", "HttpClient", "InetAddress",
            "ProcessBuilder", "Runtime.getRuntime", ".exec(", "System.out", "System.err", "getenv", "getProperty",
            "Desktop", "javax.net.", "java.nio.channels", "java.rmi");

    private static final Set<String> ERLAUBTE_FILES = Set.of("readAttributes", "newInputStream");

    private static final Pattern UNICODE_ESCAPE = Pattern.compile("\\\\u+([0-9a-fA-F]{4})");
    private static final Pattern FILES_AUFRUF = Pattern.compile("(?<![\\p{L}\\p{N}_$])Files\\.(\\w+)");
    private static final Pattern OEFFNUNGSART = Pattern.compile("StandardOpenOption\\.(\\w+)");
    private static final Pattern NETZ = Pattern.compile("java\\.net\\.(\\*|\\w+)");

    // ------------------------------------------------------------------ Suche

    /** Loest Unicode-Escapes auf und entfernt Leerraum um Punkt und Methodenverweis sowie vor einer Klammer. */
    static String normalisiert(String text) {
        String t = UNICODE_ESCAPE.matcher(text).replaceAll(
                m -> Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        t = t.replaceAll("\\s+", " ");
        t = t.replaceAll("\\s*\\.\\s*", ".");
        t = t.replaceAll("\\s*::\\s*", "::");
        return t.replaceAll("\\s+\\(", "(");
    }

    /** Anzahl der Vorkommen der Zeichenfolge mit Wortgrenze davor (kein Bezeichnerzeichen unmittelbar davor). */
    static int vorkommen(String text, String api) {
        String t = normalisiert(text);
        int anzahl = 0;
        // Wortgrenze nur, wenn das Muster selbst mit einem Bezeichnerzeichen beginnt (nicht bei fuehrendem Punkt).
        boolean wortgrenze = !api.isEmpty() && Character.isJavaIdentifierPart(api.charAt(0));
        for (int i = t.indexOf(api); i >= 0; i = t.indexOf(api, i + 1)) {
            if (!wortgrenze || i == 0 || !Character.isJavaIdentifierPart(t.charAt(i - 1))) {
                anzahl++;
            }
        }
        return anzahl;
    }

    static List<String> treffer(String text, List<String> apis) {
        List<String> gefunden = new ArrayList<>();
        for (String api : apis) {
            if (vorkommen(text, api) > 0) {
                gefunden.add(api);
            }
        }
        return gefunden;
    }

    /** Verstoesse gegen die allgemeinen Verbote fuer jede Quelle von skillshield-io (auch Netz ausser URI). */
    static List<String> verstoesseImIo(String text) {
        List<String> verstoesse = new ArrayList<>(treffer(text, IO_VERBOTEN));
        Matcher netz = NETZ.matcher(normalisiert(text));
        while (netz.find()) {
            if (!"URI".equals(netz.group(1))) {
                verstoesse.add("java.net." + netz.group(1));
            }
        }
        return verstoesse;
    }

    /** Verstoesse gegen die zusaetzlichen Regeln der Lesestelle (zusaetzlich zu {@link #verstoesseImIo}). */
    static List<String> verstoesseDerLesestelle(String text) {
        List<String> verstoesse = new ArrayList<>(verstoesseImIo(text));
        verstoesse.addAll(treffer(text, NUR_LESEN_VERBOTEN));
        List<String> lesen = new ArrayList<>(LESE_APIS);
        lesen.removeAll(IN_LESESTELLE_ERLAUBT);
        verstoesse.addAll(treffer(text, lesen));
        String t = normalisiert(text);
        Matcher files = FILES_AUFRUF.matcher(t);
        while (files.find()) {
            if (!ERLAUBTE_FILES.contains(files.group(1))) {
                verstoesse.add("Files." + files.group(1));
            }
        }
        Matcher art = OEFFNUNGSART.matcher(t);
        while (art.find()) {
            if (!"READ".equals(art.group(1))) {
                verstoesse.add("StandardOpenOption." + art.group(1));
            }
        }
        return verstoesse;
    }

    // ------------------------------------------------------------------ Quellen

    private static Path quelle(String modul) {
        return Path.of("..", "skillshield-" + modul, "src", "main", "java");
    }

    private static List<Path> javaDateien(String modul) throws IOException {
        Path wurzel = quelle(modul);
        assertTrue(Files.isDirectory(wurzel), "Quellordner fehlt: " + modul);
        try (Stream<Path> s = Files.walk(wurzel)) {
            return s.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static String text(Path datei) throws IOException {
        return Files.readString(datei, StandardCharsets.UTF_8);
    }

    private static boolean istLesestelle(String modul, Path datei) {
        return "io".equals(modul) && datei.getFileName().toString().equals(LESESTELLE);
    }

    // ------------------------------------------------------------------ der Wachtest

    @Test
    void nurDieLesestelleOeffnetDateienOderLiestRessourcen_inAllenFuenfModulen() throws IOException {
        int dateien = 0;
        List<String> verstoesse = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                dateien++;
                if (!istLesestelle(modul, datei)) {
                    for (String api : treffer(text(datei), LESE_APIS)) {
                        verstoesse.add(modul + "/" + datei.getFileName() + ": " + api);
                    }
                }
            }
        }
        assertTrue(dateien > 100, "es wurden Quelldateien gefunden: " + dateien);
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void alleQuellenVonIoHabenKeinNetzKeinenProzessKeineKonsoleKeineUmgebung() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        List<Path> dateien = javaDateien("io");
        for (Path datei : dateien) {
            for (String v : verstoesseImIo(text(datei))) {
                verstoesse.add(datei.getFileName() + ": " + v);
            }
        }
        assertTrue(!dateien.isEmpty());
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void selbsttest_dieAllgemeinenVerboteImIoSchlagenAn() {
        assertEquals(List.of("ProcessBuilder"), verstoesseImIo("new ProcessBuilder(x)"));
        assertEquals(List.of("Runtime.getRuntime", ".exec("), verstoesseImIo("Runtime.getRuntime().exec(x)"));
        assertEquals(List.of("System.out"), verstoesseImIo("System . out.println(1)"));
        assertEquals(List.of("Desktop"), verstoesseImIo("Desktop.getDesktop()"));
        assertEquals(List.of("java.net.http"), verstoesseImIo("import java.net.http;"));
        assertEquals(List.of("java.net.URL"), verstoesseImIo("new java.net.URL(s)"));
        assertEquals(List.of(), verstoesseImIo("import java.net.URI; URI u; // harmlos"));
        assertEquals(List.of("getenv"), verstoesseImIo("x.getenv()"));
    }

    @Test
    void selbsttest_musterMitFuehrendemPunktGreifen_auchNachBezeichner() {
        assertEquals(List.of(".exec("), verstoesseImIo("meinRuntime.exec(cmd)"));
        assertEquals(List.of(".exec("), verstoesseImIo("proc . exec (cmd)"));
        assertEquals(1, vorkommen("a.exec(x)", ".exec("));
        // bestehende Ausnahme: Muster mit Bezeichneranfang behalten die Wortgrenze davor
        assertEquals(0, vorkommen("MyFiles.lines()", "Files."));
        assertEquals(List.of(), verstoesseImIo("Dieser Text erwaehnt exec ohne Klammer"));
    }

    @Test
    void selbsttest_dieErgaenztenNetzVerboteSchlagenAn() {
        assertEquals(List.of("javax.net."), verstoesseImIo("import javax.net.ssl.SSLContext;"));
        assertEquals(List.of("java.nio.channels"), verstoesseImIo("import java.nio.channels.Channels;"));
        assertEquals(List.of("java.rmi"), verstoesseImIo("import java.rmi.Remote;"));
    }

    @Test
    void selbsttest_dieNeuenLeseApisSchlagenAn() {
        for (String api : List.of("ClassLoader.getSystemResource(x)", "ResourceBundle.getBundle(x)",
                "url.openStream()", "url.openConnection()", "Toolkit.getDefaultToolkit().getImage(x)",
                "tk.createImage(x)", "new ImageIcon(x)", "pane.setPage(u)", "ImageIO.createImageInputStream(f)",
                "list.map(Scanner::new)")) {
            assertFalse(treffer(api, LESE_APIS).isEmpty(), api);
        }
        assertEquals(List.of(), verstoesseDerLesestelle("Path.of(u); Files.readAttributes(p, A.class);"));
    }

    @Test
    void dieLesestelleStehtImModulIoUndEsGibtSieGenauEinmal() throws IOException {
        assertTrue(Files.isRegularFile(LESESTELLE_PFAD), "ProfilDatei.java fehlt");
        int anzahl = 0;
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                if (datei.getFileName().toString().equals(LESESTELLE)) {
                    anzahl++;
                    assertTrue(istLesestelle(modul, datei), "ProfilDatei.java in einem anderen Modul");
                }
            }
        }
        assertEquals(1, anzahl);
    }

    @Test
    void dieLesestelleKenntNurLesen_keinNetz_keinOrtAusDerUmgebung() throws IOException {
        String quelltext = text(LESESTELLE_PFAD);

        assertEquals(List.of(), verstoesseDerLesestelle(quelltext));
        assertTrue(vorkommen(quelltext, "Files.readAttributes") == 1, "genau eine Pruefung");
        assertTrue(vorkommen(quelltext, "Files.newInputStream") == 1, "genau ein Oeffnen");
        assertTrue(vorkommen(quelltext, "LinkOption.NOFOLLOW_LINKS") >= 2, "beide ohne Linkverfolgung");
        assertTrue(vorkommen(quelltext, "StandardOpenOption.READ") == 1, "nur Lesen");
        assertTrue(vorkommen(quelltext, "readNBytes(MAX_LESEN)") == 1, "begrenztes Lesen");
        assertTrue(vorkommen(quelltext, "getCodeSource()") >= 1, "der Ort kommt aus dem Code-Ort");
    }

    @Test
    void keinProduktivcodeAusserDerLesestelleRuftDieOrdnerVarianteAuf() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                if (!istLesestelle(modul, datei) && vorkommen(text(datei), "ProfilDatei.laden(") > 0) {
                    verstoesse.add(modul + "/" + datei.getFileName());
                }
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void nurDieAppLaedtDasProfil_ueberDenAnkerUndNurEinmal() throws IOException {
        List<String> aufrufer = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                if (!istLesestelle(modul, datei)
                        && vorkommen(text(datei), "ProfilDatei.ladenAmAnwendungsort(") > 0) {
                    aufrufer.add(modul + "/" + datei.getFileName());
                }
            }
        }
        assertEquals(List.of("app/SkillShieldApp.java"), aufrufer);
    }

    // ------------------------------------------------------------------ Selbsttests der Suche

    @Test
    void selbsttest_dieSucheSchlaegtAn_auchBeiLeerraumEscapeUndKommentar() {
        assertEquals(List.of("Files.", "readAllBytes"), treffer("byte[] b = Files.readAllBytes(p);", LESE_APIS));
        assertEquals(List.of("Files."), treffer("Files . newInputStream (p)", List.of("Files.")));
        assertEquals(List.of("Files."), treffer("Fil" + "\\" + "u0065s.lines(p)", List.of("Files.")));
        assertEquals(List.of("Files."), treffer("Files\n   .lines(p)", List.of("Files.")));
        assertEquals(List.of("Files."), treffer("// Files.lines(p) steht nur im Kommentar", List.of("Files.")));
        assertEquals(List.of("getResource"), treffer("Foo.class.getResourceAsStream(\"x\")", LESE_APIS));
        assertEquals(List.of("new Scanner("), treffer("new  Scanner (System.in)", List.of("new Scanner(")));
        assertEquals(List.of("java.util.Scanner"), treffer("new java.util.Scanner(x)", LESE_APIS));
        assertEquals(List.of("java.nio.file"), treffer("import java.nio.file.Path;", List.of("java.nio.file")));
    }

    @Test
    void selbsttest_dieSucheIstNichtZuBreit_aehnlicheNamenSindKeinTreffer() {
        assertEquals(List.of(), treffer("new KvNumberScanner(); new TextScanner(x); new ProfilScanner(a, b)",
                LESE_APIS));
        assertEquals(List.of(), treffer("MyFiles.lines(); ProfilFiles.x(); getResources", List.of("Files.")));
        assertEquals(List.of(), treffer("Dateien. Danach", List.of("Files.")));
        assertEquals(List.of(), treffer("Dieser Scanner (Teil 1a) findet nichts", LESE_APIS));
        assertEquals(List.of(), treffer("ProfilDatei.ladenAmAnwendungsort(x)", List.of("ProfilDatei.laden(")));
        assertEquals(1, vorkommen("a ProfilDatei.laden(x)", "ProfilDatei.laden("));
    }

    @Test
    void selbsttest_dieRegelnDerLesestelleSchlagenAn() {
        assertEquals(List.of("Files.write"), verstoesseDerLesestelle("Files.write(p, b);"));
        assertEquals(List.of("Files.delete"), verstoesseDerLesestelle("Files . delete(p);"));
        assertEquals(List.of("readString", "Files.readString"), verstoesseDerLesestelle("Files.readString(p);"));
        assertEquals(List.of(), verstoesseDerLesestelle("Files.readAttributes(p); Files.newInputStream(p);"));
        assertEquals(List.of("StandardOpenOption.APPEND"), verstoesseDerLesestelle("StandardOpenOption.APPEND"));
        assertEquals(List.of(), verstoesseDerLesestelle("StandardOpenOption.READ"));
        assertEquals(List.of("java.net.URL"), verstoesseDerLesestelle("java.net.URL u;"));
        assertEquals(List.of("java.net.*"), verstoesseDerLesestelle("import java.net.*;"));
        assertEquals(List.of(), verstoesseDerLesestelle("import java.net.URI;"));
        assertEquals(new TreeSet<>(List.of("user.dir", "getenv", "getProperty", "System.")),
                new TreeSet<>(verstoesseDerLesestelle("System.getProperty(\"user.dir\"); System.getenv();")));
        assertEquals(List.of("newOutputStream"), verstoesseDerLesestelle("Files.newOutputStream(p)").stream()
                .filter(v -> !v.startsWith("Files.")).toList());
        assertFalse(verstoesseDerLesestelle("Socket s;").isEmpty());
    }
}
