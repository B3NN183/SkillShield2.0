package de.skillshield.core;

import static de.skillshield.core.BegriffePruefstand.hex;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.BegriffePruefstand.Ablehnung;
import de.skillshield.core.BegriffePruefstand.Markierung;
import de.skillshield.core.BegriffePruefstand.MarkierungsPruefer;
import de.skillshield.core.BegriffePruefstand.Referenz;
import de.skillshield.core.BegriffePruefstand.ScanFabrik;
import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand der Markierung des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-17, AK-18, AK-47):
 * der Katalog {@link BegriffeMarkierungFaelle} (Text, Markierung, erwartete Ablehnung oder erwarteter Bereich), die
 * Pruefung eines neuen Wortes gegen den Stand und die Eingaben mit ungueltigem Bereich. Dazu eine Eigenschaft ueber
 * Zufallstexte, die Markierung und Erkenner verbindet: Was die Markierungsregel annimmt, findet der Erkenner
 * (Referenz) genau dort wieder; was sie als Wortteil ablehnt, findet er dort nicht. Ab Abnahme von T-2 eingefroren
 * (Plan, Kapitel 6.2). Gegen das Produkt laeuft derselbe Katalog ab T-3 ({@code BegriffePruefstand.ECHT_MARKIERUNG},
 * {@code ECHT_NEU}) und die Eigenschaft mit {@code ECHT} zusammen in den Tests mit dem Namensanfang {@code produkt_};
 * solange diese nicht belegt sind, brechen sie per {@code Assumptions.assumeTrue} ab und erscheinen als
 * UEBERSPRUNGEN. Abnahmekriterium fuer T-6: kein {@code produkt_}-Test ist uebersprungen. Die Referenz-Tests laufen
 * immer. Meldungen nennen Fall-IDs, nie einen Text.
 */
class BegriffeMarkierungPruefstandTest {

    static final int MARKIERUNG_FAELLE_IST = 88;
    static final int NEU_FAELLE_IST = 18;
    static final int BEREICHSFEHLER_IST = 12;

    static final String SIEGEL_MARKIERUNG = hex("4ce983cc", "2f8d13d5", "0eee372e", "4583bafb", "37560a44",
            "17004a21", "ef37e40f", "33273e17");
    static final String SIEGEL_NEU = hex("717021a0", "56eb674f", "825fc9fb", "c8b7a7b8", "9b99c1e5", "5fa725cc",
            "ec98cbb5", "0f10b227");
    static final String SIEGEL_BEREICHSFEHLER = hex("390671b1", "31ac68d7", "7cc75553", "0e1aa800", "1c2c6c1f",
            "fa48a136", "d8ed4e0c", "0deb8ebc");

    /** Seed der Zufallstexte der Eigenschaft (kein Teil der eingefrorenen Generatoren, aber fest). */
    static final long SEED_EIGENSCHAFT = 20261209L;

    @Test
    void katalog_mindestzahlen_jedeAblehnungMindestensDreimal() {
        List<BegriffeMarkierungFaelle.Fall> faelle = BegriffeMarkierungFaelle.faelle();
        assertTrue(faelle.size() >= 80, "Markierungsfaelle: " + faelle.size());
        assertTrue(faelle.size() == MARKIERUNG_FAELLE_IST,
                "Ist-Zahl der Markierungsfaelle, gemessen " + faelle.size());
        Map<Ablehnung, Integer> je = new EnumMap<>(Ablehnung.class);
        int angenommen = 0;
        Set<String> ids = new HashSet<>();
        for (BegriffeMarkierungFaelle.Fall f : faelle) {
            assertTrue(ids.add(f.id()), "Fall-ID doppelt: " + f.id());
            if (f.ablehnung() == null) {
                angenommen++;
            } else {
                je.merge(f.ablehnung(), 1, Integer::sum);
            }
        }
        assertTrue(angenommen >= 25, "angenommene Faelle: " + angenommen);
        for (Ablehnung a : Ablehnung.values()) {
            if (a == Ablehnung.BEREITS_GEMERKT || a == Ablehnung.GRENZE_ERREICHT) {
                continue;
            }
            assertTrue(je.getOrDefault(a, 0) >= 3, "zu wenige Faelle mit " + a + ": " + je.get(a));
        }
        List<BegriffeMarkierungFaelle.NeuFall> neu = BegriffeMarkierungFaelle.neuFaelle();
        assertTrue(neu.size() == NEU_FAELLE_IST, "Ist-Zahl der Neu-Faelle, gemessen " + neu.size());
        int gemerkt = 0;
        int grenze = 0;
        int frei = 0;
        for (BegriffeMarkierungFaelle.NeuFall n : neu) {
            gemerkt += n.ablehnung() == Ablehnung.BEREITS_GEMERKT ? 1 : 0;
            grenze += n.ablehnung() == Ablehnung.GRENZE_ERREICHT ? 1 : 0;
            frei += n.ablehnung() == null ? 1 : 0;
        }
        assertTrue(gemerkt >= 5 && grenze >= 2 && frei >= 3, "Neu-Faelle: " + gemerkt + ", " + grenze + ", " + frei);
        int bf = BegriffeMarkierungFaelle.bereichsfehler().size();
        assertTrue(bf >= 10 && bf == BEREICHSFEHLER_IST, "Ist-Zahl der Bereichsfehler, gemessen " + bf);
    }

