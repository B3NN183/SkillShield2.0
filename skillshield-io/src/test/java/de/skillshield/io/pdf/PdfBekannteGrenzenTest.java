package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import java.io.IOException;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen G-79 bis G-82, G-86 (datei-import-pdf Plan Kap. 16, N-2, N-17) und, mit T-4b, G-55, G-77, G-78, G-83
 * und G-85: je ein Test, der die Grenze als Absicht festhaelt. Bei den Ablehnungen (G-79 bis G-83, G-86) ist die Datei
 * <i>sonst lesbar</i> (die Kontrolle liest den Text mit der Bibliothek selbst, nur eigene Dateien dieser Klasse, kein
 * Pruefstand) und wird trotzdem abgelehnt. Das ist gewollt: im Zweifel ablehnen (Schutz vor Differenzen und
 * Schleifen), mit dem Weg "neu erzeugen". Mit T-5 kommen G-84 und G-87 dazu.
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

    // ------------------------------------------------------------------------- T-4b (G-55, G-77, G-78, G-83, G-85)

    private static final String LIGATUR_UND_CO = Character.toString(0xFB50);

    @Test
    void bekannteGrenzeG55_einWertDerUeberEinZeilenendeGetrenntIstWirdNichtErkannt_dasZeilenendeBleibt() {
        String marke = marke(450);
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Postfach " + marke.substring(0, 16)).zeile(50, 684, 12, marke.substring(16));
        String text = geladen(k.bytes(), 30, "G-55").text();
        assertEquals("Postfach " + marke.substring(0, 16) + "\n" + marke.substring(16), text,
                "die Zeilen bleiben, wie die Bibliothek sie liefert (D-5)");
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        assertTrue(scanner.apply("Postfach " + marke).stream().anyMatch(f -> f.originalValue().equals(marke)),
                "in einer Zeile waere der Wert ein Fund");
        assertTrue(scanner.apply(text).stream().noneMatch(f -> f.originalValue().contains(marke.substring(16))),
                "ueber das Zeilenende getrennt wird er nicht erkannt");
    }

    @Test
    void bekannteGrenzeG77_zeichenAusDemPrivatenBereichGeltenAlsUnlesbar_siewerdenEntferntUndGezaehlt() {
        PdfBaukasten k = PdfBaukasten.neu();
        // Aufzaehlungszeichen einer Symbolschrift: private Zeichen, danach lesbarer Text
        k.seite().zeile(50, 700, 12, Character.toString(0xE000) + " Punkt eins", PdfBaukasten.Schrift.TYPE0)
                .zeile(50, 684, 12, Character.toString(0xF0001) + " Punkt zwei", PdfBaukasten.Schrift.TYPE0);
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "G-77");
        assertEquals(2, r.bericht().unlesbareZeichen());
        assertFalse(r.text().contains(Character.toString(0xE000)));
        assertTrue(r.text().contains("Punkt eins") && r.text().contains("Punkt zwei"));
    }

    @Test
    void bekannteGrenzeG78_leereZeilenAmAnfangUndEndeUndSeitenOhneTextEntfallen() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite();
        k.seite().zeile(50, 700, 12, "  ").zeile(50, 684, 12, "Text").zeile(50, 668, 12, " ");
        k.seite();
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "G-78");
        assertEquals("Text", r.text());
        assertEquals(3, r.bericht().seiten());
    }

    @Test
    void bekannteGrenzeG83_mehrAlsZehntausendFormularaufrufeWerdenAbgelehnt_obwohlLesbar() throws IOException {
        PdfBaukasten k = BoesePdfs.einSeite(MARKE);
        int f = k.formular("", "q Q");
        k.seite(1).xobjekt("Fm1", f).roh("/Fm1 Do\n".repeat(10_001));
        byte[] datei = k.bytes();
        assertTrue(kontrolle(datei).contains(MARKE), "die Bibliothek liest die Datei");
        sollwert("M-10", lauf(datei, 30, "G-83"), "G-83");
        PdfBaukasten genau = BoesePdfs.einSeite(MARKE);
        int g = genau.formular("", "q Q");
        genau.seite(1).xobjekt("Fm1", g).roh("/Fm1 Do\n".repeat(10_000));
        assertEquals(null, lauf(genau.bytes(), 30, "10000 Aufrufe"));
    }

    @Test
    void bekannteGrenzeG85_dieBibliothekFormtPraesentationsformenSelbstUm_derTextWeichtVomOriginalAb() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "a" + LIGATUR_UND_CO + "b", PdfBaukasten.Schrift.TYPE0);
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "G-85");
        assertTrue(r.text().contains(Character.toString(0x0671)), "die Darstellungsform wird zum Grundzeichen");
        assertFalse(r.text().contains(LIGATUR_UND_CO));
        assertEquals(1, r.bericht().aufgeloesteZeichen(), "die Umformung wird am Glyphen-Haken gezaehlt");
        assertEquals(0, r.bericht().entfernteZeichen());
    }

    // ------------------------------------------------------------------------------------------------ T-5 (G-84, G-87)

    @Test
    void bekannteGrenzeG84_einErsatztextImInhaltErsetztDenSichtbarenText_dieMarkeImErsatztextWirdGeprueft()
            throws IOException {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 780, 12, "Normaler Text ohne Marke.")
                .roh("/Span << /ActualText " + PdfBaukasten.lit(marke(461)) + " >> BDC")
                .zeile(50, 520, 12, "Sichtbarer Text").roh("EMC");
        byte[] datei = k.bytes();
        assertTrue(kontrolle(datei).contains(marke(461)), "die Bibliothek liefert den Ersatztext");
        assertFalse(kontrolle(datei).contains("Sichtbarer Text"), "und nicht den sichtbaren Text");
        PdfDatei.Ergebnis r = geladen(datei, 30, "G-84");
        assertTrue(r.text().contains(marke(461)), "der Ersatztext ist Seitentext und wird geprueft");
        assertFalse(r.text().contains("Sichtbarer Text"), "der sichtbare Text fehlt in der Ausgabe");
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        assertTrue(scanner.apply(r.text()).stream().anyMatch(f -> f.originalValue().equals(marke(461))),
                "die Marke im Ersatztext ist ein Fund und wird ersetzt");
        // ein ActualText im Strukturbaum (nicht im Inhalt) wird nicht uebernommen (Lecktest-Stelle 43)
        PdfBaukasten s = PdfBaukasten.neu();
        s.seite().zeile(50, 780, 12, "Normaler Text ohne Marke.");
        assertFalse(geladen(s.strukturbaum("Bild", marke(462)).bytes(), 30, "Strukturbaum").text()
                .contains(marke(462)));
    }

    @Test
    void bekannteGrenzeG87_strengeSchreibweisenLehnenDieDateiAb_auchWennEinNachsichtigerLeserSieLesenWuerde()
            throws IOException {
        // ein Querverweis-Eintrag mit 19 statt 20 Byte; die Bibliothek liest die Datei trotzdem
        byte[] gut = BoesePdfs.gut(MARKE);
        byte[] kurz = BoesePdfs.ersetzeErste(gut, "00000 n \n", "00000 n\n");
        assertTrue(kontrolle(kurz).contains(MARKE), "die Bibliothek liest die Datei mit dem 19-Byte-Eintrag");
        sollwert("M-7", lauf(kurz, 30, "G-87 Eintrag"), "19-Byte-Eintrag");
        assertEquals(null, lauf(gut, 30, "gueltig"), "die gueltige Fassung wird geladen");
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
