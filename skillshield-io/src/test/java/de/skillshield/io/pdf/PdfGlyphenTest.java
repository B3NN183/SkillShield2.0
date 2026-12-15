package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Die Glyphen- und Zeichenregeln ohne Bibliothek (datei-import-pdf T-5, N-37; D-19, D-20, N-6, N-33, G-77, G-85):
 * unlesbare Zuordnungen, Zeichen mit Rest-Leerraum, von der Bibliothek umgeformte Zeichen, Zeilen mit Trennstrich
 * und die Zaehler einer Seite. Alle Zeichen stehen als Codepunkte im Test, es gibt keinen Text und keine Datei.
 */
class PdfGlyphenTest {

    private static String z(int... codepoints) {
        return new String(codepoints, 0, codepoints.length);
    }

    @Test
    void unlesbarIstKeineZuordnungLeerOderNurErsatzUndPrivaterBereich() {
        assertTrue(PdfGlyphen.unlesbar(null));
        assertTrue(PdfGlyphen.unlesbar(""));
        assertTrue(PdfGlyphen.unlesbar(z(0xFFFD)));
        assertTrue(PdfGlyphen.unlesbar(z(0xFFFE)));
        assertTrue(PdfGlyphen.unlesbar(z(0xFFFF)));
        assertTrue(PdfGlyphen.unlesbar(z(0xE000)));
        assertTrue(PdfGlyphen.unlesbar(z(0xF8FF)));
        assertTrue(PdfGlyphen.unlesbar(z(0xF0000)), "Ebene 15");
        assertTrue(PdfGlyphen.unlesbar(z(0x10FFFF)), "Ebene 16");
        assertTrue(PdfGlyphen.unlesbar(z(0xE000, 0xFFFD)), "nur unlesbare Zeichen");
        assertFalse(PdfGlyphen.unlesbar("a"));
        assertFalse(PdfGlyphen.unlesbar(z(0xDFFF, 0xE000)), "ein gueltiges Zeichen genuegt");
        assertFalse(PdfGlyphen.unlesbar(z(0xF900)), "knapp ueber dem privaten Bereich");
        assertFalse(PdfGlyphen.unlesbar(z(0xDFFF)));
        assertFalse(PdfGlyphen.unlesbar(" "), "ein Leerzeichen ist lesbar (aber kein Text)");
    }

    @Test
    void einNichtLeerraumZeichenMachtDieSeiteZurSeiteMitText() {
        assertTrue(PdfGlyphen.mitNichtLeerraum("a"));
        assertTrue(PdfGlyphen.mitNichtLeerraum(" a "));
        assertFalse(PdfGlyphen.mitNichtLeerraum(" "));
        assertFalse(PdfGlyphen.mitNichtLeerraum(z(0xA0, 0x2003, 0x09, 0x0A)));
        assertFalse(PdfGlyphen.mitNichtLeerraum(""));
    }

    @Test
    void umgeformtZaehltNurWasDieBibliothekWirklichUmformt() {
        assertEquals(1, PdfGlyphen.umgeformt(z(0xFB01)), "Ligatur fi");
        assertEquals(1, PdfGlyphen.umgeformt(z(0xFB50)), "arabische Darstellungsform");
        assertEquals(1, PdfGlyphen.umgeformt(z(0xFE70)));
        assertEquals(1, PdfGlyphen.umgeformt(z(0x202E)), "Richtungszeichen");
        assertEquals(0, PdfGlyphen.umgeformt(z(0xFEFF)), "U+FEFF zaehlt nur als entfernt (N-33)");
        assertEquals(0, PdfGlyphen.umgeformt("abc"));
        assertEquals(0, PdfGlyphen.umgeformt(z(0xFB1D - 0x100)), "ausserhalb der Bereiche");
        assertEquals(3, PdfGlyphen.umgeformt(z(0xFB00, 'x', 0xFB02, 0x202E)));
        assertEquals(0, PdfGlyphen.umgeformt(""));
        assertEquals(0, PdfGlyphen.umgeformt(z(0xFE00)), "Variationsselektor ist keine Praesentationsform");
    }

    @Test
    void dieZeilenMitTrennstrichAmEndeWerdenVorDerBereinigungGezaehlt() {
        assertEquals(1, PdfGlyphen.trennstrichZeilen("dbsrv-\nora01"));
        assertEquals(1, PdfGlyphen.trennstrichZeilen("a-\nb"));
        assertEquals(1, PdfGlyphen.trennstrichZeilen("wort" + z(0x2010) + "\nteil"));
        assertEquals(1, PdfGlyphen.trennstrichZeilen("wort" + z(0x2011) + "\nteil"));
        assertEquals(1, PdfGlyphen.trennstrichZeilen("wort" + z(0xAD) + "\nteil"), "weicher Trennstrich am Ende");
        assertEquals(1, PdfGlyphen.trennstrichZeilen("wort-  \nteil"), "Leerraum nach dem Strich");
        assertEquals(1, PdfGlyphen.trennstrichZeilen("a1-"), "letzte Zeile ohne Zeilenende");
        assertEquals(3, PdfGlyphen.trennstrichZeilen("ab-\ncd-\nef\ngh-"));
        assertEquals(0, PdfGlyphen.trennstrichZeilen("- \n--\n x \n-"), "nicht nach Buchstabe oder Ziffer");
        assertEquals(0, PdfGlyphen.trennstrichZeilen("Strich - \nmitte - Strich"));
        assertEquals(0, PdfGlyphen.trennstrichZeilen(""));
    }

    @Test
    void wagenruecklaeufeWerdenGezaehlt() {
        assertEquals(0, PdfGlyphen.wagenruecklaeufe("a\nb"));
        assertEquals(2, PdfGlyphen.wagenruecklaeufe("a\r\nb\rc"));
        assertEquals(0, PdfGlyphen.wagenruecklaeufe(""));
    }

    @Test
    void derZaehlerZaehltGlyphenLesbareUnlesbareUndUmgeformteUndSetztZurueck() {
        PdfGlyphen.Zaehler zaehler = new PdfGlyphen.Zaehler();
        assertTrue(zaehler.glyphe("a"));
        assertTrue(zaehler.glyphe(" "), "Leerraum ist lesbar, zaehlt aber nicht als Text");
        assertTrue(zaehler.glyphe(z(0xFB01)));
        assertFalse(zaehler.glyphe(null), "keine Zuordnung");
        assertFalse(zaehler.glyphe(z(0xE000)), "privater Bereich");
        assertEquals(5, zaehler.glyphen());
        assertEquals(2, zaehler.lesbar(), "a und die Ligatur; das Leerzeichen nicht");
        assertEquals(2, zaehler.unlesbar());
        assertEquals(1, zaehler.aufgeloest());
        assertTrue(zaehler.toString().startsWith("Zaehler["));
        zaehler.zuruecksetzen();
        assertEquals(0, zaehler.glyphen());
        assertEquals(0, zaehler.lesbar());
        assertEquals(0, zaehler.unlesbar());
        assertEquals(0, zaehler.aufgeloest());
    }
}
