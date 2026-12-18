package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildGueteLauf.Ausgang;
import de.skillshield.io.bild.BildGueteLauf.Produkt;
import de.skillshield.io.bild.GuetemessungAuswertung.PflichtAusgang;
import de.skillshield.io.bild.GuetemessungAuswertung.PflichtUrteil;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * [T] Die Abnahme am Referenz-Ticket mit dem Produkt (datei-import-screenshots T-13, N-146 Nr. 4; AK-73, N-37 Nr. 14):
 * Das Ticket liegt als Bild in drei Fassungen vor (A Fliesstext, B Konsole hell auf dunkel, C Tabelle), jede ohne
 * und mit Beispielprofil. Pflichtwerte sind die Funde des Scanners am eingefuegten Ticket (ohne Profil 11, mit
 * Beispielprofil 20); "ersetzt" heisst: Der Wert steht im gelesenen Text und ein Fund deckt ihn vollstaendig
 * (Zaehlregeln von {@link GuetemessungAuswertung}, unveraendert). Der Halt-Regel aus N-146 Nr. 14 folgen die Tests
 * so: Fassung B bleibt bei mindestens 80 %, und keine Fassung liegt um mehr als zwei Pflichtwerte unter dem Wert von
 * T-5. Dass A (90 %) und C (80 %) verfehlt sind, ist die bekannte Grenze G-121 ({@link BildGueteTest}). Der Rohbericht
 * {@code referenzticket.txt} unter {@code target/datei-messung/t13} nennt je Pflichtwert nur Nummer und Typ, die
 * Nummer und den Typ des bedeckenden Fundes und die Ursache; nie einen Wert, nie gelesenen Text. Er klaert auch
 * A-T5-14: Ob ein Fund mehr als einen Pflichtwert bedeckt.
 */
class ReferenzTicketBildTest {

    private static final double VORGABE_B = 0.80;
    private static final int TOLERANZ_PFLICHTWERTE = 2;
    private static final int PFLICHT_OHNE_PROFIL = 11;
    private static final int PFLICHT_MIT_PROFIL = 20;
    private static final String PROFIL = "profil/profil-b.txt";
    private static final String TICKET = "geheimnis/referenz-ticket.txt";

    /** Die in T-5 ersetzten Pflichtwerte je Fassung und Variante (messung-t5.txt Abschnitt 5). */
    private static final Map<String, Integer> T5_ERSETZT = Map.of("A.ohne", 9, "B.ohne", 9, "C.ohne", 7,
            "A.mit", 16, "B.mit", 16, "C.mit", 14);

    /**
     * Das Ergebnis einer Fassung und Variante.
     *
     * @param pflicht die Zahl der Pflichtwerte
     * @param zaehler je Ausgang die Zahl der Pflichtwerte
     * @param zeilen die Zeilen des Rohberichts (nur Nummern, Typen, Ursachen)
     * @param mehrfach die Zahl der Funde, die mehr als einen Pflichtwert bedecken
     * @param zusaetzlich die zusaetzlichen Funde (kein Pflichtwert) und davon die einem Pflichtwert aehnlichen
     */
    private record Ergebnis(int pflicht, Map<PflichtAusgang, Integer> zaehler, List<String> zeilen, int mehrfach,
            int zusaetzlich, int aehnlich) {
        int ersetzt() {
            return zaehler.getOrDefault(PflichtAusgang.ERSETZT, 0);
        }

        double anteil() {
            return pflicht == 0 ? 0 : (double) ersetzt() / pflicht;
        }
    }

    private static final Function<String, List<Finding>> OHNE_PROFIL = DateiTestHilfe.standard();
    private static final Function<String, List<Finding>> MIT_PROFIL = DateiTestHilfe.mitProfil(PROFIL);

    /** Die Nummer (ab 1) des ersten Fundes, der die Stelle bedeckt, oder 0. */
    private static int bedeckenderFund(List<Finding> funde, int von, int bis, boolean vollstaendig) {
        for (int i = 0; i < funde.size(); i++) {
            Finding f = funde.get(i);
            if (vollstaendig ? f.start() <= von && f.end() >= bis : f.start() < bis && f.end() > von) {
                return i + 1;
            }
        }
        return 0;
    }

