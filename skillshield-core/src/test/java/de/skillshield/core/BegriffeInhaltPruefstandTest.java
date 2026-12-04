package de.skillshield.core;

import static de.skillshield.core.BegriffePruefstand.hex;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.BegriffePruefstand.Grund;
import de.skillshield.core.BegriffePruefstand.Referenz;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import de.skillshield.core.profil.Fehlerart;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand der Inhaltspruefung des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-7, AK-8, AK-9):
 * der Katalog {@link BegriffeInhaltFaelle} (je ein Inhalt fuer jeden Ablehnungsfall und jede Fehlerart des
 * Profil-Pruefers, die fehlerhafte Zeile mit Marke) und die 10 000 Veraenderungen von
 * {@link BegriffeInhaltMutationen}. Ab Abnahme von T-2 eingefroren (Plan, Kapitel 6.2).
 *
 * <p>Die Referenz ({@link BegriffePruefstand#REFERENZ_INHALT}) muss jeden Fall im erwarteten Grund entscheiden; wo
 * der Fall auch vom Profil-Pruefer ({@link ProfilLeser}, Bestand) abgelehnt wird, ist {@code PROFILPRUEFUNG} ein
 * zulaessiger Grund, und der Abgleich mit dem Bestand stellt sicher, dass genau diese Faelle gemeint sind. Gegen das
 * Produkt laeuft derselbe Katalog ab T-3 ({@code BegriffePruefstand.ECHT_INHALT}) in den Tests mit dem Namensanfang
 * {@code produkt_}; solange {@code ECHT_INHALT} nicht belegt ist, brechen sie per {@code Assumptions.assumeTrue} ab
 * und erscheinen als UEBERSPRUNGEN. Abnahmekriterium fuer T-6: kein {@code produkt_}-Test ist uebersprungen. Die
 * Referenz-Tests laufen immer. Meldungen nennen Fall-IDs, nie einen Inhalt.
 */
class BegriffeInhaltPruefstandTest {

    // ------------------------------------------------------------------ Ist-Zahlen und Siegel (eingefroren)

    static final int KATALOG_FAELLE_IST = 181;
    /**
     * Ist-Zahl der Veraenderungen, die die Referenz je Grund entscheidet: GUELTIG, PROFILPRUEFUNG, FORM, BEGRIFF,
     * ANZAHL, DOPPELT, KANONIK.
     */
    static final List<Integer> MUTATIONEN_JE_GRUND_IST = List.of(2138, 1377, 4477, 637, 597, 84, 690);

    static final String SIEGEL_KATALOG_FAELLE = hex("17b24788", "bf82e7c6", "cd474202", "02c70e8b", "f473cbb2",
            "1c87d862", "a0f1c5f6", "d4f9fc0a");
    static final String SIEGEL_KATALOG_INHALTE = hex("45ab90ba", "7de40d8f", "eb25d2a0", "00fbdf0b", "1b312b9a",
            "4e5c55da", "542b0cf1", "79599fbd");
    static final String SIEGEL_MUTATIONEN = hex("4f4a48a8", "e4dec67b", "59915a1c", "4f454753", "e9230d29",
            "5c5fbb4f", "eba3adc4", "463700e8");

    private static final String PRUEFSUMME = "ab".repeat(32);

    // ------------------------------------------------------------------ Hilfen

    private static boolean profilLeserLehntAb(byte[] inhalt) {
        try {
            return ProfilLeser.lesen(inhalt, PRUEFSUMME).art() != ProfilZustand.Art.GELADEN;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static ProfilZustand profilZustand(byte[] inhalt) {
        return ProfilLeser.lesen(inhalt, PRUEFSUMME);
    }

    private static boolean enthaelt(byte[] heu, byte[] nadel) {
        outer:
        for (int i = 0; i + nadel.length <= heu.length; i++) {
            for (int j = 0; j < nadel.length; j++) {
                if (heu[i + j] != nadel[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Katalog (AK-7, AK-8)

    @Test
    void katalog_mindestzahlen_jederGrundMindestensDreimal() {
        List<BegriffeInhaltFaelle.Fall> faelle = BegriffeInhaltFaelle.faelle();
        assertTrue(faelle.size() >= 100, "Faelle im Katalog: " + faelle.size());
        assertTrue(faelle.size() == KATALOG_FAELLE_IST, "Ist-Zahl der Faelle, gemessen " + faelle.size());
        Set<String> ids = new HashSet<>();
        Map<Grund, Integer> je = new EnumMap<>(Grund.class);
        for (BegriffeInhaltFaelle.Fall f : faelle) {
            assertTrue(ids.add(f.id()), "Fall-ID doppelt: " + f.id());
            Grund g = Referenz.grund(f.inhalt());
            je.merge(g, 1, Integer::sum);
        }
        for (Grund g : Grund.values()) {
            assertTrue(je.getOrDefault(g, 0) >= 3, "zu wenige Faelle mit dem Grund " + g + ": " + je.get(g));
        }
        assertTrue(je.get(Grund.GUELTIG) >= 15, "zu wenige gueltige Faelle: " + je.get(Grund.GUELTIG));
    }

    @Test
    void katalog_referenz_entscheidetJedenFallImErwartetenGrund() {
        List<String> abw = BegriffePruefstand.inhaltAbweichungen(BegriffePruefstand.REFERENZ_INHALT);
        assertTrue(abw.isEmpty(), "Abweichungen der Referenz im Katalog: " + abw);
    }

    @Test
    void produkt_katalog_entscheidetJedenFallImErwartetenGrund() {
        Assumptions.assumeTrue(BegriffePruefstand.ECHT_INHALT != null, "ECHT_INHALT nicht belegt (ab T-3)");
        List<String> echt = BegriffePruefstand.inhaltAbweichungen(BegriffePruefstand.ECHT_INHALT);
        assertTrue(echt.isEmpty(), "Abweichungen des Produkts im Katalog: " + echt);
    }

    @Test
    void katalog_gemeinteGruende_sindZulaessigeAbweichungVomEigenenGrund() {
        // Der eigene Grund der Referenz liegt in der zulaessigen Menge; ausser ihm ist nur PROFILPRUEFUNG zulaessig.
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            Grund eigen = Referenz.grund(f.inhalt());
            if (f.gueltig()) {
                assertTrue(eigen == Grund.GUELTIG, "gueltiger Fall " + f.id());
                continue;
            }
            assertTrue(f.gemeint().contains(eigen), "Grund der Referenz nicht gemeint in " + f.id());
            Set<Grund> rest = new HashSet<>(f.gemeint());
            rest.remove(eigen);
            assertTrue(Set.of().equals(rest) || Set.of(Grund.PROFILPRUEFUNG).equals(rest),
                    "ausser PROFILPRUEFUNG ist kein weiterer Grund zulaessig in " + f.id());
        }
    }

    @Test
    void katalog_abgleichMitDemProfilPruefer_profilpruefungNurDortWoDerBestandAblehnt() {
        List<String> falsch = new ArrayList<>();
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            boolean lehntAb = profilLeserLehntAb(f.inhalt());
            if (f.gueltig()) {
                if (lehntAb) {
                    falsch.add(f.id() + " (gueltig, Profil-Pruefer lehnt ab)");
                }
            } else if (lehntAb != f.gemeint().contains(Grund.PROFILPRUEFUNG)) {
                falsch.add(f.id() + (lehntAb ? " (Profil-Pruefer lehnt ab, PROFILPRUEFUNG nicht gemeint)"
                        : " (Profil-Pruefer laedt, PROFILPRUEFUNG gemeint)"));
            }
        }
        assertTrue(falsch.isEmpty(), "Abgleich mit dem Profil-Pruefer: " + falsch);
    }

    @Test
    void katalog_jedeFehlerartDesProfilPruefersKommtMitMarkeVor() {
        // Die Faelle MA-* enthalten die Marke in der fehlerhaften Zeile (AK-8); zusammen decken sie die Fehlerarten ab,
        // die ein Eintrag mit eigenem Format ausloesen kann.
        Set<Fehlerart> arten = new TreeSet<>();
        byte[] marke = EigeneBegriffeTestdaten.MARKE.getBytes(StandardCharsets.UTF_8);
        int mitMarke = 0;
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            if (!f.mitMarke()) {
                continue;
            }
            mitMarke++;
            assertTrue(enthaelt(f.inhalt(), marke), "Marke fehlt im Inhalt von " + f.id());
            if (f.id().startsWith("MA-")) {
                ProfilZustand z = profilZustand(f.inhalt());
                z.fehler().forEach(x -> arten.add(x.art()));
            }
        }
        assertTrue(mitMarke >= 20, "Faelle mit Marke: " + mitMarke);
        Set<Fehlerart> erwartet = new TreeSet<>(List.of(Fehlerart.DATEI_ZU_GROSS, Fehlerart.UNGUELTIGES_ZEICHEN,
                Fehlerart.ZEILE_UNVERSTAENDLICH, Fehlerart.UNBEKANNTER_SCHLUESSEL, Fehlerart.OPTION_DOPPELT,
                Fehlerart.UNGUELTIGER_OPTIONSWERT, Fehlerart.KOPFANGABE, Fehlerart.UNGUELTIGER_TYPNAME,
                Fehlerart.EINGEBAUTER_TYPNAME, Fehlerart.EINTRAG_VOR_ABSCHNITT, Fehlerart.UNGUELTIGER_EINTRAG,
                Fehlerart.DOPPELTER_EINTRAG, Fehlerart.ZU_VIELE_EINTRAEGE));
        Set<Fehlerart> fehlen = new TreeSet<>(erwartet);
        fehlen.removeAll(arten);
        assertTrue(fehlen.isEmpty(), "Fehlerarten ohne Fall mit Marke: " + fehlen);
    }

    @Test
    void katalog_gueltigeFaelle_sindKanonischUndWerdenVomProfilPrueferGeladen() {
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            if (!f.gueltig()) {
                continue;
            }
            List<Eintrag> eintraege = Referenz.lesen(f.inhalt());
            assertTrue(eintraege != null, "gueltiger Fall nicht lesbar: " + f.id());
            // Die kanonischen Bytes zu den gelesenen Eintraegen sind die Bytes des Falls (Merkreihenfolge je Typ)
            assertTrue(Arrays.equals(f.inhalt(), EigeneBegriffeTestdaten.inhalt(eintraege)),
                    "nicht kanonisch: " + f.id());
            assertTrue(profilZustand(f.inhalt()).art() == ProfilZustand.Art.GELADEN, "nicht geladen: " + f.id());
        }
    }

    @Test
    void katalog_gegenprobe_einPrueferDerAllesAnnimmtOderAllesAblehnt_schlaegtAn() {
        assertFalse(BegriffePruefstand.inhaltAbweichungen(inhalt -> "GUELTIG").isEmpty(), "alles gueltig");
        assertFalse(BegriffePruefstand.inhaltAbweichungen(inhalt -> "FORM").isEmpty(), "alles FORM");
        // der Profil-Pruefer allein ist keine Inhaltspruefung: er laesst ungueltige Begriffe und Kanonik durch
        assertFalse(BegriffePruefstand.inhaltAbweichungen(inhalt -> profilLeserLehntAb(inhalt) ? "PROFILPRUEFUNG"
                : "GUELTIG").isEmpty(), "nur Profil-Pruefer");
    }

    // ------------------------------------------------------------------ Veraenderungen (AK-9)

    @Test
    void mutationen_zehntausend_verteiltAufAchtArtenUndBeideQuellen_deterministisch() {
        BegriffeInhaltMutationen.Lauf lauf = BegriffeInhaltMutationen.lauf();
        assertTrue(lauf.inhalte().size() == BegriffeInhaltMutationen.ANZAHL, "Zahl der Veraenderungen");
        int summe = 0;
        for (int i = 0; i < lauf.jeArt().length; i++) {
            assertTrue(lauf.jeArt()[i] >= 1250,
                    "Veraenderungen der Art " + BegriffeInhaltMutationen.ARTEN.get(i) + ": " + lauf.jeArt()[i]);
            summe += lauf.jeArt()[i];
        }
        assertTrue(summe == 10_000, "Summe der Arten");
        assertTrue(lauf.jeQuelle()[0] + lauf.jeQuelle()[1] == 10_000 && lauf.jeQuelle()[0] >= 4000
                && lauf.jeQuelle()[1] >= 4000, "Quellen: " + lauf.jeQuelle()[0] + " und " + lauf.jeQuelle()[1]);
        BegriffeInhaltMutationen.Lauf klein = BegriffeInhaltMutationen.lauf(BegriffeInhaltMutationen.SEED, 500);
        for (int i = 0; i < 500; i++) {
            assertTrue(Arrays.equals(klein.inhalte().get(i), lauf.inhalte().get(i)), "Praefix Index " + i);
        }
    }

    @Test
    void mutationen_referenz_wirftNie_gueltigeSindKanonischUndWerdenGeladen_profilpruefungLehntDerBestandAb() {
        BegriffeInhaltMutationen.Lauf lauf = BegriffeInhaltMutationen.lauf();
        int[] je = new int[Grund.values().length];
        List<String> falsch = new ArrayList<>();
        for (int i = 0; i < lauf.inhalte().size(); i++) {
            byte[] inhalt = lauf.inhalte().get(i);
            Grund g;
            try {
                g = Referenz.grund(inhalt);
            } catch (RuntimeException e) {
                falsch.add("Index " + i + " (Ausnahme " + e.getClass().getSimpleName() + ")");
                continue;
            }
            je[g.ordinal()]++;
            if (g == Grund.GUELTIG) {
                List<Eintrag> eintraege = Referenz.lesen(inhalt);
                if (eintraege == null || !Arrays.equals(inhalt, EigeneBegriffeTestdaten.inhalt(eintraege))) {
                    falsch.add("Index " + i + " (gueltig, aber nicht kanonisch)");
                } else if (profilLeserLehntAb(inhalt)) {
                    falsch.add("Index " + i + " (gueltig, Profil-Pruefer lehnt ab)");
                }
            } else if (g == Grund.PROFILPRUEFUNG && !profilLeserLehntAb(inhalt)) {
                falsch.add("Index " + i + " (PROFILPRUEFUNG, Profil-Pruefer laedt)");
            }
        }
        assertTrue(falsch.isEmpty(), "Veraenderungen mit Widerspruch: " + falsch.size() + ", erste: "
                + falsch.subList(0, Math.min(10, falsch.size())));
        List<Integer> ist = new ArrayList<>();
        for (int n : je) {
            ist.add(n);
        }
        assertTrue(MUTATIONEN_JE_GRUND_IST.equals(ist), "Ist-Zahlen je Grund (GUELTIG, PROFILPRUEFUNG, FORM, BEGRIFF, "
                + "ANZAHL, DOPPELT, KANONIK), gemessen " + ist);
        // die Veraenderungen treffen mehrere Gruende (sonst waere die Pruefung zu schwach)
        int verschiedene = 0;
        for (int n : je) {
            verschiedene += n > 0 ? 1 : 0;
        }
        assertTrue(verschiedene >= 4, "Gruende mit Treffern: " + verschiedene);
    }

    @Test
    void produkt_mutationen_gleichDerReferenz() {
        Assumptions.assumeTrue(BegriffePruefstand.ECHT_INHALT != null, "ECHT_INHALT nicht belegt (ab T-3)");
        BegriffeInhaltMutationen.Lauf lauf = BegriffeInhaltMutationen.lauf();
        List<String> abw = new ArrayList<>();
        for (int i = 0; i < lauf.inhalte().size(); i++) {
            String echt = BegriffePruefstand.ECHT_INHALT.grund(lauf.inhalte().get(i));
            Grund ref = Referenz.grund(lauf.inhalte().get(i));
            // PROFILPRUEFUNG und der eigene Grund sind beide zulaessig, wo der Bestand ablehnt
            boolean ok = ref.name().equals(echt)
                    || (profilLeserLehntAb(lauf.inhalte().get(i)) && Grund.PROFILPRUEFUNG.name().equals(echt));
            if (!ok) {
                abw.add("Index " + i);
            }
        }
        assertTrue(abw.isEmpty(), "Abweichungen des Produkts: " + abw.size());
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_katalogUndMutationen() {
        List<String> beschreibung = new ArrayList<>();
        List<byte[]> inhalte = new ArrayList<>();
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            TreeSet<String> gemeint = new TreeSet<>();
            f.gemeint().forEach(g -> gemeint.add(g.name()));
            beschreibung.add(f.id() + "|" + gemeint + "|" + f.mitMarke());
            inhalte.add(f.inhalt());
        }
        List<String> abw = new ArrayList<>();
        String b = BegriffePruefstand.sha256Ueber(beschreibung);
        if (!SIEGEL_KATALOG_FAELLE.equals(b)) {
            abw.add("Katalog Faelle, gemessen " + b);
        }
        String i = BegriffePruefstand.sha256Bytes(inhalte);
        if (!SIEGEL_KATALOG_INHALTE.equals(i)) {
            abw.add("Katalog Inhalte, gemessen " + i);
        }
        String m = BegriffePruefstand.sha256Bytes(BegriffeInhaltMutationen.lauf().inhalte());
        if (!SIEGEL_MUTATIONEN.equals(m)) {
            abw.add("Mutationen, gemessen " + m);
        }
        assertTrue(abw.isEmpty(), "Siegel weichen ab: " + abw);
    }
}
