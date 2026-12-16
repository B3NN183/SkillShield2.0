package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Entpackt zlib-Stroeme der PNG-Vorpruefung nur zum Zaehlen (datei-import-screenshots D-20, AK-36; Muster
 * {@code PdfEntpacker}). Die einzige Datei dieses Pakets mit {@code Inflater} und {@code DataFormatException}, genau
 * ein Entpacker. Die Ausgabe wird nie behalten. Der Zaehler zaehlt die tatsaechlich erzeugten Bytes, nie eine Angabe
 * aus der Datei, und bricht ab, <em>bevor</em> mehr als die Grenze plus ein Byte erzeugt sind. Der Strom wird mit
 * zlib-Kopf und Adler-32-Pruefsumme gelesen (das prueft der Entpacker selbst); ein Voreinstellungswoerterbuch ist M-7.
 * Kein Text aus der Datei gelangt in eine Ausnahme. Die Frist wird je Stueck von 64 KiB geprueft.
 *
 * <p>Bekannte Grenze: G-115 (strenger Bildaufbau: eine abweichende entpackte Laenge, ein Filterbyte ueber 4 oder ein
 * Nebenblock ueber der Grenze wird abgelehnt, auch wenn ein nachsichtiges Programm das Bild zeigt).
 */
final class PngEntpacker {

    private static final int STUECK = 65_536;
    /** Das hoechste gueltige Filterbyte der PNG-Norm (0 bis 4). */
    private static final int HOECHSTER_FILTER = 4;

    private PngEntpacker() { }

    /**
     * Zaehlt die Bilddaten ({@code IDAT}): Sie muessen entpackt genau so lang sein, wie die Masse verlangen, und jede
     * Zeile beginnt mit einem Filterbyte von 0 bis 4.
     *
     * @param a die ganze Datei
     * @param teile die {@code IDAT}-Nutzlasten in Dateireihenfolge als {@code {von, bis}} (bis ausgenommen)
     * @param durchgaenge je Durchgang {@code {Zeilenlaenge samt Filterbyte, Zeilenzahl}}; die Summe der Produkte ist
     *        die Soll-Laenge; Durchgaenge ohne Zeilen fehlen
     * @param frist die Frist, kooperativ geprueft je Stueck
     * @throws DateiAbgelehnt M-7 bei falschem Kopf, Voreinstellungswoerterbuch, falscher Pruefsumme, abgeschnittenen
     *         Daten, mehr oder weniger Bytes als Soll, Bytes nach dem Stromende und einem Filterbyte ueber 4
     */
    static void zaehlen(byte[] a, int[][] teile, long[][] durchgaenge, Frist frist) throws DateiAbgelehnt {
        long soll = 0;
        for (long[] d : durchgaenge) {
            soll += d[0] * d[1];
        }
        entpacken(a, teile, soll, durchgaenge, true, frist);
    }

    /**
     * Zaehlt einen komprimierten Nebenblock ({@code iCCP}, {@code zTXt}, {@code iTXt}); der Block wird verworfen und
     * erreicht den Dekoder nie. Ein Strom, der sich nicht entpacken laesst, bleibt ohne Folge (nichts davon wird
     * gelesen); nur die Ueberschreitung der Grenze ist M-7.
     *
     * @return die Zahl der erzeugten Bytes (hoechstens {@code grenze})
     * @throws DateiAbgelehnt M-7, wenn mehr als {@code grenze} Bytes entstehen wuerden
     */
    static long nebenblock(byte[] a, int von, int bis, long grenze, Frist frist) throws DateiAbgelehnt {
        return entpacken(a, new int[][] {{von, bis}}, grenze, null, false, frist);
    }

    private static long entpacken(byte[] a, int[][] teile, long grenze, long[][] durchgaenge, boolean streng,
            Frist frist) throws DateiAbgelehnt {
        Inflater inflater = new Inflater();
        long strom = 0;
        try {
            Filterpruefer filter = durchgaenge == null ? null : new Filterpruefer(durchgaenge);
            byte[] puffer = new byte[STUECK];
            int naechster = 0;
            while (!inflater.finished()) {
                frist.pruefen();
                if (inflater.needsDictionary()) {
                    return abbruch(streng, strom);
                }
                if (inflater.needsInput()) {
                    while (naechster < teile.length && teile[naechster][1] <= teile[naechster][0]) {
                        naechster++;
                    }
                    if (naechster >= teile.length) {
                        return abbruch(streng, strom);
                    }
                    int[] teil = teile[naechster++];
                    inflater.setInput(a, teil[0], teil[1] - teil[0]);
                    continue;
                }
                int platz = (int) Math.min(puffer.length, grenze + 1L - strom);
                int n = inflater.inflate(puffer, 0, platz);
                strom += n;
                if (strom > grenze) {
                    throw ungueltig();
                }
                if (n == 0 && !inflater.finished() && !inflater.needsInput() && !inflater.needsDictionary()) {
                    return abbruch(streng, strom);
                }
                if (filter != null) {
                    filter.pruefen(puffer, n);
                }
            }
            if (streng) {
                endePruefen(teile, naechster, inflater.getRemaining(), strom, grenze);
            }
            return strom;
        } catch (DataFormatException e) {
            return abbruch(streng, strom);
        } finally {
            inflater.end();
        }
    }

    /** Strenge Stroeme (Bilddaten) sind hier abgelehnt, tolerante (Nebenbloecke) enden mit dem Stand. */
    private static long abbruch(boolean streng, long strom) throws DateiAbgelehnt {
        if (streng) {
            throw ungueltig();
        }
        return strom;
    }

    /** Nach dem Stromende: genau die Soll-Laenge, kein Rest im Eingabeteil, kein weiterer nicht leerer Teil. */
    private static void endePruefen(int[][] teile, int naechster, int rest, long strom, long soll)
            throws DateiAbgelehnt {
        boolean weitere = false;
        for (int i = naechster; i < teile.length; i++) {
            weitere |= teile[i][1] > teile[i][0];
        }
        if (strom != soll || rest > 0 || weitere) {
            throw ungueltig();
        }
    }

    private static DateiAbgelehnt ungueltig() {
        return new DateiAbgelehnt(Ablehnung.UNGUELTIG);
    }

    /** Prueft in der Ausgabe jedes Filterbyte (erstes Byte jeder Zeile) auf 0 bis 4, ohne die Ausgabe zu behalten. */
    private static final class Filterpruefer {

        private final long[][] durchgaenge;
        private int index;
        private long zeilenRest;
        private long zeilenLaenge;
        private long imRest;

        Filterpruefer(long[][] durchgaenge) {
            this.durchgaenge = durchgaenge;
            this.index = -1;
            weiter();
        }

        private void weiter() {
            index++;
            if (index < durchgaenge.length) {
                zeilenLaenge = durchgaenge[index][0];
                zeilenRest = durchgaenge[index][1];
                imRest = zeilenLaenge;
            } else {
                zeilenRest = 0;
            }
        }

        void pruefen(byte[] puffer, int n) throws DateiAbgelehnt {
            int pos = 0;
            while (pos < n) {
                if (zeilenRest <= 0) {
                    throw ungueltig();
                }
                if (imRest == zeilenLaenge && (puffer[pos] & 0xFF) > HOECHSTER_FILTER) {
                    throw ungueltig();
                }
                long nimm = Math.min(imRest, (long) n - pos);
                pos += (int) nimm;
                imRest -= nimm;
                if (imRest == 0) {
                    zeilenRest--;
                    imRest = zeilenLaenge;
                    if (zeilenRest == 0) {
                        weiter();
                    }
                }
            }
        }
    }
}
