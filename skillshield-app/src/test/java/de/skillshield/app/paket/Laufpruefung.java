package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Gemeinsame Pruefungen der Bildschirmlaeufe der Fehlerfaelle und Ersatzpruefungen (einsatzreife T-6; nur Testcode,
 * nicht in der {@code agent.jar}): die Voraussetzungen (Bildschirm, Paket, Windows), das Auswerten der
 * Ergebnisdatei und die Pruefung der Umgebung nach dem Lauf. In allen Meldungen stehen nur Schrittnamen, feste
 * Gruende und Zahlen, nie ein Wert.
 *
 * <p><b>Was "keine Datei entsteht" hier heisst (Nutzerentscheidung zu T-5):</b> Auf diesem Rechner legt der
 * Grafiktreiber beim Oeffnen eines Fensters eigene Dateien im umgelenkten {@code LOCALAPPDATA} an
 * ({@code AppData/Local/AMD/DX9Cache}). Gemeint ist deshalb die Spur des Programms: der Tresorordner des Probeheims
 * und die Dateien des Probeordners. Fremde neue Dateien werden nicht uebergangen: Sie werden gezaehlt (die Zahl
 * steht in der Ausgabe) und wie alle anderen Dateien in der Klartextsuche (Pflichtwerte und gemerkte Begriffe,
 * UTF-8 und UTF-16) durchsucht.
 *
 * <p>Bewusste Wiederholung: Teile von {@link #umgebung} (Paketdateien byte-gleich, Dateiliste des Probeordners,
 * Absturzprotokoll, Klartextsuche) wiederholen {@code HauptprobeIT.pruefeUmgebung}, weil jene Methode nach der
 * Entscheidung des Nutzers zu T-5 unveraendert bleiben muss; der Unterschied ist die Behandlung fremder Dateien.
 */
final class Laufpruefung {

    private static final String TRESORDATEI = "skillshield-tresor.bin";

    private Laufpruefung() {
    }

    // ------------------------------------------------------------------ Voraussetzungen

