package de.skillshield.io.office;

import de.skillshield.io.office.LeckStellen.Erwartung;
import de.skillshield.io.office.LeckStellen.Format;
import de.skillshield.io.office.LeckStellen.Stelle;
import java.util.ArrayList;
import java.util.List;

/**
 * Ergaenzende Stellenliste des Lecktests (datei-import-stufe1 T-7, AK-35; aus den Pruefungen von T-5 und T-6):
 * Stellen, die erst nach dem Einfrieren der Liste in {@link LeckStellen} (Siegel aus T-1) als Luecken oder Verdacht
 * auffielen. Die eingefrorene Liste bleibt unveraendert; diese Liste kommt dazu und hat eigene Kennungen
 * ({@code W-E..}, {@code X-E..}). Je Stelle steht eine Marke genau dort; erwartet ist "Datei abgelehnt" (M-13) oder
 * "an nicht ersetzbarer Stelle: M-14", nie Klartext in der Ausgabe. Die Marke ist wie dort eine erfundene Adresse einer
 * reservierten Domain; ihre Nummer beginnt bei 101, damit sie nie mit einer Marke der eingefrorenen Liste kollidiert.
 */
public final class LeckStellenErgaenzung {

    private static final String BLATT = "xl/worksheets/sheet1.xml";
    private static final String MAPPE = "xl/workbook.xml";
    private static final String X14 = "http://schemas.microsoft.com/office/spreadsheetml/2009/9/main";
    private static final String XM = "http://schemas.microsoft.com/office/excel/2006/main";
    private static final String MC = "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"";

    private LeckStellenErgaenzung() {
    }

    /** Die Marke der Stelle mit der laufenden Nummer {@code nr} (ab 101). */
    public static String marke(int nr) {
        return LeckStellen.marke(nr);
    }

    private static Stelle w(String id, String bereich, String teil, String ort, Erwartung e, String ablehnung,
            String teilart, java.util.function.Function<String, byte[]> bau) {
        return new Stelle(id, Format.DOCX, bereich, teil, ort, 1, e, ablehnung, teilart, bau);
    }

    private static Stelle x(String id, String bereich, String teil, String ort, Erwartung e, String ablehnung,
            String teilart, java.util.function.Function<String, byte[]> bau) {
        return new Stelle(id, Format.XLSX, bereich, teil, ort, 1, e, ablehnung, teilart, bau);
    }

