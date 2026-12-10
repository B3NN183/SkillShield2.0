package de.skillshield.core.recognizer.name;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Die geschlossenen Ausloeserlisten (Anforderung D-4 bis D-7, Plan 1.3) und der Abgleich an einem Wortanfang. Stand
 * T-3: {@link Art#ANREDE}, {@link Art#KOLLEGE} und die Titel; die Listen der Rollenwoerter, der "von"-Formeln und der
 * Grussformeln folgen mit ihren Quellen.
 *
 * <p>Alle Eintraege sind kleingeschrieben und werden ohne Beachtung der Gross-/Kleinschreibung verglichen
 * ({@link NameZeichen#falte(char)}). Als Schnellfilter dient eine Tabelle {@code boolean[128]}: Sie sagt fuer jedes
 * ASCII-Zeichen, ob ein Eintrag damit beginnt (gross und klein); ein anderes Zeichen kommt nie in den Abgleich. Die
 * Eintraege mit gleichem Anfangsbuchstaben liegen in einem Eimer, laengster Eintrag zuerst ({@code herrn} vor
 * {@code herr}); der erste Eintrag, dessen Ende passt, ist der laengste Treffer. Ein Eintrag, der mit einem
 * Buchstaben endet, gilt nur als ganzes Wort (dahinter kein Wortzeichen); damit sind {@code Herrmann},
 * {@code Herrschaft}, {@code Frauenhofer} und {@code Kollegen} keine Ausloeser. Ob ein Wortanfang vorliegt, prueft der
 * Aufrufer.
 */
final class Ausloeser {

    /** Die Art eines Ausloesers; sie bestimmt die Regel und die Konfidenz. */
    enum Art { ANREDE, KOLLEGE }

    /** Ein gefundener Ausloeser: Ende (ausschliesslich) und Art; enthaelt nur Zahlen. */
    record Treffer(int ende, Art art) {
    }

    private record Eintrag(String text, Art art) {
    }

    /** Anreden und Titel (D-4), geschlossene Liste. */
    static final List<String> ANREDE = List.of("herr", "herrn", "hr.", "frau", "fr.", "dr.", "prof.");

    /** Kollege und Kollegin (D-4), geschlossene Liste; {@code kollegen} ist bewusst kein Ausloeser. */
    static final List<String> KOLLEGE = List.of("kollege", "kollegin");

    /** Titel, die hinter einer Anrede stehen duerfen und nicht zum Namen gehoeren (D-4), geschlossene Liste. */
    static final List<String> TITEL = List.of("dr.", "prof.", "med.");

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
        char c = text.charAt(pos);
        if (c >= 128) {
            return null;
        }
        Eintrag[] kandidaten = EIMER[c];
        if (kandidaten == null) {
            return null;
        }
        for (Eintrag e : kandidaten) {
            if (NameZeichen.beginntMit(text, pos, e.text()) && endetAlsWort(text, pos + e.text().length(), e)) {
                return new Treffer(pos + e.text().length(), e.art());
            }
        }
        return null;
    }

    /** Ein Eintrag, der mit einem Buchstaben endet, ist ein ganzes Wort: dahinter kein Wortzeichen. */
    private static boolean endetAlsWort(String text, int ende, Eintrag e) {
        char letztes = e.text().charAt(e.text().length() - 1);
        return !Character.isLetter(letztes) || ende >= text.length()
                || !NameZeichen.istWortzeichen(text.codePointAt(ende));
    }
}
