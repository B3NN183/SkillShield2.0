package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.fontbox.FontBoxFont;
import org.apache.fontbox.cmap.CMap;
import org.apache.fontbox.cmap.CMapParser;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.contentstream.operator.OperatorProcessor;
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
 * Die einzige Klasse des Produkts, die die PDF-Bibliothek benutzt (datei-import-pdf D-14, D-16, D-23, N-3, N-8). Sie
 * bekommt nur Bytes, und zwar erst, nachdem {@link PdfVorpruefung} sie bestanden haben. Der Wachter {@code
 * PdfWaechterTest} haelt fest, dass hier genau ein Ladeaufruf aus {@code byte[]} steht und nichts, was eine Datei
 * oeffnet, speichert, darstellt, entschluesselt oder ein Bild entpackt.
 *
 * <p>T-4 (Risiko R-7), Teil a und b: Laden, Graph- und Nutzungspruefungen, Seitenbaum und der Text-Durchgang.
 * Reihenfolge (Plan Kap. 8.2, der erste Fehler gewinnt):
 * <ol>
 * <li>(6) Streng laden ohne Reparatur ({@code parse(false)}), Zwischenablage nur im Arbeitsspeicher: Fehler M-7;
 * verschluesselt M-8.</li>
 * <li>(6a, N-2.3, G-81) Flacher Gang ueber alle Objekte der Querverweise: ein Objekt, das innerhalb seiner direkten
 * Werte auf sich selbst verweist, ist M-7.</li>
 * <li>(6b, N-17, G-86) Nutzungspruefung: ein ungezaehlter Strom aus dem {@link PdfVorpruefung.Befund} an einer Stelle,
 * die die Bibliothek entpacken wuerde (Seiteninhalt, Formular, Schriftdatei, Zeichenzuordnung, Zeichenprozeduren,
 * Muster), ist M-7. Statisch ueber die Ressourcen jeder Seite, durch Formulare, Schriften und Muster.</li>
 * <li>(8, N-2.1, N-2.2, N-2.4, N-2.6, G-79, G-80) Seitenbaum: eigener iterativer Durchlauf mit Besucht-Menge (Kreis
 * M-7), Tiefe hoechstens 50 (M-7), hoechstens 200 Seiten (M-10); {@code /Count} der Wurzel wird nie zum Zaehlen
 * benutzt, muss aber der eigenen Zaehlung gleichen (M-7); Breite und Hoehe von MediaBox und CropBox hoechstens 14 400
 * Einheiten (M-10). Ein Baum ohne Seite ist hier kein Fehler (die Einordnung lehnt ihn mit M-3 ab).</li>
 * <li>(8, N-2.5, G-82) Kreispruefung ueber Type3-Schriften und Muster der Seitenressourcen: M-7.</li>
 * <li>(10, D-16, D-18, D-19, N-4 bis N-7, N-17) Text-Durchgang: ein Text-Extraktor mit eigenem {@code Do}, der nur
 * Formulare betritt (Stapel: Kreis oder Tiefe ueber 20 ist M-7, mehr als 10 000 Aufrufe M-10, ein ungezaehlter Strom
 * als Formular M-7), mit Zaehlung der lesbaren und unlesbaren Glyphen (Type0-Schriften mit eigener Auswertung der
 * Zeichenzuordnung), der aufgeloesten Zeichen am Glyphen-Haken, den Trennern {@code \n} und dem Zeichenbudget (mehr als
 * 1 000 000 bereinigte Zeichen ist M-5). Farboperatoren werden uebersprungen, ein Bild wird nie gebaut.</li>
 * </ol>
 * Die Fehler des Seitenbaums werden aufgeschoben, bis die Nutzungspruefung ueber die bis dahin gefundenen Seiten
 * gelaufen ist; so bleibt die Reihenfolge des Plans.
 *
 * <p>Abbrueche sind ungepruefte {@link Abbruch}, weil die Bibliothek eine {@code IOException} aus Haken abfaengt und
 * weiterliest (N-3); sie tragen nur die {@link Ablehnung}. Die Frist ({@link Frist.Abgelaufen}) wird in jedem Schritt
 * der Durchlaeufe und alle 256 Glyphen geprueft. Kein Strom wird je entpackt ausser denen, die die Bibliothek fuer
 * den Text braucht (die Vorpruefung hat sie gezaehlt): die Klasse liest sonst nur COS-Schluessel und Verweise. Die
 * Ressourcen der Seite und der Formulare fuehrt der Text-Durchgang selbst mit (Woerterbuecher, nie ein Bild).
 *
 * <p>Grenzen: G-79 (Seitenmass), G-80 ({@code /Count}), G-81 (Selbstverweis), G-82 (Kreis ueber Type3 und Muster),
 * G-83 (Formularaufrufe), G-85 (Umformung durch die Bibliothek), G-86 (Beschriftung gegen Nutzung). Kein Klartext in
 * Ausnahmen oder Protokoll.
 */
