package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Quelltext-Waechter der Anbindung der Texterkennung (datei-import-screenshots T-8; Kap. 9, N-15 Nr. 8, N-56 Nr. 2;
 * AK-16, AK-34, AK-53, AK-56): Was in {@code TesseractAnbindung.java} verboten ist (Dateien, Umgebung, Netz, Prozesse,
 * Ausgabe, Funktionen, die Bilder oder Dateien selbst laden oder schreiben, die bequemen Klassen von Tess4J), und was
 * Pflicht ist (genau {@code deu+eng}, die Reihenfolge der Aufrufe, fuenf feste Eigenschaften nur mit Konstanten, nur
 * feste Namen und Werte bei {@code SetVariable} und beim Init, Freigabe im {@code finally}). Gesucht wird im
 * ungekuerzten Quelltext, auch in Kommentaren. Ein Sicherheitsnetz gegen Versehen, kein Beweis; die Selbsttests zeigen,
 * dass die Regeln anschlagen und nicht zu breit sind. Die Pruefung der Dateiattribute steht in {@code OrtPruefung.java}
 * (eng benannte Ausnahme in {@code LeseStellenTest}), nicht hier.
 */
class TesseractWaechterTest {

    private static final Path BILD = Path.of("src", "main", "java", "de", "skillshield", "io", "bild");
    private static final Path ANBINDUNG = BILD.resolve("TesseractAnbindung.java");
    private static final int MAX_ZEILEN = 400;
    private static final int EIGENSCHAFTEN = 5;

    /** Ganze Woerter (kein Bezeichnerzeichen davor oder dahinter), die nicht vorkommen duerfen. */
    static final List<String> VERBOTENE_WOERTER = List.of("File", "Files", "Path", "Paths", "FileInputStream",
            "FileOutputStream", "getResource", "getResourceAsStream", "getenv", "getProperty", "ProcessBuilder",
            "Runtime", "Process", "printStackTrace", "ImageIO", "Socket", "HttpClient", "URL", "URI");

    /** Teilstrings, die nicht vorkommen duerfen (Funktionen und Klassen, die selbst laden oder schreiben). */
    static final List<String> VERBOTENE_TEILE = List.of("java.net", "java.nio.file", "java.io.File", "System.out",
            "System.err", "newInputStream", "Files.read", "ProcessPage", "SetInputName", "SetOutputName", "pixRead",
            "pixWrite", "LoadLibs", "new Tesseract", "doOCR", "GetTSVText", "net.sourceforge", "TessBaseAPIInit1",
            "TessBaseAPIInit2", "TessBaseAPIInit3", "TessBaseAPIInit5", "TessBaseAPIReadConfigFile",
            "TessBaseAPIReadDebugConfigFile", "TessResultRenderer", "System.load", "System.loadLibrary");

    private static final Pattern SET_PROPERTY = Pattern.compile(
            "System\\.setProperty\\(([A-Za-z_]+),\\s*([A-Za-z_]+)\\)");
    /** Ein Parameter mit dem ganzen Namen name oder wert (nicht namen, nicht die Zeichenfolge in einer Konstante). */
    private static final Pattern PARAMETER_NAME_WERT = Pattern.compile("(?:String|byte\\[\\])\\s+(?:name|wert)\\b");
    private static final Pattern FREIGABE_IM_FINALLY = Pattern.compile("finally\\s*\\{\\s*freigeben\\(");
    private static final Pattern ZEICHENFOLGE = Pattern.compile("zeichenfolge\\(([A-Za-z_]+),");
    private static final Pattern Z_AUFRUF = Pattern.compile("(?<![A-Za-z_])z\\(([^()]*)\\)");
    private static final Pattern SET_VARIABLE = Pattern.compile("\\.TessBaseAPISetVariable\\(");
    private static final Pattern STRING_MIT_PLUS = Pattern.compile("\"[a-z]{3}\\+[a-z]{3}[a-z+]*\"");

    private static String quelle() throws IOException {
        return Files.readString(ANBINDUNG, StandardCharsets.UTF_8);
    }

    private static boolean istBezeichner(char c) {
        return Character.isJavaIdentifierPart(c);
    }

