package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateiformat;
import de.skillshield.ui.logik.Texte;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Die Anleitung fuer die IT {@code docs/betrieb/texterkennung-it-anleitung.md} (datei-import-screenshots T-14; AK-80,
 * AK-81, N-157 Nr. 2, G-113, G-114, G-120, G-124): Pflichtabschnitte vorhanden, Version, fester Ort, Herkunft und
 * Groesse von {@code jnidispatch.dll}, Rechte und Besitzer mit Pruefbefehl, Wechsel der Java-Fassung, Ablauf "laeuft
 * die Texterkennung?" ohne echte Daten, Verhalten bei fehlender Installation mit wortgleichen Meldungen, Wirkung eines
 * Versionswechsels und die Vorkehrungen gegen Absturzberichte. <b>Keine Pruefsumme steht im Text</b> (nur der
 * Verweis auf {@code messung-t2.txt}, Abschnitte 2 und 6a), keine Ziffernkette ab neun Stellen, keine echten Daten.
 * Die Anleitung gehoert nicht zum Auslieferungsordner (zehn Dateien). Der Test liest nur Dateien; Gegenproben zeigen,
 * dass jede Pruefung an einem schlechten Text anschlaegt.
 */
class TexterkennungAnleitungTest {

    private static final Path QUELLE = Path.of("..", "docs", "betrieb", "texterkennung-it-anleitung.md");
    private static final Path PAKETBAU = Path.of("src", "test", "java", "de", "skillshield", "app", "paket",
            "PaketBauSchritt.java");

    /** Die Ueberschriften zweiter Ebene in der Reihenfolge der Anleitung (gefaltet). */
    static final List<String> UEBERSCHRIFTEN = List.of("Wofuer diese Anleitung ist",
            "Was am festen Ort liegen muss", "Herkunft und Pruefsummen", "Java-Fassung wechseln",
            "Laeuft die Texterkennung?", "Wenn etwas fehlt",
            "Version wechseln oder Modelle tauschen (G-114)", "Abstuerze und Absturzberichte (G-113)",
            "Was nicht geprueft ist");

    /** Zitate der Anleitung, die kein Text des Programms sind. */
    private static final Set<String> FREMDE_ZITATE = Set.of("Bilder und Screenshots", "Standard", "schnell",
            "Wenn etwas fehlt");

    private static final Pattern PRUEFSUMME = Pattern.compile("(?i)\\b[0-9a-f]{32,}\\b");
    private static final Pattern ZIFFERNKETTE = Pattern.compile("\\d(?:[ .\\-/]?\\d){8,}");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Pattern IPV4 = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b");

