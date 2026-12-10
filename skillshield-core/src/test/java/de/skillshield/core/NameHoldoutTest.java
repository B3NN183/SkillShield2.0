package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Hold-out der Personennamen-Erkennung (Plan personennamen-erkennung, Kapitel 7.3, T-2; Anforderung AK-20):
 * mindestens 100 Saetze der Kategorien a, c, d, f und i, getrennt vom Negativkorpus ({@code name/holdout.txt}, eigenes
 * Siegel). Er wird erst nach Fertigstellung der Regeln gegen den Scanner gerechnet: Der Test gegen {@code standard()}
 * ist bis T-5 abgeschaltet ({@link #FREIGESCHALTET}); {@code NameQuellenWaechterTest} haelt fest, dass die Konstante
 * nur umgestellt werden darf, wenn keine Quelle mehr den Status {@code AUS} hat (also erst in T-5). Die Trennung ist
 * organisatorisch: Wer in T-3 bis T-5 Regeln oder Ausnahmeliste schreibt, oeffnet die Datei nicht; reviewer prueft,
 * dass keine Ergaenzung der Ausnahmeliste ein Wort nur aus dem Hold-out enthaelt.
 *
 * <p>Die Tests dieser Klasse, die den Korpus nur gegen den Plan pruefen (Aufbau, Referenzlesung, Gegenproben, Siegel),
 * laufen immer; sie zeigen keinen Satz und rechnen keinen Scanner. Meldungen nennen nur Kategorie, Index und Zahlen.
 * Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3).
 */
class NameHoldoutTest {

    /**
     * Sperre des Hold-out-Laufs gegen den Scanner. In T-5 auf {@code true} gestellt, nachdem alle fuenf Quellen
     * gebaut sind (Status nicht mehr {@code AUS}) und die Regeln fertig waren; bis T-4 war der Lauf abgeschaltet. Der
     * Hold-out wurde zum Nachstellen der Regeln nie benutzt.
     */
    static final boolean FREIGESCHALTET = true;

    /** Siegel der Datei {@code holdout.txt} (LF-normalisiert, UTF-8). */
    static final String SIEGEL_HOLDOUT = "6ee8d3fe";

    /** Zahl der Saetze und Saetze je Kategorie (Istwerte, Reihenfolge {@link NamePruefstand#HOLDOUT_KATEGORIEN}). */
    static final int SAETZE_IST = 149;
    static final List<Integer> KATEGORIE_SAETZE_IST = List.of(29, 30, 35, 25, 30);

    // ------------------------------------------------------------------ Aufbau

    @Test
    void aufbau_mindestens100Saetze_fuenfKategorien_einmalig_getrenntVomNegativkorpus() {
        Map<String, List<String>> korpus = NamePruefstand.holdout();
        List<String> alle = NamePruefstand.holdoutSaetze();
        assertTrue(alle.size() >= 100, "weniger als 100 Saetze: " + alle.size());
        assertEquals(NamePruefstand.HOLDOUT_KATEGORIEN, List.copyOf(korpus.keySet()), "Kategorien in Reihenfolge");
        List<Integer> jeKategorie = new ArrayList<>();
        for (String kategorie : NamePruefstand.HOLDOUT_KATEGORIEN) {
            int n = korpus.get(kategorie).size();
            assertTrue(n >= 20, "weniger als 20 Saetze in " + kategorie + ": " + n);
            jeKategorie.add(n);
        }
        Set<String> einmalig = new LinkedHashSet<>(alle);
        assertEquals(alle.size(), einmalig.size(), "doppelte Saetze im Hold-out");
        Set<String> negativ = new HashSet<>(NamePruefstand.negativSaetze());
        for (int i = 0; i < alle.size(); i++) {
            String satz = alle.get(i);
            assertFalse(negativ.contains(satz), "Satz auch im Negativkorpus, Index " + i);
            assertFalse(satz.isBlank(), "leerer Satz, Index " + i);
            assertEquals(satz.strip().length(), satz.length(), "Leerraum am Rand, Index " + i);
            assertFalse(satz.contains("{{"), "Markierung im Hold-out, Index " + i);
        }
        assertAll(() -> assertEquals(SAETZE_IST, alle.size(), "Istwert der Satzzahl"),
                () -> assertEquals(KATEGORIE_SAETZE_IST, jeKategorie, "Istwerte je Kategorie"));
    }

    @Test
    void aufbau_dieKategorienSindEineTeilmengeDesNegativkorpus() {
        assertTrue(NamePruefstand.NEGATIV_KATEGORIEN.containsAll(NamePruefstand.HOLDOUT_KATEGORIEN));
        assertEquals(List.of("AUSLOESER_FACHTEXT", "KENNUNGEN", "ROLLENFORM", "FLIESSTEXT", "DATUM_WOCHENTAG"),
                NamePruefstand.HOLDOUT_KATEGORIEN, "Kategorien a, c, d, f und i der Anforderung");
    }

    // ------------------------------------------------------------------ Referenz: der Korpus gegen den Plan

    @Test
    void referenz_findetImHoldoutNichts_auchMitEngererForm() {
        List<String> alle = NamePruefstand.holdoutSaetze();
        for (int i = 0; i < alle.size(); i++) {
            assertEquals(0, NamePruefstand.referenz(alle.get(i)).size(), "Referenz trifft, Index " + i);
            assertEquals(0, NamePruefstand.referenz(alle.get(i), true).size(), "Referenz (E-2) trifft, Index " + i);
        }
    }

    @Test
    void gegenprobe_alleSindFund_trifftJedenSatz_nichtsTrifftKeinen() {
        List<String> saetze = NamePruefstand.holdoutSaetze();
        Function<String, List<Finding>> immer = text -> List.of(new Finding(NamePruefstand.NAME, text, 0,
                text.length(), 0.9, NamePruefstand.Q_GRUSS));
        assertEquals(saetze.size(), NamePruefstand.treffer(immer, saetze).size());
        assertEquals(0, NamePruefstand.treffer(text -> List.of(), saetze).size());
        assertEquals(0, NamePruefstand.treffer(text -> List.of(new Finding(FindingType.IP, text, 0, text.length(),
                0.9, "ipv4")), saetze).size());
        List<String> mitName = new ArrayList<>(saetze);
        mitName.add("Melder: " + SynthetischeNamen.ANNA_BEISPIELFRAU);
        assertEquals(List.of(saetze.size()), NamePruefstand.treffer(NamePruefstand.orakel(), mitName));
    }

    // ------------------------------------------------------------------ Sperre und Lauf gegen den Scanner

    @Test
    void sperre_freischaltungNurWennKeineQuelleAusIst() {
        // dieselbe Regel prueft NameQuellenWaechterTest; hier bleibt sie neben der Konstanten sichtbar
        assertTrue(!FREIGESCHALTET || !NamePruefstand.QUELLEN_STATUS.containsValue(NamePruefstand.Status.AUS),
                "Hold-out darf erst freigeschaltet werden, wenn alle Quellen gebaut sind (T-5)");
    }

    @Test
    void holdout_standard_keinFundDiesesFeatures_nurWennFreigeschaltet() {
        Assumptions.assumeTrue(FREIGESCHALTET, "Hold-out bis T-5 abgeschaltet (Plan 7.3)");
        assertEquals(List.of(), NamePruefstand.treffer(NamePruefstand.standard(), NamePruefstand.holdoutSaetze()),
                "Treffer im Hold-out (Indizes)");
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_holdout() {
        assertEquals(SIEGEL_HOLDOUT, NamePruefstand.siegel(NamePruefstand.korpusText("holdout.txt")),
                "Siegel des Hold-out");
        String negativ = NamePruefstand.siegel(NamePruefstand.korpusText("negativkorpus.txt"));
        assertFalse(negativ.equals(NamePruefstand.siegel(NamePruefstand.korpusText("holdout.txt"))),
                "eigenes Siegel");
    }
}
