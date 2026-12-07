package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Wendet die Regeln des Testdaten-Waechters ({@link TestdatenWaechterTest#verstoesse}, unveraendert) auf das
 * Beispielprofil {@code docs/betrieb/beispiel-profil.txt} an (einsatzreife T-4, AK-13): keine Ziffernkette ab neun
 * Ziffern, keine E-Mail-Adresse ausserhalb reservierter Domains, keine IPv4-Adresse ausserhalb der
 * Dokumentationsnetze. Die Klasse liegt im Paket des Waechters, weil dessen Methode paketintern ist; der Waechter selbst
 * bleibt unveraendert. Die Datei im Paket ist byte-gleich zur Quelle ({@code PaketInhaltIT}). Dass die Namen erfunden
 * sind, bleibt eine Review-Pflicht (Grenze des Waechters).
 */
class BeispielprofilWaechterTest {

    private static final Path QUELLE = Path.of("..", "docs", "betrieb", "beispiel-profil.txt");

    @Test
    void beispielprofil_hatKeinenVerstossGegenDieWaechterregeln() throws IOException {
        assertTrue(Files.isRegularFile(QUELLE), "Beispielprofil fehlt");
        String text = new String(Files.readAllBytes(QUELLE), StandardCharsets.UTF_8);
        assertEquals(List.of(), TestdatenWaechterTest.verstoesse(QUELLE.getFileName().toString(), text));
    }

    @Test
    void selbsttest_dieRegelnSchlagenAmBeispielprofilMitFremdenDatenAn() {
        String at = "@";
        String text = "# Beispiel\nwort = ArvisPro\n# " + String.join(".", "10", "20", "30", "40") + " und max" + at
                + "firma-xyz.de\n";
        assertEquals(2, TestdatenWaechterTest.verstoesse("beispiel-profil.txt", text).size());
    }
}
