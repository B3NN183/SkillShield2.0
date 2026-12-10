package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import de.skillshield.core.recognizer.telefon.TelefonTypen;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Nummern mit Kontextwort (Anforderung D-4, D-7, D-8; AK-1 bis AK-8, die Teile von AK-15 bis AK-17 mit Kontextwort,
 * AK-18, AK-22 und AK-33 mit Kontextwort), geprueft ueber {@code TextScanner.standard()}. Genau ein Fund heisst:
 * Typ TELEFON, Originalwert, Bereich, Konfidenz 0,90, Stufe sicher, Quelle {@code telefon-kontext}. Die Durchwahl
 * (D-5, AK-9) steht in {@link TelefonDurchwahlTest}. Alle Nummern sind erfunden (Bereiche {@code 0123},
 * {@code 030 23125}); Ziffernfolgen ab neun Stellen entstehen zur Laufzeit ({@link SynthetischeTelefon}). Meldungen
 * nennen nur Fall-Indizes und Zahlen, nie eine Nummer.
 */
class TelefonKontextTest {

    private static final String N1 = SynthetischeTelefon.N1;
    private static final String N2 = SynthetischeTelefon.N2;
    private static final String N3 = SynthetischeTelefon.N3;
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String EMOJI = new String(Character.toChars(0x1F600));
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

    /** Genau ein Fund des Features ueber {@code nummer} (erstes Vorkommen), mit allen Feldern nach D-9. */
    private static void genauEinFund(String fall, String text, String nummer) {
        List<Finding> funde = telefonFunde(text);
        assertEquals(1, funde.size(), fall + ": Zahl der Funde");
        Finding f = funde.get(0);
        int start = text.indexOf(nummer);
        assertTrue(start >= 0, fall + ": Testtext passt nicht zur Nummer");
        assertEquals(start, f.start(), fall + ": Start");
        assertEquals(start + nummer.length(), f.end(), fall + ": Ende");
        assertTrue(nummer.equals(f.originalValue()), fall + ": Originalwert");
        assertTrue(f.originalValue().equals(text.substring(f.start(), f.end())), fall + ": Teilstring-Invariante");
        assertEquals(TelefonTypen.TELEFON, f.type(), fall + ": Typ");
        assertEquals(0.90, f.confidence(), fall + ": Konfidenz");
        assertEquals(ConfidenceLevel.SICHER, ConfidenceLevel.of(f.confidence()), fall + ": Stufe");
        assertEquals(TelefonRecognizer.QUELLE_KONTEXT, f.source(), fall + ": Quelle");
    }

    private static void keinFund(String fall, String text) {
        assertEquals(0, telefonFunde(text).size(), fall + ": Zahl der Funde des Features");
    }

    private static String pseudonymisiert(String text) {
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        assertTrue(text.equals(new Reidentifier().restore(p.text(), p.mapping()).text()), "Roundtrip");
        return p.text();
    }

    // ------------------------------------------------------------------ AK-1

    @Test
    void ak1_referenz_einFundUndPlatzhalter() {
        String text = "Melder: Anna Beispielfrau, Tel. " + N2;
        genauEinFund("ak1", text, N2);
        // Umgestellt durch personennamen-erkennung T-4 (Regel 2, Plan 6.4): alt "Melder: Anna Beispielfrau, Tel.
        // [[TELEFON_1]]" (der Name blieb stehen); neu "Melder: [[NAME_1]], Tel. [[TELEFON_2]]" (der Name hinter dem
        // Rollenwort ist ein NAME-Fund, 1 Fund, Quelle name-rolle; der Zaehler gilt ueber alle Typen).
        assertTrue("Melder: [[NAME_1]], Tel. [[TELEFON_2]]".equals(pseudonymisiert(text)), "pseudonymisiert");
    }

    // ------------------------------------------------------------------ AK-2

