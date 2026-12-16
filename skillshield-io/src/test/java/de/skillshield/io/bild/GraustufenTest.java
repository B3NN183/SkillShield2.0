package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.Graustufen.Graubild;
import java.awt.image.BufferedImage;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Graustufen und Vergroesserung (datei-import-screenshots T-7, D-22, N-43, N-56 Nr. 1; AK-13 Pixelwerte): Alpha auf
 * Weiss an einzelnen Pixelwerten, die Formel, die Vergroesserung, die Grenze nach der Vergroesserung (auch ohne
 * Ueberlauf), die Frist und die byte-gleichen Grauwerte gegen die Messfassung {@code OcrMessHilfe} in der Einstellung
 * von T-5 (Faktor 2, ohne Rand, ohne Kontrast).
 */
class GraustufenTest {

    private static final long SEED = 20261216L;

    private static Frist frist() {
        return VorpruefungHilfe.frist(60);
    }

    private static int argb(int a, int r, int g, int b) {
        return a << 24 | r << 16 | g << 8 | b;
    }

    private static BufferedImage bild(int breite, int hoehe, int farbe) {
        BufferedImage b = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < hoehe; y++) {
            for (int x = 0; x < breite; x++) {
                b.setRGB(x, y, farbe);
            }
        }
        return b;
    }

    private static BufferedImage zufallsBild(int breite, int hoehe, Random r) {
        BufferedImage b = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < hoehe; y++) {
            for (int x = 0; x < breite; x++) {
                b.setRGB(x, y, r.nextInt());
            }
        }
        return b;
    }

    private static int wert(Graubild g, int x, int y) {
        return g.grau()[y * g.breite() + x] & 0xFF;
    }

    // ------------------------------------------------------------------------------------ Alpha und Formel

    @Test
    void alphaAufWeiss_anEinzelnenPixelwerten() {
        assertEquals(255, Graustufen.grauwert(argb(0, 0, 0, 0)), "voll durchsichtig, schwarz: Weiss");
        assertEquals(255, Graustufen.grauwert(argb(0, 12, 200, 99)), "voll durchsichtig, egal welche Farbe: Weiss");
        assertEquals(0, Graustufen.grauwert(argb(255, 0, 0, 0)), "voll deckend, schwarz");
        assertEquals(255, Graustufen.grauwert(argb(255, 255, 255, 255)), "voll deckend, weiss");
        assertEquals(127, Graustufen.grauwert(argb(128, 0, 0, 0)), "halb durchsichtig, schwarz");
        assertEquals(76, Graustufen.grauwert(argb(255, 255, 0, 0)), "Rot");
        assertEquals(150, Graustufen.grauwert(argb(255, 0, 255, 0)), "Gruen");
        assertEquals(29, Graustufen.grauwert(argb(255, 0, 0, 255)), "Blau");
    }

    @Test
    void dunklerTextAufDurchsichtigemGrund_liegtNachherAufWeiss() {
        BufferedImage b = bild(20, 20, 0);
        b.setRGB(3, 4, argb(255, 0, 0, 0));
        Graubild g = Graustufen.aus(b, 1, frist());
        assertEquals(0, wert(g, 3, 4), "der dunkle Pixel bleibt dunkel");
        assertEquals(255, wert(g, 0, 0), "der durchsichtige Grund ist weiss");
        assertEquals(255, wert(g, 19, 19));
        assertEquals(400, g.grau().length);
    }

    @Test
    void jederWertDerFormel_stimmtMitDerRechnungMitBruechen() {
        for (int a : new int[] {0, 1, 100, 254, 255}) {
            for (int r : new int[] {0, 77, 255}) {
                for (int gr : new int[] {0, 13, 255}) {
                    for (int bl : new int[] {0, 200, 255}) {
                        double y = Math.floor((299.0 * r + 587.0 * gr + 114.0 * bl + 500.0) / 1000.0);
                        double soll = Math.floor((y * a + 255.0 * (255 - a) + 127.0) / 255.0);
                        String fall = a + "/" + r + "/" + gr + "/" + bl;
                        assertEquals((int) soll, Graustufen.grauwert(argb(a, r, gr, bl)), fall);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------ Vergroesserung

    @Test
    void ohneVergroesserung_bleibenMasseUndWerte() {
        BufferedImage b = zufallsBild(23, 31, new Random(SEED));
        Graubild g = Graustufen.aus(b, 1, frist());
        assertEquals(23, g.breite());
        assertEquals(31, g.hoehe());
        assertEquals(23 * 31, g.grau().length);
        assertEquals(Graustufen.grauwert(b.getRGB(5, 7)), wert(g, 5, 7));
    }

    @Test
    void mitFaktor2_wirdJedeKanteVerdoppelt_einfarbigBleibtEinfarbig_dieEckenBleiben() {
        BufferedImage b = bild(20, 21, argb(255, 90, 90, 90));
        Graubild g = Graustufen.aus(b, 2, frist());
        assertEquals(40, g.breite());
        assertEquals(42, g.hoehe());
        int soll = Graustufen.grauwert(argb(255, 90, 90, 90));
        for (byte v : g.grau()) {
            assertEquals(soll, v & 0xFF);
        }
        BufferedImage z = zufallsBild(20, 20, new Random(SEED));
        Graubild gz = Graustufen.aus(z, 2, frist());
        Graubild klein = Graustufen.aus(z, 1, frist());
        assertEquals(wert(klein, 0, 0), wert(gz, 0, 0), "linke obere Ecke");
        assertEquals(wert(klein, 19, 19), wert(gz, 39, 39), "rechte untere Ecke");
    }

    @Test
    void dieVergroesserungZwischenZweiPixeln_liegtZwischenDenWerten() {
        BufferedImage b = bild(20, 20, argb(255, 0, 0, 0));
        for (int y = 0; y < 20; y++) {
            for (int x = 10; x < 20; x++) {
                b.setRGB(x, y, argb(255, 255, 255, 255));
            }
        }
        Graubild g = Graustufen.aus(b, 2, frist());
        int links = wert(g, 18, 5);
        int mitte1 = wert(g, 19, 5);
        int mitte2 = wert(g, 20, 5);
        int rechts = wert(g, 21, 5);
        assertEquals(0, links);
        assertEquals(255, rechts);
        assertTrue(links < mitte1 && mitte1 < mitte2 && mitte2 < rechts, mitte1 + " " + mitte2);
        assertEquals(255 - mitte2, mitte1, "gleich weit von beiden Seiten");
    }

    // ------------------------------------------------------------------------------------ Grenzen

    @Test
    void derFaktor_istZweiBisZurGrenzeNachDerVergroesserung_dannEins() {
        assertEquals(2, Graustufen.faktor(20, 20));
        assertEquals(2, Graustufen.faktor(2500, 2500), "genau 25 000 000 Pixel nach der Vergroesserung");
        assertEquals(1, Graustufen.faktor(2501, 2500), "ein Pixel zu viel");
        assertEquals(1, Graustufen.faktor(2500, 2501));
        assertEquals(1, Graustufen.faktor(5000, 5000), "genau MAX_PIXEL: nur Faktor 1");
        assertEquals(2, Graustufen.faktor(10_000, 20));
        assertEquals(1, Graustufen.faktor(Integer.MAX_VALUE, Integer.MAX_VALUE), "kein Ueberlauf bei riesigen Massen");
        assertEquals(1, Graustufen.faktor(Integer.MAX_VALUE, 2));
    }

    @Test
    void dieGrenzeNachDerVergroesserung_giltAuchInDerMethode() {
        BufferedImage grenze = new BufferedImage(2500, 2500, BufferedImage.TYPE_BYTE_GRAY);
        Graubild g = Graustufen.aus(grenze, 2, frist());
        assertEquals(5000, g.breite());
        assertEquals(25_000_000, g.grau().length);
        BufferedImage zuGross = new BufferedImage(2501, 2500, BufferedImage.TYPE_BYTE_GRAY);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Graustufen.aus(zuGross, 2, frist()));
        assertEquals("Faktor ausserhalb des erlaubten Bereichs", e.getMessage());
        assertEquals(2501, Graustufen.aus(zuGross, 1, frist()).breite(), "mit Faktor 1 geht dasselbe Bild");
    }

    @Test
    void einFaktorAusserhalbDesBereichs_wirdAbgelehnt() {
        BufferedImage b = bild(20, 20, 0);
        for (int f : new int[] {0, -1, 3, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> Graustufen.aus(b, f, frist()), "Faktor " + f);
        }
    }

    @Test
    void eineAbgelaufeneFrist_brichtDieRechnungAb() {
        BufferedImage b = bild(20, 20, 0);
        assertThrows(Frist.Abgelaufen.class, () -> Graustufen.aus(b, 1, Frist.ab(0)));
        assertThrows(Frist.Abgelaufen.class, () -> Graustufen.aus(b, 2, Frist.ab(0)));
    }

    // ------------------------------------------------------------------------------------ Graubild

    @Test
    void dasGraubild_zeigtInToStringNurDieMasse_undWirdUeberschrieben() {
        Graubild g = Graustufen.aus(bild(20, 20, argb(255, 10, 10, 10)), 1, frist());
        assertEquals("Graubild[20 x 20]", g.toString());
        assertFalse(java.util.stream.IntStream.range(0, g.grau().length).allMatch(i -> g.grau()[i] == 0));
        g.ueberschreiben();
        for (byte v : g.grau()) {
            assertEquals(0, v);
        }
    }

    @Test
    void nachDerVergroesserung_istDasZwischenbildNichtMehrErreichbar_dasErgebnisHatEigeneBytes() {
        BufferedImage b = zufallsBild(20, 20, new Random(SEED));
        Graubild eins = Graustufen.aus(b, 1, frist());
        Graubild zwei = Graustufen.aus(b, 2, frist());
        assertTrue(eins.grau() != zwei.grau());
        assertEquals(4 * eins.grau().length, zwei.grau().length);
    }

    // ------------------------------------------------------------------------------------ gegen die Messfassung

    @Test
    void dieGrauwerte_sindByteGleichZurMessfassungOcrMessHilfe() {
        Random r = new Random(SEED);
        int[][] masse = {{20, 20}, {37, 23}, {64, 20}, {20, 91}, {101, 57}};
        int geprueft = 0;
        for (int[] m : masse) {
            BufferedImage b = zufallsBild(m[0], m[1], r);
            OcrMessHilfe.Grau mess = new OcrMessHilfe.Grau(JdkLeser.grau(b), m[0], m[1]);
            int f = OcrMessHilfe.wirksamerFaktor(mess, 2);
            assertEquals(f, Graustufen.faktor(m[0], m[1]), "wirksamer Faktor");
            OcrMessHilfe.Grau soll = OcrMessHilfe.vergroessert(mess, f);
            Graubild ist = Graustufen.aus(b, f, frist());
            assertEquals(soll.breite(), ist.breite());
            assertEquals(soll.hoehe(), ist.hoehe());
            assertArrayEquals(soll.pixel(), ist.grau(), m[0] + "x" + m[1]);
            geprueft++;
        }
        assertEquals(masse.length, geprueft);
    }

    @Test
    void derFaktor_stimmtMitDerMessfassungAnDenGrenzenUeberein() {
        int[][] masse = {{20, 20}, {2500, 2500}, {2501, 2500}, {2500, 2501}, {5000, 5000}, {10_000, 2500},
            {10_000, 20}, {20, 10_000}, {3000, 3000}};
        for (int[] m : masse) {
            OcrMessHilfe.Grau leer = new OcrMessHilfe.Grau(new byte[0], m[0], m[1]);
            assertEquals(OcrMessHilfe.wirksamerFaktor(leer, 2), Graustufen.faktor(m[0], m[1]), m[0] + "x" + m[1]);
        }
    }
}
