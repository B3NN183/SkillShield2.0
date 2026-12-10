package de.skillshield.core.recognizer.server.standoracle;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.server.ServerTypen;
import java.util.List;

/**
 * Die FQDN-Regel (Anforderung D-4, Plan server-hosts-erkennung, Kapitel 1.3): ein Servername mit Domaene und
 * internem Suffix im freien Text. Paketintern; der {@link ServerRecognizer} ruft sie auf. Die Regel liest den Text
 * von Hand, ohne regulaeren Ausdruck und ohne Netzwerkklassen; es gibt keine Namensaufloesung.
 *
 * <p><b>Lauf:</b> maximale Folge aus ASCII-Buchstaben, ASCII-Ziffern, {@code -} und {@code .}. Je Lauf gilt:
 * <ol>
 * <li>Grenze davor: das Zeichen (Codepoint) vor dem Lauf ist kein Wortzeichen ({@link ServerZeichen#istWortzeichen}),
 * nicht {@code _} und nicht {@code @}. {@code .} und {@code -} koennen nicht davor stehen, sie gehoeren zum Lauf.</li>
 * <li>Alle abschliessenden {@code .} am Laufende werden abgezogen (Satzende, {@code ...}; Nachtrag zu T-4); ein
 * abschliessendes {@code -} wird nicht abgezogen (G-13a). Was uebrig bleibt, ist die Kette. Der Fund endet vor dem
 * ersten abgezogenen Punkt.</li>
 * <li>Grenze dahinter: das Zeichen hinter dem Lauf ist kein Wortzeichen und nicht {@code _}. Port, {@code /},
 * Anfuehrungszeichen, Klammern, {@code ,}, {@code ;}, {@code :} und Leerraum sind erlaubt.</li>
 * <li>Die ganze Kette wird geprueft (kein Teilstueck, keine Suche nach einer kuerzeren Kette im Lauf): Laenge
 * hoechstens 253; Zerlegung an {@code .} in Labels; jedes Label hat 1 bis 63 Zeichen und beginnt und endet mit einem
 * ASCII-Buchstaben oder einer ASCII-Ziffer; mindestens drei Labels; das erste Label enthaelt einen ASCII-Buchstaben;
 * das letzte Label
 * (ASCII, Gross-/Kleinschreibung gleichgueltig) steht in {@link #SUFFIXE}.</li>
 * <li>Besteht die Kette, ist sie ein Kandidat: Typ {@code HOST}, Konfidenz {@link #KONFIDENZ}, Quelle
 * {@link ServerRecognizer#QUELLE_FQDN}. Weiter geht es hinter dem Lauf.</li>
 * </ol>
 *
 * <p><b>Folgen</b> (je Beispiel ein Test in {@code FqdnRegelTest} und {@code FqdnGrenzenTest}):
 * {@code .config.dev.local} beginnt mit {@code .} (leeres erstes Label): kein Fund; {@code a..b.local} hat ein leeres
 * Label: kein Fund, auch kein {@code b.local}; {@code x.a.b.local} ist die ganze Kette; {@code a.b.local.json} hat das
 * letzte Label {@code json}; {@code a.b.local_x} hat {@code _} dahinter; {@code buero} mit Umlaut ({@code ue}) vor
 * {@code ro.kvbsp.local}: der Umlaut ist ein Wortzeichen vor dem Lauf, es gibt weder Fund noch Teilfund;
 * {@code _ldap._tcp.kvbsp.local} hat {@code _} vor jedem Lauf; {@code t.krueger&#64;srv.kvbsp.local} hat {@code @} davor.
 *
 * <p><b>Laufzeit:</b> Jedes Zeichen wird als Teil genau eines Laufs gelesen; die Pruefung eines Laufs ist linear in
 * seiner Laenge und bricht bei einer Laenge ueber 253 sofort ab (ein Label aus einer Million Buchstaben, {@code a.}
 * oder {@code a-} unendlich wiederholt: je ein Lauf, linear). Die Leseposition wird nie zurueckgesetzt; zusaetzlicher
 * Speicher ist konstant, dazu die Kandidaten. Keine Rekursion, kein regulaerer Ausdruck. Die Regel haelt keinen
 * Zustand und nennt in keiner Meldung einen Text.
 *
 * <p><b>Bekannte Grenzen</b> (Tests {@code bekannteGrenze...} in {@code FqdnGrenzenTest}, {@code ServerProfilTest}):
 * <ul>
 * <li>G-1: Ein Server in einer URL, einem UNC-Pfad, einem Pfad oder einer E-Mail-Adresse liegt im Bestandsfund
 * (D-11, D-12) und hat dort keinen eigenen Platzhalter; die Lueckenregel des {@code TextScanner} laesst den
 * Bestandsfund unveraendert.</li>
 * <li>G-2: Namen mit zwei Labels ({@code srv01.local}, {@code fileserver.lan}, {@code appsettings.local}) sind im
 * freien Text kein Fund (Dateinamen).</li>
 * <li>G-3: Weitere interne Suffixe ({@code kvbsp.de} oder eine selbst gewaehlte Endung) werden nicht erkannt; die
 * Liste {@link #SUFFIXE} ist im Code fest, im Profil nicht erweiterbar. Ein Profil-Praefix-Fund
 * ({@code srv-app07.kvbsp.de}) wird nur bis zum Punkt ersetzt.</li>
 * <li>G-4 (FQDN-Teil): Ein Kurzname ohne Suffix ({@code dbsrv-ora01}) ist ohne Profil kein Fund; Kontextwoerter
 * ({@code Server:}, {@code Host:}) aendern daran nichts (D-5).</li>
 * <li>G-5: {@code dbsrv-ora01.kvbsp.local} und der Kurzname {@code dbsrv-ora01} (Profil-Fund) sind verschiedene
 * Zeichenfolgen und haben verschiedene Platzhalter.</li>
 * <li>G-13a: Ein Bindestrich direkt hinter dem Suffix ({@code app01.kvbsp.local-}, {@code der
 * app01.kvbsp.local-Dienst}) ist kein Fund: das letzte Label ist dann {@code local-} oder {@code local-Dienst}
 * und kein internes Suffix (bewusst, fehlalarmarm).</li>
 * <li>G-12: Im Fund steht nur ASCII; ein Name mit Umlaut oder anderem Nicht-ASCII-Zeichen ist kein Fund und kein
 * Teilfund (P-6: kombinierende Zeichen zaehlen an den Grenzen als Buchstaben).</li>
 * </ul>
 */
