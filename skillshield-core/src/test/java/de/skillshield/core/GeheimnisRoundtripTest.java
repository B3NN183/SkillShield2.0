package de.skillshield.core;

import static de.skillshield.core.SynthetischeGeheimnisse.P1;
import static de.skillshield.core.SynthetischeGeheimnisse.P2;
import static de.skillshield.core.SynthetischeGeheimnisse.P3;
import static de.skillshield.core.SynthetischeGeheimnisse.P6;
import static de.skillshield.core.SynthetischeGeheimnisse.T;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Pseudonymisierung und Roundtrip fuer Geheimnisse (Plan geheimnisse-erkennung, T-9; Anforderung AK-39, AK-40, AK-41,
 * AK-45):
 * <ul>
 * <li>AK-39: Kontextwort, Verbinder, Anfuehrungszeichen, Benutzername und Ziel stehen nach der Pseudonymisierung
 * byte-gleich im Text (Beispiele und ueber den ganzen Positivkorpus: der Text ausserhalb der Funde bleibt
 * zeichengleich); derselbe Wert gleichen Typs erhaelt denselben Platzhalter, verschiedene Werte verschiedene, und
 * dieselbe Zeichenfolge als PASSWORT und als TOKEN ergibt zwei Platzhalter verschiedenen Typs.</li>
 * <li>AK-40: Rueckuebersetzung zeichengleich fuer den ganzen Positivkorpus, auch fuer PEM-Koerper mit LF und
 * CR LF.</li>
 * <li>AK-41: Der Scan liefert Funde jeder Stufe; ersetzt wird nur, was der Aufrufer uebergibt; ein
 * {@code [[PASSWORT_1]]} in der Antwort wird zurueckuebersetzt.</li>
 * <li>AK-45: leerer Text, Leerraum, {@code null}, Emoji im Wert, NBSP und U+2009 als Leerraum, Determinismus.</li>
 * </ul>
 * Meldungen nennen nur Fall-Kennungen und Zahlen, nie einen Text oder Wert (Plan Kapitel 6.1).
 *
 * <p>Abweichung von der Wortlaut-Formulierung in AK-39: Der {@code Pseudonymizer} (unveraendert) zaehlt die
 * Platzhalter ueber alle Typen; dieselbe Zeichenfolge als PASSWORT und als TOKEN ergibt deshalb {@code [[PASSWORT_1]]}
 * und {@code [[TOKEN_2]]} (zwei Platzhalter, zwei Typen, je ein Originalwert), nicht {@code [[TOKEN_1]]}.
 */
class GeheimnisRoundtripTest {

    private static final TextScanner SCANNER = TextScanner.standard();
    private static final Pseudonymizer PSEUDONYMIZER = new Pseudonymizer();
    private static final Reidentifier REIDENTIFIER = new Reidentifier();

    private static final String NBSP = String.valueOf((char) 0xA0);
    private static final String DUENN = String.valueOf((char) 0x2009);
    private static final String EMOJI = new String(Character.toChars(0x1F600));

    private static PseudonymizationResult pseudo(String text) {
        // Umgestellt durch server-hosts-erkennung T-6: alt: pseudonymisiert wurden alle Funde von standard(); neu: die
        // Funde ohne die sechs Quellen des Features (Plan 6.4); Beispiele mit Server=a;...;Database=b liefern jetzt
        // zusaetzlich HOST- und DBDIENST-Funde, die Erwartungen bleiben unveraendert.
        return PSEUDONYMIZER.pseudonymize(text, de.skillshield.core.recognizer.ServerStand.ohneServerFunde(
                SCANNER.scan(text)));
    }

    /**
     * Textgleichheit als Wahrheitswert: Die Assertions rufen {@code assertTrue(gleich(..), "<Fall>")} statt
     * {@code assertEquals} mit Texten auf, damit bei einem Fehler weder Text noch Wert in der Meldung stehen
     * (Plan Kapitel 6.1).
     */
    private static boolean gleich(String erwartet, String ist) {
        return erwartet.equals(ist);
    }

    // ------------------------------------------------------------------ AK-39: Struktur byte-gleich

    /** Ein Beispiel: Text und erwarteter Text nach der Pseudonymisierung aller Funde. */
    private record Beispiel(String id, String text, String erwartet) {
    }

