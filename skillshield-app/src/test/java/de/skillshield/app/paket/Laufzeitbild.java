package de.skillshield.app.paket;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.spi.ToolProvider;
import java.util.stream.Stream;

/**
 * Baut mit dem JDK-Werkzeug {@code jlink} ein kleines Java-Laufzeitbild fuer Proben (einsatzreife T-1, nur
 * Testcode; Plan 1.3 Punkt 3). Das Bild bekommt feste Startoptionen ({@code --add-options}); die JVM liest sie aus
 * dem Bild selbst, das Leeren der Optionsvariablen in {@code SkillShield.cmd} beruehrt sie nicht. Es wird nur unter
 * {@code target/hauptprobe} gebaut und nie ausgeliefert.
 */
final class Laufzeitbild {

    /**
     * Module des Probebildes: die Module der Laufzeit des Pakets ({@link PaketBauSchritt#LAUFZEIT_MODULE}; Begruendung
     * dort) plus {@code java.instrument} (noetig fuer {@code -javaagent}, der Probe-Agent). Das Probebild ist damit
     * gleich dem Produktbild plus dem Agenten (installationspaket T-2; vorher: java.base, java.desktop,
     * java.instrument, java.logging). {@code StartketteIT} prueft, dass {@code jdeps} nichts ausserhalb dieser Liste
     * verlangt.
     */
    static final List<String> MODULE = Stream.concat(PaketBauSchritt.LAUFZEIT_MODULE.stream(),
            Stream.of("java.instrument")).toList();

    private Laufzeitbild() {
    }

    /** Ob dieses JDK {@code jlink} und die Modulpakete ({@code jmods}) hat; sonst gibt es kein Bild. */
    static boolean moeglich() {
        return ToolProvider.findFirst("jlink").isPresent() && Files.isDirectory(jmods());
    }

    private static Path jmods() {
        return Path.of(System.getProperty("java.home"), "jmods");
    }

    /**
     * Baut das Bild.
     *
     * @param ziel     Ordner des Bildes; darf noch nicht bestehen
     * @param module   die Module des Bildes
     * @param optionen die festen Startoptionen, durch Leerzeichen getrennt, ohne Leerzeichen in den Werten
     *                 (Pfade mit Schraegstrich); sie stehen im Bild vor allen Optionen des Aufrufers
     * @return {@code ziel}
     * @throws IllegalStateException wenn {@code jlink} fehlt, das Ziel besteht oder {@code jlink} scheitert (die
     *                               Meldung nennt den Rueckgabewert und die Ausgabe von {@code jlink})
     */
    static Path bauen(Path ziel, List<String> module, String optionen) throws IOException {
        if (!moeglich()) {
            throw new IllegalStateException("jlink oder jmods fehlen");
        }
        if (Files.exists(ziel)) {
            throw new IllegalStateException("Ziel des Bildes besteht schon");
        }
        List<String> argumente = new ArrayList<>(List.of("--module-path", jmods().toString(), "--add-modules",
                String.join(",", module), "--output", ziel.toString(), "--no-header-files", "--no-man-pages",
                "--strip-debug", "--add-options=" + optionen));
        jlink(argumente);
        return ziel;
    }

    /**
     * Ruft {@code jlink} mit diesen Argumenten auf (installationspaket T-2: gemeinsam fuer das Probebild und die
     * Laufzeit des Pakets).
     *
     * @throws IllegalStateException wenn {@code jlink} scheitert (die Meldung nennt Rueckgabewert und Ausgabe)
     */
    static void jlink(List<String> argumente) {
        StringWriter ausgabe = new StringWriter();
        try (PrintWriter schreiber = new PrintWriter(ausgabe)) {
            int code = ToolProvider.findFirst("jlink").orElseThrow().run(schreiber, schreiber,
                    argumente.toArray(new String[0]));
            schreiber.flush();
            if (code != 0) {
                throw new IllegalStateException("jlink Rueckgabewert " + code + ": " + ausgabe);
            }
        }
    }
}
