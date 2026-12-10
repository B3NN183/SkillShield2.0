package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Die sechs Grenzlast-Eingaben des Features oracle-passwortluecke (Anforderung AK-25, AK-21; Plan Kapitel 9, T-1), je
 * mit mindestens einer Million Zeichen und einer Formel fuer die exakte Zahl der Funde der Oracle-Regeln (Typ
 * {@code PASSWORT} und die Quellen {@code jdbc-host}, {@code jdbc-dienst}). {@code n} ist die Zahl der Wiederholungen
 * des Bausteins: {@code n = ceil(1 000 000 / Laenge des Bausteins)}.
 *
 * <p>Herleitung. <b>Alt</b> ist der Scanner vor dem Feature ({@code OracleStand.ALT}), <b>neu</b> der Scanner nach T-2;
 * die Zahlen "neu" sind die Vorhersage der Formeln und werden in T-2 mit dem Test belegt (T-1 prueft nur "alt").
 * <ol>
 * <li><b>G1 {@code sqlplus -S -S -S }</b>: Alt liest hoechstens zwei Optionen, am dritten {@code -S} endet die Suche:
 * <b>0</b>. Neu liest die Regel bis zu acht Optionen; hinter drei Optionen steht das naechste {@code sqlplus} (ein
 * Buchstabe, also ein Benutzername), dahinter folgt ein Leerzeichen und kein {@code /}: kein Passwort, <b>0</b>.</li>
 * <li><b>G2 {@code sqlplus "}</b>: Alt: das Anfuehrungszeichen beendet die Suche, <b>0</b>. Neu wird es uebersprungen;
 * dahinter steht {@code sqlplus} und ein Leerzeichen, kein {@code /}: <b>0</b>.</li>
 * <li><b>G3 {@code sqlplus -a -b -c -d -e -f -g -h }</b>: acht Optionen, dahinter das naechste {@code sqlplus} ohne
 * {@code /}: Alt <b>0</b>, neu <b>0</b>. Die Regel liest je Baustein jede Stelle hoechstens einmal.</li>
 * <li><b>G4 {@code sqlplus -x/sqlplus }</b>: Der Anker steckt in einer Option ({@code -x/sqlplus}, 10 Zeichen ohne
 * Leerraum): ein zweiter Anker liest denselben Leerraum-Lauf (Plan D-8). Alt <b>0</b>, neu <b>0</b>.</li>
 * <li><b>G5 {@code sqlplus -S -L -M scott/Kaffeetasse47@dbx:1521/ABRX }</b>: Alt: die dritte Option beendet die Suche,
 * <b>0</b>. Neu je Baustein ein Passwort, ein Host und ein Dienst: <b>3n</b>.</li>
 * <li><b>G6 {@code sqlplus "scott/Kaffeetasse47@dbx:1521/ABRX" }</b>: Alt: das Anfuehrungszeichen beendet die
 * Suche, <b>0</b>. Neu je Baustein ein Passwort, ein Host und ein Dienst (das schliessende Zeichen gehoert zu keinem):
 * <b>3n</b>.</li>
 * </ol>
 * Eingefroren ab Abnahme T-1 samt Formeln.
 */
final class OracleGrenzlastEingaben {

    /** Mindestlaenge jeder Eingabe. */
    static final int MIN_ZEICHEN = 1_000_000;

    /**
     * Eine Grenzlast-Eingabe.
     *
     * @param name       Name mit laufender Nummer
     * @param text       der Text (mindestens {@link #MIN_ZEICHEN} Zeichen)
     * @param n          die Zahl der Wiederholungen des Bausteins
     * @param erwartetAlt die Zahl der Funde der Oracle-Regeln im Scanner vor dem Feature
     * @param formelNeu  die Formel fuer den Scanner nach T-2 ({@code 0} oder {@code 3n})
     */
    record Eingabe(String name, String text, int n, int erwartetAlt, String formelNeu) {

        /** Die erwartete Zahl nach T-2 aus der Formel. */
        int erwartetNeu() {
            return "3n".equals(formelNeu) ? 3 * n : 0;
        }

        /** Nur der Name, nie der Text. */
        @Override
        public String toString() {
            return name;
        }
    }

    private static final String AT = SynthetischeServer.AT;

    private OracleGrenzlastEingaben() {
    }

    /** Zahl der Wiederholungen eines Bausteins: {@code ceil(1 000 000 / Laenge)}. */
    static int anzahl(String baustein) {
        return (MIN_ZEICHEN + baustein.length() - 1) / baustein.length();
    }

    private static Eingabe eingabe(String name, String baustein, int erwartetAlt, String formelNeu) {
        int n = anzahl(baustein);
        return new Eingabe(name, baustein.repeat(n), n, erwartetAlt, formelNeu);
    }

    /** Die sechs Eingaben in fester Reihenfolge. */
    static List<Eingabe> alle() {
        String konto = "scott/" + SynthetischeGeheimnisse.P_ORACLE + AT + "dbx:1521/ABRX";
        List<Eingabe> liste = new ArrayList<>();
        liste.add(eingabe("G1 sqlplus drei Optionen wiederholt", "sqlplus -S -S -S ", 0, "0"));
        liste.add(eingabe("G2 sqlplus Anfuehrung wiederholt", "sqlplus \"", 0, "0"));
        liste.add(eingabe("G3 sqlplus acht Optionen wiederholt", "sqlplus -a -b -c -d -e -f -g -h ", 0, "0"));
        liste.add(eingabe("G4 sqlplus Anker in Option wiederholt", "sqlplus -x/sqlplus ", 0, "0"));
        liste.add(eingabe("G5 sqlplus drei Optionen mit Konto wiederholt", "sqlplus -S -L -M " + konto + " ", 0,
                "3n"));
        liste.add(eingabe("G6 sqlplus Anfuehrung mit Konto wiederholt", "sqlplus \"" + konto + "\" ", 0, "3n"));
        return List.copyOf(liste);
    }
}
