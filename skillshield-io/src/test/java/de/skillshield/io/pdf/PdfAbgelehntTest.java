package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Teilart;
import de.skillshield.io.pdf.BoesePdfs.Boese;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

/**
 * Alle 121 Pruefdateien ueber die Fassade {@code Dateien.laden} (datei-import-pdf T-5, N-1, Kap. 8.2; AK-2, AK-18 bis
 * AK-25, AK-32 bis AK-34, AK-36): jede Datei ruft das Produkt als echte {@code .pdf} in einem Testordner auf und wird
 * mit genau ihrem Sollwert in ihrer Frist abgelehnt, die gueltigen Grenzdateien werden geladen. Die Meldung ist nur der
 * Aufzaehlungswert ohne Ursache; bei M-13 gibt es eine Teilart. Der Pruefstand ist eingefroren und wird nicht
 * veraendert; alle Daten sind erfunden.
 */
class PdfAbgelehntTest {

    @TempDir
    Path wurzel;

    @Test
    void esSindEinhunderteinundzwanzigDateien_mitEindeutigenNamen() {
        List<Boese> alle = BoesePdfs.alle();
        assertEquals(121, alle.size());
        Set<String> namen = new HashSet<>();
        alle.forEach(b -> assertTrue(namen.add(b.name()), "doppelter Name " + b.name()));
    }

    @TestFactory
    Stream<DynamicTest> jedeDateiWirdUeberDieFassadeMitGenauIhremSollwertInIhrerFristBehandelt() {
        return BoesePdfs.alle().stream().map(b -> DynamicTest.dynamicTest(b.name(), () -> {
            Path datei = PdfFassadeHilfe.schreibe(wurzel, "p-" + b.name() + ".pdf", b.datei().get());
            DateiAbgelehnt e = PdfFassadeHilfe.ablehnung(datei, b.fristSekunden());
            if (b.gueltig()) {
                assertNull(e, b.name() + " ist gueltig und wird geladen, nicht abgelehnt");
                GeladeneDatei d = PdfFassadeHilfe.laden(datei);
                assertTrue(d.bericht().pdf().isPresent(), b.name());
                assertTrue(d.bericht().pdf().get().seiten() >= 1, b.name());
                return;
            }
            sollwert(b.erwartung(), e, b.name());
            if (e.grund() == Ablehnung.NICHT_GEPRUEFT) {
                assertTrue(e.teilart().isPresent(), b.name() + ": M-13 nennt die Teilart");
            } else {
                assertFalse(e.teilart().isPresent(), b.name() + ": nur M-13 hat eine Teilart");
            }
        }));
    }

    /**
     * AK-37: Keine Ablehnung nennt Namen, Ordner, Pfad, Marken in Metadaten, Schriftnamen oder Seitentext, einen
     * Ausnahmetext, Text der Bibliothek oder eine Objektnummer; sichtbar sind nur Aufzaehlungswert, Teilart und Zahl.
     * Dateiname und Ordnername der Quelle tragen selbst eine Marke.
     */
    @TestFactory
    Stream<DynamicTest> ak37_keineAblehnungNenntMarkenPfadeOderUrsachen() {
        String marke = "lecktest-477@example.org";
        return BoesePdfs.alle().stream().filter(b -> !b.gueltig()).map(b -> DynamicTest.dynamicTest(b.name(), () -> {
            Path datei = PdfFassadeHilfe.schreibe(wurzel.resolve("ordner-" + marke), "q-" + b.name() + "-" + marke
                    + ".pdf", b.datei().get());
            DateiAbgelehnt e = PdfFassadeHilfe.ablehnung(datei, b.fristSekunden());
            assertNotNull(e, b.name());
            String sichtbar = PdfFassadeHilfe.sichtbar(e);
            assertFalse(sichtbar.contains("lecktest"), b.name() + ": Marke oder Name in der Ablehnung");
            assertFalse(sichtbar.contains(wurzel.getFileName().toString()), b.name() + ": Pfad");
            // Meldung, Textdarstellung und Ursache ohne die Stapelrahmen (die nennen Klassen, nie Text der Datei)
            String kurz = e.getMessage() + "|" + e + "|" + e.getCause() + "|" + e.getLocalizedMessage();
            assertFalse(kurz.contains("org.apache"), b.name() + ": Text der Bibliothek");
            assertEquals(e.grund().name(), e.toString().substring(e.toString().lastIndexOf(' ') + 1), b.name());
            assertNull(e.getCause(), b.name());
            assertEquals(e.grund().name(), e.getMessage(), b.name());
        }));
    }

    @Test
    void xfaIstM13MitDerTeilartFormulareXfa_dieExternenStroemeMitExterneVerweise() throws Exception {
        for (String name : List.of("xfa-formular", "extern-strom", "externer-filter")) {
            Boese b = PdfLeseHilfe.boese(name);
            Path datei = PdfFassadeHilfe.schreibe(wurzel, "x-" + name + ".pdf", b.datei().get());
            DateiAbgelehnt e = PdfFassadeHilfe.ablehnung(datei, b.fristSekunden());
            assertNotNull(e, name);
            assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund(), name);
            assertEquals(name.equals("xfa-formular") ? Teilart.FORMULARE_XFA : Teilart.EXTERNE_VERWEISE,
                    e.teilart().orElseThrow(), name);
        }
    }

    @Test
    void dieStufenDerPruefdateien_verteilenSichAufDieFuenfStufen() {
        long eins = BoesePdfs.alle().stream().filter(b -> b.stufe() == BoesePdfs.Stufe.LESESTELLE).count();
        assertEquals(2, eins, "null-byte und datei-10-mib-plus1 entscheidet schon die Lesestelle");
    }
}
