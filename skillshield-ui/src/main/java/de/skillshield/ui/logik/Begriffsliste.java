package de.skillshield.ui.logik;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.vault.TresorErgebnis;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Sicht der Liste "Eigene Begriffe verwalten" fuer den Dialog (eigene-begriffe T-4, Plan 1.8; D-10, AK-39 bis AK-42).
 * Die Liste haelt keinen eigenen Stand: {@link #zeilen()} und {@link #anzahl()} lesen bei jedem Aufruf den Stand der
 * {@link Begriffsbedienung}; werden die Begriffe nicht mehr angewendet (zum Beispiel nach "Tresor wurde veraendert"),
 * ist die Liste leer. Oeffnen und Schliessen schreiben nichts (AK-42); geschrieben wird nur in {@link #entfernen}.
 * Begriffe stehen nur in {@link #zeilen()} (fuer den Dialog, reiner Text) und nie in einer Meldung, einem
 * {@code toString()} oder einer Ausnahme (D-14).
 */
public final class Begriffsliste {

    /**
     * Eine Zeile der Liste: der Begriff und der Anzeigename seiner Art (reiner Text, nie als HTML auszuwerten).
     *
     * @param begriff das gemerkte Wort
     * @param art     Anzeigename der Art
     */
    public record Zeile(String begriff, String art) {

        /** Nie Begriff oder Art. */
        @Override
        public String toString() {
            return "Zeile";
        }
    }

    private final Begriffsbedienung bedienung;
    private final Dialoge dialoge;
    private final BooleanSupplier neuLesen;
    private final Consumer<String> meldung;

    /**
     * @param bedienung die Bedienung der Begriffe
     * @param dialoge   fuer die Bestaetigung und den Fehlerdialog
     * @param neuLesen  liest den Eintrag neu und liefert {@code false}, wenn nicht gelesen wurde (laufende
     *                  Tresor-Handlung); dann wird nicht geschrieben
     * @param meldung   nimmt die Meldung zum Ergebnis an (die Sitzung zeigt sie in der Statusleiste)
     */
    Begriffsliste(Begriffsbedienung bedienung, Dialoge dialoge, BooleanSupplier neuLesen,
                  Consumer<String> meldung) {
        this.bedienung = Objects.requireNonNull(bedienung, "bedienung");
        this.dialoge = Objects.requireNonNull(dialoge, "dialoge");
        this.neuLesen = Objects.requireNonNull(neuLesen, "neuLesen");
        this.meldung = Objects.requireNonNull(meldung, "meldung");
    }

    /** Je Begriff eine Zeile in Eintragsreihenfolge (Abschnitte nach Typ, darin Merkreihenfolge). */
    public List<Zeile> zeilen() {
        List<Zeile> zeilen = new ArrayList<>();
        for (EigeneBegriffe.Begriff b : bedienung.begriffe()) {
            zeilen.add(new Zeile(b.wort(), b.anzeige()));
        }
        return List.copyOf(zeilen);
    }

    /** Zahl der Begriffe (die Zahl der Zeilen). */
    public int anzahl() {
        return bedienung.begriffe().size();
    }

    /** Der Text der leeren Liste (AK-39). */
    public String leertext() {
        return Texte.KEINE_EIGENEN_BEGRIFFE;
    }

    /**
     * Entfernt den Begriff der Zeile {@code index} (Plan 1.8): fragt mit {@link Dialoge#begriffEntfernenBestaetigt()}
     * (bei "Abbrechen" geschieht nichts, die Meldung ist leer); liest neu; ist der Begriff zeichengleich nicht mehr da,
     * wird nichts geschrieben ({@link Texte#BEGRIFF_SCHON_ENTFERNT}, AK-41); sonst wird der Stand ohne ihn
     * geschrieben (der Eintrag bleibt auch ohne Begriffe bestehen, AK-40). Scheitert das Schreiben, gelten die Texte
     * des Tresors unveraendert mit {@link Texte#NICHTS_ENTFERNT}; ausser nach "gesperrt" zeigt ein Fehlerdialog sie.
     *
     * @return die Meldung (auch an die Statusleiste gegeben); leer, wenn nichts gefragt oder getan wurde
     * @throws IndexOutOfBoundsException bei einer Zeile ausserhalb der Liste (Meldung nur mit Zahlen)
     */
    public String entfernen(int index) {
        List<EigeneBegriffe.Begriff> aktuell = bedienung.begriffe();
        String wort = aktuell.get(Objects.checkIndex(index, aktuell.size())).wort();
        if (!dialoge.begriffEntfernenBestaetigt()) {
            return "";
        }
        String text;
        boolean fehlerdialog = false;
        if (!neuLesen.getAsBoolean()) {
            // ohne frisches Lesen wird nie mit altem Stand geschrieben
            text = Texte.BEGRIFFE_SPERRE_HANDLUNG + Texte.NICHTS_ENTFERNT;
        } else if (bedienung.zustand() != Begriffszustand.ANGEWENDET) {
            Optional<Tresorbedienung.Antwort> veraendert = bedienung.leseVeraendert(Texte.NICHTS_ENTFERNT);
            text = veraendert.map(Tresorbedienung.Antwort::meldung)
                    .orElse(bedienung.sperrgrund().orElse("") + Texte.NICHTS_ENTFERNT);
            fehlerdialog = veraendert.isPresent();
        } else if (bedienung.begriffe().stream().noneMatch(b -> b.wort().equals(wort))) {
            text = Texte.BEGRIFF_SCHON_ENTFERNT;
        } else {
            Tresorbedienung.Antwort antwort = bedienung.entfernen(wort);
            text = antwort.erfolg() ? Texte.BEGRIFF_ENTFERNT : antwort.meldung();
            fehlerdialog = !antwort.erfolg()
                    && bedienung.letztesErgebnis().filter(e -> e != TresorErgebnis.GESPERRT).isPresent();
        }
        meldung.accept(text);
        if (fehlerdialog) {
            dialoge.fehler(text);
        }
        return text;
    }

    /** Nur die Zahl, nie ein Begriff. */
    @Override
    public String toString() {
        return "Begriffsliste[anzahl=" + anzahl() + "]";
    }
}
