package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import org.junit.jupiter.api.Test;

/**
 * [L] Der Leser der TSV-Ausgabe (datei-import-screenshots T-8; N-15 Nr. 6): Aufbau, Grenze 60/59, Kommazahlen,
 * Zeilennummern, Fehlerfaelle. Testtexte sind erfunden.
 */
class TsvLeserTest {

    private static final String TAB = "\t";
    private static final String SEITE = tsv("1", "1", "0", "0", "0", "0", "0", "0", "800", "600", "-1", "");
    private static final String BLOCK = tsv("2", "1", "1", "0", "0", "0", "10", "10", "300", "40", "-1", "");
    private static final int WORT_ZAHL = 200;

    /** Eine TSV-Zeile aus ihren Feldern; einzeln, damit im Quelltext keine lange Ziffernkette steht. */
    private static String tsv(String... felder) {
        return String.join(TAB, felder);
    }

    private static String wort(int block, int absatz, int zeile, int wortNr, String sicherheit, String text) {
        return tsv("5", "1", Integer.toString(block), Integer.toString(absatz), Integer.toString(zeile),
                Integer.toString(wortNr), "10", "20", "30", "40", sicherheit, text);
    }

    private static String wort(String sicherheit) {
        return wort(1, 1, 1, 1, sicherheit, "Wort");
    }

