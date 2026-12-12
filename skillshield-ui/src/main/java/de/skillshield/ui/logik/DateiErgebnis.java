package de.skillshield.ui.logik;

import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Rueckgabe;

/**
 * Das Ergebnis eines {@link DateiAuftrag}: je nach Art die geladene Datei, die Rückübersetzung oder nur die Zahl der
 * ersetzten Stellen. Es hält Text (Klartext oder Pseudonyme) im Arbeitsspeicher; {@link #toString()} nennt nur Zahlen.
 *
 * @param datei     die geladene Datei (Art {@code LADEN}), sonst {@code null}
 * @param rueckgabe die Rückübersetzung (Art {@code UEBERSETZEN}), sonst {@code null}
 * @param stellen   Zahl der ersetzten Stellen (Art {@code SPEICHERN}, {@code SCHREIBEN})
 * @param csvStellen Zahl der Werte mit Trennzeichen, Anführungszeichen oder Zeilenumbruch (Art {@code UEBERSETZEN})
 */
public record DateiErgebnis(GeladeneDatei datei, Rueckgabe rueckgabe, int stellen, int csvStellen) {

    /** Nur Zahlen, nie Text. */
    @Override
    public String toString() {
        return "DateiErgebnis[datei=" + (datei != null) + ", rueckgabe=" + (rueckgabe != null) + ", stellen="
                + stellen + ", csvStellen=" + csvStellen + "]";
    }
}
