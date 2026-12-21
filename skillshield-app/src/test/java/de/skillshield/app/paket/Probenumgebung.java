package de.skillshield.app.paket;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

/**
 * Wegwerf-Umgebung einer Probe in der zweiten JVM (einsatzreife T-1, nur Testcode; Plan 1.3). Alles liegt unter
 * {@code <Elternordner des Pakets>/hauptprobe/<name>/}: der Probeordner {@code Test Ordner} mit Umlauten (hier liegen
 * {@code skillshield.jar} und {@code SkillShield.cmd}), das Wegwerf-Heim, der Temp-Ordner, die Fallenordner fuer
 * {@code LOCALAPPDATA} und {@code APPDATA} und der Ausgabeordner (ausserhalb des Probeordners; dort stehen Auftrag,
 * Ergebnisdatei und die Ausgaben der Prozesse). Der Name des Ordners besteht nur aus Buchstaben, Ziffern, Unterstrich
 * und Bindestrich; geloescht wird nur unterhalb von {@code hauptprobe}.
 *
 * <p>{@link #echterBereich()} liest ausschliesslich Metadaten (Namen, Groessen, Aenderungszeiten) des echten
 * Tresorordners des Benutzers, nie einen Inhalt, und legt nichts an (AK-19). Meldungen enthalten keine Inhalte.
 */
final class Probenumgebung implements AutoCloseable {

    /** Metadaten eines Ordners: ob er besteht und je Eintrag {@code relativ|Art|Groesse|Aenderungszeit}. */
    record Schnappschuss(boolean vorhanden, List<String> eintraege) {
        /** Nur Zahlen, nie ein Name, eine Groesse oder eine Zeit des echten Bereichs. */
        @Override
        public String toString() {
            return "Schnappschuss[vorhanden=" + vorhanden + ", eintraege=" + eintraege.size() + "]";
        }
    }

    private static final String UMLAUTE = "" + (char) 0xE4 + (char) 0xF6 + (char) 0xFC;

    /** Name des Probeordners; er enthaelt Leerzeichen, Klammern und Umlaute (AK-13, installationspaket T-2). */
    static final String PROBEORDNER_NAME = "Test Ordner (" + UMLAUTE + ")";

    private final Path wurzel;
    private final Path probeordner;
    private final Path heim;
    private final Path temp;
    private final Path ausgaben;
    private final Path fallenLokal;
    private final Path fallenRoaming;

    private Probenumgebung(Path wurzel) throws IOException {
        this.wurzel = wurzel;
        this.probeordner = Files.createDirectories(wurzel.resolve(PROBEORDNER_NAME));
        this.heim = Files.createDirectories(wurzel.resolve("heim"));
        this.temp = Files.createDirectories(wurzel.resolve("temp"));
        this.ausgaben = Files.createDirectories(wurzel.resolve("ausgaben"));
        this.fallenLokal = Files.createDirectories(wurzel.resolve("fallen").resolve("lokal"));
        this.fallenRoaming = Files.createDirectories(wurzel.resolve("fallen").resolve("roaming"));
    }

    /**
     * Legt die Umgebung neu an (eine vorhandene gleichen Namens wird vorher geloescht). Gibt es den Ordner
     * {@code paket}, werden seine Dateien in den Probeordner kopiert.
     *
     * @param paket der Auslieferungsordner ({@code target/SkillShield}); seine Elternordner bestimmen den Ort
     * @param name  Name der Umgebung (Buchstaben, Ziffern, {@code _}, {@code -})
     */
    static Probenumgebung anlegen(Path paket, String name) throws IOException {
        if (name == null || !name.matches("[A-Za-z0-9_-]{1,40}")) {
            throw new IllegalArgumentException("name");
        }
        Path basis = paket.toAbsolutePath().normalize().getParent().resolve("hauptprobe");
        Path wurzel = basis.resolve(name).normalize();
        if (!wurzel.startsWith(basis) || wurzel.equals(basis)) {
            throw new IllegalArgumentException("name");
        }
        loeschen(wurzel);
        Files.createDirectories(wurzel);
        Probenumgebung umgebung = new Probenumgebung(wurzel);
        // Umgestellt durch einsatzreife T-5: Der Elternordner des Tresorordners (AppData\Local) besteht im Wegwerf-Heim
        // schon, wie auf einem echten Rechner; das Programm legt nur den Ordner SkillShield darin an (AK-31).
        Files.createDirectories(tresorordner(umgebung.heim).getParent());
        if (Files.isDirectory(paket)) {
            try (Stream<Path> dateien = Files.list(paket)) {
                for (Path datei : dateien.filter(Files::isRegularFile).toList()) {
                    umgebung.kopiere(datei);
                }
            }
        }
        return umgebung;
    }

