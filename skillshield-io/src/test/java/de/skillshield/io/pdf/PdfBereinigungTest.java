package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Die Bereinigung des PDF-Textes (datei-import-pdf T-4b, D-4 je Punkt, D-5, D-18, AK-13, AK-14): rein, ohne Bibliothek
 * und ohne Datei. Sonderzeichen stehen als Codepunkte, nie als Literal. Alle Texte sind erfunden. Die Wirkung an
 * echten Prueflesedateien (Ligatur, geschuetztes Leerzeichen und so weiter im PDF) pruefen {@code PdfTextTest} und
 * {@code PdfFundgleichheitTest}.
 */
class PdfBereinigungTest {

    private static final String LIG_FI = Character.toString(0xFB01);
    private static final String LIG_FF = Character.toString(0xFB00);
    private static final String LIG_FFI = Character.toString(0xFB03);
    private static final String LIG_ST = Character.toString(0xFB06);
    private static final String NBSP = Character.toString(0xA0);
    private static final String SCHMAL = Character.toString(0x202F);
    private static final String WEICH = Character.toString(0xAD);
    private static final String NULLBREITE = Character.toString(0x200B);

    private static PdfBereinigung.Ergebnis seite(String roh) {
        return PdfBereinigung.seite(roh);
    }

    // ---------------------------------------------------------------------------------------------- D-4 (1)

    @Test
    void d4_1_ligaturenWerdenZuIhrenBuchstaben_undGezaehlt() {
        PdfBereinigung.Ergebnis e = seite("Dateien: " + LIG_FI + "le" + LIG_FF + " " + LIG_FFI + "x");
        assertEquals("Dateien: file" + "ff" + " " + "ffix", e.text());
        assertEquals(3, e.aufgeloest());
        assertEquals(0, e.entfernt());
        for (int c = 0xFB00; c <= 0xFB06; c++) {
            String t = seite(Character.toString(c)).text();
            assertTrue(t.length() >= 2 && t.length() <= 3 && t.chars().allMatch(ch -> ch < 0x80),
                    "Ligatur " + Integer.toHexString(c) + " ist ein ASCII-Buchstabenpaar");
        }
        assertEquals("st", seite(LIG_ST).text());
    }

    @Test
    void d4_1_dieBuchstabenSindDerWertDerFolgeFi_einMarkenwortBleibtErkennbar() {
        assertEquals("fileserver01", seite(LIG_FI + "leserver01").text());
    }

    // ---------------------------------------------------------------------------------------------- D-4 (2)

    @Test
    void d4_2_geschuetzteLeerzeichenWerdenLeerzeichen_undGezaehlt() {
        PdfBereinigung.Ergebnis e = seite("Tel." + NBSP + "Nummer" + SCHMAL + "x");
        assertEquals("Tel. Nummer x", e.text());
        assertEquals(2, e.aufgeloest());
        assertEquals(0, e.entfernt());
    }

    // ---------------------------------------------------------------------------------------------- D-4 (3)

    @Test
    void d4_3_weicheTrennstricheUndZeichenOhneBreiteWerdenEntfernt_auchMitteninEinerMarke() {
        String marke = "lecktest-07@example.org";
        String roh = marke.substring(0, 5) + WEICH + marke.substring(5, 12) + NULLBREITE + marke.substring(12)
                + Character.toString(0x200C) + Character.toString(0x200D) + Character.toString(0x2060)
                + Character.toString(0xFEFF);
        PdfBereinigung.Ergebnis e = seite(roh);
        assertEquals(marke, e.text());
        assertEquals(6, e.entfernt());
        assertEquals(0, e.aufgeloest());
    }

    // ---------------------------------------------------------------------------------------------- D-4 (4)

    @Test
    void d4_4_steuerzeichenUnpaarigeErsatzzeichenUndFFFDWerdenEntfernt_zeilenumbruchUndTabulatorBleiben() {
        String roh = "a" + Character.toString(7) + "b" + Character.toString(0x1B) + "c" + Character.toString(0x7F)
                + "d" + Character.toString(0x85) + "e" + (char) 0xD800 + "f" + (char) 0xDC00 + "g"
                + Character.toString(0xFFFD) + Character.toString(0xFFFE) + Character.toString(0xFFFF) + "h\ti\nj";
        PdfBereinigung.Ergebnis e = seite(roh);
        assertEquals("abcdefgh\ti\nj", e.text());
        assertEquals(9, e.entfernt(), "vier Steuerzeichen, zwei unpaarige Ersatzzeichen, drei Nichtzeichen");
    }

