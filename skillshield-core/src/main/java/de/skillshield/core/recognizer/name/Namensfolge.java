package de.skillshield.core.recognizer.name;

import java.util.List;

/**
 * Liest eine Namensfolge nach D-8, D-9 und D-10 (Plan 1.4) ab einer Position. Gelesen wird nur vorwaerts mit fester
 * Schranke: zwei Namenswoerter zu hoechstens 30 Zeichen, Initiale, Partikel und die Rechtsform dahinter, zusammen rund
 * 80 Zeichen; es gibt keine Rekursion und keinen regulaeren Ausdruck.
 *
 * <p><b>Komma-Form (D-10, ab T-4).</b> Nur hinter einem Rollenwort ({@code kommaForm}): Bestand die Folge aus genau
 * einem Namenswort ohne Initiale und folgen direkt ein Komma, ein U+0020 oder (ab T-5, Nachtrag T-4 Nr. 6 b) kein
 * Zeichen und ein weiteres Namenswort (nach den Regeln unten, also nicht auf der Ausnahmeliste), ist
 * {@code Wort, Wort} oder {@code Wort,Wort} <b>eine</b> Folge einschliesslich des Kommas. Steht das zweite Wort auf
 * der Ausnahmeliste ({@code Melder: Nachname, Tel.}), bleibt es bei dem ersten Wort allein. Hat die Folge schon ein
 * zweites Wort ohne Komma, gibt es keine Komma-Form. Die engere Form E-2 gilt fuer das Wort hinter dem Komma nicht
 * (wie in der Referenzlesung des Pruefstands); eine Rechtsform hinter dem Wort macht die ganze Folge zu keiner.
 * Ausserhalb eines Rollenworts ist {@code Nachname, Vorname} nie ein Fund (G-3).
 *
 * <p><b>Partikel hinter einer Anrede (ab T-4).</b> {@link #leseHinterAnrede(String, int)}: Steht direkt hinter
 * Anrede und Titeln eines der Woerter {@code von}, {@code van}, {@code de}, {@code ten}, {@code ter} und ein
 * U+0020, gehoert es mit dem folgenden Namen zur Folge ({@code Herr von Beispielmann}). {@code der}, {@code den},
 * {@code vom}, {@code zur} und {@code zu} gehoeren nicht dazu ({@code Herr der Ringe}, {@code Fr. den 12.02.}); steht
 * hinter dem Partikel kein Namenswort ({@code Herr von der IT}), gibt es keine Folge. Ab T-5 gehoeren auch die
 * Doppelpartikel {@code van der}, {@code van den}, {@code von der}, {@code von dem}, {@code van de} direkt hinter der
 * Anrede zum Namen, wenn danach ein Namenswort steht (Nachtrag T-4 Nr. 6 c); zwischen zwei Namenswoertern gibt es sie
 * nicht (Grenze G-23). Hinter {@code Kollege} und {@code Kollegin} gilt das alles nicht ({@code Kollege von Dataport}).
 *
 * <p>Eine Folge ist (1) optional eine Initiale (Grossbuchstabe, Punkt, ein U+0020, danach muss ein Namenswort folgen),
 * (2) ein Namenswort, (3) optional ein zweites Namenswort, durch genau ein U+0020 getrennt, auf Wunsch mit einem
 * Partikel. Ein <b>Namenswort</b> hat 2 bis 30 Zeichen, beginnt mit einem Grossbuchstaben, danach nur Buchstaben ohne
 * Grossbuchstaben; innen steht hoechstens je ein {@code -} oder Apostroph zwischen zwei Buchstaben, danach darf ein
 * Grossbuchstabe stehen. Jeder Bindestrich-Teil muss auch fuer sich die Form erfuellen und darf nicht auf der
 * Ausnahmeliste stehen (P-4). Kein Namenswort ist ein Wort, hinter dem ein kombinierendes Zeichen, eine Ziffer,
 * {@code _}, {@code @}, {@code \}, {@code /} oder {@code .} beziehungsweise {@code -} mit folgendem Buchstaben oder
 * folgender Ziffer steht, und ein Wort der Ausnahmeliste. Das erste Wort der Ausnahmeliste beendet die Folge ganz
 * (keine Folge), ein zweites Wort der Liste laesst die Folge nach dem ersten Wort enden.
 *
 * <p>Engere Form E-2 (Entscheidung der Hauptsitzung zu T-2, Plan 6.6): Ein zweites Namenswort mit mindestens sechs
 * Buchstaben, das auf {@code ung}, {@code heit}, {@code keit}, {@code schaft}, {@code tion}, {@code t} mit Umlaut
 * {@code ae} und {@code t}, oder {@code nis} endet (Vergleich ohne Gross-/Kleinschreibung), gehoert nicht zum Namen;
 * die Folge endet nach dem ersten Wort, ein davor gelesener Partikel gehoert dann nicht dazu (Grenze G-18). Ein
 * kuerzeres Wort (vier oder fuenf Zeichen wie {@code Jung} oder {@code Denis}) bleibt im Namen (Entscheidung der
 * Hauptsitzung zu T-3); ein Nachname ab sechs Zeichen mit einer dieser Endungen (wie {@code Hornung}) hinter einem
 * Vornamen bleibt dafuer stehen (Grenze G-20). Eine Rechtsform ({@code GmbH}, {@code AG}, {@code KG}, {@code mbH},
 * {@code eG}, {@code e. V.}, {@code e.V.}, {@code OHG}, {@code UG}, {@code Co.}) schon hinter dem ersten Namenswort
 * oder hinter dem zweiten macht die ganze Folge zu keiner (D-9 Nr. 2).
 *
 * <p>Die Klasse hat keinen Zustand; sie wirft keine Ausnahme mit Textinhalt.
 */
