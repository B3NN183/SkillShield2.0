package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Die Vorpruefung einer PNG-Datei ohne Bibliothek (datei-import-screenshots D-20, N-6; AK-2, AK-8, AK-11, AK-12,
 * AK-14, AK-36, AK-38). Ein einziger Gang vorwaerts ueber die Bloecke, ohne Ruecksprung: Kennung, Laenge, Typ aus vier
 * Buchstaben und Pruefsumme jedes Blocks (die einzige Datei mit {@code CRC32}), genau ein {@code IHDR} zuerst,
 * Masse vor allem Weiteren (M-23), Farbtyp und Bittiefe nur in den Paaren der PNG-Norm, {@code PLTE} und {@code tRNS}
 * nach ihren Regeln, {@code IDAT} lueckenlos, unbekannte kritische Bloecke abgelehnt, {@code IEND} Pflicht. Danach
 * zaehlt {@link PngEntpacker} die Bilddaten gegen die Soll-Laenge.
 *
 * <p>Das Ergebnis ist ein {@link Kernbild} mit den Kernbytes: Kennung, {@code IHDR}, {@code PLTE}, {@code tRNS},
 * {@code IDAT} und {@code IEND}, Byte fuer Byte aus der Datei. Alles andere (Textbloecke, Profile, Vorschau,
 * Animationen wie {@code acTL}, {@code fcTL}, {@code fdAT}, unbekannte Nebenbloecke) wird nicht uebernommen, ebenso
 * nichts nach {@code IEND}. Komprimierte Nebenbloecke ({@code iCCP}, {@code zTXt}, {@code iTXt}) werden gezaehlt und
 * verworfen; mehr als {@link #MAX_NEBENBLOCK} Bytes je Block oder {@link #MAX_NEBENBLOECKE_GESAMT} in allen Bloecken
 * zusammen ist M-7. Jeder Fehler ist M-7, ausser den Massen (M-23). Kein Text und kein Byte der Datei gelangt in eine
 * Ausnahme.
 *
 * <p>Bekannte Grenze: G-115 (strenger Bildaufbau; die Abweichung "Summe aller komprimierten Nebenbloecke" gehoert
 * dazu).
 */
final class PngPruefung {

    /** Hoechstens so viele Bloecke (M-7, AK-38). */
    static final int MAX_BLOECKE = 100_000;
    /** Hoechstens so viele Bytes entpackt je komprimiertem Nebenblock (M-7, AK-36). */
    static final int MAX_NEBENBLOCK = 16_777_216;
    /** Hoechstens so viele Bytes entpackt in allen komprimierten Nebenbloecken zusammen (M-7, AK-36). */
    static final long MAX_NEBENBLOECKE_GESAMT = 4L * MAX_NEBENBLOCK;

    private static final byte[] KENNUNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    /** Laenge, Typ und Pruefsumme eines Blocks ohne Nutzlast. */
    private static final int BLOCK_RAHMEN = 12;
    private static final int LAENGE_UND_TYP = 8;
    private static final int TYP_LAENGE = 4;
    private static final int IHDR_LAENGE = 13;
    private static final int MAX_PALETTE = 256;
    /** Hoechstens so viele Zeichen im Schluesselwort eines Textblocks samt Ende (Norm: 1 bis 79 plus Ende). */
    private static final int MAX_SCHLUESSELWORT = 80;
    /** Ist das Bit im ersten Buchstaben des Typs gesetzt (Kleinbuchstabe), ist der Block ein Nebenblock. */
    private static final int NEBENBLOCK_BIT = 0x20;

    private static final int IHDR = typ("IHDR");
    private static final int PLTE = typ("PLTE");
    private static final int TRNS = typ("tRNS");
    private static final int IDAT = typ("IDAT");
    private static final int IEND = typ("IEND");
    private static final int ICCP = typ("iCCP");
    private static final int ZTXT = typ("zTXt");
    private static final int ITXT = typ("iTXt");

    private static final int FARBTYP_GRAU = 0;
    private static final int FARBTYP_RGB = 2;
    private static final int FARBTYP_PALETTE = 3;
    private static final int FARBTYP_GRAU_ALPHA = 4;
    private static final int FARBTYP_RGBA = 6;
    private static final int TRNS_LAENGE_GRAU = 2;
    private static final int TRNS_LAENGE_RGB = 6;

    /** Anfang und Schritt der sieben Adam7-Durchgaenge: x, y, dx, dy. */
    private static final int[][] ADAM7 = {{0, 0, 8, 8}, {4, 0, 8, 8}, {0, 4, 4, 8}, {2, 0, 4, 4}, {0, 2, 2, 4},
        {1, 0, 2, 2}, {0, 1, 1, 2}};

    private final byte[] b;
    private final Frist frist;
    /** Der Zwischenpuffer der Kernbytes (nie laenger als die Datei); am Ende jedes Laufs mit 0 ueberschrieben (S-6). */
    private final byte[] kern;
    private int kernLaenge;
    private final List<int[]> idatTeile = new ArrayList<>();
    private final CRC32 crc = new CRC32();
    private int breite;
    private int hoehe;
    private int farbtyp;
    private int bittiefe;
    private int verschraenkung;
    private boolean idatBegonnen;
    private boolean idatBeendet;
    private int paletteEintraege = -1;
    private boolean trnsDa;
    private long nebenGesamt;

    private PngPruefung(byte[] b, Frist frist) {
        this.b = b;
        this.frist = frist;
        this.kern = new byte[b.length];
    }

    /**
     * Prueft die Datei und baut die Kernbytes.
     *
     * @throws DateiAbgelehnt M-23 bei Massen ausserhalb der Grenzen (vor jedem Entpacken), sonst M-7
     */
    static Kernbild pruefen(byte[] b, Frist frist) throws DateiAbgelehnt {
        PngPruefung p = new PngPruefung(b, frist);
        try {
            return p.lauf();
        } finally {
            Arrays.fill(p.kern, (byte) 0);
        }
    }

    private Kernbild lauf() throws DateiAbgelehnt {
        if (b.length < KENNUNG.length) {
            throw ungueltig();
        }
        for (int i = 0; i < KENNUNG.length; i++) {
            if (b[i] != KENNUNG[i]) {
                throw ungueltig();
            }
        }
        uebernehmen(0, KENNUNG.length);
        int pos = KENNUNG.length;
        int bloecke = 0;
        boolean ende = false;
        while (!ende) {
            frist.pruefen();
            if (pos + BLOCK_RAHMEN > b.length || ++bloecke > MAX_BLOECKE) {
                throw ungueltig();
            }
            long laenge = u32(pos);
            if (laenge > Integer.MAX_VALUE || laenge > b.length - pos - BLOCK_RAHMEN) {
                throw ungueltig();
            }
            int len = (int) laenge;
            int art = blockTyp(pos + 4);
            int daten = pos + LAENGE_UND_TYP;
            pruefsummePruefen(pos + 4, len);
            boolean erster = bloecke == 1;
            if (erster != (art == IHDR)) {
                throw ungueltig(); // der erste Block ist der IHDR, und es gibt nur einen
            }
            ende = block(art, pos, daten, len);
            pos = daten + len + TYP_LAENGE;
        }
        PngEntpacker.zaehlen(b, idatTeile.toArray(new int[0][]), durchgaenge(breite, hoehe, farbtyp, bittiefe,
                verschraenkung), frist);
        return new Kernbild(Kernbild.Art.PNG, breite, hoehe, Arrays.copyOf(kern, kernLaenge));
    }

    /** Kopiert {@code anzahl} Bytes der Datei ab {@code von} in die Kernbytes. */
    private void uebernehmen(int von, int anzahl) {
        System.arraycopy(b, von, kern, kernLaenge, anzahl);
        kernLaenge += anzahl;
    }

    /** Behandelt einen Block; liefert {@code true} nach {@code IEND}. */
    private boolean block(int art, int pos, int daten, int len) throws DateiAbgelehnt {
        if (art != IDAT && idatBegonnen) {
            idatBeendet = true;
        }
        if (art == IHDR) {
            ihdr(daten, len);
        } else if (art == PLTE) {
            palette(len);
        } else if (art == TRNS) {
            transparenz(len);
        } else if (art == IDAT) {
            bilddaten(daten, len);
        } else if (art == IEND) {
            if (len != 0 || !idatBegonnen) {
                throw ungueltig();
            }
        } else if ((b[pos + 4] & NEBENBLOCK_BIT) == 0) {
            throw ungueltig(); // unbekannter kritischer Block
        } else {
            nebenblock(art, daten, len);
            return false;
        }
        uebernehmen(pos, len + BLOCK_RAHMEN);
        return art == IEND;
    }

    private void ihdr(int daten, int len) throws DateiAbgelehnt {
        if (len != IHDR_LAENGE) {
            throw ungueltig();
        }
        long w = u32(daten);
        long h = u32(daten + 4);
        if (w == 0 || h == 0) {
            throw ungueltig();
        }
        Kernbild.masseAbpruefen(w, h);
        breite = (int) w;
        hoehe = (int) h;
        bittiefe = b[daten + 8] & 0xFF;
        farbtyp = b[daten + 9] & 0xFF;
        verschraenkung = b[daten + 12] & 0xFF;
        boolean kompressionUndFilterNull = b[daten + 10] == 0 && b[daten + 11] == 0;
        if (!paarErlaubt(farbtyp, bittiefe) || !kompressionUndFilterNull || verschraenkung > 1) {
            throw ungueltig();
        }
    }

    /** Die Palette: einmal, vor den Bilddaten, nie bei Grau, 1 bis 256 Eintraege (Farbtyp 3: hoechstens 2^Bittiefe). */
    private void palette(int len) throws DateiAbgelehnt {
        if (paletteEintraege >= 0 || idatBegonnen || len == 0 || len % 3 != 0 || farbtyp == FARBTYP_GRAU
                || farbtyp == FARBTYP_GRAU_ALPHA) {
            throw ungueltig();
        }
        int n = len / 3;
        int hoechstens = farbtyp == FARBTYP_PALETTE ? 1 << bittiefe : MAX_PALETTE;
        if (n > hoechstens) {
            throw ungueltig();
        }
        paletteEintraege = n;
    }

    private void transparenz(int len) throws DateiAbgelehnt {
        if (trnsDa || idatBegonnen) {
            throw ungueltig();
        }
        boolean passt = switch (farbtyp) {
            case FARBTYP_GRAU -> len == TRNS_LAENGE_GRAU;
            case FARBTYP_RGB -> len == TRNS_LAENGE_RGB;
            case FARBTYP_PALETTE -> paletteEintraege >= 0 && len <= paletteEintraege;
            default -> false; // Farbtyp 4 und 6 haben schon einen Alphakanal (N-6 Nr. 3)
        };
        if (!passt) {
            throw ungueltig();
        }
        trnsDa = true;
    }

    private void bilddaten(int daten, int len) throws DateiAbgelehnt {
        if (idatBeendet || farbtyp == FARBTYP_PALETTE && paletteEintraege < 0) {
            throw ungueltig(); // IDAT nur lueckenlos hintereinander; Farbtyp 3 braucht vorher eine Palette
        }
        idatBegonnen = true;
        idatTeile.add(new int[] {daten, daten + len});
    }

    /** Ein Nebenblock wird verworfen; ein komprimierter wird vorher gezaehlt (AK-36). */
    private void nebenblock(int art, int daten, int len) throws DateiAbgelehnt {
        int ende = daten + len;
        int start = -1;
        if (art == ICCP || art == ZTXT) {
            start = nachSchluesselwort(daten, ende, 1); // Schluesselwort, Ende, Kompressionsverfahren
        } else if (art == ITXT && komprimiertesText(daten, ende)) {
            start = nachSchluesselwort(daten, ende, 2); // Schluesselwort, Ende, Kennzeichen, Verfahren
            start = start < 0 ? -1 : nachTextEnde(start, ende, 2); // Sprachkennung, uebersetztes Schluesselwort
        }
        if (start < 0 || start >= ende) {
            return;
        }
        long n = PngEntpacker.nebenblock(b, start, ende, MAX_NEBENBLOCK, frist);
        nebenGesamt += n;
        if (nebenGesamt > MAX_NEBENBLOECKE_GESAMT) {
            throw ungueltig();
        }
    }

    /** Ist das Kennzeichen eines {@code iTXt}-Blocks "komprimiert" (Byte nach dem Schluesselwort gleich 1)? */
    private boolean komprimiertesText(int daten, int ende) {
        int nul = ersteNull(daten, ende);
        return nul >= 0 && nul + 1 < ende && b[nul + 1] == 1;
    }

    /** Position hinter dem Schluesselwort, seinem Ende und {@code folgend} weiteren Bytes; -1, wenn es nicht passt. */
    private int nachSchluesselwort(int daten, int ende, int folgend) {
        int nul = ersteNull(daten, ende);
        return nul < 0 || nul + 1 + folgend > ende ? -1 : nul + 1 + folgend;
    }

    /** Position hinter {@code anzahl} weiteren Zeichenketten mit Ende-Byte ab {@code ab}; -1, wenn es nicht passt. */
    private int nachTextEnde(int ab, int ende, int anzahl) {
        int pos = ab;
        for (int i = 0; i < anzahl; i++) {
            int nul = naechsteNull(pos, ende, ende);
            if (nul < 0) {
                return -1;
            }
            pos = nul + 1;
        }
        return pos;
    }

    /** Die Position des Null-Bytes nach einem Schluesselwort ({@code [von, ende)}, hoechstens 79 Zeichen), sonst -1. */
    private int ersteNull(int von, int ende) {
        return naechsteNull(von, ende, Math.min(ende, von + MAX_SCHLUESSELWORT));
    }

    private int naechsteNull(int von, int ende, int grenze) {
        for (int i = von; i < Math.min(ende, grenze); i++) {
            if (b[i] == 0) {
                return i;
            }
        }
        return -1;
    }

    private void pruefsummePruefen(int typPos, int len) throws DateiAbgelehnt {
        crc.reset();
        crc.update(b, typPos, TYP_LAENGE + len);
        if (crc.getValue() != u32(typPos + TYP_LAENGE + len)) {
            throw ungueltig();
        }
    }

    /** Der Typ aus vier Buchstaben als Zahl; jedes andere Zeichen ist M-7. */
    private int blockTyp(int pos) throws DateiAbgelehnt {
        int t = 0;
        for (int i = 0; i < TYP_LAENGE; i++) {
            int c = b[pos + i] & 0xFF;
            boolean buchstabe = c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z';
            if (!buchstabe) {
                throw ungueltig();
            }
            t = t << 8 | c;
        }
        return t;
    }

    private long u32(int pos) {
        return (b[pos] & 0xFFL) << 24 | (b[pos + 1] & 0xFFL) << 16 | (b[pos + 2] & 0xFFL) << 8 | b[pos + 3] & 0xFFL;
    }

    private static int typ(String name) {
        int t = 0;
        for (int i = 0; i < TYP_LAENGE; i++) {
            t = t << 8 | name.charAt(i);
        }
        return t;
    }

    private static boolean paarErlaubt(int farbtyp, int bittiefe) {
        return switch (farbtyp) {
            case FARBTYP_GRAU -> bittiefe == 1 || bittiefe == 2 || bittiefe == 4 || bittiefe == 8 || bittiefe == 16;
            case FARBTYP_RGB, FARBTYP_GRAU_ALPHA, FARBTYP_RGBA -> bittiefe == 8 || bittiefe == 16;
            case FARBTYP_PALETTE -> bittiefe == 1 || bittiefe == 2 || bittiefe == 4 || bittiefe == 8;
            default -> false;
        };
    }

    /**
     * Die Durchgaenge der Bilddaten ohne Verschraenkung (einer) und mit Adam7 (bis zu sieben): je Durchgang
     * {@code {Zeilenlaenge samt Filterbyte, Zeilenzahl}}; Durchgaenge ohne Pixel fehlen. Die Summe der Produkte ist
     * die Soll-Laenge der entpackten Bilddaten. Gerechnet wird in {@code long}.
     */
    static long[][] durchgaenge(int breite, int hoehe, int farbtyp, int bittiefe, int verschraenkung) {
        int kanaele = switch (farbtyp) {
            case FARBTYP_RGB -> 3;
            case FARBTYP_GRAU_ALPHA -> 2;
            case FARBTYP_RGBA -> 4;
            default -> 1;
        };
        long bitsJePixel = (long) kanaele * bittiefe;
        List<long[]> liste = new ArrayList<>();
        if (verschraenkung == 0) {
            liste.add(new long[] {1 + (breite * bitsJePixel + 7) / 8, hoehe});
        } else {
            for (int[] d : ADAM7) {
                long pb = breite > d[0] ? (breite - d[0] + d[2] - 1) / d[2] : 0;
                long ph = hoehe > d[1] ? (hoehe - d[1] + d[3] - 1) / d[3] : 0;
                if (pb > 0 && ph > 0) {
                    liste.add(new long[] {1 + (pb * bitsJePixel + 7) / 8, ph});
                }
            }
        }
        return liste.toArray(new long[0][]);
    }

    private static DateiAbgelehnt ungueltig() {
        return new DateiAbgelehnt(Ablehnung.UNGUELTIG);
    }
}
