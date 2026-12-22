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
 * Waechter fuer die Bibliotheken der Bildverarbeitung ueber alle fuenf Module (datei-import-screenshots T-8; AK-53,
 * Kap. 9, N-14 Nr. 6, N-44 Nr. 4, N-56 Nr. 2): Namen aus {@code com.sun.jna} stehen in den Hauptquellen nur in
 * {@code skillshield-io/.../bild/TesseractAnbindung.java}; Namen aus {@code net.sourceforge.tess4j} und
 * {@code net.sourceforge.lept4j} in keiner Hauptquelle; {@code javax.imageio} in den Hauptquellen nur in
 * {@code bild/BildDekodierer.java}. In den Testquellen stehen diese Namen nur in den hier benannten Dateien (Pfad
 * relativ zum Modul, nicht Dateiname). Das Paket {@code de.skillshield.io.bild} wird in den Hauptquellen ausserhalb von
 * {@code skillshield-io} nicht genannt, in den Testquellen von ui und app nur in den benannten Dateien. Gesucht wird im
 * ungekuerzten Quelltext (auch Kommentare und Zeichenketten zaehlen), leerraumtolerant. Die Quellen werden vom
 * Arbeitsordner {@code skillshield-app} aus unter {@code ../skillshield-*} gelesen.
 */
class BildBibliothekWaechterTest {

    private static final Pattern JNA = Pattern.compile("com\\s*\\.\\s*sun\\s*\\.\\s*jna\\b");
    private static final Pattern TESS4J = Pattern.compile(
            "net\\s*\\.\\s*sourceforge\\s*\\.\\s*(?:tess4j|lept4j)\\b");
    private static final Pattern IMAGEIO = Pattern.compile("javax\\s*\\.\\s*imageio\\b");
    private static final Pattern BILD_PAKET = Pattern.compile(
            "de\\s*\\.\\s*skillshield\\s*\\.\\s*io\\s*\\.\\s*bild\\b");

    private static final Pattern PAKET_VORAB = Pattern.compile(
            "de\\s*\\.\\s*skillshield\\s*\\.\\s*io\\s*\\.\\s*PaketVorab\\b");

    /**
     * Erweitert durch installationspaket T-3 (Verschaerfung, Hinweis der security aus T-1): Der Zugang
     * {@code PaketVorab} im Paket {@code de.skillshield.io} reicht Bytes, Pfade und Modulnamen aus dem Paket der
     * Bildverarbeitung an die app weiter, ohne dass die app dieses Paket oder JNA nennt. Damit er keine Hintertuer
     * fuer jede neue Datei wird, darf nur in den hier benannten Testquellen der app (und in den Tests von io selbst)
     * der Name stehen.
     */
    static final Set<String> PAKET_VORAB_TESTQUELLEN = Set.of(
            "skillshield-app/de/skillshield/app/PaketVorabProbe.java",
            "skillshield-app/de/skillshield/app/paket/PaketVorabMessungIT.java",
            "skillshield-app/de/skillshield/app/paket/PaketBauSchritt.java",
            "skillshield-app/de/skillshield/app/paket/PaketLaufzeitProbe.java",
            "skillshield-app/de/skillshield/app/paket/PaketLaufzeitIT.java",
            "skillshield-app/de/skillshield/app/BildBibliothekWaechterTest.java");

    /** Die einzige Hauptquelle mit Namen von JNA. */
    static final String JNA_HAUPTQUELLE = "skillshield-io/de/skillshield/io/bild/TesseractAnbindung.java";
    /** Die einzige Hauptquelle mit {@code javax.imageio}. */
    static final String IMAGEIO_HAUPTQUELLE = "skillshield-io/de/skillshield/io/bild/BildDekodierer.java";

