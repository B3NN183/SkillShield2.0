package de.skillshield.io.bild;

import static de.skillshield.io.bild.DekodierHilfe.abgelehnt;
import static de.skillshield.io.bild.DekodierHilfe.boese;
import static de.skillshield.io.bild.DekodierHilfe.frist;
import static de.skillshield.io.bild.DekodierHilfe.meldung;
import static de.skillshield.io.bild.DekodierHilfe.umBytes;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.bild.BildBaukasten.Block;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import de.skillshield.io.bild.BoeseBilder.Boese;
import de.skillshield.io.bild.BoeseBilder.Stufe;
import de.skillshield.io.bild.Graustufen.Graubild;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Das Dekodieren der Kernbytes mit dem Leser des JDK (datei-import-screenshots T-7, D-21, N-7, N-67; AK-8 Zaehler,
 * AK-11, AK-12, AK-13 Pixelwerte und EXIF, AK-14, AK-36): alle gueltigen Dateien des Pruefstands werden mit den
 * richtigen Massen geladen und der Leser liest die Kernbytes wie die Datei; die Dateien der Stufe DEKODIERER enden mit
 * M-7, die drei Dateien, bei denen allein die Warnung sperrt, einzeln; abgeschnittene Dateien enden mit M-7; Zaehler
 * und Frist; kein Dekodieren, wenn die Vorpruefung ablehnt oder die Masse nicht stimmen.
 */
class BildDekodiererTest {

    /** Dateien des eingefrorenen Pruefstands, die die Vorpruefung nach dem Plan nicht annimmt (N-64). */
    private static final Set<String> NICHT_VORGEPRUEFT = PruefstandAusnahmen.WIDERSPRUCH_ZUM_PLAN.keySet();

    /** Die zeitabhaengige Datei: Sollwert GELADEN oder M-21 (A-T3-2). */
    private static final String ZEITABHAENGIG = "adam7-5000x5000";

    private static final Set<String> NUR_WARNUNG = Set.of("dri-ohne-rst-marker", "dri-falsche-rst-folge",
            "progressiv-verfeinerung-ah-passt-nicht");

    /** Die Nummern der Meldungen aus den Aufzaehlungswerten, nie als Literal. */
    private static final int M7 = Ablehnung.UNGUELTIG.nummer();
    private static final int M23 = Ablehnung.BILDMASSE.nummer();

    private static final int ANZAHL_GUELTIG = 43;
    private static final int ANZAHL_DEKODIERER = 19;
    private static final int ANZAHL_VORPRUEFUNG = 90;

    private static int[] masse(String endung, byte[] d) {
        if (endung.equals("png")) {
            long[] m = BildRohleser.pngMasse(d);
            return new int[] {(int) m[0], (int) m[1]};
        }
        int[] m = BildRohleser.jpegMasse(d);
        return new int[] {m[1], m[0]};
    }

    // ------------------------------------------------------------------------------------ gueltige Dateien

    @Test
    void jedeGueltigeDateiDesPruefstands_wirdMitRichtigenMassenGeladen_undDerLeserLiestDieKernbytesWieDieDatei()
            throws DateiAbgelehnt {
        List<String> abweichend = new ArrayList<>();
        int geladen = 0;
        for (Boese b : BoeseBilder.alle()) {
            if (b.stufe() != Stufe.KEINE || NICHT_VORGEPRUEFT.contains(b.name()) || b.name().equals(ZEITABHAENGIG)) {
                continue;
            }
            byte[] d = b.datei().get();
            Kernbild k = VorpruefungHilfe.pruefen(b.endung(), d, frist());
            BufferedImage bild = BildDekodierer.dekodieren(k, frist());
            int[] m = masse(b.endung(), d);
            assertEquals(m[0], bild.getWidth(), b.name() + ": Breite");
            assertEquals(m[1], bild.getHeight(), b.name() + ": Hoehe");
            Graubild kern = Graustufen.aus(bild, 1, frist());
            Graubild original = DekodierHilfe.grauOhneVorpruefung(b.endung(), d);
            if (!Arrays.equals(original.grau(), kern.grau())) {
                abweichend.add(b.name());
            }
            geladen++;
        }
        assertEquals(ANZAHL_GUELTIG, geladen, "alle gueltigen Dateien");
        assertEquals(List.of(), abweichend, "Kernbytes und Originaldatei ergeben gleiche Grauwerte (N-67 Nr. 2)");
    }