final class Namensfolge {

    /** Hoechste Zahl Zeichen eines Namenswortes (D-8). */
    static final int MAX_WORTLAENGE = 30;

    /** Die Partikel zwischen Vor- und Nachname (D-8), kleingeschrieben. */
    private static final List<String> PARTIKEL = List.of("von", "van", "de", "zu", "vom", "zur", "der", "den",
            "ten", "ter");

    /** Die Partikel, die hinter einer Anrede zum Namen gehoeren (nicht {@code der}, {@code den}, {@code vom} ...). */
    private static final List<String> ANREDE_PARTIKEL = List.of("von", "van", "de", "ten", "ter");

    /**
     * Doppelpartikel (Nachtrag T-4 Nr. 6 c): nur direkt hinter einer Anrede, und nur, wenn danach ein Namenswort steht
     * ({@code Herr von der IT} bleibt ohne Fund). Zwischen zwei Namenswoertern sind sie nicht eingebaut (Grenze G-23):
     * {@code Herr <Name> von der Hotline} oder {@code von der Kassenaerztlichen Vereinigung} wuerde ein Hauptwort oder
     * eine Organisation dahinter mitnehmen (Fehlalarmklasse, die der Negativkorpus nicht abdeckt).
     */
    private static final List<String> DOPPEL_PARTIKEL = List.of("van der", "van den", "von der", "von dem",
            "van de");

    /** Kuerzeste Laenge eines zweiten Wortes, auf das die engere Form E-2 wirkt ({@code Jung} bleibt Name). */
    private static final int MIN_LAENGE_HAUPTWORT = 6;

    private static final List<String> RECHTSFORMEN = List.of("GmbH", "AG", "KG", "mbH", "eG", "e. V.", "e.V.",
            "OHG", "UG", "Co.");

    /** Endungen eines zweiten Namenswortes, die es zum Hauptwort machen (E-2), kleingeschrieben. */
    private static final List<String> HAUPTWORT_ENDUNGEN = List.of("ung", "heit", "keit", "schaft", "tion",
            "t" + (char) 0xE4 + "t", "nis");

    /** Eine gelesene Folge: Beginn (mit Initiale), Ende (ausschliesslich) und Zahl der Namenswoerter; nur Zahlen. */
    record Folge(int start, int ende, int woerter) {
    }

    private Namensfolge() {
    }