    @Test
    void katalog_bereichUndTextPassen() {
        for (BegriffeMarkierungFaelle.Fall f : BegriffeMarkierungFaelle.faelle()) {
            assertTrue(0 <= f.start() && f.start() <= f.ende() && f.ende() <= f.text().length(),
                    "Bereich ausserhalb des Textes in " + f.id());
            assertTrue(!f.text().contains("<<") && !f.text().contains(">>"), "Marker im Text von " + f.id());
            if (f.ablehnung() == null) {
                assertTrue(f.start() <= f.erwartetStart() && f.erwartetStart() < f.erwartetEnde()
                        && f.erwartetEnde() <= f.ende(), "erwarteter Bereich in " + f.id());
                String kern = f.text().substring(f.erwartetStart(), f.erwartetEnde());
                assertTrue(kern.equals(kern.strip()) && !kern.isEmpty(), "Kern mit Leerraum in " + f.id());
            }
        }
    }

    @Test
    void katalog_referenz_entscheidetJedenFall() {
        List<String> abw = BegriffePruefstand.markierungAbweichungen(BegriffePruefstand.REFERENZ_MARKIERUNG);
        assertTrue(abw.isEmpty(), "Abweichungen der Referenz bei Markierungen: " + abw);
        List<String> neu = BegriffePruefstand.neuAbweichungen(BegriffePruefstand.REFERENZ_NEU);
        assertTrue(neu.isEmpty(), "Abweichungen der Referenz bei neuen Woertern: " + neu);
        List<String> bereich = BegriffePruefstand.bereichsfehlerAbweichungen(BegriffePruefstand.REFERENZ_MARKIERUNG);
        assertTrue(bereich.isEmpty(), "Abweichungen der Referenz bei Bereichsfehlern: " + bereich);
    }

    @Test
    void produkt_katalog_markierungUndBereichsfehler() {
        Assumptions.assumeTrue(BegriffePruefstand.ECHT_MARKIERUNG != null, "ECHT_MARKIERUNG nicht belegt (ab T-3)");
        assertTrue(BegriffePruefstand.markierungAbweichungen(BegriffePruefstand.ECHT_MARKIERUNG).isEmpty(),
                "Produkt: Markierungen");
        assertTrue(BegriffePruefstand.bereichsfehlerAbweichungen(BegriffePruefstand.ECHT_MARKIERUNG).isEmpty(),
                "Produkt: Bereichsfehler");
    }

    @Test
    void produkt_katalog_neueWoerter() {
        Assumptions.assumeTrue(BegriffePruefstand.ECHT_NEU != null, "ECHT_NEU nicht belegt (ab T-3)");
        assertTrue(BegriffePruefstand.neuAbweichungen(BegriffePruefstand.ECHT_NEU).isEmpty(),
                "Produkt: neue Woerter");
    }

    // ------------------------------------------------------------------ Eigenschaft: Markierung und Erkenner

    /** Sonderzeichen als Codepoints: ae, Eszett, kombinierender Akut, zwei Zeichen ausserhalb der Grundebene, NBSP. */
    private static final String AE = Character.toString(0xE4);
    private static final String SZ = Character.toString(0xDF);
    private static final String AKUT = Character.toString(0x301);
    private static final String DESERET_GROSS = Character.toString(0x10400);
    private static final String DESERET_KLEIN = Character.toString(0x10428);
    private static final String NBSP = Character.toString(0xA0);
    private static final String[] ZEICHEN = {"a", "b", "C", "d", "1", "2", "-", "-", "_", " ", " ", ".", ",", AE, SZ,
        AKUT, DESERET_GROSS, DESERET_KLEIN, NBSP, "\n", "(", ")", "x", "Y", "ab", "Arvis", "Pro"};

    private static String zufallstext(Random r) {
        StringBuilder b = new StringBuilder();
        int n = 1 + r.nextInt(14);
        for (int i = 0; i < n; i++) {
            b.append(ZEICHEN[r.nextInt(ZEICHEN.length)]);
        }
        return b.toString();
    }

    /** Wo findet ein Erkenner das Wort im Text: Anfaenge und Enden der Funde. */
    private interface Finder {
        List<int[]> finde(String text, String wort);
    }

