package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.jna.NativeLibrary;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * [T] Vorab-Messung der Texterkennung ueber JNA (datei-import-screenshots T-2, Weg B, D-23; V-4, V-5, V-6, V-13; N-3
 * Nr. 5): Grundaufruf mit einem im Test gezeichneten Bild, TSV, Pruefung der Funktionen der C-Schnittstelle, Frist und
 * Fehlerfaelle mit Kopien unter {@code target}. Braucht Tesseract mit {@code deu} und {@code eng} am festen Ort
 * ({@link TesseractOrt}); fehlt es, werden die Tests als "uebersprungen" gezaehlt (Plan Kap. 14: [T]-Tests getrennt
 * gezaehlt), nie als bestanden. {@code jnidispatch.dll} kommt als Kopie unter {@code target} (der feste Ort enthaelt
 * sie nicht). Gefaehrliche Eingaben (beschaedigte Modelle, winzige Bilder) laufen nicht hier, sondern in der zweiten
 * JVM der Spurenmessung, damit ein Absturz der nativen Bibliothek nicht den Testlauf beendet. Der Test schreibt nur
 * unter {@code target}. Die Messwerte stehen in {@code target/datei-messung/tesseract-vorab.txt}.
 */
class TesseractVorabMessungTest {

    private static final Path ARBEIT = Path.of("target", "datei-messung", "tesseract-vorab");
    private static final List<String> BERICHT = new ArrayList<>();

    private static TessCApi api;

    @BeforeAll
    static void laden() throws Exception {
        Assumptions.assumeTrue(TesseractOrt.vorhanden(), "Tesseract mit deu und eng liegt nicht am festen Ort");
        Files.createDirectories(ARBEIT);
        TesseractProbe.jnaEinstellen(TesseractOrt.jnidispatchKopie(ARBEIT.resolve("jna-ort")));
        api = TesseractProbe.laden(TesseractOrt.bibliothek());
    }

