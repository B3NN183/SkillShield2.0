package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.app.BildEchtHilfe.Entscheidung;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Regeln der [T]-Tests mit echter Erkennung (datei-import-screenshots T-12b, N-136 Nr. 12, D-30): Fehlt die
 * Voraussetzung, wird übersprungen; mit {@code skillshield.texterkennung.pflicht=true} schlägt der Test fehl; ist sie
 * da, läuft er. Dazu die Hilfen, die die [T]-Tests benutzen (Bericht der Probe, PNG-Bild). Das ist ein Test der
 * Entscheidungsregel, nicht der Erkennung.
 */
class BildEchtVoraussetzungTest {

    private static final int PNG_KENNUNG_LAENGE = 8;

    @TempDir
    Path wurzel;

    @Test
    void fehlendeVoraussetzung_istUebersprungenOhnePflicht_undFehlschlagMitPflicht() {
        assertEquals(Entscheidung.UEBERSPRINGEN, BildEchtHilfe.entscheide(false, false));
        assertEquals(Entscheidung.FEHLSCHLAGEN, BildEchtHilfe.entscheide(false, true));
    }

    @Test
    void vorhandeneVoraussetzung_laeuftMitUndOhnePflicht() {
        assertEquals(Entscheidung.LAUFEN, BildEchtHilfe.entscheide(true, false));
        assertEquals(Entscheidung.LAUFEN, BildEchtHilfe.entscheide(true, true));
    }

    @Test
    void berichtDerProbe_wirdMitMehrfachenSchluesselnGelesen() throws IOException {
        Path bericht = Files.writeString(wurzel.resolve("bericht.txt"), "a=1\nmodule=x\nmodule=y\nohne\n",
                StandardCharsets.UTF_8);

        Map<String, List<String>> w = BildEchtHilfe.werteListen(bericht);

        assertEquals(List.of("x", "y"), w.get("module"));
        assertEquals("1", BildEchtHilfe.wert(w, "a"));
        assertEquals(2, w.size(), "eine Zeile ohne Gleichheitszeichen zaehlt nicht");
    }

    @Test
    void probebild_istEinPngMitDerKennungUndMehrAlsNullBytes() throws IOException {
        byte[] png = BildEchtHilfe.probebild();

        assertTrue(png.length > PNG_KENNUNG_LAENGE);
        assertEquals("PNG", new String(png, 1, 3, StandardCharsets.ISO_8859_1));
    }
}
