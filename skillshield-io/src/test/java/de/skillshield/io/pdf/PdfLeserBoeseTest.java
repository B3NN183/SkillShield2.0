package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.pdf.BoesePdfs.Boese;
import de.skillshield.io.pdf.BoesePdfs.Stufe;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Tests des Lesers ueber {@link PdfDatei} (datei-import-pdf T-4 Teil a, N-1, N-2, N-17): jede Pruefdatei der Stufe
 * {@code LESER}, deren Fehler in Teil a liegt, wird mit genau ihrem Sollwert in ihrer Frist abgelehnt; die uebrigen
 * Dateien der Stufe stehen namentlich als Teil b oder T-5 in der Liste (und der Test verlangt, dass die Liste die Stufe
 * vollstaendig aufteilt). Alle gueltigen Dateien (Zwillinge, gueltige Grenzdateien, Korpus, Zufall, Referenz) werden
 * bis zum Ende von Teil a ohne Ablehnung geladen; die Dateien der Stufe {@code EINORDNUNG} ebenso (ihre Ablehnung
 * folgt in T-5). Boese Dateien laufen nur durch {@link PdfDatei}, nie roh durch die Bibliothek. Der Pruefstand ist
 * eingefroren und wird nicht veraendert.
 */
class PdfLeserBoeseTest {

    /** Fehler in Teil a: Seitenbaum, Selbstverweis, Seitenmass, Kreis ueber Type3 und Muster, Seitengrenze. */
    private static final List<String> TEIL_A = List.of("seitenbaum-fehlt", "seitenbaum-kreis", "seitenbaum-ring",
            "seitenbaum-tiefe-51", "selbstverweis", "selbstverweis-annots", "selbstverweis-extgstate",
            "selbstverweis-laenge", "schrift-muster-kreis", "seitenzahl-riesig", "seite-riesig", "seiten-201");

    /** Teil b: der Text-Durchgang (Formular-Stapel und Tiefe, Stapelueberlauf im Inhalt, Zeichenbudget). */
    private static final List<String> TEIL_B = List.of("formular-kreis", "formular-gegenseitig", "formular-tiefe-21",
            "tiefe-inhalt", "zeichen-1000001");

    /** T-5: der Schluessel {@code /XFA} im Formularwoerterbuch (Plan Kap. 14, T-5). */
    private static final List<String> T5 = List.of("xfa-formular");

    @Test
    void dieStufeLeserIstVollstaendigAufgeteilt() {
        List<String> alle = BoesePdfs.alle().stream().filter(b -> b.stufe() == Stufe.LESER).map(Boese::name).toList();
        List<String> aufgeteilt = new ArrayList<>(TEIL_A);
        aufgeteilt.addAll(TEIL_B);
        aufgeteilt.addAll(T5);
        assertEquals(Set.copyOf(alle), Set.copyOf(aufgeteilt), "jede Datei der Stufe LESER steht in genau einer Liste");
        assertEquals(alle.size(), aufgeteilt.size(), "keine Datei steht doppelt");
        assertEquals(18, alle.size());
    }

    @TestFactory
    Stream<DynamicTest> teilA_jedeDateiGenauMitIhremSollwertInIhrerFrist() {
        return TEIL_A.stream().map(name -> DynamicTest.dynamicTest(name, () -> {
            Boese b = PdfLeseHilfe.boese(name);
            assertEquals(Stufe.LESER, b.stufe(), name);
            assertFalse(b.gueltig(), name);
            DateiAbgelehnt e = lauf(b.datei().get(), b.fristSekunden(), name);
            sollwert(b.erwartung(), e, name);
        }));
    }

    /**
     * Bis auf {@code selbstverweis-laenge} (die Vorpruefung lehnt sie nach D-15.4 schon ab, N-1) besteht jede Datei
     * aus Teil a die Vorpruefung; die Ablehnung kommt also vom Leser.
     */
    @TestFactory
    Stream<DynamicTest> teilA_dieAblehnungKommtVomLeser_nichtVonDerVorpruefung() {
        return TEIL_A.stream().filter(n -> !n.equals("selbstverweis-laenge")).map(name -> DynamicTest.dynamicTest(
                name, () -> assertDoesNotThrow(() -> {
                    PdfVorpruefung.pruefen(PdfLeseHilfe.boese(name).datei().get(), Frist.ab(60_000_000_000L));
                }, name)));
    }

