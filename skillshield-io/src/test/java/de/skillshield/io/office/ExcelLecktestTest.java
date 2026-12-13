package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Lecktest der Excel-Stellen (datei-import-stufe1 T-6; AK-35 fuer Excel, AK-34, AK-31, AK-45): fuer jede Excel-Stelle
 * der eingefrorenen Stellenliste baut der Pruefstand eine Datei mit einer Marke an genau dieser Stelle; das Ergebnis
 * des Produkts ist "an nicht ersetzbarer Stelle: M-14" oder "die Marke steht nirgends in der Ausgabe" (roh und
 * entpackt, UTF-8 und UTF-16). Ein Treffer im Pruefstand aendert das Produkt, nie die Liste. Die Dateien laufen ueber
 * die Fassade und echte Dateien in {@code @TempDir}. Alle Daten sind erfunden.
 */
class ExcelLecktestTest {

    @TempDir
    Path wurzel;

    private static List<LeckStellen.Stelle> excel() {
        return LeckStellen.alle().stream().filter(s -> s.format() == LeckStellen.Format.XLSX).toList();
    }

    private GeladeneDatei laden(String id, byte[] bytes) throws Exception {
        Path datei = wurzel.resolve(id + ".xlsx");
        Files.write(datei, bytes);
        return Dateien.laden(Dateiquelle.aus(datei.toString()));
    }

    private static void keineMarkeIrgendwo(byte[] bytes, String marke, String id) {
        assertFalse(OfficeTestHilfe.enthaelt(bytes, marke), id + " roh");
        assertFalse(OfficeTestHilfe.enthaelt(bytes, marke.substring(0, marke.indexOf('@'))), id + " roh, Anfang");
        for (Map.Entry<String, byte[]> teil : WordTestHilfe.teileMitJdk(bytes).entrySet()) {
            assertFalse(OfficeTestHilfe.enthaelt(teil.getValue(), marke), id + " entpackt " + teil.getKey());
        }
    }

    @Test
    void dieStellenlisteHatFuenfundzwanzigExcelStellen() {
        assertEquals(25, excel().size());
    }

    @Test
    void jedeExcelStelleIstErsetztEntferntOderDieMarkeStehtNirgends() throws Exception {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        int ersetzt = 0;
        int restfund = 0;
        int entfernt = 0;
        for (LeckStellen.Stelle s : excel()) {
            String marke = LeckStellen.marke(Integer.parseInt(s.id().substring(2)));
            byte[] bytes = s.bau().apply(marke);
            byte[] teil = WordTestHilfe.teileMitJdk(bytes).get(s.teil());
            assertTrue(teil != null, s.id() + ": der Teil ist da");
            String gesucht = s.ort().startsWith("GETEILT") ? marke.substring(0, 9) : marke;
            assertTrue(OfficeTestHilfe.enthaelt(teil, gesucht), s.id() + ": die Marke steht in der Eingabe");
            assertTrue(s.erwartung() != LeckStellen.Erwartung.ABGELEHNT, "Excel-Stellen werden nicht abgelehnt");
            GeladeneDatei d = laden(s.id(), bytes);
            Function<String, List<Finding>> je = d.einheitenweise(scanner);
            List<Finding> funde = je.apply(d.text());
            PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
            if (s.erwartung() == LeckStellen.Erwartung.RESTFUND) {
                DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                        () -> Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of()), s.id());
                assertEquals(Ablehnung.RESTFUND, e.grund(), s.id());
                assertTrue(e.zahl() >= 1, s.id());
                OfficeTestHilfe.ohneSpur(e, marke);
                restfund++;
                // der Anwender waehlt den Wert ab: dann wird gespeichert und die Zahl genannt. Der Wert ist der, den
                // der Scanner im Rest findet; in einer Druckzeile haengt ihm ein Formatcode an ("&L" vor der Marke)
                Set<String> werte = new java.util.HashSet<>();
                for (String rest : d.resttexte()) {
                    scanner.apply(rest).forEach(f -> werte.add(f.originalValue()));
                }
                assertTrue(werte.stream().anyMatch(w -> w.contains(marke)), s.id());
                Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, werte);
                assertTrue(a.stehenGeblieben() >= 1, s.id());
            } else {
                Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of());
                keineMarkeIrgendwo(a.bytes(), marke, s.id());
                assertEquals(r.text(), ExcelTestHilfe.text(a.bytes()), s.id());
                assertEquals(r.text(), ExcelTestHilfe.textUnabhaengig(a.bytes()), s.id() + " (unabhaengiger Leser)");
                if (s.erwartung() == LeckStellen.Erwartung.ERSETZT) {
                    assertTrue(funde.stream().anyMatch(f -> f.originalValue().contains(marke)), s.id()
                            + ": die Marke ist ein Fund");
                    ersetzt++;
                } else {
                    assertFalse(d.text().contains(marke), s.id() + ": Eigenschaften sind keine Einheit");
                    entfernt++;
                }
            }
        }
        assertEquals(25, ersetzt + restfund + entfernt);
        DateiTestHilfe.schreibeMessung("t6-lecktest-excel.txt", List.of("stellen=25 ersetzt=" + ersetzt + " m14="
                + restfund + " entfernt=" + entfernt));
    }
}
