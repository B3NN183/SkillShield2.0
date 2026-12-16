package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildBaukasten.Block;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import de.skillshield.io.bild.Graustufen.Graubild;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Messung nach N-67 Nr. 1 (datei-import-screenshots T-7, G-119): Aendert das Weglassen von {@code sRGB}, {@code gAMA},
 * {@code iCCP} und {@code cHRM} bei PNG (und des ICC-Profils bei JPEG) die Deutung durch den JDK-Leser? Verglichen
 * werden die Grauwerte nach D-22 aus der Originaldatei (alle Angaben im Strom) und aus den Kernbytes (ohne sie), je
 * Farbtyp und Block an eigenen Dateien. Die Datei {@code target/datei-messung/bild-t7-farbangaben.txt} nennt je Fall
 * die groesste Abweichung der Grauwerte (0 bis 255) und die Zahl der abweichenden Pixel. Eine Ablehnung wegen dieser
 * Bloecke gibt es nicht (N-67 Nr. 1); die Messung ist ein Befund fuer G-119. Die Profile stammen aus dem JDK (nur
 * Bytes, nichts von einem Rechner).
 */
class FarbangabenDeutungTest {

    private static final int BREITE = 32;
    private static final int HOEHE = 24;
    /** gAMA-Werte in Hunderttausendsteln: sehr dunkel, Norm, sehr hell. */
    private static final long[] GAMMA = {10_000L, 45_455L, 250_000L};
    private static final int[][] FARBTYPEN = {{0, 8}, {0, 16}, {2, 8}, {2, 16}, {3, 8}, {4, 8}, {6, 8}, {6, 16}};

    /** Ergebnis einer Messung: groesste Abweichung und Zahl der abweichenden Pixel. */
    private record Abweichung(int groesste, int pixel) { }

    private static Abweichung vergleiche(String endung, byte[] datei) throws DateiAbgelehnt {
        Graubild original = DekodierHilfe.grauOhneVorpruefung(endung, datei);
        Graubild kern = DekodierHilfe.grauKernbytes(endung, datei);
        assertEquals(original.grau().length, kern.grau().length);
        int groesste = 0;
        int pixel = 0;
        for (int i = 0; i < original.grau().length; i++) {
            int d = Math.abs((original.grau()[i] & 0xFF) - (kern.grau()[i] & 0xFF));
            groesste = Math.max(groesste, d);
            pixel += d > 0 ? 1 : 0;
        }
        return new Abweichung(groesste, pixel);
    }

    private static byte[] profil(int farbtyp, boolean linear) {
        boolean grau = farbtyp == 0 || farbtyp == 4;
        int raum = grau ? ColorSpace.CS_GRAY : linear ? ColorSpace.CS_LINEAR_RGB : ColorSpace.CS_sRGB;
        return ICC_Profile.getInstance(raum).getData();
    }

    private static List<Block> bloecke(String art, int farbtyp) {
        List<Block> l = new ArrayList<>();
        boolean alle = art.equals("alle");
        if (alle || art.equals("sRGB")) {
            for (int absicht = 0; absicht < 4; absicht++) {
                l.add(Block.von("sRGB", BildBaukasten.b(absicht)));
            }
        }
        if (alle || art.equals("gAMA")) {
            for (long g : GAMMA) {
                l.add(Block.von("gAMA", BildBaukasten.u32(g)));
            }
        }
        if (alle || art.equals("cHRM")) {
            l.add(Block.von("cHRM", BildBaukasten.cat(BildBaukasten.u32(20_000L), BildBaukasten.u32(60_000L),
                    BildBaukasten.u32(70_000L), BildBaukasten.u32(10_000L), BildBaukasten.u32(10_000L),
                    BildBaukasten.u32(80_000L), BildBaukasten.u32(5_000L), BildBaukasten.u32(5_000L))));
        }
        if (alle || art.equals("iCCP")) {
            l.add(BildBaukasten.iCCP("linear", profil(farbtyp, true)));
        }
        return l;
    }

