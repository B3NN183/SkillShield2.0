package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.export.Ersetzung;
import de.skillshield.io.export.Ersetzungsplan;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Unabhaengige Gegenprobe der gespeicherten {@code .docx} (datei-import-stufe1 T-5; AK-31, AK-32, AK-33, AK-57, D-23,
 * V-7): JDK-ZIP und JDK-DOM lesen die Bytes, die das Produkt schreibt; die Eigenschaften sind leer, die Huelle ist
 * fest, unveraenderte Teile sind byte-gleich, und die Gegenprobe im Produkt lehnt Abweichungen ab (M-17). Alle Daten
 * sind erfunden.
 */
class WordGegenprobeTest {

    private static final String MARKE = "gegenprobe-8a4f@example.org";

    private static byte[] mitMarken() {
        return new OoxmlBaukasten.Docx().kern("creator", MARKE).kern("lastModifiedBy", MARKE).kern("title", MARKE)
                .kern("subject", MARKE).kern("keywords", MARKE).kern("category", MARKE).kern("description", MARKE)
                .app("Company", MARKE).app("Manager", MARKE).eigene("Projekt", MARKE)
                .absatz("Gemeldet von " + MARKE).kopfzeile("default", "Kopf").fusszeile("default", "Fuss")
                .fussnote("Absatz", "Notiz").hyperlink("Q ", "T", "https://example.org/x").bytes();
    }

