package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Differenztest "Scan mit eigenen Begriffen gegen Scan ohne" (Plan eigene-begriffe, Kapitel 7.2, T-3; Anforderung
 * AK-32, AK-33, AK-35): ueber die 22 Mengen des Bestands, die Server- und Profil-Korpora und die Korpora und die
 * ersten 20 000 Texte beider Generatoren dieses Features, mit Inhalt E1 und dem 500er-Satz (mit den drei
 * Ticket-Woertern), ohne Profil, mit Profil A und mit Profil B. Fuer jeden Text gilt: (1) jeder Fund des Scans ohne
 * eigene Begriffe steht feldgleich im Ergebnis; (2) jeder weitere Fund hat die Quelle {@code eigener-begriff}, einen
 * Typ des Eintrags und ueberlappt keinen alten Fund; (3) die Abdeckung des Ergebnisses ist die Abdeckung des alten
 * Ergebnisses vereinigt mit den Kandidaten des Erkenners; (4) kein weiterer Fund hat die Quelle
 * {@code zusammengelegt}. Zulaessige Ausnahmen gibt es keine. Die Zahl der zusaetzlichen Funde je Menge ist
 * festgehalten ({@link #ERWARTET}); jeder zusaetzliche Fund in einer Bestandsmenge stuende einzeln im Bericht.
 *
 * <p>Abweichung vom Wortlaut des Plans (Paket {@code recognizer}): Die Mengen sind in diesem Paket paketintern. Die
 * Mengenliste entspricht der von {@code ProfilScannerDifferenzTest}. Meldungen nennen nur Menge, Index und Zahlen.
 */
class BegriffeDifferenzTest {

    private static final int ERSTE = 20_000;
    private static final String PRUEFSUMME = "ab".repeat(32);

    static final String BEGRIFFE_NEGATIVKORPUS = "Begriffe-Negativkorpus";
    static final String BEGRIFFE_POSITIVKORPUS = "Begriffe-Positivkorpus";
    static final String BEGRIFFE_NEGATIV_GENERATOR = "Begriffe-Negativ-Generator (20000)";
    static final String BEGRIFFE_POSITIV_GENERATOR = "Begriffe-Positiv-Generator (20000)";

    /**
     * Zahl der zusaetzlichen Funde, nur dort, wo sie nicht 0 ist; Schluessel {@code Satz|Profil|Menge}; Satz
     * {@code E1} oder {@code 500}, Profil {@code ohne}, {@code A} oder {@code B}.
     */
    static final Map<String, Integer> ERWARTET = Map.ofEntries(
            Map.entry("E1|ohne|Negativkorpus", 4),
            Map.entry("500|ohne|Negativkorpus", 5),
            Map.entry("E1|ohne|Positivkorpus", 1),
            Map.entry("500|ohne|Positivkorpus", 2),
            Map.entry("E1|ohne|Referenz-Ticket", 2),
            Map.entry("500|ohne|Referenz-Ticket", 4),
            Map.entry("E1|ohne|Negativ-Generator", 2859),
            Map.entry("500|ohne|Negativ-Generator", 2859),
            Map.entry("E1|ohne|Server-Negativkorpus", 3),
            Map.entry("500|ohne|Server-Negativkorpus", 3),
            Map.entry("E1|ohne|Profil-Negativkorpus", 2),
            Map.entry("500|ohne|Profil-Negativkorpus", 2),
            Map.entry("E1|ohne|Profil-Positivkorpus", 22),
            Map.entry("500|ohne|Profil-Positivkorpus", 25),
            Map.entry("E1|ohne|Profil-Negativ-Generator (20000)", 680),
            Map.entry("500|ohne|Profil-Negativ-Generator (20000)", 680),
            Map.entry("E1|ohne|Begriffe-Positivkorpus", 45),
            Map.entry("500|ohne|Begriffe-Positivkorpus", 49),
            Map.entry("500|ohne|Begriffe-Positiv-Generator (20000)", 1),
            Map.entry("E1|A|Negativkorpus", 4),
            Map.entry("500|A|Negativkorpus", 5),
            Map.entry("E1|A|Positivkorpus", 1),
            Map.entry("500|A|Positivkorpus", 2),
            Map.entry("E1|A|Referenz-Ticket", 1),
            Map.entry("500|A|Referenz-Ticket", 3),
            Map.entry("E1|A|Negativ-Generator", 2859),
            Map.entry("500|A|Negativ-Generator", 2859),
            Map.entry("E1|A|Server-Negativkorpus", 3),
            Map.entry("500|A|Server-Negativkorpus", 3),
            Map.entry("E1|A|Profil-Negativkorpus", 2),
            Map.entry("500|A|Profil-Negativkorpus", 2),
            Map.entry("E1|A|Profil-Positivkorpus", 4),
            Map.entry("500|A|Profil-Positivkorpus", 7),
            Map.entry("E1|A|Profil-Negativ-Generator (20000)", 680),
            Map.entry("500|A|Profil-Negativ-Generator (20000)", 680),
            Map.entry("E1|A|Begriffe-Positivkorpus", 13),
            Map.entry("500|A|Begriffe-Positivkorpus", 17),
            Map.entry("500|A|Begriffe-Positiv-Generator (20000)", 1),
            Map.entry("E1|B|Profil-Negativkorpus", 2),
            Map.entry("500|B|Profil-Negativkorpus", 2),
            Map.entry("E1|B|Profil-Positivkorpus", 2),
            Map.entry("500|B|Profil-Positivkorpus", 2),
            Map.entry("E1|B|Profil-Negativ-Generator (20000)", 680),
            Map.entry("500|B|Profil-Negativ-Generator (20000)", 680),
            Map.entry("E1|B|Begriffe-Positivkorpus", 3),
            Map.entry("500|B|Begriffe-Positivkorpus", 3),
            Map.entry("500|B|Begriffe-Positiv-Generator (20000)", 1));

    private static final Recognizer KEIN_PROFIL = text -> {
        Objects.requireNonNull(text, "text");
        return List.of();
    };

    // ------------------------------------------------------------------ Mengen

    private static List<String> erste(List<String> texte) {
        assertTrue(texte.size() >= ERSTE, "Generator hat zu wenige Texte");
        return new ArrayList<>(texte.subList(0, ERSTE));
    }

    private static List<String> textwerte(List<ServerPositivGenerator.Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (ServerPositivGenerator.Text t : texte) {
            liste.add(t.text());
        }
        return liste;
    }

    private static List<String> texteDerMenge(String name) {
        switch (name) {
            case ProfilScannerDifferenzTest.SERVER_NEGATIVKORPUS:
                return ServerPruefstand.negativSaetze();
            case ProfilScannerDifferenzTest.SERVER_POSITIVKORPUS:
                return ServerPositivKorpus.faelle().stream().map(ServerPositivKorpus.Fall::text).toList();
            case ProfilScannerDifferenzTest.SERVER_GRENZFAELLE:
                return ServerPruefstand.grenzfaelle();
            case ProfilScannerDifferenzTest.SERVER_GEN_NEGATIV:
                return erste(ServerNegativGenerator.lauf().texte());
            case ProfilScannerDifferenzTest.SERVER_GEN_FQDN:
                return erste(textwerte(ServerPositivGenerator.fqdn().texte()));
            case ProfilScannerDifferenzTest.SERVER_GEN_VERBINDUNG:
                return erste(textwerte(ServerPositivGenerator.oracleOdbc().texte()));
            case ProfilScannerDifferenzTest.SERVER_GEN_IPV6:
                return erste(textwerte(ServerPositivGenerator.ipv6().texte()));
            case ProfilScannerDifferenzTest.PROFIL_NEGATIVKORPUS:
                return ProfilPruefstand.negativSaetze();
            case ProfilScannerDifferenzTest.PROFIL_POSITIVKORPUS:
                return ProfilPositivKorpus.faelle().stream().map(ProfilPositivKorpus.Fall::text).toList();
            case ProfilScannerDifferenzTest.PROFIL_GENERATOR_20000:
                return erste(ProfilNegativGenerator.lauf().texte());
            case BEGRIFFE_NEGATIVKORPUS:
                return BegriffePruefstand.negativSaetze();
            case BEGRIFFE_POSITIVKORPUS:
                return BegriffePositivKorpus.faelle().stream().map(BegriffePositivKorpus.Fall::text).toList();
            case BEGRIFFE_NEGATIV_GENERATOR:
                return erste(BegriffeNegativGenerator.lauf().texte());
            case BEGRIFFE_POSITIV_GENERATOR:
                return erste(BegriffePositivGenerator.lauf(BegriffePositivGenerator.SEED, ERSTE).faelle().stream()
                        .map(BegriffePositivGenerator.Fall::text).toList());
            default:
                return ProfilStandSiegelTest.texte(name);
        }
    }

    /** Alle Mengen: die 22 des Bestands, die Server- und Profil-Korpora und die Mengen dieses Features. */
    static List<String> alleMengen() {
        List<String> namen = new ArrayList<>(DatumMengen.NAMEN);
        namen.add(ProfilStandSiegelTest.MENGE_1I);
        namen.addAll(List.of(ProfilStandSiegelTest.NEGATIVKORPUS, ProfilStandSiegelTest.POSITIVKORPUS,
                ProfilStandSiegelTest.REFERENZ_TICKET, ProfilStandSiegelTest.NEGATIV_GENERATOR,
                ProfilStandSiegelTest.POSITIV_GENERATOR, ProfilStandSiegelTest.VERLETZEND_GENERATOR,
                ProfilStandSiegelTest.MISCHMENGE));
        namen.addAll(List.of(ProfilScannerDifferenzTest.SERVER_NEGATIVKORPUS,
                ProfilScannerDifferenzTest.SERVER_POSITIVKORPUS, ProfilScannerDifferenzTest.SERVER_GRENZFAELLE,
                ProfilScannerDifferenzTest.SERVER_GEN_NEGATIV, ProfilScannerDifferenzTest.SERVER_GEN_FQDN,
                ProfilScannerDifferenzTest.SERVER_GEN_VERBINDUNG, ProfilScannerDifferenzTest.SERVER_GEN_IPV6,
                ProfilScannerDifferenzTest.PROFIL_NEGATIVKORPUS, ProfilScannerDifferenzTest.PROFIL_POSITIVKORPUS,
                ProfilScannerDifferenzTest.PROFIL_GENERATOR_20000));
        namen.addAll(List.of(BEGRIFFE_NEGATIVKORPUS, BEGRIFFE_POSITIVKORPUS, BEGRIFFE_NEGATIV_GENERATOR,
                BEGRIFFE_POSITIV_GENERATOR));
        return namen;
    }

    // ------------------------------------------------------------------ Vergleich

    /** Ergebnis fuer eine Menge: zusaetzliche Funde und Verstoesse; Meldungen ohne Text und Fundwert. */
    private record Messung(int texte, int zusaetzlich, List<String> verstoesse, List<String> einzeln) {
    }

    private static BitSet abdeckung(List<Finding> funde, int laenge) {
        BitSet b = new BitSet(laenge);
        for (Finding f : funde) {
            b.set(f.start(), f.end());
        }
        return b;
    }

    private static boolean ueberlappt(Finding a, List<Finding> liste) {
        for (Finding b : liste) {
            if (a.start() < b.end() && b.start() < a.end()) {
                return true;
            }
        }
        return false;
    }

    private static Messung messe(String menge, List<String> texte, List<List<Finding>> alt, ProfilScanner neu,
            Recognizer begriffe, Set<String> typen, boolean bestand) {
        int zusaetzlich = 0;
        List<String> verstoesse = new ArrayList<>();
        List<String> einzeln = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            List<Finding> a = alt.get(i);
            List<Finding> n = neu.scan(text);
            Set<Finding> menge1 = new HashSet<>(n);
            for (Finding f : a) {
                if (!menge1.contains(f)) {
                    verstoesse.add(menge + "#" + i + ": alter Fund fehlt");
                }
            }
            Set<Finding> altMenge = new HashSet<>(a);
            for (Finding f : n) {
                if (altMenge.contains(f)) {
                    continue;
                }
                zusaetzlich++;
                if (bestand) {
                    einzeln.add(menge + "#" + i + " " + f.start() + "-" + f.end() + " " + f.type().name());
                }
                if (!EigeneBegriffe.QUELLE.equals(f.source()) || !typen.contains(f.type().name())
                        || ueberlappt(f, a)) {
                    verstoesse.add(menge + "#" + i + ": weiterer Fund nicht aus eigenen Begriffen oder ueberlappt");
                }
            }
            BitSet soll = abdeckung(a, text.length());
            soll.or(abdeckung(begriffe.detect(text), text.length()));
            if (!soll.equals(abdeckung(n, text.length()))) {
                verstoesse.add(menge + "#" + i + ": Abdeckung verschieden");
            }
        }
        return new Messung(texte.size(), zusaetzlich, verstoesse, einzeln);
    }

    private static void pruefe(String profilName, String profilDatei) {
        Recognizer profil = profilDatei == null ? null
                : ProfilLeser.lesen(ProfilPruefstand.bytes(profilDatei), PRUEFSUMME).erkenner();
        TextScanner basis = TextScanner.standard();
        ProfilScanner altScanner = new ProfilScanner(basis, profil == null ? KEIN_PROFIL : profil);
        Map<String, byte[]> saetze = new LinkedHashMap<>();
        saetze.put("E1", EigeneBegriffeTestdaten.e1());
        saetze.put("500", EigeneBegriffeTestdaten.inhalt500());
        Map<String, Integer> gemessen = new LinkedHashMap<>();
        List<String> verstoesse = new ArrayList<>();
        List<String> bestandsfunde = new ArrayList<>();
        Set<String> bestandsmengen = new HashSet<>(ProfilStandSiegelTest.NAMEN);
        for (String menge : alleMengen()) {
            List<String> texte = texteDerMenge(menge);
            List<List<Finding>> alt = new ArrayList<>(texte.size());
            for (String t : texte) {
                alt.add(altScanner.scan(t));
            }
            for (Map.Entry<String, byte[]> satz : saetze.entrySet()) {
                EigeneBegriffe eintrag = EigeneBegriffe.lesen(satz.getValue()).orElseThrow();
                Recognizer begriffe = eintrag.erkenner().orElseThrow();
                Set<String> typen = new HashSet<>(eintrag.anzeigenamen().keySet());
                ProfilScanner neu = new ProfilScanner(basis, profil == null ? KEIN_PROFIL : profil, begriffe);
                Messung m = messe(menge, texte, alt, neu, begriffe, typen, bestandsmengen.contains(menge));
                assertEquals(texte.size(), m.texte(), menge + ": Zahl der Texte");
                verstoesse.addAll(m.verstoesse());
                bestandsfunde.addAll(m.einzeln());
                if (m.zusaetzlich() > 0) {
                    gemessen.put(satz.getKey() + "|" + profilName + "|" + menge, m.zusaetzlich());
                }
            }
        }
        assertTrue(verstoesse.isEmpty(), "Verstoesse (" + verstoesse.size() + "), erste: "
                + verstoesse.subList(0, Math.min(10, verstoesse.size())));
        Map<String, Integer> erwartet = new LinkedHashMap<>();
        ERWARTET.forEach((k, v) -> {
            if (k.split("\\|", -1)[1].equals(profilName)) {
                erwartet.put(k, v);
            }
        });
        assertTrue(erwartet.equals(gemessen), "Zahl der zusaetzlichen Funde, gemessen: " + gemessen
                + "; einzeln in den Bestandsmengen: " + bestandsfunde);
    }

    @Test
    void ohneProfil_jederAlteFundBleibt_weitereFundeNurAusEigenenBegriffen() {
        pruefe("ohne", null);
    }

    @Test
    void mitProfilA_jederAlteFundBleibt_weitereFundeNurAusEigenenBegriffen() {
        pruefe("A", "profil-a.txt");
    }

    @Test
    void mitProfilB_jederAlteFundBleibt_weitereFundeNurAusEigenenBegriffen() {
        pruefe("B", "profil-b.txt");
    }

    @Test
    void gegenprobe_einErkennerMitUeberlappungWirdBemerkt() {
        FindingType ip = new FindingType("IP");
        List<Finding> alt = List.of(new Finding(ip, "abcd", 4, 8, 0.9, "ip"));
        assertTrue(ueberlappt(new Finding(ip, "abcd", 2, 6, 0.95, "ip"), alt), "Ueberlappung links");
        assertTrue(ueberlappt(new Finding(ip, "abcd", 6, 10, 0.95, "ip"), alt), "Ueberlappung rechts");
        assertTrue(ueberlappt(new Finding(ip, "ab", 5, 7, 0.95, "ip"), alt), "Fund innerhalb");
        assertTrue(!ueberlappt(new Finding(ip, "abcd", 0, 4, 0.95, "ip"), alt), "angrenzend davor");
        assertTrue(!ueberlappt(new Finding(ip, "abcd", 8, 12, 0.95, "ip"), alt), "angrenzend dahinter");
        BitSet a = abdeckung(alt, 12);
        assertEquals(4, a.cardinality());
    }
}
