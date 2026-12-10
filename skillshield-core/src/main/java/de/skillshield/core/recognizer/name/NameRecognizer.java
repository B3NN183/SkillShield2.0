package de.skillshield.core.recognizer.name;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Erkennt Personennamen hinter eindeutigen Ausloesern (Feature personennamen-erkennung, Typ {@code NAME}). Der
 * Erkenner liest den Text einmal von links nach rechts, von Hand, ohne regulaeren Ausdruck und ohne Woerterbuch. Die
 * Ausgabe ist nach {@code start} sortiert und ueberlappungsfrei, weil jeder Fund hinter dem vorigen beginnt.
 *
 * <p><b>Stand T-3: Quelle {@link #QUELLE_ANREDE}.</b> Steht an einem Wortanfang eines der Woerter der geschlossenen
 * Liste D-4 ({@code Herr}, {@code Herrn}, {@code Hr.}, {@code Frau}, {@code Fr.}, {@code Dr.}, {@code Prof.}, dazu
 * {@code Kollege} und {@code Kollegin}; Gross-/Kleinschreibung gleichgueltig, ganzes Wort), dahinter eine Luecke
 * (U+0020, U+00A0, U+202F, kein Zeilenumbruch) und, hinter den Anreden, beliebig viele Titel ({@code Dr.},
 * {@code Prof.}, {@code med.}), dann eine Namensfolge nach D-8 (Klasse {@code Namensfolge}), ist die Folge ein Fund.
 * Der Fund ist nur die Folge; Ausloeser, Titel, Satzzeichen und Leerraum bleiben stehen. Konfidenz: Anrede 0,90
 * ({@link #KONFIDENZ_ANREDE}, sicher), Kollege 0,85 ({@link #KONFIDENZ_KOLLEGE}, wahrscheinlich). Es gibt keine Stufe
 * fraglich: Was die Regeln nicht besteht, ist kein Fund. Ohne Namenswort (kleingeschrieben, Zahl, Kennung, nur
 * Grossbuchstaben, innerer Grossbuchstabe, Wort der Ausnahmeliste, Rechtsform dahinter) ist es kein Fund; liest die
 * Folge nicht, liest die Hauptschleife am Anfang des Worts hinter der Luecke weiter (P-8), nie davor.
 *
 * <p><b>Stand T-4: Quelle {@link #QUELLE_ROLLE}.</b> Steht ein Rollenwort der geschlossenen Liste D-5 ({@code Melder},
 * {@code Bearbeiter}, {@code Ansprechpartner}, {@code Assigned to} u. a.) an einem Wortanfang und folgt hoechstens ein
 * U+0020 und dann {@code :} oder {@code =}, dahinter Leerzeichen oder Tabulatoren (auch keine, kein Zeilenumbruch),
 * dann eine Namensfolge, ist sie ein Fund mit Konfidenz 0,85 ({@link #KONFIDENZ_ROLLE}). Hier gilt zusaetzlich die
 * Komma-Form {@code Nachname, Vorname} (D-10, Klasse {@code Namensfolge}). Ohne Doppelpunkt ({@code Melder war ...})
 * gibt es keinen Fund. Hinter einer Anrede zaehlt ein Partikel ({@code von}, {@code van}, {@code de}, {@code ten},
 * {@code ter}) zum Namen.
 *
 * <p><b>Stand T-5: Quellen {@link #QUELLE_VON}, {@link #QUELLE_SIGNATUR}, {@link #QUELLE_GRUSS}.</b> Hinter den
 * Formeln der Liste D-6 ({@code gemeldet von}, {@code erstellt von}, {@code i. A.}, {@code im Auftrag von} u. a.)
 * steht nach einer Luecke eine Namensfolge (0,80). Eine Verabschiedung der Liste D-7.1 ({@code Viele Gruesse},
 * {@code LG}, {@code Best regards} u. a.) gilt nur am Zeilenanfang; der Name steht auf derselben Zeile oder in der
 * naechsten (auch hinter einer Leerzeile), und die Zeile besteht nur aus der Folge und hoechstens einem {@code ,}
 * oder {@code .} (0,80). Eine Begruessung der Liste D-7.2 ({@code Hallo}, {@code Guten Tag} u. a.) gilt nur am
 * Zeilenanfang und braucht direkt hinter der Folge ein {@code ,} oder {@code !} (0,75). Hinter einem Rollenwort darf
 * eine gegenderte Endung ({@code /in}, {@code *in}, {@code :in}, {@code _in}, {@code (in)}) stehen; die Komma-Form
 * gilt auch ohne Leerzeichen hinter dem Komma; Doppelpartikel ({@code van der}, {@code van den}, {@code von der},
 * {@code von dem}, {@code van de}) gehoeren direkt hinter einer Anrede zur Folge, wenn danach ein Namenswort steht;
 * zwischen zwei Namenswoertern sind sie nicht eingebaut (Grenze G-23; Nachtrag T-4 Nr. 6).
 *
 * <p><b>Stand T-6 (Nachtrag T-5 Nr. 5).</b> (a) Hinter den von-Formeln darf ein {@code :} stehen
 * ({@code Gemeldet von: ...}, hoechstens ein U+0020 davor, dahinter Leerzeichen und Tabulatoren, auch keine). (b) Die
 * Verabschiedungen gelten auch in der Umschrift ohne Umlaut ({@code Viele Gruesse}, {@code Mit freundlichen
 * Gruessen}). (d) Ein Zitatzeichen {@code >} (auch mehrfach, mit Leerraum dazwischen) und das geschuetzte Leerzeichen
 * zaehlen am Zeilenanfang nicht gegen den Zeilenanfang der Verabschiedung und der Begruessung. (c) Die Vorgabe "drei
 * Namenswoerter in der Namenszeile: die ersten zwei ersetzen" ist <b>nicht</b> eingebaut (396 Fehlalarme im
 * Negativ-Generator, Grenze G-27); eine Namenszeile mit mehr als der Folge bleibt ganz stehen (G-5). Die Namenszeile
 * unter einer zitierten Formel traegt selbst ein Zitatzeichen und ist deshalb kein Fund (Grenze G-26).
 *
 * <p><b>Regeln und Grenzen im Ueberblick.</b> Die Quellen und Konfidenzen (D-3), die Ausloeserlisten (D-4 bis D-7),
 * die Namensfolge (D-8), die Ausschluesse und die Ausnahmeliste (D-9), die Komma-Form (D-10), die Lueckenregel mit dem
 * Vorrang des Bestands (D-11) und die Platzhalter gleicher Werte (D-12) sind in der Paketbeschreibung
 * ({@code package-info}) vollstaendig aufgefuehrt, dort auch alle bekannten Grenzen G-1 bis G-27.
 *
 * <p><b>Ausnahmeliste und engere Form.</b> Die geschlossene Liste D-9 Nr. 1 steht in {@code Ausnahmen}; ein zweites
 * Namenswort ab sechs Zeichen auf {@code ung}, {@code heit}, {@code keit}, {@code schaft}, {@code tion},
 * {@code taet} (mit Umlaut) oder {@code nis} gehoert nicht zum Namen (E-2, Entscheidung der Hauptsitzung).
 *
 * <p><b>Vorrang des Bestands (D-11).</b> Der {@code TextScanner} ordnet Kandidaten dieses Typs als letzte Luecken-
 * stufe ein, auch hinter Profil und eigenen Begriffen (siehe dessen Javadoc und das des {@code ProfilScanner}).
 *
 * <p><b>Aufwand (OF-A4).</b> Jede Position wird von der Hauptschleife hoechstens einmal betreten; je Zeichen ein
 * {@code charAt}, ein Vergleich und ein Tabellenzugriff. Der Abgleich der Ausloeser beginnt nur an Wortanfaengen,
 * deren erstes Zeichen einen Ausloeser beginnen kann. Die Namensfolge liest hoechstens rund 80 Zeichen vorwaerts
 * (zwei Woerter zu 30, Partikel, Initiale, Rechtsform) und bricht dann ab; zurueckgelesen wird genau ein Zeichen.
 * Zusaetzlicher Speicher: konstant plus Funde. Es gibt weder Rekursion noch einen regulaeren Ausdruck.
 *
 * <p><b>Klartextfreiheit.</b> Der Erkenner hat keinen Zustand; er wirft nur {@link NullPointerException} mit der
 * Meldung {@code text}. Meldungen und {@code toString()} enthalten nie einen Fundwert.
 */
public final class NameRecognizer implements Recognizer {

    /** Quelle: Name hinter einer Anrede, einem Titel, {@code Kollege} oder {@code Kollegin} (D-3, D-4). */
    public static final String QUELLE_ANREDE = "name-anrede";

    /** Konfidenz hinter {@code Herr}, {@code Frau}, {@code Dr.}, {@code Prof.} und den Kuerzeln (D-3). */
    public static final double KONFIDENZ_ANREDE = 0.90;

    /** Konfidenz hinter {@code Kollege} und {@code Kollegin} (D-3). */
    public static final double KONFIDENZ_KOLLEGE = 0.85;

    /** Quelle: Name hinter einem Rollenwort mit Doppelpunkt oder Gleichheitszeichen (D-3, D-5, D-10). */
    public static final String QUELLE_ROLLE = "name-rolle";

    /** Konfidenz hinter einem Rollenwort ({@code Melder:}, {@code Bearbeiter:} ...; D-3). */
    public static final double KONFIDENZ_ROLLE = 0.85;

    /** Quelle: Name hinter {@code gemeldet von}, {@code erstellt von}, {@code i. A.} u. a. (D-3, D-6). */
    public static final String QUELLE_VON = "name-von";

    /** Konfidenz hinter den "von"- und "im Auftrag"-Formeln (D-3). */
    public static final double KONFIDENZ_VON = 0.80;

    /** Quelle: Name unter oder hinter einer Verabschiedung wie {@code Viele Gruesse} (D-3, D-7.1). */
    public static final String QUELLE_SIGNATUR = "name-signatur";

    /** Konfidenz der Verabschiedung (D-3). */
    public static final double KONFIDENZ_SIGNATUR = 0.80;

    /** Quelle: Name hinter einer Begruessung am Zeilenanfang wie {@code Hallo Anna,} (D-3, D-7.2). */
    public static final String QUELLE_GRUSS = "name-gruss";

    /** Konfidenz der Begruessung, die schwaechste Quelle (D-3). */
    public static final double KONFIDENZ_GRUSS = 0.75;

    /**
     * Durchsucht den Text.
     *
     * @param text der Text, nicht {@code null}
     * @return unveraenderliche, sortierte, ueberlappungsfreie Liste der Funde
     * @throws NullPointerException bei {@code null} (Meldung {@code text})
     */
    @Override
    public List<Finding> detect(String text) {
        Objects.requireNonNull(text, "text");
        List<Finding> funde = new ArrayList<>();
        int n = text.length();
        int i = 0;
        boolean zeilenanfang = true;
        while (i < n) {
            char c = text.charAt(i);
            if (NameZeichen.istZeilenumbruch(c)) {
                zeilenanfang = true;
                i++;
                continue;
            }
            if (c == ' ' || c == '\t' || c == (char) 0xA0) {
                i++;
                continue;
            }
            if (c == '>' && zeilenanfang) {
                // Zitatzeichen am Zeilenanfang (auch mehrfach, mit Leerraum dazwischen) zaehlen nicht gegen den
                // Zeilenanfang (Nachtrag T-5 Nr. 5 d); mitten in einer Zeile ist der Merker ohnehin schon gesetzt
                i++;
                continue;
            }
            if (Ausloeser.kannBeginnen(c) && istWortanfang(text, i)) {
                Ausloeser.Treffer treffer = Ausloeser.laengster(text, i, zeilenanfang);
                if (treffer != null) {
                    i = Math.max(liesHinterAusloeser(text, treffer, funde), i + 1);
                    zeilenanfang = false;
                    continue;
                }
            }
            zeilenanfang = false;
            i++;
        }
        return funde.isEmpty() ? List.of() : List.copyOf(funde);
    }

    /**
     * Wortanfang: am Textbeginn oder hinter einem Zeichen, das kein Wortzeichen ist und keines aus
     * {@code _ - . @ \ /} (ein Ausloeser in {@code xHerr}, {@code Haus-Dr.} oder {@code \Herr} gilt nicht).
     */
    private static boolean istWortanfang(String text, int i) {
        if (i == 0) {
            return true;
        }
        char davor = text.charAt(i - 1);
        if (davor < 128) {
            return !((davor >= 'a' && davor <= 'z') || (davor >= 'A' && davor <= 'Z')
                    || (davor >= '0' && davor <= '9') || "_-.@\\/".indexOf(davor) >= 0);
        }
        int cp = text.codePointBefore(i);
        return !NameZeichen.istWortzeichen(cp);
    }

    /**
     * Liest hinter einem Ausloeser die Luecke, die Titel und die Namensfolge und legt einen Fund ab.
     *
     * @return die Position, an der die Hauptschleife weiterliest (hinter dem Fund, sonst am Anfang des Worts hinter
     *         der Luecke und den Titeln, nie davor)
     */
    private static int liesHinterAusloeser(String text, Ausloeser.Treffer treffer, List<Finding> funde) {
        Ausloeser.Art art = treffer.art();
        if (art == Ausloeser.Art.ROLLE) {
            return liesHinterRollenwort(text, treffer.ende(), funde);
        }
        if (art == Ausloeser.Art.SIGNATUR) {
            return liesHinterSignatur(text, treffer.ende(), funde);
        }
        if (art == Ausloeser.Art.VON) {
            return liesHinterVon(text, treffer.ende(), funde);
        }
        int luecke = Namensfolge.lueckeEnde(text, treffer.ende(), false);
        if (luecke == treffer.ende()) {
            return luecke;
        }
        boolean anrede = art == Ausloeser.Art.ANREDE;
        int start = anrede ? Namensfolge.titelEnde(text, luecke) : luecke;
        Namensfolge.Folge folge = anrede ? Namensfolge.leseHinterAnrede(text, start) : Namensfolge.lese(text, start);
        if (folge == null) {
            return start;
        }
        if (art == Ausloeser.Art.GRUSS) {
            // D-7.2: direkt hinter der Folge muss ein Komma oder ein Ausrufezeichen stehen
            int e = folge.ende();
            if (e >= text.length() || (text.charAt(e) != ',' && text.charAt(e) != '!')) {
                return start;
            }
            return fund(text, folge, KONFIDENZ_GRUSS, QUELLE_GRUSS, funde);
        }
        return fund(text, folge, anrede ? KONFIDENZ_ANREDE : KONFIDENZ_KOLLEGE, QUELLE_ANREDE, funde);
    }

    /**
     * "von"- und "im Auftrag"-Formel (D-6): hinter der Formel entweder eine Luecke (mindestens ein Zeichen) und die
     * Namensfolge, oder (ab T-6, Nachtrag T-5 Nr. 5 a) hoechstens ein U+0020, ein {@code :}, dahinter Leerzeichen und
     * Tabulatoren (auch keine, kein Zeilenumbruch) und die Namensfolge ({@code Gemeldet von: ...}).
     *
     * @return die Position, an der die Hauptschleife weiterliest (hinter dem Fund, sonst am Anfang des Worts hinter
     *         der Luecke)
     */
    private static int liesHinterVon(String text, int ende, List<Finding> funde) {
        int p = ende;
        if (p < text.length() && text.charAt(p) == ' ') {
            p++;
        }
        boolean doppelpunkt = p < text.length() && text.charAt(p) == ':';
        int start = doppelpunkt
                ? Namensfolge.lueckeEnde(text, p + 1, true)
                : Namensfolge.lueckeEnde(text, ende, false);
        if (!doppelpunkt && start == ende) {
            return start;
        }
        Namensfolge.Folge folge = Namensfolge.lese(text, start);
        if (folge == null) {
            return start;
        }
        return fund(text, folge, KONFIDENZ_VON, QUELLE_VON, funde);
    }

    private static int fund(String text, Namensfolge.Folge folge, double konfidenz, String quelle,
            List<Finding> funde) {
        funde.add(new Finding(NameTypen.NAME, text.substring(folge.start(), folge.ende()), folge.start(),
                folge.ende(), konfidenz, quelle));
        return folge.ende();
    }

    /**
     * Verabschiedung (D-7.1): hinter der Formel, optional {@code ,}, entweder auf derselben Zeile nach einer Luecke
     * eine Folge (optional {@code ,} oder {@code .}, dann nur noch Leerraum bis zum Zeilenende), oder - wenn die
     * Formelzeile sonst leer ist - in der naechsten Zeile oder, wenn diese nur Leerraum enthaelt, in der uebernaechsten
     * die Namenszeile (nur eine Folge, optional {@code ,} oder {@code .}). Gelesen wird nie mehr als die Formelzeile,
     * eine Leerzeile und die Namenszeile.
     *
     * @return die Position, an der die Hauptschleife weiterliest (hinter dem Fund, sonst am Ende des Leerraums hinter
     *         der Formel)
     */
    private static int liesHinterSignatur(String text, int ende, List<Finding> funde) {
        int n = text.length();
        int p = ende;
        if (p < n && text.charAt(p) == ',') {
            p++;
        }
        int g = Namensfolge.lueckeEnde(text, p, true);
        if (g < n && !NameZeichen.istZeilenumbruch(text.charAt(g))) {
            int luecke = Namensfolge.lueckeEnde(text, p, false);
            if (luecke == p) {
                return g;
            }
            int weiter = liesNamenszeile(text, luecke, funde);
            return weiter < 0 ? g : weiter;
        }
        if (g >= n) {
            return g;
        }
        int z = naechsteZeile(text, g);
        int a = Namensfolge.lueckeEnde(text, z, true);
        if (a < n && NameZeichen.istZeilenumbruch(text.charAt(a))) {
            z = naechsteZeile(text, a);
            a = Namensfolge.lueckeEnde(text, z, true);
        }
        if (a >= n || NameZeichen.istZeilenumbruch(text.charAt(a))) {
            return g;
        }
        int weiter = liesNamenszeile(text, a, funde);
        return weiter < 0 ? g : weiter;
    }

    /** Anfang der Zeile hinter dem Zeilenumbruch an {@code umbruch}; CR LF gilt als ein Umbruch. */
    private static int naechsteZeile(String text, int umbruch) {
        boolean crlf = text.charAt(umbruch) == '\r' && umbruch + 1 < text.length()
                && text.charAt(umbruch + 1) == '\n';
        return umbruch + (crlf ? 2 : 1);
    }

    /**
     * Eine Folge ab {@code start}, optional {@code ,} oder {@code .}, dann nur Leerraum bis Zeilenende oder Textende.
     *
     * @return das Ende des Fundes oder {@code -1}, wenn die Zeile mehr enthaelt
     */
    private static int liesNamenszeile(String text, int start, List<Finding> funde) {
        Namensfolge.Folge folge = Namensfolge.lese(text, start);
        if (folge == null) {
            return -1;
        }
        int e = folge.ende();
        if (e < text.length() && (text.charAt(e) == ',' || text.charAt(e) == '.')) {
            e++;
        }
        int r = Namensfolge.lueckeEnde(text, e, true);
        if (r < text.length() && !NameZeichen.istZeilenumbruch(text.charAt(r))) {
            return -1;
        }
        return fund(text, folge, KONFIDENZ_SIGNATUR, QUELLE_SIGNATUR, funde);
    }

    /**
     * Rollenwort (D-5): hoechstens ein U+0020, dann {@code :} oder {@code =}, dahinter beliebig viele Leerzeichen und
     * Tabulatoren (auch keine), kein Zeilenumbruch, dann eine Namensfolge mit Komma-Form (D-10).
     *
     * @return die Position, an der die Hauptschleife weiterliest (hinter dem Fund, sonst am Anfang des Worts hinter
     *         der Luecke, ohne Doppelpunkt hinter dem Rollenwort)
     */
    private static int liesHinterRollenwort(String text, int ende, List<Finding> funde) {
        int p = ende;
        if (p < text.length() && text.charAt(p) == ' ') {
            p++;
        }
        if (p >= text.length() || (text.charAt(p) != ':' && text.charAt(p) != '=')) {
            return ende;
        }
        int start = Namensfolge.lueckeEnde(text, p + 1, true);
        Namensfolge.Folge folge = Namensfolge.lese(text, start, true);
        if (folge == null) {
            return start;
        }
        funde.add(new Finding(NameTypen.NAME, text.substring(folge.start(), folge.ende()), folge.start(),
                folge.ende(), KONFIDENZ_ROLLE, QUELLE_ROLLE));
        return folge.ende();
    }
}
