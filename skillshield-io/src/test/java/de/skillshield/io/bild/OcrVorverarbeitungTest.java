package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.OcrMessHilfe.Einstellung;
import de.skillshield.io.bild.OcrMessHilfe.Grau;
import de.skillshield.io.bild.OcrMessHilfe.Invertieren;
import de.skillshield.io.bild.OcrMessHilfe.Kontrast;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * [L] Die neue Vorverarbeitung und die neuen Teile der Einstellung von datei-import-screenshots T-5b (N-38 Nr. 2):
 * Kontraststreckung, weisser Rand, Kennung mit den neuen Teilen, Bereichspruefung, Variablen fuer die Binarisierung und
 * die neuen benannten Reihen. Ohne Tesseract; die Meldungen tragen nur Namen und Zahlen.
 */
class OcrVorverarbeitungTest {

    /** Die Einstellung von T-5 (ohne die Teile von T-5b), unabhaengig von der Konstante {@code GEWAEHLT}. */
    private static final Einstellung T5 = new Einstellung(4, 2, Invertieren.ENGINE, false, 1, 150);

    private static final String FEHLER_KENNUNG =
            "Kennung der Einstellung ungueltig oder ausserhalb des erlaubten Bereichs";

    private static Grau bild(int breite, int hoehe, int... werte) {
        byte[] p = new byte[breite * hoehe];
        for (int i = 0; i < p.length; i++) {
            p[i] = (byte) werte[i % werte.length];
        }
        return new Grau(p, breite, hoehe);
    }

    private static int wert(Grau g, int x, int y) {
        return g.pixel()[y * g.breite() + x] & 0xFF;
    }

    // ------------------------------------------------------------------------------------------------ Kontrast

    @Test
    void kontrastAus_gibtDasselbeBildZurueck() {
        Grau g = bild(4, 2, 10, 200);
        assertSame(g, OcrMessHilfe.kontrastGestreckt(g, Kontrast.AUS));
    }

    @Test
    void kontrastVoll_kleinsterWertWirdNull_groessterWird255_dazwischenLinearGerundet() {
        Grau g = bild(4, 1, 50, 100, 150, 100);
        Grau s = OcrMessHilfe.kontrastGestreckt(g, Kontrast.VOLL);
        assertEquals(0, wert(s, 0, 0), "kleinster Wert");
        assertEquals(255, wert(s, 2, 0), "groesster Wert");
        // (100 - 50) * 255 = 12750, plus Spanne / 2 = 50, durch Spanne 100: 128
        assertEquals(128, wert(s, 1, 0), "Mitte, ganzzahlig gerundet");
        assertEquals(g.breite(), s.breite());
        assertEquals(g.hoehe(), s.hoehe());
    }

    @Test
    void kontrastVoll_istMonotonUndWiederholbar() {
        byte[] p = new byte[256];
        for (int i = 0; i < 256; i++) {
            p[i] = (byte) (40 + i / 3);
        }
        Grau g = new Grau(p, 256, 1);
        Grau a = OcrMessHilfe.kontrastGestreckt(g, Kontrast.VOLL);
        Grau b = OcrMessHilfe.kontrastGestreckt(g, Kontrast.VOLL);
        assertArrayEquals(a.pixel(), b.pixel());
        for (int i = 1; i < 256; i++) {
            assertTrue(wert(a, i, 0) >= wert(a, i - 1, 0), "nicht fallend");
        }
        assertEquals(0, wert(a, 0, 0));
        assertEquals(255, wert(a, 255, 0));
    }

    @Test
    void kontrastVoll_einfarbigesBild_bleibtUnveraendert() {
        Grau g = bild(5, 5, 77);
        assertSame(g, OcrMessHilfe.kontrastGestreckt(g, Kontrast.VOLL));
        assertSame(g, OcrMessHilfe.kontrastGestreckt(g, Kontrast.PROZENT));
    }

