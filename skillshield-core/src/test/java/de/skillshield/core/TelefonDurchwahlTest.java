package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import de.skillshield.core.recognizer.telefon.TelefonTypen;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Durchwahl und Nebenstelle (Anforderung D-5, AK-9, P-6, G-3), geprueft ueber {@code TextScanner.standard()}. Genau
 * ein Fund heisst: Typ TELEFON, Originalwert, Bereich, Konfidenz 0,85, Stufe wahrscheinlich, Quelle
 * {@code telefon-durchwahl}. Ein einzelner {@code -} vor der ersten Ziffer bleibt stehen und gehoert nicht zum Fund.
 * Alle Nummern sind erfunden; Meldungen nennen nur Fall-Indizes, nie eine Nummer.
 */
class TelefonDurchwahlTest {

    private static final String N2 = SynthetischeTelefon.N2;
    private static final String N3 = SynthetischeTelefon.N3;
    private static final TextScanner SCANNER = TextScanner.standard();

    private static List<Finding> telefonFunde(String text) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : SCANNER.scan(text)) {
            if (TelefonTypen.istTelefontyp(f.type())) {
                liste.add(f);
            }
        }
        return liste;
    }

    private static void genauEinFund(String fall, String text, String nummer) {
        List<Finding> funde = telefonFunde(text);
        assertEquals(1, funde.size(), fall + ": Zahl der Funde");
        Finding f = funde.get(0);
        int start = text.indexOf(nummer);
        assertTrue(start >= 0, fall + ": Testtext passt nicht zur Nummer");
        assertEquals(start, f.start(), fall + ": Start");
        assertEquals(start + nummer.length(), f.end(), fall + ": Ende");
        assertTrue(nummer.equals(f.originalValue()), fall + ": Originalwert");
        assertEquals(TelefonTypen.TELEFON, f.type(), fall + ": Typ");
        assertEquals(0.85, f.confidence(), fall + ": Konfidenz");
        assertEquals(ConfidenceLevel.WAHRSCHEINLICH, ConfidenceLevel.of(f.confidence()), fall + ": Stufe");
        assertEquals(TelefonRecognizer.QUELLE_DURCHWAHL, f.source(), fall + ": Quelle");
    }

    private static void keinFund(String fall, String text) {
        assertEquals(0, telefonFunde(text).size(), fall + ": Zahl der Funde des Features");
    }

    @Test
    void ak9_durchwahl_einFund_nurDieNummerWirdErsetzt() {
        genauEinFund("durchwahl", "Durchwahl 4567", "4567");
        genauEinFund("durchwahl-doppelpunkt", "Durchwahl: 4567", "4567");
        genauEinFund("nebenstelle", "Nebenstelle 123", "123");
        genauEinFund("durchwahl-nr", "Durchwahl-Nr.: 4567", "4567");
        genauEinFund("durchwahl-n2", "Durchwahl " + N2, N2);
        genauEinFund("gross", "DURCHWAHL 4567", "4567");
        genauEinFund("klein", "nebenstelle: 4567", "4567");
        genauEinFund("im-satz", "Bitte unter der Nebenstelle 4567 melden.", "4567");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize("Durchwahl: 4567", SCANNER.scan("Durchwahl: 4567"));
        assertTrue("Durchwahl: [[TELEFON_1]]".equals(p.text()), "Kontextwort und Doppelpunkt bleiben stehen");
        assertTrue("Durchwahl: 4567".equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
    }

    @Test
    void ak9_strichVorDerNummer_bleibtStehenUndGehoertNichtZumFund() {
        genauEinFund("strich", "Durchwahl: -4567", "4567");
        genauEinFund("strich-ohne-doppelpunkt", "Durchwahl -4567", "4567");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize("Durchwahl: -4567",
                SCANNER.scan("Durchwahl: -4567"));
        assertTrue("Durchwahl: -[[TELEFON_1]]".equals(p.text()), "der Strich bleibt stehen");
        keinFund("zwei-striche", "Durchwahl: --4567");
        keinFund("strich-ohne-ziffer", "Durchwahl: - 4567");
    }

    @Test
    void ak9_zuWenigeZiffern_keinFund() {
        for (String text : List.of("Durchwahl 12", "Durchwahl 1", "Durchwahl 12 3", "Nebenstelle 12")) {
            keinFund("zu-wenig-" + text.length(), text);
        }
        genauEinFund("drei", "Durchwahl 123", "123");
    }

    @Test
    void ak9_ohneNummerOderMitZeilenumbruch_keinFund() {
        for (String text : List.of("Durchwahl nicht bekannt", "Durchwahl\n4567", "Durchwahl:\n4567", "Durchwahl",
                "Nebenstelle\r\n123", "Durchwahl: ")) {
            keinFund("ohne-nummer-" + text.length(), text);
        }
    }

    @Test
    void ak9_ohneStichwort_keinFund_g3() {
        for (String text : List.of("intern 4567", "-4567", "App. 4567", "Nebenstellenanlage 4567", "Durchwahlen 4567",
                "Nebenstellen 4567", "xDurchwahl 4567", "Durchwahl_ 4567", "110", "Notruf 112", "Kurzwahl 4567")) {
            keinFund("ohne-stichwort-" + text.length(), text);
        }
    }

    @Test
    void p6_hinterDurchwahlGiltImmerDieQuelleDurchwahl_auchBeiPlus49() {
        genauEinFund("plus49", "Durchwahl " + N3, N3);
        genauEinFund("plus49-nebenstelle", "Nebenstelle: " + N3, N3);
        genauEinFund("null49", "Durchwahl " + SynthetischeTelefon.NULL49 + " 30 23125 123",
                SynthetischeTelefon.NULL49 + " 30 23125 123");
    }

    @Test
    void obergrenze_siebzehnZiffernEinFund_achtzehnKeinFund() {
        genauEinFund("siebzehn", "Durchwahl " + SynthetischeTelefon.ziffern(17), SynthetischeTelefon.ziffern(17));
        keinFund("achtzehn", "Durchwahl " + SynthetischeTelefon.ziffern(18));
        keinFund("achtzehn-gruppiert", "Nebenstelle " + SynthetischeTelefon.gruppiert(18, 3));
    }

    @Test
    void datumHinterDurchwahl_keinFund_unplausiblesDatumEinFund() {
        keinFund("datum", "Durchwahl 2026-02-12");
        // Die Datumsform (4-2-2, plausibler Monat und Tag) gilt unabhaengig vom Jahr; 1231 liegt im erlaubten
        // Nummernbereich des Waechters (Rest beginnt mit 123), die Uhrzeit dahinter gehoert zur Kette (P-4)
        keinFund("datum-uhrzeit", "Durchwahl 1231-01-01 10:30");
        genauEinFund("kein-datum", "Durchwahl 2026-13-45", "2026-13-45");
    }

    @Test
    void wortNachDerDurchwahlnummer_keinFund_endeEinesWortes() {
        keinFund("buchstabe", "Durchwahl 4567abc");
        keinFund("unterstrich", "Durchwahl 4567_x");
        genauEinFund("punkt", "Durchwahl 4567.", "4567");
        genauEinFund("komma", "Durchwahl 4567, danach", "4567");
        genauEinFund("klammer", "(Durchwahl 4567)", "4567");
    }

    @Test
    void durchwahlUndTelefonInEinemText_zweiQuellen() {
        String text = "Tel. " + N2 + ", Durchwahl 4567";
        List<Finding> funde = telefonFunde(text);
        assertEquals(2, funde.size());
        assertEquals(TelefonRecognizer.QUELLE_KONTEXT, funde.get(0).source());
        assertEquals(TelefonRecognizer.QUELLE_DURCHWAHL, funde.get(1).source());
        assertFalse(funde.get(0).end() > funde.get(1).start(), "ueberlappungsfrei");
    }
}
