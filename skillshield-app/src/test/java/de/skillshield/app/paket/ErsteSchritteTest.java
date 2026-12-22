package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.vault.ReferenzTresor;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Die Anleitung {@code docs/betrieb/erste-schritte.md} (einsatzreife T-7; AK-16, AK-39, AK-40, AK-42 mit den
 * Stichworten, AK-43, AK-45): Gliederung in der Reihenfolge von AK-39, hoechstens 900 Woerter, keines der Fachwoerter,
 * Saetze im Durchschnitt hoechstens 20 und nie mehr als 35 Woerter, jede Abkuerzung beim ersten Auftreten erklaert,
 * die Voraussetzungen vollstaendig, die neun Einsatzgrenzen mit ihren Stichworten, hoechstens acht Fragen in der
 * Pruefliste und jede zitierte Meldung wortgleich in {@link Texte}. Die Beispiele selbst prueft
 * {@link ErsteSchritteBeispielTest}. Der Test liest nur die Anleitung; Gegenproben zeigen, dass jede Pruefung an einem
 * schlechten Text anschlaegt. Die Stichworte stehen ohne Umlaute da: {@link #ascii} faltet die Anleitung vor dem
 * Vergleich (Quelltext bleibt ASCII). Die Verstaendlichkeit selbst beurteilt der Test nicht (Urteil eines Menschen).
 */
class ErsteSchritteTest {

    static final Path QUELLE = Path.of("..", "docs", "betrieb", "erste-schritte.md");

    /** Die acht Ueberschriften zweiter Ebene in der Reihenfolge von AK-39 (gefaltet, siehe {@link #ascii}). */
    static final List<String> UEBERSCHRIFTEN = List.of("Voraussetzungen", "Start", "Tresor beim Start",
            "Die fuenf Schritte", "Was das Programm nicht fuer Sie erledigt", "Pruefliste vor dem Weitergeben",
            "Haeufige Meldungen", "Fragen");

    static final int MAX_WOERTER = 900;
    static final double MAX_DURCHSCHNITT = 20.0;
    static final int MAX_SATZ = 35;
    static final int MAX_FRAGEN = 8;

    /** Fachwoerter, die nicht vorkommen duerfen (AK-40; die Liste darf erweitert werden). */
    static final List<String> FACHWOERTER = List.of("PBKDF2", "AES", "GCM", "JVM", "Regex", "FQDN", "Heap", "Salt",
            "Hash", "Reflection", "Thread", "SHA", "Argon2id", "Stacktrace", "Exception", "Parser", "Cache", "API");

    /** Abkuerzungen, die beim ersten Auftreten erklaert sein muessen (AK-40; dazu ICD und JRE der Anleitung). */
    static final List<String> ABKUERZUNGEN = List.of("KI", "KV", "IP", "URL", "UNC", "JRE", "ICD");

    private static final char[] UMLAUTE = {0xE4, 0xF6, 0xFC, 0xC4, 0xD6, 0xDC, 0xDF};
    private static final String[] ERSATZ = {"ae", "oe", "ue", "Ae", "Oe", "Ue", "ss"};
    private static final String OEFFNER = String.valueOf((char) 0x201E);
    private static final String SCHLIESSER = String.valueOf((char) 0x201C);

    // ------------------------------------------------------------------ Hilfen (rein, an Gegenproben geprueft)

    static String quelle() throws IOException {
        assertTrue(Files.isRegularFile(QUELLE), "die Anleitung fehlt");
        return Files.readString(QUELLE, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** Ersetzt Umlaute und Eszett durch ae, oe, ue, ss, damit die Stichworte im Quelltext ASCII bleiben. */
    static String ascii(String text) {
        String s = text;
        for (int i = 0; i < UMLAUTE.length; i++) {
            s = s.replace(String.valueOf(UMLAUTE[i]), ERSATZ[i]);
        }
        return s;
    }

    static List<String> ueberschriften(String text) {
        List<String> liste = new ArrayList<>();
        for (String zeile : text.split("\n")) {
            if (zeile.startsWith("## ")) {
                liste.add(ascii(zeile.substring(3).strip()));
            }
        }
        return liste;
    }

    /** Der Text unter der Ueberschrift (gefaltet verglichen) bis zur naechsten Ueberschrift zweiter Ebene. */
    static String abschnitt(String text, String ueberschrift) {
        StringBuilder aus = new StringBuilder();
        boolean drin = false;
        for (String zeile : text.split("\n")) {
            if (zeile.startsWith("## ")) {
                drin = ascii(zeile.substring(3).strip()).equals(ueberschrift);
            } else if (drin) {
                aus.append(zeile).append('\n');
            }
        }
        return aus.toString();
    }

    /** Die nummerierten Punkte ("1. ...") eines Abschnitts samt ihrer Folgezeilen. */
    static Map<Integer, String> punkte(String abschnitt) {
        Map<Integer, StringBuilder> map = new TreeMap<>();
        StringBuilder aktuell = null;
        for (String zeile : abschnitt.split("\n")) {
            Matcher m = Pattern.compile("^(\\d+)\\.\\s.*").matcher(zeile);
            if (m.matches()) {
                aktuell = new StringBuilder();
                map.put(Integer.parseInt(m.group(1)), aktuell);
            }
            if (aktuell != null) {
                aktuell.append(zeile).append('\n');
            }
        }
        Map<Integer, String> aus = new TreeMap<>();
        map.forEach((k, v) -> aus.put(k, v.toString()));
        return aus;
    }

    /** Woerter wie {@code wc -w}: durch Leerraum getrennte Zeichenfolgen der ganzen Datei. */
    static int woerter(String text) {
        String s = text.strip();
        return s.isEmpty() ? 0 : s.split("\\s+").length;
    }

    private static int zaehleWoerter(String satz) {
        int n = 0;
        for (String wort : satz.strip().split("\\s+")) {
            if (wort.codePoints().anyMatch(Character::isLetterOrDigit)) {
                n++;
            }
        }
        return n;
    }

    /** Wortzahl je Satz: Saetze enden an . ! ? vor Leerraum und am Zeilenende; Listenzeichen zaehlen nicht. */
    static List<Integer> satzlaengen(String text) {
        List<Integer> laengen = new ArrayList<>();
        for (String zeile : text.split("\n")) {
            String z = zeile.strip().replaceFirst("^(?:[-*]|\\d+\\.)\\s+", "");
            if (z.isEmpty()) {
                continue;
            }
            for (String satz : z.split("(?<=[.!?])\\s+")) {
                int n = zaehleWoerter(satz);
                if (n > 0) {
                    laengen.add(n);
                }
            }
        }
        return laengen;
    }

    static double durchschnitt(List<Integer> werte) {
        return werte.stream().mapToInt(Integer::intValue).average().orElse(0);
    }

    static List<String> fachwoerter(String text) {
        List<String> treffer = new ArrayList<>();
        for (String wort : FACHWOERTER) {
            Pattern p = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(wort) + "(?![\\p{L}\\p{N}])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            if (p.matcher(text).find()) {
                treffer.add(wort);
            }
        }
        return treffer;
    }

    /** Abkuerzungen, deren erstes Auftreten nicht direkt (auch mit -Anhang) von einer Klammererklaerung gefolgt ist. */
    static List<String> unerklaerteAbkuerzungen(String text) {
        List<String> liste = new ArrayList<>();
        for (String abk : ABKUERZUNGEN) {
            Matcher m = Pattern.compile("(?<![\\p{L}\\p{N}_])" + abk + "(?![\\p{L}\\p{N}_])").matcher(text);
            if (m.find() && !Pattern.compile("^(?:-[\\p{L}\\p{N}]+)*\\s\\(").matcher(text.substring(m.end())).find()) {
                liste.add(abk);
            }
        }
        return liste;
    }

    static List<String> zitate(String text) {
        List<String> liste = new ArrayList<>();
        int von = text.indexOf(OEFFNER);
        while (von >= 0) {
            int bis = text.indexOf(SCHLIESSER, von + 1);
            if (bis < 0) {
                liste.add("(nicht geschlossen)");
                break;
            }
            liste.add(text.substring(von + 1, bis));
            von = text.indexOf(OEFFNER, bis + 1);
        }
        return liste;
    }

    /** Feste Texte des Programms, die Funktionen erzeugen (nur der feste Anfang zaehlt, AK-45). */
    private static List<String> funktionsTexte() {
        return List.of(Texte.zuLang(Sitzung.MAX_ZEICHEN), Texte.antwortZuLang(Sitzung.MAX_ZEICHEN),
                Texte.profilFehlerhaft(2, false), Texte.profilFehlerhaft(10, true),
                Texte.profilGeladen("Name", 3, "abcdefabcdef"), Texte.begriffeAngewendet(3), Texte.begriffeZahl(3),
                Texte.zaehlung(5, 4, 1), Texte.kopiert(2), Texte.nichtZurueckuebersetzt(2), Texte.zuordnung(3));
    }

    /** Ist das Zitat gleich einer Konstante von {@link Texte} oder (ab 8 Zeichen) der feste Anfang einer Funktion? */
    static boolean inTexte(String zitat) throws IllegalAccessException {
        String z = zitat.strip();
        for (Field feld : Texte.class.getDeclaredFields()) {
            if (Modifier.isStatic(feld.getModifiers()) && Modifier.isPublic(feld.getModifiers())
                    && feld.getType() == String.class && ((String) feld.get(null)).strip().equals(z)) {
                return true;
            }
        }
        return z.length() >= 8 && funktionsTexte().stream().anyMatch(s -> s.startsWith(z));
    }

    static List<String> fragen(String pruefliste) {
        List<String> liste = new ArrayList<>();
        for (String zeile : pruefliste.split("\n")) {
            if (zeile.matches("^\\d+\\.\\s.*")) {
                liste.add(zeile.strip());
            }
        }
        return liste;
    }

    /** Fehlende Stichworte (Gross- und Kleinschreibung egal, Umlaute gefaltet, Leerraum und Umbrueche gleich). */
    static List<String> fehlende(String text, List<String> stichworte) {
        String t = ascii(text).replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        List<String> fehlt = new ArrayList<>();
        for (String s : stichworte) {
            if (!t.contains(ascii(s).replaceAll("\\s+", " ").toLowerCase(Locale.ROOT))) {
                fehlt.add(s);
            }
        }
        return fehlt;
    }

    /** Je Meldung der Liste: beginnt mit einem Zitat und nennt dahinter mindestens zwei Saetze. */
    static List<String> meldungenOhneZweiSaetze(String abschnitt) {
        List<String> schlecht = new ArrayList<>();
        int nummer = 0;
        for (String zeile : abschnitt.split("\n")) {
            if (!zeile.startsWith("- ")) {
                continue;
            }
            nummer++;
            int bis = zeile.indexOf(SCHLIESSER);
            if (!zeile.startsWith("- " + OEFFNER) || bis < 0) {
                schlecht.add("Meldung " + nummer + ": beginnt nicht mit einem Zitat");
                continue;
            }
            String rest = zeile.substring(bis + 1).replaceFirst("^[:.\\s]+", "");
            long saetze = Arrays.stream(rest.split("(?<=[.!?])\\s+")).filter(s -> !s.isBlank()).count();
            if (saetze < 2) {
                schlecht.add("Meldung " + nummer + ": nur " + saetze + " Satz hinter dem Zitat");
            }
        }
        return schlecht;
    }

    // ------------------------------------------------------------------ AK-39: Gliederung und Laenge

    @Test
    void gliederung_dieAchtUeberschriftenInDerReihenfolgeVonAk39_unterEinerHauptueberschrift() throws IOException {
        String text = quelle();
        assertEquals(UEBERSCHRIFTEN, ueberschriften(text), "Ueberschriften zweiter Ebene");
        assertTrue(text.startsWith("# "), "Hauptueberschrift");
    }

    @Test
    void hoechstens900Woerter() throws IOException {
        int n = woerter(quelle());
        assertTrue(n <= MAX_WOERTER, "Woerter: " + n);
        assertTrue(n >= 300, "die Anleitung ist nicht leer: " + n);
    }

    // ------------------------------------------------------------------ AK-40: einfache Sprache

    @Test
    void keinFachwort_saetzeImDurchschnittHoechstens20_keinSatzUeber35() throws IOException {
        String text = quelle();
        assertEquals(List.of(), fachwoerter(text), "Fachwoerter");
        List<Integer> laengen = satzlaengen(text);
        assertTrue(laengen.size() >= 40, "Zahl der Saetze: " + laengen.size());
        assertTrue(durchschnitt(laengen) <= MAX_DURCHSCHNITT, "Durchschnitt: " + durchschnitt(laengen));
        int laengster = laengen.stream().mapToInt(Integer::intValue).max().orElse(0);
        assertTrue(laengster <= MAX_SATZ, "laengster Satz: " + laengster + " Woerter");
    }

    @Test
    void jedeAbkuerzungIstBeimErstenAuftretenErklaert() throws IOException {
        String text = quelle();
        assertEquals(List.of(), unerklaerteAbkuerzungen(text), "unerklaerte Abkuerzungen");
        assertTrue(text.contains("KI (") && text.contains("IP-Adressen ("), "die Erklaerungen stehen da");
    }

    // ------------------------------------------------------------------ AK-16: Voraussetzungen

    @Test
    void voraussetzungen_windowsKeinJavaBildschirmKeinNetzLokalerOrdnerUndTresorort() throws IOException {
        String abschnitt = abschnitt(quelle(), "Voraussetzungen");
        // Umgestellt durch installationspaket T-5 (AK-31, AK-32): Java 21, "oder neuer", "JRE" und der winget-Befehl
        // entfallen (die Laufzeit liegt im Paket); neu: Windows 64 Bit, kein Java, keine Installation, keine
        // Administratorrechte. Bildschirm, Netz, lokaler Ordner und Tresorort bleiben.
        List<String> stichworte = List.of("Windows", "64 Bit", "Linux", "nicht unterstuetzt", "kein Java",
                "keine Installation", "Administratorrechte", "Bildschirm", "Netzverbindung",
                "synchronisierten Ordner", "Netzfreigabe", "%LOCALAPPDATA%\\SkillShield");
        assertEquals(List.of(), fehlende(abschnitt, stichworte), "Voraussetzungen");
        String alles = ascii(quelle());
        for (String verboten : List.of("Java 21", "oder neuer", "JRE", "winget", "EclipseAdoptium")) {
            assertFalse(alles.contains(verboten), "veraltet, steht nicht mehr da: " + verboten);
        }
    }

    @Test
    void startUndTresor_nennenSkriptDialogknoepfePasswortlaengeUndVerlust() throws IOException {
        String text = quelle();
        // Umgestellt durch installationspaket T-5 (AK-31): erst entpacken, dann doppelklicken, nicht in der ZIP;
        // "Java 21" und der Installationshinweis entfallen. Der Pfad mit den erlaubten Zeichen steht wegen der Grenze
        // von 900 Woertern nur in Liesmich.txt und in Anleitung-Dateien.txt (geprueft in PaketInhaltIT und
        // DokumenteWiderspruchsfreiTest).
        assertEquals(List.of(), fehlende(abschnitt(text, "Start"), List.of("SkillShield.cmd", "ZIP-Datei zuerst",
                "Alle extrahieren", "doppelklicken", "nicht direkt in der ZIP-Datei", "Sicherheitswarnung",
                "Ansprechpartner")), "Start");
        String tresor = abschnitt(text, "Tresor beim Start");
        assertEquals(List.of(), fehlende(tresor, List.of(Texte.TRESOR_ENTSPERREN_KNOPF, Texte.OHNE_TRESOR_FORTFAHREN,
                "Esc", "mindestens " + ReferenzTresor.MIN_PASSWORT + " Zeichen", "Vergessen Sie das Passwort",
                "verloren", "keine Wiederherstellung", "sperrt sich nicht von selbst")), "Tresor beim Start");
        assertTrue(Texte.PASSWORT_ZU_KURZ.contains("mindestens " + ReferenzTresor.MIN_PASSWORT), "Zahl = Produkt");
    }

    @Test
    void dieFuenfSchritte_nennenDieBedienungMitDenNamenDesProgramms() throws IOException {
        String abschnitt = abschnitt(quelle(), "Die fuenf Schritte");
        assertEquals(List.of(), fehlende(abschnitt, List.of("Text einfuegen", Texte.SCANNEN, "Funde pruefen",
                Texte.MARKIERUNG_HINZUFUEGEN, Texte.FUER_KI_KOPIEREN, Texte.ZURUECKUEBERSETZEN, "Pruefliste")),
                "fuenf Schritte");
        assertEquals(List.of(1, 2, 3, 4, 5), new ArrayList<>(punkte(abschnitt).keySet()),
                "fuenf nummerierte Schritte");
    }

    // ------------------------------------------------------------------ AK-42: die neun Einsatzgrenzen

    /** Stichworte je Punkt (1 bis 9) des Abschnitts "Was das Programm nicht fuer Sie erledigt". */
    static final Map<Integer, List<String>> GRENZEN = Map.of(
            // Angepasst durch personennamen-erkennung T-6 (AK-33 Nr. 2): Namen hinter Anrede oder Stichwort werden
            // erkannt; die Grenze nennt jetzt "ohne Anrede oder Stichwort" und den Fliesstext (vorher Melder,
            // Bearbeiter, Ansprechpartner als Beispiele fuer Namen, die stehen bleiben)
            1, List.of("Namen von Personen", "ohne Anrede oder Stichwort", "Fliesstext"),
            // Angepasst durch telefonnummern-erkennung T-5: Stichwoerter kommen hinzu (AK-36.2), keines entfaellt
            2, List.of("Telefon-", "Fax-", "Mobilnummern", "ohne Stichwort davor", "+49", "0049"),
            3, List.of("Postanschriften", "Geburtsdaten", "Arzt-", "Patienten-", "Praxisnamen", "ICD-10-Codes"),
            // Angepasst durch oracle-passwortluecke T-3 (Kap. 6 Nr. 9): das Oracle-Passwort bei sqlplus mit drei oder
            // mehr Optionen oder in Anfuehrung ist keine Einsatzgrenze mehr (erfasst); es entfallen "sqlplus",
            // "drei oder mehr Optionen" und "Anfuehrungszeichen"
            4, List.of("ohne Stichwort", "nur aus Buchstaben", "nur aus Ziffern"),
            5, List.of("zweiten Stelle", "von Hand markiert", "jedes Vorkommen"),
            6, List.of("Konten, Rollen, Gruppen, Datenbankobjekte und Servernamen", "Profil", "gemerkten Begriffen",
                    "User Id="),
            // Umgestellt durch datei-import-stufe1 T-8 (Plan Kap. 9 Nr. 6, AK-82): Word, Excel und Textdateien gehen
            // jetzt; die neue Anleitung wird genannt. Umgestellt durch datei-import-pdf T-7 (Plan Kap. 11 Nr. 11,
            // AK-67): PDF geht jetzt, nur als Text ("nur Text", siehe Anleitung); Screenshots bleiben nicht
            // unterstuetzt. Jede alte Stichwort-Erwartung bleibt (PDF, Screenshots, Anleitung-Dateien.txt), dazu
            // "nur Text". Umgestellt durch datei-import-screenshots T-14 (Plan Kap. 11 Nr. 13, AK-81, AK-84):
            // Bilder gehen jetzt per Texterkennung, mit Fehlern. "werden nicht bearbeitet" entfaellt (veraltet);
            // "Texterkennung" und "mit Fehlern" kommen hinzu. PDF, Screenshots, Anleitung-Dateien.txt und nur Text
            // bleiben, Punkt 7 hat nicht mehr Woerter als vorher.
            7, List.of("PDF", "Screenshots", "Anleitung-Dateien.txt", "nur Text", "Texterkennung", "mit Fehlern"),
            8, List.of("Win+V", "sperrt nicht von selbst"),
            9, List.of("Nur Windows"));

    @Test
    void einsatzgrenzen_neunPunkteMitIhrenStichworten() throws IOException {
        Map<Integer, String> punkte = punkte(abschnitt(quelle(), "Was das Programm nicht fuer Sie erledigt"));
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9), new ArrayList<>(punkte.keySet()), "neun Punkte");
        for (int i = 1; i <= 9; i++) {
            assertEquals(List.of(), fehlende(punkte.get(i), GRENZEN.get(i)), "Stichworte von Grenze " + i);
        }
        // datei-import-pdf T-7 (AK-67): Punkt 7 hat nicht mehr Woerter als vor dem Feature (13 mit der Nummer)
        assertTrue(woerter(punkte.get(7)) <= 13, "Woerter von Punkt 7: " + woerter(punkte.get(7)));
    }

    // ------------------------------------------------------------------ AK-43: Pruefliste

    // Angepasst durch telefonnummern-erkennung T-5 (AK-36.2): Frage 3 nennt jetzt das Stichwort davor
    // Angepasst durch personennamen-erkennung T-6 (AK-33 Nr. 2): Frage 2 fragt auch nach Namen ohne Ausloeser
    static final List<String> PRUEFLISTE = List.of("ganzen Text",
            "Stehen noch Namen von Personen darin, auch ohne Anrede oder Stichwort davor?",
            "Stehen noch Telefonnummern darin, die ohne Stichwort davor stehen?",
            "Passwoerter, Zugangsdaten oder Schluessel", "ohne Stichwort", "noch einmal im Klartext",
            "Rufnummer, Anschrift oder Kennung", "nur ich kenne");

    @Test
    void pruefliste_hoechstensAchtFragen_mitDenStichwortenAusAk43() throws IOException {
        String abschnitt = abschnitt(quelle(), "Pruefliste vor dem Weitergeben");
        List<String> fragen = fragen(abschnitt);
        assertTrue(fragen.size() >= 6 && fragen.size() <= MAX_FRAGEN, "Zahl der Fragen: " + fragen.size());
        for (String frage : fragen) {
            assertTrue(frage.endsWith("?"), "jede Frage endet mit einem Fragezeichen");
        }
        assertEquals(List.of(), fehlende(String.join("\n", fragen), PRUEFLISTE), "Stichworte der Pruefliste");
        assertTrue(abschnitt.contains(Texte.FUER_KI_KOPIEREN), "sie steht vor \"Fuer KI kopieren\"");
    }

    // ------------------------------------------------------------------ AK-45: Meldungen

    /** Die Meldungen, die AK-45 mindestens verlangt, wie sie das Programm zeigt (P-1: Text zu lang wortgleich). */
    private static List<String> pflichtMeldungen() {
        return List.of(Texte.PASSWORT_FALSCH, Texte.TRESOR_NICHT_LESBAR, "Profil fehlerhaft, Scan gesperrt",
                Texte.SCAN_OHNE_BEGRIFFE, Texte.NICHTS_GEMERKT.strip(), Texte.NICHT_ZURUECKUEBERSETZT,
                Texte.zuLang(Sitzung.MAX_ZEICHEN));
    }

    @Test
    void jedesZitatDerAnleitungStehtWortgleichInTexte_undAk45NenntDieSiebenMeldungen() throws Exception {
        String text = quelle();
        List<String> falsch = new ArrayList<>();
        List<String> zitate = zitate(text);
        for (String zitat : zitate) {
            if (!inTexte(zitat)) {
                falsch.add(zitat);
            }
        }
        assertEquals(List.of(), falsch, "Zitate, die es im Programm nicht gibt");
        assertTrue(zitate.size() >= 15, "Zahl der Zitate: " + zitate.size());

        List<String> meldungen = zitate(abschnitt(text, "Haeufige Meldungen"));
        for (String pflicht : pflichtMeldungen()) {
            assertTrue(meldungen.contains(pflicht), "Pflichtmeldung fehlt im Abschnitt Haeufige Meldungen");
        }
        assertTrue(Texte.profilFehlerhaft(2, false).startsWith("Profil fehlerhaft, Scan gesperrt"), "Anfang gleich");
        assertEquals(List.of(), meldungenOhneZweiSaetze(abschnitt(text, "Haeufige Meldungen")),
                "jede Meldung sagt, was passiert ist und was zu tun ist");
    }

    @Test
    void fragenAnDenAnsprechpartner_stehtAlsPlatzhalterDa() throws IOException {
        String abschnitt = abschnitt(quelle(), "Fragen");
        assertTrue(abschnitt.contains("[Name oder Postfach des Ansprechpartners hier eintragen]"), "Platzhalter");
        // Erweitert durch datei-import-stufe1 T-8: "Anleitung-Dateien.txt" kommt hinzu
        assertEquals(List.of(), fehlende(abschnitt, List.of("Anleitung-Tresor.txt", "Anleitung-Eigene-Begriffe.txt",
                "Anleitung-Profil-fuer-Administratoren.txt", "Anleitung-Dateien.txt", "Originaltext")), "Fragen");
    }

    // ------------------------------------------------------------------ AK-12 am Quelltext der Anleitung

    @Test
    void keinPflichtwertUndKeineTicketzeileInDerAnleitung() throws IOException {
        String text = quelle();
        List<String> pflicht = ReferenzTicketStand.PFLICHT_SCHUTZ;
        for (int i = 0; i < pflicht.size(); i++) {
            assertFalse(text.contains(pflicht.get(i)), "Pflichtwert " + i + " steht in der Anleitung");
        }
        List<String> zeilen = ReferenzTicketStand.ticket().lines().map(String::strip).filter(z -> z.length() >= 20)
                .toList();
        assertTrue(zeilen.size() >= 8, "das Referenz-Ticket hat Zeilen ab 20 Zeichen");
        for (int i = 0; i < zeilen.size(); i++) {
            assertFalse(text.contains(zeilen.get(i)), "Zeile " + i + " des Referenz-Tickets steht in der Anleitung");
        }
    }

    // ------------------------------------------------------------------ Gegenproben: jede Pruefung schlaegt an

    @Test
    void gegenprobe_zuVieleWoerter_einFachwort_einLangerSatz() {
        assertEquals(901, woerter("wort ".repeat(901)));
        assertTrue(woerter("wort ".repeat(901)) > MAX_WOERTER);
        assertEquals(900, woerter("wort ".repeat(900)));

        assertEquals(List.of("Hash"), fachwoerter("Der Hash steht hier."));
        assertEquals(List.of("Thread"), fachwoerter("ein thread"));
        assertEquals(List.of(), fachwoerter("Ein Hashtag und eine Hashtabelle."), "nur ganze Woerter");

        String lang = "wort ".repeat(36).strip() + ".";
        assertEquals(List.of(36), satzlaengen(lang));
        assertTrue(satzlaengen(lang).get(0) > MAX_SATZ);
        assertEquals(List.of(35), satzlaengen("wort ".repeat(35).strip() + "."));
        assertEquals(List.of(2, 3), satzlaengen("Ein Satz. Noch ein Satz!"), "Satzende an Punkt und Ausrufezeichen");
        assertEquals(List.of(2), satzlaengen("- Liste hier"), "Listenzeichen zaehlt nicht");
        // Durchschnitt: ein einziger Riesensatz zieht den Durchschnitt ueber die Grenze
        assertTrue(durchschnitt(satzlaengen("wort ".repeat(45).strip() + ". Kurz.")) > MAX_DURCHSCHNITT);
        assertTrue(durchschnitt(satzlaengen("Ein kurzer Satz. Noch einer.")) <= MAX_DURCHSCHNITT);
    }

    @Test
    void gegenprobe_unerklaerteAbkuerzung_imErstenAuftreten() {
        assertEquals(List.of("KI"), unerklaerteAbkuerzungen("Eine KI hilft."));
        assertEquals(List.of("KI"), unerklaerteAbkuerzungen("Die KI hilft. Dann KI (Kuerzel) hilft."),
                "erstes Auftreten zaehlt");
        assertEquals(List.of(), unerklaerteAbkuerzungen("Eine KI (kuenstliche Intelligenz) hilft. Die KI auch."));
        assertEquals(List.of(), unerklaerteAbkuerzungen("Die IP-Adressen (Nummern) sind da."), "mit -Anhang");
        assertEquals(List.of(), unerklaerteAbkuerzungen("Die ICD-10-Codes (Schluessel) sind da."),
                "mit Zahl und -Anhang");
        assertEquals(List.of("IP"), unerklaerteAbkuerzungen("Die IP-Adressen sind da."));
        assertEquals(List.of(), unerklaerteAbkuerzungen("Der Platzhalter [[IP_1]] steht da."), "IP_1 ist kein IP");
        assertEquals(List.of("URL", "UNC"), unerklaerteAbkuerzungen("Eine URL und ein UNC-Pfad."));
        assertEquals(List.of(), unerklaerteAbkuerzungen("Kein Kuerzel hier, auch nicht KIND oder SKI."));
    }

    @Test
    void gegenprobe_ueberschriftenReihenfolgeFragenUndZitate() throws Exception {
        List<String> vertauscht = new ArrayList<>(UEBERSCHRIFTEN);
        vertauscht.add(1, vertauscht.remove(2));
        String text = "# T\n\n" + String.join("\n\n", vertauscht.stream().map(u -> "## " + u).toList());
        assertEquals(vertauscht, ueberschriften(text));
        assertFalse(UEBERSCHRIFTEN.equals(ueberschriften(text)), "vertauschte Reihenfolge faellt auf");
        assertEquals(List.of("Start"), ueberschriften("## " + "Start" + "\n### Unter\n"), "nur zweite Ebene");
        assertEquals("a\nb\n", abschnitt("## Start\na\nb\n## Fragen\nc\n", "Start"));

        String neun = "1. a?\n2. a?\n3. a?\n4. a?\n5. a?\n6. a?\n7. a?\n8. a?\n9. a?\n";
        assertEquals(9, fragen(neun).size());
        assertTrue(fragen(neun).size() > MAX_FRAGEN);
        assertEquals(8, fragen(neun.replace("9. a?\n", "Text\n")).size());

        String eingabeZuLang = OEFFNER + "Eingabe zu lang" + SCHLIESSER;
        assertEquals(List.of("Eingabe zu lang"), zitate(eingabeZuLang));
        assertFalse(inTexte("Eingabe zu lang"), "den Text gibt es im Programm nicht");
        assertFalse(inTexte("Passwort falsch."), "nur ein Teil einer Konstante ist kein Treffer");
        assertFalse(inTexte("Scan"), "zu kurz fuer einen Anfang");
        assertTrue(inTexte("Passwort falsch oder Tresordatei ver" + (char) 0xE4 + "ndert."));
        assertTrue(inTexte("Profil fehlerhaft, Scan gesperrt"), "fester Anfang einer Funktion");
        assertTrue(inTexte(Texte.zuLang(Sitzung.MAX_ZEICHEN)), "Funktionstext");
        assertTrue(inTexte("Nichts gemerkt."), "Konstante mit fuehrendem Leerzeichen");
        assertEquals(List.of("(nicht geschlossen)"), zitate(OEFFNER + "offen"));
    }

    @Test
    void gegenprobe_meldungMitNurEinemSatz_undFehlendeStichworte() {
        String gut = "- " + OEFFNER + "A b." + SCHLIESSER + " Erster Satz. Zweiter Satz.\n";
        assertEquals(List.of(), meldungenOhneZweiSaetze(gut));
        assertEquals(1, meldungenOhneZweiSaetze("- " + OEFFNER + "A b." + SCHLIESSER + " Nur ein Satz.\n").size());
        assertEquals(1, meldungenOhneZweiSaetze("- Ohne Zitat. Zwei. Saetze.\n").size());
        assertEquals(List.of("Telefon-"), fehlende("Fax- und Mobilnummern", List.of("Telefon-", "Fax-")));
        assertEquals(List.of(), fehlende("Anf" + (char) 0xFC + "hrungszeichen",
                List.of("Anf" + (char) 0xFC + "hrung")));
        assertEquals(List.of(), fehlende("Anf" + (char) 0xFC + "hrungszeichen", List.of("Anfuehrungszeichen")),
                "Umlaute werden gefaltet");
        assertEquals(List.of(), fehlende("NUR WINDOWS", List.of("Nur Windows")), "Gross und klein egal");
        assertEquals(List.of(), fehlende("Nur\n  Windows", List.of("Nur Windows")), "Umbrueche und Leerraum egal");
        assertEquals(Map.of(1, "1. a\n x\n", 2, "2. b\n"), punkte("Vorspann\n1. a\n x\n2. b\n"));
    }
}
