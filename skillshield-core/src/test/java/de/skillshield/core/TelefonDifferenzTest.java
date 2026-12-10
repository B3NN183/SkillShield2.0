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
import de.skillshield.core.recognizer.TextScannerStandTelefon;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Differenztest alt gegen neu fuer das Feature telefonnummern-erkennung (Plan Kapitel 7.2, T-1; Anforderung AK-19,
 * AK-20): Er vergleicht {@code TextScanner.standard()} (neu) mit der eingefrorenen Kopie
 * {@link TextScannerStandTelefon#ALT} (alt) auf den 22 versiegelten Mengen von {@link ProfilStandSiegelTest}, auf den
 * Korpora und den Generatoren des Features server-hosts-erkennung und mit Profil A und B den {@link ProfilScanner} mit
 * {@code standard()} gegen "alt mit Profil" ({@link TelefonStand#altMitProfil(Recognizer)}). Je Text gilt:
 * <ol>
 * <li>jeder Fund von alt steht feldgleich in der neuen Liste; ausgenommen ist nur ein Profil-Fund (Quelle
 * {@code profil-...}), der von einem neuen Fund dieses Features ueberlappt wird: ganz darin entfaellt er, teilweise
 * ueberlappt bleibt der Teil ausserhalb als Profil-Teilstueck; beides wird einzeln gezaehlt und gemeldet;</li>
 * <li>jeder weitere Fund hat den Typ {@code TELEFON} mit einer der drei Quellen aus {@link TelefonStand#QUELLEN} und
 * ueberlappt keinen Fund von alt, der auch neu im Ergebnis steht;</li>
 * <li>die Abdeckung der neuen Liste ist die von alt vereinigt mit den Positionen der Kandidaten des neuen Erkenners
 * (Schutzgarantie und nichts darueber hinaus);</li>
 * <li>kein weiterer Fund hat die Quelle {@code zusammengelegt};</li>
 * <li>jeder weitere Fund liegt in einer Zeile mit einem Kontextwort aus D-4 oder D-5 oder mit {@code +49} oder
 * {@code 0049} (unabhaengige Pruefung im Test, AK-19 letzter Satz; die Zeile genuegt, weil ein Reststueck, das die
 * Lueckenregel aus einer Nummer mit {@code +49} schneidet, nicht selbst mit {@code +49} beginnt).</li>
 * </ol>
 * Stand T-1: {@code standard()} ist gleich {@code ALT}; die Tabellen {@link #ZUSAETZLICH_OHNE},
 * {@link #ZUSAETZLICH_A}, {@link #ZUSAETZLICH_B}, {@link #ENTFALLEN_A} und {@link #ENTFALLEN_B} halten die Zahl der
 * zusaetzlichen und der entfallenen Profil-Funde je Menge exakt fest; alle sind 0. Stand T-3: der
 * {@code TelefonRecognizer} ist eingebaut; die Tabellen tragen die gemessenen Zahlen (nur Quelle
 * {@code telefon-landesvorwahl}), die Kandidaten kommen von {@code new TelefonRecognizer()}, und die ersten
 * {@link #GENERATOR_TEXTE} Texte der fuenf Telefon-Generatoren laufen mit. Stand T-4: Kontextwort und Durchwahl sind
 * eingebaut; {@link #ZUSAETZLICH_T4} und {@link #ZUSAETZLICH_TELEFON_MENGEN_T4} tragen die gemessenen Zahlen, und
 * {@link #messbericht_schreibtDieZahlenJeMenge_keinVerstoss()} schreibt den Rohbericht nach {@link #BERICHT}.
 * Spaetere Tasks tragen ihre
 * gemessenen Zahlen ein (jeder Fund in einer Bestandsmenge steht im Bericht einzeln) und liefern die Kandidaten des
 * neuen Erkenners ueber {@link #KANDIDATEN}; ab T-2 kommen der Negativ- und der Positivkorpus des Features dazu, ab
 * T-3 die ersten 20 000 Texte jedes Generators. Der Test hat den Server-Prueffstand als Vorbild; dessen Korpora und
 * Generatoren laufen hier mit (Generatoren mit den ersten {@link #GENERATOR_TEXTE} Texten). Ausserdem liefert
 * {@code ALT} ohne die Funde der Server-Erkennung alle 22 Siegel von {@link ProfilStandSiegelTest} (die Siegel
 * stammen aus der Zeit vor jenem Feature; die Zahl der Server-Funde in {@code ALT} steht in
 * {@code SERVER_FUNDE_IN_ALT}): Das belegt, dass die Kopie genau der Scanner von heute ist. Meldungen nennen nur
 * Menge, Textindex, Bereich, Typ und Quelle, nie Text oder Wert. Die Gegenproben belegen, dass der Vergleich
 * anschlaegt.
 */
class TelefonDifferenzTest {

    private static final FindingType TELEFON = new FindingType("TELEFON");

    static final String PROFIL_A = "profil-a.txt";
    static final String PROFIL_B = "profil-b.txt";

    /**
     * Zusaetzliche Funde je Menge, Stand T-3 (Umgestellt durch telefonnummern-erkennung T-3, gemessen: alle Funde
     * mit der Quelle {@code telefon-landesvorwahl}, in jeder Menge ohne und mit Profil A und B gleich). Es sind
     * Ziffernfolgen, die zufaellig mit {@code 0049} beginnen (die synthetischen KV-Nummern der Zufallsmengen beginnen
     * mit {@code 00}), und Reststuecke solcher Folgen neben einem Bestandsfund. Stand T-1 war: alle 0.
     * Nachgezogen durch die Hauptsitzung zu T-3 (D-6: {@code 0049} braucht einen Trenner; Reststuecke ohne Ziffer
     * entfallen): zuerst gemessen Teil 1b 2, 1c 5, 1d 9, 1e 13, 1g 4, Generatoren 36, Teil 1i 31, Mischmenge 6; jetzt
     * nur noch ein Fund in "Generatoren" (siehe {@code docs/features/telefonnummern-erkennung/
     * messung-t3-zusatzfunde.txt}).
     */
    static final Map<String, Integer> ZUSAETZLICH_T3 = Map.of("Generatoren", 1);

    /**
     * Zusaetzliche Funde je Menge, Stand T-4 (Umgestellt durch telefonnummern-erkennung T-4, gemessen, ohne und mit
     * Profil A und B gleich; siehe {@code docs/features/telefonnummern-erkennung/messung-t4-zusatzfunde.txt}): zu dem
     * einen Fund von T-3 ({@code Generatoren}, Quelle {@code telefon-landesvorwahl}) kommen zwoelf Funde mit der
     * Quelle {@code telefon-kontext} hinter {@code Tel.}, {@code Tel.:} oder {@code Rueckruf unter} und mindestens
     * sechs Ziffern: {@code Teil 1h} 8, {@code Korpus} 2, {@code BSNR-Korpus} 1 und das {@code Referenz-Ticket} 1
     * (Rufnummer {@code [114,127)}, AK-37). Jeder Fund liegt in einer Zeile mit Kontextwort (Regel 5).
     */
    static final Map<String, Integer> ZUSAETZLICH_T4 = Map.of("Teil 1h", 8, "Korpus", 2, "Generatoren", 1,
            "BSNR-Korpus", 1, ProfilStandSiegelTest.REFERENZ_TICKET, 1);

    /** Zusaetzliche Funde je Menge ohne Profil. */
    static final Map<String, Integer> ZUSAETZLICH_OHNE = tabelle(ZUSAETZLICH_T4);
    /** Zusaetzliche Funde je Menge mit Profil A (Stand T-4 wie ohne Profil). */
    static final Map<String, Integer> ZUSAETZLICH_A = tabelle(ZUSAETZLICH_T4);
    /** Zusaetzliche Funde je Menge mit Profil B (Stand T-4 wie ohne Profil). */
    static final Map<String, Integer> ZUSAETZLICH_B = tabelle(ZUSAETZLICH_T4);
    /** Entfallene Profil-Funde je Menge mit Profil A; Stand T-4: alle 0. */
    static final Map<String, Integer> ENTFALLEN_A = tabelle(Map.of());
    /** Entfallene Profil-Funde je Menge mit Profil B; Stand T-4: alle 0. */
    static final Map<String, Integer> ENTFALLEN_B = tabelle(Map.of());

    /** Alle 22 Mengen in der Reihenfolge von {@code ProfilStandSiegelTest.NAMEN}: 0, ausser den genannten. */
    private static Map<String, Integer> tabelle(Map<String, Integer> abweichend) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String name : ProfilStandSiegelTest.NAMEN) {
            m.put(name, abweichend.getOrDefault(name, 0));
        }
        return m;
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

    /**
     * Die erwartete Abdeckung der Kandidaten: alle Positionen, ausser den Teilen ausserhalb von alt, die keine
     * einzige ASCII-Ziffer enthalten (Ausnahme der Hauptsitzung zu telefonnummern-erkennung T-3: Reststuecke ohne
     * Ziffer entfallen). Ein Teil ist ein maximaler Lauf von Positionen des Kandidaten, die alt nicht abdeckt.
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
                boolean ziffer = false;
                while (pos < f.end() && !alt.get(pos)) {
                    ziffer |= text.charAt(pos) >= '0' && text.charAt(pos) <= '9';
                    pos++;
                }
                if (ziffer || (von == f.start() && pos == f.end())) {
                    bits.set(von, pos);
                }
            }
        }
        return bits;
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

    /** Die Kontextwoerter aus D-4 und D-5 (kleingeschrieben), unabhaengig vom Produkt als Liste im Test. */
    private static final List<String> KONTEXTWOERTER = List.of("tel", "telefon", "rufnummer", "rufnr.", "fax",
            "telefax", "mobil", "handy", "r" + (char) 0xFC + "ckruf", "erreichbar unter", "phone", "mobile",
            "durchwahl", "nebenstelle");

    private static final List<String> LANDESVORWAHLEN = List.of("+" + "49", "00" + "49");

    /**
     * {@code true}, wenn die Zeile des Fundes ein Kontextwort aus D-4/D-5 (kleingeschrieben verglichen, am Wortanfang,
     * ohne Pruefung des Wortendes) oder {@code +49}/{@code 0049} enthaelt (Regel 5).
     */
    static boolean zeileHatKontextOderLandesvorwahl(String text, Finding f) {
        int von = f.start();
        while (von > 0 && !zeilenende(text.charAt(von - 1))) {
            von--;
        }
        int bis = f.start();
        while (bis < text.length() && !zeilenende(text.charAt(bis))) {
            bis++;
        }
        String zeile = text.substring(von, bis);
        String klein = zeile.toLowerCase(Locale.ROOT);
        for (String wort : KONTEXTWOERTER) {
            for (int p = klein.indexOf(wort); p >= 0; p = klein.indexOf(wort, p + 1)) {
                if (p == 0 || !(Character.isLetterOrDigit(klein.charAt(p - 1)) || klein.charAt(p - 1) == '_')) {
                    return true;
                }
            }
        }
        // +49/0049 muss vor oder an der Startposition des Fundes stehen (hoechstens bis zu deren Ende)
        for (String vorwahl : LANDESVORWAHLEN) {
            int p = zeile.indexOf(vorwahl);
            if (p >= 0 && p <= f.start() - von) {
                return true;
            }
        }
        return false;
    }

    private static boolean zeilenende(char c) {
        return c == '\n' || c == '\r' || c == (char) 0x85 || c == (char) 0x2028 || c == (char) 0x2029;
    }

    /**
     * Vergleicht alt und neu auf den Texten einer Menge; {@code kandidaten} liefert die Kandidaten des neuen
     * Erkenners dieses Features (Stand T-1: keine).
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
            BitSet telefonAbdeckung = abdeckung(n.stream().filter(TelefonStand::istTelefonFund).toList());
            BitSet ersetzt = new BitSet();
            for (Finding f : a) {
                if (n.contains(f)) {
                    continue;
                }
                BitSet rest = abdeckung(List.of(f));
                BitSet ganz = (BitSet) rest.clone();
                rest.andNot(telefonAbdeckung);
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
                if (TelefonStand.istTelefonFund(g)) {
                    zusaetzlich++;
                    zusatz.add(ort + bereich(g));
                    pruefeTelefonFund(ort, text, g, a, n, verstoesse);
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
            // Zugeschnitten wird an alt ohne Profil-Funde (die Telefon-Stufe kennt kein Profil)
            soll.or(kandidatenAbdeckung(text, abdeckung(a.stream().filter(f -> !istProfilFund(f)).toList()),
                    kandidaten.apply(text)));
            if (!soll.equals(abdeckung(n))) {
                verstoesse.add(ort + "Abdeckung neu ist nicht alt plus Kandidaten");
            }
        }
        return new Messung(menge, texte.size(), funde, zusaetzlich, entfallen, teilstuecke, verstoesse, zusatz,
                entfallene);
    }

    private static void pruefeTelefonFund(String ort, String text, Finding g, List<Finding> a, List<Finding> n,
            List<String> verstoesse) {
        if (!TELEFON.equals(g.type())) {
            verstoesse.add(ort + "Typ passt nicht zur Quelle " + bereich(g));
        }
        for (Finding f : a) {
            if (n.contains(f) && ueberlappt(f, g)) {
                verstoesse.add(ort + "weiterer Fund ueberlappt Fund von alt " + bereich(g));
                break;
            }
        }
        if (!zeileHatKontextOderLandesvorwahl(text, g)) {
            verstoesse.add(ort + "weiterer Fund in einer Zeile ohne Kontextwort und ohne Landesvorwahl "
                    + bereich(g));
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

    /**
     * Die Kandidaten des neuen Erkenners dieses Features. Stand T-1: keine (es gibt noch keinen). Die
     * Abdeckungspruefung verlangt: Abdeckung neu = Abdeckung alt vereinigt mit diesen Kandidaten. Ab T-3 liefert sie
     * {@code new TelefonRecognizer().detect(text)} (Umgestellt durch telefonnummern-erkennung T-3).
     */
    private static final Function<String, List<Finding>> KANDIDATEN = new TelefonRecognizer()::detect;

    /** Misst eine Menge ohne Profil und prueft Zahlen und Siegel von alt. */
    private static Messung messeOhneProfil(String name) {
        Messung m = vergleiche(name, texteDerMenge(name), TextScannerStandTelefon.ALT::scan,
                NameStand.standardOhneName()::scan, KANDIDATEN);
        pruefeZahlenGegenSiegel(name, m);
        return m;
    }

    /** Misst eine Menge mit einem Profil: {@code ProfilScanner(standard(), P)} gegen "alt mit Profil". */
    private static Messung messeMitProfil(String name, String profilDatei) {
        Recognizer profil = erkenner(profilDatei);
        ProfilScanner neu = new ProfilScanner(NameStand.standardOhneName(), profil);
        return vergleiche(name, texteDerMenge(name), TelefonStand.altMitProfil(profil), neu::scan, KANDIDATEN);
    }

    /**
     * Funde der sechs Quellen der Server-Erkennung, die {@code ALT} (anders als die Scanner, gegen die die 22 Siegel
     * entstanden sind) schon liefert: Positivkorpus 13, Referenz-Ticket 2, Mischmenge 11 929 (siehe
     * {@code ServerDifferenzTest}); in allen anderen Mengen 0.
     */
    private static final Map<String, Integer> SERVER_FUNDE_IN_ALT = Map.of(ProfilStandSiegelTest.POSITIVKORPUS, 13,
            ProfilStandSiegelTest.REFERENZ_TICKET, 2, ProfilStandSiegelTest.MISCHMENGE, 11929);

    private static void pruefeZahlenGegenSiegel(String name, Messung m) {
        String siegel = ProfilStandSiegelTest.SIEGEL.get(name);
        String ohneSiegel = siegel.substring(0, siegel.indexOf("|siegel="));
        int serverFunde = SERVER_FUNDE_IN_ALT.getOrDefault(name, 0);
        int siegelFunde = Integer.parseInt(ohneSiegel.substring(ohneSiegel.indexOf("|funde=") + 7));
        assertEquals(ohneSiegel.substring(0, ohneSiegel.indexOf("|funde=")) + "|funde=" + (siegelFunde + serverFunde),
                "texte=" + m.texte() + "|funde=" + m.funde(), name + ": Zahlen gegen das Siegel");
    }

    /** {@code ALT} ohne die Funde der Server-Erkennung: die Scanfunktion, gegen die die 22 Siegel gelten. */
    private static Function<String, List<Finding>> altOhneServerFunde() {
        return ServerStand.ohneServerFunde(TextScannerStandTelefon.ALT::scan);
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

    // ------------------------------------------------------------------ Ohne Profil (AK-19)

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

    // ------------------------------------------------------------------ Mit Profil A (AK-20)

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

    // ------------------------------------------------------------------ Mit Profil B (AK-20)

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

    @Test
    void zahlen_alleMengenSindErfasst() {
        for (Map<String, Integer> tabelle : List.of(ZUSAETZLICH_OHNE, ZUSAETZLICH_A, ZUSAETZLICH_B, ENTFALLEN_A,
                ENTFALLEN_B)) {
            assertEquals(22, tabelle.size());
            assertEquals(List.copyOf(ProfilStandSiegelTest.NAMEN), List.copyOf(tabelle.keySet()));
        }
    }

    // ------------------------------------------------------------------ Korpora und Generatoren der Server-Erkennung

    /**
     * Zahl der Texte je Generator im Differenztest. Bis T-4 waren es die ersten 20 000 je Generator (Server-Generatoren
     * ab T-1, Telefon-Generatoren ab T-3); Umgestellt durch telefonnummern-erkennung T-5 (Nachtrag zu T-1 Nr. 7): die
     * vollstaendigen 100 000 Texte je Generator, die Erwartungen der Telefon-Positivlaeufe folgen dieser Zahl.
     */
    static final int GENERATOR_TEXTE = 100_000;

    static final String SERVER_NEGATIVKORPUS = "server-negativkorpus";
    static final String SERVER_POSITIVKORPUS = "server-positivkorpus";
    static final String SERVER_GRENZFAELLE = "server-grenzfaelle";
    static final String SERVER_GEN_NEGATIV = "server-gen-negativ";
    static final String SERVER_GEN_FQDN = "server-gen-fqdn";
    static final String SERVER_GEN_VERBINDUNG = "server-gen-verbindung";
    static final String SERVER_GEN_IPV6 = "server-gen-ipv6";
    static final String SERVER_GEN_VERLETZEND = "server-gen-verletzend";

    private static final List<String> SERVER_MENGEN = List.of(SERVER_NEGATIVKORPUS, SERVER_POSITIVKORPUS,
            SERVER_GRENZFAELLE, SERVER_GEN_NEGATIV, SERVER_GEN_FQDN, SERVER_GEN_VERBINDUNG, SERVER_GEN_IPV6,
            SERVER_GEN_VERLETZEND);

    private static List<String> ersteTexte(List<String> texte) {
        assertTrue(texte.size() >= GENERATOR_TEXTE, "Generator liefert zu wenige Texte");
        return texte.subList(0, GENERATOR_TEXTE);
    }

    private static List<String> textwerte(List<ServerPositivGenerator.Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (ServerPositivGenerator.Text t : texte) {
            liste.add(t.text());
        }
        return liste;
    }

    private static List<String> serverTexte(String name) {
        switch (name) {
            case SERVER_NEGATIVKORPUS:
                return ServerPruefstand.negativSaetze();
            case SERVER_POSITIVKORPUS:
                return ServerPositivKorpus.faelle().stream().map(ServerPositivKorpus.Fall::text).toList();
            case SERVER_GRENZFAELLE:
                return ServerPruefstand.grenzfaelle();
            case SERVER_GEN_NEGATIV:
                return ersteTexte(ServerNegativGenerator.lauf().texte());
            case SERVER_GEN_FQDN:
                return ersteTexte(textwerte(ServerPositivGenerator.fqdn().texte()));
            case SERVER_GEN_VERBINDUNG:
                return ersteTexte(textwerte(ServerPositivGenerator.oracleOdbc().texte()));
            case SERVER_GEN_IPV6:
                return ersteTexte(textwerte(ServerPositivGenerator.ipv6().texte()));
            case SERVER_GEN_VERLETZEND:
                return ersteTexte(textwerte(ServerPositivGenerator.verletzend().texte()));
            default:
                throw new IllegalArgumentException("unbekannte Menge");
        }
    }

    private static void pruefeServerMengen(Recognizer profil) {
        for (String name : SERVER_MENGEN) {
            List<String> texte = serverTexte(name);
            Messung m;
            if (profil == null) {
                m = vergleiche(name, texte, TextScannerStandTelefon.ALT::scan, NameStand.standardOhneName()::scan,
                        KANDIDATEN);
            } else {
                m = vergleiche(name, texte, TelefonStand.altMitProfil(profil),
                        new ProfilScanner(NameStand.standardOhneName(), profil)::scan, KANDIDATEN);
            }
            assertEquals(List.of(), m.verstoesse(), name + ": Verstoesse");
            assertEquals(0, m.zusaetzlich(), name + ": zusaetzliche Funde (Stand T-1), Liste: "
                    + m.zusatzFunde().subList(0, Math.min(300, m.zusatzFunde().size())));
            assertEquals(0, m.entfallen(), name + ": entfallene Profil-Funde (Stand T-1)");
            assertEquals(0, m.teilstuecke(), name + ": Teilstuecke (Stand T-1)");
        }
    }

    @Test
    void serverMengen_ohneProfil_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeServerMengen(null);
    }

    @Test
    void serverMengen_mitProfilA_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeServerMengen(erkenner(PROFIL_A));
    }

    @Test
    void serverMengen_mitProfilB_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeServerMengen(erkenner(PROFIL_B));
    }

    @Test
    void serverMengen_sindErfasst_achtMengen() {
        assertEquals(8, SERVER_MENGEN.size());
        assertEquals(GENERATOR_TEXTE, serverTexte(SERVER_GEN_IPV6).size());
    }

    // ------------------------------------------------------------------ Korpora des Features (ab T-2)

    // Ergaenzt durch telefonnummern-erkennung T-2: der Negativ- und der Positivkorpus und die Laufzeit-Grenzfaelle
    // des Telefon-Pruefstands; die Generatoren folgen ab T-3 (ab T-5 mit allen 100 000 Texten, GENERATOR_TEXTE).

    static final String TELEFON_NEGATIVKORPUS = "telefon-negativkorpus";
    static final String TELEFON_POSITIVKORPUS = "telefon-positivkorpus";
    static final String TELEFON_GRENZFAELLE = "telefon-grenzfaelle";

    // Ergaenzt durch telefonnummern-erkennung T-3: die ersten GENERATOR_TEXTE Texte jedes Telefon-Generators
    // (zwei Negativ-Laeufe, drei Positiv-Laeufe; vollstaendig in T-5).
    static final String TELEFON_GEN_NEGATIV_WORT = "telefon-gen-negativ-wort";
    static final String TELEFON_GEN_NEGATIV_KONTEXT = "telefon-gen-negativ-kontext";
    static final String TELEFON_GEN_POSITIV_KONTEXT = "telefon-gen-positiv-kontext";
    static final String TELEFON_GEN_POSITIV_LANDESVORWAHL = "telefon-gen-positiv-landesvorwahl";
    static final String TELEFON_GEN_POSITIV_DURCHWAHL = "telefon-gen-positiv-durchwahl";

    private static final List<String> TELEFON_MENGEN = List.of(TELEFON_NEGATIVKORPUS, TELEFON_POSITIVKORPUS,
            TELEFON_GRENZFAELLE, TELEFON_GEN_NEGATIV_WORT, TELEFON_GEN_NEGATIV_KONTEXT, TELEFON_GEN_POSITIV_KONTEXT,
            TELEFON_GEN_POSITIV_LANDESVORWAHL, TELEFON_GEN_POSITIV_DURCHWAHL);

    private static List<String> positivTexte(TelefonPositivGenerator.Lauf lauf) {
        return ersteTexte(lauf.texte().stream().map(TelefonPositivGenerator.Text::text).toList());
    }

    private static List<String> telefonTexte(String name) {
        switch (name) {
            case TELEFON_NEGATIVKORPUS:
                return TelefonPruefstand.negativSaetze();
            case TELEFON_POSITIVKORPUS:
                return TelefonPositivKorpus.faelle().stream().map(TelefonPositivKorpus.Fall::text).toList();
            case TELEFON_GRENZFAELLE:
                return TelefonPruefstand.grenzfaelle();
            case TELEFON_GEN_NEGATIV_WORT:
                return ersteTexte(TelefonNegativGenerator.wortlauf(TelefonNegativGenerator.SEED_WORT,
                        GENERATOR_TEXTE).texte());
            case TELEFON_GEN_NEGATIV_KONTEXT:
                return ersteTexte(TelefonNegativGenerator.kontextlauf(TelefonNegativGenerator.SEED_KONTEXT,
                        GENERATOR_TEXTE).texte());
            case TELEFON_GEN_POSITIV_KONTEXT:
                return positivTexte(TelefonPositivGenerator.kontext(TelefonPositivGenerator.SEED_KONTEXT,
                        GENERATOR_TEXTE));
            case TELEFON_GEN_POSITIV_LANDESVORWAHL:
                return positivTexte(TelefonPositivGenerator.landesvorwahl(TelefonPositivGenerator.SEED_LANDESVORWAHL,
                        GENERATOR_TEXTE));
            case TELEFON_GEN_POSITIV_DURCHWAHL:
                return positivTexte(TelefonPositivGenerator.durchwahl(TelefonPositivGenerator.SEED_DURCHWAHL,
                        GENERATOR_TEXTE));
            default:
                throw new IllegalArgumentException("unbekannte Menge");
        }
    }

    /**
     * Zusaetzliche Funde der Telefon-Mengen, Stand T-3 (gemessen, ohne und mit Profil A und B gleich); jede nicht
     * genannte Menge hat 0. Der Positivkorpus und die beiden Positiv-Laeufe Kontext und Landesvorwahl enthalten
     * {@code +49} und {@code 0049} (der Landesvorwahl-Lauf in jedem Text genau einmal); Negativkorpus, Grenzfaelle,
     * beide Negativ-Laeufe und der Durchwahl-Lauf haben keinen Fund. Mit T-4 kommen die Funde der Kontextwoerter dazu.
     */
    static final Map<String, Integer> ZUSAETZLICH_TELEFON_MENGEN_T3 = Map.of(TELEFON_POSITIVKORPUS, 39,
            TELEFON_GEN_POSITIV_KONTEXT, 6614, TELEFON_GEN_POSITIV_LANDESVORWAHL, GENERATOR_TEXTE);

    /**
     * Zusaetzliche Funde der Telefon-Mengen, Stand T-4 (gemessen, ohne und mit Profil A und B gleich): der
     * Positivkorpus hat 164 Funde in 154 Faellen (keine Bestandsfunde in diesen Texten), je ein Fund in jedem der
     * {@link #GENERATOR_TEXTE} Texte der drei Positiv-Laeufe (T-5: 100 000); Negativkorpus, Grenzfaelle und die
     * beiden Negativ-Laeufe haben keinen.
     */
    static final Map<String, Integer> ZUSAETZLICH_TELEFON_MENGEN_T4 = Map.of(TELEFON_POSITIVKORPUS, 164,
            TELEFON_GEN_POSITIV_KONTEXT, GENERATOR_TEXTE, TELEFON_GEN_POSITIV_LANDESVORWAHL, GENERATOR_TEXTE,
            TELEFON_GEN_POSITIV_DURCHWAHL, GENERATOR_TEXTE);

    /** Die Quelle, die alle zusaetzlichen Funde einer Positiv-Menge haben (Positivkorpus: gemischt, nicht hier). */
    private static final Map<String, String> QUELLE_JE_POSITIVLAUF = Map.of(
            TELEFON_GEN_POSITIV_KONTEXT, TelefonRecognizer.QUELLE_KONTEXT,
            TELEFON_GEN_POSITIV_LANDESVORWAHL, TelefonRecognizer.QUELLE_LANDESVORWAHL,
            TELEFON_GEN_POSITIV_DURCHWAHL, TelefonRecognizer.QUELLE_DURCHWAHL);

    private static void pruefeTelefonMengen(Recognizer profil) {
        for (String name : TELEFON_MENGEN) {
            List<String> texte = telefonTexte(name);
            Messung m;
            if (profil == null) {
                m = vergleiche(name, texte, TextScannerStandTelefon.ALT::scan, NameStand.standardOhneName()::scan,
                        KANDIDATEN);
            } else {
                m = vergleiche(name, texte, TelefonStand.altMitProfil(profil),
                        new ProfilScanner(NameStand.standardOhneName(), profil)::scan, KANDIDATEN);
            }
            assertEquals(List.of(), m.verstoesse(), name + ": Verstoesse");
            // Umgestellt durch telefonnummern-erkennung T-4: alte Erwartung (Stand T-3) die Zahlen der Tabelle
            // ZUSAETZLICH_TELEFON_MENGEN_T3 (nur Quelle telefon-landesvorwahl); neue Erwartung die gemessenen Zahlen
            // der Tabelle ZUSAETZLICH_TELEFON_MENGEN_T4 mit den drei Quellen aus D-9
            assertEquals(ZUSAETZLICH_TELEFON_MENGEN_T4.getOrDefault(name, 0), m.zusaetzlich(),
                    name + ": zusaetzliche Funde (Stand T-4)");
            assertEquals(0, m.entfallen(), name + ": entfallene Profil-Funde (Stand T-4)");
            assertEquals(0, m.teilstuecke(), name + ": Teilstuecke (Stand T-4)");
            for (String zusatz : m.zusatzFunde().subList(0, Math.min(50, m.zusatzFunde().size()))) {
                String erwartet = QUELLE_JE_POSITIVLAUF.get(name);
                assertTrue(erwartet != null ? zusatz.endsWith(erwartet)
                                : TelefonStand.QUELLEN.stream().anyMatch(zusatz::endsWith),
                        name + ": zusaetzlicher Fund mit unerwarteter Quelle");
            }
        }
    }

    @Test
    void telefonMengen_ohneProfil_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeTelefonMengen(null);
    }

    @Test
    void telefonMengen_mitProfilA_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeTelefonMengen(erkenner(PROFIL_A));
    }

    @Test
    void telefonMengen_mitProfilB_keinVerstoss_keineZusaetzlichenFunde() {
        pruefeTelefonMengen(erkenner(PROFIL_B));
    }

    @Test
    void telefonMengen_sindErfasst_achtMengenMitTexten() {
        // Umgestellt durch telefonnummern-erkennung T-3: alte Erwartung drei Mengen; neue Erwartung acht (dazu die
        // ersten GENERATOR_TEXTE Texte der fuenf Generatoren)
        assertEquals(8, TELEFON_MENGEN.size());
        for (String name : TELEFON_MENGEN) {
            assertFalse(telefonTexte(name).isEmpty(), name + ": leer");
        }
        assertTrue(telefonTexte(TELEFON_NEGATIVKORPUS).size() >= 300);
        assertTrue(telefonTexte(TELEFON_POSITIVKORPUS).size() >= 60);
    }

    // ------------------------------------------------------------------ Messbericht (Ergaenzung durch T-4)

    /** Datei des Messberichts im Zielverzeichnis des Builds (nie im Benutzerordner). */
    static final String BERICHT = "target/telefon-messung-t4.txt";

    /**
     * Schreibt den Rohbericht der Messung "alt gegen neu" nach {@link #BERICHT}: je Menge ohne Profil und mit Profil A
     * und B die Zahlen, bei Mengen mit hoechstens 200 zusaetzlichen Funden jeden Fund einzeln (Menge, Textindex,
     * Bereich, Quelle); der Bericht enthaelt keinen Textinhalt. Dient dem Nachtrag in
     * {@code docs/features/telefonnummern-erkennung/messung-t4-zusatzfunde.txt}; der Test prueft nur, dass keine
     * Regel verletzt ist.
     */
    @Test
    void messbericht_schreibtDieZahlenJeMenge_keinVerstoss() throws java.io.IOException {
        List<String> alle = new ArrayList<>(bestandsmengen());
        alle.addAll(KORPORA);
        alle.addAll(GENERATOREN);
        alle.addAll(MISCHMENGE);
        StringBuilder sb = new StringBuilder("Messung T-4 (Rohbericht, ohne Textinhalt)\n");
        int verstoesse = 0;
        for (String variante : List.of("ohne", PROFIL_A, PROFIL_B)) {
            Recognizer profil = "ohne".equals(variante) ? null : erkenner(variante);
            sb.append("\n== Profil: ").append(variante).append(" ==\n");
            for (String name : alle) {
                verstoesse += berichte(sb, messe(name, texteDerMenge(name), profil));
            }
            for (String name : SERVER_MENGEN) {
                verstoesse += berichte(sb, messe(name, serverTexte(name), profil));
            }
            for (String name : TELEFON_MENGEN) {
                verstoesse += berichte(sb, messe(name, telefonTexte(name), profil));
            }
        }
        java.nio.file.Path datei = java.nio.file.Path.of(BERICHT);
        java.nio.file.Files.createDirectories(datei.getParent());
        java.nio.file.Files.writeString(datei, sb.toString(), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(0, verstoesse, "Verstoesse im Bericht, siehe " + BERICHT);
    }

    private static Messung messe(String name, List<String> texte, Recognizer profil) {
        if (profil == null) {
            return vergleiche(name, texte, TextScannerStandTelefon.ALT::scan, NameStand.standardOhneName()::scan,
                    KANDIDATEN);
        }
        return vergleiche(name, texte, TelefonStand.altMitProfil(profil),
                new ProfilScanner(NameStand.standardOhneName(), profil)::scan, KANDIDATEN);
    }

    /** Haengt die Zeilen einer Messung an den Bericht und liefert die Zahl der Verstoesse. */
    private static int berichte(StringBuilder sb, Messung m) {
        sb.append(m.kurz()).append("|verstoesse=").append(m.verstoesse().size()).append('\n');
        if (m.zusatzFunde().size() <= 200) {
            for (String z : m.zusatzFunde()) {
                sb.append("  ").append(z).append('\n');
            }
        }
        for (String e : m.entfalleneFunde()) {
            sb.append("  entfallen ").append(e).append('\n');
        }
        return m.verstoesse().size();
    }

    // ------------------------------------------------------------------ Die Kopie ist der Scanner von heute

    // ALT enthaelt seit dem Feature server-hosts-erkennung die Erkenner fuer IPv6 und Server; die 22 Siegel gelten
    // fuer den Scan davor. Deshalb laufen die Siegelpruefungen ueber ALT ohne die Funde der sechs Quellen der
    // Server-Erkennung (wie ProfilStandSiegelTest, Plan 6.4); die Zahl dieser Funde steht in SERVER_FUNDE_IN_ALT.

    @Test
    void alt_bestandsmengen_liefertDasSiegel() {
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(bestandsmengen(), altOhneServerFunde()));
    }

    @Test
    void alt_pruefstandMengenUndGeneratoren_liefertDasSiegel_ohneDieServerFunde() {
        List<String> namen = new ArrayList<>(KORPORA);
        namen.addAll(GENERATOREN);
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(namen, altOhneServerFunde()));
    }

    @Test
    void alt_mischmenge_liefertDasSiegel_ohneDieServerFunde() {
        assertEquals(List.of(), ProfilStandSiegelTest.abweichungen(MISCHMENGE, altOhneServerFunde()));
    }

    @Test
    void alt_serverFundeInAlt_zahlenStimmen() {
        for (String name : List.of(ProfilStandSiegelTest.POSITIVKORPUS, ProfilStandSiegelTest.REFERENZ_TICKET,
                ProfilStandSiegelTest.MISCHMENGE)) {
            int zahl = 0;
            for (String text : texteDerMenge(name)) {
                zahl += (int) TextScannerStandTelefon.ALT.scan(text).stream().filter(ServerStand::istServerFund)
                        .count();
            }
            assertEquals(SERVER_FUNDE_IN_ALT.get(name), zahl, name + ": Funde der Server-Erkennung in ALT");
        }
    }

    @Test
    void alt_hatDieErkennerlisteVonStandard_zwoelfErkenner_undStandardHatDenTelefonErkennerDahinter() {
        List<String> altKlassen = TextScannerStandTelefon.ALT.recognizers().stream()
                .map(r -> r.getClass().getName()).toList();
        List<String> standardKlassen = TextScanner.standard().recognizers().stream()
                .map(r -> r.getClass().getName()).toList();
        assertEquals(12, altKlassen.size());
        // Umgestellt durch telefonnummern-erkennung T-3 (Regel Liste, Plan 8.1): standard() hat zusaetzlich den
        // TelefonRecognizer an Index 12; Stand T-1 war: standard() hat genau die Erkenner von ALT (Zahl 12).
        // Umgestellt durch personennamen-erkennung T-3 (Regel Liste, Plan 6.4): alte Erwartung: dreizehn Erkenner;
        // neue Erwartung: vierzehn, dahinter der NameRecognizer (Index 13); die ersten zwoelf unveraendert.
        assertEquals(14, standardKlassen.size());
        assertEquals(altKlassen, standardKlassen.subList(0, 12), "standard() beginnt mit den Erkennern von ALT");
        assertEquals(TelefonRecognizer.class.getName(), standardKlassen.get(12), "TelefonRecognizer an Index 12");
    }

    // ------------------------------------------------------------------ TelefonStand

    @Test
    void standardOhneTelefon_istGleichDemFilterUndGleichAlt_aufBestandsmengenKorporaUndTelefonMengen() {
        // Ergaenzung durch telefonnummern-erkennung T-3: belegt, dass der Scanner ohne den Telefon-Erkenner, den
        // umgestellte Bestandstests verwenden (Regel 1), dieselben Listen liefert wie der Filter ueber standard()
        // und wie die eingefrorene Kopie ALT.
        // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): TelefonStand.standardOhneTelefon() enthaelt
        // jetzt den NameRecognizer (13 Erkenner); der Vergleich laeuft mit dem Stand vor dem Namen-Feature, also
        // ohne den NameRecognizer (12 Erkenner), und der Filter nimmt standard() ohne NAME-Stufe.
        TextScanner ohne = NameStand.ohneNamenErkenner(TelefonStand.standardOhneTelefon());
        Function<String, List<Finding>> gefiltert = TelefonStand.ohneTelefonFunde(NameStand.standardOhneName()::scan);
        assertEquals(12, ohne.recognizers().size());
        assertEquals(13, TelefonStand.standardOhneTelefon().recognizers().size());
        List<String> mengen = new ArrayList<>(bestandsmengen());
        mengen.addAll(KORPORA);
        int geprueft = 0;
        for (String name : mengen) {
            for (String text : texteDerMenge(name)) {
                List<Finding> liste = ohne.scan(text);
                assertTrue(liste.equals(gefiltert.apply(text)), name + ": weicht vom Filter ab");
                assertTrue(liste.equals(TextScannerStandTelefon.ALT.scan(text)), name + ": weicht von ALT ab");
                geprueft++;
            }
        }
        for (String name : TELEFON_MENGEN) {
            for (String text : telefonTexte(name)) {
                assertTrue(ohne.scan(text).equals(gefiltert.apply(text)), name + ": weicht vom Filter ab");
                geprueft++;
            }
        }
        assertTrue(geprueft > 100_000, "geprueft: " + geprueft);
    }

    @Test
    void telefonStand_filterEntferntNurDieDreiQuellen_nichtProfilFundeVomTypTelefon() {
        Finding kontext = new Finding(TELEFON, "abc", 0, 3, 0.9, "telefon-kontext");
        Finding durchwahl = new Finding(TELEFON, "abc", 4, 7, 0.85, "telefon-durchwahl");
        Finding vorwahl = new Finding(TELEFON, "abc", 8, 11, 0.9, "telefon-landesvorwahl");
        Finding profil = new Finding(TELEFON, "def", 12, 15, 0.8, "profil-praefix");
        Finding ipv4 = new Finding(FindingType.IP, "jkl", 16, 19, 0.85, "ipv4");
        List<Finding> alle = List.of(kontext, durchwahl, vorwahl, profil, ipv4);
        assertEquals(List.of(profil, ipv4), TelefonStand.ohneTelefonFunde(alle));
        assertEquals(List.of(profil, ipv4), TelefonStand.ohneTelefonFunde(text -> alle).apply("x"));
        for (String quelle : TelefonStand.QUELLEN) {
            assertTrue(TelefonStand.istTelefonFund(new Finding(TELEFON, "a", 0, 1, 0.9, quelle)), quelle);
        }
        assertEquals(3, TelefonStand.QUELLEN.size());
        assertFalse(TelefonStand.istTelefonFund(profil));
    }

    @Test
    void telefonStand_altMitProfil_legtDieProfilKandidatenInDieLueckenVonAlt() {
        String text = "Mail t.krueger" + SynthetischeServer.AT + "kv-beispiel.example und ArvisPro";
        List<Finding> alt = TelefonStand.altMitProfil(erkenner(PROFIL_A)).apply(text);
        List<Finding> ohne = TextScannerStandTelefon.ALT.scan(text);
        assertEquals(ohne.size() + 1, alt.size());
        assertTrue(alt.containsAll(ohne));
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final String AT = SynthetischeServer.AT;

    private static final List<String> PROBE = List.of(
            "Mail a" + AT + "kv-beispiel.example und ArvisPro am Rechner", "Tel. unter hier ok",
            "nichts Besonderes hier", "Pfad D:\\Apps\\ArvisPro\\logs\\x.log ok");

    private static Function<String, List<Finding>> standard() {
        return NameStand.standardOhneName()::scan;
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
        return p < 0 ? List.of() : List.of(new Finding(TELEFON, "hier", p, p + 4, 0.9, "telefon-kontext"));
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
        // Text 1 hat ein Kontextwort in der Zeile; Text 2 nicht (das ist ein eigener Verstoss, Regel 5)
        Messung m = probe(mitFundBeiHier(TELEFON, "telefon-kontext"), TelefonDifferenzTest::nurDerFundBeiHier);
        assertEquals(2, m.zusaetzlich(), "hier steht in zwei Texten");
        assertEquals(List.of("Probe#1: TELEFON[11,15)telefon-kontext", "Probe#2: TELEFON[18,22)telefon-kontext"),
                m.zusatzFunde());
        assertEquals(1, m.verstoesse().size(), "genau der Fund ohne Kontextwort");
        assertTrue(m.verstoesse().get(0).startsWith("Probe#2: weiterer Fund in einer Zeile ohne Kontextwort"));
    }

    @Test
    void gegenprobe_fundMitLandesvorwahlInDerZeile_istOhneKontextwortErlaubt() {
        String text = "Bitte unter " + "+" + "49 30 hier";
        Finding f = new Finding(TELEFON, "hier", text.indexOf("hier"), text.length(), 0.9, "telefon-landesvorwahl");
        assertTrue(zeileHatKontextOderLandesvorwahl(text, f));
        assertTrue(zeileHatKontextOderLandesvorwahl("a\n" + "00" + "49 hier\nb", new Finding(TELEFON, "hier", 7, 11,
                0.9, "telefon-landesvorwahl")));
        assertFalse(zeileHatKontextOderLandesvorwahl("hier " + "+" + "49 30", new Finding(TELEFON, "hier", 0, 4,
                0.9, "telefon-landesvorwahl")), "die Landesvorwahl steht erst hinter dem Fund");
        assertTrue(zeileHatKontextOderLandesvorwahl("+" + "49 30", new Finding(TELEFON, "+" + "49", 0, 3,
                0.9, "telefon-landesvorwahl")), "die Landesvorwahl beginnt am Fund");
        assertFalse(zeileHatKontextOderLandesvorwahl("Bestellung hier",new Finding(TELEFON, "hier", 11, 15, 0.9,
                "telefon-kontext")), "tel im Wortinneren ist kein Kontextwort");
        assertFalse(zeileHatKontextOderLandesvorwahl("Tel. in Zeile eins\nhier", new Finding(TELEFON, "hier", 19, 23,
                0.9, "telefon-kontext")), "das Kontextwort steht in der anderen Zeile");
        assertTrue(zeileHatKontextOderLandesvorwahl("TELEFON: hier", new Finding(TELEFON, "hier", 9, 13, 0.9,
                "telefon-kontext")), "Gross-/Kleinschreibung gleichgueltig");
    }

    @Test
    void gegenprobe_pruefeSchlaegtAn_beiFalscherZahlInDenTabellen() {
        Messung m = vergleiche("Probe", List.of(PROBE.get(1)), standard(),
                mitFundBeiHier(TELEFON, "telefon-kontext"), TelefonDifferenzTest::nurDerFundBeiHier);
        assertEquals(1, m.zusaetzlich());
        assertEquals(List.of(), m.verstoesse());
        pruefe(m, Map.of("Probe", 1), Map.of("Probe", 0));
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 0), null), "zusaetzlich");
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 2), null), "zusaetzlich zu hoch");
        assertThrows(AssertionError.class, () -> pruefe(m, Map.of("Probe", 1), Map.of("Probe", 1)), "entfallen");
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
                neu.add(new Finding(TELEFON, text.substring(a.start(), a.start() + 2), a.start(), a.start() + 2, 0.9,
                        "telefon-kontext"));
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
        Messung quelle = probe(mitFundBeiHier(TELEFON, "profil-wort"), TelefonDifferenzTest::nurDerFundBeiHier);
        assertTrue(quelle.verstoesse().stream().anyMatch(s -> s.contains("ohne Quelle dieses Features")), "Quelle");
        Messung typ = probe(mitFundBeiHier(FindingType.IP, "telefon-kontext"), text -> List.of());
        assertTrue(typ.verstoesse().stream().anyMatch(s -> s.contains("Typ passt nicht zur Quelle")), "Typ");
        Messung merged = probe(mitFundBeiHier(TELEFON, Finding.SOURCE_MERGED),
                TelefonDifferenzTest::nurDerFundBeiHier);
        assertTrue(merged.verstoesse().stream().anyMatch(s -> s.contains("zusammengelegter Fund")), "zusammengelegt");
    }

    @Test
    void gegenprobe_abdeckungOhneKandidat_wirdGemeldet() {
        Messung m = probe(mitFundBeiHier(TELEFON, "telefon-kontext"), text -> List.of());
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")), "Abdeckung");
    }

    @Test
    void gegenprobe_reststueckOhneZiffer_darfFehlen_reststueckMitZiffer_nicht() {
        // Ausnahme der Hauptsitzung zu T-3: Teile eines Kandidaten ausserhalb von alt ohne Ziffer entfallen.
        String ohne = "A 12345 + -/() Z";
        Finding kv = new Finding(new FindingType("LANR"), "12345", 2, 7, 0.9, "lanr");
        Finding kandidatOhneZiffer = new Finding(TELEFON, ohne.substring(2), 2, ohne.length(), 0.9,
                "telefon-landesvorwahl");
        Messung ok = vergleiche("Probe", List.of(ohne), t -> List.of(kv), t -> List.of(kv),
                t -> List.of(kandidatOhneZiffer));
        assertEquals(List.of(), ok.verstoesse(), "ohne Ziffer darf das Reststueck fehlen");
        String mit = "A 12345 + 7 Z";
        Finding kv2 = new Finding(new FindingType("LANR"), "12345", 2, 7, 0.9, "lanr");
        Finding kandidatMitZiffer = new Finding(TELEFON, mit.substring(2), 2, mit.length(), 0.9,
                "telefon-landesvorwahl");
        Messung fehlt = vergleiche("Probe", List.of(mit), t -> List.of(kv2), t -> List.of(kv2),
                t -> List.of(kandidatMitZiffer));
        assertTrue(fehlt.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")),
                "ein Reststueck mit Ziffer darf nicht fehlen");
    }

    @Test
    void gegenprobe_kandidatOhneFund_wirdAlsAbdeckungsverstossGemeldet() {
        Messung m = probe(standard(), TelefonDifferenzTest::nurDerFundBeiHier);
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("Abdeckung")), "Schutz geht zurueck");
    }

    private static final String PROFIL_TEXT = "Dienst ArvisPro.kvbsp.local ok";

    private static Finding programm(int von, int bis) {
        return new Finding(new FindingType("PROGRAMM"), PROFIL_TEXT.substring(von, bis), von, bis, 0.95,
                "profil-wort");
    }

    private static Finding telefon(int von, int bis) {
        return new Finding(TELEFON, PROFIL_TEXT.substring(von, bis), von, bis, 0.9, "telefon-kontext");
    }

    private static Messung profilProbe(List<Finding> alt, List<Finding> neu, List<Finding> kandidaten) {
        return vergleiche("Profilprobe", List.of("Tel. " + PROFIL_TEXT), text -> versetze(alt),
                text -> versetze(neu), text -> versetze(kandidaten));
    }

    /** Verschiebt die Funde um fuenf Stellen (das Kontextwort {@code Tel. } steht vor {@link #PROFIL_TEXT}). */
    private static List<Finding> versetze(List<Finding> funde) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(new Finding(f.type(), f.originalValue(), f.start() + 5, f.end() + 5, f.confidence(),
                    f.source()));
        }
        return liste;
    }

    @Test
    void gegenprobe_profilFundGanzImFundDesFeatures_entfaelltUndWirdGezaehlt() {
        Finding t = telefon(7, 27);
        Messung m = profilProbe(List.of(programm(7, 15)), List.of(t), List.of(t));
        assertEquals(List.of(), m.verstoesse());
        assertEquals(1, m.zusaetzlich());
        assertEquals(1, m.entfallen());
        assertEquals(0, m.teilstuecke());
        assertEquals(List.of("Profilprobe#0: PROGRAMM[12,20)profil-wort"), m.entfalleneFunde());
    }

    @Test
    void gegenprobe_profilFundTeilweiseUeberlappt_bleibtAlsTeilstueckUndWirdGemeldet() {
        Finding t = telefon(12, 27);
        Messung m = profilProbe(List.of(programm(7, 15)), List.of(programm(7, 12), t), List.of(t));
        assertEquals(List.of(), m.verstoesse());
        assertEquals(1, m.zusaetzlich());
        assertEquals(0, m.entfallen());
        assertEquals(1, m.teilstuecke());
        assertEquals(List.of("Profilprobe#0: Teilstueck PROGRAMM[12,17)profil-wort"), m.entfalleneFunde());
    }

    @Test
    void gegenprobe_profilFundFehltOhneUeberlappungMitFundDesFeatures_wirdGemeldet() {
        Finding t = telefon(16, 27);
        Messung m = profilProbe(List.of(programm(7, 15)), List.of(t), List.of(t));
        assertTrue(m.verstoesse().stream().anyMatch(s -> s.contains("fehlt oder ist veraendert")), "Profil-Fund");
        assertEquals(0, m.entfallen());
    }

    @Test
    void gegenprobe_profilTeilstueckAusserhalbDesErsetztenFunds_wirdGemeldet() {
        Finding t = telefon(12, 27);
        Messung m = profilProbe(List.of(programm(7, 15)), List.of(programm(7, 12), programm(0, 5), t), List.of(t));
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
