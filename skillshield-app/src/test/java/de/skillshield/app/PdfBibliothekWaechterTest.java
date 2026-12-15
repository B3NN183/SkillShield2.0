package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter fuer die PDF-Bibliothek ueber alle fuenf Module (datei-import-pdf AK-47, Plan Kap. 9, OF-4, N-12): Namen
 * aus {@code org.apache.pdfbox}, {@code org.apache.fontbox} und {@code org.apache.commons.logging} kommen in den
 * Hauptquellen aller Module nur in {@code skillshield-io/.../pdf/PdfLeser.java} vor; in den Testquellen nur in den hier
 * benannten Dateien (Pfad relativ zum Modul, nicht Dateiname). Jede weitere Datei ist ein Verstoss. Das Paket
 * {@code de.skillshield.io.pdf} wird ausserhalb von {@code skillshield-io} nicht importiert; in {@code skillshield-io}
 * greift ausserhalb des Pakets nur die Fassade {@code PdfDatei} darauf zu. Gesucht wird im ungekuerzten Quelltext
 * (auch Kommentare und Zeichenketten zaehlen: ein Name in einem Kommentar ist schon ein Hinweis), leerraumtolerant.
 * Die Quellen werden vom Arbeitsordner {@code skillshield-app} aus unter {@code ../skillshield-*} gelesen.
 */
class PdfBibliothekWaechterTest {

    private static final Pattern BIBLIOTHEK = Pattern.compile(
            "org\\s*\\.\\s*apache\\s*\\.\\s*(?:pdfbox|fontbox|commons\\s*\\.\\s*logging)\\b");
    private static final Pattern PDF_PAKET = Pattern.compile("de\\s*\\.\\s*skillshield\\s*\\.\\s*io\\s*\\.\\s*pdf\\b");
    private static final Pattern PRODUKT = Pattern.compile(
            "de\\s*\\.\\s*skillshield\\s*\\.\\s*io\\s*\\.\\s*pdf\\s*\\.\\s*"
            + "(?:PdfDatei|PdfLeser|PdfVorpruefung|PdfLexer|PdfEntpacker|PdfBereinigung|Frist|PdfGlyphen|PdfBudget"
            + "|PdfZahlen|PdfEinordnung|PdfOperanden)\\b");
    private static final Pattern NUR_FASSADE = Pattern.compile(
            "de\\s*\\.\\s*skillshield\\s*\\.\\s*io\\s*\\.\\s*pdf\\s*\\.\\s*(?!PdfDatei\\b)");

    /** Die Paketangabe des Produktpakets (Zeilenanfang, auch mit Leerraum zwischen den Teilen). */
    private static final Pattern PAKETANGABE = Pattern.compile(
            "(?m)^\\s*package\\s+de\\s*\\.\\s*skillshield\\s*\\.\\s*io\\s*\\.\\s*pdf\\s*;");

    /** Die einzige Datei ausserhalb von skillshield-io mit dieser Paketangabe (Lesezugang zum Pruefstand). */
    static final String BRUECKE = "skillshield-ui/de/skillshield/io/pdf/PruefstandZugang.java";

    private static final Path PDF_MAIN = Path.of("..", "skillshield-io", "src", "main", "java", "de", "skillshield",
            "io", "pdf");