    @Test
    void kontrastVoll_vollerBereich_aendertNichts() {
        Grau g = bild(4, 1, 0, 255, 17, 200);
        assertArrayEquals(g.pixel(), OcrMessHilfe.kontrastGestreckt(g, Kontrast.VOLL).pixel());
    }

    @Test
    void kontrastProzent_nimmtAusreisserAus_vollNimmtSieMit() {
        // 1000 Pixel: je 5 mit 0 und 255 (je 0,5 %), der Rest 100 oder 200. Je 1 % sind 10 Pixel.
        byte[] p = new byte[1000];
        Arrays.fill(p, (byte) 100);
        for (int i = 0; i < 500; i++) {
            p[i] = (byte) 200;
        }
        for (int i = 0; i < 5; i++) {
            p[i] = 0;
            p[999 - i] = (byte) 255;
        }
        Grau g = new Grau(p, 1000, 1);
        Grau prozent = OcrMessHilfe.kontrastGestreckt(g, Kontrast.PROZENT);
        assertEquals(0, wert(prozent, 999 - 5, 0), "100 wird zur unteren Grenze: 0");
        assertEquals(255, wert(prozent, 10, 0), "200 wird zur oberen Grenze: 255");
        assertEquals(0, wert(prozent, 0, 0), "der Ausreisser unten bleibt 0");
        assertEquals(255, wert(prozent, 999, 0), "der Ausreisser oben bleibt 255");
        Grau voll = OcrMessHilfe.kontrastGestreckt(g, Kontrast.VOLL);
        assertArrayEquals(g.pixel(), voll.pixel(), "mit 0 und 255 im Bild ist der volle Bereich schon da");
        assertTrue(wert(voll, 10, 0) < 255);
    }

    @Test
    void kontrastProzent_beiWenigerAls100Pixeln_gleichVoll() {
        Grau g = bild(6, 1, 30, 60, 90, 120, 150, 180);
        assertArrayEquals(OcrMessHilfe.kontrastGestreckt(g, Kontrast.VOLL).pixel(),
                OcrMessHilfe.kontrastGestreckt(g, Kontrast.PROZENT).pixel());
    }

    // ------------------------------------------------------------------------------------------------------ Rand

    @Test
    void rand_null_gibtDasselbeBildZurueck() {
        Grau g = bild(3, 2, 9);
        assertSame(g, OcrMessHilfe.mitRand(g, 0, false));
    }

    @Test
    void rand_achtPixel_umgibtDasBildMitWeiss_undLaesstDenInhaltUnveraendert() {
        Grau g = bild(3, 2, 10, 20, 30, 40, 50, 60);
        Grau r = OcrMessHilfe.mitRand(g, 8, false);
        assertEquals(3 + 16, r.breite());
        assertEquals(2 + 16, r.hoehe());
        for (int y = 0; y < r.hoehe(); y++) {
            for (int x = 0; x < r.breite(); x++) {
                boolean innen = x >= 8 && x < 8 + 3 && y >= 8 && y < 8 + 2;
                int erwartet = innen ? wert(g, x - 8, y - 8) : 255;
                assertEquals(erwartet, wert(r, x, y), "Pixel " + x + "," + y);
            }
        }
    }

    @Test
    void randFarbe_istDerHaeufigsteWertDerAeussersteReihen_beiGleichstandDerKleinere() {
        // 4 x 3: die Mitte (1 Pixel je Zeile innen) zaehlt nicht, die Ecken zaehlen einmal
        Grau g = bild(4, 3,
                30, 30, 30, 30,
                99, 200, 200, 30,
                30, 30, 30, 30);
        assertEquals(30, OcrMessHilfe.randFarbe(g));
        assertEquals(7, OcrMessHilfe.randFarbe(bild(1, 1, 7)), "ein Pixel");
        assertEquals(7, OcrMessHilfe.randFarbe(bild(3, 1, 7)), "eine Zeile");
        assertEquals(7, OcrMessHilfe.randFarbe(bild(1, 3, 7)), "eine Spalte");
        // 2 x 2: je zwei Pixel mit 10 und 20: Gleichstand, der kleinere Wert gewinnt
        assertEquals(10, OcrMessHilfe.randFarbe(bild(2, 2, 10, 20, 20, 10)));
    }

