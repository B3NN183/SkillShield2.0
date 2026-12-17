package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.FesteTexterkennung;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Bereinigung des erkannten Textes (datei-import-screenshots D-9, D-25, AK-19, AK-21, AK-22): je Punkt von PDF D-4
 * ein Test, zuerst an {@code BildBereinigung} selbst, dann mit fester Ausgabe der Texterkennung ueber die Fassade
 * (Text und Zahlen im Bericht). Das Seitenende U+000C wird entfernt, nichts wird gekuerzt, eine Marke mit weichem
 * Trennstrich mitten darin wird nach der Bereinigung als Fund erkannt. Jedes Sonderzeichen steht als benannte
 * Konstante aus {@link Zeichen} (aus der Codepunkt-Zahl gebildet) oder als Escape; die Datei ist reines ASCII.
 */
class BildBereinigungTest {

    private static final String FI = Zeichen.LIGATUR_FI;
    private static final String NBSP = Zeichen.GESCHUETZT;
    private static final String WEICH = Zeichen.WEICH;
    private static final String FORMFEED = Zeichen.FORMFEED;

    private static BildBereinigung.Ergebnis bereinige(String roh) {
        return BildBereinigung.bereinigen(roh);
    }

    // ------------------------------------------------------------------------------ Punkte (1) bis (5)

    @Test
    void ligaturen_werdenAufgeloest_undGezaehlt() {
        String roh = String.join("|", Zeichen.LIGATUR_FF, Zeichen.LIGATUR_FI, Zeichen.LIGATUR_FL,
                Zeichen.LIGATUR_FFI, Zeichen.LIGATUR_FFL, Zeichen.LIGATUR_LANGES_S_T, Zeichen.LIGATUR_ST);
        BildBereinigung.Ergebnis e = bereinige(roh);
        assertEquals("ff|fi|fl|ffi|ffl|st|st", e.text());
        assertEquals(7, e.aufgeloest());
        assertEquals(0, e.entfernt());
    }

    @Test
    void geschuetzteLeerzeichen_werdenLeerzeichen_undGezaehlt() {
        BildBereinigung.Ergebnis e = bereinige("a" + NBSP + "b" + Zeichen.SCHMAL_GESCHUETZT + "c");
        assertEquals("a b c", e.text());
        assertEquals(2, e.aufgeloest());
        assertEquals(0, e.entfernt());
    }

    @Test
    void weicheTrennstricheUndZeichenOhneBreite_werdenEntfernt_undGezaehlt() {
        BildBereinigung.Ergebnis e = bereinige("ab" + WEICH + "c" + Zeichen.OHNE_BREITE + "d"
                + Zeichen.OHNE_BREITE_NICHT_VERBINDEND + "e" + Zeichen.OHNE_BREITE_VERBINDEND + "f"
                + Zeichen.WORTVERBINDER + "g" + Zeichen.BOM + "h");
        assertEquals("abcdefgh", e.text());
        assertEquals(0, e.aufgeloest());
        assertEquals(6, e.entfernt());
    }

    @Test
    void steuerzeichenErsatzzeichenUndFormfeed_werdenEntfernt_zeilenumbruchUndTabulatorBleiben() {
        String roh = "a\u0001b\u0007c\u007Fd\u0085e\n\tf\uD800g\uDC00h" + Zeichen.ERSATZ + "i"
                + Zeichen.NICHTZEICHEN_1 + "j" + Zeichen.NICHTZEICHEN_2 + "k" + FORMFEED;
        BildBereinigung.Ergebnis e = bereinige(roh);
        assertEquals("abcde\n\tfghijk", e.text());
        assertEquals(0, e.aufgeloest());
        assertEquals(10, e.entfernt(), "4 Steuerzeichen, 2 unpaarige Ersatzzeichen, 3 Nichtzeichen, Formfeed");
    }

    @Test
    void einPaarigesErsatzzeichen_einEmoji_bleibt() {
        String emoji = new String(Character.toChars(0x1F600));
        BildBereinigung.Ergebnis e = bereinige("a" + emoji + "b");
        assertEquals("a" + emoji + "b", e.text());
        assertEquals(0, e.entfernt());
    }

