package de.skillshield.io;

import static de.skillshield.io.TresorDateiTestHilfe.windows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Ort der Tresordatei (tresor-grundlage T-5, Plan 1.6, Nachtrag zu T-1, Punkt 6; AK-2, G-12, G-13). Die Pfadrechnung
 * wird rein getestet, ohne Ein- oder Ausgabe; der echte Benutzerordner wird nie angelegt oder beschrieben. Alles, was
 * Dateien anlegt, arbeitet in {@code @TempDir}: Die Benutzung der Ablage am Benutzerort laeuft in einer zweiten JVM
 * ({@link AblageProbe}) mit umgelenktem {@code user.home} in ein Temp-Verzeichnis, Zeitgrenze, {@code waitFor} vor
 * dem Lesen der Ausgabedateien, {@code destroyForcibly} mit {@code waitFor} bei Ueberschreitung. {@code LOCALAPPDATA}
 * und {@code APPDATA} der zweiten JVM zeigen absichtlich auf leere Fallenordner; sie muessen leer bleiben. Meldungen
 * nennen nur Fall-IDs, nie Pfade.
 *
 * <p>Dies ist neben der zweiten JVM der Tresor-Probe in app (T-7) die einzige Testklasse, die den Ort des Benutzers
 * benutzt ({@code TresorSpurenWaechterTest}).
 */
class TresorAblageOrtTest {

    @TempDir
    Path ordner;

    private int laeufe;

    private static List<String> teile(Path pfad) {
        List<String> teile = new ArrayList<>();
        for (Path p : pfad) {
            teile.add(p.toString());
        }
        return teile;
    }

    // ------------------------------------------------------------------ Pfadrechnung

    @Test
    void windows_liegtUnterAppDataLocalSkillShield_nieImRoaming() {
        Path heim = ordner.resolve("heim");

        Path ort = TresorAblage.ordnerUnter(heim, true);

        assertEquals(heim.resolve("AppData").resolve("Local").resolve("SkillShield"), ort);
        assertEquals(List.of("AppData", "Local", "SkillShield"), teile(heim.relativize(ort)));
        assertFalse(teile(ort).contains("Roaming"), "nicht im Roaming-Ordner");
        assertEquals("skillshield-tresor.bin", ort.resolve(TresorAblage.DATEINAME).getFileName().toString());
    }

    @Test
    void andereSysteme_liegenUnterLocalShareSkillshield() {
        Path heim = ordner.resolve("heim");

        Path ort = TresorAblage.ordnerUnter(heim, false);

        assertEquals(List.of(".local", "share", "skillshield"), teile(heim.relativize(ort)));
    }

    @Test
    void ordnerUnter_text_wirdNurBeiAbsolutemPfadBerechnet() {
        Path heim = ordner.resolve("heim");

        Optional<Path> ort = TresorAblage.ordnerUnter(heim.toString());

        assertTrue(ort.isPresent(), "absoluter Pfad");
        assertEquals(TresorAblage.ordnerUnter(heim, windows()), ort.get());
    }

    @Test
    void ordnerUnter_leerRelativOderUngueltig_ergibtKeinenOrt() {
        assertTrue(TresorAblage.ordnerUnter((String) null).isEmpty(), "null");
        assertTrue(TresorAblage.ordnerUnter("").isEmpty(), "leer");
        assertTrue(TresorAblage.ordnerUnter("   ").isEmpty(), "nur Leerraum");
        assertTrue(TresorAblage.ordnerUnter("relativ").isEmpty(), "relativ");
        assertTrue(TresorAblage.ordnerUnter("relativ/unter").isEmpty(), "relativ mit Trenner");
        assertTrue(TresorAblage.ordnerUnter(".").isEmpty(), "Punkt");
        assertTrue(TresorAblage.ordnerUnter("..").isEmpty(), "Punkt Punkt");
        assertTrue(TresorAblage.ordnerUnter("ungueltig\0").isEmpty(), "Zeichen NUL");
    }

