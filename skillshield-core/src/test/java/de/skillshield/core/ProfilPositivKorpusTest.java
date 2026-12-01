package de.skillshield.core;

import static de.skillshield.core.ProfilPruefstand.hex;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand des Positivkorpus (Plan profil-grundlage, Kapitel 7.2, T-2; Anforderung AK-43, AK-46, AK-47): Jeder Fall
 * des {@link ProfilPositivKorpus} liefert genau die erwarteten Profil-Funde mit Typ, Bereich, Originalwert, Quelle
 * und Konfidenz; die Pseudonymisierung ersetzt nur die Funde, die Rueckuebersetzung ist zeichengleich.
 *
 * <p>{@link #AKTIVE_KATEGORIEN} nennt die Kategorien, die gegen den echten Erkenner laufen: in T-2 keine (es gibt noch
 * keinen), ab T-4 {@code WORT}, {@code PRAEFIX} und {@code OPTION}, ab T-5 auch {@code MUSTER}. Bis dahin laufen alle
 * Faelle gegen den Referenz-Auswerter des Pruefstands. Die Gegenproben belegen, dass der Test anschlaegt: ein
 * Auswerter ohne Fund, einer mit allen Woertern, einer mit verschobenem Bereich und einer mit falscher Stufe
 * scheitern. Meldungen nennen nur Fall-IDs. Ab Abnahme von T-2 ist der Test eingefroren (Plan, Kapitel 6.3); erlaubt
 * sind danach nur das Freischalten von Kategorien und das Eintragen von Istwerten.
 */
class ProfilPositivKorpusTest {

    /** Kategorien, die gegen den echten Erkenner laufen (T-4: WORT, PRAEFIX, OPTION; T-5: dazu MUSTER). */
    static final Set<String> AKTIVE_KATEGORIEN = Set.of(ProfilPositivKorpus.WORT, ProfilPositivKorpus.PRAEFIX,
            ProfilPositivKorpus.OPTION, ProfilPositivKorpus.MUSTER);

    // ------------------------------------------------------------------ Istwerte und Siegel (eingefroren)

    static final int FAELLE_IST = 99;
    static final int FAELLE_WORT_IST = 26;
    static final int FAELLE_PRAEFIX_IST = 15;
    static final int FAELLE_OPTION_IST = 31;
    static final int FAELLE_MUSTER_IST = 27;
    static final int FAELLE_OHNE_FUND_IST = 29;
    static final int ERWARTETE_FUNDE_IST = 100;

    /**
     * SHA-256 ueber alle Faelle (ID, Kategorie, Profil, Text, Funde) in Gruppen zu acht Hexzeichen (siehe
     * {@code ProfilFehlalarmTest}: Ziffernfolgen ab neun Stellen meldet der Waechter).
     */
    static final String SIEGEL_POSITIVKORPUS = hex("005619c0", "aaf805d1", "0137cf74", "55702360", "7c07abb0",
            "76034c6b", "a9009c0f", "01fc7b9d");

    // ------------------------------------------------------------------ Pruefung

    private static byte[] bytes(ProfilPositivKorpus.Fall f) {
        return f.profil().getBytes(StandardCharsets.UTF_8);
    }

    /** Fall-IDs, bei denen die Profil-Funde der Scanfunktion nicht genau den erwarteten entsprechen. */
    static List<String> abweichungen(Function<byte[], Function<String, List<Finding>>> fabrik, Set<String> kategorien) {
        List<String> abweichungen = new ArrayList<>();
        for (ProfilPositivKorpus.Fall f : ProfilPositivKorpus.faelle()) {
            if (!kategorien.contains(f.kategorie())) {
                continue;
            }
            List<Finding> ist = new ArrayList<>();
            for (Finding g : fabrik.apply(bytes(f)).apply(f.text())) {
                if (g.source().startsWith(ProfilPruefstand.QUELLE_PRAEFIX)) {
                    ist.add(g);
                }
            }
            if (!ist.equals(f.funde())) {
                abweichungen.add(f.id());
            }
        }
        return abweichungen;
    }

