package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.pdf.PdfLexer.Wert;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Tests des Lexers der Vorpruefung (datei-import-pdf T-3, D-15.3): Wertarten, Randfaelle, Tiefe, Grenzen des
 * Speichers, Fehler ohne Text, Frist. Alle Eingaben sind erfundene Zeichenfolgen.
 */
@Timeout(60)
class PdfLexerTest {

    private static final Frist LANG = Frist.ab(60_000_000_000L);

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static Wert lesen(String s) throws DateiAbgelehnt {
        byte[] b = bytes(s);
        return new PdfLexer(b, 0, b.length, 100, LANG).wert(true);
    }

    private static void ungueltig(String s) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> lesen(s), s);
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        assertEquals("UNGUELTIG", e.getMessage());
    }

    @Test
    void ganzzahlen_mitVorzeichen_undGrenzeVon18Stellen() throws DateiAbgelehnt {
        assertEquals(42, lesen("42").zahl);
        assertEquals(-7, lesen("-7").zahl);
        assertEquals(5, lesen("+5").zahl);
        assertEquals(0, lesen("000").zahl);
        assertEquals(Wert.Art.GANZ, lesen("12").art);
        assertEquals(123456789012345678L, lesen("123456789012345678").zahl);
        ungueltig("1234567890123456789");
    }

    @Test
    void reelleZahlen_unddieFehlerformen() throws DateiAbgelehnt {
        assertEquals(Wert.Art.REELL, lesen("1.5").art);
        assertEquals(Wert.Art.REELL, lesen(".5").art);
        assertEquals(Wert.Art.REELL, lesen("-.5").art);
        assertEquals(Wert.Art.REELL, lesen("5.").art);
        ungueltig("-");
        ungueltig(".");
        ungueltig("1.2.3");
        ungueltig("--1");
        ungueltig("12abc");
        ungueltig("1e5");
    }

    @Test
    void namen_mitHexZeichen_werdenAufgeloest() throws DateiAbgelehnt {
        assertTrue(lesen("/Encr#79pt").istName("Encrypt"));
        assertTrue(lesen("/A#42C").istName("ABC"));
        assertTrue(lesen("/").istName(""));
        assertTrue(lesen("/Abc/Def").istName("Abc"));
        ungueltig("/A#4");
        ungueltig("/A#");
        ungueltig("/A#zz");
        ungueltig("/" + "x".repeat(5000));
    }

    @Test
    void zeichenfolgen_mitKlammernUndEscapes() throws DateiAbgelehnt {
        assertEquals(Wert.Art.TEXT, lesen("(abc)").art);
        assertEquals(Wert.Art.TEXT, lesen("(a(b)c)").art);
        assertEquals(Wert.Art.TEXT, lesen("(a\\)b)").art);
        assertEquals(Wert.Art.TEXT, lesen("(a\\\\)").art);
        assertEquals(Wert.Art.TEXT, lesen("()").art);
        ungueltig("(abc");
        ungueltig("(a(b)");
        ungueltig("(abc\\");
        assertEquals(Wert.Art.TEXT, lesen("<41 42\n43>").art);
        assertEquals(Wert.Art.TEXT, lesen("<>").art);
        ungueltig("<41 4");
        ungueltig("<4G>");
    }

    @Test
    void felderUndWoerterbuecher_mitVerweisen() throws DateiAbgelehnt {
        Wert feld = lesen("[1 2 /A (x) 3 0 R true null]");
        assertEquals(Wert.Art.FELD, feld.art);
        assertEquals(7, feld.zahl);
        assertEquals(Wert.Art.VERWEIS, feld.feld.get(4).art);
        assertEquals(3, feld.feld.get(4).zahl);
        assertEquals(0, feld.feld.get(4).gen);
        assertEquals(Wert.Art.LOGISCH, feld.feld.get(5).art);
        assertEquals(Wert.Art.NULL, feld.feld.get(6).art);
        Wert d = lesen("<< /Type /XRef /Size 12 /Prev 99 /Root 1 0 R /Andere 5 >>");
        assertTrue(d.istWoerterbuch());
        assertTrue(d.get("Type").istName("XRef"));
        assertEquals(12, d.get("Size").zahl);
        assertEquals(99, d.get("Prev").zahl);
        assertNull(d.get("Andere"), "ein Schluessel ausserhalb der Liste wird nur geprueft, nicht gespeichert");
        assertNull(d.get("Root"));
        assertTrue(lesen("<< /A [1 2 R] /B << /C 3 >> >>").istWoerterbuch());
        assertEquals(0, lesen("[]").zahl);
        assertTrue(lesen("<< >>").istWoerterbuch());
    }

    @Test
    void einVerweisBrauchtLeerraumUndEinR() throws DateiAbgelehnt {
        assertEquals(Wert.Art.GANZ, lesen("1 0").art, "ohne R bleibt es eine Ganzzahl");
        assertEquals(Wert.Art.GANZ, lesen("1 0 obj").art);
        assertEquals(Wert.Art.VERWEIS, lesen("1 0 R").art);
        assertEquals(Wert.Art.GANZ, lesen("1 0 Rx").art);
        assertEquals(7, lesen("[1 7 R]").feld.get(0).gen);
        assertEquals(Wert.Art.GANZ, lesen("-1 0 R").art, "mit Vorzeichen kein Verweis");
        assertEquals(Wert.Art.GANZ, lesen("1 99999 R").art);
    }

    @Test
    void schluesselwoerter_undFehler() throws DateiAbgelehnt {
        assertEquals(Wert.Art.LOGISCH, lesen("true").art);
        assertEquals(Wert.Art.LOGISCH, lesen("false").art);
        assertEquals(Wert.Art.NULL, lesen("null").art);
        ungueltig("nul");
        ungueltig("endobj");
        ungueltig("");
        ungueltig("   ");
        ungueltig(")");
        ungueltig("]");
        ungueltig(">>");
        ungueltig("{");
        ungueltig("<< /A >>");
        ungueltig("<< /A 1");
        ungueltig("<< 1 2 >>");
        ungueltig("<< /A 1 >");
        ungueltig("[1 2");
    }

    @Test
    void kommentare_zaehlenAlsLeerraum_ausserImText() throws DateiAbgelehnt {
        assertEquals(5, lesen("% hallo\n5").zahl);
        assertEquals(2, lesen("[1 % ] \n 2]").zahl);
        assertEquals(Wert.Art.TEXT, lesen("(a % b)").art);
        assertEquals(2, lesen("<< /Size % x\n 2 >>").get("Size").zahl);
    }

    @Test
    void tiefe_hundertErlaubt_hunderteinsAbgelehnt() throws DateiAbgelehnt {
        assertEquals(Wert.Art.FELD, lesen("[".repeat(100) + "]".repeat(100)).art);
        ungueltig("[".repeat(101) + "]".repeat(101));
        assertTrue(lesen("<< /A ".repeat(99) + "<< >>" + " >>".repeat(99)).istWoerterbuch());
        ungueltig("<< /A ".repeat(100) + "<< >>" + " >>".repeat(100));
        ungueltig("[<< /A ".repeat(60) + "1" + " >>]".repeat(60));
        // zehntausend Ebenen enden in einer Ablehnung, nicht in einem Stapelueberlauf
        ungueltig("[".repeat(10_000) + "]".repeat(10_000));
        ungueltig("[".repeat(10_000));
    }

    @Test
    void einSchluesselAusDerListeDarfNurEinmalStehen() throws DateiAbgelehnt {
        ungueltig("<< /Filter /A /Filter /B >>");
        ungueltig("<< /Encrypt 1 0 R /Encr#79pt 2 0 R >>");
        assertTrue(lesen("<< /Andere 1 /Andere 2 >>").istWoerterbuch(), "nicht ausgewertete Schluessel sind frei");
        assertTrue(lesen("<< /A << /Filter /X >> /B << /Filter /Y >> >>").istWoerterbuch());
    }

    @Test
    void einFeldBehaeltHoechstensDieErstenElemente_zaehltAberAlle() throws DateiAbgelehnt {
        Wert w = lesen("[" + "1 ".repeat(PdfLexer.MAX_FELD + 904) + "]");
        assertEquals(PdfLexer.MAX_FELD + 904, w.zahl);
        assertEquals(PdfLexer.MAX_FELD, w.feld.size());
        Wert genau = lesen("[" + "1 ".repeat(PdfLexer.MAX_FELD) + "]");
        assertEquals(PdfLexer.MAX_FELD, genau.feld.size());
        assertEquals(PdfLexer.MAX_FELD, genau.zahl);
    }

    @Test
    void nichtGespeicherteWerteBelegenKeinenPlatz() throws DateiAbgelehnt {
        byte[] b = bytes("<< /Andere [1 2 3 << /X 1 >>] /Size 3 >>");
        Wert w = new PdfLexer(b, 0, b.length, 100, LANG).wert(true);
        assertEquals(3, w.get("Size").zahl);
        byte[] c = bytes("[1 2 3]");
        assertSame(Wert.ANDERES, new PdfLexer(c, 0, c.length, 100, LANG).wert(false));
    }

    @Test
    void schluesselwort_undGanzzahl_aufDerObersteEbene() throws DateiAbgelehnt {
        byte[] b = bytes("  xref\n0 12 obj endobj%x\nstream");
        PdfLexer lx = new PdfLexer(b, 0, b.length, 100, LANG);
        lx.nurLeerraum();
        assertEquals("xref", lx.schluesselwort());
        lx.nurLeerraum();
        assertEquals(0, lx.ganzzahl());
        lx.nurLeerraum();
        assertEquals(12, lx.ganzzahl());
        lx.nurLeerraum();
        assertEquals("obj", lx.schluesselwort());
        lx.leerraum();
        assertEquals("endobj", lx.schluesselwort());
        lx.leerraum();
        assertEquals("stream", lx.schluesselwort());
        assertEquals(-1, lx.peek());
        assertEquals("", lx.schluesselwort());
        PdfLexer ohne = new PdfLexer(bytes("abc"), 0, 3, 100, LANG);
        assertThrows(DateiAbgelehnt.class, ohne::ganzzahl);
        PdfLexer lang = new PdfLexer(bytes("x".repeat(100)), 0, 100, 100, LANG);
        assertThrows(DateiAbgelehnt.class, lang::schluesselwort);
    }

    @Test
    void dieFristWirdBeimLesenGeprueft() {
        byte[] b = bytes("[" + "1 ".repeat(5_000) + "]");
        PdfLexer lx = new PdfLexer(b, 0, b.length, 100, Frist.ab(0));
        assertThrows(Frist.Abgelaufen.class, () -> lx.wert(true));
    }

    @Test
    void eineAblehnungTraegtKeinenInhalt() {
        String geheim = "lecktest-99@example.org";
        byte[] b = bytes("<< /Foo (" + geheim + ") /Bar ");
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> new PdfLexer(b, 0, b.length, 100, LANG).wert(true));
        assertFalse(e.toString().contains("lecktest"));
        assertFalse(String.valueOf(e.getMessage()).contains("lecktest"));
        assertNull(e.getCause());
        assertEquals(0, e.zahl());
        assertTrue(e.teilart().isEmpty());
        assertFalse(lesenOhneFehler("(" + geheim + ")").toString().contains("lecktest"));
    }

    private static Wert lesenOhneFehler(String s) {
        try {
            return lesen(s);
        } catch (DateiAbgelehnt e) {
            throw new IllegalStateException();
        }
    }
}
