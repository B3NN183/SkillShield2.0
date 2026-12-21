package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.Timeout;

/**
 * Die Hauptprobe am ausgelieferten Paket (einsatzreife T-5, AK-13, AK-18 bis AK-31, AK-48, AK-50): Das Programm aus
 * dem Paket ({@code target/SkillShield}, kopiert in den Ordner {@code Test Ordner} mit Leerzeichen und Umlauten)
 * startet in einer zweiten JVM mit echtem Fenster; ein Probe-Agent aus dem Testcode ({@code ProbeAgent},
 * {@code Szenarien}) bedient es am erfundenen Referenz-Ticket. Das Produkt hat dafuer keinen Schalter und keinen
 * Kanal. Die Tests laufen der Reihe nach: Kontrollschritt, {@code HAUPTWEG} (ueber {@code SkillShield.cmd} mit dem
 * Laufzeitbild), {@code NEUSTART}, {@code OHNE_TRESOR_KNOPF}, {@code OHNE_TRESOR_ESC}, {@code BEISPIELPROFIL},
 * dann die Pruefung nach allen Szenarien (AK-31).
 *
 * <p><b>Ohne Bildschirm ist jeder Test "uebersprungen", nie "bestanden" (AK-21).</b> Mit Bildschirm
 * ({@code -Dui.headless=false}) erscheinen Fenster; der Rechner darf waehrenddessen nicht bedient werden, die
 * Windows-Zwischenablage wird mit dem erfundenen Ticket ueberschrieben und am Ende des Laufs geleert. Der Lauf
 * braucht etwa 5 bis 10 Minuten. In allen Meldungen stehen nur Schrittnamen, feste Gruende und Zahlen, nie ein Wert.
 *
 * <p>Alle Dateien liegen unter {@code target/hauptprobe}; sie bleiben nach dem Lauf zur Fehlersuche liegen
 * ({@code mvn clean} entfernt sie). Der echte Benutzerbereich ({@code %LOCALAPPDATA%\SkillShield}) wird nur als
 * Metadaten-Schnappschuss vor und nach dem Lauf verglichen (AK-19).
 */
