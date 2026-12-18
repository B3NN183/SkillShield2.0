package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.bild.BildPruefbilder.Bild;
import de.skillshield.io.bild.BildPruefbilder.LeckStelle;
import de.skillshield.io.bild.EchteErkennung.Entscheidung;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Selbsttest des oeffentlichen Zugangs zu den Pruefbildern ({@link BildPruefbilder}) und der Regel der Voraussetzung
 * ({@link EchteErkennung}, D-30), datei-import-screenshots T-13. Ohne Texterkennung; die Bilder werden nur gezeichnet.
 */
class BildPruefbilderTest {

    private static final int STELLEN = 43;
    private static final int METADATEN = 33;
    private static final int PIXEL_ANFANG = 101;
    private static final int PIXEL_ENDE = 110;
    private static final int PNG_KENNUNG = 0x89;

    @Test
    void esGibtDreiTicketFassungenUndZwanzigPositivbilder_alsGueltigeBilddateien() {
        List<Bild> ticket = BildPruefbilder.referenzTicket();
        assertEquals(3, ticket.size());
        List<Bild> positiv = BildPruefbilder.positivBilder();
        assertEquals(BildPruefbilder.POSITIV_ANZAHL, positiv.size());
        Set<String> namen = new HashSet<>();
        for (Bild b : positiv) {
            assertTrue(namen.add(b.name()), "Kennung doppelt");
        }
        for (Bild b : ticket) {
            assertEquals(PNG_KENNUNG, b.bytes()[0] & 0xFF, "eine PNG-Datei: " + b.name());
            assertTrue(b.toString().startsWith("Bild[" + b.name() + ", bytes="), "die Textform nennt Name und Groesse");
        }
    }

    @Test
    void esGibt43LeckstellenOhneLuecke_undGenauEineIstUngueltigGebaut() {
        List<LeckStelle> stellen = BildPruefbilder.leckstellen();
        assertEquals(STELLEN, stellen.size());
        Set<Integer> nummern = new HashSet<>();
        int abgelehnt = 0;
        int pixel = 0;
        for (LeckStelle s : stellen) {
            assertTrue(nummern.add(s.nr()), "Nummer doppelt");
            assertTrue(s.nr() <= METADATEN || s.nr() >= PIXEL_ANFANG && s.nr() <= PIXEL_ENDE, "Nummer " + s.nr());
            assertTrue(s.bytes().length > 0, "Bytes der Stelle " + s.nr());
            assertFalse(s.toString().contains(s.marke()), "die Textform nennt die Marke nicht");
            abgelehnt += s.abgelehnt() ? 1 : 0;
            pixel += s.pixeltext() ? 1 : 0;
        }
        assertEquals(1, abgelehnt, "genau eine ungueltig gebaute Stelle");
        assertEquals(6, pixel, "sechs Stellen mit Pixeltext (101 bis 106)");
    }

    @Test
    void dieRegelDerVoraussetzung_ueberspringtOhneTesseractUndSchlaegtMitDerPflichtFehl_D30() {
        assertEquals(Entscheidung.LAUFEN, EchteErkennung.entscheide(true, false));
        assertEquals(Entscheidung.LAUFEN, EchteErkennung.entscheide(true, true));
        assertEquals(Entscheidung.UEBERSPRINGEN, EchteErkennung.entscheide(false, false));
        assertEquals(Entscheidung.FEHLSCHLAGEN, EchteErkennung.entscheide(false, true));
    }
}
