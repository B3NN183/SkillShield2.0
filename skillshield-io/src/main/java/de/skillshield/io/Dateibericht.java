package de.skillshield.io;

import java.util.Optional;

/**
 * Der Bericht nach dem Laden (AK-7): nur Format, Zeichensatz und Zahlen, nie Inhalt, Namen oder Pfade (D-11, D-13).
 * Bei den Textformaten ist die ganze Datei eine Einheit (D-4); die Zahlen fuer Eigenschaften und Ausgeblendetes gibt
 * es dort nicht (0). Der Bericht benennt den Zeichensatz (D-6, G-8), die entfernten Eigenschaften (D-7, G-5) und,
 * dass Zahlen in Excel-Zellen nicht geprueft werden (G-2).
 *
 * @param format               das Format
 * @param zeichensatz          bei Textformaten der Zeichensatz, sonst leer
 * @param einheiten            Zahl der Einheiten
 * @param eigenschaften        Zahl der Eigenschaften, die beim Speichern entfernt werden (Office)
 * @param ausgeblendeteBlaetter Zahl ausgeblendeter Blaetter (xlsx)
 * @param ausgeblendeteZeilen  Zahl ausgeblendeter Zeilen (xlsx)
 * @param ausgeblendeteSpalten Zahl ausgeblendeter Spalten (xlsx)
 */
public record Dateibericht(Dateiformat format, Optional<Zeichensatz> zeichensatz, int einheiten, int eigenschaften,
        int ausgeblendeteBlaetter, int ausgeblendeteZeilen, int ausgeblendeteSpalten) {
}
