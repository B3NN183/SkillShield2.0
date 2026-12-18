package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.Texterkennung;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Ein abgelehntes Bild laesst einen vorher geladenen Stand unveraendert (datei-import-screenshots T-13, N-146 Nr. 11,
 * N-124 Nr. 2; AK-5, Stufe [L] mit fester Ausgabe der Erkennung): Erst wird eine Textdatei geladen und gescannt, dann
 * ein Bild, das mit M-7, M-23, M-24 oder M-26 abgelehnt wird. Danach sind Text, Bericht, Funde und Zuordnung
 * unveraendert (die Zahl der Fehlermeldungen waechst um eine je Bild: Die Ablehnung wurde wirklich gemeldet). Die
 * Gegenprobe laedt ein gueltiges Bild: Dann aendert sich der Stand, die Pruefung der Gleichheit schlaegt also an.
 * Eine Sitzung bleibt ueber alle Faelle bestehen; die Erkennung wechselt je Fall ueber eine Weiche. Alle Werte sind
 * erfunden, alle Dateien liegen in {@code @TempDir}.
 */
class BildVorherGeladenTest {

    private static final String MAIL = "anna.beispiel@example.org";
    private static final String VORHER = "Melder " + MAIL + " meldet einen Fehler im Dienst";
    private static final String BILDTEXT = "Der Dienst wurde neu gestartet";
    private static final int UNSICHER = 6;
    private static final int WOERTER = 10;
    private static final int KLEIN = 10;

    @TempDir
    Path ordner;

    private final DateiDialoge dialoge = new DateiDialoge();
    private final AtomicReference<Texterkennung> aktuell = new AtomicReference<>(FesteTexterkennung.fest(BILDTEXT));
    private final Texterkennung weiche = (grau, breite, hoehe, frist) -> aktuell.get().erkennen(grau, breite, hoehe,
            frist);

    /** Der Stand, der unveraendert bleiben muss: Text, Bericht, Funde (Lage, Typ, Auswahl, Platzhalter), Zuordnung. */
    private record Stand(String text, Optional<String> bericht, List<String> funde, String zuordnung,
            ScanZustand scan, String fuerKi) { }

    private static Stand stand(Sitzung s) {
        List<String> funde = new ArrayList<>();
        for (FundZeile z : s.zeilen()) {
            funde.add(z.fund().start() + "," + z.fund().end() + "," + z.fund().type().name() + ","
                    + z.angewaehlt() + "," + z.platzhalter());
        }
        return new Stand(s.geladeneDatei().orElseThrow().text(), s.dateibericht(), funde,
                s.statusleiste().zuordnung(), s.scanZustand(), s.textFuerKi());
    }

    private Sitzung geladeneTextdatei() throws IOException {
        Sitzung s = BildSitzungHilfe.sitzung(weiche, dialoge);
        Path txt = Files.writeString(ordner.resolve("vorher.txt"), VORHER, StandardCharsets.UTF_8);
        BildSitzungHilfe.laden(s, dialoge, txt);
        Attrappen.scannen(s, "ignoriert im Dateimodus");
        assertTrue(s.geladeneDatei().isPresent(), "die Textdatei ist geladen");
        assertFalse(s.zeilen().isEmpty(), "die Textdatei hat Funde");
        assertEquals(List.of(), dialoge.fehler, "keine Meldung beim Laden der Textdatei");
        return s;
    }

    /** Laedt die Bytes als Bild mit der Erkennung und prueft: eine Meldung mehr, nichts anderes geladen. */
    private void ablehnen(Sitzung s, byte[] bytes, Texterkennung erkennung, String fall) throws IOException {
        aktuell.set(erkennung);
        int vorher = dialoge.fehler.size();
        Path bild = Files.write(ordner.resolve("bild-" + fall + ".png"), bytes);
        BildSitzungHilfe.laden(s, dialoge, bild);
        assertEquals(vorher + 1, dialoge.fehler.size(), fall + ": die Ablehnung wurde gemeldet");
        assertEquals(dialoge.fehler.get(vorher), s.statusleiste().meldung(), fall + ": Meldung gleich Statuszeile");
        assertTrue(s.geladeneDatei().isPresent(), fall + ": der vorherige Stand ist noch geladen");
    }

    @Test
    void einAbgelehntesBildLaesstTextBerichtFundeUndZuordnungDerVorherGeladenenTextdateiUnveraendert()
            throws IOException {
        Sitzung s = geladeneTextdatei();
        Stand vorher = stand(s);

        ablehnen(s, new byte[] {1, 2, 3}, FesteTexterkennung.fest(BILDTEXT), "m7");
        assertTrue(vorher.equals(stand(s)), "nach M-7 unveraendert");
        ablehnen(s, BildSitzungHilfe.png(KLEIN, KLEIN), FesteTexterkennung.fest(BILDTEXT), "m23");
        assertTrue(vorher.equals(stand(s)), "nach M-23 unveraendert");
        ablehnen(s, BildSitzungHilfe.png(), FesteTexterkennung.fehlt(), "m24");
        assertTrue(vorher.equals(stand(s)), "nach M-24 unveraendert");
        ablehnen(s, BildSitzungHilfe.png(), FesteTexterkennung.mitAnteil(WOERTER, UNSICHER), "m26");
        assertTrue(vorher.equals(stand(s)), "nach M-26 unveraendert");
        assertEquals(4, dialoge.fehler.size(), "vier Ablehnungen, vier Meldungen");
    }

    @Test
    void gegenprobe_einGueltigesBild_aendertDenStand_dieGleichheitspruefungSchlaegtAn() throws IOException {
        Sitzung s = geladeneTextdatei();
        Stand vorher = stand(s);

        aktuell.set(FesteTexterkennung.fest(BILDTEXT));
        BildSitzungHilfe.laden(s, dialoge, Files.write(ordner.resolve("gut.png"), BildSitzungHilfe.png()));

        assertEquals(List.of(), dialoge.fehler, "das Bild wurde geladen");
        assertFalse(vorher.equals(stand(s)), "der Stand hat sich geaendert");
        assertTrue(s.geladeneDatei().orElseThrow().text().contains("Dienst"), "der Text des Bildes ist geladen");
    }
}
