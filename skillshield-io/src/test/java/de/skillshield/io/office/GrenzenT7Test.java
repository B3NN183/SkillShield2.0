package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen, die die Pruefung von T-6 und T-7 offen gelassen hat und nur festgehalten werden
 * (datei-import-stufe1 T-7, G-50, G-51; Dokumente folgen in T-8). Alle Daten sind erfunden.
 */
class GrenzenT7Test {

    private static final String BLATT = "xl/worksheets/sheet1.xml";
    private static final String MAPPE = "xl/workbook.xml";
    private static final String MC = "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"";
    private static final String HASH = "QUJDREVGZ2hpamtsbW5vcA==";
    private static final String NAME = "anwender-name-quarz";

    private static OoxmlBaukasten.Xlsx basis() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        return m;
    }

    private static byte[] amBlatt(String xml) {
        return WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>", "</sheetData>" + xml);
    }

    @Test
    void bekannteGrenzeG50_diePositivlisteGiltNurInTiefeZweiUndEinerEbeneMc_tieferLaeuftNurDieSperrliste()
            throws Exception {
        List<String> tiefer = List.of(
                // verschachteltes AlternateContent
                "<mc:AlternateContent " + MC + "><mc:Choice Requires=\"a\"><mc:AlternateContent><mc:Choice "
                        + "Requires=\"b\"><harmlos/></mc:Choice></mc:AlternateContent></mc:Choice>"
                        + "</mc:AlternateContent>",
                // Kind eines ext-Elements in extLst
                "<extLst><ext uri=\"{00000000-0000-0000-0000-000000000001}\"><harmlos/></ext></extLst>",
                // leerer Namensraum ab Tiefe drei
                "<extLst><ext uri=\"{00000000-0000-0000-0000-000000000001}\"><k xmlns=\"\">x</k></ext></extLst>");
        for (String xml : tiefer) {
            assertEquals("Betriebsliste", ExcelTestHilfe.text(amBlatt(xml)));
        }
        // die Sperrliste gilt in jeder Tiefe
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(amBlatt("<extLst><ext uri=\"x\">"
                + "<drawing/></ext></extLst>")));
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.OBJEKTE, e.teilart().orElseThrow());
    }

    @Test
    void bekannteGrenzeG51_kennwortHashesUndAnwenderNamenBleibenAlsDurchsuchterRestTextStehen() throws Exception {
        byte[] schutzBlatt = amBlatt("<sheetProtection sheet=\"1\" algorithmName=\"SHA-512\" hashValue=\"" + HASH
                + "\" saltValue=\"" + HASH + "\" spinCount=\"100000\"/>");
        byte[] bereich = amBlatt("<protectedRanges><protectedRange sqref=\"A1\" name=\"" + NAME
                + "\" password=\"" + HASH + "\"/></protectedRanges>");
        byte[] mappe = WordAbgelehntTest.ersetzeTeil(basis().bytes(), MAPPE, "<sheets>",
                "<workbookProtection workbookHashValue=\"" + HASH + "\" workbookSaltValue=\"" + HASH
                        + "\"/><fileSharing reservationPassword=\"" + HASH + "\"/><sheets>");
        for (byte[] xlsx : List.of(schutzBlatt, bereich, mappe)) {
            Auszug a = ExcelTestHilfe.auszug(xlsx);
            assertTrue(a.resttexte().contains(HASH), "der Hash ist Resttext und wird durchsucht");
        }
        assertTrue(ExcelTestHilfe.auszug(bereich).resttexte().contains(NAME), "der Name des Bereichs ist Resttext");

        byte[] docx = new OoxmlBaukasten.Docx().absatz("Betriebshandbuch").bytes();
        docx = WordAbgelehntTest.ersetzeTeil(docx, "word/settings.xml", "<w:defaultTabStop",
                "<w:documentProtection w:edit=\"readOnly\" w:enforcement=\"1\" w:hash=\"" + HASH + "\" w:salt=\""
                        + HASH + "\"/><w:writeProtection w:recommended=\"1\" w:hash=\"" + HASH
                        + "\"/><w:docVars><w:docVar w:name=\"" + NAME + "\" w:val=\"" + NAME
                        + "\"/></w:docVars><w:defaultTabStop");
        Auszug w = WordTestHilfe.auszug(docx);
        assertTrue(w.resttexte().contains(HASH));
        assertTrue(w.resttexte().contains(NAME), "der Name der Dokumentvariablen ist Resttext");
    }
}
