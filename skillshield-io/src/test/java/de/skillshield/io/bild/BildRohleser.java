package de.skillshield.io.bild;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Unabhaengiger Rohleser fuer die Nachweise der Pruefdateien (datei-import-screenshots T-3, AK-61 "prueft zuerst,
 * dass sie dort steht", Plan Kap. 10 "Nachweis der Fehlerstelle"): zerlegt PNG-Bloecke und JPEG-Abschnitte linear aus
 * Bytes, ohne das Bildpaket des JDK, und sucht Marken in Rohbytes (Latin-1/UTF-8 und UTF-16) und in entpackten
 * Bloecken. Er prueft nichts streng; er sagt nur, was in den Bytes steht.
 */
final class BildRohleser {

    private BildRohleser() { }

    /** Ein PNG-Block in einer Datei. */
    record PngBlock(String typ, int offset, long laenge, boolean crcStimmt) { }

    /** Ein JPEG-Abschnitt in einer Datei. */
    record JpegAbschnitt(int marker, int offset, int laenge) { }

    private static long u32(byte[] d, int p) {
        return ((d[p] & 0xFFL) << 24) | ((d[p + 1] & 0xFFL) << 16) | ((d[p + 2] & 0xFFL) << 8) | (d[p + 3] & 0xFFL);
    }

    private static int u16(byte[] d, int p) {
        return ((d[p] & 0xFF) << 8) | (d[p + 1] & 0xFF);
    }

    /** Beginnt die Datei mit der PNG-Kennung? */
    static boolean istPng(byte[] d) {
        if (d.length < 8) {
            return false;
        }
        for (int i = 0; i < 8; i++) {
            if (d[i] != BildBaukasten.PNG_KENNUNG[i]) {
                return false;
            }
        }
        return true;
    }

    /** Beginnt die Datei mit {@code FF D8 FF}? */
    static boolean istJpeg(byte[] d) {
        return d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF;
    }

    /** Die PNG-Bloecke, solange der Gang moeglich ist (bei unmoeglicher Laenge endet er dort). */
    static List<PngBlock> pngBloecke(byte[] d) {
        List<PngBlock> l = new ArrayList<>();
        int p = 8;
        while (istPng(d) && p + 12 <= d.length) {
            long len = u32(d, p);
            String typ = new String(d, p + 4, 4, StandardCharsets.ISO_8859_1);
            boolean passt = len <= d.length - p - 12;
            boolean crc = false;
            if (passt) {
                CRC32 c = new CRC32();
                c.update(d, p + 4, (int) len + 4);
                crc = c.getValue() == u32(d, p + 8 + (int) len);
            }
            l.add(new PngBlock(typ, p, len, crc));
            if (!passt) {
                break;
            }
            p += 12 + (int) len;
            if (typ.equals("IEND")) {
                break;
            }
        }
        return l;
    }

    /** Nutzlast des ersten Blocks dieses Typs, sonst {@code null}. */
    static byte[] pngNutzlast(byte[] d, String typ) {
        for (PngBlock b : pngBloecke(d)) {
            if (b.typ().equals(typ) && b.laenge() <= d.length - b.offset() - 12) {
                return java.util.Arrays.copyOfRange(d, b.offset() + 8, b.offset() + 8 + (int) b.laenge());
            }
        }
        return null;
    }

    /** Anzahl der Bloecke dieses Typs. */
    static int anzahl(List<PngBlock> bloecke, String typ) {
        int n = 0;
        for (PngBlock b : bloecke) {
            if (b.typ().equals(typ)) {
                n++;
            }
        }
        return n;
    }

    /** Breite und Hoehe aus dem ersten {@code IHDR}, sonst {@code null}. */
    static long[] pngMasse(byte[] d) {
        byte[] h = pngNutzlast(d, "IHDR");
        return h == null || h.length < 8 ? null : new long[] {u32(h, 0), u32(h, 4)};
    }

    /** Die JPEG-Abschnitte (linear; Entropiedaten werden bis zum naechsten echten Marker uebersprungen). */
    static List<JpegAbschnitt> jpegAbschnitte(byte[] d) {
        List<JpegAbschnitt> l = new ArrayList<>();
        int p = 2;
        while (istJpeg(d) && p + 1 < d.length) {
            if ((d[p] & 0xFF) != 0xFF) {
                break;
            }
            int m = d[p + 1] & 0xFF;
            if (m == 0xFF) {
                p++;
                continue;
            }
            if (m == 0xD9 || m == 0x01 || (m >= 0xD0 && m <= 0xD8)) {
                l.add(new JpegAbschnitt(m, p, 0));
                p += 2;
                if (m == 0xD9) {
                    break;
                }
                continue;
            }
            if (p + 4 > d.length) {
                break;
            }
            int len = u16(d, p + 2);
            l.add(new JpegAbschnitt(m, p, len));
            p += 2 + len;
            if (m == 0xDA) {
                while (p + 1 < d.length && !echterMarker(d, p)) {
                    p++;
                }
            }
        }
        return l;
    }

    /** {@code FF} gefolgt von etwas anderem als {@code 00}, {@code RSTn} und {@code FF}: ein echter Marker. */
    private static boolean echterMarker(byte[] d, int p) {
        int n = d[p + 1] & 0xFF;
        return (d[p] & 0xFF) == 0xFF && n != 0x00 && n != 0xFF && !(n >= 0xD0 && n <= 0xD7);
    }

    /** Anzahl der Abschnitte mit diesem Marker. */
    static int anzahlJpeg(List<JpegAbschnitt> a, int marker) {
        int n = 0;
        for (JpegAbschnitt x : a) {
            if (x.marker() == marker) {
                n++;
            }
        }
        return n;
    }

    /** Hoehe und Breite aus dem ersten {@code SOF} (0xC0 bis 0xCF ausser C4, C8, CC), sonst {@code null}. */
    static int[] jpegMasse(byte[] d) {
        for (JpegAbschnitt a : jpegAbschnitte(d)) {
            int m = a.marker();
            if (m >= 0xC0 && m <= 0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC && a.offset() + 9 <= d.length) {
                return new int[] {u16(d, a.offset() + 5), u16(d, a.offset() + 7)};
            }
        }
        return null;
    }

    /** Entpackt einen zlib-Strom bis hoechstens {@code max} Bytes; {@code null} bei Fehler. */
    static byte[] entpacke(byte[] zlib, int max) {
        Inflater inf = new Inflater();
        try {
            inf.setInput(zlib);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] puffer = new byte[8192];
            while (!inf.finished() && o.size() < max) {
                int n = inf.inflate(puffer);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) {
                    break;
                }
                o.write(puffer, 0, n);
            }
            return o.toByteArray();
        } catch (DataFormatException e) {
            return null;
        } finally {
            inf.end();
        }
    }

    /** Steht der Text roh in den Bytes (Latin-1/UTF-8 oder UTF-16 in beiden Byteordnungen)? */
    static boolean roh(byte[] d, String text) {
        return suche(d, text.getBytes(StandardCharsets.UTF_8))
                || suche(d, text.getBytes(StandardCharsets.UTF_16LE))
                || suche(d, text.getBytes(StandardCharsets.UTF_16BE));
    }

    /** Steht der Text in dem entpackten Teil hinter {@code ab} Bytes der Nutzlast? */
    static boolean entpackt(byte[] nutzlast, int ab, String text) {
        if (nutzlast == null || nutzlast.length <= ab) {
            return false;
        }
        byte[] x = entpacke(java.util.Arrays.copyOfRange(nutzlast, ab, nutzlast.length), 1 << 20);
        return x != null && suche(x, text.getBytes(StandardCharsets.UTF_8));
    }

    /** Naive Suche (die Dateien sind klein, die grossen werden nie durchsucht). */
    static boolean suche(byte[] d, byte[] n) {
        if (n.length == 0) {
            return true;
        }
        for (int i = 0; i + n.length <= d.length; i++) {
            if (d[i] == n[0]) {
                int k = 1;
                while (k < n.length && d[i + k] == n[k]) {
                    k++;
                }
                if (k == n.length) {
                    return true;
                }
            }
        }
        return false;
    }
}
