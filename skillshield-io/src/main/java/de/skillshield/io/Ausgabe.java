package de.skillshield.io;

/**
 * Die fertige Ausgabedatei im Arbeitsspeicher (datei-import-stufe1 5.1).
 *
 * @param bytes          der vollstaendige Dateiinhalt
 * @param ersetzt        Zahl der ersetzten Stellen
 * @param stehenGeblieben Zahl der Funde, die an nicht ersetzbarer Stelle stehen blieben (Office; sonst 0)
 */
public record Ausgabe(byte[] bytes, int ersetzt, int stehenGeblieben) {

    /** Nur Laenge und Zahlen, nie Inhalt. */
    @Override
    public String toString() {
        return "Ausgabe[bytes=" + bytes.length + ", ersetzt=" + ersetzt + ", stehenGeblieben=" + stehenGeblieben + "]";
    }
}