    /** Wurzel der Umgebung ({@code target/hauptprobe/<name>}). */
    Path wurzel() {
        return wurzel;
    }

    /** Der Probeordner {@code Test Ordner} mit Umlauten (Name siehe {@link #PROBEORDNER_NAME}). */
    Path probeordner() {
        return probeordner;
    }

    /** Das Wegwerf-Heim ({@code user.home} der zweiten JVM). */
    Path heim() {
        return heim;
    }

    /** Der Temp-Ordner der zweiten JVM ({@code TEMP}, {@code TMP}, {@code java.io.tmpdir}). */
    Path temp() {
        return temp;
    }

    /** Ausgabeordner (Auftrag, Ergebnisdatei, Standard- und Fehlerausgabe); liegt ausserhalb des Probeordners. */
    Path ausgaben() {
        return ausgaben;
    }

    /** Fallenordner fuer {@code LOCALAPPDATA}; bleibt leer, wenn nichts dorthin schreibt. */
    Path fallenLokal() {
        return fallenLokal;
    }

    /** Fallenordner fuer {@code APPDATA}; bleibt leer, wenn nichts dorthin schreibt. */
    Path fallenRoaming() {
        return fallenRoaming;
    }

    /** Ort der Tresordatei im Wegwerf-Heim (sie entsteht nur, wenn das Programm einen Tresor einrichtet). */
    Path tresordatei() {
        return tresorordner(heim).resolve("skillshield-tresor.bin");
    }

    /** Der Tresorordner unter einem Heim: {@code AppData\Local\SkillShield} (Windows), sonst {@code .local/share}. */
    static Path tresorordner(Path heimOrdner) {
        boolean windows = "\\".equals(heimOrdner.getFileSystem().getSeparator());
        return windows ? heimOrdner.resolve("AppData").resolve("Local").resolve("SkillShield")
                : heimOrdner.resolve(".local").resolve("share").resolve("skillshield");
    }

