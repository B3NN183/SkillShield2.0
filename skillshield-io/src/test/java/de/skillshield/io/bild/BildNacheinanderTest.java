package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.Texterkennung;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Bilder werden nacheinander gelesen (datei-import-screenshots N-102 Nr. 1 und 2, Bedingung der security): Zwei Faeden
 * rufen den oeffentlichen Einstieg {@link BildDatei#lesen(byte[], Dateiformat, Texterkennung)} gleichzeitig auf. Die
 * Erkennung ist eine verlangsamte {@link FesteTexterkennung}, eingepackt in eine Zaehlung, wie viele Aufrufe
 * gleichzeitig in {@code erkennen} sind. Soll: hoechstens einer, beide Bilder geladen, das zweite erst nach dem
 * ersten. Die Gegenprobe ruft den Einstieg ohne Sperre (paketintern) und zeigt zwei gleichzeitige Aufrufe; ohne
 * sie wuerde der Test nie anschlagen. Weiter: Die Frist beginnt erst nach der Sperre, ein haengender Faden haelt
 * die Sperre nicht, ein unterbrochener Wartender endet mit M-21, und das Format und die Grenze von 10 MiB am
 * oeffentlichen Einstieg. Die Tests warten auf Riegel, nie auf knappe Zeiten.
 */
class BildNacheinanderTest {

    private static final String AUSGABE = "Beispieltext fuer das Nacheinander";
    private static final long VERLANGSAMT_MS = 300;
    private static final long MAX_WARTEN_MS = BildFassadeHilfe.WARTEN_MS;
    private static final long KURZ_NANOS = TimeUnit.MILLISECONDS.toNanos(100);
    private static final int ZWEI = 2;
    private static final String START = "start";
    private static final String ENDE = "ende";
    private static final String FRIST = "frist";

    private final List<FesteTexterkennung> haengende = new ArrayList<>();
    private ExecutorService faeden;

    @AfterEach
    void raeumeAuf() throws InterruptedException {
        haengende.forEach(FesteTexterkennung::freigeben);
        if (faeden != null) {
            faeden.shutdownNow();
        }
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS), "kein haengender Faden nach dem Test");
    }

    /** Zaehlt, wie viele Aufrufe gleichzeitig in {@code erkennen} sind, und merkt Anfang und Ende jedes Aufrufs. */
    private static final class Zaehlend implements Texterkennung {
        private final Texterkennung dahinter;
        private final CountDownLatch treffpunkt;
        private final AtomicInteger jetzt = new AtomicInteger();
        private final AtomicInteger hoechstens = new AtomicInteger();
        private final List<String> ereignisse = Collections.synchronizedList(new ArrayList<>());

        Zaehlend(Texterkennung dahinter, CountDownLatch treffpunkt) {
            this.dahinter = dahinter;
            this.treffpunkt = treffpunkt;
        }

        @Override
        public Ergebnis erkennen(byte[] grau, int breite, int hoehe, long fristNanos) throws DateiAbgelehnt {
            hoechstens.accumulateAndGet(jetzt.incrementAndGet(), Math::max);
            ereignisse.add(START);
            try {
                if (treffpunkt != null) {
                    treffpunkt.countDown();
                    if (!treffpunkt.await(MAX_WARTEN_MS, TimeUnit.MILLISECONDS)) {
                        throw new IllegalStateException("kein zweiter Aufruf");
                    }
                }
                return dahinter.erkennen(grau, breite, hoehe, fristNanos);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
            } finally {
                ereignisse.add(ENDE);
                jetzt.decrementAndGet();
            }
        }
    }

    private static Zaehlend verlangsamt() {
        return new Zaehlend(FesteTexterkennung.verlangsamt(AUSGABE, VERLANGSAMT_MS), null);
    }

    /** Startet zwei Faeden zugleich, jeder ruft {@code aufruf}; liefert die beiden Ergebnisse. */
    private List<BildDatei.Ergebnis> zweiGleichzeitig(Callable<BildDatei.Ergebnis> aufruf) throws Exception {
        faeden = Executors.newFixedThreadPool(ZWEI);
        CountDownLatch los = new CountDownLatch(1);
        List<Future<BildDatei.Ergebnis>> zukunft = new ArrayList<>();
        for (int i = 0; i < ZWEI; i++) {
            zukunft.add(faeden.submit(() -> {
                los.await();
                return aufruf.call();
            }));
        }
        los.countDown();
        List<BildDatei.Ergebnis> ergebnisse = new ArrayList<>();
        for (Future<BildDatei.Ergebnis> f : zukunft) {
            ergebnisse.add(f.get(MAX_WARTEN_MS, TimeUnit.MILLISECONDS));
        }
        return ergebnisse;
    }

    // ------------------------------------------------------------------------------------------------ N-102 Nr. 2

    @Test
    void zweiGleichzeitigeAufrufer_derOeffentlicheEinstieg_liestNacheinander() throws Exception {
        Zaehlend t = verlangsamt();
        List<BildDatei.Ergebnis> e = zweiGleichzeitig(
                () -> BildDatei.lesen(BildFassadeHilfe.png(), Dateiformat.PNG, t));
        assertEquals(1, t.hoechstens.get(), "hoechstens ein Aufruf zugleich in der Erkennung");
        assertEquals(List.of(START, ENDE, START, ENDE), t.ereignisse, "das zweite beginnt erst nach dem ersten");
        assertEquals(AUSGABE, e.get(0).text(), "das erste Bild ist geladen");
        assertEquals(AUSGABE, e.get(1).text(), "das zweite Bild ist geladen");
    }

    @Test
    void gegenprobeOhneSperre_zeigtZweiGleichzeitigeAufrufe_derTestKannAlsoAnschlagen() throws Exception {
        Zaehlend t = new Zaehlend(FesteTexterkennung.fest(AUSGABE), new CountDownLatch(ZWEI));
        List<BildDatei.Ergebnis> e = zweiGleichzeitig(
                () -> BildDatei.lesen(BildFassadeHilfe.png(), Kernbild.Art.PNG, t));
        assertEquals(ZWEI, t.hoechstens.get(), "ohne Sperre sind beide gleichzeitig in der Erkennung");
        assertEquals(AUSGABE, e.get(0).text());
        assertEquals(AUSGABE, e.get(1).text());
    }

    @Test
    void dieFristBeginntErstNachDerSperre_dasZweiteBildHatSeineVollenSechzigSekunden() throws Exception {
        Zaehlend t = verlangsamt();
        List<String> ereignisse = t.ereignisse;
        List<BildDatei.Ergebnis> e = zweiGleichzeitig(() -> BildDatei.gesperrt(BildFassadeHilfe.png(),
                Kernbild.Art.PNG, t, () -> {
                    ereignisse.add(FRIST);
                    return BildFassadeHilfe.frist60();
                }));
        assertEquals(List.of(FRIST, START, ENDE, FRIST, START, ENDE), ereignisse,
                "die Frist wird erst angelegt, wenn die Sperre da ist");
        assertEquals(ZWEI, e.size());
    }

    // ------------------------------------------------------------------------------------------------ Sperre frei

    @Test
    void dieSperreWirdAuchNachEinerAblehnungFrei_einFehlerSperrtNichts() throws Exception {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> BildDatei.lesen(BildFassadeHilfe.png(),
                Dateiformat.PNG, FesteTexterkennung.defekt()));
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, e.grund());
        DateiAbgelehnt ungueltig = assertThrows(DateiAbgelehnt.class, () -> BildDatei.lesen(new byte[] {1, 2, 3},
                Dateiformat.PNG, FesteTexterkennung.fest(AUSGABE)));
        assertEquals(Ablehnung.UNGUELTIG, ungueltig.grund());
        assertEquals(AUSGABE, BildDatei.lesen(BildFassadeHilfe.png(), Dateiformat.PNG,
                FesteTexterkennung.fest(AUSGABE)).text(), "danach liest das naechste Bild");
    }

    @Test
    void einHaengenderFadenHaeltDieSperreNicht_dasNaechsteBildWirdDanachGelesen() throws Exception {
        FesteTexterkennung haengend = FesteTexterkennung.haengend("haengender Text");
        haengende.add(haengend);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> BildDatei.gesperrt(BildFassadeHilfe.png(),
                Kernbild.Art.PNG, haengend,
                () -> SteuerFrist.fuerLesen(-1, KURZ_NANOS, () -> warteAufBeginn(haengend))));
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund(), "M-21 nach der Frist");
        assertEquals(1, BildDatei.haengende(), "der Faden haengt noch");
        assertEquals(0, haengend.geliefert(), "es gibt noch kein Ergebnis");
        BildDatei.Ergebnis zweites = BildDatei.lesen(BildFassadeHilfe.png(), Dateiformat.PNG,
                FesteTexterkennung.fest(AUSGABE));
        assertEquals(AUSGABE, zweites.text(), "das zweite Bild kommt an der Sperre vorbei");
        assertEquals(0, haengend.geliefert(), "der erste Faden haengt weiter");
    }

    private static void warteAufBeginn(FesteTexterkennung t) {
        try {
            assertTrue(t.warteAufBeginn(MAX_WARTEN_MS), "die Erkennung hat begonnen");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void einUnterbrochenerWartenderEndetMitM21_seinUnterbrechungszeichenBleibtGesetzt() throws Exception {
        faeden = Executors.newSingleThreadExecutor();
        Future<Boolean> f = faeden.submit(() -> {
            Thread.currentThread().interrupt();
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> BildDatei.lesen(BildFassadeHilfe.png(),
                    Dateiformat.PNG, FesteTexterkennung.fest(AUSGABE)));
            BildFassadeHilfe.nurWertname(e);
            assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
            return Thread.currentThread().isInterrupted();
        });
        assertTrue(waehrend(f), "das Unterbrechungszeichen bleibt gesetzt");
        assertEquals(AUSGABE, BildDatei.lesen(BildFassadeHilfe.png(), Dateiformat.PNG,
                FesteTexterkennung.fest(AUSGABE)).text(), "die Sperre wurde nie genommen");
    }

    private static boolean waehrend(Future<Boolean> f) throws InterruptedException, ExecutionException,
            TimeoutException {
        return f.get(MAX_WARTEN_MS, TimeUnit.MILLISECONDS);
    }

    // ------------------------------------------------------------------------------------------------ N-105 Nr. 1

    @Test
    void jedesAndereFormatAlsPngUndJpegIstEinProgrammfehlerMitFestemText_dieErkennungWirdNieGerufen() {
        FesteTexterkennung t = FesteTexterkennung.fest(AUSGABE);
        for (Dateiformat f : Dateiformat.values()) {
            if (f.istBild()) {
                continue;
            }
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> BildDatei.lesen(BildFassadeHilfe.png(), f, t), f.name());
            assertEquals("kein Bildformat", e.getMessage());
            assertFalse(e.getMessage().contains(f.name()));
        }
        assertThrows(IllegalArgumentException.class,
                () -> BildDatei.lesen(BildFassadeHilfe.png(), (Dateiformat) null, t));
        assertEquals(0, t.aufrufe());
    }

    @Test
    void dieGrenzeVonZehnMibAmEinstieg_einByteDarueberIstM4_ohneSperreUndOhneErkennung() throws DateiAbgelehnt {
        FesteTexterkennung t = FesteTexterkennung.fest(AUSGABE);
        DateiAbgelehnt zuGross = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(new byte[Dateien.MAX_BILDDATEI + 1], Dateiformat.JPEG, t));
        assertEquals(Ablehnung.ZU_GROSS, zuGross.grund());
        BildFassadeHilfe.nurWertname(zuGross);
        assertEquals(0, t.aufrufe());
        // genau an der Grenze: nicht mehr M-4 (die Nullen sind kein Bild, also M-7), und die Erkennung wird nie gerufen
        DateiAbgelehnt anDerGrenze = assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(new byte[Dateien.MAX_BILDDATEI], Dateiformat.PNG, t));
        assertEquals(Ablehnung.UNGUELTIG, anDerGrenze.grund());
        assertEquals(0, t.aufrufe());
        // der Einstieg liest die Bytes nur: das kleine Bild bleibt unveraendert
        byte[] bild = BildFassadeHilfe.png();
        byte[] kopie = bild.clone();
        Dateibericht.Bild b = BildDatei.lesen(bild, Dateiformat.PNG, t).bericht();
        assertEquals(BildFassadeHilfe.BREITE, b.breite());
        assertEquals(BildFassadeHilfe.HOEHE, b.hoehe());
        assertArrayEquals(kopie, bild, "die Bytes gehoeren dem Aufrufer und bleiben unveraendert");
    }
}
