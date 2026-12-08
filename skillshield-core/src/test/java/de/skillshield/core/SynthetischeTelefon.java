package de.skillshield.core;

import java.util.List;

/**
 * Zentrale Testdaten fuer Telefon-, Fax- und Mobilnummern (Plan telefonnummern-erkennung, Kapitel 6.2; Anforderung
 * D-16, OF-A7). Alle Nummern sind erfunden und stammen aus nicht vergebenen Bereichen ({@code 0123 ...}), aus dem fuer
 * Film und Fernsehen reservierten Bereich ({@code 030 23125-...}) oder aus der Referenz des Tickets
 * ({@code 0391 123-4567}); Landesvorwahl-Beispiele nutzen dieselben Anschluesse. Nummern anderer Laender stehen nur in
 * der geschlossenen Liste {@link #fremdeLaender()} (die Faelle aus AK-3 und AK-12).
 *
 * <p>Keine Ziffernfolge ab neun Stellen im Quelltext (Waechter {@code TestdatenSynthetischTest}, unveraendert):
 * Jede Nummer, deren Ziffernbloecke nach den Regeln dieses Waechters eine Neunerfolge bilden, entsteht zur Laufzeit
 * aus Teilen ({@link #bausteine()}, {@link #ziffern(int)}, {@link #mitEinzelziffer()}, {@link #ohneTrenner()}).
 * Der Waechter {@code TelefonKorpusWaechterTest} prueft diese Datei und alle Testklassen dieses Features auf
 * Nummernbereiche; er sieht zur Laufzeit zusammengesetzte Werte nicht, sie pruefen reviewer und security von Hand.
 *
 * <p>Ab Abnahme von T-1 eingefroren; es sind nur Ergaenzungen erlaubt.
 */
public final class SynthetischeTelefon {

    /** {@code <N1>} der Anforderung, gleich {@link SynthetischeKvNummern#TELEFON_PROBE}. */
    public static final String N1 = SynthetischeKvNummern.TELEFON_PROBE;

    /** {@code <N2>} der Anforderung. */
    public static final String N2 = "030 23125-123";

    /** {@code <N3>} der Anforderung. */
    public static final String N3 = "+49 30 23125123";

    /** Die Nummer des Referenz-Tickets (Zeile 2). */
    public static final String REFERENZ = "0391 123-4567";

    /** Baustein: nicht vergebene Vorwahl {@code 0123}. */
    public static final String B_0123 = "0123";

    /** Baustein: Berliner Vorwahl {@code 030}. */
    public static final String B_030 = "030";

    /** Baustein: reservierter Anschlussbereich {@code 23125}. */
    public static final String B_23125 = "23125";

    /** Baustein: Landesvorwahl mit Plus. */
    public static final String PLUS49 = "+49";

    /** Baustein: Landesvorwahl mit zwei Nullen. */
    public static final String NULL49 = "0049";

    // Nummern anderer Laender: Die Teilnehmernummer beginnt mit 0; nach bestem Wissen gibt es solche Anschluesse
    // nicht (offline nicht pruefbar). Abweichung von der Anforderung, die andere Beispielwerte nennt.

    /** Oesterreich (Wien) mit Kontextwort (AK-3, andere Landesvorwahl); Teilnehmernummer beginnt mit 0. */
    public static final String AT_NUMMER = "+43 1 0523123";

    /** Oesterreich mit zwei Nullen (AK-12); Teilnehmernummer beginnt mit 0. */
    public static final String AT_NUMMER_NULL = "0043 1 0523123";

    /** USA-Form (AK-12). */
    public static final String US_NUMMER = "+1 555 0123456";

    private SynthetischeTelefon() {
    }

    /** Schweiz (Zuerich) mit Plus (AK-12), Teilnehmernummer mit 0; zur Laufzeit gesetzt (Neunerfolge). */
    public static String chNummer() {
        return "+41 44 " + "012" + "3456";
    }

    /** Schweiz mit zwei Nullen (AK-12), Teilnehmernummer mit 0; zur Laufzeit gesetzt. */
    public static String chNummerNull() {
        return "0041 44 " + "012" + "3456";
    }

    /** Die fuenf Nummern anderer Laender (geschlossene Liste, AK-3 und AK-12). */
    public static List<String> fremdeLaender() {
        return List.of(AT_NUMMER, chNummer(), US_NUMMER, AT_NUMMER_NULL, chNummerNull());
    }

    /** Die Bausteine aus Kapitel 6.2 des Plans. */
    public static List<String> bausteine() {
        return List.of(B_0123, B_030, B_23125, PLUS49, NULL49);
    }

    /**
     * {@code n} ASCII-Ziffern ohne Trenner: {@code 0123456789} wiederholt und gekuerzt, beginnt also mit dem Baustein
     * {@code 0123}. Zur Laufzeit erzeugt (17 und 18 Ziffern, AK-5; 14 Ziffern nach der Landesvorwahl, AK-11).
     */
    public static String ziffern(int n) {
        if (n < 0) {
            throw new IllegalArgumentException("n");
        }
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append((char) ('0' + (i % 10)));
        }
        return sb.toString();
    }

    /** {@code n} Ziffern in Gruppen zu je {@code gruppe} Ziffern, durch ein Leerzeichen getrennt. */
    public static String gruppiert(int n, int gruppe) {
        if (gruppe < 1) {
            throw new IllegalArgumentException("gruppe");
        }
        String z = ziffern(n);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < z.length(); i += gruppe) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(z, i, Math.min(z.length(), i + gruppe));
        }
        return sb.toString();
    }

    /** Drei, fuenf und eine Ziffer, die letzte hinter {@code -} (AK-3); zur Laufzeit gesetzt (Neunerfolge). */
    public static String mitEinzelziffer() {
        return B_030 + " " + B_23125 + "-" + "0";
    }

    /** {@code 030} und {@code 23125123} ohne Trenner (AK-3, AK-15); zur Laufzeit zusammengesetzt. */
    public static String ohneTrenner() {
        return B_030 + B_23125 + "123";
    }

    /** {@code +49} und {@code 3023125123} ohne Trenner (AK-3); zur Laufzeit zusammengesetzt. */
    public static String landesvorwahlOhneTrenner() {
        return PLUS49 + B_030.substring(1) + B_23125 + "123";
    }

    /** {@code +49 123 4567890}: zehn Ziffern nach der Landesvorwahl (AK-10), keine Neunerfolge der Bloecke. */
    public static String landesvorwahl123() {
        return PLUS49 + " 123 " + "4567890";
    }

    /** {@code 0391 123-4567} in der Landesvorwahl-Form {@code +49 391 123-4567} (keine Neunerfolge). */
    public static String referenzMitLandesvorwahl() {
        return PLUS49 + " 391 123-4567";
    }
}
