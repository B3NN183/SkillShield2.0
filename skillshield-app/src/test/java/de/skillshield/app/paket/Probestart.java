package de.skillshield.app.paket;

import de.skillshield.vault.TresorTestdaten;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Startet die zweite JVM fuer die Hauptprobe (einsatzreife T-5, Plan 1.3; nur Testcode): direkt mit dem JDK des
 * Testlaufs und den vier Optionen aus {@code SkillShield.cmd}, oder ueber das unveraenderte Startskript mit dem
 * Laufzeitbild. Beide Wege laden den Probe-Agenten ({@code agent.jar}) und geben ihm den Auftrag als Datei. Der
 * Elternprozess sieht nur die Ergebnisdatei (Schrittnamen), den Rueckgabewert (nur beim direkten Start) und die
 * Ausgaben des Prozesses in Dateien; jeder Prozess hat eine Zeitgrenze, nach der er samt Kindprozessen beendet wird.
 *
 * <p>Die zweite JVM laeuft im Probeordner (dem Ordner mit dem Paket, nicht im Ordner des Entwicklers); das
 * Referenz-Ticket kommt als Ressource aus der {@code agent.jar}.
 */
final class Probestart {

    /** Zeitgrenze der Eltern-JVM je Prozess: die 5 Minuten des Szenarios plus Reserve fuer den Start. */
    static final Duration FRIST_SZENARIO = Duration.ofMinutes(7);

    private static final Duration FRIST_KONTROLLE = Duration.ofMinutes(3);
    private static final Duration FRIST_MELDUNG = Duration.ofSeconds(90);
    private static final String TRESOR_PROBE = "de.skillshield.app.TresorProbe";
    private static final AtomicInteger ZAEHLER = new AtomicInteger();

    /** Der Lauf einer zweiten JVM: Rueckgabewert, Zeilen der Ergebnisdatei und die Ausgabedateien. */
    record Ergebnis(int code, List<String> schritte, Path standardausgabe, Path fehlerausgabe) { }

    private Probestart() {
    }

    // ------------------------------------------------------------------ Skript und Pfade

    /**
     * Die Optionen der {@code start}-Zeile von {@code SkillShield.cmd}: die Woerter, die mit {@code -XX:} beginnen
     * (die Auswertung steht in {@code StartketteIT}, T-1; sie wird wiederverwendet, nicht kopiert).
     *
     * @throws IllegalStateException wenn es keine Zeile gibt, die mit {@code start "" } beginnt
     */
    static List<String> optionenAusStartskript(Path cmd) throws IOException {
        return StartketteIT.optionenAusStartskript(cmd);
    }

    /** Pfad mit Schraegstrich (fuer {@code jlink --add-options}, das an Leerzeichen trennt). */
    static String mitSchraegstrich(Path pfad) {
        return pfad.toString().replace('\\', '/');
    }

    private static Path javaProgramm() {
        return Path.of(System.getProperty("java.home"), "bin", "java.exe");
    }

    private static Path skript(Probenumgebung u) {
        return u.probeordner().resolve("SkillShield.cmd");
    }

    private static Path ergebnisDatei(Probenumgebung u, Szenario s) {
        return u.ausgaben().resolve(s.name().toLowerCase(Locale.ROOT) + ".ergebnis.txt");
    }

    /** Der Auftrag, den das Laufzeitbild fest in seinen Optionen traegt (der Name steht beim Bau des Bildes fest). */
    private static Path auftragFuerBild(Probenumgebung u) {
        return u.ausgaben().resolve("auftrag-bild.properties");
    }

    private static String echtesHeim() {
        return System.getProperty("user.home");
    }

    private static Path agentJar(Probenumgebung u) throws IOException {
        Path agent = u.wurzel().resolve("agent.jar");
        return Files.exists(agent) ? agent : AgentJar.bauen(agent);
    }

