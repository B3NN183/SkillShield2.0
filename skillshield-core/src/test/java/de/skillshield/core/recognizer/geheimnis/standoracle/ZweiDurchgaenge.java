package de.skillshield.core.recognizer.geheimnis.standoracle;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.List;

/**
 * Die zwei Durchgaenge der Kontextregel fuer eine Art (Plan Nachtrag "T-5 verkleinert", Punkt 2), gemeinsam fuer den
 * {@code PasswortRecognizer} und den {@code TokenRecognizer}: Der erste Durchgang ({@link KontextRegel}: K1 und
 * Zeilenumbruch) liefert seine Kandidaten unveraendert; der zweite ({@link SchwacheVerbinder}: K2 bis K4) meldet nur
 * Kandidaten, die keinen des ersten beruehren. Die Ergebnisse werden nach dem Beginn zusammengefuehrt; die Liste ist
 * aufsteigend und ueberlappungsfrei.
 *
 * <p>Seit T-8 kommt die {@link Verbindungsregel} dazu (ODBC/ADO, Oracle-Form, Kommandozeile). Sie liest den Text
 * vorab einmal; fuer die Schluessel einer ODBC-Zeichenfolge, die sie auswertet, verwirft der erste Durchgang seinen
 * eigenen Kandidaten (er wuerde den Rest hinter dem Wert mitlesen), sofern er nicht hinter dem Ende des Werts
 * beginnt. Die Kandidaten der Verbindungsregel haben Vorrang bei gleichem Bereich und werden sonst auf die Teile
 * ausserhalb der Kontext-Kandidaten zugeschnitten ({@link Vereinigung}); kein Kandidat der Kontextregel geht dadurch
 * verloren, ausser den verworfenen der ausgewerteten Schluessel.
 */
final class ZweiDurchgaenge {

    private ZweiDurchgaenge() {
    }

    /** Die Kandidaten beider Durchgaenge und der Verbindungsregel, unveraenderlich, aufsteigend, ueberlappungsfrei. */
    static List<Finding> finde(String text, Art art) {
        Verbindungsregel.Ergebnis verbindung = Verbindungsregel.finde(text, art);
        List<Finding> erster = new ArrayList<>();
        KontextRegel.finde(text, art, verbindung.ausgenommen(), erster);
        List<Finding> zweiter = new ArrayList<>();
        SchwacheVerbinder.finde(text, art, erster, zweiter);
        List<Finding> kontext;
        if (zweiter.isEmpty()) {
            kontext = List.copyOf(erster);
        } else {
            List<Finding> kandidaten = new ArrayList<>(erster.size() + zweiter.size());
            int a = 0;
            int b = 0;
            while (a < erster.size() || b < zweiter.size()) {
                boolean ersterZuerst = b >= zweiter.size()
                        || (a < erster.size() && erster.get(a).start() < zweiter.get(b).start());
                kandidaten.add(ersterZuerst ? erster.get(a++) : zweiter.get(b++));
            }
            kontext = List.copyOf(kandidaten);
        }
        if (verbindung.kandidaten().isEmpty()) {
            return kontext;
        }
        return Vereinigung.vereinige(text, kontext, verbindung.kandidaten());
    }
}
