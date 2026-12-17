package de.skillshield.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateien;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Wächter der Dateiauswahl (datei-import-stufe1 T-3, D-29, OF-2, Plan Kap. 7): {@code JFileChooser},
 * {@code getSelectedFile}, {@code FileChooser.readOnly} und {@code BasicFileChooserUI} stehen nur in
 * {@code DateiAuswahl.java}, dort mit genauen Zahlen; ein Datei-Objekt kommt im Quelltext nirgends vor. In keiner
 * Quelle von {@code skillshield-ui} und {@code skillshield-app} stehen der native Dialog, die Dateisicht des Systems,
 * der Dateilisten-Import des Ziehens und Ablegens (gestrichen, G-23), ZIP- und XML-Klassen und die Pakete
 * {@code text}, {@code office} und {@code export} des Moduls {@code io}: Die Oberfläche kennt nur die Fassade. Der
 * Test ergänzt den {@code QuelltextWaechterTest}, den er nicht lockert (dort ist keine Ausnahme nötig). Geprüft wird
 * jedes Vorkommen als Teilstring, auch in Kommentaren; die Selbsttests zeigen, dass jede Regel anschlägt.
 */
class DateiauswahlWaechterTest {

    private static final Path UI = Path.of("src", "main", "java");
    private static final Path APP = Path.of("..", "skillshield-app", "src", "main", "java");
    /** Der Pfad der Auswahl relativ zur Quelltextwurzel des Moduls ui (nicht nur der Dateiname). */
    private static final String AUSWAHL = "de/skillshield/ui/swing/DateiAuswahl.java";

    /**
     * Die einzigen berechtigten Vorkommen von {@code java.io.} (Pfad zu Zahl; Vorkommen als Teilstring): zwei
     * {@code IOException} der Zwischenablage-Klassen und ein {@code PrintStream} des Startprogramms. Neue Fundstellen
     * sind Verstöße. {@code toFile(} ist nirgends erlaubt.
     */
    static final Map<String, Integer> JAVA_IO_AUSNAHMEN = Map.of(
            "de/skillshield/ui/swing/AwtZwischenablage.java", 1,
            "de/skillshield/ui/swing/Textaktionen.java", 1,
            "de/skillshield/app/SkillShieldApp.java", 1);

    /** Nur in {@code DateiAuswahl.java}, dort genau so oft (Vorkommen als Teilstring, auch in Kommentaren). */
    static final Map<String, Integer> NUR_IN_AUSWAHL = Map.of("JFileChooser", 10, "getSelectedFile", 2,
            "FileChooser.readOnly", 2, "BasicFileChooserUI", 3);

    /** In keiner Quelle von ui und app. */
    static final List<String> VERBOTEN = List.of("FileDialog", "FileSystemView", "javaFileListFlavor",
            "TransferSupport", "java.io.File", "new File(", "toFile(", "java.util.zip", "javax.xml",
            "de.skillshield.io.office",
            "de.skillshield.io.text", "de.skillshield.io.export",
            // Erweitert durch datei-import-screenshots T-11 (N-113 Nr. 8): auch das Paket der Bildverarbeitung bleibt
            // in io. Sein Name wird aus dem Paket der Fassade gebildet, weil der BildBibliothekWaechterTest (app)
            // das Paket in Testquellen von ui nicht als Wortlaut zulässt und nicht gelockert wird.
            Dateien.class.getPackageName() + ".bild");

    private static int zaehle(String text, String wort) {
        int anzahl = 0;
        for (int i = text.indexOf(wort); i >= 0; i = text.indexOf(wort, i + wort.length())) {
            anzahl++;
        }
        return anzahl;
    }

    /** Die Verstöße einer Quelle: verbotene Wörter überall, die Auswahl-Wörter nur in der Auswahl und genau gezählt. */
    static List<String> verstoesse(String datei, String text) {
        List<String> liste = new ArrayList<>();
        for (String wort : VERBOTEN) {
            if (zaehle(text, wort) > 0) {
                liste.add(datei + ": " + wort);
            }
        }
        int ioErwartet = JAVA_IO_AUSNAHMEN.getOrDefault(datei, 0);
        int ioGefunden = zaehle(text, "java.io.");
        if (ioGefunden != ioErwartet) {
            liste.add(datei + ": java.io. " + ioGefunden + "x statt " + ioErwartet + "x");
        }
        for (Map.Entry<String, Integer> regel : NUR_IN_AUSWAHL.entrySet()) {
            int erwartet = datei.equals(AUSWAHL) ? regel.getValue() : 0;
            int gefunden = zaehle(text, regel.getKey());
            if (gefunden != erwartet) {
                liste.add(datei + ": " + regel.getKey() + " " + gefunden + "x statt " + erwartet + "x");
            }
        }
        return liste;
    }

