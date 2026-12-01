package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilErkennerHilfen.beschreibe;
import static de.skillshield.core.profil.ProfilErkennerHilfen.erkenner;
import static de.skillshield.core.profil.ProfilErkennerHilfen.erwartet;
import static de.skillshield.core.profil.ProfilErkennerHilfen.genauEinFundUeber;
import static de.skillshield.core.profil.ProfilLeserHilfen.gleich;
import static de.skillshield.core.profil.ProfilLeserHilfen.zeichen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Optionen des Profil-Erkenners (profil-grundlage T-4; AK-27 Stufe, AK-28 Kontext, AK-29 Schreibweise ohne Muster,
 * AK-30 Ausnahmeliste, AK-31 mehrere Abschnitte) und die bekannte Grenze G-5 als Test {@code bekannteGrenze...}.
 * Alle Namen sind erfunden; Meldungen nennen nur Fall-IDs, nie Text oder Profilinhalt.
 */
class ProfilErkennerOptionenTest {

    private static final String ST = "ABR_STAGE";

    private static Recognizer schema() {
        return erkenner("[SCHEMA]", "stufe = sicher", "kontext = Schema", "schreibweise = gross", "wort = ABR_STAGE");
    }

    // ------------------------------------------------------------------ AK-27: Stufe

    @Test
    void ak27_stufe_konfidenzUndStufeJeEintrag() {
        String[][] faelle = {{"sicher", "0.95", "SICHER"}, {"wahrscheinlich", "0.8", "WAHRSCHEINLICH"},
            {"fraglich", "0.5", "FRAGLICH"}};
        for (String[] f : faelle) {
            Recognizer erk = erkenner("[HOST]", "stufe = " + f[0], "wort = Beispielhost");
            List<Finding> funde = erk.detect("Der Beispielhost antwortet.");
            assertEquals(1, funde.size(), "Anzahl " + f[0]);
            assertEquals(f[1], String.valueOf(funde.get(0).confidence()), "Konfidenz " + f[0]);
            assertEquals(ConfidenceLevel.valueOf(f[2]), funde.get(0).level(), "Stufe " + f[0]);
        }
    }

    @Test
    void ak27_ohneStufe_wahrscheinlich() {
        Recognizer erk = erkenner("[HOST]", "wort = Beispielhost");
        List<Finding> funde = erk.detect("Beispielhost");
        assertEquals(0.80, funde.get(0).confidence(), 0.0);
        assertEquals(ConfidenceLevel.WAHRSCHEINLICH, funde.get(0).level());
        assertEquals(ProfilErkenner.WAHRSCHEINLICH, funde.get(0).confidence(), 0.0);
        assertEquals(0.95, ProfilErkenner.SICHER, 0.0);
        assertEquals(0.50, ProfilErkenner.FRAGLICH, 0.0);
    }

    @Test
    void ak27_stufeGiltJeAbschnitt() {
        Recognizer erk = erkenner("[AAA]", "stufe = sicher", "wort = Alpha", "[BBB]", "stufe = fraglich",
                "wort = Beta");
        String text = "Alpha und Beta";
        gleich(List.of(erwartet(text, "Alpha", "AAA", 0.95, "profil-wort"),
                erwartet(text, "Beta", "BBB", 0.5, "profil-wort")), beschreibe(erk.detect(text)),
                "Stufen je Abschnitt");
    }

    // ------------------------------------------------------------------ AK-28: Kontext

    @Test
    void ak28_kontextVorhanden_fundOhneKontextwort() {
        Recognizer erk = schema();
        String tab = "\t";
        String[] positiv = {"Schema ABR_STAGE", "Schema: ABR_STAGE", "schema=ABR_STAGE", "Schema" + tab + ST,
            "SCHEMA = ABR_STAGE", "Schema:ABR_STAGE", "Schema" + " ".repeat(8) + ST, "Satz. Schema ABR_STAGE."};
        for (int i = 0; i < positiv.length; i++) {
            assertTrue(genauEinFundUeber(erk, positiv[i], ST), "AK-28 positiv " + i);
        }
    }

    @Test
    void ak28_kontextFehlendOderFalsch_keinFund() {
        Recognizer erk = schema();
        String[] negativ = {ST, "Datenbankschema ABR_STAGE", "Schema, ABR_STAGE", "Schema \"ABR_STAGE\"",
            "Schema\nABR_STAGE", "Schema\r\nABR_STAGE", "Schema" + " ".repeat(9) + ST, "Schemas ABR_STAGE",
            "Schema - ABR_STAGE", "Schema. ABR_STAGE", "Das Schema ist ABR_STAGE", "Schema x ABR_STAGE",
            "Schema-ABR_STAGE", "ABR_STAGE Schema"};
        for (int i = 0; i < negativ.length; i++) {
            assertEquals(0, erk.detect(negativ[i]).size(), "AK-28 negativ " + i);
        }
    }

