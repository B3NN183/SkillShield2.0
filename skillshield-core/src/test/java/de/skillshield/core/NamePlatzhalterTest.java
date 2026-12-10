package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Platzhalter der NAME-Funde (Plan personennamen-erkennung, T-4; Anforderung AK-18, D-12, P-1, G-2): Der Zaehler
 * gilt ueber alle Typen (der Name vor der E-Mail-Adresse bekommt {@code NAME_1}, alle spaeteren Platzhalter
 * verschieben sich um eins), gleicher Wert gleicher Platzhalter, andere Schreibweise anderer Platzhalter, ein
 * freistehendes Vorkommen bleibt stehen; Ausloeser, Doppelpunkt, Leerraum, Satzzeichen und Klammern bleiben
 * byte-gleich, die Rueckuebersetzung ist zeichengleich. Alle Namen stammen aus {@link SynthetischeNamen}.
 */
class NamePlatzhalterTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String ANNA = SynthetischeNamen.ANNA;
    private static final String AT = SynthetischeServer.AT;
    private static final String N2 = SynthetischeTelefon.N2;

    private static final TextScanner SCANNER = TextScanner.standard();

    private static PseudonymizationResult ersetze(String text) {
        List<Finding> funde = SCANNER.scan(text);
        return new Pseudonymizer().pseudonymize(text, funde);
    }

    private static void roundtrip(String text, PseudonymizationResult p) {
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text(), "Roundtrip zeichengleich");
    }

    @Test
    void zaehlerGiltUeberAlleTypen_nameVorEmailVorTelefon() {
        String email = "anna." + F.toLowerCase(Locale.ROOT) + AT + "kv-beispiel.example";
        String text = "Melder: " + ANNA + " " + F + " (" + email + "), Tel. " + N2;
        PseudonymizationResult p = ersetze(text);
        assertEquals("Melder: [[NAME_1]] ([[EMAIL_2]]), Tel. [[TELEFON_3]]", p.text());
        roundtrip(text, p);
    }

    @Test
    void zaehlerGiltUeberAlleTypen_einNameNachDemTelefon() {
        String text = "Tel. " + N2 + ", danach Herr " + B + " und Bearbeiter: " + ANNA;
        PseudonymizationResult p = ersetze(text);
        assertEquals("Tel. [[TELEFON_1]], danach Herr [[NAME_2]] und Bearbeiter: [[NAME_3]]", p.text());
        roundtrip(text, p);
    }

    @Test
    void gleicherWertGleicherPlatzhalter_ueberAnredeUndRollenwort_nameImmerErsetzt() {
        String text = "Herr " + B + " hat angerufen. Melder: " + B + ". Ansprechpartner: " + B + ", " + ANNA + ".";
        PseudonymizationResult p = ersetze(text);
        assertEquals("Herr [[NAME_1]] hat angerufen. Melder: [[NAME_1]]. Ansprechpartner: [[NAME_2]].", p.text());
        assertFalse(p.text().contains(B));
        assertEquals(2, p.mapping().size(), "zwei verschiedene Werte");
        roundtrip(text, p);
    }

    @Test
    void andereSchreibweise_andererPlatzhalter_G02() {
        String text = "Herr " + B + ". Herr " + SynthetischeNamen.genitiv(B) + " Konto. Melder: " + ANNA + " " + B
                + ". Melder: " + B + ", " + ANNA + ".";
        PseudonymizationResult p = ersetze(text);
        assertEquals("Herr [[NAME_1]]. Herr [[NAME_2]] Konto. Melder: [[NAME_3]]. Melder: [[NAME_4]].", p.text());
        roundtrip(text, p);
    }

    @Test
    void einFreistehendesVorkommenBleibtStehen_G01() {
        String text = "Melder: " + B + ". Spaeter schreibt " + B + " noch einmal.";
        PseudonymizationResult p = ersetze(text);
        assertEquals("Melder: [[NAME_1]]. Spaeter schreibt " + B + " noch einmal.", p.text());
        roundtrip(text, p);
    }

    @Test
    void ausloeserTitelDoppelpunktLeerraumSatzzeichenUndKlammern_bleibenByteGleichStehen() {
        String text = "(Frau Prof. Dr. med. " + F + "), Melder =\t" + ANNA + "; Bearbeiter:" + B
                + ".\n\tAssigned   to : " + SynthetischeNamen.CARL_TESTMANN + "!\n";
        PseudonymizationResult p = ersetze(text);
        assertEquals("(Frau Prof. Dr. med. [[NAME_1]]), Melder =\t[[NAME_2]]; Bearbeiter:[[NAME_3]].\n\t"
                + "Assigned   to : [[NAME_4]]!\n", p.text());
        assertTrue(p.text().contains("\t"), "der Tabulator bleibt");
        roundtrip(text, p);
    }

    @Test
    void kommaFormEinPlatzhalterFuerBeideWoerterUndKomma() {
        String text = "Ansprechpartner: " + F + ", " + ANNA + " (Vertretung)";
        PseudonymizationResult p = ersetze(text);
        assertEquals("Ansprechpartner: [[NAME_1]] (Vertretung)", p.text());
        roundtrip(text, p);
    }
}
