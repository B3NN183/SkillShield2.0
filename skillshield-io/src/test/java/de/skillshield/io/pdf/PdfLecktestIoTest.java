package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.pdf.PdfFassadeHilfe.Lauf;
import de.skillshield.io.pdf.PdfLeckStellen.Erwartung;
import de.skillshield.io.pdf.PdfLeckStellen.Stelle;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
 * Der Lecktest ueber alle 58 Stellen auf io-Ebene (datei-import-pdf T-5, AK-29, AK-37, AK-52, S-3; die Gesamtpruefung
 * mit Bericht-, Status- und Dialogtexten ueber die Sitzung folgt in T-7). Fuer jede Stelle steht die Marke
 * {@code lecktest-NN@example.org} nachweislich an genau ihrer Stelle der Eingabe (der Nachweis des Pruefstands), dann
 * wird die Datei als echte {@code .pdf} ueber {@code Dateien.laden} geladen: Ist die Marke Seitentext, steht sie im
 * Text, wird als Fund ersetzt und steht nirgends roh in der Ausgabe (Bytes in UTF-8, UTF-16, Latin-1, Text); sonst
 * steht sie
 * nirgends im Text, in der Ausgabe, im Bericht und in keiner Textdarstellung; eine abgelehnte Datei traegt die Marke
 * nicht in Meldung, Ursache oder Stapel. Stelle 57 ({@code /ActualText} im Inhalt) ist die bekannte Grenze G-84.
 */
class PdfLecktestIoTest {

    @TempDir
    Path wurzel;

    @Test
    void esGibtGenau58StellenOhneLuecke_undJedeMarkeStehtInDerEingabeAnIhrerStelle() {
        List<Stelle> alle = PdfLeckStellen.alle();
        assertEquals(58, alle.size());
        Set<Integer> nummern = new HashSet<>();
        for (Stelle s : alle) {
            assertTrue(nummern.add(s.nr()), "doppelte Nummer " + s.nr());
            assertTrue(s.nachweis().test(s.datei().get()), "Stelle " + s.nr() + ": Marke nicht an ihrer Stelle");
        }
        assertEquals(58, nummern.stream().mapToInt(Integer::intValue).max().orElse(0));
    }

    @TestFactory
    Stream<DynamicTest> jedeStelleLiefertAbgelehntOderDieMarkeSteht_nurWoSieSeitentextIst_alsErsetzterFund() {
        return PdfLeckStellen.alle().stream().map(s -> DynamicTest.dynamicTest(
                String.format("%02d %s", s.nr(), s.name()), () -> pruefe(s)));
    }

    private void pruefe(Stelle s) throws Exception {
        String marke = s.marke();
        byte[] bytes = s.datei().get();
        Path ordner = s.quellordner() != null ? wurzel.resolve("s" + s.nr()).resolve(s.quellordner())
                : wurzel.resolve("s" + s.nr());
        Path datei = PdfFassadeHilfe.schreibe(ordner, s.quellname() != null ? s.quellname() : "stelle.pdf", bytes);
        if (s.beilageName() != null) {
            PdfFassadeHilfe.schreibe(ordner, s.beilageName(), s.beilage());
        }
        GeladeneDatei d;
        try {
            d = PdfFassadeHilfe.laden(datei);
        } catch (DateiAbgelehnt e) {
            assertTrue(s.erwartung() == Erwartung.M7 || s.erwartung() == Erwartung.M8 || s.erwartung() == Erwartung.M13,
                    "Stelle " + s.nr() + " wurde abgelehnt, erwartet war: " + s.erwartung());
            assertEquals(switch (s.erwartung()) {
                case M7 -> Ablehnung.UNGUELTIG;
                case M8 -> Ablehnung.GESCHUETZT;
                default -> Ablehnung.NICHT_GEPRUEFT;
            }, e.grund(), "Stelle " + s.nr());
            ohneMarke(sichtbar(e), marke, s.nr(), "Ausnahme");
            ohneMarke(sichtbar(new DateiAbgelehnt(e.grund())), marke, s.nr(), "Ablehnung");
            return;
        }
        assertTrue(s.erwartung() == Erwartung.ERSETZT || s.erwartung() == Erwartung.NICHT_UEBERNOMMEN,
                "Stelle " + s.nr() + " wurde geladen, erwartet war: " + s.erwartung());
        // die Darstellungen der geladenen Datei nennen die Marke nie
        ohneMarke(d.toString(), marke, s.nr(), "toString");
        ohneMarke(d.bericht().toString(), marke, s.nr(), "Bericht");
        Lauf l = PdfFassadeHilfe.pseudonymisiere(d);
        Ausgabe a = PdfFassadeHilfe.ausgabe(d, l);
        if (s.erwartung() == Erwartung.ERSETZT) {
            assertTrue(d.text().contains(marke), "Stelle " + s.nr() + ": die Marke ist Seitentext");
            assertTrue(l.funde().stream().anyMatch(f -> f.originalValue().equals(marke)),
                    "Stelle " + s.nr() + ": die Marke ist ein Fund");
            assertFalse(l.bereich3().contains(marke), "Stelle " + s.nr() + ": ersetzt in Bereich 3");
        } else {
            assertFalse(d.text().contains(marke), "Stelle " + s.nr() + ": die Marke ist nicht im Text");
            assertFalse(l.bereich3().contains(marke), "Stelle " + s.nr());
        }
        assertFalse(PdfFassadeHilfe.enthaelt(a.bytes(), marke), "Stelle " + s.nr() + ": roh in der Ausgabe");
        // auch der Teil hinter "lecktest-" (ohne die Domain) steht nicht roh in der Ausgabe
        assertFalse(PdfFassadeHilfe.enthaelt(a.bytes(), marke.substring(0, marke.indexOf('@'))),
                "Stelle " + s.nr() + ": Marke ohne Domain roh in der Ausgabe");
    }

