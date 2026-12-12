package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Abgelehnte Inhalte einer {@code .docx} (datei-import-stufe1 T-5; AK-41, AK-28 fuer Word, AK-30, AK-68, V-5): je Zeile
 * der Tabelle D-7 mit der Regel "Datei abgelehnt" eine Testdatei mit dem Grund und der Teilart, dazu die Felder, die
 * eine externe Quelle laden. Jede Ablehnung traegt weder die Marke noch einen Namen. Alle Daten sind erfunden.
 */
class WordAbgelehntTest {

    private static final String MARKE = "ablehnung-4c1d@example.org";
    private static final String REL = OoxmlBaukasten.REL;
    private static final String DML = "application/vnd.openxmlformats-officedocument.drawingml.";
    private static final byte[] LEER = "x".getBytes(StandardCharsets.UTF_8);

    /** Ein Fall: Name, Datei, erwarteter Grund, erwartete Teilart (oder {@code null}). */
    private record Fall(String name, byte[] datei, Ablehnung grund, Teilart teilart) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static OoxmlBaukasten.Docx basis() {
        return new OoxmlBaukasten.Docx().absatz("Betriebshandbuch");
    }

    private static List<Fall> teilFaelle() {
        List<Fall> f = new ArrayList<>();
        f.add(new Fall("Kommentare", basis().kommentar("Text", MARKE, "Autor").bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.KOMMENTARE));
        f.add(new Fall("Aenderungsverfolgung", basis().aenderungen("neu", MARKE, "Autor").bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.AENDERUNGEN));
        f.add(new Fall("Bild", basis().zusatz("word/media/image1.png", LEER, "image/png")
                .verweis("word/document.xml", REL + "image", "media/image1.png", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.BILDER));
        f.add(new Fall("Miniaturansicht", basis().zusatz("docProps/thumbnail.jpeg", LEER, "image/jpeg")
                .verweis("", OoxmlBaukasten.PKG_REL + "metadata/thumbnail", "docProps/thumbnail.jpeg", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.BILDER));
        f.add(new Fall("Diagramm", basis().zusatz("word/charts/chart1.xml", LEER, DML + "chart+xml")
                .verweis("word/document.xml", REL + "chart", "charts/chart1.xml", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("eingebettetes Objekt", basis().zusatz("word/embeddings/oleObject1.bin", LEER,
                "application/vnd.openxmlformats-officedocument.oleObject")
                .verweis("word/document.xml", REL + "oleObject", "embeddings/oleObject1.bin", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("SmartArt", basis().zusatz("word/diagrams/data1.xml", LEER, DML + "diagramData+xml")
                .verweis("word/document.xml", REL + "diagramData", "diagrams/data1.xml", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("benutzerdefiniertes XML", basis().zusatz("customXml/item1.xml", LEER, null)
                .verweis("word/document.xml", REL + "customXml", "../customXml/item1.xml", false).bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.SONSTIGES));
        f.add(new Fall("extern verknuepfte Vorlage", basis().vorlage("file:///C:/Vorlagen/" + MARKE + ".dotx")
                .bytes(), Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE));
        f.add(new Fall("Makro (VBA-Teil)", basis().zusatz("word/vbaProject.bin", LEER,
                "application/vnd.ms-office.vbaProject")
                .verweis("word/document.xml", "http://schemas.microsoft.com/office/2006/relationships/vbaProject",
                        "vbaProject.bin", false).bytes(), Ablehnung.MAKROS, null));
        f.add(new Fall("makrofaehiger Inhaltstyp", ersetzeTeil(basis().bytes(), "[Content_Types].xml",
                OoxmlBaukasten.CT_DOCX, "application/vnd.ms-word.document.macroEnabled.main+xml"),
                Ablehnung.MAKROS, null));
        return f;
    }

    private static List<Fall> elementFaelle() {
        List<Fall> f = new ArrayList<>();
        f.add(new Fall("Aenderung eingefuegt", basis().blockXml("<w:p><w:ins w:id=\"1\" w:author=\"A\"><w:r><w:t>"
                + MARKE + "</w:t></w:r></w:ins></w:p>").bytes(), Ablehnung.NICHT_GEPRUEFT, Teilart.AENDERUNGEN));
        f.add(new Fall("Aenderung geloescht", basis().blockXml("<w:p><w:del w:id=\"1\" w:author=\"A\"><w:r>"
                + "<w:delText>" + MARKE + "</w:delText></w:r></w:del></w:p>").bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.AENDERUNGEN));
        f.add(new Fall("Formataenderung", basis().blockXml("<w:p><w:r><w:rPr><w:b/><w:rPrChange w:id=\"1\" "
                + "w:author=\"A\"><w:rPr/></w:rPrChange></w:rPr><w:t>x</w:t></w:r></w:p>").bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.AENDERUNGEN));
        f.add(new Fall("verschobener Text", basis().blockXml("<w:p><w:moveFrom w:id=\"1\" w:author=\"A\"><w:r>"
                + "<w:t>x</w:t></w:r></w:moveFrom></w:p>").bytes(), Ablehnung.NICHT_GEPRUEFT, Teilart.AENDERUNGEN));
        f.add(new Fall("Kommentaranker", basis().absatzXml("<w:commentRangeStart w:id=\"0\"/>"
                + OoxmlBaukasten.Docx.lauf("x", "") + "<w:commentRangeEnd w:id=\"0\"/>").bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE));
        f.add(new Fall("Kommentarverweis", basis().absatzXml("<w:r><w:commentReference w:id=\"0\"/></w:r>").bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.KOMMENTARE));
        f.add(new Fall("Zeichnung", basis().absatzXml("<w:r><w:drawing/></w:r>").bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.OBJEKTE));
        f.add(new Fall("Textfeld", basis().textfeld(MARKE).bytes(), Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("Alt-Text einer Form", basis().formMitAltText(MARKE).bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.OBJEKTE));
        f.add(new Fall("VML-Bild", basis().absatzXml("<w:r><w:pict/></w:r>").bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.OBJEKTE));
        f.add(new Fall("OLE-Objekt", basis().absatzXml("<w:r><w:object/></w:r>").bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.OBJEKTE));
        f.add(new Fall("Steuerelement", basis().absatzXml("<w:r><w:control w:name=\"Marke\"/></w:r>").bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.OBJEKTE));
        f.add(new Fall("mc:AlternateContent ohne Zeichnung", basis().absatzXml("<mc:AlternateContent><mc:Choice "
                + "Requires=\"w14\"><w:r><w:t>" + MARKE + "</w:t></w:r></mc:Choice><mc:Fallback><w:r><w:t>"
                + MARKE + "</w:t></w:r></mc:Fallback></mc:AlternateContent>").bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.OBJEKTE));
        f.add(new Fall("altChunk", basis().blockXml("<w:altChunk r:id=\"rId1\"/>").bytes(),
                Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE));
        f.add(new Fall("subDoc", basis().absatzXml("<w:subDoc r:id=\"rId1\"/>").bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.EXTERNE_VERWEISE));
        f.add(new Fall("customXml-Element", basis().blockXml("<w:customXml w:element=\"x\"><w:p><w:r><w:t>"
                + MARKE + "</w:t></w:r></w:p></w:customXml>").bytes(), Ablehnung.NICHT_GEPRUEFT,
                Teilart.SONSTIGES));
        return f;
    }

    private static void abgelehnt(Fall f) {
        DateiAbgelehnt e;
        try {
            e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(f.datei()));
        } catch (AssertionError fehler) {
            throw new AssertionError(f.name() + ": " + fehler.getMessage(), fehler);
        }
        assertEquals(f.grund(), e.grund(), f.name());
        assertEquals(f.teilart() == null ? null : f.teilart(), e.teilart().orElse(null), f.name());
        OfficeTestHilfe.ohneSpur(e, MARKE, "word/document.xml", "word/header");
    }

    @Test
    void jedeAbgelehnteTeilartWirdMitGrundUndTeilartAbgelehnt() {
        List<Fall> faelle = teilFaelle();
        faelle.forEach(WordAbgelehntTest::abgelehnt);
        assertTrue(faelle.size() >= 11);
    }

    @Test
    void jedesAbgelehnteElementWirdMitGrundUndTeilartAbgelehnt() {
        List<Fall> faelle = elementFaelle();
        faelle.forEach(WordAbgelehntTest::abgelehnt);
        assertTrue(faelle.size() >= 16);
    }

    @Test
    void zusammenMindestensFuenfundzwanzigDateienWerdenAbgelehnt() {
        assertTrue(teilFaelle().size() + elementFaelle().size() >= 25);
    }

    @Test
    void dieAblehnungNenntNieEineMarkeEinenTeilnamenOderEinenParsertext() {
        for (Fall f : elementFaelle()) {
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(f.datei()));
            String text = e.getMessage() + "|" + e;
            assertTrue(!text.contains(MARKE) && !text.contains("document") && !text.contains("w:"), f.name());
        }
    }

    // ------------------------------------------------------------------ V-5: Felder, die extern laden

    private static final List<String> EXTERNE_FELDER = List.of("INCLUDETEXT", "INCLUDEPICTURE", "LINK", "DDE",
            "DDEAUTO", "IMPORT", "EMBED", "DATABASE", "MACROBUTTON");

    @Test
    void felderMitExternerQuelleWerdenAlsExterneVerweiseAbgelehnt_auchKleingeschriebenUndMitLeerraum() {
        for (String name : EXTERNE_FELDER) {
            for (String anweisung : List.of(name + " \"C:\\\\Daten\\\\x.docx\"", name.toLowerCase() + " x",
                    "   " + name + " x", "\u00A0" + name)) {
                byte[] komplex = basis().feld("Vor ", anweisung, "Ergebnis").bytes();
                byte[] einfach = basis().feldEinfach(anweisung, "Ergebnis").bytes();
                for (byte[] datei : List.of(komplex, einfach)) {
                    DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(datei));
                    assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), name + "/" + anweisung);
                    assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow(), name);
                }
            }
        }
    }

    @Test
    void einFeldnameAufMehrereAnweisungsteileVerteiltWirdErkannt() {
        String xml = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> INCLUDE</w:instrText></w:r>"
                + "<w:r><w:instrText>TEXT \"x\"</w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/>"
                + "</w:r><w:r><w:t>r</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(basis().absatzXml(xml).bytes()));
        assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
    }

    @Test
    void eineAnweisungOhneAbschlussWirdTrotzdemGeprueft() {
        String xml = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText>DDEAUTO x</w:instrText></w:r>";
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(basis().absatzXml(xml).bytes()));
        assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
    }

    @Test
    void zulaessigeFelderWerdenVerarbeitet_seitenzahlHyperlinkVerweisDatum() throws Exception {
        for (String anweisung : List.of("PAGE", "HYPERLINK \"https://example.org\"", "REF Abschnitt1 \\h",
                "DATE \\@ \"d.M.yyyy\"", "MERGEFIELD Name", "SEQ Tabelle", "TOC \\o \"1-3\"", "= 1 + 2",
                "LINKED", "DDEX", "INCLUDED")) {
            byte[] docx = basis().feld("Vor ", anweisung, "Ergebnis").bytes();
            assertTrue(WordTestHilfe.text(docx).contains(anweisung), anweisung);
        }
    }

    @Test
    void dieFeldnameWirdAusDemErstenWortGelesen() {
        assertEquals("INCLUDETEXT", WordAuszug.feldName("  includeText \"x\""));
        assertEquals("LINK", WordAuszug.feldName("LINK\\a"));
        assertEquals("LINK", WordAuszug.feldName("LINK\"x\""));
        assertEquals("", WordAuszug.feldName("   "));
        assertEquals("PAGE", WordAuszug.feldName(" PAGE "));
    }

    // ------------------------------------------------------------------ Teile in anderen Teilen: Kopf, Fuss, Noten

    @Test
    void verboteneElementeInKopfFussUndFussnotenWerdenEbenfallsAbgelehnt() throws Exception {
        byte[] kopf = basis().kopfzeile("default", "x").bytes();
        assertTrue(WordTestHilfe.text(kopf).contains("x"), "die Grundlage laedt");
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(ersetzeTeil(kopf, "word/header1.xml",
                "<w:r><w:t>x</w:t></w:r>", "<w:ins w:id=\"1\" w:author=\"A\"><w:r><w:t>x</w:t></w:r></w:ins>")));
        assertEquals(Teilart.AENDERUNGEN, e.teilart().orElseThrow());
    }

    @Test
    void verboteneElementeInEinemFormatteilWerdenAbgelehnt() {
        byte[] docx = basis().bytes();
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(ersetzeTeil(docx,
                "word/numbering.xml", "<w:abstractNum w:abstractNumId=\"0\">",
                "<w:numPicBullet w:numPicBulletId=\"0\"><w:pict/></w:numPicBullet><w:abstractNum "
                        + "w:abstractNumId=\"0\">")));
        assertEquals(Teilart.OBJEKTE, e.teilart().orElseThrow());
    }

