package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.text.Textdatei;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Dekodieren und Kodieren der Textformate (datei-import-stufe1 T-2; AK-11 bis AK-14, D-6, G-8): die Zeichensatzmatrix
 * und die Ablehnungsfaelle des eingefrorenen Pruefstands ({@code Textdateien}) und alle Textdateien der Zufallsdateien.
 * Meldungen nennen nur Kennungen, nie Inhalt.
 */
class TextdateiTest {

    private static Ablehnung grund(byte[] bytes) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Textdatei.dekodieren(bytes));
        return e.grund();
    }

    private static Ablehnung kodierGrund(String text, Zeichensatz zs) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Textdatei.kodieren(text, zs));
        return e.grund();
    }

    @Test
    void dieMatrixWirdRichtigDekodiert_undKodierenKehrtSieByteGleichUm() throws DateiAbgelehnt {
        List<Textdateien.Fall> faelle = Textdateien.matrix();
        assertEquals(24, faelle.size());
        for (Textdateien.Fall f : faelle) {
            Textdatei.Inhalt inhalt = Textdatei.dekodieren(f.bytes());
            assertEquals(Zeichensatz.valueOf(f.zs().name()), inhalt.zeichensatz(), f.id());
            assertTrue(inhalt.text().equals(f.text()), "Text " + f.id());
            assertTrue(Arrays.equals(f.bytes(), Textdatei.kodieren(inhalt.text(), inhalt.zeichensatz())),
                    "Umkehrung " + f.id());
        }
    }

    @Test
    void umlauteEuroUndAnfuehrungszeichenKommenRichtigAn() throws DateiAbgelehnt {
        String erwartet = "Preis: 5 € für „Test“, Größe: groß";
        for (Textdateien.Zs zs : Textdateien.Zs.values()) {
            byte[] bytes = Textdateien.kodiere(erwartet, zs);
            assertTrue(Textdatei.dekodieren(bytes).text().equals(erwartet), zs.name());
        }
    }

    @Test
    void zeilenendenBleibenImTextErhalten() throws DateiAbgelehnt {
        String text = "a\r\nb\nc\rd\r\n\r\n\ne";
        assertTrue(Textdatei.dekodieren(text.getBytes(StandardCharsets.UTF_8)).text().equals(text));
        assertTrue(Textdatei.dekodieren(text.getBytes(StandardCharsets.ISO_8859_1)).text().equals(text));
    }

    @Test
    void dieKennungGehoertNichtZumText_einZweiteKennungSchon() throws DateiAbgelehnt {
        byte[] nurKennung = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        Textdatei.Inhalt leer = Textdatei.dekodieren(nurKennung);
        assertEquals(Zeichensatz.UTF8_MIT_KENNUNG, leer.zeichensatz());
        assertEquals(0, leer.text().length());
        byte[] doppelt = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a'};
        Textdatei.Inhalt zwei = Textdatei.dekodieren(doppelt);
        assertEquals(2, zwei.text().length());
        assertEquals('﻿', zwei.text().charAt(0));
        assertTrue(Arrays.equals(doppelt, Textdatei.kodieren(zwei.text(), zwei.zeichensatz())));
    }

    @Test
    void dieAblehnungsfaelleDesPruefstandsGebenGenauIhrenGrund() throws DateiAbgelehnt {
        int ohneDekodieren = 0;
        for (Textdateien.Fall f : Textdateien.ablehnungen()) {
            if (f.id().equals("nur-leerraum")) {
                // nur Leerraum ist erst in der Fassade M-3 (Plan 6.2 Schritt 7); das Dekodieren liefert den Text
                assertEquals(Zeichensatz.UTF8, Textdatei.dekodieren(f.bytes()).zeichensatz());
                ohneDekodieren++;
                continue;
            }
            Ablehnung erwartet = Ablehnung.values()[Integer.parseInt(f.erwartet().substring(2)) - 1];
            assertEquals(erwartet, grund(f.bytes()), f.id());
        }
        assertEquals(1, ohneDekodieren);
    }

    @Test
    void nurWindows1252GiltAlsWindows1252() throws DateiAbgelehnt {
        Textdateien.Fall f = Textdateien.nurWindows1252();
        Textdatei.Inhalt inhalt = Textdatei.dekodieren(f.bytes());
        assertEquals(Zeichensatz.WINDOWS_1252, inhalt.zeichensatz());
        assertTrue(inhalt.text().equals(f.text()));
    }

    @Test
    void jedesBelegteWindows1252ByteGehtHinUndZurueck_dieFuenfUnbelegtenWerdenAbgelehnt() throws DateiAbgelehnt {
        List<Integer> unbelegt = List.of(0x81, 0x8D, 0x8F, 0x90, 0x9D);
        // 0xE4 (a-Umlaut) vorne: Die Datei ist sicher kein gueltiges UTF-8 und bleibt Windows-1252
        for (int b = 0x20; b <= 0xFF; b++) {
            byte[] bytes = {(byte) 0xE4, (byte) b, ' '};
            if (b == 0x7F) {
                continue;
            }
            if (unbelegt.contains(b)) {
                assertEquals(Ablehnung.ZEICHENSATZ, grund(bytes), "Byte " + b);
                continue;
            }
            Textdatei.Inhalt inhalt = Textdatei.dekodieren(bytes);
            assertEquals(Zeichensatz.WINDOWS_1252, inhalt.zeichensatz(), "Byte " + b);
            assertTrue(Arrays.equals(bytes, Textdatei.kodieren(inhalt.text(), Zeichensatz.WINDOWS_1252)),
                    "Umkehrung Byte " + b);
        }
    }

    @Test
    void ungueltigesUtf8MitNurBelegtenBytesIstWindows1252_mitKennungIstEsEinFehler() throws DateiAbgelehnt {
        byte[] abgeschnitten = {'a', (byte) 0xE2, (byte) 0x82};
        assertEquals(Zeichensatz.WINDOWS_1252, Textdatei.dekodieren(abgeschnitten).zeichensatz());
        byte[] ueberlang = {'a', (byte) 0xC0, (byte) 0xAF};
        assertEquals(Zeichensatz.WINDOWS_1252, Textdatei.dekodieren(ueberlang).zeichensatz());
        byte[] ersatzhaelfte = {'a', (byte) 0xED, (byte) 0xA0, (byte) 0x80};
        assertEquals(Zeichensatz.WINDOWS_1252, Textdatei.dekodieren(ersatzhaelfte).zeichensatz());
        byte[] mitKennung = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a', (byte) 0xE2, (byte) 0x82};
        assertEquals(Ablehnung.ZEICHENSATZ, grund(mitKennung));
        // 0xE2 0x82 0x81 ist ein gueltiges UTF-8-Zeichen (tiefgestellte Eins); ein einzelnes 0x81 ist es nicht
        byte[] gueltig = {'a', (byte) 0xE2, (byte) 0x82, (byte) 0x81};
        assertEquals(Zeichensatz.UTF8, Textdatei.dekodieren(gueltig).zeichensatz());
        byte[] unbelegt = {'a', (byte) 0xE2, (byte) 0x82, (byte) 0x20, (byte) 0x81};
        assertEquals(Ablehnung.ZEICHENSATZ, grund(unbelegt));
    }

    @Test
    void utf16Utf32NulUndAnfangPdfOderZipSindKeineTextdatei() {
        assertEquals(Ablehnung.ZEICHENSATZ, grund(new byte[] {(byte) 0xFF, (byte) 0xFE, 'a', 0}));
        assertEquals(Ablehnung.ZEICHENSATZ, grund(new byte[] {(byte) 0xFE, (byte) 0xFF, 0, 'a'}));
        assertEquals(Ablehnung.ZEICHENSATZ, grund(new byte[] {0, 0, (byte) 0xFE, (byte) 0xFF, 0, 0, 0, 'a'}));
        assertEquals(Ablehnung.ZEICHENSATZ, grund(new byte[] {'a', 0}));
        assertEquals(Ablehnung.ZEICHENSATZ, grund(new byte[] {0}));
        assertEquals(Ablehnung.ZEICHENSATZ, grund("%PDF-1.4 Text".getBytes(StandardCharsets.US_ASCII)));
        assertEquals(Ablehnung.ZEICHENSATZ, grund(new byte[] {'P', 'K', 3, 4}));
        // ein PDF-Anfang mitten im Text und ein Anfang "PK" ohne die Folge 3, 4 sind Text
        assertTrue(Arrays.equals("x%PDF-".getBytes(StandardCharsets.US_ASCII), kodierenGleich("x%PDF-")));
        assertTrue(Arrays.equals("PK ok".getBytes(StandardCharsets.US_ASCII), kodierenGleich("PK ok")));
    }

    private static byte[] kodierenGleich(String text) {
        try {
            Textdatei.Inhalt inhalt = Textdatei.dekodieren(text.getBytes(StandardCharsets.US_ASCII));
            return Textdatei.kodieren(inhalt.text(), inhalt.zeichensatz());
        } catch (DateiAbgelehnt e) {
            throw new AssertionError("abgelehnt: " + e.grund());
        }
    }

    @Test
    void nullBytesDerLaengeNullSindM3() {
        assertEquals(Ablehnung.KEIN_TEXT, grund(new byte[0]));
    }

    @Test
    void kodierenWirftM18StattErsatzzeichen() {
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, kodierGrund("Preis ł", Zeichensatz.WINDOWS_1252));
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, kodierGrund("Smiley 😀", Zeichensatz.WINDOWS_1252));
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, kodierGrund("\u0081", Zeichensatz.WINDOWS_1252));
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, kodierGrund("einzeln \uD83D getrennt", Zeichensatz.UTF8));
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, kodierGrund("einzeln \uDE00", Zeichensatz.UTF8_MIT_KENNUNG));
    }

    @Test
    void kodierenStelltJedesZeichenDesZeichensatzesDar() throws DateiAbgelehnt {
        assertTrue(Arrays.equals("Smiley 😀".getBytes(StandardCharsets.UTF_8),
                Textdatei.kodieren("Smiley 😀", Zeichensatz.UTF8)));
        byte[] mit = Textdatei.kodieren("a", Zeichensatz.UTF8_MIT_KENNUNG);
        assertTrue(Arrays.equals(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a'}, mit));
        assertTrue(Arrays.equals(new byte[] {(byte) 0x80, (byte) 0xE4}, Textdatei.kodieren("€ä",
                Zeichensatz.WINDOWS_1252)));
        assertEquals(0, Textdatei.kodieren("", Zeichensatz.UTF8).length);
        assertEquals(3, Textdatei.kodieren("", Zeichensatz.UTF8_MIT_KENNUNG).length);
    }

    @Test
    void alleTextdateienDerZufallsdateienKommenByteGleichHinUndZurueck() throws DateiAbgelehnt {
        int geprueft = 0;
        for (Zufallsdateien.Datei d : Zufallsdateien.alle()) {
            if (d.format() == Zufallsdateien.PruefFormat.DOCX || d.format() == Zufallsdateien.PruefFormat.XLSX) {
                continue;
            }
            Textdatei.Inhalt inhalt = Textdatei.dekodieren(d.bytes());
            assertTrue(inhalt.text().equals(d.einheiten().get(0)), "Text " + d);
            assertTrue(Arrays.equals(d.bytes(), Textdatei.kodieren(inhalt.text(), inhalt.zeichensatz())),
                    "Umkehrung " + d);
            boolean nurAscii = true;
            for (byte b : d.bytes()) {
                nurAscii &= b >= 0;
            }
            // eine Windows-1252-Datei aus reinem ASCII ist gueltiges UTF-8 und gilt als UTF-8 (G-8)
            Zeichensatz erwartet = d.zeichensatz().equals("WINDOWS_1252") && nurAscii ? Zeichensatz.UTF8
                    : Zeichensatz.valueOf(d.zeichensatz());
            assertEquals(erwartet, inhalt.zeichensatz(), "Zeichensatz " + d);
            geprueft++;
        }
        assertEquals(400, geprueft);
    }

    @Test
    void inhaltUndAusnahmeNennenNieDenText() throws DateiAbgelehnt {
        Textdatei.Inhalt inhalt = Textdatei.dekodieren("lecktest-12@kv-beispiel.example".getBytes(
                StandardCharsets.UTF_8));
        assertFalse(inhalt.toString().contains("lecktest"));
        List<String> sichtbar = new ArrayList<>();
        byte[] mitMarke = ("lecktest-13@kv-beispiel.example\u0000").getBytes(StandardCharsets.UTF_8);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Textdatei.dekodieren(mitMarke));
        sichtbar.add(TextDateiHilfe.sichtbar(e));
        DateiAbgelehnt k = assertThrows(DateiAbgelehnt.class,
                () -> Textdatei.kodieren("lecktest-14@kv-beispiel.example ł", Zeichensatz.WINDOWS_1252));
        sichtbar.add(TextDateiHilfe.sichtbar(k));
        for (String s : sichtbar) {
            assertFalse(s.contains("lecktest"), "Marke in der Ausnahme");
            assertFalse(s.contains("kv-beispiel"), "Marke in der Ausnahme");
        }
    }
}