    private static List<Beispiel> beispiele() {
        return List.of(
                new Beispiel("json", "{\"user\": \"svc_x\", \"password\": \"" + P1 + "\"}",
                        "{\"user\": \"svc_x\", \"password\": \"[[PASSWORT_1]]\"}"),
                new Beispiel("kv", "Passwort: " + P1, "Passwort: [[PASSWORT_1]]"),
                new Beispiel("gleichheitszeichen", "db_password=" + P2 + " # Host srv01",
                        "db_password=[[PASSWORT_1]] # Host srv01"),
                new Beispiel("yaml", "user: svc_x\npassword: '" + P3 + "'\nhost: db01",
                        "user: svc_x\npassword: '[[PASSWORT_1]]'\nhost: db01"),
                new Beispiel("token", "Authorization: Bearer " + T, "Authorization: Bearer [[TOKEN_1]]"),
                new Beispiel("odbc", "Server=a;Pwd=" + P1 + ";Database=b", "Server=a;Pwd=[[PASSWORT_1]];Database=b"),
                new Beispiel("oracle", "sqlplus scott/" + P3 + "@ORCL", "sqlplus scott/[[PASSWORT_1]]@ORCL"),
                new Beispiel("kommandozeile", "tool --user svc_x --password " + P1 + " --host a",
                        "tool --user svc_x --password [[PASSWORT_1]] --host a"),
                new Beispiel("attribut", "<add key=\"Password\" value=\"" + P1 + "\" />",
                        "<add key=\"Password\" value=\"[[PASSWORT_1]]\" />"),
                new Beispiel("tabelle", "| Dienst | svc_x |\n| Passwort | " + P2 + " |",
                        "| Dienst | svc_x |\n| Passwort | [[PASSWORT_1]] |"));
    }

    @Test
    void ak39_kontextwortVerbinderAnfuehrungszeichenBenutzerUndZiel_bleibenByteGleich() {
        for (Beispiel b : beispiele()) {
            PseudonymizationResult p = pseudo(b.text());
            assertTrue(gleich(b.erwartet(), p.text()), "Beispiel " + b.id() + ": Text nach der Pseudonymisierung");
            ReidentificationResult r = REIDENTIFIER.restore(p.text(), p.mapping());
            assertTrue(gleich(b.text(), r.text()), "Beispiel " + b.id() + ": Rueckuebersetzung");
        }
    }

