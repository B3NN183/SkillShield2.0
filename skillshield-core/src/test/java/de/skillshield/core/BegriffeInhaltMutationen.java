package de.skillshield.core;

import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Veraenderungen von Inhalten des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-9): 10 000
 * Veraenderungen von Inhalt E1 und vom 500er-Inhalt (abwechselnd) mit festem Seed. Acht Arten reihum: Byte aendern,
 * Byte einfuegen, Byte loeschen, Abschneiden, Zeile verdoppeln, Zeile loeschen, zwei Zeilen vertauschen und ein
 * Byte durch ein Zeichen aus Sonderzeichen und Steuerzeichen ersetzen. Die Klasse liefert nur die Bytefolgen; ob ein
 * Inhalt besteht, entscheidet die Pruefung (Referenz oder Produkt). Ab Abnahme von T-2 eingefroren (Plan, Kapitel
 * 6.2). Die Inhalte sind erfunden; {@code toString()} nennt keinen Inhalt.
 */
public final class BegriffeInhaltMutationen {

    public static final long SEED = 20261207L;
    public static final int ANZAHL = 10_000;

    public static final String BYTE_AENDERN = "BYTE_AENDERN";
    public static final String BYTE_EINFUEGEN = "BYTE_EINFUEGEN";
    public static final String BYTE_LOESCHEN = "BYTE_LOESCHEN";
    public static final String ABSCHNEIDEN = "ABSCHNEIDEN";
    public static final String ZEILE_DOPPELN = "ZEILE_DOPPELN";
    public static final String ZEILE_LOESCHEN = "ZEILE_LOESCHEN";
    public static final String ZEILEN_VERTAUSCHEN = "ZEILEN_VERTAUSCHEN";
    public static final String ZEICHEN_ERSETZEN = "ZEICHEN_ERSETZEN";

    /** Die Arten in der Reihenfolge der Verteilung (Index = laufende Nummer modulo 8). */
    public static final List<String> ARTEN = List.of(BYTE_AENDERN, BYTE_EINFUEGEN, BYTE_LOESCHEN, ABSCHNEIDEN,
            ZEILE_DOPPELN, ZEILE_LOESCHEN, ZEILEN_VERTAUSCHEN, ZEICHEN_ERSETZEN);

    private static final int[] SONDER = {0x20, 0x09, 0x2E, 0x3A, 0x2F, 0x23, 0x2D, 0x5F, 0x5B, 0x5D, 0x3D, 0x0D, 0x0A,
        0x00, 0x7F, 0xC3, 0xFF};

    /**
     * Ergebnis eines Laufs.
     *
     * @param inhalte die veraenderten Inhalte
     * @param jeArt   Zahl der Veraenderungen je Art in der Reihenfolge von {@link #ARTEN}
     * @param jeQuelle Zahl der Veraenderungen von E1 (Index 0) und vom 500er-Inhalt (Index 1)
     */
    public record Lauf(List<byte[]> inhalte, int[] jeArt, int[] jeQuelle) {
        @Override
        public String toString() {
            return "Lauf";
        }
    }

    private BegriffeInhaltMutationen() {
    }

    /** Erzeugt {@link #ANZAHL} Veraenderungen mit dem festen Seed. */
    public static Lauf lauf() {
        return lauf(SEED, ANZAHL);
    }

    /** Erzeugt {@code anzahl} Veraenderungen; ein kleinerer Lauf ist ein Praefix des vollen Laufs. */
    public static Lauf lauf(long seed, int anzahl) {
        Random r = new Random(seed);
        byte[] e1 = EigeneBegriffeTestdaten.e1();
        byte[] gross = EigeneBegriffeTestdaten.inhalt500();
        List<byte[]> liste = new ArrayList<>(anzahl);
        int[] jeArt = new int[ARTEN.size()];
        int[] jeQuelle = new int[2];
        for (int i = 0; i < anzahl; i++) {
            int art = i % ARTEN.size();
            int quelle = (i / ARTEN.size()) % 2;
            jeArt[art]++;
            jeQuelle[quelle]++;
            byte[] basis = quelle == 0 ? e1 : gross;
            liste.add(veraendere(r, basis, ARTEN.get(art)));
        }
        return new Lauf(List.copyOf(liste), jeArt, jeQuelle);
    }

    private static byte[] veraendere(Random r, byte[] b, String art) {
        switch (art) {
            case BYTE_AENDERN: {
                byte[] c = b.clone();
                c[r.nextInt(c.length)] ^= (byte) (1 << r.nextInt(8));
                return c;
            }
            case BYTE_EINFUEGEN: {
                int pos = r.nextInt(b.length + 1);
                byte[] c = new byte[b.length + 1];
                System.arraycopy(b, 0, c, 0, pos);
                c[pos] = (byte) r.nextInt(256);
                System.arraycopy(b, pos, c, pos + 1, b.length - pos);
                return c;
            }
            case BYTE_LOESCHEN: {
                int pos = r.nextInt(b.length);
                byte[] c = new byte[b.length - 1];
                System.arraycopy(b, 0, c, 0, pos);
                System.arraycopy(b, pos + 1, c, pos, b.length - pos - 1);
                return c;
            }
            case ABSCHNEIDEN: {
                byte[] c = new byte[r.nextInt(b.length)];
                System.arraycopy(b, 0, c, 0, c.length);
                return c;
            }
            case ZEILE_DOPPELN: {
                List<byte[]> z = zeilen(b);
                int i = r.nextInt(z.size());
                z.add(i, z.get(i));
                return zusammen(z);
            }
            case ZEILE_LOESCHEN: {
                List<byte[]> z = zeilen(b);
                z.remove(r.nextInt(z.size()));
                return zusammen(z);
            }
            case ZEILEN_VERTAUSCHEN: {
                List<byte[]> z = zeilen(b);
                Collections.swap(z, r.nextInt(z.size()), r.nextInt(z.size()));
                return zusammen(z);
            }
            default: {
                byte[] c = b.clone();
                c[r.nextInt(c.length)] = (byte) SONDER[r.nextInt(SONDER.length)];
                return c;
            }
        }
    }

    /** Zerlegt an den LF-Bytes; jede Zeile behaelt ihr LF (die letzte hat es, wenn die Eingabe damit endet). */
    private static List<byte[]> zeilen(byte[] b) {
        List<byte[]> liste = new ArrayList<>();
        int von = 0;
        for (int i = 0; i < b.length; i++) {
            if (b[i] == '\n') {
                byte[] z = new byte[i + 1 - von];
                System.arraycopy(b, von, z, 0, z.length);
                liste.add(z);
                von = i + 1;
            }
        }
        if (von < b.length) {
            byte[] z = new byte[b.length - von];
            System.arraycopy(b, von, z, 0, z.length);
            liste.add(z);
        }
        return liste;
    }

    private static byte[] zusammen(List<byte[]> zeilen) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] z : zeilen) {
            out.write(z, 0, z.length);
        }
        return out.toByteArray();
    }
}
