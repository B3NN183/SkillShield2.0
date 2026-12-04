package de.skillshield.core.profil;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/**
 * Zentrale Testdaten des Features eigene-begriffe (Plan Kapitel 7.3, T-2): Inhalt E1 als Bytefolge, die Begriffssaetze
 * mit 10 und 500 Begriffen, die Marke und der Baustein, der aus Begriffen die kanonischen Bytes eines Eintrags
 * {@code begriffe} baut. Alle Woerter sind erfunden. Die Klasse liegt im Test-JAR des Kerns; auch die Tests der
 * Oberflaeche nutzen sie. Sie ist ab Abnahme von T-2 eingefroren (Plan, Kapitel 6.2).
 *
 * <p>Der Baustein {@link #inhalt(List)} ist eine eigene Schreibweise der kanonischen Form (Plan 1.3) und benutzt
 * nichts aus dem Produkt: je Typ ein Abschnitt, Abschnitte nach Typname aufsteigend ({@code String.compareTo}), je
 * Abschnitt {@code anzeige}, {@code stufe = sicher}, {@code schreibweise = egal} und je Begriff eine Zeile
 * {@code wort = ...} in Merkreihenfolge, UTF-8 ohne BOM, Zeilenende LF. Die Anzeige eines Abschnitts ist die der
 * ersten Eintragung des Typs.
 *
 * <p>Die drei Ticket-Woerter ({@link #TICKETWOERTER}) stehen nur gezielt in {@link #satz500()} und im 10er-Satz
 * (Nachtrag zu T-1, Punkt 4); {@link #satz500OhneTicketwoerter()} enthaelt sie nicht und ist der Satz fuer alle
 * Pruefungen, in denen kein Fund erwartet wird. Keines der 500 Woerter steht in einem Korpus oder in der Liste der
 * unveraenderten Woerter des Referenz-Tickets (AK-55 Punkt 4); das belegt {@code BegriffePruefstandTest}.
 */
public final class EigeneBegriffeTestdaten {

    /** Die Marke: steht nur im Testcode und darf in keiner Meldung und keinem {@code toString()} vorkommen. */
    public static final String MARKE = "BegriffMarke7Q";

    /** Die Quelle der Funde aus eigenen Begriffen (Plan 1.5). */
    public static final String QUELLE = "eigener-begriff";

    /** Die drei Woerter des Referenz-Tickets (Anforderung AK-55). */
    public static final List<String> TICKETWOERTER = List.of("ArvisPro", "SRV-APP07", "svc_abr_export");

    /** Der Begriff der Grenzlast-Eingabe mit einem Begriff je 100 Zeichen: genau zwoelf Zeichen. */
    public static final String GRENZLAST_BEGRIFF = "Kupferlotse7";

    /** Seed der erfundenen Silbenwoerter des 500er-Satzes. */
    public static final long SEED_SATZ500 = 20261208L;

    /** Eine Art: Typname und Anzeigename (Anforderung D-5). */
    public record Art(String typ, String anzeige) {
        @Override
        public String toString() {
            return "Art";
        }
    }

    public static final Art PROGRAMM = new Art("PROGRAMM", "Programm");
    public static final Art HOST = new Art("HOST", "Server");
    public static final Art KONTO = new Art("KONTO", "Konto");
    public static final Art PROJEKT = new Art("PROJEKT", "Projekt");
    public static final Art BEGRIFF = new Art("BEGRIFF", "Sonstiger Begriff");
    /** Ein Typ des Admin-Profils B (nicht zu den festen Arten gehoerig). */
    public static final Art ROLLE = new Art("ROLLE", "Rolle");

    /** Ein Eintrag: Wort und Art. {@code toString()} nennt keinen Inhalt. */
    public record Eintrag(String wort, Art art) {
        @Override
        public String toString() {
            return "Eintrag";
        }
    }

    /** Kopf der kanonischen Form. */
    public static final String KOPF = "profil-version = 1\nprofil-name = Eigene Begriffe\n";

    /** Inhalt E1 der Anforderung: ArvisPro als Programm und SRV-APP07 als Server. */
    private static final String E1_TEXT = KOPF
            + "[HOST]\nanzeige = Server\nstufe = sicher\nschreibweise = egal\nwort = SRV-APP07\n"
            + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = ArvisPro\n";

    private EigeneBegriffeTestdaten() {
    }

    // ------------------------------------------------------------------ Bausteine

    /** UTF-8-Bytes eines Textes. */
    public static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Die kanonischen Bytes eines Eintrags {@code begriffe} zu den Begriffen (Klassenbeschreibung). */
    public static byte[] inhalt(List<Eintrag> eintraege) {
        return utf8(inhaltText(eintraege));
    }

