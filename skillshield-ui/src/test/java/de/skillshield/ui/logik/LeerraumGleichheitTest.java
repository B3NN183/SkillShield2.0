package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-stufe1 T-3, Vorgabe 2 (und Vorgabe 3 für die Zeichengrenze): Die Regel "leer oder nur Leerraum" der
 * Oberfläche ({@link Leerraum#istLeer}) und die Regel der Dateien (M-3, privat in {@code Dateien}) liefern für
 * dieselben Zeichen dasselbe. {@code Dateien.nurLeerraum} ist nicht erreichbar; verglichen wird über
 * {@code Dateien.laden} an Dateien in {@code @TempDir}: Jede Datei besteht aus der Kennung (BOM) und einem Zeichen,
 * so dass der Text der Datei genau dieses Zeichen ist. M-3 muss genau dann kommen, wenn {@code Leerraum.istLeer}
 * gilt, sonst muss der Text unverändert geladen werden.
 */
class LeerraumGleichheitTest {

    private static final byte[] KENNUNG = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    @TempDir
    Path ordner;

    private String laden(String zeichen) throws IOException {
        byte[] text = zeichen.getBytes(StandardCharsets.UTF_8);
        byte[] bytes = new byte[KENNUNG.length + text.length];
        System.arraycopy(KENNUNG, 0, bytes, 0, KENNUNG.length);
        System.arraycopy(text, 0, bytes, KENNUNG.length, text.length);
        Path datei = Files.write(ordner.resolve("z.txt"), bytes);
        try {
            GeladeneDatei geladen = Dateien.laden(Dateiquelle.aus(datei.toString()));
            return geladen.text();
        } catch (DateiAbgelehnt e) {
            assertEquals(Ablehnung.KEIN_TEXT, e.grund(), "nur M-3 ist hier erlaubt");
            return null;
        }
    }

    private void vergleiche(String zeichen, String name) throws IOException {
        String geladen = laden(zeichen);
        boolean leerNachOberflaeche = Leerraum.istLeer(zeichen);
        if (leerNachOberflaeche) {
            assertEquals(null, geladen, name + ": Oberfläche sagt leer, die Datei wurde geladen");
        } else {
            assertEquals(zeichen, geladen, name + ": Oberfläche sagt Text, die Datei wurde abgelehnt");
        }
    }

    @Test
    void jedesZeichenBisU2FFFErgibtInBeidenRegelnDasselbe() throws IOException {
        List<String> abweichungen = new ArrayList<>();
        for (int cp = 1; cp <= 0x2FFF; cp++) {
            if (Character.isSurrogate((char) cp)) {
                continue;
            }
            String zeichen = new String(Character.toChars(cp));
            String geladen = laden(zeichen);
            if (Leerraum.istLeer(zeichen) != (geladen == null)) {
                abweichungen.add(String.format("U+%04X", cp));
            }
        }
        assertEquals(List.of(), abweichungen);
    }

    @Test
    void ausgewaehlteFormatzeichenUndErgaenzungsebenenErgebenDasselbe() throws IOException {
        int[] codepunkte = {0x3000, 0x3001, 0x1680, 0x180E, 0x200B, 0x200C, 0x2028, 0x2029, 0x202F, 0x205F, 0x2060,
                0xFEFF, 0xFFFD, 0x1F600, 0xE0020, 0x1D7FF};
        for (int cp : codepunkte) {
            vergleiche(new String(Character.toChars(cp)), String.format("U+%04X", cp));
        }
    }

    @Test
    void gemischteFolgenErgebenDasselbeWieBeiDemEingefuegtenText() throws IOException {
        for (String text : List.of("   ", " \t\r\n ", "\u00A0\u2003\u3000", " a ", "\n\n.\n", "\u200B", " \u200B ")) {
            vergleiche(text, text.replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t"));
        }
    }

    @Test
    void dieZeichengrenzeDerSitzungIstDieDerDateien() throws IOException {
        assertEquals(Sitzung.MAX_ZEICHEN, Dateien.MAX_ZEICHEN);
        String genau = "x".repeat(Dateien.MAX_ZEICHEN);
        assertEquals(genau, laden(genau), "genau an der Grenze wird die Datei geladen");
        assertTrue(genau.length() <= Sitzung.MAX_ZEICHEN, "und die Sitzung scannt sie");
        assertFalse((genau + "x").length() <= Sitzung.MAX_ZEICHEN, "eins darüber lehnen beide ab");
    }
}
