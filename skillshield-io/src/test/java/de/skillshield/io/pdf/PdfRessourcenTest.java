package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Lesedifferenzen bei Ressourcen und Zeichenzuordnung (datei-import-pdf T-4b, Durchlauf 2, Grundsatz N-18: wo die
 * Bibliothek anders liest als die eigene Fuehrung, wird mit M-7 abgelehnt). Je Regel eine abgelehnte Fassung und eine
 * gueltige Gegenprobe: (a) ein innerer Knoten des Seitenbaums ohne {@code /Type /Pages} (die Bibliothek erbt dann
 * nichts); (b) {@code /Resources} an Seite oder Knoten, das kein Woerterbuch ist (die Bibliothek nimmt leere
 * Ressourcen); (c) dasselbe an einem Formular; (d) ein {@code /ToUnicode} einer Type0-Schrift, das kein Strom ist
 * (die Bibliothek wuerde raten); (e) eine Zeichenprozedur einer Type3-Schrift mit eigenem {@code /Resources}. Alle
 * Dateien baut {@link PdfBaukasten}; der Pruefstand bleibt unberuehrt.
 */
class PdfRessourcenTest {

    private static final String RES = "/Resources << /Font << /F1 3 0 R /F2 7 0 R >> >>";

    private static byte[] ersetze(byte[] b, String alt, String neu) {
        assertEquals(alt.length(), neu.length(), "gleiche Laenge, damit die Querverweise stimmen");
        return BoesePdfs.ersetzeErste(b, alt, neu);
    }

    private static String aufLaenge(String s, int laenge) {
        return s + " ".repeat(laenge - s.length());
    }

    // ---------------------------------------------------------------------------------------------- (a)

    @Test
    void a_einInnererKnotenOhneTypePages_istM7_dieGueltigeFassungWirdGelesen() {
        byte[] gut = BoesePdfs.gut(marke(460));
        assertEquals(1, geladen(gut, 10, "Gegenprobe").seiten());
        sollwert("M-7", lauf(ersetze(gut, "/Type /Pages", "/Type /Pagez"), 10, "Wurzel ohne Pages"), "Wurzel");
        byte[] zwei = BoesePdfs.seitenbaumTiefe(marke(461), 2);
        assertEquals(1, geladen(zwei, 10, "Tiefe 2").seiten());
        String t = BoesePdfs.text(zwei);
        int zweites = t.indexOf("/Type /Pages", t.indexOf("/Type /Pages") + 1);
        assertTrue(zweites > 0, "der Baum hat einen zweiten inneren Knoten");
        byte[] boese = (t.substring(0, zweites) + "/Type /Pagez" + t.substring(zweites + "/Type /Pages".length()))
                .getBytes(StandardCharsets.ISO_8859_1);
        sollwert("M-7", lauf(boese, 10, "Zwischenknoten ohne Pages"), "Zwischenknoten");
    }

    // ---------------------------------------------------------------------------------------------- (b)

    @Test
    void b_resourcesAnDerSeiteDasKeinWoerterbuchIst_istM7() {
        byte[] gut = BoesePdfs.gut(marke(462));
        for (String wert : new String[] {"/Resources 0", "/Resources []", "/Resources null", "/Resources /Name"}) {
            byte[] boese = ersetze(gut, RES, aufLaenge(wert, RES.length()));
            sollwert("M-7", lauf(boese, 10, wert), wert);
        }
    }

