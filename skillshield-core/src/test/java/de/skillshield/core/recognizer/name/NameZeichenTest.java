package de.skillshield.core.recognizer.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Zeichenklassen des Namen-Erkenners (Plan personennamen-erkennung, Kapitel 1.8, OF-A6, AK-29): Wortzeichen,
 * Luecken, Zeilenumbrueche, Faltung ohne {@code Locale} und der Vergleich am Wortanfang. Die Sonderzeichen entstehen
 * aus Zahlen, nie als Literal.
 */
class NameZeichenTest {

    private static final char UE_GROSS = (char) 0xDC;
    private static final char UE_KLEIN = (char) 0xFC;
    private static final char AE_GROSS = (char) 0xC4;
    private static final char OE_GROSS = (char) 0xD6;

    @Test
    void wortzeichen_buchstabeZiffernUnterstrichUndKombinierendes() {
        assertTrue(NameZeichen.istWortzeichen('a'));
        assertTrue(NameZeichen.istWortzeichen('Z'));
        assertTrue(NameZeichen.istWortzeichen('7'));
        assertTrue(NameZeichen.istWortzeichen('_'));
        assertTrue(NameZeichen.istWortzeichen(UE_KLEIN));
        assertTrue(NameZeichen.istWortzeichen(0x308), "kombinierendes Trema");
        assertTrue(NameZeichen.istWortzeichen(0x1D7D8), "Ziffer ausserhalb der Grundebene");
        assertFalse(NameZeichen.istWortzeichen(' '));
        assertFalse(NameZeichen.istWortzeichen('-'));
        assertFalse(NameZeichen.istWortzeichen('.'));
        assertFalse(NameZeichen.istWortzeichen('@'));
        assertFalse(NameZeichen.istWortzeichen(0x1F600), "Emoji");
    }

    @Test
    void zeilenumbrueche_lfCrNelUndDieUnicodeUmbrueche() {
        for (int cp : new int[] {'\n', '\r', 0x85, 0x2028, 0x2029}) {
            assertTrue(NameZeichen.istZeilenumbruch(cp), "Umbruch " + cp);
        }
        assertFalse(NameZeichen.istZeilenumbruch(' '));
        assertFalse(NameZeichen.istZeilenumbruch('\t'));
        assertFalse(NameZeichen.istZeilenumbruch(0x0B), "vertikaler Tabulator");
    }

    @Test
    void lueckenzeichen_leerzeichenGeschuetztesUndSchmalesLeerzeichen_tabNurMitSchalter() {
        assertTrue(NameZeichen.istLueckenzeichen(' ', false));
        assertTrue(NameZeichen.istLueckenzeichen(0xA0, false));
        assertTrue(NameZeichen.istLueckenzeichen(0x202F, false));
        assertFalse(NameZeichen.istLueckenzeichen('\t', false), "Tab ist hinter einer Anrede keine Luecke (G-15)");
        assertTrue(NameZeichen.istLueckenzeichen('\t', true));
        assertFalse(NameZeichen.istLueckenzeichen('\n', true), "kein Zeilenumbruch in der Luecke");
        assertFalse(NameZeichen.istLueckenzeichen(0x2007, true), "nur die drei Leerzeichen des Plans");
    }

    @Test
    void gross_grossUndTitelbuchstabe() {
        assertTrue(NameZeichen.istGross('A'));
        assertTrue(NameZeichen.istGross(UE_GROSS));
        assertTrue(NameZeichen.istGross(0x1C5), "Titelbuchstabe");
        assertFalse(NameZeichen.istGross('a'));
        assertFalse(NameZeichen.istGross('3'));
        assertFalse(NameZeichen.istGross(0x5D0), "hebraeischer Buchstabe ohne Grossschreibung");
    }

    @Test
    void falte_nurAsciiUndDieDreiUmlaute_keinLocale() {
        assertEquals('a', NameZeichen.falte('A'));
        assertEquals('z', NameZeichen.falte('Z'));
        assertEquals(UE_KLEIN, NameZeichen.falte(UE_GROSS));
        assertEquals((char) 0xE4, NameZeichen.falte(AE_GROSS));
        assertEquals((char) 0xF6, NameZeichen.falte(OE_GROSS));
        assertEquals('1', NameZeichen.falte('1'));
        assertEquals((char) 0x130, NameZeichen.falte((char) 0x130), "I mit Punkt wird nicht gefaltet");
        assertEquals((char) 0x1E9E, NameZeichen.falte((char) 0x1E9E), "scharfes S gross wird nicht gefaltet");
        assertEquals((char) 0xDF, NameZeichen.falte((char) 0xDF));
    }

    @Test
    void beginntMit_faltetNurDenText_undPrueftDieGrenzen() {
        assertTrue(NameZeichen.beginntMit("HERR x", 0, "herr"));
        assertTrue(NameZeichen.beginntMit("a Herr", 2, "herr"));
        assertTrue(NameZeichen.beginntMit("Herr", 0, "herr"), "genau am Textende");
        assertFalse(NameZeichen.beginntMit("Her", 0, "herr"), "Eintrag laenger als der Rest");
        assertFalse(NameZeichen.beginntMit("Herr", 1, "herr"));
        assertFalse(NameZeichen.beginntMit("H" + (char) 0x130 + "rr", 0, "hirr"), "I mit Punkt passt nie auf i");
        assertTrue(NameZeichen.beginntMit("PR" + UE_GROSS + "F", 0, "pr" + UE_KLEIN + "f"));
    }
}
