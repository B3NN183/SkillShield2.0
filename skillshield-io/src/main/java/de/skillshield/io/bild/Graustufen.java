package de.skillshield.io.bild;

import java.awt.image.BufferedImage;
import java.util.Arrays;

/**
 * Graustufen und feste Vergroesserung vor der Texterkennung (datei-import-screenshots D-22, N-43, N-56 Nr. 1; AK-13;
 * Grenzen G-117 und G-118). Rein, ohne Bibliothek ausser dem Bildtyp des JDK. Die Rechnung ist ganzzahlig und damit
 * wiederholbar.
 *
 * <p>Je Pixel aus {@code getRGB} (sRGB, 8 Bit): Helligkeit {@code (299 R + 587 G + 114 B + 500) / 1000}, mit dem
 * Alphawert {@code a} auf Weiss gemischt: {@code (Y * a + 255 * (255 - a) + 127) / 255}. Farbinformation geht verloren
 * (G-117). Danach die Vergroesserung um den Faktor {@link #faktor(int, int)}: bilinear in Ganzzahlen mit 8 Bit
 * Nachkomma, auf die Pixelmitte bezogen. Kein Rand, keine Kontraststreckung, kein eigenes Invertieren (N-43 Nr. 3,
 * N-53). Der Faktor ist {@link #WUNSCH_FAKTOR}; passt das vergroesserte Bild nicht in {@link Kernbild#MAX_PIXEL},
 * gilt der groesste passende Faktor, mindestens 1 (G-118). Geprueft wird vor der Rechnung, gerechnet wird in
 * {@code long}. Die Frist wird je Zeile geprueft ({@link Frist.Abgelaufen}).
 */
final class Graustufen {

    /** Der Faktor der Vergroesserung nach der Messung von T-5 (N-35): 2. */
    static final int WUNSCH_FAKTOR = 2;

    private static final int GEWICHT_ROT = 299;
    private static final int GEWICHT_GRUEN = 587;
    private static final int GEWICHT_BLAU = 114;
    private static final int GEWICHT_SUMME = 1000;
    private static final int GEWICHT_RUNDUNG = 500;
    private static final int WEISS = 255;
    private static final int ALPHA_RUNDUNG = 127;
    private static final int NACHKOMMA_BITS = 8;
    private static final int NACHKOMMA_EINS = 1 << NACHKOMMA_BITS;
    private static final int NACHKOMMA_MASKE = NACHKOMMA_EINS - 1;
    private static final int RUNDUNG_ZWEI_BILINEAR = 1 << (2 * NACHKOMMA_BITS - 1);
    private static final int ALPHA_SHIFT = 24;
    private static final int ROT_SHIFT = 16;
    private static final int GRUEN_SHIFT = 8;
    private static final int KANAL = 0xFF;
    private static final String FEHLER_FAKTOR = "Faktor ausserhalb des erlaubten Bereichs";

    /**
     * Ein Graubild: ein Byte je Pixel, Zeilenlaenge gleich Breite. {@link #toString()} nennt nur die Masse.
     *
     * @param grau die Grauwerte; der Aufrufer ueberschreibt sie nach Gebrauch ({@link #ueberschreiben()}, S-6)
     * @param breite Breite in Pixeln
     * @param hoehe Hoehe in Pixeln
     */
    record Graubild(byte[] grau, int breite, int hoehe) {

        /** Ueberschreibt die Grauwerte mit 0. */
        void ueberschreiben() {
            Arrays.fill(grau, (byte) 0);
        }

        @Override
        public String toString() {
            return "Graubild[" + breite + " x " + hoehe + "]";
        }
    }

    private Graustufen() { }

    /**
     * Der Faktor, der wirklich gilt: der groesste aus {@link #WUNSCH_FAKTOR} abwaerts mit Breite mal Hoehe mal Faktor
     * zum Quadrat hoechstens {@link Kernbild#MAX_PIXEL}, mindestens 1. Die Rechnung laeuft in {@code long}.
     */
    static int faktor(int breite, int hoehe) {
        long pixel = (long) breite * hoehe;
        int f = WUNSCH_FAKTOR;
        while (f > 1 && !passt(pixel, f)) {
            f--;
        }
        return f;
    }

    /** Ob {@code pixel} mal {@code f} zum Quadrat hoechstens {@link Kernbild#MAX_PIXEL} ergibt (ohne Ueberlauf). */
    private static boolean passt(long pixel, int f) {
        return pixel <= Kernbild.MAX_PIXEL / ((long) f * f);
    }

