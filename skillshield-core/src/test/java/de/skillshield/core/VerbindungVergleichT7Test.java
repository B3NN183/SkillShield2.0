package de.skillshield.core;

import static de.skillshield.core.SynthetischeGeheimnisse.P1;
import static de.skillshield.core.SynthetischeGeheimnisse.P2;
import static de.skillshield.core.SynthetischeGeheimnisse.P3;
import static de.skillshield.core.SynthetischeGeheimnisse.P_GEHEIM;
import static de.skillshield.core.SynthetischeGeheimnisse.P_LEERZEICHEN_OHNE;
import static de.skillshield.core.SynthetischeGeheimnisse.P_SEMIKOLON;
import static de.skillshield.core.SynthetischeGeheimnisse.T;
import static de.skillshield.core.SynthetischeGeheimnisse.T_16;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.OracleStand;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;
import de.skillshield.core.recognizer.geheimnis.PasswortRecognizer;
import de.skillshield.core.recognizer.geheimnis.PasswortRecognizerStandT7;
import de.skillshield.core.recognizer.geheimnis.TokenRecognizer;
import de.skillshield.core.recognizer.geheimnis.TokenRecognizerStandT7;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Kein Unterschied zu T-7 ausser den Aenderungen, die der Plan fuer T-8 vorsieht (Plan geheimnisse-erkennung, T-8).
 * {@link PasswortRecognizer} und {@link TokenRecognizer} (Stand T-8) werden gegen {@link PasswortRecognizerStandT7}
 * und {@link TokenRecognizerStandT7} verglichen (woertliche Kopien am Tag {@code ge-t7-formen}; die Durchgaenge
 * stehen als {@code ...StandT6}, weil sie zwischen T-6 und T-7 unveraendert blieben). Je Text gilt:
 * <ol>
 * <li>Jeder Kandidat von T-7 steht feldgleich im neuen Ergebnis, <b>oder</b> ein Kandidat gleichen Typs und Bereichs
 * mit mindestens derselben Konfidenz ersetzt ihn (Vorrang der Verbindungsregel, Quelle
 * {@code passwort-verbindung}); solche Faelle werden gezaehlt.</li>
 * <li>Jeder weitere neue Kandidat gehoert zu einer der vier Arten der Verbindungsregel: Kommandozeile, Oracle-Form,
 * ODBC-Schluessel oder Stamm {@code accountkey}; er steht unmittelbar hinter dem Schluessel (Regeln im Test).</li>
 * <li>Kein Zeichen eines Werts wird frei. Frei werden duerfen nur zwei Arten von Zeichen, beide werden gezaehlt:
 * der Rest hinter dem Wert einer ODBC-Zeichenfolge ({@code ;Database=Demo}: der Lauf beginnt am {@code ;}, das der
 * neue Kandidat unmittelbar davor beendet), und ein verworfener ODBC-Wert, der leer oder eine Maske, Variable oder
 * Vorlage ist ({@code Pwd=xxxxxx;}), samt seinem Rest.</li>
 * <li>Die neuen Kandidaten sind ueberlappungsfrei.</li>
 * </ol>
 * Auf der Ebene des Scanners wird {@code standard()} gegen einen Scanner mit den acht bisherigen Erkennern und den
 * beiden T-7-Kopien verglichen: dieselbe Pruefung fuer die Funde der Geheimnis-Typen, und die Funde der uebrigen
 * Typen sind gleich. Gezaehlt werden die 15 Bestandsmengen, die Korpora (der Positivkorpus mit allen 199 Faellen),
 * die Generatoren, das Referenz-Ticket und ein Zufallslauf mit festem Seed mit ODBC-, Oracle-, JDBC-, Azure- und
 * Kommandozeilenformen. Meldungen nennen nur Menge, Index und Zahlen.
 */
class VerbindungVergleichT7Test {

    private static final Recognizer P_NEU = new PasswortRecognizer();
    private static final Recognizer P_T7 = new PasswortRecognizerStandT7();
    private static final Recognizer T_NEU = new TokenRecognizer();
    private static final Recognizer T_T7 = new TokenRecognizerStandT7();

    // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): alt: SCANNER_NEU = TextScanner.standard();
    // neu: standard() ohne den NameRecognizer (NameStand.standardOhneName). Gemessen: ohne den Filter schlaegt
    // scanner_bestandsmengen_keinUnterschied an (Teil 1c und weitere), weil die Texte Funde mit Anrede liefern.
    private static final TextScanner SCANNER_NEU = NameStand.standardOhneName();
    private static final TextScanner SCANNER_T7 = scannerT7();

    private static TextScanner scannerT7() {
        List<Recognizer> liste = new ArrayList<>(SCANNER_NEU.recognizers().subList(0, 8));
        liste.add(new PasswortRecognizerStandT7());
        liste.add(new TokenRecognizerStandT7());
        return new TextScanner(liste);
    }

    /** Quellen, mit denen ein neuer Kandidat einen alten gleichen Bereichs ersetzen darf. */
    private static final Set<String> QUELLEN_ERSATZ = Set.of(PasswortRecognizer.QUELLE_VERBINDUNG,
            TokenRecognizer.QUELLE_KONTEXT);

