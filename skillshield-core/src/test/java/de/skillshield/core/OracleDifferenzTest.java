package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.core.recognizer.OracleStand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Differenztest alt gegen neu fuer das Feature oracle-passwortluecke (Plan D-11, D-12, T-1; Anforderung AK-16 bis
 * AK-20): Er vergleicht {@code TextScanner.standard()} (neu) mit {@link OracleStand#ALT} (alt, der Scanner vor dem
 * Feature) auf allen Mengen von {@link OracleMengen} (die 22 versiegelten, die Korpora und Generatoren der Vorgaenger
 * samt Hold-out der Namen, die Mengen dieses Features; ab T-3 laufen alle Generatoren vollstaendig, bis T-2 nur mit den
 * ersten {@link #ERSTE} Texten) in drei Varianten: ohne Profil, mit Profil A und mit Profil B
 * ({@link ProfilScanner} mit {@code standard()} gegen {@link OracleStand#altMitProfil(Recognizer)}). Je Text gilt:
 * <ol>
 * <li>jeder Fund von alt steht feldgleich in der neuen Liste (Typ, Bereich, Konfidenz, Quelle, Originalwert; auch die
 * der KV-Erkenner und der Profile);</li>
 * <li>jeder weitere Fund hat den Typ {@code PASSWORT}, {@code HOST} oder {@code DBDIENST} mit einer Quelle aus
 * {@link #QUELLEN} ({@code passwort-verbindung}, {@code jdbc-host}, {@code jdbc-dienst}), ist nicht
 * {@code zusammengelegt} und ueberlappt keinen Fund von alt;</li>
 * <li>jeder weitere Fund liegt in einer Zeile, fuer die {@link OracleStand#betroffen(String)} gilt (Anker und
 * mindestens drei Optionen oder Anfuehrung vor einem Buchstaben);</li>
 * <li>die Abdeckung der neuen Liste ist die von alt vereinigt mit den weiteren Funden (nichts darueber hinaus).</li>
 * </ol>
 * <b>Stand T-1:</b> {@code standard()} war gleich {@code ALT}; alle Zahlen der Zusatzfunde in {@link #ZUSAETZLICH}
 * waren 0. <b>Stand T-2</b> traegt dort die gemessenen Zahlen je Menge ein (jede nicht genannte Menge hat 0; jeder
 * Zusatzfund steht einzeln in {@code messung-t2-zusatzfunde.txt}); die Pruefregeln 1 bis 4 bleiben unveraendert.
 * <p><b>Einzige Ausnahme von Regel 1 und 2 (Aufwertung, siehe architektur.md "Nachtrag zu T-2", Nr. 1 und 2):</b>
 * Unter Profil B wird ein HOST aus dem Profil ({@code profil-praefix}, 0,8) durch den HOST der Oracle-Regel
 * ({@code jdbc-host}, 0,95)
 * mit gleichem Bereich und Wert ersetzt, wenn die Zeile betroffen ist. Typ, Bereich, Wert und Platzhalter bleiben,
 * kein Zeichen wird frei; bei 0 bis 2 Optionen verhielt sich der Stand schon vorher so. Die Aufwertungen zaehlt der
 * Test je Menge und Variante fest ({@link #AUFWERTUNGEN_PROFIL_B}, ohne Profil und Profil A: 0); jede andere
 * Abweichung bleibt ein Verstoss.
 *
 * <p><b>Dritte Art Zusatzfund (siehe "Nachtrag zu T-2", Nr. 8):</b> Ein Zusatzfund in einer Zeile ohne Anker mit drei
 * Optionen oder Anfuehrung ist erlaubt, wenn er in einem Wort liegt, das mit {@code -} beginnt ({@link #inOption}):
 * HOST oder DBDIENST einer URL-Option bei null bis zwei Optionen. Die Zahl steht fest in {@link #OPTIONSFUNDE}
 * (0 in allen 49 Mengen; die Menge {@code OracleOptionenMengeTest} hat 72). Ein Zusatzfund ausserhalb einer Option in
 * einer nicht betroffenen Zeile bleibt ein Verstoss (Gegenproben unten).
 *
 * <p>Meldungen nennen nur Menge, Textindex, Bereich, Typ und Quelle, nie Text oder Wert; der Test schreibt je
 * Variante {@code target/oracle-zusatzfunde-*.txt}. Die Gegenproben belegen, dass der Vergleich anschlaegt.
 */
class OracleDifferenzTest {

    static final String PROFIL_A = "profil-a.txt";
    static final String PROFIL_B = "profil-b.txt";

    /** Typen und Quellen der erlaubten Zusatzfunde (AK-17). */
    static final Set<String> TYPEN = Set.of("PASSWORT", "HOST", "DBDIENST");
    static final Set<String> QUELLEN = Set.of("passwort-verbindung", "jdbc-host", "jdbc-dienst");

    /**
     * Zusaetzliche Funde je Menge (alle drei Varianten gleich; Stand T-1: keine; Stand T-2: gemessen). Eine nicht
     * genannte Menge hat 0: Die 46 Bestandsmengen und der Negativkorpus haben keinen Zusatzfund. Stand T-3: der
     * Generator zaehlt alle seine Texte; die Zahl der ersten {@link #ERSTE} Texte (Stand T-2) steht in
     * {@link #ZUSAETZLICH_ERSTE}. Die Funde der ersten Texte stehen einzeln in {@code messung-t2-zusatzfunde.txt}.
     */
    static final Map<String, Integer> ZUSAETZLICH = Map.of(OracleMengen.ORACLE_POSITIVKORPUS, 234,
            OracleMengen.ORACLE_GENERATOR, 59_994);

    /** Zusatzfunde unter Profil B: wie {@link #ZUSAETZLICH}, im Generator ohne die aufgewerteten Hosts. */
    static final Map<String, Integer> ZUSAETZLICH_PROFIL_B = Map.of(OracleMengen.ORACLE_POSITIVKORPUS, 234,
            OracleMengen.ORACLE_GENERATOR, 59_994 - 6_616);

    /**
     * Die Zahl der ersten Texte jeder Menge, auf die sich die Zahlen von T-2 beziehen (bis T-2 verglich der Test von
     * jedem Generator nur diese ersten Texte; ab T-3 laufen alle Generatoren vollstaendig). Die Zahlen von T-2
     * bleiben als Zaehlung auf diesem Praefix erhalten ({@link #ZUSAETZLICH_ERSTE}, {@link #AUFWERTUNGEN_ERSTE}).
     */
    static final int ERSTE = 20_000;

    /** Zusatzfunde in den ersten {@link #ERSTE} Texten je Menge, unveraendert gegenueber T-2 (ohne Profil/A). */
    static final Map<String, Integer> ZUSAETZLICH_ERSTE = Map.of(OracleMengen.ORACLE_POSITIVKORPUS, 234,
            OracleMengen.ORACLE_GENERATOR, 11_990);

    /** Wie {@link #ZUSAETZLICH_ERSTE} unter Profil B (ohne die aufgewerteten Hosts), unveraendert gegenueber T-2. */
    static final Map<String, Integer> ZUSAETZLICH_PROFIL_B_ERSTE = Map.of(OracleMengen.ORACLE_POSITIVKORPUS, 234,
            OracleMengen.ORACLE_GENERATOR, 11_990 - 1_315);

    /** Aufwertungen unter Profil B in den ersten {@link #ERSTE} Texten, unveraendert gegenueber T-2. */
    static final Map<String, Integer> AUFWERTUNGEN_ERSTE = Map.of(OracleMengen.ORACLE_GENERATOR, 1_315);

    /** Quelle eines Hosts aus dem Profil (praefix), ALT-Seite der Aufwertung. */
    static final String QUELLE_PROFIL_HOST = "profil-praefix";

    /** Quelle des Hosts der Oracle-Regel, neue Seite der Aufwertung. */
    static final String QUELLE_JDBC_HOST = "jdbc-host";

    /**
     * Aufwertungen je Menge unter Profil B (Nachtrag zu T-2): ein HOST aus dem Profil ({@code profil-praefix}, 0,8)
     * wird durch den HOST der Oracle-Regel ({@code jdbc-host}, 0,95) mit gleichem Bereich und Wert ersetzt. Ohne
     * Profil und mit Profil A: 0 (nicht genannte Menge: 0).
     */
    static final Map<String, Integer> AUFWERTUNGEN_PROFIL_B = Map.of(OracleMengen.ORACLE_GENERATOR, 6_616);

    /** Ergebnis des Vergleichs einer Menge. */
    record Messung(String menge, int texte, int funde, int zusaetzlich, List<String> verstoesse,
            List<String> zusatzFunde, int aufwertungen, List<String> aufwertungFunde, int optionsfunde) {

        String kurz() {
            return menge + "|texte=" + texte + "|funde=" + funde + "|zusaetzlich=" + zusaetzlich + "|aufwertungen="
                    + aufwertungen + "|optionsfunde=" + optionsfunde;
        }
    }

    /**
     * Ob die Stelle {@code pos} in einem Wort liegt, das mit {@code -} beginnt (eine Option der Kommandozeile): das
     * Wort reicht vom Leerraum davor bis zum Leerraum dahinter.
     */
    static boolean inOption(String text, int pos) {
        int von = pos;
        while (von > 0 && !Character.isWhitespace(text.charAt(von - 1))) {
            von--;
        }
        return text.charAt(von) == '-';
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

    /** Die Zeile des Textes, in der {@code pos} liegt (ohne Zeilenumbruch). */
    static String zeileVon(String text, int pos) {
        int von = pos;
        while (von > 0 && text.charAt(von - 1) != '\n' && text.charAt(von - 1) != '\r') {
            von--;
        }
        int bis = pos;
        while (bis < text.length() && text.charAt(bis) != '\n' && text.charAt(bis) != '\r') {
            bis++;
        }
        return text.substring(von, bis);
    }

    /** Vergleicht alt und neu auf den Texten einer Menge (Klassenbeschreibung, Regeln 1 bis 4). */
    static Messung vergleiche(String menge, List<String> texte, Function<String, List<Finding>> alt,
            Function<String, List<Finding>> neu) {
        int funde = 0;
        int zusaetzlich = 0;
        int aufwertungen = 0;
        int optionsfunde = 0;
        List<String> verstoesse = new ArrayList<>();
        List<String> zusatz = new ArrayList<>();
        List<String> aufwertung = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            String ort = menge + "#" + i + ": ";
            List<Finding> a = alt.apply(text);
            List<Finding> n = neu.apply(text);
            funde += a.size();
            if (a.equals(n)) {
                continue;
            }
            List<Finding> weitere = new ArrayList<>();
            List<Finding> aufgewertet = new ArrayList<>();
            for (Finding f : a) {
                if (n.contains(f)) {
                    continue;
                }
                Finding g = aufwertungVon(text, f, n);
                if (g != null) {
                    aufgewertet.add(g);
                    aufwertungen++;
                    aufwertung.add(ort + bereich(f) + " -> " + bereich(g));
                } else {
                    verstoesse.add(ort + "Fund von alt fehlt oder ist veraendert " + bereich(f));
                }
            }
            for (Finding g : n) {
                if (a.contains(g) || aufgewertet.contains(g)) {
                    continue;
                }
                weitere.add(g);
                zusaetzlich++;
                zusatz.add(ort + bereich(g));
                // dritte Art (Durchlauf 2, S-1/S-2): Geheimnis oder Ziel in einer Option einer nicht betroffenen
                // Zeile (null bis zwei Optionen, ohne Anfuehrung); der Altbestand verlor sie hinter dem Anker
                boolean inOption = !OracleStand.betroffen(zeileVon(text, g.start())) && inOption(text, g.start());
                if (inOption) {
                    optionsfunde++;
                }
                pruefeZusatzfund(ort, text, g, a, verstoesse, inOption);
            }
            BitSet soll = abdeckung(a);
            soll.or(abdeckung(weitere));
            if (!soll.equals(abdeckung(n))) {
                verstoesse.add(ort + "Abdeckung neu ist nicht alt plus weitere Funde");
            }
        }
        return new Messung(menge, texte.size(), funde, zusaetzlich, verstoesse, zusatz, aufwertungen, aufwertung,
                optionsfunde);
    }

    /**
     * Die einzige Ausnahme von Regel 1 (Aufwertung, Nachtrag zu T-2): Der Fund {@code f} von alt fehlt in neu, aber
     * neu hat einen Fund {@code g} mit gleichem Typ HOST, gleichem Bereich und gleichem Wert, ALT-Quelle genau
     * {@code profil-praefix}, neuer Quelle genau {@code jdbc-host} und hoeherer Konfidenz, und die Zeile ist
     * betroffen. Sonst {@code null} (ein Verstoss).
     */
    static Finding aufwertungVon(String text, Finding f, List<Finding> neu) {
        if (!"HOST".equals(f.type().name()) || !QUELLE_PROFIL_HOST.equals(f.source())
                || !OracleStand.betroffen(zeileVon(text, f.start()))) {
            return null;
        }
        for (Finding g : neu) {
            if (g.type().equals(f.type()) && g.start() == f.start() && g.end() == f.end()
                    && g.originalValue().equals(f.originalValue()) && QUELLE_JDBC_HOST.equals(g.source())
                    && g.confidence() > f.confidence()) {
                return g;
            }
        }
        return null;
    }

    private static void pruefeZusatzfund(String ort, String text, Finding g, List<Finding> a,
            List<String> verstoesse, boolean inOption) {
        if (Finding.SOURCE_MERGED.equals(g.source())) {
            verstoesse.add(ort + "zusammengelegter Fund " + bereich(g));
        }
        if (!TYPEN.contains(g.type().name())) {
            verstoesse.add(ort + "Typ ist nicht PASSWORT, HOST oder DBDIENST " + bereich(g));
        }
        if (!QUELLEN.contains(g.source())) {
            verstoesse.add(ort + "Quelle gehoert nicht zu diesem Feature " + bereich(g));
        }
        for (Finding f : a) {
            if (ueberlappt(f, g)) {
                verstoesse.add(ort + "weiterer Fund ueberlappt Fund von alt " + bereich(g));
                break;
            }
        }
        if (!inOption && !OracleStand.betroffen(zeileVon(text, g.start()))) {
            verstoesse.add(ort + "weiterer Fund in einer Zeile ohne Anker mit drei Optionen oder Anfuehrung "
                    + bereich(g));
        }
    }

    // ------------------------------------------------------------------ Varianten

    private static Recognizer erkenner(String datei) {
        return ProfilLeser.lesen(ProfilPruefstand.bytes(datei), "ab".repeat(32)).erkenner();
    }

    /** Eine Variante des Scans: alt und neu. */
    record Variante(String name, Function<String, List<Finding>> alt, Function<String, List<Finding>> neu) {
    }

    private static Variante ohneProfil() {
        return new Variante("ohne Profil", OracleStand.ALT::scan, TextScanner.standard()::scan);
    }

    private static Variante mitProfil(String datei) {
        Recognizer profil = erkenner(datei);
        return new Variante(datei, OracleStand.altMitProfil(profil),
                new ProfilScanner(TextScanner.standard(), profil)::scan);
    }

    private static void pruefe(Messung m) {
        pruefe(m, ZUSAETZLICH, Map.of());
    }

    private static void pruefe(Messung m, Map<String, Integer> zusaetzlich, Map<String, Integer> aufwertungen) {
        assertEquals(List.of(), m.verstoesse(), m.menge() + ": Verstoesse");
        assertEquals(zusaetzlich.getOrDefault(m.menge(), 0), m.zusaetzlich(),
                m.menge() + ": zusaetzliche Funde, Liste: "
                + m.zusatzFunde().subList(0, Math.min(300, m.zusatzFunde().size())));
        assertEquals(aufwertungen.getOrDefault(m.menge(), 0), m.aufwertungen(), m.menge() + ": Aufwertungen");
        assertEquals(OPTIONSFUNDE.getOrDefault(m.menge(), 0), m.optionsfunde(), m.menge() + ": Optionsfunde");
    }

    /**
     * Dritte Art Zusatzfund (Durchlauf 2, S-1 und S-2): Geheimnis oder Ziel in einer Option einer nicht betroffenen
     * Zeile (null bis zwei Optionen). Der Altbestand verlor sie, weil die Suche nach einem Oracle-Treffer erst hinter
     * dem Passwort weiterging. Je Menge fest (alle Varianten gleich); nicht genannte Menge: 0.
     */
    static final Map<String, Integer> OPTIONSFUNDE = Map.of();

    private static void pruefeAlleMengen(Variante v) {
        boolean profilB = v.name().equals(PROFIL_B);
        List<Messung> messungen = new ArrayList<>();
        for (OracleMengen.Menge menge : OracleMengen.alle()) {
            messungen.add(vergleiche(menge.name(), menge.vergleichsTexte(), v.alt(), v.neu()));
        }
        schreibeBericht(v.name(), messungen);
        for (Messung m : messungen) {
            // zuerst die Zahlen von T-2 auf den ersten ERSTE Texten (unveraendert), dann die Summe ueber alle Texte
            assertEquals((profilB ? ZUSAETZLICH_PROFIL_B_ERSTE : ZUSAETZLICH_ERSTE).getOrDefault(m.menge(), 0),
                    inErsten(m.zusatzFunde()), m.menge() + ": Zusatzfunde in den ersten " + ERSTE + " Texten");
            assertEquals((profilB ? AUFWERTUNGEN_ERSTE : Map.<String, Integer>of()).getOrDefault(m.menge(), 0),
                    inErsten(m.aufwertungFunde()), m.menge() + ": Aufwertungen in den ersten " + ERSTE + " Texten");
            pruefe(m, profilB ? ZUSAETZLICH_PROFIL_B : ZUSAETZLICH, profilB ? AUFWERTUNGEN_PROFIL_B : Map.of());
        }
    }

    /** Die Zahl der Eintraege ({@code menge#index: ...}), deren Textindex kleiner als {@link #ERSTE} ist. */
    static int inErsten(List<String> eintraege) {
        int n = 0;
        for (String e : eintraege) {
            int raute = e.indexOf('#');
            if (Integer.parseInt(e.substring(raute + 1, e.indexOf(':', raute))) < ERSTE) {
                n++;
            }
        }
        return n;
    }

    private static void schreibeBericht(String variante, List<Messung> messungen) {
        StringBuilder sb = new StringBuilder();
        sb.append("Variante ").append(variante).append('\n');
        for (Messung m : messungen) {
            sb.append(m.kurz()).append('\n');
            for (String z : m.zusatzFunde()) {
                sb.append("  ").append(z).append('\n');
            }
            for (String z : m.aufwertungFunde()) {
                sb.append("  Aufwertung ").append(z).append('\n');
            }
        }
        try {
            String name = variante.replace(".txt", "").replace(' ', '-');
            Path ziel = Path.of("target", "oracle-zusatzfunde-" + name + ".txt");
            Files.createDirectories(ziel.getParent());
            Files.writeString(ziel, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ Die Varianten (AK-16, AK-17, AK-19, AK-20)

    @Test
    void ohneProfil_alleMengen_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeAlleMengen(ohneProfil());
    }

    @Test
    void mitProfilA_alleMengen_keinVerstoss_zahlenExakt() {
        pruefeAlleMengen(mitProfil(PROFIL_A));
    }

    @Test
    void mitProfilB_alleMengen_keinVerstoss_zahlenExakt() {
        pruefeAlleMengen(mitProfil(PROFIL_B));
    }

    @Test
    void mengen_neunundvierzig_keineLeer_dreiDavonDiesesFeatures() {
        List<OracleMengen.Menge> alle = OracleMengen.alle();
        assertEquals(49, alle.size());
        assertEquals(49, alle.stream().map(OracleMengen.Menge::name).distinct().count());
        for (OracleMengen.Menge m : alle) {
            assertFalse(m.vergleichsTexte().isEmpty(), m.name() + ": leer");
        }
        assertEquals(3, OracleMengen.oracle().size());
        assertTrue(alle.stream().anyMatch(m -> m.name().equals(OracleMengen.NAME_HOLDOUT)));
    }

    // ------------------------------------------------------------------ Die Kopie ist der Scanner von heute

    @Test
    void alt_hatDieErkennerlisteVonStandard_vierzehnErkenner_gleichInReihenfolgeUndKlasse() {
        List<Recognizer> alt = OracleStand.ALT.recognizers();
        List<Recognizer> standard = TextScanner.standard().recognizers();
        assertEquals(14, alt.size());
        assertEquals(standard.size(), alt.size());
        int kopien = 0;
        for (int i = 0; i < alt.size(); i++) {
            String a = alt.get(i).getClass().getName();
            String s = standard.get(i).getClass().getName();
            if (a.equals(s)) {
                continue;
            }
            kopien++;
            assertEquals(s.replace(".geheimnis.", ".geheimnis.standoracle.").replace(".server.",
                    ".server.standoracle."), a, "Erkenner " + i + ": nur die Kopie darf abweichen");
            assertTrue(i == 8 || i == 11, "Index der Kopie: " + i);
        }
        assertEquals(2, kopien, "PasswortRecognizer und ServerRecognizer sind die Kopien");
    }

    @Test
    void alt_istGleichStandard_aufAllenBestandsmengen_undAufNichtBetroffenenTexten_objektgleichInJederListe() {
        // Umgestellt durch oracle-passwortluecke T-2: alt (T-1) ALT gleich standard() auf allen 49 Mengen; neu gilt
        // das auf den 46 Bestandsmengen und im Negativkorpus ganz, in den beiden Mengen mit Positivzeilen auf jedem
        // Text, fuer den OracleStand.betroffen nicht gilt (Zeilen mit Anker und drei Optionen oder Anfuehrung).
        int geprueft = 0;
        int betroffene = 0;
        for (OracleMengen.Menge menge : OracleMengen.alle()) {
            List<String> texte = menge.vergleichsTexte();
            if (texte.size() > 5000) {
                texte = texte.subList(0, 5000);
            }
            boolean mitPositiv = menge.name().equals(OracleMengen.ORACLE_POSITIVKORPUS)
                    || menge.name().equals(OracleMengen.ORACLE_GENERATOR);
            for (String text : texte) {
                if (mitPositiv && OracleStand.betroffen(text)) {
                    betroffene++;
                    continue;
                }
                assertTrue(OracleStand.ALT.scan(text).equals(TextScanner.standard().scan(text)),
                        menge.name() + ": ALT weicht von standard() ab");
                geprueft++;
            }
        }
        assertTrue(geprueft > 50_000, "geprueft: " + geprueft);
        assertTrue(betroffene > 3_000, "betroffene Texte der beiden Mengen: " + betroffene);
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final String AT = SynthetischeServer.AT;
    private static final String P = SynthetischeGeheimnisse.P_ORACLE;
    private static final String BETROFFEN = "sqlplus -S -L -M scott/" + P + AT + "dbx:1521/ABRX";
    private static final String NORMAL = "sqlplus -S scott/" + P + AT + "dbx:1521/ABRX";

    private static Function<String, List<Finding>> keine() {
        return text -> List.of();
    }

    /** Ein Fund {@code typ} mit {@code quelle} ueber das Passwort der Zeile. */
    private static Function<String, List<Finding>> mitFundBeimPasswort(String typ, String quelle) {
        return text -> {
            int p = text.indexOf(P);
            return p < 0 ? List.of() : List.of(new Finding(new FindingType(typ), P, p, p + P.length(), 0.95, quelle));
        };
    }

    private static Messung probe(List<String> texte, Function<String, List<Finding>> neu) {
        return vergleiche("Probe", texte, keine(), neu);
    }

    @Test
    void gegenprobe_unveraenderterScanner_keinVerstossKeinZusatz() {
        Messung m = probe(List.of(BETROFFEN, NORMAL), keine());
        assertEquals(List.of(), m.verstoesse());
        assertEquals(0, m.zusaetzlich());
    }

    @Test
    void gegenprobe_passwortFundInBetroffenerZeile_wirdGezaehlt_keinVerstoss() {
        Messung m = probe(List.of(BETROFFEN), mitFundBeimPasswort("PASSWORT", "passwort-verbindung"));
        assertEquals(1, m.zusaetzlich());
        assertEquals(List.of(), m.verstoesse());
        assertEquals(List.of("Probe#0: PASSWORT[" + BETROFFEN.indexOf(P) + "," + (BETROFFEN.indexOf(P) + P.length())
                + ")passwort-verbindung"), m.zusatzFunde());
    }

    @Test
    void gegenprobe_fundInNichtBetroffenerZeile_istEinVerstoss() {
        Messung m = probe(List.of(NORMAL), mitFundBeimPasswort("PASSWORT", "passwort-verbindung"));
        assertEquals(1, m.zusaetzlich());
        assertEquals(1, m.verstoesse().size());
        assertTrue(m.verstoesse().get(0).contains("Zeile ohne Anker"));
    }

    @Test
    void gegenprobe_falscherTypOderFalscheQuelleOderZusammengelegt_werdenGemeldet() {
        Messung typ = probe(List.of(BETROFFEN), mitFundBeimPasswort("EMAIL", "passwort-verbindung"));
        assertTrue(typ.verstoesse().stream().anyMatch(s -> s.contains("Typ ist nicht")), "Typ");
        Messung quelle = probe(List.of(BETROFFEN), mitFundBeimPasswort("PASSWORT", "passwort-kontext"));
        assertTrue(quelle.verstoesse().stream().anyMatch(s -> s.contains("Quelle gehoert nicht")), "Quelle");
        Messung merged = probe(List.of(BETROFFEN), mitFundBeimPasswort("PASSWORT", Finding.SOURCE_MERGED));
        assertTrue(merged.verstoesse().stream().anyMatch(s -> s.contains("zusammengelegter Fund")), "zusammengelegt");
        Messung host = probe(List.of(BETROFFEN), mitFundBeimPasswort("HOST", "jdbc-host"));
        assertEquals(List.of(), host.verstoesse(), "HOST mit jdbc-host ist erlaubt");
        Messung dienst = probe(List.of(BETROFFEN), mitFundBeimPasswort("DBDIENST", "jdbc-dienst"));
        assertEquals(List.of(), dienst.verstoesse(), "DBDIENST mit jdbc-dienst ist erlaubt");
    }

    @Test
    void gegenprobe_fehlenderOderVeraenderterFundVonAlt_wirdGemeldet() {
        Finding alt = new Finding(FindingType.IP, "x", 0, 1, 0.9, "ipv4");
        Messung fehlt = vergleiche("Probe", List.of("x"), t -> List.of(alt), t -> List.of());
        assertTrue(fehlt.verstoesse().stream().anyMatch(s -> s.contains("fehlt oder ist veraendert")));
        Finding anders = new Finding(FindingType.IP, "x", 0, 1, 0.8, "ipv4");
        Messung konfidenz = vergleiche("Probe", List.of("x"), t -> List.of(alt), t -> List.of(anders));
        assertFalse(konfidenz.verstoesse().isEmpty(), "Konfidenz geaendert");
        Finding quelle = new Finding(FindingType.IP, "x", 0, 1, 0.9, "andere");
        assertFalse(vergleiche("Probe", List.of("x"), t -> List.of(alt), t -> List.of(quelle)).verstoesse().isEmpty(),
                "Quelle geaendert");
    }

    @Test
    void gegenprobe_weitererFundUeberAltFund_wirdAlsUeberlappungGemeldet() {
        String text = BETROFFEN;
        int p = text.indexOf(P);
        Finding alt = new Finding(FindingType.PFAD, text.substring(p, p + 3), p, p + 3, 0.8, "pfad");
        Function<String, List<Finding>> altScan = t -> List.of(alt);
        Function<String, List<Finding>> neu = t -> List.of(alt, new Finding(new FindingType("PASSWORT"), P, p,
                p + P.length(), 0.95, "passwort-verbindung"));
        Messung m = vergleiche("Probe", List.of(text), altScan, neu);
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("ueberlappt Fund von alt")), "Ueberlappung");
    }

    @Test
    void gegenprobe_pruefeSchlaegtAn_beiFalscherZahlInDerTabelle() {
        Messung m = probe(List.of(BETROFFEN), mitFundBeimPasswort("PASSWORT", "passwort-verbindung"));
        assertThrows(AssertionError.class, () -> pruefe(m), "ein Zusatzfund, Tabelle erwartet 0");
        Messung ohne = probe(List.of(BETROFFEN), keine());
        pruefe(ohne);
        Messung mitVerstoss = probe(List.of(NORMAL), mitFundBeimPasswort("PASSWORT", "passwort-verbindung"));
        assertThrows(AssertionError.class, () -> pruefe(mitVerstoss), "Verstoss");
    }

    // ------------------------------------------------------------------ Dritte Art Zusatzfund (Nachtrag zu T-2, Nr. 8)

    private static final String W = SynthetischeGeheimnisse.P1;
    private static final String OPTION_ZEILE = "sqlplus -a --pwd=" + W + " scott/" + P + AT + "dbx:1521/ABRX";

    @Test
    void gegenprobe_dritteArt_zusatzfundInEinerOption_wirdGezaehlt_keinVerstoss() {
        int w = OPTION_ZEILE.indexOf(W);
        Messung m = probe(List.of(OPTION_ZEILE), alsFund("PASSWORT", "passwort-verbindung", 0.95, w, w + W.length()));
        assertEquals(List.of(), m.verstoesse());
        assertEquals(1, m.optionsfunde());
        assertEquals(1, m.zusaetzlich());
    }

    @Test
    void gegenprobe_dritteArt_zusatzfundAusserhalbEinerOption_inNichtBetroffenerZeile_istEinVerstoss() {
        int p = OPTION_ZEILE.indexOf(P);
        Messung m = probe(List.of(OPTION_ZEILE), alsFund("PASSWORT", "passwort-verbindung", 0.95, p, p + P.length()));
        assertEquals(0, m.optionsfunde(), "das Passwort steht nicht in einer Option");
        assertEquals(1, m.verstoesse().size());
        assertTrue(m.verstoesse().get(0).contains("Zeile ohne Anker"));
        assertTrue(inOption(OPTION_ZEILE, OPTION_ZEILE.indexOf(W)));
        assertFalse(inOption(OPTION_ZEILE, p));
    }

    @Test
    void gegenprobe_dritteArt_abweichendeZahlSchlaegtAn_undFalscheQuelleBleibtVerstoss() {
        int w = OPTION_ZEILE.indexOf(W);
        Messung m = probe(List.of(OPTION_ZEILE), alsFund("PASSWORT", "passwort-verbindung", 0.95, w, w + W.length()));
        // Tabelle erwartet 0 Optionsfunde (Menge "Probe"), gemessen ist 1
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 1), Map.of()), "Zahl weicht ab");
        Messung quelle = probe(List.of(OPTION_ZEILE), alsFund("PASSWORT", "passwort-kontext", 0.95, w, w + W.length()));
        assertTrue(quelle.verstoesse().stream().anyMatch(s -> s.contains("Quelle gehoert nicht")), "Quelle");
    }

    @Test
    void gegenprobe_zeileVon_undMeldungenOhneText() {
        assertEquals("b c", zeileVon("a\nb c\nd", 3));
        assertEquals("a", zeileVon("a\r\nb", 0));
        Messung m = probe(List.of(NORMAL), mitFundBeimPasswort("PASSWORT", "passwort-verbindung"));
        for (String s : m.verstoesse()) {
            assertFalse(s.contains("scott") || s.contains(P) || s.contains("sqlplus"), "Inhalt in der Meldung");
        }
        assertFalse(m.kurz().contains("scott"));
    }

    // ------------------------------------------------------------------ Aufwertung (Nachtrag zu T-2)

    private static Function<String, List<Finding>> alsFund(String typ, String quelle, double konfidenz, int start,
            int ende) {
        return text -> List.of(new Finding(new FindingType(typ), text.substring(start, ende), start, ende, konfidenz,
                quelle));
    }

    private static Messung aufwertungsProbe(String text, Function<String, List<Finding>> alt,
            Function<String, List<Finding>> neu) {
        return vergleiche("Probe", List.of(text), alt, neu);
    }

    @Test
    void gegenprobe_aufwertung_inBetroffenerZeile_wirdGezaehlt_keinVerstoss() {
        int h = BETROFFEN.indexOf("dbx");
        Messung m = aufwertungsProbe(BETROFFEN, alsFund("HOST", "profil-praefix", 0.8, h, h + 3),
                alsFund("HOST", "jdbc-host", 0.95, h, h + 3));
        assertEquals(List.of(), m.verstoesse());
        assertEquals(1, m.aufwertungen());
        assertEquals(0, m.zusaetzlich());
    }

    @Test
    void gegenprobe_aufwertung_unzulaessigeFormen_sindVerstoesse() {
        int h = BETROFFEN.indexOf("dbx");
        Function<String, List<Finding>> alt = alsFund("HOST", "profil-praefix", 0.8, h, h + 3);
        int hn = NORMAL.indexOf("dbx");
        assertFalse(aufwertungsProbe(NORMAL, alsFund("HOST", "profil-praefix", 0.8, hn, hn + 3),
                alsFund("HOST", "jdbc-host", 0.95, hn, hn + 3)).verstoesse().isEmpty(), "nicht betroffene Zeile");
        assertFalse(aufwertungsProbe(BETROFFEN, alt, alsFund("HOST", "jdbc-host", 0.95, h, h + 2)).verstoesse()
                .isEmpty(), "anderer Bereich");
        assertFalse(aufwertungsProbe(BETROFFEN, alt, alsFund("DBDIENST", "jdbc-host", 0.95, h, h + 3)).verstoesse()
                .isEmpty(), "anderer Typ");
        assertFalse(aufwertungsProbe(BETROFFEN, alt, alsFund("HOST", "jdbc-host", 0.7, h, h + 3)).verstoesse()
                .isEmpty(), "niedrigere Konfidenz");
        assertFalse(aufwertungsProbe(BETROFFEN, alsFund("HOST", "profil-wort", 0.8, h, h + 3),
                alsFund("HOST", "jdbc-host", 0.95, h, h + 3)).verstoesse().isEmpty(), "andere ALT-Quelle");
        assertFalse(aufwertungsProbe(BETROFFEN, alt, alsFund("HOST", "jdbc-dienst", 0.95, h, h + 3)).verstoesse()
                .isEmpty(), "andere neue Quelle");
    }

    @Test
    void profilB_hostPraefix_dreiOptionen_gleicherPseudonymisierterTextWieOhneOptionen_roundtripByteGleich() {
        Recognizer profil = erkenner(PROFIL_B);
        ProfilScanner scanner = new ProfilScanner(TextScanner.standard(), profil);
        String ohne = "sqlplus scott/" + P + AT + "dbsrv-ora01:1521/ABRX";
        String mit = "sqlplus -S -L -M scott/" + P + AT + "dbsrv-ora01:1521/ABRX";
        Pseudonymizer pseudonymizer = new Pseudonymizer();
        PseudonymizationResult a = pseudonymizer.pseudonymize(ohne, scanner.scan(ohne));
        PseudonymizationResult b = pseudonymizer.pseudonymize(mit, scanner.scan(mit));
        assertEquals(a.text(), b.text().replace(" -S -L -M", ""), "gleicher Text bis auf die Optionen");
        assertFalse(b.text().contains("dbsrv-ora01") || b.text().contains(P), "Host und Passwort ersetzt");
        assertEquals(mit, new Reidentifier().restore(b.text(), b.mapping()).text(), "Roundtrip");
    }
}
