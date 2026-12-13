package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.export.Restsuche;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Die Restsuche fuer {@code .xlsx} (datei-import-stufe1 T-6; AK-34, AK-71, V-1, V-2, V-3, Vorgaben der
 * Sicherheitspruefung): Blattnamen, definierte Namen, Texte der Datenpruefung, Kopf- und Fusszeilen, Hyperlink- und
 * Namensfelder landen in den Resttexten; Zellwerte entfallen nur mit der strengen Form ihres Typs; die technischen
 * Formen sind an die Grenzen von Excel gebunden; der Fehlalarm-Korpus liefert 0 Funde; Standardnamen sperren das
 * Speichern nicht. Messwerte stehen in {@code target/datei-messung}. Alle Daten sind erfunden.
 */
class ExcelRestsucheTest {

    private static final String MARKE = "restmarke-5a19";
    private static final String BLATT = "xl/worksheets/sheet1.xml";

    private static OoxmlBaukasten.Xlsx basis() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        return m;
    }

    private static List<String> rest(byte[] xlsx) throws Exception {
        return ExcelTestHilfe.auszug(xlsx).resttexte();
    }

    private static boolean enthaelt(List<String> rest, String teil) {
        return rest.stream().anyMatch(s -> s.contains(teil));
    }

    private static byte[] mitBlattXml(String xml) {
        return WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>", "</sheetData>" + xml);
    }

    // ------------------------------------------------------------------ AK-71 Fehlalarme (Messung)

    @Test
    void derFehlalarmKorpusHat0FundeInEinheitenUndResttexten_mitAllenVierScannern() throws Exception {
        List<Function<String, List<Finding>>> scanner = List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-a.txt"), DateiTestHilfe.mitProfil("profil/profil-b.txt"),
                DateiTestHilfe.mitArvisPro());
        int dateien = 0;
        int resttexte = 0;
        int zeichen = 0;
        int einheiten = 0;
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (d.docx()) {
                continue;
            }
            dateien++;
            Auszug a = ExcelTestHilfe.auszug(d.bytes());
            resttexte += a.resttexte().size();
            einheiten += a.einheiten().size();
            for (String r : a.resttexte()) {
                zeichen += r.length();
            }
            for (int si = 0; si < scanner.size(); si++) {
                Function<String, List<Finding>> s = scanner.get(si);
                assertEquals(0, Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), s, Set.of(), Set.of())
                        .sperrend(), d.id() + " Scanner " + si);
                for (Einheit e : si == 3 ? List.<Einheit>of() : a.einheiten()) {
                    assertEquals(0, s.apply(e.text()).size(), d.id() + " Scanner " + si + " Einheit " + e.text());
                }
            }
        }
        assertEquals(OfficeFehlalarmKorpus.JE_FORMAT, dateien);
        DateiTestHilfe.schreibeMessung("t6-fehlalarm-excel.txt", List.of("xlsx-dateien=" + dateien + " einheiten="
                + einheiten + " resttexte=" + resttexte + " zeichen=" + zeichen + " funde=0"));
    }

    @Test
    void dieAusgabeDesKorpusIstBisAufDieEigenschaftenByteGleichProTeil() throws Exception {
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (d.docx()) {
                continue;
            }
            Auszug a = ExcelTestHilfe.auszug(d.bytes());
            byte[] ausgabe = a.schreiben(List.of(), a.text());
            var vorher = WordTestHilfe.teileMitJdk(d.bytes());
            var nachher = WordTestHilfe.teileMitJdk(ausgabe);
            assertEquals(List.copyOf(vorher.keySet()), List.copyOf(nachher.keySet()), d.id());
            for (String name : vorher.keySet()) {
                if (name.startsWith("docProps/")) {
                    assertTrue(nachher.get(name).length < 400, d.id() + " " + name);
                } else {
                    assertEquals(new String(vorher.get(name), StandardCharsets.ISO_8859_1),
                            new String(nachher.get(name), StandardCharsets.ISO_8859_1), d.id() + " " + name);
                }
            }
        }
    }

    /**
     * Eine Tabelle mit den Standardnamen und -werten, die jede echte Excel-Datei traegt: Blattnamen "Sheet1" und
     * "Tabelle1", Stilnamen in {@code styles.xml}, Zahlenformate, Design, Arbeitsmappen- und Blattangaben.
     */
    static byte[] standardMappe() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Sheet1").zelleInline("A1", "Betriebsliste");
        m.blatt("Tabelle1").zelleInline("A1", "Zwei");
        m.blatt("Tabelle2").zelleInline("A1", "Drei");
        m.blatt("Table 1").zelleInline("A1", "Vier");
        byte[] x = m.bytes();
        x = WordAbgelehntTest.ersetzeTeil(x, "xl/styles.xml", "<fonts count=\"1\">",
                "<numFmts count=\"2\"><numFmt numFmtId=\"164\" formatCode=\"#,##0.00\\ &quot;€&quot;\"/>"
                        + "<numFmt numFmtId=\"165\" formatCode=\"dd/mm/yyyy\"/></numFmts><fonts count=\"1\">");
        x = WordAbgelehntTest.ersetzeTeil(x, "xl/styles.xml", "</styleSheet>", "<cellStyles count=\"5\">"
                + "<cellStyle name=\"Standard\" xfId=\"0\" builtinId=\"0\"/><cellStyle name=\"Normal\" xfId=\"0\" "
                + "builtinId=\"0\"/><cellStyle name=\"Hyperlink\" xfId=\"1\" builtinId=\"8\"/><cellStyle "
                + "name=\"Currency\" xfId=\"2\" builtinId=\"4\"/><cellStyle name=\"Heading 1\" xfId=\"3\" "
                + "builtinId=\"16\"/></cellStyles><dxfs count=\"0\"/><tableStyles count=\"0\" "
                + "defaultTableStyle=\"TableStyleMedium2\" defaultPivotStyle=\"PivotStyleLight16\"/></styleSheet>");
        x = WordAbgelehntTest.ersetzeTeil(x, "xl/workbook.xml", "<bookViews><workbookView/></bookViews>",
                "<fileVersion appName=\"xl\" lastEdited=\"7\" lowestEdited=\"7\" rupBuild=\"22228\"/><workbookPr "
                        + "defaultThemeVersion=\"166925\" codeName=\"DieseArbeitsmappe\"/><bookViews><workbookView "
                        + "xWindow=\"0\" yWindow=\"0\" windowWidth=\"28800\" windowHeight=\"12300\" "
                        + "activeTab=\"1\"/></bookViews>");
        x = WordAbgelehntTest.ersetzeTeil(x, BLATT, "<worksheet ", "<worksheet xmlns:mc=\"http://schemas."
                + "openxmlformats.org/markup-compatibility/2006\" xmlns:x14ac=\"http://schemas.microsoft.com/office/"
                + "spreadsheetml/2009/9/ac\" xmlns:xr=\"http://schemas.microsoft.com/office/spreadsheetml/2014/"
                + "revision\" mc:Ignorable=\"x14ac xr\" xr:uid=\"{00000000-0001-0000-0000-000000000000}\" ");
        x = WordAbgelehntTest.ersetzeTeil(x, BLATT, "<dimension ref=\"A1\"/>", "<sheetPr codeName=\"Tabelle1\"/>"
                + "<dimension ref=\"A1:C3\"/>");
        x = WordAbgelehntTest.ersetzeTeil(x, BLATT, "<pageMargins ", "<pageSetup paperSize=\"9\" "
                + "orientation=\"portrait\" horizontalDpi=\"0\" verticalDpi=\"0\"/><pageMargins ");
        return WordAbgelehntTest.ersetzeTeil(x, BLATT, "<sheetFormatPr defaultRowHeight=\"15\"/>",
                "<sheetFormatPr defaultRowHeight=\"14.4\"/><cols><col min=\"1\" max=\"1\" width=\"25.71\" "
                        + "customWidth=\"1\"/></cols>");
    }

    @Test
    void standardBlattnamenStilnamenUndDesignSindKeinFehlalarm_mitAllenVierScannern() throws Exception {
        Auszug a = ExcelTestHilfe.auszug(standardMappe());
        List<Function<String, List<Finding>>> scanner = List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-a.txt"), DateiTestHilfe.mitProfil("profil/profil-b.txt"),
                DateiTestHilfe.mitArvisPro());

        for (String erwartet : List.of("Sheet1", "Tabelle1", "Table 1", "Standard", "Normal", "Heading 1",
                "TableStyleMedium2", "PivotStyleLight16", "Calibri", "Office", "Calibri Light")) {
            assertTrue(a.resttexte().contains(erwartet), erwartet + " steht im Rest");
        }
        int funde = 0;
        for (Function<String, List<Finding>> s : scanner) {
            funde += Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), s, Set.of(), Set.of()).sperrend();
        }
        assertEquals(0, funde);
        DateiTestHilfe.schreibeMessung("t6-fehlalarm-standard.txt", List.of("resttexte=" + a.resttexte().size()
                + " nurGanz=" + a.resttexteNurGanz().size() + " scanner=" + scanner.size() + " funde=" + funde));
    }

    @Test
    void einBeziehungsteilMitAndererSchreibweiseDerEndungWirdWieEinBeziehungsteilGelesen_s1() throws Exception {
        String adresse = "https://example.org/" + MARKE;
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleInline("A1", "x").hyperlink("A1", adresse);
        byte[] xlsx = m.bytes();
        for (String endung : List.of("RELS", "Rels", "rELs")) {
            byte[] umbenannt = WordTestHilfe.umbenennen(xlsx, "xl/worksheets/_rels/sheet2.xml.rels",
                    "xl/worksheets/_rels/sheet2.xml." + endung);

            Auszug a = ExcelTestHilfe.auszug(umbenannt);

            assertTrue(a.text().endsWith(adresse), endung + ": das Ziel ist eine Einheit");
            assertFalse(enthaelt(a.resttexte(), MARKE), endung + ": und kein Resttext");
        }
    }

    @Test
    void einExternesZielDasKeinSegmentWurdeWirdAbgelehntStattDurchgelassen_s1() throws Exception {
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleInline("A1", "x").hyperlink("A1", "https://example.org/x");
        Officepaket paket = ExcelTestHilfe.paket(m.bytes());

        // Erweitert durch datei-import-stufe1 T-7: die Fassung mit drei Parametern entfaellt, das Verhalten bleibt
        var e = OfficeTestHilfe.abgelehnt(() -> Resttexte.sammeln(paket, java.util.Map.of(), java.util.Map.of(),
                java.util.Map.of()));

        assertEquals(de.skillshield.io.Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
    }

    // ------------------------------------------------------------------ AK-34: die Stellen

    @Test
    void blattnameDefinierterNameKopfUndFusszeileSindResttextUndKeineEinheit() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx().definierterName(MARKE + "-name", "Tabelle1!$A$1");
        m.blatt(MARKE + "-blatt").zelleInline("A1", "Betriebsliste").druckkopf(MARKE + "-kopf", MARKE + "-fuss");
        Auszug a = ExcelTestHilfe.auszug(m.bytes());

        assertEquals("Betriebsliste", a.text());
        for (String ort : List.of("-name", "-blatt", "-kopf", "-fuss")) {
            assertTrue(enthaelt(a.resttexte(), MARKE + ort), ort);
        }
    }

    @Test
    void alleKopfUndFusszeilenDesDruckbildsUndTexteDerDatenpruefungSindRest() throws Exception {
        byte[] xlsx = mitBlattXml("<dataValidations count=\"1\"><dataValidation type=\"list\" allowBlank=\"1\" "
                + "showInputMessage=\"1\" showErrorMessage=\"1\" errorTitle=\"" + MARKE + "-ft\" error=\"" + MARKE
                + "-f\" promptTitle=\"" + MARKE + "-et\" prompt=\"" + MARKE + "-e\" sqref=\"A1\"><formula1>\"a,b\""
                + "</formula1></dataValidation></dataValidations><headerFooter differentOddEven=\"1\" "
                + "differentFirst=\"1\"><oddHeader>" + MARKE + "-oh</oddHeader><oddFooter>" + MARKE
                + "-of</oddFooter><evenHeader>" + MARKE + "-eh</evenHeader><evenFooter>" + MARKE
                + "-ef</evenFooter><firstHeader>" + MARKE + "-fh</firstHeader><firstFooter>" + MARKE
                + "-ff</firstFooter></headerFooter>");

        List<String> rest = rest(xlsx);

        for (String ort : List.of("-ft", "-f", "-et", "-e", "-oh", "-of", "-eh", "-ef", "-fh", "-ff")) {
            assertTrue(rest.contains(MARKE + ort), ort);
        }
    }

    @Test
    void felderEinesDefiniertenNamensUndVonHyperlinksSindRest() throws Exception {
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), "xl/workbook.xml", "</sheets>",
                "</sheets><definedNames><definedName name=\"Bereich\" comment=\"" + MARKE + "-kommentar\" "
                        + "description=\"" + MARKE + "-beschreibung\" help=\"" + MARKE + "-hilfe\" statusBar=\""
                        + MARKE + "-status\" customMenu=\"" + MARKE + "-menue\">Tabelle1!$A$1</definedName>"
                        + "</definedNames>");
        byte[] mitLink = WordAbgelehntTest.ersetzeTeil(xlsx, BLATT, "</sheetData>", "</sheetData><hyperlinks>"
                + "<hyperlink ref=\"A1\" location=\"" + MARKE + "-ort\" display=\"" + MARKE + "-anzeige\" "
                + "tooltip=\"" + MARKE + "-tipp\"/></hyperlinks>");

        List<String> rest = rest(mitLink);

        for (String ort : List.of("-kommentar", "-beschreibung", "-hilfe", "-status", "-menue", "-ort", "-anzeige",
                "-tipp")) {
            assertTrue(rest.contains(MARKE + ort), ort);
        }
    }

    @Test
    void weitereTextstellenDesBlattsSindRest_filterBedingteFormatierungKommentarUndAnweisung() throws Exception {
        byte[] xlsx = mitBlattXml("<autoFilter ref=\"A1:A9\"><filterColumn colId=\"0\"><filters><filter val=\""
                + MARKE + "-filter\"/></filters></filterColumn></autoFilter><conditionalFormatting sqref=\"A1\">"
                + "<cfRule type=\"containsText\" priority=\"1\" operator=\"containsText\" text=\"" + MARKE
                + "-text\"/></conditionalFormatting><!--" + MARKE + "-kommentar--><?" + MARKE + "-pi daten?>"
                + "<sheetProtection sheet=\"1\" algorithmName=\"" + MARKE + "-algo\"/>");

        List<String> rest = rest(xlsx);

        for (String ort : List.of("-filter", "-text", "-kommentar", "-pi", "-algo")) {
            assertTrue(rest.contains(MARKE + ort), ort);
        }
    }

    @Test
    void eineEinheitIstNieZugleichResttext() throws Exception {
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleInline("A1", "Text " + MARKE).zelleErgebnis("B1", "Ergebnis " + MARKE + "2");
        m.gemeinsam("Zeichenfolge " + MARKE + "3");
        Auszug a = ExcelTestHilfe.auszug(m.bytes());

        assertTrue(a.text().contains(MARKE));
        assertFalse(enthaelt(a.resttexte(), MARKE));
    }

    @Test
    void dieNamenSindResttextWieBeiWord_v1() throws Exception {
        // Erweitert durch datei-import-stufe1 T-6 (Durchlauf 3): das Element liegt in extLst, ein direktes Kind des
        // Blatts im Tabellen-Namensraum muss auf der Positivliste stehen
        byte[] xlsx = mitBlattXml("<extLst><" + MARKE + "-element " + MARKE + "-attr=\"1\" xmlns:" + MARKE
                + "-praefix=\"http://schemas.openxmlformats.org/" + MARKE + "-adresse\"/></extLst>");

        List<String> rest = rest(xlsx);

        assertTrue(rest.contains(MARKE + "-element"));
        assertTrue(rest.contains(MARKE + "-attr"));
        assertTrue(rest.contains(MARKE + "-praefix"));
        assertTrue(rest.contains("http://schemas.openxmlformats.org/" + MARKE + "-adresse"));
    }

    @Test
    void dieNamensraumAdressenDerBekanntenExcelErweiterungenSindKeinResttext() throws Exception {
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "<worksheet ", "<worksheet "
                + "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\" "
                + "xmlns:x14ac=\"http://schemas.microsoft.com/office/spreadsheetml/2009/9/ac\" "
                + "xmlns:xr=\"http://schemas.microsoft.com/office/spreadsheetml/2014/revision\" "
                + "xmlns:xr2=\"http://schemas.microsoft.com/office/spreadsheetml/2015/revision2\" "
                + "xmlns:xr3=\"http://schemas.microsoft.com/office/spreadsheetml/2016/revision3\" "
                + "xmlns:xm=\"http://schemas.microsoft.com/office/excel/2006/main\" ");

        List<String> rest = rest(xlsx);

        assertTrue(rest.stream().noneMatch(s -> s.startsWith("http://")), rest.toString());
    }

    // ------------------------------------------------------------------ Zellwerte: nur mit strenger Form technisch

    @Test
    void einZahlenwertMitStrengerFormEntfaelltAusDemRest_jederAndereBleibtDrin() throws Exception {
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>",
                "<row r=\"2\"><c r=\"A2\"><v>4711</v></c><c r=\"B2\" t=\"n\"><v>-0.5E-3</v></c>"
                        + "<c r=\"C2\"><v>" + MARKE + "-zahl</v></c><c r=\"D2\" t=\"b\"><v>maria@example.org</v></c>"
                        + "<c r=\"E2\" t=\"e\"><v>#N/A</v></c><c r=\"F2\" t=\"e\"><v>#GEHEIM!</v></c>"
                        + "<c r=\"G2\" t=\"d\"><v>2026-12-13</v></c><c r=\"H2\" t=\"d\"><v>kein-datum</v></c>"
                        + "<c r=\"I2\" t=\"s\"><v>0</v></c><c r=\"J2\" t=\"s\"><v>77</v></c>"
                        + "<c r=\"K2\" t=\"inlineStr\"><v>" + MARKE + "-roh</v></c></row></sheetData>");
        // eine gemeinsame Zeichenfolge, damit "0" ein gueltiger Verweis ist
        xlsx = WordAbgelehntTest.ersetzeTeil(xlsx, "xl/sharedStrings.xml", "uniqueCount=\"0\">",
                "uniqueCount=\"1\"><si><t>eins</t></si>");

        List<String> rest = rest(xlsx);

        for (String technisch : List.of("4711", "-0.5E-3", "#N/A", "2026-12-13")) {
            assertFalse(rest.contains(technisch), technisch);
        }
        for (String text : List.of(MARKE + "-zahl", "maria@example.org", "#GEHEIM!", "kein-datum", "77",
                MARKE + "-roh")) {
            assertTrue(rest.contains(text), text);
        }
    }

    @Test
    void einFundInEinemZahlenfeldMitFalscherFormSperrtDasSpeichern() throws Exception {
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>",
                "<row r=\"2\"><c r=\"A2\"><v>maria@example.org</v></c></row></sheetData>");
        Auszug a = ExcelTestHilfe.auszug(xlsx);
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();

        assertEquals(1, Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), scanner, Set.of(), Set.of())
                .sperrend());
    }

    @Test
    void dieTechnischenFormenSindAnDieGrenzenVonExcelGebunden() {
        String t = Paketregeln.NS_TABELLE;
        Set<String> keine = Set.of();
        // passt: die letzte Zelle, die letzte Zeile, die letzte Spalte
        assertTrue(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "c", "r", "XFD1048576", keine));
        assertTrue(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "row", "r", "1048576", keine));
        assertTrue(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "col", "max", "16384", keine));
        assertTrue(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "c", "s", "65535", keine));
        assertTrue(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "row", "spans", "1:16384", keine));
        // darueber: keine technische Form mehr
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "c", "r", "XFE1", keine));
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "c", "r", "A1048577", keine));
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "row", "r", "1048577", keine));
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "col", "min", "16385", keine));
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "c", "s", "65536", keine));
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "row", "spans", "1:16385", keine));
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "col", "min", "0", keine));
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", "c", "r", "A1:B2", keine));
    }

    @Test
    void kvnrLanrUndBsnrPassenNichtMehrAlsTechnischeForm() throws Exception {
        // Formen wie Versichertennummer (Buchstabe und neun Ziffern), Arztnummer und Betriebsstaette (neun Ziffern):
        // erfundene Werte, keine echten
        String t = Paketregeln.NS_TABELLE;
        // die Werte werden zusammengesetzt: keine neunstellige Ziffernfolge im Quelltext (TestdatenSynthetischTest)
        String eins = "1".repeat(9);
        String neunen = "9".repeat(9);
        String nullen = "0".repeat(9);
        String folge = "12345" + "6789";
        String kvnr = "A" + "0".repeat(8) + "1";
        for (String wert : List.of(kvnr, "Z" + folge, folge, neunen, nullen, eins)) {
            for (String[] stelle : List.of(new String[] {"c", "r"}, new String[] {"c", "s"}, new String[] {"row", "r"},
                    new String[] {"col", "min"}, new String[] {"col", "max"}, new String[] {"row", "spans"})) {
                assertFalse(Paketregeln.technischeForm(t, Dateiformat.XLSX, "", stelle[0], stelle[1], wert, Set.of()),
                        wert + " " + stelle[0] + "/" + stelle[1]);
            }
        }
        // und so steht ein solcher Wert im Rest und wird durchsucht (die Zeile ist nicht sinnvoll, wird aber gelesen)
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "<sheetData>",
                "<sheetData><row r=\"" + folge + "\"><c r=\"" + kvnr + "\" s=\"" + neunen + "\"/></row>");
        assertTrue(rest(xlsx).containsAll(List.of(folge, kvnr, neunen)));
    }

    @Test
    void einElementImTabellenNamensraumEinerDocxIstKeinZellbezug_unddasGegenstueckBleibt() {
        String t = Paketregeln.NS_TABELLE;
        assertFalse(Paketregeln.technischeForm(t, Dateiformat.DOCX, "", "c", "r", "A1", Set.of()));
        assertFalse(Paketregeln.technischeForm(Paketregeln.NS_WORD, Dateiformat.XLSX, "", "c", "r", "A1", Set.of()));
    }

    // ------------------------------------------------------------------ Standardnamen

    private static Set<String> werteMitStandardnamen() {
        return Set.of("Office Support", "Calibri Beispiel", "Normal Test", "Calibri Light Test", "Standard Server",
                "Office Support GmbH", "Table Grid Server");
    }

    @Test
    void standardnamenDerFormatteileSperrenDasSpeichernNicht_gemessenAnWordUndExcel() throws Exception {
        Function<String, List<Finding>> keiner = text -> List.of();
        List<String> messung = new ArrayList<>();
        List<byte[]> dateien = new ArrayList<>();
        dateien.add(new OoxmlBaukasten.Docx().absatz("Betriebshandbuch").tabelle(new String[][] {{"a", "b"}}).bytes());
        dateien.add(basis().bytes());
        String[] art = {"docx", "xlsx"};
        for (int i = 0; i < dateien.size(); i++) {
            Auszug a = i == 0 ? WordTestHilfe.auszug(dateien.get(i)) : ExcelTestHilfe.auszug(dateien.get(i));
            for (String wert : werteMitStandardnamen()) {
                int vorher = Restsuche.pruefen(a.resttexte(), Set.of(), keiner, Set.of(), Set.of(wert)).sperrend();
                int nachher = Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), keiner, Set.of(), Set.of(wert))
                        .sperrend();
                messung.add(art[i] + " | " + wert + " | vorher=" + vorher + " nachher=" + nachher);
            }
            messung.add(art[i] + " | resttexte=" + a.resttexte().size() + " nurGanz=" + a.resttexteNurGanz().size());
        }
        DateiTestHilfe.schreibeMessung("t6-standardnamen.txt", messung);
        for (String m : messung) {
            if (m.contains("vorher=")) {
                // Standardnamen aus den festen Stellen: nach der Aenderung kein Treffer mehr
                assertTrue(m.endsWith("nachher=0"), m);
            }
        }
    }

    @Test
    void dieStandardwerteStehenNurAnFestenStellenDerFormatteile() throws Exception {
        Auszug w = WordTestHilfe.auszug(new OoxmlBaukasten.Docx().absatz("x").bytes());
        Auszug x = ExcelTestHilfe.auszug(basis().bytes());

        assertTrue(w.resttexteNurGanz().containsAll(List.of("Normal", "Table Grid", "Calibri", "Office")),
                w.resttexteNurGanz().toString());
        assertTrue(x.resttexteNurGanz().containsAll(List.of("Calibri", "Office", "Calibri Light")),
                x.resttexteNurGanz().toString());
        for (Auszug a : List.of(w, x)) {
            assertTrue(a.resttexte().containsAll(a.resttexteNurGanz()), "jeder Standardwert ist auch Resttext");
        }
        // ein Wert an einer anderen Stelle gehoert nicht dazu, auch wenn er einem Standardwert gleicht
        byte[] bunt = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>",
                "</sheetData><headerFooter><oddHeader>Calibri</oddHeader></headerFooter>");
        assertFalse(ExcelTestHilfe.auszug(bunt).resttexteNurGanz().contains("Calibri"),
                "steht ein Wert auch an anderer Stelle, wird er auch als Teilwort gesucht");
    }

    @Test
    void auchDieSchriftEinesTextlaufsUndDasFormatEinesAbsatzesSindStandardwerteImText() throws Exception {
        // eine Zeichenfolge mit Schriftangabe je Lauf und ein Absatz mit Formatverweis: in jeder echten Datei
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleText("A1", m.gemeinsam("x"));
        m.zaehleVerweis();
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(m.bytes(), "xl/sharedStrings.xml", "<si><t>x</t></si>",
                "<si><r><rPr><rFont val=\"Calibri\"/></rPr><t>x</t></r></si>");
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml("<w:pPr><w:pStyle w:val=\"Standard\"/></w:pPr>"
                + OoxmlBaukasten.Docx.lauf("x", "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\"/>")).bytes();
        Function<String, List<Finding>> keiner = text -> List.of();

        Auszug a = ExcelTestHilfe.auszug(xlsx);
        Auszug w = WordTestHilfe.auszug(docx);

        assertTrue(a.resttexteNurGanz().contains("Calibri"));
        assertTrue(w.resttexteNurGanz().containsAll(List.of("Calibri", "Standard")), w.resttexteNurGanz().toString());
        assertEquals(0, Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), keiner, Set.of(),
                Set.of("Calibri Beispiel")).sperrend());
        assertEquals(0, Restsuche.pruefen(w.resttexte(), w.resttexteNurGanz(), keiner, Set.of(),
                Set.of("Calibri Beispiel", "Standard Server")).sperrend());
    }

    @Test
    void einNameAnEinerStandardstelleDerKeinEingebauterNameIstWirdAlsTeilwortGefunden_s3() throws Exception {
        Function<String, List<Finding>> keiner = text -> List.of();
        String name = "Anna Mustermann";
        byte[] docxStil = WordAbgelehntTest.ersetzeTeil(new OoxmlBaukasten.Docx().absatz("x").bytes(),
                "word/styles.xml", "w:val=\"Table Grid\"", "w:val=\"Brief Mustermann\"");
        byte[] docxId = WordAbgelehntTest.ersetzeTeil(new OoxmlBaukasten.Docx().absatz("x").bytes(),
                "word/styles.xml", "w:styleId=\"Header\"", "w:styleId=\"Mustermann\"");
        byte[] docxFormular = new OoxmlBaukasten.Docx().absatzXml("<w:r><w:fldChar w:fldCharType=\"begin\"><w:ffData>"
                + "<w:name w:val=\"Mustermann\"/></w:ffData></w:fldChar></w:r>" + OoxmlBaukasten.Docx.lauf("x", ""))
                .bytes();
        byte[] xlsxStil = WordAbgelehntTest.ersetzeTeil(standardMappe(), "xl/styles.xml", "name=\"Heading 1\"",
                "name=\"Vorlage Mustermann\"");
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleText("A1", m.gemeinsam("x"));
        m.zaehleVerweis();
        byte[] xlsxSchrift = WordAbgelehntTest.ersetzeTeil(m.bytes(), "xl/sharedStrings.xml", "<si><t>x</t></si>",
                "<si><r><rPr><rFont val=\"Mustermann\"/></rPr><t>x</t></r></si>");

        for (byte[] datei : List.of(docxStil, docxId, docxFormular)) {
            Auszug a = WordTestHilfe.auszug(datei);
            assertEquals(1, Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), keiner, Set.of(), Set.of(name))
                    .sperrend(), "docx");
        }
        for (byte[] datei : List.of(xlsxStil, xlsxSchrift)) {
            Auszug a = ExcelTestHilfe.auszug(datei);
            assertEquals(1, Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), keiner, Set.of(), Set.of(name))
                    .sperrend(), "xlsx");
        }
        // ein Formularfeldname steht nie an einer Standardstelle (das Elternelement ist ffData, nicht style)
        assertFalse(WordTestHilfe.auszug(docxFormular).resttexteNurGanz().contains("Mustermann"));
        // Erweitert durch datei-import-stufe1 T-7: "nurGanz" heisst jetzt wirklich "nur ganz suchen"; ein Wert an einer
        // Standardstelle, der kein eingebauter Name ist, steht dort nicht (Verhalten der Suche unveraendert: oben)
        assertFalse(WordTestHilfe.auszug(docxId).resttexteNurGanz().contains("Mustermann"),
                "die Stelle ist eine Standardstelle, der Wert aber kein eingebauter Name");
        assertTrue(WordTestHilfe.auszug(docxId).resttexte().contains("Mustermann"));
    }

    // ------------------------------------------------------------------ G-37: Umlaute und Bindestriche

    private static int sperrend(String rest, String wert) {
        return Restsuche.pruefen(List.of(rest), Set.of(), text -> List.of(), Set.of(), Set.of(wert)).sperrend();
    }

    @Test
    void umlautUndAeUeOeSchreibweiseSindGleich() {
        assertEquals(1, sperrend("Mueller", "Müller"));
        assertEquals(1, sperrend("Müller", "Mueller"));
        assertEquals(1, sperrend("Kunde Schroeder neu", "Anna Schröder"));
        assertEquals(1, sperrend("Groß", "Gross GmbH"));
        assertEquals(1, sperrend("GROSSE", "Große"));
        assertEquals(1, sperrend("Ärzte_Haus", "Aerzte Haus"));
        assertEquals(0, sperrend("Mueller", "Mueler"), "keine Unschaerfe");
    }

    @Test
    void bindestrichUndUnterstrichSindGleichBeiEinteiligenWerten() {
        assertEquals(1, sperrend("srv_app07", "srv-app07"));
        assertEquals(1, sperrend("srv-app07", "srv_app07"));
        assertEquals(1, sperrend("srv app07", "srv-app07"));
        assertEquals(0, sperrend("srvapp07", "srv-app07"), "ohne Trenner ist es ein anderes Wort");
    }

    @Test
    void einTeilEinesBindestrichVornamensWirdGefunden() {
        assertEquals(1, sperrend("Lena", "Anna-Lena Mustermann"));
        assertEquals(1, sperrend("Anna", "Anna-Lena Mustermann"));
        assertEquals(1, sperrend("Mustermann", "Anna-Lena Mustermann"));
        assertEquals(1, sperrend("Anna_Lena", "Anna-Lena"));
        assertEquals(0, sperrend("Anne", "Anna-Lena Mustermann"));
    }

    @Test
    void einBindestrichTeilMitKurzenEinzelteilenBleibtEinTeilwort_s4() {
        // Stand von T-5: nur an Leerraum und Unterstrich geteilt, "Jo-Ann" ist ein Teilwort; das bleibt (Vereinigung)
        assertEquals(1, sperrend("Jo-Ann", "Jo-Ann Li"));
        assertEquals(1, sperrend("Jo_Ann", "Jo-Ann Li"));
        assertEquals(1, sperrend("Li-Wu", "Mai Li-Wu"));
        assertEquals(0, sperrend("Ju-Ann", "Jo-Ann Li"));
    }

    @Test
    void bekannteGrenzeG37_einKurzerWertMitBindestrichAmRandWirdNichtMehrGesucht() {
        // Geaendert durch datei-import-stufe1 T-7 (G-37, Vorgabe: Fehlalarme vermeiden): Mindestlaenge und
        // Leer-Pruefung gelten fuer die Form, die gesucht wird. "-ab" und "eN-" ergeben "ab" und "en" (zwei Zeichen)
        // und sperrten sonst jedes gleichlautende Wort im Rest (Fehlalarm); der Stand von T-5 ist damit bewusst
        // verlassen. "---" ergibt keine Form und wirft nie (der frueher geworfene Ausnahmefehler war als Grenze
        // angenommen und ist hiermit behoben).
        assertEquals(0, sperrend("ab", "-ab"));
        assertEquals(0, sperrend("EN", "eN-"));
        assertEquals(0, sperrend("ab", "ab"), "zwei Zeichen bleiben unter der Mindestlaenge");
        assertEquals(0, sperrend("ab", "-a"));
        for (String wert : List.of("---", "- -", "- - -", "-a-", "a--")) {
            assertEquals(0, sperrend("a ab --- - -", wert), wert);
        }
        assertEquals(1, sperrend("abc", "-abc"), "drei Zeichen in der Form: wird gesucht");
    }

    @Test
    void bekannteGrenzeG37_einKennwortNurAusSonderzeichenWirdImRestNichtGesucht() {
        // Ohne Buchstabe und Ziffer gibt es keine Wortgrenze; jedes "...", "+++" oder "#*#*" im Rest traefe sonst
        // (Fehlalarm). Das Restrisiko: ein solcher angewaehlter Wert bleibt im Rest unerkannt, wenn der Scanner
        // ihn dort nicht kennt.
        String rest = "Hinweis ... Fortsetzung +++ Ende #*#* ok";
        for (String kennwort : List.of("#*#*#*", "+++", "...", "!?!?!?!?")) {
            assertEquals(0, sperrend(rest, kennwort), "Laenge " + kennwort.length());
        }
    }

    @Test
    void dieErgebnisseDerSammlungNennenNurZahlen_s5() {
        Resttexte.Ergebnis e = new Resttexte.Ergebnis(List.of(MARKE + "-a", MARKE + "-b"), Set.of(MARKE + "-a"));
        assertFalse(e.toString().contains(MARKE), e.toString());
        assertEquals("Ergebnis[resttexte=2, nurGanz=1]", e.toString());
    }

    @Test
    void einHostnameMitBindestrichWirdNichtInTeilwoerterZerlegt() {
        // "wiki" im Rest darf einen Server wie "wiki-test.example.org" nicht sperren (Fehlalarm)
        assertEquals(0, sperrend("Wiki", "wiki-test.example.org"));
        assertEquals(1, sperrend("wiki_test.example.org", "wiki-test.example.org"));
        assertEquals(0, sperrend("Kunde", "Kunde-12 Probe"), "Werte mit Ziffern: nur an Leerraum geteilt");
        assertEquals(1, sperrend("Probe", "Kunde-12 Probe"));
    }

    @Test
    void dieNormalformhaeltDieRandpruefungUndDieMindestlaengeEin() {
        assertEquals(0, sperrend("xmuellerx", "Müller"), "nur ganze Woerter");
        assertEquals(0, sperrend("ae ue", "äü"), "unter der Mindestlaenge des Wertes");
    }

    @Test
    void auchEinAngewaehlterWertMitLeerzeichenAmRandUndBindestrichAmRandWirdOhneRandGesucht() {
        assertEquals(1, sperrend("x Mustermann y", "-Mustermann- "));
    }
}
