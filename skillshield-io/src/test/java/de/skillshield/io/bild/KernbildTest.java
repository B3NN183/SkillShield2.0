package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Die Masse-Grenzen und der Datentyp {@link Kernbild} (datei-import-screenshots T-6, AK-9, D-20, D-26): je ein Test an
 * der Grenze und an der Grenze plus eins fuer Kante und Pixelzahl, gerechnet ohne Ueberlauf; {@code toString} nennt nur
 * Zahlen.
 */
class KernbildTest {

    private static final int KANTE_UNTEN = 20;
    private static final int KANTE_OBEN = 10_000;
    private static final long PIXEL_GRENZE = 25_000_000L;
    private static final long ZWEI_HOCH_31 = 1L << 31;
    private static final long ZWEI_HOCH_32_MINUS_1 = 0xFFFFFFFFL;

    private static void erlaubt(long b, long h) throws DateiAbgelehnt {
        Kernbild.masseAbpruefen(b, h);
    }

    private static void abgelehnt(long b, long h) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Kernbild.masseAbpruefen(b, h), b + "x" + h);
        assertEquals(Ablehnung.BILDMASSE, e.grund(), b + "x" + h);
        assertEquals("BILDMASSE", e.getMessage());
    }

    @Test
    void dieGrenzenSindDieDesPlans() {
        assertEquals(KANTE_UNTEN, Kernbild.MIN_KANTE);
        assertEquals(KANTE_OBEN, Kernbild.MAX_KANTE);
        assertEquals(PIXEL_GRENZE, Kernbild.MAX_PIXEL);
    }

    @Test
    void kleinsteKante_20x20Geht_19x20Und20x19SindM23() throws DateiAbgelehnt {
        erlaubt(KANTE_UNTEN, KANTE_UNTEN);
        abgelehnt(KANTE_UNTEN - 1, KANTE_UNTEN);
        abgelehnt(KANTE_UNTEN, KANTE_UNTEN - 1);
        abgelehnt(1, 1);
    }

    @Test
    void groessteKante_10000GehtInBreiteUndHoehe_10001IstM23() throws DateiAbgelehnt {
        erlaubt(KANTE_OBEN, KANTE_UNTEN);
        erlaubt(KANTE_UNTEN, KANTE_OBEN);
        abgelehnt(KANTE_OBEN + 1, KANTE_UNTEN);
        abgelehnt(KANTE_UNTEN, KANTE_OBEN + 1);
    }

    @Test
    void pixelzahl_genau25Millionen_geht_einePixelMehrIstM23_auchBeiKantenUnter10000() throws DateiAbgelehnt {
        erlaubt(5000, 5000);
        erlaubt(2500, KANTE_OBEN);
        erlaubt(KANTE_OBEN, 2500);
        abgelehnt(5001, 5000);
        abgelehnt(2501, KANTE_OBEN);
        abgelehnt(5101, 4901); // 25.000.001 Pixel
        abgelehnt(KANTE_OBEN, KANTE_OBEN);
    }

    @Test
    void werteAb2Hoch31WerdenNieAlsNegativeZahlGelesen_undDerProduktUeberlaufIstAusgeschlossen() {
        abgelehnt(ZWEI_HOCH_31, KANTE_UNTEN);
        abgelehnt(KANTE_UNTEN, ZWEI_HOCH_31);
        abgelehnt(ZWEI_HOCH_32_MINUS_1, ZWEI_HOCH_32_MINUS_1);
        abgelehnt(ZWEI_HOCH_32_MINUS_1, KANTE_UNTEN);
        abgelehnt(-1, KANTE_UNTEN);
        abgelehnt(0, KANTE_UNTEN);
    }

    @Test
    void toStringNenntNurZahlenUndNieBytes() {
        byte[] bytes = "Dieser-Text-darf-nie-erscheinen".getBytes(StandardCharsets.UTF_8);
        Kernbild k = new Kernbild(Kernbild.Art.PNG, 30, 40, bytes);
        String s = k.toString();
        assertEquals("Kernbild[PNG, 30 x 40, " + bytes.length + " Byte]", s);
        assertFalse(s.contains("Dieser"));
    }

    @Test
    void ueberschreibenSetztAlleKernbytesAufNull() {
        byte[] bytes = {1, 2, 3, 4, 5};
        Kernbild k = new Kernbild(Kernbild.Art.JPEG, 20, 20, bytes);
        k.ueberschreiben();
        assertArrayEquals(new byte[5], k.kernbytes());
    }
}
