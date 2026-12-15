package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Die Tiefe offener {@code q} und offener markierter Inhalte ist begrenzt (datei-import-pdf T-5;
 * {@code PdfBudget.MAX_Q_TIEFE} = 1 000, M-10): Die Bibliothek legt je {@code q} eine Kopie des Grafikzustands auf
 * einen Stapel und je {@code BMC} oder {@code BDC} eine Markierung ab; ein kleiner, gepackter Strom aus Millionen
 * {@code q} liesse den Speicher voll laufen. Der Stapel zaehlt ueber Seite und verschachtelte Formulare hinweg,
 * {@code Q} baut ab, ein Formular beginnt auf dem alten Stapel und gibt ihn am Ende zurueck. Der Zeichen-Durchgang
 * und der Text-Durchgang haben je ihren Haken: der Zeichen-Durchgang wird ueber die Schrittzahl bei einer Flut
 * gezeigt (er lehnt vor dem Text-Durchgang ab), der Haken der markierten Inhalte gehoert nur dem Text-Durchgang. Der
 * Haken von {@code q} im Text-Durchgang ist eine Vorsorge: jede Datei, die ihn ausloest, wird schon vom
 * Zeichen-Durchgang abgelehnt. Alle Dateien baut {@link PdfBaukasten}.
 */
class PdfStapelTest {