    private static void ohneMarke(String text, String marke, int nr, String wo) {
        assertFalse(text.contains(marke), "Stelle " + nr + ": Marke in " + wo);
        assertFalse(text.contains(marke.substring(0, marke.indexOf('@'))), "Stelle " + nr + ": Marke in " + wo);
    }

    private static String sichtbar(Throwable t) {
        StringWriter w = new StringWriter();
        t.printStackTrace(new PrintWriter(w));
        return t.getMessage() + "|" + t + "|" + t.getCause() + "|" + t.getLocalizedMessage() + "|" + w;
    }

    @Test
    void dieExterneDateiWirdNieGelesen_ihreMarkeStehtNirgends_undDieBeilageBleibtUnveraendert() throws Exception {
        Stelle s = PdfLeckStellen.alle().stream().filter(x -> x.nr() == 55).findFirst().orElseThrow();
        Path ordner = wurzel.resolve("extern");
        Path datei = PdfFassadeHilfe.schreibe(ordner, "extern.pdf", s.datei().get());
        Path beilage = PdfFassadeHilfe.schreibe(ordner, s.beilageName(), s.beilage());
        byte[] vorher = Files.readAllBytes(beilage);
        DateiAbgelehnt e = PdfFassadeHilfe.ablehnung(datei, 30);
        assertNotNull(e);
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(java.util.Arrays.hashCode(vorher), java.util.Arrays.hashCode(Files.readAllBytes(beilage)));
        assertFalse(sichtbar(e).contains(s.marke()));
    }

    @Test
    void stelle57_derErsatztextImInhaltStehtImText_derSichtbareTextFehltInDerAusgabe_G84() throws Exception {
        Stelle s = PdfLeckStellen.alle().stream().filter(x -> x.nr() == 57).findFirst().orElseThrow();
        GeladeneDatei d = PdfFassadeHilfe.laden(PdfFassadeHilfe.schreibe(wurzel, "s57.pdf", s.datei().get()));
        assertTrue(d.text().contains(s.marke()), "der Ersatztext ist Seitentext und wird geprueft");
        assertFalse(d.text().contains("Sichtbarer Text"), "der sichtbare Text fehlt (G-84)");
        Ausgabe a = PdfFassadeHilfe.ausgabe(d, PdfFassadeHilfe.pseudonymisiere(d));
        assertFalse(PdfFassadeHilfe.enthaelt(a.bytes(), s.marke()));
        assertFalse(PdfFassadeHilfe.enthaelt(a.bytes(), "Sichtbarer Text"));
    }

    @Test
    void dieLecktestsSchreibenNichtsAufDieStandardStroeme() {
        // keine Marke und kein Text auf Standardausgabe und Fehlerausgabe, auch nicht bei einer Ablehnung
        PrintStream aus = System.out;
        PrintStream fehler = System.err;
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        ByteArrayOutputStream f = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(a, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(f, true, StandardCharsets.UTF_8));
            for (Stelle s : PdfLeckStellen.alle()) {
                if (s.nr() % 6 == 0 || s.erwartung() != Erwartung.NICHT_UEBERNOMMEN) {
                    PdfFassadeHilfe.ablehnung(PdfFassadeHilfe.schreibe(wurzel.resolve("strom" + s.nr()), "x.pdf",
                            s.datei().get()), 30);
                }
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } finally {
            System.setOut(aus);
            System.setErr(fehler);
        }
        assertEquals(0, a.size(), "nichts auf der Standardausgabe");
        assertEquals(0, f.size(), "nichts auf der Fehlerausgabe");
    }
}
