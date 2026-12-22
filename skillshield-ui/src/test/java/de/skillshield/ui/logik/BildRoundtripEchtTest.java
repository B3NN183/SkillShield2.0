package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.bild.BildPruefbilder;
import de.skillshield.io.bild.BildPruefbilder.Bild;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [T] Rueckuebersetzung mit der echten Texterkennung (datei-import-screenshots T-13, N-146 Nr. 9; AK-47 [T]): Ein Bild
 * wird ueber die {@link Sitzung} mit der Texterkennung des Produkts geladen, gescannt (alle Funde angewaehlt), als
 * {@code .txt} gespeichert; diese {@code .txt} wird mit "Datei zurueckuebersetzen" gelesen und gespeichert. Das
 * Ergebnis ist <b>byte-gleich</b> zum <b>gelieferten</b> Text der Datei vor dem Ersetzen (UTF-8 ohne Kennung), nicht zu
 * einem Soll-Text des Bildes (G-72). Es laufen das Referenz-Ticket in den Fassungen A, B und C und 20 Pruefbilder des
 * Positivkorpus ({@link BildPruefbilder}). Ein Bild, das die Erkennung ohne Fund liest, hat nichts zu ersetzen und
 * zaehlt nicht als Rundreise. Ohne Tesseract am festen Ort wird uebersprungen, mit
 * {@code skillshield.texterkennung.pflicht=true} schlaegt der Test fehl. Alle Dateien liegen in {@code @TempDir}; der
 * Bericht unter {@code target/datei-messung} traegt nur Zahlen.
 */
class BildRoundtripEchtTest {

    private static final int MIN_MIT_FUNDEN = 15;
    private static final String BERICHT = "t13-roundtrip-echt.txt";

    @TempDir
    Path ordner;

    /** Das Ergebnis einer Rundreise: Zahl der Funde und ob die Rueckfassung byte-gleich ist (nur bei Funden). */
    private record Reise(int funde, boolean gleich) { }

    private Reise rundreise(Bild bild, int nummer) throws IOException {
        DateiDialoge dialoge = new DateiDialoge();
        // dieselbe Sitzung wie Sitzung.standard, nur mit der echten Erkennung an der vorhandenen Installation
        Sitzung s = new Sitzung(TextScanner.standard()::scan, new TestZwischenablage(), dialoge,
                BildPruefbilder.echteErkennung());
        Path quelle = Files.write(ordner.resolve("q" + nummer + ".png"), bild.bytes());
        BildSitzungHilfe.laden(s, dialoge, quelle);
        assertTrue(s.geladeneDatei().isPresent(), "Bild " + nummer + ": geladen");
        assertEquals(List.of(), dialoge.fehler, "Bild " + nummer + ": keine Fehlermeldung beim Laden");
        byte[] geladen = s.geladeneDatei().orElseThrow().text().getBytes(StandardCharsets.UTF_8);
        Attrappen.scannen(s, "ignoriert im Dateimodus");
        Path ausgabe = ordner.resolve("a" + nummer + ".txt");
        BildSitzungHilfe.speichern(s, dialoge, ausgabe);
        byte[] ausgabeBytes = Files.readAllBytes(ausgabe);
        // verglichen wird ohne Ausgabe der Bytes (ein Fehlschlag soll keinen erkannten Text melden)
        assertTrue(Arrays.equals(s.textFuerKi().getBytes(StandardCharsets.UTF_8), ausgabeBytes), "Bild " + nummer);
        int funde = s.zeilen().size();
        if (funde == 0) {
            return new Reise(0, false);
        }
        assertFalse(Arrays.equals(geladen, ausgabeBytes), "Bild " + nummer + ": es wurde ersetzt");
        Path rueck = ordner.resolve("r" + nummer + ".txt");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());
        DateiAttrappen.ausfuehren(s, s.dateiZurueckuebersetzenAnfordern());
        assertEquals(List.of(), dialoge.fehler, "Bild " + nummer + ": keine Fehlermeldung auf dem Rueckweg");
        return new Reise(funde, Arrays.equals(geladen, Files.readAllBytes(rueck)));
    }

    @Test
    void referenzTicketUndZwanzigPruefbilder_mitEchterErkennung_sindNachDerRundreiseByteGleichZumGeliefertenText()
            throws IOException {
        BildPruefbilder.voraussetzung();
        List<Bild> alle = new ArrayList<>(BildPruefbilder.referenzTicket());
        alle.addAll(BildPruefbilder.positivBilder());
        int mitFunden = 0;
        int gleich = 0;
        int ticketMitFunden = 0;
        List<String> ungleich = new ArrayList<>();
        for (int i = 0; i < alle.size(); i++) {
            Reise r = rundreise(alle.get(i), i);
            mitFunden += r.funde() > 0 ? 1 : 0;
            gleich += r.gleich() ? 1 : 0;
            if (i < 3 && r.funde() > 0) {
                ticketMitFunden++;
            }
            if (r.funde() > 0 && !r.gleich()) {
                ungleich.add(alle.get(i).name());
            }
        }
        Files.createDirectories(Path.of("target", "datei-messung"));
        Files.write(Path.of("target", "datei-messung", BERICHT), List.of(
                "Rundreise mit echter Erkennung (AK-47 [T]): Bilder " + alle.size() + ", mit Funden " + mitFunden
                        + ", byte-gleich nach der Rundreise " + gleich + ", nicht gleich " + ungleich.size()));
        assertEquals(List.of(), ungleich, "Bilder, deren Rundreise nicht byte-gleich ist");
        assertEquals(3, ticketMitFunden, "das Referenz-Ticket hat in jeder Fassung Funde");
        assertTrue(mitFunden >= MIN_MIT_FUNDEN, "die meisten Bilder haben Funde: " + mitFunden);
        assertEquals(mitFunden, gleich, "jede Rundreise mit Funden ist byte-gleich");
    }
}
