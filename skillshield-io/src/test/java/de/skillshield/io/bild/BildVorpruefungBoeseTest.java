package de.skillshield.io.bild;

import static de.skillshield.io.bild.VorpruefungHilfe.NANOS_JE_SEKUNDE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.bild.BildLeckStellen.Erwartung;
import de.skillshield.io.bild.BildLeckStellen.Stelle;
import de.skillshield.io.bild.BoeseBilder.Boese;
import de.skillshield.io.bild.BoeseBilder.Stufe;
import de.skillshield.io.bild.ZufallsBilder.ZufallsBild;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Die Vorpruefung gegen den eingefrorenen Pruefstand (datei-import-screenshots T-6, Plan Kap. 14; AK-2, AK-8, AK-11,
 * AK-12, AK-14, AK-36, AK-38, AK-61 Metadaten-Teil): jede Datei der Stufe {@code VORPRUEFUNG} endet mit genau ihrem
 * Sollwert in ihrer Frist; jede Datei einer spaeteren Stufe besteht die Vorpruefung mit den Massen der Datei und
 * Kernbytes ohne Metadaten und ohne Bytes nach dem Ende; die Dateien der Stufen davor (Lesestelle) entscheidet die
 * Vorpruefung nicht. Die Marken der Leckstellen stehen nicht in den Kernbytes. Der Pruefstand wird nie geaendert: Wo
 * eine Datei der Regel des Plans widerspricht, steht sie in {@link #WIDERSPRUCH_ZUM_PLAN} mit der Meldung, die der
 * Plan verlangt.
 */
class BildVorpruefungBoeseTest {

    /**
     * Dateien des eingefrorenen Pruefstands, die dem Plan widersprechen (Bericht A-T6-3): {@code jpeg-exif-drehung-90}
     * ist ein gueltiges Bild mit der Hoehe 16, laut AK-9 und D-20 aber unter der kleinsten Kante von 20 Pixeln (M-23).
     * Das Produkt folgt dem Plan; der Pruefstand bleibt unveraendert.
     */
    private static final Map<String, String> WIDERSPRUCH_ZUM_PLAN = Map.of("jpeg-exif-drehung-90", "M-23");

    private static String nummer(DateiAbgelehnt e) {
        return "M-" + e.grund().nummer();
    }

    @Test
    void derPruefstandHatDieErwarteteGroesse_undJedeStufeIstBelegt() {
        List<Boese> alle = BoeseBilder.alle();
        long vorpruefung = alle.stream().filter(b -> b.stufe() == Stufe.VORPRUEFUNG).count();
        long lesestelle = alle.stream().filter(b -> b.stufe() == Stufe.LESESTELLE).count();
        long dekodierer = alle.stream().filter(b -> b.stufe() == Stufe.DEKODIERER).count();
        long keine = alle.stream().filter(b -> b.stufe() == Stufe.KEINE).count();
        assertEquals(90, vorpruefung, "Dateien der Stufe VORPRUEFUNG");
        assertEquals(3, lesestelle, "Dateien der Stufe LESESTELLE");
        assertEquals(19, dekodierer, "Dateien der Stufe DEKODIERER");
        assertEquals(45, keine, "gueltige Dateien");
    }

    @Test
    void jedeDateiDerStufeVorpruefung_endetMitIhremSollwertInIhrerFrist() {
        int geprueft = 0;
        for (Boese b : BoeseBilder.alle()) {
            if (b.stufe() != Stufe.VORPRUEFUNG) {
                continue;
            }
            byte[] d = b.datei().get();
            long start = System.nanoTime();
            Frist frist = VorpruefungHilfe.frist(b.fristSekunden());
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> VorpruefungHilfe.pruefen(b.endung(), d, frist), b.name());
            long dauer = System.nanoTime() - start;
            assertEquals(b.erwartung(), nummer(e), b.name());
            assertTrue(dauer <= b.fristSekunden() * NANOS_JE_SEKUNDE, b.name() + ": " + dauer + " ns");
            assertEquals(e.grund().name(), e.getMessage(), b.name() + ": nur der Wertname");
            assertNull(e.getCause(), b.name());
            geprueft++;
        }
        assertEquals(90, geprueft);
    }

    @Test
    void jedeDateiEinerSpaeterenStufe_bestehtDieVorpruefung_mitDenMassenDerDatei() throws DateiAbgelehnt {
        int geprueft = 0;
        List<String> widerspruch = new ArrayList<>();
        for (Boese b : BoeseBilder.alle()) {
            if (b.stufe() == Stufe.VORPRUEFUNG || b.stufe() == Stufe.LESESTELLE) {
                continue;
            }
            byte[] d = b.datei().get();
            Frist frist = VorpruefungHilfe.frist(b.fristSekunden());
            String abweichung = WIDERSPRUCH_ZUM_PLAN.get(b.name());
            if (abweichung != null) {
                DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                        () -> VorpruefungHilfe.pruefen(b.endung(), d, frist), b.name());
                assertEquals(abweichung, nummer(e), b.name());
                widerspruch.add(b.name());
                geprueft++;
                continue;
            }
            Kernbild k = VorpruefungHilfe.pruefen(b.endung(), d, frist);
            assertEquals(b.endung().equals("png") ? Kernbild.Art.PNG : Kernbild.Art.JPEG, k.art(), b.name());
            int[] masse = masseAusDerDatei(b.endung(), d);
            assertEquals(masse[0], k.breite(), b.name());
            assertEquals(masse[1], k.hoehe(), b.name());
            VorpruefungHilfe.pruefeKernbytes(k);
            assertTrue(k.kernbytes().length <= d.length, b.name() + ": Kernbytes nicht laenger als die Datei");
            geprueft++;
        }
        assertEquals(64, geprueft, "alle Dateien der Stufen DEKODIERER und KEINE");
        assertEquals(List.copyOf(WIDERSPRUCH_ZUM_PLAN.keySet()), widerspruch, "der Widerspruch ist genau benannt");
    }

    /** Breite und Hoehe aus den Bytes (unabhaengiger Rohleser), in der Reihenfolge Breite, Hoehe. */
    private static int[] masseAusDerDatei(String endung, byte[] d) {
        if (endung.equals("png")) {
            long[] m = BildRohleser.pngMasse(d);
            return new int[] {(int) m[0], (int) m[1]};
        }
        int[] m = BildRohleser.jpegMasse(d); // Hoehe, Breite
        return new int[] {m[1], m[0]};
    }

    @Test
    void dieDateienDerStufeLesestelle_sindKopfOderGroesse_unddieVorpruefungLehntSieNichtAlsBildAb() {
        for (Boese b : BoeseBilder.alle()) {
            if (b.stufe() != Stufe.LESESTELLE) {
                continue;
            }
            assertTrue(b.erwartung().equals("M-3") || b.erwartung().equals("M-4"), b.name());
            byte[] d = b.datei().get();
            // M-3 und M-4 entscheidet die Lesestelle vor der Vorpruefung (Kap. 8.2); kommt eine solche Datei doch bis
            // hierher, wird sie nie angenommen
            assertThrows(DateiAbgelehnt.class, () -> VorpruefungHilfe.pruefen(b.endung(), d,
                    VorpruefungHilfe.frist(b.fristSekunden())), b.name());
        }
    }

    @Test
    void dieMarkenDerAngehaengtenDaten_stehenNichtInDenKernbytes() throws DateiAbgelehnt {
        String[][] faelle = {{"nach-iend-png", "200"}, {"nach-eoi-jpeg", "201"},
            {"jpeg-zweites-bild-nach-eoi", "202"}, {"apng-zweites-einzelbild", "205"}};
        for (String[] f : faelle) {
            Boese b = BoeseBilder.alle().stream().filter(x -> x.name().equals(f[0])).findFirst().orElseThrow();
            String marke = BildLeckStellen.marke(Integer.parseInt(f[1]));
            byte[] d = b.datei().get();
            Kernbild k = VorpruefungHilfe.pruefen(b.endung(), d, VorpruefungHilfe.frist(b.fristSekunden()));
            if (!f[0].startsWith("apng")) {
                assertTrue(BildRohleser.roh(d, marke), f[0] + ": die Marke steht in der Datei");
            }
            assertFalse(BildRohleser.roh(k.kernbytes(), marke), f[0] + ": die Marke steht nicht in den Kernbytes");
        }
    }

    @Test
    void dieMetadatenStellenDerLeckpruefung_keineMarkeInDenKernbytes_dieAbgelehnteWirdAbgelehnt()
            throws DateiAbgelehnt {
        List<Stelle> stellen = BildLeckStellen.alle();
        assertEquals(33, stellen.size());
        int abgelehnt = 0;
        for (Stelle s : stellen) {
            byte[] d = s.datei().get();
            assertTrue(s.nachweis().test(d), s.name() + ": die Marke steht an ihrer Stelle");
            if (s.erwartung() == Erwartung.ABGELEHNT) {
                DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                        () -> VorpruefungHilfe.pruefen(s.endung(), d, VorpruefungHilfe.frist(10)), s.name());
                assertEquals("M-7", nummer(e), s.name());
                abgelehnt++;
                continue;
            }
            Kernbild k = VorpruefungHilfe.pruefen(s.endung(), d, VorpruefungHilfe.frist(10));
            assertFalse(BildRohleser.roh(k.kernbytes(), s.marke()), s.name() + ": Marke nicht in den Kernbytes");
            VorpruefungHilfe.pruefeKernbytes(k);
        }
        assertEquals(1, abgelehnt, "genau eine Stelle ist abgelehnt (Text zwischen zwei IDAT)");
    }

    @Test
    void dieZufallsbilder_endenNurMitKernbildM7OderM23_nieMitEinerAnderenAusnahme() {
        List<ZufallsBild> alle = ZufallsBilder.alle();
        assertEquals(ZufallsBilder.ANZAHL, alle.size());
        int angenommen = 0;
        int abgelehnt = 0;
        for (ZufallsBild z : alle) {
            try {
                Kernbild k = VorpruefungHilfe.pruefen(z.endung(), z.bytes(), VorpruefungHilfe.frist(10));
                VorpruefungHilfe.pruefeKernbytes(k);
                angenommen++;
            } catch (DateiAbgelehnt e) {
                assertTrue(e.grund().nummer() == 7 || e.grund().nummer() == 23, z.nr() + ": " + e.grund());
                abgelehnt++;
            }
        }
        assertEquals(ZufallsBilder.ANZAHL, angenommen + abgelehnt);
        assertTrue(angenommen > 0 && abgelehnt > 0, "angenommen " + angenommen + ", abgelehnt " + abgelehnt);
    }
}
