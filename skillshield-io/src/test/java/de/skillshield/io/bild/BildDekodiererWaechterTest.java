package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter fuer {@code BildDekodierer.java} (datei-import-screenshots Kap. 9, N-7 Nr. 3, N-10 Nr. 2): Das Bildpaket
 * des JDK steht in den Hauptquellen nur in dieser Datei; sie liest nie mit {@code ImageIO.read}, nie ueber
 * {@code createImageInputStream}, nie ueber Dateien oder Pfade, sucht nie nach Zusatzmodulen und schaltet den
 * Zwischenspeicher genau einmal aus ({@code ImageIO.setUseCache(false)}); Pflicht sind der Speicher-Strom, die Auswahl
 * nach der Klasse des Anbieters und der Warnungs-Listener. In den Testquellen benutzen nur {@code JdkLeser},
 * {@code JdkLeserMessungTest} und {@code PruefbildMaler} das Bildpaket. Geprueft wird wie in
 * {@code LeseStellenTest} (Teilstring mit Wortgrenze, auch in Kommentaren); die Selbsttests zeigen, dass die Suche
 * anschlaegt.
 */
class BildDekodiererWaechterTest {

    private static final Path HAUPT = Path.of("src", "main", "java", "de", "skillshield", "io");
    private static final Path DEKODIERER = HAUPT.resolve("bild").resolve("BildDekodierer.java");
    private static final Path TEST_BILD = Path.of("src", "test", "java", "de", "skillshield", "io", "bild");
    /** In zwei Teilen, damit diese Datei selbst nicht als Quelle mit dem Bildpaket gilt. */
    private static final String BILDPAKET = "javax." + "imageio";

    static final List<String> VERBOTEN = List.of("ImageIO.read", "createImageInputStream",
            "FileCacheImageInputStream", "File", "Path", "scanForPlugins", "setCacheDirectory", "setUseCache(true)",
            "registerApplicationClasspathSpis", "getImageReaders", "getImageReadersByFormatName",
            "getImageReadersBySuffix", "getImageReadersByMIMEType", "ImageIO.getUseCache", "deregister",
            "registerServiceProvider", "ServiceLoader", "Thread.sleep");

    static final List<String> PFLICHT = List.of("MemoryCacheImageInputStream",
            "new ByteArrayInputStream(k.kernbytes())", "ANBIETER_PNG", "ANBIETER_JPEG",
            "getClass().getName().equals(soll)", "getModule() == ImageIO.class.getModule()",
            "addIIOReadWarningListener",
            "setInput(in, true, true)", "getDefaultReadParam()", "leser.read(0,", "ImageIO.setUseCache(false)");

    /** Wie in {@code LeseStellenTest}: Leerraum zusammengefasst, keiner um Punkte und vor Klammern. */
    static String normalisiert(String text) {
        return text.replaceAll("\\s+", " ").replaceAll("\\s*\\.\\s*", ".").replaceAll("\\s+\\(", "(")
                .replaceAll("\\(\\s+", "(");
    }

    /** Vorkommen mit Wortgrenze davor (kein Bezeichnerzeichen unmittelbar davor), auch in Kommentaren. */
    static int vorkommen(String text, String api) {
        String t = normalisiert(text);
        int anzahl = 0;
        for (int i = t.indexOf(api); i >= 0; i = t.indexOf(api, i + 1)) {
            if (i == 0 || !Character.isJavaIdentifierPart(t.charAt(i - 1))) {
                anzahl++;
            }
        }
        return anzahl;
    }

    static List<String> treffer(String text, List<String> apis) {
        return apis.stream().filter(a -> vorkommen(text, a) > 0).toList();
    }