    @Test
    void dieZeitabhaengigeGrosseDatei_wirdGeladenOderMitM21Abgelehnt_nieMitEinemAnderenGrund() throws DateiAbgelehnt {
        Boese b = boese(ZEITABHAENGIG);
        Kernbild k = VorpruefungHilfe.pruefen(b.endung(), b.datei().get(), frist());
        try {
            BufferedImage bild = BildDekodierer.dekodieren(k, VorpruefungHilfe.frist(b.fristSekunden()));
            assertEquals(5000, bild.getWidth());
            assertEquals(5000, bild.getHeight());
        } catch (DateiAbgelehnt e) {
            assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        }
    }

    @Test
    void gueltigeVariantenAusAk12_sindAlleDabei() {
        List<String> namen = BoeseBilder.alle().stream().filter(b -> b.stufe() == Stufe.KEINE).map(Boese::name)
                .toList();
        for (String n : List.of("png-farbtyp-0-bittiefe-8", "png-farbtyp-3-bittiefe-4", "png-farbtyp-6-bittiefe-8",
                "png-farbtyp-2-bittiefe-16", "png-adam7-farbtyp-0-bittiefe-8", "jpeg-baseline-grau",
                "jpeg-baseline-ycbcr", "jpeg-progressiv-grau", "jpeg-progressiv-ycbcr",
                "jpeg-adobe-rgb-ohne-umwandlung", "png-palette-mit-transparenz")) {
            assertTrue(namen.contains(n), n);
        }
    }

    // ------------------------------------------------------------------------------------ Stufe DEKODIERER

    @Test
    void dieDateienDerStufeDekodierer_bestehenDieVorpruefung_undEndenBeimDekodierenMitM7() throws DateiAbgelehnt {
        int geprueft = 0;
        for (Boese b : BoeseBilder.alle()) {
            if (b.stufe() != Stufe.DEKODIERER) {
                continue;
            }
            Kernbild k = VorpruefungHilfe.pruefen(b.endung(), b.datei().get(), frist());
            assertEquals(M7, meldung(k), b.name());
            geprueft++;
        }
        assertEquals(ANZAHL_DEKODIERER, geprueft);
    }

    @Test
    void beiDenDreiWarnungsDateien_liestDerLeserDasGanzeBildMitEinerWarnung_nurDieWarnungSperrt()
            throws DateiAbgelehnt {
        for (String n : NUR_WARNUNG) {
            Boese b = boese(n);
            Kernbild k = VorpruefungHilfe.pruefen(b.endung(), b.datei().get(), frist());
            JdkLeser.Ergebnis e = JdkLeser.lese(k.kernbytes(), false);
            assertEquals(JdkLeser.Art.GELESEN, e.art(), n + ": " + e.zeile());
            assertTrue(e.warnungen() >= 1, n + ": " + e.zeile());
            assertEquals(k.breite(), e.breite(), n);
            assertEquals(k.hoehe(), e.hoehe(), n);
            assertEquals(M7, meldung(k), n + ": das Produkt lehnt wegen der Warnung ab");
        }
    }

    // ------------------------------------------------------------------------------------ abgeschnitten

    @Test
    void abgeschnittenePruefstandsDateien_endenOhneVorpruefungBeimDekodierenMitM7() {
        for (String n : List.of("abgeschnitten-png", "abgeschnitten-jpeg")) {
            Boese b = boese(n);
            assertEquals(M7, meldung(umBytes(b.endung(), b.datei().get())), n);
        }
    }

