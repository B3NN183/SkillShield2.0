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
 * Quellen {@code name-signatur} und {@code name-gruss} (Plan personennamen-erkennung, T-5; Anforderung D-7, AK-9
 * bis AK-11): alle Formeln der Verabschiedung (Name auf derselben Zeile, in der naechsten, hinter einer Leerzeile;
 * LF, CR LF, CR), alle Begruessungen (Satzzeichen direkt hinter dem Namen), die Faelle ohne Fund (Zusatz in der
 * Namenszeile, zwei Leerzeilen, nicht am Zeilenanfang, kein Satzzeichen), mehrzeilige Briefe und das Zusammenspiel mit
 * der Anrede. Alle Namen stammen aus {@link SynthetischeNamen}; Meldungen nennen nur Zahlen.
 */
class NameGrussTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String ANNA = SynthetischeNamen.ANNA;
    private static final String CARL = SynthetischeNamen.CARL;
    private static final String CARL_T = SynthetischeNamen.CARL_TESTMANN;
    private static final String ANNA_F = SynthetischeNamen.ANNA_BEISPIELFRAU;
    private static final String N2 = SynthetischeTelefon.N2;

    private static final String UE = String.valueOf((char) 0xFC);
    private static final String SS = String.valueOf((char) 0xDF);

    /** Die siebzehn Verabschiedungen in der Schreibweise der Anforderung (D-7.1). */
    private static final List<String> SIGNATUREN = grossgeschrieben(NamenWaechterTest.Art.SIGNATUR);

    /** Die neun Begruessungen (D-7.2). */
    private static final List<String> GRUESSE = grossgeschrieben(NamenWaechterTest.Art.GRUSS);

    /** Die Liste der Art aus der Kopie des Waechters, je Eintrag mit grossem Anfangsbuchstaben. */
    private static List<String> grossgeschrieben(NamenWaechterTest.Art art) {
        return NamenWaechterTest.AUSLOESER.get(art).stream()
                .map(s -> Character.toUpperCase(s.charAt(0)) + s.substring(1)).toList();
    }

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

    private static void genauEinFund(String text, String wert, String quelle, double konfidenz) {
        List<Finding> funde = namen(text);
        assertEquals(1, funde.size(), "Zahl der NAME-Funde, Textlaenge " + text.length());
        Finding f = funde.get(0);
        assertEquals(wert, f.originalValue(), "Fundwert, Textlaenge " + text.length());
        assertEquals(wert, text.substring(f.start(), f.end()), "Bereich passt zum Wert");
        assertEquals(konfidenz, f.confidence(), "Konfidenz, Textlaenge " + text.length());
        assertEquals(ConfidenceLevel.WAHRSCHEINLICH, f.level());
        assertEquals(quelle, f.source(), "Quelle, Textlaenge " + text.length());
        assertEquals(NameTypen.NAME, f.type());
    }

    private static void signatur(String text, String wert) {
        genauEinFund(text, wert, "name-signatur", 0.80);
    }

    private static void gruss(String text, String wert) {
        genauEinFund(text, wert, "name-gruss", 0.75);
    }

    private static void keinNamenFund(String text) {
        assertEquals(List.of(), namen(text), "NAME-Funde, Textlaenge " + text.length());
    }

    // ------------------------------------------------------------------ AK-9 Verabschiedung

    @Test
    void ak9_referenz_vieleGruesseDannDieNamenszeile() {
        signatur("Viele Gr" + UE + SS + "e\n" + ANNA_F, ANNA_F);
        signatur("Mit freundlichen Gr" + UE + SS + "en\n\n" + ANNA_F, ANNA_F);
    }

    @Test
    void ak9_alleSiebzehnFormeln_inDenDreiLagen() {
        assertEquals(17, SIGNATUREN.size());
        for (String formel : SIGNATUREN) {
            signatur(formel + "\n" + ANNA_F, ANNA_F);
            signatur(formel + "\n\n" + ANNA_F, ANNA_F);
            signatur(formel + ", " + CARL_T, CARL_T);
            signatur(formel + " " + CARL_T, CARL_T);
            signatur(formel + ",\n" + CARL_T + ".", CARL_T);
            signatur("Text davor.\n" + formel + "\n" + CARL_T + "\nText danach", CARL_T);
        }
    }

    @Test
    void ak9_einzelfaelle_nachAnforderung() {
        signatur("Viele Gr" + UE + SS + "e, " + ANNA, ANNA);
        signatur("Gru" + SS + " " + ANNA, ANNA);
        signatur("LG " + ANNA, ANNA);
        signatur("Best regards, " + CARL_T, CARL_T);
        signatur("  Viele Gr" + UE + SS + "e\n" + ANNA_F, ANNA_F);
        signatur("\tViele Gr" + UE + SS + "e\n" + ANNA_F, ANNA_F);
        signatur("Viele Gr" + UE + SS + "e\n  " + ANNA_F + "  ", ANNA_F);
        signatur("viele gr" + UE + SS + "e\n" + ANNA_F, ANNA_F);
        signatur("VIELE GR" + (char) 0xDC + SS + "E\n" + ANNA_F, ANNA_F);
        signatur("MFG " + ANNA, ANNA);
        signatur("lg\n" + ANNA, ANNA);
    }

    @Test
    void ak9_derFundEndetVorEinemAbschliessendenKommaOderPunkt() {
        for (String ende : new String[] {",", ".", " ", " ,", "", "\n", "  \n"}) {
            List<Finding> funde = namen("Viele Gr" + UE + SS + "e\n" + ANNA_F + ende);
            if (" ,".equals(ende)) {
                assertEquals(List.of(), funde, "Leerzeichen vor dem Komma: die Zeile hat mehr");
                continue;
            }
            assertEquals(1, funde.size(), "Ende der Laenge " + ende.length());
            assertEquals(ANNA_F, funde.get(0).originalValue());
        }
    }

    @Test
    void ak9_zeilenumbruecheCrLfCrUndAndere() {
        String g = "Viele Gr" + UE + SS + "e";
        for (String umbruch : new String[] {"\r\n", "\r", "\n", String.valueOf((char) 0x85),
            String.valueOf((char) 0x2028), String.valueOf((char) 0x2029)}) {
            signatur(g + umbruch + ANNA_F, ANNA_F);
            signatur(g + umbruch + umbruch + ANNA_F, ANNA_F);
            signatur(g + umbruch + ANNA_F + umbruch + "Danke", ANNA_F);
        }
        signatur(g + "\r\n\r\n" + ANNA_F + "\r\n", ANNA_F);
        signatur(g + "\n \t \n" + ANNA_F, ANNA_F);
    }

    @Test
    void ak10_keinFundBeiZusatzInDerNamenszeile() {
        String g = "Viele Gr" + UE + SS + "e\n";
        for (String zeile : new String[] {"Ihr Helpdesk", "Support-Team", "IT-Betrieb", ANNA_F + ", IT-Betrieb",
            ANNA_F + " 4711", "Dein " + B, ANNA + " " + CARL + " " + B + " " + F, "Euer " + ANNA, "Team",
            ANNA_F + " (IT)", ANNA_F + " - IT", ANNA_F + "; Support", ANNA_F + " Tel. " + N2, "Tel. " + N2,
            ANNA.toLowerCase(java.util.Locale.ROOT), ANNA.toUpperCase(java.util.Locale.ROOT), "4711", "Helpdesk",
            B + "@", "[[NAME_1]]"}) {
            keinNamenFund(g + zeile);
        }
    }

    @Test
    void ak10_zweiLeerzeilen_keinFund() {
        String g = "Viele Gr" + UE + SS + "e";
        keinNamenFund(g + "\n\n\n" + ANNA_F);
        keinNamenFund(g + "\r\n\r\n\r\n" + ANNA_F);
        keinNamenFund(g + "\n\n \n" + ANNA_F);
    }

    @Test
    void ak10_formelMitWeiterenWoertern_keinFund() {
        keinNamenFund("Viele Gr" + UE + SS + "e aus dem Rechenzentrum");
        keinNamenFund("Viele Gr" + UE + SS + "e an alle");
        keinNamenFund("Danke und viele Gr" + UE + SS + "e\nTel. " + N2);
        keinNamenFund("Viele Gr" + UE + SS + "e aus dem Rechenzentrum\n" + ANNA_F);
        keinNamenFund("Viele Gr" + UE + SS + "e an alle\n" + ANNA_F);
        keinNamenFund("Viele Gr" + UE + SS + "e\tdas Team");
    }

    @Test
    void ak10_nichtAmZeilenanfang_keinFund() {
        keinNamenFund("Ich schicke Viele Gr" + UE + SS + "e " + ANNA);
        keinNamenFund("Danke, viele Gr" + UE + SS + "e\n" + ANNA_F);
        keinNamenFund("x Viele Gr" + UE + SS + "e\n" + ANNA_F);
        keinNamenFund("Text. LG " + ANNA);
        keinNamenFund("Gru" + SS + "formel: LG\n" + ANNA_F);
        keinNamenFund((char) 0xA0 + "Viele Gr" + UE + SS + "e\n" + ANNA_F);
    }

    @Test
    void ak10_formelOhneNameAmEnde_keinFund() {
        keinNamenFund("Viele Gr" + UE + SS + "e");
        keinNamenFund("Viele Gr" + UE + SS + "e\n");
        keinNamenFund("Viele Gr" + UE + SS + "e,");
        keinNamenFund("Viele Gr" + UE + SS + "e\n\n");
        keinNamenFund("Viele Gr" + UE + SS + "e   ");
        keinNamenFund("LG");
    }

    @Test
    void ak10_formelAlsTeilEinesWortes_keinFund() {
        keinNamenFund("LGs " + ANNA);
        keinNamenFund("Gru" + SS + "karte " + ANNA);
        keinNamenFund("Regardsx " + ANNA);
        keinNamenFund("VGA " + ANNA);
        keinNamenFund("LG_" + ANNA);
    }

    // ------------------------------------------------------------------ AK-11 Begruessung

    @Test
    void ak11_alleNeunBegruessungen_mitKommaUndMitAusrufezeichen() {
        assertEquals(9, GRUESSE.size());
        for (String formel : GRUESSE) {
            gruss(formel + " " + ANNA + ",", ANNA);
            gruss(formel + " " + ANNA + "!", ANNA);
            gruss(formel + " " + CARL_T + ",", CARL_T);
            gruss(formel + " " + ANNA + ",\nText", ANNA);
            gruss("Text.\n" + formel + " " + ANNA + ", danke", ANNA);
        }
    }

    @Test
    void ak11_einzelfaelle_nachAnforderung() {
        gruss("Hallo Anna,", ANNA);
        gruss("Hi Anna!", ANNA);
        gruss("Hey " + CARL_T + ",", CARL_T);
        gruss("Moin Anna,", ANNA);
        gruss("Liebe Anna,", ANNA);
        gruss("Lieber Carl,", CARL);
        gruss("Guten Tag Anna,", ANNA);
        gruss("Guten Morgen Anna!", ANNA);
        gruss("   Hallo Anna,", ANNA);
        gruss("hallo Anna,", ANNA);
        gruss("HALLO Anna,", ANNA);
        gruss("Guten   Morgen   Anna,", ANNA);
        gruss("Hallo " + ANNA_F + ",", ANNA_F);
        gruss("Hallo " + SynthetischeNamen.BEISPIEL_MUSTERFRAU + ",", SynthetischeNamen.BEISPIEL_MUSTERFRAU);
    }

    @Test
    void ak11_keinFundOhneNamenOderOhneSatzzeichen() {
        for (String text : new String[] {"Hallo zusammen,", "Hallo Team,", "Hallo Kollegen,", "Hallo Helpdesk,",
            SIGNATUREN.get(2) + ",", "Hallo Welt", "Hallo " + ANNA, "Hallo Server,", "Wir sagen Hallo " + ANNA + ",",
            "Hallo " + ANNA + " wie geht es", "Hallo " + ANNA + ".", "Hallo " + ANNA + ";", "Hallo " + ANNA + ":",
            "Hallo " + ANNA + " ,", "Hallo " + ANNA + "\n,", "Hallo\n" + ANNA + ",", "Hallo,", "Hallo", "Hallo ",
            "Hallo 4711,", "Hallo " + ANNA.toLowerCase(java.util.Locale.ROOT) + ",", "Hallo ALLE,",
            "Hallo " + B + "2,", "Hallo " + B + "_x,", "Hallox " + ANNA + ",", "Hi_" + ANNA + ",",
            "Hallo [[NAME_1]],", "Hallo ArvisPro,", "Hallo " + ANNA + " GmbH,"}) {
            keinNamenFund(text);
        }
    }

    @Test
    void ak11_halloHerrBeispielmann_dieAnredeGilt() {
        List<Finding> funde = namen("Hallo Herr " + B + ",");
        assertEquals(1, funde.size());
        assertEquals(B, funde.get(0).originalValue());
        assertEquals("name-anrede", funde.get(0).source());
        assertEquals(0.90, funde.get(0).confidence());
        funde = namen("Hallo Frau " + F + "!");
        assertEquals(1, funde.size());
        assertEquals("name-anrede", funde.get(0).source());
        funde = namen("Hallo Herr Dr. " + B + ",");
        assertEquals(1, funde.size());
        assertEquals("name-anrede", funde.get(0).source());
    }

    @Test
    void ak11_begruessungMitMehrerenFundenInEinerZeile_nurAmZeilenanfang() {
        assertEquals(List.of(ANNA), werte("Hallo " + ANNA + ", Hallo " + CARL + ","));
        assertEquals(List.of(ANNA, CARL), werte("Hallo " + ANNA + ",\nHallo " + CARL + ","));
    }

    // ------------------------------------------------------------------ Briefe, Zusammenspiel

    @Test
    void mehrzeiligerBrief_beideFundeUndByteGleichePseudonymisierung() {
        String brief = "Hallo " + ANNA + ",\r\n\r\nvielen Dank fuer die Meldung.\r\n\r\nViele Gr" + UE + SS + "e\r\n"
                + CARL_T + "\r\n";
        List<Finding> funde = namen(brief);
        assertEquals(2, funde.size());
        assertEquals("name-gruss", funde.get(0).source());
        assertEquals(ANNA, funde.get(0).originalValue());
        assertEquals("name-signatur", funde.get(1).source());
        assertEquals(CARL_T, funde.get(1).originalValue());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(brief, SCANNER.scan(brief));
        assertEquals("Hallo [[NAME_1]],\r\n\r\nvielen Dank fuer die Meldung.\r\n\r\nViele Gr" + UE + SS
                + "e\r\n[[NAME_2]]\r\n", p.text());
        assertEquals(brief, new Reidentifier().restore(p.text(), p.mapping()).text());
    }

    @Test
    void gleicherNameInGrussUndSignatur_gleicherPlatzhalter() {
        String brief = "Hallo " + ANNA + ",\nText\nGru" + SS + "\n" + ANNA;
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(brief, SCANNER.scan(brief));
        assertEquals("Hallo [[NAME_1]],\nText\nGru" + SS + "\n[[NAME_1]]", p.text());
    }

    @Test
    void signaturNachGescheitertemGruss_dieFormelZeileBleibtLesbar() {
        // die Namenszeile ist eine Formel: nicht gelesen (Hallo steht auf der Ausnahmeliste), danach gilt die Anrede
        List<Finding> funde = namen(SIGNATUREN.get(0) + "\nHallo " + ANNA + ",");
        assertEquals(1, funde.size());
        assertEquals("name-gruss", funde.get(0).source());
        assertEquals(ANNA, funde.get(0).originalValue());
    }

    @Test
    void telefonUndPasswortNebenDerSignatur_bleibenBeimBestand() {
        String text = "Viele Gr" + UE + SS + "e\n" + ANNA_F + "\nTel. " + N2;
        List<Finding> alle = SCANNER.scan(text);
        assertEquals(1, namen(text).size());
        assertEquals(1, alle.stream().filter(x -> x.type().name().equals("TELEFON")).count());
    }

    @Test
    void randfaelle_leerNurLeerraumNurZeilenumbrueche() {
        keinNamenFund("");
        keinNamenFund("\n\n\n");
        keinNamenFund("   ");
        keinNamenFund("\r\n");
        keinNamenFund("Viele");
        keinNamenFund("Guten");
        keinNamenFund("Guten Morgen");
        keinNamenFund("Guten Morgen,");
        keinNamenFund("Best regards\n" + "x");
    }
}