    @Test
    void wagenruecklauf_wirdZumZeilenumbruch_ohneZaehlung() {
        BildBereinigung.Ergebnis e = bereinige("a\r\nb\rc\n\rd");
        assertEquals("a\nb\nc\n\nd", e.text());
        assertEquals(0, e.aufgeloest() + e.entfernt());
    }

    @Test
    void umlauteEszettEuroAnfuehrungszeichenBindestricheUndTabulatoren_bleibenUnveraendert() {
        String roh = Zeichen.UMLAUTE + " " + Zeichen.EURO + " " + Zeichen.ANFUEHRUNG_UNTEN + "und"
                + Zeichen.ANFUEHRUNG_OBEN + " " + Zeichen.SPITZ_AUF + "ja" + Zeichen.SPITZ_ZU + " - "
                + Zeichen.GEDANKENSTRICH + " " + Zeichen.TRENNSTRICH + " \t x";
        BildBereinigung.Ergebnis e = bereinige(roh);
        assertEquals(roh, e.text());
        assertEquals(0, e.aufgeloest() + e.entfernt());
    }

    @Test
    void nichtsWirdGekuerzt_auchNichtLeerzeilenAmAnfangUndLeerraumAmEnde() {
        String roh = "\n\n  Text  \n\n\n";
        assertEquals(roh, bereinige(roh).text());
        assertEquals("Zeile\n", bereinige("Zeile\n" + FORMFEED).text(), "nur das Formfeed geht, der Umbruch bleibt");
        assertEquals("  \n \t\n", bereinige("  \n \t\n" + FORMFEED).text());
    }

    @Test
    void einText_derNurAusLeerraumBesteht_bleibtLeerraum_undWirdNichtAufLaengeNullGekuerzt() {
        BildBereinigung.Ergebnis e = bereinige(" \n\t " + NBSP + FORMFEED);
        assertEquals(" \n\t  ", e.text());
    }

    @Test
    void dieTextdarstellung_nenntNurZahlen() {
        String s = bereinige("geheimer Text" + FI).toString();
        assertFalse(s.contains("geheim"));
        assertTrue(s.contains("aufgeloest=1"), s);
    }

    @Test
    void einSehrLangerText_wirdLinearBereinigt() {
        int teile = 300_000;
        String baustein = "a" + FI + WEICH + NBSP + "\r\n" + FORMFEED;
        String roh = baustein.repeat(teile);
        BildBereinigung.Ergebnis e = assertTimeoutPreemptively(Duration.ofSeconds(60), () -> bereinige(roh));
        assertEquals(teile * 5, e.text().length(), "a, f, i, Leerzeichen und Umbruch je Teil");
        assertEquals(teile * 2, e.aufgeloest(), "Ligatur und geschuetztes Leerzeichen");
        assertEquals(teile * 2, e.entfernt(), "weicher Trennstrich und Formfeed");
    }

    // ------------------------------------------------------------------------------ Zeilen mit Trennstrich

    @Test
    void zeilenMitTrennstrich_zaehltNachBuchstabeOderZiffer_ueberAlleVierZeichen() {
        String text = "Verbindung zu dbsrv-\nora01 steht\nLog-\nDatei ab2-\nxy";
        assertEquals(3, BildBereinigung.zeilenMitTrennstrich(text));
        assertEquals(1, BildBereinigung.zeilenMitTrennstrich("ab" + Zeichen.TRENNSTRICH));
        assertEquals(1, BildBereinigung.zeilenMitTrennstrich("ab" + Zeichen.FESTER_TRENNSTRICH));
        assertEquals(1, BildBereinigung.zeilenMitTrennstrich("ab" + WEICH));
        assertEquals(1, BildBereinigung.zeilenMitTrennstrich("ab-  \t"), "Leerraum nach dem Strich zaehlt nicht");
        assertEquals(2, BildBereinigung.zeilenMitTrennstrich("ab-\r\ncd-\r\nef"), "auch mit Wagenruecklauf");
        assertEquals(2, BildBereinigung.zeilenMitTrennstrich("ab-\rcd-\ref"), "auch mit einzelnem Wagenruecklauf");
    }

