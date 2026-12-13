package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Teilart;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Benutzerangaben in Excel-Dateien, die weder Einheit noch vom Scanner erkannt sind (datei-import-stufe1 T-7, G-48):
 * {@code protectedRange/@securityDescriptor} (Windows-Sicherheitskennung) und {@code fileSharing/@userName}. Gemessen
 * wird zuerst, ob der Scanner sie findet; die Entscheidung folgt dem Schutz: Eine nicht leere Angabe lehnt die Datei ab
 * (M-13 "sonstiges"); eine leere oder fehlende Angabe laedt wie bisher. Alle Daten sind erfunden.
 */
class ExcelBenutzerangabenTest {

    private static final String BLATT = "xl/worksheets/sheet1.xml";
    private static final String MAPPE = "xl/workbook.xml";

    /** Eine erfundene Sicherheitskennung in der Schreibweise der Windows-Sicherheitsbeschreibung (kurze Zahlen). */
    private static final String SID = "O:BAG:DUD:(A;;GA;;;S-1-5-32-544)";
    private static final String NAME = "Anna Mustermann";

    private static OoxmlBaukasten.Xlsx basis() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        return m;
    }

    private static byte[] bereich(String attribute) {
        return WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>", "</sheetData><protectedRanges>"
                + "<protectedRange sqref=\"A1\" name=\"Bereich1\"" + attribute + "/></protectedRanges>");
    }

    private static byte[] freigabe(String attribute) {
        return WordAbgelehntTest.ersetzeTeil(basis().bytes(), MAPPE, "<sheets>", "<fileSharing"
                + attribute + "/><sheets>");
    }

    @Test
    void derScannerFindetDieBenutzerangabenNicht_gemessen() {
        var scanner = DateiTestHilfe.standard();
        List<String> messung = new ArrayList<>();
        for (String wert : List.of(SID, NAME, "S-1-5-32-544")) {
            int allein = scanner.apply(wert).size();
            int imSatz = scanner.apply("Benutzer " + wert + " ist gesperrt").size();
            messung.add("wertLaenge=" + wert.length() + " standardFunde=" + allein + " imSatz=" + imSatz);
            // Ohne Fund des Scanners bleibt nur das Ablehnen (G-48)
            assertEquals(0, allein, "Wert der Laenge " + wert.length());
            assertEquals(0, imSatz, "Wert der Laenge " + wert.length() + " im Satz");
        }
        DateiTestHilfe.schreibeMessung("t7-benutzerangaben-scanner.txt", messung);
    }

    @Test
    void bekannteGrenzeG48_eineNichtLeereSicherheitskennungEinesGeschuetztenBereichsLehntDieDateiAb() {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(bereich(
                " securityDescriptor=\"" + SID + "\"")));

        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
        OfficeTestHilfe.ohneSpur(e, SID, "Bereich1");
    }

    @Test
    void bekannteGrenzeG48_einNichtLeererBenutzernameDerDateifreigabeLehntDieDateiAb() {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(freigabe(
                " readOnlyRecommended=\"1\" userName=\"" + NAME + "\"")));

        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
        OfficeTestHilfe.ohneSpur(e, NAME);
    }

    @Test
    void bekannteGrenzeG48_eineSicherheitskennungAlsKindelementUndEinePersoenlicheAnsichtLehnenDieDateiAb() {
        byte[] kind = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>", "</sheetData>"
                + "<protectedRanges><protectedRange sqref=\"A1\" name=\"B1\"><securityDescriptor>" + SID
                + "</securityDescriptor></protectedRange></protectedRanges>");
        byte[] ansicht = WordAbgelehntTest.ersetzeTeil(basis().bytes(), MAPPE, "</sheets>", "</sheets>"
                + "<customWorkbookViews><customWorkbookView name=\"" + NAME + " - Persönliche Ansicht\" "
                + "guid=\"{00000000-0000-0000-0000-000000000001}\" personalView=\"1\" windowWidth=\"1\" "
                + "windowHeight=\"1\" activeSheetId=\"1\"/></customWorkbookViews>");
        for (byte[] xlsx : List.of(kind, ansicht)) {
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(xlsx));
            assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
            assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
            OfficeTestHilfe.ohneSpur(e, SID, NAME);
        }
    }

    @Test
    void bekannteGrenzeG48_personalViewMitLeerraumUmDenWertGiltAlsWahr() {
        for (String wert : List.of(" 1 ", " true ", "\t1\n")) {
            byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), MAPPE, "</sheets>", "</sheets>"
                    + "<customWorkbookViews><customWorkbookView name=\"" + NAME + " - Ansicht\" "
                    + "guid=\"{00000000-0000-0000-0000-000000000001}\" personalView=\"" + wert + "\" "
                    + "windowWidth=\"1\" windowHeight=\"1\" activeSheetId=\"1\"/></customWorkbookViews>");
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(xlsx));
            assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), "Wert der Laenge " + wert.length());
            assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
            OfficeTestHilfe.ohneSpur(e, NAME);
        }
    }

    @Test
    void eineBenannteAllgemeineAnsichtOhnePersonalViewUndLeereKindelementeLadenWieBisher() throws Exception {
        byte[] allgemein = WordAbgelehntTest.ersetzeTeil(basis().bytes(), MAPPE, "</sheets>", "</sheets>"
                + "<customWorkbookViews><customWorkbookView name=\"Ansicht1\" "
                + "guid=\"{00000000-0000-0000-0000-000000000001}\" windowWidth=\"1\" windowHeight=\"1\" "
                + "activeSheetId=\"1\"/></customWorkbookViews>");
        byte[] leer = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>", "</sheetData>"
                + "<protectedRanges><protectedRange sqref=\"A1\" name=\"B1\"><securityDescriptor> </securityDescriptor>"
                + "</protectedRange></protectedRanges>");
        assertEquals("Betriebsliste", ExcelTestHilfe.text(allgemein));
        assertEquals("Betriebsliste", ExcelTestHilfe.text(leer));
    }

    @Test
    void leereOderFehlendeAngabenLadenWieBisher() throws Exception {
        assertEquals("Betriebsliste", ExcelTestHilfe.text(bereich("")));
        assertEquals("Betriebsliste", ExcelTestHilfe.text(bereich(" securityDescriptor=\"\"")));
        assertEquals("Betriebsliste", ExcelTestHilfe.text(freigabe(" readOnlyRecommended=\"1\"")));
        assertEquals("Betriebsliste", ExcelTestHilfe.text(freigabe(" userName=\"  \"")));
    }
}
