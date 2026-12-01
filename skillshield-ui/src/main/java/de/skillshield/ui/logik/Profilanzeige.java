package de.skillshield.ui.logik;

/**
 * Anzeige des Profilzustands in der Statuszeile (profil-grundlage, D-12, AK-49, AK-50): Text der Zeile und
 * Kurzinfo (Tooltip und zugängliche Beschreibung, leer, wenn es keine gibt). Beide Texte entstehen nur aus
 * {@link Texte}, Zahlen und - im Zustand "geladen" - dem Profilnamen und der Prüfsumme; nie aus Einträgen, Typnamen,
 * Kontextwörtern oder Zeilen der Datei.
 *
 * @param text     der Text der Statuszeile
 * @param kurzinfo die Kurzinfo, leer, wenn es keine gibt
 */
public record Profilanzeige(String text, String kurzinfo) {

    /** Nie der Text: Der Profilname gehört nicht in Logs (D-14). */
    @Override
    public String toString() {
        return "Profilanzeige";
    }
}
