package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.function.Executable;

/**
 * Gemeinsame Hilfen der Tests der Vorpruefung (datei-import-screenshots T-6): Aufruf nach Endung, Frist, Pruefung der
 * abgelehnten Ausnahme (nur Wertname, keine Ursache) und die Pruefung, dass Kernbytes nur Kernbloecke enthalten.
 */
final class VorpruefungHilfe {

    /** Nanosekunden je Sekunde. */
    static final long NANOS_JE_SEKUNDE = 1_000_000_000L;
    /** Die Bloecke, die ein PNG in den Kernbytes haben darf (Plan D-20). */
    static final Set<String> PNG_KERNTYPEN = Set.of("IHDR", "PLTE", "tRNS", "IDAT", "IEND");
    /** Die Abschnitte, die ein JPEG in den Kernbytes haben darf (Plan D-20): SOI, DQT, DHT, DRI, SOF, SOS, EOI, EE. */
    static final Set<Integer> JPEG_KERNMARKER = Set.of(0xD8, 0xDB, 0xC4, 0xDD, 0xC0, 0xC1, 0xC2, 0xDA, 0xD9, 0xEE);

    private VorpruefungHilfe() { }

    static Frist frist(int sekunden) {
        return Frist.ab(sekunden * NANOS_JE_SEKUNDE);
    }

    static boolean istPng(String endung) {
        return endung.equals("png");
    }

    static Kernbild pruefen(String endung, byte[] d, Frist f) throws DateiAbgelehnt {
        return istPng(endung) ? PngPruefung.pruefen(d, f) : JpegPruefung.pruefen(d, f);
    }

    /** Die Datei wird abgelehnt; die Ausnahme traegt nur den Wertnamen. */
    static DateiAbgelehnt abgelehnt(String endung, byte[] d) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> pruefen(endung, d, frist(60)));
        assertEquals(e.grund().name(), e.getMessage(), "nur der Wertname");
        assertNull(e.getCause());
        assertEquals(0, e.zahl());
        return e;
    }

    /** Die Datei wird angenommen. */
    static Kernbild angenommen(String endung, byte[] d) throws DateiAbgelehnt {
        return pruefen(endung, d, frist(60));
    }

    /** Die Nummer der Meldung, mit der die Datei abgelehnt wird. */
    static int meldung(String endung, byte[] d) {
        return abgelehnt(endung, d).grund().nummer();
    }

    /** Typen der Bloecke eines PNG in Dateireihenfolge. */
    static List<String> pngTypen(byte[] d) {
        return BildRohleser.pngBloecke(d).stream().map(BildRohleser.PngBlock::typ).toList();
    }

    /** Marker der Abschnitte eines JPEG in Dateireihenfolge. */
    static List<Integer> jpegMarker(byte[] d) {
        return BildRohleser.jpegAbschnitte(d).stream().map(BildRohleser.JpegAbschnitt::marker).toList();
    }

    /** Kernbytes bestehen nur aus Kernbloecken mit stimmender Pruefsumme bzw. aus Kernabschnitten, mit Ende. */
    static void pruefeKernbytes(Kernbild k) {
        byte[] d = k.kernbytes();
        if (k.art() == Kernbild.Art.PNG) {
            assertTrue(BildRohleser.istPng(d));
            assertTrue(PNG_KERNTYPEN.containsAll(pngTypen(d)), pngTypen(d).toString());
            assertTrue(BildRohleser.pngBloecke(d).stream().allMatch(BildRohleser.PngBlock::crcStimmt));
            assertEquals("IEND", pngTypen(d).get(pngTypen(d).size() - 1));
            assertEquals("IHDR", pngTypen(d).get(0));
            assertEquals(1, BildRohleser.anzahl(BildRohleser.pngBloecke(d), "IEND"));
            int ende = BildBaukasten.PNG_KENNUNG.length;
            for (BildRohleser.PngBlock b : BildRohleser.pngBloecke(d)) {
                ende = b.offset() + 12 + (int) b.laenge();
            }
            assertEquals(d.length, ende, "nichts nach IEND");
        } else {
            assertTrue(BildRohleser.istJpeg(d));
            assertTrue(JPEG_KERNMARKER.containsAll(jpegMarker(d)), jpegMarker(d).toString());
            assertEquals(1, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xD9));
            assertEquals((byte) 0xD8, d[1], "SOI an Byte 0");
            assertEquals((byte) 0xFF, d[d.length - 2]);
            assertEquals((byte) 0xD9, d[d.length - 1], "EOI am Ende");
        }
    }

    /** Die kleinste Zeit von {@code laeufe} Laeufen in Nanosekunden (nach einem Aufwaermlauf). */
    static long kleinsteZeit(int laeufe, Executable lauf) throws Throwable {
        lauf.execute();
        long kleinste = Long.MAX_VALUE;
        for (int i = 0; i < laeufe; i++) {
            long start = System.nanoTime();
            lauf.execute();
            kleinste = Math.min(kleinste, System.nanoTime() - start);
        }
        return kleinste;
    }

    /** Die Kernbytes sind eine Kopie: sie teilen sich kein Feld mit der Eingabe. */
    static void istKopie(byte[] eingabe, Kernbild k) {
        assertTrue(k.kernbytes() != eingabe);
        byte[] vorher = eingabe.clone();
        Arrays.fill(k.kernbytes(), (byte) 0);
        assertArrayEquals(vorher, eingabe, "die Eingabe bleibt unveraendert");
    }
}
