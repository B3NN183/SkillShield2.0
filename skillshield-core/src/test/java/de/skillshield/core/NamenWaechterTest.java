package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Waechter fuer die Testnamen des Features personennamen-erkennung (Plan Kapitel 6.2, T-1; Anforderung D-18, AK-32,
 * OF-A8). Er ergaenzt die bestehenden Waechter, ohne einen zu aendern. Geprueft werden (1) jede Testdatei unter
 * {@code src/test/java}, deren Name mit {@code Name} beginnt oder die die zentrale Testklasse
 * {@code SynthetischeNamen} benutzt, dazu {@code recognizer/TextScannerStandName.java}; (2) alle Dateien unter
 * {@code src/test/resources/de/skillshield/core/name/} (ab T-2; fehlt der Ordner, gibt es dort nichts zu pruefen);
 * (3) {@code ../docs/betrieb/erste-schritte.md} und {@code ../README.md}. Je Datei gilt strikt UTF-8 ohne BOM.
 *
 * <p><b>Verstoss:</b> Ein Namenswort (eigene, einfache Referenzlesung in diesem Test, unabhaengig vom Produkt)
 * direkt hinter einem Ausloeser aus D-4 bis D-7 (alle sechs Listen stehen hier als eigene Kopie), das weder aus den
 * Bausteinen von {@link SynthetischeNamen} gebildet ist noch auf der Erlaubnisliste {@link #ERLAUBT} steht. Gelesen
 * werden hinter dem Ausloeser (nach Luecke und Titeln, bei Rollenwoertern nach {@code :} oder {@code =}, bei
 * Signaturen auch in der Folgezeile) hoechstens zwei Namenswoerter mit Initiale, Partikel und Komma-Form. Ein
 * Namenswort ist hier jedes Wort mit grossem Anfangsbuchstaben; es ist erlaubt, wenn jedes seiner durch {@code -}
 * oder Apostroph getrennten Teile (ohne Beachtung der Gross- und Kleinschreibung) ein Vorname aus
 * {@link SynthetischeNamen#VORNAMEN}, ein Nachname aus Vorsilbe und Endung (mit oder ohne Genitiv-{@code s}) oder ein
 * Wort der Erlaubnisliste ist. Eine Vorsilbe allein ist nur als Teil eines Bindestrich- oder Apostrophnamens erlaubt:
 * So faellt ein zerlegtes Literal auf. Die Erlaubnisliste enthaelt nur Fachwoerter und die Nicht-Namen der
 * Anforderungsbeispiele (keine Personennamen); ab T-2 kommen die Woerter aus {@code name/wortliste.txt} dazu.
 * Woerter nur aus Grossbuchstaben oder mit innerem Grossbuchstaben zaehlen hier mit (strenger als D-8, damit ein
 * echter Name in Grossschreibung nicht durchrutscht), ausser hinter ihnen steht direkt eine Ziffer, {@code _},
 * {@code @}, {@code \}, {@code /} oder ein Punkt mit folgendem Buchstaben (Kennung, Konto, Adresse).
 *
 * <p>In Java- und Korpusdateien gelten die Zeichenpaare Backslash-n, Backslash-r und Backslash-t als Zeilenumbruch
 * und Tabulator (wie in den Korpusdateien der Pruefstaende); in Dokumenten nicht. Meldungen nennen Datei, Zeile und
 * Art, nie den Wert. Die Selbsttests belegen jede Art; ihre Beispiele werden zur Laufzeit zusammengesetzt, damit
 * diese Datei sich selbst nicht meldet. Zur Laufzeit zusammengesetzte Namen in anderen Testklassen sieht der
 * Waechter nicht; sie pruefen reviewer und security von Hand.
 *
 * <p>Die Ausloeserlisten und das Lesen sind paketintern fuer {@code NameVorabMessungTest} und
 * {@code NameDifferenzTest} sichtbar (eine Kopie fuer alle Tests, unabhaengig vom Produkt). Grenzen: Formen ueber
 * mehr als zwei Zeilen, Namen in Dateien anderer Module und Namen ohne Ausloeser werden nicht erkannt.
 */
class NamenWaechterTest {

    private static final Path JAVA = Path.of("src", "test", "java");
    private static final Path KORPUS = Path.of("src", "test", "resources", "de", "skillshield", "core", "name");
    private static final List<Path> DOKUMENTE = List.of(Path.of("..", "docs", "betrieb", "erste-schritte.md"),
            Path.of("..", "README.md"));
    private static final String NAMENS_ANFANG = "Name";
    private static final String KENNWORT = "SynthetischeNamen";
    private static final List<String> ZUSATZ_DATEIEN = List.of("TextScannerStandName.java");

    static final String ART_BAUSTEIN = "Namenswort hinter Ausloeser nicht aus den Bausteinen";

    // ------------------------------------------------------------------ die Ausloeser (eigene Kopie, D-4 bis D-7)

    /** Die sechs Arten von Ausloesern. */
    enum Art { ANREDE, KOLLEGE, ROLLE, VON, SIGNATUR, GRUSS }

    /** Die geschlossenen Listen, kleingeschrieben; ein Leerzeichen steht fuer ein oder mehrere Leerzeichen. */
    static final Map<Art, List<String>> AUSLOESER = ausloeserlisten();

    /** Die Titel, die hinter einer Anrede stehen duerfen und nicht zum Namen gehoeren. */
    static final List<String> TITEL = List.of("dr.", "prof.", "med.");

    private static Map<Art, List<String>> ausloeserlisten() {
        Map<Art, List<String>> m = new LinkedHashMap<>();
        m.put(Art.ANREDE, List.of("herr", "herrn", "hr.", "frau", "fr.", "dr.", "prof."));
        m.put(Art.KOLLEGE, List.of("kollege", "kollegin"));
        m.put(Art.ROLLE, List.of("melder", "melderin", "ansprechpartner", "ansprechpartnerin", "bearbeiter",
                "bearbeiterin", "anrufer", "anruferin", "ersteller", "erstellerin", "antragsteller",
                "antragstellerin", "auftraggeber", "auftraggeberin", "kontaktperson", "reporter", "requester",
                "caller", "assignee", "assigned to"));
        m.put(Art.VON, List.of("gemeldet von", "gemeldet durch", "erstellt von", "angelegt von", "bearbeitet von",
                "i. a.", "i.a.", "i. v.", "i.v.", "im auftrag", "im auftrag von"));
        m.put(Art.SIGNATUR, List.of("viele grüße", "beste grüße", "liebe grüße",
                "schöne grüße", "herzliche grüße", "freundliche grüße",
                "mit freundlichen grüßen", "mit besten grüßen", "gruß", "grüße",
                "gruss", "lg", "vg", "mfg", "best regards", "kind regards", "regards",
                // ab T-6 (Nachtrag T-5 Nr. 5 b, Zustimmung der Hauptsitzung): Umschrift ohne Umlaut
                "viele gruesse", "beste gruesse", "liebe gruesse", "schoene gruesse", "herzliche gruesse",
                "freundliche gruesse", "mit freundlichen gruessen", "mit besten gruessen", "gruesse"));
        m.put(Art.GRUSS, List.of("hallo", "hi", "hey", "moin", "liebe", "lieber", "guten morgen", "guten tag",
                "guten abend"));
        return m;
    }

    /** Die Erlaubnisliste aus T-1 (Fachwoerter, Rechtsformen, Nicht-Namen der Anforderungsbeispiele). */
    private static final Set<String> ERLAUBT_T1 = Set.of("administrator", "doktor", "kollege", "kollegen", "kunde",
            "kunden", "service", "web", "welt", "server", "system", "monitoring", "nagios", "helpdesk", "support",
            "team", "hersteller", "hotline", "hand", "skript", "dritten", "firma", "version", "ticket", "ihr", "dein",
            "euer", "grüße", "gruß", "arvispro", "tel", "telefon", "gmbh", "ag", "kg", "mbh", "eg",
            "ohg", "ug", "co", "rechenzentrum", "betrieb", "dr", "prof", "med", "herr", "herrn", "frau", "hr", "fr",
            "it", "konto", "bsnr", "lanr", "kvnr", "passwort");

    /**
     * Erlaubnisliste (kleingeschrieben): Fachwoerter, Rechtsformen und die Nicht-Namen der Anforderungsbeispiele.
     * Kein Personenname. Ab T-2 ergaenzt um die Woerter aus {@code name/wortliste.txt} und die Eintraege der
     * Ausnahmeliste der Referenzlesung des Pruefstands.
     */
    // ACHTUNG Initialisierungsreihenfolge: ERLAUBT liest NamePruefstand.AUSNAHMEN und die Wortliste, und
    // NamePruefstand liest (in seinem Initialisierer) NamenWaechterTest.AUSLOESER. Deshalb muessen AUSLOESER und
    // TITEL vor ERLAUBT stehen und ERLAUBT_T1 vor ERLAUBT; die Reihenfolge der Felder darf nicht getauscht werden.
    static final Set<String> ERLAUBT = erlaubteWoerter();

    /**
     * Ergaenzt in T-2 (nur Fachwoerter, keine Personennamen): die Eintraege der Ausnahmeliste D-9 der Referenzlesung
     * des Pruefstands (Woerter der Anforderung, {@link NamePruefstand#AUSNAHMEN}) und die Woerter aus
     * {@code name/wortliste.txt}, je kleingeschrieben.
     */
    private static Set<String> erlaubteWoerter() {
        Set<String> menge = new java.util.HashSet<>(ERLAUBT_T1);
        for (String w : NamePruefstand.AUSNAHMEN) {
            menge.add(w.toLowerCase(Locale.ROOT));
        }
        for (String w : NamePruefstand.wortliste()) {
            menge.add(w.toLowerCase(Locale.ROOT));
        }
        return Set.copyOf(menge);
    }

    /**
     * Die Woerter der Ausloeser selbst (Viele, Beste, Mit, Guten, ...): nie ein Name, aber nur als erstes Wort der
     * Folgezeile hinter einer Verabschiedung erlaubt (dort steht oft die naechste Formelzeile), nicht allgemein
     * hinter Anrede, Rollenwort, "von" oder Begruessung.
     */
    static final Set<String> FORMELWOERTER = formelwoerter();

    private static Set<String> formelwoerter() {
        Set<String> menge = new java.util.HashSet<>();
        for (List<String> liste : AUSLOESER.values()) {
            for (String eintrag : liste) {
                for (String teil : eintrag.split(" ")) {
                    menge.add(teil.endsWith(".") ? teil.substring(0, teil.length() - 1) : teil);
                }
            }
        }
        return Set.copyOf(menge);
    }

    private static final boolean[] FRUEH = fruehbuchstaben();

    private static boolean[] fruehbuchstaben() {
        boolean[] b = new boolean[128];
        for (List<String> liste : AUSLOESER.values()) {
            for (String s : liste) {
                char c = s.charAt(0);
                if (c < 128) {
                    b[c] = true;
                }
            }
        }
        return b;
    }

    // ------------------------------------------------------------------ Zeichenklassen

    private static boolean kombinierend(int cp) {
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    private static boolean wortzeichen(int cp) {
        return Character.isLetterOrDigit(cp) || cp == '_' || kombinierend(cp);
    }

    private static boolean luecke(char c) {
        return c == ' ' || c == '\t' || c == (char) 0xA0 || c == (char) 0x202F;
    }

    static boolean zeilenumbruch(char c) {
        return c == '\n' || c == '\r' || c == (char) 0x85 || c == (char) 0x2028 || c == (char) 0x2029;
    }

    // ------------------------------------------------------------------ Normalisierte Texte

    /** Ein Text mit ersetzten Zeichenpaaren fuer Umbruch und Tabulator; {@code zeile[k]} gehoert zu Zeichen k. */
    record Normal(String text, int[] zeile) {
    }

    /** Ohne Ersetzung der Zeichenpaare: echte Texte, wie sie die Scanner bekommen. */
    static Normal roh(String text) {
        return normalisiere(text, false);
    }

    /** Ersetzt (mit {@code zeichenpaare}) Backslash-n, -r und -t; haelt die echte Zeilennummer fest. */
    static Normal normalisiere(String text, boolean zeichenpaare) {
        StringBuilder sb = new StringBuilder(text.length());
        int[] zeile = new int[text.length()];
        int z = 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (zeichenpaare && c == '\\' && i + 1 < text.length()) {
                char d = text.charAt(i + 1);
                if (d == 'n' || d == 'r' || d == 't') {
                    zeile[sb.length()] = z;
                    sb.append(d == 't' ? '\t' : '\n');
                    i++;
                    continue;
                }
            }
            zeile[sb.length()] = z;
            sb.append(c);
            if (c == '\n') {
                z++;
            }
        }
        return new Normal(sb.toString(), java.util.Arrays.copyOf(zeile, sb.length()));
    }

    // ------------------------------------------------------------------ Ausloeser finden

    /** Eine Fundstelle eines Ausloesers im normalisierten Text; nur Zahlen. */
    record Stelle(Art art, int start, int ende) {
    }

    /** Laenge des Treffers von {@code eintrag} an {@code pos} (Leerzeichen im Eintrag: eines oder mehrere), sonst 0. */
    private static int passt(String n, int pos, String eintrag) {
        int i = pos;
        int len = n.length();
        for (int k = 0; k < eintrag.length(); k++) {
            char e = eintrag.charAt(k);
            if (i >= len) {
                return 0;
            }
            if (e == ' ') {
                if (!luecke(n.charAt(i)) || n.charAt(i) == '\t') {
                    return 0;
                }
                while (i < len && luecke(n.charAt(i)) && n.charAt(i) != '\t') {
                    i++;
                }
            } else {
                if (Character.toLowerCase(n.charAt(i)) != e) {
                    return 0;
                }
                i++;
            }
        }
        char letzte = eintrag.charAt(eintrag.length() - 1);
        if (Character.isLetter(letzte) && i < len && wortzeichen(n.codePointAt(i))) {
            return 0;
        }
        return i - pos;
    }

    /** Alle Ausloeser im Text; am selben Wortanfang gewinnt der laengste Eintrag, ein Ausloeser wird uebersprungen. */
    static List<Stelle> ausloeserIn(String n) {
        List<Stelle> stellen = new ArrayList<>();
        int len = n.length();
        for (int i = 0; i < len; i++) {
            char c = Character.toLowerCase(n.charAt(i));
            if (c >= 128 || !FRUEH[c] || (i > 0 && wortzeichen(n.codePointBefore(i)))) {
                continue;
            }
            Art beste = null;
            int laenge = 0;
            for (Map.Entry<Art, List<String>> e : AUSLOESER.entrySet()) {
                for (String eintrag : e.getValue()) {
                    int l = eintrag.charAt(0) == c ? passt(n, i, eintrag) : 0;
                    if (l > laenge) {
                        laenge = l;
                        beste = e.getKey();
                    }
                }
            }
            if (beste != null) {
                stellen.add(new Stelle(beste, i, i + laenge));
                i += laenge - 1;
            }
        }
        return stellen;
    }

    // ------------------------------------------------------------------ Was hinter einem Ausloeser steht

    private static int ueberLuecke(String n, int p) {
        while (p < n.length() && luecke(n.charAt(p))) {
            p++;
        }
        return p;
    }

    private static List<Integer> wortStart(String n, int p) {
        if (p < n.length() && Character.isLetter(n.codePointAt(p))) {
            return List.of(p);
        }
        return List.of();
    }

    private static int titelEnde(String n, int p) {
        boolean weiter = true;
        while (weiter) {
            weiter = false;
            for (String t : TITEL) {
                if (n.regionMatches(true, p, t, 0, t.length())) {
                    int q = ueberLuecke(n, p + t.length());
                    if (q > p + t.length()) {
                        p = q;
                        weiter = true;
                        break;
                    }
                }
            }
        }
        return p;
    }

    /** Beginn der naechsten Zeile hinter dem Umbruch bei {@code i}; -1 am Textende. */
    private static int naechsteZeile(String n, int i) {
        int p = i + (n.charAt(i) == '\r' && i + 1 < n.length() && n.charAt(i + 1) == '\n' ? 2 : 1);
        return p >= n.length() ? -1 : p;
    }

    private static List<Integer> signaturStart(String n, int ende) {
        int p = ende;
        if (p < n.length() && n.charAt(p) == ',') {
            p++;
        }
        int q = ueberLuecke(n, p);
        if (q < n.length() && !zeilenumbruch(n.charAt(q))) {
            return q > p ? wortStart(n, q) : List.of();
        }
        if (q >= n.length()) {
            return List.of();
        }
        int i = naechsteZeile(n, q);
        if (i < 0) {
            return List.of();
        }
        int j = ueberLuecke(n, i);
        if (j < n.length() && zeilenumbruch(n.charAt(j))) {
            i = naechsteZeile(n, j);
            if (i < 0) {
                return List.of();
            }
            j = ueberLuecke(n, i);
        }
        return wortStart(n, j);
    }

    /**
     * Die Stellen, an denen hinter dem Ausloeser ein Wort beginnt, das ein Name sein kann (hoechstens eine).
     * Rollenwoerter brauchen {@code :} oder {@code =}; die anderen eine Luecke.
     */
    static List<Integer> namenStarts(String n, Stelle s) {
        int len = n.length();
        int p = s.ende();
        if (s.art() == Art.ROLLE) {
            if (p < len && n.charAt(p) == ' ') {
                p++;
            }
            if (p >= len || (n.charAt(p) != ':' && n.charAt(p) != '=')) {
                return List.of();
            }
            return wortStart(n, ueberLuecke(n, p + 1));
        }
        if (s.art() == Art.SIGNATUR) {
            return signaturStart(n, p);
        }
        int q = ueberLuecke(n, p);
        if (q == p && n.charAt(p - 1) != '.') {
            return List.of();
        }
        if (s.art() == Art.ANREDE) {
            q = titelEnde(n, q);
        }
        return wortStart(n, q);
    }

    // ------------------------------------------------------------------ Namenswort pruefen

    private static boolean namenszeichen(int cp) {
        return Character.isLetter(cp) || kombinierend(cp);
    }

    /** Ende des Wortes ab {@code p}: Buchstaben, innen {@code -} oder Apostroph zwischen zwei Buchstaben. */
    static int wortEnde(String n, int p) {
        int i = p;
        int len = n.length();
        while (i < len) {
            int cp = n.codePointAt(i);
            if (namenszeichen(cp)) {
                i += Character.charCount(cp);
            } else if ((cp == '-' || cp == '\'' || cp == (char) 0x2019) && i + 1 < len
                    && Character.isLetter(n.codePointAt(i + 1)) && i > p) {
                i++;
            } else {
                break;
            }
        }
        return i;
    }

    private static boolean istInitiale(String n, int p) {
        return p + 2 < n.length() && Character.isUpperCase(n.charAt(p)) && n.charAt(p + 1) == '.'
                && n.charAt(p + 2) == ' ';
    }

    private static boolean nachname(String teil, boolean alleinErlaubt) {
        for (String v : SynthetischeNamen.VORSILBEN) {
            String vs = v.toLowerCase(Locale.ROOT);
            if (teil.equals(vs)) {
                return alleinErlaubt;
            }
            if (teil.startsWith(vs)) {
                String rest = teil.substring(vs.length());
                for (String e : SynthetischeNamen.ENDUNGEN) {
                    if (rest.equals(e) || rest.equals(e + "s")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** {@code true}, wenn das Wort aus den Bausteinen gebildet ist oder auf der Erlaubnisliste steht. */
    static boolean istErlaubt(String wort) {
        return istErlaubt(wort, false);
    }

    /** Wie {@link #istErlaubt(String)}; mit {@code formelErlaubt} sind auch die Woerter der Ausloeser erlaubt. */
    static boolean istErlaubt(String wort, boolean formelErlaubt) {
        String w = Normalizer.normalize(wort, Normalizer.Form.NFC);
        boolean mehrteilig = w.indexOf('-') >= 0 || w.indexOf('\'') >= 0 || w.indexOf((char) 0x2019) >= 0;
        List<String> teile = new ArrayList<>();
        List<Boolean> vorApostroph = new ArrayList<>();
        int von = 0;
        for (int i = 0; i <= w.length(); i++) {
            char c = i < w.length() ? w.charAt(i) : '-';
            if (i == w.length() || c == '-' || c == '\'' || c == (char) 0x2019) {
                teile.add(w.substring(von, i).toLowerCase(Locale.ROOT));
                vorApostroph.add(c == '\'' || c == (char) 0x2019);
                von = i + 1;
            }
        }
        for (int k = 0; k < teile.size(); k++) {
            String t = teile.get(k);
            boolean ok = ERLAUBT.contains(t) || (formelErlaubt && FORMELWOERTER.contains(t)) || vornameKlein(t)
                    || nachname(t, mehrteilig)
                    || (t.length() == 1 && vorApostroph.get(k));
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static boolean vornameKlein(String t) {
        for (String v : SynthetischeNamen.VORNAMEN) {
            if (v.toLowerCase(Locale.ROOT).equals(t)) {
                return true;
            }
        }
        return false;
    }

    /** Wort mit Ziffer, Unterstrich, {@code @}, Backslash, Schraegstrich oder Punkt mit Buchstabe dahinter: Kennung. */
    private static boolean kennung(String n, int ende) {
        if (ende >= n.length()) {
            return false;
        }
        char c = n.charAt(ende);
        if (Character.isDigit(c) || c == '_' || c == '@' || c == '\\' || c == '/') {
            return true;
        }
        return (c == '.' || c == '-') && ende + 1 < n.length() && Character.isLetterOrDigit(n.charAt(ende + 1));
    }

    /**
     * Offset des ersten Namenswortes ab {@code w}, das nicht erlaubt ist, sonst -1. Gelesen werden hoechstens zwei
     * Woerter (mit Initiale, Partikel oder {@code , } dazwischen).
     */
    static int ersterVerstoss(String n, int w) {
        return ersterVerstoss(n, w, false);
    }

    /** Wie {@link #ersterVerstoss(String, int)}; {@code formelErstes}: das erste Wort darf ein Formelwort sein. */
    static int ersterVerstoss(String n, int w, boolean formelErstes) {
        int p = w;
        int len = n.length();
        for (int k = 0; k < 2; k++) {
            if (p >= len) {
                return -1;
            }
            if (k == 0 && istInitiale(n, p)) {
                p += 3;
                if (p >= len) {
                    return -1;
                }
            }
            int cp = n.codePointAt(p);
            if (!Character.isUpperCase(cp) && !Character.isTitleCase(cp)) {
                return -1;
            }
            int e = wortEnde(n, p);
            if (n.codePointCount(p, e) < 2) {
                return -1; // ein einzelner Buchstabe ist kein Namenswort (D-8: mindestens zwei Zeichen)
            }
            boolean ohneKennung = !kennung(n, e);
            if (ohneKennung && !istErlaubt(n.substring(p, e), formelErstes && k == 0)) {
                return p;
            }
            if (!ohneKennung) {
                return -1;
            }
            p = e;
            if (p + 1 < len && n.charAt(p) == ',' && n.charAt(p + 1) == ' ') {
                p += 2;
            } else if (p < len && n.charAt(p) == ' ') {
                p++;
                for (String partikel : SynthetischeNamen.PARTIKEL) {
                    if (n.startsWith(partikel + " ", p)) {
                        p += partikel.length() + 1;
                        break;
                    }
                }
            } else {
                return -1;
            }
        }
        return -1;
    }

    /** Ein Verstoss: echte Zeile und Art des Ausloesers; nur Zahlen und Art. */
    record Verstoss(int zeile, Art art) {
    }

    /** Alle Verstoesse eines normalisierten Textes in der Reihenfolge der Ausloeser. */
    static List<Verstoss> verstoesse(Normal nrm) {
        List<Verstoss> liste = new ArrayList<>();
        Set<Integer> gemeldet = new java.util.HashSet<>();
        String n = nrm.text();
        for (Stelle s : ausloeserIn(n)) {
            for (int w : namenStarts(n, s)) {
                int v = ersterVerstoss(n, w, s.art() == Art.SIGNATUR);
                if (v >= 0 && gemeldet.add(v)) {
                    liste.add(new Verstoss(nrm.zeile()[v], s.art()));
                }
            }
        }
        return liste;
    }

    // ------------------------------------------------------------------ Pruefung eines Textes und der Dateien

    /** Prueft einen (schon dekodierten) Text; Meldungen ohne Zeileninhalt und ohne Wert. */
    static List<String> pruefeText(String datei, String text, boolean zeichenpaare) {
        List<String> meldungen = new ArrayList<>();
        for (Verstoss v : verstoesse(normalisiere(text, zeichenpaare))) {
            meldungen.add(datei + ":" + v.zeile() + ": " + ART_BAUSTEIN + " (" + v.art() + ")");
        }
        return meldungen;
    }

    private static List<Path> dateien(Path ordner) {
        if (!Files.isDirectory(ordner)) {
            return List.of();
        }
        try (Stream<Path> s = Files.walk(ordner)) {
            return s.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String lies(Path datei) {
        try {
            return SynthetischeGeheimnisse.dekodiere(Files.readAllBytes(datei), datei.getFileName().toString());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@code true}, wenn die Java-Datei nach der Regel des Waechters zu pruefen ist. */
    static boolean istNamensdatei(String name, String inhalt) {
        if (!name.endsWith(".java")) {
            return false;
        }
        return name.startsWith(NAMENS_ANFANG) || ZUSATZ_DATEIEN.contains(name) || inhalt.contains(KENNWORT);
    }

    /** Die zu pruefenden Java-Dateien unter {@code ordner} (rekursiv, sortiert). */
    static List<Path> javaDateien(Path ordner) {
        List<Path> treffer = new ArrayList<>();
        for (Path p : dateien(ordner)) {
            if (p.getFileName().toString().endsWith(".java") && istNamensdatei(p.getFileName().toString(), lies(p))) {
                treffer.add(p);
            }
        }
        return treffer;
    }

    /**
     * Entfernt die Markierungen des Ticket-Korpus (zwei oeffnende Klammern mit N, Quelle und senkrechtem Strich oder
     * mit F und senkrechtem Strich, und die zwei schliessenden Klammern), damit der Name direkt hinter dem
     * Ausloeser steht; es werden nur Zeichen entfernt, nie ein Zeilenumbruch (Ergaenzung T-2).
     */
    static String entmarkiere(String text) {
        return text.replaceAll("\\{\\{N:[a-z-]+\\|", "").replace("{{F|", "").replace("}}", "");
    }

    static final String ART_MARKIERUNG = "Namenswort in einer Markierung nicht aus den Bausteinen";

    /**
     * Prueft den Inhalt jeder Ticket-Markierung (F oder N) unabhaengig von einem Ausloeser davor: Jedes Namenswort
     * muss aus den Bausteinen gebildet sein (Ergaenzung T-2). Meldung: Datei, Zeile, Art (F oder N), nie der Wert.
     */
    static List<String> markierungsMeldungen(String datei, String roh) {
        List<String> meldungen = new ArrayList<>();
        int i = 0;
        while (i < roh.length()) {
            int start = roh.indexOf("{{", i);
            if (start < 0) {
                break;
            }
            boolean frei = roh.startsWith("{{F|", start);
            int bar = roh.indexOf('|', start);
            int zu = roh.indexOf("}}", start);
            if (!(frei || roh.startsWith("{{N:", start)) || bar < 0 || zu < 0 || bar > zu) {
                i = start + 2;
                continue;
            }
            for (String teil : roh.substring(bar + 1, zu).replace(",", " ").split(" ")) {
                boolean initiale = teil.length() == 2 && teil.endsWith(".");
                if (!teil.isEmpty() && !initiale && !SynthetischeNamen.PARTIKEL.contains(teil) && !istErlaubt(teil)) {
                    int zeile = 1;
                    for (int k = 0; k < start; k++) {
                        if (roh.charAt(k) == '\n') {
                            zeile++;
                        }
                    }
                    meldungen.add(datei + ":" + zeile + ": " + ART_MARKIERUNG + " (" + (frei ? "F" : "N") + ")");
                    break;
                }
            }
            i = zu + 2;
        }
        return meldungen;
    }

    /** Prueft Java-Dateien, Korpusdateien und Dokumente; ein fehlender Ordner hat keine Meldung. */
    static List<String> pruefe(Path javaOrdner, Path korpusOrdner, List<Path> dokumente) {
        List<String> meldungen = new ArrayList<>();
        for (Path p : javaDateien(javaOrdner)) {
            meldungen.addAll(pruefeText(p.getFileName().toString(), lies(p), true));
        }
        for (Path p : dateien(korpusOrdner)) {
            meldungen.addAll(pruefeText(p.getFileName().toString(), entmarkiere(lies(p)), true));
            meldungen.addAll(markierungsMeldungen(p.getFileName().toString(), lies(p)));
        }
        for (Path p : dokumente) {
            meldungen.addAll(pruefeText(p.getFileName().toString(), lies(p), false));
        }
        return meldungen;
    }

    // ------------------------------------------------------------------ Lauf ueber die Dateien

    @Test
    void featureDateien_keinNamenswortAusserhalbDerBausteine_keinBomKeinUngueltigesUtf8() {
        assertEquals(List.of(), pruefe(JAVA, KORPUS, DOKUMENTE));
    }

    @Test
    void dokumente_sindVorhandenUndWerdenGeprueft() {
        for (Path p : DOKUMENTE) {
            assertTrue(Files.isRegularFile(p), "Dokument fehlt (nicht geprueft): " + p.getFileName());
        }
    }

    @Test
    void dateimenge_enthaeltJedeDateiNachDerRegel_selbstpruefung() {
        List<String> geprueft = javaDateien(JAVA).stream().map(p -> p.getFileName().toString()).toList();
        // Ergaenzt in T-2 (nur Ergaenzung): die Dateien des Pruefstands
        for (String erwartet : List.of("SynthetischeNamen.java", "NamenWaechterTest.java", "NameStand.java",
                "TextScannerStandName.java", "NameVorabMessungTest.java", "NameDifferenzTest.java",
                "NameMehrzeitMessungTest.java", "NamePruefstand.java", "NamePositivKorpus.java",
                "NameNegativGenerator.java", "NamePositivGenerator.java", "NameGrenzlastEingaben.java",
                "NameFehlalarmTest.java", "NamePositivKorpusTest.java", "NameGeneratorTest.java",
                "NameTicketKorpusTest.java", "NameHoldoutTest.java", "NameQuellenWaechterTest.java")) {
            assertTrue(geprueft.contains(erwartet), "Feature-Datei fehlt im Lauf: " + erwartet);
        }
        // unabhaengige Suche: jede Java-Datei, deren Name mit Name beginnt oder die die Testklasse nennt
        for (Path p : dateien(JAVA)) {
            String name = p.getFileName().toString();
            if (name.endsWith(".java") && (name.startsWith("Name") || lies(p).contains("SynthetischeNam" + "en"))) {
                assertTrue(geprueft.contains(name), "Datei nach der Regel fehlt im Lauf: " + name);
            }
        }
    }

    @Test
    void dateiauswahl_nachNamenUndKennwort() {
        assertTrue(istNamensdatei("NameBeispielTest.java", ""));
        assertTrue(istNamensdatei("TextScannerStandName.java", ""));
        assertTrue(istNamensdatei("AndereTest.java", "x SynthetischeNam" + "en y"));
        assertFalse(istNamensdatei("AndereTest.java", "nichts"));
        assertFalse(istNamensdatei("NameBeispielTest.txt", "SynthetischeNam" + "en"));
    }

    @Test
    void dateiauswahl_imTempOrdner_neueDateienWerdenGefundenUndGemeldet(@TempDir Path ordner) throws IOException {
        Files.writeString(ordner.resolve("NameNeuTest.java"), "// Herr " + FREMD + "\n");
        Files.writeString(ordner.resolve("SonstigerTest.java"), "// SynthetischeNam" + "en Herr " + FREMD + "\n");
        Files.writeString(ordner.resolve("Anderer.java"), "// Herr " + FREMD + "\n");
        assertEquals(List.of("NameNeuTest.java", "SonstigerTest.java"),
                javaDateien(ordner).stream().map(p -> p.getFileName().toString()).toList());
        assertEquals(List.of("NameNeuTest.java:1: " + ART_BAUSTEIN + " (ANREDE)",
                "SonstigerTest.java:1: " + ART_BAUSTEIN + " (ANREDE)"), pruefe(ordner, ordner.resolve("fehlt"),
                List.of()));
    }

    // ------------------------------------------------------------------ Bausteine und Generatoren

    @Test
    void bausteine_entsprechenD18_nurErgaenzungenErlaubt() {
        assertEquals(List.of("Anna", "Berta", "Carl", "Dora", "Emil", "Frieda", "J" + (char) 0xFC + "rgen", "Maria"),
                SynthetischeNamen.VORNAMEN);
        assertEquals(List.of("Beispiel", "Muster", "Test", "Demo", "Probe", "Fiktiv", "Pr" + (char) 0xFC + "f"),
                SynthetischeNamen.VORSILBEN);
        assertEquals(List.of("mann", "frau", "berg", "stein", "hof"), SynthetischeNamen.ENDUNGEN);
        assertEquals(List.of("von", "van", "de", "zu", "vom", "zur", "der", "den", "ten", "ter"),
                SynthetischeNamen.PARTIKEL);
        assertEquals(35, SynthetischeNamen.alleNachnamen().size());
        assertEquals(35, SynthetischeNamen.alleNachnamen().stream().distinct().count());
    }

    @Test
    void konstanten_sindAusDenBausteinenGebildet() {
        assertEquals(List.of("Beispielmann", "Beispielfrau", "Musterfrau", "Testmann", "Demoberg", "Probestein",
                "Pr" + (char) 0xFC + "fstein", "Beispiel-Musterfrau", "O'Beispiel", "Anna Beispielfrau",
                "Carl Testmann"),
                List.of(SynthetischeNamen.BEISPIELMANN, SynthetischeNamen.BEISPIELFRAU, SynthetischeNamen.MUSTERFRAU,
                        SynthetischeNamen.TESTMANN, SynthetischeNamen.DEMOBERG, SynthetischeNamen.PROBESTEIN,
                        SynthetischeNamen.PRUEFSTEIN, SynthetischeNamen.BEISPIEL_MUSTERFRAU,
                        SynthetischeNamen.O_BEISPIEL, SynthetischeNamen.ANNA_BEISPIELFRAU,
                        SynthetischeNamen.CARL_TESTMANN));
        for (String name : List.of(SynthetischeNamen.BEISPIELMANN, SynthetischeNamen.PRUEFSTEIN,
                SynthetischeNamen.BEISPIEL_MUSTERFRAU, SynthetischeNamen.O_BEISPIEL,
                SynthetischeNamen.ANNA_BEISPIELFRAU, SynthetischeNamen.genitiv(SynthetischeNamen.TESTMANN),
                SynthetischeNamen.JUERGEN + " " + SynthetischeNamen.PROBESTEIN)) {
            assertTrue(allesErlaubt(name), "Konstante nicht aus den Bausteinen");
        }
    }

    private static boolean allesErlaubt(String folge) {
        for (String wort : folge.split(" ")) {
            if (!istErlaubt(wort)) {
                return false;
            }
        }
        return true;
    }

    @Test
    void generatoren_liefernNurNamenAusDenBausteinen_undDerWaechterMeldetSieNicht() {
        Random zufall = new Random(7);
        for (int i = 0; i < 2000; i++) {
            List<String> namen = List.of(SynthetischeNamen.vorname(zufall), SynthetischeNamen.nachname(zufall),
                    SynthetischeNamen.doppelname(zufall), SynthetischeNamen.apostrophname(zufall),
                    SynthetischeNamen.genitiv(SynthetischeNamen.nachname(zufall)),
                    SynthetischeNamen.folge(zufall), SynthetischeNamen.folgeMitPartikel(zufall),
                    SynthetischeNamen.folgeMitInitiale(zufall));
            for (String name : namen) {
                for (Art art : Art.values()) {
                    assertEquals(List.of(), pruefeText("g", beispielzeile(art, name), false),
                            "Generatorname gemeldet, Art " + art);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Selbsttests: Verstoss je Art

    /** Ein Name ausserhalb der Bausteine, zur Laufzeit zusammengesetzt (erfundenes Wort). */
    private static final String FREMD = "Zor" + "belstedt";

    /** Das Wort mit Umlaut und scharfem S, das Signaturen bilden. */
    private static final String GRUESSE = "Gr" + (char) 0xFC + (char) 0xDF + "e";

    private static String beispielzeile(Art art, String name) {
        switch (art) {
            case ANREDE:
                return "Sehr geehrter " + "Herr " + name + ", guten Tag";
            case KOLLEGE:
                return "Kollegin " + name + " ist erreichbar";
            case ROLLE:
                return "Melder" + ": " + name + ", Tel. folgt";
            case VON:
                return "Das Ticket wurde gemeldet " + "von " + name + ".";
            case SIGNATUR:
                return "Viele Gr" + (char) 0xFC + (char) 0xDF + "e\n" + name + "\n";
            default:
                return "Hallo " + name + ",\nText";
        }
    }

    @Test
    void selbsttest_jedeArt_einNameAusserhalbDerBausteine_wirdGemeldet() {
        for (Art art : Art.values()) {
            List<String> meldungen = pruefeText("d", beispielzeile(art, FREMD), false);
            assertEquals(1, meldungen.size(), "genau eine Meldung, Art " + art);
            assertTrue(meldungen.get(0).endsWith("(" + art + ")"), "Art in der Meldung " + art);
            assertTrue(meldungen.get(0).startsWith("d:"), "Datei und Zeile");
        }
    }

    @Test
    void selbsttest_jedeArt_einNameAusDenBausteinen_wirdNichtGemeldet() {
        for (Art art : Art.values()) {
            assertEquals(List.of(), pruefeText("d", beispielzeile(art, SynthetischeNamen.ANNA_BEISPIELFRAU), false),
                    "Art " + art);
            assertEquals(List.of(), pruefeText("d", beispielzeile(art, SynthetischeNamen.BEISPIELMANN), false),
                    "Art " + art);
        }
    }

    @Test
    void selbsttest_zweitesWort_unterschiedlicheVerbindungen() {
        // zweites Namenswort, Partikel, Initiale, Komma-Form: je ein fremdes Wort wird gemeldet
        String vorn = SynthetischeNamen.ANNA;
        assertEquals(1, pruefeText("d", "Herr " + vorn + " " + FREMD, false).size(), "zweites Wort");
        assertEquals(1, pruefeText("d", "Herr " + vorn + " von " + FREMD, false).size(), "hinter Partikel");
        assertEquals(1, pruefeText("d", "Herr T. " + FREMD, false).size(), "hinter Initiale");
        assertEquals(1, pruefeText("d", "Melder: " + SynthetischeNamen.BEISPIELMANN + ", " + FREMD, false).size(),
                "Komma-Form");
        assertEquals(1, pruefeText("d", "Herr " + FREMD + "-" + SynthetischeNamen.MUSTERFRAU, false).size(),
                "Bindestrich-Teil");
        assertEquals(1, pruefeText("d", "Herr " + SynthetischeNamen.BEISPIELMANN + "-" + FREMD, false).size(),
                "zweiter Bindestrich-Teil");
        assertEquals(List.of(), pruefeText("d", "Herr " + vorn + " von " + SynthetischeNamen.TESTMANN, false));
        assertEquals(List.of(), pruefeText("d", "Herr T. " + SynthetischeNamen.TESTMANN, false));
    }

    @Test
    void selbsttest_zerlegtesLiteral_wirdGemeldet() {
        // eine Vorsilbe allein ist kein Nachname; so faellt ein "Beispiel" + "mann" im Quelltext auf
        String vorsilbe = SynthetischeNamen.VORSILBEN.get(0);
        assertEquals(1, pruefeText("d", "Herr " + vorsilbe + "\" + \"mann", false).size());
        assertEquals(1, pruefeText("d", "Herr " + vorsilbe, false).size());
        assertEquals(List.of(), pruefeText("d", "Herr " + vorsilbe + "-" + SynthetischeNamen.MUSTERFRAU, false));
        assertEquals(List.of(), pruefeText("d", "Herr O'" + vorsilbe, false));
    }

    @Test
    void selbsttest_grossschreibungUndUmlautformen() {
        String gross = SynthetischeNamen.BEISPIELMANN.toUpperCase(Locale.ROOT);
        assertEquals(List.of(), pruefeText("d", "Herr " + gross, false), "Grossbuchstaben aus Bausteinen");
        assertEquals(1, pruefeText("d", "Herr " + FREMD.toUpperCase(Locale.ROOT), false).size(),
                "Grossbuchstaben ausserhalb der Bausteine");
        String zerlegt = "Pru" + (char) 0x308 + "fstein";
        assertEquals(List.of(), pruefeText("d", "Herr " + zerlegt, false), "zerlegter Umlaut-Baustein");
        assertEquals(List.of(), pruefeText("d", "Herr " + SynthetischeNamen.JUERGEN, false), "Vorname mit Umlaut");
    }

    // ------------------------------------------------------------------ Selbsttests: Lesen hinter dem Ausloeser

    @Test
    void selbsttest_keinNamenswort_keineMeldung() {
        String[] ohne = {"Herr der Ringe", "Herr " + 4711, "Herr tkrueger", "Frau und Herr", "Herr", "Herr\nx",
            "Melder: unbekannt", "Melder: INC0004711", "Melder " + FREMD, "Melderliste: " + FREMD,
            "Melder-Konto: " + FREMD, "Herrmann " + FREMD, "xHerr " + FREMD, "Hallo" + FREMD,
            "Herr Administrator", "Frau Doktor", "Dr. Web", "Prof. Dr.", "Hallo zusammen,", "Hallo Welt",
            "Viele Gr" + (char) 0xFC + (char) 0xDF + "e aus dem Rechenzentrum",
            "Herr " + FREMD + "@kv-beispiel.example",
            "Herr " + FREMD + "_2", "Herr " + FREMD + ".pdf", "Melder: KVBSP\\" + "tkrueger"};
        for (String text : ohne) {
            assertEquals(List.of(), pruefeText("d", text, false), "keine Meldung erwartet");
        }
    }

    @Test
    void selbsttest_ausloeserFormen_werdenGelesen() {
        String f = FREMD;
        String[] mit = {"HERR " + f, "herrn " + f, "Hr. " + f, "Fr. " + f, "Frau Prof. Dr. med. " + f,
            "Prof. " + f, "Kollege " + f, "Melder:" + f, "melder = " + f, "Melder : " + f, "Melder:\t" + f,
            "Assigned to: " + f, "Assigned   to: " + f, "gemeldet durch " + f, "i. A. " + f, "i.A. " + f,
            "i.V. " + f, "im Auftrag " + f, "im Auftrag von " + f, "Gru" + (char) 0xDF + " " + f, "LG " + f,
            "Best regards, " + f, "Hallo" + (char) 0xA0 + f, "Guten Tag " + f, "Moin " + f,
            "Viele Gr" + (char) 0xFC + (char) 0xDF + "e\n" + f, "Viele Gr" + (char) 0xFC + (char) 0xDF + "e,\n\n" + f,
            "MfG\r\n  " + f, "Mit freundlichen Gr" + (char) 0xFC + (char) 0xDF + "en\n" + f};
        for (String text : mit) {
            assertEquals(1, pruefeText("d", text, false).size(), "genau eine Meldung erwartet");
        }
        // zwei Leerzeilen: der Name steht zu weit hinter der Formel
        assertEquals(List.of(), pruefeText("d", "MfG\n\n\n" + f, false), "zwei Leerzeilen");
    }

    @Test
    void selbsttest_zeichenpaareImQuelltext_zaehlenAlsUmbruch() {
        String text = "x = \"Viele Gr" + (char) 0xFC + (char) 0xDF + "e\\n" + FREMD + "\";\ny";
        assertEquals(List.of("d:1: " + ART_BAUSTEIN + " (SIGNATUR)"), pruefeText("d", text, true));
        assertEquals(List.of(), pruefeText("d", text, false), "in Dokumenten kein Umbruch aus Zeichenpaaren");
        assertEquals(List.of("d:3: " + ART_BAUSTEIN + " (ANREDE)"), pruefeText("d", "a\nb\nHerr " + FREMD, false));
    }

    @Test
    void selbsttest_ausloeserlisten_zahlenUndLaengsterGewinnt() {
        assertEquals(7, AUSLOESER.get(Art.ANREDE).size());
        assertEquals(2, AUSLOESER.get(Art.KOLLEGE).size());
        assertEquals(20, AUSLOESER.get(Art.ROLLE).size());
        assertEquals(11, AUSLOESER.get(Art.VON).size());
        assertEquals(26, AUSLOESER.get(Art.SIGNATUR).size(), "17 Formeln und neun Umschriften ohne Umlaut (T-6)");
        assertEquals(9, AUSLOESER.get(Art.GRUSS).size());
        assertEquals(List.of("dr.", "prof.", "med."), TITEL);
        List<Stelle> stellen = ausloeserIn("Liebe " + GRUESSE + ", Herrn x, im Auftrag von x");
        assertEquals(List.of(Art.SIGNATUR, Art.ANREDE, Art.VON), stellen.stream().map(Stelle::art).toList());
        assertEquals(11, stellen.get(0).ende(), "die ganze Signatur, nicht nur das Wort davor");
    }

    // ------------------------------------------------------------------ Selbsttests: Meldungen, Ordner, Kodierung

    @Test
    void selbsttest_meldungen_nennenDateiZeileUndArt_nieDenWert() {
        String text = "ok\nzweite Zeile\nHerr " + FREMD + " hat angerufen";
        List<String> meldungen = pruefeText("d", text, false);
        assertEquals(List.of("d:3: " + ART_BAUSTEIN + " (ANREDE)"), meldungen);
        for (String m : meldungen) {
            assertFalse(m.contains(FREMD.substring(0, 4)), "Meldung enthaelt den Wert");
            assertFalse(m.contains("angerufen"), "Meldung enthaelt Zeileninhalt");
        }
    }

    @Test
    void selbsttest_ordner_meldetDateiUndZeile_fehlenderOrdnerIstLeer(@TempDir Path ordner) throws IOException {
        Path name = ordner.resolve("name");
        Files.createDirectories(name);
        assertEquals(List.of(), pruefe(ordner.resolve("gibtEsNicht"), name.resolve("fehlt"), List.of()));
        Files.writeString(name.resolve("gut.txt"), "Herr " + SynthetischeNamen.TESTMANN + "\nMelder: "
                + SynthetischeNamen.ANNA_BEISPIELFRAU + "\n");
        assertEquals(List.of(), pruefe(ordner.resolve("gibtEsNicht"), name, List.of()));
        Files.writeString(name.resolve("schlecht.txt"), "ok\\nFrau " + FREMD + "\nx\n");
        assertEquals(List.of("schlecht.txt:1: " + ART_BAUSTEIN + " (ANREDE)"),
                pruefe(ordner.resolve("gibtEsNicht"), name, List.of()));
        Path doku = ordner.resolve("doku.md");
        Files.writeString(doku, "Text\nMelder: " + FREMD + "\n");
        assertEquals(List.of("doku.md:2: " + ART_BAUSTEIN + " (ROLLE)"),
                pruefe(ordner.resolve("gibtEsNicht"), ordner.resolve("fehlt"), List.of(doku)));
    }

    // ------------------------------------------------------------------ Ergaenzung T-2: Ticket-Markierungen, Wortliste

    @Test
    void selbsttest_ticketMarkierungen_werdenEntfernt_dahinterStehenderNameWirdGeprueft(@TempDir Path ordner)
            throws IOException {
        Path name = ordner.resolve("name");
        Files.createDirectories(name);
        String bausteine = SynthetischeNamen.ANNA_BEISPIELFRAU;
        Files.writeString(name.resolve("gut.txt"), "=== X1\nMelder: {{N:name-rolle|" + bausteine
                + "}} (Test)\n{{F|" + SynthetischeNamen.CARL_TESTMANN + "}} hat sich ausgesperrt.\n");
        assertEquals(List.of(), pruefe(ordner.resolve("gibtEsNicht"), name, List.of()),
                "Baustein-Name in einer N- und in einer F-Markierung");
        Files.delete(name.resolve("gut.txt"));
        Files.writeString(name.resolve("schlecht.txt"), "=== X2\nMelder: {{N:name-rolle|" + FREMD + "}}\n");
        assertEquals(List.of("schlecht.txt:2: " + ART_BAUSTEIN + " (ROLLE)",
                "schlecht.txt:2: " + ART_MARKIERUNG + " (N)"),
                pruefe(ordner.resolve("gibtEsNicht"), name, List.of()), "fremder Name in einer N-Markierung");
        Files.writeString(name.resolve("schlecht.txt"), "=== X3\n{{F|" + FREMD + "}} hat sich ausgesperrt.\n"
                + "{{F|" + SynthetischeNamen.ANNA + " " + FREMD + "}}\n");
        assertEquals(List.of("schlecht.txt:2: " + ART_MARKIERUNG + " (F)", "schlecht.txt:3: " + ART_MARKIERUNG
                + " (F)"), pruefe(ordner.resolve("gibtEsNicht"), name, List.of()),
                "fremder Name in einer F-Markierung ohne Ausloeser davor");
        assertEquals("Melder: Anna x\ny", entmarkiere("Melder: {{N:name-rolle|Anna x}}\ny"));
        assertEquals("a {{ b", entmarkiere("a {{ b"), "eine unvollstaendige Markierung bleibt");
    }

    @Test
    void selbsttest_formelwoerter_nurAlsErstesWortDerFolgezeileHinterEinerSignatur() {
        String viele = "Vie" + "le";
        String beste = "Bes" + "te";
        String gruesse = "Gr" + (char) 0xFC + (char) 0xDF + "e";
        assertTrue(FORMELWOERTER.contains("viele") && FORMELWOERTER.contains("beste"), "Formelwoerter");
        assertFalse(ERLAUBT.contains("viele") || ERLAUBT.contains("beste"), "nicht allgemein erlaubt");
        for (String wort : List.of(viele, beste)) {
            assertEquals(List.of("d:1: " + ART_BAUSTEIN + " (ANREDE)"),
                    pruefeText("d", "Herr " + wort + " hat angerufen", false), "hinter Anrede");
            assertEquals(List.of("d:1: " + ART_BAUSTEIN + " (ROLLE)"),
                    pruefeText("d", "Melder: " + wort + " hat angerufen", false), "hinter Rollenwort");
            assertEquals(List.of("d:1: " + ART_BAUSTEIN + " (VON)"),
                    pruefeText("d", "gemeldet von " + wort + ".", false), "hinter von");
            assertEquals(List.of("d:1: " + ART_BAUSTEIN + " (GRUSS)"),
                    pruefeText("d", "Hallo " + wort + ",", false), "hinter Begruessung");
            assertEquals(List.of(), pruefeText("d", "LG\n" + wort + " " + gruesse, false),
                    "erstes Wort der Folgezeile hinter einer Signatur");
        }
        // nur das erste Wort der Folgezeile: als zweites Wort wird es gemeldet
        assertEquals(1, pruefeText("d", "LG\n" + SynthetischeNamen.ANNA + " " + viele, false).size(),
                "zweites Wort der Folgezeile");
    }

    @Test
    void wortliste_alleWoerterStehenAufDerErlaubnisliste_undSindKeineBausteinNamen() {
        List<String> woerter = NamePruefstand.wortliste();
        assertTrue(woerter.size() >= 300, "Wortliste zu kurz");
        for (String w : woerter) {
            assertTrue(ERLAUBT.contains(w.toLowerCase(Locale.ROOT)), "Wort der Wortliste nicht erlaubt");
        }
        for (String w : NamePruefstand.AUSNAHMEN) {
            assertTrue(ERLAUBT.contains(w.toLowerCase(Locale.ROOT)), "Wort der Ausnahmeliste nicht erlaubt");
        }
        // die Erlaubnisliste enthaelt weder einen Vornamen noch einen Nachnamen aus den Bausteinen
        for (String v : SynthetischeNamen.VORNAMEN) {
            assertFalse(ERLAUBT.contains(v.toLowerCase(Locale.ROOT)), "Vorname als Fachwort");
        }
        for (String n : SynthetischeNamen.alleNachnamen()) {
            assertFalse(ERLAUBT.contains(n.toLowerCase(Locale.ROOT)), "Nachname als Fachwort");
        }
    }

    @Test
    void selbsttest_ordner_bomUndUngueltigesUtf8_sindFehler(@TempDir Path ordner) throws IOException {
        Path bom = ordner.resolve("bom.txt");
        Files.write(bom, new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a'});
        assertThrows(IllegalStateException.class, () -> pruefe(ordner.resolve("x"), ordner, List.of()));
        Files.delete(bom);
        Path kaputt = ordner.resolve("kaputt.txt");
        Files.write(kaputt, new byte[] {'a', (byte) 0xC3, 'b'});
        assertThrows(IllegalStateException.class, () -> pruefe(ordner.resolve("x"), ordner, List.of()));
        Files.delete(kaputt);
        Files.write(ordner.resolve("gut.txt"), ("R" + (char) 0xFC + "ckruf\n").getBytes(StandardCharsets.UTF_8));
        assertEquals(List.of(), pruefe(ordner.resolve("x"), ordner, List.of()));
    }
}