    @Test
    void abgeschnittenesBildMitMarkeInDerObernHaelfte_endetMitM7_undDieMarkeStehtNirgends() {
        for (BildLeckStellen.PixelStelle p : BildLeckStellen.pixelStellen()) {
            BildLeckStellen.Stelle s = p.stelle();
            if (!s.name().equals("pixeltext-12-punkt") && !s.name().equals("pixeltext-jpeg-75")) {
                continue;
            }
            byte[] ganz = s.datei().get();
            byte[] halb = Arrays.copyOf(ganz, ganz.length * 6 / 10);
            String endung = s.endung();
            DateiAbgelehnt vorpruefung = VorpruefungHilfe.abgelehnt(endung, halb);
            assertEquals(Ablehnung.UNGUELTIG, vorpruefung.grund(), s.name());
            DateiAbgelehnt dekodierer = abgelehnt(umBytes(endung, halb));
            assertEquals(Ablehnung.UNGUELTIG, dekodierer.grund(), s.name());
            for (DateiAbgelehnt e : List.of(vorpruefung, dekodierer)) {
                assertFalse(String.valueOf(e.getMessage()).contains(s.marke()), s.name());
                assertFalse(e.toString().contains(s.marke()), s.name());
            }
        }
    }

    @Test
    void einKernbildMitZuKurzemDatenteil_wirdNichtHalbGelesen() {
        Png p = Png.neu(64, 64, 2, 8);
        byte[] ganz = p.bytes();
        // Schnitte im Bilddatenteil; das Ende (IEND) liest der Leser nie, diesen Fall faengt die Vorpruefung ab
        int[] schnitte = {ganz.length * 9 / 10, ganz.length / 2, ganz.length / 4};
        for (int schnitt : schnitte) {
            Kernbild k = new Kernbild(Kernbild.Art.PNG, 64, 64, Arrays.copyOf(ganz, schnitt));
            assertEquals(M7, meldung(k), "PNG bei " + schnitt);
        }
        byte[] jpeg = Jpeg.baseline(640, 480, 3).bytes();
        for (int schnitt : new int[] {jpeg.length * 6 / 10, jpeg.length / 2, jpeg.length - 2, jpeg.length - 1}) {
            Kernbild k = new Kernbild(Kernbild.Art.JPEG, 640, 480, Arrays.copyOf(jpeg, schnitt));
            assertEquals(M7, meldung(k), "JPEG bei " + schnitt);
        }
    }

    // ------------------------------------------------------------------------------------ Masse und Zaehler

    @Test
    void stimmenDieMasseDerVorpruefungNichtMitDemBildUeberein_wirdAbgelehnt_ohneDassPixelGelesenWerden() {
        byte[] d = Png.grau(24, 24).bytes();
        long vorher = BildDekodierer.dekodierungen();
        assertEquals(M7, meldung(new Kernbild(Kernbild.Art.PNG, 25, 24, d)));
        assertEquals(M7, meldung(new Kernbild(Kernbild.Art.PNG, 24, 23, d)));
        assertEquals(M7, meldung(new Kernbild(Kernbild.Art.PNG, 10_000, 10_000, d)));
        byte[] j = Jpeg.baseline(24, 24, 1).bytes();
        assertEquals(M7, meldung(new Kernbild(Kernbild.Art.JPEG, 24, 25, j)));
        assertEquals(vorher, BildDekodierer.dekodierungen(), "der Leser hat kein Pixel gelesen");
    }