    @Test
    void randHintergrund_fuelltDenRandMitDerRandfarbe_weissBleibtWeiss() {
        Grau dunkel = bild(5, 5, 12);
        Grau r = OcrMessHilfe.mitRand(dunkel, 8, true);
        assertEquals(12, wert(r, 0, 0));
        assertEquals(12, wert(r, r.breite() - 1, r.hoehe() - 1));
        assertEquals(255, wert(OcrMessHilfe.mitRand(dunkel, 8, false), 0, 0), "ohne den Zusatz bleibt der Rand weiss");
        assertSame(dunkel, OcrMessHilfe.mitRand(dunkel, 0, true));
        Grau ueberGrenze = new Grau(new byte[0], 5000, 5000);
        assertSame(ueberGrenze, OcrMessHilfe.mitRand(ueberGrenze, 8, true), "Pixelgrenze gilt auch hier");
    }

    @Test
    void rand_gilt_einschliesslichRand_genauAnDerPixelgrenze() {
        int seite = 5000 - 2 * 8;
        Grau genau = new Grau(new byte[seite * seite], seite, seite);
        Grau r = OcrMessHilfe.mitRand(genau, 8, false);
        assertEquals(5000, r.breite());
        assertEquals(5000, r.hoehe());
        assertEquals(OcrMessHilfe.MAX_PIXEL, (long) r.breite() * r.hoehe());
    }

    @Test
    void rand_einPixelZuViel_bleibtOhneRand_ohneUeberlaufBeiRiesigenMassen() {
        Grau zuViel = new Grau(new byte[0], 5000 - 2 * 8 + 1, 5000 - 2 * 8);
        assertSame(zuViel, OcrMessHilfe.mitRand(zuViel, 8, false));
        Grau riesig = new Grau(new byte[0], Integer.MAX_VALUE - 10, 4);
        assertSame(riesig, OcrMessHilfe.mitRand(riesig, 16, false),"Rechnung in long: kein Ueberlauf");
    }

    @Test
    void rand_zaehltBeimWirksamenFaktor_einschliesslichRand() {
        Grau g = new Grau(new byte[2492 * 2492], 2492, 2492);
        assertEquals(2, OcrMessHilfe.wirksamerFaktor(g, 2), "ohne Rand 24,84 MP");
        Grau mitRand = OcrMessHilfe.vorverarbeitet(g, T5.mitRand(8));
        assertEquals(1, OcrMessHilfe.wirksamerFaktor(mitRand, 2), "mit Rand 25,16 MP: Faktor 1");
    }

    @Test
    void vorverarbeitet_ersteKontrast_dannRand_derRandBleibtWeiss() {
        Grau g = bild(4, 4, 10, 20, 30, 40);
        Grau v = OcrMessHilfe.vorverarbeitet(g, T5.mitKontrast(Kontrast.VOLL).mitRand(8));
        assertEquals(255, wert(v, 0, 0), "Rand");
        assertEquals(0, wert(v, 8, 8), "kleinster Wert im Bild nach der Streckung");
        assertEquals(255, wert(v, 8 + 3, 8), "groesster Wert im Bild nach der Streckung");
        assertSame(g, OcrMessHilfe.vorverarbeitet(g, T5), "ohne Teile von T-5b bleibt das Bild unveraendert");
    }

    // ----------------------------------------------------------------------------------------------- Einstellung

    @Test
    void kennung_derEinstellungVonT5_bleibtUnveraendert() {
        assertEquals("psm4-f2-invengine-dawgaus-oem1-dpi150", T5.kennung());
        assertEquals(T5, Einstellung.aus("psm4-f2-invengine-dawgaus-oem1-dpi150"));
    }