    private static Png mitBloecken(int farbtyp, int bittiefe, List<Block> bloecke) {
        Png p = Png.neu(BREITE, HOEHE, farbtyp, bittiefe);
        for (Block b : bloecke) {
            if (farbtyp == 3) {
                p.vor("PLTE", b);
            } else {
                p.vor("IDAT", b);
            }
        }
        return p;
    }

    @Test
    void pngMitFarbangaben_wirdAusDenKernbytesGleichGedeutetWieAusDerDatei() throws DateiAbgelehnt {
        List<String> bericht = new ArrayList<>();
        bericht.add("Bericht T-7, N-67 Nr. 1: groesste Abweichung der Grauwerte (Original gegen Kernbytes), PNG");
        Map<String, Abweichung> abweichend = new LinkedHashMap<>();
        int faelle = 0;
        for (int[] f : FARBTYPEN) {
            for (String art : List.of("sRGB", "gAMA", "cHRM", "iCCP", "alle")) {
                byte[] datei = mitBloecken(f[0], f[1], bloecke(art, f[0])).bytes();
                Abweichung a = vergleiche("png", datei);
                String fall = "Farbtyp " + f[0] + " Bittiefe " + f[1] + " " + art;
                bericht.add(fall + ": groesste " + a.groesste() + ", abweichende Pixel " + a.pixel());
                faelle++;
                if (a.groesste() != 0) {
                    abweichend.put(fall, a);
                }
            }
        }
        bericht.add("Faelle " + faelle + ", davon mit Abweichung " + abweichend.size());
        DateiTestHilfe.schreibeMessung("bild-t7-farbangaben.txt", bericht);
        assertEquals(40, faelle);
        assertEquals(Map.of(), abweichend, "PNG: Weglassen von sRGB, gAMA, cHRM, iCCP aendert die Grauwerte nicht");
    }

    @Test
    void jpegMitFarbprofil_weichtNurAb_wennDerLeserDasProfilBenutzt() throws DateiAbgelehnt {
        List<String> bericht = new ArrayList<>();
        bericht.add("Bericht T-7, N-67 Nr. 1 (Zusatz): JPEG mit ICC-Profil, Original gegen Kernbytes");
        int groessteAlle = 0;
        int linearDreiKomponenten = -1;
        for (int komponenten : new int[] {1, 3}) {
            for (boolean linear : new boolean[] {false, true}) {
                Jpeg j = Jpeg.baseline(BREITE, HOEHE, komponenten);
                j.nachSoi(BildBaukasten.icc(profil(komponenten == 1 ? 0 : 2, linear)), 0);
                byte[] datei = j.bytes();
                assertEquals(1, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(datei), 0xE2), "ICC im Strom");
                Abweichung a = vergleiche("jpg", datei);
                bericht.add("JPEG Komponenten " + komponenten + (linear ? " Profil linear" : " Profil sRGB")
                        + ": groesste " + a.groesste() + ", abweichende Pixel " + a.pixel());
                groessteAlle = Math.max(groessteAlle, a.groesste());
                if (komponenten == 3 && linear) {
                    linearDreiKomponenten = a.groesste();
                }
            }
        }
        bericht.add("groesste Abweichung ueber alle JPEG-Faelle: " + groessteAlle);
        DateiTestHilfe.schreibeMessung("bild-t7-farbangaben-jpeg.txt", bericht);
        // Gegenprobe der Messung: Wo der Leser das Profil benutzt (Farbbild mit linearem Profil), sieht der Vergleich
        // die Abweichung; die uebrigen Faelle sind gleich. Das ist die Grenze G-119 auch fuer JPEG.
        assertTrue(linearDreiKomponenten > 0, "die Messung erkennt eine Abweichung: " + linearDreiKomponenten);
        assertEquals(linearDreiKomponenten, groessteAlle, "nur dieser Fall weicht ab");
    }
}
