package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Zeit, Faden und Fehlerabbildung von {@link PdfDatei} (datei-import-pdf AK-35, D-17, G-75, N-3, N-9, N-19, N-20): die
 * Zeitgrenze ist die benannte Konstante 60; eine abgelaufene Frist ist M-21 und nie M-7; ein absichtlich
 * verlangsamter Lesevorgang endet mit M-21 ohne Ergebnis; haengt der Faden, meldet das Lesen M-21 und lehnt jede
 * weitere Datei sofort ab, bis der Faden endet (G-75); jedes {@link Throwable} im Faden wird zu einer Ablehnung
 * ohne Text.
 * Die Tests benutzen nur eigene Dateien und die Bremse, die jeder Schritt des Lesers aufruft.
 */
class PdfZeitTest {

    private static byte[] gut() {
        return BoesePdfs.gut(marke(401));
    }

    /** Eine Datei mit {@code n} Seiten. */
    private static byte[] seiten(int n) {
        PdfBaukasten k = PdfBaukasten.neu();
        for (int i = 1; i <= n; i++) {
            k.seite().zeile(50, 700, 12, "Seite " + i);
        }
        return k.bytes();
    }

    private static void schlafe(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static DateiAbgelehnt lies(byte[] b, Frist f, Runnable bremse) {
        return assertThrows(DateiAbgelehnt.class, () -> PdfDatei.lesen(b, f, bremse));
    }

    @Test
    void zeitgrenze_istDieBenannteKonstante60() {
        assertEquals(60, PdfDatei.MAX_DAUER_SEKUNDEN);
        assertEquals(200, PdfDatei.MAX_SEITEN);
        assertEquals(14_400, PdfDatei.MAX_SEITENKANTE);
        assertEquals(10_000, PdfDatei.MAX_FORMULARAUFRUFE);
    }

    @Test
    void konstantenDerVorpruefung_werdenNichtGedoppelt() throws java.io.IOException {
        // N-20: MAX_STROM, MAX_STROEME, MAX_OBJEKTE und MAX_TIEFE stehen nur in PdfVorpruefung
        for (String name : new String[] {"PdfDatei.java", "PdfLeser.java"}) {
            String q = java.nio.file.Files.readString(java.nio.file.Path.of("src", "main", "java", "de", "skillshield",
                    "io", "pdf", name));
            for (String k : List.of("MAX_STROM =", "MAX_STROEME =", "MAX_OBJEKTE =", "MAX_TIEFE =")) {
                assertTrue(!q.contains(k), name + " darf " + k + " nicht doppeln");
            }
        }
    }

    @Test
    void fristVorBeginn_istM21_nieM7() {
        DateiAbgelehnt e = lies(gut(), Frist.ab(0), () -> { });
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertEquals(21, e.grund().nummer());
        assertEquals("ZU_AUFWENDIG", e.getMessage(), "nur der Aufzaehlungswert");
        assertNull(e.getCause());
    }

    @Test
    void verlangsamterLesevorgang_endetMitM21_ohneErgebnis_inKurzerZeit() {
        warteAufKeinenLeseFaden();
        byte[] datei = seiten(60);
        // aufwaermen: das Laden der Klassen der Bibliothek gehoert nicht in die gemessene Zeit
        assertEquals(60, assertTimeoutPreemptively(Duration.ofSeconds(30), () -> PdfDatei.lesen(datei)).seiten());
        long start = System.nanoTime();
        DateiAbgelehnt e = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> lies(datei,
                Frist.ab(TimeUnit.MILLISECONDS.toNanos(300)), () -> schlafe(25)));
        long millis = (System.nanoTime() - start) / 1_000_000;
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        // Der kooperative Abbruch greift nach der Frist (300 ms); der harte Notausgang (Frist plus 2 Sekunden Nachlauf)
        // waere erst nach mehr als 2,3 Sekunden gekommen. Ohne die Pruefung der Frist im Leser liefe die Datei weiter.
        assertTrue(millis < 1_500, "Abbruch nach der Frist, nicht erst am Notausgang: " + millis + " ms");
        warteAufKeinenLeseFaden();
        assertEquals(0, lebendeLeseFaeden(), "der Faden hat sich selbst beendet");
        // ohne Verlangsamung dieselbe Datei: wird gelesen (also keine Sperre durch einen haengenden Faden)
        assertEquals(60, assertTimeoutPreemptively(Duration.ofSeconds(20),
                () -> PdfDatei.lesen(datei, Frist.ab(TimeUnit.SECONDS.toNanos(30)), () -> { })).seiten());
    }