    @Test
    void eineArt_diezuDenBytesNichtPasst_wirdAbgelehnt() {
        byte[] png = Png.grau(24, 24).bytes();
        byte[] jpeg = Jpeg.baseline(24, 24, 1).bytes();
        assertEquals(M7, meldung(new Kernbild(Kernbild.Art.JPEG, 24, 24, png)));
        assertEquals(M7, meldung(new Kernbild(Kernbild.Art.PNG, 24, 24, jpeg)));
        assertEquals(M7, meldung(new Kernbild(Kernbild.Art.PNG, 24, 24, new byte[0])));
        assertEquals(M7, meldung(new Kernbild(Kernbild.Art.JPEG, 24, 24, new byte[0])));
    }

    @Test
    void derLeserDesProdukts_istImmerDerLeserDesJdk_nachDerKlasseSeinesAnbieters() {
        assertEquals(BildDekodierer.ANBIETER_PNG, BildDekodierer.leser(Kernbild.Art.PNG).getOriginatingProvider()
                .getClass().getName());
        assertEquals(BildDekodierer.ANBIETER_JPEG, BildDekodierer.leser(Kernbild.Art.JPEG).getOriginatingProvider()
                .getClass().getName());
        assertEquals("com.sun.imageio.plugins.png.PNGImageReaderSpi", BildDekodierer.ANBIETER_PNG);
        assertEquals("com.sun.imageio.plugins.jpeg.JPEGImageReaderSpi", BildDekodierer.ANBIETER_JPEG);
    }

    @Test
    void beiAblehnungDerVorpruefung_laeuftDerLeserNie_AK8() {
        long vorher = BildDekodierer.dekodierungen();
        int abgelehnt = 0;
        for (Boese b : BoeseBilder.alle()) {
            if (b.stufe() != Stufe.VORPRUEFUNG) {
                continue;
            }
            byte[] d = b.datei().get();
            long start = System.nanoTime();
            DateiAbgelehnt e = null;
            try {
                DekodierHilfe.dekodiere(b.endung(), d);
            } catch (DateiAbgelehnt x) {
                e = x;
            }
            assertNotNull(e, b.name());
            assertEquals(b.erwartung(), "M-" + e.grund().nummer(), b.name());
            assertTrue(System.nanoTime() - start <= b.fristSekunden() * VorpruefungHilfe.NANOS_JE_SEKUNDE, b.name());
            abgelehnt++;
        }
        assertEquals(ANZAHL_VORPRUEFUNG, abgelehnt);
        assertEquals(vorher, BildDekodierer.dekodierungen(), "der Dekodier-Zaehler zeigt 0 Aufrufe mehr");
        for (String n : List.of("kopf-riesig-png", "kopf-riesig-jpeg")) {
            Boese b = boese(n);
            long t0 = System.nanoTime();
            assertEquals(M23, VorpruefungHilfe.meldung(b.endung(), b.datei().get()), n);
            assertTrue(System.nanoTime() - t0 <= 5 * VorpruefungHilfe.NANOS_JE_SEKUNDE, n + " in 5 Sekunden");
        }
        assertEquals(vorher, BildDekodierer.dekodierungen());
    }

    @Test
    void derZaehler_zaehltEinenAngenommenenAblauf_genauEinmal() throws DateiAbgelehnt {
        long vorher = BildDekodierer.dekodierungen();
        DekodierHilfe.dekodiere("png", Png.grau(24, 24).bytes());
        assertEquals(vorher + 1, BildDekodierer.dekodierungen());
    }

    // ------------------------------------------------------------------------------------ Zaehler an den Pixeln

    private static BildDekodierer.Zaehler zaehler(int b, int h, Frist f, List<String> abbrueche,
            AtomicReference<Ablehnung> grund) {
        return new BildDekodierer.Zaehler(b, h, f, () -> abbrueche.add("abort"), grund);
    }

    private static void durchgang(BildDekodierer.Zaehler z, int w, int h) {
        z.passStarted(null, null, 0, 0, 0, 0, 0, 1, 1, null);
        z.imageUpdate(null, null, 0, 0, w, h, 1, 1, null);
        z.passComplete(null, null);
    }

