package de.skillshield.core.profil;

import java.util.List;
import java.util.Set;

/**
 * Ein geprueftes Profilsegment: der Abschnitt einer gueltigen Profildatei mit Typ, Konfidenz, Schreibweise,
 * Kontextwoertern, Ausnahmen, Anzeigename und den Eintraegen je Art. Nur paketintern; den Erkenner baut ein spaeterer
 * Schritt aus diesen Daten. Alle Listen und Mengen sind unveraenderlich. Kontext- und Ausnahmewoerter stehen
 * gefaltet ({@link ProfilZeichen#falte(String)}). Das {@code toString()} nennt keinen Inhalt.
 *
 * @param typ         der Typname des Abschnitts
 * @param konfidenz   die Konfidenz der Stufe
 * @param schreibweise die Schreibweise
 * @param kontext     gefaltete Kontextwoerter (leer: keine Bedingung)
 * @param ausser      gefaltete Ausnahmewoerter
 * @param anzeige     der Anzeigename (Vorgabe: der Typname)
 * @param woerter     Eintraege der Art {@code wort}, wie geschrieben
 * @param praefixe    Eintraege der Art {@code praefix}, wie geschrieben
 * @param muster      Eintraege der Art {@code muster}, wie geschrieben
 */
record Abschnitt(String typ, double konfidenz, Schreibweise schreibweise, Set<String> kontext, Set<String> ausser,
        String anzeige, List<String> woerter, List<String> praefixe, List<String> muster) {

    /** Konfidenz der Stufe {@code sicher}. */
    static final double SICHER = 0.95;
    /** Konfidenz der Stufe {@code wahrscheinlich} (Vorgabe). */
    static final double WAHRSCHEINLICH = 0.80;
    /** Konfidenz der Stufe {@code fraglich}. */
    static final double FRAGLICH = 0.50;

    /** Schreibweise der festen Zeichen (D-6). */
    enum Schreibweise {
        GENAU, EGAL, GROSS
    }

    Abschnitt {
        kontext = Set.copyOf(kontext);
        ausser = Set.copyOf(ausser);
        woerter = List.copyOf(woerter);
        praefixe = List.copyOf(praefixe);
        muster = List.copyOf(muster);
    }

    /** Zahl der Eintraege aller Arten. */
    int eintraege() {
        return woerter.size() + praefixe.size() + muster.size();
    }

    @Override
    public String toString() {
        return "Abschnitt[eintraege=" + eintraege() + "]";
    }
}
