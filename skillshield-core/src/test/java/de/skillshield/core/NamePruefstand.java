package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.NamenWaechterTest.Art;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gemeinsame Hilfen des Pruefstands des Features personennamen-erkennung (Plan Kapitel 7.3, T-2): Korpusleser,
 * Scanfunktion, Status der Quellen, Zaehlung der Funde dieses Features, Siegel, Grenzfaelle und eine unabhaengige
 * Referenzlesung der Regeln D-4 bis D-10 (Plan 1.3 bis 1.7).
 *
 * <p>Alle Pruefstandtests laufen gegen eine Scanfunktion {@code Function<String, List<Finding>>}. Stand T-2: Der
 * Erkenner existiert noch nicht, {@link #QUELLEN_STATUS} hat fuer jede der fuenf Quellen den Status {@code AUS}.
 * Treffer-Pruefungen gegen {@code standard()} verlangen die Funde einer Quelle erst, wenn ihr Status {@code AKTIV}
 * ist; fuer eine {@code ENTFALLEN}e Quelle (Plan 6.6) wird an der markierten Stelle kein Fund dieser Quelle erwartet.
 * Die Negativ-Pruefungen gelten immer. Die Gegenproben (kuenstliche Funktionen, die Referenzlesung als Attrappe)
 * laufen unabhaengig vom Status. Ein "Fund dieses Features" ist ein Fund mit einer der fuenf Quellen aus
 * {@link NameStand#QUELLEN}; ein Profil-Fund vom Typ {@code NAME} zaehlt nicht (Plan 1.1). Meldungen nennen nur
 * Menge, Index, Kategorie und Zahlen, nie einen Text.
 *
 * <p><b>Referenzlesung ({@link #referenz(String)}).</b> Sie ist bewusst einfach und unabhaengig vom Produkt (das es
 * noch nicht gibt): ein Durchlauf von links nach rechts, an jedem Wortanfang der Abgleich der geschlossenen Listen
 * aus {@link NamenWaechterTest#AUSLOESER} (laengster Eintrag, Wortende), dahinter die Regel der Quelle (Luecke,
 * Titel, Rollenzeichen, Zeilenanfang, Signatur) und die Namensfolge nach Plan 1.4 mit der Ausnahmeliste D-9 Nr. 1
 * in der Fassung der Anforderung ({@link #AUSNAHMEN}). Die engere Form E-2 (Plan 6.6: ein zweites Namenswort auf
 * {@code ung}, {@code heit}, {@code keit}, {@code schaft}, {@code tion}, {@code taet} mit Umlaut, {@code nis} zaehlt
 * nicht) ist ein Schalter der Referenz; die Basislesung kennt sie nicht. Die Referenz dient (1) als Attrappe eines
 * Erkenners, die alle Pruefstandtests bestehen muss, (2) dazu, die Korpora und Generatoren gegen den Plan zu
 * pruefen, bevor es einen Erkenner gibt, und (3) zur Herleitung der Formeln der Grenzlast-Eingaben. Sie ist kein
 * Teil des Produkts und ersetzt weder die Referenzlesung des Waechters noch die Regel 5 des Differenztests.
 *
 * <p>Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3): die Pruefmethoden, die Kategorielisten, das Siegelverfahren,
 * die Referenzlesung. Erlaubt bleibt nur das Aendern des Status in {@link #QUELLEN_STATUS} und das Eintragen von
 * Istwerten.
 */
final class NamePruefstand {

    /** Verzeichnis der Korpusdateien im Kern-Testbaum. */
    static final String KORPUS_PFAD = "/de/skillshield/core/name/";

    /** Status einer Quelle im Pruefstand (Plan 6.6). */
    enum Status { AUS, AKTIV, ENTFALLEN }

    static final String Q_ANREDE = "name-anrede";
    static final String Q_ROLLE = "name-rolle";
    static final String Q_VON = "name-von";
    static final String Q_SIGNATUR = "name-signatur";
    static final String Q_GRUSS = "name-gruss";

    /** Die fuenf Quellen in der Reihenfolge von D-3. */
    static final List<String> QUELLEN = List.of(Q_ANREDE, Q_ROLLE, Q_VON, Q_SIGNATUR, Q_GRUSS);

    /**
     * Status der Quellen (Plan 6.6). Stand T-5: alle fuenf Quellen sind {@code AKTIV} ({@code name-von},
     * {@code name-signatur} und {@code name-gruss} seit T-5; Stand T-4: nur {@code name-anrede} und {@code name-rolle},
     * Stand T-2: alle {@code AUS}, es gab noch keinen Erkenner). Eine Quelle darf hier
     * erst {@code AKTIV} werden, wenn der Task abgenommen ist, der ihren Zweig liefert (T-3 {@code name-anrede},
     * T-4 {@code name-rolle}, T-5 die uebrigen); {@code ENTFALLEN} setzt nur die Hauptsitzung (D-19).
     */
    static final Map<String, Status> QUELLEN_STATUS = statusTabelle();

    private static Map<String, Status> statusTabelle() {
        Map<String, Status> m = new LinkedHashMap<>();
        m.put(Q_ANREDE, Status.AKTIV);
        m.put(Q_ROLLE, Status.AKTIV);
        m.put(Q_VON, Status.AKTIV);
        m.put(Q_SIGNATUR, Status.AKTIV);
        m.put(Q_GRUSS, Status.AKTIV);
        return java.util.Collections.unmodifiableMap(m);
    }

    static final double K_ANREDE = 0.90;
    static final double K_KOLLEGE = 0.85;
    static final double K_ROLLE = 0.85;
    static final double K_VON = 0.80;
    static final double K_SIGNATUR = 0.80;
    static final double K_GRUSS = 0.75;

    static final FindingType NAME = new FindingType("NAME");

    /** Die neun Kategorien (a) bis (i) des Negativkorpus (Anforderung AK-19). */
    static final List<String> NEGATIV_KATEGORIEN = List.of("AUSLOESER_FACHTEXT", "AUSNAHMELISTE", "KENNUNGEN",
            "ROLLENFORM", "GRUESSE_OHNE_NAME", "FLIESSTEXT", "FREISTEHEND", "RECHTSFORM", "DATUM_WOCHENTAG");

    /** Die fuenf Kategorien des Hold-out (Anforderung AK-20: a, c, d, f, i). */
    static final List<String> HOLDOUT_KATEGORIEN = List.of("AUSLOESER_FACHTEXT", "KENNUNGEN", "ROLLENFORM",
            "FLIESSTEXT", "DATUM_WOCHENTAG");

    private static final String UE = String.valueOf((char) 0xFC);
    private static final String AE = String.valueOf((char) 0xE4);
    private static final String OE = String.valueOf((char) 0xF6);
    private static final String SS = String.valueOf((char) 0xDF);

    /** Ersetzt {ue}, {ae}, {oe}, {ss} durch Umlaut und scharfes S (kein rohes Nicht-ASCII im Quelltext). */
    static String u(String s) {
        return s.replace("{ue}", UE).replace("{ae}", AE).replace("{oe}", OE).replace("{ss}", SS)
                .replace("{Ue}", String.valueOf((char) 0xDC)).replace("{Ae}", String.valueOf((char) 0xC4))
                .replace("{Oe}", String.valueOf((char) 0xD6));
    }

    // ------------------------------------------------------------------ Ausnahmeliste D-9 Nr. 1 (Anforderung)

    /**
     * Die Ausnahmeliste der Referenzlesung: alle Beispiele aus D-9 Nr. 1 der Anforderung (Gruppen a bis e), dazu die
     * Ergaenzungen nach Plan 1.5 (P-5: einwortige Ausloeserwoerter, Titel- und Firmenkuerzel, Mehrzahlformen,
     * Tageszeiten, {@code Web}). Gruppenname und Woerter (in der Schreibweise der Anforderung); Vergleich ohne
     * Gross-/Kleinschreibung. Kein Personenname. Hoechstens 200 Eintraege.
     */
    static final Map<String, List<String>> AUSNAHMEN_GRUPPEN = ausnahmen();

    /** Alle Eintraege der Ausnahmeliste der Referenz, ohne Doppelte, in Reihenfolge der Gruppen. */
    static final List<String> AUSNAHMEN = AUSNAHMEN_GRUPPEN.values().stream().flatMap(List::stream).distinct()
            .toList();

    private static final Set<String> AUSNAHMEN_GEFALTET = gefaltet(AUSNAHMEN);

    private static Map<String, List<String>> ausnahmen() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("a-anreden-rollen-gruppen", List.of("Herr", "Frau", "Doktor", "Professor", "Kollege", "Kollegin",
                "Kollegen", "Kolleginnen", "Kunde", "Kundin", "Chef", "Administrator", "Admin", "Benutzer",
                "Anwender", "Nutzer", "Mitarbeiter", "Techniker", "Entwickler", "Hersteller", "Dienstleister",
                "Lieferant", "Leiter", "Dritte", "Dritten", "Zusammen", "Alle", "Leute"));
        m.put("b-teams-stellen-firma", List.of("Team", "Support", "Helpdesk", "Servicedesk", "Service", "Abteilung",
                "Betrieb", u("Gesch{ae}ftsf{ue}hrung"), "Firma", "Dein", "Euer", "Ihr", u("Gr{ue}{ss}e"),
                u("Gru{ss}")));
        m.put("c-systeme-werkzeuge", List.of("System", "Monitoring", "Skript", "Script", "Job", "Batch", "Dienst",
                "Scheduler", "Hand", "Automatik", "Nagios", "Zabbix", "Icinga", "Prometheus", "Grafana", "Splunk"));
        m.put("d-stichwoerter-ticketwoerter", List.of("Tel", "Telefon", "Fax", "Mobil", "Handy", "Rufnummer",
                "Passwort", "Konto", "Rolle", "Gruppe", "Schema", "Tabelle", "Version", "Ticket", "Change",
                "Incident", "Server", "Drucker", "Rechner", "Laptop", "Zugang", "Zugriff", "Fehler", "Problem",
                u("St{oe}rung"), "Ausfall", "Export", "Import", "Update", "Anfrage"));
        m.put("e-wochentage-monate", List.of("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag",
                "Sonntag", "Januar", "Februar", u("M{ae}rz"), "April", "Mai", "Juni", "Juli", "August",
                "September", "Oktober", "November", "Dezember"));
        m.put("f-ausloeserwoerter-ohne-punkt", List.of("Melder", "Melderin", "Ansprechpartner", "Ansprechpartnerin",
                "Bearbeiter", "Bearbeiterin", "Anrufer", "Anruferin", "Ersteller", "Erstellerin", "Antragsteller",
                "Antragstellerin", "Auftraggeber", "Auftraggeberin", "Kontaktperson", "Reporter", "Requester",
                "Caller", "Assignee", "Herrn", "Hallo", "Hi", "Hey", "Moin", "Liebe", "Lieber", "Gruss", "LG", "VG",
                "MfG", "Regards"));
        m.put("g-titel-kuerzel-mehrzahl-tageszeiten", List.of("Dr", "Prof", "Hr", "Fr", "Fa", "Dipl", "Ing", "Med",
                "Kunden", "Kundinnen", "Mitarbeitende", "Morgen", "Vormittag", "Mittag", "Nachmittag", "Abend",
                "Nacht", "Web"));
        return java.util.Collections.unmodifiableMap(m);
    }

    private static char falte(char c) {
        if (c >= 'A' && c <= 'Z') {
            return (char) (c + 32);
        }
        if (c == (char) 0xC4 || c == (char) 0xD6 || c == (char) 0xDC) {
            return (char) (c + 32);
        }
        return c;
    }

    /** Zeichenweise gefaltet (ASCII und die drei Umlaute), kein Locale (Plan 1.8, P-3). */
    static String falte(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            sb.append(falte(s.charAt(i)));
        }
        return sb.toString();
    }

    private static Set<String> gefaltet(List<String> woerter) {
        Set<String> menge = new LinkedHashSet<>();
        for (String w : woerter) {
            menge.add(falte(w));
        }
        return java.util.Collections.unmodifiableSet(menge);
    }

    // ------------------------------------------------------------------ Scanfunktionen

    /** Die Scanfunktion des echten Scanners (ab T-3 mit dem Namen-Erkenner). */
    static Function<String, List<Finding>> standard() {
        return TextScanner.standard()::scan;
    }

    /** Die Referenzlesung als Scanfunktion (Attrappe eines Erkenners, die alles richtig macht). */
    static Function<String, List<Finding>> orakel() {
        return NamePruefstand::referenz;
    }

    // ------------------------------------------------------------------ Korpusleser

    /** Der Inhalt einer Korpusdatei (strenges UTF-8 ohne BOM, LF-normalisiert). */
    static String korpusText(String dateiname) {
        byte[] bytes;
        try (InputStream in = NamePruefstand.class.getResourceAsStream(KORPUS_PFAD + dateiname)) {
            if (in == null) {
                throw new IllegalStateException("Korpusdatei fehlt: " + dateiname);
            }
            bytes = in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Korpusdatei nicht lesbar: " + dateiname);
        }
        return SynthetischeGeheimnisse.dekodiere(bytes, dateiname);
    }

    /** Die Saetze einer Korpusdatei je Kategorie ({@code # Kategorie: ...}), {@code \n}/{@code \t} aufgeloest. */
    static Map<String, List<String>> kategorien(String dateiname) {
        Map<String, List<String>> kategorien = new LinkedHashMap<>();
        String aktuell = null;
        String kopf = "# Kategorie: ";
        for (String zeile : korpusText(dateiname).split("\n", -1)) {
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

    /** Die Saetze des Negativkorpus je Kategorie in Dateireihenfolge. */
    static Map<String, List<String>> negativkorpus() {
        return kategorien("negativkorpus.txt");
    }

    /** Alle Saetze des Negativkorpus in Dateireihenfolge. */
    static List<String> negativSaetze() {
        List<String> alle = new ArrayList<>();
        negativkorpus().values().forEach(alle::addAll);
        return alle;
    }

    /** Die Saetze des Hold-out je Kategorie in Dateireihenfolge. */
    static Map<String, List<String>> holdout() {
        return kategorien("holdout.txt");
    }

    /** Alle Saetze des Hold-out in Dateireihenfolge. */
    static List<String> holdoutSaetze() {
        List<String> alle = new ArrayList<>();
        holdout().values().forEach(alle::addAll);
        return alle;
    }

    /** Die Woerter der Wortliste (eine Zeile je Wort, {@code #}-Zeilen sind Kommentar) in Dateireihenfolge. */
    static List<String> wortliste() {
        List<String> woerter = new ArrayList<>();
        for (String zeile : korpusText("wortliste.txt").split("\n", -1)) {
            if (!zeile.isEmpty() && zeile.charAt(0) != '#') {
                woerter.add(zeile);
            }
        }
        return List.copyOf(woerter);
    }

    // ------------------------------------------------------------------ Ticket-Korpus

    /** Eine Markierung im Ticket: {@code {{N:quelle|Name}}} (Fund erwartet) oder {@code {{F|Name}}} (freistehend). */
    record Markierung(boolean frei, String quelle, int start, int ende) {
    }

    /**
     * Ein Ticket: {@code roh} mit Markierungen, {@code text} ohne (der Name steht an der Stelle der Markierung),
     * {@code einzeln} ist {@code true} fuer die einzeln geschriebenen Tickets. {@code toString} nennt nur die ID.
     */
    record Ticket(String id, boolean einzeln, String roh, String text, List<Markierung> markierungen) {

        @Override
        public String toString() {
            return "Ticket[" + id + "]";
        }
    }

    /** Liest {@code ticketkorpus.txt}: eine Zeile mit drei Gleichheitszeichen und der ID beginnt ein Ticket. */
    static List<Ticket> tickets() {
        List<Ticket> liste = new ArrayList<>();
        boolean einzeln = true;
        String id = null;
        StringBuilder roh = null;
        for (String zeile : korpusText("ticketkorpus.txt").split("\n", -1)) {
            if (zeile.startsWith("# Teil: ")) {
                if (id != null) {
                    liste.add(baueTicket(id, einzeln, roh.toString()));
                    id = null;
                }
                einzeln = zeile.equals("# Teil: EINZELN");
            } else if (zeile.startsWith("=== ")) {
                if (id != null) {
                    liste.add(baueTicket(id, einzeln, roh.toString()));
                }
                id = zeile.substring(4);
                roh = new StringBuilder();
            } else if (id != null) {
                roh.append(zeile.replace("\\t", "\t")).append('\n');
            }
        }
        if (id != null) {
            liste.add(baueTicket(id, einzeln, roh.toString()));
        }
        return List.copyOf(liste);
    }

    private static Ticket baueTicket(String id, boolean einzeln, String rohMitUmbruch) {
        String roh = rohMitUmbruch.stripTrailing();
        StringBuilder text = new StringBuilder();
        List<Markierung> marken = new ArrayList<>();
        int i = 0;
        while (i < roh.length()) {
            boolean frei = roh.startsWith("{{F|", i);
            if (frei || roh.startsWith("{{N:", i)) {
                int bar = roh.indexOf('|', i);
                int zu = roh.indexOf("}}", i);
                if (bar < 0 || zu < 0 || bar > zu) {
                    throw new IllegalStateException("Markierung kaputt, Ticket " + id);
                }
                String quelle = frei ? "" : roh.substring(i + 4, bar);
                String name = roh.substring(bar + 1, zu);
                marken.add(new Markierung(frei, quelle, text.length(), text.length() + name.length()));
                text.append(name);
                i = zu + 2;
            } else {
                text.append(roh.charAt(i));
                i++;
            }
        }
        return new Ticket(id, einzeln, roh, text.toString(), List.copyOf(marken));
    }

    // ------------------------------------------------------------------ Funde dieses Features

    /** {@code true}, wenn der Fund eine der fuenf Quellen dieses Features hat. */
    static boolean istNameFund(Finding fund) {
        return NameStand.istNameFund(fund);
    }

    /** Die Funde dieses Features in einer Fundliste (Reihenfolge unveraendert). */
    static List<Finding> nameFunde(List<Finding> funde) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : funde) {
            if (istNameFund(f)) {
                liste.add(f);
            }
        }
        return liste;
    }

    /** Die Indizes der Texte, in denen die Scanfunktion einen Fund dieses Features liefert (Negativpruefung). */
    static List<Integer> treffer(Function<String, List<Finding>> scan, List<String> texte) {
        List<Integer> indizes = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            if (!nameFunde(scan.apply(texte.get(i))).isEmpty()) {
                indizes.add(i);
            }
        }
        return indizes;
    }

    /** Die Konfidenz, die eine Quelle in der Referenz hat (die Anrede kennt zwei: 0,90 und 0,85 fuer Kollege). */
    static double konfidenz(String quelle, boolean kollege) {
        return switch (quelle) {
            case Q_ANREDE -> kollege ? K_KOLLEGE : K_ANREDE;
            case Q_ROLLE -> K_ROLLE;
            case Q_VON -> K_VON;
            case Q_SIGNATUR -> K_SIGNATUR;
            case Q_GRUSS -> K_GRUSS;
            default -> throw new IllegalArgumentException("Quelle unbekannt");
        };
    }

    // ------------------------------------------------------------------ Zeichenklassen der Referenzlesung

    /** Wortzeichen (Plan 1.8): Buchstabe, Ziffer, kombinierendes Zeichen oder Unterstrich. */
    static boolean wortzeichen(int cp) {
        if (Character.isLetterOrDigit(cp) || cp == '_') {
            return true;
        }
        return kombinierend(cp);
    }

    private static boolean kombinierend(int cp) {
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    private static boolean gross(int cp) {
        return Character.isUpperCase(cp) || Character.isTitleCase(cp);
    }

    /** Leerzeichen zwischen Ausloeser und Name (Plan 1.8): U+0020, U+00A0, U+202F. */
    private static boolean luecke(char c) {
        return c == ' ' || c == (char) 0xA0 || c == (char) 0x202F;
    }

    private static boolean umbruch(char c) {
        return c == '\n' || c == '\r' || c == (char) 0x85 || c == (char) 0x2028 || c == (char) 0x2029;
    }

    private static int lueckeEnde(String t, int p, boolean mitTab) {
        int i = p;
        while (i < t.length() && (luecke(t.charAt(i)) || (mitTab && t.charAt(i) == '\t'))) {
            i++;
        }
        return i;
    }

    // ------------------------------------------------------------------ Ausloeser (Plan 1.3)

    /** Ein gefundener Ausloeser: Art, Ende und ob es ein Kollege ist. */
    record Treffer(Art art, int ende, boolean kollege) {
    }

    // ACHTUNG Initialisierungsreihenfolge: ERSTES liest NamenWaechterTest.AUSLOESER, und NamenWaechterTest.ERLAUBT
    // liest NamePruefstand.AUSNAHMEN und die Wortliste. AUSNAHMEN_GRUPPEN, AUSNAHMEN und AUSNAHMEN_GEFALTET muessen
    // deshalb vor ERSTES stehen; die Reihenfolge der Felder darf nicht getauscht werden.
    private static final boolean[] ERSTES = ersteZeichen();

    private static boolean[] ersteZeichen() {
        boolean[] b = new boolean[128];
        for (List<String> liste : NamenWaechterTest.AUSLOESER.values()) {
            for (String s : liste) {
                char c = s.charAt(0);
                if (c < 128) {
                    b[c] = true;
                    b[Character.toUpperCase(c)] = true;
                }
            }
        }
        return b;
    }

    private static int passt(String t, int pos, String eintrag) {
        int i = pos;
        int n = t.length();
        for (int k = 0; k < eintrag.length(); k++) {
            char e = eintrag.charAt(k);
            if (e == ' ') {
                int s = i;
                while (i < n && t.charAt(i) == ' ') {
                    i++;
                }
                if (i == s) {
                    return 0;
                }
            } else {
                if (i >= n || falte(t.charAt(i)) != e) {
                    return 0;
                }
                i++;
            }
        }
        if (Character.isLetter(eintrag.charAt(eintrag.length() - 1)) && i < n && wortzeichen(t.codePointAt(i))) {
            return 0;
        }
        return i - pos;
    }

    private static boolean wortanfang(String t, int i) {
        if (i == 0) {
            return true;
        }
        int cp = t.codePointBefore(i);
        return !wortzeichen(cp) && "_-.@\\/".indexOf(cp) < 0;
    }

    private static boolean zeilenanfang(String t, int i) {
        int k = i - 1;
        // Nachtrag T-5 Nr. 5 d (ab T-6): Zitatzeichen > und das geschuetzte Leerzeichen zaehlen nicht gegen den Anfang
        while (k >= 0 && (t.charAt(k) == ' ' || t.charAt(k) == '\t' || t.charAt(k) == '>'
                || t.charAt(k) == (char) 0xA0)) {
            k--;
        }
        return k < 0 || umbruch(t.charAt(k));
    }

    /** Gegenderte Endungen hinter einem Rollenwort (Nachtrag T-4 Nr. 6 a, ab T-5). */
    private static final List<String> GENDER = List.of("/in", "*in", ":in", "_in", "(in)");

    /**
     * Laenge des Rollenworts samt gegenderter Endung ({@code Melder/in}), wenn danach hoechstens ein U+0020 und dann
     * {@code :} oder {@code =} folgt; sonst 0. Das Rollenwort selbst steht ohne Wortende-Pruefung (wegen {@code _in}).
     */
    private static int gegendert(String t, int pos, String eintrag) {
        int basis = 0;
        int i = pos;
        for (int k = 0; k < eintrag.length(); k++) {
            char e = eintrag.charAt(k);
            if (e == ' ') {
                int s = i;
                while (i < t.length() && t.charAt(i) == ' ') {
                    i++;
                }
                if (i == s) {
                    return 0;
                }
            } else {
                if (i >= t.length() || falte(t.charAt(i)) != e) {
                    return 0;
                }
                i++;
            }
        }
        basis = i - pos;
        for (String endung : GENDER) {
            int q = pos + basis;
            if (t.regionMatches(true, q, endung, 0, endung.length())) {
                int r = q + endung.length();
                if (r < t.length() && t.charAt(r) == ' ') {
                    r++;
                }
                if (r < t.length() && (t.charAt(r) == ':' || t.charAt(r) == '=')) {
                    return basis + endung.length();
                }
            }
        }
        return 0;
    }

    /** Der laengste Ausloeser an {@code pos}; Signatur und Gruss nur am Zeilenanfang; sonst {@code null}. */
    private static Treffer laengster(String t, int pos, boolean amZeilenanfang) {
        Art beste = null;
        int laenge = 0;
        boolean kollege = false;
        for (Map.Entry<Art, List<String>> e : NamenWaechterTest.AUSLOESER.entrySet()) {
            Art art = e.getKey();
            if ((art == Art.SIGNATUR || art == Art.GRUSS) && !amZeilenanfang) {
                continue;
            }
            for (String eintrag : e.getValue()) {
                int l = passt(t, pos, eintrag);
                if (art == Art.ROLLE) {
                    l = Math.max(l, gegendert(t, pos, eintrag));
                }
                if (l > laenge) {
                    laenge = l;
                    beste = art;
                    kollege = art == Art.KOLLEGE;
                }
            }
        }
        return beste == null ? null : new Treffer(beste, pos + laenge, kollege);
    }

    // ------------------------------------------------------------------ Namensfolge (Plan 1.4)

    /** Eine gelesene Folge: Bereich und Zahl der Woerter. */
    record Folge(int start, int ende, int woerter) {
    }

    private static final List<String> RECHTSFORMEN = List.of("GmbH", "AG", "KG", "mbH", "eG", "e. V.", "e.V.", "OHG",
            "UG", "Co.");

    private static final List<String> E2_ENDUNGEN = List.of("ung", "heit", "keit", "schaft", "tion",
            "t" + (char) 0xE4 + "t", "nis");

    private static boolean rechtsformAn(String t, int q) {
        for (String f : RECHTSFORMEN) {
            if (t.startsWith(f, q)) {
                int e = q + f.length();
                if (f.endsWith(".") || e >= t.length() || !wortzeichen(t.codePointAt(e))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean ausnahme(String wort) {
        if (AUSNAHMEN_GEFALTET.contains(falte(wort))) {
            return true;
        }
        if (wort.indexOf('-') >= 0) {
            for (String teil : wort.split("-")) {
                if (AUSNAHMEN_GEFALTET.contains(falte(teil))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Ende eines Namenswortes ab {@code p} oder -1 (Plan 1.4 Nr. 2 und 3, D-8). */
    static int leseWort(String t, int p) {
        int n = t.length();
        if (p >= n || !gross(t.codePointAt(p))) {
            return -1;
        }
        int i = p;
        int zeichen = 0;
        boolean teilStart = true;
        while (i < n) {
            int cp = t.codePointAt(i);
            if (Character.isLetter(cp)) {
                if (!teilStart && gross(cp)) {
                    return -1;
                }
                teilStart = false;
                i += Character.charCount(cp);
                zeichen++;
            } else if ((cp == '-' || cp == '\'' || cp == (char) 0x2019) && i > p && !teilStart
                    && i + 1 < n && Character.isLetter(t.codePointAt(i + 1))) {
                i++;
                zeichen++;
                teilStart = true;
            } else {
                break;
            }
            if (zeichen > 30) {
                return -1;
            }
        }
        if (zeichen < 2) {
            return -1;
        }
        if (i < n) {
            int cp = t.codePointAt(i);
            if (kombinierend(cp) || Character.isDigit(cp) || cp == '_' || cp == '@' || cp == '\\' || cp == '/') {
                return -1;
            }
            if ((cp == '.' || cp == '-') && i + 1 < n && Character.isLetterOrDigit(t.codePointAt(i + 1))) {
                return -1;
            }
        }
        return ausnahme(t.substring(p, i)) ? -1 : i;
    }

    private static boolean e2(String wort) {
        // Nachtrag T-3 Nr. 5 a: E-2 gilt nur fuer ein zweites Wort ab sechs Zeichen (Hornung bleibt stehen, Jung nicht)
        if (wort.length() < 6) {
            return false;
        }
        String klein = falte(wort);
        for (String e : E2_ENDUNGEN) {
            if (klein.endsWith(e)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Liest eine Namensfolge ab {@code pos} (erstes Zeichen hinter Luecke und Titeln); {@code null} = keine Folge.
     *
     * @param komma   Komma-Form erlaubt (nur hinter Rollenwort)
     * @param engere2 Form E-2 (Plan 6.6) anwenden
     */
    static Folge lese(String t, int pos, boolean komma, boolean engere2) {
        int n = t.length();
        int p = pos;
        boolean initiale = false;
        if (p + 2 < n && gross(t.codePointAt(p)) && Character.charCount(t.codePointAt(p)) == 1
                && t.charAt(p + 1) == '.' && t.charAt(p + 2) == ' ') {
            initiale = true;
            p += 3;
        }
        int e1 = leseWort(t, p);
        if (e1 < 0) {
            return null;
        }
        int ende = e1;
        int woerter = 1;
        if (e1 < n && t.charAt(e1) == ' ' && rechtsformAn(t, e1 + 1)) {
            return null;
        }
        if (e1 < n && t.charAt(e1) == ' ') {
            int q = e1 + 1;
            for (String partikel : SynthetischeNamen.PARTIKEL) {
                if (t.startsWith(partikel + " ", q)) {
                    q += partikel.length() + 1;
                    break;
                }
            }
            int e2 = leseWort(t, q);
            if (e2 >= 0 && !(engere2 && e2(t.substring(q, e2)))) {
                ende = e2;
                woerter = 2;
            }
        }
        if (komma && woerter == 1 && !initiale && ende < n && t.charAt(ende) == ',') {
            // Nachtrag T-4 Nr. 6 b (ab T-5): auch ohne Leerzeichen hinter dem Komma
            int e2 = leseWort(t, ende + 1 < n && t.charAt(ende + 1) == ' ' ? ende + 2 : ende + 1);
            if (e2 >= 0) {
                ende = e2;
                woerter = 2;
            }
        }
        if (ende < n && t.charAt(ende) == ' ' && rechtsformAn(t, ende + 1)) {
            return null;
        }
        return new Folge(pos, ende, woerter);
    }

    /** Doppelpartikel (Nachtrag T-4 Nr. 6 c, ab T-5): nur direkt hinter der Anrede (G-23: nicht zwischen Namen). */
    private static final List<String> DOPPEL_PARTIKEL = List.of("van der", "van den", "von der", "von dem",
            "van de");

    /** Partikel, die direkt hinter einer Anrede zum Namen gehoeren (Nachtrag T-3 Nr. 5 b; nicht der, den, vom ...). */
    private static final List<String> ANREDE_PARTIKEL = List.of("von", "van", "de", "ten", "ter");

    /** Wie {@link #lese}, aber ein Partikel direkt hinter der Anrede gehoert zum Namen (nicht hinter Kollege). */
    private static Folge leseHinterAnrede(String t, int pos, boolean engere2) {
        for (String doppel : DOPPEL_PARTIKEL) {
            if (t.startsWith(doppel + " ", pos)) {
                Folge name = lese(t, pos + doppel.length() + 1, false, engere2);
                return name == null ? null : new Folge(pos, name.ende(), name.woerter() + 1);
            }
        }
        for (String partikel : ANREDE_PARTIKEL) {
            if (t.startsWith(partikel + " ", pos)) {
                Folge name = lese(t, pos + partikel.length() + 1, false, engere2);
                return name == null ? null : new Folge(pos, name.ende(), name.woerter() + 1);
            }
        }
        return lese(t, pos, false, engere2);
    }

    private static int titelEnde(String t, int p) {
        boolean weiter = true;
        while (weiter) {
            weiter = false;
            for (String titel : NamenWaechterTest.TITEL) {
                if (t.regionMatches(true, p, titel, 0, titel.length())) {
                    int q = lueckeEnde(t, p + titel.length(), false);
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

    private static int naechsteZeile(String t, int umbruchPos) {
        int p = umbruchPos + (t.charAt(umbruchPos) == '\r' && umbruchPos + 1 < t.length()
                && t.charAt(umbruchPos + 1) == '\n' ? 2 : 1);
        return p;
    }

    // ------------------------------------------------------------------ Referenzlesung (Plan 1.6, 1.7)

    private static Finding fund(String t, Folge f, double konfidenz, String quelle) {
        return new Finding(NAME, t.substring(f.start(), f.ende()), f.start(), f.ende(), konfidenz, quelle);
    }

    /** Wie {@link #referenz(String, boolean)} ohne die engere Form E-2 (Basislesung). */
    static List<Finding> referenz(String t) {
        return referenz(t, false);
    }

    /**
     * Die Funde dieses Features nach Plan 1.3 bis 1.7, sortiert und ueberlappungsfrei. Quelle und Konfidenz nach D-3.
     *
     * @param engere2 {@code true}: ein zweites Namenswort mit den Endungen der Form E-2 zaehlt nicht
     */
    static List<Finding> referenz(String t, boolean engere2) {
        List<Finding> funde = new ArrayList<>();
        int n = t.length();
        int i = 0;
        while (i < n) {
            char c = t.charAt(i);
            if (c >= 128 || !ERSTES[c] || !wortanfang(t, i)) {
                i += Character.charCount(t.codePointAt(i));
                continue;
            }
            Treffer tr = laengster(t, i, zeilenanfang(t, i));
            if (tr == null) {
                i++;
                continue;
            }
            int[] weiter = {tr.ende()};
            Finding f = regel(t, tr, engere2, weiter);
            if (f != null) {
                funde.add(f);
            }
            i = Math.max(weiter[0], i + 1);
        }
        return funde;
    }

    /** Wendet die Regel der Art an; {@code weiter[0]} ist die Position, an der die Hauptschleife fortfaehrt. */
    private static Finding regel(String t, Treffer tr, boolean engere2, int[] weiter) {
        int n = t.length();
        int e = tr.ende();
        switch (tr.art()) {
            case ANREDE:
            case KOLLEGE: {
                int q = lueckeEnde(t, e, false);
                weiter[0] = q;
                if (q == e) {
                    return null;
                }
                int s = tr.art() == Art.ANREDE ? titelEnde(t, q) : q;
                weiter[0] = s;
                Folge f = tr.art() == Art.ANREDE ? leseHinterAnrede(t, s, engere2) : lese(t, s, false, engere2);
                if (f == null) {
                    return null;
                }
                weiter[0] = f.ende();
                return fund(t, f, tr.kollege() ? K_KOLLEGE : K_ANREDE, Q_ANREDE);
            }
            case ROLLE: {
                int q = e;
                if (q < n && t.charAt(q) == ' ') {
                    q++;
                }
                if (q >= n || (t.charAt(q) != ':' && t.charAt(q) != '=')) {
                    return null;
                }
                q = lueckeEnde(t, q + 1, true);
                weiter[0] = q;
                Folge f = lese(t, q, true, engere2);
                if (f == null) {
                    return null;
                }
                weiter[0] = f.ende();
                return fund(t, f, K_ROLLE, Q_ROLLE);
            }
            case VON: {
                // Nachtrag T-5 Nr. 5 a (ab T-6): hoechstens ein U+0020, dann ein Doppelpunkt, Leerzeichen und Tab (auch
                // keine) und die Folge (wie bei einem Rollenwort)
                int d = e < n && t.charAt(e) == ' ' ? e + 1 : e;
                boolean doppelpunkt = d < n && t.charAt(d) == ':';
                int q = doppelpunkt ? lueckeEnde(t, d + 1, true) : lueckeEnde(t, e, false);
                weiter[0] = q;
                if (!doppelpunkt && q == e) {
                    return null;
                }
                Folge f = lese(t, q, false, engere2);
                if (f == null) {
                    return null;
                }
                weiter[0] = f.ende();
                return fund(t, f, K_VON, Q_VON);
            }
            case GRUSS: {
                int q = lueckeEnde(t, e, false);
                weiter[0] = q;
                if (q == e) {
                    return null;
                }
                Folge f = lese(t, q, false, engere2);
                if (f == null) {
                    return null;
                }
                if (f.ende() < n && (t.charAt(f.ende()) == ',' || t.charAt(f.ende()) == '!')) {
                    weiter[0] = f.ende();
                    return fund(t, f, K_GRUSS, Q_GRUSS);
                }
                return null;
            }
            default:
                return signatur(t, e, engere2, weiter);
        }
    }

    private static boolean zeilenEndeHinter(String t, int p) {
        int r = lueckeEnde(t, p, true);
        return r >= t.length() || umbruch(t.charAt(r));
    }

    /** Namenszeile oder Rest der Formelzeile: Folge, optional {@code ,} oder {@code .}, dann nur Leerraum bis Ende. */
    private static Finding folgeBisZeilenende(String t, int s, boolean engere2) {
        Folge f = lese(t, s, false, engere2);
        if (f == null) {
            return null;
        }
        int e = f.ende();
        if (e < t.length() && (t.charAt(e) == ',' || t.charAt(e) == '.')) {
            e++;
        }
        return zeilenEndeHinter(t, e) ? fund(t, f, K_SIGNATUR, Q_SIGNATUR) : null;
    }

    private static Finding signatur(String t, int ende, boolean engere2, int[] weiter) {
        int n = t.length();
        int p = ende;
        if (p < n && t.charAt(p) == ',') {
            p++;
        }
        int g = lueckeEnde(t, p, true);
        weiter[0] = g;
        if (g < n && !umbruch(t.charAt(g))) {
            int gap = lueckeEnde(t, p, false);
            if (gap == p) {
                return null;
            }
            Finding f = folgeBisZeilenende(t, gap, engere2);
            if (f != null) {
                weiter[0] = f.end();
            }
            return f;
        }
        if (g >= n) {
            return null;
        }
        int z = naechsteZeile(t, g);
        int a = lueckeEnde(t, z, true);
        if (a < n && umbruch(t.charAt(a))) {
            z = naechsteZeile(t, a);
            a = lueckeEnde(t, z, true);
        }
        if (a >= n || umbruch(t.charAt(a))) {
            return null;
        }
        Finding f = folgeBisZeilenende(t, a, engere2);
        if (f != null) {
            weiter[0] = f.end();
        }
        return f;
    }

    // ------------------------------------------------------------------ Naive Gegenproben

    private static final Pattern NAIV_AUSLOESER = Pattern.compile(
            "(?:Herr|Herrn|Frau|Hr\\.|Fr\\.|Dr\\.|Prof\\.|Kollege|Kollegin|Melder|Hallo)\\W+\\p{Lu}\\p{L}+");
    private static final Pattern NAIV_GROSS = Pattern.compile("\\b\\p{Lu}\\p{L}{3,}");

    /** Naive Regel: jedes grossgeschriebene Wort hinter einem Ausloeserwort ist ein Fund (ohne Grenzen, Ausnahmen). */
    static List<Finding> naivAusloeser(String text) {
        List<Finding> funde = new ArrayList<>();
        Matcher m = NAIV_AUSLOESER.matcher(text);
        while (m.find()) {
            funde.add(new Finding(NAME, m.group(), m.start(), m.end(), 0.9, Q_ANREDE));
        }
        return funde;
    }

    /** Naive Regel: jedes grossgeschriebene Wort mit mindestens vier Buchstaben ist ein Name. */
    static List<Finding> naivGross(String text) {
        List<Finding> funde = new ArrayList<>();
        Matcher m = NAIV_GROSS.matcher(text);
        while (m.find()) {
            funde.add(new Finding(NAME, m.group(), m.start(), m.end(), 0.9, Q_ANREDE));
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

    private static final String EMOJI = new String(Character.toChars(0x1F600));

    /**
     * Saetze, die nur zur Laufzeit entstehen (zerlegte Umlaute, Zeichen ausserhalb von ASCII, sehr lange Woerter) und
     * in denen trotzdem kein Fund dieses Features entstehen darf (Anforderung AK-3, AK-29, G-6, Plan 1.4 und 1.8).
     * Die Namen stammen aus {@link SynthetischeNamen}; zerlegt wird mit {@code Normalizer}, nie von Hand. Stand der
     * Liste ist eingefroren; die Zahl steht in {@code NameFehlalarmTest}.
     */
    static List<String> grenzfaelle() {
        List<String> liste = new ArrayList<>();
        String zerlegt = java.text.Normalizer.normalize(SynthetischeNamen.PRUEFSTEIN, java.text.Normalizer.Form.NFD);
        String name = SynthetischeNamen.BEISPIELMANN;
        // G-6: zerlegter Umlaut ist kein Namenswort, an jedem Ausloeser
        liste.add("Herr " + zerlegt);
        liste.add("Melder: " + zerlegt);
        liste.add("Das Ticket wurde gemeldet von " + zerlegt + ".");
        liste.add("Hallo " + zerlegt + ",");
        liste.add("Viele Gr" + UE + SS + "e\n" + zerlegt);
        // AK-29: I mit Punkt (U+0130) und scharfes S gross (U+1E9E) passen auf keinen Ausloeser
        liste.add("H" + (char) 0x130 + " " + SynthetischeNamen.ANNA + ",");
        liste.add("HERR".replace("E", String.valueOf((char) 0x118)) + " " + name);
        liste.add("Gr" + (char) 0x1E9E + "e\n" + name);
        // ein Namenswort mit 31 und mit 50 Zeichen ist kein Namenswort (D-8: hoechstens 30)
        String lang31 = "B" + "e".repeat(30);
        liste.add("Herr " + lang31);
        liste.add("Melder: " + "B" + "e".repeat(49) + " hat angerufen");
        liste.add("Hallo " + lang31 + ",");
        // Emoji und Sonderzeichen zwischen Ausloeser und Name: kein Lueckenzeichen
        liste.add("Herr " + EMOJI + " " + name);
        liste.add("Melder:" + EMOJI + name);
        liste.add("Frau" + EMOJI + name);
        // ein Zeilenumbruch beendet die Luecke: U+0085, U+2028, U+2029, CR, CR LF
        liste.add("Herr" + (char) 0x85 + name);
        liste.add("Herr" + (char) 0x2028 + name);
        liste.add("Herr" + (char) 0x2029 + name);
        liste.add("Herr\r" + name);
        liste.add("Melder:\r\n" + name);
        liste.add("gemeldet von\r\n" + name);
        // Tabulator hinter einer Anrede ist keine Luecke (nur hinter einem Rollenwort)
        liste.add("Herr\t" + name);
        liste.add("Frau\t" + SynthetischeNamen.ANNA);
        // ein Surrogatpaar (Ziffer ausserhalb der Grundebene) direkt hinter dem Wort: Kennung, kein Namenswort
        liste.add("Herr " + SynthetischeNamen.ANNA + new String(Character.toChars(0x1D7D8)));
        liste.add("Melder: " + name + new String(Character.toChars(0x1D7D8)));
        // Kombinierendes Zeichen hinter dem Wort und hinter dem Ausloeser
        liste.add("Herr " + name + (char) 0x301);
        liste.add("Herr" + (char) 0x301 + " " + name);
        // Formeln und Rollenwoerter am Textende mit nachgestelltem Zeilenumbruch (im Korpus kein Leerraum am Ende)
        liste.add("Mit freundlichen Gr" + UE + SS + "en\n");
        liste.add("Mit freundlichen Gr" + UE + SS + "en\n\n");
        liste.add("Ersteller:\n");
        liste.add("Melder: \r\n");
        // lange Ketten ohne gueltigen Namen (Grenzlast im Kleinen)
        liste.add("Herr ".repeat(50) + "der Ringe");
        liste.add("Melder: ".repeat(50));
        liste.add("Dr. ".repeat(50));
        liste.add("i. A. ".repeat(50) + "gilt");
        liste.add("Viele Gr" + UE + SS + "e\n".repeat(30));
        return List.copyOf(liste);
    }
}
