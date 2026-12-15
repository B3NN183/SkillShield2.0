package de.skillshield.io.bild;

import static de.skillshield.io.bild.BildBaukasten.b;
import static de.skillshield.io.bild.BildBaukasten.cat;
import static de.skillshield.io.bild.BildBaukasten.l;
import static de.skillshield.io.bild.BildBaukasten.u16;
import static de.skillshield.io.bild.BildBaukasten.u32;
import static de.skillshield.io.bild.BildLeckStellen.marke;

import de.skillshield.io.bild.BildBaukasten.Block;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import de.skillshield.io.bild.BildBaukasten.Roh;
import de.skillshield.io.bild.BildBaukasten.Segment;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Die boesen, die Grenz- und die gueltigen Pruefbilder (datei-import-screenshots T-3, Plan Kap. 8.3 und Kap. 10,
 * AK-2, AK-8 bis AK-14, AK-36, AK-38, AK-76): je Datei genau ein Sollwert ({@code M-n} oder {@code GELADEN}), die
 * Stufe, die ablehnen muss ({@link Stufe}), die Frist, die Endung, unter der die Datei geladen wird, und ein
 * Nachweis, dass die Datei ihren Fehler (oder ihre Grenzeigenschaft) wirklich traegt. Alles aus Bytes gebaut, ohne das
 * Bildpaket des JDK (AK-78): beschaedigte Dateien entstehen aus gueltigen durch genau einen Eingriff. Grosse
 * Dateien werden einmal gebaut und gemerkt. Ein Treffer im Pruefstand aendert das Produkt, nie den Pruefstand. Die
 * Marken der Dateien laufen ab 200 (eigener Bereich, getrennt von den Leckstellen).
 *
 * <p>Die Stufe {@code DEKODIERER} tragen nur die Dateien der Gruppe "Tabellen" (kaputte JPEG-Tabellen und Scan-Koepfe,
 * die die Vorpruefung laut D-20 nicht inhaltlich prueft). {@code EINORDNUNG} kommt hier nicht vor: Dateien mit Text im
 * Bild entstehen erst in T-4.
 */
final class BoeseBilder {

    /** Die Stufe des Produkts, die die Datei entscheiden muss (Plan Kap. 14). */
    enum Stufe { LESESTELLE, VORPRUEFUNG, DEKODIERER, EINORDNUNG, KEINE }

    /** Eine Million Bloecke zu je 12 Byte sind mehr als die erlaubten 10 MiB; so viele Bloecke passen hoechstens. */
    static final int BLOECKE_UNTER_GRENZE = 800_000;
    /** Eine Mebibyte. */
    static final int MIB = 1 << 20;

    /**
     * Eine Pruefdatei.
     *
     * @param name Kennung
     * @param gruppe Gruppe laut Plan Kap. 10
     * @param endung Endung, unter der die Datei geladen wird ({@code png} oder {@code jpg})
     * @param erwartung genau ein Sollwert: {@code M-n} oder {@code GELADEN}
     * @param auchErlaubt eine zweite zulaessige Meldung ({@code null} ausser bei der Zeitgrenze)
     * @param stufe die Stufe, die entscheiden muss
     * @param fristSekunden Frist, in der das Produkt entscheiden muss
     * @param datei Baufunktion
     * @param nachweis ob die Datei ihren Fehler (ihre Grenzeigenschaft) wirklich traegt
     * @param gueltig ob die Datei selbst gueltig ist (der JDK-Leser muss sie lesen)
     */
    record Boese(String name, String gruppe, String endung, String erwartung, String auchErlaubt, Stufe stufe,
            int fristSekunden, Supplier<byte[]> datei, Predicate<byte[]> nachweis, boolean gueltig) {

        /** Die Zeile fuer das Siegel: Sollwert, Stufe, Frist, Endung und Gueltigkeit gehoeren zur Datei. */
        String siegelKopf() {
            return name + "|" + gruppe + "|" + endung + "|" + erwartung + "|"
                    + (auchErlaubt == null ? "-" : auchErlaubt) + "|" + stufe + "|" + fristSekunden + "s|"
                    + (gueltig ? "gueltig" : "boese");
        }
    }

    private static final Map<String, byte[]> GEMERKT = new HashMap<>();

    private final List<Boese> liste = new ArrayList<>();
    private int markeNr = 200;

    private BoeseBilder() { }

    /** Alle Dateien in fester Reihenfolge. */
    static List<Boese> alle() {
        BoeseBilder x = new BoeseBilder();
        x.kopf();
        x.masse();
        x.bloecke();
        x.palette();
        x.pruefsummen();
        x.abschneiden();
        x.varianten();
        x.bomben();
        x.metadaten();
        x.gueltig();
        x.tabellen();
        x.formfehler();
        x.gueltigErgaenzung();
        return x.liste;
    }

    private static synchronized byte[] gemerkt(String schluessel, Supplier<byte[]> bauer) {
        return GEMERKT.computeIfAbsent(schluessel, k -> bauer.get()).clone();
    }

    private int naechste() {
        return markeNr++;
    }

    // ------------------------------------------------------------------------------------------------ Bausteine

    private void boese(String name, String gruppe, String endung, String erwartung, int frist,
            Supplier<byte[]> datei, Predicate<byte[]> nachweis) {
        Stufe stufe = erwartung.equals("M-3") || erwartung.equals("M-4") ? Stufe.LESESTELLE : Stufe.VORPRUEFUNG;
        liste.add(new Boese(name, gruppe, endung, erwartung, null, stufe, frist, datei, nachweis, false));
    }

    private void gueltig(String name, String gruppe, String endung, int frist, Supplier<byte[]> datei,
            Predicate<byte[]> nachweis) {
        liste.add(new Boese(name, gruppe, endung, "GELADEN", null, Stufe.KEINE, frist, datei, nachweis, true));
    }

    private static byte[] ersetzt(Png p, String typ, Block neu) {
        return p.ersetze(typ, neu).bytes();
    }

    private static Block ihdrBlock(long b, long h, int ft, int bt, int komp, int filter, int il) {
        return Block.von("IHDR", BildBaukasten.ihdr(b, h, ft, bt, komp, filter, il));
    }

    private static byte[] jpegSof(Jpeg j, int marker, byte[] nutzlast) {
        int i = j.erster(0xC0) >= 0 ? j.erster(0xC0) : j.erster(0xC2);
        j.segmente.set(i, Segment.von(marker, nutzlast));
        return j.bytes();
    }

    private static Predicate<byte[]> pngMasse(long b, long h) {
        return d -> {
            long[] m = BildRohleser.pngMasse(d);
            return m != null && m[0] == b && m[1] == h;
        };
    }

    private static Predicate<byte[]> jpegMasse(int b, int h) {
        return d -> {
            int[] m = BildRohleser.jpegMasse(d);
            return m != null && m[0] == h && m[1] == b;
        };
    }

    private static Predicate<byte[]> ihdrWert(int stelle, int wert) {
        return d -> {
            byte[] h = BildRohleser.pngNutzlast(d, "IHDR");
            return h != null && h.length == 13 && (h[stelle] & 0xFF) == wert;
        };
    }

