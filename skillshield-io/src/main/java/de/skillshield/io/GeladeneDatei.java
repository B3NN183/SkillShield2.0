package de.skillshield.io;

import de.skillshield.core.model.Finding;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Eine geladene Datei im Arbeitsspeicher (datei-import-stufe1 5.1, D-18): der dekodierte Text, den die Sitzung
 * scannt, und der Bericht. Bei den Textformaten ist die ganze Datei eine Einheit; der Text behaelt alle Zeilenenden
 * und traegt die Kennung nicht (D-18), so dass Fundstellen, Bereich 3, Ausgabe und Rueckuebersetzung zeichengenau
 * sind. Die Office-Formate kommen mit T-4 bis T-6.
 *
 * <p>{@code toString()} nennt nur Format, Einheiten und Zeichenzahl, nie Text oder Namen.
 */
public final class GeladeneDatei {

    private final Dateiformat format;
    private final String text;
    private final Zeichensatz zeichensatz;
    private final Dateibericht bericht;

    private GeladeneDatei(Dateiformat format, String text, Zeichensatz zeichensatz) {
        this.format = format;
        this.text = text;
        this.zeichensatz = zeichensatz;
        this.bericht = new Dateibericht(format, Optional.of(zeichensatz), 1, 0, 0, 0, 0);
    }

    /** Eine geladene Textdatei. */
    static GeladeneDatei text(Dateiformat format, String text, Zeichensatz zeichensatz) {
        return new GeladeneDatei(format, text, zeichensatz);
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
        return 1;
    }

    /** Der Bericht ueber die Datei (AK-7). */
    public Dateibericht bericht() {
        return bericht;
    }

    /**
     * Der Scanner fuer die Sitzung (D-19). Bei den Textformaten ohne Umschlag: derselbe Scanner, die Funde gleichen
     * denen des eingefuegten Textes.
     */
    public Function<String, List<Finding>> einheitenweise(Function<String, List<Finding>> scanner) {
        return scanner;
    }

    /**
     * {@code true}, wenn die Stelle {@code [start, ende)} ersetzbar ist (AK-38): ein nicht leerer Bereich im Text.
     * Bei den Textformaten gibt es keine Trennstellen und nur eine Einheit.
     */
    public boolean ersetzbar(int start, int ende) {
        return start >= 0 && start < ende && ende <= text.length();
    }

    /** {@code true}, wenn die Stelle ueber mehr als eine Einheit reicht (AK-36); bei den Textformaten nie. */
    public boolean ueberEinheitsgrenze(int start, int ende) {
        return false;
    }

    /** Texte aus Teilen, die nicht zu einer Einheit gehoeren (D-24, nur Office); bei den Textformaten leer. */
    public List<String> resttexte() {
        return List.of();
    }

    /** Der Zeichensatz der Textdatei; nur fuer die Ausgabe in {@link Dateien}. */
    Zeichensatz zeichensatz() {
        return zeichensatz;
    }

    @Override
    public String toString() {
        return "GeladeneDatei[format=" + format + ", einheiten=1, zeichen=" + text.length() + "]";
    }
}
