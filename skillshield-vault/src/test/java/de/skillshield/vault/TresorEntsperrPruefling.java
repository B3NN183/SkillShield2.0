package de.skillshield.vault;

import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Das Produkt als {@link Pruefling} fuer den Teil "Entsperren" des eingefrorenen Pruefstands (tresor-grundlage T-4,
 * Nachtrag zu T-2, Punkt 2). Die Huelle nutzt nur die oeffentlichen Einstiege des {@link Tresor} ueber die
 * In-Speicher-Ablage aus {@code TresorTestdaten}: {@code Tresor.oeffnen}, {@code entsperren}, {@code namen},
 * {@code eintragLesen}, {@code sperren}. Sie hat keine eigene Zufallsquelle, keine eigene Kryptografie und nicht den
 * Testeinstieg mit gesetzter Iterationszahl. Die Ergebnisse des Produkts werden nicht umgedeutet: ein unerwartetes
 * Ergebnis ist ein Fehler (Ausnahme), kein "falsches Passwort"; die Eintraege, die das Produkt nennt, werden
 * unveraendert durchgereicht (auch bei Ausgang ungleich OK). Ehrlich gesagt ist die Teilklartext-Pruefung des
 * Pruefstands beim {@link Tresor} trivial erfuellt: ein gesperrter Tresor liefert ueber {@code namen()} nie einen
 * Eintrag, es gibt also nie etwas durchzureichen. Wirklich belegt wird "kein Teilklartext" am Format (Teil
 * "Format", {@code TresorProduktPruefling}) und in {@code TresorFuzzTest} ueber die API des Tresors.
 * Schreibt das Produkt beim Entsperren, ist das ebenfalls ein Fehler. Die Schreibwege (Teil "Format") laufen ueber
 * {@link TresorProduktPruefling}. Das Passwort des Aufrufers wird nicht veraendert (der Tresor bekommt eine Kopie).
 */
final class TresorEntsperrPruefling implements Pruefling {

    private final TresorProduktPruefling format = new TresorProduktPruefling();

    @Override
    public boolean strukturLesbar(byte[] datei) {
        SpeicherAblage ablage = new SpeicherAblage(datei);
        Tresor tresor = Tresor.oeffnen(ablage::lesen, ablage::ersetzen);
        return tresor.zustand() != TresorZustand.NICHT_LESBAR;
    }

    @Override
    public Entsperrung entsperren(byte[] datei, char[] passwort) {
        SpeicherAblage ablage = new SpeicherAblage(datei);
        Tresor tresor = Tresor.oeffnen(ablage::lesen, ablage::ersetzen);
        TresorErgebnis ergebnis = tresor.entsperren(passwort.clone());
        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        for (String name : tresor.namen().namen()) {
            eintraege.put(name, tresor.eintragLesen(name).inhalt().orElse(new byte[0]));
        }
        tresor.sperren();
        if (ablage.schreibungen() != 0) {
            throw new IllegalStateException("Schreibung beim Entsperren");
        }
        return new Entsperrung(ausgang(ergebnis), eintraege);
    }

    private static Ausgang ausgang(TresorErgebnis ergebnis) {
        switch (ergebnis) {
            case OK:
                return Ausgang.OK;
            case NICHT_LESBAR:
                return Ausgang.NICHT_LESBAR;
            case PASSWORT_FALSCH_ODER_VERAENDERT:
                return Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT;
            default:
                throw new IllegalStateException("Ergebnis des Entsperrens");
        }
    }

    @Override
    public byte[] verschluesseln(char[] passwort, SortedMap<String, byte[]> eintraege) {
        return format.verschluesseln(passwort, eintraege);
    }

    @Override
    public List<byte[]> verschluesselnMehrfach(char[] passwort, SortedMap<String, byte[]> eintraege, int anzahl) {
        return format.verschluesselnMehrfach(passwort, eintraege, anzahl);
    }

    @Override
    public int ableitungen() {
        return Schluesselableitung.ableitungen();
    }

    @Override
    public String toString() {
        return "TresorEntsperrPruefling";
    }
}
