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
        while (i < n) {
            if (Ausloeser.kannBeginnen(text.charAt(i)) && istWortanfang(text, i)) {
                Ausloeser.Treffer treffer = Ausloeser.laengster(text, i);
                if (treffer != null) {
                    i = Math.max(liesHinterAusloeser(text, treffer, funde), i + 1);
                    continue;
                }
            }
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
        if (treffer.art() == Ausloeser.Art.ROLLE) {
            return liesHinterRollenwort(text, treffer.ende(), funde);
        }
        int luecke = Namensfolge.lueckeEnde(text, treffer.ende(), false);
        if (luecke == treffer.ende()) {
            return luecke;
        }
        boolean anrede = treffer.art() == Ausloeser.Art.ANREDE;
        int start = anrede ? Namensfolge.titelEnde(text, luecke) : luecke;
        Namensfolge.Folge folge = anrede ? Namensfolge.leseHinterAnrede(text, start) : Namensfolge.lese(text, start);
        if (folge == null) {
            return start;
        }
        funde.add(new Finding(NameTypen.NAME, text.substring(folge.start(), folge.ende()), folge.start(),
                folge.ende(), anrede ? KONFIDENZ_ANREDE : KONFIDENZ_KOLLEGE, QUELLE_ANREDE));
        return folge.ende();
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