    static List<String> verstoesse(String text) {
        List<String> v = new ArrayList<>(treffer(text, VERBOTEN));
        int einmal = vorkommen(text, "setUseCache");
        if (einmal != 1) {
            v.add("setUseCache " + einmal + "x statt genau einmal");
        }
        for (String p : PFLICHT) {
            if (vorkommen(text, p) < 1) {
                v.add("fehlt: " + p);
            }
        }
        if (vorkommen(text, "ImageIO.setUseCache(false)") != 1) {
            v.add("ImageIO.setUseCache(false) nicht genau einmal");
        }
        return v;
    }

    private static String text(Path p) throws IOException {
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    @Test
    void dasBildDekodiererQuelltext_haeltDieRegeln() throws IOException {
        assertEquals(List.of(), verstoesse(text(DEKODIERER)));
    }

    @Test
    void dasBildpaketDesJdk_stehtInDenHauptquellenNurImBildDekodierer() throws IOException {
        List<String> treffer = new ArrayList<>();
        int dateien = 0;
        try (Stream<Path> s = Files.walk(HAUPT)) {
            for (Path p : s.filter(q -> q.toString().endsWith(".java")).toList()) {
                dateien++;
                if (text(p).contains(BILDPAKET)) {
                    treffer.add(p.getFileName().toString());
                }
            }
        }
        assertTrue(dateien > 40, "die Quellen wurden gefunden: " + dateien);
        assertEquals(List.of("BildDekodierer.java"), treffer);
    }

    @Test
    void inDenTestquellenDesPaketsBild_benutzenNurDreiDateienDasBildpaket() throws IOException {
        Set<String> erlaubt = Set.of("JdkLeser.java", "JdkLeserMessungTest.java", "PruefbildMaler.java");
        List<String> treffer = new ArrayList<>();
        int dateien = 0;
        try (Stream<Path> s = Files.list(TEST_BILD)) {
            for (Path p : s.filter(q -> q.toString().endsWith(".java")).toList()) {
                dateien++;
                String name = p.getFileName().toString();
                if (text(p).contains(BILDPAKET) && !erlaubt.contains(name)) {
                    treffer.add(name);
                }
            }
        }
        assertTrue(dateien > 30, "die Testquellen wurden gefunden: " + dateien);
        assertEquals(List.of(), treffer, "BildBaukasten*, BoeseBilder und die neuen Tests importieren es nicht");
    }

    static final List<String> BILDSCHIRM = List.of("javax.swing", "Toolkit", "GraphicsEnvironment", "Graphics2D",
            "Font", "Window", "Frame", "Robot", "Desktop", "createGraphics", "java.awt.Color", "java.awt.Graphics");

    @Test
    void dieProduktklassenDesDekodierens_brauchenKeinenBildschirm_AK58() throws IOException {
        for (String datei : List.of("BildDekodierer.java", "Graustufen.java")) {
            String t = text(HAUPT.resolve("bild").resolve(datei));
            assertEquals(List.of(), treffer(t, BILDSCHIRM), datei);
            for (int i = t.indexOf("import java.awt"); i >= 0; i = t.indexOf("import java.awt", i + 1)) {
                assertTrue(t.startsWith("import java.awt.image.BufferedImage;", i), datei + ": nur BufferedImage");
            }
        }
        assertEquals(List.of("Toolkit"), treffer("Toolkit.getDefaultToolkit()", BILDSCHIRM), "die Suche schlaegt an");
    }

    // ------------------------------------------------------------------------------ Naehte (N-75, N-87)

    /**
     * Die Argumente jedes Aufrufs von {@code name(} im Text (Wortgrenze davor; Vereinbarungen wie {@code BufferedImage
     * dekodieren(} zaehlen nicht), je Aufruf der Text zwischen den Klammern.
     */
    static List<String> aufrufe(String text, String name) {
        String t = normalisiert(text);
        List<String> l = new ArrayList<>();
        for (int i = t.indexOf(name + "("); i >= 0; i = t.indexOf(name + "(", i + 1)) {
            if (i > 0 && Character.isJavaIdentifierPart(t.charAt(i - 1)) || istVereinbarung(t, i)) {
                continue;
            }
            int von = i + name.length() + 1;
            int tiefe = 1;
            int j = von;
            while (j < t.length() && tiefe > 0) {
                char c = t.charAt(j++);
                tiefe += c == '(' ? 1 : c == ')' ? -1 : 0;
            }
            l.add(t.substring(von, j - 1).strip());
        }
        return l;
    }

    /** Ob vor der Stelle ein Typname steht (eine Vereinbarung); {@code return}, {@code new}, ein Punkt: ein Aufruf. */
    private static boolean istVereinbarung(String t, int stelle) {
        int p = stelle;
        while (p > 0 && t.charAt(p - 1) == ' ') {
            p--;
        }
        int ende = p;
        while (p > 0 && Character.isJavaIdentifierPart(t.charAt(p - 1))) {
            p--;
        }
        String wort = t.substring(p, ende);
        return !wort.isEmpty() && !wort.equals("return") && !wort.equals("new") && !wort.equals("throw");
    }

    /** Die Argumente einer Argumentliste auf oberster Ebene (runde und geschweifte Klammern beachtet). */
    static List<String> teile(String liste) {
        List<String> l = new ArrayList<>();
        if (liste.isBlank()) {
            return l;
        }
        int tiefe = 0;
        int von = 0;
        for (int i = 0; i < liste.length(); i++) {
            char c = liste.charAt(i);
            tiefe += c == '(' || c == '{' ? 1 : c == ')' || c == '}' ? -1 : 0;
            if (c == ',' && tiefe == 0) {
                l.add(liste.substring(von, i).strip());
                von = i + 1;
            }
        }
        l.add(liste.substring(von).strip());
        return l;
    }

    static int argumente(String liste) {
        return teile(liste).size();
    }

    /** Die Aufrufe der Naht {@code dekodieren(Kernbild, Frist, Consumer)} in einem Text: die dritten Argumente. */
    static List<String> nahtAufrufe(String text) {
        List<String> dritte = new ArrayList<>();
        for (String a : aufrufe(text, "dekodieren")) {
            if (argumente(a) == 3) {
                dritte.add(teile(a).get(2));
            }
        }
        return dritte;
    }

    @Test
    void dieNahtDesDekodierers_wirdInDenHauptquellenGenauEinmalAufgerufen_mitEinemLeerenLambda() throws IOException {
        List<String> dritte = new ArrayList<>();
        List<String> orte = new ArrayList<>();
        try (Stream<Path> s = Files.walk(HAUPT)) {
            for (Path p : s.filter(q -> q.toString().endsWith(".java")).toList()) {
                for (String a : nahtAufrufe(text(p))) {
                    dritte.add(a);
                    orte.add(p.getFileName().toString());
                }
            }
        }
        assertEquals(List.of("r -> { }"), dritte, "genau ein Aufruf, mit leerem Lambda");
        assertEquals(List.of("BildDekodierer.java"), orte);
        assertTrue(aufrufe(text(HAUPT.resolve("bild").resolve("BildDatei.java")), "dekodieren").stream()
                .allMatch(a -> argumente(a) == 2), "die Fassade benutzt nur den gewoehnlichen Einstieg");
    }

    /** Verstoesse gegen "die Frist wird nur in Frist.java erzeugt oder abgeleitet" in einem Quelltext. */
    static List<String> fristVerstoesse(String text) {
        List<String> v = new ArrayList<>();
        if (!aufrufe(text, "new Frist").isEmpty()) {
            v.add("new Frist(");
        }
        if (vorkommen(text, "extends Frist") > 0) {
            v.add("extends Frist");
        }
        return v;
    }

    @Test
    void dieFrist_wirdInDenHauptquellenNurInFristSelbstErzeugtOderAbgeleitet() throws IOException {
        List<String> treffer = new ArrayList<>();
        int dateien = 0;
        try (Stream<Path> s = Files.walk(HAUPT)) {
            for (Path p : s.filter(q -> q.toString().endsWith(".java")).toList()) {
                dateien++;
                if (p.getFileName().toString().equals("Frist.java")) {
                    continue;
                }
                for (String v : fristVerstoesse(text(p))) {
                    treffer.add(p.getFileName() + ": " + v);
                }
            }
        }
        assertTrue(dateien > 40);
        assertEquals(List.of(), treffer, "nur Frist.ab(...) erzeugt eine Frist; Unterklassen gibt es nur in Tests");
    }

    @Test
    void selbsttest_dieFristRegelSchlaegtAn() {
        assertEquals(List.of(), fristVerstoesse("Frist f = Frist.ab(5); Frist.Abgelaufen a;"));
        assertEquals(List.of("new Frist("), fristVerstoesse("Frist f = new Frist(0);"));
        assertEquals(List.of("extends Frist"), fristVerstoesse("final class X extends Frist {"));
    }

    @Test
    void selbsttest_dieNahtRegelSchlaegtAn() {
        assertEquals(List.of("r -> { }"), nahtAufrufe("return dekodieren(k, frist, r -> { });"));
        assertEquals(List.of("r -> x(r)"), nahtAufrufe("BildDekodierer.dekodieren(k, frist, r -> x(r));"));
        assertEquals(List.of(), nahtAufrufe("BildDekodierer.dekodieren(k, frist);"));
        assertEquals(List.of(),
                nahtAufrufe("static BufferedImage dekodieren(Kernbild k, Frist frist, Consumer<A> c) {"),
                "die Vereinbarung ist kein Aufruf");
        assertEquals(List.of("l"), nahtAufrufe("x = BildDekodierer.dekodieren(f(a, b), g, l);"));
        assertEquals(3, argumente("f(a, b), g, l"));
        assertEquals(0, argumente(" "));
    }

    @Test
    void selbsttest_dieSucheSchlaegtAn() {
        String gut = "ImageIO.setUseCache(false); new MemoryCacheImageInputStream(new ByteArrayInputStream("
                + "k.kernbytes())); ANBIETER_PNG ANBIETER_JPEG x.getClass().getName().equals(soll) "
                + "a.getClass().getModule() == ImageIO.class.getModule() "
                + "addIIOReadWarningListener(w); leser.setInput(in, true, true); getDefaultReadParam(); "
                + "leser.read(0, p);";
        assertEquals(List.of(), verstoesse(gut));
        assertTrue(verstoesse(gut + " ImageIO.read(x);").contains("ImageIO.read"));
        assertTrue(verstoesse(gut + " ImageIO.createImageInputStream(x);").contains("createImageInputStream"));
        assertTrue(verstoesse(gut + " java.io.File f;").contains("File"));
        assertTrue(verstoesse(gut + " Path p;").contains("Path"));
        assertTrue(verstoesse(gut + " ImageIO.scanForPlugins();").contains("scanForPlugins"));
        assertTrue(verstoesse(gut + " ImageIO.setUseCache(true);").contains("setUseCache(true)"));
        assertTrue(verstoesse(gut + " ImageIO.setUseCache(false);").stream().anyMatch(x -> x.contains("setUseCache")));
        assertTrue(verstoesse(gut + " ImageIO.setCacheDirectory(d);").contains("setCacheDirectory"));
        assertTrue(verstoesse(gut + " ImageIO.getImageReadersByFormatName(\"png\");")
                .contains("getImageReadersByFormatName"));
        assertTrue(verstoesse(gut.replace("MemoryCacheImageInputStream", "X")).contains(
                "fehlt: MemoryCacheImageInputStream"));
        assertTrue(verstoesse(gut.replace("addIIOReadWarningListener", "X")).contains(
                "fehlt: addIIOReadWarningListener"));
        assertTrue(verstoesse(gut.replace("getClass().getName().equals(soll)", "X")).stream()
                .anyMatch(x -> x.startsWith("fehlt: getClass")));
        assertTrue(verstoesse("").size() > 5);
    }
}
