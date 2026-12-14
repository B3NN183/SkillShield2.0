package de.skillshield.io.pdf;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Deflater;

/**
 * Baukasten fuer synthetische Pruef-PDFs (datei-import-pdf T-1, Plan D-24, OF-8): schreibt PDF-Syntax nach ISO
 * 32000-1 aus Bytes, ohne die Bibliothek PDFBox (Kap. 7.5 Dateiaufbau, 7.3 Objekte, 7.4 Filter, 8 und 9 Inhaltsstroeme
 * und Schriften). Grundteil von T-1: Seiten mit Textzeilen und Tabellen, Standardschrift Helvetica mit
 * {@code WinAnsiEncoding} und eine nicht eingebettete Type0-Schrift (Identity-H, ToUnicode-CMap) fuer beliebige
 * Zeichen, Flate mit {@link Deflater} (Testcode), Querverweistabelle oder Querverweisstrom mit Objektstrom. T-2 baut
 * darauf den vollstaendigen Pruefstand. Alle Angaben sind erfunden; feste Erzeugerangaben, keine Rechnerdaten.
 *
 * <p>Die Reihenfolge der Objekte ist fest: Objekt 1 ist der Katalog, Objekt 2 der Seitenbaum, danach folgen die per
 * {@link #objekt} und {@link #strom} angelegten Zusatzobjekte (Nummern ab 3, der Aufrufer bekommt die Nummer), beim
 * Schreiben dann Schriften, Inhaltsstroeme, Seiten und Info. Dieselbe Eingabe ergibt dieselben Bytes.
 */
public final class PdfBaukasten {

    /** Die zwei Schriften jeder Pruefdatei: {@code /F1} Helvetica (WinAnsi), {@code /F2} Type0 (Identity-H). */
    public enum Schrift { HELVETICA, TYPE0 }

    /** Feste Dokumentkennung, aus der die Schluessel der Verschluesselungsproben abgeleitet werden. */
    public static final String ID_HEX = "A1B2C3D4E5F60718293A4B5C6D7E8F90";

    private static final Charset LATIN1 = StandardCharsets.ISO_8859_1;
    private static final Charset WINANSI = Charset.forName("windows-1252");

    private record Obj(String koerper, byte[] strom, boolean istStrom) { }

    private final List<Obj> zusatz = new ArrayList<>();
    private final List<Seite> seiten = new ArrayList<>();
    private boolean flate;
    private boolean xrefStrom;
    private String katalogZusatz = "";
    private String trailerZusatz = "";
    private String schriftZusatz = "";
    private String kinderZusatz = "";
    private java.util.function.BiFunction<Integer, byte[], byte[]> inhaltFilter;
    private int objstmPolster;
    private boolean ohneToUnicode;
    private String info = "/Producer (Pruefstand) /Title (Pruefdatei) /CreationDate (D:20261213000000Z)";

    private PdfBaukasten() { }

    /** Ein neuer, leerer Baukasten. */
    public static PdfBaukasten neu() {
        return new PdfBaukasten();
    }

    /** Inhaltsstroeme und Objektstrom mit Flate packen. */
    public PdfBaukasten flate(boolean an) {
        this.flate = an;
        return this;
    }

    /** Querverweisstrom mit Objektstrom statt Querverweistabelle schreiben. */
    public PdfBaukasten xrefStrom(boolean an) {
        this.xrefStrom = an;
        return this;
    }

    /** Zusaetzliche Eintraege im Katalog (Text, Latin-1). */
    public PdfBaukasten katalogZusatz(String eintraege) {
        this.katalogZusatz += " " + eintraege;
        return this;
    }

    /** Zusaetzliche Eintraege im Trailer bzw. im Woerterbuch des Querverweisstroms. */
    public PdfBaukasten trailerZusatz(String eintraege) {
        this.trailerZusatz += " " + eintraege;
        return this;
    }

