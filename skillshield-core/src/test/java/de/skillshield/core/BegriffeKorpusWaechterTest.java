package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter fuer die Dateien unter {@code src/test/resources/de/skillshield/core/begriffe/} (Plan eigene-begriffe,
 * Kapitel 7.3, T-2; Anforderung AK-57). Die Datei {@code begriffe-negativkorpus.txt} liegt dort und nicht im Ordner
 * {@code profil/} (wie der Plan nennt): {@code ProfilKorpusWaechterTest} verlangt dort genau die drei Dateien der
 * Profil-Grundlage und bleibt unveraendert. Jede Datei hier muss strikt als UTF-8 ohne BOM lesbar sein, darf keine
 * E-Mail-Adresse mit nicht reservierter Endung, keine IPv4 ausserhalb der Dokumentationsnetze und keine Form nach
 * AK-50 der Geheimnis-Erkennung enthalten (die Regeln von {@link GeheimnisKorpusWaechterTest}), und der Ordner
 * enthaelt genau die erwartete Datei. Ziffernketten prueft der bestehende Waechter {@code TestdatenSynthetischTest},
 * der auch die Ressourcen liest. Meldungen nennen Datei, Zeile und Art, nie den Wert.
 */
class BegriffeKorpusWaechterTest {

    private static final Path KORPUS = Path.of("src", "test", "resources", "de", "skillshield", "core", "begriffe");

    private static List<Path> dateien() {
        assertTrue(Files.isDirectory(KORPUS), "Korpusverzeichnis fehlt");
        try (Stream<Path> s = Files.walk(KORPUS)) {
            return s.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void ordner_enthaeltGenauDenNegativkorpus() {
        List<String> namen = new ArrayList<>();
        for (Path p : dateien()) {
            namen.add(KORPUS.relativize(p).toString().replace('\\', '/'));
        }
        assertTrue(namen.equals(List.of("begriffe-negativkorpus.txt")), "Dateien im Ordner begriffe: " + namen);
    }

    @Test
    void dateien_sindUtf8OhneBomUndEnthaltenKeineEchtenFormen() {
        List<String> meldungen = new ArrayList<>();
        for (Path p : dateien()) {
            String name = KORPUS.relativize(p).toString().replace('\\', '/');
            byte[] bytes;
            try {
                bytes = Files.readAllBytes(p);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            String text = SynthetischeGeheimnisse.dekodiere(bytes, name);
            meldungen.addAll(GeheimnisKorpusWaechterTest.pruefeText(name, text));
            assertFalse(text.contains("\r"), "CR in " + name);
        }
        assertTrue(meldungen.isEmpty(), "Verstoesse im Korpus: " + meldungen);
    }

    @Test
    void gegenprobe_dieRegelnSchlagenAn() {
        // Die Beispiele werden zusammengesetzt, damit der Quelltext selbst keine Adresse und keine IP enthaelt.
        String echteMail = "a" + "@" + "b." + "de";
        String fremdeIp = "8." + "8." + "8." + "8";
        assertFalse(GeheimnisKorpusWaechterTest.pruefeText("x", "Mail an " + echteMail + " bitte.").isEmpty(),
                "E-Mail mit echter Endung");
        assertFalse(GeheimnisKorpusWaechterTest.pruefeText("x", "Host " + fremdeIp + " fehlt.").isEmpty(),
                "IPv4 ausserhalb der Dokumentationsnetze");
        assertTrue(GeheimnisKorpusWaechterTest.pruefeText("x", "Mail an a@example.org und 192.0.2.5.").isEmpty(),
                "reservierte Formen");
    }

    @Test
    void negativkorpus_hatKopfzeilenUndNurSaetzeOhneUnbekannteZeilen() {
        String text = BegriffePruefstand.ressource("begriffe-negativkorpus.txt");
        assertTrue(text.startsWith("# Negativkorpus des Features eigene-begriffe"), "Kopfzeile");
        assertTrue(text.endsWith("\n"), "Zeilenende am Ende");
        int kategorien = 0;
        for (String zeile : text.split("\n", -1)) {
            if (zeile.startsWith("# Kategorie: ")) {
                kategorien++;
            } else if (zeile.startsWith("#")) {
                assertTrue(kategorien == 0, "Kommentar nach der ersten Kategorie");
            }
            assertFalse(zeile.endsWith(" "), "Leerraum am Zeilenende");
        }
        assertTrue(kategorien == 6, "Zahl der Kategoriezeilen: " + kategorien);
    }
}