    private static final Set<String> ALLE = Set.copyOf(ProfilPositivKorpus.KATEGORIEN);

    // ------------------------------------------------------------------ Aufbau

    @Test
    void korpus_aufbau_mindestens60Faelle_vierKategorien_idsEinmalig() {
        List<ProfilPositivKorpus.Fall> faelle = ProfilPositivKorpus.faelle();
        assertTrue(faelle.size() >= 60, "weniger als 60 Faelle: " + faelle.size());
        int ohneFund = (int) faelle.stream().filter(f -> f.funde().isEmpty()).count();
        int funde = faelle.stream().mapToInt(f -> f.funde().size()).sum();
        assertEquals(List.of(FAELLE_IST, FAELLE_WORT_IST, FAELLE_PRAEFIX_IST, FAELLE_OPTION_IST, FAELLE_MUSTER_IST,
                FAELLE_OHNE_FUND_IST, ERWARTETE_FUNDE_IST),
                List.of(faelle.size(), (int) zaehle(ProfilPositivKorpus.WORT),
                        (int) zaehle(ProfilPositivKorpus.PRAEFIX), (int) zaehle(ProfilPositivKorpus.OPTION),
                        (int) zaehle(ProfilPositivKorpus.MUSTER), ohneFund, funde), "Istwerte");
        Set<String> ids = new HashSet<>();
        for (ProfilPositivKorpus.Fall f : faelle) {
            assertTrue(ids.add(f.id()), "Fall-ID doppelt");
            assertTrue(f.id().startsWith(f.kategorie() + "-"), "ID passt nicht zur Kategorie: " + f.id());
            assertTrue(ALLE.contains(f.kategorie()), "unbekannte Kategorie: " + f.id());
        }
    }

    private static long zaehle(String kategorie) {
        return ProfilPositivKorpus.faelle().stream().filter(f -> f.kategorie().equals(kategorie)).count();
    }

    @Test
    void korpus_jederFall_hatAufsteigendeUeberlappungsfreieFundeMitPassendemOriginalwert() {
        for (ProfilPositivKorpus.Fall f : ProfilPositivKorpus.faelle()) {
            assertFalse(f.text().contains("<<") || f.text().contains(">>"), "Markierung im Text: " + f.id());
            int ende = 0;
            for (Finding g : f.funde()) {
                assertTrue(g.start() >= ende, "Funde ueberlappen oder nicht aufsteigend: " + f.id());
                assertTrue(f.text().substring(g.start(), g.end()).equals(g.originalValue()),
                        "Originalwert passt nicht: " + f.id());
                assertTrue(g.source().matches("profil-(wort|praefix|muster)"), "Quelle: " + f.id());
                ende = g.end();
            }
        }
    }

    @Test
    void korpus_deckt_jedeArtJedeOptionUndOptionskombinationen() {
        List<ProfilPositivKorpus.Fall> faelle = ProfilPositivKorpus.faelle();
        String alleProfile = String.join("\n", faelle.stream().map(ProfilPositivKorpus.Fall::profil).toList());
        for (String zeile : List.of("wort = ", "praefix = ", "muster = ", "stufe = sicher", "stufe = wahrscheinlich",
                "stufe = fraglich", "kontext = ", "schreibweise = egal", "schreibweise = gross", "ausser = ")) {
            assertTrue(alleProfile.contains(zeile), "Profilzeile fehlt in allen Faellen: " + zeile.length());
        }
        // genau (Vorgabe) und wahrscheinlich (Vorgabe) ohne eigene Zeile: Faelle ohne die Option
        assertTrue(faelle.stream().anyMatch(f -> f.id().equals("OPTION-04")), "Vorgabe der Stufe");
        assertTrue(faelle.stream().anyMatch(f -> f.profil().contains("kontext = ") && f.profil().contains("stufe = ")
                && f.profil().contains("schreibweise = gross") && f.profil().contains("ausser = ")),
                "Kombination aller vier Optionen");
        Set<String> quellen = new HashSet<>();
        Set<String> stufen = new HashSet<>();
        for (ProfilPositivKorpus.Fall f : faelle) {
            for (Finding g : f.funde()) {
                quellen.add(g.source());
                stufen.add(String.valueOf(g.confidence()));
            }
        }
        assertEquals(Set.of("profil-wort", "profil-praefix", "profil-muster"), quellen);
        assertEquals(Set.of("0.95", "0.8", "0.5"), stufen);
        long mehrereFunde = faelle.stream().filter(f -> f.funde().size() >= 2).count();
        assertTrue(mehrereFunde >= 10, "zu wenige Faelle mit mehreren Funden: " + mehrereFunde);
        long ohneFund = faelle.stream().filter(f -> f.funde().isEmpty()).count();
        assertTrue(ohneFund >= 10, "zu wenige Grenzfaelle ohne Fund: " + ohneFund);
    }

