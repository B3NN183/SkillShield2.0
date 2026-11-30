package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilLeserHilfen.MARKE;
import static de.skillshield.core.profil.ProfilLeserHilfen.zeichen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Paketinterne Bausteine: Zeichenklassen (Plan 1.4) und der Abschnitt. */
class ProfilInternTest {

    @Test
    void wortzeichen_sindBuchstabenZiffernUnterstrichBindestrichUndKombinierendeZeichen() {
        for (int cp : new int[] {'a', 'Z', '5', '_', '-', 0xE4, 0xDF, 0x4E2D, 0x301, 0x10400}) {
            assertTrue(ProfilZeichen.wortzeichen(cp), "Wortzeichen " + cp);
        }
        for (int cp : new int[] {' ', '\t', '.', ',', ';', ':', '/', '\\', '(', ')', '"', '\'', '*', '?', '#', '=',
            0xA0, 0x2003, 0x1F600, '[', ']', '@'}) {
            assertFalse(ProfilZeichen.wortzeichen(cp), "kein Wortzeichen " + cp);
        }
    }

    @Test
    void faltung_istEineZuordnungJeCodepoint_ohneLaengenaenderung() {
        assertEquals("abc", ProfilZeichen.falte("ABC"));
        assertEquals(zeichen(0xF6) + zeichen(0xDF), ProfilZeichen.falte(zeichen(0xD6) + zeichen(0xDF)));
        // G-11: das Eszett bleibt unveraendert und ist nicht SS
        assertEquals(zeichen(0xDF), ProfilZeichen.falte(zeichen(0xDF)));
        assertFalse(ProfilZeichen.falte("GR" + zeichen(0xD6) + "SSE").equals(ProfilZeichen.falte("Gr" + zeichen(0xF6)
                + zeichen(0xDF) + "e")));
        assertEquals("i", ProfilZeichen.falte(zeichen(0x130)));
        assertEquals(zeichen(0x10428), ProfilZeichen.falte(zeichen(0x10400)));
        assertEquals("", ProfilZeichen.falte(""));
        String lang = "AbC" + zeichen(0x1F600) + zeichen(0x10400);
        assertEquals(ProfilZeichen.laenge(lang), ProfilZeichen.laenge(ProfilZeichen.falte(lang)));
    }

    @Test
    void grossZeichen_sindGrossbuchstabenZiffernUnterstrichBindestrich() {
        for (int cp : new int[] {'A', 'Z', 0xC4, '0', '9', '_', '-'}) {
            assertTrue(ProfilZeichen.grossZeichen(cp), "gross " + cp);
        }
        for (int cp : new int[] {'a', 0xE4, 0xDF, '.', ' '}) {
            assertFalse(ProfilZeichen.grossZeichen(cp), "nicht gross " + cp);
        }
    }

    @Test
    void trimmen_entferntNurLeerzeichenUndTabulator() {
        assertEquals("a b", ProfilZeichen.trimmen(" \t a b \t "));
        assertEquals("", ProfilZeichen.trimmen(" \t "));
        assertEquals(zeichen(0xA0) + "a", ProfilZeichen.trimmen(" " + zeichen(0xA0) + "a"));
        assertEquals(zeichen(0x2003), ProfilZeichen.trimmen(zeichen(0x2003)));
        assertEquals("a", ProfilZeichen.trimmen("a"));
    }

    @Test
    void namenszeichenUndLaenge() {
        assertTrue(ProfilZeichen.nurNamenszeichen("Mein Name-2"));
        assertFalse(ProfilZeichen.nurNamenszeichen("a_b"));
        assertFalse(ProfilZeichen.nurNamenszeichen("a<b"));
        assertTrue(ProfilZeichen.nurWortzeichen("a_b-c"));
        assertFalse(ProfilZeichen.nurWortzeichen("a b"));
        assertEquals(2, ProfilZeichen.laenge(zeichen(0x10400) + "a"));
        assertTrue(ProfilZeichen.musterPlatzhalter('*') && ProfilZeichen.musterPlatzhalter('?')
                && ProfilZeichen.musterPlatzhalter('#') && !ProfilZeichen.musterPlatzhalter('a'));
    }

    @Test
    void abschnitt_istUnveraenderlich_undToStringNenntKeinenInhalt() {
        List<String> woerter = new ArrayList<>(List.of(MARKE));
        Set<String> kontext = Set.of(MARKE.toLowerCase(java.util.Locale.ROOT));
        Abschnitt a = new Abschnitt(MARKE.toUpperCase(java.util.Locale.ROOT), Abschnitt.SICHER,
                Abschnitt.Schreibweise.GENAU, kontext, Set.of(), MARKE, woerter, List.of(), List.of());
        woerter.add("x");
        assertEquals(1, a.woerter().size());
        assertEquals(1, a.eintraege());
        assertThrows(UnsupportedOperationException.class, () -> a.woerter().add("y"));
        assertThrows(UnsupportedOperationException.class, () -> a.kontext().add("y"));
        assertEquals("Abschnitt[eintraege=1]", a.toString());
        assertEquals(0.95, Abschnitt.SICHER);
        assertEquals(0.80, Abschnitt.WAHRSCHEINLICH);
        assertEquals(0.50, Abschnitt.FRAGLICH);
    }
}