// Die 60 Sekunden der Klasse verlangt der Waechter BildschirmZeitgrenzeTest (T-2). Jede Testmethode ueberschreibt sie
// mit 15 Minuten (Plan OF-10: Szenario 5 Minuten, Methode hoechstens 15); eine neue Methode ohne Wert erbt 60 s.
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class HauptprobeIT {

    /** Zeitgrenze je Prozess der zweiten JVM (das Szenario hat 5 Minuten, dazu Reserve fuer den Start). */
    private static final Duration FRIST = Probestart.FRIST_SZENARIO;

    private static Probenumgebung haupt;
    private static Probenumgebung profil;
    private static Path bild;
    private static Probenumgebung.Schnappschuss echtVorher;
    private static boolean hauptwegOk;
    private static boolean neustartOk;
    private static boolean ohneKnopfOk;
    private static boolean ohneEscOk;
    private static boolean beispielprofilOk;

    // ------------------------------------------------------------------ Voraussetzungen

    /** Ohne Bildschirm, ohne Paket oder ausserhalb von Windows ist der Test uebersprungen (AK-21). */
    private static void voraussetzungen() {
        assumeTrue(System.getProperty("skillshield.paket") != null && System.getProperty("skillshield.jar") != null
                && System.getProperty("skillshield.testclasses") != null,
                "nur im Lauf jar-tests nach package (Systemeigenschaften fehlen)");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "SkillShield.cmd laeuft nur unter Windows");
        assumeFalse(GraphicsEnvironment.isHeadless(), "kein Bildschirm: nicht geprueft (-Dui.headless=false)");
    }

    private static Path paket() {
        return Path.of(System.getProperty("skillshield.paket"));
    }

    /** Legt die Umgebungen an, baut das Laufzeitbild und macht den Kontrollschritt (einmal, vor dem ersten Schritt). */
    private static synchronized void initialisieren() throws Exception {
        if (haupt != null) {
            return;
        }
        assertTrue(Files.isDirectory(paket()), "Auslieferungsordner fehlt (paket-bauen nicht gelaufen)");
        assertTrue(Laufzeitbild.moeglich(), "jlink oder jmods fehlen in diesem JDK");
        echtVorher = Probenumgebung.echterBereich();
        Probenumgebung h = Probenumgebung.anlegen(paket(), "hauptweg");
        Probenumgebung p = Probenumgebung.anlegen(paket(), "beispielprofil");
        assertTrue(h.leerzeichenfrei(), "Pfad der Probe enthaelt Leerzeichen (jlink --add-options)");
        Path profilDatei = p.probeordner().resolve("Beispiel-Profil.txt");
        assertTrue(Files.isRegularFile(profilDatei), "Beispiel-Profil.txt fehlt im Paket");
        Files.copy(profilDatei, p.probeordner().resolve("skillshield-profil.txt"));
        Path neuesBild = Probestart.bildBauen(h);
        // Kontrollschritt (AK-19): Bricht ab, wenn der Tresor nicht im Wegwerf-Heim landet oder der echte Bereich
        // sich aendert; die Hauptprobe beginnt erst danach.
        Probestart.kontrollschrittMitBild(h, neuesBild);
        Probestart.kontrollschrittDirekt(h);
        Probestart.kontrollschrittDirekt(p);
        bild = neuesBild;
        profil = p;
        haupt = h;
    }

    private static void bereit() throws Exception {
        voraussetzungen();
        initialisieren();
        assertNotNull(haupt, "Umgebung nicht angelegt");
    }

    // ------------------------------------------------------------------ Pruefungen

    /** Gemeinsame Erwartung an die Ergebnisdatei eines Szenarios (nur Schrittnamen, nie ein Wert). */
    private static void pruefeSzenario(Szenario s, List<String> z) {
        assertTrue(z.size() >= 3, s + ": zu wenige Zeilen: " + z);
        assertEquals("ok heim", z.get(0), s + ": " + z);
        assertEquals("ok geladen", z.get(1), s + ": " + z);
        assertFalse(Protokoll.hatMangel(z), s + ": Mangel in den Schritten: " + z);
        for (String name : s.schritte()) {
            assertTrue(z.contains("ok " + name), s + ": Schritt fehlt oder nicht bestanden: " + name
                    + "; Schritte: " + z);
        }
        assertEquals("ok ende", z.get(z.size() - 1), s + ": Ende fehlt; Schritte: " + z);
    }

    /** Die Zwischenablage des Rechners enthaelt keinen Text mehr (AK-29 (4)). */
    private static boolean zwischenablageLeer() throws Exception {
        Clipboard zwischenablage = Toolkit.getDefaultToolkit().getSystemClipboard();
        for (int versuch = 0; versuch < 20; versuch++) {
            try {
                if (!zwischenablage.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                    return true;
                }
                Object daten = zwischenablage.getData(DataFlavor.stringFlavor);
                return !(daten instanceof String text) || text.isEmpty();
            } catch (IllegalStateException gesperrt) {
                Thread.sleep(100);
            }
        }
        throw new AssertionError("Zwischenablage nicht lesbar");
    }

    private static List<String> pflichtwerteUndGemerkte() {
        List<String> werte = new ArrayList<>(ReferenzTicketStand.PFLICHT_SCHUTZ);
        werte.addAll(ReferenzTicketStand.GEMERKT);
        return werte;
    }

    // ------------------------------------------------------------------ die Szenarien

    /** AK-19: Der Kontrollschritt lief vor dem ersten Schritt (in {@link #initialisieren()}). */
    @Test
    @Order(1)
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void kontrollschritt_vorDemErstenSchritt_tresorImProbeheim_echterBereichUnveraendert() throws Exception {
        bereit();
        assertFalse(Files.exists(haupt.tresordatei()), "nach dem Kontrollschritt ist das Probeheim leer");
        assertEquals(echtVorher, Probenumgebung.echterBereich(), "echter Bereich nach dem Kontrollschritt");
        assertTrue(Files.isDirectory(bild), "Laufzeitbild gebaut");
    }

    /** AK-18, AK-22 bis AK-28, AK-29 (1) bis (3), AK-30 (Teil 1), AK-26 a, AK-27 a, AK-48: Start ueber das Skript. */
    @Test
    @Order(2)
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void hauptweg_ueberSkriptCmdAusDemOrdnerMitUmlauten_amReferenzTicket() throws Exception {
        bereit();
        assertTrue(haupt.probeordner().getFileName().toString().contains(" "), "Probeordner hat ein Leerzeichen");
        Probestart.Ergebnis e = Probestart.ueberStartskript(haupt, bild, Szenario.HAUPTWEG, FRIST);
        List<String> z = e.schritte();
        hauptwegOk = false;

        pruefeSzenario(Szenario.HAUPTWEG, z);
        assertEquals(0, e.code(), "Rueckgabewert des Skripts (es loest die javaw ab); Schritte: " + z);
        assertTrue(z.contains("ok bild"), "Das Programm laeuft mit der Java-Laufzeit des Bildes; Schritte: " + z);
        assertTrue(z.contains("ok launcher-javaw"), "Das Skript startet javaw; Schritte: " + z);
        assertTrue(Files.isRegularFile(haupt.tresordatei()), "Die Tresordatei liegt im Probeheim (AK-19, AK-29 (3))");
        assertTrue(zwischenablageLeer(), "AK-29 (4): Die Zwischenablage ist nach Beenden leer");
        hauptwegOk = true;
    }

    /** AK-29 (3) bis (6), AK-30: Neustart mit Tresordatei, direkter Start, Rueckgabewert 0. */
    @Test
    @Order(3)
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void neustart_direkt_falschesUndRichtigesPasswort_begriffWirkt_entfernen_rueckgabewert0() throws Exception {
        bereit();
        assertTrue(hauptwegOk, "Voraussetzung: HAUPTWEG bestanden");
        byte[] vorher = Files.readAllBytes(haupt.tresordatei());
        Probestart.Ergebnis e = Probestart.direkt(haupt, Szenario.NEUSTART, List.of(), FRIST);

        pruefeSzenario(Szenario.NEUSTART, e.schritte());
        assertEquals(0, e.code(), "AK-29 (4): Rueckgabewert 0; Schritte: " + e.schritte());
        assertTrue(Files.isRegularFile(haupt.tresordatei()), "Tresordatei besteht weiter");
        assertFalse(Arrays.equals(vorher, Files.readAllBytes(haupt.tresordatei())),
                "Entfernen des Begriffs hat die Tresordatei veraendert");
        assertTrue(zwischenablageLeer(), "AK-29 (4): Die Zwischenablage ist nach Beenden leer");
        neustartOk = true;
    }

    /** AK-29 (7): "Ohne Tresor fortfahren" per Knopf; die Tresordatei bleibt byte-gleich. */
    @Test
    @Order(4)
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void ohneTresorFortfahren_perKnopf_scanOhneEigeneBegriffe_dateiByteGleich() throws Exception {
        bereit();
        assertTrue(neustartOk, "Voraussetzung: NEUSTART bestanden");
        byte[] vorher = Files.readAllBytes(haupt.tresordatei());
        Probestart.Ergebnis e = Probestart.direkt(haupt, Szenario.OHNE_TRESOR_KNOPF, List.of(), FRIST);

        pruefeSzenario(Szenario.OHNE_TRESOR_KNOPF, e.schritte());
        assertEquals(0, e.code(), "Rueckgabewert 0; Schritte: " + e.schritte());
        assertArrayEquals(vorher, Files.readAllBytes(haupt.tresordatei()), "Tresordatei byte-gleich");
        assertTrue(zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        ohneKnopfOk = true;
    }

    /** AK-29 (7): "Ohne Tresor fortfahren" mit Esc. */
    @Test
    @Order(5)
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void ohneTresorFortfahren_mitEsc_scanOhneEigeneBegriffe_dateiByteGleich() throws Exception {
        bereit();
        assertTrue(ohneKnopfOk, "Voraussetzung: OHNE_TRESOR_KNOPF bestanden");
        byte[] vorher = Files.readAllBytes(haupt.tresordatei());
        Probestart.Ergebnis e = Probestart.direkt(haupt, Szenario.OHNE_TRESOR_ESC, List.of(), FRIST);

        pruefeSzenario(Szenario.OHNE_TRESOR_ESC, e.schritte());
        assertEquals(0, e.code(), "Rueckgabewert 0; Schritte: " + e.schritte());
        assertArrayEquals(vorher, Files.readAllBytes(haupt.tresordatei()), "Tresordatei byte-gleich");
        assertTrue(zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        ohneEscOk = true;
    }

    /** AK-13 im Fenster, AK-26 b, AK-27 b, AK-48, AK-50: das Beispielprofil aus dem Paket als aktives Profil. */
    @Test
    @Order(6)
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void beispielprofil_ausDemPaket_fundlisteHandarbeitFachbegriffeRoundtrip() throws Exception {
        bereit();
        Probestart.Ergebnis e = Probestart.direkt(profil, Szenario.BEISPIELPROFIL, List.of(), FRIST);

        pruefeSzenario(Szenario.BEISPIELPROFIL, e.schritte());
        assertEquals(0, e.code(), "Rueckgabewert 0; Schritte: " + e.schritte());
        assertTrue(zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        beispielprofilOk = true;
    }

    // ------------------------------------------------------------------ AK-31, AK-19

    /** Nach allen Szenarien: kein Klartext ausserhalb, nur die Tresordatei neu, Paket und echter Bereich gleich. */
    @Test
    @Order(7)
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void nachAllenSzenarien_keinKlartextAusserhalb_nurDieTresordateiNeu_paketUndEchterBereichUnveraendert()
            throws Exception {
        bereit();
        assertTrue(hauptwegOk && neustartOk && ohneKnopfOk && ohneEscOk && beispielprofilOk,
                "Voraussetzung: alle Szenarien bestanden");
        pruefeUmgebung(haupt, false, true);
        pruefeUmgebung(profil, true, false);
        assertEquals(echtVorher, Probenumgebung.echterBereich(), "AK-19: echter Bereich nach dem Lauf unveraendert");
    }

    /**
     * Nach dem Lauf, auch nach einem Fehlschlag: Der echte Bereich ist unveraendert (nur Zahlen in der Meldung), und
     * die Zwischenablage des Rechners wird geleert (ohne ihren Inhalt zu lesen oder auszugeben).
     */
    @AfterAll
    static void aufraeumen() throws Exception {
        try {
            // Die Zwischenablage nur anfassen, wenn der Lauf mit Bildschirm begonnen hat (haupt ist dann gesetzt;
            // im normalen Build ohne Bildschirm bleibt sie unberuehrt).
            if (haupt != null) {
                Clipboard zwischenablage = Toolkit.getDefaultToolkit().getSystemClipboard();
                for (int versuch = 0; versuch < 20; versuch++) {
                    try {
                        zwischenablage.setContents(new StringSelection(""), null);
                        break;
                    } catch (IllegalStateException gesperrt) {
                        Thread.sleep(100);
                    }
                }
            }
        } finally {
            // Der echte Bereich wird verglichen, sobald es einen Schnappschuss gibt (auch wenn der Aufbau scheiterte).
            if (echtVorher != null) {
                assertEquals(echtVorher, Probenumgebung.echterBereich(), "AK-19: echter Bereich nach dem Lauf");
            }
        }
    }

    private static void pruefeUmgebung(Probenumgebung u, boolean mitProfil, boolean mitTresor) throws IOException {
        String name = u.wurzel().getFileName().toString();
        // Der Probeordner: genau die Dateien des Pakets (byte-gleich), beim Beispielprofil dazu das aktive Profil.
        List<String> erwartet = new ArrayList<>();
        try (Stream<Path> dateien = Files.list(paket())) {
            for (Path datei : dateien.filter(Files::isRegularFile).toList()) {
                String dateiname = datei.getFileName().toString();
                erwartet.add(dateiname);
                Path kopie = u.probeordner().resolve(dateiname);
                assertTrue(Files.isRegularFile(kopie) && Files.mismatch(datei, kopie) == -1L,
                        name + ": Paketdatei veraendert oder fehlt: " + dateiname);
            }
        }
        if (mitProfil) {
            erwartet.add("skillshield-profil.txt");
            assertTrue(Files.mismatch(u.probeordner().resolve("Beispiel-Profil.txt"),
                    u.probeordner().resolve("skillshield-profil.txt")) == -1L,
                    name + ": das aktive Profil ist nicht die Kopie des Beispielprofils");
        }
        // Das Laufzeitbild liegt im Probeordner neben dem Skript (installationspaket T-2).
        if (Files.isDirectory(u.probeordner().resolve("laufzeit"))) {
            erwartet.add("laufzeit");
        }
        List<String> ist;
        try (Stream<Path> dateien = Files.list(u.probeordner())) {
            ist = dateien.map(p -> p.getFileName().toString()).sorted().toList();
        }
        assertEquals(erwartet.stream().sorted().toList(), ist, name + ": Dateien im Probeordner");

        // Das Heim: nur die Tresordatei (und ihre Ordner); keine Zwischendatei.
        List<String> imHeim;
        try (Stream<Path> baum = Files.walk(u.heim())) {
            imHeim = baum.filter(Files::isRegularFile).map(p -> u.heim().relativize(p).toString().replace('\\', '/'))
                    .sorted().toList();
        }
        List<String> imHeimErwartet = mitTresor ? List.of("AppData/Local/SkillShield/skillshield-tresor.bin")
                : List.of();
        assertEquals(imHeimErwartet, imHeim, name + ": Dateien im Wegwerf-Heim");

        // Die Fallenordner bleiben leer, kein Absturzprotokoll irgendwo.
        for (Path falle : List.of(u.fallenLokal(), u.fallenRoaming())) {
            try (Stream<Path> baum = Files.walk(falle)) {
                assertEquals(0, baum.filter(p -> !p.equals(falle)).count(), name + ": Fallenordner nicht leer");
            }
        }
        try (Stream<Path> baum = Files.walk(u.wurzel())) {
            long abstuerze = baum.filter(p -> !p.startsWith(u.probeordner().resolve("laufzeit")))
                    .filter(p -> p.getFileName().toString().startsWith("hs_err")).count();
            assertEquals(0, abstuerze, name + ": Absturzprotokoll gefunden");
        }

        // Kein Wert der Pflichtliste in einer neuen Datei von Probeordner, Temp, Ausgaben (Standard- und Fehlerausgabe,
        // Ergebnisdateien) oder Heim, in UTF-8 und UTF-16; die Meldung nennt nur die Zahl der Dateien. Die Dateien des
        // Pakets (und die Profilkopie) sind oben auf Byte-Gleichheit geprueft; sie enthalten erfundene Namen.
        List<String> werte = pflichtwerteUndGemerkte();
        for (Path ordner : List.of(u.probeordner(), u.temp(), u.ausgaben(), u.heim())) {
            // Namen werden nur im Probeordner uebergangen; in Temp, Ausgaben und Heim zaehlt jede Datei.
            Set<String> bekannt = ordner.equals(u.probeordner()) ? new HashSet<>(erwartet) : Set.of();
            assertEquals(0, Klartextsuche.dateienMitTreffern(ordner, werte, bekannt),
                    name + ": Dateien mit Klartext unter " + ordner.getFileName());
        }
    }
}
