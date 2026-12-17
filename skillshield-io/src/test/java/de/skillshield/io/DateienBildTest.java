package de.skillshield.io;

import static de.skillshield.io.TextDateiHilfe.schreibe;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.TextDateiHilfe.Lauf;
import de.skillshield.io.TextDateiHilfe.Zustand;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Fassade fuer {@code .png}, {@code .jpg} und {@code .jpeg} (datei-import-screenshots T-10; AK-1, AK-2, AK-3,
 * AK-5 io, AK-10, AK-35 (M-4), AK-42, AK-43, AK-48 io, AK-60 Teil, D-27, N-102 Nr. 3, N-105): Endungen,
 * Ablehnungsfaelle an echten Dateien in {@code @TempDir}, die Grenze von 10 MiB, der Bericht, die Abbildung der
 * Fehler der Texterkennung, die Ausgabe als {@code .txt} in UTF-8 ohne Kennung, das Ziel, die Rueckuebersetzung
 * (M-22) und das Ueberschreiben der gelesenen Bytes. Die Texterkennung ist immer {@link FesteTexterkennung}; die
 * Bilder baut der {@code BildBaukasten} aus Bytes, ohne das Bildpaket des JDK. Alle Daten sind erfunden.
 */
class DateienBildTest {

    private static final String MARKE = "bildmarke-5e21@example.org";
    private static final String TEXT = "Gemeldet von " + MARKE + " Umlaute \u00E4\u00F6\u00FC";
    private static final String ZWEITE_ZEILE = "Zweite Zeile";
    private static final int BREITE = 40;
    private static final int HOEHE = 30;
    private static final int JPEG_BREITE = 48;
    private static final int JPEG_HOEHE = 32;
    private static final int MEBI = 1024 * 1024;
    private static final int ZEHN = 10;
    private static final int ZEHN_WOERTER = 10;
    private static final int SECHS_UNSICHER = 6;
    private static final int MODELL_BEIDE = 3;
    private static final List<String> ENDUNGEN = List.of("png", "jpg", "jpeg");

    @TempDir
    Path wurzel;

    private static byte[] png() {
        return Png.grau(BREITE, HOEHE).bytes();
    }

    private static byte[] jpeg() {
        return Jpeg.baseline(JPEG_BREITE, JPEG_HOEHE, 1).bytes();
    }

    private static GeladeneDatei lade(Path datei, Texterkennung t) throws DateiAbgelehnt {
        return Dateien.laden(Dateiquelle.aus(datei.toString()), t);
    }

    /** Der Grund, aus dem das Laden mit dieser Erkennung abgelehnt wird; scheitert, wenn nichts abgelehnt wird. */
    private static DateiAbgelehnt abgelehnt(Path datei, Texterkennung t) {
        return assertThrows(DateiAbgelehnt.class, () -> lade(datei, t), "nicht abgelehnt");
    }

