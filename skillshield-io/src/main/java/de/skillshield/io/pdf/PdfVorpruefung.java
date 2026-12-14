package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
import de.skillshield.io.pdf.PdfLexer.Wert;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Die Vorpruefung einer PDF-Datei ohne Bibliothek (datei-import-pdf D-14, D-15, N-9). Sie laeuft vor jedem Aufruf der
 * Bibliothek und lehnt ab, was die Bibliothek nicht sicher lesen koennte. Reihenfolge (Plan Kap. 8.2, der erste Fehler
 * gewinnt):
 * <ol>
 * <li>Kopf an Byte 0 ({@code %PDF-1.0} bis {@code %PDF-1.7}, {@code %PDF-2.0}, Zeilenende): sonst M-7 (G-72).</li>
 * <li>Ende: letztes {@code %%EOF}, danach nur Leerraum, davor {@code startxref} mit einer Zahl: sonst M-7.</li>
 * <li>Verschluesselung zuerst (N-9): alle Trailer und Querverweisstrom-Woerterbuecher entlang {@code startxref},
 * {@code /Prev} und {@code /XRefStm} (Kreis: M-7); ein Schluessel {@code Encrypt} (nach Aufloesen von {@code #xx}) ist
 * M-8, bevor ein Strom entpackt wird.</li>
 * <li>Gang ueber die oberste Ebene, linear: nur Leerraum, Kommentare, Objekte (mit Strom), {@code xref}-Abschnitte im
 * strengen 20-Byte-Format, {@code startxref}; alles andere ist M-7 (Mischdateien). Je Strom: Laenge (M-7), externe
 * Verweise {@code /F}, {@code /FFilter}, {@code /FDecodeParms} (M-13), {@code Crypt} (M-8), Filterregel (G-71: nur
 * kein Filter oder einzelnes {@code FlateDecode}; {@code /DP} und {@code /DecodeParms} ohne Flate sind M-7, weil die
 * Bibliothek sie anders liest; Bild- und Anhangsstroeme werden nie entpackt und nie gezaehlt),
 * Entpacken mit hartem Zaehler (M-10 bei mehr als 16 MiB je Strom und 32 MiB gesamt). Objekt- und Querverweisstroeme
 * werden behalten und geprueft.</li>
 * <li>Querverweise: jeder benutzte Eintrag zeigt genau auf den Anfang eines gesehenen Objekts mit derselben Nummer
 * und liegt unter {@code /Size}, Typ-2-Eintraege auf einen gesehenen Objektstrom mit gueltigem Index, jede
 * Abschnittsstelle auf einen gesehenen Abschnitt (jeder Abschnitt wird nur einmal gelesen); die verwiesene Laenge
 * eines Stroms ist eine Ganzzahl und stimmt (M-7). Zuletzt {@code /Size} ueber der Grenze (M-10); dass {@code /Size}
 * eine Ganzzahl ist, wird als Voraussetzung schon beim Lesen der Kette verlangt.</li>
 * </ol>
 * Beschriftung gegen Nutzung (N-17, G-86): Ob ein Strom als Bild oder Anhang gilt, entscheidet sein eigenes
 * Woerterbuch. Ein Inhalts-, Formular- oder Schriftstrom, der so beschriftet ist, wird hier weder entpackt noch
 * gezaehlt; die Bibliothek wuerde ihn spaeter ohne diese Grenze entpacken. Darum liefert {@link #pruefen} den
 * {@link Befund} mit der Menge dieser ungezaehlten Stroeme, und {@code PdfLeser} lehnt sie an allen Stellen ab, an
 * denen die Bibliothek entpackt. Objekt- und Querverweisstroeme werden unabhaengig von jeder Beschriftung entpackt und
 * gezaehlt; tragen sie eine Bild- oder Anhangsbeschriftung, ist das M-7.
 * <p>
 * Grenzen: Objekte hoechstens 100 000 (M-10), Lexer-Tiefe hoechstens 100 (M-7). Die Frist wird in jeder Schleife
 * kooperativ geprueft ({@link Frist}). Kein regulaerer Ausdruck, keine Bibliothek, kein Text in Ausnahmen. Grenzen
 * G-71 (Filter), G-72 (Direktheit von Filter, Subtype, Type), G-73 (alte Dateiaufbauten werden abgelehnt).
 */
final class PdfVorpruefung {

    /** Hoechste Zahl entpackter Bytes je Strom (D-15.6). */
    static final int MAX_STROM = 16_777_216;
    /** Hoechste Zahl entpackter Bytes aller Stroeme einer Datei. */
    static final int MAX_STROEME = 33_554_432;
    /** Hoechste Zahl Objekte, {@code /Size} und Eintraege eines Objektstroms. */
    static final int MAX_OBJEKTE = 100_000;
    /** Hoechste Verschachtelung im Lexer. */
    static final int MAX_TIEFE = 100;

    /**
     * Schutzgrenze fuer gelesene Tabelleneintraege (beide Durchgaenge zusammen); der Plan nennt sie nicht, sie
     * begrenzt nur die Arbeit. Die Eintraege der Querverweisstroeme zaehlt {@code stromEintraegeGesamt} gegen
     * {@link #MAX_OBJEKTE} (N-18 d).
     */
    private static final long MAX_EINTRAEGE = 20L * MAX_OBJEKTE;
    private static final byte[] ENDSTREAM = "endstream".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] STARTXREF = "startxref".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] EOF = "%%EOF".getBytes(StandardCharsets.US_ASCII);
    private static final Set<String> BILDFILTER = Set.of("DCTDecode", "DCT", "JPXDecode", "JBIG2Decode",
            "CCITTFaxDecode", "CCF");
    private static final Set<String> FLATE = Set.of("FlateDecode", "Fl");
    /** Wirksame Stelle eines freien Objekts. */
    private static final long FREI = -1L;
    /** Wirksame Stelle eines Objekts in einem Objektstrom (kein Versatz in der Datei). */
    private static final long IM_STROM = -2L;

    /** Ein Abschnitt der Querverweise: Tabelle (mit Eintraegen) oder Strom (nur das Woerterbuch). */
    private static final class Abschnitt {
        final int pos;
        final boolean strom;
        final Wert dict;
        final long[] eintraege;
        final int n;

        Abschnitt(int pos, boolean strom, Wert dict, long[] eintraege, int n) {
            this.pos = pos;
            this.strom = strom;
            this.dict = dict;
            this.eintraege = eintraege;
            this.n = n;
        }
    }

    private final byte[] b;
    private final Frist frist;
    private final long[] gesamt;
    private final int maxStrom;
    private int eofEnde;
    private long startxref;
    private int objektZahl;
    private long eintraegeGesamt;
    private long stromEintraegeGesamt;
    private final List<Abschnitt> kette = new ArrayList<>();
    private final Map<Integer, Long> objekte = new HashMap<>();
    private final Map<Integer, Long> ganzAn = new HashMap<>();
    private final Set<Integer> abschnittStarts = new HashSet<>();
    private final Map<Integer, byte[]> xrefDaten = new HashMap<>();
    /** Die gezaehlten Objektstroeme nach der Stelle (Versatz) ihres Objekts, mit den Nummern ihrer Objekte (S-1). */
    private final Map<Integer, int[]> objektstroeme = new HashMap<>();
    /** Die Typ-2-Eintraege der Querverweisstroeme {@code {Nummer, Strom, Index}}, geprueft nach dem Zusammenfuehren. */
    private final List<long[]> typ2 = new ArrayList<>();
    /** Wie oft eine Objektnummer im Gang vorkommt (mehrere Fassungen) und welche Nummern ungezaehlt sind (S-1). */
    private final Map<Long, Integer> nummernAnzahl = new HashMap<>();
    private final Set<Long> ungezaehltNummern = new HashSet<>();
    private final List<long[]> offeneLaengen = new ArrayList<>();
    /** Die ungezaehlten Stroeme (Bild, Anhang), Objektnummer mal 65 536 plus Generation (N-17). */
    private final Set<Long> ungezaehlt = new HashSet<>();

    private PdfVorpruefung(byte[] b, Frist frist, long[] gesamt, int maxStrom) {
        this.b = b;
        this.frist = frist;
        this.gesamt = gesamt;
        this.maxStrom = maxStrom;
    }

    /**
     * Das Ergebnis einer bestandenen Vorpruefung (N-17): die Menge der ungezaehlten Stroeme, also aller Bild- und
     * Anhangsstroeme, die nie entpackt und nie gezaehlt wurden. Jeder Eintrag ist {@code Objektnummer << 16 |
     * Generation}. Der Leser lehnt ab, wenn einer davon an einer Stelle steht, die die Bibliothek entpacken wuerde
     * (G-86). Der Befund traegt nur Zahlen.
     *
     * @param ungezaehlteStroeme Objektnummer und Generation der ungezaehlten Stroeme
     */
    record Befund(Set<Long> ungezaehlteStroeme) {

        Befund {
            ungezaehlteStroeme = Set.copyOf(ungezaehlteStroeme);
        }

        @Override
        public String toString() {
            return "Befund[ungezaehlteStroeme=" + ungezaehlteStroeme.size() + "]";
        }
    }

    /**
     * Prueft die Datei; liefert den {@link Befund}, wenn sie die Vorpruefung besteht.
     *
     * @throws DateiAbgelehnt M-7, M-8, M-10 oder M-13 (nie mit Text); die Frist wirft {@link Frist.Abgelaufen}
     */
    static Befund pruefen(byte[] b, Frist f) throws DateiAbgelehnt {
        return pruefen(b, f, new long[] {0, MAX_STROEME}, MAX_STROM);
    }

    /**
     * Wie {@link #pruefen(byte[], Frist)}, mit eigenem Zaehler und eigener Grenze je Strom (Tests): {@code gesamt[0]}
     * zaehlt die entpackten Bytes aller Stroeme, {@code gesamt[1]} ist ihre Grenze. Hat das Feld ein drittes Element,
     * zaehlt {@code gesamt[2]} die gelesenen Abschnitte der Querverweise (Test fuer S-4).
     */
    static Befund pruefen(byte[] b, Frist f, long[] gesamt, int maxStrom) throws DateiAbgelehnt {
        PdfVorpruefung p = new PdfVorpruefung(b, f, gesamt, maxStrom);
        p.lauf();
        return new Befund(p.ungezaehlt);
    }

    private static DateiAbgelehnt ungueltig() {
        return new DateiAbgelehnt(Ablehnung.UNGUELTIG);
    }

    private static DateiAbgelehnt zuViel() {
        return new DateiAbgelehnt(Ablehnung.ARCHIVGRENZEN);
    }

    private void lauf() throws DateiAbgelehnt {
        kopf();
        ende();
        kette();
        gang();
        doppelteUngezaehlte();
        Map<Integer, Long> effektiv = querverweise();
        laengen(effektiv);
        groessen();
    }

    // ------------------------------------------------------------------------------------------ Kopf und Ende

    private void kopf() throws DateiAbgelehnt {
        if (b.length < 9 || b[0] != '%' || b[1] != 'P' || b[2] != 'D' || b[3] != 'F' || b[4] != '-' || b[6] != '.') {
            throw ungueltig();
        }
        boolean v1 = b[5] == '1' && b[7] >= '0' && b[7] <= '7';
        boolean v2 = b[5] == '2' && b[7] == '0';
        if (!(v1 || v2) || (b[8] != '\n' && b[8] != '\r')) {
            throw ungueltig();
        }
    }

    private void ende() throws DateiAbgelehnt {
        int eof = -1;
        for (int i = b.length - EOF.length; i >= 0; i--) {
            if (beginntMit(EOF, i, b.length)) {
                eof = i;
                break;
            }
        }
        if (eof < 9) {
            throw ungueltig();
        }
        for (int i = eof + EOF.length; i < b.length; i++) {
            if (!PdfLexer.istLeerraum(b[i] & 0xFF)) {
                throw ungueltig();
            }
        }
        int p = eof - 1;
        while (p >= 0 && PdfLexer.istLeerraum(b[p] & 0xFF)) {
            p--;
        }
        int ziffernEnde = p;
        while (p >= 0 && PdfLexer.istZiffer(b[p] & 0xFF)) {
            p--;
        }
        int ziffern = ziffernEnde - p;
        if (ziffern < 1 || ziffern > 12 || p < 0 || !PdfLexer.istLeerraum(b[p] & 0xFF)) {
            throw ungueltig();
        }
        long wert = 0;
        for (int i = p + 1; i <= ziffernEnde; i++) {
            wert = wert * 10 + (b[i] - '0');
        }
        while (p >= 0 && PdfLexer.istLeerraum(b[p] & 0xFF)) {
            p--;
        }
        int anfang = p - STARTXREF.length + 1;
        if (anfang < 0 || !beginntMit(STARTXREF, anfang, b.length)) {
            throw ungueltig();
        }
        startxref = wert;
        eofEnde = eof + EOF.length;
    }

    private boolean beginntMit(byte[] muster, int pos, int grenze) {
        if (pos < 0 || pos + muster.length > grenze) {
            return false;
        }
        for (int i = 0; i < muster.length; i++) {
            if (b[pos + i] != muster[i]) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------ Kette und Trailer

    private void kette() throws DateiAbgelehnt {
        // Besucht wird die Stelle nach dem Leerraum: derselbe Abschnitt ueber zwei Versaetze ist ein Kreis (S-4), jeder
        // Abschnitt wird hoechstens einmal gelesen.
        Set<Integer> besucht = new HashSet<>();
        long naechster = startxref;
        while (naechster >= 0) {
            frist.pruefen();
            if (naechster >= eofEnde || !besucht.add(ohneLeerraum(naechster)) || kette.size() > MAX_OBJEKTE) {
                throw ungueltig();
            }
            Abschnitt a = abschnittLesen(naechster);
            kette.add(a);
            verschluesselungPruefen(a);
            sizeVorhanden(a);
            long stm = offsetWert(a.dict.get("XRefStm"));
            if (stm >= 0 && !a.strom) {
                if (!besucht.add(ohneLeerraum(stm))) {
                    throw ungueltig();
                }
                Abschnitt s = abschnittLesen(stm);
                if (!s.strom) {
                    throw ungueltig();
                }
                kette.add(s);
                verschluesselungPruefen(s);
                sizeVorhanden(s);
            }
            naechster = offsetWert(a.dict.get("Prev"));
        }
    }

    /** Die erste Stelle ab {@code off}, die kein Leerraum ist (bei Dateiende die Dateilaenge). */
    private int ohneLeerraum(long off) {
        int p = (int) off;
        while (p < eofEnde && PdfLexer.istLeerraum(b[p] & 0xFF)) {
            p++;
        }
        return p;
    }

    /** Voraussetzung der Auswertung: {@code /Size} ist eine Ganzzahl (die Obergrenze prueft {@link #groessen()}). */
    private static void sizeVorhanden(Abschnitt a) throws DateiAbgelehnt {
        Wert s = a.dict.get("Size");
        if (s == null || s.art != Wert.Art.GANZ || s.zahl < 0) {
            throw ungueltig();
        }
    }

    private long offsetWert(Wert w) throws DateiAbgelehnt {
        if (w == null) {
            return -1;
        }
        if (w.art != Wert.Art.GANZ || w.zahl < 0 || w.zahl >= eofEnde) {
            throw ungueltig();
        }
        return w.zahl;
    }

    private static void verschluesselungPruefen(Abschnitt a) throws DateiAbgelehnt {
        verschluesselungPruefen(a.dict);
    }

    private static void verschluesselungPruefen(Wert dict) throws DateiAbgelehnt {
        if (dict.get("Encrypt") != null) {
            throw new DateiAbgelehnt(Ablehnung.GESCHUETZT);
        }
    }

    private Abschnitt abschnittLesen(long off) throws DateiAbgelehnt {
        if (gesamt.length > 2) {
            gesamt[2]++;
        }
        PdfLexer lx = new PdfLexer(b, (int) off, eofEnde, MAX_TIEFE, frist);
        lx.nurLeerraum();
        int start = lx.pos();
        int c = lx.peek();
        if (PdfLexer.istZiffer(c)) {
            objektKopf(lx);
            Wert d = lx.wert(true);
            if (!d.istWoerterbuch() || d.get("Type") == null || !d.get("Type").istName("XRef")) {
                throw ungueltig();
            }
            return new Abschnitt(start, true, d, null, 0);
        }
        if (!"xref".equals(lx.schluesselwort())) {
            throw ungueltig();
        }
        return tabelle(lx, start);
    }

    /** Liest {@code n g obj}; gibt Nummer und Generation zurueck (Nummer 1 bis Integer-Hoechstwert). */
    private long[] objektKopf(PdfLexer lx) throws DateiAbgelehnt {
        long nr = lx.ganzzahl();
        trennstelle(lx);
        long gen = lx.ganzzahl();
        trennstelle(lx);
        if (!"obj".equals(lx.schluesselwort()) || nr < 1 || nr > Integer.MAX_VALUE || gen > 65_535) {
            throw ungueltig();
        }
        return new long[] {nr, gen};
    }

    private static void trennstelle(PdfLexer lx) throws DateiAbgelehnt {
        int vor = lx.pos();
        lx.nurLeerraum();
        if (lx.pos() == vor) {
            throw ungueltig();
        }
    }

    /** Liest eine Tabelle ab dem Wort nach {@code xref} bis einschliesslich des Trailer-Woerterbuchs. */
    private Abschnitt tabelle(PdfLexer lx, int start) throws DateiAbgelehnt {
        long[] eintraege = new long[64];
        int n = 0;
        while (true) {
            frist.pruefen();
            lx.nurLeerraum();
            int c = lx.peek();
            if (c < 0) {
                throw ungueltig();
            }
            if (!PdfLexer.istZiffer(c)) {
                if (!"trailer".equals(lx.schluesselwort())) {
                    throw ungueltig();
                }
                Wert t = lx.wert(true);
                if (!t.istWoerterbuch()) {
                    throw ungueltig();
                }
                return new Abschnitt(start, false, t, eintraege, n);
            }
            long erste = lx.ganzzahl();
            trennstelle(lx);
            long anzahl = lx.ganzzahl();
            if (anzahl > MAX_OBJEKTE) {
                throw zuViel();
            }
            if (erste + anzahl > Integer.MAX_VALUE) {
                throw ungueltig();
            }
            lx.nurLeerraum();
            int p = lx.pos();
            if (p + anzahl * 20 > eofEnde) {
                throw ungueltig();
            }
            if (eintraege.length < 2 * (n + anzahl)) {
                eintraege = Arrays.copyOf(eintraege, (int) Math.max(2L * (n + anzahl), eintraege.length * 2L));
            }
            for (int i = 0; i < anzahl; i++) {
                if ((i & 1023) == 0) {
                    frist.pruefen();
                }
                if (++eintraegeGesamt > MAX_EINTRAEGE) {
                    throw zuViel();
                }
                long[] e = eintrag(p + i * 20);
                eintraege[2 * n] = erste + i;
                eintraege[2 * n + 1] = e[0] << 18 | e[1] << 1 | e[2];
                n++;
            }
            lx.setzePos((int) (p + anzahl * 20));
        }
    }

    /** Ein Eintrag im strengen 20-Byte-Format; liefert Versatz, Generation, 1 bei {@code n} und 0 bei {@code f}. */
    private long[] eintrag(int p) throws DateiAbgelehnt {
        long versatz = 0;
        for (int i = 0; i < 10; i++) {
            versatz = versatz * 10 + ziffer(b[p + i]);
        }
        long gen = 0;
        for (int i = 11; i < 16; i++) {
            gen = gen * 10 + ziffer(b[p + i]);
        }
        boolean eol = (b[p + 18] == ' ' && (b[p + 19] == '\n' || b[p + 19] == '\r'))
                || (b[p + 18] == '\r' && b[p + 19] == '\n');
        boolean art = b[p + 17] == 'n' || b[p + 17] == 'f';
        if (b[p + 10] != ' ' || b[p + 16] != ' ' || !art || !eol) {
            throw ungueltig();
        }
        return new long[] {versatz, gen, b[p + 17] == 'n' ? 1 : 0};
    }

    private static int ziffer(byte c) throws DateiAbgelehnt {
        if (c < '0' || c > '9') {
            throw ungueltig();
        }
        return c - '0';
    }

    private void groessen() throws DateiAbgelehnt {
        for (Abschnitt a : kette) {
            if (a.dict.get("Size").zahl > MAX_OBJEKTE) {
                throw zuViel();
            }
        }
    }

    // ------------------------------------------------------------------------------------------ Gang

    private void gang() throws DateiAbgelehnt {
        PdfLexer lx = new PdfLexer(b, 0, eofEnde, MAX_TIEFE, frist);
        while (true) {
            lx.leerraum();
            int start = lx.pos();
            int c = lx.peek();
            if (c < 0) {
                return;
            }
            frist.pruefen();
            if (PdfLexer.istZiffer(c)) {
                long[] k = objektKopf(lx);
                objekt(lx, start, k[0], k[1]);
                continue;
            }
            String wort = lx.schluesselwort();
            if ("xref".equals(wort)) {
                abschnittStarts.add(start);
                verschluesselungPruefen(tabelle(lx, start));
            } else if ("startxref".equals(wort)) {
                lx.nurLeerraum();
                lx.ganzzahl();
            } else {
                throw ungueltig();
            }
        }
    }

    private void objekt(PdfLexer lx, int start, long nr, long gen) throws DateiAbgelehnt {
        if (++objektZahl > MAX_OBJEKTE) {
            throw zuViel();
        }
        objekte.put(start, nr << 16 | gen);
        nummernAnzahl.merge(nr, 1, Integer::sum);
        Wert body = lx.wert(true);
        lx.leerraum();
        String wort = lx.schluesselwort();
        if ("stream".equals(wort)) {
            if (!body.istWoerterbuch()) {
                throw ungueltig();
            }
            strom(lx, start, nr, gen, body);
            lx.leerraum();
            wort = lx.schluesselwort();
        } else if (body.art == Wert.Art.GANZ) {
            ganzAn.put(start, body.zahl);
        }
        if (!"endobj".equals(wort)) {
            throw ungueltig();
        }
    }

    private void strom(PdfLexer lx, int start, long nr, long gen, Wert d) throws DateiAbgelehnt {
        int ds = lx.pos();
        if (ds < eofEnde && b[ds] == '\r') {
            ds++;
            if (ds >= eofEnde || b[ds] != '\n') {
                throw ungueltig();
            }
            ds++;
        } else if (ds < eofEnde && b[ds] == '\n') {
            ds++;
        } else {
            throw ungueltig();
        }
        for (String schluessel : List.of("Filter", "Subtype", "Type")) {
            Wert v = d.get(schluessel);
            if (v != null && v.art == Wert.Art.VERWEIS) {
                throw ungueltig();
            }
        }
        Wert laenge = d.get("Length");
        if (laenge == null) {
            throw ungueltig();
        }
        int datenEnde;
        int endPos;
        if (laenge.art == Wert.Art.GANZ) {
            if (laenge.zahl < 0 || laenge.zahl > eofEnde - ds) {
                throw ungueltig();
            }
            datenEnde = ds + (int) laenge.zahl;
            int q = datenEnde;
            if (q < eofEnde && b[q] == '\r') {
                q++;
                if (q < eofEnde && b[q] == '\n') {
                    q++;
                }
            } else if (q < eofEnde && b[q] == '\n') {
                q++;
            }
            if (!beginntMit(ENDSTREAM, q, eofEnde)) {
                throw ungueltig();
            }
            endPos = q + ENDSTREAM.length;
        } else if (laenge.art == Wert.Art.VERWEIS) {
            int e = suche(ds);
            if (e < 0) {
                throw ungueltig();
            }
            boolean crlf = e - 2 >= ds && b[e - 2] == '\r' && b[e - 1] == '\n';
            boolean eol = e > ds && (b[e - 1] == '\n' || b[e - 1] == '\r');
            offeneLaengen.add(new long[] {laenge.zahl, e - ds, eol ? e - ds - 1 : -1, crlf ? e - ds - 2 : -1});
            datenEnde = e - (crlf ? 2 : eol ? 1 : 0);
            endPos = e + ENDSTREAM.length;
        } else {
            throw ungueltig();
        }
        if (endPos < eofEnde && PdfLexer.istRegulaer(b[endPos] & 0xFF)) {
            throw ungueltig();
        }
        lx.setzePos(endPos);
        if (d.get("F") != null || d.get("FFilter") != null || d.get("FDecodeParms") != null) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.EXTERNE_VERWEISE);
        }
        Wert typ = d.get("Type");
        boolean xref = typ != null && typ.istName("XRef");
        boolean objstm = typ != null && typ.istName("ObjStm");
        if (xref) {
            abschnittStarts.add(start);
            verschluesselungPruefen(d);
        }
        Art art = klassifizieren(d);
        // Die Bibliothek liest Parameter auch aus der Abkuerzung /DP und wendet den Vorhersagefilter nur beim
        // Entpacken von Flate an; wo die Vorpruefung das anders liest, wird abgelehnt (S-2, S-3).
        Wert parameter = d.get("DecodeParms");
        boolean mitParametern = parameter != null && parameter.art != Wert.Art.NULL;
        if (d.get("DP") != null || art == Art.ROH && mitParametern) {
            throw ungueltig();
        }
        if (art == Art.UNBEACHTET) {
            // N-17: Objekt- und Querverweisstroeme werden immer entpackt und gezaehlt; eine Beschriftung als Bild oder
            // Anhang daran ist ein Widerspruch. Jeder andere Bild- oder Anhangsstrom bleibt ungezaehlt und wird dem
            // Leser gemeldet, der ihn an entpackten Stellen ablehnt.
            if (xref || objstm) {
                throw ungueltig();
            }
            ungezaehlt.add(nr << 16 | gen);
            ungezaehltNummern.add(nr);
            return;
        }
        boolean behalten = xref || objstm;
        byte[] daten = null;
        if (art == Art.FLATE) {
            daten = PdfEntpacker.flate(b, ds, datenEnde, maxStrom, gesamt, behalten, frist);
        } else if (behalten) {
            daten = Arrays.copyOfRange(b, ds, datenEnde);
        }
        if (xref) {
            xrefDaten.put(start, vorhersage(daten, d));
        } else if (objstm) {
            objektstrom(start, d, vorhersage(daten, d));
        }
    }

    /** Wie ein Strom behandelt wird: unveraendert, entpackt oder gar nicht angesehen (Bild, Anhang). */
    private enum Art { ROH, FLATE, UNBEACHTET }

    private static Art klassifizieren(Wert d) throws DateiAbgelehnt {
        Wert f = d.get("Filter");
        List<String> namen = new ArrayList<>();
        if (f == null || f.art == Wert.Art.NULL) {
            namen = List.of();
        } else if (f.art == Wert.Art.NAME) {
            namen.add(f.name);
        } else if (f.art == Wert.Art.FELD && f.zahl == f.feld.size()) {
            for (Wert e : f.feld) {
                if (e.art != Wert.Art.NAME) {
                    throw ungueltig();
                }
                namen.add(e.name);
            }
        } else {
            throw ungueltig();
        }
        if (namen.contains("Crypt")) {
            throw new DateiAbgelehnt(Ablehnung.GESCHUETZT);
        }
        Wert untertyp = d.get("Subtype");
        Wert typ = d.get("Type");
        boolean bild = untertyp != null && untertyp.istName("Image")
                || !namen.isEmpty() && BILDFILTER.contains(namen.get(namen.size() - 1));
        boolean anhang = typ != null && typ.istName("EmbeddedFile");
        if (bild || anhang) {
            return Art.UNBEACHTET;
        }
        if (namen.isEmpty()) {
            return Art.ROH;
        }
        if (namen.size() == 1 && FLATE.contains(namen.get(0))) {
            return Art.FLATE;
        }
        throw ungueltig();
    }

    /** Suche des naechsten {@code endstream} ab {@code von}, vorwaerts; -1 wenn keines kommt. */
    private int suche(int von) {
        for (int i = von; i + ENDSTREAM.length <= eofEnde; i++) {
            if (b[i] == 'e' && beginntMit(ENDSTREAM, i, eofEnde)) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------------------------ Objektstrom, Vorhersage

    private void objektstrom(int start, Wert d, byte[] daten) throws DateiAbgelehnt {
        Wert nW = d.get("N");
        Wert fW = d.get("First");
        if (nW == null || fW == null || nW.art != Wert.Art.GANZ || fW.art != Wert.Art.GANZ || nW.zahl < 0
                || fW.zahl < 0 || fW.zahl > daten.length) {
            throw ungueltig();
        }
        if (nW.zahl > MAX_OBJEKTE) {
            throw zuViel();
        }
        objektZahl += (int) nW.zahl;
        if (objektZahl > MAX_OBJEKTE) {
            throw zuViel();
        }
        int n = (int) nW.zahl;
        int first = (int) fW.zahl;
        PdfLexer kopf = new PdfLexer(daten, 0, first, MAX_TIEFE, frist);
        int[] nummern = new int[n];
        long[] ordnung = new long[n];
        for (int i = 0; i < n; i++) {
            kopf.nurLeerraum();
            long onr = kopf.ganzzahl();
            kopf.nurLeerraum();
            long off = kopf.ganzzahl();
            if (onr > Integer.MAX_VALUE || off > daten.length - first) {
                throw ungueltig();
            }
            nummern[i] = (int) onr;
            ordnung[i] = off * 131_072L + i;
        }
        kopf.nurLeerraum();
        if (kopf.pos() != first) {
            throw ungueltig();
        }
        Arrays.sort(ordnung);
        for (int k = 0; k < n; k++) {
            int von = first + (int) (ordnung[k] / 131_072L);
            int bis = k + 1 < n ? first + (int) (ordnung[k + 1] / 131_072L) : daten.length;
            PdfLexer lx = new PdfLexer(daten, von, bis, MAX_TIEFE, frist);
            lx.wert(false);
            lx.leerraum();
            if (lx.pos() != bis) {
                throw ungueltig();
            }
        }
        objektstroeme.put(start, nummern);
    }

    private static long parameter(Wert dp, String schluessel, long vorgabe) throws DateiAbgelehnt {
        Wert w = dp.get(schluessel);
        if (w == null) {
            return vorgabe;
        }
        if (w.art != Wert.Art.GANZ) {
            throw ungueltig();
        }
        return w.zahl;
    }

    /** Hebt einen PNG-Vorhersagefilter (Predictor 10 bis 15) auf; Predictor 2 (TIFF) und andere sind M-7. */
    private static byte[] vorhersage(byte[] d, Wert dict) throws DateiAbgelehnt {
        Wert dp = dict.get("DecodeParms");
        if (dp != null && dp.art == Wert.Art.FELD) {
            if (dp.zahl > 1 || dp.zahl != dp.feld.size()) {
                throw ungueltig();
            }
            dp = dp.zahl == 0 ? null : dp.feld.get(0);
        }
        if (dp == null || dp.art == Wert.Art.NULL) {
            return d;
        }
        if (!dp.istWoerterbuch()) {
            throw ungueltig();
        }
        long predictor = parameter(dp, "Predictor", 1);
        if (predictor == 1) {
            return d;
        }
        long spalten = parameter(dp, "Columns", 1);
        long farben = parameter(dp, "Colors", 1);
        long bits = parameter(dp, "BitsPerComponent", 8);
        boolean bitsOk = bits == 1 || bits == 2 || bits == 4 || bits == 8 || bits == 16;
        if (predictor < 10 || predictor > 15 || spalten < 1 || spalten > 1 << 24 || farben < 1 || farben > 32
                || !bitsOk) {
            throw ungueltig();
        }
        int zeile = (int) ((farben * bits * spalten + 7) / 8);
        int bpp = (int) Math.max(1, (farben * bits + 7) / 8);
        if (d.length % (zeile + 1) != 0) {
            throw ungueltig();
        }
        int zeilen = d.length / (zeile + 1);
        byte[] aus = new byte[zeilen * zeile];
        for (int r = 0; r < zeilen; r++) {
            int typ = d[r * (zeile + 1)];
            int ein = r * (zeile + 1) + 1;
            int ziel = r * zeile;
            for (int i = 0; i < zeile; i++) {
                int x = d[ein + i] & 0xFF;
                int links = i >= bpp ? aus[ziel + i - bpp] & 0xFF : 0;
                int oben = r > 0 ? aus[ziel - zeile + i] & 0xFF : 0;
                int obenLinks = r > 0 && i >= bpp ? aus[ziel - zeile + i - bpp] & 0xFF : 0;
                int wert;
                switch (typ) {
                    case 0 -> wert = x;
                    case 1 -> wert = x + links;
                    case 2 -> wert = x + oben;
                    case 3 -> wert = x + (links + oben) / 2;
                    case 4 -> wert = x + paeth(links, oben, obenLinks);
                    default -> throw ungueltig();
                }
                aus[ziel + i] = (byte) wert;
            }
        }
        return aus;
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c;
        int pa = Math.abs(p - a);
        int pb = Math.abs(p - b);
        int pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) {
            return a;
        }
        return pb <= pc ? b : c;
    }

    // ------------------------------------------------------------------------------------------ Querverweise

    /** Prueft alle Eintraege aller Abschnitte; liefert die wirksame Stelle je Objekt (-1 frei, -2 im Strom). */
    private Map<Integer, Long> querverweise() throws DateiAbgelehnt {
        Map<Integer, Long> effektiv = new HashMap<>();
        for (Abschnitt a : kette) {
            frist.pruefen();
            if (!abschnittStarts.contains(a.pos)) {
                throw ungueltig();
            }
            if (a.strom) {
                stromEintraege(a, effektiv);
            } else {
                for (int i = 0; i < a.n; i++) {
                    int nr = (int) a.eintraege[2 * i];
                    long v = a.eintraege[2 * i + 1];
                    if (nr >= a.dict.get("Size").zahl) {
                        throw ungueltig();
                    }
                    if ((v & 1) == 0) {
                        effektiv.putIfAbsent(nr, FREI);
                    } else {
                        eintragPruefen(nr, v >>> 18, (int) (v >> 1 & 0x1FFFF));
                        effektiv.putIfAbsent(nr, v >>> 18);
                    }
                }
            }
        }
        for (long[] e : typ2) {
            frist.pruefen();
            imObjektstromPruefen(e[0], e[1], e[2], effektiv);
        }
        return effektiv;
    }

    private void eintragPruefen(int nr, long versatz, long gen) throws DateiAbgelehnt {
        if (versatz < 0 || versatz >= eofEnde) {
            throw ungueltig();
        }
        Long o = objekte.get((int) versatz);
        if (o == null || o >> 16 != nr || (o & 0xFFFF) != gen) {
            throw ungueltig();
        }
    }

    private void stromEintraege(Abschnitt a, Map<Integer, Long> effektiv) throws DateiAbgelehnt {
        byte[] daten = xrefDaten.get(a.pos);
        Wert w = a.dict.get("W");
        if (daten == null || w == null || w.art != Wert.Art.FELD || w.zahl != 3 || w.feld.size() != 3) {
            throw ungueltig();
        }
        int[] breite = new int[3];
        int zeile = 0;
        for (int i = 0; i < 3; i++) {
            Wert e = w.feld.get(i);
            if (e.art != Wert.Art.GANZ || e.zahl < 0 || e.zahl > 8) {
                throw ungueltig();
            }
            breite[i] = (int) e.zahl;
            zeile += breite[i];
        }
        if (zeile < 1) {
            throw ungueltig();
        }
        long[] bereiche = bereiche(a.dict);
        long summe = 0;
        for (int i = 0; i < bereiche.length; i += 2) {
            summe += bereiche[i + 1];
            if (summe > MAX_OBJEKTE) {
                throw zuViel();
            }
            if (bereiche[i] + bereiche[i + 1] > Integer.MAX_VALUE
                    || bereiche[i] + bereiche[i + 1] > a.dict.get("Size").zahl) {
                throw ungueltig();
            }
        }
        // Plan N-18 d: die Summe der Eintraege aller Querverweisstroeme ist hoechstens MAX_OBJEKTE
        stromEintraegeGesamt += summe;
        if (stromEintraegeGesamt > MAX_OBJEKTE) {
            throw zuViel();
        }
        if ((long) daten.length < summe * zeile) {
            throw ungueltig();
        }
        int p = 0;
        for (int i = 0; i < bereiche.length; i += 2) {
            for (int k = 0; k < bereiche[i + 1]; k++) {
                if ((k & 1023) == 0) {
                    frist.pruefen();
                }
                int nr = (int) (bereiche[i] + k);
                long typ = breite[0] == 0 ? 1 : feld(daten, p, breite[0]);
                long f2 = feld(daten, p + breite[0], breite[1]);
                long f3 = feld(daten, p + breite[0] + breite[1], breite[2]);
                p += zeile;
                if (typ == 0) {
                    effektiv.putIfAbsent(nr, FREI);
                } else if (typ == 1) {
                    eintragPruefen(nr, f2, f3);
                    effektiv.putIfAbsent(nr, f2);
                } else if (typ == 2) {
                    typ2.add(new long[] {nr, f2, f3});
                    effektiv.putIfAbsent(nr, IM_STROM);
                } else {
                    throw ungueltig();
                }
            }
        }
    }

    /**
     * S-1: Ein Typ-2-Eintrag gilt nur, wenn der wirksame Eintrag des Stroms ein Typ-1-Versatz mit Generation 0 ist,
     * der genau auf einen gezaehlten Objektstrom zeigt, und der Index auf die Nummer des Objekts zeigt. Sonst koennte
     * die Bibliothek unter derselben Nummer einen anderen, nie gezaehlten Strom als Objektstrom entpacken.
     */
    private void imObjektstromPruefen(long nr, long strom, long index, Map<Integer, Long> effektiv)
            throws DateiAbgelehnt {
        Long versatz = strom > Integer.MAX_VALUE ? null : effektiv.get((int) strom);
        if (versatz == null || versatz < 0 || versatz > Integer.MAX_VALUE) {
            throw ungueltig();
        }
        int[] nummern = objektstroeme.get((int) (long) versatz);
        Long objekt = objekte.get((int) (long) versatz);
        if (nummern == null || objekt == null || objekt >> 16 != strom || (objekt & 0xFFFF) != 0 || index < 0
                || index >= nummern.length || nummern[(int) index] != nr) {
            throw ungueltig();
        }
    }

    /** S-1: Eine Objektnummer, die mit einer ungezaehlten Fassung vorkommt, darf nur einmal vorkommen. */
    private void doppelteUngezaehlte() throws DateiAbgelehnt {
        for (Long nr : ungezaehltNummern) {
            if (nummernAnzahl.get(nr) > 1) {
                throw ungueltig();
            }
        }
    }

    private static long feld(byte[] d, int pos, int breite) throws DateiAbgelehnt {
        long v = 0;
        for (int i = 0; i < breite; i++) {
            v = v << 8 | d[pos + i] & 0xFF;
        }
        if (v < 0) {
            throw ungueltig();
        }
        return v;
    }

    /** Die Bereiche {@code (Start, Anzahl)} aus {@code /Index}, sonst {@code (0, /Size)}. */
    private static long[] bereiche(Wert dict) throws DateiAbgelehnt {
        Wert index = dict.get("Index");
        if (index == null) {
            return new long[] {0, dict.get("Size").zahl};
        }
        if (index.art != Wert.Art.FELD || index.zahl % 2 != 0) {
            throw ungueltig();
        }
        if (index.zahl != index.feld.size()) {
            throw zuViel();
        }
        long[] r = new long[index.feld.size()];
        for (int i = 0; i < r.length; i++) {
            Wert e = index.feld.get(i);
            if (e.art != Wert.Art.GANZ || e.zahl < 0) {
                throw ungueltig();
            }
            r[i] = e.zahl;
        }
        return r;
    }

    /** Die verwiesene Laenge eines Stroms ist eine Ganzzahl und passt zum gefundenen {@code endstream}. */
    private void laengen(Map<Integer, Long> effektiv) throws DateiAbgelehnt {
        for (long[] offen : offeneLaengen) {
            Long off = offen[0] > Integer.MAX_VALUE ? null : effektiv.get((int) offen[0]);
            Long wert = off == null || off < 0 || off > Integer.MAX_VALUE ? null : ganzAn.get((int) (long) off);
            if (wert == null || wert < 0 || wert != offen[1] && wert != offen[2] && wert != offen[3]) {
                throw ungueltig();
            }
        }
    }
}