    @Test
    void ak2_alleKontextwoerter_einFund_kontextwortBleibtStehen() {
        List<String> woerter = List.of("Tel.", "Tel:", "tel", "TEL.", "Tel.-Nr.:", "Tel.Nr.", "Tel./Fax", "Tel/Fax:",
                "Telefon", "Telefon:", "Telefon =", "Telefonnummer:", "Rufnummer", "Fax", "Telefax", "Faxnummer:",
                "Mobil", "Mobil:", "Mobilnummer", "Handy", "Handynummer:", "R" + UE + "ckruf", "R" + UE + "ckruf unter",
                "R" + UE + "ckrufnummer", "erreichbar unter", "Phone:", "Mobile", "Telefon\t", "Telefonnr.", "Rufnr.",
                "Faxnr.", "Mobilnr.", "Mobiltelefon", "Fax-Nr.", "Mobil-Nr.", "FAX", "r" + UE + "CkRuF");
        assertEquals(37, woerter.size());
        for (int i = 0; i < woerter.size(); i++) {
            String wort = woerter.get(i);
            String text = wort + (wort.endsWith("\t") || wort.endsWith(":") ? "" : " ") + N1;
            genauEinFund("ak2-" + i, text, N1);
            String ersetzt = pseudonymisiert(text);
            assertTrue(ersetzt.equals(text.replace(N1, "[[TELEFON_1]]")), "ak2-" + i + ": nur die Nummer ersetzt");
        }
    }

    @Test
    void ak2_stichwoerterAusNachtragT1_faxNrMobilNrFaxnummerMobilnummerHandynummerTelefonnummer() {
        for (String wort : List.of("Fax-Nr.", "Mobil-Nr.", "Faxnummer", "Mobilnummer", "Handynummer",
                "Telefonnummer")) {
            genauEinFund("nachtrag-" + wort, wort + " " + N2, N2);
            genauEinFund("nachtrag-doppelpunkt-" + wort, wort + ": " + N2, N2);
        }
    }

    @Test
    void ak2_luecke_mehrereLeerzeichenTabulatorGeschuetztesLeerzeichen_hoechstensEinDoppelpunktOderGleich() {
        genauEinFund("zwei-leerzeichen", "Tel.  " + N1, N1);
        genauEinFund("tab-dann-leerzeichen", "Tel.\t " + N1, N1);
        genauEinFund("geschuetzt", "Tel." + (char) 0xA0 + N1, N1);
        genauEinFund("doppelpunkt-leerzeichen", "Tel : " + N1, N1);
        genauEinFund("gleich", "Tel.=" + N1, N1);
        genauEinFund("ohne-luecke-vor-plus", "Tel:" + N3, N3);
        keinFund("zwei-doppelpunkte", "Tel.:: " + N1);
        keinFund("doppelpunkt-und-gleich", "Tel.:= " + N1);
        keinFund("ohne-luecke", "Tel." + SynthetischeTelefon.ziffern(10));
    }

    @Test
    void ak2_mehrwortEintraege_mehrereLeerzeichenOderTabulatorZwischenDenWoertern() {
        genauEinFund("rueckruf-unter-zwei", "R" + UE + "ckruf  unter " + N1, N1);
        genauEinFund("rueckruf-unter-tab", "R" + UE + "ckruf\tunter " + N1, N1);
        genauEinFund("erreichbar-unter-zwei", "erreichbar   unter: " + N1, N1);
        keinFund("rueckruf-unter-umbruch", "R" + UE + "ckruf\nunter " + N1);
        keinFund("rueckruf-unter-ohne-leerzeichen", "R" + UE + "ckrufunter " + N1);
    }

    @Test
    void ak2_laengsterEintragGewinnt_gleicherFundFuerTelUndTelNr() {
        // Tel.-Nr. ist ein Eintrag; mit Tel. als kuerzerem Eintrag stuende der Bindestrich als Rest vor der Nummer
        genauEinFund("tel-nr", "Tel.-Nr. " + N1, N1);
        genauEinFund("rueckruf-unter-gewinnt", "R" + UE + "ckruf unter " + N1, N1);
        genauEinFund("mobile-gewinnt", "Mobile " + N1, N1);
    }

    // ------------------------------------------------------------------ AK-3