    /** Der Erkenner der Referenz: ganze Woerter. */
    private static final Finder GANZE_WOERTER = (text, wort) -> {
        List<int[]> orte = new ArrayList<>();
        for (Finding f : Referenz.von(List.of(new Eintrag(wort, EigeneBegriffeTestdaten.BEGRIFF)))
                .kandidaten(text)) {
            orte.add(new int[] {f.start(), f.end()});
        }
        return orte;
    };

    /** Ein falscher Erkenner (Gegenprobe): jedes Vorkommen der Zeichenfolge, ohne Wortgrenze. */
    private static final Finder OHNE_WORTGRENZE = (text, wort) -> {
        List<int[]> orte = new ArrayList<>();
        int i = text.indexOf(wort);
        while (i >= 0) {
            orte.add(new int[] {i, i + wort.length()});
            i = text.indexOf(wort, i + 1);
        }
        return orte;
    };

    private static boolean enthaelt(List<int[]> orte, int start, int ende) {
        for (int[] o : orte) {
            if (o[0] == start && o[1] == ende) {
                return true;
            }
        }
        return false;
    }

    /** Der Erkenner einer Scanfabrik (zum Beispiel das Produkt): ein Begriff, gefunden wird mit Quelle und Bereich. */
    private static Finder ausFabrik(ScanFabrik fabrik) {
        return (text, wort) -> {
            Function<String, List<Finding>> scan = fabrik.bauen(null,
                    EigeneBegriffeTestdaten.inhalt(List.of(new Eintrag(wort, EigeneBegriffeTestdaten.BEGRIFF))));
            List<int[]> orte = new ArrayList<>();
            for (Finding f : scan.apply(text)) {
                if (BegriffePruefstand.QUELLE.equals(f.source())) {
                    orte.add(new int[] {f.start(), f.end()});
                }
            }
            return orte;
        };
    }

    /** Ob eine Grenze mitten in einem Ersatzzeichenpaar liegt (zwischen hoher und tiefer Haelfte). */
    private static boolean trennt(String text, int stelle) {
        return stelle > 0 && stelle < text.length() && Character.isLowSurrogate(text.charAt(stelle))
                && Character.isHighSurrogate(text.charAt(stelle - 1));
    }

    /** Ergebnis der Eigenschaft: die Widersprueche und die Zahl der Zufallsfaelle je Art. */
    private record Befund(List<String> falsch, int angenommen, int wortteil, int sonst, int getrennt) {
    }

    /**
     * Die Eigenschaft ueber Zufallstexte, fuer alle Zufallsmarkierungen: eine angenommene Markierung findet der
     * Erkenner genau dort, ein Wortteil dort nicht; eine Markierung, die ein Ersatzzeichenpaar trennt, wird abgelehnt
     * (MEHRERE_WOERTER oder UNZULAESSIGES_ZEICHEN).
     */
    private static Befund pruefeEigenschaft(MarkierungsPruefer pruefer, Finder finder, int anzahl) {
        Random r = new Random(SEED_EIGENSCHAFT);
        int angenommen = 0;
        int wortteil = 0;
        int sonst = 0;
        int getrennt = 0;
        List<String> falsch = new ArrayList<>();
        for (int i = 0; i < anzahl; i++) {
            String text = zufallstext(r);
            int a = r.nextInt(text.length() + 1);
            int b = r.nextInt(text.length() + 1);
            int start = Math.min(a, b);
            int ende = Math.max(a, b);
            Markierung m = pruefer.pruefe(text, start, ende);
            if (start < ende && (trennt(text, start) || trennt(text, ende))) {
                getrennt++;
                if (m.ablehnung() != Ablehnung.UNZULAESSIGES_ZEICHEN && m.ablehnung() != Ablehnung.MEHRERE_WOERTER) {
                    falsch.add("Index " + i + " (Ersatzzeichenpaar getrennt, nicht abgelehnt)");
                }
            } else if (m.ablehnung() == null) {
                angenommen++;
                String wort = text.substring(m.start(), m.ende());
                if (!enthaelt(finder.finde(text, wort), m.start(), m.ende())) {
                    falsch.add("Index " + i + " (angenommen, vom Erkenner nicht gefunden)");
                }
            } else if (m.ablehnung() == Ablehnung.WORTTEIL) {
                wortteil++;
                String wort = text.substring(m.start(), m.ende());
                if (enthaelt(finder.finde(text, wort), m.start(), m.ende())) {
                    falsch.add("Index " + i + " (Wortteil, aber vom Erkenner dort gefunden)");
                }
            } else {
                sonst++;
            }
        }
        return new Befund(falsch, angenommen, wortteil, sonst, getrennt);
    }

