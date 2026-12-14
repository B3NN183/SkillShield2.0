package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen G-79 bis G-82 und G-86 (datei-import-pdf Plan Kap. 16, N-2, N-17): je ein Test, der die Grenze als
 * Absicht festhaelt. In jedem Fall ist die Datei <i>sonst lesbar</i> (die Kontrolle liest den Text mit der Bibliothek
 * selbst, nur eigene Dateien dieser Klasse, kein Pruefstand) und wird trotzdem abgelehnt. Das ist gewollt: im Zweifel
 * ablehnen (Schutz vor Differenzen und Schleifen), mit dem Weg "neu erzeugen". G-83 bis G-85 folgen mit Teil b.
 */
class PdfBekannteGrenzenTest {

    private static final String MARKE = marke(440);

    private static String kontrolle(byte[] datei) throws IOException {
        return PdfMessHilfe.text(datei);
    }

    @Test
    void bekannteGrenzeG79_seitenUeber14400EinheitenWerdenAbgelehnt_obwohlLesbar() throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().groesse(14_401, 200).zeile(50, 100, 12, "Marke " + MARKE);
        byte[] datei = k.bytes();
        assertTrue(kontrolle(datei).contains(MARKE), "die Bibliothek liest die Datei");
        sollwert("M-10", lauf(datei, 30, "G-79"), "G-79");
    }

    @Test
    void bekannteGrenzeG80_einFalscherCountDerWurzelWirdAbgelehnt_obwohlLesbar() throws IOException {
        byte[] datei = BoesePdfs.ersetzeErste(BoesePdfs.gut(MARKE), "/Count 1", "/Count 2");
        assertTrue(kontrolle(datei).contains(MARKE), "die Bibliothek liest die Datei trotz falscher Zahl");
        sollwert("M-7", lauf(datei, 30, "G-80"), "G-80");
    }

    @Test
    void bekannteGrenzeG81_einObjektMitVerweisAufSichSelbstWirdAbgelehnt_auchAnEinerStelleDieNieGelesenWird()
            throws IOException {
        PdfBaukasten k = BoesePdfs.einSeite(MARKE);
        int nr = k.naechsteNr();
        k.objekt("<< /Selbst " + nr + " 0 R >>"); // von nichts benutzt: unerreichbar
        byte[] datei = k.bytes();
        assertTrue(kontrolle(datei).contains(MARKE), "die Bibliothek liest die Datei");
        assertTrue(!BoesePdfs.text(datei).contains("/Foo"), "nichts verweist auf das Objekt");
        sollwert("M-7", lauf(datei, 30, "G-81"), "G-81");
    }

    @Test
    void bekannteGrenzeG82_einKreisUeberType3SchriftenUndMusterWirdAbgelehnt_auchWennErNieGezeichnetWird()
            throws IOException {
        PdfBaukasten k = BoesePdfs.einSeite(MARKE);
        int schrift = k.naechsteNr();
        int muster = schrift + 1;
        k.objekt("<< /Type /Font /Subtype /Type3 /FontBBox [0 0 10 10] /FontMatrix [0.1 0 0 0.1 0 0] "
                + "/CharProcs << >> /Encoding << /Type /Encoding /Differences [] >> /FirstChar 0 /LastChar 0 "
                + "/Widths [0] /Resources << /Pattern << /P1 " + muster + " 0 R >> >> >>");
        k.strom("/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 10 10] /XStep 10 /YStep 10 "
                + "/Resources << /Font << /F3 " + schrift + " 0 R >> >>", "BT /F3 1 Tf ET".getBytes(
                        java.nio.charset.StandardCharsets.ISO_8859_1), false);
        k.schriftZusatz("/F3 " + schrift + " 0 R");
        k.seite(1).ressourcen("/Pattern << /P1 " + muster + " 0 R >>");
        byte[] datei = k.bytes();
        assertTrue(kontrolle(datei).contains(MARKE), "der Kreis wird nie gezeichnet, die Bibliothek liest die Datei");
        sollwert("M-7", lauf(datei, 30, "G-82"), "G-82");
    }

    @Test
    void bekannteGrenzeG82_gemeinsamBenutzteRessourcenVonFormularenSindKeinKreis() {
        // zwei Formulare benutzen dieselbe Schrift-Ressource; kein Kreis ueber Type3 oder Muster
        PdfBaukasten k = BoesePdfs.einSeite(MARKE);
        int a = k.formular("/Font << /F1 " + k.helvetica() + " 0 R >>", "BT /F1 10 Tf (a) Tj ET");
        int b = k.formular("/Font << /F1 " + k.helvetica() + " 0 R >>", "BT /F1 10 Tf (b) Tj ET");
        k.seite(1).xobjekt("A", a).xobjekt("B", b).roh("/A Do /B Do");
        assertEquals(null, lauf(k.bytes(), 30, "gemeinsame Ressourcen"));
    }

    @Test
    void bekannteGrenzeG86_einAlsBildBeschrifteterInhaltsstromWirdAbgelehnt_auchWennErKlein_undGueltigIst()
            throws IOException {
        PdfBaukasten k = BoesePdfs.einSeite(MARKE);
        byte[] inhalt = PdfBaukasten.bt("F1", 12, 50, 700, PdfBaukasten.lit("Marke " + MARKE))
                .getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        k.seite(1).inhaltRoh("/Subtype /Image", inhalt);
        byte[] datei = k.bytes();
        assertTrue(kontrolle(datei).contains(MARKE), "die Bibliothek liest den kleinen, falsch beschrifteten Strom");
        sollwert("M-7", lauf(datei, 30, "G-86"), "G-86");
    }
}
