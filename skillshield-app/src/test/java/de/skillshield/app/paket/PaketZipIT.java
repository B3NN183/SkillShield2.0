package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die ZIP des Pakets, entpackt (installationspaket T-4; AK-1, AK-4, AK-25, AK-35 in der Form A-1, AK-37): Die ZIP
 * {@code target/SkillShield-<Version>.zip} wird in den Ordner {@code Test Ordner (aeoeue)} unter
 * {@code target/hauptprobe/zip} entpackt. Geprueft werden: alle Eintraege liegen unter {@code SkillShield/}, die Namen
 * bestehen nur aus ASCII-Zeichen, es gibt keine Rueckwaertsstriche, keine absoluten Pfade, kein {@code ..}; der
 * entpackte Ordner ist byte-gleich zu {@code target/SkillShield} (Namen, Groessen, SHA-256) und hat keinen Verweis.
 * Dann laeuft {@link PaketLaufzeitProbe} einmal aus dem entpackten Ordner mit der Laufzeit aus dem Paket (Suchpfad nur
 * {@code System32}); danach ist der entpackte Ordner byte-gleich zu vorher, und Heim, Temp und Fallenordner sind leer.
 * Das ist der Ersatz fuer AK-35 (Abweichung A-1 des Plans). Die Groessen und die Dauer des Entpackens stehen in
 * {@code target/hauptprobe/zip-messung.txt} (nur Zahlen, AK-37).
 *
 * <p>Laeuft nur im Lauf {@code jar-tests} nach dem Paketbau; ohne Texterkennung im Paket (Bau ohne Quelle, keine ZIP)
 * "uebersprungen, nicht geprueft". Kein Fenster, kein Zugriff auf den Benutzerordner. Alle Werte sind erfunden.
 */
class PaketZipIT {

    private static List<String> entpacken(Path zip, Path ziel) throws IOException {
        Path wurzel = ziel.toAbsolutePath().normalize();
        List<String> namen = new ArrayList<>();
        try (ZipFile z = new ZipFile(zip.toFile())) {
            for (ZipEntry e : Collections.list(z.entries())) {
                String name = e.getName();
                namen.add(name);
                assertTrue(name.chars().allMatch(c -> c > 31 && c < 127), "Name nur aus ASCII-Zeichen");
                assertTrue(name.startsWith("SkillShield/"), "Eintrag nicht unter SkillShield/: " + name);
                assertFalse(name.contains("\\") || name.contains("..") || name.contains(":") || name.contains("//")
                        || name.matches(".*[*?\"<>|].*"), "unzulaessiges Zeichen im Namen: " + name);
                Path p = wurzel.resolve(name).normalize();
                assertTrue(p.startsWith(wurzel.resolve("SkillShield")), "Eintrag verlaesst den Ordner: " + name);
                if (e.isDirectory()) {
                    Files.createDirectories(p);
                } else {
                    Files.createDirectories(p.getParent());
                    try (InputStream in = z.getInputStream(e)) {
                        Files.copy(in, p);
                    }
                }
            }
        }
        return namen;
    }

