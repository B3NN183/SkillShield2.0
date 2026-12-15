package de.skillshield.io.bild;

import de.skillshield.io.bild.BildBaukasten.Eintrag;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Zweihundert verfaelschte gueltige Pruefbilder (datei-import-screenshots T-3, AK-40, Plan Kap. 10): feste Startzahl,
 * je Datei eine gueltige kleine PNG- oder JPEG-Datei aus dem Baukasten (ohne das Bildpaket des JDK) und genau ein
 * zufaelliger Eingriff in Kopf, Bloecke oder Daten. Es gibt keinen Sollwert je Datei: Eine veraenderte Datei kann noch
 * gueltig sein; verlangt wird nur, dass das Produkt jede Datei laedt oder mit genau einer Meldung ablehnt (AK-40).
 * Jede Datei unterscheidet sich von ihrer Vorlage und ist hoechstens eine Mebibyte gross.
 */
final class ZufallsBilder {

    /** Startzahl des Zufallsgenerators (AK-40, Plan Kap. 10). */
    static final long STARTZAHL = 20261215L;
    /** Zahl der Dateien. */
    static final int ANZAHL = 200;

    /**
     * Eine verfaelschte Datei.
     *
     * @param nr laufende Nummer (ab 1)
     * @param vorlage Name der gueltigen Vorlage
     * @param art Art des Eingriffs
     * @param endung Endung, unter der die Datei geladen wird
     * @param bytes die verfaelschte Datei
     * @param original die gueltige Vorlage
     */
    record ZufallsBild(int nr, String vorlage, String art, String endung, byte[] bytes, byte[] original) { }

    private record Vorlage(String name, String endung, byte[] bytes) { }

    private ZufallsBilder() { }