    @Test
    void windows_laufwerkOhneStrich_unduNCPfad() {
        Assumptions.assumeTrue(windows(), "nur unter Windows: nicht geprueft");
        Optional<Path> unc = TresorAblage.ordnerUnter("\\\\server\\freigabe\\benutzer");
        Optional<Path> laufwerk = TresorAblage.ordnerUnter("C:\\Benutzer\\probe");
        Optional<Path> nurLaufwerk = TresorAblage.ordnerUnter("C:");

        assertEquals("\\\\server\\freigabe\\benutzer\\AppData\\Local\\SkillShield", unc.orElseThrow().toString());
        assertEquals("C:\\Benutzer\\probe\\AppData\\Local\\SkillShield", laufwerk.orElseThrow().toString());
        assertTrue(nurLaufwerk.isEmpty(), "Laufwerk ohne Strich ist relativ zum Arbeitsverzeichnis");
    }

    @Test
    void dieEchteBerechnungLiegtUnterLocalUndHatKeinenRoaming_ohneAnlegenOderLesen() {
        String heim = System.getProperty("user.home");
        Assumptions.assumeTrue(heim != null && !heim.isBlank(), "kein user.home: nicht geprueft");

        Optional<Path> ort = TresorAblage.ordnerUnter(heim);

        assertTrue(ort.isPresent(), "absoluter Heimpfad");
        assertTrue(ort.get().startsWith(Path.of(heim)), "unter dem Heimordner");
        assertFalse(teile(ort.get()).contains("Roaming"), "nicht im Roaming-Ordner");
        if (windows()) {
            assertEquals(List.of("AppData", "Local", "SkillShield"), teile(Path.of(heim).relativize(ort.get())));
        }
    }

    @Test
    void toString_nenntNieDenPfad() {
        assertEquals("TresorAblage", TresorAblage.amBenutzerort().toString());
        assertEquals("TresorAblage", TresorAblage.imOrdner(ordner.resolve("geheim-pfad")).toString());
        assertThrows(NullPointerException.class, () -> TresorAblage.imOrdner(null));
    }

    // ------------------------------------------------------------------ G-12

    @Test
    void bekannteGrenze_g12_jeBenutzerUndRechnerEinEigenerTresor() throws IOException {
        Path heimA = Files.createDirectory(ordner.resolve("benutzer-a"));
        Path heimB = Files.createDirectory(ordner.resolve("benutzer-b"));
        Path ortA = TresorAblage.ordnerUnter(heimA, windows());
        Path ortB = TresorAblage.ordnerUnter(heimB, windows());
        Files.createDirectories(ortA.getParent());
        Files.createDirectories(ortB.getParent());
        TresorAblage a = TresorAblage.imOrdner(ortA);
        TresorAblage b = TresorAblage.imOrdner(ortB);

        a.ersetzen(new byte[] {1, 2, 3});

        assertFalse(ortA.equals(ortB), "verschiedene Orte je Benutzer");
        assertTrue(a.lesen().isPresent(), "der Benutzer A hat seinen Tresor");
        assertTrue(b.lesen().isEmpty(), "der Benutzer B sieht ihn nicht: dort gibt es keinen Tresor");
    }

    // ------------------------------------------------------------------ zweite JVM

    /** Ausgabe und Ende der zweiten JVM sowie die Fallenordner. */
    private record Lauf(int code, String aus, String fehler, Path arbeit, Path falleLokal, Path falleRoaming) {
    }

    /**
     * Startet {@link AblageProbe} in einer zweiten JVM mit den gegebenen Optionen. Temp-Ordner, Arbeitsverzeichnis
     * und die Fallenordner fuer {@code LOCALAPPDATA} und {@code APPDATA} liegen in {@code @TempDir}; die
     * Optionsvariablen der JVM werden entfernt, dann gelten die gegebenen.
     */
    private Lauf probe(String erwartetesHeim, Map<String, String> umgebung, List<String> jvmArgumente)
            throws Exception {
        return probe(erwartetesHeim, System.getProperty("user.home"), umgebung, jvmArgumente);
    }