    @Test
    void ak3_formenDerNummer_jeEinFundUeberDieGanzeNummer() {
        List<String> nummern = List.of(N1, "0123/" + "456789", "0123-" + "456789", "(0123) " + "456789",
                "0123 / 456 - 789", "030 23125 123", N2, SynthetischeTelefon.mitEinzelziffer(),
                N2 + " / " + "4", N3, "+49 (0) 30 23125123", "+49(0)30-23125-123", SynthetischeTelefon.NULL49
                        + " 30 " + SynthetischeTelefon.B_23125 + " 123", SynthetischeTelefon.AT_NUMMER,
                SynthetischeTelefon.ohneTrenner(), SynthetischeTelefon.landesvorwahlOhneTrenner());
        assertEquals(16, nummern.size());
        for (int i = 0; i < nummern.size(); i++) {
            genauEinFund("ak3-" + i, "Tel. " + nummern.get(i), nummern.get(i));
            genauEinFund("ak3-satz-" + i, "Melder erreichbar unter Tel. " + nummern.get(i) + " heute", nummern.get(i));
        }
    }

    @Test
    void ak3_mitKontextwortIstAuchDieKurzeFormVonPlus49EinFund_unabhaengigVonDerFuenferGrenze() {
        // Ohne Kontextwort braucht +49 mindestens fuenf Ziffern danach (D-6); mit Kontextwort gelten sechs Ziffern
        // insgesamt einschliesslich der Landesvorwahl (D-4).
        genauEinFund("plus49-vier", "Tel. +49 " + SynthetischeTelefon.ziffern(4),
                "+49 " + SynthetischeTelefon.ziffern(4));
        keinFund("plus49-drei", "Tel. +49 " + SynthetischeTelefon.ziffern(3));
    }

    @Test
    void ak3_null0049OhneTrenner_mitKontextwortEinFund_nachtragT3() {
        String nummer = SynthetischeTelefon.NULL49 + SynthetischeTelefon.ziffern(9);
        genauEinFund("0049-ohne-trenner", "Tel. " + nummer + " ok", nummer);
        keinFund("0049-ohne-trenner-ohne-kontext", "Wert " + nummer + " ok");
    }

    @Test
    void ak3_kontextwortMitPlus49_quelleIstKontext_d9() {
        genauEinFund("kontext-plus49", "Telefon " + N3, N3);
        genauEinFund("kontext-0049", "Fax " + SynthetischeTelefon.NULL49 + " 30 23125 123",
                SynthetischeTelefon.NULL49 + " 30 23125 123");
    }

    @Test
    void ak3_andereLandesvorwahlen_p2_einzifferigeErsteGruppeHinterDerLandesvorwahl() {
        // Nachtrag zu T-2 (P-2): Hinter der Landesvorwahl zaehlt eine Einzelziffer als erste Gruppe auch mit
        // Leerzeichen davor; die Landesvorwahl selbst darf einstellig sein.
        genauEinFund("at", "Tel. " + SynthetischeTelefon.AT_NUMMER, SynthetischeTelefon.AT_NUMMER);
        genauEinFund("at-null", "Tel. " + SynthetischeTelefon.AT_NUMMER_NULL, SynthetischeTelefon.AT_NUMMER_NULL);
        genauEinFund("ch", "Tel. " + SynthetischeTelefon.chNummer(), SynthetischeTelefon.chNummer());
        genauEinFund("ch-null", "Tel. " + SynthetischeTelefon.chNummerNull(), SynthetischeTelefon.chNummerNull());
        genauEinFund("us", "Tel. " + SynthetischeTelefon.US_NUMMER, SynthetischeTelefon.US_NUMMER);
        genauEinFund("fax-at", "Fax " + SynthetischeTelefon.AT_NUMMER, SynthetischeTelefon.AT_NUMMER);
    }

    // ------------------------------------------------------------------ AK-4

    @Test
    void ak4_endeDesFunds_satzzeichenGehoerenNichtDazu() {
        genauEinFund("satzende", "Tel. " + N2 + ".", N2);
        genauEinFund("klammer", "(Tel. " + N2 + ")", N2);
        genauEinFund("anfuehrung", "\"Tel. " + N2 + "\"", N2);
        genauEinFund("semikolon", "Tel. " + N2 + ";", N2);
        genauEinFund("komma-rest", "Tel. " + N2 + " Herr Muster", N2);
        genauEinFund("einzelziffer-mit-leerzeichen", "Tel. " + N2 + " 2 St" + UE + "ck", N2);
        genauEinFund("zeilenende", "Tel. " + N2 + "\nweiter", N2);
        genauEinFund("textende", "Tel. " + N2, N2);
    }