    private static List<Vorlage> vorlagen() {
        List<Vorlage> v = new ArrayList<>();
        v.add(new Vorlage("png-grau-8", "png", Png.neu(40, 30, 0, 8).bytes()));
        v.add(new Vorlage("png-rgb-8", "png", Png.neu(40, 30, 2, 8).bytes()));
        v.add(new Vorlage("png-palette-4", "png", Png.neu(40, 30, 3, 4).bytes()));
        v.add(new Vorlage("png-rgba-16", "png", Png.neu(40, 30, 6, 16).bytes()));
        v.add(new Vorlage("png-grau-1", "png", Png.neu(40, 30, 0, 1).bytes()));
        v.add(new Vorlage("png-adam7-rgb", "png", Png.neu(40, 30, 2, 8, 1).bytes()));
        v.add(new Vorlage("png-mit-text", "png", Png.neu(40, 30, 0, 8)
                .zusatz(BildBaukasten.tEXt("Titel", "Pruefbild")).zusatz(BildBaukasten.zTXt("Notiz", "Pruefbild"))
                .bytes()));
        v.add(new Vorlage("png-drei-idat", "png", Png.neu(64, 64, 2, 8).idatTeile(3).bytes()));
        v.add(new Vorlage("jpeg-grau", "jpg", Jpeg.baseline(40, 30, 1).bytes()));
        v.add(new Vorlage("jpeg-ycbcr", "jpg", Jpeg.baseline(40, 30, 3).bytes()));
        v.add(new Vorlage("jpeg-progressiv", "jpg", Jpeg.progressiv(40, 30, 3).bytes()));
        Jpeg meta = Jpeg.baseline(40, 30, 1);
        meta.nachSoi(BildBaukasten.com("Pruefbild"), 0);
        meta.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(List.of(Eintrag.text(0x010E, "Pruefbild")), List.of(),
                List.of(), null)), 0);
        meta.nachSoi(BildBaukasten.jfif(), 0);
        v.add(new Vorlage("jpeg-mit-metadaten", "jpg", meta.bytes()));
        return v;
    }

    private static final String[] ARTEN = {"kopf-bytes", "bytes", "abschneiden", "bereich-loeschen", "bytes-einfuegen",
        "bits-kippen", "bereich-verdoppeln", "bereich-nullen", "bloecke-tauschen"};

    private static byte[] eingriff(int art, byte[] d, Random r) {
        byte[] x = d.clone();
        switch (art) {
            case 0 -> {
                int n = 1 + r.nextInt(3);
                for (int i = 0; i < n; i++) {
                    x[r.nextInt(Math.min(64, x.length))] = (byte) r.nextInt(256);
                }
                return x;
            }
            case 1 -> {
                int n = 1 + r.nextInt(3);
                for (int i = 0; i < n; i++) {
                    x[r.nextInt(x.length)] = (byte) r.nextInt(256);
                }
                return x;
            }
            case 2 -> {
                return Arrays.copyOf(x, 1 + r.nextInt(x.length - 1));
            }
            case 3 -> {
                int n = 1 + r.nextInt(32);
                int von = r.nextInt(x.length - n);
                byte[] y = new byte[x.length - n];
                System.arraycopy(x, 0, y, 0, von);
                System.arraycopy(x, von + n, y, von, x.length - von - n);
                return y;
            }
            case 4 -> {
                int n = 1 + r.nextInt(32);
                int pos = r.nextInt(x.length);
                byte[] neu = new byte[n];
                r.nextBytes(neu);
                return BildBaukasten.cat(Arrays.copyOf(x, pos), neu, Arrays.copyOfRange(x, pos, x.length));
            }
            case 5 -> {
                int n = 1 + r.nextInt(8);
                for (int i = 0; i < n; i++) {
                    x[r.nextInt(x.length)] ^= (byte) (1 << r.nextInt(8));
                }
                return x;
            }
            case 6 -> {
                int n = 1 + r.nextInt(Math.min(64, x.length - 1));
                int von = r.nextInt(x.length - n);
                return BildBaukasten.cat(Arrays.copyOf(x, von + n), Arrays.copyOfRange(x, von, x.length));
            }
            case 7 -> {
                int n = 1 + r.nextInt(16);
                int von = r.nextInt(x.length - n);
                Arrays.fill(x, von, von + n, (byte) 0);
                return x;
            }
            default -> {
                return tauscheBloecke(x, r);
            }
        }
    }

    /** Tauscht bei PNG zwei Bloecke; bei anderen Dateien (weniger als drei Bloecke) zwei gleich lange Bereiche. */
    private static byte[] tauscheBloecke(byte[] x, Random r) {
        List<BildRohleser.PngBlock> bl = BildRohleser.pngBloecke(x);
        if (bl.size() < 3) {
            int n = Math.min(16, x.length / 4);
            int a = r.nextInt(x.length / 2 - n + 1);
            int c = x.length / 2 + r.nextInt(x.length / 2 - n + 1);
            byte[] y = x.clone();
            System.arraycopy(x, c, y, a, n);
            System.arraycopy(x, a, y, c, n);
            return y;
        }
        int i = r.nextInt(bl.size() - 1);
        int j = i + 1 + r.nextInt(bl.size() - 1 - i);
        List<byte[]> teile = new ArrayList<>();
        for (BildRohleser.PngBlock b : bl) {
            teile.add(Arrays.copyOfRange(x, b.offset(), b.offset() + 12 + (int) b.laenge()));
        }
        byte[] tmp = teile.get(i);
        teile.set(i, teile.get(j));
        teile.set(j, tmp);
        byte[][] alle = new byte[teile.size() + 1][];
        alle[0] = BildBaukasten.PNG_KENNUNG;
        for (int k = 0; k < teile.size(); k++) {
            alle[k + 1] = teile.get(k);
        }
        return BildBaukasten.cat(alle);
    }

    /** Alle zweihundert Dateien in fester Reihenfolge. */
    static List<ZufallsBild> alle() {
        List<Vorlage> vorlagen = vorlagen();
        Random r = new Random(STARTZAHL);
        List<ZufallsBild> l = new ArrayList<>();
        for (int nr = 1; nr <= ANZAHL; nr++) {
            Vorlage v = vorlagen.get(r.nextInt(vorlagen.size()));
            int art = r.nextInt(ARTEN.length);
            byte[] d = eingriff(art, v.bytes(), r);
            if (Arrays.equals(d, v.bytes())) {
                d[0] ^= 0x01;
            }
            l.add(new ZufallsBild(nr, v.name(), ARTEN[art], v.endung(), d, v.bytes()));
        }
        return l;
    }
}
