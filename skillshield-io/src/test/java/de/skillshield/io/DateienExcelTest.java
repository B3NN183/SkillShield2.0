package de.skillshield.io;

import static de.skillshield.io.TextDateiHilfe.lade;
import static de.skillshield.io.TextDateiHilfe.schreibe;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.TextDateiHilfe.Zustand;
import de.skillshield.io.office.ExcelTestHilfe;
import de.skillshield.io.office.OoxmlBaukasten;
import de.skillshield.io.office.WordTestHilfe;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Fassade fuer {@code .xlsx} (datei-import-stufe1 T-6; AK-1, AK-7, AK-30, AK-34, AK-44, AK-45, AK-48, AK-49,
 * AK-57, AK-61, AK-63, V-6): Laden ueber echte Dateien in {@code @TempDir}, Bericht, Pseudonymisieren,
 * Rueckuebersetzen, Restsuche, Formeln, nicht darstellbare Werte. Alle Daten sind erfunden; keine Meldung nennt einen
 * Wert.
 */
class DateienExcelTest {

    private static final String MARKE = "tabellenmarke-8c3b@example.org";

    @TempDir
    Path wurzel;

    private GeladeneDatei laden(byte[] xlsx) throws Exception {
        return lade(schreibe(wurzel, "q" + xlsx.length + ".xlsx", xlsx));
    }

    private static Function<String, List<Finding>> scan() {
        return DateiTestHilfe.standard();
    }

    private record Lauf(String bereich3, PlaceholderMapping zuordnung, List<Finding> funde,
            Function<String, List<Finding>> scanner) {
        @Override
        public String toString() {
            return "Lauf[funde=" + funde.size() + "]";
        }
    }

    private static Lauf lauf(GeladeneDatei d) {
        Function<String, List<Finding>> scanner = d.einheitenweise(scan());
        List<Finding> funde = scanner.apply(d.text());
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
        return new Lauf(r.text(), r.mapping(), funde, scanner);
    }

    private static Ausgabe speichern(GeladeneDatei d, Lauf l) throws DateiAbgelehnt {
        return Dateien.pseudonymisiert(d, l.bereich3(), l.funde(), l.zuordnung(), l.scanner(), Set.of());
    }

    // ------------------------------------------------------------------ Laden, Bericht, Ablehnen

    @Test
    void eineXlsxWirdGeladen_mitEinheitenTextUndBericht() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx().kern("creator", MARKE).app("Company", MARKE)
                .eigene("P", MARKE);
        OoxmlBaukasten.Blatt b = m.blatt("Offen");
        b.zelleText("A1", m.gemeinsam("Gemeldet von " + MARKE));
        m.zaehleVerweis();
        b.zelleZahl("B1", "42");
        b.zelleInline("A2", "versteckt").zeileAusgeblendet(2);
        m.blatt("Intern").zustand("hidden").zelleInline("A1", "Blatt versteckt");
        Path datei = schreibe(wurzel, "liste.xlsx", m.bytes());
        Zustand vorher = TextDateiHilfe.zustand(datei);

        GeladeneDatei d = lade(datei);