    /**
     * Wandelt das Bild in Graustufen und vergroessert es um {@code faktor}.
     *
     * @param bild das dekodierte Bild
     * @param faktor der Faktor, hoechstens {@link #WUNSCH_FAKTOR}, mindestens 1 und so, dass das Ergebnis hoechstens
     *        {@link Kernbild#MAX_PIXEL} Pixel hat (in der Regel {@link #faktor(int, int)})
     * @param frist die Frist der Verarbeitung
     * @throws IllegalArgumentException wenn der Faktor ausserhalb des Bereichs liegt oder zu viele Pixel ergaebe;
     *         die Meldung ist fest
     * @throws Frist.Abgelaufen wenn die Frist ablaeuft
     */
    static Graubild aus(BufferedImage bild, int faktor, Frist frist) {
        int breite = bild.getWidth();
        int hoehe = bild.getHeight();
        if (faktor < 1 || faktor > WUNSCH_FAKTOR || !passt((long) breite * hoehe, faktor)) {
            throw new IllegalArgumentException(FEHLER_FAKTOR);
        }
        byte[] grau = new byte[Math.multiplyExact(breite, hoehe)];
        int[] zeile = new int[breite];
        Graubild ergebnis = null;
        try {
            for (int y = 0; y < hoehe; y++) {
                frist.pruefen();
                bild.getRGB(0, y, breite, 1, zeile, 0, breite);
                for (int x = 0; x < breite; x++) {
                    grau[y * breite + x] = (byte) grauwert(zeile[x]);
                }
            }
            ergebnis = faktor == 1 ? new Graubild(grau, breite, hoehe)
                    : vergroessert(new Graubild(grau, breite, hoehe), faktor, frist);
            return ergebnis;
        } finally {
            // S-6: Zeilenpuffer immer, das Zwischenbild bei Vergroesserung und im Fehlerweg (dort auch das Ergebnis)
            Arrays.fill(zeile, 0);
            if (ergebnis == null || faktor != 1) {
                Arrays.fill(grau, (byte) 0);
            }
        }
    }

    /** Der Grauwert eines Pixels als ARGB-Zahl: Helligkeit, mit dem Alphawert auf Weiss gemischt. */
    static int grauwert(int argb) {
        int a = argb >>> ALPHA_SHIFT;
        int helligkeit = (GEWICHT_ROT * ((argb >> ROT_SHIFT) & KANAL) + GEWICHT_GRUEN * ((argb >> GRUEN_SHIFT) & KANAL)
                + GEWICHT_BLAU * (argb & KANAL) + GEWICHT_RUNDUNG) / GEWICHT_SUMME;
        return (helligkeit * a + WEISS * (WEISS - a) + ALPHA_RUNDUNG) / WEISS;
    }

    /** Position im Quellbild in Pixelmitte mit 8 Bit Nachkomma, auf den Bildbereich begrenzt. */
    private static int quellePosition(int ziel, int faktor, int kante) {
        long s = ((2L * ziel + 1) * NACHKOMMA_EINS) / (2L * faktor) - NACHKOMMA_EINS / 2;
        return (int) Math.max(0L, Math.min((kante - 1L) * NACHKOMMA_EINS, s));
    }

    private static Graubild vergroessert(Graubild g, int f, Frist frist) {
        int b = g.breite();
        int h = g.hoehe();
        int nb = b * f;
        int nh = h * f;
        byte[] aus = new byte[Math.multiplyExact(nb, nh)];
        int[] x0 = new int[nb];
        int[] x1 = new int[nb];
        int[] fx = new int[nb];
        for (int x = 0; x < nb; x++) {
            int s = quellePosition(x, f, b);
            x0[x] = s >> NACHKOMMA_BITS;
            x1[x] = Math.min(b - 1, x0[x] + 1);
            fx[x] = s & NACHKOMMA_MASKE;
        }
        byte[] p = g.grau();
        boolean fertig = false;
        try {
            for (int y = 0; y < nh; y++) {
                frist.pruefen();
                int s = quellePosition(y, f, h);
                int y0 = s >> NACHKOMMA_BITS;
                int y1 = Math.min(h - 1, y0 + 1);
                int fy = s & NACHKOMMA_MASKE;
                for (int x = 0; x < nb; x++) {
                    int links0 = p[y0 * b + x0[x]] & KANAL;
                    int rechts0 = p[y0 * b + x1[x]] & KANAL;
                    int links1 = p[y1 * b + x0[x]] & KANAL;
                    int rechts1 = p[y1 * b + x1[x]] & KANAL;
                    int oben = links0 * (NACHKOMMA_EINS - fx[x]) + rechts0 * fx[x];
                    int unten = links1 * (NACHKOMMA_EINS - fx[x]) + rechts1 * fx[x];
                    aus[y * nb + x] = (byte) ((oben * (NACHKOMMA_EINS - fy) + unten * fy + RUNDUNG_ZWEI_BILINEAR)
                            >> (2 * NACHKOMMA_BITS));
                }
            }
            fertig = true;
            return new Graubild(aus, nb, nh);
        } finally {
            if (!fertig) {
                Arrays.fill(aus, (byte) 0);
            }
        }
    }
}
