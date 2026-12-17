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
 * @param bild                 die Zahlen einer Bilddatei (datei-import-screenshots, T-9), sonst leer
 */
public record Dateibericht(Dateiformat format, Optional<Zeichensatz> zeichensatz, int einheiten, int eigenschaften,
        int ausgeblendeteBlaetter, int ausgeblendeteZeilen, int ausgeblendeteSpalten, Optional<Pdf> pdf,
        Optional<Bild> bild) {

    /** Der Bericht ohne PDF- und Bild-Zahlen (Textformate und Office), wie vor datei-import-pdf. */
    public Dateibericht(Dateiformat format, Optional<Zeichensatz> zeichensatz, int einheiten, int eigenschaften,
            int ausgeblendeteBlaetter, int ausgeblendeteZeilen, int ausgeblendeteSpalten) {
        this(format, zeichensatz, einheiten, eigenschaften, ausgeblendeteBlaetter, ausgeblendeteZeilen,
                ausgeblendeteSpalten, Optional.empty(), Optional.empty());
    }

    /** Der Bericht mit PDF-Zahlen und ohne Bild-Zahlen, wie vor datei-import-screenshots. */
    public Dateibericht(Dateiformat format, Optional<Zeichensatz> zeichensatz, int einheiten, int eigenschaften,
            int ausgeblendeteBlaetter, int ausgeblendeteZeilen, int ausgeblendeteSpalten, Optional<Pdf> pdf) {
        this(format, zeichensatz, einheiten, eigenschaften, ausgeblendeteBlaetter, ausgeblendeteZeilen,
                ausgeblendeteSpalten, pdf, Optional.empty());
    }

    /**
     * Die Zahlen einer Bilddatei (datei-import-screenshots AK-7, D-10, D-25): nur Zahlen, nie Inhalt, Namen oder
     * Pfade. Die Zahlen der unsicheren Woerter und Zeilen beruhen auf der abgerundeten Sicherheit je Wort (N-87).
     *
     * @param breite               Breite des Bildes in Pixeln (die gespeicherten Pixel, ohne Drehung)
     * @param hoehe                Hoehe des Bildes in Pixeln
     * @param zeilen               Zahl der nicht leeren Zeilen des bereinigten Textes
     * @param woerter              Zahl der Woerter, die die Texterkennung geliefert hat
     * @param unsichereWoerter     Woerter mit Sicherheit unter 60
     * @param zeilenMitUnsicheren  verschiedene Zeilen mit mindestens einem unsicheren Wort
     * @param zeilenMitTrennstrich Zeilen, die vor der Bereinigung nach Buchstabe oder Ziffer auf einen Trennstrich
     *                             enden
     * @param aufgeloesteZeichen   aufgeloeste Zeichen (Ligaturen, geschuetzte Leerzeichen)
     * @param entfernteZeichen     entfernte Zeichen (ohne Breite, Steuerzeichen, Ersatzzeichen)
     */
    public record Bild(int breite, int hoehe, int zeilen, int woerter, int unsichereWoerter,
            int zeilenMitUnsicheren, int zeilenMitTrennstrich, int aufgeloesteZeichen, int entfernteZeichen) { }

    /**
     * Die Zahlen einer PDF-Datei (datei-import-pdf AK-7, D-20): nur Zahlen und ein Wahrheitswert, nie Inhalt, Namen
     * oder Pfade. Seit T-5 fuellt der Leser alle Zahlen (Zaehlregeln D-20, Einordnung D-19).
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
