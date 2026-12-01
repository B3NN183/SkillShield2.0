package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilLeserHilfen.datei;
import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Gemeinsame Hilfen der Tests des Profil-Erkenners (profil-grundlage T-4). Alle Namen und Woerter sind erfunden.
 * Meldungen der Hilfen nennen nur Fall-IDs, Positionen und Zahlen, nie Text- oder Profilinhalt.
 */
final class ProfilErkennerHilfen {

    private ProfilErkennerHilfen() {
    }

    /** Der Erkenner einer gueltigen Datei aus Kopf und den Zeilen; bricht ab, wenn die Datei nicht laedt. */
    static Recognizer erkenner(String... zeilen) {
        ProfilZustand z = ProfilLeserHilfen.lesen(datei(zeilen));
        assertEquals(ProfilZustand.Art.GELADEN, z.art(), "Testprofil laedt nicht, Fehler: "
                + ProfilLeserHilfen.fehlerListe(z));
        return z.erkenner();
    }

    /** Profil A (Abschnitt PROGRAMM, {@code wort = ArvisPro}, Stufe sicher). */
    static Recognizer profilA() {
        return erkenner("[PROGRAMM]", "anzeige = Programm", "stufe = sicher", "wort = ArvisPro");
    }

    /** Ein Fund als {@code TYP[start,end)konfidenz:quelle} ohne Originalwert. */
    static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    /** Die Funde als Liste von Beschreibungen. */
    static List<String> beschreibe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        for (Finding f : funde) {
            liste.add(beschreibe(f));
        }
        return liste;
    }

    /** Die Erwartung eines Fundes ueber das erste Vorkommen von {@code wort} im Text. */
    static String erwartet(String text, String wort, String typ, double konfidenz, String quelle) {
        int von = text.indexOf(wort);
        return typ + "[" + von + "," + (von + wort.length()) + ")" + konfidenz + ":" + quelle;
    }

    /** Ob genau ein Fund vorliegt, der das erste Vorkommen von {@code wort} abdeckt. */
    static boolean genauEinFundUeber(Recognizer erkenner, String text, String wort) {
        List<Finding> funde = erkenner.detect(text);
        if (funde.size() != 1) {
            return false;
        }
        Finding f = funde.get(0);
        int von = text.indexOf(wort);
        return von >= 0 && f.start() == von && f.end() == von + wort.length()
                && text.substring(f.start(), f.end()).equals(f.originalValue());
    }

    /** Pruefung der Fundliste einer Textfolge: Bereiche, Originalwert, Reihenfolge, Ueberlappungsfreiheit. */
    static boolean wohlgeformt(String text, List<Finding> funde) {
        int ende = 0;
        for (Finding f : funde) {
            if (f.start() < ende || f.end() > text.length()
                    || !text.substring(f.start(), f.end()).equals(f.originalValue())) {
                return false;
            }
            ende = f.end();
        }
        return true;
    }
}
