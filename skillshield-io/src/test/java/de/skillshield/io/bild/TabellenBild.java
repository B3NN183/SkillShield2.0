package de.skillshield.io.bild;

import de.skillshield.io.bild.PruefbildMaler.Farben;
import de.skillshield.io.bild.PruefbildMaler.Format;
import de.skillshield.io.bild.PruefbildMaler.Gezeichnet;
import de.skillshield.io.bild.PruefbildMaler.Parameter;
import java.util.ArrayList;
import java.util.List;

/**
 * Das Tabellen-Pruefbild (datei-import-screenshots T-4, AK-18): eine Ticket-Ansicht mit 20 Zeilen, links die
 * Beschriftung, rechts der Wert, jede Zelle einzeilig, beide auf derselben Grundlinie. Der Soll-Text einer Zeile ist
 * {@code Beschriftung Wert} mit einem Leerzeichen (die Beschriftung steht zuerst und endet mit {@code :}). Die Werte
 * sind erfundene Betriebsangaben ohne schuetzenswerten Wert (die Selbstpruefung verlangt 0 Funde). Gemessen wird erst
 * ab T-5: mindestens 90 Prozent der Zeilen muessen Beschriftung und Wert in derselben Textzeile liefern.
 */
final class TabellenBild {

    private static final String[][] ZEILEN = {
        {"Ticket:", "#47110"}, {"Titel:", "Export hängt"}, {"Status:", "In Arbeit"}, {"Priorität:", "2"},
        {"Kategorie:", "Berechtigungsfehler"}, {"Bereich:", "Anwendungen"}, {"Erstellt:", "12.03.2026 08:15"},
        {"Geändert:", "14.03.2026 16:40"}, {"Version:", "4.2"}, {"Change:", "CHG0012345"},
        {"Betrifft:", "Abrechnungsexport"}, {"Auswirkung:", "12 Arbeitsplätze"}, {"Dringlichkeit:", "Hoch"},
        {"Frist:", "20.03.2026"}, {"Zuordnung:", "Team Betrieb"}, {"Ursache:", "Zeitüberschreitung"},
        {"Maßnahme:", "Dienst neu gestartet"}, {"Aufwand:", "45 Minuten"}, {"Rückmeldung:", "Ausstehend"},
        {"Lösung:", "Update eingespielt"}};

    private TabellenBild() { }

    /** Die Zeichenparameter. */
    static Parameter parameter() {
        return Parameter.von("Dialog", 13, Farben.DUNKEL_AUF_HELL, Format.PNG);
    }

    /** Die Zeilen zum Zeichnen. */
    static List<String[]> paare() {
        List<String[]> l = new ArrayList<>();
        for (String[] z : ZEILEN) {
            l.add(new String[] {z[0], z[1]});
        }
        return l;
    }

    /** Der Soll-Text: je Zeile {@code Beschriftung Wert}. */
    static List<String> zeilen() {
        return BildFehlalarmKorpus.soll(paare());
    }

    /** Zeichnet das Bild. */
    static Gezeichnet zeichne() {
        return PruefbildMaler.zeichneTabelle(paare(), parameter());
    }
}
