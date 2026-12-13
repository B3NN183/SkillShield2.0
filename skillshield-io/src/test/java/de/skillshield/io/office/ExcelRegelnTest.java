package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateiformat;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die reinen Formregeln fuer {@code .xlsx} (datei-import-stufe1 T-6; AK-43, D-24 c): der Wert einer Zahl-, Datums-,
 * Wahrheits- oder Fehlerzelle nur mit der strengen Form seines Typs, und die Standardstellen der Formatteile. Alle
 * Werte sind erfunden.
 */
class ExcelRegelnTest {

    @Test
    void zahlenMitStrengerForm() {
        for (String ok : List.of("0", "42", "-7", "+3", "0.5", ".5", "5.", "1.25E-3", "1e5", "-1.0E+10",
                "123456789012")) {
            assertTrue(ExcelRegeln.zellwertForm("", ok, 0), ok);
            assertTrue(ExcelRegeln.zellwertForm("n", ok, 0), ok);
        }
        for (String schlecht : List.of("", "-", "+", ".", "E5", "1E", "1E1234", "1,5", "1 2", "0x10", "a1", "1.2.3",
                "--1", "NaN", "max@example.org", "1".repeat(33))) {
            assertFalse(ExcelRegeln.zellwertForm("", schlecht, 0), schlecht);
        }
    }

    @Test
    void wahrheitsFehlerDatumUndVerweiseMitStrengerForm() {
        assertTrue(ExcelRegeln.zellwertForm("b", "0", 0));
        assertTrue(ExcelRegeln.zellwertForm("b", "1", 0));
        assertFalse(ExcelRegeln.zellwertForm("b", "2", 0));
        assertFalse(ExcelRegeln.zellwertForm("b", "wahr", 0));
        for (String fehler : List.of("#NULL!", "#DIV/0!", "#VALUE!", "#REF!", "#NAME?", "#NUM!", "#N/A",
                "#GETTING_DATA")) {
            assertTrue(ExcelRegeln.zellwertForm("e", fehler, 0), fehler);
        }
        assertFalse(ExcelRegeln.zellwertForm("e", "#GEHEIM!", 0));
        assertFalse(ExcelRegeln.zellwertForm("e", "#N/A extra", 0));
        for (String datum : List.of("2026-12-13", "2026-12-13T10:15:30", "2026-12-13T10:15:30Z",
                "2026-12-13T10:15:30.125Z", "2026-12-13T10:15:30.5")) {
            assertTrue(ExcelRegeln.zellwertForm("d", datum, 0), datum);
        }
        for (String schlecht : List.of("2026-12-1", "26-12-13", "2026/12/13", "2026-12-13T10:15",
                "2026-12-13T10:15:30.", "2026-12-13 10:15:30", "2026-12-13T10:15:30+01:00", "2026-12-13x")) {
            assertFalse(ExcelRegeln.zellwertForm("d", schlecht, 0), schlecht);
        }
        // der Verweis auf eine gemeinsame Zeichenfolge: eine Zahl unterhalb der Zahl der Zeichenfolgen
        assertTrue(ExcelRegeln.zellwertForm("s", "0", 1));
        assertTrue(ExcelRegeln.zellwertForm("s", "41", 42));
        assertFalse(ExcelRegeln.zellwertForm("s", "42", 42));
        assertFalse(ExcelRegeln.zellwertForm("s", "0", 0), "keine Zeichenfolge");
        assertFalse(ExcelRegeln.zellwertForm("s", "007", 100));
        assertFalse(ExcelRegeln.zellwertForm("s", "a", 100));
    }

    @Test
    void zelltypenOhneRegelHabenNieEineTechnischeForm() {
        for (String typ : List.of("str", "inlineStr", "x", "S", "N")) {
            assertFalse(ExcelRegeln.zellwertForm(typ, "1", 5), typ);
        }
    }

    @Test
    void dieStandardstellenDerFormatteileSindFest() {
        String w = Paketregeln.NS_WORD;
        String a = "http://schemas.openxmlformats.org/drawingml/2006/main";
        String t = Paketregeln.NS_TABELLE;
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, w, "styles", "style", w, "styleId"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, w, "styles", "style", w, "type"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, w, "style", "name", w, "val"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, w, "style", "basedOn", w, "val"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, w, "fonts", "font", w, "name"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, w, "rPr", "rFonts", w, "ascii"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, w, "pPr", "pStyle", w, "val"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, a, "", "theme", "", "name"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.DOCX, a, "minorFont", "latin", "", "typeface"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.XLSX, a, "themeElements", "fontScheme", "", "name"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.XLSX, t, "cellStyles", "cellStyle", "", "name"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.XLSX, t, "font", "name", "", "val"));
        assertTrue(Paketregeln.standardStelle(Dateiformat.XLSX, t, "rPr", "rFont", "", "val"));
        // das Elternelement zaehlt (S-3): ein Formularfeldname ist ein Lesezeichenname, kein Formatname
        assertFalse(Paketregeln.standardStelle(Dateiformat.DOCX, w, "ffData", "name", w, "val"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.DOCX, w, "body", "style", w, "styleId"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.DOCX, w, "p", "rFonts", w, "ascii"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.XLSX, t, "sheets", "cellStyle", "", "name"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.XLSX, t, "definedNames", "name", "", "val"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.DOCX, a, "x", "latin", "", "typeface"));
        // andere Stellen, andere Namensraeume, das andere Format: keine Standardstelle
        assertFalse(Paketregeln.standardStelle(Dateiformat.DOCX, w, "p", "bookmarkStart", w, "name"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.DOCX, w, "sdtPr", "tag", w, "val"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.DOCX, w, "styles", "style", "", "styleId"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.DOCX, t, "cellStyles", "cellStyle", "", "name"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.XLSX, w, "style", "name", w, "val"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.XLSX, t, "sheets", "sheet", "", "name"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.XLSX, t, "definedNames", "definedName", "", "name"));
        assertFalse(Paketregeln.standardStelle(Dateiformat.XLSX, a, "", "p", "", "name"));
    }
}
