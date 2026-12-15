package de.skillshield.io;

import static de.skillshield.io.TextDateiHilfe.lade;
import static de.skillshield.io.TextDateiHilfe.schreibe;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.TextDateiHilfe.Lauf;
import de.skillshield.io.TextDateiHilfe.Zustand;
import de.skillshield.io.pdf.PdfBaukasten;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Fassade fuer {@code .pdf} (datei-import-pdf T-5; AK-1, AK-2, AK-3, AK-5, AK-38, AK-39, AK-43 io, D-22): Endung,
 * Ablehnungsfaelle an echten Dateien in {@code @TempDir}, der Bericht, die Ausgabe als {@code .txt} in UTF-8 ohne
 * Kennung, das Ziel, die Rueckuebersetzung (M-22) und das Ueberschreiben der gelesenen Bytes. Alle Pruef-PDFs baut
 * {@link PdfBaukasten} aus Bytes (ohne Bibliothek); alle Daten sind erfunden.
 */
class DateienPdfTest {

    private static final String MARKE = "pdfmarke-7d41@example.org";

    @TempDir
    Path wurzel;

    private static byte[] pdf(String zeile) {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, zeile);
        return k.bytes();
    }

    private Path pdfDatei(String name, String zeile) throws Exception {
        return schreibe(wurzel, name, pdf(zeile));
    }

    // ------------------------------------------------------------------------------------------------ AK-1

    @Test
    void ak1_pdfWirdInJederSchreibweiseAngenommen_dieAnderenNamenWerdenMitM1AbgelehntOhneDateizugriff() {
        for (String name : List.of("a.pdf", "a.PDF", "a.Pdf", "ordner.txt/a.pDf")) {
            assertEquals(Dateiformat.PDF, assertDoesNotThrowQuelle(name).format(), name);
        }
        for (String name : List.of("a.pdf.exe", "a.pdf.", "a.pdfx", "a.fdf", "a.xfdf", "a.ps", "a.eps", "a.ai",
                "a.xps", "a.oxps")) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateiquelle.aus("Z:\\gibt-es-nicht\\" + name),
                    name);
            assertEquals(Ablehnung.FORMAT, e.grund(), name);
        }
    }

    private static Dateiquelle assertDoesNotThrowQuelle(String name) {
        try {
            return Dateiquelle.aus(name);
        } catch (DateiAbgelehnt e) {
            throw new AssertionError(name + " wurde abgelehnt", null);
        }
    }

    // ------------------------------------------------------------------------------------------------ AK-3, AK-2

    @Test
    void ak3_ordnerFehlendeDateiUndZuGrosseDateiWerdenWieBeiTextAbgelehnt() throws Exception {
        Files.createDirectory(wurzel.resolve("ordner.pdf"));
        assertEquals(Ablehnung.NICHT_LESBAR, TextDateiHilfe.ablehnung(wurzel.resolve("ordner.pdf")));
        assertEquals(Ablehnung.NICHT_LESBAR, TextDateiHilfe.ablehnung(wurzel.resolve("fehlt.pdf")));
        Path gross = schreibe(wurzel, "gross.pdf", new byte[Dateien.MAX_PDFDATEI + 1]);
        assertEquals(Ablehnung.ZU_GROSS, TextDateiHilfe.ablehnung(gross), "10 MiB plus ein Byte: M-4 vor dem Lesen");
        Path leer = schreibe(wurzel, "leer.pdf", new byte[0]);
        assertEquals(Ablehnung.KEIN_TEXT, TextDateiHilfe.ablehnung(leer), "0 Byte: M-3");
        assertEquals(10_485_760, Dateien.MAX_PDFDATEI);
    }

    @Test
    void ak2_keinPdfKopfAnByte0IstM7_auchTextZipUndEinByteDavor() throws Exception {
        byte[] gut = pdf("Text");
        byte[] einByte = new byte[gut.length + 1];
        einByte[0] = ' ';
        System.arraycopy(gut, 0, einByte, 1, gut.length);
        byte[] version3 = gut.clone();
        version3[6] = '3'; // %PDF-1.4 wird %PDF-3.4
        int i = 0;
        for (byte[] inhalt : List.of("nur Text".getBytes(StandardCharsets.UTF_8),
                new byte[] {'P', 'K', 3, 4, 0, 0, 0, 0}, einByte, version3)) {
            Path datei = schreibe(wurzel, "k" + (i++) + ".pdf", inhalt);
            assertEquals(Ablehnung.UNGUELTIG, TextDateiHilfe.ablehnung(datei), "Fall " + i);
        }
        // eine .txt mit PDF-Inhalt bleibt M-6 (Stufe 1)
        assertEquals(Ablehnung.ZEICHENSATZ, TextDateiHilfe.ablehnung(schreibe(wurzel, "k.txt", gut)));
    }

    @Test
    void ak3_dieQuelleBleibtByteGleichUndIstSofortWiederGeschlossen() throws Exception {
        Path quelle = pdfDatei("quelle.pdf", "Hallo Welt");
        Zustand vorher = TextDateiHilfe.zustand(quelle);
        GeladeneDatei d = lade(quelle);
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(quelle)), "die Quelle ist unveraendert");
        Files.delete(quelle); // unter Windows nur moeglich, wenn die Datei geschlossen ist
        assertFalse(Files.exists(quelle));
        assertEquals("Hallo Welt", d.text());
    }

    // ------------------------------------------------------------------------------------------------ Bericht, AK-5

    @Test
    void dieGeladeneDatei_haeltTextUndZahlen_eineEinheit_keinenZeichensatzDerQuelle() throws Exception {
        GeladeneDatei d = lade(pdfDatei("a.pdf", "Hallo " + MARKE));
        assertEquals(Dateiformat.PDF, d.format());
        assertEquals("Hallo " + MARKE, d.text());
        assertEquals(1, d.einheitenzahl());
        assertEquals(Dateiformat.PDF, d.bericht().format());
        assertEquals(1, d.bericht().einheiten());
        assertEquals(Optional.empty(), d.bericht().zeichensatz());
        assertEquals(1, d.bericht().pdf().orElseThrow().seiten());
        assertEquals(d.text().length(), d.bericht().pdf().orElseThrow().zeichen());
        assertTrue(d.ersetzbar(0, 5));
        assertFalse(d.ersetzbar(5, 5));
        assertEquals(0, d.resttexte().size());
        // AK-5: nur Text und Zahlen, nichts anderes; die Textdarstellungen nennen weder Text noch Namen
        for (var f : GeladeneDatei.class.getDeclaredFields()) {
            assertTrue(f.getType() == String.class || f.getType() == Dateibericht.class || !f.getType().isArray(),
                    "keine Bytes: " + f.getName());
        }
        assertFalse(d.toString().contains("Hallo"));
        assertFalse(d.toString().contains("pdfmarke"));
        assertFalse(d.bericht().toString().contains("pdfmarke"));
    }

    @Test
    void dieGelesenenBytesWerdenNachDemLadenUeberschrieben_auchNachEinerAblehnung() throws Exception {
        byte[] bytes = pdf("Text " + MARKE);
        GeladeneDatei d = Dateien.pdfAusBytes(bytes);
        assertTrue(d.text().contains(MARKE));
        for (byte b : bytes) {
            assertEquals(0, b, "mit 0 ueberschrieben");
        }
        byte[] kaputt = pdf("Text").clone();
        kaputt[kaputt.length - 3] = 'x'; // das Ende %%EOF ist zerstoert
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.pdfAusBytes(kaputt));
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        for (byte b : kaputt) {
            assertEquals(0, b, "auch nach einer Ablehnung mit 0 ueberschrieben");
        }
        DateiAbgelehnt leer = assertThrows(DateiAbgelehnt.class, () -> Dateien.pdfAusBytes(new byte[0]));
        assertEquals(Ablehnung.KEIN_TEXT, leer.grund());
    }

    // ------------------------------------------------------------------------------------------------ AK-38, AK-39

    @Test
    void ak38_dieAusgabeIstGenauBereich3AlsUtf8OhneKennungUndOhneWagenruecklauf() throws Exception {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Gemeldet von " + MARKE + " Umlaute äöü").zeile(50, 684, 12, "Zweite Zeile");
        k.seite().zeile(50, 700, 12, "Dritte Seite");
        GeladeneDatei d = lade(schreibe(wurzel, "b.pdf", k.bytes()));
        Lauf l = TextDateiHilfe.pseudonymisiere(d);
        assertFalse(l.funde().isEmpty(), "die Marke ist ein Fund");
        Ausgabe a = TextDateiHilfe.ausgabe(d, l);
        String streng = strengUtf8(a.bytes());
        assertEquals(l.bereich3(), streng, "genau der Text aus Bereich 3, zeichengleich");
        assertFalse(streng.contains(MARKE));
        assertFalse(streng.contains("\r"));
        assertTrue(a.bytes().length < 3 || !(a.bytes()[0] == (byte) 0xEF && a.bytes()[1] == (byte) 0xBB),
                "keine Kennung");
        assertEquals(l.funde().size(), a.ersetzt());
        assertEquals(0, a.stehenGeblieben());
    }

    private static String strengUtf8(byte[] bytes) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
    }

    @Test
    void ak39_dieEndungDesZielsIstTxt_fehltSieWirdSieAngehaengt_jedeAndereIstM16_auchPdf() throws Exception {
        Path quelle = pdfDatei("q.pdf", "Text");
        Dateiquelle q = Dateiquelle.aus(quelle.toString());
        Ziel ziel = Dateien.zielPruefen(wurzel.resolve("ausgabe.txt").toString(), Dateiformat.PDF, List.of(q));
        assertFalse(ziel.besteht());
        assertFalse(Dateien.zielPruefen(wurzel.resolve("ohne-endung").toString(), Dateiformat.PDF, List.of(q))
                .besteht(), "die Endung wird angehaengt (das Schreiben folgt im naechsten Test)");
        for (String name : List.of("a.pdf", "a.docx", "a.md", "a.csv", "a.txt.pdf", ".txt", "a:b.txt", "con.txt",
                "a<b.txt", "a.txt.", "")) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> Dateien.zielPruefen(wurzel.toString() + "/" + name, Dateiformat.PDF, List.of(q)), name);
            assertEquals(Ablehnung.ZIEL, e.grund(), name);
        }
        // Stufe 1 bleibt: eine Textdatei hat als Ziel weiter ihre eigene Endung
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.zielPruefen(wurzel.resolve("a.txt").toString(), Dateiformat.MD, List.of()));
        assertEquals(Ablehnung.ZIEL, e.grund());
    }

    @Test
    void ak39_dieAusgabeWirdAlsTxtGeschriebenUndDieQuelleBleibtUnveraendert() throws Exception {
        Path quelle = pdfDatei("q.pdf", "Meldung " + MARKE);
        Zustand vorher = TextDateiHilfe.zustand(quelle);
        GeladeneDatei d = lade(quelle);
        Lauf l = TextDateiHilfe.pseudonymisiere(d);
        Ausgabe a = TextDateiHilfe.ausgabe(d, l);
        Ziel ziel = Dateien.zielPruefen(wurzel.resolve("pseudonymisiert").toString(), Dateiformat.PDF,
                List.of(Dateiquelle.aus(quelle.toString())));
        Dateien.schreiben(ziel, a.bytes(), false);
        Path ausgabe = wurzel.resolve("pseudonymisiert.txt");
        assertArrayEquals(a.bytes(), Files.readAllBytes(ausgabe));
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(quelle)), "die Originaldatei ist unveraendert");
        assertEquals(List.of("pseudonymisiert.txt", "q.pdf"), TextDateiHilfe.namen(wurzel));
        // das Ziel darf nicht die Quelle sein
        DateiAbgelehnt gleich = assertThrows(DateiAbgelehnt.class, () -> Dateien.zielPruefen(
                quelle.toString(), Dateiformat.PDF, List.of(Dateiquelle.aus(quelle.toString()))));
        assertEquals(Ablehnung.ZIEL, gleich.grund());
    }

    // ------------------------------------------------------------------------------------------------ AK-43, D-22

    @Test
    void ak43_eineGeladenePdfWirdNichtZurueckuebersetzt_m22() throws Exception {
        GeladeneDatei d = lade(pdfDatei("a.pdf", "Hallo " + MARKE));
        Lauf l = TextDateiHilfe.pseudonymisiere(d);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.zurueckuebersetzt(d, l.zuordnung()));
        assertEquals(Ablehnung.PDF_NICHT_ZURUECK, e.grund());
        assertEquals(22, e.grund().nummer());
        assertNull(e.getCause());
        assertEquals("PDF_NICHT_ZURUECK", e.getMessage());
        assertFalse(TextDateiHilfe.sichtbar(e).contains("pdfmarke"));
    }

    @Test
    void ak37_keineAblehnungNenntMarkenAusNameOrdnerOderInhalt() throws Exception {
        Path ordner = wurzel.resolve("ordner-" + MARKE.replace("@", "_"));
        Files.createDirectory(ordner);
        for (byte[] inhalt : List.of(new byte[0], "nur Text".getBytes(StandardCharsets.UTF_8), pdf("Text " + MARKE))) {
            Path datei = schreibe(ordner, "name-" + MARKE.replace("@", "_") + ".pdf",
                    inhalt.length > 20 ? zerstoert(inhalt) : inhalt);
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> lade(datei));
            String sichtbar = TextDateiHilfe.sichtbar(e);
            assertFalse(sichtbar.contains("pdfmarke"), sichtbar);
            assertFalse(sichtbar.contains(wurzel.getFileName().toString()), sichtbar);
            assertNull(e.getCause());
            assertEquals(e.grund().name(), e.getMessage());
        }
    }

    private static byte[] zerstoert(byte[] pdf) {
        byte[] b = pdf.clone();
        b[b.length - 4] = '#';
        return b;
    }
}
