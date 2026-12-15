package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import de.skillshield.io.Teilart;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.fontbox.FontBoxFont;
import org.apache.fontbox.cmap.CMap;
import org.apache.fontbox.cmap.CMapParser;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.contentstream.PDFStreamEngine;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.contentstream.operator.OperatorProcessor;
import org.apache.pdfbox.contentstream.operator.state.Concatenate;
import org.apache.pdfbox.contentstream.operator.state.Restore;
import org.apache.pdfbox.contentstream.operator.state.Save;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSDocument;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNull;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSObjectKey;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.io.RandomAccessRead;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdfparser.PDFParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.font.CIDFontMapping;
import org.apache.pdfbox.pdmodel.font.FontMapper;
import org.apache.pdfbox.pdmodel.font.FontMapping;
import org.apache.pdfbox.pdmodel.font.FontMappers;
import org.apache.pdfbox.pdmodel.font.PDCIDSystemInfo;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType3CharProc;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.util.Matrix;
import org.apache.pdfbox.util.Vector;

/**
 * Die einzige Klasse des Produkts, die die PDF-Bibliothek benutzt (datei-import-pdf D-14, D-16, D-23, N-3, N-8, N-37).
 * Sie bekommt nur Bytes, nachdem {@link PdfVorpruefung} sie bestanden haben. {@code PdfWaechterTest}: genau ein
 * Ladeaufruf aus {@code byte[]}, nichts, was eine Datei oeffnet, speichert, darstellt oder entschluesselt,
 * hoechstens 1 200 Zeilen; Bibliotheksfreies steht in {@link PdfGlyphen}, {@link PdfBudget}, {@link PdfZahlen}.
 *
 * <p>Reihenfolge (Plan Kap. 8.2, der erste Fehler gewinnt): (6) laden, (6a) flacher Gang, (7) {@code /XFA} M-13,
 * (8) Seitenbaum, Nutzungspruefung, Kreis, (9) Zaehlen (D-20), (10) Zeichen-Durchgang (Stromengine mit Positivliste)
 * und Text-Durchgang (Text-Extraktor); beide fuehren die Ressourcen selbst (N-31) und begrenzen die Tiefe offener
 * {@code q} und markierter Inhalte (M-10). Abbrueche sind ungepruefte {@link Abbruch} (N-3, die Bibliothek
 * faengt {@code IOException} aus Haken); Grenzen G-79 bis G-91 (G-84: {@code /ActualText} ersetzt den sichtbaren Text).
 */
final class PdfLeser {

    /** Hoechste Tiefe des Seitenbaums und der Durchlaeufe auf einem Pfad (D-16); mehr ist M-7. */
    static final int MAX_BAUMTIEFE = 50;
    /** Hoechste Zahl Verweise, denen {@code ziel} hintereinander folgt (Verweis auf Verweis); mehr ist M-7. */
    static final int MAX_VERWEISKETTE = 16;
    /** Hoechste Laenge der Kette von {@code /UseCMap}-Stroemen einer Zeichenzuordnung; mehr ist M-7 (N-26). */
    static final int MAX_CMAP_KETTE = 16;
    /** Hoechste Tiefe der verschachtelten Formulare je Durchgang; das 21. Formular ist M-7 (D-16). */
    static final int MAX_FORMULARTIEFE = 20;
    /** Hoechste Zahl Glyphen je Datei (alle Seiten und Formulare, auch unlesbare); mehr ist M-5 (D-6, N-32). */
    static final long MAX_GLYPHEN = PdfBudget.MAX_GLYPHEN;

    private static final COSName JAVASCRIPT = COSName.getPDFName("JavaScript");
    private static final COSName OC_EIGENSCHAFTEN = COSName.getPDFName("OCProperties");

    /** Die starken Verweise auf die Logger der Bibliothek (JUL haelt Logger nur schwach). */
    private static final List<Logger> LOGGER = new ArrayList<>();

    static {
        // Reihenfolge nach N-8: zuerst das Protokoll ab, dann die Schriftzuordnung, bevor eine Klasse der
        // Bibliothek benutzt wird.
        for (String name : List.of("org.apache.pdfbox", "org.apache.fontbox", "org.apache.commons.logging")) {
            Logger l = Logger.getLogger(name);
            l.setLevel(Level.OFF);
            l.setUseParentHandlers(false);
            LOGGER.add(l);
        }
        FontMappers.set(new Schriftzuordnung());
    }

    private PdfLeser() { }

    /**
     * Der Abbruch aus einem Durchlauf, ungeprueft (N-3): traegt nur die Ablehnung, weder Text noch Ursache noch Stapel.
     */
    static final class Abbruch extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final transient DateiAbgelehnt ablehnung;

        Abbruch(Ablehnung grund) {
            this(grund, null);
        }

        Abbruch(Ablehnung grund, Teilart teilart) {
            super(null, null, false, false);
            this.ablehnung = new DateiAbgelehnt(grund, teilart);
        }

