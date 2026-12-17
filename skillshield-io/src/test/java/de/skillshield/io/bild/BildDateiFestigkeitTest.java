package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.bild.BildBaukasten.Eintrag;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BoeseBilder.Boese;
import de.skillshield.io.bild.BoeseBilder.Stufe;
import de.skillshield.io.bild.PruefbildMaler.Gezeichnet;
import de.skillshield.io.bild.ZufallsBilder.ZufallsBild;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Alle boesen, gueltigen und zufaellig veraenderten Pruefbilder ueber die Fassade {@link BildDatei} mit fester Ausgabe
 * der Texterkennung (datei-import-screenshots AK-40 [L], AK-6 io, AK-41, N-63 Nr. 4, N-64, N-77 Nr. 2; Plan Kap. 10):
 * jede Datei ist geladen oder mit genau einer Meldung abgelehnt, kein ungefangener Fehler, die Meldung traegt nur den
 * Wertnamen. Die Dateien des Pruefstands werden nie veraendert; der eine Widerspruch zum Plan ({@code
 * jpeg-exif-drehung-90}, kleiner als die kleinste Kante, N-64) steht benannt in {@link #WIDERSPRUCH_ZUM_PLAN}. Die
 * gezeichneten Pruefbilder werden gezaehlt: Wie viele scheitern an der JFIF-Regel (Soll 0, N-63 Nr. 4)?
 */
class BildDateiFestigkeitTest {

    /** Dateien des eingefrorenen Pruefstands, die dem Plan widersprechen (N-64): Meldung nach dem Plan. */
    private static final Map<String, String> WIDERSPRUCH_ZUM_PLAN = PruefstandAusnahmen.WIDERSPRUCH_ZUM_PLAN;
    private static final int M7 = Ablehnung.UNGUELTIG.nummer();
    private static final int M21 = Ablehnung.ZU_AUFWENDIG.nummer();
    private static final int M23 = Ablehnung.BILDMASSE.nummer();
    private static final String AUSGABE = "Beispieltext mit Fehler 0x80070005";
    private static final long NANOS_JE_SEKUNDE = 1_000_000_000L;
    private static final int FRIST_FAKTOR = 3;
    private static final int ANZAHL_PRUEFSTAND = 90 + 3 + 19 + 45;
    private static final int KANTE_EXIF = 48;
    private static final int KANTE_EXIF_KURZ = 32;
    private static final int EXIF_DREHUNG_90 = 6;

    private static Kernbild.Art art(String endung) {
        return DekodierHilfe.art(endung);
    }

    private static String nummer(DateiAbgelehnt e) {
        return "M-" + e.grund().nummer();
    }

    private static DateiAbgelehnt fehlschlag(String name, byte[] d, String endung, long fristSekunden,
            FesteTexterkennung t) {
        try {
            BildDatei.lesen(d, art(endung), t, Frist.ab(fristSekunden * NANOS_JE_SEKUNDE));
        } catch (DateiAbgelehnt e) {
            assertEquals(e.grund().name(), e.getMessage(), name + ": nur der Wertname");
            assertEquals(null, e.getCause(), name);
            return e;
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------------ AK-40 [L]

    @Test
    void jedeDateiDesPruefstands_endetMitIhremSollwert_ueberDieFassade() {
        int geprueft = 0;
        List<String> widerspruch = new ArrayList<>();
        for (Boese b : BoeseBilder.alle()) {
            byte[] d = b.datei().get();
            FesteTexterkennung t = FesteTexterkennung.fest(AUSGABE);
            long start = System.nanoTime();
            DateiAbgelehnt e = fehlschlag(b.name(), d, b.endung(), BildDatei.MAX_DAUER_SEKUNDEN, t);
            long dauer = System.nanoTime() - start;
            assertTrue(dauer <= (long) FRIST_FAKTOR * Math.max(b.fristSekunden(), 10) * NANOS_JE_SEKUNDE,
                    b.name() + ": " + dauer + " ns");
            String soll = WIDERSPRUCH_ZUM_PLAN.getOrDefault(b.name(), b.erwartung());
            if (WIDERSPRUCH_ZUM_PLAN.containsKey(b.name())) {
                widerspruch.add(b.name());
            }
            pruefe(b, e, soll, t);
            geprueft++;
        }
        assertEquals(ANZAHL_PRUEFSTAND, geprueft);
        assertEquals(List.copyOf(WIDERSPRUCH_ZUM_PLAN.keySet()), widerspruch, "der Widerspruch ist genau benannt");
    }

    private static void pruefe(Boese b, DateiAbgelehnt e, String soll, FesteTexterkennung t) {
        if (b.stufe() == Stufe.LESESTELLE) {
            // M-3 und M-4 entscheidet die Lesestelle vor der Fassade (Kap. 8.2); hier wird nie ein Bild daraus
            assertNotNull(e, b.name());
            assertEquals(0, t.aufrufe(), b.name());
        } else if (b.stufe() == Stufe.KEINE && !WIDERSPRUCH_ZUM_PLAN.containsKey(b.name())) {
            if (e == null) {
                assertEquals(1, t.aufrufe(), b.name() + ": die Erkennung lief genau einmal");
            } else {
                assertEquals(b.auchErlaubt(), nummer(e), b.name() + ": nur die Zeitgrenze ist ein anderer Grund");
            }
        } else {
            assertNotNull(e, b.name() + " haette abgelehnt werden muessen");
            assertEquals(soll, nummer(e), b.name());
            assertEquals(0, t.aufrufe(), b.name() + ": abgelehnt, bevor die Erkennung gerufen wird");
        }
    }

    @Test
    void jedeGueltigeDatei_wirdGeladen_mitDenMassenDerDatei_undDemTextDerErkennung() throws DateiAbgelehnt {
        int geladen = 0;
        for (Boese b : BoeseBilder.alle()) {
            if (b.stufe() != Stufe.KEINE || WIDERSPRUCH_ZUM_PLAN.containsKey(b.name())
                    || b.name().equals("adam7-5000x5000")) {
                continue;
            }
            byte[] d = b.datei().get();
            BildDatei.Ergebnis e = BildDatei.lesen(d, art(b.endung()), FesteTexterkennung.fest(AUSGABE),
                    BildFassadeHilfe.frist60());
            int[] masse = b.endung().equals("png") ? pngMasse(d) : jpegMasse(d);
            assertEquals(masse[0], e.bericht().breite(), b.name());
            assertEquals(masse[1], e.bericht().hoehe(), b.name());
            assertEquals(AUSGABE, e.text(), b.name());
            geladen++;
        }
        assertEquals(43, geladen, "alle gueltigen Dateien ausser dem Widerspruch und der zeitabhaengigen");
    }

    private static int[] pngMasse(byte[] d) {
        long[] m = BildRohleser.pngMasse(d);
        return new int[] {(int) m[0], (int) m[1]};
    }

    private static int[] jpegMasse(byte[] d) {
        int[] m = BildRohleser.jpegMasse(d);
        return new int[] {m[1], m[0]};
    }

    @Test
    void zweihundertZufaelligVeraenderteDateien_sindGeladenOderMitGenauEinerMeldungAbgelehnt() {
        Map<String, Integer> ergebnisse = new TreeMap<>();
        int gezaehlt = 0;
        for (ZufallsBild z : ZufallsBilder.alle()) {
            FesteTexterkennung t = FesteTexterkennung.fest(AUSGABE);
            DateiAbgelehnt e = fehlschlag("zufall-" + z.nr(), z.bytes(), z.endung(), BildDatei.MAX_DAUER_SEKUNDEN, t);
            if (e == null) {
                ergebnisse.merge("geladen", 1, Integer::sum);
                assertEquals(1, t.aufrufe(), "zufall-" + z.nr());
            } else {
                assertTrue(e.grund().nummer() == M7 || e.grund().nummer() == M21 || e.grund().nummer() == M23,
                        "zufall-" + z.nr() + " " + nummer(e));
                assertEquals(0, t.aufrufe(), "zufall-" + z.nr());
                ergebnisse.merge(nummer(e), 1, Integer::sum);
            }
            gezaehlt++;
        }
        assertEquals(ZufallsBilder.ANZAHL, gezaehlt);
        assertEquals(ZufallsBilder.ANZAHL, ergebnisse.values().stream().mapToInt(Integer::intValue).sum());
        DateiTestHilfe.schreibeMessung("bild-t9-zufall.txt", List.of("Zufallsbilder ueber die Fassade: " + ergebnisse));
    }

    // ------------------------------------------------------------------------------------------------ N-63 Nr. 4, N-77

    @Test
    void alleGezeichnetenPruefbilder_werdenGeladen_keinJpegScheitertAnDerJfifRegel() {
        Map<String, Gezeichnet> alle = BildDekodiererPruefbilderTest.alleGezeichneten();
        List<String> abgelehnt = new ArrayList<>();
        int jpeg = 0;
        int png = 0;
        for (Map.Entry<String, Gezeichnet> e : alle.entrySet()) {
            byte[] d = e.getValue().bytes();
            boolean istPng = BildRohleser.istPng(d);
            png += istPng ? 1 : 0;
            jpeg += istPng ? 0 : 1;
            FesteTexterkennung t = FesteTexterkennung.fest(AUSGABE);
            DateiAbgelehnt a = fehlschlag(e.getKey(), d, istPng ? "png" : "jpg", BildDatei.MAX_DAUER_SEKUNDEN, t);
            if (a != null) {
                abgelehnt.add(e.getKey() + " " + nummer(a));
            }
        }
        DateiTestHilfe.schreibeMessung("bild-t9-pruefbilder.txt", List.of(
                "Bericht T-9: gezeichnete Pruefbilder ueber die Fassade " + alle.size() + " (PNG " + png + ", JPEG "
                        + jpeg + ")", "abgelehnt (N-63 Nr. 4, soll 0): " + abgelehnt.size() + " " + abgelehnt));
        assertTrue(alle.size() >= 100 && jpeg > 0 && png > 0, "alle Pruefbilder wurden gefunden: " + alle.size());
        assertEquals(List.of(), abgelehnt, "die Fassade nimmt jedes gezeichnete Pruefbild an");
    }

    @Test
    void eineExifDrehung90MitKantenAb20_wirdNieAngewandt_dieMasseSindDieDerGespeichertenPixel()
            throws DateiAbgelehnt {
        Jpeg j = Jpeg.baseline(KANTE_EXIF, KANTE_EXIF_KURZ, 1);
        List<Eintrag> exif = List.of(new Eintrag(0x0112, 3, BildBaukasten.u16(EXIF_DREHUNG_90), 1));
        j.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(exif, List.of(), List.of(), null)), 0);
        byte[] d = j.bytes();
        assertEquals(1, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(d), 0xE1), "Vorbedingung: EXIF darin");
        Dateibericht.Bild b = BildDatei.lesen(d, Kernbild.Art.JPEG, FesteTexterkennung.fest(AUSGABE),
                BildFassadeHilfe.frist60()).bericht();
        assertEquals(KANTE_EXIF, b.breite());
        assertEquals(KANTE_EXIF_KURZ, b.hoehe());
    }

    @Test
    void dieMaszgrenzen_werdenAnDerFassadeAbgelehnt_dieGrenzenSelbstWerdenVerarbeitet() throws DateiAbgelehnt {
        for (Boese b : BoeseBilder.alle()) {
            if (!b.erwartung().equals("M-23")) {
                continue;
            }
            FesteTexterkennung t = FesteTexterkennung.fest(AUSGABE);
            DateiAbgelehnt e = fehlschlag(b.name(), b.datei().get(), b.endung(), BildDatei.MAX_DAUER_SEKUNDEN, t);
            assertNotNull(e, b.name());
            assertEquals(M23, e.grund().nummer(), b.name());
            assertEquals(0, t.aufrufe(), b.name());
        }
        long vorher = BildDekodierer.dekodierungen();
        BildDatei.lesen(BildBaukasten.Png.neu(BildDatei.MIN_KANTE, BildDatei.MIN_KANTE, 0, 8).bytes(),
                Kernbild.Art.PNG, FesteTexterkennung.fest(AUSGABE), BildFassadeHilfe.frist60());
        assertEquals(vorher + 1, BildDekodierer.dekodierungen());
    }

    // ------------------------------------------------------------------------------------------------ AK-6 io

    @Test
    void dasErgebnis_haeltNurTextUndZahlen_keineBytesKeinePixelKeinBildKeineErkennung() throws DateiAbgelehnt {
        Class<?> ergebnis = BildDatei.Ergebnis.class;
        List<Class<?>> typen = new ArrayList<>();
        for (RecordComponent c : ergebnis.getRecordComponents()) {
            typen.add(c.getType());
        }
        assertEquals(List.of(String.class, Dateibericht.Bild.class), typen);
        for (RecordComponent c : Dateibericht.Bild.class.getRecordComponents()) {
            assertEquals(int.class, c.getType(), "nur Zahlen: " + c.getName());
        }
        assertEquals(0, Arrays.stream(ergebnis.getDeclaredFields()).filter(f -> !Modifier.isStatic(f.getModifiers()))
                .filter(f -> !List.of("text", "bericht").contains(f.getName())).count());
        for (Field f : BildDatei.class.getDeclaredFields()) {
            Class<?> typ = f.getType();
            assertTrue(Modifier.isStatic(f.getModifiers()) && Modifier.isFinal(f.getModifiers()), f.getName());
            assertFalse(typ == byte[].class || typ == BufferedImage.class || typ == Kernbild.class
                    || typ == Graustufen.Graubild.class || typ == de.skillshield.io.Texterkennung.class,
                    "die Fassade haelt nichts davon: " + f.getName());
        }
    }

    @Test
    void dieTextdarstellungDesErgebnisses_nenntNurZahlen() throws DateiAbgelehnt {
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen("Geheimnis-Text im Bild");
        assertFalse(e.toString().contains("Geheimnis"), e.toString());
        assertTrue(e.toString().contains(BildFassadeHilfe.BREITE + " x " + BildFassadeHilfe.HOEHE), e.toString());
        assertFalse(e.bericht().toString().contains("Geheimnis"));
    }
}
