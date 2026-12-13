package de.skillshield.io;

import java.util.Optional;

/**
 * Die sechs Formate der Stufe 1 (datei-import-stufe1 D-1, D-2). Das Format bestimmt allein die Endung (D-17); es wird
 * nie aus dem Inhalt erraten. Nicht dabei sind PDF und Bilder (Grenze G-14, Stufe 2 und 3) und die alten
 * Binaerformate und makrofaehigen Endungen (D-7).
 */
public enum Dateiformat {
    TXT("txt", true), MD("md", true), LOG("log", true), CSV("csv", true), DOCX("docx", false), XLSX("xlsx", false);

    private final String endung;
    private final boolean text;

    Dateiformat(String endung, boolean text) {
        this.endung = endung;
        this.text = text;
    }

    /** Die Endung in Kleinbuchstaben ohne Punkt. */
    public String endung() {
        return endung;
    }

    /** {@code true} fuer die Textformate ({@code txt}, {@code md}, {@code log}, {@code csv}). */
    public boolean istText() {
        return text;
    }

    /**
     * Das Format zu einem Dateinamen (D-17), ohne jeden Dateizugriff: gewertet wird der Teil hinter dem letzten Punkt
     * des Namens (hinter dem letzten Schraegstrich oder Rueckwaertsschraegstrich), ohne Beachtung der Gross- und
     * Kleinschreibung. Kein Punkt, ein Punkt am Ende oder jede andere Endung ergibt {@link Optional#empty()}.
     *
     * @param name Dateiname oder Pfad; {@code null} ergibt leer
     */
    public static Optional<Dateiformat> ausDateiname(String name) {
        if (name == null) {
            return Optional.empty();
        }
        int ordner = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        String letzter = name.substring(ordner + 1);
        int punkt = letzter.lastIndexOf('.');
        if (punkt < 0 || punkt == letzter.length() - 1) {
            return Optional.empty();
        }
        String endung = kleinAscii(letzter.substring(punkt + 1));
        for (Dateiformat f : values()) {
            if (f.endung.equals(endung)) {
                return Optional.of(f);
            }
        }
        return Optional.empty();
    }

    /** Kleinbuchstaben nur fuer A bis Z; jedes andere Zeichen bleibt, damit nie ein Fremdzeichen zu "txt" wird. */
    static String kleinAscii(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c);
        }
        return b.toString();
    }
}