    @Test
    void selbstverweisLaenge_lehntSchonDieVorpruefungAb_mitDemSollwertDesPruefstands() {
        Boese b = PdfLeseHilfe.boese("selbstverweis-laenge");
        assertEquals("M-7", b.erwartung());
        DateiAbgelehnt e = org.junit.jupiter.api.Assertions.assertThrows(DateiAbgelehnt.class,
                () -> PdfVorpruefung.pruefen(b.datei().get(), Frist.ab(60_000_000_000L)));
        sollwert("M-7", e, b.name());
    }

    @TestFactory
    Stream<DynamicTest> teilB_undT5_sindHierNochNichtAbgelehnt_dieAblehnungFolgtSpaeter() {
        // Diese Dateien traegt ein Fehler, den Teil b (Text-Durchgang) oder T-5 (XFA) findet; Teil a laedt sie.
        return Stream.concat(TEIL_B.stream(), T5.stream()).map(name -> DynamicTest.dynamicTest(name, () -> {
            Boese b = PdfLeseHilfe.boese(name);
            assertEquals(Stufe.LESER, b.stufe(), name);
            // Der Sollwert bleibt der des Pruefstands; er wird in Teil b bzw. T-5 geprueft. Teil a liest weder
            // Inhaltsstroeme noch Formulare, also laedt er die Datei.
            assertTrue(b.erwartung().matches("M-\\d+"), "genau ein Sollwert: " + b.erwartung());
            DateiAbgelehnt e = lauf(b.datei().get(), b.fristSekunden(), name);
            if (name.equals("formular-kreis")) {
                // Das Formular verweist in seinen Ressourcen auf sich selbst: schon der flache Gang (N-2.3, G-81)
                // lehnt mit M-7 ab, dem Sollwert der Datei. Der Formular-Stapel (Teil b) bleibt die zweite Sicherung
                // fuer Kreise ueber mehrere Formulare (formular-gegenseitig).
                sollwert(b.erwartung(), e, name);
            } else {
                assertEquals(null, e, name);
            }
        }));
    }

    @TestFactory
    Stream<DynamicTest> dateienDerStufeVorpruefung_gehenAuchDurchDieFassadeMitIhremSollwert() {
        List<Boese> liste = BoesePdfs.alle().stream().filter(b -> b.stufe() == Stufe.VORPRUEFUNG).toList();
        assertEquals(68, liste.size());
        return liste.stream().map(b -> DynamicTest.dynamicTest(b.name(), () -> {
            DateiAbgelehnt e = lauf(b.datei().get(), b.fristSekunden(), b.name());
            sollwert(b.erwartung(), e, b.name());
        }));
    }

    @TestFactory
    Stream<DynamicTest> alleGueltigenDateien_ladenBisZumEndeVonTeilA_ohneAblehnung() {
        List<PdfLeseHilfe.Gueltig> liste = PdfLeseHilfe.gueltige();
        assertTrue(liste.size() >= 250, "Zwillinge, Grenzdateien, Korpus, Referenz, Zufall: " + liste.size());
        return liste.stream().map(g -> DynamicTest.dynamicTest(g.name(), () -> {
            PdfDatei.Ergebnis r = geladen(g.datei().get(), 30, g.name());
            assertTrue(r.seiten() >= 1, g.name() + ": jede gueltige Pruefdatei hat mindestens eine Seite");
        }));
    }

    @TestFactory
    Stream<DynamicTest> dieDateienDerStufeEinordnung_ladenInTeilA_ihreAblehnungFolgtInT5() {
        List<Boese> liste = BoesePdfs.alle().stream().filter(b -> b.stufe() == Stufe.EINORDNUNG).toList();
        assertTrue(liste.size() >= 12, "Dateien der Stufe EINORDNUNG: " + liste.size());
        return liste.stream().map(b -> DynamicTest.dynamicTest(b.name(), () -> {
            PdfDatei.Ergebnis r = geladen(b.datei().get(), b.fristSekunden(), b.name());
            // keine-seite: der Seitenbaum liefert eine leere Liste (N-2.6), M-3 folgt in der Einordnung
            if (b.name().equals("keine-seite")) {
                assertEquals(0, r.seiten());
            }
        }));
    }

    @Test
    void gueltigeGrenzdateien_seiten200UndBaumTiefe50_unddieZahlDerSeiten() {
        assertEquals(200, geladen(PdfLeseHilfe.boese("seiten-200").datei().get(), 30, "seiten-200").seiten());
        assertEquals(1, geladen(PdfLeseHilfe.boese("seitenbaum-tiefe-50").datei().get(), 30, "tiefe-50").seiten());
    }
}
