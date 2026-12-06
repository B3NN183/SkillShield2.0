package de.skillshield.ui.swing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Jeder Test mit Fenster hat eine Zeitgrenze (einsatzreife T-2, AK-4). Quelltextsuche in den Testquellen von
 * {@code skillshield-ui} und {@code skillshield-app}: Jede Testklasse, die einen Bildschirm voraussetzt
 * ({@code assumeFalse(GraphicsEnvironment.isHeadless()…}) oder ein Szenario mit Fenster startet
 * ({@code Probestart.}), traegt {@code @Timeout(value = 60, threadMode = SEPARATE_THREAD)} an der Klasse oder an
 * jeder betroffenen Methode. Der Getrenntfaden-Modus ist noetig: Haengt der Ereignis-Thread in einem modalen
 * Dialog, laesst er den Test sonst nicht scheitern. Die Suche liest nur Quelltext, sie oeffnet kein Fenster.
 */
class BildschirmZeitgrenzeTest {

    private static final List<Path> WURZELN = List.of(
            Path.of("src", "test", "java"),
            Path.of("..", "skillshield-app", "src", "test", "java"));

    private static final String[] MARKEN = {
        "assumeFalse(GraphicsEnvironment.isHeadless()",
        "assumeFalse(java.awt.GraphicsEnvironment.isHeadless()",
        "Probestart."
    };

    /** Der Anfang jeder Zeitgrenze, die gilt. */
    private static final String ZEITGRENZE = "@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)";

    /** Index der ersten Marke ab {@code ab}, oder -1. */
    private static int naechsteMarke(String quelltext, int ab) {
        int erster = -1;
        for (String marke : MARKEN) {
            int index = quelltext.indexOf(marke, ab);
            if (index >= 0 && (erster < 0 || index < erster)) {
                erster = index;
            }
        }
        return erster;
    }

    /** Der Quelltext ohne Kommentarzeilen (Zeilenanfang //, Slash-Stern oder Stern): Dort zaehlt nichts. */
    static String ohneKommentare(String quelltext) {
        StringBuilder aus = new StringBuilder();
        quelltext.lines().filter(z -> {
            String s = z.strip();
            return !(s.startsWith("//") || s.startsWith("/*") || s.startsWith("*"));
        }).forEach(z -> aus.append(z).append('\n'));
        return aus.toString();
    }

    /**
     * Zahl der Zeilen mit genau vier Leerzeichen Einrueckung, die keine Annotation sind: Im Rumpf eines
     * {@code @Test} ist das nur der Methodenkopf; eine zweite Zeile (Ende oder weiterer Kopf) heisst, dass die Marke
     * hinter der Methode steht, also in einer Hilfsmethode.
     */
    private static long zeilenAufMethodenebene(String text) {
        return text.lines().filter(z -> z.startsWith("    ") && !z.startsWith("     ")
                && !z.strip().startsWith("@")).count();
    }

    /** {@code true}, wenn eine Zeile des Textes mit der Zeitgrenze beginnt (nicht nur im Text vorkommt). */
    private static boolean hatZeitgrenzeZeile(String text) {
        return text.lines().anyMatch(z -> z.strip().startsWith(ZEITGRENZE));
    }

    /** {@code true}, wenn eine Zeile mit der Zeitgrenze vor der ersten Zeile {@code class} (der Klasse) steht. */
    private static boolean zeitgrenzeAnDerKlasse(String quelltext) {
        int klasse = quelltext.indexOf("\nclass ");
        int endeKlasse = klasse >= 0 ? klasse : quelltext.indexOf("\nfinal class ");
        return endeKlasse >= 0 && hatZeitgrenzeZeile(quelltext.substring(0, endeKlasse));
    }

    /**
     * Liefert, ob die Quelltext-Datei einen Test mit Fenster enthaelt, dem die Zeitgrenze fehlt: weder an der
     * Klasse noch an dem {@code @Test}, in dessen Methode die Marke steht. Steht die Marke in einer Hilfsmethode
     * (zwischen dem letzten {@code @Test} und der Marke endet eine Methode), gilt nur die Zeitgrenze an der Klasse.
     * Kommentare zaehlen nicht.
     */
    static boolean ohneZeitgrenze(String roh) {
        String quelltext = ohneKommentare(roh);
        if (naechsteMarke(quelltext, 0) < 0 || zeitgrenzeAnDerKlasse(quelltext)) {
            return false;
        }
        for (int marke = naechsteMarke(quelltext, 0); marke >= 0; marke = naechsteMarke(quelltext, marke + 1)) {
            int methode = quelltext.lastIndexOf("@Test", marke);
            if (methode < 0) {
                return true;
            }
            String bisMarke = quelltext.substring(methode, marke);
            if (zeilenAufMethodenebene(bisMarke) > 1 || !hatZeitgrenzeZeile(bisMarke)) {
                return true;
            }
        }
        return false;
    }

    private static List<Path> testDateien() throws IOException {
        List<Path> dateien = new ArrayList<>();
        for (Path wurzel : WURZELN) {
            try (Stream<Path> baum = Files.walk(wurzel)) {
                baum.filter(p -> p.toString().endsWith(".java")).forEach(dateien::add);
            }
        }
        return dateien;
    }

    @Test
    void jedeTestklasseMitFensterHatEineZeitgrenze() throws IOException {
        List<String> ohne = new ArrayList<>();
        int mitFenster = 0;
        for (Path datei : testDateien()) {
            if (datei.getFileName().toString().equals("BildschirmZeitgrenzeTest.java")) {
                continue; // diese Klasse nennt die Marken nur als Suchtext und in den Selbsttests
            }
            String quelltext = Files.readString(datei, StandardCharsets.UTF_8);
            if (!quelltext.contains("@Test") || naechsteMarke(ohneKommentare(quelltext), 0) < 0) {
                continue;
            }
            mitFenster++;
            if (ohneZeitgrenze(quelltext)) {
                ohne.add(datei.getFileName().toString());
            }
        }
        assertTrue(mitFenster >= 3, "mindestens die drei bekannten Klassen mit Fenster gefunden: " + mitFenster);
        assertEquals(List.of(), ohne, "Testklassen mit Fenster ohne @Timeout(60 s, SEPARATE_THREAD)");
    }

    @Test
    void selbsttest_klasseOhneZeitgrenzeSchlaegtAn() {
        String quelltext = """
                package x;
                class FensterTest {
                    @Test
                    void a() {
                        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Bildschirm");
                    }
                }
                """;
        assertTrue(ohneZeitgrenze(quelltext));
    }

    @Test
    void selbsttest_zeitgrenzeAnDerKlasseGenuegt() {
        String quelltext = "package x;\n" + ZEITGRENZE + "\nclass FensterTest {\n    @Test\n    void a() {\n"
                + "        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), \"B\");\n    }\n}\n";
        assertFalse(ohneZeitgrenze(quelltext));
    }

    @Test
    void selbsttest_zeitgrenzeNurAnEinerVonZweiMethodenSchlaegtAn() {
        String methodeMit = "    @Test\n    " + ZEITGRENZE + "\n    void a() {\n"
                + "        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), \"B\");\n    }\n";
        String methodeOhne = "    @Test\n    void b() {\n"
                + "        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), \"B\");\n    }\n";
        assertFalse(ohneZeitgrenze("class T {\n" + methodeMit + "}\n"));
        assertTrue(ohneZeitgrenze("class T {\n" + methodeMit + methodeOhne + "}\n"));
    }

    @Test
    void selbsttest_zeitgrenzeOhneGetrenntenFadenOderMitAnderemWertGenuegtNicht() {
        String rumpf = "class T {\n    @Test\n    void a() {\n"
                + "        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), \"B\");\n    }\n}\n";
        assertTrue(ohneZeitgrenze("@Timeout(60)\n" + rumpf), "ohne value = und Faden-Modus");
        assertTrue(ohneZeitgrenze("@Timeout(value = 60)\n" + rumpf), "ohne SEPARATE_THREAD");
        assertTrue(ohneZeitgrenze("@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)\n" + rumpf),
                "anderer Wert");
    }

    @Test
    void selbsttest_zeitgrenzeNurImKommentarZaehltNicht() {
        String rumpf = "class T {\n    @Test\n    void a() {\n"
                + "        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), \"B\");\n    }\n}\n";
        assertTrue(ohneZeitgrenze("/**\n * " + ZEITGRENZE + "\n */\n// " + ZEITGRENZE + "\n" + rumpf));
    }

    @Test
    void selbsttest_markeNurImKommentarBrauchtKeineZeitgrenze() {
        assertFalse(ohneZeitgrenze("class T {\n    // assumeFalse(GraphicsEnvironment.isHeadless()\n"
                + "    @Test\n    void a() { }\n}\n"));
    }

    @Test
    void selbsttest_markeInHilfsmethodeBrauchtZeitgrenzeAnDerKlasse() {
        String hilfe = "    @Test\n    " + ZEITGRENZE + "\n    void a() { }\n\n"
                + "    private static void warte() {\n"
                + "        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), \"B\");\n    }\n";
        assertTrue(ohneZeitgrenze("class T {\n" + hilfe + "}\n"), "Zeitgrenze einer anderen Methode genuegt nicht");
        assertFalse(ohneZeitgrenze(ZEITGRENZE + "\nclass T {\n" + hilfe + "}\n"));
    }

    @Test
    void selbsttest_klasseOhneBildschirmbezugBrauchtKeineZeitgrenze() {
        assertFalse(ohneZeitgrenze("class T {\n    @Test\n    void a() { }\n}\n"));
    }
}