    /**
     * Ende der Luecke ab {@code pos}: die Position hinter allen Lueckenzeichen (U+0020, U+00A0, U+202F, mit
     * {@code mitTab} auch Tabulator); kein Zeilenumbruch. Ohne Luecke ist das Ergebnis {@code pos}.
     */
    static int lueckeEnde(String text, int pos, boolean mitTab) {
        int i = pos;
        while (i < text.length() && NameZeichen.istLueckenzeichen(text.charAt(i), mitTab)) {
            i++;
        }
        return i;
    }

    /**
     * Ende der Titelkette ab {@code pos}: {@code Dr.}, {@code Prof.}, {@code med.} (je mit Luecke dahinter, beliebig
     * viele) werden uebersprungen. Ohne Titel ist das Ergebnis {@code pos}.
     */
    static int titelEnde(String text, int pos) {
        int p = pos;
        boolean weiter = true;
        while (weiter) {
            weiter = false;
            for (String titel : Ausloeser.TITEL) {
                if (NameZeichen.beginntMit(text, p, titel)) {
                    int q = lueckeEnde(text, p + titel.length(), false);
                    if (q > p + titel.length()) {
                        p = q;
                        weiter = true;
                        break;
                    }
                }
            }
        }
        return p;
    }

    /**
     * Liest eine Namensfolge ab {@code pos} (dem ersten Zeichen hinter Luecke und Titeln) ohne Komma-Form.
     *
     * @param text der Text
     * @param pos  Position des ersten Zeichens der Folge
     * @return die Folge oder {@code null}, wenn dort keine Folge beginnt
     */
    static Folge lese(String text, int pos) {
        return lese(text, pos, false);
    }

    /**
     * Liest eine Namensfolge hinter einer Anrede: wie {@link #lese(String, int)}, aber ein Partikel direkt davor
     * ({@code von}, {@code van}, {@code de}, {@code ten}, {@code ter}, ein U+0020, dann ein Name) gehoert zur Folge.
     *
     * @param text der Text
     * @param pos  Position des ersten Zeichens hinter Luecke und Titeln
     * @return die Folge (beginnt dann beim Partikel) oder {@code null}
     */
    static Folge leseHinterAnrede(String text, int pos) {
        for (String partikel : DOPPEL_PARTIKEL) {
            int q = pos + partikel.length();
            if (text.startsWith(partikel, pos) && q < text.length() && text.charAt(q) == ' ') {
                Folge name = lese(text, q + 1, false);
                return name == null ? null : new Folge(pos, name.ende(), name.woerter() + 1);
            }
        }
        for (String partikel : ANREDE_PARTIKEL) {
            int q = pos + partikel.length();
            if (text.startsWith(partikel, pos) && q < text.length() && text.charAt(q) == ' ') {
                Folge name = lese(text, q + 1, false);
                return name == null ? null : new Folge(pos, name.ende(), name.woerter() + 1);
            }
        }
        return lese(text, pos, false);
    }

    /**
     * Liest eine Namensfolge ab {@code pos} (dem ersten Zeichen hinter Luecke und Titeln).
     *
     * @param text      der Text
     * @param pos       Position des ersten Zeichens der Folge
     * @param kommaForm {@code true} hinter einem Rollenwort: {@code Nachname, Vorname} ist eine Folge (D-10)
     * @return die Folge oder {@code null}, wenn dort keine Folge beginnt
     */
    static Folge lese(String text, int pos, boolean kommaForm) {
        int n = text.length();
        int p = pos;
        boolean initiale = hatInitiale(text, p);
        if (initiale) {
            p += 3;
        }
        int ende = leseWort(text, p);
        if (ende < 0) {
            return null;
        }
        if (ende < n && text.charAt(ende) == ' ' && steheRechtsform(text, ende + 1)) {
            return null;
        }
        int woerter = 1;
        if (ende < n && text.charAt(ende) == ' ') {
            int q = hinterPartikel(text, ende + 1);
            int zweites = leseWort(text, q);
            if (zweites >= 0 && !hatHauptwortEndung(text, q, zweites)) {
                ende = zweites;
                woerter = 2;
            }
        }
        if (kommaForm && woerter == 1 && !initiale && ende < n && text.charAt(ende) == ',') {
            int nachKomma = leseWort(text, ende + 1 < n && text.charAt(ende + 1) == ' ' ? ende + 2 : ende + 1);
            if (nachKomma >= 0) {
                ende = nachKomma;
                woerter = 2;
            }
        }
        if (woerter == 2 && ende < n && text.charAt(ende) == ' ' && steheRechtsform(text, ende + 1)) {
            return null;
        }
        return new Folge(pos, ende, woerter);
    }

