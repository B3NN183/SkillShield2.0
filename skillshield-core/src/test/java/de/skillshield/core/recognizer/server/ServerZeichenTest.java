package de.skillshield.core.recognizer.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests der Zeichenklassen von {@link ServerZeichen} (Plan server-hosts-erkennung, Kapitel 1.9). */
class ServerZeichenTest {

    @Test
    void wortzeichen_buchstabeZiffernUndKombinierendeZeichen() {
        assertTrue(ServerZeichen.istWortzeichen('a'));
        assertTrue(ServerZeichen.istWortzeichen('7'));
        assertTrue(ServerZeichen.istWortzeichen(0xFC));
        assertTrue(ServerZeichen.istWortzeichen(0x301), "kombinierender Akzent");
        assertTrue(ServerZeichen.istWortzeichen(0x4E2D), "CJK-Zeichen");
        assertFalse(ServerZeichen.istWortzeichen(':'));
        assertFalse(ServerZeichen.istWortzeichen('.'));
        assertFalse(ServerZeichen.istWortzeichen('_'));
        assertFalse(ServerZeichen.istWortzeichen(' '));
        assertFalse(ServerZeichen.istWortzeichen(0x1F600), "Emoji");
    }

    @Test
    void asciiKlassen() {
        assertTrue(ServerZeichen.istAsciiZiffer('0') && ServerZeichen.istAsciiZiffer('9'));
        assertFalse(ServerZeichen.istAsciiZiffer(0x661), "arabisch-indische Ziffer");
        assertTrue(ServerZeichen.istAsciiBuchstabe('a') && ServerZeichen.istAsciiBuchstabe('Z'));
        assertFalse(ServerZeichen.istAsciiBuchstabe(0xFC));
        assertTrue(ServerZeichen.istAsciiBuchstabeOderZiffer('5') && ServerZeichen.istAsciiBuchstabeOderZiffer('q'));
        assertFalse(ServerZeichen.istAsciiBuchstabeOderZiffer('-'));
    }

    @Test
    void hexziffern_nurAsciiAbisFUndZiffern() {
        for (char c : "0123456789abcdefABCDEF".toCharArray()) {
            assertTrue(ServerZeichen.istHexziffer(c));
        }
        assertFalse(ServerZeichen.istHexziffer('g'));
        assertFalse(ServerZeichen.istHexziffer('G'));
        assertFalse(ServerZeichen.istHexziffer(':'));
        assertFalse(ServerZeichen.istHexziffer(0xFF21), "vollbreites A");
    }

    @Test
    void asciiKlein_keineLocaleKeinSonderfall() {
        assertEquals('a', ServerZeichen.asciiKlein('A'));
        assertEquals('z', ServerZeichen.asciiKlein('Z'));
        assertEquals('a', ServerZeichen.asciiKlein('a'));
        assertEquals('1', ServerZeichen.asciiKlein('1'));
        assertEquals(0x130, ServerZeichen.asciiKlein(0x130), "I mit Punkt bleibt");
        assertEquals(0x212A, ServerZeichen.asciiKlein(0x212A), "Kelvin-Zeichen bleibt");
    }

    @Test
    void zeilenumbruchUndLeerraum() {
        for (int cp : new int[] {'\n', '\r', 0x85, 0x2028, 0x2029}) {
            assertTrue(ServerZeichen.istZeilenumbruch(cp));
            assertFalse(ServerZeichen.istLeerraum(cp), "ein Zeilenumbruch ist kein Leerraum");
        }
        for (int cp : new int[] {' ', '\t', 0xA0, 0x2009, 0x202F}) {
            assertTrue(ServerZeichen.istLeerraum(cp));
            assertFalse(ServerZeichen.istZeilenumbruch(cp));
        }
        assertFalse(ServerZeichen.istLeerraum('a'));
    }
}
