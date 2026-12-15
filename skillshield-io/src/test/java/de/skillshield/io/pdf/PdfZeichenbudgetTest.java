package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Die Schichten des Zeichenbudgets im Lauf durch den Leser (datei-import-pdf T-5, N-38; D-6, D-18, N-32): die
 * Zeichengrenze wird ueber den paketinternen Zugang von {@code PdfLeser.lesen} klein gesetzt, damit keine Millionen
 * Zeichen gebaut werden muessen. Schicht 1 (Glyphengrenze im Text-Durchgang) prueft {@code PdfGlyphenGrenzeTest}; hier
 * gehoeren dazu die Glyphengrenze des Zeichen-Durchgangs (untere Schranke) und Schicht 2 (Zaehlung im Durchgang beim
 * Schreiben der Seite und beim Seitenende). Schicht 3 (Endpruefung) steht in {@code PdfEinordnungTest}, die Einheiten
 * in {@code PdfBudgetTest}. Alle Dateien baut {@link PdfBaukasten}.
 */
class PdfZeichenbudgetTest {

    private static DateiAbgelehnt lesen(byte[] datei, long maxGlyphen, long maxZeichen, AtomicInteger schritte) {
        try {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
            PdfLeser.lesen(datei, v, Frist.ab(30_000_000_000L), schritte::incrementAndGet, maxGlyphen, maxZeichen);
            return null;
        } catch (DateiAbgelehnt e) {
            return e;
        }
    }

    private static byte[] zeile(String... seiten) {
        PdfBaukasten k = PdfBaukasten.neu();
        for (String s : seiten) {
            k.seite().zeile(50, 700, 12, s, PdfBaukasten.Schrift.TYPE0);
        }
        return k.bytes();
    }

    // ------------------------------------------------------------------------------------ Schicht 2

    @Test
    void schicht2_dieZaehlungImDurchgang_genauDieGrenzeWirdGelesen_einZeichenDarueberIstM5() {
        assertNull(lesen(zeile("a".repeat(10)), 1_000, 10, new AtomicInteger()));
        PdfLeseHilfe.sollwert("M-5", lesen(zeile("a".repeat(11)), 1_000, 10, new AtomicInteger()), "11 Zeichen");
    }

    @Test
    void schicht2_derSeitentrennerZaehltMit_ueberAlleSeiten() {
        assertNull(lesen(zeile("a".repeat(5), "b".repeat(3)), 1_000, 10, new AtomicInteger()), "5 + 2 + 3");
        PdfLeseHilfe.sollwert("M-5", lesen(zeile("a".repeat(5), "b".repeat(4)), 1_000, 10, new AtomicInteger()),
                "5 + 2 + 4");
    }

    @Test
    void schicht2_zeichenDieDieBereinigungEntfernt_zaehlenNichtGegenDieGrenze() {
        String weich = Character.toString(0xAD);
        // 30 weiche Trennstriche und 10 Buchstaben: 40 Glyphen, aber nach der Bereinigung nur 10 Zeichen
        assertNull(lesen(zeile(weich.repeat(30) + "a".repeat(10)), 1_000, 10, new AtomicInteger()));
    }

    @Test
    void schicht2_auchDieSummeBeimSeitenendeWirdGeprueft_nichtNurDasSchreiben() {
        // mit Ligaturen: eine Glyphe, drei Zeichen; das Schreiben der Bibliothek liefert schon die aufgeloeste Form
        String ffi = Character.toString(0xFB03);
        assertNull(lesen(zeile(ffi.repeat(3) + "a"), 1_000, 10, new AtomicInteger()), "3 mal drei + 1");
        PdfLeseHilfe.sollwert("M-5", lesen(zeile(ffi.repeat(3) + "ab"), 1_000, 10, new AtomicInteger()), "11");
    }

    // ------------------------------------------------------------------------------------ Zeichen-Durchgang

    @Test
    void dieGlyphengrenzeGiltAuchImZeichenDurchgang_dessenZaehlungEineUntereSchrankeIst() {
        byte[] datei = zeile("a".repeat(200)); // Type0: zwei Bytes je Code, 400 Bytes, also mindestens 100 Glyphen
        AtomicInteger frueh = new AtomicInteger();
        AtomicInteger spaet = new AtomicInteger();
        PdfLeseHilfe.sollwert("M-5", lesen(datei, 99, 1_000_000, frueh), "99: schon der Zeichen-Durchgang");
        PdfLeseHilfe.sollwert("M-5", lesen(datei, 199, 1_000_000, spaet), "199: erst der Text-Durchgang");
        assertTrue(frueh.get() < spaet.get(), "der Zeichen-Durchgang bricht frueher ab: " + frueh + " gegen " + spaet);
        assertNull(lesen(datei, 200, 1_000_000, new AtomicInteger()), "genau 200 Glyphen");
    }

    @Test
    void derZeichenDurchgangBrichtBeiDerGlyphengrenzeSofortAb_dieFolgendenOperatorenWerdenNichtMehrGelesen() {
        // 400 Bytes in einer Zeichenfolge: die untere Schranke ist 100 Glyphen, die Grenze 99; danach folgen 600
        // Operatoren. Bricht schon der Zeichen-Durchgang ab, bleiben die Schritte weit unter der Zahl der Operatoren.
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().roh("BT /F1 12 Tf 50 700 Td (" + "a".repeat(400) + ") Tj ET" + "\nq Q".repeat(300));
        AtomicInteger schritte = new AtomicInteger();
        PdfLeseHilfe.sollwert("M-5", lesen(k.bytes(), 99, 1_000_000, schritte), "99 Glyphen");
        assertTrue(schritte.get() > 0 && schritte.get() < 100, "Schritte: " + schritte);
        AtomicInteger alle = new AtomicInteger();
        assertNull(lesen(k.bytes(), 400, 1_000_000, alle), "genau 400 Glyphen");
        assertTrue(alle.get() > 600, "ohne Abbruch laufen alle Operatoren: " + alle);
    }

    @Test
    void dieUntereSchrankeLehntNieEineDateiAb_dieBeiDerGenauenGrenzeGeladenWird() {
        // je Zeichenfolge mindestens eine Glyphe, hoechstens vier Bytes je Code: die Schranke ist nie hoeher
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().roh("BT /F1 12 Tf 50 700 Td (a) Tj (b) Tj (c) Tj [(d) -10 (e)] TJ ET");
        assertNull(lesen(k.bytes(), 5, 1_000, new AtomicInteger()), "genau fuenf Glyphen");
        PdfLeseHilfe.sollwert("M-5", lesen(k.bytes(), 4, 1_000, new AtomicInteger()), "vier");
        assertEquals(0, PdfBudget.MAX_GLYPHEN - 2L * de.skillshield.io.Dateien.MAX_ZEICHEN);
    }
}
