package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;

import de.skillshield.io.office.OoxmlBaukasten;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Die boesen und die Grenz-Pruefdateien (datei-import-pdf T-2, Plan Kap. 8.3 und Kap. 10, AK-2, AK-17 bis AK-26, AK-30
 * bis AK-36): je eine Datei mit genau einem Eingriff in eine gueltige Datei (ihren Zwilling), dazu die Dateien genau an
 * einer Grenze, die noch geladen werden muessen. Alles ohne PDFBox aus Bytes gebaut. Eine {@link Boese} nennt die
 * erwartete Ablehnung ({@code M-n}; je Datei genau ein Sollwert) und die Stufe, die ablehnen muss ({@link Stufe}),
 * die Frist, den Zwilling, einen Nachweis (die Datei traegt ihren Fehler wirklich) und, ob die Datei selbst gueltig
 * ist ({@code GELADEN}, nur fuer die Dateien genau an einer Grenze und die nie entpackten Bilder und Anhaenge). Die
 * Dateien werden erst beim Abruf gebaut ({@link Supplier}), weil einige gross sind. Ein Treffer im Pruefstand aendert
 * das Produkt, nie den Pruefstand. Die Marken der Dateien laufen ab 200 (eigener Bereich, getrennt von den
 * Leckstellen).
 *
 * <p>Sollwerte (Entscheidung der Hauptsitzung zu AK-34 und Plan Kap. 8.3): Widerspruch im Aufbau (falsche Zaehlung,
 * Selbstverweis, Kreis, kaputte Struktur) ist M-7, eine ueberschrittene Groessen-, Mengen- oder Tiefengrenze ist M-10,
 * nur die Zeit ist M-21. Dass PDFBox eine solche Datei heute laedt, ist kein Grund fuer {@code GELADEN}: die
 * Vorpruefung oder der Leser muss sie ablehnen.
 */
final class BoesePdfs {

    /** Die Stufe des Produkts, die die Datei ablehnen muss (Plan Kap. 14). */
    enum Stufe {
        /** Lesestelle und Fassade (T-5): Groesse vor dem Oeffnen, 0 Byte. */
        LESESTELLE,
        /** Vorpruefung ohne Bibliothek (T-3). */
        VORPRUEFUNG,
        /** Leser mit PDFBox (T-4): eigene Durchlaeufe, Zaehlen, Text. */
        LESER,
        /** Einordnung der Seiten (T-5): M-19, M-20, M-3. */
        EINORDNUNG,
        /** Gueltige Datei, wird geladen. */
        KEINE
    }

    /** Frist je Datei in Sekunden nach AK-34 (Abbruch in hoechstens 30 s); Bomben 10 s (AK-33), Bilder 5 s (AK-36). */
    static final int FRIST_STANDARD = 30;
    /** Hoechste Zahl Bytes im Differenzbereich zwischen einer Datei und ihrem Zwilling bei einem kleinen Eingriff. */
    static final int KLEINER_EINGRIFF = 400;

    private static final java.util.Set<String> KLEIN = java.util.Set.of("kopf-1-byte-davor", "kopf-version-3-0",
            "kopf-ohne-zeilenende", "ende-abgeschnitten", "ende-ohne-eof", "ende-daten-danach", "ende-zip-nach-eof",
            "ende-startxref-fehlt", "ende-startxref-ohne-zahl", "ende-startxref-falsch", "xref-eintrag-falsch",
            "xref-nummer-falsch", "xref-zerstoert", "zwei-fassungen-zerstoert", "xref-prev-zerstoert",
            "objekt-in-bilddaten", "laenge-falsch", "laenge-negativ", "seitenbaum-fehlt", "muell-zwischen-objekten",
            "objekt-ohne-endobj", "strom-ohne-endstream", "xref-strom-typ1-falsch", "xref-strom-typ2-index-falsch",
            "objektstrom-n-falsch", "xrefstm-zeigt-ins-leere", "flate-zlib-kopf-kaputt");

    private static final java.util.Set<String> LESER_NAMEN = java.util.Set.of("seitenbaum-fehlt", "seitenbaum-kreis",
            "seitenbaum-ring", "seitenbaum-tiefe-51", "selbstverweis", "selbstverweis-annots",
            "selbstverweis-extgstate", "selbstverweis-laenge", "formular-kreis", "formular-gegenseitig",
            "formular-tiefe-21", "schrift-muster-kreis", "tiefe-inhalt", "seitenzahl-riesig", "seite-riesig",
            "xfa-formular", "seiten-201");
    /** Name der externen Datei, auf die der Strom {@code extern-strom} zeigt (die Datei liegt nur im Test). */
    static final String EXTERN_NAME = "extern-lecktest.dat";
    /** Eine Mebibyte. */
    static final int MIB = 1 << 20;

    /**
     * Eine Pruefdatei.
     *
     * @param name Kennung der Datei
     * @param kapitel Gruppe im Plan (Kopf, Ende, Querverweis, ...)
     * @param erwartung genau ein Sollwert: {@code M-n}, oder {@code GELADEN} bei gueltigen Dateien
     * @param stufe die Stufe, die ablehnen muss ({@link Stufe#KEINE} bei gueltigen Dateien)
     * @param fristSekunden Frist, in der das Produkt entscheiden muss (AK-34, AK-33, AK-36)
     * @param zwilling die gueltige Datei, aus der durch einen Eingriff diese entstand ({@code null} bei gueltigen
     *        Grenzdateien)
     * @param datei die Datei
     * @param nachweis ob die Datei ihren Fehler (bzw. ihre Grenzeigenschaft) wirklich traegt
     * @param gueltig ob die Datei selbst gueltig ist und PDFBox sie lesen muss
     * @param ausnahme {@code null} bei einem kleinen Eingriff (Differenzbereich zum Zwilling hoechstens
     *        {@link #KLEINER_EINGRIFF} Bytes, vom Test geprueft); sonst die Begruendung, warum der Differenzbereich
     *        nicht begrenzbar ist
     */
    record Boese(String name, String kapitel, String erwartung, Stufe stufe, int fristSekunden,
            Supplier<byte[]> zwilling, Supplier<byte[]> datei, Predicate<byte[]> nachweis, boolean gueltig,
            String ausnahme) {

        /** Die Zeile fuer das Siegel: Sollwert, Stufe, Frist und Gueltigkeit gehoeren zur eingefrorenen Datei. */
        String siegelKopf() {
            return name + "|" + erwartung + "|" + stufe + "|" + fristSekunden + "s|" + (gueltig ? "gueltig" : "boese")
                    + "|" + (ausnahme == null ? "klein" : "ausnahme");
        }
    }

    private final List<Boese> liste = new ArrayList<>();
    private int markeNr = 200;

    private BoesePdfs() { }

    /** Alle Dateien, in fester Reihenfolge. */
    static List<Boese> alle() {
        BoesePdfs b = new BoesePdfs();
        b.kopf();
        b.ende();
        b.querverweis();
        b.laenge();
        b.aufbau();
        b.verschluesselung();
        b.formularUndExtern();
        b.bomben();
        b.filter();
        b.stromGrenzen();
        b.bilder();
        b.seiten();
        b.schriften();
        b.grenzen();
        b.grenzpaare();
        b.selbstverweise();
        b.vorpruefungAufbau();
        b.verschluesselungErweitert();
        b.bildCropBox();
        return b.liste;
    }

    // ------------------------------------------------------------------------------------------------ Bausteine

    private int naechste() {
        return markeNr++;
    }

    private void boese(String name, String kapitel, String erwartung, Supplier<byte[]> zwilling,
            Supplier<byte[]> datei, Predicate<byte[]> nachweis) {
        liste.add(new Boese(name, kapitel, erwartung, stufe(name, erwartung), frist(kapitel, name), zwilling, datei,
                nachweis, false, KLEIN.contains(name) ? null : grund(name)));
    }

    private void gueltig(String name, String kapitel, Supplier<byte[]> datei, Predicate<byte[]> nachweis) {
        liste.add(new Boese(name, kapitel, "GELADEN", Stufe.KEINE, frist(kapitel, name), null, datei, nachweis, true,
                null));
    }

    private static Stufe stufe(String name, String erwartung) {
        return switch (erwartung) {
            case "M-3" -> name.equals("null-byte") ? Stufe.LESESTELLE : Stufe.EINORDNUNG;
            case "M-4" -> Stufe.LESESTELLE;
            case "M-5", "M-21" -> Stufe.LESER;
            case "M-19", "M-20" -> Stufe.EINORDNUNG;
            default -> LESER_NAMEN.contains(name) ? Stufe.LESER : Stufe.VORPRUEFUNG;
        };
    }

    private static int frist(String kapitel, String name) {
        if (kapitel.equals("Bombe") || kapitel.equals("Strom") || name.startsWith("viele-stroeme")) {
            return 10;
        }
        return kapitel.equals("Bild") ? 5 : FRIST_STANDARD;
    }

    private static String grund(String name) {
        if (name.startsWith("kopf-") || name.equals("null-byte")) {
            return "ganze Datei ersetzt (anderes Format, nur Kopf oder leer)";
        }
        return "Baukasten-Aufbau: ein Objekt, Strom oder Eintrag kommt hinzu oder ein Strom wird ersetzt, Nummern "
                + "und Versaetze verschieben sich; der Zwilling ist derselbe Aufbau ohne diesen Zusatz";
    }