    private static byte[] pseudonymisieren(byte[] docx) throws Exception {
        Auszug a = WordTestHilfe.auszug(docx);
        List<Finding> funde = new java.util.ArrayList<>();
        int pos = 0;
        for (Einheit e : a.einheiten()) {
            for (Finding f : de.skillshield.io.DateiTestHilfe.standard().apply(e.text())) {
                funde.add(new Finding(f.type(), f.originalValue(), f.start() + pos, f.end() + pos, f.confidence(),
                        f.source()));
            }
            pos += e.text().length() + 1;
        }
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);
        return a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());
    }

    // ------------------------------------------------------------------ AK-31

    @Test
    void keineMarkeSteht_wederRohNochEntpackt_wederUtf8NochUtf16() throws Exception {
        byte[] aus = pseudonymisieren(mitMarken());

        assertFalse(OfficeTestHilfe.enthaelt(aus, MARKE), "roh");
        for (Map.Entry<String, byte[]> teil : WordTestHilfe.teileMitJdk(aus).entrySet()) {
            assertFalse(OfficeTestHilfe.enthaelt(teil.getValue(), MARKE), "entpackt " + teil.getKey());
            assertFalse(OfficeTestHilfe.enthaelt(teil.getValue(), "gegenprobe-8a4f"), "Teil " + teil.getKey());
        }
    }

    @Test
    void dieEigenschaftsteileSindLeereWurzelelementeUndBleibenImArchiv() throws Exception {
        byte[] docx = mitMarken();
        Map<String, byte[]> vorher = WordTestHilfe.teileMitJdk(docx);
        Map<String, byte[]> nachher = WordTestHilfe.teileMitJdk(pseudonymisieren(docx));

        for (String name : List.of("docProps/core.xml", "docProps/app.xml", "docProps/custom.xml")) {
            assertTrue(vorher.containsKey(name) && nachher.containsKey(name), name);
            var wurzel = WordTestHilfe.dom(nachher.get(name)).getDocumentElement();
            assertFalse(wurzel.hasChildNodes(), name + " ist ein leeres Wurzelelement");
            assertFalse(wurzel.hasAttributes() && wurzel.getAttributes().getLength() > 1
                    && name.contains("custom"), name);
        }
    }

    // ------------------------------------------------------------------ AK-32

    @Test
    void dieHuelleHatNurNamenUndInhalt_ersterJanuar1980_keinKommentarKeineZusatzfelder() throws Exception {
        byte[] docx = mitMarken();
        List<WordTestHilfe.Huelle> aus = WordTestHilfe.huelle(pseudonymisieren(docx));
        List<WordTestHilfe.Huelle> ein = WordTestHilfe.huelle(docx);

        assertEquals(ein.stream().map(WordTestHilfe.Huelle::name).toList(),
                aus.stream().map(WordTestHilfe.Huelle::name).toList(), "Reihenfolge und Namen des Originals");
        for (WordTestHilfe.Huelle h : aus.subList(0, aus.size() - 1)) {
            assertEquals(LocalDateTime.of(1980, 1, 1, 0, 0), h.zeit(), h.name());
            assertTrue(h.zusatz() == null || h.zusatz().length == 0, h.name());
            assertNull(h.kommentar(), h.name());
        }
        assertNull(aus.get(aus.size() - 1).kommentar(), "kein Archivkommentar");
    }

    @Test
    void zweimalMitGleicherAuswahlGespeichertIstByteGleich() throws Exception {
        byte[] docx = mitMarken();
        assertArrayEquals(pseudonymisieren(docx), pseudonymisieren(docx));
    }

    // ------------------------------------------------------------------ AK-33

    @Test
    void unveraenderteTeileSindByteGleich_dieGeaendertenUnterscheidenSichNurInDenErsetzungen() throws Exception {
        byte[] docx = mitMarken();
        Map<String, byte[]> vorher = WordTestHilfe.teileMitJdk(docx);
        byte[] aus = pseudonymisieren(docx);
        Map<String, byte[]> nachher = WordTestHilfe.teileMitJdk(aus);

        for (String name : vorher.keySet()) {
            if (name.startsWith("docProps/") || name.equals("word/document.xml")
                    || name.equals("word/_rels/document.xml.rels")) {
                continue;
            }
            assertArrayEquals(vorher.get(name), nachher.get(name), "byte-gleich: " + name);
        }
        assertFalse(java.util.Arrays.equals(vorher.get("word/document.xml"), nachher.get("word/document.xml")));
        // Ersetzung rueckgaengig (Platzhalter gegen Wert) und die Baeume sind gleich
        String zurueck = new String(nachher.get("word/document.xml"), StandardCharsets.UTF_8)
                .replace("[[EMAIL_1]]", MARKE);
        assertEquals(OfficeTestHilfe.kanon(vorher.get("word/document.xml")),
                OfficeTestHilfe.kanon(zurueck.getBytes(StandardCharsets.UTF_8)));
    }

    // ------------------------------------------------------------------ Gegenprobe im Produkt (D-23, V-7)

    @Test
    void weichtDerErwarteteTextAb_istDieDateiNichtGespeichert_M17() throws Exception {
        Auszug a = WordTestHilfe.auszug(mitMarken());

        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> a.schreiben(List.of(), a.text() + "!"));

        assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
        OfficeTestHilfe.ohneSpur(e, MARKE);
    }

    @Test
    void auchDerTextDesHyperlinkZielsGehoertZurGegenprobe_V7() throws Exception {
        Auszug a = WordTestHilfe.auszug(mitMarken());
        int ziel = a.text().indexOf("https://example.org/x");
        List<Ersetzung> plan = List.of(new Ersetzung(ziel, ziel + 5, "ftp"));

        // der Plan ersetzt das Ziel; stimmt der erwartete Text nicht, scheitert die Gegenprobe
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> a.schreiben(plan, a.text()));
        assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
        byte[] richtig = a.schreiben(plan, a.text().substring(0, ziel) + "ftp" + a.text().substring(ziel + 5));
        assertTrue(WordTestHilfe.text(richtig).contains("ftp://example.org/x"));
    }

    @Test
    void eineErsetzungUeberZweiEinhetenOderEineTrennstelleIstM15_ungeordnetesM17() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("eins").absatzXml(OoxmlBaukasten.Docx.lauf("a", "")
                + "<w:r><w:tab/></w:r>" + OoxmlBaukasten.Docx.lauf("b", "")).bytes();
        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals("eins\na\tb", a.text());

        assertEquals(Ablehnung.NICHT_ERSETZBAR, OfficeTestHilfe.abgelehnt(() -> a.schreiben(
                List.of(new Ersetzung(2, 7, "x")), "")).grund());
        assertEquals(Ablehnung.NICHT_ERSETZBAR, OfficeTestHilfe.abgelehnt(() -> a.schreiben(
                List.of(new Ersetzung(5, 8, "x")), "")).grund());
        assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(() -> a.schreiben(
                List.of(new Ersetzung(2, 3, "x"), new Ersetzung(1, 2, "y")), "")).grund());
        assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(() -> a.schreiben(
                List.of(new Ersetzung(0, 100, "x")), "")).grund());
    }

    @Test
    void einNichtDarstellbaresZeichenIstM18() throws Exception {
        Auszug a = WordTestHilfe.auszug(new OoxmlBaukasten.Docx().absatz("eins").bytes());

        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> a.schreiben(List.of(new Ersetzung(0, 1, "\u0001")),
                "\u0001ins"));

        assertEquals(Ablehnung.NICHT_DARSTELLBAR, e.grund());
    }
}