    @AfterAll
    static void schreiben() throws IOException {
        if (BERICHT.isEmpty()) {
            return; // Lauf uebersprungen: eine vorhandene Messdatei nicht ueberschreiben
        }
        Files.createDirectories(ARBEIT);
        Files.write(ARBEIT.resolveSibling("tesseract-vorab.txt"), (String.join("\n", BERICHT) + "\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    private static String ohneLeerraum(String s) {
        return s.replaceAll("\\s+", " ").strip();
    }

    @Test
    void version_istTesseractFuenf() {
        String v = api.TessVersion();
        BERICHT.add("TessVersion: " + v);
        assertTrue(v.startsWith("v5.") || v.startsWith("5."), "Hauptversion 5 wie im Plan: " + v);
    }

    @Test
    void grundaufruf_erkenntDenGezeichnetenProbetextMitDeutschUndEnglisch() {
        TesseractProbe.Ergebnis e = TesseractProbe.erkennen(api, TesseractOrt.tessdata(), "deu+eng",
                MessBild.standard(), true, 0);
        BERICHT.add("Grundaufruf: " + e);
        BERICHT.add("Text: " + ohneLeerraum(e.text()));
        assertEquals(0, e.initCode());
        assertEquals(0, e.erkennenCode());
        String t = ohneLeerraum(e.text());
        assertTrue(t.contains("Server") && t.contains("Zertifikat"), "Probezeile 1 erkannt: " + t);
        assertTrue(t.contains("Konto") && t.contains("gesperrt"), "Probezeile 2 erkannt: " + t);
        assertTrue(e.sicherheit() > 50, "mittlere Sicherheit " + e.sicherheit());
    }

    @Test
    void tsv_hatKeineKopfzeile_ersteZeileIstDieSeite_wortzeilenTragenSicherheitUndZeile() {
        TesseractProbe.Ergebnis e = TesseractProbe.erkennen(api, TesseractOrt.tessdata(), "deu+eng",
                MessBild.standard(), true, 0);
        String[] zeilen = e.tsv().split("\\R");
        // gemessen: Die C-Funktion liefert keine Kopfzeile, die erste Zeile ist die der Seite (Stufe 1)
        BERICHT.add("TSV: " + zeilen.length + " Zeilen, erste Zeile " + zeilen[0]);
        assertTrue(zeilen[0].startsWith("1\t1\t0\t0\t0\t0\t"), "keine Kopfzeile, erste Zeile ist die Seite");
        int woerter = 0;
        for (String z : zeilen) {
            String[] f = z.split("\t", -1);
            if (f.length == 12 && f[0].equals("5") && !f[11].isBlank()) {
                woerter++;
                assertTrue(Double.parseDouble(f[10]) >= 0, "Sicherheit je Wort");
                assertTrue(Integer.parseInt(f[4]) >= 1, "Zeilennummer je Wort");
            }
        }
        BERICHT.add("TSV Wortzeilen: " + woerter);
        assertTrue(woerter >= 8, "Woerter: " + woerter);
    }

    @Test
    void v5_alleBenutztenFunktionenGibtEsInDerProgrammbibliothek() {
        NativeLibrary lib = NativeLibrary.getInstance(TesseractOrt.bibliothek().toString());
        List<String> fehlend = new ArrayList<>();
        for (java.lang.reflect.Method m : TessCApi.class.getDeclaredMethods()) {
            try {
                lib.getFunction(m.getName());
            } catch (UnsatisfiedLinkError e) {
                fehlend.add(m.getName());
            }
        }
        BERICHT.add("V-5 Funktionen: " + TessCApi.class.getDeclaredMethods().length + " geprueft, fehlend " + fehlend);
        assertEquals(List.of(), fehlend);
    }

    @Test
    void v5_fristAmMonitor_brichtDieErkennungAbOderMachtSieKuerzer() {
        MessBild.Bild gross = MessBild.gross(45);
        TesseractProbe.Ergebnis ohne = TesseractProbe.erkennen(api, TesseractOrt.tessdata(), "deu+eng", gross, true,
                0);
        TesseractProbe.Ergebnis mit = TesseractProbe.erkennen(api, TesseractOrt.tessdata(), "deu+eng", gross, true,
                50);
        BERICHT.add("V-5 Frist " + gross + ": ohne Frist " + ohne + ", mit 50 ms " + mit);
        assertEquals(0, ohne.erkennenCode());
        assertNotEquals(0, mit.erkennenCode(), "mit 50 ms Frist meldet Recognize einen Abbruch");
        assertTrue(mit.nanos() < ohne.nanos(), "der Abbruch spart Zeit: " + mit.nanos() + " gegen " + ohne.nanos());
    }

    @Test
    void fehlerfall_leererModellordner_initialisierungSchlaegtFehl() throws IOException {
        Path leer = Files.createDirectories(ARBEIT.resolve("leer"));
        TesseractProbe.Ergebnis e = TesseractProbe.erkennen(api, leer, "deu+eng", MessBild.standard(), true, 0);
        BERICHT.add("Fehler leerer Ordner: " + e);
        assertNotEquals(0, e.initCode());
    }

    @Test
    void fehlerfall_einModellFehlt_tesseractMachtMitDerAnderenSpracheWeiter() throws IOException {
        Path nurEng = Files.createDirectories(ARBEIT.resolve("nur-eng"));
        Files.copy(TesseractOrt.tessdata().resolve("eng.traineddata"), nurEng.resolve("eng.traineddata"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        TesseractProbe.Ergebnis beide = TesseractProbe.erkennen(api, nurEng, "deu+eng", MessBild.standard(), true, 0);
        TesseractProbe.Ergebnis eine = TesseractProbe.erkennen(api, nurEng, "eng", MessBild.standard(), true, 0);
        BERICHT.add("Fehler deu fehlt: deu+eng " + beide + "; nur eng " + eine);
        // Gemessen: Die Initialisierung liefert 0, obwohl deu fehlt (nur eng geladen). Darum prueft das Produkt vor dem
        // Initialisieren die Dateien (D-23 Pruefreihenfolge Nr. 2) und danach die Liste der geladenen Sprachen.
        assertEquals(0, beide.initCode(), "Tesseract meldet keinen Fehler, wenn nur eines der Modelle fehlt");
        assertEquals(List.of("eng"), beide.sprachen(), "geladen ist nur eng: die Liste der Sprachen verraet es");
        assertEquals(0, eine.initCode(), "eng allein geht");
    }

    @Test
    void grundaufruf_beideModelleSindGeladen() {
        TesseractProbe.Ergebnis e = TesseractProbe.erkennen(api, TesseractOrt.tessdata(), "deu+eng",
                MessBild.standard(), true, 0);
        BERICHT.add("Geladene Sprachen deu+eng: " + e.sprachen());
        assertEquals(List.of("deu", "eng"), e.sprachen().stream().sorted().toList());
    }

    @Test
    void fehlerfall_bibliothekFehlt_laedtNicht() {
        Path nichtDa = ARBEIT.resolve("gibt-es-nicht").resolve("libtesseract-5.dll");
        assertThrows(UnsatisfiedLinkError.class, () -> TesseractProbe.laden(nichtDa));
    }
}