    @Test
    void gewaehlt_nachT5b_istDieEinstellungVonT5_ohneTeileVonT5b() {
        assertEquals("psm4-f2-invengine-dawgaus-oem1-dpi150", GuetemessungReihe.GEWAEHLT.kennung());
        assertEquals(T5, GuetemessungReihe.GEWAEHLT);
        assertEquals(0, GuetemessungReihe.GEWAEHLT.schwelle());
        assertEquals(0, GuetemessungReihe.GEWAEHLT.rand());
        assertEquals(Kontrast.AUS, GuetemessungReihe.GEWAEHLT.kontrast());
        assertEquals(OcrMessHilfe.NICHT_GESETZT, GuetemessungReihe.GEWAEHLT.fenster());
        assertTrue(OcrMessHilfe.initVariablen(GuetemessungReihe.GEWAEHLT).stream()
                .noneMatch(v -> v[0].startsWith("thresholding_")), "keine Variable der Binarisierung");
    }

    @Test
    void kennung_mitAllenNeuenTeilen_hatFesteReihenfolge_undKommtZurueck() {
        Einstellung e = T5.mitSchwelle(2).mitFenster(20).mitKfaktor(50).mitAnteil(5).mitRand(16)
                .mitKontrast(Kontrast.PROZENT);
        assertEquals("psm4-f2-invengine-dawgaus-oem1-dpi150-thr2-win20-kf50-sf5-rand16-kon2", e.kennung());
        assertEquals(e, Einstellung.aus(e.kennung()));
        Einstellung nurRand = T5.mitRand(8);
        assertEquals("psm4-f2-invengine-dawgaus-oem1-dpi150-rand8", nurRand.kennung());
        assertEquals(nurRand, Einstellung.aus(nurRand.kennung()));
        Einstellung hintergrund = T5.mitRand(16).mitRandHintergrund(true).mitKontrast(Kontrast.VOLL);
        assertEquals("psm4-f2-invengine-dawgaus-oem1-dpi150-rand16h-kon1", hintergrund.kennung());
        assertEquals(hintergrund, Einstellung.aus(hintergrund.kennung()));
        assertEquals(0, Einstellung.aus("psm4-f2-invengine-dawgaus-oem1-dpi150-kon0").kontrast().ordinal());
    }