    /** Initiale: ein Grossbuchstabe, ein Punkt und genau ein U+0020. */
    private static boolean hatInitiale(String text, int p) {
        if (p + 2 >= text.length()) {
            return false;
        }
        int cp = text.codePointAt(p);
        return NameZeichen.istGross(cp) && Character.charCount(cp) == 1 && text.charAt(p + 1) == '.'
                && text.charAt(p + 2) == ' ';
    }

    /** Position hinter einem Partikel samt U+0020, sonst {@code p}. */
    private static int hinterPartikel(String text, int p) {
        for (String partikel : PARTIKEL) {
            if (text.startsWith(partikel, p) && p + partikel.length() < text.length()
                    && text.charAt(p + partikel.length()) == ' ') {
                return p + partikel.length() + 1;
            }
        }
        return p;
    }

    private static boolean steheRechtsform(String text, int q) {
        for (String form : RECHTSFORMEN) {
            if (text.startsWith(form, q)) {
                int e = q + form.length();
                if (form.charAt(form.length() - 1) == '.' || e >= text.length()
                        || !NameZeichen.istWortzeichen(text.codePointAt(e))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hatHauptwortEndung(String text, int von, int bis) {
        if (bis - von < MIN_LAENGE_HAUPTWORT) {
            return false;
        }
        for (String endung : HAUPTWORT_ENDUNGEN) {
            int laenge = endung.length();
            if (bis - von >= laenge && NameZeichen.beginntMit(text, bis - laenge, endung)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Liest ein Namenswort ab {@code p}.
     *
     * @return das Ende (ausschliesslich) oder {@code -1}, wenn dort kein Namenswort steht
     */
    static int leseWort(String text, int p) {
        int n = text.length();
        if (p >= n || !NameZeichen.istGross(text.codePointAt(p))) {
            return -1;
        }
        int i = p;
        int zeichen = 0;
        int teilStart = p;
        boolean amTeilAnfang = true;
        while (i < n) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp)) {
                if (!amTeilAnfang && NameZeichen.istGross(cp)) {
                    return -1;
                }
                amTeilAnfang = false;
                i += Character.charCount(cp);
            } else if ((cp == '-' || cp == '\'' || cp == (char) 0x2019) && i > p && !amTeilAnfang
                    && i + 1 < n && Character.isLetter(text.codePointAt(i + 1))) {
                if (cp == '-') {
                    if (Ausnahmen.enthaelt(text, teilStart, i)) {
                        return -1;
                    }
                    teilStart = i + 1;
                }
                i++;
                amTeilAnfang = true;
            } else {
                break;
            }
            zeichen++;
            if (zeichen > MAX_WORTLAENGE) {
                return -1;
            }
        }
        if (zeichen < 2 || !grenzeGut(text, i)) {
            return -1;
        }
        if (Ausnahmen.enthaelt(text, p, i) || (teilStart > p && Ausnahmen.enthaelt(text, teilStart, i))) {
            return -1;
        }
        return i;
    }

    /** Hinter dem Wort steht nichts, was es zum Teil einer Kennung, Adresse, eines Pfads oder Dateinamens macht. */
    private static boolean grenzeGut(String text, int i) {
        if (i >= text.length()) {
            return true;
        }
        int cp = text.codePointAt(i);
        if (NameZeichen.istKombinierend(cp) || Character.isDigit(cp) || cp == '_' || cp == '@' || cp == '\\'
                || cp == '/') {
            return false;
        }
        return !((cp == '.' || cp == '-') && i + 1 < text.length()
                && Character.isLetterOrDigit(text.codePointAt(i + 1)));
    }
}