    /**
     * Kopiert eine Datei byte-gleich in den Probeordner und liefert das Ziel. Ein gleichnamiges Ziel wird ersetzt
     * (auch wenn {@link #anlegen} es schon aus dem Paket kopiert hat).
     */
    Path kopiere(Path quelle) throws IOException {
        return Files.copy(quelle, probeordner.resolve(quelle.getFileName().toString()),
                StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Kopiert einen Ordner samt Inhalt byte-gleich in den Probeordner (Zielname = Name des Quellordners) und liefert
     * den Zielordner. Verweise (symbolische Links, Junctions) werden nicht kopiert, der Aufruf scheitert dann.
     * Ein vorhandener Zielordner wird vorher geloescht. Nur fuer Tests, die einen Unterordner des Pakets (zum Beispiel
     * {@code laufzeit}) brauchen; {@link #anlegen} kopiert weiter nur die Dateien der obersten Ebene.
     *
     * @throws IllegalArgumentException wenn die Quelle kein Ordner ist
     * @throws IOException              bei einem Verweis in der Quelle oder einem Lesefehler
     */
    Path kopiereOrdner(Path quelleRoh) throws IOException {
        Path quelle = quelleRoh.toAbsolutePath().normalize();
        if (!Files.isDirectory(quelle, LinkOption.NOFOLLOW_LINKS) || quelle.getFileName() == null) {
            throw new IllegalArgumentException("Quelle ist kein Ordner");
        }
        Path ziel = probeordner.resolve(quelle.getFileName().toString()).normalize();
        if (!probeordner.equals(ziel.getParent())) {
            throw new IllegalArgumentException("Zielname liegt nicht direkt im Probeordner");
        }
        loeschen(ziel);
        Files.walkFileTree(quelle, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path ordner, BasicFileAttributes a) throws IOException {
                if (a.isOther() || a.isSymbolicLink()) {
                    throw new IOException("Verweis in der Quelle: " + ordner.getFileName());
                }
                Files.createDirectories(ziel.resolve(quelle.relativize(ordner).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path datei, BasicFileAttributes a) throws IOException {
                if (!a.isRegularFile()) {
                    throw new IOException("Verweis in der Quelle: " + datei.getFileName());
                }
                Files.copy(datei, ziel.resolve(quelle.relativize(datei).toString()));
                return FileVisitResult.CONTINUE;
            }
        });
        return ziel;
    }

    /**
     * Ob die Wurzel der Umgebung ohne Leerzeichen ist (Voraussetzung fuer {@code jlink --add-options}). Der Probeordner
     * hat bewusst Leerzeichen und ist nicht gemeint.
     */
    boolean leerzeichenfrei() {
        return !wurzel.toString().contains(" ");
    }

    /**
     * Metadaten des echten Tresorordners des Benutzers ({@code user.home} der Test-JVM), nach AK-19 vor und nach
     * dem Lauf. Liest nur Namen, Groessen und Aenderungszeiten (keine Inhalte), folgt keinen Verweisen und legt
     * nichts an.
     */
    static Schnappschuss echterBereich() {
        String echtesHeim = System.getProperty("user.home");
        if (echtesHeim == null || echtesHeim.isBlank()) {
            throw new IllegalStateException("user.home fehlt");
        }
        Path ordner = tresorordner(Path.of(echtesHeim));
        if (!Files.exists(ordner, LinkOption.NOFOLLOW_LINKS)) {
            return new Schnappschuss(false, List.of());
        }
        List<String> eintraege = new ArrayList<>();
        try (Stream<Path> alle = Files.walk(ordner)) {
            for (Path p : alle.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                eintraege.add(ordner.relativize(p) + "|" + (a.isDirectory() ? "Ordner" : "Datei") + "|" + a.size()
                        + "|" + a.lastModifiedTime().toMillis());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Collections.sort(eintraege);
        return new Schnappschuss(true, List.copyOf(eintraege));
    }

    /**
     * Der Kontrollschritt (AK-19, Plan 1.3 Punkt 4): Startet {@code TresorProbe einrichten} mit dem Java-Programm und
     * den Optionen (darunter {@code -Duser.home=<Wegwerf-Heim>}); die Tresordatei muss danach im Wegwerf-Heim liegen
     * und der echte Bereich unveraendert sein, sonst scheitert der Aufruf mit {@link IllegalStateException} (Zahlen
     * statt Namen in der Meldung). Danach ist der Tresorordner im Wegwerf-Heim wieder geleert. Die Arbeit macht
     * {@link Probestart#kontrollschritt}.
     *
     * @param javaProgramm volles {@code java.exe} (die des JDK oder des Laufzeitbildes)
     * @param optionen     weitere Optionen der JVM, darunter {@code -Duser.home=...}
     */
    void kontrollschritt(Path javaProgramm, List<String> optionen) throws IOException, InterruptedException {
        Probestart.kontrollschritt(this, javaProgramm, optionen);
    }

    /** Loescht die Umgebung vollstaendig (auch das Wegwerf-Heim und den Temp-Ordner). */
    @Override
    public void close() throws IOException {
        loeschen(wurzel);
    }

    /**
     * Loescht eine Datei oder einen Ordner samt Inhalt, ohne Verweisen zu folgen; fehlt sie, geschieht nichts.
     * Umgestellt durch einsatzreife T-4: von private auf paketintern, damit der Paketbau ({@code PaketBauSchritt})
     * dieselbe Loeschung ohne Folgen von Verknuepfungen nutzt, statt sie zu kopieren.
     */
    static void loeschen(Path pfad) throws IOException {
        if (!Files.exists(pfad, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        Files.walkFileTree(pfad, new SimpleFileVisitor<>() {
            /** Verweise (symbolische Links, Junctions): nur der Eintrag selbst wird entfernt, nie das Ziel. */
            @Override
            public FileVisitResult preVisitDirectory(Path ordner, BasicFileAttributes a) throws IOException {
                if (a.isOther() || a.isSymbolicLink()) {
                    Files.delete(ordner);
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path datei, BasicFileAttributes a) throws IOException {
                Files.delete(datei);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path ordner, IOException e) throws IOException {
                if (e != null) {
                    throw e;
                }
                Files.delete(ordner);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