        assertEquals(Dateiformat.XLSX, d.format());
        assertEquals("Gemeldet von " + MARKE + "\nversteckt\nBlatt versteckt", d.text());
        assertEquals(3, d.einheitenzahl());
        Dateibericht bericht = d.bericht();
        assertEquals(Dateiformat.XLSX, bericht.format());
        assertEquals(3, bericht.einheiten());
        assertEquals(3, bericht.eigenschaften(), "core, app und custom werden beim Speichern geleert");
        assertEquals(1, bericht.ausgeblendeteBlaetter());
        assertEquals(1, bericht.ausgeblendeteZeilen());
        assertEquals(0, bericht.ausgeblendeteSpalten());
        assertTrue(bericht.zeichensatz().isEmpty());
        assertFalse(d.toString().contains(MARKE));
        assertEquals("GeladeneDatei[format=XLSX, einheiten=3, zeichen=" + d.text().length() + "]", d.toString());
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(datei)), "die Quelle bleibt unveraendert (AK-48)");
    }

    @Test
    void dieEndungXlsxWirdInJederSchreibweiseAngenommen() throws Exception {
        byte[] xlsx = einfach();
        for (String name : List.of("a.xlsx", "b.XLSX", "c.XlSx")) {
            GeladeneDatei d = lade(schreibe(wurzel, name, xlsx));
            assertEquals(Dateiformat.XLSX, d.format(), name);
        }
    }

    private static byte[] einfach() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "x");
        return m.bytes();
    }

    @Test
    void eineXlsxMitFormelnWirdNichtGeladen_mitDerZahlUndOhneInhalt() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", MARKE).zelleFormel("B1", "A1&\"x\"", "x")
                .zelleFormel("B2", "1+1", "2");
        Path datei = schreibe(wurzel, "formel.xlsx", m.bytes());
        Zustand vorher = TextDateiHilfe.zustand(datei);

        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> lade(datei));

        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.FORMELN, e.teilart().orElseThrow());
        assertEquals(2, e.zahl());
        assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(datei)));
    }

    @Test
    void jedeAblehnungLaedtNichtsUndNenntKeinenInhalt() throws Exception {
        byte[] altesFormat = new byte[512];
        System.arraycopy(new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A,
            (byte) 0xE1}, 0, altesFormat, 0, 8);
        OoxmlBaukasten.Xlsx mitBild = new OoxmlBaukasten.Xlsx();
        mitBild.blatt("Tabelle1").zelleInline("A1", MARKE);
        mitBild.zusatz("xl/media/image1.png", new byte[] {1}, "image/png").verweis("xl/worksheets/sheet1.xml",
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image", "../media/image1.png",
                false);
        Object[][] faelle = {{new byte[0], Ablehnung.KEIN_TEXT}, {"kein ZIP".getBytes(StandardCharsets.UTF_8),
            Ablehnung.UNGUELTIG}, {altesFormat, Ablehnung.GESCHUETZT}, {mitBild.bytes(), Ablehnung.NICHT_GEPRUEFT},
            {new byte[] {1}, Ablehnung.UNGUELTIG}};
        int nr = 0;
        for (Object[] fall : faelle) {
            Path datei = schreibe(wurzel, "a" + nr++ + MARKE.substring(0, 4) + ".xlsx", (byte[]) fall[0]);
            Zustand vorher = TextDateiHilfe.zustand(datei);
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> lade(datei));
            assertEquals(fall[1], e.grund(), "Fall " + nr);
            assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
            assertFalse(TextDateiHilfe.sichtbar(e).contains(wurzel.toString()));
            assertTrue(vorher.gleich(TextDateiHilfe.zustand(datei)));
        }
    }

    @Test
    void einFormatAusserTextDocxUndXlsxWirdNichtAlsOfficeGeoeffnet_s6() {
        byte[] xlsx = einfach();
        for (Dateiformat f : List.of(Dateiformat.TXT, Dateiformat.MD, Dateiformat.LOG, Dateiformat.CSV)) {
            assertEquals(Ablehnung.FORMAT, assertThrows(DateiAbgelehnt.class,
                    () -> Dateien.officeAusBytes(f, xlsx)).grund(), f.name());
        }
    }

    @Test
    void eineXlsxOhneTextAberMitZahlenIstM3() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleZahl("A1", "1").zelleZahl("B1", "2");
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> laden(m.bytes()));
        assertEquals(Ablehnung.KEIN_TEXT, e.grund());
    }

    @Test
    void dieOfficeGrenzeInByteGiltAuchFuerXlsx() throws Exception {
        Path anGrenze = wurzel.resolve("grenze.xlsx");
        Files.write(anGrenze, new byte[Dateien.MAX_OFFICEDATEI]);
        assertEquals(Ablehnung.UNGUELTIG, assertThrows(DateiAbgelehnt.class, () -> lade(anGrenze)).grund());
        Path darueber = wurzel.resolve("darueber.xlsx");
        Files.write(darueber, new byte[Dateien.MAX_OFFICEDATEI + 1]);
        assertEquals(Ablehnung.ZU_GROSS, assertThrows(DateiAbgelehnt.class, () -> lade(darueber)).grund());
    }

    @Test
    void einProgrammfehlerBeimLadenEinerXlsxWirdZuEinemFestenWertOhneText() {
        for (Throwable t : List.<Throwable>of(new IllegalStateException(MARKE), new NullPointerException(MARKE),
                new OutOfMemoryError(MARKE))) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.abgesichert(new byte[] {1, 2, 3},
                    b -> {
                        if (t instanceof Error fehler) {
                            throw fehler;
                        }
                        throw (RuntimeException) t;
                    }));
            assertEquals(t instanceof OutOfMemoryError ? Ablehnung.ARCHIVGRENZEN : Ablehnung.UNGUELTIG, e.grund());
            assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));
        }
    }

    // ------------------------------------------------------------------ Ausgabe und Rueckuebersetzung

    @Test
    void dieAusgabeNenntDieWerteNirgendsUndSpiegeltBereich3_unabhaengigGelesen() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx().kern("creator", MARKE);
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleText("A1", m.gemeinsam("Melder " + MARKE));
        m.zaehleVerweis();
        b.zelleInline("A2", "noch einmal " + MARKE).zelleErgebnis("A3", "Ergebnis " + MARKE);
        b.hyperlink("A1", "mailto:" + MARKE);
        GeladeneDatei d = laden(m.bytes());
        Lauf l = lauf(d);

        Ausgabe a = speichern(d, l);

        assertTrue(l.funde().size() >= 4, "vier Stellen mit dem Wert: " + l.funde().size());
        assertEquals(l.funde().size(), a.ersetzt());
        assertEquals(0, a.stehenGeblieben());
        assertEquals(l.bereich3(), ExcelTestHilfe.text(a.bytes()));
        assertEquals(l.bereich3(), ExcelTestHilfe.textUnabhaengig(a.bytes()));
        for (byte[] teil : WordTestHilfe.teileMitJdk(a.bytes()).values()) {
            assertFalse(contains(teil, "tabellenmarke"));
        }
        assertFalse(a.toString().contains(MARKE));
    }

    private static boolean contains(byte[] daten, String text) {
        return new String(daten, StandardCharsets.ISO_8859_1).contains(text)
                || new String(daten, StandardCharsets.UTF_8).contains(text);
    }

    @Test
    void zurueckuebersetztWirdDerOriginalwertAuchInHyperlinkUndAusgeblendetemBlatt() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        OoxmlBaukasten.Blatt b = m.blatt("Tabelle1");
        b.zelleInline("A1", "Melder " + MARKE).hyperlink("A1", "mailto:" + MARKE);
        m.blatt("Intern").zustand("veryHidden").zelleInline("A1", "heimlich " + MARKE);
        GeladeneDatei d = laden(m.bytes());
        Lauf l = lauf(d);
        Ausgabe a = speichern(d, l);
        GeladeneDatei pseudo = laden(a.bytes());

        Rueckgabe r = Dateien.zurueckuebersetzt(pseudo, l.zuordnung());

        assertEquals(d.text(), r.text());
        assertEquals(0, r.offen().size());
        assertEquals(3, r.platzhalterGesamt());
        assertEquals(d.text(), ExcelTestHilfe.textUnabhaengig(r.bytes()));
        assertTrue(contains(WordTestHilfe.teileMitJdk(r.bytes()).get("xl/worksheets/sheet2.xml"), MARKE));
    }

    @Test
    void einOriginalwertMitZeilenumbruchOderUnzulaessigemZeichenIstM18() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "A [[TEXT_1]] B");
        GeladeneDatei d = laden(m.bytes());
        for (String wert : List.of("a\nb", "a\rb", "a\tb", "a\u000Bb", "a\u0001b")) {
            PlaceholderMapping z = PlaceholderMapping.of(java.util.Map.of("[[TEXT_1]]", wert));

            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.zurueckuebersetzt(d, z));

            assertEquals(Ablehnung.NICHT_DARSTELLBAR, e.grund(), wert.replace("\n", "N"));
        }
    }

    // ------------------------------------------------------------------ Restsuche an der Fassade

    @Test
    void einFundInEinemBlattnamenSperrtDasSpeichern_dieAbwahlGibtFrei() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt(MARKE).zelleInline("A1", "Melder " + MARKE);
        GeladeneDatei d = laden(m.bytes());
        Lauf l = lauf(d);

        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> speichern(d, l));
        assertEquals(Ablehnung.RESTFUND, e.grund());
        assertEquals(1, e.zahl());
        assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE));

        // der Anwender waehlt den Wert in der Fundtabelle ab: kein Fund ist angewaehlt, der Wert ist abgewaehlt
        Ausgabe frei = Dateien.pseudonymisiert(d, d.text(), List.of(), l.zuordnung(), l.scanner(), Set.of(MARKE));
        assertEquals(1, frei.stehenGeblieben());
        // ist derselbe Wert in einer Zelle noch angewaehlt, bleibt das Speichern gesperrt (S-5)
        assertEquals(Ablehnung.RESTFUND, assertThrows(DateiAbgelehnt.class, () -> Dateien.pseudonymisiert(d,
                l.bereich3(), l.funde(), l.zuordnung(), l.scanner(), Set.of(MARKE))).grund());
    }

    @Test
    void standardnamenDerFormatteileSperrenNichtBeiMehrwortFunden() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Beschaffung bei Office Support bestellt");
        GeladeneDatei d = laden(m.bytes());
        int start = d.text().indexOf("Office Support");
        List<Finding> funde = List.of(Finding.manual(FindingType.TEXT, "Office Support", start, start + 14));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);

        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), d.einheitenweise(scan()), Set.of());

        assertEquals(1, a.ersetzt());
        assertEquals(r.text(), ExcelTestHilfe.text(a.bytes()));
    }
}
