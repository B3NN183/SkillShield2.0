package de.skillshield.core.recognizer.telefon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeTelefon;
import de.skillshield.core.recognizer.telefon.Rufnummer.Kette;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Das Lesen einer Nummer nach D-7 (Plan telefonnummern-erkennung, Kapitel 1.4, T-3): Formen aus AK-3, Enden aus AK-4,
 * die Einzelziffer (P-2 mit der Aenderung der Hauptsitzung zu T-2), Datumsform (P-4), Obergrenze, Surrogate und
 * Nicht-ASCII-Ziffern, {@code (0)} und die Vorwahl in Klammern. Die Kontextfaelle (AK-3, AK-4 mit {@code Tel.})
 * rufen {@link Rufnummer#lese(String, int)} direkt an der Stelle der Nummer auf. Alle Nummern sind erfunden und stehen
 * in den erlaubten Bereichen; Ziffernfolgen ab neun Stellen entstehen zur Laufzeit ({@link SynthetischeTelefon}).
 * Meldungen nennen nur Fall-IDs und Zahlen, nie eine Nummer.
 */
class RufnummerTest {

    private static final String N1 = SynthetischeTelefon.N1;
    private static final String N2 = SynthetischeTelefon.N2;
    private static final String N3 = SynthetischeTelefon.N3;
    /** {@code 030 23125}: drei und fuenf Ziffern; mit einer Einzelziffer dahinter ergaebe es neun (Waechter). */
    private static final String BASIS = SynthetischeTelefon.B_030 + " " + SynthetischeTelefon.B_23125;
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String NBSP = String.valueOf((char) 0xA0);
    private static final String EMOJI = new String(Character.toChars(0x1F600));
    /** Mathematisches fettes A (U+1D400): ein Buchstabe ausserhalb der BMP, also ein Surrogatpaar. */
    private static final String BUCHSTABE_SURROGAT = new String(Character.toChars(0x1D400));

    private static Kette lese(String text) {
        return Rufnummer.lese(text, 0);
    }

    private static void gleich(String fall, String erwartet, String ist) {
        assertTrue(erwartet.equals(ist), "Fall " + fall + ": Wert weicht ab");
    }

    private static String gelesen(String text) {
        Kette k = lese(text);
        return text.substring(k.start(), k.ende());
    }

    // ------------------------------------------------------------------ Formen (AK-3)

    @Test
    void formenAusAk3_werdenGanzGelesen() {
        List<String> formen = List.of(N1, "0123/" + "456789", "0123-" + "456789", "(0123) " + "456789",
                "0123 / 456 - 789", "030 23125 123", N2, SynthetischeTelefon.mitEinzelziffer(),
                "030 23125-123 / 4", N3, "+49 (0) 30 23125123", "+49(0)30-23125-123", "0049 30 23125 123",
                SynthetischeTelefon.AT_NUMMER, SynthetischeTelefon.ohneTrenner(),
                SynthetischeTelefon.landesvorwahlOhneTrenner(), SynthetischeTelefon.landesvorwahl123(),
                SynthetischeTelefon.referenzMitLandesvorwahl(), SynthetischeTelefon.REFERENZ);
        for (int i = 0; i < formen.size(); i++) {
            String form = formen.get(i);
            Kette k = lese(form);
            assertEquals(form.length(), k.ende(), "Form " + i + ": Ende");
            assertTrue(k.grenzeGut(), "Form " + i + ": Grenze");
            assertFalse(k.datum(), "Form " + i + ": Datum");
            assertEquals(k.ende(), k.weiter(), "Form " + i + ": weiter");
        }
    }

    @Test
    void ziffernzahl_zaehltAlleZiffernOhneDieNullInKlammern() {
        assertEquals(10, lese(N1).ziffern());
        assertEquals(11, lese(N2).ziffern());
        assertEquals(12, lese(N3).ziffern());
        assertEquals(12, lese("+49 (0) 30 23125123").ziffern(), "die 0 in (0) zaehlt nicht");
        assertEquals(12, lese("+49(0)30-23125-123").ziffern());
        assertEquals(9, lese("(0123) " + "45678").ziffern(), "Vorwahl in Klammern zaehlt mit");
        assertEquals(2, lese("+49").ziffern());
    }

    @Test
    void landesvorwahl49_undZiffernDahinter() {
        Kette plus = lese(N3);
        assertTrue(plus.landesvorwahl49());
        assertEquals(10, plus.ziffernNachLandesvorwahl());
        Kette null49 = lese("0049 30 23125 123");
        assertTrue(null49.landesvorwahl49());
        assertEquals(10, null49.ziffernNachLandesvorwahl());
        Kette nurVorwahl = lese("+49");
        assertTrue(nurVorwahl.landesvorwahl49());
        assertEquals(0, nurVorwahl.ziffernNachLandesvorwahl());
        Kette fremd = lese(SynthetischeTelefon.AT_NUMMER);
        assertFalse(fremd.landesvorwahl49());
        assertEquals(-1, fremd.ziffernNachLandesvorwahl());
        assertFalse(lese(N1).landesvorwahl49());
        assertFalse(lese("(049) 30 23125").landesvorwahl49(), "Klammer ist keine Landesvorwahl");
    }

    // ------------------------------------------------------------------ Ende (AK-4)

    @Test
    void ende_satzzeichenHinterDerLetztenZiffer_gehoerenNichtDazu() {
        for (String nach : List.of(".", ",", ";", ")", "\"", "!", "?", ":", "")) {
            String text = N2 + nach;
            Kette k = lese(text);
            assertEquals(N2.length(), k.ende(), "Zeichen hinter der Nummer, Index " + nach.length());
            assertTrue(k.grenzeGut(), "Grenze, Index " + nach.length());
        }
    }

    @Test
    void ende_einzelziffernMitLeerzeichenDavor_gehoertNichtDazu_ak4() {
        gleich("ak4-2stueck", N2, gelesen(N2 + " 2 St" + UE + "ck"));
        gleich("ak4-herr", N2, gelesen(N2 + " Herr Muster"));
        gleich("ak4-ende-2", N2, gelesen(N2 + " 2"));
        assertTrue(lese(N2 + " 2").grenzeGut());
    }

    @Test
    void ende_zweistelligeGruppeMitLeerzeichen_gehoertDazu_g11() {
        gleich("g11", N2 + " 12", gelesen(N2 + " 12"));
    }

    @Test
    void ende_wortzeichenDahinter_machtDieGrenzeSchlecht_ak13() {
        for (String nach : List.of("abc", "_x", "x", "A", UE, "9" + "x")) {
            Kette k = lese(N3 + nach);
            assertFalse(k.grenzeGut(), "Wortzeichen hinter der Nummer, Index " + nach.length());
        }
        assertFalse(lese(N1 + "abc").grenzeGut(), "angehaengter Buchstabe");
        assertFalse(lese("0049abc").grenzeGut(), "0049abc");
        assertFalse(lese("00494f2a-1b2c").grenzeGut(), "GUID mit fuehrenden Nullen");
    }

    @Test
    void ende_mitSurrogatpaarDahinter() {
        Kette emoji = lese(N3 + EMOJI);
        assertTrue(emoji.grenzeGut(), "ein Emoji ist kein Wortzeichen");
        assertEquals(N3.length(), emoji.ende());
        Kette buchstabe = lese(N3 + BUCHSTABE_SURROGAT);
        assertFalse(buchstabe.grenzeGut(), "ein Buchstabe ausserhalb der BMP ist ein Wortzeichen");
        assertEquals(N3.length(), buchstabe.ende());
        String text = EMOJI + N3 + EMOJI;
        int start = EMOJI.length();
        Kette k = Rufnummer.lese(text, start);
        assertEquals(start, k.start());
        assertEquals(start + N3.length(), k.ende());
        assertFalse(Character.isLowSurrogate(text.charAt(k.ende())), "kein Ende mitten im Surrogatpaar");
    }

    // ------------------------------------------------------------------ Trenner

    @Test
    void trenner_hoechstensDreiZeichen() {
        gleich("trenner-3", "0123 - 456", gelesen("0123 - 456"));
        gleich("trenner-4", "0123", gelesen("0123 - - 456"));
        gleich("trenner-4b", "0123", gelesen("0123 -  456"));
        gleich("trenner-leer-3", "0123 / 456 - 789", gelesen("0123 / 456 - 789"));
    }

    @Test
    void trenner_punktKommaDoppelpunktTabulatorUmbruch_beendenDieNummer_g9_g15() {
        gleich("punkt", "0123", gelesen("0123.456789"));
        gleich("komma", "0123", gelesen("0123,456789"));
        gleich("doppelpunkt", "0123", gelesen("0123:456789"));
        gleich("tab", "0123", gelesen("0123\t456789"));
        gleich("lf", "0123", gelesen("0123\n456789"));
        gleich("cr", "0123", gelesen("0123\r\n456789"));
        gleich("nel", "0123", gelesen("0123" + (char) 0x85 + "456789"));
        gleich("ls", "0123", gelesen("0123" + (char) 0x2028 + "456789"));
    }

    @Test
    void trenner_geschuetztesLeerzeichenIstEinLeerzeichen_p7() {
        String text = "0123" + NBSP + "456" + (char) 0x202F + "789";
        assertEquals(text.length(), lese(text).ende());
        assertEquals(10, lese(text).ziffern());
    }

    @Test
    void trenner_nachKlammerNullBisDreiZeichen() {
        gleich("klammer-0", "(0123)" + "456789", gelesen("(0123)" + "456789"));
        gleich("klammer-1", "(0123) " + "456789", gelesen("(0123) " + "456789"));
        gleich("klammer-3", "(0123) - " + "456789", gelesen("(0123) - " + "456789"));
        gleich("klammer-4", "(0123)", gelesen("(0123) - - " + "456789"));
    }

    // ------------------------------------------------------------------ Einzelziffer (P-2, Aenderung zu T-2)

    @Test
    void einzelziffer_nurHinterStrichOderSchraeg() {
        gleich("strich", BASIS + "-7", gelesen(BASIS + "-7"));
        gleich("schraeg", BASIS + "/7", gelesen(BASIS + "/7"));
        gleich("strich-leer", BASIS + " - 7", gelesen(BASIS + " - 7"));
        gleich("nur-leer", BASIS, gelesen(BASIS + " 7"));
        gleich("nach-strich-leer", BASIS, gelesen(BASIS + " 7 8"), "wie nur-leer");
        gleich("klammer-einzel", "(0123)", gelesen("(0123) 7"));
        gleich("national-einzel", "0123", gelesen("0123 4 567"));
    }

    private static void gleich(String fall, String erwartet, String ist, String hinweis) {
        gleich(fall + " (" + hinweis + ")", erwartet, ist);
    }

    @Test
    void einzelziffer_direktHinterLandesvorwahlZaehltAuchMitLeerzeichen_aenderungZuT2() {
        gleich("at", SynthetischeTelefon.AT_NUMMER, gelesen(SynthetischeTelefon.AT_NUMMER));
        gleich("at-null", SynthetischeTelefon.AT_NUMMER_NULL, gelesen(SynthetischeTelefon.AT_NUMMER_NULL));
        gleich("us", SynthetischeTelefon.US_NUMMER, gelesen(SynthetischeTelefon.US_NUMMER));
        gleich("plus-1-stellig", "+1 555", gelesen("+1 555"));
        gleich("einzel-einzel", "+4 5", gelesen("+4 5 6"), "nur die erste Gruppe hinter der Landesvorwahl");
        // weiter hinten gilt wieder: Einzelziffer nur hinter - oder /
        // Synthetisch: "+43 1 05..." ist Wien mit einem Teilnehmerteil, der mit 0 beginnt (05); solche Teilnehmerteile
        // gibt es nicht, das ist keine gueltige Rufnummer. Geteilt sind die Literale, weil beide Faelle denselben
        // Anker "+43 1 05" haben und sich nur im Rest unterscheiden (Leerzeichen gegen Strich vor der Einzelziffer):
        // Der Unterschied der Erwartung geht so allein auf den Trenner zurueck.
        gleich("hinten", "+43 1 05", gelesen("+43 1 05" + " 2 3"));
        gleich("hinten-strich", "+43 1 05" + "-2", gelesen("+43 1 05" + "-2 3"),
                "der Strich genuegt, die naechste nicht");
    }

    // ------------------------------------------------------------------ Datum (P-4)

    @Test
    void datum_plausibleFormenInDenErstenDreiGruppen() {
        for (String form : List.of("2026-02-12", "12-02-2026", "12/02/2026", "2026/02/12", "31-12-2026",
                "01-01-2026", "2026-12-31", "2026-02-12 10:30", "12-02-2026-77", "2026-02-12 10")) {
            assertTrue(lese(form).datum(), "Datumsform erkannt: " + form.length() + " Zeichen, " + form.charAt(2));
        }
    }

    @Test
    void datum_unplausibleOderAndereFormen_sindKeinDatum_ak16_g10() {
        for (String form : List.of("2026-13-45", "00-02-2026", "32-02-2026", "12-13-2026", "2026-00-12",
                "2026-12-32", "2026-12-00", "12 02 2026", "2026 02 12", "12-02 2026", "12.02.2026", "12-02-26",
                "2026-2-12", "123" + "-02-2026", N1, N2, N3, "0123-45-6789")) {
            assertFalse(lese(form).datum(), "kein Datum: " + form.length() + " Zeichen, " + form.charAt(0));
        }
    }

    @Test
    void datum_kettenMitZweiGruppenOderMitKlammer_sindKeinDatum() {
        assertFalse(lese("12-02").datum());
        assertFalse(lese("(12) 02-2026").datum());
    }

    // ------------------------------------------------------------------ Obergrenze

    @Test
    void obergrenze_langeKetteWirdGanzGelesenUndGezaehlt() {
        for (int n : List.of(17, 18, 19, 100)) {
            String text = SynthetischeTelefon.ziffern(n);
            Kette k = lese(text);
            assertEquals(n, k.ziffern(), "Ziffern " + n);
            assertEquals(n, k.ende(), "Ende " + n);
            assertEquals(n, k.weiter(), "weiter " + n);
        }
        String gruppiert = SynthetischeTelefon.gruppiert(21, 3);
        assertEquals(21, lese(gruppiert).ziffern());
        assertEquals(gruppiert.length(), lese(gruppiert).ende());
    }

    @Test
    void obergrenze_eineMillionZiffern_einDurchlauf_weiterLiegtHinterDerKette() {
        String text = "x" + SynthetischeTelefon.ziffern(1_000_000) + "y";
        Kette k = Rufnummer.lese(text, 1);
        assertEquals(1_000_000, k.ziffern());
        assertEquals(1_000_001, k.ende());
        assertEquals(k.ende(), k.weiter());
        assertFalse(k.grenzeGut(), "ein Buchstabe dahinter");
    }

    @Test
    void obergrenze_einzelzifferKetteMitStrich_lauftDurchEinmal() {
        String text = "1-".repeat(250_000) + "1";
        Kette k = lese(text);
        assertEquals(250_001, k.ziffern());
        assertEquals(text.length(), k.ende());
    }

    // ------------------------------------------------------------------ Null in Klammern (D-7 Nr. 1)

    @Test
    void nullInKlammern_nurHinterLandesvorwahl_mitNullBisDreiLeerzeichen() {
        gleich("plus", "+49 (0) 30 23125123", gelesen("+49 (0) 30 23125123"));
        gleich("plus-eng", "+49(0)30", gelesen("+49(0)30"));
        gleich("null49", "0049 (0)30", gelesen("0049 (0)30 2"));
        gleich("drei", "+49   (0)   30", gelesen("+49   (0)   30"));
        gleich("vier-davor", "+49", gelesen("+49    (0) 30"));
        gleich("vier-dahinter", "+49", gelesen("+49 (0)    30"));
        gleich("ohne-ziffer", "+49", gelesen("+49 (0) x"));
        gleich("nicht-landesform", "030", gelesen("030 (0) 23125"));
        gleich("zweimal", "+49 (0) 30", gelesen("+49 (0) 30 (0) 23125"));
    }

    @Test
    void vorwahlInKlammern_einBisSechsZiffern_nurAmAnfang() {
        assertTrue(Rufnummer.beginntNummer("(1) 23", 0));
        assertTrue(Rufnummer.beginntNummer("(123456)", 0));
        assertFalse(Rufnummer.beginntNummer("(1234567)", 0), "sieben Ziffern");
        assertFalse(Rufnummer.beginntNummer("()", 0));
        assertFalse(Rufnummer.beginntNummer("(12", 0), "ohne schliessende Klammer");
        assertFalse(Rufnummer.beginntNummer("(1a)", 0));
        gleich("klammer-am-ende", "0123", gelesen("0123 (456) 789"));
    }

    // ------------------------------------------------------------------ Nicht-ASCII-Ziffern

    @Test
    void nichtAsciiZiffern_sindKeineZiffernUndKeinBeginn() {
        String arabisch = String.valueOf((char) 0x660) + (char) 0x661 + (char) 0x662 + (char) 0x663;
        String breit = String.valueOf((char) 0xFF10) + (char) 0xFF11 + (char) 0xFF12 + (char) 0xFF13;
        assertFalse(Rufnummer.beginntNummer(arabisch, 0));
        assertFalse(Rufnummer.beginntNummer(breit, 0));
        assertFalse(Rufnummer.beginntNummer("+" + arabisch, 0));
        assertThrows(IllegalArgumentException.class, () -> Rufnummer.lese(arabisch, 0));
        Kette dahinter = lese("0123" + arabisch);
        assertEquals(4, dahinter.ende());
        assertFalse(dahinter.grenzeGut(), "Nicht-ASCII-Ziffer hinter ASCII-Ziffern: Wortzeichen");
        Kette trenner = lese("0123 " + breit);
        assertEquals(4, trenner.ende(), "volle Breite beginnt keine Gruppe");
        assertTrue(trenner.grenzeGut());
    }

    // ------------------------------------------------------------------ Beginn und Fehler

    @Test
    void beginn_ziffer_plusMitZiffer_klammer() {
        assertTrue(Rufnummer.beginntNummer("1", 0));
        assertTrue(Rufnummer.beginntNummer("+1", 0));
        assertFalse(Rufnummer.beginntNummer("+", 0));
        assertFalse(Rufnummer.beginntNummer("+ 1", 0));
        assertFalse(Rufnummer.beginntNummer("x1", 0));
        assertFalse(Rufnummer.beginntNummer("", 0));
        assertFalse(Rufnummer.beginntNummer("1", 1), "hinter dem Text");
        assertFalse(Rufnummer.beginntNummer("1", -1));
    }

    @Test
    void lese_ohneNummer_wirftIllegalArgumentExceptionMitMeldungStart() {
        for (String text : List.of("", "x", "+", "(", "()", "+x", " 12")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Rufnummer.lese(text, 0));
            assertEquals("start", e.getMessage());
        }
    }

    @Test
    void weiter_liegtStetsHinterDemStart() {
        for (String text : List.of("1", "+1", "(1)", "0", "+49", N1, N3, "1 1 1", "(0) 1", "+49 (0) 1",
                "0123" + EMOJI)) {
            Kette k = lese(text);
            assertTrue(k.weiter() > k.start(), "weiter > start, Laenge " + text.length());
            assertTrue(k.ende() <= text.length());
        }
    }
}