    /**
     * Die benannten Testquellen mit Namen von JNA (N-44 Nr. 4, N-56 Nr. 2; vom engineer in T-8 per Suche ermittelt):
     * die Hilfen und Messungen der Texterkennung, die Attrappe der C-Schnittstelle und die Pruefungen der Pakete.
     */
    static final Set<String> JNA_TESTQUELLEN = Set.of(
            "skillshield-io/de/skillshield/io/bild/TessCApi.java",
            "skillshield-io/de/skillshield/io/bild/TesseractOrt.java",
            "skillshield-io/de/skillshield/io/bild/TesseractProbe.java",
            "skillshield-io/de/skillshield/io/bild/TesseractVorabMessungTest.java",
            "skillshield-io/de/skillshield/io/bild/OcrMessHilfe.java",
            "skillshield-io/de/skillshield/io/bild/GuetemessungKind.java",
            "skillshield-io/de/skillshield/io/bild/BildKindStart.java",
            "skillshield-io/de/skillshield/io/bild/ProzessModule.java",
            "skillshield-io/de/skillshield/io/bild/TessAttrappe.java",
            "skillshield-io/de/skillshield/io/bild/TesseractAnbindungEchtTest.java",
            "skillshield-io/de/skillshield/io/bild/TesseractWaechterTest.java",
            "skillshield-app/de/skillshield/app/JarLizenzenIT.java",
            "skillshield-app/de/skillshield/app/BildNurBeiBedarfIT.java",
            "skillshield-app/de/skillshield/app/BildEchtHilfe.java",
            "skillshield-app/de/skillshield/app/TexterkennungKlassenpfadTest.java",
            "skillshield-app/de/skillshield/app/TexterkennungSpurenMessung.java",
            "skillshield-app/de/skillshield/app/BildBibliothekWaechterTest.java");

    /**
     * Die benannten Testquellen mit Namen von Tess4J oder Lept4j: Tess4J ist seit T-8 nirgends mehr eingebunden (F-20);
     * die Namen stehen nur noch in den Pruefungen, die sein Fehlen im Klassenpfad und in der JAR belegen.
     */
    static final Set<String> TESS4J_TESTQUELLEN = Set.of(
            "skillshield-app/de/skillshield/app/TexterkennungJarIT.java",
            "skillshield-app/de/skillshield/app/TexterkennungKlassenpfadTest.java",
            "skillshield-app/de/skillshield/app/TexterkennungSpurenMessungIT.java",
            "skillshield-app/de/skillshield/app/BildBibliothekWaechterTest.java");

    /** Die Testquellen von ui und app, die das Paket {@code de.skillshield.io.bild} nennen (Hilfen des Test-JAR). */
    static final Set<String> BILD_PAKET_TESTQUELLEN = Set.of(
            "skillshield-app/de/skillshield/app/TexterkennungSpurenMessung.java",
            "skillshield-app/de/skillshield/app/TexterkennungSpurenMessungIT.java",
            "skillshield-app/de/skillshield/app/BildBibliothekWaechterTest.java",
            "skillshield-app/de/skillshield/app/BildItHilfe.java",
            "skillshield-app/de/skillshield/app/BildEchtHilfe.java",
            "skillshield-app/de/skillshield/app/BildEchtProbe.java",
            "skillshield-app/de/skillshield/app/BildFestigkeitIT.java",
            "skillshield-app/de/skillshield/app/BildProtokollIT.java",
            "skillshield-app/de/skillshield/app/BildLeserIT.java",
            "skillshield-app/de/skillshield/app/SpurenfreiheitIT.java",
            // datei-import-screenshots T-13: die Tests mit echter Erkennung in ui holen die Pruefbilder ueber den
            // oeffentlichen Zugang BildPruefbilder (Bytes und Kennungen, nie ein Soll-Text)
            "skillshield-ui/de/skillshield/ui/logik/BildRoundtripEchtTest.java",
            "skillshield-ui/de/skillshield/ui/logik/BildLecktestGesamtTest.java");

