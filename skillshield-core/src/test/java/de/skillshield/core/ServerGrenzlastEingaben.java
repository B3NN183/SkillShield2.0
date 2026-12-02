package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Die 15 Grenzlast-Eingaben des Features (Plan server-hosts-erkennung, Kapitel 7.3, T-2; Anforderung AK-49), je mit
 * mindestens einer Million Zeichen und einer aus den Regeln D-4 bis D-9 hergeleiteten Formel fuer die exakte Zahl
 * der Funde dieses Features (HOST, DBDIENST, Quelle {@code ipv6}). {@code n} ist die Zahl der Wiederholungen des
 * Bausteins: {@code n = ceil(1 000 000 / Laenge des Bausteins)}.
 *
 * <p>Herleitung (Plan Kapitel 1.3 bis 1.7; qa prueft sie):
 * <ol>
 * <li><b>G01 {@code a.}</b>: ein einziger Lauf aus Buchstaben und Punkten; der Punkt am Ende wird abgezogen; die
 * Kette hat das letzte Label {@code a}, kein internes Suffix: <b>0</b>.</li>
 * <li><b>G02 {@code a.b.}</b>: wie G01, letztes Label {@code b}: <b>0</b>.</li>
 * <li><b>G03 {@code ab.cd.local } (zwoelf Zeichen mit Leerzeichen)</b>: je Baustein eine Kette mit drei Labels, dem
 * Suffix {@code local}, einem Buchstaben im ersten Label, Leerraum davor und dahinter: <b>n</b> Funde
 * ({@code fqdn}).</li>
 * <li><b>G04 ein Label aus einer Million Buchstaben, dann {@code .b.local}</b>: Das erste Label hat mehr als 63
 * Zeichen; die ganze Kette ist ungueltig, es gibt keine Teilsuche: <b>0</b>.</li>
 * <li><b>G05 {@code a-}</b> ohne Punkt: ein Lauf aus einem Label, nur ein Label (weniger als drei): <b>0</b>.</li>
 * <li><b>G06 {@code :}</b>: ein Lauf aus Doppelpunkten ohne Gruppe: <b>0</b>.</li>
 * <li><b>G07 {@code ::}</b>: ein Lauf mit {@code :::} und ohne Gruppe: <b>0</b>.</li>
 * <li><b>G08 {@code 1:}</b>: ein Lauf mit {@code n} Gruppen (weit mehr als acht), kein {@code ::}: <b>0</b>.</li>
 * <li><b>G09 {@code 2001:db8::1 } (zwoelf Zeichen)</b>: je Baustein eine verkuerzte Adresse mit Leerraum davor und
 * dahinter: <b>n</b> Funde ({@code ipv6}).</li>
 * <li><b>G10 {@code fe80::}</b>: ein Lauf mit {@code n} Doppelpunkt-Paaren, also mehr als einem {@code ::}:
 * <b>0</b>.</li>
 * <li><b>G11 {@code Server=a;} (neun Zeichen)</b>: eine Zeile mit {@code n} Abschnitten, jeder ein Paar mit
 * Host-Schluessel und dem Wert {@code a} (zulaessig, kein Standardwert); mindestens zwei Abschnitte, also wird jeder
 * ausgewertet: <b>n</b> Funde ({@code odbc-host}).</li>
 * <li><b>G12 {@code Server=}</b>: eine Zeile ohne {@code ;}, ein Abschnitt, ein Paar (kein zweites Paar), der Wert
 * enthaelt {@code =}: <b>0</b>.</li>
 * <li><b>G13 {@code jdbc:oracle:thin:@}</b>: je Anker folgt der naechste Anker; der Host {@code jdbc} hat keinen Port
 * (der Doppelpunkt trennt {@code oracle}, keine Ziffern): kein Ziel: <b>0</b>.</li>
 * <li><b>G14 {@code jdbc:oracle:thin:@a:1/} (22 Zeichen)</b>: je Anker Host {@code a}, Port {@code 1}, dann der
 * Dienst: der Text bis zum naechsten Doppelpunkt, also {@code jdbc} (Anfang des naechsten Bausteins; die Suche
 * geht nach D-6 hinter dem Anker weiter, ein Dienst-Fund liegt damit nicht im Anker des naechsten Bausteins, sondern
 * ueber dessen ersten vier Zeichen, ohne einen anderen Fund zu ueberlappen). Der letzte Baustein endet nach dem
 * {@code /} ohne Dienst. Funde: {@code n} Hosts und {@code n - 1} Dienste: <b>2n - 1</b>.</li>
 * <li><b>G15 {@code sqlplus a/b@} (zwoelf Zeichen)</b>: nach dem {@code @} steht der Host {@code sqlplus} und ein
 * Leerzeichen, kein Port: kein Ziel: <b>0</b>.</li>
 * </ol>
 * Mit {@code ALT} (dem Scanner vor dem Feature) ist die Zahl der Funde dieses Features in allen 15 Faellen 0. Die
 * Eingaben sind identisch mit denen von {@code ServerVorabMessungTest#grenzlastEingaben()} (T-1); ein Test haelt das
 * fest. Eingefroren ab Abnahme T-2 samt Formeln (Plan Kapitel 6.3).
 */
final class ServerGrenzlastEingaben {

    /** Mindestlaenge jeder Eingabe. */
    static final int MIN_ZEICHEN = 1_000_000;

    /**
     * Eine Grenzlast-Eingabe.
     *
     * @param name      Name mit laufender Nummer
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

    private static final String AT = SynthetischeServer.AT;

    private ServerGrenzlastEingaben() {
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

    /** Die 15 Eingaben in der Reihenfolge von AK-49. */
    static List<Eingabe> alle() {
        String g14 = "jdbc:oracle:thin:" + AT + "a:1/";
        List<Eingabe> liste = new ArrayList<>();
        liste.add(nullFunde("G01 a.", "FQDN", wiederholt("a.")));
        liste.add(nullFunde("G02 a.b.", "FQDN", wiederholt("a.b.")));
        liste.add(nFunde("G03 ab.cd.local", "FQDN", "ab.cd.local "));
        liste.add(nullFunde("G04 Label von einer Million Buchstaben", "FQDN", "a".repeat(MIN_ZEICHEN) + ".b.local"));
        liste.add(nullFunde("G05 a-", "FQDN", wiederholt("a-")));
        liste.add(nullFunde("G06 :", "IPV6", wiederholt(":")));
        liste.add(nullFunde("G07 ::", "IPV6", wiederholt("::")));
        liste.add(nullFunde("G08 1:", "IPV6", wiederholt("1:")));
        liste.add(nFunde("G09 IPv6 kurz", "IPV6", SynthetischeServer.IPV6_KURZ + " "));
        liste.add(nullFunde("G10 fe80::", "IPV6", wiederholt("fe80::")));
        liste.add(nFunde("G11 Server=a;", "ODBC", "Server=a;"));
        liste.add(nullFunde("G12 Server=", "ODBC", wiederholt("Server=")));
        liste.add(nullFunde("G13 jdbc-Anker", "ORACLE", wiederholt("jdbc:oracle:thin:" + AT)));
        liste.add(new Eingabe("G14 jdbc-Anker mit Ziel", "ORACLE", wiederholt(g14), 2 * anzahl(g14) - 1,
                "2n - 1"));
        liste.add(nullFunde("G15 sqlplus-Anker", "ORACLE", wiederholt("sqlplus a/b" + AT)));
        return List.copyOf(liste);
    }
}
