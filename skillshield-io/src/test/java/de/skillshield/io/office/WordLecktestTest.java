package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import de.skillshield.io.Teilart;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Lecktest der Word-Stellen (datei-import-stufe1 T-5; AK-35 fuer Word, AK-28, AK-31, AK-34): fuer jede Word-Stelle der
 * eingefrorenen Stellenliste baut der Pruefstand eine Datei mit einer Marke an genau dieser Stelle; das Ergebnis des
 * Produkts ist "Datei abgelehnt" (mit Grund und Teilart), "an nicht ersetzbarer Stelle: M-14" oder "die Marke steht
 * nirgends in der Ausgabe" (roh und entpackt, UTF-8 und UTF-16). Ein Treffer im Pruefstand aendert das Produkt, nie die
 * Liste. Die Dateien laufen ueber die Fassade und echte Dateien in {@code @TempDir}. Alle Daten sind erfunden.
 */
class WordLecktestTest {

    @TempDir
    Path wurzel;

    private static List<LeckStellen.Stelle> woerter() {
        return LeckStellen.alle().stream().filter(s -> s.format() == LeckStellen.Format.DOCX).toList();
    }

    private GeladeneDatei laden(String id, byte[] bytes) throws Exception {
        Path datei = wurzel.resolve(id + ".docx");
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
    void dieStellenlisteHatAchtundzwanzigWordStellen() {
        assertEquals(28, woerter().size());
    }

    @Test
    void jedeWordStelleIstAbgelehntOderDieMarkeStehtNirgends() throws Exception {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        int ersetzt = 0;
        int abgelehnt = 0;
        int restfund = 0;
        int entfernt = 0;
        for (LeckStellen.Stelle s : woerter()) {
            String marke = LeckStellen.marke(Integer.parseInt(s.id().substring(2)));
            byte[] bytes = s.bau().apply(marke);
            assertTrue(OfficeTestHilfe.enthaelt(bytes, marke) || s.erwartung() == LeckStellen.Erwartung.ABGELEHNT
                    || OfficeTestHilfe.enthaelt(roh(bytes, s.teil()), marke),
                    s.id() + ": die Marke steht in der Eingabe");
            switch (s.erwartung()) {
                case ABGELEHNT -> {
                    DateiAbgelehnt e = org.junit.jupiter.api.Assertions.assertThrows(DateiAbgelehnt.class,
                            () -> laden(s.id(), bytes), s.id());
                    assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), s.id());
                    assertEquals(Teilart.valueOf(s.teilart()), e.teilart().orElseThrow(), s.id());
                    OfficeTestHilfe.ohneSpur(e, marke);
                    abgelehnt++;
                }
                case ERSETZT, ENTFERNT, RESTFUND -> {
                    GeladeneDatei d = laden(s.id(), bytes);
                    Function<String, List<Finding>> je = d.einheitenweise(scanner);
                    List<Finding> funde = je.apply(d.text());
                    PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
                    if (s.erwartung() == LeckStellen.Erwartung.RESTFUND) {
                        DateiAbgelehnt e = org.junit.jupiter.api.Assertions.assertThrows(DateiAbgelehnt.class,
                                () -> Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of()),
                                s.id());
                        assertEquals(Ablehnung.RESTFUND, e.grund(), s.id());
                        assertTrue(e.zahl() >= 1, s.id());
                        OfficeTestHilfe.ohneSpur(e, marke);
                        restfund++;
                        // der Anwender waehlt den Wert ab: dann wird gespeichert und die Zahl genannt
                        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of(marke));
                        assertTrue(a.stehenGeblieben() >= 1, s.id());
                    } else {
                        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), je, Set.of());
                        keineMarkeIrgendwo(a.bytes(), marke, s.id());
                        assertEquals(r.text(), WordTestHilfe.text(a.bytes()), s.id());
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
                default -> throw new AssertionError(s.id());
            }
        }
        assertEquals(28, ersetzt + abgelehnt + restfund + entfernt);
        DateiTestHilfe.schreibeMessung("t5-lecktest-word.txt", List.of("stellen=28 ersetzt=" + ersetzt
                + " abgelehnt=" + abgelehnt + " m14=" + restfund + " entfernt=" + entfernt));
    }

    /** Der Inhalt des genannten Teils (nur fuer die Vorbedingung: die Marke steht dort in der Eingabe). */
    private static byte[] roh(byte[] bytes, String teil) {
        byte[] daten = WordTestHilfe.teileMitJdk(bytes).get(teil);
        return daten == null ? new byte[0] : daten;
    }
}