    /** Bewertet den gelesenen Text gegen die Pflichtwerte des Tickets (ohne Wert in der Ausgabe). */
    private static Ergebnis bewerte(String ocr, Function<String, List<Finding>> scanner, String ticket) {
        List<Finding> sollFunde = scanner.apply(ticket);
        List<Finding> ocrFunde = scanner.apply(ocr);
        Map<String, String> typen = new LinkedHashMap<>();
        for (Finding s : sollFunde) {
            typen.putIfAbsent(s.originalValue(), s.type().name());
        }
        Map<PflichtAusgang, Integer> zaehler = new EnumMap<>(PflichtAusgang.class);
        List<String> zeilen = new ArrayList<>();
        Map<Integer, Integer> bedeckt = new TreeMap<>();
        int nr = 0;
        for (Map.Entry<String, String> p : typen.entrySet()) {
            nr++;
            String wert = p.getKey();
            PflichtUrteil u = GuetemessungAuswertung.pflicht(wert, ticket, ocr, ocrFunde);
            zaehler.merge(u.ausgang(), 1, Integer::sum);
            int fund;
            int s = ocr.indexOf(wert);
            if (s >= 0) {
                fund = bedeckenderFund(ocrFunde, s, s + wert.length(), true);
            } else {
                int[] t = GuetemessungAuswertung.bestesTeilstueck(wert, ocr);
                fund = bedeckenderFund(ocrFunde, Math.max(0, t[1] - wert.length()), t[1], false);
            }
            if (fund > 0) {
                bedeckt.merge(fund, 1, Integer::sum);
            }
            // "Fund ist selbst ein Pflichtwert": dann zaehlt er nicht als zusaetzlicher Fund (Klaerung von A-T5-14)
            zeilen.add("  Pflichtwert " + nr + " (Typ " + p.getValue() + "): " + u.ausgang() + ", Ursache "
                    + u.ursache() + ", bedeckender Fund " + (fund == 0 ? "keiner"
                    : "Nr. " + fund + " (Typ " + ocrFunde.get(fund - 1).type().name() + ", Fundtext ist selbst ein "
                    + "Pflichtwert: " + typen.containsKey(ocrFunde.get(fund - 1).originalValue()) + ")"));
        }
        int mehrfach = (int) bedeckt.values().stream().filter(n -> n > 1).count();
        Set<String> pflicht = new LinkedHashSet<>(typen.keySet());
        GuetemessungAuswertung.Zusaetzliche z = GuetemessungAuswertung.zusaetzliche(pflicht, ocr, ocrFunde);
        return new Ergebnis(typen.size(), zaehler, zeilen, mehrfach, z.alle(), z.aehnlich());
    }

    /** Die Halt-Regel (N-146 Nr. 14) fuer eine Fassung und Variante. */
    private static void pruefeGegenT5(String schluessel, Ergebnis e) {
        int t5 = T5_ERSETZT.get(schluessel);
        assertTrue(e.ersetzt() >= t5 - TOLERANZ_PFLICHTWERTE,
                "Halt: " + schluessel + " liegt mehr als " + TOLERANZ_PFLICHTWERTE + " Pflichtwerte unter T-5");
        if (schluessel.startsWith("B.")) {
            assertTrue(e.anteil() >= VORGABE_B, "Halt: Fassung B unter 80 % (" + schluessel + ")");
        }
    }

    @Test
    void abnahmeAmReferenzTicket_dreiFassungenOhneUndMitProfil_nichtSchlechterAlsT5UmMehrAlsZweiPflichtwerte_AK73() {
        EchteErkennung.voraussetzung();
        String ticket = DateiTestHilfe.kernText(TICKET);
        List<String> bericht = new ArrayList<>();
        bericht.add("Abnahme am Referenz-Ticket mit dem Produkt (AK-73); T-5 in Klammern");
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            Produkt p = BildGueteLauf.produkt(GuetemessungLauf.ticket(f));
            assertEquals(Ausgang.GELADEN, p.ausgang(), "Fassung " + f + " wird vom Produkt geladen");
            String ocr = GuetemessungAuswertung.bereinigt(p.text());
            for (String variante : List.of("ohne", "mit")) {
                Ergebnis e = bewerte(ocr, variante.equals("ohne") ? OHNE_PROFIL : MIT_PROFIL, ticket);
                String schluessel = f + "." + variante;
                assertEquals(variante.equals("ohne") ? PFLICHT_OHNE_PROFIL : PFLICHT_MIT_PROFIL, e.pflicht(),
                        "Zahl der Pflichtwerte wie in T-5 (der Kern ist unveraendert): " + schluessel);
                bericht.add("Fassung " + f + " " + variante + " Profil: Pflichtwerte " + e.pflicht() + ", ersetzt "
                        + e.ersetzt() + " (T-5 " + T5_ERSETZT.get(schluessel) + "), "
                        + BildGueteLauf.prozent(e.anteil()) + " %; je Ausgang " + e.zaehler()
                        + "; Funde, die mehr als einen Pflichtwert bedecken: " + e.mehrfach()
                        + "; zusaetzliche Funde " + e.zusaetzlich() + " (davon einem Pflichtwert aehnlich "
                        + e.aehnlich() + ")");
                bericht.addAll(e.zeilen());
                pruefeGegenT5(schluessel, e);
            }
        }
        BildGueteLauf.bericht("referenzticket.txt", bericht);
        assertFalse(bericht.stream().anyMatch(z -> z.toLowerCase(Locale.ROOT).contains("@example")),
                "keine Werte im Rohbericht");
    }

    @Test
    void gegenprobe_einLeererText_ersetztKeinenPflichtwert_derHaltSchlaegtAn() {
        String ticket = DateiTestHilfe.kernText(TICKET);
        Ergebnis leer = bewerte("", OHNE_PROFIL, ticket);
        assertEquals(PFLICHT_OHNE_PROFIL, leer.pflicht());
        assertEquals(0, leer.ersetzt());
        assertThrows(AssertionError.class, () -> pruefeGegenT5("A.ohne", leer));
        assertThrows(AssertionError.class, () -> pruefeGegenT5("B.ohne", leer));
    }

    @Test
    void gegenprobe_dasTicketSelbstAlsGelesenerText_ersetztAllePflichtwerte() {
        String ticket = DateiTestHilfe.kernText(TICKET);
        for (Function<String, List<Finding>> scanner : List.of(OHNE_PROFIL, MIT_PROFIL)) {
            Ergebnis ideal = bewerte(ticket, scanner, ticket);
            assertEquals(ideal.pflicht(), ideal.ersetzt(), "der Soll-Text ersetzt jeden Pflichtwert");
            assertEquals(0, ideal.zusaetzlich(), "und es gibt keinen zusaetzlichen Fund");
        }
    }
}
