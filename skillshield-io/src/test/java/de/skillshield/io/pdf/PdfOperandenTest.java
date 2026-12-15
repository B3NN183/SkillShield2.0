package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Die Zaehlung der Operanden vor dem Parsen (datei-import-pdf T-5; N-41, N-42; G-93, G-94; Grundsatz N-18,
 * {@link PdfOperanden},
 * {@code MAX_OPERANDEN} = 10 000, M-10): Die Bibliothek sammelt jedes Token bis zum naechsten Operator ohne Grenze; ein
 * Strom aus {@code []}, {@code ()}, {@code <<>>} oder Zahlen ohne Operator liesse den Speicher voll laufen. Die Tests
 * laufen ueber {@link PdfDatei} (Seiteninhalt, Formular, Zeichenprozedur, Folgen von Stroemen) und ueber die Klasse
 * selbst (Grenzen, Inline-Bilder, Zeichenfolgen, Kommentare); die Ablehnung kommt vor dem Parsen (Schrittvergleich).
 * Jedes Token zaehlt, auch jede Klammer; ein Feld mit n Eintraegen hat n + 2 Token. Alle Dateien baut
 * {@link PdfBaukasten}.
 */
class PdfOperandenTest {

    private static byte[] seite(String inhalt) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Text").roh(inhalt);
        return k.bytes();
    }

    private static PdfLeser.Abbruch pruefen(String inhalt) {
        PdfOperanden o = new PdfOperanden(new PdfBudget.Takt(Frist.ab(60_000_000_000L), () -> { }));
        byte[] b = inhalt.getBytes(StandardCharsets.ISO_8859_1);
        o.fuettere(b, b.length);
        try {
            o.pruefen();
            return null;
        } catch (PdfLeser.Abbruch a) {
            return a;
        }
    }

    // ------------------------------------------------------------------------------------ Grenze, je Tokenart

    @Test
    void dieGrenzeIst10000() {
        assertEquals(10_000, PdfOperanden.MAX_OPERANDEN);
        assertNull(pruefen("1 ".repeat(10_000)));
        assertEquals(Ablehnung.ARCHIVGRENZEN, pruefen("1 ".repeat(10_001)).ablehnung().grund());
    }

    @Test
    void eineFlutOhneOperatorEndetMitM10_jedeTokenart() {
        sollwert("M-10", lauf(seite("[] ".repeat(6_000)), 30, "[]"), "Flut aus []");
        sollwert("M-10", lauf(seite("() ".repeat(10_001)), 30, "()"), "Flut aus ()");
        sollwert("M-10", lauf(seite("<<>> ".repeat(6_000)), 30, "<<>>"), "Flut aus <<>>");
        sollwert("M-10", lauf(seite("1 ".repeat(10_001)), 30, "Zahlen"), "Flut aus Zahlen");
        sollwert("M-10", lauf(seite("/a ".repeat(10_001)), 30, "Namen"), "Flut aus Namen");
        sollwert("M-10", lauf(seite("<41> ".repeat(10_001)), 30, "hex"), "Flut aus Hex-Zeichenfolgen");
        sollwert("M-10", lauf(seite("true ".repeat(10_001)), 30, "true"), "Flut aus true");
        sollwert("M-10", lauf(seite("] ".repeat(10_001)), 30, "]"), "Flut aus ]");
        // genau an der Grenze wird gelesen
        assertNull(lauf(seite("() ".repeat(10_000)), 30, "10000 ()"));
        assertNull(lauf(seite("<<>> ".repeat(5_000)), 30, "5000 <<>>"));
    }

    @Test
    void einFeldMitNEintraegenHatNPlusZweiToken_9998Ja_9999Nein() {
        assertNull(lauf(seite("BT /F1 12 Tf 50 600 Td [" + "(a) ".repeat(9_998) + "] TJ ET"), 30, "TJ 9998"));
        sollwert("M-10", lauf(seite("BT /F1 12 Tf 50 600 Td [" + "(a) ".repeat(9_999) + "] TJ ET"), 30, "TJ 9999"),
                "TJ 9999");
    }

    @Test
    void eineVerschachtelungUeber100IstM7_dieTiefe100WirdGelesen() {
        // wie der Lexer der Vorpruefung: Tiefe 100 ja, 101 nein (Pruefstand: tiefe-inhalt, M-7)
        assertNull(pruefen("[".repeat(100) + "]".repeat(100)));
        assertNull(pruefen("<<".repeat(100) + ">>".repeat(100)));
        assertEquals(Ablehnung.UNGUELTIG, pruefen("[".repeat(101)).ablehnung().grund());
        assertEquals(Ablehnung.UNGUELTIG, pruefen("<<".repeat(101)).ablehnung().grund());
        assertEquals(Ablehnung.UNGUELTIG, pruefen("[<<".repeat(51)).ablehnung().grund());
        assertNull(pruefen("[[[ 0 d ".repeat(1_000)), "ein Operator setzt die Tiefe zurueck");
        sollwert("M-7", lauf(seite("[".repeat(10_000)), 30, "tiefe"), "10000 Ebenen");
        sollwert("M-7", lauf(seite("[".repeat(101)), 30, "101"), "101 Ebenen");
        assertNull(lauf(seite("[".repeat(100) + "]".repeat(100) + " TJ"), 30, "100 Ebenen"));
    }

    @Test
    void einOperatorSetztDieZaehlungZurueck_langeNormaleStroemeWerdenGelesen() {
        assertNull(lauf(seite("0 0 m 5 5 l S ".repeat(20_000)), 30, "viele Operatoren"));
        assertNull(lauf(seite("1 ".repeat(9_999) + "m " + "1 ".repeat(9_999) + "m"), 30, "zweimal knapp"));
        assertNull(lauf(seite("q Q ".repeat(500)), 30, "q Q"));
    }

    @Test
    void zeichenfolgenKommentareUndRohdatenZaehlenNichtAlsViele() {
        assertNull(pruefen("(" + "[] () << ".repeat(5_000) + ") Tj"), "eine Zeichenfolge ist ein Token");
        assertNull(pruefen("(a\\)b\\(c) Tj (x(y)z) Tj <41 42 43> Tj"), "Klammern und Escapes");
        assertNull(pruefen("% " + "[ ".repeat(50_000) + "\n1 2 m"), "ein Kommentar ist kein Token");
        assertNull(pruefen("[" + "1 ".repeat(50) + "] 0 d"));
        assertEquals(null, pruefen(""));
    }

    // ------------------------------------------------------------------------------------ Folgen

    @Test
    void mehrereStroemeEinerSeiteLaufenAlsEineFolge() {
        PdfOperanden o = new PdfOperanden(new PdfBudget.Takt(Frist.ab(60_000_000_000L), () -> { }));
        byte[] halb = "1 ".repeat(6_000).getBytes(StandardCharsets.ISO_8859_1);
        o.fuettere(halb, halb.length);
        o.trenner();
        o.fuettere(halb, halb.length);
        assertThrows(PdfLeser.Abbruch.class, o::pruefen, "6000 + 6000 ueber zwei Stroeme");
        PdfOperanden e = new PdfOperanden(new PdfBudget.Takt(Frist.ab(60_000_000_000L), () -> { }));
        e.fuettere(halb, halb.length);
        e.pruefen();
        assertTrue(e.neu("a"));
        assertTrue(!e.neu("a"), "derselbe Strom wird nur einmal gezaehlt");
    }

    @Test
    void eineFlutUeberZweiContentsStromeWirdAbgelehnt_jederStromAlleinWirdGelesen() {
        assertNull(lauf(zweiStroeme("1 ".repeat(6_000), "m"), 30, "6000 und Operator"));
        sollwert("M-10", lauf(zweiStroeme("1 ".repeat(6_000), "1 ".repeat(6_000)), 30, "6000 plus 6000"), "Folge");
    }

    private static byte[] zweiStroeme(String eins, String zwei) {
        PdfBaukasten k = PdfBaukasten.neu();
        int a = k.strom("", ("BT /F1 12 Tf 50 600 Td (Text) Tj ET " + eins).getBytes(StandardCharsets.ISO_8859_1),
                false);
        int b = k.strom("", zwei.getBytes(StandardCharsets.ISO_8859_1), false);
        k.seite().seitenZusatz("/Contents [" + a + " 0 R " + b + " 0 R]");
        return k.bytes();
    }

    // ------------------------------------------------------------------------------------ Formular, Zeichenprozedur

    @Test
    void eineFlutImFormularWirdAbgelehnt() {
        for (String flut : new String[] {"() ".repeat(10_001), "[] ".repeat(6_000)}) {
            PdfBaukasten k = PdfBaukasten.neu();
            int f = k.formular("", flut);
            k.seite().zeile(50, 700, 12, "Text").xobjekt("Fm1", f).roh("/Fm1 Do");
            sollwert("M-10", lauf(k.bytes(), 30, "Formular"), "Flut im Formular");
        }
        PdfBaukasten ok = PdfBaukasten.neu();
        int f = ok.formular("", "() ".repeat(10_000));
        ok.seite().zeile(50, 700, 12, "Text").xobjekt("Fm1", f).roh("/Fm1 Do");
        assertNull(lauf(ok.bytes(), 30, "Formular an der Grenze"));
    }

    private static byte[] zeichenprozedur(String inhalt) {
        PdfBaukasten k = PdfBaukasten.neu();
        int prozedur = k.strom("", ("5 0 d0 " + inhalt).getBytes(StandardCharsets.ISO_8859_1), false);
        int schrift = k.objekt("<< /Type /Font /Subtype /Type3 /FontBBox [0 0 5 5] /FontMatrix [0.1 0 0 0.1 0 0] "
                + "/CharProcs << /a " + prozedur + " 0 R >> /Encoding << /Type /Encoding /Differences [97 /a] >> "
                + "/FirstChar 97 /LastChar 97 /Widths [5] >>");
        k.schriftZusatz("/F3 " + schrift + " 0 R");
        k.seite().zeile(50, 700, 12, "Text").roh("BT /F3 12 Tf 50 600 Td (a) Tj ET");
        return k.bytes();
    }

    @Test
    void eineFlutInEinerZeichenprozedurWirdAbgelehnt_auchWennDerAuszugSieNieAusfuehrt() {
        sollwert("M-10", lauf(zeichenprozedur("[] ".repeat(6_000)), 30, "Zeichenprozedur"), "Flut");
        assertNull(lauf(zeichenprozedur("[] ".repeat(4_000) + "q Q"), 30, "Zeichenprozedur an der Grenze"));
    }

    // ------------------------------------------------------------------------------------ Inline-Bilder

    @Test
    void dieRohdatenEinesInlineBildesSindKeineToken_dasWoerterbuchZaehltWieJedes() {
        String roh = "[] () <<>> ".repeat(5_000);
        byte[] datei = seite(PdfBaukasten.cm(20, 20, 10, 10) + " BI /W 2 /H 2 /CS /G /BPC 8 ID " + roh + "\nEI Q");
        assertEquals(1, geladen(datei, 30, "Inline-Bild mit Rohdaten").bericht().bilder());
        assertNull(pruefen("BI /W 2 /H 2 ID " + roh + " EI 1 2 m"), "die Rohdaten zaehlen nicht");
        sollwert("M-10", lauf(seite("BI " + "/K (a) ".repeat(6_000) + "ID abcd EI"), 30, "BI-Woerterbuch"),
                "Flut im Woerterbuch");
        assertNull(pruefen("BI /W 2 ID ÿþ[[[[ EI Q"), "Binaerdaten");
    }

    @Test
    void nachDemInlineBildGehtDieZaehlungWeiter() {
        sollwert("M-10", lauf(seite("BI /W 2 /H 2 /CS /G /BPC 8 ID abcd EI " + "1 ".repeat(10_001)), 30, "danach"),
                "Flut nach dem Inline-Bild");
        assertNull(pruefen("BI /W 2 ID abcd EI " + "1 ".repeat(10_000)));
    }

    // ------------------------------------------------------------------------------------ vor dem Parsen

    @Test
    void dieAblehnungKommtVorDemParsenDerBibliothek_dieSchritteBleibenKlein() {
        byte[] datei = seite("[] ".repeat(20_000) + "0 0 m ".repeat(3_000));
        AtomicInteger z = new AtomicInteger();
        try {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
            PdfLeser.lesen(datei, v, Frist.ab(30_000_000_000L), z::incrementAndGet, PdfLeser.MAX_GLYPHEN);
            throw new AssertionError("nicht abgelehnt");
        } catch (DateiAbgelehnt e) {
            sollwert("M-10", e, "Flut");
        }
        assertTrue(z.get() < 200, "ohne Durchgang der Bibliothek: " + z);
        AtomicInteger ohne = new AtomicInteger();
        byte[] gut = seite("0 0 m ".repeat(3_000));
        try {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(gut, Frist.ab(30_000_000_000L));
            PdfLeser.lesen(gut, v, Frist.ab(30_000_000_000L), ohne::incrementAndGet, PdfLeser.MAX_GLYPHEN);
        } catch (DateiAbgelehnt e) {
            throw new AssertionError(e.grund().name());
        }
        assertTrue(ohne.get() > 3_000, "eine gute Datei durchlaeuft die Durchgaenge: " + ohne);
    }

    @Test
    void dieFristWirdBeachtet() {
        PdfOperanden o = new PdfOperanden(new PdfBudget.Takt(Frist.ab(0), () -> { }));
        byte[] b = "1 2 m ".repeat(10_000).getBytes(StandardCharsets.ISO_8859_1);
        o.fuettere(b, b.length);
        assertThrows(Frist.Abgelaufen.class, o::pruefen);
    }
}
