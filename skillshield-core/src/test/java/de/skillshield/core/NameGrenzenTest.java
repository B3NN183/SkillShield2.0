package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen der Quelle {@code name-anrede} (Plan personennamen-erkennung, Kapitel 10, T-3; Anforderung
 * "Bekannte Grenzen", AK-12): Jede Grenze ist ein Test {@code bekannteGrenze...}, der festhaelt, was das Programm
 * <b>nicht</b> tut. Die Grenzen, die ein Rollenwort, "von", eine Grussformel oder die Komma-Form brauchen (G-2, G-3
 * mit Rollenwort, G-5, G-7, G-9, G-12, G-13 teilweise), kommen mit ihren Quellen (T-4, T-5). Neue Grenzen dieses
 * Tasks: G-14 bis G-17 (Plan) und G-18 (engere Form E-2) und G-19 (ein Fachwort ausserhalb der Ausnahmeliste direkt
 * hinter einer Anrede wird als Name gelesen). Neue Grenzen in T-4 (Nachtrag zu T-3 Nr. 5): G-20 (die engere Form E-2
 * gilt nur fuer ein zweites Wort ab sechs Zeichen; ein Nachname wie ein siebenstelliges Wort auf {@code ung} hinter
 * einem Vornamen bleibt stehen), G-21 (kein Abstand hinter einem Punkt: {@code Frau Dr.Beispielfrau},
 * {@code Hr.Beispielmann}, {@code Herr T.Beispielmann} sind kein Fund) und G-22 (nur {@code von}, {@code van},
 * {@code de}, {@code ten}, {@code ter} gehoeren direkt hinter der Anrede zum Namen, nicht hinter {@code Kollege}).
 * Dazu die Grenzen mit Rollenwort aus Plan und Anforderung (G-2, G-3 mit Rollenwort, G-7, G-9). Alle Namen stammen
 * aus {@link SynthetischeNamen}; Meldungen nennen nur Zahlen.
 */
class NameGrenzenTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String M = SynthetischeNamen.MUSTERFRAU;
    private static final String T = SynthetischeNamen.TESTMANN;
    private static final String ANNA = SynthetischeNamen.ANNA;
    private static final String CARL = SynthetischeNamen.CARL;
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

    private static List<String> werte(String text) {
        return namen(text).stream().map(Finding::originalValue).toList();
    }

    // ------------------------------------------------------------------ G-1, G-3 (ohne Rollenwort)

    @Test
    void bekannteGrenze_G01_freistehendeNamenBleibenStehen() {
        assertEquals(List.of(), namen(ANNA + " " + F + " hat sich ausgesperrt."));
        assertEquals(List.of(), namen("Die Datei von " + B + " fehlt."));
        assertEquals(List.of(), namen("Die Datei von " + ANNA + " " + F + " fehlt."));
        // ein freistehendes Vorkommen neben einem erkannten bleibt stehen (D-12, G-1)
        assertEquals(List.of(B), werte("Herr " + B + " und " + B));
    }

    @Test
    void bekannteGrenze_G03_nachnameKommaVornameOhneRollenwortUndListenSindKeinFund() {
        assertEquals(List.of(), namen(F + ", " + ANNA));
        assertEquals(List.of(), namen("Export, Import"));
        assertEquals(List.of(), namen("Windows, Linux"));
        assertEquals(List.of(), namen(B + "; " + M + "; " + T));
        assertEquals(List.of(), namen("Berta Muster, geboren am 14.03.1958, Diagnose J45.0."));
    }

    // ------------------------------------------------------------------ G-4

    @Test
    void bekannteGrenze_G04_nameInEmailAdresseBleibtImEmailFund_einAbgeleiteterNameBleibtStehen() {
        String email = "anna." + F.toLowerCase(java.util.Locale.ROOT) + AT + "kv-beispiel.example";
        List<Finding> funde = SCANNER.scan(email + " und " + F);
        assertEquals(1, funde.size());
        assertEquals(FindingType.EMAIL, funde.get(0).type());
        assertEquals(List.of(), namen(email + " und " + F), "der Name ohne Ausloeser bleibt stehen (D-13)");
        assertEquals(List.of(), namen("Herr " + B + AT + "kv-beispiel.example"));
    }

    // ------------------------------------------------------------------ G-6

    @Test
    void bekannteGrenze_G06_schreibweisenOhneNamenswort() {
        String zerlegt = Normalizer.normalize(SynthetischeNamen.PRUEFSTEIN, Normalizer.Form.NFD);
        for (String wort : new String[] {B.toUpperCase(java.util.Locale.ROOT), "Mc" + F, "De" + T, B + "2", B + "_2",
                zerlegt, "ArvisPro", "SharePoint", "x" + B}) {
            assertEquals(List.of(), namen("Herr " + wort), "Wort der Laenge " + wort.length());
        }
        assertEquals(List.of(SynthetischeNamen.PRUEFSTEIN), werte("Herr " + SynthetischeNamen.PRUEFSTEIN),
                "der zusammengesetzte Umlaut ist ein Namenswort");
    }

    // ------------------------------------------------------------------ G-8, G-19

    @Test
    void bekannteGrenze_G08_namenAufDerAusnahmelisteBleibenStehen() {
        for (String text : new String[] {"Herr Kunde", "Frau Service", "Herr Hand", "Frau Support",
                "Dr. Nagios", "Herr Montag"}) {
            assertEquals(List.of(), namen(text), "Wort der Laenge " + text.length());
        }
        assertEquals(List.of(B), werte("Herr " + B), "ein Baustein-Nachname ist nicht auf der Liste");
    }

    @Test
    void bekannteGrenze_G19_einFachwortAusserhalbDerAusnahmelisteHinterEinerAnredeWirdAlsNameGelesen() {
        // Ohne Woerterbuch ist ein Hauptwort hinter einer Anrede nicht von einem Namen zu unterscheiden; die
        // Ausnahmeliste faengt die haeufigen Faelle ab. Wer ein eigenes Fachwort schuetzen will, nimmt es ins Profil.
        assertEquals(List.of("Netzwerk"), werte("Frau Netzwerk"));
        assertEquals(List.of("Outlook"), werte("Herr Outlook"));
        assertEquals(List.of(B + " Netzwerk"), werte("Herr " + B + " Netzwerk"),
                "ein Hauptwort ohne E-2-Endung hinter einem Nachnamen wird mitgenommen");
    }

    // ------------------------------------------------------------------ G-10, G-11

    @Test
    void bekannteGrenze_G10_mehrAlsZweiNamenswoerter_nurDieErstenZwei() {
        assertEquals(List.of(CARL + " " + ANNA), werte("Herr " + CARL + " " + ANNA + " " + B));
    }

    @Test
    void bekannteGrenze_G11_aerzteUndPatienten_keinEigenerSchutz() {
        assertEquals(List.of(), namen("Berta " + M + ", geboren am 14.03.1958, Diagnose J45.0."));
        assertEquals(List.of(F), werte("Frau Dr. " + F + " rechnet die Ziffer 03000 ab"),
                "ein Name hinter einer Anrede wird auch im Abrechnungsfall erkannt, ohne eigenen Arztschutz");
    }

    // ------------------------------------------------------------------ G-13 (Anrede-Teil)

    @Test
    void bekannteGrenze_G13_ausloeserInAndererForm_keinFund() {
        for (String text : new String[] {"Herr/Frau " + B, "Familie " + B, "Kollegen " + B, "von " + ANNA + " " + F,
                "an " + ANNA, "Sehr geehrte Damen und Herren", "Mr. " + B, "Mrs. " + F, "Herr-" + B,
                "Frau" + M, "Herren " + B, "Damen " + F}) {
            assertEquals(List.of(), namen(text), "Text der Laenge " + text.length());
        }
    }

    // ------------------------------------------------------------------ G-14 bis G-17

    @Test
    void bekannteGrenze_G14_weitereTitelUnterbrechenDieErkennung() {
        assertEquals(List.of(), namen("Herr Dipl.-Ing. " + B));
        assertEquals(List.of(), namen("Frau Prof. h.c. " + F));
        assertEquals(List.of(B), werte("Herr Prof. Dr. med. " + B), "die drei Titel der Liste werden uebersprungen");
    }

    @Test
    void bekannteGrenze_G15_geschuetztesLeerzeichenOderTabInnerhalbDesNamensBeendetDieFolge() {
        assertEquals(List.of(ANNA), werte("Herr " + ANNA + (char) 0xA0 + F));
        assertEquals(List.of(ANNA), werte("Herr " + ANNA + (char) 0x202F + F));
        assertEquals(List.of(ANNA), werte("Herr " + ANNA + "\t" + F));
        assertEquals(List.of(ANNA), werte("Herr " + ANNA + "  " + F));
        assertEquals(List.of(B), werte("Herr" + (char) 0xA0 + B), "vor dem Namen zaehlt das geschuetzte Leerzeichen");
    }

    @Test
    void bekannteGrenze_G16_initialeOhneFolgendesNamenswortIstKeinFund() {
        assertEquals(List.of(), namen("Herr B."));
        assertEquals(List.of(), namen("Herr T. hat angerufen"));
        assertEquals(List.of(), namen("Dr. I. K. " + B));
        assertEquals(List.of(), namen("Herr " + B.charAt(0) + "."));
        assertEquals(List.of("T. " + B), werte("Herr T. " + B));
    }

    @Test
    void bekannteGrenze_G17_restEinesPfadsMitLeerzeichenBleibtKlartext() {
        String text = "D:\\Daten\\Herr " + B + "\\Export.log";
        List<Finding> funde = SCANNER.scan(text);
        assertEquals(TextScannerStandName.ALT.scan(text), funde, "genau die Funde des Bestands");
        assertEquals(List.of(), namen(text));
        int pfadEnde = funde.get(0).end();
        assertTrue(text.substring(pfadEnde).contains(B), "der Rest hinter dem Pfad-Fund bleibt Klartext");
    }

    // ------------------------------------------------------------------ G-18

    @Test
    void bekannteGrenze_G18_zweitesWortAufHauptwortEndungGehoertNichtZumNamen() {
        String rueck = "R" + (char) 0xFC + "ckmeldung";
        for (String hauptwort : new String[] {"Berechtigung", "Freiheit", "Wichtigkeit", "Mannschaft", "Funktion",
                "Ergebnis", rueck}) {
            assertEquals(List.of(CARL), werte("Herr " + CARL + " " + hauptwort), "Wort der Laenge "
                    + hauptwort.length());
            assertEquals(List.of(M), werte("Frau " + M + " " + hauptwort));
        }
        assertEquals(List.of(CARL + " " + F), werte("Herr " + CARL + " " + F), "ein zweiter Nachname bleibt dabei");
    }

    // ------------------------------------------------------------------ G-20 (Nachtrag zu T-3 Nr. 5 a)

    @Test
    void bekannteGrenze_G20_eZweiGiltNurAbSechsZeichen_einKurzesWortBleibtImNamen_einLangerNachnameNicht() {
        // Wortbildung zur Laufzeit aus den Bausteinen (Wortlaenge 7 wie ein Nachname auf "ung"): bleibt stehen
        String lang = SynthetischeNamen.VORSILBEN.get(2) + "ung";
        assertEquals(List.of(CARL), werte("Herr " + CARL + " " + lang), "ein siebenstelliges Wort auf ung");
        assertEquals(List.of(CARL), werte("Melder: " + CARL + " " + lang));
        assertEquals(List.of(CARL), werte("Frau " + CARL + " " + lang + " hat angerufen"));
        // genau sechs Zeichen gelten noch als Hauptwort, fuenf nicht mehr
        String sechs = "Ma" + "nung";
        String fuenf = "Na" + "nis";
        assertEquals(6, sechs.length());
        assertEquals(5, fuenf.length());
        assertEquals(List.of(CARL), werte("Herr " + CARL + " " + sechs));
        assertEquals(List.of(CARL + " " + fuenf), werte("Herr " + CARL + " " + fuenf));
        // kuerzere Woerter mit den Endungen bleiben im Namen, laengere nicht
        for (String kurz : new String[] {"Anis", "Heit", "Tion", "Nanis", "Bnung", "Cheit"}) {
            String erwartet = CARL + " " + kurz;
            assertEquals(List.of(erwartet), werte("Herr " + CARL + " " + kurz), "Wortlaenge " + kurz.length());
            assertEquals(List.of(erwartet), werte("Melder: " + CARL + " " + kurz));
        }
    }

    // ------------------------------------------------------------------ G-21 (Nachtrag zu T-3 Nr. 5 c)

    @Test
    void bekannteGrenze_G21_keinAbstandHinterEinemPunkt_keinFund() {
        for (String text : new String[] {"Frau Dr." + F, "Hr." + B, "Herr T." + B, "Dr." + B, "Prof." + T,
            "Fr." + M, "Herr Prof.Dr. " + B, "Kollege Dr." + B}) {
            assertEquals(List.of(), namen(text), "Text der Laenge " + text.length());
        }
        // hinter einem ersten Namenswort ist eine Initiale ohne Abstand kein zweites Wort: nur das erste Wort
        assertEquals(List.of(ANNA), werte("Herr " + ANNA + " T." + B));
        // mit Abstand ist es ein Fund (Gegenprobe)
        assertEquals(List.of(F), werte("Frau Dr. " + F));
        assertEquals(List.of(B), werte("Hr. " + B));
        assertEquals(List.of("T. " + B), werte("Herr T. " + B));
    }

    // ------------------------------------------------------------------ G-22 (Nachtrag zu T-3 Nr. 5 b)

    @Test
    void bekannteGrenze_G22_nurVonVanDeTenTerGehoerenHinterDerAnredeZumNamen() {
        assertEquals(List.of("von " + B), werte("Herr von " + B));
        assertEquals(List.of("van " + B), werte("Frau van " + B));
        assertEquals(List.of("de " + T), werte("Dr. de " + T));
        assertEquals(List.of("ten " + M), werte("Hr. ten " + M));
        assertEquals(List.of("ter " + M), werte("Fr. ter " + M));
        assertEquals(List.of("von " + B), werte("Frau Prof. Dr. med. von " + B));
        // nicht: der, den, vom, zur, zu (gewoehnliche Woerter vor einem Hauptwort)
        for (String partikel : new String[] {"der", "den", "vom", "zur", "zu"}) {
            assertEquals(List.of(), namen("Herr " + partikel + " " + B), "Partikel der Laenge " + partikel.length());
        }
        // nicht hinter Kollege und Kollegin (Kollege von <Firma> ist ein haeufiger Satz)
        assertEquals(List.of(), namen("Kollege von " + B));
        assertEquals(List.of(), namen("Kollegin van " + M));
        // zwei Partikel hintereinander: kein Fund (es wird nur ein Partikel gelesen)
        assertEquals(List.of(), namen("Herr von der " + B));
    }

    // ------------------------------------------------------------------ G-2, G-3, G-7, G-9 mit Rollenwort (T-4)

    @Test
    void bekannteGrenze_G02_dieselbePersonMehrerePlatzhalter_einFreistehendesVorkommenBleibtStehen() {
        String text = "Herr " + B + ". Melder: " + B + ". Herr " + SynthetischeNamen.genitiv(B) + " Konto. Melder: "
                + ANNA + " " + B + ". Ansprechpartner: " + B + ", " + ANNA + ". Danach " + B + ".";
        String ersetzt = new de.skillshield.core.pseudonymize.Pseudonymizer().pseudonymize(text, SCANNER.scan(text))
                .text();
        assertEquals("Herr [[NAME_1]]. Melder: [[NAME_1]]. Herr [[NAME_2]] Konto. Melder: [[NAME_3]]. "
                + "Ansprechpartner: [[NAME_4]]. Danach " + B + ".", ersetzt);
    }

    @Test
    void bekannteGrenze_G03_mitRollenwort_nurDieKommaFormUndNurZweiWoerter() {
        assertEquals(List.of(B + ", " + M), werte("Ansprechpartner: " + B + ", " + M + ", " + T));
        assertEquals(List.of(B), werte("Melder: " + B + "; " + M + "; " + T));
        assertEquals(List.of(), namen(B + "; " + M + "; " + T));
        // hinter einer Initiale gilt die Komma-Form nicht
        assertEquals(List.of("T. " + B), werte("Melder: T. " + B + ", " + ANNA));
    }

    @Test
    void bekannteGrenze_G07_einWerkzeugOderProduktnameHinterDemRollenwortWirdAlsNameGelesen() {
        assertEquals(List.of("Outlook"), werte("Melder: Outlook"));
        assertEquals(List.of("Netzwerk"), werte("Ersteller: Netzwerk"));
        assertEquals(List.of("Jenkins"), werte("Bearbeiter: Jenkins"));
        // die Ausnahmeliste faengt die haeufigen Faelle ab
        assertEquals(List.of(), namen("Melder: Nagios"));
        assertEquals(List.of(), namen("Ersteller: Support-Team"));
    }

    @Test
    void bekannteGrenze_G09_tabelleMarkdownUndFolgezeile_keinFund() {
        for (String text : new String[] {"**Melder:** " + ANNA + " " + F, "| Melder | " + ANNA + " " + F + " |",
            "Melder:\n" + ANNA + " " + F, "Ansprechpartner\n" + ANNA + " " + F, "| Melder: | " + ANNA + " |",
            "Melder:\r\n" + ANNA + " " + F}) {
            assertEquals(List.of(), namen(text), "Text der Laenge " + text.length());
        }
    }
}