    /**
     * Haengt eine Umformung an die fertigen (gegebenenfalls gepackten) Inhaltsstroeme, zum Beispiel eine
     * Verschluesselung; Eingabe sind Objektnummer und Bytes.
     */
    public PdfBaukasten inhaltFilter(java.util.function.BiFunction<Integer, byte[], byte[]> f) {
        this.inhaltFilter = f;
        return this;
    }

    /** Laesst die ToUnicode-Angabe der Type0-Schrift weg (nicht lesbarer Text bei zusammengesetzten Schriften). */
    public PdfBaukasten ohneToUnicode(boolean an) {
        this.ohneToUnicode = an;
        return this;
    }

    /** Zusaetzliche Eintraege in der Kinderliste des Seitenbaums (zum Beispiel ein Verweis auf den Baum selbst). */
    public PdfBaukasten kinderZusatz(String eintraege) {
        this.kinderZusatz += eintraege + " ";
        return this;
    }

    /**
     * Haengt {@code bytes} Leerzeichen an den Objektstrom (nur mit {@link #xrefStrom}): gueltig, aber beim Entpacken
     * sehr gross (Messung V-2; Flate packt sie auf rund ein Tausendstel).
     */
    public PdfBaukasten objstmPolster(int bytes) {
        this.objstmPolster = bytes;
        return this;
    }

    /** Zusaetzliche Schriften in jedem Ressourcenwoerterbuch, zum Beispiel {@code /F3 9 0 R}. */
    public PdfBaukasten schriftZusatz(String eintraege) {
        this.schriftZusatz += " " + eintraege;
        return this;
    }

    /** Ersetzt die Eintraege des Info-Woerterbuchs (ohne Klammern). */
    public PdfBaukasten info(String eintraege) {
        this.info = eintraege;
        return this;
    }

    /** Legt ein Objekt ohne Strom an und liefert seine Nummer (ab 3). */
    public int objekt(String koerper) {
        zusatz.add(new Obj(koerper, null, false));
        return zusatz.size() + 2;
    }

    /**
     * Legt ein Stromobjekt an: {@code woerterbuch} sind die Eintraege ohne {@code /Length} und {@code /Filter};
     * mit {@code mitFlate} wird {@code daten} gepackt. Liefert die Nummer (ab 3).
     */
    public int strom(String woerterbuch, byte[] daten, boolean mitFlate) {
        byte[] roh = mitFlate ? flate(daten) : daten;
        String w = woerterbuch + (mitFlate ? " /Filter /FlateDecode" : "");
        zusatz.add(new Obj(w, roh, true));
        return zusatz.size() + 2;
    }

    /** Legt ein Stromobjekt an, dessen Woerterbuch und Daten der Aufrufer fertig liefert (Filter, Laenge, alles). */
    public int stromRoh(String woerterbuchMitLaenge, byte[] bytesWieSieStehen) {
        zusatz.add(new Obj("\0" + woerterbuchMitLaenge, bytesWieSieStehen, true));
        return zusatz.size() + 2;
    }

    /** Eine neue Seite (Groesse 595 x 842). */
    public Seite seite() {
        Seite s = new Seite();
        seiten.add(s);
        return s;
    }

    /** Die Seitenzahl bisher. */
    public int seitenzahl() {
        return seiten.size();
    }

    /** Eine einseitige Datei mit den Zeilen untereinander, Helvetica oder Type0 je nach Zeichen. */
    public static byte[] einfach(String... zeilen) {
        PdfBaukasten b = neu();
        Seite s = b.seite();
        double y = 800;
        for (String z : zeilen) {
            s.zeile(50, y, 12, z);
            y -= 16;
        }
        return b.bytes();
    }

    // ---------------------------------------------------------------------------------------------- Seite

    /** Eine Seite mit Inhaltsstrom. */
    public final class Seite {
        private final StringBuilder inhalt = new StringBuilder();
        private double breite = 595;
        private double hoehe = 842;
        private int drehung;
        private String seitenZusatz = "";
        private String ressourcenZusatz = "";
        private String cropBox = "";
        private int polster;

        private Seite() { }

        /** Seitengroesse in Punkt. */
        public Seite groesse(double b, double h) {
            this.breite = b;
            this.hoehe = h;
            return this;
        }

