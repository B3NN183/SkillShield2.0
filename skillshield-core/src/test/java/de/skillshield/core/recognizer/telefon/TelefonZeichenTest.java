package de.skillshield.core.recognizer.telefon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.FindingType;
import org.junit.jupiter.api.Test;

/**
 * Zeichenklassen und Typ des Pakets (Plan telefonnummern-erkennung, Kapitel 1.8, OF-A5, T-3): Wortzeichen,
 * Leerzeichen (P-7), Trenner, Zeilenumbrueche, Vergleich ohne Beachtung der Gross-/Kleinschreibung (P-5) und der Typ
 * {@code TELEFON}.
 */
class TelefonZeichenTest {

    @Test
    void wortzeichen_buchstabeZifferKombinierendUnterstrich() {
        for (int cp : new int[] {'a', 'Z', '5', '_', 0xFC, 0xDF, 0x308, 0x660, 0xFF10, 0x1D400, 0x4E00}) {
            assertTrue(TelefonZeichen.istWortzeichen(cp), "Wortzeichen, Codepoint " + Integer.toHexString(cp));
        }
        for (int cp : new int[] {' ', '.', ',', ':', ';', '+', '-', '/', '(', ')', '"', '#', '@', '\\', '\t', '\n',
            0xA0, 0x1F600}) {
            assertFalse(TelefonZeichen.istWortzeichen(cp), "kein Wortzeichen, Codepoint " + Integer.toHexString(cp));
        }
    }

    @Test
    void asciiZiffer_nurNullBisNeun() {
        for (int c = '0'; c <= '9'; c++) {
            assertTrue(TelefonZeichen.istAsciiZiffer(c));
        }
        for (int c : new int[] {'/', ':', 'a', 0x660, 0xFF10, -1}) {
            assertFalse(TelefonZeichen.istAsciiZiffer(c));
        }
    }

    @Test
    void leerzeichen_p7_geschuetzteLeerzeichenZaehlenMit_tabulatorNicht() {
        for (int cp : new int[] {' ', 0xA0, 0x2007, 0x202F}) {
            assertTrue(TelefonZeichen.istLeerzeichen(cp), "Leerzeichen " + Integer.toHexString(cp));
            assertTrue(TelefonZeichen.istTrenner(cp), "Trenner " + Integer.toHexString(cp));
        }
        for (int cp : new int[] {'\t', '\n', '\r', 0x2003, 0x2009, 0x3000, 0x85, 0x2028}) {
            assertFalse(TelefonZeichen.istLeerzeichen(cp), "kein Leerzeichen " + Integer.toHexString(cp));
            assertFalse(TelefonZeichen.istTrenner(cp), "kein Trenner " + Integer.toHexString(cp));
        }
    }

    @Test
    void trenner_leerzeichenStrichSchraeg_nichtPunktKommaDoppelpunkt() {
        assertTrue(TelefonZeichen.istTrenner('-'));
        assertTrue(TelefonZeichen.istTrenner('/'));
        for (int cp : new int[] {'.', ',', ':', ';', '(', ')', '+', '_', '\\', 0x2013, 0x2011}) {
            assertFalse(TelefonZeichen.istTrenner(cp), "kein Trenner " + Integer.toHexString(cp));
        }
    }

    @Test
    void zeilenumbruch_lfCrNelLsPs() {
        for (int cp : new int[] {'\n', '\r', 0x85, 0x2028, 0x2029}) {
            assertTrue(TelefonZeichen.istZeilenumbruch(cp), "Zeilenumbruch " + Integer.toHexString(cp));
        }
        for (int cp : new int[] {' ', '\t', 0x0B, 0x0C, 0xA0, 'n'}) {
            assertFalse(TelefonZeichen.istZeilenumbruch(cp), "kein Zeilenumbruch " + Integer.toHexString(cp));
        }
    }

    @Test
    void vergleich_nurAbisZUndUeWerdenGefaltet_p5() {
        assertTrue(TelefonZeichen.gleichOhneGross('T', 't'));
        assertTrue(TelefonZeichen.gleichOhneGross('t', 't'));
        assertTrue(TelefonZeichen.gleichOhneGross('Z', 'z'));
        assertTrue(TelefonZeichen.gleichOhneGross((char) 0xDC, (char) 0xFC));
        assertTrue(TelefonZeichen.gleichOhneGross((char) 0xFC, (char) 0xFC));
        assertTrue(TelefonZeichen.gleichOhneGross('.', '.'));
        assertFalse(TelefonZeichen.gleichOhneGross('t', 'T'), "die Liste ist kleingeschrieben");
        assertFalse(TelefonZeichen.gleichOhneGross('a', 'b'));
        // kein Sonderfall fuer das grosse I mit Punkt, das scharfe S und das lange S
        assertFalse(TelefonZeichen.gleichOhneGross((char) 0x130, 'i'));
        assertFalse(TelefonZeichen.gleichOhneGross((char) 0x131, 'i'));
        assertFalse(TelefonZeichen.gleichOhneGross((char) 0x1E9E, (char) 0xDF));
        assertFalse(TelefonZeichen.gleichOhneGross((char) 0x17F, 's'));
        assertFalse(TelefonZeichen.gleichOhneGross((char) 0xC4, (char) 0xE4), "nur das U mit Umlaut wird gefaltet");
    }

    @Test
    void typ_telefon_namensformatUndEinordnung() {
        assertEquals("TELEFON", TelefonTypen.TELEFON.name());
        assertTrue(TelefonTypen.TELEFON.name().matches("[A-Z][A-Z0-9]{0,31}"));
        assertTrue(TelefonTypen.istTelefontyp(TelefonTypen.TELEFON));
        assertTrue(TelefonTypen.istTelefontyp(new FindingType("TELEFON")));
        assertFalse(TelefonTypen.istTelefontyp(FindingType.IP));
        assertFalse(TelefonTypen.istTelefontyp(new FindingType("TELEFON2")));
        NullPointerException e = assertThrows(NullPointerException.class, () -> TelefonTypen.istTelefontyp(null));
        assertEquals("type", e.getMessage());
    }
}
