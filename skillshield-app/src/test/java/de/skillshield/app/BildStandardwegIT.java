package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [T] Der Standardweg der Texterkennung über die gebaute JAR, ohne Attrappe (datei-import-screenshots T-12b, N-136
 * Nr. 1 und 2; AK-33, AK-34, AK-54): Eine zweite JVM mit {@code skillshield.jar} lädt ein Bild über
 * {@code Dateien.laden(q)}. Belegt sind: Der Probetext wird erkannt; die fünf Eigenschaften von JNA sind vorher nicht
 * gesetzt und nachher mit den festen Werten; {@code jnidispatch.path} zeigt auf den festen Ort; {@code libtesseract}
 * und {@code jnidispatch} stehen in der Modulliste des Prozesses nur am festen Ort und kein Modul liegt außerhalb des
 * festen Ortes, des Ordners von Windows und des JDK; Temp-, Heim- und Arbeitsordner sind vor, zwischen und nach den
 * Bildern leer (kein {@code jna--…}, kein {@code jna*.tmp}). <b>Teil</b> von N-136 Nr. 2: Dass JNA beim Scheitern des
 * Ladens nicht entpackt, ist ohne Änderung des festen Ortes nicht herstellbar und bleibt ungeprüft; belegt ist nur der
 * Erfolgsweg. Ohne Tesseract am festen Ort wird übersprungen, mit {@code skillshield.texterkennung.pflicht=true}
 * schlägt der Test fehl. Bericht: {@code target/datei-messung/bild-t12b-standardweg.txt}.
 */
class BildStandardwegIT {

    private static final String WERT_NAME = "jnidispatch";
    private static final String WAHR = "true";
    private static final String NICHT_GESETZT = "null";

    @TempDir
    Path wurzel;

    @Test
    void bildUeberDenStandardweg_wirdErkannt_mitFestenEigenschaftenModulenNurAmFestenOrtUndLeerenOrdnern()
            throws Exception {
        BildEchtHilfe.voraussetzung();
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        Path quellen = BildEchtHilfe.quellenAnlegen(wurzel);

        BildEchtHilfe.Lauf l = BildEchtHilfe.erkennen(jvm, wurzel, quellen, List.of(), Map.of());

        assertEquals(0, l.ergebnis().code(), l.ergebnis().fehlerausgabe());
        assertEquals("", l.ergebnis().standardausgabe(), "AK-55: die Standardausgabe bleibt leer");
        assertEquals("", l.ergebnis().fehlerausgabe(), "AK-55: der Fehlerstrom bleibt leer");
        Map<String, List<String>> w = l.bericht();
        assertEquals("GELADEN", BildEchtHilfe.wert(w, "bild1.ergebnis"));
        String text = BildEchtHilfe.wert(w, "bild1.text");
        assertTrue(text.contains("Server") && text.contains("Zertifikat"), "der Probetext wurde erkannt");
        assertFalse(BildEchtHilfe.wert(w, "andereformate.format").startsWith("M-"), "die Textdatei wurde geladen");

        for (String name : BildEchtProbe.JNA_EIGENSCHAFTEN) {
            assertEquals(NICHT_GESETZT, BildEchtHilfe.wert(w, "vorher." + name), "vor dem ersten Bild nicht gesetzt");
        }
        assertEquals(BildEchtHilfe.FESTER_ORT.toString(), BildEchtHilfe.wert(w, "nachher.jna.boot.library.path"));
        assertEquals(WERT_NAME, BildEchtHilfe.wert(w, "nachher.jna.boot.library.name"));
        for (String name : List.of("jna.nosys", "jna.noclasspath", "jna.nounpack")) {
            assertEquals(WAHR, BildEchtHilfe.wert(w, "nachher." + name));
        }
        assertEquals(BildEchtHilfe.FESTER_ORT.resolve(BildEchtHilfe.JNIDISPATCH).toString(),
                BildEchtHilfe.wert(w, "nachher.jnidispatch.path"), "JNA hat genau die Datei am festen Ort geladen");

        List<String> module = w.get("module2");
        assertModuleNurAmFestenOrt(module);
        assertEquals(List.of(), jvm.spuren(), "AK-54: Arbeits-, Temp- und Heimordner bleiben leer");
        for (String stufe : List.of("temp.vorher", "temp.nach1", "temp.nach2")) {
            assertEquals("0", BildEchtHilfe.wert(w, stufe), "der Temp-Ordner ist leer: " + stufe);
        }
        assertEquals(w.getOrDefault("kind.vorher", List.of()), w.getOrDefault("kind.nachher", List.of()),
                "AK-56: kein neuer Kindprozess durch das Erkennen (Kennungen gleich)");
        assertEquals(BildEchtHilfe.wert(w, "kindprozesse.vorher"), BildEchtHilfe.wert(w, "kindprozesse.nachher"));
        BildItHilfe.bericht("bild-t12b-standardweg.txt", List.of(
                "T-12b BildStandardwegIT [T]: Standardweg ueber skillshield.jar, echte Erkennung, keine Attrappe",
                "Bild 1 erkannt, Worte Server und Zertifikat enthalten", "geladene Module des Prozesses: "
                        + module.size(), "davon am festen Ort: " + module.stream()
                        .filter(BildEchtHilfe::amFestenOrt).count(),
                "Module ausserhalb von festem Ort, Windows und JDK: " + BildEchtHilfe.fremdeModule(module),
                "jnidispatch.path: " + BildEchtHilfe.wert(w, "nachher.jnidispatch.path"),
                "Temp-Ordner vor, nach Bild 1 und nach Bild 2: leer", "Klassen insgesamt: " + l.klassen().size(),
                "Kindprozesse der zweiten JVM vorher und nachher: " + BildEchtHilfe.wert(w, "kindprozesse.vorher")
                        + " und " + BildEchtHilfe.wert(w, "kindprozesse.nachher"),
                "Kindprozesse nachher (Programmdatei): " + w.getOrDefault("kind.nachher", List.of())));
    }