    /**
     * Ueber den ganzen Positivkorpus: der Text ausserhalb aller Funde steht byte-gleich im Ergebnis, an der Stelle
     * jedes Funds steht ein Platzhalter seines Typs; gleicher Typ und gleicher Wert ergeben denselben Platzhalter,
     * verschiedene Werte desselben Typs verschiedene.
     */
    @Test
    void ak39_positivkorpus_textAusserhalbDerFundeByteGleich_platzhalterKonsistent() {
        int faelle = 0;
        for (GeheimnisPositivKorpus.Fall fall : GeheimnisPositivKorpus.faelle()) {
            String text = fall.text();
            List<Finding> funde = SCANNER.scan(text);
            PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, funde);
            Map<String, String> platzhalterJeWert = new HashMap<>();
            Map<String, String> wertJePlatzhalter = new HashMap<>();
            StringBuilder erwartet = new StringBuilder();
            int pos = 0;
            for (Finding f : funde) {
                erwartet.append(text, pos, f.start());
                String schluessel = f.type().name() + "|" + f.originalValue();
                String ph = platzhalterFuer(p, f);
                erwartet.append(ph);
                String vorher = platzhalterJeWert.putIfAbsent(schluessel, ph);
                assertTrue(vorher == null || vorher.equals(ph), fall.id() + ": gleicher Wert, anderer Platzhalter");
                String wert = wertJePlatzhalter.putIfAbsent(ph, f.originalValue());
                assertTrue(wert == null || wert.equals(f.originalValue()), fall.id() + ": ein Platzhalter, zwei Werte");
                pos = f.end();
            }
            erwartet.append(text, pos, text.length());
            assertTrue(gleich(erwartet.toString(), p.text()), fall.id() + ": Text ausserhalb der Funde veraendert");
            faelle++;
        }
        assertEquals(GeheimnisPositivKorpus.faelle().size(), faelle);
        assertTrue(faelle >= 199, "Positivkorpus kleiner als 199 Faelle: " + faelle);
    }

    /** Der Platzhalter des Funds {@code f}: der Platzhalter seines Typs in der Zuordnung, der seinen Wert aufloest. */
    private static String platzhalterFuer(PseudonymizationResult p, Finding f) {
        String anfang = "[[" + f.type().name() + "_";
        for (String ph : p.mapping().placeholders()) {
            if (ph.startsWith(anfang) && p.mapping().resolve(ph).orElseThrow().equals(f.originalValue())) {
                return ph;
            }
        }
        throw new AssertionError("kein Platzhalter fuer einen Fund vom Typ " + f.type().name());
    }

    @Test
    void ak39_gleicherWertGleicherPlatzhalter_verschiedeneWerteVerschiedene() {
        String text = "Passwort: " + P1 + " und Kennwort: " + P2 + " und nochmal Passwort: " + P1;
        PseudonymizationResult p = pseudo(text);
        assertTrue(gleich("Passwort: [[PASSWORT_1]] und Kennwort: [[PASSWORT_2]] und nochmal Passwort: [[PASSWORT_1]]",
                p.text()), "Konsistenz");
        assertEquals(2, p.mapping().size());
    }

    @Test
    void ak39_dieselbeZeichenfolgeAlsPasswortUndAlsToken_zweiPlatzhalterVerschiedenenTyps() {
        // Gescannt: dieselbe Zeichenfolge T hinter einem Passwort- und einem Token-Kontextwort
        String text = "Passwort: " + T + " und Token: " + T;
        List<Finding> funde = SCANNER.scan(text);
        assertEquals(2, funde.size());
        assertEquals(GeheimnisTypen.PASSWORT, funde.get(0).type());
        assertEquals(GeheimnisTypen.TOKEN, funde.get(1).type());
        PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, funde);
        assertTrue(gleich("Passwort: [[PASSWORT_1]] und Token: [[TOKEN_2]]", p.text()), "zwei Typen");
        assertEquals(2, p.mapping().size());
        assertTrue(T.equals(p.mapping().resolve("[[PASSWORT_1]]").orElseThrow()), "PASSWORT_1");
        assertTrue(T.equals(p.mapping().resolve("[[TOKEN_2]]").orElseThrow()), "TOKEN_2");
        // Wie AK-39 wortlich: dieselbe Zeichenfolge P1, von Hand als PASSWORT und als TOKEN uebergeben
        String zwei = "a " + P1 + " b " + P1;
        List<Finding> manuell = List.of(
                new Finding(GeheimnisTypen.PASSWORT, P1, 2, 2 + P1.length(), 0.95, Finding.SOURCE_MANUAL),
                new Finding(GeheimnisTypen.TOKEN, P1, 5 + P1.length(), 5 + 2 * P1.length(), 0.95,
                        Finding.SOURCE_MANUAL));
        PseudonymizationResult m = PSEUDONYMIZER.pseudonymize(zwei, manuell);
        assertTrue(gleich("a [[PASSWORT_1]] b [[TOKEN_2]]", m.text()), "von Hand");
        assertTrue(gleich(zwei, REIDENTIFIER.restore(m.text(), m.mapping()).text()), "Rueckuebersetzung");
    }

    // ------------------------------------------------------------------ AK-40: Roundtrip

    @Test
    void ak40_ganzerPositivkorpus_rueckuebersetzungZeichengleich_keineMeldung() {
        int mitGeheimnis = 0;
        int erwartetMitGeheimnis = 0;
        for (GeheimnisPositivKorpus.Fall fall : GeheimnisPositivKorpus.faelle()) {
            if (!fall.funde().isEmpty()) {
                erwartetMitGeheimnis++;
            }
            String text = fall.text();
            List<Finding> funde = SCANNER.scan(text);
            PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, funde);
            ReidentificationResult r = REIDENTIFIER.restore(p.text(), p.mapping());
            assertTrue(gleich(text, r.text()), fall.id() + ": Rueckuebersetzung nicht zeichengleich");
            assertTrue(r.unresolved().isEmpty(), fall.id() + ": unaufgeloeste Platzhalter");
            if (funde.stream().anyMatch(f -> GeheimnisTypen.istGeheimnistyp(f.type()))) {
                mitGeheimnis++;
                for (Finding f : funde) {
                    if (GeheimnisTypen.istGeheimnistyp(f.type())) {
                        assertFalse(p.text().contains(f.originalValue()), fall.id() + ": Wert noch im Text");
                    }
                }
            }
        }
        // Faelle ohne erwarteten Geheimnis-Fund (Konfliktfaelle, in denen der Bestandsfund den Wert ganz deckt)
        // sind ebenfalls im Roundtrip; hier nur: jeder Fall mit erwartetem Fund hat einen Geheimnis-Fund im Scan
        assertEquals(erwartetMitGeheimnis, mitGeheimnis, "Faelle mit Geheimnis-Fund");
        assertTrue(mitGeheimnis >= 150, "zu wenige Faelle mit Geheimnis-Fund: " + mitGeheimnis);
    }

    @Test
    void ak40_pemKoerperMitLfUndMitCrLf_rueckuebersetzungZeichengleich() {
        for (String zeilenende : List.of("\n", "\r\n")) {
            for (String art : SynthetischeGeheimnisse.pemPrivateArten()) {
                String id = "PEM " + (zeilenende.length() == 1 ? "LF" : "CRLF") + " " + art.length();
                String text = "Schluessel:" + zeilenende + SynthetischeGeheimnisse.pemBlock(art, zeilenende, true)
                        + zeilenende + "Ende";
                List<Finding> funde = SCANNER.scan(text);
                long token = funde.stream().filter(f -> f.type().equals(GeheimnisTypen.TOKEN)).count();
                assertEquals(1, token, id + ": ein TOKEN-Fund");
                PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, funde);
                ReidentificationResult r = REIDENTIFIER.restore(p.text(), p.mapping());
                assertTrue(gleich(text, r.text()), id + ": Rueckuebersetzung");
                assertTrue(r.unresolved().isEmpty(), id + ": unaufgeloest");
                assertTrue(p.text().contains("[[TOKEN_1]]"), id + ": Platzhalter");
                assertTrue(p.text().contains(SynthetischeGeheimnisse.pemKopfzeile(art)), id + ": BEGIN-Zeile bleibt");
                assertTrue(p.text().contains(SynthetischeGeheimnisse.pemFusszeile(art)), id + ": END-Zeile bleibt");
            }
        }
    }

    /** Gemessene Endzahlen des Mischmengen-Roundtrips: Texte, Funde, Geheimnis-Funde, Texte mit Zweitvorkommen. */
    private static final String MISCHMENGE_ROUNDTRIP = "texte=100000|funde=238145|geheimnisFunde=91682|resttexte=562";

    /**
     * Klassen der freien Zweitvorkommen (Text, Zahl der Texte mit mindestens einem Vorkommen dieser Klasse, ein Text
     * kann in mehreren Klassen stehen) und die Zahl der freien Vorkommen je Klasse; gemessen und fest, die Klasse
     * SONSTIGE muss 0 sein. Siehe {@link #klasse(String, int, String, String, String)}.
     */
    private static final String MISCHMENGE_KLASSEN =
            "A=280/284;A2=9/9;D=227/237;G=23/23;K=5/5;J=3/3;P=18/18;I=2/2;R=1/1;X=2/7;SONSTIGE=0/0";

    /** Zahl der freien Vorkommen insgesamt (Summe der Klassen). */
    private static final int MISCHMENGE_VORKOMMEN = 589;

    /** Die Kontextwoerter der Generatoren in Kleinschreibung (fuer die Klasse R). */
    private static final Set<String> KONTEXTWOERTER = kontextwoerter();

    private static Set<String> kontextwoerter() {
        Set<String> s = new LinkedHashSet<>();
        for (String w : GeheimnisPositivGenerator.PASSWORT_KONTEXTE) {
            s.add(w.toLowerCase(Locale.ROOT));
        }
        for (String w : GeheimnisPositivGenerator.TOKEN_KONTEXTE) {
            s.add(w.toLowerCase(Locale.ROOT));
        }
        return s;
    }

    /**
     * Ordnet ein freies Zweitvorkommen (Vorkommen eines Werts, den ein Geheimnis-Fund geschuetzt hat, an einer Stelle
     * ohne Fund) einer Klasse zu. {@code vor} ist der Text von Zeilenanfang bis zum Vorkommen.
     * <ul>
     * <li>X: Wert unter vier Zeichen (Teilfund; Zaehlartefakt, kein Hinweis auf eine Grenze).</li>
     * <li>A, A2: {@code AccountKey=Wert} in einer Zeile mit Text vor der Zeichenfolge (A: Text mit Satzzeichen vor
     * {@code Server=a;}, A2: {@code Server=a} an den Text geklebt): Grenze "T-9: AccountKey hinter Text in derselben
     * Zeile" (Paare ab Zeilenanfang, Paarnamen nur Buchstaben, Ziffern, Leerzeichen, {@code _}, {@code -}).</li>
     * <li>P: PEM-Koerper ohne END-Markierung mit Text vor der BEGIN-Zeile (T-7, "T-7 PEM ohne END-Markierung").
     * Pruefung lockerer als beschrieben: Es genuegt ein Wert mit Zeilenumbruch oder mindestens 100 Zeichen.</li>
     * <li>J: JWT ohne Trenner an eine IP-Adresse oder Nummer geklebt (Wortgrenze der Form, T-7). Pruefung lockerer
     * als beschrieben: Es genuegt ein Wert, der mit dem JWT-Anfang beginnt; ob etwas davor klebt, wird nicht
     * geprueft.</li>
     * <li>G: {@code --password} oder {@code sqlplus scott/} ohne Leerraum an ein Vorwort geklebt (Anker der
     * Verbindungsregel braucht Leerraum oder Zeilenanfang davor, Wortgrenzen-Regel).</li>
     * <li>D: Wert mit sechs oder sieben Zeichen hinter {@code | Passwort |}, {@code Passwort ist},
     * {@code <password>} oder {@code Passwort:} mit Umbruch (W6 mit Konfidenz 0,80 greift nicht, G-14/W6-Grenze der
     * schwachen Verbinder).</li>
     * <li>K: Kontextwort an das Vorwort geklebt ({@code ...e.jsonPW: Wert}; Kontextwort braucht Wortgrenze, G-8).
     * Pruefung lockerer als beschrieben: Es genuegt, dass vor dem Wert {@code : } steht; 3 der 5 Faelle sind
     * {@code PW}/{@code pwd} an ein Vorwort geklebt (G-8), 2 (Texte 8044 und 15741) ein Folge-Kontextwort, das an
     * den vorigen Wert geklebt ist: Grenze "T-9: Folge-Kontextwort an den Wert geklebt" (Nutzer, Abnahme von T-9).</li>
     * <li>I: Wert hinter {@code Passwort ist} oder {@code Secret ist}, an den ein weiteres Kontextwort mit K1
     * ohne Leerraum geklebt ist ({@code Wert}{@code passwort=Wert2}): vorderer Teil bleibt lesbar wie in T-4 (Grenze
     * "T-4 Verbinderzeichen im Wert hinter dem Zwischenteil", G-19).</li>
     * <li>R: Der Wert ist selbst ein Kontextwort ({@code Token}): Reststueck, das mit dem Kontextwort gleich lautet
     * ({@code Token: 203.0.113.118Token: Wert}); kein Zaehlartefakt, sondern ein Fall derselben Grenze wie 2 der 5
     * K-Faelle: Folge-Kontextwort an den Wert geklebt ("T-9: Folge-Kontextwort an den Wert geklebt").</li>
     * <li>SONSTIGE: nichts davon (muss 0 sein).</li>
     * </ul>
     */
    private static String klasse(String text, int q, String wert, String vor, String nach) {
        if (wert.length() < 4) {
            return "X";
        }
        int ls = Math.max(text.lastIndexOf('\n', q - 1) + 1, 0);
        String vorherigeZeile = ls > 0 ? text.substring(Math.max(text.lastIndexOf('\n', ls - 2) + 1, 0), ls - 1) : "";
        if (vor.endsWith("AccountKey=")) {
            boolean geklebt = vor.length() > "Server=a;AccountKey=".length()
                    && !Character.isWhitespace(vor.charAt(vor.length() - "Server=a;AccountKey=".length() - 1));
            return geklebt ? "A2" : "A";
        }
        if (wert.indexOf('\n') >= 0 || wert.length() >= 100) {
            return "P";
        }
        if (wert.startsWith("ey" + "J")) {
            return "J";
        }
        if (vor.endsWith("--password ") || vor.endsWith("scott/")) {
            return "G";
        }
        if (wert.length() < 8 && (vor.endsWith("| Passwort | ") || vor.endsWith("Passwort ist ")
                || vor.endsWith("<password>") || (vor.isEmpty() && vorherigeZeile.endsWith("Passwort:")))) {
            return "D";
        }
        if (vor.endsWith(": ") && vor.length() > 3) {
            return "K";
        }
        if (KONTEXTWOERTER.contains(wert.toLowerCase(Locale.ROOT))) {
            return "R";
        }
        if ((vor.endsWith("Secret ist ") || vor.endsWith("Passwort ist ")) && !nach.isEmpty()
                && Character.isLetter(nach.charAt(0))) {
            return "I";
        }
        return "SONSTIGE";
    }

    /**
     * Roundtrip ueber die ganze Mischmenge ({@link GeheimnisMischGenerator}, 100 000 Texte): Scan, Pseudonymisierung
     * aller Funde, der Text ausserhalb der Funde steht byte-gleich im Ergebnis (an jedem Fund steht ein Platzhalter
     * seines Typs), die Rueckuebersetzung ist zeichengleich und ohne Meldung.
     *
     * <p>Zusaetzlich wird gezaehlt, wo ein Wert, den ein Geheimnis-Fund geschuetzt hat, im Text noch einmal an einer
     * Stelle <b>ohne Fund</b> steht (freies Zweitvorkommen; Texte mit Rest). Das misst nur Werte, die an anderer
     * Stelle gefunden wurden; ein Wert ganz ohne Fund taucht hier nicht auf. Jedes Vorkommen wird einer Klasse
     * zugeordnet ({@link #klasse(String, int, String, String, String)}); die Klassen sind bekannte
     * Grenzen oder (X) ein Zaehlartefakt; ein Fall von G-3 (derselbe Wert ohne Kontextwort) ist darunter nicht
     * ausgeschlossen, die Klassifizierung prueft (siehe K, P, J) lockerer als beschrieben. Die Restklasse SONSTIGE
     * muss 0 sein. Zahlen exakt festgehalten, keine Meldung nennt einen Wert.
     */
    @Test
    void ak40_mischmenge_scanPseudonymisierungRueckuebersetzung_zeichengleichMitExaktenZahlen() {
        List<String> texte = GeheimnisMischGenerator.texte();
        int funde = 0;
        int geheimnisFunde = 0;
        int resttexte = 0;
        int vorkommen = 0;
        Map<String, int[]> klassen = new TreeMap<>();
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            // Umgestellt durch server-hosts-erkennung T-6: alt: alle Funde von standard(); neu: ohne die sechs
            // Quellen des Features (Plan 6.4); die Zahlen und Klassen unten bleiben unveraendert. Die 11 929 ODBC-
            // Funde der Mischmenge stehen einzeln in ServerDifferenzTest#mischmenge_odbcFunde_einzelnFestgeschrieben.
            List<Finding> liste = de.skillshield.core.recognizer.ServerStand.ohneServerFunde(SCANNER.scan(text));
            PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, liste);
            StringBuilder erwartet = new StringBuilder();
            int pos = 0;
            Set<String> werte = new LinkedHashSet<>();
            for (Finding f : liste) {
                erwartet.append(text, pos, f.start()).append(platzhalterFuer(p, f));
                pos = f.end();
                if (GeheimnisTypen.istGeheimnistyp(f.type())) {
                    geheimnisFunde++;
                    werte.add(f.originalValue());
                }
            }
            Set<String> klassenDesTextes = new TreeSet<>();
            for (String wert : werte) {
                if (!p.text().contains(wert)) {
                    continue;
                }
                for (int q = text.indexOf(wert); q >= 0; q = text.indexOf(wert, q + 1)) {
                    int von = q;
                    int bis = q + wert.length();
                    if (liste.stream().noneMatch(f -> f.start() <= von && f.end() >= bis)) {
                        String vor = text.substring(Math.max(text.lastIndexOf('\n', q - 1) + 1, 0), q);
                        String nach = text.substring(bis, Math.min(text.length(), bis + 20));
                        String k = klasse(text, q, wert, vor, nach);
                        klassenDesTextes.add(k);
                        klassen.computeIfAbsent(k, z -> new int[2])[1]++;
                        vorkommen++;
                    }
                }
            }
            for (String k : klassenDesTextes) {
                klassen.get(k)[0]++;
            }
            boolean rest = !klassenDesTextes.isEmpty();
            erwartet.append(text, pos, text.length());
            assertTrue(gleich(erwartet.toString(), p.text()), "Text " + i + ": Text ausserhalb der Funde veraendert");
            ReidentificationResult r = REIDENTIFIER.restore(p.text(), p.mapping());
            assertTrue(gleich(text, r.text()), "Text " + i + ": Rueckuebersetzung nicht zeichengleich");
            assertTrue(r.unresolved().isEmpty(), "Text " + i + ": unaufgeloeste Platzhalter");
            funde += liste.size();
            resttexte += rest ? 1 : 0;
        }
        assertEquals(MISCHMENGE_ROUNDTRIP,
                "texte=" + texte.size() + "|funde=" + funde + "|geheimnisFunde=" + geheimnisFunde + "|resttexte="
                        + resttexte);
        StringBuilder zaehlung = new StringBuilder();
        for (String k : List.of("A", "A2", "D", "G", "K", "J", "P", "I", "R", "X", "SONSTIGE")) {
            int[] z = klassen.getOrDefault(k, new int[2]);
            zaehlung.append(zaehlung.length() == 0 ? "" : ";").append(k).append('=').append(z[0]).append('/')
                    .append(z[1]);
        }
        assertEquals(MISCHMENGE_KLASSEN, zaehlung.toString());
        assertEquals(MISCHMENGE_VORKOMMEN, vorkommen);
        assertEquals(0, klassen.getOrDefault("SONSTIGE", new int[2])[1], "Restklasse SONSTIGE");
    }

    // ------------------------------------------------------------------ AK-41: Mensch entscheidet

    @Test
    void ak41_scanLiefertFundeJederStufe_ersetztWirdNurWasUebergebenWird() {
        // P6 hat sechs Zeichen (Stufe wahrscheinlich), P1 elf (Stufe sicher), T mit Token-Kontext (sicher)
        String text = "Passwort: " + P6 + "\nKennwort: " + P1 + "\nToken: " + T;
        List<Finding> funde = SCANNER.scan(text);
        assertEquals(3, funde.size());
        assertEquals(ConfidenceLevel.WAHRSCHEINLICH, funde.get(0).level());
        assertEquals(ConfidenceLevel.SICHER, funde.get(1).level());
        assertEquals(ConfidenceLevel.SICHER, funde.get(2).level());
        // Nichts uebergeben: der Text bleibt unveraendert, keine Zuordnung
        PseudonymizationResult keine = PSEUDONYMIZER.pseudonymize(text, List.of());
        assertTrue(gleich(text, keine.text()), "ohne Uebergabe unveraendert");
        assertEquals(0, keine.mapping().size());
        // Der Passwort-Fund der ersten Zeile ist abgewaehlt: dort bleibt der Wert, die anderen sind ersetzt
        List<Finding> ohneErsten = List.of(funde.get(1), funde.get(2));
        PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, ohneErsten);
        assertTrue(gleich("Passwort: " + P6 + "\nKennwort: [[PASSWORT_1]]\nToken: [[TOKEN_2]]", p.text()),
                "abgewaehlter Fund bleibt Klartext");
        assertTrue(gleich(text, REIDENTIFIER.restore(p.text(), p.mapping()).text()), "Rueckuebersetzung");
    }

    @Test
    void ak41_antwortMitPlatzhalter_wirdWieJederPlatzhalterZurueckuebersetzt() {
        String text = "Passwort: " + P1;
        PseudonymizationResult p = pseudo(text);
        assertTrue(gleich("Passwort: [[PASSWORT_1]]", p.text()), "gesendeter Text");
        ReidentificationResult r = REIDENTIFIER.restore("Antwort: setzen Sie [[PASSWORT_1]] neu, nicht [[PASSWORT_9]].",
                p.mapping());
        assertTrue(gleich("Antwort: setzen Sie " + P1 + " neu, nicht [[PASSWORT_9]].", r.text()), "Antwort");
        assertEquals(1, r.unresolved().size(), "der unbekannte Platzhalter wird gemeldet");
    }

    // ------------------------------------------------------------------ AK-45: Randfaelle und Determinismus

    @Test
    void ak45_leererTextUndReinerLeerraum_leereListe() {
        assertEquals(List.of(), SCANNER.scan(""));
        assertEquals(List.of(), SCANNER.scan(" "));
        assertEquals(List.of(), SCANNER.scan(" \t\r\n  \n"));
        assertEquals(List.of(), SCANNER.scan(NBSP + DUENN + NBSP));
        assertEquals(List.of(), SCANNER.scan("\n\n\n"));
    }

    @Test
    void ak45_nullAlsText_nullPointerExceptionMitMeldungText() {
        NullPointerException e = assertThrows(NullPointerException.class, () -> SCANNER.scan(null));
        assertEquals("text", e.getMessage());
    }

    @Test
    void ak45_emojiImWert_keinFundBeginntOderEndetMitten_imSurrogatpaar() {
        List<String> werte = List.of(P2 + EMOJI, EMOJI + P2, "Wolke#" + EMOJI + "Fuchs7x", P1 + EMOJI + EMOJI + "ab",
                EMOJI + "Ab3!" + EMOJI + "x");
        int mitFund = 0;
        for (int i = 0; i < werte.size(); i++) {
            for (String vor : List.of("Passwort: ", "Passwort: \"", "Token: ", "--password ")) {
                String nach = vor.endsWith("\"") ? "\" Ende" : " Ende";
                String text = vor + werte.get(i) + nach;
                String id = "Emoji " + i + " " + vor.length();
                List<Finding> funde = SCANNER.scan(text);
                for (Finding f : funde) {
                    assertFalse(mitteImPaar(text, f.start()), id + ": Beginn mitten im Surrogatpaar");
                    assertFalse(mitteImPaar(text, f.end()), id + ": Ende mitten im Surrogatpaar");
                }
                PseudonymizationResult p = PSEUDONYMIZER.pseudonymize(text, funde);
                assertTrue(gleich(text, REIDENTIFIER.restore(p.text(), p.mapping()).text()), id + ": Roundtrip");
                mitFund += funde.isEmpty() ? 0 : 1;
            }
        }
        assertTrue(mitFund >= 10, "zu wenige Emoji-Faelle mit Fund: " + mitFund);
    }

    private static boolean mitteImPaar(String text, int index) {
        return index > 0 && index < text.length() && Character.isHighSurrogate(text.charAt(index - 1))
                && Character.isLowSurrogate(text.charAt(index));
    }

    @Test
    void ak45_nbspUndDuennesLeerzeichen_wieEinLeerzeichenZwischenVerbinderUndWert() {
        for (String vor : List.of("Passwort:", "Kennwort =", "Passwort ist", "Passwort:\n", "Token:", "Bearer",
                "Authorization: Bearer")) {
            String wert = vor.contains("Token") || vor.contains("Bearer") ? T : P1;
            String mitLeerzeichen = vor + " " + wert + " Ende";
            List<Finding> referenz = SCANNER.scan(mitLeerzeichen);
            assertFalse(referenz.isEmpty(), "Referenz " + vor.length() + " ohne Fund");
            for (String leer : List.of(NBSP, DUENN, " " + NBSP, DUENN + DUENN)) {
                String text = vor + leer + wert + " Ende";
                List<Finding> funde = SCANNER.scan(text);
                assertEquals(referenz.size(), funde.size(), "Zahl " + vor.length() + " " + leer.length());
                for (int i = 0; i < funde.size(); i++) {
                    Finding a = referenz.get(i);
                    Finding b = funde.get(i);
                    assertEquals(a.type(), b.type());
                    assertEquals(a.source(), b.source());
                    assertEquals(a.confidence(), b.confidence());
                    assertEquals(a.end() - a.start(), b.end() - b.start(), "Laenge des Werts");
                    assertTrue(a.originalValue().equals(b.originalValue()), "Wert gleich");
                }
            }
        }
    }

    /** Ob ein Fund den Wert {@code wert} im Text ganz deckt (der Wert steht genau einmal im Text). */
    private static boolean geschuetzt(String text, String wert) {
        int p = text.indexOf(wert);
        for (Finding f : SCANNER.scan(text)) {
            if (f.start() <= p && f.end() >= p + wert.length()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Bekannte Grenze (in T-9 gemessen und von security erweitert, kein Produktcode geaendert): Die
     * Kommandozeilen-Form der Verbindungsregel ({@code --password Wert}, {@code --token Wert}, {@code --pass Wert})
     * trennt Option und Wert nur durch genau ein Leerzeichen. Mit NBSP (U+00A0), U+2009, U+202F, U+2007, U+3000, zwei
     * Leerzeichen, Leerzeichen und NBSP oder zwei NBSP dazwischen bleibt der Wert lesbar; {@code --pass} ist auch mit
     * Tabulator kein Fund. {@code --password} und {@code --token} mit Tabulator sind ein Fund (die Kontextregel
     * greift). Die Formen mit {@code :} und {@code =} und {@code Bearer} sind nicht betroffen (siehe
     * {@code ak45_nbspUndDuennesLeerzeichen_...}). Abweichung von AK-45 ("wie ein Leerzeichen"), im Javadoc von
     * {@code PasswortRecognizer} und {@code Verbindungsregel} genannt.
     */
    @Test
    void bekannteGrenze_kommandozeileMitAnderemLeerraum_keinFund() {
        String schmal = String.valueOf((char) 0x202F);
        String breit = String.valueOf((char) 0x3000);
        String ziffernbreit = String.valueOf((char) 0x2007);
        List<String> leerraum = List.of(NBSP, DUENN, schmal, ziffernbreit, breit, "  ", " " + NBSP, NBSP + NBSP);
        for (String leer : leerraum) {
            String id = "Leerraum der Laenge " + leer.length() + " Zeichen " + (int) leer.charAt(leer.length() - 1);
            assertFalse(geschuetzt("tool --password" + leer + P1 + " --host a", P1), id + " --password");
            assertFalse(geschuetzt("tool --token" + leer + T + " --host a", T), id + " --token");
            assertFalse(geschuetzt("tool --pass" + leer + P1 + " --host a", P1), id + " --pass");
        }
        // Gegenproben: ein Leerzeichen und der Tabulator (nur --password und --token) schuetzen
        assertTrue(geschuetzt("tool --password " + P1 + " --host a", P1), "--password mit einem Leerzeichen");
        assertTrue(geschuetzt("tool --token " + T + " --host a", T), "--token mit einem Leerzeichen");
        assertTrue(geschuetzt("tool --pass " + P1 + " --host a", P1), "--pass mit einem Leerzeichen");
        assertTrue(geschuetzt("tool --password\t" + P1 + " --host a", P1), "--password mit Tabulator");
        assertFalse(geschuetzt("tool --pass\t" + P1 + " --host a", P1), "--pass mit Tabulator");
        assertTrue(geschuetzt("tool --password=" + NBSP + P1 + " --host a", P1), "mit Gleichheitszeichen");
    }

    /**
     * Bekannte Grenze (T-9, security): Eine Option, die nicht in der geschlossenen Liste der Verbindungsregel steht
     * ({@code --db-password}, {@code -Password}), ist mit einem Leerzeichen kein Fund; mit Tabulator greift die
     * Kontextregel (Wort auf {@code password} endend). Die Ursache ist eine andere als beim Leerraum: Die Option fehlt
     * in der Liste, nicht der Trenner. Keine Produktaenderung.
     */
    @Test
    void bekannteGrenze_kommandozeileOptionAusserhalbDerListe_keinFund() {
        assertFalse(geschuetzt("tool --db-password " + P1 + " --host a", P1), "--db-password mit Leerzeichen");
        assertFalse(geschuetzt("tool -Password " + P1 + " --host a", P1), "-Password mit Leerzeichen");
        assertFalse(geschuetzt("tool -p " + P1 + " --host a", P1), "-p mit Leerzeichen");
        assertTrue(geschuetzt("tool --db-password\t" + P1 + " --host a", P1), "--db-password mit Tabulator");
        assertTrue(geschuetzt("tool --db-password=" + P1 + " --host a", P1), "--db-password mit Gleichheitszeichen");
    }

    @Test
    void ak45_gleicherTextGleicheFundliste_sortiertUeberlappungsfreiTeilstringInvariante() {
        List<String> texte = new ArrayList<>();
        for (GeheimnisPositivKorpus.Fall fall : GeheimnisPositivKorpus.faelle()) {
            texte.add(fall.text());
        }
        texte.addAll(GeheimnisMischGenerator.texte(GeheimnisMischGenerator.SEED, 3_000));
        TextScanner zweiter = TextScanner.standard();
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            List<Finding> a = SCANNER.scan(text);
            List<Finding> b = SCANNER.scan(text);
            List<Finding> c = zweiter.scan(text);
            assertEquals(a, b, "Text " + i + ": zweiter Lauf");
            assertEquals(a, c, "Text " + i + ": zweiter Scanner");
            for (int k = 0; k < a.size(); k++) {
                Finding f = a.get(k);
                assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Text " + i + " Fund " + k
                        + ": Teilstring-Invariante");
                if (k > 0) {
                    assertTrue(a.get(k - 1).end() <= f.start(), "Text " + i + " Fund " + k + ": Reihenfolge");
                }
            }
        }
    }
}