        /** Eine CropBox {@code [x0 y0 x1 y1]}. */
        public Seite cropBox(double x0, double y0, double x1, double y1) {
            this.cropBox = String.format(Locale.ROOT, " /CropBox [%s %s %s %s]", zahl(x0), zahl(y0), zahl(x1),
                    zahl(y1));
            return this;
        }

        /** {@code /Rotate}. */
        public Seite drehung(int grad) {
            this.drehung = grad;
            return this;
        }

        /** Zusaetzliche Seiteneintraege. */
        public Seite seitenZusatz(String eintraege) {
            this.seitenZusatz += " " + eintraege;
            return this;
        }

        /** Zusaetzliche Eintraege im Ressourcenwoerterbuch (zum Beispiel {@code /XObject << ... >>}). */
        public Seite ressourcen(String eintraege) {
            this.ressourcenZusatz += " " + eintraege;
            return this;
        }

        /** Haengt {@code bytes} Leerzeichen an den Inhaltsstrom (gueltig, beim Entpacken sehr gross). */
        public Seite polster(int bytes) {
            this.polster = bytes;
            return this;
        }

        /** Haengt Inhaltsstrom-Operatoren unveraendert an (nur ASCII/Latin-1). */
        public Seite roh(String operatoren) {
            inhalt.append(operatoren).append('\n');
            return this;
        }

        /** Eine Zeile; Helvetica, wenn alle Zeichen darstellbar sind, sonst Type0. */
        public Seite zeile(double x, double y, double groesse, String text) {
            return zeile(x, y, groesse, text, helvetica(text) ? Schrift.HELVETICA : Schrift.TYPE0);
        }

        /** Eine Zeile in der gewaehlten Schrift. */
        public Seite zeile(double x, double y, double groesse, String text, Schrift schrift) {
            String name = schrift == Schrift.HELVETICA ? "/F1" : "/F2";
            String literal = schrift == Schrift.HELVETICA ? klammerText(text) : hexText(text);
            inhalt.append(bt(name.substring(1), groesse, x, y, literal)).append('\n');
            return this;
        }

        /**
         * Eine Tabelle: eine Zeile je Eintrag von {@code zellen}, die Zellen einer Zeile stehen auf derselben
         * Grundlinie an den Spaltenlagen {@code spaltenX}.
         */
        public Seite tabelle(double[] spaltenX, double yStart, double abstand, double groesse, String[][] zellen) {
            double y = yStart;
            for (String[] reihe : zellen) {
                for (int i = 0; i < reihe.length; i++) {
                    zeile(spaltenX[i], y, groesse, reihe[i]);
                }
                y -= abstand;
            }
            return this;
        }
    }

    // ---------------------------------------------------------------------------------------------- Zeichen

    /**
     * Die Operatoren einer Textzeile: {@code BT /Schrift Groesse Tf 1 0 0 1 x y Tm Literal Tj ET}. Das Literal ist
     * ein fertiger Klammer- oder Hex-Text. Die Hilfe haelt solche Zahlenfolgen aus den Quelltexten der Tests heraus
     * (Waechter fuer Ziffernketten).
     */
    public static String bt(String schrift, double groesse, double x, double y, String literal) {
        return "BT /" + schrift + " " + zahl(groesse) + " Tf 1 0 0 1 " + zahl(x) + " " + zahl(y) + " Tm " + literal
                + " Tj ET";
    }

    /** Beginn eines Zeichenvorgangs mit Lage und Groesse: {@code q b 0 0 h x y cm}; der Aufrufer schliesst mit Q. */
    public static String cm(int breite, int hoehe, int x, int y) {
        return "q " + breite + " 0 0 " + hoehe + " " + x + " " + y + " cm";
    }

