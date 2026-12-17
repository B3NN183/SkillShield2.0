package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import de.skillshield.io.Zeichensatz;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Die Texte fuer Bilder in {@link Texte} (datei-import-screenshots T-10; D-26, D-28, AK-1, AK-7, AK-60 Teil): Name des
 * Formats, Endungsliste von M-1, Statuszeile nach dem Laden, Bericht mit den Zahlen und den festen Saetzen, und die
 * Bild-Fassungen von M-3, M-4, M-7 und M-16. Alle Texte bestehen aus festen Woertern und Zahlen; die Texte der anderen
 * Formate bleiben wortgleich. Die Rueckfrage, der Status waehrend der Erkennung und die uebrigen Meldungen folgen mit
 * T-11.
 */
class TexteBildTest {

    private static final int BREITE = 1920;
    private static final int HOEHE = 1080;
    private static final int ZEILEN = 12;
    private static final int WOERTER = 143;
    private static final int UNSICHER = 7;
    private static final int ZEILEN_UNSICHER = 3;
    private static final int TRENNSTRICH = 2;
    private static final int AUFGELOEST = 4;
    private static final int ENTFERNT = 1;
    private static final String ERKENNUNG_SATZ = "Der Text stammt aus einer Texterkennung. Sie kann Text auslassen "
            + "oder falsch lesen. Vergleichen Sie das Ergebnis mit dem Bild.";
    private static final String NICHT_UEBERNOMMEN_SATZ = "Metadaten, Grafiken und Text, den die Texterkennung nicht "
            + "liest, werden nicht übernommen.";

    private static Dateibericht bericht(Dateiformat f, int woerter, int unsicher) {
        return new Dateibericht(f, Optional.empty(), 1, 0, 0, 0, 0, Optional.empty(), Optional.of(
                new Dateibericht.Bild(BREITE, HOEHE, ZEILEN, woerter, unsicher, ZEILEN_UNSICHER, TRENNSTRICH,
                        AUFGELOEST, ENTFERNT)));
    }

    // ------------------------------------------------------------------------------------------------ Format, M-1

    @Test
    void dasFormatBildHatEinenNamen_undAlleNamenSindVerschieden() {
        assertEquals("Bild (PNG)", Texte.formatName(Dateiformat.PNG));
        assertEquals("Bild (JPEG)", Texte.formatName(Dateiformat.JPEG));
        Set<String> namen = new HashSet<>();
        for (Dateiformat f : Dateiformat.values()) {
            assertFalse(Texte.formatName(f).isBlank(), f.name());
            namen.add(Texte.formatName(f));
        }
        assertEquals(Dateiformat.values().length, namen.size());
    }

