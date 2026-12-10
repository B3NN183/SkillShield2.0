package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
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
 * samt Hold-out der Namen, die Mengen dieses Features; Generatoren mit den ersten {@link OracleMengen#GENERATOR_TEXTE}
 * Texten) in drei Varianten: ohne Profil, mit Profil A und mit Profil B ({@link ProfilScanner} mit {@code standard()}
 * gegen {@link OracleStand#altMitProfil(Recognizer)}). Je Text gilt:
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
 * <b>Stand T-1:</b> {@code standard()} ist gleich {@code ALT}; alle Zahlen der Zusatzfunde in {@link #ZUSAETZLICH}
 * sind 0 (jede nicht genannte Menge hat 0). <b>Stand T-2</b> traegt dort die gemessenen Zahlen je Menge ein (jeder
 * Zusatzfund steht dann einzeln in {@code messung-t2-zusatzfunde.txt}); die Pruefregeln 1 bis 4 bleiben unveraendert.
 * Meldungen nennen nur Menge, Textindex, Bereich, Typ und Quelle, nie Text oder Wert; der Test schreibt je Variante
 * {@code target/oracle-zusatzfunde-*.txt}. Die Gegenproben belegen, dass der Vergleich anschlaegt.
 */
class OracleDifferenzTest {

    static final String PROFIL_A = "profil-a.txt";
    static final String PROFIL_B = "profil-b.txt";

    /** Typen und Quellen der erlaubten Zusatzfunde (AK-17). */
    static final Set<String> TYPEN = Set.of("PASSWORT", "HOST", "DBDIENST");
    static final Set<String> QUELLEN = Set.of("passwort-verbindung", "jdbc-host", "jdbc-dienst");

    /**
     * Zusaetzliche Funde je Menge (alle drei Varianten gleich; Stand T-1: keine). Eine nicht genannte Menge hat 0.
     */
    static final Map<String, Integer> ZUSAETZLICH = Map.of();

    /** Ergebnis des Vergleichs einer Menge. */
    record Messung(String menge, int texte, int funde, int zusaetzlich, List<String> verstoesse,
            List<String> zusatzFunde) {

        String kurz() {
            return menge + "|texte=" + texte + "|funde=" + funde + "|zusaetzlich=" + zusaetzlich;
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
        List<String> verstoesse = new ArrayList<>();
        List<String> zusatz = new ArrayList<>();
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
            for (Finding f : a) {
                if (!n.contains(f)) {
                    verstoesse.add(ort + "Fund von alt fehlt oder ist veraendert " + bereich(f));
                }
            }
            for (Finding g : n) {
                if (a.contains(g)) {
                    continue;
                }
                weitere.add(g);
                zusaetzlich++;
                zusatz.add(ort + bereich(g));
                pruefeZusatzfund(ort, text, g, a, verstoesse);
            }
            BitSet soll = abdeckung(a);
            soll.or(abdeckung(weitere));
            if (!soll.equals(abdeckung(n))) {
                verstoesse.add(ort + "Abdeckung neu ist nicht alt plus weitere Funde");
            }
        }
        return new Messung(menge, texte.size(), funde, zusaetzlich, verstoesse, zusatz);
    }

    private static void pruefeZusatzfund(String ort, String text, Finding g, List<Finding> a,
            List<String> verstoesse) {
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
        if (!OracleStand.betroffen(zeileVon(text, g.start()))) {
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
        assertEquals(List.of(), m.verstoesse(), m.menge() + ": Verstoesse");
        assertEquals(ZUSAETZLICH.getOrDefault(m.menge(), 0), m.zusaetzlich(),
                m.menge() + ": zusaetzliche Funde, Liste: "
                + m.zusatzFunde().subList(0, Math.min(300, m.zusatzFunde().size())));
    }

    private static void pruefeAlleMengen(Variante v) {
        List<Messung> messungen = new ArrayList<>();
        for (OracleMengen.Menge menge : OracleMengen.alle()) {
            messungen.add(vergleiche(menge.name(), menge.vergleichsTexte(), v.alt(), v.neu()));
        }
        schreibeBericht(v.name(), messungen);
        for (Messung m : messungen) {
            pruefe(m);
        }
    }

    private static void schreibeBericht(String variante, List<Messung> messungen) {
        StringBuilder sb = new StringBuilder();
        sb.append("Variante ").append(variante).append('\n');
        for (Messung m : messungen) {
            sb.append(m.kurz()).append('\n');
            for (String z : m.zusatzFunde()) {
                sb.append("  ").append(z).append('\n');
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
    void alt_istGleichStandard_aufAllenMengen_objektgleichInJederListe() {
        int geprueft = 0;
        for (OracleMengen.Menge menge : OracleMengen.alle()) {
            List<String> texte = menge.vergleichsTexte();
            if (texte.size() > 5000) {
                texte = texte.subList(0, 5000);
            }
            for (String text : texte) {
                assertTrue(OracleStand.ALT.scan(text).equals(TextScanner.standard().scan(text)),
                        menge.name() + ": ALT weicht von standard() ab");
                geprueft++;
            }
        }
        assertTrue(geprueft > 50_000, "geprueft: " + geprueft);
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
}