    @Test
    void ak28_kontextwortGehoertNichtZumFund_pseudonymisierung() {
        String text = "Verbindung: Schema ABR_STAGE, Tabelle x";
        List<Finding> funde = schema().detect(text);
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        gleich("Verbindung: Schema [[SCHEMA_1]], Tabelle x", p.text(), "AK-28 und AK-46");
        gleich(text, new Reidentifier().restore(p.text(), p.mapping()).text(), "AK-47");
    }

    @Test
    void ak28_mehrereKontextwoerter_jedesWirkt() {
        Recognizer erk = erkenner("[TABELLE]", "kontext = Tabelle, View", "schreibweise = gross", "wort = T_EXPORT");
        assertTrue(genauEinFundUeber(erk, "Tabelle T_EXPORT", "T_EXPORT"), "Tabelle");
        assertTrue(genauEinFundUeber(erk, "view T_EXPORT", "T_EXPORT"), "View");
        assertEquals(0, erk.detect("Sicht T_EXPORT").size(), "anderes Wort");
        assertEquals(0, erk.detect("Tabelle, T_EXPORT").size(), "Komma zwischen Kontext und Fund");
        assertEquals(1, erk.detect("Tabelle, View: T_EXPORT").size(), "das letzte Wort davor ist View");
    }

    @Test
    void ak28_kontextAmTextanfangOderHinterLangemKontextwort() {
        Recognizer erk = schema();
        assertEquals(0, erk.detect("ABR_STAGE Schema").size(), "Fund steht vor dem Kontextwort");
        assertEquals(0, erk.detect("Schema").size(), "nur das Kontextwort");
        assertEquals(1, erk.detect("a b c Schema ABR_STAGE d").size(), "mitten im Text");
    }

    @Test
    void ak28_kontextwortMitUmlautUndGrossschreibung() {
        String w = "Sch" + zeichen(0xE4) + "ma";
        Recognizer erk = erkenner("[SCHEMA]", "kontext = " + w, "wort = ABR_STAGE");
        assertEquals(1, erk.detect("SCH" + zeichen(0xC4) + "MA ABR_STAGE").size(), "Faltung des Kontexts");
        assertEquals(1, erk.detect(w + ": ABR_STAGE").size(), "wie geschrieben");
    }

    @Test
    void kontext_laengstesKontextwortWirktAuchMitErsatzzeichenpaaren() {
        // 64 Zeichen: 64 UTF-16-Einheiten, bzw. 64 Codepoints ausserhalb der Grundebene = 128 Einheiten
        for (String w : List.of("k".repeat(64), zeichen(0x10400).repeat(64))) {
            Recognizer erk = erkenner("[SCHEMA]", "kontext = " + w, "wort = ABR_STAGE");
            assertEquals(1, erk.detect(w + " ABR_STAGE").size(), "laengstes Kontextwort " + w.length());
            assertEquals(0, erk.detect(w + "x ABR_STAGE").size(), "ein Zeichen mehr ist ein anderes Wort");
        }
    }

    @Test
    void kontext_wirktAuchBeiPraefix() {
        Recognizer erk = erkenner("[KONTO]", "kontext = Benutzer", "praefix = svc_");
        assertEquals(1, erk.detect("Benutzer svc_abr").size(), "mit Kontext");
        assertEquals(0, erk.detect("Dienst svc_abr").size(), "ohne Kontext");
    }

    @Test
    void kontext_dasVorigeWortIstEinWortOhneBindestricheAmEnde() {
        Recognizer erk = schema();
        assertEquals(0, erk.detect("Schema- ABR_STAGE").size(), "Bindestrich trennt Kontext und Fund");
        assertEquals(1, erk.detect("-Schema ABR_STAGE").size(), "Bindestrich vor dem Kontextwort");
    }

    // ------------------------------------------------------------------ AK-29: Schreibweise

    @Test
    void ak29_egal_praefixTrifftAlleSchreibweisen() {
        Recognizer erk = erkenner("[HOST]", "schreibweise = egal", "praefix = srv-");
        for (String w : List.of("srv-a", "SRV-APP07", "Srv-A", "sRv-x")) {
            assertTrue(genauEinFundUeber(erk, "Host " + w + " ok", w), "AK-29 egal " + w.length());
        }
        assertEquals(0, erk.detect("SRV-").size(), "Praefix allein");
    }