    @Test
    void ak4_zweiFunde_gleicheNummerGleicherPlatzhalter_verschiedeneNummernZweiPlatzhalter() {
        String gleich = "Tel. " + N2 + ", Fax " + N2;
        assertEquals(2, telefonFunde(gleich).size());
        assertTrue("Tel. [[TELEFON_1]], Fax [[TELEFON_1]]".equals(pseudonymisiert(gleich)), "gleicher Platzhalter");
        String verschieden = "Tel. " + N1 + ", Fax " + N2;
        assertEquals(2, telefonFunde(verschieden).size());
        assertTrue("Tel. [[TELEFON_1]], Fax [[TELEFON_2]]".equals(pseudonymisiert(verschieden)), "zwei Platzhalter");
    }

    // ------------------------------------------------------------------ AK-5

    @Test
    void ak5_zuWenigeZiffern_keinFund() {
        for (String text : List.of("Tel. 12345", "Mobil 2026", "Telefon 123", "Fax 4", "Tel. 1 2 3 4 5",
                "Tel. 12 34 5")) {
            keinFund("ak5-wenig-" + text.length(), text);
        }
    }

    @Test
    void ak5_sechsBisSiebzehnZiffern_einFund_achtzehnKeinFund() {
        for (int n = 6; n <= 17; n++) {
            String nummer = SynthetischeTelefon.ziffern(n);
            genauEinFund("ziffern-" + n, "Tel. " + nummer, nummer);
        }
        genauEinFund("sechs", "Tel. 123456", "123456");
        String achtzehn = SynthetischeTelefon.ziffern(18);
        keinFund("achtzehn", "Tel. " + achtzehn);
        keinFund("achtzehn-gruppiert", "Tel. " + SynthetischeTelefon.gruppiert(18, 4));
        keinFund("neunzehn", "Mobil: " + SynthetischeTelefon.ziffern(19) + ".");
        genauEinFund("siebzehn-gruppiert", "Tel. " + SynthetischeTelefon.gruppiert(17, 3),
                SynthetischeTelefon.gruppiert(17, 3));
    }

    @Test
    void ak5_achtzehnZiffern_keinTeilfund_derBestandBleibtUnberuehrt() {
        String text = "Tel. " + SynthetischeTelefon.ziffern(18);
        for (Finding f : SCANNER.scan(text)) {
            assertFalse(TelefonTypen.istTelefontyp(f.type()), "kein Teilfund des Features");
        }
    }

    // ------------------------------------------------------------------ AK-6

    @Test
    void ak6_zeilenumbruchZwischenKontextwortUndNummer_keinFund_g6() {
        keinFund("umbruch", "Telefon:\n" + N1);
        keinFund("umbruch-cr", "Telefon:\r\n" + N1);
        keinFund("umbruch-nach-wort", "Tel.\n" + N1);
        keinFund("tabellenkopf", "Name\tTelefon\tFax\nBeispiel\t" + N1 + "\t" + N2);
        keinFund("kontextwort-am-zeilenende", "Rufen Sie an unter Fax\n" + N2);
    }

    @Test
    void ak6_zeilenumbruchInDerNummer_dieNummerEndetAmUmbruch_g15() {
        // Plan P-2/T-2 Nr. 2: Es gilt G-15 (die Nummer endet am Umbruch), nicht AK-6 Satz 3: Hat der erste Teil
        // sechs Ziffern, ist er ein Fund; der Rest bleibt stehen.
        List<Finding> funde = telefonFunde("Tel. 0123 456\n789");
        assertEquals(1, funde.size());
        assertTrue("0123 456".equals(funde.get(0).originalValue()), "nur der Teil vor dem Umbruch");
        keinFund("zu-kurz", "Tel. 0123\n456 789");
        keinFund("tab-zu-kurz", "Tel. 012\t345\t6789");
    }

    // ------------------------------------------------------------------ AK-7

    @Test
    void ak7_wortZwischenKontextwortUndNummer_keinFund_g2() {
        for (String text : List.of("Tel. privat: " + N1, "Tel. dienstlich " + N1, "Telefon bitte " + N1,
                "R" + UE + "ckruf bitte unter " + N1, "Mobil nur " + N1, "Fax intern " + N2)) {
            keinFund("ak7-wort-" + text.length(), text);
        }
    }

