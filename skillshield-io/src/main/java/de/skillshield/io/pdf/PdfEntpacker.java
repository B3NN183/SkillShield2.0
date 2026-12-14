package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.ByteArrayOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Entpackt einen Flate-Strom mit hartem Zaehler (datei-import-pdf D-14, D-15.6, AK-33; A-10). Die einzige Stelle
 * ausserhalb von {@code office}, die {@code java.util.zip} benutzt: nur {@code Inflater} (roh, nach eigener Pruefung
 * des zlib-Kopfes) und {@code DataFormatException}, genau ein roher Entpacker. Der Zaehler zaehlt die
 * tatsaechlich erzeugten Bytes, nie eine Angabe aus der Datei; er bricht ab, <em>bevor</em> mehr als Grenze plus ein
 * Byte erzeugt sind (G-71: Bomben). Der Zaehler ist nie hoeher als Grenze plus eins, die Ausgabe wird in Stuecken
 * erzeugt, die diese Schranke einhalten. Kein Text aus der Datei gelangt in eine Ausnahme.
 */
final class PdfEntpacker {

    private static final int STUECK = 65_536;

    private PdfEntpacker() { }

    /**
     * Entpackt {@code a[von, bis)} (zlib-Strom).
     *
     * @param grenze hoechste Zahl entpackter Bytes dieses Stroms; mehr ist M-10
     * @param gesamt {@code gesamt[0]} die bisher entpackten Bytes aller Stroeme (wird erhoeht), {@code gesamt[1]}
     *        die Grenze fuer alle Stroeme; mehr ist M-10
     * @param behalten ob die entpackten Bytes zurueckgegeben werden ({@code false}: nur zaehlen, Ergebnis
     *        {@code null})
     * @param frist die Frist, kooperativ geprueft je Stueck
     * @throws DateiAbgelehnt M-7 bei falschem Kopf, Voreinstellungswoerterbuch, kaputten oder abgeschnittenen Daten;
     *         M-10 bei Ueberschreiten einer der beiden Grenzen
     */
    static byte[] flate(byte[] a, int von, int bis, int grenze, long[] gesamt, boolean behalten, Frist frist)
            throws DateiAbgelehnt {
        if (von < 0 || bis > a.length || bis - von < 2) {
            throw ungueltig();
        }
        int cmf = a[von] & 0xFF;
        int flg = a[von + 1] & 0xFF;
        if ((cmf & 0x0F) != 8 || (cmf >> 4) > 7 || ((cmf << 8) | flg) % 31 != 0 || (flg & 0x20) != 0) {
            throw ungueltig();
        }
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(a, von + 2, bis - von - 2);
            ByteArrayOutputStream aus = behalten ? new ByteArrayOutputStream() : null;
            byte[] puffer = new byte[STUECK];
            long strom = 0;
            while (!inflater.finished()) {
                frist.pruefen();
                long platz = Math.min(puffer.length, Math.min(grenze + 1L - strom, gesamt[1] + 1L - gesamt[0]));
                int n = inflater.inflate(puffer, 0, (int) platz);
                if (n == 0 && !inflater.finished()) {
                    throw ungueltig();
                }
                strom += n;
                gesamt[0] += n;
                if (strom > grenze || gesamt[0] > gesamt[1]) {
                    throw new DateiAbgelehnt(Ablehnung.ARCHIVGRENZEN);
                }
                if (aus != null) {
                    aus.write(puffer, 0, n);
                }
            }
            return aus == null ? null : aus.toByteArray();
        } catch (DataFormatException e) {
            throw ungueltig();
        } finally {
            inflater.end();
        }
    }

    private static DateiAbgelehnt ungueltig() {
        return new DateiAbgelehnt(Ablehnung.UNGUELTIG);
    }
}