    @Test
    void ak29_gross_wortNurInGrossbuchstaben() {
        Recognizer erk = erkenner("[SCHEMA]", "schreibweise = gross", "wort = ABR_STAGE");
        assertTrue(genauEinFundUeber(erk, "x ABR_STAGE y", ST), "ABR_STAGE");
        assertEquals(0, erk.detect("abr_stage").size(), "abr_stage");
        assertEquals(0, erk.detect("Abr_Stage").size(), "Abr_Stage");
    }

    @Test
    void ak29_gross_praefixPruftDasGanzeWort() {
        Recognizer erk = erkenner("[TABELLE]", "schreibweise = gross", "praefix = T_");
        assertTrue(genauEinFundUeber(erk, "x T_EXPORT_QUEUE y", "T_EXPORT_QUEUE"), "T_EXPORT_QUEUE");
        assertTrue(genauEinFundUeber(erk, "x T_ABC-1 y", "T_ABC-1"), "T_ABC-1 mit Ziffer und Bindestrich");
        assertEquals(0, erk.detect("T_Shirt").size(), "T_Shirt");
        assertEquals(0, erk.detect("t_ABC").size(), "kleines Praefix");
    }

    @Test
    void ak29_genau_praefixWieGeschrieben() {
        Recognizer erk = erkenner("[GRUPPE]", "praefix = GG-");
        assertTrue(genauEinFundUeber(erk, "x GG-ABR-Export-Lesen y", "GG-ABR-Export-Lesen"), "wie geschrieben");
        assertEquals(0, erk.detect("gg-abr").size(), "gg-abr");
    }

    @Test
    void ak29_egalMitUmlauten_ohneMusterteil() {
        String wort = "Gr" + zeichen(0xF6) + zeichen(0xDF) + "enordnung";
        Recognizer erk = erkenner("[BEGRIFF]", "schreibweise = egal", "wort = " + wort);
        assertEquals(1, erk.detect("gr" + zeichen(0xF6) + zeichen(0xDF) + "enordnung").size(), "kleingeschrieben");
        assertEquals(0, erk.detect("GR" + zeichen(0xD6) + "SSENORDNUNG").size(), "SS statt scharfem S");
    }

    @Test
    void ak29_egalGiltJeAbschnitt_nachbarabschnittBleibtGenau() {
        Recognizer erk = erkenner("[AAA]", "schreibweise = egal", "wort = Alpha", "[BBB]", "wort = Beta");
        assertEquals(1, erk.detect("ALPHA").size(), "egal");
        assertEquals(0, erk.detect("BETA").size(), "genau");
        assertEquals(1, erk.detect("Beta").size(), "genau wie geschrieben");
    }

    // ------------------------------------------------------------------ AK-30: Ausnahmeliste

    @Test
    void ak30_ausser_wirdAusdruecklichAusgenommen_auchGefaltet() {
        Recognizer erk = erkenner("[KONTO]", "schreibweise = egal", "praefix = svc_", "ausser = svc_test, svc_demo");
        assertEquals(0, erk.detect("svc_test").size(), "svc_test");
        assertEquals(0, erk.detect("SVC_TEST").size(), "SVC_TEST");
        assertEquals(0, erk.detect("Svc_Demo").size(), "Svc_Demo");
        assertEquals(1, erk.detect("svc_abr_export").size(), "svc_abr_export");
        assertEquals(1, erk.detect("svc_tests").size(), "ganzes Wort, svc_tests ist nicht svc_test");
    }

    @Test
    void ak30_ausser_auchMitSchreibweiseGenauGiltOhneBeachtungDerSchreibweise() {
        Recognizer erk = erkenner("[KONTO]", "praefix = svc_", "ausser = svc_test");
        assertEquals(0, erk.detect("svc_test").size(), "svc_test");
        assertEquals(1, erk.detect("svc_abr_export").size(), "svc_abr_export");
    }

    @Test
    void ak30_ausser_wirktNurImEigenenAbschnitt() {
        Recognizer erk = erkenner("[AAA]", "praefix = svc_", "ausser = svc_test", "[BBB]", "wort = svc_test");
        String text = "Konto svc_test und svc_abr";
        gleich(List.of(erwartet(text, "svc_test", "BBB", 0.8, "profil-wort"),
                erwartet(text, "svc_abr", "AAA", 0.8, "profil-praefix")), beschreibe(erk.detect(text)),
                "Ausnahme nur im eigenen Abschnitt");
    }

    @Test
    void ak30_ausserMitKontext_beidesMussStimmen() {
        Recognizer erk = erkenner("[SCHEMA]", "kontext = Schema", "ausser = ABR_X", "wort = ABR_X", "wort = ABR_Y");
        assertEquals(0, erk.detect("Schema ABR_X").size(), "Ausnahme gewinnt");
        assertEquals(1, erk.detect("Schema ABR_Y").size(), "Kontext und keine Ausnahme");
        assertEquals(0, erk.detect("ABR_Y").size(), "ohne Kontext");
    }

