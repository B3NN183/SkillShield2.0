package de.skillshield.io;

import de.skillshield.core.model.Finding;
import de.skillshield.io.office.Auszug;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Eine geladene Datei im Arbeitsspeicher (datei-import-stufe1 5.1, D-18, D-19, D-20): der dekodierte Text, den die
 * Sitzung scannt, und der Bericht. Bei den Textformaten ist die ganze Datei eine Einheit; der Text behaelt alle
 * Zeilenenden und traegt die Kennung nicht (D-18), so dass Fundstellen, Bereich 3, Ausgabe und Rueckuebersetzung
 * zeichengenau sind. Bei einer Office-Datei ist der Text der Gesamttext der Einheiten, eine Zeile je Einheit
 * ({@link Auszug}); der Scan laeuft Einheit fuer Einheit ({@link #einheitenweise}), eine Fundstelle ist nur ersetzbar,
 * wenn sie in einer Einheit liegt und keine Trennstelle beruehrt ({@link #ersetzbar}). Die Resttexte
 * ({@link #resttexte()}) gehoeren zur Restsuche beim Speichern.
 *
 * <p>{@code toString()} nennt nur Format, Einheiten und Zeichenzahl, nie Text oder Namen.
 */
public final class GeladeneDatei {

    private final Dateiformat format;
    private final String text;
    private final Zeichensatz zeichensatz;
    private final Auszug auszug;
    private final Dateibericht bericht;

    private GeladeneDatei(Dateiformat format, String text, Zeichensatz zeichensatz, Auszug auszug,
            Dateibericht bericht) {
        this.format = format;
        this.text = text;
        this.zeichensatz = zeichensatz;
        this.auszug = auszug;
        this.bericht = bericht;
    }

    /** Eine geladene Textdatei. */
    static GeladeneDatei text(Dateiformat format, String text, Zeichensatz zeichensatz) {
        return new GeladeneDatei(format, text, zeichensatz, null,
                new Dateibericht(format, Optional.of(zeichensatz), 1, 0, 0, 0, 0));
    }

    /**
     * Eine geladene Office-Datei ({@code .docx} seit T-5, {@code .xlsx} seit T-6 mit der Zahl der ausgeblendeten
     * Blaetter, Zeilen und Spalten im Bericht, AK-7).
     */
    static GeladeneDatei office(Dateiformat format, Auszug auszug) {
        return new GeladeneDatei(format, auszug.text(), null, auszug, new Dateibericht(format, Optional.empty(),
                auszug.einheiten().size(), auszug.eigenschaften(), auszug.ausgeblendeteBlaetter(),
                auszug.ausgeblendeteZeilen(), auszug.ausgeblendeteSpalten()));
    }

    /**
     * Eine geladene PDF-Datei (datei-import-pdf D-22): eine Einheit, der gelesene Text, die Zahlen im Bericht. Die
     * Ausgabe ist UTF-8 ohne Kennung ({@code Zeichensatz.UTF8}); der Bericht nennt keinen Zeichensatz der Quelle.
     */
    static GeladeneDatei pdf(String text, Dateibericht.Pdf zahlen) {
        return new GeladeneDatei(Dateiformat.PDF, text, Zeichensatz.UTF8, null,
                new Dateibericht(Dateiformat.PDF, Optional.empty(), 1, 0, 0, 0, 0, Optional.of(zahlen)));
    }

    /**
     * Eine geladene Bilddatei (datei-import-screenshots D-27, N-105 Nr. 2): eine Einheit, der Text aus der
     * Texterkennung, die Zahlen im Bericht. Die Ausgabe ist UTF-8 ohne Kennung; der Bericht nennt keinen Zeichensatz.
     * Die Datei haelt weder Bytes noch Pixel (AK-6).
     *
     * @throws IllegalArgumentException wenn {@code format} kein Bildformat ist (Programmfehler, fester Text)
     */
    static GeladeneDatei bild(Dateiformat format, String text, Dateibericht.Bild zahlen) {
        if (format == null || !format.istBild()) {
            throw new IllegalArgumentException("kein Bildformat");
        }
        return new GeladeneDatei(format, text, Zeichensatz.UTF8, null,
                new Dateibericht(format, Optional.empty(), 1, 0, 0, 0, 0, Optional.empty(), Optional.of(zahlen)));
    }

    /** Das Format. */
    public Dateiformat format() {
        return format;
    }

    /** Der dekodierte Text; die Sitzung scannt genau diesen String. */
    public String text() {
        return text;
    }

    /** Zahl der Einheiten; bei den Textformaten genau 1. */
    public int einheitenzahl() {
        return auszug == null ? 1 : auszug.einheiten().size();
    }

    /** Der Bericht ueber die Datei (AK-7). */
    public Dateibericht bericht() {
        return bericht;
    }

    /**
     * Der Scanner fuer die Sitzung (D-19). Bei den Textformaten ohne Umschlag: derselbe Scanner, die Funde gleichen
     * denen des eingefuegten Textes. Bei Office ein Umschlag, der den Scanner je Zeile (Einheit) aufruft und die Funde
     * um den Anfang der Zeile verschiebt; Pseudonymisiert wird danach einmal ueber den ganzen Text.
     */
    public Function<String, List<Finding>> einheitenweise(Function<String, List<Finding>> scanner) {
        return auszug == null ? scanner : new Einheitenscanner(scanner);
    }

    /**
     * {@code true}, wenn die Stelle {@code [start, ende)} ersetzbar ist (AK-38): ein nicht leerer Bereich im Text,
     * bei Office in genau einer Einheit und ohne Trennstelle.
     */
    public boolean ersetzbar(int start, int ende) {
        if (auszug == null) {
            return start >= 0 && start < ende && ende <= text.length();
        }
        return auszug.ersetzbar(start, ende);
    }

    /** Texte aus Teilen, die nicht zu einer Einheit gehoeren (D-24, nur Office); bei den Textformaten leer. */
    public List<String> resttexte() {
        return auszug == null ? List.of() : auszug.resttexte();
    }

    /**
     * Die Resttexte, die nur als ganzer Wert gesucht werden (Standardnamen fester Stellen der Formatteile, T-6,
     * G-40); jeder steht auch in {@link #resttexte()}.
     */
    Set<String> resttexteNurGanz() {
        return auszug == null ? Set.of() : auszug.resttexteNurGanz();
    }

    /** Der Zeichensatz der Textdatei; nur fuer die Ausgabe in {@link Dateien}; bei Office {@code null}. */
    Zeichensatz zeichensatz() {
        return zeichensatz;
    }

    /** Der Auszug einer Office-Datei; bei den Textformaten {@code null}. */
    Auszug auszug() {
        return auszug;
    }

    @Override
    public String toString() {
        return "GeladeneDatei[format=" + format + ", einheiten=" + einheitenzahl() + ", zeichen=" + text.length()
                + "]";
    }

    /**
     * Der Umschlag um den Scanner einer Office-Datei (D-19): zerlegt den Text an {@code \n} (eine Einheit enthaelt nie
     * einen Zeilenumbruch), ruft den Scanner je nicht leerer Zeile auf und gibt die Funde mit Positionen im ganzen
     * Text zurueck. Funde reichen so nie ueber zwei Einheiten. {@link #basis()} ist der Scanner ohne Umschlag, fuer
     * die Restsuche.
     */
    static final class Einheitenscanner implements Function<String, List<Finding>> {
        private final Function<String, List<Finding>> basis;

        Einheitenscanner(Function<String, List<Finding>> basis) {
            this.basis = basis;
        }

        Function<String, List<Finding>> basis() {
            return basis;
        }

        @Override
        public List<Finding> apply(String gesamt) {
            List<Finding> alle = new ArrayList<>();
            int start = 0;
            while (start <= gesamt.length()) {
                int ende = gesamt.indexOf('\n', start);
                if (ende < 0) {
                    ende = gesamt.length();
                }
                if (ende > start) {
                    String zeile = gesamt.substring(start, ende);
                    for (Finding f : basis.apply(zeile)) {
                        alle.add(start == 0 ? f : new Finding(f.type(), f.originalValue(), f.start() + start,
                                f.end() + start, f.confidence(), f.source()));
                    }
                }
                start = ende + 1;
            }
            return alle;
        }
    }
}
