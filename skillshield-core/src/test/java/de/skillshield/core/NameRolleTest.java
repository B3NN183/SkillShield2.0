package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
import de.skillshield.core.recognizer.name.NameTypen;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Quelle {@code name-rolle} (Plan personennamen-erkennung, T-4; Anforderung AK-4 bis AK-7, AK-12 (Komma-Form),
 * AK-16 (Rollen-Faelle), AK-17 (Passwort, Telefon), AK-18 (Platzhalter), AK-21 bis AK-24 (Rollen-Teil)): alle zwanzig
 * Rollenwoerter, die Schreibweisen des Doppelpunkts, die Komma-Form {@code Nachname, Vorname} (D-10), die Faelle ohne
 * Fund, das Zusammenspiel mit Telefon, Passwort, E-Mail und Pfad und Randfaelle. Alle Namen stammen aus
 * {@link SynthetischeNamen}; Meldungen nennen nur Zahlen und Indizes.
 */
class NameRolleTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String M = SynthetischeNamen.MUSTERFRAU;
    private static final String ANNA = SynthetischeNamen.ANNA;
    private static final String CARL = SynthetischeNamen.CARL;
    private static final String CARL_T = SynthetischeNamen.CARL_TESTMANN;
    private static final String ANNA_F = SynthetischeNamen.ANNA_BEISPIELFRAU;
    private static final String AT = SynthetischeServer.AT;
    private static final String N2 = SynthetischeTelefon.N2;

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
        assertEquals(0.85, f.confidence(), "Konfidenz, Textlaenge " + text.length());
        assertEquals("name-rolle", f.source(), "Quelle, Textlaenge " + text.length());
        assertEquals(NameTypen.NAME, f.type());
    }

    private static void keinNamenFund(String text) {
        assertEquals(List.of(), namen(text), "NAME-Funde, Textlaenge " + text.length());
    }

    /** Die zwanzig Rollenwoerter in der Schreibweise mit grossem Anfangsbuchstaben ({@code Assigned to}). */
    private static List<String> rollenwoerter() {
        return NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.ROLLE).stream()
                .map(s -> Character.toUpperCase(s.charAt(0)) + s.substring(1)).toList();
    }

    // ------------------------------------------------------------------ AK-4

    @Test
    void ak4_referenz_einNameFundUndEinTelefonFund() {
        String text = "Melder: " + ANNA_F + ", Tel. " + N2;
        genauEinFund(text, ANNA_F);
        Finding f = namen(text).get(0);
        assertEquals(ConfidenceLevel.WAHRSCHEINLICH, f.level());
        assertEquals(8, f.start());
        List<Finding> telefon = SCANNER.scan(text).stream().filter(x -> x.type().name().equals("TELEFON")).toList();
        assertEquals(1, telefon.size());
        assertEquals(N2, telefon.get(0).originalValue());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Melder: [[NAME_1]], Tel. [[TELEFON_2]]", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
    }

    // ------------------------------------------------------------------ AK-5

    @Test
    void ak5_alleZwanzigRollenwoerter_einFundUeberCarlTestmann() {
        List<String> woerter = rollenwoerter();
        assertEquals(20, woerter.size());
        for (String wort : woerter) {
            genauEinFund(wort + ": " + CARL_T, CARL_T);
            genauEinFund(wort + ": " + CARL_T + " hat angerufen.", CARL_T);
        }
    }

    @Test
    void ak5_schreibweisen_kleinGrossGleichheitszeichenLeerzeichenTabOhneLeerzeichen() {
        for (String text : new String[] {"melder: " + CARL_T, "MELDER: " + CARL_T, "mElDeR: " + CARL_T,
            "Melder = " + CARL_T, "Melder= " + CARL_T, "Melder :" + CARL_T, "Melder : " + CARL_T,
            "Melder:\t" + CARL_T, "Melder:" + CARL_T, "Melder:  \t " + CARL_T, "Melder =\t" + CARL_T,
            "Melder:" + (char) 0xA0 + CARL_T, "Melder:" + (char) 0x202F + CARL_T,
            "ASSIGNED TO: " + CARL_T, "assigned to = " + CARL_T, "Assigned   to: " + CARL_T,
            "Assigned to:" + CARL_T}) {
            genauEinFund(text, CARL_T);
        }
    }

    @Test
    void ak5_zweiLeerzeichenVorDemDoppelpunkt_keinFund_hoechstensEines() {
        keinNamenFund("Melder  : " + CARL_T);
        keinNamenFund("Melder\t: " + CARL_T);
        keinNamenFund("Melder :: " + CARL_T);
        genauEinFund("Melder : " + CARL_T, CARL_T);
    }

    @Test
    void ak5_rollenwortAmZeilenanfangUndInDerZeile_einFundJeRolle() {
        String text = "Betreff: Anfrage\nMelder: " + CARL_T + "\nBearbeiter: " + ANNA_F + "\nStatus: offen";
        assertEquals(List.of(CARL_T, ANNA_F), werte(text));
        assertEquals(List.of(ANNA, CARL), werte("Melder: " + ANNA + ", Bearbeiter: " + CARL),
                "hinter dem Komma steht ein Rollenwort der Ausnahmeliste, keine Komma-Form");
    }

    @Test
    void ak5_zweiFundeInEinerZeile_beideMitQuelleRolle() {
        List<Finding> funde = namen("Melder: " + ANNA_F + " (Vertretung) Bearbeiter: " + CARL_T);
        assertEquals(2, funde.size());
        assertEquals("name-rolle", funde.get(0).source());
        assertEquals("name-rolle", funde.get(1).source());
        assertEquals(ANNA_F, funde.get(0).originalValue());
        assertEquals(CARL_T, funde.get(1).originalValue());
    }

    // ------------------------------------------------------------------ AK-6 (Komma-Form, D-10)

    @Test
    void ak6_kommaForm_einFundUeberBeideWoerterEinschliesslichKomma() {
        genauEinFund("Ansprechpartner: " + F + ", " + ANNA, F + ", " + ANNA);
        genauEinFund("Melder: " + B + ", " + CARL, B + ", " + CARL);
        genauEinFund("Melder = " + B + ", " + CARL + " (Vertretung)", B + ", " + CARL);
        genauEinFund("Melder: " + SynthetischeNamen.BEISPIEL_MUSTERFRAU + ", " + ANNA,
                SynthetischeNamen.BEISPIEL_MUSTERFRAU + ", " + ANNA);
        genauEinFund("Melder: " + B + ", " + SynthetischeNamen.JUERGEN + ".", B + ", " + SynthetischeNamen.JUERGEN);
    }

    @Test
    void ak6_kommaFormMitFachwortDahinter_nurDasErsteWort() {
        genauEinFund("Melder: " + B + ", Tel. " + N2, B);
        for (String stichwort : new String[] {"Telefon", "Server", "Support", "Update", "Ticket", "Mobil"}) {
            genauEinFund("Melder: " + B + ", " + stichwort + " 4711", B);
        }
        assertEquals(List.of(B), werte("Melder: " + B + ", Tel. " + N2));
        List<Finding> telefon = SCANNER.scan("Melder: " + B + ", Tel. " + N2).stream()
                .filter(x -> x.type().name().equals("TELEFON")).toList();
        assertEquals(1, telefon.size(), "der Telefon-Fund bleibt");
    }

    @Test
    void ak6_ohneRollenwort_keineKommaForm_G03() {
        keinNamenFund(F + ", " + ANNA);
        keinNamenFund("Export, Import");
        keinNamenFund("Windows, Linux");
        keinNamenFund("Server, Dienst");
        // hinter einer Anrede gilt die Komma-Form nicht: nur der Nachname ist der Fund
        assertEquals(List.of(F), werte("Frau " + F + ", " + ANNA));
    }

    @Test
    void ak6_kommaFormGrenzen_zweiLeerzeichenKleinesWortInitialeUndZweiWoerter() {
        assertEquals(List.of(B), werte("Melder: " + B + ",  " + ANNA), "zwei Leerzeichen hinter dem Komma");
        // Umgestellt durch personennamen-erkennung T-5 (Nachtrag T-4 Nr. 6 b): vorher "kein Leerzeichen hinter dem
        // Komma" -> nur der Nachname; jetzt gilt die Komma-Form auch ohne Leerzeichen.
        assertEquals(List.of(B + "," + ANNA), werte("Melder: " + B + "," + ANNA), "kein Leerzeichen hinter dem Komma");
        assertEquals(List.of(B), werte("Melder: " + B + ", " + ANNA.toLowerCase(Locale.ROOT)));
        assertEquals(List.of(B), werte("Melder: " + B + " , " + ANNA), "Leerzeichen vor dem Komma");
        assertEquals(List.of(B), werte("Melder: " + B + ",\n" + ANNA), "Zeilenumbruch hinter dem Komma");
        assertEquals(List.of(B), werte("Melder: " + B + ", 4711"));
        assertEquals(List.of(B), werte("Melder: " + B + ", " + ANNA.toUpperCase(Locale.ROOT)));
        // zwei Namenswoerter ohne Komma sind schon die Folge: kein drittes Wort hinter einem Komma
        assertEquals(List.of(ANNA_F), werte("Melder: " + ANNA_F + ", " + CARL));
        // eine Initiale vorn: keine Komma-Form
        assertEquals(List.of("T. " + B), werte("Melder: T. " + B + ", " + ANNA));
    }

    @Test
    void ak6_kommaFormMitRechtsformDahinter_keinFund() {
        keinNamenFund("Melder: " + B + ", " + M + " GmbH");
        keinNamenFund("Melder: " + B + ", " + M + " AG");
        keinNamenFund("Ansprechpartner: " + B + ", " + M + " e.V.");
        assertEquals(List.of(B + ", " + M), werte("Melder: " + B + ", " + M + " hat angerufen"));
    }

    @Test
    void ak6_kommaFormEndetVorSatzzeichenUndZeilenende() {
        for (String ende : new String[] {".", ",", ";", ")", "\"", "\n", " ist neu", ""}) {
            genauEinFund("Ansprechpartner: " + F + ", " + ANNA + ende, F + ", " + ANNA);
        }
    }

    // ------------------------------------------------------------------ AK-7

    @Test
    void ak7_keinFundBeiRollenwortOhneName() {
        for (String text : new String[] {"Melder: unbekannt", "Melder: 4711", "Melder: INC0004711",
            "Melder: tkrueger", "Melder: System", "Melder: Monitoring", "Melder: Nagios", "Bearbeiter: Helpdesk",
            "Ersteller: Support-Team", "Ansprechpartner: Firma " + B + " GmbH", "Melder: " + B + " GmbH",
            "Melder: Version 4.2", "Melder: Ticket #48213", "Bearbeiter: CHG0012345", "Melder: ", "Melder:",
            "Melder:\n", "Melder: \r\n", "Melder: Hand", "Ersteller: Skript", "Melder: Hersteller-Hotline",
            "Melder: IT-Betrieb", "Melder: " + B.toUpperCase(Locale.ROOT), "Melder: ArvisPro",
            "Melder: " + B + "_2", "Melder: " + B + ".pdf", "Melder: Melder", "Melder: " + CARL + "2"}) {
            keinNamenFund(text);
        }
    }

    @Test
    void ak7_zeilenumbruchZwischenRollenwortUndName_keinFund() {
        for (String umbruch : new String[] {"\n", "\r", "\r\n", String.valueOf((char) 0x85),
            String.valueOf((char) 0x2028), String.valueOf((char) 0x2029)}) {
            keinNamenFund("Melder" + umbruch + ANNA_F);
            keinNamenFund("Melder:" + umbruch + ANNA_F);
            keinNamenFund("Melder: " + umbruch + ANNA_F);
        }
    }

    @Test
    void ak7_ohneDoppelpunktUndInAndererForm_keinFund() {
        for (String text : new String[] {"Melder war " + ANNA_F, "Melder " + ANNA_F, "Melderliste: " + ANNA_F,
            "Melder-Konto: " + ANNA_F, "Betroffen: " + ANNA_F, "Kontakt: " + ANNA_F, "**Melder:** " + ANNA_F,
            "| Melder | " + ANNA_F + " |", "Melders: " + ANNA_F, "Melderin2: " + ANNA_F, "xMelder: " + ANNA_F,
            "Support-Melder: " + ANNA_F, "Zustaendig: " + ANNA_F, "Verantwortlich: " + ANNA_F,
            "Benutzer: " + ANNA_F, "Assigned: " + ANNA_F, "Assigned\tto: " + ANNA_F, "Assigned to " + ANNA_F,
            "Melder_x: " + ANNA_F, "Melder.x: " + ANNA_F, "Reporters: " + ANNA_F, "Callers = " + ANNA_F}) {
            keinNamenFund(text);
        }
    }

    @Test
    void ak7_kontoMitDomaene_nurDerBestand() {
        keinNamenFund("Melder: KVBSP\\tkrueger");
        keinNamenFund("Melder: KVBSP\\abeispiel");
        keinNamenFund("Bearbeiter: kvbsp\\" + B);
    }

    // ------------------------------------------------------------------ Weiterlesen, Wechselwirkung mit der Anrede

    @Test
    void weiterlesen_nachGescheitertemRollenwort_amWortHinterDerLuecke() {
        genauEinFund("Melder: Melder: " + ANNA_F, ANNA_F);
        genauEinFund("Melder: Bearbeiter: " + ANNA_F, ANNA_F);
        genauEinFund("Melder: Tel. " + N2 + " Bearbeiter: " + ANNA_F, ANNA_F);
        // Anrede hinter dem Rollenwort: der Fund gehoert der Anrede (Quelle name-anrede, 0,90)
        List<Finding> funde = namen("Melder: Herr " + B);
        assertEquals(1, funde.size());
        assertEquals("name-anrede", funde.get(0).source());
        assertEquals(0.90, funde.get(0).confidence());
        assertEquals(B, funde.get(0).originalValue());
        assertEquals(List.of(B), werte("Melder: Dr. " + B));
        assertEquals(List.of("name-anrede"), namen("Melder: Frau Dr. " + F).stream().map(Finding::source).toList());
    }

    @Test
    void rollenwortHintereinander_unddasWortDanachIstEinAusloeser() {
        assertEquals(List.of(ANNA_F), werte("Melder: " + ANNA_F + " Bearbeiter: unbekannt"));
        assertEquals(List.of(), werte("Melder: Bearbeiter: Ersteller:"));
    }

    // ------------------------------------------------------------------ AK-16 (E-Mail, Pfad, URL, Konto)

    @Test
    void ak16_emailAdresseHinterRollenwort_nurDerEmailFund() {
        String email = "anna." + F.toLowerCase(Locale.ROOT) + AT + "kv-beispiel.example";
        String text = "Melder: " + email;
        keinNamenFund(text);
        List<Finding> funde = SCANNER.scan(text);
        assertEquals(1, funde.size());
        assertEquals(FindingType.EMAIL, funde.get(0).type());
        assertEquals(TextScannerStandName.ALT.scan(text), funde);
    }

    @Test
    void ak16_nameMitEmailInSpitzenklammern_zweiFunde_dasEmailUnveraendert() {
        String email = "anna." + F.toLowerCase(Locale.ROOT) + AT + "kv-beispiel.example";
        String text = "Melder: " + ANNA_F + " <" + email + ">";
        List<Finding> funde = SCANNER.scan(text);
        assertEquals(2, funde.size());
        assertEquals("name-rolle", funde.get(0).source());
        assertEquals(ANNA_F, funde.get(0).originalValue());
        assertEquals(FindingType.EMAIL, funde.get(1).type());
        assertEquals(TextScannerStandName.ALT.scan(text), NameStand.ohneNamenFunde(funde));
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertEquals("Melder: [[NAME_1]] <[[EMAIL_2]]>", p.text());
    }

    @Test
    void ak16_pfadUndUrlHinterRollenwort_nurDerBestand() {
        for (String text : new String[] {"Melder: D:\\Daten\\" + B + "\\Export.log",
            "Bearbeiter: https://wiki.kv-beispiel.example/" + B, "Ersteller: /var/log/" + B + "/x.log"}) {
            keinNamenFund(text);
            assertEquals(TextScannerStandName.ALT.scan(text), SCANNER.scan(text),
                    "nur der Bestand, Textlaenge " + text.length());
        }
    }

    // ------------------------------------------------------------------ AK-17 (Passwort, Telefon, KV)

    @Test
    void ak17_passwortUndTelefonNebenDemNamen_beideFundeUnveraendert() {
        String text = "Melder: " + ANNA_F + ", Passwort: " + SynthetischeGeheimnisse.P1;
        genauEinFund(text, ANNA_F);
        assertTrue(SCANNER.scan(text).stream().anyMatch(f -> f.type().name().equals("PASSWORT")), "Passwort-Fund");
        assertEquals(TextScannerStandName.ALT.scan(text), NameStand.ohneNamenFunde(SCANNER.scan(text)));
        String mitTelefon = "Bearbeiter: " + F + ", Tel. " + N2 + ", BSNR " + SynthetischeKvNummern.BSNR_BEKANNT;
        genauEinFund(mitTelefon, F);
        assertEquals(TextScannerStandName.ALT.scan(mitTelefon), NameStand.ohneNamenFunde(SCANNER.scan(mitTelefon)));
    }

    @Test
    void ak17_serverUndKonnektionszeilenBleibenUnveraendert() {
        String text = "Ersteller: " + CARL_T + " Server=db01;Database=Demo;";
        genauEinFund(text, CARL_T);
        assertEquals(TextScannerStandName.ALT.scan(text), NameStand.ohneNamenFunde(SCANNER.scan(text)));
    }

    // ------------------------------------------------------------------ AK-18 (Platzhalter), AK-25

    @Test
    void ak18_gleicherWertGleicherPlatzhalter_rolleUndAnrede() {
        String text = "Herr " + B + " hat angerufen. Melder: " + B;
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("Herr [[NAME_1]] hat angerufen. Melder: [[NAME_1]]", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
        String anders = "Melder: " + SynthetischeNamen.ANNA + " " + B + " und Herr " + B;
        assertEquals("Melder: [[NAME_1]] und Herr [[NAME_2]]",
                new Pseudonymizer().pseudonymize(anders, SCANNER.scan(anders)).text());
    }

    @Test
    void ak18_ausloeserDoppelpunktLeerraumUndSatzzeichen_bleibenByteGleichStehen() {
        String text = "(Melder =\t" + ANNA_F + "), Ansprechpartner: " + F + ", " + ANNA + "; Caller:" + CARL_T + ".\n";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertEquals("(Melder =\t[[NAME_1]]), Ansprechpartner: [[NAME_2]]; Caller:[[NAME_3]].\n", p.text());
        assertEquals(text, new Reidentifier().restore(p.text(), p.mapping()).text());
    }

    @Test
    void ak25_wirdEinRollenFundNichtUebergeben_bleibtDerTextUnveraendert() {
        String text = "Melder: " + ANNA_F + ", Bearbeiter: " + CARL_T;
        List<Finding> alle = SCANNER.scan(text);
        assertEquals(2, alle.size());
        assertEquals("Melder: " + ANNA_F + ", Bearbeiter: [[NAME_1]]",
                new Pseudonymizer().pseudonymize(text, List.of(alle.get(1))).text());
    }

    // ------------------------------------------------------------------ Randfaelle

    @Test
    void randfaelle_rollenwortAmTextende_unddasErsteWortAmTextende() {
        keinNamenFund("Melder");
        keinNamenFund("Melder :");
        keinNamenFund("Assigned to");
        keinNamenFund("Assigned to:");
        genauEinFund("Melder: " + B, B);
        genauEinFund("Melder: " + B + ",", B);
    }

    @Test
    void randfaelle_langeWoerter_dreissigErlaubtEinunddreissigNicht() {
        String dreissig = "B" + "e".repeat(29);
        String einunddreissig = "B" + "e".repeat(30);
        genauEinFund("Melder: " + dreissig, dreissig);
        keinNamenFund("Melder: " + einunddreissig);
        assertEquals(List.of(B), werte("Melder: " + B + ", " + einunddreissig));
    }

    @Test
    void randfaelle_zerlegterUmlautUndGrossbuchstabenInnen_keinNamenswort() {
        String zerlegt = java.text.Normalizer.normalize(SynthetischeNamen.PRUEFSTEIN, java.text.Normalizer.Form.NFD);
        keinNamenFund("Melder: " + zerlegt);
        String mitInnenGross = "Mc" + F;
        keinNamenFund("Melder: " + mitInnenGross);
        keinNamenFund("Melder: " + B + (char) 0x301);
        genauEinFund("Melder: " + SynthetischeNamen.PRUEFSTEIN, SynthetischeNamen.PRUEFSTEIN);
        genauEinFund("Melder: " + SynthetischeNamen.O_BEISPIEL, SynthetischeNamen.O_BEISPIEL);
        genauEinFund("Melder: " + SynthetischeNamen.BEISPIEL_MUSTERFRAU, SynthetischeNamen.BEISPIEL_MUSTERFRAU);
    }

    @Test
    void randfaelle_hauptwortHinterDemNamen_e2UndAusnahmeliste() {
        assertEquals(List.of(CARL), werte("Melder: " + CARL + " Berechtigung"));
        assertEquals(List.of(CARL), werte("Melder: " + CARL + " Server"));
        assertEquals(List.of(CARL_T), werte("Melder: " + CARL_T + " Berechtigung"));
    }

    @Test
    void fundeSindSortiertUeberlappungsfreiUndOhneKlartextInToString() {
        String text = "Melder: " + ANNA_F + ", Tel. " + N2 + " Bearbeiter: " + F + ", " + CARL + " Herr " + B;
        List<Finding> funde = SCANNER.scan(text);
        for (int i = 0; i < funde.size(); i++) {
            Finding f = funde.get(i);
            assertEquals(f.originalValue(), text.substring(f.start(), f.end()));
            if (i > 0) {
                assertTrue(funde.get(i - 1).end() <= f.start(), "Ueberlappung bei " + i);
            }
        }
        for (Finding f : namen(text)) {
            assertFalse(f.toString().contains(B), "Fund enthaelt Klartext");
            assertFalse(f.toString().contains(F), "Fund enthaelt Klartext");
        }
        assertEquals(3, namen(text).size());
    }
}