    private static OoxmlBaukasten.Xlsx mappe() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        return m;
    }

    private static byte[] amBlatt(String xml) {
        return WordAbgelehntTest.ersetzeTeil(mappe().bytes(), BLATT, "</sheetData>", "</sheetData>" + xml);
    }

    private static byte[] anDerMappe(String xml) {
        return WordAbgelehntTest.ersetzeTeil(mappe().bytes(), MAPPE, "</sheets>", "</sheets>" + xml);
    }

    private static String schwellenwert(String typ, String marke) {
        return "<conditionalFormatting sqref=\"A1\"><cfRule type=\"dataBar\" priority=\"1\"><dataBar>"
                + "<cfvo type=\"" + typ + "\" val=\"" + marke + "\"/><cfvo type=\"max\"/><color rgb=\"FF638EC6\"/>"
                + "</dataBar></cfRule></conditionalFormatting>";
    }

    private static String pruefung(String formel) {
        return "<dataValidations count=\"1\"><dataValidation type=\"list\" sqref=\"B2\"><formula1>" + formel
                + "</formula1></dataValidation></dataValidations>";
    }

    private static String alternative(String teil, String inneres) {
        return "<mc:AlternateContent " + MC + "><mc:" + teil + " Requires=\"x14\">" + inneres + "</mc:" + teil
                + "></mc:AlternateContent>";
    }

    /** Die ergaenzenden Stellen in fester Reihenfolge (Excel, dann Word). */
    public static List<Stelle> alle() {
        List<Stelle> s = new ArrayList<>();
        // ---- Excel: Ziele nach aussen (webPublishObject), Laden und Rueckuebersetzung beginnen beide mit dem Laden
        s.add(x("X-E01", "webPublishObject in der Arbeitsmappe", MAPPE, "ATTR:destinationFile", Erwartung.ABGELEHNT,
                "M-13", "EXTERNE_VERWEISE", m -> anDerMappe("<webPublishObjects count=\"1\"><webPublishObject id=\"1\""
                        + " divId=\"x\" sourceObject=\"Tabelle1\" destinationFile=\"file:///C:/" + m
                        + ".htm\"/></webPublishObjects>")));
        s.add(x("X-E02", "webPublishObject in mc:Choice unter der Arbeitsmappe", MAPPE, "ATTR:destinationFile",
                Erwartung.ABGELEHNT, "M-13", "EXTERNE_VERWEISE", m -> anDerMappe(alternative("Choice",
                        "<webPublishObjects count=\"1\"><webPublishObject id=\"1\" destinationFile=\"file:///C:/" + m
                                + ".htm\"/></webPublishObjects>"))));
        s.add(x("X-E03", "webPublishObject in mc:Fallback unter dem Blatt", BLATT, "ATTR:destinationFile",
                Erwartung.ABGELEHNT, "M-13", "EXTERNE_VERWEISE", m -> amBlatt(alternative("Fallback",
                        "<webPublishObjects count=\"1\"><webPublishObject id=\"1\" destinationFile=\"file:///C:/" + m
                                + ".htm\"/></webPublishObjects>"))));
        // ---- Excel: Schwellenwerte der bedingten Formatierung, jeder Typ
        int nr = 3;
        for (String typ : List.of("num", "percent", "max", "min", "formula", "percentile")) {
            nr++;
            s.add(x(String.format("X-E%02d", nr), "cfvo/@val vom Typ " + typ, BLATT, "ATTR:val", Erwartung.ABGELEHNT,
                    "M-13", "FORMELN", m -> amBlatt(schwellenwert(typ, m))));
        }
        // ---- Excel: Formeln der Herstellererweiterungen (x14, xm:f)
        s.add(x("X-E10", "xm:f einer bedingten Formatierung (x14)", BLATT, "TEXT", Erwartung.ABGELEHNT, "M-13",
                "FORMELN", m -> amBlatt("<extLst><ext uri=\"{78C0D931-6437-407d-A8EE-F0AAD7539E65}\" xmlns:x14=\""
                        + X14 + "\"><x14:conditionalFormattings><x14:conditionalFormatting xmlns:xm=\"" + XM
                        + "\"><x14:cfRule type=\"expression\" priority=\"1\"><xm:f>" + m + "</xm:f></x14:cfRule>"
                        + "<xm:sqref>A1</xm:sqref></x14:conditionalFormatting></x14:conditionalFormattings></ext>"
                        + "</extLst>")));
        s.add(x("X-E11", "xm:f einer Datenpruefung (x14)", BLATT, "TEXT", Erwartung.ABGELEHNT, "M-13", "FORMELN",
                m -> amBlatt("<extLst><ext uri=\"{CCE6A557-97BC-4b89-ADB6-D9C93CAAB3DF}\" xmlns:x14=\"" + X14
                        + "\"><x14:dataValidations xmlns:xm=\"" + XM + "\" count=\"1\"><x14:dataValidation "
                        + "type=\"list\" allowBlank=\"1\"><x14:formula1><xm:f>" + m + "</xm:f></x14:formula1>"
                        + "<xm:sqref>B2</xm:sqref></x14:dataValidation></x14:dataValidations></ext></extLst>")));
        // ---- Excel: Operatoren und | in Bezuegen
        s.add(x("X-E12", "Plus im Bezug einer Datenpruefung", BLATT, "TEXT", Erwartung.ABGELEHNT, "M-13", "FORMELN",
                m -> amBlatt(pruefung("$A$1+" + m))));
        s.add(x("X-E13", "Senkrechter Strich im Bezug einer Datenpruefung", BLATT, "TEXT", Erwartung.ABGELEHNT,
                "M-13", "FORMELN", m -> amBlatt(pruefung("$A$1|" + m))));
        s.add(x("X-E14", "Leerzeichen-Schnitt im Bezug einer Datenpruefung", BLATT, "TEXT", Erwartung.ABGELEHNT,
                "M-13", "FORMELN", m -> amBlatt(pruefung("Tabelle1!$A$1:$A$3 " + m))));
        // ---- Excel: unbekannte Kinder direkt unter der Wurzel
        s.add(x("X-E15", "unbekanntes Kind in mc:Choice unter dem Blatt", BLATT, "ATTR:wert", Erwartung.ABGELEHNT,
                "M-13", "SONSTIGES", m -> amBlatt(alternative("Choice", "<unbekannt wert=\"" + m + "\"/>"))));
        s.add(x("X-E16", "unbekanntes Kind in mc:Fallback unter der Arbeitsmappe", MAPPE, "ATTR:wert",
                Erwartung.ABGELEHNT, "M-13", "SONSTIGES",
                m -> anDerMappe(alternative("Fallback", "<unbekannt wert=\"" + m + "\"/>"))));
        s.add(x("X-E17", "Kind im leeren Namensraum unter dem Blatt", BLATT, "TEXT", Erwartung.ABGELEHNT, "M-13",
                "SONSTIGES", m -> amBlatt("<kind xmlns=\"\">" + m + "</kind>")));
        s.add(x("X-E18", "Kind im leeren Namensraum unter der Arbeitsmappe", MAPPE, "TEXT", Erwartung.ABGELEHNT,
                "M-13", "SONSTIGES", m -> anDerMappe("<kind xmlns=\"\">" + m + "</kind>")));
        // ---- Excel: Namen von Formaten und Schriften sowie Benutzerangaben
        s.add(x("X-E19", "Name eines Zellformats", "xl/styles.xml", "ATTR:name", Erwartung.RESTFUND, "M-14", "",
                m -> WordAbgelehntTest.ersetzeTeil(ExcelRestsucheTest.standardMappe(), "xl/styles.xml",
                        "name=\"Heading 1\"", "name=\"" + m + "\"")));
        s.add(x("X-E20", "Schriftname in einer gemeinsamen Zeichenfolge (rFont)", "xl/sharedStrings.xml",
                "ATTR:val", Erwartung.RESTFUND, "M-14", "", m -> {
                    OoxmlBaukasten.Xlsx mp = mappe();
                    mp.blatt("Zwei").zelleText("A1", mp.gemeinsam("x"));
                    mp.zaehleVerweis();
                    return WordAbgelehntTest.ersetzeTeil(mp.bytes(), "xl/sharedStrings.xml", "<si><t>x</t></si>",
                            "<si><r><rPr><rFont val=\"" + m + "\"/></rPr><t>x</t></r></si>");
                }));
        s.add(x("X-E21", "securityDescriptor eines geschuetzten Bereichs", BLATT, "ATTR:securityDescriptor",
                Erwartung.ABGELEHNT, "M-13", "SONSTIGES", m -> amBlatt("<protectedRanges><protectedRange sqref=\"A1\""
                        + " name=\"Bereich1\" securityDescriptor=\"" + m + "\"/></protectedRanges>")));
        s.add(x("X-E22", "userName der Dateifreigabe", MAPPE, "ATTR:userName", Erwartung.ABGELEHNT, "M-13",
                "SONSTIGES", m -> WordAbgelehntTest.ersetzeTeil(mappe().bytes(), MAPPE, "<sheets>",
                        "<fileSharing readOnlyRecommended=\"1\" userName=\"" + m + "\"/><sheets>")));
        s.add(x("X-E23", "securityDescriptor als Kindelement eines geschuetzten Bereichs", BLATT, "TEXT",
                Erwartung.ABGELEHNT, "M-13", "SONSTIGES", m -> amBlatt("<protectedRanges><protectedRange sqref=\"A1\""
                        + " name=\"Bereich1\"><securityDescriptor>" + m + "</securityDescriptor></protectedRange>"
                        + "</protectedRanges>")));
        s.add(x("X-E24", "Name einer persoenlichen Ansicht (customWorkbookView)", MAPPE, "ATTR:name",
                Erwartung.ABGELEHNT, "M-13", "SONSTIGES", m -> anDerMappe("<customWorkbookViews>"
                        + "<customWorkbookView name=\"" + m + "\" guid=\"{00000000-0000-0000-0000-000000000001}\" "
                        + "personalView=\"1\" windowWidth=\"100\" windowHeight=\"100\" activeSheetId=\"1\"/>"
                        + "</customWorkbookViews>")));
        // ---- Word: Serienbrief-Datenverbindung sowie Namen von Formularfeldern, Formaten und Schriften
        s.add(w("W-E04", "Datenverbindung des Serienbriefs (w:mailMerge)", "word/settings.xml", "ATTR:val",
                Erwartung.ABGELEHNT, "M-13", "EXTERNE_VERWEISE", m -> WordAbgelehntTest.ersetzeTeil(
                        new OoxmlBaukasten.Docx().absatz("Betriebshandbuch").bytes(), "word/settings.xml",
                        "<w:defaultTabStop", "<w:mailMerge><w:mainDocumentType w:val=\"formLetters\"/>"
                                + "<w:query w:val=\"" + m + "\"/></w:mailMerge><w:defaultTabStop")));
        s.add(w("W-E01", "Name eines Formularfeldes (w:ffData/w:name)", "word/document.xml", "ATTR:val",
                Erwartung.RESTFUND, "M-14", "", m -> new OoxmlBaukasten.Docx().absatz("Betriebshandbuch")
                        .absatzXml("<w:r><w:fldChar w:fldCharType=\"begin\"><w:ffData><w:name w:val=\"" + m
                                + "\"/></w:ffData></w:fldChar></w:r>" + OoxmlBaukasten.Docx.lauf("x", "")).bytes()));
        s.add(w("W-E02", "Name eines Absatzformats", "word/styles.xml", "ATTR:val", Erwartung.RESTFUND, "M-14", "",
                m -> WordAbgelehntTest.ersetzeTeil(new OoxmlBaukasten.Docx().absatz("Betriebshandbuch").bytes(),
                        "word/styles.xml", "w:val=\"Table Grid\"", "w:val=\"" + m + "\"")));
        s.add(w("W-E03", "Schriftname eines Textlaufs (w:rFonts)", "word/document.xml", "ATTR:ascii",
                Erwartung.RESTFUND, "M-14", "", m -> new OoxmlBaukasten.Docx().absatzXml(OoxmlBaukasten.Docx.lauf("x",
                        "<w:rFonts w:ascii=\"" + m + "\" w:hAnsi=\"" + m + "\"/>")).bytes()));
        return s;
    }
}