    @Test
    void derZaehler_nimmtBisZurGroesseDesBildesJeDurchgangAn_unddarueberbrichtErAb() {
        List<String> abbrueche = new ArrayList<>();
        AtomicReference<Ablehnung> grund = new AtomicReference<>();
        BildDekodierer.Zaehler z = zaehler(20, 20, frist(), abbrueche, grund);
        durchgang(z, 20, 20);
        durchgang(z, 20, 20);
        assertNull(grund.get());
        assertEquals(800, z.gemeldet());
        assertEquals(2, z.durchgaenge());
        z.passStarted(null, null, 2, 0, 0, 0, 0, 1, 1, null);
        z.imageUpdate(null, null, 0, 0, 20, 20, 1, 1, null);
        z.imageUpdate(null, null, 0, 0, 1, 1, 1, 1, null);
        assertEquals(Ablehnung.UNGUELTIG, grund.get(), "ein Pixel mehr als das Bild hat");
        assertEquals(1, abbrueche.size(), "der Leser wird einmal abgebrochen");
        z.imageUpdate(null, null, 0, 0, 20, 20, 1, 1, null);
        assertEquals(1, abbrueche.size(), "auch nach weiteren Meldungen nur einmal");
    }

    @Test
    void derZaehler_rechnetInLong_beiMeldungenMitGrossenWerten() {
        List<String> abbrueche = new ArrayList<>();
        AtomicReference<Ablehnung> grund = new AtomicReference<>();
        BildDekodierer.Zaehler z = zaehler(Kernbild.MAX_KANTE, Kernbild.MAX_KANTE, frist(), abbrueche, grund);
        z.passStarted(null, null, 0, 0, 0, 0, 0, 1, 1, null);
        z.imageUpdate(null, null, 0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, 1, 1, null);
        assertEquals(Ablehnung.UNGUELTIG, grund.get());
        assertTrue(z.gemeldet() > 0, "kein negativer Wert durch Ueberlauf");
        BildDekodierer.Zaehler negativ = zaehler(20, 20, frist(), new ArrayList<>(), new AtomicReference<>());
        negativ.imageUpdate(null, null, 0, 0, -5, 7, 1, 1, null);
        assertEquals(0, negativ.gemeldet(), "negative Masse zaehlen nicht");
    }

    @Test
    void derZaehler_erlaubtHoechstensMaxScansDurchgaenge() {
        List<String> abbrueche = new ArrayList<>();
        AtomicReference<Ablehnung> grund = new AtomicReference<>();
        BildDekodierer.Zaehler z = zaehler(20, 20, frist(), abbrueche, grund);
        for (int i = 0; i < JpegPruefung.MAX_SCANS; i++) {
            z.passStarted(null, null, i, 0, 0, 0, 0, 1, 1, null);
        }
        assertNull(grund.get(), "genau MAX_SCANS Durchgaenge gehen");
        z.passStarted(null, null, JpegPruefung.MAX_SCANS, 0, 0, 0, 0, 1, 1, null);
        assertEquals(Ablehnung.UNGUELTIG, grund.get(), "MAX_SCANS + 1");
        assertEquals(1, abbrueche.size());
    }

    @Test
    void derZaehler_brichtBeiAbgelaufenerFristMitM21Ab_dasErsteGewinnt() {
        List<String> abbrueche = new ArrayList<>();
        AtomicReference<Ablehnung> grund = new AtomicReference<>();
        BildDekodierer.Zaehler z = zaehler(20, 20, Frist.ab(0), abbrueche, grund);
        durchgang(z, 20, 20);
        assertEquals(Ablehnung.ZU_AUFWENDIG, grund.get());
        z.imageUpdate(null, null, 0, 0, 100, 100, 1, 1, null);
        assertEquals(Ablehnung.ZU_AUFWENDIG, grund.get(), "der erste Grund bleibt");
        assertEquals(1, abbrueche.size());
    }