    /**
     * Der Klassenpfad fuer {@code TresorProbe}: gebaute {@code skillshield.jar}, Testklassen und der Fundort der
     * Testpasswoerter (wie in {@code SpurenfreiheitIT}).
     */
    private static String klassenpfadTresorProbe() {
        String jar = System.getProperty("skillshield.jar");
        String klassen = System.getProperty("skillshield.testclasses");
        if (jar == null || klassen == null) {
            throw new IllegalStateException("Systemeigenschaften skillshield.jar und skillshield.testclasses fehlen");
        }
        try {
            String daten = Path.of(TresorTestdaten.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toString();
            return String.join(File.pathSeparator, jar, klassen, daten);
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Fundort der Testpasswoerter nicht lesbar");
        }
    }

    // ------------------------------------------------------------------ Laufzeitbild und Kontrollschritt

    /**
     * Baut die {@code agent.jar} und das Laufzeitbild der Umgebung: Das Bild traegt fest {@code -Duser.home=<Heim>}
     * und {@code -javaagent:<agent.jar>=<Auftrag>} (alle Pfade mit Schraegstrich und ohne Leerzeichen).
     *
     * @return der Ordner des Bildes ({@code <Probeordner>/laufzeit}, dort sucht {@code SkillShield.cmd} es;
     *         installationspaket T-2, vorher {@code <Umgebung>/bild})
     * @throws IllegalStateException wenn der Pfad der Umgebung Leerzeichen enthaelt oder {@code jlink} scheitert
     */
    static Path bildBauen(Probenumgebung u) throws IOException {
        return bildBauen(u, u.probeordner().resolve(PaketBauSchritt.NAME_LAUFZEIT), true);
    }

    /**
     * Wie {@link #bildBauen(Probenumgebung)}, mit Namen des Bildordners unter der Wurzel der Umgebung;
     * {@code mitHeim = false} baut ein Bild ohne das eingebaute {@code -Duser.home} (nur fuer die Gegenprobe des
     * Kontrollschritts).
     */
    static Path bildBauen(Probenumgebung u, String name, boolean mitHeim) throws IOException {
        return bildBauen(u, u.wurzel().resolve(name), mitHeim);
    }

    private static Path bildBauen(Probenumgebung u, Path bild, boolean mitHeim) throws IOException {
        if (!u.leerzeichenfrei()) {
            throw new IllegalStateException("Pfad der Probe enthaelt Leerzeichen (jlink --add-options)");
        }
        Path agent = agentJar(u);
        if (Files.exists(bild)) {
            Probenumgebung.loeschen(bild);
        }
        return Laufzeitbild.bauen(bild, Laufzeitbild.MODULE, (mitHeim ? "-Duser.home=" + mitSchraegstrich(u.heim())
                + " " : "") + "-javaagent:" + mitSchraegstrich(agent) + "=" + mitSchraegstrich(auftragFuerBild(u)));
    }

    /**
     * Kontrollschritt mit dem Laufzeitbild: {@code java.exe} des Bildes ohne eigenes {@code -Duser.home}, es gilt nur
     * das im Bild eingebaute (fehlt es, ist {@code user.home} das echte Heim und {@code TresorProbe} bricht mit Code
     * 3 ab). Danach muss die Ergebnisdatei des Agenten im Bild {@code ok heim}, {@code ok geladen} und {@code ok bild}
     * zeigen und darf keinen Mangel haben.
     */
    static void kontrollschrittMitBild(Probenumgebung u, Path bild) throws IOException, InterruptedException {
        Path ergebnis = u.ausgaben().resolve("kontrolle-bild.ergebnis.txt");
        Files.deleteIfExists(ergebnis);
        String heim = mitSchraegstrich(u.heim());
        new Auftrag(Szenario.KONTROLLE, heim, echtesHeim(), ergebnis.toString(), bild.toString())
                .schreiben(auftragFuerBild(u));
        u.kontrollschritt(bild.resolve("bin").resolve("java.exe"), List.of());
        List<String> zeilen = Protokoll.lesen(ergebnis);
        if (!zeilen.containsAll(List.of("ok heim", "ok geladen", "ok bild")) || Protokoll.hatMangel(zeilen)) {
            throw new IllegalStateException("Kontrollschritt: Der Agent im Bild meldet nicht ok heim, geladen, bild");
        }
    }

    /** Kontrollschritt mit den Optionen der direkten Starts (JDK des Testlaufs, vier Optionen des Skripts). */
    static void kontrollschrittDirekt(Probenumgebung u) throws IOException, InterruptedException {
        u.kontrollschritt(javaProgramm(), List.of("-Duser.home=" + u.heim()));
    }

    /**
     * Die Arbeit von {@link Probenumgebung#kontrollschritt}: die vier Optionen des Skripts, die uebergebenen Optionen
     * und {@code TresorProbe einrichten}. Das erwartete Heim ist der Wert von {@code -Duser.home=} unter den Optionen;
     * fehlt die Option, gilt das im Laufzeitbild eingebaute Heim (Schreibweise mit Schraegstrich).
     */
    static void kontrollschritt(Probenumgebung u, Path java, List<String> optionen)
            throws IOException, InterruptedException {
        tresorEinrichten(u, java, optionen);
        Probenumgebung.loeschen(Probenumgebung.tresorordner(u.heim()));
    }

    /**
     * Legt im Wegwerf-Heim der Umgebung einen gueltigen Tresor an (mit den Pruefungen des Kontrollschritts) und laesst
     * ihn liegen (einsatzreife T-6: Vorbereitung des Fehlerfalls "Tresordatei beschaedigt", AK-32 h).
     */
    static void tresorAnlegen(Probenumgebung u) throws IOException, InterruptedException {
        tresorEinrichten(u, javaProgramm(), List.of("-Duser.home=" + u.heim()));
    }

    /**
     * Der Kern des Kontrollschritts (umgestellt durch einsatzreife T-6: ohne das Loeschen am Ende, das jetzt
     * {@link #kontrollschritt} macht).
     */
    private static void tresorEinrichten(Probenumgebung u, Path java, List<String> optionen)
            throws IOException, InterruptedException {
        String heim = optionen.stream().filter(o -> o.startsWith("-Duser.home=")).map(o -> o.substring(12))
                .findFirst().orElse(mitSchraegstrich(u.heim()));
        Probenumgebung.Schnappschuss vorher = Probenumgebung.echterBereich();
        Files.createDirectories(Probenumgebung.tresorordner(u.heim()).getParent());
        List<String> befehl = new ArrayList<>();
        befehl.add(java.toString());
        befehl.addAll(optionenAusStartskript(skript(u)));
        befehl.addAll(optionen);
        befehl.add("-Djava.awt.headless=true");
        befehl.add("-Djava.io.tmpdir=" + u.temp());
        befehl.add("-cp");
        befehl.add(klassenpfadTresorProbe());
        befehl.add(TRESOR_PROBE);
        befehl.add("einrichten");
        befehl.add(heim);
        befehl.add(echtesHeim());
        StartketteIT.Lauf lauf = StartketteIT.starte(u, "kontrolle-" + ZAEHLER.incrementAndGet(), befehl, Map.of(),
                FRIST_KONTROLLE);
        if (lauf.code() != 0) {
            throw new IllegalStateException("Kontrollschritt: Rueckgabewert " + lauf.code());
        }
        if (!Files.isRegularFile(u.tresordatei())) {
            throw new IllegalStateException("Kontrollschritt: Tresordatei liegt nicht im Wegwerf-Heim");
        }
        Probenumgebung.Schnappschuss nachher = Probenumgebung.echterBereich();
        if (!vorher.equals(nachher)) {
            throw new IllegalStateException("Kontrollschritt: echter Bereich veraendert (Eintraege vorher "
                    + vorher.eintraege().size() + ", nachher " + nachher.eintraege().size() + ")");
        }
    }

    // ------------------------------------------------------------------ Szenarien starten

    /**
     * Startet das Szenario direkt: {@code java.exe} des JDK, die vier Optionen des Skripts, {@code -Duser.home},
     * {@code -javaagent} und {@code -jar} auf die {@code skillshield.jar} im Probeordner. Der Rueckgabewert ist der des
     * Programms.
     *
     * @param zusatz weitere Optionen der JVM (stehen nach den festen und gewinnen bei gleichem Namen)
     * @throws IllegalStateException bei Ueberschreitung der Zeitgrenze (der Prozess ist dann samt Kindern beendet)
     */
    static Ergebnis direkt(Probenumgebung u, Szenario s, List<String> zusatz, Duration frist)
            throws IOException, InterruptedException {
        Path agent = agentJar(u);
        Path ergebnis = ergebnisDatei(u, s);
        Files.deleteIfExists(ergebnis);
        String heim = u.heim().toString();
        Path auftrag = u.ausgaben().resolve("auftrag-" + s.name().toLowerCase(Locale.ROOT) + ".properties");
        new Auftrag(s, heim, echtesHeim(), ergebnis.toString(), null).schreiben(auftrag);
        List<String> befehl = new ArrayList<>();
        befehl.add(javaProgramm().toString());
        befehl.addAll(optionenAusStartskript(skript(u)));
        befehl.add("-Djava.awt.headless=false");
        befehl.add("-Dstdout.encoding=UTF-8");
        befehl.add("-Dstderr.encoding=UTF-8");
        befehl.add("-Djava.io.tmpdir=" + u.temp());
        befehl.add("-Duser.home=" + heim);
        befehl.addAll(zusatz);
        befehl.add("-javaagent:" + agent + "=" + auftrag);
        befehl.add("-jar");
        befehl.add(u.probeordner().resolve("skillshield.jar").toString());
        StartketteIT.Lauf lauf = StartketteIT.starte(u, "direkt-" + s.name().toLowerCase(Locale.ROOT), befehl,
                Map.of(), frist, u.probeordner());
        return new Ergebnis(lauf.code(), Protokoll.lesen(ergebnis), lauf.aus(), lauf.fehler());
    }

    /**
     * Startet das Szenario ueber das unveraenderte {@code SkillShield.cmd} im Probeordner; das Laufzeitbild liegt dort
     * im Ordner {@code laufzeit}, der Suchpfad ist nur {@code System32} (installationspaket T-2). Das Skript loest
     * die {@code javaw} ab ({@code start}); der Rueckgabewert in {@link Ergebnis#code()} ist der des Skripts, vom
     * Programm selbst ist nur das Prozessende zu sehen. Gewartet wird auf das Ende des Programms (Prozessnummer aus
     * der Ergebnisdatei); nach der Frist wird es samt Kindern beendet.
     */
    static Ergebnis ueberStartskript(Probenumgebung u, Path bild, Szenario s, Duration frist)
            throws IOException, InterruptedException {
        Path ergebnis = ergebnisDatei(u, s);
        Files.deleteIfExists(ergebnis);
        new Auftrag(s, mitSchraegstrich(u.heim()), echtesHeim(), ergebnis.toString(), bild.toString())
                .schreiben(auftragFuerBild(u));
        Path system32 = Path.of(System.getenv("SystemRoot"), "System32");
        StartketteIT.Lauf lauf = StartketteIT.starte(u, "skript-" + s.name().toLowerCase(Locale.ROOT),
                List.of(system32.resolve("cmd.exe").toString(), "/d", "/s", "/c", "\"\"" + skript(u) + "\"\""),
                Map.of("PATH", system32.toString()), Duration.ofSeconds(60), u.probeordner());
        Path javaw = bild.resolve("bin").resolve("javaw.exe");
        boolean fertig = false;
        try {
            long pid = warteAufProzessnummer(ergebnis);
            if (pid < 0) {
                // Meldet sich kein Programm (etwa weil die Optionen des Bildes nicht wirken und das Programm mit dem
                // echten Heim laeuft), werden genau die Prozesse dieses Bildes beendet (Pfad der javaw.exe).
                throw new IllegalStateException("Das Programm meldet sich nicht (Start ueber das Skript)");
            }
            try {
                Optional<ProcessHandle> prozess = ProcessHandle.of(pid);
                if (prozess.isPresent()) {
                    prozess.get().onExit().get(frist.toMillis(), TimeUnit.MILLISECONDS);
                }
            } catch (TimeoutException e) {
                throw new IllegalStateException("Das Programm hat die Zeitgrenze ueberschritten");
            } catch (ExecutionException e) {
                throw new IllegalStateException("Das Prozessende ist nicht beobachtbar");
            }
            fertig = true;
            return new Ergebnis(lauf.code(), Protokoll.lesen(ergebnis), lauf.aus(), lauf.fehler());
        } finally {
            if (!fertig) {
                beendeProgramme(javaw);
            }
        }
    }

    /** Die Nummer des Prozesses aus der Zeile {@code ok prozess <n>}; {@code -1}, wenn sie nicht kommt. */
    private static long warteAufProzessnummer(Path ergebnis) throws IOException, InterruptedException {
        long grenze = System.nanoTime() + FRIST_MELDUNG.toNanos();
        while (System.nanoTime() < grenze) {
            long pid = prozessnummer(Protokoll.lesen(ergebnis));
            if (pid > 0) {
                return pid;
            }
            Thread.sleep(100);
        }
        return -1;
    }

    /** Die Nummer des Prozesses aus den Zeilen; {@code -1}, wenn keine Zeile {@code ok prozess <n>} da ist. */
    static long prozessnummer(List<String> schritte) {
        for (String zeile : schritte) {
            if (zeile.startsWith("ok prozess ")) {
                try {
                    return Long.parseLong(zeile.substring("ok prozess ".length()).trim());
                } catch (NumberFormatException e) {
                    return -1;
                }
            }
        }
        return -1;
    }

    /** Ob der Prozess genau dieses Programm ist (voller Pfad der ausfuehrbaren Datei, Gross-/Kleinschreibung egal). */
    static boolean istProgramm(ProcessHandle prozess, Path programm) {
        try {
            String befehl = prozess.info().command().orElse(null);
            if (befehl == null) {
                return false;
            }
            return echterPfad(Path.of(befehl)).equalsIgnoreCase(echterPfad(programm));
        } catch (RuntimeException e) {
            // Ungueltiger Pfad oder Prozess nicht lesbar: kein Treffer, nie die Ausnahme weiterreichen.
            return false;
        }
    }

    /** Der wirkliche Pfad (loest 8.3-Kurznamen auf); existiert die Datei nicht mehr, der normalisierte Pfad. */
    private static String echterPfad(Path pfad) {
        try {
            return pfad.toRealPath().toString();
        } catch (IOException e) {
            return pfad.toAbsolutePath().normalize().toString();
        }
    }

    /**
     * Beendet alle Prozesse, deren Programm genau {@code programm} ist (zum Beispiel die {@code javaw.exe} eines
     * Laufzeitbildes), samt Kindprozessen. Andere Prozesse bleiben unberuehrt.
     *
     * @return die Zahl der beendeten Prozesse
     */
    static int beendeProgramme(Path programm) {
        List<ProcessHandle> treffer = ProcessHandle.allProcesses().filter(p -> istProgramm(p, programm)).toList();
        for (ProcessHandle p : treffer) {
            try {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
            } catch (RuntimeException e) {
                // Dieser Prozess ist nicht beendbar: die uebrigen werden trotzdem beendet.
            }
        }
        return treffer.size();
    }
}