    /** Verstoesse einer Quelle: {@code pfad} ist {@code <modul>/<Pfad unter src/...>}, {@code haupt} Hauptquelle. */
    static List<String> verstoesse(String pfad, boolean haupt, String text) {
        List<String> v = new ArrayList<>();
        boolean jnaErlaubt = haupt ? pfad.equals(JNA_HAUPTQUELLE) : JNA_TESTQUELLEN.contains(pfad);
        if (!jnaErlaubt && JNA.matcher(text).find()) {
            v.add(pfad + ": benutzt JNA ausserhalb der erlaubten Dateien");
        }
        boolean tessErlaubt = !haupt && TESS4J_TESTQUELLEN.contains(pfad);
        if (!tessErlaubt && TESS4J.matcher(text).find()) {
            v.add(pfad + ": nennt Tess4J oder Lept4j ausserhalb der benannten Testquellen");
        }
        if (haupt && !pfad.equals(IMAGEIO_HAUPTQUELLE) && IMAGEIO.matcher(text).find()) {
            v.add(pfad + ": benutzt javax.imageio ausserhalb von BildDekodierer");
        }
        boolean io = pfad.startsWith("skillshield-io/");
        boolean bildPaketErlaubt = io || (!haupt && BILD_PAKET_TESTQUELLEN.contains(pfad));
        if (!bildPaketErlaubt && BILD_PAKET.matcher(text).find()) {
            v.add(pfad + ": nennt das Paket de.skillshield.io.bild ausserhalb von skillshield-io");
        }
        boolean vorabErlaubt = io || (!haupt && PAKET_VORAB_TESTQUELLEN.contains(pfad));
        if (!vorabErlaubt && PAKET_VORAB.matcher(text).find()) {
            v.add(pfad + ": nennt den Zugang PaketVorab ausserhalb der benannten Testquellen");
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
    void dieBenanntenDateienExistieren_keineAusnahmeOhneDatei() {
        assertTrue(Files.isRegularFile(Path.of("..", "skillshield-io", "src", "main", "java", "de", "skillshield",
                "io", "bild", "TesseractAnbindung.java")));
        assertTrue(Files.isRegularFile(Path.of("..", "skillshield-io", "src", "main", "java", "de", "skillshield",
                "io", "bild", "BildDekodierer.java")));
        List<String> alle = new ArrayList<>(JNA_TESTQUELLEN);
        alle.addAll(TESS4J_TESTQUELLEN);
        alle.addAll(BILD_PAKET_TESTQUELLEN);
        alle.addAll(PAKET_VORAB_TESTQUELLEN);
        for (String t : alle) {
            String modul = t.substring(0, t.indexOf('/'));
            Path datei = Path.of("..", modul, "src", "test", "java").resolve(t.substring(modul.length() + 1));
            assertTrue(Files.isRegularFile(datei), "benannte Ausnahme ohne Datei: " + t);
        }
    }

    @Test
    void jedeBenannteTestquelleNenntdieBibliothekTatsaechlich_dieListeEnthaeltNichtsUeberfluessiges() {
        List<String> ueberfluessig = new ArrayList<>();
        for (String t : JNA_TESTQUELLEN) {
            if (!JNA.matcher(lies(t)).find()) {
                ueberfluessig.add("JNA: " + t);
            }
        }
        for (String t : TESS4J_TESTQUELLEN) {
            if (!TESS4J.matcher(lies(t)).find()) {
                ueberfluessig.add("Tess4J: " + t);
            }
        }
        for (String t : PAKET_VORAB_TESTQUELLEN) {
            if (!PAKET_VORAB.matcher(lies(t)).find()) {
                ueberfluessig.add("PaketVorab: " + t);
            }
        }
        assertEquals(List.of(), ueberfluessig);
    }

    private static String lies(String t) {
        String modul = t.substring(0, t.indexOf('/'));
        Path datei = Path.of("..", modul, "src", "test", "java").resolve(t.substring(modul.length() + 1));
        try {
            return Files.readString(datei, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------------------------------- Selbsttests

    @Test
    void selbsttest_jnaAusserhalbDerAnbindungWirdErkannt() {
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/A.java", true, "import com.sun.jna.Native;")
                .isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/bild/BildDekodierer.java", true,
                "com . sun . jna . Pointer p;").isEmpty(), "leerraumtolerant");
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/Dateien.java", true, "com.sun.jna.Native x;")
                .isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/bild/NeueHilfe.java", false, "com.sun.jna.Native x;")
                .isEmpty(), "auch in Tests nur in benannten Dateien");
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/TesseractAnbindung.java", true,
                "com.sun.jna.Native x;").isEmpty(), "gleicher Dateiname in anderem Modul");
        assertFalse(verstoesse(JNA_HAUPTQUELLE, false, "com.sun.jna.Native x;").isEmpty(),
                "die Hauptquelle ist als Testquelle nicht benannt");
    }

