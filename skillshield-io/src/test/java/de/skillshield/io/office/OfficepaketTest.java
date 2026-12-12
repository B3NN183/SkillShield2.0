package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import de.skillshield.io.Zufallsdateien;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests von {@link Officepaket} (datei-import-stufe1 T-4; AK-20 bis AK-22, AK-28 bis AK-33, AK-65, AK-67, AK-68): Laden
 * bis "Paket geprueft" mit der Pruefreihenfolge des Plans (Kap. 6.2), die Positivliste je Teil und Verweis, das
 * Leeren der Eigenschaften, die Huelle des neuen Archivs, das generische Ersetzen von Segmenten und die Gegenprobe.
 * Alle Daten sind erfunden.
 */
class OfficepaketTest {

    private static final String WP = "application/vnd.openxmlformats-officedocument.wordprocessingml.";
    private static final String REL = OoxmlBaukasten.REL;
    private static final String MARKE = "marke-paket-3d9e@example.org";

    // ------------------------------------------------------------------ Bausteine

    private static byte[] docx() {
        return new OoxmlBaukasten.Docx().absatz("Ticket #48213 Berechtigungsfehler")
                .kopfzeile("default", "Betriebshandbuch").fusszeileMitSeitenzahl("default", "Seite ").bytes();
    }

    private static byte[] xlsx() {
        OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
        OoxmlBaukasten.Blatt b = x.blatt("Tabelle1");
        b.zelleText("A1", x.gemeinsam("Ticket #48213"));
        x.zaehleVerweis();
        return x.bytes();
    }

    private static Officepaket laden(byte[] archiv, Dateiformat f) throws DateiAbgelehnt {
        return Officepaket.laden(archiv, f);
    }

    private static DateiAbgelehnt abgelehnt(byte[] archiv, Dateiformat f) {
        return OfficeTestHilfe.abgelehnt(() -> Officepaket.laden(archiv, f));
    }

    private static List<OoxmlBaukasten.Teil> teile(byte[] archiv) {
        return new ArrayList<>(BoeseArchive.entpacke(archiv));
    }

    private static String text(OoxmlBaukasten.Teil t) {
        return new String(t.daten(), StandardCharsets.UTF_8);
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] mitTeil(byte[] archiv, String name, String xml) {
        List<OoxmlBaukasten.Teil> t = teile(archiv);
        for (int i = 0; i < t.size(); i++) {
            if (t.get(i).name().equals(name)) {
                t.set(i, new OoxmlBaukasten.Teil(name, utf8(xml)));
                return OoxmlBaukasten.zip(t);
            }
        }
        throw new IllegalArgumentException("Teil fehlt");
    }

    private static byte[] ohneTeil(byte[] archiv, String name) {
        List<OoxmlBaukasten.Teil> t = teile(archiv);
        t.removeIf(x -> x.name().equals(name));
        return OoxmlBaukasten.zip(t);
    }

    private static String inhalt(byte[] archiv, String name) {
        return teile(archiv).stream().filter(t -> t.name().equals(name)).map(OfficepaketTest::text).findFirst()
                .orElseThrow();
    }

    /** Ersetzt in einem Teil einen Text durch einen anderen (der alte muss vorkommen). */
    private static byte[] tausche(byte[] archiv, String name, String alt, String neu) {
        String xml = inhalt(archiv, name);
        assertTrue(xml.contains(alt), "Text fehlt: " + alt);
        return mitTeil(archiv, name, xml.replace(alt, neu));
    }

    /** Haengt einen Teil mit Inhaltstyp-Ausnahme an. */
    private static byte[] mitZusatz(byte[] archiv, String name, byte[] daten, String typ) {
        List<OoxmlBaukasten.Teil> t = teile(archiv);
        t.add(new OoxmlBaukasten.Teil(name, daten));
        byte[] mitTeil = OoxmlBaukasten.zip(t);
        return tausche(mitTeil, "[Content_Types].xml", "</Types>", "<Override PartName=\"/" + name
                + "\" ContentType=\"" + typ + "\"/></Types>");
    }

    /** Haengt eine Beziehung an einen Beziehungsteil (oder legt ihn an). */
    private static byte[] mitVerweis(byte[] archiv, String relsName, String typ, String ziel, boolean extern) {
        String eintrag = "<Relationship Id=\"rId990\" Type=\"" + typ + "\" Target=\"" + ziel + "\""
                + (extern ? " TargetMode=\"External\"" : "") + "/>";
        boolean da = teile(archiv).stream().anyMatch(t -> t.name().equals(relsName));
        if (da) {
            return tausche(archiv, relsName, "</Relationships>", eintrag + "</Relationships>");
        }
        List<OoxmlBaukasten.Teil> t = teile(archiv);
        t.add(new OoxmlBaukasten.Teil(relsName, utf8("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<Relationships "
                + "xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" + eintrag
                + "</Relationships>")));
        return OoxmlBaukasten.zip(t);
    }

    private static Dateiformat format(LeckStellen.Format f) {
        return f == LeckStellen.Format.DOCX ? Dateiformat.DOCX : Dateiformat.XLSX;
    }

