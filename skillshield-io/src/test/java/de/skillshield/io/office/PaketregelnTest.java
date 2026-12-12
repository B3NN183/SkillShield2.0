package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import de.skillshield.io.office.Paketregeln.Einstufung;
import de.skillshield.io.office.Paketregeln.Rolle;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Tests von {@link Paketregeln} (datei-import-stufe1 T-4; AK-28, AK-29, AK-30, D-24): die Positivliste der Teile, die
 * Ablehnungen mit Teilart, die zulaessigen Verweistypen, die Namensraeume und die Tabelle der technischen Formen
 * (einschliesslich {@code w:compatSetting/@w:uri}, Befund der Messung T-1). Alle Daten sind erfunden.
 */
class PaketregelnTest {

    private static final String WP = "application/vnd.openxmlformats-officedocument.wordprocessingml.";
    private static final String SP = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
    private static final String DML = "application/vnd.openxmlformats-officedocument.drawingml.";
    private static final String OD = "application/vnd.openxmlformats-officedocument.";

    @Test
    void dieZugelassenenInhaltstypenVonWordHabenIhreRolle() {
        Object[][] erwartet = {{WP + "document.main+xml", Rolle.HAUPTTEIL}, {WP + "header+xml", Rolle.TEXT},
            {WP + "footer+xml", Rolle.TEXT}, {WP + "footnotes+xml", Rolle.TEXT}, {WP + "endnotes+xml", Rolle.TEXT},
            {WP + "styles+xml", Rolle.FORMAT}, {WP + "settings+xml", Rolle.FORMAT},
            {WP + "webSettings+xml", Rolle.FORMAT}, {WP + "fontTable+xml", Rolle.FORMAT},
            {WP + "numbering+xml", Rolle.FORMAT}, {"application/vnd.ms-word.stylesWithEffects+xml", Rolle.FORMAT},
            {OD + "theme+xml", Rolle.FORMAT}, {"application/vnd.openxmlformats-package.relationships+xml",
                Rolle.HUELLE},
            {"application/vnd.openxmlformats-package.core-properties+xml", Rolle.KERN},
            {OD + "extended-properties+xml", Rolle.ERWEITERT}, {OD + "custom-properties+xml",
                Rolle.BENUTZERDEFINIERT}};
        for (Object[] z : erwartet) {
            Einstufung e = Paketregeln.einstufen((String) z[0], Dateiformat.DOCX);
            assertEquals(z[1], e.rolle(), (String) z[0]);
            assertNull(e.grund());
            assertNull(e.teilart());
            assertEquals(z[1], Paketregeln.einstufen(((String) z[0]).toUpperCase(Locale.ROOT), Dateiformat.DOCX)
                    .rolle(), "Grossschreibung zaehlt nicht");
        }
    }

    @Test
    void dieZugelassenenInhaltstypenVonExcelHabenIhreRolle() {
        Object[][] erwartet = {{SP + "sheet.main+xml", Rolle.HAUPTTEIL}, {SP + "worksheet+xml", Rolle.TEXT},
            {SP + "sharedStrings+xml", Rolle.TEXT}, {SP + "styles+xml", Rolle.FORMAT}, {OD + "theme+xml", Rolle.FORMAT},
            {"application/vnd.openxmlformats-package.relationships+xml", Rolle.HUELLE},
            {"application/vnd.openxmlformats-package.core-properties+xml", Rolle.KERN},
            {OD + "extended-properties+xml", Rolle.ERWEITERT}, {OD + "custom-properties+xml",
                Rolle.BENUTZERDEFINIERT}};
        for (Object[] z : erwartet) {
            assertEquals(z[1], Paketregeln.einstufen((String) z[0], Dateiformat.XLSX).rolle(), (String) z[0]);
        }
    }

    @Test
    void einTypDesAnderenFormatsIstNichtZugelassen() {
        assertEquals(Rolle.ABGELEHNT, Paketregeln.einstufen(WP + "header+xml", Dateiformat.XLSX).rolle());
        assertEquals(Rolle.ABGELEHNT, Paketregeln.einstufen(SP + "worksheet+xml", Dateiformat.DOCX).rolle());
        assertEquals(Rolle.ABGELEHNT, Paketregeln.einstufen(SP + "sheet.main+xml", Dateiformat.DOCX).rolle());
    }

