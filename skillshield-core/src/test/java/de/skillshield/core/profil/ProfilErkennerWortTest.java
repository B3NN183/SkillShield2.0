package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilErkennerHilfen.beschreibe;
import static de.skillshield.core.profil.ProfilErkennerHilfen.erkenner;
import static de.skillshield.core.profil.ProfilErkennerHilfen.erwartet;
import static de.skillshield.core.profil.ProfilErkennerHilfen.genauEinFundUeber;
import static de.skillshield.core.profil.ProfilErkennerHilfen.profilA;
import static de.skillshield.core.profil.ProfilLeserHilfen.MARKE;
import static de.skillshield.core.profil.ProfilLeserHilfen.datei;
import static de.skillshield.core.profil.ProfilLeserHilfen.gleich;
import static de.skillshield.core.profil.ProfilLeserHilfen.lesen;
import static de.skillshield.core.profil.ProfilLeserHilfen.zeichen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Wort und Praefix im Profil-Erkenner (profil-grundlage T-4; AK-23 bis AK-25, AK-32, AK-33 ohne Muster, AK-46,
 * AK-47) und die bekannten Grenzen G-3, G-4 und G-11 als Tests {@code bekannteGrenze...}. Alle Namen sind erfunden;
 * Meldungen nennen nur Fall-IDs, nie Text oder Profilinhalt. Umlaute und Sonderzeichen entstehen ueber Codepoints.
 */
class ProfilErkennerWortTest {

    private static final String AV = "ArvisPro";

    // ------------------------------------------------------------------ AK-23: erster Beleg

    @Test
    void ak23_wortliste_genauEinFundMitTypQuelleStufe() {
        String text = "Seit dem Update auf Version 4.2 von ArvisPro kann der Export nicht laufen.";
        List<Finding> funde = profilA().detect(text);
        gleich(List.of(erwartet(text, AV, "PROGRAMM", 0.95, "profil-wort")), beschreibe(funde), "AK-23 Fund");
        assertEquals(AV, funde.get(0).originalValue());
        assertEquals("SICHER", funde.get(0).level().name());
    }