    @Test
    void kennung_ungueltigeTeile_werdenMitFestemTextAbgelehnt() {
        String basis = "psm4-f2-invengine-dawgaus-oem1-dpi150";
        for (String teile : List.of("-thr3", "-thr", "-thrx", "-win0", "-win101", "-kf101", "-sf101", "-rand4",
                "-rand-8", "-kon3", "-kon", "-kon1-thr1", "-thr1-thr1", "-unbekannt", "-rand8-rand8", "-win-1",
                "-rand0h", "-randh", "-rand8hh", "-thr1h")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> Einstellung.aus(basis + teile), teile);
            assertEquals(FEHLER_KENNUNG, e.getMessage(), teile);
        }
    }

    @Test
    void bereiche_derNeuenEinstellungen_werdenGeprueft_festerText() {
        for (Runnable r : List.<Runnable>of(
                () -> T5.mitSchwelle(OcrMessHilfe.MAX_SCHWELLE + 1),
                () -> T5.mitSchwelle(-1),
                () -> T5.mitFenster(0),
                () -> T5.mitFenster(OcrMessHilfe.MAX_HUNDERTSTEL + 1),
                () -> T5.mitKfaktor(-2),
                () -> T5.mitKfaktor(OcrMessHilfe.MAX_HUNDERTSTEL + 1),
                () -> T5.mitAnteil(-2),
                () -> T5.mitAnteil(OcrMessHilfe.MAX_HUNDERTSTEL + 1),
                () -> T5.mitRand(1),
                () -> T5.mitRand(-8),
                () -> T5.mitRandHintergrund(true),
                () -> T5.mitKontrast(null))) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, r::run);
            assertEquals(OcrMessHilfe.FEHLER_BEREICH, e.getMessage());
        }
        // Grenzwerte, die gelten
        assertEquals(1, T5.mitFenster(1).fenster());
        assertEquals(OcrMessHilfe.MAX_HUNDERTSTEL, T5.mitKfaktor(OcrMessHilfe.MAX_HUNDERTSTEL).kfaktor());
        assertEquals(0, T5.mitAnteil(0).anteil());
        assertEquals(OcrMessHilfe.MAX_SCHWELLE, T5.mitSchwelle(OcrMessHilfe.MAX_SCHWELLE).schwelle());
    }

    @Test
    void mitMethoden_aendernNurDasEine_undBewahrenDieTeileVonT5b() {
        Einstellung e = T5.mitSchwelle(1).mitRand(8).mitKontrast(Kontrast.VOLL);
        Einstellung neu = e.mitSeitenmodus(6).mitFaktor(3).mitInvertieren(Invertieren.NIE).mitWoerterbuechern(true)
                .mitEngine(3).mitDpi(300);
        assertEquals(1, neu.schwelle());
        assertEquals(8, neu.rand());
        assertEquals(Kontrast.VOLL, neu.kontrast());
        assertEquals(6, neu.seitenmodus());
        assertEquals(OcrMessHilfe.NICHT_GESETZT, neu.fenster());
    }

    // ---------------------------------------------------------------------------------------------- Variablen

    @Test
    void hundertstelText_festeSchreibweiseMitPunkt() {
        assertEquals("0.00", OcrMessHilfe.hundertstelText(0));
        assertEquals("0.05", OcrMessHilfe.hundertstelText(5));
        assertEquals("0.33", OcrMessHilfe.hundertstelText(33));
        assertEquals("1.00", OcrMessHilfe.hundertstelText(100));
    }

    @Test
    void initVariablen_ohneTeileVonT5b_setzenNichtsNeues() {
        assertTrue(OcrMessHilfe.initVariablen(Einstellung.BASIS).isEmpty());
        List<String[]> t5 = OcrMessHilfe.initVariablen(T5);
        assertEquals(2, t5.size());
        assertEquals("load_system_dawg", t5.get(0)[0]);
        assertEquals("load_freq_dawg", t5.get(1)[0]);
    }

    @Test
    void initVariablen_mitBinarisierung_nennenNamenUndWerte() {
        List<String[]> v = OcrMessHilfe.initVariablen(Einstellung.BASIS.mitSchwelle(2).mitFenster(20)
                .mitKfaktor(50).mitAnteil(5));
        assertEquals(4, v.size());
        assertArrayEquals(new String[] {"thresholding_method", "2"}, v.get(0));
        assertArrayEquals(new String[] {"thresholding_window_size", "0.20"}, v.get(1));
        assertArrayEquals(new String[] {"thresholding_kfactor", "0.50"}, v.get(2));
        assertArrayEquals(new String[] {"thresholding_score_fraction", "0.05"}, v.get(3));
        List<String[]> nurMethode = OcrMessHilfe.initVariablen(Einstellung.BASIS.mitSchwelle(1));
        assertEquals(1, nurMethode.size());
        assertEquals("1", nurMethode.get(0)[1]);
    }

    @Test
    void eigeneVorverarbeitung_aendertNichtsAnDenVariablen() {
        assertEquals(OcrMessHilfe.initVariablen(T5).size(),
                OcrMessHilfe.initVariablen(T5.mitRand(16).mitKontrast(Kontrast.VOLL)).size());
    }

    // ---------------------------------------------------------------------------------------------------- Reihen

    @Test
    void reihen_derNeuenEinstellungen_aendernJeEinTeilAmAusgangspunkt() {
        String basis = "@" + T5.kennung();
        assertEquals(List.of(T5.mitSchwelle(1), T5.mitSchwelle(2)), GuetemessungReihe.reihe("schwelle" + basis));
        assertEquals(List.of(T5.mitRand(8), T5.mitRand(16)), GuetemessungReihe.reihe("rand" + basis));
        assertEquals(List.of(T5.mitRand(8).mitRandHintergrund(true), T5.mitRand(16).mitRandHintergrund(true)),
                GuetemessungReihe.reihe("randh" + basis));
        assertEquals(List.of(T5.mitKontrast(Kontrast.VOLL), T5.mitKontrast(Kontrast.PROZENT)),
                GuetemessungReihe.reihe("kontrast" + basis));
        List<Einstellung> fenster = GuetemessungReihe.reihe("fenster@" + T5.mitSchwelle(2).kennung());
        assertEquals(GuetemessungReihe.FENSTER_WERTE.length, fenster.size());
        for (int i = 0; i < fenster.size(); i++) {
            assertEquals(T5.mitSchwelle(2).mitFenster(GuetemessungReihe.FENSTER_WERTE[i]), fenster.get(i));
        }
        assertEquals(GuetemessungReihe.KFAKTOR_WERTE.length, GuetemessungReihe.reihe("kfaktor" + basis).size());
        assertEquals(GuetemessungReihe.ANTEIL_WERTE.length, GuetemessungReihe.reihe("anteil" + basis).size());
    }

    @Test
    void reihen_hoechstensZweiWerteNebenDerVoreinstellung_alsoHoechstensDreiJeVariable_N38Nr4() {
        // N-38 Nr. 4 (E-2): die Voreinstellung (33, 34, 10 Hundertstel) ist schon mit der Reihe "schwelle" gemessen; in
        // den Reihen stehen hoechstens zwei weitere Werte, die von ihr verschieden sind.
        int[][] werte = {GuetemessungReihe.FENSTER_WERTE, GuetemessungReihe.KFAKTOR_WERTE,
            GuetemessungReihe.ANTEIL_WERTE};
        int[] voreinstellung = {33, 34, 10};
        for (int i = 0; i < werte.length; i++) {
            assertTrue(werte[i].length >= 1 && werte[i].length <= 2, "Werte je Variable: " + werte[i].length);
            for (int w : werte[i]) {
                assertTrue(w != voreinstellung[i], "Wert gleich der Voreinstellung: " + w);
            }
        }
    }

    @Test
    void kontrastKennziffer_istFest_unabhaengigVonDerReihenfolge_undUnbekannteZifferWirdAbgelehnt() {
        assertEquals("psm4-f2-invengine-dawgaus-oem1-dpi150-kon1", T5.mitKontrast(Kontrast.VOLL).kennung());
        assertEquals("psm4-f2-invengine-dawgaus-oem1-dpi150-kon2", T5.mitKontrast(Kontrast.PROZENT).kennung());
        assertEquals(Kontrast.AUS, Kontrast.ausKennziffer(0));
        assertEquals(Kontrast.VOLL, Kontrast.ausKennziffer(1));
        assertEquals(Kontrast.PROZENT, Kontrast.ausKennziffer(2));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Kontrast.ausKennziffer(3));
        assertEquals(OcrMessHilfe.FEHLER_BEREICH, e.getMessage());
    }

    @Test
    void reihen_unbekannterName_festerText() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> GuetemessungReihe.reihe("gibt_es_nicht"));
        assertEquals("Reihe unbekannt", e.getMessage());
    }

    @Test
    void reihen_dieKennungDerReihenNennenDieNeuenTeile() {
        for (Einstellung e : GuetemessungReihe.reihe("rand@" + T5.kennung())) {
            assertNotSame(T5, e);
            assertTrue(e.kennung().contains("-rand"), e.kennung());
        }
    }
}
