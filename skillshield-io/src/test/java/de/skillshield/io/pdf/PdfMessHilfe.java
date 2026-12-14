package de.skillshield.io.pdf;

import de.skillshield.io.DateiTestHilfe;
import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdfparser.PDFParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Gemeinsame Hilfen der Vorab-Messungen am echten PDFBox-JAR (datei-import-pdf T-1): Laden aus {@code byte[]} streng
 * oder nachsichtig mit reiner Speicher-Zwischenablage, Textauszug mit den Einstellungen des Plans (D-16), ein Lauf mit
 * Zeitgrenze und ein Berichtssammler, der nach {@code target/datei-messung} schreibt. Nur Testcode, alle Daten
 * erfunden. Die Ladehilfen rufen {@link PdfSchriftMapper#installieren()} selbst auf (V-4), damit die Bibliothek
 * weder Systemschriften sucht noch einen Zwischenspeicher im Benutzerordner anlegt.
 */
final class PdfMessHilfe {

    private PdfMessHilfe() { }

    /** Streng laden: kein Reparaturmodus ({@code parse(false)}), Zwischenablage nur im Arbeitsspeicher. */
    static PDDocument streng(byte[] bytes) throws IOException {
        PdfSchriftMapper.installieren();
        return new PDFParser(new RandomAccessReadBuffer(bytes), "", null, null,
                IOUtils.createMemoryOnlyStreamCache()).parse(false);
    }

    /** Nachsichtig laden (Reparaturmodus der Bibliothek an), nur zum Vergleich. */
    static PDDocument nachsichtig(byte[] bytes) throws IOException {
        PdfSchriftMapper.installieren();
        return new PDFParser(new RandomAccessReadBuffer(bytes), "", null, null,
                IOUtils.createMemoryOnlyStreamCache()).parse(true);
    }

    /** Der Text des ganzen Dokuments mit den Einstellungen des Plans: nach Lage sortiert, Zeilentrenner LF. */
    static String text(PDDocument doc) throws IOException {
        PDFTextStripper s = new PDFTextStripper();
        s.setSortByPosition(true);
        s.setLineSeparator("\n");
        s.setPageEnd("\n");
        StringWriter w = new StringWriter();
        s.writeText(doc, w);
        return w.toString();
    }

    /** Streng laden und den Text lesen. */
    static String text(byte[] bytes) throws IOException {
        try (PDDocument d = streng(bytes)) {
            return text(d);
        }
    }

    /** Ergebnis eines Laufs mit Zeitgrenze. */
    record Lauf(String ergebnis, long millis) { }

    /**
     * Fuehrt die Aufgabe in einem Daemon-Faden aus und wartet hoechstens {@code sekunden}. Das Ergebnis ist der
     * Wert, oder der Klassenname der Ausnahme (nie ein Text), oder {@code ZEIT}.
     */
    static Lauf mitFrist(Callable<String> aufgabe, int sekunden) {
        ExecutorService dienst = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "pdf-messung");
            t.setDaemon(true);
            return t;
        });
        long start = System.nanoTime();
        Future<String> f = dienst.submit(aufgabe);
        try {
            String wert = f.get(sekunden, TimeUnit.SECONDS);
            return new Lauf(wert, (System.nanoTime() - start) / 1_000_000);
        } catch (TimeoutException e) {
            f.cancel(true);
            return new Lauf("ZEIT", (System.nanoTime() - start) / 1_000_000);
        } catch (java.util.concurrent.ExecutionException e) {
            return new Lauf(e.getCause().getClass().getName(), (System.nanoTime() - start) / 1_000_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Lauf("UNTERBROCHEN", 0);
        } finally {
            dienst.shutdownNow();
        }
    }

    /** Sammelt Berichtszeilen und schreibt sie nach {@code target/datei-messung/<datei>}. */
    static final class Bericht {
        private final List<String> zeilen = new ArrayList<>();
        private final String datei;

        Bericht(String datei) {
            this.datei = datei;
        }

        synchronized void zeile(String z) {
            zeilen.add(z);
        }

        synchronized void schreibe() {
            DateiTestHilfe.schreibeMessung(datei, zeilen);
        }
    }
}
