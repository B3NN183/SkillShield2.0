package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateibericht;
import de.skillshield.io.pdf.PruefstandZugang;
import de.skillshield.io.pdf.PruefstandZugang.KorpusDatei;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Fehlalarm-Messung ueber die Sitzung (datei-import-pdf T-7, AK-60): Der synthetische Korpus aus mindestens 30
 * Pruef-PDFs mit zusammen mindestens 100 Seiten (Ticket-Exporte, Betriebsdokumentation, Tabellen, Kopf- und Fusszeilen,
 * Datumsangaben, Versionsnummern, Ticket- und Change-Nummern, Fachbegriffe, Ligaturen, Umlaute, mehrere Schriften)
 * enthaelt keinen schuetzenswerten Wert. Jede Datei wird als {@code .pdf} ueber {@link Sitzung} geladen und gescannt:
 * Soll 0 Ablehnungen und 0 Funde. Der Bericht (nur {@code target/datei-messung}) nennt Zahl der Dateien, Seiten und
 * Zeichen. Alle Daten sind erfunden; Dateien liegen in {@code @TempDir}. Die Messung an echten PDFs ist nicht geprueft.
 */
class PdfFehlalarmSitzungTest {

    private static final Path BERICHT = Path.of("target", "datei-messung", "pdf-fehlalarm-sitzung-t7.txt");

    @TempDir
    Path ordner;

    @Test
    void ak60_dieDateienDesKorpusWerdenOhneAblehnungGeladenUndLiefernKeinenFund() throws IOException {
        List<KorpusDatei> korpus = PruefstandZugang.fehlalarmKorpus();
        int dateien = 0;
        int seiten = 0;
        long zeichen = 0;
        int funde = 0;
        int abgelehnt = 0;
        for (KorpusDatei k : korpus) {
            Path quelle = Files.write(ordner.resolve("k" + dateien + ".pdf"), k.bytes());
            DateiDialoge dialoge = new DateiDialoge();
            Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
            dialoge.oeffnenPfade.add(quelle.toString());
            DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
            dateien++;
            if (sitzung.geladeneDatei().isEmpty()) {
                abgelehnt++;
                continue;
            }
            Dateibericht.Pdf pdf = sitzung.geladeneDatei().orElseThrow().bericht().pdf().orElseThrow();
            seiten += pdf.seiten();
            zeichen += sitzung.geladeneDatei().orElseThrow().text().length();
            Attrappen.scannen(sitzung, "egal");
            funde += sitzung.zeilen().size();
        }
        List<String> zeilen = new ArrayList<>();
        zeilen.add("Fehlalarm-Messung ueber die Sitzung (T-7, AK-60): nur synthetische Dateien, keine echten PDFs.");
        zeilen.add("Dateien " + dateien + ", Seiten " + seiten + ", Zeichen " + zeichen + ", Funde " + funde
                + ", abgelehnt " + abgelehnt);
        Files.createDirectories(BERICHT.getParent());
        Files.writeString(BERICHT, String.join("\n", zeilen) + "\n", StandardCharsets.UTF_8);
        assertTrue(dateien >= 30, "mindestens 30 Dateien: " + dateien);
        assertTrue(seiten >= 100, "mindestens 100 Seiten: " + seiten);
        assertEquals(0, abgelehnt, "0 Ablehnungen");
        assertEquals(0, funde, "0 Funde");
    }
}