    /** Die einfachen Namen aller Produktklassen des Pakets, aus den Dateien unter src/main/java gelesen. */
    static Pattern produktklassen() {
        List<String> namen = new ArrayList<>();
        try (Stream<Path> s = Files.list(PDF_MAIN)) {
            for (Path p : s.toList()) {
                String n = p.getFileName().toString();
                if (n.endsWith(".java") && !n.equals("package-info.java")) {
                    namen.add(Pattern.quote(n.substring(0, n.length() - 5)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertTrue(namen.size() >= 12, "Produktklassen des Pakets: " + namen.size());
        return Pattern.compile("\\b(?:" + String.join("|", namen) + ")\\b");
    }

    /** Die einzige Hauptquelle mit Bibliotheksnamen. */
    static final String HAUPTQUELLE = "skillshield-io/de/skillshield/io/pdf/PdfLeser.java";

    /**
     * Die benannten Testquellen mit Bibliotheksnamen. Zu den im Plan (Kap. 9) genannten kommen mit Begruendung dazu:
     * {@code JarLizenzenIT} (T-1: findet die JAR-Dateien ueber Klassenliterale), {@code PdfWaechterTest} und
     * {@code PdfProtokollTest} (T-4: nennen die Logger der Bibliothek als Zeichenketten) und dieser Test selbst.
     */
    static final Set<String> TESTQUELLEN = Set.of(
            "skillshield-io/de/skillshield/io/pdf/PdfSchriftMapper.java",
            "skillshield-io/de/skillshield/io/pdf/PdfMessHilfe.java",
            "skillshield-io/de/skillshield/io/pdf/PdfMessEngines.java",
            "skillshield-io/de/skillshield/io/pdf/PdfVorabMessungTest.java",
            "skillshield-io/de/skillshield/io/pdf/PdfVorabKorpusMessungTest.java",
            "skillshield-io/de/skillshield/io/pdf/PdfPruefLese.java",
            "skillshield-io/de/skillshield/io/pdf/PdfBaukastenSelbstpruefungTest.java",
            "skillshield-io/de/skillshield/io/pdf/PdfSchriftMapperWaechterTest.java",
            "skillshield-io/de/skillshield/io/pdf/PdfWaechterTest.java",
            "skillshield-io/de/skillshield/io/pdf/PdfProtokollTest.java",
            "skillshield-app/de/skillshield/app/PdfSpurenMessung.java",
            "skillshield-app/de/skillshield/app/PdfSpurenMessungIT.java",
            "skillshield-app/de/skillshield/app/JarLizenzenIT.java",
            "skillshield-app/de/skillshield/app/PdfBibliothekWaechterTest.java");

    /**
     * Verstoesse einer Quelle: {@code pfad} ist {@code <modul>/<Pfad unter src/main/java oder src/test/java>},
     * {@code haupt} sagt, ob es eine Hauptquelle ist.
     */
    static List<String> verstoesse(String pfad, boolean haupt, String text) {
        List<String> v = new ArrayList<>();
        boolean erlaubt = haupt ? pfad.equals(HAUPTQUELLE) : TESTQUELLEN.contains(pfad);
        if (!erlaubt && BIBLIOTHEK.matcher(text).find()) {
            v.add(pfad + ": benutzt die PDF-Bibliothek ausserhalb der erlaubten Dateien");
        }
        boolean io = pfad.startsWith("skillshield-io/");
        boolean imPaket = pfad.startsWith("skillshield-io/de/skillshield/io/pdf/");
        if (!io && haupt && PDF_PAKET.matcher(text).find()) {
            v.add(pfad + ": benutzt das Paket de.skillshield.io.pdf ausserhalb von skillshield-io");
        }
        if (!io && !haupt && PRODUKT.matcher(text).find()) {
            v.add(pfad + ": benutzt eine Produktklasse des Pakets de.skillshield.io.pdf (nur Hilfen des Test-JAR)");
        }
        // Verschaerft durch datei-import-pdf T-7 (security, niedrig): Ausserhalb von skillshield-io darf nur die eine
        // Bruecke des Pruefstands die Paketangabe tragen, und sie nennt keine Produktklasse des Pakets (Namensabgleich
        // mit den Dateien unter skillshield-io/src/main/java/de/skillshield/io/pdf). Sonst koennte eine Testklasse im
        // Paket ohne Import auf paketinterne Produktklassen zugreifen.
        if (!io && PAKETANGABE.matcher(text).find()) {
            if (!pfad.equals(BRUECKE)) {
                v.add(pfad + ": traegt die Paketangabe de.skillshield.io.pdf ausserhalb von skillshield-io");
            } else if (produktklassen().matcher(text).find()) {
                v.add(pfad + ": die Bruecke nennt eine Produktklasse des Pakets");
            }
        }
        if (io && haupt && !imPaket && NUR_FASSADE.matcher(text).find()) {
            v.add(pfad + ": greift auf mehr als die Fassade PdfDatei zu");
        }
        return v;
    }

    private static List<String> pruefe(String modul, Path wurzel, boolean haupt) {
        List<String> alle = new ArrayList<>();
        if (!Files.isDirectory(wurzel)) {
            return alle;
        }
        try (Stream<Path> s = Files.walk(wurzel)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                String relativ = wurzel.relativize(p).toString().replace('\\', '/');
                alle.addAll(verstoesse(modul + "/" + relativ, haupt, Files.readString(p, StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return alle;
    }

    private static final List<String> MODULE = List.of("skillshield-core", "skillshield-io", "skillshield-vault",
            "skillshield-ui", "skillshield-app");

    @Test
    void bibliotheksnamenStehenNurInDenBenanntenDateien_ueberAlleFuenfModule() {
        assertTrue(Files.isDirectory(Path.of("..", "skillshield-io", "src", "main", "java")), "Test laeuft in app");
        List<String> v = new ArrayList<>();
        for (String modul : MODULE) {
            v.addAll(pruefe(modul, Path.of("..", modul, "src", "main", "java"), true));
            v.addAll(pruefe(modul, Path.of("..", modul, "src", "test", "java"), false));
        }
        assertEquals(List.of(), v);
    }

    @Test
    void diebenanntenDateienExistieren_keineAusnahmeOhneDatei() {
        assertTrue(Files.isRegularFile(Path.of("..", "skillshield-io", "src", "main", "java", "de", "skillshield",
                "io", "pdf", "PdfLeser.java")));
        for (String t : TESTQUELLEN) {
            String modul = t.substring(0, t.indexOf('/'));
            Path datei = Path.of("..", modul, "src", "test", "java").resolve(t.substring(modul.length() + 1));
            assertTrue(Files.isRegularFile(datei), "benannte Ausnahme ohne Datei: " + t);
        }
    }

    // ------------------------------------------------------------------------------------------- Selbsttests

    @Test
    void selbsttest_bibliotheksnameInEinerNichtBenanntenDateiWirdErkannt() {
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/A.java", true,
                "import org.apache.pdfbox.pdmodel.PDDocument;").isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/Dateien.java", true,
                "org . apache . fontbox . ttf . TTFParser x;").isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/pdf/PdfDatei.java", true,
                "import org.apache.commons.logging.LogFactory;").isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/pdf/PdfNeu.java", false,
                "org.apache.pdfbox.Loader.loadPDF(b);").isEmpty(), "auch in Tests nur in benannten Dateien");
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/PdfLeser.java", true,
                "org.apache.pdfbox.Loader x;").isEmpty(), "gleicher Dateiname in anderem Modul");
        assertFalse(verstoesse("PdfLeser.java", true, "org.apache.pdfbox.Loader x;").isEmpty(),
                "nur der Dateiname zaehlt nicht");
    }

    @Test
    void selbsttest_dieBenanntenDateienDuerfenDieBibliothekNennen() {
        assertTrue(verstoesse(HAUPTQUELLE, true, "import org.apache.pdfbox.pdmodel.PDDocument;").isEmpty());
        assertTrue(verstoesse("skillshield-io/de/skillshield/io/pdf/PdfMessEngines.java", false,
                "import org.apache.pdfbox.contentstream.PDFStreamEngine;").isEmpty());
        assertTrue(verstoesse("skillshield-app/de/skillshield/app/PdfSpurenMessungIT.java", false,
                "org.apache.pdfbox.Loader x;").isEmpty());
        assertFalse(verstoesse(HAUPTQUELLE, false, "org.apache.pdfbox.Loader x;").isEmpty(),
                "die Hauptquelle ist als Testquelle nicht benannt");
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/pdf/PdfMessEngines.java", true,
                "org.apache.pdfbox.Loader x;").isEmpty(), "eine Testquelle ist als Hauptquelle nicht benannt");
    }