    @Test
    void einVorschaubildImStrom_brichtAb() {
        AtomicReference<Ablehnung> grund = new AtomicReference<>();
        BildDekodierer.Zaehler z = zaehler(20, 20, frist(), new ArrayList<>(), grund);
        z.thumbnailUpdate(null, null, 0, 0, 1, 1, 1, 1, null);
        assertEquals(Ablehnung.UNGUELTIG, grund.get());
    }

    @Test
    void jedeEchteDateiDesPruefstands_bleibtUnterDenGrenzenDesZaehlers() throws DateiAbgelehnt {
        // Die Zaehler-Regel darf keine gueltige Datei ablehnen: Adam7 (7 Durchgaenge) und progressive JPEG
        for (String n : List.of("png-adam7-farbtyp-0-bittiefe-8", "png-adam7-farbtyp-2-bittiefe-8",
                "png-adam7-farbtyp-6-bittiefe-16", "jpeg-progressiv-grau", "jpeg-progressiv-ycbcr")) {
            Boese b = boese(n);
            Kernbild k = VorpruefungHilfe.pruefen(b.endung(), b.datei().get(), frist());
            assertEquals(k.breite(), BildDekodierer.dekodieren(k, frist()).getWidth(), n);
        }
    }

    // ------------------------------------------------------------------------------------ Frist

    @Test
    void eineAbgelaufeneFrist_endetMitM21() {
        Kernbild k = new Kernbild(Kernbild.Art.PNG, 24, 24, Png.grau(24, 24).bytes());
        DateiAbgelehnt e = assertThrowsDekodieren(k, Frist.ab(0));
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertEquals(e.grund().name(), e.getMessage());
        assertNull(e.getCause());
    }

    @Test
    void eineFristMitten_imDekodieren_endetMitM21_ohneBild() throws DateiAbgelehnt {
        Boese b = boese("masse-5000x5000-png");
        Kernbild k = VorpruefungHilfe.pruefen(b.endung(), b.datei().get(), frist());
        long start = System.nanoTime();
        DateiAbgelehnt e = assertThrowsDekodieren(k, Frist.ab(1_000_000L));
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertTrue(System.nanoTime() - start < 20 * VorpruefungHilfe.NANOS_JE_SEKUNDE, "bricht schnell ab");
    }

    @Test
    void ablaufDerFristWaehrendDesLesens_bricht_ueberAbort_endeZuEndeMitM21_ab() throws DateiAbgelehnt {
        Boese b = boese("masse-5000x5000-png");
        Kernbild k = VorpruefungHilfe.pruefen(b.endung(), b.datei().get(), frist());
        Frist kurz = Frist.ab(VorpruefungHilfe.NANOS_JE_SEKUNDE / 5);
        long vorher = BildDekodierer.dekodierungen();
        // die Naht wartet, bis die Frist abgelaufen ist; die Vorpruefung der Frist ging davor ohne Fehler durch,
        // der Ablauf wird also erst vom Zaehler im Lesen bemerkt (abort)
        DateiAbgelehnt e = null;
        try {
            BildDekodierer.dekodieren(k, kurz, r -> {
                while (kurz.restNanos() > 0L) {
                    Thread.onSpinWait();
                }
            });
        } catch (DateiAbgelehnt x) {
            e = x;
        }
        assertNotNull(e, "das Lesen endet mit einer Ablehnung");
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertEquals(e.grund().name(), e.getMessage());
        assertNull(e.getCause());
        assertEquals(vorher + 1, BildDekodierer.dekodierungen(), "der Leser hat begonnen zu lesen");
    }

    @Test
    void einSpeichermangelBeimLesen_endetMitM21_ohneUrsacheUndText() {
        Kernbild k = new Kernbild(Kernbild.Art.PNG, 24, 24, Png.grau(24, 24).bytes());
        DateiAbgelehnt e = null;
        try {
            BildDekodierer.dekodieren(k, frist(), r -> {
                throw new OutOfMemoryError("Klartext, der nie in eine Meldung gelangt");
            });
        } catch (DateiAbgelehnt x) {
            e = x;
        }
        assertNotNull(e, "der Speichermangel wird abgefangen");
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertEquals(e.grund().name(), e.getMessage());
        assertNull(e.getCause());
        assertEquals(0, e.zahl());
    }