        /** Die Ablehnung, die der Rand von {@link PdfLeser} wirft. */
        DateiAbgelehnt ablehnung() {
            return ablehnung;
        }
    }

    /**
     * Das Ergebnis des Lesens fuer eine Seite: der bereinigte Text (D-4) und Zahlen, {@code toString} nennt nur Zahlen.
     * {@code grosseBilder} ist 1, wenn die Bildflaechen der Seite zusammen die halbe Seitenflaeche erreichen (G-76).
     * {@code rohCr} zaehlt Wagenruecklaeufe im Rohtext, die eine Glyphe liefert; es bleibt, weil der Test von N-7
     * daran belegt, dass die Bibliothek kein Systemzeilenende schreibt (N-38); es traegt nie Text.
     */
    record Seite(String text, int lesbarNichtLeer, int unlesbar, int glyphen, int trennstrichZeilen, int aufgeloest,
            int entfernt, int rohCr, int zeichenvorgaenge, int bilder, int grosseBilder, int anmerkungen) {

        /** Dieselbe Seite mit den Zahlen des Zeichen-Durchgangs und der Anmerkungen. */
        Seite mit(int[] zeichen, int anmerkungenDerSeite) {
            return new Seite(text, lesbarNichtLeer, unlesbar, glyphen, trennstrichZeilen, aufgeloest, entfernt, rohCr,
                    zeichen[0], zeichen[1], zeichen[2], anmerkungenDerSeite);
        }

        @Override
        public String toString() {
            return "Seite[zeichen=" + text.length() + ", lesbar=" + lesbarNichtLeer + ", unlesbar=" + unlesbar
                    + ", glyphen=" + glyphen + ", rohCr=" + rohCr + ", bilder=" + bilder + "]";
        }
    }

    /** Das Ergebnis des Lesens: die Seiten des Seitenbaums in ihrer Reihenfolge und die Zahlen der Datei (D-20). */
    record Inhalt(List<Seite> seiten, int links, int kommentare, int felder, int ausgefuellt, int anhaenge, int ebenen,
            boolean javaScript, int lesezeichen) {

        @Override
        public String toString() {
            return "Inhalt[seiten=" + seiten.size() + ", links=" + links + ", felder=" + felder + "]";
        }
    }

    /** Eine Seite des Baums mit ihren geerbten Werten (Ressourcen, MediaBox, CropBox). */
    private record Blatt(COSDictionary seite, COSDictionary ressourcen, COSBase mediaBox, COSBase cropBox) { }

    /** Gemessener Seitenbaum; {@code fehler} ist der aufgeschobene erste Fehler des Durchlaufs. */
    private static final class Baum {
        final List<Blatt> blaetter = new ArrayList<>();
        COSDictionary wurzel;
        Abbruch fehler;
    }

    /** Ein Ziel nach dem Folgen von Verweisen und ob ein Objekt auf dem Weg ungezaehlt ist. */
    private record Ziel(COSBase wert, boolean ungezaehlt) { }

    private static Abbruch ungueltig() {
        return new Abbruch(Ablehnung.UNGUELTIG);
    }

    private static Abbruch zuViel() {
        return new Abbruch(Ablehnung.ARCHIVGRENZEN);
    }

    // ------------------------------------------------------------------------------------------------ Einstieg

    /**
     * Liest die Datei (nur nach bestandener Vorpruefung).
     *
     * @throws DateiAbgelehnt M-7, M-8, M-10 oder M-13 (nie mit Text); die Frist wirft {@link Frist.Abgelaufen}
     */
    static Inhalt lesen(byte[] b, PdfVorpruefung.Befund v, Frist f) throws DateiAbgelehnt {
        return lesen(b, v, f, () -> { }, MAX_GLYPHEN);
    }

    /** Wie {@link #lesen(byte[], PdfVorpruefung.Befund, Frist)}, mit einer Bremse, die jeder Schritt ruft. */
    static Inhalt lesen(byte[] b, PdfVorpruefung.Befund v, Frist f, Runnable bremse) throws DateiAbgelehnt {
        return lesen(b, v, f, bremse, MAX_GLYPHEN);
    }

    /** Wie oben, mit kleinerer Glyphengrenze (nur paketintern, fuer Tests; das Produkt benutzt MAX_GLYPHEN). */
    static Inhalt lesen(byte[] b, PdfVorpruefung.Befund v, Frist f, Runnable bremse, long maxGlyphen)
            throws DateiAbgelehnt {
        return lesen(b, v, f, bremse, maxGlyphen, Dateien.MAX_ZEICHEN);
    }

    /** Wie oben, auch mit einer kleineren Zeichengrenze (nur fuer Tests der Schichten des Zeichenbudgets, N-38). */
    static Inhalt lesen(byte[] b, PdfVorpruefung.Befund v, Frist f, Runnable bremse, long maxGlyphen,
            long maxZeichen) throws DateiAbgelehnt {
        PdfBudget.Takt takt = new PdfBudget.Takt(f, bremse);
        try (PDDocument doc = laden(b)) {
            takt.schritt();
            if (doc.isEncrypted()) {
                throw new Abbruch(Ablehnung.GESCHUETZT);
            }
            COSDocument cos = doc.getDocument();
            boolean javaScript = flacherGang(cos, takt);
            COSBase k = cos.getTrailer().getDictionaryObject(COSName.ROOT);
            COSDictionary katalog = k instanceof COSDictionary d ? d : null;
            if (katalog != null && katalog.getDictionaryObject(COSName.ACRO_FORM) instanceof COSDictionary form
                    && form.containsKey(COSName.XFA)) {
                throw new Abbruch(Ablehnung.NICHT_GEPRUEFT, Teilart.FORMULARE_XFA); // (7) dynamische Formulare
            }
            Baum baum = seitenbaum(katalog, takt);
            nutzungPruefen(baum.blaetter, v.ungezaehlteStroeme(), takt);
            if (baum.fehler != null) {
                throw baum.fehler;
            }
            zaehlungPruefen(baum);
            masse(baum.blaetter, takt);
            kreisPruefen(baum.blaetter, takt);
            PdfZahlen z = new PdfZahlen(takt);
            int[] anmerkungen = zaehlen(katalog, baum.blaetter, z);
            List<int[]> zeichen = new ZeichenDurchgang(new Fuehrung(v.ungezaehlteStroeme(), takt,
                    new PdfBudget(takt, maxGlyphen, maxZeichen))).lies(baum.blaetter);
            List<Seite> text = new TextDurchgang(baum.blaetter, new Fuehrung(v.ungezaehlteStroeme(), takt,
                    new PdfBudget(takt, maxGlyphen, maxZeichen))).lies(doc);
            List<Seite> seiten = new ArrayList<>();
            for (int i = 0; i < text.size(); i++) {
                seiten.add(text.get(i).mit(zeichen.get(i), anmerkungen[i]));
            }
            return new Inhalt(seiten, z.links, z.kommentare, z.felder, z.ausgefuellt, z.anhaenge, z.ebenen,
                    javaScript, z.lesezeichen);
        } catch (Abbruch a) {
            throw a.ablehnung();
        } catch (IOException e) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
    }

    /** Laedt streng aus Bytes mit reiner Speicher-Zwischenablage (D-16, V-1, V-5). */
    private static PDDocument laden(byte[] b) throws IOException {
        return new PDFParser(new RandomAccessReadBuffer(b), "", null, null, IOUtils.createMemoryOnlyStreamCache())
                .parse(false);
    }

    // ------------------------------------------------------------------------------------------ 6a: flacher Gang

    /** Selbstverweis M-7 (N-2.3, G-81); liefert, ob ein Woerterbuch {@code /S /JavaScript} oder {@code /JS} hat. */
    private static boolean flacherGang(COSDocument cos, PdfBudget.Takt takt) {
        boolean javaScript = false;
        List<COSObjectKey> schluessel = new ArrayList<>(cos.getXrefTable().keySet());
        for (COSObjectKey k : schluessel) {
            takt.schritt();
            COSBase wert = cos.getObjectFromPool(k).getObject();
            javaScript |= selbstverweisPruefen(wert, k.getNumber(), k.getGeneration());
        }
        return javaScript;
    }

    /** Sucht in den direkten Werten einen Verweis auf {@code nr gen} (M-7); meldet JavaScript-Woerterbuecher. */
    private static boolean selbstverweisPruefen(COSBase wert, long nr, int gen) {
        boolean javaScript = false;
        Deque<COSBase> offen = new ArrayDeque<>();
        if (wert != null) { // ein Objekt ohne Wert (zum Beispiel "null") hat keinen Verweis auf sich
            offen.push(wert);
        }
        while (!offen.isEmpty()) {
            COSBase c = offen.pop();
            if (c instanceof COSObject o) {
                COSObjectKey k = o.getKey();
                if (k != null && k.getNumber() == nr && k.getGeneration() == gen) {
                    throw ungueltig();
                }
            } else if (c instanceof COSDictionary d) {
                javaScript |= d.containsKey(COSName.JS) || JAVASCRIPT.equals(d.getDictionaryObject(COSName.S));
                for (Map.Entry<COSName, COSBase> e : d.entrySet()) {
                    offen.push(e.getValue());
                }
            } else if (c instanceof COSArray a) {
                for (COSBase e : a) {
                    offen.push(e);
                }
            }
        }
        return javaScript;
    }

    // ------------------------------------------------------------------------------------------ 8: Seitenbaum

    private static Baum seitenbaum(COSDictionary katalog, PdfBudget.Takt takt) {
        Baum baum = new Baum();
        try {
            COSBase w = katalog == null ? null : katalog.getDictionaryObject(COSName.PAGES);
            if (!(w instanceof COSDictionary wurzel)) {
                throw ungueltig();
            }
            baum.wurzel = wurzel;
            baumGang(baum, takt);
        } catch (Abbruch a) {
            baum.fehler = a;
        }
        return baum;
    }

    /** Ein Rahmen des iterativen Durchlaufs: die Kinder eines Knotens und die geerbten Werte. */
    private record Rahmen(COSDictionary knoten, COSArray kinder, int[] index, int tiefe, COSDictionary ressourcen,
            COSBase media, COSBase crop) { }

    private static void baumGang(Baum baum, PdfBudget.Takt takt) {
        Set<COSDictionary> besucht = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Rahmen> stapel = new ArrayDeque<>();
        betreten(baum, baum.wurzel, null, 0, null, null, null, besucht, stapel, takt);
        while (!stapel.isEmpty()) {
            Rahmen r = stapel.peek();
            if (r.index()[0] >= r.kinder().size()) {
                stapel.pop();
                continue;
            }
            COSBase kind = r.kinder().getObject(r.index()[0]++);
            if (!(kind instanceof COSDictionary k)) {
                throw ungueltig();
            }
            betreten(baum, k, r.knoten(), r.tiefe(), r.ressourcen(), r.media(), r.crop(), besucht, stapel, takt);
        }
    }

    /** S-2: {@code /Parent} (ersatzweise {@code /P}) nennt den Knoten, aus dessen {@code /Kids} das Kind kommt. */
    private static void elternPruefen(COSDictionary knoten, COSDictionary besitzer) {
        COSBase p = knoten.getDictionaryObject(COSName.PARENT);
        COSBase q = knoten.getDictionaryObject(COSName.P);
        boolean hatP = p != null && !(p instanceof COSNull);
        boolean hatQ = q != null && !(q instanceof COSNull);
        if (hatP && hatQ && p != q) {
            throw ungueltig();
        }
        COSBase eltern = hatP ? p : q;
        if (besitzer == null ? hatP || hatQ : eltern != besitzer) {
            throw ungueltig();
        }
    }

    private static void betreten(Baum baum, COSDictionary knoten, COSDictionary besitzer, int tiefeOben,
            COSDictionary erbRessourcen, COSBase erbMedia, COSBase erbCrop, Set<COSDictionary> besucht,
            Deque<Rahmen> stapel, PdfBudget.Takt takt) {
        takt.schritt();
        if (!besucht.add(knoten)) {
            throw ungueltig();
        }
        elternPruefen(knoten, besitzer);
        if (besucht.size() > PdfVorpruefung.MAX_OBJEKTE) { // Absicherung, nicht erreichbar (Vorpruefung, Selbstverweis)
            throw zuViel();
        }
        // S-1 (N-18): Ein /Resources, das kein Woerterbuch ist, liest die Bibliothek als leer; darum M-7.
        COSBase res = knoten.getDictionaryObject(COSName.RESOURCES);
        if (res == null ? knoten.containsKey(COSName.RESOURCES) : !(res instanceof COSDictionary)) {
            throw ungueltig();
        }
        COSDictionary ressourcen = res instanceof COSDictionary d ? d : erbRessourcen;
        COSBase media = vorhanden(knoten.getDictionaryObject(COSName.MEDIA_BOX), erbMedia);
        COSBase crop = vorhanden(knoten.getDictionaryObject(COSName.CROP_BOX), erbCrop);
        COSBase kinder = knoten.getDictionaryObject(COSName.KIDS);
        if (kinder instanceof COSArray a) {
            // S-1 (N-18): Die Bibliothek erbt ueber /Parent nur von einem Knoten mit /Type /Pages.
            if (tiefeOben + 1 > MAX_BAUMTIEFE || !COSName.PAGES.equals(knoten.getDictionaryObject(COSName.TYPE))) {
                throw ungueltig();
            }
            stapel.push(new Rahmen(knoten, a, new int[1], tiefeOben + 1, ressourcen, media, crop));
        } else if (knoten.containsKey(COSName.KIDS)) {
            throw ungueltig();
        } else {
            if (baum.blaetter.size() >= PdfDatei.MAX_SEITEN) {
                throw zuViel();
            }
            baum.blaetter.add(new Blatt(knoten, ressourcen, media, crop));
        }
    }

    private static COSBase vorhanden(COSBase eigen, COSBase geerbt) {
        return eigen == null || eigen instanceof COSNull ? geerbt : eigen;
    }

    /** {@code /Count} der Wurzel: eine Ganzzahl, gleich der eigenen Zaehlung (N-2.1, G-80). */
    private static void zaehlungPruefen(Baum baum) {
        COSBase c = baum.wurzel.getDictionaryObject(COSName.COUNT);
        if (!(c instanceof COSInteger i) || i.longValue() != baum.blaetter.size()) {
            throw ungueltig();
        }
    }

    /** Breite und Hoehe von MediaBox und CropBox jeder Seite hoechstens {@code MAX_SEITENKANTE} (N-2.2, G-79). */
    private static void masse(List<Blatt> blaetter, PdfBudget.Takt takt) {
        for (Blatt b : blaetter) {
            takt.schritt();
            kantePruefen(b.mediaBox());
            kantePruefen(b.cropBox());
        }
    }

    private static void kantePruefen(COSBase box) {
        if (box == null) {
            return;
        }
        if (!(box instanceof COSArray a) || a.size() != 4) {
            throw ungueltig();
        }
        double[] w = new double[4];
        for (int i = 0; i < 4; i++) {
            if (!(a.getObject(i) instanceof COSNumber n)) {
                throw ungueltig();
            }
            w[i] = n.floatValue();
        }
        if (!(Math.max(Math.abs(w[2] - w[0]), Math.abs(w[3] - w[1])) <= PdfDatei.MAX_SEITENKANTE)) {
            throw zuViel();
        }
    }

    // ------------------------------------------------------------------------------- 8: Kreis ueber Type3 und Muster

    /** Kreis ueber Type3-Schriften und Muster der Seitenressourcen ist M-7 (N-2.5, G-82). */
    private static void kreisPruefen(List<Blatt> blaetter, PdfBudget.Takt takt) {
        List<COSDictionary> starts = new ArrayList<>();
        blaetter.forEach(b -> starts.addAll(kanten(b.ressourcen())));
        PdfZahlen.kreisfrei(starts, n -> kanten(ressourcenVon(n)), takt);
    }

    private static COSDictionary ressourcenVon(COSDictionary knoten) {
        return knoten.getDictionaryObject(COSName.RESOURCES) instanceof COSDictionary d ? d : null;
    }

    /** Die Type3-Schriften und Muster eines Ressourcenwoerterbuchs. */
    private static List<COSDictionary> kanten(COSDictionary ressourcen) {
        List<COSDictionary> r = new ArrayList<>();
        if (ressourcen == null) {
            return r;
        }
        if (ressourcen.getDictionaryObject(COSName.FONT) instanceof COSDictionary schriften) {
            for (COSName n : schriften.keySet()) {
                if (schriften.getDictionaryObject(n) instanceof COSDictionary f
                        && COSName.TYPE3.getName().equals(f.getNameAsString(COSName.SUBTYPE))) {
                    r.add(f);
                }
            }
        }
        if (ressourcen.getDictionaryObject(COSName.EXT_G_STATE) instanceof COSDictionary zustaende) {
            for (COSName n : zustaende.keySet()) {
                COSDictionary f = zustandsSchrift(zustaende.getItem(n), Set.of());
                if (f != null && COSName.TYPE3.getName().equals(f.getNameAsString(COSName.SUBTYPE))) {
                    r.add(f);
                }
            }
        }
        if (ressourcen.getDictionaryObject(COSName.PATTERN) instanceof COSDictionary muster) {
            for (COSName n : muster.keySet()) {
                if (muster.getDictionaryObject(n) instanceof COSDictionary m) {
                    r.add(m);
                }
            }
        }
        return r;
    }

    // ------------------------------------------------------------------------- 6b: Beschriftung gegen Nutzung (N-17)

    /** Ein ungezaehlter Strom, den die Bibliothek entpacken wuerde, ist M-7 (N-17, G-86); zaehlt die Operanden. */
    private static void nutzungPruefen(List<Blatt> blaetter, Set<Long> schlecht, PdfBudget.Takt takt) {
        // kein frueher Ausstieg bei leerer Menge: die /UseCMap-Ketten sind auch ohne ungezaehlte Stroeme zu pruefen
        Set<COSBase> gesehen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<COSDictionary> offen = new ArrayDeque<>();
        PdfOperanden o = new PdfOperanden(takt);
        for (Blatt b : blaetter) {
            takt.schritt();
            inhaltPruefen(b.seite().getItem(COSName.CONTENTS), schlecht, o);
            if (b.ressourcen() != null) {
                offen.push(b.ressourcen());
            }
        }
        while (!offen.isEmpty()) {
            takt.schritt();
            COSDictionary res = offen.pop();
            if (!gesehen.add(res)) {
                continue;
            }
            formulareUndMuster(res, COSName.XOBJECT, true, schlecht, offen, o);
            formulareUndMuster(res, COSName.PATTERN, false, schlecht, offen, o);
            if (res.getDictionaryObject(COSName.FONT) instanceof COSDictionary schriften) {
                for (Map.Entry<COSName, COSBase> e : schriften.entrySet()) {
                    if (ziel(e.getValue(), schlecht).wert() instanceof COSDictionary f && gesehen.add(f)) {
                        schriftPruefen(f, schlecht, offen, o);
                    }
                }
            }
            // S-3: Der Operator gs baut die Schrift aus /ExtGState /Font [Schrift Groesse] auf und entpackt ihre Datei
            if (res.getDictionaryObject(COSName.EXT_G_STATE) instanceof COSDictionary zustaende) {
                for (Map.Entry<COSName, COSBase> e : zustaende.entrySet()) {
                    COSDictionary f = zustandsSchrift(e.getValue(), schlecht);
                    if (f != null && gesehen.add(f)) {
                        schriftPruefen(f, schlecht, offen, o);
                    }
                }
            }
        }
    }

    /** Die Schrift eines Grafikzustands ({@code /Font [Schrift Groesse]}) oder {@code null}. */
    private static COSDictionary zustandsSchrift(COSBase roh, Set<Long> schlecht) {
        if (ziel(roh, schlecht).wert() instanceof COSDictionary zustand
                && zustand.getDictionaryObject(COSName.FONT) instanceof COSArray feld && feld.size() > 0
                && ziel(feld.get(0), schlecht).wert() instanceof COSDictionary f) {
            return f;
        }
        return null;
    }

    /** Der Seiteninhalt (ein Strom oder eine Folge): nicht ungezaehlt, und die Operanden der Folge sind gezaehlt. */
    private static void inhaltPruefen(COSBase roh, Set<Long> schlecht, PdfOperanden o) {
        Ziel z = ziel(roh, schlecht);
        List<COSStream> folge = new ArrayList<>();
        if (z.wert() instanceof COSArray a) {
            for (COSBase e : a) {
                stromPruefen(e, schlecht);
                if (ziel(e, schlecht).wert() instanceof COSStream s) {
                    folge.add(s);
                }
            }
        } else if (z.wert() instanceof COSStream s) {
            if (z.ungezaehlt()) {
                throw ungueltig();
            }
            folge.add(s);
        }
        operanden(folge, o);
    }

    /** Zaehlt die Token einer Folge von Inhaltsstroemen vor dem Parsen der Bibliothek (M-10, {@link PdfOperanden}). */
    private static void operanden(List<COSStream> folge, PdfOperanden o) {
        if (folge.isEmpty() || folge.size() == 1 && !o.neu(folge.get(0))) {
            return;
        }
        byte[] puffer = new byte[8_192];
        for (COSStream s : folge) {
            try (RandomAccessRead r = s.createView()) {
                for (int n = r.read(puffer); n > 0; n = r.read(puffer)) {
                    o.fuettere(puffer, n);
                }
            } catch (IOException e) {
                throw ungueltig();
            }
            o.trenner();
        }
        o.pruefen();
    }

    /** Formular-XObjekte (nur Untertyp Form) oder Muster eines Ressourcenwoerterbuchs. */
    private static void formulareUndMuster(COSDictionary res, COSName art, boolean nurFormulare, Set<Long> schlecht,
            Deque<COSDictionary> offen, PdfOperanden o) {
        if (!(res.getDictionaryObject(art) instanceof COSDictionary eintraege)) {
            return;
        }
        for (Map.Entry<COSName, COSBase> e : eintraege.entrySet()) {
            Ziel z = ziel(e.getValue(), schlecht);
            if (!(z.wert() instanceof COSStream s)) {
                continue;
            }
            boolean betreten = !nurFormulare || COSName.FORM.getName().equals(s.getNameAsString(COSName.SUBTYPE));
            if (!betreten) {
                continue;
            }
            if (z.ungezaehlt()) {
                throw ungueltig();
            }
            if (nurFormulare) {
                operanden(List.of(s), o); // nur Formulare betreten die Durchgaenge, Muster nicht
            }
            if (s.getDictionaryObject(COSName.RESOURCES) instanceof COSDictionary r) {
                offen.push(r);
            }
        }
    }

    /** Die Strome einer Schrift: Zeichenzuordnungen, Schriftdateien, Zeichenprozeduren; Ressourcen von Type3. */
    private static void schriftPruefen(COSDictionary f, Set<Long> schlecht, Deque<COSDictionary> offen,
            PdfOperanden o) {
        cmapPruefen(f.getItem(COSName.TO_UNICODE), schlecht);
        cmapPruefen(f.getItem(COSName.ENCODING), schlecht);
        // S-2 (N-18): Bei Type0 ist ein vorhandenes /ToUnicode, das kein Strom ist, M-7 (die Bibliothek wuerde raten)
        if (COSName.TYPE0.getName().equals(f.getNameAsString(COSName.SUBTYPE))) {
            COSBase t = ziel(f.getItem(COSName.TO_UNICODE), schlecht).wert();
            if (t != null && !(t instanceof COSStream) && !(t instanceof COSNull)) {
                throw ungueltig();
            }
        }
        schriftDateienPruefen(f, schlecht);
        if (f.getDictionaryObject(COSName.DESCENDANT_FONTS) instanceof COSArray nachkommen) {
            for (COSBase n : nachkommen) {
                if (ziel(n, schlecht).wert() instanceof COSDictionary d) {
                    stromPruefen(d.getItem(COSName.CID_TO_GID_MAP), schlecht);
                    cmapPruefen(d.getItem(COSName.TO_UNICODE), schlecht);
                    schriftDateienPruefen(d, schlecht);
                }
            }
        }
        if (f.getDictionaryObject(COSName.CHAR_PROCS) instanceof COSDictionary prozeduren) {
            for (Map.Entry<COSName, COSBase> e : prozeduren.entrySet()) {
                stromPruefen(e.getValue(), schlecht);
                // S-3 (N-18, N-31 e): eine Zeichenprozedur mit eigenen /Resources ist M-7
                if (ziel(e.getValue(), schlecht).wert() instanceof COSStream s) {
                    if (s.containsKey(COSName.RESOURCES)) {
                        throw ungueltig();
                    }
                    operanden(List.of(s), o);
                }
            }
        }
        if (COSName.TYPE3.getName().equals(f.getNameAsString(COSName.SUBTYPE))
                && f.getDictionaryObject(COSName.RESOURCES) instanceof COSDictionary r) {
            offen.push(r);
        }
    }

    private static void schriftDateienPruefen(COSDictionary schrift, Set<Long> schlecht) {
        if (schrift.getDictionaryObject(COSName.FONT_DESC) instanceof COSDictionary beschreibung) {
            stromPruefen(beschreibung.getItem(COSName.FONT_FILE), schlecht);
            stromPruefen(beschreibung.getItem(COSName.FONT_FILE2), schlecht);
            stromPruefen(beschreibung.getItem(COSName.FONT_FILE3), schlecht);
        }
    }

    /** Zeichenzuordnung samt {@code /UseCMap}-Kette (N-26): ungezaehlt, Kreis oder zu lang ist M-7. */
    private static void cmapPruefen(COSBase roh, Set<Long> schlecht) {
        Set<COSBase> besucht = Collections.newSetFromMap(new IdentityHashMap<>());
        COSBase aktuell = roh;
        for (int glied = 0; aktuell != null; glied++) {
            Ziel z = ziel(aktuell, schlecht);
            if (!(z.wert() instanceof COSStream s)) {
                return;
            }
            if (z.ungezaehlt() || glied > MAX_CMAP_KETTE || !besucht.add(s)) {
                throw ungueltig();
            }
            aktuell = s.getItem(COSName.getPDFName("UseCMap"));
        }
    }

    /** Ist der Wert hinter {@code roh} ein ungezaehlter Strom, ist das M-7. */
    private static void stromPruefen(COSBase roh, Set<Long> schlecht) {
        if (roh == null) {
            return;
        }
        Ziel z = ziel(roh, schlecht);
        if (z.ungezaehlt() && z.wert() instanceof COSStream) {
            throw ungueltig();
        }
    }

    /** Folgt Verweisen (hoechstens 16) und merkt, ob ein Objekt auf dem Weg in der Menge der ungezaehlten steht. */
    private static Ziel ziel(COSBase roh, Set<Long> schlecht) {
        boolean schlechtes = false;
        COSBase c = roh;
        int n = 0;
        while (c instanceof COSObject o) {
            if (++n > MAX_VERWEISKETTE) {
                throw ungueltig();
            }
            COSObjectKey k = o.getKey();
            if (k != null && schlecht.contains(k.getNumber() << 16 | k.getGeneration())) {
                schlechtes = true;
            }
            c = o.getObject();
        }
        return new Ziel(c, schlechtes);
    }

    // ------------------------------------------------------------------------------------------ 9: Zaehlen (D-20)

    /** Ein Knoten eines iterativen Durchlaufs mit Tiefe und einem Merker (Feldbaum: geerbter Wert). */
    private record Knoten(COSDictionary d, int tiefe, boolean merker) { }

    /** Zaehlt Anmerkungen, Felder, Anhaenge, Ebenen und Lesezeichen (D-20); liefert die Anmerkungen je Seite. */
    private static int[] zaehlen(COSDictionary katalog, List<Blatt> blaetter, PdfZahlen z) {
        int[] jeSeite = new int[blaetter.size()];
        List<COSDictionary> widgets = new ArrayList<>();
        Set<COSDictionary> bekannt = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = 0; i < jeSeite.length; i++) {
            COSBase a = blaetter.get(i).seite().getDictionaryObject(COSName.ANNOTS);
            if (a == null || a instanceof COSNull) {
                continue;
            }
            if (!(a instanceof COSArray feld)) {
                throw ungueltig();
            }
            for (int j = 0; j < feld.size(); j++) {
                z.knoten();
                if (!(feld.getObject(j) instanceof COSDictionary an)) {
                    continue;
                }
                jeSeite[i]++;
                z.anmerkung(an.getNameAsString(COSName.SUBTYPE));
                if ("Widget".equals(an.getNameAsString(COSName.SUBTYPE))) {
                    widgets.add(an);
                }
            }
        }
        if (katalog == null) {
            return jeSeite;
        }
        if (katalog.getDictionaryObject(COSName.ACRO_FORM) instanceof COSDictionary form
                && form.getDictionaryObject(COSName.FIELDS) instanceof COSArray wurzeln) {
            z.durchlauf(kinder(wurzeln, 1, false, false), Knoten::tiefe, Knoten::d, k -> {
                boolean wert = k.merker() || nichtLeer(k.d().getDictionaryObject(COSName.V));
                bekannt.add(k.d());
                kinder(k.d().getDictionaryObject(COSName.KIDS), 0, false, false).forEach(w -> bekannt.add(w.d()));
                // ein Kind mit Namen ist ein Feld; ein Kind ohne Namen ist nur ein Widget
                List<Knoten> felder = kinder(k.d().getDictionaryObject(COSName.KIDS), k.tiefe() + 1, wert, true);
                if (felder.isEmpty()) {
                    z.felder++;
                    z.ausgefuellt += wert ? 1 : 0;
                }
                return felder;
            });
        }
        for (COSDictionary w : widgets) { // ein Widget, das zu keinem Feld des Baums gehoert, ist selbst ein Feld
            if (!bekannt.contains(w)) {
                z.felder++;
                z.ausgefuellt += nichtLeer(w.getDictionaryObject(COSName.V)) ? 1 : 0;
            }
        }
        if (katalog.getDictionaryObject(COSName.NAMES) instanceof COSDictionary namen
                && namen.getDictionaryObject(COSName.EMBEDDED_FILES) instanceof COSDictionary baum) {
            z.durchlauf(List.of(new Knoten(baum, 1, false)), Knoten::tiefe, Knoten::d, k -> {
                z.anhaenge += k.d().getDictionaryObject(COSName.NAMES) instanceof COSArray p ? p.size() / 2 : 0;
                return kinder(k.d().getDictionaryObject(COSName.KIDS), k.tiefe() + 1, false, false);
            });
        }
        if (katalog.getDictionaryObject(OC_EIGENSCHAFTEN) instanceof COSDictionary oc
                && oc.getDictionaryObject(COSName.OCGS) instanceof COSArray ebenen) {
            z.ebenen = ebenen.size();
        }
        if (katalog.getDictionaryObject(COSName.OUTLINES) instanceof COSDictionary gliederung
                && gliederung.getDictionaryObject(COSName.FIRST) instanceof COSDictionary erstes) {
            z.durchlauf(List.of(new Knoten(erstes, 1, false)), Knoten::tiefe, Knoten::d, k -> {
                z.lesezeichen++;
                List<Knoten> weiter = new ArrayList<>();
                for (COSName n : List.of(COSName.NEXT, COSName.FIRST)) { // Geschwister gleiche Tiefe, Kind eine tiefer
                    if (k.d().getDictionaryObject(n) instanceof COSDictionary c) {
                        weiter.add(new Knoten(c, n == COSName.NEXT ? k.tiefe() : k.tiefe() + 1, false));
                    }
                }
                return weiter;
            });
        }
        return jeSeite;
    }

    /** Die Woerterbuecher eines Feldes als Knoten der Tiefe {@code tiefe}; mit {@code nurMitName} nur solche mit /T. */
    private static List<Knoten> kinder(COSBase feld, int tiefe, boolean merker, boolean nurMitName) {
        List<Knoten> r = new ArrayList<>();
        if (feld instanceof COSArray a) {
            for (int i = 0; i < a.size(); i++) {
                if (a.getObject(i) instanceof COSDictionary d && (!nurMitName || d.containsKey(COSName.T))) {
                    r.add(new Knoten(d, tiefe, merker));
                }
            }
        }
        return r;
    }

    /** Ob ein Feldwert {@code /V} vorhanden und nicht leer ist (D-20). */
    private static boolean nichtLeer(COSBase v) {
        return v != null && !(v instanceof COSNull) && !(v instanceof COSString s && s.getBytes().length == 0)
                && !(v instanceof COSName n && n.getName().isEmpty()) && !(v instanceof COSArray a && a.size() == 0);
    }

    // ------------------------------------------------------------------ Ressourcen und Formulare (N-4, N-17, N-31)

    /** Die selbst gefuehrten Ressourcen und der Formular-Stapel eines Durchgangs (N-31). */
    private static final class Fuehrung {
        final Set<Long> schlecht;
        final PdfBudget.Takt takt;
        final PdfBudget budget;
        final Deque<COSDictionary> ressourcen = new ArrayDeque<>();
        final Deque<COSStream> offeneFormulare = new ArrayDeque<>();

        Fuehrung(Set<Long> schlecht, PdfBudget.Takt takt, PdfBudget budget) {
            this.schlecht = schlecht;
            this.takt = takt;
            this.budget = budget;
        }

        /** Beginnt eine Seite: ihre Ressourcen sind die einzigen, der Formular-Stapel ist leer. */
        void seite(Blatt b) {
            ressourcen.clear();
            ressourcen.push(b.ressourcen() == null ? new COSDictionary() : b.ressourcen());
            offeneFormulare.clear();
            budget.stapelLeeren();
        }
    }

    /** Das ersetzte {@code Do} beider Durchgaenge (D-16, N-4, N-17): nur Formulare, ein Bild nur an den Haken. */
    private static final class Aufruf extends OperatorProcessor {

        private final Fuehrung f;
        private final Runnable bildHaken;

        Aufruf(PDFStreamEngine engine, Fuehrung f, Runnable bildHaken) {
            super(engine);
            this.f = f;
            this.bildHaken = bildHaken;
        }

        @Override
        public String getName() {
            return "Do";
        }

        @Override
        public void process(Operator operator, List<COSBase> operanden) throws IOException {
            f.takt.schritt();
            if (operanden.isEmpty() || !(operanden.get(0) instanceof COSName name)
                    || !(f.ressourcen.peek().getDictionaryObject(COSName.XOBJECT) instanceof COSDictionary objekte)) {
                return;
            }
            Ziel z = ziel(objekte.getItem(name), f.schlecht);
            if (!(z.wert() instanceof COSStream strom)) {
                return;
            }
            String art = strom.getNameAsString(COSName.SUBTYPE);
            if (!COSName.FORM.getName().equals(art)) {
                if (bildHaken != null && COSName.IMAGE.getName().equals(art)) {
                    bildHaken.run(); // ein Bild (oder nichts) wird nie betreten
                }
                return;
            }
            if (z.ungezaehlt()) {
                throw ungueltig();
            }
            if (f.offeneFormulare.size() >= MAX_FORMULARTIEFE || f.offeneFormulare.stream().anyMatch(o -> o == strom)) {
                throw ungueltig();
            }
            f.budget.formularaufruf();
            COSBase eigene = strom.getDictionaryObject(COSName.RESOURCES);
            if (eigene == null ? strom.containsKey(COSName.RESOURCES) : !(eigene instanceof COSDictionary)) {
                throw ungueltig(); // die Bibliothek nimmt dann leere Ressourcen (N-18)
            }
            f.offeneFormulare.push(strom);
            f.ressourcen.push(eigene instanceof COSDictionary d ? d : f.ressourcen.peek());
            long stapel = f.budget.stapelBeginnen();
            try {
                getContext().showForm(new PDFormXObject(strom));
            } finally {
                f.budget.stapelBeenden(stapel);
                f.ressourcen.pop();
                f.offeneFormulare.pop();
            }
        }
    }

    /** Ein ersetztes Operatorwort mit Haken; mit {@code echt} folgt danach der Operator der Bibliothek. */
    private static final class Haken extends OperatorProcessor {

        private final String name;
        private final BiConsumer<Operator, List<COSBase>> haken;
        private final OperatorProcessor echt;

        Haken(PDFStreamEngine engine, String name, BiConsumer<Operator, List<COSBase>> haken) {
            this(engine, name, haken, null);
        }

        Haken(PDFStreamEngine engine, String name, BiConsumer<Operator, List<COSBase>> haken, OperatorProcessor echt) {
            super(engine);
            this.name = name;
            this.haken = haken;
            this.echt = echt;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public void process(Operator operator, List<COSBase> operanden) throws IOException {
            haken.accept(operator, operanden);
            if (echt != null) {
                echt.process(operator, operanden);
            }
        }
    }

    /** {@code q} und {@code Q} beider Durchgaenge zaehlen die Tiefe, bevor die Bibliothek den Zustand kopiert. */
    private static void stapel(PDFStreamEngine e, Fuehrung f) {
        e.addOperator(new Haken(e, "q", (o, a) -> f.budget.qAuf(), new Save(e)));
        e.addOperator(new Haken(e, "Q", (o, a) -> f.budget.qZu(), new Restore(e)));
    }

    // ------------------------------------------------------------------------------------ 10: Zeichen-Durchgang

    /**
     * Der Zeichen-Durchgang (D-16, D-19): Stromengine mit Positivliste der Operatoren; zaehlt je Seite Vorgaenge,
     * Bilder und Bildflaechen ohne ein Bild zu bauen; die Textoperatoren zaehlen nur eine untere Schranke der Glyphen.
     */
    private static final class ZeichenDurchgang extends PDFStreamEngine {

        private static final List<String> MALEN = List.of("m", "l", "c", "v", "y", "h", "re", "S", "s", "f", "F", "f*",
                "B", "B*", "b", "b*", "n", "W", "W*", "sh");

        private final Fuehrung f;
        private int vorgaenge;
        private int bilder;
        private int grosse;
        private double flaeche;
        private double summe;

        ZeichenDurchgang(Fuehrung f) {
            super();
            this.f = f;
            addOperator(new Concatenate(this));
            stapel(this, f);
            for (String n : MALEN) {
                addOperator(new Haken(this, n, (o, a) -> vorgaenge++));
            }
            for (String n : List.of("Tj", "TJ", "'", "\"")) {
                addOperator(new Haken(this, n, (o, a) -> {
                    vorgaenge++;
                    f.budget.glyphen(glyphenAus(a));
                }));
            }
            addOperator(new Haken(this, "BI", (o, a) -> bild()));
            addOperator(new Aufruf(this, f, this::bild));
        }

        /** Eine untere Schranke der Glyphen der Zeichenfolgen unter den Operanden (vier Bytes je Code). */
        private static long glyphenAus(List<? extends COSBase> operanden) {
            long n = 0;
            for (COSBase o : operanden) {
                if (o instanceof COSString s) {
                    n += (s.getBytes().length + 3) / 4;
                } else if (o instanceof COSArray a) {
                    n += glyphenAus(a.toList());
                }
            }
            return n;
        }

        /** Ein Bildaufruf: gezaehlt, mit der Flaeche aus der Lage (G-76: nicht am Rand beschnitten). */
        private void bild() {
            vorgaenge++;
            bilder++;
            Matrix m = getGraphicsState().getCurrentTransformationMatrix();
            double a = Math.abs((double) m.getValue(0, 0) * m.getValue(1, 1) - (double) m.getValue(0, 1)
                    * m.getValue(1, 0));
            summe = Math.min(flaeche, summe + a);
            grosse = summe * 2 >= flaeche ? 1 : 0; // die Flaechen je Seite werden aufsummiert, hoechstens die Seite
        }

        @Override
        protected void processOperator(Operator operator, List<COSBase> operanden) throws IOException {
            f.takt.schritt();
            super.processOperator(operator, operanden);
        }

        /** Liest alle Seiten der Reihe nach; je Blatt: Zeichenvorgaenge, Bilder, grosse Bilder. */
        List<int[]> lies(List<Blatt> blaetter) throws IOException {
            List<int[]> r = new ArrayList<>();
            for (Blatt b : blaetter) {
                f.takt.schritt();
                PDPage seite = new PDPage(b.seite());
                flaeche = (double) seite.getCropBox().getWidth() * seite.getCropBox().getHeight();
                vorgaenge = 0;
                bilder = 0;
                grosse = 0;
                summe = 0;
                f.seite(b);
                processPage(seite);
                r.add(new int[] {vorgaenge, bilder, grosse});
            }
            return r;
        }
    }

    // ------------------------------------------------------------------------------------------ 10: Text-Durchgang

    /**
     * Der Text-Durchgang (D-16, D-18, D-19): ein Text-Extraktor mit Trennern {@code \n} oder leer (N-7), ersetztem
     * {@code Do}, uebersprungenen Farboperatoren und Haken an Glyphen (N-5, N-6) und Seiten (V-9). Eine Seite, die der
     * eigene Seitenbaum nicht kennt, ist M-7 (N-35).
     */
    private static final class TextDurchgang extends PDFTextStripper {

        private static final Seite LEERE_SEITE = new Seite("", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

        private final List<Blatt> liste;
        private final Map<COSDictionary, Blatt> blaetter = new IdentityHashMap<>();
        private final Fuehrung f;
        private final Map<COSDictionary, Seite> fertig = new IdentityHashMap<>();
        private final Map<COSStream, CMap> zuordnungen = new IdentityHashMap<>();
        private final PdfGlyphen.Zaehler glyphen = new PdfGlyphen.Zaehler();

        TextDurchgang(List<Blatt> liste, Fuehrung f) {
            super();
            this.liste = liste;
            this.f = f;
            for (Blatt b : liste) {
                blaetter.put(b.seite(), b);
            }
            setSortByPosition(true);
            setLineSeparator("\n");
            setPageStart("");
            setPageEnd("\n");
            setParagraphStart("");
            setParagraphEnd("");
            setArticleStart("");
            setArticleEnd("");
            setShouldSeparateByBeads(false);
            addOperator(new Aufruf(this, f, null));
            stapel(this, f);
            for (String n : List.of("CS", "cs", "SC", "SCN", "sc", "scn", "G", "g", "RG", "rg", "K", "k")) {
                addOperator(new Haken(this, n, (o, a) -> { }));
            }
        }

        /** Liest alle Seiten und liefert je Blatt des Seitenbaums das Ergebnis (Seiten ohne Inhalt: leer). */
        List<Seite> lies(PDDocument doc) throws IOException {
            writeText(doc, f.budget.schreiber());
            List<Seite> r = new ArrayList<>();
            for (Blatt b : liste) {
                Seite s = fertig.get(b.seite());
                r.add(s == null ? LEERE_SEITE : s);
            }
            return r;
        }

        @Override
        protected void processOperator(Operator operator, List<COSBase> operanden) throws IOException {
            f.takt.schritt();
            super.processOperator(operator, operanden);
        }

        @Override
        protected void startPage(PDPage seite) throws IOException {
            super.startPage(seite);
            f.takt.schritt();
            Blatt b = blaetter.get(seite.getCOSObject());
            if (b == null) {
                throw ungueltig();
            }
            f.seite(b);
            f.budget.seiteBeginnen();
            glyphen.zuruecksetzen();
        }

        @Override
        protected void endPage(PDPage seite) throws IOException {
            super.endPage(seite);
            String text = f.budget.roh();
            PdfBereinigung.Ergebnis e = PdfBereinigung.seite(text);
            f.budget.seiteBeenden(e.text().length());
            fertig.put(seite.getCOSObject(), new Seite(e.text(), glyphen.lesbar(), glyphen.unlesbar(),
                    glyphen.glyphen(), PdfGlyphen.trennstrichZeilen(text), glyphen.aufgeloest() + e.aufgeloest(),
                    e.entfernt(), PdfGlyphen.wagenruecklaeufe(text), 0, 0, 0, 0));
        }

        /**
         * Der Glyphen-Haken (D-19, N-5, N-6): Eine Glyphe ohne gueltige Zuordnung wird gezaehlt, nicht weitergegeben
         * (nie als Rohcode); jede Glyphe zaehlt zuerst gegen die Glyphengrenze (N-32).
         */
        @Override
        protected void showGlyph(Matrix matrix, PDFont schrift, int code, Vector verschiebung) throws IOException {
            f.budget.glyphe();
            if (glyphen.glyphe(zuordnung(schrift, code, schrift.toUnicode(code)))) {
                super.showGlyph(matrix, schrift, code, verschiebung);
            }
        }

        /**
         * Type0 mit {@code /ToUnicode}: fehlt der Code in der Zuordnung, ist die Glyphe unlesbar (N-5); Type0 ohne
         * {@code /ToUnicode} mit {@code Identity-H} oder {@code -V} ist geraten und unlesbar (N-34, G-91).
         */
        private String zuordnung(PDFont schrift, int code, String u) {
            if (!(schrift instanceof PDType0Font)) {
                return u;
            }
            COSDictionary beschreibung = schrift.getCOSObject();
            if (beschreibung.getDictionaryObject(COSName.TO_UNICODE) == null
                    && beschreibung.getDictionaryObject(COSName.ENCODING) instanceof COSName kodierung
                    && (kodierung == COSName.IDENTITY_H || kodierung == COSName.IDENTITY_V)) {
                return null;
            }
            if (u == null || u.isEmpty()
                    || !(beschreibung.getDictionaryObject(COSName.TO_UNICODE) instanceof COSStream strom)) {
                return u;
            }
            if (!zuordnungen.containsKey(strom)) {
                CMap gelesen;
                try (RandomAccessRead r = strom.createView()) {
                    gelesen = new CMapParser().parse(r);
                } catch (IOException e) {
                    gelesen = null; // nicht lesbar: im Zweifel ist jede Glyphe unlesbar
                }
                zuordnungen.put(strom, gelesen);
            }
            CMap karte = zuordnungen.get(strom);
            return karte == null || karte.toUnicode(code) == null ? null : u;
        }

        /** Die Ressourcen der Zeichenprozedur einer Type3-Schrift (oder die bisherigen, wenn sie keine hat). */
        @Override
        protected void processType3Stream(PDType3CharProc prozedur, Matrix matrix) throws IOException {
            if (prozedur.getCOSObject().containsKey(COSName.RESOURCES)) {
                throw ungueltig(); // zweite Sicherung zu S-3 (die statische Pruefung lehnt schon ab)
            }
            COSBase r = prozedur.getFont().getCOSObject().getDictionaryObject(COSName.RESOURCES);
            f.ressourcen.push(r instanceof COSDictionary d ? d : f.ressourcen.peek());
            long stapel = f.budget.stapelBeginnen();
            try {
                super.processType3Stream(prozedur, matrix);
            } finally {
                f.budget.stapelBeenden(stapel);
                f.ressourcen.pop();
            }
        }

        /** Die offenen markierten Inhalte legt die Bibliothek auf einen Stapel; die Tiefe ist begrenzt. */
        @Override
        public void beginMarkedContentSequence(COSName tag, COSDictionary eigenschaften) {
            f.budget.markiertAuf();
            super.beginMarkedContentSequence(tag, eigenschaften);
        }

        @Override
        public void endMarkedContentSequence() {
            f.budget.markiertZu();
            super.endMarkedContentSequence();
        }
    }

    // ------------------------------------------------------------------------------------------ Schriftzuordnung

    /** Die eigene Schriftzuordnung (D-23, N-8): immer die mitgelieferte Liberation Sans, nie eine Systemschrift. */
    private static final class Schriftzuordnung implements FontMapper {

        private static final String ERSATZ = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";

        private TrueTypeFont ersatz;

        private synchronized TrueTypeFont ersatz() {
            if (ersatz == null) {
                try (InputStream in = FontMapper.class.getResourceAsStream(ERSATZ)) {
                    if (in == null) {
                        throw new IllegalStateException("Ersatzschrift fehlt");
                    }
                    ersatz = new TTFParser().parse(new RandomAccessReadBuffer(in));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            return ersatz;
        }

        @Override
        public FontMapping<TrueTypeFont> getTrueTypeFont(String baseFont, PDFontDescriptor fontDescriptor) {
            return new FontMapping<>(ersatz(), true);
        }

        @Override
        public FontMapping<FontBoxFont> getFontBoxFont(String baseFont, PDFontDescriptor fontDescriptor) {
            return new FontMapping<>(ersatz(), true);
        }

        @Override
        public CIDFontMapping getCIDFont(String baseFont, PDFontDescriptor fontDescriptor,
                PDCIDSystemInfo cidSystemInfo) {
            return new CIDFontMapping(null, ersatz(), true);
        }
    }
}
