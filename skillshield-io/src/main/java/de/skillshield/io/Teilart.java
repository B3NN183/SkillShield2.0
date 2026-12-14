package de.skillshield.io;

/**
 * Die Teilart bei {@link Ablehnung#NICHT_GEPRUEFT} (M-13, datei-import-stufe1 D-13). In T-2 wird sie noch nie
 * benutzt; die Office-Formate folgen ab T-4. Die Teilarten folgen D-7 (Positivliste); Grenzen: G-1, G-10, G-19, G-24,
 * G-34, G-35, G-42, G-45 bis G-49.
 */
public enum Teilart {
    BILDER, KOMMENTARE, AENDERUNGEN, FORMELN, OBJEKTE, EXTERNE_VERWEISE, SONSTIGES,
    /** Dynamische PDF-Formulare (XFA); datei-import-pdf D-21, N-14. */
    FORMULARE_XFA
}