    @Test
    void ak23_pseudonymisiert_vonPlatzhalterKann() {
        String text = "Seit dem Update auf Version 4.2 von ArvisPro kann der Export nicht laufen.";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, profilA().detect(text));
        gleich("Seit dem Update auf Version 4.2 von [[PROGRAMM_1]] kann der Export nicht laufen.", p.text(),
                "AK-23 Text");
        gleich(text, new Reidentifier().restore(p.text(), p.mapping()).text(), "AK-47 Roundtrip");
    }

    @Test
    void ak23_zweiStellenGleicheSchreibweise_zweiFundeBeideGleicherPlatzhalter() {
        String text = "ArvisPro startet, danach beendet sich ArvisPro.";
        List<Finding> funde = profilA().detect(text);
        assertEquals(2, funde.size(), "zwei Funde");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        gleich("[[PROGRAMM_1]] startet, danach beendet sich [[PROGRAMM_1]].", p.text(), "AK-23 zwei Stellen");
        gleich(text, new Reidentifier().restore(p.text(), p.mapping()).text(), "AK-47 Roundtrip zwei Stellen");
    }

    // ------------------------------------------------------------------ AK-24: ganze Woerter

    @Test
    void ak24_ganzeWoerter_genauEinFundUeberDasWort() {
        Recognizer erk = profilA();
        String lq = zeichen(0x201E);
        String rq = zeichen(0x201C);
        String[][] faelle = {
            {"24-a", "ArvisPro"}, {"24-b", "(ArvisPro)"}, {"24-c", lq + AV + rq}, {"24-d", "ArvisPro."},
            {"24-e", "ArvisPro,"}, {"24-f", "ArvisPro-"}, {"24-g", "ArvisPro.exe"}, {"24-h", "ArvisPro/logs"},
            {"24-i", "ArvisPro startet"}, {"24-j", "Es startet ArvisPro"}, {"24-k", "a ArvisPro; b"},
            {"24-l", "-ArvisPro"}, {"24-m", "--ArvisPro--"}, {"24-n", "x\tArvisPro\ty"}, {"24-o", "x\nArvisPro\ny"}};
        for (String[] f : faelle) {
            assertTrue(genauEinFundUeber(erk, f[1], AV), f[0]);
        }
    }

    @Test
    void ak24_keinFundBeiTeilwoertern() {
        Recognizer erk = profilA();
        String[] negativ = {"ArvisPros", "MyArvisPro", "ArvisPro2", "ArvisPro_x", "ArvisPro-Server", "arvispro",
            "Arvis Pro", "ArvisPr", "Arvis", "xArvisPro", "ArvisPro" + zeichen(0xE4), "ArvisPro" + zeichen(0x0301),
            "ArvisPro" + zeichen(0x1D400)};
        for (int i = 0; i < negativ.length; i++) {
            assertEquals(0, erk.detect(negativ[i]).size(), "AK-24 negativ " + i);
            assertEquals(0, erk.detect("a " + negativ[i] + " b").size(), "AK-24 negativ im Satz " + i);
        }
    }

    @Test
    void ak24_ersatzzeichenpaare_fundBeginntUndEndetNieMittendrin() {
        Recognizer erk = profilA();
        String emoji = zeichen(0x1F600);
        for (String text : List.of(emoji + AV + emoji, emoji + emoji + AV, AV + emoji + emoji, emoji + " " + AV,
                zeichen(0x1D11E) + AV + zeichen(0x1D11E))) {
            List<Finding> funde = erk.detect(text);
            assertEquals(1, funde.size(), "AK-24 Emoji Anzahl");
            Finding f = funde.get(0);
            assertEquals(AV, f.originalValue(), "AK-24 Emoji Wert");
            assertFalse(f.start() > 0 && Character.isLowSurrogate(text.charAt(f.start())), "Start mitten im Paar");
            assertFalse(f.end() < text.length() && Character.isLowSurrogate(text.charAt(f.end())),
                    "Ende mitten im Paar");
        }
    }

    @Test
    void ak24_wortMitZeichenAusserhalbDerGrundebene_fundOhneZerschneiden() {
        String langes = zeichen(0x10400) + "ab";
        Recognizer erk = erkenner("[SUPP]", "wort = " + langes);
        String text = "x " + langes + " y";
        List<Finding> funde = erk.detect(text);
        assertEquals(1, funde.size(), "Anzahl");
        assertEquals(2, funde.get(0).start(), "Start");
        assertEquals(2 + langes.length(), funde.get(0).end(), "Ende");
        assertEquals(0, erk.detect(zeichen(0x10400) + "abc").size(), "ein Zeichen mehr");
    }

    @Test
    void kombinierendeZeichenGehoerenZumWort() {
        Recognizer erk = erkenner("[HOST]", "wort = Cafe");
        assertEquals(0, erk.detect("Cafe" + zeichen(0x0301) + " x").size(), "Akzent haengt am Wort");
        assertEquals(1, erk.detect("Cafe x").size(), "ohne Akzent");
    }

    // ------------------------------------------------------------------ AK-25: Praefix

    @Test
    void ak25_praefix_fundUeberDasGanzeWort() {
        Recognizer erk = erkenner("[KONTO]", "stufe = sicher", "praefix = svc_");
        for (String w : List.of("svc_abr_export", "svc_x", "svc_1", "svc_abr-export")) {
            String text = "Dienst " + w + " laeuft";
            gleich(List.of(erwartet(text, w, "KONTO", 0.95, "profil-praefix")), beschreibe(erk.detect(text)),
                    "AK-25 positiv " + w.length());
        }
    }

    @Test
    void ak25_praefix_keinFundBeiNurPraefixOderAnderemAnfang() {
        Recognizer erk = erkenner("[KONTO]", "stufe = sicher", "praefix = svc_");
        for (String w : List.of("svc_", "xsvc_a", "SVC_a", "svc", "svc-a", "-svc")) {
            assertEquals(0, erk.detect("Dienst " + w + " laeuft").size(), "AK-25 negativ " + w.length());
        }
        assertEquals(0, erk.detect("svc_").size(), "AK-25 am Textende");
    }

    @Test
    void praefix_mitBindestrichUndZweiZeichen() {
        Recognizer erk = erkenner("[GRUPPE]", "praefix = GG-", "praefix = ab");
        gleich(List.of(erwartet("GG-ABR-Export-Lesen", "GG-ABR-Export-Lesen", "GRUPPE", 0.8, "profil-praefix")),
                beschreibe(erk.detect("GG-ABR-Export-Lesen")), "Praefix mit Bindestrich");
        assertEquals(0, erk.detect("GG-").size(), "GG- allein");
        assertEquals(0, erk.detect("gg-abr").size(), "falsche Schreibweise");
        assertEquals(1, erk.detect("abc").size(), "zwei Zeichen reichen");
        assertEquals(0, erk.detect("ab").size(), "ab allein");
    }

    @Test
    void praefix_mehrereLaengenImSelbenAbschnitt_einKandidatJeWort() {
        Recognizer erk = erkenner("[KONTO]", "praefix = svc_", "praefix = svc_abr", "praefix = svc_abr_e");
        List<Finding> funde = erk.detect("svc_abr_export");
        assertEquals(1, funde.size(), "ein Fund trotz drei Praefixen");
        assertEquals("profil-praefix", funde.get(0).source());
    }

    @Test
    void praefix_laengeInCodepoints_ueberErsatzzeichenpaar() {
        String p = zeichen(0x10400) + zeichen(0x10401);
        Recognizer erk = erkenner("[SUPP]", "praefix = " + p);
        assertEquals(1, erk.detect(p + "x").size(), "zwei Codepoints als Praefix");
        assertEquals(0, erk.detect(p).size(), "das Praefix allein");
    }

    @Test
    void wortHatVorrangVorPraefixImSelbenAbschnitt() {
        Recognizer erk = erkenner("[KONTO]", "wort = svc_abr", "praefix = svc_");
        gleich(List.of(erwartet("svc_abr", "svc_abr", "KONTO", 0.8, "profil-wort")),
                beschreibe(erk.detect("svc_abr")), "Wort vor Praefix");
        gleich(List.of(erwartet("svc_abrx", "svc_abrx", "KONTO", 0.8, "profil-praefix")),
                beschreibe(erk.detect("svc_abrx")), "Praefix bei laengerem Wort");
    }

    // ------------------------------------------------------------------ AK-32, AK-46: Quelle, Typ, Platzhalter

    @Test
    void ak32_typUndQuelleJeArt_platzhalterMitTypname() {
        Recognizer erk = erkenner("[PROGRAMM]", "wort = ArvisPro", "[KONTO]", "praefix = svc_");
        String text = "Der Dienst svc_abr nutzt ArvisPro.";
        List<Finding> funde = erk.detect(text);
        gleich(List.of(erwartet(text, "svc_abr", "KONTO", 0.8, "profil-praefix"),
                erwartet(text, AV, "PROGRAMM", 0.8, "profil-wort")), beschreibe(funde), "AK-32 Funde");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        gleich("Der Dienst [[KONTO_1]] nutzt [[PROGRAMM_2]].", p.text(), "AK-32 und AK-46 Platzhalter");
        gleich(text, new Reidentifier().restore(p.text(), p.mapping()).text(), "AK-47");
    }

    @Test
    void ak46_strukturerhaltung_nurDasWortWirdErsetzt() {
        String text = "Schema:\tArvisPro,\r\n(ArvisPro);\n  \"ArvisPro\"  Ende";
        List<Finding> funde = profilA().detect(text);
        assertEquals(3, funde.size(), "drei Funde");
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        gleich("Schema:\t[[PROGRAMM_1]],\r\n([[PROGRAMM_1]]);\n  \"[[PROGRAMM_1]]\"  Ende", p.text(), "AK-46");
        gleich(text, new Reidentifier().restore(p.text(), p.mapping()).text(), "AK-47");
    }

    @Test
    void gleicheZeichenfolgeGleicherPlatzhalter_verschiedeneVerschieden() {
        Recognizer erk = erkenner("[GRUPPE]", "praefix = GG-");
        String text = "GG-A und GG-B und GG-A";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, erk.detect(text));
        gleich("[[GRUPPE_1]] und [[GRUPPE_2]] und [[GRUPPE_1]]", p.text(), "AK-31 Platzhalter");
    }

    // ------------------------------------------------------------------ AK-33: Randfaelle

    @Test
    void ak33_leerUndLeerraum_leereListe() {
        Recognizer erk = profilA();
        for (String t : List.of("", " ", "   ", "\n", "\t \r\n", "---", "- -", "...")) {
            assertEquals(List.of(), erk.detect(t), "AK-33 leer " + t.length());
        }
    }

    @Test
    void ak33_null_nullPointerExceptionMitMeldungText() {
        NullPointerException e = assertThrows(NullPointerException.class, () -> profilA().detect(null));
        assertEquals("text", e.getMessage());
    }

    @Test
    void ak33_gleicherTextGleicheListe_sortiertUeberlappungsfreiTeilstringInvariante() {
        Recognizer erk = erkenner("[PROGRAMM]", "stufe = sicher", "wort = ArvisPro", "[KONTO]", "praefix = svc_",
                "[HOST]", "schreibweise = egal", "praefix = srv-");
        String text = "svc_a ArvisPro SRV-B (svc_c) ArvisPro; srv-d,svc_e -ArvisPro-";
        List<Finding> erste = erk.detect(text);
        assertEquals(8, erste.size(), "Zahl der Funde");
        gleich(erste, erk.detect(text), "gleicher Text gleiche Liste");
        assertTrue(ProfilErkennerHilfen.wohlgeformt(text, erste), "Invarianten");
    }

    @Test
    void ak33_wortVon256ZeichenIstMoeglich_257IstKeinFund() {
        Recognizer erk = erkenner("[ABC]", "praefix = AB");
        assertEquals(1, erk.detect("AB" + "x".repeat(254)).size(), "256 Zeichen");
        assertEquals(0, erk.detect("AB" + "x".repeat(255)).size(), "257 Zeichen");
        assertEquals(0, erk.detect("AB" + "x".repeat(300)).size(), "302 Zeichen");
    }

    @Test
    void ak33_wortGrenzeZaehltUtf16() {
        // 128 Codepoints ausserhalb der Grundebene sind 256 UTF-16-Einheiten, 129 sind 258
        String c = zeichen(0x10400);
        Recognizer erk = erkenner("[ABC]", "praefix = AB");
        assertEquals(1, erk.detect("AB" + c.repeat(127)).size(), "254 + 2 = 256 Einheiten");
        assertEquals(0, erk.detect("AB" + c.repeat(128)).size(), "258 Einheiten");
    }

    @Test
    void erkenner_toStringNenntNurDieZahlDerAbschnitte() {
        Recognizer erk = erkenner("[A]", "wort = " + MARKE, "[B]", "praefix = " + MARKE);
        assertEquals("ProfilErkenner[abschnitte=2]", erk.toString());
    }

    @Test
    void erkenner_nurImZustandGeladen() {
        assertThrows(IllegalStateException.class, () -> ProfilZustand.keinProfil().erkenner());
        ProfilZustand fehlerhaft = lesen(datei("wort = " + MARKE));
        IllegalStateException e = assertThrows(IllegalStateException.class, fehlerhaft::erkenner);
        assertEquals("kein Erkenner", e.getMessage());
        ProfilZustand geladen = lesen(datei("[A]", "wort = " + MARKE));
        assertSame(geladen.erkenner(), geladen.erkenner(), "derselbe Erkenner");
        assertEquals(ProfilZustand.Art.GELADEN, geladen.art());
    }

    @Test
    void profilOhneEintraegeLiefertKeinenFund() {
        ProfilZustand nurKopf = lesen(datei());
        assertEquals(0, nurKopf.erkenner().detect("ArvisPro svc_a T_X").size(), "nur Kopf");
        // Umgestellt durch profil-grundlage T-5: Muster werden ausgewertet (in T-4 lieferten sie keinen Fund).
        Recognizer erk = erkenner("[ROLLE]", "muster = ABR_*_RW");
        assertEquals(1, erk.detect("ABR_Sachbearbeitung_RW").size(), "Muster ab T-5 aktiv");
    }

    @Test
    void marke_inFundenUndErkennerAusgabenNurImFundwert() {
        Recognizer erk = erkenner("[MARKE]", "wort = " + MARKE);
        String text = "x " + MARKE + " y";
        List<Finding> funde = erk.detect(text);
        assertEquals(1, funde.size(), "Fund");
        assertFalse(funde.get(0).toString().contains(MARKE), "Finding.toString");
        assertFalse(erk.toString().contains(MARKE), "Erkenner.toString");
        assertFalse(lesen(datei("[A]", "wort = " + MARKE)).toString().contains(MARKE), "Zustand.toString");
    }

    // ------------------------------------------------------------------ bekannte Grenzen G-3, G-4, G-11

    /** G-3: Woerter ueber 256 Zeichen sind nie ein Fund (auch wenn der Eintrag sonst passt). */
    @Test
    void bekannteGrenze_G3_woerterUeber256ZeichenSindNieEinFund() {
        Recognizer erk = erkenner("[ABC]", "praefix = AB", "wort = Langwort");
        assertEquals(0, erk.detect("AB" + "x".repeat(300)).size(), "Praefix, 302 Zeichen");
        assertEquals(0, erk.detect("a " + "Langwort" + "y".repeat(260) + " b").size(), "Wort plus Anhang");
        assertEquals(1, erk.detect("a Langwort b").size(), "kurzes Wort bleibt Fund");
        // Ein Wort ueber 256 Zeichen ist nie ein Fund und steht als vorheriges Wort nie in der Kontextmenge
        // (Kontextwoerter haben hoechstens 64 Zeichen); die Grenze von 128 UTF-16-Einheiten im Erkenner ist nur
        // eine Abkuerzung dafuer.
        Recognizer mitKontext = erkenner("[SCHEMA]", "kontext = Schema", "wort = ABR_STAGE");
        assertEquals(0, mitKontext.detect("Schema" + "x".repeat(300) + " ABR_STAGE").size(), "langes Vorwort");
    }

    /** G-4: Der Fund endet am ersten Nicht-Wortzeichen; Bindestrich gehoert zum Wort. */
    @Test
    void bekannteGrenze_G4_fundEndetAmErstenNichtWortzeichen() {
        Recognizer host = erkenner("[HOST]", "schreibweise = egal", "praefix = dbsrv-");
        String text = "Verbindung zu dbsrv-ora01.kvbsp.local aufgebaut";
        List<Finding> funde = host.detect(text);
        assertEquals(1, funde.size(), "ein Fund");
        assertEquals("dbsrv-ora01", funde.get(0).originalValue(), "nur der Teil bis zum Punkt");
        assertEquals(text.indexOf("dbsrv-ora01") + "dbsrv-ora01".length(), funde.get(0).end(), "Ende vor dem Punkt");
        // ArvisPro-Server wird von wort = ArvisPro nicht erfasst; dafuer gaebe es muster = ArvisPro-*
        assertEquals(0, profilA().detect("Der ArvisPro-Server laeuft").size(), "ArvisPro-Server");
    }

    /** G-11, gemessene Unicode-Faelle (siehe Javadoc von ProfilErkenner): wer trifft bei egal, wer nicht. */
    @Test
    void bekannteGrenze_G11_gemesseneUnicodeFaelle() {
        Recognizer kilo = erkenner("[B]", "schreibweise = egal", "wort = Kilo");
        assertEquals(1, kilo.detect(zeichen(0x212A) + "ilo").size(), "Kelvin-Zeichen trifft k");
        Recognizer iris = erkenner("[B]", "schreibweise = egal", "wort = Iris");
        assertEquals(1, iris.detect(zeichen(0x130) + "ris").size(), "I mit Punkt trifft i");
        assertEquals(0, iris.detect(zeichen(0x131) + "ris").size(), "punktloses i trifft nicht");
        Recognizer strasse = erkenner("[B]", "schreibweise = egal", "wort = Stra" + zeichen(0xDF) + "e");
        assertEquals(1, strasse.detect("STRA" + zeichen(0x1E9E) + "E").size(), "grosses scharfes S trifft");
        assertEquals(0, strasse.detect("STRASSE").size(), "SS trifft nicht");
        Recognizer sonne = erkenner("[B]", "schreibweise = egal", "wort = sonne");
        assertEquals(0, sonne.detect(zeichen(0x17F) + "onne").size(), "langes s trifft nicht");
        Recognizer sigma = erkenner("[B]", "schreibweise = egal", "wort = ma" + zeichen(0x3C3));
        assertEquals(1, sigma.detect("MA" + zeichen(0x3A3)).size(), "grosses Sigma trifft");
        assertEquals(0, sigma.detect("ma" + zeichen(0x3C2)).size(), "Schluss-Sigma trifft nicht");
        String eAkut = "Caf" + zeichen(0xE9);
        String eZerlegt = "Cafe" + zeichen(0x301);
        assertEquals(0, erkenner("[B]", "wort = " + eAkut).detect(eZerlegt).size(), "NFC gegen NFD bei genau");
        assertEquals(0, erkenner("[B]", "schreibweise = egal", "wort = " + eAkut).detect(eZerlegt).size(),
                "NFC gegen NFD bei egal");
        Recognizer alpha = erkenner("[B]", "schreibweise = egal", "wort = Alpha");
        String breit = zeichen(0xFF21) + zeichen(0xFF4C) + zeichen(0xFF50) + zeichen(0xFF48) + zeichen(0xFF41);
        assertEquals(0, alpha.detect(breit).size(), "Vollbreitenzeichen treffen nicht");
    }

    /** G-11: {@code egal} ist einfache Kleinschreibung je Codepoint; das scharfe S bleibt, es ist nicht SS. */
    @Test
    void bekannteGrenze_G11_egalIstEinfacheKleinschreibung_scharfesSBleibt() {
        String ss = zeichen(0xDF);
        String ae = zeichen(0xC4);
        String oe = zeichen(0xD6);
        String wort = "Gr" + zeichen(0xF6) + ss + "enordnung";
        Recognizer erk = erkenner("[BEGRIFF]", "schreibweise = egal", "wort = " + wort);
        assertEquals(1, erk.detect("a gr" + zeichen(0xF6) + ss + "enordnung b").size(), "kleingeschrieben");
        assertEquals(1, erk.detect("a GR" + oe + ss + "ENORDNUNG b").size(), "gross mit scharfem S");
        assertEquals(0, erk.detect("a GR" + oe + "SSENORDNUNG b").size(), "SS ist nicht das scharfe S");
        assertEquals(0, erk.detect("a Gr" + zeichen(0xF6) + "ssenordnung b").size(), "ss ist nicht das scharfe S");
        // grosses I mit Punkt (U+0130) wird zu i; keine Locale, keine Sonderfaelle
        Recognizer iris = erkenner("[BEGRIFF]", "schreibweise = egal", "wort = Iris");
        assertEquals(1, iris.detect(zeichen(0x130) + "ris").size(), "U+0130 faltet zu i");
        assertEquals(1, iris.detect("IRIS").size(), "IRIS");
        assertEquals(0, iris.detect(zeichen(0x131) + "ris").size(), "punktloses i faltet nicht zu i");
        assertEquals(0, iris.detect("Ir" + ae + "s").size(), "anderer Buchstabe");
    }
}
