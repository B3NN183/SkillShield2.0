package de.skillshield.app.paket;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Sucht Werte als Rohbytes in Dateien (einsatzreife T-5, AK-29 (3), AK-31; nur Testcode): jeder Wert wird in UTF-8,
 * UTF-16 mit niedrigem Byte zuerst und UTF-16 mit hohem Byte zuerst gesucht. Das Ergebnis ist immer nur eine Zahl;
 * kein Rueckgabewert und keine Meldung nennt einen Wert oder eine Fundstelle. Die Klasse steht auch in der
 * {@code agent.jar} (der Agent prueft die Tresordatei).
 */
final class Klartextsuche {

    private static final List<Charset> KODIERUNGEN = List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE,
            StandardCharsets.UTF_16BE);

    private Klartextsuche() {
    }

    /** Die Zahl der Werte, die in den Daten vorkommen (je Wert einmal gezaehlt, gleich in welcher Kodierung). */
    static int treffer(byte[] daten, List<String> werte) {
        int zahl = 0;
        for (String wert : werte) {
            for (Charset kodierung : KODIERUNGEN) {
                if (enthaelt(daten, wert.getBytes(kodierung))) {
                    zahl++;
                    break;
                }
            }
        }
        return zahl;
    }

    /** Wie {@link #treffer(byte[], List)} fuer den Inhalt einer Datei. */
    static int treffer(Path datei, List<String> werte) throws IOException {
        return treffer(Files.readAllBytes(datei), werte);
    }

    /**
     * Die Zahl der Dateien unter dem Ordner (ohne Verweise zu folgen), in denen mindestens ein Wert vorkommt. Ein
     * fehlender Ordner zaehlt als leer.
     */
    static int dateienMitTreffern(Path ordner, List<String> werte) {
        return dateienMitTreffern(ordner, werte, Set.of());
    }

    /**
     * Wie {@link #dateienMitTreffern(Path, List)}, ohne die Dateien, die unmittelbar im Ordner liegen und deren Name in
     * {@code bekannteNamen} steht (die Dateien des Pakets und ihre Kopien: sie enthalten absichtlich erfundene
     * Namen; sie werden gesondert auf Byte-Gleichheit geprueft).
     */
    static int dateienMitTreffern(Path ordner, List<String> werte, Set<String> bekannteNamen) {
        if (!Files.exists(ordner, LinkOption.NOFOLLOW_LINKS)) {
            return 0;
        }
        List<Path> dateien = new ArrayList<>();
        try (Stream<Path> s = Files.walk(ordner)) {
            s.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .filter(p -> !(ordner.equals(p.getParent()) && bekannteNamen.contains(p.getFileName().toString())))
                    .forEach(dateien::add);
            int zahl = 0;
            for (Path datei : dateien) {
                if (treffer(datei, werte) > 0) {
                    zahl++;
                }
            }
            return zahl;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean enthaelt(byte[] daten, byte[] suche) {
        if (suche.length == 0) {
            return false;
        }
        for (int i = 0; i + suche.length <= daten.length; i++) {
            int k = 0;
            while (k < suche.length && daten[i + k] == suche[k]) {
                k++;
            }
            if (k == suche.length) {
                return true;
            }
        }
        return false;
    }
}
