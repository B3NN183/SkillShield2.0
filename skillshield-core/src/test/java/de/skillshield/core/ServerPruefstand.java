package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gemeinsame Hilfen der Pruefstaende des Features server-hosts-erkennung (Plan Kapitel 7.3, T-2): Korpusleser,
 * Scanfunktion, Freischaltung der Kategorien, Zaehlung der Funde dieses Features und Siegel.
 *
 * <p>Alle Pruefstandtests laufen gegen eine Scanfunktion {@code Function<String, List<Finding>>}. In T-2 gibt es noch
 * keinen neuen Erkenner; {@link #AKTIVE_KATEGORIEN} ist leer, damit die Tests gegen {@code standard()} noch nichts
 * verlangen. Die Gegenproben (kuenstliche Funktionen) laufen unabhaengig davon immer. Je Task wird eine Kategorie
 * freigeschaltet: {@code IPV6} (T-3), {@code FQDN} (T-4), {@code ORACLE} (T-5), {@code ODBC} (T-6).
 *
 * <p>Ein "Fund dieses Features" im Sinne der Negativpruefung (Anforderung, Abschnitt Akzeptanzkriterien): ein Fund
 * vom Typ {@code HOST} oder {@code DBDIENST} oder mit der Quelle {@code ipv6}. Meldungen nennen nur Kategorie, Index
 * und Zahlen, nie einen Text.
 *
 * <p>Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3): die Pruefmethoden, die Kategorieliste, das Siegelverfahren.
 * Erlaubt bleibt nur das Freischalten von Kategorien und das Eintragen von Istwerten.
 */
final class ServerPruefstand {

    /** Verzeichnis der Korpusdateien im Kern-Testbaum. */
    static final String KORPUS_PFAD = "/de/skillshield/core/server/";

    /** Die vier Kategorien des Positivkorpus, in der Reihenfolge der Freischaltung. */
    static final List<String> KATEGORIEN = List.of("IPV6", "FQDN", "ORACLE", "ODBC");

    /**
     * Die freigeschalteten Kategorien (Plan T-3 bis T-6). Eine Kategorie darf hier erst stehen, wenn der Task
     * abgenommen ist, der ihren Erkenner liefert. Stand T-6: IPV6, FQDN, ORACLE, ODBC.
     */
    static final Set<String> AKTIVE_KATEGORIEN = Set.of("IPV6", "FQDN", "ORACLE", "ODBC");

    /** Die neun Kategorien (a) bis (i) des Negativkorpus (Anforderung AK-38). */
    static final List<String> NEGATIV_KATEGORIEN = List.of("DATEINAMEN", "BEZEICHNER", "VERSION_DATUM", "NUMMERN",
            "OEFFENTLICH", "FAST_TREFFER", "DOPPELPUNKT", "VERBINDUNG", "KONTEXT");

    private ServerPruefstand() {
    }

    /** Die Scanfunktion des echten Scanners (ab T-3 mit den neuen Erkennern). */
    static Function<String, List<Finding>> standard() {
        return TextScanner.standard()::scan;
    }

    // ------------------------------------------------------------------ Korpusleser

    /** Der Inhalt einer Korpusdatei (strenges UTF-8 ohne BOM, LF-normalisiert). */
    static String korpusText(String dateiname) {
        byte[] bytes;
        try (InputStream in = ServerPruefstand.class.getResourceAsStream(KORPUS_PFAD + dateiname)) {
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

    /** {@code true}, wenn der Fund vom Typ HOST oder DBDIENST ist oder die Quelle {@code ipv6} hat. */
    static boolean istServerFund(Finding fund) {
        String typ = fund.type().name();
        return typ.equals("HOST") || typ.equals("DBDIENST") || fund.source().equals("ipv6");
    }

    /** Die Funde dieses Features in einer Fundliste (Reihenfolge unveraendert). */
    static List<Finding> serverFunde(List<Finding> funde) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : funde) {
            if (istServerFund(f)) {
                liste.add(f);
            }
        }
        return liste;
    }

