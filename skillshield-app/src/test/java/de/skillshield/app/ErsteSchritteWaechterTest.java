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
 * Wendet die Regeln des Testdaten-Waechters ({@link TestdatenWaechterTest#verstoesse}, unveraendert) auf die Anleitung
 * {@code docs/betrieb/erste-schritte.md} an (einsatzreife T-7, Plan Kap. 3): keine Ziffernkette ab neun Ziffern, keine
 * E-Mail-Adresse ausserhalb reservierter Domains, keine IPv4-Adresse ausserhalb der Dokumentationsnetze. Die Klasse
 * liegt im Paket des Waechters, weil dessen Methode paketintern ist; der Waechter selbst bleibt unveraendert. Dass die
 * Namen und Beispiele erfunden sind, bleibt eine Review-Pflicht (Grenze des Waechters); {@code ErsteSchritteTest}
 * prueft zusaetzlich, dass kein Pflichtwert aus AK-26 und keine Zeile des Referenz-Tickets darin steht.
 */
class ErsteSchritteWaechterTest {

    private static final Path QUELLE = Path.of("..", "docs", "betrieb", "erste-schritte.md");

    @Test
    void anleitung_hatKeinenVerstossGegenDieWaechterregeln() throws IOException {
        assertTrue(Files.isRegularFile(QUELLE), "die Anleitung fehlt");
        String text = new String(Files.readAllBytes(QUELLE), StandardCharsets.UTF_8);
        assertEquals(List.of(), TestdatenWaechterTest.verstoesse(QUELLE.getFileName().toString(), text));
    }

    @Test
    void selbsttest_dieRegelnSchlagenAnEinerAnleitungMitFremdenDatenAn() {
        String at = "@";
        String text = "# Beispiel\nServer " + String.join(".", "10", "20", "30", "40") + " und max" + at
                + "firma-xyz.de und " + String.join(" ", "0391", "123", "4567", "89") + "\n";
        assertEquals(3, TestdatenWaechterTest.verstoesse("erste-schritte.md", text).size());
        assertEquals(List.of(), TestdatenWaechterTest.verstoesse("erste-schritte.md",
                "Server 192.0.2.58 und 0345 4711 und max.mustermann" + at + "example.org\n"));
    }
}