    /** Ob ein Text mit Helvetica und WinAnsi verlustfrei und eindeutig darstellbar ist (ohne U+00A0, U+00AD). */
    public static boolean helvetica(String text) {
        if (!WINANSI.newEncoder().canEncode(text)) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x20 || c == 0x7F || c == 0xA0 || c == 0xAD) {
                return false;
            }
        }
        return true;
    }

    private static String klammerText(String text) {
        byte[] b = text.getBytes(WINANSI);
        StringBuilder s = new StringBuilder("(");
        for (byte x : b) {
            int c = x & 0xFF;
            if (c == '(' || c == ')' || c == '\\') {
                s.append('\\').append((char) c);
            } else {
                s.append((char) c);
            }
        }
        return s.append(')').toString();
    }

    private final Map<Integer, Integer> codes = new LinkedHashMap<>();

    private String hexText(String text) {
        StringBuilder s = new StringBuilder("<");
        text.codePoints().forEach(cp -> {
            Integer code = codes.get(cp);
            if (code == null) {
                code = codes.size() + 1;
                codes.put(cp, code);
            }
            s.append(String.format("%04X", code));
        });
        return s.append('>').toString();
    }

    private static String zahl(double d) {
        if (d == Math.rint(d)) {
            return Long.toString((long) d);
        }
        return String.format(Locale.ROOT, "%.3f", d);
    }

    private static byte[] l(String s) {
        return s.getBytes(LATIN1);
    }

    /** Raw-Deflate mit zlib-Kopf (Flate) ueber {@link Deflater}. */
    public static byte[] flate(byte[] daten) {
        Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
        d.setInput(daten);
        d.finish();
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        byte[] puffer = new byte[65536];
        while (!d.finished()) {
            int n = d.deflate(puffer);
            aus.write(puffer, 0, n);
        }
        d.end();
        return aus.toByteArray();
    }

    // ---------------------------------------------------------------------------------------------- Schreiben

    /** Baut die Datei. */
    public byte[] bytes() {
        // Reihenfolge der Objekte: 1 Katalog, 2 Seitenbaum, Zusatz, dann Schriften, je Seite Inhalt und Seite, Info
        List<Obj> alle = new ArrayList<>();
        alle.add(null);
        alle.add(null);
        alle.addAll(zusatz);
        int helv = alle.size() + 1;
        alle.add(new Obj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>", null,
                false));
        int fontDesc = alle.size() + 1;
        alle.add(new Obj("<< /Type /FontDescriptor /FontName /Arial /Flags 32 /FontBBox [0 -200 1000 900] "
                + "/ItalicAngle 0 /Ascent 900 /Descent -200 /CapHeight 700 /StemV 80 >>", null, false));
        int desc = alle.size() + 1;
        alle.add(new Obj("<< /Type /Font /Subtype /CIDFontType2 /BaseFont /Arial /CIDSystemInfo << /Registry (Adobe) "
                + "/Ordering (Identity) /Supplement 0 >> /FontDescriptor " + fontDesc + " 0 R /DW 600 "
                + "/CIDToGIDMap /Identity >>", null, false));
        int tounicode = alle.size() + 1;
        alle.add(new Obj(filter(), toUnicodeCmap(), true));
        int type0 = alle.size() + 1;
        alle.add(new Obj("<< /Type /Font /Subtype /Type0 /BaseFont /Arial /Encoding /Identity-H /DescendantFonts ["
                + desc + " 0 R]" + (ohneToUnicode ? "" : " /ToUnicode " + tounicode + " 0 R") + " >>", null,
                false));
        List<Integer> seitenNummern = new ArrayList<>();
        for (Seite s : seiten) {
            byte[] inhalt = l(s.inhalt.toString());
            if (s.polster > 0) {
                byte[] voll = java.util.Arrays.copyOf(inhalt, inhalt.length + s.polster);
                java.util.Arrays.fill(voll, inhalt.length, voll.length, (byte) ' ');
                inhalt = voll;
            }
            int inhaltNr = alle.size() + 1;
            byte[] gepackt = flate ? flate(inhalt) : inhalt;
            alle.add(new Obj(filter(), inhaltFilter == null ? gepackt : inhaltFilter.apply(inhaltNr, gepackt), true));
            int seiteNr = alle.size() + 1;
            seitenNummern.add(seiteNr);
            alle.add(new Obj("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + zahl(s.breite) + " " + zahl(s.hoehe)
                    + "]" + s.cropBox + (s.drehung != 0 ? " /Rotate " + s.drehung : "")
                    + " /Resources << /Font << /F1 " + helv + " 0 R /F2 " + type0 + " 0 R" + schriftZusatz + " >>"
                    + s.ressourcenZusatz + " >> /Contents " + inhaltNr + " 0 R" + s.seitenZusatz + " >>", null,
                    false));
        }
        int infoNr = alle.size() + 1;
        alle.add(new Obj("<< " + info + " >>", null, false));
        StringBuilder kids = new StringBuilder(kinderZusatz);
        for (int n : seitenNummern) {
            kids.append(n).append(" 0 R ");
        }
        alle.set(0, new Obj("<< /Type /Catalog /Pages 2 0 R" + katalogZusatz + " >>", null, false));
        alle.set(1, new Obj("<< /Type /Pages /Kids [" + kids + "] /Count " + seitenNummern.size() + " >>", null,
                false));
        return xrefStrom ? alsStrom(alle, infoNr) : alsTabelle(alle, infoNr);
    }

    private byte[] toUnicodeCmap() {
        StringBuilder c = new StringBuilder();
        c.append("/CIDInit /ProcSet findresource begin 12 dict begin begincmap\n");
        c.append("/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n");
        c.append("/CMapName /Adobe-Identity-UCS def /CMapType 2 def\n");
        c.append("1 begincodespacerange <0000> <FFFF> endcodespacerange\n");
        List<Map.Entry<Integer, Integer>> liste = new ArrayList<>(codes.entrySet());
        for (int von = 0; von < liste.size(); von += 100) {
            int bis = Math.min(liste.size(), von + 100);
            c.append(bis - von).append(" beginbfchar\n");
            for (int i = von; i < bis; i++) {
                StringBuilder u = new StringBuilder();
                for (char ch : Character.toChars(liste.get(i).getKey())) {
                    u.append(String.format("%04X", (int) ch));
                }
                c.append(String.format("<%04X> <%s>\n", liste.get(i).getValue(), u));
            }
            c.append("endbfchar\n");
        }
        c.append("endcmap CMapName currentdict /CMap defineresource pop end end\n");
        byte[] roh = l(c.toString());
        return flate ? flate(roh) : roh;
    }

    private byte[] koerper(Obj o) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        if (!o.istStrom()) {
            b.writeBytes(l(o.koerper()));
            return b.toByteArray();
        }
        if (o.koerper().startsWith("\0")) {
            b.writeBytes(l(o.koerper().substring(1)));
        } else {
            b.writeBytes(l("<< " + o.koerper() + " /Length " + o.strom().length + " >>"));
        }
        b.writeBytes(l("\nstream\n"));
        b.writeBytes(o.strom());
        b.writeBytes(l("\nendstream"));
        return b.toByteArray();
    }

    private String filter() {
        return flate ? "/Filter /FlateDecode" : "";
    }

    private static byte[] kopf() {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.writeBytes(l("%PDF-1.7\n%"));
        b.write(0xE2);
        b.write(0xE3);
        b.write(0xCF);
        b.write(0xD3);
        b.write('\n');
        return b.toByteArray();
    }

    private byte[] alsTabelle(List<Obj> alle, int infoNr) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.writeBytes(kopf());
        long[] offset = new long[alle.size() + 1];
        for (int i = 0; i < alle.size(); i++) {
            offset[i + 1] = b.size();
            b.writeBytes(l((i + 1) + " 0 obj\n"));
            b.writeBytes(koerper(alle.get(i)));
            b.writeBytes(l("\nendobj\n"));
        }
        long xref = b.size();
        b.writeBytes(l("xref\n0 " + (alle.size() + 1) + "\n"));
        b.writeBytes(l(String.format("%010d 65535 f \n", 0)));
        for (int i = 1; i <= alle.size(); i++) {
            b.writeBytes(l(String.format("%010d 00000 n \n", offset[i])));
        }
        b.writeBytes(l("trailer\n<< /Size " + (alle.size() + 1) + " /Root 1 0 R /Info " + infoNr + " 0 R /ID [<"
                + ID_HEX + "> <" + ID_HEX + ">]" + trailerZusatz + " >>\nstartxref\n" + xref + "\n%%EOF\n"));
        return b.toByteArray();
    }

    private byte[] alsStrom(List<Obj> alle, int infoNr) {
        int n = alle.size();
        // Objektstrom: alle Objekte ohne Strom; die uebrigen stehen direkt in der Datei
        List<Integer> imStrom = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (!alle.get(i).istStrom()) {
                imStrom.add(i + 1);
            }
        }
        StringBuilder kopfZeile = new StringBuilder();
        ByteArrayOutputStream teile = new ByteArrayOutputStream();
        for (int nr : imStrom) {
            kopfZeile.append(nr).append(' ').append(teile.size()).append(' ');
            teile.writeBytes(l(alle.get(nr - 1).koerper() + "\n"));
        }
        ByteArrayOutputStream objstmDaten = new ByteArrayOutputStream();
        objstmDaten.writeBytes(l(kopfZeile.toString()));
        int first = objstmDaten.size();
        objstmDaten.writeBytes(teile.toByteArray());
        if (objstmPolster > 0) {
            byte[] leer = new byte[objstmPolster];
            java.util.Arrays.fill(leer, (byte) ' ');
            objstmDaten.writeBytes(leer);
        }
        byte[] objstm = flate ? flate(objstmDaten.toByteArray()) : objstmDaten.toByteArray();
        int objstmNr = n + 1;
        int xrefNr = n + 2;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.writeBytes(kopf());
        long[] offset = new long[xrefNr + 1];
        for (int i = 0; i < n; i++) {
            if (alle.get(i).istStrom()) {
                offset[i + 1] = b.size();
                b.writeBytes(l((i + 1) + " 0 obj\n"));
                b.writeBytes(koerper(alle.get(i)));
                b.writeBytes(l("\nendobj\n"));
            }
        }
        offset[objstmNr] = b.size();
        b.writeBytes(l(objstmNr + " 0 obj\n<< /Type /ObjStm /N " + imStrom.size() + " /First " + first
                + (flate ? " /Filter /FlateDecode" : "") + " /Length " + objstm.length + " >>\nstream\n"));
        b.writeBytes(objstm);
        b.writeBytes(l("\nendstream\nendobj\n"));
        offset[xrefNr] = b.size();
        ByteArrayOutputStream eintraege = new ByteArrayOutputStream();
        eintrag(eintraege, 0, 0, 0xFFFF);
        for (int nr = 1; nr <= n; nr++) {
            int idx = imStrom.indexOf(nr);
            if (idx >= 0) {
                eintrag(eintraege, 2, objstmNr, idx);
            } else {
                eintrag(eintraege, 1, offset[nr], 0);
            }
        }
        eintrag(eintraege, 1, offset[objstmNr], 0);
        eintrag(eintraege, 1, offset[xrefNr], 0);
        byte[] ed = flate ? flate(eintraege.toByteArray()) : eintraege.toByteArray();
        b.writeBytes(l(xrefNr + " 0 obj\n<< /Type /XRef /Size " + (xrefNr + 1) + " /W [1 4 2] /Root 1 0 R /Info "
                + infoNr + " 0 R /ID [<" + ID_HEX + "> <" + ID_HEX + ">]" + trailerZusatz
                + (flate ? " /Filter /FlateDecode" : "") + " /Length " + ed.length + " >>\nstream\n"));
        b.writeBytes(ed);
        b.writeBytes(l("\nendstream\nendobj\nstartxref\n" + offset[xrefNr] + "\n%%EOF\n"));
        return b.toByteArray();
    }

    private static void eintrag(ByteArrayOutputStream aus, int typ, long feld2, int feld3) {
        aus.write(typ);
        for (int s = 24; s >= 0; s -= 8) {
            aus.write((int) (feld2 >> s) & 0xFF);
        }
        aus.write(feld3 >> 8 & 0xFF);
        aus.write(feld3 & 0xFF);
    }
}
