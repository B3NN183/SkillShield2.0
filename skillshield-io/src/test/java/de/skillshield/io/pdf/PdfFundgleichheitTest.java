package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Fundgleichheit PDF gegen eingefuegten Text (datei-import-pdf T-4b, AK-59 und AK-14): Fuer das Referenz-Ticket und
 * alle vorhandenen Positiv- und Negativkorpora des Kerns, je Satz auf einer eigenen Zeile einer Pruef-PDF (kein
 * Umbruch), sind die Funde je Satz (Typ, Lage relativ zum Satzanfang, Konfidenz, Quelle, Fundtext) identisch mit
 * denen des eingefuegten Satzes; das schliesst Fehlalarme ein (wo ein Satz beim Einfuegen 0 Funde liefert, liefert er
 * es auch aus der PDF). Die zweite Fassung jedes Korpus streut Ligaturen, geschuetzte Leerzeichen und weiche
 * Trennstriche ein (AK-14): die Bereinigung erzeugt keinen Fund und verliert keinen, der Satz kommt zeichengleich
 * zurueck. Die
 * Pruefdateien baut {@code PdfKorpusSaetze} aus erfundenen Korpussaetzen des Kerns; der Pruefstand bleibt unberuehrt.
 * Fehlschlaege nennen nur Zeilennummer und Laenge, nie einen Satz.
 */
class PdfFundgleichheitTest {

    private static final Function<String, List<Finding>> SCANNER = DateiTestHilfe.standard();

    /** Die Funde als Beschreibung (Typ, Lage, Konfidenz, Quelle) samt Fundtext, ohne den Fundtext zu nennen. */
    private static List<String> funde(String text) {
        List<String> l = new ArrayList<>();
        for (Finding f : SCANNER.apply(text)) {
            l.add(DateiTestHilfe.beschreibe(f) + "|" + f.originalValue());
        }
        return l;
    }

    private static List<String> zeilen(String text) {
        List<String> l = new ArrayList<>(List.of(text.split("\n", -1)));
        l.removeIf(String::isEmpty);
        return l;
    }

    /** Vergleicht je Satz Zeile und Funde; liefert die Zahl der verglichenen Saetze und der Saetze mit Funden. */
    private static int[] vergleiche(PdfKorpusSaetze.KorpusPdf k, byte[] datei, String kontext) {
        PdfDatei.Ergebnis r = geladen(datei, 60, kontext);
        List<String> zeilen = zeilen(r.text());
        assertEquals(k.saetze().size(), zeilen.size(), kontext + ": je Satz genau eine Zeile");
        int mitFunden = 0;
        for (int i = 0; i < zeilen.size(); i++) {
            String satz = k.saetze().get(i);
            String zeile = zeilen.get(i);
            if (!satz.equals(zeile)) {
                throw new AssertionError(kontext + ": Satz " + i + " kommt nicht zeichengleich zurueck (Laenge "
                        + zeile.length() + " statt " + satz.length() + ")");
            }
            List<String> soll = funde(satz);
            List<String> ist = funde(zeile);
            if (!soll.equals(ist)) {
                throw new AssertionError(kontext + ": die Funde von Satz " + i + " weichen ab (" + ist.size()
                        + " statt " + soll.size() + ")");
            }
            if (!soll.isEmpty()) {
                mitFunden++;
            }
        }
        return new int[] {zeilen.size(), mitFunden};
    }

    @TestFactory
    Stream<DynamicTest> ak59_jederKorpussatzLiefertAusDerPdfDieselbenFundeWieEingefuegt() {
        List<PdfKorpusSaetze.KorpusPdf> alle = PdfKorpusSaetze.standard();
        assertEquals(PdfKorpusSaetze.KORPORA.size(), alle.size());
        return alle.stream().map(k -> DynamicTest.dynamicTest(k.korpus(), () -> {
            int[] z = vergleiche(k, k.bytes(), "korpus " + k.korpus());
            assertTrue(z[0] >= 8, "es wurden Saetze verglichen: " + z[0]); // das Referenz-Ticket hat acht Zeilen
        }));
    }

    @TestFactory
    Stream<DynamicTest> ak14_ligaturenGeschuetzteLeerzeichenUndWeicheTrennstricheErzeugenWederFundNochFehlalarm() {
        List<PdfKorpusSaetze.KorpusPdf> alle = PdfKorpusSaetze.mitStoerzeichen();
        return alle.stream().map(k -> DynamicTest.dynamicTest(k.korpus(), () -> {
            int[] z = vergleiche(k, k.bytes(), "stoer " + k.korpus());
            assertTrue(z[0] >= 8, "es wurden Saetze verglichen: " + z[0]);
        }));
    }

    @Test
    void ak59_dieKorporaHabenZusammenMehrAlsFuenftausendSaetze_undFundtragendeSaetzeSindDabei() {
        int saetze = 0;
        int mitFunden = 0;
        for (PdfKorpusSaetze.KorpusPdf k : PdfKorpusSaetze.standard()) {
            saetze += k.saetze().size();
            for (String s : k.saetze()) {
                if (!funde(s).isEmpty()) {
                    mitFunden++;
                }
            }
        }
        assertTrue(saetze >= 5000, "Saetze: " + saetze);
        assertTrue(mitFunden >= 100, "Saetze mit Funden (Positivkorpora): " + mitFunden);
    }

    @Test
    void ak59_dasReferenzTicket_liefertAusJederFassungDieFundeDesEingefuegtenTextes() {
        String eingefuegt = String.join("\n", ReferenzTicketPdf.erwartetZeilen());
        List<String> soll = funde(eingefuegt);
        assertTrue(soll.size() >= 5, "das Referenz-Ticket enthaelt Funde: " + soll.size());
        PdfPruefLese.gleich(eingefuegt, geladen(ReferenzTicketPdf.fliesstext(), 30, "Fliesstext").text(), "Fliesstext");
        PdfPruefLese.gleich(soll, funde(geladen(ReferenzTicketPdf.fliesstext(), 30, "Fliesstext").text()), "Funde");
        PdfPruefLese.gleich(soll, funde(geladen(ReferenzTicketPdf.tabelle(), 30, "Tabelle").text()),
                "die Tabellenfassung (AK-10) liefert dieselben Funde");
    }

    @Test
    void ak59_dasReferenzTicketAlsEinzelneZeilen_istEinerDerKorpusSaetze() {
        PdfKorpusSaetze.KorpusPdf ticket = PdfKorpusSaetze.standard().stream()
                .filter(k -> k.korpus().endsWith("referenz-ticket.txt")).findFirst().orElseThrow();
        assertEquals(ReferenzTicketPdf.erwartetZeilen(), ticket.saetze());
    }
}