    @Test
    void m1NenntPngJpgJpegUndDieAlteListeBleibtWortgleichDavor() {
        assertEquals(".txt, .md, .log, .csv, .docx, .xlsx, .pdf, .png, .jpg, .jpeg", Texte.ERLAUBTE_ENDUNGEN);
        String m1 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.FORMAT));
        assertEquals("Dieses Format wird nicht unterstützt. Erlaubt sind " + Texte.ERLAUBTE_ENDUNGEN + ".", m1);
        for (Dateiformat f : Dateiformat.values()) {
            assertTrue(Texte.ERLAUBTE_ENDUNGEN.contains("." + f.endung()), f.name());
        }
        assertTrue(Texte.ERLAUBTE_ENDUNGEN.contains(".jpeg"), "die zweite Endung von JPEG");
    }

    // ------------------------------------------------------------------------------------------------ Statuszeile

    @Test
    void dieStatuszeileNachDemLadenNenntFormatMasseUndWoerter_nieDenText() {
        assertEquals("Datei geladen: Bild (PNG), 1920 × 1080 Pixel, 143 Wörter",
                Texte.dateiGeladen(bericht(Dateiformat.PNG, WOERTER, UNSICHER), 1));
        assertEquals("Datei geladen: Bild (JPEG), 1920 × 1080 Pixel, 1 Wort",
                Texte.dateiGeladen(bericht(Dateiformat.JPEG, 1, 0), 1));
        assertEquals("Datei geladen: Bild (PNG), 1920 × 1080 Pixel, 0 Wörter",
                Texte.dateiGeladen(bericht(Dateiformat.PNG, 0, 0), 1));
    }

    @Test
    void dieStatuszeilenDerAnderenFormateBleibenWortgleich() {
        Dateibericht text = new Dateibericht(Dateiformat.TXT, Optional.of(Zeichensatz.UTF8), 1, 0, 0, 0, 0);
        assertEquals("Datei geladen: Textdatei, 1 Einheit", Texte.dateiGeladen(text, 1));
        assertEquals("Format: Textdatei. Zeichensatz: UTF-8 ohne Kennung. Einheiten: 1.", Texte.dateibericht(text));
    }

    // ------------------------------------------------------------------------------------------------ Bericht

    @Test
    void derBildberichtBestehtAusFestenTextenUndZahlen() {
        String b = Texte.dateibericht(bericht(Dateiformat.PNG, WOERTER, UNSICHER));
        assertEquals("Format: Bild (PNG). Breite mal Höhe: 1920 × 1080 Pixel. Zeilen: 12. Wörter: 143. "
                + "Unsichere Wörter: 7 (5 %). Zeilen mit unsicheren Wörtern: 3. Zeilen mit Bindestrich am Ende: 2. "
                + "Aufgelöste Zeichen: 4. Entfernte Zeichen: 1. Sprachen: deu, eng. " + ERKENNUNG_SATZ + " "
                + NICHT_UEBERNOMMEN_SATZ, b);
        assertTrue(b.contains(Texte.BILD_BERICHT_SATZ));
        assertFalse(b.contains("Einheiten"), "keine Einheiten bei einem Bild");
    }

    @Test
    void derAnteilDerUnsicherenWoerterIstAufGanzeProzentGerundet_ohneWoerterNull() {
        assertTrue(Texte.dateibericht(bericht(Dateiformat.JPEG, 0, 0)).contains("Unsichere Wörter: 0 (0 %)"));
        assertTrue(Texte.dateibericht(bericht(Dateiformat.JPEG, 2, 1)).contains("Unsichere Wörter: 1 (50 %)"));
        assertTrue(Texte.dateibericht(bericht(Dateiformat.JPEG, 3, 1)).contains("Unsichere Wörter: 1 (33 %)"));
        assertTrue(Texte.dateibericht(bericht(Dateiformat.JPEG, 3, 2)).contains("Unsichere Wörter: 2 (67 %)"));
        assertTrue(Texte.dateibericht(bericht(Dateiformat.JPEG, 1, 1)).contains("Unsichere Wörter: 1 (100 %)"));
    }

    // ------------------------------------------------------------------------------------------------ Fassungen

    @Test
    void dieBildFassungenVonM3M4M7UndM16_tragenDieStichworte() {
        for (Dateiformat quelle : List.of(Dateiformat.PNG, Dateiformat.JPEG)) {
            String m3 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.KEIN_TEXT), quelle);
            assertTrue(m3.contains("kein Text") && m3.contains("erkannt"), m3);
            String m4 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.ZU_GROSS), quelle);
            assertTrue(m4.contains("Bilddatei") && m4.contains("zu groß") && m4.contains("10 MiB"), m4);
            assertEquals(Dateien.MAX_BILDDATEI, 10 * 1024 * 1024, "die Zahl im Text ist die Grenze");
            DateiAbgelehnt ungueltig = new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            String m7 = Texte.ablehnung(ungueltig, quelle);
            assertTrue(m7.startsWith(Texte.ablehnung(ungueltig)), "Stufe-1-Text plus Weg: " + m7);
            assertTrue(m7.contains("gültig") && m7.contains("Bild") && m7.contains("PNG"), m7);
            DateiAbgelehnt ziel = new DateiAbgelehnt(Ablehnung.ZIEL);
            String m16 = Texte.ablehnung(ziel, quelle);
            assertTrue(m16.startsWith(Texte.ablehnung(ziel)), "Stufe-1-Text plus Satz: " + m16);
            assertTrue(m16.contains("Ziel") && m16.contains(".txt") && m16.contains("Bildern"), m16);
        }
    }

    @Test
    void nurM3M4M7UndM16HabenEineBildFassung_alleAnderenTexteUndAlleAnderenQuellenBleibenWortgleich() {
        Set<Ablehnung> eigene = EnumSet.of(Ablehnung.KEIN_TEXT, Ablehnung.ZU_GROSS, Ablehnung.UNGUELTIG,
                Ablehnung.ZIEL);
        for (Ablehnung grund : Ablehnung.values()) {
            for (Teilart teilart : Teilart.values()) {
                DateiAbgelehnt a = new DateiAbgelehnt(grund, teilart, 3);
                String alt = Texte.ablehnung(a);
                for (Dateiformat quelle : Dateiformat.values()) {
                    if (quelle.istBild()) {
                        String bild = Texte.ablehnung(a, quelle);
                        if (eigene.contains(grund)) {
                            assertNotEquals(alt, bild, grund + ": eigene Bild-Fassung");
                        } else {
                            assertEquals(alt, bild, grund + ": gleicher Text");
                        }
                        assertFalse(bild.isBlank());
                        assertTrue(bild.endsWith(".") || bild.endsWith(")"), bild);
                    } else if (quelle != Dateiformat.PDF) {
                        assertEquals(alt, Texte.ablehnung(a, quelle), grund + ": Stufe-1-Text bei " + quelle);
                    }
                }
                assertEquals(alt, Texte.ablehnung(a, null), grund + ": ohne Quellformat");
            }
        }
    }
}
