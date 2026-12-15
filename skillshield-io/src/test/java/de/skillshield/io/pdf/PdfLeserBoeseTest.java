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
 * Tests des Lesers ueber {@link PdfDatei} (datei-import-pdf T-4 Teil a und b, N-1, N-2, N-17): jede Pruefdatei der
 * Stufe {@code LESER}, die der Leser entscheidet (Teil a: Seitenbaum, Teil b: Text-Durchgang), wird mit genau ihrem
 * Sollwert in ihrer Frist abgelehnt; die uebrigen Dateien der Stufe stehen namentlich als T-5 in der Liste (und der
 * Test verlangt, dass die Listen die Stufe vollstaendig aufteilen). Alle gueltigen Dateien (Zwillinge, gueltige
 * Grenzdateien, Korpus, Zufall, Referenz) werden ohne Ablehnung gelesen; die Dateien der Stufe {@code EINORDNUNG}
 * ebenso (ihre Ablehnung folgt in T-5). Boese Dateien laufen nur durch {@link PdfDatei}, nie roh durch die
 * Bibliothek. Der Pruefstand ist eingefroren und wird nicht veraendert.
 */
class PdfLeserBoeseTest {

    /** Fehler in Teil a: Seitenbaum, Selbstverweis, Seitenmass, Kreis ueber Type3 und Muster, Seitengrenze. */
    private static final List<String> TEIL_A = List.of("seitenbaum-fehlt", "seitenbaum-kreis", "seitenbaum-ring",
            "seitenbaum-tiefe-51", "selbstverweis", "selbstverweis-annots", "selbstverweis-extgstate",
            "selbstverweis-laenge", "schrift-muster-kreis", "seitenzahl-riesig", "seite-riesig", "seiten-201");

    /** Teil b (T-4b): der Text-Durchgang (Formular-Stapel und Tiefe, Stapelueberlauf im Inhalt, Zeichenbudget). */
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

    /**
     * T-4b (N-1, N-3, N-4, D-16, D-18): jede Datei der Stufe LESER, die der Text-Durchgang entscheidet, wird mit genau
     * ihrem Sollwert in ihrer Frist abgelehnt. {@code formular-kreis} lehnt schon der flache Gang ab (Selbstverweis im
     * Formular, N-2.3), {@code formular-gegenseitig} und {@code formular-tiefe-21} der Formular-Stapel,
     * {@code tiefe-inhalt} der Stapelueberlauf in der Bibliothek (M-7), {@code zeichen-1000001} das Zeichenbudget
     * (M-5).
     */
    @TestFactory
    Stream<DynamicTest> teilB_jedeDateiGenauMitIhremSollwertInIhrerFrist() {
        return TEIL_B.stream().map(name -> DynamicTest.dynamicTest(name, () -> {
            Boese b = PdfLeseHilfe.boese(name);
            assertEquals(Stufe.LESER, b.stufe(), name);
            assertFalse(b.gueltig(), name);
            assertTrue(b.erwartung().matches("M-\\d+"), "genau ein Sollwert: " + b.erwartung());
            sollwert(b.erwartung(), lauf(b.datei().get(), b.fristSekunden(), name), name);
        }));
    }

    /** Der Zwilling jeder Datei aus Teil b (die gueltige Grenzdatei) wird gelesen, nicht abgelehnt. */
    @TestFactory
    Stream<DynamicTest> teilB_dieZwillingeWerdenGelesen() {
        return TEIL_B.stream().filter(n -> !n.equals("formular-kreis") && !n.equals("formular-gegenseitig")
                && !n.equals("tiefe-inhalt")).map(name -> DynamicTest.dynamicTest(name, () -> {
                    Boese b = PdfLeseHilfe.boese(name);
                    assertTrue(b.zwilling() != null, name + " hat einen Zwilling");
                    geladen(b.zwilling().get(), b.fristSekunden(), "zwilling-" + name);
                }));
    }

    /**
     * Erweitert durch datei-import-pdf T-5 (N-1, Kap. 8.2 Schritt 7): XFA wird mit genau ihrem Sollwert M-13 und der
     * Teilart "Formulare (XFA)" abgelehnt, in ihrer Frist, nach dem Laden und vor dem Seitenbaum.
     */
    @TestFactory
    Stream<DynamicTest> t5_xfaWirdMitM13AbgelehntMitDerTeilartFormulareXfa() {
        return T5.stream().map(name -> DynamicTest.dynamicTest(name, () -> {
            Boese b = PdfLeseHilfe.boese(name);
            assertEquals(Stufe.LESER, b.stufe(), name);
            assertEquals("M-13", b.erwartung());
            DateiAbgelehnt e = lauf(b.datei().get(), b.fristSekunden(), name);
            sollwert(b.erwartung(), e, name);
            assertEquals(de.skillshield.io.Teilart.FORMULARE_XFA, e.teilart().orElseThrow(), name);
            assertDoesNotThrow(() -> PdfVorpruefung.pruefen(b.datei().get(), Frist.ab(60_000_000_000L)), name);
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
    Stream<DynamicTest> alleGueltigenDateien_werdenOhneAblehnungGelesen() {
        List<PdfLeseHilfe.Gueltig> liste = PdfLeseHilfe.gueltige();
        assertTrue(liste.size() >= 250, "Zwillinge, Grenzdateien, Korpus, Referenz, Zufall: " + liste.size());
        return liste.stream().map(g -> DynamicTest.dynamicTest(g.name(), () -> {
            PdfDatei.Ergebnis r = geladen(g.datei().get(), 30, g.name());
            assertTrue(r.seiten() >= 1, g.name() + ": jede gueltige Pruefdatei hat mindestens eine Seite");
        }));
    }

    /**
     * Erweitert durch datei-import-pdf T-5: Die Dateien der Stufe EINORDNUNG besteht der Leser (er liest sie ohne
     * Ablehnung), die Einordnung lehnt sie mit genau ihrem Sollwert ab (M-19, M-20, M-3).
     */
    @TestFactory
    Stream<DynamicTest> dieDateienDerStufeEinordnung_derLeserLiestSie_dieEinordnungLehntSieMitIhremSollwertAb() {
        List<Boese> liste = BoesePdfs.alle().stream().filter(b -> b.stufe() == Stufe.EINORDNUNG).toList();
        assertTrue(liste.size() >= 12, "Dateien der Stufe EINORDNUNG: " + liste.size());
        return liste.stream().map(b -> DynamicTest.dynamicTest(b.name(), () -> {
            byte[] datei = b.datei().get();
            PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(datei, Frist.ab(60_000_000_000L));
            PdfLeser.Inhalt inhalt = PdfLeser.lesen(datei, v, Frist.ab(60_000_000_000L));
            // keine-seite: der Seitenbaum liefert eine leere Liste (N-2.6), M-3 folgt in der Einordnung
            if (b.name().equals("keine-seite")) {
                assertEquals(0, inhalt.seiten().size());
            }
            sollwert(b.erwartung(), lauf(datei, b.fristSekunden(), b.name()), b.name());
        }));
    }

    @Test
    void gueltigeGrenzdateien_seiten200UndBaumTiefe50_unddieZahlDerSeiten() {
        assertEquals(200, geladen(PdfLeseHilfe.boese("seiten-200").datei().get(), 30, "seiten-200").seiten());
        assertEquals(1, geladen(PdfLeseHilfe.boese("seitenbaum-tiefe-50").datei().get(), 30, "tiefe-50").seiten());
    }
}
