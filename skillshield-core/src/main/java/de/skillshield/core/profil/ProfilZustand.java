package de.skillshield.core.profil;

import de.skillshield.core.recognizer.Recognizer;
import java.util.AbstractMap;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Ergebnis der Profilpruefung: einer von drei Zustaenden (D-10, D-12).
 *
 * <ul>
 * <li>{@link Art#KEIN_PROFIL}: es gibt keine Datei ({@link #keinProfil()});</li>
 * <li>{@link Art#GELADEN}: die Datei ist fehlerfrei; Name, Zahl der Eintraege und Pruefsumme sind verfuegbar. Diesen
 * Zustand erzeugt nur {@link ProfilLeser};</li>
 * <li>{@link Art#FEHLERHAFT}: die Datei ist abgelehnt; die Fehler (hoechstens 10, aufsteigend nach Zeile) und der
 * Hinweis auf weitere Fehler sind verfuegbar ({@link #fehlerhaft(List, boolean)}).</li>
 * </ul>
 *
 * <p>Es gibt kein halb geladenes Profil: Im Zustand {@code FEHLERHAFT} gibt es keinen Erkenner und keine Abschnitte.
 * Der Profilname steht nur hier und gehoert nicht in Logs; das {@code toString()} nennt nur die Art, die Zahl der
 * Eintraege und die Zahl der Fehler. Ausnahmen haben feste Meldungen ohne Dateiinhalt. Typ- und Anzeigenamen
 * ({@link #anzeigenamen()}) sind Inhalt des Profils: Nur {@code toString()} der Sicht ist inhaltsfrei, Sichten,
 * Eintraege und Kopien duerfen nicht geloggt oder in Meldungen verwendet werden (D-14).
 */
public final class ProfilZustand {

    /** Die drei Zustaende. */
    public enum Art {
        KEIN_PROFIL, GELADEN, FEHLERHAFT
    }

    private static final ProfilZustand KEIN_PROFIL = new ProfilZustand(Art.KEIN_PROFIL, null, 0, null, List.of(),
            false, List.of());

    private final Art art;
    private final String name;
    private final int eintraege;
    private final String pruefsumme;
    private final List<ProfilFehler> fehler;
    private final boolean weitere;
    private final List<Abschnitt> abschnitte;
    private final Recognizer erkenner;

    private ProfilZustand(Art art, String name, int eintraege, String pruefsumme, List<ProfilFehler> fehler,
            boolean weitere, List<Abschnitt> abschnitte) {
        this.art = art;
        this.name = name;
        this.eintraege = eintraege;
        this.pruefsumme = pruefsumme;
        this.fehler = fehler;
        this.weitere = weitere;
        this.abschnitte = abschnitte;
        this.erkenner = art == Art.GELADEN ? new ProfilErkenner(abschnitte) : null;
    }

    /** Der Zustand ohne Datei. */
    public static ProfilZustand keinProfil() {
        return KEIN_PROFIL;
    }

    /**
     * Der Zustand mit abgelehnter Datei.
     *
     * @param fehler  die gemeldeten Fehler, 1 bis {@link ProfilLeser#MAX_GEMELDET}, in der gegebenen Reihenfolge
     * @param weitere ob es weitere, nicht aufgefuehrte Fehler gibt
     * @throws NullPointerException     wenn die Liste oder ein Element {@code null} ist (Meldung {@code fehler})
     * @throws IllegalArgumentException wenn die Liste leer ist, mehr als zehn Fehler hat oder nicht nach Zeilennummer
     *                                  aufsteigend sortiert ist (Meldung {@code fehler})
     */
    public static ProfilZustand fehlerhaft(List<ProfilFehler> fehler, boolean weitere) {
        Objects.requireNonNull(fehler, "fehler");
        for (ProfilFehler f : fehler) {
            Objects.requireNonNull(f, "fehler");
        }
        List<ProfilFehler> kopie = List.copyOf(fehler);
        if (kopie.isEmpty() || kopie.size() > ProfilLeser.MAX_GEMELDET) {
            throw new IllegalArgumentException("fehler");
        }
        for (int i = 1; i < kopie.size(); i++) {
            if (kopie.get(i).zeile() < kopie.get(i - 1).zeile()) {
                throw new IllegalArgumentException("fehler");
            }
        }
        return new ProfilZustand(Art.FEHLERHAFT, null, 0, null, kopie, weitere, List.of());
    }

    /** Der Zustand mit fehlerfreier Datei; nur {@link ProfilLeser} erzeugt ihn. */
    static ProfilZustand geladen(String name, int eintraege, String pruefsumme, List<Abschnitt> abschnitte) {
        return new ProfilZustand(Art.GELADEN, name, eintraege, pruefsumme, List.of(), false,
                List.copyOf(abschnitte));
    }

    /** Der Zustand. */
    public Art art() {
        return art;
    }

    /**
     * Der Profilname (nur im Oberflaechentext, nie in Logs).
     *
     * @throws IllegalStateException wenn der Zustand nicht {@code GELADEN} ist
     */
    public String name() {
        nurGeladen();
        return name;
    }

    /** Zahl der Eintraege mit einer Art; ausserhalb von {@code GELADEN} 0. */
    public int eintraege() {
        return eintraege;
    }

    /**
     * Die Pruefsumme (SHA-256 der Dateibytes, 64 Hexzeichen in Kleinbuchstaben).
     *
     * @throws IllegalStateException wenn der Zustand nicht {@code GELADEN} ist
     */
    public String pruefsumme() {
        nurGeladen();
        return pruefsumme;
    }

    /** Die gemeldeten Fehler, hoechstens 10, aufsteigend nach Zeile; ausserhalb von {@code FEHLERHAFT} leer. */
    public List<ProfilFehler> fehler() {
        return fehler;
    }

    /** Ob es weitere, nicht aufgefuehrte Fehler gibt; ausserhalb von {@code FEHLERHAFT} {@code false}. */
    public boolean weitereFehler() {
        return weitere;
    }

    /**
     * Der Erkenner des Profils (Arten {@code wort} und {@code praefix}; Muster folgen mit T-5). Er entsteht beim
     * Laden und ist unveraenderlich.
     *
     * @throws IllegalStateException wenn der Zustand nicht {@code GELADEN} ist, mit der festen Meldung
     *                               {@code kein Erkenner}
     */
    public Recognizer erkenner() {
        if (erkenner == null) {
            throw new IllegalStateException("kein Erkenner");
        }
        return erkenner;
    }

    /**
     * Typname auf Anzeigename, nur im Zustand {@code GELADEN}; sonst leer. Die Abbildung ist unveraenderlich, ihr
     * {@code toString()} nennt nur die Zahl der Eintraege. Nur {@code toString()} der Sicht ist inhaltsfrei. Sichten
     * ({@code entrySet()}, {@code keySet()}, {@code values()}), einzelne Eintraege und Kopien enthalten Typ- und
     * Anzeigenamen aus dem Profil und duerfen nicht geloggt oder in Meldungen verwendet werden (D-14).
     */
    public Map<String, String> anzeigenamen() {
        Map<String, String> namen = new LinkedHashMap<>();
        for (Abschnitt a : abschnitte) {
            namen.put(a.typ(), a.anzeige());
        }
        return new Anzeigenamen(Collections.unmodifiableMap(namen));
    }

    /** Unveraenderliche Sicht auf die Anzeigenamen mit inhaltsfreiem {@code toString()}. */
    private static final class Anzeigenamen extends AbstractMap<String, String> {
        private final Map<String, String> daten;

        Anzeigenamen(Map<String, String> daten) {
            this.daten = daten;
        }

        @Override
        public Set<Map.Entry<String, String>> entrySet() {
            return daten.entrySet();
        }

        @Override
        public String toString() {
            return "Anzeigenamen[eintraege=" + daten.size() + "]";
        }
    }

    /** Die gepruefte Abschnittsliste (nur paketintern); ausserhalb von {@code GELADEN} leer. */
    List<Abschnitt> abschnitte() {
        return abschnitte;
    }

    private void nurGeladen() {
        if (art != Art.GELADEN) {
            throw new IllegalStateException("kein Profil geladen");
        }
    }

    @Override
    public String toString() {
        return "ProfilZustand[art=" + art + ", eintraege=" + eintraege + ", fehler=" + fehler.size() + "]";
    }
}
