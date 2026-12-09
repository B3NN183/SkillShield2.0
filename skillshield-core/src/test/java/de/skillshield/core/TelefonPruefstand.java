package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gemeinsame Hilfen des Pruefstands des Features telefonnummern-erkennung (Plan Kapitel 7.3, T-2): Korpusleser,
 * Scanfunktion, Freischaltung der Kategorien, Zaehlung der Funde dieses Features, Siegel und eine unabhaengige
 * Referenzlesung der Regeln D-4 bis D-8 (Plan 1.3 bis 1.8).
 *
 * <p>Alle Pruefstandtests laufen gegen eine Scanfunktion {@code Function<String, List<Finding>>}. Stand T-4: Der
 * Erkenner kennt alle drei Regeln; {@link #AKTIVE_KATEGORIEN} enthaelt alle drei Kategorien, die Treffer-Pruefungen
 * gegen {@code standard()} verlangen alle Faelle (in T-3 nur {@code LANDESVORWAHL}, in T-2 keine). Die Gegenproben
 * (kuenstliche Funktionen, die Referenzlesung als Attrappe) laufen unabhaengig davon immer. Freigeschaltet wurde je
 * Task: {@code LANDESVORWAHL} (T-3), {@code KONTEXT} und {@code DURCHWAHL} (T-4).
 *
 * <p>Ein "Fund dieses Features" im Sinne der Pruefungen: ein Fund vom Typ {@code TELEFON} oder mit einer der drei
 * Quellen aus {@link TelefonStand#QUELLEN}. Meldungen nennen nur Kategorie, Index und Zahlen, nie einen Text.
 *
 * <p><b>Referenzlesung ({@link #referenz(String)}).</b> Sie ist bewusst einfach und unabhaengig vom Produkt (das es
 * noch nicht gibt): ein Durchlauf ueber den Text, an jedem Wortanfang der Abgleich der geschlossenen Kontextwortliste
 * (laengster Eintrag, Wortende), dahinter die Luecke (Leerzeichen, Tabulator, hoechstens ein {@code :} oder
 * {@code =}; bei D-5 ein einzelner {@code -} vor der ersten Ziffer), dann die Kette nach Plan 1.4 (Gruppen,
 * Trenner bis drei Zeichen, Einzelziffer nur hinter {@code -} oder {@code /} in der Trennerfolge (Ausnahme: die
 * erste Gruppe direkt hinter einer Landesvorwahl, Planaenderung der Hauptsitzung zu P-2), {@code (0)} hinter
 * der Landesvorwahl, Vorwahl in Klammern, Ende, Datumsform in den ersten drei Gruppen) und die Ziffernzahl; ohne
 * Kontextwort der Ausloeser {@code +49} oder {@code 0049} (Plan 1.5). Sie dient (1) als Attrappe eines Erkenners, die
 * alle Pruefstandtests bestehen muss, (2) dazu, die Korpora und Generatoren gegen den Plan zu pruefen, bevor es einen
 * Erkenner gibt, und (3) zur Herleitung der Formeln der Grenzlast-Eingaben. Sie ist kein Teil des Produkts.
 *
 * <p>Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3): die Pruefmethoden, die Kategorieliste, das Siegelverfahren.
 * Erlaubt bleibt nur das Freischalten von Kategorien und das Eintragen von Istwerten.
 */
final class TelefonPruefstand {

    /** Verzeichnis der Korpusdateien im Kern-Testbaum. */
    static final String KORPUS_PFAD = "/de/skillshield/core/telefon/";

    static final String KONTEXT = "KONTEXT";
    static final String DURCHWAHL = "DURCHWAHL";
    static final String LANDESVORWAHL = "LANDESVORWAHL";

    /** Die drei Kategorien des Positivkorpus, in der Reihenfolge von D-4, D-5, D-6. */
    static final List<String> KATEGORIEN = List.of(KONTEXT, DURCHWAHL, LANDESVORWAHL);

    /**
     * Die freigeschalteten Kategorien (Plan 7.3: T-3 {@code LANDESVORWAHL}, T-4 {@code KONTEXT} und
     * {@code DURCHWAHL}). Eine Kategorie darf hier erst stehen, wenn der Task abgenommen ist, der ihren Erkenner
     * liefert. Stand T-2: keine, es gibt noch keinen Telefon-Erkenner. Stand T-3: genau {@code LANDESVORWAHL}
     * (Freischaltung durch telefonnummern-erkennung T-3, Auflage der Hauptsitzung). Stand T-4: alle drei Kategorien
     * ({@code KONTEXT} und {@code DURCHWAHL} freigeschaltet durch telefonnummern-erkennung T-4).
     */
    static final Set<String> AKTIVE_KATEGORIEN = Set.of(KONTEXT, DURCHWAHL, LANDESVORWAHL);

    /** Die neun Kategorien (a) bis (i) des Negativkorpus (Anforderung AK-23). */
    static final List<String> NEGATIV_KATEGORIEN = List.of("KENNUNGEN", "VERSIONEN", "DATUM_UHRZEIT", "NETZWERK",
            "KV_FINANZ", "FEHLERCODES", "FAST_TREFFER", "NATIONAL", "PLUS_ZAHLEN");

    static final FindingType TELEFON = new FindingType("TELEFON");

    static final String Q_KONTEXT = "telefon-kontext";
    static final String Q_DURCHWAHL = "telefon-durchwahl";
    static final String Q_LANDESVORWAHL = "telefon-landesvorwahl";
    static final double K_SICHER = 0.90;
    static final double K_WAHRSCHEINLICH = 0.85;

    /**
     * Die geschlossene Liste D-4 (27 Eintraege der Anforderung) mit den beiden Stichwoertern des Nachtrags zu T-1
     * ({@code fax-nr.}, {@code mobil-nr.}), kleingeschrieben.
     */
    static final List<String> KONTEXT_D4 = List.of("tel", "tel.", "tel.-nr.", "tel.nr.", "tel./fax", "tel/fax",
            "telefon", "telefonnummer", "telefonnr.", "rufnummer", "rufnr.", "fax", "telefax", "faxnummer", "faxnr.",
            "mobil", "mobilnummer", "mobilnr.", "mobiltelefon", "handy", "handynummer", "r" + (char) 0xFC + "ckruf",
            "r" + (char) 0xFC + "ckrufnummer", "r" + (char) 0xFC + "ckruf unter", "erreichbar unter", "phone",
            "mobile", "fax-nr.", "mobil-nr.");

    /** Die geschlossene Liste D-5, kleingeschrieben. */
    static final List<String> KONTEXT_D5 = List.of("durchwahl", "durchwahl-nr.", "nebenstelle");

    private TelefonPruefstand() {
    }

    /** Die Scanfunktion des echten Scanners (ab T-3 mit dem Telefon-Erkenner). */
    static Function<String, List<Finding>> standard() {
        return TextScanner.standard()::scan;
    }

    /** Die Referenzlesung als Scanfunktion (Attrappe eines Erkenners, die alles richtig macht). */
    static Function<String, List<Finding>> orakel() {
        return TelefonPruefstand::referenz;
    }

    // ------------------------------------------------------------------ Korpusleser

    /** Der Inhalt einer Korpusdatei (strenges UTF-8 ohne BOM, LF-normalisiert). */
    static String korpusText(String dateiname) {
        byte[] bytes;
        try (InputStream in = TelefonPruefstand.class.getResourceAsStream(KORPUS_PFAD + dateiname)) {
            if (in == null) {
                throw new IllegalStateException("Korpusdatei fehlt: " + dateiname);
            }
            bytes = in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Korpusdatei nicht lesbar: " + dateiname);
        }
        return SynthetischeGeheimnisse.dekodiere(bytes, dateiname);
    }

    /** Die Saetze des Negativkorpus je Kategorie in Dateireihenfolge ({@code \n} und {@code \t} aufgeloest). */
    static Map<String, List<String>> negativkorpus() {
        Map<String, List<String>> kategorien = new LinkedHashMap<>();
        String aktuell = null;
        String kopf = "# Kategorie: ";
        for (String zeile : korpusText("negativkorpus.txt").split("\n", -1)) {
            if (zeile.isEmpty()) {
                continue;
            }
            if (zeile.charAt(0) == '#') {
                if (zeile.startsWith(kopf)) {
                    aktuell = zeile.substring(kopf.length());
                    kategorien.put(aktuell, new ArrayList<>());
                }
                continue;
            }
            if (aktuell == null) {
                throw new IllegalStateException("Satz vor der ersten Kategoriezeile");
            }
            kategorien.get(aktuell).add(zeile.replace("\\n", "\n").replace("\\t", "\t"));
        }
        return kategorien;
    }

    /** Alle Saetze des Negativkorpus in Dateireihenfolge. */
    static List<String> negativSaetze() {
        List<String> alle = new ArrayList<>();
        negativkorpus().values().forEach(alle::addAll);
        return alle;
    }

    // ------------------------------------------------------------------ Funde dieses Features

    /** {@code true}, wenn der Fund vom Typ TELEFON ist oder eine der drei Quellen dieses Features hat. */
    static boolean istTelefonFund(Finding fund) {
        return fund.type().name().equals("TELEFON") || TelefonStand.istTelefonFund(fund);
    }

    /** Die Funde dieses Features in einer Fundliste (Reihenfolge unveraendert). */
    static List<Finding> telefonFunde(List<Finding> funde) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : funde) {
            if (istTelefonFund(f)) {
                liste.add(f);
            }
        }
        return liste;
    }

    /** Die Indizes der Texte, in denen die Scanfunktion einen Fund dieses Features liefert (Negativpruefung). */
    static List<Integer> treffer(Function<String, List<Finding>> scan, List<String> texte) {
        List<Integer> indizes = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            if (!telefonFunde(scan.apply(texte.get(i))).isEmpty()) {
                indizes.add(i);
            }
        }
        return indizes;
    }

    // ------------------------------------------------------------------ Zeichenklassen der Referenzlesung

    /** Wortzeichen (Plan 1.8): Buchstabe, Ziffer, kombinierendes Zeichen oder Unterstrich. */
    static boolean wortzeichen(int cp) {
        if (Character.isLetterOrDigit(cp) || cp == '_') {
            return true;
        }
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    private static boolean ziffer(char c) {
        return c >= '0' && c <= '9';
    }

    /** Leerzeichen (P-7): U+0020, U+00A0, U+2007, U+202F. */
    static boolean leerzeichen(char c) {
        return c == ' ' || c == (char) 0xA0 || c == (char) 0x2007 || c == (char) 0x202F;
    }

    private static boolean trennerzeichen(char c) {
        return leerzeichen(c) || c == '-' || c == '/';
    }

    private static char falten(char c) {
        if (c >= 'A' && c <= 'Z') {
            return (char) (c + 32);
        }
        return c == (char) 0xDC ? (char) 0xFC : c;
    }

    // ------------------------------------------------------------------ Kontextwoerter

    /** Ein gefundenes Kontextwort: Laenge im Text und Zugehoerigkeit zur Liste D-5. */
    record Kontext(int laenge, boolean durchwahl) {
    }

    private static int passt(String t, int pos, String eintrag) {
        int i = pos;
        for (int k = 0; k < eintrag.length(); k++) {
            char e = eintrag.charAt(k);
            if (e == ' ') {
                int s = i;
                while (i < t.length() && (leerzeichen(t.charAt(i)) || t.charAt(i) == '\t')) {
                    i++;
                }
                if (i == s) {
                    return -1;
                }
            } else {
                if (i >= t.length() || falten(t.charAt(i)) != e) {
                    return -1;
                }
                i++;
            }
        }
        if (i < t.length() && wortzeichen(t.codePointAt(i))) {
            return -1;
        }
        return i - pos;
    }

    /** Das laengste Kontextwort, das an {@code pos} beginnt und dessen Wortende stimmt; sonst {@code null}. */
    static Kontext kontextwortAn(String t, int pos) {
        int beste = 0;
        boolean durchwahl = false;
        for (String w : KONTEXT_D4) {
            int len = passt(t, pos, w);
            if (len > beste) {
                beste = len;
                durchwahl = false;
            }
        }
        for (String w : KONTEXT_D5) {
            int len = passt(t, pos, w);
            if (len > beste) {
                beste = len;
                durchwahl = true;
            }
        }
        return beste == 0 ? null : new Kontext(beste, durchwahl);
    }

    private static int hinterLuecke(String t, int pos, boolean durchwahl) {
        int n = t.length();
        int i = pos;
        boolean zeichen = false;
        while (i < n) {
            char c = t.charAt(i);
            if (leerzeichen(c) || c == '\t') {
                i++;
            } else if (!zeichen && (c == ':' || c == '=')) {
                zeichen = true;
                i++;
            } else {
                break;
            }
        }
        if (durchwahl && i + 1 < n && t.charAt(i) == '-' && ziffer(t.charAt(i + 1))) {
            i++;
        }
        return i;
    }

    // ------------------------------------------------------------------ Kette (Plan 1.4)

    /** {@code true}, wenn an {@code pos} eine Nummer beginnt: Ziffer, Plus mit Ziffer, Vorwahl in Klammern. */
    static boolean beginntNummer(String t, int pos) {
        int n = t.length();
        if (pos >= n) {
            return false;
        }
        char c = t.charAt(pos);
        if (ziffer(c)) {
            return true;
        }
        if (c == '+') {
            return pos + 1 < n && ziffer(t.charAt(pos + 1));
        }
        if (c == '(') {
            int q = pos + 1;
            while (q < n && ziffer(t.charAt(q))) {
                q++;
            }
            int laenge = q - pos - 1;
            return laenge >= 1 && laenge <= 6 && q < n && t.charAt(q) == ')';
        }
        return false;
    }

    /**
     * Eine gelesene Kette.
     *
     * @param start   erstes Zeichen (Ziffer, Plus oder oeffnende Klammer)
     * @param ende    Ende (hinter der letzten Ziffer oder der schliessenden Klammer)
     * @param ziffern Zahl der Ziffern ohne {@code (0)}
     * @param datum   die ersten drei Gruppen bilden eine plausible Datumsform (P-4)
     * @param endeOk  hinter der Kette steht kein Wortzeichen
     */
    record Kette(int start, int ende, int ziffern, boolean datum, boolean endeOk) {
    }

    private static boolean einzelTrenner(String s) {
        return s.equals("-") || s.equals("/");
    }

    private static boolean tagOk(String g) {
        int v = Integer.parseInt(g);
        return v >= 1 && v <= 31;
    }

    private static boolean monatOk(String g) {
        int v = Integer.parseInt(g);
        return v >= 1 && v <= 12;
    }

    /** Liest die laengste Kette ab {@code start} (dort muss {@link #beginntNummer} gelten). */
    static Kette lese(String t, int start) {
        int n = t.length();
        List<String> gruppen = new ArrayList<>();
        List<String> trenner = new ArrayList<>();
        char c0 = t.charAt(start);
        int pos;
        boolean landesform;
        if (c0 == '(') {
            int q = start + 1;
            while (q < n && ziffer(t.charAt(q))) {
                q++;
            }
            gruppen.add(t.substring(start + 1, q));
            pos = q + 1;
            landesform = false;
        } else {
            int p = c0 == '+' ? start + 1 : start;
            int q = p;
            while (q < n && ziffer(t.charAt(q))) {
                q++;
            }
            gruppen.add(t.substring(p, q));
            pos = q;
            landesform = c0 == '+' || gruppen.get(0).startsWith("00");
        }
        trenner.add("");
        int ende = pos;
        while (true) {
            if (gruppen.size() == 1 && landesform) {
                int naechste = nullInKlammern(t, pos);
                if (naechste > 0) {
                    int q = naechste;
                    while (q < n && ziffer(t.charAt(q))) {
                        q++;
                    }
                    gruppen.add(t.substring(naechste, q));
                    trenner.add("(0)");
                    pos = q;
                    ende = q;
                    continue;
                }
            }
            int e = pos;
            while (e < n && trennerzeichen(t.charAt(e))) {
                e++;
            }
            if (e - pos > 3 || e >= n || !ziffer(t.charAt(e))) {
                break;
            }
            int q = e;
            while (q < n && ziffer(t.charAt(q))) {
                q++;
            }
            String sep = t.substring(pos, e);
            // Planaenderung zu P-2 (Hauptsitzung, T-2): Die erste Gruppe direkt hinter einer Landesvorwahl ('+' oder
            // '00') zaehlt auch als Einzelziffer mit Leerzeichen davor (+43 1 ..., 0043 1 ...); nur diese Stelle.
            boolean hinterLandesvorwahl = gruppen.size() == 1 && landesform;
            if (q - e == 1 && !hinterLandesvorwahl && sep.indexOf('-') < 0 && sep.indexOf('/') < 0) {
                break;
            }
            gruppen.add(t.substring(e, q));
            trenner.add(sep);
            pos = q;
            ende = q;
        }
        int ziffern = 0;
        for (String g : gruppen) {
            ziffern += g.length();
        }
        boolean datum = false;
        if (gruppen.size() >= 3 && einzelTrenner(trenner.get(1)) && einzelTrenner(trenner.get(2))) {
            int a = gruppen.get(0).length();
            int b = gruppen.get(1).length();
            int c = gruppen.get(2).length();
            if (a == 2 && b == 2 && c == 4) {
                datum = tagOk(gruppen.get(0)) && monatOk(gruppen.get(1));
            } else if (a == 4 && b == 2 && c == 2) {
                datum = monatOk(gruppen.get(1)) && tagOk(gruppen.get(2));
            }
        }
        boolean endeOk = ende >= n || !wortzeichen(t.codePointAt(ende));
        return new Kette(start, ende, ziffern, datum, endeOk);
    }

    /** Position der ersten Ziffer hinter {@code (0)} (mit 0 bis 3 Leerzeichen davor und dahinter), sonst -1. */
    private static int nullInKlammern(String t, int pos) {
        int n = t.length();
        int a = pos;
        int k = 0;
        while (a < n && leerzeichen(t.charAt(a)) && k < 3) {
            a++;
            k++;
        }
        if (!t.startsWith("(0)", a)) {
            return -1;
        }
        int b = a + 3;
        k = 0;
        while (b < n && leerzeichen(t.charAt(b)) && k < 3) {
            b++;
            k++;
        }
        return b < n && ziffer(t.charAt(b)) ? b : -1;
    }

    // ------------------------------------------------------------------ Referenzlesung (Plan 1.7)

    private static boolean ausloeserGrenze(String t, int i) {
        if (i == 0) {
            return true;
        }
        int cp = t.codePointBefore(i);
        return !wortzeichen(cp) && "._-/\\@#".indexOf(cp) < 0;
    }

    private static boolean trennerHinter0049(String t, int pos) {
        return pos < t.length() && (trennerzeichen(t.charAt(pos)) || t.startsWith("(0)", pos));
    }

    private static Finding fund(String t, Kette r, double konfidenz, String quelle) {
        return new Finding(TELEFON, t.substring(r.start(), r.ende()), r.start(), r.ende(), konfidenz, quelle);
    }

    /**
     * Die Funde dieses Features nach Plan 1.3 bis 1.7, sortiert und ueberlappungsfrei. Quelle und Konfidenz nach D-9:
     * Kontextwort der Liste D-4 (auch mit {@code +49}) {@code telefon-kontext} 0,90; Liste D-5
     * {@code telefon-durchwahl} 0,85; {@code +49} oder {@code 0049} am Wortanfang {@code telefon-landesvorwahl}
     * 0,90.
     */
    static List<Finding> referenz(String t) {
        List<Finding> funde = new ArrayList<>();
        int n = t.length();
        int i = 0;
        while (i < n) {
            int cp = t.codePointAt(i);
            boolean wortanfang = i == 0 || !wortzeichen(t.codePointBefore(i));
            if (wortanfang) {
                Kontext k = kontextwortAn(t, i);
                if (k != null) {
                    int j = hinterLuecke(t, i + k.laenge(), k.durchwahl());
                    if (beginntNummer(t, j)) {
                        Kette r = lese(t, j);
                        int min = k.durchwahl() ? 3 : 6;
                        if (r.endeOk() && !r.datum() && r.ziffern() >= min && r.ziffern() <= 17) {
                            funde.add(k.durchwahl() ? fund(t, r, K_WAHRSCHEINLICH, Q_DURCHWAHL)
                                    : fund(t, r, K_SICHER, Q_KONTEXT));
                        }
                        i = r.ende();
                    } else {
                        i = j;
                    }
                    continue;
                }
            }
            // Geaendert durch die Hauptsitzung zu telefonnummern-erkennung T-3 (Aenderung von D-6): hinter 0049 ohne
            // Kontextwort muss ein Trenner der Nummer oder (0) stehen; +49 bleibt unveraendert. Die Kontextregel
            // oben ist davon nicht betroffen: mit Kontextwort bleibt auch 0049 ohne Trenner ein Fund.
            if ((t.startsWith("+49", i) || (t.startsWith("0049", i) && trennerHinter0049(t, i + 4)))
                    && ausloeserGrenze(t, i)) {
                Kette r = lese(t, i);
                int nach = r.ziffern() - (t.charAt(i) == '+' ? 2 : 4);
                if (r.endeOk() && !r.datum() && nach >= 5 && nach <= 13) {
                    funde.add(fund(t, r, K_SICHER, Q_LANDESVORWAHL));
                }
                i = r.ende();
                continue;
            }
            i += Character.charCount(cp);
        }
        return funde;
    }

    // ------------------------------------------------------------------ Naive Gegenproben

    private static final Pattern NAIV_ZIFFERN = Pattern.compile("[0-9][0-9 /-]{4,}[0-9]");
    private static final Pattern NAIV_KONTEXT = Pattern.compile("(?i)(?:tel|fax|mobil|telefon|handy)\\W*[0-9]+");

    /** Naive Regel: jede Folge aus sechs oder mehr Ziffern mit Trennern ist ein Fund (ohne Kontext, Grenzen). */
    static List<Finding> naivZiffern(String text) {
        List<Finding> funde = new ArrayList<>();
        Matcher m = NAIV_ZIFFERN.matcher(text);
        while (m.find()) {
            funde.add(new Finding(TELEFON, m.group(), m.start(), m.end(), 0.9, Q_KONTEXT));
        }
        return funde;
    }

    /** Naive Regel: jede Zahl hinter Tel, Fax, Mobil, Telefon, Handy ist ein Fund (ohne Ziffernzahl und Grenzen). */
    static List<Finding> naivKontext(String text) {
        List<Finding> funde = new ArrayList<>();
        Matcher m = NAIV_KONTEXT.matcher(text);
        while (m.find()) {
            funde.add(new Finding(TELEFON, m.group(), m.start(), m.end(), 0.9, Q_KONTEXT));
        }
        return funde;
    }

    // ------------------------------------------------------------------ Vergleiche ohne Textinhalt in Meldungen

    /** Prueft Gleichheit; die Meldung ist nur {@code meldung}, nie einer der Werte (Plan Kapitel 6). */
    static void gleich(Object erwartet, Object ist, String meldung) {
        assertTrue(erwartet.equals(ist), meldung);
    }

    // ------------------------------------------------------------------ Siegel

    /** SHA-256 des Textes (UTF-8), die ersten acht Hexziffern; das Siegel der eingefrorenen Pruefstaende. */
    static String siegel(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 4; i++) {
                sb.append(String.format("%02x", hash[i] & 0xFF));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    /** Siegel ueber die ersten {@code n} Texte (getrennt durch das Zeichen 1). */
    static String siegelUeberTexte(List<String> texte, int n) {
        return siegel(String.join(String.valueOf((char) 1), texte.subList(0, n)));
    }

    // ------------------------------------------------------------------ Laufzeit-Grenzfaelle (Negativ)

    private static final String N1 = SynthetischeTelefon.N1;
    private static final String EMOJI = new String(Character.toChars(0x1F600));
    private static final String UE = String.valueOf((char) 0xFC);

    /**
     * Saetze, die nur zur Laufzeit entstehen (Ziffernfolgen ab neun Stellen, Zeichen ausserhalb von ASCII), und in
     * denen trotzdem kein Fund dieses Features entstehen darf (Anforderung AK-5, AK-11, AK-12, AK-15, AK-33,
     * Plan 6.2, G-14). Stand der Liste ist eingefroren; die Zahl steht in {@code TelefonFehlalarmTest}.
     */
    static List<String> grenzfaelle() {
        List<String> liste = new ArrayList<>();
        // AK-5: 18 Ziffern hinter einem Kontextwort (ganze Folge kein Fund, kein Teilfund), ungetrennt und gruppiert
        liste.add("Tel. " + SynthetischeTelefon.ziffern(18));
        liste.add("Bitte Tel. " + SynthetischeTelefon.gruppiert(18, 4) + " nicht beachten.");
        liste.add("Mobil: " + SynthetischeTelefon.ziffern(19) + ".");
        liste.add("Durchwahl " + SynthetischeTelefon.ziffern(18));
        liste.add("Fax " + SynthetischeTelefon.gruppiert(21, 3));
        // AK-11: 14 Ziffern nach der Landesvorwahl (ganze Folge kein Fund)
        liste.add("Bitte " + SynthetischeTelefon.PLUS49 + " " + SynthetischeTelefon.ziffern(14) + " pruefen.");
        liste.add(SynthetischeTelefon.NULL49 + " " + SynthetischeTelefon.gruppiert(14, 3));
        liste.add("Tel. " + SynthetischeTelefon.PLUS49 + " " + SynthetischeTelefon.ziffern(17));
        // AK-12: Nummern anderer Laender ohne Kontextwort (G-4), je im Satz
        for (String nummer : SynthetischeTelefon.fremdeLaender()) {
            liste.add("Die Nummer " + nummer + " wurde notiert.");
        }
        // AK-15: ungetrennte Ziffernfolgen ohne Kontextwort und ohne +49 (G-1)
        liste.add("Die Zeichenfolge " + SynthetischeTelefon.ohneTrenner() + " steht im Log.");
        liste.add("Der Wert " + SynthetischeTelefon.ziffern(10) + " wurde berechnet.");
        liste.add("Die Summe " + SynthetischeTelefon.ziffern(12) + " ist zu gross.");
        liste.add(SynthetischeTelefon.ziffern(11));
        // Kontextwort ohne Luecke zur Nummer: kein Wortende, kein Fund
        liste.add("Tel." + SynthetischeTelefon.ziffern(10));
        liste.add("Telefon" + SynthetischeTelefon.ziffern(10));
        // AK-33: Nicht-ASCII-Ziffern (arabisch-indisch, volle Breite) sind kein Fund und kein Teilfund
        liste.add("Tel. " + ziffernAb(0x660, 10));
        liste.add("Tel. " + ziffernAb(0xFF10, 10));
        liste.add("Tel. " + ziffernAb(0xFF10, 4) + " " + ziffernAb(0xFF10, 6));
        liste.add("Tel. 0123" + ziffernAb(0x660, 6));
        liste.add("Tel. 0123 456" + ziffernAb(0xFF10, 3));
        liste.add("Bitte " + SynthetischeTelefon.PLUS49 + " " + ziffernAb(0xFF10, 8) + " pruefen.");
        // AK-33: Emoji zwischen Kontextwort und Nummer ist kein Lueckenzeichen
        liste.add("Tel. " + EMOJI + " " + N1);
        liste.add("Fax:" + EMOJI + N1);
        // G-16 (P-4): eine Nummer, die mit einer Datumsform beginnt, ist ganz kein Fund, auch mit Uhrzeit dahinter
        // (die Teile stehen getrennt: Datum und Uhrzeit sind keine Rufnummer)
        liste.add("R" + UE + "ckruf " + "2026-02-12" + " 10:30");
        liste.add("R" + UE + "ckruf " + "12-02-2026" + " 10:30:45");
        liste.add("Handy " + "2026/12/01" + " 08:15");
        liste.add("Mobile " + "12/02/2026" + " 14:45");
        liste.add("Telefax " + "12-02-2026" + " 08:15");
        liste.add("Durchwahl " + "2026-02-12" + " 10:30");
        // G-14: Kontextwort mit I mit Punkt (U+0130) und in zerlegter Schreibweise ist kein Treffer
        liste.add("MOB" + (char) 0x130 + "L " + N1);
        liste.add("R" + "u" + (char) 0x308 + "ckruf " + N1);
        liste.add("R" + "u" + (char) 0x308 + "ckruf unter " + N1);
        // G-15: Tabulator in der Nummer beendet sie; bleibt sie unter sechs Ziffern, ist es kein Fund
        liste.add("Tel. 0123\t" + SynthetischeTelefon.ziffern(6));
        liste.add("Tel. 012\t345\t6789");
        // Zwei Doppelpunkte in der Luecke und ein Zeilenumbruch hinter dem Doppelpunkt
        liste.add("Tel.:: " + N1);
        liste.add("Telefon: \n" + N1);
        liste.add("Fax\r\n" + SynthetischeTelefon.N2);
        liste.add("Mobil" + (char) 0x85 + N1);
        liste.add("Mobil" + (char) 0x2028 + N1);
        liste.add("R" + UE + "ckruf unter\n" + N1);
        // Ergaenzt durch die Hauptsitzung zu telefonnummern-erkennung T-3 (Aenderung von D-6): 0049 ohne Trenner und
        // ohne Kontextwort ist eine Ziffernfolge und kein Fund, mit 5, 9 und 10 Ziffern dahinter, allein, im Satz und
        // hinter einem KV-Wort (die Folgen entstehen zur Laufzeit, Ziffernketten ab neun Stellen)
        for (int n : new int[] {5, 9, 10}) {
            String folge = SynthetischeTelefon.NULL49 + SynthetischeTelefon.ziffern(n);
            liste.add(folge);
            liste.add("Die Kennung " + folge + " steht im Log.");
            for (String kv : List.of("LANR", "IK", "BSNR", "KVNR")) {
                liste.add(kv + " " + folge + " ist gesetzt");
            }
        }
        return List.copyOf(liste);
    }

    private static String ziffernAb(int ersteZiffer, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.appendCodePoint(ersteZiffer + (i % 10));
        }
        return sb.toString();
    }
}
