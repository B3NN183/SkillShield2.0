package de.skillshield.io;

import de.skillshield.core.reidentify.UnresolvedPlaceholder;
import java.util.List;

/**
 * Das Ergebnis der Rueckuebersetzung einer Datei (datei-import-stufe1 5.1, AK-61): der Text, die nicht aufgeloesten
 * Platzhalter, die Zahl aller erkannten Platzhalter und die fertige Ausgabedatei im Arbeitsspeicher.
 *
 * @param text            der zurueckuebersetzte Text (Textformate: der ganze Text)
 * @param offen           die Platzhalter, die nicht aufgeloest wurden
 * @param platzhalterGesamt Zahl aller erkannten Platzhalter (aufgeloeste, unbekannte und beschaedigte)
 * @param bytes           der vollstaendige Dateiinhalt der Ausgabe
 */
public record Rueckgabe(String text, List<UnresolvedPlaceholder> offen, int platzhalterGesamt, byte[] bytes) {

    /** Nur Zahlen, nie Inhalt. */
    @Override
    public String toString() {
        return "Rueckgabe[zeichen=" + text.length() + ", offen=" + offen.size() + ", platzhalterGesamt="
                + platzhalterGesamt + ", bytes=" + bytes.length + "]";
    }
}