    private static void keinVerweis(Path ordner) throws IOException {
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                assertTrue(!a.isSymbolicLink() && !a.isOther() && (a.isDirectory() || a.isRegularFile()),
                        "Verweis im entpackten Ordner: " + p.getFileName());
            }
        }
    }

    private static long groesse(Path ordner) throws IOException {
        long summe = 0;
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.toList()) {
                if (Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) {
                    summe += Files.size(p);
                }
            }
        }
        return summe;
    }

    private static String laengsterPfad(Path ordner) throws IOException {
        String laengster = "";
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.toList()) {
                String relativ = ordner.relativize(p).toString().replace('\\', '/');
                if (relativ.length() > laengster.length()) {
                    laengster = relativ;
                }
            }
        }
        return laengster;
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.MINUTES)
    void zipEntpackt_istByteGleichZumOrdner_dieProbeLaeuftAusDemEntpacktenOrdner_nichtsGeschrieben()
            throws Exception {
        Path paket = PaketLaufzeitIT.paketMitTexterkennung();
        Path target = paket.toAbsolutePath().normalize().getParent();
        String version = Files.readAllLines(paket.resolve("Stand.txt"), StandardCharsets.UTF_8).get(1)
                .substring("Version: ".length());
        Path zip = target.resolve("SkillShield-" + version + ".zip");
        assertTrue(Files.isRegularFile(zip), "die ZIP fehlt neben dem Paketordner (Bau mit Texterkennung)");
        Probenumgebung.Schnappschuss vorherEcht = Probenumgebung.echterBereich();
        // eine nicht vorhandene Quelle: Der Probeordner bleibt leer, die ZIP wird erst hineinentpackt
        try (Probenumgebung umgebung = Probenumgebung.anlegen(target.resolve("zip-quelle"), "zip")) {
            Path probe = umgebung.probeordner();
            assertTrue(probe.getFileName().toString().contains("(") && probe.toString().contains(" "),
                    "der Probeordner hat Leerzeichen und Klammern");

            long start = System.nanoTime();
            List<String> eintraege = entpacken(zip, probe);
            long millis = (System.nanoTime() - start) / 1_000_000L;

            Path entpackt = probe.resolve("SkillShield");
            assertEquals("SkillShield/", eintraege.get(0), "der oberste Ordner steht zuerst");
            assertEquals(List.of("SkillShield"), namenImOrdner(probe), "ein Ordner, keine Streudateien");
            keinVerweis(entpackt);
            assertEquals(PaketLaufzeitIT.inhalt(paket), PaketLaufzeitIT.inhalt(entpackt),
                    "AK-1: der entpackte Ordner ist byte-gleich zu target/SkillShield (Namen, Groessen, SHA-256)");
            String laengster = laengsterPfad(entpackt);
            assertTrue(laengster.length() <= 150, "AK-4: laengster Pfad hat " + laengster.length() + " Zeichen");
            messungSchreiben(target, Files.size(zip), groesse(entpackt), millis, laengster.length(), eintraege.size());

            // AK-35 (A-1): die Probe laeuft aus dem entpackten Ordner mit der Laufzeit aus dem Paket
            Path quellen = PaketLaufzeitIT.quellenAnlegen(umgebung);
            Path bericht = umgebung.ausgaben().resolve("bericht-zip.txt");
            List<String> inhaltVorher = PaketLaufzeitIT.inhalt(entpackt);
            List<String> heimVorher = PaketLaufzeitIT.schnappschuss(umgebung.heim());
            List<String> tempVorher = PaketLaufzeitIT.schnappschuss(umgebung.temp());

            StartketteIT.Lauf lauf = PaketLaufzeitIT.starteProbe(umgebung, entpackt, "zip-dateien",
                    PaketLaufzeitIT.HAUPTKLASSE, List.of("dateien", quellen.toString(), bericht.toString()),
                    Map.of(), List.of());

            assertEquals(0, lauf.code(), "Probe endet mit 0: " + Files.readString(lauf.fehler()));
            assertEquals("", Files.readString(lauf.aus(), StandardCharsets.UTF_8), "AK-26: Standardausgabe leer");
            assertEquals("", Files.readString(lauf.fehler(), StandardCharsets.UTF_8), "AK-26: Fehlerausgabe leer");
            PaketLaufzeitIT.pruefeDateienBericht(PaketLaufzeitIT.bericht(bericht), entpackt);
            assertEquals(inhaltVorher, PaketLaufzeitIT.inhalt(entpackt),
                    "AK-25: der entpackte Ordner ist nach dem Lauf byte-gleich zu vorher");
            assertEquals(heimVorher, PaketLaufzeitIT.schnappschuss(umgebung.heim()), "Heim unveraendert");
            assertEquals(tempVorher, PaketLaufzeitIT.schnappschuss(umgebung.temp()), "Temp unveraendert");
            assertEquals(1, PaketLaufzeitIT.schnappschuss(umgebung.fallenLokal()).size(), "Fallenordner LOCALAPPDATA");
            assertEquals(1, PaketLaufzeitIT.schnappschuss(umgebung.fallenRoaming()).size(), "Fallenordner APPDATA");
            assertFalse(Files.exists(Probenumgebung.tresorordner(umgebung.heim()).resolve("skillshield-tresor.bin")));
        }
        assertEquals(vorherEcht, Probenumgebung.echterBereich(), "der echte Bereich blieb unveraendert");
    }

    private static List<String> namenImOrdner(Path ordner) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    /** Schreibt nur Zahlen nach {@code target/hauptprobe/zip-messung.txt} (AK-37); kein Name, kein Pfad. */
    private static void messungSchreiben(Path target, long zipBytes, long ordnerBytes, long millis, int laenge,
            int eintraege) throws IOException {
        Path ziel = Files.createDirectories(target.resolve("hauptprobe")).resolve("zip-messung.txt");
        Files.writeString(ziel, "zip-bytes=" + zipBytes + "\nentpackt-bytes=" + ordnerBytes + "\nentpacken-ms=" + millis
                + "\nlaengster-pfad-zeichen=" + laenge + "\neintraege=" + eintraege + "\n", StandardCharsets.UTF_8);
    }
}