    @Test
    void zeilenMitTrennstrich_zaehltNichtOhneBuchstabeOderZiffer_nichtBeiEinemZeichen_nichtMitten() {
        assertEquals(0, BildBereinigung.zeilenMitTrennstrich("-"));
        assertEquals(0, BildBereinigung.zeilenMitTrennstrich("a -"), "ein Strich nach Leerzeichen");
        assertEquals(0, BildBereinigung.zeilenMitTrennstrich("ende. -"));
        assertEquals(0, BildBereinigung.zeilenMitTrennstrich("a-b\nc-d"), "ein Strich mitten im Wort");
        assertEquals(0, BildBereinigung.zeilenMitTrennstrich("--"), "kein Buchstabe davor");
        assertEquals(0, BildBereinigung.zeilenMitTrennstrich(""));
        assertEquals(1, BildBereinigung.zeilenMitTrennstrich("a-"), "zwei Zeichen genuegen");
    }

    // ------------------------------------------------------------------------------ ueber die Fassade (AK-19)

    @Test
    void ueberDieFassade_ligaturGeschuetztesLeerzeichenWeicherStrichUndFormfeed_sindImTextUndImBericht()
            throws DateiAbgelehnt {
        String roh = "Kon" + FI + "guration" + NBSP + "ge" + WEICH + Zeichen.AE + "ndert"
                + Zeichen.OHNE_BREITE + FORMFEED;
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen(roh);
        assertEquals("Konfiguration ge" + Zeichen.AE + "ndert", e.text());
        assertEquals(2, e.bericht().aufgeloesteZeichen());
        assertEquals(3, e.bericht().entfernteZeichen());
        assertEquals(BildFassadeHilfe.BREITE, e.bericht().breite());
        assertEquals(BildFassadeHilfe.HOEHE, e.bericht().hoehe());
    }

    @Test
    void ueberDieFassade_steuerzeichenUndErsatzzeichen_sindWeg_umlauteEuroTabulatorBleiben() throws DateiAbgelehnt {
        String gut = "Preis\t5 " + Zeichen.EURO + " " + Zeichen.ANFUEHRUNG_UNTEN + "gro" + Zeichen.ESZETT
                + Zeichen.ANFUEHRUNG_OBEN;
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen(gut + "\u0001\uD800" + Zeichen.ERSATZ);
        assertEquals(gut, e.text());
        assertEquals(0, e.bericht().aufgeloesteZeichen());
        assertEquals(3, e.bericht().entfernteZeichen());
    }

    @Test
    void ueberDieFassade_eineMarkeMitWeichemTrennstrichMittendrin_wirdNachDerBereinigungAlsFundErkannt()
            throws DateiAbgelehnt {
        String marke = BildTestwerte.email(3);
        String roh = "Bitte melden bei " + marke.substring(0, 6) + WEICH + marke.substring(6) + " danke";
        assertTrue(DateiTestHilfe.standard().apply(roh).stream().noneMatch(f -> f.originalValue().equals(marke)),
                "vor der Bereinigung steht die Marke nicht ganz im Text");
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen(roh);
        List<Finding> funde = DateiTestHilfe.standard().apply(e.text());
        assertTrue(funde.stream().anyMatch(f -> f.type().equals(FindingType.EMAIL)
                && f.originalValue().equals(marke)), "die Marke ist nach der Bereinigung ein Fund");
        assertEquals(1, e.bericht().entfernteZeichen());
    }

    @Test
    void ueberDieFassade_nichtsWirdGekuerzt_auchLeerzeilenAmAnfangUndEnde() throws DateiAbgelehnt {
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen("\n\nZeile eins\nZeile zwei  \n\n\n");
        assertEquals("\n\nZeile eins\nZeile zwei  \n\n\n", e.text());
        assertEquals(2, e.bericht().zeilen(), "nur Zeilen mit Inhalt zaehlen");
    }

    @Test
    void ueberDieFassade_dasFeste_ergebnis_wirdNichtVeraendert_wennKeinPunktgreift() throws DateiAbgelehnt {
        FesteTexterkennung t = FesteTexterkennung.fest("Fehler 0x80070005 in Version 4.2 am Datum x");
        assertEquals("Fehler 0x80070005 in Version 4.2 am Datum x", BildFassadeHilfe.lesen(t).text());
    }
}