    // ------------------------------------------------------------------ S-2: Zeilenumbruch, Leerraum, weitere Namen

    private static void feldAbgelehnt(String xml, String fall) {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(basis().absatzXml(xml).bytes()));
        assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow(), fall);
    }

    private static String anweisung(String... teile) {
        StringBuilder sb = new StringBuilder("<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>");
        for (String t : teile) {
            sb.append("<w:r><w:instrText>").append(t).append("</w:instrText></w:r>");
        }
        return sb.append("<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>r</w:t></w:r><w:r>"
                + "<w:fldChar w:fldCharType=\"end\"/></w:r>").toString();
    }

    @Test
    void eineAnweisungMitZeilenumbruchWirdTrotzdemGeprueft_s2() {
        for (String name : List.of("INCLUDETEXT", "DDEAUTO", "DDE", "LINK", "INCLUDE", "RD", "INCLUDEPICTURE")) {
            feldAbgelehnt(anweisung("&#10;" + name + " \"x\""), name + " mit Umbruch davor");
            feldAbgelehnt(anweisung("&#13;" + name + " \"x\""), name + " mit Wagenruecklauf davor");
            feldAbgelehnt(anweisung(name + "&#13;"), name + " mit Wagenruecklauf am Ende");
            feldAbgelehnt(anweisung(name + "&#10;", "q"), name + " mit Umbruch, zwei Teile");
        }
    }

    @Test
    void eineAnweisungInZweiLaeufenMitUmbruchDazwischenWirdGeprueft_s2() {
        feldAbgelehnt(anweisung("INCLUDE&#10;", "TEXT q"), "INCLUDE und TEXT");
        feldAbgelehnt(anweisung("  ", "&#10;DDEAUTO x"), "Umbruch im zweiten Teil");
    }

    @Test
    void eineAnweisungMitUnicodeLeerraumVorDemNamenWirdGeprueft_s2() {
        for (int c : new int[] {0x3000, 0x2003, 0x00A0, 0x2007, 0x0009, 0x0085}) {
            feldAbgelehnt(anweisung(String.valueOf((char) c) + "INCLUDETEXT x"), "U+" + Integer.toHexString(c));
        }
        assertEquals("LINK", WordAuszug.feldName(String.valueOf((char) 0x3000) + "link x"));
        assertTrue(WordAuszug.istLeerraum((char) 0x2029));
        assertFalse(WordAuszug.istLeerraum('a'));
    }

    @Test
    void eineEinfacheAnweisungMitUmbruchOderUnicodeLeerraumWirdGeprueft_s2() {
        for (String vor : List.of("&#10;", "&#13;", String.valueOf((char) 0x3000))) {
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(basis().blockXml(
                    "<w:p><w:fldSimple w:instr=\"" + vor + "INCLUDETEXT x\"><w:r><w:t>r</w:t></w:r></w:fldSimple>"
                            + "</w:p>").bytes()));
            assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow(), vor);
        }
    }

    @Test
    void unsichtbareFormatzeichenVorOderImNamenSindKeinSchutz_m2() {
        for (int c : new int[] {0x200B, 0xFEFF, 0x2060, 0x00AD}) {
            String z = String.valueOf((char) c);
            feldAbgelehnt(anweisung(z + "INCLUDETEXT x"), "vor dem Namen U+" + Integer.toHexString(c));
            feldAbgelehnt(anweisung("INCLU" + z + "DETEXT x"), "im Namen U+" + Integer.toHexString(c));
        }
        assertEquals("DDE", WordAuszug.feldName(String.valueOf((char) 0x200B) + "dde x"));
    }

    @Test
    void einNameInAnfuehrungszeichenWirdGeprueft_m2() {
        feldAbgelehnt(anweisung("\"INCLUDETEXT\" x"), "Name in Anfuehrungszeichen");
        feldAbgelehnt(anweisung("  \"\"DDEAUTO x"), "doppelte Anfuehrungszeichen");
        assertEquals("LINK", WordAuszug.feldName("\"link\""));
    }

    @Test
    void einFeldMitLeeremNamenUndInneremFeldWirdAbgelehnt_m2() {
        String innen = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText>QUOTE \"INCLUDETEXT\""
                + "</w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>i</w:t></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
        String aussen = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> </w:instrText></w:r>"
                + innen + "<w:r><w:instrText> \"datei.docx\"</w:instrText></w:r><w:r>"
                + "<w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>r</w:t></w:r><w:r>"
                + "<w:fldChar w:fldCharType=\"end\"/></w:r>";
        feldAbgelehnt(aussen, "leerer Name und inneres Feld");
    }

    @Test
    void einInneresFeldMitNamenAmAussenfeldIstZulaessig_m2() throws Exception {
        String xml = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> IF </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> PAGE </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>1</w:t></w:r><w:r>"
                + "<w:fldChar w:fldCharType=\"end\"/></w:r><w:r><w:instrText> = 1 </w:instrText></w:r><w:r>"
                + "<w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>ja</w:t></w:r><w:r>"
                + "<w:fldChar w:fldCharType=\"end\"/></w:r>";

        assertTrue(WordTestHilfe.text(basis().absatzXml(xml).bytes()).contains(" PAGE "));
    }

    @Test
    void eineAnweisungMitUmbruchOhneExternesFeldWirdVerarbeitet_dieZeileIstRestUndKeineEinheit_s2() throws Exception {
        byte[] docx = basis().absatzXml(anweisung("MERGEFIELD&#10;Name")).bytes();

        Auszug a = WordTestHilfe.auszug(docx);

        assertEquals("Betriebshandbuch\nr", a.text());
        assertTrue(a.resttexte().contains("MERGEFIELD\nName"));
    }

    /** Ersetzt in einem Teil eine Zeichenfolge (nur Testcode, baut das Archiv mit dem Baukasten neu). */
    static byte[] ersetzeTeil(byte[] archiv, String teil, String alt, String neu) {
        List<OoxmlBaukasten.Teil> teile = new ArrayList<>();
        for (OoxmlBaukasten.Teil t : BoeseArchive.entpacke(archiv)) {
            if (t.name().equals(teil)) {
                String xml = new String(t.daten(), StandardCharsets.UTF_8);
                assertTrue(xml.contains(alt), "Zeichenfolge vorhanden");
                teile.add(new OoxmlBaukasten.Teil(t.name(), xml.replace(alt, neu).getBytes(StandardCharsets.UTF_8)));
            } else {
                teile.add(t);
            }
        }
        return OoxmlBaukasten.zip(teile);
    }
}