    /** Ohne Bildschirm, ohne Paket oder ausserhalb von Windows ist der Test uebersprungen, nie bestanden (AK-21). */
    static void voraussetzungen() {
        assumeTrue(System.getProperty("skillshield.paket") != null && System.getProperty("skillshield.jar") != null
                && System.getProperty("skillshield.testclasses") != null,
                "nur im Lauf jar-tests nach package (Systemeigenschaften fehlen)");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "SkillShield.cmd laeuft nur unter Windows");
        assumeFalse(GraphicsEnvironment.isHeadless(), "kein Bildschirm: nicht geprueft (-Dui.headless=false)");
    }

    static Path paket() {
        return Path.of(System.getProperty("skillshield.paket"));
    }

    /** Legt die Umgebung an und macht den Kontrollschritt mit den Optionen der direkten Starts (AK-19). */
    static Probenumgebung vorbereiten(String name) throws IOException, InterruptedException {
        assertTrue(Files.isDirectory(paket()), "Auslieferungsordner fehlt (paket-bauen nicht gelaufen)");
        Probenumgebung umgebung = Probenumgebung.anlegen(paket(), name);
        Probestart.kontrollschrittDirekt(umgebung);
        return umgebung;
    }

    // ------------------------------------------------------------------ Ergebnisdatei

    /**
     * Wertet die Zeilen der Ergebnisdatei aus: Heim und Agent geladen, kein Fehler, jeder Schritt des Szenarios ist
     * {@code ok} oder (nur wenn erlaubt) {@code nicht-geprueft}, am Ende {@code ok ende}.
     *
     * @param nichtGeprueftErlaubt die Schritte, die das Fenster nicht zulassen muss (Fokusrahmen, Alt-Kuerzel)
     * @return die Schritte, die tatsaechlich als nicht geprueft gemeldet wurden
     */
    static Set<String> ergebnis(Szenario s, List<String> z, Set<String> nichtGeprueftErlaubt) {
        assertTrue(z.size() >= 3, s + ": zu wenige Zeilen: " + z);
        assertEquals("ok heim", z.get(0), s + ": " + z);
        assertEquals("ok geladen", z.get(1), s + ": " + z);
        assertTrue(z.stream().noneMatch(l -> l.startsWith("fehler") || l.startsWith("abbruch")),
                s + ": Fehler in den Schritten: " + z);
        Set<String> nicht = nichtGepruefteSchritte(z);
        assertTrue(nichtGeprueftErlaubt.containsAll(nicht), s + ": nicht geprueft ohne Erlaubnis: " + nicht);
        for (String name : s.schritte()) {
            assertTrue(z.contains("ok " + name) || nicht.contains(name), s + ": Schritt fehlt oder nicht bestanden: "
                    + name + "; Schritte: " + z);
        }
        assertEquals("ok ende", z.get(z.size() - 1), s + ": Ende fehlt; Schritte: " + z);
        return nicht;
    }

    /** Die Schrittnamen der Zeilen {@code nicht-geprueft <schritt>: <Grund>}. */
    static Set<String> nichtGepruefteSchritte(List<String> zeilen) {
        Set<String> schritte = new HashSet<>();
        String anfang = "nicht-geprueft ";
        for (String zeile : zeilen) {
            if (zeile.startsWith(anfang)) {
                int ende = zeile.indexOf(':');
                schritte.add(zeile.substring(anfang.length(), ende < 0 ? zeile.length() : ende));
            }
        }
        return schritte;
    }

    // ------------------------------------------------------------------ Umgebung nach dem Lauf

    /** Die Werte, die in keiner neuen Datei vorkommen duerfen: Pflichtwerte (AK-26) und gemerkte Begriffe. */
    static List<String> pflichtwerteUndGemerkte() {
        List<String> werte = new ArrayList<>(ReferenzTicketStand.PFLICHT_SCHUTZ);
        werte.addAll(ReferenzTicketStand.GEMERKT);
        return werte;
    }

    /**
     * Prueft die Umgebung nach dem Lauf: Die Dateien des Pakets im Probeordner sind byte-gleich, im Probeordner liegen
     * nur sie und {@code zusaetzlich}; im Tresorordner liegen genau die erwarteten Dateien (keine Zwischendatei); kein
     * Absturzprotokoll; kein Wert aus der Pflichtliste in einer Datei von Probeordner, Temp, Ausgaben, Heim und
     * Fallenordnern (UTF-8 und UTF-16). Fremde Dateien (Treiber) werden gezaehlt und mit durchsucht.
     *
     * @param zusaetzlich      Namen weiterer Dateien im Probeordner (etwa ein Profil des Tests)
     * @param tresordateiNamen die Namen der Dateien, die im Tresorordner liegen duerfen und muessen
     */
    static void umgebung(Probenumgebung u, Set<String> zusaetzlich, List<String> tresordateiNamen)
            throws IOException {
        String name = u.wurzel().getFileName().toString();
        Set<String> erwartet = new HashSet<>(zusaetzlich);
        try (Stream<Path> dateien = Files.list(paket())) {
            for (Path datei : dateien.filter(Files::isRegularFile).toList()) {
                String dateiname = datei.getFileName().toString();
                erwartet.add(dateiname);
                Path kopie = u.probeordner().resolve(dateiname);
                assertTrue(Files.isRegularFile(kopie) && Files.mismatch(datei, kopie) == -1L,
                        name + ": Paketdatei veraendert oder fehlt: " + dateiname);
            }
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

        Path tresorordner = Probenumgebung.tresorordner(u.heim());
        List<String> imTresorordner = List.of();
        if (Files.exists(tresorordner)) {
            try (Stream<Path> baum = Files.walk(tresorordner)) {
                imTresorordner = baum.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).sorted()
                        .toList();
            }
        }
        assertEquals(tresordateiNamen.stream().sorted().toList(), imTresorordner, name + ": Dateien im Tresorordner");

        try (Stream<Path> baum = Files.walk(u.wurzel())) {
            long abstuerze = baum.filter(p -> !p.startsWith(u.probeordner().resolve("laufzeit")))
                    .filter(p -> p.getFileName().toString().startsWith("hs_err")).count();
            assertEquals(0, abstuerze, name + ": Absturzprotokoll gefunden");
        }

        long fremde = fremdeDateien(u, tresorordner);
        System.out.println("HINWEIS " + name + ": fremde Dateien im Wegwerf-Heim und in den Fallenordnern: " + fremde
                + " (werden in der Klartextsuche mit durchsucht)");
        List<String> werte = pflichtwerteUndGemerkte();
        for (Path ordner : List.of(u.probeordner(), u.temp(), u.ausgaben(), u.heim(), u.fallenLokal(),
                u.fallenRoaming())) {
            Set<String> bekannt = ordner.equals(u.probeordner()) ? new HashSet<>(erwartet) : Set.of();
            assertEquals(0, Klartextsuche.dateienMitTreffern(ordner, werte, bekannt),
                    name + ": Dateien mit Klartext unter " + ordner.getFileName());
        }
    }

    /** Zahl der Dateien im Heim ausserhalb des Tresorordners und in den Fallenordnern (fremde Spuren, Treiber). */
    private static long fremdeDateien(Probenumgebung u, Path tresorordner) throws IOException {
        long zahl = 0;
        for (Path wurzel : List.of(u.heim(), u.fallenLokal(), u.fallenRoaming())) {
            try (Stream<Path> baum = Files.walk(wurzel)) {
                zahl += baum.filter(Files::isRegularFile).filter(p -> !p.startsWith(tresorordner)).count();
            }
        }
        return zahl;
    }

    // ------------------------------------------------------------------ Zwischenablage

    /** Die Zwischenablage des Rechners enthaelt keinen Text mehr (AK-29 (4)). */
    static boolean zwischenablageLeer() throws InterruptedException {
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
            } catch (java.awt.datatransfer.UnsupportedFlavorException | IOException e) {
                return true;
            }
        }
        throw new AssertionError("Zwischenablage nicht lesbar");
    }

    /** Leert die Zwischenablage des Rechners (ohne ihren Inhalt zu lesen oder auszugeben). */
    static void zwischenablageLeeren() throws InterruptedException {
        Clipboard zwischenablage = Toolkit.getDefaultToolkit().getSystemClipboard();
        for (int versuch = 0; versuch < 20; versuch++) {
            try {
                zwischenablage.setContents(new StringSelection(""), null);
                return;
            } catch (IllegalStateException gesperrt) {
                Thread.sleep(100);
            }
        }
    }

    /** Der Name der Tresordatei (fuer die Erwartung der Tests). */
    static String tresordateiName() {
        return TRESORDATEI;
    }
}