    static void assertModuleNurAmFestenOrt(List<String> module) {
        assertFalse(module.isEmpty(), "die Modulliste des Prozesses ist lesbar");
        for (String name : List.of(BildEchtHilfe.BIBLIOTHEK, BildEchtHilfe.JNIDISPATCH)) {
            List<String> treffer = BildEchtHilfe.modulMitName(module, name);
            assertEquals(1, treffer.size(), name + " ist genau einmal geladen");
            assertTrue(BildEchtHilfe.amFestenOrt(treffer.get(0)), name + " liegt am festen Ort");
        }
        assertEquals(List.of(), BildEchtHilfe.fremdeModule(module),
                "kein Modul ausserhalb des festen Ortes, von Windows und des JDK");
    }

    @Test
    void dieAuswertungDerModule_erkenntEinModulAusEinemFremdenOrdner() {
        String fest = BildEchtHilfe.FESTER_ORT.resolve(BildEchtHilfe.BIBLIOTHEK).toString();
        String jna = BildEchtHilfe.FESTER_ORT.resolve(BildEchtHilfe.JNIDISPATCH).toString();
        Path falle = Path.of("C:\\Fallen\\fremd.dll");
        List<String> sauber = List.of(fest, jna);
        List<String> mitFalle = List.of(fest, jna, falle.toString());
        List<String> falscherOrt = List.of(falle.resolveSibling(BildEchtHilfe.BIBLIOTHEK).toString(), jna);

        assertModuleNurAmFestenOrt(sauber);
        assertEquals(List.of(falle.toString()), BildEchtHilfe.fremdeModule(mitFalle));
        assertThrowsAssertion(() -> assertModuleNurAmFestenOrt(mitFalle));
        assertThrowsAssertion(() -> assertModuleNurAmFestenOrt(falscherOrt));
    }

    private static void assertThrowsAssertion(Runnable r) {
        try {
            r.run();
        } catch (AssertionError erwartet) {
            return;
        }
        throw new AssertionError("die Auswertung haette anschlagen muessen");
    }
}
