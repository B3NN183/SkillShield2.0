package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeGeheimnisse;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-screenshots T-11, AK-47 (Roundtrip, Stufe [L] mit fester Ausgabe der Erkennung): Bild laden, scannen
 * (alle Funde angewählt), als {@code .txt} speichern, diese {@code .txt} mit "Datei zurückübersetzen" lesen und
 * speichern: Das Ergebnis ist byte-gleich zum Text der Datei vor dem Ersetzen (UTF-8 ohne Kennung). Es laufen das
 * Referenz-Ticket des Kerns als feste Ausgabe und 100 zufällige synthetische Texte mit festem Startwert, jeweils über
 * die {@link Sitzung}. Verglichen wird mit dem gelieferten Text der geladenen Datei, nicht mit einem Soll-Text des
 * Bildes (G-72). Alle Werte sind erfunden; geschrieben wird nur in {@code @TempDir}.
 */
class BildRoundtripTest {

    private static final long STARTWERT = 20261217L;
    private static final int ANZAHL = 100;
    private static final int MIN_MIT_FUNDEN = 50;
    private static final int MAX_ZEILEN = 6;
    private static final int MAX_TEILE = 5;
    private static final int MAX_ZAHL = 90;
    private static final int MAX_HOST = 250;
    private static final String[] WOERTER = {"Dienst", "neu", "gestartet", "Berechtigungsfehler", "Ticket", "Export",
        "Server", "Müller", "Grüße", "Abrechnungsexport", "Version", "Melder"};

    @TempDir
    Path ordner;

    private static String ticket() throws IOException {
        try (InputStream in = SynthetischeGeheimnisse.class
                .getResourceAsStream("/de/skillshield/core/geheimnis/referenz-ticket.txt")) {
            assertNotNull(in, "das Referenz-Ticket fehlt");
            return SynthetischeGeheimnisse.dekodiere(in.readAllBytes(), "geheimnis/referenz-ticket.txt");
        }
    }

    /** Ergebnis einer Rundreise: der Text der geladenen Datei, die Zahl der Funde und die Bytes der Rückfassung. */
    private record Reise(String geladen, int funde, byte[] zurueck) { }

    private Reise rundreise(String erkannt, String nummer) throws IOException {
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung s = BildSitzungHilfe.sitzung(FesteTexterkennung.fest(erkannt), dialoge);
        BildSitzungHilfe.laden(s, dialoge, BildSitzungHilfe.pngDatei(ordner, "q" + nummer + ".png"));
        String geladen = s.geladeneDatei().orElseThrow().text();
        Attrappen.scannen(s, "egal");
        Path ausgabe = ordner.resolve("a" + nummer + ".txt");
        BildSitzungHilfe.speichern(s, dialoge, ausgabe);
        byte[] ausgabeBytes = Files.readAllBytes(ausgabe);
        assertArrayEquals(s.textFuerKi().getBytes(StandardCharsets.UTF_8), ausgabeBytes, "Datei " + nummer);
        int funde = s.zeilen().size();
        if (funde == 0) {
            return new Reise(geladen, 0, null);
        }
        assertFalse(Arrays.equals(geladen.getBytes(StandardCharsets.UTF_8), ausgabeBytes), "es wurde ersetzt");
        Path rueck = ordner.resolve("r" + nummer + ".txt");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());
        DateiAttrappen.ausfuehren(s, s.dateiZurueckuebersetzenAnfordern());
        assertEquals(List.of(), dialoge.fehler, "keine Fehlermeldung auf dem Weg, Datei " + nummer);
        return new Reise(geladen, funde, Files.readAllBytes(rueck));
    }

    @Test
    void dasReferenzTicketIstNachDerRundreiseByteGleichZumTextDerDatei() throws IOException {
        Reise r = rundreise(ticket(), "ticket");

        assertTrue(r.funde() > 0, "das Referenz-Ticket hat Funde");
        assertArrayEquals(r.geladen().getBytes(StandardCharsets.UTF_8), r.zurueck());
    }

    @Test
    void hundertZufallsTexteSindNachDerRundreiseByteGleich() throws IOException {
        Random zufall = new Random(STARTWERT);
        int mitFunden = 0;
        for (int i = 0; i < ANZAHL; i++) {
            Reise r = rundreise(zufallsText(zufall), String.valueOf(i));
            if (r.zurueck() != null) {
                mitFunden++;
                assertArrayEquals(r.geladen().getBytes(StandardCharsets.UTF_8), r.zurueck(), "Datei " + i);
            }
        }
        assertTrue(mitFunden >= MIN_MIT_FUNDEN, "die meisten Texte haben Funde: " + mitFunden);
    }

    private static String zufallsText(Random zufall) {
        StringBuilder text = new StringBuilder();
        int zeilen = 1 + zufall.nextInt(MAX_ZEILEN);
        for (int z = 0; z < zeilen; z++) {
            if (z > 0) {
                text.append('\n');
            }
            int teile = 2 + zufall.nextInt(MAX_TEILE);
            for (int t = 0; t < teile; t++) {
                if (t > 0) {
                    text.append(' ');
                }
                switch (zufall.nextInt(MAX_TEILE)) {
                    case 0 -> text.append("kollege").append(zufall.nextInt(MAX_ZAHL)).append("@example.org");
                    case 1 -> text.append("192.0.2.").append(zufall.nextInt(MAX_HOST));
                    default -> text.append(WOERTER[zufall.nextInt(WOERTER.length)]);
                }
            }
        }
        return text.toString();
    }
}
