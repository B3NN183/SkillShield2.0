package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Teilart;
import de.skillshield.io.Zufallsdateien;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Serienbrief-Datenverbindung ({@code w:mailMerge} in {@code settings.xml}) wie ein Feld mit externem Laden
 * (datei-import-stufe1 T-7, S-2, G-49): Sie uebersteht sonst Pseudonymisierung und Rueckuebersetzung. Nachweis gegen
 * Fehlalarme am Word-Korpus, an 100 Zufallsdateien und am Referenz-Ticket. Alle Daten sind erfunden.
 */
class WordSerienbriefTest {

    private static final String MARKE = "serienbrief.quarz@example.org";

    private static byte[] mitSerienbrief() {
        return WordAbgelehntTest.ersetzeTeil(new OoxmlBaukasten.Docx().absatz("Betriebshandbuch").bytes(),
                "word/settings.xml", "<w:defaultTabStop", "<w:mailMerge><w:mainDocumentType w:val=\"formLetters\"/>"
                        + "<w:query w:val=\"SELECT * FROM " + MARKE + "\"/></w:mailMerge><w:defaultTabStop");
    }

    @Test
    void bekannteGrenzeG49_eineSerienbriefDatenverbindungLehntDieDateiAb_auchOhneAussenwirkung() {
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(mitSerienbrief()));

        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow());
        OfficeTestHilfe.ohneSpur(e, MARKE);
    }

    @Test
    void korpusZufallsdateienUndReferenzTicketLadenWeiterOhneAblehnung() throws Exception {
        int korpus = 0;
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            if (d.docx()) {
                WordTestHilfe.auszug(d.bytes());
                korpus++;
            }
        }
        for (int i = 0; i < Zufallsdateien.JE_FORMAT; i++) {
            WordTestHilfe.auszug(Zufallsdateien.erzeuge(Zufallsdateien.PruefFormat.DOCX, i).bytes());
        }
        OoxmlBaukasten.Docx ticket = new OoxmlBaukasten.Docx();
        for (String zeile : DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt").split("\n", -1)) {
            ticket.absatz(zeile);
        }
        WordTestHilfe.auszug(ticket.bytes());
        assertEquals(20, korpus);
        DateiTestHilfe.schreibeMessung("t7-s2-serienbrief.txt", List.of("korpus=" + korpus + " zufall="
                + Zufallsdateien.JE_FORMAT + " referenzTicket=1 abgelehnt=0"));
    }
}
