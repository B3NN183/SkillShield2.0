package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.logik.Zwischenablage;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Die bekannten Grenzen G-111 und G-113 des Features datei-import-screenshots (T-14, AK-83), die sich nicht als
 * Verhalten mit einer Erkennung belegen lassen, sondern nur ueber den Quelltext, die Startoptionen und die Dokumente:
 * <b>G-111</b> (kein Einfuegen aus der Zwischenablage, keine Vorschau, kein Ziehen und Ablegen): Quelltext und
 * Schnittstelle der Zwischenablage kennen nur Text. <b>G-113</b> (Absturz des nativen Teils): Ein Absturz laesst sich
 * nicht herbeifuehren und in Java nicht abfangen (es wird absichtlich keiner ausgeloest, und keine Berichtsordner
 * von Windows werden gelesen); belegt sind die Vorkehrungen der Startdatei und die Hinweise der Anleitungen. Ob Windows
 * nach einem Absturz einen Bericht ablegt, ist <b>nicht geprueft</b>. Der Test liest nur Dateien.
 */
class BildGrenzenDokumenteTest {

    private static final Path START = Path.of("..", "skillshield-app", "src", "main", "start", "SkillShield.cmd");
    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "dateien-anleitung.md");
    private static final Path IT_ANLEITUNG = Path.of("..", "docs", "betrieb", "texterkennung-it-anleitung.md");
    private static final List<Path> HAUPTQUELLEN = List.of(
            Path.of("..", "skillshield-ui", "src", "main", "java"),
            Path.of("..", "skillshield-io", "src", "main", "java"),
            Path.of("..", "skillshield-app", "src", "main", "java"));

    /** Zeichenfolgen, die ein Bild aus der Zwischenablage, eine Vorschau oder Ziehen und Ablegen bedeuteten. */
    static final List<String> VERBOTEN = List.of("imageFlavor", "javaFileListFlavor", "DropTarget", "DnDConstants",
            "ImageIcon", "createImage(", "getSystemClipboard().getData");

    private static String lesen(Path datei) throws IOException {
        assertTrue(Files.isRegularFile(datei), "Datei fehlt: " + datei.getFileName());
        return Files.readString(datei, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** Die verbotenen Zeichenfolgen, die der Text enthaelt. */
    static List<String> verbotenes(String quelltext) {
        List<String> gefunden = new ArrayList<>();
        for (String v : VERBOTEN) {
            if (quelltext.contains(v)) {
                gefunden.add(v);
            }
        }
        return gefunden;
    }

    // ------------------------------------------------------------------ G-111

    @Test
    void bekannteGrenzeG111_keinEinfuegenAusDerZwischenablage_keineVorschau_keinZiehenUndAblegen() throws IOException {
        // die Schnittstelle der Zwischenablage kennt nur Text: setzen, lesen, leeren
        Set<String> methoden = new TreeSet<>();
        for (Method m : Zwischenablage.class.getDeclaredMethods()) {
            methoden.add(m.getName());
        }
        assertEquals(Set.of("setzeText", "leseText", "leeren"), methoden, "die Zwischenablage kennt nur Text");
        // kein Quelltext der Oberflaeche, der Dateien und der Startklasse greift ein Bild oder eine Dateiliste ab
        List<String> verstoesse = new ArrayList<>();
        int dateien = 0;
        for (Path wurzel : HAUPTQUELLEN) {
            assertTrue(Files.isDirectory(wurzel), "Quelltext fehlt: " + wurzel);
            try (Stream<Path> s = Files.walk(wurzel)) {
                for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                    dateien++;
                    for (String v : verbotenes(lesen(p))) {
                        verstoesse.add(p.getFileName() + ": " + v);
                    }
                }
            }
        }
        assertTrue(dateien > 100, "Zahl der gelesenen Quelltexte: " + dateien);
        assertEquals(List.of(), verstoesse, "G-111: kein Bild und keine Dateiliste aus der Zwischenablage");
        // die einzige Art, die das Programm aus der Zwischenablage liest, ist Text
        assertTrue(lesen(Path.of("..", "skillshield-ui", "src", "main", "java", "de", "skillshield", "ui", "swing",
                "AwtZwischenablage.java")).contains("DataFlavor.stringFlavor"), "nur Text");
        // die Anleitung sagt es in einfachen Worten
        String anleitung = ErsteSchritteTest.ascii(lesen(ANLEITUNG)).replaceAll("\\s+", " ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(anleitung, List.of(
                "Das Programm nimmt kein Bild aus der Zwischenablage", "keine Vorschau",
                "Ziehen und Ablegen geht nicht", "G-111 Kein Einfuegen aus der Zwischenablage",
                "Das Bild muss als Datei vorliegen")), "Anleitung");
    }

    @Test
    void gegenprobe_einBildAusDerZwischenablageUndEineDateilisteSchlagenAn() {
        assertEquals(List.of("imageFlavor"), verbotenes("clip.isDataFlavorAvailable(DataFlavor.imageFlavor)"));
        assertEquals(List.of("DropTarget"), verbotenes("new DropTarget(feld, listener)"));
        assertEquals(List.of(), verbotenes("clip.getData(DataFlavor.stringFlavor)"));
    }

    // ------------------------------------------------------------------ G-113

    @Test
    void bekannteGrenzeG113_einAbsturzDesNativenTeilsBeendetDasProgramm_dieVorkehrungenSindDokumentiertUndGesetzt()
            throws IOException {
        // Vorkehrung des Startwegs: keine Fehlerdatei und kein Speicherabbild der Java-Laufzeit
        String start = lesen(START);
        assertTrue(start.contains("-XX:ErrorFile=NUL"), "keine Fehlerdatei der Java-Laufzeit");
        assertTrue(start.contains("-XX:-CreateCoredumpOnCrash"), "kein Speicherabbild der Java-Laufzeit");
        assertTrue(start.contains("-jar \"%~dp0skillshield.jar\""), "es ist der Startweg des Programms");
        // Anleitung der Anwender: Grenze, Weg und Absturzbericht von Windows
        String anleitung = ErsteSchritteTest.ascii(lesen(ANLEITUNG)).replaceAll("\\s+", " ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(anleitung, List.of("G-113 Absturz der Texterkennung",
                "endet das Programm", "Die Zuordnung der Sitzung geht dann verloren",
                "Speichern Sie die pseudonymisierte Datei, bevor Sie weitere Bilder laden",
                "Windows kann nach einem Absturz einen Bericht mit Speicherinhalt ablegen, im Benutzerprofil und "
                + "unter ProgramData", "Die IT sollte das fuer das Programm per Richtlinie abschalten",
                "wurde nicht geprueft")), "Anleitung der Anwender");
        // Anleitung der IT: Speicherabbilder und Hochladen abschalten, Klartext moeglich
        String it = ErsteSchritteTest.ascii(lesen(IT_ANLEITUNG)).replaceAll("\\s+", " ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(it, List.of("Lokale Speicherabbilder fuer `javaw.exe`",
                "Nehmen Sie `javaw.exe` von der Windows-Fehlerberichterstattung aus", "unter ProgramData",
                "Ein fehlender Eintrag fuer lokale Abbilder genuegt nicht", "wie Originaldaten",
                "Hochladen von Berichten", "Windows-Fehlerberichterstattung", "Absturzberichte koennen Klartext "
                + "enthalten", "im Projekt nicht geprueft", "-XX:ErrorFile=NUL", "-XX:-CreateCoredumpOnCrash")),
                "Anleitung der IT");
    }
}