    // ------------------------------------------------------------------ AK-31: mehrere Abschnitte

    @Test
    void ak31_zweiAbschnitteDasselbeWort_genauEinFund_hoehereKonfidenzGewinnt() {
        Recognizer erk = erkenner("[AAA]", "stufe = fraglich", "praefix = svc_", "[BBB]", "stufe = sicher",
                "wort = svc_x");
        String text = "Konto svc_x aktiv";
        gleich(List.of(erwartet(text, "svc_x", "BBB", 0.95, "profil-wort")), beschreibe(erk.detect(text)),
                "hoehere Konfidenz");
    }

    @Test
    void ak31_gleicheKonfidenz_typnameAlphabetischEntscheidet_unabhaengigVonDerReihenfolge() {
        Recognizer ab = erkenner("[ZZZ]", "praefix = svc_", "[AAA]", "praefix = svc_a");
        Recognizer ba = erkenner("[AAA]", "praefix = svc_a", "[ZZZ]", "praefix = svc_");
        String text = "Konto svc_ab aktiv";
        List<String> erwartung = List.of(erwartet(text, "svc_ab", "AAA", 0.8, "profil-praefix"));
        gleich(erwartung, beschreibe(ab.detect(text)), "Reihenfolge 1");
        gleich(erwartung, beschreibe(ba.detect(text)), "Reihenfolge 2");
    }

    @Test
    void ak31_zweiVerschiedeneEintraege_jeEinFund_platzhalterNachZeichenfolge() {
        Recognizer erk = erkenner("[GRUPPE]", "stufe = sicher", "praefix = GG-", "[KONTO]", "praefix = svc_");
        String text = "GG-A, GG-B, svc_a, GG-A";
        List<Finding> funde = erk.detect(text);
        assertEquals(4, funde.size(), "vier Funde");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        gleich("[[GRUPPE_1]], [[GRUPPE_2]], [[KONTO_3]], [[GRUPPE_1]]", p.text(), "AK-31 Platzhalter");
    }

    @Test
    void ak31_jedePositionBleibtGeschuetzt_keinWortGehtVerloren() {
        Recognizer erk = erkenner("[AAA]", "stufe = fraglich", "praefix = x_", "[BBB]", "stufe = sicher",
                "praefix = x_a");
        String text = "x_a x_b x_ax";
        List<Finding> funde = erk.detect(text);
        assertEquals(3, funde.size(), "ein Fund je Wort");
        // x_a hat nach x_a kein weiteres Zeichen, trifft das Praefix x_a also nicht; x_ax trifft beide Praefixe
        assertEquals("AAA", funde.get(0).type().name());
        assertEquals("AAA", funde.get(1).type().name());
        assertEquals("BBB", funde.get(2).type().name());
    }

    @Test
    void kombination_alleOptionenZusammen() {
        Recognizer erk = erkenner("[SCHEMA]", "anzeige = Datenbankschema", "stufe = fraglich",
                "kontext = Schema, Tabelle", "schreibweise = egal", "ausser = abr_alt", "praefix = abr_");
        String text = "Schema ABR_NEU, Tabelle abr_x, Schema ABR_ALT, abr_y, Tabelle: Abr_";
        List<Finding> funde = erk.detect(text);
        gleich(List.of(erwartet(text, "ABR_NEU", "SCHEMA", 0.5, "profil-praefix"),
                erwartet(text, "abr_x", "SCHEMA", 0.5, "profil-praefix")), beschreibe(funde),
                "alle Optionen");
    }

    // ------------------------------------------------------------------ bekannte Grenze G-5

    /** G-5: Ein Wert an einer zweiten Stelle ohne Kontext bleibt dort stehen, wenn sein Eintrag Kontext verlangt. */
    @Test
    void bekannteGrenze_G5_zweiteStelleOhneKontextBleibtStehen_ohneKontextTrifftJedesVorkommen() {
        String text = "Schema ABR_STAGE wurde angelegt. Spaeter wird ABR_STAGE geleert.";
        List<Finding> funde = schema().detect(text);
        assertEquals(1, funde.size(), "nur die Stelle mit Kontext");
        assertEquals(text.indexOf(ST), funde.get(0).start(), "erste Stelle");
        Recognizer ohne = erkenner("[SCHEMA]", "schreibweise = gross", "wort = ABR_STAGE");
        assertEquals(2, ohne.detect(text).size(), "ohne kontext: jedes Vorkommen");
    }
}