    /** Eine Seite mit einer Zeile und der Marke. */
    static PdfBaukasten einSeite(String marke) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Marke " + marke);
        return k;
    }

    /** Die gueltige Standarddatei mit einer Marke. */
    static byte[] gut(String marke) {
        return einSeite(marke).bytes();
    }

    static byte[] latin1(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    static String text(byte[] b) {
        return new String(b, StandardCharsets.ISO_8859_1);
    }

    /** Ersetzt das erste Vorkommen (gleiche Laenge nicht noetig); fehlt die Stelle, ist der Pruefstand kaputt. */
    static byte[] ersetzeErste(byte[] b, String alt, String neu) {
        String s = text(b);
        int i = s.indexOf(alt);
        if (i < 0) {
            throw new IllegalStateException("Eingriffsstelle fehlt");
        }
        return latin1(s.substring(0, i) + neu + s.substring(i + alt.length()));
    }

    static byte[] ersetzeLetzte(byte[] b, String alt, String neu) {
        String s = text(b);
        int i = s.lastIndexOf(alt);
        if (i < 0) {
            throw new IllegalStateException("Eingriffsstelle fehlt");
        }
        return latin1(s.substring(0, i) + neu + s.substring(i + alt.length()));
    }

    static byte[] kuerze(byte[] b, int n) {
        return java.util.Arrays.copyOf(b, b.length - n);
    }

    static byte[] hinten(byte[] b, String t) {
        byte[] z = latin1(t);
        byte[] r = java.util.Arrays.copyOf(b, b.length + z.length);
        System.arraycopy(z, 0, r, b.length, z.length);
        return r;
    }

    static byte[] anhaengen(byte[] b, byte[] z) {
        byte[] r = java.util.Arrays.copyOf(b, b.length + z.length);
        System.arraycopy(z, 0, r, b.length, z.length);
        return r;
    }

    static byte[] voran(byte[] b, int... vor) {
        byte[] r = new byte[b.length + vor.length];
        for (int i = 0; i < vor.length; i++) {
            r[i] = (byte) vor[i];
        }
        System.arraycopy(b, 0, r, vor.length, b.length);
        return r;
    }

    /** Anfang der Zeile {@code xref} der letzten Tabelle. */
    private static int xrefStart(byte[] b) {
        return text(b).lastIndexOf("\nxref\n") + 1;
    }

    private static int eintragsPosition(byte[] b, int nr) {
        String s = text(b);
        int p = xrefStart(b);
        int e = s.indexOf('\n', s.indexOf('\n', p) + 1) + 1;
        return e + nr * 20;
    }

    /** Der Versatz, den die Tabelle fuer das Objekt {@code nr} nennt. */
    static long offsetVon(byte[] b, int nr) {
        int p = eintragsPosition(b, nr);
        return Long.parseLong(text(b).substring(p, p + 10));
    }

    /** Setzt den Versatz des Objekts {@code nr} in der (einzigen) Tabelle; die Laenge der Datei bleibt gleich. */
    static byte[] offsetSetzen(byte[] b, int nr, long neu) {
        int p = eintragsPosition(b, nr);
        byte[] r = b.clone();
        byte[] z = latin1(String.format("%010d", neu));
        System.arraycopy(z, 0, r, p, 10);
        return r;
    }

    static int objektAnfang(byte[] b, int nr) {
        return text(b).indexOf("\n" + nr + " 0 obj\n") + 1;
    }

    private static byte[] startxrefZahlKaputt(byte[] b) {
        String s = text(b);
        int p = s.lastIndexOf("startxref\n") + 10;
        int e = s.indexOf('\n', p);
        return latin1(s.substring(0, p) + "x".repeat(e - p) + s.substring(e));
    }

    /** Zip mit einer Datei (feste Zeit, damit die Bytes gleich bleiben). */
    static byte[] zip(String name, byte[] inhalt) {
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(aus)) {
            ZipEntry e = new ZipEntry(name);
            e.setTimeLocal(LocalDateTime.of(2026, 12, 13, 0, 0));
            z.putNextEntry(e);
            z.write(inhalt);
            z.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return aus.toByteArray();
    }

    /** ASCII-85-Kodierung mit Endemarke. */
    static byte[] ascii85(byte[] d) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < d.length; i += 4) {
            int n = Math.min(4, d.length - i);
            long v = 0;
            for (int j = 0; j < 4; j++) {
                v = (v << 8) | (j < n ? d[i + j] & 0xFF : 0);
            }
            if (n == 4 && v == 0) {
                s.append('z');
                continue;
            }
            char[] c = new char[5];
            for (int j = 4; j >= 0; j--) {
                c[j] = (char) (v % 85 + 33);
                v /= 85;
            }
            s.append(c, 0, n + 1);
        }
        return s.append("~>").toString().getBytes(StandardCharsets.US_ASCII);
    }

    /** Lauflaengen-Kodierung nur mit Literalbloecken. */
    static byte[] runLength(byte[] d) {
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        for (int i = 0; i < d.length; i += 128) {
            int n = Math.min(128, d.length - i);
            a.write(n - 1);
            a.write(d, i, n);
        }
        a.write(128);
        return a.toByteArray();
    }

    private static byte[] inhalt(String marke) {
        return latin1(PdfBaukasten.bt("F1", 12, 50, 700, PdfBaukasten.lit("Marke " + marke)) + "\n");
    }

    private static byte[] mitPolster(byte[] inhalt, int polster) {
        byte[] r = java.util.Arrays.copyOf(inhalt, inhalt.length + polster);
        java.util.Arrays.fill(r, inhalt.length, r.length, (byte) ' ');
        return r;
    }

    /** Eine Datei mit eigenem Inhaltsstrom (Woerterbuch mit {@code /Length} als Text, Daten wie sie stehen). */
    private static byte[] mitInhaltsstrom(String marke, String filterWoerterbuch, byte[] daten) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().inhaltRoh("\0<< " + filterWoerterbuch + " /Length " + daten.length + " >>", daten);
        return k.bytes();
    }

    // ------------------------------------------------------------------------------------------------ Kopf

    private void kopf() {
        int m1 = naechste();
        boese("kopf-text", "Kopf", "M-7", () -> gut(marke(m1)),
                () -> latin1("Dies ist keine PDF-Datei. " + marke(m1) + "\n"), b -> !text(b).startsWith("%PDF-"));
        int m2 = naechste();
        boese("kopf-docx", "Kopf", "M-7", () -> gut(marke(m2)),
                () -> {
                    OoxmlBaukasten.Docx d = new OoxmlBaukasten.Docx();
                    d.absatz("Marke " + marke(m2));
                    return d.bytes();
                }, b -> b[0] == 'P' && b[1] == 'K');
        int m3 = naechste();
        boese("kopf-xlsx", "Kopf", "M-7", () -> gut(marke(m3)),
                () -> {
                    OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx();
                    x.blatt("Tabelle1").zelleText("A1", x.gemeinsam("Marke " + marke(m3)));
                    x.zaehleVerweis();
                    return x.bytes();
                }, b -> b[0] == 'P' && b[1] == 'K');
        int m4 = naechste();
        boese("kopf-zip", "Kopf", "M-7", () -> gut(marke(m4)),
                () -> zip("a.txt", latin1("Marke " + marke(m4))), b -> b[0] == 'P' && b[1] == 'K');
        int m5 = naechste();
        boese("kopf-1-byte-davor", "Kopf", "M-7", () -> gut(marke(m5)), () -> voran(gut(marke(m5)), '\n'),
                b -> b[0] == '\n' && text(b).startsWith("\n%PDF-1.7"));
        int m6 = naechste();
        boese("kopf-version-3-0", "Kopf", "M-7", () -> gut(marke(m6)),
                () -> ersetzeErste(gut(marke(m6)), "%PDF-1.7", "%PDF-3.0"), b -> text(b).startsWith("%PDF-3.0"));
        boese("kopf-nur", "Kopf", "M-7", () -> gut(marke(m6)), () -> latin1("%PDF-1.7\n"),
                b -> text(b).equals("%PDF-1.7\n"));
        boese("kopf-ohne-zeilenende", "Kopf", "M-7", () -> gut(marke(m6)),
                () -> ersetzeErste(gut(marke(m6)), "%PDF-1.7\n", "%PDF-1.7X"), b -> text(b).startsWith("%PDF-1.7X"));
        boese("null-byte", "Kopf", "M-3", () -> gut(marke(m6)), () -> new byte[0], b -> b.length == 0);
    }

    // ------------------------------------------------------------------------------------------------ Ende

    private void ende() {
        int m = naechste();
        boese("ende-abgeschnitten", "Ende", "M-7", () -> gut(marke(m)), () -> kuerze(gut(marke(m)), 120),
                b -> !text(b).contains("%%EOF"));
        boese("ende-ohne-eof", "Ende", "M-7", () -> gut(marke(m)),
                () -> ersetzeLetzte(gut(marke(m)), "%%EOF\n", ""), b -> !text(b).contains("%%EOF"));
        boese("ende-daten-danach", "Ende", "M-7", () -> gut(marke(m)),
                () -> hinten(gut(marke(m)), "Anhang " + marke(m) + "\n"),
                b -> text(b).contains("%%EOF\nAnhang "));
        boese("ende-zip-nach-eof", "Ende", "M-7", () -> gut(marke(m)),
                () -> anhaengen(gut(marke(m)), zip("a.txt", latin1("Marke " + marke(m)))),
                b -> text(b).contains("%%EOF\nPK"));
        boese("ende-startxref-fehlt", "Ende", "M-7", () -> gut(marke(m)),
                () -> ersetzeLetzte(gut(marke(m)), "startxref", "startxreg"), b -> !text(b).contains("startxref"));
        boese("ende-startxref-ohne-zahl", "Ende", "M-7", () -> gut(marke(m)),
                () -> startxrefZahlKaputt(gut(marke(m))), b -> text(b).contains("startxref\nxx"));
        boese("ende-startxref-falsch", "Ende", "M-7", () -> gut(marke(m)),
                () -> {
                    byte[] g = gut(marke(m));
                    String s = text(g);
                    int p = s.lastIndexOf("startxref\n") + 10;
                    int e = s.indexOf('\n', p);
                    String alt = s.substring(p, e);
                    String neu = String.format("%0" + alt.length() + "d", Integer.parseInt(alt) - 3);
                    return latin1(s.substring(0, p) + neu + s.substring(e));
                }, b -> {
                    String s = text(b);
                    int p = s.lastIndexOf("startxref\n") + 10;
                    return Integer.parseInt(s.substring(p, s.indexOf('\n', p))) != xrefStart(b);
                });
    }

    // ------------------------------------------------------------------------------------------------ Querverweis

    private void querverweis() {
        int m = naechste();
        boese("xref-eintrag-falsch", "Querverweis", "M-7", () -> gut(marke(m)),
                () -> {
                    byte[] g = gut(marke(m));
                    return offsetSetzen(g, 3, offsetVon(g, 3) + 1);
                }, b -> objektAnfang(b, 3) != offsetVon(b, 3));
        boese("xref-nummer-falsch", "Querverweis", "M-7", () -> gut(marke(m)),
                () -> {
                    byte[] g = gut(marke(m));
                    return offsetSetzen(g, 4, offsetVon(g, 3));
                }, b -> offsetVon(b, 4) == offsetVon(b, 3));
        boese("xref-zerstoert", "Querverweis", "M-7", () -> gut(marke(m)),
                () -> ersetzeLetzte(gut(marke(m)), "\nxref\n", "\nxxxx\n"), b -> !text(b).contains("\nxref\n"));
        int m2 = naechste();
        gueltig("zwei-fassungen", "Querverweis", () -> zweiFassungen(marke(m2), marke(m2 + 1000)),
                b -> PdfPruefLese.rohEnthaelt(b, marke(m2)) && PdfPruefLese.rohEnthaelt(b, marke(m2 + 1000))
                        && text(b).split("%%EOF", -1).length == 3);
        boese("zwei-fassungen-zerstoert", "Querverweis", "M-7", () -> zweiFassungen(marke(m2), marke(m2 + 1000)),
                () -> startxrefZahlKaputt(zweiFassungen(marke(m2), marke(m2 + 1000))),
                b -> text(b).contains("startxref\nxx"));
        boese("xref-prev-zerstoert", "Querverweis", "M-7", () -> zweiFassungen(marke(m2), marke(m2 + 1000)),
                () -> {
                    byte[] z = zweiFassungen(marke(m2), marke(m2 + 1000));
                    String s = text(z);
                    int p = s.lastIndexOf("/Prev ") + 6;
                    int e = s.indexOf(' ', p);
                    return latin1(s.substring(0, p) + "9".repeat(e - p) + s.substring(e));
                }, b -> text(b).contains("/Prev 9"));
        int m3 = naechste();
        boese("objekt-in-bilddaten", "Querverweis", "M-7", () -> versteckt(marke(m3), false),
                () -> versteckt(marke(m3), true), b -> {
                    String s = text(b);
                    int treffer = s.indexOf(" 0 obj\n<< /Length ");
                    PdfBaukasten p = bauVersteckt(marke(m3), 0);
                    p.bytes();
                    return treffer > 0 && offsetVon(b, p.inhaltsobjekt(1)) == s.lastIndexOf('\n', treffer) + 1;
                });
    }

    /** Zwei Fassungen: Marke A in der ersten, Marke B ersetzt sie in der inkrementellen Aenderung. */
    static byte[] zweiFassungen(String markeA, String markeB) {
        PdfBaukasten k = einSeite(markeA);
        byte[] basis = k.bytes();
        int nr = k.inhaltsobjekt(1);
        byte[] neu = PdfBaukasten.stromObjekt("", latin1(PdfBaukasten.bt("F1", 12, 50, 700,
                PdfBaukasten.lit("Marke " + markeB)) + "\n"));
        return PdfBaukasten.aendern(basis, nr, neu);
    }

    /**
     * Ein verstecktes Objekt in den Rohdaten eines Bildes; mit {@code zeigen} verweist die Tabelle fuer den
     * Inhaltsstrom mitten in die Bilddaten (Parser-Differenz), ohne {@code zeigen} ist die Datei der Zwilling.
     */
    private static byte[] versteckt(String marke, boolean zeigen) {
        PdfBaukasten probe = bauVersteckt(marke, 0);
        probe.bytes();
        int inhaltNr = probe.inhaltsobjekt(1);
        PdfBaukasten k = bauVersteckt(marke, inhaltNr);
        byte[] datei = k.bytes();
        if (!zeigen) {
            return datei;
        }
        int ziel = text(datei).indexOf(" 0 obj\n<< /Length ");
        return offsetSetzen(datei, inhaltNr, text(datei).lastIndexOf('\n', ziel) + 1);
    }

    /** Eine Seite mit Bild; die Rohdaten des Bildes enthalten ein vollstaendiges Objekt mit der Nummer des Inhalts. */
    private static PdfBaukasten bauVersteckt(String marke, int inhaltNr) {
        String objekt = "\n" + inhaltNr + " 0 obj\n<< /Length " + inhalt(marke).length + " >>\nstream\n"
                + text(inhalt(marke)) + "endstream\nendobj\n";
        PdfBaukasten k = einSeite("Bild");
        int bild = k.bild(16, 16, latin1("0123456789ABCDEF" + objekt + "0123456789ABCDEF"), false, "");
        k.seite(1).xobjekt("Im1", bild).zeichne("Im1", 20, 20, 50, 600);
        return k;
    }

    // ------------------------------------------------------------------------------------------------ Laenge

    /** Ob die Laengenangabe des letzten Stroms mit der Zahl der Bytes bis {@code endstream} uebereinstimmt. */
    static boolean laengeStimmt(byte[] b) {
        String s = text(b);
        int p = s.lastIndexOf("/Length ") + 8;
        int e = s.indexOf(' ', p);
        int n = Integer.parseInt(s.substring(p, e));
        int von = s.indexOf("stream\n", e) + 7;
        return s.indexOf("\nendstream", von) - von == n;
    }

    private void laenge() {
        int m = naechste();
        boese("laenge-falsch", "Laenge", "M-7", () -> gut(marke(m)),
                () -> {
                    byte[] g = gut(marke(m));
                    String s = text(g);
                    int p = s.lastIndexOf("/Length ") + 8;
                    int e = s.indexOf(' ', p);
                    return latin1(s.substring(0, p) + "5".repeat(e - p) + s.substring(e));
                }, b -> !laengeStimmt(b));
        boese("laenge-negativ", "Laenge", "M-7", () -> gut(marke(m)),
                () -> {
                    byte[] g = gut(marke(m));
                    String s = text(g);
                    int p = s.lastIndexOf("/Length ") + 8;
                    int e = s.indexOf(' ', p);
                    String alt = s.substring(p, e);
                    return latin1(s.substring(0, p) + "-" + "7".repeat(alt.length() - 1) + s.substring(e));
                }, b -> text(b).contains("/Length -7"));
        boese("laenge-verweis-falsch", "Laenge", "M-7", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    byte[] inh = inhalt(marke(m));
                    int len = k.objekt(String.valueOf(inh.length + 9));
                    k.seite().inhaltRoh("\0<< /Length " + len + " 0 R >>", inh);
                    return k.bytes();
                }, b -> text(b).contains(" 0 R >>\nstream\nBT"));
    }

    // ------------------------------------------------------------------------------------------------ Aufbau

    private void aufbau() {
        int m = naechste();
        boese("seitenbaum-fehlt", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> ersetzeErste(gut(marke(m)), "/Pages 2 0 R", "/Pagez 2 0 R"), b -> !text(b).contains("/Pages 2"));
        boese("seitenbaum-kreis", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    return k.kinderZusatz("2 0 R").bytes();
                }, b -> text(b).contains("/Kids [2 0 R "));
        boese("selbstverweis", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    int nr = k.naechsteNr();
                    k.objekt("<< /Selbst " + nr + " 0 R >>");
                    k.seite(1).seitenZusatz("/Foo " + nr + " 0 R");
                    return k.bytes();
                }, b -> text(b).contains("/Selbst "));
        boese("formular-kreis", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    int nr = k.naechsteNr();
                    k.formular("/XObject << /Fm1 " + nr + " 0 R >>", "/Fm1 Do");
                    k.seite(1).xobjekt("Fm1", nr).roh("/Fm1 Do");
                    return k.bytes();
                }, b -> text(b).contains("/XObject << /Fm1 "));
        boese("formular-gegenseitig", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    int a = k.naechsteNr();
                    int bb = a + 1;
                    k.formular("/XObject << /Fm2 " + bb + " 0 R >>", "/Fm2 Do /Fm2 Do /Fm2 Do");
                    k.formular("/XObject << /Fm1 " + a + " 0 R >>", "/Fm1 Do /Fm1 Do /Fm1 Do");
                    k.seite(1).xobjekt("Fm1", a).roh("/Fm1 Do");
                    return k.bytes();
                }, b -> text(b).contains("/Fm2 Do /Fm2 Do"));
        boese("schrift-muster-kreis", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    int schrift = k.naechsteNr();
                    int muster = schrift + 1;
                    k.objekt("<< /Type /Font /Subtype /Type3 /FontBBox [0 0 10 10] /FontMatrix [0.1 0 0 0.1 0 0] "
                            + "/CharProcs << >> /Encoding << /Type /Encoding /Differences [] >> /FirstChar 0 "
                            + "/LastChar 0 /Widths [0] /Resources << /Pattern << /P1 " + muster + " 0 R >> >> >>");
                    k.strom("/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 10 10] /XStep 10 "
                            + "/YStep 10 /Resources << /Font << /F3 " + schrift + " 0 R >> >>",
                            latin1("BT /F3 1 Tf ET"), false);
                    k.schriftZusatz("/F3 " + schrift + " 0 R");
                    k.seite(1).ressourcen("/Pattern << /P1 " + muster + " 0 R >>");
                    return k.bytes();
                }, b -> text(b).contains("/Pattern << /P1 "));
        boese("tiefe-objekt", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    k.objekt("[".repeat(10_000) + "]".repeat(10_000));
                    return k.bytes();
                }, b -> text(b).contains("[".repeat(10_000)));
        boese("tiefe-objektstrom", "Seitenbaum", "M-7", () -> einSeite(marke(m)).xrefStrom(true).bytes(),
                () -> {
                    PdfBaukasten k = einSeite(marke(m)).xrefStrom(true);
                    k.objekt("[".repeat(10_000) + "]".repeat(10_000));
                    return k.bytes();
                }, b -> text(b).contains("[".repeat(10_000)));
        boese("tiefe-inhalt", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    k.seite(1).roh("[".repeat(10_000) + "]".repeat(10_000) + " TJ");
                    return k.bytes();
                }, b -> text(b).contains("[".repeat(10_000)));
        boese("seitenzahl-riesig", "Seitenbaum", "M-7", () -> gut(marke(m)),
                () -> einSeite(marke(m)).seitenCount("2147483647").bytes(),
                b -> text(b).contains("/Count 2147483647"));
        boese("seite-riesig", "Seitenbaum", "M-10", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    k.seite().groesse(1e15, 1e15).zeile(50, 700, 12, "Marke " + marke(m));
                    return k.bytes();
                }, b -> text(b).contains("/MediaBox [0 0 1" + "0".repeat(15) + " "));
        boese("xref-eine-million", "Seitenbaum", "M-10", () -> einSeite(marke(m)).xrefStrom(true).flate(true).bytes(),
                () -> einSeite(marke(m)).xrefStrom(true).flate(true).xrefEintraege(1_000_000).bytes(),
                b -> text(b).contains("/Size 1000000 "));
        boese("muell-zwischen-objekten", "Aufbau", "M-7", () -> gut(marke(m)),
                () -> ersetzeErste(gut(marke(m)), "%âãÏÓ", "GARBA"),
                b -> text(b).contains("\nGARBA\n"));
        boese("objekt-ohne-endobj", "Aufbau", "M-7", () -> gut(marke(m)),
                () -> ersetzeErste(gut(marke(m)), "endobj", "endobx"), b -> text(b).contains("endobx"));
        boese("strom-ohne-endstream", "Aufbau", "M-7", () -> gut(marke(m)),
                () -> ersetzeLetzte(gut(marke(m)), "endstream", "endstreax"), b -> text(b).contains("endstreax"));
    }

    // ------------------------------------------------------------------------------------------------ Verschluesselung

    /** Eine verschluesselte Datei (Marke im Seitentext), Zwilling ist {@link #unverschluesselt}. */
    static byte[] verschluesselt(PdfVerschluesselung.Art art, boolean nameMitHex, String marke) {
        return PdfVerschluesselung.anwenden(einSeite(marke), art, nameMitHex).bytes();
    }

    /** Dieselbe Datei ohne Verschluesselung (mit derselben Info). */
    static byte[] unverschluesselt(String marke) {
        return einSeite(marke).info("/Trapped /False").bytes();
    }

    private void verschluesselung() {
        for (PdfVerschluesselung.Art art : PdfVerschluesselung.Art.values()) {
            int m = naechste();
            boese("verschluesselt-" + art.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'),
                    "Verschluesselung", "M-8", () -> unverschluesselt(marke(m)),
                    () -> verschluesselt(art, false, marke(m)),
                    b -> text(b).contains("/Encrypt <<") && !PdfPruefLese.enthaelt(b, marke(m)));
        }
        int m = naechste();
        boese("verschluesselt-name-mit-hex", "Verschluesselung", "M-8", () -> unverschluesselt(marke(m)),
                () -> verschluesselt(PdfVerschluesselung.Art.AES_128, true, marke(m)),
                b -> text(b).contains("/Encr#79pt <<") && !text(b).contains("/Encrypt")
                        && !PdfPruefLese.enthaelt(b, marke(m)));
    }

    // ------------------------------------------------------------------------------------------------ Formular, extern

    private void formularUndExtern() {
        int m = naechste();
        boese("xfa-formular", "Formular", "M-13", () -> gut(marke(m)),
                () -> einSeite(marke(m)).xfa("<xdp:xdp xmlns:xdp=\"http://ns.example.invalid/xdp\"><data>"
                        + marke(m) + "</data></xdp:xdp>").bytes(), b -> text(b).contains("/XFA "));
        boese("extern-strom", "Formular", "M-13", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    k.stromRoh("<< /F << /Type /Filespec /F (" + EXTERN_NAME + ") >> /Length 0 >>", new byte[0]);
                    return k.bytes();
                }, b -> text(b).contains("/F (" + EXTERN_NAME + ")"));
        boese("crypt-filter", "Formular", "M-8", () -> gut(marke(m)),
                () -> {
                    byte[] inh = inhalt(marke(m));
                    return mitInhaltsstrom(marke(m), "/Filter /Crypt /DecodeParms << /Name /Identity >>", inh);
                }, b -> text(b).contains("/Filter /Crypt"));
        boese("externer-filter", "Formular", "M-13", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = einSeite(marke(m));
                    k.stromRoh("<< /FFilter /FlateDecode /F (" + EXTERN_NAME + ") /Length 0 >>", new byte[0]);
                    return k.bytes();
                }, b -> text(b).contains("/FFilter"));
        gueltig("aktionen-nie-ausfuehren", "Aktion", () -> aktionen(marke(m)), b -> text(b).contains("/S /Launch"));
        gueltig("farbprofil-kaputt", "Aktion", () -> farbprofil(marke(m)), b -> text(b).contains("/ICCBased"));
    }

    /** AK-30: Aktionen beim Oeffnen, JavaScript, Starten, Absenden, anderes Ziel, Webadresse; Text bleibt normal. */
    static byte[] aktionen(String marke) {
        PdfBaukasten k = einSeite(marke);
        k.beimOeffnen("<< /S /JavaScript /JS (app.alert\\(1\\);) >>");
        k.javascript("this.print\\(\\);");
        PdfBaukasten.Seite s = k.seite(1);
        k.anmerkung(s, "Link", "/A << /S /Launch /F (programm.exe) >>");
        k.anmerkung(s, "Link", "/A << /S /SubmitForm /F (https://beispiel.example.invalid/absenden) >>");
        k.anmerkung(s, "Link", "/A << /S /GoToR /F (andere-datei.pdf) /D [0 /Fit] >>");
        k.link(s, "https://beispiel.example.invalid/");
        return k.bytes();
    }

    /** Ein ICC-Farbraum mit zerstoertem Profil (Farboperatoren werden uebersprungen). */
    static byte[] farbprofil(String marke) {
        PdfBaukasten k = PdfBaukasten.neu();
        int icc = k.strom("/N 3", latin1("kein gueltiges Farbprofil, nur Text"), false);
        int cs = k.objekt("[/ICCBased " + icc + " 0 R]");
        PdfBaukasten.Seite s = k.seite().ressourcen("/ColorSpace << /CS1 " + cs + " 0 R >>");
        s.roh("/CS1 cs 0.5 0.5 0.5 sc");
        s.zeile(50, 700, 12, "Marke " + marke);
        return k.bytes();
    }

    // ------------------------------------------------------------------------------------------------ Bomben

    private static PdfBaukasten flateSeite(String marke) {
        return einSeite(marke).flate(true);
    }

    private void bomben() {
        int m = naechste();
        boese("bombe-inhalt-17mib", "Bombe", "M-10", () -> flateSeite(marke(m)).bytes(),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu().flate(true);
                    k.seite().zeile(50, 700, 12, "Marke " + marke(m)).polster(17 * MIB);
                    return k.bytes();
                }, b -> PdfPruefLese.groessterStrom(b, 20L * MIB) > 16L * MIB);
        boese("bombe-kleine-laenge", "Bombe", "M-10", () -> flateSeite(marke(m)).bytes(),
                () -> {
                    byte[] gepackt = PdfBaukasten.flate(mitPolster(inhalt(marke(m)), 17 * MIB));
                    return mitInhaltsstrom(marke(m), "/Filter /FlateDecode /DL 100", gepackt);
                }, b -> PdfPruefLese.groessterStrom(b, 20L * MIB) > 16L * MIB && text(b).contains("/DL 100"));
        boese("bombe-objektstrom", "Bombe", "M-10", () -> flateSeite(marke(m)).xrefStrom(true).bytes(),
                () -> flateSeite(marke(m)).xrefStrom(true).objstmPolster(17 * MIB).bytes(),
                b -> PdfPruefLese.groessterStrom(b, 20L * MIB) > 16L * MIB);
        boese("bombe-querverweisstrom", "Bombe", "M-10", () -> flateSeite(marke(m)).xrefStrom(true).bytes(),
                () -> flateSeite(marke(m)).xrefStrom(true).xrefPolster(17 * MIB).bytes(),
                b -> PdfPruefLese.groessterStrom(b, 20L * MIB) > 16L * MIB);
        boese("bombe-schrift", "Bombe", "M-10", () -> flateSeite(marke(m)).bytes(),
                () -> flateSeite(marke(m)).toUnicodePolster(17 * MIB).bytes(),
                b -> PdfPruefLese.groessterStrom(b, 20L * MIB) > 16L * MIB);
    }

    // ------------------------------------------------------------------------------------------------ Filter

    private void filter() {
        int m = naechste();
        boese("kette-a85-flate", "Filter", "M-7", () -> gut(marke(m)),
                () -> {
                    byte[] a85 = ascii85(PdfBaukasten.flate(inhalt(marke(m))));
                    return mitInhaltsstrom(marke(m), "/Filter [/ASCII85Decode /FlateDecode]", a85);
                }, b -> text(b).contains("/Filter [/ASCII85Decode /FlateDecode]"));
        boese("flate-flate", "Filter", "M-7", () -> gut(marke(m)),
                () -> mitInhaltsstrom(marke(m), "/Filter [/FlateDecode /FlateDecode]",
                        PdfBaukasten.flate(PdfBaukasten.flate(inhalt(marke(m))))),
                b -> text(b).contains("/Filter [/FlateDecode /FlateDecode]"));
        boese("lzw-inhalt", "Filter", "M-7", () -> gut(marke(m)),
                () -> mitInhaltsstrom(marke(m), "/Filter /LZWDecode", lzw(inhalt(marke(m)))),
                b -> text(b).contains("/Filter /LZWDecode"));
        boese("runlength-inhalt", "Filter", "M-7", () -> gut(marke(m)),
                () -> mitInhaltsstrom(marke(m), "/Filter /RunLengthDecode", runLength(inhalt(marke(m)))),
                b -> text(b).contains("/Filter /RunLengthDecode"));
    }

    // ------------------------------------------------------------------------------------------------ Strom-Grenzen

    /** Eine Datei mit zusaetzlichen Flate-Stroemen (je {@code groessen[i]} Byte entpackt), sonst ohne Flate. */
    private static byte[] mitStroemen(String marke, long... groessen) {
        PdfBaukasten k = einSeite(marke);
        for (long g : groessen) {
            k.strom("/Type /PruefStrom", new byte[(int) g], true);
        }
        return k.bytes();
    }

    private void stromGrenzen() {
        int m = naechste();
        long achtMib = 8L * MIB;
        gueltig("viele-stroeme-32mib-genau", "Strom", () -> mitStroemen(marke(m), achtMib, achtMib, achtMib, achtMib),
                b -> PdfPruefLese.entpacktGesamt(b, 40L * MIB) == 32L * MIB);
        boese("viele-stroeme-32mib-plus1", "Strom", "M-10", () -> gut(marke(m)),
                () -> mitStroemen(marke(m), achtMib, achtMib, achtMib, achtMib + 1),
                b -> PdfPruefLese.entpacktGesamt(b, 40L * MIB) == 32L * MIB + 1);
        gueltig("strom-16mib-genau", "Strom", () -> mitStroemen(marke(m), 16L * MIB),
                b -> PdfPruefLese.groessterStrom(b, 20L * MIB) == 16L * MIB);
        boese("strom-16mib-plus1", "Strom", "M-10", () -> gut(marke(m)),
                () -> mitStroemen(marke(m), 16L * MIB + 1),
                b -> PdfPruefLese.groessterStrom(b, 20L * MIB) == 16L * MIB + 1);
    }

    // ------------------------------------------------------------------------------------------------ Bilder

    /** Eine Seite mit Text und einem Bild der Groesse {@code b} mal {@code h} Punkt (Bilddaten klein). */
    static byte[] mitBild(String marke, int b, int h, int pixelBreite, int pixelHoehe, byte[] daten,
            boolean flate, String zusatz) {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(pixelBreite, pixelHoehe, daten, false, zusatz);
        PdfBaukasten.Seite s = k.seite().xobjekt("Im1", bild);
        s.zeile(50, 780, 12, "Marke " + marke);
        s.zeichne("Im1", b, h, 0, 0);
        return k.bytes();
    }

    private void bilder() {
        int m = naechste();
        gueltig("bild-100000", "Bild", () -> mitBild(marke(m), 50, 50, 100_000, 100_000, new byte[64], false, ""),
                b -> text(b).contains("/Width 100000 /Height 100000"));
        gueltig("bild-bombe", "Bild",
                () -> mitBild(marke(m), 50, 50, 8192, 8192, PdfBaukasten.flate(new byte[64 * MIB]), true,
                        "/Filter /FlateDecode"),
                b -> {
                    for (PdfPruefLese.Strom s : PdfPruefLese.stroeme(b)) {
                        if (s.bild() && s.flate()) {
                            return PdfPruefLese.entpackteGroesse(s.daten(), 70L * MIB) == 64L * MIB
                                    && PdfPruefLese.entpacktGesamt(b, 40L * MIB) < MIB;
                        }
                    }
                    return false;
                });
        gueltig("bild-halb", "Bild", () -> mitBild(marke(m), 595, 421, 8, 8, new byte[64], false, ""),
                b -> text(b).contains(" 0 0 421 "));
        gueltig("bild-knapp-darunter", "Bild", () -> mitBild(marke(m), 595, 420, 8, 8, new byte[64], false, ""),
                b -> text(b).contains(" 0 0 420 "));
        gueltig("bild-logo-klein", "Bild", () -> mitBild(marke(m), 100, 50, 8, 8, new byte[64], false, ""),
                b -> text(b).contains(" 0 0 50 "));
    }

    // ------------------------------------------------------------------------------------------------ Seiten

    /** Eine Datei mit {@code n} Seiten zu je einer Zeile. */
    static byte[] seiten(int n, String marke) {
        PdfBaukasten k = PdfBaukasten.neu();
        for (int i = 1; i <= n; i++) {
            k.seite().zeile(50, 700, 12, "Seite " + i + (i == 1 ? " Marke " + marke : ""));
        }
        return k.bytes();
    }

    /** Zehn Seiten, davon Seite {@code bildSeite} nur mit einem Bild, die anderen mit Text. */
    static byte[] mitBildSeite(int bildSeite, String marke) {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        for (int i = 1; i <= 10; i++) {
            PdfBaukasten.Seite s = k.seite();
            if (i == bildSeite) {
                s.xobjekt("Im1", bild).zeichne("Im1", 400, 300, 50, 400);
            } else {
                s.zeile(50, 700, 12, "Seite " + i + (i == 1 ? " Marke " + marke : ""));
            }
        }
        return k.bytes();
    }

    private void seiten() {
        int m = naechste();
        boese("scan-alle-seiten", "Seite", "M-19", () -> seiten(3, marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    int bild = k.bild(8, 8, new byte[64], false, "");
                    for (int i = 0; i < 3; i++) {
                        k.seite().xobjekt("Im1", bild).zeichne("Im1", 595, 842, 0, 0);
                    }
                    return k.bytes();
                }, b -> !PdfPruefLese.rohEnthaelt(b, " Tj"));
        boese("bild-seite-erste", "Seite", "M-19", () -> mitBildSeite(0, marke(m)), () -> mitBildSeite(1, marke(m)),
                b -> text(b).contains(" Do Q"));
        boese("bild-seite-mittlere", "Seite", "M-19", () -> mitBildSeite(0, marke(m)),
                () -> mitBildSeite(5, marke(m)), b -> text(b).contains(" Do Q"));
        boese("bild-seite-letzte", "Seite", "M-19", () -> mitBildSeite(0, marke(m)),
                () -> mitBildSeite(10, marke(m)), b -> text(b).contains(" Do Q"));
        boese("seite-nur-rahmen", "Seite", "M-19", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    k.seite().roh(String.format("%d %d %d %d re S", 50, 50, 200, 100));
                    return k.bytes();
                }, b -> text(b).contains(" re S"));
        boese("seite-nur-unsichtbare-linie", "Seite", "M-19", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    k.seite().roh(String.format("1 G %d %d m %d %d l S", 0, 0, 100, 100));
                    return k.bytes();
                }, b -> text(b).contains("1 G "));
        boese("seite-nur-anmerkung", "Seite", "M-19", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    k.link(k.seite(), "https://beispiel.example.invalid/");
                    return k.bytes();
                }, b -> text(b).contains("/Subtype /Link"));
        boese("seite-nur-leerzeichen", "Seite", "M-19", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    k.seite().roh(PdfBaukasten.bt("F1", 12, 50, 700, "(     )"));
                    return k.bytes();
                }, b -> text(b).contains("(     ) Tj"));
        boese("alle-seiten-leer", "Seite", "M-3", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    k.seite();
                    k.seite();
                    k.seite();
                    return k.bytes();
                }, b -> !PdfPruefLese.rohEnthaelt(b, " Tj"));
        boese("keine-seite", "Seite", "M-3", () -> gut(marke(m)), () -> PdfBaukasten.neu().bytes(),
                b -> text(b).contains("/Kids [] /Count 0"));
    }

    // ------------------------------------------------------------------------------------------------ Schriften

    /** Eine Seite mit {@code lesbar} lesbaren und {@code unlesbar} nicht zuordenbaren Zeichen (ohne ToUnicode). */
    static byte[] schriftAnteil(int lesbar, int unlesbar) {
        PdfBaukasten k = PdfBaukasten.neu().ohneToUnicode(true);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < lesbar; i++) {
            if (i > 0 && i % 10 == 0) {
                s.append(' ');
            }
            s.append((char) ('a' + i % 26));
        }
        PdfBaukasten.Seite seite = k.seite().zeile(50, 700, 12, s.toString());
        int[] codes = new int[unlesbar];
        for (int i = 0; i < unlesbar; i++) {
            codes[i] = 300 + i;
        }
        seite.zeileCodes(50, 680, 12, codes);
        return k.bytes();
    }

    private void schriften() {
        int m = naechste();
        gueltig("schrift-10-prozent-genau", "Schrift", () -> schriftAnteil(90, 10), b -> text(b).contains("<012C"));
        boese("schrift-10-prozent-plus1", "Schrift", "M-20", () -> schriftAnteil(90, 10),
                () -> schriftAnteil(89, 11), b -> text(b).contains("<012C"));
        boese("schrift-privater-bereich", "Schrift", "M-20", () -> gut(marke(m)),
                () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    k.seite().zeile(50, 700, 12, "".repeat(20));
                    return k.bytes();
                }, b -> text(b).contains("beginbfchar"));
    }

    // ------------------------------------------------------------------------------------------------ Grenzen

    /** Eine Datei, deren bereinigter Text genau {@code ziel} Zeichen hat (zehn Seiten zu 1000 Zeilen). */
    static byte[] zeichenDatei(int ziel) {
        int seiten = 10;
        int zeilen = 1000;
        int fest = (zeilen - 1) * seiten + 2 * (seiten - 1);
        int summe = ziel - fest;
        int basis = summe / (seiten * zeilen);
        int rest = summe % (seiten * zeilen);
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        int zaehler = 0;
        for (int s = 0; s < seiten; s++) {
            PdfBaukasten.Seite seite = k.seite().groesse(4000, zeilen * 9 + 100);
            double y = zeilen * 9 + 50;
            for (int z = 0; z < zeilen; z++) {
                int laenge = basis + (zaehler < rest ? 1 : 0);
                zaehler++;
                StringBuilder t = new StringBuilder(laenge);
                for (int i = 0; i < laenge; i++) {
                    t.append((char) ('a' + (i + z + s) % 26));
                }
                seite.zeile(20, y, 6, t.toString());
                y -= 9;
            }
        }
        return k.bytes();
    }

    /** Eine Datei mit genau {@code ziel} Byte Laenge (ein Bild nimmt die Fuellbytes auf). */
    static byte[] mitGroesse(long ziel, String marke) {
        int n = (int) (ziel - gross(0, marke).length);
        for (int i = 0; i < 4; i++) {
            byte[] d = gross(n, marke);
            if (d.length == ziel) {
                return d;
            }
            n += (int) (ziel - d.length);
        }
        throw new IllegalStateException("Zielgroesse nicht erreicht");
    }

    private static byte[] gross(int fuell, String marke) {
        PdfBaukasten k = einSeite(marke);
        int bild = k.bild(8, 8, new byte[fuell], false, "");
        k.seite(1).xobjekt("Im1", bild).zeichne("Im1", 10, 10, 50, 600);
        return k.bytes();
    }

    // ------------------------------------------------------------------------------------------------ Durchlauf 2

    private static final String GETRAPPT = "/Trapped /False";

    static int zaehle(String text, String muster) {
        int n = 0;
        for (int i = text.indexOf(muster); i >= 0; i = text.indexOf(muster, i + 1)) {
            n++;
        }
        return n;
    }

    /** Eine Datei, deren Tabelle {@code size} Eintraege nennt (Objekte {@code size - 1}). */
    static byte[] mitSize(String marke, int size) {
        String s = text(einSeite(marke).bytes());
        int i = s.lastIndexOf("/Size ") + 6;
        int basis = Integer.parseInt(s.substring(i, s.indexOf(' ', i)));
        PdfBaukasten k = einSeite(marke);
        for (int n = basis; n < size; n++) {
            k.objekt("null");
        }
        return k.bytes();
    }

    /** Ein Objekt mit {@code tiefe} ineinander liegenden Feldern. */
    static byte[] mitTiefe(String marke, int tiefe) {
        PdfBaukasten k = einSeite(marke);
        k.objekt("[".repeat(tiefe) + "]".repeat(tiefe));
        return k.bytes();
    }

    /** Ein Seitenbaum mit {@code tiefe} Knoten auf dem laengsten Weg (die Wurzel zaehlt als 1). */
    static byte[] seitenbaumTiefe(String marke, int tiefe) {
        PdfBaukasten k = einSeite(marke);
        int erster = k.naechsteNr();
        for (int i = 0; i < tiefe - 1; i++) {
            String kinder = i < tiefe - 2 ? (erster + i + 1) + " 0 R" : "";
            k.objekt("<< /Type /Pages /Parent " + (i == 0 ? 2 : erster + i - 1) + " 0 R /Kids [" + kinder
                    + "] /Count 0 >>");
        }
        k.kinderZusatz(erster + " 0 R");
        return k.bytes();
    }

    /** Eine Kette von {@code tiefe} Formularen, die der Reihe nach das naechste aufrufen. */
    static byte[] formularTiefe(String marke, int tiefe) {
        PdfBaukasten k = einSeite(marke);
        int erste = k.naechsteNr();
        for (int i = 0; i < tiefe; i++) {
            boolean letzte = i == tiefe - 1;
            k.formular(letzte ? "" : "/XObject << /Fm " + (erste + i + 1) + " 0 R >>", letzte ? "q Q" : "/Fm Do");
        }
        k.seite(1).xobjekt("Fm", erste).roh("/Fm Do");
        return k.bytes();
    }

    private void grenzpaare() {
        int m = naechste();
        gueltig("size-100000", "Grenze", () -> mitSize(marke(m), 100_000), b -> text(b).contains("/Size 100000 "));
        boese("size-100001", "Grenze", "M-10", () -> mitSize(marke(m), 100_000), () -> mitSize(marke(m), 100_001),
                b -> text(b).contains("/Size 100001 "));
        gueltig("tiefe-lexer-100", "Grenze", () -> mitTiefe(marke(m), 100),
                b -> text(b).contains("[".repeat(100)) && !text(b).contains("[".repeat(101)));
        boese("tiefe-lexer-101", "Grenze", "M-7", () -> mitTiefe(marke(m), 100), () -> mitTiefe(marke(m), 101),
                b -> text(b).contains("[".repeat(101)) && !text(b).contains("[".repeat(102)));
        gueltig("seitenbaum-tiefe-50", "Grenze", () -> seitenbaumTiefe(marke(m), 50),
                b -> zaehle(text(b), "/Type /Pages") == 50);
        boese("seitenbaum-tiefe-51", "Grenze", "M-7", () -> seitenbaumTiefe(marke(m), 50),
                () -> seitenbaumTiefe(marke(m), 51), b -> zaehle(text(b), "/Type /Pages") == 51);
        gueltig("formular-tiefe-20", "Grenze", () -> formularTiefe(marke(m), 20),
                b -> zaehle(text(b), "/Subtype /Form") == 20);
        boese("formular-tiefe-21", "Grenze", "M-7", () -> formularTiefe(marke(m), 20),
                () -> formularTiefe(marke(m), 21), b -> zaehle(text(b), "/Subtype /Form") == 21);
    }

    private void selbstverweise() {
        int m = naechste();
        boese("selbstverweis-annots", "Seitenbaum", "M-7", () -> gut(marke(m)), () -> {
            PdfBaukasten p = einSeite(marke(m));
            p.bytes();
            PdfBaukasten k = einSeite(marke(m));
            k.seite(1).anmerkung(p.seitenobjekt(1));
            return k.bytes();
        }, b -> {
            PdfBaukasten p = einSeite(marke(m));
            p.bytes();
            return text(b).contains("/Annots [" + p.seitenobjekt(1) + " 0 R");
        });
        boese("selbstverweis-laenge", "Seitenbaum", "M-7", () -> gut(marke(m)), () -> selbstLaenge(marke(m)), b -> {
            PdfBaukasten p = PdfBaukasten.neu();
            p.seite().inhaltRoh("\0<< /Length 0 >>", new byte[0]);
            p.bytes();
            return text(b).contains("\n" + p.inhaltsobjekt(1) + " 0 obj\n<< /Length " + p.inhaltsobjekt(1)
                    + " 0 R >>");
        });
        boese("selbstverweis-extgstate", "Seitenbaum", "M-7", () -> gut(marke(m)), () -> {
            PdfBaukasten k = einSeite(marke(m));
            int nr = k.naechsteNr();
            k.objekt("<< /Type /ExtGState /SMask " + nr + " 0 R >>");
            k.seite(1).ressourcen("/ExtGState << /G1 " + nr + " 0 R >>").roh("/G1 gs");
            return k.bytes();
        }, b -> text(b).contains("\n3 0 obj\n<< /Type /ExtGState /SMask 3 0 R >>") && text(b).contains("/G1 gs"));
        boese("seitenbaum-ring", "Seitenbaum", "M-7", () -> gut(marke(m)), () -> {
            PdfBaukasten k = einSeite(marke(m));
            int a = k.naechsteNr();
            k.objekt("<< /Type /Pages /Parent 2 0 R /Kids [" + (a + 1) + " 0 R] /Count 0 >>");
            k.objekt("<< /Type /Pages /Parent 2 0 R /Kids [" + (a + 2) + " 0 R] /Count 0 >>");
            k.objekt("<< /Type /Pages /Parent 2 0 R /Kids [" + a + " 0 R] /Count 0 >>");
            k.kinderZusatz(a + " 0 R");
            return k.bytes();
        }, b -> text(b).contains("/Kids [3 0 R "));
    }

    private static byte[] selbstLaenge(String marke) {
        PdfBaukasten p = PdfBaukasten.neu();
        p.seite().inhaltRoh("\0<< /Length 0 >>", new byte[0]);
        p.bytes();
        int nr = p.inhaltsobjekt(1);
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().inhaltRoh("\0<< /Length " + nr + " 0 R >>", inhalt(marke));
        return k.bytes();
    }

    // ---- Zeile, Strom und Aufbau der Vorpruefung (D-15)

    /** Position von Anfang, Datenbeginn und Datenende des letzten Querverweisstroms. */
    private static int[] xrefStromDaten(byte[] b) {
        String s = text(b);
        int p = s.lastIndexOf("startxref\n") + 10;
        int x = Integer.parseInt(s.substring(p, s.indexOf('\n', p)));
        int ds = s.indexOf("stream\n", x) + 7;
        return new int[] {x, ds, s.indexOf("\nendstream", ds)};
    }

    /** Setzt Feld 2 (4 Byte) oder Feld 3 (2 Byte) der Zeile {@code nr} eines nicht gepackten Querverweisstroms. */
    private static byte[] xrefFeld(byte[] b, int nr, int feld, int wert) {
        int[] d = xrefStromDaten(b);
        byte[] r = b.clone();
        int p = d[1] + nr * 7 + (feld == 2 ? 1 : 5);
        int laenge = feld == 2 ? 4 : 2;
        for (int i = 0; i < laenge; i++) {
            r[p + i] = (byte) (wert >> 8 * (laenge - 1 - i));
        }
        return r;
    }

    private static int xrefZeileMitTyp(byte[] b, int typ) {
        int[] d = xrefStromDaten(b);
        for (int nr = 1; d[1] + nr * 7 < d[2]; nr++) {
            if (b[d[1] + nr * 7] == typ) {
                return nr;
            }
        }
        throw new IllegalStateException("kein Eintrag dieses Typs");
    }

    private static int xrefFeldWert(byte[] b, int nr, int feld) {
        int[] d = xrefStromDaten(b);
        int p = d[1] + nr * 7 + (feld == 2 ? 1 : 5);
        int laenge = feld == 2 ? 4 : 2;
        int w = 0;
        for (int i = 0; i < laenge; i++) {
            w = w << 8 | b[p + i] & 0xFF;
        }
        return w;
    }

    /** Ersetzt die Daten des letzten Querverweisstroms durch zeilenweise vorhergesagte, gepackte Daten (TIFF). */
    private static byte[] xrefTiff(byte[] b) {
        int[] d = xrefStromDaten(b);
        byte[] roh = java.util.Arrays.copyOfRange(b, d[1], d[2]);
        byte[] vorher = roh.clone();
        for (int r = 0; r + 7 <= roh.length; r += 7) {
            for (int c = 6; c >= 1; c--) {
                vorher[r + c] = (byte) (roh[r + c] - roh[r + c - 1]);
            }
        }
        byte[] gepackt = PdfBaukasten.flate(vorher);
        String kopf = text(b).substring(d[0], d[1]);
        int lp = kopf.lastIndexOf("/Length ");
        String neuerKopf = kopf.substring(0, lp) + "/Filter /FlateDecode /DecodeParms << /Predictor 2 /Columns 7 >> "
                + "/Length " + gepackt.length + " >>\nstream\n";
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        a.write(b, 0, d[0]);
        a.writeBytes(latin1(neuerKopf));
        a.writeBytes(gepackt);
        a.writeBytes(latin1("\nendstream\nendobj\nstartxref\n" + d[0] + "\n%%EOF\n"));
        return a.toByteArray();
    }

    private static byte[] rohDeflate(byte[] d) {
        java.util.zip.Deflater def = new java.util.zip.Deflater(9, true);
        def.setInput(d);
        def.finish();
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        byte[] puffer = new byte[4096];
        while (!def.finished()) {
            aus.write(puffer, 0, def.deflate(puffer));
        }
        def.end();
        return aus.toByteArray();
    }

    /** Ein zlib-Strom mit gesetztem Voreinstellungswoerterbuch (FDICT) und einer Kennung des Woerterbuchs. */
    static byte[] zlibMitWoerterbuch(byte[] d) {
        int fdict = 0x20;
        int rest = (0x78 << 8 | fdict) % 31;
        int flg = fdict + (rest == 0 ? 0 : 31 - rest);
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        a.write(0x78);
        a.write(flg);
        a.writeBytes(new byte[] {1, 2, 3, 4});
        a.writeBytes(rohDeflate(d));
        return a.toByteArray();
    }

    /** LZW (EarlyChange 1) mit festen 9 Bit je Code; genug fuer kurze Inhalte. */
    static byte[] lzw(byte[] d) {
        java.util.Map<String, Integer> t = new java.util.HashMap<>();
        List<Integer> codes = new ArrayList<>();
        codes.add(256);
        int next = 258;
        String w = "";
        for (byte x : d) {
            char c = (char) (x & 0xFF);
            String wc = w + c;
            if (wc.length() == 1 || t.containsKey(wc)) {
                w = wc;
            } else {
                codes.add(w.length() == 1 ? (int) w.charAt(0) : t.get(w));
                t.put(wc, next++);
                w = String.valueOf(c);
            }
        }
        if (!w.isEmpty()) {
            codes.add(w.length() == 1 ? (int) w.charAt(0) : t.get(w));
        }
        codes.add(257);
        if (next >= 509) {
            throw new IllegalStateException("Inhalt zu lang fuer 9-Bit-Codes");
        }
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        long acc = 0;
        int n = 0;
        for (int code : codes) {
            acc = acc << 9 | code;
            n += 9;
            while (n >= 8) {
                aus.write((int) (acc >> n - 8) & 0xFF);
                n -= 8;
            }
            acc &= (1L << n) - 1;
        }
        if (n > 0) {
            aus.write((int) (acc << 8 - n) & 0xFF);
        }
        return aus.toByteArray();
    }

    private static byte[] anhangBombe(String marke) {
        PdfBaukasten k = einSeite(marke);
        k.anhang("bombe.bin", PdfBaukasten.flate(new byte[64 * MIB]), "/Filter /FlateDecode");
        return k.bytes();
    }

    private static byte[] zweiFassungenEncrypt(String marke, boolean verschluesselt) {
        PdfBaukasten k = einSeite(marke);
        if (verschluesselt) {
            PdfVerschluesselung.anwenden(k, PdfVerschluesselung.Art.AES_128, false);
        } else {
            k.info(GETRAPPT);
        }
        byte[] basis = k.bytes();
        return PdfBaukasten.aendern(basis, k.inhaltsobjekt(1),
                PdfBaukasten.stromObjekt("", inhalt("Neu " + marke)));
    }

    private void vorpruefungAufbau() {
        int m = naechste();
        boese("filter-als-verweis", "Aufbau", "M-7", () -> mitInhaltsstrom(marke(m), "/Filter /FlateDecode",
                PdfBaukasten.flate(inhalt(marke(m)))), () -> {
                    PdfBaukasten k = PdfBaukasten.neu();
                    int f = k.objekt("/FlateDecode");
                    byte[] d = PdfBaukasten.flate(inhalt(marke(m)));
                    k.seite().inhaltRoh("\0<< /Filter " + f + " 0 R /Length " + d.length + " >>", d);
                    return k.bytes();
                }, b -> text(b).contains("/Filter 3 0 R"));
        boese("subtype-als-verweis", "Aufbau", "M-7", () -> gut(marke(m)), () -> {
            PdfBaukasten k = einSeite(marke(m));
            int s = k.objekt("/Image");
            k.strom("/Type /XObject /Subtype " + s + " 0 R /Width 8 /Height 8 /ColorSpace /DeviceGray "
                    + "/BitsPerComponent 8", new byte[64], false);
            return k.bytes();
        }, b -> text(b).contains("/Subtype 3 0 R"));
        boese("type-als-verweis", "Aufbau", "M-7", () -> gut(marke(m)), () -> {
            PdfBaukasten k = einSeite(marke(m));
            int t = k.objekt("/XObject");
            k.strom("/Type " + t + " 0 R /Subtype /Form /BBox " + PdfBaukasten.rechteck(0, 0, 10, 10), new byte[8],
                    false);
            return k.bytes();
        }, b -> text(b).contains("/Type 3 0 R"));
        boese("flate-zlib-kopf-kaputt", "Aufbau", "M-7", () -> mitInhaltsstrom(marke(m), "/Filter /FlateDecode",
                PdfBaukasten.flate(inhalt(marke(m)))), () -> {
                    byte[] d = PdfBaukasten.flate(inhalt(marke(m)));
                    d[0] = 0x77;
                    return mitInhaltsstrom(marke(m), "/Filter /FlateDecode", d);
                }, b -> PdfPruefLese.stroeme(b).stream().anyMatch(s -> s.flate() && s.daten()[0] == 0x77));
        boese("flate-voreinstellungswoerterbuch", "Aufbau", "M-7", () -> mitInhaltsstrom(marke(m),
                "/Filter /FlateDecode", PdfBaukasten.flate(inhalt(marke(m)))),
                () -> mitInhaltsstrom(marke(m), "/Filter /FlateDecode", zlibMitWoerterbuch(inhalt(marke(m)))),
                b -> PdfPruefLese.stroeme(b).stream().anyMatch(s -> s.flate() && (s.daten()[1] & 0x20) != 0));
        boese("objektstrom-mit-strom", "Aufbau", "M-7", () -> einSeite(marke(m)).xrefStrom(true).bytes(), () -> {
            PdfBaukasten k = einSeite(marke(m)).xrefStrom(true);
            k.objekt("<< /Foo 1 >>\nstream\nabc\nendstream");
            return k.bytes();
        }, b -> text(b).contains("<< /Foo 1 >>\nstream\nabc\nendstream\n"));
        boese("objektstrom-syntaxfehler", "Aufbau", "M-7", () -> einSeite(marke(m)).xrefStrom(true).bytes(), () -> {
            PdfBaukasten k = einSeite(marke(m)).xrefStrom(true);
            k.objekt("<< /Foo ( >>");
            return k.bytes();
        }, b -> text(b).contains("<< /Foo ( >>\n"));
        boese("objektstrom-n-falsch", "Aufbau", "M-7", () -> einSeite(marke(m)).xrefStrom(true).bytes(), () -> {
            byte[] g = einSeite(marke(m)).xrefStrom(true).bytes();
            String s = text(g);
            int i = s.indexOf("/Type /ObjStm /N ") + 17;
            int e = s.indexOf(' ', i);
            int n = Integer.parseInt(s.substring(i, e));
            int neu = String.valueOf(n + 1).length() == String.valueOf(n).length() ? n + 1 : n - 1;
            return latin1(s.substring(0, i) + neu + s.substring(e));
        }, b -> text(b).contains("/Type /ObjStm /N "));
        boese("xref-strom-typ1-falsch", "Querverweis", "M-7", () -> einSeite(marke(m)).xrefStrom(true).bytes(), () -> {
            byte[] g = einSeite(marke(m)).xrefStrom(true).bytes();
            int nr = xrefZeileMitTyp(g, 1);
            return xrefFeld(g, nr, 2, xrefFeldWert(g, nr, 2) + 1);
        }, b -> {
            int nr = xrefZeileMitTyp(b, 1);
            return objektAnfang(b, nr) != xrefFeldWert(b, nr, 2);
        });
        boese("xref-strom-typ2-index-falsch", "Querverweis", "M-7", () -> einSeite(marke(m)).xrefStrom(true).bytes(),
                () -> {
                    byte[] g = einSeite(marke(m)).xrefStrom(true).bytes();
                    return xrefFeld(g, xrefZeileMitTyp(g, 2), 3, 99);
                }, b -> xrefFeldWert(b, xrefZeileMitTyp(b, 2), 3) == 99);
        boese("xref-strom-tiff-praediktor", "Querverweis", "M-7", () -> einSeite(marke(m)).xrefStrom(true).bytes(),
                () -> xrefTiff(einSeite(marke(m)).xrefStrom(true).bytes()),
                b -> text(b).contains("/DecodeParms << /Predictor 2 /Columns 7 >>"));
        boese("xrefstm-zeigt-ins-leere", "Querverweis", "M-7", () -> gut(marke(m)),
                () -> einSeite(marke(m)).trailerZusatz("/XRefStm 9").bytes(), b -> text(b).contains("/XRefStm 9"));
        gueltig("anhang-bombe-nie-entpackt", "Bombe", () -> anhangBombe(marke(m)), b -> {
            for (PdfPruefLese.Strom s : PdfPruefLese.stroeme(b)) {
                if (s.anhang() && s.flate()) {
                    return PdfPruefLese.entpackteGroesse(s.daten(), 70L * MIB) == 64L * MIB
                            && PdfPruefLese.entpacktGesamt(b, 40L * MIB) < MIB;
                }
            }
            return false;
        });
    }

    private void verschluesselungErweitert() {
        int m = naechste();
        for (PdfVerschluesselung.Art art : List.of(PdfVerschluesselung.Art.AES_128,
                PdfVerschluesselung.Art.ZERTIFIKAT)) {
            boese("verschluesselt-" + art.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-') + "-xrefstrom",
                    "Verschluesselung", "M-8", () -> einSeite(marke(m)).xrefStrom(true).info(GETRAPPT).bytes(),
                    () -> PdfVerschluesselung.anwenden(einSeite(marke(m)).xrefStrom(true), art, false).bytes(),
                    b -> text(b).indexOf("/Encrypt <<", text(b).lastIndexOf("/Type /XRef")) > 0
                            && !text(b).contains("\ntrailer\n") && !PdfPruefLese.enthaelt(b, marke(m)));
        }
        boese("verschluesselt-nur-aelterer-trailer", "Verschluesselung", "M-8",
                () -> zweiFassungenEncrypt(marke(m), false), () -> zweiFassungenEncrypt(marke(m), true), b -> {
                    String s = text(b);
                    return zaehle(s, "/Encrypt <<") == 1 && s.indexOf("/Encrypt <<") < s.lastIndexOf("\nxref\n")
                            && zaehle(s, "trailer\n") == 2;
                });
    }

    /** Eine Seite 595 mal 842 mit CropBox 400 mal 400 und einem Bild der Groesse {@code b} mal {@code h}. */
    static byte[] mitCropBox(String marke, int b, int h) {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        PdfBaukasten.Seite s = k.seite().cropBox(0, 0, 400, 400).xobjekt("Im1", bild);
        s.zeile(50, 380, 12, "Marke " + marke).zeichne("Im1", b, h, 0, 0);
        return k.bytes();
    }

    private void bildCropBox() {
        int m = naechste();
        gueltig("bild-halb-cropbox", "Bild", () -> mitCropBox(marke(m), 400, 200),
                b -> text(b).contains("/CropBox [0 0 400 400]") && text(b).contains(" 0 0 200 "));
        gueltig("bild-knapp-cropbox", "Bild", () -> mitCropBox(marke(m), 400, 199),
                b -> text(b).contains("/CropBox [0 0 400 400]") && text(b).contains(" 0 0 199 "));
    }

    private void grenzen() {
        int m = naechste();
        gueltig("seiten-200", "Grenze", () -> seiten(200, marke(m)), b -> text(b).contains("/Count 200"));
        boese("seiten-201", "Grenze", "M-10", () -> seiten(200, marke(m)), () -> seiten(201, marke(m)),
                b -> text(b).contains("/Count 201"));
        gueltig("zeichen-1000000", "Grenze", () -> zeichenDatei(1_000_000), b -> b.length > 1_000);
        boese("zeichen-1000001", "Grenze", "M-5", () -> zeichenDatei(1_000_000), () -> zeichenDatei(1_000_001),
                b -> b.length > 1_000);
        gueltig("datei-10-mib-genau", "Grenze", () -> mitGroesse(10L * MIB, marke(m)), b -> b.length == 10 * MIB);
        boese("datei-10-mib-plus1", "Grenze", "M-4", () -> mitGroesse(10L * MIB, marke(m)),
                () -> mitGroesse(10L * MIB + 1, marke(m)), b -> b.length == 10 * MIB + 1);
    }
}
