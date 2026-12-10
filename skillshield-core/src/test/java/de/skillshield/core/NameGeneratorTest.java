package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.NameGrenzlastEingaben.Eingabe;
import de.skillshield.core.NamePositivGenerator.Text;
import de.skillshield.core.NamePositivKorpus.Erwartung;
import de.skillshield.core.NamePruefstand.Status;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScannerStandName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand der Generatoren und der Grenzlast-Eingaben (Plan personennamen-erkennung, Kapitel 7.3, T-2; Anforderung
 * AK-21, AK-23, AK-30): zwei Negativ-Laeufe und ein Positiv-Lauf zu je 100 000 Texten, die Wortliste und die 14
 * Grenzlast-Eingaben mit ihren Formeln.
 *
 * <p>Jeder Lauf ist deterministisch, ein kurzer Lauf ist Praefix des laengeren, Siegel sichern Seeds, Listen und die
 * Reihenfolge der Zufallsaufrufe. Gegen die Referenzlesung ({@link NamePruefstand#referenz(String)}, die Attrappe
 * eines richtigen Erkenners) liefern die Negativ-Laeufe 0 Funde und der Positiv-Lauf in 100 Prozent genau einen Fund
 * ueber die ganze Namensfolge. Gegen {@code standard()} gilt dasselbe fuer die Texte, deren Quelle den Status
 * {@code AKTIV} hat (Stand T-2: keine); die Negativ-Laeufe gelten immer. Die Zahl der Funde der Grenzlast-Eingaben
 * folgt den Formeln aus {@link NameGrenzlastEingaben}; die Referenzlesung rechnet sie nach. Meldungen nennen nur
 * Indizes und Zahlen, nie einen Text. Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3).
 */
class NameGeneratorTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    static final String SIEGEL_WORTLISTE = "f319f210";
    static final String SIEGEL_NEGATIV_WORT_KURZ = "cfe14743";
    static final String SIEGEL_NEGATIV_WORT_VOLL = "55636e1e";
    static final String SIEGEL_NEGATIV_VERLETZT_KURZ = "1756027f";
    static final String SIEGEL_NEGATIV_VERLETZT_VOLL = "96517410";
    static final String SIEGEL_POSITIV_KURZ = "6f6522fc";
    static final String SIEGEL_POSITIV_VOLL = "beeb6c12";
    static final String SIEGEL_GRENZLAST = "62817f13";

    /** Zahl der Woerter der Wortliste und der grossgeschriebenen darunter (Istwerte). */
    static final int WOERTER_IST = 371;
    static final int WOERTER_GROSS_IST = 265;

    /** Saetze je Art (Istwerte, Reihenfolge der Konstanten). */
    static final List<Integer> NEGATIV_WORT_JE_ART_IST = List.of(16726, 16760, 16543, 16697, 16748, 16526);
    static final List<Integer> NEGATIV_VERLETZT_JE_ART_IST = List.of(7617, 7754, 7655, 7747, 7749, 7713, 7869, 7545,
            7725, 7759, 7468, 7701, 7698);
    static final List<Integer> POSITIV_JE_ART_IST = List.of(10946, 11157, 11260, 11305, 11011, 11136, 11102, 11113,
            10970);

    /** Funde von {@code ALT} (alle Typen) auf den Laeufen (Istwerte, Stand vor dem Feature). */
    static final int NEGATIV_ALT_FUNDE_IST = 17588;
    static final int POSITIV_ALT_FUNDE_IST = 0;

    /** Treffer der naiven Gegenproben auf den Negativ-Laeufen (Istwerte, Zahl der Saetze). */
    static final int NEGATIV_NAIV_AUSLOESER_IST = 21677;
    static final int NEGATIV_NAIV_GROSS_IST = 197241;

    // ------------------------------------------------------------------ Hilfen

    private static List<String> positivTexte(List<Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (Text t : texte) {
            liste.add(t.text());
        }
        return liste;
    }

    private static List<Integer> alsListe(int[] zahlen) {
        return Arrays.stream(zahlen).boxed().toList();
    }

    private static List<Finding> erwartung(Text t) {
        List<Finding> liste = new ArrayList<>();
        for (Erwartung e : t.funde()) {
            liste.add(e.finding(t.text()));
        }
        return liste;
    }

    private static String siegelTexte(List<Text> texte, int n) {
        List<String> liste = new ArrayList<>(n);
        for (Text t : texte.subList(0, n)) {
            StringBuilder sb = new StringBuilder(t.text());
            for (Erwartung e : t.funde()) {
                sb.append('|').append(e.start()).append('-').append(e.end()).append(':').append(e.quelle())
                        .append(':').append(e.konfidenz());
            }
            liste.add(sb.toString());
        }
        return NamePruefstand.siegelUeberTexte(liste, n);
    }

    /** Die Indizes (hoechstens 20) der Texte, in denen die Funde dieses Features nicht die Erwartung sind. */
    private static List<Integer> abweichungen(List<Text> texte, Function<String, List<Finding>> scan) {
        List<Integer> indizes = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            Text t = texte.get(i);
            if (!NamePruefstand.nameFunde(scan.apply(t.text())).equals(erwartung(t))) {
                indizes.add(i);
                if (indizes.size() >= 20) {
                    break;
                }
            }
        }
        return indizes;
    }

    private static boolean istAktiv(Text t) {
        return t.funde().stream().allMatch(e -> NamePruefstand.QUELLEN_STATUS.get(e.quelle()) == Status.AKTIV);
    }

    // ------------------------------------------------------------------ Wortliste

    @Test
    void wortliste_mindestens300Woerter_davon150Grossgeschriebene_keinAusloeser_keinBaustein() {
        List<String> woerter = NameNegativGenerator.woerter();
        assertTrue(woerter.size() >= 300, "weniger als 300 Woerter: " + woerter.size());
        long gross = woerter.stream().filter(w -> Character.isUpperCase(w.charAt(0))).count();
        assertTrue(gross >= 150, "weniger als 150 grossgeschriebene Woerter: " + gross);
        assertEquals(woerter.size(), new LinkedHashSet<>(woerter).size(), "doppelte Woerter");
        Set<String> bausteine = new LinkedHashSet<>();
        for (String s : SynthetischeNamen.VORNAMEN) {
            bausteine.add(s.toLowerCase(Locale.ROOT));
        }
        bausteine.addAll(SynthetischeNamen.alleNachnamen().stream().map(s -> s.toLowerCase(Locale.ROOT)).toList());
        for (String wort : woerter) {
            assertEquals(wort.strip(), wort, "Leerraum im Wort");
            assertFalse(wort.isEmpty());
            assertTrue(NamenWaechterTest.ausloeserIn(wort).isEmpty(), "Ausloeser in der Wortliste");
            assertFalse(bausteine.contains(wort.toLowerCase(Locale.ROOT)), "Baustein-Name in der Wortliste");
            assertFalse(NamePruefstand.AUSNAHMEN.contains(wort), "Wort der Ausnahmeliste in der Wortliste");
        }
        assertAll(() -> assertEquals(WOERTER_IST, woerter.size(), "Istwert der Wortzahl"),
                () -> assertEquals(WOERTER_GROSS_IST, gross, "Istwert der grossgeschriebenen Woerter"));
    }

    @Test
    void wortliste_derWaechterNimmtJedesWortAlsErlaubt() {
        for (String wort : NameNegativGenerator.woerter()) {
            assertTrue(NamenWaechterTest.istErlaubt(wort), "Wort nicht auf der Erlaubnisliste des Waechters");
        }
    }

    @Test
    void ausnahmeliste_hoechstens200_keinePersonennamenAusDenBausteinen() {
        assertTrue(NamePruefstand.AUSNAHMEN.size() <= 200, "mehr als 200 Eintraege: "
                + NamePruefstand.AUSNAHMEN.size());
        Set<String> namen = new LinkedHashSet<>();
        for (String s : SynthetischeNamen.VORNAMEN) {
            namen.add(NamePruefstand.falte(s));
        }
        for (String s : SynthetischeNamen.alleNachnamen()) {
            namen.add(NamePruefstand.falte(s));
        }
        for (String w : NamePruefstand.AUSNAHMEN) {
            assertFalse(namen.contains(NamePruefstand.falte(w)), "Personenname auf der Ausnahmeliste");
        }
    }

    // ------------------------------------------------------------------ Negativ-Laeufe

    @Test
    void negativ_wortlauf_hunderttausendSaetze_deterministisch_kurzerLaufIstPraefix() {
        NameNegativGenerator.Lauf lauf = NameNegativGenerator.wortlauf();
        assertEquals(100_000, lauf.texte().size());
        assertEquals(100_000, NameNegativGenerator.ANZAHL);
        assertEquals(lauf.texte(), NameNegativGenerator.wortlauf().texte(), "deterministisch");
        assertEquals(lauf.texte().subList(0, 500),
                NameNegativGenerator.wortlauf(NameNegativGenerator.SEED_WORT, 500).texte(), "Praefix");
        assertEquals(NEGATIV_WORT_JE_ART_IST, alsListe(lauf.jeArt()), "Saetze je Art");
        assertEquals(100_000, alsListe(lauf.jeArt()).stream().mapToInt(Integer::intValue).sum());
        for (int art : lauf.jeArt()) {
            assertTrue(art >= 1000, "eine Art ist zu selten");
        }
    }

    @Test
    void negativ_verletztlauf_hunderttausendSaetze_deterministisch_kurzerLaufIstPraefix() {
        NameNegativGenerator.Lauf lauf = NameNegativGenerator.verletztlauf();
        assertEquals(100_000, lauf.texte().size());
        assertEquals(lauf.texte(), NameNegativGenerator.verletztlauf().texte(), "deterministisch");
        assertEquals(lauf.texte().subList(0, 500),
                NameNegativGenerator.verletztlauf(NameNegativGenerator.SEED_VERLETZT, 500).texte(), "Praefix");
        assertEquals(NEGATIV_VERLETZT_JE_ART_IST, alsListe(lauf.jeArt()), "Saetze je Art");
        assertEquals(100_000, alsListe(lauf.jeArt()).stream().mapToInt(Integer::intValue).sum());
        assertEquals(NameNegativGenerator.V_ARTEN, lauf.jeArt().length, "13 Arten");
        for (int art : lauf.jeArt()) {
            assertTrue(art >= 1000, "eine Art ist zu selten");
        }
    }

    @Test
    void negativ_wortlauf_enthaeltNirgendsEinenAusloeser() {
        List<String> texte = NameNegativGenerator.wortlauf().texte();
        for (int i = 0; i < texte.size(); i++) {
            assertTrue(NamenWaechterTest.ausloeserIn(texte.get(i)).isEmpty(), "Ausloeser im Wortlauf, Index " + i);
        }
    }

    @Test
    void negativ_verletztlauf_fastJederSatzHatEinenAusloeser() {
        List<String> texte = NameNegativGenerator.verletztlauf().texte();
        int ohne = 0;
        for (String t : texte) {
            if (NamenWaechterTest.ausloeserIn(t).isEmpty()) {
                ohne++;
            }
        }
        // Wortteile und Umbrueche koennen den Ausloeser verfehlen (Absicht); die Mehrheit hat einen
        assertTrue(ohne < texte.size() / 10, "zu viele Saetze ohne Ausloeser: " + ohne);
    }

    @Test
    void negativ_referenz_findetNichts_beideLaeufe_auchMitEngererForm() {
        for (List<String> texte : List.of(NameNegativGenerator.wortlauf().texte(),
                NameNegativGenerator.verletztlauf().texte())) {
            assertEquals(List.of(), NamePruefstand.treffer(NamePruefstand.orakel(), texte),
                    "Treffer der Referenzlesung (Indizes)");
            assertEquals(List.of(), NamePruefstand.treffer(text -> NamePruefstand.referenz(text, true), texte),
                    "Treffer der Referenzlesung mit E-2 (Indizes)");
        }
    }

    @Test
    void negativ_standard_keinFundDiesesFeatures_beideLaeufe() {
        for (List<String> texte : List.of(NameNegativGenerator.wortlauf().texte(),
                NameNegativGenerator.verletztlauf().texte())) {
            assertEquals(List.of(), NamePruefstand.treffer(NamePruefstand.standard(), texte),
                    "Treffer von standard() (Indizes)");
        }
    }

    @Test
    void negativ_alt_keinFundDiesesFeatures_istwert() {
        Function<String, List<Finding>> alt = TextScannerStandName.ALT::scan;
        int alle = 0;
        for (List<String> texte : List.of(NameNegativGenerator.wortlauf().texte(),
                NameNegativGenerator.verletztlauf().texte())) {
            assertEquals(List.of(), NamePruefstand.treffer(alt, texte), "Treffer von ALT (Indizes)");
            for (String t : texte) {
                alle += alt.apply(t).size();
            }
        }
        assertEquals(NEGATIV_ALT_FUNDE_IST, alle, "Funde von ALT auf den Negativ-Laeufen (alle Typen)");
    }

    @Test
    void negativ_gegenproben_naiveRegelnTreffen_alleIstFundTrifftJedenSatz() {
        List<String> alle = new ArrayList<>(NameNegativGenerator.wortlauf().texte());
        alle.addAll(NameNegativGenerator.verletztlauf().texte());
        int ausloeser = NamePruefstand.treffer(NamePruefstand::naivAusloeser, alle).size();
        int gross = NamePruefstand.treffer(NamePruefstand::naivGross, alle).size();
        assertAll(() -> assertEquals(NEGATIV_NAIV_AUSLOESER_IST, ausloeser,
                "Saetze mit Treffer der naiven Ausloeserregel"),
                () -> assertEquals(NEGATIV_NAIV_GROSS_IST, gross, "Saetze mit Treffer der naiven Grossregel"));
        assertTrue(ausloeser >= 10_000, "die naive Ausloeserregel muss die Laeufe deutlich treffen");
        assertTrue(gross >= 10_000, "die naive Grossregel muss die Laeufe deutlich treffen");
        Function<String, List<Finding>> immer = text -> List.of(new Finding(NamePruefstand.NAME, text, 0,
                text.length(), 0.9, NamePruefstand.Q_ANREDE));
        assertEquals(alle.size(), NamePruefstand.treffer(immer, alle).size(), "alles ist Fund");
        assertEquals(0, NamePruefstand.treffer(text -> List.of(), alle).size(), "nichts ist Fund");
        assertEquals(0, NamePruefstand.treffer(text -> List.of(new Finding(FindingType.IP, text, 0, text.length(),
                0.9, "ipv4")), alle).size(), "ein anderer Fund ist kein Fund dieses Features");
    }

    @Test
    void negativ_siegel_kurzUndVoll_undWortliste() {
        List<String> wort = NameNegativGenerator.wortlauf().texte();
        List<String> verletzt = NameNegativGenerator.verletztlauf().texte();
        int k = NameNegativGenerator.SIEGEL_ANZAHL;
        assertAll(() -> assertEquals(SIEGEL_WORTLISTE, NamePruefstand.siegel(NamePruefstand.korpusText(
                "wortliste.txt")), "Wortliste"),
                () -> assertEquals(SIEGEL_NEGATIV_WORT_KURZ, NamePruefstand.siegelUeberTexte(wort, k),
                        "Wortlauf kurz"),
                () -> assertEquals(SIEGEL_NEGATIV_WORT_VOLL, NamePruefstand.siegelUeberTexte(wort, wort.size()),
                        "Wortlauf voll"),
                () -> assertEquals(SIEGEL_NEGATIV_VERLETZT_KURZ, NamePruefstand.siegelUeberTexte(verletzt, k),
                        "Verletzt-Lauf kurz"),
                () -> assertEquals(SIEGEL_NEGATIV_VERLETZT_VOLL,
                        NamePruefstand.siegelUeberTexte(verletzt, verletzt.size()), "Verletzt-Lauf voll"));
    }

    // ------------------------------------------------------------------ Positiv-Lauf

    @Test
    void positiv_lauf_hunderttausendTexte_deterministisch_kurzerLaufIstPraefix() {
        NamePositivGenerator.Lauf lauf = NamePositivGenerator.lauf();
        assertEquals(100_000, lauf.texte().size());
        assertEquals(100_000, NamePositivGenerator.ANZAHL);
        assertEquals(positivTexte(lauf.texte()), positivTexte(NamePositivGenerator.lauf().texte()),
                "deterministisch");
        assertEquals(positivTexte(lauf.texte()).subList(0, 500),
                positivTexte(NamePositivGenerator.lauf(NamePositivGenerator.SEED, 500).texte()), "Praefix");
        for (Text t : lauf.texte()) {
            assertEquals(1, t.funde().size(), "genau ein erwarteter Fund");
        }
        assertEquals(POSITIV_JE_ART_IST, alsListe(lauf.jeArt()), "Texte je Art");
        assertEquals(NamePositivGenerator.ARTEN, lauf.jeArt().length);
        for (int art : lauf.jeArt()) {
            assertTrue(art >= 1000, "eine Art ist zu selten");
        }
    }

    @Test
    void positiv_referenz_genauEinFundUeberDieGanzeNamensfolge_inHundertProzent() {
        assertEquals(List.of(), abweichungen(NamePositivGenerator.lauf().texte(), NamePruefstand.orakel()),
                "Texte, in denen die Referenzlesung abweicht (Indizes)");
    }

    @Test
    void positiv_namenStammenNurAusDenBausteinen() {
        for (Text t : NamePositivGenerator.lauf().texte()) {
            String name = NamePositivGenerator.erwarteterName(t);
            for (String teil : name.replace(",", " ").split(" ")) {
                boolean initiale = teil.length() == 2 && teil.endsWith(".");
                if (!initiale && !SynthetischeNamen.PARTIKEL.contains(teil) && !teil.isEmpty()) {
                    assertTrue(NamenWaechterTest.istErlaubt(teil), "Namenswort nicht aus den Bausteinen, Art "
                            + t.art());
                }
            }
        }
    }

    @Test
    void positiv_standard_aktiveQuellen_genauEinFund_undAltBleibt() {
        List<Text> aktiv = NamePositivGenerator.lauf().texte().stream().filter(NameGeneratorTest::istAktiv).toList();
        assertEquals(List.of(), abweichungen(aktiv, NamePruefstand.standard()),
                "Texte, in denen standard() abweicht (aktive Quellen, Indizes)");
    }

    @Test
    void positiv_alt_keinFundDiesesFeatures_istwert() {
        Function<String, List<Finding>> alt = TextScannerStandName.ALT::scan;
        int alle = 0;
        List<String> texte = positivTexte(NamePositivGenerator.lauf().texte());
        assertEquals(List.of(), NamePruefstand.treffer(alt, texte), "Treffer von ALT (Indizes)");
        for (String t : texte) {
            alle += alt.apply(t).size();
        }
        assertEquals(POSITIV_ALT_FUNDE_IST, alle, "Funde von ALT auf dem Positiv-Lauf (alle Typen)");
    }

    @Test
    void positiv_gegenproben_alleSchlagenAn() {
        List<Text> texte = NamePositivGenerator.lauf(NamePositivGenerator.SEED, 2000).texte();
        assertEquals(20, abweichungen(texte, t -> List.of()).size(), "keine Funde");
        assertEquals(20, abweichungen(texte, t -> List.of(new Finding(NamePruefstand.NAME, t, 0, t.length(), 0.9,
                NamePruefstand.Q_ANREDE))).size(), "alles ist Fund");
        Function<String, List<Finding>> verschoben = t -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : NamePruefstand.referenz(t)) {
                if (f.end() + 1 <= t.length()) {
                    liste.add(new Finding(f.type(), t.substring(f.start() + 1, f.end() + 1), f.start() + 1,
                            f.end() + 1, f.confidence(), f.source()));
                }
            }
            return liste;
        };
        assertEquals(20, abweichungen(texte, verschoben).size(), "falscher Bereich");
        Function<String, List<Finding>> falscheQuelle = t -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : NamePruefstand.referenz(t)) {
                liste.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), 0.5, f.source()));
            }
            return liste;
        };
        assertEquals(20, abweichungen(texte, falscheQuelle).size(), "falsche Konfidenz");
        assertEquals(0, abweichungen(texte, NamePruefstand.orakel()).size(), "die Referenz besteht");
    }

    @Test
    void positiv_siegel_kurzUndVoll() {
        List<Text> texte = NamePositivGenerator.lauf().texte();
        assertAll(() -> assertEquals(SIEGEL_POSITIV_KURZ, siegelTexte(texte, NamePositivGenerator.SIEGEL_ANZAHL),
                "Positiv-Lauf kurz"),
                () -> assertEquals(SIEGEL_POSITIV_VOLL, siegelTexte(texte, texte.size()), "Positiv-Lauf voll"));
    }

    // ------------------------------------------------------------------ Grenzlast-Eingaben

    @Test
    void grenzlast_vierzehnEingaben_jedeMitMillionZeichen_formelnNachvollziehbar() {
        List<Eingabe> alle = NameGrenzlastEingaben.alle();
        assertEquals(14, alle.size());
        Set<String> namen = new LinkedHashSet<>();
        for (Eingabe e : alle) {
            assertTrue(e.text().length() >= NameGrenzlastEingaben.MIN_ZEICHEN, "weniger als eine Million Zeichen, "
                    + e.name().substring(0, 3));
            assertTrue(namen.add(e.name()), "doppelter Name");
            assertTrue(NamePruefstand.QUELLEN.contains(e.quelle()), "Quelle unbekannt");
            assertTrue(e.formel().equals("0") || e.formel().equals("n") || e.formel().equals("1"), "Formel");
            if (e.formel().equals("n")) {
                assertTrue(e.erwartet() >= 1, "n muss positiv sein");
            }
        }
        assertEquals(NameGrenzlastEingaben.anzahl("Herr "), 200_000);
        assertEquals(NameGrenzlastEingaben.anzahl("Herr " + SynthetischeNamen.BEISPIELMANN + " "), 55_556);
    }

    @Test
    void grenzlast_formeln_referenzRechnetNach() {
        for (Eingabe e : NameGrenzlastEingaben.alle()) {
            int ist = NamePruefstand.referenz(e.text()).size();
            assertEquals(e.erwartet(), ist, "Zahl der Funde der Referenz, " + e.name().substring(0, 3));
        }
    }

    @Test
    void grenzlast_gleichDenEingabenAusT1() {
        List<Eingabe> alle = NameGrenzlastEingaben.alle();
        List<String> t1 = new ArrayList<>(NameVorabMessungTest.grenzlastEingaben().keySet());
        assertEquals(t1.size(), alle.size());
        for (int i = 0; i < alle.size(); i++) {
            assertEquals(t1.get(i).substring(0, 3), alle.get(i).name().substring(0, 3), "Nummer");
            assertEquals(NameVorabMessungTest.grenzlastEingaben().get(t1.get(i)), alle.get(i).text(),
                    "Text gleich T-1, " + alle.get(i).name().substring(0, 3));
        }
    }

    @Test
    void grenzlast_standard_aktiveQuellen_exakteFundzahl() {
        for (Eingabe e : NameGrenzlastEingaben.alle()) {
            if (NamePruefstand.QUELLEN_STATUS.get(e.quelle()) == Status.AKTIV) {
                assertEquals(e.erwartet(), NamePruefstand.nameFunde(NamePruefstand.standard().apply(e.text())).size(),
                        "Zahl der Funde von standard(), " + e.name().substring(0, 3));
            }
        }
    }

    @Test
    void grenzlast_siegel() {
        List<String> teile = new ArrayList<>();
        for (Eingabe e : NameGrenzlastEingaben.alle()) {
            teile.add(e.name() + ":" + e.erwartet() + ":" + e.formel() + ":" + e.quelle() + ":"
                    + NamePruefstand.siegel(e.text()));
        }
        assertEquals(SIEGEL_GRENZLAST, NamePruefstand.siegelUeberTexte(teile, teile.size()), "Siegel der Eingaben");
    }
}