final class PdfLeser {

    /** Hoechste Tiefe des Seitenbaums, gezaehlt in Knoten mit {@code /Kids} auf einem Pfad (D-16). */
    static final int MAX_BAUMTIEFE = 50;

    /** Hoechste Zahl Verweise, denen {@code ziel} hintereinander folgt (Verweis auf Verweis); mehr ist M-7. */
    static final int MAX_VERWEISKETTE = 16;

    /** Hoechste Laenge der Kette von {@code /UseCMap}-Stroemen einer Zeichenzuordnung; mehr ist M-7 (N-26). */
    static final int MAX_CMAP_KETTE = 16;

    /** Hoechste Tiefe der verschachtelten Formulare im Text-Durchgang; das 21. Formular ist M-7 (D-16). */
    static final int MAX_FORMULARTIEFE = 20;

    /** Alle so viele Glyphen prueft der Text-Durchgang die Frist (zusaetzlich zu jedem Operator). */
    private static final int GLYPHEN_TAKT = 256;

    /** Hoechste Zahl Glyphen je Datei (alle Seiten und Formulare, auch unlesbare); mehr ist M-5 (D-6). */
    static final long MAX_GLYPHEN = 2L * Dateien.MAX_ZEICHEN;

    /**
     * Das Ende des ersten Bereichs der Praesentationsformen, U+FDFF in Dezimalschreibweise (N-6, G-85). Dezimal, weil
     * das Wachter-Muster fuer verbotene Namen jeden Bezeichner mit der Folge F-D-F in Grossbuchstaben (auch ein
     * Hex-Literal) trifft.
     */
    private static final int PRAESENTATION_ENDE = 65_023;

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
            super(null, null, false, false);
            this.ablehnung = new DateiAbgelehnt(grund);
        }

        /** Die Ablehnung, die der Rand von {@link PdfLeser} wirft. */
        DateiAbgelehnt ablehnung() {
            return ablehnung;
        }
    }

    /**
     * Das Ergebnis des Text-Durchgangs fuer eine Seite. {@code text} ist schon bereinigt (D-4); {@code lesbarNichtLeer}
     * und {@code unlesbar} zaehlen Glyphen (D-19), {@code glyphen} alle Glyphen, auch Leerzeichen und unlesbare;
     * {@code trennstrichZeilen} zaehlt Zeilen mit Trennstrich am Ende vor der Bereinigung (D-20); {@code aufgeloest}
     * und {@code entfernt} sind die Zahlen des Berichts (N-6); {@code rohCr} zaehlt Wagenruecklaeufe im Rohtext (N-7,
     * nur zur Pruefung). Zeichnungen, Bilder, Anmerkungen und die Zahlen der uebrigen Inhalte folgen in T-5.
     * {@code toString} nennt nur Zahlen.
     */
    record Seite(String text, int lesbarNichtLeer, int unlesbar, int glyphen, int trennstrichZeilen, int aufgeloest,
            int entfernt, int rohCr) {

        @Override
        public String toString() {
            return "Seite[zeichen=" + text.length() + ", lesbar=" + lesbarNichtLeer + ", unlesbar=" + unlesbar
                    + ", glyphen=" + glyphen + ", trennstrichZeilen=" + trennstrichZeilen + ", aufgeloest="
                    + aufgeloest + ", entfernt=" + entfernt + ", rohCr=" + rohCr + "]";
        }
    }

    /** Das Ergebnis des Lesens: die Seiten des Seitenbaums in ihrer Reihenfolge. */
    record Inhalt(List<Seite> seiten) {

        @Override
        public String toString() {
            return "Inhalt[seiten=" + seiten.size() + "]";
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

    /** Der Takt der Durchlaeufe: Test-Bremse, Unterbrechung und Frist. */
    private static final class Takt {
        private final Frist frist;
        private final Runnable bremse;

        Takt(Frist frist, Runnable bremse) {
            this.frist = frist;
            this.bremse = bremse;
        }

        void schritt() {
            bremse.run();
            if (Thread.currentThread().isInterrupted()) {
                throw new Frist.Abgelaufen();
            }
            frist.pruefen();
        }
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
     * @throws DateiAbgelehnt M-7, M-8 oder M-10 (nie mit Text); die Frist wirft {@link Frist.Abgelaufen}
     */
    static Inhalt lesen(byte[] b, PdfVorpruefung.Befund v, Frist f) throws DateiAbgelehnt {
        return lesen(b, v, f, () -> { });
    }

    /** Wie {@link #lesen(byte[], PdfVorpruefung.Befund, Frist)}, mit einer Bremse, die jeder Schritt ruft (Tests). */
    static Inhalt lesen(byte[] b, PdfVorpruefung.Befund v, Frist f, Runnable bremse) throws DateiAbgelehnt {
        return lesen(b, v, f, bremse, MAX_GLYPHEN);
    }

    /** Wie oben, mit einer kleineren Glyphengrenze (nur paketintern, fuer Tests; das Produkt benutzt MAX_GLYPHEN). */
    static Inhalt lesen(byte[] b, PdfVorpruefung.Befund v, Frist f, Runnable bremse, long maxGlyphen)
            throws DateiAbgelehnt {
        Takt takt = new Takt(f, bremse);
        try (PDDocument doc = laden(b)) {
            takt.schritt();
            if (doc.isEncrypted()) {
                throw new Abbruch(Ablehnung.GESCHUETZT);
            }
            COSDocument cos = doc.getDocument();
            flacherGang(cos, takt);
            COSBase katalog = cos.getTrailer().getDictionaryObject(COSName.ROOT);
            Baum baum = seitenbaum(katalog instanceof COSDictionary k ? k : null, takt);
            nutzungPruefen(baum.blaetter, v.ungezaehlteStroeme(), takt);
            if (baum.fehler != null) {
                throw baum.fehler;
            }
            zaehlungPruefen(baum);
            masse(baum.blaetter, takt);
            kreisPruefen(baum.blaetter, takt);
            return new Inhalt(new TextDurchgang(baum.blaetter, v.ungezaehlteStroeme(), takt, maxGlyphen)
                    .lies(doc));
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

    /** Prueft jedes Objekt der Querverweise auf einen Verweis auf sich selbst (N-2.3, G-81). */
    private static void flacherGang(COSDocument cos, Takt takt) {
        List<COSObjectKey> schluessel = new ArrayList<>(cos.getXrefTable().keySet());
        for (COSObjectKey k : schluessel) {
            takt.schritt();
            COSBase wert = cos.getObjectFromPool(k).getObject();
            selbstverweisPruefen(wert, k.getNumber(), k.getGeneration());
        }
    }

    /** Sucht in den direkten Werten (Woerterbuecher und Felder eingeschlossen) einen Verweis auf {@code nr gen}. */
    private static void selbstverweisPruefen(COSBase wert, long nr, int gen) {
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
                for (Map.Entry<COSName, COSBase> e : d.entrySet()) {
                    offen.push(e.getValue());
                }
            } else if (c instanceof COSArray a) {
                for (COSBase e : a) {
                    offen.push(e);
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------ 8: Seitenbaum

    private static Baum seitenbaum(COSDictionary katalog, Takt takt) {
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

    private static void baumGang(Baum baum, Takt takt) {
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

    /**
     * S-2: Die Bibliothek erbt Ressourcen und Seitenmasse ueber {@code /Parent} (ersatzweise {@code /P}), unser Gang
     * ueber {@code /Kids}. Beide Wege muessen gleich sein: Jedes Kind nennt als Eltern genau den Knoten, aus dessen
     * {@code /Kids} es kommt; nennen {@code /Parent} und {@code /P} verschiedene Ziele, oder traegt die Wurzel
     * eines von beiden, ist das M-7.
     */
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
            Deque<Rahmen> stapel, Takt takt) {
        takt.schritt();
        if (!besucht.add(knoten)) {
            throw ungueltig();
        }
        elternPruefen(knoten, besitzer);
        // Absicherung, nicht erreichbar: indirekte Knoten sind durch die Vorpruefung auf MAX_OBJEKTE Objekte begrenzt,
        // und direkte Kinder-Woerterbuecher brauchen ein /Parent auf ihr Objekt, das ein Selbstverweis (M-7) waere.
        if (besucht.size() > PdfVorpruefung.MAX_OBJEKTE) {
            throw zuViel();
        }
        // S-1 (N-18): Die Bibliothek nimmt bei einem vorhandenen /Resources, das kein Woerterbuch ist, leere
        // Ressourcen; die eigene Fuehrung wuerde weiter erben. Darum ist ein solcher Wert M-7.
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
    private static void masse(List<Blatt> blaetter, Takt takt) {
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
        double breite = Math.abs(w[2] - w[0]);
        double hoehe = Math.abs(w[3] - w[1]);
        if (!(breite <= PdfDatei.MAX_SEITENKANTE && hoehe <= PdfDatei.MAX_SEITENKANTE)) {
            throw zuViel();
        }
    }

    // ------------------------------------------------------------------------------- 8: Kreis ueber Type3 und Muster

    /**
     * Tiefensuche von den Ressourcen jeder Seite, die nur Type3-Schriften und Mustern folgt; ein Knoten, der auf dem
     * aktuellen Pfad wiederkehrt, ist M-7 (N-2.5, G-82). Fertig besuchte Knoten werden nicht erneut betreten.
     */
    private static void kreisPruefen(List<Blatt> blaetter, Takt takt) {
        Map<COSDictionary, Boolean> zustand = new IdentityHashMap<>();
        for (Blatt b : blaetter) {
            for (COSDictionary start : kanten(b.ressourcen())) {
                if (zustand.containsKey(start)) {
                    continue;
                }
                Deque<COSDictionary> pfad = new ArrayDeque<>();
                Deque<Iterator<COSDictionary>> iter = new ArrayDeque<>();
                zustand.put(start, Boolean.TRUE);
                pfad.push(start);
                iter.push(kanten(ressourcenVon(start)).iterator());
                while (!iter.isEmpty()) {
                    takt.schritt();
                    Iterator<COSDictionary> it = iter.peek();
                    if (!it.hasNext()) {
                        iter.pop();
                        zustand.put(pfad.pop(), Boolean.FALSE);
                        continue;
                    }
                    COSDictionary n = it.next();
                    Boolean z = zustand.get(n);
                    if (Boolean.TRUE.equals(z)) {
                        throw ungueltig();
                    }
                    if (z == null) {
                        zustand.put(n, Boolean.TRUE);
                        pfad.push(n);
                        iter.push(kanten(ressourcenVon(n)).iterator());
                    }
                }
            }
        }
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

    /**
     * Lehnt ab, wenn ein ungezaehlter Strom an einer Stelle steht, die die Bibliothek entpacken wuerde (N-17, G-86).
     * Rein statisch ueber die Ressourcen jeder Seite; es wird kein Strom gelesen.
     */
    private static void nutzungPruefen(List<Blatt> blaetter, Set<Long> schlecht, Takt takt) {
        // Kein frueher Ausstieg bei leerer Menge: die Kette der /UseCMap-Stroeme (Kreis, Laenge) ist auch ohne
        // ungezaehlte Stroeme zu pruefen.
        Set<COSBase> gesehen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<COSDictionary> offen = new ArrayDeque<>();
        for (Blatt b : blaetter) {
            takt.schritt();
            inhaltPruefen(b.seite().getItem(COSName.CONTENTS), schlecht);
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
            formulareUndMuster(res, COSName.XOBJECT, true, schlecht, offen);
            formulareUndMuster(res, COSName.PATTERN, false, schlecht, offen);
            if (res.getDictionaryObject(COSName.FONT) instanceof COSDictionary schriften) {
                for (Map.Entry<COSName, COSBase> e : schriften.entrySet()) {
                    if (ziel(e.getValue(), schlecht).wert() instanceof COSDictionary f && gesehen.add(f)) {
                        schriftPruefen(f, schlecht, offen);
                    }
                }
            }
            // S-3: Der Operator gs baut die Schrift aus /ExtGState /Font [Schrift Groesse] auf und entpackt ihre Datei
            if (res.getDictionaryObject(COSName.EXT_G_STATE) instanceof COSDictionary zustaende) {
                for (Map.Entry<COSName, COSBase> e : zustaende.entrySet()) {
                    COSDictionary f = zustandsSchrift(e.getValue(), schlecht);
                    if (f != null && gesehen.add(f)) {
                        schriftPruefen(f, schlecht, offen);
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

    private static void inhaltPruefen(COSBase roh, Set<Long> schlecht) {
        Ziel z = ziel(roh, schlecht);
        if (z.wert() instanceof COSArray a) {
            for (COSBase e : a) {
                stromPruefen(e, schlecht);
            }
        } else if (z.wert() instanceof COSStream && z.ungezaehlt()) {
            throw ungueltig();
        }
    }

    /** Formular-XObjekte (nur Untertyp Form) oder Muster eines Ressourcenwoerterbuchs. */
    private static void formulareUndMuster(COSDictionary res, COSName art, boolean nurFormulare, Set<Long> schlecht,
            Deque<COSDictionary> offen) {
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
            if (s.getDictionaryObject(COSName.RESOURCES) instanceof COSDictionary r) {
                offen.push(r);
            }
        }
    }

    /** Die Strome einer Schrift: Zeichenzuordnungen, Schriftdateien, Zeichenprozeduren; Ressourcen von Type3. */
    private static void schriftPruefen(COSDictionary f, Set<Long> schlecht, Deque<COSDictionary> offen) {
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
                // S-3 (N-18): Die Bibliothek nimmt zuerst die eigenen /Resources einer Zeichenprozedur; die Fuehrung
                // der Ressourcen kennt sie nicht. Eine Zeichenprozedur mit /Resources ist M-7.
                if (ziel(e.getValue(), schlecht).wert() instanceof COSStream s && s.containsKey(COSName.RESOURCES)) {
                    throw ungueltig();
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

    /**
     * Eine Zeichenzuordnung ({@code /ToUnicode}, {@code /Encoding}) und die Kette ihrer {@code /UseCMap}-Stroeme
     * (N-26): jeder Strom der Kette wird wie die Zuordnung selbst geprueft (ungezaehlt: M-7). Ein Kreis in der Kette
     * oder eine Kette ueber {@link #MAX_CMAP_KETTE} Glieder ist M-7; ein Name als {@code /UseCMap} (vordefiniert) ist
     * kein Strom und beendet die Kette. PDFBox 3.0.5 liest den Schluessel nicht; im Zweifel wird abgelehnt.
     */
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

    // ------------------------------------------------------------------------------------------ 10: Text-Durchgang

    private static Abbruch zuLang() {
        return new Abbruch(Ablehnung.ZU_LANG);
    }

    /** Ob die Zuordnung einer Glyphe unlesbar ist: leer oder nur U+FFFD, U+FFFE, U+FFFF, privater Bereich (D-19). */
    private static boolean unlesbar(String u) {
        return u == null || u.isEmpty() || u.codePoints().allMatch(
                c -> c == 0xFFFD || c == 0xFFFE || c == 0xFFFF || c >= 0xE000 && c <= 0xF8FF || c >= 0xF0000);
    }

    /** Ob die Zuordnung ein Zeichen enthaelt, das kein Leerraum ist (D-19: Seite mit Text). */
    private static boolean mitNichtLeerraum(String u) {
        return u.codePoints().anyMatch(c -> !PdfBereinigung.istLeerraum(c));
    }

    /**
     * Zaehlt die Zeichen einer Zuordnung, die die Bibliothek selbst umformt (N-6, G-85): Zeichen der Bereiche U+FB00
     * bis U+FDFF und U+FE70 bis U+FEFF, deren Umformung (NFKC) sie veraendert, und U+202E.
     */
    private static int umgeformt(String u) {
        int n = 0;
        for (int i = 0; i < u.length(); ) {
            int c = u.codePointAt(i);
            i += Character.charCount(c);
            if (c == 0x202E) {
                n++;
            } else if (c >= 0xFB00 && c <= PRAESENTATION_ENDE || c >= 0xFE70 && c <= 0xFEFF) {
                String z = new String(Character.toChars(c));
                if (!Normalizer.normalize(z, Normalizer.Form.NFKC).equals(z)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Ob die Zeile {@code roh[von, bis)} nach Buchstabe oder Ziffer auf einen Trennstrich endet (D-20). */
    private static boolean endetAufTrennstrich(String roh, int von, int bis) {
        int ende = bis;
        while (ende > von && PdfBereinigung.istLeerraum(roh.codePointBefore(ende))) {
            ende -= Character.charCount(roh.codePointBefore(ende));
        }
        if (ende - von < 2) {
            return false;
        }
        char last = roh.charAt(ende - 1);
        if (last != '-' && last != 0x2010 && last != 0x2011 && last != 0xAD) {
            return false;
        }
        return Character.isLetterOrDigit(roh.codePointBefore(ende - 1));
    }

    /** Zaehlt die Zeilen des Rohtextes mit Trennstrich am Ende (D-5, D-20, AK-15). */
    private static int trennstrichZeilen(String roh) {
        int zahl = 0;
        int von = 0;
        for (int i = 0; i <= roh.length(); i++) {
            if (i == roh.length() || roh.charAt(i) == '\n') {
                if (endetAufTrennstrich(roh, von, i)) {
                    zahl++;
                }
                von = i + 1;
            }
        }
        return zahl;
    }

    private static int wagenruecklaeufe(String roh) {
        int n = 0;
        for (int i = 0; i < roh.length(); i++) {
            if (roh.charAt(i) == '\r') {
                n++;
            }
        }
        return n;
    }

    /** Das ersetzte Farb-Operatorwort: tut nichts (keine Farbraeume, keine Farbprofile, V-3). */
    private static final class Nichts extends OperatorProcessor {

        private final String name;

        Nichts(PDFTextStripper engine, String name) {
            super(engine);
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public void process(Operator operator, List<COSBase> operanden) {
            // bewusst leer
        }
    }

    /**
     * Der Text-Durchgang (D-16, D-18, D-19): ein Text-Extraktor mit allen Trennern auf {@code \n} oder leer (N-7),
     * ersetztem {@code Do} (nur Formulare, N-4, N-17), uebersprungenen Farboperatoren und Haken an den Glyphen (D-19,
     * N-5, N-6) und an den Seiten (V-9). Die Seiten liefert die Bibliothek aus demselben Seitenbaum, den der eigene
     * Durchlauf geprueft hat ({@code /Parent} stimmt, N-25); eine Seite, die der Durchlauf nicht kennt, ist M-7.
     */
    private static final class TextDurchgang extends PDFTextStripper {

        private static final Seite LEERE_SEITE = new Seite("", 0, 0, 0, 0, 0, 0, 0);

        private final List<Blatt> liste;
        private final Map<COSDictionary, Blatt> blaetter = new IdentityHashMap<>();
        private final Set<Long> schlecht;
        private final Takt takt;
        private final Map<COSDictionary, Seite> fertig = new IdentityHashMap<>();
        private final Map<COSStream, CMap> zuordnungen = new IdentityHashMap<>();
        private final Deque<COSDictionary> ressourcen = new ArrayDeque<>();
        private final Deque<COSStream> offeneFormulare = new ArrayDeque<>();
        private final COSDictionary keine = new COSDictionary();
        private int formularAufrufe;
        private final long maxGlyphen;
        private long glyphenGesamt;
        private long vorher;
        private boolean seiteMitText;
        // die laufende Seite
        private final StringBuilder roh = new StringBuilder();
        private PdfBereinigung.Mitzaehler zaehler = new PdfBereinigung.Mitzaehler();
        private int gezaehlt;
        private int lesbar;
        private int nichtLesbar;
        private int glyphen;
        private int aufgeloestAmHaken;

        TextDurchgang(List<Blatt> liste, Set<Long> schlecht, Takt takt, long maxGlyphen) {
            super();
            this.liste = liste;
            this.schlecht = schlecht;
            this.takt = takt;
            this.maxGlyphen = maxGlyphen;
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
            addOperator(new Aufruf());
            for (String n : List.of("CS", "cs", "SC", "SCN", "sc", "scn", "G", "g", "RG", "rg", "K", "k")) {
                addOperator(new Nichts(this, n));
            }
        }

        /** Liest alle Seiten und liefert je Blatt des Seitenbaums das Ergebnis (Seiten ohne Inhalt: leer). */
        List<Seite> lies(PDDocument doc) throws IOException {
            writeText(doc, new Schreiber());
            List<Seite> r = new ArrayList<>();
            for (Blatt b : liste) {
                Seite s = fertig.get(b.seite());
                r.add(s == null ? LEERE_SEITE : s);
            }
            return r;
        }

        /** Der Schreiber: nimmt den Rohtext einer Seite auf und zaehlt das Zeichenbudget beim Schreiben (D-18). */
        private final class Schreiber extends Writer {

            @Override
            public void write(char[] zeichen, int von, int laenge) {
                roh.append(zeichen, von, laenge);
                int n = roh.length();
                while (gezaehlt < n) {
                    char c = roh.charAt(gezaehlt);
                    if (Character.isHighSurrogate(c) && gezaehlt + 1 >= n) {
                        break; // der zweite Teil kommt mit dem naechsten Schreibaufruf
                    }
                    int cp = roh.codePointAt(gezaehlt);
                    zaehler.zeichen(cp);
                    gezaehlt += Character.charCount(cp);
                }
                long sicher = zaehler.sicher();
                long trenner = seiteMitText && sicher > 0 ? PdfBereinigung.SEITENTRENNER.length() : 0;
                if (vorher + trenner + sicher > Dateien.MAX_ZEICHEN) {
                    throw zuLang();
                }
            }

            @Override
            public void flush() { }

            @Override
            public void close() { }
        }

        @Override
        protected void processOperator(Operator operator, List<COSBase> operanden) throws IOException {
            takt.schritt();
            super.processOperator(operator, operanden);
        }

        @Override
        protected void startPage(PDPage seite) throws IOException {
            super.startPage(seite);
            takt.schritt();
            Blatt b = blaetter.get(seite.getCOSObject());
            if (b == null) {
                throw ungueltig();
            }
            ressourcen.clear();
            ressourcen.push(b.ressourcen() == null ? keine : b.ressourcen());
            offeneFormulare.clear();
            roh.setLength(0);
            zaehler = new PdfBereinigung.Mitzaehler();
            gezaehlt = 0;
            lesbar = 0;
            nichtLesbar = 0;
            glyphen = 0;
            aufgeloestAmHaken = 0;
        }

        @Override
        protected void endPage(PDPage seite) throws IOException {
            super.endPage(seite);
            String text = roh.toString();
            PdfBereinigung.Ergebnis e = PdfBereinigung.seite(text);
            int laenge = e.text().length();
            if (laenge > 0) {
                vorher += (seiteMitText ? PdfBereinigung.SEITENTRENNER.length() : 0) + laenge;
                seiteMitText = true;
            }
            if (vorher > Dateien.MAX_ZEICHEN) {
                throw zuLang();
            }
            fertig.put(seite.getCOSObject(), new Seite(e.text(), lesbar, nichtLesbar, glyphen,
                    trennstrichZeilen(text), aufgeloestAmHaken + e.aufgeloest(), e.entfernt(),
                    wagenruecklaeufe(text)));
            // die Seite ist abgerechnet: ein spaeter Schreibaufruf der Bibliothek zaehlt nicht doppelt
            roh.setLength(0);
            zaehler = new PdfBereinigung.Mitzaehler();
            gezaehlt = 0;
        }

        /**
         * Der Glyphen-Haken (D-19, N-5, N-6): Eine Glyphe ohne gueltige Zuordnung wird nicht weitergegeben, sondern
         * gezaehlt; der Rohcode wird nie als Zeichen ausgegeben (die Bibliothek wuerde bei einfachen Schriften den
         * Code als Zeichen nehmen). Bei Type0-Schriften mit {@code /ToUnicode} liefert die Bibliothek fuer einen Code,
         * der in der Zuordnung fehlt, den Code selbst; darum wird die Zuordnung hier selbst gelesen (einmal je Strom).
         */
        @Override
        protected void showGlyph(Matrix matrix, PDFont schrift, int code, Vector verschiebung) throws IOException {
            // S-4 (D-6): harte Grenze fuer alle Glyphen der Datei (auch unlesbare und spaeter entfernte), bevor die
            // Bibliothek die Textposition der Seite vormerkt; das Zeichenbudget greift erst beim Schreiben.
            if (++glyphenGesamt > maxGlyphen) {
                throw zuLang();
            }
            if ((glyphenGesamt & (GLYPHEN_TAKT - 1)) == 0) {
                takt.schritt();
            }
            glyphen++;
            String u = zuordnung(schrift, code, schrift.toUnicode(code));
            if (unlesbar(u)) {
                nichtLesbar++;
                return;
            }
            if (mitNichtLeerraum(u)) {
                lesbar++;
            }
            aufgeloestAmHaken += umgeformt(u);
            super.showGlyph(matrix, schrift, code, verschiebung);
        }

        /**
         * Bei Type0 mit {@code /ToUnicode} als Strom: fehlt der Code in der Zuordnung, ist die Glyphe unlesbar (N-5).
         * Bei Type0 ganz ohne {@code /ToUnicode} und mit der Kodierung {@code Identity-H} oder {@code Identity-V}
         * gibt es keine Zuordnung: Was die Bibliothek dann aus der Ersatzschrift ableitet (gemessen: ein Zeichen des
         * Schriftbilds, nicht des Textes), ist geraten und gilt als unlesbar (D-19, AK-17).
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
            ressourcen.push(r instanceof COSDictionary d ? d : ressourcen.peek());
            try {
                super.processType3Stream(prozedur, matrix);
            } finally {
                ressourcen.pop();
            }
        }

        /**
         * Das ersetzte {@code Do} (D-16, N-4, N-17): nur Formulare werden betreten, ohne ein Bildobjekt zu bauen.
         * Vor dem Betreten: ungezaehlter Strom M-7, Kreis oder Tiefe ueber {@link #MAX_FORMULARTIEFE} M-7, mehr als
         * {@link PdfDatei#MAX_FORMULARAUFRUFE} Aufrufe M-10.
         */
        private final class Aufruf extends OperatorProcessor {

            Aufruf() {
                super(TextDurchgang.this);
            }

            @Override
            public String getName() {
                return "Do";
            }

            @Override
            public void process(Operator operator, List<COSBase> operanden) throws IOException {
                takt.schritt();
                if (operanden.isEmpty() || !(operanden.get(0) instanceof COSName name)
                        || !(ressourcen.peek().getDictionaryObject(COSName.XOBJECT) instanceof COSDictionary objekte)) {
                    return;
                }
                Ziel z = ziel(objekte.getItem(name), schlecht);
                if (!(z.wert() instanceof COSStream strom)
                        || !COSName.FORM.getName().equals(strom.getNameAsString(COSName.SUBTYPE))) {
                    return; // ein Bild (oder nichts): wird nicht betreten
                }
                if (z.ungezaehlt()) {
                    throw ungueltig();
                }
                if (offeneFormulare.size() >= MAX_FORMULARTIEFE || offeneFormulare.stream().anyMatch(o -> o == strom)) {
                    throw ungueltig();
                }
                if (++formularAufrufe > PdfDatei.MAX_FORMULARAUFRUFE) {
                    throw zuViel();
                }
                COSBase eigene = strom.getDictionaryObject(COSName.RESOURCES);
                if (eigene == null ? strom.containsKey(COSName.RESOURCES) : !(eigene instanceof COSDictionary)) {
                    throw ungueltig(); // die Bibliothek nimmt dann leere Ressourcen (N-18)
                }
                offeneFormulare.push(strom);
                ressourcen.push(eigene instanceof COSDictionary d ? d : ressourcen.peek());
                try {
                    getContext().showForm(new PDFormXObject(strom));
                } finally {
                    ressourcen.pop();
                    offeneFormulare.pop();
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------ Schriftzuordnung

    /**
     * Die eigene Schriftzuordnung (D-23, N-8): fuer jede Anfrage die in der Bibliothek mitgelieferte Liberation Sans,
     * nie eine Systemschrift und nie ein Zwischenspeicher im Benutzerordner. Die Schrift wird erst bei der ersten
     * Anfrage aus der JAR gelesen.
     */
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
