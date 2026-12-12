package de.skillshield.io;

import static de.skillshield.io.TextDateiHilfe.ablehnung;
import static de.skillshield.io.TextDateiHilfe.lade;
import static de.skillshield.io.TextDateiHilfe.schreibe;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import de.skillshield.io.office.Grenzfaelle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die festen Grenzen der Textformate (datei-import-stufe1 T-2; AK-15, AK-23 im Textteil, D-5, OF-10, G-8, G-9, G-26):
 * je eine Datei genau an der Grenze und bei Grenze plus eins, mit den eingefrorenen Faellen des Pruefstands
 * ({@code Grenzfaelle.text()}). Die Pruefreihenfolge zeigt sich an den Faellen: 4 MiB sind noch erlaubt (dann M-5, weil
 * der Text laenger ist als 1.000.000 Zeichen), 4 MiB plus ein Byte ist M-4 und wird nie dekodiert. Nichts wird
 * abgeschnitten. Alle Dateien liegen in {@code @TempDir}.
 */
class DateiGrenzenTextTest {

    @TempDir
    Path wurzel;

    @Test
    void jederGrenzfallDesPruefstandsGibtGenauSeinErwartetesErgebnis() throws Exception {
        List<Grenzfaelle.Fall> faelle = Grenzfaelle.text();
        assertEquals(8, faelle.size());
        for (Grenzfaelle.Fall f : faelle) {
            Path datei = schreibe(wurzel, f.id() + ".txt", f.bytes());
            if (f.erwartet().equals("OK")) {
                GeladeneDatei d = lade(datei);
                assertEquals(f.soll().get("zeichen").intValue(), d.text().length(), "Zeichen " + f.id());
                assertEquals(1, d.einheitenzahl(), f.id());
            } else {
                Ablehnung erwartet = Ablehnung.values()[Integer.parseInt(f.erwartet().substring(2)) - 1];
                assertEquals(erwartet, ablehnung(datei), f.id());
            }
        }
    }

    @Test
    void anDerGrenzeVonEinerMillionZeichenWirdGeladen_nichtsWirdAbgeschnitten_G9() throws Exception {
        byte[] genau = new byte[Dateien.MAX_ZEICHEN];
        Arrays.fill(genau, (byte) 'a');
        GeladeneDatei d = lade(schreibe(wurzel, "genau.txt", genau));
        assertEquals(Dateien.MAX_ZEICHEN, d.text().length());
        byte[] eins = Arrays.copyOf(genau, Dateien.MAX_ZEICHEN + 1);
        eins[Dateien.MAX_ZEICHEN] = 'a';
        assertEquals(Ablehnung.ZU_LANG, ablehnung(schreibe(wurzel, "eins.txt", eins)));
    }

    @Test
    void dieZeichenGrenzeZaehltUtf16Einheiten_einErsatzpaarSindZwei() throws Exception {
        String paare = "😀".repeat(500_000);
        assertEquals(Dateien.MAX_ZEICHEN, lade(schreibe(wurzel, "paare.txt",
                paare.getBytes(StandardCharsets.UTF_8))).text().length());
        assertEquals(Ablehnung.ZU_LANG, ablehnung(schreibe(wurzel, "paare-plus.txt",
                (paare + "a").getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void dieByteGrenzeStehtVorDemDekodieren() throws Exception {
        byte[] genau = new byte[Dateien.MAX_TEXTDATEI];
        Arrays.fill(genau, (byte) 'a');
        // an der Grenze: besteht die Byteprufung und scheitert dann an der Zeichenzahl (M-5)
        assertEquals(Ablehnung.ZU_LANG, ablehnung(schreibe(wurzel, "genau.txt", genau)));
        // ein Byte darueber: M-4, auch wenn der Inhalt kein gueltiger Text ist (M-6 kaeme erst beim Dekodieren)
        byte[] eins = Arrays.copyOf(genau, Dateien.MAX_TEXTDATEI + 1);
        eins[10] = 0;
        assertEquals(Ablehnung.ZU_GROSS, ablehnung(schreibe(wurzel, "eins.txt", eins)));
    }

    @Test
    void dreiByteZeichenSindBeiEinerMillionZeichenDreiMillionenByte() throws Exception {
        String euro = "€".repeat(Dateien.MAX_ZEICHEN);
        byte[] bytes = euro.getBytes(StandardCharsets.UTF_8);
        assertEquals(3_000_000, bytes.length);
        GeladeneDatei d = lade(schreibe(wurzel, "euro.txt", bytes));
        assertEquals(Dateien.MAX_ZEICHEN, d.text().length());
        assertEquals(Zeichensatz.UTF8, d.bericht().zeichensatz().orElseThrow());
    }

    // ------------------------------------------------------------------ bekannte Grenzen von T-2

    @Test
    void bekannteGrenze_eineTextdateiNurMitWagenruecklaufBleibtEineEinheit_G26() throws Exception {
        // G-26: Das Eingabefeld zeigt eine solche Datei als eine Zeile (nur Anzeige, T-3); hier: der Text behaelt
        // jedes Zeichen, die Datei ist eine Einheit, Funde und Ausgabe haengen nicht an Zeilen.
        byte[] bytes = "eins\rzwei\rdrei".getBytes(StandardCharsets.UTF_8);
        GeladeneDatei d = lade(schreibe(wurzel, "cr.txt", bytes));
        assertEquals("eins\rzwei\rdrei", d.text());
        assertEquals(1, d.einheitenzahl());
    }

    @Test
    void bekannteGrenze_derZeichensatzHaengtAmInhalt_nichtAnDerEndung_G8() throws Exception {
        // G-8: Die Endung sagt nichts ueber den Zeichensatz; derselbe Inhalt ist unter jeder Textendung gleich
        byte[] bytes = {'G', 'r', (byte) 0xFC, 'n'};
        for (String endung : List.of("txt", "md", "log", "csv")) {
            GeladeneDatei d = lade(schreibe(wurzel, "g8." + endung, bytes));
            assertEquals(Zeichensatz.WINDOWS_1252, d.bericht().zeichensatz().orElseThrow(), endung);
        }
    }

    @Test
    void bekannteGrenze_eineWindows1252DateiMitAnfangYUmlautThornWirdAlsUtf16Abgelehnt_G28() throws Exception {
        // G-28 (neu in T-2): Die Bytes 0xFF 0xFE am Anfang sind die Kennung von UTF-16 (Plan 6.2 Schritt 4); eine
        // Windows-1252-Datei, die mit den Zeichen "y-Umlaut, Thorn" beginnt, wird deshalb abgelehnt (M-6).
        byte[] bytes = {(byte) 0xFF, (byte) 0xFE, ' ', 'a'};
        assertEquals(Ablehnung.ZEICHENSATZ, ablehnung(schreibe(wurzel, "ft.txt", bytes)));
    }

    @Test
    void bekannteGrenze_dieDateinamenWerdenNichtAufWerteGeprueft_G4() throws Exception {
        // G-4: Ein Name, der wie ein Wert aussieht, ist ein zulaessiger Name und wird als Anzeigename gefuehrt
        Path datei = schreibe(wurzel, "Erika Mustermann (Konto svc_abr_export).txt",
                "Inhalt".getBytes(StandardCharsets.UTF_8));
        Dateiquelle q = Dateiquelle.aus(datei.toString());
        assertEquals("Erika Mustermann (Konto svc_abr_export).txt", q.anzeigename());
        assertNotNull(Dateien.laden(q));
        assertFalse(Dateien.laden(q).toString().contains("Mustermann"));
    }

}