    @Test
    void korpus_profileHabenEinenKopfUndZeilenHoechstens512Zeichen() {
        for (ProfilPositivKorpus.Fall f : ProfilPositivKorpus.faelle()) {
            assertTrue(f.profil().startsWith("profil-version = 1\n") || f.profil().startsWith("# "),
                    "Kopf fehlt: " + f.id());
            for (String zeile : f.profil().split("\n", -1)) {
                assertTrue(zeile.codePointCount(0, zeile.length()) <= 512, "Zeile zu lang: " + f.id());
            }
        }
    }

    @Test
    void fall_toString_nenntNurDieId() {
        ProfilPositivKorpus.Fall f = ProfilPositivKorpus.faelle().get(0);
        assertEquals("Fall[" + f.id() + "]", f.toString());
        assertFalse(f.toString().contains("ArvisPro"));
    }

    // ------------------------------------------------------------------ Funde: Referenz und echter Erkenner

    @Test
    void faelle_referenzAuswerter_liefertGenauDieErwartetenFunde() {
        assertEquals(List.of(), abweichungen(ProfilPruefstand.REFERENZ, ALLE));
    }

    @Test
    void faelle_echterErkenner_aktiveKategorienLiefernGenauDieErwartetenFunde() {
        if (ProfilPruefstand.ECHT == null) {
            assertTrue(AKTIVE_KATEGORIEN.isEmpty(), "Kategorien aktiv, aber kein echter Erkenner");
            return;
        }
        // Mit echtem Erkenner darf der Test nicht still ueberspringen: mindestens eine bekannte Kategorie aktiv
        assertFalse(AKTIVE_KATEGORIEN.isEmpty(), "echter Erkenner vorhanden, aber keine Kategorie aktiv");
        assertTrue(ALLE.containsAll(AKTIVE_KATEGORIEN), "unbekannte Kategorie in AKTIVE_KATEGORIEN");
        assertEquals(List.of(), abweichungen(ProfilPruefstand.ECHT, AKTIVE_KATEGORIEN));
    }

    // ------------------------------------------------------------------ Roundtrip (AK-46, AK-47)

    @Test
    void roundtrip_ersetztNurDieFunde_rueckuebersetzungIstZeichengleich() {
        for (ProfilPositivKorpus.Fall f : ProfilPositivKorpus.faelle()) {
            PseudonymizationResult p = new Pseudonymizer().pseudonymize(f.text(), f.funde());
            String zurueck = new Reidentifier().restore(p.text(), p.mapping()).text();
            assertTrue(f.text().equals(zurueck), "Roundtrip nicht zeichengleich: " + f.id());
            if (f.funde().isEmpty()) {
                assertTrue(f.text().equals(p.text()), "Text ohne Fund wurde veraendert: " + f.id());
            } else {
                assertFalse(f.text().equals(p.text()), "Text mit Fund blieb unveraendert: " + f.id());
                // Strukturerhaltung: Text vor dem ersten und hinter dem letzten Fund bleibt byte-gleich
                Finding erster = f.funde().get(0);
                Finding letzter = f.funde().get(f.funde().size() - 1);
                assertTrue(p.text().startsWith(f.text().substring(0, erster.start())), "Anfang: " + f.id());
                assertTrue(p.text().endsWith(f.text().substring(letzter.end())), "Ende: " + f.id());
                assertTrue(p.text().contains("[[" + erster.type().name() + "_"), "Platzhalter: " + f.id());
            }
        }
    }

