package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Die bekannten Grenzen G-101, G-103, G-106, G-107, G-114 und G-117 mit der <b>echten</b> Texterkennung [T] (T-14,
 * AK-83; uebersprungen, wenn Tesseract fehlt, D-30). Je Test ein erfundenes, gezeichnetes Bild und die Gegenprobe, dass
 * dasselbe Bild ohne den Fehler gelesen wird; der Test haelt nur das benannte Verhalten fest, nie eine Zahl der
 * Messung. Gezeichnete Bilder gelten nur fuer diesen Rechner und seine Schriften (R-9). Echte Bildschirmfotos sind
 * nicht gemessen. Alle Texte sind erfundene Woerter.
 */
class BildBekannteGrenzenEchtTest {

    private static final int SCHRIFT = 36;
    /** Eine Schrift, die nach der Vergroesserung um den Faktor 2 noch zu klein ist, um sicher gelesen zu werden. */
    private static final int KLEINE_SCHRIFT = 6;
    private static final int BREITE = 1_300;
    private static final int HOEHE = 260;
    private static final Color TINTE = new Color(0x202020);
    private static final Color BLASS = new Color(0xF8F8F8);
    private static final Color GRUND = Color.WHITE;
    private static final int LINKS_X = 40;
    private static final int RECHTS_X = 700;
    private static final int ZEILE_1 = 70;
    private static final int ZEILE_2 = 130;
    private static final int ZEILE_3 = 190;
    private static final String KONTROLLWORT = "Zertifikatsfehler";
    private static final String BLASSES_WORT = "Wolkenfuchs";
    private static final String DREHWORT = "Zugriffsfehlerprotokoll";

