package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Rueckgabe;
import de.skillshield.io.Teilart;
import de.skillshield.io.Texterkennung;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die bekannten Grenzen G-1 bis G-26 der Anforderung und des Plans, soweit der Bestand sie nicht schon unter einem
 * Namen {@code bekannteGrenze...} festhielt (datei-import-stufe1 T-8; AK-84): je Grenze ein Test, der das Verhalten
 * festhaelt. Die Zuordnung aller Grenzen zu ihren Tests steht in {@code DateiGrenzenVollstaendigTest} (app). Alle
 * Daten sind erfunden; Ziffernketten werden zur Laufzeit zusammengesetzt.
 */
class DateiBekannteGrenzenTest {

    private static final String MARKE = "grenze-8d41@example.org";
    private static final String REL = OoxmlBaukasten.REL;
    private static final byte[] LEER = "x".getBytes(StandardCharsets.UTF_8);
    private static final String BLATT = "xl/worksheets/sheet1.xml";

    @TempDir
    Path wurzel;

    private static OoxmlBaukasten.Docx basis() {
        return new OoxmlBaukasten.Docx().absatz("Betriebshandbuch");
    }

    private GeladeneDatei lade(byte[] bytes, String name) throws Exception {
        Path datei = Files.write(wurzel.resolve(name), bytes);
        return Dateien.laden(Dateiquelle.aus(datei.toString()));
    }

