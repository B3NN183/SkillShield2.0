package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * [L] Abgleich der geladenen Sprachen (datei-import-screenshots T-8; N-15 Nr. 4; AK-16, AK-32): genau {@code deu} und
 * {@code eng}, in beliebiger Reihenfolge; alles andere nennt die fehlende Sprache.
 */
class SprachPruefungTest {

    @Test
    void genauDeuUndEng_inJederReihenfolge_istInOrdnung() {
        assertEquals(0, SprachPruefung.fehlende(List.of("deu", "eng")));
        assertEquals(0, SprachPruefung.fehlende(List.of("eng", "deu")));
    }

    @Test
    void nurEng_nenntDeu() {
        assertEquals(SprachPruefung.DEU, SprachPruefung.fehlende(List.of("eng")));
    }

    @Test
    void nurDeu_nenntEng() {
        assertEquals(SprachPruefung.ENG, SprachPruefung.fehlende(List.of("deu")));
    }

    @Test
    void keineSprache_nenntBeide() {
        assertEquals(SprachPruefung.BEIDE, SprachPruefung.fehlende(List.of()));
    }

    @Test
    void einFremdesModellDazu_istNichtInOrdnung() {
        assertEquals(SprachPruefung.BEIDE, SprachPruefung.fehlende(List.of("deu", "eng", "osd")));
    }

    @Test
    void einFremdesModellStattEiner_nenntDieFehlende() {
        assertEquals(SprachPruefung.ENG, SprachPruefung.fehlende(List.of("deu", "osd")));
    }

    @Test
    void doppelteEintraege_sindNichtInOrdnung() {
        assertEquals(SprachPruefung.BEIDE, SprachPruefung.fehlende(List.of("deu", "deu", "eng")));
        assertEquals(SprachPruefung.ENG, SprachPruefung.fehlende(List.of("deu", "deu")));
    }

    @Test
    void grossUndKleinschreibungZaehlt_dieNamenSindFest() {
        assertEquals(SprachPruefung.BEIDE, SprachPruefung.fehlende(List.of("DEU", "ENG")));
    }

    @Test
    void dieWerteDerZahlSindEins_Zwei_Drei() {
        assertEquals(1, SprachPruefung.DEU);
        assertEquals(2, SprachPruefung.ENG);
        assertEquals(3, SprachPruefung.BEIDE);
    }
}
