package de.skillshield.io.export;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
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
 * Leerraum (auch mehrfach, auch geschuetzt), jeder Unterstrich und jeder Bindestrich ist ein einziger Trenner (Word
 * erlaubt in Lesezeichennamen keine Leerzeichen; QuickInfos schreibt man klein), und die Umlaute sind aufgeloest
 * (ae, oe, ue, ss; Erweitert durch datei-import-stufe1 T-6). Der Wert wird am Rand von Leerraum befreit; ein
 * Treffer muss als ganzes Wort stehen, die Randpruefung gilt aber nur, wenn das Randzeichen des Wertes Buchstabe oder
 * Ziffer ist. Besteht der Wert aus mehreren Teilen, wird zusaetzlich jedes Teilwort mit mindestens
 * {@value #MIN_TEILWORT} Buchstaben einzeln als ganzes Wort gesucht (der Nachname im Lesezeichen, die beiden Namen
 * auf zwei Attribute verteilt, der Teil eines Vornamens mit Bindestrich); ein Bindestrich trennt Teilwoerter nur
 * bei einem Wert, der wie ein Name aussieht (keine Ziffer, kein Doppelpunkt, Schraegstrich, Rueckstrich, At-Zeichen
 * und kein Punkt vor einem Buchstaben). Ein Wert, dessen gesuchte Form (Normalform ohne Randleerraum, also auch
 * ohne Bindestrich am Rand) unter {@value #MIN_LAENGE} Zeichen liegt oder weder Buchstabe noch Ziffer enthaelt,
 * wird nicht gesucht ("---", "-a-", "-ab" und "eN-" bleiben ohne Suche; Erweitert durch T-7, G-37). Das gilt auch
 * fuer ein Kennwort nur aus Sonderzeichen ("#*#*#*"): Ohne Buchstabe und Ziffer gibt es keine Wortgrenze, und jedes
 * gleiche Zeichen im Rest triffe sonst (Fehlalarm). Ein solcher Wert bleibt im Rest unerkannt, wenn der Scanner ihn
 * dort nicht kennt (bekannte Grenze, Test {@code bekannteGrenzeG37_einKennwortNurAusSonderzeichen...}).
 *
 * <p><b>Standardwerte (G-40, T-6, S-3):</b> Ein Resttext, den der Aufrufer als "nur ganz suchen" bezeichnet
 * (an einer festen Standardstelle und ganz ein eingebauter Name, bestimmt in {@code Resttexte}), wird nur als ganzer
 * Wert gesucht, nie als Teilwort ({@link #pruefen(List, Set, Function, Set, Set)}); sonst sperrte ein Fund wie
 * "Office Support" das Speichern jeder Datei. Jeder andere Wert wird auch dort nach Teilwoertern durchsucht.
 *
 * <p><b>Verbleibendes Restrisiko (G-37):</b> Ein Wert, der nur als Wortteil in einem laengeren Wort oder mit einer
 * Ziffer direkt dahinter im Rest steht, ein Wert unter {@value #MIN_LAENGE} Zeichen, ein Teilwort unter
 * {@value #MIN_TEILWORT} Buchstaben, ein Umlaut ohne Punkte (u statt ue), ein Umlaut aus zwei Zeichen und ein Teil
 * eines Servernamens mit Bindestrich bleiben dort unerkannt, wenn der Scanner sie nicht kennt (M-3, andere Richtung:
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

    /** Ein gesuchter Wert: der Original-Wert und die Suchformen in Normalform (ganzer Wert, Teilwoerter). */
    private record Suche(String original, List<String> formen) {
    }

    /**
     * Durchsucht die Resttexte (die eine Fassung; Erweitert durch datei-import-stufe1 T-7). Ein Resttext in
     * {@code nurGanz} wird nur nach dem ganzen Wert eines angewaehlten Fundes durchsucht, nie nach einzelnen
     * Teilwoertern (G-40, S-3); der Scanner und die Suche nach dem ganzen Wert gelten fuer jeden Resttext.
     *
     * @param resttexte         die verschiedenen Resttexte
     * @param nurGanz           die Resttexte, die nur als ganzer Wert gesucht werden (jeder steht auch in
     *                          {@code resttexte}); der Aufrufer hat sie schon bestimmt, diese Klasse kennt keine Namen
     * @param scanner           der Scanner ohne den Einheiten-Umschlag (jeder Text als Ganzes)
     * @param abgewaehlteWerte  die Originalwerte der Funde, die der Anwender abgewaehlt hat
     * @param angewaehlteWerte  die Originalwerte der angewaehlten Funde (auch der von Hand markierten)
     */
    public static Ergebnis pruefen(List<String> resttexte, Set<String> nurGanz,
            Function<String, List<Finding>> scanner, Set<String> abgewaehlteWerte, Set<String> angewaehlteWerte) {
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
            boolean ganz = nurGanz.contains(text);
            for (Suche s : suchen) {
                if (!gezaehlt.contains(s.original()) && trifft(normal, s, ganz)) {
                    sperrend++;
                }
            }
        }
        return new Ergebnis(sperrend, geblieben);
    }

    private static boolean trifft(String normalText, Suche s, boolean nurGanz) {
        for (int i = 0; i < s.formen().size() && (!nurGanz || i == 0); i++) {
            if (alsWortEnthalten(normalText, s.formen().get(i))) {
                return true;
            }
        }
        return false;
    }

    /** Die Suchformen eines Wertes; {@code null}, wenn er zu kurz ist. */
    private static Suche suche(String wert) {
        String normal = normalform(wert).strip();
        // Erweitert durch datei-import-stufe1 T-7 (G-37): Mindestlaenge und Leer-Pruefung gelten fuer die Form, die
        // tatsaechlich gesucht wird. Ein Wert nur aus Bindestrichen ("---") ergibt keine Form und wirft nie; ein Wert
        // wie "-a-" oder "-ab" ergibt eine Form unter der Mindestlaenge und wird nicht gesucht (sie sperrte sonst
        // jedes gleichlautende Wort im Rest). Eine Form ohne Buchstaben und Ziffern wird nie gesucht.
        if (normal.length() < MIN_LAENGE || buchstabenOderZiffern(normal) == 0) {
            return null;
        }
        List<String> formen = new ArrayList<>();
        formen.add(normal);
        // Erweitert durch datei-import-stufe1 T-6 (G-37): Ein Bindestrich trennt Teilwoerter nur bei einem Wert, der
        // wie ein Name aussieht (ein Vorname mit Bindestrich); ein Wert mit Ziffern, Doppelpunkt, Schraegstrich oder
        // At-Zeichen (Server, Adresse, Pfad) wird nur an Leerraum und Unterstrich geteilt, damit "wiki-test" nicht
        // als Wort "wiki" im Rest sperrt.
        // S-4: Die Teilwoerter des Standes von T-5 (nur an Leerraum und Unterstrich geteilt) bleiben immer; die
        // zusaetzlichen an Bindestrichen kommen nur bei einem Namen dazu (Vereinigung, kein Ersatz).
        Set<String> teile = new LinkedHashSet<>();
        teilen(normalform(wert, false).strip(), teile);
        if (namenartig(wert)) {
            teilen(normal, teile);
        }
        teile.remove(normal);
        formen.addAll(teile);
        return new Suche(wert, formen);
    }

    /** Teilt an Leerzeichen; jedes Teilwort mit genug Buchstaben kommt, in Normalform, in {@code ziel}. */
    private static void teilen(String zumTeilen, Set<String> ziel) {
        if (zumTeilen.indexOf(' ') < 0) {
            return;
        }
        int start = 0;
        for (int i = 0; i <= zumTeilen.length(); i++) {
            if (i == zumTeilen.length() || zumTeilen.charAt(i) == ' ') {
                String teil = normalform(zumTeilen.substring(start, i)).strip();
                if (buchstaben(teil) >= MIN_TEILWORT) {
                    ziel.add(teil);
                }
                start = i + 1;
            }
        }
    }

    /**
     * Ob der Wert wie ein Name aussieht: keine Ziffer, kein Doppelpunkt, Schraegstrich, Rueckstrich, At-Zeichen und
     * kein Punkt, hinter dem ein Buchstabe steht (Adresse, Server); "Dr. Erika" bleibt ein Name.
     */
    private static boolean namenartig(String wert) {
        for (int i = 0; i < wert.length(); i++) {
            char c = wert.charAt(i);
            if (Character.isDigit(c) || c == ':' || c == '/' || c == '\\' || c == '@'
                    || c == '.' && i + 1 < wert.length() && Character.isLetter(wert.charAt(i + 1))) {
                return false;
            }
        }
        return true;
    }

    private static int buchstabenOderZiffern(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetterOrDigit(s.charAt(i))) {
                n++;
            }
        }
        return n;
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
     * Die Normalform: Kleinschreibung, jede Folge aus Leerraum (auch geschuetzt), Steuerzeichen, Unterstrichen und
     * Bindestrichen ist ein einziges Leerzeichen, und die Umlaute sind aufgeloest (ae, oe, ue, ss). Erweitert durch
     * datei-import-stufe1 T-6 (G-37): "Mueller" und "M" + u-Umlaut + "ller", "srv-app07" und "srv_app07" sind gleich.
     */
    public static String normalform(String s) {
        return normalform(s, true);
    }

    private static String normalform(String s, boolean bindestrich) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        boolean trenner = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '_' || bindestrich && c == '-' || c <= ' ' || Character.isWhitespace(c)
                    || Character.isSpaceChar(c) || Character.isISOControl(c)) {
                if (!trenner) {
                    sb.append(' ');
                }
                trenner = true;
            } else {
                char klein = Character.toLowerCase(c);
                switch (klein) {
                    case (char) 0xE4 -> sb.append("ae");
                    case (char) 0xF6 -> sb.append("oe");
                    case (char) 0xFC -> sb.append("ue");
                    case (char) 0xDF -> sb.append("ss");
                    default -> sb.append(klein);
                }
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
