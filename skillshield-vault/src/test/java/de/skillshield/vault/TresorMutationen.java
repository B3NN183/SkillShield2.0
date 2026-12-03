package de.skillshield.vault;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Erzeuger der veraenderten Dateien (tresor-grundlage T-2, Plan 7.3; AK-18, AK-21). Ausgangspunkt ist eine gueltige
 * Tresordatei (der Formatvektor); jede Mutation unterscheidet sich von der Vorlage.
 *
 * <p>{@link #zufaellig(byte[])}: genau {@link #ANZAHL} Mutationen mit dem festen {@link #SEED} ({@link Random} ist
 * in seinem Algorithmus festgelegt, die Folge ist auf jedem JDK gleich). Die Art folgt der Nummer reihum, je Art also
 * {@code ANZAHL / 5} Mutationen: {@link Art#BYTE_AENDERN} (ein Byte mit einem Wert 1 bis 255 per XOR geaendert),
 * {@link Art#BYTE_EINFUEGEN}, {@link Art#BYTE_LOESCHEN}, {@link Art#ABSCHNEIDEN} (neue Laenge 0 bis Ende minus 1) und
 * {@link Art#KOPFFELD_SETZEN} (ein ganzes Kopffeld gezielt auf einen Grenz- oder Zufallswert gesetzt, auch auf Werte,
 * die die Strukturpruefung bestehen). Entsteht dieselbe Datei wie die Vorlage, wird neu gezogen.
 *
 * <p>{@link #jedesByteDreiAenderungen(byte[])}: fuer jedes Byte der Vorlage je eine Datei mit XOR 01, 80 und FF
 * (AK-18). Beide Listen sind ab Abnahme von T-2 eingefroren; ihre Siegel stehen in {@code TresorPruefstandTest}.
 */
public final class TresorMutationen {

    /** Fester Seed (Plan 6.2: nie aendern). */
    public static final long SEED = 20_261_203L;
    /** Zahl der zufaelligen Mutationen. */
    public static final int ANZAHL = 10_000;

    /** Art der Mutation. */
    public enum Art { BYTE_AENDERN, BYTE_EINFUEGEN, BYTE_LOESCHEN, ABSCHNEIDEN, KOPFFELD_SETZEN }

    /** Eine Mutation; {@code toString()} nennt nur Nummer und Art, keinen Inhalt. */
    public record Mutation(int nummer, Art art, byte[] datei) {
        @Override
        public String toString() {
            return "Mutation[" + nummer + ", " + art + "]";
        }
    }

    // Kopffelder (Offset, Laenge): Kennung, Version, Verfahren, Iterationszahl, Salt, Nonce, Chiffratlaenge
    private static final int[][] FELDER = {{0, 8}, {8, 2}, {10, 1}, {11, 4}, {15, 16}, {31, 12}, {43, 4}};

    private TresorMutationen() {
    }

    /** Die 10 000 zufaelligen Mutationen der Vorlage in fester Reihenfolge. */
    public static List<Mutation> zufaellig(byte[] vorlage) {
        Random zufall = new Random(SEED);
        Art[] arten = Art.values();
        List<Mutation> liste = new ArrayList<>(ANZAHL);
        for (int i = 0; i < ANZAHL; i++) {
            Art art = arten[i % arten.length];
            byte[] datei;
            do {
                datei = erzeuge(art, vorlage, zufall);
            } while (Arrays.equals(datei, vorlage));
            liste.add(new Mutation(i, art, datei));
        }
        return liste;
    }

    private static byte[] erzeuge(Art art, byte[] vorlage, Random zufall) {
        switch (art) {
            case BYTE_AENDERN: {
                byte[] b = vorlage.clone();
                int pos = zufall.nextInt(b.length);
                b[pos] ^= (byte) (1 + zufall.nextInt(255));
                return b;
            }
            case BYTE_EINFUEGEN: {
                int pos = zufall.nextInt(vorlage.length + 1);
                byte[] b = new byte[vorlage.length + 1];
                System.arraycopy(vorlage, 0, b, 0, pos);
                b[pos] = (byte) zufall.nextInt(256);
                System.arraycopy(vorlage, pos, b, pos + 1, vorlage.length - pos);
                return b;
            }
            case BYTE_LOESCHEN: {
                int pos = zufall.nextInt(vorlage.length);
                byte[] b = new byte[vorlage.length - 1];
                System.arraycopy(vorlage, 0, b, 0, pos);
                System.arraycopy(vorlage, pos + 1, b, pos, vorlage.length - pos - 1);
                return b;
            }
            case ABSCHNEIDEN:
                return Arrays.copyOf(vorlage, zufall.nextInt(vorlage.length));
            default:
                return kopffeldSetzen(vorlage, zufall);
        }
    }

    private static long[] grenzwerte(int feld, int chiffratLaenge) {
        switch (feld) {
            case 1:
                return new long[] {0, 2, 65_535, 256, 257};
            case 2:
                return new long[] {0, 2, 255, 3};
            case 3:
                return new long[] {99_999, 100_000, 100_001, 999_999, 1_000_000, 1_000_001, 0, 0xFFFFFFFFL,
                    0x80000000L, 0x7FFFFFFFL};
            case 6:
                return new long[] {chiffratLaenge - 1L, chiffratLaenge + 1L, 0, 15, 16, 0xFFFFFFFFL, 0x80000000L};
            default:
                return new long[0];
        }
    }

    private static byte[] kopffeldSetzen(byte[] vorlage, Random zufall) {
        byte[] b = vorlage.clone();
        int feld = zufall.nextInt(FELDER.length);
        int offset = FELDER[feld][0];
        int laenge = FELDER[feld][1];
        long[] grenzen = grenzwerte(feld, vorlage.length - 47);
        boolean zahlfeld = grenzen.length > 0;
        if (zahlfeld && zufall.nextInt(4) != 0) {
            long wert = grenzen[zufall.nextInt(grenzen.length)];
            for (int i = 0; i < laenge; i++) {
                b[offset + i] = (byte) (wert >>> (8 * (laenge - 1 - i)));
            }
        } else if (feld == 3 && zufall.nextBoolean()) {
            long wert = 100_000L + zufall.nextInt(900_001);
            for (int i = 0; i < laenge; i++) {
                b[offset + i] = (byte) (wert >>> (8 * (laenge - 1 - i)));
            }
        } else {
            byte[] neu = new byte[laenge];
            zufall.nextBytes(neu);
            System.arraycopy(neu, 0, b, offset, laenge);
        }
        return b;
    }

    /** Siegel (SHA-256, Hex) ueber Nummer, Art und Inhalt der zufaelligen Mutationen in Reihenfolge. */
    public static String siegelZufaellig(byte[] vorlage) {
        MessageDigest md = TresorTestdaten.sha256();
        for (Mutation m : zufaellig(vorlage)) {
            md.update((byte) m.art().ordinal());
            TresorTestdaten.mitLaenge(md, m.datei());
        }
        return TresorTestdaten.hexVon(md.digest());
    }

    /** Siegel (SHA-256, Hex) ueber die Dateien von {@link #jedesByteDreiAenderungen(byte[])} in Reihenfolge. */
    public static String siegelByteListe(byte[] vorlage) {
        MessageDigest md = TresorTestdaten.sha256();
        for (byte[] datei : jedesByteDreiAenderungen(vorlage)) {
            TresorTestdaten.mitLaenge(md, datei);
        }
        return TresorTestdaten.hexVon(md.digest());
    }

    /** Fuer jedes Byte je eine Datei mit XOR 01, 80 und FF (AK-18): {@code 3 * vorlage.length} Dateien. */
    public static List<byte[]> jedesByteDreiAenderungen(byte[] vorlage) {
        int[] masken = {0x01, 0x80, 0xFF};
        List<byte[]> liste = new ArrayList<>(vorlage.length * masken.length);
        for (int i = 0; i < vorlage.length; i++) {
            for (int maske : masken) {
                byte[] b = vorlage.clone();
                b[i] ^= (byte) maske;
                liste.add(b);
            }
        }
        return liste;
    }
}
