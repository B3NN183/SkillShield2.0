package de.skillshield.app.paket;

import de.skillshield.vault.TresorTestdaten;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

/**
 * Baut die kleine {@code agent.jar} fuer {@code -javaagent} (einsatzreife T-1, nur Testcode; Plan 1.3 Punkt 1) aus
 * den uebersetzten Testklassen mit {@code java.util.jar}: Manifest mit {@code Premain-Class}, dazu die Klassen
 * {@code ProbeAgent}, {@code Probenumgebung}, {@code HeimSicherung} und {@code TresorProbe} (samt innerer Klassen).
 * Die Datei entsteht nur unter {@code target/hauptprobe}; sie ist nicht Teil des Produkts und nicht des Pakets.
 * Umgestellt durch einsatzreife T-5: Dazu kommen die Klassen der Szenarien ({@code Szenarien}, {@code Bedienung},
 * {@code Auftrag}, {@code Szenario}, {@code Protokoll}, {@code Klartextsuche}, {@code ReferenzTicketStand}) und die
 * Testpasswoerter {@code TresorTestdaten} aus dem Test-JAR des Tresors (als Klassendatei vom Klassenpfad gelesen). Das
 * Referenz-Ticket liegt als Ressource {@code referenz-ticket.txt} in der Agent-JAR (Plan 1.3);
 * {@code ReferenzTicketStand} liest es dort, wenn der relative Pfad zur Testfassung fehlt (Arbeitsordner der
 * zweiten JVM ist der Probeordner).
 */
final class AgentJar {

    /** Klasse mit {@code premain}. */
    static final String PREMAIN_KLASSE = "de.skillshield.app.paket.ProbeAgent";

    /** Klassendateien (Namensanfang relativ zum Klassenordner) der Agent-JAR. */
    private static final List<String> KLASSEN = List.of("de/skillshield/app/paket/ProbeAgent",
            "de/skillshield/app/paket/Probenumgebung", "de/skillshield/app/HeimSicherung",
            "de/skillshield/app/TresorProbe", "de/skillshield/app/paket/Szenarien",
            "de/skillshield/app/paket/Bedienung", "de/skillshield/app/paket/Auftrag",
            "de/skillshield/app/paket/Szenario", "de/skillshield/app/paket/Protokoll",
            "de/skillshield/app/paket/Klartextsuche", "de/skillshield/app/paket/ReferenzTicketStand",
            // Umgestellt durch einsatzreife T-6: die Klassen der Fehlerfaelle und Ersatzpruefungen
            "de/skillshield/app/paket/Fehlerdaten", "de/skillshield/app/paket/Statuszeilenpruefung",
            "de/skillshield/app/paket/Ersatzmessung");

    /** Klassen, die nicht im Klassenordner der Testklassen liegen, sondern auf dem Klassenpfad (Tresor-Test-JAR). */
    private static final List<Class<?>> VOM_KLASSENPFAD = List.of(TresorTestdaten.class,
            TresorTestdaten.SpeicherAblage.class);

    private AgentJar() {
    }

    /**
     * Baut die Agent-JAR aus dem Klassenordner der Systemeigenschaft {@code skillshield.testclasses} (im Lauf
     * {@code jar-tests} gesetzt).
     *
     * @param ziel Pfad der zu schreibenden Datei (eine vorhandene wird ersetzt)
     * @return {@code ziel}
     * @throws IllegalStateException wenn die Eigenschaft fehlt oder eine der Klassen im Klassenordner fehlt
     */
    static Path bauen(Path ziel) throws IOException {
        String ordner = System.getProperty("skillshield.testclasses");
        if (ordner == null || ordner.isBlank()) {
            throw new IllegalStateException("skillshield.testclasses fehlt");
        }
        Path klassenordner = Path.of(ordner);
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Premain-Class", PREMAIN_KLASSE);
        List<Path> dateien = new ArrayList<>();
        for (String klasse : KLASSEN) {
            Path datei = klassenordner.resolve(klasse + ".class");
            if (!Files.isRegularFile(datei)) {
                throw new IllegalStateException("Klasse fehlt im Klassenordner: " + klasse);
            }
            dateien.add(datei);
            String anfang = datei.getFileName().toString().replace(".class", "$");
            try (Stream<Path> innere = Files.list(datei.getParent())) {
                innere.filter(p -> p.getFileName().toString().startsWith(anfang)
                        && p.getFileName().toString().endsWith(".class")).sorted().forEach(dateien::add);
            }
        }
        try (OutputStream aus = Files.newOutputStream(ziel);
             JarOutputStream jar = new JarOutputStream(aus, manifest)) {
            for (Path datei : dateien) {
                String name = klassenordner.relativize(datei).toString().replace('\\', '/');
                jar.putNextEntry(new JarEntry(name));
                Files.copy(datei, jar);
                jar.closeEntry();
            }
            // Das erfundene Referenz-Ticket als Ressource (UTF-8, LF); es steht nur hier, nie im Paket.
            jar.putNextEntry(new JarEntry(ReferenzTicketStand.RESSOURCE.substring(1)));
            jar.write(ReferenzTicketStand.ticket().getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
            for (Class<?> klasse : VOM_KLASSENPFAD) {
                String name = klasse.getName().replace('.', '/') + ".class";
                try (InputStream klassendatei = klasse.getClassLoader().getResourceAsStream(name)) {
                    if (klassendatei == null) {
                        throw new IllegalStateException("Klasse nicht lesbar: " + klasse.getSimpleName());
                    }
                    jar.putNextEntry(new JarEntry(name));
                    klassendatei.transferTo(jar);
                    jar.closeEntry();
                }
            }
        }
        return ziel;
    }
}
