package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.util.Arrays;

/**
 * Das Ergebnis der Vorpruefung (datei-import-screenshots D-20): die Art des Bildes, seine Masse und die Kernbytes,
 * eine Kopie des Bildes nur mit den Teilen, die das Dekodieren braucht. Metadaten, Textbloecke, Vorschaubilder,
 * Animationen und Bytes nach dem Bildende sind nicht darin. {@link #toString()} nennt nur Zahlen, nie Bytes.
 *
 * <p>Hier stehen auch die Massgrenzen (D-26, Kap. 8.1; je ein Test an der Grenze und an der Grenze plus eins): Breite
 * und Hoehe je mindestens {@link #MIN_KANTE} und hoechstens {@link #MAX_KANTE}, das ganze Bild hoechstens
 * {@link #MAX_PIXEL} Pixel (M-23, vor jedem Entpacken und Dekodieren; Grenze G-108). Gerechnet wird in {@code long}.
 * Die Kernbytes lassen Metadaten weg (Grenze G-109) und Farbangaben (Grenze G-119).
 *
 * @param art PNG oder JPEG
 * @param breite Breite in Pixeln, innerhalb der Grenzen
 * @param hoehe Hoehe in Pixeln, innerhalb der Grenzen
 * @param kernbytes die Kernbytes; die Fassade ueberschreibt sie nach Gebrauch ({@link #ueberschreiben()})
 */
record Kernbild(Art art, int breite, int hoehe, byte[] kernbytes) {

    /** Die Art des Bildes. Die Fassade ordnet sie dem Dateiformat zu. */
    enum Art { PNG, JPEG }

    /** Kleinste Breite und Hoehe in Pixeln (M-23). */
    static final int MIN_KANTE = 20;
    /** Groesste Breite und Hoehe in Pixeln (M-23). */
    static final int MAX_KANTE = 10_000;
    /** Groesste Pixelzahl, Breite mal Hoehe (M-23). */
    static final long MAX_PIXEL = 25_000_000L;

    /**
     * Prueft die Masse aus dem Kopf. Die Werte kommen als vorzeichenlose Zahl in {@code long}, damit ein Kopf mit
     * Werten ab 2 hoch 31 nie als negative Zahl gelesen wird. Breite oder Hoehe 0 prueft die Vorpruefung selbst
     * (M-7), nicht diese Methode.
     *
     * @throws DateiAbgelehnt M-23, wenn eine Kante ausserhalb von {@link #MIN_KANTE} bis {@link #MAX_KANTE} liegt oder
     *         die Pixelzahl {@link #MAX_PIXEL} uebersteigt
     */
    static void masseAbpruefen(long breite, long hoehe) throws DateiAbgelehnt {
        boolean kanteOk = breite >= MIN_KANTE && breite <= MAX_KANTE && hoehe >= MIN_KANTE && hoehe <= MAX_KANTE;
        if (!kanteOk || breite * hoehe > MAX_PIXEL) {
            throw new DateiAbgelehnt(Ablehnung.BILDMASSE);
        }
    }

    /** Ueberschreibt die Kernbytes mit 0 (S-6: nach Gebrauch nichts im Arbeitsspeicher lassen). */
    void ueberschreiben() {
        Arrays.fill(kernbytes, (byte) 0);
    }

    @Override
    public String toString() {
        return "Kernbild[" + art + ", " + breite + " x " + hoehe + ", " + kernbytes.length + " Byte]";
    }
}
