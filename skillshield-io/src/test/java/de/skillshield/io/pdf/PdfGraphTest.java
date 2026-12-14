package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.gross;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.ohneEntpacken;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Graph-Pruefungen des Lesers, zweiter Durchlauf von T-4 Teil a: {@code /Parent} gegen {@code /Kids} (security S-2),
 * Schriften in {@code /ExtGState} (S-3) und die Kreispruefung ueber Type3-Schriften und Muster mit gueltigen
 * Gegenproben
 * (reviewer R-2). Alle Dateien baut {@link PdfBaukasten}; boese Dateien laufen nur durch {@link PdfDatei} oder durch
 * Vorpruefung und Leser, nie roh durch die Bibliothek. Der Pruefstand bleibt unberuehrt.
 */
class PdfGraphTest {

    private static final String ANHANG = "/Type /EmbeddedFile /Filter /FlateDecode";
    private static final String SCHRIFTKOPF = "/Type /FontDescriptor /FontName /Probe /Flags 32 /FontBBox "
            + "[0 0 900 800] /ItalicAngle 0 /Ascent 900 /Descent -200 /CapHeight 700 /StemV 80";
    private static final String TYP3 = "/Type /Font /Subtype /Type3 /FontBBox [0 0 10 10] /FontMatrix "
            + "[0.1 0 0 0.1 0 0] /CharProcs << >> /Encoding << /Type /Encoding /Differences [] >> /FirstChar 0 "
            + "/LastChar 0 /Widths [0]";