    // ------------------------------------------------------------------ Gegenproben

    private static long faelleMitFund() {
        return ProfilPositivKorpus.faelle().stream().filter(f -> !f.funde().isEmpty()).count();
    }

    @Test
    void gegenprobe_auswerterOhneFund_scheitertBeiJedemFallMitErwartetemFund() {
        Function<byte[], Function<String, List<Finding>>> nichts = profil -> text -> List.of();
        assertEquals(faelleMitFund(), abweichungen(nichts, ALLE).size());
    }

    @Test
    void gegenprobe_allesIstFund_scheitertInNahezuAllenFaellen() {
        Function<byte[], Function<String, List<Finding>>> alles = profil -> text -> {
            List<Finding> funde = new ArrayList<>();
            for (int[] w : ProfilPruefstand.Referenz.woerter(text)) {
                funde.add(new Finding(new FindingType("ALLES"), text.substring(w[0], w[1]), w[0], w[1], 0.8,
                        "profil-wort"));
            }
            return funde;
        };
        // Bestehen kann er nur Faelle ohne jedes Wort (leerer Text, nur Leerraum oder Bindestriche) und Zufallstreffer
        assertTrue(10 * abweichungen(alles, ALLE).size() >= 9 * ProfilPositivKorpus.faelle().size(),
                "der Auswerter 'alles ist Fund' besteht zu viele Faelle");
    }

    @Test
    void gegenprobe_verschobenerBereich_scheitertBeiJedemFallMitFund() {
        Function<byte[], Function<String, List<Finding>>> verschoben = profil -> {
            Function<String, List<Finding>> richtig = ProfilPruefstand.REFERENZ.apply(profil);
            return text -> {
                List<Finding> neu = new ArrayList<>();
                for (Finding g : richtig.apply(text)) {
                    int von = g.end() < text.length() ? g.start() + 1 : Math.max(g.start() - 1, 0);
                    int bis = g.end() < text.length() ? g.end() + 1 : g.end() - 1;
                    neu.add(new Finding(g.type(), text.substring(von, bis), von, bis, g.confidence(), g.source()));
                }
                return neu;
            };
        };
        assertEquals(faelleMitFund(), abweichungen(verschoben, ALLE).size());
    }

    @Test
    void gegenprobe_falscheStufeOderQuelleOderTyp_scheitertBeiJedemFallMitFund() {
        List<Function<Finding, Finding>> aenderungen = List.of(
                g -> new Finding(g.type(), g.originalValue(), g.start(), g.end(), 0.97, g.source()),
                g -> new Finding(g.type(), g.originalValue(), g.start(), g.end(), g.confidence(), "profil-andere"),
                g -> new Finding(new FindingType("ANDERER"), g.originalValue(), g.start(), g.end(), g.confidence(),
                        g.source()));
        for (Function<Finding, Finding> aenderung : aenderungen) {
            Function<byte[], Function<String, List<Finding>>> fabrik = profil -> {
                Function<String, List<Finding>> richtig = ProfilPruefstand.REFERENZ.apply(profil);
                return text -> richtig.apply(text).stream().map(aenderung).toList();
            };
            assertEquals(faelleMitFund(), abweichungen(fabrik, ALLE).size());
        }
    }

