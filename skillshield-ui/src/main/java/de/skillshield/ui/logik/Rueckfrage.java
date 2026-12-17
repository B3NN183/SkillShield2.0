package de.skillshield.ui.logik;

/**
 * Rückfragen mit den Schaltflächen "Ja" und "Abbrechen" (Standard "Abbrechen"); Wortlaute aus AK-32, 41, 42, 43.
 * Ausnahme: {@link #ZWISCHENABLAGE_NICHT_GELEERT} mit "Erneut versuchen" und "Trotzdem beenden" (V-2).
 */
public enum Rueckfrage {
    UNVERAENDERT_KOPIEREN("Es ist kein Fund zum Ersetzen angewählt. Der Text wird unverändert kopiert. Fortfahren?"),
    NEUER_SCAN("Die bisherige Zuordnung geht beim neuen Scan verloren. "
            + "KI-Antworten zum vorigen Text können dann nicht mehr zurückübersetzt werden. Fortfahren?"),
    ZURUECKSETZEN("Alle Eingaben und die Zuordnung werden gelöscht. "
            + "KI-Antworten können danach nicht mehr zurückübersetzt werden. Fortfahren?"),
    BEENDEN("Beim Beenden geht die Zuordnung verloren. "
            + "Danach können KI-Antworten nicht mehr zurückübersetzt werden. Beenden?"),
    /** Vor dem Laden einer Datei, wenn das Eingabefeld Text enthält (datei-import-stufe1 AK-4). */
    EINGABE_ERSETZEN("Der Text im Eingabefeld wird ersetzt. Fortfahren?"),
    /** Vor dem Speichern ohne angewählten Fund (AK-49). */
    OHNE_ERSETZUNG_SPEICHERN("Es ist kein Fund zum Ersetzen angewählt. "
            + "Die Datei wird ohne Ersetzungen gespeichert. Fortfahren?"),
    /** Vor dem Ersetzen einer vorhandenen Zieldatei (AK-53). */
    ZIEL_ERSETZEN("Die Datei existiert schon. Ersetzen?"),
    /** Vor dem Speichern einer zurückübersetzten Datei (AK-63, D-12). */
    KLARTEXT_SPEICHERN("Die Datei enthält danach wieder die Originalwerte. "
            + "Sie darf nicht an die KI weitergegeben werden. Fortfahren?"),
    /** Vor dem Speichern einer CSV-Datei, wenn ein Wert Trennzeichen oder Zeilenumbruch enthält (AK-18); mit Zahl. */
    CSV_AUFBAU("Ein Wert enthält ein Trennzeichen, ein Anführungszeichen oder einen Zeilenumbruch. "
            + "Bitte danach den Spaltenaufbau der CSV-Datei prüfen. Fortfahren?"),
    /**
     * Vor dem Speichern einer PDF-Datei, wenn nicht Uebernommenes da ist (datei-import-pdf AK-28, D-11): Kommentare und
     * Anmerkungen, ausgefuellte Formularfelder, Anhaenge oder Seiten mit seitenfuellendem Bild. Gestellt wird sie mit
     * {@link Dialoge#bestaetigtMitText(Rueckfrage, String)} und dem Text aus
     * {@link Texte#pdfNichtUebernommenFrage}; dieser Text hier ist der Vorgabetext ohne Zahlen.
     */
    PDF_NICHT_UEBERNOMMEN("Aus dieser PDF-Datei wird nur der Seitentext übernommen. Nicht übernommen sind Kommentare, "
            + "ausgefüllte Formularfelder, Anhänge und Seiten mit seitenfüllendem Bild. Fortfahren?"),
    /**
     * Vor jedem Speichern und jedem Kopieren für die KI aus einem Bild, als erste Rückfrage, nicht abschaltbar
     * (datei-import-screenshots D-11, D-28, AK-46). Der Text nennt weder Namen noch Inhalt.
     */
    TEXTERKENNUNG("Der Text stammt aus einer Texterkennung. Sie kann Text auslassen oder falsch lesen. "
            + "Haben Sie das Ergebnis mit dem Bild verglichen? Fortfahren?"),
    /**
     * Nur mit {@link Dialoge#erneutVersuchen(Rueckfrage)} zu stellen: "Erneut versuchen" (Standard) und
     * "Trotzdem beenden" statt "Ja" und "Abbrechen" (V-2).
     */
    ZWISCHENABLAGE_NICHT_GELEERT(Texte.ZWISCHENABLAGE_NICHT_GELEERT);

    private final String text;

    Rueckfrage(String text) {
        this.text = text;
    }

    /** Fester deutscher Fragetext. */
    public String text() {
        return text;
    }
}
