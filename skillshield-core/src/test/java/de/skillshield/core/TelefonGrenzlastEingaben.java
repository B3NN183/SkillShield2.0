package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Die 15 Grenzlast-Eingaben des Features (14 aus AK-34, dazu G15; Plan telefonnummern-erkennung, Kapitel 7.3, T-2),
 * je mit
 * mindestens einer Million Zeichen und einer aus den Regeln D-4 bis D-8 hergeleiteten Formel fuer die exakte Zahl der
 * Funde dieses Features. {@code n} ist die Zahl der Wiederholungen des Bausteins:
 * {@code n = ceil(1 000 000 / Laenge des Bausteins)}.
 *
 * <p>Herleitung (Plan Kapitel 1.3 bis 1.7; qa prueft sie):
 * <ol>
 * <li><b>G01 {@code Tel. }</b>: je Baustein ein Kontextwort, dahinter nur die Luecke, dann der naechste Baustein
 * ({@code T}, keine Nummer): <b>0</b>.</li>
 * <li><b>G02 {@code Tel. 1 }</b>: je Baustein eine Kette aus der Einzelziffer {@code 1}; die naechste {@code 1} hat
 * nur ein Leerzeichen davor und gehoert nicht dazu, die Kette hat eine Ziffer (D-4 verlangt sechs): <b>0</b>.</li>
 * <li><b>G03 {@code Tel. 123456 }</b>: je Baustein eine Kette aus sechs Ziffern (Obergrenze nicht erreicht, hinter der
 * Kette ein Leerzeichen und ein Buchstabe, kein Datum): ein Fund: <b>n</b>.</li>
 * <li><b>G04 {@code Tel.} und eine Million Ziffern</b>: hinter {@code Tel.} steht ohne Luecke eine Ziffer; das
 * Wortende des Eintrags {@code tel.} fehlt, der Eintrag {@code tel} endet vor dem Punkt, dahinter beginnt keine
 * Nummer; die Ziffern ohne Kontextwort und ohne Landesvorwahl werden nicht gelesen: <b>0</b>.</li>
 * <li><b>G05 {@code 0 }</b> und <b>G06 {@code 0-}</b>: ohne Kontextwort und ohne {@code +49}/{@code 0049} wird nichts
 * gelesen: <b>0</b>.</li>
 * <li><b>G07 {@code +49 }</b>: je Baustein ein Ausloeser mit dem Zeichen davor (Leerzeichen); die Kette hat nach
 * {@code 49} keine weitere Ziffer, hinter dem Leerzeichen steht {@code +}, keine Ziffer: null Ziffern nach der
 * Landesvorwahl, D-6 verlangt fuenf: <b>0</b>.</li>
 * <li><b>G08 {@code +}</b>, <b>G09 {@code (}</b>, <b>G10 {@code (0) }</b>: kein Kontextwort, kein Ausloeser (eine
 * Klammer oder ein Plus ohne {@code 49} ist keiner): <b>0</b>.</li>
 * <li><b>G11 {@code Durchwahl }</b>: wie G01: <b>0</b>.</li>
 * <li><b>G12 {@code Durchwahl 123 }</b>: je Baustein eine Kette aus drei Ziffern, D-5 verlangt drei, hinter der Kette
 * ein Leerzeichen und ein Buchstabe: ein Fund: <b>n</b>.</li>
 * <li><b>G13 eine Million Ziffern ohne Kontextwort</b>: nichts wird gelesen: <b>0</b>.</li>
 * <li><b>G14 {@code Tel. } und {@code 1 } wiederholt</b>: ein Kontextwort, dahinter die Kette {@code 1}; jede weitere
 * Einzelziffer hat nur ein Leerzeichen davor (Plan 1.4 Nr. 4) und gehoert nicht dazu; die Kette hat eine Ziffer:
 * <b>0</b>.</li>
 * <li><b>G15 {@code Tel. } und eine Million Ziffern</b> (Zusatz der Hauptsitzung zu T-2, Plan 1.7): Kontextwort,
 * Luecke, dann eine einzige Kette aus einer Million Ziffern; die Obergrenze von 17 Ziffern ist ueberschritten, die
 * ganze Kette ist kein Fund, kein Teilfund, ein Durchlauf: <b>0</b>.</li>
 * </ol>
 * Mit {@code ALT} (dem Scanner vor dem Feature) ist die Zahl der Funde dieses Features in allen 15 Faellen 0. Die
 * Eingaben G01 bis G14 sind identisch mit denen von {@code TelefonVorabMessungTest#grenzlastEingaben()} (T-1); ein
 * Test haelt das fest. Die Formeln werden im {@code TelefonGeneratorTest} mit der Referenzlesung des Pruefstands
 * nachgerechnet.
 * Eingefroren ab Abnahme T-2 samt Formeln (Plan Kapitel 6.3).
 */
final class TelefonGrenzlastEingaben {

    /** Mindestlaenge jeder Eingabe. */
    static final int MIN_ZEICHEN = 1_000_000;

    /**
     * Eine Grenzlast-Eingabe.
     *
     * @param name      Name mit laufender Nummer (wie in T-1)
     * @param kategorie Kategorie des Positivkorpus, deren Erkenner die Eingabe belastet (Freischaltung)
     * @param text      der Text (mindestens {@link #MIN_ZEICHEN} Zeichen)
     * @param erwartet  die Formel ausgewertet: Zahl der Funde dieses Features
     * @param formel    die Formel als Text
     */
    record Eingabe(String name, String kategorie, String text, int erwartet, String formel) {

        /** Nur der Name, nie der Text. */
        @Override
        public String toString() {
            return name;
        }
    }

    private TelefonGrenzlastEingaben() {
    }

    /** Zahl der Wiederholungen eines Bausteins: {@code ceil(1 000 000 / Laenge)}. */
    static int anzahl(String baustein) {
        return (MIN_ZEICHEN + baustein.length() - 1) / baustein.length();
    }

    private static String wiederholt(String baustein) {
        return baustein.repeat(anzahl(baustein));
    }

    private static Eingabe nullFunde(String name, String kategorie, String text) {
        return new Eingabe(name, kategorie, text, 0, "0");
    }

    private static Eingabe nFunde(String name, String kategorie, String baustein) {
        return new Eingabe(name, kategorie, wiederholt(baustein), anzahl(baustein), "n");
    }

    /** Die 14 Eingaben in der Reihenfolge von AK-34 und als 15. die Eingabe G15. */
    static List<Eingabe> alle() {
        List<Eingabe> liste = new ArrayList<>();
        liste.add(nullFunde("G01 Tel. wiederholt", "KONTEXT", wiederholt("Tel. ")));
        liste.add(nullFunde("G02 Tel. 1 wiederholt", "KONTEXT", wiederholt("Tel. 1 ")));
        liste.add(nFunde("G03 Tel. 123456 wiederholt", "KONTEXT", "Tel. 123456 "));
        liste.add(nullFunde("G04 Tel. und eine Million Ziffern", "KONTEXT",
                "Tel." + SynthetischeTelefon.ziffern(MIN_ZEICHEN)));
        liste.add(nullFunde("G05 0 wiederholt", "LANDESVORWAHL", wiederholt("0 ")));
        liste.add(nullFunde("G06 0- wiederholt", "LANDESVORWAHL", wiederholt("0-")));
        liste.add(nullFunde("G07 +49 wiederholt", "LANDESVORWAHL", wiederholt("+49 ")));
        liste.add(nullFunde("G08 + wiederholt", "LANDESVORWAHL", wiederholt("+")));
        liste.add(nullFunde("G09 ( wiederholt", "LANDESVORWAHL", wiederholt("(")));
        liste.add(nullFunde("G10 (0) wiederholt", "LANDESVORWAHL", wiederholt("(0) ")));
        liste.add(nullFunde("G11 Durchwahl wiederholt", "DURCHWAHL", wiederholt("Durchwahl ")));
        liste.add(nFunde("G12 Durchwahl 123 wiederholt", "DURCHWAHL", "Durchwahl 123 "));
        liste.add(nullFunde("G13 eine Million Ziffern", "LANDESVORWAHL", SynthetischeTelefon.ziffern(MIN_ZEICHEN)));
        liste.add(nullFunde("G14 1 hinter Tel.", "KONTEXT", "Tel. " + wiederholt("1 ")));
        liste.add(nullFunde("G15 Tel. mit Leerzeichen und eine Million Ziffern", "KONTEXT",
                "Tel. " + SynthetischeTelefon.ziffern(MIN_ZEICHEN)));
        return List.copyOf(liste);
    }
}