    /** Wie {@link #inhalt(List)}, als Text. */
    public static String inhaltText(List<Eintrag> eintraege) {
        TreeMap<String, List<Eintrag>> jeTyp = new TreeMap<>();
        for (Eintrag e : eintraege) {
            jeTyp.computeIfAbsent(e.art().typ(), k -> new ArrayList<>()).add(e);
        }
        StringBuilder b = new StringBuilder(KOPF);
        for (List<Eintrag> gruppe : jeTyp.values()) {
            Art art = gruppe.get(0).art();
            b.append('[').append(art.typ()).append("]\nanzeige = ").append(art.anzeige())
                    .append("\nstufe = sicher\nschreibweise = egal\n");
            for (Eintrag e : gruppe) {
                b.append("wort = ").append(e.wort()).append('\n');
            }
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ Inhalt E1

    /** Inhalt E1 als Bytefolge (LF, ohne BOM). */
    public static byte[] e1() {
        return utf8(E1_TEXT);
    }

    /** Die Begriffe von E1 in Merkreihenfolge: ArvisPro (Programm), dann SRV-APP07 (Server). */
    public static List<Eintrag> e1Begriffe() {
        return List.of(new Eintrag("ArvisPro", PROGRAMM), new Eintrag("SRV-APP07", HOST));
    }

    /** Ein Inhalt nur mit dem Kopf (0 Begriffe). */
    public static byte[] nurKopf() {
        return utf8(KOPF);
    }

    // ------------------------------------------------------------------ 10er-Satz

    /**
     * Der 10er-Satz des Negativkorpus (Anforderung AK-43): {@code ArvisPro}, {@code SRV-APP07},
     * {@code svc_abr_export}, {@code ProjektMerkur} und sechs weitere erfundene Begriffe, in dieser Reihenfolge.
     */
    public static List<Eintrag> satz10() {
        return List.of(new Eintrag("ArvisPro", PROGRAMM), new Eintrag("SRV-APP07", HOST),
                new Eintrag("svc_abr_export", KONTO), new Eintrag("ProjektMerkur", PROJEKT),
                new Eintrag("Tulpenfeld", PROGRAMM), new Eintrag("SRV-FS09", HOST),
                new Eintrag("svc_mail_sync", KONTO), new Eintrag("ProjektOrion", PROJEKT),
                new Eintrag("Quantenzirkel", BEGRIFF), new Eintrag("Lindwurm", BEGRIFF));
    }

    /** Die kanonischen Bytes des 10er-Satzes. */
    public static byte[] inhalt10() {
        return inhalt(satz10());
    }

    // ------------------------------------------------------------------ 500er-Satz

    private static final String[] KONSONANTEN = {"g", "h", "j", "k", "l", "m", "n", "p", "q", "r", "s", "t", "v", "w",
        "x", "z"};
    private static final String[] VOKALE = {"a", "e", "i", "o", "u"};
    private static final Art[] ARTEN = {PROGRAMM, HOST, KONTO, PROJEKT, BEGRIFF};

    /**
     * Erfundene Silbenwoerter: drei bis fuenf Silben aus einem Nicht-Hex-Konsonanten und einem Vokal, erster
     * Buchstabe gross; sie sind weder Woerter einer Alltagssprache noch Teile eines Bestandsformats. Das erste ist
     * {@link #GRENZLAST_BEGRIFF}. Eindeutig (ohne Gross-/Kleinschreibung), ohne die Ticket-Woerter.
     */
    static List<String> silbenwoerter(int anzahl) {
        Random r = new Random(SEED_SATZ500);
        Set<String> gesehen = new HashSet<>();
        for (String t : TICKETWOERTER) {
            gesehen.add(t.toLowerCase(Locale.ROOT));
        }
        List<String> woerter = new ArrayList<>();
        woerter.add(GRENZLAST_BEGRIFF);
        gesehen.add(GRENZLAST_BEGRIFF.toLowerCase(Locale.ROOT));
        while (woerter.size() < anzahl) {
            StringBuilder b = new StringBuilder();
            int silben = 3 + r.nextInt(3);
            for (int i = 0; i < silben; i++) {
                b.append(KONSONANTEN[r.nextInt(KONSONANTEN.length)]).append(VOKALE[r.nextInt(VOKALE.length)]);
            }
            String w = Character.toUpperCase(b.charAt(0)) + b.substring(1);
            if (gesehen.add(w.toLowerCase(Locale.ROOT))) {
                woerter.add(w);
            }
        }
        return woerter;
    }

    /**
     * Der 500er-Satz mit den Ticket-Woertern: {@code ArvisPro} (Programm), {@code SRV-APP07} (Server) und
     * {@code svc_abr_export} (Konto) zuerst, danach 497 erfundene Silbenwoerter ({@link #silbenwoerter(int)}, fuenf
     * Arten reihum). Er dient der Obermengen-Pruefung gegen den Bestand (AK-32); die drei Ticket-Woerter sind die
     * einzigen, die Texte des Bestands treffen koennen.
     */
    public static List<Eintrag> satz500() {
        List<Eintrag> liste = new ArrayList<>();
        liste.add(new Eintrag("ArvisPro", PROGRAMM));
        liste.add(new Eintrag("SRV-APP07", HOST));
        liste.add(new Eintrag("svc_abr_export", KONTO));
        List<String> woerter = silbenwoerter(497);
        for (int i = 0; i < woerter.size(); i++) {
            liste.add(new Eintrag(woerter.get(i), ARTEN[i % ARTEN.length]));
        }
        return List.copyOf(liste);
    }

    /**
     * Der 500er-Satz ohne Ticket-Woerter: 500 erfundene Silbenwoerter (die 497 aus {@link #satz500()} und drei
     * weitere), fuenf Arten reihum. In keinem Text der Korpora, Generatoren und Grenzlast-Eingaben steht eines
     * dieser Woerter ganz; er ist der Satz fuer jede Pruefung mit erwartetem Fund 0.
     */
    public static List<Eintrag> satz500OhneTicketwoerter() {
        List<Eintrag> liste = new ArrayList<>();
        List<String> woerter = silbenwoerter(500);
        for (int i = 0; i < woerter.size(); i++) {
            liste.add(new Eintrag(woerter.get(i), ARTEN[i % ARTEN.length]));
        }
        return List.copyOf(liste);
    }

    /** Die kanonischen Bytes des 500er-Satzes mit Ticket-Woertern. */
    public static byte[] inhalt500() {
        return inhalt(satz500());
    }

    /** Die kanonischen Bytes des 500er-Satzes ohne Ticket-Woerter. */
    public static byte[] inhalt500OhneTicketwoerter() {
        return inhalt(satz500OhneTicketwoerter());
    }
}
