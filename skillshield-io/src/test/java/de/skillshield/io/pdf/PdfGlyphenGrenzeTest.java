package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Glyphengrenze des Text-Durchgangs (datei-import-pdf T-4b, Durchlauf 2, D-6): hoechstens {@code MAX_GLYPHEN} Glyphen
 * je Datei ueber alle Seiten und Formulare, auch unlesbare und spaeter entfernte; mehr ist M-5, und zwar bevor die
 * Bibliothek den Text der Seite schreibt (das Zeichenbudget zaehlt erst dort). Die Grenze des Produkts ist die
 * Konstante; die Tests setzen sie ueber den paketinternen Zugang von {@code PdfLeser.lesen} klein, damit keine
 * Millionen Glyphen gebaut werden muessen. Alle Dateien baut {@link PdfBaukasten}.
 */
class PdfGlyphenGrenzeTest {

    private static final String WEICH = Character.toString(0xAD);

    /** Liest mit der kleinen Grenze; liefert die Ablehnung oder {@code null}. */
    private static DateiAbgelehnt lesen(byte[] datei, long max, AtomicInteger schritte) {
        try {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
            PdfLeser.lesen(datei, v, Frist.ab(30_000_000_000L), schritte::incrementAndGet, max);
            return null;
        } catch (DateiAbgelehnt e) {
            return e;
        }
    }

    private static byte[] zeile(String text) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, text, PdfBaukasten.Schrift.TYPE0);
        return k.bytes();
    }

    private static void m5(DateiAbgelehnt a, String name) {
        PdfLeseHilfe.sollwert("M-5", a, name);
    }

    @Test
    void diegrenzeDesProdukts_sindZweiMalSoViele_wieZeichenErlaubtSind() {
        assertEquals(2_000_000L, PdfLeser.MAX_GLYPHEN);
        assertEquals(2L * Dateien.MAX_ZEICHEN, PdfLeser.MAX_GLYPHEN);
    }

    @Test
    void genauDieGrenzeWirdGelesen_eineGlypheDarueberIstM5() {
        assertEquals(null, lesen(zeile("a".repeat(100)), 100, new AtomicInteger()));
        m5(lesen(zeile("a".repeat(101)), 100, new AtomicInteger()), "101 Glyphen");
    }

    @Test
    void auchLeerraumUnlesbareUndSpaeterEntfernteGlyphenZaehlen() {
        assertEquals(null, lesen(zeile(WEICH.repeat(100)), 100, new AtomicInteger()), "100 weiche Trennstriche");
        m5(lesen(zeile(WEICH.repeat(101)), 100, new AtomicInteger()), "101 weiche Trennstriche");
        m5(lesen(zeile(" ".repeat(101)), 100, new AtomicInteger()), "Leerzeichen");
        m5(lesen(zeile(Character.toString(0xFFFD).repeat(101)), 100, new AtomicInteger()), "unlesbar");
    }

    @Test
    void dieGrenzeGiltFuerDieGanzeDatei_ueberSeitenUndFormulare() {
        PdfBaukasten seiten = PdfBaukasten.neu();
        for (int i = 0; i < 5; i++) {
            seiten.seite().zeile(50, 700, 12, "a".repeat(20), PdfBaukasten.Schrift.TYPE0);
        }
        assertEquals(null, lesen(seiten.bytes(), 100, new AtomicInteger()), "fuenf Seiten zu 20 Glyphen");
        PdfBaukasten mehr = PdfBaukasten.neu();
        for (int i = 0; i < 5; i++) {
            mehr.seite().zeile(50, 700, 12, "a".repeat(i == 4 ? 21 : 20), PdfBaukasten.Schrift.TYPE0);
        }
        m5(lesen(mehr.bytes(), 100, new AtomicInteger()), "ueber fuenf Seiten");
        // eine Flut ueber ein Formular, das oft gerufen wird: 2 Glyphen je Aufruf
        PdfBaukasten k = BoesePdfs.einSeite(marke(480));
        int f = k.formular("/Font << /F1 " + k.helvetica() + " 0 R >>", "BT /F1 10 Tf (ab) Tj ET");
        int einfach = "Marke ".length() + marke(480).length();
        k.seite(1).xobjekt("Fm1", f).roh("/Fm1 Do\n".repeat(50));
        assertEquals(null, lesen(k.bytes(), einfach + 100, new AtomicInteger()), "genau an der Grenze");
        m5(lesen(k.bytes(), einfach + 99, new AtomicInteger()), "Flut ueber das Formular");
    }

    @Test
    void dieAblehnungKommtBevorDerTextDerSeiteGeschriebenWird() {
        // Eine Flut aus weichen Trennstrichen ergibt nach der Bereinigung 0 Zeichen: das Zeichenbudget kaeme nie
        // zum Zug. Die Glyphengrenze lehnt trotzdem mit M-5 ab.
        byte[] flut = zeile(WEICH.repeat(500));
        DateiAbgelehnt a = lesen(flut, 100, new AtomicInteger());
        m5(a, "Flut ohne Zeichen");
        assertEquals(Ablehnung.ZU_LANG, a.grund());
        // ... und die Frist-Schritte der Seite sind nicht mehr bis zum Ende gelaufen: weniger Schritte als bei 100
        // Glyphen derselben Datei ohne Grenzverletzung
        AtomicInteger mit = new AtomicInteger();
        lesen(flut, 100, mit);
        AtomicInteger ohne = new AtomicInteger();
        assertEquals(null, lesen(flut, 1_000, ohne));
        assertTrue(mit.get() <= ohne.get(), "mit Grenze nicht mehr Schritte als ohne");
    }
}
