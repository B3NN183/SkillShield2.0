package de.skillshield.app.paket;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Der Auftrag an den Probe-Agenten (einsatzreife T-5, nur Testcode): eine Properties-Datei (UTF-8) mit dem Szenario,
 * dem erwarteten Heim, dem echten Heim der Test-JVM, dem Pfad der Ergebnisdatei und, beim Start ueber das
 * Laufzeitbild, dem Ordner des Bildes. Die Datei enthaelt nur Pfade und den Namen des Szenarios, nie einen Wert aus
 * dem Ticket. Die Klasse steht auch in der {@code agent.jar}; sie nutzt nur das JDK.
 *
 * @param szenario das Szenario
 * @param heim     das erwartete {@code user.home} der zweiten JVM, genau in der Schreibweise des Starts
 * @param echt     das echte {@code user.home} der Test-JVM (die Sicherung bricht ab, wenn es das Heim ist)
 * @param ergebnis Pfad der Ergebnisdatei (ausserhalb des Probeordners)
 * @param bild     Ordner des Laufzeitbildes; {@code null} bei einem direkten Start
 */
record Auftrag(Szenario szenario, String heim, String echt, String ergebnis, String bild) {

    /** Schreibt den Auftrag (ersetzt eine vorhandene Datei). */
    void schreiben(Path datei) throws IOException {
        Properties p = new Properties();
        p.setProperty("szenario", szenario.name());
        p.setProperty("heim", heim);
        p.setProperty("echt", echt);
        p.setProperty("ergebnis", ergebnis);
        if (bild != null) {
            p.setProperty("bild", bild);
        }
        try (Writer schreiber = Files.newBufferedWriter(datei, StandardCharsets.UTF_8)) {
            p.store(schreiber, null);
        }
    }

    /**
     * Liest einen Auftrag.
     *
     * @throws IOException              wenn die Datei nicht lesbar ist
     * @throws IllegalArgumentException wenn ein Pflichtschluessel fehlt oder das Szenario unbekannt ist (die Meldung
     *                                  nennt nur den Schluessel)
     */
    static Auftrag lesen(Path datei) throws IOException {
        Properties p = new Properties();
        try (Reader leser = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
            p.load(leser);
        }
        String name = pflicht(p, "szenario");
        Szenario s;
        try {
            s = Szenario.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("szenario unbekannt");
        }
        return new Auftrag(s, pflicht(p, "heim"), pflicht(p, "echt"), pflicht(p, "ergebnis"), p.getProperty("bild"));
    }

    private static String pflicht(Properties p, String schluessel) {
        String wert = p.getProperty(schluessel);
        if (wert == null || wert.isBlank()) {
            throw new IllegalArgumentException(schluessel + " fehlt");
        }
        return wert;
    }

    /** Nur das Szenario, nie ein Pfad. */
    @Override
    public String toString() {
        return "Auftrag[" + szenario + "]";
    }
}
