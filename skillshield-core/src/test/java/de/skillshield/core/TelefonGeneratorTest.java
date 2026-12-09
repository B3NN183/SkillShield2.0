package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.TelefonGrenzlastEingaben.Eingabe;
import de.skillshield.core.TelefonPositivGenerator.Lauf;
import de.skillshield.core.TelefonPositivGenerator.Text;
import de.skillshield.core.TelefonPositivKorpus.Erwartung;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScannerStandTelefon;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand der Generatoren und der Grenzlast-Eingaben (Plan telefonnummern-erkennung, Kapitel 7.3, T-2;
 * Anforderung AK-24, AK-26, AK-34): zwei Negativ-Laeufe und drei Positiv-Laeufe zu je 100 000 Texten und die 15
 * Grenzlast-Eingaben (14 aus AK-34, dazu G15) mit ihren Formeln.
 *
 * <p>Jeder Lauf ist deterministisch, ein kurzer Lauf ist Praefix des laengeren, Siegel sichern Seeds, Listen und die
 * Reihenfolge der Zufallsaufrufe. Gegen die Referenzlesung ({@link TelefonPruefstand#referenz(String)}, die Attrappe
 * eines richtigen Erkenners) liefern die Negativ-Laeufe 0 Funde und die Positiv-Laeufe in 100 Prozent genau einen Fund
 * ueber die ganze Nummer; die Generatoren bilden nie eine Datumsform und nie eine Einzelziffer mit Leerzeichen davor am
 * Ende. Gegen {@code standard()} gilt dasselbe ab der Freischaltung der Kategorie ({@link
 * TelefonPruefstand#AKTIVE_KATEGORIEN}, Stand T-2: keine); die Negativ-Laeufe gelten immer. Die Zahl der Funde
 * der Grenzlast-Eingaben folgt den Formeln aus {@link TelefonGrenzlastEingaben}; die Referenzlesung rechnet sie nach.
 * Meldungen nennen nur Indizes und Zahlen, nie einen Text. Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3).
 */
class TelefonGeneratorTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    static final String SIEGEL_NEGATIV_WORT_KURZ = "3b31f5f0";
    static final String SIEGEL_NEGATIV_WORT_VOLL = "1dfe5a7c";
    static final String SIEGEL_NEGATIV_KONTEXT_KURZ = "1e9ccf1e";
    static final String SIEGEL_NEGATIV_KONTEXT_VOLL = "069451cb";
    // Nachgezogen durch die Hauptsitzung zu telefonnummern-erkennung T-3 (Aenderung von D-6: hinter 0049 steht immer
    // ein Trenner, im Generator ist der Trenner "" fuer 0049 durch " " ersetzt). Alte Werte: Kontext 93908b81 und
    // 0f934c90, Landesvorwahl 782d357d und 4ef6bcbe.
    static final String SIEGEL_POSITIV_KONTEXT_KURZ = "442070c9";
    static final String SIEGEL_POSITIV_KONTEXT_VOLL = "913ec34f";
    static final String SIEGEL_POSITIV_LANDESVORWAHL_KURZ = "6eebf80f";
    static final String SIEGEL_POSITIV_LANDESVORWAHL_VOLL = "9fa76a0b";
    static final String SIEGEL_POSITIV_DURCHWAHL_KURZ = "00aec91f";
    static final String SIEGEL_POSITIV_DURCHWAHL_VOLL = "139e45c6";
    static final String SIEGEL_GRENZLAST = "c12c6b85";

    /** Zahl der Woerter der Wortliste ohne Kontextwoerter (Istwert). */
    static final int WOERTER_IST = 265;

    /** Saetze je Art (Istwerte, Reihenfolge der Enums bzw. der Konstanten). */
    static final List<Integer> NEGATIV_WORT_JE_ART_IST = List.of(8321, 8273, 8273, 8282, 8432, 8299, 8425, 8317,
            8379, 8398, 8248, 8353);
    static final List<Integer> NEGATIV_KONTEXT_JE_ART_IST = List.of(14261, 14340, 14246, 14372, 14148, 14343, 14290);
    static final List<Integer> POSITIV_KONTEXT_JE_ART_IST = List.of(20042, 20039, 19851, 20127, 19941);
    static final List<Integer> POSITIV_LANDESVORWAHL_JE_ART_IST = List.of(24996, 24822, 25155, 25027);
    static final List<Integer> POSITIV_DURCHWAHL_JE_ART_IST = List.of(27983, 41951, 12012, 18054);

    /** Funde von {@code ALT} (alle Typen) auf den Laeufen (Istwerte, Stand vor dem Feature). */
    static final int NEGATIV_ALT_FUNDE_IST = 7341;
    static final int POSITIV_ALT_FUNDE_IST = 0;

    /** Kleinste und groesste Ziffernzahl der erzeugten Nummern (Istwerte, gleich den Grenzen aus D-4 bis D-6). */
    static final int KONTEXT_MIN = 6;
    static final int KONTEXT_MAX = 17;
    static final int LANDESVORWAHL_MIN = 5;
    static final int LANDESVORWAHL_MAX = 13;
    static final int DURCHWAHL_MIN = 3;
    static final int DURCHWAHL_MAX = 17;

    /** Treffer der naiven Gegenproben auf den Negativ-Laeufen (Istwerte, Zahl der Saetze). */
    static final int NEGATIV_NAIV_ZIFFERN_IST = 96246;
    static final int NEGATIV_NAIV_KONTEXT_IST = 23550;

    // ------------------------------------------------------------------ Hilfen

    private static List<String> woerter(List<Text> texte) {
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

    /** Siegelzeichenfolge eines Positiv-Laufs: Text und erwartete Bereiche, Quellen, Konfidenzen. */
    private static List<String> siegelTexte(List<Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (Text t : texte) {
            StringBuilder sb = new StringBuilder(t.text());
            for (Erwartung e : t.funde()) {
                sb.append('|').append(e.start()).append('-').append(e.end()).append(':').append(e.quelle())
                        .append(':').append(e.konfidenz());
            }
            liste.add(sb.toString());
        }
        return liste;
    }

    /** Die Indizes (hoechstens 20) der Texte, in denen die Funde dieses Features nicht die Erwartung sind. */
    private static List<Integer> abweichungen(List<Text> texte, Function<String, List<Finding>> scan) {
        List<Integer> indizes = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            Text t = texte.get(i);
            if (!TelefonPruefstand.telefonFunde(scan.apply(t.text())).equals(erwartung(t))) {
                indizes.add(i);
                if (indizes.size() >= 20) {
                    break;
                }
            }
        }
        return indizes;
    }

    private static boolean hatKontextwort(String text) {
        for (int i = 0; i < text.length(); i++) {
            boolean anfang = i == 0 || !TelefonPruefstand.wortzeichen(text.codePointBefore(i));
            if (anfang && TelefonPruefstand.kontextwortAn(text, i) != null) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ Wortliste

    @Test
    void negativ_wortliste_mindestens200Woerter_keinKontextwort() {
        List<String> woerter = TelefonNegativGenerator.woerter();
        assertTrue(woerter.size() >= 200, "weniger als 200 Woerter: " + woerter.size());
        assertEquals(WOERTER_IST, woerter.size(), "Istwert");
        assertEquals(woerter.size(), new LinkedHashSet<>(woerter).size(), "doppelte Woerter");
        Set<String> kontext = new LinkedHashSet<>(TelefonPruefstand.KONTEXT_D4);
        kontext.addAll(TelefonPruefstand.KONTEXT_D5);
        for (String wort : woerter) {
            assertFalse(kontext.contains(wort.toLowerCase(Locale.ROOT)), "Kontextwort in der Wortliste");
        }
        assertTrue(GeheimnisNegativGenerator.woerter().size() > woerter.size(),
                "die Wortliste enthaelt Kontextwoerter (Telefon, phone), die ausgeschlossen werden");
    }

    // ------------------------------------------------------------------ Negativ-Laeufe

    @Test
    void negativ_wortlauf_hunderttausendSaetze_deterministisch_kurzerLaufIstPraefix() {
        TelefonNegativGenerator.Lauf lauf = TelefonNegativGenerator.wortlauf();
        assertEquals(100_000, lauf.texte().size());
        assertEquals(100_000, TelefonNegativGenerator.ANZAHL);
        assertEquals(lauf.texte(), TelefonNegativGenerator.wortlauf().texte(), "deterministisch");
        assertEquals(lauf.texte().subList(0, 500),
                TelefonNegativGenerator.wortlauf(TelefonNegativGenerator.SEED_WORT, 500).texte(), "Praefix");
        assertEquals(NEGATIV_WORT_JE_ART_IST, alsListe(lauf.jeArt()), "Saetze je Art");
        assertEquals(100_000, alsListe(lauf.jeArt()).stream().mapToInt(Integer::intValue).sum());
    }

    @Test
    void negativ_kontextlauf_hunderttausendSaetze_deterministisch_kurzerLaufIstPraefix() {
        TelefonNegativGenerator.Lauf lauf = TelefonNegativGenerator.kontextlauf();
        assertEquals(100_000, lauf.texte().size());
        assertEquals(lauf.texte(), TelefonNegativGenerator.kontextlauf().texte(), "deterministisch");
        assertEquals(lauf.texte().subList(0, 500),
                TelefonNegativGenerator.kontextlauf(TelefonNegativGenerator.SEED_KONTEXT, 500).texte(), "Praefix");
        assertEquals(NEGATIV_KONTEXT_JE_ART_IST, alsListe(lauf.jeArt()), "Saetze je Art");
        assertEquals(100_000, alsListe(lauf.jeArt()).stream().mapToInt(Integer::intValue).sum());
        for (int art : lauf.jeArt()) {
            assertTrue(art >= 1000, "eine Art ist zu selten");
        }
    }

    @Test
    void negativ_wortlauf_enthaeltNirgendsEinKontextwort_keinAt() {
        List<String> texte = TelefonNegativGenerator.wortlauf().texte();
        for (int i = 0; i < texte.size(); i++) {
            assertFalse(hatKontextwort(texte.get(i)), "Kontextwort im Wortlauf, Index " + i);
            assertFalse(texte.get(i).contains("@"), "At-Zeichen im Wortlauf, Index " + i);
        }
    }

    @Test
    void negativ_kontextlauf_jederSatzHatEinKontextwort() {
        List<String> texte = TelefonNegativGenerator.kontextlauf().texte();
        for (int i = 0; i < texte.size(); i++) {
            assertTrue(hatKontextwort(texte.get(i)), "Satz ohne Kontextwort im Kontextlauf, Index " + i);
        }
    }

    @Test
    void negativ_referenz_findetNichts_beideLaeufe() {
        for (List<String> texte : List.of(TelefonNegativGenerator.wortlauf().texte(),
                TelefonNegativGenerator.kontextlauf().texte())) {
            assertEquals(List.of(), TelefonPruefstand.treffer(TelefonPruefstand.orakel(), texte),
                    "Treffer der Referenzlesung (Indizes)");
        }
    }

    @Test
    void negativ_standard_keinFundDiesesFeatures_beideLaeufe() {
        for (List<String> texte : List.of(TelefonNegativGenerator.wortlauf().texte(),
                TelefonNegativGenerator.kontextlauf().texte())) {
            assertEquals(List.of(), TelefonPruefstand.treffer(TelefonPruefstand.standard(), texte),
                    "Treffer von standard() (Indizes)");
        }
    }

    @Test
    void negativ_alt_keinFundDiesesFeatures_istwert() {
        Function<String, List<Finding>> alt = TextScannerStandTelefon.ALT::scan;
        int alle = 0;
        for (List<String> texte : List.of(TelefonNegativGenerator.wortlauf().texte(),
                TelefonNegativGenerator.kontextlauf().texte())) {
            assertEquals(List.of(), TelefonPruefstand.treffer(alt, texte), "Treffer von ALT (Indizes)");
            for (String t : texte) {
                alle += alt.apply(t).size();
            }
        }
        assertEquals(NEGATIV_ALT_FUNDE_IST, alle, "Funde von ALT auf den Negativ-Laeufen (alle Typen)");
    }

    @Test
    void negativ_gegenproben_naiveRegelnTreffen_alleIstFundTrifftJedenSatz() {
        List<String> alle = new ArrayList<>(TelefonNegativGenerator.wortlauf().texte());
        alle.addAll(TelefonNegativGenerator.kontextlauf().texte());
        assertAll(() -> assertEquals(NEGATIV_NAIV_ZIFFERN_IST,
                TelefonPruefstand.treffer(TelefonPruefstand::naivZiffern, alle).size(),
                "Saetze mit Treffer der naiven Ziffernregel"),
                () -> assertEquals(NEGATIV_NAIV_KONTEXT_IST,
                        TelefonPruefstand.treffer(TelefonPruefstand::naivKontext, alle).size(),
                        "Saetze mit Treffer der naiven Kontextregel"));
        assertTrue(NEGATIV_NAIV_ZIFFERN_IST >= 10_000, "die naive Ziffernregel muss die Laeufe deutlich treffen");
        assertTrue(NEGATIV_NAIV_KONTEXT_IST >= 10_000, "die naive Kontextregel muss die Laeufe deutlich treffen");
        Function<String, List<Finding>> immer = text -> List.of(new Finding(TelefonPruefstand.TELEFON, text, 0,
                text.length(), 0.9, TelefonPruefstand.Q_KONTEXT));
        assertEquals(alle.size(), TelefonPruefstand.treffer(immer, alle).size(), "alles ist Fund");
        assertEquals(0, TelefonPruefstand.treffer(text -> List.of(), alle).size(), "nichts ist Fund");
        assertEquals(0, TelefonPruefstand.treffer(text -> List.of(new Finding(FindingType.IP, text, 0, text.length(),
                0.9, "ipv4")), alle).size(), "ein anderer Fund ist kein Fund dieses Features");
    }

    @Test
    void negativ_siegel_kurzUndVoll() {
        List<String> wort = TelefonNegativGenerator.wortlauf().texte();
        List<String> kontext = TelefonNegativGenerator.kontextlauf().texte();
        int k = TelefonNegativGenerator.SIEGEL_ANZAHL;
        assertAll(() -> assertEquals(SIEGEL_NEGATIV_WORT_KURZ, TelefonPruefstand.siegelUeberTexte(wort, k),
                "Wortlauf kurz"),
                () -> assertEquals(SIEGEL_NEGATIV_WORT_VOLL, TelefonPruefstand.siegelUeberTexte(wort, wort.size()),
                        "Wortlauf voll"),
                () -> assertEquals(SIEGEL_NEGATIV_KONTEXT_KURZ, TelefonPruefstand.siegelUeberTexte(kontext, k),
                        "Kontextlauf kurz"),
                () -> assertEquals(SIEGEL_NEGATIV_KONTEXT_VOLL,
                        TelefonPruefstand.siegelUeberTexte(kontext, kontext.size()), "Kontextlauf voll"));
    }

    // ------------------------------------------------------------------ Positiv-Laeufe

    private static List<Integer> pruefeLauf(Lauf lauf, long seed,
            java.util.function.BiFunction<Long, Integer, Lauf> neu, String name) {
        assertEquals(100_000, lauf.texte().size(), name + ": Zahl der Texte");
        assertEquals(woerter(lauf.texte()), woerter(neu.apply(seed, 100_000).texte()), name + ": deterministisch");
        assertEquals(woerter(lauf.texte()).subList(0, 500), woerter(neu.apply(seed, 500).texte()),
                name + ": Praefix");
        for (Text t : lauf.texte()) {
            assertEquals(1, t.funde().size(), name + ": genau ein erwarteter Fund");
        }
        return alsListe(lauf.jeArt());
    }

    @Test
    void positiv_laeufe_hunderttausendTexte_deterministisch_kurzerLaufIstPraefix() {
        List<Integer> kontext = pruefeLauf(TelefonPositivGenerator.kontext(), TelefonPositivGenerator.SEED_KONTEXT,
                TelefonPositivGenerator::kontext, "Kontext");
        List<Integer> land = pruefeLauf(TelefonPositivGenerator.landesvorwahl(),
                TelefonPositivGenerator.SEED_LANDESVORWAHL, TelefonPositivGenerator::landesvorwahl, "Landesvorwahl");
        List<Integer> durch = pruefeLauf(TelefonPositivGenerator.durchwahl(), TelefonPositivGenerator.SEED_DURCHWAHL,
                TelefonPositivGenerator::durchwahl, "Durchwahl");
        assertEquals(100_000, TelefonPositivGenerator.ANZAHL);
        assertAll(() -> assertEquals(POSITIV_KONTEXT_JE_ART_IST, kontext, "Kontext: Texte je Art"),
                () -> assertEquals(POSITIV_LANDESVORWAHL_JE_ART_IST, land, "Landesvorwahl: Texte je Art"),
                () -> assertEquals(POSITIV_DURCHWAHL_JE_ART_IST, durch, "Durchwahl: Texte je Art"));
    }

    @Test
    void positiv_referenz_genauEinFundUeberDieGanzeNummer_inHundertProzent() {
        for (Lauf lauf : List.of(TelefonPositivGenerator.kontext(), TelefonPositivGenerator.landesvorwahl(),
                TelefonPositivGenerator.durchwahl())) {
            assertEquals(List.of(), abweichungen(lauf.texte(), TelefonPruefstand.orakel()),
                    "Texte, in denen die Referenzlesung abweicht (Indizes)");
        }
    }

    /** Die Ziffernzahl der Nummer eines Positiv-Texts (ohne {@code (0)}). */
    private static int ziffernzahl(Text t) {
        Erwartung e = t.funde().get(0);
        return TelefonPruefstand.lese(t.text().substring(e.start(), e.end()), 0).ziffern();
    }

    @Test
    void positiv_ziffernzahlen_liegenInDenGrenzenVonD4BisD6_unddieGrenzenWerdenErreicht() {
        int[] kontext = {Integer.MAX_VALUE, 0};
        int[] land = {Integer.MAX_VALUE, 0};
        int[] durch = {Integer.MAX_VALUE, 0};
        for (Text t : TelefonPositivGenerator.kontext().texte()) {
            int z = ziffernzahl(t);
            kontext[0] = Math.min(kontext[0], z);
            kontext[1] = Math.max(kontext[1], z);
        }
        for (Text t : TelefonPositivGenerator.landesvorwahl().texte()) {
            String wert = t.text().substring(t.funde().get(0).start(), t.funde().get(0).end());
            int z = ziffernzahl(t) - (wert.startsWith("+") ? 2 : 4);
            land[0] = Math.min(land[0], z);
            land[1] = Math.max(land[1], z);
        }
        for (Text t : TelefonPositivGenerator.durchwahl().texte()) {
            int z = ziffernzahl(t);
            durch[0] = Math.min(durch[0], z);
            durch[1] = Math.max(durch[1], z);
        }
        assertEquals(List.of(KONTEXT_MIN, KONTEXT_MAX), List.of(kontext[0], kontext[1]), "Kontext");
        assertEquals(List.of(LANDESVORWAHL_MIN, LANDESVORWAHL_MAX), List.of(land[0], land[1]), "Landesvorwahl");
        assertEquals(List.of(DURCHWAHL_MIN, DURCHWAHL_MAX), List.of(durch[0], durch[1]), "Durchwahl");
    }

    private static boolean ziffer(char c) {
        return c >= '0' && c <= '9';
    }

    /** {@code true}, wenn die letzte Gruppe eine Einzelziffer ist, vor der nur Leerzeichen stehen. */
    private static boolean einzelzifferMitLeerzeichen(String nummer) {
        int i = nummer.length() - 1;
        if (i < 2 || !ziffer(nummer.charAt(i)) || ziffer(nummer.charAt(i - 1))) {
            return false;
        }
        boolean strich = false;
        int j = i - 1;
        while (j >= 0 && !ziffer(nummer.charAt(j)) && nummer.charAt(j) != ')') {
            strich |= nummer.charAt(j) == '-' || nummer.charAt(j) == '/';
            j--;
        }
        return !strich;
    }

    @Test
    void positiv_keineDatumsform_keineEinzelzifferMitLeerzeichenAmEnde_trennerHoechstensDreiZeichen() {
        int einzelMitStrich = 0;
        for (Lauf lauf : List.of(TelefonPositivGenerator.kontext(), TelefonPositivGenerator.landesvorwahl(),
                TelefonPositivGenerator.durchwahl())) {
            for (int i = 0; i < lauf.texte().size(); i++) {
                Text t = lauf.texte().get(i);
                Erwartung e = t.funde().get(0);
                String nummer = t.text().substring(e.start(), e.end());
                assertFalse(TelefonPruefstand.lese(nummer, 0).datum(), "Datumsform, Index " + i);
                assertFalse(einzelzifferMitLeerzeichen(nummer), "Einzelziffer mit Leerzeichen am Ende, Index " + i);
                assertEquals(nummer.length(), TelefonPruefstand.lese(nummer, 0).ende(),
                        "die Nummer ist eine einzige Kette, Index " + i);
                if (nummer.length() > 2 && ziffer(nummer.charAt(nummer.length() - 1))
                        && !ziffer(nummer.charAt(nummer.length() - 2)) && nummer.charAt(nummer.length() - 2) != ')') {
                    einzelMitStrich++;
                }
            }
        }
        assertTrue(einzelMitStrich > 1000, "die Einzelziffer hinter Strich kommt zu selten vor: " + einzelMitStrich);
    }

    @Test
    void positiv_nummernLiegenImErlaubtenBereich_stichprobeJederZehnte() {
        for (Lauf lauf : List.of(TelefonPositivGenerator.kontext(), TelefonPositivGenerator.landesvorwahl(),
                TelefonPositivGenerator.durchwahl())) {
            for (int i = 0; i < lauf.texte().size(); i += 10) {
                assertEquals(List.of(), TelefonKorpusWaechterTest.pruefeZeile(lauf.texte().get(i).text()),
                        "Nummer ausserhalb der erlaubten Bereiche, Index " + i);
            }
        }
    }

    @Test
    void positiv_alt_keineUeberlappungMitDerErwartung_istwert() {
        int alle = 0;
        Map<String, Integer> ueberlappung = new java.util.TreeMap<>();
        List<String> namen = List.of("kontext", "land", "durch");
        List<Lauf> laeufe = List.of(TelefonPositivGenerator.kontext(), TelefonPositivGenerator.landesvorwahl(),
                TelefonPositivGenerator.durchwahl());
        for (int n = 0; n < laeufe.size(); n++) {
            Lauf lauf = laeufe.get(n);
            for (Text t : lauf.texte()) {
                List<Finding> alt = TextScannerStandTelefon.ALT.scan(t.text());
                alle += alt.size();
                Erwartung e = t.funde().get(0);
                for (Finding f : alt) {
                    if (f.start() < e.end() && f.end() > e.start()) {
                        ueberlappung.merge(namen.get(n) + "/" + f.type().name() + "/" + f.source() + "/art" + t.art(),
                                1, Integer::sum);
                    }
                }
            }
        }
        assertEquals(Map.of(), ueberlappung, "Funde von ALT, die eine erwartete Nummer beruehren");
        assertEquals(POSITIV_ALT_FUNDE_IST, alle, "Funde von ALT auf den Positiv-Laeufen (alle Typen)");
    }

    @Test
    void positiv_standard_aktiveKategorien_liefernGenauDieErwartetenFunde() {
        // Stand T-2: AKTIVE_KATEGORIEN ist leer, die Pruefung ist abgeschaltet (Plan 7.3).
        if (TelefonPruefstand.AKTIVE_KATEGORIEN.contains(TelefonPruefstand.KONTEXT)) {
            assertEquals(List.of(), abweichungen(TelefonPositivGenerator.kontext().texte(),
                    TelefonPruefstand.standard()), "Kontext");
        }
        if (TelefonPruefstand.AKTIVE_KATEGORIEN.contains(TelefonPruefstand.LANDESVORWAHL)) {
            assertEquals(List.of(), abweichungen(TelefonPositivGenerator.landesvorwahl().texte(),
                    TelefonPruefstand.standard()), "Landesvorwahl");
        }
        if (TelefonPruefstand.AKTIVE_KATEGORIEN.contains(TelefonPruefstand.DURCHWAHL)) {
            assertEquals(List.of(), abweichungen(TelefonPositivGenerator.durchwahl().texte(),
                    TelefonPruefstand.standard()), "Durchwahl");
        }
    }

    @Test
    void positiv_siegel_kurzUndVoll() {
        int k = TelefonPositivGenerator.SIEGEL_ANZAHL;
        List<String> kontext = siegelTexte(TelefonPositivGenerator.kontext().texte());
        List<String> land = siegelTexte(TelefonPositivGenerator.landesvorwahl().texte());
        List<String> durch = siegelTexte(TelefonPositivGenerator.durchwahl().texte());
        assertAll(() -> assertEquals(SIEGEL_POSITIV_KONTEXT_KURZ, TelefonPruefstand.siegelUeberTexte(kontext, k),
                "Kontext kurz"),
                () -> assertEquals(SIEGEL_POSITIV_KONTEXT_VOLL,
                        TelefonPruefstand.siegelUeberTexte(kontext, kontext.size()), "Kontext voll"),
                () -> assertEquals(SIEGEL_POSITIV_LANDESVORWAHL_KURZ, TelefonPruefstand.siegelUeberTexte(land, k),
                        "Landesvorwahl kurz"),
                () -> assertEquals(SIEGEL_POSITIV_LANDESVORWAHL_VOLL,
                        TelefonPruefstand.siegelUeberTexte(land, land.size()), "Landesvorwahl voll"),
                () -> assertEquals(SIEGEL_POSITIV_DURCHWAHL_KURZ, TelefonPruefstand.siegelUeberTexte(durch, k),
                        "Durchwahl kurz"),
                () -> assertEquals(SIEGEL_POSITIV_DURCHWAHL_VOLL,
                        TelefonPruefstand.siegelUeberTexte(durch, durch.size()), "Durchwahl voll"));
    }

    // ------------------------------------------------------------------ Gegenproben der Positiv-Laeufe

    @Test
    void gegenprobe_positiv_orakelBesteht_nichtsAllesFalscheQuelleUndFalscherBereichSchlagenAn() {
        List<Text> probe = new ArrayList<>(TelefonPositivGenerator.kontext(TelefonPositivGenerator.SEED_KONTEXT, 300)
                .texte());
        probe.addAll(TelefonPositivGenerator.landesvorwahl(TelefonPositivGenerator.SEED_LANDESVORWAHL, 300).texte());
        probe.addAll(TelefonPositivGenerator.durchwahl(TelefonPositivGenerator.SEED_DURCHWAHL, 300).texte());
        assertEquals(List.of(), abweichungen(probe, TelefonPruefstand.orakel()));
        assertEquals(20, abweichungen(probe, text -> List.of()).size(), "nichts findet (die ersten 20 Indizes)");
        assertEquals(20, abweichungen(probe, text -> List.of(new Finding(TelefonPruefstand.TELEFON, text, 0,
                text.length(), 0.9, TelefonPruefstand.Q_KONTEXT))).size(), "alles ist Fund");
        assertEquals(20, abweichungen(probe, text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : TelefonPruefstand.referenz(text)) {
                liste.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), 0.5, f.source()));
            }
            return liste;
        }).size(), "falsche Konfidenz");
        assertEquals(20, abweichungen(probe, text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : TelefonPruefstand.referenz(text)) {
                int ende = f.end() - 1;
                liste.add(new Finding(f.type(), text.substring(f.start(), ende), f.start(), ende, f.confidence(),
                        f.source()));
            }
            return liste;
        }).size(), "Fund endet eine Stelle zu frueh (Teilfund)");
        assertEquals(20, abweichungen(probe, text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : TelefonPruefstand.referenz(text)) {
                liste.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence(),
                        "telefon-kontext".equals(f.source()) ? "telefon-durchwahl" : "telefon-kontext"));
            }
            return liste;
        }).size(), "falsche Quelle");
    }

    @Test
    void gegenprobe_positiv_meldungenSindNurIndizes() {
        List<Text> probe = TelefonPositivGenerator.kontext(TelefonPositivGenerator.SEED_KONTEXT, 50).texte();
        List<Integer> indizes = abweichungen(probe, text -> List.of());
        assertEquals(20, indizes.size());
        assertFalse(probe.get(0).toString().contains(probe.get(0).text()));
    }

    // ------------------------------------------------------------------ Grenzlast-Eingaben (AK-34)

    @Test
    void grenzlast_fuenfzehnEingaben_mindestensEineMillionZeichen_G01BisG14GleichDenEingabenAusT1() {
        List<Eingabe> eingaben = TelefonGrenzlastEingaben.alle();
        Map<String, String> t1 = TelefonVorabMessungTest.grenzlastEingaben();
        assertEquals(15, eingaben.size());
        assertEquals(List.copyOf(t1.keySet()), eingaben.subList(0, 14).stream().map(Eingabe::name).toList(),
                "Namen wie in T-1");
        assertTrue(eingaben.get(14).name().startsWith("G15"));
        for (Eingabe e : eingaben) {
            assertTrue(e.text().length() >= TelefonGrenzlastEingaben.MIN_ZEICHEN, e.name() + ": Text zu kurz");
            assertTrue(!t1.containsKey(e.name()) || e.text().equals(t1.get(e.name())),
                    e.name() + ": Text weicht von T-1 ab");
            assertTrue(TelefonPruefstand.KATEGORIEN.contains(e.kategorie()), e.name() + ": Kategorie");
            assertEquals(e.erwartet() == 0 ? "0" : "n", e.formel(), e.name() + ": Formel");
        }
    }

    @Test
    void grenzlast_formeln_erwartungenDerEingaben() {
        Map<String, Integer> erwartet = new java.util.LinkedHashMap<>();
        for (Eingabe e : TelefonGrenzlastEingaben.alle()) {
            erwartet.put(e.name().substring(0, 3), e.erwartet());
        }
        assertEquals(TelefonGrenzlastEingaben.anzahl("Tel. 123456 "), erwartet.get("G03"));
        assertEquals(TelefonGrenzlastEingaben.anzahl("Durchwahl 123 "), erwartet.get("G12"));
        int nullFunde = 0;
        for (int wert : erwartet.values()) {
            nullFunde += wert == 0 ? 1 : 0;
        }
        assertEquals(13, nullFunde, "dreizehn Eingaben ohne Fund, zwei mit n Funden");
        assertEquals(83_334, erwartet.get("G03"));
        assertEquals(71_429, erwartet.get("G12"));
    }

    @Test
    void grenzlast_formeln_stimmenMitDerReferenzlesungUndAltHatKeinenFund() {
        for (Eingabe e : TelefonGrenzlastEingaben.alle()) {
            List<Finding> funde = TelefonPruefstand.referenz(e.text());
            assertEquals(e.erwartet(), funde.size(), e.name() + ": Referenzlesung");
            for (int i = 1; i < funde.size(); i++) {
                assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), e.name() + ": Ueberlappung");
            }
            assertEquals(0, TelefonPruefstand.telefonFunde(TextScannerStandTelefon.ALT.scan(e.text())).size(),
                    e.name() + ": ALT hat keinen Fund dieses Features");
        }
    }

    @Test
    void gegenprobe_grenzlast_nichtsAllesUndFalscheZahlSchlagenAn() {
        Function<String, List<Finding>> nichts = text -> List.of();
        Function<String, List<Finding>> einFund = text -> List.of(new Finding(TelefonPruefstand.TELEFON,
                text.substring(0, 1), 0, 1, 0.9, TelefonPruefstand.Q_KONTEXT));
        Function<String, List<Finding>> orakel = TelefonPruefstand.orakel();
        int besteheNichts = 0;
        int besteheEinFund = 0;
        int besteheOrakel = 0;
        for (Eingabe e : TelefonGrenzlastEingaben.alle()) {
            besteheNichts += TelefonPruefstand.telefonFunde(nichts.apply(e.text())).size() == e.erwartet() ? 1 : 0;
            besteheEinFund += TelefonPruefstand.telefonFunde(einFund.apply(e.text())).size() == e.erwartet() ? 1 : 0;
            besteheOrakel += TelefonPruefstand.telefonFunde(orakel.apply(e.text())).size() == e.erwartet() ? 1 : 0;
        }
        assertEquals(13, besteheNichts, "eine Attrappe ohne Funde besteht genau die 13 Eingaben mit Formel 0");
        assertEquals(0, besteheEinFund, "eine Attrappe mit genau einem Fund besteht keine Eingabe");
        assertEquals(15, besteheOrakel, "die Referenzlesung besteht alle fuenfzehn");
    }

    @Test
    void siegel_grenzlast() {
        List<String> zeilen = new ArrayList<>();
        for (Eingabe e : TelefonGrenzlastEingaben.alle()) {
            zeilen.add(e.name() + "|" + e.kategorie() + "|" + e.text().length() + "|" + e.erwartet() + "|"
                    + e.formel() + "|" + TelefonPruefstand.siegel(e.text()));
        }
        assertEquals(SIEGEL_GRENZLAST, TelefonPruefstand.siegelUeberTexte(zeilen, zeilen.size()), "Siegel");
    }
}
