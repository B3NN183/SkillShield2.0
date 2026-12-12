package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.DateiAblaufTest.DateiDialoge;
import de.skillshield.ui.swing.SwingAttrappen.TestZwischenablage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Hintergrundarbeit an Dateien (datei-import-stufe1 AK-10, D-3), wie {@code ScanStarterTest}: Im Hintergrund läuft nur
 * {@code DateiAuftrag.ausfuehren()}, genau ein Rückruf je Auftrag kommt auf dem Ereignis-Thread an, eine Ablehnung ist
 * ein fester Text ohne Namen und Pfad, und Beenden wartet auf die laufende Arbeit. Das Warten geschieht über einen
 * Zähler, den der Beobachter der Sitzung herunterzählt, mit Zeitgrenze, ohne Raten. Alle Dateien liegen in
 * {@code @TempDir}.
 */
class DateiStarterTest {

    private static final long GRENZE_SEKUNDEN = 30;
    private static final String MARKE = "startermarke-r2t";
    private static final String MAIL = "emil.beispiel@example.org";

    @TempDir
    Path ordner;

    private final DateiDialoge dialoge = new DateiDialoge();
    private final TestZwischenablage zwischenablage = new TestZwischenablage();
    private final List<Throwable> unerwartet = new ArrayList<>();
    private final List<Boolean> beobachterAufEdt = new ArrayList<>();
    private final AtomicReference<CountDownLatch> warten = new AtomicReference<>(new CountDownLatch(1));
    /** Wann die Arbeit als fertig gilt; vorgabe: keine Dateiarbeit mehr offen (nur dann ist "Öffnen" wieder frei). */
    private volatile Predicate<Sitzung> fertigWenn = s -> s.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN);

    private Sitzung sitzung() {
        return edt(() -> {
            Sitzung s = new Sitzung(de.skillshield.core.recognizer.TextScanner.standard()::scan, zwischenablage,
                    dialoge);
            s.beobachten(() -> {
                beobachterAufEdt.add(SwingUtilities.isEventDispatchThread());
                if (fertigWenn.test(s)) {
                    warten.get().countDown();
                }
            });
            return s;
        });
    }

    private void starten(Sitzung s, DateiStarter starter) throws InterruptedException {
        warten.set(new CountDownLatch(1));
        edt(() -> {
            DateiAuftrag auftrag = s.dateiOeffnenAnfordern("").orElseThrow();
            starter.starte(s, auftrag);
        });
        assertTrue(warten.get().await(GRENZE_SEKUNDEN, TimeUnit.SECONDS), "Dateiarbeit nicht rechtzeitig fertig");
        edt(() -> { });
    }

    @Test
    void dasLadenKommtAufDemEreignisThreadAnUndDieSitzungWechseltInDenDateimodus() throws Exception {
        Sitzung s = sitzung();
        dialoge.oeffnenPfade.add(Files.writeString(ordner.resolve("a.txt"), "Mail " + MAIL).toString());

        starten(s, DateiStarter.imHintergrund(unerwartet::add));

        edt(() -> {
            assertEquals("Mail " + MAIL, s.geladeneDatei().orElseThrow().text());
            assertEquals("Datei geladen: Textdatei, 1 Einheit", s.statusleiste().meldung());
        });
        assertEquals(List.of(), unerwartet);
        assertFalse(beobachterAufEdt.contains(false), "jeder Rückruf der Sitzung kam auf dem Ereignis-Thread");
    }

    @Test
    void eineAblehnungKommtAlsFesterTextOhneNamenAufDemEreignisThread() throws Exception {
        Sitzung s = sitzung();
        dialoge.oeffnenPfade.add(ordner.resolve("fehlt-" + MARKE + ".txt").toString());

        starten(s, DateiStarter.imHintergrund(unerwartet::add));

        edt(() -> {
            assertTrue(s.geladeneDatei().isEmpty());
            assertTrue(s.statusleiste().meldung().contains("nicht gelesen"));
            assertFalse(s.statusleiste().meldung().contains(MARKE));
            assertEquals(List.of(s.statusleiste().meldung()), dialoge.fehler);
        });
        assertEquals(List.of(), unerwartet);
        assertFalse(beobachterAufEdt.contains(false));
    }

    @Test
    void einUnerwarteterFehlerBeimUebergebenBeendetDenEreignisThreadNicht() throws Exception {
        Sitzung s = sitzung();
        edt(() -> s.beobachten(() -> {
            if (s.geladeneDatei().isPresent()) {
                throw new IllegalStateException("Marker-Beobachterfehler");
            }
        }));
        dialoge.oeffnenPfade.add(Files.writeString(ordner.resolve("a.txt"), "Mail " + MAIL).toString());

        starten(s, DateiStarter.imHintergrund(unerwartet::add));

        assertEquals(1, unerwartet.size());
        assertTrue(unerwartet.get(0) instanceof IllegalStateException);
    }

    @Test
    void waehrendDerArbeitIstBeendenGesperrtUndDanachWieder() throws Exception {
        Sitzung s = sitzung();
        dialoge.oeffnenPfade.add(Files.writeString(ordner.resolve("a.txt"), "Mail " + MAIL).toString());
        edt(() -> {
            DateiAuftrag auftrag = s.dateiOeffnenAnfordern("").orElseThrow();
            assertFalse(s.beendenAnfordern(), "die Arbeit läuft noch (Starter nicht gestartet)");
            assertFalse(s.bedienzustand().istAktiv(Funktion.SCANNEN));
            assertEquals(Texte.DATEI_WIRD_GEPRUEFT, s.statusleiste().meldung());
            warten.set(new CountDownLatch(1));
            DateiStarter.imHintergrund(unerwartet::add).starte(s, auftrag);
        });
        assertTrue(warten.get().await(GRENZE_SEKUNDEN, TimeUnit.SECONDS));
        edt(() -> {
            assertTrue(s.bedienzustand().istAktiv(Funktion.SCANNEN));
            assertTrue(s.beendenAnfordern());
        });
    }

    @Test
    void speichernUndZurueckuebersetzenLaufenImHintergrundBisZumEnde() throws Exception {
        Sitzung s = sitzung();
        Path quelle = Files.writeString(ordner.resolve("a.txt"), "Mail " + MAIL, StandardCharsets.UTF_8);
        dialoge.oeffnenPfade.add(quelle.toString());
        starten(s, DateiStarter.imHintergrund(unerwartet::add));
        edt(() -> {
            ScanAuftrag scan = s.scanAnfordern("").orElseThrow();
            s.scanAbgeschlossen(scan, scan.ausfuehren());
        });
        Path ausgabe = ordner.resolve("aus.txt");
        dialoge.speichernPfade.add(ausgabe.toString());
        warten.set(new CountDownLatch(1));
        edt(() -> DateiStarter.imHintergrund(unerwartet::add).starte(s, s.dateiSpeichernAnfordern().orElseThrow()));
        assertTrue(warten.get().await(GRENZE_SEKUNDEN, TimeUnit.SECONDS));
        edt(() -> { });

        assertEquals("Mail [[EMAIL_1]]", Files.readString(ausgabe));
        Path rueck = ordner.resolve("rueck.txt");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());
        warten.set(new CountDownLatch(1));
        // Nach dem Zurückübersetzen folgt der Schreibauftrag; fertig ist erst die Meldung "Datei gespeichert".
        fertigWenn = x -> x.statusleiste().meldung().startsWith("Datei gespeichert (1 Stelle zurückübersetzt)");
        DateiStarter starter = DateiStarter.imHintergrund(unerwartet::add);
        edt(() -> starter.starte(s, s.dateiZurueckuebersetzenAnfordern().orElseThrow()));
        assertTrue(warten.get().await(GRENZE_SEKUNDEN, TimeUnit.SECONDS));
        edt(() -> { });

        assertEquals("Mail " + MAIL, readOrFail(rueck));
        assertEquals(List.of(), unerwartet);
    }

    @Test
    void scheitertDerStartDesFolgeauftragsBleibtDieSitzungNichtGesperrt() throws Exception {
        Sitzung s = sitzung();
        dialoge.oeffnenPfade.add(Files.writeString(ordner.resolve("a.txt"), "Mail " + MAIL).toString());
        starten(s, DateiStarter.imHintergrund(unerwartet::add));
        edt(() -> {
            ScanAuftrag scan = s.scanAnfordern("").orElseThrow();
            s.scanAbgeschlossen(scan, scan.ausfuehren());
        });
        Path ausgabe = ordner.resolve("aus.txt");
        dialoge.speichernPfade.add(ausgabe.toString());
        warten.set(new CountDownLatch(1));
        edt(() -> DateiStarter.imHintergrund(unerwartet::add).starte(s, s.dateiSpeichernAnfordern().orElseThrow()));
        assertTrue(warten.get().await(GRENZE_SEKUNDEN, TimeUnit.SECONDS));
        edt(() -> { });

        // Das Zurückübersetzen läuft; der Start des Schreibauftrags danach scheitert.
        AtomicInteger starts = new AtomicInteger();
        DateiStarter starter = DateiStarter.imHintergrund(unerwartet::add, worker -> {
            if (starts.incrementAndGet() > 1) {
                throw new IllegalStateException("Marker-Startfehler " + MARKE);
            }
            worker.execute();
        });
        Path rueck = ordner.resolve("rueck.txt");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());
        warten.set(new CountDownLatch(1));
        fertigWenn = x -> x.statusleiste().meldung().startsWith(Texte.FEHLER);
        edt(() -> starter.starte(s, s.dateiZurueckuebersetzenAnfordern().orElseThrow()));
        assertTrue(warten.get().await(GRENZE_SEKUNDEN, TimeUnit.SECONDS));
        edt(() -> { });

        assertEquals(2, starts.get());
        assertFalse(Files.exists(rueck), "nichts geschrieben");
        edt(() -> {
            assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), "nicht dauerhaft gesperrt");
            assertTrue(s.bedienzustand().istAktiv(Funktion.ZURUECKSETZEN));
            assertEquals(1, dialoge.fehler.size());
            assertFalse(dialoge.fehler.get(0).contains(MARKE), "nur der Klassenname, nie die Meldung");
            assertTrue(s.zuruecksetzenAnfordern());
        });
        assertEquals(List.of(), unerwartet);
    }

    private static String readOrFail(Path pfad) throws IOException {
        return Files.readString(pfad, StandardCharsets.UTF_8);
    }
}
