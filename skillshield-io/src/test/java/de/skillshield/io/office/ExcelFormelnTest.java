package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Formeln in {@code .xlsx} (datei-import-stufe1 T-6; AK-44, Vorgabe der Sicherheitspruefung): Jede Formel lehnt die
 * Datei ab (M-13 "Formeln" mit der Zahl der Stellen), auch in ausgeblendeten Blaettern, als gemeinsame oder
 * Matrixformel, in definierten Namen, bedingter Formatierung und Datenpruefung; ein Bezug auf eine andere Mappe
 * ({@code [1]}) ist M-13 "externe Verweise". Ausgenommen sind nur reine Bezuege, Zahlen und die woertliche Liste einer
 * Datenpruefung (AK-34). Alle Daten sind erfunden.
 */
class ExcelFormelnTest {

    private static final String MARKE = "formel-3d7a@example.org";
    private static final String BLATT = "xl/worksheets/sheet1.xml";

    private static OoxmlBaukasten.Xlsx basis() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        return m;
    }

    private static byte[] mitBlattXml(byte[] xlsx, String xml) {
        return WordAbgelehntTest.ersetzeTeil(xlsx, BLATT, "</sheetData>", "</sheetData>" + xml);
    }

    private static DateiAbgelehnt abgelehnt(byte[] xlsx) {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(xlsx));
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        OfficeTestHilfe.ohneSpur(e, MARKE);
        return e;
    }

    private static void formeln(byte[] xlsx, int zahl, String fall) {
        DateiAbgelehnt e = abgelehnt(xlsx);
        assertEquals(Teilart.FORMELN, e.teilart().orElseThrow(), fall);
        assertEquals(zahl, e.zahl(), fall);
    }

    // ------------------------------------------------------------------ Zellformeln (AK-44)

    @Test
    void eineZelleMitFormelLehntDieDateiAbMitDerZahl() {
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleFormel("A1", "SUM(B1:B3)", "6").zelleFormel("A2", "\"" + MARKE + "\"", "x")
                .zelleFormel("A3", "A1+1", "7");
        formeln(m.bytes(), 3, "drei Formelzellen");
    }

    @Test
    void auchEineFormelInEinemAusgeblendetenBlattZaehlt() {
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Intern").zustand("veryHidden").zelleFormel("A1", "1+1", "2");
        formeln(m.bytes(), 1, "ausgeblendetes Blatt");
    }

    @Test
    void gemeinsameUndMatrixFormelnZaehlenJeZelle() {
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>",
                "<row r=\"7\"><c r=\"A7\"><f t=\"shared\" ref=\"A7:A9\" si=\"0\">B1*2</f><v>2</v></c>"
                        + "<c r=\"A8\"><f t=\"shared\" si=\"0\"/><v>4</v></c>"
                        + "<c r=\"A9\"><f t=\"array\" ref=\"A9\">SUM(B1:B2)</f><v>3</v></c></row></sheetData>");
        formeln(xlsx, 3, "gemeinsam und Matrix");
    }

    @Test
    void eineFormelMitTextErgebnisLehntAbStattEinheitZuWerden() {
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>",
                "<row r=\"3\"><c r=\"A3\" t=\"str\"><f>\"" + MARKE + "\"</f><v>" + MARKE
                        + "</v></c></row></sheetData>");
        formeln(xlsx, 1, "Text-Ergebnis einer Formel");
    }

    @Test
    void einBezugAufEineAndereMappeInEinerZellformelIstEinExternerVerweis() {
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleFormel("A1", "[1]Daten!A1", "x");
        DateiAbgelehnt e = abgelehnt(m.bytes());
        assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
    }

    // ------------------------------------------------------------------ definierte Namen

    @Test
    void ein_definierterNameMitFormelLehntAb_einReinerBezugNicht() throws Exception {
        for (String formel : List.of("SUM(Tabelle1!$A$1:$A$3)", "\"" + MARKE + "\"", "Tabelle1!$A$1+1",
                "INDIRECT(\"A1\")", "Tabelle1!A1:B")) {
            formeln(basis().definierterName("Name1", formel).bytes(), 1, formel);
        }
        for (String bezug : List.of("Tabelle1!$A$1", "Tabelle1!$A$1:$B$3", "'Mein Blatt'!A1:C9", "$A:$B", "$1:$2",
                "Tabelle1!$A:$B,Tabelle1!$1:$2", "'It''s'!$B$2", "Tabelle1!XFD1048576")) {
            assertEquals("Betriebsliste", ExcelTestHilfe.text(basis().definierterName("Druckbereich", bezug).bytes()),
                    bezug);
        }
    }

    @Test
    void einDefinierterNameMitBezugAufEineAndereMappeIstEinExternerVerweis() {
        for (String text : List.of("[1]Daten!$A$1", "'[2]Blatt'!A1", "SUM([3]x!A1)")) {
            DateiAbgelehnt e = abgelehnt(basis().definierterName("Extern", text).bytes());
            assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow(), text);
        }
    }

    @Test
    void derBezugEinesDefiniertenNamensStehtImRestUndWirdDurchsucht() throws Exception {
        Auszug a = ExcelTestHilfe.auszug(basis().definierterName("Druckbereich", "Tabelle1!$A$1:$B$3").bytes());
        assertTrue(a.resttexte().contains("Tabelle1!$A$1:$B$3"));
        assertTrue(a.resttexte().contains("Druckbereich"));
    }

    // ------------------------------------------------------------------ bedingte Formatierung und Datenpruefung

    @Test
    void eineFormelInDerBedingtenFormatierungLehntAb() {
        byte[] xlsx = mitBlattXml(basis().bytes(), "<conditionalFormatting sqref=\"A1\"><cfRule type=\"expression\" "
                + "priority=\"1\"><formula>LEN(A1)&gt;5</formula></cfRule></conditionalFormatting>");
        formeln(xlsx, 1, "cfRule");
    }

    @Test
    void einSchwellenwertAlsFormelInDerBedingtenFormatierungLehntAb() {
        byte[] xlsx = mitBlattXml(basis().bytes(), "<conditionalFormatting sqref=\"A1\"><cfRule type=\"dataBar\" "
                + "priority=\"1\"><dataBar><cfvo type=\"formula\" val=\"MAX(B1:B9)\"/><cfvo type=\"max\"/></dataBar>"
                + "</cfRule></conditionalFormatting>");
        formeln(xlsx, 1, "cfvo");
        byte[] zahl = mitBlattXml(basis().bytes(), "<conditionalFormatting sqref=\"A1\"><cfRule type=\"dataBar\" "
                + "priority=\"1\"><dataBar><cfvo type=\"num\" val=\"5\"/><cfvo type=\"max\"/></dataBar></cfRule>"
                + "</conditionalFormatting>");
        assertEquals("Betriebsliste", textOhneAblehnung(zahl));
    }

    @Test
    void eineFormelInDerDatenpruefungLehntAb_dieWoertlicheListeUndEinBezugNicht() throws Exception {
        byte[] formel = mitBlattXml(basis().bytes(), "<dataValidations count=\"1\"><dataValidation type=\"custom\" "
                + "sqref=\"A1\"><formula1>AND(A1&gt;0,A1&lt;9)</formula1></dataValidation></dataValidations>");
        formeln(formel, 1, "formula1");
        byte[] zwei = mitBlattXml(basis().bytes(), "<dataValidations count=\"1\"><dataValidation type=\"whole\" "
                + "operator=\"between\" sqref=\"A1\"><formula1>1+1</formula1><formula2>=B1</formula2>"
                + "</dataValidation></dataValidations>");
        formeln(zwei, 2, "formula1 und formula2");
        for (String ok : List.of("\"eins,zwei,drei\"", "Tabelle1!$A$1:$A$5", "0", "100", "-5.5")) {
            byte[] d = mitBlattXml(basis().bytes(), "<dataValidations count=\"1\"><dataValidation type=\"list\" "
                    + "sqref=\"A1\"><formula1>" + ok.replace("\"", "&quot;") + "</formula1></dataValidation>"
                    + "</dataValidations>");
            assertEquals("Betriebsliste", ExcelTestHilfe.text(d), ok);
        }
        // die woertliche Liste ist Resttext und wird durchsucht (AK-34)
        Auszug a = ExcelTestHilfe.auszug(mitBlattXml(basis().bytes(), "<dataValidations count=\"1\">"
                + "<dataValidation type=\"list\" sqref=\"A1\"><formula1>\"eins," + MARKE
                + "\"</formula1></dataValidation></dataValidations>"));
        assertTrue(a.resttexte().contains("\"eins," + MARKE + "\""));
    }

    @Test
    void eineWoertlicheListeNurMitEinemGanzenAnfuehrungszeichenpaarIstKeineFormel() {
        assertTrue(ExcelRegeln.literaleListe("\"a,b\""));
        assertTrue(ExcelRegeln.literaleListe("\"a\"\"b\""));
        assertFalse(ExcelRegeln.literaleListe("\"a\"&\"b\""), "Verkettung ist eine Formel");
        assertFalse(ExcelRegeln.literaleListe("\"a\" & B1"));
        assertFalse(ExcelRegeln.literaleListe("\"a"));
        assertFalse(ExcelRegeln.literaleListe("\""));
        assertFalse(ExcelRegeln.literaleListe("a,b"));
    }

    @Test
    void dieFormelderErweiterungenWirdWieEineFormelBehandelt() {
        String x14 = "<extLst><ext uri=\"{CCE6A557-97BC-4b89-ADB6-D9C93CAAB3DF}\" "
                + "xmlns:x14=\"http://schemas.microsoft.com/office/spreadsheetml/2009/9/main\" "
                + "xmlns:xm=\"http://schemas.microsoft.com/office/excel/2006/main\"><x14:dataValidations count=\"1\">"
                + "<x14:dataValidation type=\"custom\"><x14:formula1><xm:f>A1*2</xm:f></x14:formula1>"
                + "<xm:sqref>B1</xm:sqref></x14:dataValidation></x14:dataValidations></ext></extLst>";
        formeln(mitBlattXml(basis().bytes(), x14), 1, "x14 Datenpruefung");
        String bezug = x14.replace("A1*2", "Tabelle1!$A$1:$A$5");
        assertEquals("Betriebsliste", textOhneAblehnung(mitBlattXml(basis().bytes(), bezug)));
    }

    private static String textOhneAblehnung(byte[] xlsx) {
        try {
            return ExcelTestHilfe.text(xlsx);
        } catch (DateiAbgelehnt e) {
            throw new AssertionError("nicht abgelehnt erwartet: " + e.grund() + " " + e.teilart(), e);
        }
    }

    // ------------------------------------------------------------------ Formregeln

    @Test
    void reineBezuegeUndFremdeFormen() {
        for (String ok : List.of("A1", "$A$1", "A1:B2", "Blatt1!A1", "'Blatt 1'!A1:B2", "A:A", "1:3", "$C:$E",
                "Blatt1!A1,Blatt2!B2")) {
            assertTrue(ExcelRegeln.reinerBezug(ok), ok);
        }
        for (String schlecht : List.of("", "A1+B1", "SUM(A1)", "A1:", ":A1", "A1:2", "XFE1", "A1048577", "A0",
                "'offen!A1", "Blatt1!", "'a[1]'!A1", "A1,", "TabelleXY", "A1 B2")) {
            assertFalse(ExcelRegeln.reinerBezug(schlecht), schlecht);
        }
    }

    // ------------------------------------------------------------------ S-1: Blattnamen ohne Anfuehrungszeichen

    private static final List<String> KEINE_BEZUEGE = List.of("cmd|calc!A1", "MSEXCEL|x!A1", "a&b!A1", "X+Y!A1",
            "x=y!A1", "a<b!A1", "a;b!A1", "a%b!A1", "a^b!A1", "a b!A1", "a-b!A1", "1abc!A1", "'cmd|calc'!A1",
            "'a|b'!A1", "Tabelle1!A1|B2");

    @Test
    void einBlattnameOhneAnfuehrungszeichenIstNurNachExcelRegelEinBezug_s1() {
        for (String formel : KEINE_BEZUEGE) {
            assertFalse(ExcelRegeln.reinerBezug(formel), formel);
        }
        for (String ok : List.of("Tabelle1!A1", "Sheet_1.x!A1", "'a&b'!A1", "'X+Y'!A1", "'a b'!A1", "Übersicht!A1",
                "_x!A1")) {
            assertTrue(ExcelRegeln.reinerBezug(ok), ok);
        }
    }

    @Test
    void einDefinierterNameMitDdeTrennerOderOperatorImBlattnamenLehntAb_s1() {
        for (String formel : KEINE_BEZUEGE) {
            formeln(basis().definierterName("Name1", formel).bytes(), 1, formel);
        }
    }

    // ------------------------------------------------------------------ S-2: Schwellenwerte, formelwertige Attribute

    @Test
    void derWertEinesSchwellenwertsIstBeiJedemTypFormeltext_s2() throws Exception {
        for (String typ : List.of("num", "percent", "percentile", "min", "max", "formula")) {
            byte[] formel = mitBlattXml(basis().bytes(), "<conditionalFormatting sqref=\"A1\"><cfRule type=\"dataBar\" "
                    + "priority=\"1\"><dataBar><cfvo type=\"" + typ + "\" val=\"WEBSERVICE(&quot;x&quot;)\"/>"
                    + "<cfvo type=\"max\"/></dataBar></cfRule></conditionalFormatting>");
            formeln(formel, 1, typ);
            for (String ok : List.of("5", "-2.5", "Tabelle1!$A$1")) {
                byte[] d = mitBlattXml(basis().bytes(), "<conditionalFormatting sqref=\"A1\"><cfRule "
                        + "type=\"dataBar\" priority=\"1\"><dataBar><cfvo type=\"" + typ + "\" val=\"" + ok
                        + "\"/><cfvo type=\"max\"/></dataBar></cfRule></conditionalFormatting>");
                assertEquals("Betriebsliste", ExcelTestHilfe.text(d), typ + " " + ok);
            }
        }
        byte[] extern = mitBlattXml(basis().bytes(), "<conditionalFormatting sqref=\"A1\"><cfRule type=\"dataBar\" "
                + "priority=\"1\"><dataBar><cfvo type=\"num\" val=\"[1]Daten!A1\"/><cfvo type=\"max\"/></dataBar>"
                + "</cfRule></conditionalFormatting>");
        assertEquals(Teilart.EXTERNE_VERWEISE, abgelehnt(extern).teilart().orElseThrow());
    }

    @Test
    void formelwertigeAttributeDerSteuerelementeZaehlenAlsFormel_s2() {
        for (String attribut : List.of("fmlaGroup", "fmlaLink", "fmlaRange", "fmlaTxbx", "fmlaMacro")) {
            // in extLst: ein direktes Kind des Blatts muss auf der Positivliste stehen (Durchlauf 3)
            formeln(mitBlattXml(basis().bytes(), "<extLst><ctrlProp " + attribut
                    + "=\"INDIRECT(&quot;A1&quot;)\"/></extLst>"), 1, attribut);
        }
    }

    @Test
    void externeBezuegeWerdenAnDerZahlInEckigenKlammernErkannt() {
        assertTrue(ExcelRegeln.externerBezug("[1]Blatt!A1"));
        assertTrue(ExcelRegeln.externerBezug("x+'[12]Blatt'!A1"));
        assertFalse(ExcelRegeln.externerBezug("Tabelle1[Spalte]"));
        assertFalse(ExcelRegeln.externerBezug("[ab]"));
        assertFalse(ExcelRegeln.externerBezug("[1"));
        assertFalse(ExcelRegeln.externerBezug("keine Klammer"));
    }
}
