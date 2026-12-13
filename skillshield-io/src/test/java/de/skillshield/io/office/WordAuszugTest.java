package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Zufallsdateien;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Zerlegung einer {@code .docx} in Einheiten (datei-import-stufe1 T-5; AK-37, AK-38, AK-36, AK-6 im io-Teil):
 * Reihenfolge, Felder, Trennstellen, leere Einheiten, Ersetzbarkeit, Grenzen. Der Text wird zusaetzlich unabhaengig mit
 * dem JDK-DOM gelesen. Alle Daten sind erfunden.
 */
class WordAuszugTest {

    private static String w(String... zeilen) {
        return String.join("\n", zeilen);
    }

    // ------------------------------------------------------------------ AK-37 Reihenfolge und Einheiten

    @Test
    void dieReihenfolgeIstHaupttextKopfFussFussnotenEndnotenDannHyperlinkZiele() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Haupttext eins").kopfzeile("default", "Kopf")
                .fusszeile("default", "Fuss").fussnote("Absatz zwei", "Notiz").endnote("Absatz drei", "Endnotiz")
                .hyperlink("Quelle: ", "Hilfe", "https://example.org/hilfe").bytes();

        assertEquals(w("Haupttext eins", "Absatz zwei", "Absatz drei", "Quelle: Hilfe", "Kopf", "Fuss", " Notiz",
                " Endnotiz", "https://example.org/hilfe"), WordTestHilfe.text(docx));
    }

    @Test
    void dieKopfUndFusszeilenJeArtKommenNachTeilnameAufsteigend() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Text").kopfzeile("first", "Kopf erste")
                .kopfzeile("even", "Kopf gerade").kopfzeile("default", "Kopf normal").fusszeile("default", "Fuss")
                .bytes();

        // header1 (first), header2 (even), header3 (default): Reihenfolge der Teilnamen
        assertEquals(List.of("Text", "Kopf erste", "Kopf gerade", "Kopf normal", "Fuss"), WordTestHilfe.zeilen(docx));
    }

    @Test
    void jedeTabellenzelleIstEineEinheit() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().tabelle(new String[][] {{"Melder", "Schmidt"}, {"Status", "offen"}})
                .bytes();

        assertEquals(List.of("Melder", "Schmidt", "Status", "offen"), WordTestHilfe.zeilen(docx));
    }

    @Test
    void leereAbsaetzeUndLeereLaeufeWerdenNichtAufgefuehrt_einLeerzeichenAbsatzSchon() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("eins").absatzXml("").absatz("").absatz(" ").absatz("zwei")
                .bytes();

        assertEquals(List.of("eins", " ", "zwei"), WordTestHilfe.zeilen(docx));
        assertEquals(3, WordTestHilfe.auszug(docx).einheiten().size());
    }

    @Test
    void mehrereLaeufeEinesAbsatzesSindEineEinheit() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzLaeufe("max.muster", "@example", ".org").bytes();

        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals(List.of("max.muster@example.org"), WordTestHilfe.zeilen(docx));
        assertEquals(3, a.einheiten().get(0).segmente().size());
    }

    @Test
    void inhaltssteuerelementUndLesezeichenAbsatzSindEinheiten() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().inhaltssteuerelement("Eingabe", "Kennung", "Titel")
                .lesezeichen("Abschnitt", "Text im Lesezeichen").bytes();

        assertEquals(List.of("Eingabe", "Text im Lesezeichen"), WordTestHilfe.zeilen(docx));
    }

    // ------------------------------------------------------------------ Felder (AK-37, AK-41)

    @Test
    void dieAnweisungEinesFeldesIstEineEigeneEinheitHinterDemAbsatz() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().feld("Serienfeld: ", "MERGEFIELD Name", "Feld")
                .absatz("danach").bytes();

        assertEquals(List.of("Serienfeld: Feld", " MERGEFIELD Name ", "danach"), WordTestHilfe.zeilen(docx));
    }

    @Test
    void dieAnweisungEinesEinfachenFeldesIstEineEigeneEinheit() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().feldEinfach("DATE \\@ \"d.M.yyyy\"", "11.12.2026").bytes();

        assertEquals(List.of("11.12.2026", " DATE \\@ \"d.M.yyyy\" "), WordTestHilfe.zeilen(docx));
    }

    @Test
    void eineSeitenzahlInDerFusszeileIstZulaessig() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Text").fusszeileMitSeitenzahl("default", "Seite ").bytes();

        assertEquals(List.of("Text", "Seite 1", " PAGE "), WordTestHilfe.zeilen(docx));
    }

    @Test
    void eineAnweisungInMehrerenAnweisungsteilenIstEineEinheit() throws Exception {
        String xml = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText>MERGE</w:instrText></w:r>"
                + "<w:r><w:instrText>FIELD Wert</w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/>"
                + "</w:r><w:r><w:t>sichtbar</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(xml).bytes();

        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals(List.of("sichtbar", "MERGEFIELD Wert"), List.of(a.text().split("\n")));
        assertEquals(2, a.einheiten().get(1).segmente().size());
    }

    @Test
    void einFeldOhneEndeVerliertKeineAnweisung() throws Exception {
        String xml = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText>AUTHOR Wert</w:instrText>"
                + "</w:r>";
        byte[] docx = new OoxmlBaukasten.Docx().absatz("vorne").absatzXml(xml).bytes();

        assertEquals(List.of("vorne", "AUTHOR Wert"), WordTestHilfe.zeilen(docx));
    }

    @Test
    void verschachtelteFelderHabenJedesIhreAnweisung() throws Exception {
        String xml = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> IF </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> PAGE </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>1</w:t></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r><w:r><w:instrText> = 1 </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>ja</w:t></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(xml).bytes();

        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals(" PAGE ", a.einheiten().get(1).text());
        assertEquals(" IF  = 1 ", a.einheiten().get(2).text());
    }

    // ------------------------------------------------------------------ AK-38 Trennstellen

    @Test
    void tabulatorUmbruchBindestrichUndSymbolSindTrennstellen() throws Exception {
        String xml = OoxmlBaukasten.Docx.lauf("eins", "") + "<w:r><w:tab/></w:r><w:r><w:br/></w:r>"
                + "<w:r><w:cr/></w:r><w:r><w:noBreakHyphen/></w:r><w:r><w:softHyphen/></w:r><w:r><w:sym "
                + "w:font=\"Symbol\" w:char=\"F0B7\"/></w:r><w:r><w:ptab w:relativeTo=\"margin\" "
                + "w:alignment=\"left\" w:leader=\"none\"/></w:r>" + OoxmlBaukasten.Docx.lauf("zwei", "");
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(xml).bytes();

        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals("eins\t\u000B\u000B‑­￼\tzwei", a.text());
        // eine Fundstelle, die eine Trennstelle beruehrt, ist nicht ersetzbar
        assertFalse(a.ersetzbar(2, 6));
        assertFalse(a.ersetzbar(4, 5));
        assertFalse(a.ersetzbar(0, a.text().length()));
        assertTrue(a.ersetzbar(0, 4));
        assertTrue(a.ersetzbar(a.text().length() - 4, a.text().length()));
    }

    @Test
    void einTabulatorstoppInDenAbsatzeigenschaftenIstKeineTrennstelle() throws Exception {
        String xml = "<w:pPr><w:tabs><w:tab w:val=\"left\" w:pos=\"720\"/></w:tabs></w:pPr>"
                + OoxmlBaukasten.Docx.lauf("ohne Trennstelle", "");
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(xml).bytes();

        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals("ohne Trennstelle", a.text());
        assertTrue(a.ersetzbar(0, a.text().length()));
    }

    @Test
    void einTabulatorAlsZeichenInWtIstGewoehnlicherText() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("a\tb").bytes();

        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals("a\tb", a.text());
        assertTrue(a.ersetzbar(0, 3));
    }

    @Test
    void einTextknotenMitZeilenumbruchIstKeinSegmentSondernRest() throws Exception {
        String xml = "<w:r><w:t xml:space=\"preserve\">oben&#10;unten</w:t></w:r>" + OoxmlBaukasten.Docx.lauf("ok",
                "");
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(xml).bytes();

        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals("ok", a.text());
        assertTrue(a.resttexte().contains("oben\nunten"));
    }

    // ------------------------------------------------------------------ Gesamttext, Grenzen der Einheiten (AK-36)

    @Test
    void ersetzbarGiltNurInnerhalbEinerEinheit_ueberEinheitsgrenzeSagtUeberZeilenumbruch() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("eins").absatz("zwei").absatz("drei").bytes();

        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals("eins\nzwei\ndrei", a.text());
        assertTrue(a.ersetzbar(5, 9));
        assertFalse(a.ersetzbar(3, 6));
        // Erweitert durch datei-import-stufe1 T-7: die Abfrage liegt jetzt in GrenzenHilfe
        assertTrue(GrenzenHilfe.ueberEinheitsgrenze(a.text(), 3, 6));
        assertFalse(GrenzenHilfe.ueberEinheitsgrenze(a.text(), 5, 9));
        assertTrue(GrenzenHilfe.ueberEinheitsgrenze(a.text(), 4, 5), "der Zeilenumbruch selbst");
        assertFalse(a.ersetzbar(4, 5));
        assertFalse(a.ersetzbar(0, 0));
        assertFalse(a.ersetzbar(-1, 3));
        assertFalse(a.ersetzbar(10, 100));
    }

    @Test
    void jedeEinheitEnthaeltNieEinenZeilenumbruchUndDieAnfaengeStimmen() throws Exception {
        for (Zufallsdateien.Datei d : zufallsDocx(20)) {
            Auszug a = WordTestHilfe.auszug(d.bytes());
            String gesamt = a.text();
            int pos = 0;
            for (int i = 0; i < a.einheiten().size(); i++) {
                String e = a.einheiten().get(i).text();
                assertFalse(e.isEmpty() || e.indexOf('\n') >= 0, d.toString());
                assertEquals(pos, GrenzenHilfe.einheitAnfang(a, i), d.toString()); // T-7: Hilfe im Test
                assertEquals(e, gesamt.substring(pos, pos + e.length()), d.toString());
                pos += e.length() + 1;
            }
        }
    }

    @Test
    void dieEinheitenDerZufallsdateienSindDieErwartetenAbsatztexte() throws Exception {
        for (Zufallsdateien.Datei d : zufallsDocx(Zufallsdateien.JE_FORMAT)) {
            assertEquals(String.join("\n", nichtLeer(d.einheiten())), WordTestHilfe.text(d.bytes()), d.toString());
        }
    }

    @Test
    void derTextStimmtMitDemUnabhaengigenLeserDesJdkUeberein() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Ticket #48213").kopfzeile("default", "Kopf")
                .fusszeile("default", "Fuss").tabelle(new String[][] {{"a", "b"}}).fussnote("mit Notiz", "Notiz")
                .hyperlink("Quelle: ", "Hilfe", "https://example.org/x").absatzLaeufe("eins ", "zwei", " drei")
                .bytes();

        assertEquals(WordTestHilfe.textOhneFelder(docx), WordTestHilfe.text(docx));
    }

    private static List<Zufallsdateien.Datei> zufallsDocx(int anzahl) {
        List<Zufallsdateien.Datei> liste = new ArrayList<>();
        for (int i = 0; i < anzahl; i++) {
            liste.add(Zufallsdateien.erzeuge(Zufallsdateien.PruefFormat.DOCX, i));
        }
        return liste;
    }

    private static List<String> nichtLeer(List<String> einheiten) {
        return einheiten.stream().filter(e -> !e.isEmpty()).toList();
    }

    // ------------------------------------------------------------------ Grenzen (D-5)

    private static byte[] mitAbsaetzen(int anzahl, String text) {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < anzahl; i++) {
            body.append("<w:p><w:r><w:t>").append(text).append("</w:t></w:r></w:p>");
        }
        return minimal(body.toString());
    }

    /** Das kleinste gueltige Paket mit dem gegebenen Inhalt des Haupttextes. */
    static byte[] minimal(String koerper) {
        String kopf = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
        return OoxmlBaukasten.ausPaaren("[Content_Types].xml", kopf + "<Types xmlns=\"http://schemas.openxmlformats"
                + ".org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd."
                + "openxmlformats-package.relationships+xml\"/><Override PartName=\"/word/document.xml\" "
                + "ContentType=\"" + OoxmlBaukasten.CT_DOCX + "\"/></Types>", "_rels/.rels", kopf
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"" + OoxmlBaukasten.REL + "officeDocument\" "
                + "Target=\"word/document.xml\"/></Relationships>", "word/document.xml", kopf + "<w:document "
                + "xmlns:w=\"" + OoxmlBaukasten.W + "\"><w:body>" + koerper + "</w:body></w:document>");
    }

    @Test
    void hunderttausendEinheitenSindErlaubt_eineMehrIstM10() throws Exception {
        assertEquals(Auszug.MAX_EINHEITEN, WordTestHilfe.auszug(mitAbsaetzen(Auszug.MAX_EINHEITEN, "x"))
                .einheiten().size());

        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(mitAbsaetzen(
                Auszug.MAX_EINHEITEN + 1, "x")));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
    }

    @Test
    void eineMillionZeichenSindErlaubt_eineMehrIstM5() throws Exception {
        String text = "a".repeat(Auszug.MAX_ZEICHEN);
        assertEquals(Auszug.MAX_ZEICHEN, WordTestHilfe.text(mitAbsaetzen(1, text)).length());

        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(mitAbsaetzen(1, text + "a")));
        assertEquals(Ablehnung.ZU_LANG, e.grund());
    }

    @Test
    void dieTrennerZaehlenZumGesamttext() throws Exception {
        String haelfte = "a".repeat(Auszug.MAX_ZEICHEN / 2);
        // zwei Einheiten: 2 * 500000 + 1 Trenner = 1000001 Zeichen
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(mitAbsaetzen(2, haelfte)));
        assertEquals(Ablehnung.ZU_LANG, e.grund());
        // 499999 + 1 Trenner + 500000 = 1000000: an der Grenze
        byte[] anDerGrenze = minimal("<w:p><w:r><w:t>" + haelfte.substring(1) + "</w:t></w:r></w:p><w:p><w:r><w:t>"
                + haelfte + "</w:t></w:r></w:p>");
        assertEquals(Auszug.MAX_ZEICHEN, WordTestHilfe.text(anDerGrenze).length());
    }

    @Test
    void ohneNichtLeereEinheitIstM3() {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(mitAbsaetzen(3, "")));
        assertEquals(Ablehnung.KEIN_TEXT, e.grund());
    }

    @Test
    void dieGrenzenStimmenMitDerFassadeUeberein() {
        assertEquals(de.skillshield.io.Dateien.MAX_ZEICHEN, Auszug.MAX_ZEICHEN);
        assertEquals(Dateiformat.DOCX, Dateiformat.ausDateiname("a.docx").orElseThrow());
    }
}
