package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeGeheimnisse;
import de.skillshield.io.pdf.PdfBaukasten;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-pdf T-6, AK-42 (Roundtrip): PDF laden, scannen (alle Funde angewählt), als {@code .txt} speichern, diese
 * {@code .txt} mit "Datei zurückübersetzen" lesen und speichern: Das Ergebnis ist byte-gleich zum Text der Datei vor
 * dem Ersetzen (UTF-8 ohne Kennung, {@code \n}). Es laufen das Referenz-Ticket des Kerns als Prüf-PDF (Fließtext) und
 * 100 zufällige synthetische PDFs mit festem Startwert, jeweils über die {@link Sitzung}. Alle Werte sind erfunden;
 * geschrieben wird nur in {@code @TempDir}.
 */
class PdfRoundtripTest {

    @TempDir
    Path ordner;

    private static String ticket() throws IOException {
        try (InputStream in = SynthetischeGeheimnisse.class
                .getResourceAsStream("/de/skillshield/core/geheimnis/referenz-ticket.txt")) {
            assertTrue(in != null, "das Referenz-Ticket fehlt");
            return SynthetischeGeheimnisse.dekodiere(in.readAllBytes(), "geheimnis/referenz-ticket.txt");
        }
    }

    /** Die Fassung "Fließtext" des Referenz-Tickets: eine PDF-Zeile je nicht leere Zeile des Tickets. */
    private static byte[] fliesstext(List<String> zeilen) {
        PdfBaukasten k = PdfBaukasten.neu().flate(true);
        PdfBaukasten.Seite s = k.seite().groesse(3000, 842);
        double y = 800;
        for (String z : zeilen) {
            s.zeile(50, y, 10, z);
            y -= 14;
        }
        return k.bytes();
    }

    /** Laden, scannen, als .txt speichern, zurückübersetzen und speichern; die Bytes der Rückfassung. */
    private byte[] rundreise(byte[] pdf, String nummer, String erwarteterText) throws IOException {
        Path quelle = Files.write(ordner.resolve("q" + nummer + ".pdf"), pdf);
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung s = Sitzung.standard(new TestZwischenablage(), dialoge);
        dialoge.oeffnenPfade.add(quelle.toString());
        DateiAttrappen.ausfuehren(s, s.dateiOeffnenAnfordern(""));
        String text = s.geladeneDatei().orElseThrow().text();
        if (erwarteterText != null) {
            assertEquals(erwarteterText, text, "der Text der PDF-Datei");
        }
        ScanAuftrag auftrag = s.scanAnfordern("egal").orElseThrow();
        s.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
        Path ausgabe = ordner.resolve("a" + nummer + ".txt");
        dialoge.speichernPfade.add(ausgabe.toString());
        DateiAttrappen.ausfuehren(s, s.dateiSpeichernAnfordern());
        assertTrue(Files.exists(ausgabe), "die Ausgabe wurde gespeichert");
        byte[] ausgabeBytes = Files.readAllBytes(ausgabe);
        assertArrayEquals(s.textFuerKi().getBytes(StandardCharsets.UTF_8), ausgabeBytes);
        int stellen = s.zeilen().size();
        if (stellen == 0) {
            return null;
        }
        assertFalse(java.util.Arrays.equals(text.getBytes(StandardCharsets.UTF_8), ausgabeBytes), "es wurde ersetzt");
        Path rueck = ordner.resolve("r" + nummer + ".txt");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());
        DateiAttrappen.ausfuehren(s, s.dateiZurueckuebersetzenAnfordern());
        assertEquals(List.of(), dialoge.fehler, "keine Fehlermeldung auf dem Weg");
        return Files.readAllBytes(rueck);
    }

    @Test
    void dasReferenzTicketAlsPdfIstNachDerRundreiseByteGleichZumTextDerDatei() throws IOException {
        List<String> zeilen = new ArrayList<>();
        for (String z : ticket().split("\n")) {
            if (!z.isEmpty()) {
                zeilen.add(z);
            }
        }
        String erwartet = String.join("\n", zeilen);

        byte[] zurueck = rundreise(fliesstext(zeilen), "ticket", erwartet);

        assertArrayEquals(erwartet.getBytes(StandardCharsets.UTF_8), zurueck);
    }

    @Test
    void hundertZufallsPdfDateienSindNachDerRundreiseByteGleich() throws IOException {
        Random zufall = new Random(20261215L);
        String[] woerter = {"Dienst", "neu", "gestartet", "Berechtigungsfehler", "Ticket", "Export", "Server",
            "Müller", "Grüße", "Abrechnungsexport", "Version", "Melder"};
        int mitFunden = 0;
        for (int i = 0; i < 100; i++) {
            PdfBaukasten k = PdfBaukasten.neu().flate(zufall.nextBoolean());
            int seiten = 1 + zufall.nextInt(3);
            for (int p = 0; p < seiten; p++) {
                PdfBaukasten.Seite seite = k.seite().groesse(1500, 842);
                int zeilen = 1 + zufall.nextInt(6);
                double y = 800;
                for (int z = 0; z < zeilen; z++) {
                    StringBuilder zeile = new StringBuilder();
                    int teile = 2 + zufall.nextInt(5);
                    for (int t = 0; t < teile; t++) {
                        if (t > 0) {
                            zeile.append(' ');
                        }
                        switch (zufall.nextInt(5)) {
                            case 0 -> zeile.append("kollege").append(zufall.nextInt(90)).append("@example.org");
                            case 1 -> zeile.append("192.0.2.").append(zufall.nextInt(250));
                            default -> zeile.append(woerter[zufall.nextInt(woerter.length)]);
                        }
                    }
                    seite.zeile(50, y, 11, zeile.toString());
                    y -= 16;
                }
            }
            byte[] zurueck = rundreise(k.bytes(), String.valueOf(i), null);
            if (zurueck != null) {
                mitFunden++;
                String text = erneutGeladen(i);
                assertArrayEquals(text.getBytes(StandardCharsets.UTF_8), zurueck, "Datei " + i);
            }
        }
        assertTrue(mitFunden >= 50, "die meisten Dateien haben Funde: " + mitFunden);
    }

    /** Der Text der Datei vor dem Ersetzen: aus einer frischen Sitzung, die dieselbe PDF-Datei lädt. */
    private String erneutGeladen(int nummer) {
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung s = Sitzung.standard(new TestZwischenablage(), dialoge);
        dialoge.oeffnenPfade.add(ordner.resolve("q" + nummer + ".pdf").toString());
        DateiAttrappen.ausfuehren(s, s.dateiOeffnenAnfordern(""));
        return s.geladeneDatei().orElseThrow().text();
    }
}
