package de.skillshield.io.export;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Die Restsuche (datei-import-stufe1 T-5, D-8, D-24; AK-34): durchsucht jeden Resttext einer Office-Datei, also alles
 * Textliche, das nicht Einheit ist und doch in die Ausgabe gelangt, auf zwei Wegen:
 * <ol>
 * <li>mit demselben Scanner wie die Einheiten;</li>
 * <li>woertlich nach den Originalwerten aller angewaehlten Funde (S-3): Was der Anwender zum Ersetzen angewaehlt hat,
 * darf an keiner nicht ersetzbaren Stelle stehen bleiben, auch wenn der Scanner es dort ohne Zusammenhang nicht
 * erkennt (immer der Fall bei von Hand markierten Werten).</li>
 * </ol>
 * <p><b>Die woertliche Suche</b> vergleicht in einer Normalform: ohne Beachtung der Gross- und Kleinschreibung, jeder
 * Leerraum (auch mehrfach, auch geschuetzt) und jeder Unterstrich ist ein einziger Trenner (Word erlaubt in
 * Lesezeichennamen keine Leerzeichen; QuickInfos schreibt man klein). Der Wert wird am Rand von Leerraum befreit; ein
 * Treffer muss als ganzes Wort stehen, die Randpruefung gilt aber nur, wenn das Randzeichen des Wertes Buchstabe oder
 * Ziffer ist. Besteht der Wert aus mehreren Teilen, wird zusaetzlich jedes Teilwort mit mindestens
 * {@value #MIN_TEILWORT} Buchstaben einzeln als ganzes Wort gesucht (der Nachname im Lesezeichen, die beiden Namen
 * auf zwei Attribute verteilt). Ein Wert unter {@value #MIN_LAENGE} Zeichen wird nicht gesucht.
 *
 * <p><b>Verbleibendes Restrisiko (G-37):</b> Ein Wert, der nur als Wortteil in einem laengeren Wort oder mit einer
 * Ziffer direkt dahinter im Rest steht, ein Wert unter {@value #MIN_LAENGE} Zeichen und ein Teilwort unter
 * {@value #MIN_TEILWORT} Buchstaben bleiben dort unerkannt, wenn der Scanner sie nicht kennt (M-3, andere Richtung:
 * Ein angewaehlter Wert, der genau einem Namen eines Elements oder Attributs gleicht, etwa "body", sperrt das
 * Speichern; das ist die sichere Richtung und bleibt so).
 *
 * <p>Ein Fund sperrt das Speichern (M-14), es sei denn, sein Wert ist in der Fundtabelle abgewaehlt und an keiner
 * Stelle angewaehlt: dann bleibt er stehen und wird gezaehlt. Jeder Resttext wird fuer sich durchsucht; die Klasse
 * haelt keine Texte, ihr Ergebnis besteht nur aus Zahlen.
 */
public final class Restsuche {

    /** Kuerzester Originalwert, der woertlich im Rest gesucht wird (S-3). */
    public static final int MIN_LAENGE = 3;

    /** So viele Buchstaben braucht ein Teilwort eines mehrteiligen Wertes, um einzeln gesucht zu werden. */
    public static final int MIN_TEILWORT = 4;

    private Restsuche() {
    }

    /**
     * Das Ergebnis: wie viele Funde das Speichern sperren und wie viele stehen bleiben duerfen.
     *
     * @param sperrend        Zahl der Funde, deren Wert nicht abgewaehlt ist
     * @param stehenGeblieben Zahl der Funde, deren Wert abgewaehlt ist (sie bleiben im Text stehen)
     */
    public record Ergebnis(int sperrend, int stehenGeblieben) {
    }

    /** Wie {@link #pruefen(List, Function, Set, Set)} ohne die woertliche Suche nach angewaehlten Werten. */
    public static Ergebnis pruefen(List<String> resttexte, Function<String, List<Finding>> scanner,
            Set<String> abgewaehlteWerte) {
        return pruefen(resttexte, scanner, abgewaehlteWerte, Set.of());
    }

    /** Ein gesuchter Wert: der Original-Wert und die Suchformen in Normalform (ganzer Wert, Teilwoerter). */
    private record Suche(String original, List<String> formen) {
    }

    /**
     * Durchsucht die Resttexte.
     *
     * @param resttexte         die verschiedenen Resttexte
     * @param scanner           der Scanner ohne den Einheiten-Umschlag (jeder Text als Ganzes)
     * @param abgewaehlteWerte  die Originalwerte der Funde, die der Anwender abgewaehlt hat
     * @param angewaehlteWerte  die Originalwerte der angewaehlten Funde (auch der von Hand markierten)
     */
    public static Ergebnis pruefen(List<String> resttexte, Function<String, List<Finding>> scanner,
            Set<String> abgewaehlteWerte, Set<String> angewaehlteWerte) {
        List<Suche> suchen = new ArrayList<>();
        for (String wert : angewaehlteWerte) {
            Suche s = suche(wert);
            if (s != null) {
                suchen.add(s);
            }
        }
        int sperrend = 0;
        int geblieben = 0;
        for (String text : resttexte) {
            Set<String> gezaehlt = new HashSet<>();
            for (Finding f : scanner.apply(text)) {
                if (abgewaehlteWerte.contains(f.originalValue()) && !angewaehlteWerte.contains(f.originalValue())) {
                    geblieben++;
                } else {
                    sperrend++;
                    gezaehlt.add(f.originalValue());
                }
            }
            if (suchen.isEmpty()) {
                continue;
            }
            String normal = normalform(text);
            for (Suche s : suchen) {
                if (!gezaehlt.contains(s.original()) && trifft(normal, s)) {
                    sperrend++;
                }
            }
        }
        return new Ergebnis(sperrend, geblieben);
    }

    private static boolean trifft(String normalText, Suche s) {
        for (String form : s.formen()) {
            if (alsWortEnthalten(normalText, form)) {
                return true;
            }
        }
        return false;
    }

    /** Die Suchformen eines Wertes; {@code null}, wenn er zu kurz ist. */
    private static Suche suche(String wert) {
        String normal = normalform(wert).strip();
        if (normal.length() < MIN_LAENGE) {
            return null;
        }
        List<String> formen = new ArrayList<>();
        formen.add(normal);
        if (normal.indexOf(' ') >= 0) {
            int start = 0;
            for (int i = 0; i <= normal.length(); i++) {
                if (i == normal.length() || normal.charAt(i) == ' ') {
                    String teil = normal.substring(start, i);
                    if (buchstaben(teil) >= MIN_TEILWORT) {
                        formen.add(teil);
                    }
                    start = i + 1;
                }
            }
        }
        return new Suche(wert, formen);
    }

    private static int buchstaben(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) {
                n++;
            }
        }
        return n;
    }

    /**
     * Die Normalform: Kleinschreibung, jede Folge aus Leerraum (auch geschuetzt), Steuerzeichen und Unterstrichen ist
     * ein einziges Leerzeichen.
     */
    static String normalform(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        boolean trenner = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '_' || c <= ' ' || Character.isWhitespace(c) || Character.isSpaceChar(c)
                    || Character.isISOControl(c)) {
                if (!trenner) {
                    sb.append(' ');
                }
                trenner = true;
            } else {
                sb.append(Character.toLowerCase(c));
                trenner = false;
            }
        }
        return sb.toString();
    }

    /**
     * Ob der Wert (in Normalform, ohne Randleerraum) im Text (in Normalform) als ganzes Wort steht: Ist das
     * Randzeichen des Wertes Buchstabe oder Ziffer, darf davor beziehungsweise dahinter keins stehen.
     */
    static boolean alsWortEnthalten(String text, String wert) {
        boolean pruefeLinks = Character.isLetterOrDigit(wert.charAt(0));
        boolean pruefeRechts = Character.isLetterOrDigit(wert.charAt(wert.length() - 1));
        for (int i = text.indexOf(wert); i >= 0; i = text.indexOf(wert, i + 1)) {
            int ende = i + wert.length();
            boolean links = !pruefeLinks || i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1));
            boolean rechts = !pruefeRechts || ende == text.length() || !Character.isLetterOrDigit(text.charAt(ende));
            if (links && rechts) {
                return true;
            }
        }
        return false;
    }
}
