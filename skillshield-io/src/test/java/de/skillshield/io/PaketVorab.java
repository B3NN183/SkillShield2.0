package de.skillshield.io;

import de.skillshield.io.bild.BildPruefbilder;
import de.skillshield.io.bild.PaketVorabHilfe;
import de.skillshield.io.bild.ProzessModule;
import de.skillshield.io.bild.TesseractOrt;
import de.skillshield.io.bild.TesseractProbe;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * Zugang der Tests in app zur Vorab-Messung von installationspaket T-1 (nur Testcode). Die Klasse steht im Paket
 * {@code de.skillshield.io}, damit app weder das Paket der Bildverarbeitung noch JNA nennen muss (Waechter
 * {@code BildBibliothekWaechterTest}); sie reicht nur Pfade, Bytes, Namen und Zahlen weiter, nie einen erkannten Text.
 */
public final class PaketVorab {

    /** Ein Pruefbild (erfunden). */
    public record Bild(String name, byte[] bytes) { }

    private PaketVorab() { }

    /** Die Quelle der Texterkennung (die vorhandene Installation; nur gelesen). */
    public static Path quelle() {
        return TesseractOrt.ORDNER;
    }

    /** Ob die Quelle Programmbibliothek, beide Modelle und {@code jnidispatch.dll} enthaelt (nur Attribute). */
    public static boolean quelleVorhanden() {
        return TesseractOrt.vorhanden() && Files.isRegularFile(quelle().resolve("jnidispatch.dll"));
    }

    /** Legt {@code jnidispatch.dll} aus dem JNA-JAR in den Zielordner (unter target). */
    public static Path jnidispatchKopie(Path zielOrdner) throws IOException, URISyntaxException {
        return TesseractOrt.jnidispatchKopie(zielOrdner);
    }

    /** Die Pruefbilder der Guetemessung im Umfang des normalen Builds (siehe {@link PaketVorabHilfe#bilder()}). */
    public static List<Bild> bilder() {
        return PaketVorabHilfe.bilder().stream().map(PaketVorab::bild).toList();
    }

    /** Ein erfundenes Bild mit den Zeilen als Text, als PNG oder JPEG (installationspaket T-3, Proben mit Bild). */
    public static byte[] bildMitText(boolean jpeg, String... zeilen) {
        return PaketVorabHilfe.bildMitText(jpeg, zeilen);
    }

    private static Bild bild(BildPruefbilder.Bild b) {
        return new Bild(b.name(), b.bytes());
    }

    /** Die Texterkennung des Produkts an einem anderen Ort, mit der Pruefung des Produkts ohne Rechtepruefung. */
    public static Texterkennung texterkennungAm(Path ort) {
        return PaketVorabHilfe.texterkennungAm(ort);
    }

    /** Die Pfade aller Module (DLLs), die der laufende Prozess geladen hat. */
    public static List<String> modulPfade() {
        return ProzessModule.pfade();
    }

    /** Erkennt das Standardbild mit dem Modellordner in der Kodierung {@code utf8} oder {@code ansi}. */
    public static List<String> tief(Path ordner, String art) throws NoSuchAlgorithmException {
        Charset kodierung = "ansi".equals(art) ? Charset.forName(System.getProperty("native.encoding", "UTF-8"))
                : StandardCharsets.UTF_8;
        return TesseractProbe.erkennenInKodierung(ordner, kodierung);
    }
}