    /** Anzahl der Vorkommen als ganzes Wort. */
    static int wort(String text, String wort) {
        int n = 0;
        for (int i = text.indexOf(wort); i >= 0; i = text.indexOf(wort, i + 1)) {
            int ende = i + wort.length();
            boolean links = i == 0 || !istBezeichner(text.charAt(i - 1));
            boolean rechts = ende >= text.length() || !istBezeichner(text.charAt(ende));
            if (links && rechts) {
                n++;
            }
        }
        return n;
    }

    static int teil(String text, String teil) {
        int n = 0;
        for (int i = text.indexOf(teil); i >= 0; i = text.indexOf(teil, i + 1)) {
            n++;
        }
        return n;
    }

    /** Die Verstoesse gegen die Verbote. */
    static List<String> verbote(String text) {
        List<String> v = new ArrayList<>();
        for (String w : VERBOTENE_WOERTER) {
            if (wort(text, w) > 0) {
                v.add("Wort " + w);
            }
        }
        for (String t : VERBOTENE_TEILE) {
            if (teil(text, t) > 0) {
                v.add("Teil " + t);
            }
        }
        return v;
    }

    private static boolean reihenfolge(String text, String... namen) {
        int letzte = -1;
        for (String n : namen) {
            int i = text.indexOf("t." + n + "(");
            if (i <= letzte) {
                return false;
            }
            letzte = i;
        }
        return true;
    }

    /** Die Verstoesse gegen die Pflichten (leer: alles erfuellt). */
    static List<String> pflichten(String text) {
        List<String> v = new ArrayList<>();
        if (teil(text, "static final String SPRACHEN = \"deu+eng\";") != 1) {
            v.add("Sprachkonstante genau deu+eng");
        }
        Matcher plus = STRING_MIT_PLUS.matcher(text);
        int mitPlus = 0;
        while (plus.find()) {
            mitPlus++;
        }
        if (mitPlus != 1) {
            v.add("genau eine Zeichenfolge mit Sprachkombination: " + mitPlus);
        }
        for (String n : List.of("TessBaseAPISetSourceResolution", "TessBaseAPISetImage", "TessBaseAPIGetTsvText",
                "TessBaseAPIGetUTF8Text", "TessBaseAPIGetLoadedLanguagesAsVector", "TessMonitorSetDeadlineMSecs")) {
            if (teil(text, "t." + n + "(") != 1) {
                v.add("Aufruf genau einmal: " + n);
            }
        }
        if (!reihenfolge(text, "TessBaseAPICreate", "TessBaseAPISetPageSegMode", "TessBaseAPISetImage",
                "TessBaseAPISetSourceResolution", "TessMonitorCreate", "TessMonitorSetDeadlineMSecs",
                "TessBaseAPIRecognize", "TessBaseAPIGetUTF8Text", "TessBaseAPIGetTsvText")) {
            v.add("Reihenfolge der Aufrufe (N-15 Nr. 3): SetImage vor SetSourceResolution, danach Monitor, Erkennen");
        }
        if (!reihenfolge(text, "TessBaseAPISetVariable", "TessBaseAPIInit4")) {
            v.add("Reihenfolge der Aufrufe (N-15 Nr. 3): debug_file vor dem Init");
        }
        if (teil(text, "SprachPruefung.fehlende(") < 1
                || text.indexOf("SprachPruefung.fehlende(") < text.indexOf("t.TessBaseAPIInit4(")) {
            v.add("Aufruf von SprachPruefung nach dem Init");
        }
        if (teil(text, "\"debug_file\"") != 1 || teil(text, "\"NUL\"") != 1) {
            v.add("debug_file auf NUL, genau einmal");
        }
        properties(text, v);
        variablen(text, v);
        freigabe(text, v);
        if (teil(text, "Native.load(bibliothek, Tess.class)") != 1 || teil(text, "Native.load(") != 1) {
            v.add("genau ein Laden, nur mit dem Pfad aus der Ortspruefung");
        }
        if (text.split("\\R", -1).length > MAX_ZEILEN) {
            v.add("hoechstens " + MAX_ZEILEN + " Zeilen");
        }
        return v;
    }

