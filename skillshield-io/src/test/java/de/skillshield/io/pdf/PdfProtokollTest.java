package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.pdf.BoesePdfs.Boese;
import de.skillshield.io.pdf.BoesePdfs.Stufe;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

/**
 * Keine Protokollausgabe der Bibliothek (datei-import-pdf AK-49, D-23, N-8): Bei einem Durchlauf ueber alle Pruef-PDFs
 * (boese Dateien, gueltige Dateien, Lecktest-Stellen) mit umgeleiteten Standardstroemen und Handlern an der Wurzel und
 * an den drei Loggern der Bibliothek kommt nichts an, insbesondere keine Marke. Eine Kontrollmeldung eines fremden
 * Loggers zeigt, dass die Handler wirken. Die Logger der Bibliothek stehen nach dem ersten Lesen auf {@code OFF}, ohne
 * Eltern-Handler. Der Pruefstand bleibt unberuehrt; alle Dateien laufen nur durch {@link PdfDatei}.
 */
class PdfProtokollTest {

    private static final List<String> LOGGER_NAMEN = List.of("org.apache.pdfbox", "org.apache.fontbox",
            "org.apache.commons.logging");

    @Test
    void dieLoggerDerBibliothekSindAus_nachDemErstenLesen() {
        assertEquals(null, lauf(BoesePdfs.gut(PdfLeckStellen.marke(430)), 30, "erste Datei"));
        for (String name : LOGGER_NAMEN) {
            Logger l = Logger.getLogger(name);
            assertEquals(Level.OFF, l.getLevel(), name);
            assertFalse(l.getUseParentHandlers(), name + " ohne Eltern-Handler");
        }
    }

    /**
     * D-23, N-8: Die eigene Schriftzuordnung von {@code PdfLeser} liefert fuer jede Anfrage die mitgelieferte
     * Ersatzschrift aus der JAR der Bibliothek, nie eine Systemschrift. (Dass dabei kein Zwischenspeicher im
     * Benutzerordner entsteht, belegt in T-6 die zweite JVM.) Aufruf ueber Reflexion, weil die Klasse privat ist.
     */
    @Test
    void schriftzuordnungDesLesers_liefertFuerJedeAnfrageDieMitgelieferteErsatzschrift() throws Exception {
        assertEquals(null, lauf(BoesePdfs.gut(PdfLeckStellen.marke(431)), 30, "Klasse laden"));
        Class<?> klasse = Class.forName("de.skillshield.io.pdf.PdfLeser$Schriftzuordnung");
        java.lang.reflect.Constructor<?> bauer = klasse.getDeclaredConstructor();
        bauer.setAccessible(true);
        Object zuordnung = bauer.newInstance();
        Class<?> beschreibung = Class.forName("org.apache.pdfbox.pdmodel.font.PDFontDescriptor");
        for (String methode : List.of("getTrueTypeFont", "getFontBoxFont")) {
            java.lang.reflect.Method m = klasse.getDeclaredMethod(methode, String.class, beschreibung);
            m.setAccessible(true);
            Object abbildung = m.invoke(zuordnung, "Arial-" + PdfLeckStellen.marke(431), null);
            Object schrift = abbildung.getClass().getMethod("getFont").invoke(abbildung);
            assertTrue(schrift.getClass().getSimpleName().contains("TrueTypeFont"), methode);
            assertEquals(true, abbildung.getClass().getMethod("isFallback").invoke(abbildung), methode);
            assertFalse(schrift.toString().contains("lecktest"), "kein Name der Anfrage in der Ersatzschrift");
        }
    }

    @Test
    void keineAusgabeDerBibliothek_ueberAllePruefPdfsUndAlleFehlerfaelle() {
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        ByteArrayOutputStream fehler = new ByteArrayOutputStream();
        List<String> protokoll = Collections.synchronizedList(new ArrayList<>());
        Handler h = new Handler() {
            @Override
            public void publish(LogRecord r) {
                protokoll.add(r.getLoggerName() + "|" + r.getLevel());
            }

            @Override
            public void flush() { }

            @Override
            public void close() { }
        };
        h.setLevel(Level.ALL);
        PrintStream altAus = System.out;
        PrintStream altFehler = System.err;
        Logger wurzel = Logger.getLogger("");
        List<Logger> bibliothek = LOGGER_NAMEN.stream().map(Logger::getLogger).toList();
        int dateien = 0;
        try {
            System.setOut(new PrintStream(aus, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(fehler, true, StandardCharsets.UTF_8));
            wurzel.addHandler(h);
            bibliothek.forEach(l -> l.addHandler(h));
            for (Boese b : BoesePdfs.alle()) {
                if (b.stufe() == Stufe.LESESTELLE) {
                    continue;
                }
                lauf(b.datei().get(), b.fristSekunden(), b.name());
                dateien++;
            }
            for (PdfLeseHilfe.Gueltig g : PdfLeseHilfe.gueltige()) {
                lauf(g.datei().get(), 30, g.name());
                dateien++;
            }
            for (PdfLeckStellen.Stelle s : PdfLeckStellen.alle()) {
                lauf(s.datei().get(), 30, s.name());
                dateien++;
            }
            // FINE: erreicht die Handler, aber nicht die Konsole der Standardeinstellung (dort ab INFO)
            Logger kontrolle = Logger.getLogger("fremd.kontrolle");
            kontrolle.setLevel(Level.ALL);
            kontrolle.fine("Kontrolle");
        } finally {
            System.setOut(altAus);
            System.setErr(altFehler);
            wurzel.removeHandler(h);
            bibliothek.forEach(l -> l.removeHandler(h));
        }
        assertTrue(dateien >= 400, "alle Pruef-PDFs wurden gelesen: " + dateien);
        assertEquals(0, aus.size(), "nichts auf der Standardausgabe");
        assertEquals(0, fehler.size(), "nichts auf dem Fehlerstrom");
        assertEquals(List.of("fremd.kontrolle|FINE"), protokoll, "nur die Kontrolle kommt an");
        assertFalse(aus.toString(StandardCharsets.UTF_8).contains("lecktest-"));
        assertFalse(fehler.toString(StandardCharsets.UTF_8).contains("lecktest-"));
    }
}
