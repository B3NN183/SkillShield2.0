package de.skillshield.core.recognizer.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import de.skillshield.core.SynthetischeNamen;
import java.text.Normalizer;
import org.junit.jupiter.api.Test;

/**
 * Die Namensfolge nach D-8 und D-9 (Plan personennamen-erkennung, Kapitel 1.4), direkt aufgerufen: Initiale, Partikel,
 * Bindestrich-Teile, Apostroph, Genitiv, Laengen 2, 30 und 31, Surrogate, zerlegte Umlaute, Rechtsformen, Kennungen,
 * Ausnahmeliste, die engere Form E-2 und die Luecken- und Titelhilfen. Namen stammen nur aus
 * {@link SynthetischeNamen}; Meldungen nennen nur Zahlen.
 */
class NamensfolgeTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String M = SynthetischeNamen.MUSTERFRAU;
    private static final String ANNA = SynthetischeNamen.ANNA;
    private static final String CARL = SynthetischeNamen.CARL;

    /** Der gelesene Teil des Textes ab Position 0 oder {@code null}. */
    private static String gelesen(String text) {
        Namensfolge.Folge f = Namensfolge.lese(text, 0);
        return f == null ? null : text.substring(f.start(), f.ende());
    }

    private static int woerter(String text) {
        return Namensfolge.lese(text, 0).woerter();
    }

    // ------------------------------------------------------------------ Form der Folge

    @Test
    void einNamenswort_undZweiNamenswoerter() {
        assertEquals(B, gelesen(B));
        assertEquals(1, woerter(B));
        assertEquals(ANNA + " " + F, gelesen(ANNA + " " + F + " hat angerufen"));
        assertEquals(2, woerter(ANNA + " " + F + " hat"));
    }

    @Test
    void mehrAlsZweiWoerter_nurDieErstenZweiGehoeren_dazu_G10() {
        String text = CARL + " " + ANNA + " " + B;
        assertEquals(CARL + " " + ANNA, gelesen(text));
    }

    @Test
    void partikel_gehoertDazu_wennEinNamenswortFolgt_sonstNicht() {
        assertEquals(CARL + " von " + B, gelesen(CARL + " von " + B));
        assertEquals(CARL + " zur " + F, gelesen(CARL + " zur " + F + "."));
        assertEquals(2, woerter(CARL + " van " + B));
        assertEquals(CARL, gelesen(CARL + " von hause"), "kleines Wort hinter dem Partikel: Partikel nicht dabei");
        assertEquals(CARL, gelesen(CARL + " von"), "Partikel am Ende");
        assertEquals(CARL, gelesen(CARL + " vonder " + B), "kein Partikel ohne Leerzeichen dahinter");
    }

    @Test
    void initiale_gehoertDazu_wennEinNamenswortFolgt_G16() {
        assertEquals("T. " + B, gelesen("T. " + B));
        assertEquals(1, woerter("T. " + B));
        assertEquals("T. " + ANNA + " " + F, gelesen("T. " + ANNA + " " + F));
        assertNull(gelesen("T. "), "Initiale ohne Namenswort");
        assertNull(gelesen("T."), "Initiale am Ende");
        assertNull(gelesen("T.hat"), "kein Leerzeichen hinter dem Punkt");
        assertNull(gelesen("T. K. " + B), "zwei Initialen");
        assertNull(gelesen("T. klein"), "kleines Wort hinter der Initiale");
        assertNull(gelesen("T.  " + B), "zwei Leerzeichen hinter der Initiale");
    }

    @Test
    void bindestrich_jederTeilMussDieFormErfuellen_P4() {
        assertEquals(SynthetischeNamen.BEISPIEL_MUSTERFRAU, gelesen(SynthetischeNamen.BEISPIEL_MUSTERFRAU));
        assertEquals(ANNA + " " + SynthetischeNamen.BEISPIEL_MUSTERFRAU,
                gelesen(ANNA + " " + SynthetischeNamen.BEISPIEL_MUSTERFRAU));
        assertNull(gelesen("Beispiel-IT"), "ein Teil nur aus Grossbuchstaben");
        assertNull(gelesen("IT-Betrieb"), "erster Teil nur Grossbuchstaben");
        assertNull(gelesen("Support-Team"), "beide Teile auf der Ausnahmeliste");
        assertNull(gelesen("Hersteller-Hotline"), "erster Teil auf der Ausnahmeliste");
        assertNull(gelesen("Monitoring-System"), "beide Teile auf der Ausnahmeliste");
        assertNull(gelesen(M + "-Team"), "letzter Teil auf der Ausnahmeliste");
        assertEquals(M, gelesen(M + "- hat"), "Bindestrich vor einem Leerzeichen endet das Wort");
        assertEquals(M, gelesen(M + "-"), "Bindestrich am Textende");
        assertNull(gelesen(M + "-2"), "Bindestrich vor einer Ziffer: Kennung");
        assertNull(gelesen(M + "-x2"), "Bindestrich vor einem Buchstaben: weiterer Teil, aber Kennung dahinter");
    }

    @Test
    void apostroph_gerade_und_typografisch() {
        assertEquals(SynthetischeNamen.O_BEISPIEL, gelesen(SynthetischeNamen.O_BEISPIEL));
        String typografisch = "O" + (char) 0x2019 + "Beispiel";
        assertEquals(typografisch, gelesen(typografisch));
        assertEquals(B, gelesen(B + "'"), "Apostroph am Ende gehoert nicht dazu");
        assertEquals(B, gelesen(B + "' hat"));
    }

    @Test
    void genitiv_dasSBleibtImNamenswort() {
        assertEquals(SynthetischeNamen.genitiv(B), gelesen(SynthetischeNamen.genitiv(B) + " Konto"));
    }

    @Test
    void satzzeichenHinterDemLetztenWort_gehoerenNichtZumFund() {
        for (String z : new String[] {",", ".", ";", ":", ")", "\"", "!", "?"}) {
            assertEquals(B, gelesen(B + z + " weiter"), "Zeichen " + z);
        }
        assertEquals(B, gelesen(B + ", Tel."));
    }

    // ------------------------------------------------------------------ Laengen und Zeichen

    @Test
    void laengen_zweiUndDreissigZeichenGelten_einsUndEinunddreissigNicht() {
        assertEquals("Ab", gelesen("Ab"));
        assertNull(gelesen("A"));
        String dreissig = "B" + "e".repeat(29);
        String einunddreissig = "B" + "e".repeat(30);
        assertEquals(dreissig, gelesen(dreissig));
        assertNull(gelesen(einunddreissig));
        assertNull(gelesen("B" + "e".repeat(5000)), "sehr langes Wort");
    }

    @Test
    void surrogate_einBuchstabeAusserhalbDerGrundebeneZaehltAlsEinZeichen() {
        String gross = new String(Character.toChars(0x10400));
        String klein = new String(Character.toChars(0x10428));
        String wort = gross + klein;
        assertEquals(wort, gelesen(wort + " hat"), "ein Wort aus zwei Codepoints (vier Zeichen)");
        assertNull(gelesen(gross), "ein Codepoint ist zu kurz");
        assertNull(gelesen(B + new String(Character.toChars(0x1D7D8))), "Ziffer ausserhalb der Grundebene dahinter");
    }

    @Test
    void zerlegterUmlaut_istKeinNamenswort_G6() {
        String zerlegt = Normalizer.normalize(SynthetischeNamen.PRUEFSTEIN, Normalizer.Form.NFD);
        assertNull(gelesen(zerlegt));
        assertEquals(SynthetischeNamen.PRUEFSTEIN, gelesen(SynthetischeNamen.PRUEFSTEIN),
                "der zusammengesetzte Umlaut ist ein Namenswort");
        assertNull(gelesen(B + (char) 0x301), "kombinierendes Zeichen dahinter");
    }

    @Test
    void kennungenAdressenPfade_hinterDemWort_machenEsZuKeinemNamenswort() {
        for (String rest : new String[] {"_2", "2", "@kv-beispiel.example", "\\x", "/x", ".pdf", "-2", ".7", "_"}) {
            assertNull(gelesen(B + rest), "Rest " + rest);
        }
        assertEquals(B, gelesen(B + "."), "Punkt am Ende");
        assertEquals(B, gelesen(B + ". Danach"), "Punkt vor Leerzeichen");
    }

    @Test
    void schreibweisen_nurAnfangsgrossbuchstabeGenuegt_G6() {
        assertNull(gelesen("TESTMANN"), "nur Grossbuchstaben");
        assertNull(gelesen("ArvisPro"), "innerer Grossbuchstabe");
        assertNull(gelesen("McBeispiel"), "innerer Grossbuchstabe");
        assertNull(gelesen(B.toLowerCase(java.util.Locale.ROOT)), "klein geschrieben");
        assertNull(gelesen("4711"));
        assertNull(gelesen(""));
    }

    @Test
    void leerraumInDerFolge_nurEinLeerzeichen_G15() {
        assertEquals(ANNA, gelesen(ANNA + "  " + F), "zwei Leerzeichen");
        assertEquals(ANNA, gelesen(ANNA + (char) 0xA0 + F), "geschuetztes Leerzeichen");
        assertEquals(ANNA, gelesen(ANNA + (char) 0x202F + F), "schmales Leerzeichen");
        assertEquals(ANNA, gelesen(ANNA + "\t" + F), "Tabulator");
        assertEquals(ANNA, gelesen(ANNA + "\n" + F), "Zeilenumbruch");
        assertEquals(ANNA, gelesen(ANNA + " " + "klein"), "kleines zweites Wort");
    }

    // ------------------------------------------------------------------ Ausnahmeliste, Rechtsform, E-2

    @Test
    void ausnahmeliste_erstesWortKeineFolge_zweitesWortBeendetDieFolge() {
        assertNull(gelesen("Administrator"));
        assertNull(gelesen("Kunde " + B));
        assertEquals(ANNA, gelesen(ANNA + " Team"));
        assertEquals(ANNA, gelesen(ANNA + " Support"));
        assertEquals(ANNA, gelesen(ANNA + " Hand"));
    }

    @Test
    void rechtsform_hinterDemErstenOderZweitenWort_machtDieFolgeZuKeiner() {
        for (String form : new String[] {"GmbH", "AG", "KG", "mbH", "eG", "e. V.", "e.V.", "OHG", "UG", "Co."}) {
            assertNull(gelesen(B + " " + form), "nach dem ersten Wort: " + form);
            assertNull(gelesen(ANNA + " " + F + " " + form), "nach dem zweiten Wort: " + form);
        }
        assertEquals(B, gelesen(B + " AGB"), "AGB ist keine Rechtsform");
        assertEquals(B + " Cox", gelesen(B + " Cox"), "Cox ist keine Rechtsform, sondern ein Namenswort");
        assertNull(gelesen(B + " GmbH."), "Satzzeichen hinter der Rechtsform");
        assertEquals(B + " Gmb", gelesen(B + " Gmb"), "ein Teil der Rechtsform ist keine");
    }

    @Test
    void engereFormE2_zweitesWortMitHauptwortEndung_gehoertNichtZumNamen_G18() {
        String taet = "Aktivit" + (char) 0xE4 + "t";
        for (String hauptwort : new String[] {"Berechtigung", "Freiheit", "Wichtigkeit", "Mannschaft", "Funktion",
                taet, "Ergebnis", "AKTION"}) {
            assertEquals(CARL, gelesen(CARL + " " + hauptwort), "Hauptwort " + hauptwort.length());
            assertEquals(1, woerter(CARL + " " + hauptwort));
        }
        assertEquals(CARL, gelesen(CARL + " von Berechtigung"), "der Partikel gehoert dann nicht dazu");
        assertEquals(CARL + " " + F, gelesen(CARL + " " + F), "ein Nachname bleibt");
        assertEquals(B + "ung", gelesen(B + "ung"), "das erste Wort darf so enden");
    }

    // ------------------------------------------------------------------ Luecke und Titel

    @Test
    void lueckeEnde_dreiLeerzeichenArten_tabNurMitSchalter_keinUmbruch() {
        assertEquals(3, Namensfolge.lueckeEnde("a  b", 1, false), "zwei Leerzeichen ab 1 enden bei 3");
        assertEquals(1, Namensfolge.lueckeEnde("ab", 1, false), "keine Luecke");
        assertEquals(3, Namensfolge.lueckeEnde("a" + (char) 0xA0 + (char) 0x202F + "b", 1, false));
        assertEquals(1, Namensfolge.lueckeEnde("a\tb", 1, false));
        assertEquals(2, Namensfolge.lueckeEnde("a\tb", 1, true));
        assertEquals(1, Namensfolge.lueckeEnde("a\nb", 1, true));
        assertEquals(2, Namensfolge.lueckeEnde("a ", 1, false), "Luecke am Textende");
    }

    @Test
    void titelEnde_beliebigVieleTitel_jeMitLuecke_P7() {
        assertEquals(4, Namensfolge.titelEnde("Dr. " + B, 0));
        assertEquals(10, Namensfolge.titelEnde("Prof. Dr. " + B, 0));
        assertEquals(15, Namensfolge.titelEnde("Prof. Dr. med. " + B, 0));
        assertEquals(15, Namensfolge.titelEnde("PROF. DR. MED. " + B, 0), "Grossschreibung gleichgueltig");
        assertEquals(0, Namensfolge.titelEnde("Dr." + B, 0), "kein Leerzeichen dahinter");
        assertEquals(0, Namensfolge.titelEnde(B, 0));
        assertEquals(0, Namensfolge.titelEnde("Dipl.-Ing. " + B, 0), "weitere Titel unterbrechen (G-14)");
        assertEquals(0, Namensfolge.titelEnde("Dr.", 0), "Titel am Textende");
    }
}