    @Test
    void jedeFristDauer_endetNurAlsErgebnisOderM21_nieAlsM7() {
        byte[] datei = seiten(12);
        int ergebnisse = 0;
        int zuAufwendig = 0;
        for (long dauer : new long[] {0, 1, 2, 3, 5, 8, 13, 21, 34, 55, 89, 144, 400, 3_000}) {
            try {
                assertEquals(12, PdfDatei.lesen(datei, Frist.ab(TimeUnit.MILLISECONDS.toNanos(dauer)),
                        () -> schlafe(1)).seiten());
                ergebnisse++;
            } catch (DateiAbgelehnt e) {
                assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund(), "Frist " + dauer + " ms");
                zuAufwendig++;
            }
        }
        assertTrue(zuAufwendig >= 1, "die kurzen Fristen schlagen an (Frist 0 ist immer abgelaufen)");
        assertTrue(ergebnisse >= 1, "die laengste Frist von drei Sekunden reicht fuer zwoelf Seiten");
    }

    @Test
    void haengenderFaden_meldetM21_lehntWeitereDateienSofortAb_bisErEndet() throws DateiAbgelehnt {
        warteAufKeinenLeseFaden();
        AtomicBoolean frei = new AtomicBoolean();
        Runnable blockade = () -> {
            // haengt unbeirrt, auch bei Unterbrechung (die Bibliothek haengt intern und reagiert nicht)
            while (!frei.get()) {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    // bewusst ignoriert
                }
            }
        };
        try {
            long start = System.nanoTime();
            DateiAbgelehnt e = lies(gut(), Frist.ab(TimeUnit.MILLISECONDS.toNanos(100)), blockade);
            long millis = (System.nanoTime() - start) / 1_000_000;
            assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
            assertTrue(millis >= 1_900 && millis < 15_000, "Frist plus zwei Sekunden Nachlauf: " + millis + " ms");
            assertEquals(1, lebendeLeseFaeden(), "der haengende Faden lebt");
            // weitere Dateien, auch gueltige, werden sofort abgelehnt, ohne neuen Faden
            for (int i = 0; i < 3; i++) {
                long t = System.nanoTime();
                DateiAbgelehnt weitere = assertThrows(DateiAbgelehnt.class, () -> PdfDatei.lesen(gut()));
                assertEquals(Ablehnung.ZU_AUFWENDIG, weitere.grund());
                assertTrue((System.nanoTime() - t) / 1_000_000 < 1_000, "sofort");
            }
            assertEquals(1, lebendeLeseFaeden(), "keine Stapelung von Faeden");
        } finally {
            frei.set(true);
        }
        // der Faden endet; danach wird wieder gelesen
        warteAufKeinenLeseFaden();
        assertEquals(0, lebendeLeseFaeden());
        assertEquals(1, PdfDatei.lesen(gut()).seiten());
    }

    private static void warteAufKeinenLeseFaden() {
        long ende = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (lebendeLeseFaeden() > 0 && System.nanoTime() < ende) {
            schlafe(5);
        }
    }

    /** S-4: zwei gleichzeitige Aufrufer, die beide haengen, duerfen keinen Faden vergessen. */
    @Test
    void zweiGleichzeitigHaengendeAufrufer_dieSperreMerktBeideFaeden() throws Exception {
        warteAufKeinenLeseFaden();
        AtomicBoolean frei = new AtomicBoolean();
        Runnable blockade = () -> {
            while (!frei.get()) {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    // bewusst ignoriert: die Bibliothek haengt intern
                }
            }
        };
        java.util.concurrent.ExecutorService dienst = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(2);
            java.util.concurrent.Callable<DateiAbgelehnt> aufruf = () -> {
                start.countDown();
                start.await();
                return lies(gut(), Frist.ab(TimeUnit.MILLISECONDS.toNanos(100)), blockade);
            };
            java.util.concurrent.Future<DateiAbgelehnt> a = dienst.submit(aufruf);
            java.util.concurrent.Future<DateiAbgelehnt> b = dienst.submit(aufruf);
            assertEquals(Ablehnung.ZU_AUFWENDIG, a.get(30, TimeUnit.SECONDS).grund());
            assertEquals(Ablehnung.ZU_AUFWENDIG, b.get(30, TimeUnit.SECONDS).grund());
            assertEquals(2, PdfDatei.haengende(), "beide Faeden sind gemerkt");
            frei.set(true);
            warteAufKeinenLeseFaden();
            assertEquals(0, PdfDatei.haengende());
            assertEquals(1, PdfDatei.lesen(gut()).seiten());
        } finally {
            frei.set(true);
            dienst.shutdownNow();
        }
    }

    private static long lebendeLeseFaeden() {
        return Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.getName().equals("pdf-lesen") && t.isAlive()).count();
    }

    // ---------------------------------------------------------------------------------- Fehler im Faden (N-9)

    private static DateiAbgelehnt ausBremse(Throwable t) {
        DateiAbgelehnt e = lies(gut(), Frist.ab(TimeUnit.SECONDS.toNanos(30)), () -> sneaky(t));
        assertEquals(e.grund().name(), e.getMessage(), "nur der Aufzaehlungswert: " + t.getClass().getSimpleName());
        assertNull(e.getCause(), "keine Ursache: " + t.getClass().getSimpleName());
        return e;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneaky(Throwable t) throws T {
        throw (T) t;
    }

    @Test
    void outOfMemory_istM21() {
        assertEquals(Ablehnung.ZU_AUFWENDIG, ausBremse(new OutOfMemoryError("Marke " + marke(402))).grund());
    }

    @Test
    void stapelueberlauf_istM7() {
        assertEquals(Ablehnung.UNGUELTIG, ausBremse(new StackOverflowError()).grund());
    }

    @Test
    void jedesAndereThrowable_istM7_auchBibliotheksfehler() {
        for (Throwable t : List.of(new NoClassDefFoundError("x"), new ExceptionInInitializerError("x"),
                new IllegalStateException("Marke " + marke(403)), new UnsupportedOperationException(),
                new AssertionError("x"), new LinkageError("x"), new java.io.UncheckedIOException(
                        new java.io.IOException("Marke " + marke(404))), new Exception("geprueft"))) {
            assertEquals(Ablehnung.UNGUELTIG, ausBremse(t).grund(), t.getClass().getSimpleName());
        }
    }

    @Test
    void fristImHaken_istM21_auchWennSieAlsAusnahmeAusDemLeserKommt() {
        assertEquals(Ablehnung.ZU_AUFWENDIG, ausBremse(new Frist.Abgelaufen()).grund());
    }

    @Test
    void abbruchDesLesers_tragtSeineAblehnung_undWirdNichtZuM7() {
        assertEquals(Ablehnung.ARCHIVGRENZEN, ausBremse(new PdfLeser.Abbruch(Ablehnung.ARCHIVGRENZEN)).grund());
        assertEquals(Ablehnung.GESCHUETZT, ausBremse(new PdfLeser.Abbruch(Ablehnung.GESCHUETZT)).grund());
        assertEquals(Ablehnung.UNGUELTIG, ausBremse(new PdfLeser.Abbruch(Ablehnung.UNGUELTIG)).grund());
    }

    @Test
    void ausnahmenDerFristUndDesAbbruchs_tragenWederTextNochUrsacheNochStapel() {
        Frist.Abgelaufen a = new Frist.Abgelaufen();
        assertNull(a.getMessage());
        assertNull(a.getCause());
        assertEquals(0, a.getStackTrace().length);
        PdfLeser.Abbruch b = new PdfLeser.Abbruch(Ablehnung.UNGUELTIG);
        assertNull(b.getMessage());
        assertNull(b.getCause());
        assertEquals(0, b.getStackTrace().length);
        assertNotNull(b.ablehnung());
    }

    @Test
    void ergebnis_traegtSeitenzahlUndText_aberDieTextdarstellungNurZahlen() throws DateiAbgelehnt {
        // Erweitert durch datei-import-pdf T-4b: das Ergebnis traegt jetzt auch den Text (AK-5, AK-52); die
        // Textdarstellung nennt weiter nur Zahlen, nie den Text.
        PdfDatei.Ergebnis r = PdfDatei.lesen(seiten(3));
        assertEquals(3, r.seiten());
        assertEquals("Seite 1\n\nSeite 2\n\nSeite 3", r.text());
        assertEquals("Ergebnis[seiten=3, zeichen=" + r.text().length() + "]", r.toString());
        assertTrue(!r.toString().contains("Seite 1"));
    }
}
