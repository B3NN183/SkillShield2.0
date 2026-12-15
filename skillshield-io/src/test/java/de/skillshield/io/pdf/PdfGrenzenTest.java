package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Grenzen des Lesers, je genau an der Grenze (wird gelesen) und bei Grenze plus eins (abgelehnt), ueber
 * {@link PdfDatei} (datei-import-pdf T-4 Teil a und b, D-6, D-16, N-2, N-4, AK-32, AK-33, AK-69): Seiten (200, M-10),
 * Seitenkante (14 400, M-10; MediaBox, CropBox, geerbt), Tiefe des Seitenbaums (50, M-7), {@code /Count} der Wurzel
 * (G-80, M-7), ein Blatt, das zweimal im Baum steht (M-7); Zeichen (1 000 000 bereinigte Zeichen, M-5), Formularaufrufe
 * (10 000, M-10), Formular-Kreis und Formular-Tiefe (20, M-7). Alle Dateien baut {@link PdfBaukasten}; der
 * eingefrorene Pruefstand bleibt unberuehrt.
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
    void einBaumOhneSeite_wirdVomLeserNichtAbgelehnt_dieEinordnungLehntMitM3Ab() throws DateiAbgelehnt {
        // Erweitert durch datei-import-pdf T-5 (N-2.6): der Leser liefert eine leere Seitenliste, M-3 folgt in der
        // Einordnung (der Sollwert der Datei keine-seite ist M-3, Stufe EINORDNUNG)
        byte[] datei = PdfBaukasten.neu().bytes();
        PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
        assertEquals(0, PdfLeser.lesen(datei, v, Frist.ab(30_000_000_000L)).seiten().size(), "der Leser liest sie");
        abgelehnt("M-3", datei, "keine Seite");
    }

    // -------------------------------------------------------------------------------- Zeichen (T-4b, D-6, D-18, M-5)

    private static final String LIGATUR_FFI = Character.toString(0xFB03);
    private static final String WEICHER_STRICH = Character.toString(0xAD);

    /**
     * Zehn Seiten zu je 1000 Zeilen; der bereinigte Text hat genau {@code ziel} Zeichen. Mit {@code art}: 0 nur
     * Buchstaben, 1 jede Zeile beginnt mit der Ligatur ffi (eine Glyphe, drei Zeichen), 2 jede Zeile traegt einen
     * weichen Trennstrich mitten im Text (eine Glyphe, null Zeichen: die Rohlaenge liegt ueber dem Ziel).
     */
    private static byte[] zeichenDatei(int ziel, int art) {
        int seiten = 10;
        int zeilen = 1000;
        int fest = (zeilen - 1) * seiten + 2 * (seiten - 1);
        int summe = ziel - fest;
        int basis = summe / (seiten * zeilen);
        int rest = summe % (seiten * zeilen);
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        int zaehler = 0;
        for (int s = 0; s < seiten; s++) {
            PdfBaukasten.Seite seite = k.seite().groesse(4000, zeilen * 9 + 100);
            double y = zeilen * 9 + 50;
            for (int z = 0; z < zeilen; z++) {
                int laenge = basis + (zaehler < rest ? 1 : 0);
                zaehler++;
                StringBuilder t = new StringBuilder(laenge + 3);
                int buchstaben = art == 1 ? laenge - 3 : laenge;
                if (art == 1) {
                    t.append(LIGATUR_FFI);
                }
                for (int i = 0; i < buchstaben; i++) {
                    t.append((char) ('a' + (i + z + s) % 26));
                    if (art == 2 && i == 10) {
                        t.append(WEICHER_STRICH);
                    }
                }
                seite.zeile(20, y, 6, t.toString(), PdfBaukasten.Schrift.TYPE0);
                y -= 9;
            }
        }
        return k.bytes();
    }

    @Test
    void zeichen_eineMillionWerdenGelesen_eineMillionUndEinsIstM5() {
        PdfDatei.Ergebnis r = geladen(BoesePdfs.zeichenDatei(1_000_000), 30, "1000000");
        assertEquals(1_000_000, r.text().length());
        assertEquals(1_000_000, r.bericht().zeichen());
        abgelehnt("M-5", BoesePdfs.zeichenDatei(1_000_001), "1000001");
        abgelehnt("M-5", BoesePdfs.zeichenDatei(1_200_000), "1200000");
    }

    @Test
    void zeichen_dieLigaturZaehltMitIhrerBereinigtenLaenge_dreiZeichen() {
        PdfDatei.Ergebnis r = geladen(zeichenDatei(1_000_000, 1), 30, "Ligaturen 1000000");
        assertEquals(1_000_000, r.text().length());
        assertEquals(10_000, r.bericht().aufgeloesteZeichen(), "je Zeile eine aufgeloeste Ligatur");
        abgelehnt("M-5", zeichenDatei(1_000_001, 1), "Ligaturen 1000001");
    }

    @Test
    void zeichen_zumBudgetZaehlenNurDieBereinigtenZeichen_dieRohlaengeDarfDarueberLiegen() {
        PdfDatei.Ergebnis r = geladen(zeichenDatei(1_000_000, 2), 30, "weiche Striche 1000000");
        assertEquals(1_000_000, r.text().length());
        assertEquals(10_000, r.bericht().entfernteZeichen());
        abgelehnt("M-5", zeichenDatei(1_000_001, 2), "weiche Striche 1000001");
    }

    @Test
    void zeichen_derPruefstandHatDenZwillingAnDerGrenze() {
        assertEquals("M-5", PdfLeseHilfe.boese("zeichen-1000001").erwartung());
        assertEquals(1_000_000, geladen(PdfLeseHilfe.boese("zeichen-1000001").zwilling().get(), 30, "Zwilling").text()
                .length());
    }

    // ---------------------------------------------------------------------- Formularaufrufe (T-4b, N-4, G-83, M-10)

    private static byte[] aufrufe(int n, int marke) {
        PdfBaukasten k = BoesePdfs.einSeite(marke(marke));
        int f = k.formular("", "q Q");
        StringBuilder c = new StringBuilder();
        for (int i = 0; i < n; i++) {
            c.append("/Fm1 Do\n");
        }
        k.seite(1).xobjekt("Fm1", f).roh(c.toString());
        return k.bytes();
    }

    @Test
    void formularaufrufe_zehntausendWerdenGelesen_zehntausendUndEinsIstM10() {
        assertEquals(PdfDatei.MAX_FORMULARAUFRUFE, 10_000);
        assertEquals(1, geladen(aufrufe(10_000, 430), 30, "10000 Aufrufe").seiten());
        abgelehnt("M-10", aufrufe(10_001, 431), "10001 Aufrufe");
        abgelehnt("M-10", aufrufe(20_000, 432), "20000 Aufrufe");
    }

    @Test
    void formularaufrufe_einVerzweigungsgeflechtOhneKreis_zwoelfEbenenZuDrei_istM10_inKurzerZeit() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(433));
        int unten = k.formular("", "q Q");
        int naechste = unten;
        for (int ebene = 1; ebene < 12; ebene++) {
            naechste = k.formular("/XObject << /N " + naechste + " 0 R >>", "/N Do /N Do /N Do");
        }
        k.seite(1).xobjekt("Fm1", naechste).roh("/Fm1 Do");
        abgelehnt("M-10", k.bytes(), "Geflecht 12 x 3");
    }

    // ------------------------------------------------------------------- Formular-Stapel: Kreis und Tiefe (T-4b)

    private static int schritte(byte[] datei) {
        AtomicInteger n = new AtomicInteger();
        try {
            PdfDatei.lesen(datei, Frist.ab(30_000_000_000L), n::incrementAndGet);
        } catch (DateiAbgelehnt e) {
            assertEquals(Ablehnung.UNGUELTIG, e.grund());
        }
        return n.get();
    }

    /** Ein Formular, das sich ueber ein eigenes Woerterbuch der Ressourcen selbst aufruft (ohne Selbstverweis). */
    private static byte[] formularKreisUeberEigenesWoerterbuch(int marke) {
        PdfBaukasten k = BoesePdfs.einSeite(marke(marke));
        int woerterbuch = k.naechsteNr();
        k.objekt("<< /Fm1 " + (woerterbuch + 1) + " 0 R >>");
        int f = k.formular("/XObject " + woerterbuch + " 0 R", "/Fm1 Do");
        k.seite(1).xobjekt("Fm1", f).roh("/Fm1 Do");
        return k.bytes();
    }

    @Test
    void formularKreis_derStapelErkenntEinFormularDasSichSelbstAufruft_M7_schonBeimZweitenBetreten() {
        byte[] kreis = formularKreisUeberEigenesWoerterbuch(434);
        assertDoesNotThrow(() -> PdfVorpruefung.pruefen(kreis, Frist.ab(30_000_000_000L)));
        sollwert("M-7", lauf(kreis, 30, "Kreis ueber Woerterbuch"), "Kreis ueber Woerterbuch");
        // der Kreis wird nach wenigen Schritten erkannt, lange bevor die Tiefengrenze von 20 erreicht waere
        int mitKreis = schritte(kreis);
        int kette6 = schritte(BoesePdfs.formularTiefe(marke(435), 6));
        assertTrue(mitKreis < kette6,
                "Kreis nach " + mitKreis + " Schritten, eine gueltige Kette aus 6 Formularen braucht " + kette6);
    }

    @Test
    void formularKreis_zweiFormulareDieEinanderAufrufen_M7() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(436));
        int a = k.naechsteNr();
        int b = a + 1;
        k.formular("/XObject << /Fm2 " + b + " 0 R >>", "/Fm2 Do");
        k.formular("/XObject << /Fm1 " + a + " 0 R >>", "/Fm1 Do");
        k.seite(1).xobjekt("Fm1", a).roh("/Fm1 Do");
        sollwert("M-7", lauf(k.bytes(), 30, "gegenseitig"), "gegenseitig");
        assertTrue(schritte(k.bytes()) < schritte(BoesePdfs.formularTiefe(marke(437), 6)),
                "der Kreis wird erkannt, lange bevor die Tiefengrenze erreicht waere");
    }

    @Test
    void formularTiefe_zwanzigWerdenGelesen_einundzwanzigSindM7() {
        assertEquals(1, geladen(BoesePdfs.formularTiefe(marke(438), 20), 30, "Tiefe 20").seiten());
        abgelehnt("M-7", BoesePdfs.formularTiefe(marke(439), 21), "Tiefe 21");
        abgelehnt("M-7", BoesePdfs.formularTiefe(marke(440), 40), "Tiefe 40");
    }

    @Test
    void einFormularDasMehrfachNacheinanderGerufenWird_istKeinKreis() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(441));
        int f = k.formular("", "q Q");
        k.seite(1).xobjekt("Fm1", f).roh("/Fm1 Do /Fm1 Do /Fm1 Do");
        assertEquals(1, geladen(k.bytes(), 30, "mehrfach").seiten());
    }

    @Test
    void textInEinemFormular_stehtImText_aucheinfachUndVerschachtelt() {
        PdfBaukasten k = BoesePdfs.einSeite(marke(442));
        int innen = k.kasten(300, 40, "innen " + marke(443));
        int aussen = k.formular("/XObject << /In " + innen + " 0 R >>", "/In Do");
        k.seite(1).xobjekt("Au", aussen).roh("/Au Do");
        String text = geladen(k.bytes(), 30, "verschachtelt").text();
        assertTrue(text.contains("innen " + marke(443)), "Text im verschachtelten Formular");
        assertTrue(text.contains("Marke " + marke(442)));
    }
}
