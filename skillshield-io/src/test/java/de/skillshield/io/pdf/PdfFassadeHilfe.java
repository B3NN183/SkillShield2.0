package de.skillshield.io.pdf;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Assertions;

/**
 * Hilfen der Tests der Fassade fuer PDF-Dateien (datei-import-pdf T-5): Dateien in einem Testordner anlegen, ueber
 * {@link Dateien} laden, wie die Sitzung scannen und pseudonymisieren, und in den rohen Bytes nach einer Marke suchen
 * (UTF-8, UTF-16 in beiden Reihenfolgen und Latin-1). Nur Testcode, alle Daten erfunden; schreibt nur in den
 * uebergebenen Ordner ({@code @TempDir}).
 */
final class PdfFassadeHilfe {

    private PdfFassadeHilfe() { }

    /** Ein Scan samt Pseudonymisierung, wie die Sitzung ihn bildet; {@code toString} ohne Inhalt. */
    record Lauf(String bereich3, PlaceholderMapping zuordnung, List<Finding> funde) {
        @Override
        public String toString() {
            return "Lauf[funde=" + funde.size() + "]";
        }
    }

    static Path schreibe(Path ordner, String name, byte[] bytes) throws IOException {
        Files.createDirectories(ordner);
        Path datei = ordner.resolve(name);
        Files.write(datei, bytes);
        return datei;
    }

    /** Laedt ueber die Fassade, in einer Frist. */
    static GeladeneDatei laden(Path datei) throws DateiAbgelehnt {
        return Dateien.laden(Dateiquelle.aus(datei.toString()));
    }

    /** Der Grund der Ablehnung oder {@code null}, wenn die Datei geladen wird; in der Frist, sonst Fehler. */
    static DateiAbgelehnt ablehnung(Path datei, int fristSekunden) {
        return Assertions.assertTimeoutPreemptively(Duration.ofSeconds(fristSekunden), () -> {
            try {
                laden(datei);
                return null;
            } catch (DateiAbgelehnt e) {
                return e;
            }
        }, "Frist ueberschritten");
    }

    /** Alles, was ein Aufrufer an einer Ausnahme sehen koennte: Meldung, Text, Ursache, Stapel. */
    static String sichtbar(Throwable t) {
        java.io.StringWriter w = new java.io.StringWriter();
        t.printStackTrace(new java.io.PrintWriter(w));
        return t.getMessage() + "|" + t + "|" + t.getCause() + "|" + t.getLocalizedMessage() + "|" + w;
    }

    /** Scannt den ganzen Text mit dem Standard-Scanner und pseudonymisiert alle Funde in einem Aufruf. */
    static Lauf pseudonymisiere(GeladeneDatei d) {
        List<Finding> funde = DateiTestHilfe.standard().apply(d.text());
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
        return new Lauf(r.text(), r.mapping(), funde);
    }

    static Ausgabe ausgabe(GeladeneDatei d, Lauf l) throws DateiAbgelehnt {
        return Dateien.pseudonymisiert(d, l.bereich3(), l.funde(), l.zuordnung(), DateiTestHilfe.standard(), Set.of());
    }

    /** Ob die Marke roh in den Bytes steht: UTF-8, UTF-16 (beide Reihenfolgen) oder Latin-1. */
    static boolean enthaelt(byte[] bytes, String marke) {
        for (var cs : List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16BE,
                StandardCharsets.ISO_8859_1)) {
            if (indexOf(bytes, marke.getBytes(cs)) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static int indexOf(byte[] heu, byte[] nadel) {
        for (int i = 0; i + nadel.length <= heu.length; i++) {
            int j = 0;
            while (j < nadel.length && heu[i + j] == nadel[j]) {
                j++;
            }
            if (j == nadel.length) {
                return i;
            }
        }
        return -1;
    }
}
