package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Gemeinsame Hilfen der Tests von datei-import-pdf T-4 (Teil a): ein Lauf durch {@link PdfDatei} in einer Frist, die
 * Pruefung eines Sollwerts und die Liste aller gueltigen Pruefdateien (Zwillinge, gueltige Grenzdateien, Fehlalarm-
 * Korpus, Korpus-PDFs, Referenz-Ticket, Berichtsdateien, Zufalls-PDFs). Boese Pruefdateien laufen nur ueber
 * {@link PdfDatei} (mit Vorpruefung und Frist), nie roh durch die Bibliothek. Nur Testcode, alle Daten erfunden.
 */
final class PdfLeseHilfe {

    private PdfLeseHilfe() { }

    /** Eine gueltige Pruefdatei mit Namen. */
    record Gueltig(String name, Supplier<byte[]> datei) { }

    /** Liest die Datei ueber {@link PdfDatei} in der Frist; liefert die Ablehnung oder {@code null}. */
    static DateiAbgelehnt lauf(byte[] bytes, int fristSekunden, String name) {
        return assertTimeoutPreemptively(Duration.ofSeconds(fristSekunden), () -> {
            try {
                PdfDatei.lesen(bytes);
                return null;
            } catch (DateiAbgelehnt e) {
                return e;
            }
        }, "Frist ueberschritten: " + name);
    }

    /** Liest die Datei und liefert das Ergebnis; eine Ablehnung ist ein Fehler. */
    static PdfDatei.Ergebnis geladen(byte[] bytes, int fristSekunden, String name) {
        return assertTimeoutPreemptively(Duration.ofSeconds(fristSekunden), () -> {
            try {
                return PdfDatei.lesen(bytes);
            } catch (DateiAbgelehnt e) {
                throw new AssertionError(name + " wurde abgelehnt: " + e.grund(), null);
            }
        }, "Frist ueberschritten: " + name);
    }

    /** Prueft den Sollwert {@code M-n}, dass die Meldung nur der Aufzaehlungswert ist und keine Ursache hat. */
    static void sollwert(String soll, DateiAbgelehnt e, String name) {
        if (e == null) {
            throw new AssertionError(name + ": die Datei wurde nicht abgelehnt, Sollwert " + soll);
        }
        assertEquals(Integer.parseInt(soll.substring(2)), e.grund().nummer(), name + " Sollwert " + soll);
        assertEquals(e.grund().name(), e.getMessage(), "die Meldung ist nur der Aufzaehlungswert: " + name);
        assertNull(e.getCause(), name);
    }

    private static final class Gross {
        static final byte[] DATEN = PdfBaukasten.flate(new byte[20 << 20]);
    }

    /** 20 MiB Nullbytes, als Flate gepackt (unter 30 KiB); erst beim ersten Aufruf gebaut. */
    static byte[] gross() {
        return Gross.DATEN;
    }

    /** Die bisher im aktuellen Faden zugeteilten Bytes des Heaps. */
    static long zugeteilt() {
        com.sun.management.ThreadMXBean mx =
                (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        return mx.getCurrentThreadAllocatedBytes();
    }

    /**
     * Vorpruefung und Leser im aktuellen Faden (zum Messen der zugeteilten Bytes); liefert die Ablehnung oder
     * {@code null}. Nur fuer eigene Dateien der Tests, deren Ablehnung schon die Vorpruefung oder der Leser vor dem
     * Entpacken ausspricht.
     */
    static DateiAbgelehnt direkt(byte[] datei) {
        try {
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
            PdfLeser.lesen(datei, v, Frist.ab(30_000_000_000L));
            return null;
        } catch (DateiAbgelehnt e) {
            return e;
        }
    }

    /** Sollwert und weniger als 8 MiB zugeteilt: der Strom wurde nicht entpackt. */
    static void ohneEntpacken(String soll, byte[] datei, String name) {
        assertNull(direkt(BoesePdfs.gut("lecktest-99@example.org")), "Aufwaermen");
        long vor = zugeteilt();
        DateiAbgelehnt e = direkt(datei);
        long nach = zugeteilt();
        sollwert(soll, e, name);
        if (nach - vor >= 8L << 20) {
            throw new AssertionError(name + ": zugeteilt " + (nach - vor) + " Bytes");
        }
    }

    static String nummer(Ablehnung a) {
        return "M-" + a.nummer();
    }

    static BoesePdfs.Boese boese(String name) {
        return BoesePdfs.alle().stream().filter(b -> b.name().equals(name)).findFirst().orElseThrow();
    }

    /** Alle gueltigen Pruefdateien (ohne die zwei Dateien der Stufe LESESTELLE). */
    static List<Gueltig> gueltige() {
        List<Gueltig> l = new ArrayList<>();
        for (BoesePdfs.Boese b : BoesePdfs.alle()) {
            if (b.zwilling() != null) {
                l.add(new Gueltig("zwilling-" + b.name(), b.zwilling()));
            }
            if (b.gueltig()) {
                l.add(new Gueltig(b.name(), b.datei()));
            }
        }
        for (PdfFehlalarmKorpus.Pdf p : PdfFehlalarmKorpus.alle()) {
            byte[] bytes = p.bytes();
            l.add(new Gueltig("fehlalarm-" + p.name(), () -> bytes));
        }
        for (PdfKorpusSaetze.KorpusPdf k : PdfKorpusSaetze.standard()) {
            byte[] bytes = k.bytes();
            l.add(new Gueltig("korpus-" + k.korpus(), () -> bytes));
        }
        for (PdfKorpusSaetze.KorpusPdf k : PdfKorpusSaetze.mitStoerzeichen()) {
            byte[] bytes = k.bytes();
            l.add(new Gueltig("korpus-stoer-" + k.korpus(), () -> bytes));
        }
        l.add(new Gueltig("referenz-fliesstext", ReferenzTicketPdf::fliesstext));
        l.add(new Gueltig("referenz-tabelle", ReferenzTicketPdf::tabelle));
        l.add(new Gueltig("referenz-umbruch", ReferenzTicketPdf::umbruch));
        l.add(new Gueltig("bericht-silbentrennung", PdfBerichtDateien::silbentrennung));
        l.add(new Gueltig("bericht-zaehlung", PdfBerichtDateien::zaehlung));
        for (ZufallsPdfs.ZufallsPdf z : ZufallsPdfs.alle()) {
            byte[] bytes = z.bytes();
            l.add(new Gueltig("zufall-" + z.nr(), () -> bytes));
        }
        return l;
    }
}