final class FqdnRegel {

    /**
     * Die internen Suffixe (D-4 Nr. 1): geschlossene, pflegbare Liste, nur ASCII-Kleinbuchstaben. Eine Erweiterung im
     * Profil gibt es in diesem Feature nicht (G-3).
     */
    static final List<String> SUFFIXE = List.of("local", "intern", "lan", "corp", "internal");

    /** Konfidenz eines FQDN-Funds (D-10), Stufe sicher. */
    static final double KONFIDENZ = 0.90;

    private static final int MAX_KETTE = 253;
    private static final int MAX_LABEL = 63;
    private static final int MIN_LABELS = 3;

    private FqdnRegel() {
    }

    /**
     * Fuegt alle FQDN-Kandidaten des Textes hinzu, aufsteigend nach {@code start} und ueberlappungsfrei (die Laeufe
     * sind disjunkt).
     *
     * @param text der Text, nicht {@code null}
     * @param ziel die Liste, an die die Kandidaten angehaengt werden
     */
    static void finde(String text, List<Finding> ziel) {
        int n = text.length();
        int i = 0;
        while (i < n) {
            if (!istLaufzeichen(text.charAt(i))) {
                i++;
                continue;
            }
            int start = i;
            while (i < n && istLaufzeichen(text.charAt(i))) {
                i++;
            }
            int ende = i;
            if (!grenzeDavor(text, start) || !grenzeDahinter(text, ende)) {
                continue;
            }
            int kettenEnde = ende;
            while (kettenEnde > start && text.charAt(kettenEnde - 1) == '.') {
                kettenEnde--;
            }
            if (istKette(text, start, kettenEnde)) {
                ziel.add(new Finding(ServerTypen.HOST, text.substring(start, kettenEnde), start, kettenEnde,
                        KONFIDENZ, ServerRecognizer.QUELLE_FQDN));
            }
        }
    }

    private static boolean istLaufzeichen(char c) {
        return c == '.' || c == '-' || ServerZeichen.istAsciiBuchstabeOderZiffer(c);
    }

    /** Das Zeichen vor dem Lauf ist kein Wortzeichen, nicht {@code _} und nicht {@code @}. */
    private static boolean grenzeDavor(String text, int start) {
        if (start == 0) {
            return true;
        }
        int cp = text.codePointBefore(start);
        return !ServerZeichen.istWortzeichen(cp) && cp != '_' && cp != '@';
    }

    /** Das Zeichen hinter dem Lauf ist kein Wortzeichen und nicht {@code _}. */
    private static boolean grenzeDahinter(String text, int ende) {
        if (ende >= text.length()) {
            return true;
        }
        int cp = text.codePointAt(ende);
        return !ServerZeichen.istWortzeichen(cp) && cp != '_';
    }

    /** Prueft die Kette {@code [start, ende)} nach D-4 Nr. 1 bis 4; liest sie einmal und hoechstens 253 Zeichen. */
    private static boolean istKette(String text, int start, int ende) {
        if (ende - start > MAX_KETTE) {
            return false;
        }
        int labels = 0;
        boolean buchstabeImErsten = false;
        int labelStart = start;
        for (int p = start; p <= ende; p++) {
            boolean trenner = p == ende || text.charAt(p) == '.';
            if (!trenner) {
                if (labels == 0 && ServerZeichen.istAsciiBuchstabe(text.charAt(p))) {
                    buchstabeImErsten = true;
                }
                continue;
            }
            int laenge = p - labelStart;
            if (laenge < 1 || laenge > MAX_LABEL || !ServerZeichen.istAsciiBuchstabeOderZiffer(text.charAt(labelStart))
                    || !ServerZeichen.istAsciiBuchstabeOderZiffer(text.charAt(p - 1))) {
                return false;
            }
            labels++;
            if (p < ende) {
                labelStart = p + 1;
            }
        }
        return labels >= MIN_LABELS && buchstabeImErsten && endetAufSuffix(text, labelStart, ende);
    }

    /** Ob das Label {@code [von, bis)} ein Suffix der Liste ist (ASCII, ohne Gross-/Kleinschreibung). */
    private static boolean endetAufSuffix(String text, int von, int bis) {
        for (String suffix : SUFFIXE) {
            if (suffix.length() != bis - von) {
                continue;
            }
            boolean gleich = true;
            for (int k = 0; k < suffix.length() && gleich; k++) {
                gleich = ServerZeichen.asciiKlein(text.charAt(von + k)) == suffix.charAt(k);
            }
            if (gleich) {
                return true;
            }
        }
        return false;
    }
}
