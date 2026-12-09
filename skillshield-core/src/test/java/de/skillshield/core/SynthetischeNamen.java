package de.skillshield.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Zentrale Testdaten fuer Personennamen (Plan personennamen-erkennung, Kapitel 6.2; Anforderung D-18, AK-32). Alle
 * Namen sind erfunden: Vornamen kommen aus einer festen kurzen Liste, Nachnamen werden nur aus erkennbar unechten
 * Bausteinen gebildet (Vorsilben {@link #VORSILBEN} plus Endungen {@link #ENDUNGEN}). Mit einem erfundenen Nachnamen
 * ergibt auch ein gewoehnlicher Vorname eine Person, die es nicht gibt. Einzige Ausnahme in allen Testdaten ist der
 * Name im Referenz-Ticket des Nutzers; er steht in keiner neuen Datei als Literal (Plan P-9), Tests lesen ihn zur
 * Laufzeit aus dem Ticket.
 *
 * <p>Zusammengesetzt wird nur hier: Ausserhalb dieser Klasse bildet kein Test einen Namen aus Teilen (zum Beispiel
 * {@code "Beispiel" + "mann"}), damit der Waechter {@code NamenWaechterTest} jeden Namen im Quelltext sieht. Die
 * Generatoren der folgenden Tasks nehmen ihre Namen ausschliesslich aus den Methoden dieser Klasse (Zufall mit einem
 * uebergebenen {@link Random}, damit ein fester Seed die Folge festlegt). Die Konstanten und Methoden sind nach
 * Abnahme von T-1 eingefroren; es sind nur Ergaenzungen erlaubt.
 */
public final class SynthetischeNamen {

    /** Die acht Vornamen (D-18); der sechste traegt den Umlaut der Anforderung (AK-2). */
    public static final List<String> VORNAMEN = List.of("Anna", "Berta", "Carl", "Dora", "Emil", "Frieda",
            "J" + (char) 0xFC + "rgen", "Maria");

    /** Die Vorsilben der Nachnamen; die letzte ist der Baustein mit Umlaut (D-18). */
    public static final List<String> VORSILBEN = List.of("Beispiel", "Muster", "Test", "Demo", "Probe", "Fiktiv",
            "Pr" + (char) 0xFC + "f");

    /** Die Endungen der Nachnamen. */
    public static final List<String> ENDUNGEN = List.of("mann", "frau", "berg", "stein", "hof");

    /** Die Partikel der Namensfolge (Anforderung D-8), kleingeschrieben. */
    public static final List<String> PARTIKEL = List.of("von", "van", "de", "zu", "vom", "zur", "der", "den", "ten",
            "ter");

    /** Nachname aus Vorsilbe 0 und Endung 0 (AK-1). */
    public static final String BEISPIELMANN = nachname(0, 0);

    /** Nachname aus Vorsilbe 0 und Endung 1 (AK-4). */
    public static final String BEISPIELFRAU = nachname(0, 1);

    /** Nachname aus Vorsilbe 1 und Endung 1 (AK-1). */
    public static final String MUSTERFRAU = nachname(1, 1);

    /** Nachname aus Vorsilbe 2 und Endung 0 (AK-1). */
    public static final String TESTMANN = nachname(2, 0);

    /** Nachname aus Vorsilbe 3 und Endung 2 (AK-1). */
    public static final String DEMOBERG = nachname(3, 2);

    /** Nachname aus Vorsilbe 4 und Endung 3 (AK-2). */
    public static final String PROBESTEIN = nachname(4, 3);

    /** Nachname mit Umlaut-Baustein, Vorsilbe 6 und Endung 3. */
    public static final String PRUEFSTEIN = nachname(6, 3);

    /** Doppelname mit Bindestrich (AK-2). */
    public static final String BEISPIEL_MUSTERFRAU = VORSILBEN.get(0) + "-" + MUSTERFRAU;

    /** Name mit Apostroph (AK-2). */
    public static final String O_BEISPIEL = "O'" + VORSILBEN.get(0);

    /** Vorname 0. */
    public static final String ANNA = VORNAMEN.get(0);

    /** Vorname 2. */
    public static final String CARL = VORNAMEN.get(2);

    /** Vorname 6 mit Umlaut. */
    public static final String JUERGEN = VORNAMEN.get(6);

    /** Namensfolge aus Vorname 0 und {@link #BEISPIELFRAU} (AK-4, AK-8, AK-9). */
    public static final String ANNA_BEISPIELFRAU = ANNA + " " + BEISPIELFRAU;

    /** Namensfolge aus Vorname 2 und {@link #TESTMANN} (AK-5, AK-9). */
    public static final String CARL_TESTMANN = CARL + " " + TESTMANN;

    private SynthetischeNamen() {
    }

    private static String nachname(int vorsilbe, int endung) {
        return VORSILBEN.get(vorsilbe) + ENDUNGEN.get(endung);
    }

    /** Der Nachname aus Vorsilbe und Endung (Indizes in {@link #VORSILBEN} und {@link #ENDUNGEN}). */
    public static String nachnameAus(int vorsilbe, int endung) {
        return nachname(vorsilbe, endung);
    }

    /** Alle Nachnamen aus Vorsilbe und Endung, Vorsilben aussen, Endungen innen (35 Namen). */
    public static List<String> alleNachnamen() {
        List<String> alle = new ArrayList<>();
        for (int v = 0; v < VORSILBEN.size(); v++) {
            for (int e = 0; e < ENDUNGEN.size(); e++) {
                alle.add(nachname(v, e));
            }
        }
        return List.copyOf(alle);
    }

    // ------------------------------------------------------------------ Zufall fuer Generatoren

    private static <T> T wahl(List<T> liste, Random zufall) {
        Objects.requireNonNull(zufall, "zufall");
        return liste.get(zufall.nextInt(liste.size()));
    }

    /** Ein zufaelliger Vorname. */
    public static String vorname(Random zufall) {
        return wahl(VORNAMEN, zufall);
    }

    /** Ein zufaelliger Nachname aus Vorsilbe und Endung (auch mit dem Umlaut-Baustein). */
    public static String nachname(Random zufall) {
        return wahl(VORSILBEN, zufall) + wahl(ENDUNGEN, zufall);
    }

    /** Ein zufaelliger Doppelname mit Bindestrich: Vorsilbe, {@code -}, Nachname. */
    public static String doppelname(Random zufall) {
        return wahl(VORSILBEN, zufall) + "-" + nachname(zufall);
    }

    /** Ein zufaelliger Name mit Apostroph: {@code O'} und eine Vorsilbe. */
    public static String apostrophname(Random zufall) {
        return "O'" + wahl(VORSILBEN, zufall);
    }

    /** Der Genitiv eines Namens: der Name mit angehaengtem {@code s}. */
    public static String genitiv(String name) {
        return Objects.requireNonNull(name, "name") + "s";
    }

    /** Eine Namensfolge aus Vorname und Nachname. */
    public static String folge(Random zufall) {
        return vorname(zufall) + " " + nachname(zufall);
    }

    /** Eine Namensfolge mit Partikel: Vorname, Partikel, Nachname. */
    public static String folgeMitPartikel(Random zufall) {
        return vorname(zufall) + " " + wahl(PARTIKEL, zufall) + " " + nachname(zufall);
    }

    /** Eine Namensfolge mit Initiale: ein Grossbuchstabe, Punkt, Leerzeichen, Nachname. */
    public static String folgeMitInitiale(Random zufall) {
        return vorname(zufall).charAt(0) + ". " + nachname(zufall);
    }
}