    private static Predicate<byte[]> ihdrPaar(int farbtyp, int bittiefe) {
        return ihdrWert(9, farbtyp).and(ihdrWert(8, bittiefe));
    }

    private static boolean pngBlockUngueltigeCrc(byte[] d, String typ) {
        return BildRohleser.pngBloecke(d).stream().anyMatch(x -> x.typ().equals(typ) && !x.crcStimmt());
    }

    private static boolean beginntMit(byte[] d, byte[] kopf) {
        return d.length >= kopf.length && Arrays.equals(Arrays.copyOf(d, kopf.length), kopf);
    }

    private static byte[] png2424() {
        return Png.neu(24, 24, 0, 8).bytes();
    }

    // ------------------------------------------------------------------------------------------------ Gruppen

    private void kopf() {
        String g = "Kopf";
        boese("kopf-leer-png", g, "png", "M-3", 5, () -> new byte[0], d -> d.length == 0);
        boese("kopf-leer-jpg", g, "jpg", "M-3", 5, () -> new byte[0], d -> d.length == 0);
        byte[] text = l("Dies ist eine erfundene Textdatei und kein Bild.\n");
        boese("kopf-text-als-png", g, "png", "M-7", 5, () -> text.clone(), d -> !BildRohleser.istPng(d));
        boese("kopf-text-als-jpg", g, "jpg", "M-7", 5, () -> text.clone(), d -> !BildRohleser.istJpeg(d));
        byte[] pdf = l("%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\ntrailer\n<< /Root 1 0 R >>\n%%EOF\n");
        boese("kopf-pdf-als-png", g, "png", "M-7", 5, () -> pdf.clone(), d -> beginntMit(d, l("%PDF-")));
        byte[] zip = cat(b(0x50, 0x4B, 0x03, 0x04), new byte[26]);
        boese("kopf-zip-als-png", g, "png", "M-7", 5, () -> zip.clone(), d -> beginntMit(d, b(0x50, 0x4B, 3, 4)));
        byte[] gif = cat(l("GIF89a"), b(1, 0, 1, 0, 0, 0, 0, 0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0, 0x3B));
        boese("kopf-gif-als-png", g, "png", "M-7", 5, () -> gif.clone(), d -> beginntMit(d, l("GIF89a")));
        boese("kopf-jpeg-als-png", g, "png", "M-7", 5, () -> Jpeg.baseline(24, 24, 1).bytes(),
                BildRohleser::istJpeg);
        boese("kopf-png-als-jpg", g, "jpg", "M-7", 5, BoeseBilder::png2424, BildRohleser::istPng);
        boese("kopf-byte-davor-png", g, "png", "M-7", 5, () -> cat(b(0), png2424()),
                d -> !BildRohleser.istPng(d) && d.length > 9 && d[1] == (byte) 0x89);
        boese("kopf-byte-davor-jpg", g, "jpg", "M-7", 5, () -> cat(b(0), Jpeg.baseline(24, 24, 1).bytes()),
                d -> !BildRohleser.istJpeg(d) && d.length > 9 && (d[1] & 0xFF) == 0xFF);
        boese("kopf-nur-kennung-png", g, "png", "M-7", 5, () -> BildBaukasten.PNG_KENNUNG.clone(),
                d -> d.length == 8 && BildRohleser.istPng(d));
        boese("kopf-nur-soi-jpg", g, "jpg", "M-7", 5, () -> b(0xFF, 0xD8), d -> d.length == 2);
    }

    private void masse() {
        String g = "Masse";
        boese("kopf-riesig-png", g, "png", "M-23", 5,
                () -> ersetzt(Png.grau(20, 20), "IHDR", ihdrBlock(100_000, 100_000, 0, 8, 0, 0, 0)),
                pngMasse(100_000, 100_000));
        boese("kopf-riesig-jpeg", g, "jpg", "M-23", 5,
                () -> jpegSof(Jpeg.baseline(20, 20, 1), 0xC0, BildBaukasten.sofNutzlast(8, 65535, 65535, 1)),
                jpegMasse(65535, 65535));
        boese("masse-breite-0-png", g, "png", "M-7", 5,
                () -> ersetzt(Png.grau(20, 20), "IHDR", ihdrBlock(0, 20, 0, 8, 0, 0, 0)), pngMasse(0, 20));
        boese("masse-hoehe-0-png", g, "png", "M-7", 5,
                () -> ersetzt(Png.grau(20, 20), "IHDR", ihdrBlock(20, 0, 0, 8, 0, 0, 0)), pngMasse(20, 0));
        boese("masse-breite-0-jpeg", g, "jpg", "M-7", 5,
                () -> jpegSof(Jpeg.baseline(20, 20, 1), 0xC0, BildBaukasten.sofNutzlast(8, 20, 0, 1)),
                jpegMasse(0, 20));
        boese("masse-hoehe-0-jpeg", g, "jpg", "M-7", 5,
                () -> jpegSof(Jpeg.baseline(20, 20, 1), 0xC0, BildBaukasten.sofNutzlast(8, 0, 20, 1)),
                jpegMasse(20, 0));
        int[][] png = {{19, 20, 0}, {20, 19, 0}, {10001, 20, 0}, {20, 10001, 0}, {5101, 4901, 0}};
        for (int[] m : png) {
            boese("masse-" + m[0] + "x" + m[1] + "-png", g, "png", "M-23", 5, pngBauer(m[0], m[1]),
                    pngMasse(m[0], m[1]));
        }
        int[][] pngOk = {{20, 20, 5}, {10000, 20, 5}, {20, 10000, 5}, {5000, 5000, 30}};
        for (int[] m : pngOk) {
            gueltig("masse-" + m[0] + "x" + m[1] + "-png", g, "png", m[2], pngBauer(m[0], m[1]),
                    pngMasse(m[0], m[1]));
        }
        int[][] jpeg = {{19, 20}, {20, 19}, {10001, 20}, {5101, 4901}};
        for (int[] m : jpeg) {
            boese("masse-" + m[0] + "x" + m[1] + "-jpeg", g, "jpg", "M-23", 5, jpegBauer(m[0], m[1]),
                    jpegMasse(m[0], m[1]));
        }
        gueltig("masse-20x20-jpeg", g, "jpg", 5, jpegBauer(20, 20), jpegMasse(20, 20));
        gueltig("masse-10000x20-jpeg", g, "jpg", 5, jpegBauer(10000, 20), jpegMasse(10000, 20));
    }

    private static Supplier<byte[]> pngBauer(int b, int h) {
        return () -> b * (long) h > 1_000_000 ? gemerkt("png-" + b + "x" + h, () -> Png.grau(b, h).bytes())
                : Png.grau(b, h).bytes();
    }

    private static Supplier<byte[]> jpegBauer(int b, int h) {
        return () -> b * (long) h > 1_000_000 ? gemerkt("jpeg-" + b + "x" + h, () -> Jpeg.baseline(b, h, 1).bytes())
                : Jpeg.baseline(b, h, 1).bytes();
    }

