package de.skillshield.io;

/**
 * Die fertige Ausgabedatei im Arbeitsspeicher (datei-import-stufe1 5.1). Stuetzt sich auf D-10 (Speichern nur durch
 * die Schreibstelle, das Original bleibt unveraendert), D-12 (Zuordnung nur im Arbeitsspeicher) und die Grenzen G-5
 * (Eigenschaften entfernt) und G-6 (Rueckuebersetzung nur in der Sitzung).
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