    private static void properties(String text, List<String> v) {
        Matcher m = SET_PROPERTY.matcher(text);
        List<String> namen = new ArrayList<>();
        while (m.find()) {
            namen.add(m.group(1));
        }
        if (teil(text, "System.setProperty(") != EIGENSCHAFTEN || namen.size() != EIGENSCHAFTEN) {
            v.add("genau fuenf System.setProperty mit Konstanten als Namen und Wert");
        }
        for (String konstante : List.of("EIGENSCHAFT_LADEORT = \"jna.boot.library.path\"",
                "EIGENSCHAFT_KEIN_SYSTEMPFAD = \"jna.nosys\"", "EIGENSCHAFT_KEIN_KLASSENPFAD = \"jna.noclasspath\"",
                "EIGENSCHAFT_KEIN_ENTPACKEN = \"jna.nounpack\"",
                "EIGENSCHAFT_DATEINAME = \"jna.boot.library.name\"", "DATEINAME_JNA = \"jnidispatch\"",
                "WAHR = \"true\"")) {
            if (teil(text, "String " + konstante + ";") != 1) {
                v.add("Konstante fehlt: " + konstante);
            }
        }
        for (String aufruf : List.of("System.setProperty(EIGENSCHAFT_LADEORT, jnaOrdner)",
                "System.setProperty(EIGENSCHAFT_DATEINAME, DATEINAME_JNA)",
                "System.setProperty(EIGENSCHAFT_KEIN_SYSTEMPFAD, WAHR)",
                "System.setProperty(EIGENSCHAFT_KEIN_KLASSENPFAD, WAHR)",
                "System.setProperty(EIGENSCHAFT_KEIN_ENTPACKEN, WAHR)")) {
            if (teil(text, aufruf) != 1) {
                v.add("Aufruf nicht genau einmal in dieser Form: " + aufruf);
            }
        }
    }

    /** {@code SetVariable} und die Variablen des Init nur mit Konstanten (N-56 Nr. 2). */
    private static void variablen(String text, List<String> v) {
        Matcher set = SET_VARIABLE.matcher(text);
        int aufrufe = 0;
        while (set.find()) {
            aufrufe++;
        }
        if (aufrufe != 1 || teil(text, "t.TessBaseAPISetVariable(h, z(DEBUG_DATEI), z(NULL_AUSGABE))") != 1) {
            v.add("SetVariable genau einmal, mit den Konstanten fuer debug_file");
        }
        Matcher zeichen = ZEICHENFOLGE.matcher(text);
        int vars = 0;
        while (zeichen.find()) {
            vars++;
            String a = zeichen.group(1);
            if (!a.equals("WOERTERBUCH_SYSTEM") && !a.equals("WOERTERBUCH_HAEUFIG") && !a.equals("AUS")) {
                v.add("Variable des Init nicht aus einer festen Konstante: " + a);
            }
        }
        if (vars != 4) {
            v.add("genau vier Zeichenfolgen fuer die zwei Variablen des Init: " + vars);
        }
        Matcher z = Z_AUFRUF.matcher(text);
        while (z.find()) {
            String a = z.group(1);
            // "String s" ist die Definition der Hilfsmethode, "s" ihr einziger Aufruf; modelle und sprache der Pfad
            boolean fest = List.of("DEBUG_DATEI", "NULL_AUSGABE", "SPRACHEN", "modelle", "sprache", "s", "String s")
                    .contains(a);
            if (!fest) {
                v.add("z(...) mit unerwartetem Argument: " + a);
            }
        }
        if (PARAMETER_NAME_WERT.matcher(text).find()) {
            v.add("kein Parameter name oder wert (keine durchgereichte Einstellung)");
        }
    }

    private static void freigabe(String text, List<String> v) {
        if (!FREIGABE_IM_FINALLY.matcher(text).find()) {
            v.add("Freigabe im finally");
        }
        // Handle: im Ablauf und bei der Einzelpruefung der Sprachen; Monitor und Texte je einmal
        for (String n : List.of("t.TessBaseAPIEnd(h)", "t.TessBaseAPIDelete(h)")) {
            if (teil(text, n) < 2) {
                v.add("Freigabe fehlt: " + n);
            }
        }
        for (String n : List.of("t.TessMonitorDelete(monitor)", "t.TessDeleteText(p)",
                "t.TessDeleteTextArray(felder)")) {
            if (teil(text, n) < 1) {
                v.add("Freigabe fehlt: " + n);
            }
        }
        int clear = text.indexOf("daten.clear()");
        int close = text.indexOf("daten.close()");
        if (clear < 0 || close < clear) {
            v.add("der native Bildpuffer wird vor der Freigabe mit Nullen ueberschrieben");
        }
    }