    private static String strengUtf8(byte[] bytes) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
    }

    private static boolean nurNullen(byte[] b) {
        for (byte x : b) {
            if (x != 0) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------ AK-1

    @Test
    void ak1_pngJpgUndJpegWerdenInJederSchreibweiseAngenommen_ohneDateizugriff() throws DateiAbgelehnt {
        for (String name : List.of("a.png", "a.PNG", "a.Png", "ordner.txt/a.pNg")) {
            assertEquals(Dateiformat.PNG, Dateiquelle.aus("Z:\\gibt-es-nicht\\" + name).format(), name);
        }
        for (String name : List.of("a.jpg", "a.JPG", "a.jpeg", "a.JPEG", "a.JpEg", "a.b.jPg")) {
            assertEquals(Dateiformat.JPEG, Dateiquelle.aus("Z:\\gibt-es-nicht\\" + name).format(), name);
        }
        assertEquals(Optional.of(Dateiformat.PNG), Dateiformat.ausDateiname("a.png"));
        assertEquals(Optional.of(Dateiformat.JPEG), Dateiformat.ausDateiname("a.jpeg"));
    }

    @Test
    void ak1_dieAnderenBildendungenUndDieSonderformenWerdenMitM1AbgelehntOhneDateizugriff() {
        for (String name : List.of("a.png.exe", "a.png.", "a.pngx", "a.jpg.exe", "a.jpe", "a.jfif", "a.gif",
                "a.bmp", "a.tif", "a.tiff", "a.webp", "a.heic", "a.heif", "a.svg", "a.ico", "a.apng", "a.jpeg.",
                "a.jpgx", "a.jpeg2000", "a.jp2", "a.pn g", "a.png ")) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateiquelle.aus("Z:\\gibt-es-nicht\\" + name),
                    name);
            assertEquals(Ablehnung.FORMAT, e.grund(), name);
        }
    }

    @Test
    void ak1_alleBisherAngenommenenEndungenBleibenAngenommen() throws DateiAbgelehnt {
        int alt = 0;
        for (Dateiformat f : Dateiformat.values()) {
            if (f.istBild()) {
                continue;
            }
            assertEquals(f, Dateiquelle.aus("Z:\\gibt-es-nicht\\a." + f.endung()).format(), f.name());
            alt++;
        }
        assertEquals(7, alt, "sechs Formate der Stufe 1 und PDF");
        for (String name : List.of("a.doc", "a.xls", "a.docm", "a.xlsm", "a.rtf", "a.zip", "a.exe")) {
            assertEquals(Optional.empty(), Dateiformat.ausDateiname(name), name);
        }
    }

    @Test
    void dasFormatBild_istKeinTextUndKeinOffice_hatDieAusgabeTxt_undJpegHatZweiEndungen() {
        for (Dateiformat f : List.of(Dateiformat.PNG, Dateiformat.JPEG)) {
            assertTrue(f.istBild(), f.name());
            assertFalse(f.istText() || f.istOffice(), f.name());
            assertEquals(Dateiformat.TXT, f.ausgabe(), f.name());
        }
        assertEquals("png", Dateiformat.PNG.endung());
        assertEquals("jpg", Dateiformat.JPEG.endung(), "die erste Endung; jpeg gilt auch");
        for (Dateiformat f : Dateiformat.values()) {
            assertEquals(f == Dateiformat.PNG || f == Dateiformat.JPEG, f.istBild(), f.name());
        }
    }

    // ------------------------------------------------------------------------------------------------ AK-2

    @Test
    void ak2_einKopfDerNichtZurEndungPasst_istM7_ohneDassDieErkennungGerufenWird() throws Exception {
        byte[] ohneKennung = png().clone();
        ohneKennung[0] = 0; // die PNG-Kennung beginnt mit 0x89
        byte[] einByte = new byte[png().length + 1];
        einByte[0] = ' ';
        System.arraycopy(png(), 0, einByte, 1, png().length);
        List<byte[]> inhalte = List.of("nur Text".getBytes(StandardCharsets.UTF_8),
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8), new byte[] {'P', 'K', 3, 4, 0, 0, 0, 0},
                "GIF89a".getBytes(StandardCharsets.US_ASCII), ohneKennung, einByte);
        FesteTexterkennung t = FesteTexterkennung.fest(TEXT);
        for (String endung : ENDUNGEN) {
            int i = 0;
            for (byte[] inhalt : inhalte) {
                Path datei = schreibe(wurzel, "k" + (i++) + "." + endung, inhalt);
                assertEquals(Ablehnung.UNGUELTIG, abgelehnt(datei, t).grund(), endung + " Fall " + i);
            }
        }
        // eine echte JPEG-Datei mit der Endung .png und umgekehrt
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(schreibe(wurzel, "a.png", jpeg()), t).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(schreibe(wurzel, "b.jpg", png()), t).grund());
        assertEquals(Ablehnung.UNGUELTIG, abgelehnt(schreibe(wurzel, "c.jpeg", png()), t).grund());
        assertEquals(0, t.aufrufe());
    }

    @Test
    void ak2_eineLeereDateiMitEinerBildendungIstM3_eineTxtMitBildinhaltBleibtM6() throws Exception {
        FesteTexterkennung t = FesteTexterkennung.fest(TEXT);
        for (String endung : ENDUNGEN) {
            assertEquals(Ablehnung.KEIN_TEXT, abgelehnt(schreibe(wurzel, "leer." + endung, new byte[0]), t).grund(),
                    endung);
        }
        assertEquals(Ablehnung.ZEICHENSATZ, abgelehnt(schreibe(wurzel, "bild.txt", png()), t).grund());
        assertEquals(0, t.aufrufe());
    }

    // ------------------------------------------------------------------------------------------------ AK-3

    @Test
    void ak3_ordnerUndFehlendeDateiMitBildendungSindM2_keineErkennungGerufen() throws Exception {
        FesteTexterkennung t = FesteTexterkennung.fest(TEXT);
        for (String endung : ENDUNGEN) {
            Files.createDirectory(wurzel.resolve("ordner." + endung));
            assertEquals(Ablehnung.NICHT_LESBAR, abgelehnt(wurzel.resolve("ordner." + endung), t).grund(), endung);
            assertEquals(Ablehnung.NICHT_LESBAR, abgelehnt(wurzel.resolve("fehlt." + endung), t).grund(), endung);
        }
        assertEquals(0, t.aufrufe());
    }

    @Test
    void ak3_einLinkAufEineBildateiIstM2() throws Exception {
        Path ziel = schreibe(wurzel, "echt.png", png());
        Path link = wurzel.resolve("link.png");
        try {
            Files.createSymbolicLink(link, ziel);
        } catch (java.io.IOException | UnsupportedOperationException | SecurityException e) {
            org.junit.jupiter.api.Assumptions.abort("Links sind auf diesem Rechner nicht anlegbar");
        }
        FesteTexterkennung t = FesteTexterkennung.fest(TEXT);
        assertEquals(Ablehnung.NICHT_LESBAR, abgelehnt(link, t).grund());
        assertEquals(0, t.aufrufe());
    }

    @Test
    void ak3_dieQuelleBleibtByteGleichUndIstSofortWiederGeschlossen_jpegUndPng() throws Exception {
        for (Path quelle : List.of(schreibe(wurzel, "q.png", png()), schreibe(wurzel, "q.jpg", jpeg()))) {
            Zustand vorher = TextDateiHilfe.zustand(quelle);
            GeladeneDatei d = lade(quelle, FesteTexterkennung.fest(TEXT));
            assertTrue(vorher.gleich(TextDateiHilfe.zustand(quelle)), "die Quelle ist unveraendert");
            Files.delete(quelle); // unter Windows nur moeglich, wenn die Datei geschlossen ist
            assertFalse(Files.exists(quelle));
            assertEquals(TEXT, d.text());
        }
    }

    // ------------------------------------------------------------------------------------------------ AK-10, AK-35

    @Test
    void ak10_genauZehnMibWerdenVerarbeitet_einByteMehrSindM4_ohneErkennung() throws Exception {
        assertEquals(ZEHN * MEBI, Dateien.MAX_BILDDATEI);
        Png p = Png.grau(BREITE, HOEHE);
        p.anhang = new byte[Dateien.MAX_BILDDATEI - p.bytes().length];
        byte[] genau = p.bytes();
        assertEquals(Dateien.MAX_BILDDATEI, genau.length);
        FesteTexterkennung t = FesteTexterkennung.fest(TEXT);
        GeladeneDatei d = lade(schreibe(wurzel, "genau.png", genau), t);
        assertEquals(TEXT, d.text(), "an der Grenze: verarbeitet");
        assertEquals(1, t.aufrufe());
        FesteTexterkennung zu = FesteTexterkennung.fest(TEXT);
        byte[] einsMehr = new byte[Dateien.MAX_BILDDATEI + 1];
        System.arraycopy(genau, 0, einsMehr, 0, genau.length);
        assertEquals(Ablehnung.ZU_GROSS, abgelehnt(schreibe(wurzel, "mehr.png", einsMehr), zu).grund());
        assertEquals(Ablehnung.ZU_GROSS, abgelehnt(schreibe(wurzel, "mehr.jpg", einsMehr), zu).grund());
        assertEquals(Ablehnung.ZU_GROSS, abgelehnt(schreibe(wurzel, "mehr.jpeg", einsMehr), zu).grund());
        assertEquals(0, zu.aufrufe(), "M-4, bevor die Erkennung gerufen wird");
    }

    @Test
    void ak10_genauZehnMibAlsJpegWerdenVerarbeitet() throws Exception {
        Jpeg j = Jpeg.baseline(JPEG_BREITE, JPEG_HOEHE, 1);
        j.anhaengen(new byte[Dateien.MAX_BILDDATEI - j.bytes().length]);
        assertEquals(Dateien.MAX_BILDDATEI, j.bytes().length);
        assertEquals(TEXT, lade(schreibe(wurzel, "genau.jpg", j.bytes()), FesteTexterkennung.fest(TEXT)).text());
    }

    // ------------------------------------------------------------------------------------------------ Bericht

    @Test
    void dieGeladeneDatei_haeltTextUndZahlen_eineEinheit_keinenZeichensatzDerQuelle() throws Exception {
        GeladeneDatei d = lade(schreibe(wurzel, "a.png", png()), FesteTexterkennung.fest(TEXT + "\n" + ZWEITE_ZEILE));
        assertEquals(Dateiformat.PNG, d.format());
        assertEquals(TEXT + "\n" + ZWEITE_ZEILE, d.text());
        assertEquals(1, d.einheitenzahl());
        assertEquals(Dateiformat.PNG, d.bericht().format());
        assertEquals(1, d.bericht().einheiten());
        assertEquals(Optional.empty(), d.bericht().zeichensatz());
        assertEquals(Optional.empty(), d.bericht().pdf());
        Dateibericht.Bild b = d.bericht().bild().orElseThrow();
        assertEquals(BREITE, b.breite());
        assertEquals(HOEHE, b.hoehe());
        assertEquals(2, b.zeilen());
        assertEquals(TEXT.split(" ").length + 2, b.woerter());
        assertEquals(0, b.unsichereWoerter());
        assertTrue(d.ersetzbar(0, 5));
        assertFalse(d.ersetzbar(5, 5));
        assertEquals(0, d.resttexte().size());
        // AK-5 io: nur Text und Zahlen; die Textdarstellungen nennen weder Text noch Namen
        for (var f : GeladeneDatei.class.getDeclaredFields()) {
            assertFalse(f.getType().isArray(), "keine Bytes und keine Pixel: " + f.getName());
        }
        assertFalse(d.toString().contains("Gemeldet") || d.toString().contains("bildmarke"), d.toString());
        assertFalse(d.bericht().toString().contains("bildmarke"));
    }

    @Test
    void einJpegWirdMitDemFormatJpegUndSeinenMassenGeladen_egalWelcheEndung() throws Exception {
        for (String endung : List.of("jpg", "jpeg", "JPG")) {
            GeladeneDatei d = lade(schreibe(wurzel, "a." + endung, jpeg()), FesteTexterkennung.fest(TEXT));
            assertEquals(Dateiformat.JPEG, d.format(), endung);
            assertEquals(Dateiformat.JPEG, d.bericht().format(), endung);
            assertEquals(JPEG_BREITE, d.bericht().bild().orElseThrow().breite(), endung);
            assertEquals(JPEG_HOEHE, d.bericht().bild().orElseThrow().hoehe(), endung);
        }
    }

    @Test
    void dieBildKonstantenVerweisenAufDieFassade_dieKantenSindInt_dieZahlDerPixelIstLong() throws Exception {
        assertEquals(20, Dateien.BILD_MIN_KANTE);
        assertEquals(10_000, Dateien.BILD_MAX_KANTE);
        assertEquals(25_000_000L, Dateien.BILD_MAX_PIXEL);
        assertEquals(int.class, Dateien.class.getField("BILD_MIN_KANTE").getType());
        assertEquals(int.class, Dateien.class.getField("BILD_MAX_KANTE").getType());
        assertEquals(long.class, Dateien.class.getField("BILD_MAX_PIXEL").getType());
    }

    // ------------------------------------------------------------------------------------------------ Fehlerabbildung

    @Test
    void jedeAblehnungDerTexterkennungUndDerVorpruefungKommtMitIhrerNummerAnDieFassade() throws Exception {
        Path bild = schreibe(wurzel, "a.png", png());
        Path klein = schreibe(wurzel, "klein.png", Png.grau(Dateien.BILD_MIN_KANTE - 1, HOEHE).bytes());
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, abgelehnt(bild, FesteTexterkennung.fehlt()).grund());
        DateiAbgelehnt modell = abgelehnt(bild, FesteTexterkennung.modellFehlt(MODELL_BEIDE));
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, modell.grund());
        assertEquals(MODELL_BEIDE, modell.zahl());
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, abgelehnt(bild, FesteTexterkennung.defekt()).grund());
        assertEquals(Ablehnung.ZU_AUFWENDIG, abgelehnt(bild, FesteTexterkennung.zuAufwendig()).grund());
        assertEquals(Ablehnung.KEIN_TEXT, abgelehnt(bild, FesteTexterkennung.leer()).grund());
        DateiAbgelehnt unsicher = abgelehnt(bild, FesteTexterkennung.mitAnteil(ZEHN_WOERTER, SECHS_UNSICHER));
        assertEquals(Ablehnung.NICHT_SICHER_LESBAR, unsicher.grund());
        assertEquals(SECHS_UNSICHER, unsicher.zahl());
        assertEquals(ZEHN_WOERTER, unsicher.gesamt());
        FesteTexterkennung keine = FesteTexterkennung.fest(TEXT);
        assertEquals(Ablehnung.BILDMASSE, abgelehnt(klein, keine).grund());
        assertEquals(0, keine.aufrufe(), "M-23, bevor die Erkennung gerufen wird");
    }

    @Test
    void ak41_keineAblehnungNenntMarkenAusNameOrdnerInhaltOderAusnahmetext() throws Exception {
        String kern = MARKE.replace("@", "_");
        Path ordner = Files.createDirectory(wurzel.resolve("ordner-" + kern));
        Texterkennung wirft = (g, b, h, f) -> {
            throw new IllegalStateException(MARKE);
        };
        List<DateiAbgelehnt> alle = new ArrayList<>();
        alle.add(abgelehnt(schreibe(ordner, "name-" + kern + ".png", png()), wirft));
        alle.add(abgelehnt(schreibe(ordner, "kaputt-" + kern + ".png", "Text".getBytes(StandardCharsets.UTF_8)),
                FesteTexterkennung.fest(MARKE)));
        alle.add(abgelehnt(ordner.resolve("fehlt-" + kern + ".jpg"), FesteTexterkennung.fest(MARKE)));
        alle.add(abgelehnt(schreibe(ordner, "leer-" + kern + ".jpeg", new byte[0]), FesteTexterkennung.fest(MARKE)));
        for (DateiAbgelehnt e : alle) {
            String sichtbar = TextDateiHilfe.sichtbar(e);
            assertFalse(sichtbar.contains("bildmarke"), sichtbar);
            assertFalse(sichtbar.contains(wurzel.getFileName().toString()), sichtbar);
            assertNull(e.getCause());
            assertEquals(e.grund().name(), e.getMessage());
        }
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, alle.get(0).grund(), "ein Fehler der Erkennung ist M-27");
    }

    @Test
    void ohneTexterkennungWirdNichtGeladen_dieErkennungIstPflicht() throws Exception {
        Path bild = schreibe(wurzel, "a.png", png());
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> Dateien.laden(Dateiquelle.aus(bild.toString()), null));
        assertEquals("t", e.getMessage());
    }

    @Test
    void eineTextdateiBrauchtDieErkennungNie_auchMitDerStandardform() throws Exception {
        FesteTexterkennung t = FesteTexterkennung.fest(TEXT);
        Path txt = schreibe(wurzel, "a.txt", "Hallo".getBytes(StandardCharsets.UTF_8));
        assertEquals("Hallo", lade(txt, t).text());
        assertEquals("Hallo", Dateien.laden(Dateiquelle.aus(txt.toString())).text());
        assertEquals(0, t.aufrufe());
    }

    // ------------------------------------------------------------------------------------------------ AK-42, AK-43

    @Test
    void ak42_dieAusgabeIstGenauBereich3AlsUtf8OhneKennungUndOhneWagenruecklauf() throws Exception {
        GeladeneDatei d = lade(schreibe(wurzel, "b.png", png()), FesteTexterkennung.fest(TEXT + "\n" + ZWEITE_ZEILE));
        Lauf l = TextDateiHilfe.pseudonymisiere(d);
        assertFalse(l.funde().isEmpty(), "die Marke ist ein Fund");
        Ausgabe a = TextDateiHilfe.ausgabe(d, l);
        String streng = strengUtf8(a.bytes());
        assertEquals(l.bereich3(), streng, "genau der Text aus Bereich 3, zeichengleich");
        assertFalse(streng.contains(MARKE));
        assertTrue(streng.contains(ZWEITE_ZEILE) && streng.contains("\n") && !streng.contains("\r"));
        assertTrue(a.bytes().length < 3 || !(a.bytes()[0] == (byte) 0xEF && a.bytes()[1] == (byte) 0xBB),
                "keine Kennung");
        assertEquals(l.funde().size(), a.ersetzt());
        assertEquals(0, a.stehenGeblieben());
    }

    @Test
    void ak42_ausgabeeinesJpegIstEbenfallsDerTextAusBereich3() throws Exception {
        GeladeneDatei d = lade(schreibe(wurzel, "b.jpg", jpeg()), FesteTexterkennung.fest(TEXT));
        Lauf l = TextDateiHilfe.pseudonymisiere(d);
        assertEquals(l.bereich3(), strengUtf8(TextDateiHilfe.ausgabe(d, l).bytes()));
    }

    @Test
    void ak43_dieEndungDesZielsIstTxt_fehltSieWirdSieAngehaengt_jedeAndereIstM16_auchPngJpgJpeg() throws Exception {
        Path quelle = schreibe(wurzel, "q.png", png());
        Dateiquelle q = Dateiquelle.aus(quelle.toString());
        for (Dateiformat f : List.of(Dateiformat.PNG, Dateiformat.JPEG)) {
            Ziel ziel = Dateien.zielPruefen(wurzel.resolve("ausgabe.txt").toString(), f, List.of(q));
            assertFalse(ziel.besteht());
            assertFalse(Dateien.zielPruefen(wurzel.resolve("ohne-endung").toString(), f, List.of(q)).besteht());
            for (String name : List.of("a.png", "a.jpg", "a.jpeg", "a.PNG", "a.pdf", "a.docx", "a.md", "a.txt.png",
                    ".txt", "a:b.txt", "con.txt", "a.txt.", "")) {
                DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                        () -> Dateien.zielPruefen(wurzel.toString() + "/" + name, f, List.of(q)), name);
                assertEquals(Ablehnung.ZIEL, e.grund(), f + " " + name);
            }
        }
        DateiAbgelehnt gleich = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.zielPruefen(quelle.toString(), Dateiformat.PNG, List.of(q)));
        assertEquals(Ablehnung.ZIEL, gleich.grund(), "das Ziel darf nicht die Quelle sein");
    }

    @Test
    void ak43_dieAusgabeWirdAlsTxtGeschriebenUndDieQuelleBleibtUnveraendert() throws Exception {
        Path quelle = schreibe(wurzel, "q.png", png());
        Zustand vorher = TextDateiHilfe.zustand(quelle);
        GeladeneDatei d = lade(quelle, FesteTexterkennung.fest(TEXT));
        Lauf l = TextDateiHilfe.pseudonymisiere(d);
        Ausgabe a = TextDateiHilfe.ausgabe(d, l);
        Ziel ziel = Dateien.zielPruefen(wurzel.resolve("pseudonymisiert").toString(), Dateiformat.PNG,
                List.of(Dateiquelle.aus(quelle.toString())));
        Dateien.schreiben(ziel, a.bytes(), false);
        assertArrayEquals(a.bytes(), Files.readAllBytes(wurzel.resolve("pseudonymisiert.txt")));
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(quelle)), "die Originaldatei ist unveraendert");
        assertEquals(List.of("pseudonymisiert.txt", "q.png"), TextDateiHilfe.namen(wurzel));
    }

    // ------------------------------------------------------------------------------------------------ AK-48 io

    @Test
    void ak48_einGeladenesBildWirdNichtZurueckuebersetzt_m22() throws Exception {
        for (Path bild : List.of(schreibe(wurzel, "a.png", png()), schreibe(wurzel, "a.jpg", jpeg()))) {
            GeladeneDatei d = lade(bild, FesteTexterkennung.fest(TEXT));
            Lauf l = TextDateiHilfe.pseudonymisiere(d);
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.zurueckuebersetzt(d, l.zuordnung()));
            assertEquals(Ablehnung.PDF_NICHT_ZURUECK, e.grund());
            assertEquals(22, e.grund().nummer());
            assertNull(e.getCause());
            assertEquals("PDF_NICHT_ZURUECK", e.getMessage());
            assertFalse(TextDateiHilfe.sichtbar(e).contains("bildmarke"));
        }
    }

    // ------------------------------------------------------------------------------------------------ N-102 Nr. 3

    @Test
    void dieGelesenenBytesWerdenNachDemLadenUeberschrieben_beiErgebnisAblehnungUndM21() throws Exception {
        byte[] gut = png();
        GeladeneDatei d = Dateien.bildAusBytes(Dateiformat.PNG, gut, FesteTexterkennung.fest(TEXT));
        assertEquals(TEXT, d.text());
        assertTrue(nurNullen(gut), "nach dem Ergebnis nur Nullen");
        byte[] kaputt = png();
        kaputt[kaputt.length - 1] ^= 1; // die Pruefsumme von IEND stimmt nicht mehr
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.bildAusBytes(Dateiformat.PNG, kaputt, FesteTexterkennung.fest(TEXT)));
        assertEquals(Ablehnung.UNGUELTIG, e.grund());
        assertTrue(nurNullen(kaputt), "nach der Ablehnung nur Nullen");
        byte[] langsam = jpeg();
        DateiAbgelehnt zeit = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.bildAusBytes(Dateiformat.JPEG, langsam, FesteTexterkennung.zuAufwendig()));
        assertEquals(Ablehnung.ZU_AUFWENDIG, zeit.grund());
        assertTrue(nurNullen(langsam), "nach M-21 nur Nullen");
        byte[] leer = new byte[0];
        DateiAbgelehnt keinText = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.bildAusBytes(Dateiformat.PNG, leer, FesteTexterkennung.fest(TEXT)));
        assertEquals(Ablehnung.KEIN_TEXT, keinText.grund(), "0 Byte: M-3");
    }

    @Test
    void einFehlerOhneAblehnungWirdEinFesterWert_dieBytesSindInJedemFallNullen() {
        byte[] oom = png();
        DateiAbgelehnt speicher = assertThrows(DateiAbgelehnt.class, () -> Dateien.bildAbgesichert(oom, b -> {
            throw new OutOfMemoryError();
        }));
        assertEquals(Ablehnung.ZU_AUFWENDIG, speicher.grund(), "Speichermangel: M-21");
        assertTrue(nurNullen(oom));
        byte[] laufzeit = png();
        DateiAbgelehnt programm = assertThrows(DateiAbgelehnt.class, () -> Dateien.bildAbgesichert(laufzeit, b -> {
            throw new IllegalStateException(MARKE);
        }));
        assertEquals(Ablehnung.UNGUELTIG, programm.grund(), "jeder andere Fehler: M-7");
        assertNull(programm.getCause());
        assertFalse(TextDateiHilfe.sichtbar(programm).contains("bildmarke"));
        assertTrue(nurNullen(laufzeit));
        byte[] stapel = png();
        DateiAbgelehnt tief = assertThrows(DateiAbgelehnt.class, () -> Dateien.bildAbgesichert(stapel, b -> {
            throw new StackOverflowError();
        }));
        assertEquals(Ablehnung.UNGUELTIG, tief.grund(), "auch ein Error ist M-7");
        assertTrue(nurNullen(stapel));
        byte[] weiter = png();
        DateiAbgelehnt eigene = new DateiAbgelehnt(Ablehnung.BILDMASSE);
        DateiAbgelehnt gleiche = assertThrows(DateiAbgelehnt.class, () -> Dateien.bildAbgesichert(weiter, b -> {
            throw eigene;
        }));
        assertSame(eigene, gleiche, "eine Ablehnung bleibt");
        assertTrue(nurNullen(weiter));
    }

    @Test
    void einFormatOhneBild_istEinProgrammfehlerUndEndetMitM7_dieBytesSindNullen() {
        for (Dateiformat f : List.of(Dateiformat.TXT, Dateiformat.PDF, Dateiformat.DOCX)) {
            byte[] b = png();
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> Dateien.bildAusBytes(f, b, FesteTexterkennung.fest(TEXT)), f.name());
            assertEquals(Ablehnung.UNGUELTIG, e.grund(), f.name());
            assertTrue(nurNullen(b), f.name());
        }
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> GeladeneDatei.bild(Dateiformat.CSV, TEXT, new Dateibericht.Bild(1, 1, 1, 1, 0, 0, 0, 0, 0)));
        assertEquals("kein Bildformat", e.getMessage());
        assertThrows(IllegalArgumentException.class,
                () -> GeladeneDatei.bild(null, TEXT, new Dateibericht.Bild(1, 1, 1, 1, 0, 0, 0, 0, 0)));
    }
}
