package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Zufallsdateien.PruefFormat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Gemeinsame Hilfen der Gesamtabnahme (datei-import-stufe1 T-7): ein Text in alle sechs Formate bauen, ueber die
 * Fassade laden, die XML-Gleichheit zweier Archive pruefen, die Fassungen des Scanners. Nur Testcode, nur erfundene
 * Werte.
 */
final class GesamtHilfe {

    private static final String LEERRAUM = " http://www.w3.org/XML/1998/namespace|xml:space=preserve";

    private GesamtHilfe() {
    }

    /**
     * Gleichheit ohne Werte in der Fehlermeldung: {@code assertEquals} druckt bei einem Fehlschlag beide Seiten, hier
     * stehen nur die Meldung und die Groessen (kein erkannter Wert in einer Assertion-Meldung).
     */
    static void gleichOhneWerte(Object erwartet, Object ist, String meldung) {
        assertTrue(erwartet.equals(ist), meldung + " (Hash " + erwartet.hashCode() + " gegen " + ist.hashCode() + ")");
    }

    /** Die Endung des Formats. */
    static String endung(PruefFormat f) {
        return f.name().toLowerCase(Locale.ROOT);
    }

    /** Die Fassungen des Scanners: ohne Profil und mit dem Beispielprofil (Profil B). */
    static Map<String, Function<String, List<Finding>>> fassungen() {
        Map<String, Function<String, List<Finding>>> m = new java.util.LinkedHashMap<>();
        m.put("ohne Profil", DateiTestHilfe.standard());
        m.put("Beispielprofil", DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        return m;
    }

    /** Die nicht leeren Zeilen eines Textes. */
    static List<String> zeilen(String text) {
        List<String> z = new ArrayList<>();
        for (String s : text.split("\n", -1)) {
            if (!s.isEmpty()) {
                z.add(s);
            }
        }
        return z;
    }

    /**
     * Der Text als Datei des Formats: Textformate als UTF-8, Word mit einem Absatz je nicht leerer Zeile, Excel mit
     * einer gemeinsamen Zeichenfolge je nicht leerer Zeile (Spalte A).
     */
    static byte[] datei(PruefFormat f, String text) {
        switch (f) {
            case DOCX -> {
                OoxmlBaukasten.Docx d = new OoxmlBaukasten.Docx();
                for (String z : zeilen(text)) {
                    d.absatz(z);
                }
                return d.bytes();
            }
            case XLSX -> {
                OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
                OoxmlBaukasten.Blatt blatt = x.blatt("Tabelle1");
                int nr = 1;
                for (String z : zeilen(text)) {
                    blatt.zelleText("A" + nr++, x.gemeinsam(z));
                    x.zaehleVerweis();
                }
                return x.bytes();
            }
            default -> {
                return text.getBytes(StandardCharsets.UTF_8);
            }
        }
    }

    /** Der Text der geladenen Datei: die ganze Eingabe bei Textformaten, sonst die nicht leeren Zeilen. */
    static String erwarteterText(PruefFormat f, String text) {
        return f == PruefFormat.DOCX || f == PruefFormat.XLSX ? String.join("\n", zeilen(text)) : text;
    }

    /** Schreibt die Datei in den Ordner und laedt sie ueber die Fassade. */
    static GeladeneDatei laden(Path ordner, String name, PruefFormat f, byte[] bytes) throws DateiAbgelehnt,
            IOException {
        Path datei = Files.write(ordner.resolve(name + "." + endung(f)), bytes);
        return Dateien.laden(Dateiquelle.aus(datei.toString()));
    }

    /** Alle Teile sind XML-gleich bis auf Eigenschaften und das Leerraum-Kennzeichen (G-5, G-7). */
    static void xmlGleichXlsx(byte[] original, byte[] zurueck, String id) {
        Map<String, byte[]> vorher = WordTestHilfe.teileMitJdk(original);
        Map<String, byte[]> nachher = WordTestHilfe.teileMitJdk(zurueck);
        assertEquals(List.copyOf(vorher.keySet()), List.copyOf(nachher.keySet()), id + " Teile");
        for (String name : vorher.keySet()) {
            if (name.startsWith("docProps/")) {
                continue;
            }
            assertEquals(OfficeTestHilfe.kanon(vorher.get(name)).replace(LEERRAUM, ""),
                    OfficeTestHilfe.kanon(nachher.get(name)).replace(LEERRAUM, ""), id + " " + name);
        }
    }

    /** Wie {@link #xmlGleichXlsx}, fuer Word mit der Ausnahme der Laufverteilung an Funden ueber Laeufe (G-7). */
    static void xmlGleichDocx(byte[] original, byte[] zurueck, String id, int spannende) {
        Map<String, byte[]> vorher = WordTestHilfe.teileMitJdk(original);
        Map<String, byte[]> nachher = WordTestHilfe.teileMitJdk(zurueck);
        assertEquals(List.copyOf(vorher.keySet()), List.copyOf(nachher.keySet()), id + " Teile");
        for (String name : vorher.keySet()) {
            if (name.startsWith("docProps/")) {
                continue;
            }
            if (name.equals("word/document.xml")) {
                assertEquals(WordTestHilfe.aufbau(vorher.get(name)), WordTestHilfe.aufbau(nachher.get(name)),
                        id + " Aufbau");
                List<List<String>> a = WordTestHilfe.laufTexte(vorher.get(name));
                List<List<String>> b = WordTestHilfe.laufTexte(nachher.get(name));
                assertEquals(a.size(), b.size(), id + " Absaetze");
                int abweichend = 0;
                for (int i = 0; i < a.size(); i++) {
                    assertEquals(String.join("", a.get(i)), String.join("", b.get(i)), id + " Absatztext " + i);
                    if (!a.get(i).equals(b.get(i))) {
                        abweichend++;
                    }
                }
                assertTrue(abweichend <= spannende, id + ": abweichende Absaetze " + abweichend + " > " + spannende);
            } else {
                assertEquals(OfficeTestHilfe.kanon(vorher.get(name)).replace(LEERRAUM, ""),
                        OfficeTestHilfe.kanon(nachher.get(name)).replace(LEERRAUM, ""), id + " " + name);
            }
        }
    }

    /** Zahl der Funde, die ueber mindestens zwei Segmente (Textabschnitte) einer Einheit reichen (G-7). */
    static int spannende(Auszug a, List<Finding> funde) {
        int zahl = 0;
        for (Finding f : funde) {
            int u = 0;
            while (u + 1 < a.einheiten().size() && GrenzenHilfe.einheitAnfang(a, u + 1) <= f.start()) {
                u++;
            }
            int pos = GrenzenHilfe.einheitAnfang(a, u);
            int beruehrt = 0;
            for (Einheit.Stueck s : a.einheiten().get(u).stuecke()) {
                int bis = pos + s.text().length();
                if (!s.trennstelle() && pos < f.end() && bis > f.start()) {
                    beruehrt++;
                }
                pos = bis;
            }
            if (beruehrt >= 2) {
                zahl++;
            }
        }
        return zahl;
    }
}
