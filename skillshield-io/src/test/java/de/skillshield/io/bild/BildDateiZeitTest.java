package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.Texterkennung;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Zeit, Faden und Fehlerabbildung von {@link BildDatei} (datei-import-screenshots AK-37, D-24, G-116, N-61, N-66
 * Nr. 3 und 5, N-73, N-74): Die Zeitgrenze ist die benannte Konstante 60. Eine abgelaufene Frist ist in jedem Schritt
 * M-21 und nie M-7 (Vorpruefung, mitten im Entpacken, im JPEG-Gang, Dekodieren, Graustufen, vor und nach der
 * Erkennung); eine verlangsamte oder haengende Erkennung endet mit M-21 ohne Ergebnis, das spaete Ergebnis wird
 * verworfen; ein haengender Faden blockiert das naechste Bild nicht, zwei schon; Kernbytes und Graubild sind nach dem
 * Lesen nur Nullen. Der Ablauf der Frist wird nicht an der Uhr geraten, sondern mit {@link SteuerFrist} an einer
 * Zahl von Pruefungen oder an einem Ereignis festgemacht; die Tests warten nie auf knappe Millisekunden.
 */
class BildDateiZeitTest {

    private static final int M7 = Ablehnung.UNGUELTIG.nummer();
    private static final int M21 = Ablehnung.ZU_AUFWENDIG.nummer();
    private static final int M27 = Ablehnung.TEXTERKENNUNG_FEHLER.nummer();
    /** Wartezeit der Fassade nach dem Beginn der Erkennung in Tests mit haengender Erkennung (100 ms). */
    private static final long KURZ_NANOS = TimeUnit.MILLISECONDS.toNanos(100);
    private static final long MAX_WARTEN_MS = BildFassadeHilfe.WARTEN_MS;
    private static final int GROSS_BREITE = 4000;
    private static final int GROSS_HOEHE = 3000;
    private static final int ABSCHNITTE = 5000;
    private static final int MINDEST_PRUEFUNGEN_PNG = 100;

    private final List<FesteTexterkennung> haengende = new ArrayList<>();