    @Test
    void d4_4_einGueltigesErsatzzeichenpaarBleibt() {
        String paar = new String(Character.toChars(0x1F600));
        assertEquals("a" + paar + "b", seite("a" + paar + "b").text());
        assertEquals(0, seite("a" + paar + "b").entfernt());
    }

    // ---------------------------------------------------------------------------------------------- D-4 (5)

    @Test
    void d4_5_zeilenendenSindEinheitlichLf() {
        assertEquals("a\nb\nc\nd", seite("a\r\nb\rc\nd").text());
        assertEquals("a\n\nb", seite("a\r\n\r\nb").text());
        assertEquals(0, seite("a\r\nb").entfernt());
    }

    // ---------------------------------------------------------------------------------------------- unveraendert

    @Test
    void umlauteEszettEuroAnfuehrungszeichenBindestricheUndTabulatorenBleibenUnveraendert() {
        String roh = "äöüÄÖÜß € „“ ‚‘ »« a-b "
                + "‐ ‑ – —\tz";
        PdfBereinigung.Ergebnis e = seite(roh);
        assertEquals(roh, e.text());
        assertEquals(0, e.aufgeloest());
        assertEquals(0, e.entfernt());
    }

    // ---------------------------------------------------------------------------------------------- D-5

    @Test
    void d5_zeilenBleiben_keineSilbentrennungWirdAufgeloest() {
        String roh = "Der Dienst laeuft auf dbsrv-\nora01 und wird gesichert.\nDas neue Pass-\nwort gilt.\n"
                + "Name" + WEICH + "\nrest";
        PdfBereinigung.Ergebnis e = seite(roh);
        assertEquals("Der Dienst laeuft auf dbsrv-\nora01 und wird gesichert.\nDas neue Pass-\nwort gilt.\n"
                + "Name\nrest", e.text(), "der weiche Trennstrich entfaellt, ein Bindestrich und der Umbruch bleiben");
        assertEquals(1, e.entfernt());
    }

    // ---------------------------------------------------------------------------------------------- D-18, G-78

    @Test
    void leereZeilenAmAnfangUndLeerraumAmEndeEntfallen_dieEinrueckungDerErstenZeileBleibt() {
        assertEquals("a\nb", seite("\n\n  \n" + "a\nb\n\n   \n").text());
        assertEquals("  a", seite("\n \n  a  \n").text(), "Einrueckung der ersten Textzeile bleibt");
        assertEquals("", seite("\n \n\t\n").text());
        assertEquals("", seite("").text());
        assertEquals("a", seite(NBSP + "\n" + "a" + NBSP).text(), "geschuetztes Leerzeichen ist nach D-4 Leerraum");
        assertEquals("a\n\nb", seite("a\n\nb").text(), "Leerzeilen in der Mitte bleiben");
    }

    @Test
    void verbinden_seitenOhneTextEntfallen_dazwischenStehtGenauEineLeerzeile() {
        assertEquals("a\n\nb\n\nc", PdfBereinigung.verbinden(List.of("a", "", "b", "", "", "c")));
        assertEquals("", PdfBereinigung.verbinden(List.of("", "")));
        assertEquals("", PdfBereinigung.verbinden(List.of()));
        assertEquals("a", PdfBereinigung.verbinden(List.of("", "a", "")));
        assertEquals("\n\n", PdfBereinigung.SEITENTRENNER);
    }

    // ---------------------------------------------------------------------------------------------- Laenge

    @Test
    void laenge_nenntDenBeitragZurBereinigtenLaenge() {
        assertEquals(1, PdfBereinigung.laenge('a'));
        assertEquals(1, PdfBereinigung.laenge('\n'));
        assertEquals(1, PdfBereinigung.laenge('\t'));
        assertEquals(1, PdfBereinigung.laenge(0xA0));
        assertEquals(1, PdfBereinigung.laenge(0x20AC));
        assertEquals(2, PdfBereinigung.laenge(0x1F600), "zwei UTF-16-Einheiten");
        assertEquals(2, PdfBereinigung.laenge(0xFB00));
        assertEquals(2, PdfBereinigung.laenge(0xFB01));
        assertEquals(2, PdfBereinigung.laenge(0xFB02));
        assertEquals(3, PdfBereinigung.laenge(0xFB03));
        assertEquals(3, PdfBereinigung.laenge(0xFB04));
        assertEquals(2, PdfBereinigung.laenge(0xFB05));
        assertEquals(2, PdfBereinigung.laenge(0xFB06));
        for (int c : new int[] {0xAD, 0x200B, 0x200C, 0x200D, 0x2060, 0xFEFF, 0xFFFD, 0xFFFE, 0xFFFF, 7, 0x7F, 0x85,
            0xD800, 0xDFFF, '\r'}) {
            assertEquals(0, PdfBereinigung.laenge(c), "Codepunkt " + Integer.toHexString(c));
        }
    }