    // ------------------------------------------------------------------------------------ die echte Quelle

    @Test
    void dieAnbindungHatKeinVerbotenesWort() throws IOException {
        assertEquals(List.of(), verbote(quelle()));
    }

    @Test
    void dieAnbindungErfuelltAllePflichten() throws IOException {
        assertEquals(List.of(), pflichten(quelle()));
    }

    @Test
    void dieAnbindungWirdNurUeberDieFassadeDateienErzeugt() throws IOException {
        Path io = BILD.getParent();
        try (Stream<Path> s = Files.walk(io)) {
            for (Path p : s.filter(q -> q.toString().endsWith(".java")).toList()) {
                String text = Files.readString(p, StandardCharsets.UTF_8);
                String name = p.getFileName().toString();
                assertEquals(name.equals("TesseractAnbindung.java") ? 1 : 0, Math.min(1, teil(text, "com.sun.jna")),
                        "JNA nur in der Anbindung: " + name);
                if (!name.equals("Dateien.java") && !name.equals("TesseractAnbindung.java")) {
                    assertEquals(0, teil(text, "new TesseractAnbindung("), "nur Dateien erzeugt sie: " + name);
                }
            }
        }
    }

    @Test
    void ortPruefungSprachPruefungUndTsvLeserKennenWederJnaNochDieAnbindung() throws IOException {
        for (String name : List.of("OrtPruefung.java", "SprachPruefung.java", "TsvLeser.java")) {
            String text = Files.readString(BILD.resolve(name), StandardCharsets.UTF_8);
            assertEquals(0, teil(text, "com.sun.jna"), name);
            assertEquals(0, wort(text, "Native"), name);
            assertEquals(0, wort(text, "getenv"), name);
            assertEquals(0, wort(text, "getProperty"), name);
            assertEquals(0, teil(text, "java.net"), name);
            assertEquals(0, wort(text, "ProcessBuilder"), name);
        }
    }

    @Test
    void dieAnbindungBleibtImRahmen() throws IOException {
        int zeilen = quelle().split("\\R", -1).length;
        assertTrue(zeilen <= MAX_ZEILEN, "Zeilen: " + zeilen);
    }

    // ------------------------------------------------------------------------------------ Selbsttests

    @Test
    void selbsttest_verboteSchlagenAn_undSindNichtZuBreit() throws IOException {
        String q = quelle();
        for (String schlecht : List.of("new File(x)", "Files.readAllBytes(p)", "System.getenv(\"A\")",
                "System.getProperty(\"b\")", "new ProcessBuilder(c)", "Runtime.getRuntime()", "System.out.println(1)",
                "api.TessBaseAPIProcessPages(h)", "TessBaseAPISetInputName(h, n)", "TessBaseAPISetOutputName(h, n)",
                "pixRead(p)", "LoadLibs.extract()", "new Tesseract()", "t.doOCR(f)", "ImageIO.read(s)",
                "java.net.URL u;", "t.printStackTrace()", "java.nio.file.Path p;", "TessBaseAPIInit3(h, a, b)")) {
            assertFalse(verbote(q + "\n" + schlecht).isEmpty(), "muss anschlagen: " + schlecht);
        }
        for (String harmlos : List.of("Profile p;", "debug_file", "FileName", "Pathologie", "Processor",
                "SetVariableX", "mySocketless", "TessBaseAPIInit4(a)")) {
            assertEquals(List.of(), verbote(harmlos), "darf nicht anschlagen: " + harmlos);
        }
    }