    /**
     * Wie oben; die Probe bekommt als Argumente den erwarteten Heimpfad (leer als Platzhalter) und den echten
     * Heimpfad dieser JVM und bricht ab, bevor sie etwas beruehrt, wenn {@code user.home} nicht genau der erwartete
     * Pfad ist oder der erwartete Heimordner derselbe Ordner wie das echte Heim ist oder es enthaelt (Vergleich ueber
     * den wirklichen Ort; Nachtrag zu T-5, Durchlauf 2, Punkt 1). Der erwartete Heimordner muss existieren.
     */
    private Lauf probe(String erwartetesHeim, String echtesHeim, Map<String, String> umgebung,
            List<String> jvmArgumente) throws Exception {
        Path lauf = Files.createDirectory(ordner.resolve("lauf" + (++laeufe)));
        Path temp = Files.createDirectory(lauf.resolve("temp"));
        Path arbeit = Files.createDirectory(lauf.resolve("arbeit"));
        Path falleLokal = Files.createDirectory(lauf.resolve("falle-lokal"));
        Path falleRoaming = Files.createDirectory(lauf.resolve("falle-roaming"));
        Path aus = lauf.resolve("aus.txt");
        Path fehler = lauf.resolve("fehler.txt");
        Path eingabe = Files.write(lauf.resolve("eingabe.txt"), new byte[0]);
        Path klassenProbe = Path.of(AblageProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path klassenProdukt = Path.of(TresorAblage.class.getProtectionDomain().getCodeSource().getLocation().toURI());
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
        befehl.add(klassenProdukt + File.pathSeparator + klassenProbe);
        befehl.add(AblageProbe.class.getName());
        befehl.add(erwartetesHeim.isEmpty() ? AblageProbe.LEER : erwartetesHeim);
        befehl.add(echtesHeim);
        ProcessBuilder bauer = new ProcessBuilder(befehl).directory(arbeit.toFile())
                .redirectInput(ProcessBuilder.Redirect.from(eingabe.toFile()))
                .redirectOutput(aus.toFile()).redirectError(fehler.toFile());
        Map<String, String> env = bauer.environment();
        env.remove("JAVA_TOOL_OPTIONS");
        env.remove("JDK_JAVA_OPTIONS");
        env.remove("_JAVA_OPTIONS");
        env.put("TEMP", temp.toString());
        env.put("TMP", temp.toString());
        env.put("LOCALAPPDATA", falleLokal.toString());
        env.put("APPDATA", falleRoaming.toString());
        env.put("XDG_DATA_HOME", falleLokal.toString());
        env.putAll(umgebung);
        Process prozess = bauer.start();
        boolean fertig = prozess.waitFor(120, TimeUnit.SECONDS);
        if (!fertig) {
            prozess.destroyForcibly();
            prozess.waitFor(10, TimeUnit.SECONDS); // damit der Abbau von @TempDir nicht an gesperrten Ordnern scheitert
        }
        Assumptions.assumeTrue(fertig, "zweite JVM nicht rechtzeitig fertig: nicht ausfuehrbar");
        return new Lauf(prozess.exitValue(), Files.readString(aus, StandardCharsets.UTF_8),
                Files.readString(fehler, StandardCharsets.UTF_8), arbeit, falleLokal, falleRoaming);
    }

    /** Alle Dateien und Ordner unter der Wurzel, relativ und mit {@code /}, sortiert. */
    private static List<String> inhalt(Path wurzel) throws IOException {
        try (Stream<Path> s = Files.walk(wurzel)) {
            return s.filter(p -> !p.equals(wurzel)).map(p -> wurzel.relativize(p).toString().replace('\\', '/'))
                    .sorted().toList();
        }
    }

    private static Path erwarteterElternordner(Path heim) {
        return TresorAblage.ordnerUnter(heim, windows()).getParent();
    }

    @Test
    void zweiteJvm_ortAusUserHome_dateiEntstehtNurDort_fallenbleibenLeer() throws Exception {
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Files.createDirectories(erwarteterElternordner(heim));
        Lauf lauf = probe(heim.toString(), Map.of(), List.of("-Duser.home=" + heim));

        assertEquals(0, lauf.code());
        assertTrue(lauf.aus().equals("lesen1=leer\nschreiben=OK\nlesen2=ja:3\n"), "Ablauf der Probe");
        assertTrue(lauf.fehler().isEmpty(), "stderr leer");
        String ort = windows() ? "AppData/Local/SkillShield" : ".local/share/skillshield";
        List<String> erwartet = new ArrayList<>(windows() ? List.of("AppData", "AppData/Local")
                : List.of(".local", ".local/share"));
        erwartet.add(ort);
        erwartet.add(ort + "/skillshield-tresor.bin");
        assertEquals(erwartet, inhalt(heim), "genau diese Ordner und genau diese eine Datei, sonst nichts");
        assertEquals(List.of(), inhalt(lauf.falleLokal()), "LOCALAPPDATA der zweiten JVM bleibt leer");
        assertEquals(List.of(), inhalt(lauf.falleRoaming()), "APPDATA der zweiten JVM bleibt leer");
        assertEquals(List.of(), inhalt(lauf.arbeit()), "das Arbeitsverzeichnis bleibt leer");
        assertEquals(3L, Files.size(heim.resolve(ort.replace('/', File.separatorChar))
                .resolve(TresorAblage.DATEINAME)), "die Datei hat den geschriebenen Inhalt");
    }

    @Test
    void zweiteJvm_elternordnerFehlt_wirdNichtAngelegt_nichtGespeichert() throws Exception {
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Lauf lauf = probe(heim.toString(), Map.of(), List.of("-Duser.home=" + heim));

        assertEquals(0, lauf.code());
        assertTrue(lauf.aus().equals("lesen1=leer\nschreiben=Fehler:Tresordatei\nlesen2=leer\n"),
                "kein Tresor, Speichern scheitert mit festem Text");
        assertEquals(List.of(), inhalt(heim), "im Heimordner wurde nichts angelegt");
        assertEquals(List.of(), inhalt(lauf.falleLokal()), "LOCALAPPDATA bleibt leer");
        assertEquals(List.of(), inhalt(lauf.arbeit()), "das Arbeitsverzeichnis bleibt leer");
    }

    @Test
    void zweiteJvm_relativesOderLeeresUserHome_ergibtAblageOhneOrt_nichtsWirdAngelegt() throws Exception {
        for (String wert : List.of("relativ", "")) {
            Lauf lauf = probe(wert, Map.of(), List.of("-Duser.home=" + wert));

            assertEquals(0, lauf.code(), "Fall " + wert.length());
            assertTrue(lauf.aus().equals(
                    "lesen1=Fehler:Tresordatei\nschreiben=Fehler:Tresordatei\nlesen2=Fehler:Tresordatei\n"),
                    "ohne Ort scheitern Lesen und Schreiben mit festem Text, Fall " + wert.length());
            assertEquals(List.of(), inhalt(lauf.arbeit()), "relativ zum Arbeitsverzeichnis wurde nichts angelegt");
            assertEquals(List.of(), inhalt(lauf.falleLokal()), "LOCALAPPDATA bleibt leer");
        }
    }

    // ------------------------------------------------------------------ Sicherung der Probe (Nachtrag zu T-5, Punkt 1)

    @Test
    void probeSicherung_darfNurLaufen_wennUserHomeGenauDerErwarteteTempPfadIst_undNichtDerEchte() throws IOException {
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Path echtesProfil = Files.createDirectory(ordner.resolve("echtes-profil"));
        String soll = heim.toString();
        String echt = echtesProfil.toString();

        assertTrue(AblageProbe.darfLaufen(soll, soll, echt), "user.home gleich erwartet, fremd zum echten Profil");
        assertFalse(AblageProbe.darfLaufen(echt, soll, echt), "user.home ist der echte Pfad: Abbruch");
        assertFalse(AblageProbe.darfLaufen(null, soll, echt), "kein user.home: Abbruch");
        assertFalse(AblageProbe.darfLaufen(soll + "x", soll, echt), "user.home weicht ab: Abbruch");
        assertFalse(AblageProbe.darfLaufen(soll, soll, soll), "erwartet ist das echte Profil: Abbruch");
        assertTrue(AblageProbe.darfLaufen(soll, soll, ordner.toString()),
                "der erwartete Pfad liegt UNTER dem echten Heim: erlaubt (Temp-Ordner im Benutzerprofil)");
        Path unter = Files.createDirectory(heim.resolve("unter"));
        assertFalse(AblageProbe.darfLaufen(soll, soll, unter.toString()), "das echte Heim liegt darin: Abbruch");
        assertFalse(AblageProbe.darfLaufen(soll, soll, ordner.resolve("fehlt").toString()),
                "echtes Heim nicht bestimmbar (fehlt): Abbruch");
        assertFalse(AblageProbe.darfLaufen(soll, soll, null), "echtes Heim fehlt als Argument: Abbruch");
        String fehlt = ordner.resolve("erwartet-fehlt").toString();
        assertFalse(AblageProbe.darfLaufen(fehlt, fehlt, echt), "erwarteter Ort nicht bestimmbar (fehlt): Abbruch");
        assertTrue(AblageProbe.darfLaufen("relativ", "relativ", echt), "relativ hat keinen Ort, user.home stimmt");
        assertFalse(AblageProbe.darfLaufen(echt, "relativ", echt), "relativ erwartet, aber anderes user.home");
        assertTrue(AblageProbe.darfLaufen("", AblageProbe.LEER, echt), "leer hat keinen Ort, user.home stimmt");
        assertFalse(AblageProbe.darfLaufen(echt, AblageProbe.LEER, echt), "leer erwartet, aber anderes user.home");
    }

    /** Ein Ordner mit langem Namen als Stellvertreter des echten Heims; er liegt in {@code @TempDir}. */
    private Path stellvertreterEchtesHeim() throws IOException {
        return Files.createDirectory(ordner.resolve("ein-langer-profilordner"));
    }

    @Test
    void probeSicherung_erkenntAngehaengtenPunktAlsDasselbeHeim() throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows: nicht geprueft");
        Path echt = stellvertreterEchtesHeim();
        String mitPunkt = echt + ".";
        Assumptions.assumeTrue(Files.isDirectory(Path.of(mitPunkt)), "Punkt-Schreibweise nicht aufloesbar");

        assertFalse(AblageProbe.darfLaufen(echt.toString(), echt.toString(), mitPunkt),
                "echtes Heim mit angehaengtem Punkt ist dasselbe Heim: Abbruch");
        assertFalse(AblageProbe.darfLaufen(mitPunkt, mitPunkt, echt.toString()),
                "erwartetes Heim mit angehaengtem Punkt ist dasselbe Heim: Abbruch");
    }

