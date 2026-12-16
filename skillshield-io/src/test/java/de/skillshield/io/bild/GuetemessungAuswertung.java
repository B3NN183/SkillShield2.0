package de.skillshield.io.bild;

import de.skillshield.core.model.Finding;
import de.skillshield.io.bild.BildPositivKorpus.Marke;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Die Rechnung der Guetemessung von datei-import-screenshots T-5 (AK-17, AK-18, AK-26, AK-69 bis AK-73, N-31): aus dem
 * Soll-Text, dem erkannten Text und den Funden des Scanners entstehen Urteile und Zaehler. Reine Logik ohne Tesseract
 * (getestet in {@code GuetemessungAuswertungTest}). Alle Ausgaben sind Zahlen und feste Ursachen; kein Urteil und kein
 * Zaehler traegt erkannten Text oder einen Fundwert (N-30 Nr. 1).
 */
final class GuetemessungAuswertung {

    /** Ausgang einer Marke. */
    enum Ausgang {
        /** Ein Fund deckt die Marke vollstaendig ab (Text gleich, Typ richtig). */
        GEFUNDEN,
        /** Zu kurzer, zu langer oder falscher Fund. */
        TEILWEISE,
        /** Gefunden, aber mit anderem Typ, weil ein Kontextwort am Zeilenende davor steht (N-31 Nr. 3). */
        ANDERER_TYP_KV,
        /** Nicht gefunden. */
        NICHT_GEFUNDEN
    }

    /** Die festen Ursachen eines Misserfolgs (AK-71). */
    static final String U_ZEILE_FEHLT = "Zeile fehlt";
    static final String U_ZEICHEN = "Zeichen falsch gelesen";
    static final String U_KONTEXT_GETRENNT = "Kontextwort getrennt vom Wert";
    static final String U_UMGEBUNG = "Umgebung falsch gelesen";
    static final String U_ERKENNER = "Erkenner";
    static final String U_TYP = "falscher Typ";
    static final String U_LAENGE = "Fund zu kurz oder zu lang";
    static final String U_ABWEICHEND = "falsch gelesen, Fund abweichend";

    /** Eine Soll-Zeile gilt im erkannten Text als vorhanden, wenn eine Zeile ihr zu mindestens so viel gleicht. */
    static final double ZEILE_VORHANDEN_AB = 0.5;
    /** Ein Pflichtwert gilt als falsch gelesen (statt nicht gelesen), wenn der Abstand höchstens so viel ist. */
    static final double FALSCH_GELESEN_BIS = 0.34;
    /** Eine Tabellenzeile gilt in der toleranten Zählung ab dieser Ähnlichkeit zur Soll-Zeile als gelesen (AK-18). */
    static final double TABELLE_TOLERANT_AB = 0.8;
    /** Ein zusätzlicher Fund gilt als einem Pflichtwert ähnlich (falsch gelesen, trotzdem gefunden), ab diesem Wert. */
    static final double FUND_AEHNLICH_AB = 0.6;

    /**
     * Urteil zu einer Marke.
     *
     * @param ausgang der Ausgang
     * @param ursache die feste Ursache oder leer bei {@link Ausgang#GEFUNDEN}
     */
    record Urteil(Ausgang ausgang, String ursache) { }

    /** Zaehler fuer die Woerter einer TSV-Ausgabe. */
    record Woerter(int gesamt, int unsicher) {
        /** M-26 nach D-25: mindestens 10 Woerter und mehr als die Haelfte unsicher. */
        boolean ablehnung() {
            return gesamt >= 10 && unsicher * 2 > gesamt;
        }
    }

    private static final Pattern KONTEXT_ENDE = Pattern.compile("(?:^|[^\\p{L}\\p{N}])(?:IK|LANR|KVNR|BSNR):$");
    private static final Pattern KONTEXT = Pattern.compile("(?:^|[^\\p{L}\\p{N}])(?:IK|LANR|KVNR|BSNR):");

    private GuetemessungAuswertung() { }

    // ----------------------------------------------------------------------------------------------- Text

    /** Wie die Bereinigung des Produkts: Ligaturen, geschuetztes Leerzeichen, weicher Strich, kein Seitenvorschub. */
    static String bereinigt(String ocr) {
        return BildKorpusSaetze.bereinigeProbe(ocr.replace("\f", "")).replace("\r\n", "\n");
    }

    /** Die Zeilen eines Textes (ohne Zeilenende). */
    static List<String> zeilen(String text) {
        return List.of(text.split("\n", -1));
    }

    private static String eng(String s) {
        return s.replaceAll("\\s+", " ").strip();
    }

