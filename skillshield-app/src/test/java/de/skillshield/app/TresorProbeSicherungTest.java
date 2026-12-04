package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.logik.Sitzung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorTestdaten;
import com.formdev.flatlaf.FlatLightLaf;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.io.TresorAblage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Sicherung der Tresor-Probe ({@link TresorProbe}, tresor-grundlage T-7; Nachtraege zu T-5): Sie darf nur laufen,
 * wenn {@code user.home} genau der erwartete Wegwerf-Ordner ist und dieser weder das echte Heim ist noch es enthaelt,
 * und wenn {@code <erwartetes Heim>\AppData\Local} nicht derselbe wirkliche Ort ist wie der des echten Heims. Alles
 * arbeitet in {@code @TempDir}; als "echtes Heim" dient immer ein Stellvertreter-Ordner dort, nie der echte
 * Benutzerordner. Verbindungspunkte ({@code mklink /J}) gibt es nur unter Windows; sie zeigen nur auf Ordner in
 * {@code @TempDir}, nie auf einen echten Ordner. Die zweite JVM wird nur mit der Absicht gestartet, abzubrechen.
 */
class TresorProbeSicherungTest {

    @TempDir
    Path wurzel;

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    private static Path elternordner(Path heim) {
        return TresorProbe.elternordner(heim);
    }

    private Path stellvertreterEchtesHeim() throws IOException {
        Path echt = Files.createDirectory(wurzel.resolve("stellvertreter-heim"));
        Files.createDirectories(elternordner(echt));
        return echt;
    }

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

    private static void verbindungspunktEntfernen(Path link) throws IOException {
        if (Files.exists(link, LinkOption.NOFOLLOW_LINKS)) {
            Files.delete(link);
        }
    }

    private static List<String> inhalt(Path ordner) throws IOException {
        try (var s = Files.walk(ordner)) {
            return s.filter(p -> !p.equals(ordner)).map(p -> ordner.relativize(p).toString().replace('\\', '/'))
                    .sorted().toList();
        }
    }

    // ------------------------------------------------------------------ Entscheidung

    @Test
    void darfNurLaufen_wennUserHomeGenauDerErwarteteWegwerfOrdnerIst_undNichtDasEchteHeim() throws IOException {
        Path heim = Files.createDirectory(wurzel.resolve("heim"));
        Files.createDirectories(elternordner(heim));
        Path echt = stellvertreterEchtesHeim();
        String soll = heim.toString();

        assertTrue(TresorProbe.darfLaufen(soll, soll, echt.toString()), "alles passt");
        assertFalse(TresorProbe.darfLaufen(echt.toString(), soll, echt.toString()), "user.home ist das echte Heim");
        assertFalse(TresorProbe.darfLaufen(null, soll, echt.toString()), "kein user.home");
        assertFalse(TresorProbe.darfLaufen(soll + "x", soll, echt.toString()), "user.home weicht ab");
        assertFalse(TresorProbe.darfLaufen(soll, soll, soll), "erwartet ist das echte Heim");
        assertFalse(TresorProbe.darfLaufen(soll, soll, null), "echtes Heim fehlt");
        assertFalse(TresorProbe.darfLaufen(soll, null, echt.toString()), "erwartetes Heim fehlt");
        assertFalse(TresorProbe.darfLaufen("relativ", "relativ", echt.toString()), "relativ hat keinen Ort");
        assertFalse(TresorProbe.darfLaufen("", "", echt.toString()), "leer hat keinen Ort");
    }

    @Test
    void darfNurLaufen_wennDerWirklicheOrtBestimmbarIst_undNichtDasEchteHeimEnthalten() throws IOException {
        Path heim = Files.createDirectory(wurzel.resolve("heim"));
        Files.createDirectories(elternordner(heim));
        Path echt = stellvertreterEchtesHeim();
        String soll = heim.toString();

        assertTrue(TresorProbe.darfLaufen(soll, soll, wurzel.toString()),
                "der erwartete Ordner liegt UNTER dem echten Heim: erlaubt (Temp-Ordner im Benutzerprofil)");
        Path unter = Files.createDirectory(heim.resolve("unter"));
        assertFalse(TresorProbe.darfLaufen(soll, soll, unter.toString()), "das echte Heim liegt darin: Abbruch");
        assertFalse(TresorProbe.darfLaufen(soll, soll, wurzel.resolve("fehlt").toString()),
                "echtes Heim nicht bestimmbar: Abbruch");
        String fehlt = wurzel.resolve("erwartet-fehlt").toString();
        assertFalse(TresorProbe.darfLaufen(fehlt, fehlt, echt.toString()), "erwartetes Heim nicht bestimmbar: Abbruch");
    }

