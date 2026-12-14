package de.skillshield.io.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Unabhaengiger Lesehilfen des Pruefstands (datei-import-pdf T-2): ein eigener Strom-Leser (Laengenangabe, Flate mit
 * Zaehler) fuer die Nachweise der Pruefdateien, die Suche einer Marke in Rohbytes, entpackten Stroemen und
 * UTF-16-Hexschreibweise sowie das Lesen des Textes mit PDFBox (als unabhaengiger Leser, nur ueber
 * {@link PdfMessHilfe}). Die Bereinigung {@link #bereinigt} ist der Nachbau von D-4 im Test. Nur Testcode.
 */
final class PdfPruefLese {

    static {
        PdfSchriftMapper.installieren();
    }

    private PdfPruefLese() { }

    /** Ein Strom der Datei: Woerterbuchtext davor und die Bytes so, wie sie stehen. */
    record Strom(String woerterbuch, byte[] daten) {
        boolean flate() {
            return woerterbuch.contains("/FlateDecode");
        }

        boolean bild() {
            return woerterbuch.contains("/Subtype /Image");
        }

        boolean anhang() {
            return woerterbuch.contains("/EmbeddedFile");
        }
    }

    /** Alle Stroeme mit direkter Laengenangabe, in Dateireihenfolge. */
    static List<Strom> stroeme(byte[] b) {
        String s = new String(b, StandardCharsets.ISO_8859_1);
        List<Strom> liste = new ArrayList<>();
        int pos = 0;
        while (true) {
            int i = s.indexOf("stream\n", pos);
            if (i < 0) {
                break;
            }
            if (i >= 3 && s.startsWith("end", i - 3)) {
                pos = i + 7;
                continue;
            }
            int o = s.lastIndexOf(" obj", i);
            String dict = o >= 0 ? s.substring(o, i) : "";
            int lp = dict.indexOf("/Length ");
            if (lp < 0) {
                pos = i + 7;
                continue;
            }
            int e = lp + 8;
            while (e < dict.length() && Character.isDigit(dict.charAt(e))) {
                e++;
            }
            int laenge = e > lp + 8 ? Integer.parseInt(dict.substring(lp + 8, e)) : -1;
            if (laenge < 0 || i + 7 + laenge > b.length) {
                pos = i + 7;
                continue;
            }
            liste.add(new Strom(dict, java.util.Arrays.copyOfRange(b, i + 7, i + 7 + laenge)));
            pos = i + 7 + laenge;
        }
        return liste;
    }

    /** Zaehlt die entpackten Bytes eines Flate-Stroms, hoechstens {@code grenze + 1}. */
    static long entpackteGroesse(byte[] daten, long grenze) {
        Inflater inf = new Inflater();
        inf.setInput(daten);
        byte[] puffer = new byte[1 << 16];
        long summe = 0;
        try {
            while (!inf.finished() && summe <= grenze) {
                int n = inf.inflate(puffer);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) {
                    break;
                }
                summe += n;
            }
        } catch (DataFormatException e) {
            return -1;
        } finally {
            inf.end();
        }
        return summe;
    }

    /** Entpackt einen Flate-Strom, hoechstens {@code max} Bytes; bei Fehler leer. */
    static byte[] entpackt(byte[] daten, int max) {
        Inflater inf = new Inflater();
        inf.setInput(daten);
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        byte[] puffer = new byte[1 << 16];
        try {
            while (!inf.finished() && aus.size() < max) {
                int n = inf.inflate(puffer);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) {
                    break;
                }
                aus.write(puffer, 0, n);
            }
        } catch (DataFormatException e) {
            return new byte[0];
        } finally {
            inf.end();
        }
        return aus.toByteArray();
    }

    /** Summe der entpackten Bytes aller Flate-Stroeme ohne Bild- und Anhangsstroeme (hoechstens je Strom grenze). */
    static long entpacktGesamt(byte[] datei, long grenzeJeStrom) {
        long summe = 0;
        for (Strom s : stroeme(datei)) {
            if (s.flate() && !s.bild() && !s.anhang()) {
                summe += Math.max(0, entpackteGroesse(s.daten(), grenzeJeStrom));
            }
        }
        return summe;
    }

    /** Groesse des groessten entpackten Flate-Stroms ohne Bild- und Anhangsstroeme. */
    static long groessterStrom(byte[] datei, long grenze) {
        long max = 0;
        for (Strom s : stroeme(datei)) {
            if (s.flate() && !s.bild() && !s.anhang()) {
                max = Math.max(max, entpackteGroesse(s.daten(), grenze));
            }
        }
        return max;
    }

    /** Ob die Marke roh, in einem entpackten Strom (bis 4 MiB) oder als UTF-16BE-Hex in den Bytes steht. */
    static boolean enthaelt(byte[] datei, String marke) {
        String roh = new String(datei, StandardCharsets.ISO_8859_1);
        if (roh.contains(marke)) {
            return true;
        }
        String hex = HexFormat.of().withUpperCase().formatHex(marke.getBytes(StandardCharsets.UTF_16BE));
        if (roh.contains(hex)) {
            return true;
        }
        for (Strom s : stroeme(datei)) {
            if (s.flate() && !s.bild()) {
                String t = new String(entpackt(s.daten(), 4 << 20), StandardCharsets.ISO_8859_1);
                if (t.contains(marke) || t.contains(hex)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Ob der Text (Latin-1) roh oder in einem entpackten Flate-Strom (bis 4 MiB, ohne Bilder) vorkommt. */
    static boolean enthaeltText(byte[] datei, String text) {
        if (rohEnthaelt(datei, text)) {
            return true;
        }
        for (Strom s : stroeme(datei)) {
            if (s.flate() && !s.bild() && !s.anhang()
                    && new String(entpackt(s.daten(), 4 << 20), StandardCharsets.ISO_8859_1).contains(text)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Vergleicht zwei Zeilenlisten, ohne bei einem Fehlschlag Inhalt zu nennen (die Korpora enthalten erfundene
     * Beispielkennwoerter, die nicht in Berichte gehoeren): gemeldet werden nur Listenlaengen sowie Index und Laenge
     * der ersten abweichenden Zeile.
     */
    static void gleich(List<String> soll, List<String> ist, String kontext) {
        if (soll.size() != ist.size()) {
            throw new AssertionError(kontext + ": Zeilenzahl " + ist.size() + " statt " + soll.size());
        }
        for (int i = 0; i < soll.size(); i++) {
            if (!soll.get(i).equals(ist.get(i))) {
                throw new AssertionError(kontext + ": Zeile " + i + " weicht ab (Laenge " + ist.get(i).length()
                        + " statt " + soll.get(i).length() + ")");
            }
        }
    }

    /** Wie {@link #gleich(List, List, String)} fuer einen Text: nur Laengen und Stelle der ersten Abweichung. */
    static void gleich(String soll, String ist, String kontext) {
        if (soll.equals(ist)) {
            return;
        }
        int p = 0;
        while (p < soll.length() && p < ist.length() && soll.charAt(p) == ist.charAt(p)) {
            p++;
        }
        throw new AssertionError(kontext + ": Text weicht ab Zeichen " + p + " ab (Laenge " + ist.length() + " statt "
                + soll.length() + ")");
    }

    /** Nur die Rohbytes (Latin-1), ohne Entpacken. */
    static boolean rohEnthaelt(byte[] datei, String text) {
        return new String(datei, StandardCharsets.ISO_8859_1).contains(text);
    }

    /** Der Text jeder Seite (Lage-sortiert, LF), ohne Zeilenenden an Anfang und Ende der Seite. */
    static List<String> seitenTexte(byte[] bytes) throws IOException {
        List<String> liste = new ArrayList<>();
        try (PDDocument d = PdfMessHilfe.streng(bytes)) {
            for (int p = 1; p <= d.getNumberOfPages(); p++) {
                PDFTextStripper s = new PDFTextStripper();
                s.setSortByPosition(true);
                s.setLineSeparator("\n");
                s.setPageEnd("\n");
                s.setStartPage(p);
                s.setEndPage(p);
                StringWriter w = new StringWriter();
                s.writeText(d, w);
                liste.add(w.toString().strip());
            }
        }
        return liste;
    }

    /** Der Text der Datei: Seiten mit Text, durch eine Leerzeile getrennt. */
    static String text(byte[] bytes) throws IOException {
        List<String> teile = new ArrayList<>();
        for (String t : seitenTexte(bytes)) {
            if (!t.isEmpty()) {
                teile.add(t);
            }
        }
        return String.join("\n\n", teile);
    }

    /** Die Zahl der Seiten, laut PDFBox streng geladen. */
    static int seitenzahl(byte[] bytes) throws IOException {
        try (PDDocument d = PdfMessHilfe.streng(bytes)) {
            return d.getNumberOfPages();
        }
    }

    /** Laedt streng und schliesst wieder (wirft bei einer nicht lesbaren Datei). */
    static void ladeStreng(byte[] bytes) throws IOException {
        try (PDDocument d = PdfMessHilfe.streng(bytes)) {
            d.getNumberOfPages();
        }
    }

    /** Nachbau von D-4 im Test: geschuetzte Leerzeichen zu Leerzeichen, unsichtbare Zeichen und Steuerzeichen weg. */
    static String bereinigt(String roh) {
        StringBuilder b = new StringBuilder(roh.length());
        roh.codePoints().forEach(c -> {
            if (c == 0xA0 || c == 0x202F) {
                b.append(' ');
            } else if (c == 0xAD || c >= 0x200B && c <= 0x200D || c == 0x2060 || c == 0xFEFF || c == 0xFFFD
                    || c == 0xFFFE || c == 0xFFFF) {
                return;
            } else if (c < 0x20 && c != '\n' && c != '\t' || c == 0x7F) {
                return;
            } else {
                b.appendCodePoint(c);
            }
        });
        return b.toString();
    }
}
