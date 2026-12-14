package de.skillshield.io.pdf;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.Deflater;

/**
 * Baukasten fuer synthetische Pruef-PDFs (datei-import-pdf T-1 und T-2, Plan D-24, OF-8): schreibt PDF-Syntax nach ISO
 * 32000-1 aus Bytes, ohne die Bibliothek PDFBox (Kap. 7.5 Dateiaufbau, 7.3 Objekte, 7.4 Filter, 8 und 9 Inhaltsstroeme
 * und Schriften, 12 Interaktives). Grundteil von T-1: Seiten mit Textzeilen und Tabellen, Standardschrift Helvetica mit
 * {@code WinAnsiEncoding} und eine nicht eingebettete Type0-Schrift (Identity-H, ToUnicode-CMap) fuer beliebige
 * Zeichen, Flate mit {@link Deflater} (Testcode), Querverweistabelle oder Querverweisstrom mit Objektstrom. T-2
 * (Abschnitt "Pruefstand" weiter unten) ergaenzt Anmerkungen, Formularfelder, XFA, Anhaenge, Ebenen, Gliederung,
 * JavaScript, XMP, Seitenbezeichnungen, benannte Ziele, Strukturbaum, Signaturfeld, Formular-XObjekte, Bilder,
 * eigene Schriften, inkrementelle Aenderung und die Stellschrauben fuer boese Dateien. Alle Angaben sind erfunden;
 * feste Erzeugerangaben, keine Rechnerdaten. Ohne die neuen Aufrufe sind die Bytes unveraendert gegenueber T-1.
 *
 * <p>Die Reihenfolge der Objekte ist fest: Objekt 1 ist der Katalog, Objekt 2 der Seitenbaum, danach folgen die per
 * {@link #objekt} und {@link #strom} angelegten Zusatzobjekte (Nummern ab 3, der Aufrufer bekommt die Nummer), beim
 * Schreiben dann Schriften, Inhaltsstroeme, Seiten und Info. Dieselbe Eingabe ergibt dieselben Bytes. In den Koerpern
 * der Zusatzobjekte steht {@code @SEITEn@} fuer die Objektnummer der n-ten Seite (ab 1); sie wird beim Schreiben
 * ersetzt.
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

    private final List<Supplier<String>> katalogTeile = new ArrayList<>();
    private final List<String> jsNamen = new ArrayList<>();
    private final List<String> anhangNamen = new ArrayList<>();
    private final List<String> zielNamen = new ArrayList<>();
    private final List<Integer> ocgs = new ArrayList<>();
    private final List<Integer> ocgAus = new ArrayList<>();
    private final List<Integer> felder = new ArrayList<>();
    private int xfaNr;
    private int helvNr;
    private String countWert;
    private int xrefGroesse;
    private int xrefPolster;
    private int toUnicodePolster;
    private int[] inhaltsNummern = new int[0];
    private int[] seitenObjekte = new int[0];

    private PdfBaukasten() {
        katalogTeile.add(this::namenKatalog);
        katalogTeile.add(this::ebenenKatalog);
        katalogTeile.add(this::formularKatalog);
    }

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

    /** Die bereits angelegte {@code n}-te Seite (ab 1). */
    public Seite seite(int n) {
        return seiten.get(n - 1);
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
        private final List<Integer> annots = new ArrayList<>();
        private final Map<String, Integer> xobjekte = new LinkedHashMap<>();
        private final Map<String, Integer> eigenschaften = new LinkedHashMap<>();
        private String eigenerInhaltWoerterbuch;
        private byte[] eigenerInhalt;

        private Seite() { }

        /** Nummer dieser Seite im Dokument (ab 1), passend zu {@code @SEITEn@}. */
        public int nummer() {
            return seiten.indexOf(this) + 1;
        }

        /** Haengt eine Anmerkung (Objektnummer) an die Seite. */
        public Seite anmerkung(int objektNr) {
            annots.add(objektNr);
            return this;
        }

        /** Ein XObject im Ressourcenwoerterbuch, Aufruf mit {@code /Name Do}. */
        public Seite xobjekt(String name, int objektNr) {
            xobjekte.put(name, objektNr);
            return this;
        }

        /** Ein Eintrag unter {@code /Properties} (zum Beispiel eine Ebene fuer {@code /OC /Name BDC}). */
        public Seite eigenschaft(String name, int objektNr) {
            eigenschaften.put(name, objektNr);
            return this;
        }

        /**
         * Ersetzt den erzeugten Inhaltsstrom durch einen eigenen: {@code woerterbuch} sind die Eintraege ohne
         * {@code /Length}, {@code daten} die Bytes so, wie sie stehen (Filter nach Wunsch des Aufrufers).
         */
        public Seite inhaltRoh(String woerterbuch, byte[] daten) {
            this.eigenerInhaltWoerterbuch = woerterbuch;
            this.eigenerInhalt = daten;
            return this;
        }

        /** Eine Zeile mit den Zeichencodes der Type0-Schrift (Identity-H), ohne Zuordnung ueber die Tabelle. */
        public Seite zeileCodes(double x, double y, double groesse, int... codeListe) {
            StringBuilder s = new StringBuilder("<");
            for (int c : codeListe) {
                s.append(String.format("%04X", c));
            }
            inhalt.append(bt("F2", groesse, x, y, s.append('>').toString())).append('\n');
            return this;
        }

        /** Ruft ein XObject an der Lage {@code x}, {@code y} mit Breite und Hoehe auf (Bild oder Formular). */
        public Seite zeichne(String name, int b, int h, int x, int y) {
            inhalt.append(cm(b, h, x, y)).append(" /").append(name).append(" Do Q\n");
            return this;
        }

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

    // ------------------------------------------------------------------------------------- Pruefstand (T-2)

    /** Ein PDF-Textliteral {@code (...)} mit Maskierung von Klammern und Rueckwaertsstrich (WinAnsi). */
    public static String lit(String text) {
        return klammerText(text);
    }

    /** Eine Textzeichenfolge als UTF-16BE mit Kennung in Hexschreibweise. */
    public static String hexUtf16(String text) {
        StringBuilder s = new StringBuilder("<FEFF");
        for (char c : text.toCharArray()) {
            s.append(String.format("%04X", (int) c));
        }
        return s.append('>').toString();
    }

    /** Das Rechteck {@code [x y x+b y+h]} als Text. */
    public static String rechteck(double x, double y, double b, double h) {
        return "[" + zahl(x) + " " + zahl(y) + " " + zahl(x + b) + " " + zahl(y + h) + "]";
    }

    /** Ein Stromobjekt als Bytes ({@code << woerterbuch /Length n >> stream ... endstream}). */
    public static byte[] stromObjekt(String woerterbuch, byte[] daten) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.writeBytes(l("<< " + woerterbuch + " /Length " + daten.length + " >>\nstream\n"));
        b.writeBytes(daten);
        b.writeBytes(l("\nendstream"));
        return b.toByteArray();
    }

    /** Die Nummer, die das naechste mit {@link #objekt} oder {@link #strom} angelegte Objekt bekommt. */
    public int naechsteNr() {
        return zusatz.size() + 3;
    }

    /** Eine Helvetica-Schrift (WinAnsi) als eigenes Objekt, fuer Formulare und Erscheinungsbilder. */
    public int helvetica() {
        if (helvNr == 0) {
            helvNr = objekt("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        }
        return helvNr;
    }

    /** Setzt den Wert von {@code /Count} im Seitenbaum (Text), zum Beispiel eine riesige Zahl. */
    public PdfBaukasten seitenCount(String wert) {
        this.countWert = wert;
        return this;
    }

    /** Querverweisstrom mit {@code size} Eintraegen (die zusaetzlichen sind freie Eintraege). */
    public PdfBaukasten xrefEintraege(int size) {
        this.xrefGroesse = size;
        return this;
    }

    /** Haengt {@code bytes} Nullbytes hinter die Eintraege des Querverweisstroms (gueltig, entpackt gross). */
    public PdfBaukasten xrefPolster(int bytes) {
        this.xrefPolster = bytes;
        return this;
    }

    /** Haengt {@code bytes} Leerzeichen an die ToUnicode-CMap (gueltig, entpackt gross). */
    public PdfBaukasten toUnicodePolster(int bytes) {
        this.toUnicodePolster = bytes;
        return this;
    }

    /** Eine Anmerkung der Seite; {@code eintraege} sind die weiteren Schluessel. Liefert die Objektnummer. */
    public int anmerkung(Seite s, String untertyp, String eintraege) {
        int nr = objekt("<< /Type /Annot /Subtype /" + untertyp + " /Rect " + rechteck(50, 100, 100, 20)
                + " /P @SEITE" + s.nummer() + "@ 0 R " + eintraege + " >>");
        s.anmerkung(nr);
        return nr;
    }

    /** Ein Link auf eine Webadresse. */
    public int link(Seite s, String uri) {
        return anmerkung(s, "Link", "/A << /S /URI /URI " + lit(uri) + " >>");
    }

    /** Eine Textanmerkung (Kommentar) mit Autor. */
    public int kommentar(Seite s, String text, String autor) {
        return anmerkung(s, "Text", "/Contents " + lit(text) + " /T " + lit(autor));
    }

    /** Eine Popup-Anmerkung zu einer Anmerkung. */
    public int popup(Seite s, int elternNr, String text) {
        return anmerkung(s, "Popup", "/Parent " + elternNr + " 0 R /Contents " + lit(text));
    }

    /** Eine Freitext-Anmerkung. */
    public int freitext(Seite s, String text) {
        return anmerkung(s, "FreeText", "/Contents " + lit(text) + " /DA (/Helv 12 Tf 0 g)");
    }

    /** Ein Stempel mit dem Namen {@code name} (ein PDF-Name ohne Schraegstrich). */
    public int stempel(Seite s, String name) {
        return anmerkung(s, "Stamp", "/Name /" + name + " /Contents (Stempel)");
    }

    /** Ein eingebetteter Anhang; liefert die Nummer der Dateispezifikation. Er steht im Namensbaum. */
    public int anhang(String name, byte[] inhalt) {
        return anhang(name, inhalt, "");
    }

    /** Wie {@link #anhang(String, byte[])}, mit weiteren Schluesseln im Strom (zum Beispiel einem Filter). */
    public int anhang(String name, byte[] inhalt, String stromZusatz) {
        int ef = strom("/Type /EmbeddedFile" + (stromZusatz.isEmpty() ? "" : " " + stromZusatz), inhalt, false);
        int fs = objekt("<< /Type /Filespec /F " + lit(name) + " /UF " + lit(name) + " /EF << /F " + ef
                + " 0 R >> >>");
        anhangNamen.add(lit(name) + " " + fs + " 0 R");
        return fs;
    }

    /** Eine Anhangs-Anmerkung (Klammersymbol) auf der Seite zu einer vorhandenen Dateispezifikation. */
    public int anhangAnmerkung(Seite s, int dateispezifikation) {
        return anmerkung(s, "FileAttachment", "/FS " + dateispezifikation + " 0 R /Name /Paperclip");
    }

    /** Ein JavaScript im Namensbaum. */
    public PdfBaukasten javascript(String code) {
        int nr = objekt("<< /S /JavaScript /JS " + lit(code) + " >>");
        jsNamen.add("(Skript" + (jsNamen.size() + 1) + ") " + nr + " 0 R");
        return this;
    }

    /** Eine Aktion beim Oeffnen ({@code woerterbuch} ist das Aktions-Woerterbuch als Text). */
    public PdfBaukasten beimOeffnen(String woerterbuch) {
        return katalogZusatz("/OpenAction " + woerterbuch);
    }

    /** Eine Ebene (optionale Inhaltsgruppe); {@code an} legt fest, ob sie eingeschaltet ist. Liefert die Nummer. */
    public int ebene(String name, boolean an) {
        int nr = objekt("<< /Type /OCG /Name " + lit(name) + " >>");
        ocgs.add(nr);
        if (!an) {
            ocgAus.add(nr);
        }
        return nr;
    }

    /** Ein benanntes Ziel auf Seite 1 (Name als Literal). */
    public PdfBaukasten benanntesZiel(String name) {
        zielNamen.add(lit(name) + " [@SEITE1@ 0 R /Fit]");
        return this;
    }

    /** Seitenbezeichnungen mit Vorsatz. */
    public PdfBaukasten seitenbezeichnung(String vorsatz) {
        return katalogZusatz("/PageLabels << /Nums [0 << /P " + lit(vorsatz) + " /S /D >>] >>");
    }

    /** Lesezeichen; die Titel sind fertige PDF-Textzeichenfolgen ({@link #lit} oder {@link #hexUtf16}). */
    public PdfBaukasten gliederung(String... titelLiterale) {
        int n = titelLiterale.length;
        int wurzel = naechsteNr();
        objekt("<< /Type /Outlines /First " + (wurzel + 1) + " 0 R /Last " + (wurzel + n) + " 0 R /Count " + n
                + " >>");
        for (int i = 0; i < n; i++) {
            objekt("<< /Title " + titelLiterale[i] + " /Parent " + wurzel + " 0 R"
                    + (i > 0 ? " /Prev " + (wurzel + i) + " 0 R" : "")
                    + (i < n - 1 ? " /Next " + (wurzel + i + 2) + " 0 R" : "") + " /Dest [@SEITE1@ 0 R /Fit] >>");
        }
        return katalogZusatz("/Outlines " + wurzel + " 0 R");
    }

    /** XMP-Metadaten (als Text, Latin-1). */
    public PdfBaukasten xmp(String xml) {
        int nr = strom("/Type /Metadata /Subtype /XML", l(xml), false);
        return katalogZusatz("/Metadata " + nr + " 0 R");
    }

    /** Ein Strukturbaum mit einem Element und Alternativtext. */
    public PdfBaukasten strukturbaum(String altText, String tatsaechlicherText) {
        int wurzel = naechsteNr();
        objekt("<< /Type /StructTreeRoot /K " + (wurzel + 1) + " 0 R >>");
        objekt("<< /Type /StructElem /S /Figure /P " + wurzel + " 0 R /Alt " + lit(altText) + " /ActualText "
                + lit(tatsaechlicherText) + " >>");
        return katalogZusatz("/StructTreeRoot " + wurzel + " 0 R /MarkInfo << /Marked true >>");
    }

    /**
     * Ein Textfeld als Formularfeld mit Wert und Widget auf der Seite; {@code erscheinung} ist der Text des
     * Erscheinungsbildes oder {@code null}. Liefert die Objektnummer.
     */
    public int feld(Seite s, String name, String wert, String erscheinung) {
        String ap = "";
        if (erscheinung != null) {
            int apNr = strom("/Type /XObject /Subtype /Form /BBox " + rechteck(0, 0, 200, 20)
                    + " /Resources << /Font << /F1 " + helvetica() + " 0 R >> >>",
                    l(bt("F1", 10, 2, 5, lit(erscheinung))), false);
            ap = " /AP << /N " + apNr + " 0 R >>";
        }
        int nr = objekt("<< /Type /Annot /Subtype /Widget /FT /Tx /T " + lit(name)
                + (wert != null ? " /V " + lit(wert) : "") + " /Rect " + rechteck(50, 200, 100, 20)
                + " /F 4 /P @SEITE" + s.nummer() + "@ 0 R" + ap + " >>");
        s.anmerkung(nr);
        felder.add(nr);
        return nr;
    }

    /** Wie {@link #feld}, mit einer Feldaktion (JavaScript beim Fokus). */
    public int feldMitAktion(Seite s, String name, String code) {
        int nr = objekt("<< /Type /Annot /Subtype /Widget /FT /Tx /T " + lit(name) + " /Rect "
                + rechteck(50, 240, 100, 20) + " /F 4 /P @SEITE" + s.nummer() + "@ 0 R /AA << /Fo << /S /JavaScript "
                + "/JS " + lit(code) + " >> >> >>");
        s.anmerkung(nr);
        felder.add(nr);
        return nr;
    }

    /** Ein Signaturfeld mit Grund und Ort der Signatur. */
    public int signatur(Seite s, String feldname, String grund, String ort) {
        int sig = objekt("<< /Type /Sig /Filter /Adobe.PPKLite /SubFilter /adbe.pkcs7.detached /Reason "
                + lit(grund) + " /Location " + lit(ort) + " /Contents <00> /ByteRange [0 0 0 0] >>");
        int nr = objekt("<< /Type /Annot /Subtype /Widget /FT /Sig /T " + lit(feldname) + " /V " + sig
                + " 0 R /Rect " + rechteck(50, 300, 100, 20) + " /F 4 /P @SEITE" + s.nummer() + "@ 0 R >>");
        s.anmerkung(nr);
        felder.add(nr);
        return nr;
    }

    /** Ein dynamisches Formular (XFA-Strom im Formularwoerterbuch). */
    public PdfBaukasten xfa(String xml) {
        this.xfaNr = strom("", l(xml), false);
        return this;
    }

    /** Ein Formular-XObject mit einem Kasten und Text darin (Helvetica); Aufruf mit {@code Seite.zeichne}. */
    public int kasten(int b, int h, String text) {
        String inhalt = "0 0 " + b + " " + h + " re S\n" + bt("F1", 10, 4, h / 2, lit(text));
        return strom("/Type /XObject /Subtype /Form /BBox " + rechteck(0, 0, b, h)
                + " /Resources << /Font << /F1 " + helvetica() + " 0 R >> >>", l(inhalt), false);
    }

    /** Ein Formular-XObject mit beliebigem Inhalt (Operatoren) und eigenen Ressourcen. */
    public int formular(String ressourcen, String inhalt) {
        return strom("/Type /XObject /Subtype /Form /BBox " + rechteck(0, 0, 200, 200) + " /Resources << "
                + ressourcen + " >>", l(inhalt), false);
    }

    /** Ein Bild-XObject (Graustufen, 8 Bit); {@code zusatz} sind weitere Schluessel (zum Beispiel ein Filter). */
    public int bild(int breite, int hoehe, byte[] daten, boolean mitFlate, String zusatz) {
        return strom("/Type /XObject /Subtype /Image /Width " + breite + " /Height " + hoehe
                + " /ColorSpace /DeviceGray /BitsPerComponent 8 " + zusatz, daten, mitFlate);
    }

    /** Eine zusaetzliche Schrift (einfache Type1 mit WinAnsi); liefert den Ressourcennamen (ohne Schraegstrich). */
    public String schrift(String baseFont) {
        int nr = objekt("<< /Type /Font /Subtype /Type1 /BaseFont /" + baseFont + " /Encoding /WinAnsiEncoding >>");
        String name = "F" + (3 + eigeneSchriften++);
        schriftZusatz("/" + name + " " + nr + " 0 R");
        return name;
    }

    private int eigeneSchriften;

    private String namenKatalog() {
        StringBuilder s = new StringBuilder();
        if (!jsNamen.isEmpty()) {
            s.append(" /JavaScript << /Names [").append(String.join(" ", jsNamen)).append("] >>");
        }
        if (!anhangNamen.isEmpty()) {
            s.append(" /EmbeddedFiles << /Names [").append(String.join(" ", anhangNamen)).append("] >>");
        }
        if (!zielNamen.isEmpty()) {
            s.append(" /Dests << /Names [").append(String.join(" ", zielNamen)).append("] >>");
        }
        return s.length() == 0 ? "" : " /Names <<" + s + " >>";
    }

    private String ebenenKatalog() {
        if (ocgs.isEmpty()) {
            return "";
        }
        return " /OCProperties << /OCGs [" + refs(ocgs) + "] /D << /ON [" + refs(ocgs.stream()
                .filter(n -> !ocgAus.contains(n)).toList()) + "] /OFF [" + refs(ocgAus) + "] >> >>";
    }

    private String formularKatalog() {
        if (felder.isEmpty() && xfaNr == 0) {
            return "";
        }
        return " /AcroForm << /Fields [" + refs(felder) + "]" + (xfaNr > 0 ? " /XFA " + xfaNr + " 0 R" : "")
                + " /DA (/Helv 0 Tf 0 g) >>";
    }

    private static String refs(List<Integer> nummern) {
        StringBuilder s = new StringBuilder();
        for (int n : nummern) {
            s.append(n).append(" 0 R ");
        }
        return s.toString().trim();
    }

    /**
     * Haengt eine neue Fassung an eine Datei mit Querverweistabelle an (inkrementelle Aenderung): das Objekt
     * {@code nr} wird durch {@code objektBytes} ersetzt, ein neuer Abschnitt der Tabelle verweist darauf.
     */
    public static byte[] aendern(byte[] basis, int nr, byte[] objektBytes) {
        String s = new String(basis, LATIN1);
        int p = s.lastIndexOf("startxref");
        long prev = Long.parseLong(s.substring(p + 10, s.indexOf('\n', p + 10)).trim());
        int q = s.lastIndexOf("/Size ");
        int size = Integer.parseInt(s.substring(q + 6, s.indexOf(' ', q + 6)).trim());
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        a.writeBytes(basis);
        long off = a.size();
        a.writeBytes(l(nr + " 0 obj\n"));
        a.writeBytes(objektBytes);
        a.writeBytes(l("\nendobj\n"));
        long xref = a.size();
        a.writeBytes(l("xref\n" + nr + " 1\n" + String.format("%010d 00000 n \n", off)));
        a.writeBytes(l("trailer\n<< /Size " + size + " /Root 1 0 R /Prev " + prev + " >>\nstartxref\n" + xref
                + "\n%%EOF\n"));
        return a.toByteArray();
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
        List<Integer> inhaltsListe = new ArrayList<>();
        for (Seite s : seiten) {
            int inhaltNr = alle.size() + 1;
            inhaltsListe.add(inhaltNr);
            if (s.eigenerInhalt != null) {
                alle.add(new Obj(s.eigenerInhaltWoerterbuch, s.eigenerInhalt, true));
            } else {
                byte[] inhalt = l(s.inhalt.toString());
                if (s.polster > 0) {
                    byte[] voll = java.util.Arrays.copyOf(inhalt, inhalt.length + s.polster);
                    java.util.Arrays.fill(voll, inhalt.length, voll.length, (byte) ' ');
                    inhalt = voll;
                }
                byte[] gepackt = flate ? flate(inhalt) : inhalt;
                alle.add(new Obj(filter(), inhaltFilter == null ? gepackt : inhaltFilter.apply(inhaltNr, gepackt),
                        true));
            }
            int seiteNr = alle.size() + 1;
            seitenNummern.add(seiteNr);
            alle.add(new Obj("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + zahl(s.breite) + " " + zahl(s.hoehe)
                    + "]" + s.cropBox + (s.drehung != 0 ? " /Rotate " + s.drehung : "")
                    + " /Resources << /Font << /F1 " + helv + " 0 R /F2 " + type0 + " 0 R" + schriftZusatz + " >>"
                    + verweise(" /XObject", s.xobjekte) + verweise(" /Properties", s.eigenschaften)
                    + s.ressourcenZusatz + " >> /Contents " + inhaltNr + " 0 R" + annotsText(s) + s.seitenZusatz
                    + " >>", null, false));
        }
        int infoNr = alle.size() + 1;
        alle.add(new Obj("<< " + info + " >>", null, false));
        StringBuilder kids = new StringBuilder(kinderZusatz);
        for (int n : seitenNummern) {
            kids.append(n).append(" 0 R ");
        }
        StringBuilder katalog = new StringBuilder("<< /Type /Catalog /Pages 2 0 R" + katalogZusatz);
        for (Supplier<String> teil : katalogTeile) {
            katalog.append(teil.get());
        }
        alle.set(0, new Obj(katalog + " >>", null, false));
        alle.set(1, new Obj("<< /Type /Pages /Kids [" + kids + "] /Count "
                + (countWert != null ? countWert : String.valueOf(seitenNummern.size())) + " >>", null, false));
        for (int i = 0; i < alle.size(); i++) {
            Obj o = alle.get(i);
            String neu = seitenMarken(o.koerper(), seitenNummern);
            if (!neu.equals(o.koerper())) {
                alle.set(i, new Obj(neu, o.strom(), o.istStrom()));
            }
        }
        inhaltsNummern = inhaltsListe.stream().mapToInt(Integer::intValue).toArray();
        seitenObjekte = seitenNummern.stream().mapToInt(Integer::intValue).toArray();
        return xrefStrom ? alsStrom(alle, infoNr) : alsTabelle(alle, infoNr);
    }

    private static String verweise(String schluessel, Map<String, Integer> eintraege) {
        if (eintraege.isEmpty()) {
            return "";
        }
        StringBuilder s = new StringBuilder(schluessel).append(" <<");
        eintraege.forEach((name, nr) -> s.append(" /").append(name).append(' ').append(nr).append(" 0 R"));
        return s.append(" >>").toString();
    }

    private static String annotsText(Seite s) {
        if (s.annots.isEmpty()) {
            return "";
        }
        StringBuilder b = new StringBuilder(" /Annots [");
        for (int nr : s.annots) {
            b.append(nr).append(" 0 R ");
        }
        return b.append(']').toString();
    }

    private static String seitenMarken(String text, List<Integer> seitenNummern) {
        if (text.indexOf("@SEITE") < 0) {
            return text;
        }
        String t = text;
        for (int i = 0; i < seitenNummern.size(); i++) {
            t = t.replace("@SEITE" + (i + 1) + "@", Integer.toString(seitenNummern.get(i)));
        }
        return t;
    }

    /** Objektnummer des Inhaltsstroms der {@code seite}-ten Seite (ab 1); gilt nach {@link #bytes()}. */
    public int inhaltsobjekt(int seite) {
        return inhaltsNummern[seite - 1];
    }

    /** Objektnummer der {@code seite}-ten Seite (ab 1); gilt nach {@link #bytes()}. */
    public int seitenobjekt(int seite) {
        return seitenObjekte[seite - 1];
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
        if (toUnicodePolster > 0) {
            byte[] voll = java.util.Arrays.copyOf(roh, roh.length + toUnicodePolster);
            java.util.Arrays.fill(voll, roh.length, voll.length, (byte) ' ');
            roh = voll;
        }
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
        int size = Math.max(xrefNr + 1, xrefGroesse);
        for (int i = xrefNr + 1; i < size; i++) {
            eintrag(eintraege, 0, 0, 0);
        }
        eintraege.writeBytes(new byte[xrefPolster]);
        byte[] ed = flate ? flate(eintraege.toByteArray()) : eintraege.toByteArray();
        b.writeBytes(l(xrefNr + " 0 obj\n<< /Type /XRef /Size " + size + " /W [1 4 2] /Root 1 0 R /Info "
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
