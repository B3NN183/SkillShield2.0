package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Differenztest alt gegen neu fuer das Feature profil-grundlage (Plan Kapitel 7.3, T-4 und T-5; Anforderung AK-34,
 * AK-35, AK-37): Er vergleicht {@code TextScanner.standard()} (alt) mit dem {@link ProfilScanner} mit Profil A (T-4)
 * und mit Profil B (T-5, neu) auf den
 * 22 versiegelten Mengen von {@link ProfilStandSiegelTest} sowie dem Negativkorpus, dem Positivkorpus und den ersten
 * 20 000 Texten des Negativ-Generators des Profil-Pruefstands. Je Text gilt:
 * <ol>
 * <li>jeder Fund von alt steht feldgleich in der neuen Liste;</li>
 * <li>jeder weitere Fund hat einen Profiltyp (kein eingebauter Typ, Quelle {@code profil-...}) und ueberlappt keinen
 * Fund von alt;</li>
 * <li>die Abdeckung der neuen Liste ist die von alt vereinigt mit den Positionen der Kandidaten des Profil-Erkenners
 * (Schutzgarantie und nichts darueber hinaus).</li>
 * </ol>
 * Die Zahl der zusaetzlichen Funde je Menge ist exakt festgehalten ({@link #ZUSAETZLICH_A}); jeder zusaetzliche Fund
 * in einer Bestandsmenge steht einzeln im Bericht (Menge, Textindex, Bereich, Typ, Quelle). Zulaessige Ausnahmen gibt
 * es keine. Der Weg "ohne Profil" liefert ueber alle 22 Mengen die Siegel von T-1 (AK-35). Meldungen nennen nur
 * Menge, Textindex, Bereich, Typ und Quelle, nie Text oder Wert. Die Gegenproben belegen, dass der Vergleich
 * anschlaegt.
 */
class ProfilDifferenzTest {

    private static final Set<String> EINGEBAUT = Set.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR", "BSNR",
            "PASSWORT", "TOKEN", "TEXT");

    static final String PROFIL_NEGATIVKORPUS = "Profil-Negativkorpus";
    static final String PROFIL_POSITIVKORPUS = "Profil-Positivkorpus";
    static final String PROFIL_GENERATOR_20000 = "Profil-Negativ-Generator (20000)";

    /** Zusaetzliche Funde je Menge mit Profil A (gemessen in T-4). */
    static final Map<String, Integer> ZUSAETZLICH_A = zusaetzlichA();

    private static Map<String, Integer> zusaetzlichA() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String name : ProfilStandSiegelTest.NAMEN) {
            m.put(name, 0);
        }
        // Das Referenz-Ticket hat genau einen zusaetzlichen Fund: PROGRAMM ueber ArvisPro im Satz (AK-58 Punkt 2)
        m.put(ProfilStandSiegelTest.REFERENZ_TICKET, 1);
        m.put(PROFIL_NEGATIVKORPUS, 0);
        // Die Faelle des Profil-Positivkorpus enthalten ArvisPro absichtlich (18 freie Vorkommen)
        m.put(PROFIL_POSITIVKORPUS, 18);
        m.put(PROFIL_GENERATOR_20000, 0);
        return m;
    }

    /**
     * Zusaetzliche Funde je Menge mit Profil B (gemessen in T-5). Die Zahlen stehen in {@link #zusaetzlichB()}; jeder
     * Fund in einer Bestandsmenge ist im Bericht einzeln genannt.
     */
    static final Map<String, Integer> ZUSAETZLICH_B = zusaetzlichB();

    private static Map<String, Integer> zusaetzlichB() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String name : ProfilStandSiegelTest.NAMEN) {
            m.put(name, 0);
        }
        // Die Geheimnis-Mengen enthalten Konten mit dem Praefix svc_ und Hosts mit srv-/dbsrv-: Profil B ersetzt sie
        // (KONTO und HOST, Quelle profil-praefix); in den 15 Bestandsmengen gibt es keinen zusaetzlichen Fund.
        m.put(ProfilStandSiegelTest.NEGATIVKORPUS, 10);
        // Umgestellt durch server-hosts-erkennung T-5: alt 13; neu 12, der Profil-Fund HOST (dbsrv-ora01) im
        // Oracle-Ziel des Eintrags 172 entfaellt, weil er ganz im Fund jdbc-host liegt (AK-32).
        m.put(ProfilStandSiegelTest.POSITIVKORPUS, 12);
        m.put(ProfilStandSiegelTest.NEGATIV_GENERATOR, 29235);
        m.put(ProfilStandSiegelTest.POSITIV_GENERATOR, 20070);
        m.put(ProfilStandSiegelTest.VERLETZEND_GENERATOR, 19819);
        m.put(ProfilStandSiegelTest.MISCHMENGE, 4480);
        // Referenz-Ticket: genau die elf Profil-Funde aus AK-58 Punkt 3.
        // Umgestellt durch server-hosts-erkennung T-5: alt 11; neu 10, der Profil-Fund dbsrv-ora01 in der
        // Verbindungszeile (HOST[553,564)) entfaellt zugunsten des Funds jdbc-host ueber den ganzen FQDN (AK-32).
        m.put(ProfilStandSiegelTest.REFERENZ_TICKET, 10);
        m.put(PROFIL_NEGATIVKORPUS, 0);
        // Die Faelle des Profil-Positivkorpus enthalten die Woerter der Profile absichtlich (69 Stellen mit Profil B)
        m.put(PROFIL_POSITIVKORPUS, 69);
        m.put(PROFIL_GENERATOR_20000, 0);
        return m;
    }

    /** Ergebnis des Vergleichs einer Menge. */
    record Messung(String menge, int texte, int funde, int zusaetzlich, List<String> verstoesse,
            List<String> zusatzFunde) {

        String kurz() {
            return menge + "|texte=" + texte + "|funde=" + funde + "|zusaetzlich=" + zusaetzlich;
        }
    }

    // ------------------------------------------------------------------ Scanner

    private static ProfilScanner scannerA() {
        return new ProfilScanner(TextScanner.standard(), erkennerA());
    }

    private static Recognizer erkennerA() {
        return erkenner("profil-a.txt");
    }

    private static Recognizer erkenner(String datei) {
        return ProfilLeser.lesen(ProfilPruefstand.bytes(datei), "ab".repeat(32)).erkenner();
    }

    // ------------------------------------------------------------------ Vergleich

    private static boolean ueberlappt(Finding a, Finding b) {
        return a.start() < b.end() && b.start() < a.end();
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        for (Finding f : funde) {
            bits.set(f.start(), f.end());
        }
        return bits;
    }

    private static String bereich(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.source();
    }

    /** Vergleicht alt und neu auf den Texten einer Menge; {@code kandidaten} sind die Funde des Profil-Erkenners. */
    static Messung vergleiche(String menge, List<String> texte, Function<String, List<Finding>> alt,
            Function<String, List<Finding>> neu, Function<String, List<Finding>> kandidaten) {
        int funde = 0;
        int zusaetzlich = 0;
        List<String> verstoesse = new ArrayList<>();
        List<String> zusatz = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            List<Finding> a = alt.apply(text);
            List<Finding> n = neu.apply(text);
            funde += a.size();
            for (Finding f : a) {
                if (!n.contains(f)) {
                    verstoesse.add(menge + "#" + i + ": Fund von alt fehlt oder ist veraendert " + bereich(f));
                }
            }
            for (Finding g : n) {
                if (a.contains(g)) {
                    continue;
                }
                zusaetzlich++;
                zusatz.add(menge + "#" + i + ": " + bereich(g));
                if (EINGEBAUT.contains(g.type().name()) || !g.source().startsWith("profil-")) {
                    verstoesse.add(menge + "#" + i + ": weiterer Fund ohne Profiltyp " + bereich(g));
                }
                for (Finding f : a) {
                    if (ueberlappt(f, g)) {
                        verstoesse.add(menge + "#" + i + ": weiterer Fund ueberlappt " + bereich(g));
                        break;
                    }
                }
            }
            BitSet soll = abdeckung(a);
            soll.or(abdeckung(kandidaten.apply(text)));
            if (!soll.equals(abdeckung(n))) {
                verstoesse.add(menge + "#" + i + ": Abdeckung neu ist nicht alt plus Kandidaten");
            }
        }
        return new Messung(menge, texte.size(), funde, zusaetzlich, verstoesse, zusatz);
    }

    private static List<String> texteDerMenge(String name) {
        switch (name) {
            case PROFIL_NEGATIVKORPUS:
                return ProfilPruefstand.negativSaetze();
            case PROFIL_POSITIVKORPUS:
                List<String> positiv = new ArrayList<>();
                ProfilPositivKorpus.faelle().forEach(f -> positiv.add(f.text()));
                return positiv;
            case PROFIL_GENERATOR_20000:
                return new ArrayList<>(ProfilNegativGenerator.lauf().texte().subList(0, 20_000));
            default:
                return ProfilStandSiegelTest.texte(name);
        }
    }

    /** Vergleicht eine Menge mit einem Profil; Texte und Funde von alt gegen das Siegel (soweit versiegelt). */
    private static Messung messeMitProfil(String name, String profilDatei) {
        Recognizer erkenner = erkenner(profilDatei);
        ProfilScanner neu = new ProfilScanner(TextScanner.standard(), erkenner);
        Messung m = vergleiche(name, texteDerMenge(name), TextScanner.standard()::scan, neu::scan, erkenner::detect);
        String siegel = ProfilStandSiegelTest.SIEGEL.get(name);
        if (siegel != null) {
            // Umgestellt durch server-hosts-erkennung T-5: alt: Texte und Funde von standard() gegen das Siegel;
            // neu: standard() ohne die Funde der sechs Quellen des Features gegen dasselbe, unveraenderte Siegel
            // (Plan 6.6). Der Vergleich alt gegen neu (m) bleibt mit standard() einschliesslich dieser Funde.
            // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Telefon-Funde.
            // Gemessen: ohne Filter schlaegt der Test an (Menge Generatoren, Text 3911: ein Fund des Features).
            // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der fuenf
            // Quellen des Features; gemessen: ohne Filter schlaegt der Test an (Teil 1c: 23 Funde mehr).
            assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(List.of(name),
                    NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(
                            ServerStand.ohneServerFunde(TextScanner.standard()::scan)))),
                    name + ": Siegel");
        }
        return m;
    }

    private static void pruefeMengen(List<String> namen) {
        pruefeMengen(namen, "profil-a.txt", ZUSAETZLICH_A);
    }

    private static void pruefeMengen(List<String> namen, String profilDatei, Map<String, Integer> erwartet) {
        for (String name : namen) {
            Messung m = messeMitProfil(name, profilDatei);
            assertEquals(List.of(), m.verstoesse(), name + ": Verstoesse");
            assertEquals(erwartet.get(name), m.zusaetzlich(), name + ": zusaetzliche Funde, Liste: "
                    + m.zusatzFunde().subList(0, Math.min(300, m.zusatzFunde().size())));
        }
    }

    private static void pruefeMengenB(List<String> namen) {
        pruefeMengen(namen, "profil-b.txt", ZUSAETZLICH_B);
    }

    // ------------------------------------------------------------------ Mit Profil A

    @Test
    void mitProfilA_bestandsmengen_keinVerstoss_zusaetzlicheFundeExakt() {
        List<String> namen = new ArrayList<>(DatumMengen.NAMEN);
        namen.add(ProfilStandSiegelTest.MENGE_1I);
        pruefeMengen(namen);
    }

    @Test
    void mitProfilA_korporaUndReferenzTicket_keinVerstoss_zusaetzlicheFundeExakt() {
        pruefeMengen(List.of(ProfilStandSiegelTest.NEGATIVKORPUS, ProfilStandSiegelTest.POSITIVKORPUS,
                ProfilStandSiegelTest.REFERENZ_TICKET));
    }

    @Test
    void mitProfilA_generatoren_keinVerstoss_zusaetzlicheFundeExakt() {
        pruefeMengen(List.of(ProfilStandSiegelTest.NEGATIV_GENERATOR, ProfilStandSiegelTest.POSITIV_GENERATOR,
                ProfilStandSiegelTest.VERLETZEND_GENERATOR));
    }

    @Test
    void mitProfilA_mischmenge_keinVerstoss_zusaetzlicheFundeExakt() {
        pruefeMengen(List.of(ProfilStandSiegelTest.MISCHMENGE));
    }

    @Test
    void mitProfilA_pruefstandMengenDesProfils_keinVerstoss_zusaetzlicheFundeExakt() {
        pruefeMengen(List.of(PROFIL_NEGATIVKORPUS, PROFIL_POSITIVKORPUS, PROFIL_GENERATOR_20000));
    }

    // ------------------------------------------------------------------ Mit Profil B (T-5)

    @Test
    void mitProfilB_bestandsmengen_keinVerstoss_zusaetzlicheFundeExakt() {
        List<String> namen = new ArrayList<>(DatumMengen.NAMEN);
        namen.add(ProfilStandSiegelTest.MENGE_1I);
        pruefeMengenB(namen);
    }

    @Test
    void mitProfilB_korporaUndReferenzTicket_keinVerstoss_zusaetzlicheFundeExakt() {
        pruefeMengenB(List.of(ProfilStandSiegelTest.NEGATIVKORPUS, ProfilStandSiegelTest.POSITIVKORPUS,
                ProfilStandSiegelTest.REFERENZ_TICKET));
    }

    @Test
    void mitProfilB_generatoren_keinVerstoss_zusaetzlicheFundeExakt() {
        pruefeMengenB(List.of(ProfilStandSiegelTest.NEGATIV_GENERATOR, ProfilStandSiegelTest.POSITIV_GENERATOR,
                ProfilStandSiegelTest.VERLETZEND_GENERATOR));
    }

    @Test
    void mitProfilB_mischmenge_keinVerstoss_zusaetzlicheFundeExakt() {
        pruefeMengenB(List.of(ProfilStandSiegelTest.MISCHMENGE));
    }

    @Test
    void mitProfilB_pruefstandMengenDesProfils_keinVerstoss_zusaetzlicheFundeExakt() {
        pruefeMengenB(List.of(PROFIL_NEGATIVKORPUS, PROFIL_POSITIVKORPUS, PROFIL_GENERATOR_20000));
    }

    @Test
    void zusatzfunde_proMenge_alleMengenSindErfasst() {
        assertEquals(ProfilStandSiegelTest.NAMEN.size() + 3, ZUSAETZLICH_A.size());
        assertTrue(ZUSAETZLICH_A.keySet().containsAll(ProfilStandSiegelTest.NAMEN));
        assertEquals(ProfilStandSiegelTest.NAMEN.size() + 3, ZUSAETZLICH_B.size());
        assertTrue(ZUSAETZLICH_B.keySet().containsAll(ProfilStandSiegelTest.NAMEN));
    }

    // ------------------------------------------------------------------ Ohne Profil (AK-35)

    @Test
    void ohneProfil_standardLiefertAlle22Siegel() {
        // Umgestellt durch server-hosts-erkennung T-5: Scanfunktion ohne die Funde der sechs Quellen (Plan 6.6),
        // Siegelwerte unveraendert.
        // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der drei
        // Quellen des Features telefonnummern-erkennung; die Siegelwerte bleiben unveraendert. Gemessen: ohne Filter
        // schlaegt der Test an (Menge Generatoren, Text 3911: ein Fund des Features).
        // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der fuenf
        // Quellen des Features; gemessen: ohne Filter schlaegt der Test an (Teil 1c: 23 Funde mehr).
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(NameStand.ohneNamenFunde(
                TelefonStand.ohneTelefonFunde(ServerStand.ohneServerFunde(TextScanner.standard()::scan)))));
    }

    @Test
    void ohneProfil_profilScannerOhneKandidatenLiefertAlle22Siegel() {
        ProfilScanner leer = new ProfilScanner(TextScanner.standard(), text -> List.of());
        // Umgestellt durch server-hosts-erkennung T-5: wie oben, Scanfunktion ohne die Funde der sechs Quellen.
        // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Telefon-Funde
        // (gemessen: ohne Filter schlaegt der Test an, Menge Generatoren, Text 3911).
        // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der fuenf
        // Quellen des Features (gemessen: ohne Filter schlaegt der Test an, Teil 1c).
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(NameStand.ohneNamenFunde(
                TelefonStand.ohneTelefonFunde(ServerStand.ohneServerFunde(leer::scan)))));
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final List<String> PROBE = List.of(
            "Mail a@kv-beispiel.example und ArvisPro am Rechner",
            "Pfad D:\\Apps\\ArvisPro\\logs\\x.log ok", "nichts Besonderes hier", "ArvisPro ArvisPro");

    private static Function<String, List<Finding>> standard() {
        return TextScanner.standard()::scan;
    }

    private static Messung probe(Function<String, List<Finding>> neu, Function<String, List<Finding>> kandidaten) {
        return vergleiche("Probe", PROBE, standard(), neu, kandidaten);
    }

    @Test
    void gegenprobe_unveraenderterScanner_keinVerstossKeinZusatz() {
        Messung m = probe(standard(), text -> List.of());
        assertEquals(List.of(), m.verstoesse());
        assertEquals(0, m.zusaetzlich());
    }

    @Test
    void gegenprobe_profilScannerA_zaehltZusaetzlicheFunde() {
        Recognizer erkenner = erkennerA();
        Messung m = probe(scannerA()::scan, erkenner::detect);
        assertEquals(List.of(), m.verstoesse());
        assertEquals(3, m.zusaetzlich(), "ArvisPro: eins im ersten Text, zwei im vierten, im Pfad keins");
        int p = PROBE.get(0).indexOf("ArvisPro");
        assertEquals(List.of("Probe#0: PROGRAMM[" + p + "," + (p + 8) + ")profil-wort",
                "Probe#3: PROGRAMM[0,8)profil-wort", "Probe#3: PROGRAMM[9,17)profil-wort"), m.zusatzFunde());
    }

    @Test
    void gegenprobe_fehlenderFundVonAlt_wirdGemeldet() {
        Messung m = probe(text -> {
            List<Finding> a = standard().apply(text);
            return a.isEmpty() ? a : a.subList(1, a.size());
        }, text -> List.of());
        assertFalse(m.verstoesse().isEmpty());
        assertTrue(m.verstoesse().get(0).contains("fehlt oder ist veraendert"));
    }

    @Test
    void gegenprobe_veraenderterTypEinesFundsVonAlt_wirdGemeldet() {
        Messung m = probe(text -> {
            List<Finding> neu = new ArrayList<>();
            for (Finding f : standard().apply(text)) {
                neu.add(new Finding(new FindingType("ANDERS"), f.originalValue(), f.start(), f.end(),
                        f.confidence(), f.source()));
            }
            return neu;
        }, text -> List.of());
        assertFalse(m.verstoesse().isEmpty());
    }

    @Test
    void gegenprobe_weitererFundMitEingebautemTyp_wirdGemeldet() {
        Messung m = probe(text -> {
            List<Finding> neu = new ArrayList<>(standard().apply(text));
            int p = text.indexOf("hier");
            if (p >= 0) {
                neu.add(new Finding(FindingType.PFAD, "hier", p, p + 4, 0.8, "profil-wort"));
            }
            return neu;
        }, text -> List.of());
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("ohne Profiltyp")), "Typ");
    }

    @Test
    void gegenprobe_weitererFundUeberlapptFundVonAlt_wirdGemeldet() {
        Messung m = probe(text -> {
            List<Finding> neu = new ArrayList<>(standard().apply(text));
            if (!neu.isEmpty()) {
                Finding a = neu.get(0);
                neu.add(new Finding(new FindingType("PROGRAMM"), text.substring(a.start(), a.start() + 2),
                        a.start(), a.start() + 2, 0.8, "profil-wort"));
            }
            return neu;
        }, text -> List.of());
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("ueberlappt")), "Ueberlappung");
    }

    @Test
    void gegenprobe_abdeckungOhneKandidat_wirdGemeldet() {
        Messung m = probe(text -> {
            List<Finding> neu = new ArrayList<>(standard().apply(text));
            int p = text.indexOf("hier");
            if (p >= 0) {
                neu.add(new Finding(new FindingType("PROGRAMM"), "hier", p, p + 4, 0.8, "profil-wort"));
            }
            return neu;
        }, text -> List.of());
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")), "Abdeckung");
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        Messung m = probe(text -> List.of(), text -> List.of());
        assertFalse(m.verstoesse().isEmpty());
        for (String s : m.verstoesse()) {
            assertFalse(s.contains("kv-beispiel") || s.contains("ArvisPro"), "Inhalt in der Meldung");
        }
    }
}