    private static DateiAbgelehnt docxAbgelehnt(byte[] docx) {
        return OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(docx));
    }

    private static void erwarte(DateiAbgelehnt e, Teilart teilart, String name) {
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), name);
        assertEquals(teilart, e.teilart().orElseThrow(), name);
    }

    /** Eine erfundene Nummer mit Trennzeichen; zur Laufzeit zusammengesetzt (kein Ziffernblock im Quelltext). */
    private static String nummer() {
        return "030" + " " + "23125" + "-" + "123";
    }

    private static long telefonFunde(List<Finding> funde) {
        return funde.stream().filter(f -> "TELEFON".equals(f.type().name())).count();
    }

    // ------------------------------------------------------------------ G-1, G-10, G-19: abgelehnt wird viel

    @Test
    void bekannteGrenzeG1_bilderKommentareAenderungenFormelnUndObjekteLassenDieDateiScheitern() {
        erwarte(docxAbgelehnt(basis().kommentar("Text", MARKE, "Autor").bytes()), Teilart.KOMMENTARE, "Kommentar");
        erwarte(docxAbgelehnt(basis().aenderungen("neu", MARKE, "Autor").bytes()), Teilart.AENDERUNGEN, "Aenderung");
        erwarte(docxAbgelehnt(basis().zusatz("word/media/image1.png", LEER, "image/png")
                .verweis("word/document.xml", REL + "image", "media/image1.png", false).bytes()), Teilart.BILDER,
                "Bild");
        erwarte(docxAbgelehnt(basis().absatzXml("<w:r><w:drawing/></w:r>").bytes()), Teilart.OBJEKTE, "Zeichnung");
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste").zelleFormel("A2", "1+2", "3");
        DateiAbgelehnt formel = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(m.bytes()));
        erwarte(formel, Teilart.FORMELN, "Formel");
    }

    @Test
    void bekannteGrenzeG10_einHarmloserTeilAusserhalbDerPositivlisteLehntDieDateiAbAuchWennErHarmlosIst() {
        byte[] customXml = basis().zusatz("customXml/item1.xml", LEER, null)
                .verweis("word/document.xml", REL + "customXml", "../customXml/item1.xml", false).bytes();
        erwarte(docxAbgelehnt(customXml), Teilart.SONSTIGES, "customXml");
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        byte[] tabellenobjekte = WordAbgelehntTest.ersetzeTeil(m.bytes(), BLATT, "</sheetData>",
                "</sheetData><tableParts count=\"0\"/>");
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(tabellenobjekte));
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
    }

    @Test
    void bekannteGrenzeG19_textfelderFormenMitAltTextUndSmartArtLehnenDieDateiAb() {
        erwarte(docxAbgelehnt(basis().textfeld(MARKE).bytes()), Teilart.OBJEKTE, "Textfeld");
        erwarte(docxAbgelehnt(basis().formMitAltText(MARKE).bytes()), Teilart.OBJEKTE, "Form mit Alt-Text");
        erwarte(docxAbgelehnt(basis().zusatz("word/diagrams/data1.xml", LEER,
                "application/vnd.openxmlformats-officedocument.drawingml.diagramData+xml")
                .verweis("word/document.xml", REL + "diagramData", "diagrams/data1.xml", false).bytes()),
                Teilart.OBJEKTE, "SmartArt");
    }

    // ------------------------------------------------------------------ G-2, G-3, G-5

    @Test
    void bekannteGrenzeG2_zahlenInExcelZellenWerdenNichtGeprueftUndBleibenUnveraendert() throws Exception {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste").zelleZahl("A2", "4711");
        Auszug a = ExcelTestHilfe.auszug(m.bytes());

        assertEquals("Betriebsliste", a.text(), "die Zahlenzelle ist keine Einheit");
        byte[] aus = a.schreiben(List.of(), a.text());
        String blatt = new String(WordTestHilfe.teileMitJdk(aus).get(BLATT), StandardCharsets.UTF_8);
        assertTrue(blatt.contains(">4711<"), "der Zellwert bleibt unveraendert stehen");
    }

    @Test
    void bekannteGrenzeG3_einStichwortInDerNachbarzelleOderImAbsatzDavorWirdNichtGesehen() throws Exception {
        Function<String, List<Finding>> scan = DateiTestHilfe.standard();
        GeladeneDatei getrennt = lade(new OoxmlBaukasten.Docx().absatz("Tel.").absatz(nummer()).bytes(), "a.docx");
        GeladeneDatei zusammen = lade(new OoxmlBaukasten.Docx().absatz("Tel.: " + nummer()).bytes(), "b.docx");

        assertEquals(0, telefonFunde(getrennt.einheitenweise(scan).apply(getrennt.text())),
                "Stichwort und Nummer in zwei Einheiten: kein Fund");
        assertEquals(1, telefonFunde(zusammen.einheitenweise(scan).apply(zusammen.text())),
                "dieselbe Angabe in einer Einheit ist ein Fund");
    }

    @Test
    void bekannteGrenzeG5_eigenschaftenWerdenEntferntUndNichtWiederhergestellt() throws Exception {
        Function<String, List<Finding>> scan = DateiTestHilfe.standard();
        byte[] docx = new OoxmlBaukasten.Docx().kern("creator", MARKE).app("Company", MARKE)
                .absatz("Server srv-app07.kvbsp.local").bytes();
        GeladeneDatei d = lade(docx, "q.docx");
        List<Finding> funde = d.einheitenweise(scan).apply(d.text());
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);

        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), scan, Set.of());
        Rueckgabe rueck = Dateien.zurueckuebersetzt(lade(a.bytes(), "p.docx"), r.mapping());

        assertEquals(1, funde.size());
        for (byte[] bytes : List.of(a.bytes(), rueck.bytes())) {
            Map<String, byte[]> teile = WordTestHilfe.teileMitJdk(bytes);
            assertTrue(teile.get("docProps/core.xml").length < 200, "die Eigenschaften sind ein leeres Element");
            assertFalse(teile.values().stream().anyMatch(t -> new String(t, StandardCharsets.UTF_8)
                    .contains(MARKE)), "kein Autor und keine Firma, auch nach der Rueckuebersetzung");
        }
        assertEquals(d.text(), WordTestHilfe.text(rueck.bytes()));
    }

    // ------------------------------------------------------------------ G-11, G-14, G-15, G-18, G-23

    @Test
    void bekannteGrenzeG11_einNetzlaufwerkGehoertDemBetriebssystem_dasProgrammHatKeinenNetzcode()
            throws Exception {
        // Ein UNC-Pfad ist nur ein Name; die Quelle greift nicht darauf zu. Gelesen und geschrieben wird vom
        // Betriebssystem, im Produkt von io steht kein Netzzugriff (java.net.URI fuer Pfade ist kein Netzzugriff).
        Assumptions.assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "UNC-Namen nur unter Windows");
        assertEquals("ticket.txt", Dateiquelle.aus("\\\\server\\freigabe\\ticket.txt").anzeigename());
        try (Stream<Path> s = Files.walk(Path.of("src", "main", "java"))) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                String text = Files.readString(p, StandardCharsets.UTF_8);
                for (String netz : List.of("java.net.http", "Socket", "HttpClient", "URLConnection", "InetAddress",
                        "java.net.URL")) {
                    assertFalse(text.contains(netz), p.getFileName() + ": " + netz);
                }
            }
        }
    }

    @Test
    void bekannteGrenzeG14_andereBildformateWerdenAbgelehnt() {
        // Erweitert durch datei-import-pdf T-5 (Kap. 11 Nr. 4): PDF ist seit dieser Stufe ein unterstuetztes Format
        // Erweitert durch datei-import-screenshots T-10 (Kap. 11 Nr. 4): PNG und JPEG sind angenommen; alle anderen
        // Bildformate bleiben abgelehnt (umbenannt, die alte Absicht bleibt)
        for (String name : List.of("a.gif", "a.bmp", "a.tif", "a.webp")) {
            assertEquals(Optional.empty(), Dateiformat.ausDateiname(name), name);
        }
    }

    @Test
    void bekannteGrenzeG15_dasLadenHatKeinenAbbruchUndKeinenFortschritt() {
        // Erweitert durch datei-import-screenshots T-10 (N-105 Nr. 3): zweite Form mit der Texterkennung (kein
        // Abbruchzeichen, kein Rueckruf: die Texterkennung liefert nur Text); die alte Absicht bleibt
        List<Method> laden = Stream.of(Dateien.class.getMethods()).filter(m -> m.getName().equals("laden")).toList();
        assertEquals(2, laden.size());
        List<List<Class<?>>> formen = laden.stream().map(m -> List.<Class<?>>of(m.getParameterTypes()))
                .sorted(java.util.Comparator.comparingInt(List::size)).toList();
        assertEquals(List.of(List.of(Dateiquelle.class), List.of(Dateiquelle.class, Texterkennung.class)), formen,
                "laden bekommt nur die Quelle und die Texterkennung: kein Abbruchzeichen, kein Rueckruf");
        assertTrue(Stream.of(Dateien.class.getMethods()).noneMatch(m -> m.getName().toLowerCase().contains("abbr")
                || m.getName().toLowerCase().contains("cancel")));
    }

    @Test
    void bekannteGrenzeG18_dieReihenfolgeDerEinheitenFolgtDemDokumentUndZeigtKeineTabellenform() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("A").tabelle(new String[][] {{"B", "C"}, {"D", "E"}})
                .absatz("F").bytes();
        GeladeneDatei d = lade(docx, "r.docx");

        assertEquals("A\nB\nC\nD\nE\nF", d.text(), "eine Zeile je Einheit, Zeile fuer Zeile, ohne Tabellenform");
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "erste").zelleInline("B1", "zweite");
        assertEquals("erste\nzweite", ExcelTestHilfe.text(m.bytes()), "keine Zellkoordinaten im Eingabefeld");
    }

    @Test
    void bekannteGrenzeG23_esGibtKeinZiehenUndAblegenVonDateien() throws IOException {
        Path ui = Path.of("..", "skillshield-ui", "src", "main", "java");
        Assumptions.assumeTrue(Files.isDirectory(ui), "Quelltext der Oberflaeche nicht erreichbar");
        try (Stream<Path> s = Files.walk(ui)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                String text = Files.readString(p, StandardCharsets.UTF_8);
                for (String verboten : List.of("new DropTarget", "setDropTarget", "javaFileListFlavor",
                        "DnDConstants", "DropTargetListener")) {
                    assertFalse(text.contains(verboten), p.getFileName() + ": " + verboten);
                }
            }
        }
    }

    // ------------------------------------------------------------------ G-20, G-22, G-25

    @Test
    void bekannteGrenzeG20_einZeilenumbruchImAbsatzIstEineTrennstelleUndEinFundDarueberNichtErsetzbar()
            throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(OoxmlBaukasten.Docx.lauf("ab", "") + "<w:r><w:br/></w:r>"
                + OoxmlBaukasten.Docx.lauf("cd", "")).bytes();
        GeladeneDatei d = lade(docx, "u.docx");

        assertEquals("ab" + (char) 0x0B + "cd", d.text(), "der Umbruch ist ein Zeichen im Text, kein Zeilenende");
        assertEquals(1, d.einheitenzahl());
        assertFalse(d.ersetzbar(0, d.text().length()), "ein Fund ueber den Umbruch ist nicht ersetzbar");
        assertTrue(d.ersetzbar(0, 2), "ein Fund davor ist ersetzbar");
    }

    @Test
    void bekannteGrenzeG22_excelMaskierungenDerFormX000dWerdenNichtAufgeloest() throws Exception {
        String text = "vor_x000D_nach";
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", text);

        assertEquals(text, ExcelTestHilfe.text(m.bytes()), "der Scanner sieht die Maskierung als Text");
    }

    @Test
    void bekannteGrenzeG25_einErsetztesHyperlinkZielIstKeineGueltigeAdresseMehr() throws Exception {
        Function<String, List<Finding>> scan = DateiTestHilfe.standard();
        byte[] docx = new OoxmlBaukasten.Docx().hyperlink("Quelle: ", "Hilfeseite", "mailto:" + MARKE).bytes();
        GeladeneDatei d = lade(docx, "h.docx");
        List<Finding> funde = d.einheitenweise(scan).apply(d.text());
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);

        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), scan, Set.of());

        String rels = new String(WordTestHilfe.teileMitJdk(a.bytes()).get("word/_rels/document.xml.rels"),
                StandardCharsets.UTF_8);
        assertTrue(rels.contains("[[EMAIL_1]]"), "das Ziel traegt den Platzhalter");
        assertFalse(rels.contains(MARKE));
    }
}
