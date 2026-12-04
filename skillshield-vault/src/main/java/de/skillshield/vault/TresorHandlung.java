package de.skillshield.vault;

/**
 * Die Handlungen, die die Statuszeile je Zustand anbieten darf (tresor-grundlage T-4, D-8, D-12, Plan 1.4,
 * {@link Tresor#handlungen()}). Es gelten die Zustaende der Datei: "ohne Tresor fortgefahren" aendert das Angebot
 * nicht.
 */
public enum TresorHandlung {
    /** Nur ohne Tresordatei. */
    EINRICHTEN,
    /** Bei gesperrtem Tresor. */
    ENTSPERREN,
    /** Nur bei entsperrtem Tresor. */
    PASSWORT_AENDERN,
    /** In jedem Zustand ausser "kein Tresor"; die Bestaetigung holt die Oberflaeche. */
    ZURUECKSETZEN
}
