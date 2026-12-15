package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.Dateien;
import java.io.Writer;

/**
 * Die Budgets und Zaehler eines Durchgangs ohne Bibliothek (datei-import-pdf D-6, D-16, D-18, N-4, N-32, N-37; Grenzen
 * G-83, G-90): der Takt der Frist, die Glyphengrenze, der Zaehler der Formularaufrufe und das Zeichenbudget. Jeder
 * Durchgang (Zeichen-Durchgang und Text-Durchgang) hat sein eigenes Budget.
 *
 * <p>Das Zeichenbudget hat drei Schichten, die je einzeln pruefbar sind: (1) {@link #glyphe()} bricht bei mehr als
 * {@code maxGlyphen} Glyphen der Datei ab, bevor die Bibliothek die Textposition vormerkt (M-5); (2) der
 * {@link #schreiber()} zaehlt beim Schreiben der Seite die sicheren bereinigten Zeichen mit und bricht beim ersten
 * Zeichen ueber der Grenze ab, {@link #seiteBeenden(int)} prueft die Summe nach der Bereinigung der Seite (M-5);
 * (3) die Endpruefung am fertigen Text steht in {@code PdfEinordnung}. Ein Abbruch ist immer die ungepruefte
 * {@code PdfLeser.Abbruch}, weil die Bibliothek eine {@code IOException} aus Haken abfaengt (N-3). Die Klasse haelt
 * keinen Text ueber das Ende einer Seite hinaus; {@code toString} nennt nur Zahlen.
 */
final class PdfBudget {

    /** Hoechste Zahl Glyphen je Datei (alle Seiten und Formulare, auch unlesbare); mehr ist M-5 (D-6, N-32). */
    static final long MAX_GLYPHEN = 2L * Dateien.MAX_ZEICHEN;

    /** Alle so viele Glyphen prueft der Text-Durchgang die Frist (zusaetzlich zu jedem Operator). */
    private static final int GLYPHEN_TAKT = 256;

    /** Der Takt der Durchlaeufe: Test-Bremse, Unterbrechung und Frist (N-19, N-35). */
    static final class Takt {
        private final Frist frist;
        private final Runnable bremse;

        Takt(Frist frist, Runnable bremse) {
            this.frist = frist;
            this.bremse = bremse;
        }

        /** Ein Schritt: ruft die Bremse, wirft bei Unterbrechung oder Fristablauf die ungepruefte Ausnahme. */
        void schritt() {
            bremse.run();
            if (Thread.currentThread().isInterrupted()) {
                throw new Frist.Abgelaufen();
            }
            frist.pruefen();
        }
    }

    private final Takt takt;
    private final long maxGlyphen;
    private final long maxZeichen;
    private long glyphenGesamt;
    private int formularAufrufe;
    // das Zeichenbudget der laufenden Seite
    private final StringBuilder roh = new StringBuilder();
    private PdfBereinigung.Mitzaehler zaehler = new PdfBereinigung.Mitzaehler();
    private int gezaehlt;
    private long vorher;
    private boolean seiteMitText;

    PdfBudget(Takt takt, long maxGlyphen, long maxZeichen) {
        this.takt = takt;
        this.maxGlyphen = maxGlyphen;
        this.maxZeichen = maxZeichen;
    }

    private static PdfLeser.Abbruch zuLang() {
        return new PdfLeser.Abbruch(Ablehnung.ZU_LANG);
    }

    // ------------------------------------------------------------------------------------ Schicht 1: Glyphen

    /** Zaehlt eine Glyphe (auch unlesbare und spaeter entfernte); die {@code maxGlyphen + 1}. ist M-5 (N-32). */
    void glyphe() {
        if (++glyphenGesamt > maxGlyphen) {
            throw zuLang();
        }
        if ((glyphenGesamt & (GLYPHEN_TAKT - 1)) == 0) {
            takt.schritt();
        }
    }

    /** Zaehlt {@code n} Glyphen auf einmal (untere Schranke im Zeichen-Durchgang, ohne Text). */
    void glyphen(long n) {
        glyphenGesamt += n;
        if (glyphenGesamt > maxGlyphen) {
            throw zuLang();
        }
    }

    /** Die Zahl der bisher gezaehlten Glyphen (Test). */
    long glyphenGezaehlt() {
        return glyphenGesamt;
    }

    // ------------------------------------------------------------------- Stapel (q-Tiefe, markierte Inhalte)

