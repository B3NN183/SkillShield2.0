package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.TresorAblage;
import de.skillshield.vault.TresorTestdaten;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Nachweis in einer zweiten JVM mit der gebauten JAR (laeuft nach {@code package}, siehe Surefire-Lauf
 * {@code jar-tests}): Start ohne Bildschirm (AK-1), nichts auf der Platte (AK-44), keine Konsolenausgabe ausser dem
 * festen Text (AK-51), ganze Sitzung ueber den zentralen Handler ohne Spuren (AK-44, AK-50, AK-51).
 */
class SpurenfreiheitIT {

    private static final String FESTER_TEXT = "SkillShield benötigt eine grafische Oberfläche."
            + System.lineSeparator();

    private static Path jar() {
        String pfad = System.getProperty("skillshield.jar");
        assertTrue(pfad != null && Files.isRegularFile(Path.of(pfad)),
                "skillshield.jar fehlt (nur im Lauf jar-tests nach package vorhanden)");
        return Path.of(pfad);
    }

    @Test
    void ohneBildschirmEndetDieJarMitCode2UndDemFestenTextUndHinterlaesstNichts(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);

        ZweiteJvm.Ergebnis ergebnis = jvm.starte(List.of("-jar", jar().toString()));

        assertEquals(2, ergebnis.code());
        assertEquals("", ergebnis.standardausgabe());
        assertEquals(FESTER_TEXT, ergebnis.fehlerausgabe());
        assertEquals(List.of(), jvm.spuren());
    }

    @Test
    void zusaetzlicheArgumenteAendernNichtsAmVerhaltenOhneBildschirm(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);

        ZweiteJvm.Ergebnis ergebnis = jvm.starte(List.of("-jar", jar().toString(), "x", "y"));

        assertEquals(2, ergebnis.code());
        assertEquals(FESTER_TEXT, ergebnis.fehlerausgabe());
        assertEquals(List.of(), jvm.spuren());
    }

    @Test
    void vollstaendigeSitzungMitMarkernUndErzwungenenFehlernHinterlaesstNichtsUndSchweigt(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        String testklassen = System.getProperty("skillshield.testclasses");
        assertTrue(testklassen != null && Files.isDirectory(Path.of(testklassen)), "Testklassen fehlen");
        String klassenpfad = jar() + File.pathSeparator + testklassen;

        ZweiteJvm.Ergebnis ergebnis = jvm.starte(List.of("-cp", klassenpfad, "de.skillshield.app.SitzungsProbe"));

        assertEquals(0, ergebnis.code(), ergebnis.fehlerausgabe());
        assertEquals("", ergebnis.standardausgabe());
        assertEquals("", ergebnis.fehlerausgabe());
        assertFalse(ergebnis.standardausgabe().contains(SitzungsProbe.MARKER));
        assertFalse(ergebnis.fehlerausgabe().contains(SitzungsProbe.MARKER));
        assertEquals(List.of(), jvm.spuren());
    }

    // ------------------------------------------------------------------ Tresor (tresor-grundlage T-7, AK-1, AK-2, AK-7, AK-13, AK-25, AK-32)

    /** Der Tresorordner unter einem Heimordner: so legt ihn {@code TresorAblage} an (Windows und sonst). */
    private static Path tresorOrdnerUnter(Path heim) {
        Path eltern = TresorProbe.elternordner(heim);
        return eltern.resolve(windows() ? "SkillShield" : "skillshield");
    }

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /**
     * Nur die Metadaten (Existenz, Groesse, Aenderungszeit) von Tresorordner und Tresordatei im echten Benutzerprofil
     * dieses Rechners; es wird nichts gelesen (kein Inhalt), nichts angelegt, nichts veraendert. Der Plan verlangt,
     * dass sie nach der Probe unveraendert sind (AK-32).
     */
    private static String metadatenDesEchtenTresorOrts() {
        Path ordner = tresorOrdnerUnter(Path.of(System.getProperty("user.home")));
        return metadaten(ordner) + "|" + metadaten(ordner.resolve(TresorAblage.DATEINAME));
    }

    private static String metadaten(Path pfad) {
        try {
            BasicFileAttributes a = Files.readAttributes(pfad, BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            return a.size() + "@" + a.lastModifiedTime();
        } catch (NoSuchFileException e) {
            return "fehlt";
        } catch (IOException e) {
            return "nicht-lesbar";
        }
    }

    /** Ergebnis einer Tresor-Probe samt den Fallenordnern fuer {@code LOCALAPPDATA} und {@code APPDATA}. */
    private record TresorLauf(ZweiteJvm jvm, ZweiteJvm.Ergebnis ergebnis, Path falleLokal, Path falleRoaming) {
    }

    /**
     * Startet {@link TresorProbe} in einer zweiten JVM mit der gebauten JAR, den Testklassen und den Testklassen des
     * Tresors (Testpasswoerter). Heim, Temp und Arbeitsverzeichnis sind leere Ordner in {@code wurzel}; im Heim
     * bestehen vorab nur {@code AppData\Local} (sonst {@code .local/share}). {@code LOCALAPPDATA}, {@code APPDATA} und
     * {@code XDG_DATA_HOME} der zweiten JVM zeigen auf leere Fallenordner. Die Probe selbst bricht vor jedem Zugriff
     * ab, wenn {@code user.home} nicht genau der Wegwerf-Heimordner ist (Sicherung der Klasse). Vorher und nachher
     * werden die Metadaten des echten Tresorortes verglichen.
     */
    private TresorLauf tresorProbe(Path wurzel, String modus) throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Files.createDirectories(TresorProbe.elternordner(jvm.heim()));
        Path falleLokal = Files.createDirectory(wurzel.resolve("falle-lokal"));
        Path falleRoaming = Files.createDirectory(wurzel.resolve("falle-roaming"));
        String testklassen = System.getProperty("skillshield.testclasses");
        assertTrue(testklassen != null && Files.isDirectory(Path.of(testklassen)), "Testklassen fehlen");
        String klassenpfad = jar() + File.pathSeparator + testklassen + File.pathSeparator
                + ZweiteJvm.klassenpfadDerKlassen(TresorTestdaten.class);
        String echtesHeim = System.getProperty("user.home");
        Assumptions.assumeTrue(TresorProbe.darfLaufen(jvm.heim().toString(), jvm.heim().toString(), echtesHeim),
                "Wegwerf-Heim ist das echte Heim oder enthaelt es: nicht ausfuehrbar");
        String vorher = metadatenDesEchtenTresorOrts();

        ZweiteJvm.Ergebnis ergebnis = jvm.starteGesichert(
                List.of("-cp", klassenpfad, "de.skillshield.app.TresorProbe", modus, jvm.heim().toString(),
                        echtesHeim),
                Map.of("LOCALAPPDATA", falleLokal.toString(), "APPDATA", falleRoaming.toString(),
                        "XDG_DATA_HOME", falleLokal.toString()));

        assertEquals(vorher, metadatenDesEchtenTresorOrts(),
                "der echte Tresorort dieses Rechners ist in Existenz, Groesse und Aenderungszeit unveraendert");
        return new TresorLauf(jvm, ergebnis, falleLokal, falleRoaming);
    }

    private static void erwarteErfolg(TresorLauf lauf) {
        assertEquals(0, lauf.ergebnis().code(), lauf.ergebnis().fehlerausgabe());
        assertEquals("ok\n", lauf.ergebnis().standardausgabe().replace("\r\n", "\n"));
        assertEquals("", lauf.ergebnis().fehlerausgabe());
    }

    private static List<String> vorabOrdner() {
        return windows() ? List.of("heim/AppData", "heim/AppData/Local")
                : List.of("heim/.local", "heim/.local/share");
    }

    private static List<String> leer(Path ordner) throws IOException {
        try (var s = Files.walk(ordner)) {
            return s.filter(p -> !p.equals(ordner)).map(p -> ordner.relativize(p).toString()).sorted().toList();
        }
    }

    @Test
    void tresorOhneHandlung_startOeffnenScanBeenden_hinterlaesstKeineSpurAusserDenVorabAngelegtenOrdnern(
            @TempDir Path wurzel) throws Exception {
        TresorLauf lauf = tresorProbe(wurzel, TresorProbe.MODUS_OHNE);

        erwarteErfolg(lauf);
        assertEquals(vorabOrdner(), lauf.jvm().spuren(), "keine Spur ausser den vorab angelegten Ordnern");
        assertEquals(List.of(), leer(lauf.falleLokal()), "LOCALAPPDATA der zweiten JVM bleibt leer");
        assertEquals(List.of(), leer(lauf.falleRoaming()), "APPDATA der zweiten JVM bleibt leer");
    }

    @Test
    void tresorEinrichten_legtGenauDieEineDateiAmBenutzerortAn_nirgendsSonst(@TempDir Path wurzel)
            throws Exception {
        TresorLauf lauf = tresorProbe(wurzel, TresorProbe.MODUS_EINRICHTEN);

        erwarteErfolg(lauf);
        Path ordner = tresorOrdnerUnter(lauf.jvm().heim());
        List<String> erwartet = new ArrayList<>(vorabOrdner());
        erwartet.add("heim/" + lauf.jvm().heim().relativize(ordner).toString().replace('\\', '/'));
        erwartet.add(erwartet.get(erwartet.size() - 1) + "/" + TresorAblage.DATEINAME);
        List<String> gesamt = new ArrayList<>(lauf.jvm().spuren());
        assertEquals(erwartet, gesamt, "genau diese Ordner und genau diese eine Datei, sonst nichts");
        assertTrue(Files.size(ordner.resolve(TresorAblage.DATEINAME)) > 0, "die Datei hat Inhalt");
        assertEquals(List.of(), leer(lauf.falleLokal()), "LOCALAPPDATA der zweiten JVM bleibt leer");
        assertEquals(List.of(), leer(lauf.falleRoaming()), "APPDATA der zweiten JVM bleibt leer");
        assertEquals(List.of(), leer(wurzel.resolve("arbeit")), "das Arbeitsverzeichnis bleibt leer");
    }

    @Test
    void eineDateiGleichenNamensImArbeitsverzeichnisWirdNieGelesenUndNieVeraendert(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Path attrappe = Files.write(wurzel.resolve("arbeit").resolve(TresorAblage.DATEINAME),
                new byte[] {9, 9, 9, 9, 9});
        Files.createDirectories(TresorProbe.elternordner(jvm.heim()));
        Path falle = Files.createDirectory(wurzel.resolve("falle-lokal"));
        String testklassen = System.getProperty("skillshield.testclasses");
        String klassenpfad = jar() + File.pathSeparator + testklassen + File.pathSeparator
                + ZweiteJvm.klassenpfadDerKlassen(TresorTestdaten.class);
        String echtesHeim = System.getProperty("user.home");
        Assumptions.assumeTrue(TresorProbe.darfLaufen(jvm.heim().toString(), jvm.heim().toString(), echtesHeim),
                "Wegwerf-Heim ist das echte Heim oder enthaelt es: nicht ausfuehrbar");

        ZweiteJvm.Ergebnis ergebnis = jvm.starteGesichert(
                List.of("-cp", klassenpfad, "de.skillshield.app.TresorProbe", TresorProbe.MODUS_OHNE,
                        jvm.heim().toString(), echtesHeim),
                Map.of("LOCALAPPDATA", falle.toString(), "APPDATA", falle.toString()));

        assertEquals(0, ergebnis.code(), ergebnis.fehlerausgabe());
        assertEquals("ok\n", ergebnis.standardausgabe().replace("\r\n", "\n"),
                "die Probe sah \"kein Tresor\": die Datei im Arbeitsverzeichnis wurde nicht gelesen");
        assertTrue(java.util.Arrays.equals(new byte[] {9, 9, 9, 9, 9}, Files.readAllBytes(attrappe)),
                "die Attrappe blieb byte-gleich");
        List<String> erwartet = new ArrayList<>(vorabOrdner());
        erwartet.add("arbeit/" + TresorAblage.DATEINAME);
        assertEquals(erwartet.stream().sorted().toList(), jvm.spuren().stream().sorted().toList(),
                "ausser den Vorab-Ordnern und der Attrappe entstand nichts");
    }

    @Test
    void hilfsklasseLiefertSpurenInAllenDreiVerzeichnissenAuchVerschachtelt(@TempDir Path wurzel)
            throws IOException {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        assertEquals(List.of(), jvm.spuren());
        Files.writeString(wurzel.resolve("heim").resolve("x.txt"), "x");
        Files.writeString(wurzel.resolve("arbeit").resolve("hs_err_pid1.log"), "x");
        Files.writeString(Files.createDirectory(wurzel.resolve("temp").resolve("hsperfdata_u")).resolve("1"), "x");

        assertEquals(List.of("arbeit/hs_err_pid1.log", "temp/hsperfdata_u", "temp/hsperfdata_u/1", "heim/x.txt"),
                jvm.spuren());
    }
}
