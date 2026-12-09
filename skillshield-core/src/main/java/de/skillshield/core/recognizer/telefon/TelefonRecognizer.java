package de.skillshield.core.recognizer.telefon;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Erkennt Telefon-, Fax- und Mobilnummern (Feature telefonnummern-erkennung, Typ {@code TELEFON}). Der Erkenner liest
 * den Text einmal von links nach rechts, von Hand und ohne regulaeren Ausdruck. Die Ausgabe ist nach {@code start}
 * sortiert und ueberlappungsfrei, weil jeder Fund hinter dem vorigen beginnt.
 *
 * <p><b>Kontextwort (D-4, Quelle {@link #QUELLE_KONTEXT}, 0,90).</b> Steht an einem Wortanfang eines der Woerter der
 * geschlossenen Liste D-4 ({@code Tel}, {@code Tel.}, {@code Tel.-Nr.}, {@code Telefon}, {@code Fax}, {@code Mobil},
 * {@code Handy}, {@code Rueckruf}, {@code Rueckruf unter}, {@code erreichbar unter}, {@code Phone}, {@code Mobile} und
 * die weiteren Eintraege, siehe {@code Kontextwoerter}; Gross-/Kleinschreibung gleichgueltig, ganzes Wort), und
 * beginnt hinter nur Leerzeichen und Tabulatoren (hoechstens ein {@code :} oder {@code =}, kein Zeilenumbruch) eine
 * Nummer nach D-7, ist die ganze Nummer ein Fund, wenn sie 6 bis 17 Ziffern hat (mit Landesvorwahl, ohne die
 * {@code 0} in {@code (0)}), keine plausible Datumsform beginnt (D-8 Nr. 2, P-4) und hinter ihr kein Wortzeichen
 * steht. Mit Kontextwort darf die Nummer jede Landesvorwahl haben; {@code Tel. 004930...} ohne Trenner ist ein Fund.
 * Ein anderes Wort zwischen Kontextwort und Nummer (G-2), zu wenige oder zu viele Ziffern und ein Zeilenumbruch
 * dazwischen sind kein Fund.
 *
 * <p><b>Durchwahl (D-5, Quelle {@link #QUELLE_DURCHWAHL}, 0,85).</b> Nach {@code Durchwahl}, {@code Durchwahl-Nr.} und
 * {@code Nebenstelle} genuegen 3 bis 17 Ziffern; direkt vor der ersten Ziffer darf ein einzelnes {@code -} stehen, es
 * gehoert nicht zum Fund. Hinter einem Wort dieser Liste gilt immer die Quelle {@link #QUELLE_DURCHWAHL}, auch bei
 * {@code +49} (P-6).
 *
 * <p><b>Landesvorwahl (D-6).</b> Eine Nummer, die mit {@code +49} oder {@code 0049} beginnt, ist
 * auch ohne Kontextwort ein Fund; bei {@code 0049} muss direkt dahinter ein Trenner der Nummer (Leerzeichen,
 * {@code -}, {@code /}) oder {@code (0)} stehen, {@code 004930...} ohne Trenner ist ohne Kontextwort eine
 * Ziffernfolge und kein Fund (Aenderung von D-6 durch die Hauptsitzung; {@code +49} braucht keinen Trenner). Quelle
 * {@link #QUELLE_LANDESVORWAHL}, Konfidenz {@link #KONFIDENZ_SICHER}, Stufe sicher, wenn
 * <ul>
 * <li>vor dem {@code +} oder der ersten {@code 0} kein Wortzeichen (Buchstabe, Ziffer, kombinierendes Zeichen,
 * {@code _}) und keines der Zeichen {@code . - / \ @ #} steht (die Nummer beginnt am Wortanfang, nie in einer
 * Kennung, einem Pfad oder einer Adresse),</li>
 * <li>die Nummer nach D-7 gelesen werden kann ({@code Rufnummer}) und hinter {@code 49} beziehungsweise
 * {@code 0049} 5 bis 13 Ziffern stehen (ohne die {@code 0} in {@code (0)}),</li>
 * <li>hinter der Nummer kein Wortzeichen steht ({@code +49 30 23125123abc} und {@code ..._x} sind kein Fund) und</li>
 * <li>die ersten drei Gruppen keine plausible Datumsform bilden (D-8 Nr. 2, P-4).</li>
 * </ul>
 * Der Fund umfasst die ganze Nummer von {@code +} oder {@code 0049} bis zur letzten Ziffer; {@code .}, {@code ,},
 * {@code ;}, {@code )} und Anfuehrungszeichen dahinter gehoeren nicht dazu (D-2). Hat eine gelesene Kette zu viele oder
 * zu wenige Ziffern, ist die ganze Kette kein Fund, kein Teilfund; gelesen wird hinter der Kette weiter. Andere
 * Landesvorwahlen (G-4), Ziffernfolgen ohne {@code +49}/{@code 0049} (G-1) und Zahlen mit Plus ({@code +49 Tage},
 * {@code +49%}, {@code +49,90}, {@code +49.123.456}) loesen nichts aus. Hat eine Nummer Kontextwort und
 * {@code +49}, gilt die Quelle des Kontextwortes (D-9).
 *
 * <p><b>Konfidenzen (D-9).</b> {@link #QUELLE_KONTEXT}: 0,90 sicher; {@link #QUELLE_LANDESVORWAHL}: 0,90 sicher;
 * {@link #QUELLE_DURCHWAHL}: 0,85 wahrscheinlich. Es gibt keine Stufe fraglich: Was die Regeln nicht besteht, ist kein
 * Fund.
 *
 * <p><b>Vorrang des Bestands (D-10).</b> Der {@code TextScanner} ordnet Kandidaten dieses Typs in einer eigenen
 * Lueckenstufe hinter den Servern ein: Sie werden auf die Teile ausserhalb aller Funde des bisherigen Scans
 * zugeschnitten; liegt ein Kandidat ganz in einem bestehenden Fund (KV-Nummer, URL, Pfad, E-Mail, IPv4), entfaellt
 * er, und jede Position bleibt geschuetzt. Ein Profil-Fund, der ganz in einem Fund dieses Erkenners liegt, entfaellt;
 * ein Profil-Fund ohne Ueberlappung bleibt unveraendert.
 *
 * <p><b>Aufwand (OF-A4).</b> Jede Position wird von der Hauptschleife hoechstens einmal betreten; eine gelesene Kette
 * wird uebersprungen ({@code weiter} liegt immer hinter dem Beginn der Kette). Zurueckgelesen wird hoechstens ein
 * Zeichen (die Grenze davor) und innerhalb der Kette eine Trennerfolge von drei Zeichen. Zusaetzlicher Speicher:
 * konstant plus Funde. Es gibt weder Rekursion noch einen regulaeren Ausdruck.
 *
 * <p><b>Klartextfreiheit.</b> Der Erkenner hat keinen Zustand; er wirft nur {@link NullPointerException} mit der
 * Meldung {@code text}. Meldungen und {@code toString()} enthalten nie einen Fundwert.
 *
 * <p><b>Bekannte Grenzen dieses Standes</b> (Test {@code bekannteGrenze...} in {@code TelefonGrenzenTest}): G-1
 * nationale Nummer ohne Kontextwort und ohne {@code +49}/{@code 0049} bleibt stehen; G-4 andere Landesvorwahlen ohne
 * Kontextwort bleiben stehen; G-5 eine Nummer in URL, Pfad oder E-Mail-Adresse geht im Bestandsfund auf; in einem
 * Windows-Pfad mit Leerzeichen endet der Pfad-Fund am ersten Leerzeichen, der Rest einer {@code +49}-Nummer dahinter
 * ist kein Fund und bleibt im Klartext (Luecke des Bestands, Nachtrag zu T-3 Nr. 3); G-7 verschiedene Schreibweisen
 * derselben Nummer haben verschiedene Platzhalter; G-15 ein Tabulator oder Zeilenumbruch in der Nummer
 * beendet sie. Mit dem Kontextwort kommen dazu: G-2 ein Wort zwischen Kontextwort und Nummer; G-3 Durchwahl und
 * Kurznummer ohne Stichwort ({@code 110}, {@code 112}); G-6 Kontextwort und Nummer in verschiedenen Zeilen
 * (Tabellenkopf); G-8 nur die erste Nummer hinter einem Kontextwort; G-9 Punkt, Komma und Doppelpunkt sind keine
 * Trenner; G-10 eine Datumsform mit Leerzeichen als Trenner ist ein Fund; G-11 eine zweistellige Zahl mit Leerzeichen
 * davor gehoert zur Nummer; G-12 nur Deutsch und Englisch; G-13 eine Zahl hinter einem Kontextwort, die kein Telefon
 * ist, ist ein Fund; G-14 ein Kontextwort in zerlegter Schreibweise oder mit {@code I} mit Punkt ist keins; G-16 eine
 * Nummer, die mit einer Datumsform beginnt, ist ganz kein Fund; G-17 Kontextwoerter mit anderem Bindestrich-Zusatz als
 * in der Liste sind keine.
 */
public final class TelefonRecognizer implements Recognizer {

    /** Quelle: Nummer hinter einem Kontextwort der Liste D-4 (D-9). */
    public static final String QUELLE_KONTEXT = "telefon-kontext";

    /** Quelle: Nummer hinter einem Wort der Liste D-5 (D-9). */
    public static final String QUELLE_DURCHWAHL = "telefon-durchwahl";

    /** Quelle: Nummer mit {@code +49} oder {@code 0049} ohne Kontextwort (D-9). */
    public static final String QUELLE_LANDESVORWAHL = "telefon-landesvorwahl";

    /** Konfidenz der Stufe sicher (D-9). */
    public static final double KONFIDENZ_SICHER = 0.90;

    /** Konfidenz der Stufe wahrscheinlich bei Durchwahl-Kontext (D-9). */
    public static final double KONFIDENZ_DURCHWAHL = 0.85;

    /** Kleinste Zahl Ziffern hinter einem Kontextwort der Liste D-4. */
    static final int MIN_ZIFFERN_KONTEXT = 6;

    /** Kleinste Zahl Ziffern hinter einem Kontextwort der Liste D-5. */
    static final int MIN_ZIFFERN_DURCHWAHL = 3;

    /** Groesste Zahl Ziffern einer Nummer hinter einem Kontextwort (D-4, D-5, einschliesslich Landesvorwahl). */
    static final int MAX_ZIFFERN = 17;

    /** Kleinste Zahl Ziffern hinter {@code +49} oder {@code 0049} (D-6). */
    static final int MIN_ZIFFERN_NACH_LANDESVORWAHL = 5;

    /** Groesste Zahl Ziffern hinter {@code +49} oder {@code 0049} (D-6). */
    static final int MAX_ZIFFERN_NACH_LANDESVORWAHL = 13;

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
            if (istWortanfang(text, i)) {
                Kontextwoerter.Treffer wort = Kontextwoerter.laengster(text, i);
                if (wort != null) {
                    i = liesHinterKontextwort(text, wort, funde);
                    continue;
                }
            }
            if (istLandesvorwahlAusloeser(text, i)) {
                Rufnummer.Kette kette = Rufnummer.lese(text, i);
                if (istLandesvorwahlFund(kette)) {
                    funde.add(new Finding(TelefonTypen.TELEFON, text.substring(kette.start(), kette.ende()),
                            kette.start(), kette.ende(), KONFIDENZ_SICHER, QUELLE_LANDESVORWAHL));
                }
                i = kette.weiter();
            } else {
                i += Character.charCount(text.codePointAt(i));
            }
        }
        return List.copyOf(funde);
    }

    /** Wortanfang: am Textbeginn oder hinter einem Zeichen, das kein Wortzeichen ist. */
    private static boolean istWortanfang(String text, int i) {
        return i == 0 || !TelefonZeichen.istWortzeichen(text.codePointBefore(i));
    }

    /**
     * Liest hinter einem Kontextwort die Luecke und, wenn dort eine Nummer beginnt, die Kette (D-4, D-5). Ein Fund
     * entsteht nur, wenn hinter der Kette kein Wortzeichen steht, sie keine Datumsform hat und die Ziffernzahl
     * stimmt (D-4: 6 bis 17, D-5: 3 bis 17). Die Kette wird immer ganz uebersprungen; beginnt keine Nummer, geht es
     * hinter der Luecke weiter (Lueckenzeichen koennen weder ein Kontextwort noch einen Ausloeser beginnen).
     *
     * @return die Position, an der die Hauptschleife weiterliest (stets hinter dem Beginn des Kontextwortes)
     */
    private static int liesHinterKontextwort(String text, Kontextwoerter.Treffer wort, List<Finding> funde) {
        boolean durchwahl = wort.art() == Kontextwoerter.Art.DURCHWAHL;
        int j = Kontextwoerter.hinterLuecke(text, wort.ende(), wort.art());
        if (!Rufnummer.beginntNummer(text, j)) {
            return j;
        }
        Rufnummer.Kette kette = Rufnummer.lese(text, j);
        int min = durchwahl ? MIN_ZIFFERN_DURCHWAHL : MIN_ZIFFERN_KONTEXT;
        if (kette.grenzeGut() && !kette.datum() && kette.ziffern() >= min && kette.ziffern() <= MAX_ZIFFERN) {
            funde.add(new Finding(TelefonTypen.TELEFON, text.substring(kette.start(), kette.ende()), kette.start(),
                    kette.ende(), durchwahl ? KONFIDENZ_DURCHWAHL : KONFIDENZ_SICHER,
                    durchwahl ? QUELLE_DURCHWAHL : QUELLE_KONTEXT));
        }
        return kette.weiter();
    }

    private static boolean istLandesvorwahlFund(Rufnummer.Kette kette) {
        return kette.grenzeGut() && !kette.datum()
                && kette.ziffernNachLandesvorwahl() >= MIN_ZIFFERN_NACH_LANDESVORWAHL
                && kette.ziffernNachLandesvorwahl() <= MAX_ZIFFERN_NACH_LANDESVORWAHL;
    }

    /**
     * Hinter {@code 0049} ohne Kontextwort steht ein Trenner der Nummer (Leerzeichen einschliesslich geschuetztem,
     * {@code -}, {@code /}) oder die Form {@code (0)} (Aenderung von D-6 durch die Hauptsitzung zu T-3); folgt
     * unmittelbar eine Ziffer oder etwas anderes, ist es keine Landesvorwahl, sondern eine Ziffernfolge.
     */
    private static boolean trennerHinter0049(String text, int pos) {
        return pos < text.length() && (TelefonZeichen.istTrenner(text.charAt(pos)) || text.startsWith("(0)", pos));
    }

    /** {@code +49} oder {@code 0049} an {@code i}, davor kein Wortzeichen und keines aus {@code . _ - / \ @ #}. */
    private static boolean istLandesvorwahlAusloeser(String text, int i) {
        boolean plus = text.startsWith("+49", i);
        if (!plus && !text.startsWith("0049", i)) {
            return false;
        }
        if (!plus && !trennerHinter0049(text, i + 4)) {
            return false;
        }
        if (i == 0) {
            return true;
        }
        int davor = text.codePointBefore(i);
        return !TelefonZeichen.istWortzeichen(davor) && "._-/\\@#".indexOf(davor) < 0;
    }
}