    private static String anleitung() throws IOException {
        assertTrue(Files.isRegularFile(QUELLE), "die Anleitung fehlt");
        return Files.readString(QUELLE, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    // ------------------------------------------------------------------ Hilfen (rein, an Gegenproben geprueft)

    /** Findet eine Pruefsumme (ab 32 Hexzeichen am Stueck) und eine Ziffernkette ab neun Stellen im Text. */
    static List<String> zahlenverstoesse(String text) {
        List<String> v = new ArrayList<>();
        if (PRUEFSUMME.matcher(text).find()) {
            v.add("eine Pruefsumme steht im Text");
        }
        if (ZIFFERNKETTE.matcher(text).find()) {
            v.add("eine Ziffernkette ab neun Stellen steht im Text");
        }
        return v;
    }

    /** Hinweise auf echte Daten: eine E-Mail-Adresse oder eine IPv4-Adresse im Text. */
    static List<String> echteDaten(String text) {
        List<String> v = new ArrayList<>();
        if (EMAIL.matcher(text).find()) {
            v.add("E-Mail-Adresse");
        }
        if (IPV4.matcher(text).find()) {
            v.add("IPv4-Adresse");
        }
        return v;
    }

    // ------------------------------------------------------------------ Pflichtabschnitte (AK-80)

    @Test
    void diePflichtabschnittesindDa_inDerReihenfolgeDerAnleitung() throws IOException {
        String text = anleitung();
        assertTrue(text.startsWith("# "), "Hauptueberschrift");
        assertEquals(UEBERSCHRIFTEN, ErsteSchritteTest.ueberschriften(text), "Ueberschriften zweiter Ebene");
    }

    @Test
    void ortVersionUndHerkunft_sindGenannt() throws IOException {
        String text = anleitung();
        assertEquals(List.of(), ErsteSchritteTest.fehlende(text, List.of("Tesseract **v5.4.0**",
                "C:\\Program Files\\Tesseract-OCR\\", "libtesseract-5.dll", "deu.traineddata", "eng.traineddata",
                "`tessdata`", "jnidispatch.dll", "jna-5.19.1.jar", "com/sun/jna/win32-x86-64/jnidispatch.dll",
                "273 408 Byte", "Apache-2.0", "UB Mannheim", "Fassung \u201EStandard\u201C",
                "lokales Erkennungsmodell", "lokales neuronales Netz")), "Ort, Version, Herkunft");
    }

    @Test
    void keinePruefsummeImText_nurDerVerweisAufDieMessung() throws IOException {
        String text = anleitung();
        assertEquals(List.of(), zahlenverstoesse(text), "Zahlen im Text");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(text, List.of(
                "docs/features/datei-import-screenshots/messung-t2.txt", "Abschnitt 2", "Abschnitt 6a",
                "Get-FileHash -Algorithm SHA256")), "Verweis statt Pruefsumme");
        // die Messung, auf die verwiesen wird, gibt es und sie nennt die beiden Abschnitte
        Path messung = Path.of("..", "docs", "features", "datei-import-screenshots", "messung-t2.txt");
        assertTrue(Files.isRegularFile(messung), "messung-t2.txt");
        String m = Files.readString(messung, StandardCharsets.UTF_8);
        assertTrue(m.contains("\n2. Tesseract am festen Ort") && m.contains("\n6a. jnidispatch.dll"),
                "Abschnitte 2 und 6a stehen in der Messung");
    }

    @Test
    void dieRechtepruefungEntfaellt_g120SagtWasGeprueftWird_installationspaketT3() throws IOException {
        // Der Abschnitt "Besitzer und Rechte" und G-124 entfallen (OF-4); G-120 ist neu gefasst.
        String text = anleitung();
        assertFalse(text.contains("Besitzer und Rechte"), "der Abschnitt ist weg");
        assertFalse(text.contains("ERSTELLER-BESITZER") || text.contains("icacls") || text.contains("Get-Acl"),
                "keine Anleitung zu Besitzer und Rechten mehr");
        assertFalse(text.contains("G-124"), "G-124 entfaellt");
        String abschnitt = ErsteSchritteTest.abschnitt(text, "Herkunft und Pruefsummen");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("G-120", "Vorhandensein und Groesse",
                "nicht Inhalt, Rechte oder Besitzer", "Der Programmordner ist fuer den Anwender schreibbar",
                "`Stand.txt`")), "G-120 neu");
    }

    @Test
    void javaWechsel_g113_g114_ablaufUndFehlendeInstallation_stehenDa() throws IOException {
        String text = anleitung();
        assertEquals(List.of(), ErsteSchritteTest.fehlende(ErsteSchritteTest.abschnitt(text, "Java-Fassung wechseln"),
                List.of("Temurin 21.0.13", "BildLeserIT", "bei jedem Wechsel der Java-Fassung vor dem Ausrollen die "
                + "Tests laufen", "Stolperdraht zu den Bildlesern")), "Java-Fassung");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(ErsteSchritteTest.abschnitt(text,
                "Laeuft die Texterkennung?"), List.of("ohne echte Daten", "erfundenen Satz", "als PNG",
                "SkillShield.cmd", "Nehmen Sie niemals ein echtes Bild", "skillshield.texterkennung.pflicht=true")),
                "Ablauf");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(ErsteSchritteTest.abschnitt(text, "Wenn etwas fehlt"),
                List.of("jedem lesbaren Bild", "kein gueltiges Dokument", "nie einen Pfad", "G-116")),
                "fehlende Installation");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(ErsteSchritteTest.abschnitt(text,
                "Version wechseln oder Modelle tauschen (G-114)"), List.of("Wiederholen Sie nach jedem Wechsel die "
                + "Guetemessung", "BildGueteTest", "-Dskillshield.guete.voll=true", "messung-t13.txt",
                "G-121 bis G-123")), "Wirkung eines Versionswechsels");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(ErsteSchritteTest.abschnitt(text,
                "Abstuerze und Absturzberichte (G-113)"), List.of("javaw.exe", "Lokale Speicherabbilder",
                "Hochladen von Berichten", "Windows-Fehlerberichterstattung", "Klartext enthalten",
                "-XX:ErrorFile", "Speicherabbild der Java-Laufzeit")), "Absturzberichte");
    }

    // ------------------------------------------------------------------ Meldungen und Quellen

    @Test
    void jedesZitatDerAnleitungIstEinTextDesProgramms_oderEinBekannterName() throws Exception {
        String text = anleitung();
        List<String> texte = DateiAnleitungTest.programmTexte();
        texte.add(Texte.dateiGeladen(Dateiformat.PNG, 1));
        List<String> zitate = ErsteSchritteTest.zitate(text);
        List<String> falsch = new ArrayList<>();
        for (String zitat : zitate) {
            if (!FREMDE_ZITATE.contains(zitat.strip()) && !DateiAnleitungTest.imProgramm(zitat, texte)) {
                falsch.add(zitat);
            }
        }
        assertEquals(List.of(), falsch, "Zitate, die es im Programm nicht gibt");
        assertTrue(zitate.size() >= 8, "Zahl der Zitate: " + zitate.size());
        assertTrue(zitate.contains("Die Texterkennung ist nicht verf\u00FCgbar"), "M-24 ist zitiert");
        assertTrue(zitate.contains("Die Texterkennung ist fehlgeschlagen"), "M-27 ist zitiert");
    }

    @Test
    void dieAnleitungBleibtImRepository_derAuslieferungsordnerHatNurDieZehnDateien() throws IOException {
        String bau = Files.readString(PAKETBAU, StandardCharsets.UTF_8);
        assertFalse(bau.contains("texterkennung-it-anleitung"), "die IT-Anleitung wird nicht ins Paket kopiert");
        assertTrue(bau.contains("\"Anleitung-Dateien.txt\", \"dateien-anleitung.md\""), "die Anleitung der Anwender");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(anleitung(), List.of(
                "gehoert **nicht** zum Auslieferungsordner der Anwender",
                "Der Auslieferungsordner bleibt bei zehn Dateien")), "die Anleitung sagt es selbst");
    }

    @Test
    void keineEchtenDaten_keinePflichtwerteKeineTicketzeilen() throws IOException {
        String text = anleitung();
        assertEquals(List.of(), echteDaten(text), "echte Daten");
        assertTrue(text.contains("Alle Beispiele sind erfunden"), "die Beispiele sind erfunden");
        for (String pflicht : ReferenzTicketStand.PFLICHT_SCHUTZ) {
            assertFalse(text.contains(pflicht), "ein Pflichtwert steht in der Anleitung");
        }
        for (String zeile : ReferenzTicketStand.ticket().lines().map(String::strip).filter(z -> z.length() >= 20)
                .toList()) {
            assertFalse(text.contains(zeile), "eine Zeile des Referenz-Tickets steht in der Anleitung");
        }
        // nur die erfundene Domain des Projekts darf als Servername vorkommen
        assertTrue(text.contains("srv-test01.kvbsp.local"), "das Beispiel nutzt die erfundene Domain");
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_einePruefsummeEineZiffernketteUndEchteDatenSchlagenAn() {
        String hex = "5a7ff949".repeat(8);
        assertEquals(List.of("eine Pruefsumme steht im Text"), zahlenverstoesse("SHA-256 " + hex));
        assertEquals(List.of("eine Ziffernkette ab neun Stellen steht im Text"),
                zahlenverstoesse("Nummer " + "7".repeat(9)));
        assertEquals(List.of(), zahlenverstoesse("273 408 Byte, Temurin 21.0.13, v5.4.0, 5.19.1"));
        assertEquals(List.of("E-Mail-Adresse"), echteDaten("schreiben an anna.beispiel@example.org"));
        assertEquals(List.of("IPv4-Adresse"), echteDaten("Server 192.0.2.10 antwortet"));
        assertEquals(List.of(), echteDaten("Java 21.0.13 und Version 5.19.1"));
        assertEquals(List.of("Telefon"), ErsteSchritteTest.fehlende("Mail und Fax", List.of("Telefon")));
    }
}
