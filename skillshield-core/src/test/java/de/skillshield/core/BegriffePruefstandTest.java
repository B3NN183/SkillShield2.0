package de.skillshield.core;

import static de.skillshield.core.BegriffePruefstand.hex;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.BegriffePruefstand.Ablehnung;
import de.skillshield.core.BegriffePruefstand.Referenz;
import de.skillshield.core.BegriffePruefstand.ScanFabrik;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-7 bis AK-9, AK-17, AK-18, AK-26,
 * AK-43 bis AK-46, AK-51, AK-57). Er steht vor jeder Produktlogik und ist ab Abnahme von T-2 eingefroren (Plan,
 * Kapitel 6.2); erlaubt sind nur {@link #AKTIVE_KATEGORIEN} und das Belegen von {@code BegriffePruefstand.ECHT*}
 * sowie das Eintragen von Ist-Zahlen.
 *
 * <ul>
 * <li>Mindestzahlen und Kategorien: Negativkorpus (mindestens 300 Saetze, sechs Kategorien je mindestens 20),
 * Positivkorpus (mindestens 40 Faelle), beide Generatoren (je 100 000), Testdaten.</li>
 * <li>Referenz gegen alle Kataloge und Generatoren ({@link BegriffePruefstand#REFERENZ} und die weiteren
 * {@code REFERENZ_*}): ohne Produkt der Beleg, dass die Erwartungen widerspruchsfrei und erfuellbar sind.</li>
 * <li>Gegenproben: kuenstliche Scanfunktionen und Pruefer, an denen jede Pruefregel anschlaegt; ohne sie wuerde
 * ein Test, der nie anschlagen kann, unbemerkt gruen bleiben.</li>
 * <li>{@code SIEGEL_*}: SHA-256 ueber Korpus, Kataloge, Generatoren und Testdaten.</li>
 * </ul>
 *
 * <p><b>Referenz und Produkt getrennt.</b> Die Tests mit {@code referenz_} im Namen laufen immer, gegen
 * {@link BegriffePruefstand#REFERENZ}. Jede Pruefung gegen das Produkt ist ein eigener Test mit dem Namensanfang
 * {@code produkt_}; er bricht mit {@code Assumptions.assumeTrue} ab, solange {@code BegriffePruefstand.ECHT} nicht
 * belegt ist (ab T-3), und erscheint dann als UEBERSPRUNGEN, nie als gruen. Die Kategorien des Positivkorpus schaltet
 * {@link #AKTIVE_KATEGORIEN} frei (in T-2 leer). <b>Abnahmekriterium fuer T-6:</b> kein {@code produkt_}-Test ist
 * uebersprungen und jede Kategorie ist aktiv. Meldungen nennen nur Fall-IDs, Kategorien, Indizes und Zahlen, nie ein
 * Wort, einen Satz oder einen Inhalt.
 */
class BegriffePruefstandTest {

    /** Kategorien des Positivkorpus, die gegen das Produkt ({@code ECHT}) laufen; leer bis T-3. */
    static final Set<String> AKTIVE_KATEGORIEN = Set.copyOf(BegriffePositivKorpus.KATEGORIEN);

    private static final List<String> KORPUS_KATEGORIEN = List.of("FACHBEGRIFF", "VERSION", "DATUM", "NUMMER",
            "FASTTREFFER", "ALLTAG");

    // ------------------------------------------------------------------ Ist-Zahlen und Siegel (eingefroren)

    static final int NEGATIVKORPUS_SAETZE_IST = 323;
    static final int POSITIVKORPUS_FAELLE_IST = 71;
    static final int POSITIV_GENERATOR_VOM_BESTAND_GEDECKT_IST = 0;

    /**
     * SHA-256 in Gruppen zu acht Hexzeichen: Der Waechter {@code TestdatenSynthetischTest} meldet jede Ziffernfolge
     * ab neun Stellen im Quelltext, und ein Hash enthaelt zufaellig solche Folgen (er ist keine Nummer). Der Waechter
     * bleibt unveraendert.
     */
    static final String SIEGEL_TESTDATEN = hex("a62ace31", "8b9650c5", "60bc2300", "72d6fcde", "c93804eb",
            "0616158a", "7df8718d", "9401229b");
    static final String SIEGEL_NEGATIVKORPUS = hex("d2c698dc", "9db6e03d", "e906e442", "932ba21e", "4a61ed28",
            "84c586af", "e8db0d2c", "11d97bf4");
    static final String SIEGEL_POSITIVKORPUS = hex("1fc4ef27", "90014c2f", "1891d5b1", "216103f0", "f8f7a7fc",
            "27058324", "11e1613f", "176f2ee8");
    static final String SIEGEL_NEGATIV_GENERATOR_TEXTE = hex("7c0192f0", "5d6d0682", "45a808a4", "2131c857",
            "0b5169c2", "142b1307", "4aa8ba7f", "94a951a7");
    static final String SIEGEL_NEGATIV_GENERATOR_BASEN = hex("716f22ea", "d7c78061", "351a29ad", "3269fb23",
            "db351128", "625288ee", "ab372003", "254269e6");
    static final String SIEGEL_POSITIV_GENERATOR_TEXTE = hex("820d08d6", "95ecda86", "47ac4400", "d0fcc6ae",
            "28ca56df", "cf5f7a02", "f54a92c4", "93d4efa1");
    static final String SIEGEL_POSITIV_GENERATOR_BEGRIFFE = hex("ca726ff2", "a2e657a4", "c0ef4082", "2b2898bc",
            "04c5eeb5", "58fcc6b2", "31f577a9", "bf088686");
    static final String SIEGEL_GRENZLAST = hex("a7f225a8", "a323fc67", "30bad49f", "88c406e5", "7c3e95de",
            "ae3cba34", "6e36fc8d", "b389dd61");

    // ------------------------------------------------------------------ Hilfen

    /** Sonderzeichen als Codepoints (der Quelltext bleibt ASCII). */
    private static final String NBSP = Character.toString(0xA0);
    private static final String EMSP = Character.toString(0x2003);
    private static final String AKUT = Character.toString(0x301);
    private static final String EAKUT = Character.toString(0xE9);
    private static final String IUML = Character.toString(0xEF);
    private static final String SZ = Character.toString(0xDF);
    private static final String UE_GROSS = Character.toString(0xDC);
    private static final String UE_KLEIN = Character.toString(0xFC);
    private static final String DESERET_GROSS = Character.toString(0x10400);
    private static final String DESERET_KLEIN = Character.toString(0x10428);

    /** Bricht einen produkt_-Test ab (uebersprungen), solange es kein Produkt gibt. */
    private static ScanFabrik produkt() {
        Assumptions.assumeTrue(BegriffePruefstand.ECHT != null, "ECHT nicht belegt (ab T-3/T-4)");
        return BegriffePruefstand.ECHT;
    }

    private static String ersteMeldungen(List<String> meldungen) {
        return meldungen.size() + " Meldungen, erste: " + meldungen.subList(0, Math.min(10, meldungen.size()));
    }

    private static ScanFabrik mutiert(UnaryOperator<List<Finding>> aenderung) {
        return (profil, begriffe) -> {
            Function<String, List<Finding>> echt = BegriffePruefstand.REFERENZ.bauen(profil, begriffe);
            return text -> aenderung.apply(echt.apply(text));
        };
    }

    private static List<Finding> jedesFund(List<Finding> funde, UnaryOperator<Finding> f) {
        List<Finding> neu = new ArrayList<>();
        for (Finding x : funde) {
            neu.add(BegriffePruefstand.QUELLE.equals(x.source()) ? f.apply(x) : x);
        }
        return neu;
    }

    private static Finding mit(Finding f, FindingType typ, int start, int ende, double konfidenz, String quelle) {
        return new Finding(typ, f.originalValue().substring(0, Math.min(f.originalValue().length(), ende - start)),
                start, ende, konfidenz, quelle);
    }

    private static String repr(BegriffePositivKorpus.Fall f) {
        StringBuilder b = new StringBuilder(f.id()).append('|').append(f.kategorie()).append('|').append(f.profil())
                .append('|').append(f.text());
        for (Eintrag e : f.begriffe()) {
            b.append('|').append(e.wort()).append(':').append(e.art().typ()).append(':').append(e.art().anzeige());
        }
        for (Finding x : f.eigene()) {
            b.append("|E").append(x.type().name()).append(x.start()).append('-').append(x.end());
        }
        for (BegriffePositivKorpus.Marke m : f.bestand()) {
            b.append("|B").append(m.typ()).append(m.start()).append('-').append(m.ende());
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ Testdaten (AK-43, AK-57)

    @Test
    void testdaten_satz10_ersteVierSindDieTicketWoerterUndProjektMerkur() {
        List<Eintrag> s = EigeneBegriffeTestdaten.satz10();
        assertTrue(s.size() == 10, "Zahl der Begriffe im 10er-Satz: " + s.size());
        assertTrue("ArvisPro".equals(s.get(0).wort()), "Begriff 1");
        assertTrue("SRV-APP07".equals(s.get(1).wort()), "Begriff 2");
        assertTrue("svc_abr_export".equals(s.get(2).wort()), "Begriff 3");
        assertTrue("ProjektMerkur".equals(s.get(3).wort()), "Begriff 4");
        assertTrue(EigeneBegriffeTestdaten.TICKETWOERTER.equals(
                List.of(s.get(0).wort(), s.get(1).wort(), s.get(2).wort())), "Ticket-Woerter");
    }

    @Test
    void testdaten_e1_istDieKanonischeFormMitZweiBegriffen() {
        byte[] e1 = EigeneBegriffeTestdaten.e1();
        String erwartet = "profil-version = 1\nprofil-name = Eigene Begriffe\n"
                + "[HOST]\nanzeige = Server\nstufe = sicher\nschreibweise = egal\nwort = SRV-APP07\n"
                + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = ArvisPro\n";
        assertTrue(java.util.Arrays.equals(erwartet.getBytes(StandardCharsets.UTF_8), e1), "E1 Bytes");
        assertTrue(BegriffePruefstand.Referenz.grund(e1) == BegriffePruefstand.Grund.GUELTIG, "E1 gueltig");
        // der Baustein erzeugt dieselbe Form aus den Begriffen von E1
        assertTrue(java.util.Arrays.equals(e1, EigeneBegriffeTestdaten.inhalt(EigeneBegriffeTestdaten.e1Begriffe())),
                "Baustein gleich E1");
        assertTrue(e1.length > 0 && e1[0] != (byte) 0xEF, "kein BOM");
        for (byte x : e1) {
            assertTrue(x != '\r', "kein CR");
        }
    }

    @Test
    void testdaten_saetze_sindGueltigEindeutigUndOhneEcht() {
        List<List<Eintrag>> saetze = List.of(EigeneBegriffeTestdaten.satz10(), EigeneBegriffeTestdaten.satz500(),
                EigeneBegriffeTestdaten.satz500OhneTicketwoerter());
        List<Integer> groessen = List.of(10, 500, 500);
        for (int i = 0; i < saetze.size(); i++) {
            List<Eintrag> s = saetze.get(i);
            assertTrue(s.size() == groessen.get(i), "Groesse von Satz " + i + ": " + s.size());
            Set<String> gefaltet = new HashSet<>();
            for (Eintrag e : s) {
                assertTrue(gefaltet.add(Referenz.falte(e.wort())), "Doppelt in Satz " + i);
                assertTrue(Referenz.begriffGueltig(e.wort()), "Begriff ungueltig in Satz " + i);
            }
            byte[] inhalt = EigeneBegriffeTestdaten.inhalt(s);
            assertTrue(Referenz.grund(inhalt) == BegriffePruefstand.Grund.GUELTIG, "Satz " + i + " besteht");
            assertTrue(inhalt.length < 262_144, "Satz " + i + " kleiner als 256 KiB");
        }
        // die Ticket-Woerter stehen nur im 500er-Satz mit Ticket-Woertern und im 10er-Satz
        Set<String> ohne = new HashSet<>();
        for (Eintrag e : EigeneBegriffeTestdaten.satz500OhneTicketwoerter()) {
            ohne.add(Referenz.falte(e.wort()));
        }
        for (String t : EigeneBegriffeTestdaten.TICKETWOERTER) {
            assertFalse(ohne.contains(Referenz.falte(t)), "Ticket-Wort im Satz ohne Ticket-Woerter");
        }
        // die 497 Silbenwoerter des 500er-Satzes sind die ersten 497 des Satzes ohne Ticket-Woerter
        List<Eintrag> mit = EigeneBegriffeTestdaten.satz500();
        List<Eintrag> sohne = EigeneBegriffeTestdaten.satz500OhneTicketwoerter();
        for (int i = 0; i < 497; i++) {
            assertTrue(mit.get(i + 3).wort().equals(sohne.get(i).wort()), "Silbenwort " + i);
        }
        assertTrue(EigeneBegriffeTestdaten.GRENZLAST_BEGRIFF.equals(sohne.get(0).wort()), "Grenzlast-Begriff vorn");
        assertTrue(EigeneBegriffeTestdaten.GRENZLAST_BEGRIFF.length() == 12, "Grenzlast-Begriff 12 Zeichen");
    }

    @Test
    void testdaten_keinWortDerSaetzeStehtInEinemKorpusOderImReferenzTicket() {
        // Woerter ohne die drei Ticket-Woerter (die stehen im Referenz-Ticket und sollen dort treffen)
        List<Eintrag> pruef = new ArrayList<>(EigeneBegriffeTestdaten.satz500OhneTicketwoerter());
        for (Eintrag e : EigeneBegriffeTestdaten.satz10()) {
            if (!EigeneBegriffeTestdaten.TICKETWOERTER.contains(e.wort())) {
                pruef.add(e);
            }
        }
        Referenz ref = Referenz.von(pruef);
        List<String> texte = new ArrayList<>(BegriffePruefstand.negativSaetze());
        texte.add(SynthetischeGeheimnisse.korpusText("referenz-ticket.txt"));
        texte.add(SynthetischeGeheimnisse.korpusText("negativkorpus.txt"));
        texte.add(SynthetischeGeheimnisse.korpusText("wortliste.txt"));
        texte.add(BegriffePruefstand.ressourcePfad("/de/skillshield/core/profil/negativkorpus.txt"));
        texte.add(BegriffePruefstand.ressourcePfad("/de/skillshield/core/server/negativkorpus.txt"));
        for (int i = 0; i < texte.size(); i++) {
            assertTrue(ref.kandidaten(texte.get(i)).isEmpty(), "Treffer in Text " + i + " der Korpora");
        }
    }

    @Test
    void testdaten_marke_stehtNurImTestcodeUndInKeinemKorpus() {
        for (String s : BegriffePruefstand.negativSaetze()) {
            assertFalse(s.contains(EigeneBegriffeTestdaten.MARKE), "Marke im Negativkorpus");
        }
        assertTrue(EigeneBegriffeTestdaten.MARKE.length() >= 10, "Marke ausreichend lang");
    }

    // ------------------------------------------------------------------ Negativkorpus (AK-43)

    @Test
    void negativkorpus_mindestzahlen_sechsKategorienJeMindestensZwanzig() {
        Map<String, List<String>> korpus = BegriffePruefstand.negativkorpus();
        assertTrue(korpus.keySet().equals(new java.util.LinkedHashSet<>(KORPUS_KATEGORIEN)),
                "Kategorien: " + korpus.keySet());
        int summe = 0;
        for (Map.Entry<String, List<String>> e : korpus.entrySet()) {
            assertTrue(e.getValue().size() >= 20, "zu wenige Saetze in " + e.getKey() + ": " + e.getValue().size());
            summe += e.getValue().size();
        }
        assertTrue(summe >= 300, "Saetze im Negativkorpus: " + summe);
        assertTrue(summe == NEGATIVKORPUS_SAETZE_IST, "Ist-Zahl der Saetze, gemessen " + summe);
        Set<String> eindeutig = new HashSet<>(BegriffePruefstand.negativSaetze());
        assertTrue(eindeutig.size() == summe, "doppelte Saetze: " + (summe - eindeutig.size()));
    }

    @Test
    void negativkorpus_keinSatzIstLeerOderZuLang() {
        for (String s : BegriffePruefstand.negativSaetze()) {
            assertTrue(!s.isBlank() && s.length() <= 200, "Satz leer oder zu lang");
        }
    }

    @Test
    void negativkorpus_kategorie_fasttreffer_enthaeltNaheTrefferZuJedemBegriffDes10erSatzes() {
        List<String> fast = BegriffePruefstand.negativkorpus().get("FASTTREFFER");
        String alle = String.join("\n", fast).toLowerCase(Locale.ROOT);
        // je Begriff des 10er-Satzes steht ein Anfangsstueck (mindestens vier Zeichen) im Fast-Treffer-Teil
        for (Eintrag e : EigeneBegriffeTestdaten.satz10()) {
            String anfang = e.wort().toLowerCase(Locale.ROOT).substring(0, 4);
            assertTrue(alle.contains(anfang), "kein Fast-Treffer zu Begriff " + e.art().typ());
        }
    }

    @Test
    void negativkorpus_referenz_keinEigenerFund_mit10erUnd500erSatz() {
        negativkorpusKeinFund(BegriffePruefstand.REFERENZ);
    }

    @Test
    void produkt_negativkorpus_keinEigenerFund_mit10erUnd500erSatz() {
        negativkorpusKeinFund(produkt());
    }

    private static void negativkorpusKeinFund(ScanFabrik fabrik) {
        List<String> t10 = BegriffePruefstand.korpusTreffer(fabrik, EigeneBegriffeTestdaten.inhalt10());
        assertTrue(t10.isEmpty(), "Treffer mit dem 10er-Satz: " + t10);
        List<String> t500 = BegriffePruefstand.korpusTreffer(fabrik,
                EigeneBegriffeTestdaten.inhalt500OhneTicketwoerter());
        assertTrue(t500.isEmpty(), "Treffer mit dem 500er-Satz: " + t500);
    }

    @Test
    void negativkorpus_referenz_gegenbeleg_jeder10erBegriffInEinemKorpussatzTrifft() {
        negativkorpusGegenbeleg(BegriffePruefstand.REFERENZ);
    }

    @Test
    void produkt_negativkorpus_gegenbeleg_jeder10erBegriffInEinemKorpussatzTrifft() {
        negativkorpusGegenbeleg(produkt());
    }

    /** Dieselbe Pruefregel schlaegt an, sobald ein Begriff als ganzes Wort im Satz steht. */
    private static void negativkorpusGegenbeleg(ScanFabrik fabrik) {
        Function<String, List<Finding>> scan = fabrik.bauen(null, EigeneBegriffeTestdaten.inhalt10());
        for (Eintrag e : EigeneBegriffeTestdaten.satz10()) {
            for (Map.Entry<String, List<String>> k : BegriffePruefstand.negativkorpus().entrySet()) {
                String satz = k.getValue().get(0) + " " + e.wort();
                assertTrue(BegriffePruefstand.eigeneFunde(scan.apply(satz)) >= 1,
                        "Gegenbeleg in " + k.getKey() + " fehlt");
            }
        }
    }

    // ------------------------------------------------------------------ Negativ-Generator (AK-44)

    @Test
    void negativGenerator_zehnKategorienGleichverteilt_deterministisch() {
        BegriffeNegativGenerator.Lauf lauf = BegriffeNegativGenerator.lauf();
        assertTrue(lauf.texte().size() == BegriffeNegativGenerator.ANZAHL, "Zahl der Saetze");
        assertTrue(lauf.basen().size() == BegriffeNegativGenerator.ANZAHL, "Zahl der Grundsaetze");
        assertTrue(lauf.jeKategorie().length == 10, "Zahl der Kategorien");
        for (int k = 0; k < 10; k++) {
            assertTrue(lauf.jeKategorie()[k] == 10_000,
                    "Saetze in Kategorie " + BegriffeNegativGenerator.KATEGORIEN.get(k) + ": " + lauf.jeKategorie()[k]);
        }
        // der kleinere Lauf ist ein Praefix; zweiter Lauf gleich
        BegriffeNegativGenerator.Lauf klein = BegriffeNegativGenerator.lauf(BegriffeNegativGenerator.SEED, 1000);
        for (int i = 0; i < 1000; i++) {
            assertTrue(klein.texte().get(i).equals(lauf.texte().get(i)), "Praefix Index " + i);
            assertTrue(klein.basen().get(i).equals(lauf.basen().get(i)), "Praefix Grundsatz Index " + i);
        }
        assertTrue(BegriffeNegativGenerator.lauf(BegriffeNegativGenerator.SEED, 5000).texte()
                .equals(lauf.texte().subList(0, 5000)), "gleicher Seed, gleiche Saetze");
    }

    @Test
    void negativGenerator_kategorienEnthaltenWasSieVersprechen() {
        BegriffeNegativGenerator.Lauf lauf = BegriffeNegativGenerator.lauf(BegriffeNegativGenerator.SEED, 2000);
        List<String> basis = BegriffeNegativGenerator.basiswoerter10();
        for (int i = 0; i < 2000; i++) {
            int k = i % 10;
            String basen = lauf.basen().get(i);
            if (k < 5) {
                assertTrue(basen.isEmpty(), "Grundsatz in Kategorie ohne Fast-Treffer, Index " + i);
            } else {
                boolean enthaelt = false;
                for (String w : basis) {
                    enthaelt |= basen.contains(w);
                }
                assertTrue(enthaelt, "Grundsatz ohne Begriff, Index " + i);
                assertFalse(basen.equals(lauf.texte().get(i)), "Fast-Treffer gleich Grundsatz, Index " + i);
            }
        }
    }

    @Test
    void negativGenerator_referenz_keinEigenerFund_10erSatz() {
        negativGeneratorKeinFund10(BegriffePruefstand.REFERENZ);
    }

    @Test
    void produkt_negativGenerator_keinEigenerFund_10erSatz() {
        negativGeneratorKeinFund10(produkt());
    }

    private static void negativGeneratorKeinFund10(ScanFabrik fabrik) {
        BegriffeNegativGenerator.Lauf lauf = BegriffeNegativGenerator.lauf();
        Function<String, List<Finding>> scan = fabrik.bauen(null, EigeneBegriffeTestdaten.inhalt10());
        List<String> treffer = BegriffePruefstand.trefferIn(scan, lauf.texte());
        assertTrue(treffer.isEmpty(), "Treffer im Negativ-Generator mit dem 10er-Satz: " + ersteMeldungen(treffer));
    }

    @Test
    void negativGenerator_referenz_keinEigenerKandidat_500erSatzOhneTicketWoerter() {
        BegriffeNegativGenerator.Lauf lauf = BegriffeNegativGenerator.lauf();
        Referenz ref = Referenz.von(EigeneBegriffeTestdaten.satz500OhneTicketwoerter());
        int treffer = 0;
        for (String t : lauf.texte()) {
            treffer += ref.kandidaten(t).size();
        }
        assertTrue(treffer == 0, "Kandidaten im Negativ-Generator mit dem 500er-Satz: " + treffer);
        negativGeneratorKeinFund500(BegriffePruefstand.REFERENZ);
    }

    @Test
    void produkt_negativGenerator_keinEigenerFund_500erSatzOhneTicketWoerter() {
        negativGeneratorKeinFund500(produkt());
    }

    private static void negativGeneratorKeinFund500(ScanFabrik fabrik) {
        BegriffeNegativGenerator.Lauf lauf = BegriffeNegativGenerator.lauf();
        Function<String, List<Finding>> scan = fabrik.bauen(null,
                EigeneBegriffeTestdaten.inhalt500OhneTicketwoerter());
        List<String> t = BegriffePruefstand.trefferIn(scan, lauf.texte().subList(0, 20_000));
        assertTrue(t.isEmpty(), "Treffer mit dem 500er-Satz: " + ersteMeldungen(t));
    }

    @Test
    void negativGenerator_referenz_gegenbeleg_jederGrundsatzTrifftGenauEinmal() {
        negativGeneratorGegenbeleg(BegriffePruefstand.REFERENZ);
    }

    @Test
    void produkt_negativGenerator_gegenbeleg_jederGrundsatzTrifftGenauEinmal() {
        negativGeneratorGegenbeleg(produkt());
    }

    private static void negativGeneratorGegenbeleg(ScanFabrik fabrik) {
        BegriffeNegativGenerator.Lauf lauf = BegriffeNegativGenerator.lauf();
        Function<String, List<Finding>> scan = fabrik.bauen(null, EigeneBegriffeTestdaten.inhalt10());
        List<String> falsch = new ArrayList<>();
        int geprueft = 0;
        for (int i = 0; i < lauf.basen().size(); i++) {
            String basis = lauf.basen().get(i);
            if (basis.isEmpty()) {
                continue;
            }
            geprueft++;
            if (BegriffePruefstand.eigeneFunde(scan.apply(basis)) != 1) {
                falsch.add("Index " + i);
            }
        }
        assertTrue(geprueft == 50_000, "Zahl der Grundsaetze: " + geprueft);
        assertTrue(falsch.isEmpty(), "Grundsaetze ohne genau einen Fund: " + ersteMeldungen(falsch));
    }

    // ------------------------------------------------------------------ Positivkorpus (AK-45)

    @Test
    void positivkorpus_mindestzahlen_undJedeArt() {
        List<BegriffePositivKorpus.Fall> faelle = BegriffePositivKorpus.faelle();
        assertTrue(faelle.size() >= 40, "Faelle im Positivkorpus: " + faelle.size());
        assertTrue(faelle.size() == POSITIVKORPUS_FAELLE_IST, "Ist-Zahl der Faelle, gemessen " + faelle.size());
        Set<String> ids = new HashSet<>();
        Map<String, Integer> je = new java.util.TreeMap<>();
        Set<String> typen = new HashSet<>();
        for (BegriffePositivKorpus.Fall f : faelle) {
            assertTrue(ids.add(f.id()), "Fall-ID doppelt: " + f.id());
            assertTrue(BegriffePositivKorpus.KATEGORIEN.contains(f.kategorie()), "Kategorie von " + f.id());
            je.merge(f.kategorie(), 1, Integer::sum);
            for (Finding x : f.eigene()) {
                typen.add(x.type().name());
            }
        }
        assertTrue(je.get(BegriffePositivKorpus.WORT) >= 20, "Faelle WORT: " + je);
        assertTrue(je.get(BegriffePositivKorpus.RAND) >= 15, "Faelle RAND: " + je);
        assertTrue(je.get(BegriffePositivKorpus.ZUSAMMENSPIEL) >= 10, "Faelle ZUSAMMENSPIEL: " + je);
        assertTrue(typen.containsAll(List.of("PROGRAMM", "HOST", "KONTO", "PROJEKT", "BEGRIFF", "ROLLE")),
                "nicht alle Arten kommen vor: " + typen);
    }

    @Test
    void positivkorpus_erwartungenPassenZumText() {
        for (BegriffePositivKorpus.Fall f : BegriffePositivKorpus.faelle()) {
            for (Finding x : f.eigene()) {
                assertTrue(f.text().substring(x.start(), x.end()).equals(x.originalValue()), "Wert in " + f.id());
                assertTrue(BegriffePruefstand.QUELLE.equals(x.source()), "Quelle in " + f.id());
                assertTrue(x.confidence() == 0.95, "Konfidenz in " + f.id());
            }
            // aufsteigend nach Beginn, eigene Funde ueberlappen weder sich noch Bestandsfunde
            List<Finding> funde = f.funde();
            for (int i = 1; i < funde.size(); i++) {
                assertTrue(funde.get(i - 1).start() <= funde.get(i).start(), "Reihenfolge in " + f.id());
                assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "Ueberlappung in " + f.id());
            }
            assertTrue(funde.size() == f.eigene().size() + f.bestand().size(), "Zahl der Funde in " + f.id());
        }
    }

    @Test
    void positivkorpus_bestandsfundeStimmenMitDerAngabeImQuelltextUeberein() {
        // Der Bestand (Standard-Erkenner, Profil) liefert genau die Typen und Bereiche, die der Quelltext angibt:
        // so bleibt die Erwartung "Funde der frueheren Stufen unveraendert" an eine feste Angabe gebunden.
        for (BegriffePositivKorpus.Fall f : BegriffePositivKorpus.faelle()) {
            List<String> ist = new ArrayList<>();
            for (Finding x : f.funde()) {
                if (!BegriffePruefstand.QUELLE.equals(x.source())) {
                    ist.add(x.type().name() + x.start() + "-" + x.end());
                }
            }
            List<String> soll = new ArrayList<>();
            for (BegriffePositivKorpus.Marke m : f.bestand()) {
                soll.add(m.typ() + m.start() + "-" + m.ende());
            }
            assertTrue(ist.equals(soll), "Bestandsfunde in " + f.id() + ": " + ist.size() + " statt " + soll.size());
        }
    }

    @Test
    void positivkorpus_referenz_liefertGenauDieErwartetenFunde() {
        Set<String> alle = new HashSet<>(BegriffePositivKorpus.KATEGORIEN);
        List<String> abw = BegriffePruefstand.positivAbweichungen(BegriffePruefstand.REFERENZ, alle);
        assertTrue(abw.isEmpty(), "Abweichungen der Referenz im Positivkorpus: " + abw);
    }

    @Test
    void positivkorpus_aktiveKategorien_sindBekanntUndNurMitEchtemErkennerGesetzt() {
        assertTrue(AKTIVE_KATEGORIEN.isEmpty() || BegriffePruefstand.ECHT != null,
                "aktive Kategorien ohne echten Erkenner");
        assertTrue(BegriffePositivKorpus.KATEGORIEN.containsAll(AKTIVE_KATEGORIEN), "unbekannte aktive Kategorie");
    }

    @Test
    void produkt_positivkorpus_aktiveKategorien() {
        ScanFabrik echt = produkt();
        Assumptions.assumeFalse(AKTIVE_KATEGORIEN.isEmpty(), "AKTIVE_KATEGORIEN leer (ab T-3/T-4)");
        List<String> abw = BegriffePruefstand.positivAbweichungen(echt, AKTIVE_KATEGORIEN);
        assertTrue(abw.isEmpty(), "Abweichungen des Produkts im Positivkorpus: " + abw);
    }


    @Test
    void positivkorpus_typkonflikt_derFundDesProfilsBleibtUndDerEigeneBegriffEntfaellt() {
        int geprueft = 0;
        for (BegriffePositivKorpus.Fall f : BegriffePositivKorpus.faelle()) {
            if (!f.id().equals("Z-15") && !f.id().equals("Z-16")) {
                continue;
            }
            geprueft++;
            assertTrue(f.profil() != null, "Typkonflikt ohne Admin-Profil: " + f.id());
            boolean profilFund = false;
            for (Finding x : f.funde()) {
                profilFund |= "profil-wort".equals(x.source()) && x.type().name().equals("PROGRAMM");
            }
            assertTrue(profilFund, "Fund des Profils fehlt: " + f.id());
            for (Finding x : f.eigene()) {
                assertFalse(x.type().name().equals("PROGRAMM"), "eigener Fund mit dem Typ des Profils: " + f.id());
            }
            for (Eintrag e : f.begriffe()) {
                assertFalse(e.art().typ().equals("PROGRAMM"), "Begriff mit gleichem Typ wie im Profil: " + f.id());
            }
        }
        assertTrue(geprueft == 2, "Zahl der Typkonflikt-Faelle: " + geprueft);
    }

    // ------------------------------------------------------------------ Positiv-Generator (AK-46)

    @Test
    void positivGenerator_zehnKategorien_gueltigeBegriffeInGruppenZu500() {
        BegriffePositivGenerator.Lauf lauf = BegriffePositivGenerator.lauf();
        assertTrue(lauf.faelle().size() == BegriffePositivGenerator.ANZAHL, "Zahl der Faelle");
        assertTrue(lauf.gruppen() == 200, "Zahl der Gruppen: " + lauf.gruppen());
        for (int k = 0; k < 10; k++) {
            assertTrue(lauf.jeKategorie()[k] == 10_000,
                    "Faelle in Kategorie " + BegriffePositivGenerator.KATEGORIEN.get(k) + ": " + lauf.jeKategorie()[k]);
        }
        int kurz = Integer.MAX_VALUE;
        int lang = 0;
        for (BegriffePositivGenerator.Fall f : lauf.faelle()) {
            int n = f.begriff().wort().length();
            kurz = Math.min(kurz, n);
            lang = Math.max(lang, n);
        }
        assertTrue(kurz >= 3 && lang <= 60, "Laenge der Begriffe " + kurz + " bis " + lang);
        for (int g = 0; g < lauf.gruppen(); g++) {
            byte[] inhalt = lauf.gruppenInhalt(g);
            assertTrue(Referenz.grund(inhalt) == BegriffePruefstand.Grund.GUELTIG, "Gruppe " + g + " besteht nicht");
            assertTrue(inhalt.length < BegriffePruefstand.MAX_BYTES, "Gruppe " + g + " zu gross");
        }
    }

    @Test
    void positivGenerator_decktAlleSechsArtenZeichenklassenUndKategorien() {
        BegriffePositivGenerator.Lauf lauf = BegriffePositivGenerator.lauf(BegriffePositivGenerator.SEED, 5000);
        Set<String> typen = new HashSet<>();
        boolean umlaut = false;
        boolean ersatz = false;
        boolean ziffer = false;
        boolean unterstrich = false;
        boolean innererStrich = false;
        for (BegriffePositivGenerator.Fall f : lauf.faelle()) {
            String w = f.begriff().wort();
            typen.add(f.begriff().art().typ());
            umlaut |= w.chars().anyMatch(c -> c == 0xE4 || c == 0xF6 || c == 0xFC || c == 0xDF);
            ersatz |= w.codePoints().anyMatch(Character::isSupplementaryCodePoint);
            ziffer |= w.chars().anyMatch(Character::isDigit);
            unterstrich |= w.indexOf('_') > 0;
            innererStrich |= w.indexOf('-') > 0;
        }
        assertTrue(typen.equals(Set.of("PROGRAMM", "HOST", "KONTO", "PROJEKT", "BEGRIFF", "ROLLE")),
                "Arten: " + typen);
        assertTrue(umlaut && ersatz && ziffer && unterstrich && innererStrich,
                "Zeichenklassen: " + umlaut + ersatz + ziffer + unterstrich + innererStrich);
    }

    @Test
    void positivGenerator_referenz_genauEinFundUeberDasWort_keinFallVomBestandGedeckt() {
        positivGeneratorPruefen(BegriffePruefstand.REFERENZ);
    }

    @Test
    void produkt_positivGenerator_genauEinFundUeberDasWort() {
        positivGeneratorPruefen(produkt());
    }

    private static void positivGeneratorPruefen(ScanFabrik fabrik) {
        List<String> abw = BegriffePruefstand.generatorAbweichungen(fabrik, BegriffePositivGenerator.lauf());
        assertTrue(abw.size() == POSITIV_GENERATOR_VOM_BESTAND_GEDECKT_IST,
                "Abweichungen im Positiv-Generator (vom Bestand gedeckt oder falsch): " + ersteMeldungen(abw));
    }

    // ------------------------------------------------------------------ Roundtrip und Strukturerhalt (AK-28, AK-29)

    /** Zahl der Faelle des Positiv-Generators, die der Roundtrip-Test prueft (die ersten). */
    static final int ROUNDTRIP_GENERATOR_FAELLE = 20_000;

    @Test
    void roundtrip_referenz_positivkorpus_rueckuebersetzungZeichengleichUndPlatzhalterTraegtTyp() {
        roundtripPositivkorpus(BegriffePruefstand.REFERENZ);
    }

    @Test
    void produkt_roundtrip_positivkorpus_rueckuebersetzungZeichengleichUndPlatzhalterTraegtTyp() {
        roundtripPositivkorpus(produkt());
    }

    private static void roundtripPositivkorpus(ScanFabrik fabrik) {
        Set<String> alle = new HashSet<>(BegriffePositivKorpus.KATEGORIEN);
        List<String> abw = BegriffePruefstand.roundtripPositivAbweichungen(fabrik, alle);
        assertTrue(abw.isEmpty(), "Roundtrip-Abweichungen im Positivkorpus: " + abw);
    }

    @Test
    void roundtrip_referenz_positivGenerator_ersteZwanzigtausendFaelle() {
        roundtripGenerator(BegriffePruefstand.REFERENZ);
    }

    @Test
    void produkt_roundtrip_positivGenerator_ersteZwanzigtausendFaelle() {
        roundtripGenerator(produkt());
    }

    private static void roundtripGenerator(ScanFabrik fabrik) {
        BegriffePositivGenerator.Lauf lauf = BegriffePositivGenerator.lauf(BegriffePositivGenerator.SEED,
                ROUNDTRIP_GENERATOR_FAELLE);
        List<String> abw = BegriffePruefstand.roundtripGeneratorAbweichungen(fabrik, lauf,
                ROUNDTRIP_GENERATOR_FAELLE);
        assertTrue(abw.isEmpty(), "Roundtrip-Abweichungen im Positiv-Generator: " + ersteMeldungen(abw));
    }

    // ------------------------------------------------------------------ null als Text (AK-31)

    @Test
    void nullText_referenz_wirftNullPointerExceptionMitMeldungText() {
        List<String> abw = BegriffePruefstand.nullAbweichungen(BegriffePruefstand.REFERENZ);
        assertTrue(abw.isEmpty(), "null als Text: " + abw);
    }

    @Test
    void produkt_nullText_wirftNullPointerExceptionMitMeldungText() {
        List<String> abw = BegriffePruefstand.nullAbweichungen(produkt());
        assertTrue(abw.isEmpty(), "null als Text: " + abw);
    }

    @Test
    void positivGenerator_deterministisch() {
        BegriffePositivGenerator.Lauf a = BegriffePositivGenerator.lauf(BegriffePositivGenerator.SEED, 3000);
        BegriffePositivGenerator.Lauf b = BegriffePositivGenerator.lauf();
        for (int i = 0; i < 3000; i++) {
            assertTrue(a.faelle().get(i).text().equals(b.faelle().get(i).text()), "Text Index " + i);
            assertTrue(a.faelle().get(i).begriff().wort().equals(b.faelle().get(i).begriff().wort()),
                    "Begriff Index " + i);
        }
    }

    // ------------------------------------------------------------------ Grenzlast-Eingaben (AK-51)

    @Test
    void grenzlast_dreizehnEingaben_jeEineMillionZeichen_erwarteteFundzahlBelegtDieReferenz() {
        List<BegriffeGrenzlastEingaben.Eingabe> eingaben = BegriffeGrenzlastEingaben.eingaben();
        assertTrue(eingaben.size() == 13, "Zahl der Eingaben: " + eingaben.size());
        Referenz ref = Referenz.aus(BegriffeGrenzlastEingaben.begriffe());
        assertNotNull(ref, "Begriffe der Grenzlast bestehen");
        for (BegriffeGrenzlastEingaben.Eingabe e : eingaben) {
            assertTrue(e.text().length() == BegriffeGrenzlastEingaben.LAENGE, "Laenge der Eingabe " + e);
            assertTrue(ref.kandidaten(e.text()).size() == e.funde(), "Fundzahl der Eingabe " + e);
        }
        assertTrue(eingaben.get(11).funde() == 10_000, "Formel: Fuellwoerter mit Begriff je 100 Zeichen");
        assertTrue(eingaben.get(12).funde() == 0, "nur Fast-Treffer");
    }

    @Test
    void grenzlast_einheiten_haben100Zeichen_undDasMaximalprofilIstGueltig() {
        assertTrue(BegriffeGrenzlastEingaben.einheitMitBegriff().length() == 100, "Einheit mit Begriff");
        assertTrue(BegriffeGrenzlastEingaben.einheitFastTreffer().length() == 100, "Einheit Fast-Treffer");
        assertTrue(BegriffeGrenzlastEingaben.adminProfil().length > 1000, "Maximalprofil");
        assertTrue(Referenz.grund(BegriffeGrenzlastEingaben.begriffe()) == BegriffePruefstand.Grund.GUELTIG,
                "500 Begriffe der Grenzlast");
    }

    // ------------------------------------------------------------------ Referenz-Selbsttests

    @Test
    void referenz_woerter_laeufeAusWortzeichenOhneBindestrichAmRand() {
        assertTrue(rahmen("ArvisPro, SRV-APP07; --x-- _a_ b").equals("ArvisPro|SRV-APP07|x|_a_|b"), "Woerter");
        assertTrue(rahmen("a-b-").equals("a-b"), "Rand-Bindestrich");
        assertTrue(rahmen("---").isEmpty(), "nur Bindestriche");
        assertTrue(rahmen("Caf" + EAKUT + " na" + IUML + "ve").equals("Caf" + EAKUT + "|na" + IUML + "ve"), "Umlaute");
        assertTrue(rahmen("e" + AKUT + "x").equals("e" + AKUT + "x"), "kombinierendes Zeichen gehoert zum Wort");
        assertTrue(rahmen("ab" + DESERET_KLEIN + "cd").equals("ab" + DESERET_KLEIN + "cd"),
                "Ersatzzeichenpaar ist ein Buchstabe");
        assertTrue(rahmen("a" + NBSP + "b" + EMSP + "c").equals("a|b|c"), "geschuetzte Leerzeichen trennen");
    }

    private static String rahmen(String text) {
        List<String> teile = new ArrayList<>();
        for (int[] w : Referenz.woerter(text)) {
            teile.add(text.substring(w[0], w[1]));
        }
        return String.join("|", teile);
    }

    @Test
    void referenz_falte_jeCodepoint() {
        assertTrue(Referenz.falte("ArvisPRO").equals("arvispro"), "ASCII");
        assertTrue(Referenz.falte(UE_GROSS + "bung").equals(UE_KLEIN + "bung"), "Umlaut");
        assertTrue(Referenz.falte("STRA" + SZ + "E").equals("stra" + SZ + "e"), "Eszett bleibt");
        assertFalse(Referenz.falte("STRASSE").equals(Referenz.falte("STRA" + SZ + "E")), "ss ist nicht Eszett");
        assertTrue(Referenz.falte(DESERET_GROSS).equals(DESERET_KLEIN), "Zeichen ausserhalb der Grundebene");
    }

    @Test
    void referenz_lueckenregel_stueckeAusserhalbFruehererFunde() {
        FindingType prog = new FindingType("PROGRAMM");
        FindingType ip = new FindingType("IP");
        String text = "0123456789012345678901234567890";
        Finding alt = new Finding(ip, text.substring(14, 24), 14, 24, 0.9, "ip");
        Finding kand = new Finding(prog, text.substring(5, 17), 5, 17, 0.95, BegriffePruefstand.QUELLE);
        List<Finding> ergebnis = Referenz.mitBestand(text, List.of(alt), List.of(kand));
        assertTrue(ergebnis.size() == 2, "Zahl der Funde");
        assertTrue(ergebnis.get(0).start() == 5 && ergebnis.get(0).end() == 14
                && ergebnis.get(0).source().equals(BegriffePruefstand.QUELLE), "Stueck vor dem alten Fund");
        assertTrue(ergebnis.get(1).equals(alt), "alter Fund unveraendert");
        // Kandidat ganz in einem alten Fund: entfaellt
        Finding drin = new Finding(prog, text.substring(16, 20), 16, 20, 0.95, BegriffePruefstand.QUELLE);
        assertTrue(Referenz.mitBestand(text, List.of(alt), List.of(drin)).equals(List.of(alt)), "Kandidat entfaellt");
        // alter Fund mitten im Kandidaten: zwei Stuecke
        Finding gross = new Finding(prog, text.substring(10, 28), 10, 28, 0.95, BegriffePruefstand.QUELLE);
        List<Finding> zwei = Referenz.mitBestand(text, List.of(alt), List.of(gross));
        assertTrue(zwei.size() == 3, "zwei Stuecke und der alte Fund");
        assertTrue(zwei.get(0).start() == 10 && zwei.get(0).end() == 14, "linkes Stueck");
        assertTrue(zwei.get(2).start() == 24 && zwei.get(2).end() == 28, "rechtes Stueck");
        // kein alter Fund: der Kandidat bleibt unveraendert
        assertTrue(Referenz.mitBestand(text, List.of(), List.of(kand)).equals(List.of(kand)), "ohne Bestand");
    }

    @Test
    void referenz_kandidaten_ganzeWoerterMitQuelleUndKonfidenz() {
        Referenz ref = Referenz.aus(EigeneBegriffeTestdaten.e1());
        assertNotNull(ref, "E1 besteht");
        List<Finding> funde = ref.kandidaten("Der ArvisPro und SRV-APP07, nicht ArvisProfi.");
        assertTrue(funde.size() == 2, "Zahl der Kandidaten");
        assertTrue(funde.get(0).type().name().equals("PROGRAMM") && funde.get(0).start() == 4
                && funde.get(0).end() == 12, "erster Kandidat");
        assertTrue(funde.get(1).type().name().equals("HOST"), "zweiter Kandidat");
        for (Finding f : funde) {
            assertTrue(f.confidence() == 0.95 && BegriffePruefstand.QUELLE.equals(f.source()), "Konfidenz, Quelle");
        }
        assertTrue(ref.kandidaten("x".repeat(300)).isEmpty(), "Wort mit 300 Zeichen ohne Treffer");
    }

    // ------------------------------------------------------------------ Gegenproben (jede Pruefregel kann anschlagen)

    @Test
    void gegenprobe_alleswirdFund_schlaegtImKorpusUndImGeneratorAn() {
        ScanFabrik alles = (profil, begriffe) -> text -> text.isEmpty() ? List.of()
                : List.of(new Finding(new FindingType("PROGRAMM"), text, 0, text.length(), 0.95,
                        BegriffePruefstand.QUELLE));
        assertFalse(BegriffePruefstand.korpusTreffer(alles, EigeneBegriffeTestdaten.inhalt10()).isEmpty(), "Korpus");
        BegriffeNegativGenerator.Lauf lauf = BegriffeNegativGenerator.lauf(BegriffeNegativGenerator.SEED, 500);
        assertFalse(BegriffePruefstand.trefferIn(alles.bauen(null, EigeneBegriffeTestdaten.inhalt10()), lauf.texte())
                .isEmpty(), "Generator");
    }

    @Test
    void gegenprobe_teilwortTreffer_schlaegtBeiFastTreffernAn() {
        // eine Scanfunktion ohne Wortgrenze: jedes Vorkommen eines Begriffs als Zeichenfolge ist ein Fund
        ScanFabrik ohneGrenze = (profil, begriffe) -> {
            List<Eintrag> liste = Referenz.lesen(begriffe);
            return text -> {
                List<Finding> funde = new ArrayList<>();
                String klein = text.toLowerCase(Locale.ROOT);
                for (Eintrag e : liste) {
                    String w = e.wort().toLowerCase(Locale.ROOT);
                    int i = klein.indexOf(w);
                    while (i >= 0) {
                        funde.add(new Finding(new FindingType(e.art().typ()), text.substring(i, i + w.length()), i,
                                i + w.length(), 0.95, BegriffePruefstand.QUELLE));
                        i = klein.indexOf(w, i + 1);
                    }
                }
                return funde;
            };
        };
        List<String> korpus = BegriffePruefstand.korpusTreffer(ohneGrenze, EigeneBegriffeTestdaten.inhalt10());
        assertFalse(korpus.isEmpty(), "Korpus schlaegt an");
        BegriffeNegativGenerator.Lauf lauf = BegriffeNegativGenerator.lauf(BegriffeNegativGenerator.SEED, 5000);
        assertFalse(BegriffePruefstand.trefferIn(ohneGrenze.bauen(null, EigeneBegriffeTestdaten.inhalt10()),
                lauf.texte()).isEmpty(), "Generator schlaegt an");
    }

    @Test
    void gegenprobe_nichtsWirdFund_schlaegtImPositivkorpusUndImPositivGeneratorAn() {
        ScanFabrik nichts = (profil, begriffe) -> text -> List.of();
        Set<String> alle = new HashSet<>(BegriffePositivKorpus.KATEGORIEN);
        assertFalse(BegriffePruefstand.positivAbweichungen(nichts, alle).isEmpty(), "Positivkorpus");
        BegriffePositivGenerator.Lauf lauf = BegriffePositivGenerator.lauf(BegriffePositivGenerator.SEED, 1000);
        assertTrue(BegriffePruefstand.generatorAbweichungen(nichts, lauf).size() == 1000, "Positiv-Generator");
    }

    @Test
    void gegenprobe_veraenderteFunde_schlagenImPositivkorpusUndImPositivGeneratorAn() {
        Set<String> alle = new HashSet<>(BegriffePositivKorpus.KATEGORIEN);
        BegriffePositivGenerator.Lauf lauf = BegriffePositivGenerator.lauf(BegriffePositivGenerator.SEED, 1000);
        Map<String, ScanFabrik> falsche = new java.util.LinkedHashMap<>();
        falsche.put("falscher Typ", mutiert(l -> jedesFund(l,
                f -> mit(f, new FindingType("FALSCH"), f.start(), f.end(), f.confidence(), f.source()))));
        falsche.put("falscher Bereich", mutiert(l -> jedesFund(l,
                f -> mit(f, f.type(), f.start() + 1, f.end() + 1, f.confidence(), f.source()))));
        falsche.put("zu kurzer Bereich", mutiert(l -> jedesFund(l,
                f -> mit(f, f.type(), f.start(), f.end() - 1, f.confidence(), f.source()))));
        falsche.put("falsche Quelle", mutiert(l -> jedesFund(l,
                f -> mit(f, f.type(), f.start(), f.end(), f.confidence(), "manuell"))));
        falsche.put("falsche Konfidenz", mutiert(l -> jedesFund(l,
                f -> mit(f, f.type(), f.start(), f.end(), 0.9, f.source()))));
        falsche.put("ein Fund zu viel", mutiert(l -> {
            List<Finding> neu = new ArrayList<>(l);
            neu.addAll(l);
            return neu;
        }));
        falsche.put("Bestandsfunde fehlen", mutiert(l -> {
            List<Finding> neu = new ArrayList<>();
            for (Finding f : l) {
                if (BegriffePruefstand.QUELLE.equals(f.source())) {
                    neu.add(f);
                }
            }
            return neu;
        }));
        for (Map.Entry<String, ScanFabrik> e : falsche.entrySet()) {
            assertFalse(BegriffePruefstand.positivAbweichungen(e.getValue(), alle).isEmpty(),
                    "Positivkorpus schlaegt nicht an bei: " + e.getKey());
            if (!e.getKey().equals("Bestandsfunde fehlen")) {
                assertFalse(BegriffePruefstand.generatorAbweichungen(e.getValue(), lauf).isEmpty(),
                        "Positiv-Generator schlaegt nicht an bei: " + e.getKey());
            }
        }
    }

    @Test
    void gegenprobe_roundtripUndNullText_schlagenAn() {
        ScanFabrik nichts = (profil, begriffe) -> text -> List.of();
        Set<String> alle = new HashSet<>(BegriffePositivKorpus.KATEGORIEN);
        assertFalse(BegriffePruefstand.roundtripPositivAbweichungen(nichts, alle).isEmpty(), "Platzhalter fehlt");
        BegriffePositivGenerator.Lauf lauf = BegriffePositivGenerator.lauf(BegriffePositivGenerator.SEED, 1000);
        assertTrue(BegriffePruefstand.roundtripGeneratorAbweichungen(nichts, lauf, 1000).size() == 1000,
                "Platzhalter fehlt im Generator");
        ScanFabrik falscherTyp = mutiert(l -> jedesFund(l,
                f -> mit(f, new FindingType("FALSCH"), f.start(), f.end(), f.confidence(), f.source())));
        assertFalse(BegriffePruefstand.roundtripPositivAbweichungen(falscherTyp, alle).isEmpty(), "falscher Typ");
        assertFalse(BegriffePruefstand.roundtripGeneratorAbweichungen(falscherTyp, lauf, 1000).isEmpty(),
                "falscher Typ im Generator");
        assertFalse(BegriffePruefstand.nullAbweichungen(nichts).isEmpty(), "keine Ausnahme bei null");
        ScanFabrik falscheMeldung = (profil, begriffe) -> text -> {
            throw new NullPointerException("falsch");
        };
        assertFalse(BegriffePruefstand.nullAbweichungen(falscheMeldung).isEmpty(), "falsche Meldung bei null");
        ScanFabrik falscheAusnahme = (profil, begriffe) -> text -> {
            throw new IllegalStateException("text");
        };
        assertFalse(BegriffePruefstand.nullAbweichungen(falscheAusnahme).isEmpty(), "falsche Ausnahme bei null");
    }

    @Test
    void gegenprobe_inhaltspruefer_alleGueltigUndAlleAbgelehnt_schlagenAn() {
        assertFalse(BegriffePruefstand.inhaltAbweichungen(inhalt -> "GUELTIG").isEmpty(), "alles gueltig");
        for (BegriffePruefstand.Grund g : BegriffePruefstand.Grund.values()) {
            if (g != BegriffePruefstand.Grund.GUELTIG) {
                assertFalse(BegriffePruefstand.inhaltAbweichungen(inhalt -> g.name()).isEmpty(),
                        "alles abgelehnt mit " + g);
            }
        }
        // jeder Grund wird verlangt: ein Pruefer, der nur einen Grund auslaesst, faellt auf
        for (BegriffePruefstand.Grund g : BegriffePruefstand.Grund.values()) {
            assertFalse(BegriffePruefstand.inhaltAbweichungen(inhalt -> {
                String ist = BegriffePruefstand.REFERENZ_INHALT.grund(inhalt);
                return g.name().equals(ist) ? "UNBEKANNT" : ist;
            }).isEmpty(), "Pruefer ohne den Grund " + g);
        }
    }

    @Test
    void gegenprobe_markierungspruefer_schlagenAn() {
        assertFalse(BegriffePruefstand.markierungAbweichungen(
                (text, start, ende) -> new BegriffePruefstand.Markierung(start, ende, null)).isEmpty(), "alles ok");
        for (Ablehnung a : Ablehnung.values()) {
            assertFalse(BegriffePruefstand.markierungAbweichungen(
                    (text, start, ende) -> new BegriffePruefstand.Markierung(start, ende, a)).isEmpty(),
                    "alles abgelehnt mit " + a);
        }
        // richtige Ablehnung, aber der Bereich wird nicht gekuerzt: die Faelle mit Leerraum schlagen an
        assertFalse(BegriffePruefstand.markierungAbweichungen((text, start, ende) -> {
            BegriffePruefstand.Markierung m = Referenz.pruefeMarkierung(text, start, ende);
            return new BegriffePruefstand.Markierung(start, ende, m.ablehnung());
        }).isEmpty(), "ungekuerzter Bereich");
        // Ausnahme statt Ergebnis
        assertFalse(BegriffePruefstand.markierungAbweichungen((text, start, ende) -> {
            throw new IllegalStateException("x");
        }).isEmpty(), "Ausnahme");
        // ein Pruefer ohne Wortteil-Regel
        assertFalse(BegriffePruefstand.markierungAbweichungen((text, start, ende) -> {
            BegriffePruefstand.Markierung m = Referenz.pruefeMarkierung(text, start, ende);
            return m.ablehnung() == Ablehnung.WORTTEIL ? new BegriffePruefstand.Markierung(m.start(), m.ende(), null)
                    : m;
        }).isEmpty(), "ohne Wortteil-Regel");
    }

    @Test
    void gegenprobe_neuPruefer_undBereichsfehler_schlagenAn() {
        assertFalse(BegriffePruefstand.neuAbweichungen((gemerkt, wort) -> null).isEmpty(), "nie abgelehnt");
        assertFalse(BegriffePruefstand.neuAbweichungen((gemerkt, wort) -> "BEREITS_GEMERKT").isEmpty(),
                "immer gemerkt");
        assertFalse(BegriffePruefstand.neuAbweichungen((gemerkt, wort) -> "GRENZE_ERREICHT").isEmpty(),
                "immer Grenze");
        // ohne Faltung (Gross- und Kleinschreibung zaehlt) faellt auf
        assertFalse(BegriffePruefstand.neuAbweichungen((gemerkt, wort) -> gemerkt.contains(wort) ? "BEREITS_GEMERKT"
                : gemerkt.size() >= 500 ? "GRENZE_ERREICHT" : null).isEmpty(), "ohne Faltung");
        // Grenze vor Doppelt statt Doppelt vor Grenze faellt auf
        assertFalse(BegriffePruefstand.neuAbweichungen((gemerkt, wort) -> gemerkt.size() >= 500 ? "GRENZE_ERREICHT"
                : BegriffePruefstand.REFERENZ_NEU.pruefe(gemerkt, wort)).isEmpty(), "Grenze zuerst");
        assertFalse(BegriffePruefstand.bereichsfehlerAbweichungen((text, start, ende) ->
                new BegriffePruefstand.Markierung(start, ende, null)).isEmpty(), "ohne Ausnahme");
        assertFalse(BegriffePruefstand.bereichsfehlerAbweichungen((text, start, ende) -> {
            throw new IllegalArgumentException("x");
        }).isEmpty(), "falsche Ausnahme");
        assertFalse(BegriffePruefstand.bereichsfehlerAbweichungen((text, start, ende) -> {
            throw new IndexOutOfBoundsException(text);
        }).isEmpty(), "Text in der Meldung");
        assertFalse(BegriffePruefstand.bereichsfehlerAbweichungen((text, start, ende) -> {
            throw new NullPointerException("falsch");
        }).isEmpty(), "falsche Meldung der NullPointerException");
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_testdaten_negativkorpus_positivkorpus() {
        List<String> testdaten = new ArrayList<>();
        testdaten.add(new String(EigeneBegriffeTestdaten.e1(), StandardCharsets.UTF_8));
        testdaten.add(new String(EigeneBegriffeTestdaten.inhalt10(), StandardCharsets.UTF_8));
        testdaten.add(new String(EigeneBegriffeTestdaten.inhalt500(), StandardCharsets.UTF_8));
        testdaten.add(new String(EigeneBegriffeTestdaten.inhalt500OhneTicketwoerter(), StandardCharsets.UTF_8));
        testdaten.add(EigeneBegriffeTestdaten.MARKE + EigeneBegriffeTestdaten.QUELLE
                + EigeneBegriffeTestdaten.GRENZLAST_BEGRIFF + EigeneBegriffeTestdaten.SEED_SATZ500);
        List<String> abw = new ArrayList<>();
        siegel(abw, "Testdaten", SIEGEL_TESTDATEN, BegriffePruefstand.sha256Ueber(testdaten));
        siegel(abw, "Negativkorpus", SIEGEL_NEGATIVKORPUS, BegriffePruefstand.sha256Ueber(
                BegriffePruefstand.negativSaetze()));
        List<String> positiv = new ArrayList<>();
        for (BegriffePositivKorpus.Fall f : BegriffePositivKorpus.faelle()) {
            positiv.add(repr(f));
        }
        siegel(abw, "Positivkorpus", SIEGEL_POSITIVKORPUS, BegriffePruefstand.sha256Ueber(positiv));
        assertTrue(abw.isEmpty(), "Siegel weichen ab: " + abw);
    }

    /** Haelt eine Abweichung des Siegels samt gemessenem Wert fest (ein Hash, kein Inhalt). */
    private static void siegel(List<String> abweichungen, String name, String soll, String ist) {
        if (!soll.equals(ist)) {
            abweichungen.add(name + ", gemessen " + ist);
        }
    }

    @Test
    void siegel_generatoren_undGrenzlast() {
        BegriffeNegativGenerator.Lauf neg = BegriffeNegativGenerator.lauf();
        List<String> abw = new ArrayList<>();
        siegel(abw, "Negativ-Generator Saetze", SIEGEL_NEGATIV_GENERATOR_TEXTE,
                BegriffePruefstand.sha256Ueber(neg.texte()));
        siegel(abw, "Negativ-Generator Grundsaetze", SIEGEL_NEGATIV_GENERATOR_BASEN,
                BegriffePruefstand.sha256Ueber(neg.basen()));
        BegriffePositivGenerator.Lauf pos = BegriffePositivGenerator.lauf();
        List<String> ptexte = new ArrayList<>();
        List<String> pbegriffe = new ArrayList<>();
        for (BegriffePositivGenerator.Fall f : pos.faelle()) {
            ptexte.add(f.text() + "|" + f.erwartet().start() + "-" + f.erwartet().end() + "|"
                    + f.erwartet().type().name());
            pbegriffe.add(f.begriff().wort() + ":" + f.begriff().art().typ());
        }
        siegel(abw, "Positiv-Generator Saetze", SIEGEL_POSITIV_GENERATOR_TEXTE,
                BegriffePruefstand.sha256Ueber(ptexte));
        siegel(abw, "Positiv-Generator Begriffe", SIEGEL_POSITIV_GENERATOR_BEGRIFFE,
                BegriffePruefstand.sha256Ueber(pbegriffe));
        List<String> grenz = new ArrayList<>();
        for (BegriffeGrenzlastEingaben.Eingabe e : BegriffeGrenzlastEingaben.eingaben()) {
            grenz.add(e.name() + "|" + e.funde() + "|" + BegriffePruefstand.sha256(e.text()));
        }
        siegel(abw, "Grenzlast", SIEGEL_GRENZLAST, BegriffePruefstand.sha256Ueber(grenz));
        assertTrue(abw.isEmpty(), "Siegel weichen ab: " + abw);
    }
}