    @AfterEach
    void raeumeAuf() throws InterruptedException {
        haengende.forEach(FesteTexterkennung::freigeben);
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS), "kein haengender Faden nach dem Test");
        assertEquals(0, BildDatei.haengende());
    }

    private FesteTexterkennung haengend() {
        FesteTexterkennung t = FesteTexterkennung.haengend("haengender Text");
        haengende.add(t);
        return t;
    }

    /** Wartet (im Haken der Frist), bis die Erkennung begonnen hat. */
    private static Runnable bisBeginn(FesteTexterkennung t) {
        return () -> {
            try {
                assertTrue(t.warteAufBeginn(MAX_WARTEN_MS), "die Erkennung hat begonnen");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
    }

    /** Liest das kleine Bild; die Fassade wartet nach dem Beginn der Erkennung nur 100 ms plus den Nachlauf. */
    private static DateiAbgelehnt lesenBisZurMeldung(FesteTexterkennung t) {
        SteuerFrist f = SteuerFrist.fuerLesen(-1, KURZ_NANOS, bisBeginn(t));
        return assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(BildFassadeHilfe.png(), Kernbild.Art.PNG, t, f));
    }

    private static boolean nurNullen(byte[] b) {
        for (byte x : b) {
            if (x != 0) {
                return false;
            }
        }
        return true;
    }

    private static Kernbild kernbild() throws DateiAbgelehnt {
        return PngPruefung.pruefen(BildFassadeHilfe.png(), BildFassadeHilfe.frist60());
    }

    // ------------------------------------------------------------------------------------------------ Konstanten

    @Test
    void zeitgrenzeUndGrenzen_sindBenannteKonstanten_undEineStelle() {
        assertEquals(60, BildDatei.MAX_DAUER_SEKUNDEN);
        assertEquals(1, BildDatei.MAX_HAENGENDE);
        assertEquals(Kernbild.MIN_KANTE, BildDatei.MIN_KANTE);
        assertEquals(Kernbild.MAX_KANTE, BildDatei.MAX_KANTE);
        assertEquals(Kernbild.MAX_PIXEL, BildDatei.MAX_PIXEL);
        assertEquals(20, BildDatei.MIN_KANTE);
        assertEquals(10_000, BildDatei.MAX_KANTE);
        assertEquals(25_000_000L, BildDatei.MAX_PIXEL);
    }

    // ------------------------------------------------------------------------------------------------ AK-37

    @Test
    void eineVerlangsamteErkennung_endetMitM21_ohneErgebnis_unddieUnterbrechungBeendetDenFaden()
            throws InterruptedException {
        FesteTexterkennung t = FesteTexterkennung.verlangsamt("langsam", TimeUnit.MINUTES.toMillis(10));
        DateiAbgelehnt e = assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(t));
        assertEquals(M21, e.grund().nummer());
        BildFassadeHilfe.nurWertname(e);
        assertEquals(1, t.aufrufe());
        assertEquals(0, t.geliefert(), "es gibt kein Ergebnis");
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS), "die Unterbrechung beendete den Faden");
    }

    @Test
    void dasVerspaeteteErgebnis_wirdVerworfen_unddasGraubildBleibtBisZurRueckkehrDesFadensUnberuehrt()
            throws InterruptedException {
        FesteTexterkennung t = haengend();
        DateiAbgelehnt e = assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(t));
        assertEquals(M21, e.grund().nummer());
        assertEquals(1, BildDatei.haengende(), "der Faden haengt noch");
        byte[] grau = t.letztesGrau();
        assertNotNull(grau);
        assertFalse(nurNullen(grau), "der haengende Faden benutzt das Graubild noch: es wird nicht ueberschrieben");
        t.freigeben();
        assertTrue(t.warteAufEnde(MAX_WARTEN_MS), "das Ergebnis kommt nach der Meldung an");
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS));
        assertEquals(1, t.geliefert(), "das Ergebnis wurde geliefert, aber nirgends verwendet");
        assertTrue(nurNullen(grau), "nach der Rueckkehr des Fadens ist das Graubild ueberschrieben (N-74)");
    }

    @Test
    void dasZweiteBild_wirdNachM21VerarbeitetSolangeEinFadenHaengt() throws Exception {
        FesteTexterkennung haengt = haengend();
        assertEquals(M21, assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(haengt))
                .grund().nummer());
        assertEquals(1, BildDatei.haengende());
        FesteTexterkennung zweite = FesteTexterkennung.fest("zweites Bild");
        BildDatei.Ergebnis e = BildFassadeHilfe.lesen(zweite);
        assertEquals("zweites Bild", e.text());
        assertEquals(1, zweite.aufrufe());
    }

    @Test
    void dasDritteBild_wirdBeiZweiHaengendenSofortMitM21AbgelehntOhneDieErkennung() throws Exception {
        FesteTexterkennung erste = haengend();
        FesteTexterkennung zweite = haengend();
        assertEquals(M21, assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(erste))
                .grund().nummer());
        assertEquals(M21, assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(zweite))
                .grund().nummer());
        assertEquals(2, BildDatei.haengende());
        FesteTexterkennung dritte = FesteTexterkennung.fest("drittes Bild");
        assertEquals(M21, BildFassadeHilfe.meldung(dritte));
        assertEquals(0, dritte.aufrufe(), "das dritte Bild erreicht die Erkennung nie (G-116)");
        erste.freigeben();
        zweite.freigeben();
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS));
        FesteTexterkennung vierte = FesteTexterkennung.fest("viertes Bild");
        assertEquals("viertes Bild", BildFassadeHilfe.lesen(vierte).text(), "nach dem Ende laeuft es wieder");
    }

    @Test
    void einUnterbrochenerAufrufer_erhaeltM21_behaeltDieUnterbrechung_unddieErkennungBleibtHoechstensEinmal()
            throws InterruptedException {
        FesteTexterkennung t = haengend();
        Thread.currentThread().interrupt();
        DateiAbgelehnt e;
        try {
            e = assertThrows(DateiAbgelehnt.class, () -> BildFassadeHilfe.lesen(t));
        } finally {
            assertTrue(Thread.interrupted(), "die Unterbrechung bleibt erhalten (und wird hier geloescht)");
        }
        assertEquals(M21, e.grund().nummer());
        // Der Auftrag ist abgebrochen. Beide Faelle muessen bestehen: Hat der Faden noch nicht begonnen, beginnt er
        // nie; hat er begonnen, haengt er, bis er frei gegeben wird.
        t.freigeben();
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS), "der Faden endet");
        assertEquals(0, BildDatei.haengende());
        assertEquals(t.aufrufe(), t.geliefert(), "ein begonnener Aufruf hat geliefert, ein nie begonnener nicht");
        if (t.aufrufe() == 1) {
            assertTrue(nurNullen(t.letztesGrau()), "das Graubild ist nach der Rueckkehr ueberschrieben");
        } else {
            assertEquals(0, t.aufrufe(), "die Erkennung ist nie gerufen worden");
            assertEquals(null, t.letztesGrau(), "und hat nie ein Graubild gesehen");
        }
    }

    // ------------------------------------------------------------------------------ Frist in jedem Schritt (N-73)

    @Test
    void eineFristDieSchonAbgelaufenIst_endetVorDerErkennungMitM21_nichtMitM7() {
        FesteTexterkennung t = FesteTexterkennung.fest("nie gelesen");
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(BildFassadeHilfe.png(), Kernbild.Art.PNG, t, Frist.ab(0)));
        assertEquals(M21, e.grund().nummer());
        assertEquals(0, t.aufrufe());
        assertEquals(0, BildDatei.haengende(), "eine abgelaufene Frist ist kein haengender Faden");
    }

    @Test
    void dieFristImDekodieren_istM21_dasKernbildIstUeberschrieben_undNichtsWirdDekodiert() throws DateiAbgelehnt {
        Kernbild k = kernbild();
        FesteTexterkennung t = FesteTexterkennung.fest("nie gelesen");
        long vorher = BildDekodierer.dekodierungen();
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> BildDatei.verarbeiten(k, t, Frist.ab(0)));
        assertEquals(M21, e.grund().nummer());
        assertEquals(vorher, BildDekodierer.dekodierungen());
        assertEquals(0, t.aufrufe());
        assertTrue(nurNullen(k.kernbytes()));
    }

    @Test
    void dieFristInDenGraustufen_istM21_dieErkennungWirdNichtGerufen() throws DateiAbgelehnt {
        long mittenIn = ermittleEndeDerGraustufen() - BildFassadeHilfe.HOEHE / 2;
        FesteTexterkennung t = FesteTexterkennung.fest("nie gelesen");
        Kernbild k = kernbild();
        long vorher = BildDekodierer.dekodierungen();
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.verarbeiten(k, t, SteuerFrist.ablaufNach(mittenIn)));
        assertEquals(M21, e.grund().nummer());
        assertEquals(vorher + 1, BildDekodierer.dekodierungen(), "das Bild wurde dekodiert, die Graustufen liefen");
        assertEquals(0, t.aufrufe());
        assertTrue(nurNullen(k.kernbytes()));
    }

    @Test
    void dieFristNachDerErkennung_verwirftDasErgebnis_M21_unddasGraubildIstUeberschrieben() {
        SteuerFrist f = SteuerFrist.zaehlend();
        FesteTexterkennung inner = FesteTexterkennung.fest("Ergebnis kam zu spaet");
        Texterkennung t = (g, b, h, n) -> {
            Texterkennung.Ergebnis r = inner.erkennen(g, b, h, n);
            f.ablaufen();
            return r;
        };
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.verarbeiten(kernbild(), t, f));
        assertEquals(M21, e.grund().nummer());
        assertEquals(1, inner.aufrufe());
        assertTrue(nurNullen(inner.letztesGrau()));
    }

    @Test
    void dieFristMitten_imEntpackenDerPngBilddaten_endetMitM21() throws Exception {
        byte[] gross = Png.neu(GROSS_BREITE, GROSS_HOEHE, 0, 8).bytes();
        SteuerFrist messung = SteuerFrist.zaehlend();
        PngPruefung.pruefen(gross.clone(), messung);
        long gesamt = messung.zaehler();
        assertTrue(gesamt > MINDEST_PRUEFUNGEN_PNG, "die Datei braucht viele Pruefungen im Entpacken: " + gesamt);
        assertThrows(Frist.Abgelaufen.class, () -> PngPruefung.pruefen(gross.clone(),
                SteuerFrist.ablaufNach(gesamt / 2)), "mitten im Lauf abgelaufen");
        FesteTexterkennung t = FesteTexterkennung.fest("nie gelesen");
        long vorher = BildDekodierer.dekodierungen();
        SteuerFrist f = SteuerFrist.fuerLesen(gesamt / 2, SteuerFrist.LANG, () -> { });
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(gross.clone(), Kernbild.Art.PNG, t, f));
        assertEquals(M21, e.grund().nummer(), "mit M-21, nicht mit M-7");
        assertEquals(0, t.aufrufe());
        assertEquals(vorher, BildDekodierer.dekodierungen());
    }

    @Test
    void dieFristMitten_imAbschnittsgangDesJpeg_endetMitM21() throws Exception {
        Jpeg j = Jpeg.baseline(BildFassadeHilfe.BREITE, BildFassadeHilfe.HOEHE, 1);
        for (int i = 0; i < ABSCHNITTE; i++) {
            j.nachSoi(BildBaukasten.com("x"), 0);
        }
        byte[] jpeg = j.bytes();
        SteuerFrist messung = SteuerFrist.zaehlend();
        JpegPruefung.pruefen(jpeg.clone(), messung);
        long gesamt = messung.zaehler();
        assertTrue(gesamt >= ABSCHNITTE, "eine Pruefung je Abschnitt: " + gesamt);
        assertThrows(Frist.Abgelaufen.class, () -> JpegPruefung.pruefen(jpeg.clone(),
                SteuerFrist.ablaufNach(gesamt / 2)));
        FesteTexterkennung t = FesteTexterkennung.fest("nie gelesen");
        SteuerFrist f = SteuerFrist.fuerLesen(gesamt / 2, SteuerFrist.LANG, () -> { });
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(jpeg.clone(), Kernbild.Art.JPEG, t, f));
        assertEquals(M21, e.grund().nummer());
        assertEquals(0, t.aufrufe());
    }

    // ------------------------------------------------------------------------------------------------ Fehlerwege

    @Test
    void einSpeichermangelInDerVorpruefung_istM21() {
        FesteTexterkennung t = FesteTexterkennung.fest("nie gelesen");
        SteuerFrist f = SteuerFrist.fuerLesenMitFehler(1, OutOfMemoryError::new);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(BildFassadeHilfe.png(), Kernbild.Art.PNG, t, f));
        assertEquals(M21, e.grund().nummer());
        BildFassadeHilfe.nurWertname(e);
    }

    @Test
    void einAndererFehlerInDerVorpruefung_istM7_nieMitText() {
        FesteTexterkennung t = FesteTexterkennung.fest("nie gelesen");
        SteuerFrist f = SteuerFrist.fuerLesenMitFehler(1, StackOverflowError::new);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(BildFassadeHilfe.png(), Kernbild.Art.PNG, t, f));
        assertEquals(M7, e.grund().nummer());
        BildFassadeHilfe.nurWertname(e);
    }

    @Test
    void einSpeichermangelNachDemDekodieren_istM21_einAndererFehlerIstM7_undDasKernbildIstUeberschrieben()
            throws DateiAbgelehnt {
        long mittenIn = ermittleEndeDerGraustufen() - BildFassadeHilfe.HOEHE / 2;
        List<Supplier<Error>> faelle = List.of(OutOfMemoryError::new, StackOverflowError::new);
        for (Supplier<Error> fall : faelle) {
            Kernbild k = kernbild();
            FesteTexterkennung t = FesteTexterkennung.fest("nie gelesen");
            boolean speicher = fall.get() instanceof OutOfMemoryError;
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> BildDatei.verarbeiten(k, t, SteuerFrist.mitFehlerBeiAbfrage(mittenIn, fall)));
            assertEquals(speicher ? M21 : M7, e.grund().nummer());
            assertEquals(0, t.aufrufe());
            assertTrue(nurNullen(k.kernbytes()));
        }
    }

    /**
     * Die Zahl der Pruefungen bis zum Ende der Graustufen: Beim Aufruf der Erkennung sind eine Pruefung der Fassade und
     * die Abfrage der Restzeit nach den Zeilen der Graustufen dazugekommen. Die Graustufen pruefen je Zeile einmal
     * (mindestens {@link BildFassadeHilfe#HOEHE}); ein Ablauf eine halbe Bildhoehe vor dem Ende liegt also mitten
     * darin.
     */
    private long ermittleEndeDerGraustufen() throws DateiAbgelehnt {
        long[] stand = new long[1];
        SteuerFrist messung = SteuerFrist.zaehlend();
        Texterkennung merke = (g, b, h, f) -> {
            stand[0] = messung.zaehler();
            return new Texterkennung.Ergebnis("Text", new int[] {90}, new int[] {0});
        };
        BildDatei.verarbeiten(kernbild(), merke, messung);
        return stand[0] - 2;
    }

    // ------------------------------------------------------------------------------ Puffer (N-66 Nr. 5, N-73, N-74)

    @Test
    void nachDemErfolg_sindKernbytesUndGraubildNurNullen_dasErgebnisBleibtGueltig() throws DateiAbgelehnt {
        Kernbild k = kernbild();
        assertFalse(nurNullen(k.kernbytes()), "Vorbedingung: die Kernbytes enthalten das Bild");
        FesteTexterkennung t = FesteTexterkennung.fest("Text bleibt");
        BildDatei.Ergebnis e = BildDatei.verarbeiten(k, t, BildFassadeHilfe.frist60());
        assertEquals("Text bleibt", e.text());
        assertTrue(nurNullen(k.kernbytes()));
        assertTrue(nurNullen(t.letztesGrau()));
        assertEquals(BildFassadeHilfe.BREITE * BildFassadeHilfe.HOEHE,
                t.letzteBreite() * t.letzteHoehe() / (faktor() * faktor()), "ein Byte je Pixel, vergroessert");
    }

    private static int faktor() {
        return Graustufen.faktor(BildFassadeHilfe.BREITE, BildFassadeHilfe.HOEHE);
    }

    @Test
    void auchBeiAblehnungDerErkennungUndDerEinordnung_sindDiePufferUeberschrieben() throws DateiAbgelehnt {
        for (FesteTexterkennung t : List.of(FesteTexterkennung.fehlt(), FesteTexterkennung.leer(),
                FesteTexterkennung.mitAnteil(10, 10))) {
            Kernbild k = kernbild();
            assertThrows(DateiAbgelehnt.class, () -> BildDatei.verarbeiten(k, t, BildFassadeHilfe.frist60()));
            assertTrue(nurNullen(k.kernbytes()), t.toString());
            assertTrue(nurNullen(t.letztesGrau()), t.toString());
        }
    }

    @Test
    void ueberDieFassade_istDasUebergebeneGraubildEinByteJePixel_mitDenMassenDerVergroesserung()
            throws DateiAbgelehnt {
        FesteTexterkennung t = FesteTexterkennung.fest("x");
        BildFassadeHilfe.lesen(t);
        int f = faktor();
        assertEquals(BildFassadeHilfe.BREITE * f, t.letzteBreite());
        assertEquals(BildFassadeHilfe.HOEHE * f, t.letzteHoehe());
        assertEquals(t.letzteBreite() * t.letzteHoehe(), t.letztesGrau().length);
        assertTrue(t.letzteFristNanos() > 0 && t.letzteFristNanos() <= TimeUnit.SECONDS.toNanos(60),
                "die Erkennung bekommt die verbleibende Zeit");
    }

    // ------------------------------------------------------------------------------ Fehler der Erkennung (D-23)

    @Test
    void dieErlaubtenAblehnungenDerErkennung_kommenUnveraendertAn() {
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT.nummer(), BildFassadeHilfe.meldung(FesteTexterkennung.fehlt()));
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER.nummer(), BildFassadeHilfe.meldung(FesteTexterkennung.defekt()));
        assertEquals(M21, BildFassadeHilfe.meldung(FesteTexterkennung.zuAufwendig()));
        for (int modell : List.of(1, 2, 3)) {
            DateiAbgelehnt e = BildFassadeHilfe.abgelehnt(FesteTexterkennung.modellFehlt(modell));
            assertEquals(Ablehnung.SPRACHMODELL_FEHLT.nummer(), e.grund().nummer());
            assertEquals(modell, e.zahl(), "das Modell bleibt: 1 deu, 2 eng, 3 beide");
        }
    }

    @Test
    void eineAblehnungDieDieErkennungNichtWerfenDarf_unddasWerfenAndererFehler_sindM27_einSpeichermangelM21() {
        assertEquals(M27, BildFassadeHilfe.meldung(FesteTexterkennung.lehntAb(
                new DateiAbgelehnt(Ablehnung.UNGUELTIG))));
        assertEquals(M27, BildFassadeHilfe.meldung(FesteTexterkennung.lehntAb(
                new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, 1, 2))));
        assertEquals(M27, BildFassadeHilfe.meldung(FesteTexterkennung.wirft(new IllegalStateException("Marke"))));
        assertEquals(M27, BildFassadeHilfe.meldung(FesteTexterkennung.wirft(new StackOverflowError())));
        assertEquals(M21, BildFassadeHilfe.meldung(FesteTexterkennung.wirft(new OutOfMemoryError())));
    }

    @Test
    void eineErkennungDieNullLiefert_istM27_einVertragsbruchDerErkennung() {
        Texterkennung leer = (g, b, h, f) -> null;
        assertEquals(M27, BildFassadeHilfe.meldung(leer));
    }

    // ------------------------------------------------------------------------------ Abbildung (ablehnungAus), Abbruch

    @Test
    void ablehnungAus_bildetJedenFehlerAufGenauEineAblehnungAb() {
        DateiAbgelehnt m7 = new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        DateiAbgelehnt m21 = new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        DateiAbgelehnt m27 = new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER);
        DateiAbgelehnt eigene = new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
        assertSame(eigene, BildDatei.ablehnungAus(eigene, m21, m7), "eine Ablehnung bleibt unveraendert");
        assertSame(m21, BildDatei.ablehnungAus(new Frist.Abgelaufen(), m21, m7));
        assertSame(m21, BildDatei.ablehnungAus(new OutOfMemoryError(), m21, m7));
        assertSame(m21, BildDatei.ablehnungAus(new CancellationException(), m21, m7));
        assertSame(m7, BildDatei.ablehnungAus(new IllegalStateException(), m21, m7));
        assertSame(m7, BildDatei.ablehnungAus(new StackOverflowError(), m21, m7));
        assertSame(m27, BildDatei.ablehnungAus(new StackOverflowError(), m21, m27), "der Ersatz ist waehlbar");
    }

    @Test
    void ablehnungAusMitNeuenAblehnungen_dieUrsacheDerAusfuehrung_wirdM21BeiSpeichermangelSonstM7() {
        assertEquals(M21, BildDatei.ablehnungAus(new OutOfMemoryError()).grund().nummer());
        assertEquals(M21, BildDatei.ablehnungAus(new CancellationException()).grund().nummer());
        assertEquals(M7, BildDatei.ablehnungAus(new IllegalStateException("Marke")).grund().nummer());
        BildFassadeHilfe.nurWertname(BildDatei.ablehnungAus(new IllegalStateException("Marke")));
        DateiAbgelehnt e = new DateiAbgelehnt(Ablehnung.BILDMASSE);
        assertSame(e, BildDatei.ablehnungAus(e));
    }

    @Test
    void beiZeitablaufUndUnterbrechung_wirdDerAuftragAbgebrochen_nichtNurDerFadenUnterbrochen() throws IOException {
        String quelle = Files.readString(Path.of("src", "main", "java", "de", "skillshield", "io", "bild",
                "BildDatei.java"), StandardCharsets.UTF_8);
        String ohneKommentare = quelle.lines().filter(z -> !z.strip().startsWith("*") && !z.strip().startsWith("//"))
                .collect(Collectors.joining("\n"));
        assertEquals(2, ohneKommentare.split("aufgabe\\.cancel\\(true\\)", -1).length - 1,
                "Zeitablauf und Unterbrechung brechen den Auftrag ab");
        assertFalse(ohneKommentare.contains("faden.interrupt()"), "der Abbruch ersetzt das blosse Unterbrechen");
    }

    @Test
    void nachFristablaufUndRueckkehrDerHaengendenErkennung_istDerAuftragAbgebrochen_ohneAblegenDesErgebnisses()
            throws InterruptedException {
        FesteTexterkennung t = haengend();
        assertEquals(M21, assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(t))
                .grund().nummer());
        t.freigeben();
        assertTrue(t.warteAufEnde(MAX_WARTEN_MS));
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS));
        // beobachtbar: die Erkennung hat geliefert, die Fassade hat nichts verwendet und nichts mehr zu tun; dass die
        // FutureTask das Ergebnis nicht ablegt (cancel(true) vor der Rueckkehr), folgt aus dem Aufbau (Test davor)
        assertEquals(1, t.geliefert());
        assertEquals(0, BildDatei.haengende());
    }
}