    @Test
    void selbsttest_dieBenanntenDateienDuerfenJnaNennen() {
        assertTrue(verstoesse(JNA_HAUPTQUELLE, true, "import com.sun.jna.Native;").isEmpty());
        assertTrue(verstoesse("skillshield-io/de/skillshield/io/bild/TessCApi.java", false,
                "import com.sun.jna.Library;").isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/bild/TessCApi.java", true,
                "import com.sun.jna.Library;").isEmpty(), "eine Testquelle ist als Hauptquelle nicht benannt");
    }

    @Test
    void selbsttest_tess4jUndLept4jSindInKeinerHauptquelle() {
        assertFalse(verstoesse(JNA_HAUPTQUELLE, true, "import net.sourceforge.tess4j.Tesseract;").isEmpty());
        assertFalse(verstoesse(JNA_HAUPTQUELLE, true, "net . sourceforge . lept4j . Leptonica x;").isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/bild/TessCApi.java", false,
                "net.sourceforge.tess4j.ITessAPI x;").isEmpty(), "Testquelle nicht benannt");
        assertTrue(verstoesse("skillshield-app/de/skillshield/app/TexterkennungKlassenpfadTest.java", false,
                "\"net.sourceforge.tess4j.ITessAPI\"").isEmpty());
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/TexterkennungKlassenpfadTest.java", true,
                "\"net.sourceforge.tess4j.ITessAPI\"").isEmpty(), "als Hauptquelle nie");
    }

    @Test
    void selbsttest_derZugangPaketVorabStehtNurInDenBenanntenTestquellen() {
        String text = "import de.skillshield.io.PaketVorab;";
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/Neu.java", false, text).isEmpty());
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/Neu.java", false,
                "de . skillshield . io . PaketVorab x;").isEmpty(), "leerraumtolerant");
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/A.java", false, text).isEmpty());
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/paket/PaketBauSchritt.java", true, text)
                .isEmpty(), "als Hauptquelle nie");
        assertTrue(verstoesse("skillshield-app/de/skillshield/app/paket/PaketBauSchritt.java", false, text)
                .isEmpty());
        assertTrue(verstoesse("skillshield-io/de/skillshield/io/PaketVorab.java", false, text).isEmpty(),
                "die Tests von io selbst");
        assertTrue(verstoesse("skillshield-app/de/skillshield/app/Neu.java", false,
                "import de.skillshield.io.PaketVorabAndere;").isEmpty(), "ein aehnlicher Name ist kein Treffer");
    }

    @Test
    void selbsttest_imageioNurImBildDekodierer() {
        assertTrue(verstoesse(IMAGEIO_HAUPTQUELLE, true, "import javax.imageio.ImageIO;").isEmpty());
        assertFalse(verstoesse("skillshield-io/de/skillshield/io/bild/Graustufen.java", true,
                "import javax.imageio.ImageIO;").isEmpty());
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/A.java", true, "javax . imageio . ImageIO x;")
                .isEmpty());
        assertTrue(verstoesse("skillshield-io/de/skillshield/io/bild/JdkLeser.java", false,
                "import javax.imageio.ImageIO;").isEmpty(), "Testquellen sind hier nicht eingeschraenkt");
    }

    @Test
    void selbsttest_dasBildPaketNenntAusserhalbVonIoNurDieBenanntenTests() {
        assertFalse(verstoesse("skillshield-ui/de/skillshield/ui/A.java", true, "import de.skillshield.io.bild.X;")
                .isEmpty());
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/SkillShieldApp.java", true,
                "de . skillshield . io . bild . X x;").isEmpty());
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/Neu.java", false,
                "import de.skillshield.io.bild.MessBild;").isEmpty());
        assertTrue(verstoesse("skillshield-app/de/skillshield/app/TexterkennungSpurenMessung.java", false,
                "import de.skillshield.io.bild.MessBild;").isEmpty());
        assertFalse(verstoesse("skillshield-app/de/skillshield/app/TexterkennungSpurenMessung.java", true,
                "import de.skillshield.io.bild.MessBild;").isEmpty(), "als Hauptquelle nie");
        assertTrue(verstoesse("skillshield-ui/de/skillshield/ui/A.java", true, "import de.skillshield.io.bildung.X;")
                .isEmpty(), "ein aehnlicher Name ist kein Treffer");
    }
}