    @Test
    void jedeAndereAusnahmeBeimLesen_endetMitM7_ohneUrsacheUndText() {
        Kernbild k = new Kernbild(Kernbild.Art.PNG, 24, 24, Png.grau(24, 24).bytes());
        DateiAbgelehnt e = null;
        try {
            BildDekodierer.dekodieren(k, frist(), r -> {
                throw new IllegalStateException("Klartext, der nie in eine Meldung gelangt");
            });
        } catch (DateiAbgelehnt x) {
            e = x;
        }
        assertNotNull(e);
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        assertNull(e.getCause());
        assertFalse(String.valueOf(e.getMessage()).contains("Klartext"));
    }

    @Test
    void derGewaehlteAnbieter_liegtImModulDesJdk() {
        for (Kernbild.Art art : Kernbild.Art.values()) {
            Module modul = BildDekodierer.leser(art).getOriginatingProvider().getClass().getModule();
            assertEquals("java.desktop", modul.getName(), art.name());
        }
    }

    private static DateiAbgelehnt assertThrowsDekodieren(Kernbild k, Frist f) {
        try {
            BildDekodierer.dekodieren(k, f);
        } catch (DateiAbgelehnt e) {
            return e;
        }
        throw new AssertionError("keine Ablehnung");
    }

    // ------------------------------------------------------------------------------------ Kernbytes bleiben

    @Test
    void dasDekodieren_veraendertDieKernbytesNicht_undHaeltSieNicht() throws DateiAbgelehnt {
        Boese b = boese("png-farbtyp-2-bittiefe-8");
        Kernbild k = VorpruefungHilfe.pruefen(b.endung(), b.datei().get(), frist());
        byte[] vorher = k.kernbytes().clone();
        BildDekodierer.dekodieren(k, frist());
        assertArrayEquals(vorher, k.kernbytes());
        k.ueberschreiben();
        for (byte v : k.kernbytes()) {
            assertEquals(0, v);
        }
    }

    // ------------------------------------------------------------------------------------ AK-13

    private static int wert(Graubild g, int x, int y) {
        return g.grau()[y * g.breite() + x] & 0xFF;
    }

    @Test
    void einPngMitAlphakanal_liegtAufWeiss_anDenPixelwerten() throws DateiAbgelehnt {
        int b = 20;
        byte[] roh = new byte[b * (1 + b * 4)];
        setzePixel(roh, b, 3, 4, 0, 0, 0, 255);
        setzePixel(roh, b, 5, 6, 0, 0, 0, 128);
        setzePixel(roh, b, 7, 8, 200, 10, 10, 0);
        setzePixel(roh, b, 9, 10, 255, 255, 255, 255);
        Png p = Png.neu(b, b, 6, 8);
        p.ersetze("IDAT", Block.von("IDAT", BildBaukasten.zlib(roh)));
        BufferedImage bild = DekodierHilfe.dekodiere("png", p.bytes());
        Graubild g = Graustufen.aus(bild, 1, frist());
        assertEquals(0, wert(g, 3, 4), "dunkel und deckend");
        assertEquals(127, wert(g, 5, 6), "dunkel, halb durchsichtig");
        assertEquals(255, wert(g, 7, 8), "farbig, voll durchsichtig");
        assertEquals(255, wert(g, 9, 10), "weiss und deckend");
        assertEquals(255, wert(g, 0, 0), "durchsichtiger Grund");
        assertEquals(255, wert(g, 19, 19));
    }

