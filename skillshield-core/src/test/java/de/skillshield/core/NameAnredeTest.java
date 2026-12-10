package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
import de.skillshield.core.recognizer.name.NameRecognizer;
import de.skillshield.core.recognizer.name.NameTypen;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Quelle {@code name-anrede} (Plan personennamen-erkennung, T-3; Anforderung AK-1 bis AK-3, AK-13, AK-17 (Anrede),
 * AK-18 (Anrede), AK-25, AK-26, AK-29): Anreden, Titel, {@code Kollege} und {@code Kollegin}, die Form der
 * Namensfolge, die Faelle ohne Fund, Fachbegriffe, Zusammenspiel mit Telefon, KV und Passwort, Platzhalter und
 * Randfaelle. Alle Namen stammen aus {@link SynthetischeNamen}; Meldungen nennen nur Indizes und Zahlen.
 */
class NameAnredeTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String M = SynthetischeNamen.MUSTERFRAU;
    private static final String T = SynthetischeNamen.TESTMANN;
    private static final String D = SynthetischeNamen.DEMOBERG;
    private static final String AT = SynthetischeServer.AT;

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

    private static void genauEinFund(String text, String wert, double konfidenz) {
        List<Finding> funde = namen(text);
        assertEquals(1, funde.size(), "Zahl der NAME-Funde, Textlaenge " + text.length());
        Finding f = funde.get(0);
        assertEquals(wert, f.originalValue(), "Fundwert, Textlaenge " + text.length());
        assertEquals(wert, text.substring(f.start(), f.end()), "Bereich passt zum Wert");
        assertEquals(konfidenz, f.confidence(), "Konfidenz, Textlaenge " + text.length());
        assertEquals("name-anrede", f.source());
        assertEquals(NameTypen.NAME, f.type());
    }

    private static void keinNamenFund(String text) {
        assertEquals(List.of(), namen(text), "NAME-Funde, Textlaenge " + text.length());
    }

    // ------------------------------------------------------------------ AK-1

    @Test
    void ak1_referenz_einFund_sicher_pseudonymisiertUndZurueck() {
        String text = "Sehr geehrter Herr " + B + ", vielen Dank.";
        genauEinFund(text, B, 0.90);
        Finding f = namen(text).get(0);
        assertEquals(ConfidenceLevel.SICHER, f.level());
        assertEquals(19, f.start());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Sehr geehrter Herr [[NAME_1]], vielen Dank.", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
    }

    @Test
    void ak1_alleAnredeformen_einFundSicher() {
        for (String anrede : new String[] {"Herr", "Herrn", "Hr.", "Frau", "Fr.", "Dr.", "Prof."}) {
            genauEinFund(anrede + " " + B, B, 0.90);
            genauEinFund("Hallo " + anrede + " " + F + ".", F, 0.90);
        }
        genauEinFund("Frau " + M, M, 0.90);
        genauEinFund("Dr. " + T, T, 0.90);
        genauEinFund("Prof. " + D, D, 0.90);
    }

    @Test
    void ak1_titelBleibenStehen_derFundIstNurDerName() {
        genauEinFund("Herr Dr. " + B, B, 0.90);
        genauEinFund("Frau Prof. Dr. med. " + F, F, 0.90);
        String text = "Frau Prof. Dr. med. " + F + " ruft an";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Frau Prof. Dr. med. [[NAME_1]] ruft an", p.text());
        genauEinFund("Herr Prof. Dr. " + B, B, 0.90);
        genauEinFund("Dr. Dr. " + B, B, 0.90);
    }

    @Test
    void ak1_kollegeUndKollegin_wahrscheinlich() {
        genauEinFund("Kollege " + T, T, 0.85);
        genauEinFund("Kollegin " + M, M, 0.85);
        assertEquals(ConfidenceLevel.WAHRSCHEINLICH, namen("Kollege " + T).get(0).level());
        genauEinFund("KOLLEGE " + T, T, 0.85);
    }

    @Test
    void ak1_grossUndKleinschreibungDerAusloeser_gleichgueltig() {
        genauEinFund("HERR " + B, B, 0.90);
        genauEinFund("herr " + B, B, 0.90);
        genauEinFund("fRaU " + F, F, 0.90);
        genauEinFund("PROF. " + D, D, 0.90);
    }

    // ------------------------------------------------------------------ AK-2

    @Test
    void ak2_formDerNamensfolge_dieGanzeFolgeIstEinFund() {
        genauEinFund("Herr " + SynthetischeNamen.CARL_TESTMANN, SynthetischeNamen.CARL_TESTMANN, 0.90);
        genauEinFund("Frau " + SynthetischeNamen.ANNA + " " + SynthetischeNamen.BEISPIEL_MUSTERFRAU,
                SynthetischeNamen.ANNA + " " + SynthetischeNamen.BEISPIEL_MUSTERFRAU, 0.90);
        genauEinFund("Herr " + SynthetischeNamen.CARL + " von " + B, SynthetischeNamen.CARL + " von " + B, 0.90);
        genauEinFund("Herr T. " + B, "T. " + B, 0.90);
        genauEinFund("Frau Dora " + SynthetischeNamen.O_BEISPIEL, "Dora " + SynthetischeNamen.O_BEISPIEL, 0.90);
        genauEinFund("Herr " + SynthetischeNamen.JUERGEN + " " + SynthetischeNamen.PROBESTEIN,
                SynthetischeNamen.JUERGEN + " " + SynthetischeNamen.PROBESTEIN, 0.90);
        genauEinFund("Herr " + SynthetischeNamen.genitiv(B), SynthetischeNamen.genitiv(B), 0.90);
    }

    @Test
    void ak2_derFundEndetVorDemFolgendenZeichen() {
        for (String text : new String[] {"Herr " + B + ".", "Herr " + B + ",", "(Herr " + B + ")",
                "\"Herr " + B + "\"", "Herr " + B + " hat", "Herr " + B, "Herr " + B + "\nzweite Zeile",
                "Herr " + B + "; Frau", "Herr " + B + ":"}) {
            genauEinFund(text, B, 0.90);
        }
    }

    @Test
    void ak2_dreiNamenswoerter_nurDieErstenZwei_G10() {
        genauEinFund("Herr " + SynthetischeNamen.CARL + " " + SynthetischeNamen.ANNA + " " + B,
                SynthetischeNamen.CARL + " " + SynthetischeNamen.ANNA, 0.90);
    }

    @Test
    void ak2_partikelDirektHinterDerAnrede_gehoertZumNamen_nachtragT3Nr5b() {
        genauEinFund("Herr von " + B, "von " + B, 0.90);
        genauEinFund("Frau van " + M, "van " + M, 0.90);
        genauEinFund("Dr. de " + T, "de " + T, 0.90);
        genauEinFund("Hr. ten " + D, "ten " + D, 0.90);
        genauEinFund("Fr. ter " + F, "ter " + F, 0.90);
        genauEinFund("Herr Prof. Dr. von " + B, "von " + B, 0.90);
        genauEinFund("Sehr geehrter Herr von " + B + ", vielen Dank.", "von " + B, 0.90);
        genauEinFund("Herr von " + SynthetischeNamen.CARL + " " + B, "von " + SynthetischeNamen.CARL + " " + B, 0.90);
        genauEinFund("Herr von " + SynthetischeNamen.genitiv(B), "von " + SynthetischeNamen.genitiv(B), 0.90);
        String text = "Herr von " + B + " hat angerufen";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Herr [[NAME_1]] hat angerufen", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
    }

    @Test
    void ak3_partikelHinterDerAnrede_ohneNamenswortDahinter_keinFund_keinFehlalarm() {
        for (String text : new String[] {"Herr von der IT", "Herr von", "Frau von ", "Herr von Support",
            "Herr von IT-Betrieb", "Herr von 4711", "Herr von Montag", "Herr von hier", "Herr von\n" + B,
            "Herr von Hand", "Herr von Version 4.2", "Kollege von Support", "Kollege von " + B, "Herr der Ringe",
            "Am Fr. den 12.02. wird es eingespielt", "Frau van\t" + F, "Herr von  " + B, "Herr von" + B,
            "Herr von " + B.toUpperCase(Locale.ROOT), "Herr von " + B + "_2", "Herr von " + B + AT + "x.example"}) {
            keinNamenFund(text);
        }
    }

    @Test
    void ak2_partikelGrossGeschriebenIstSelbstEinNamenswort() {
        // "Von" gross ist kein Partikel (Partikel sind kleingeschrieben), sondern ein Namenswort wie jedes andere
        String grossVon = Character.toUpperCase('v') + "on";
        genauEinFund("Herr " + grossVon + " " + B, grossVon + " " + B, 0.90);
    }

    @Test
    void ak2_genitivUndKonto_derPlatzhalterErsetztDasWortMitS() {
        String text = "Herr " + SynthetischeNamen.genitiv(B) + " Konto";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Herr [[NAME_1]] Konto", p.text());
    }

    // ------------------------------------------------------------------ AK-3

    @Test
    void ak3_keinFundBeiAnredeOhneName() {
        for (String text : new String[] {"Herr der Ringe", "Frau und Herr", "Herr", "Herr Administrator",
                "Frau Doktor", "Herr Kollege", "Herr 4711", "Herr tkrueger", "Herr ArvisPro", "Herr " + B + "_2",
                "Herr " + B + ".pdf", "Dr. Web meldet einen Fund", "Fr. 12.02.2026", "Fr. 10:30", "Prof. Dr.",
                "Herr\n" + B, "Herr\r\n" + B, "Herr\r" + B, "Herr " + B.toUpperCase(Locale.ROOT), "Herr ",
                "Frau Dr.", "Hr.", "Fr. ", "Kollege", "Kollegin 4711", "Frau MfG", "Herr Team"}) {
            keinNamenFund(text);
        }
    }

    @Test
    void ak3_ausloeserAlsWortteil_keinFund() {
        for (String text : new String[] {"Herrmann " + B, "Herrschaft Zugriff", "Frauenhofer", "xHerr " + B,
                "Kollegen Zugriff gewaehren", "Kollegen " + B, "Haus-Dr. " + B, "\\Herr " + B,
                "Herr_" + B, "Ihr-Herr " + B, "Herr." + B, "a.Herr " + B, "x@Herr " + B, "/Frau " + F,
                "Herr" + (char) 0x308 + " " + B, "Herr2 " + B}) {
            keinNamenFund(text);
        }
    }

    @Test
    void ak3_emailNurDerBestand() {
        String text = "Herr " + B + AT + "kv-beispiel.example";
        keinNamenFund(text);
        List<Finding> funde = SCANNER.scan(text);
        assertEquals(1, funde.size());
        assertEquals(FindingType.EMAIL, funde.get(0).type());
        assertEquals(List.of(), SCANNER.scan(text).stream().filter(NameStand::istNameFund).toList());
    }

    @Test
    void ak16_pfadUndUrl_nurDerBestand_keinNameFund() {
        keinNamenFund("https://wiki.kv-beispiel.example/Frau-" + M);
        keinNamenFund("D:\\Daten\\Herr " + B + "\\Export.log");
        List<Finding> funde = SCANNER.scan("https://wiki.kv-beispiel.example/Frau-" + M);
        assertEquals(1, funde.size());
        assertEquals(FindingType.URL, funde.get(0).type());
    }

    // ------------------------------------------------------------------ AK-13

    @Test
    void ak13_fachbegriffeUndKennungen_keinNameFund() {
        char strich = (char) 0x2013;
        String oe = String.valueOf((char) 0xF6);
        String ae = String.valueOf((char) 0xE4);
        for (String text : new String[] {"Ticket #48213 " + strich + " Berechtigungsfehler Abrechnungsexport",
                "Seit dem Update auf Version 4.2 von ArvisPro kann der Export nicht mehr geschrieben werden",
                "Siehe auch Change CHG0012345", "Windows Server 2022", "Microsoft Teams", "Exchange Online",
                "Dienst neu gestartet", "L" + oe + "sung: Gruppe GG-ABR-Export-Schreiben erg" + ae + "nzt",
                "Doku: https://wiki.kvbsp.local/display/IT/Abrechnungsexport"}) {
            keinNamenFund(text);
        }
    }

    // ------------------------------------------------------------------ AK-17 (Anrede-Faelle)

    @Test
    void ak17_telefonNebenDemNamen_beideFunde_dasTelefonUnveraendert() {
        String text = "Frau " + F + ", Tel. " + SynthetischeTelefon.N2;
        genauEinFund(text, F, 0.90);
        List<Finding> telefon = SCANNER.scan(text).stream().filter(f -> f.type().name().equals("TELEFON")).toList();
        assertEquals(1, telefon.size());
        assertEquals(SynthetischeTelefon.N2, telefon.get(0).originalValue());
        assertEquals(TextScannerStandName.ALT.scan(text), NameStand.ohneNamenFunde(SCANNER.scan(text)));
    }

    @Test
    void ak17_bsnrPasswortServerUndEmail_bestandsfundeUnveraendert() {
        for (String text : new String[] {"Herr " + B + ", BSNR " + SynthetischeKvNummern.BSNR_BEKANNT,
                "Herr " + B + ", Passwort: " + SynthetischeGeheimnisse.P1,
                "Frau " + F + " Server=db01;Database=Demo;", "Herr " + B + " <" + "anna" + AT
                        + "kv-beispiel.example>"}) {
            genauEinFund(text, text.contains("Frau") ? F : B, 0.90);
            assertEquals(TextScannerStandName.ALT.scan(text), NameStand.ohneNamenFunde(SCANNER.scan(text)),
                    "Bestandsfunde unveraendert, Textlaenge " + text.length());
        }
        List<Finding> funde = SCANNER.scan("Herr " + B + ", Passwort: " + SynthetischeGeheimnisse.P1);
        assertTrue(funde.stream().anyMatch(f -> f.type().name().equals("PASSWORT")), "Passwort-Fund bleibt");
    }

    // ------------------------------------------------------------------ AK-18 (Anrede), AK-25

    @Test
    void ak18_gleicherWertGleicherPlatzhalter_genitivUndAndereSchreibweise_andererPlatzhalter() {
        String text = "Herr " + B + " hat angerufen. Frau " + F + ". Herr " + B + ".";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Herr [[NAME_1]] hat angerufen. Frau [[NAME_2]]. Herr [[NAME_1]].", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
        String genitiv = "Herr " + SynthetischeNamen.genitiv(B) + " Konto und Herr " + B;
        assertEquals("Herr [[NAME_1]] Konto und Herr [[NAME_2]]",
                new Pseudonymizer().pseudonymize(genitiv, SCANNER.scan(genitiv)).text());
        String frei = "Herr " + B + " und " + B + " ohne Anrede";
        assertEquals("Herr [[NAME_1]] und " + B + " ohne Anrede",
                new Pseudonymizer().pseudonymize(frei, SCANNER.scan(frei)).text(),
                "ein freistehendes Vorkommen bleibt stehen (G-1)");
    }

    @Test
    void ak18_ausloeserTitelUndSatzzeichen_bleibenByteGleichStehen() {
        String text = "(Frau Prof. Dr. med. " + F + "), Hr. " + B + "; Kollege " + T + ".\n";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("(Frau Prof. Dr. med. [[NAME_1]]), Hr. [[NAME_2]]; Kollege [[NAME_3]].\n", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
    }

    @Test
    void ak25_wirdEinNameFundNichtUebergeben_bleibtDerTextUnveraendert() {
        String text = "Herr " + B + " und Frau " + F;
        List<Finding> alle = SCANNER.scan(text);
        assertEquals(2, alle.size());
        assertEquals("Herr " + B + " und Frau [[NAME_1]]",
                new Pseudonymizer().pseudonymize(text, List.of(alle.get(1))).text());
        assertEquals(text, new Pseudonymizer().pseudonymize(text, List.of()).text());
    }

    // ------------------------------------------------------------------ AK-29 und weitere Randfaelle

    @Test
    void ak29_leerNullDeterminismus() {
        assertEquals(List.of(), new NameRecognizer().detect(""));
        assertEquals(List.of(), new NameRecognizer().detect(" \t \n  "));
        assertEquals(List.of(), SCANNER.scan(""));
        NullPointerException e = assertThrows(NullPointerException.class, () -> new NameRecognizer().detect(null));
        assertEquals("text", e.getMessage());
        String text = "Herr " + B + " ruft Frau " + F + " an";
        assertEquals(SCANNER.scan(text), TextScanner.standard().scan(text));
        assertEquals(new NameRecognizer().detect(text), new NameRecognizer().detect(text));
    }

    @Test
    void ak29_zeilenumbruchBeendetDieLuecke_lfCrCrLfNelUndDieUnicodeUmbrueche() {
        for (String umbruch : new String[] {"\n", "\r", "\r\n", String.valueOf((char) 0x85),
                String.valueOf((char) 0x2028), String.valueOf((char) 0x2029)}) {
            keinNamenFund("Herr" + umbruch + B);
            keinNamenFund("Frau " + umbruch + F);
        }
    }

    @Test
    void ak29_leerraumZwischenAusloeserUndName_geschuetztesUndSchmalesGelten_tabNicht() {
        genauEinFund("Herr" + (char) 0xA0 + B, B, 0.90);
        genauEinFund("Herr" + (char) 0x202F + B, B, 0.90);
        genauEinFund("Herr   " + B, B, 0.90);
        keinNamenFund("Herr\t" + B);
        keinNamenFund("Frau\t" + F);
    }

    @Test
    void ak29_surrogateUndIMitPunkt() {
        String emoji = new String(Character.toChars(0x1F600));
        keinNamenFund("Herr " + emoji + " " + B);
        keinNamenFund("H" + (char) 0x130 + "err " + B);
        keinNamenFund("HERR".replace('E', (char) 0x118) + " " + B);
        genauEinFund(emoji + " Herr " + B + " " + emoji, B, 0.90);
        for (Finding f : namen("Herr " + B + emoji)) {
            assertFalse(Character.isLowSurrogate(f.originalValue().charAt(0)), "Fund beginnt in einem Surrogatpaar");
        }
    }

    @Test
    void nachGescheitertemAusloeser_liestDieSchleifeAmWortHinterDerLueckeWeiter_P8() {
        genauEinFund("Hallo Herr " + B + ",", B, 0.90);
        genauEinFund("Frau und Herr " + B, B, 0.90);
        genauEinFund("Herr Herr " + B, B, 0.90);
        genauEinFund("Herr Frau " + F, F, 0.90);
        genauEinFund("Herr Dr. Administrator Dr. " + B, B, 0.90);
        assertEquals(2, namen("Herr " + B + " und Frau " + F).size());
        assertEquals(3, namen("Herr " + B + ", Frau " + F + ", Kollege " + T).size());
    }

    @Test
    void mehrzeiligerText_mitCrlf_einFundJeZeile() {
        String text = "Betreff: Anfrage\r\nSehr geehrter Herr " + B + ",\r\nbitte an Frau " + F + " weiterleiten.\r\n";
        List<Finding> funde = namen(text);
        assertEquals(2, funde.size());
        assertEquals(B, funde.get(0).originalValue());
        assertEquals(F, funde.get(1).originalValue());
    }

    @Test
    void ergebnis_istSortiertUeberlappungsfreiUndTeilstringInvariant() {
        String text = "Herr " + B + ", Frau " + F + " und Dr. " + T + " (Kollege " + SynthetischeNamen.CARL + ") "
                + "http://kv-beispiel.example/Herr-" + M + " " + SynthetischeTelefon.N2;
        List<Finding> funde = SCANNER.scan(text);
        for (int i = 0; i < funde.size(); i++) {
            Finding f = funde.get(i);
            assertEquals(f.originalValue(), text.substring(f.start(), f.end()));
            if (i > 0) {
                assertTrue(funde.get(i - 1).end() <= f.start(), "Ueberlappung bei " + i);
            }
        }
    }

    @Test
    void fundeEnthaltenKeinenKlartextInToString() {
        for (Finding f : namen("Herr " + B)) {
            assertFalse(f.toString().contains(B));
        }
        assertFalse(new NameRecognizer().toString().contains(B));
    }

    @Test
    void alleErkenner_ohneNameFunde_gleichDemStandVorDemFeature_aufEinemGemischtenText() {
        String text = "Herr " + B + " (Tel. " + SynthetischeTelefon.N2 + ") schrieb an Frau " + F + ": siehe "
                + "https://wiki.kv-beispiel.example/Seite und D:\\Daten\\Export.log, Server srv01.kv-beispiel.example";
        assertEquals(TextScannerStandName.ALT.scan(text), NameStand.ohneNamenFunde(SCANNER.scan(text)));
        assertEquals(2, namen(text).size());
    }
}