    private static void assertM27(String tsv) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> TsvLeser.lesen(tsv));
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, e.grund());
    }

    private static TsvLeser.Woerter lesen(String tsv) throws DateiAbgelehnt {
        return TsvLeser.lesen(tsv);
    }

    @Test
    void leereAusgabe_hatKeineWoerter() throws DateiAbgelehnt {
        TsvLeser.Woerter w = lesen("");
        assertEquals(0, w.sicherheit().length);
        assertEquals(0, w.zeile().length);
    }

    @Test
    void ausgabeOhneKopfzeile_mitSeiteBlockUndWoertern() throws DateiAbgelehnt {
        String tsv = SEITE + "\n" + BLOCK + "\n" + wort(1, 1, 1, 1, "96.5", "Erstes") + "\n"
                + wort(1, 1, 1, 2, "83.25", "Zweites") + "\n";
        TsvLeser.Woerter w = lesen(tsv);
        assertArrayEquals(new int[] {96, 83}, w.sicherheit());
        assertArrayEquals(new int[] {0, 0}, w.zeile());
    }

    @Test
    void zeilenNummernSteigenMitJederNeuenZeile() throws DateiAbgelehnt {
        String tsv = wort(1, 1, 1, 1, "90", "a") + "\n" + wort(1, 1, 1, 2, "90", "b") + "\n"
                + wort(1, 1, 2, 1, "90", "c") + "\n" + wort(1, 1, 3, 1, "90", "d");
        assertArrayEquals(new int[] {0, 0, 1, 2}, lesen(tsv).zeile());
    }

    @Test
    void zweiAbsaetzeMitGleicherZeilenspalte_ergebenZweiZeilen() throws DateiAbgelehnt {
        String tsv = wort(1, 1, 1, 1, "90", "a") + "\n" + wort(1, 2, 1, 1, "90", "b") + "\n"
                + wort(2, 1, 1, 1, "90", "c");
        assertArrayEquals(new int[] {0, 1, 2}, lesen(tsv).zeile());
    }

    @Test
    void sicherheitWirdAbgerundet_dieGrenzeLiegtBeiSechzig() throws DateiAbgelehnt {
        assertArrayEquals(new int[] {60}, lesen(wort("60")).sicherheit());
        assertArrayEquals(new int[] {60}, lesen(wort("60.00")).sicherheit());
        assertArrayEquals(new int[] {60}, lesen(wort("60.99")).sicherheit());
        assertArrayEquals(new int[] {59}, lesen(wort("59")).sicherheit());
        assertArrayEquals(new int[] {59}, lesen(wort("59.99")).sicherheit());
        assertArrayEquals(new int[] {59}, lesen(wort("59.999999")).sicherheit());
    }

    @Test
    void sicherheitAmRand_nullUndHundert() throws DateiAbgelehnt {
        assertArrayEquals(new int[] {0}, lesen(wort("0")).sicherheit());
        assertArrayEquals(new int[] {0}, lesen(wort("0.000000")).sicherheit());
        assertArrayEquals(new int[] {100}, lesen(wort("100")).sicherheit());
        assertArrayEquals(new int[] {100}, lesen(wort("100.0000")).sicherheit());
    }

    @Test
    void eineNegativeSicherheitZaehltAlsNull() throws DateiAbgelehnt {
        assertArrayEquals(new int[] {0}, lesen(wort("-1")).sicherheit());
        assertArrayEquals(new int[] {0}, lesen(wort("-0.5")).sicherheit());
    }

    @Test
    void sicherheitUeberHundert_istM27() {
        assertM27(wort("101"));
        assertM27(wort("1000"));
        assertM27(wort("9".repeat(9)));
        assertM27(wort("9".repeat(10)));
    }

    @Test
    void unbrauchbareSicherheit_istM27() {
        for (String s : new String[] {"", "abc", "59,5", "1e2", ".", "5.", ".5", "NaN", "--1", "-", "5.x", "5.5.5",
            " 5", "5 ", "+5", "0x10", "5." + "1".repeat(13)}) {
            assertM27(wort(s));
        }
    }

    @Test
    void wortOhneText_wirdUebersprungen() throws DateiAbgelehnt {
        String tsv = wort(1, 1, 1, 1, "90", "") + "\n" + wort(1, 1, 1, 2, "80", "  ") + "\n"
                + wort(1, 1, 1, 3, "70", "da");
        TsvLeser.Woerter w = lesen(tsv);
        assertArrayEquals(new int[] {70}, w.sicherheit());
        assertArrayEquals(new int[] {0}, w.zeile());
    }

    @Test
    void zeilenOhneWortStufe_zaehlenNichtAlsWoerter() throws DateiAbgelehnt {
        String ausgabe = SEITE + "\n" + BLOCK + "\n"
                + tsv("3", "1", "1", "1", "0", "0", "10", "10", "300", "40", "-1", "") + "\n"
                + tsv("4", "1", "1", "1", "1", "0", "10", "10", "300", "40", "-1", "") + "\n";
        assertEquals(0, lesen(ausgabe).sicherheit().length);
    }

    @Test
    void zeilenendenWagenruecklaufUndFehlendesEnde_werdenAkzeptiert() throws DateiAbgelehnt {
        assertArrayEquals(new int[] {80, 70}, lesen(wort("80") + "\r\n" + wort(1, 1, 1, 2, "70", "x") + "\r\n")
                .sicherheit());
        assertArrayEquals(new int[] {80}, lesen(wort("80")).sicherheit());
        assertArrayEquals(new int[] {80}, lesen(wort("80") + "\n").sicherheit());
    }

    @Test
    void vieleWoerter_wachsenOhneVerlust() throws DateiAbgelehnt {
        StringBuilder tsv = new StringBuilder();
        for (int i = 0; i < WORT_ZAHL; i++) {
            tsv.append(wort(1, 1, 1 + i / 10, 1 + i % 10, Integer.toString(i % 100), "w")).append('\n');
        }
        TsvLeser.Woerter w = lesen(tsv.toString());
        assertEquals(WORT_ZAHL, w.sicherheit().length);
        assertEquals(WORT_ZAHL, w.zeile().length);
        assertEquals(99, w.sicherheit()[WORT_ZAHL - 1]);
        assertEquals(WORT_ZAHL / 10 - 1, w.zeile()[WORT_ZAHL - 1]);
    }

    @Test
    void falscheFeldzahl_istM27_beiWortUndBeiAndererStufe() {
        assertM27(tsv("5", "1", "1", "1", "1", "1", "10", "20", "30", "40", "90"));
        assertM27(wort("90") + "\textra");
        assertM27(tsv("1", "1", "0", "0", "0", "0", "0", "0", "800", "600", "-1"));
        assertM27(tsv("2", "1", "1", "0", "0", "0", "10", "10", "300", "40", "-1", "", ""));
        assertM27("Ueberschrift ohne Tabulator");
    }

    @Test
    void falscheStufe_istM27() {
        for (String stufe : new String[] {"", "0", "6", "x", "-1", "1x", "1".repeat(10)}) {
            assertM27(tsv(stufe, "1", "1", "1", "1", "1", "10", "20", "30", "40", "90", "Wort"));
        }
    }

    @Test
    void nichtNumerischeKennungBeiWort_istM27() {
        assertM27(tsv("5", "1", "x", "1", "1", "1", "10", "20", "30", "40", "90", "Wort"));
        assertM27(tsv("5", "1", "1", "", "1", "1", "10", "20", "30", "40", "90", "Wort"));
        assertM27(tsv("5", "1", "1", "1", "-1", "1", "10", "20", "30", "40", "90", "Wort"));
    }

    @Test
    void leereZeileMittenInDerAusgabe_istM27() {
        assertM27(wort("90") + "\n\n" + wort("90"));
        assertM27(wort("90") + "\r\n\r\n" + wort("90"));
    }

    @Test
    void ausgabeMitKopfzeileWirdNichtAkzeptiert() {
        assertM27("level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext\n"
                + wort("90"));
    }

    @Test
    void dieAusnahmeTraegtKeinenText() {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> TsvLeser.lesen(wort("abc")));
        assertEquals("TEXTERKENNUNG_FEHLER", e.getMessage());
        assertEquals(0, e.zahl());
    }
}
