package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Abgelehnte Inhalte einer {@code .xlsx} (datei-import-stufe1 T-6; AK-47, AK-28 fuer Excel, AK-30, AK-68, V-5): je
 * Zeile der Tabelle D-7 mit der Regel "Datei abgelehnt" eine Testdatei mit Grund und Teilart, dazu die Elemente in den
 * Teilen (Zeichnung, OLE-Objekt, DDE, externe Verknuepfung, Tabellenobjekt, Pivot). Jede Ablehnung traegt weder die
 * Marke noch einen Teilnamen. Alle Daten sind erfunden.
 */
class ExcelAbgelehntTest {

    private static final String MARKE = "ablehnung-9e2f@example.org";
    private static final String REL = OoxmlBaukasten.REL;
    private static final String SP = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
    private static final String DML = "application/vnd.openxmlformats-officedocument.drawingml.";
    private static final byte[] LEER = "x".getBytes(StandardCharsets.UTF_8);
    private static final String BLATT = "xl/worksheets/sheet1.xml";

    /** Ein Fall: Name, Datei, erwarteter Grund, erwartete Teilart (oder {@code null}). */
    private record Fall(String name, byte[] datei, Ablehnung grund, Teilart teilart) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static OoxmlBaukasten.Xlsx basis() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        return m;
    }

    private static byte[] mitBlattXml(String xml) {
        return WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>", "</sheetData>" + xml);
    }

    private static byte[] mitMappeXml(String alt, String neu) {
        return WordAbgelehntTest.ersetzeTeil(basis().bytes(), "xl/workbook.xml", alt, neu);
    }

    private static List<Fall> teilFaelle() {
        List<Fall> f = new ArrayList<>();
        f.add(new Fall("Kommentare (alt)", basis().zusatz("xl/comments1.xml", LEER, SP + "comments+xml")
                .verweis(BLATT, REL + "comments", "../comments1.xml", false).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.KOMMENTARE));
        f.add(new Fall("Kommentare mit Antworten", basis()
                .zusatz("xl/threadedComments/threadedComment1.xml", LEER,
                        "application/vnd.ms-excel.threadedcomments+xml")
                .verweis(BLATT, "http://schemas.microsoft.com/office/2017/10/relationships/threadedComment",
                        "../threadedComments/threadedComment1.xml", false).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.KOMMENTARE));
        f.add(new Fall("Personenliste", basis().zusatz("xl/persons/person.xml", LEER,
                "application/vnd.ms-excel.person+xml").verweis("xl/workbook.xml",
                "http://schemas.microsoft.com/office/2017/10/relationships/person", "persons/person.xml", false)
                .bytes(), Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE));
        f.add(new Fall("Zeichnung", basis().zusatz("xl/drawings/drawing1.xml", LEER,
                "application/vnd.openxmlformats-officedocument.drawing+xml")
                .verweis(BLATT, REL + "drawing", "../drawings/drawing1.xml", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("Bild", basis().zusatz("xl/media/image1.png", LEER, "image/png")
                .verweis(BLATT, REL + "image", "../media/image1.png", false).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.BILDER));
        f.add(new Fall("Miniaturansicht", basis().zusatz("docProps/thumbnail.jpeg", LEER, "image/jpeg")
                .verweis("", OoxmlBaukasten.PKG_REL + "metadata/thumbnail", "docProps/thumbnail.jpeg", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.BILDER));
        f.add(new Fall("Diagramm", basis().zusatz("xl/charts/chart1.xml", LEER, DML + "chart+xml")
                .verweis(BLATT, REL + "chart", "../charts/chart1.xml", false).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.OBJEKTE));
        f.add(new Fall("Pivot", basis().zusatz("xl/pivotTables/pivotTable1.xml", LEER, SP + "pivotTable+xml")
                .verweis(BLATT, REL + "pivotTable", "../pivotTables/pivotTable1.xml", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES));
        f.add(new Fall("Tabellenobjekt", basis().zusatz("xl/tables/table1.xml", LEER, SP + "table+xml")
                .verweis(BLATT, REL + "table", "../tables/table1.xml", false).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.SONSTIGES));
        f.add(new Fall("Datenverbindung", basis().zusatz("xl/connections.xml", LEER, SP + "connections+xml")
                .verweis("xl/workbook.xml", REL + "connections", "connections.xml", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES));
        f.add(new Fall("externe Verknuepfung", basis().zusatz("xl/externalLinks/externalLink1.xml", LEER,
                SP + "externalLink+xml").verweis("xl/workbook.xml", REL + "externalLink",
                "externalLinks/externalLink1.xml", false).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.EXTERNE_VERWEISE));
        f.add(new Fall("Druckeinstellungen", basis().zusatz("xl/printerSettings/printerSettings1.bin", LEER,
                SP + "printerSettings").verweis(BLATT, REL + "printerSettings",
                "../printerSettings/printerSettings1.bin", false).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.SONSTIGES));
        f.add(new Fall("benutzerdefiniertes XML", basis().zusatz("customXml/item1.xml", LEER, null)
                .verweis("xl/workbook.xml", REL + "customXml", "../customXml/item1.xml", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES));
        f.add(new Fall("Berechnungskette", basis().zusatz("xl/calcChain.xml", LEER, SP + "calcChain+xml")
                .verweis("xl/workbook.xml", REL + "calcChain", "calcChain.xml", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.FORMELN));
        f.add(new Fall("Aenderungsprotokoll", basis().zusatz("xl/revisions/revisionHeaders.xml", LEER,
                SP + "revisionHeaders+xml").verweis("xl/workbook.xml", REL + "revisionHeaders",
                "revisions/revisionHeaders.xml", false).bytes(), Ablehnung.NICHT_GEPRUEFT, Teilart.AENDERUNGEN));
        f.add(new Fall("Makro (VBA-Teil)", basis().zusatz("xl/vbaProject.bin", LEER,
                "application/vnd.ms-office.vbaProject").verweis("xl/workbook.xml",
                "http://schemas.microsoft.com/office/2006/relationships/vbaProject", "vbaProject.bin", false).bytes(),
                Ablehnung.MAKROS, null));
        f.add(new Fall("makrofaehiger Inhaltstyp", WordAbgelehntTest.ersetzeTeil(basis().bytes(),
                "[Content_Types].xml", OoxmlBaukasten.CT_XLSX, "application/vnd.ms-excel.sheet.macroEnabled.main+xml"),
                Ablehnung.MAKROS, null));
        f.add(new Fall("externer Verweis (Bild) am Blatt", basis().verweis(BLATT, REL + "image",
                "file:///C:/Bilder/" + MARKE + ".png", true).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.EXTERNE_VERWEISE));
        f.add(new Fall("externer Verweis (OLE) am Blatt", basis().verweis(BLATT, REL + "oleObject",
                "file:///C:/Daten/" + MARKE + ".xls", true).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.EXTERNE_VERWEISE));
        return f;
    }

    private static List<Fall> elementFaelle() {
        List<Fall> f = new ArrayList<>();
        f.add(new Fall("Zeichnungselement", mitBlattXml("<drawing r:id=\"rId9\"/>"), Ablehnung.NICHT_GEPRUEFT,
                Teilart.OBJEKTE));
        f.add(new Fall("alte Zeichnung (Kommentarrahmen)", mitBlattXml("<legacyDrawing r:id=\"rId9\"/>"),
                Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("OLE-Objekt", mitBlattXml("<oleObjects><oleObject progId=\"Excel.Sheet.12\" shapeId=\"1\"/>"
                + "</oleObjects>"), Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("OLE-Objekt mit DDE", mitBlattXml("<oleObjects><oleObject progId=\"x\" dde=\"1\" "
                + "shapeId=\"1\"/></oleObjects>"), Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("Steuerelement", mitBlattXml("<controls><control shapeId=\"1\" r:id=\"rId9\" name=\"Marke\"/>"
                + "</controls>"), Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("Hintergrundbild", mitBlattXml("<picture r:id=\"rId9\"/>"), Ablehnung.NICHT_GEPRUEFT,
                Teilart.BILDER));
        f.add(new Fall("Tabellenverweis", mitBlattXml("<tableParts count=\"1\"><tablePart r:id=\"rId9\"/>"
                + "</tableParts>"), Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES));
        f.add(new Fall("Szenarien", mitBlattXml("<scenarios><scenario name=\"" + MARKE + "\" count=\"0\"/>"
                + "</scenarios>"), Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES));
        f.add(new Fall("Eigenschaften des Blatts", mitBlattXml("<customProperties><customPr name=\"" + MARKE
                + "\"/></customProperties>"), Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES));
        f.add(new Fall("externe Verweise der Mappe", mitMappeXml("</sheets>", "</sheets><externalReferences>"
                + "<externalReference r:id=\"rId9\"/></externalReferences>"), Ablehnung.NICHT_GEPRUEFT,
                Teilart.EXTERNE_VERWEISE));
        f.add(new Fall("Pivot-Zwischenspeicher der Mappe", mitMappeXml("</sheets>", "</sheets><pivotCaches>"
                + "<pivotCache cacheId=\"1\" r:id=\"rId9\"/></pivotCaches>"), Ablehnung.NICHT_GEPRUEFT,
                Teilart.SONSTIGES));
        f.add(new Fall("DDE-Verknuepfung", mitMappeXml("</sheets>", "</sheets><ddeLink ddeService=\"x\" "
                + "ddeTopic=\"y\"/>"), Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE));
        f.add(new Fall("OLE-Verknuepfung", mitMappeXml("</sheets>", "</sheets><oleLink r:id=\"rId9\" progId=\"x\"/>"),
                Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE));
        return f;
    }

    private static void abgelehnt(Fall f) {
        DateiAbgelehnt e;
        try {
            e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(f.datei()));
        } catch (AssertionError fehler) {
            throw new AssertionError(f.name() + ": " + fehler.getMessage(), fehler);
        }
        assertEquals(f.grund(), e.grund(), f.name());
        assertEquals(f.teilart(), e.teilart().orElse(null), f.name());
        OfficeTestHilfe.ohneSpur(e, MARKE, "xl/worksheets/sheet1.xml", "xl/workbook.xml");
    }

    @Test
    void jedeAbgelehnteTeilartWirdMitGrundUndTeilartAbgelehnt() {
        List<Fall> faelle = teilFaelle();
        faelle.forEach(ExcelAbgelehntTest::abgelehnt);
        assertTrue(faelle.size() >= 19);
    }

    @Test
    void jedesAbgelehnteElementWirdMitGrundUndTeilartAbgelehnt() {
        List<Fall> faelle = elementFaelle();
        faelle.forEach(ExcelAbgelehntTest::abgelehnt);
        assertTrue(faelle.size() >= 12);
    }

    @Test
    void zusammenMindestensFuenfundzwanzigDateienWerdenAbgelehnt() {
        assertTrue(teilFaelle().size() + elementFaelle().size() >= 25);
    }

    @Test
    void dieGrundlageLaedtOhneDieErgaenzung() throws Exception {
        assertEquals("Betriebsliste", ExcelTestHilfe.text(basis().bytes()));
    }

    @Test
    void dieAblehnungNenntNieEineMarkeEinenTeilnamenOderEinenParsertext() {
        List<Fall> alle = new ArrayList<>(teilFaelle());
        alle.addAll(elementFaelle());
        for (Fall f : alle) {
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(f.datei()));
            String text = e.getMessage() + "|" + e;
            assertTrue(!text.contains(MARKE) && !text.contains("sheet") && !text.contains("workbook")
                    && !text.contains("xl/"), f.name());
        }
    }

    @Test
    void einVerbotenesElementInDenFormatteilenWirdAbgelehnt() {
        byte[] xlsx = basis().bytes();
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(WordAbgelehntTest.ersetzeTeil(xlsx,
                "xl/styles.xml", "<fonts count=\"1\">", "<drawing/><fonts count=\"1\">")));
        assertEquals(Teilart.OBJEKTE, e.teilart().orElseThrow());
    }

    @Test
    void einHyperlinkZielIstZulaessig_keinAndererExternerVerweis() throws Exception {
        byte[] xlsx = basis().verweis(BLATT, OoxmlBaukasten.REL + "hyperlink", "https://example.org/ziel", true)
                .bytes();
        assertTrue(ExcelTestHilfe.text(xlsx).endsWith("https://example.org/ziel"));
    }
}
