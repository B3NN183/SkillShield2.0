package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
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
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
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
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdfparser.PDFParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.CIDFontMapping;
import org.apache.pdfbox.pdmodel.font.FontMapper;
import org.apache.pdfbox.pdmodel.font.FontMapping;
import org.apache.pdfbox.pdmodel.font.FontMappers;
import org.apache.pdfbox.pdmodel.font.PDCIDSystemInfo;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;

/**
 * Die einzige Klasse des Produkts, die die PDF-Bibliothek benutzt (datei-import-pdf D-14, D-16, D-23, N-3, N-8). Sie
 * bekommt nur Bytes, und zwar erst, nachdem {@link PdfVorpruefung} sie bestanden haben. Der Wachter {@code
 * PdfWaechterTest} haelt fest, dass hier genau ein Ladeaufruf aus {@code byte[]} steht und nichts, was eine Datei
 * oeffnet, speichert, darstellt, entschluesselt oder ein Bild entpackt.
 *
 * <p>Teil a von T-4 (Risiko R-7): Laden, Graph- und Nutzungspruefungen und Seitenbaum. Reihenfolge (Plan Kap. 8.2, der
 * erste Fehler gewinnt):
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
 * </ol>
 * Die Fehler des Seitenbaums werden aufgeschoben, bis die Nutzungspruefung ueber die bis dahin gefundenen Seiten
 * gelaufen ist; so bleibt die Reihenfolge des Plans.
 *
 * <p>Abbrueche sind ungepruefte {@link Abbruch}, weil die Bibliothek eine {@code IOException} aus Haken abfaengt und
 * weiterliest (N-3); sie tragen nur die {@link Ablehnung}. Die Frist ({@link Frist.Abgelaufen}) wird in jedem Schritt
 * der Durchlaeufe geprueft. Kein Strom wird je entpackt: die Klasse liest nur COS-Schluessel und Verweise.
 *
 * <p>Grenzen: G-79 (Seitenmass), G-80 ({@code /Count}), G-81 (Selbstverweis), G-82 (Kreis ueber Type3 und Muster),
 * G-86 (Beschriftung gegen Nutzung). Kein Klartext in Ausnahmen oder Protokoll.
 */
final class PdfLeser {

    /** Hoechste Tiefe des Seitenbaums, gezaehlt in Knoten mit {@code /Kids} auf einem Pfad (D-16). */
    static final int MAX_BAUMTIEFE = 50;

    /** Hoechste Zahl Verweise, denen {@code ziel} hintereinander folgt (Verweis auf Verweis); mehr ist M-7. */
    static final int MAX_VERWEISKETTE = 16;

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

    /** Das Ergebnis von Teil a: die Zahl der Seiten (Teil b ergaenzt Text und Zaehlungen). */
    record Inhalt(int seiten) { }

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
            return new Inhalt(baum.blaetter.size());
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
        offen.push(wert);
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
        COSBase res = knoten.getDictionaryObject(COSName.RESOURCES);
        COSDictionary ressourcen = res instanceof COSDictionary d ? d : erbRessourcen;
        COSBase media = vorhanden(knoten.getDictionaryObject(COSName.MEDIA_BOX), erbMedia);
        COSBase crop = vorhanden(knoten.getDictionaryObject(COSName.CROP_BOX), erbCrop);
        COSBase kinder = knoten.getDictionaryObject(COSName.KIDS);
        if (kinder instanceof COSArray a) {
            if (tiefeOben + 1 > MAX_BAUMTIEFE) {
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
     * oder eine Kette ueber {@link #MAX_VERWEISKETTE} Glieder ist M-7; ein Name als {@code /UseCMap} (vordefiniert) ist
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
            if (z.ungezaehlt() || glied > MAX_VERWEISKETTE || !besucht.add(s)) {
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
