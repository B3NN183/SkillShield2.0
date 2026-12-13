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
 * und kein Punkt vor einem Buchstaben). Ein Wert unter {@value #MIN_LAENGE} Zeichen wird nicht gesucht.
 *
 * <p><b>Standardwerte (G-40, T-6, S-3):</b> Ein Resttext, der an einer festen Standardstelle mit geprueftem
 * Elternelement steht und ganz ein eingebauter Name ist ("Normal", "Table Grid", "Calibri", "Office"), wird nur als
 * ganzer Wert gesucht, nie als Teilwort ({@link #pruefen(List, Set, Function, Set, Set)}); sonst sperrte ein Fund
 * wie "Office Support" das Speichern jeder Datei. Jeder andere Wert wird auch dort nach Teilwoertern durchsucht.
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
        return pruefen(resttexte, Set.of(), scanner, abgewaehlteWerte, angewaehlteWerte);
    }

    /**
     * Wie {@link #pruefen(List, Function, Set, Set)}, mit den Resttexten von festen Standardstellen
     * (Erweitert durch datei-import-stufe1 T-6, G-40, S-3). Ein solcher Resttext wird nur dann nicht nach einzelnen
     * Teilwoertern eines Mehrwort-Fundes durchsucht, wenn er zusaetzlich ganz ein eingebauter Name ist
     * ({@link #eingebaut}: "Normal", "Table Grid", "Calibri", "Office"); die Teilwort-Suche traefe diese Namen in
     * jeder Datei und sperrte das Speichern. Fuer jeden anderen Wert, auch an einer Standardstelle, bleibt die
     * Teilwort-Suche. Suche nach dem ganzen Wert und Scanner gelten fuer jeden Resttext.
     *
     * @param nurGanz die Resttexte von Standardstellen (jeder steht auch in {@code resttexte})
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
            boolean ganz = nurGanz.contains(text) && eingebaut(text);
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
        // S-2: die Mindestlaenge gilt fuer die Normalform ohne Bindestrich-Trennung ("-ab" bleibt ein Wert von 3)
        if (normal.length() < MIN_LAENGE && normalform(wert, false).strip().length() < MIN_LAENGE
                || wert.strip().length() < MIN_LAENGE) {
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
     * Die Namen, die jede Office-Datei selbst traegt (S-3, G-40): eingebaute Format-, Schrift- und Designnamen von
     * Word und Excel, deutsch und englisch, in Normalform. Nur ein Resttext, der ganz einem dieser Namen gleicht und
     * an einer Standardstelle steht, wird nicht nach Teilwoertern durchsucht. Die Liste ist klein und enthaelt nur
     * ganze Namen eingebauter Formate und Schriften, nie ein einzelnes Wort wie "Roman" oder "Light" fuer sich:
     * ein Wort, das ein Nachname sein kann, ist kein Eintrag.
     */
    private static final Set<String> EINGEBAUTE_NAMEN = eingebauteNamen();

    private static Set<String> eingebauteNamen() {
        Set<String> s = new HashSet<>(List.of(
                // Schriften und Design
                "calibri", "calibri light", "cambria", "aptos", "aptos display", "aptos narrow", "arial",
                "times new roman", "courier new", "verdana", "tahoma", "segoe ui", "symbol", "wingdings", "office",
                "office theme", "office design",
                // Formattypen
                "paragraph", "character", "table", "numbering",
                // Word-Formate
                "normal", "standard", "default paragraph font", "table normal", "table grid", "no list", "header",
                "footer", "footnote text", "footnote reference", "endnote text", "endnote reference", "hyperlink",
                "followed hyperlink", "title", "subtitle", "list paragraph", "body text", "strong", "emphasis",
                "comment text", "comment reference", "kopfzeile", "fusszeile", "fussnotentext", "fussnotenzeichen",
                "endnotentext", "endnotenzeichen", "titel", "untertitel", "listenabsatz", "textkoerper",
                "absatz standardschriftart", "normale tabelle", "tabellenraster", "keine liste",
                // Excel-Zellformate
                "good", "bad", "neutral", "calculation", "check cell", "explanatory text", "input", "linked cell",
                "note", "output", "warning text", "total", "comma", "currency", "percent", "gut", "schlecht",
                "berechnung",
                "zelle ueberpruefen", "erklaerender text", "eingabe", "verknuepfte zelle", "notiz", "ausgabe",
                "warnender text", "summe", "dezimal", "waehrung", "prozent"));
        for (int i = 1; i <= 9; i++) {
            s.add("heading " + i);
            s.add("ueberschrift " + i);
        }
        for (int i = 1; i <= 6; i++) {
            s.add("accent" + i);
            s.add("akzent" + i);
        }
        return Set.copyOf(s);
    }

    /** Ob der Text (in beliebiger Schreibweise) ganz ein eingebauter Name ist (S-3). */
    public static boolean eingebaut(String text) {
        return EINGEBAUTE_NAMEN.contains(normalform(text).strip());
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
     * datei-import-stufe1 T-6 (G-37): "Mueller" und "Müller", "srv-app07" und "srv_app07" sind gleich.
     */
    static String normalform(String s) {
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
                    case 'ä' -> sb.append("ae");
                    case 'ö' -> sb.append("oe");
                    case 'ü' -> sb.append("ue");
                    case 'ß' -> sb.append("ss");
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
