package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Die reine Namensregel (datei-import-stufe1 T-2; AK-50): zulaessige und unzulaessige Namen, Endung anhaengen. */
class DateinameTest {

    @Test
    void gewoehnlicheNamenSindZulaessig() {
        for (String name : List.of("pseudonymisiert.txt", "a", "Bericht Dezember.md", "a.b.c.csv", "übersicht.log",
                "x-y_z (2).txt", "console.txt", "comx.txt", "COM10.txt", "COM0.txt", "LPT.txt", "auxiliar.txt",
                "nul-datei.txt", "CONST.txt", ".verborgen", "a b")) {
            assertTrue(Dateiname.zulaessig(name), "Fall " + name.length());
        }
    }

    @Test
    void leereNamenUndNullSindUnzulaessig() {
        assertFalse(Dateiname.zulaessig(null));
        assertFalse(Dateiname.zulaessig(""));
    }

    @Test
    void jedesDerVerbotenenZeichenSperrtDenNamen() {
        for (char c : "<>:\"|?*/\\".toCharArray()) {
            assertFalse(Dateiname.zulaessig("a" + c + "b.txt"), "Zeichen " + (int) c);
        }
        for (int c = 0; c < 0x20; c++) {
            assertFalse(Dateiname.zulaessig("a" + (char) c + "b.txt"), "Steuerzeichen " + c);
        }
        assertFalse(Dateiname.zulaessig("a\u007Fb.txt"));
        assertFalse(Dateiname.zulaessig("a\u0085b.txt"));
        // Datenstrom: Doppelpunkt hinter dem Namen
        assertFalse(Dateiname.zulaessig("datei.txt:strom"));
    }

    @Test
    void punktOderLeerzeichenAmEndeSperrenDenNamen() {
        for (String name : List.of("a.", "a.txt.", "a ", "a.txt ", ".", "..", " ", "a. ", "a .")) {
            assertFalse(Dateiname.zulaessig(name), "Fall " + name.length());
        }
    }

    @Test
    void geraetenamenSindGesperrt_auchMitEndungUndInJederSchreibweise() {
        List<String> staemme = List.of("CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$", "COM1", "COM5", "COM9", "LPT1",
                "LPT7", "LPT9", "COM¹", "COM²", "LPT³");
        for (String stamm : staemme) {
            for (String name : List.of(stamm, stamm.toLowerCase(java.util.Locale.ROOT), stamm + ".txt",
                    stamm + ".tar.gz", stamm + " .txt", stamm.toLowerCase(java.util.Locale.ROOT) + ".csv")) {
                assertFalse(Dateiname.zulaessig(name), "Geraetename " + stamm + " Variante " + name.length());
            }
        }
    }

    @Test
    void mitEndungHaengtAnWoSieFehlt_undBehaeltDieSchreibweiseDerGleichenEndung() throws DateiAbgelehnt {
        assertEquals("pseudonymisiert.txt", Dateiname.mitEndung("pseudonymisiert", "txt"));
        assertEquals("pseudonymisiert.txt", Dateiname.mitEndung("pseudonymisiert.txt", "txt"));
        assertEquals("Bericht.TXT", Dateiname.mitEndung("Bericht.TXT", "txt"));
        assertEquals("a.b.csv", Dateiname.mitEndung("a.b.csv", "csv"));
        assertEquals("Bericht Dezember.md", Dateiname.mitEndung("Bericht Dezember", "md"));
    }

    @Test
    void mitEndungLehntAndereEndungenUndUnzulaessigeNamenAbM16() {
        for (String name : List.of("a.md", "a.exe", "a.txt.exe", "archiv.v2", ".verborgen", "a.", "a.txt.", "a .",
                "CON", "NUL.txt", "aux", "a:b", "a?", "", "a.TXTX", "a. txt", ".txt", ".TXT")) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateiname.mitEndung(name, "txt"),
                    "Fall " + name.length());
            assertEquals(Ablehnung.ZIEL, e.grund(), "Fall " + name.length());
        }
        DateiAbgelehnt leer = assertThrows(DateiAbgelehnt.class, () -> Dateiname.mitEndung(null, "txt"));
        assertEquals(Ablehnung.ZIEL, leer.grund());
    }

    @Test
    void mitEndungIstStrengerAlsZulaessig_einNameMitFuehrendemPunktIstNurAlsQuelleZulaessig() {
        for (String name : List.of(".verborgen", ".txt", ".a.txt")) {
            assertTrue(Dateiname.zulaessig(name), name.length() + " zulaessig");
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateiname.mitEndung(name, "txt"));
            assertEquals(Ablehnung.ZIEL, e.grund(), name.length() + " als Ausgabename");
        }
    }

    @Test
    void einFremdzeichenGiltNichtAlsGleicheEndung() {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateiname.mitEndung("a.cſv", "csv"));
        assertEquals(Ablehnung.ZIEL, e.grund());
    }
}