    @Test
    void selbsttest_pflichtenSchlagenAn() throws IOException {
        String q = quelle();
        assertEquals(List.of(), pflichten(q));
        assertFalse(pflichten(q.replace("SPRACHEN = \"deu+eng\"", "SPRACHEN = \"deu\"")).isEmpty(), "nur deu");
        assertFalse(pflichten(q.replace("\"deu+eng\"", "\"eng+deu\"")).isEmpty(), "andere Sprachkonstante");
        assertFalse(pflichten(q + "\n String s = \"deu+eng+osd\";").isEmpty(), "zweite Sprachkombination");
        assertFalse(pflichten(q.replace("t.TessBaseAPISetSourceResolution(", "x.Y(")).isEmpty(), "ohne Aufloesung");
        assertFalse(pflichten(tausche(q, "t.TessBaseAPISetImage(", "t.TessBaseAPISetSourceResolution(")).isEmpty(),
                "SetImage nach SetSourceResolution");
        assertFalse(pflichten(q.replace("SprachPruefung.fehlende(", "x.y(")).isEmpty(), "ohne Sprachabgleich");
        assertFalse(pflichten(q.replace("\"debug_file\"", "\"debug\"")).isEmpty(), "ohne debug_file");
        assertFalse(pflichten(q.replace("TessBaseAPIGetTsvText", "TessBaseAPIGetTSVText")).isEmpty(), "falscher Name");
        assertFalse(pflichten(q.replace("daten.clear();", "")).isEmpty(), "ohne Ueberschreiben");
        assertFalse(pflichten(q.replace("leise(() -> t.TessBaseAPIDelete(h));", "")).isEmpty(), "ohne Freigabe");
        assertFalse(pflichten(q.replace("} finally {\n                freigeben(", "} catch (Error x) {\n"
                + "                freigeben(")).isEmpty(), "Freigabe nicht im finally");
    }

    @Test
    void selbsttest_eigenschaftenUndVariablenNurMitKonstanten() throws IOException {
        String q = quelle();
        assertFalse(pflichten(q + "\n System.setProperty(\"jna.x\", \"y\");").isEmpty(),
                "Eigenschaft mit Zeichenfolge");
        assertFalse(pflichten(q + "\n System.setProperty(name, wert);").isEmpty(), "Eigenschaft mit Parametern");
        assertFalse(pflichten(q.replace("jna.nounpack", "jna.other")).isEmpty(), "falscher Wert");
        assertFalse(pflichten(q.replace("jna.boot.library.name", "jna.other")).isEmpty(), "falscher Schluessel");
        assertFalse(pflichten(q.replace("\"jnidispatch\"", "\"anderes\"")).isEmpty(), "falscher Dateiname");
        assertFalse(pflichten(q.replace("System.setProperty(EIGENSCHAFT_DATEINAME, DATEINAME_JNA);", "")).isEmpty(),
                "Dateiname wird nicht gesetzt");
        assertFalse(pflichten(q.replace("System.setProperty(EIGENSCHAFT_LADEORT, jnaOrdner)",
                "System.setProperty(EIGENSCHAFT_LADEORT, ort)")).isEmpty(), "Ladeort aus anderer Quelle");
        assertFalse(pflichten(q + "\n t.TessBaseAPISetVariable(h, z(vorgabe), z(wert));").isEmpty(),
                "zweiter SetVariable mit Parametern");
        assertFalse(pflichten(q + "\n zeichenfolge(eingabe, halter);").isEmpty(), "Variable des Init aus Eingabe");
        assertFalse(pflichten(q.replace("zeichenfolge(AUS, halter)", "zeichenfolge(modelle, halter)")).isEmpty(),
                "Wert des Init aus Parameter");
        assertFalse(pflichten(q + "\n void setze(String name, String wert) { }").isEmpty(),
                "durchgereichte Einstellung");
        assertFalse(pflichten(q + "\n x = Native.load(pfad, Tess.class);").isEmpty(), "zweites Laden");
    }

    @Test
    void selbsttest_zeilenzahl() throws IOException {
        assertFalse(pflichten(quelle() + "\n".repeat(MAX_ZEILEN)).isEmpty());
    }

    private static String tausche(String text, String a, String b) {
        String marke = "\u0001";
        return text.replace(a, marke).replace(b, a).replace(marke, b);
    }

    // ------------------------------------------------------------------------------------ Naehte (N-87 Nr. 2)

    private static final Path HAUPT = Path.of("src", "main", "java", "de", "skillshield", "io");

    /** Alle Aufrufe von {@code name(} in den Hauptquellen von io, je Aufruf "Datei: Argumente". */
    static List<String> aufrufeInHauptquellen(String name) throws IOException {
        List<String> l = new ArrayList<>();
        try (Stream<Path> s = Files.walk(HAUPT)) {
            for (Path p : s.filter(q -> q.toString().endsWith(".java")).toList()) {
                String text = Files.readString(p, StandardCharsets.UTF_8);
                for (String a : BildDekodiererWaechterTest.aufrufe(text, name)) {
                    l.add(p.getFileName() + ": " + a);
                }
            }
        }
        return l;
    }