    private static void eigenschaftPruefen(Befund b) {
        assertTrue(b.falsch().isEmpty(), "Widersprueche: " + b.falsch().size() + ", erste: "
                + b.falsch().subList(0, Math.min(10, b.falsch().size())));
        // die Eigenschaft ist nur aussagekraeftig, wenn alle Faelle oft vorkommen
        assertTrue(b.angenommen() >= 1000 && b.wortteil() >= 1000 && b.sonst() >= 1000 && b.getrennt() >= 200,
                "Verteilung: " + b.angenommen() + ", " + b.wortteil() + ", " + b.sonst() + ", " + b.getrennt());
    }

    @Test
    void eigenschaft_referenz_angenommeneMarkierung_wirdVomErkennerGenauDortGefunden_wortteilNicht() {
        eigenschaftPruefen(pruefeEigenschaft(BegriffePruefstand.REFERENZ_MARKIERUNG, GANZE_WOERTER, 60_000));
    }

    @Test
    void produkt_eigenschaft_angenommeneMarkierung_wirdVomErkennerGenauDortGefunden_wortteilNicht() {
        Assumptions.assumeTrue(BegriffePruefstand.ECHT != null && BegriffePruefstand.ECHT_MARKIERUNG != null,
                "ECHT und ECHT_MARKIERUNG nicht belegt (ab T-3/T-4)");
        eigenschaftPruefen(pruefeEigenschaft(BegriffePruefstand.ECHT_MARKIERUNG, ausFabrik(BegriffePruefstand.ECHT),
                60_000));
    }

    @Test
    void eigenschaft_gegenprobe_einErkennerOhneWortgrenzeWiderlegtSie() {
        Befund b = pruefeEigenschaft(BegriffePruefstand.REFERENZ_MARKIERUNG, OHNE_WORTGRENZE, 60_000);
        assertTrue(b.falsch().size() >= 500, "Widersprueche des falschen Erkenners: " + b.falsch().size());
    }

    @Test
    void eigenschaft_gegenprobe_einPrueferDerEinGetrenntesPaarAnnimmtWiderlegtSie() {
        MarkierungsPruefer nimmtTrennungAn = (text, start, ende) -> {
            Markierung m = Referenz.pruefeMarkierung(text, start, ende);
            return start < ende && (trennt(text, start) || trennt(text, ende))
                    ? new Markierung(start, ende, null) : m;
        };
        Befund b = pruefeEigenschaft(nimmtTrennungAn, GANZE_WOERTER, 20_000);
        assertTrue(b.falsch().size() >= 100, "Widersprueche des falschen Pruefers: " + b.falsch().size());
    }

    @Test
    void eigenschaft_gegenprobe_einErkennerDerNichtsFindetWiderlegtSie() {
        Finder nichts = (text, wort) -> List.of();
        Befund b = pruefeEigenschaft(BegriffePruefstand.REFERENZ_MARKIERUNG, nichts, 20_000);
        assertTrue(b.falsch().size() >= 500, "Widersprueche des Erkenners ohne Funde: " + b.falsch().size());
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_markierungsfaelle() {
        List<String> m = new ArrayList<>();
        for (BegriffeMarkierungFaelle.Fall f : BegriffeMarkierungFaelle.faelle()) {
            m.add(f.id() + "|" + f.text() + "|" + f.start() + "|" + f.ende() + "|" + f.ablehnung() + "|"
                    + f.erwartetStart() + "|" + f.erwartetEnde());
        }
        List<String> abw = new ArrayList<>();
        String sm = BegriffePruefstand.sha256Ueber(m);
        if (!SIEGEL_MARKIERUNG.equals(sm)) {
            abw.add("Markierung, gemessen " + sm);
        }
        List<String> n = new ArrayList<>();
        for (BegriffeMarkierungFaelle.NeuFall f : BegriffeMarkierungFaelle.neuFaelle()) {
            n.add(f.id() + "|" + String.join(",", f.gemerkt()) + "|" + f.wort() + "|" + f.ablehnung());
        }
        String sn = BegriffePruefstand.sha256Ueber(n);
        if (!SIEGEL_NEU.equals(sn)) {
            abw.add("Neu, gemessen " + sn);
        }
        List<String> b = new ArrayList<>();
        for (BegriffeMarkierungFaelle.Bereichsfehler f : BegriffeMarkierungFaelle.bereichsfehler()) {
            b.add(f.id() + "|" + f.text() + "|" + f.start() + "|" + f.ende());
        }
        String sb = BegriffePruefstand.sha256Ueber(b);
        if (!SIEGEL_BEREICHSFEHLER.equals(sb)) {
            abw.add("Bereichsfehler, gemessen " + sb);
        }
        assertTrue(abw.isEmpty(), "Siegel weichen ab: " + abw);
    }
}
