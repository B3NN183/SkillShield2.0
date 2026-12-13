package de.skillshield.ui.logik;

import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Rueckgabe;

/**
 * Das Ergebnis eines {@link DateiAuftrag}: je nach Art die geladene Datei, die Rückübersetzung oder nur die Zahl der
 * ersetzten Stellen. Es hält Text (Klartext oder Pseudonyme) im Arbeitsspeicher; {@link #toString()} nennt nur Zahlen
 * (D-11, D-13). Die Zuordnung der Rückübersetzung bleibt im Arbeitsspeicher (D-12, G-6); Funde an nicht ersetzbaren
 * Stellen zählt {@code stehenGeblieben} (D-8, G-37); Werte mit CSV-Zeichen zählt {@code csvStellen} (G-16).
 *
 * @param datei           die geladene Datei (Art {@code LADEN}), sonst {@code null}
 * @param rueckgabe       die Rückübersetzung (Art {@code UEBERSETZEN}), sonst {@code null}
 * @param stellen         Zahl der ersetzten Stellen (Art {@code SPEICHERN}, {@code SCHREIBEN})
 * @param csvStellen      Zahl der Werte mit Trennzeichen, Anführungszeichen oder Zeilenumbruch (Art
 *                        {@code UEBERSETZEN})
 * @param stehenGeblieben Zahl der Funde, die der Anwender abgewählt hat und die an einer nicht ersetzbaren Stelle der
 *                        Datei stehen blieben (Art {@code SPEICHERN}, nur Office, AK-34)
 */
public record DateiErgebnis(GeladeneDatei datei, Rueckgabe rueckgabe, int stellen, int csvStellen,
        int stehenGeblieben) {

    /** Ein Ergebnis ohne stehen gebliebene Funde. */
    public DateiErgebnis(GeladeneDatei datei, Rueckgabe rueckgabe, int stellen, int csvStellen) {
        this(datei, rueckgabe, stellen, csvStellen, 0);
    }

    /** Nur Zahlen, nie Text. */
    @Override
    public String toString() {
        return "DateiErgebnis[datei=" + (datei != null) + ", rueckgabe=" + (rueckgabe != null) + ", stellen="
                + stellen + ", csvStellen=" + csvStellen + ", stehenGeblieben=" + stehenGeblieben + "]";
    }
}
