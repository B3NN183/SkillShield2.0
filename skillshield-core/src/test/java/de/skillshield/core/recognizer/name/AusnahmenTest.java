package de.skillshield.core.recognizer.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeNamen;
import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Die Ausnahmeliste D-9 Nr. 1 (Plan personennamen-erkennung, Kapitel 1.5, OF-A5, AK-35): hoechstens 200 Eintraege,
 * jeder Eintrag hinter {@code Herr } und hinter {@code Melder: } ergibt keinen Fund, kein Eintrag ist ein Vorname oder
 * ein Nachname-Baustein aus {@link SynthetischeNamen}, jedes einwortige Ausloeserwort ohne Punkt steht darauf, und
 * der Vergleich faltet nur ASCII und die drei Umlaute. Meldungen nennen nur Zahlen, nie einen Eintrag.
 */
class AusnahmenTest {

    private static final NameRecognizer ERKENNER = new NameRecognizer();

    /** Der Eintrag mit grossem Anfangsbuchstaben, wie er hinter einem Ausloeser stehen koennte. */
    private static String gross(String eintrag) {
        return Character.toUpperCase(eintrag.charAt(0)) + eintrag.substring(1);
    }

    // ------------------------------------------------------------------ Umfang

    @Test
    void liste_hoechstensZweihundertEintraege_undNichtLeer() {
        assertTrue(Ausnahmen.anzahl() <= Ausnahmen.MAX_EINTRAEGE, "mehr als 200 Eintraege: " + Ausnahmen.anzahl());
        assertEquals(Ausnahmen.anzahl(), Ausnahmen.eintraege().size());
        assertTrue(Ausnahmen.anzahl() >= 100, "Liste unerwartet klein: " + Ausnahmen.anzahl());
        assertEquals(200, Ausnahmen.MAX_EINTRAEGE);
    }

    @Test
    void eintraege_sindGefaltet_nurBuchstaben_hoechstensDreissigZeichen() {
        for (String e : Ausnahmen.eintraege()) {
            assertFalse(e.isEmpty());
            assertTrue(e.length() <= Ausnahmen.MAX_WORTLAENGE, "Eintrag zu lang, Laenge " + e.length());
            for (int i = 0; i < e.length(); i++) {
                char c = e.charAt(i);
                assertTrue(Character.isLetter(c) && !(c >= 'A' && c <= 'Z') && c != (char) 0xC4 && c != (char) 0xD6
                        && c != (char) 0xDC, "Eintrag nicht gefaltet oder kein Wort, Laenge " + e.length());
            }
        }
    }

    // ------------------------------------------------------------------ jeder Eintrag: kein Fund

