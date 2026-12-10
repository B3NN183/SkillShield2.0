package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.name.NameRecognizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandName;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Differenztest alt gegen neu fuer das Feature personennamen-erkennung (Plan Kapitel 7.2, T-1; Anforderung AK-14,
 * AK-15): Er vergleicht {@code TextScanner.standard()} (neu) mit der eingefrorenen Kopie
 * {@link TextScannerStandName#ALT} (alt) auf den 22 versiegelten Mengen von {@link ProfilStandSiegelTest}, den
 * Korpora und den Generatoren der Features server-hosts-erkennung und telefonnummern-erkennung (Generatoren mit
 * {@link #GENERATOR_TEXTE} Texten: bis T-5 die ersten 20 000, ab T-6 vollstaendig 100 000) und, mit Profil A, Profil B
 * und eigenen Begriffen,
 * {@link ProfilScanner} mit {@code standard()} gegen "alt mit Profil (und Begriffen)"
 * ({@link NameStand#altMitProfil(Recognizer)}, {@link NameStand#altMitProfilUndBegriffen(Recognizer, Recognizer)}).
 * Je Text gilt:
 * <ol>
 * <li>jeder Fund von alt steht feldgleich in der neuen Liste, auch jeder Profil- und Begriffs-Fund (die NAME-Stufe
 * steht hinter beiden, Plan 1.1);</li>
 * <li>jeder weitere Fund hat den Typ {@code NAME}, eine Quelle aus {@link NameStand#QUELLEN} mit dem Status aktiv
 * ({@link #AKTIV}) und ueberlappt keinen Fund von alt;</li>
 * <li>die Abdeckung der neuen Liste ist die von alt vereinigt mit den Positionen der Kandidaten des neuen Erkenners,
 * ausgenommen Reststuecke ohne Buchstaben (Schutzgarantie und nichts darueber hinaus);</li>
 * <li>kein weiterer Fund hat die Quelle {@code zusammengelegt};</li>
 * <li>jeder weitere Fund liegt in einer Zeile mit einem Ausloeser aus D-4 bis D-7 (einfache, unabhaengige Suche mit
 * der Referenzlesung von {@link NamenWaechterTest}); bei {@code name-signatur} genuegt die Formel in einer der zwei
 * Zeilen davor.</li>
 * </ol>
 * Stand T-1: {@code standard()} war gleich {@code ALT}; {@link #AKTIV} war leer, {@link #KANDIDATEN} lieferte nichts,
 * und alle Tabellen der Zusatzfunde waren leer. Stand T-3: {@code name-anrede} ist aktiv, {@link #KANDIDATEN} ist
 * {@code new NameRecognizer()::detect}, die Tabellen tragen die gemessenen Zahlen je Menge (Bericht
 * {@code messung-t3-zusatzfunde.txt}; der Test schreibt je Variante {@code target/name-zusatzfunde-*.txt}), und die
 * Korpora und Generatoren dieses Features (ohne den gesperrten Hold-out) gehoeren zu den Mengen. Stand T-4:
 * {@code name-rolle} ist aktiv, die Zahlen sind nachgemessen (Bericht {@code messung-t4-zusatzfunde.txt}); die
 * Pruefregeln 1 bis 5 sind unveraendert. Spaetere Tasks schalten die weiteren Quellen in {@link #AKTIV} frei.
 * Ausserdem liefert {@code ALT} ohne die Funde der Server- und der Telefon-Erkennung alle 22 Siegel von
 * {@link ProfilStandSiegelTest}: Das belegt, dass die Kopie genau der Scanner von heute ist. Meldungen nennen nur
 * Menge, Textindex, Bereich, Typ und Quelle, nie Text oder Wert. Die Gegenproben belegen, dass der Vergleich
 * anschlaegt.
 */
class NameDifferenzTest {

    static final FindingType NAME = new FindingType("NAME");

    static final String PROFIL_A = "profil-a.txt";
    static final String PROFIL_B = "profil-b.txt";

    /**
     * Zahl der Texte je Generator (Plan 7.2): ab T-6 vollstaendig, 100 000 (bis T-5 nur die ersten 20 000; die Zahlen
     * der Mengen dieses Features sind deshalb umgestellt, siehe {@link #ZUSAETZLICH_OHNE}).
     */
    static final int GENERATOR_TEXTE = 100_000;

    /**
     * Die Quellen mit dem Status {@code AKTIV}; Stand T-5: alle fuenf (Stand T-4: {@code name-anrede} und
     * {@code name-rolle}).
     */
    static final Set<String> AKTIV = Set.of("name-anrede", "name-rolle", "name-von", "name-signatur", "name-gruss");

    /**
     * Zusaetzliche Funde (Quellen {@code name-anrede} und {@code name-rolle}) je Bestandsmenge, gemessen in T-3 und T-4
     * (Stand T-1: alle 0); jede nicht genannte Menge hat 0. Die Zahl ist in allen fuenf Varianten gleich, weil Profil
     * A, Profil B und die gemerkten Begriffe in keiner dieser Mengen einen Namensbereich ueberlappen (V-8). Jeder Fund
     * steht in den Berichten {@code messung-t3-zusatzfunde.txt} und {@code messung-t4-zusatzfunde.txt}. Seit T-4
     * (Ist-Zahlen eingetragen, Pruefregel unveraendert): {@code Referenz-Ticket} 1, {@code telefon-negativkorpus} 2
     * (vorher 1) und {@code telefon-positivkorpus} 3 (vorher 2), je ein Fund der Quelle {@code name-rolle}; die Summe
     * der Bestandsmengen steigt von 355 auf 358, alle {@code name-anrede}-Zahlen bleiben. Seit T-6 (Generatoren
     * vollstaendig mit 100 000 Texten): {@code server-gen-verbindung} 3, je ein Fund der Quelle {@code name-anrede} in
     * den Texten 55666, 64914 und 94371 (jenseits der ersten 20 000): eine zufaellig erzeugte Kennung endet auf
     * {@code dr} oder {@code hr}, dahinter folgt {@code . Danach Neustart.}; formal ein Namenswort hinter {@code Dr.}
     * bzw. {@code Hr.} (Grenze G-19), keine Regeldeutung ueber D-4 hinaus; Bericht
     * {@code messung-t6-zusatzfunde.txt}.
     */
    private static final Map<String, Integer> BESTAND = Map.ofEntries(Map.entry("Teil 1c", 23),
            Map.entry("Teil 1d", 2), Map.entry("Teil 1e", 4), Map.entry("Teil 1f", 15), Map.entry("Teil 1g", 184),
            Map.entry("Teil 1h", 7), Map.entry("Korpus", 2), Map.entry("Korpus Teil 2", 1),
            Map.entry("Generatoren", 112), Map.entry("KVNR-Korpus", 1), Map.entry("KVNR-ohne-Kontext-Korpus", 1),
            Map.entry("Referenz-Ticket", 1), Map.entry("telefon-negativkorpus", 2),
            Map.entry("telefon-positivkorpus", 3), Map.entry("server-gen-verbindung", 3));

    /** Die Zahlen je Variante: Bestandsmengen und die Mengen dieses Features (Positivkorpus, Ticket, Generator). */
    private static Map<String, Integer> zahlen(int positivkorpus, int ticketkorpus, int genPositiv) {
        Map<String, Integer> m = new java.util.HashMap<>(BESTAND);
        m.put(NAME_POSITIVKORPUS, positivkorpus);
        m.put(NAME_TICKETKORPUS, ticketkorpus);
        m.put(NAME_GEN_POSITIV, genPositiv);
        return Map.copyOf(m);
    }

    /**
     * Zusaetzliche Funde je Menge ohne Profil (T-3: 47, 95, 8931 nur {@code name-anrede}; T-4 mit
     * {@code name-rolle}: 96 = 47 + 49, 192 = 95 + 97, 11178 = 8931 + 2247; T-5 mit {@code name-von},
     * {@code name-signatur}, {@code name-gruss}: 185 = 96 + 16 + 55 + 18, 455 = 192 + 52 + 152 + 59, 20000 = 11178 +
     * 2201 + 4459 + 2162). Die Bestandsmengen aendern sich in T-5 nicht: keine der drei neuen Quellen trifft dort.
     */
    static final Map<String, Integer> ZUSAETZLICH_OHNE = zahlen(185, 455, 100_000);
    /**
     * Zusaetzliche Funde je Menge mit Profil A (T-3: 47, 95, 8931; T-4: 96, 192, 11178; T-5: wie ohne Profil; T-6:
     * Positiv-Generator mit allen 100 000 Texten statt der ersten 20 000: je Text genau ein Fund).
     */
    static final Map<String, Integer> ZUSAETZLICH_A = zahlen(185, 455, 100_000);
    /** Zusaetzliche Funde je Menge mit Profil B (T-3: 47, 95, 8931; T-4: 96, 192, 11178; T-5/T-6: wie Profil A). */
    static final Map<String, Integer> ZUSAETZLICH_B = zahlen(185, 455, 100_000);
    /**
     * Zusaetzliche Funde je Menge mit eigenen Begriffen ohne Profil (T-3: 27, 92, 8822; T-4: 74, 187, 11053; T-5: 162,
     * 450, 19808; T-6: Positiv-Generator mit 100 000 Texten: 99 053); der gemerkte Baustein-Nachname ist ein
     * Begriffs-Fund und verdraengt dort den NAME-Kandidaten.
     */
    static final Map<String, Integer> ZUSAETZLICH_BEGRIFFE = zahlen(162, 450, 99_053);
    /**
     * Zusaetzliche Funde je Menge mit Profil B und eigenen Begriffen (T-4: 74, 187, 11053; T-5: 162, 450, 19808; T-6
     * mit 100 000 Texten des Positiv-Generators: 99 053 wie ohne Profil B).
     */
    static final Map<String, Integer> ZUSAETZLICH_B_BEGRIFFE = zahlen(162, 450, 99_053);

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

    /**
     * Die erwartete Abdeckung der Kandidaten: alle Positionen, ausser den Teilen ausserhalb von alt, die keinen
     * einzigen Buchstaben enthalten (Reststuecke nur aus Leerzeichen, Komma, Initialpunkt entfallen, Plan 1.1). Ein
     * Teil ist ein maximaler Lauf von Positionen des Kandidaten, die alt nicht abdeckt; ein Kandidat ohne gemeinsame
     * Position mit alt bleibt ganz.
     */
    static BitSet kandidatenAbdeckung(String text, BitSet alt, List<Finding> kandidaten) {
        BitSet bits = new BitSet();
        for (Finding f : kandidaten) {
            int pos = f.start();
            while (pos < f.end()) {
                if (alt.get(pos)) {
                    bits.set(pos);
                    pos++;
                    continue;
                }
                int von = pos;
                boolean buchstabe = false;
                while (pos < f.end() && !alt.get(pos)) {
                    buchstabe |= Character.isLetter(text.codePointAt(pos));
                    pos++;
                }
                if (buchstabe || (von == f.start() && pos == f.end())) {
                    bits.set(von, pos);
                }
            }
        }
        return bits;
    }

    /**
     * {@code true}, wenn in der Zeile des Fundes ein Ausloeser aus D-4 bis D-7 vor dem Fund steht (Regel 5); bei der
     * Quelle {@code name-signatur} genuegt einer in den zwei Zeilen davor.
     */
    static boolean zeileHatAusloeser(String text, Finding f) {
        int von = f.start();
        int zeilen = "name-signatur".equals(f.source()) ? 3 : 1;
        while (von > 0 && zeilen > 0) {
            while (von > 0 && !NamenWaechterTest.zeilenumbruch(text.charAt(von - 1))) {
                von--;
            }
            zeilen--;
            if (zeilen > 0 && von > 0) {
                von--;
                if (von > 0 && text.charAt(von) == '\n' && text.charAt(von - 1) == '\r') {
                    von--;
                }
            }
        }
        for (NamenWaechterTest.Stelle s : NamenWaechterTest.ausloeserIn(text)) {
            if (s.start() >= von && s.start() < f.start()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Vergleicht alt und neu auf den Texten einer Menge; {@code kandidaten} liefert die Kandidaten des neuen
     * Erkenners dieses Features, {@code aktiv} die Quellen mit dem Status AKTIV.
     */
    static Messung vergleiche(String menge, List<String> texte, Function<String, List<Finding>> alt,
            Function<String, List<Finding>> neu, Function<String, List<Finding>> kandidaten, Set<String> aktiv) {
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
            for (Finding f : a) {
                if (!n.contains(f)) {
                    verstoesse.add(ort + "Fund von alt fehlt oder ist veraendert " + bereich(f));
                }
            }
            for (Finding g : n) {
                if (a.contains(g)) {
                    continue;
                }
                if (NameStand.istNameFund(g)) {
                    zusaetzlich++;
                    zusatz.add(ort + bereich(g));
                    pruefeNamenFund(ort, text, g, a, aktiv, verstoesse);
                } else {
                    String art = Finding.SOURCE_MERGED.equals(g.source()) ? "zusammengelegter Fund"
                            : "weiterer Fund ohne Quelle dieses Features";
                    verstoesse.add(ort + art + " " + bereich(g));
                }
            }
            BitSet soll = abdeckung(a);
            soll.or(kandidatenAbdeckung(text, abdeckung(a), kandidaten.apply(text)));
            if (!soll.equals(abdeckung(n))) {
                verstoesse.add(ort + "Abdeckung neu ist nicht alt plus Kandidaten");
            }
        }
        return new Messung(menge, texte.size(), funde, zusaetzlich, verstoesse, zusatz);
    }

    private static void pruefeNamenFund(String ort, String text, Finding g, List<Finding> a, Set<String> aktiv,
            List<String> verstoesse) {
        if (!NAME.equals(g.type())) {
            verstoesse.add(ort + "Typ passt nicht zur Quelle " + bereich(g));
        }
        if (!aktiv.contains(g.source())) {
            verstoesse.add(ort + "Quelle ist nicht freigeschaltet " + bereich(g));
        }
        for (Finding f : a) {
            if (ueberlappt(f, g)) {
                verstoesse.add(ort + "weiterer Fund ueberlappt Fund von alt " + bereich(g));
                break;
            }
        }
        if (!zeileHatAusloeser(text, g)) {
            verstoesse.add(ort + "weiterer Fund in einer Zeile ohne Ausloeser " + bereich(g));
        }
    }

    // ------------------------------------------------------------------ Mengen

    /**
     * Die Kandidaten des neuen Erkenners dieses Features ({@code new NameRecognizer().detect(text)}, ab T-3; Stand
     * T-1: keine). Die Abdeckungspruefung verlangt: Abdeckung neu = Abdeckung alt vereinigt mit diesen Kandidaten.
     */
    static final Function<String, List<Finding>> KANDIDATEN = new NameRecognizer()::detect;

    private static Recognizer erkenner(String datei) {
        return ProfilLeser.lesen(ProfilPruefstand.bytes(datei), "ab".repeat(32)).erkenner();
    }

    /** Die eigenen Begriffe der Messung: ein Fachwort des Tickets und ein Baustein-Nachname (Typ PROGRAMM). */
    private static Recognizer begriffe() {
        return EigeneBegriffe.leer().mitBegriff("ArvisPro", "PROGRAMM", "Programm")
                .mitBegriff(SynthetischeNamen.BEISPIELMANN, "PROGRAMM", "Programm").erkenner().orElseThrow();
    }

    /** Eine Variante des Scans: alt, neu und die erwarteten Zahlen der Zusatzfunde je Menge. */
    record Variante(String name, Function<String, List<Finding>> alt, Function<String, List<Finding>> neu,
            Map<String, Integer> zahlen) {
    }

    private static Variante ohneProfil() {
        return new Variante("ohne Profil", TextScannerStandName.ALT::scan, TextScanner.standard()::scan,
                ZUSAETZLICH_OHNE);
    }

    private static Variante mitProfil(String datei, Map<String, Integer> zahlen) {
        Recognizer profil = erkenner(datei);
        return new Variante(datei, NameStand.altMitProfil(profil),
                new ProfilScanner(TextScanner.standard(), profil)::scan, zahlen);
    }

    private static Variante mitBegriffen(String profilDatei, Map<String, Integer> zahlen) {
        Recognizer begriffe = begriffe();
        Recognizer profil = profilDatei == null ? null : erkenner(profilDatei);
        Recognizer fuerScanner = profil == null ? text -> List.of() : profil;
        return new Variante("Begriffe" + (profilDatei == null ? "" : " und " + profilDatei),
                NameStand.altMitProfilUndBegriffen(profil, begriffe),
                new ProfilScanner(TextScanner.standard(), fuerScanner, begriffe)::scan, zahlen);
    }

    static final String SERVER_NEGATIVKORPUS = "server-negativkorpus";
    static final String SERVER_POSITIVKORPUS = "server-positivkorpus";
    static final String SERVER_GRENZFAELLE = "server-grenzfaelle";
    static final String SERVER_GEN_NEGATIV = "server-gen-negativ";
    static final String SERVER_GEN_FQDN = "server-gen-fqdn";
    static final String SERVER_GEN_VERBINDUNG = "server-gen-verbindung";
    static final String SERVER_GEN_IPV6 = "server-gen-ipv6";
    static final String SERVER_GEN_VERLETZEND = "server-gen-verletzend";

    static final String TELEFON_NEGATIVKORPUS = "telefon-negativkorpus";
    static final String TELEFON_POSITIVKORPUS = "telefon-positivkorpus";
    static final String TELEFON_GRENZFAELLE = "telefon-grenzfaelle";
    static final String TELEFON_GEN_NEGATIV_WORT = "telefon-gen-negativ-wort";
    static final String TELEFON_GEN_NEGATIV_KONTEXT = "telefon-gen-negativ-kontext";
    static final String TELEFON_GEN_POSITIV_KONTEXT = "telefon-gen-positiv-kontext";
    static final String TELEFON_GEN_POSITIV_LANDESVORWAHL = "telefon-gen-positiv-landesvorwahl";
    static final String TELEFON_GEN_POSITIV_DURCHWAHL = "telefon-gen-positiv-durchwahl";

    static final String NAME_NEGATIVKORPUS = "name-negativkorpus";
    static final String NAME_GRENZFAELLE = "name-grenzfaelle";
    static final String NAME_POSITIVKORPUS = "name-positivkorpus";
    static final String NAME_TICKETKORPUS = "name-ticketkorpus";
    static final String NAME_GEN_NEGATIV_WORT = "name-gen-negativ-wort";
    static final String NAME_GEN_NEGATIV_VERLETZT = "name-gen-negativ-verletzt";
    static final String NAME_GEN_POSITIV = "name-gen-positiv";

    private static List<String> ersteTexte(List<String> texte) {
        assertTrue(texte.size() >= GENERATOR_TEXTE, "Generator liefert zu wenige Texte");
        return texte.subList(0, GENERATOR_TEXTE);
    }

    private static List<String> serverTextwerte(List<ServerPositivGenerator.Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (ServerPositivGenerator.Text t : texte) {
            liste.add(t.text());
        }
        return ersteTexte(liste);
    }

    private static List<String> telefonPositiv(TelefonPositivGenerator.Lauf lauf) {
        return ersteTexte(lauf.texte().stream().map(TelefonPositivGenerator.Text::text).toList());
    }

    /** Die Mengen der Vorgaenger ausser den 22 versiegelten: Name auf Texte (je Aufruf neu erzeugt). */
    private static Map<String, Supplier<List<String>>> weitereMengen() {
        Map<String, Supplier<List<String>>> m = new LinkedHashMap<>();
        m.put(SERVER_NEGATIVKORPUS, ServerPruefstand::negativSaetze);
        m.put(SERVER_POSITIVKORPUS,
                () -> ServerPositivKorpus.faelle().stream().map(ServerPositivKorpus.Fall::text).toList());
        m.put(SERVER_GRENZFAELLE, ServerPruefstand::grenzfaelle);
        m.put(SERVER_GEN_NEGATIV, () -> ersteTexte(ServerNegativGenerator.lauf().texte()));
        m.put(SERVER_GEN_FQDN, () -> serverTextwerte(ServerPositivGenerator.fqdn().texte()));
        m.put(SERVER_GEN_VERBINDUNG, () -> serverTextwerte(ServerPositivGenerator.oracleOdbc().texte()));
        m.put(SERVER_GEN_IPV6, () -> serverTextwerte(ServerPositivGenerator.ipv6().texte()));
        m.put(SERVER_GEN_VERLETZEND, () -> serverTextwerte(ServerPositivGenerator.verletzend().texte()));
        m.put(TELEFON_NEGATIVKORPUS, TelefonPruefstand::negativSaetze);
        m.put(TELEFON_POSITIVKORPUS,
                () -> TelefonPositivKorpus.faelle().stream().map(TelefonPositivKorpus.Fall::text).toList());
        m.put(TELEFON_GRENZFAELLE, TelefonPruefstand::grenzfaelle);
        m.put(TELEFON_GEN_NEGATIV_WORT, () -> ersteTexte(TelefonNegativGenerator.wortlauf(
                TelefonNegativGenerator.SEED_WORT, GENERATOR_TEXTE).texte()));
        m.put(TELEFON_GEN_NEGATIV_KONTEXT, () -> ersteTexte(TelefonNegativGenerator.kontextlauf(
                TelefonNegativGenerator.SEED_KONTEXT, GENERATOR_TEXTE).texte()));
        m.put(TELEFON_GEN_POSITIV_KONTEXT, () -> telefonPositiv(TelefonPositivGenerator.kontext(
                TelefonPositivGenerator.SEED_KONTEXT, GENERATOR_TEXTE)));
        m.put(TELEFON_GEN_POSITIV_LANDESVORWAHL, () -> telefonPositiv(TelefonPositivGenerator.landesvorwahl(
                TelefonPositivGenerator.SEED_LANDESVORWAHL, GENERATOR_TEXTE)));
        m.put(TELEFON_GEN_POSITIV_DURCHWAHL, () -> telefonPositiv(TelefonPositivGenerator.durchwahl(
                TelefonPositivGenerator.SEED_DURCHWAHL, GENERATOR_TEXTE)));
        // Korpora und Generatoren dieses Features (ohne den Hold-out, der bis T-5 gesperrt ist)
        m.put(NAME_NEGATIVKORPUS, NamePruefstand::negativSaetze);
        m.put(NAME_GRENZFAELLE, NamePruefstand::grenzfaelle);
        m.put(NAME_POSITIVKORPUS, () -> NamePositivKorpus.faelle().stream().map(NamePositivKorpus.Fall::text)
                .toList());
        m.put(NAME_TICKETKORPUS, () -> NamePruefstand.tickets().stream().map(NamePruefstand.Ticket::text).toList());
        m.put(NAME_GEN_NEGATIV_WORT, () -> ersteTexte(NameNegativGenerator.wortlauf().texte()));
        m.put(NAME_GEN_NEGATIV_VERLETZT, () -> ersteTexte(NameNegativGenerator.verletztlauf().texte()));
        m.put(NAME_GEN_POSITIV, () -> ersteTexte(NamePositivGenerator.lauf().texte().stream()
                .map(NamePositivGenerator.Text::text).toList()));
        return m;
    }

    private static void pruefe(Messung m, Map<String, Integer> zahlen) {
        assertEquals(List.of(), m.verstoesse(), m.menge() + ": Verstoesse");
        assertEquals(zahlen.getOrDefault(m.menge(), 0), m.zusaetzlich(), m.menge() + ": zusaetzliche Funde, Liste: "
                + m.zusatzFunde().subList(0, Math.min(300, m.zusatzFunde().size())));
    }

    /**
     * Misst alle Mengen (die 22 versiegelten und die weiteren) mit einer Variante, schreibt den Bericht der
     * Zusatzfunde (Menge, Index, Bereich, Quelle; kein Text) nach {@code target} und prueft dann jede Menge.
     */
    private static void pruefeAlleMengen(Variante v) {
        List<Messung> messungen = new ArrayList<>();
        for (String name : ProfilStandSiegelTest.NAMEN) {
            messungen.add(vergleiche(name, ProfilStandSiegelTest.texte(name), v.alt(), v.neu(), KANDIDATEN, AKTIV));
        }
        for (Map.Entry<String, Supplier<List<String>>> e : weitereMengen().entrySet()) {
            messungen.add(vergleiche(e.getKey(), e.getValue().get(), v.alt(), v.neu(), KANDIDATEN, AKTIV));
        }
        schreibeBericht(v.name(), messungen);
        for (Messung m : messungen) {
            pruefe(m, v.zahlen());
        }
    }

    /**
     * Schreibt je Variante {@code target/name-zusatzfunde-<variante>.txt}: je Menge die Zahl der Zusatzfunde und
     * jeden Zusatzfund mit Menge, Index, Bereich und Quelle (nie ein Text; Plan 7.2).
     */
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
            Path ziel = Path.of("target", "name-zusatzfunde-" + variante.replace(' ', '-') + ".txt");
            Files.createDirectories(ziel.getParent());
            Files.writeString(ziel, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ Die Varianten (AK-14, AK-15)

    @Test
    void ohneProfil_alleMengen_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeAlleMengen(ohneProfil());
    }

    @Test
    void mitProfilA_alleMengen_keinVerstoss_zahlenExakt() {
        pruefeAlleMengen(mitProfil(PROFIL_A, ZUSAETZLICH_A));
    }

    @Test
    void mitProfilB_alleMengen_keinVerstoss_zahlenExakt() {
        pruefeAlleMengen(mitProfil(PROFIL_B, ZUSAETZLICH_B));
    }

    @Test
    void mitBegriffen_alleMengen_keinVerstoss_zahlenExakt() {
        pruefeAlleMengen(mitBegriffen(null, ZUSAETZLICH_BEGRIFFE));
    }

    @Test
    void mitProfilBUndBegriffen_alleMengen_keinVerstoss_zahlenExakt() {
        pruefeAlleMengen(mitBegriffen(PROFIL_B, ZUSAETZLICH_B_BEGRIFFE));
    }

    @Test
    void mengen_sindErfasst_zweiundzwanzigPlusDreiundzwanzig() {
        assertEquals(22, ProfilStandSiegelTest.NAMEN.size());
        assertEquals(23, weitereMengen().size());
        for (Map.Entry<String, Supplier<List<String>>> e : weitereMengen().entrySet()) {
            assertFalse(e.getValue().get().isEmpty(), e.getKey() + ": leer");
        }
    }

    // ------------------------------------------------------------------ Die Kopie ist der Scanner von heute

    /** {@code ALT} ohne die Funde der Server- und Telefon-Erkennung: die Scanfunktion, gegen die die Siegel gelten. */
    private static Function<String, List<Finding>> altOhneServerUndTelefonFunde() {
        return ServerStand.ohneServerFunde(TelefonStand.ohneTelefonFunde(TextScannerStandName.ALT::scan));
    }

    @Test
    void alt_alleZweiundzwanzigMengen_liefertDasSiegel_ohneServerUndTelefonFunde() {
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(altOhneServerUndTelefonFunde()));
    }

    @Test
    void alt_hatDieErkennerlisteVonStandard_dreizehnErkenner_gleichInReihenfolgeUndKlasse() {
        List<String> altKlassen = TextScannerStandName.ALT.recognizers().stream()
                .map(r -> r.getClass().getName()).toList();
        List<String> standardKlassen = TextScanner.standard().recognizers().stream()
                .map(r -> r.getClass().getName()).toList();
        // Umgestellt durch personennamen-erkennung T-3 (Regel Liste, Plan 6.4): Stand T-1 war "standard() hat genau
        // die Erkenner von ALT" (13); jetzt steht der NameRecognizer an Index 13 (Zahl 14), und standard() beginnt
        // mit den Erkennern von ALT.
        assertEquals(13, altKlassen.size());
        assertEquals(14, standardKlassen.size());
        assertEquals(altKlassen, standardKlassen.subList(0, 13));
        assertEquals(NameRecognizer.class.getName(), standardKlassen.get(13));
    }

    @Test
    void alt_istGleichStandard_aufAllenBestandsmengenUndKorpora_objektgleichInJederListe() {
        int geprueft = 0;
        for (String name : ProfilStandSiegelTest.NAMEN) {
            List<String> texte = ProfilStandSiegelTest.texte(name);
            if (texte.size() > 5000) {
                texte = texte.subList(0, 5000);
            }
            for (String text : texte) {
                // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): Stand T-1 verglich ALT objektgleich
                // mit standard(); jetzt wird ohne die Funde dieses Features verglichen (jede Menge, siehe die
                // Zusatzfunde je Menge in den Tests oben; NAME-Funde nur in Luecken).
                assertTrue(TextScannerStandName.ALT.scan(text).equals(
                        NameStand.ohneNamenFunde(TextScanner.standard().scan(text))),
                        name + ": ALT weicht von standard() ohne NAME-Funde ab");
                geprueft++;
            }
        }
        assertTrue(geprueft > 10_000, "geprueft: " + geprueft);
    }

    // ------------------------------------------------------------------ NameStand

    private static final FindingType IP = FindingType.IP;

    @Test
    void nameStand_filterEntferntNurDieFuenfQuellen_nichtProfilFundeVomTypName() {
        Finding anrede = new Finding(NAME, "abc", 0, 3, 0.9, "name-anrede");
        Finding rolle = new Finding(NAME, "abc", 4, 7, 0.85, "name-rolle");
        Finding von = new Finding(NAME, "abc", 8, 11, 0.8, "name-von");
        Finding signatur = new Finding(NAME, "abc", 12, 15, 0.8, "name-signatur");
        Finding gruss = new Finding(NAME, "abc", 16, 19, 0.75, "name-gruss");
        Finding profil = new Finding(NAME, "def", 20, 23, 0.8, "profil-wort");
        Finding ipv4 = new Finding(IP, "jkl", 24, 27, 0.85, "ipv4");
        List<Finding> alle = List.of(anrede, rolle, von, signatur, gruss, profil, ipv4);
        assertEquals(List.of(profil, ipv4), NameStand.ohneNamenFunde(alle));
        assertEquals(List.of(profil, ipv4), NameStand.ohneNamenFunde(text -> alle).apply("x"));
        for (String quelle : NameStand.QUELLEN) {
            assertTrue(NameStand.istNameFund(new Finding(NAME, "a", 0, 1, 0.9, quelle)), quelle);
        }
        assertEquals(5, NameStand.QUELLEN.size());
        assertEquals(List.of("name-anrede", "name-rolle", "name-von", "name-signatur", "name-gruss"),
                NameStand.QUELLEN);
        assertFalse(NameStand.istNameFund(profil));
    }

    @Test
    void nameStand_altMitProfil_legtDieProfilKandidatenInDieLueckenVonAlt() {
        String text = "Mail t.krueger" + SynthetischeServer.AT + "kv-beispiel.example und ArvisPro";
        List<Finding> alt = NameStand.altMitProfil(erkenner(PROFIL_A)).apply(text);
        List<Finding> ohne = TextScannerStandName.ALT.scan(text);
        assertEquals(ohne.size() + 1, alt.size());
        assertTrue(alt.containsAll(ohne));
    }

    @Test
    void nameStand_altMitProfilUndBegriffen_legtDieBegriffeHinterDasProfil() {
        String text = "Dienst ArvisPro und Herr " + SynthetischeNamen.BEISPIELMANN + " heute";
        List<Finding> ohneProfil = NameStand.altMitProfilUndBegriffen(null, begriffe()).apply(text);
        assertEquals(List.of("PROGRAMM[7,15)eigener-begriff", "PROGRAMM[25,37)eigener-begriff"),
                ohneProfil.stream().map(NameDifferenzTest::bereich).toList());
        List<Finding> mitProfil = NameStand.altMitProfilUndBegriffen(erkenner(PROFIL_B), begriffe()).apply(text);
        assertTrue(mitProfil.containsAll(TextScannerStandName.ALT.scan(text)));
        assertEquals(List.of(), vergleiche("Probe", List.of(text), NameStand.altMitProfilUndBegriffen(null,
                begriffe()), new ProfilScanner(TextScanner.standard(), t -> List.of(), begriffe())::scan, KANDIDATEN,
                AKTIV).verstoesse());
        assertThrows(NullPointerException.class, () -> NameStand.altMitProfilUndBegriffen(null, null));
        assertThrows(NullPointerException.class, () -> NameStand.altMitProfil(null));
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final String AT = SynthetischeServer.AT;
    private static final String B = SynthetischeNamen.BEISPIELMANN;

    private static final List<String> PROBE = List.of(
            "Bitte Herr hier zurueckrufen", "Bitte Folgendes hier erledigen",
            "Mail a" + AT + "kv-beispiel.example und ArvisPro hier");

    private static Function<String, List<Finding>> standard() {
        return TextScanner.standard()::scan;
    }

    private static Messung probe(Function<String, List<Finding>> neu, Function<String, List<Finding>> kandidaten,
            Set<String> aktiv) {
        return vergleiche("Probe", PROBE, standard(), neu, kandidaten, aktiv);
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
        return p < 0 ? List.of() : List.of(new Finding(NAME, "hier", p, p + 4, 0.9, "name-anrede"));
    }

    @Test
    void gegenprobe_unveraenderterScanner_keinVerstossKeinZusatz() {
        Messung m = probe(standard(), text -> List.of(), Set.of());
        assertEquals(List.of(), m.verstoesse());
        assertEquals(0, m.zusaetzlich());
    }

    @Test
    void gegenprobe_fundInEinerLueckeMitAusloeser_wirdGezaehlt_ohneAusloeser_istEinVerstoss() {
        Messung m = probe(mitFundBeiHier(NAME, "name-anrede"), NameDifferenzTest::nurDerFundBeiHier,
                Set.of("name-anrede"));
        assertEquals(3, m.zusaetzlich(), "hier steht in drei Texten");
        List<String> erwartet = new ArrayList<>();
        for (int i = 0; i < PROBE.size(); i++) {
            int p = PROBE.get(i).indexOf("hier");
            erwartet.add("Probe#" + i + ": NAME[" + p + "," + (p + 4) + ")name-anrede");
        }
        assertEquals(erwartet, m.zusatzFunde());
        assertEquals(2, m.verstoesse().size(), "Text 1 ohne Ausloeser, Text 2 ohne Ausloeser");
        assertTrue(m.verstoesse().get(0).startsWith("Probe#1: weiterer Fund in einer Zeile ohne Ausloeser"));
        assertTrue(m.verstoesse().get(1).startsWith("Probe#2: weiterer Fund in einer Zeile ohne Ausloeser"));
    }

    @Test
    void gegenprobe_quelleNichtFreigeschaltet_wirdGemeldet() {
        Messung m = vergleiche("Probe", List.of(PROBE.get(0)), standard(), mitFundBeiHier(NAME, "name-anrede"),
                NameDifferenzTest::nurDerFundBeiHier, Set.of("name-rolle"));
        assertEquals(1, m.zusaetzlich());
        assertEquals(1, m.verstoesse().size());
        assertTrue(m.verstoesse().get(0).contains("nicht freigeschaltet"));
        assertEquals(List.of(), vergleiche("Probe", List.of(PROBE.get(0)), standard(),
                mitFundBeiHier(NAME, "name-anrede"), NameDifferenzTest::nurDerFundBeiHier,
                Set.of("name-anrede")).verstoesse());
    }

    @Test
    void gegenprobe_ausloeserInDerZeile_unterschiedlicheFormen() {
        Finding f = new Finding(NAME, "hier", 0, 4, 0.9, "name-gruss");
        assertTrue(zeileHatAusloeser("Hallo hier,", fundAn("Hallo hier,", "hier", "name-gruss")));
        assertTrue(zeileHatAusloeser("Melder: hier", fundAn("Melder: hier", "hier", "name-rolle")));
        assertTrue(zeileHatAusloeser("a\nHerr hier", fundAn("a\nHerr hier", "hier", "name-anrede")));
        assertFalse(zeileHatAusloeser("Herr x\nhier", fundAn("Herr x\nhier", "hier", "name-anrede")),
                "der Ausloeser steht in der Zeile davor");
        assertFalse(zeileHatAusloeser("hier Herr", fundAn("hier Herr", "hier", "name-anrede")),
                "der Ausloeser steht hinter dem Fund");
        assertFalse(zeileHatAusloeser("hier", f), "kein Ausloeser");
    }

    private static Finding fundAn(String text, String wert, String quelle) {
        int p = text.indexOf(wert);
        return new Finding(NAME, wert, p, p + wert.length(), 0.8, quelle);
    }

    @Test
    void gegenprobe_signatur_ausloeserEineOderZweiZeilenDavorGenuegt_dreiZeilenNicht() {
        String gruesse = "Gr" + (char) 0xFC + (char) 0xDF + "e";
        String eins = "Viele " + gruesse + "\nhier";
        String zwei = "Viele " + gruesse + "\n\nhier";
        String drei = "Mfg\n\n\nhier";
        assertTrue(zeileHatAusloeser(eins, fundAn(eins, "hier", "name-signatur")));
        assertTrue(zeileHatAusloeser(zwei, fundAn(zwei, "hier", "name-signatur")));
        assertFalse(zeileHatAusloeser(drei, fundAn(drei, "hier", "name-signatur")), "drei Zeilen davor");
        assertFalse(zeileHatAusloeser("Mfg\nhier", fundAn("Mfg\nhier", "hier", "name-anrede")),
                "andere Quellen lesen nur die eigene Zeile");
    }

    @Test
    void gegenprobe_pruefeSchlaegtAn_beiFalscherZahlInDenTabellen() {
        Messung m = vergleiche("Probe", List.of(PROBE.get(0)), standard(), mitFundBeiHier(NAME, "name-anrede"),
                NameDifferenzTest::nurDerFundBeiHier, Set.of("name-anrede"));
        assertEquals(1, m.zusaetzlich());
        pruefe(m, Map.of("Probe", 1));
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of()), "zusaetzlich");
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 2)), "zusaetzlich zu hoch");
        Messung mitVerstoss = probe(text -> List.of(), text -> List.of(), Set.of());
        assertThrows(AssertionError.class, () -> pruefe(mitVerstoss, Map.of("Probe", 0)), "Verstoss");
    }

    @Test
    void gegenprobe_fundImBestand_wirdAlsVerstossGemeldet() {
        Messung m = probe(text -> {
            List<Finding> neu = new ArrayList<>(standard().apply(text));
            List<Finding> alt = standard().apply(text);
            if (!alt.isEmpty()) {
                Finding a = alt.get(0);
                neu.add(new Finding(NAME, text.substring(a.start(), a.start() + 2), a.start(), a.start() + 2, 0.9,
                        "name-anrede"));
            }
            return neu;
        }, text -> List.of(), Set.of("name-anrede"));
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("ueberlappt Fund von alt")), "Ueberlappung");
    }

    @Test
    void gegenprobe_fehlenderOderVeraenderterFundVonAlt_wirdGemeldet() {
        Messung fehlt = probe(text -> {
            List<Finding> a = standard().apply(text);
            return a.isEmpty() ? a : a.subList(1, a.size());
        }, text -> List.of(), Set.of());
        assertTrue(fehlt.verstoesse().stream().anyMatch(s -> s.contains("fehlt oder ist veraendert")));
        Messung typ = probe(text -> {
            List<Finding> neu = new ArrayList<>();
            for (Finding f : standard().apply(text)) {
                neu.add(new Finding(new FindingType("ANDERS"), f.originalValue(), f.start(), f.end(),
                        f.confidence(), f.source()));
            }
            return neu;
        }, text -> List.of(), Set.of());
        assertFalse(typ.verstoesse().isEmpty());
    }

    @Test
    void gegenprobe_profilFundOderBegriffsFundDarfNichtFehlen_dieNameStufeSteht_hinterBeiden() {
        // Ein Profil-Fund, der von einem NAME-Fund verdraengt wird, ist ein Verstoss (anders als bei Telefon, D-11).
        String text = "Herr " + B + " ruft an";
        Finding profil = new Finding(new FindingType("PROGRAMM"), B, 5, 5 + B.length(), 0.95, "profil-wort");
        Finding name = new Finding(NAME, B, 5, 5 + B.length(), 0.9, "name-anrede");
        Messung m = vergleiche("Probe", List.of(text), t -> List.of(profil), t -> List.of(name),
                t -> List.of(name), Set.of("name-anrede"));
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("fehlt oder ist veraendert")), "Profil-Fund");
        Messung ok = vergleiche("Probe", List.of(text), t -> List.of(profil), t -> List.of(profil),
                t -> List.of(name), Set.of("name-anrede"));
        assertEquals(List.of(), ok.verstoesse(), "ganz im Profil-Fund: der Kandidat entfaellt");
        assertEquals(0, ok.zusaetzlich());
    }

    @Test
    void gegenprobe_weitererFundOhneQuelleDesFeatures_oderMitFalschemTyp_oderZusammengelegt_wirdGemeldet() {
        Messung quelle = probe(mitFundBeiHier(NAME, "profil-wort"), NameDifferenzTest::nurDerFundBeiHier, Set.of());
        assertTrue(quelle.verstoesse().stream().anyMatch(s -> s.contains("ohne Quelle dieses Features")), "Quelle");
        Messung typ = probe(mitFundBeiHier(FindingType.IP, "name-anrede"), text -> List.of(),
                Set.of("name-anrede"));
        assertTrue(typ.verstoesse().stream().anyMatch(s -> s.contains("Typ passt nicht zur Quelle")), "Typ");
        Messung merged = probe(mitFundBeiHier(NAME, Finding.SOURCE_MERGED), NameDifferenzTest::nurDerFundBeiHier,
                Set.of());
        assertTrue(merged.verstoesse().stream().anyMatch(s -> s.contains("zusammengelegter Fund")), "zusammengelegt");
    }

    @Test
    void gegenprobe_abdeckungOhneKandidat_wirdGemeldet() {
        Messung m = probe(mitFundBeiHier(NAME, "name-anrede"), text -> List.of(), Set.of("name-anrede"));
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")), "Abdeckung");
    }

    @Test
    void gegenprobe_kandidatOhneFund_wirdAlsAbdeckungsverstossGemeldet() {
        Messung m = probe(standard(), NameDifferenzTest::nurDerFundBeiHier, Set.of("name-anrede"));
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")), "Schutz geht zurueck");
    }

    @Test
    void gegenprobe_reststueckOhneBuchstabe_darfFehlen_reststueckMitBuchstabe_nicht() {
        // Teile eines Kandidaten ausserhalb von alt ohne Buchstaben (Leerzeichen, Komma, Punkt) entfallen (Plan 1.1).
        String ohne = "A 12345 , . Z";
        Finding kv = new Finding(new FindingType("LANR"), "12345", 2, 7, 0.9, "lanr");
        Finding kandidatOhneBuchstabe = new Finding(NAME, ohne.substring(2, 12), 2, 12, 0.9, "name-anrede");
        Messung ok = vergleiche("Probe", List.of(ohne), t -> List.of(kv), t -> List.of(kv),
                t -> List.of(kandidatOhneBuchstabe), Set.of());
        assertEquals(List.of(), ok.verstoesse(), "ohne Buchstaben darf das Reststueck fehlen");
        String mit = "A 12345 Ab Z";
        Finding kv2 = new Finding(new FindingType("LANR"), "12345", 2, 7, 0.9, "lanr");
        Finding kandidatMitBuchstabe = new Finding(NAME, mit.substring(2, 10), 2, 10, 0.9, "name-anrede");
        Messung fehlt = vergleiche("Probe", List.of(mit), t -> List.of(kv2), t -> List.of(kv2),
                t -> List.of(kandidatMitBuchstabe), Set.of());
        assertTrue(fehlt.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")),
                "ein Reststueck mit Buchstaben darf nicht fehlen");
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        Messung m = probe(text -> List.of(), text -> List.of(), Set.of());
        assertFalse(m.verstoesse().isEmpty());
        for (String s : m.verstoesse()) {
            assertFalse(s.contains("kv-beispiel") || s.contains("ArvisPro") || s.contains("Folgendes"),
                    "Inhalt in der Meldung");
        }
        assertFalse(m.kurz().contains("ArvisPro"));
    }
}
