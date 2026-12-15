package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.Dateien;
import java.io.IOException;
import java.io.Writer;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Die Schichten des Zeichenbudgets und die Zaehler ohne Bibliothek (datei-import-pdf T-5, N-37, N-38; D-6, D-18, N-4,
 * N-32): je Schicht ein Einzeltest an der Grenze und bei Grenze plus eins. Schicht 1: Glyphengrenze ({@code glyphe},
 * {@code glyphen}); Schicht 2: Zaehlung im Durchgang ({@code schreiber}, {@code seiteBeenden}); Schicht 3 (Endpruefung
 * am fertigen Text) steht in {@code PdfEinordnungTest}. Dazu der Zaehler der Formularaufrufe und der Takt der Frist.
 * Kein Test braucht die Bibliothek; alle Texte sind erfunden.
 */
class PdfBudgetTest {

    private static PdfBudget budget(long glyphen, long zeichen) {
        return new PdfBudget(new PdfBudget.Takt(Frist.ab(60_000_000_000L), () -> { }), glyphen, zeichen);
    }

    private static Ablehnung grund(Runnable r) {
        return assertThrows(PdfLeser.Abbruch.class, r::run).ablehnung().grund();
    }

    @Test
    void dieGrenzenDesProdukts_sindDieKonstantenDesPlans() {
        assertEquals(2_000_000L, PdfBudget.MAX_GLYPHEN);
        assertEquals(2L * Dateien.MAX_ZEICHEN, PdfBudget.MAX_GLYPHEN);
        assertEquals(PdfBudget.MAX_GLYPHEN, PdfLeser.MAX_GLYPHEN);
    }

    // ------------------------------------------------------------------------------------ Schicht 1: Glyphen

    @Test
    void schicht1_genauDieGrenzeWirdGezaehlt_eineGlypheDarueberIstM5() {
        PdfBudget b = budget(5, 1_000);
        for (int i = 0; i < 5; i++) {
            b.glyphe();
        }
        assertEquals(5, b.glyphenGezaehlt());
        assertEquals(Ablehnung.ZU_LANG, grund(b::glyphe));
    }

    @Test
    void schicht1_einBlockVonGlyphen_zaehltGanzUndUeberschreitetDieGrenzeGenauEinmal() {
        PdfBudget b = budget(10, 1_000);
        b.glyphen(4);
        b.glyphen(6);
        assertEquals(10, b.glyphenGezaehlt());
        assertEquals(Ablehnung.ZU_LANG, grund(() -> b.glyphen(1)));
        assertEquals(Ablehnung.ZU_LANG, grund(() -> budget(10, 1_000).glyphen(11)));
        assertDoesNotThrow(() -> budget(10, 1_000).glyphen(10));
    }

    @Test
    void schicht1_alle256GlyphenSchlaegtDerTaktAn_dieFristEndetNieAlsM7() {
        AtomicInteger schritte = new AtomicInteger();
        PdfBudget b = new PdfBudget(new PdfBudget.Takt(Frist.ab(60_000_000_000L), schritte::incrementAndGet),
                1_000_000, 1_000);
        for (int i = 0; i < 1_024; i++) {
            b.glyphe();
        }
        assertEquals(4, schritte.get(), "bei jeder 256. Glyphe ein Schritt");
        PdfBudget abgelaufen = new PdfBudget(new PdfBudget.Takt(Frist.ab(0), () -> { }), 1_000_000, 1_000);
        assertDoesNotThrow(() -> {
            for (int i = 0; i < 255; i++) {
                abgelaufen.glyphe();
            }
        });
        assertThrows(Frist.Abgelaufen.class, abgelaufen::glyphe, "die 256. Glyphe prueft die Frist");
    }

    // ------------------------------------------------------------------------------------ Schicht 2: Zeichen

    private static void schreibe(Writer w, String text) throws IOException {
        w.write(text.toCharArray(), 0, text.length());
    }

