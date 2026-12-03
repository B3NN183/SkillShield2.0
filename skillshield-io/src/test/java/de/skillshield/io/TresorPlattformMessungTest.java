package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Messung des echten Verhaltens von JDK und Windows auf dem Entwicklungsrechner (tresor-grundlage T-1, Plan Kap. 7.1,
 * V-1 bis V-5; Anforderung AK-2, AK-26, AK-27). Die Tests halten den <b>gemessenen Ist-Stand</b> fest und sind ab
 * Abnahme von T-1 eingefroren (Plan 6.2). Alles, was Dateien anlegt, arbeitet nur in {@code @TempDir}; der echte
 * Benutzerordner wird hoechstens gelesen (V-1: Vergleich von Pfaden). Die zweite JVM (V-2) bekommt Temp-Ordner,
 * Arbeitsverzeichnis und, wo gemessen, {@code user.home} in {@code @TempDir}, schreibt ihre Ausgabe in Dateien dort
 * und hat eine Zeitgrenze. Windows-spezifische Messungen werden auf anderen Systemen mit einer Annahme uebersprungen
 * ("nicht geprueft"); das gilt auch fuer symbolische Links, die ohne Sonderrecht nicht anlegbar sind. Meldungen
 * nennen nur Fall-IDs, Klassennamen und Wahrheitswerte, nie Pfade oder Dateiinhalt.
 *
 * <p>Gemessen am 03.12.2026 (Windows 11, Temurin 21.0.13, NTFS, ohne Administratorrechte):
 * <ul>
 * <li>V-1 bestaetigt: {@code <user.home>\AppData\Local} ist {@code LOCALAPPDATA} und liegt nicht unter
 * {@code APPDATA} (dem Roaming-Ordner).</li>
 * <li>V-2: {@code user.home} folgt weder {@code USERPROFILE} noch {@code HOMEDRIVE}/{@code HOMEPATH}; es wird
 * ueber {@code -Duser.home}, {@code JAVA_TOOL_OPTIONS}, {@code JDK_JAVA_OPTIONS} und {@code _JAVA_OPTIONS}
 * umgelenkt.</li>
 * <li>V-3: {@code ATOMIC_MOVE} ersetzt eine vorhandene Datei ohne Ausnahme; auf einen Ordner (leer oder nicht) oder
 * eine schreibgeschuetzte Datei gibt es eine {@code AccessDeniedException}. <b>Neu gemessen:</b> auch auf eine
 * Datei, die ein anderer Strom gerade zum Lesen offen hat, gibt es eine {@code AccessDeniedException}; erst nach dem
 * Schliessen klappt das Ersetzen.</li>
 * <li>V-4: {@code CREATE_NEW} mit {@code NOFOLLOW_LINKS}: vorhandene Datei {@code FileAlreadyExistsException},
 * Ordner und Verbindungspunkt {@code AccessDeniedException}; ohne Sonderrecht sind symbolische Links nicht anlegbar
 * ("nicht geprueft").</li>
 * <li>V-5: Ein Verbindungspunkt meldet mit {@code NOFOLLOW_LINKS} {@code isOther()} und, <b>zusaetzlich</b>,
 * {@code isDirectory()}; {@code isSymbolicLink()} ist {@code false}. Die Regel "normaler Ordner" muss deshalb
 * {@code isOther()} ausschliessen, {@code isDirectory()} allein reicht nicht.</li>
 * </ul>
 */
class TresorPlattformMessungTest {

    private static final LinkOption[] OHNE_FOLGEN = {LinkOption.NOFOLLOW_LINKS};