    @Test
    void elternordner_ohneAppDataBeiEinemDerHeime_ergibtKeinenAlias() throws IOException {
        Path ohne = Files.createDirectory(wurzel.resolve("ohne-appdata"));
        Path echt = stellvertreterEchtesHeim();

        assertFalse(TresorProbe.elternordnerIdentisch(ohne, echt), "erwarteter Elternordner fehlt: kein Alias");
        assertFalse(TresorProbe.elternordnerIdentisch(echt, ohne), "echter Elternordner fehlt: kein Alias");
        assertTrue(TresorProbe.elternordnerIdentisch(echt, echt), "derselbe Ordner ist derselbe Ort");
    }

    @Test
    void verbindungspunktAufAppDataDesEchtenHeims_wirdErkannt_obwohlDieHeimordnerVerschiedenSind()
            throws Exception {
        Assumptions.assumeTrue(windows(), "Verbindungspunkte (mklink /J): nur unter Windows: nicht geprueft");
        Path echt = stellvertreterEchtesHeim();
        Path heim = Files.createDirectory(wurzel.resolve("heim"));
        Path link = heim.resolve("AppData");
        Assumptions.assumeTrue(verbindungspunkt(link, echt.resolve("AppData")),
                "Verbindungspunkt nicht anlegbar: nicht geprueft");
        try {
            assertFalse(TresorProbe.darfLaufen(heim.toString(), heim.toString(), echt.toString()),
                    "AppData im Wegwerf-Heim ist ein Verbindungspunkt auf das AppData des echten Heims: Abbruch");
        } finally {
            verbindungspunktEntfernen(link);
        }
        Files.createDirectories(elternordner(heim));
        assertTrue(TresorProbe.darfLaufen(heim.toString(), heim.toString(), echt.toString()),
                "mit eigenem AppData\\Local darf die Probe laufen");
    }

    @Test
    void verbindungspunktAufLocalDesEchtenHeims_wirdErkannt() throws Exception {
        Assumptions.assumeTrue(windows(), "Verbindungspunkte (mklink /J): nur unter Windows: nicht geprueft");
        Path echt = stellvertreterEchtesHeim();
        Path heim = Files.createDirectory(wurzel.resolve("heim"));
        Files.createDirectory(heim.resolve("AppData"));
        Path link = heim.resolve("AppData").resolve("Local");
        Assumptions.assumeTrue(verbindungspunkt(link, elternordner(echt)),
                "Verbindungspunkt nicht anlegbar: nicht geprueft");
        try {
            assertFalse(TresorProbe.darfLaufen(heim.toString(), heim.toString(), echt.toString()),
                    "Local im Wegwerf-Heim ist ein Verbindungspunkt auf das Local des echten Heims: Abbruch");
        } finally {
            verbindungspunktEntfernen(link);
        }
    }

    // ------------------------------------------------------------------ zweite JVM: Abbruch vor jedem Zugriff

    private ZweiteJvm.Ergebnis starte(ZweiteJvm jvm, List<String> programmArgumente) throws Exception {
        String klassenpfad = ZweiteJvm.klassenpfadDerKlassen(SkillShieldApp.class, TresorProbe.class,
                TresorTestdaten.class, Sitzung.class, Tresor.class, TresorAblage.class, ProfilZustand.class,
                FlatLightLaf.class);
        java.util.ArrayList<String> argumente = new java.util.ArrayList<>(List.of("-cp", klassenpfad,
                TresorProbe.class.getName()));
        argumente.addAll(programmArgumente);
        Path falle = Files.createDirectory(wurzel.resolve("falle-lokal"));
        return jvm.starteGesichert(argumente, Map.of("LOCALAPPDATA", falle.toString(), "APPDATA",
                falle.toString(), "XDG_DATA_HOME", falle.toString()));
    }

