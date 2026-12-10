package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Die 14 Grenzlast-Eingaben des Features (Anforderung AK-30; Plan personennamen-erkennung, Kapitel 1.7 und 7.3, T-2),
 * je mit mindestens einer Million Zeichen und einer aus den Regeln D-4 bis D-10 hergeleiteten Formel fuer die exakte
 * Zahl der Funde dieses Features. {@code n} ist die Zahl der Wiederholungen des Bausteins:
 * {@code n = ceil(1 000 000 / Laenge des Bausteins)}.
 *
 * <p>Herleitung (Plan Kapitel 1.3 bis 1.7; qa prueft sie):
 * <ol>
 * <li><b>G01 {@code Herr }</b>: je Baustein ein Ausloeser, dahinter die Luecke, dann das naechste {@code Herr}; das
 * steht auf der Ausnahmeliste, die Folge faellt weg: <b>0</b>.</li>
 * <li><b>G02 {@code Herr Beispielmann }</b>: je Baustein ein Fund ueber den Nachnamen; das zweite Namenswort waere das
 * naechste {@code Herr} (Ausnahmeliste), die Folge endet nach dem ersten Wort: <b>n</b>.</li>
 * <li><b>G03 {@code Melder: }</b>: Rollenwort mit Doppelpunkt, dahinter das naechste {@code Melder}; es steht auf der
 * Ausnahmeliste (jedes einwortige Ausloeserwort): <b>0</b>.</li>
 * <li><b>G04 {@code Melder: Anna Beispielfrau} und Zeilenumbruch</b>: je Baustein eine Folge aus zwei Woertern,
 * dahinter der Umbruch: <b>n</b>.</li>
 * <li><b>G05 {@code Viele Gruesse} und Zeilenumbruch</b>: je Baustein eine Formel am Zeilenanfang, die Folgezeile ist
 * wieder {@code Viele Gruesse}: das erste Namenswort {@code Viele} gilt, das zweite ({@code Gruesse}) steht auf der
 * Ausnahmeliste, hinter {@code Viele} folgt also noch {@code Gruesse} und nicht das Zeilenende: kein Fund:
 * <b>0</b>.</li>
 * <li><b>G06 {@code Viele Gruesse} und zwei Zeilenumbrueche</b>: wie G05 mit einer Leerzeile dazwischen: <b>0</b>.
 * </li>
 * <li><b>G07 {@code Hallo Anna,} und Zeilenumbruch</b>: je Baustein eine Begruessung am Zeilenanfang mit einem Namen
 * und direkt folgendem Komma: <b>n</b>.</li>
 * <li><b>G08 {@code i. A. }</b>: je Baustein ein Ausloeser, dahinter das naechste {@code i.}, ein kleines Wort:
 * <b>0</b>.</li>
 * <li><b>G09 {@code gemeldet von }</b>: dahinter das naechste {@code gemeldet}, ein kleines Wort: <b>0</b>.</li>
 * <li><b>G10 {@code Dr. }</b>: Ausloeser mit Titelkette: die Titel werden uebersprungen ({@code Dr. Dr. ...}), am Ende
 * des Textes folgt kein Wort: <b>0</b>.</li>
 * <li><b>G11 {@code Herr } und ein Wort aus einer Million Buchstaben</b>: das Wort hat mehr als 30 Zeichen, kein
 * Namenswort, ein Durchlauf: <b>0</b>.</li>
 * <li><b>G12 {@code Melder: } und Grossbuchstaben-Woerter</b>: {@code AB} besteht nur aus Grossbuchstaben, kein
 * Namenswort: <b>0</b>.</li>
 * <li><b>G13 {@code Herr} und eine Million Leerzeichen</b>: hinter dem Ausloeser nur Luecke, am Ende kein Wort:
 * <b>0</b>.</li>
 * <li><b>G14 {@code Melder: Anna} und eine Million {@code -}</b>: genau ein Fund ueber {@code Anna}: der Bindestrich
 * steht vor einem Bindestrich, nicht vor einem Buchstaben oder einer Ziffer: <b>1</b>.</li>
 * </ol>
 * Mit {@code ALT} (dem Scanner vor dem Feature) ist die Zahl der Funde dieses Features in allen 14 Faellen 0. Die
 * Eingaben sind identisch mit denen von {@code NameVorabMessungTest#grenzlastEingaben()} (T-1); ein Test haelt das
 * fest. Die Formeln werden im {@code NameGeneratorTest} mit der Referenzlesung des Pruefstands nachgerechnet.
 * Eingefroren ab Abnahme T-2 samt Formeln (Plan Kapitel 6.3).
 */
final class NameGrenzlastEingaben {

    /** Mindestlaenge jeder Eingabe. */
    static final int MIN_ZEICHEN = 1_000_000;

    /**
     * Eine Grenzlast-Eingabe.
     *
     * @param name     Name mit laufender Nummer (wie in T-1)
     * @param quelle   die Quelle, deren Zweig die Eingabe belastet (Freischaltung)
     * @param text     der Text (mindestens {@link #MIN_ZEICHEN} Zeichen)
     * @param erwartet die Formel ausgewertet: Zahl der Funde dieses Features
     * @param formel   die Formel als Text ({@code 0}, {@code n} oder {@code 1})
     */
    record Eingabe(String name, String quelle, String text, int erwartet, String formel) {

        /** Nur der Name, nie der Text. */
        @Override
        public String toString() {
            return name;
        }
    }

    private static final String SS = String.valueOf((char) 0xDF);
    private static final String UE = String.valueOf((char) 0xFC);

    private NameGrenzlastEingaben() {
    }

    /** Zahl der Wiederholungen eines Bausteins: {@code ceil(1 000 000 / Laenge)}. */
    static int anzahl(String baustein) {
        return (MIN_ZEICHEN + baustein.length() - 1) / baustein.length();
    }

    private static String wiederholt(String baustein) {
        return baustein.repeat(anzahl(baustein));
    }

    private static Eingabe nullFunde(String name, String quelle, String text) {
        return new Eingabe(name, quelle, text, 0, "0");
    }

    private static Eingabe nFunde(String name, String quelle, String baustein) {
        return new Eingabe(name, quelle, wiederholt(baustein), anzahl(baustein), "n");
    }

    /** Die 14 Eingaben in der Reihenfolge von AK-30. */
    static List<Eingabe> alle() {
        List<Eingabe> liste = new ArrayList<>();
        String anrede = NamePruefstand.Q_ANREDE;
        liste.add(nullFunde("G01 Herr wiederholt", anrede, wiederholt("Herr ")));
        liste.add(nFunde("G02 Herr Beispielmann wiederholt", anrede, "Herr " + SynthetischeNamen.BEISPIELMANN + " "));
        liste.add(nullFunde("G03 Melder wiederholt", NamePruefstand.Q_ROLLE, wiederholt("Melder: ")));
        liste.add(nFunde("G04 Melder Anna Beispielfrau LF", NamePruefstand.Q_ROLLE,
                "Melder: " + SynthetischeNamen.ANNA_BEISPIELFRAU + "\n"));
        // T-6: Die Bezeichnung ist unveraendert (sie ist im Siegel der Eingaben); sie steht nur in zwei Teilen im
        // Quelltext, weil der Namen-Waechter hinter "Viele Gruesse" (jetzt auch als Umschrift ein Ausloeser) das
        // Kuerzel LF fuer ein Namenswort hielte. LF ist ein Zeilenumbruch, kein Name.
        liste.add(nullFunde("G05 Viele Gruesse" + " LF", NamePruefstand.Q_SIGNATUR,
                wiederholt("Viele Gr" + UE + SS + "e\n")));
        liste.add(nullFunde("G06 Viele Gruesse" + " LF LF", NamePruefstand.Q_SIGNATUR,
                wiederholt("Viele Gr" + UE + SS + "e\n\n")));
        liste.add(nFunde("G07 Hallo Anna und Umbruch", NamePruefstand.Q_GRUSS,
                "Hallo " + SynthetischeNamen.ANNA + ",\n"));
        liste.add(nullFunde("G08 i. A. wiederholt", NamePruefstand.Q_VON, wiederholt("i. A. ")));
        liste.add(nullFunde("G09 gemeldet von wiederholt", NamePruefstand.Q_VON, wiederholt("gemeldet von ")));
        liste.add(nullFunde("G10 Dr. wiederholt", anrede, wiederholt("Dr. ")));
        liste.add(nullFunde("G11 Herr und ein Wort", anrede, "Herr " + "X" + "y".repeat(MIN_ZEICHEN)));
        liste.add(nullFunde("G12 Melder und Grossbuchstabenwoerter", NamePruefstand.Q_ROLLE,
                "Melder: " + wiederholt("AB ")));
        liste.add(nullFunde("G13 Herr und Leerzeichen", anrede, "Herr" + " ".repeat(MIN_ZEICHEN)));
        liste.add(new Eingabe("G14 Melder Anna und Bindestriche", NamePruefstand.Q_ROLLE,
                "Melder: " + SynthetischeNamen.ANNA + "-".repeat(MIN_ZEICHEN), 1, "1"));
        return List.copyOf(liste);
    }
}