    private static List<Path> quellen(Path wurzel) throws IOException {
        try (Stream<Path> s = Files.walk(wurzel)) {
            return s.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void dieQuellenVonUiUndAppEnthaltenNurDieErlaubtenVorkommen() throws IOException {
        List<Path> ui = quellen(UI);
        List<Path> app = quellen(APP);
        assertTrue(ui.size() >= 30, "Quelltext der Oberfläche nicht gefunden: Test läuft am falschen Ort");
        assertFalse(app.isEmpty(), "Quelltext der App nicht gefunden");
        assertTrue(ui.stream().anyMatch(p -> relativ(UI, p).equals(AUSWAHL)));

        List<String> alle = new ArrayList<>();
        for (Path datei : ui) {
            alle.addAll(verstoesse(relativ(UI, datei), Files.readString(datei, StandardCharsets.UTF_8)));
        }
        for (Path datei : app) {
            alle.addAll(verstoesse(relativ(APP, datei), Files.readString(datei, StandardCharsets.UTF_8)));
        }
        assertEquals(List.of(), alle);
    }

    /** Der Pfad der Quelle relativ zur Wurzel, mit Schrägstrichen. */
    private static String relativ(Path wurzel, Path datei) {
        return wurzel.relativize(datei).toString().replace('\\', '/');
    }

    @Test
    void esGibtGenauEineKlasseMitDemDateidialog() throws IOException {
        List<String> mit = new ArrayList<>();
        for (Path datei : quellen(UI)) {
            if (Files.readString(datei, StandardCharsets.UTF_8).contains("JFileChooser")) {
                mit.add(relativ(UI, datei));
            }
        }
        for (Path datei : quellen(APP)) {
            if (Files.readString(datei, StandardCharsets.UTF_8).contains("JFileChooser")) {
                mit.add(relativ(APP, datei));
            }
        }
        assertEquals(List.of(AUSWAHL), mit);
    }

    @Test
    void dieAusnahmeHaengtAmPfadNichtNurAmDateinamen() {
        StringBuilder genau = new StringBuilder();
        for (Map.Entry<String, Integer> e : NUR_IN_AUSWAHL.entrySet()) {
            genau.append((e.getKey() + "\n").repeat(e.getValue()));
        }
        assertEquals(List.of(), verstoesse(AUSWAHL, genau.toString()));
        assertFalse(verstoesse("de/skillshield/ui/logik/DateiAuswahl.java", genau.toString()).isEmpty(),
                "gleicher Dateiname in einem anderen Paket bekommt die Ausnahme nicht");
        assertFalse(verstoesse("de/skillshield/app/DateiAuswahl.java", genau.toString()).isEmpty());
    }

    @Test
    void javaIoUndToFileSindNurAnDenBenanntenStellenErlaubt() {
        assertFalse(verstoesse("de/skillshield/ui/swing/Fremd.java", "import java.io.Reader;").isEmpty());
        assertFalse(verstoesse(AUSWAHL, "import java.io.IOException;").isEmpty(), "auch in der Auswahl nicht");
        assertFalse(verstoesse("de/skillshield/ui/swing/Fremd.java", "x.toFile();").isEmpty());
        assertFalse(verstoesse(AUSWAHL, "x.toFile();").isEmpty());
        for (Map.Entry<String, Integer> e : JAVA_IO_AUSNAHMEN.entrySet()) {
            assertEquals(List.of(), verstoesse(e.getKey(), "import java.io.IOException;"), e.getKey());
            assertFalse(verstoesse(e.getKey(), "import java.io.IOException;\nimport java.io.Reader;").isEmpty(),
                    e.getKey() + ": ein zweites Vorkommen schlägt an");
        }
    }

    // ------------------------------------------------------------------ Selbsttests

    @Test
    void selbsttest_jedeVerboteneZeichenfolgeWirdErkannt() {
        for (String wort : VERBOTEN) {
            assertFalse(verstoesse("Beliebig.java", "// " + wort + "\nclass A { }").isEmpty(), wort);
            assertFalse(verstoesse(AUSWAHL, "class A { String s = \"" + wort + "\"; }").isEmpty(), wort);
        }
    }

    @Test
    void selbsttest_dieAuswahlWoerterSindNurInDerAuswahlErlaubt() {
        for (String wort : NUR_IN_AUSWAHL.keySet()) {
            assertFalse(verstoesse("Fremd.java", "class A { Object o = " + wort + "; }").isEmpty(), wort);
        }
        StringBuilder genau = new StringBuilder();
        for (Map.Entry<String, Integer> e : NUR_IN_AUSWAHL.entrySet()) {
            genau.append((e.getKey() + "\n").repeat(e.getValue()));
        }
        assertEquals(List.of(), verstoesse(AUSWAHL, genau.toString()), "genau die erlaubte Zahl");
    }

    @Test
    void selbsttest_einVorkommenZuvielOderZuWenigInDerAuswahlSchlaegtAn() {
        StringBuilder genau = new StringBuilder();
        for (Map.Entry<String, Integer> e : NUR_IN_AUSWAHL.entrySet()) {
            genau.append((e.getKey() + "\n").repeat(e.getValue()));
        }
        assertFalse(verstoesse(AUSWAHL, genau + "JFileChooser").isEmpty(), "eins zu viel");
        assertFalse(verstoesse(AUSWAHL, genau.toString().replaceFirst("getSelectedFile", "")).isEmpty(),
                "eins zu wenig");
        assertFalse(verstoesse(AUSWAHL, "").isEmpty(), "leere Auswahl-Datei hat zu wenige Vorkommen");
    }

    @Test
    void selbsttest_einSauberesFremdesQuelltextstueckHatKeineVerstoesse() {
        assertEquals(List.of(), verstoesse("Sauber.java", "import java.util.List;\nclass A { List<String> l; }"));
    }
}
