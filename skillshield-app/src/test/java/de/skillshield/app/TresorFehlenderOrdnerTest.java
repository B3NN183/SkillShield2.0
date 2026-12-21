package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.TresorAblage;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorZustand;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Nachmessung V-5 (bedienung-aufraeumen T-1, Schritt 0, auf dem unveraenderten Stand gruen): Fehlt der Ordner
 * {@code AppData\Local} im Benutzerordner (hier ein {@code @TempDir} ohne {@code AppData}), liefert das Einrichten des
 * Tresors {@code NICHT_GESPEICHERT} und legt nichts an. Der echte Benutzerordner wird nie beruehrt.
 */
class TresorFehlenderOrdnerTest {

    @TempDir
    Path heim;

    @Test
    void fehlendesAppDataLocal_einrichtenErgibtNichtGespeichert_undLegtNichtsAn() throws IOException {
        Path ordner = heim.resolve("AppData").resolve("Local").resolve("SkillShield");
        TresorAblage ablage = TresorAblage.imOrdner(ordner);
        Tresor tresor = Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen,
                TresorTestdaten.TEST_ITERATIONEN);
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand(), "vorher: kein Tresor");

        TresorErgebnis ergebnis = tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA());

        assertEquals(TresorErgebnis.NICHT_GESPEICHERT, ergebnis);
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand(), "nachher: weiter kein Tresor");
        try (Stream<Path> s = Files.list(heim)) {
            assertEquals(List.of(), s.toList(), "unter dem Benutzerordner entsteht weder Datei noch Ordner");
        }
        assertTrue(Files.notExists(ordner), "der Ordner der Ablage wurde nicht angelegt");
    }
}
