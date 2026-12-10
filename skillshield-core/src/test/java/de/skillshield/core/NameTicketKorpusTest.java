package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.NamePruefstand.Markierung;
import de.skillshield.core.NamePruefstand.Status;
import de.skillshield.core.NamePruefstand.Ticket;
import de.skillshield.core.model.Finding;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand des gemischten Ticket-Korpus (Plan personennamen-erkennung, Kapitel 7.3, T-2; Anforderung AK-24):
 * mindestens 300 synthetische Tickets (Betreff, Melderzeile, Beschreibung, Loesung, Gruss), mindestens 60 davon
 * einzeln geschrieben, der Rest aus Bausteinen kombiniert und als Datei eingefroren ({@code name/ticketkorpus.txt}).
 * Markierung im Text: {@code N} mit Quelle und Name = an dieser Stelle muss genau dieser Fund mit dieser Quelle
 * entstehen; {@code F} mit Name = freistehender Name ohne Ausloeser (kein Fund, wird nur gezaehlt).
 *
 * <p><b>Bericht je Quelle</b> ({@link #statistik(Function, List)}): richtig (Fund genau am markierten Namen, gleiche
 * Quelle), Fehlalarm (Fund, der keinen markierten Namen trifft oder ueber ihn hinausreicht), uebersehen (kein Fund am
 * markierten Namen), teilweise uebersehen (Fund nur ueber einen Teil des Namens). Dazu die Zahl der freistehenden
 * Namen. Gegen {@code standard()} gilt fuer jede Quelle mit Status {@code AKTIV}: 0 Fehlalarme, 0 uebersehen, 0
 * teilweise (Anforderung AK-24, Plan 6.6); fuer eine Quelle, die nicht {@code AKTIV} ist, darf kein Fund ihrer Quelle
 * entstehen. Die Referenzlesung ({@link NamePruefstand#referenz(String, boolean)}) mit der engeren Form E-2 liefert
 * genau die Markierungen (das prueft den Korpus gegen den Plan); die Basislesung ohne E-2 meldet die bewusst
 * enthaltenen Hauptwoerter direkt hinter einem einzelnen Nachnamen als Fehlalarm (Istwert, siehe unten). Der
 * Bericht entsteht in {@code target/name-ticketkorpus-bericht.txt} (nur Zahlen). Meldungen nennen nur Ticket-ID und
 * Zahlen, nie einen Text. Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3).
 */
class NameTicketKorpusTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    static final String SIEGEL_TICKETKORPUS = "dae2368b";

    /** Zahl der Tickets, davon einzeln geschrieben (Istwerte). */
    static final int TICKETS_IST = 302;
    static final int EINZELN_IST = 62;

    /** N-Markierungen je Quelle in der Reihenfolge von D-3 und Zahl der freistehenden Namen (Istwerte). */
    static final List<Integer> MARKIERUNGEN_JE_QUELLE_IST = List.of(95, 97, 52, 152, 59);
    static final int FREISTEHEND_IST = 127;

    /** Fehlalarme der Basislesung ohne E-2 (Istwert): die Hauptwoerter direkt hinter einem einzelnen Nachnamen. */
    static final int BASIS_FEHLALARME_IST = 35;

    /** Stellen im Korpus mit einem Ausloeser ohne Namen (Istwert, nach der Ausloeserliste des Waechters). */
    static final int AUSLOESER_OHNE_NAMEN_IST = 167;

    // ------------------------------------------------------------------ Statistik

    /** Zaehler je Quelle: richtig, Fehlalarm, uebersehen, teilweise uebersehen. */
    static final int RICHTIG = 0;
    static final int FEHLALARM = 1;
    static final int UEBERSEHEN = 2;
    static final int TEILWEISE = 3;

    /** Der Bericht je Quelle (Reihenfolge von D-3) fuer eine Scanfunktion. */
    static Map<String, int[]> statistik(Function<String, List<Finding>> scan, List<Ticket> tickets) {
        Map<String, int[]> m = new LinkedHashMap<>();
        for (String q : NamePruefstand.QUELLEN) {
            m.put(q, new int[4]);
        }
        for (Ticket t : tickets) {
            List<Finding> funde = NamePruefstand.nameFunde(scan.apply(t.text()));
            List<Markierung> marken = t.markierungen().stream().filter(k -> !k.frei()).toList();
            boolean[] gefunden = new boolean[marken.size()];
            for (Finding f : funde) {
                int erster = -1;
                for (int i = 0; i < marken.size(); i++) {
                    Markierung k = marken.get(i);
                    if (f.start() < k.ende() && f.end() > k.start()) {
                        erster = i;
                        break;
                    }
                }
                if (erster < 0) {
                    m.get(f.source())[FEHLALARM]++;
                    continue;
                }
                Markierung k = marken.get(erster);
                if (f.start() == k.start() && f.end() == k.ende() && f.source().equals(k.quelle())) {
                    m.get(k.quelle())[RICHTIG]++;
                    gefunden[erster] = true;
                } else if (f.start() < k.start() || f.end() > k.ende()) {
                    m.get(f.source())[FEHLALARM]++;
                } else {
                    m.get(k.quelle())[TEILWEISE]++;
                    gefunden[erster] = true;
                }
            }
            for (int i = 0; i < marken.size(); i++) {
                if (!gefunden[i]) {
                    m.get(marken.get(i).quelle())[UEBERSEHEN]++;
                }
            }
        }
        return m;
    }

    private static int summe(Map<String, int[]> m, int index) {
        int s = 0;
        for (int[] z : m.values()) {
            s += z[index];
        }
        return s;
    }

    private static List<Markierung> marken(List<Ticket> tickets, boolean frei) {
        List<Markierung> liste = new ArrayList<>();
        for (Ticket t : tickets) {
            for (Markierung k : t.markierungen()) {
                if (k.frei() == frei) {
                    liste.add(k);
                }
            }
        }
        return liste;
    }

    private static String wert(Ticket t, Markierung k) {
        return t.text().substring(k.start(), k.ende());
    }

    /** Die IDs der Tickets, in denen die Funde dieses Features nicht genau die N-Markierungen sind. */
    private static List<String> abweichungen(List<Ticket> tickets, Function<String, List<Finding>> scan) {
        List<String> ids = new ArrayList<>();
        for (Ticket t : tickets) {
            List<Finding> funde = NamePruefstand.nameFunde(scan.apply(t.text()));
            List<Finding> erwartet = new ArrayList<>();
            for (Markierung k : t.markierungen()) {
                if (!k.frei()) {
                    double konf = konfidenz(t, k);
                    erwartet.add(new Finding(NamePruefstand.NAME, wert(t, k), k.start(), k.ende(), konf,
                            k.quelle()));
                }
            }
            if (!funde.equals(erwartet)) {
                ids.add(t.id());
            }
        }
        return ids;
    }

    /** Die Konfidenz der Referenz fuer eine Markierung (die Anrede kennt 0,90 und fuer Kollege 0,85). */
    private static double konfidenz(Ticket t, Markierung k) {
        String davor = t.text().substring(Math.max(0, k.start() - 12), k.start()).toLowerCase(java.util.Locale.ROOT);
        boolean kollege = k.quelle().equals(NamePruefstand.Q_ANREDE) && davor.contains("kolleg");
        return NamePruefstand.konfidenz(k.quelle(), kollege);
    }

    // ------------------------------------------------------------------ Aufbau

    @Test
    void korpus_aufbau_mindestzahlen() {
        List<Ticket> tickets = NamePruefstand.tickets();
        long einzeln = tickets.stream().filter(Ticket::einzeln).count();
        assertTrue(tickets.size() >= 300, "weniger als 300 Tickets: " + tickets.size());
        assertTrue(einzeln >= 60, "weniger als 60 einzeln geschriebene Tickets: " + einzeln);
        assertTrue(tickets.size() - einzeln >= 200, "zu wenige Tickets aus Bausteinen");
        List<Integer> jeQuelle = new ArrayList<>();
        for (String q : NamePruefstand.QUELLEN) {
            jeQuelle.add((int) marken(tickets, false).stream().filter(k -> k.quelle().equals(q)).count());
        }
        for (int n : jeQuelle) {
            assertTrue(n >= 20, "weniger als 20 Markierungen einer Quelle: " + n);
        }
        int frei = marken(tickets, true).size();
        assertAll(() -> assertEquals(TICKETS_IST, tickets.size(), "Istwert der Ticketzahl"),
                () -> assertEquals(EINZELN_IST, (int) einzeln, "Istwert der einzeln geschriebenen"),
                () -> assertEquals(MARKIERUNGEN_JE_QUELLE_IST, jeQuelle, "Istwerte je Quelle"),
                () -> assertEquals(FREISTEHEND_IST, frei, "Istwert der freistehenden Namen"));
        assertTrue(frei >= 100, "zu wenige freistehende Namen: " + frei);
    }

    @Test
    void korpus_idsEinmalig_ticketsEinmalig_jedesTicketHatBetreffUndLeerzeilenfreienAnfang() {
        List<Ticket> tickets = NamePruefstand.tickets();
        Set<String> ids = new HashSet<>();
        Set<String> texte = new HashSet<>();
        for (Ticket t : tickets) {
            assertTrue(ids.add(t.id()), "doppelte ID");
            assertTrue(texte.add(t.text()), "doppeltes Ticket, " + t.id());
            assertTrue(t.text().startsWith("Betreff: "), "Ticket ohne Betreff, " + t.id());
            assertFalse(t.text().isBlank());
            assertFalse(t.text().contains("{{") || t.text().contains("}}"), "Markierung nicht aufgeloest, "
                    + t.id());
        }
    }

    @Test
    void marken_gueltig_namenAusDenBausteinen_beiNHintereinemAusloeserDerQuelle() {
        for (Ticket t : NamePruefstand.tickets()) {
            Set<Integer> starts = new LinkedHashSet<>();
            Map<Integer, NamenWaechterTest.Art> arten = new LinkedHashMap<>();
            for (NamenWaechterTest.Stelle s : NamenWaechterTest.ausloeserIn(t.text())) {
                for (int w : NamenWaechterTest.namenStarts(t.text(), s)) {
                    starts.add(w);
                    arten.put(w, s.art());
                }
            }
            int davor = 0;
            for (Markierung k : t.markierungen()) {
                assertTrue(k.start() >= davor && k.start() < k.ende(), "Markierung ungueltig, " + t.id());
                davor = k.ende();
                String name = t.text().substring(k.start(), k.ende());
                for (String teil : name.replace(",", " ").split(" ")) {
                    boolean initiale = teil.length() == 2 && teil.endsWith(".");
                    if (!initiale && !SynthetischeNamen.PARTIKEL.contains(teil) && !teil.isEmpty()) {
                        assertTrue(NamenWaechterTest.istErlaubt(teil), "Name nicht aus den Bausteinen, " + t.id());
                    }
                }
                if (k.frei()) {
                    assertTrue(k.quelle().isEmpty());
                } else {
                    assertTrue(NamePruefstand.QUELLEN.contains(k.quelle()), "Quelle unbekannt, " + t.id());
                    assertTrue(starts.contains(k.start()), "N-Markierung steht nicht hinter einem Ausloeser, "
                            + t.id());
                    NamenWaechterTest.Art art = arten.get(k.start());
                    String erwartet = switch (art) {
                        case ANREDE, KOLLEGE -> NamePruefstand.Q_ANREDE;
                        case ROLLE -> NamePruefstand.Q_ROLLE;
                        case VON -> NamePruefstand.Q_VON;
                        case SIGNATUR -> NamePruefstand.Q_SIGNATUR;
                        default -> NamePruefstand.Q_GRUSS;
                    };
                    assertEquals(erwartet, k.quelle(), "Quelle passt nicht zum Ausloeser, " + t.id());
                }
            }
        }
    }

    @Test
    void korpus_enthaeltDieBewusstenFaelle_hauptwortHinterNachname_ausloeserOhneNamen_werkzeugTeamFirma() {
        List<Ticket> tickets = NamePruefstand.tickets();
        int hauptwort = 0;
        for (Ticket t : tickets) {
            for (Markierung k : t.markierungen()) {
                String rest = t.text().substring(k.ende());
                if (!k.frei() && rest.length() > 2 && rest.charAt(0) == ' ' && Character.isUpperCase(rest.charAt(1))
                        && !wert(t, k).contains(" ")) {
                    hauptwort++;
                }
            }
        }
        int ohneNamen = 0;
        int ausnahmeDahinter = 0;
        for (Ticket t : tickets) {
            Set<Integer> markStart = new HashSet<>();
            t.markierungen().forEach(k -> markStart.add(k.start()));
            for (NamenWaechterTest.Stelle s : NamenWaechterTest.ausloeserIn(t.text())) {
                List<Integer> starts = NamenWaechterTest.namenStarts(t.text(), s);
                boolean mitName = starts.stream().anyMatch(markStart::contains);
                if (!mitName) {
                    ohneNamen++;
                    for (int w : starts) {
                        int e = NamenWaechterTest.wortEnde(t.text(), w);
                        if (NamePruefstand.AUSNAHMEN.stream().anyMatch(a -> NamePruefstand.falte(a)
                                .equals(NamePruefstand.falte(t.text().substring(w, e))))) {
                            ausnahmeDahinter++;
                        }
                    }
                }
            }
        }
        assertTrue(hauptwort >= 20, "Hauptwoerter hinter einem Nachnamen: " + hauptwort);
        assertTrue(ohneNamen >= 100, "Ausloeser ohne Namen: " + ohneNamen);
        assertTrue(ausnahmeDahinter >= 20, "Ausnahmewoerter hinter Ausloesern: " + ausnahmeDahinter);
        assertEquals(AUSLOESER_OHNE_NAMEN_IST, ohneNamen, "Istwert der Ausloeser ohne Namen");
    }

    @Test
    void alt_deckeKeineNMarkierungAb() {
        for (Ticket t : NamePruefstand.tickets()) {
            for (Finding a : de.skillshield.core.recognizer.TextScannerStandName.ALT.scan(t.text())) {
                for (Markierung k : t.markierungen()) {
                    assertTrue(k.frei() || a.end() <= k.start() || a.start() >= k.ende(),
                            "ALT ueberdeckt eine Markierung, " + t.id());
                }
            }
        }
    }

    // ------------------------------------------------------------------ Referenz: der Korpus gegen den Plan

    @Test
    void referenz_mitEngererForm_liefertGenauDieMarkierungen() {
        assertEquals(List.of(), abweichungen(NamePruefstand.tickets(), text -> NamePruefstand.referenz(text, true)),
                "Tickets, in denen die Referenzlesung (E-2) abweicht");
    }

    @Test
    void referenz_mitEngererForm_berichtJeQuelle_nurRichtige() {
        Map<String, int[]> m = statistik(text -> NamePruefstand.referenz(text, true), NamePruefstand.tickets());
        for (Map.Entry<String, int[]> e : m.entrySet()) {
            assertEquals(0, e.getValue()[FEHLALARM], "Fehlalarm, " + e.getKey());
            assertEquals(0, e.getValue()[UEBERSEHEN], "uebersehen, " + e.getKey());
            assertEquals(0, e.getValue()[TEILWEISE], "teilweise, " + e.getKey());
        }
        schreibeBericht("referenz-e2", m);
    }

    @Test
    void referenz_basislesung_nurDieHauptwoerterHinterEinemNachnamenSindFehlalarm_istwert() {
        Map<String, int[]> m = statistik(NamePruefstand.orakel(), NamePruefstand.tickets());
        assertEquals(BASIS_FEHLALARME_IST, summe(m, FEHLALARM), "Fehlalarme der Basislesung");
        assertEquals(summe(m, FEHLALARM), summe(m, UEBERSEHEN), "jedes zu lange Fundstueck laesst den Namen offen");
        assertEquals(0, summe(m, TEILWEISE));
        // jeder Fehlalarm der Basislesung ist ein Ticket mit Hauptwort hinter einem einzelnen Nachnamen
        for (Ticket t : NamePruefstand.tickets()) {
            List<Finding> funde = NamePruefstand.referenz(t.text());
            for (Finding f : funde) {
                boolean markiert = false;
                for (Markierung k : t.markierungen()) {
                    markiert |= !k.frei() && k.start() == f.start() && k.ende() == f.end();
                }
                if (!markiert) {
                    assertTrue(f.originalValue().split(" ").length == 2 || f.originalValue().contains(", "),
                            "Fehlalarm ist kein zu langes Fundstueck, " + t.id());
                }
            }
        }
        schreibeBericht("referenz-basis", m);
    }

    // ------------------------------------------------------------------ Scanner: je nach Status der Quellen

    @Test
    void standard_aktiveQuellen_keinFehlalarm_nichtsUebersehen_dieRichtigenGefunden() {
        Map<String, int[]> m = statistik(NamePruefstand.standard(), NamePruefstand.tickets());
        for (Map.Entry<String, int[]> e : m.entrySet()) {
            Status s = NamePruefstand.QUELLEN_STATUS.get(e.getKey());
            long erwartet = marken(NamePruefstand.tickets(), false).stream()
                    .filter(k -> k.quelle().equals(e.getKey())).count();
            if (s == Status.AKTIV) {
                assertEquals(0, e.getValue()[FEHLALARM], "Fehlalarm, " + e.getKey());
                assertEquals(0, e.getValue()[UEBERSEHEN], "uebersehen, " + e.getKey());
                assertEquals(0, e.getValue()[TEILWEISE], "teilweise, " + e.getKey());
                assertEquals(erwartet, e.getValue()[RICHTIG], "richtig, " + e.getKey());
            } else {
                assertEquals(0, e.getValue()[FEHLALARM], "Fehlalarm einer nicht aktiven Quelle, " + e.getKey());
                assertEquals(0, e.getValue()[RICHTIG], "Fund einer nicht aktiven Quelle, " + e.getKey());
            }
        }
        schreibeBericht("standard", m);
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_keineFunde_allesUebersehen() {
        List<Ticket> tickets = NamePruefstand.tickets();
        Map<String, int[]> m = statistik(text -> List.of(), tickets);
        assertEquals(marken(tickets, false).size(), summe(m, UEBERSEHEN));
        assertEquals(0, summe(m, RICHTIG) + summe(m, FEHLALARM) + summe(m, TEILWEISE));
    }

    @Test
    void gegenprobe_alleSindFund_einFehlalarmJeTicket_nichtsRichtig() {
        List<Ticket> tickets = NamePruefstand.tickets();
        Map<String, int[]> m = statistik(text -> List.of(new Finding(NamePruefstand.NAME, text, 0, text.length(),
                0.9, NamePruefstand.Q_ANREDE)), tickets);
        assertEquals(tickets.size(), summe(m, FEHLALARM));
        assertEquals(0, summe(m, RICHTIG));
    }

    @Test
    void gegenprobe_falscheQuelle_undVerschobenerBereich_undTeilfund_schlagenAn() {
        List<Ticket> tickets = NamePruefstand.tickets();
        long markierungen = marken(tickets, false).size();
        Function<String, List<Finding>> andereQuelle = text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : NamePruefstand.referenz(text, true)) {
                String q = f.source().equals(NamePruefstand.Q_GRUSS) ? NamePruefstand.Q_ANREDE
                        : NamePruefstand.Q_GRUSS;
                liste.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence(), q));
            }
            return liste;
        };
        assertEquals(0, summe(statistik(andereQuelle, tickets), RICHTIG), "falsche Quelle: nichts ist richtig");
        Function<String, List<Finding>> teil = text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : NamePruefstand.referenz(text, true)) {
                if (f.end() - f.start() > 3) {
                    liste.add(new Finding(f.type(), f.originalValue().substring(0, 3), f.start(), f.start() + 3,
                            f.confidence(), f.source()));
                }
            }
            return liste;
        };
        Map<String, int[]> m = statistik(teil, tickets);
        assertTrue(summe(m, TEILWEISE) > 0, "Teilfunde werden als teilweise gezaehlt");
        assertEquals(markierungen, summe(m, TEILWEISE) + summe(m, UEBERSEHEN) + summe(m, RICHTIG));
        Function<String, List<Finding>> zuLang = text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : NamePruefstand.referenz(text, true)) {
                if (f.end() < text.length()) {
                    liste.add(new Finding(f.type(), text.substring(f.start(), f.end() + 1), f.start(), f.end() + 1,
                            f.confidence(), f.source()));
                }
            }
            return liste;
        };
        Map<String, int[]> lang = statistik(zuLang, tickets);
        assertTrue(summe(lang, FEHLALARM) > 0, "zu lange Funde sind Fehlalarme");
        assertEquals(0, summe(lang, RICHTIG));
    }

    // ------------------------------------------------------------------ Bericht und Siegel

    private static void schreibeBericht(String name, Map<String, int[]> m) {
        StringBuilder sb = new StringBuilder();
        sb.append("Ticket-Korpus, ").append(name).append(": richtig / Fehlalarm / uebersehen / teilweise\n");
        for (Map.Entry<String, int[]> e : m.entrySet()) {
            int[] z = e.getValue();
            sb.append(e.getKey()).append(": ").append(z[RICHTIG]).append(" / ").append(z[FEHLALARM]).append(" / ")
                    .append(z[UEBERSEHEN]).append(" / ").append(z[TEILWEISE]).append('\n');
        }
        sb.append("freistehende Namen: ").append(marken(NamePruefstand.tickets(), true).size()).append('\n');
        try {
            Path ziel = Path.of("target", "name-ticketkorpus-bericht-" + name + ".txt");
            Files.createDirectories(ziel.getParent());
            Files.writeString(ziel, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void siegel_ticketkorpus() {
        assertEquals(SIEGEL_TICKETKORPUS, NamePruefstand.siegel(NamePruefstand.korpusText("ticketkorpus.txt")),
                "Siegel des Ticket-Korpus");
        assertFalse(NamePruefstand.siegel("a").equals(NamePruefstand.siegel("b")));
    }
}