    private static byte[] vieleBloecke(int n) {
        Png p = Png.grau(20, 20);
        byte[] idat = p.bloecke.get(p.erster("IDAT")).bytes();
        byte[] leer = Block.von("IDAT", new byte[0]).bytes();
        p.bloecke.remove(p.erster("IDAT"));
        ByteArrayOutputStream o = new ByteArrayOutputStream(n * 12 + 1024);
        o.write(BildBaukasten.PNG_KENNUNG, 0, 8);
        byte[] ihdr = p.bloecke.get(0).bytes();
        o.write(ihdr, 0, ihdr.length);
        for (int i = 0; i < n; i++) {
            o.write(leer, 0, leer.length);
        }
        o.write(idat, 0, idat.length);
        byte[] iend = Block.von("IEND", new byte[0]).bytes();
        o.write(iend, 0, iend.length);
        return o.toByteArray();
    }

    private void bloecke() {
        String g = "Bloecke";
        boese("eine-million-bloecke", g, "png", "M-4", 5,
                () -> gemerkt("bloecke-1m", () -> vieleBloecke(1_000_000)), d -> d.length > 10 * MIB);
        boese("bloecke-800000", g, "png", "M-7", 30,
                () -> gemerkt("bloecke-800k", () -> vieleBloecke(BLOECKE_UNTER_GRENZE)),
                d -> d.length <= 10 * MIB && BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IDAT") > 100_000);
        boese("blocklaenge-4gib", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            p.bloecke.set(p.erster("IDAT"), p.bloecke.get(p.erster("IDAT")).mitLaenge(0xFFFFFFFFL));
            return p.bytes();
        }, d -> BildRohleser.pngBloecke(d).stream().anyMatch(x -> x.laenge() == 0xFFFFFFFFL));
        boese("blocklaenge-ueber-ende", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            Block idat = p.bloecke.get(p.erster("IDAT"));
            p.bloecke.set(p.erster("IDAT"), idat.mitLaenge(idat.daten().length + 1000L));
            return p.bytes();
        }, d -> BildRohleser.pngBloecke(d).stream().anyMatch(x -> x.typ().equals("IDAT")
                && x.laenge() > d.length - x.offset() - 12));
        boese("jpeg-100000-marker", g, "jpg", "M-7", 30, () -> gemerkt("jpeg-marker", () -> {
            Jpeg j = Jpeg.baseline(24, 24, 1);
            j.segmente.addAll(1, java.util.Collections.nCopies(100_000, Segment.von(0xFE, new byte[0])));
            return j.bytes();
        }), d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xFE) >= 100_000);
        boese("abschnitt-ueber-ende", g, "jpg", "M-7", 5, () -> {
            Jpeg j = Jpeg.baseline(24, 24, 1);
            j.nachSoi(BildBaukasten.app(1, "Test", new byte[10]).mitLaenge(65535), 0);
            return j.bytes();
        }, d -> BildRohleser.jpegAbschnitte(d).stream().anyMatch(x -> x.marker() == 0xE1 && x.laenge() == 65535
                && x.offset() + 2 + x.laenge() > d.length));
        boese("jpeg-viele-scans", g, "jpg", "M-7", 10, () -> {
            Jpeg j = Jpeg.progressiv(24, 24, 1);
            Segment ac = j.segmente.get(j.segmente.size() - 2);
            for (int i = 0; i < 70; i++) {
                j.segmente.add(j.segmente.size() - 1, ac);
            }
            return j.bytes();
        }, d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xDA) > 64);
        liste.add(new Boese("adam7-5000x5000", g, "png", "GELADEN", "M-21", Stufe.KEINE, 30,
                () -> gemerkt("adam7-5000", () -> Png.neu(5000, 5000, 0, 8, 1).bytes()),
                pngMasse(5000, 5000).and(ihdrWert(12, 1)).and(d -> d.length <= 10 * MIB), true));
        boese("zwei-ihdr", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            p.bloecke.add(1, p.bloecke.get(0));
            return p.bytes();
        }, d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IHDR") == 2);
        boese("masse-widerspruch-png", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            p.bloecke.add(1, ihdrBlock(40, 40, 0, 8, 0, 0, 0));
            return p.bytes();
        }, d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IHDR") == 2);
        boese("ihdr-nicht-erster", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            p.bloecke.add(0, BildBaukasten.tEXt("Titel", "Pruefbild"));
            return p.bytes();
        }, d -> !BildRohleser.pngBloecke(d).get(0).typ().equals("IHDR"));
        boese("ohne-ihdr", g, "png", "M-7", 5, () -> Png.grau(20, 20).entferne("IHDR").bytes(),
                d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IHDR") == 0);
        boese("jpeg-zwei-sof", g, "jpg", "M-7", 5, () -> {
            Jpeg j = Jpeg.baseline(24, 24, 1);
            j.segmente.add(j.erster(0xC0), j.segmente.get(j.erster(0xC0)));
            return j.bytes();
        }, d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xC0) == 2);
        boese("jpeg-masse-widerspruch", g, "jpg", "M-7", 5, () -> {
            Jpeg j = Jpeg.baseline(24, 24, 1);
            j.segmente.add(j.erster(0xC0), Segment.von(0xC0, BildBaukasten.sofNutzlast(8, 48, 48, 1)));
            return j.bytes();
        }, d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xC0) == 2);
        boese("jpeg-ohne-sof", g, "jpg", "M-7", 5, () -> Jpeg.baseline(24, 24, 1).entferne(0xC0).bytes(),
                d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xC0) == 0);
        boese("jpeg-sos-vor-sof", g, "jpg", "M-7", 5, () -> {
            Jpeg j = Jpeg.baseline(24, 24, 1);
            Segment sof = j.segmente.remove(j.erster(0xC0));
            j.segmente.add(j.erster(0xDA) + 1, sof);
            return j.bytes();
        }, d -> {
            List<BildRohleser.JpegAbschnitt> a = BildRohleser.jpegAbschnitte(d);
            return a.stream().map(BildRohleser.JpegAbschnitt::marker).toList().indexOf(0xDA)
                    < a.stream().map(BildRohleser.JpegAbschnitt::marker).toList().indexOf(0xC0);
        });
    }

    private void palette() {
        String g = "Palette";
        boese("palette-zu-lang-257", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(20, 20, 3, 8), "PLTE", Block.von("PLTE", BildBaukasten.palette(257))),
                d -> BildRohleser.pngNutzlast(d, "PLTE").length == 771);
        boese("palette-ueber-bittiefe", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(20, 20, 3, 2), "PLTE", Block.von("PLTE", BildBaukasten.palette(5))),
                d -> BildRohleser.pngNutzlast(d, "PLTE").length == 15);
        boese("palette-laenge-nicht-3er", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(20, 20, 3, 8), "PLTE",
                        Block.von("PLTE", Arrays.copyOf(BildBaukasten.palette(4), 10))),
                d -> BildRohleser.pngNutzlast(d, "PLTE").length == 10);
        boese("palette-zweimal", g, "png", "M-7", 5, () -> {
            Png p = Png.neu(20, 20, 3, 8);
            p.bloecke.add(p.erster("PLTE"), p.bloecke.get(p.erster("PLTE")));
            return p.bytes();
        }, d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "PLTE") == 2);
        boese("palette-nach-idat", g, "png", "M-7", 5, () -> {
            Png p = Png.neu(20, 20, 3, 8);
            Block plte = p.bloecke.remove(p.erster("PLTE"));
            p.nach("IDAT", plte);
            return p.bytes();
        }, d -> {
            List<String> t = BildRohleser.pngBloecke(d).stream().map(BildRohleser.PngBlock::typ).toList();
            return t.indexOf("PLTE") > t.indexOf("IDAT");
        });
        boese("palette-fehlt-farbtyp-3", g, "png", "M-7", 5, () -> Png.neu(20, 20, 3, 8).entferne("PLTE").bytes(),
                d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "PLTE") == 0 && ihdrWert(9, 3).test(d));
        boese("trns-zu-lang", g, "png", "M-7", 5, () -> {
            Png p = Png.neu(20, 20, 3, 2);
            p.nach("PLTE", Block.von("tRNS", b(255, 128, 64, 32, 16)));
            return p.bytes();
        }, d -> BildRohleser.pngNutzlast(d, "tRNS").length == 5 && BildRohleser.pngNutzlast(d, "PLTE").length == 12);
    }

    private void pruefsummen() {
        String g = "Pruefsummen";
        boese("crc-falsch-idat", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            p.bloecke.set(p.erster("IDAT"), p.bloecke.get(p.erster("IDAT")).mitCrc(0x12345678));
            return p.bytes();
        }, d -> pngBlockUngueltigeCrc(d, "IDAT"));
        boese("crc-falsch-ihdr", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            p.bloecke.set(0, p.bloecke.get(0).mitCrc(0x12345678));
            return p.bytes();
        }, d -> pngBlockUngueltigeCrc(d, "IHDR"));
        boese("crc-falsch-nebenblock", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            p.zusatz(BildBaukasten.tEXt("Titel", "Pruefbild").mitCrc(0x12345678));
            return p.bytes();
        }, d -> pngBlockUngueltigeCrc(d, "tEXt"));
        boese("crc-falsch-iend", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            p.bloecke.set(p.erster("IEND"), p.bloecke.get(p.erster("IEND")).mitCrc(0x12345678));
            return p.bytes();
        }, d -> pngBlockUngueltigeCrc(d, "IEND"));
    }

    /** Ein 20-mal-20-Graubild, dessen Bilddaten um {@code roh} von der Soll-Laenge abweichen. */
    private static Supplier<byte[]> idatVariante(Roh roh) {
        return () -> ersetzt(Png.grau(20, 20), "IDAT",
                Block.von("IDAT", BildBaukasten.pngDaten(20, 20, 0, 8, 0, 0, roh)));
    }

    private static Predicate<byte[]> entpacktLaenge(long soll) {
        return d -> BildRohleser.entpacke(BildRohleser.pngNutzlast(d, "IDAT"), MIB).length == soll;
    }

    private static byte[] zlibMitWoerterbuch(byte[] z) {
        int flg = (z[1] & 0xE0) | 0x20;
        int rest = ((z[0] & 0xFF) * 256 + flg) % 31;
        if (rest != 0) {
            flg += 31 - rest;
        }
        return cat(b(z[0], flg), b(0, 0, 0, 1), Arrays.copyOfRange(z, 2, z.length));
    }

    private void abschneiden() {
        String g = "Abschneiden";
        boese("abgeschnitten-png", g, "png", "M-7", 5, () -> {
            byte[] d = Png.neu(64, 64, 2, 8).bytes();
            return Arrays.copyOf(d, d.length * 6 / 10);
        }, d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IEND") == 0 && d.length > 40);
        boese("abgeschnitten-jpeg", g, "jpg", "M-7", 5, () -> {
            // gross genug, dass der Schnitt bei 60 Prozent mitten in den Entropiedaten liegt (Tabellen: rund 650 Byte)
            byte[] d = Jpeg.baseline(640, 480, 3).bytes();
            return Arrays.copyOf(d, d.length * 6 / 10);
        }, d -> !(d[d.length - 2] == (byte) 0xFF && d[d.length - 1] == (byte) 0xD9)
                && BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xDA) == 1);
        boese("ohne-iend", g, "png", "M-7", 5, () -> Png.grau(20, 20).entferne("IEND").bytes(),
                d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IEND") == 0);
        boese("ohne-eoi", g, "jpg", "M-7", 5, () -> Jpeg.baseline(24, 24, 1).entferne(0xD9).bytes(),
                d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xD9) == 0);
        long soll = BildBaukasten.sollLaenge(20, 20, 0, 8, 0);
        boese("idat-zu-kurz", g, "png", "M-7", 5, idatVariante(new Roh(-1, 0, 0)), entpacktLaenge(soll - 21));
        boese("idat-zeile-zu-viel", g, "png", "M-7", 5, idatVariante(new Roh(1, 0, 0)), entpacktLaenge(soll + 21));
        boese("idat-ein-byte-zu-viel", g, "png", "M-7", 5, idatVariante(new Roh(0, 0, 1)), entpacktLaenge(soll + 1));
        boese("filterbyte-5", g, "png", "M-7", 5, idatVariante(new Roh(0, 5, 0)),
                d -> BildRohleser.entpacke(BildRohleser.pngNutzlast(d, "IDAT"), MIB)[0] == 5);
        boese("idat-leer", g, "png", "M-7", 5, () -> ersetzt(Png.grau(20, 20), "IDAT", Block.von("IDAT", new byte[0])),
                d -> BildRohleser.pngNutzlast(d, "IDAT").length == 0);
        boese("zlib-adler-falsch", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            byte[] z = p.bloecke.get(p.erster("IDAT")).daten().clone();
            z[z.length - 1] ^= 0x55;
            return ersetzt(p, "IDAT", Block.von("IDAT", z));
        }, d -> BildRohleser.entpacke(BildRohleser.pngNutzlast(d, "IDAT"), MIB) == null);
        boese("zlib-kopf-kaputt", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            byte[] z = p.bloecke.get(p.erster("IDAT")).daten().clone();
            z[0] = 0;
            return ersetzt(p, "IDAT", Block.von("IDAT", z));
        }, d -> BildRohleser.pngNutzlast(d, "IDAT")[0] == 0);
        boese("zlib-woerterbuch", g, "png", "M-7", 5, () -> {
            Png p = Png.grau(20, 20);
            return ersetzt(p, "IDAT", Block.von("IDAT", zlibMitWoerterbuch(p.bloecke.get(p.erster("IDAT")).daten())));
        }, d -> (BildRohleser.pngNutzlast(d, "IDAT")[1] & 0x20) != 0);
    }

    private void varianten() {
        String g = "Varianten";
        byte[] vier = BildBaukasten.sofNutzlast(8, 24, 24, 4);
        boese("jpeg-cmyk", g, "jpg", "M-7", 5, () -> jpegSof(Jpeg.baseline(24, 24, 3), 0xC0, vier),
                d -> d.length > 0 && BildRohleser.jpegAbschnitte(d).stream().anyMatch(x -> x.marker() == 0xC0
                        && d[x.offset() + 9] == 4));
        boese("jpeg-ycck", g, "jpg", "M-7", 5, () -> {
            Jpeg j = Jpeg.baseline(24, 24, 3);
            j.nachSoi(BildBaukasten.adobe(2), 0);
            return jpegSof(j, 0xC0, vier);
        }, d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xEE) == 1);
        boese("jpeg-12bit", g, "jpg", "M-7", 5,
                () -> jpegSof(Jpeg.baseline(24, 24, 1), 0xC1, BildBaukasten.sofNutzlast(12, 24, 24, 1)),
                d -> BildRohleser.jpegAbschnitte(d).stream().anyMatch(x -> x.marker() == 0xC1
                        && d[x.offset() + 4] == 12));
        int[][] sofs = {{0xC3, 3}, {0xC9, 9}, {0xC5, 5}};
        String[] namen = {"jpeg-verlustfrei-sof3", "jpeg-arithmetisch-sof9", "jpeg-hierarchisch-sof5"};
        for (int i = 0; i < sofs.length; i++) {
            int marker = sofs[i][0];
            boese(namen[i], g, "jpg", "M-7", 5,
                    () -> jpegSof(Jpeg.baseline(24, 24, 1), marker, BildBaukasten.sofNutzlast(8, 24, 24, 1)),
                    d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), marker) == 1);
        }
        boese("jpeg-2-komponenten", g, "jpg", "M-7", 5,
                () -> jpegSof(Jpeg.baseline(24, 24, 1), 0xC0, BildBaukasten.sofNutzlast(8, 24, 24, 2)),
                d -> BildRohleser.jpegAbschnitte(d).stream()
                        .anyMatch(x -> x.marker() == 0xC0 && d[x.offset() + 9] == 2));
        boese("png-farbtyp-2-bittiefe-4", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(24, 24, 2, 8), "IHDR", ihdrBlock(24, 24, 2, 4, 0, 0, 0)), ihdrPaar(2, 4));
        boese("png-farbtyp-3-bittiefe-16", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(24, 24, 3, 8), "IHDR", ihdrBlock(24, 24, 3, 16, 0, 0, 0)), ihdrPaar(3, 16));
        boese("png-farbtyp-5", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(24, 24, 0, 8), "IHDR", ihdrBlock(24, 24, 5, 8, 0, 0, 0)), ihdrPaar(5, 8));
        boese("png-bittiefe-3", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(24, 24, 0, 8), "IHDR", ihdrBlock(24, 24, 0, 3, 0, 0, 0)), ihdrPaar(0, 3));
        boese("png-kompression-1", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(24, 24, 0, 8), "IHDR", ihdrBlock(24, 24, 0, 8, 1, 0, 0)), ihdrWert(10, 1));
        boese("png-filter-1", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(24, 24, 0, 8), "IHDR", ihdrBlock(24, 24, 0, 8, 0, 1, 0)), ihdrWert(11, 1));
        boese("png-interlace-2", g, "png", "M-7", 5,
                () -> ersetzt(Png.neu(24, 24, 0, 8), "IHDR", ihdrBlock(24, 24, 0, 8, 0, 0, 2)), ihdrWert(12, 2));
        boese("png-kritischer-block-unbekannt", g, "png", "M-7", 5,
                () -> Png.grau(24, 24).zusatz(Block.von("ABCD", b(1, 2, 3, 4))).bytes(),
                d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "ABCD") == 1);
    }

    private static Block profilBlock(String typ, String name, long n) {
        return switch (typ) {
            case "iCCP" -> Block.von("iCCP", cat(l(name), b(0, 0), BildBaukasten.zlibNullen(n)));
            case "zTXt" -> Block.von("zTXt", cat(l(name), b(0, 0), BildBaukasten.zlibNullen(n)));
            default -> Block.von("iTXt", cat(l(name), b(0, 1, 0, 0, 0), BildBaukasten.zlibNullen(n)));
        };
    }

    private static Predicate<byte[]> entpacktMindestens(String typ, int ab, long n) {
        return d -> {
            byte[] x = BildRohleser.pngNutzlast(d, typ);
            if (x == null) {
                return false;
            }
            byte[] e = BildRohleser.entpacke(Arrays.copyOfRange(x, ab, x.length), (int) n);
            return e != null && e.length >= n;
        };
    }

    private void bomben() {
        String g = "Bomben";
        boese("bombe-idat-1gib", g, "png", "M-7", 10, () -> gemerkt("bombe-idat", () -> ersetzt(Png.grau(100, 100),
                "IDAT", Block.von("IDAT", BildBaukasten.zlibNullen(1L << 30)))),
                d -> d.length < 5 * MIB && BildRohleser.entpacke(BildRohleser.pngNutzlast(d, "IDAT"), 4 * MIB)
                        .length >= 4 * MIB);
        long ueber = 16L * MIB + 1;
        boese("bombe-iccp-17mib", g, "png", "M-7", 10, () -> gemerkt("bombe-iccp", () -> Png.grau(24, 24)
                .zusatz(profilBlock("iCCP", "Profil", 17L * MIB)).bytes()),
                entpacktMindestens("iCCP", 8, ueber));
        boese("bombe-ztxt-20mib", g, "png", "M-7", 10, () -> gemerkt("bombe-ztxt", () -> Png.grau(24, 24)
                .zusatz(profilBlock("zTXt", "Titel", 20L * MIB)).bytes()), entpacktMindestens("zTXt", 7, ueber));
        boese("bombe-itxt-20mib", g, "png", "M-7", 10, () -> gemerkt("bombe-itxt", () -> Png.grau(24, 24)
                .zusatz(profilBlock("iTXt", "Titel", 20L * MIB)).bytes()), entpacktMindestens("iTXt", 10, ueber));
        boese("iccp-16mib-plus-1", g, "png", "M-7", 10, () -> gemerkt("iccp-plus", () -> Png.grau(24, 24)
                .zusatz(profilBlock("iCCP", "Profil", ueber)).bytes()), entpacktMindestens("iCCP", 8, ueber));
        gueltig("iccp-genau-16mib", g, "png", 10, () -> gemerkt("iccp-genau", () -> Png.grau(24, 24)
                .zusatz(profilBlock("iCCP", "Profil", 16L * MIB)).bytes()), d -> {
                    byte[] x = BildRohleser.pngNutzlast(d, "iCCP");
                    byte[] e = BildRohleser.entpacke(Arrays.copyOfRange(x, 8, x.length), 17 * MIB);
                    return e != null && e.length == 16 * MIB;
                });
    }

    private static byte[] apng() {
        String m = marke(205);
        Png p = Png.grau(24, 24);
        byte[] fcTL0 = cat(u32(0), u32(24), u32(24), u32(0), u32(0), u16(1), u16(10), b(0, 0));
        byte[] zeilen = new byte[24 * 25];
        for (int y = 0; y < 24; y++) {
            System.arraycopy(l(m), 0, zeilen, y * 25 + 1, 24);
        }
        byte[] fcTL1 = cat(u32(1), u32(24), u32(24), u32(0), u32(0), u16(1), u16(10), b(0, 0));
        p.zusatz(Block.von("acTL", cat(u32(2), u32(0))));
        p.zusatz(Block.von("fcTL", fcTL0));
        p.nach("IDAT", Block.von("fcTL", fcTL1));
        p.nach("fcTL", Block.von("fdAT", cat(u32(2), BildBaukasten.zlib(zeilen))));
        return p.bytes();
    }

    private static byte[] mitAnhang(byte[] d, String marke) {
        return cat(d, l("Ende-der-Bilddaten "), l(marke));
    }

    private void metadaten() {
        String g = "Metadaten";
        int n1 = naechste();
        int n2 = naechste();
        int n3 = naechste();
        gueltig("nach-iend-png", g, "png", 10, () -> mitAnhang(Png.grau(24, 24).bytes(), marke(n1)),
                d -> BildRohleser.roh(d, marke(n1)) && BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IEND") == 1);
        gueltig("nach-eoi-jpeg", g, "jpg", 10, () -> mitAnhang(Jpeg.baseline(24, 24, 1).bytes(), marke(n2)),
                d -> BildRohleser.roh(d, marke(n2))
                        && BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xD9) == 1);
        gueltig("apng-zweites-einzelbild", g, "png", 10, BoeseBilder::apng, d -> {
            List<BildRohleser.PngBlock> bl = BildRohleser.pngBloecke(d);
            return BildRohleser.anzahl(bl, "acTL") == 1 && BildRohleser.anzahl(bl, "fdAT") == 1
                    && !BildRohleser.roh(d, marke(205))
                    && BildRohleser.entpackt(BildRohleser.pngNutzlast(d, "fdAT"), 4, marke(205));
        });
        gueltig("verweise-metadaten-jpeg", g, "jpg", 10, () -> {
            Jpeg j = Jpeg.baseline(24, 24, 1);
            j.nachSoi(BildBaukasten.icc(BildBaukasten.iccProfil("http://example.org/profil")), 0);
            j.nachSoi(BildBaukasten.xmp("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://example.org/"
                    + "rdf\"><rdf:Description rdf:about=\"http://example.org/quelle\"/></rdf:RDF></x:xmpmeta>"), 0);
            List<BildBaukasten.Eintrag> e = List.of(
                    BildBaukasten.Eintrag.text(0x010E, "\\\\example.org\\freigabe\\bild.png"));
            j.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(e, List.of(), List.of(), null)), 0);
            return j.bytes();
        }, d -> BildRohleser.roh(d, "http://example.org/quelle") && BildRohleser.roh(d, "http://example.org/profil"));
        gueltig("png-nebenbloecke-bekannt-und-unbekannt", g, "png", 10, () -> {
            Png p = Png.grau(24, 24);
            BildBaukasten.bekannteNebenbloecke().forEach(p::zusatz);
            p.zusatz(Block.von("prVt", b(1, 2, 3)));
            return p.bytes();
        }, d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "gAMA") == 1
                && BildRohleser.anzahl(BildRohleser.pngBloecke(d), "prVt") == 1);
        gueltig("jpeg-alle-anwendungsabschnitte", g, "jpg", 10, () -> {
            Jpeg j = Jpeg.baseline(24, 24, 1);
            j.nachSoi(BildBaukasten.app(5, "Privat", b(1, 2, 3)), 0);
            j.nachSoi(BildBaukasten.com("Kommentar ohne Marke"), 0);
            j.nachSoi(BildBaukasten.icc(BildBaukasten.iccProfil("Prueffarbe")), 0);
            j.nachSoi(BildBaukasten.iptc(120, "Beschreibung ohne Marke"), 0);
            j.nachSoi(BildBaukasten.xmp("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"/>"), 0);
            j.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(List.of(BildBaukasten.Eintrag.text(0x010E, "Pruefbild")),
                    List.of(), List.of(), null)), 0);
            j.nachSoi(BildBaukasten.jfif(), 0);
            return j.bytes();
        }, d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xE1) == 2
                && BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xFE) == 1);
        gueltig("jpeg-exif-drehung-90", g, "jpg", 10, () -> {
            Jpeg j = Jpeg.baseline(32, 16, 1);
            List<BildBaukasten.Eintrag> e = List.of(new BildBaukasten.Eintrag(0x0112, 3, u16(6), 1));
            j.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(e, List.of(), List.of(), null)), 0);
            return j.bytes();
        }, d -> jpegMasse(32, 16).test(d) && BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xE1) == 1);
        gueltig("jpeg-zweites-bild-nach-eoi", g, "jpg", 10, () -> cat(Jpeg.baseline(24, 24, 1).bytes(),
                Jpeg.baseline(16, 16, 1).nachSoi(BildBaukasten.com(marke(n3)), 0).bytes()),
                d -> BildRohleser.roh(d, marke(n3)) && jpegMasse(24, 24).test(d));
    }

    private void gueltig() {
        String g = "Gueltig";
        int[][] farben = {{0, 1}, {0, 2}, {0, 4}, {0, 8}, {0, 16}, {2, 8}, {2, 16}, {3, 1}, {3, 2}, {3, 4}, {3, 8},
            {4, 8}, {4, 16}, {6, 8}, {6, 16}};
        for (int[] f : farben) {
            gueltig("png-farbtyp-" + f[0] + "-bittiefe-" + f[1], g, "png", 5, () -> Png.neu(32, 24, f[0], f[1]).bytes(),
                    ihdrPaar(f[0], f[1]));
        }
        int[][] adam = {{0, 8}, {2, 8}, {3, 4}, {6, 16}};
        for (int[] f : adam) {
            gueltig("png-adam7-farbtyp-" + f[0] + "-bittiefe-" + f[1], g, "png", 5,
                    () -> Png.neu(32, 24, f[0], f[1], 1).bytes(), ihdrPaar(f[0], f[1]).and(ihdrWert(12, 1)));
        }
        gueltig("png-palette-mit-transparenz", g, "png", 5, () -> {
            Png p = Png.neu(32, 24, 3, 2);
            p.nach("PLTE", Block.von("tRNS", b(255, 128, 0)));
            return p.bytes();
        }, d -> BildRohleser.pngNutzlast(d, "tRNS").length == 3);
        gueltig("png-idat-in-drei-teilen", g, "png", 5, () -> Png.neu(64, 64, 2, 8).idatTeile(3).bytes(),
                d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IDAT") == 3);
        gueltig("jpeg-baseline-grau", g, "jpg", 5, () -> Jpeg.baseline(32, 24, 1).bytes(), jpegMasse(32, 24));
        gueltig("jpeg-baseline-ycbcr", g, "jpg", 5, () -> Jpeg.baseline(32, 24, 3).bytes(), jpegMasse(32, 24));
        gueltig("jpeg-progressiv-grau", g, "jpg", 5, () -> Jpeg.progressiv(32, 24, 1).bytes(),
                jpegMasse(32, 24).and(d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xC2) == 1));
        gueltig("jpeg-progressiv-ycbcr", g, "jpg", 5, () -> Jpeg.progressiv(32, 24, 3).bytes(),
                jpegMasse(32, 24).and(d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xDA) == 4));
        gueltig("jpeg-adobe-rgb-ohne-umwandlung", g, "jpg", 5, () -> {
            Jpeg j = Jpeg.baseline(32, 24, 3);
            j.nachSoi(BildBaukasten.adobe(0), 0);
            return j.bytes();
        }, d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xEE) == 1);
    }

    // ------------------------------------------------------------------------------------------ Tabellen, Scans

    private static byte[] jpegNutzlast(byte[] d, int marker, int n) {
        int k = 0;
        for (BildRohleser.JpegAbschnitt a : BildRohleser.jpegAbschnitte(d)) {
            if (a.marker() == marker && k++ == n) {
                return Arrays.copyOfRange(d, a.offset() + 4, Math.min(d.length, a.offset() + 2 + a.laenge()));
            }
        }
        return new byte[0];
    }

    /** Aendert die Nutzlast des {@code n}-ten Abschnitts mit diesem Marker; die Entropiedaten bleiben. */
    private static byte[] aendere(Jpeg j, int marker, int n, UnaryOperator<byte[]> f) {
        int k = 0;
        for (int i = 0; i < j.segmente.size(); i++) {
            Segment s = j.segmente.get(i);
            if (s.marker() == marker && k++ == n) {
                j.segmente.set(i, new Segment(marker, f.apply(s.nutzlast().clone()), s.daten(), false, null));
                break;
            }
        }
        return j.bytes();
    }

    private static int zaehleRst(byte[] d) {
        int n = 0;
        for (int i = 0; i + 1 < d.length; i++) {
            if ((d[i] & 0xFF) == 0xFF && (d[i + 1] & 0xFF) >= 0xD0 && (d[i + 1] & 0xFF) <= 0xD7) {
                n++;
            }
        }
        return n;
    }

    /** Nummer des ersten Neustart-Markers in der Datei, sonst -1. */
    private static int ersterRst(byte[] d) {
        for (int i = 0; i + 1 < d.length; i++) {
            if ((d[i] & 0xFF) == 0xFF && (d[i + 1] & 0xFF) >= 0xD0 && (d[i + 1] & 0xFF) <= 0xD7) {
                return (d[i + 1] & 0xFF) - 0xD0;
            }
        }
        return -1;
    }

    private static boolean enthaeltRst(byte[] d, int nr) {
        for (int i = 0; i + 1 < d.length; i++) {
            if ((d[i] & 0xFF) == 0xFF && (d[i + 1] & 0xFF) == 0xD0 + nr) {
                return true;
            }
        }
        return false;
    }

    private void dekodierer(String name, Supplier<byte[]> datei, Predicate<byte[]> nachweis) {
        liste.add(new Boese(name, "Tabellen", "jpg", "M-7", null, Stufe.DEKODIERER, 5, datei, nachweis, false));
    }

    private static Predicate<byte[]> wert(int marker, int n, int stelle, int soll) {
        return d -> {
            byte[] p = jpegNutzlast(d, marker, n);
            return p.length > stelle && (p[stelle] & 0xFF) == soll;
        };
    }

    /**
     * Kaputte Tabellen und Scan-Koepfe, die die Vorpruefung nach Plan D-20 nicht inhaltlich prueft (nur Marker,
     * Laengen, ein SOF, Genauigkeit, Komponentenzahl, Maasse, Zahl der SOS): Sie gehen an den Dekodierer des JDK, der
     * sie ablehnen oder mit einer Warnung lesen muss (Warnung wird zu M-7, D-21). Sollwert M-7, Stufe DEKODIERER.
     */
    private void tabellen() {
        dekodierer("dht-codezahl-ueber-256", () -> aendere(Jpeg.baseline(24, 24, 1), 0xC4, 1,
                p -> cat(b(p[0]), b(0, 200, 100, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), new byte[300])), d -> {
                    byte[] p = jpegNutzlast(d, 0xC4, 1);
                    int s = 0;
                    for (int i = 1; i <= 16; i++) {
                        s += p[i] & 0xFF;
                    }
                    return s == 300 && p.length == 317;
                });
        dekodierer("dht-codelaengen-ueberlauf", () -> aendere(Jpeg.baseline(24, 24, 1), 0xC4, 0,
                p -> cat(b(p[0]), b(3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), b(0, 1, 2))),
                wert(0xC4, 0, 1, 3));
        dekodierer("dqt-tabellennummer-4", () -> aendere(Jpeg.baseline(24, 24, 1), 0xDB, 0, p -> {
            p[0] = 4;
            return p;
        }), wert(0xDB, 0, 0, 4));
        dekodierer("dht-tabellenklasse-2", () -> aendere(Jpeg.baseline(24, 24, 1), 0xC4, 1, p -> {
            p[0] = 0x20;
            return p;
        }), wert(0xC4, 1, 0, 0x20));
        dekodierer("dht-tabellennummer-4", () -> aendere(Jpeg.baseline(24, 24, 1), 0xC4, 0, p -> {
            p[0] = 0x04;
            return p;
        }), wert(0xC4, 0, 0, 0x04));
        dekodierer("progressiv-verfeinerung-ah-passt-nicht", () -> {
            Jpeg j = Jpeg.progressiv(24, 24, 1);
            int i = j.segmente.size() - 1;
            Segment ac = j.segmente.get(i - 1);
            byte[] p = ac.nutzlast().clone();
            p[5] = 0x10;
            j.segmente.add(i, new Segment(0xDA, p, ac.daten(), false, null));
            return j.bytes();
        }, d -> BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xDA) == 3
                && wert(0xDA, 2, 5, 0x10).test(d) && wert(0xDA, 1, 5, 0x00).test(d));
        dekodierer("sof-abtastfaktor-0", () -> aendere(Jpeg.baseline(24, 24, 3), 0xC0, 0, p -> {
            p[7] = 0x01;
            return p;
        }), wert(0xC0, 0, 7, 0x01));
        dekodierer("sof-abtastfaktor-5", () -> aendere(Jpeg.baseline(24, 24, 3), 0xC0, 0, p -> {
            p[7] = 0x51;
            return p;
        }), wert(0xC0, 0, 7, 0x51));
        dekodierer("sof-abtastfaktor-vertikal-5", () -> aendere(Jpeg.baseline(24, 24, 3), 0xC0, 0, p -> {
            p[7] = 0x15;
            return p;
        }), wert(0xC0, 0, 7, 0x15));
        dekodierer("sof-doppelte-komponentennummern", () -> aendere(Jpeg.baseline(24, 24, 3), 0xC0, 0, p -> {
            p[9] = 1;
            return p;
        }), wert(0xC0, 0, 9, 1).and(wert(0xC0, 0, 6, 1)));
        dekodierer("sos-unbekannte-komponente", () -> aendere(Jpeg.baseline(24, 24, 1), 0xDA, 0, p -> {
            p[1] = 7;
            return p;
        }), wert(0xDA, 0, 1, 7));
        dekodierer("sos-unbekannte-tabelle", () -> aendere(Jpeg.baseline(24, 24, 1), 0xDA, 0, p -> {
            p[2] = 0x33;
            return p;
        }), wert(0xDA, 0, 2, 0x33));
        dekodierer("progressiv-ss-64", () -> aendere(Jpeg.progressiv(24, 24, 1), 0xDA, 1, p -> {
            p[3] = 64;
            return p;
        }), wert(0xDA, 1, 3, 64));
        dekodierer("progressiv-se-64", () -> aendere(Jpeg.progressiv(24, 24, 1), 0xDA, 1, p -> {
            p[4] = 64;
            return p;
        }), wert(0xDA, 1, 4, 64));
        dekodierer("progressiv-ss-groesser-se", () -> aendere(Jpeg.progressiv(24, 24, 1), 0xDA, 1, p -> {
            p[3] = 10;
            p[4] = 5;
            return p;
        }), wert(0xDA, 1, 3, 10).and(wert(0xDA, 1, 4, 5)));
        dekodierer("progressiv-al-14", () -> aendere(Jpeg.progressiv(24, 24, 1), 0xDA, 1, p -> {
            p[5] = 0x0E;
            return p;
        }), wert(0xDA, 1, 5, 0x0E));
        dekodierer("progressiv-gleichanteil-mit-se-5", () -> aendere(Jpeg.progressiv(24, 24, 1), 0xDA, 0, p -> {
            p[4] = 5;
            return p;
        }), wert(0xDA, 0, 4, 5).and(wert(0xDA, 0, 3, 0)));
        dekodierer("dri-ohne-rst-marker", () -> {
            Jpeg j = Jpeg.baseline(24, 24, 1);
            j.vorSos(Segment.von(0xDD, u16(1)));
            return j.bytes();
        }, d -> wert(0xDD, 0, 1, 1).test(d) && zaehleRst(d) == 0);
        dekodierer("dri-falsche-rst-folge", () -> Jpeg.baselineNeustart(24, 24, 1, 1, 3).bytes(),
                d -> wert(0xDD, 0, 1, 1).test(d) && ersterRst(d) == 3 && zaehleRst(d) == 8);
    }

    /** Formfehler im PNG-Kopf, die die Vorpruefung selbst entscheidet (D-20). */
    private void formfehler() {
        String g = "Formfehler";
        boese("ihdr-laenge-14", g, "png", "M-7", 5,
                () -> ersetzt(Png.grau(24, 24), "IHDR",
                        Block.von("IHDR", cat(BildBaukasten.ihdr(24, 24, 0, 8, 0, 0, 0), b(0)))),
                d -> BildRohleser.pngNutzlast(d, "IHDR").length == 14);
        // Der JDK-Leser liest eine DQT mit 16-Bit-Genauigkeit ohne Warnung (T-3 Messung): der Dekodierer kann sie
        // nie ablehnen, also entscheidet die Vorpruefung (D-20: DQT-Genauigkeit 8 Bit).
        boese("dqt-16-bit-genauigkeit", g, "jpg", "M-7", 5, () -> aendere(Jpeg.baseline(24, 24, 1), 0xDB, 0, p -> {
            byte[] q = new byte[129];
            q[0] = 0x10;
            for (int i = 0; i < 64; i++) {
                q[2 + 2 * i] = 16;
            }
            return q;
        }), d -> jpegNutzlast(d, 0xDB, 0).length == 129 && wert(0xDB, 0, 0, 0x10).test(d));
        boese("blocktyp-mit-ziffer", g, "png", "M-7", 5,
                () -> Png.grau(24, 24).zusatz(Block.von("tE1t", b(1))).bytes(),
                d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "tE1t") == 1);
        boese("trns-farbtyp-4", g, "png", "M-7", 5,
                () -> Png.neu(24, 24, 4, 8).zusatz(Block.von("tRNS", b(0, 0))).bytes(),
                d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "tRNS") == 1 && ihdrWert(9, 4).test(d));
        boese("trns-farbtyp-6", g, "png", "M-7", 5,
                () -> Png.neu(24, 24, 6, 8).zusatz(Block.von("tRNS", b(0, 0, 0, 0, 0, 0))).bytes(),
                d -> BildRohleser.anzahl(BildRohleser.pngBloecke(d), "tRNS") == 1 && ihdrWert(9, 6).test(d));
        boese("png-breite-2hoch31", g, "png", "M-23", 5,
                () -> ersetzt(Png.grau(24, 24), "IHDR", ihdrBlock(1L << 31, 24, 0, 8, 0, 0, 0)),
                pngMasse(1L << 31, 24));
        boese("png-hoehe-2hoch31", g, "png", "M-23", 5,
                () -> ersetzt(Png.grau(24, 24), "IHDR", ihdrBlock(24, 1L << 31, 0, 8, 0, 0, 0)),
                pngMasse(24, 1L << 31));
    }

    /** Gueltige Dateien an Randfaellen der Vorpruefung (D-20): Fuellbytes, APP14 anderer Laenge, Neustart-Marker. */
    private void gueltigErgaenzung() {
        String g = "Gueltig";
        gueltig("jpeg-fuellbytes-ff", g, "jpg", 5, () -> {
            Jpeg j = Jpeg.baseline(32, 24, 1);
            j.segmente.add(1, Segment.leer(0xFF));
            j.segmente.add(1, Segment.leer(0xFF));
            return j.bytes();
        }, d -> d.length > 6 && (d[2] & 0xFF) == 0xFF && (d[3] & 0xFF) == 0xFF && (d[4] & 0xFF) == 0xFF
                && jpegMasse(32, 24).test(d));
        gueltig("jpeg-app14-nutzlast-14", g, "jpg", 5, () -> {
            Jpeg j = Jpeg.baseline(32, 24, 1);
            j.nachSoi(Segment.von(0xEE, cat(l("Adobe"), b(0, 100, 0, 0, 0, 0, 0, 0, 0))), 0);
            return j.bytes();
        }, d -> jpegNutzlast(d, 0xEE, 0).length == 14);
        gueltig("jpeg-dri-rst0-bis-rst7", g, "jpg", 5, () -> Jpeg.baselineNeustart(24, 24, 1, 1, 0).bytes(), d -> {
            for (int i = 0; i < 8; i++) {
                if (!enthaeltRst(d, i)) {
                    return false;
                }
            }
            return zaehleRst(d) == 8 && wert(0xDD, 0, 1, 1).test(d);
        });
    }
}