    private static byte[] seite(String inhalt) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Text").roh(inhalt);
        return k.bytes();
    }

    private static int schritte(byte[] datei, AtomicInteger z) {
        try {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
            PdfLeser.lesen(datei, v, Frist.ab(30_000_000_000L), z::incrementAndGet, PdfLeser.MAX_GLYPHEN);
        } catch (DateiAbgelehnt e) {
            sollwert("M-10", e, "Stapel");
        }
        return z.get();
    }

    // ------------------------------------------------------------------------------------ Seite

    @Test
    void dieTiefe1000WirdGelesen_1001IstM10() {
        assertNull(lauf(seite("q ".repeat(1_000)), 30, "1000 q"));
        sollwert("M-10", lauf(seite("q ".repeat(1_001)), 30, "1001 q"), "1001 q");
    }

    @Test
    void qBautAbMitQ_vieleKleineGruppenWerdenGelesen() {
        assertNull(lauf(seite("q Q ".repeat(20_000)), 30, "20000 mal q Q"));
        assertNull(lauf(seite(("q ".repeat(1_000) + "Q ".repeat(1_000)).repeat(3)), 30, "dreimal 1000 auf und ab"));
        assertNull(lauf(seite("q ".repeat(1_000) + "Q ".repeat(1_005) + "q ".repeat(1_000)), 30, "ueberzaehliges Q"));
        sollwert("M-10", lauf(seite("q ".repeat(1_000) + "Q " + "q ".repeat(2)), 30, "999 plus 2"), "1001 offene");
    }

    @Test
    void eineFlutVon200000QEndetSchnell_dieSchritteBleibenUnter1500() {
        AtomicInteger z = new AtomicInteger();
        long vor = System.nanoTime();
        schritte(seite("q ".repeat(200_000) + "0 0 m ".repeat(3_000)), z);
        assertTrue(System.nanoTime() - vor < 10_000_000_000L, "in unter 10 Sekunden");
        assertTrue(z.get() < 1_500, "der Zeichen-Durchgang bricht bei 1001 ab: " + z);
        // zum Vergleich: ohne Flut laufen alle Operatoren
        AtomicInteger alle = new AtomicInteger();
        schritte(seite("q Q ".repeat(500) + "0 0 m ".repeat(3_000)), alle);
        assertTrue(alle.get() > 4_000, "ohne Flut: " + alle);
    }

    // ------------------------------------------------------------------------------------ Formulare

    private static PdfBaukasten mitFormular(String seitenInhalt, String formularInhalt) {
        PdfBaukasten k = PdfBaukasten.neu();
        int f = k.formular("", formularInhalt);
        k.seite().zeile(50, 700, 12, "Text").xobjekt("Fm1", f).roh(seitenInhalt);
        return k;
    }

    @Test
    void qInFormularenSummiertSichAufDemStapelDerSeite_einFormularGibtSeinenStapelZurueck() {
        String sechs = "q ".repeat(600);
        // 500 offene q der Seite plus 600 im Formular: 1100
        sollwert("M-10", lauf(mitFormular("q ".repeat(500) + "/Fm1 Do", sechs).bytes(), 30, "1100"), "1100");
        // 400 plus 600: 1000, gelesen
        assertNull(lauf(mitFormular("q ".repeat(400) + "/Fm1 Do", sechs).bytes(), 30, "1000"));
        // zwei Aufrufe nacheinander: das Formular gibt seine 600 am Ende zurueck, jeder Aufruf sieht 600
        assertNull(lauf(mitFormular("/Fm1 Do /Fm1 Do /Fm1 Do", sechs).bytes(), 30, "dreimal 600"));
        // ein Q im Formular baut nichts von der Seite ab (die Bibliothek ignoriert es dort)
        assertNull(lauf(mitFormular("q ".repeat(900) + "/Fm1 Do q ".repeat(1) + "Q ".repeat(10),
                "Q ".repeat(500) + "q ".repeat(100)).bytes(), 30, "Q im Formular"));
        sollwert("M-10", lauf(mitFormular("q ".repeat(900) + "/Fm1 Do", "Q ".repeat(500) + "q ".repeat(101)).bytes(),
                30, "Q im Formular, 1001"), "900 plus 101");
    }

    @Test
    void verschachtelteFormulareSummierenSich() {
        PdfBaukasten k = PdfBaukasten.neu();
        int innen = k.formular("", "q ".repeat(600));
        int aussen = k.formular("/XObject << /F2 " + innen + " 0 R >>", "q ".repeat(600) + "/F2 Do");
        k.seite().zeile(50, 700, 12, "Text").xobjekt("Fm1", aussen).roh("/Fm1 Do");
        sollwert("M-10", lauf(k.bytes(), 30, "verschachtelt"), "600 plus 600");
        PdfBaukasten ok = PdfBaukasten.neu();
        int i2 = ok.formular("", "q ".repeat(500));
        int a2 = ok.formular("/XObject << /F2 " + i2 + " 0 R >>", "q ".repeat(500) + "/F2 Do");
        ok.seite().zeile(50, 700, 12, "Text").xobjekt("Fm1", a2).roh("/Fm1 Do");
        assertNull(lauf(ok.bytes(), 30, "500 plus 500"));
    }

    // ------------------------------------------------------------------------------------ Text-Durchgang (Type3)

    private static byte[] zeichenprozedur(int q) {
        PdfBaukasten k = PdfBaukasten.neu();
        int prozedur = k.strom("", ("5 0 d0 " + "q ".repeat(q)).getBytes(StandardCharsets.ISO_8859_1), false);
        int schrift = k.objekt("<< /Type /Font /Subtype /Type3 /FontBBox [0 0 5 5] /FontMatrix [0.1 0 0 0.1 0 0] "
                + "/CharProcs << /a " + prozedur + " 0 R >> /Encoding << /Type /Encoding /Differences [97 /a] >> "
                + "/FirstChar 97 /LastChar 97 /Widths [5] >>");
        k.schriftZusatz("/F3 " + schrift + " 0 R");
        k.seite().zeile(50, 700, 12, "Text").roh("BT /F3 12 Tf 50 600 Td (a) Tj ET");
        return k.bytes();
    }

    @Test
    void eineZeichenprozedurMitVielenQWirdVomTextAuszugNichtAusgefuehrt_keinZustandEntsteht() {
        // Gemessen an PDFBox 3.0.5: der Text-Extraktor fuehrt Type3-Zeichenprozeduren nicht aus; die Schutzhaken um
        // processType3Stream bleiben als Vorsorge. Aendert sich das, schlaegt dieser Test an (dann M-10 ab 1001).
        assertNull(lauf(zeichenprozedur(100_000), 30, "100000 q in der Zeichenprozedur"));
    }

    // ------------------------------------------------------------------------------------ markierte Inhalte

    @Test
    void offeneMarkierteInhalteSindAufTausendBegrenzt_EmcBautAb() {
        assertNull(lauf(seite("/a BMC ".repeat(1_000)), 30, "1000 BMC"));
        sollwert("M-10", lauf(seite("/a BMC ".repeat(1_001)), 30, "1001 BMC"), "1001 BMC");
        assertNull(lauf(seite(("/a BMC ".repeat(1_000) + "EMC ".repeat(1_000)).repeat(3)), 30, "auf und ab"));
        assertNull(lauf(seite("/Span << >> BDC EMC ".repeat(20_000)), 30, "BDC EMC"));
        sollwert("M-10", lauf(seite("/Span << >> BDC ".repeat(1_001)), 30, "1001 BDC"), "1001 BDC");
        sollwert("M-10", lauf(seite("/a BMC ".repeat(200_000)), 30, "Flut"), "200000 BMC");
    }

    private static byte[] seitenMitOffenemBmc(int proSeite, int zusaetzlich) {
        PdfBaukasten k = PdfBaukasten.neu();
        for (int i = 0; i < 200; i++) {
            k.seite().zeile(50, 700, 12, "Text").roh("/a BMC ".repeat(proSeite + (i == 199 ? zusaetzlich : 0)));
        }
        return k.bytes();
    }

    @Test
    void offeneMarkierteInhalteZaehlenUeberDieSeitenHinweg_dieBibliothekLeertIhrenStapelNichtJeSeite() {
        // 200 Seiten mit je fuenf offenen BMC: zusammen genau 1000, gelesen; ein BMC mehr: M-10
        assertNull(lauf(seitenMitOffenemBmc(5, 0), 30, "1000 ueber 200 Seiten"));
        sollwert("M-10", lauf(seitenMitOffenemBmc(5, 1), 30, "1001 ueber 200 Seiten"), "1001 ueber 200 Seiten");
    }
}