    /** Ob der Text nur aus Leerraum, Steuerzeichen und U+FFFD besteht (nichts, was ein Wort waere): M-3. */
    static boolean ohneText(String bereinigt) {
        return bereinigt.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c)
                || c == 0xFFFD);
    }

    /** Zahl der Woerter (durch Leerraum getrennt) eines Textes. */
    static int woerter(String text) {
        String s = text.strip();
        return s.isEmpty() ? 0 : s.split("\\s+").length;
    }

    // ------------------------------------------------------------------------------------------- Abstand

    /** Levenshtein-Abstand zweier Zeichenfolgen (falsche, fehlende und ueberzaehlige Zeichen). */
    static int abstand(String a, String b) {
        int[] vor = new int[b.length() + 1];
        int[] jetzt = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            vor[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            jetzt[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int ersatz = vor[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                jetzt[j] = Math.min(ersatz, Math.min(vor[j] + 1, jetzt[j - 1] + 1));
            }
            int[] t = vor;
            vor = jetzt;
            jetzt = t;
        }
        return vor[b.length()];
    }

    /** Aehnlichkeit 0 bis 1 ({@code 1 - Abstand / laengere Laenge}). */
    static double aehnlichkeit(String a, String b) {
        int m = Math.max(a.length(), b.length());
        return m == 0 ? 1.0 : 1.0 - (double) abstand(a, b) / m;
    }

    /**
     * Kleinster Abstand von {@code muster} zu einem Teilstueck von {@code text} (Verfahren nach Sellers), und das Ende
     * (exklusiv) des besten Teilstuecks.
     *
     * @return {@code {abstand, ende}}
     */
    static int[] bestesTeilstueck(String muster, String text) {
        int n = muster.length();
        int[] spalte = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            spalte[i] = i;
        }
        int bester = n;
        int ende = 0;
        for (int j = 1; j <= text.length(); j++) {
            int diag = spalte[0];
            spalte[0] = 0;
            for (int i = 1; i <= n; i++) {
                int alt = spalte[i];
                int ersatz = diag + (muster.charAt(i - 1) == text.charAt(j - 1) ? 0 : 1);
                spalte[i] = Math.min(ersatz, Math.min(spalte[i] + 1, spalte[i - 1] + 1));
                diag = alt;
            }
            if (spalte[n] < bester) {
                bester = spalte[n];
                ende = j;
            }
        }
        return new int[] {bester, ende};
    }

    /** Der Text zum Vergleich der Zeichenfehler: Zeilen mit einfachem Leerzeichen, ohne leere Zeilen. */
    static String vergleichstext(List<String> zeilen) {
        List<String> l = new ArrayList<>();
        for (String z : zeilen) {
            String s = eng(z);
            if (!s.isEmpty()) {
                l.add(s);
            }
        }
        return String.join("\n", l);
    }

    /** Falsche, fehlende und ueberzaehlige Zeichen gegen den Soll-Text (AK-72); gezaehlt wird der Abstand. */
    static int zeichenfehler(List<String> soll, String ocr) {
        return abstand(vergleichstext(soll), vergleichstext(zeilen(bereinigt(ocr))));
    }

    /** Zeichen des Soll-Textes (Vergleichsform). */
    static int sollZeichen(List<String> soll) {
        return vergleichstext(soll).length();
    }

    // ------------------------------------------------------------------------------------------------ TSV

    /** Zaehlt die Woerter der TSV-Ausgabe (Stufe 5, Spalte 11 Sicherheit, Spalte 12 Text); unsicher heisst unter 60. */
    static Woerter woerterAusTsv(String tsv) {
        int gesamt = 0;
        int unsicher = 0;
        for (String z : tsv.split("\\R")) {
            String[] f = z.split("\t", -1);
            if (f.length != 12 || !f[0].equals("5")) {
                continue;
            }
            double konf;
            try {
                konf = Double.parseDouble(f[10].replace(',', '.'));
            } catch (NumberFormatException e) {
                continue;
            }
            if (konf < 0) {
                continue;
            }
            gesamt++;
            if (konf < 60) {
                unsicher++;
            }
        }
        return new Woerter(gesamt, unsicher);
    }

    // ------------------------------------------------------------------------------------ Zeilen und Lage

    /** Die Anfangspositionen der Zeilen eines Textes. */
    static int[] zeilenStart(String text) {
        List<Integer> l = new ArrayList<>();
        l.add(0);
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                l.add(i + 1);
            }
        }
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = l.get(i);
        }
        return a;
    }

    /** Index der Zeile, in der die Position liegt. */
    static int zeileVon(int[] starts, int pos) {
        int z = 0;
        for (int i = 0; i < starts.length; i++) {
            if (starts[i] <= pos) {
                z = i;
            }
        }
        return z;
    }

    private static String zeile(String text, int[] starts, int i) {
        int von = starts[i];
        int bis = i + 1 < starts.length ? starts[i + 1] - 1 : text.length();
        return text.substring(von, Math.max(von, bis));
    }

    private static boolean endetMitKontextwort(String zeile) {
        return KONTEXT_ENDE.matcher(zeile.stripTrailing()).find();
    }

    /** Zaehler der Lage "KV-Kontextwort am Zeilenende" (N-28, N-31 Nr. 3). */
    record Lage(int kontextwoerter, int amZeilenende, int folgezeileMitFund, int folgezeileNichtLeerMitFund) {
        /** Summe zweier Zaehler. */
        Lage plus(Lage o) {
            return new Lage(kontextwoerter + o.kontextwoerter, amZeilenende + o.amZeilenende,
                    folgezeileMitFund + o.folgezeileMitFund,
                    folgezeileNichtLeerMitFund + o.folgezeileNichtLeerMitFund);
        }

        /** Null. */
        static final Lage NULL = new Lage(0, 0, 0, 0);
    }

    private static boolean fundInZeile(List<Finding> funde, int von, int bis) {
        for (Finding f : funde) {
            if (f.start() < bis && f.end() > von) {
                return true;
            }
        }
        return false;
    }

    /**
     * Zaehlt die Lage im erkannten (bereinigten) Text: alle Kontextwoerter, die davon am Zeilenende stehen, und wie
     * oft die Folgezeile (die naechste Zeile, oder die naechste nicht leere) einen Fund ergibt.
     */
    static Lage lage(String text, List<Finding> funde) {
        Matcher m = KONTEXT.matcher(text);
        int woerter = 0;
        while (m.find()) {
            woerter++;
        }
        int[] starts = zeilenStart(text);
        int amEnde = 0;
        int direkt = 0;
        int nichtLeer = 0;
        for (int i = 0; i < starts.length - 1; i++) {
            if (!endetMitKontextwort(zeile(text, starts, i))) {
                continue;
            }
            amEnde++;
            int von = starts[i + 1];
            int bis = i + 2 < starts.length ? starts[i + 2] : text.length();
            if (fundInZeile(funde, von, bis)) {
                direkt++;
            }
            int j = i + 1;
            while (j < starts.length - 1 && zeile(text, starts, j).isBlank()) {
                j++;
            }
            int v2 = starts[j];
            int b2 = j + 1 < starts.length ? starts[j + 1] : text.length();
            if (!zeile(text, starts, j).isBlank() && fundInZeile(funde, v2, b2)) {
                nichtLeer++;
            }
        }
        // Ein Kontextwort am Ende der letzten Zeile hat keine Folgezeile und zaehlt nur als "am Zeilenende".
        if (starts.length > 0 && endetMitKontextwort(zeile(text, starts, starts.length - 1))) {
            amEnde++;
        }
        return new Lage(woerter, amEnde, direkt, nichtLeer);
    }

    /** Ob die Zeile vor der Zeile der Position mit einem Kontextwort endet (die Lage aus N-28). */
    static boolean kontextVorZeile(String text, int pos) {
        int[] starts = zeilenStart(text);
        int i = zeileVon(starts, pos);
        return i > 0 && endetMitKontextwort(zeile(text, starts, i - 1));
    }

    // ---------------------------------------------------------------------------------------------- Marken

    /**
     * Urteil zu einer Marke des Positivkorpus. {@code verbraucht} nimmt die Funde auf, die schon einer Marke gedient
     * haben (zwei gleiche Marken in einem Bild zaehlen je einmal).
     */
    static Urteil urteil(Marke m, List<String> soll, String ocr, List<Finding> funde, Set<Finding> verbraucht) {
        List<Integer> orte = new ArrayList<>();
        for (int i = ocr.indexOf(m.text()); i >= 0; i = ocr.indexOf(m.text(), i + 1)) {
            orte.add(i);
        }
        boolean anderer = false;
        boolean anderesKv = false;
        for (int s : orte) {
            int e = s + m.text().length();
            for (Finding f : funde) {
                if (f.start() == s && f.end() == e && !verbraucht.contains(f)) {
                    if (f.type().name().equals(m.typ())) {
                        verbraucht.add(f);
                        return new Urteil(Ausgang.GEFUNDEN, "");
                    }
                    anderer = true;
                    anderesKv |= kontextVorZeile(ocr, s);
                }
            }
        }
        if (anderer) {
            return anderesKv ? new Urteil(Ausgang.ANDERER_TYP_KV, U_TYP) : new Urteil(Ausgang.TEILWEISE, U_TYP);
        }
        for (int s : orte) {
            if (fundInZeile(funde, s, s + m.text().length())) {
                return new Urteil(Ausgang.TEILWEISE, U_LAENGE);
            }
        }
        int[] starts = zeilenStart(ocr);
        String sollZeile = eng(soll.get(m.zeile()));
        if (!orte.isEmpty()) {
            int s = orte.get(0);
            int zeile = zeileVon(starts, s);
            String ocrZeile = zeile(ocr, starts, zeile);
            int vorMarke = sollZeile.indexOf(m.text());
            boolean kontextDavor = vorMarke > 0 && !sollZeile.substring(0, vorMarke).isBlank();
            if (kontextDavor && s == starts[zeile]) {
                return new Urteil(Ausgang.NICHT_GEFUNDEN, U_KONTEXT_GETRENNT);
            }
            return new Urteil(Ausgang.NICHT_GEFUNDEN,
                    eng(ocrZeile).equals(sollZeile) ? U_ERKENNER : U_UMGEBUNG);
        }
        // Marke steht nicht im Text: ist die Zeile ueberhaupt da?
        double beste = 0;
        int besteZeile = -1;
        for (int i = 0; i < starts.length; i++) {
            double a = aehnlichkeit(sollZeile, eng(zeile(ocr, starts, i)));
            if (a > beste) {
                beste = a;
                besteZeile = i;
            }
        }
        if (besteZeile < 0 || beste < ZEILE_VORHANDEN_AB) {
            return new Urteil(Ausgang.NICHT_GEFUNDEN, U_ZEILE_FEHLT);
        }
        int von = starts[besteZeile];
        int bis = besteZeile + 1 < starts.length ? starts[besteZeile + 1] : ocr.length();
        for (Finding f : funde) {
            if (f.type().name().equals(m.typ()) && f.start() < bis && f.end() > von) {
                return new Urteil(Ausgang.TEILWEISE, U_ABWEICHEND);
            }
        }
        return new Urteil(Ausgang.NICHT_GEFUNDEN, U_ZEICHEN);
    }

    // ------------------------------------------------------------------------------------------ Fehlalarm

    /** Die feste Ursache eines Fundes im Fehlalarmkorpus (der Soll-Text hat keinen Fund). */
    static String ursacheFehlalarm(String ocr, Finding f) {
        return kontextVorZeile(ocr, f.start()) ? "KV-Kontext ueber Zeilenumbruch" : "Fehler der Texterkennung";
    }

    /** Wie oft {@code begriff} im Text steht (nicht ueberlappend). */
    static int vorkommen(String text, String begriff) {
        int n = 0;
        for (int i = text.indexOf(begriff); i >= 0; i = text.indexOf(begriff, i + begriff.length())) {
            n++;
        }
        return n;
    }

    /** Wie oft {@code begriff} im Text steht, ohne dass ein Fund die Stelle beruehrt (steht stehen). */
    static int vorkommenOhneFund(String text, String begriff, List<Finding> funde) {
        int n = 0;
        for (int i = text.indexOf(begriff); i >= 0; i = text.indexOf(begriff, i + begriff.length())) {
            if (!fundInZeile(funde, i, i + begriff.length())) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------------------------------ Tabelle

    /**
     * Ob eine Zeile der Ticket-Ansicht (Beschriftung, Wert) im erkannten Text in <em>einer</em> Zeile steht, die
     * Beschriftung zuerst (AK-18); streng: beide Zeichenfolgen genau.
     */
    static boolean tabellenzeileStreng(String beschriftung, String wert, String ocr) {
        for (String z : zeilen(ocr)) {
            String s = eng(z);
            int b = s.indexOf(beschriftung);
            if (b >= 0 && s.indexOf(wert, b + beschriftung.length()) >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Wie {@link #tabellenzeileStreng}, aber eine Zeile gilt, wenn sie der Soll-Zeile zu 80 Prozent gleicht. */
    static boolean tabellenzeileTolerant(String beschriftung, String wert, String ocr) {
        String soll = beschriftung + " " + wert;
        for (String z : zeilen(ocr)) {
            if (aehnlichkeit(soll, eng(z)) >= TABELLE_TOLERANT_AB) {
                return true;
            }
        }
        return false;
    }

    // --------------------------------------------------------------------------------------------- Ticket

    /** Urteil zu einem Pflichtwert des Referenz-Tickets (AK-73). */
    enum PflichtAusgang {
        /** Gelesen und von einem Fund vollstaendig bedeckt. */
        ERSETZT,
        /** Falsch gelesen, die falsch gelesene Stelle ist aber von einem Fund bedeckt. */
        ERSETZT_FALSCH_GELESEN,
        /** Gelesen, aber der Scan ersetzt ihn nicht. */
        GELESEN_NICHT_ERSETZT,
        /** Falsch gelesen, und die Stelle ist nicht bedeckt. */
        FALSCH_GELESEN,
        /** Nicht gelesen. */
        NICHT_GELESEN
    }

    /**
     * Urteil zu einem Pflichtwert und die Ursache: "-" bei {@link PflichtAusgang#ERSETZT}, sonst "nicht gelesen",
     * "falsch gelesen", "Kontextwort getrennt" oder "Erkenner".
     */
    record PflichtUrteil(PflichtAusgang ausgang, String ursache) { }

    /**
     * Wertet einen Pflichtwert des Tickets am erkannten Text aus. {@code soll} ist der Text des Tickets: Steht der Wert
     * gelesen im Text, aber ohne Fund, entscheidet der Vergleich seiner Zeile mit der Soll-Zeile ueber die Ursache.
     */
    static PflichtUrteil pflicht(String wert, String soll, String ocr, List<Finding> funde) {
        int s = ocr.indexOf(wert);
        if (s >= 0) {
            int e = s + wert.length();
            boolean bedeckt = false;
            for (Finding f : funde) {
                if (f.start() <= s && f.end() >= e) {
                    bedeckt = true;
                }
            }
            if (bedeckt) {
                return new PflichtUrteil(PflichtAusgang.ERSETZT, "-");
            }
            int[] starts = zeilenStart(ocr);
            int zeile = zeileVon(starts, s);
            boolean zeilenanfang = s == starts[zeile];
            int sp = soll.indexOf(wert);
            String sollZeile = sp < 0 ? "" : eng(zeile(soll, zeilenStart(soll), zeileVon(zeilenStart(soll), sp)));
            String ursache = zeilenanfang && sp > 0 && !sollZeile.startsWith(wert) ? "Kontextwort getrennt"
                    : eng(zeile(ocr, starts, zeile)).equals(sollZeile) ? "Erkenner" : "Umgebung falsch gelesen";
            return new PflichtUrteil(PflichtAusgang.GELESEN_NICHT_ERSETZT, ursache);
        }
        int[] t = bestesTeilstueck(wert, ocr);
        int grenze = Math.max(1, (int) Math.round(wert.length() * FALSCH_GELESEN_BIS));
        if (t[0] > grenze) {
            return new PflichtUrteil(PflichtAusgang.NICHT_GELESEN, "nicht gelesen");
        }
        int ende = t[1];
        int anfang = Math.max(0, ende - wert.length());
        Set<Finding> bedeckend = new HashSet<>();
        for (Finding f : funde) {
            if (f.start() < ende && f.end() > anfang) {
                bedeckend.add(f);
            }
        }
        return new PflichtUrteil(bedeckend.isEmpty() ? PflichtAusgang.FALSCH_GELESEN
                : PflichtAusgang.ERSETZT_FALSCH_GELESEN, "falsch gelesen");
    }

    /**
     * Funde im erkannten Text, deren Wert kein Pflichtwert ist (AK-73: "alles, was stehen bleibt, bleibt stehen").
     *
     * @param alle alle zusaetzlichen Funde
     * @param aehnlich davon die, deren Wert einem Pflichtwert zu mindestens {@link #FUND_AEHNLICH_AB} gleicht (ein
     *        falsch gelesener Pflichtwert, der trotzdem gefunden wurde)
     * @param kvKontext von allen zusaetzlichen Funden die in einer Zeile nach einem Kontextwort am Zeilenende (N-28)
     */
    record Zusaetzliche(int alle, int aehnlich, int kvKontext) { }

    /** Zaehlt die zusaetzlichen Funde; alle zaehlen, die aehnlichen werden getrennt ausgewiesen. */
    static Zusaetzliche zusaetzliche(Set<String> pflicht, String ocr, List<Finding> funde) {
        int alle = 0;
        int aehnlich = 0;
        int kv = 0;
        for (Finding x : funde) {
            if (pflicht.contains(x.originalValue())) {
                continue;
            }
            alle++;
            kv += kontextVorZeile(ocr, x.start()) ? 1 : 0;
            for (String p : pflicht) {
                if (aehnlichkeit(p, x.originalValue()) >= FUND_AEHNLICH_AB) {
                    aehnlich++;
                    break;
                }
            }
        }
        return new Zusaetzliche(alle, aehnlich, kv);
    }
}
