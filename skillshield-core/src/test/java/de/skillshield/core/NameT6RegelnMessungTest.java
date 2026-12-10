package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Messung der vier Vorgaben aus Nachtrag T-5 Nr. 5 (Plan personennamen-erkennung, T-6): (a) Doppelpunkt hinter den
 * "von"-Formeln, (b) Umschrift ohne Umlaut in der Signaturliste, (c) drei Namenswoerter in der Namenszeile unter einer
 * Signatur, (d) Zitatzeichen {@code >} und geschuetztes Leerzeichen am Zeilenanfang. Je Regel zaehlt der Test in
 * Negativkorpus (mit Grenzfaellen), Ticket-Korpus und den beiden Negativ-Generatoren (je 100 000 Saetze), an wie vielen
 * Texten die Regel <b>greifen koennte</b> (Stellen: eine einfache, unabhaengige Textsuche) und wie viele NAME-Funde in
 * diesen Texten die Form der Regel tragen. Zugesichert ist: in den Negativmengen entsteht kein Fund dieses Features.
 * Der Hold-out gehoert nicht zu den Mengen (er wird nur im {@code NameHoldoutTest} gerechnet und ist hier nur die
 * Fehlalarm-Schranke). Die Zahlen stehen in {@code target/name-t6-regeln.txt} und im Bericht
 * {@code messung-t6-zusatzfunde.txt}; der Test nennt nie einen Text.
 */
class NameT6RegelnMessungTest {

    private static final TextScanner SCANNER = TextScanner.standard();

    private static final String NBSP = String.valueOf((char) 0xA0);

    private static final List<String> VON = NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.VON);
    private static final List<String> FORMELN = new ArrayList<>();

    static {
        FORMELN.addAll(NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.SIGNATUR));
        FORMELN.addAll(NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.GRUSS));
    }

    private static final Pattern VON_MIT_DOPPELPUNKT = Pattern.compile(
            "(?iu)(?<![\\p{L}\\p{N}_])(?:" + String.join("|", VON.stream()
                    .map(s -> Pattern.quote(s).replace(" ", "\\E +\\Q")).toList()) + ") ?:");
    private static final Pattern UMSCHRIFT = Pattern.compile("(?i)gruesse");
    private static final Pattern DREI_WOERTER_ZEILE = Pattern.compile(
            "(?m)^[ \\t]*\\p{Lu}\\p{L}+ \\p{Lu}\\p{L}+ \\p{Lu}\\p{L}+[,.]?[ \\t]*$");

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

    private static boolean stelleA(String text) {
        return VON_MIT_DOPPELPUNKT.matcher(text).find();
    }

    private static boolean stelleB(String text) {
        return UMSCHRIFT.matcher(text).find();
    }

    private static boolean stelleC(String text) {
        boolean formel = NamenWaechterTest.ausloeserIn(text).stream()
                .anyMatch(s -> s.art() == NamenWaechterTest.Art.SIGNATUR);
        return formel && DREI_WOERTER_ZEILE.matcher(text).find();
    }

    /** Ein Zeilenanfang mit Zitatzeichen oder geschuetztem Leerzeichen, direkt gefolgt von einer Formel. */
    private static boolean stelleD(String text) {
        for (String zeile : text.split("\\R", -1)) {
            int i = 0;
            boolean besonders = false;
            while (i < zeile.length() && (" \t>".indexOf(zeile.charAt(i)) >= 0 || zeile.charAt(i) == (char) 0xA0)) {
                besonders |= zeile.charAt(i) == '>' || zeile.charAt(i) == (char) 0xA0;
                i++;
            }
            String rest = zeile.substring(i).toLowerCase(Locale.ROOT);
            if (besonders) {
                for (String formel : FORMELN) {
                    if (rest.startsWith(formel)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Funde dieses Features, die die Form einer der vier Regeln tragen: a, b, c, d. */
    private static int[] fundeMitRegel(String text, List<Finding> funde) {
        int[] zaehler = new int[4];
        for (Finding f : funde) {
            if (!NameStand.istNameFund(f)) {
                continue;
            }
            String davor = text.substring(Math.max(0, f.start() - 12), f.start());
            if ("name-von".equals(f.source()) && davor.matches("(?s).*:[ \\t" + NBSP + "]*")) {
                zaehler[0]++;
            }
            if ("name-signatur".equals(f.source())
                    && text.substring(Math.max(0, f.start() - 80), f.start()).toLowerCase(Locale.ROOT)
                            .contains("gruess")) {
                zaehler[1]++;
            }
            if ("name-signatur".equals(f.source()) && f.end() + 1 < text.length() && text.charAt(f.end()) == ' '
                    && Character.isUpperCase(text.charAt(f.end() + 1))) {
                zaehler[2]++;
            }
            if (("name-signatur".equals(f.source()) || "name-gruss".equals(f.source())) && stelleD(text)) {
                zaehler[3]++;
            }
        }
        return zaehler;
    }

    @Test
    void vierRegeln_stellenUndFunde_inDenNegativmengen_keinFund() throws IOException {
        StringBuilder bericht = new StringBuilder("Regeln: (a) Doppelpunkt, (b) Umschrift, (c) drei Woerter, "
                + "(d) Zitatzeichen/NBSP\n");
        List<String> verstoesse = new ArrayList<>();
        for (Map.Entry<String, List<String>> menge : mengen().entrySet()) {
            int[] stellen = new int[4];
            int[] funde = new int[4];
            int alleFunde = 0;
            for (String text : menge.getValue()) {
                stellen[0] += stelleA(text) ? 1 : 0;
                stellen[1] += stelleB(text) ? 1 : 0;
                stellen[2] += stelleC(text) ? 1 : 0;
                stellen[3] += stelleD(text) ? 1 : 0;
                List<Finding> f = SCANNER.scan(text);
                int[] z = fundeMitRegel(text, f);
                for (int k = 0; k < 4; k++) {
                    funde[k] += z[k];
                }
                alleFunde += (int) f.stream().filter(NameStand::istNameFund).count();
            }
            bericht.append(menge.getKey()).append(": Texte ").append(menge.getValue().size())
                    .append(", NAME-Funde ").append(alleFunde).append(", Stellen a/b/c/d ")
                    .append(stellen[0]).append('/').append(stellen[1]).append('/').append(stellen[2]).append('/')
                    .append(stellen[3]).append(", Funde in Form der Regel a/b/c/d ").append(funde[0]).append('/')
                    .append(funde[1]).append('/').append(funde[2]).append('/').append(funde[3]).append('\n');
            if (!"Ticket-Korpus".equals(menge.getKey()) && alleFunde != 0) {
                verstoesse.add(menge.getKey() + ": " + alleFunde);
            }
        }
        Path ziel = Path.of("target", "name-t6-regeln.txt");
        Files.createDirectories(ziel.getParent());
        Files.writeString(ziel, bericht.toString(), StandardCharsets.UTF_8);
        assertTrue(Files.size(ziel) > 0);
        assertEquals(List.of(), verstoesse, "NAME-Funde in Negativmengen (Menge: Zahl)");
    }
}
