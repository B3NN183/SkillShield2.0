package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Teilart;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Gesamt-Lecktest (datei-import-stufe1 T-7; AK-35, das zentrale Sicherheitskriterium): alle Stellen der eingefrorenen
 * Liste ({@link LeckStellen}, Word und Excel) und der ergaenzenden Liste ({@link LeckStellenErgaenzung}) laufen ueber
 * die Fassade {@link Dateien} und echte Dateien in {@code @TempDir}. Das Ergebnis jeder Stelle ist genau eines von:
 * "Datei abgelehnt" (M-13 mit Teilart), "an nicht ersetzbarer Stelle: M-14" (nach Abwahl gespeichert, mit Zahl) oder
 * "die Marke steht nirgends in der Ausgabe" (roh und in jedem entpackten Teil, UTF-8 und UTF-16). Eine Ablehnung traegt
 * weder Marke noch Ursache. Ein Treffer im Pruefstand aendert das Produkt, nie die Listen. Alle Daten sind erfunden.
 *
 * <p>Die Rueckuebersetzung einer Datei beginnt mit demselben Laden ({@link Dateien#laden}); eine abgelehnte Stelle ist
 * damit auch als Rueckgabe der KI abgelehnt (belegt fuer {@code webPublishObject} zusaetzlich in
 * {@code ExcelKinderTest}).
 */
class LecktestGesamtTest {

    @TempDir
    Path wurzel;

    private record Lauf(LeckStellen.Stelle stelle, String marke) {
    }

    private static List<Lauf> alleLaeufe() {
        List<Lauf> laeufe = new ArrayList<>();
        for (LeckStellen.Stelle s : LeckStellen.alle()) {
            laeufe.add(new Lauf(s, LeckStellen.marke(Integer.parseInt(s.id().substring(2)))));
        }
        int nr = 100;
        for (LeckStellen.Stelle s : LeckStellenErgaenzung.alle()) {
            nr++;
            laeufe.add(new Lauf(s, LeckStellenErgaenzung.marke(nr)));
        }
        return laeufe;
    }

    private GeladeneDatei laden(String id, boolean docx, byte[] bytes) throws Exception {
        Path datei = wurzel.resolve(id + (docx ? ".docx" : ".xlsx"));
        Files.write(datei, bytes);
        return Dateien.laden(Dateiquelle.aus(datei.toString()));
    }

    private static void keineMarkeIrgendwo(byte[] bytes, String marke, String id) {
        assertFalse(OfficeTestHilfe.enthaelt(bytes, marke), id + " roh");
        String anfang = marke.substring(0, marke.indexOf('@'));
        assertFalse(OfficeTestHilfe.enthaelt(bytes, anfang), id + " roh, Anfang");
        for (Map.Entry<String, byte[]> teil : WordTestHilfe.teileMitJdk(bytes).entrySet()) {
            assertFalse(OfficeTestHilfe.enthaelt(teil.getValue(), marke), id + " entpackt " + teil.getKey());
            // S-6: auch der Anfang der Marke in jedem entpackten Teil (UTF-8, UTF-16 LE und BE)
            assertFalse(OfficeTestHilfe.enthaelt(teil.getValue(), anfang), id + " entpackt, Anfang "
                    + teil.getKey());
        }
    }

    private static boolean steht(byte[] bytes, String gesucht) {
        for (byte[] teil : WordTestHilfe.teileMitJdk(bytes).values()) {
            if (OfficeTestHilfe.enthaelt(teil, gesucht)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void dieListenHabenMindestensVierzigStellenUndKeineKennungDoppelt() {
        List<Lauf> laeufe = alleLaeufe();
        assertEquals(53, LeckStellen.alle().size(), "die eingefrorene Liste");
        assertTrue(laeufe.size() >= 40, "AK-35: mindestens 40 Stellen");
        Set<String> ids = new HashSet<>();
        Set<String> marken = new HashSet<>();
        for (Lauf l : laeufe) {
            assertTrue(ids.add(l.stelle().id()), l.stelle().id());
            // Word und Excel der eingefrorenen Liste zaehlen je eigene Marken; die Ergaenzung hat nur eigene
            assertTrue(marken.add(l.stelle().format() + l.marke()), l.marke());
        }
    }

    @Test
    void jedeStelleIstAbgelehntErsetztEntferntOderMitM14GesperrtUndDieMarkeStehtNirgends() throws Exception {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        int abgelehnt = 0;
        int ersetzt = 0;
        int entfernt = 0;
        int restfund = 0;
        int docx = 0;
        int xlsx = 0;
        List<String> messung = new ArrayList<>();
        for (Lauf l : alleLaeufe()) {
            LeckStellen.Stelle s = l.stelle();
            String marke = l.marke();
            boolean istDocx = s.format() == LeckStellen.Format.DOCX;
            byte[] bytes = s.bau().apply(marke);
            // Vorbedingung: die Marke steht an der genannten Stelle der Eingabe (bei geteilten Marken ihr Anfang)
            byte[] teil = WordTestHilfe.teileMitJdk(bytes).get(s.teil());
            assertNotNull(teil, s.id() + ": der Teil ist da");
            String gesucht = s.ort().startsWith("GETEILT") ? marke.substring(0, 9) : marke;
            assertTrue(OfficeTestHilfe.enthaelt(teil, gesucht) || steht(bytes, gesucht),
                    s.id() + ": die Marke steht in der Eingabe");
            docx += istDocx ? 1 : 0;
            xlsx += istDocx ? 0 : 1;
            if (s.erwartung() == LeckStellen.Erwartung.ABGELEHNT) {
                DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> laden(s.id(), istDocx, bytes), s.id());
                assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), s.id());
                assertEquals(Teilart.valueOf(s.teilart()), e.teilart().orElseThrow(), s.id());
                OfficeTestHilfe.ohneSpur(e, marke);
                abgelehnt++;
                messung.add(s.id() + " | abgelehnt " + s.teilart());
                continue;
            }
            GeladeneDatei d = laden(s.id(), istDocx, bytes);
            Function<String, List<Finding>> je = d.einheitenweise(scanner);
            List<Finding> funde = je.apply(d.text());
            PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
            if (s.erwartung() == LeckStellen.Erwartung.RESTFUND) {
                DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                        () -> Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of()), s.id());
                assertEquals(Ablehnung.RESTFUND, e.grund(), s.id());
                assertTrue(e.zahl() >= 1, s.id());
                OfficeTestHilfe.ohneSpur(e, marke);
                // der Anwender waehlt den Wert ab (so, wie ihn der Scanner im Rest findet): dann wird gespeichert
                Set<String> werte = new HashSet<>();
                for (String rest : d.resttexte()) {
                    scanner.apply(rest).forEach(f -> werte.add(f.originalValue()));
                }
                assertTrue(werte.stream().anyMatch(w -> w.contains(marke)), s.id());
                Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, werte);
                assertTrue(a.stehenGeblieben() >= 1, s.id());
                restfund++;
                messung.add(s.id() + " | M-14");
            } else {
                Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of());
                keineMarkeIrgendwo(a.bytes(), marke, s.id());
                GesamtHilfe.gleichOhneWerte(r.text(), istDocx ? WordTestHilfe.text(a.bytes())
                        : ExcelTestHilfe.text(a.bytes()), s.id());
                if (s.erwartung() == LeckStellen.Erwartung.ERSETZT) {
                    assertTrue(funde.stream().anyMatch(f -> f.originalValue().contains(marke)),
                            s.id() + ": die Marke ist ein Fund");
                    ersetzt++;
                    messung.add(s.id() + " | ersetzt");
                } else {
                    assertFalse(d.text().contains(marke), s.id() + ": Eigenschaften sind keine Einheit");
                    entfernt++;
                    messung.add(s.id() + " | entfernt");
                }
            }
        }
        int gesamt = abgelehnt + ersetzt + entfernt + restfund;
        assertEquals(alleLaeufe().size(), gesamt);
        messung.add(0, "stellen=" + gesamt + " docx=" + docx + " xlsx=" + xlsx + " abgelehnt=" + abgelehnt
                + " ersetzt=" + ersetzt + " entfernt=" + entfernt + " m14=" + restfund);
        DateiTestHilfe.schreibeMessung("t7-lecktest-gesamt.txt", messung);
    }

    @Test
    void jedeStelleDerErgaenzendenListeLaedtOhneNeuenKlartextUndOhneHinweisAufDieMarke() throws Exception {
        // die Rueckuebersetzung beginnt mit dem Laden: eine abgelehnte Stelle ist auch als Rueckgabe der KI abgelehnt,
        // und eine Ablehnung nennt weder Marke noch Pfad noch Dateinamen
        int nr = 100;
        for (LeckStellen.Stelle s : LeckStellenErgaenzung.alle()) {
            nr++;
            if (s.erwartung() != LeckStellen.Erwartung.ABGELEHNT) {
                continue;
            }
            String marke = LeckStellenErgaenzung.marke(nr);
            byte[] bytes = s.bau().apply(marke);
            Path ki = Files.write(wurzel.resolve("ki-" + s.id() + (s.format() == LeckStellen.Format.DOCX
                    ? ".docx" : ".xlsx")), bytes);
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.laden(Dateiquelle.aus(ki.toString())),
                    s.id());
            assertEquals(Teilart.valueOf(s.teilart()), e.teilart().orElseThrow(), s.id());
            OfficeTestHilfe.ohneSpur(e, marke, ki.getFileName().toString(), wurzel.toString());
        }
    }

    // ------------------------------------------------------------------ Nachnamen in Namen von Formaten und Schriften

    private static final String NAME = "Anna Mustermann";

    @Test
    void einHandMarkierterNameInFormatZellformatSchriftOderFormularfeldnameSperrtDasSpeichern() throws Exception {
        // Vorgabe T-6: Format-, Zellformat- und Schriftname, die einen Nachnamen tragen; der Name steht in einer
        // Einheit (hand markiert) und der Nachname im Rest: M-14, nie stillschweigend gespeichert
        byte[] docxFormat = WordAbgelehntTest.ersetzeTeil(new OoxmlBaukasten.Docx().absatz(NAME).bytes(),
                "word/styles.xml", "w:val=\"Table Grid\"", "w:val=\"Brief Mustermann\"");
        byte[] docxSchrift = new OoxmlBaukasten.Docx().absatzXml(OoxmlBaukasten.Docx.lauf(NAME,
                "<w:rFonts w:ascii=\"Mustermann\" w:hAnsi=\"Mustermann\"/>")).bytes();
        byte[] docxFormular = new OoxmlBaukasten.Docx().absatz(NAME)
                .absatzXml("<w:r><w:fldChar w:fldCharType=\"begin\"><w:ffData><w:name w:val=\"Mustermann\"/>"
                        + "</w:ffData></w:fldChar></w:r>" + OoxmlBaukasten.Docx.lauf("x", "")).bytes();
        OoxmlBaukasten.Xlsx schrift = new OoxmlBaukasten.Xlsx();
        OoxmlBaukasten.Blatt blatt = schrift.blatt("Tabelle1");
        blatt.zelleText("A1", schrift.gemeinsam("x"));
        blatt.zelleInline("A2", NAME);
        schrift.zaehleVerweis();
        byte[] xlsxSchrift = WordAbgelehntTest.ersetzeTeil(schrift.bytes(), "xl/sharedStrings.xml",
                "<si><t>x</t></si>", "<si><r><rPr><rFont val=\"Mustermann\"/></rPr><t>x</t></r></si>");
        byte[] mitName = WordAbgelehntTest.ersetzeTeil(ExcelRestsucheTest.standardMappe(),
                "xl/worksheets/sheet1.xml", "Betriebsliste", NAME);
        byte[] xlsxZellformat = WordAbgelehntTest.ersetzeTeil(mitName, "xl/styles.xml", "name=\"Heading 1\"",
                "name=\"Vorlage Mustermann\"");
        OoxmlBaukasten.Xlsx blattname = new OoxmlBaukasten.Xlsx();
        blattname.blatt("Mustermann").zelleInline("A1", NAME);
        int stelle = 0;
        for (byte[] bytes : List.of(docxFormat, docxSchrift, docxFormular, xlsxSchrift, xlsxZellformat,
                blattname.bytes())) {
            boolean docx = stelle < 3;
            stelle++;
            GeladeneDatei d = laden("namen-" + stelle, docx, bytes);
            int start = d.text().indexOf(NAME);
            assertTrue(start >= 0, "Stelle " + stelle + ": der Name steht in einer Einheit");
            List<Finding> funde = List.of(Finding.manual(FindingType.TEXT, NAME, start, start + NAME.length()));
            PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
            Function<String, List<Finding>> je = d.einheitenweise(DateiTestHilfe.standard());
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of()), "Stelle " + stelle);
            assertEquals(Ablehnung.RESTFUND, e.grund(), "Stelle " + stelle);
            OfficeTestHilfe.ohneSpur(e, "Mustermann", NAME);
        }
        assertEquals(6, stelle);
    }

}
