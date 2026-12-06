package de.skillshield.app.paket;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.spi.ToolProvider;

/**
 * Baut mit dem JDK-Werkzeug {@code jlink} ein kleines Java-Laufzeitbild fuer Proben (einsatzreife T-1, nur
 * Testcode; Plan 1.3 Punkt 3). Das Bild bekommt feste Startoptionen ({@code --add-options}); die JVM liest sie aus
 * dem Bild selbst, das Leeren der Optionsvariablen in {@code SkillShield.cmd} beruehrt sie nicht. Es wird nur unter
 * {@code target/hauptprobe} gebaut und nie ausgeliefert.
 */
final class Laufzeitbild {

    /**
     * Module des Bildes. {@code jdeps --print-module-deps --ignore-missing-deps} auf {@code skillshield.jar} liefert
     * nur {@code java.base,java.desktop} (Messung V-2 in {@code messung-t1.md}). Dazu kommen
     * {@code java.instrument} (noetig fuer {@code -javaagent}, der Probe-Agent) und {@code java.logging} (steht
     * hier ausdruecklich: {@code java --describe-module java.desktop} und {@code java.prefs} zeigen, dass beide es
     * nicht verlangen; die fruehere Aussage "kommt ueber java.prefs ohnehin mit" war falsch).
     * Umgestellt durch einsatzreife T-2: Aussage zu {@code java.logging} berichtigt (Nachtrag der Hauptsitzung).
     * {@code StartketteIT} prueft, dass {@code jdeps} nichts ausserhalb dieser Liste verlangt.
     */
    static final List<String> MODULE = List.of("java.base", "java.desktop", "java.instrument", "java.logging");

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
        StringWriter ausgabe = new StringWriter();
        try (PrintWriter schreiber = new PrintWriter(ausgabe)) {
            int code = ToolProvider.findFirst("jlink").orElseThrow().run(schreiber, schreiber,
                    argumente.toArray(new String[0]));
            schreiber.flush();
            if (code != 0) {
                throw new IllegalStateException("jlink Rueckgabewert " + code + ": " + ausgabe);
            }
        }
        return ziel;
    }
}
