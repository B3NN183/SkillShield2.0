package de.skillshield.io.bild;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Baukasten fuer synthetische Pruefbilder (datei-import-screenshots T-3, Plan D-29, AK-76 bis AK-78): schreibt PNG
 * (Bloecke mit CRC-32, zlib mit {@link Deflater} im Testcode) und JPEG (Abschnitte, Entropiedaten eines einfarbigen
 * Bildes mit den Standard-Huffman-Tabellen aus ITU-T T.81 Anhang K) aus Bytes, ganz ohne das Bildpaket des JDK und
 * ohne eine Bibliothek zur Texterkennung. Die Bilder sind einfarbig oder zeigen ein festes Muster (Pruefbilder mit
 * Text zeichnet erst T-4). Alle beschaedigten und boeswilligen Dateien entstehen aus gueltigen Dateien durch genau
 * einen Eingriff ({@link Png#bloecke}, {@link Jpeg#segmente}). Dieselbe Eingabe ergibt dieselben Bytes (bei gleicher
 * JDK-Fassung, wegen des Deflate des JDK). Keine Erzeugerangabe, kein Zeitstempel, keine Aufloesung, die auf einen
 * Rechner schliessen liesse.
 */
public final class BildBaukasten {

    /** Die 8-Byte-Kennung einer PNG-Datei. */
    public static final byte[] PNG_KENNUNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    private BildBaukasten() { }

    // ------------------------------------------------------------------------------------------------ Hilfen

    /** Zeichenkette als Latin-1-Bytes. */
    public static byte[] l(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    /** Zeichenkette als UTF-8-Bytes. */
    public static byte[] u(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** Aneinanderhaengen. */
    public static byte[] cat(byte[]... teile) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] t : teile) {
            o.write(t, 0, t.length);
        }
        return o.toByteArray();
    }

    /** Bytes aus Zahlen (jeweils die unteren 8 Bit). */
    public static byte[] b(int... werte) {
        byte[] r = new byte[werte.length];
        for (int i = 0; i < r.length; i++) {
            r[i] = (byte) werte[i];
        }
        return r;
    }

    /** 32 Bit, hoeherwertiges Byte zuerst. */
    public static byte[] u32(long v) {
        return b((int) (v >> 24), (int) (v >> 16), (int) (v >> 8), (int) v);
    }

    /** 16 Bit, hoeherwertiges Byte zuerst. */
    public static byte[] u16(int v) {
        return b(v >> 8, v);
    }

    static int crc32(byte[]... teile) {
        CRC32 c = new CRC32();
        for (byte[] t : teile) {
            c.update(t, 0, t.length);
        }
        return (int) c.getValue();
    }

    /** zlib-Strom (Kopf, Deflate, Adler-32) ueber die Bytes. */
    public static byte[] zlib(byte[] daten) {
        Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (DeflaterOutputStream z = new DeflaterOutputStream(o, d)) {
                z.write(daten);
            }
            return o.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            d.end();
        }
    }

    /** zlib-Strom ueber {@code n} Nullbytes, im Strom erzeugt (ohne das Feld im Speicher zu halten). */
    public static byte[] zlibNullen(long n) {
        Deflater d = new Deflater(Deflater.BEST_SPEED);
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (DeflaterOutputStream z = new DeflaterOutputStream(o, d, 1 << 16)) {
                byte[] puffer = new byte[1 << 16];
                for (long rest = n; rest > 0; rest -= puffer.length) {
                    z.write(puffer, 0, (int) Math.min(puffer.length, rest));
                }
            }
            return o.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            d.end();
        }
    }

    // ------------------------------------------------------------------------------------------------ PNG

    /**
     * Ein PNG-Block. {@code laenge} und {@code crc} ueberschreiben, wenn nicht {@code null}, die richtigen Werte
     * (fuer beschaedigte Dateien).
     */
    public record Block(String typ, byte[] daten, Long laenge, Integer crc) {

        /** Ein Block mit richtiger Laenge und Pruefsumme. */
        public static Block von(String typ, byte[] daten) {
            return new Block(typ, daten, null, null);
        }

        /** Derselbe Block mit falscher Pruefsumme. */
        public Block mitCrc(int c) {
            return new Block(typ, daten, laenge, c);
        }

        /** Derselbe Block mit angegebener (falscher) Laenge im Kopf. */
        public Block mitLaenge(long l) {
            return new Block(typ, daten, l, crc);
        }

        /** Die Bytes des Blocks. */
        public byte[] bytes() {
            byte[] t = l(typ);
            return cat(u32(laenge == null ? daten.length : laenge), t, daten,
                    u32((crc == null ? crc32(t, daten) : crc) & 0xFFFFFFFFL));
        }
    }

    /** Ein ganzes Zahlenmuster fuer die Pixel: Zeilenzahl und Filterbyte der ersten Zeile sind verstellbar. */
    public record Roh(int zeilenDiff, int ersterFilter, int zusatzBytes) {
        /** Die richtige Menge Rohdaten. */
        public static final Roh RICHTIG = new Roh(0, 0, 0);
    }

    private static int spp(int farbtyp) {
        return switch (farbtyp) {
            case 0, 3 -> 1;
            case 2 -> 3;
            case 4 -> 2;
            case 6 -> 4;
            default -> 1;
        };
    }

    private static int probe(int x, int y, int c) {
        return x * 31 + c * 7 + (y >> 6) * 13 + 3;
    }

    private static byte[] zeile(int y, int breite, int farbtyp, int bittiefe, int palette) {
        int s = spp(farbtyp);
        int bpp = s * Math.max(bittiefe, 1);
        byte[] z = new byte[1 + (breite * bpp + 7) / 8];
        int bit = 8;
        for (int x = 0; x < breite; x++) {
            for (int c = 0; c < s; c++) {
                int v = probe(x, y, c);
                int wert;
                if (farbtyp == 3) {
                    wert = Math.floorMod(v, Math.max(1, Math.min(palette, 1 << Math.min(bittiefe, 8))));
                } else {
                    wert = v & ((1 << bittiefe) - 1);
                }
                if (bittiefe == 16) {
                    z[bit / 8] = (byte) (wert >> 8);
                    z[bit / 8 + 1] = (byte) wert;
                } else if (bittiefe == 8) {
                    z[bit / 8] = (byte) wert;
                } else {
                    z[bit / 8] |= (byte) (wert << (8 - bittiefe - (bit % 8)));
                }
                bit += bittiefe;
            }
        }
        return z;
    }

    private static final int[][] ADAM7 = {{0, 0, 8, 8}, {4, 0, 8, 8}, {0, 4, 4, 8}, {2, 0, 4, 4}, {0, 2, 2, 4},
        {1, 0, 2, 2}, {0, 1, 1, 2}};

    /** Soll-Laenge der entpackten Bilddaten nach den Massen (wie die Vorpruefung sie berechnen muss). */
    public static long sollLaenge(int breite, int hoehe, int farbtyp, int bittiefe, int interlace) {
        int bpp = spp(farbtyp) * bittiefe;
        if (interlace == 0) {
            return (long) hoehe * (1 + ((long) breite * bpp + 7) / 8);
        }
        long summe = 0;
        for (int[] p : ADAM7) {
            int pw = (breite - p[0] + p[2] - 1) / p[2];
            int ph = (hoehe - p[1] + p[3] - 1) / p[3];
            if (pw > 0 && ph > 0) {
                summe += (long) ph * (1 + ((long) pw * bpp + 7) / 8);
            }
        }
        return summe;
    }

    /** zlib-Strom der Rohdaten eines Musterbildes, zeilenweise im Strom erzeugt. */
    public static byte[] pngDaten(int breite, int hoehe, int farbtyp, int bittiefe, int interlace, int palette,
            Roh roh) {
        Deflater d = new Deflater(Deflater.BEST_SPEED);
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (DeflaterOutputStream z = new DeflaterOutputStream(o, d, 1 << 16)) {
                boolean erste = true;
                int[][] paesse = interlace == 0 ? new int[][] {{0, 0, 1, 1}} : ADAM7;
                for (int[] p : paesse) {
                    int pw = (breite - p[0] + p[2] - 1) / p[2];
                    int ph = (hoehe - p[1] + p[3] - 1) / p[3];
                    if (pw <= 0 || ph <= 0) {
                        continue;
                    }
                    int zeilen = ph + (p == paesse[paesse.length - 1] ? roh.zeilenDiff() : 0);
                    for (int y = 0; y < zeilen; y++) {
                        byte[] zeile = zeile(y, pw, farbtyp, bittiefe, palette);
                        if (erste) {
                            zeile[0] = (byte) roh.ersterFilter();
                            erste = false;
                        }
                        z.write(zeile);
                    }
                }
                z.write(new byte[roh.zusatzBytes()]);
            }
            return o.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            d.end();
        }
    }

    /** Eine PNG-Datei als Liste von Bloecken, veraenderbar durch die Methoden. */
    public static final class Png {
        /** Die Bloecke in Dateireihenfolge (IHDR bis IEND). */
        public final List<Block> bloecke = new ArrayList<>();
        /** Bytes, die hinter dem letzten Block angehaengt werden. */
        public byte[] anhang = new byte[0];

        private Png() { }

        /** Gueltiges Musterbild; Farbtyp 3 bekommt eine Palette mit {@code 2^Bittiefe} (hoechstens 256) Eintraegen. */
        public static Png neu(int breite, int hoehe, int farbtyp, int bittiefe, int interlace) {
            Png p = new Png();
            int paletteN = farbtyp == 3 ? Math.min(256, 1 << bittiefe) : 0;
            p.bloecke.add(Block.von("IHDR", ihdr(breite, hoehe, farbtyp, bittiefe, 0, 0, interlace)));
            if (farbtyp == 3) {
                p.bloecke.add(Block.von("PLTE", palette(paletteN)));
            }
            p.bloecke.add(Block.von("IDAT", pngDaten(breite, hoehe, farbtyp, bittiefe, interlace, paletteN,
                    Roh.RICHTIG)));
            p.bloecke.add(Block.von("IEND", new byte[0]));
            return p;
        }

        /** Gueltiges Musterbild ohne Verschraenkung. */
        public static Png neu(int breite, int hoehe, int farbtyp, int bittiefe) {
            return neu(breite, hoehe, farbtyp, bittiefe, 0);
        }

        /** Grau, 8 Bit, ohne Verschraenkung. */
        public static Png grau(int breite, int hoehe) {
            return neu(breite, hoehe, 0, 8, 0);
        }

        /** Index des ersten Blocks dieses Typs, sonst -1. */
        public int erster(String typ) {
            for (int i = 0; i < bloecke.size(); i++) {
                if (bloecke.get(i).typ().equals(typ)) {
                    return i;
                }
            }
            return -1;
        }

        /** Index des letzten Blocks dieses Typs, sonst -1. */
        public int letzter(String typ) {
            for (int i = bloecke.size() - 1; i >= 0; i--) {
                if (bloecke.get(i).typ().equals(typ)) {
                    return i;
                }
            }
            return -1;
        }

        /** Fuegt einen Block vor dem ersten Block dieses Typs ein. */
        public Png vor(String typ, Block b) {
            bloecke.add(erster(typ), b);
            return this;
        }

        /** Fuegt einen Block hinter dem letzten Block dieses Typs ein. */
        public Png nach(String typ, Block b) {
            bloecke.add(letzter(typ) + 1, b);
            return this;
        }

        /** Fuegt einen Nebenblock vor {@code IDAT} ein. */
        public Png zusatz(Block b) {
            return vor("IDAT", b);
        }

        /** Ersetzt den ersten Block dieses Typs. */
        public Png ersetze(String typ, Block b) {
            bloecke.set(erster(typ), b);
            return this;
        }

        /** Entfernt alle Bloecke dieses Typs. */
        public Png entferne(String typ) {
            bloecke.removeIf(x -> x.typ().equals(typ));
            return this;
        }

        /** Teilt den (einen) IDAT-Block in {@code n} gleiche Teile. */
        public Png idatTeile(int n) {
            int i = erster("IDAT");
            byte[] d = bloecke.remove(i).daten();
            int teil = Math.max(1, d.length / n);
            int ab = 0;
            for (int k = 0; k < n; k++) {
                int bis = k == n - 1 ? d.length : Math.min(d.length, ab + teil);
                bloecke.add(i + k, Block.von("IDAT", java.util.Arrays.copyOfRange(d, ab, bis)));
                ab = bis;
            }
            return this;
        }

        /** Haengt Bytes hinter den letzten Block. */
        public Png anhaengen(byte[] b) {
            anhang = cat(anhang, b);
            return this;
        }

        /** Die Datei. */
        public byte[] bytes() {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(PNG_KENNUNG, 0, PNG_KENNUNG.length);
            for (Block bl : bloecke) {
                byte[] x = bl.bytes();
                o.write(x, 0, x.length);
            }
            o.write(anhang, 0, anhang.length);
            return o.toByteArray();
        }
    }

    /** Nutzlast eines Kopfblocks. */
    public static byte[] ihdr(long breite, long hoehe, int farbtyp, int bittiefe, int kompression, int filter,
            int interlace) {
        return cat(u32(breite), u32(hoehe), b(bittiefe, farbtyp, kompression, filter, interlace));
    }

    /** Eine Palette mit {@code n} Eintraegen. */
    public static byte[] palette(int n) {
        byte[] p = new byte[n * 3];
        for (int i = 0; i < n; i++) {
            p[3 * i] = (byte) (i * 5);
            p[3 * i + 1] = (byte) (255 - i * 3);
            p[3 * i + 2] = (byte) (i * 11);
        }
        return p;
    }

    /** Ein Textblock {@code tEXt}. */
    public static Block tEXt(String schluessel, String text) {
        return Block.von("tEXt", cat(l(schluessel), b(0), l(text)));
    }

    /** Ein komprimierter Textblock {@code zTXt}. */
    public static Block zTXt(String schluessel, String text) {
        return Block.von("zTXt", cat(l(schluessel), b(0, 0), zlib(u(text))));
    }

    /** Ein internationaler Textblock {@code iTXt}, unkomprimiert oder komprimiert. */
    public static Block iTXt(String schluessel, String text, boolean komprimiert) {
        byte[] t = komprimiert ? zlib(u(text)) : u(text);
        return Block.von("iTXt", cat(l(schluessel), b(0, komprimiert ? 1 : 0, 0), l("de"), b(0), u("Titel"), b(0), t));
    }

    /** Ein Zeitblock {@code tIME} (sieben Bytes). */
    public static Block tIME(byte[] sieben) {
        return Block.von("tIME", sieben);
    }

    /** Ein Farbprofilblock {@code iCCP} mit dem angegebenen Namen. */
    public static Block iCCP(String name, byte[] profil) {
        return Block.von("iCCP", cat(l(name), b(0, 0), zlib(profil)));
    }

    /** Ein Block {@code sPLT} mit dem angegebenen Palettennamen und zwei Eintraegen. */
    public static Block sPLT(String name) {
        return Block.von("sPLT", cat(l(name), b(0, 8), b(10, 20, 30, 255, 0, 1), b(40, 50, 60, 255, 0, 2)));
    }

    /** Die Nebenbloecke aller bekannten Arten ohne Text (Plan D-20). */
    public static List<Block> bekannteNebenbloecke() {
        List<Block> l = new ArrayList<>();
        l.add(Block.von("pHYs", cat(u32(1), u32(1), b(0))));
        l.add(Block.von("gAMA", u32(45455)));
        l.add(Block.von("cHRM", cat(u32(31270), u32(32900), u32(64000), u32(33000), u32(30000), u32(60000),
                u32(15000), u32(6000))));
        l.add(Block.von("sRGB", b(0)));
        return l;
    }

    // ------------------------------------------------------------------------------------------------ JPEG

    /** Standard-Huffman-Tabellen nach ITU-T T.81 Anhang K.3 (Zahl der Codes je Laenge, dann die Werte). */
    private static final int[] DC_LUM_BITS = {0, 1, 5, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0};
    private static final int[] DC_CHR_BITS = {0, 3, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0};
    private static final int[] AC_LUM_BITS = {0, 2, 1, 3, 3, 2, 4, 3, 5, 5, 4, 4, 0, 0, 1, 0x7d};
    private static final int[] AC_CHR_BITS = {0, 2, 1, 2, 4, 4, 3, 4, 7, 5, 4, 4, 0, 1, 2, 0x77};
    private static final int[] AC_LUM_WERTE = {0x01, 0x02, 0x03, 0x00, 0x04, 0x11, 0x05, 0x12, 0x21, 0x31, 0x41,
        0x06, 0x13, 0x51, 0x61, 0x07, 0x22, 0x71, 0x14, 0x32, 0x81, 0x91, 0xA1, 0x08, 0x23, 0x42, 0xB1, 0xC1, 0x15,
        0x52, 0xD1, 0xF0, 0x24, 0x33, 0x62, 0x72, 0x82, 0x09, 0x0A, 0x16, 0x17, 0x18, 0x19, 0x1A, 0x25, 0x26, 0x27,
        0x28, 0x29, 0x2A, 0x34, 0x35, 0x36, 0x37, 0x38, 0x39, 0x3A, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48, 0x49, 0x4A,
        0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5A, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69, 0x6A, 0x73, 0x74,
        0x75, 0x76, 0x77, 0x78, 0x79, 0x7A, 0x83, 0x84, 0x85, 0x86, 0x87, 0x88, 0x89, 0x8A, 0x92, 0x93, 0x94, 0x95,
        0x96, 0x97, 0x98, 0x99, 0x9A, 0xA2, 0xA3, 0xA4, 0xA5, 0xA6, 0xA7, 0xA8, 0xA9, 0xAA, 0xB2, 0xB3, 0xB4, 0xB5,
        0xB6, 0xB7, 0xB8, 0xB9, 0xBA, 0xC2, 0xC3, 0xC4, 0xC5, 0xC6, 0xC7, 0xC8, 0xC9, 0xCA, 0xD2, 0xD3, 0xD4, 0xD5,
        0xD6, 0xD7, 0xD8, 0xD9, 0xDA, 0xE1, 0xE2, 0xE3, 0xE4, 0xE5, 0xE6, 0xE7, 0xE8, 0xE9, 0xEA, 0xF1, 0xF2, 0xF3,
        0xF4, 0xF5, 0xF6, 0xF7, 0xF8, 0xF9, 0xFA};
    private static final int[] AC_CHR_WERTE = {0x00, 0x01, 0x02, 0x03, 0x11, 0x04, 0x05, 0x21, 0x31, 0x06, 0x12,
        0x41, 0x51, 0x07, 0x61, 0x71, 0x13, 0x22, 0x32, 0x81, 0x08, 0x14, 0x42, 0x91, 0xA1, 0xB1, 0xC1, 0x09, 0x23,
        0x33, 0x52, 0xF0, 0x15, 0x62, 0x72, 0xD1, 0x0A, 0x16, 0x24, 0x34, 0xE1, 0x25, 0xF1, 0x17, 0x18, 0x19, 0x1A,
        0x26, 0x27, 0x28, 0x29, 0x2A, 0x35, 0x36, 0x37, 0x38, 0x39, 0x3A, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48, 0x49,
        0x4A, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5A, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69, 0x6A, 0x73,
        0x74, 0x75, 0x76, 0x77, 0x78, 0x79, 0x7A, 0x82, 0x83, 0x84, 0x85, 0x86, 0x87, 0x88, 0x89, 0x8A, 0x92, 0x93,
        0x94, 0x95, 0x96, 0x97, 0x98, 0x99, 0x9A, 0xA2, 0xA3, 0xA4, 0xA5, 0xA6, 0xA7, 0xA8, 0xA9, 0xAA, 0xB2, 0xB3,
        0xB4, 0xB5, 0xB6, 0xB7, 0xB8, 0xB9, 0xBA, 0xC2, 0xC3, 0xC4, 0xC5, 0xC6, 0xC7, 0xC8, 0xC9, 0xCA, 0xD2, 0xD3,
        0xD4, 0xD5, 0xD6, 0xD7, 0xD8, 0xD9, 0xDA, 0xE2, 0xE3, 0xE4, 0xE5, 0xE6, 0xE7, 0xE8, 0xE9, 0xEA, 0xF2, 0xF3,
        0xF4, 0xF5, 0xF6, 0xF7, 0xF8, 0xF9, 0xFA};

    /** Code und Laenge der Gleichanteil-Kategorien 0 bis 6 (Helligkeit). */
    private static final int[][] DC_LUM_CODE = {{0b00, 2}, {0b010, 3}, {0b011, 3}, {0b100, 3}, {0b101, 3},
        {0b110, 3}, {0b1110, 4}};

    /** Ein JPEG-Abschnitt: Marker, Nutzlast (ohne Laengenfeld), anschliessende Entropiedaten. */
    public record Segment(int marker, byte[] nutzlast, byte[] daten, boolean ohneLaenge, Integer laenge) {

        /** Ein Abschnitt mit Laengenfeld. */
        public static Segment von(int marker, byte[] nutzlast) {
            return new Segment(marker, nutzlast, new byte[0], false, null);
        }

        /** Ein Abschnitt ohne Laengenfeld ({@code SOI}, {@code EOI}, {@code RSTn}). */
        public static Segment leer(int marker) {
            return new Segment(marker, new byte[0], new byte[0], true, null);
        }

        /** Derselbe Abschnitt mit angegebener (falscher) Laenge im Kopf. */
        public Segment mitLaenge(int l) {
            return new Segment(marker, nutzlast, daten, ohneLaenge, l);
        }

        /** Derselbe Abschnitt mit anderen Entropiedaten. */
        public Segment mitDaten(byte[] d) {
            return new Segment(marker, nutzlast, d, ohneLaenge, laenge);
        }

        /** Die Bytes des Abschnitts. */
        public byte[] bytes() {
            byte[] kopf = b(0xFF, marker);
            if (ohneLaenge) {
                return cat(kopf, daten);
            }
            return cat(kopf, u16(laenge == null ? nutzlast.length + 2 : laenge), nutzlast, daten);
        }
    }

    private static final class Bits {
        private final ByteArrayOutputStream o = new ByteArrayOutputStream();
        private int akku;
        private int n;

        void schreibe(int wert, int laenge) {
            for (int i = laenge - 1; i >= 0; i--) {
                akku = (akku << 1) | ((wert >> i) & 1);
                if (++n == 8) {
                    o.write(akku);
                    if (akku == 0xFF) {
                        o.write(0);
                    }
                    akku = 0;
                    n = 0;
                }
            }
        }

        /** Fuellt das letzte Byte mit Einsen auf und schreibt den Neustart-Marker {@code RSTn} (ohne Stopfbyte). */
        void neustart(int nr) {
            while (n != 0) {
                schreibe(1, 1);
            }
            o.write(0xFF);
            o.write(0xD0 + (nr & 7));
        }

        byte[] ende() {
            while (n != 0) {
                schreibe(1, 1);
            }
            return o.toByteArray();
        }
    }

    private static void dc(Bits bits, int diff, boolean helligkeit) {
        int betrag = Math.abs(diff);
        int kat = 0;
        while ((1 << kat) <= betrag) {
            kat++;
        }
        if (helligkeit) {
            bits.schreibe(DC_LUM_CODE[kat][0], DC_LUM_CODE[kat][1]);
        } else {
            bits.schreibe(kat == 0 ? 0b00 : kat == 1 ? 0b01 : 0b10, 2);
            if (kat > 2) {
                throw new IllegalArgumentException("Farbanteil ohne Gleichanteil");
            }
        }
        if (kat > 0) {
            bits.schreibe(diff > 0 ? diff : diff + (1 << kat) - 1, kat);
        }
    }

    /** Entropiedaten eines einfarbigen Baseline-Bildes: Helligkeit {@code 128 + 2 * dcWert}, Farbanteile neutral. */
    public static byte[] entropieBaseline(int breite, int hoehe, int komponenten, int dcWert) {
        Bits bits = new Bits();
        long mcus = (long) ((breite + 7) / 8) * ((hoehe + 7) / 8);
        for (long m = 0; m < mcus; m++) {
            dc(bits, m == 0 ? dcWert : 0, true);
            bits.schreibe(0b1010, 4);
            for (int k = 1; k < komponenten; k++) {
                dc(bits, 0, false);
                bits.schreibe(0b00, 2);
            }
        }
        return bits.ende();
    }

    /**
     * Wie {@link #entropieBaseline}, aber mit Neustart-Intervall: nach je {@code intervall} MCUs steht ein Marker
     * {@code RSTn} (Zaehlung ab {@code ersterRst}, modulo 8), der Gleichanteil beginnt dort wieder bei 0.
     */
    public static byte[] entropieBaselineNeustart(int breite, int hoehe, int komponenten, int dcWert, int intervall,
            int ersterRst) {
        Bits bits = new Bits();
        long mcus = (long) ((breite + 7) / 8) * ((hoehe + 7) / 8);
        int rst = ersterRst;
        for (long m = 0; m < mcus; m++) {
            if (m > 0 && m % intervall == 0) {
                bits.neustart(rst++);
            }
            dc(bits, m % intervall == 0 ? dcWert : 0, true);
            bits.schreibe(0b1010, 4);
            for (int k = 1; k < komponenten; k++) {
                dc(bits, 0, false);
                bits.schreibe(0b00, 2);
            }
        }
        return bits.ende();
    }

    /** Entropiedaten des Gleichanteil-Durchgangs eines einfarbigen progressiven Bildes. */
    public static byte[] entropieDcDurchgang(int breite, int hoehe, int komponenten, int dcWert) {
        Bits bits = new Bits();
        long mcus = (long) ((breite + 7) / 8) * ((hoehe + 7) / 8);
        for (long m = 0; m < mcus; m++) {
            dc(bits, m == 0 ? dcWert : 0, true);
            for (int k = 1; k < komponenten; k++) {
                dc(bits, 0, false);
            }
        }
        return bits.ende();
    }

    /** Entropiedaten eines Wechselanteil-Durchgangs: je Block ein "Rest ist null" (EOB0). */
    public static byte[] entropieAcDurchgang(int breite, int hoehe, boolean helligkeit) {
        Bits bits = new Bits();
        long bloecke = (long) ((breite + 7) / 8) * ((hoehe + 7) / 8);
        for (long m = 0; m < bloecke; m++) {
            if (helligkeit) {
                bits.schreibe(0b1010, 4);
            } else {
                bits.schreibe(0b00, 2);
            }
        }
        return bits.ende();
    }

    private static byte[] dht(int klasseUndNr, int[] bits, int[] werte) {
        byte[] b1 = new byte[17 + werte.length];
        b1[0] = (byte) klasseUndNr;
        int summe = 0;
        for (int i = 0; i < 16; i++) {
            b1[1 + i] = (byte) bits[i];
            summe += bits[i];
        }
        if (summe != werte.length) {
            throw new IllegalStateException("Huffman-Tabelle: Zahl der Werte stimmt nicht");
        }
        for (int i = 0; i < werte.length; i++) {
            b1[17 + i] = (byte) werte[i];
        }
        return b1;
    }

    private static int[] bereich(int n) {
        int[] r = new int[n];
        for (int i = 0; i < n; i++) {
            r[i] = i;
        }
        return r;
    }

    /** Nutzlast von {@code SOF}. */
    public static byte[] sofNutzlast(int genauigkeit, int hoehe, int breite, int komponenten) {
        byte[] k = new byte[komponenten * 3];
        for (int i = 0; i < komponenten; i++) {
            k[3 * i] = (byte) (i + 1);
            k[3 * i + 1] = (byte) 0x11;
            k[3 * i + 2] = 0;
        }
        return cat(b(genauigkeit), u16(hoehe), u16(breite), b(komponenten), k);
    }

    /** Nutzlast von {@code SOS} fuer die ersten {@code komponenten} Komponenten. */
    public static byte[] sosNutzlast(int erste, int komponenten, int ss, int se, int ahAl) {
        byte[] k = new byte[komponenten * 2];
        for (int i = 0; i < komponenten; i++) {
            k[2 * i] = (byte) (erste + i);
            k[2 * i + 1] = (byte) ((erste + i) == 1 ? 0x00 : 0x11);
        }
        return cat(b(komponenten), k, b(ss, se, ahAl));
    }

    /** Eine JPEG-Datei als Liste von Abschnitten ({@code SOI} bis {@code EOI}), veraenderbar durch die Methoden. */
    public static final class Jpeg {
        /** Die Abschnitte in Dateireihenfolge. */
        public final List<Segment> segmente = new ArrayList<>();
        /** Bytes, die hinter dem letzten Abschnitt angehaengt werden. */
        public byte[] anhang = new byte[0];

        private Jpeg() { }

        /** Einfarbiges Baseline-Bild mit 1 (Grau) oder 3 Komponenten (YCbCr, ohne Unterabtastung). */
        public static Jpeg baseline(int breite, int hoehe, int komponenten) {
            Jpeg j = grundgeruest(breite, hoehe, komponenten, 0xC0);
            j.segmente.add(Segment.von(0xDA, sosNutzlast(1, komponenten, 0, 63, 0))
                    .mitDaten(entropieBaseline(breite, hoehe, komponenten, 5)));
            j.segmente.add(Segment.leer(0xD9));
            return j;
        }

        /** Einfarbiges Baseline-Bild mit {@code DRI} und passenden Neustart-Markern ab {@code ersterRst}. */
        public static Jpeg baselineNeustart(int breite, int hoehe, int komponenten, int intervall, int ersterRst) {
            Jpeg j = baseline(breite, hoehe, komponenten);
            int i = j.erster(0xDA);
            j.segmente.set(i, j.segmente.get(i).mitDaten(
                    entropieBaselineNeustart(breite, hoehe, komponenten, 5, intervall, ersterRst)));
            j.segmente.add(i, Segment.von(0xDD, u16(intervall)));
            return j;
        }

        /** Einfarbiges progressives Bild: ein Gleichanteil-Durchgang, dann je Komponente ein Wechselanteil. */
        public static Jpeg progressiv(int breite, int hoehe, int komponenten) {
            Jpeg j = grundgeruest(breite, hoehe, komponenten, 0xC2);
            j.segmente.add(Segment.von(0xDA, sosNutzlast(1, komponenten, 0, 0, 0))
                    .mitDaten(entropieDcDurchgang(breite, hoehe, komponenten, 5)));
            for (int k = 1; k <= komponenten; k++) {
                j.segmente.add(Segment.von(0xDA, sosNutzlast(k, 1, 1, 63, 0))
                        .mitDaten(entropieAcDurchgang(breite, hoehe, k == 1)));
            }
            j.segmente.add(Segment.leer(0xD9));
            return j;
        }

        private static Jpeg grundgeruest(int breite, int hoehe, int komponenten, int sof) {
            Jpeg j = new Jpeg();
            j.segmente.add(Segment.leer(0xD8));
            byte[] q = new byte[65];
            java.util.Arrays.fill(q, (byte) 16);
            q[0] = 0;
            j.segmente.add(Segment.von(0xDB, q));
            j.segmente.add(Segment.von(sof, sofNutzlast(8, hoehe, breite, komponenten)));
            j.segmente.add(Segment.von(0xC4, dht(0x00, DC_LUM_BITS, bereich(12))));
            j.segmente.add(Segment.von(0xC4, dht(0x10, AC_LUM_BITS, AC_LUM_WERTE)));
            if (komponenten > 1) {
                j.segmente.add(Segment.von(0xC4, dht(0x01, DC_CHR_BITS, bereich(12))));
                j.segmente.add(Segment.von(0xC4, dht(0x11, AC_CHR_BITS, AC_CHR_WERTE)));
            }
            return j;
        }

        /** Index des ersten Abschnitts mit diesem Marker, sonst -1. */
        public int erster(int marker) {
            for (int i = 0; i < segmente.size(); i++) {
                if (segmente.get(i).marker() == marker) {
                    return i;
                }
            }
            return -1;
        }

        /** Fuegt einen Abschnitt hinter {@code SOI} ein (an Stelle {@code pos} nach SOI, 0 = direkt dahinter). */
        public Jpeg nachSoi(Segment s, int pos) {
            segmente.add(1 + pos, s);
            return this;
        }

        /** Fuegt einen Abschnitt unmittelbar vor dem ersten {@code SOS} ein. */
        public Jpeg vorSos(Segment s) {
            segmente.add(erster(0xDA), s);
            return this;
        }

        /** Entfernt alle Abschnitte mit diesem Marker. */
        public Jpeg entferne(int marker) {
            segmente.removeIf(s -> s.marker() == marker);
            return this;
        }

        /** Haengt Bytes hinter den letzten Abschnitt. */
        public Jpeg anhaengen(byte[] b) {
            anhang = cat(anhang, b);
            return this;
        }

        /** Die Datei. */
        public byte[] bytes() {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            for (Segment s : segmente) {
                byte[] x = s.bytes();
                o.write(x, 0, x.length);
            }
            o.write(anhang, 0, anhang.length);
            return o.toByteArray();
        }
    }

    /** Ein {@code COM}-Abschnitt mit Text. */
    public static Segment com(String text) {
        return Segment.von(0xFE, l(text));
    }

    /** Ein {@code APPn}-Abschnitt mit Kennung (Zeichenkette mit abschliessender Null) und Nutzlast. */
    public static Segment app(int n, String kennung, byte[] nutzlast) {
        return Segment.von(0xE0 + n, cat(l(kennung), b(0), nutzlast));
    }

    /** Kopfabschnitt {@code APP0} (JFIF 1.1, Seitenverhaeltnis 1:1, ohne Vorschaubild). */
    public static Segment jfif() {
        return app(0, "JFIF", b(1, 1, 0, 0, 1, 0, 1, 0, 0));
    }

    /** {@code APP14} "Adobe" mit genau 12 Byte Nutzlast und dem Umwandlungs-Byte. */
    public static Segment adobe(int umwandlung) {
        return Segment.von(0xEE, cat(l("Adobe"), b(0, 100, 0, 0, 0, 0, umwandlung)));
    }

    /** {@code APP1} mit XMP-Text. */
    public static Segment xmp(String xml) {
        return Segment.von(0xE1, cat(l("http://ns.adobe.com/xap/1.0/"), b(0), u(xml)));
    }

    /** {@code APP13} mit einem IPTC-Eintrag (Datensatz 2, Nummer {@code nr}). */
    public static Segment iptc(int nr, String text) {
        byte[] t = u(text);
        byte[] satz = cat(b(0x1C, 2, nr), u16(t.length), t);
        byte[] einheit = cat(l("8BIM"), u16(0x0404), b(0, 0), u32(satz.length), satz,
                satz.length % 2 == 1 ? b(0) : new byte[0]);
        return Segment.von(0xED, cat(l("Photoshop 3.0"), b(0), einheit));
    }

    /**
     * Ein minimales Graustufen-Farbprofil mit einem Beschreibungsetikett, dessen Text {@code name} ist (Farbraum
     * {@code GRAY}, damit der JDK-Leser es zu einem Graubild ohne Warnung zulaesst).
     */
    public static byte[] iccProfil(String name) {
        byte[] desc = auf4(cat(l("desc"), u32(0), u32(name.length() + 1), l(name), b(0), new byte[12 + 67]));
        byte[] weisspunkt = cat(l("XYZ "), u32(0), u32(0xF6D6), u32(0x10000), u32(0xD32D));
        byte[] kurve = cat(l("curv"), u32(0), u32(0));
        byte[][] daten = {desc, weisspunkt, kurve};
        String[] zeichen = {"desc", "wtpt", "kTRC"};
        int pos = 128 + 4 + 12 * daten.length;
        byte[] tabelle = new byte[0];
        byte[] inhalt = new byte[0];
        for (int i = 0; i < daten.length; i++) {
            tabelle = cat(tabelle, l(zeichen[i]), u32(pos), u32(daten[i].length));
            inhalt = cat(inhalt, daten[i]);
            pos += daten[i].length;
        }
        byte[] kopf = new byte[128];
        System.arraycopy(u32(pos), 0, kopf, 0, 4);
        System.arraycopy(u32(0x02400000), 0, kopf, 8, 4);
        System.arraycopy(l("mntrGRAYXYZ "), 0, kopf, 12, 12);
        System.arraycopy(l("acsp"), 0, kopf, 36, 4);
        System.arraycopy(cat(u32(0xF6D6), u32(0x10000), u32(0xD32D)), 0, kopf, 68, 12);
        return cat(kopf, u32(daten.length), tabelle, inhalt);
    }

    private static byte[] auf4(byte[] d) {
        return java.util.Arrays.copyOf(d, (d.length + 3) / 4 * 4);
    }

    /** {@code APP2} mit einem Farbprofil (ein Teil). */
    public static Segment icc(byte[] profil) {
        return Segment.von(0xE2, cat(l("ICC_PROFILE"), b(0, 1, 1), profil));
    }

    // ------------------------------------------------------------------------------------------------ EXIF

    /** Ein TIFF-Eintrag: Marke, Art (2 = ASCII, 7 = Bytes, 4 = LONG, 5 = RATIONAL, 1 = BYTE), Wert. */
    public record Eintrag(int marke, int art, byte[] wert, int anzahl) {
        /** ASCII-Eintrag (mit abschliessender Null). */
        public static Eintrag text(int marke, String s) {
            byte[] w = cat(u(s), b(0));
            return new Eintrag(marke, 2, w, w.length);
        }

        /** Eintrag der Art UNDEFINED mit Kennung "ASCII" (Benutzerkommentar, GPS-Verfahren). */
        public static Eintrag kommentar(int marke, String s) {
            byte[] w = cat(l("ASCII"), b(0, 0, 0), u(s));
            return new Eintrag(marke, 7, w, w.length);
        }

        /** Eintrag der Art RATIONAL mit drei Brüchen (Nenner 1). */
        public static Eintrag rational3(int marke, int a, int bb, int c) {
            return new Eintrag(marke, 5, cat(u32(a), u32(1), u32(bb), u32(1), u32(c), u32(1)), 3);
        }
    }

    private static int ifdGroesse(List<Eintrag> e) {
        return 2 + 12 * e.size() + 4;
    }

    private static int datenGroesse(List<Eintrag> e) {
        int s = 0;
        for (Eintrag x : e) {
            if (x.wert().length > 4) {
                s += x.wert().length + (x.wert().length % 2);
            }
        }
        return s;
    }

    private static byte[] schreibeIfd(List<Eintrag> e, int ifdPos, int naechster) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] ifd = u16(e.size());
        o.write(ifd, 0, 2);
        int datenPos = ifdPos + ifdGroesse(e);
        ByteArrayOutputStream daten = new ByteArrayOutputStream();
        for (Eintrag x : e) {
            byte[] w = x.wert();
            byte[] feld = cat(u16(x.marke()), u16(x.art()), u32(x.anzahl()));
            o.write(feld, 0, feld.length);
            if (w.length > 4) {
                byte[] z = u32(datenPos + daten.size());
                o.write(z, 0, 4);
                daten.write(w, 0, w.length);
                if (w.length % 2 == 1) {
                    daten.write(0);
                }
            } else {
                byte[] z = java.util.Arrays.copyOf(w, 4);
                o.write(z, 0, 4);
            }
        }
        byte[] n = u32(naechster);
        o.write(n, 0, 4);
        byte[] d = daten.toByteArray();
        o.write(d, 0, d.length);
        return o.toByteArray();
    }

    /**
     * Ein TIFF-Teil nach EXIF (grosses Byteende): IFD0, optional EXIF-Unterverzeichnis, GPS-Unterverzeichnis und ein
     * Vorschaubild (IFD1). Die Zeiger auf die Unterverzeichnisse setzt die Methode selbst.
     */
    public static byte[] tiff(List<Eintrag> ifd0, List<Eintrag> exif, List<Eintrag> gps, byte[] vorschau) {
        List<Eintrag> i0 = new ArrayList<>(ifd0);
        int pos0 = 8;
        if (!exif.isEmpty()) {
            i0.add(new Eintrag(0x8769, 4, new byte[4], 1));
        }
        if (!gps.isEmpty()) {
            i0.add(new Eintrag(0x8825, 4, new byte[4], 1));
        }
        i0.sort((a, c) -> Integer.compare(a.marke(), c.marke()));
        int posExif = pos0 + ifdGroesse(i0) + datenGroesse(i0);
        int posGps = posExif + (exif.isEmpty() ? 0 : ifdGroesse(exif) + datenGroesse(exif));
        int posIfd1 = posGps + (gps.isEmpty() ? 0 : ifdGroesse(gps) + datenGroesse(gps));
        List<Eintrag> i0z = new ArrayList<>();
        for (Eintrag x : i0) {
            if (x.marke() == 0x8769) {
                i0z.add(new Eintrag(0x8769, 4, u32(posExif), 1));
            } else if (x.marke() == 0x8825) {
                i0z.add(new Eintrag(0x8825, 4, u32(posGps), 1));
            } else {
                i0z.add(x);
            }
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] kopf = cat(l("MM"), u16(42), u32(8));
        o.write(kopf, 0, kopf.length);
        byte[] a = schreibeIfd(i0z, pos0, vorschau == null ? 0 : posIfd1);
        o.write(a, 0, a.length);
        if (!exif.isEmpty()) {
            byte[] x = schreibeIfd(exif, posExif, 0);
            o.write(x, 0, x.length);
        }
        if (!gps.isEmpty()) {
            byte[] x = schreibeIfd(gps, posGps, 0);
            o.write(x, 0, x.length);
        }
        if (vorschau != null) {
            List<Eintrag> i1 = new ArrayList<>();
            int posBild = posIfd1 + 2 + 12 * 2 + 4;
            i1.add(new Eintrag(0x0201, 4, u32(posBild), 1));
            i1.add(new Eintrag(0x0202, 4, u32(vorschau.length), 1));
            byte[] x = schreibeIfd(i1, posIfd1, 0);
            o.write(x, 0, x.length);
            o.write(vorschau, 0, vorschau.length);
        }
        return o.toByteArray();
    }

    /** {@code APP1} mit EXIF-Teil. */
    public static Segment exif(byte[] tiff) {
        return Segment.von(0xE1, cat(l("Exif"), b(0, 0), tiff));
    }
}
