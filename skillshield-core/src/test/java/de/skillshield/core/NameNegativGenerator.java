package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Negativ-Generator (Plan personennamen-erkennung, Kapitel 7.3, T-2; Anforderung AK-21): zwei Laeufe zu je 100 000
 * Saetzen, in denen kein Fund dieses Features entstehen darf.
 * <ol>
 * <li>{@link #wortlauf()}: Saetze aus der Wortliste ({@code name/wortliste.txt}) mit Zahlen, Versionen, Daten,
 * Uhrzeiten, Ticket-, Incident- und Change-Nummern, IP-Adressen, Hosts, Pfaden, E-Mail-Adressen, Konten und
 * erfundenen Namen (aus {@link SynthetischeNamen}) <b>ohne</b> Ausloeser; sechs Arten.</li>
 * <li>{@link #verletztlauf()}: ein Ausloeser aus D-4 bis D-7 in <b>verletzter</b> Form; 13 Arten (kleines Wort, Zahl,
 * Kennung, nur Grossbuchstaben, innerer Grossbuchstabe, Wort der Ausnahmeliste, Rechtsform, Wortteil, Zeilenumbruch
 * dazwischen, Doppelpunkt fehlt, Satzzeichen fehlt bei der Begruessung, Begruessung oder Verabschiedung nicht am
 * Zeilenanfang, ungueltige Namenszeile der Verabschiedung).</li>
 * </ol>
 * <b>Rahmen.</b> Ein Satz kann eine vorangehende Zeile aus der Wortliste haben; hinter der Verletzung steht nur ein
 * Rahmen, der mit Satzzeichen (nie Komma oder Ausrufezeichen), Zeilenende oder kleingeschriebenem Wort beginnt, damit
 * die Verletzung nicht durch den Rahmen aufgehoben wird. Der Wortlauf enthaelt nirgends einen Ausloeser (der Test
 * prueft das mit der Ausloeserliste des Waechters).
 *
 * <p>Jeder Lauf ist deterministisch (fester Seed); ein kurzer Lauf ist Praefix des laengeren. Eingefroren ab
 * Abnahme T-2 samt Seeds, Listen und Reihenfolge der Zufallsaufrufe (die Siegel in {@code NameGeneratorTest}
 * sichern das).
 */
final class NameNegativGenerator {

    static final long SEED_WORT = 20261221L;
    static final long SEED_VERLETZT = 20261222L;

    /** Zahl der Texte je Lauf (AK-21). */
    static final int ANZAHL = 100_000;

    /** Zahl der ersten Texte, ueber die das kurze Siegel gebildet wird. */
    static final int SIEGEL_ANZAHL = 1000;

    /** Arten des Wortlaufs. */
    static final int W_WORTFOLGE = 0;
    static final int W_ZAHLEN = 1;
    static final int W_NETZ = 2;
    static final int W_NAMEN = 3;
    static final int W_NAMENLISTE = 4;
    static final int W_MISCH = 5;
    static final int W_ARTEN = 6;

    /** Arten des Verletzt-Laufs. */
    static final int V_KLEIN = 0;
    static final int V_ZAHL = 1;
    static final int V_KENNUNG = 2;
    static final int V_GROSS = 3;
    static final int V_INNEN = 4;
    static final int V_AUSNAHME = 5;
    static final int V_RECHTSFORM = 6;
    static final int V_WORTTEIL = 7;
    static final int V_UMBRUCH = 8;
    static final int V_OHNE_DOPPELPUNKT = 9;
    static final int V_OHNE_SATZZEICHEN = 10;
    static final int V_NICHT_ZEILENANFANG = 11;
    static final int V_SIGNATURZEILE = 12;
    static final int V_ARTEN = 13;

    /** Ein Lauf mit der Zahl der Saetze je Art. */
    record Lauf(List<String> texte, int[] jeArt) {

        /** Nur Zahlen, nie ein Text. */
        @Override
        public String toString() {
            return "Lauf[texte=" + texte.size() + "]";
        }
    }

    private static final String UE = String.valueOf((char) 0xFC);
    private static final List<String> WOERTER = NamePruefstand.wortliste();
    private static final List<String> ANREDEN = List.of("Herr", "Herrn", "Hr.", "Frau", "Fr.", "Dr.", "Prof.");
    private static final List<String> KOLLEGEN = List.of("Kollege", "Kollegin");
    private static final List<String> RECHTSFORMEN = List.of("GmbH", "AG", "KG", "mbH", "eG", "e. V.", "e.V.", "OHG",
            "UG", "Co.");
    private static final List<String> KLEIN = List.of("der", "und", "unbekannt", "niemand", "anonym", "hand",
            "skript", "dritten", "kunden", "gilt", "ist", "wird", "hat", "bitte", "tkrueger", "jdoe2", "zusammen",
            "unknown");
    private static final List<String> SATZ_NACH = List.of("", "", ".", ";", " hat angerufen.", " ist erreichbar",
            " und weiter", ")", "\n", "\r\nweiter im Text", " (Test)");
    private static final List<String> NAMENSZEILEN_FALSCH = List.of("Ihr Helpdesk", "Support-Team", "IT-Betrieb",
            "vom Team", "4711", "Euer Support", "aus dem Rechenzentrum");

    private NameNegativGenerator() {
    }

    /** Die Wortliste (Dateireihenfolge). */
    static List<String> woerter() {
        return WOERTER;
    }

    // ------------------------------------------------------------------ Zufallsbausteine

    private static <T> T wahl(List<T> liste, Random r) {
        return liste.get(r.nextInt(liste.size()));
    }

    private static String wort(Random r) {
        return wahl(WOERTER, r);
    }

    private static String klein(Random r) {
        return wort(r).toLowerCase(Locale.ROOT);
    }

    private static String ziffern(Random r, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append((char) ('0' + r.nextInt(10)));
        }
        return sb.toString();
    }

    private static String woerterSatz(Random r, int min, int spanne) {
        int n = min + r.nextInt(spanne);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(wort(r));
        }
        return sb.toString();
    }

    private static String umbruch(Random r) {
        return wahl(List.of("\n", "\r\n", "\r"), r);
    }

    private static String name(Random r) {
        switch (r.nextInt(6)) {
            case 0:
                return SynthetischeNamen.vorname(r);
            case 1:
                return SynthetischeNamen.nachname(r);
            case 2:
                return SynthetischeNamen.folge(r);
            case 3:
                return SynthetischeNamen.doppelname(r);
            case 4:
                return SynthetischeNamen.folgeMitPartikel(r);
            default:
                return SynthetischeNamen.folgeMitInitiale(r);
        }
    }

    private static String nachname(Random r) {
        return SynthetischeNamen.nachname(r);
    }

    private static String zahl(Random r) {
        switch (r.nextInt(8)) {
            case 0:
                return ziffern(r, 4);
            case 1:
                return (1 + r.nextInt(9)) + "." + r.nextInt(20);
            case 2:
                return String.format("%02d.%02d.%d", 1 + r.nextInt(28), 1 + r.nextInt(12), 2020 + r.nextInt(8));
            case 3:
                return String.format("%02d:%02d", r.nextInt(24), r.nextInt(60));
            case 4:
                return "#" + ziffern(r, 5);
            case 5:
                return String.format("%d-%02d-%02d", 2020 + r.nextInt(8), 1 + r.nextInt(12), 1 + r.nextInt(28));
            case 6:
                return "v" + (1 + r.nextInt(9)) + "." + r.nextInt(10) + "." + r.nextInt(10);
            default:
                return String.valueOf(1 + r.nextInt(99));
        }
    }

    private static String kennungNummer(Random r) {
        return wahl(List.of("INC", "CHG", "REQ", "PRB", "TASK"), r) + ziffern(r, 7);
    }

    private static String ip(Random r) {
        String netz = wahl(List.of("192.0.2.", "198.51.100.", "203.0.113."), r);
        return netz + (1 + r.nextInt(250));
    }

    private static String netzwert(Random r) {
        switch (r.nextInt(7)) {
            case 0:
                return ip(r);
            case 1:
                return "srv-" + klein(r) + ziffern(r, 2) + ".kv-beispiel.example";
            case 2:
                return "C:\\Daten\\" + wort(r) + "\\" + klein(r) + ".log";
            case 3:
                return "/var/log/" + klein(r) + "/" + klein(r) + ".log";
            case 4:
                return klein(r) + "." + klein(r) + "@kv-beispiel.example";
            case 5:
                return "KVBSP\\" + klein(r) + ziffern(r, 1);
            default:
                return "https://wiki.kv-beispiel.example/" + wort(r) + "/" + wort(r);
        }
    }

    private static String ende(Random r) {
        return wahl(List.of(".", ".", "", "!", "?", ";"), r);
    }

    // ------------------------------------------------------------------ Wortlauf

    /** Der volle Wortlauf mit {@link #SEED_WORT} und {@link #ANZAHL} Saetzen. */
    static Lauf wortlauf() {
        return wortlauf(SEED_WORT, ANZAHL);
    }

    /** Ein Wortlauf mit {@code anzahl} Saetzen; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf wortlauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<String> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[W_ARTEN];
        for (int i = 0; i < anzahl; i++) {
            int art = r.nextInt(W_ARTEN);
            texte.add(wortsatz(art, r));
            jeArt[art]++;
        }
        return new Lauf(List.copyOf(texte), jeArt);
    }

    private static String wortsatz(int art, Random r) {
        switch (art) {
            case W_WORTFOLGE:
                return woerterSatz(r, 3, 7) + ende(r);
            case W_ZAHLEN:
                return woerterSatz(r, 1, 3) + " " + zahl(r) + " " + wahl(List.of(kennungNummer(r), zahl(r)), r) + " "
                        + woerterSatz(r, 1, 3) + ende(r);
            case W_NETZ:
                return woerterSatz(r, 1, 3) + " " + netzwert(r) + " " + woerterSatz(r, 1, 3) + ende(r);
            case W_NAMEN:
                return namenSatz(r);
            case W_NAMENLISTE:
                return namenListe(r);
            default:
                return wortsatz(r.nextInt(5), r) + " " + wortsatz(r.nextInt(5), r);
        }
    }

    private static String namenSatz(Random r) {
        String n = name(r);
        switch (r.nextInt(8)) {
            case 0:
                return "Die Datei von " + n + " fehlt.";
            case 1:
                return n + " hat sich ausgesperrt.";
            case 2:
                return "Das Konto von " + n + " ist gesperrt.";
            case 3:
                return "Nach R" + UE + "cksprache mit " + n + " wurde der Zugang freigeschaltet.";
            case 4:
                return "Der Termin mit " + n + " wurde verschoben.";
            case 5:
                return "Von " + n + " kam keine R" + UE + "ckmeldung.";
            case 6:
                return woerterSatz(r, 1, 3) + " " + n + " " + woerterSatz(r, 1, 3) + ende(r);
            default:
                return n + ", " + name(r);
        }
    }

    private static String namenListe(Random r) {
        switch (r.nextInt(4)) {
            case 0:
                return name(r) + " | " + name(r) + " | " + name(r);
            case 1:
                return name(r) + "; " + name(r) + "; " + name(r);
            case 2:
                return "Teilnehmer" + umbruch(r) + name(r) + umbruch(r) + name(r);
            default:
                return nachname(r) + ", " + SynthetischeNamen.vorname(r) + " und " + name(r);
        }
    }

    // ------------------------------------------------------------------ Verletzt-Lauf

    /** Der volle Verletzt-Lauf mit {@link #SEED_VERLETZT} und {@link #ANZAHL} Saetzen. */
    static Lauf verletztlauf() {
        return verletztlauf(SEED_VERLETZT, ANZAHL);
    }

    /** Ein Verletzt-Lauf mit {@code anzahl} Saetzen; ein kurzer Lauf ist Praefix des laengeren. */
    static Lauf verletztlauf(long seed, int anzahl) {
        Random r = new Random(seed);
        List<String> texte = new ArrayList<>(anzahl);
        int[] jeArt = new int[V_ARTEN];
        for (int i = 0; i < anzahl; i++) {
            int art = r.nextInt(V_ARTEN);
            String vor = r.nextBoolean() ? "" : woerterSatz(r, 2, 4) + "." + umbruch(r);
            String nach = wahl(SATZ_NACH, r);
            texte.add(vor + verletzung(art, r) + nach);
            jeArt[art]++;
        }
        return new Lauf(List.copyOf(texte), jeArt);
    }

    /** Ein Ausloeser, hinter dem der Name folgt (Anrede, Kollege, Rollenwort mit Doppelpunkt, "von"-Form). */
    private static String inline(Random r) {
        switch (r.nextInt(4)) {
            case 0:
                return wahl(ANREDEN, r) + " ";
            case 1:
                return wahl(KOLLEGEN, r) + " ";
            case 2:
                return wahl(NamePositivKorpus.ROLLENWOERTER, r) + wahl(List.of(": ", ": ", " = ", ":", ":\t"), r);
            default:
                return wahl(NamePositivKorpus.VON_FORMEN, r) + " ";
        }
    }

    private static String formel(Random r) {
        return NamePruefstand.u(wahl(NamePositivKorpus.VERABSCHIEDUNGEN, r));
    }

    private static String gruss(Random r) {
        return wahl(NamePositivKorpus.BEGRUESSUNGEN, r);
    }

    private static String verletzung(int art, Random r) {
        switch (art) {
            case V_KLEIN:
                return kleinVerletzung(r);
            case V_ZAHL:
                return zahlVerletzung(r);
            case V_KENNUNG:
                return kennungVerletzung(r);
            case V_GROSS:
                return grossVerletzung(r);
            case V_INNEN:
                return innenVerletzung(r);
            case V_AUSNAHME:
                return ausnahmeVerletzung(r);
            case V_RECHTSFORM:
                return inline(r) + name(r) + " " + wahl(RECHTSFORMEN, r);
            case V_WORTTEIL:
                return worttei(r);
            case V_UMBRUCH:
                return umbruchVerletzung(r);
            case V_OHNE_DOPPELPUNKT:
                return ohneDoppelpunkt(r);
            case V_OHNE_SATZZEICHEN:
                return gruss(r) + " " + name(r) + wahl(List.of("", "", " ", ".", ";", " wie geht", ":"), r);
            case V_NICHT_ZEILENANFANG:
                return nichtZeilenanfang(r);
            default:
                return signaturZeile(r);
        }
    }

    private static String kleinVerletzung(Random r) {
        switch (r.nextInt(3)) {
            case 0:
                return inline(r) + wahl(KLEIN, r);
            case 1:
                return gruss(r) + " " + wahl(List.of("zusammen", "allerseits", "alle"), r)
                        + wahl(List.of(",", "!"), r);
            default:
                return formel(r) + wahl(List.of(" aus dem Rechenzentrum", " an alle", " vom Team"), r);
        }
    }

    private static String zahlVerletzung(Random r) {
        String z = wahl(List.of(zahl(r), kennungNummer(r)), r);
        switch (r.nextInt(3)) {
            case 0:
                return inline(r) + z;
            case 1:
                return gruss(r) + " " + z + wahl(List.of(",", "!"), r);
            default:
                return formel(r) + wahl(List.of(" ", "\n"), r) + z;
        }
    }

    private static String kennungVerletzung(Random r) {
        String n = nachname(r);
        String k = switch (r.nextInt(7)) {
            case 0 -> n + "_" + (1 + r.nextInt(9));
            case 1 -> n + "@kv-beispiel.example";
            case 2 -> n + ".pdf";
            case 3 -> n + (1 + r.nextInt(99));
            case 4 -> kennungNummer(r);
            case 5 -> "ABC-" + ziffern(r, 5);
            default -> n + "-" + (1 + r.nextInt(9));
        };
        if (r.nextInt(4) == 0) {
            return gruss(r) + " " + k + wahl(List.of(",", "!"), r);
        }
        return inline(r) + k;
    }

    private static String grossVerletzung(Random r) {
        String g = r.nextBoolean() ? nachname(r).toUpperCase(Locale.ROOT) : wahl(List.of("AB", "IT", "KVBSP", "SQL",
                "INC", "XYZ"), r);
        if (r.nextInt(4) == 0) {
            return gruss(r) + " " + g + wahl(List.of(",", "!"), r);
        }
        return inline(r) + g;
    }

    private static String innenVerletzung(Random r) {
        String k;
        if (r.nextBoolean()) {
            String e = SynthetischeNamen.ENDUNGEN.get(r.nextInt(SynthetischeNamen.ENDUNGEN.size()));
            k = SynthetischeNamen.VORSILBEN.get(r.nextInt(SynthetischeNamen.VORSILBEN.size()))
                    + Character.toUpperCase(e.charAt(0)) + e.substring(1);
        } else {
            k = wahl(List.of("SharePoint", "PowerShell", "OneDrive", "ServiceNow", "GitLab", "PostgreSQL", "VMware",
                    "ArvisPro", "TeamViewer", "OpenVPN"), r);
        }
        if (r.nextInt(4) == 0) {
            return gruss(r) + " " + k + wahl(List.of(",", "!"), r);
        }
        return inline(r) + k;
    }

    private static String ausnahmeVerletzung(Random r) {
        String w = wahl(NamePruefstand.AUSNAHMEN, r);
        if (r.nextInt(3) == 0) {
            return gruss(r) + " " + w + wahl(List.of(",", "!"), r);
        }
        if (r.nextInt(4) == 0) {
            return formel(r) + "\n" + w;
        }
        return inline(r) + w;
    }

    private static String worttei(Random r) {
        String n = name(r);
        switch (r.nextInt(9)) {
            case 0:
                return "x" + wahl(ANREDEN, r) + " " + n;
            case 1:
                return "Herrmann " + n;
            case 2:
                return "Herrschaft " + n;
            case 3:
                return "Frauenhofer " + n;
            case 4:
                return "Kollegen " + n;
            case 5:
                return wahl(NamePositivKorpus.ROLLENWOERTER, r).split(" ")[0]
                        + wahl(List.of("liste", "-Konto", "nummer", "typ", "-ID"), r) + ": " + n;
            case 6:
                return wahl(List.of("gemeldet von", "erstellt von", "bearbeitet von", "angelegt von"), r) + n;
            case 7:
                return "Hallo" + wahl(List.of("x", "n", "-", "_"), r) + " " + n + ",";
            default:
                return wahl(List.of("Haus-", "Nach-", "Ex-"), r) + wahl(ANREDEN, r) + " " + n;
        }
    }

    private static String umbruchVerletzung(Random r) {
        String n = name(r);
        String u = umbruch(r);
        switch (r.nextInt(5)) {
            case 0:
                return wahl(ANREDEN, r) + u + n;
            case 1:
                return wahl(KOLLEGEN, r) + u + n;
            case 2:
                return wahl(NamePositivKorpus.ROLLENWOERTER, r) + ":" + u + n;
            case 3:
                return wahl(NamePositivKorpus.VON_FORMEN, r) + u + n;
            default:
                return gruss(r) + u + n + ",";
        }
    }

    private static String ohneDoppelpunkt(Random r) {
        String n = name(r);
        String rolle = wahl(NamePositivKorpus.ROLLENWOERTER, r);
        switch (r.nextInt(6)) {
            case 0:
                return rolle + " " + n;
            case 1:
                return rolle + " war " + n;
            case 2:
                return rolle + " - " + n;
            case 3:
                return rolle + ", " + n;
            case 4:
                return rolle + "\t: " + n;
            default:
                return wahl(List.of("Betroffen", "Kontakt", "Verantwortlich", "Benutzer", "Zust" + UE
                        + "ndig"), r) + ": " + n;
        }
    }

    private static String nichtZeilenanfang(Random r) {
        String vor = woerterSatz(r, 1, 3) + " ";
        if (r.nextBoolean()) {
            return vor + gruss(r) + " " + name(r) + wahl(List.of(",", "!"), r);
        }
        return vor + formel(r) + " " + name(r);
    }

    private static String signaturZeile(Random r) {
        String f = formel(r);
        String n = name(r);
        switch (r.nextInt(9)) {
            case 0:
                return f + "\n" + wahl(NAMENSZEILEN_FALSCH, r);
            case 1:
                return f + "\n" + n + ", IT-Betrieb";
            case 2:
                return f + "\n" + n + " " + (1000 + r.nextInt(9000));
            case 3:
                return f + "\n" + SynthetischeNamen.folge(r) + " " + SynthetischeNamen.nachname(r);
            case 4:
                return f + "\n\n\n" + n;
            case 5:
                return f + " aus dem Rechenzentrum";
            case 6:
                return f + "\n" + n + " und Team";
            case 7:
                return f + "\nDein " + nachname(r);
            default:
                return f + "\n(" + n + ")";
        }
    }
}
