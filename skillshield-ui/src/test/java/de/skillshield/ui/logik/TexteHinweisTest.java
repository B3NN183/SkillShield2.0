package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Wortlaut der Hinweistexte nach dem Feature personennamen-erkennung (T-6; Anforderung D-16, AK-33 Nr. 1): Der
 * Dauerhinweis vor dem Kopieren sagt nicht mehr, dass Namen grundsaetzlich nicht erkannt werden, sondern nennt die
 * Einschraenkung (nur nach Anrede oder Stichwort); Telefonnummern nur nach Stichwort oder mit +49/0049. Er ist nicht
 * laenger als der Wortlaut davor (hoechstens 169 Zeichen). Der Hinweis zur Erkennung und der Leer-Text nach einem
 * Scan ohne Fund nennen dieselbe Einschraenkung fuer Namen. Die Umlaute stehen als {@code char} im Quelltext, damit
 * er ASCII bleibt.
 */
class TexteHinweisTest {

    private static final String UE = String.valueOf((char) 0xFC);
    private static final String AE = String.valueOf((char) 0xE4);

    /** Der verbindliche Wortlaut aus D-16 und AK-33 Nr. 1. */
    private static final String WORTLAUT = "Pr" + UE + "fen Sie den Text vor dem Kopieren. Namen werden nur nach "
            + "Anrede oder Stichwort erkannt (Herr, Melder:), Telefonnummern nur nach Stichwort (Tel.) oder mit "
            + "+49/0049.";

    /** Der Wortlaut davor (telefonnummern-erkennung D-13): Obergrenze fuer Zeichen und Breite. */
    private static final String WORTLAUT_DAVOR = "Pr" + UE + "fen Sie den Text vor dem Kopieren. Namen werden nicht "
            + "automatisch erkannt, Telefonnummern nur mit Stichwort davor (zum Beispiel Tel.) oder mit +49 "
            + "beziehungsweise 0049.";

    @Test
    void hinweisVorKopieren_hatGenauDenWortlautAusD16() {
        assertEquals(WORTLAUT, Texte.HINWEIS_VOR_KOPIEREN);
    }

    @Test
    void hinweisVorKopieren_istNichtLaengerAlsDerWortlautDavor() {
        // gezaehlt: 166 und 171 (die Anforderung nennt 167 und 169); verlangt ist "nicht laenger", hoechstens 169
        assertEquals(166, Texte.HINWEIS_VOR_KOPIEREN.length());
        assertEquals(171, WORTLAUT_DAVOR.length());
        assertTrue(Texte.HINWEIS_VOR_KOPIEREN.length() <= 169);
        assertTrue(Texte.HINWEIS_VOR_KOPIEREN.length() <= WORTLAUT_DAVOR.length());
    }

    @Test
    void hinweisVorKopieren_nenntNamenUndTelefon_aberBehauptetNichtMehrDenAlten() {
        String hinweis = Texte.HINWEIS_VOR_KOPIEREN;
        assertTrue(hinweis.contains("Namen") && hinweis.contains("Telefon"));
        assertFalse(hinweis.contains("Namen werden nicht automatisch erkannt"), "der alte Wortlaut ist weg");
        assertFalse(hinweis.contains("Namen und Telefonnummern werden nicht automatisch erkannt"));
        assertTrue(hinweis.contains("nur nach Anrede oder Stichwort"), "die Einschraenkung fuer Namen steht da");
        assertTrue(hinweis.contains("Herr") && hinweis.contains("Melder:"), "beide Beispiele stehen da");
        assertTrue(hinweis.contains("Telefonnummern nur nach Stichwort"), "die Einschraenkung fuer Telefon steht da");
        assertTrue(hinweis.contains("+49/0049"), "beide Landesvorwahlen stehen da");
        assertTrue(hinweis.startsWith("Pr" + UE + "fen Sie den Text vor dem Kopieren."));
    }

    @Test
    void hinweisErkennung_hatGenauDenWortlautAusD16_undNenntKeineTelefonnummern() {
        assertEquals("Die Erkennung ist nicht vollst" + AE + "ndig. Namen werden nur nach Anrede oder Stichwort "
                + "erkannt, Adressen noch nicht. Bitte pr" + UE + "fen Sie den Text und markieren Sie fehlende Stellen "
                + "von Hand.", Texte.HINWEIS_ERKENNUNG);
        assertFalse(Texte.HINWEIS_ERKENNUNG.contains("Telefon"));
        assertFalse(Texte.HINWEIS_ERKENNUNG.contains("Namen und Adressen werden noch nicht erkannt"));
    }

    @Test
    void leerNachScan_nenntDieEinschraenkungFuerNamen_nichtMehrDenAlten() {
        // P-11 (Freigabepunkt 4): kein ausgelieferter Text sagt, dass Namen ohne Einschraenkung nicht erkannt werden
        assertEquals("Keine Fundstelle erkannt. Das hei" + (char) 0xDF + "t nicht, dass der Text keine "
                + "personenbezogenen Daten enth" + AE + "lt: Namen werden nur nach Anrede oder Stichwort erkannt, "
                + "Adressen noch nicht. Bitte pr" + UE + "fen Sie den Text und markieren Sie fehlende Stellen von "
                + "Hand.", Texte.LEER_NACH_SCAN);
        assertFalse(Texte.LEER_NACH_SCAN.contains("Namen und Adressen werden noch nicht erkannt"));
    }

    @Test
    void nameDesHinweises_bleibtUnveraendert() {
        assertEquals("Hinweis vor dem Kopieren", Texte.NAME_HINWEIS_VOR_KOPIEREN);
    }
}
