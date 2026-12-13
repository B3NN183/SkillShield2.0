package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.export.Ersetzungsplan;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Die Einheiten einer {@code .xlsx} (datei-import-stufe1 T-6; AK-42, AK-43, AK-45, AK-46, AK-30, D-20): gemeinsame
 * Zeichenfolgen (auch mit Laeufen, verwaist, phonetisch), Inline-Texte, Text-Ergebnisse, die feste Reihenfolge,
 * Zahlen unberuehrt, Ausgeblendetes gezaehlt und ersetzt, Zeichenfolgen weder hinzugefuegt noch umgeordnet. Alle Daten
 * sind erfunden; jede erwartete Zeile wird zusaetzlich mit einem vom Produkt unabhaengigen Leser (JDK-DOM) gebildet.
 */
class ExcelAuszugTest {

    private static OoxmlBaukasten.Xlsx mappe() {
        return new OoxmlBaukasten.Xlsx();
    }

    private static byte[] ersetze(byte[] xlsx, String teil, String alt, String neu) {
        return WordAbgelehntTest.ersetzeTeil(xlsx, teil, alt, neu);
    }

    // ------------------------------------------------------------------ AK-42 Einheiten und Reihenfolge

    @Test
    void zeichenfolgenInlineTexteUndErgebnisseSindEinheitenInFesterReihenfolge() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b1 = m.blatt("Tabelle1");
        OoxmlBaukasten.Blatt b2 = m.blatt("Tabelle2");
        b1.zelleText("A1", m.gemeinsam("Erste Zeichenfolge"));
        m.zaehleVerweis();
        b1.zelleInline("B1", "Inline eins");
        b1.zelleErgebnis("A2", "Ergebnis eins");
        b2.zelleInline("A1", "Inline zwei");
        b2.zelleText("B1", m.gemeinsam("Zweite Zeichenfolge"));
        m.zaehleVerweis();
        byte[] xlsx = m.bytes();

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals(List.of("Erste Zeichenfolge", "Zweite Zeichenfolge", "Inline eins", "Ergebnis eins",
                "Inline zwei"), List.of(a.text().split("\n", -1)));
        assertEquals(a.text(), ExcelTestHilfe.textUnabhaengig(xlsx));
        assertEquals(5, a.einheiten().size());
    }

    @Test
    void eineZeichenfolgeMitFormatierungsabschnittenIstGenauEineEinheit() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsamGeteilt("fett ", "kursiv ", "normal"));
        m.zaehleVerweis();
        byte[] xlsx = m.bytes();

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals("fett kursiv normal", a.text());
        assertEquals(1, a.einheiten().size());
        assertEquals(3, a.einheiten().get(0).segmente().size());
    }

    @Test
    void eineVerwaisteZeichenfolgeIstEineEinheitUndWirdMitgeprueft() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsam("benutzt"));
        m.zaehleVerweis();
        m.gemeinsam("verwaist a@example.org");
        byte[] xlsx = m.bytes();

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals("benutzt\nverwaist a@example.org", a.text());
        assertFalse(a.resttexte().contains("verwaist a@example.org"), "eine Einheit ist nie zugleich Resttext");
    }

    @Test
    void derPhonetischeTextIstEineEigeneEinheitHinterSeinerZeichenfolge() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsam("Haupttext"));
        m.zaehleVerweis();
        b.zelleText("A2", m.gemeinsam("Nachfolger"));
        m.zaehleVerweis();
        byte[] xlsx = ersetze(m.bytes(), "xl/sharedStrings.xml", "<si><t>Haupttext</t></si>",
                "<si><t>Haupttext</t><rPh sb=\"0\" eb=\"4\"><t>Lesung eins</t></rPh><rPh sb=\"4\" eb=\"9\">"
                        + "<t>Lesung zwei</t></rPh><phoneticPr fontId=\"1\"/></si>");

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals("Haupttext\nLesung eins\nLesung zwei\nNachfolger", a.text());
        assertEquals(a.text(), ExcelTestHilfe.textUnabhaengig(xlsx));
        assertFalse(a.resttexte().contains("Lesung eins"));
    }

    @Test
    void einInlineTextMitLaeufenUndPhonetikIstEineEinheitMitEigenerPhonetik() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleInline("A1", "x");
        byte[] xlsx = ersetze(m.bytes(), "xl/worksheets/sheet1.xml", "<is><t>x</t></is>",
                "<is><r><t>vorn </t></r><r><t>hinten</t></r><rPh sb=\"0\" eb=\"1\"><t>Klang</t></rPh></is>");

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals("vorn hinten\nKlang", a.text());
        assertEquals(a.text(), ExcelTestHilfe.textUnabhaengig(xlsx));
    }

    @Test
    void leereZeichenfolgenUndLeereZellenSindKeineEinheit() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsam(""));
        m.zaehleVerweis();
        b.zelleText("A2", m.gemeinsam("da"));
        m.zaehleVerweis();
        b.zelleInline("A3", "");
        byte[] xlsx = m.bytes();

        assertEquals("da", ExcelTestHilfe.text(xlsx));
    }

    @Test
    void dieBlaetterFolgenDerReihenfolgeDerArbeitsmappeNichtDemTeilnamen() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        m.blatt("Eins").zelleInline("A1", "im ersten Teil");
        m.blatt("Zwei").zelleInline("A1", "im zweiten Teil");
        byte[] xlsx = m.bytes();
        assertEquals("im ersten Teil\nim zweiten Teil", ExcelTestHilfe.text(xlsx));

        // die Arbeitsmappe nennt das zweite Blatt zuerst
        byte[] vertauscht = ersetze(ersetze(ersetze(xlsx, "xl/workbook.xml", "r:id=\"rId1\"", "r:id=\"TMP\""),
                "xl/workbook.xml", "r:id=\"rId2\"", "r:id=\"rId1\""), "xl/workbook.xml", "r:id=\"TMP\"",
                "r:id=\"rId2\"");

        // gleiche Teile, aber die Kennungen zeigen vertauscht: rId1 ist jetzt das Blatt "Zwei" der Mappe
        assertEquals("im zweiten Teil\nim ersten Teil", ExcelTestHilfe.text(vertauscht));
    }

    @Test
    void einZellwertMitTextErgebnisHatEineNachweisbareZeileUndEinUmbruchIstEineTrennstelle() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsam("Zeile eins\nZeile zwei"));
        m.zaehleVerweis();
        byte[] xlsx = m.bytes();

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals("Zeile eins\u000BZeile zwei", a.text());
        assertEquals(a.text(), ExcelTestHilfe.textUnabhaengig(xlsx));
        assertTrue(a.ersetzbar(0, 5), "ein Fund in der ersten Zeile ist ersetzbar");
        assertFalse(a.ersetzbar(5, 12), "ein Fund ueber den Umbruch ist nicht ersetzbar (AK-38)");
        assertTrue(a.ersetzbar(11, 15));
    }

    @Test
    void einWertInEinerZeileMitUmbruchWirdErsetztUndDerUmbruchBleibtEinZeilenumbruch() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsam("Melder a@example.org\nStatus offen"));
        m.zaehleVerweis();
        byte[] xlsx = m.bytes();
        Auszug a = ExcelTestHilfe.auszug(xlsx);
        int start = a.text().indexOf("a@example.org");
        List<Finding> funde = List.of(Finding.manual(FindingType.EMAIL, "a@example.org", start, start + 13));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);

        byte[] aus = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());

        String sst = new String(WordTestHilfe.teileMitJdk(aus).get("xl/sharedStrings.xml"), StandardCharsets.UTF_8);
        assertTrue(sst.contains("Melder [[EMAIL_1]]\nStatus offen"), "der Zeilenumbruch bleibt ein Zeilenumbruch");
        assertFalse(sst.contains("\u000B"));
        assertEquals(r.text(), ExcelTestHilfe.text(aus));
    }

    // ------------------------------------------------------------------ AK-43 Zahlen

    @Test
    void zahlenDatumWahrheitsUndFehlerZellenSindKeineEinheitUndBleibenByteGleich() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsam("Text a@example.org"));
        m.zaehleVerweis();
        b.zelleZahl("B1", "4711");
        byte[] xlsx = ersetze(m.bytes(), "xl/worksheets/sheet1.xml", "</sheetData>",
                "<row r=\"5\"><c r=\"A5\" t=\"b\"><v>1</v></c><c r=\"B5\" t=\"e\"><v>#DIV/0!</v></c>"
                        + "<c r=\"C5\" t=\"d\"><v>2026-12-13T10:00:00Z</v></c><c r=\"D5\"><v>-1.5E-3</v></c></row>"
                        + "</sheetData>");
        Auszug a = ExcelTestHilfe.auszug(xlsx);
        int start = a.text().indexOf("a@example.org");
        List<Finding> funde = List.of(Finding.manual(FindingType.EMAIL, "a@example.org", start, start + 13));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);

        byte[] aus = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());

        assertEquals("Text a@example.org", a.text());
        String blatt = new String(WordTestHilfe.teileMitJdk(aus).get("xl/worksheets/sheet1.xml"),
                StandardCharsets.UTF_8);
        for (String zelle : List.of("<c r=\"B1\" s=\"1\"><v>4711</v></c>", "<v>1</v>", "<v>#DIV/0!</v>",
                "<v>2026-12-13T10:00:00Z</v>", "<v>-1.5E-3</v>")) {
            assertTrue(blatt.contains(zelle), zelle);
        }
        // die Zahlen stehen auch nicht im Rest
        for (String wert : List.of("4711", "#DIV/0!", "2026-12-13T10:00:00Z", "-1.5E-3")) {
            assertFalse(a.resttexte().contains(wert), wert);
        }
    }

    // ------------------------------------------------------------------ AK-45 Ausgeblendetes

    @Test
    void ausgeblendeteBlaetterZeilenUndSpaltenWerdenGeprueftUndGezaehlt() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt sichtbar = m.blatt("Offen");
        sichtbar.zelleInline("A1", "sichtbar");
        sichtbar.zelleInline("A2", "Zeile versteckt a1@example.org").zeileAusgeblendet(2);
        sichtbar.zelleInline("B1", "Spalte versteckt a2@example.org").spalteAusgeblendet(2);
        m.blatt("Verdeckt").zustand("hidden").zelleInline("A1", "Blatt hidden a3@example.org");
        m.blatt("Sehr verdeckt").zustand("veryHidden").zelleInline("A1", "Blatt veryHidden a4@example.org");
        byte[] xlsx = m.bytes();

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals(2, a.ausgeblendeteBlaetter());
        assertEquals(1, a.ausgeblendeteZeilen());
        assertEquals(1, a.ausgeblendeteSpalten());
        for (String n : List.of("a1", "a2", "a3", "a4")) {
            assertTrue(a.text().contains(n + "@example.org"), n);
        }
    }

    @Test
    void einFundInEinemAusgeblendetenBlattWirdErsetzt() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        m.blatt("Offen").zelleInline("A1", "sichtbar");
        m.blatt("Verdeckt").zustand("veryHidden").zelleInline("A1", "Geheim a3@example.org");
        byte[] xlsx = m.bytes();
        Auszug a = ExcelTestHilfe.auszug(xlsx);
        int start = a.text().indexOf("a3@example.org");
        List<Finding> funde = List.of(Finding.manual(FindingType.EMAIL, "a3@example.org", start, start + 14));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);

        byte[] aus = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());

        for (byte[] teil : WordTestHilfe.teileMitJdk(aus).values()) {
            assertFalse(OfficeTestHilfe.enthaelt(teil, "a3@example"));
        }
        assertEquals("sichtbar\nGeheim [[EMAIL_1]]", ExcelTestHilfe.text(aus));
    }

    @Test
    void eineSpalteMitBereichZaehltIhreBreite() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        m.blatt("Tabelle1").zelleInline("A1", "x");
        byte[] xlsx = ersetze(m.bytes(), "xl/worksheets/sheet1.xml", "<sheetData>",
                "<cols><col min=\"3\" max=\"7\" width=\"9\" hidden=\"1\"/><col min=\"9\" max=\"9\" hidden=\"true\"/>"
                        + "<col min=\"11\" max=\"12\" hidden=\"0\"/></cols><sheetData>");

        assertEquals(6, ExcelTestHilfe.auszug(xlsx).ausgeblendeteSpalten());
    }

    // ------------------------------------------------------------------ AK-46 Verweise bleiben gueltig

    @Test
    void keineZeichenfolgeKommtHinzuFaelltWegOderWirdUmgeordnet() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsam("eins a@example.org"));
        m.zaehleVerweis();
        b.zelleText("A2", m.gemeinsam("zwei"));
        m.zaehleVerweis();
        b.zelleText("A3", 0);
        m.zaehleVerweis();
        m.gemeinsam("verwaist a@example.org");
        byte[] xlsx = m.bytes();
        Auszug a = ExcelTestHilfe.auszug(xlsx);
        List<Finding> funde = new java.util.ArrayList<>();
        for (int i = a.text().indexOf("a@example.org"); i >= 0; i = a.text().indexOf("a@example.org", i + 1)) {
            funde.add(Finding.manual(FindingType.EMAIL, "a@example.org", i, i + 13));
        }
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);

        byte[] aus = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());

        Map<String, byte[]> vorher = WordTestHilfe.teileMitJdk(xlsx);
        Map<String, byte[]> nachher = WordTestHilfe.teileMitJdk(aus);
        assertEquals(ExcelTestHilfe.sstAttribut(xlsx, "count"), ExcelTestHilfe.sstAttribut(aus, "count"));
        assertEquals(ExcelTestHilfe.sstAttribut(xlsx, "uniqueCount"), ExcelTestHilfe.sstAttribut(aus, "uniqueCount"));
        assertEquals(3, ExcelTestHilfe.gemeinsam(nachher.get("xl/sharedStrings.xml")).size());
        assertEquals(ExcelTestHilfe.verweiseAufZeichenfolgen(vorher.get("xl/worksheets/sheet1.xml")),
                ExcelTestHilfe.verweiseAufZeichenfolgen(nachher.get("xl/worksheets/sheet1.xml")));
        assertEquals(WordTestHilfe.aufbau(vorher.get("xl/sharedStrings.xml")),
                WordTestHilfe.aufbau(nachher.get("xl/sharedStrings.xml")));
        assertEquals(WordTestHilfe.aufbau(vorher.get("xl/worksheets/sheet1.xml")),
                WordTestHilfe.aufbau(nachher.get("xl/worksheets/sheet1.xml")));
        assertEquals(r.text(), ExcelTestHilfe.textUnabhaengig(aus));
    }

    // ------------------------------------------------------------------ AK-30 und weitere Einheiten

    @Test
    void dasZielEinesHyperlinksIstEineEinheitUndWirdErsetzt() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleInline("A1", "Link");
        b.hyperlink("A1", "mailto:linkziel@example.org");
        byte[] xlsx = m.bytes();
        Auszug a = ExcelTestHilfe.auszug(xlsx);
        int start = a.text().indexOf("linkziel@example.org");
        List<Finding> funde = List.of(Finding.manual(FindingType.EMAIL, "linkziel@example.org", start, start + 20));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);

        byte[] aus = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());

        assertEquals("Link\nmailto:[[EMAIL_1]]", a.text().replace("linkziel@example.org", "[[EMAIL_1]]"));
        for (byte[] teil : WordTestHilfe.teileMitJdk(aus).values()) {
            assertFalse(OfficeTestHilfe.enthaelt(teil, "linkziel"));
        }
        assertFalse(a.resttexte().contains("mailto:linkziel@example.org"));
    }

    @Test
    void diePfadangabeDerArbeitsmappeIstEineEinheitUndWirdErsetzt() throws Exception {
        OoxmlBaukasten.Xlsx m = mappe();
        m.blatt("Tabelle1").zelleInline("A1", "x");
        String pfad = "C:\\Users\\pfadtest\\Dokumente\\";
        byte[] xlsx = ersetze(m.bytes(), "xl/workbook.xml", "<bookViews>",
                "<mc:AlternateContent xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\">"
                        + "<mc:Choice Requires=\"x15\"><x15ac:absPath xmlns:x15ac=\"http://schemas.microsoft.com/"
                        + "office/spreadsheetml/2010/11/ac\" url=\"" + pfad + "\"/></mc:Choice>"
                        + "</mc:AlternateContent><bookViews>");

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals("x\n" + pfad, a.text());
        assertFalse(a.resttexte().contains(pfad));
        assertFalse(a.resttexte().contains("http://schemas.microsoft.com/office/spreadsheetml/2010/11/ac"),
                "die Adresse des Namensraums ist bekannt");
    }
}
