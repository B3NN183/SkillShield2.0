package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Grenzen des Lesers, je genau an der Grenze (wird gelesen) und bei Grenze plus eins (abgelehnt), ueber
 * {@link PdfDatei} (datei-import-pdf T-4 Teil a, D-16, N-2, AK-32, AK-69): Seiten (200, M-10), Seitenkante (14 400,
 * M-10; MediaBox, CropBox, geerbt), Tiefe des Seitenbaums (50, M-7), {@code /Count} der Wurzel (G-80, M-7) und ein
 * Blatt, das zweimal im Baum steht (M-7). Alle Dateien baut {@link PdfBaukasten}; der eingefrorene Pruefstand bleibt
 * unberuehrt. Die Zeichen- und Formulargrenzen folgen mit Teil b.
 */
class PdfGrenzenTest {

    private static byte[] seiten(int n) {
        PdfBaukasten k = PdfBaukasten.neu();
        for (int i = 1; i <= n; i++) {
            k.seite().zeile(50, 700, 12, "Seite " + i);
        }
        return k.bytes();
    }

    private static byte[] seiteMitGroesse(double b, double h) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().groesse(b, h).zeile(50, 700, 12, "Marke " + marke(410));
        return k.bytes();
    }

    private static byte[] seiteMitCropBox(double b, double h) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().cropBox(0, 0, b, h).zeile(50, 700, 12, "Marke " + marke(411));
        return k.bytes();
    }

    /** Die Datei besteht die Vorpruefung; abgelehnt wird sie vom Leser (nicht aus einem anderen Grund davor). */
    private static void abgelehnt(String soll, byte[] datei, String name) {
        assertDoesNotThrow(() -> PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L)).ungezaehlteStroeme(),
                name + ": die Vorpruefung besteht");
        sollwert(soll, lauf(datei, 30, name), name);
    }

    // ----------------------------------------------------------------------------------------------- Seiten

    @Test
    void seiten_200WerdenGelesen_201SindM10() {
        assertEquals(200, geladen(seiten(200), 30, "200 Seiten").seiten());
        abgelehnt("M-10", seiten(201), "201 Seiten");
        abgelehnt("M-10", seiten(250), "250 Seiten");
        assertEquals(1, geladen(seiten(1), 30, "1 Seite").seiten());
    }

    // ------------------------------------------------------------------------------------------- Seitenkante

    @Test
    void seitenkante_14400WerdenGelesen_14401SindM10_BreiteUndHoehe() {
        assertEquals(1, geladen(seiteMitGroesse(14_400, 14_400), 30, "14400 x 14400").seiten());
        assertEquals(1, geladen(seiteMitGroesse(14_400, 100), 30, "14400 x 100").seiten());
        assertEquals(1, geladen(seiteMitGroesse(100, 14_400), 30, "100 x 14400").seiten());
        abgelehnt("M-10", seiteMitGroesse(14_401, 100), "Breite 14401");
        abgelehnt("M-10", seiteMitGroesse(100, 14_401), "Hoehe 14401");
        abgelehnt("M-10", seiteMitGroesse(14_401, 14_401), "beide 14401");
        abgelehnt("M-10", seiteMitGroesse(1e9, 100), "Breite 1e9");
    }

    @Test
    void seitenkante_auchDieCropBoxZaehlt() {
        assertEquals(1, geladen(seiteMitCropBox(14_400, 14_400), 30, "Crop 14400").seiten());
        abgelehnt("M-10", seiteMitCropBox(14_401, 100), "Crop Breite 14401");
        abgelehnt("M-10", seiteMitCropBox(100, 14_401), "Crop Hoehe 14401");
    }

    /** Die MediaBox steht nur am Seitenbaum und wird vererbt; die Seite hat keine eigene. */
    private static byte[] geerbteMediaBox(String box) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Marke " + marke(412));
        k.seitenCount("1 /MediaBox " + box);
        byte[] b = k.bytes();
        // gleiche Laenge: die eigene MediaBox der Seite bekommt einen anderen Namen
        return BoesePdfs.ersetzeErste(b, "/MediaBox [0 0 595 842]", "/MediaBoy [0 0 595 842]");
    }

    @Test
    void seitenkante_geerbteMediaBoxVomSeitenbaum() {
        assertEquals(1, geladen(geerbteMediaBox("[0 0 14400 1]"), 30, "geerbt 14400").seiten());
        abgelehnt("M-10", geerbteMediaBox("[0 0 14401 1]"), "geerbt 14401");
        abgelehnt("M-10", geerbteMediaBox("[0 0 1 14401]"), "geerbt Hoehe 14401");
    }

    @Test
    void seitenkante_nichtUmgekehrteOderNegativeBoxenZaehlenMitBetrag() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Marke " + marke(413));
        k.seitenCount("1 /MediaBox [14400 14400 0 0]");
        byte[] ok = BoesePdfs.ersetzeErste(k.bytes(), "/MediaBox [0 0 595 842]", "/MediaBoy [0 0 595 842]");
        assertEquals(1, geladen(ok, 30, "umgekehrt 14400").seiten());
        PdfBaukasten k2 = PdfBaukasten.neu();
        k2.seite().zeile(50, 700, 12, "Marke " + marke(414));
        k2.seitenCount("1 /MediaBox [14401 0 0 0]");
        abgelehnt("M-10", BoesePdfs.ersetzeErste(k2.bytes(), "/MediaBox [0 0 595 842]", "/MediaBoy [0 0 595 842]"),
                "umgekehrt 14401");
    }

    @Test
    void seitenkante_eineBoxMitFalscherFormIstM7() {
        byte[] gut = BoesePdfs.gut(marke(415));
        abgelehnt("M-7", BoesePdfs.ersetzeErste(gut, "/MediaBox [0 0 595 842]", "/MediaBox [0 0 595    ]"),
                "MediaBox mit drei Zahlen");
        abgelehnt("M-7", BoesePdfs.ersetzeErste(gut, "/MediaBox [0 0 595 842]", "/MediaBox /Name        "),
                "MediaBox als Name");
    }

    // --------------------------------------------------------------------------------------------- Seitenbaum

    @Test
    void baumTiefe_50WerdenGelesen_51SindM7() {
        assertEquals(1, geladen(BoesePdfs.seitenbaumTiefe(marke(416), 50), 30, "Tiefe 50").seiten());
        abgelehnt("M-7", BoesePdfs.seitenbaumTiefe(marke(417), 51), "Tiefe 51");
        abgelehnt("M-7", BoesePdfs.seitenbaumTiefe(marke(418), 80), "Tiefe 80");
        assertEquals(1, geladen(BoesePdfs.seitenbaumTiefe(marke(419), 2), 30, "Tiefe 2").seiten());
    }

    @Test
    void count_mussDerEigenenZaehlungGleichen_g80() {
        byte[] eins = BoesePdfs.gut(marke(420));
        assertEquals(1, geladen(eins, 30, "Count 1").seiten());
        abgelehnt("M-7", BoesePdfs.ersetzeErste(eins, "/Count 1", "/Count 2"), "Count 2 bei einer Seite");
        abgelehnt("M-7", BoesePdfs.ersetzeErste(eins, "/Count 1", "/Count 0"), "Count 0 bei einer Seite");
        abgelehnt("M-7", BoesePdfs.einSeite(marke(420)).seitenCount("-1").bytes(), "Count negativ");
        abgelehnt("M-7", BoesePdfs.ersetzeErste(eins, "/Count 1", "/Cxunt 1"), "Count fehlt");
        PdfBaukasten komma = BoesePdfs.einSeite(marke(420)).seitenCount("1.0");
        abgelehnt("M-7", komma.bytes(), "Count als Kommazahl");
        PdfBaukasten k = PdfBaukasten.neu();
        for (int i = 0; i < 5; i++) {
            k.seite().zeile(50, 700, 12, "Seite");
        }
        byte[] fuenf = k.bytes();
        assertEquals(5, geladen(fuenf, 30, "Count 5").seiten());
        abgelehnt("M-7", BoesePdfs.ersetzeErste(fuenf, "/Count 5", "/Count 4"), "Count 4 bei fuenf Seiten");
        abgelehnt("M-7", BoesePdfs.ersetzeErste(fuenf, "/Count 5", "/Count 6"), "Count 6 bei fuenf Seiten");
    }

    @Test
    void einBlattDasZweimalImBaumSteht_istM7() {
        PdfBaukasten p = BoesePdfs.einSeite(marke(421));
        p.bytes();
        int seite = p.seitenobjekt(1);
        PdfBaukasten k = BoesePdfs.einSeite(marke(421));
        k.kinderZusatz(seite + " 0 R");
        abgelehnt("M-7", k.bytes(), "dieselbe Seite zweimal");
    }

    @Test
    void einBaumOhneSeite_wirdVomLeserNochNichtAbgelehnt_dieEinordnungFolgtInT5() {
        assertEquals(0, geladen(PdfBaukasten.neu().bytes(), 30, "keine Seite").seiten());
    }
}