    @Test
    void dieNaehteDerAnbindung_werdenInDenHauptquellenNurAmVorgesehenenOrtMitFestenWertenAufgerufen()
            throws IOException {
        assertEquals(List.of("Dateien.java: "), aufrufeInHauptquellen("new TesseractAnbindung"),
                "das Produkt erzeugt die Anbindung nur ohne Parameter, nur in Dateien");
        assertEquals(List.of("TesseractAnbindung.java: OrtPruefung.festerOrt()"), aufrufeInHauptquellen("this")
                .stream().filter(a -> a.startsWith("TesseractAnbindung.java")).toList(),
                "der Konstruktor fuer Tests wird nur vom parameterlosen mit dem festen Ort gerufen");
        assertEquals(List.of("OrtPruefung.java: fest, fest, new Echt()"), aufrufeInHauptquellen("new OrtPruefung"),
                "ein Ort mit eigener Abfrage entsteht nur als fester Ort");
        assertEquals(List.of("TesseractAnbindung.java: ort.bibliothek(), ort.jnaOrdner(), ort.modellOrdner(), grau, "
                + "breite, hoehe, frist"), aufrufeInHauptquellen("Nativ.erkennen"));
        assertEquals(List.of("TesseractAnbindung.java: () -> laden(bibliothek, jnaOrdner), modelle, grau, breite, "
                + "hoehe, frist"), aufrufeInHauptquellen("erkennen").stream().filter(a -> a.contains(": () ->"))
                .toList(), "die Naht mit eigenem Lader wird nur mit dem festen Lader gerufen");
        assertEquals(1, aufrufeInHauptquellen("lauf").stream().filter(a -> !a.endsWith(": ")).count(),
                "Nativ.lauf wird nur einmal gerufen");
        assertEquals(1, aufrufeInHauptquellen("initialisieren").size(), "initialisieren wird nur einmal gerufen");
    }

    @Test
    void selbsttest_dieNahtRegelnSchlagenAn() {
        String gut = "return new TesseractAnbindung();";
        assertEquals(List.of(""), BildDekodiererWaechterTest.aufrufe(gut, "new TesseractAnbindung"));
        assertEquals(List.of("x"), BildDekodiererWaechterTest.aufrufe("a = new TesseractAnbindung(x);",
                "new TesseractAnbindung"));
        assertEquals(List.of(), BildDekodiererWaechterTest.aufrufe("TesseractAnbindung(OrtPruefung o) {",
                "new TesseractAnbindung"), "ohne new ist es kein Aufruf");
    }

    @Test
    void selbsttest_wortUndTeil() {
        assertEquals(1, wort("a File b", "File"));
        assertEquals(0, wort("aFile", "File"));
        assertEquals(0, wort("Files", "File"));
        assertEquals(1, wort("File.x", "File"));
        assertEquals(2, teil("aaa", "aa"));
    }

    @Test
    void selbsttest_nurDieFuenfEigenschaftenMitKonstantenGeltenAlsErlaubt() throws IOException {
        String q = quelle();
        assertFalse(pflichten(q.replace("System.setProperty(EIGENSCHAFT_KEIN_ENTPACKEN, WAHR)",
                "System.setProperty(EIGENSCHAFT_KEIN_ENTPACKEN, x)")).isEmpty(), "Wert nicht die Konstante WAHR");
        String systempfad = "System.setProperty(EIGENSCHAFT_KEIN_SYSTEMPFAD, WAHR)";
        assertFalse(pflichten(q.replace(systempfad, systempfad + "; " + systempfad)).isEmpty(),
                "derselbe Aufruf doppelt");
        assertFalse(pflichten(q.replace("System.setProperty(EIGENSCHAFT_LADEORT, jnaOrdner)",
                "System.setProperty(EIGENSCHAFT_LADEORT, ort)")).isEmpty(), "Ladeort nicht aus dem Ort der Pruefung");
        Matcher m = SET_PROPERTY.matcher("System.setProperty(A_B, WAHR) System.setProperty(\"x\", y)");
        int n = 0;
        while (m.find()) {
            n++;
        }
        assertEquals(1, n);
    }
}
