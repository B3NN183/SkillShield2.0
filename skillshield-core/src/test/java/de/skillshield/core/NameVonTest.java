package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.name.NameTypen;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Quelle {@code name-von} (Plan personennamen-erkennung, T-5; Anforderung D-6, AK-8): alle elf Formeln
 * ({@code gemeldet von}, {@code erstellt von}, {@code i. A.}, {@code im Auftrag von} u. a.), Schreibweisen, die Faelle
 * ohne Fund (Ausnahmeliste, Zahl, Zeilenumbruch, Wortteil), Folgen mit mehreren Woertern und das Zusammenspiel mit
 * Anrede, Platzhalter und Rueckuebersetzung. Alle Namen stammen aus {@link SynthetischeNamen}; Meldungen nennen nur
 * Zahlen.
 */
class NameVonTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String M = SynthetischeNamen.MUSTERFRAU;
    private static final String ANNA = SynthetischeNamen.ANNA;
    private static final String CARL = SynthetischeNamen.CARL;
    private static final String CARL_T = SynthetischeNamen.CARL_TESTMANN;
    private static final String ANNA_F = SynthetischeNamen.ANNA_BEISPIELFRAU;

    /** Die elf Formeln in der Schreibweise der Anforderung (D-6). */
    private static final List<String> FORMELN = List.of("gemeldet von", "gemeldet durch", "erstellt von",
            "angelegt von", "bearbeitet von", "i. A.", "i.A.", "i. V.", "i.V.", "im Auftrag", "im Auftrag von");

    private static final TextScanner SCANNER = TextScanner.standard();

    private static List<Finding> namen(String text) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : SCANNER.scan(text)) {
            if (NameStand.istNameFund(f)) {
                liste.add(f);
            }
        }
        return liste;
    }

    private static List<String> werte(String text) {
        return namen(text).stream().map(Finding::originalValue).toList();
    }

    private static void genauEinFund(String text, String wert) {
        List<Finding> funde = namen(text);
        assertEquals(1, funde.size(), "Zahl der NAME-Funde, Textlaenge " + text.length());
        Finding f = funde.get(0);
        assertEquals(wert, f.originalValue(), "Fundwert, Textlaenge " + text.length());
        assertEquals(wert, text.substring(f.start(), f.end()), "Bereich passt zum Wert");
        assertEquals(0.80, f.confidence(), "Konfidenz, Textlaenge " + text.length());
        assertEquals(ConfidenceLevel.WAHRSCHEINLICH, f.level());
        assertEquals("name-von", f.source(), "Quelle, Textlaenge " + text.length());
        assertEquals(NameTypen.NAME, f.type());
    }

    private static void keinNamenFund(String text) {
        assertEquals(List.of(), namen(text), "NAME-Funde, Textlaenge " + text.length());
    }

    @Test
    void ak8_referenz_dasTicketWurdeGemeldetVon() {
        String text = "Das Ticket wurde gemeldet von " + ANNA_F + ".";
        genauEinFund(text, ANNA_F);
        assertEquals(text.indexOf(ANNA_F) + ANNA_F.length(), namen(text).get(0).end(), "der Punkt gehoert nicht dazu");
    }

    @Test
    void ak8_alleElfFormeln_einFundUeberDieFolge() {
        assertEquals(11, FORMELN.size());
        for (String formel : FORMELN) {
            genauEinFund("Ticket " + formel + " " + ANNA_F + ".", ANNA_F);
            genauEinFund(formel + " " + ANNA_F, ANNA_F);
            genauEinFund("Ticket " + formel + " " + CARL_T + " hat das angelegt", CARL_T);
        }
    }

    @Test
    void ak8_schreibweisen_grossKleinUndMehrereLeerzeichen() {
        for (String text : new String[] {"GEMELDET VON " + ANNA_F, "Gemeldet Von " + ANNA_F, "gEmElDeT vOn " + ANNA_F,
            "gemeldet   von   " + ANNA_F, "I. A. " + ANNA_F, "i.   A. " + ANNA_F, "I.A. " + ANNA_F,
            "IM AUFTRAG VON " + ANNA_F, "Erstellt  von " + ANNA_F, "gemeldet von" + (char) 0xA0 + ANNA_F,
            "gemeldet von" + (char) 0x202F + ANNA_F}) {
            genauEinFund(text, ANNA_F);
        }
    }

    @Test
    void ak8_satzzeichenUndKlammernBleibenStehen() {
        for (String text : new String[] {"erstellt von " + B + ".", "erstellt von " + B + ",",
            "(erstellt von " + B + ")", "\"erstellt von " + B + "\"", "erstellt von " + B + " hat",
            "erstellt von " + B + ";",
            "erstellt von " + B + "\n", "erstellt von " + B + "\r\nDanke", "erstellt von " + B}) {
            genauEinFund(text, B);
        }
    }

    @Test
    void ak8_ausnahmenUndNichtNamen_keinFund() {
        for (String text : new String[] {"erstellt von Hand", "erstellt von Skript", "gemeldet von Nagios",
            "gemeldet von Kunden", "bearbeitet von Dritten", "bearbeitet von Support", "erstellt von System",
            "bearbeitet von 2 Personen", "i. A. gilt", "im Auftrag der Gesch" + (char) 0xE4 + "ftsf" + (char) 0xFC
            + "hrung", "gemeldet von", "gemeldet von ", "gemeldet von\n" + ANNA_F, "gemeldet von\r\n" + ANNA_F,
            "Zugangsdaten erstellt von" + ANNA, "gemeldet von 4711", "gemeldet von INC0004711",
            "gemeldet von " + B.toLowerCase(java.util.Locale.ROOT),
            "gemeldet von " + B.toUpperCase(java.util.Locale.ROOT),
            "gemeldet von ArvisPro", "gemeldet von " + B + "_2", "gemeldet von " + B + ".pdf",
            "gemeldet von " + B + " GmbH", "gemeldet von Firma " + B, "angelegt von [[NAME_1]]",
            "gemeldet\tvon " + ANNA_F, "gemeldet durchAnna"}) {
            keinNamenFund(text);
        }
        // eine Adresse: nur der EMAIL-Fund des Bestands, kein NAME-Fund
        keinNamenFund("gemeldet von " + B + SynthetischeServer.AT + "kv-beispiel.example");
    }

    @Test
    void ak8_ausloeserAlsWortteilOderMitVorzeichen_keinFund() {
        for (String text : new String[] {"xgemeldet von " + ANNA_F, "Haus-erstellt von " + ANNA_F,
            "\\erstellt von " + ANNA_F, "a.i. A. " + ANNA_F, "Ai.A. " + ANNA_F, "Vorgemeldet von " + ANNA_F,
            "gemeldet vonn " + ANNA_F, "im Auftrags " + ANNA_F}) {
            keinNamenFund(text);
        }
    }

    @Test
    void folgen_initialePartikelZweiWoerterUndGrenzen() {
        genauEinFund("erstellt von T. " + B, "T. " + B);
        genauEinFund("erstellt von " + CARL + " von " + B, CARL + " von " + B);
        genauEinFund("erstellt von " + SynthetischeNamen.BEISPIEL_MUSTERFRAU, SynthetischeNamen.BEISPIEL_MUSTERFRAU);
        genauEinFund("erstellt von " + SynthetischeNamen.O_BEISPIEL, SynthetischeNamen.O_BEISPIEL);
        // mehr als zwei Namenswoerter: nur die ersten zwei (G-10)
        assertEquals(List.of(CARL + " " + ANNA), werte("erstellt von " + CARL + " " + ANNA + " " + B));
        // E-2: ein Hauptwort mit Hauptwort-Endung gehoert nicht zum Namen
        assertEquals(List.of(M), werte("erstellt von " + M + " Berechtigung"));
        assertEquals(List.of(ANNA_F), werte("gemeldet von " + ANNA_F + " Rueckmeldung ist da"));
    }

    @Test
    void titelUndAnredeHinterDerFormel_dieAnredeEntscheidet() {
        // Herr, Frau, Dr. stehen auf der Ausnahmeliste: kein von-Fund; die Anrede liest dahinter den Namen
        List<Finding> funde = namen("gemeldet von Herr " + B);
        assertEquals(1, funde.size());
        assertEquals("name-anrede", funde.get(0).source());
        assertEquals(B, funde.get(0).originalValue());
        funde = namen("erstellt von Dr. " + F);
        assertEquals(1, funde.size());
        assertEquals("name-anrede", funde.get(0).source());
        assertEquals(F, funde.get(0).originalValue());
    }

    @Test
    void mehrereFundeInEinerZeile_undMitRollenwort() {
        String text = "erstellt von " + ANNA_F + ", bearbeitet von " + CARL_T + ", i. A. " + B + ".";
        assertEquals(List.of(ANNA_F, CARL_T, B), werte(text));
        for (Finding f : namen(text)) {
            assertEquals("name-von", f.source());
        }
        // mit Rollenwort davor: die Rolle liest den Namen, die Formel dahinter bleibt unberuehrt
        List<Finding> gemischt = namen("Melder: " + ANNA_F + ", gemeldet von " + CARL_T);
        assertEquals(2, gemischt.size());
        assertEquals("name-rolle", gemischt.get(0).source());
        assertEquals("name-von", gemischt.get(1).source());
    }

    @Test
    void platzhalterUndRueckuebersetzung_formelUndSatzzeichenBleibenByteGleich() {
        String text = "Ticket erstellt von " + ANNA_F + " (i. A. " + B + "), gemeldet von " + ANNA_F + ".";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Ticket erstellt von [[NAME_1]] (i. A. [[NAME_2]]), gemeldet von [[NAME_1]].", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
    }

    @Test
    void schonErsetzterText_erzeugtKeinenNeuenFund() {
        keinNamenFund("erstellt von [[NAME_1]]");
        keinNamenFund("im Auftrag von [[NAME_1]] und [[NAME_2]]");
    }

    @Test
    void zeilenFolgenUndRandfaelle() {
        keinNamenFund("");
        keinNamenFund("gemeldet");
        keinNamenFund("gemeldet von");
        keinNamenFund("im Auftrag");
        keinNamenFund("i. A.");
        keinNamenFund("i.A.");
        keinNamenFund("i.A." + ANNA);
        genauEinFund("x\ni. A. " + F, F);
        genauEinFund("Zeile eins\nZeile zwei erstellt von " + F, F);
    }

    // ------------------------------------------------------------------ T-6 (Nachtrag T-5 Nr. 5 a): Doppelpunkt

    @Test
    void t6_doppelpunktHinterDerFormel_alleElfFormeln_einFundUeberDieFolge() {
        for (String formel : FORMELN) {
            genauEinFund("Ticket " + formel + ": " + ANNA_F + ".", ANNA_F);
            genauEinFund(formel + ":" + ANNA_F, ANNA_F);
            genauEinFund(formel + " : " + CARL_T + " hat das angelegt", CARL_T);
            genauEinFund(formel + ":\t" + B, B);
            genauEinFund(formel + ":  " + B + ", Danke", B);
            genauEinFund(formel + ":" + (char) 0xA0 + B, B);
        }
        genauEinFund("Gemeldet von: " + ANNA_F, ANNA_F);
        genauEinFund("Erstellt von:" + B, B);
    }

    @Test
    void t6_doppelpunktHinterDerFormel_dieAusschluesseGeltenWeiter_keinFund() {
        for (String text : new String[] {"gemeldet von: unbekannt", "erstellt von: Hand", "gemeldet von: Nagios",
            "bearbeitet von: Dritten", "erstellt von: System", "gemeldet von: 4711", "gemeldet von: INC0004711",
            "gemeldet von: " + B.toUpperCase(java.util.Locale.ROOT), "gemeldet von: ArvisPro",
            "gemeldet von: " + B + "_2", "gemeldet von: " + B + " GmbH", "gemeldet von: Firma " + B,
            "gemeldet von:\n" + ANNA_F, "gemeldet von:\r\n" + ANNA_F, "gemeldet von:", "gemeldet von: ",
            "gemeldet von:: " + ANNA_F, "gemeldet von:; " + ANNA_F, "gemeldet von; " + ANNA_F,
            "Zugangsdaten erstellt von:" + "x" + ANNA, "xgemeldet von: " + ANNA_F, "gemeldet vonn: " + ANNA_F,
            "gemeldet von  : :" + ANNA_F, "gemeldet von=" + ANNA_F, "gemeldet von= " + ANNA_F,
            "im Auftrag: der Gesch" + (char) 0xE4 + "ftsf" + (char) 0xFC + "hrung", "i. A.: gilt"}) {
            keinNamenFund(text);
        }
    }

    @Test
    void t6_doppelpunkt_pseudonymisierungBleibtByteGleichUndUmkehrbar() {
        String text = "Gemeldet von: " + ANNA_F + ", erstellt von:" + B + ".";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Gemeldet von: [[NAME_1]], erstellt von:[[NAME_2]].", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
    }
}