    @Test
    void probeBrichtAb_beiFalschemErwartetenPfad_ohneJeZuzugreifen() throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Files.createDirectories(elternordner(jvm.heim()));
        Path echt = stellvertreterEchtesHeim();
        List<String> vorher = inhalt(jvm.heim());

        ZweiteJvm.Ergebnis ergebnis = starte(jvm, List.of(TresorProbe.MODUS_EINRICHTEN,
                wurzel.resolve("anderer-pfad").toString(), echt.toString()));

        assertEquals(TresorProbe.CODE_ABBRUCH, ergebnis.code());
        assertEquals("abbruch\n", ergebnis.standardausgabe().replace("\r\n", "\n"), "festes Wort, nichts sonst");
        assertEquals("", ergebnis.fehlerausgabe());
        assertEquals(vorher, inhalt(jvm.heim()), "im Heimordner wurde nichts angelegt");
        assertEquals(List.of(), inhalt(wurzel.resolve("falle-lokal")), "LOCALAPPDATA bleibt leer");
        assertEquals(List.of(), inhalt(wurzel.resolve("arbeit")), "das Arbeitsverzeichnis bleibt leer");
    }

    @Test
    void probeBrichtAb_wennDerErwarteteOrdnerDasEchteHeimIst_ohneJeZuzugreifen() throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Files.createDirectories(elternordner(jvm.heim()));
        List<String> vorher = inhalt(jvm.heim());

        // das "echte" Heim ist hier der Stellvertreter-Ordner selbst; user.home stimmt mit erwartet ueberein
        ZweiteJvm.Ergebnis ergebnis = starte(jvm, List.of(TresorProbe.MODUS_EINRICHTEN, jvm.heim().toString(),
                jvm.heim().toString()));

        assertEquals(TresorProbe.CODE_ABBRUCH, ergebnis.code());
        assertEquals("abbruch\n", ergebnis.standardausgabe().replace("\r\n", "\n"));
        assertEquals(vorher, inhalt(jvm.heim()), "im Heimordner wurde nichts angelegt");
    }

    @Test
    void probeBrichtAb_beiUnbekanntemModusOderFalscherArgumentzahl() throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Files.createDirectories(elternordner(jvm.heim()));
        Path echt = stellvertreterEchtesHeim();
        List<String> vorher = inhalt(jvm.heim());

        ZweiteJvm.Ergebnis modus = starte(jvm, List.of("anders", jvm.heim().toString(), echt.toString()));

        assertEquals(TresorProbe.CODE_ABBRUCH, modus.code());
        assertEquals("abbruch\n", modus.standardausgabe().replace("\r\n", "\n"));
        assertEquals(vorher, inhalt(jvm.heim()));
    }

    @Test
    void probeBrichtAb_beiVerbindungspunktAufDasAppDataDesEchtenHeims_ohneJeZuzugreifen() throws Exception {
        Assumptions.assumeTrue(windows(), "Verbindungspunkte (mklink /J): nur unter Windows: nicht geprueft");
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Path echt = stellvertreterEchtesHeim();
        Path link = jvm.heim().resolve("AppData");
        Assumptions.assumeTrue(verbindungspunkt(link, echt.resolve("AppData")),
                "Verbindungspunkt nicht anlegbar: nicht geprueft");
        try {
            List<String> vorher = inhalt(echt);

            ZweiteJvm.Ergebnis ergebnis = starte(jvm, List.of(TresorProbe.MODUS_EINRICHTEN,
                    jvm.heim().toString(), echt.toString()));

            assertEquals(TresorProbe.CODE_ABBRUCH, ergebnis.code(), "fester Abbruchcode");
            assertEquals("abbruch\n", ergebnis.standardausgabe().replace("\r\n", "\n"), "festes Wort, nichts sonst");
            assertEquals(vorher, inhalt(echt), "im Stellvertreter des echten Heims wurde nichts angelegt");
        } finally {
            verbindungspunktEntfernen(link);
        }
    }
}