    /**
     * Die hoechste Tiefe offener {@code q} (und offener markierter Inhalte {@code BMC}/{@code BDC}); die Bibliothek
     * legt je {@code q} eine Kopie des Grafikzustands auf einen Stapel und je Beginn eine Markierung ab. Mehr ist M-10,
     * geprueft vor dem Kopieren.
     */
    static final int MAX_Q_TIEFE = 1_000;

    private int qTiefe;
    private int qBasis;
    /** Offene markierte Inhalte; nicht je Seite zurueckgesetzt, weil die Bibliothek ihren Stapel auch nicht leert. */
    private int markiert;

    /** Ein {@code q}: die {@code MAX_Q_TIEFE + 1}. offene Ebene ist M-10 (vor dem Kopieren des Zustands). */
    void qAuf() {
        if (++qTiefe > MAX_Q_TIEFE) {
            throw new PdfLeser.Abbruch(Ablehnung.ARCHIVGRENZEN);
        }
    }

    /** Ein {@code Q}: baut ab, aber nie unter die Basis des laufenden Formulars (die Bibliothek ignoriert es dort). */
    void qZu() {
        if (qTiefe > qBasis) {
            qTiefe--;
        }
    }

    /** Beginnt ein Formular oder eine Zeichenprozedur: eigener Stapel auf dem alten; liefert den alten Stand. */
    long stapelBeginnen() {
        long alt = (long) qTiefe << 32 | qBasis;
        qBasis = qTiefe;
        return alt;
    }

    /** Beendet es: die Bibliothek stellt den alten Stapel wieder her, offene {@code q} darin entfallen. */
    void stapelBeenden(long alt) {
        qTiefe = (int) (alt >>> 32);
        qBasis = (int) alt;
    }

    /** Beginnt eine neue Seite: der Stapel der Bibliothek ist leer. */
    void stapelLeeren() {
        qTiefe = 0;
        qBasis = 0;
    }

    /** Ein {@code BMC} oder {@code BDC}: die {@code MAX_Q_TIEFE + 1}. offene Markierung ist M-10. */
    void markiertAuf() {
        if (++markiert > MAX_Q_TIEFE) {
            throw new PdfLeser.Abbruch(Ablehnung.ARCHIVGRENZEN);
        }
    }

    /** Ein {@code EMC}. */
    void markiertZu() {
        if (markiert > 0) {
            markiert--;
        }
    }

    /** Die Tiefen {@code q} und markierter Inhalt (Test). */
    int qTiefe() {
        return qTiefe;
    }

    // ------------------------------------------------------------------------------------ Formularaufrufe

    /** Zaehlt einen Formularaufruf; der {@code MAX_FORMULARAUFRUFE + 1}. ist M-10 (N-4, G-83). */
    void formularaufruf() {
        if (++formularAufrufe > PdfDatei.MAX_FORMULARAUFRUFE) {
            throw new PdfLeser.Abbruch(Ablehnung.ARCHIVGRENZEN);
        }
    }

    // ------------------------------------------------------------------------------------ Schicht 2: Zeichen

    /** Beginnt eine Seite: der Rohtext und die Zaehlung sind leer. */
    void seiteBeginnen() {
        roh.setLength(0);
        zaehler = new PdfBereinigung.Mitzaehler();
        gezaehlt = 0;
    }

    /** Der rohe Text der laufenden Seite, wie die Bibliothek ihn geschrieben hat. */
    String roh() {
        return roh.toString();
    }

    /**
     * Beendet die Seite: {@code laenge} ist die Laenge des bereinigten Seitentextes; ueber der Grenze ist M-5. Danach
     * ist die Seite abgerechnet, ein spaeterer Schreibaufruf der Bibliothek zaehlt nicht doppelt.
     */
    void seiteBeenden(int laenge) {
        if (laenge > 0) {
            vorher += (seiteMitText ? PdfBereinigung.SEITENTRENNER.length() : 0) + laenge;
            seiteMitText = true;
        }
        if (vorher > maxZeichen) {
            throw zuLang();
        }
        seiteBeginnen();
    }

    /** Der Schreiber, den der Text-Extraktor beschreibt: nimmt den Rohtext auf und zaehlt beim Schreiben mit (D-18). */
    Writer schreiber() {
        return new Schreiber();
    }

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
            if (vorher + trenner + sicher > maxZeichen) {
                throw zuLang();
            }
        }

        @Override
        public void flush() { }

        @Override
        public void close() { }
    }

    @Override
    public String toString() {
        return "PdfBudget[glyphen=" + glyphenGesamt + ", formulare=" + formularAufrufe + ", zeichen=" + vorher + "]";
    }
}
