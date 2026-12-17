package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Prüft die kleinen Hilfen der Probe (datei-import-screenshots T-12a): Zielnamen, Bildendungen, fester Text. */
class DateiProbeHilfeTest {

    @Test
    void dieAusgabeEinesBildesUndEinerPdfDateiIstEineTextdatei() {
        assertEquals("aus-a.txt", DateiProbe.zielName("aus-", "a.png"));
        assertEquals("aus-a.txt", DateiProbe.zielName("aus-", "a.jpg"));
        assertEquals("aus-a.txt", DateiProbe.zielName("aus-", "a.jpeg"));
        assertEquals("aus-a.txt", DateiProbe.zielName("aus-", "a.pdf"));
    }

    @Test
    void dieAusgabeeinesTextesBehaeltDenNamen() {
        assertEquals("rueck-a.md", DateiProbe.zielName("rueck-", "a.md"));
    }

    @Test
    void nurDieEndungenPngJpgUndJpegSindBilder() {
        assertTrue(DateiProbe.istBild("a.png"));
        assertTrue(DateiProbe.istBild("a.jpg"));
        assertTrue(DateiProbe.istBild("a.jpeg"));
        assertFalse(DateiProbe.istBild("a.gif"));
        assertFalse(DateiProbe.istBild("a.pdf"));
        assertFalse(DateiProbe.istBild("png"));
    }

    @Test
    void derFesteTextTraegtDieMarkeUndEineAdresseDesDokumentationsnetzes() {
        String text = DateiProbe.bildText("m@example.org");

        assertTrue(text.contains("m@example.org"));
        assertTrue(text.contains("192.0.2.7"));
    }

    @Test
    void einAbgelehntesBildIstEinDefektesBildOderEinGif() {
        assertTrue(DateiProbe.abgelehnt("defekt-a.png"));
        assertTrue(DateiProbe.abgelehnt("a.gif"));
        assertFalse(DateiProbe.abgelehnt("a.png"));
    }
}
