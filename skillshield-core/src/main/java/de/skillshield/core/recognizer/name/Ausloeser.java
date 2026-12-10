package de.skillshield.core.recognizer.name;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Die geschlossenen Ausloeserlisten (Anforderung D-4 bis D-7, Plan 1.3) und der Abgleich an einem Wortanfang. Stand
 * T-5: {@link Art#ANREDE}, {@link Art#KOLLEGE}, {@link Art#ROLLE}, {@link Art#VON}, {@link Art#SIGNATUR},
 * {@link Art#GRUSS} und die Titel.
 *
 * <p>{@link Art#SIGNATUR} und {@link Art#GRUSS} gelten nur am Zeilenanfang (davor in der Zeile nur U+0020 oder
 * Tabulator); den Merker fuehrt die Hauptschleife des Erkenners, hier wird nie zurueckgelesen. Hinter einem
 * Rollenwort darf eine gegenderte Endung stehen ({@code /in}, {@code *in}, {@code :in}, {@code (in)}, {@code _in}),
 * wenn danach (hoechstens ein U+0020, dann) {@code :} oder {@code =} folgt ({@code Melder/in: ...}). Ab T-6 stehen
 * die Verabschiedungen auch in der Umschrift ohne Umlaut in der Liste ({@code viele gruesse}, {@code gruesse}).
 *
 * <p>Alle Eintraege sind kleingeschrieben und werden ohne Beachtung der Gross-/Kleinschreibung verglichen
 * ({@link NameZeichen#falte(char)}). Als Schnellfilter dient eine Tabelle {@code boolean[128]}: Sie sagt fuer jedes
 * ASCII-Zeichen, ob ein Eintrag damit beginnt (gross und klein); ein anderes Zeichen kommt nie in den Abgleich. Die
 * Eintraege mit gleichem Anfangsbuchstaben liegen in einem Eimer, laengster Eintrag zuerst ({@code herrn} vor
 * {@code herr}); der erste Eintrag, dessen Ende passt, ist der laengste Treffer. Ein Eintrag, der mit einem
 * Buchstaben endet, gilt nur als ganzes Wort (dahinter kein Wortzeichen); damit sind {@code Herrmann},
 * {@code Herrschaft}, {@code Frauenhofer} und {@code Kollegen} keine Ausloeser. Ein Leerzeichen in einem Eintrag
 * ({@code assigned to}) steht fuer ein oder mehrere U+0020 im Text. Ob ein Wortanfang vorliegt, prueft der Aufrufer.
 */
final class Ausloeser {

    /** Die Art eines Ausloesers; sie bestimmt die Regel und die Konfidenz. */
    enum Art { ANREDE, KOLLEGE, ROLLE, VON, SIGNATUR, GRUSS }

    /** Ein gefundener Ausloeser: Ende (ausschliesslich) und Art; enthaelt nur Zahlen. */
    record Treffer(int ende, Art art) {
    }

    private record Eintrag(String text, Art art) {
    }

    private static final String UE = String.valueOf((char) 0xFC);
    private static final String OE = String.valueOf((char) 0xF6);
    private static final String SS = String.valueOf((char) 0xDF);

    /** Anreden und Titel (D-4), geschlossene Liste. */
    static final List<String> ANREDE = List.of("herr", "herrn", "hr.", "frau", "fr.", "dr.", "prof.");

    /** Kollege und Kollegin (D-4), geschlossene Liste; {@code kollegen} ist bewusst kein Ausloeser. */
    static final List<String> KOLLEGE = List.of("kollege", "kollegin");

    /**
     * Rollenwoerter (D-5), geschlossene Liste; gelten nur, wenn unmittelbar {@code :} oder {@code =} folgt (hoechstens
     * ein U+0020 dazwischen), das prueft der Erkenner.
     */
    static final List<String> ROLLE = List.of("melder", "melderin", "ansprechpartner", "ansprechpartnerin",
            "bearbeiter", "bearbeiterin", "anrufer", "anruferin", "ersteller", "erstellerin", "antragsteller",
            "antragstellerin", "auftraggeber", "auftraggeberin", "kontaktperson", "reporter", "requester", "caller",
            "assignee", "assigned to");

    /**
     * "von"- und "im Auftrag"-Formeln (D-6), geschlossene Liste; {@code i. a.} steht fuer ein oder mehr U+0020 hinter
     * dem ersten Punkt, {@code i.a.} fuer keines.
     */
    static final List<String> VON = List.of("gemeldet von", "gemeldet durch", "erstellt von", "angelegt von",
            "bearbeitet von", "i. a.", "i.a.", "i. v.", "i.v.", "im auftrag", "im auftrag von");

    /** Verabschiedungen (D-7.1), geschlossene Liste; gelten nur am Zeilenanfang. */
    static final List<String> SIGNATUR = List.of("viele gr" + UE + SS + "e", "beste gr" + UE + SS + "e",
            "liebe gr" + UE + SS + "e", "sch" + OE + "ne gr" + UE + SS + "e", "herzliche gr" + UE + SS + "e",
            "freundliche gr" + UE + SS + "e", "mit freundlichen gr" + UE + SS + "en",
            "mit besten gr" + UE + SS + "en", "gru" + SS, "gr" + UE + SS + "e", "gruss", "lg", "vg", "mfg",
            "best regards", "kind regards", "regards",
            // Umschrift ohne Umlaut (Nachtrag T-5 Nr. 5 b): ue, oe fuer Umlaute, ss fuer das scharfe S
            "viele gruesse", "beste gruesse", "liebe gruesse", "schoene gruesse", "herzliche gruesse",
            "freundliche gruesse", "mit freundlichen gruessen", "mit besten gruessen", "gruesse");

    /** Begruessungen (D-7.2), geschlossene Liste; gelten nur am Zeilenanfang. */
    static final List<String> GRUSS = List.of("hallo", "hi", "hey", "moin", "liebe", "lieber", "guten morgen",
            "guten tag", "guten abend");

    /** Titel, die hinter einer Anrede stehen duerfen und nicht zum Namen gehoeren (D-4), geschlossene Liste. */
    static final List<String> TITEL = List.of("dr.", "prof.", "med.");

    /** Gegenderte Endungen hinter einem Rollenwort (Nachtrag T-4 Nr. 6 a), kleingeschrieben. */
    private static final List<String> GENDER = List.of("/in", "*in", ":in", "_in", "(in)");

    private static final Eintrag[][] EIMER = eimer();

    private Ausloeser() {
    }

    private static Eintrag[][] eimer() {
        List<Eintrag> alle = new ArrayList<>();
        for (String s : ANREDE) {
            alle.add(new Eintrag(s, Art.ANREDE));
        }
        for (String s : KOLLEGE) {
            alle.add(new Eintrag(s, Art.KOLLEGE));
        }
        for (String s : ROLLE) {
            alle.add(new Eintrag(s, Art.ROLLE));
        }
        for (String s : VON) {
            alle.add(new Eintrag(s, Art.VON));
        }
        for (String s : SIGNATUR) {
            alle.add(new Eintrag(s, Art.SIGNATUR));
        }
        for (String s : GRUSS) {
            alle.add(new Eintrag(s, Art.GRUSS));
        }
        alle.sort(Comparator.comparingInt((Eintrag e) -> e.text().length()).reversed());
        Eintrag[][] eimer = new Eintrag[128][];
        for (char c = 0; c < 128; c++) {
            List<Eintrag> eimerListe = new ArrayList<>();
            for (Eintrag e : alle) {
                if (e.text().charAt(0) == NameZeichen.falte(c)) {
                    eimerListe.add(e);
                }
            }
            eimer[c] = eimerListe.isEmpty() ? null : eimerListe.toArray(new Eintrag[0]);
        }
        return eimer;
    }

    /**
     * Schnellfilter: ob ein Eintrag mit diesem Zeichen (gross oder klein) beginnen kann.
     *
     * @param c das Zeichen im Text
     */
    static boolean kannBeginnen(char c) {
        return c < 128 && EIMER[c] != null;
    }

    /**
     * Der laengste Ausloeser, der an {@code pos} beginnt und als ganzes Wort endet; sonst {@code null}. Der Aufrufer
     * hat geprueft, dass {@code pos} ein Wortanfang ist.
     *
     * @param text der Text
     * @param pos  Position des ersten Zeichens
     */
    static Treffer laengster(String text, int pos) {
        return laengster(text, pos, false);
    }

    /**
     * Wie {@link #laengster(String, int)}; {@link Art#SIGNATUR} und {@link Art#GRUSS} zaehlen nur, wenn
     * {@code zeilenanfang} gesetzt ist (davor in der Zeile hoechstens U+0020 und Tabulator, Merker des Aufrufers).
     *
     * @param text         der Text
     * @param pos          Position des ersten Zeichens
     * @param zeilenanfang {@code true}, wenn {@code pos} am Zeilenanfang steht
     */
    static Treffer laengster(String text, int pos, boolean zeilenanfang) {
        char c = text.charAt(pos);
        if (c >= 128) {
            return null;
        }
        Eintrag[] kandidaten = EIMER[c];
        if (kandidaten == null) {
            return null;
        }
        for (Eintrag e : kandidaten) {
            if (!zeilenanfang && (e.art() == Art.SIGNATUR || e.art() == Art.GRUSS)) {
                continue;
            }
            int ende = passtBis(text, pos, e.text());
            if (ende < 0) {
                continue;
            }
            if (e.art() == Art.ROLLE) {
                int gegendert = genderEnde(text, ende);
                if (gegendert > ende) {
                    return new Treffer(gegendert, e.art());
                }
            }
            if (endetAlsWort(text, ende, e)) {
                return new Treffer(ende, e.art());
            }
        }
        return null;
    }

    /**
     * Ende einer gegenderten Endung hinter einem Rollenwort ({@code /in}, {@code *in}, {@code :in}, {@code _in},
     * {@code (in)}), wenn danach hoechstens ein U+0020 und dann {@code :} oder {@code =} folgt; sonst {@code ende}.
     */
    private static int genderEnde(String text, int ende) {
        for (String endung : GENDER) {
            if (NameZeichen.beginntMit(text, ende, endung)) {
                int q = ende + endung.length();
                if (q < text.length() && text.charAt(q) == ' ') {
                    q++;
                }
                if (q < text.length() && (text.charAt(q) == ':' || text.charAt(q) == '=')) {
                    return ende + endung.length();
                }
            }
        }
        return ende;
    }

    /**
     * Ende des Eintrags im Text ab {@code pos} (ausschliesslich) oder {@code -1}. Ein Leerzeichen im Eintrag steht
     * fuer ein oder mehr U+0020; sonst gilt der gefaltete Vergleich.
     */
    private static int passtBis(String text, int pos, String eintrag) {
        int n = text.length();
        int i = pos;
        for (int k = 0; k < eintrag.length(); k++) {
            char e = eintrag.charAt(k);
            if (e == ' ') {
                int start = i;
                while (i < n && text.charAt(i) == ' ') {
                    i++;
                }
                if (i == start) {
                    return -1;
                }
            } else {
                if (i >= n || NameZeichen.falte(text.charAt(i)) != e) {
                    return -1;
                }
                i++;
            }
        }
        return i;
    }

    /** Ein Eintrag, der mit einem Buchstaben endet, ist ein ganzes Wort: dahinter kein Wortzeichen. */
    private static boolean endetAlsWort(String text, int ende, Eintrag e) {
        char letztes = e.text().charAt(e.text().length() - 1);
        return !Character.isLetter(letztes) || ende >= text.length()
                || !NameZeichen.istWortzeichen(text.codePointAt(ende));
    }
}