    @Test
    void schicht2_dieZaehlungBrichtBeimErstenZeichenUeberDerGrenzeAb_nichtErstAmSeitenende() throws IOException {
        PdfBudget b = budget(1_000, 10);
        Writer w = b.schreiber();
        b.seiteBeginnen();
        schreibe(w, "abcdefghij"); // genau 10 Zeichen
        assertEquals("abcdefghij", b.roh());
        assertEquals(Ablehnung.ZU_LANG, grund(() -> {
            try {
                schreibe(w, "k");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }));
    }

    @Test
    void schicht2_leerzeilenAmAnfangUndLeerraumAmEndeZaehlenErstMitDemNaechstenZeichen() throws IOException {
        PdfBudget b = budget(1_000, 5);
        Writer w = b.schreiber();
        b.seiteBeginnen();
        // roh 13 Zeichen, sicher nur 2: Leerzeilen am Anfang und Leerraum am Ende zaehlen noch nicht
        assertDoesNotThrow(() -> schreibe(w, "\n\n\n\n\n\n\n\nab   "));
        b.seiteBeenden(2);
        PdfBudget c = budget(1_000, 5);
        Writer v = c.schreiber();
        c.seiteBeginnen();
        schreibe(v, "ab   "); // der Leerraum zaehlt, sobald danach ein Zeichen kommt: 2 + 3 + 1 = 6
        assertThrows(PdfLeser.Abbruch.class, () -> schreibe(v, "c"));
    }

    @Test
    void schicht2_derTrennerZwischenSeitenZaehltMit() throws IOException {
        PdfBudget b = budget(1_000, 12);
        Writer w = b.schreiber();
        b.seiteBeginnen();
        schreibe(w, "abcde");
        b.seiteBeenden(5);
        b.seiteBeginnen();
        schreibe(w, "fghij"); // 5 + 2 Trenner + 5 = 12: genau die Grenze
        assertThrows(PdfLeser.Abbruch.class, () -> schreibe(w, "k"), "13 Zeichen");
    }

    @Test
    void schicht2_dieSeitenSummeNachDerBereinigungWirdGeprueft_grenzeUndGrenzePlusEins() {
        PdfBudget genau = budget(1_000, 10);
        genau.seiteBeenden(10);
        assertEquals(Ablehnung.ZU_LANG, grund(() -> budget(1_000, 10).seiteBeenden(11)));
        PdfBudget zwei = budget(1_000, 10);
        zwei.seiteBeenden(4);
        zwei.seiteBeenden(4); // 4 + 2 + 4 = 10
        assertEquals(Ablehnung.ZU_LANG, grund(() -> zwei.seiteBeenden(1)), "10 + 2 + 1 ist ueber der Grenze");
        PdfBudget leer = budget(1_000, 10);
        leer.seiteBeenden(0);
        leer.seiteBeenden(0);
        leer.seiteBeenden(10); // Seiten ohne Text haben keinen Trenner
    }

    @Test
    void schicht2_nachDemSeitenendeIstDieSeiteAbgerechnet_keinSchreibaufrufZaehltDoppelt() throws IOException {
        PdfBudget b = budget(1_000, 6);
        Writer w = b.schreiber();
        b.seiteBeginnen();
        schreibe(w, "abcdef");
        b.seiteBeenden(6);
        assertEquals("", b.roh());
        b.seiteBeginnen();
        assertDoesNotThrow(() -> b.seiteBeenden(0));
    }

    // ------------------------------------------------------------------------------------ Formularaufrufe

    @Test
    void dieFormularaufrufeZaehlenBisZehntausend_dererste10001IstM10() {
        PdfBudget b = budget(1_000, 1_000);
        for (int i = 0; i < PdfDatei.MAX_FORMULARAUFRUFE; i++) {
            b.formularaufruf();
        }
        assertEquals(Ablehnung.ARCHIVGRENZEN, grund(b::formularaufruf));
        assertEquals(10_000, PdfDatei.MAX_FORMULARAUFRUFE);
    }

    // ------------------------------------------------------------------- Stapel (q-Tiefe, markierte Inhalte)

    @Test
    void dieQTiefeIst1000_dieEinTausendEinteIstM10_QBautAbAberNieUnterDieBasis() {
        assertEquals(1_000, PdfBudget.MAX_Q_TIEFE);
        PdfBudget b = budget(10, 10);
        for (int i = 0; i < 1_000; i++) {
            b.qAuf();
        }
        assertEquals(Ablehnung.ARCHIVGRENZEN, grund(b::qAuf));
        PdfBudget c = budget(10, 10);
        c.qAuf();
        c.qZu();
        c.qZu(); // ueberzaehlig: bleibt 0
        assertEquals(0, c.qTiefe());
        for (int i = 0; i < 1_000; i++) {
            c.qAuf();
        }
        assertEquals(1_000, c.qTiefe());
    }

    @Test
    void einFormularBeginntAufDemAltenStapelUndGibtIhnZurueck() {
        PdfBudget b = budget(10, 10);
        for (int i = 0; i < 600; i++) {
            b.qAuf();
        }
        long alt = b.stapelBeginnen();
        b.qZu(); // im Formular unter der Basis: ohne Wirkung
        assertEquals(600, b.qTiefe());
        for (int i = 0; i < 400; i++) {
            b.qAuf();
        }
        assertEquals(Ablehnung.ARCHIVGRENZEN, grund(b::qAuf), "600 plus 401");
        b.stapelBeenden(alt);
        assertEquals(600, b.qTiefe());
        b.stapelLeeren();
        assertEquals(0, b.qTiefe());
    }

    @Test
    void dieMarkiertenInhalteSindAufTausendBegrenzt() {
        PdfBudget b = budget(10, 10);
        for (int i = 0; i < 1_000; i++) {
            b.markiertAuf();
        }
        assertEquals(Ablehnung.ARCHIVGRENZEN, grund(b::markiertAuf));
        PdfBudget c = budget(10, 10);
        c.markiertZu(); // ohne offenen Inhalt: bleibt 0
        for (int i = 0; i < 1_000; i++) {
            c.markiertAuf();
            c.markiertZu();
        }
        for (int i = 0; i < 1_000; i++) {
            c.markiertAuf();
        }
    }

    @Test
    void jederDurchgangHatSeinBudget_dieZaehlerSindUnabhaengig() {
        PdfBudget a = budget(2, 10);
        PdfBudget b = budget(2, 10);
        a.glyphe();
        a.glyphe();
        assertDoesNotThrow(b::glyphe);
        assertEquals(1, b.glyphenGezaehlt());
    }

    @Test
    void dieTextdarstellungNenntNurZahlen() throws IOException {
        PdfBudget b = budget(100, 100);
        b.seiteBeginnen();
        schreibe(b.schreiber(), "geheimer Text");
        assertFalse(b.toString().contains("geheim"));
        assertTrue(b.toString().startsWith("PdfBudget["));
    }
}