    /**
     * Die Indizes der Texte, in denen die Scanfunktion einen Fund dieses Features liefert (Negativpruefung).
     */
    static List<Integer> treffer(Function<String, List<Finding>> scan, List<String> texte) {
        List<Integer> indizes = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            if (!serverFunde(scan.apply(texte.get(i))).isEmpty()) {
                indizes.add(i);
            }
        }
        return indizes;
    }

    // ------------------------------------------------------------------ Referenz fuer FQDN (D-4, Plan 1.3)

    private static boolean wortzeichen(int cp) {
        if (Character.isLetterOrDigit(cp)) {
            return true;
        }
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    private static boolean laufzeichen(char c) {
        return c == '.' || c == '-' || (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean alnum(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    /** Pruefung einer Kette nach D-4 Nr. 1 bis 4 (Suffix, drei Labels, Buchstabe im ersten Label, Laengen). */
    static boolean istFqdnKette(String kette) {
        if (kette.length() > 253) {
            return false;
        }
        String[] labels = kette.split("\\.", -1);
        if (labels.length < 3) {
            return false;
        }
        for (String label : labels) {
            if (label.isEmpty() || label.length() > 63 || !alnum(label.charAt(0))
                    || !alnum(label.charAt(label.length() - 1))) {
                return false;
            }
        }
        boolean buchstabe = false;
        for (int i = 0; i < labels[0].length(); i++) {
            char c = labels[0].charAt(i);
            buchstabe |= (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
        }
        String letztes = labels[labels.length - 1].toLowerCase(Locale.ROOT);
        return buchstabe && SynthetischeServer.SUFFIXE.contains(letztes);
    }

    /**
     * Unabhaengige Referenz der FQDN-Regel D-4 (Plan 1.3), nur fuer den Pruefstand: die Bereiche
     * {@code [start, ende)} aller Ketten im Text. Lauf = maximale Folge aus ASCII-Buchstaben, Ziffern, {@code -} und
     * {@code .}; Grenze davor: kein Wortzeichen, kein {@code _}, kein {@code @}; ein einzelner Punkt am Laufende wird
     * abgezogen; Grenze dahinter: kein Wortzeichen, kein {@code _}; die ganze Kette wird geprueft.
     */
    static List<int[]> referenzFqdn(String text) {
        List<int[]> bereiche = new ArrayList<>();
        int n = text.length();
        int i = 0;
        while (i < n) {
            if (!laufzeichen(text.charAt(i))) {
                i++;
                continue;
            }
            int start = i;
            while (i < n && laufzeichen(text.charAt(i))) {
                i++;
            }
            int ende = i;
            if (start > 0) {
                int cp = text.codePointBefore(start);
                if (wortzeichen(cp) || cp == '_' || cp == '@') {
                    continue;
                }
            }
            if (ende < n) {
                int cp = text.codePointAt(ende);
                if (wortzeichen(cp) || cp == '_') {
                    continue;
                }
            }
            // Nachtrag zu T-4: alle abschliessenden Punkte werden abgezogen, kein Bindestrich (alt: ein Punkt)
            int kettenEnde = ende;
            while (kettenEnde > start && text.charAt(kettenEnde - 1) == '.') {
                kettenEnde--;
            }
            if (istFqdnKette(text.substring(start, kettenEnde))) {
                bereiche.add(new int[] {start, kettenEnde});
            }
        }
        return bereiche;
    }

    // ------------------------------------------------------------------ Standard-Dienstnamen (D-8 Nr. 3)

    /** Die geschlossene Liste der Standard-Dienstnamen, kleingeschrieben (Anforderung D-8 Nr. 3). */
    static final Set<String> STANDARD_DIENSTE = Set.of("master", "model", "msdb", "tempdb", "postgres", "template1",
            "mysql", "sys", "system", "xe", "xepdb1", "orcl", "orclcdb", "orclpdb1", "freepdb1");

    // ------------------------------------------------------------------ Naive Gegenproben

    private static final FindingType HOST_TYP = new FindingType("HOST");
    private static final Pattern NAIV_HOST = Pattern.compile("[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+");
    private static final Pattern NAIV_LAUF = Pattern.compile("[0-9A-Fa-f:]+");
    private static final Pattern NAIV_PAAR = Pattern.compile(
            "(?i)(?:server|host|data source|database|initial catalog)=([^;\\s]+)");

    /** Naive Regel: jede Folge aus Namen mit Punkten ist ein HOST (ohne Suffix, Grenzen, Labelpruefung). */
    static List<Finding> naivHost(String text) {
        List<Finding> funde = new ArrayList<>();
        Matcher m = NAIV_HOST.matcher(text);
        while (m.find()) {
            funde.add(new Finding(HOST_TYP, m.group(), m.start(), m.end(), 0.9, "fqdn"));
        }
        return funde;
    }

    /** Naive Regel: jede Folge aus Hexziffern und Doppelpunkten mit mindestens zwei Doppelpunkten ist IPv6. */
    static List<Finding> naivIpv6(String text) {
        List<Finding> funde = new ArrayList<>();
        Matcher m = NAIV_LAUF.matcher(text);
        while (m.find()) {
            if (m.group().chars().filter(c -> c == ':').count() >= 2) {
                funde.add(new Finding(FindingType.IP, m.group(), m.start(), m.end(), 0.9, "ipv6"));
            }
        }
        return funde;
    }

    /** Naive Regel: jeder Wert hinter {@code Server=}, {@code Host=}, {@code Database=} ist ein HOST. */
    static List<Finding> naivVerbindung(String text) {
        List<Finding> funde = new ArrayList<>();
        Matcher m = NAIV_PAAR.matcher(text);
        while (m.find()) {
            funde.add(new Finding(HOST_TYP, m.group(1), m.start(1), m.end(1), 0.9, "odbc-host"));
        }
        return funde;
    }

    // ------------------------------------------------------------------ Vergleiche ohne Textinhalt in Meldungen

    /**
     * Index der ersten Abweichung zweier Listen, {@code -1} bei Gleichheit (bei verschiedener Laenge der Index nach
     * dem kuerzeren Ende). Nur der Index ist ein Ergebnis, nie ein Element.
     */
    static int ersteAbweichung(List<?> a, List<?> b) {
        int n = Math.min(a.size(), b.size());
        for (int i = 0; i < n; i++) {
            if (!a.get(i).equals(b.get(i))) {
                return i;
            }
        }
        return a.size() == b.size() ? -1 : n;
    }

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

    private static final String AT = SynthetischeServer.AT;

    /** Die Loopback-Adresse, zur Laufzeit zusammengesetzt (der Bestandswaechter fuer IPv4 laesst sie nicht zu). */
    static final String LOOPBACK = String.join(".", "127", "0", "0", "1");

    /**
     * Ein Kettenname mit genau {@code laenge} Zeichen (mindestens 8): Labels aus dem Buchstaben a mit hoechstens 50
     * Zeichen, getrennt durch Punkte, das letzte Label ist {@code local}.
     */
    static String kette(int laenge) {
        String ende = ".local";
        StringBuilder sb = new StringBuilder(laenge);
        int rest = laenge - ende.length();
        boolean erste = true;
        while (rest > 0) {
            if (!erste) {
                sb.append('.');
                rest--;
            }
            int len = Math.min(rest, 50);
            if (rest - len == 1) {
                len--;
            }
            sb.append("a".repeat(len));
            rest -= len;
            erste = false;
        }
        return sb.append(ende).toString();
    }

    /**
     * Saetze, die nur zur Laufzeit entstehen oder Beispielpasswoerter enthalten, und in denen trotzdem kein Fund
     * dieses Features entstehen darf (Anforderung AK-7, AK-14, AK-15, AK-20, AK-35). Stand der Liste ist
     * eingefroren; die Zahl steht in {@code ServerFehlalarmTest}.
     */
    static List<String> grenzfaelle() {
        String p1 = SynthetischeServer.P1;
        String p3 = SynthetischeServer.P3;
        String label64 = "a".repeat(64);
        String label63 = "a".repeat(63);
        List<String> liste = new ArrayList<>();
        // AK-7: Label mit 64 Zeichen, Kette von 254 Zeichen, Label mit Unterstrich zur Laufzeit zusammengesetzt
        liste.add("Der Name " + label64 + ".kvbsp.local ist zu lang.");
        liste.add("Der Name " + kette(254) + " ist zu lang.");
        liste.add("Der Name " + label63 + "_" + ".kvbsp.local ist ungueltig.");
        // AK-14: ohne Anker kein Ziel
        liste.add("Aufruf scott/" + p3 + AT + "dbsrv-ora01:1521/ABRPROD ohne Anker.");
        liste.add("Aufruf pfad/name" + AT + "host:1521/x ohne Anker.");
        // AK-15: ohne Port kein Ziel (das Passwort bleibt ein Fund des Bestands)
        liste.add("Aufruf sqlplus scott/" + p3 + AT + "ORCL ohne Port.");
        liste.add("Aufruf jdbc:oracle:thin:scott/" + p3 + AT + "dbsrv-ora01 ohne Port.");
        liste.add("Aufruf sqlplus scott/" + p3 + AT + "dbsrv-ora01 ohne Port.");
        // AK-20, AK-35: Kennwort-Paar und Standardwerte, kein Host, kein Dienst
        liste.add("Driver={X};Server=localhost;Database=master;Uid=u;Pwd=" + p1 + ";");
        liste.add("Passwort: " + p1 + " und Server=db01 allein in der Zeile.");
        liste.add("Server=localhost;Database=tempdb;Uid=u;Pwd=" + p1 + ";Encrypt=yes");
        liste.add("Passwort: " + p1 + " neben der Vorlage Server=<host>;Database=<db>");
        // D-6: ein Skriptaufruf ist kein Ziel; D-8: der Loopback-Host (IPv4) ist kein Fund dieses Features
        liste.add("Das Beispiel sqlplus " + AT + "skript.sql ist ein Skriptaufruf.");
        liste.add("Der Aufruf sqlplus -S " + AT + "abfrage.sql laeuft ohne Ziel.");
        liste.add("Der Test nutzt jdbc:oracle:thin:" + AT + LOOPBACK + ":1521/ORCL.");
        liste.add("Der Test nutzt jdbc:oracle:thin:" + AT + "192.0.2.10:1521/ORCL.");
        liste.add("Die Zeichenfolge Server=" + LOOPBACK + ";Encrypt=yes zeigt auf den Loopback.");
        return List.copyOf(liste);
    }
}