    private static void abgelehnt(String soll, byte[] datei, String name) {
        assertDoesNotThrow(() -> PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L)).ungezaehlteStroeme(),
                name + ": die Vorpruefung besteht");
        sollwert(soll, lauf(datei, 30, name), name);
    }

    /** Legt Schrift mit ungezaehlter Schriftdatei an; liefert die Nummer der Schrift. */
    private static int schriftMitBombe(PdfBaukasten k) {
        int s = k.strom(ANHANG, gross(), false);
        int d = k.objekt("<< " + SCHRIFTKOPF + " /FontFile2 " + s + " 0 R >>");
        return k.objekt("<< /Type /Font /Subtype /TrueType /BaseFont /Probe /FontDescriptor " + d
                + " 0 R /FirstChar 32 /LastChar 32 /Widths [500] >>");
    }

    // ------------------------------------------------------------------------------------------ S-2: /Parent

    /** Die Seite ohne eigene Ressourcen und MediaBox (gleich lange Umbenennung), mit {@code /Parent} auf Knoten 3. */
    private static byte[] seiteMitFremdemParent(boolean mitBombe) {
        PdfBaukasten k = BoesePdfs.einSeite(marke(501));
        int fremd = k.naechsteNr();
        assertEquals(3, fremd, "einstellige Nummer, damit die Ersetzung gleich lang bleibt");
        if (mitBombe) {
            int font = fremd + 3;
            k.objekt("<< /Type /Pages /Kids [] /Count 0 /MediaBox [0 0 9999 1] /Resources << /Font << /F9 "
                    + font + " 0 R >> >> >>");
            assertEquals(font, schriftMitBombe(k));
        } else {
            k.objekt("<< /Type /Pages /Kids [] /Count 0 >>");
        }
        byte[] b = k.bytes();
        b = BoesePdfs.ersetzeErste(b, "/Parent 2 0 R", "/Parent 3 0 R");
        b = BoesePdfs.ersetzeLetzte(b, "/Resources", "/Resourcez");
        return BoesePdfs.ersetzeLetzte(b, "/MediaBox [0 0 595 842]", "/MediaBoy [0 0 595 842]");
    }

    @Test
    void parentAufEinenKnotenAusserhalbDesBaums_istM7_ohneEntpacken() {
        byte[] datei = seiteMitFremdemParent(true);
        ohneEntpacken("M-7", datei, "Parent ausserhalb");
        abgelehnt("M-7", datei, "Parent ausserhalb ueber PdfDatei");
    }

    @Test
    void parentRingAusserhalbDesBaums_istM7() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(502));
        k.objekt("<< /Type /Pages /Kids [] /Count 0 /Parent 4 0 R >>");
        k.objekt("<< /Type /Pages /Kids [] /Count 0 /Parent 3 0 R >>");
        byte[] b = BoesePdfs.ersetzeErste(k.bytes(), "/Parent 2 0 R", "/Parent 3 0 R");
        abgelehnt("M-7", b, "Parent-Ring");
    }

    @Test
    void pStattParent_mitDemRichtigenBesitzer_ladet_mitFremdemZielM7() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(503));
        k.objekt("<< /Type /Pages /Kids [] /Count 0 >>");
        byte[] gut = k.bytes();
        assertEquals(1, geladen(BoesePdfs.ersetzeErste(gut, "/Parent 2 0 R", "/P      2 0 R"), 30, "/P").seiten());
        abgelehnt("M-7", BoesePdfs.ersetzeErste(gut, "/Parent 2 0 R", "/P      3 0 R"), "/P fremd");
    }

    @Test
    void parentUndPMitVerschiedenenZielen_sindM7_mitGleichemZielNicht() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(504));
        k.objekt("<< /Type /Pages /Kids [] /Count 0 >>");
        k.seite(1).seitenZusatz("/P 3 0 R");
        abgelehnt("M-7", k.bytes(), "Parent und P verschieden");
        PdfBaukasten gleich = BoesePdfs.einSeite(marke(504));
        gleich.seite(1).seitenZusatz("/P 2 0 R");
        assertEquals(1, geladen(gleich.bytes(), 30, "Parent und P gleich").seiten());
    }

    @Test
    void dieWurzelDarfKeinParentUndKeinPHaben() {
        abgelehnt("M-7", BoesePdfs.einSeite(marke(505)).seitenCount("1 /Parent 1 0 R").bytes(), "Wurzel mit Parent");
        abgelehnt("M-7", BoesePdfs.einSeite(marke(506)).seitenCount("1 /P 1 0 R").bytes(), "Wurzel mit P");
    }

    @Test
    void einKindOhneParentOderMitFalschemParent_istM7() {
        byte[] gut = BoesePdfs.gut(marke(507));
        abgelehnt("M-7", BoesePdfs.ersetzeErste(gut, "/Parent 2 0 R", "/Parenx 2 0 R"), "Parent fehlt");
        // falsches /Parent: ein vorhandenes Objekt (der Katalog), das nicht der Besitzer in /Kids ist
        abgelehnt("M-7", BoesePdfs.ersetzeErste(gut, "/Parent 2 0 R", "/Parent 1 0 R"), "Parent falsch");
    }

    @Test
    void zwischenknoten_mussenAufIhrenBesitzerZeigen() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(508));
        int mitte = k.naechsteNr();
        k.objekt("<< /Type /Pages /Parent 2 0 R /Kids [" + (mitte + 1) + " 0 R] /Count 1 >>");
        k.objekt("<< /Type /Page /Parent " + mitte + " 0 R /MediaBox [0 0 100 100] >>");
        k.kinderZusatz(mitte + " 0 R");
        assertEquals(2, geladen(k.seitenCount("2").bytes(), 30, "verschachtelt").seiten());
    }

    // -------------------------------------------------------------------------------------- S-3: /ExtGState

    @Test
    void extGStateSchriftMitUngezaehlterSchriftdatei_istM7_ohneEntpacken_aufSeiteUndImFormular() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(510));
        int font = schriftMitBombe(k);
        k.seite(1).ressourcen("/ExtGState << /G1 << /Font [" + font + " 0 R 9] >> >>").roh("/G1 gs");
        ohneEntpacken("M-7", k.bytes(), "ExtGState auf der Seite");

        PdfBaukasten f = BoesePdfs.einSeite(marke(511));
        int font2 = schriftMitBombe(f);
        int fm = f.formular("/ExtGState << /G1 << /Font [" + font2 + " 0 R 9] >> >>", "/G1 gs");
        f.seite(1).xobjekt("Fm1", fm).roh("/Fm1 Do");
        ohneEntpacken("M-7", f.bytes(), "ExtGState im Formular");

        PdfBaukasten i = BoesePdfs.einSeite(marke(512));
        int font3 = schriftMitBombe(i);
        int gs = i.objekt("<< /Type /ExtGState /Font [" + font3 + " 0 R 9] >>");
        i.seite(1).ressourcen("/ExtGState << /G1 " + gs + " 0 R >>").roh("/G1 gs");
        abgelehnt("M-7", i.bytes(), "ExtGState als eigenes Objekt");
    }

    @Test
    void extGStateMitGewoehnlicherSchrift_ladet() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(513));
        int font = k.helvetica();
        k.seite(1).ressourcen("/ExtGState << /G1 << /Font [" + font + " 0 R 9] /CA 1 >> >>").roh("/G1 gs");
        assertEquals(1, geladen(k.bytes(), 30, "ExtGState gewoehnlich").seiten());
    }

    @Test
    void extGStateKreisUeberTyp3Schriften_istM7() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(514));
        int a = k.naechsteNr();
        int b = a + 1;
        k.objekt("<< " + TYP3 + " /Resources << /ExtGState << /G << /Font [" + b + " 0 R 9] >> >> >> >>");
        k.objekt("<< " + TYP3 + " /Resources << /ExtGState << /G << /Font [" + a + " 0 R 9] >> >> >> >>");
        k.schriftZusatz("/F9 " + a + " 0 R");
        abgelehnt("M-7", k.bytes(), "Kreis ueber ExtGState");
    }

    // ------------------------------------------------------------------ R-2: Kreispruefung mit Gegenproben

    private static final byte[] MUSTER_INHALT = "q Q".getBytes(StandardCharsets.ISO_8859_1);

    private static final String MUSTERKOPF = "/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 1 /BBox "
            + "[0 0 10 10] /XStep 10 /YStep 10";

    @Test
    void einType3_vonZweiSeitenGeteilt_istKeinKreis() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Marke " + marke(520));
        k.seite().zeile(50, 700, 12, "Seite zwei");
        int f = k.objekt("<< " + TYP3 + " /Resources << >> >>");
        k.schriftZusatz("/F9 " + f + " 0 R");
        assertEquals(2, geladen(k.bytes(), 30, "geteilte Type3-Schrift").seiten());
    }

    @Test
    void raute_AzuB_undC_beideZuE_istKeinKreis() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(521));
        int e = k.naechsteNr();
        int p1 = e + 1;
        int p2 = e + 2;
        int a = e + 3;
        k.objekt("<< " + TYP3 + " /Resources << >> >>");
        k.strom(MUSTERKOPF + " /Resources << /Font << /F3 " + e + " 0 R >> >>", MUSTER_INHALT, false);
        k.strom(MUSTERKOPF + " /Resources << /Font << /F3 " + e + " 0 R >> >>", MUSTER_INHALT, false);
        k.objekt("<< " + TYP3 + " /Resources << /Pattern << /P1 " + p1 + " 0 R /P2 " + p2 + " 0 R >> >> >>");
        k.schriftZusatz("/F9 " + a + " 0 R");
        assertEquals(1, geladen(k.bytes(), 30, "Raute").seiten());
    }

    @Test
    void kreisUeberDreiKnoten_istM7() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(522));
        int f1 = k.naechsteNr();
        int p1 = f1 + 1;
        int f2 = f1 + 2;
        k.objekt("<< " + TYP3 + " /Resources << /Pattern << /P1 " + p1 + " 0 R >> >> >>");
        k.strom(MUSTERKOPF + " /Resources << /Font << /F2 " + f2 + " 0 R >> >>", MUSTER_INHALT, false);
        k.objekt("<< " + TYP3 + " /Resources << /Pattern << /P1 " + p1 + " 0 R >> >> >>");
        k.schriftZusatz("/F9 " + f1 + " 0 R");
        abgelehnt("M-7", k.bytes(), "Kreis ueber drei Knoten");
    }

    @Test
    void kreisUeberVierKnotenMitZweiEinstiegen_istM7_auchBeiSpaeterSeite() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Seite eins");
        k.seite().zeile(50, 700, 12, "Seite zwei");
        int f1 = k.naechsteNr();
        int p1 = f1 + 1;
        int f2 = f1 + 2;
        int p2 = f1 + 3;
        k.objekt("<< " + TYP3 + " /Resources << /Pattern << /P1 " + p1 + " 0 R >> >> >>");
        k.strom(MUSTERKOPF + " /Resources << /Font << /F2 " + f2 + " 0 R >> >>", MUSTER_INHALT, false);
        k.objekt("<< " + TYP3 + " /Resources << /Pattern << /P2 " + p2 + " 0 R >> >> >>");
        k.strom(MUSTERKOPF + " /Resources << /Font << /F1 " + f1 + " 0 R >> >>", MUSTER_INHALT, false);
        k.seite(2).ressourcen("/Pattern << /P0 " + p2 + " 0 R >>");
        abgelehnt("M-7", k.bytes(), "Kreis ueber vier Knoten, Einstieg ueber Seite zwei");
    }
}
