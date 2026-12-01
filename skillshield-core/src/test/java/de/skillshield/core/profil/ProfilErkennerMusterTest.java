package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilErkennerHilfen.beschreibe;
import static de.skillshield.core.profil.ProfilErkennerHilfen.erkenner;
import static de.skillshield.core.profil.ProfilErkennerHilfen.erwartet;
import static de.skillshield.core.profil.ProfilErkennerHilfen.genauEinFundUeber;
import static de.skillshield.core.profil.ProfilLeserHilfen.gleich;
import static de.skillshield.core.profil.ProfilLeserHilfen.zeichen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Muster im Profil-Erkenner (profil-grundlage T-5; AK-26, AK-29 und AK-33 (Musterteile), AK-11 (Platzhalter
 * {@code #}), AK-45) samt Abgleich der Segmentlogik gegen eine unabhaengige Tabellenauswertung und der bekannten
 * Grenze G-8 als Test {@code bekannteGrenze...}. Alle Namen sind erfunden; Meldungen nennen nur Fall-IDs, nie Text
 * oder Profilinhalt. Umlaute und Sonderzeichen entstehen ueber Codepoints.
 */
class ProfilErkennerMusterTest {

    private static Recognizer rolle() {
        return erkenner("[ROLLE]", "muster = ABR_*_RW", "muster = ABR_*_RO");
    }

    // ------------------------------------------------------------------ AK-26

    @Test
    void ak26_sterneBraucheneinOderMehrZeichen_ganzesWort() {
        Recognizer erk = rolle();
        for (String w : List.of("ABR_Sachbearbeitung_RW", "ABR_a_RW", "ABR_a_RO", "ABR_x-y_RO")) {
            String text = "Rolle " + w + " ist gesetzt";
            gleich(List.of(erwartet(text, w, "ROLLE", 0.8, "profil-muster")), beschreibe(erk.detect(text)),
                    "AK-26 positiv " + w.length());
        }
        for (String w : List.of("ABR__RW", "ABR_a_RWx", "xABR_a_RW", "ABR_a_RX", "abr_a_rw", "ABR_RW", "ABR_a_RW-x")) {
            assertEquals(0, erk.detect("Rolle " + w + " ist gesetzt").size(), "AK-26 negativ " + w.length());
        }
    }

    @Test
    void ak26_fragezeichenUndRaute() {
        Recognizer erk = erkenner("[X]", "muster = AB#?");
        assertTrue(genauEinFundUeber(erk, "x AB7x y", "AB7x"), "AB7x");
        assertTrue(genauEinFundUeber(erk, "x AB7_ y", "AB7_"), "AB7_");
        for (String w : List.of("ABx7", "AB7", "AB77x", "AB", "AB7xy", "ab7x")) {
            assertEquals(0, erk.detect("x " + w + " y").size(), "AK-26 negativ " + w);
        }
    }

    @Test
    void ak11_rauteIstEineAsciiZiffer() {
        Recognizer erk = erkenner("[X]", "muster = AB#");
        assertTrue(genauEinFundUeber(erk, "AB7", "AB7"), "AB7");
        assertEquals(0, erk.detect("AB").size(), "AB");
        assertEquals(0, erk.detect("AB77").size(), "AB77");
        assertEquals(0, erk.detect("AB" + zeichen(0x663)).size(), "arabisch-indische Ziffer ist keine ASCII-Ziffer");
        assertEquals(0, erk.detect("AB" + zeichen(0xFF17)).size(), "Vollbreitenziffer");
    }

    @Test
    void ak26_gross_musterTrifftNurGrossbuchstaben() {
        Recognizer erk = erkenner("[TABELLE]", "schreibweise = gross", "muster = T_*");
        assertTrue(genauEinFundUeber(erk, "x T_EXPORT_QUEUE y", "T_EXPORT_QUEUE"), "T_EXPORT_QUEUE");
        assertTrue(genauEinFundUeber(erk, "x T_ABC-1 y", "T_ABC-1"), "T_ABC-1");
        assertEquals(0, erk.detect("T_Shirt").size(), "T_Shirt");
        assertEquals(0, erk.detect("T_x").size(), "T_x");
        assertEquals(0, erk.detect("T_").size(), "T_ allein");
    }

    @Test
    void ak29_egal_musterIgnoriertGrossUndKleinschreibung() {
        Recognizer erk = erkenner("[HOST]", "schreibweise = egal", "muster = srv-*", "muster = *-SRV");
        for (String w : List.of("srv-a", "SRV-APP07", "Srv-A", "x-srv", "APP-SRV")) {
            assertTrue(genauEinFundUeber(erk, "Host " + w + " ok", w), "egal " + w.length());
        }
        assertEquals(0, erk.detect("SRV-").size(), "Praefix allein");
        assertEquals(0, erk.detect("srv").size(), "ohne Bindestrich");
    }

    @Test
    void ak29_genau_musterWieGeschrieben() {
        Recognizer erk = erkenner("[HOST]", "muster = srv-*");
        assertEquals(1, erk.detect("srv-a").size(), "wie geschrieben");
        assertEquals(0, erk.detect("SRV-A").size(), "andere Schreibweise");
    }

    // ------------------------------------------------------------------ AK-33: Randfaelle

    @Test
    void ak33_wortUeber256Zeichen_keinFund_256Zeichen_fund() {
        Recognizer erk = erkenner("[X]", "muster = AB*");
        assertEquals(1, erk.detect("AB" + "x".repeat(254)).size(), "256 Zeichen");
        assertEquals(0, erk.detect("AB" + "x".repeat(255)).size(), "257 Zeichen");
        assertEquals(0, erk.detect("AB" + "x".repeat(300)).size(), "302 Zeichen");
    }

    @Test
    void ak33_ersatzzeichenpaare_fragezeichenZaehltEinZeichen() {
        String c = zeichen(0x1F600);
        Recognizer erk = erkenner("[X]", "muster = Ab?");
        assertEquals(1, erk.detect("Ab" + zeichen(0x10400)).size(), "ein Zeichen ausserhalb der Grundebene");
        assertEquals(0, erk.detect("Ab" + zeichen(0x10400) + zeichen(0x10400)).size(), "zwei Zeichen");
        assertEquals(0, erk.detect("Ab" + c).size(), "Emoji ist kein Wortzeichen");
    }

    @Test
    void musterMitFuehrendemPlatzhalter_sonderfach() {
        Recognizer erk = erkenner("[X]", "muster = *_RW", "muster = ?Ab", "muster = #Cd");
        assertTrue(genauEinFundUeber(erk, "x Sachbearbeitung_RW y", "Sachbearbeitung_RW"), "Stern am Anfang");
        assertTrue(genauEinFundUeber(erk, "x xAb y", "xAb"), "Fragezeichen am Anfang");
        assertTrue(genauEinFundUeber(erk, "x 7Cd y", "7Cd"), "Raute am Anfang");
        assertEquals(0, erk.detect("x Ab y").size(), "Fragezeichen braucht ein Zeichen");
        assertEquals(0, erk.detect("x xCd y").size(), "Raute braucht eine Ziffer");
    }

    @Test
    void musterMitDreiSternen_mittlereSegmenteFruehesteStelle() {
        Recognizer erk = erkenner("[X]", "muster = a*b*c*d");
        for (String w : List.of("a1b2c3d", "aXbXcXd", "abbcccd", "a-b-c-d", "aabbccdd")) {
            assertEquals(1, erk.detect(w).size(), "passt " + w.length());
        }
        for (String w : List.of("abcd", "a1bc3d", "ab2cd", "a1b2c3", "1a1b2c3d", "a1b2c3dd1", "a1b2d3c")) {
            assertEquals(0, erk.detect(w).size(), "passt nicht " + w);
        }
    }

    @Test
    void musterMitErstemZeichenAusserhalbVonAscii_faecherUndFaltung() {
        String ae = zeichen(0xC4);
        String aeKlein = zeichen(0xE4);
        Recognizer erk = erkenner("[X]", "schreibweise = egal", "muster = " + ae + "*x");
        assertEquals(1, erk.detect(aeKlein + "-x").size(), "gefaltet");
        assertEquals(1, erk.detect(ae + "yx").size(), "wie geschrieben");
        Recognizer genau = erkenner("[X]", "muster = " + ae + "*x");
        assertEquals(1, genau.detect(ae + "-x").size(), "genau, Fach ausserhalb von ASCII");
        assertEquals(0, genau.detect(aeKlein + "-x").size(), "genau, andere Schreibweise");
        String supp = zeichen(0x10400);
        Recognizer ersatz = erkenner("[X]", "muster = " + supp + "*x");
        assertEquals(1, ersatz.detect(supp + "yx").size(), "Fach eines Zeichens ausserhalb der Grundebene");
    }

    @Test
    void musterUndKontextUndAusser() {
        Recognizer erk = erkenner("[TABELLE]", "kontext = Tabelle, View", "schreibweise = gross", "ausser = T_ALT",
                "muster = T_*");
        assertTrue(genauEinFundUeber(erk, "Tabelle T_EXPORT", "T_EXPORT"), "mit Kontext");
        assertEquals(0, erk.detect("T_EXPORT").size(), "ohne Kontext");
        assertEquals(0, erk.detect("Tabelle T_ALT").size(), "Ausnahme");
        assertEquals(0, erk.detect("Tabelle T_Shirt").size(), "Grossschreibung");
    }

    @Test
    void vorrangWortPraefixMusterImSelbenAbschnitt_unterAbschnittenKonfidenz() {
        Recognizer erk = erkenner("[AAA]", "wort = svc_abc", "praefix = svc_", "muster = svc_*");
        String t = "svc_abc svc_abd";
        gleich(List.of(erwartet(t, "svc_abc", "AAA", 0.8, "profil-wort"),
                erwartet(t, "svc_abd", "AAA", 0.8, "profil-praefix")), beschreibe(erk.detect(t)), "Vorrang");
        Recognizer nurMuster = erkenner("[AAA]", "stufe = fraglich", "muster = svc_*", "[BBB]", "stufe = sicher",
                "praefix = svc_");
        gleich(List.of(erwartet("svc_x", "svc_x", "BBB", 0.95, "profil-praefix")),
                beschreibe(nurMuster.detect("svc_x")), "hoehere Konfidenz");
        Recognizer gleichStark = erkenner("[ZZZ]", "muster = svc_*", "[AAA]", "praefix = svc_");
        gleich(List.of(erwartet("svc_x", "svc_x", "AAA", 0.8, "profil-praefix")),
                beschreibe(gleichStark.detect("svc_x")), "Gleichstand: Typname");
    }

    @Test
    void musterFund_pseudonymisierungUndRoundtrip() {
        Recognizer erk = rolle();
        String text = "Rolle ABR_Sachbearbeitung_RW und ABR_Leser_RO, wieder ABR_Sachbearbeitung_RW.";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, erk.detect(text));
        gleich("Rolle [[ROLLE_1]] und [[ROLLE_2]], wieder [[ROLLE_1]].", p.text(), "Platzhalter");
        gleich(text, new Reidentifier().restore(p.text(), p.mapping()).text(), "Roundtrip");
    }

    // ------------------------------------------------------------------ Segmentlogik gegen Tabellenauswertung

    /** Unabhaengige Auswertung: {@code *} mindestens ein Zeichen, {@code ?} eins, {@code #} eine ASCII-Ziffer. */
    private static boolean tabelle(int[] muster, int[] wort) {
        int m = muster.length;
        int n = wort.length;
        boolean[][] dp = new boolean[m + 1][n + 1];
        dp[0][0] = true;
        for (int i = 1; i <= m; i++) {
            int p = muster[i - 1];
            for (int j = 1; j <= n; j++) {
                int w = wort[j - 1];
                if (p == '*') {
                    dp[i][j] = dp[i - 1][j - 1] || dp[i][j - 1];
                } else if (p == '?') {
                    dp[i][j] = dp[i - 1][j - 1];
                } else if (p == '#') {
                    dp[i][j] = dp[i - 1][j - 1] && w >= '0' && w <= '9';
                } else {
                    dp[i][j] = dp[i - 1][j - 1] && p == w;
                }
            }
        }
        return dp[m][n];
    }

    @Test
    void segmentvergleich_stimmtMitTabellenauswertungUeberein_vorfilterVerwirftNieEinenTreffer() {
        Random zufall = new Random(20261203L);
        String musterZeichen = "aabbc12*?#";
        String wortZeichen = "aabbc12";
        int treffer = 0;
        int geprueft = 0;
        for (int i = 0; i < 4000; i++) {
            StringBuilder b = new StringBuilder();
            int laenge = 2 + zufall.nextInt(9);
            int sterne = 0;
            for (int k = 0; k < laenge; k++) {
                char c = musterZeichen.charAt(zufall.nextInt(musterZeichen.length()));
                if (c == '*' && ++sterne > 3) {
                    c = 'a';
                }
                b.append(c);
            }
            String muster = b.toString();
            Muster m = new Muster(0, muster, false);
            int[] mc = muster.codePoints().toArray();
            for (int j = 0; j < 40; j++) {
                int wl = 1 + zufall.nextInt(12);
                int[] wort = new int[wl];
                for (int k = 0; k < wl; k++) {
                    wort[k] = wortZeichen.charAt(zufall.nextInt(wortZeichen.length()));
                }
                boolean soll = tabelle(mc, wort);
                boolean filter = m.moeglich(wl, Muster.maske(wort, wl));
                geprueft++;
                if (soll) {
                    treffer++;
                    assertTrue(filter, "Vorfilter verwirft einen Treffer, Muster " + i + " Wort " + j);
                }
                boolean ist = filter && m.passt(wort, wl);
                assertEquals(soll, ist, "Muster " + i + " Wort " + j);
            }
        }
        assertTrue(treffer > 500, "zu wenige Treffer im Lauf: " + treffer + " von " + geprueft);
    }

    // ------------------------------------------------------------------ G-8

    /** G-8: Keine Warnung vor zu weiten Mustern; die Gegenmittel (AK-45) wirken je Abschnitt. */
    @Test
    void bekannteGrenze_G8_weiteMusterSindGueltigUndTreffenViel_gegenmittelWirken() {
        String text = "ab1 ab2 abc abd T_Shirt T_EXPORT";
        Recognizer weit = erkenner("[WEIT]", "muster = ab*", "praefix = ab");
        assertEquals(4, weit.detect(text).size(), "ab* und praefix = ab treffen jedes Wort mit ab");
        // Gegenmittel am Beispiel T_Shirt: Stufe, Schreibweise, Ausnahmeliste, Kontext
        Recognizer standard = erkenner("[TABELLE]", "muster = T_*");
        assertEquals(2, standard.detect(text).size(), "ohne Gegenmittel: auch T_Shirt");
        Recognizer stufe = erkenner("[TABELLE]", "stufe = fraglich", "muster = T_*");
        assertEquals(0.5, stufe.detect(text).get(0).confidence(), 0.0, "Stufe fraglich");
        Recognizer gross = erkenner("[TABELLE]", "schreibweise = gross", "muster = T_*");
        assertEquals(1, gross.detect(text).size(), "schreibweise = gross");
        Recognizer ausser = erkenner("[TABELLE]", "ausser = T_Shirt", "muster = T_*");
        assertEquals(1, ausser.detect(text).size(), "ausser");
        Recognizer kontext = erkenner("[TABELLE]", "kontext = Tabelle", "muster = T_*");
        assertEquals(0, kontext.detect(text).size(), "kontext verlangt Tabelle davor");
        Finding f = standard.detect(text).get(0);
        assertEquals("profil-muster", f.source());
    }
}