    private static final Pattern P_KOMMANDOZEILE = Pattern.compile(
            "--(password|passwd|pwd|pass|secret|client-secret|token|access-token|api-key|apikey)[= ][\"'`*_]{0,3}$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern P_ATTRIBUT = Pattern.compile(
            "(key|name)\\s*=\\s*[\"'][^\"']{1,64}[\"']\\s+value\\s*=\\s*[\"']$", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_ODBC = Pattern.compile(
            "(password|pwd|passwd|accountkey|sharedaccesskey)\\s*=\\s*['\"{]{0,2}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_SCHLUESSEL_GLEICH = Pattern.compile(
            "(password|pwd|passwd|accountkey|sharedaccesskey)\\s*=\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_SCHLUESSEL_ENDE = Pattern.compile(
            "(password|pwd|passwd|accountkey|sharedaccesskey)\\s*$", Pattern.CASE_INSENSITIVE);

    /** Ergebnis des Vergleichs einer Menge. */
    record Zahlen(int texte, int alt, int identisch, int ersetzt, Map<String, Integer> zusaetzlich,
            Map<String, Integer> verluste, int textMitUnterschied, List<String> verstoesse) {

        String kurz() {
            return "texte=" + texte + "|t7=" + alt + "|identisch=" + identisch + "|ersetzt=" + ersetzt
                    + "|fehlend=" + (alt - identisch - ersetzt) + "|zusaetzlich=" + zusaetzlich + "|frei=" + verluste
                    + "|textMitUnterschied=" + textMitUnterschied;
        }
    }

    /** Zaehler eines Laufs. */
    private static final class Lauf {
        int texte;
        int alt;
        int identisch;
        int ersetzt;
        int mitUnterschied;
        final Map<String, Integer> zusaetzlich = new TreeMap<>();
        final Map<String, Integer> verluste = new TreeMap<>();
        final List<String> verstoesse = new ArrayList<>();

        Zahlen zahlen() {
            return new Zahlen(texte, alt, identisch, ersetzt, zusaetzlich, verluste, mitUnterschied, verstoesse);
        }
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        for (Finding f : funde) {
            bits.set(f.start(), f.end());
        }
        return bits;
    }

    private static boolean ersetztDurch(Finding alt, Finding neu) {
        return !neu.equals(alt) && neu.start() == alt.start() && neu.end() == alt.end()
                && neu.type().equals(alt.type()) && neu.confidence() >= alt.confidence()
                && QUELLEN_ERSATZ.contains(neu.source());
    }

    /** Art eines zusaetzlichen Kandidaten nach dem Text davor, oder {@code null}, wenn keine Art passt. */
    static String zusatzArt(String text, Finding f) {
        String vor = text.substring(Math.max(0, f.start() - 40), f.start());
        if (P_KOMMANDOZEILE.matcher(vor).find()) {
            return "kommandozeile";
        }
        if (f.start() > 0 && text.charAt(f.start() - 1) == '/' && f.end() < text.length()
                && text.charAt(f.end()) == '@') {
            return "oracle";
        }
        if (P_ODBC.matcher(vor).find()) {
            return "odbc";
        }
        if (P_ATTRIBUT.matcher(vor).find()) {
            return "attribut";
        }
        return null;
    }

    /**
     * Ob ein anderer Fund unmittelbar vor oder hinter {@code f} steht: Dann ist {@code f} ein Reststueck, das die
     * Vereinigung (oder die Lueckenregel) um diesen Fund herum zugeschnitten hat.
     */
    private static boolean grenztAnFund(List<Finding> neu, Finding f) {
        return neu.stream().anyMatch(g -> g != f && (g.end() == f.start() || g.start() == f.end()));
    }

    /** Ob in der Zeile von {@code f} oder der davor ein ODBC-Schluessel mit {@code =} vor {@code f} steht. */
    private static boolean schluesselInDenLetztenZeilen(String text, Finding f) {
        int zeilenanfang = text.lastIndexOf('\n', f.start());
        int davor = Math.max(text.lastIndexOf('\n', Math.max(zeilenanfang - 1, 0)), 0);
        return P_SCHLUESSEL_GLEICH.matcher(text).region(davor, f.start()).find();
    }

    /** Ob die T-7-Kontextregel auf dem Text ab dem letzten {@code ;} vor {@code f} denselben Kandidaten liefert. */
    private static boolean liefertT7AufRest(String text, Finding f) {
        int p = text.lastIndexOf(';', f.start());
        if (p < 0) {
            return false;
        }
        String rest = text.substring(p);
        for (Recognizer erkenner : List.of(P_T7, T_T7)) {
            for (Finding g : erkenner.detect(rest)) {
                if (g.start() + p == f.start() && g.end() + p == f.end()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean istMaskeOderLeer(String wert) {
        if (wert.isEmpty()) {
            return true;
        }
        char c = wert.charAt(0);
        if (c == '$' || c == '%' || c == '{' || c == '<' || c == '[' || wert.startsWith("[[")) {
            return true;
        }
        return wert.chars().allMatch(x -> x == c);
    }

    /**
     * Ob hinter dem Kandidaten {@code f} das schliessende Zeichen seines Anfuehrungszeichen- oder Klammerpaars steht
     * ({@code Pwd='Wert'}, {@code Pwd={Wert}}); hinter dem schliessenden Zeichen endet der ODBC-Wert.
     */
    private static boolean schliesstWert(String text, Finding f) {
        if (f.start() == 0 || f.end() >= text.length()) {
            return false;
        }
        char auf = text.charAt(f.start() - 1);
        char zu = text.charAt(f.end());
        return (auf == '\'' && zu == '\'') || (auf == '"' && zu == '"') || (auf == '{' && zu == '}');
    }

    /**
     * Ob im freien Rest {@code text[s, e)} jeder weitere Schluessel mit {@code =} wieder geschuetzt ist: sein Wert ist
     * leer, eine Maske oder liegt in der Abdeckung des neuen Stands (kein Geheimnis, das nur der T-7-Kandidat
     * mitgedeckt hat).
     */
    private static boolean schluesselImRestGeschuetzt(String text, List<Finding> altAlle, List<Finding> neu, int s,
            int e) {
        BitSet gedeckt = abdeckung(neu);
        java.util.regex.Matcher m = P_SCHLUESSEL_GLEICH.matcher(text).region(s, e);
        while (m.find()) {
            // ein Passwort-Schluessel zaehlt nur, wenn T-7 den Wert als PASSWORT schuetzte (Azure: als TOKEN)
            boolean token = m.group(1).toLowerCase(java.util.Locale.ROOT).endsWith("key");
            BitSet vonT7Gedeckt = new BitSet();
            for (Finding f : altAlle) {
                if (f.type().equals(token ? GeheimnisTypen.TOKEN : GeheimnisTypen.PASSWORT)) {
                    vonT7Gedeckt.set(f.start(), f.end());
                }
            }
            int q = m.end();
            while (q < text.length() && "\"'{".indexOf(text.charAt(q)) >= 0) {
                q++;
            }
            int semi = text.indexOf(';', q);
            int ende = semi < 0 ? text.length() : semi;
            int zeile = q;
            while (zeile < ende && text.charAt(zeile) != '\n' && text.charAt(zeile) != '\r') {
                zeile++;
            }
            String wert = text.substring(q, zeile).strip();
            // ein Wert, den schon T-7 nicht schuetzte, ist keine Verschlechterung
            if (!istMaskeOderLeer(wert) && !gedeckt.get(q) && vonT7Gedeckt.get(q)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Ob die T-7-Kontextregel auf dem Rest allein (ab dem Lauf, {@code text.substring(s)}) keinen Kandidaten liefert,
     * dessen Wert im Lauf {@code [s, e)} im neuen Stand fehlt: Ein zweites Geheimnis hinter dem {@code ;} muss
     * geschuetzt bleiben. Ein Kandidat, dessen Wert (bis zum ersten {@code ;}) leer oder eine Maske ist, zaehlt nicht.
     */
    private static boolean restKandidatenGedeckt(String text, List<Finding> neuAlle, int s, int e) {
        BitSet gedeckt = abdeckung(neuAlle);
        String rest = text.substring(s);
        for (Recognizer erkenner : List.of(P_T7, T_T7)) {
            BitSet imVollenText = abdeckung(erkenner.detect(text));
            for (Finding f : erkenner.detect(rest)) {
                if (!imVollenText.get(f.start() + s)) {
                    // T-7 selbst erkannte den Wert im ganzen Text nicht (ein anderes Wort hatte ihn verbraucht)
                    continue;
                }
                int von = f.start() + s;
                int bis = f.end() + s;
                int semi = text.indexOf(';', von);
                int wertEnde = semi >= 0 && semi < bis ? semi : bis;
                if (istMaskeOderLeer(text.substring(von, wertEnde))) {
                    continue;
                }
                for (int p = Math.max(von, s); p < Math.min(bis, e); p++) {
                    if (!gedeckt.get(p)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Art des Verlusts eines Laufs {@code [s, e)} oder {@code null}, wenn es ein Wertzeichen sein koennte. */
    static String verlustArt(String text, List<Finding> alt, List<Finding> neu, List<Finding> altAlle,
            List<Finding> neuAlle, int s, int e) {
        for (Finding f : neuAlle) {
            if (!GeheimnisTypen.istGeheimnistyp(f.type()) || f.end() > s || s >= text.length()) {
                continue;
            }
            // der Lauf beginnt am ersten ; hinter dem Wert (dazwischen ist alles gedeckt) oder hinter dem Schluss
            boolean amSemikolon = text.charAt(s) == ';' && text.indexOf(';', f.end()) == s;
            boolean hinterSchluss = f.end() == s && (schliesstWert(text, f) || text.charAt(s) == '"'
                    || text.charAt(s) == '\'');
            if ((amSemikolon || hinterSchluss) && schluesselImRestGeschuetzt(text, altAlle, neuAlle, s, e)
                    && restKandidatenGedeckt(text, neuAlle, s, e)) {
                return "rest";
            }
        }
        for (Finding c : alt) {
            if (GeheimnisTypen.istGeheimnistyp(c.type()) && c.start() == s) {
                // Der ODBC-Wert reicht vom Gleichheitszeichen des Schluessels bis zum ersten ; des T-7-Kandidaten
                int semi = text.indexOf(';', c.start());
                int ende = semi >= 0 && semi < c.end() ? semi : c.end();
                int gleich = text.lastIndexOf('=', c.start() - 1);
                if (gleich >= 0 && c.start() - gleich <= 300
                        && P_SCHLUESSEL_ENDE.matcher(text.substring(Math.max(0, gleich - 20), gleich)).find()
                        && istMaskeOderLeer(text.substring(gleich + 1, ende).strip())) {
                    return "maske";
                }
            }
        }
        return null;
    }

    /**
     * Prueft die Kandidaten eines Erkenners fuer einen Text und zaehlt Ersatz, Zusaetze und freie Laeufe; die Zahl der
     * Texte und der Texte mit Unterschied zaehlt der Aufrufer ({@link #vergleiche}).
     */
    private static void pruefe(String menge, int index, String text, List<Finding> alt, List<Finding> neu,
            List<Finding> altAlle, List<Finding> neuAlle, Lauf z) {
        String id = menge + "#" + index;
        for (Finding c : alt) {
            if (GeheimnisTypen.istGeheimnistyp(c.type())) {
                z.alt++;
                if (neu.contains(c)) {
                    z.identisch++;
                } else if (neu.stream().anyMatch(f -> ersetztDurch(c, f))) {
                    z.ersetzt++;
                }
            }
        }
        for (Finding f : neu) {
            if (!GeheimnisTypen.istGeheimnistyp(f.type()) || alt.contains(f)
                    || alt.stream().anyMatch(c -> ersetztDurch(c, f))) {
                continue;
            }
            String art = zusatzArt(text, f);
            if (art == null && QUELLEN_ERSATZ.contains(f.source()) && grenztAnFund(neu, f)) {
                art = "stueck";
            }
            if (art == null && f.source().endsWith("-kontext") && schluesselInDenLetztenZeilen(text, f)) {
                // Rest hinter einem ausgewerteten Schluessel (auch hinter einer Maske) wird neu gelesen
                art = "restNachSchluessel";
            }
            if (art == null && liefertT7AufRest(text, f)) {
                // der Rest hinter dem Semikolon wird neu gelesen: ein zweites Geheimnis dort ist wie in T-7
                art = "restGelesen";
            }
            if (art == null && alt.stream().anyMatch(c -> c.start() == f.start() && f.end() < c.end()
                    && c.source().equals(f.source()))) {
                art = "gekuerzt";
            }
            if (art == null) {
                z.verstoesse.add(id + ": zusaetzlicher Kandidat ohne Art der Verbindungsregel");
            } else {
                z.zusaetzlich.merge(art, 1, Integer::sum);
            }
        }
        // frei ist, was T-7 schuetzte und kein neuer Kandidat (gleich welches Erkenners) mehr deckt
        BitSet verloren = abdeckung(alt);
        verloren.andNot(abdeckung(neuAlle));
        for (int s = verloren.nextSetBit(0); s >= 0; s = verloren.nextSetBit(verloren.nextClearBit(s))) {
            int e = verloren.nextClearBit(s);
            String art = verlustArt(text, alt, neu, altAlle, neuAlle, s, e);
            if (art == null) {
                z.verstoesse.add(id + ": Lauf von " + (e - s) + " Positionen ab " + s + " ohne zulaessige Art frei");
            } else {
                z.verluste.merge(art + "Laeufe", 1, Integer::sum);
                z.verluste.merge(art + "Zeichen", e - s, Integer::sum);
            }
        }
        for (int k = 1; k < neu.size(); k++) {
            if (neu.get(k - 1).end() > neu.get(k).start()) {
                z.verstoesse.add(id + ": Funde ueberlappen bei " + k);
            }
        }
    }

    private static List<Finding> ohneGeheimnis(List<Finding> funde) {
        return funde.stream().filter(f -> !GeheimnisTypen.istGeheimnistyp(f.type())).toList();
    }

    /** Kandidaten-Ebene: beide Erkenner nacheinander, die Zaehler werden zusammengefasst. */
    static Zahlen vergleiche(String menge, List<String> texte, Recognizer pNeu, Recognizer pAlt, Recognizer tNeu,
            Recognizer tAlt) {
        Lauf z = new Lauf();
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            z.texte++;
            List<Finding> alt = new ArrayList<>(pAlt.detect(text));
            alt.addAll(tAlt.detect(text));
            List<Finding> neu = new ArrayList<>(pNeu.detect(text));
            neu.addAll(tNeu.detect(text));
            // Passwort- und Token-Kandidaten koennen denselben Bereich haben; je Erkenner ueberlappungsfrei
            pruefe(menge, i, text, pAlt.detect(text), pNeu.detect(text), alt, neu, z);
            pruefe(menge, i, text, tAlt.detect(text), tNeu.detect(text), alt, neu, z);
            if (!alt.equals(neu)) {
                z.mitUnterschied++;
            }
        }
        return z.zahlen();
    }

    private static Zahlen vergleiche(String menge, List<String> texte) {
        return vergleiche(menge, texte, P_NEU, P_T7, T_NEU, T_T7);
    }

    // ------------------------------------------------------------------ Mengen

    private static Map<String, List<String>> mengen() {
        Map<String, List<String>> alle = new LinkedHashMap<>(PasswortVergleichT5Test.mengen());
        List<String> positiv = new ArrayList<>();
        for (GeheimnisPositivKorpus.Fall f : GeheimnisPositivKorpus.faelle()) {
            positiv.add(f.text());
        }
        alle.put("Positivkorpus", positiv);
        return alle;
    }

    @Test
    void bestandsmengen_alleFuenfzehn_keinUnterschiedZuT7() {
        int gezaehlt = 0;
        int texte = 0;
        int unterschied = 0;
        int kandidaten = 0;
        for (Map.Entry<String, List<String>> e : mengen().entrySet()) {
            if (gezaehlt >= 15) {
                break;
            }
            gezaehlt++;
            Zahlen z = vergleiche(e.getKey(), e.getValue());
            assertEquals(List.of(), z.verstoesse(), e.getKey());
            texte += z.texte();
            unterschied += z.textMitUnterschied();
            kandidaten += z.alt() + z.zusaetzlich().size();
        }
        assertEquals(15, gezaehlt, "Zahl der Bestandsmengen");
        assertTrue(texte > 70_000, "zu wenige Texte: " + texte);
        assertEquals(0, unterschied, "Texte mit Unterschied in den Bestandsmengen");
        assertEquals(0, kandidaten, "Kandidaten in den Bestandsmengen");
    }

    private static final List<String> BENANNTE_MENGEN = List.of("Negativkorpus", "Positivkorpus",
            "Negativ-Generator", "Verletzend-Generator", "Positiv-Generator", "Referenz-Ticket");

    @Test
    void korporaGeneratorenUndTicket_zahlenJeMenge() {
        Map<String, List<String>> mengen = mengen();
        Map<String, String> ist = new LinkedHashMap<>();
        for (String name : BENANNTE_MENGEN) {
            Zahlen z = vergleiche(name, mengen.get(name));
            assertEquals(List.of(), z.verstoesse(), name);
            ist.put(name, z.kurz());
        }
        assertEquals(ERWARTET_MENGEN, ist);
    }

    /**
     * Gemessen am 28.11.2026. Positivkorpus (alle 199 Faelle): 184 Kandidaten von T-7; 178 stehen feldgleich im neuen
     * Ergebnis (darunter die vier TOKEN-Faelle mit {@code =}), 5 ersetzt die Verbindungsregel bei gleichem Bereich
     * (ODBC-01, ODBC-07, KOMMANDOZEILE-01, -03, -06: Quelle {@code passwort-kontext} wird {@code passwort-verbindung}),
     * 1 fehlt (ODBC-02: der T-7-Kandidat {@code Kaffee-Tasse8;Database=Demo} wird zum Wert allein, frei werden die 14
     * Zeichen {@code ;Database=Demo}); dazu 18 zusaetzliche Kandidaten: 6 Kommandozeile (ein Leerzeichen statt
     * {@code =} und {@code --pwd=}), 5 ODBC (ODBC-02 bis -06), 7 Oracle-Form. Die uebrigen Mengen: keine Kandidaten
     * von T-7 ausser dem Positiv-Generator (100 000, alle identisch), nichts zusaetzlich.
     */
    private static final Map<String, String> ERWARTET_MENGEN = Map.of(
            "Negativkorpus", "texte=372|t7=0|identisch=0|ersetzt=0|fehlend=0|zusaetzlich={}|frei={}"
                    + "|textMitUnterschied=0",
            "Positivkorpus", "texte=199|t7=184|identisch=178|ersetzt=5|fehlend=1"
                    + "|zusaetzlich={kommandozeile=6, odbc=5, oracle=7}|frei={restLaeufe=1, restZeichen=14}"
                    + "|textMitUnterschied=23",
            "Negativ-Generator", "texte=100000|t7=0|identisch=0|ersetzt=0|fehlend=0|zusaetzlich={}|frei={}"
                    + "|textMitUnterschied=0",
            "Verletzend-Generator", "texte=100000|t7=0|identisch=0|ersetzt=0|fehlend=0|zusaetzlich={}|frei={}"
                    + "|textMitUnterschied=0",
            "Positiv-Generator", "texte=100000|t7=100000|identisch=100000|ersetzt=0|fehlend=0|zusaetzlich={}"
                    + "|frei={}|textMitUnterschied=0",
            "Referenz-Ticket", "texte=1|t7=1|identisch=1|ersetzt=0|fehlend=0|zusaetzlich={}|frei={}"
                    + "|textMitUnterschied=0");

    // ------------------------------------------------------------------ Zufallslaeufe

    private static final long SEED_VERBINDUNG = 20261228L;
    private static final int VERBINDUNG_TEXTE = 120_000;

    private static final List<String> ODBC_VOR = List.of("Server=a;", "Driver={X};Server=b;Database=Demo;", "",
            "Data Source=x; ", "User Id=u;", "x=1;", "Bearer = ", "pw=" + P1 + "; ", "\"Server=a;", "Server=a; ",
            "$cs = 'Server=a;Database=b;", "var cs = \"Server=a;Database=b;", "Server=a;Database=Kunde's DB;",
            "<add connectionString=\"Server=a;Uid=u;");
    private static final List<String> ODBC_SCHLUESSEL = List.of("Pwd", "Password", "Passwd", "PWD", "password",
            "AccountKey", "SharedAccessKey", "pw", "Kennwort", "Pwd ", "x Pwd");
    private static final List<String> ODBC_WERT = List.of(P1, P2, P3, T, P_GEHEIM, P_LEERZEICHEN_OHNE, "'a;b1x'",
            "{a;b1x}", "", "${PW}", "xxxxxx", "***", P_SEMIKOLON, "\"" + P1 + "\"", T_16, "<Passwort>", "''", "'",
            " " + P1, "x", "'" + P1 + "' rest", "\"x=" + P1 + "\"", "\"" + P2 + "=\" (siehe Tresor)",
            // verdoppelte Zeichen, Backslash-Escape, einzelnes Anfuehrungszeichen im Wert, leere Anfuehrung davor
            "Ab''c9xYzQw", "Ab\"\"c9xYzQw", "Ab\\\"c9xYzQw", "Qw8!z'Rt5Lm9", "Qw8!z\"Rt5Lm9", "''" + P2,
            "\"\"" + P2, "''@@DB_PWD@@", "aaaaaa", "Ab'", "\"" + P1 + "\"Rt5Lm9");
    private static final List<String> ODBC_NACH = List.of(";", "", ";Database=Demo", "; x=y", " ", "\"", ";\n",
            "\n", ";Pwd=" + P2, ";x=1;Password=" + P3, "'", "';", "\";", "'\n", "\" />",
            // zweites Geheimnis hinter dem Semikolon (T-8, Durchlauf 3)
            ";SslPassword=" + P2, ";CertificatePassword=" + P2, ";DbPassword=" + P2, ";Passwort=" + P2,
            ";Kennwort=" + P2, ";Database=b;--password " + P2, ";x=1;token=" + T, ";Database=b;Kennwort=" + P2 + ";",
            ";Password=aaaa;SslPassword=" + P2);

    private static final List<String> ORACLE_ANKER = List.of("sqlplus ", "sqlplus -S ", "sqlplus -S -L ",
            "jdbc:oracle:thin:", "jdbc:oracle:oci:", "CONNECT ", "conn ", "sqlldr userid=", "expdp ", "impdp ",
            "scott/", "x ", "sqlplus  ", "sqlplus -a -b -c ");
    private static final List<String> ORACLE_BENUTZER = List.of("scott", "hr", "a", "1x", "svc_x$#", "");
    private static final List<String> ORACLE_WERT = List.of(P3, P1, "pw", "xxxxxx", "***", "a b", "", "p@ss", "p/q",
            T);
    private static final List<String> ORACLE_ZIEL = List.of("ORCL", "dbsrv-ora01:1521/dienst", "orcl.kvbsp.local",
            "", " x", "h");

    private static final List<String> OPTIONEN = List.of("--password", "--passwd", "--pwd", "--pass", "--secret",
            "--client-secret", "--token", "--access-token", "--api-key", "--apikey", "--password-file", "-p",
            "--passwordx", "--", "-password", "x--password");
    private static final List<String> OPTION_TRENNER = List.of("=", " ", "  ", "= ", "\n", "", "=\n", "\t");
    private static final List<String> OPTION_WERT = List.of(P1, T, P2, "-v", "${PW}", "\"" + P1 + "\"", "", "x",
            T_16, "'" + P2 + "'", "/etc/x", "**" + T + "**");

    private static final List<String> ATTRIBUT_NAMEN = List.of("DbPassword", "password", "ApiToken", "PasswordPolicy",
            "client_secret", "pwd", "Kennwort", "db.passwort", "Token", "TokenUrl", "x", "Secret");
    private static final List<String> ATTRIBUT_WERTE = List.of(P1, P2, P3, T, T_16, "", "${DB_PASS}", "xxxxxx",
            "geheim", "Wolke Fuchs 7x!", "<secret>", "a;b1x", "12");

    private static final List<String> KONTEXT = List.of("Token", "Secret", "access_token", "API Key", "Bearer",
            "Authorization", "Passwort", "pw", "<token>", "<password>", "| Token |", "Token ist", "x", "AccountKey",
            "account_key");
    private static final List<String> KONTEXT_VERBINDER = List.of(": ", ":", " = ", "=", " ", "\n", "\r\n", " | ",
            "\t", "");

    private static String aus(Random r, List<String> liste) {
        return liste.get(r.nextInt(liste.size()));
    }

    private static String baustein(Random r, Map<String, Integer> zaehler) {
        switch (r.nextInt(10)) {
            case 0:
            case 1:
            case 2:
                zaehler.merge("odbc", 1, Integer::sum);
                return aus(r, ODBC_VOR) + aus(r, ODBC_SCHLUESSEL) + (r.nextInt(5) == 0 ? " = " : "=")
                        + aus(r, ODBC_WERT) + aus(r, ODBC_NACH);
            case 3:
            case 4:
                zaehler.merge("oracle", 1, Integer::sum);
                return aus(r, ORACLE_ANKER) + aus(r, ORACLE_BENUTZER) + "/" + aus(r, ORACLE_WERT) + "@"
                        + aus(r, ORACLE_ZIEL);
            case 5:
            case 6:
                zaehler.merge("kommandozeile", 1, Integer::sum);
                return (r.nextInt(3) == 0 ? "tool " : "") + aus(r, OPTIONEN) + aus(r, OPTION_TRENNER)
                        + aus(r, OPTION_WERT) + (r.nextInt(3) == 0 ? " --verbose" : "");
            case 7:
                zaehler.merge("attribut", 1, Integer::sum);
                return (r.nextInt(2) == 0 ? "<add " : "") + (r.nextInt(3) == 0 ? "name" : "key") + "=\""
                        + aus(r, ATTRIBUT_NAMEN) + "\" value=\"" + aus(r, ATTRIBUT_WERTE) + "\""
                        + (r.nextInt(2) == 0 ? " />" : "");
            default:
                zaehler.merge("kontext", 1, Integer::sum);
                return aus(r, KONTEXT) + aus(r, KONTEXT_VERBINDER) + aus(r, ODBC_WERT);
        }
    }

    static List<String> verbindungZufall(Map<String, Integer> zaehler) {
        Random r = new Random(SEED_VERBINDUNG);
        List<String> texte = new ArrayList<>(VERBINDUNG_TEXTE);
        for (int i = 0; i < VERBINDUNG_TEXTE; i++) {
            StringBuilder sb = new StringBuilder();
            int n = 1 + r.nextInt(5);
            for (int k = 0; k < n; k++) {
                sb.append(baustein(r, zaehler)).append(r.nextInt(4) == 0 ? "\n" : " ");
            }
            texte.add(sb.toString());
        }
        return texte;
    }

    @Test
    void zufallslauf_verbindungsformen_keinWertzeichenWirdFrei() {
        Map<String, Integer> zaehler = new LinkedHashMap<>();
        List<String> texte = verbindungZufall(zaehler);
        Zahlen z = vergleiche("Zufall Verbindung", texte);
        assertEquals(List.of(), z.verstoesse());
        assertEquals(VERBINDUNG_TEXTE, z.texte(), "Texte");
        assertTrue(zaehler.get("odbc") > 20_000 && zaehler.get("oracle") > 10_000
                && zaehler.get("kommandozeile") > 10_000, "Vorbedingung: " + zaehler);
        // Ist-Stand (T-8, Durchlauf 3): 122 427 Kandidaten von T-7; 87 778 feldgleich, 12 048 von der Verbindungsregel
        // bei gleichem Bereich ersetzt, 22 601 gekuerzt, verkuerzt oder verworfen (Kandidat der Kontextregel bis zum
        // ersten Semikolon hinter dem ODBC-Wert, Maske oder leerer Wert); dazu 93 596 zusaetzliche Kandidaten
        // (48 512 ODBC, 12 438 Attributpaare, 11 130 Oracle, 8 445 Kommandozeile, 8 324 Reststuecke um Kandidaten,
        // 4 887 Kandidaten der Kontextregel im neu gelesenen Rest hinter einem Schluessel). Frei werden 362 334
        // Zeichen: 247 834 Zeichen Rest hinter dem Wert in 16 080 Laeufen (am Semikolon oder nach dem schliessenden
        // Zeichen) und 114 500 Zeichen in 6 457 Laeufen eines leeren oder maskierten ODBC-Werts samt Rest. Kein
        // Wertzeichen wird frei: Im Rest steht kein Wert, den T-7 als Geheimnis dieses Typs schuetzte, und die
        // T-7-Kontextregel liefert auf dem Rest allein keinen Kandidaten, der fehlt. Der Generator enthaelt seit
        // Durchlauf 3 zweite Geheimnisse hinter dem Semikolon (Password, Pwd, Passwort, Kennwort, SslPassword,
        // CertificatePassword, DbPassword, --password, token=) auch hinter einer Maske.
        // Umgestellt durch oracle-passwortluecke T-2: alt oracle=11130 und textMitUnterschied=61905; neu 12346 und
        // 62544. Die Differenz (1 216 Oracle-Kandidaten in 639 Texten) stammt ganz aus dem Baustein "sqlplus -a -b -c "
        // (drei Optionen, jetzt gelesen); alle anderen Zahlen sind unveraendert, die Verstoesse bleiben 0. Dass die
        // Differenz zum Stand vor dem Feature nur aus betroffenen Zeilen stammt, belegt
        // zufallslauf_differenzZumStandVorDemFeature_nurBetroffeneZeilen.
        assertEquals("texte=120000|t7=122427|identisch=87778|ersetzt=12048|fehlend=22601|zusaetzlich={attribut=12438, "
                + "kommandozeile=8445, odbc=48512, oracle=12346, restNachSchluessel=4887, stueck=8324}|"
                + "frei={maskeLaeufe=6457, maskeZeichen=114500, restLaeufe=16080, restZeichen=247834}|"
                + "textMitUnterschied=62544", z.kurz());
    }

    // ------------------------------------------------------------------ Scanner-Ebene

    /** Ergebnis des Vergleichs der Scanner einer Menge. */
    record ScannerZahlen(int texte, int mitUnterschied, int freiePositionen, int neuePositionen,
            List<String> verstoesse) {

        String kurz() {
            return "texte=" + texte + "|mitUnterschied=" + mitUnterschied + "|freiePositionen=" + freiePositionen
                    + "|neuePositionen=" + neuePositionen;
        }
    }

    /**
     * Scanner-Ebene: Die Funde der uebrigen Typen sind gleich; jede Position, die der T-7-Scanner schuetzt und der neue
     * nicht, hat ein T-7-Kandidat der Geheimnis-Erkenner gedeckt, den die neuen Kandidaten nicht mehr decken (Art
     * siehe {@link #verlustArt}, in der Kandidaten-Ebene geprueft); jede neu geschuetzte Position liegt in einem neuen
     * Kandidaten der Geheimnis-Erkenner (die Lueckenregel fuegt nichts anderes hinzu).
     */
    static ScannerZahlen vergleicheScanner(String menge, List<String> texte, TextScanner neu, TextScanner t7) {
        int unterschied = 0;
        int frei = 0;
        int mehr = 0;
        List<String> verstoesse = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            List<Finding> a = t7.scan(text);
            // Umgestellt durch server-hosts-erkennung T-5: alt: alle Funde von standard(); neu: ohne die Funde der
            // sechs Quellen des Features (Plan 6.4); betroffen sind Positivkorpus und Zufallslauf (Oracle-Ziele).
            // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der drei
            // Quellen des Features telefonnummern-erkennung. Gemessen: ohne Filter schlaegt der Test an, weil die
            // Menge Generatoren (Text 3911) einen Fund des Features liefert (0049 mit Trenner).
            List<Finding> n = TelefonStand.ohneTelefonFunde(ServerStand.ohneServerFunde(neu.scan(text)));
            List<Finding> kandAlt = new ArrayList<>(P_T7.detect(text));
            kandAlt.addAll(T_T7.detect(text));
            List<Finding> kandNeu = new ArrayList<>(P_NEU.detect(text));
            kandNeu.addAll(T_NEU.detect(text));
            BitSet verloren = abdeckung(a);
            verloren.andNot(abdeckung(n));
            BitSet kandidatenVerloren = abdeckung(kandAlt);
            kandidatenVerloren.andNot(abdeckung(kandNeu));
            BitSet ausserhalb = (BitSet) verloren.clone();
            ausserhalb.andNot(kandidatenVerloren);
            if (!ausserhalb.isEmpty()) {
                verstoesse.add(menge + "#" + i + ": " + ausserhalb.cardinality()
                        + " Positionen frei, die kein T-7-Kandidat allein gedeckt hat");
            }
            BitSet neuGeschuetzt = abdeckung(n);
            neuGeschuetzt.andNot(abdeckung(a));
            BitSet ohneKandidat = (BitSet) neuGeschuetzt.clone();
            ohneKandidat.andNot(abdeckung(kandNeu));
            if (!ohneKandidat.isEmpty()) {
                verstoesse.add(menge + "#" + i + ": " + ohneKandidat.cardinality()
                        + " neu geschuetzte Positionen ohne neuen Kandidaten");
            }
            if (!ohneGeheimnis(a).equals(ohneGeheimnis(n))) {
                verstoesse.add(menge + "#" + i + ": Funde der uebrigen Typen unterscheiden sich");
            }
            frei += verloren.cardinality();
            mehr += neuGeschuetzt.cardinality();
            if (!a.equals(n)) {
                unterschied++;
            }
        }
        return new ScannerZahlen(texte.size(), unterschied, frei, mehr, verstoesse);
    }

    @Test
    void scanner_bestandsmengen_keinUnterschied() {
        int gezaehlt = 0;
        int mitUnterschied = 0;
        for (Map.Entry<String, List<String>> e : mengen().entrySet()) {
            if (gezaehlt >= 15) {
                break;
            }
            gezaehlt++;
            ScannerZahlen z = vergleicheScanner(e.getKey(), e.getValue(), SCANNER_NEU, SCANNER_T7);
            assertEquals(List.of(), z.verstoesse(), e.getKey());
            assertEquals(0, z.freiePositionen(), e.getKey() + ": freie Positionen");
            assertEquals(0, z.neuePositionen(), e.getKey() + ": neu geschuetzte Positionen");
            mitUnterschied += z.mitUnterschied();
        }
        assertEquals(15, gezaehlt, "Zahl der Bestandsmengen");
        assertEquals(0, mitUnterschied, "Texte mit Unterschied in den Bestandsmengen");
    }

    @Test
    void scanner_korporaGeneratorenUndTicket_zahlenJeMenge() {
        Map<String, List<String>> mengen = mengen();
        Map<String, String> ist = new LinkedHashMap<>();
        for (String name : BENANNTE_MENGEN) {
            ScannerZahlen z = vergleicheScanner(name, mengen.get(name), SCANNER_NEU, SCANNER_T7);
            assertEquals(List.of(), z.verstoesse(), name);
            ist.put(name, z.kurz());
        }
        assertEquals(ERWARTET_SCANNER, ist);
    }

    /**
     * Gemessen am 28.11.2026. Positivkorpus: 20 Texte mit anderer Fundliste (23 auf Kandidaten-Ebene; drei
     * Oracle-Faelle mit Punkt im Ziel deckt der E-Mail-Fund schon), 14 freie Positionen ({@code ;Database=Demo} in
     * ODBC-02) und 202 neu geschuetzte Positionen (die Werte der zusaetzlichen Kandidaten, soweit kein bestehender
     * Fund sie deckt).
     */
    private static final Map<String, String> ERWARTET_SCANNER = Map.of(
            "Negativkorpus", "texte=372|mitUnterschied=0|freiePositionen=0|neuePositionen=0",
            "Positivkorpus", "texte=199|mitUnterschied=20|freiePositionen=14|neuePositionen=202",
            "Negativ-Generator", "texte=100000|mitUnterschied=0|freiePositionen=0|neuePositionen=0",
            "Verletzend-Generator", "texte=100000|mitUnterschied=0|freiePositionen=0|neuePositionen=0",
            "Positiv-Generator", "texte=100000|mitUnterschied=0|freiePositionen=0|neuePositionen=0",
            "Referenz-Ticket", "texte=1|mitUnterschied=0|freiePositionen=0|neuePositionen=0");

    @Test
    void scanner_zufallslauf_keinWertzeichenWirdFrei() {
        List<String> texte = verbindungZufall(new LinkedHashMap<>());
        ScannerZahlen z = vergleicheScanner("Zufall Verbindung", texte, SCANNER_NEU, SCANNER_T7);
        assertEquals(List.of(), z.verstoesse());
        // Ist-Stand (T-8, Durchl. 3): 60 401 Texte mit anderer Fundliste; 357 996 Positionen frei (Rest hinter dem Wert
        // und leere oder maskierte ODBC-Werte samt Rest, jede von einem T-7-Kandidaten gedeckt und im Kandidaten-
        // Vergleich klassifiziert), 765 722 Positionen neu geschuetzt.
        // Umgestellt durch oracle-passwortluecke T-2: alt mitUnterschied=60401 und neuePositionen=765722; neu 60906
        // und 775323 (Baustein "sqlplus -a -b -c ", drei Optionen); freiePositionen unveraendert.
        assertEquals("texte=120000|mitUnterschied=60906|freiePositionen=357996|neuePositionen=775323", z.kurz());
    }

    @Test
    void zufallslauf_differenzZumStandVorDemFeature_nurBetroffeneZeilen() {
        List<String> texte = verbindungZufall(new LinkedHashMap<>());
        OracleDifferenzTest.Messung m = OracleDifferenzTest.vergleiche("Zufall Verbindung", texte,
                OracleStand.ALT::scan, TextScanner.standard()::scan);
        assertEquals(List.of(), m.verstoesse(), "Verstoesse (veraenderter oder fehlender Fund, Zusatzfund anderer Art"
                + " oder in einer nicht betroffenen Zeile)");
        assertTrue(m.zusaetzlich() > 0, "der Baustein mit drei Optionen liefert Zusatzfunde");
    }

    // ------------------------------------------------------------------ Gegenproben und Einzelfaelle

    @Test
    void gegenprobe_identischeErkenner_keinVerstoss_keinUnterschied() {
        Zahlen z = vergleiche("Probe", List.of("Server=a;Pwd=" + P1 + ";Database=x", "--password=" + P1),
                P_T7, P_T7, T_T7, T_T7);
        assertEquals(List.of(), z.verstoesse());
        assertEquals(0, z.textMitUnterschied(), "identisch");
    }

    @Test
    void gegenprobe_odbcMitRest_dieFreienZeichenSindDerRestHinterDemWert() {
        String text = "Server=a;Pwd=" + P1 + ";Database=Demo";
        Zahlen z = vergleiche("Probe", List.of(text));
        assertEquals(List.of(), z.verstoesse());
        assertEquals(1, z.alt(), "T-7: ein Kandidat ueber Wert und Rest");
        assertEquals(0, z.identisch(), "identisch");
        assertEquals(0, z.ersetzt(), "ersetzt");
        assertEquals(Map.of("odbc", 1), z.zusaetzlich(), "zusaetzlich");
        assertEquals(Map.of("restLaeufe", 1, "restZeichen", ";Database=Demo".length()), z.verluste(), "frei");
    }

    @Test
    void gegenprobe_odbcMitMaske_dieFreienZeichenSindMaskeUndRest() {
        String text = "Server=a;Pwd=xxxxxx;Database=Demo";
        Zahlen z = vergleiche("Probe", List.of(text));
        assertEquals(List.of(), z.verstoesse());
        assertEquals(1, z.alt(), "T-7: ein Kandidat");
        assertEquals(Map.of(), z.zusaetzlich(), "zusaetzlich");
        assertEquals(Map.of("maskeLaeufe", 1, "maskeZeichen", "xxxxxx;Database=Demo".length()), z.verluste(), "frei");
    }

    @Test
    void gegenprobe_einWertzeichenWirdFrei_wirdGemeldet() {
        String text = "Server=a;Pwd=" + P1 + ";Database=Demo";
        Finding k = P_T7.detect(text).get(0);
        int wertEnde = text.indexOf(';', k.start());
        Recognizer einZeichenZuWenig = t -> List.of(new Finding(k.type(), t.substring(k.start(), wertEnde - 1),
                k.start(), wertEnde - 1, 0.95, PasswortRecognizer.QUELLE_VERBINDUNG));
        Recognizer ohne = t -> List.of();
        assertTrue(!vergleiche("Probe", List.of(text), einZeichenZuWenig, P_T7, T_T7, T_T7).verstoesse().isEmpty(),
                "ein Wertzeichen frei");
        assertTrue(!vergleiche("Probe", List.of(text), ohne, P_T7, T_T7, T_T7).verstoesse().isEmpty(),
                "Kandidat fehlt");
    }

    @Test
    void gegenprobe_scanner_einFehlenderErkennerGibtPositionenFrei_wirdGemeldet() {
        TextScanner ohnePasswort = new TextScanner(List.of(SCANNER_NEU.recognizers().get(0)));
        ScannerZahlen z = vergleicheScanner("Probe", List.of("Passwort: " + P1), ohnePasswort, SCANNER_T7);
        assertEquals(P1.length(), z.freiePositionen(), "freie Positionen");
        assertTrue(!z.verstoesse().isEmpty(), "gemeldet");
        ScannerZahlen gleich = vergleicheScanner("Probe", List.of("Passwort: " + P1, "x"), SCANNER_T7, SCANNER_T7);
        assertEquals(List.of(), gleich.verstoesse());
        assertEquals(0, gleich.mitUnterschied(), "gleich");
    }

    @Test
    void gegenprobe_zusaetzlicherKandidatOhneArt_wirdGemeldet() {
        String text = "Passwort: x " + P1;
        Recognizer fremd = t -> List.of(new Finding(GeheimnisTypen.PASSWORT, P1, 12, 12 + P1.length(), 0.95,
                PasswortRecognizer.QUELLE_VERBINDUNG));
        assertTrue(!vergleiche("Probe", List.of(text), fremd, P_T7, T_T7, T_T7).verstoesse().isEmpty(),
                "Kandidat ohne Art");
    }

    @Test
    void einzelfaelle_dieArtenDerUnterschiede() {
        Map<String, String> faelle = new LinkedHashMap<>();
        faelle.put("kommandozeile", "--password " + P1);
        faelle.put("oracle", "sqlplus scott/" + P3 + "@ORCL");
        faelle.put("odbc", "Server=a;Password=" + P3 + ";Database=Demo");
        faelle.put("attribut", "<add key=\"DbPassword\" value=\"" + P2 + "\" />");
        for (Map.Entry<String, String> e : faelle.entrySet()) {
            Zahlen z = vergleiche(e.getKey(), List.of(e.getValue()));
            assertEquals(List.of(), z.verstoesse(), e.getKey());
            assertTrue(z.zusaetzlich().containsKey(e.getKey()), e.getKey() + ": Art " + z.zusaetzlich());
        }
        Zahlen azure = vergleiche("azure", List.of("DefaultEndpointsProtocol=https;AccountName=x;AccountKey=" + T
                + ";EndpointSuffix=core.windows.net"));
        assertEquals(List.of(), azure.verstoesse(), "azure");
        assertEquals(0, azure.alt(), "T-7: kein Kandidat (accountkey ist kein Stamm)");
        assertEquals(Map.of("odbc", 1), azure.zusaetzlich(), "azure: ein Kandidat der ODBC-Regel");
        Zahlen ersatz = vergleiche("ersatz", List.of("--password=" + P1, "--token=" + T));
        assertEquals(List.of(), ersatz.verstoesse());
        assertEquals(2, ersatz.alt(), "T-7: zwei Kandidaten");
        assertEquals(1, ersatz.ersetzt(), "Passwort: Quelle und Rang der Verbindungsregel");
        assertEquals(1, ersatz.identisch(), "Token: Quelle token-kontext wie bisher");
    }
}
