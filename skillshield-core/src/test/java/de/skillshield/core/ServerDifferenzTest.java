package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.Ipv6Recognizer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Differenztest alt gegen neu fuer das Feature server-hosts-erkennung (Plan Kapitel 7.2, T-1; Anforderung AK-28,
 * AK-29, AK-34, AK-36): Er vergleicht {@code TextScanner.standard()} (neu) mit der eingefrorenen Kopie
 * {@link TextScannerStandServer#ALT} (alt) auf den 22 versiegelten Mengen von {@link ProfilStandSiegelTest} und mit
 * Profil A und B den {@link ProfilScanner} mit {@code standard()} gegen "alt mit Profil"
 * ({@link ServerStand#altMitProfil(Recognizer)}). Je Text gilt:
 * <ol>
 * <li>jeder Fund von alt steht feldgleich in der neuen Liste; ausgenommen ist nur ein Profil-Fund (Quelle
 * {@code profil-...}), der von einem neuen Fund dieses Features ueberlappt wird: ganz darin entfaellt er, teilweise
 * ueberlappt bleibt der Teil ausserhalb als Profil-Teilstueck; beides wird einzeln gezaehlt und gemeldet;</li>
 * <li>jeder weitere Fund hat eine der sechs Quellen aus {@link ServerStand#QUELLEN} mit dem passenden Typ und
 * ueberlappt keinen Fund von alt, der auch neu im Ergebnis steht;</li>
 * <li>die Abdeckung der neuen Liste ist die von alt vereinigt mit den Positionen der Kandidaten der neuen Erkenner
 * (Schutzgarantie und nichts darueber hinaus);</li>
 * <li>kein weiterer Fund hat die Quelle {@code zusammengelegt}.</li>
 * </ol>
 * Endstand T-7: Die Generatoren laufen vollstaendig (je 100 000 Texte, {@link #GENERATOR_TEXTE}); die Zahlen in
 * {@code SERVER_*} sind die Endzahlen. Stand T-6 (IPv6, FQDN, Oracle-Ziel und ODBC/ADO): Die Kandidaten der neuen
 * Erkenner liefert der Parameter {@code kandidaten} von {@code vergleiche} ({@code KANDIDATEN}:
 * {@code Ipv6Recognizer} und {@code ServerRecognizer}
 * mit FQDN-, Oracle- und ODBC-Regel; sonst schlaegt die Abdeckungspruefung an). Die
 * Tabellen {@link #ZUSAETZLICH_OHNE}, {@link #ZUSAETZLICH_A} und {@link #ZUSAETZLICH_B} halten die Zahl der Funde
 * dieses Features je Menge exakt fest, {@link #ENTFALLEN_A} und {@link #ENTFALLEN_B} die der entfallenen Profil-Funde.
 * In den 22 Mengen gibt es zusaetzliche Funde nur im Positivkorpus des Geheimnis-Prueffstands (13: Eintraege 172, 176
 * und 178, Oracle-Ziele, und 165 bis 171, ODBC-Zeichenfolgen; der Test
 * {@code positivkorpus_serverFunde_einzelnFestgeschrieben} schreibt sie einzeln fest), im Referenz-Ticket (2) und in
 * der Mischmenge (11 929 ODBC-Funde in Zeichenfolgen {@code Server=a;...;Database=b}; der Test
 * {@code mischmenge_odbcFunde_einzelnFestgeschrieben} schreibt jeden einzeln fest); mit Profil B entfaellt je ein
 * Profil-Fund im Positivkorpus und im Referenz-Ticket. Spaetere Tasks tragen ihre gemessenen Zahlen
 * ein (jeder Fund in einer Bestandsmenge steht im Bericht einzeln).
 * Ausserdem liefert {@code ALT} alle 22 Siegel von {@link ProfilStandSiegelTest}: Das belegt, dass die Kopie genau
 * der Scanner von heute ist. Meldungen nennen nur Menge, Textindex, Bereich, Typ und Quelle, nie Text oder Wert.
 * Die Gegenproben belegen, dass der Vergleich anschlaegt.
 */
class ServerDifferenzTest {

    private static final FindingType HOST = new FindingType("HOST");
    private static final FindingType DBDIENST = new FindingType("DBDIENST");

    /** Der Typ je Quelle dieses Features (Anforderung D-10). */
    private static final Map<String, FindingType> TYP_JE_QUELLE = Map.of(
            "fqdn", HOST, "jdbc-host", HOST, "odbc-host", HOST,
            "jdbc-dienst", DBDIENST, "odbc-dienst", DBDIENST, "ipv6", FindingType.IP);

    /**
     * Ergaenzung durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): {@code standard()} ohne den
     * {@code TelefonRecognizer}, der Stand vor jenem Feature, gegen den dieser Test vergleicht.
     */
    // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne den NameRecognizer
    // (NameStand.ohneNamenErkenner). Gemessen: ohne den Filter schlagen sechs Tests an (Bestandsmengen und Pruefstand-
    // Mengen mit Profil A, B und ohne: "weiterer Fund ohne Quelle dieses Features", NAME), weil die Mengen Funde
    // mit Anrede liefern. Erwartungen unveraendert.
    private static final TextScanner STANDARD_OHNE_TELEFON = NameStand.ohneNamenErkenner(
            TelefonStand.standardOhneTelefon());

    static final String PROFIL_A = "profil-a.txt";
    static final String PROFIL_B = "profil-b.txt";

    /**
     * Funde dieses Features je Menge ohne Profil; Stand T-6: Positivkorpus 13, Referenz-Ticket 2, Mischmenge 11 929,
     * sonst 0.
     */
    static final Map<String, Integer> ZUSAETZLICH_OHNE = nullen();
    /** Funde dieses Features je Menge mit Profil A; Stand T-6: wie ohne Profil. */
    static final Map<String, Integer> ZUSAETZLICH_A = nullen();
    /** Funde dieses Features je Menge mit Profil B; Stand T-6: wie ohne Profil. */
    static final Map<String, Integer> ZUSAETZLICH_B = nullen();
    /** Entfallene Profil-Funde je Menge mit Profil A; Stand T-6: keine. */
    static final Map<String, Integer> ENTFALLEN_A = nullen();
    /** Entfallene Profil-Funde je Menge mit Profil B; Stand T-6: Positivkorpus 1, Referenz-Ticket 1, sonst 0. */
    static final Map<String, Integer> ENTFALLEN_B = nullen();

    private static Map<String, Integer> nullen() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String name : ProfilStandSiegelTest.NAMEN) {
            m.put(name, 0);
        }
        return m;
    }

    static {
        // Istwerte T-5 (Oracle-Ziel): Positivkorpus des Geheimnis-Prueffstands: 4 zusaetzliche Funde (Eintrag 172:
        // HOST und DBDIENST; 176 und 178: je ein DBDIENST, der Host liegt im EMAIL-Fund), mit Profil B entfaellt
        // der Profil-Fund dbsrv-ora01 in Eintrag 172. Referenz-Ticket: HOST und DBDIENST der Verbindungszeile; mit
        // Profil B entfaellt der Profil-Fund HOST[553,564). Alle anderen Mengen: 0 (wie T-4).
        // Istwerte T-6 (ODBC/ADO): Positivkorpus 4 -> 13 (neun ODBC-Funde in den Eintraegen 165 bis 171, einzeln im
        // Test positivkorpus_serverFunde_einzelnFestgeschrieben); Mischmenge 0 -> 11 929 (9 109 Hosts und 2 820
        // Dienste in Zeichenfolgen Server=a;...;Database=b, einzeln im Test
        // mischmenge_odbcFunde_einzelnFestgeschrieben);
        // Referenz-Ticket und alle anderen Mengen unveraendert; entfallene Profil-Funde unveraendert.
        for (Map<String, Integer> m : List.of(ZUSAETZLICH_OHNE, ZUSAETZLICH_A, ZUSAETZLICH_B)) {
            m.put(ProfilStandSiegelTest.POSITIVKORPUS, 13);
            m.put(ProfilStandSiegelTest.REFERENZ_TICKET, 2);
            m.put(ProfilStandSiegelTest.MISCHMENGE, 11929);
        }
        ENTFALLEN_B.put(ProfilStandSiegelTest.POSITIVKORPUS, 1);
        ENTFALLEN_B.put(ProfilStandSiegelTest.REFERENZ_TICKET, 1);
    }

    /** Ergebnis des Vergleichs einer Menge. */
    record Messung(String menge, int texte, int funde, int zusaetzlich, int entfallen, int teilstuecke,
            List<String> verstoesse, List<String> zusatzFunde, List<String> entfalleneFunde) {

        String kurz() {
            return menge + "|texte=" + texte + "|funde=" + funde + "|zusaetzlich=" + zusaetzlich + "|entfallen="
                    + entfallen + "|teilstuecke=" + teilstuecke;
        }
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

    private static boolean istProfilFund(Finding f) {
        return f.source().startsWith("profil-");
    }

    /**
     * Vergleicht alt und neu auf den Texten einer Menge; {@code kandidaten} liefert die Kandidaten der neuen
     * Erkenner dieses Features (Stand T-1: keine).
     */
    static Messung vergleiche(String menge, List<String> texte, Function<String, List<Finding>> alt,
            Function<String, List<Finding>> neu, Function<String, List<Finding>> kandidaten) {
        int funde = 0;
        int zusaetzlich = 0;
        int entfallen = 0;
        int teilstuecke = 0;
        List<String> verstoesse = new ArrayList<>();
        List<String> zusatz = new ArrayList<>();
        List<String> entfallene = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            String ort = menge + "#" + i + ": ";
            List<Finding> a = alt.apply(text);
            List<Finding> n = neu.apply(text);
            funde += a.size();
            BitSet serverAbdeckung = abdeckung(n.stream().filter(ServerStand::istServerFund).toList());
            BitSet ersetzt = new BitSet();
            for (Finding f : a) {
                if (n.contains(f)) {
                    continue;
                }
                BitSet rest = abdeckung(List.of(f));
                BitSet ganz = (BitSet) rest.clone();
                rest.andNot(serverAbdeckung);
                if (!istProfilFund(f) || rest.equals(ganz)) {
                    verstoesse.add(ort + "Fund von alt fehlt oder ist veraendert " + bereich(f));
                    continue;
                }
                ersetzt.or(ganz);
                if (rest.isEmpty()) {
                    entfallen++;
                    entfallene.add(ort + bereich(f));
                }
            }
            for (Finding g : n) {
                if (a.contains(g)) {
                    continue;
                }
                if (ServerStand.istServerFund(g)) {
                    zusaetzlich++;
                    zusatz.add(ort + bereich(g));
                    pruefeServerFund(ort, g, a, n, verstoesse);
                } else if (istProfilFund(g) && liegtIn(g, ersetzt)) {
                    teilstuecke++;
                    entfallene.add(ort + "Teilstueck " + bereich(g));
                } else {
                    String art = Finding.SOURCE_MERGED.equals(g.source()) ? "zusammengelegter Fund"
                            : "weiterer Fund ohne Quelle dieses Features";
                    verstoesse.add(ort + art + " " + bereich(g));
                }
            }
            BitSet soll = abdeckung(a);
            soll.or(abdeckung(kandidaten.apply(text)));
            if (!soll.equals(abdeckung(n))) {
                verstoesse.add(ort + "Abdeckung neu ist nicht alt plus Kandidaten");
            }
        }
        return new Messung(menge, texte.size(), funde, zusaetzlich, entfallen, teilstuecke, verstoesse, zusatz,
                entfallene);
    }

    private static void pruefeServerFund(String ort, Finding g, List<Finding> a, List<Finding> n,
            List<String> verstoesse) {
        if (!TYP_JE_QUELLE.get(g.source()).equals(g.type())) {
            verstoesse.add(ort + "Typ passt nicht zur Quelle " + bereich(g));
        }
        for (Finding f : a) {
            if (n.contains(f) && ueberlappt(f, g)) {
                verstoesse.add(ort + "weiterer Fund ueberlappt Fund von alt " + bereich(g));
                break;
            }
        }
    }

    private static boolean liegtIn(Finding g, BitSet bits) {
        for (int p = g.start(); p < g.end(); p++) {
            if (!bits.get(p)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ Scanner und Mengen

    private static Recognizer erkenner(String datei) {
        return ProfilLeser.lesen(ProfilPruefstand.bytes(datei), "ab".repeat(32)).erkenner();
    }

    private static List<String> texteDerMenge(String name) {
        return ProfilStandSiegelTest.texte(name);
    }

    private static List<String> bestandsmengen() {
        List<String> namen = new ArrayList<>(DatumMengen.NAMEN);
        namen.add(ProfilStandSiegelTest.MENGE_1I);
        return namen;
    }

    /** Misst eine Menge ohne Profil und prueft Zahlen und Siegel von alt. */
    private static Messung messeOhneProfil(String name) {
        // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): alt: TextScanner.standard()::scan; neu:
        // standard() ohne den TelefonRecognizer (STANDARD_OHNE_TELEFON). Gemessen: ohne den Filter
        // schlagen die Bestandsmengen-Tests an (ohne Profil, A, B), weil die Menge Generatoren (Text 3911) einen
        // Fund des Features liefert (0049 mit Trenner); die Mischmenge liefert keinen. Erwartungen unveraendert.
        Messung m = vergleiche(name, texteDerMenge(name), TextScannerStandServer.ALT::scan,
                STANDARD_OHNE_TELEFON::scan, KANDIDATEN);
        pruefeZahlenGegenSiegel(name, m);
        return m;
    }

    /**
     * Die Kandidaten der neuen Erkenner dieses Features (Stand T-5: IPv6 und der {@code ServerRecognizer} mit der
     * FQDN- und der Oracle-Regel; T-6 erweitert den {@code ServerRecognizer}). Die Abdeckungspruefung verlangt:
     * Abdeckung neu = Abdeckung alt vereinigt mit diesen Kandidaten. Die Listen beider Erkenner werden
     * aneinandergehaengt (die Abdeckung ist eine Vereinigung, Ueberlappungen zwischen den Erkennern sind dafuer
     * ohne Belang).
     */
    private static final Function<String, List<Finding>> KANDIDATEN = text -> {
        List<Finding> kandidaten = new ArrayList<>(new Ipv6Recognizer().detect(text));
        kandidaten.addAll(new ServerRecognizer().detect(text));
        return kandidaten;
    };

    /** Misst eine Menge mit einem Profil: {@code ProfilScanner(standard(), P)} gegen "alt mit Profil". */
    private static Messung messeMitProfil(String name, String profilDatei) {
        Recognizer profil = erkenner(profilDatei);
        // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): Basis des ProfilScanners ist
        // standard() ohne den TelefonRecognizer.
        ProfilScanner neu = new ProfilScanner(STANDARD_OHNE_TELEFON, profil);
        return vergleiche(name, texteDerMenge(name), ServerStand.altMitProfil(profil), neu::scan, KANDIDATEN);
    }

    // ------------------------------------------------------------------ Die Pruefstaende des Features (Plan 7.2, T-3)

    /**
     * Zahl der Texte je Generator im Differenztest. Umgestellt durch server-hosts-erkennung T-7: alte Erwartung
     * (Plan 7.2, T-3 bis T-6): die ersten 20 000 Texte je Generator; neue Erwartung: alle 100 000 Texte je Generator.
     */
    static final int GENERATOR_TEXTE = 100_000;

    /** Funde dieses Features je Pruefstand-Menge ohne Profil (Istwerte, Stand T-6: IPv6, FQDN, Oracle, ODBC). */
    static final Map<String, Integer> SERVER_ZUSAETZLICH_OHNE = new LinkedHashMap<>();
    /** Funde dieses Features je Pruefstand-Menge mit Profil A (Istwerte). */
    static final Map<String, Integer> SERVER_ZUSAETZLICH_A = new LinkedHashMap<>();
    /** Funde dieses Features je Pruefstand-Menge mit Profil B (Istwerte). */
    static final Map<String, Integer> SERVER_ZUSAETZLICH_B = new LinkedHashMap<>();
    /** Entfallene Profil-Funde je Pruefstand-Menge mit Profil A (Istwerte). */
    static final Map<String, Integer> SERVER_ENTFALLEN_A = new LinkedHashMap<>();
    /** Entfallene Profil-Funde je Pruefstand-Menge mit Profil B (Istwerte). */
    static final Map<String, Integer> SERVER_ENTFALLEN_B = new LinkedHashMap<>();

    static final String SERVER_NEGATIVKORPUS = "server-negativkorpus";
    static final String SERVER_POSITIVKORPUS = "server-positivkorpus";
    static final String SERVER_GRENZFAELLE = "server-grenzfaelle";
    static final String SERVER_GEN_NEGATIV = "server-gen-negativ";
    static final String SERVER_GEN_FQDN = "server-gen-fqdn";
    static final String SERVER_GEN_VERBINDUNG = "server-gen-verbindung";
    static final String SERVER_GEN_IPV6 = "server-gen-ipv6";
    static final String SERVER_GEN_VERLETZEND = "server-gen-verletzend";

    static {
        // Istwerte T-3: Zahl der IPv6-Funde (ohne Profil, Profil A, Profil B) und entfallene Profil-Funde (A, B)
        // Istwerte T-4: dazu die FQDN-Funde. Positivkorpus: 28 IPv6 + 48 FQDN der Kategorie FQDN + 2 FQDN-Funde in
        // den Faellen ORACLE-07 (Dienst ABRPROD mit Suffix) und ODBC-03 (Host mit Suffix), die T-5 und T-6 durch
        // den Vorrang Oracle/ODBC vor FQDN (Plan 1.8) ersetzen; mit Profil B entfallen 21 Profil-Funde
        // (dbsrv-ora01 u. a., ganz im FQDN-Fund); FQDN-Generator: 24 423 Funde in 20 000 Texten.
        // Istwerte T-5 (Oracle-Ziel): Positivkorpus 138 Funde = 28 IPv6 + 48 FQDN + 61 Oracle (Host und Dienst) +
        // 1 FQDN-Fund im Fall ODBC-03 (T-6); der FQDN-Fund in ORACLE-07 ist durch den Dienst-Fund ersetzt (Vorrang
        // Oracle vor FQDN, Plan 1.8); mit Profil B entfallen 48 Profil-Funde (T-4: 21, dazu 27 im Oracle-Ziel).
        // Verbindungs-Generator: 21 343 Oracle-Funde in 20 000 Texten (ODBC-Texte folgen in T-6), 1 entfallener
        // Profil-Fund mit Profil B.
        // Istwerte T-6 (ODBC/ADO): Positivkorpus 181 Funde = 28 IPv6 + 48 FQDN + 61 Oracle + 44 ODBC (der Interim-
        // FQDN-Fund im Fall ODBC-03 ist durch den ODBC-Host ersetzt, Vorrang ODBC vor FQDN, Plan 1.8): jeder erwartete
        // Fund des Positivkorpus, nicht mehr und nicht weniger; mit Profil B entfallen 49 Profil-Funde (T-5: 48, dazu
        // einer im ODBC-Fall mit dbsrv-ora01, Eintrag 80, HOST[12,23)). Verbindungs-Generator: 35 706 Funde in
        // 20 000 Texten (Oracle und ODBC), 1 entfallener Profil-Fund mit Profil B (unveraendert).
        eintragen(SERVER_NEGATIVKORPUS, 0, 0, 0, 0, 0);
        eintragen(SERVER_POSITIVKORPUS, 181, 181, 181, 0, 49);
        eintragen(SERVER_GRENZFAELLE, 0, 0, 0, 0, 0);
        eintragen(SERVER_GEN_NEGATIV, 0, 0, 0, 0, 0);
        // Istwerte T-7 (Generatoren vollstaendig, je 100 000 Texte): FQDN-Generator 122 203 Funde; mit Profil B
        // entfallen 3 Profil-Funde (GRUPPE, profil-praefix) ganz im FQDN-Fund: Text 25704 [6,22), Text 42643 [1,18),
        // Text 51246 [35,48). Verbindungs-Generator 179 054 Funde (Oracle und ODBC).
        eintragen(SERVER_GEN_FQDN, 122203, 122203, 122203, 0, 3);
        eintragen(SERVER_GEN_VERBINDUNG, 179054, 179054, 179054, 0, 1);
        // IPv6-Generator (T-7, 100 000 Texte): 123 279 Funde, keine entfallenen Profil-Funde.
        eintragen(SERVER_GEN_IPV6, 123279, 123279, 123279, 0, 0);
        eintragen(SERVER_GEN_VERLETZEND, 0, 0, 0, 0, 0);
    }

    private static void eintragen(String name, int ohne, int a, int b, int entfallenA, int entfallenB) {
        SERVER_ZUSAETZLICH_OHNE.put(name, ohne);
        SERVER_ZUSAETZLICH_A.put(name, a);
        SERVER_ZUSAETZLICH_B.put(name, b);
        SERVER_ENTFALLEN_A.put(name, entfallenA);
        SERVER_ENTFALLEN_B.put(name, entfallenB);
    }

    /** Alle Texte des Generators (T-7: vollstaendig, nicht mehr nur die ersten 20 000). */
    private static List<String> erste(List<String> texte) {
        assertEquals(GENERATOR_TEXTE, texte.size(), "Generator vollstaendig");
        return texte;
    }

    private static List<String> textwerte(List<ServerPositivGenerator.Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (ServerPositivGenerator.Text t : texte) {
            liste.add(t.text());
        }
        return liste;
    }

    /** Die Texte einer Pruefstand-Menge (Korpora, Grenzfaelle, die ersten 20 000 Texte jedes Generators). */
    private static List<String> pruefstandTexte(String name) {
        switch (name) {
            case SERVER_NEGATIVKORPUS:
                return ServerPruefstand.negativSaetze();
            case SERVER_POSITIVKORPUS:
                return ServerPositivKorpus.faelle().stream().map(ServerPositivKorpus.Fall::text).toList();
            case SERVER_GRENZFAELLE:
                return ServerPruefstand.grenzfaelle();
            case SERVER_GEN_NEGATIV:
                return erste(ServerNegativGenerator.lauf().texte());
            case SERVER_GEN_FQDN:
                return erste(textwerte(ServerPositivGenerator.fqdn().texte()));
            case SERVER_GEN_VERBINDUNG:
                return erste(textwerte(ServerPositivGenerator.oracleOdbc().texte()));
            case SERVER_GEN_IPV6:
                return erste(textwerte(ServerPositivGenerator.ipv6().texte()));
            case SERVER_GEN_VERLETZEND:
                return erste(textwerte(ServerPositivGenerator.verletzend().texte()));
            default:
                throw new IllegalArgumentException("unbekannte Menge");
        }
    }

    private static void pruefePruefstand(Recognizer profil, Map<String, Integer> zusaetzlich,
            Map<String, Integer> entfallen) {
        for (String name : SERVER_ZUSAETZLICH_OHNE.keySet()) {
            List<String> texte = pruefstandTexte(name);
            Messung m;
            if (profil == null) {
                // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): standard() ohne den
                // TelefonRecognizer (STANDARD_OHNE_TELEFON), auch in der folgenden Zeile mit Profil.
                m = vergleiche(name, texte, TextScannerStandServer.ALT::scan, STANDARD_OHNE_TELEFON::scan,
                        KANDIDATEN);
            } else {
                m = vergleiche(name, texte, ServerStand.altMitProfil(profil),
                        new ProfilScanner(STANDARD_OHNE_TELEFON, profil)::scan, KANDIDATEN);
            }
            pruefe(m, zusaetzlich, entfallen);
        }
    }

    @Test
    void pruefstand_ohneProfil_korporaGrenzfaelleUndGeneratoren_keinVerstoss_zahlenExakt() {
        pruefePruefstand(null, SERVER_ZUSAETZLICH_OHNE, null);
    }

    @Test
    void pruefstand_mitProfilA_korporaGrenzfaelleUndGeneratoren_keinVerstoss_zahlenExakt() {
        pruefePruefstand(erkenner(PROFIL_A), SERVER_ZUSAETZLICH_A, SERVER_ENTFALLEN_A);
    }

    @Test
    void pruefstand_mitProfilB_korporaGrenzfaelleUndGeneratoren_keinVerstoss_zahlenExakt() {
        pruefePruefstand(erkenner(PROFIL_B), SERVER_ZUSAETZLICH_B, SERVER_ENTFALLEN_B);
    }

    @Test
    void pruefstand_alleMengenSindErfasst_achtMengen() {
        for (Map<String, Integer> tabelle : List.of(SERVER_ZUSAETZLICH_OHNE, SERVER_ZUSAETZLICH_A,
                SERVER_ZUSAETZLICH_B, SERVER_ENTFALLEN_A, SERVER_ENTFALLEN_B)) {
            assertEquals(8, tabelle.size());
        }
        assertEquals(8, List.of(SERVER_NEGATIVKORPUS, SERVER_POSITIVKORPUS, SERVER_GRENZFAELLE, SERVER_GEN_NEGATIV,
                SERVER_GEN_FQDN, SERVER_GEN_VERBINDUNG, SERVER_GEN_IPV6, SERVER_GEN_VERLETZEND).stream()
                .filter(SERVER_ZUSAETZLICH_OHNE::containsKey).count());
        assertEquals(GENERATOR_TEXTE, pruefstandTexte(SERVER_GEN_IPV6).size());
    }

    @Test
    void pruefstand_gegenprobe_einFalscherIstwertSchlaegtAn() {
        List<String> texte = List.of("Adresse " + SynthetischeServer.IPV6_KURZ);
        Messung m = vergleiche("Probe", texte, TextScannerStandServer.ALT::scan, TextScanner.standard()::scan,
                KANDIDATEN);
        assertEquals(1, m.zusaetzlich());
        assertEquals(List.of(), m.verstoesse());
        pruefe(m, Map.of("Probe", 1), null);
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 0), null), "zu niedrig");
        Messung ohneKandidat = vergleiche("Probe", texte, TextScannerStandServer.ALT::scan,
                TextScanner.standard()::scan, text -> List.of());
        assertTrue(ohneKandidat.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")),
                "ein Fund ohne Kandidat verletzt die Abdeckungspruefung");
    }

    private static void pruefeZahlenGegenSiegel(String name, Messung m) {
        String siegel = ProfilStandSiegelTest.SIEGEL.get(name);
        String ohneSiegel = siegel.substring(0, siegel.indexOf("|siegel="));
        assertEquals(ohneSiegel, "texte=" + m.texte() + "|funde=" + m.funde(), name + ": Zahlen gegen das Siegel");
    }

    private static void pruefe(Messung m, Map<String, Integer> zusaetzlich, Map<String, Integer> entfallen) {
        assertEquals(List.of(), m.verstoesse(), m.menge() + ": Verstoesse");
        assertEquals(zusaetzlich.get(m.menge()), m.zusaetzlich(), m.menge() + ": zusaetzliche Funde, Liste: "
                + m.zusatzFunde().subList(0, Math.min(300, m.zusatzFunde().size())));
        if (entfallen != null) {
            assertEquals(entfallen.get(m.menge()), m.entfallen(), m.menge() + ": entfallene Profil-Funde, Liste: "
                    + m.entfalleneFunde().subList(0, Math.min(300, m.entfalleneFunde().size())));
        }
    }

    private static void pruefeOhneProfil(List<String> namen) {
        for (String name : namen) {
            pruefe(messeOhneProfil(name), ZUSAETZLICH_OHNE, null);
        }
    }

    private static void pruefeMitProfil(List<String> namen, String datei, Map<String, Integer> zusaetzlich,
            Map<String, Integer> entfallen) {
        for (String name : namen) {
            pruefe(messeMitProfil(name, datei), zusaetzlich, entfallen);
        }
    }

    private static final List<String> KORPORA = List.of(ProfilStandSiegelTest.NEGATIVKORPUS,
            ProfilStandSiegelTest.POSITIVKORPUS, ProfilStandSiegelTest.REFERENZ_TICKET);
    private static final List<String> GENERATOREN = List.of(ProfilStandSiegelTest.NEGATIV_GENERATOR,
            ProfilStandSiegelTest.POSITIV_GENERATOR, ProfilStandSiegelTest.VERLETZEND_GENERATOR);
    private static final List<String> MISCHMENGE = List.of(ProfilStandSiegelTest.MISCHMENGE);

    // ------------------------------------------------------------------ Ohne Profil (AK-28, AK-34)

    @Test
    void ohneProfil_bestandsmengen_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeOhneProfil(bestandsmengen());
    }

    @Test
    void ohneProfil_korporaUndReferenzTicket_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeOhneProfil(KORPORA);
    }

    @Test
    void ohneProfil_generatoren_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeOhneProfil(GENERATOREN);
    }

    @Test
    void ohneProfil_mischmenge_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeOhneProfil(MISCHMENGE);
    }

    // ------------------------------------------------------------------ Mit Profil A (AK-29)

    @Test
    void mitProfilA_bestandsmengen_keinVerstoss_zahlenExakt() {
        pruefeMitProfil(bestandsmengen(), PROFIL_A, ZUSAETZLICH_A, ENTFALLEN_A);
    }

    @Test
    void mitProfilA_korporaUndReferenzTicket_keinVerstoss_zahlenExakt() {
        pruefeMitProfil(KORPORA, PROFIL_A, ZUSAETZLICH_A, ENTFALLEN_A);
    }

    @Test
    void mitProfilA_generatoren_keinVerstoss_zahlenExakt() {
        pruefeMitProfil(GENERATOREN, PROFIL_A, ZUSAETZLICH_A, ENTFALLEN_A);
    }

    @Test
    void mitProfilA_mischmenge_keinVerstoss_zahlenExakt() {
        pruefeMitProfil(MISCHMENGE, PROFIL_A, ZUSAETZLICH_A, ENTFALLEN_A);
    }

    // ------------------------------------------------------------------ Mit Profil B (AK-29)

    @Test
    void mitProfilB_bestandsmengen_keinVerstoss_zahlenExakt() {
        pruefeMitProfil(bestandsmengen(), PROFIL_B, ZUSAETZLICH_B, ENTFALLEN_B);
    }

    @Test
    void mitProfilB_korporaUndReferenzTicket_keinVerstoss_zahlenExakt() {
        pruefeMitProfil(KORPORA, PROFIL_B, ZUSAETZLICH_B, ENTFALLEN_B);
    }

    @Test
    void mitProfilB_generatoren_keinVerstoss_zahlenExakt() {
        pruefeMitProfil(GENERATOREN, PROFIL_B, ZUSAETZLICH_B, ENTFALLEN_B);
    }

    @Test
    void mitProfilB_mischmenge_keinVerstoss_zahlenExakt() {
        pruefeMitProfil(MISCHMENGE, PROFIL_B, ZUSAETZLICH_B, ENTFALLEN_B);
    }

    /**
     * Die 13 zusaetzlichen Funde im Positivkorpus des Geheimnis-Prueffstands, einzeln mit Eintrag, Typ, Bereich,
     * Konfidenz und Quelle. Oracle-Ziele (T-5): Eintrag 172 HOST und DBDIENST; 176 und 178 je ein DBDIENST, der Host
     * liegt dort im bestehenden EMAIL-Fund (G-10). ODBC/ADO (T-6): Eintrag 165 HOST und DBDIENST, 166 HOST und
     * DBDIENST, 167 bis 171 je ein HOST (die Passwoerter {@code Pwd=}, {@code Password=}, {@code Passwd=} daneben
     * bleiben PASSWORT-Funde wie vor dem Feature). In allen anderen Eintraegen gibt es keinen Fund dieses Features.
     * Meldungen nennen nur Eintrag, Bereich, Typ und Quelle.
     *
     * <p>Umgestellt durch server-hosts-erkennung T-6: alte Erwartung (Test {@code positivkorpus_oracleFunde_...}):
     * vier Funde in drei Eintraegen (172, 176, 178); neue Erwartung: 13 Funde in zehn Eintraegen, dazu die neun
     * ODBC-Funde der Eintraege 165 bis 171 (Server=Beispiel;..., ein zweites Paar steht in der Zeile).
     */
    @Test
    void positivkorpus_serverFunde_einzelnFestgeschrieben() {
        List<String> texte = ProfilStandSiegelTest.texte(ProfilStandSiegelTest.POSITIVKORPUS);
        Map<Integer, List<String>> erwartet = new LinkedHashMap<>();
        erwartet.put(165, List.of("HOST[18,26)0.9:odbc-host", "DBDIENST[36,40)0.9:odbc-dienst"));
        erwartet.put(166, List.of("HOST[7,15)0.9:odbc-host", "DBDIENST[48,52)0.9:odbc-dienst"));
        for (int i = 167; i <= 171; i++) {
            erwartet.put(i, List.of("HOST[7,15)0.9:odbc-host"));
        }
        erwartet.put(172, List.of("HOST[37,48)0.95:jdbc-host", "DBDIENST[54,60)0.95:jdbc-dienst"));
        erwartet.put(176, List.of("DBDIENST[66,73)0.95:jdbc-dienst"));
        erwartet.put(178, List.of("DBDIENST[57,64)0.95:jdbc-dienst"));
        assertEquals(13, erwartet.values().stream().mapToInt(List::size).sum());
        for (int i = 0; i < texte.size(); i++) {
            List<Finding> funde = TextScanner.standard().scan(texte.get(i));
            List<String> ist = new ArrayList<>();
            for (Finding f : funde) {
                if (ServerStand.istServerFund(f)) {
                    ist.add(f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":"
                            + f.source());
                }
            }
            assertEquals(erwartet.getOrDefault(i, List.of()), ist, "Eintrag " + i);
        }
        // 176 und 178: Der Host (FQDN) liegt ganz in einem bestehenden EMAIL-Fund (G-10), 172 hat keinen FQDN
        for (int i : List.of(176, 178)) {
            String text = texte.get(i);
            int von = text.indexOf(SynthetischeServer.FQDN);
            assertTrue(von >= 0, "FQDN im Eintrag " + i);
            int bis = von + SynthetischeServer.FQDN.length();
            boolean imEmail = TextScanner.standard().scan(text).stream().anyMatch(f -> f.type().equals(
                    FindingType.EMAIL) && f.start() <= von && bis <= f.end());
            assertTrue(imEmail, "Host im EMAIL-Fund, Eintrag " + i);
        }
    }

    /**
     * Die 11 929 zusaetzlichen Funde der Mischmenge (Bestandsmenge des Geheimnis-Prueffstands, 100 000 Texte), jeden
     * einzeln festgeschrieben (T-6): Die Zeichenfolgen {@code Server=a;...;Database=b} der Mischmenge sind ODBC/ADO
     * (zweites Paar in der Zeile). Jeder Fund wird einzeln geprueft: ein HOST ist genau {@code a}, steht hinter
     * {@code Server=} und vor {@code ;}; ein DBDIENST beginnt mit {@code b} und steht hinter {@code Database=}
     * (sechs davon sind {@code b} mit einem unmittelbar angehaengten Token-Wert aus dem Generator, den der Bestand
     * dort nicht erkennt; der Wert gehoert zum Dienstnamen, die Position ist damit zusaetzlich geschuetzt).
     * Dazu das Siegel ueber die Liste aller Funde in der Form {@code Textindex:Typbuchstabe Anfang-Ende,}: Jede
     * Aenderung an einem einzelnen Fund schlaegt an. Meldungen nennen nur Zahlen und Typen, nie einen Text.
     */
    @Test
    void mischmenge_odbcFunde_einzelnFestgeschrieben() {
        List<String> texte = ProfilStandSiegelTest.texte(ProfilStandSiegelTest.MISCHMENGE);
        TextScanner scanner = TextScanner.standard();
        StringBuilder liste = new StringBuilder();
        int hosts = 0;
        int dienste = 0;
        int hostFalsch = 0;
        int dienstFalsch = 0;
        int fremd = 0;
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            for (Finding f : scanner.scan(text)) {
                if (!ServerStand.istServerFund(f)) {
                    continue;
                }
                liste.append(i).append(':').append(f.type().name().charAt(0)).append(f.start()).append('-')
                        .append(f.end()).append(',');
                if (f.source().equals("odbc-host")) {
                    hosts++;
                    boolean ok = f.type().equals(HOST) && f.originalValue().equals("a") && f.start() >= 7
                            && text.startsWith("Server=", f.start() - 7) && f.end() < text.length()
                            && text.charAt(f.end()) == ';' && f.confidence() == 0.90;
                    hostFalsch += ok ? 0 : 1;
                } else if (f.source().equals("odbc-dienst")) {
                    dienste++;
                    boolean ok = f.type().equals(DBDIENST) && f.originalValue().startsWith("b") && f.start() >= 9
                            && text.startsWith("Database=", f.start() - 9) && f.confidence() == 0.90;
                    dienstFalsch += ok ? 0 : 1;
                } else {
                    fremd++;
                }
            }
        }
        assertEquals(9109, hosts, "Hosts");
        assertEquals(2820, dienste, "Dienste");
        assertEquals(0, hostFalsch, "Hosts, die nicht Server=a; sind");
        assertEquals(0, dienstFalsch, "Dienste, die nicht Database=b... sind");
        assertEquals(0, fremd, "Funde mit anderer Quelle");
        assertEquals("a1b65e1c", ServerPruefstand.siegel(liste.toString()), "Siegel ueber alle 11929 Funde");
    }

    @Test
    void zahlen_alleMengenSindErfasst() {
        for (Map<String, Integer> tabelle : List.of(ZUSAETZLICH_OHNE, ZUSAETZLICH_A, ZUSAETZLICH_B, ENTFALLEN_A,
                ENTFALLEN_B)) {
            assertEquals(22, tabelle.size());
            assertEquals(List.copyOf(ProfilStandSiegelTest.NAMEN), List.copyOf(tabelle.keySet()));
        }
    }

    // ------------------------------------------------------------------ Die Kopie ist der Scanner von heute

    @Test
    void alt_bestandsmengen_liefertDasSiegel() {
        assertEquals(List.of(),
                ProfilStandSiegelTest.abweichungen(bestandsmengen(), TextScannerStandServer.ALT::scan));
    }

    @Test
    void alt_pruefstandMengenUndGeneratoren_liefertDasSiegel() {
        List<String> namen = new ArrayList<>(KORPORA);
        namen.addAll(GENERATOREN);
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(namen, TextScannerStandServer.ALT::scan));
    }

    @Test
    void alt_mischmenge_liefertDasSiegel() {
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(MISCHMENGE, TextScannerStandServer.ALT::scan));
    }

    @Test
    void alt_hatDieErkennerlisteVonStandardOhneDieNeuenErkenner_ZehnErkenner() {
        List<String> altKlassen = TextScannerStandServer.ALT.recognizers().stream()
                .map(r -> r.getClass().getName()).toList();
        List<String> standardKlassen = TextScanner.standard().recognizers().stream()
                .map(r -> r.getClass().getName()).toList();
        assertEquals(10, altKlassen.size());
        // Umgestellt durch server-hosts-erkennung T-3: alte Erwartung: standard() = ALT (T-1, noch kein neuer
        // Erkenner); neue Erwartung: standard() = ALT plus Ipv6Recognizer an Index 10 (T-4: plus ServerRecognizer).
        assertEquals(altKlassen, standardKlassen.subList(0, 10), "die ersten zehn Erkenner sind die von ALT");
        // Umgestellt durch server-hosts-erkennung T-4: alte Erwartung: dahinter nur der Ipv6Recognizer (Index 10);
        // neue Erwartung: dahinter Ipv6Recognizer (10) und ServerRecognizer (11).
        // Umgestellt durch telefonnummern-erkennung T-3 (Regel Liste, Plan 8.1): alte Erwartung: dahinter genau
        // Ipv6Recognizer und ServerRecognizer; neue Erwartung: dahinter zusaetzlich der TelefonRecognizer (Index 12).
        // Umgestellt durch personennamen-erkennung T-3 (Regel Liste, Plan 6.4): alte Erwartung: dahinter genau
        // Ipv6Recognizer, ServerRecognizer und TelefonRecognizer; neue Erwartung: dahinter zusaetzlich der
        // NameRecognizer (Index 13).
        assertEquals(List.of("de.skillshield.core.recognizer.server.Ipv6Recognizer",
                "de.skillshield.core.recognizer.server.ServerRecognizer",
                "de.skillshield.core.recognizer.telefon.TelefonRecognizer",
                "de.skillshield.core.recognizer.name.NameRecognizer"),
                standardKlassen.subList(10, standardKlassen.size()),
                "T-4: dahinter IPv6-, Server-, Telefon- (ab telefonnummern-erkennung T-3) und Namen-Erkenner");
    }

    // ------------------------------------------------------------------ ServerStand

    @Test
    void serverStand_filterEntferntNurDieSechsQuellen_nichtProfilFundeVomTypHost() {
        Finding fqdn = new Finding(HOST, "abc", 0, 3, 0.9, "fqdn");
        Finding profil = new Finding(HOST, "def", 4, 7, 0.8, "profil-praefix");
        Finding ipv6 = new Finding(FindingType.IP, "ghi", 8, 11, 0.9, "ipv6");
        Finding ipv4 = new Finding(FindingType.IP, "jkl", 12, 15, 0.85, "ipv4");
        List<Finding> alle = List.of(fqdn, profil, ipv6, ipv4);
        assertEquals(List.of(profil, ipv4), ServerStand.ohneServerFunde(alle));
        assertEquals(List.of(profil, ipv4), ServerStand.ohneServerFunde(text -> alle).apply("x"));
        for (String quelle : ServerStand.QUELLEN) {
            assertTrue(ServerStand.istServerFund(new Finding(HOST, "a", 0, 1, 0.9, quelle)), quelle);
        }
        assertEquals(6, ServerStand.QUELLEN.size());
        assertFalse(ServerStand.istServerFund(profil));
    }

    @Test
    void serverStand_altMitProfil_legtDieProfilKandidatenInDieLueckenVonAlt() {
        String text = "Mail t.krueger" + SynthetischeServer.AT + "kv-beispiel.example und ArvisPro";
        List<Finding> alt = ServerStand.altMitProfil(erkenner(PROFIL_A)).apply(text);
        List<Finding> ohne = TextScannerStandServer.ALT.scan(text);
        assertEquals(ohne.size() + 1, alt.size());
        assertTrue(alt.containsAll(ohne));
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final String AT = SynthetischeServer.AT;

    private static final List<String> PROBE = List.of(
            "Mail a" + AT + "kv-beispiel.example und ArvisPro am Rechner", "Dienst hier ok",
            "nichts Besonderes hier", "Pfad D:\\Apps\\ArvisPro\\logs\\x.log ok");

    private static Function<String, List<Finding>> standard() {
        return TextScanner.standard()::scan;
    }

    private static Messung probe(Function<String, List<Finding>> neu, Function<String, List<Finding>> kandidaten) {
        return vergleiche("Probe", PROBE, standard(), neu, kandidaten);
    }

    /** Ein Fund dieses Features ueber das erste Vorkommen von {@code hier}. */
    private static Function<String, List<Finding>> mitFundBeiHier(FindingType typ, String quelle) {
        return text -> {
            List<Finding> neu = new ArrayList<>(standard().apply(text));
            int p = text.indexOf("hier");
            if (p >= 0) {
                neu.add(new Finding(typ, "hier", p, p + 4, 0.9, quelle));
            }
            return neu;
        };
    }

    private static List<Finding> nurDerFundBeiHier(String text) {
        int p = text.indexOf("hier");
        return p < 0 ? List.of() : List.of(new Finding(HOST, "hier", p, p + 4, 0.9, "fqdn"));
    }

    @Test
    void gegenprobe_unveraenderterScanner_keinVerstossKeinZusatz() {
        Messung m = probe(standard(), text -> List.of());
        assertEquals(List.of(), m.verstoesse());
        assertEquals(0, m.zusaetzlich());
        assertEquals(0, m.entfallen());
    }

    @Test
    void gegenprobe_fundDesFeaturesAusserhalbDesBestands_wirdGezaehlt() {
        Messung m = probe(mitFundBeiHier(HOST, "fqdn"), ServerDifferenzTest::nurDerFundBeiHier);
        assertEquals(List.of(), m.verstoesse());
        assertEquals(2, m.zusaetzlich(), "hier steht in zwei Texten");
        assertEquals(List.of("Probe#1: HOST[7,11)fqdn", "Probe#2: HOST[18,22)fqdn"), m.zusatzFunde());
    }

    @Test
    void gegenprobe_pruefeSchlaegtAn_beiFalscherZahlInDenTabellen() {
        Messung m = probe(mitFundBeiHier(HOST, "fqdn"), ServerDifferenzTest::nurDerFundBeiHier);
        assertEquals(2, m.zusaetzlich());
        pruefe(m, Map.of("Probe", 2), Map.of("Probe", 0));
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 0), null), "zusaetzlich");
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 3), null), "zusaetzlich zu hoch");
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 2), Map.of("Probe", 1)), "entfallen");
        Messung mitVerstoss = probe(text -> List.of(), text -> List.of());
        assertThrows(AssertionError.class, () -> pruefe(mitVerstoss, Map.of("Probe", 0), null), "Verstoss");
    }

    @Test
    void gegenprobe_fundImBestand_wirdAlsVerstossGemeldet() {
        Messung m = probe(text -> {
            List<Finding> neu = new ArrayList<>(standard().apply(text));
            List<Finding> alt = standard().apply(text);
            if (!alt.isEmpty()) {
                Finding a = alt.get(0);
                neu.add(new Finding(HOST, text.substring(a.start(), a.start() + 2), a.start(), a.start() + 2, 0.9,
                        "fqdn"));
            }
            return neu;
        }, text -> List.of());
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("ueberlappt Fund von alt")), "Ueberlappung");
    }

    @Test
    void gegenprobe_fehlenderOderVeraenderterFundVonAlt_wirdGemeldet() {
        Messung fehlt = probe(text -> {
            List<Finding> a = standard().apply(text);
            return a.isEmpty() ? a : a.subList(1, a.size());
        }, text -> List.of());
        assertTrue(fehlt.verstoesse().stream().anyMatch(s -> s.contains("fehlt oder ist veraendert")));
        Messung typ = probe(text -> {
            List<Finding> neu = new ArrayList<>();
            for (Finding f : standard().apply(text)) {
                neu.add(new Finding(new FindingType("ANDERS"), f.originalValue(), f.start(), f.end(),
                        f.confidence(), f.source()));
            }
            return neu;
        }, text -> List.of());
        assertFalse(typ.verstoesse().isEmpty());
    }

    @Test
    void gegenprobe_weitererFundOhneQuelleDesFeatures_oderMitFalschemTyp_oderZusammengelegt_wirdGemeldet() {
        Messung quelle = probe(mitFundBeiHier(HOST, "profil-wort"), ServerDifferenzTest::nurDerFundBeiHier);
        assertTrue(quelle.verstoesse().stream().anyMatch(s -> s.contains("ohne Quelle dieses Features")), "Quelle");
        Messung typ = probe(mitFundBeiHier(DBDIENST, "fqdn"), text -> List.of());
        assertTrue(typ.verstoesse().stream().anyMatch(s -> s.contains("Typ passt nicht zur Quelle")), "Typ");
        Messung merged = probe(mitFundBeiHier(HOST, Finding.SOURCE_MERGED),
                ServerDifferenzTest::nurDerFundBeiHier);
        assertTrue(merged.verstoesse().stream().anyMatch(s -> s.contains("zusammengelegter Fund")), "zusammengelegt");
    }

    @Test
    void gegenprobe_abdeckungOhneKandidat_wirdGemeldet() {
        Messung m = probe(mitFundBeiHier(HOST, "fqdn"), text -> List.of());
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")), "Abdeckung");
    }

    @Test
    void gegenprobe_kandidatOhneFund_wirdAlsAbdeckungsverstossGemeldet() {
        Messung m = probe(standard(), ServerDifferenzTest::nurDerFundBeiHier);
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")), "Schutz geht zurueck");
    }

    private static final String PROFIL_TEXT = "Dienst ArvisPro.kvbsp.local ok";

    private static Finding programm(int von, int bis) {
        return new Finding(new FindingType("PROGRAMM"), PROFIL_TEXT.substring(von, bis), von, bis, 0.95,
                "profil-wort");
    }

    private static Finding hostFqdn(int von, int bis) {
        return new Finding(HOST, PROFIL_TEXT.substring(von, bis), von, bis, 0.9, "fqdn");
    }

    private static Messung profilProbe(List<Finding> alt, List<Finding> neu, List<Finding> kandidaten) {
        return vergleiche("Profilprobe", List.of(PROFIL_TEXT), text -> alt, text -> neu, text -> kandidaten);
    }

    @Test
    void gegenprobe_profilFundGanzImFundDesFeatures_entfaelltUndWirdGezaehlt() {
        Finding host = hostFqdn(7, 27);
        Messung m = profilProbe(List.of(programm(7, 15)), List.of(host), List.of(host));
        assertEquals(List.of(), m.verstoesse());
        assertEquals(1, m.zusaetzlich());
        assertEquals(1, m.entfallen());
        assertEquals(0, m.teilstuecke());
        assertEquals(List.of("Profilprobe#0: PROGRAMM[7,15)profil-wort"), m.entfalleneFunde());
    }

    @Test
    void gegenprobe_profilFundTeilweiseUeberlappt_bleibtAlsTeilstueckUndWirdGemeldet() {
        Finding host = hostFqdn(12, 27);
        Messung m = profilProbe(List.of(programm(7, 15)), List.of(programm(7, 12), host), List.of(host));
        assertEquals(List.of(), m.verstoesse());
        assertEquals(1, m.zusaetzlich());
        assertEquals(0, m.entfallen());
        assertEquals(1, m.teilstuecke());
        assertEquals(List.of("Profilprobe#0: Teilstueck PROGRAMM[7,12)profil-wort"), m.entfalleneFunde());
    }

    @Test
    void gegenprobe_profilFundFehltOhneUeberlappungMitFundDesFeatures_wirdGemeldet() {
        Finding host = hostFqdn(16, 27);
        Messung m = profilProbe(List.of(programm(7, 15)), List.of(host), List.of(host));
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("fehlt oder ist veraendert")), "Profil-Fund");
        assertEquals(0, m.entfallen());
    }

    @Test
    void gegenprobe_profilTeilstueckAusserhalbDesErsetztenFunds_wirdGemeldet() {
        Finding host = hostFqdn(12, 27);
        Messung m = profilProbe(List.of(programm(7, 15)), List.of(programm(7, 12), programm(0, 5), host),
                List.of(host));
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("ohne Quelle dieses Features")), "Teilstueck");
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        Messung m = probe(text -> List.of(), text -> List.of());
        assertFalse(m.verstoesse().isEmpty());
        for (String s : m.verstoesse()) {
            assertFalse(s.contains("kv-beispiel") || s.contains("ArvisPro") || s.contains("Besonderes"),
                    "Inhalt in der Meldung");
        }
        assertFalse(m.kurz().contains("ArvisPro"));
    }
}
