package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Messung der drei Vorgaben aus Nachtrag T-4 Nr. 6 (Plan personennamen-erkennung, T-5): (a) gegenderte Rollenwoerter,
 * (b) Komma-Form ohne Leerzeichen, (c) Doppelpartikel. Je Regel zaehlt der Test in Negativkorpus (mit Grenzfaellen),
 * Ticket-Korpus und den beiden Negativ-Generatoren (je 100 000 Saetze), an wie vielen Texten die Regel
 * <b>greifen koennte</b> (Stellen: eine einfache, unabhaengige Textsuche) und wie viele Funde <b>mit der Regel</b>
 * entstehen. Zugesichert ist: in den Negativmengen entsteht kein Fund dieses Features (also auch keiner ueber die
 * drei Regeln). Der Hold-out gehoert nicht zu den Mengen (er wird nur einmal und nur im {@code NameHoldoutTest}
 * gerechnet). Die Zahlen stehen in {@code target/name-t5-regeln.txt} und im Bericht {@code messung-t5-zusatzfunde.txt};
 * der Test nennt nie einen Text.
 */
class NameT5RegelnMessungTest {

    private static final TextScanner SCANNER = TextScanner.standard();

    private static final List<String> ROLLEN = NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.ROLLE);
    private static final List<String> GENDER = List.of("/in", "*in", ":in", "_in", "(in)");
    private static final List<String> DOPPEL = List.of("van der ", "van den ", "von der ", "von dem ", "van de ");

    /** Texte der Negativmengen (ohne Hold-out) und des Ticket-Korpus, je Menge. */
    private static Map<String, List<String>> mengen() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        List<String> negativ = new ArrayList<>(NamePruefstand.negativSaetze());
        negativ.addAll(NamePruefstand.grenzfaelle());
        m.put("Negativkorpus+Grenzfaelle", negativ);
        List<String> tickets = new ArrayList<>();
        for (NamePruefstand.Ticket t : NamePruefstand.tickets()) {
            tickets.add(t.text());
        }
        m.put("Ticket-Korpus", tickets);
        m.put("Negativ-Generator Woerter", NameNegativGenerator.wortlauf().texte());
        m.put("Negativ-Generator verletzt", NameNegativGenerator.verletztlauf().texte());
        return m;
    }

    private static boolean hatGegendertesRollenwort(String text) {
        String klein = text.toLowerCase(Locale.ROOT);
        for (String endung : GENDER) {
            int i = klein.indexOf(endung);
            while (i >= 0) {
                for (String rolle : ROLLEN) {
                    if (klein.startsWith(rolle, i - rolle.length()) && i >= rolle.length()) {
                        return true;
                    }
                }
                i = klein.indexOf(endung, i + 1);
            }
        }
        return false;
    }

    private static boolean hatKommaOhneLeerzeichenNachRolle(String text) {
        String klein = text.toLowerCase(Locale.ROOT);
        boolean rolle = false;
        for (String r : ROLLEN) {
            int i = klein.indexOf(r);
            while (i >= 0 && !rolle) {
                int k = i + r.length();
                int z = k < klein.length() && klein.charAt(k) == ' ' ? k + 1 : k;
                rolle = z < klein.length() && ":=".indexOf(klein.charAt(z)) >= 0;
                i = klein.indexOf(r, i + 1);
            }
        }
        if (!rolle) {
            return false;
        }
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) == ',' && Character.isUpperCase(text.charAt(i + 1))) {
                return true;
            }
        }
        return false;
    }

    private static boolean hatDoppelpartikelVorGrossbuchstabe(String text) {
        for (String d : DOPPEL) {
            int i = text.indexOf(d);
            while (i >= 0) {
                int k = i + d.length();
                if (k < text.length() && Character.isUpperCase(text.charAt(k))) {
                    return true;
                }
                i = text.indexOf(d, i + 1);
            }
        }
        return false;
    }

    /** Funde dieses Features, die durch eine der drei Regeln entstehen (Form des Fundes), je Regel. */
    private static int[] fundeMitRegel(String text, List<Finding> funde) {
        int[] zaehler = new int[3];
        for (Finding f : funde) {
            if (!NameStand.istNameFund(f)) {
                continue;
            }
            String wert = f.originalValue();
            String davor = text.substring(Math.max(0, f.start() - 12), f.start()).toLowerCase(Locale.ROOT);
            for (String endung : GENDER) {
                int i = davor.lastIndexOf(endung);
                if (i >= 0 && davor.substring(i + endung.length()).matches("[ ]?[:=][ \\t]*")) {
                    zaehler[0]++;
                    break;
                }
            }
            int komma = wert.indexOf(',');
            if (komma >= 0 && komma + 1 < wert.length() && wert.charAt(komma + 1) != ' ') {
                zaehler[1]++;
            }
            for (String d : DOPPEL) {
                if (wert.contains(" " + d) || wert.startsWith(d)) {
                    zaehler[2]++;
                    break;
                }
            }
        }
        return zaehler;
    }

    @Test
    void dreiRegeln_stellenUndFunde_inDenNegativmengen_keinFund() throws IOException {
        StringBuilder bericht = new StringBuilder(
                "Regeln: (a) gegendert, (b) Komma ohne Leerzeichen, (c) Doppelpartikel\n");
        for (Map.Entry<String, List<String>> menge : mengen().entrySet()) {
            int[] stellen = new int[3];
            int[] funde = new int[3];
            int alleFunde = 0;
            for (String text : menge.getValue()) {
                stellen[0] += hatGegendertesRollenwort(text) ? 1 : 0;
                stellen[1] += hatKommaOhneLeerzeichenNachRolle(text) ? 1 : 0;
                stellen[2] += hatDoppelpartikelVorGrossbuchstabe(text) ? 1 : 0;
                List<Finding> f = SCANNER.scan(text);
                int[] z = fundeMitRegel(text, f);
                for (int k = 0; k < 3; k++) {
                    funde[k] += z[k];
                }
                alleFunde += (int) f.stream().filter(NameStand::istNameFund).count();
            }
            bericht.append(menge.getKey()).append(": Texte ").append(menge.getValue().size())
                    .append(", NAME-Funde ").append(alleFunde).append(", Stellen a/b/c ")
                    .append(stellen[0]).append('/').append(stellen[1]).append('/').append(stellen[2])
                    .append(", Funde mit Regel a/b/c ").append(funde[0]).append('/').append(funde[1]).append('/')
                    .append(funde[2]).append('\n');
            if (!"Ticket-Korpus".equals(menge.getKey())) {
                assertEquals(0, funde[0] + funde[1] + funde[2], "Fund mit einer der drei Regeln in " + menge.getKey());
            }
            if (!"Ticket-Korpus".equals(menge.getKey())) {
                assertEquals(0, alleFunde, "NAME-Fund in einer Negativmenge: " + menge.getKey());
            }
        }
        Path ziel = Path.of("target", "name-t5-regeln.txt");
        Files.createDirectories(ziel.getParent());
        Files.writeString(ziel, bericht.toString(), StandardCharsets.UTF_8);
    }
}
