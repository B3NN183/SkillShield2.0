package de.skillshield.io;

import java.util.Optional;

/**
 * Der Bericht nach dem Laden (AK-7): nur Format, Zeichensatz und Zahlen, nie Inhalt, Namen oder Pfade (D-11, D-13).
 * Bei den Textformaten ist die ganze Datei eine Einheit (D-4); die Zahlen fuer Eigenschaften und Ausgeblendetes gibt
 * es dort nicht (0). Der Bericht benennt den Zeichensatz (D-6, G-8), die entfernten Eigenschaften (D-7, G-5) und,
 * dass Zahlen in Excel-Zellen nicht geprueft werden (G-2). Die Zahlen einer PDF-Datei haengen als eingebetteter
 * Record {@link Pdf} an diesem Typ (datei-import-pdf, T-4b), damit die Positivliste der Oberflaechen-Logik
 * unveraendert bleibt.
 *
 * @param format               das Format
 * @param zeichensatz          bei Textformaten der Zeichensatz, sonst leer
 * @param einheiten            Zahl der Einheiten
 * @param eigenschaften        Zahl der Eigenschaften, die beim Speichern entfernt werden (Office)
 * @param ausgeblendeteBlaetter Zahl ausgeblendeter Blaetter (xlsx)
 * @param ausgeblendeteZeilen  Zahl ausgeblendeter Zeilen (xlsx)
 * @param ausgeblendeteSpalten Zahl ausgeblendeter Spalten (xlsx)
 * @param pdf                  die Zahlen einer PDF-Datei, sonst leer
 */
public record Dateibericht(Dateiformat format, Optional<Zeichensatz> zeichensatz, int einheiten, int eigenschaften,
        int ausgeblendeteBlaetter, int ausgeblendeteZeilen, int ausgeblendeteSpalten, Optional<Pdf> pdf) {

    /** Der Bericht ohne PDF-Zahlen (Textformate und Office), wie vor datei-import-pdf. */
    public Dateibericht(Dateiformat format, Optional<Zeichensatz> zeichensatz, int einheiten, int eigenschaften,
            int ausgeblendeteBlaetter, int ausgeblendeteZeilen, int ausgeblendeteSpalten) {
        this(format, zeichensatz, einheiten, eigenschaften, ausgeblendeteBlaetter, ausgeblendeteZeilen,
                ausgeblendeteSpalten, Optional.empty());
    }

    /**
     * Die Zahlen einer PDF-Datei (datei-import-pdf AK-7, D-20): nur Zahlen und ein Wahrheitswert, nie Inhalt, Namen
     * oder Pfade. Bis T-5 fuellt der Text-Durchgang nur {@code seiten}, {@code zeichen}, {@code aufgeloesteZeichen},
     * {@code entfernteZeichen}, {@code unlesbareZeichen} und {@code zeilenMitTrennstrich}; die uebrigen Zahlen
     * (Seiten ohne Inhalt, Bilder, Links, Kommentare, Felder, Anhaenge, Ebenen, JavaScript, Lesezeichen) bleiben bis
     * dahin 0 beziehungsweise {@code false}.
     *
     * @param seiten              Zahl der Seiten
     * @param zeichen             Zahl der Zeichen des Textes
     * @param leereSeiten         Seiten ohne Inhalt
     * @param seitenMitGrossemBild Seiten mit seitenfuellendem Bild
     * @param bilder              Bildaufrufe insgesamt
     * @param links               Zahl der Links
     * @param kommentare          Kommentare und Anmerkungen (ohne Link, Feld, Popup, Dateianhang)
     * @param formularfelder      Endknoten des Feldbaums
     * @param ausgefuellteFelder  davon ausgefuellte
     * @param anhaenge            eingebettete Anhaenge
     * @param ebenen              Zahl der Ebenen
     * @param javaScript          ob JavaScript vorhanden ist
     * @param lesezeichen         Zahl der Lesezeichen
     * @param aufgeloesteZeichen  aufgeloeste Zeichen (D-4 (1), (2), N-6)
     * @param entfernteZeichen    entfernte Zeichen (D-4 (3), (4))
     * @param unlesbareZeichen    Zeichen ohne gueltige Zuordnung (D-19)
     * @param zeilenMitTrennstrich Zeilen mit Trennstrich am Ende (D-5)
     */
    public record Pdf(int seiten, int zeichen, int leereSeiten, int seitenMitGrossemBild, int bilder, int links,
            int kommentare, int formularfelder, int ausgefuellteFelder, int anhaenge, int ebenen,
            boolean javaScript, int lesezeichen, int aufgeloesteZeichen, int entfernteZeichen,
            int unlesbareZeichen, int zeilenMitTrennstrich) {

        /**
         * Ob vor dem Speichern nachzufragen ist (D-11): Es gibt nicht uebernommenen Inhalt (Kommentare und
         * Anmerkungen, ausgefuellte Felder, Anhaenge, Seiten mit seitenfuellendem Bild).
         */
        public boolean rueckfrageNoetig() {
            return kommentare > 0 || ausgefuellteFelder > 0 || anhaenge > 0 || seitenMitGrossemBild > 0;
        }
    }
}