    @Test
    void laenge_stimmtMitDerLaengeDesBereinigtenTextesUeberein() {
        Random r = new Random(20261214L);
        int[] pool = {'a', 'z', ' ', '\n', '\t', 0xA0, 0x202F, 0xAD, 0x200B, 0xFEFF, 0xFB00, 0xFB01, 0xFB03, 0xFB06,
            0x1F600, 0xE4, 0x20AC, 7, 0xFFFD, '-', '1'};
        for (int i = 0; i < 400; i++) {
            StringBuilder b = new StringBuilder();
            int n = r.nextInt(40);
            for (int k = 0; k < n; k++) {
                b.appendCodePoint(pool[r.nextInt(pool.length)]);
            }
            String roh = b.toString();
            // ohne Zuschneiden: jeder Codepunkt traegt seine Laenge bei
            int summe = roh.codePoints().map(PdfBereinigung::laenge).sum();
            PdfBereinigung.Ergebnis e = seite("x" + roh + "x");
            assertEquals(summe + 2, e.text().length(), "Zeichen zwischen zwei Begrenzern: " + i);
        }
    }

    // ---------------------------------------------------------------------------------------------- Mitzaehler

    private static long mitgezaehlt(String roh) {
        PdfBereinigung.Mitzaehler m = new PdfBereinigung.Mitzaehler();
        roh.codePoints().forEach(m::zeichen);
        return m.sicher();
    }

    @Test
    void mitzaehler_istAmEndeDerSeiteGenauDieLaengeDesBereinigtenTextes_ohneWagenruecklauf() {
        Random r = new Random(20261215L);
        int[] pool = {'a', 'b', ' ', ' ', '\n', '\n', '\t', 0xA0, 0x202F, 0xAD, 0x200B, 0xFEFF, 0xFB00, 0xFB03,
            0x1F600, 0xE4, 7, 0xFFFD, '-'};
        for (int i = 0; i < 1500; i++) {
            StringBuilder b = new StringBuilder();
            int n = r.nextInt(60);
            for (int k = 0; k < n; k++) {
                b.appendCodePoint(pool[r.nextInt(pool.length)]);
            }
            String roh = b.toString();
            assertEquals(seite(roh).text().length(), mitgezaehlt(roh), "Fall " + i);
        }
    }

    @Test
    void mitzaehler_istMitWagenruecklaeufenNie_groesserAlsDieBereinigteLaenge() {
        Random r = new Random(20261216L);
        int[] pool = {'a', ' ', '\n', '\r', '\r', '\t', 0xA0, 0xFB01, '-'};
        for (int i = 0; i < 1500; i++) {
            StringBuilder b = new StringBuilder();
            int n = r.nextInt(50);
            for (int k = 0; k < n; k++) {
                b.appendCodePoint(pool[r.nextInt(pool.length)]);
            }
            String roh = b.toString();
            assertTrue(mitgezaehlt(roh) <= seite(roh).text().length(), "Fall " + i + ": untere Schranke");
        }
    }

    @Test
    void mitzaehler_zaehltLeerzeilenAmAnfangUndLeerraumAmEndeErstMitDemNaechstenZeichen() {
        PdfBereinigung.Mitzaehler m = new PdfBereinigung.Mitzaehler();
        "\n\n  ".codePoints().forEach(m::zeichen);
        assertEquals(0, m.sicher(), "nur Leerzeilen: noch nichts");
        "ab".codePoints().forEach(m::zeichen);
        assertEquals(4, m.sicher(), "zwei Leerzeichen Einrueckung und zwei Buchstaben");
        "\n\n".codePoints().forEach(m::zeichen);
        assertEquals(4, m.sicher(), "Leerraum am Ende zaehlt noch nicht");
        "c".codePoints().forEach(m::zeichen);
        assertEquals(7, m.sicher());
    }

    // ---------------------------------------------------------------------------------------------- Textdarstellung

    @Test
    void dieTextdarstellungNenntNurZahlen_nieDenText() {
        PdfBereinigung.Ergebnis e = seite("geheimer Text " + LIG_FI);
        assertFalse(e.toString().contains("geheimer"));
        assertEquals("Ergebnis[zeichen=" + e.text().length() + ", aufgeloest=1, entfernt=0]", e.toString());
    }
}
