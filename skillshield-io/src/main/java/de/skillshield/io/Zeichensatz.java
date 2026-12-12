package de.skillshield.io;

/**
 * Die Zeichensaetze der Textformate (D-6, G-8): UTF-8 ohne Kennung, UTF-8 mit Kennung am Dateianfang und
 * Windows-1252. Geschrieben wird immer im Zeichensatz, in dem gelesen wurde.
 */
public enum Zeichensatz {
    UTF8, UTF8_MIT_KENNUNG, WINDOWS_1252
}