    private static int teilIndex(Officepaket p, String name) {
        for (int i = 0; i < p.teile().size(); i++) {
            if (p.teile().get(i).name().equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Teil fehlt");
    }

    /** Nummer des ersten Textknotens mit genau diesem Inhalt. */
    private static int textOrdinal(Officepaket p, String teil, String inhalt) throws DateiAbgelehnt {
        int[] gefunden = {-1};
        XmlLeser.lesen(p.teile().get(teilIndex(p, teil)).daten(), new XmlLeser.Besucher() {
            @Override
            public void text(String t, int ordinal) {
                if (gefunden[0] < 0 && t.equals(inhalt)) {
                    gefunden[0] = ordinal;
                }
            }
        });
        assertTrue(gefunden[0] >= 0, "Textknoten fehlt");
        return gefunden[0];
    }

    /** Nummer des ersten Attributwerts mit diesem lokalen Namen und genau diesem Wert. */
    private static int attributOrdinal(Officepaket p, String teil, String lokal, String wert) throws DateiAbgelehnt {
        int[] gefunden = {-1};
        XmlLeser.lesen(p.teile().get(teilIndex(p, teil)).daten(), new XmlLeser.Besucher() {
            @Override
            public void elementStart(String pr, String u, String l, List<XmlLeser.Namensraum> d,
                    List<XmlLeser.Attribut> a, int tiefe, int nr) {
                for (XmlLeser.Attribut x : a) {
                    if (gefunden[0] < 0 && x.lokal().equals(lokal) && x.wert().equals(wert)) {
                        gefunden[0] = x.ordinal();
                    }
                }
            }
        });
        assertTrue(gefunden[0] >= 0, "Attribut fehlt");
        return gefunden[0];
    }

    // ------------------------------------------------------------------ Laden: gueltige Dateien

    @Test
    void alleDateienDesPruefstandsWerdenGeladen_nurDieVorlageAlsExternerVerweisNicht() throws DateiAbgelehnt {
        int n = 0;
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            laden(d.bytes(), d.docx() ? Dateiformat.DOCX : Dateiformat.XLSX);
            n++;
        }
        for (Zufallsdateien.Datei d : Zufallsdateien.alle()) {
            if (d.format() == Zufallsdateien.PruefFormat.DOCX) {
                laden(d.bytes(), Dateiformat.DOCX);
                n++;
            } else if (d.format() == Zufallsdateien.PruefFormat.XLSX) {
                laden(d.bytes(), Dateiformat.XLSX);
                n++;
            }
        }
        for (LeckStellen.Stelle s : LeckStellen.alle()) {
            byte[] datei = s.bau().apply(LeckStellen.marke(1));
            if (s.id().equals("W-18")) {
                DateiAbgelehnt e = abgelehnt(datei, format(s.format()));
                assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
                assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
            } else {
                laden(datei, format(s.format()));
            }
            n++;
        }
        assertTrue(n >= 290, "Dateien: " + n);
    }

    @Test
    void ladenGibtFormatHauptteilEigenschaftenUndVerweiskennungen() throws DateiAbgelehnt {
        byte[] datei = new OoxmlBaukasten.Docx().absatz("a").hyperlink("x", "y", "https://example.org/")
                .kopfzeile("default", "k").kern("creator", "Name").bytes();
        Officepaket p = laden(datei, Dateiformat.DOCX);
        assertEquals(Dateiformat.DOCX, p.format());
        assertEquals("word/document.xml", p.teile().get(p.hauptteilIndex()).name());
        assertEquals(2, p.eigenschaften(), "core und app");
        assertTrue(p.verweisKennungen("word/document.xml").size() >= 8);
        assertTrue(p.verweisKennungen("WORD/Document.xml").contains("rId1"), "Grossschreibung zaehlt nicht");
        assertEquals(Set.of(), p.verweisKennungen("word/styles.xml"));
        assertTrue(p.verweisKennungen("").size() >= 3, "Verweise des Pakets");
        assertFalse(p.toString().contains("word/"));
        for (Officepaket.Teil t : p.teile()) {
            assertFalse(t.toString().contains(t.name()));
        }
        assertEquals(Paketregeln.Rolle.HUELLE, p.teile().get(teilIndex(p, "[Content_Types].xml")).einstufung()
                .rolle());
    }

    @Test
    void eineExcelDateiWirdGeladen_dasFormatMussPassen() throws DateiAbgelehnt {
        Officepaket p = laden(xlsx(), Dateiformat.XLSX);
        assertEquals("xl/workbook.xml", p.teile().get(p.hauptteilIndex()).name());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(xlsx(), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(docx(), Dateiformat.XLSX).grund());
    }

    @Test
    void keinOfficeFormatIstEinProgrammfehler() {
        for (Dateiformat f : List.of(Dateiformat.TXT, Dateiformat.CSV)) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> Officepaket.laden(docx(), f));
        }
    }

    @Test
    void grenzenDerGrenzfaelle() throws DateiAbgelehnt {
        for (String id : List.of("eintraege-300", "eintrag-16mib-genau", "gesamt-32mib-genau", "tiefe-100",
                "einheiten-docx-100000")) {
            laden(grenz(id), Dateiformat.DOCX);
        }
        laden(grenz("einheiten-xlsx-100000"), Dateiformat.XLSX);
        assertEquals(Ablehnung.ARCHIVGRENZEN, abgelehnt(grenz("eintraege-301"), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.ARCHIVGRENZEN, abgelehnt(grenz("eintrag-16mib-plus-1"), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.ARCHIVGRENZEN, abgelehnt(grenz("gesamt-32mib-plus-1"), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.XML, abgelehnt(grenz("tiefe-101"), Dateiformat.DOCX).grund());
    }

    private static byte[] grenz(String id) {
        return Grenzfaelle.office().stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow().bytes();
    }

    // ------------------------------------------------------------------ Archiv und Aufbau (AK-20, AK-22)

    @Test
    void keinZipAbgeschnittenUndAlteBinaerkennungSindM7M7UndM8() {
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(utf8("hallo"), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(new byte[0], Dateiformat.DOCX).grund());
        byte[] gut = docx();
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(java.util.Arrays.copyOf(gut, gut.length / 2), Dateiformat.DOCX)
                .grund());
        byte[] alt = new byte[2048];
        System.arraycopy(new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A,
            (byte) 0xE1}, 0, alt, 0, 8);
        assertEquals(Ablehnung.GESCHUETZT, abgelehnt(alt, Dateiformat.DOCX).grund());
    }

    @Test
    void jedesBoeseArchivDerKontrolleWirdAuchAlsPaketMitDemErwartetenGrundAbgelehnt() {
        for (BoeseArchive.Fall f : BoeseArchive.alle()) {
            DateiAbgelehnt e = abgelehnt(f.bytes(), Dateiformat.DOCX);
            assertEquals(OfficeTestHilfe.grund(f.erwartet()), e.grund(), f.id());
        }
    }

    @Test
    void einInhaltstypenTeilFehltOderEinVerweisAufDenHauptteil_M7() {
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(ohneTeil(docx(), "[Content_Types].xml"), Dateiformat.DOCX)
                .grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(ohneTeil(docx(), "_rels/.rels"), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(ohneTeil(docx(), "word/document.xml"), Dateiformat.DOCX)
                .grund());
        // zweimal officeDocument, ein externes officeDocument, keines
        byte[] zweimal = tausche(docx(), "_rels/.rels", "</Relationships>", "<Relationship Id=\"rId99\" Type=\""
                + REL + "officeDocument\" Target=\"word/document.xml\"/></Relationships>");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(zweimal, Dateiformat.DOCX).grund());
        byte[] extern = tausche(docx(), "_rels/.rels", "Target=\"word/document.xml\"",
                "Target=\"word/document.xml\" TargetMode=\"External\"");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(extern, Dateiformat.DOCX).grund());
        byte[] keines = tausche(docx(), "_rels/.rels", REL + "officeDocument", REL + "styles");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(keines, Dateiformat.DOCX).grund());
    }

    // ------------------------------------------------------------------ Hauptteil und Inhaltstypen (AK-21, AK-29)

    @Test
    void vorlageAnderesFormatBildUndMakroAlsHauptteil() {
        String hauptTyp = WP + "document.main+xml";
        for (String typ : List.of(WP + "template.main+xml", OoxmlBaukasten.CT_XLSX, "image/png", "application/xml",
                WP + "styles+xml")) {
            assertEquals(Ablehnung.UNGUELTIG, abgelehnt(tausche(docx(), "[Content_Types].xml", hauptTyp, typ),
                    Dateiformat.DOCX).grund(), typ);
        }
        for (String typ : List.of("application/vnd.ms-word.document.macroEnabled.main+xml",
                "application/vnd.ms-word.template.macroEnabledTemplate.main+xml")) {
            assertEquals(Ablehnung.MAKROS, abgelehnt(tausche(docx(), "[Content_Types].xml", hauptTyp, typ),
                    Dateiformat.DOCX).grund(), typ);
        }
        // Excel: Vorlage und Word-Inhalt
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(tausche(xlsx(), "[Content_Types].xml", OoxmlBaukasten.CT_XLSX,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.template.main+xml"), Dateiformat.XLSX)
                .grund());
        assertEquals(Ablehnung.MAKROS, abgelehnt(tausche(xlsx(), "[Content_Types].xml", OoxmlBaukasten.CT_XLSX,
                "application/vnd.ms-excel.sheet.macroEnabled.main+xml"), Dateiformat.XLSX).grund());
    }

    @Test
    void zweiTeileMitDemTypDesHauptteilsSindM7() {
        byte[] datei = mitZusatz(docx(), "word/zweit.xml", utf8("<w:document xmlns:w=\"" + OoxmlBaukasten.W
                + "\"/>"), WP + "document.main+xml");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(datei, Dateiformat.DOCX).grund());
    }

    @Test
    void einTeilOhneInhaltstypIstM7() {
        List<OoxmlBaukasten.Teil> t = teile(docx());
        t.add(new OoxmlBaukasten.Teil("word/ohneendung", utf8("<x/>")));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(OoxmlBaukasten.zip(t), Dateiformat.DOCX).grund());
        List<OoxmlBaukasten.Teil> u = teile(docx());
        u.add(new OoxmlBaukasten.Teil("word/fremd.abc", utf8("<x/>")));
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(OoxmlBaukasten.zip(u), Dateiformat.DOCX).grund());
    }

    @Test
    void ungueltigeInhaltstypenListenSindM7() {
        byte[] d = docx();
        String ct = "[Content_Types].xml";
        List<byte[]> faelle = List.of(
                tausche(d, ct, "</Types>", "<Override PartName=\"/word/gibtsnicht.xml\" ContentType=\"" + WP
                        + "styles+xml\"/></Types>"),
                tausche(d, ct, "</Types>", "<Override PartName=\"/word/styles.xml\" ContentType=\"" + WP
                        + "styles+xml\"/></Types>"),
                tausche(d, ct, "</Types>", "<Default Extension=\"XML\" ContentType=\"application/xml\"/></Types>"),
                tausche(d, ct, "</Types>", "<!-- versteckter Text --></Types>"),
                tausche(d, ct, "</Types>", "text</Types>"),
                tausche(d, ct, "</Types>", "<Unbekannt a=\"b\" c=\"d\"/></Types>"),
                tausche(d, ct, "</Types>", "<Default Extension=\"x y\" ContentType=\"a/b\"/></Types>"),
                tausche(d, ct, "</Types>", "<Default Extension=\"abc\" ContentType=\"kein-schraegstrich\"/></Types>"),
                tausche(d, ct, "xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"",
                        "xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\""));
        for (byte[] f : faelle) {
            assertEquals(Ablehnung.UNGUELTIG, abgelehnt(f, Dateiformat.DOCX).grund());
        }
    }

    // ------------------------------------------------------------------ Positivliste (AK-28)

    @Test
    void jederNichtZugelasseneTeilLaesstDieDateiScheiternMitGrundUndTeilart_beideFormate() {
        assertTrue(PaketregelnTest.ABGELEHNT.size() >= 25);
        for (Object[] z : PaketregelnTest.ABGELEHNT) {
            String typ = (String) z[0];
            byte[] binaer = {0, 1, 2, 3, (byte) 0xFF};
            DateiAbgelehnt w = abgelehnt(mitZusatz(docx(), "word/extra.bin", binaer, typ), Dateiformat.DOCX);
            DateiAbgelehnt x = abgelehnt(mitZusatz(xlsx(), "xl/extra.bin", binaer, typ), Dateiformat.XLSX);
            for (DateiAbgelehnt e : List.of(w, x)) {
                assertEquals(z[1], e.grund(), typ);
                assertEquals(z[2], e.teilart().orElse(null), typ);
                OfficeTestHilfe.ohneSpur(e, "extra", "word/", "xl/");
            }
        }
    }

    @Test
    void einUnbekannterTeilIstSonstigesUndDieMeldungNenntKeinenTeilnamen() {
        DateiAbgelehnt e = abgelehnt(mitZusatz(docx(), "word/marke-teilname-7f2a.xml", utf8("<x/>"),
                "application/vnd.beispiel+xml"), Dateiformat.DOCX);
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
        OfficeTestHilfe.ohneSpur(e, "marke-teilname-7f2a");
    }

    @Test
    void ABildMitStandardTypUndEineMiniaturansichtSindM13Bilder() {
        byte[] bild = {(byte) 0x89, 'P', 'N', 'G'};
        List<OoxmlBaukasten.Teil> t = teile(docx());
        t.add(new OoxmlBaukasten.Teil("word/media/image1.png", bild));
        byte[] mitBild = tausche(OoxmlBaukasten.zip(t), "[Content_Types].xml", "</Types>",
                "<Default Extension=\"png\" ContentType=\"image/png\"/></Types>");
        DateiAbgelehnt e = abgelehnt(mitBild, Dateiformat.DOCX);
        assertEquals(Teilart.BILDER, e.teilart().orElseThrow());
        byte[] mini = mitVerweis(mitZusatz(docx(), "docProps/thumbnail.jpeg", bild, "image/jpeg"), "_rels/.rels",
                OoxmlBaukasten.PKG_REL + "metadata/thumbnail", "docProps/thumbnail.jpeg", false);
        assertEquals(Teilart.BILDER, abgelehnt(mini, Dateiformat.DOCX).teilart().orElseThrow());
    }

    @Test
    void makrosAlsTeilSindM9_VbaProjektUndActiveX() {
        for (String typ : List.of("application/vnd.ms-office.vbaProject", "application/vnd.ms-office.activeX+xml")) {
            DateiAbgelehnt e = abgelehnt(mitZusatz(docx(), "word/vbaProject.bin", new byte[] {1, 2}, typ),
                    Dateiformat.DOCX);
            assertEquals(Ablehnung.MAKROS, e.grund());
            assertTrue(e.teilart().isEmpty());
        }
    }

    @Test
    void dieTeileDerOoxmlBausteineMitFussnotenKommentarenUndAenderungenUnterscheidenSichNachRegel() throws Exception {
        // Fussnoten und Endnoten sind zugelassene Textteile; Kommentare sind M-13 Kommentare
        laden(new OoxmlBaukasten.Docx().absatz("a").fussnote("x", "Notiz").endnote("y", "Notiz").bytes(),
                Dateiformat.DOCX);
        DateiAbgelehnt e = abgelehnt(new OoxmlBaukasten.Docx().absatz("a").kommentar("x", "Kommentar", "Autor")
                .bytes(), Dateiformat.DOCX);
        assertEquals(Teilart.KOMMENTARE, e.teilart().orElseThrow());
    }

    // ------------------------------------------------------------------ XML und Namensraeume

    @Test
    void xmlFehlerInEinemTeilSindM12_auchImInhaltstypenTeil() {
        String doctype = "<!DOCTYPE w:styles [<!ENTITY e \"x\">]>";
        byte[] styles = mitTeil(docx(), "word/styles.xml", doctype + inhalt(docx(), "word/styles.xml"));
        assertEquals(Ablehnung.XML, abgelehnt(styles, Dateiformat.DOCX).grund());
        byte[] ct = mitTeil(docx(), "[Content_Types].xml", "<!DOCTYPE Types>" + inhalt(docx(), "[Content_Types].xml"));
        assertEquals(Ablehnung.XML, abgelehnt(ct, Dateiformat.DOCX).grund());
        byte[] kaputt = mitTeil(docx(), "word/numbering.xml", "<w:numbering><");
        assertEquals(Ablehnung.XML, abgelehnt(kaputt, Dateiformat.DOCX).grund());
        List<OoxmlBaukasten.Teil> t = teile(docx());
        for (int i = 0; i < t.size(); i++) {
            if (t.get(i).name().equals("word/fontTable.xml")) {
                t.set(i, new OoxmlBaukasten.Teil("word/fontTable.xml", text(t.get(i)).getBytes(
                        StandardCharsets.UTF_16LE)));
            }
        }
        assertEquals(Ablehnung.XML, abgelehnt(OoxmlBaukasten.zip(t), Dateiformat.DOCX).grund());
    }

    @Test
    void xxeInEinemTeilIstM12UndDerInhaltDerDateiBleibtUnsichtbar(@TempDir Path ordner) throws IOException {
        Path geheim = ordner.resolve("geheim.txt");
        Files.writeString(geheim, "inhalt-der-datei-9b8c", StandardCharsets.UTF_8);
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><!DOCTYPE w:document [<!ENTITY x SYSTEM \""
                + geheim.toUri() + "\">]><w:document xmlns:w=\"" + OoxmlBaukasten.W + "\"><w:body><w:p><w:r><w:t>&x;"
                + "</w:t></w:r></w:p></w:body></w:document>";
        DateiAbgelehnt e = abgelehnt(mitTeil(docx(), "word/document.xml", xml), Dateiformat.DOCX);
        assertEquals(Ablehnung.XML, e.grund());
        OfficeTestHilfe.ohneSpur(e, "inhalt-der-datei", ordner.toString(), "geheim");
    }

    @Test
    void ein_nichtZugelassenerNamensraumIstM13Sonstiges_ElementAttributUndDeklaration() {
        String stile = inhalt(docx(), "word/styles.xml");
        List<byte[]> faelle = List.of(
                tausche(docx(), "word/styles.xml", "<w:styles ", "<w:styles xmlns:z=\"http://example.org/z\" "),
                mitTeil(docx(), "word/styles.xml", stile.replace("<w:docDefaults>",
                        "<w:docDefaults xmlns:z=\"urn:beispiel\" z:a=\"1\">")),
                mitTeil(docx(), "word/numbering.xml", "<z:n xmlns:z=\"urn:beispiel\"/>"),
                mitTeil(docx(), "word/numbering.xml", "<w:numbering xmlns:w=\"" + OoxmlBaukasten.W
                        + "\" xmlns:z=\"urn:beispiel\" z:wert=\"1\"/>"));
        for (byte[] f : faelle) {
            DateiAbgelehnt e = abgelehnt(f, Dateiformat.DOCX);
            assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
            assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
        }
    }

    // ------------------------------------------------------------------ Verweise (AK-30)

    @Test
    void ExterneVerweiseNurAlsHyperlink() throws DateiAbgelehnt {
        laden(mitVerweis(docx(), "word/_rels/document.xml.rels", REL + "hyperlink", "https://example.org/", true),
                Dateiformat.DOCX);
        for (String typ : List.of("image", "oleObject", "attachedTemplate", "subDocument", "frame", "externalLink",
                "oleObject")) {
            DateiAbgelehnt e = abgelehnt(mitVerweis(docx(), "word/_rels/document.xml.rels", REL + typ,
                    "file:///C:/x.bin", true), Dateiformat.DOCX);
            assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), typ);
            assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow(), typ);
        }
        // ein Hyperlink aus einem Teil, der keinen Hyperlink haben darf
        DateiAbgelehnt e = abgelehnt(mitVerweis(docx(), "word/_rels/settings.xml.rels", REL + "hyperlink",
                "https://example.org/", true), Dateiformat.DOCX);
        assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
    }

    @Test
    void innereVerweiseVonEinemUnzulaessigenTypUndAufFehlendeTeile() throws DateiAbgelehnt {
        // Verweis auf einen vorhandenen, zugelassenen Teil mit einem Typ, der von dieser Quelle nicht zugelassen ist
        DateiAbgelehnt e = abgelehnt(mitVerweis(docx(), "word/_rels/document.xml.rels", REL + "comments",
                "styles.xml", false), Dateiformat.DOCX);
        assertEquals(Teilart.KOMMENTARE, e.teilart().orElseThrow());
        DateiAbgelehnt fremd = abgelehnt(mitVerweis(docx(), "word/_rels/document.xml.rels",
                "http://example.org/typ", "styles.xml", false), Dateiformat.DOCX);
        assertEquals(Teilart.SONSTIGES, fremd.teilart().orElseThrow());
        // zugelassener Typ, Ziel fehlt: M-7
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(mitVerweis(docx(), "word/_rels/document.xml.rels", REL + "styles",
                "gibtsnicht.xml", false), Dateiformat.DOCX).grund());
        // Ziel ausserhalb des Pakets, leeres Segment
        for (String ziel : List.of("../../x.xml", "styles//x.xml", "", "/")) {
            assertEquals(Ablehnung.UNGUELTIG, abgelehnt(mitVerweis(docx(), "word/_rels/document.xml.rels",
                    REL + "styles", ziel, false), Dateiformat.DOCX).grund(), "[" + ziel + "]");
        }
        // S-1 b: ein zweiter Verweis auf einen schon verwiesenen Teil ist M-7
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(mitVerweis(docx(), "word/_rels/document.xml.rels", REL + "styles",
                "styles.xml", false), Dateiformat.DOCX).grund());
        // S-2: nur die kanonische Schreibweise des Ziels (absolut ist erlaubt, mit "." und ".." nicht)
        laden(tausche(docx(), "word/_rels/document.xml.rels", "Target=\"styles.xml\"",
                "Target=\"/word/styles.xml\""), Dateiformat.DOCX);
        for (String ziel : List.of("../word/./styles.xml", "./styles.xml", "x/../styles.xml")) {
            DateiAbgelehnt n = abgelehnt(tausche(docx(), "word/_rels/document.xml.rels", "Target=\"styles.xml\"",
                    "Target=\"" + ziel + "\""), Dateiformat.DOCX);
            assertEquals(Teilart.SONSTIGES, n.teilart().orElseThrow(), ziel);
        }
        // ein Textteil mit einem Verweis auf einen anderen Typ
        DateiAbgelehnt kopf = abgelehnt(mitVerweis(docx(), "word/_rels/header1.xml.rels", REL + "header",
                "footer1.xml", false), Dateiformat.DOCX);
        assertEquals(Teilart.SONSTIGES, kopf.teilart().orElseThrow());
    }

    @Test
    void ungueltigeBeziehungsteileSindM7() {
        String r = "word/_rels/document.xml.rels";
        List<byte[]> faelle = List.of(
                tausche(docx(), r, "</Relationships>", "<Relationship Id=\"rId1\" Type=\"" + REL
                        + "hyperlink\" Target=\"x\" TargetMode=\"External\"/></Relationships>"),
                tausche(docx(), r, "</Relationships>", "<Relationship Id=\"a b\" Type=\"" + REL
                        + "hyperlink\" Target=\"x\"/></Relationships>"),
                tausche(docx(), r, "</Relationships>", "<Relationship Id=\"rId50\" Type=\"" + REL
                        + "hyperlink\" Target=\"x\" Extra=\"y\"/></Relationships>"),
                tausche(docx(), r, "</Relationships>", "<Relationship Id=\"rId50\" Type=\"" + REL
                        + "hyperlink\"/></Relationships>"),
                tausche(docx(), r, "</Relationships>", "<Relationship Id=\"rId50\" Type=\"" + REL
                        + "hyperlink\" Target=\"x\" TargetMode=\"Beides\"/></Relationships>"),
                tausche(docx(), r, "</Relationships>", "<!-- versteckt --></Relationships>"),
                tausche(docx(), r, "</Relationships>", "versteckter Text</Relationships>"),
                tausche(docx(), r, "</Relationships>", "<Relationship Id=\"rId50\" Type=\"" + REL
                        + "hyperlink\" Target=\"x\"><Kind/></Relationship></Relationships>"),
                mitVerweis(docx(), "word/_rels/gibtsnicht.xml.rels", REL + "styles", "styles.xml", false),
                mitVerweis(docx(), "word/_rels/header1.xml.rels.rels", REL + "styles", "styles.xml", false),
                mitVerweis(docx(), "andere/header1.xml.rels", REL + "styles", "styles.xml", false));
        for (int i = 0; i < faelle.size(); i++) {
            assertEquals(Ablehnung.UNGUELTIG, abgelehnt(faelle.get(i), Dateiformat.DOCX).grund(), "Fall " + i);
        }
    }

    // ------------------------------------------------------------------ Eigenschaften leeren, Huelle (AK-31, AK-32)

    @Test
    void keineMarkeAusEinerEigenschaftBleibtErhalten_allePruefstandStellenDerEigenschaften() throws DateiAbgelehnt {
        int geprueft = 0;
        for (LeckStellen.Stelle s : LeckStellen.alle()) {
            if (s.erwartung() != LeckStellen.Erwartung.ENTFERNT) {
                continue;
            }
            String marke = LeckStellen.marke(40 + geprueft);
            byte[] datei = s.bau().apply(marke);
            assertTrue(OfficeTestHilfe.enthaelt(entpackt(datei), marke), s.id() + ": die Marke steht vorher darin");
            Officepaket p = laden(datei, format(s.format()));
            byte[] aus = p.schreiben(Map.of());
            assertFalse(OfficeTestHilfe.enthaelt(aus, marke), s.id() + " roh");
            assertFalse(OfficeTestHilfe.enthaelt(entpackt(aus), marke), s.id() + " entpackt");
            geprueft++;
        }
        assertTrue(geprueft >= 20, "Eigenschaftsstellen: " + geprueft);
    }

    /** Alle entpackten Teile hintereinander (fuer die Suche nach einer Marke). */
    private static byte[] entpackt(byte[] archiv) {
        java.io.ByteArrayOutputStream aus = new java.io.ByteArrayOutputStream();
        for (OoxmlBaukasten.Teil t : BoeseArchive.entpacke(archiv)) {
            aus.writeBytes(t.daten());
            aus.write(0);
        }
        return aus.toByteArray();
    }

    @Test
    void alleElfEigenschaftenGleichzeitigMitMarkenInUtf8UndUtf16SindLeer() throws DateiAbgelehnt {
        String[] marken = new String[12];
        for (int i = 0; i < marken.length; i++) {
            marken[i] = "eigenschaft-" + (char) ('a' + i) + "-4c7e@example.org";
        }
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Text").kern("creator", marken[0])
                .kern("lastModifiedBy", marken[1]).kern("title", marken[2]).kern("subject", marken[3])
                .kern("keywords", marken[4]).kern("category", marken[5]).kern("description", marken[6])
                .app("Company", marken[7]).app("Manager", marken[8]).eigene("Projekt", marken[9]).bytes();
        Officepaket p = laden(docx, Dateiformat.DOCX);
        assertEquals(3, p.eigenschaften());
        byte[] aus = p.schreiben(Map.of());
        for (String m : marken) {
            assertFalse(OfficeTestHilfe.enthaelt(aus, m));
            assertFalse(OfficeTestHilfe.enthaelt(entpackt(aus), m));
        }
        for (OoxmlBaukasten.Teil t : BoeseArchive.entpacke(aus)) {
            if (t.name().startsWith("docProps/")) {
                String xml = text(t);
                assertTrue(xml.matches("(?s)<\\?xml[^>]*\\?>\\s*<[A-Za-z:]+ [^>]*/>"), t.name() + ": " + xml);
            }
        }
        assertEquals(Set.of("docProps/core.xml", "docProps/app.xml", "docProps/custom.xml"),
                BoeseArchive.entpacke(aus).stream().map(OoxmlBaukasten.Teil::name)
                        .filter(n -> n.startsWith("docProps/")).collect(java.util.stream.Collectors.toSet()));
        // das Ergebnis ist selbst wieder ein gueltiges Paket
        assertEquals(3, laden(aus, Dateiformat.DOCX).eigenschaften());
    }

    @Test
    void dieHuelleDesNeuenArchivs_namenReihenfolgeZeitKeinKommentarKeineZusatzfelder_zweimalGleich(
            @TempDir Path ordner) throws IOException, DateiAbgelehnt {
        for (byte[] original : List.of(docx(), xlsx(), new OoxmlBaukasten.Docx().absatz("a").tabelle(
                new String[][] {{"x", "y"}}).hyperlink("v", "t", "https://example.org/").kern("creator", "N")
                .bytes())) {
            Dateiformat f = BoeseArchive.entpacke(original).stream().anyMatch(t -> t.name().startsWith("xl/"))
                    ? Dateiformat.XLSX : Dateiformat.DOCX;
            Officepaket p = laden(original, f);
            byte[] eins = p.schreiben(Map.of());
            byte[] zwei = laden(original, f).schreiben(Map.of());
            assertArrayEquals(eins, zwei, "byte-gleich bei gleicher Auswahl");
            Path datei = ordner.resolve("probe" + original.length + ".zip");
            Files.write(datei, eins);
            try (ZipFile z = new ZipFile(datei.toFile())) {
                List<String> namen = Collections.list(z.entries()).stream().map(ZipEntry::getName).toList();
                assertEquals(BoeseArchive.entpacke(original).stream().map(OoxmlBaukasten.Teil::name).toList(), namen,
                        "Reihenfolge und Namen des Originals");
                assertNull(z.getComment());
                for (ZipEntry e : Collections.list(z.entries())) {
                    assertEquals(0, e.getExtra() == null ? 0 : e.getExtra().length);
                    assertNull(e.getComment());
                    assertEquals(LocalDateTime.of(1980, 1, 1, 0, 0), e.getTimeLocal());
                }
            }
        }
    }

    // ------------------------------------------------------------------ Teile bleiben gleich (AK-33)

    @Test
    void unveraenderteTeileSindByteGleichUndLeereEigenschaftenIstDerEinzigeUnterschied() throws DateiAbgelehnt {
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            Dateiformat f = d.docx() ? Dateiformat.DOCX : Dateiformat.XLSX;
            Officepaket p = laden(d.bytes(), f);
            Map<String, byte[]> neu = new HashMap<>();
            for (OoxmlBaukasten.Teil t : BoeseArchive.entpacke(p.schreiben(Map.of()))) {
                neu.put(t.name(), t.daten());
            }
            for (Officepaket.Teil t : p.teile()) {
                if (t.einstufung().rolle().geleert()) {
                    assertFalse(java.util.Arrays.equals(t.daten(), neu.get(t.name())), "geleert: " + t.einstufung()
                            .rolle());
                } else {
                    assertArrayEquals(t.daten(), neu.get(t.name()), "Teil " + t.einstufung().rolle());
                }
            }
        }
    }

    @Test
    void einGeaenderterTeilUnterscheidetSichNurInDenErsetztenStellen() throws DateiAbgelehnt {
        Officepaket p = laden(docx(), Dateiformat.DOCX);
        int teil = teilIndex(p, "word/document.xml");
        int text = textOrdinal(p, "word/document.xml", "Ticket #48213 Berechtigungsfehler");
        byte[] aus = p.schreiben(Map.of(new Segment(teil, text, false), "Ticket [NUMMER_1] Berechtigungsfehler"));
        String neu = inhalt(aus, "word/document.xml");
        assertTrue(neu.contains("Ticket [NUMMER_1] Berechtigungsfehler"));
        assertFalse(neu.contains("#48213"));
        // die Ersetzung im Testcode rueckgaengig gemacht: gleicher Baum wie das Original
        String zurueck = neu.replace("Ticket [NUMMER_1] Berechtigungsfehler", "Ticket #48213 Berechtigungsfehler");
        assertEquals(OfficeTestHilfe.kanon(utf8(inhalt(docx(), "word/document.xml"))), OfficeTestHilfe.kanon(
                utf8(zurueck)));
        // alle anderen Teile gleich
        for (OoxmlBaukasten.Teil t : BoeseArchive.entpacke(docx())) {
            if (!t.name().equals("word/document.xml") && !t.name().startsWith("docProps/")) {
                assertEquals(text(t), inhalt(aus, t.name()), t.name());
            }
        }
        // und das Paket laesst sich wieder laden, die Einheit steht an derselben Stelle
        Officepaket q = laden(aus, Dateiformat.DOCX);
        assertEquals(text, textOrdinal(q, "word/document.xml", "Ticket [NUMMER_1] Berechtigungsfehler"));
    }

    @Test
    void einHyperlinkZielWirdAlsAttributWertErsetzt_dieMarkeVerschwindetAusDemArchiv() throws DateiAbgelehnt {
        byte[] datei = new OoxmlBaukasten.Docx().hyperlink("Quelle: ", "Hilfeseite", "mailto:" + MARKE).bytes();
        Officepaket p = laden(datei, Dateiformat.DOCX);
        String relsName = "word/_rels/document.xml.rels";
        int teil = teilIndex(p, relsName);
        int attr = attributOrdinal(p, relsName, "Target", "mailto:" + MARKE);
        byte[] aus = p.schreiben(Map.of(new Segment(teil, attr, true), "mailto:[EMAIL_1]"));
        assertFalse(OfficeTestHilfe.enthaelt(aus, MARKE));
        assertFalse(OfficeTestHilfe.enthaelt(entpackt(aus), MARKE));
        assertTrue(inhalt(aus, relsName).contains("Target=\"mailto:[EMAIL_1]\""));
        assertTrue(inhalt(aus, relsName).contains("TargetMode=\"External\""));
        laden(aus, Dateiformat.DOCX);
    }

    @Test
    void einAttributWertInEinemSegmentWirdVonXlsxGleichBehandelt() throws DateiAbgelehnt {
        Officepaket p = laden(xlsx(), Dateiformat.XLSX);
        int teil = teilIndex(p, "xl/sharedStrings.xml");
        int text = textOrdinal(p, "xl/sharedStrings.xml", "Ticket #48213");
        byte[] aus = p.schreiben(Map.of(new Segment(teil, text, false), " [X_1] "));
        assertTrue(inhalt(aus, "xl/sharedStrings.xml").contains("<t xml:space=\"preserve\"> [X_1] </t>"),
                inhalt(aus, "xl/sharedStrings.xml"));
        laden(aus, Dateiformat.XLSX);
    }

    // ------------------------------------------------------------------ Fehler beim Schreiben

    @Test
    void segmenteInTeilenOhneErsetzungOderAusserhalbSindM17() throws DateiAbgelehnt {
        Officepaket p = laden(docx(), Dateiformat.DOCX);
        for (String name : List.of("word/styles.xml", "docProps/core.xml", "[Content_Types].xml",
                "word/theme/theme1.xml")) {
            Segment s = new Segment(teilIndex(p, name), 0, false);
            assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(() -> p.schreiben(Map.of(s, "x")))
                    .grund(), name);
        }
        assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(
                () -> p.schreiben(Map.of(new Segment(999, 0, false), "x"))).grund());
        int doc = teilIndex(p, "word/document.xml");
        assertEquals(Ablehnung.NICHT_GESPEICHERT, OfficeTestHilfe.abgelehnt(
                () -> p.schreiben(Map.of(new Segment(doc, 9999, false), "x"))).grund());
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, OfficeTestHilfe.abgelehnt(
                () -> p.schreiben(Map.of(new Segment(doc, 0, false), "a\u0001b"))).grund());
    }

    @Test
    void dieGegenprobeFaengtEinPaketAb_dasNichtMehrLesbarIst() throws DateiAbgelehnt {
        Officepaket p = laden(docx(), Dateiformat.DOCX);
        String rels = "word/_rels/document.xml.rels";
        int attr = attributOrdinal(p, rels, "Target", "styles.xml");
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> p.schreiben(Map.of(new Segment(teilIndex(p, rels), attr,
                true), "gibtsnicht.xml")));
        assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
        OfficeTestHilfe.ohneSpur(e, "gibtsnicht");
    }

    // ------------------------------------------------------------------ Meldungen ohne Marken (D-27, AK-68)

    @Test
    void keineAblehnungTraegtMarkenAusNamenUndInhalt() {
        String marke = "marke-ablehnung-6d2f";
        List<byte[]> faelle = new ArrayList<>();
        faelle.add(mitZusatz(docx(), "word/" + marke + ".xml", utf8("<x>" + marke + "</x>"), "application/vnd.x+xml"));
        faelle.add(mitZusatz(docx(), "word/" + marke + ".bin", utf8(marke), "application/vnd.ms-office.vbaProject"));
        faelle.add(mitTeil(docx(), "word/styles.xml", "<w:" + marke + "><"));
        faelle.add(mitTeil(docx(), "word/styles.xml", "<a xmlns=\"urn:" + marke + "\"/>"));
        faelle.add(mitVerweis(docx(), "word/_rels/document.xml.rels", REL + "image", "file:///" + marke, true));
        faelle.add(mitVerweis(docx(), "word/_rels/document.xml.rels", REL + "styles", marke + ".xml", false));
        faelle.add(tausche(docx(), "[Content_Types].xml", "</Types>", "<Override PartName=\"/" + marke
                + ".xml\" ContentType=\"a/b\"/></Types>"));
        faelle.add(tausche(docx(), "[Content_Types].xml", WP + "document.main+xml", "application/" + marke));
        for (byte[] f : faelle) {
            DateiAbgelehnt e = abgelehnt(f, Dateiformat.DOCX);
            OfficeTestHilfe.ohneSpur(e, marke);
        }
    }

    // ------------------------------------------------------------------ Zufallsdateien und Messung

    @Test
    void alleTextknotenEinerZufallsdateiLassenSichErsetzenDieStrukturBleibtUndDasPaketIstWiederLesbar()
            throws DateiAbgelehnt {
        int geprueft = 0;
        for (Zufallsdateien.Datei d : Zufallsdateien.alle()) {
            Dateiformat f = d.format() == Zufallsdateien.PruefFormat.DOCX ? Dateiformat.DOCX
                    : d.format() == Zufallsdateien.PruefFormat.XLSX ? Dateiformat.XLSX : null;
            if (f == null || d.nr() % 4 != 0) {
                continue;
            }
            Officepaket p = laden(d.bytes(), f);
            Map<Segment, String> neu = new HashMap<>();
            int[] zaehler = {0};
            for (int i = 0; i < p.teile().size(); i++) {
                Officepaket.Teil t = p.teile().get(i);
                if (!t.einstufung().rolle().durchsucht()) {
                    continue;
                }
                int teil = i;
                XmlLeser.lesen(t.daten(), new XmlLeser.Besucher() {
                    @Override
                    public void text(String text, int ordinal) {
                        if (!text.isBlank()) {
                            neu.put(new Segment(teil, ordinal, false), "[T_" + zaehler[0]++ + "]");
                        }
                    }
                });
            }
            assertTrue(zaehler[0] > 0);
            byte[] aus = p.schreiben(neu);
            Officepaket q = laden(aus, f);
            assertEquals(p.teile().size(), q.teile().size());
            int gefunden = 0;
            for (int i = 0; i < q.teile().size(); i++) {
                if (p.teile().get(i).einstufung().rolle().geleert()) {
                    continue;
                }
                int teil = i;
                int[] anzahl = {0, 0};
                XmlLeser.lesen(q.teile().get(i).daten(), new XmlLeser.Besucher() {
                    @Override
                    public void elementStart(String pr, String u, String l, List<XmlLeser.Namensraum> dd,
                            List<XmlLeser.Attribut> a, int tiefe, int nr) {
                        anzahl[0]++;
                    }

                    @Override
                    public void text(String text, int ordinal) {
                        if (neu.containsKey(new Segment(teil, ordinal, false))) {
                            anzahl[1]++;
                            assertEquals(neu.get(new Segment(teil, ordinal, false)), text);
                        }
                    }
                });
                int[] vorher = {0};
                XmlLeser.lesen(p.teile().get(i).daten(), new XmlLeser.Besucher() {
                    @Override
                    public void elementStart(String pr, String u, String l, List<XmlLeser.Namensraum> dd,
                            List<XmlLeser.Attribut> a, int tiefe, int nr) {
                        vorher[0]++;
                    }
                });
                assertEquals(vorher[0], anzahl[0], "gleiche Zahl Elemente");
                gefunden += anzahl[1];
            }
            assertEquals(neu.size(), gefunden);
            geprueft++;
        }
        assertTrue(geprueft >= 40, "Dateien: " + geprueft);
    }

    @Test
    void messungLadenUndSchreibenGrosserDateien() throws DateiAbgelehnt {
        List<String> zeilen = new ArrayList<>();
        for (String id : List.of("einheiten-docx-100000", "einheiten-xlsx-100000", "gesamt-32mib-genau",
                "eintrag-16mib-genau", "eintraege-300")) {
            byte[] datei = grenz(id);
            Dateiformat f = id.contains("xlsx") ? Dateiformat.XLSX : Dateiformat.DOCX;
            long t0 = System.nanoTime();
            Officepaket p = laden(datei, f);
            long t1 = System.nanoTime();
            byte[] aus = p.schreiben(Map.of());
            long t2 = System.nanoTime();
            zeilen.add(id + " Datei " + datei.length + " Byte, Laden " + (t1 - t0) / 1_000_000 + " ms, Schreiben "
                    + "inklusive Gegenprobe " + (t2 - t1) / 1_000_000 + " ms, Ausgabe " + aus.length + " Byte");
            assertTrue((t1 - t0) / 1_000_000 < 60_000, id);
            assertTrue((t2 - t1) / 1_000_000 < 120_000, id);
        }
        de.skillshield.io.DateiTestHilfe.schreibeMessung("t4-laden-schreiben.txt", zeilen);
    }

    // ------------------------------------------------------------------ bekannte Grenzen

    @Test
    void bekannteGrenzeG21_UnicodeNamenUtf16TeileZip64UndVerzeichniseintraegeWerdenAbgelehnt() {
        BoeseArchive.Fall nichtAscii = BoeseArchive.alle().stream().filter(f -> f.id().equals("name-nicht-ascii"))
                .findFirst().orElseThrow();
        assertEquals(Ablehnung.ARCHIVAUFBAU, abgelehnt(nichtAscii.bytes(), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.ARCHIVAUFBAU, abgelehnt(BoeseArchive.alle().stream().filter(f -> f.id().equals("zip64"))
                .findFirst().orElseThrow().bytes(), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.ARCHIVAUFBAU, abgelehnt(BoeseArchive.alle().stream()
                .filter(f -> f.id().equals("name-verzeichnis")).findFirst().orElseThrow().bytes(),
                Dateiformat.DOCX).grund());
        List<OoxmlBaukasten.Teil> t = teile(docx());
        for (int i = 0; i < t.size(); i++) {
            if (t.get(i).name().equals("word/numbering.xml")) {
                t.set(i, new OoxmlBaukasten.Teil(t.get(i).name(), text(t.get(i)).getBytes(StandardCharsets.UTF_16BE)));
            }
        }
        assertEquals(Ablehnung.XML, abgelehnt(OoxmlBaukasten.zip(t), Dateiformat.DOCX).grund());
    }

    @Test
    void bekannteGrenzeG24_NurNamensraeumeDerFestenHerstellerpraefixe() {
        DateiAbgelehnt e = abgelehnt(tausche(docx(), "word/numbering.xml", "<w:numbering ",
                "<w:numbering xmlns:z=\"http://example.org/fremd\" "), Dateiformat.DOCX);
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
    }

    @Test
    void bekannteGrenzeG30_EineAusnahmeFuerEinenFehlendenTeilIstM7() {
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(tausche(docx(), "[Content_Types].xml", "</Types>",
                "<Override PartName=\"/word/fehlt.xml\" ContentType=\"" + WP + "header+xml\"/></Types>"),
                Dateiformat.DOCX).grund());
    }

    @Test
    void bekannteGrenzeG31_KommentareTextUndUnbekannteElementeInDenHuellenteilenSindM7() {
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(tausche(docx(), "[Content_Types].xml", "</Types>",
                "<!-- Hinweis --></Types>"), Dateiformat.DOCX).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(tausche(docx(), "_rels/.rels", "</Relationships>",
                "<?ziel daten?></Relationships>"), Dateiformat.DOCX).grund());
    }

    @Test
    void bekannteGrenzeG32_EinGeaenderterTeilWirdNeuSerialisiert_BaumGleichAberNichtByteGleich()
            throws DateiAbgelehnt {
        Officepaket p = laden(docx(), Dateiformat.DOCX);
        int teil = teilIndex(p, "word/document.xml");
        int text = textOrdinal(p, "word/document.xml", "Ticket #48213 Berechtigungsfehler");
        byte[] aus = p.schreiben(Map.of(new Segment(teil, text, false), "Ticket #48213 Berechtigungsfehler"));
        byte[] vorher = p.teile().get(teil).daten();
        byte[] nachher = BoeseArchive.entpacke(aus).stream().filter(t -> t.name().equals("word/document.xml"))
                .findFirst().orElseThrow().daten();
        assertEquals(OfficeTestHilfe.kanon(vorher), OfficeTestHilfe.kanon(nachher));
        // die Kopfzeile des Teils wird einheitlich neu geschrieben (mit standalone, wenn das Original es angab)
        assertTrue(new String(nachher, StandardCharsets.UTF_8).startsWith(
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<w:document "));
    }

    // ------------------------------------------------------------------ Durchlauf 2: S-1, S-2, A-1

    private static final String THEME_TYP = "application/vnd.openxmlformats-officedocument.theme+xml";
    private static final String KERN_TYP = "application/vnd.openxmlformats-package.core-properties+xml";
    private static final String CT = "[Content_Types].xml";

    /** Aendert den Inhaltstyp einer Ausnahme in {@code [Content_Types].xml}. */
    private static byte[] neuerTyp(byte[] archiv, String teil, String alt, String neu) {
        return tausche(archiv, CT, "PartName=\"/" + teil + "\" ContentType=\"" + alt + "\"",
                "PartName=\"/" + teil + "\" ContentType=\"" + neu + "\"");
    }

    @Test
    void s1_p1_einEigenschaftsVerweisAufEinenTeilMitFremdemInhaltstypIstM7_dieMarkeBleibtDraussen() {
        byte[] datei = new OoxmlBaukasten.Docx().absatz("Text").kern("creator", MARKE).bytes();
        assertTrue(OfficeTestHilfe.enthaelt(entpackt(datei), MARKE));
        DateiAbgelehnt e = abgelehnt(neuerTyp(datei, "docProps/core.xml", KERN_TYP, THEME_TYP), Dateiformat.DOCX);
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        OfficeTestHilfe.ohneSpur(e, MARKE);
    }

    @Test
    void s1_p2_einVerwaisterTeilMitTextIstM7() {
        byte[] datei = mitZusatz(docx(), "word/theme/theme2.xml", utf8("<a:theme xmlns:a=\"http://schemas."
                + "openxmlformats.org/drawingml/2006/main\">" + MARKE + "</a:theme>"), THEME_TYP);
        DateiAbgelehnt e = abgelehnt(datei, Dateiformat.DOCX);
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        OfficeTestHilfe.ohneSpur(e, MARKE);
    }

    @Test
    void s1_p7_einKopfzeilenVerweisAufEinenStilTeilIstM7() {
        byte[] datei = neuerTyp(docx(), "word/header1.xml", WP + "header+xml", WP + "styles+xml");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(datei, Dateiformat.DOCX).grund());
    }

    @Test
    void s1_jederVerweistypMitJedemFalschenInhaltstypDesZielsIstM7() throws DateiAbgelehnt {
        String sp = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
        List<String> wordTypen = List.of(WP + "document.main+xml", WP + "header+xml", WP + "footer+xml",
                WP + "footnotes+xml", WP + "endnotes+xml", WP + "styles+xml", WP + "settings+xml",
                WP + "webSettings+xml", WP + "fontTable+xml", WP + "numbering+xml",
                "application/vnd.ms-word.stylesWithEffects+xml", THEME_TYP, KERN_TYP,
                "application/vnd.openxmlformats-officedocument.extended-properties+xml",
                "application/vnd.openxmlformats-officedocument.custom-properties+xml");
        byte[] wort = new OoxmlBaukasten.Docx().absatz("a").kopfzeile("default", "k").fusszeile("default", "f")
                .fussnote("x", "n").endnote("y", "m").kern("creator", "N").eigene("P", "w").bytes();
        Map<String, String> wortTeile = new java.util.LinkedHashMap<>();
        wortTeile.put("word/styles.xml", WP + "styles+xml");
        wortTeile.put("word/settings.xml", WP + "settings+xml");
        wortTeile.put("word/webSettings.xml", WP + "webSettings+xml");
        wortTeile.put("word/fontTable.xml", WP + "fontTable+xml");
        wortTeile.put("word/numbering.xml", WP + "numbering+xml");
        wortTeile.put("word/theme/theme1.xml", THEME_TYP);
        wortTeile.put("word/header1.xml", WP + "header+xml");
        wortTeile.put("word/footer1.xml", WP + "footer+xml");
        wortTeile.put("word/footnotes.xml", WP + "footnotes+xml");
        wortTeile.put("word/endnotes.xml", WP + "endnotes+xml");
        wortTeile.put("docProps/core.xml", KERN_TYP);
        wortTeile.put("docProps/custom.xml", "application/vnd.openxmlformats-officedocument.custom-properties+xml");
        laden(wort, Dateiformat.DOCX);
        int faelle = 0;
        for (Map.Entry<String, String> t : wortTeile.entrySet()) {
            for (String falsch : wordTypen) {
                if (falsch.equals(t.getValue())) {
                    continue;
                }
                byte[] datei = neuerTyp(wort, t.getKey(), t.getValue(), falsch);
                assertEquals(Ablehnung.UNGUELTIG, abgelehnt(datei, Dateiformat.DOCX).grund(),
                        t.getKey() + " als " + falsch);
                faelle++;
            }
        }
        List<String> excelTypen = List.of(sp + "sheet.main+xml", sp + "worksheet+xml", sp + "sharedStrings+xml",
                sp + "styles+xml", THEME_TYP, KERN_TYP,
                "application/vnd.openxmlformats-officedocument.extended-properties+xml");
        byte[] excel = xlsx();
        Map<String, String> excelTeile = new java.util.LinkedHashMap<>();
        excelTeile.put("xl/worksheets/sheet1.xml", sp + "worksheet+xml");
        excelTeile.put("xl/sharedStrings.xml", sp + "sharedStrings+xml");
        excelTeile.put("xl/styles.xml", sp + "styles+xml");
        excelTeile.put("xl/theme/theme1.xml", THEME_TYP);
        excelTeile.put("docProps/core.xml", KERN_TYP);
        excelTeile.put("docProps/app.xml", "application/vnd.openxmlformats-officedocument.extended-properties+xml");
        for (Map.Entry<String, String> t : excelTeile.entrySet()) {
            for (String falsch : excelTypen) {
                if (falsch.equals(t.getValue())) {
                    continue;
                }
                assertEquals(Ablehnung.UNGUELTIG, abgelehnt(neuerTyp(excel, t.getKey(), t.getValue(), falsch),
                        Dateiformat.XLSX).grund(), t.getKey() + " als " + falsch);
                faelle++;
            }
        }
        assertTrue(faelle > 150, "Faelle: " + faelle);
    }

    @Test
    void s1_verweisAufDenHauptteilMitFalschemTypUndInnereHyperlinksSindM7() {
        // officeDocument zeigt auf einen Teil mit dem Typ der Kopfzeile
        byte[] datei = tausche(docx(), "_rels/.rels", "Target=\"word/document.xml\"", "Target=\"word/header1.xml\"");
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(datei, Dateiformat.DOCX).grund());
        // ein innerer Hyperlink-Verweis gibt es nicht
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(tausche(docx(), "word/_rels/document.xml.rels",
                "Type=\"" + REL + "styles\"", "Type=\"" + REL + "hyperlink\""), Dateiformat.DOCX).grund());
    }

    @Test
    void s1_geleertWirdAuchWasUeberEinenEigenschaftsVerweisErreichtWird() throws DateiAbgelehnt {
        byte[] datei = new OoxmlBaukasten.Docx().absatz("Text").kern("creator", MARKE).app("Company", MARKE + "2")
                .eigene("P", MARKE + "3").bytes();
        Officepaket p = laden(datei, Dateiformat.DOCX);
        byte[] aus = p.schreiben(Map.of());
        for (String m : List.of(MARKE, MARKE + "2", MARKE + "3")) {
            assertFalse(OfficeTestHilfe.enthaelt(entpackt(aus), m));
        }
        assertEquals(3, p.eigenschaften());
    }

    @Test
    void s2_p3_einTeilnameMitMarkeIstM13SonstigesOhneMarkeInDerAusnahme() {
        String name = "word/marke-paket-3d9e.xml";
        List<OoxmlBaukasten.Teil> t = teile(docx());
        t.add(new OoxmlBaukasten.Teil(name, utf8("<w:hdr xmlns:w=\"" + OoxmlBaukasten.W + "\"/>")));
        byte[] datei = tausche(OoxmlBaukasten.zip(t), CT, "</Types>", "<Override PartName=\"/" + name
                + "\" ContentType=\"" + WP + "header+xml\"/></Types>");
        datei = mitVerweis(datei, "word/_rels/document.xml.rels", REL + "header", "marke-paket-3d9e.xml", false);
        DateiAbgelehnt e = abgelehnt(datei, Dateiformat.DOCX);
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow());
        OfficeTestHilfe.ohneSpur(e, "marke-paket");
    }

    @Test
    void s2_p4_eineVerweisIdMitMarkeIstM13Sonstiges() {
        for (String id : List.of("QQmarke", "rIdA", "rId", "rId1234567", "rid1", "rId-1")) {
            DateiAbgelehnt e = abgelehnt(tausche(docx(), "_rels/.rels", "Id=\"rId1\"", "Id=\"" + id + "\""),
                    Dateiformat.DOCX);
            assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), id);
            assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow(), id);
            OfficeTestHilfe.ohneSpur(e, "QQmarke");
        }
    }

    @Test
    void bekannteGrenzeG33_UnuebelicheTeilnamenIdsEndungenUndZieleWerdenAbgelehnt() {
        // Teilnamen
        for (String name : List.of("word/header1234567.xml", "word/headerA.xml", "word/mein-kopf.xml",
                "word/footer.xml", "word/theme/theme.xml", "word/Dokument.xml", "docProps/thumbnail.xml")) {
            List<OoxmlBaukasten.Teil> t = teile(docx());
            t.add(new OoxmlBaukasten.Teil(name, utf8("<w:hdr xmlns:w=\"" + OoxmlBaukasten.W + "\"/>")));
            byte[] datei = tausche(OoxmlBaukasten.zip(t), CT, "</Types>", "<Override PartName=\"/" + name
                    + "\" ContentType=\"" + WP + "header+xml\"/></Types>");
            DateiAbgelehnt e = abgelehnt(datei, Dateiformat.DOCX);
            assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), name);
            assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow(), name);
        }
        // Standard-Endungen: nur rels und xml mit ihrem festen Typ
        for (String zusatz : List.of("<Default Extension=\"bmp\" ContentType=\"image/bmp\"/>",
                "<Default Extension=\"qqmarke\" ContentType=\"a/b\"/>")) {
            DateiAbgelehnt e = abgelehnt(tausche(docx(), CT, "</Types>", zusatz + "</Types>"), Dateiformat.DOCX);
            assertEquals(Teilart.SONSTIGES, e.teilart().orElseThrow(), zusatz);
        }
        DateiAbgelehnt festerTyp = abgelehnt(tausche(docx(), CT, "ContentType=\"application/xml\"",
                "ContentType=\"application/qqmarke\""), Dateiformat.DOCX);
        assertEquals(Teilart.SONSTIGES, festerTyp.teilart().orElseThrow());
        OfficeTestHilfe.ohneSpur(festerTyp, "qqmarke");
    }

    @Test
    void a1_einePrueffolgeMitMakroTeilMeldetM9AuchWennDieInhaltstypenSonstUnstimmigSind() {
        byte[] vba = mitZusatz(docx(), "word/vbaProject.bin", new byte[] {1, 2},
                "application/vnd.ms-office.vbaProject");
        byte[] mitFehlendemTeil = tausche(vba, CT, "</Types>", "<Override PartName=\"/word/gibtsnicht.xml\" "
                + "ContentType=\"" + WP + "header+xml\"/></Types>");
        assertEquals(Ablehnung.MAKROS, abgelehnt(mitFehlendemTeil, Dateiformat.DOCX).grund());
        byte[] mitFremdenEndung = tausche(vba, CT, "</Types>", "<Default Extension=\"bmp\" ContentType=\"image/bmp\"/>"
                + "</Types>");
        assertEquals(Ablehnung.MAKROS, abgelehnt(mitFremdenEndung, Dateiformat.DOCX).grund());
        // ohne Makro bleibt es bei M-7 bzw. M-13
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(tausche(docx(), CT, "</Types>", "<Override PartName=\""
                + "/word/gibtsnicht.xml\" ContentType=\"" + WP + "header+xml\"/></Types>"), Dateiformat.DOCX)
                .grund());
    }

    @Test
    void kanonischeZielschreibweise() {
        assertTrue(Officepaket.zielKanonisch("word/", "styles.xml", "word/styles.xml"));
        assertTrue(Officepaket.zielKanonisch("word/", "theme/theme1.xml", "word/theme/theme1.xml"));
        assertTrue(Officepaket.zielKanonisch("word/", "../docProps/core.xml", "docProps/core.xml"));
        assertTrue(Officepaket.zielKanonisch("word/theme/", "../../docProps/core.xml", "docProps/core.xml"));
        assertTrue(Officepaket.zielKanonisch("", "word/document.xml", "word/document.xml"));
        assertTrue(Officepaket.zielKanonisch("word/", "/word/styles.xml", "word/styles.xml"));
        for (String schlecht : List.of("./styles.xml", "x/../styles.xml", "styles.xml/.",
                "word/styles.xml", "../../word/styles.xml", "", "//word/styles.xml")) {
            assertFalse(Officepaket.zielKanonisch("word/", schlecht, "word/styles.xml"), schlecht);
        }
    }

    // ------------------------------------------------------------------ Hilfsfunktionen des Pakets

    @Test
    void quellteilVonBeziehungsteilen() {
        assertEquals("word/document.xml", Officepaket.quellteilVon("word/_rels/document.xml.rels"));
        assertEquals("document.xml", Officepaket.quellteilVon("_rels/document.xml.rels"));
        assertEquals("a/b/c.xml", Officepaket.quellteilVon("a/b/_rels/c.xml.rels"));
        assertEquals("word/document.xml", Officepaket.quellteilVon("word/_RELS/document.xml.RELS"));
        for (String schlecht : List.of("word/document.xml.rels", "andere/document.xml.rels", "_rels/.rels",
                "word/_rels/.rels", "word/_rels/x.xml", ".rels", "_rels")) {
            assertNull(Officepaket.quellteilVon(schlecht), schlecht);
        }
    }

    @Test
    void zieleWerdenGegenDasVerzeichnisDerQuelleAufgeloest() {
        assertEquals("word/styles.xml", Officepaket.aufloesen("word/", "styles.xml"));
        assertEquals("word/theme/theme1.xml", Officepaket.aufloesen("word/", "theme/theme1.xml"));
        assertEquals("word/media/a.png", Officepaket.aufloesen("word/x/", "../media/a.png"));
        assertEquals("word/styles.xml", Officepaket.aufloesen("word/", "./styles.xml"));
        assertEquals("word/document.xml", Officepaket.aufloesen("", "word/document.xml"));
        assertEquals("word/styles.xml", Officepaket.aufloesen("andere/", "/word/styles.xml"));
        for (String schlecht : List.of("../x", "a//b", "", "/", "..", ".")) {
            assertNull(Officepaket.aufloesen("", schlecht), schlecht);
        }
        assertNull(Officepaket.aufloesen("a/", "../../x"));
    }
}