    @Test
    void b_resourcesAmKnotenDasKeinWoerterbuchIst_istM7_geerbteWoerterbuecherWerdenGelesen() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(463));
        byte[] boese = k.seitenCount("1 /Resources 0").bytes();
        sollwert("M-7", lauf(boese, 10, "Knoten mit 0"), "Knoten mit 0");
        // Gegenprobe: die Seite erbt gueltige Ressourcen von der Wurzel mit /Type /Pages
        PdfBaukasten g = BoesePdfs.einSeite(marke(464));
        byte[] mitWurzel = g.seitenCount("1 " + RES).bytes();
        byte[] geerbt = ersetze(mitWurzel, RES + " /Contents", RES.replace("/Resources", "/Resourcez") + " /Contents");
        PdfDatei.Ergebnis r = geladen(geerbt, 10, "geerbt");
        assertEquals("Marke " + marke(464), r.text());
    }

    // ---------------------------------------------------------------------------------------------- (c)

    private static byte[] formular(int nr, String resources) {
        PdfBaukasten k = BoesePdfs.einSeite(marke(nr));
        byte[] inhalt = "BT /F1 12 Tf 50 600 Td (Im Formular) Tj ET".getBytes(StandardCharsets.ISO_8859_1);
        int f = k.strom("/Type /XObject /Subtype /Form /BBox [0 0 600 800] " + resources, inhalt, false);
        k.seite(1).xobjekt("Fm1", f).roh("/Fm1 Do");
        return k.bytes();
    }

    @Test
    void c_resourcesAmFormularDasKeinWoerterbuchIst_istM7_einFormularOhneResourcesErbtVonDerSeite() {
        PdfDatei.Ergebnis r = geladen(formular(465, ""), 10, "ohne Resources");
        assertTrue(r.text().contains("Im Formular"), "das Formular erbt die Schrift der Seite");
        for (String wert : new String[] {"/Resources 0", "/Resources []", "/Resources null", "/Resources /Name"}) {
            sollwert("M-7", lauf(formular(466, wert), 10, wert), wert);
        }
        PdfBaukasten k = BoesePdfs.einSeite(marke(467));
        byte[] inhalt = "BT /F1 12 Tf 50 600 Td (Im Formular) Tj ET".getBytes(StandardCharsets.ISO_8859_1);
        int f = k.strom("/Type /XObject /Subtype /Form /BBox [0 0 600 800] /Resources << /Font << /F1 "
                + k.helvetica() + " 0 R >> >>", inhalt, false);
        k.seite(1).xobjekt("Fm1", f).roh("/Fm1 Do");
        assertTrue(geladen(k.bytes(), 10, "eigene").text().contains("Im Formular"), "eigene Ressourcen");
    }

    // ---------------------------------------------------------------------------------------------- (d)

    private static byte[] type0MitToUnicode(int nr, String toUnicode) {
        PdfBaukasten k = BoesePdfs.einSeite(marke(nr));
        String kind = "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /Probe /CIDSystemInfo << /Registry (Adobe) "
                + "/Ordering (Identity) /Supplement 0 >> /DW 600 >>";
        int f = k.objekt("<< /Type /Font /Subtype /Type0 /BaseFont /Probe /Encoding /Identity-H /ToUnicode "
                + toUnicode + " /DescendantFonts [" + kind + "] >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k.bytes();
    }

    @Test
    void d_toUnicodeEinerType0SchriftDasKeinStromIst_istM7() {
        for (String wert : new String[] {"/Identity-H", "<< >>", "[ ]", "7", "(abc)"}) {
            sollwert("M-7", lauf(type0MitToUnicode(468, wert), 10, wert), wert);
        }
        assertEquals(1, geladen(type0Strom(469), 10, "Gegenprobe: ToUnicode als Strom").seiten());
    }

    private static byte[] type0Strom(int nr) {
        PdfBaukasten k = BoesePdfs.einSeite(marke(nr));
        int s = k.strom("", "/CIDInit /ProcSet findresource begin end".getBytes(StandardCharsets.ISO_8859_1), false);
        String kind = "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /Probe /CIDSystemInfo << /Registry (Adobe) "
                + "/Ordering (Identity) /Supplement 0 >> /DW 600 >>";
        int f = k.objekt("<< /Type /Font /Subtype /Type0 /BaseFont /Probe /Encoding /Identity-H /ToUnicode " + s
                + " 0 R /DescendantFonts [" + kind + "] >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        return k.bytes();
    }

    // ---------------------------------------------------------------------------------------------- (e)

    private static byte[] type3(int nr, String prozedurZusatz) {
        PdfBaukasten k = BoesePdfs.einSeite(marke(nr));
        int p = k.strom(prozedurZusatz, "100 0 0 0 10 10 d1 0 0 10 10 re f".getBytes(StandardCharsets.ISO_8859_1),
                false);
        int f = k.objekt("<< /Type /Font /Subtype /Type3 /FontBBox [0 0 10 10] /FontMatrix [0.1 0 0 0.1 0 0] "
                + "/CharProcs << /a " + p + " 0 R >> /Encoding << /Type /Encoding /Differences [97 /a] >> "
                + "/FirstChar 97 /LastChar 97 /Widths [10] >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        k.seite(1).roh("BT /F9 12 Tf 50 600 Td (a) Tj ET");
        return k.bytes();
    }

    @Test
    void e_eineZeichenprozedurMitEigenenResources_istM7_ohneSieWirdGelesen() {
        assertEquals(1, geladen(type3(470, ""), 10, "ohne Resources").seiten());
        sollwert("M-7", lauf(type3(471, "/Resources << >>"), 10, "mit Resources"), "mit Resources");
        sollwert("M-7", lauf(type3(472, "/Resources 0"), 10, "Resources 0"), "Resources 0");
    }
}