    /** Ein Bild mit weissem Grund und dem Inhalt, den der Test zeichnet (Schrift {@value #SCHRIFT}). */
    private static byte[] bild(int breite, int hoehe, Consumer<Graphics2D> inhalt) {
        return PruefbildMaler.zeichneFlaeche(breite, hoehe, PruefbildMaler.Format.PNG, g -> {
            g.setColor(GRUND);
            g.fillRect(0, 0, breite, hoehe);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, SCHRIFT));
            g.setColor(TINTE);
            inhalt.accept(g);
        });
    }

    private static Produkt lese(byte[] bild, String name) {
        EchteErkennung.voraussetzung();
        return BildGueteLauf.lese(bild, name);
    }

    // ------------------------------------------------------------------------------------------------ G-101

    private static byte[] mitZweiterZeile(Color zweite) {
        return bild(BREITE, HOEHE, g -> {
            g.drawString("Der Server meldet einen " + KONTROLLWORT, LINKS_X, ZEILE_1);
            g.setColor(zweite);
            g.drawString("Kennwort " + BLASSES_WORT + " im Archiv", LINKS_X, ZEILE_2);
        });
    }

    @Test
    void bekannteGrenzeG101_blasseSchriftWirdAusgelassen_ohneDassDasProgrammEsMerktOderZaehlt() {
        Produkt kontrolle = lese(mitZweiterZeile(TINTE), "g101-kontrolle");
        assertEquals(Ausgang.GELADEN, kontrolle.ausgang());
        assertTrue(kontrolle.text().contains(BLASSES_WORT), "Vorbedingung: dunkel geschrieben wird die Zeile gelesen");
        Produkt blass = lese(mitZweiterZeile(BLASS), "g101-blass");
        assertEquals(Ausgang.GELADEN, blass.ausgang(), "das Bild wird nicht abgelehnt: das Programm merkt nichts");
        assertTrue(blass.text().contains(KONTROLLWORT), "die erste Zeile wird gelesen");
        assertFalse(blass.text().contains(BLASSES_WORT), "G-101: die blasse Zeile fehlt im Text");
        assertTrue(blass.woerter() < kontrolle.woerter(), "der Bericht zaehlt nur, was gelesen wurde: "
                + blass.woerter() + " gegen " + kontrolle.woerter());
    }

    // ------------------------------------------------------------------------------------------------ G-103

    @Test
    void bekannteGrenzeG103_zweiSpaltenWerdenZeileFuerZeileVermischt_dieSpaltenFolgenNichtNacheinander() {
        byte[] zweiSpalten = bild(BREITE, HOEHE, g -> {
            String[] links = {"Linksalpha", "Linksbravo", "Linkscharlie"};
            String[] rechts = {"Rechtsalpha", "Rechtsbravo", "Rechtscharlie"};
            int[] y = {ZEILE_1, ZEILE_2, ZEILE_3};
            for (int i = 0; i < y.length; i++) {
                g.drawString(links[i], LINKS_X, y[i]);
                g.drawString(rechts[i], RECHTS_X, y[i]);
            }
        });
        Produkt p = lese(zweiSpalten, "g103");
        assertEquals(Ausgang.GELADEN, p.ausgang());
        assertTrue(p.text().contains("Links") && p.text().contains("Rechts"), "beide Spalten werden gelesen");
        assertTrue(p.text().lines().anyMatch(z -> z.contains("Links") && z.contains("Rechts")),
                "G-103: Eine Zeile mischt Woerter beider Spalten; die linke Spalte steht nicht fuer sich");
    }

    // ------------------------------------------------------------------------------------------------ G-106

    @Test
    void bekannteGrenzeG106_gedrehteUndGespiegelteBilderWerdenNichtGelesen_dasProgrammDrehtNichts() {
        Consumer<Graphics2D> normal = g -> g.drawString(DREHWORT, LINKS_X, ZEILE_1);
        Produkt kontrolle = lese(bild(BREITE, HOEHE, normal), "g106-normal");
        assertTrue(kontrolle.text().contains(DREHWORT), "Vorbedingung: aufrecht wird das Wort gelesen");
        byte[] gedreht = bild(HOEHE, BREITE, g -> {
            g.translate(HOEHE - ZEILE_1, LINKS_X);
            g.rotate(Math.PI / 2);
            g.drawString(DREHWORT, 0, 0);
        });
        byte[] gespiegelt = bild(BREITE, HOEHE, g -> {
            g.translate(BREITE, 0);
            g.scale(-1, 1);
            g.drawString(DREHWORT, LINKS_X, ZEILE_1);
        });
        for (byte[] anders : new byte[][] {gedreht, gespiegelt}) {
            Produkt p = BildGueteLauf.lese(anders, "g106-anders");
            assertFalse(p.text().contains(DREHWORT), "G-106: das gedrehte oder gespiegelte Wort wird nicht gelesen");
        }
    }

    // ------------------------------------------------------------------------------------------------ G-107

    @Test
    void bekannteGrenzeG107_nurLateinischeSchrift_KyrillischWirdNichtGelesen() {
        // "Server antwortet nicht" auf Russisch, nur als Zeichencodes (der Quelltext bleibt ASCII)
        int[] codes = {0x421, 0x435, 0x440, 0x432, 0x435, 0x440, 0x20, 0x43D, 0x435, 0x20, 0x43E, 0x442, 0x432, 0x435,
            0x447, 0x430, 0x435, 0x442};
        String kyrillisch = new String(codes, 0, codes.length);
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, SCHRIFT);
        Assumptions.assumeTrue(font.canDisplayUpTo(kyrillisch) == -1, "die Schrift kann Kyrillisch nicht zeichnen");
        byte[] bild = bild(BREITE, HOEHE, g -> {
            g.drawString("Der Server meldet einen " + KONTROLLWORT, LINKS_X, ZEILE_1);
            g.drawString(kyrillisch, LINKS_X, ZEILE_2);
        });
        Produkt p = lese(bild, "g107");
        assertEquals(Ausgang.GELADEN, p.ausgang());
        assertTrue(p.text().contains(KONTROLLWORT), "die lateinische Zeile wird gelesen");
        assertTrue(p.text().codePoints().noneMatch(c -> c >= 0x0400 && c <= 0x04FF),
                "G-107: kein kyrillisches Zeichen kommt in den Text; die Modelle kennen nur deu und eng");
    }

    // ------------------------------------------------------------------------------------------------ G-114

    @Test
    void bekannteGrenzeG114_dasErgebnisHaengtVonDerEingabeAb_dieMessungGiltNurFuerDieGetesteAuswahl() {
        String satz = "Der Server meldet einen " + KONTROLLWORT + " im Archiv";
        byte[] gross = bild(BREITE, HOEHE, g -> g.drawString(satz, LINKS_X, ZEILE_1));
        byte[] klein = bild(BREITE, HOEHE, g -> {
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, KLEINE_SCHRIFT));
            g.drawString(satz, LINKS_X, ZEILE_1);
        });
        Produkt a = lese(gross, "g114-gross");
        Produkt b = BildGueteLauf.lese(gross, "g114-gross-nochmal");
        assertEquals(a.text(), b.text(), "dasselbe Bild ergibt im selben Lauf denselben Text");
        Produkt c = BildGueteLauf.lese(klein, "g114-klein");
        assertNotEquals(a.text(), c.text(), "G-114: dieselben Woerter in anderer Aufloesung, anderer Text");
    }

    // ------------------------------------------------------------------------------------------------ G-117

    @Test
    void bekannteGrenzeG117_graustufen_FarbigerTextSoHellWieDerGrundWirdNichtGelesen() throws Exception {
        Color rot = new Color(230, 0, 0);
        Color gruen = new Color(0, 118, 0);
        Consumer<Graphics2D> zeichnen = g -> {
            g.setColor(gruen);
            g.fillRect(0, 0, BREITE, HOEHE);
            g.setColor(rot);
            g.drawString("Der Server meldet einen " + KONTROLLWORT, LINKS_X, ZEILE_1);
        };
        // die Graustufen von Rot und Gruen sind gleich: im Graubild ist das Bild nahezu einfarbig
        BufferedImage rein = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        rein.setRGB(0, 0, rot.getRGB());
        int grauRot = Graustufen.aus(rein, 1, BildFassadeHilfe.frist60()).grau()[0] & 0xFF;
        rein.setRGB(0, 0, gruen.getRGB());
        int grauGruen = Graustufen.aus(rein, 1, BildFassadeHilfe.frist60()).grau()[0] & 0xFF;
        assertEquals(grauRot, grauGruen, "Rot und Gruen haben dieselbe Helligkeit");
        // [T]: der Text ist im Bild da, wird aber nicht gelesen; mit Schwarz auf demselben Gruen wird er gelesen
        Produkt p = lese(PruefbildMaler.zeichneFlaeche(BREITE, HOEHE, PruefbildMaler.Format.PNG, g -> {
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, SCHRIFT));
            zeichnen.accept(g);
        }), "g117-rot-auf-gruen");
        assertFalse(p.text().contains(KONTROLLWORT), "G-117: Rot auf Gruen wird nicht gelesen");
        Produkt kontrolle = BildGueteLauf.lese(PruefbildMaler.zeichneFlaeche(BREITE, HOEHE,
                PruefbildMaler.Format.PNG, g -> {
                    g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, SCHRIFT));
                    g.setColor(gruen);
                    g.fillRect(0, 0, BREITE, HOEHE);
                    g.setColor(Color.BLACK);
                    g.drawString("Der Server meldet einen " + KONTROLLWORT, LINKS_X, ZEILE_1);
                }), "g117-schwarz-auf-gruen");
        assertTrue(kontrolle.text().contains(KONTROLLWORT), "Vorbedingung: Schwarz auf Gruen wird gelesen");
    }
}
