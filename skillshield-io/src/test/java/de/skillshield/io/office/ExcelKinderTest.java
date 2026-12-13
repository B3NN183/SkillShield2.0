package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.Teilart;
import de.skillshield.io.Zufallsdateien;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Positivliste der direkten Kindelemente von {@code workbook} und {@code worksheet} (datei-import-stufe1 T-6,
 * Durchlauf 3, S-1, S-3, G-45): ein Kindelement im Tabellen-Namensraum, das nicht auf der Liste steht, lehnt die Datei
 * ab ({@code webPublishObjects} als externer Verweis, sonst "sonstiges"); jedes Element der Liste wird angenommen;
 * der Nachweis gegen Fehlalarme laeuft ueber Korpus, Zufallsdateien, Referenz-Ticket und Standardmappe. Alle Daten sind
 * erfunden.
 */
class ExcelKinderTest {

    private static final String BLATT = "xl/worksheets/sheet1.xml";
    private static final String MARKE = "kind-7d4c@example.org";

    @TempDir
    Path wurzel;

    private static OoxmlBaukasten.Xlsx basis() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        return m;
    }

    private static byte[] mitBlattKind(String xml) {
        return WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>", "</sheetData>" + xml);
    }

    private static byte[] mitMappenKind(String xml) {
        return WordAbgelehntTest.ersetzeTeil(basis().bytes(), "xl/workbook.xml", "</sheets>", "</sheets>" + xml);
    }

    private static DateiAbgelehnt abgelehnt(byte[] xlsx) {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(xlsx));
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        OfficeTestHilfe.ohneSpur(e, MARKE);
        return e;
    }

    private static final String WEB = "<webPublishObjects count=\"1\"><webPublishObject id=\"1\" divId=\"x\" "
            + "sourceObject=\"Tabelle1\" destinationFile=\"https://example.org/seite.htm\" autoRepublish=\"1\"/>"
            + "</webPublishObjects>";

    @Test
    void webPublishObjectsWirdBeimLadenAlsExternerVerweisAbgelehnt_s1() throws Exception {
        byte[] xlsx = mitMappenKind(WEB);
        assertEquals(Teilart.EXTERNE_VERWEISE, abgelehnt(xlsx).teilart().orElseThrow());

        Path datei = Files.write(wurzel.resolve("web.xlsx"), xlsx);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.laden(Dateiquelle.aus(datei.toString())));
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
    }

    @Test
    void eineRueckgabeDerKiMitWebPublishObjectsWirdVorDerRueckuebersetzungAbgelehnt_s1() throws Exception {
        // die Rueckuebersetzung beginnt mit dem Laden der Datei: dasselbe M-13, es wird nichts geschrieben
        Path ki = Files.write(wurzel.resolve("ki.xlsx"), mitMappenKind(WEB));
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.laden(Dateiquelle.aus(ki.toString())));
        assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
        try (var dateien = Files.list(wurzel)) {
            assertEquals(1, dateien.count(), "es entsteht keine Ausgabe");
        }
        // auch am Blatt geht das Element nicht durch (nicht auf der Liste)
        assertEquals(Teilart.EXTERNE_VERWEISE, abgelehnt(mitBlattKind(WEB)).teilart().orElseThrow());
    }

    @Test
    void einUnbekanntesKindDerMappeUndDesBlattsWirdAbgelehnt_s1() {
        for (String xml : List.of("<harmlos/>", "<webPublishFoo/>", "<neu a=\"1\"/>")) {
            assertEquals(Teilart.SONSTIGES, abgelehnt(mitBlattKind(xml)).teilart().orElseThrow(), "Blatt " + xml);
            assertEquals(Teilart.SONSTIGES, abgelehnt(mitMappenKind(xml)).teilart().orElseThrow(), "Mappe " + xml);
        }
    }

    @Test
    void jedesElementDerPositivlisteWirdAngenommen_s1() throws Exception {
        for (String name : ExcelAuszug.KINDER_BLATT) {
            assertEquals("Betriebsliste", ExcelTestHilfe.text(mitBlattKind("<" + name + "/>")), "Blatt " + name);
        }
        for (String name : ExcelAuszug.KINDER_MAPPE) {
            assertEquals("Betriebsliste", ExcelTestHilfe.text(mitMappenKind("<" + name + "/>")), "Mappe " + name);
        }
        // Die Listen sind festgenagelt: Jede Aenderung der zulaessigen Kindelemente ist eine sicherheitsrelevante
        // Entscheidung und soll hier sichtbar werden, nicht nur ueber die Listengroesse
        assertEquals(java.util.Set.of("fileVersion", "fileSharing", "workbookPr", "workbookProtection", "bookViews",
                "sheets", "definedNames", "calcPr", "extLst", "fileRecoveryPr", "oleSize", "customWorkbookViews"),
                ExcelAuszug.KINDER_MAPPE);
        assertEquals(java.util.Set.of("sheetPr", "dimension", "sheetViews", "sheetFormatPr", "cols", "sheetData",
                "sheetProtection", "autoFilter", "sortState", "mergeCells", "phoneticPr", "conditionalFormatting",
                "dataValidations", "hyperlinks", "printOptions", "pageMargins", "pageSetup", "headerFooter",
                "rowBreaks", "colBreaks", "ignoredErrors", "extLst", "protectedRanges", "customSheetViews",
                "sheetCalcPr", "cellWatches"), ExcelAuszug.KINDER_BLATT);
        // zusaetzlich das Verhalten: ein Element mit Aussenwirkung steht nicht darauf
        for (String verboten : List.of("webPublishObjects", "externalReferences", "drawing", "oleObjects")) {
            assertFalse(ExcelAuszug.KINDER_BLATT.contains(verboten), verboten);
            assertFalse(ExcelAuszug.KINDER_MAPPE.contains(verboten), verboten);
        }
        assertTrue(ExcelAuszug.KINDER_BLATT.contains("sheetData") && ExcelAuszug.KINDER_MAPPE.contains("sheets"));
    }

    // ------------------------------------------------------------------ T-7: Alternativen und leerer Namensraum

    private static final String MC = "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"";

    @Test
    void bekannteGrenzeG47_einUnbekanntesKindInChoiceOderFallbackDirektUnterDerWurzelLehntDieDateiAb() {
        for (String teil : List.of("Choice", "Fallback")) {
            String ac = "<mc:AlternateContent " + MC + "><mc:" + teil + " Requires=\"x14\">"
                    + "<webPublishObjects count=\"1\"><webPublishObject id=\"1\" "
                    + "destinationFile=\"https://example.org/s.htm\"/></webPublishObjects>"
                    + "</mc:" + teil + "></mc:AlternateContent>";
            assertEquals(Teilart.EXTERNE_VERWEISE, abgelehnt(mitBlattKind(ac)).teilart().orElseThrow(), teil);
            assertEquals(Teilart.EXTERNE_VERWEISE, abgelehnt(mitMappenKind(ac)).teilart().orElseThrow(), teil);
            String harmlos = "<mc:AlternateContent " + MC + "><mc:" + teil + " Requires=\"x14\"><harmlos/></mc:" + teil
                    + "></mc:AlternateContent>";
            assertEquals(Teilart.SONSTIGES, abgelehnt(mitBlattKind(harmlos)).teilart().orElseThrow(), teil);
            assertEquals(Teilart.SONSTIGES, abgelehnt(mitMappenKind(harmlos)).teilart().orElseThrow(), teil);
        }
    }

    @Test
    void einKindAufDerListeInChoiceWirdAngenommen_unddieAnderenNamensraeumBleibenUnberuehrt() throws Exception {
        String ac = "<mc:AlternateContent " + MC + "><mc:Choice Requires=\"x14\"><sheetPr/></mc:Choice>"
                + "<mc:Fallback><x14:foo xmlns:x14=\"http://schemas.microsoft.com/office/spreadsheetml/2009/9/main\"/>"
                + "</mc:Fallback></mc:AlternateContent>";
        assertEquals("Betriebsliste", ExcelTestHilfe.text(mitBlattKind(ac)));
    }

    @Test
    void bekannteGrenzeG47_einElementImLeerenNamensraumDirektUnterDerWurzelLehntDieDateiAb() {
        String leer = "<k xmlns=\"\">" + MARKE + "</k>";
        assertEquals(Teilart.SONSTIGES, abgelehnt(mitBlattKind(leer)).teilart().orElseThrow());
        assertEquals(Teilart.SONSTIGES, abgelehnt(mitMappenKind(leer)).teilart().orElseThrow());
    }

    @Test
    void dieBisherAbgelehntenKinderBleibenAbgelehnt() {
        for (String name : List.of("drawing", "legacyDrawing", "oleObjects", "controls", "picture", "tableParts",
                "scenarios", "customProperties", "smartTags", "dataConsolidate", "webPublishItems")) {
            assertTrue(!ExcelAuszug.KINDER_BLATT.contains(name), name);
            abgelehnt(mitBlattKind("<" + name + "/>"));
        }
        for (String name : List.of("externalReferences", "pivotCaches", "webPublishing", "connections")) {
            assertTrue(!ExcelAuszug.KINDER_MAPPE.contains(name), name);
            abgelehnt(mitMappenKind("<" + name + "/>"));
        }
    }

    // ------------------------------------------------------------------ Nachweis gegen Fehlalarme

    @Test
    void korpusZufallsdateienReferenzTicketUndStandardmappeLadenWeiterOhneAblehnung() throws Exception {
        int korpus = 0;
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (!d.docx()) {
                ExcelTestHilfe.auszug(d.bytes());
                korpus++;
            }
        }
        int zufall = 0;
        for (int i = 0; i < Zufallsdateien.JE_FORMAT; i++) {
            ExcelTestHilfe.auszug(Zufallsdateien.erzeuge(Zufallsdateien.PruefFormat.XLSX, i).bytes());
            zufall++;
        }
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        OoxmlBaukasten.Blatt blatt = x.blatt("Ticket");
        int zeile = 1;
        for (String text : DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt").split("\n", -1)) {
            if (!text.isEmpty()) {
                blatt.zelleText("A" + zeile++, x.gemeinsam(text));
                x.zaehleVerweis();
            }
        }
        ExcelTestHilfe.auszug(x.bytes());
        ExcelTestHilfe.auszug(ExcelRestsucheTest.standardMappe());
        assertEquals(20, korpus);
        assertEquals(100, zufall);
        DateiTestHilfe.schreibeMessung("t6-d3-kinder.txt", List.of("korpus=" + korpus + " zufall=" + zufall
                + " referenzTicket=1 standardmappe=1 abgelehnt=0"));
    }

    // ------------------------------------------------------------------ bekannte Grenzen

    @Test
    void bekannteGrenzeG45_einKindOhneEintragAufDerListeLehntDieDateiAb_auchWennEsHarmlosIst() {
        assertEquals(Teilart.SONSTIGES, abgelehnt(mitBlattKind("<sheetCalcPrFoo/>")).teilart().orElseThrow());
        assertEquals(Teilart.SONSTIGES, abgelehnt(mitMappenKind("<harmlos/>")).teilart().orElseThrow());
    }

    @Test
    void bekannteGrenzeG46_unbekannteElementeInHerstellerNamensraeumenWerdenGeladenUndNurDurchsucht() throws Exception {
        String x15 = "http://schemas.microsoft.com/office/spreadsheetml/2010/11/main";
        byte[] xlsx = mitBlattKind("<x15:definedName xmlns:x15=\"" + x15 + "\">WEBSERVICE(1)</x15:definedName>"
                + "<x14:foo xmlns:x14=\"http://schemas.microsoft.com/office/spreadsheetml/2009/9/main\">" + MARKE
                + "</x14:foo>");

        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals("Betriebsliste", a.text(), "geladen, kein Formelzaehler");
        assertTrue(a.resttexte().contains("WEBSERVICE(1)"), "der Text ist Resttext und wird durchsucht");
        assertTrue(a.resttexte().contains(MARKE));
        assertFalse(DateiTestHilfe.standard().apply(MARKE).isEmpty(), "die Restsuche findet den Wert dort");
    }
}