    @Test
    void jederEintrag_hinterHerr_ergibtKeinenFund() {
        List<String> verstoesse = new ArrayList<>();
        for (String e : Ausnahmen.eintraege()) {
            for (String text : List.of("Herr " + gross(e), "Herr " + gross(e).toUpperCase(java.util.Locale.ROOT),
                    "Frau " + gross(e) + ".", "Dr. " + gross(e), "Kollege " + gross(e), "Herr Prof. Dr. med. "
                            + gross(e))) {
                if (!ERKENNER.detect(text).isEmpty()) {
                    verstoesse.add("Eintrag der Laenge " + e.length() + ", Text der Laenge " + text.length());
                }
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void jederEintrag_hinterMelderMitDoppelpunkt_ergibtKeinenFund() {
        List<String> verstoesse = new ArrayList<>();
        for (String e : Ausnahmen.eintraege()) {
            for (String text : List.of("Melder: " + gross(e), "Melder:" + gross(e), "Melder = " + gross(e))) {
                if (!ERKENNER.detect(text).isEmpty()) {
                    verstoesse.add("Eintrag der Laenge " + e.length());
                }
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void eintragAlsZweitesWort_beendetDieFolgeNachDemErstenWort() {
        String erster = SynthetischeNamen.ANNA;
        for (String e : Ausnahmen.eintraege()) {
            List<Finding> funde = ERKENNER.detect("Herr " + erster + " " + gross(e));
            assertEquals(1, funde.size(), "Eintrag der Laenge " + e.length());
            assertEquals(erster, funde.get(0).originalValue(), "Eintrag der Laenge " + e.length());
        }
    }

    // ------------------------------------------------------------------ keine Personennamen, alle Ausloeserwoerter

    @Test
    void keinEintrag_istVornameOderNachnameBaustein() {
        Set<String> namen = new HashSet<>();
        for (String s : SynthetischeNamen.VORNAMEN) {
            namen.add(falte(s));
        }
        for (String s : SynthetischeNamen.VORSILBEN) {
            namen.add(falte(s));
        }
        // Die Endungen allein (frau, berg, ...) sind keine Namen; "Frau" steht als Anrede auf der Liste.
        for (String s : SynthetischeNamen.alleNachnamen()) {
            namen.add(falte(s));
        }
        for (String e : Ausnahmen.eintraege()) {
            assertFalse(namen.contains(e), "Eintrag ist ein Name-Baustein, Laenge " + e.length());
        }
    }

    @Test
    void jedesEinwortigeAusloeserwortOhnePunkt_stehtAufDerListe() {
        int geprueft = 0;
        for (Map.Entry<String, List<String>> art : WaechterKopie.ausloeser().entrySet()) {
            for (String wort : art.getValue()) {
                if (wort.indexOf(' ') < 0 && wort.indexOf('.') < 0) {
                    assertTrue(Ausnahmen.eintraege().contains(falte(wort)),
                            "Ausloeserwort fehlt, Art " + art.getKey() + ", Laenge " + wort.length());
                    geprueft++;
                }
            }
        }
        assertTrue(geprueft >= 30, "zu wenige einwortige Ausloeser geprueft: " + geprueft);
    }

    @Test
    void titelUndKuerzelOhnePunkt_stehenAufDerListe() {
        for (String s : List.of("dr", "prof", "hr", "fr", "fa", "dipl", "ing", "med")) {
            assertTrue(Ausnahmen.eintraege().contains(s), "Kuerzel fehlt, Laenge " + s.length());
        }
    }

    private static String falte(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            sb.append(NameZeichen.falte(s.charAt(i)));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ Vergleich

    @Test
    void enthaelt_ohneGrossKleinschreibung_ganzesWort() {
        assertTrue(Ausnahmen.enthaelt("Administrator", 0, 13));
        assertTrue(Ausnahmen.enthaelt("ADMINISTRATOR", 0, 13));
        assertTrue(Ausnahmen.enthaelt("x Team y", 2, 6));
        assertFalse(Ausnahmen.enthaelt("x Teams y", 2, 7), "ein Teil oder eine Verlaengerung ist kein Eintrag");
        assertFalse(Ausnahmen.enthaelt("x Tea y", 2, 5));
        assertFalse(Ausnahmen.enthaelt("Team", 0, 0), "leerer Ausschnitt");
        assertFalse(Ausnahmen.enthaelt("Team", 2, 1), "negativer Ausschnitt");
    }

    @Test
    void enthaelt_umlauteGrossUndKlein_scharfesSBleibt() {
        String gruesse = "GR" + (char) 0xDC + (char) 0xDF + "E";
        assertTrue(Ausnahmen.enthaelt(gruesse, 0, gruesse.length()), "Gr" + "ue" + " mit Umlaut und scharfem S");
        String ohneUmlaut = "GRUSSE";
        assertFalse(Ausnahmen.enthaelt(ohneUmlaut, 0, ohneUmlaut.length()), "Ersatzschreibung ist ein anderes Wort");
        String gross = "GR" + (char) 0xDC + (char) 0x1E9E + "E";
        assertFalse(Ausnahmen.enthaelt(gross, 0, gross.length()), "scharfes S gross faltet nicht");
    }

    @Test
    void enthaelt_laengereAlsDreissigZeichen_nie_undKeinTextInDerMeldung() {
        String lang = "T" + "e".repeat(40);
        assertFalse(Ausnahmen.enthaelt(lang, 0, lang.length()));
        assertFalse(Ausnahmen.enthaelt(lang, 0, 31));
        assertEquals(30, Ausnahmen.MAX_WORTLAENGE);
    }
}
