package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Rueckgabe;
import de.skillshield.io.Zufallsdateien;
import de.skillshield.io.Zufallsdateien.PruefFormat;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Roundtrip aller sechs Formate ueber die Fassade (datei-import-stufe1 T-7; AK-62, AK-57, AK-49, AK-61): Datei laden,
 * je Einheit scannen (alle ersetzbaren Funde angewaehlt), pseudonymisiert speichern, die gespeicherte Datei laden und
 * zurueckuebersetzen. Textformate sind danach <b>byte-gleich</b> zum Original (mit Kennung, Zeilenenden, Zeichensatz);
 * bei Office sind alle Einheitentexte gleich und alle geprueften Teile XML-gleich, mit den zwei benannten Ausnahmen:
 * entfernte Eigenschaften (G-5) und die Abschnittsgrenzen an Funden ueber Abschnitte mit verschiedener Formatierung
 * (G-7). Gelaufen wird fuer das Referenz-Ticket in allen sechs Formaten (ohne Profil, Beispielprofil) und fuer je 100
 * Zufallsdateien je Format (fester Seed). Alle Daten sind erfunden; Dateien liegen nur in {@code @TempDir}.
 */
class RoundtripGesamtTest {

    @TempDir
    Path wurzel;

    private record Ergebnis(byte[] ausgabe, byte[] zurueck, String urtext, int funde) {
    }

    private Ergebnis lauf(PruefFormat f, String name, byte[] bytes, Function<String, List<Finding>> scanner)
            throws Exception {
        GeladeneDatei d = GesamtHilfe.laden(wurzel, name, f, bytes);
        Function<String, List<Finding>> je = d.einheitenweise(scanner);
        List<Finding> funde = new ArrayList<>();
        for (Finding x : je.apply(d.text())) {
            if (d.ersetzbar(x.start(), x.end())) {
                funde.add(x);
            }
        }
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of());
        GeladeneDatei d2 = GesamtHilfe.laden(wurzel, name + "-aus", f, a.bytes());
        GesamtHilfe.gleichOhneWerte(r.text(), d2.text(), "AK-49: die Einheitentexte der Ausgabe sind Bereich 3");
        Rueckgabe rg = Dateien.zurueckuebersetzt(d2, r.mapping());
        GesamtHilfe.gleichOhneWerte(d.text(), rg.text(), name + ": zeichengleich");
        assertEquals(0, rg.offen().size(), name);
        return new Ergebnis(a.bytes(), rg.bytes(), d.text(), funde.size());
    }

    private void pruefeGleich(PruefFormat f, String name, byte[] original, Ergebnis e,
            Function<String, List<Finding>> scanner) throws Exception {
        switch (f) {
            case DOCX -> {
                Auszug a = WordTestHilfe.auszug(original);
                GesamtHilfe.xmlGleichDocx(original, e.zurueck(), name, spannendeJe(a, scanner));
                GesamtHilfe.gleichOhneWerte(e.urtext(), WordTestHilfe.text(e.zurueck()), name);
            }
            case XLSX -> {
                GesamtHilfe.xmlGleichXlsx(original, e.zurueck(), name);
                GesamtHilfe.gleichOhneWerte(e.urtext(), ExcelTestHilfe.text(e.zurueck()), name);
                GesamtHilfe.gleichOhneWerte(e.urtext(), ExcelTestHilfe.textUnabhaengig(e.zurueck()),
                        name + " (AK-57)");
            }
            default -> assertArrayEquals(original, e.zurueck(), name + ": byte-gleich");
        }
    }

    /** Obergrenze der Absaetze, deren Laufverteilung sich aendern darf: jeder Absatz mit einem Fund ueber Laeufe. */
    private static int spannendeJe(Auszug a, Function<String, List<Finding>> scanner) {
        List<Finding> alle = new ArrayList<>();
        int pos = 0;
        for (Einheit e : a.einheiten()) {
            for (Finding f : scanner.apply(e.text())) {
                alle.add(new Finding(f.type(), f.originalValue(), f.start() + pos, f.end() + pos, f.confidence(),
                        f.source()));
            }
            pos += e.text().length() + 1;
        }
        return GesamtHilfe.spannende(a, alle);
    }

    @Test
    void dasReferenzTicketKommtInAllenSechsFormatenGleichZurueck() throws Exception {
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        List<String> messung = new ArrayList<>();
        for (Map.Entry<String, Function<String, List<Finding>>> fassung : GesamtHilfe.fassungen().entrySet()) {
            for (PruefFormat f : PruefFormat.values()) {
                String name = "ticket-" + f + "-" + (fassung.getKey().startsWith("ohne") ? "a" : "b");
                byte[] bytes = GesamtHilfe.datei(f, ticket);
                Ergebnis e = lauf(f, name, bytes, fassung.getValue());
                assertTrue(e.funde() >= 10, name + ": das Ticket enthaelt Funde: " + e.funde());
                pruefeGleich(f, name, bytes, e, fassung.getValue());
                messung.add(f + " | " + fassung.getKey() + " | funde=" + e.funde());
            }
        }
        DateiTestHilfe.schreibeMessung("t7-roundtrip-ticket.txt", messung);
    }

    @Test
    void hundertZufallsdateienJeFormatKommenGleichZurueck() throws Exception {
        List<String> messung = new ArrayList<>();
        for (PruefFormat f : PruefFormat.values()) {
            int dateien = 0;
            int funde = 0;
            for (int i = 0; i < Zufallsdateien.JE_FORMAT; i++) {
                Zufallsdateien.Datei z = Zufallsdateien.erzeuge(f, i);
                Ergebnis e = lauf(f, "zufall-" + f + "-" + i, z.bytes(), DateiTestHilfe.standard());
                pruefeGleich(f, z.toString(), z.bytes(), e, DateiTestHilfe.standard());
                dateien++;
                funde += e.funde();
            }
            assertEquals(Zufallsdateien.JE_FORMAT, dateien);
            assertTrue(funde > 100, f + ": die Zufallsdateien enthalten Funde: " + funde);
            messung.add(f + " | dateien=" + dateien + " | funde=" + funde);
        }
        DateiTestHilfe.schreibeMessung("t7-roundtrip-zufall.txt", messung);
    }
}
