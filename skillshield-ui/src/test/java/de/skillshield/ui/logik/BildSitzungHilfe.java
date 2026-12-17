package de.skillshield.ui.logik;

import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.Texterkennung;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Gemeinsame Hilfen der Tests mit Bildquellen (datei-import-screenshots T-11): eine Sitzung mit fester Texterkennung,
 * ein kleines gültiges PNG (vom Bildpaket des JDK geschrieben, ohne das Paket {@code io.bild} zu nennen, das
 * {@code BildBibliothekWaechterTest} für Testquellen von ui sperrt) und der synchrone Ablauf von Laden und Speichern.
 * Alle Dateien liegen in einem Testordner; alle Werte sind erfunden.
 */
public final class BildSitzungHilfe {

    /** Breite des kleinen Bildes (über der Untergrenze von M-23). */
    public static final int BREITE = 40;
    /** Höhe des kleinen Bildes. */
    public static final int HOEHE = 30;

    private BildSitzungHilfe() {
    }

    /** Eine Sitzung mit dem Standard-Scanner und der übergebenen Texterkennung. */
    static Sitzung sitzung(Texterkennung erkennung, DateiDialoge dialoge) {
        return sitzung(erkennung, dialoge, new TestZwischenablage());
    }

    /** Wie oben, mit der Zwischenablage, die der Test danach befragt. */
    static Sitzung sitzung(Texterkennung erkennung, DateiDialoge dialoge, TestZwischenablage ablage) {
        return new Sitzung(TextScanner.standard()::scan, ablage, dialoge, erkennung);
    }

    /** Die Bytes eines kleinen gültigen PNG-Bildes (Graustufen). */
    public static byte[] png() {
        return png(BREITE, HOEHE);
    }

    /** Die Bytes eines gültigen PNG-Bildes (Graustufen) mit den angegebenen Maßen. */
    public static byte[] png(int breite, int hoehe) {
        BufferedImage bild = new BufferedImage(breite, hoehe, BufferedImage.TYPE_BYTE_GRAY);
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(bild, "png", aus)) {
                throw new IllegalStateException("kein PNG-Schreiber");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return aus.toByteArray();
    }

    /** Schreibt das kleine PNG-Bild unter dem Namen in den Ordner. */
    static Path pngDatei(Path ordner, String name) throws IOException {
        return Files.write(ordner.resolve(name), png());
    }

    /** Lädt die Datei über den Dialog der Sitzung und führt den Auftrag synchron aus. */
    static void laden(Sitzung sitzung, DateiDialoge dialoge, Path datei) {
        dialoge.oeffnenPfade.add(datei.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
    }

    /** Speichert über den Dialog der Sitzung und führt den Auftrag synchron aus. */
    static void speichern(Sitzung sitzung, DateiDialoge dialoge, Path ziel) {
        dialoge.speichernPfade.add(ziel.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
    }
}