    /** Jede Zeile der Tabelle D-7 mit der Regel "Datei abgelehnt": Typ, Grund, Teilart (mindestens 25, AK-28). */
    static final List<Object[]> ABGELEHNT = List.of(
            new Object[] {WP + "comments+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE},
            new Object[] {WP + "commentsExtended+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE},
            new Object[] {WP + "commentsIds+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE},
            new Object[] {WP + "people+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE},
            new Object[] {SP + "comments+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE},
            new Object[] {"application/vnd.ms-excel.threadedcomments+xml", Ablehnung.NICHT_GEPRUEFT,
                Teilart.KOMMENTARE},
            new Object[] {"application/vnd.ms-excel.person+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE},
            new Object[] {"image/png", Ablehnung.NICHT_GEPRUEFT, Teilart.BILDER},
            new Object[] {"image/jpeg", Ablehnung.NICHT_GEPRUEFT, Teilart.BILDER},
            new Object[] {"image/x-emf", Ablehnung.NICHT_GEPRUEFT, Teilart.BILDER},
            new Object[] {DML + "chart+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {DML + "diagramData+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {DML + "diagramLayout+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {DML + "diagramColors+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {DML + "diagramStyle+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {OD + "oleObject", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {OD + "package", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {OD + "vmlDrawing", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {OD + "drawing+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {SP + "chartsheet+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE},
            new Object[] {SP + "externalLink+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE},
            new Object[] {SP + "calcChain+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.FORMELN},
            new Object[] {SP + "revisionHeaders+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.AENDERUNGEN},
            new Object[] {SP + "revisionLog+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.AENDERUNGEN},
            new Object[] {SP + "table+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {SP + "pivotTable+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {SP + "pivotCacheDefinition+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {SP + "pivotCacheRecords+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {SP + "connections+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {SP + "queryTable+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {SP + "printerSettings", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {OD + "customXmlProperties+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {"application/vnd.ms-word.document.glossary+xml", Ablehnung.NICHT_GEPRUEFT,
                Teilart.SONSTIGES},
            new Object[] {OD + "obfuscatedFont", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {WP + "template.main+xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {"application/xml", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {"application/octet-stream", Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES},
            new Object[] {"application/vnd.ms-office.vbaProject", Ablehnung.MAKROS, null},
            new Object[] {"application/vnd.ms-office.vbaProjectSignature", Ablehnung.MAKROS, null},
            new Object[] {"application/vnd.ms-office.activeX+xml", Ablehnung.MAKROS, null},
            new Object[] {"application/vnd.ms-office.activeX", Ablehnung.MAKROS, null},
            new Object[] {"application/vnd.ms-word.document.macroEnabled.main+xml", Ablehnung.MAKROS, null},
            new Object[] {"application/vnd.ms-excel.sheet.macroEnabled.main+xml", Ablehnung.MAKROS, null},
            new Object[] {"application/vnd.ms-word.vbaData+xml", Ablehnung.MAKROS, null});

    @Test
    void jedeAbgelehnteZeileDerPositivlisteHatGrundUndTeilart_inBeidenFormaten() {
        assertTrue(ABGELEHNT.size() >= 25);
        for (Dateiformat format : List.of(Dateiformat.DOCX, Dateiformat.XLSX)) {
            for (Object[] z : ABGELEHNT) {
                Einstufung e = Paketregeln.einstufen((String) z[0], format);
                assertEquals(Rolle.ABGELEHNT, e.rolle(), (String) z[0]);
                assertEquals(z[1], e.grund(), (String) z[0]);
                assertEquals(z[2], e.teilart(), (String) z[0]);
            }
        }
    }

    @Test
    void makroTypen() {
        assertTrue(Paketregeln.makroTyp("application/vnd.ms-office.vbaProject"));
        assertTrue(Paketregeln.makroTyp("application/vnd.ms-word.document.macroEnabled.main+xml"));
        assertTrue(Paketregeln.makroTyp("APPLICATION/VND.MS-OFFICE.ACTIVEX"));
        assertFalse(Paketregeln.makroTyp(WP + "document.main+xml"));
        assertFalse(Paketregeln.makroTyp(WP + "template.main+xml"));
    }

    @Test
    void verweisTypenJeQuellteil() {
        String v = Paketregeln.VERWEIS_TYP;
        // Paket
        for (String typ : List.of(Paketregeln.TYP_HAUPTTEIL, Paketregeln.PAKET_VERWEIS_TYP
                + "metadata/core-properties", v + "extended-properties", v + "custom-properties")) {
            assertTrue(Paketregeln.verweisTypErlaubt(null, Dateiformat.DOCX, typ), typ);
        }
        assertFalse(Paketregeln.verweisTypErlaubt(null, Dateiformat.DOCX, Paketregeln.PAKET_VERWEIS_TYP
                + "metadata/thumbnail"));
        assertFalse(Paketregeln.verweisTypErlaubt(null, Dateiformat.DOCX, Paketregeln.TYP_HYPERLINK));
        // Word-Hauptteil
        for (String name : List.of("styles", "settings", "webSettings", "fontTable", "numbering", "theme", "header",
                "footer", "footnotes", "endnotes", "hyperlink")) {
            assertTrue(Paketregeln.verweisTypErlaubt(Rolle.HAUPTTEIL, Dateiformat.DOCX, v + name), name);
        }
        assertTrue(Paketregeln.verweisTypErlaubt(Rolle.HAUPTTEIL, Dateiformat.DOCX,
                "http://schemas.microsoft.com/office/2007/relationships/stylesWithEffects"));
        for (String name : List.of("comments", "image", "chart", "oleObject", "customXml", "glossaryDocument",
                "attachedTemplate", "externalLinkPath", "vbaProject", "people")) {
            assertFalse(Paketregeln.verweisTypErlaubt(Rolle.HAUPTTEIL, Dateiformat.DOCX, v + name), name);
        }
        // Textteile: nur Hyperlink
        assertTrue(Paketregeln.verweisTypErlaubt(Rolle.TEXT, Dateiformat.DOCX, Paketregeln.TYP_HYPERLINK));
        assertTrue(Paketregeln.verweisTypErlaubt(Rolle.TEXT, Dateiformat.XLSX, Paketregeln.TYP_HYPERLINK));
        assertFalse(Paketregeln.verweisTypErlaubt(Rolle.TEXT, Dateiformat.DOCX, v + "header"));
        assertFalse(Paketregeln.verweisTypErlaubt(Rolle.TEXT, Dateiformat.DOCX, v + "image"));
        // Excel-Mappe
        for (String name : List.of("worksheet", "sharedStrings", "styles", "theme")) {
            assertTrue(Paketregeln.verweisTypErlaubt(Rolle.HAUPTTEIL, Dateiformat.XLSX, v + name), name);
        }
        for (String name : List.of("calcChain", "externalLink", "hyperlink", "drawing", "connections")) {
            assertFalse(Paketregeln.verweisTypErlaubt(Rolle.HAUPTTEIL, Dateiformat.XLSX, v + name), name);
        }
        // Format, Huelle, Eigenschaften: nie
        for (Rolle r : List.of(Rolle.FORMAT, Rolle.HUELLE, Rolle.KERN, Rolle.ERWEITERT, Rolle.BENUTZERDEFINIERT)) {
            assertFalse(Paketregeln.verweisTypErlaubt(r, Dateiformat.DOCX, Paketregeln.TYP_HYPERLINK), r.name());
            assertFalse(Paketregeln.verweisTypErlaubt(r, Dateiformat.DOCX, v + "styles"), r.name());
        }
    }

    @Test
    void ablehnungDesVerweistypsNachStichwort() {
        String v = Paketregeln.VERWEIS_TYP;
        assertEquals(Teilart.BILDER, Paketregeln.abgelehnt(v + "image").teilart());
        assertEquals(Teilart.BILDER, Paketregeln.abgelehnt(Paketregeln.PAKET_VERWEIS_TYP + "metadata/thumbnail")
                .teilart());
        assertEquals(Teilart.KOMMENTARE, Paketregeln.abgelehnt(v + "comments").teilart());
        assertEquals(Teilart.OBJEKTE, Paketregeln.abgelehnt(v + "oleObject").teilart());
        assertEquals(Teilart.OBJEKTE, Paketregeln.abgelehnt(v + "package").teilart());
        assertEquals(Teilart.OBJEKTE, Paketregeln.abgelehnt(v + "chart").teilart());
        assertEquals(Teilart.EXTERNE_VERWEISE, Paketregeln.abgelehnt(v + "externalLink").teilart());
        assertEquals(Teilart.FORMELN, Paketregeln.abgelehnt(v + "calcChain").teilart());
        assertEquals(Teilart.SONSTIGES, Paketregeln.abgelehnt(v + "customXml").teilart());
        assertEquals(Teilart.SONSTIGES, Paketregeln.abgelehnt("http://example.org/unbekannt").teilart());
        assertEquals(Ablehnung.MAKROS, Paketregeln.abgelehnt("http://schemas.microsoft.com/office/2006/"
                + "relationships/vbaProject").grund());
    }

    @Test
    void zielTypenDerVerweiseSindEineFesteTabelle() {
        String v = Paketregeln.VERWEIS_TYP;
        assertEquals(WP + "document.main+xml", Paketregeln.zielTyp(Dateiformat.DOCX, Paketregeln.TYP_HAUPTTEIL));
        assertEquals(SP + "sheet.main+xml", Paketregeln.zielTyp(Dateiformat.XLSX, Paketregeln.TYP_HAUPTTEIL));
        for (String name : List.of("styles", "settings", "webSettings", "fontTable", "numbering", "header", "footer",
                "footnotes", "endnotes")) {
            assertEquals(WP + name + "+xml", Paketregeln.zielTyp(Dateiformat.DOCX, v + name), name);
        }
        assertEquals(OD + "theme+xml", Paketregeln.zielTyp(Dateiformat.DOCX, v + "theme"));
        assertEquals(OD + "theme+xml", Paketregeln.zielTyp(Dateiformat.XLSX, v + "theme"));
        assertEquals("application/vnd.ms-word.stylesWithEffects+xml", Paketregeln.zielTyp(Dateiformat.DOCX,
                "http://schemas.microsoft.com/office/2007/relationships/stylesWithEffects"));
        assertEquals(SP + "worksheet+xml", Paketregeln.zielTyp(Dateiformat.XLSX, v + "worksheet"));
        assertEquals(SP + "sharedStrings+xml", Paketregeln.zielTyp(Dateiformat.XLSX, v + "sharedStrings"));
        assertEquals(SP + "styles+xml", Paketregeln.zielTyp(Dateiformat.XLSX, v + "styles"));
        assertEquals("application/vnd.openxmlformats-package.core-properties+xml", Paketregeln.zielTyp(
                Dateiformat.DOCX, Paketregeln.PAKET_VERWEIS_TYP + "metadata/core-properties"));
        assertEquals(OD + "extended-properties+xml", Paketregeln.zielTyp(Dateiformat.XLSX, v + "extended-properties"));
        assertEquals(OD + "custom-properties+xml", Paketregeln.zielTyp(Dateiformat.DOCX, v + "custom-properties"));
        for (String name : List.of("hyperlink", "image", "comments", "customXml", "oleObject", "unbekannt")) {
            assertNull(Paketregeln.zielTyp(Dateiformat.DOCX, v + name), name);
            assertNull(Paketregeln.zielTyp(Dateiformat.XLSX, v + name), name);
        }
        assertNull(Paketregeln.zielTyp(Dateiformat.XLSX, v + "header"));
        assertNull(Paketregeln.zielTyp(Dateiformat.DOCX, v + "worksheet"));
        // jeder Zieltyp ist ein zugelassener Typ des Formats
        for (String name : List.of("styles", "settings", "header", "footer", "theme", "numbering")) {
            assertTrue(Paketregeln.einstufen(Paketregeln.zielTyp(Dateiformat.DOCX, v + name), Dateiformat.DOCX)
                    .rolle() != Rolle.ABGELEHNT, name);
        }
    }

    @Test
    void eigenschaftsRollenUndFesteNamenIdsUndEndungen() {
        String v = Paketregeln.VERWEIS_TYP;
        assertEquals(Rolle.KERN, Paketregeln.eigenschaftsRolle(Paketregeln.PAKET_VERWEIS_TYP
                + "metadata/core-properties"));
        assertEquals(Rolle.ERWEITERT, Paketregeln.eigenschaftsRolle(v + "extended-properties"));
        assertEquals(Rolle.BENUTZERDEFINIERT, Paketregeln.eigenschaftsRolle(v + "custom-properties"));
        assertNull(Paketregeln.eigenschaftsRolle(v + "styles"));
        for (String id : List.of("rId1", "rId12", "rId123456")) {
            assertTrue(Paketregeln.verweisIdUeblich(id), id);
        }
        for (String id : List.of("rId", "rId1234567", "rIdA", "rid1", "xId1", "rId 1", "R1", "")) {
            assertFalse(Paketregeln.verweisIdUeblich(id), id);
        }
        assertEquals("application/xml", Paketregeln.standardEndungTyp("xml"));
        assertEquals("application/vnd.openxmlformats-package.relationships+xml", Paketregeln.standardEndungTyp("rels"));
        for (String e : List.of("png", "bin", "jpeg", "XML", "")) {
            assertNull(Paketregeln.standardEndungTyp(e), e);
        }
        for (String name : List.of("word/document.xml", "word/header1.xml", "word/header123456.xml",
                "word/headerx7.xml", "word/footer2.xml", "word/footerx3.xml", "word/footnotes.xml",
                "word/endnotes.xml", "word/styles.xml", "word/settings.xml", "word/webSettings.xml",
                "word/fontTable.xml", "word/numbering.xml", "word/theme/theme1.xml", "word/stylesWithEffects.xml",
                "docProps/core.xml", "docProps/app.xml", "docProps/custom.xml")) {
            assertTrue(Paketregeln.teilNameUeblich(Dateiformat.DOCX, name), name);
        }
        for (String name : List.of("xl/workbook.xml", "xl/worksheets/sheet1.xml", "xl/sharedStrings.xml",
                "xl/styles.xml", "xl/theme/theme1.xml", "docProps/core.xml", "docProps/app.xml")) {
            assertTrue(Paketregeln.teilNameUeblich(Dateiformat.XLSX, name), name);
        }
        for (String name : List.of("word/header.xml", "word/header1234567.xml", "word/headerxx1.xml",
                "word/Document.xml", "word/mein.xml", "xl/workbook.xml", "docProps/thumbnail.jpeg",
                "word/theme/theme.xml", "x/word/styles.xml", "word/styles.xml.bak", "")) {
            assertFalse(Paketregeln.teilNameUeblich(Dateiformat.DOCX, name), name);
        }
        for (String name : List.of("word/document.xml", "xl/worksheets/sheet.xml", "xl/worksheets/sheet1234567.xml",
                "xl/worksheets/sheetx1.xml", "xl/mein.xml")) {
            assertFalse(Paketregeln.teilNameUeblich(Dateiformat.XLSX, name), name);
        }
    }

    @Test
    void namensraeumeNurDieFestenHerstellerpraefixe() {
        for (String gut : List.of("", "http://schemas.openxmlformats.org/wordprocessingml/2006/main",
                "http://schemas.microsoft.com/office/word/2010/wordml", "http://purl.org/dc/elements/1.1/",
                "http://purl.org/dc/terms/", "http://www.w3.org/XML/1998/namespace",
                "http://www.w3.org/2001/XMLSchema-instance", "urn:schemas-microsoft-com:vml",
                "urn:schemas-microsoft-com:office:office")) {
            assertTrue(Paketregeln.namensraumZulaessig(gut), gut);
        }
        for (String schlecht : List.of("urn:beispiel", "http://example.org/x", "http://purl.oclc.org/ooxml/x",
                "http://www.w3.org/1999/xlink", "http://www.w3.org/2001/XInclude", "http://schemas.microsoft.com/",
                "http://schemas.microsoft.com.example.org/office/", "https://schemas.openxmlformats.org/x",
                "http://www.w3.org/2000/svg")) {
            assertFalse(Paketregeln.namensraumZulaessig(schlecht), schlecht);
        }
    }

    @Test
    void technischeFormenWord() {
        String w = Paketregeln.NS_WORD;
        Set<String> ids = Set.of("rId1", "rId7");
        assertTrue(Paketregeln.technischeForm(w, "p", "rsidR", "00A10001", ids));
        assertTrue(Paketregeln.technischeForm(w, "p", "rsidRDefault", "00b20000", ids));
        assertTrue(Paketregeln.technischeForm(w, "rsid", "val", "00A10001", ids));
        assertTrue(Paketregeln.technischeForm(w, "rsidRoot", "val", "0A10001B", ids));
        assertFalse(Paketregeln.technischeForm(w, "p", "rsidR", "00A1000", ids), "sieben Ziffern");
        assertFalse(Paketregeln.technischeForm(w, "p", "rsidR", "00A100012", ids), "neun Ziffern");
        assertFalse(Paketregeln.technischeForm(w, "p", "rsidR", "00G10001", ids), "keine Hexziffer");
        assertFalse(Paketregeln.technischeForm(w, "p", "rsidR", "max@example.org", ids));
        assertFalse(Paketregeln.technischeForm(w, "p", "name", "00A10001", ids), "anderes Attribut");
        assertTrue(Paketregeln.technischeForm(Paketregeln.NS_WORD14, "p", "paraId", "1A2B3C01", ids));
        assertTrue(Paketregeln.technischeForm(Paketregeln.NS_WORD14, "p", "textId", "77777777", ids));
        assertFalse(Paketregeln.technischeForm(Paketregeln.NS_WORD14, "p", "paraId", "1A2B3C0", ids));
        assertFalse(Paketregeln.technischeForm(Paketregeln.NS_WORD14, "p", "andere", "1A2B3C01", ids));
        assertTrue(Paketregeln.technischeForm(Paketregeln.NS_VERWEIS, "hyperlink", "id", "rId7", ids));
        assertTrue(Paketregeln.technischeForm(Paketregeln.NS_VERWEIS, "blip", "embed", "rId1", ids));
        assertFalse(Paketregeln.technischeForm(Paketregeln.NS_VERWEIS, "hyperlink", "id", "rId99", ids),
                "kein vorhandener Verweis");
        assertFalse(Paketregeln.technischeForm(Paketregeln.NS_VERWEIS, "hyperlink", "id", "max@example.org", ids));
    }

    @Test
    void technischeFormCompatSettingUri_BefundDerMessungT1() {
        String w = Paketregeln.NS_WORD;
        assertTrue(Paketregeln.technischeForm(w, "compatSetting", "uri", "http://schemas.microsoft.com/office/word",
                Set.of()));
        assertFalse(Paketregeln.technischeForm(w, "compatSetting", "uri", "http://schemas.microsoft.com/office/word/",
                Set.of()), "nur genau dieser Wert");
        assertFalse(Paketregeln.technischeForm(w, "compatSetting", "uri", "http://example.org/word", Set.of()));
        assertFalse(Paketregeln.technischeForm(w, "compatSetting", "uri", "mailto:max@example.org", Set.of()));
        assertFalse(Paketregeln.technischeForm(w, "andere", "uri", "http://schemas.microsoft.com/office/word",
                Set.of()), "nur am Element compatSetting");
    }

    @Test
    void technischeFormenExcel() {
        Set<String> keine = Set.of();
        for (String bezug : List.of("A1", "B12", "AB345", "XFD1048576", "Z9")) {
            assertTrue(Paketregeln.technischeForm("", "c", "r", bezug, keine), bezug);
        }
        for (String schlecht : List.of("", "a1", "A", "1A", "ABCD1", "A0", "A01", "A1:B2", "max@example.org")) {
            assertFalse(Paketregeln.technischeForm("", "c", "r", schlecht, keine), schlecht);
        }
        assertTrue(Paketregeln.technischeForm("", "c", "s", "12", keine));
        assertFalse(Paketregeln.technischeForm("", "c", "s", "1a", keine));
        for (String t : List.of("b", "d", "e", "inlineStr", "n", "s", "str")) {
            assertTrue(Paketregeln.technischeForm("", "c", "t", t, keine), t);
        }
        assertFalse(Paketregeln.technischeForm("", "c", "t", "x", keine));
        assertTrue(Paketregeln.technischeForm("", "row", "r", "7", keine));
        assertFalse(Paketregeln.technischeForm("", "row", "r", "7a", keine));
        assertTrue(Paketregeln.technischeForm("", "row", "spans", "1:5", keine));
        assertTrue(Paketregeln.technischeForm("", "row", "spans", "1:5 7:9", keine));
        for (String schlecht : List.of("", "1:", ":5", "1-5", "1:5 ", "a:b", "1:5  7:9")) {
            assertFalse(Paketregeln.technischeForm("", "row", "spans", schlecht, keine), schlecht);
        }
        assertTrue(Paketregeln.technischeForm("", "col", "min", "2", keine));
        assertTrue(Paketregeln.technischeForm("", "col", "max", "16384", keine));
        assertFalse(Paketregeln.technischeForm("", "col", "width", "9", keine));
        assertFalse(Paketregeln.technischeForm("", "sheet", "name", "Tabelle1", keine));
        assertFalse(Paketregeln.technischeForm("urn:fremd", "c", "r", "A1", keine), "anderer Namensraum");
    }
}
