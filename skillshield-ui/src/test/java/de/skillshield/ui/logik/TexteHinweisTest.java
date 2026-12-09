package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Wortlaut der Hinweistexte nach dem Feature telefonnummern-erkennung (T-5; Anforderung D-13, AK-36 Nr. 1): Der
 * Dauerhinweis vor dem Kopieren sagt nicht mehr, dass Telefonnummern grundsaetzlich nicht erkannt werden, sondern nennt
 * die Einschraenkung (Stichwort davor oder +49 beziehungsweise 0049); der Hinweis zur Erkennung bleibt unveraendert und
 * nennt keine Telefonnummern. Die Umlaute stehen als {@code char} im Quelltext, damit er ASCII bleibt.
 */
class TexteHinweisTest {

    private static final String UE = String.valueOf((char) 0xFC);

    /** Der verbindliche Wortlaut aus D-13 und AK-36 Nr. 1. */
    private static final String WORTLAUT = "Pr" + UE + "fen Sie den Text vor dem Kopieren. Namen werden nicht "
            + "automatisch erkannt, Telefonnummern nur mit Stichwort davor (zum Beispiel Tel.) oder mit +49 "
            + "beziehungsweise 0049.";

    @Test
    void hinweisVorKopieren_hatGenauDenWortlautAusD13() {
        assertEquals(WORTLAUT, Texte.HINWEIS_VOR_KOPIEREN);
    }

    @Test
    void hinweisVorKopieren_nenntNamenUndTelefon_aberBehauptetNichtMehrDenAlten() {
        String hinweis = Texte.HINWEIS_VOR_KOPIEREN;
        assertTrue(hinweis.contains("Namen") && hinweis.contains("Telefon"));
        assertFalse(hinweis.contains("Namen und Telefonnummern werden nicht automatisch erkannt"),
                "der alte Wortlaut ist weg");
        assertTrue(hinweis.contains("Stichwort davor"), "die Einschraenkung steht da");
        assertTrue(hinweis.contains("+49") && hinweis.contains("0049"), "beide Landesvorwahlen stehen da");
        assertTrue(hinweis.startsWith("Pr" + UE + "fen Sie den Text vor dem Kopieren."));
    }

    @Test
    void hinweisErkennung_bleibtUnveraendert_undNenntKeineTelefonnummern() {
        assertEquals("Die Erkennung ist nicht vollst" + (char) 0xE4 + "ndig. Namen und Adressen werden noch nicht "
                + "erkannt. Bitte pr" + UE + "fen Sie den Text und markieren Sie fehlende Stellen von Hand.",
                Texte.HINWEIS_ERKENNUNG);
        assertFalse(Texte.HINWEIS_ERKENNUNG.contains("Telefon"));
    }

    @Test
    void nameDesHinweises_bleibtUnveraendert() {
        assertEquals("Hinweis vor dem Kopieren", Texte.NAME_HINWEIS_VOR_KOPIEREN);
    }
}