    @Test
    void ak7_kontextwortAlsWortteil_keinFund() {
        for (String text : List.of("Telefonanlage " + N1, "Faxger" + (char) 0xE4 + "t " + N1, "Mobilit" + (char) 0xE4
                + "t 123456", "Handyvertrag " + N1, "xTel. " + N1, "Telefonie 123456", "Mobilfunk " + N1,
                "Telefonbuch " + N1, "Fax_Nummer " + N1, "Tel_ " + N1, "1Tel " + N1, (char) 0xE4 + "Tel. " + N1)) {
            keinFund("ak7-wortteil-" + text.length(), text);
        }
    }

    // ------------------------------------------------------------------ AK-8

    @Test
    void ak8_kontextwortOhneNummer_keinFund() {
        for (String text : List.of("Telefon nicht erreichbar", "Tel. erreichbar", "Fax defekt",
                "Mobil nicht verf" + (char) 0xFC + "gbar", "R" + UE + "ckruf erbeten", "Das Telefon klingelt nicht.",
                "Tel.", "Tel. ", "Telefon:", "Fax =", "Mobil\t")) {
            keinFund("ak8-" + text.length(), text);
        }
    }

    // ------------------------------------------------------------------ AK-15 bis AK-17 mit Kontextwort

    @Test
    void ak16_datumHinterKontextwort_keinFund_unplausiblesDatumEinFund() {
        for (String text : List.of("Tel. 2026-02-12", "Telefon 12-02-2026", "Fax 12/02/2026", "Tel. 2026/02/12",
                "Tel. 12.02.2026", "Tel. 10:30", "Tel. 10:30:45", "Tel. 1231-01-01 10:30",
                "R" + UE + "ckruf 12-02-2026 10:30:45")) {
            keinFund("ak16-" + text.length(), text);
        }
        genauEinFund("ak16-unplausibel", "Tel. 2026-13-45", "2026-13-45");
        genauEinFund("ak16-tag32", "Tel. 32-01-2026", "32-01-2026");
    }

    @Test
    void ak17_kennungenVersionenCodesHinterKontextwort_keinFundDesFeatures() {
        for (String text : List.of("Tel. #48213", "Tel. CHG0012345", "Tel. INC0004711", "Telefon 4.2.1",
                "Fax 0x80070005", "Phone v4.2.1-rc1", "Tel. 192.0.2.47", "Tel. 2001:db8::1", "Mobil :1521",
                "Tel. 00494f2a-1b2c-4d3e-8f4a-5b6c7d8e9f00", "Handy 512 MB", "Tel. 1.024,50 EUR")) {
            keinFund("ak17-" + text.length(), text);
        }
        List<Finding> alle = SCANNER.scan("Tel. 192.0.2.47");
        assertEquals(1, alle.size(), "nur der IPv4-Fund des Bestands");
        assertEquals(FindingType.IP, alle.get(0).type());
    }

    // ------------------------------------------------------------------ AK-18

    @Test
    void ak18_kvFundBleibtFeldgleich_dieNummerHinterTelIstGeschuetzt_v4() {
        // Nachtrag zu T-1, V-4: Hinter einer KV-Nummer mit Kontextwort deckt ein Bestandsfund (Konfidenz 0,4) die
        // Ziffernfolge ab; der KV-Fund bleibt, der Fund des Features entfaellt oder wird nach der Lueckenregel
        // zugeschnitten, und jede Position der Nummer ist geschuetzt (AK-18 Satz 3).
        List<String> kvTexte = List.of("BSNR " + SynthetischeKvNummern.BSNR_BEKANNT, "LANR "
                + SynthetischeKvNummern.LANR_GUELTIG, "IK " + SynthetischeKvNummern.IK_GUELTIG, "KVNR "
                + SynthetischeKvNummern.KVNR_GUELTIG);
        for (int i = 0; i < kvTexte.size(); i++) {
            String basis = kvTexte.get(i);
            String text = basis + " Tel. " + N2;
            List<Finding> ohne = SCANNER.scan(basis);
            List<Finding> mit = SCANNER.scan(text);
            assertEquals(1, ohne.size(), "Fall " + i + ": Basis hat genau den KV-Fund");
            assertTrue(mit.contains(ohne.get(0)), "Fall " + i + ": der KV-Fund ist feldgleich");
            BitSet abgedeckt = new BitSet();
            for (Finding f : mit) {
                abgedeckt.set(f.start(), f.end());
                assertFalse(Finding.SOURCE_MERGED.equals(f.source()), "Fall " + i + ": kein zusammengelegter Fund");
            }
            int nummer = text.indexOf(N2);
            for (int p = nummer; p < nummer + N2.length(); p++) {
                assertTrue(abgedeckt.get(p), "Fall " + i + ": Position " + (p - nummer) + " der Nummer geschuetzt");
            }
        }
    }