    @Test
    void selbsttest_dieBrueckeIstDieEinzigeDateiAusserhalbVonIoMitDerPaketangabe() {
        String paket = "package de.skillshield.io." + "pdf;\n";
        assertTrue(verstoesse(BRUECKE, false, paket + "public final class PruefstandZugang { }").isEmpty());
        assertFalse(verstoesse("skillshield-ui/de/skillshield/io/pdf/Andere.java", false,
                paket + "class Andere { }").isEmpty(), "eine andere Datei mit der Paketangabe");
        assertFalse(verstoesse("skillshield-app/de/skillshield/io/pdf/PruefstandZugang.java", false,
                paket + "class PruefstandZugang { }").isEmpty(), "gleicher Dateiname in anderem Modul");
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/X.java", false,
                "package de . skillshield . io . pdf ;\nclass X { }").isEmpty(), "Leerraum in der Paketangabe");
        assertFalse(verstoesse(BRUECKE, false, paket + "class B { Object o = PdfLeser.class; }").isEmpty(),
                "die Bruecke nennt eine Produktklasse");
        assertFalse(verstoesse(BRUECKE, false, paket + "class B { Frist f; }").isEmpty(), "auch Frist");
        assertTrue(verstoesse(BRUECKE, false, paket + "class B { PdfLeckStellen s; PdfFehlalarmKorpus k; }")
                .isEmpty(), "Klassen des Pruefstands sind keine Produktklassen");
        assertTrue(verstoesse("skillshield-io/de/skillshield/io/pdf/PdfNeu.java", false, paket + "class P { }")
                .isEmpty(), "in skillshield-io ist die Paketangabe der Normalfall");
    }

    @Test
    void selbsttest_dasPdfPaketWirdAusserhalbVonIoNichtBenutzt_inIoNurDieFassade() {
        // der Paketname wird zusammengesetzt, damit dieser Test sich nicht selbst als Verstoss findet
        String p = "de.skillshield.io." + "pdf.";
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/A.java", true, "import " + p + "PdfDatei;")
                .isEmpty());
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/A.java", true, "import " + p + "PdfLeser;")
                .isEmpty());
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/B.java", false, "import " + p + "PdfDatei;")
                .isEmpty(), "Tests von ui und app: nicht die Produktklassen");
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/B.java", false, p + "PdfLeser.lesen(b);")
                .isEmpty());
        assertTrue(verstoesse("skillshield-ui/de/skillshield/ui/B.java", false, "import " + p + "PdfBaukasten;")
                .isEmpty(), "die Hilfen des Test-JAR (PdfBaukasten, ZufallsPdfs) duerfen Tests von ui und app nutzen");
        assertTrue(verstoesse("skillshield-io/de/skillshield/io/Dateien.java", true, "import " + p + "PdfDatei;")
                .isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/Dateien.java", true, "import " + p + "PdfLeser;")
                .isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/text/Textdatei.java", true,
                p + "PdfVorpruefung.pruefen(b);").isEmpty());
    }
}
