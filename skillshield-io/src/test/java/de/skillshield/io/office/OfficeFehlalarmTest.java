package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Zufallsdateien.PruefFormat;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Fehlalarme der Restsuche an Office-Dateien ohne schuetzenswerten Wert (datei-import-stufe1 T-7; AK-71): 20
 * {@code .docx} und 20 {@code .xlsx} des eingefrorenen Korpus laufen ueber die Fassade mit echten Dateien. Erwartet:
 * 0 Funde in den Einheiten (ohne Profil, Profil A, Profil B), 0 Ablehnungen durch die Restsuche (auch mit dem
 * gemerkten Begriff), und eine Ausgabe, die ausser den entfernten Eigenschaften je Teil byte-gleich zum Original ist.
 * Nichts davon aendert Korpus oder Scanner. Alle Daten sind erfunden.
 */
class OfficeFehlalarmTest {

    @TempDir
    Path wurzel;

    @Test
    void vierzigDateienHabenNullFundeNullRestsuchAblehnungenUndEineAusgabeGleichBisAufDieEigenschaften()
            throws Exception {
        List<Function<String, List<Finding>>> scanner = List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-a.txt"), DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        Function<String, List<Finding>> arvis = DateiTestHilfe.mitArvisPro();
        int dateien = 0;
        int einheiten = 0;
        int resttexte = 0;
        int docx = 0;
        int xlsx = 0;
        for (OfficeFehlalarmKorpus.Datei k : OfficeFehlalarmKorpus.alle()) {
            PruefFormat f = k.docx() ? PruefFormat.DOCX : PruefFormat.XLSX;
            GeladeneDatei d = GesamtHilfe.laden(wurzel, k.id(), f, k.bytes());
            assertTrue(d.einheitenzahl() > 0, k.id());
            for (Function<String, List<Finding>> s : scanner) {
                assertEquals(0, d.einheitenweise(s).apply(d.text()).size(), k.id() + ": Funde in den Einheiten");
            }
            // die Restsuche ist mit jedem Scanner ohne Ablehnung; der gemerkte Begriff steht klein im Korpus
            PseudonymizationResult leer = new Pseudonymizer().pseudonymize(d.text(), List.of());
            Ausgabe a = null;
            List<Function<String, List<Finding>>> alle = new ArrayList<>(scanner);
            alle.add(arvis);
            for (Function<String, List<Finding>> s : alle) {
                a = Dateien.pseudonymisiert(d, leer.text(), List.of(), leer.mapping(), d.einheitenweise(s),
                        Set.of());
                assertEquals(0, a.stehenGeblieben(), k.id());
                assertEquals(0, a.ersetzt(), k.id());
            }
            // Ausgabe gleich bis auf die Eigenschaften
            Map<String, byte[]> vorher = WordTestHilfe.teileMitJdk(k.bytes());
            Map<String, byte[]> nachher = WordTestHilfe.teileMitJdk(a.bytes());
            assertEquals(List.copyOf(vorher.keySet()), List.copyOf(nachher.keySet()), k.id());
            for (String name : vorher.keySet()) {
                if (name.startsWith("docProps/")) {
                    assertTrue(nachher.get(name).length < 400, k.id() + " " + name);
                } else {
                    assertEquals(new String(vorher.get(name), StandardCharsets.ISO_8859_1),
                            new String(nachher.get(name), StandardCharsets.ISO_8859_1), k.id() + " " + name);
                }
            }
            dateien++;
            einheiten += d.einheitenzahl();
            resttexte += d.resttexte().size();
            docx += k.docx() ? 1 : 0;
            xlsx += k.docx() ? 0 : 1;
        }
        assertEquals(40, dateien);
        assertEquals(OfficeFehlalarmKorpus.JE_FORMAT, docx);
        assertEquals(OfficeFehlalarmKorpus.JE_FORMAT, xlsx);
        DateiTestHilfe.schreibeMessung("t7-fehlalarm-office.txt", List.of("dateien=" + dateien + " docx=" + docx
                + " xlsx=" + xlsx + " einheiten=" + einheiten + " resttexte=" + resttexte
                + " funde=0 restsuchAblehnungen=0"));
    }
}
