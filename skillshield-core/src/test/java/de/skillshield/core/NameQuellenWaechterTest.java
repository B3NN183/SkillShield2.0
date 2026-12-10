package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.NamePruefstand.Status;
import de.skillshield.core.NamePruefstand.Ticket;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Waechter der Freischaltung (Plan personennamen-erkennung, Kapitel 6.6 und 7.3, T-2): Jede Quelle hat in
 * {@link NamePruefstand#QUELLEN_STATUS} einen Status {@code AUS} (noch nicht gebaut), {@code AKTIV} oder
 * {@code ENTFALLEN} (nach D-19 abgeschaltet). Ueber alle Korpora (Negativkorpus, Grenzfaelle, Positivkorpus,
 * Ticket-Korpus, bei freigeschaltetem Hold-out auch dieser) und die ersten 20 000 Texte je Generator darf kein Fund
 * eine Quelle tragen, deren Status nicht {@code AKTIV} ist. Der Hold-out darf nur freigeschaltet werden
 * ({@link NameHoldoutTest#FREIGESCHALTET}), wenn keine Quelle mehr den Status {@code AUS} hat. Gegenproben mit
 * eigenen Statustabellen belegen, dass der Waechter anschlaegt. Meldungen nennen nur Menge, Index und Quelle (der
 * Name der Quelle ist ein Bezeichner aus D-3), nie einen Text.
 *
 * <p>Die Pruefung "Menge der Produktkonstanten gleich Menge {@code AKTIV}" folgt in T-6 (Plan 6.6), wenn die
 * Produktkonstanten feststehen. Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3): nur der Status darf sich aendern.
 */
class NameQuellenWaechterTest {

    private static final int GENERATOR_TEXTE = 20_000;

    /** Verstoesse: je Menge und Index die Quelle eines Fundes, deren Status nicht {@code AKTIV} ist. */
    static List<String> verstoesse(Function<String, List<Finding>> scan, Map<String, List<String>> mengen,
            Map<String, Status> status) {
        List<String> meldungen = new ArrayList<>();
        for (Map.Entry<String, List<String>> menge : mengen.entrySet()) {
            List<String> texte = menge.getValue();
            for (int i = 0; i < texte.size(); i++) {
                for (Finding f : NamePruefstand.nameFunde(scan.apply(texte.get(i)))) {
                    if (status.get(f.source()) != Status.AKTIV) {
                        meldungen.add(menge.getKey() + "[" + i + "]: Quelle " + f.source() + " hat den Status "
                                + status.get(f.source()));
                    }
                }
            }
        }
        return meldungen;
    }

    /** {@code true}, wenn die Freischaltung des Hold-out nach der Regel erlaubt ist. */
    static boolean holdoutFreischaltungErlaubt(boolean freigeschaltet, Map<String, Status> status) {
        return !freigeschaltet || !status.containsValue(Status.AUS);
    }

    private static Map<String, List<String>> alleMengen() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("negativkorpus", NamePruefstand.negativSaetze());
        m.put("grenzfaelle", NamePruefstand.grenzfaelle());
        List<String> positiv = new ArrayList<>();
        NamePositivKorpus.faelle().forEach(f -> positiv.add(f.text()));
        m.put("positivkorpus", positiv);
        List<String> tickets = new ArrayList<>();
        for (Ticket t : NamePruefstand.tickets()) {
            tickets.add(t.text());
        }
        m.put("ticketkorpus", tickets);
        if (NameHoldoutTest.FREIGESCHALTET) {
            m.put("holdout", NamePruefstand.holdoutSaetze());
        }
        m.put("wortlauf", NameNegativGenerator.wortlauf().texte().subList(0, GENERATOR_TEXTE));
        m.put("verletztlauf", NameNegativGenerator.verletztlauf().texte().subList(0, GENERATOR_TEXTE));
        List<String> positivLauf = new ArrayList<>(GENERATOR_TEXTE);
        NamePositivGenerator.lauf().texte().subList(0, GENERATOR_TEXTE).forEach(t -> positivLauf.add(t.text()));
        m.put("positivlauf", positivLauf);
        return m;
    }

    // ------------------------------------------------------------------ die Tabelle

    @Test
    void statustabelle_hatGenauDieFuenfQuellen_mitGueltigenWerten() {
        assertEquals(NamePruefstand.QUELLEN, List.copyOf(NamePruefstand.QUELLEN_STATUS.keySet()));
        assertEquals(List.of("name-anrede", "name-rolle", "name-von", "name-signatur", "name-gruss"),
                NamePruefstand.QUELLEN);
        assertEquals(de.skillshield.core.recognizer.NameStand.QUELLEN, NamePruefstand.QUELLEN,
                "gleiche Liste wie die eingefrorene Kopie in NameStand");
        for (Status s : NamePruefstand.QUELLEN_STATUS.values()) {
            assertTrue(s == Status.AUS || s == Status.AKTIV || s == Status.ENTFALLEN);
        }
    }

    @Test
    void statustabelle_istUnveraenderlich() {
        assertThrows(UnsupportedOperationException.class,
                () -> NamePruefstand.QUELLEN_STATUS.put("name-anrede", Status.AKTIV),
                "die Tabelle darf zur Laufzeit nicht veraenderbar sein");
    }

    // ------------------------------------------------------------------ der Waechter selbst

    @Test
    void keinFund_einerNichtAktivenQuelle_inKorporaUndGeneratoren() {
        assertEquals(List.of(), verstoesse(NamePruefstand.standard(), alleMengen(), NamePruefstand.QUELLEN_STATUS),
                "Funde nicht aktiver Quellen");
    }

    @Test
    void holdoutSperre_nurFreischaltenWennKeineQuelleAusIst() {
        assertTrue(holdoutFreischaltungErlaubt(NameHoldoutTest.FREIGESCHALTET, NamePruefstand.QUELLEN_STATUS),
                "Hold-out freigeschaltet, obwohl eine Quelle noch nicht gebaut ist");
    }

    // ------------------------------------------------------------------ Gegenproben

    private static Map<String, Status> status(Status anrede, Status rolle) {
        Map<String, Status> m = new LinkedHashMap<>();
        for (String q : NamePruefstand.QUELLEN) {
            m.put(q, Status.AUS);
        }
        m.put(NamePruefstand.Q_ANREDE, anrede);
        m.put(NamePruefstand.Q_ROLLE, rolle);
        return m;
    }

    private static Function<String, List<Finding>> findetMitQuelle(String quelle) {
        return text -> List.of(new Finding(NamePruefstand.NAME, text, 0, text.length(), 0.9, quelle));
    }

    @Test
    void gegenprobe_fundEinerAusenQuelle_wirdGemeldet() {
        Map<String, List<String>> mengen = Map.of("probe", List.of("a", "b"));
        List<String> v = verstoesse(findetMitQuelle(NamePruefstand.Q_ROLLE), mengen,
                status(Status.AKTIV, Status.AUS));
        assertEquals(2, v.size());
        assertTrue(v.get(0).startsWith("probe[0]: Quelle name-rolle"), "Menge, Index und Quelle");
    }

    @Test
    void gegenprobe_fundEinerEntfallenenQuelle_wirdGemeldet() {
        Map<String, List<String>> mengen = Map.of("probe", List.of("a"));
        assertEquals(1, verstoesse(findetMitQuelle(NamePruefstand.Q_ANREDE), mengen,
                status(Status.ENTFALLEN, Status.AKTIV)).size());
    }

    @Test
    void gegenprobe_fundEinerAktivenQuelle_undAndereFunde_werdenNichtGemeldet() {
        Map<String, List<String>> mengen = Map.of("probe", List.of("a", "b"));
        assertEquals(List.of(), verstoesse(findetMitQuelle(NamePruefstand.Q_ANREDE), mengen,
                status(Status.AKTIV, Status.AUS)));
        assertEquals(List.of(), verstoesse(text -> List.of(new Finding(FindingType.IP, text, 0, text.length(), 0.9,
                "ipv4")), mengen, status(Status.AUS, Status.AUS)), "ein Fund des Bestands zaehlt nicht");
        assertEquals(List.of(), verstoesse(text -> List.of(new Finding(NamePruefstand.NAME, text, 0, text.length(),
                0.9, "profil-wort")), mengen, status(Status.AUS, Status.AUS)), "Profil-Fund vom Typ NAME zaehlt nicht");
    }

    @Test
    void gegenprobe_holdoutSperre_schlaegtAn() {
        Map<String, Status> alleAus = status(Status.AUS, Status.AUS);
        assertFalse(holdoutFreischaltungErlaubt(true, alleAus), "freigeschaltet bei Status AUS");
        assertTrue(holdoutFreischaltungErlaubt(false, alleAus), "abgeschaltet ist immer erlaubt");
        Map<String, Status> alleAktiv = new LinkedHashMap<>();
        for (String q : NamePruefstand.QUELLEN) {
            alleAktiv.put(q, Status.AKTIV);
        }
        assertTrue(holdoutFreischaltungErlaubt(true, alleAktiv));
        alleAktiv.put(NamePruefstand.Q_GRUSS, Status.ENTFALLEN);
        assertTrue(holdoutFreischaltungErlaubt(true, alleAktiv), "eine entfallene Quelle blockiert nicht");
    }
}
