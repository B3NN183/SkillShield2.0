package de.skillshield.core.profil;

import java.util.Objects;

/**
 * Ein Fehler der Profilpruefung: Zeilennummer und Fehlerart, nie Dateiinhalt (D-9, D-14). Die Zeilennummer zaehlt ab
 * 1; {@code 0} steht fuer einen Dateifehler ohne Zeilennummer ({@link Fehlerart#dateiweit()}). Das
 * {@code toString()} ist das des Records und enthaelt nur die Zahl und den Namen der Fehlerart.
 *
 * @param zeile Zeilennummer ab 1, bei einem Dateifehler 0
 * @param art   die Fehlerart
 */
public record ProfilFehler(int zeile, Fehlerart art) {

    /**
     * Prueft die Angaben.
     *
     * @throws NullPointerException     wenn {@code art} {@code null} ist (Meldung {@code art})
     * @throws IllegalArgumentException wenn die Zeilennummer nicht zur Fehlerart passt: Dateifehler haben 0, alle
     *                                  anderen mindestens 1
     */
    public ProfilFehler {
        Objects.requireNonNull(art, "art");
        if (art.dateiweit() ? zeile != 0 : zeile < 1) {
            throw new IllegalArgumentException("zeile");
        }
    }
}