    @TempDir
    Path ordner;

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    private static void nurWindows() {
        Assumptions.assumeTrue(windows(), "nur unter Windows gemessen: nicht geprueft");
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static boolean umbenannt(Path ziel, Path quelle) {
        return Files.exists(ziel, OHNE_FOLGEN) && !Files.exists(quelle, OHNE_FOLGEN);
    }

    // ------------------------------------------------------------------ V-1: Ort

    /** V-1 (harte Pruefung, AK-2): der berechnete Ordner ist LOCALAPPDATA und nicht Roaming. */
    @Test
    void v1_userHomeAppDataLocal_istLocalAppData_nichtUnterAppData() throws IOException {
        nurWindows();
        String heim = System.getProperty("user.home");
        assertNotNull(heim, "user.home gesetzt");
        Path heimPfad = Path.of(heim);
        assertTrue(heimPfad.isAbsolute(), "user.home absolut");
        Path lokal = heimPfad.resolve("AppData").resolve("Local");
        String localAppData = System.getenv("LOCALAPPDATA");
        String appData = System.getenv("APPDATA");
        assertNotNull(localAppData, "LOCALAPPDATA gesetzt");
        assertNotNull(appData, "APPDATA gesetzt");

        assertTrue(Files.isDirectory(lokal, OHNE_FOLGEN), "berechneter Ordner ist ein normaler Ordner");
        assertTrue(Files.isSameFile(lokal, Path.of(localAppData)), "berechneter Ordner gleich LOCALAPPDATA");
        assertFalse(lokal.toRealPath().startsWith(Path.of(appData).toRealPath()), "nicht unter APPDATA (Roaming)");
        assertFalse(Path.of(appData).toRealPath().equals(lokal.toRealPath()), "nicht gleich APPDATA");
        assertTrue(Path.of(appData).getFileName().toString().equals("Roaming"), "APPDATA endet auf Roaming");
        assertTrue(lokal.getFileName().toString().equals("Local"), "berechneter Ordner heisst Local");
    }

    // ------------------------------------------------------------------ V-2: user.home in einer zweiten JVM

    /** Ausgabe und Ende der zweiten JVM. */
    private record Lauf(int code, String aus, String fehler) {
    }

    private int laeufe;

    /**
     * Startet {@link HeimProbe} in einer zweiten JVM. Temp-Ordner und Arbeitsverzeichnis liegen in {@code @TempDir};
     * die Umgebungsvariablen der JVM-Optionen werden zuerst entfernt, dann gelten die gegebenen. Die Ausgabe geht in
     * Dateien (erst warten, dann lesen); bei Ueberschreitung der Zeitgrenze wird der Prozess beendet und der Test
     * uebersprungen.
     */
    private Lauf heimProbe(Map<String, String> umgebung, List<String> jvmArgumente) throws Exception {
        Path lauf = Files.createDirectory(ordner.resolve("lauf" + (++laeufe)));
        Path temp = Files.createDirectory(lauf.resolve("temp"));
        Path arbeit = Files.createDirectory(lauf.resolve("arbeit"));
        Path aus = lauf.resolve("aus.txt");
        Path fehler = lauf.resolve("fehler.txt");
        Path eingabe = Files.write(lauf.resolve("eingabe.txt"), new byte[0]);
        Path klassen = Path.of(HeimProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> befehl = new ArrayList<>();
        befehl.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        befehl.add("-Djava.awt.headless=true");
        befehl.add("-XX:-UsePerfData");
        befehl.add("-XX:-CreateCoredumpOnCrash");
        if (windows()) {
            befehl.add("-XX:ErrorFile=NUL");
        }
        befehl.add("-Dstdout.encoding=UTF-8");
        befehl.add("-Dstderr.encoding=UTF-8");
        befehl.add("-Djava.io.tmpdir=" + temp);
        befehl.addAll(jvmArgumente);
        befehl.add("-cp");
        befehl.add(klassen.toString());
        befehl.add(HeimProbe.class.getName());
        ProcessBuilder bauer = new ProcessBuilder(befehl).directory(arbeit.toFile())
                .redirectInput(ProcessBuilder.Redirect.from(eingabe.toFile()))
                .redirectOutput(aus.toFile()).redirectError(fehler.toFile());
        Map<String, String> env = bauer.environment();
        env.remove("JAVA_TOOL_OPTIONS");
        env.remove("JDK_JAVA_OPTIONS");
        env.remove("_JAVA_OPTIONS");
        env.put("TEMP", temp.toString());
        env.put("TMP", temp.toString());
        env.putAll(umgebung);
        Process prozess = bauer.start();
        boolean fertig = prozess.waitFor(60, TimeUnit.SECONDS);
        if (!fertig) {
            prozess.destroyForcibly();
            prozess.waitFor(10, TimeUnit.SECONDS); // damit der Abbau von @TempDir nicht an gesperrten Ordnern scheitert
        }
        Assumptions.assumeTrue(fertig, "zweite JVM nicht rechtzeitig fertig: nicht ausfuehrbar");
        return new Lauf(prozess.exitValue(), Files.readString(aus, StandardCharsets.UTF_8),
                Files.readString(fehler, StandardCharsets.UTF_8));
    }

    private Path fremdesHeim() throws IOException {
        return Files.createDirectory(ordner.resolve("fremdes-heim"));
    }

    /**
     * Wie {@link #fremdesHeim()}, nur fuer die Faelle, in denen der Pfad in einer Umgebungsvariablen mit Optionen
     * steht (JAVA_TOOL_OPTIONS und Verwandte): Dort wuerden Leerzeichen oder Anfuehrungszeichen die Optionen zerlegen.
     */
    private Path fremdesHeimFuerOptionsvariable() throws IOException {
        Path heim = fremdesHeim();
        Assumptions.assumeTrue(heim.toString().chars().noneMatch(c -> c == ' ' || c == '"' || c == '\''),
                "TempDir-Pfad mit Leerzeichen oder Anfuehrungszeichen: nicht ausfuehrbar");
        return heim;
    }

    @Test
    void v2_ohneUmlenkung_liefertDieZweiteJvmDenUserHomeDesRechners() throws Exception {
        Lauf lauf = heimProbe(Map.of(), List.of());

        assertEquals(0, lauf.code());
        assertTrue(lauf.aus().equals(System.getProperty("user.home")), "user.home der zweiten JVM gleich der ersten");
        assertTrue(lauf.fehler().isEmpty(), "V-2 stderr leer");
    }

    @Test
    void v2_userprofileHomedriveHomepath_aendernUserHomeNicht() throws Exception {
        nurWindows();
        Path heim = fremdesHeim();
        Path wurzel = heim.getRoot();
        String laufwerk = wurzel.toString().substring(0, wurzel.toString().length() - 1);
        String pfad = "\\" + wurzel.relativize(heim).toString();
        Lauf grundlinie = heimProbe(Map.of(), List.of());

        Lauf lauf = heimProbe(Map.of("USERPROFILE", heim.toString(), "HOMEDRIVE", laufwerk, "HOMEPATH", pfad),
                List.of());

        assertEquals(0, lauf.code());
        assertTrue(lauf.aus().equals(grundlinie.aus()), "user.home unveraendert trotz USERPROFILE/HOMEDRIVE/HOMEPATH");
        assertFalse(lauf.aus().equals(heim.toString()), "user.home folgt nicht USERPROFILE");
    }

    @Test
    void v2_javaToolOptions_lenktUserHomeUm() throws Exception {
        Path heim = fremdesHeimFuerOptionsvariable();

        Lauf lauf = heimProbe(Map.of("JAVA_TOOL_OPTIONS", "-Duser.home=" + heim), List.of());

        assertEquals(0, lauf.code());
        assertTrue(lauf.aus().equals(heim.toString()), "JAVA_TOOL_OPTIONS lenkt user.home um");
    }

    @Test
    void v2_underscoreJavaOptions_lenktUserHomeUm() throws Exception {
        Path heim = fremdesHeimFuerOptionsvariable();

        Lauf lauf = heimProbe(Map.of("_JAVA_OPTIONS", "-Duser.home=" + heim), List.of());

        assertEquals(0, lauf.code());
        assertTrue(lauf.aus().equals(heim.toString()), "_JAVA_OPTIONS lenkt user.home um");
    }

    @Test
    void v2_jdkJavaOptions_lenktUserHomeUm() throws Exception {
        Path heim = fremdesHeimFuerOptionsvariable();

        Lauf lauf = heimProbe(Map.of("JDK_JAVA_OPTIONS", "-Duser.home=" + heim), List.of());

        assertEquals(0, lauf.code());
        assertTrue(lauf.aus().equals(heim.toString()), "JDK_JAVA_OPTIONS lenkt user.home um");
    }

    @Test
    void v2_befehlszeile_lenktUserHomeUm() throws Exception {
        Path heim = fremdesHeim();

        Lauf lauf = heimProbe(Map.of(), List.of("-Duser.home=" + heim));

        assertEquals(0, lauf.code());
        assertTrue(lauf.aus().equals(heim.toString()), "-Duser.home lenkt um");
    }

    // ------------------------------------------------------------------ V-3: ATOMIC_MOVE

    @Test
    void v3_atomicMove_ersetztVorhandeneDatei_ohneAusnahme() throws IOException {
        Path quelle = Files.write(ordner.resolve("neu.bin"), bytes("neuer Stand"));
        Path ziel = Files.write(ordner.resolve("ziel.bin"), bytes("alter Stand"));

        Files.move(quelle, ziel, StandardCopyOption.ATOMIC_MOVE);

        assertTrue(Files.readString(ziel, StandardCharsets.UTF_8).equals("neuer Stand"), "Ziel ersetzt");
        assertFalse(Files.exists(quelle, OHNE_FOLGEN), "Quelle weg");
    }

    @Test
    void v3_atomicMove_aufFehlendesZiel_legtEsAn() throws IOException {
        Path quelle = Files.write(ordner.resolve("neu.bin"), bytes("neu"));
        Path ziel = ordner.resolve("ziel.bin");

        Files.move(quelle, ziel, StandardCopyOption.ATOMIC_MOVE);

        assertTrue(umbenannt(ziel, quelle), "Ziel angelegt, Quelle weg");
    }

    @Test
    void v3_atomicMove_aufOrdner_leerOderNicht_accessDenied_quelleBleibt() throws IOException {
        nurWindows();
        Path quelle = Files.write(ordner.resolve("neu.bin"), bytes("neu"));
        Path leer = Files.createDirectory(ordner.resolve("ziel-leer"));
        Path voll = Files.createDirectory(ordner.resolve("ziel-voll"));
        Files.write(voll.resolve("x.bin"), bytes("x"));

        assertThrows(AccessDeniedException.class,
                () -> Files.move(quelle, leer, StandardCopyOption.ATOMIC_MOVE), "leerer Ordner als Ziel");
        assertThrows(AccessDeniedException.class,
                () -> Files.move(quelle, voll, StandardCopyOption.ATOMIC_MOVE), "voller Ordner als Ziel");

        assertTrue(Files.isRegularFile(quelle, OHNE_FOLGEN), "Quelle bleibt");
        assertTrue(Files.isDirectory(leer, OHNE_FOLGEN) && Files.isDirectory(voll, OHNE_FOLGEN), "Ordner bleiben");
        assertTrue(Files.exists(voll.resolve("x.bin")), "Inhalt des Ordners bleibt");
    }

    @Test
    void v3_atomicMove_aufSchreibgeschuetzteDatei_accessDenied_zielUnveraendert() throws IOException {
        nurWindows();
        Path quelle = Files.write(ordner.resolve("neu.bin"), bytes("neu"));
        Path ziel = Files.write(ordner.resolve("ziel.bin"), bytes("alt"));
        Files.setAttribute(ziel, "dos:readonly", true);
        try {
            assertThrows(AccessDeniedException.class, () -> Files.move(quelle, ziel, StandardCopyOption.ATOMIC_MOVE));
            assertTrue(Files.readString(ziel, StandardCharsets.UTF_8).equals("alt"), "Ziel unveraendert");
            assertTrue(Files.isRegularFile(quelle, OHNE_FOLGEN), "Quelle bleibt");
        } finally {
            Files.setAttribute(ziel, "dos:readonly", false);
        }
    }

    /** Neu gemessen (Abweichung von der Plan-Annahme 1.7 Schritt 6): ein offener lesender Strom auf dem Ziel. */
    @Test
    void v3_atomicMove_aufZielMitOffenemLesestrom_accessDenied_erstNachDemSchliessenMoeglich() throws IOException {
        nurWindows();
        Path quelle = Files.write(ordner.resolve("neu.bin"), bytes("neu"));
        Path ziel = Files.write(ordner.resolve("ziel.bin"), bytes("alt"));

        try (InputStream offen = Files.newInputStream(ziel, StandardOpenOption.READ)) {
            assertThrows(AccessDeniedException.class, () -> Files.move(quelle, ziel, StandardCopyOption.ATOMIC_MOVE));
            assertEquals('a', offen.read(), "Ziel unveraendert lesbar");
        }
        assertTrue(Files.readString(ziel, StandardCharsets.UTF_8).equals("alt"), "Ziel unveraendert");

        Files.move(quelle, ziel, StandardCopyOption.ATOMIC_MOVE);

        assertTrue(Files.readString(ziel, StandardCharsets.UTF_8).equals("neu"), "nach dem Schliessen ersetzt");
    }

    // ------------------------------------------------------------------ V-4: CREATE_NEW mit NOFOLLOW_LINKS

    private static FileChannel neuAnlegen(Path pfad) throws IOException {
        return FileChannel.open(pfad, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS);
    }

    @Test
    void v4_createNew_legtNeueDateiAn_undScheitertBeiVorhandener() throws IOException {
        Path datei = ordner.resolve("zwischen.neu");
        try (FileChannel kanal = neuAnlegen(datei)) {
            kanal.write(ByteBuffer.wrap(bytes("x")));
        }
        assertEquals(1L, Files.size(datei), "neue Datei angelegt");

        assertThrows(FileAlreadyExistsException.class, () -> neuAnlegen(datei).close());

        assertEquals(1L, Files.size(datei), "vorhandene Datei unveraendert");
    }

    @Test
    void v4_createNew_aufOrdner_accessDenied_ordnerUnveraendert() throws IOException {
        nurWindows();
        Path unterordner = Files.createDirectory(ordner.resolve("ordner"));

        assertThrows(AccessDeniedException.class, () -> neuAnlegen(unterordner).close());

        assertTrue(Files.isDirectory(unterordner, OHNE_FOLGEN));
    }

    @Test
    void v4_createNew_aufVerbindungspunkt_accessDenied_nichtsImZielAngelegt() throws Exception {
        nurWindows();
        Path ziel = Files.createDirectory(ordner.resolve("ziel"));
        Path punkt = verbindungspunkt(ordner.resolve("punkt"), ziel);
        try {
            assertThrows(AccessDeniedException.class, () -> neuAnlegen(punkt).close());

            try (var inhalt = Files.list(ziel)) {
                assertEquals(0L, inhalt.count(), "im Ziel des Verbindungspunkts wurde nichts angelegt");
            }
        } finally {
            Files.delete(punkt);
        }
        assertTrue(Files.isDirectory(ziel, OHNE_FOLGEN), "Ziel bleibt");
    }

    /** Symbolische Links nur mit Annahme: ohne Sonderrecht (Windows) nicht anlegbar, dann "nicht geprueft". */
    private Path symbolischerLink(Path link, Path ziel) {
        try {
            return Files.createSymbolicLink(link, ziel);
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            Assumptions.abort("symbolischer Link nicht anlegbar: nicht geprueft");
            return link;
        }
    }

    @Test
    void v4_createNew_aufSymbolischenLink_aufVorhandeneDatei_scheitert_dateiUnveraendert() throws IOException {
        Path ziel = Files.write(ordner.resolve("ziel.bin"), bytes("alt"));
        Path link = symbolischerLink(ordner.resolve("link.bin"), ziel);

        assertThrows(FileAlreadyExistsException.class, () -> neuAnlegen(link).close());

        assertTrue(Files.readString(ziel, StandardCharsets.UTF_8).equals("alt"), "Ziel des Links unveraendert");
    }

    @Test
    void v4_createNew_aufSymbolischenLink_insLeere_scheitert_nichtsAngelegt() throws IOException {
        Path ziel = ordner.resolve("gibt-es-nicht.bin");
        Path link = symbolischerLink(ordner.resolve("link.bin"), ziel);

        assertThrows(FileAlreadyExistsException.class, () -> neuAnlegen(link).close());

        assertFalse(Files.exists(ziel, OHNE_FOLGEN), "durch den Link wurde nichts angelegt");
    }

    // ------------------------------------------------------------------ V-5: Verbindungspunkt (Junction)

    /** Legt mit {@code mklink /J} einen Verbindungspunkt an (braucht keine Adminrechte); sonst "nicht geprueft". */
    private static Path verbindungspunkt(Path punkt, Path ziel) throws Exception {
        Assumptions.assumeTrue(windows(), "keine Windows-Junction auf diesem System: nicht geprueft");
        Assumptions.assumeTrue((punkt.toString() + ziel).chars().noneMatch(c -> "&|<>^%\"!".indexOf(c) >= 0),
                "TempDir-Pfad mit cmd-Metazeichen: nicht ausfuehrbar");
        Process prozess = new ProcessBuilder("cmd", "/c", "mklink", "/J", punkt.toString(), ziel.toString())
                .redirectErrorStream(true).start();
        boolean fertig = prozess.waitFor(30, TimeUnit.SECONDS);
        if (!fertig) {
            prozess.destroyForcibly();
            prozess.waitFor(10, TimeUnit.SECONDS);
        }
        Assumptions.assumeTrue(fertig, "mklink nicht rechtzeitig fertig: nicht ausfuehrbar");
        prozess.getInputStream().readAllBytes();
        Assumptions.assumeTrue(prozess.exitValue() == 0 && Files.exists(punkt, OHNE_FOLGEN),
                "Junction nicht anlegbar: nicht geprueft");
        return punkt;
    }

    @Test
    void v5_verbindungspunkt_meldetIsOther_undIsDirectory_nieIsSymbolicLink() throws Exception {
        Path ziel = Files.createDirectory(ordner.resolve("ziel"));
        Path punkt = verbindungspunkt(ordner.resolve("punkt"), ziel);
        try {
            BasicFileAttributes a = Files.readAttributes(punkt, BasicFileAttributes.class, OHNE_FOLGEN);

            assertTrue(a.isOther(), "isOther");
            assertTrue(a.isDirectory(), "isDirectory ist zusaetzlich wahr: isDirectory allein reicht nicht");
            assertFalse(a.isSymbolicLink(), "isSymbolicLink ist falsch");
            assertFalse(a.isRegularFile(), "keine normale Datei");
            assertFalse(Files.isSymbolicLink(punkt), "Files.isSymbolicLink falsch");
            assertTrue(Files.isDirectory(punkt, OHNE_FOLGEN), "Files.isDirectory mit NOFOLLOW wahr");
            BasicFileAttributes normal = Files.readAttributes(ziel, BasicFileAttributes.class, OHNE_FOLGEN);
            assertTrue(normal.isDirectory() && !normal.isOther() && !normal.isSymbolicLink(), "normaler Ordner");
        } finally {
            Files.delete(punkt);
        }
        assertTrue(Files.isDirectory(ziel, OHNE_FOLGEN), "Loeschen des Punkts laesst das Ziel stehen");
    }

    @Test
    void v5_verbindungspunkt_alsDatei_lesenMitNofollowUndVerschiebenScheitern() throws Exception {
        Path ziel = Files.createDirectory(ordner.resolve("ziel"));
        Path quelle = Files.write(ordner.resolve("neu.bin"), bytes("neu"));
        Path punkt = verbindungspunkt(ordner.resolve("punkt"), ziel);
        try {
            FileSystemException lesen = assertThrows(FileSystemException.class,
                    () -> Files.newInputStream(punkt, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS).close());
            FileSystemException verschieben = assertThrows(FileSystemException.class,
                    () -> Files.move(quelle, punkt, StandardCopyOption.ATOMIC_MOVE));

            assertEquals(AccessDeniedException.class, lesen.getClass(), "Lesen mit NOFOLLOW");
            assertEquals(AccessDeniedException.class, verschieben.getClass(), "Verschieben auf den Punkt");
            assertTrue(Files.isRegularFile(quelle, OHNE_FOLGEN), "Quelle bleibt");
        } finally {
            Files.delete(punkt);
        }
    }
}
