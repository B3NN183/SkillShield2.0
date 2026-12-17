package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildKorpusSaetze.Korpus;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Die Bereinigung erzeugt keinen Fund und keinen verlorenen Fund (datei-import-screenshots AK-20, Leitlinie
 * "Fehlalarme sind fast so schaedlich wie Luecken", Plan Kap. 10): Jeder Satz des Referenz-Tickets und aller
 * vorhandenen Positiv- und Negativkorpora des Kerns, mit eingestreuten Ligaturen, geschuetzten Leerzeichen und weichen
 * Trennstrichen als Ausgabe der Texterkennung, ergibt nach der Bereinigung dieselben Funde (Typ, Fundtext, Lage,
 * Konfidenz, Quelle) wie der Satz selbst. Erst Satz fuer Satz an {@code BildBereinigung}, dann je Korpus als ein
 * ganzer Text ueber die Fassade mit fester Ausgabe. Versionsnummern, Datumsangaben, Ticket- und Change-Nummern und
 * Fachbegriffe der Korpora aendern sich dabei nicht (der Text ist zeichengleich).
 */
class BildBereinigungFehlalarmTest {

    private static final Function<String, List<Finding>> SCANNER = DateiTestHilfe.standard();

    private static List<String> funde(String text) {
        return DateiTestHilfe.beschreibe(SCANNER.apply(text));
    }

    @Test
    void jederSatzDerKorpora_ergibtNachDerBereinigungDieselbenFundeWieDerSatz() {
        List<String> abweichend = new ArrayList<>();
        int saetze = 0;
        int veraendert = 0;
        int funde = 0;
        for (Korpus k : BildKorpusSaetze.alle()) {
            for (int i = 0; i < k.saetze().size(); i++) {
                String satz = k.saetze().get(i);
                String stoer = k.stoer().get(i);
                String bereinigt = BildBereinigung.bereinigen(stoer).text();
                saetze++;
                veraendert += stoer.equals(satz) ? 0 : 1;
                List<String> soll = funde(satz);
                funde += soll.size();
                if (!bereinigt.equals(satz) || !soll.equals(funde(bereinigt))) {
                    abweichend.add(k.quelle() + "#" + i);
                }
            }
        }
        assertEquals(List.of(), abweichend, "Text und Funde nach der Bereinigung gleich dem Satz");
        assertTrue(saetze > 1000, "die Korpora wurden gefunden: " + saetze);
        assertTrue(veraendert > saetze / 2, "die Stoerfassungen sind wirklich anders: " + veraendert);
        assertTrue(funde > 0, "das Referenz-Ticket liefert Funde, der Vergleich ist nicht leer: " + funde);
    }

    @Test
    void jederKorpusAlsGanzerText_ergibtUeberDieFassadeDenselbenTextUndDieselbenFunde() throws DateiAbgelehnt {
        for (Korpus k : BildKorpusSaetze.alle()) {
            String soll = String.join("\n", k.saetze());
            String stoer = String.join("\n", k.stoer());
            BildDatei.Ergebnis e = BildFassadeHilfe.lesen(stoer);
            assertEquals(soll, e.text(), k.quelle() + ": Text zeichengleich");
            assertEquals(funde(soll), funde(e.text()), k.quelle() + ": Funde gleich");
            assertTrue(e.bericht().aufgeloesteZeichen() + e.bericht().entfernteZeichen() > 0, k.quelle());
        }
    }

    @Test
    void ticketNummernVersionenDatenUndFachbegriffe_bleibenZeichengleich() throws DateiAbgelehnt {
        String text = "Ticket #48213 CHG0012345 Version 4.2.1 vom 24.11.2026 um 08:15 Uhr, Fehler 0x80070005 "
                + "im Dienst Terminalserver und der Datensicherung";
        assertEquals(text, BildFassadeHilfe.lesen(text).text());
        assertEquals(funde(text), funde(BildBereinigung.bereinigen(text).text()));
    }
}