    @Test
    void gegenprobe_zusaetzlicherFund_scheitertBeiFaellenOhneErwartetenFund() {
        Function<byte[], Function<String, List<Finding>>> mehr = profil -> text -> {
            List<Finding> funde = new ArrayList<>(ProfilPruefstand.REFERENZ.apply(profil).apply(text));
            if (!text.isEmpty()) {
                funde.add(new Finding(new FindingType("EXTRA"), text.substring(0, 1), 0, 1, 0.8, "profil-wort"));
            }
            return funde;
        };
        long nichtLeer = ProfilPositivKorpus.faelle().stream().filter(f -> !f.text().isEmpty()).count();
        assertEquals(nichtLeer, abweichungen(mehr, ALLE).size());
    }

    // ------------------------------------------------------------------ Marke (Plan 6.1)

    /** Die Marke steht nur in Testcode; sie darf in keiner Meldung und keinem toString() auftauchen. */
    static final String MARKE = "ProfilMarke7Q";

    @Test
    void marke_erscheintInKeinemToStringUndKeinerAusnahme() {
        String profil = "profil-version = 1\nprofil-name = Test-KV\n[TEST]\nwort = " + MARKE + "\n";
        ProfilPositivKorpus.Fall fall = new ProfilPositivKorpus.Fall("MARKE-01", ProfilPositivKorpus.WORT, profil,
                "Der Text mit " + MARKE + " darin", List.of());
        assertFalse(fall.toString().contains(MARKE), "Fall.toString");
        assertFalse(new ProfilPositivKorpus.E(MARKE, "wort", "sicher").toString().contains(MARKE), "E.toString");
        assertFalse(new ProfilGrenzlastEingaben.Eingabe(MARKE.substring(0, 4), MARKE, 0, profil, null, 0)
                .toString().contains(MARKE), "Eingabe.toString");
        // Fehlerhafte Profile mit der Marke in der fehlerhaften Zeile: die Ausnahme nennt sie nicht
        List<String> kaputt = List.of(
                "[TEST]\n" + MARKE + "\n",
                "[TEST]\n" + MARKE + " = Abc\n",
                "[TEST]\nstufe = " + MARKE + "\nwort = Abc\n");
        for (int i = 0; i < kaputt.size(); i++) {
            String p = kaputt.get(i);
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> ProfilPruefstand.Referenz.lesen(p).funde("Abc und " + MARKE), "Fall " + i);
            assertFalse(String.valueOf(e.getMessage()).contains(MARKE), "Meldung enthaelt die Marke, Fall " + i);
            assertNull(e.getCause(), "Ursache, Fall " + i);
        }
    }

    // ------------------------------------------------------------------ Siegel

    private static List<String> beschreibung() {
        List<String> teile = new ArrayList<>();
        for (ProfilPositivKorpus.Fall f : ProfilPositivKorpus.faelle()) {
            StringBuilder b = new StringBuilder(f.id()).append('|').append(f.kategorie()).append('|')
                    .append(f.profil()).append('|').append(f.text());
            for (Finding g : f.funde()) {
                b.append('|').append(g.type().name()).append(',').append(g.start()).append(',').append(g.end())
                        .append(',').append(g.confidence()).append(',').append(g.source());
            }
            teile.add(b.toString());
        }
        return teile;
    }

    @Test
    void siegel_positivkorpusIstEingefroren() {
        assertEquals(SIEGEL_POSITIVKORPUS, ProfilPruefstand.sha256Ueber(beschreibung()), "Siegel des Positivkorpus");
    }

    @Test
    void siegel_selbsttest_eineAenderungFaelltAuf() {
        List<String> teile = beschreibung();
        String siegel = ProfilPruefstand.sha256Ueber(teile);
        List<String> geaendert = new ArrayList<>(teile);
        geaendert.set(0, geaendert.get(0) + "x");
        assertNotEquals(siegel, ProfilPruefstand.sha256Ueber(geaendert));
        assertNotEquals(siegel, ProfilPruefstand.sha256Ueber(teile.subList(1, teile.size())));
    }
}