    @Test
    void ak18_telefonnummerVorDemBsnrFund_derBestandsfundDecktDieNummerAb_gemessen() {
        // Gemessen (T-4): Der BSNR-Erkenner liest sein Kontextwort auch rueckwaerts; er deckt die Nummer vor dem Wort
        // BSNR als Fund {@code bsnr-laenge-abweichend} (Konfidenz 0,4) ab. Der Bestand geht vor (D-10): Der Fund
        // des Features entfaellt, jede Position der Nummer ist durch den Bestandsfund geschuetzt.
        String basis = "BSNR " + SynthetischeKvNummern.BSNR_BEKANNT;
        String text = "Tel. " + N2 + ", " + basis;
        List<Finding> alle = SCANNER.scan(text);
        assertEquals(0, telefonFunde(text).size(), "kein Fund des Features");
        for (Finding f : SCANNER.scan(basis)) {
            assertTrue(alle.stream().anyMatch(g -> g.type().equals(f.type())
                    && g.originalValue().equals(f.originalValue())), "der KV-Fund der Basis bleibt");
        }
        BitSet abgedeckt = new BitSet();
        alle.forEach(f -> abgedeckt.set(f.start(), f.end()));
        int nummer = text.indexOf(N2);
        for (int p = nummer; p < nummer + N2.length(); p++) {
            assertTrue(abgedeckt.get(p), "Position " + (p - nummer) + " der Nummer geschuetzt");
        }
    }

    @Test
    void ak18_kvNummerMitEigenemKontextwortUndEineTelefonnummerMitKontextwortDanebenGetrennt() {
        String text = "LANR " + SynthetischeKvNummern.LANR_GUELTIG + ".\nTel. " + N2;
        genauEinFund("zeilenumbruch-dazwischen", text, N2);
    }

    // ------------------------------------------------------------------ AK-22

    @Test
    void ak22_bestandsfundeBleibenUnveraendert_undDerFundKommtDazu() {
        List<String> basen = List.of("Passwort: Sommer2026!", "Server=db01;Database=Demo;",
                "Mail an anna@kv-beispiel.example", "Adresse 192.0.2.10", "Seite https://wiki.kv-beispiel.example/x");
        for (int i = 0; i < basen.size(); i++) {
            String basis = basen.get(i);
            String text = basis + " Tel. " + N2;
            List<Finding> ohne = SCANNER.scan(basis);
            List<Finding> mit = SCANNER.scan(text);
            assertFalse(ohne.isEmpty(), "ak22-" + i + ": Basis hat einen Fund");
            for (Finding f : ohne) {
                assertTrue(mit.contains(f), "ak22-" + i + ": Bestandsfund feldgleich");
            }
            assertEquals(ohne.size() + 1, mit.size(), "ak22-" + i + ": genau ein Fund mehr");
            genauEinFund("ak22-" + i, text, N2);
        }
    }

    @Test
    void ak22_nummerInUrlMitKontextwortDavor_nurDerUrlFund() {
        String text = "Tel. https://wiki.kv-beispiel.example/tel/+49-30-23125123 und gut";
        List<Finding> funde = SCANNER.scan(text);
        assertEquals(1, funde.size());
        assertEquals(FindingType.URL, funde.get(0).type());
        keinFund("ak22-url", text);
    }

    // ------------------------------------------------------------------ AK-33 mit Kontextwort