    private static void setzePixel(byte[] roh, int breite, int x, int y, int r, int g, int b, int a) {
        int p = y * (1 + breite * 4) + 1 + x * 4;
        roh[p] = (byte) r;
        roh[p + 1] = (byte) g;
        roh[p + 2] = (byte) b;
        roh[p + 3] = (byte) a;
    }

    @Test
    void einPngMitPaletteUndTransparenz_liegtAufWeiss_anDenPixelwerten() throws DateiAbgelehnt {
        Png p = Png.neu(32, 24, 3, 2);
        p.nach("PLTE", Block.von("tRNS", BildBaukasten.b(255, 128, 0)));
        BufferedImage bild = DekodierHilfe.dekodiere("png", p.bytes());
        Graubild g = Graustufen.aus(bild, 1, frist());
        byte[] palette = BildBaukasten.palette(4);
        int[] alpha = {255, 128, 0, 255};
        for (int x = 0; x < 32; x++) {
            int index = Math.floorMod(x * 31 + 3, 4);
            int soll = Graustufen.grauwert(alpha[index] << 24 | (palette[3 * index] & 0xFF) << 16
                    | (palette[3 * index + 1] & 0xFF) << 8 | (palette[3 * index + 2] & 0xFF));
            assertEquals(soll, wert(g, x, 0), "Spalte " + x + " Index " + index);
        }
        // Index 2 hat Alpha 0: dieser Pixel muss weiss sein, egal welche Farbe die Palette dort hat
        int nullIndex = 0;
        while (Math.floorMod(nullIndex * 31 + 3, 4) != 2) {
            nullIndex++;
        }
        assertEquals(255, wert(g, nullIndex, 0), "durchsichtiger Paletteneintrag liegt auf Weiss");
    }

    @Test
    void eineExifDrehung90_wirdNieAngewandt_dieMasseSindDieDerGespeichertenPixel() throws DateiAbgelehnt {
        Jpeg j = Jpeg.baseline(32, 24, 1);
        List<BildBaukasten.Eintrag> e = List.of(new BildBaukasten.Eintrag(0x0112, 3, BildBaukasten.u16(6), 1));
        j.nachSoi(BildBaukasten.exif(BildBaukasten.tiff(e, List.of(), List.of(), null)), 0);
        byte[] mit = j.bytes();
        assertEquals(1, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(mit), 0xE1), "die Datei traegt EXIF");
        Kernbild k = VorpruefungHilfe.pruefen("jpg", mit, frist());
        VorpruefungHilfe.pruefeKernbytes(k);
        BufferedImage bild = BildDekodierer.dekodieren(k, frist());
        assertEquals(32, bild.getWidth(), "nicht gedreht: Breite bleibt");
        assertEquals(24, bild.getHeight(), "nicht gedreht: Hoehe bleibt");
        Graubild mitExif = Graustufen.aus(bild, 1, frist());
        Graubild ohneExif = DekodierHilfe.grauKernbytes("jpg", Jpeg.baseline(32, 24, 1).bytes());
        assertArrayEquals(ohneExif.grau(), mitExif.grau(), "dieselben Pixel wie ohne EXIF");
    }

    // ------------------------------------------------------------------------------------ AK-14

    @Test
    void angehaengteDatenUndAnimation_erreichenDenLeserNie_nurDasStandardbildWirdGelesen() throws DateiAbgelehnt {
        for (String n : List.of("nach-iend-png", "nach-eoi-jpeg", "jpeg-zweites-bild-nach-eoi",
                "apng-zweites-einzelbild")) {
            Boese b = boese(n);
            byte[] d = b.datei().get();
            Kernbild k = VorpruefungHilfe.pruefen(b.endung(), d, frist());
            BufferedImage bild = BildDekodierer.dekodieren(k, frist());
            int[] m = masse(b.endung(), d);
            assertEquals(m[0], bild.getWidth(), n);
            assertEquals(m[1], bild.getHeight(), n);
            assertTrue(k.kernbytes().length < d.length || n.startsWith("apng"), n);
        }
    }
}