    @Test
    void probeSicherung_erkenntKurznamenAlsDasselbeHeim() throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows: nicht geprueft");
        Path echt = stellvertreterEchtesHeim();
        Path kurz = ordner.resolve("EIN-LA~1");
        Assumptions.assumeTrue(Files.isDirectory(kurz) && Files.isSameFile(kurz, echt),
                "keine 8.3-Kurznamen auf diesem Laufwerk: nicht geprueft");

        assertFalse(AblageProbe.darfLaufen(echt.toString(), echt.toString(), kurz.toString()),
                "echtes Heim als Kurzname: Abbruch");
        assertFalse(AblageProbe.darfLaufen(kurz.toString(), kurz.toString(), echt.toString()),
                "erwartetes Heim als Kurzname: Abbruch");
    }

    @Test
    void probeSicherung_erkenntLocalhostFreigabeAlsDasselbeHeim() throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows: nicht geprueft");
        Path echt = stellvertreterEchtesHeim();
        String wirklich = echt.toRealPath().toString();
        Assumptions.assumeTrue(wirklich.length() > 3 && wirklich.charAt(1) == ':',
                "kein Laufwerkspfad: nicht geprueft");
        Path unc = Path.of("\\\\localhost\\" + wirklich.charAt(0) + "$" + wirklich.substring(2));
        Assumptions.assumeTrue(Files.isDirectory(unc) && Files.isSameFile(unc, echt),
                "Adminfreigabe \\\\localhost\\C$ ohne Sonderrechte nicht erreichbar: nicht geprueft");

        assertFalse(AblageProbe.darfLaufen(echt.toString(), echt.toString(), unc.toString()),
                "echtes Heim als \\\\localhost-Pfad: Abbruch");
    }

    /**
     * Legt unter Windows einen Verbindungspunkt {@code link} auf {@code ziel} an ({@code mklink /J}); beide Pfade
     * liegen in {@code @TempDir}, das Ziel ist ein Stellvertreter, nie ein echter Ordner des Benutzers.
     *
     * @return {@code true}, wenn der Verbindungspunkt besteht
     */
    private static boolean verbindungspunkt(Path link, Path ziel) throws Exception {
        Process prozess = new ProcessBuilder("cmd.exe", "/c", "mklink", "/J", link.toString(), ziel.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!prozess.waitFor(30, TimeUnit.SECONDS)) {
            prozess.destroyForcibly();
            prozess.waitFor(10, TimeUnit.SECONDS);
            return false;
        }
        return prozess.exitValue() == 0 && Files.isDirectory(link);
    }

    /** Entfernt den Verbindungspunkt selbst (nie sein Ziel); ein Verbindungspunkt laesst sich mit {@code delete} loeschen. */
    private static void verbindungspunktEntfernen(Path link) throws IOException {
        if (Files.exists(link, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            Files.delete(link);
        }
    }

    @Test
    void probeSicherung_erkenntVerbindungspunktAufAppDataDesEchtenHeims_obwohlDieHeimordnerVerschiedenSind()
            throws Exception {
        Assumptions.assumeTrue(windows(), "Verbindungspunkte (mklink /J): nur unter Windows: nicht geprueft");
        Path echt = Files.createDirectory(ordner.resolve("stellvertreter-heim"));
        Files.createDirectories(erwarteterElternordner(echt));
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Path link = heim.resolve("AppData");
        Assumptions.assumeTrue(verbindungspunkt(link, echt.resolve("AppData")),
                "Verbindungspunkt nicht anlegbar: nicht geprueft");
        try {
            assertFalse(AblageProbe.darfLaufen(heim.toString(), heim.toString(), echt.toString()),
                    "AppData im Wegwerf-Heim ist ein Verbindungspunkt auf das AppData des echten Heims: Abbruch");
        } finally {
            verbindungspunktEntfernen(link);
        }
        Files.createDirectories(erwarteterElternordner(heim));
        assertTrue(AblageProbe.darfLaufen(heim.toString(), heim.toString(), echt.toString()),
                "mit eigenem AppData\\Local darf die Probe laufen");
    }

    @Test
    void probeSicherung_erkenntVerbindungspunktAufLocalDesEchtenHeims() throws Exception {
        Assumptions.assumeTrue(windows(), "Verbindungspunkte (mklink /J): nur unter Windows: nicht geprueft");
        Path echt = Files.createDirectory(ordner.resolve("stellvertreter-heim"));
        Files.createDirectories(erwarteterElternordner(echt));
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Files.createDirectory(heim.resolve("AppData"));
        Path link = heim.resolve("AppData").resolve("Local");
        Assumptions.assumeTrue(verbindungspunkt(link, erwarteterElternordner(echt)),
                "Verbindungspunkt nicht anlegbar: nicht geprueft");
        try {
            assertFalse(AblageProbe.darfLaufen(heim.toString(), heim.toString(), echt.toString()),
                    "Local im Wegwerf-Heim ist ein Verbindungspunkt auf das Local des echten Heims: Abbruch");
        } finally {
            verbindungspunktEntfernen(link);
        }
    }

    @Test
    void probeBrichtAb_beiVerbindungspunktAufDasAppDataDesEchtenHeims_ohneJeZuzugreifen() throws Exception {
        Assumptions.assumeTrue(windows(), "Verbindungspunkte (mklink /J): nur unter Windows: nicht geprueft");
        Path echt = Files.createDirectory(ordner.resolve("stellvertreter-heim"));
        Files.createDirectories(erwarteterElternordner(echt));
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Path link = heim.resolve("AppData");
        Assumptions.assumeTrue(verbindungspunkt(link, echt.resolve("AppData")),
                "Verbindungspunkt nicht anlegbar: nicht geprueft");
        try {
            List<String> vorher = inhalt(echt);

            Lauf lauf = probe(heim.toString(), echt.toString(), Map.of(), List.of("-Duser.home=" + heim));

            assertEquals(3, lauf.code(), "fester Abbruchcode");
            assertEquals("abbruch\n", lauf.aus().replace("\r\n", "\n"), "festes Wort, nichts sonst");
            assertEquals(vorher, inhalt(echt), "im Stellvertreter des echten Heims wurde nichts angelegt");
        } finally {
            verbindungspunktEntfernen(link);
        }
    }

    @Test
    void probeBrichtAb_beiAliasDesEchtenHeims_ohneJeZuzugreifen() throws Exception {
        Assumptions.assumeTrue(windows(), "nur unter Windows: nicht geprueft");
        Path echt = stellvertreterEchtesHeim();
        Files.createDirectories(erwarteterElternordner(echt));
        String mitPunkt = echt + ".";
        Assumptions.assumeTrue(Files.isDirectory(Path.of(mitPunkt)), "Punkt-Schreibweise nicht aufloesbar");
        List<String> vorher = inhalt(echt);

        // Stellvertreter: user.home und erwartet sind der Ordner, das "echte" Heim ist ein Alias desselben Ordners
        Lauf lauf = probe(echt.toString(), mitPunkt, Map.of(), List.of("-Duser.home=" + echt));

        assertEquals(3, lauf.code());
        assertEquals("abbruch\n", lauf.aus().replace("\r\n", "\n"));
        assertEquals(vorher, inhalt(echt), "im Heimordner wurde nichts angelegt");
    }

    @Test
    void zweiteJvm_heimUnterDemEchtenProfil_laeuftInLangformUndInSchreibweiseDesTempOrdners() throws Exception {
        String echtesHeim = System.getProperty("user.home");
        Path heimLang = Files.createDirectory(ordner.resolve("heim-lang"));
        Path heimTemp = Files.createDirectory(ordner.resolve("heim-temp"));
        Files.createDirectories(erwarteterElternordner(heimLang));
        Files.createDirectories(erwarteterElternordner(heimTemp));
        // nur lesende Auswertung der Pfade; so ist ausgeschlossen, dass die Probe im echten Heim arbeiten wuerde
        Assumptions.assumeTrue(AblageProbe.darfLaufen(heimTemp.toString(), heimTemp.toString(), echtesHeim),
                "Temp-Ordner ist das echte Heim oder enthaelt es: nicht geprueft");
        String langform = heimLang.toRealPath().toString();
        String wieTemp = heimTemp.toString();

        Lauf lang = probe(langform, echtesHeim, Map.of(), List.of("-Duser.home=" + langform));
        Lauf temp = probe(wieTemp, echtesHeim, Map.of(), List.of("-Duser.home=" + wieTemp));

        for (Lauf lauf : List.of(lang, temp)) {
            assertEquals(0, lauf.code(), "die Probe laeuft, auch wenn der Temp-Ordner im Benutzerprofil liegt");
            assertEquals("lesen1=leer\nschreiben=OK\nlesen2=ja:3\n", lauf.aus(), "Ablauf der Probe");
        }
        assertTrue(Files.isRegularFile(TresorAblage.ordnerUnter(heimLang, windows()).resolve(TresorAblage.DATEINAME)),
                "die Datei liegt im Temp-Heim (Langform)");
        assertTrue(Files.isRegularFile(TresorAblage.ordnerUnter(heimTemp, windows()).resolve(TresorAblage.DATEINAME)),
                "die Datei liegt im Temp-Heim (Schreibweise des Temp-Ordners)");
    }

    @Test
    void probeBrichtAb_beiFalschemErwartetenPfad_ohneJeZuzugreifen() throws Exception {
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Files.createDirectories(erwarteterElternordner(heim));
        List<String> vorher = inhalt(heim);

        Lauf lauf = probe(ordner.resolve("anderer-pfad").toString(), Map.of(), List.of("-Duser.home=" + heim));

        assertEquals(3, lauf.code(), "fester Abbruchcode");
        assertEquals("abbruch\n", lauf.aus().replace("\r\n", "\n"), "festes Wort, nichts sonst");
        assertEquals(vorher, inhalt(heim), "im Heimordner wurde nichts angelegt");
        assertEquals(List.of(), inhalt(lauf.arbeit()), "das Arbeitsverzeichnis bleibt leer");
        assertEquals(List.of(), inhalt(lauf.falleLokal()), "LOCALAPPDATA bleibt leer");
    }

    @Test
    void probeBrichtAb_wennDerErwartetePfadDasEchteProfilIst_ohneJeZuzugreifen() throws Exception {
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Files.createDirectories(erwarteterElternordner(heim));
        List<String> vorher = inhalt(heim);

        // der "echte" Heimpfad wird hier absichtlich auf den Temp-Pfad gesetzt, user.home stimmt mit erwartet ueberein
        Lauf lauf = probe(heim.toString(), heim.toString(), Map.of(), List.of("-Duser.home=" + heim));

        assertEquals(3, lauf.code());
        assertEquals("abbruch\n", lauf.aus().replace("\r\n", "\n"));
        assertEquals(vorher, inhalt(heim), "im Heimordner wurde nichts angelegt");
    }

    @Test
    void probeBrichtAb_wennDieUmlenkungNichtGreift_userHomeIstNichtDerErwartete() throws Exception {
        Path heim = Files.createDirectory(ordner.resolve("heim"));
        Files.createDirectories(erwarteterElternordner(heim));
        List<String> vorher = inhalt(heim);

        // keine Umlenkung: user.home ist der echte Benutzerordner dieser Maschine, erwartet ist aber der Temp-Pfad;
        // die Probe bricht vor jedem Zugriff ab (der echte Benutzerbereich bleibt unberuehrt)
        Lauf lauf = probe(heim.toString(), Map.of(), List.of());

        assertEquals(3, lauf.code());
        assertEquals("abbruch\n", lauf.aus().replace("\r\n", "\n"));
        assertEquals(vorher, inhalt(heim));
    }

    @Test
    void bekannteGrenze_g13_userHomeLaesstSichUeberStartbefehlUndOptionsvariableUmlenken() throws Exception {
        Path heimBefehl = Files.createDirectory(ordner.resolve("umgelenkt-befehl"));
        Files.createDirectories(erwarteterElternordner(heimBefehl));
        Path heimUmgebung = Files.createDirectory(ordner.resolve("umgelenkt-umgebung"));
        Files.createDirectories(erwarteterElternordner(heimUmgebung));
        Assumptions.assumeTrue(heimUmgebung.toString().chars().noneMatch(c -> c == ' ' || c == '"' || c == '\''),
                "TempDir-Pfad mit Leerzeichen oder Anfuehrungszeichen: nicht ausfuehrbar");

        Lauf ueberBefehl = probe(heimBefehl.toString(), Map.of(), List.of("-Duser.home=" + heimBefehl));
        Lauf ueberUmgebung = probe(heimUmgebung.toString(),
                Map.of("JAVA_TOOL_OPTIONS", "-Duser.home=" + heimUmgebung), List.of());

        for (Lauf lauf : List.of(ueberBefehl, ueberUmgebung)) {
            assertEquals(0, lauf.code());
            assertTrue(lauf.aus().equals("lesen1=leer\nschreiben=OK\nlesen2=ja:3\n"), "Probe an fremdem Ort");
        }
        Path dateiBefehl = TresorAblage.ordnerUnter(heimBefehl, windows()).resolve(TresorAblage.DATEINAME);
        Path dateiUmgebung = TresorAblage.ordnerUnter(heimUmgebung, windows()).resolve(TresorAblage.DATEINAME);
        assertTrue(Files.isRegularFile(dateiBefehl), "die Datei liegt am umgelenkten Ort (Startbefehl)");
        assertTrue(Files.isRegularFile(dateiUmgebung), "die Datei liegt am umgelenkten Ort (Optionsvariable)");
    }
}