    @Test
    void ak33_emoji_vorHinterUndZwischenKontextwortUndNummer() {
        String text = EMOJI + "Tel. " + N1 + EMOJI;
        genauEinFund("emoji-aussen", text, N1);
        Finding f = telefonFunde(text).get(0);
        assertFalse(Character.isLowSurrogate(text.charAt(f.start())), "Anfang im Surrogatpaar");
        assertFalse(Character.isLowSurrogate(text.charAt(f.end())), "Ende im Surrogatpaar");
        keinFund("emoji-zwischen", "Tel. " + EMOJI + " " + N1);
        keinFund("emoji-ohne-leerzeichen", "Fax:" + EMOJI + N1);
        genauEinFund("emoji-vor-kontextwort", EMOJI + "Fax " + N1, N1);
    }

    @Test
    void ak33_nichtAsciiZiffern_keinFundKeinTeilfund() {
        String arabisch = "" + (char) 0x660 + (char) 0x661 + (char) 0x662 + (char) 0x663 + (char) 0x664
                + (char) 0x665;
        String breit = "" + (char) 0xFF10 + (char) 0xFF11 + (char) 0xFF12 + (char) 0xFF13 + (char) 0xFF14
                + (char) 0xFF15;
        keinFund("arabisch", "Tel. " + arabisch);
        keinFund("breit", "Tel. " + breit);
        keinFund("ascii-dann-arabisch", "Tel. 0123" + arabisch);
        keinFund("ascii-dann-breit", "Tel. 0123 456" + breit);
        keinFund("arabisch-hinter-der-nummer", "Tel. " + N1 + arabisch);
    }

    @Test
    void ak33_iMitPunktUndZerlegtesUe_kontextwortIstKeins_g14() {
        keinFund("i-mit-punkt", "MOB" + (char) 0x130 + "L " + N1);
        keinFund("zerlegt", "R" + "u" + (char) 0x308 + "ckruf " + N1);
        keinFund("zerlegt-unter", "R" + "u" + (char) 0x308 + "ckruf unter " + N1);
        genauEinFund("grossbuchstabe-ue", "R" + (char) 0xDC + "CKRUF " + N1, N1);
        keinFund("scharfes-s-grossbuchstabe", "TELEFON" + (char) 0x1E9E + " " + N1);
    }

    @Test
    void ak33_deterministisch_sortiert_ueberlappungsfrei_unveraenderlich() {
        String text = "A Tel. " + N2 + " B Fax " + N1 + " C Durchwahl 4567 D Tel. " + N3 + " E";
        List<Finding> erste = new TelefonRecognizer().detect(text);
        assertEquals(erste, new TelefonRecognizer().detect(text));
        assertEquals(4, erste.size());
        for (int i = 1; i < erste.size(); i++) {
            assertTrue(erste.get(i - 1).end() <= erste.get(i).start(), "ueberlappungsfrei");
        }
        for (Finding f : erste) {
            assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring-Invariante");
        }
    }

    // ------------------------------------------------------------------ G-8, G-9, G-10, G-11, G-13

    @Test
    void zweiteNummerHinterEinemKontextwort_nurDieErsteIstEinFund_g8() {
        String text = "Tel. " + N1 + ", " + N2;
        List<Finding> funde = telefonFunde(text);
        assertEquals(1, funde.size());
        assertTrue(N1.equals(funde.get(0).originalValue()));
        assertTrue(pseudonymisiert(text).equals("Tel. [[TELEFON_1]], " + N2), "die zweite Nummer bleibt stehen");
    }

    @Test
    void trennerInDerNummer_dreiZeichenGehoeren_vierBeendenSie() {
        genauEinFund("drei-zeichen", "Tel. 0123 / 456 - 789", "0123 / 456 - 789");
        List<Finding> funde = telefonFunde("Tel. 0123 456 789 / - 123");
        assertEquals(1, funde.size());
        assertTrue(N1.equals(funde.get(0).originalValue()), "vier Zeichen Trenner beenden die Nummer");
    }

    @Test
    void ziffernNachDemFund_zweistelligeZahlGehoertDazu_einzelneZiffernNicht_g11() {
        genauEinFund("einzelziffer", "Tel. " + N2 + " 2 Stueck", N2);
        genauEinFund("zweistellig", "Tel. " + N2 + " 12", N2 + " 12");
    }
}
