package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die Ersatzpruefungen fuer das, was bisher nur ein Mensch ansehen konnte (einsatzreife T-6, Punkt 6 der Maengelliste):
 * Das Programm aus dem Paket startet in einer zweiten JVM mit echtem Fenster; der Probe-Agent ({@code Szenarien})
 * misst im echten Fenster.
 * <ul>
 *   <li>{@code ERSATZ} (100 Prozent): AK-33 (Lage der Rueckfrage zum Entfernen, Standard- und Mindestgroesse des
 *       Dialogs), AK-34 (jeder Zustand der Statusleiste bei Mindestgroesse des Fensters), AK-35 (Fokusrahmen jedes
 *       Elements der Tab-Folge), AK-36 (Alt-Kuerzel), AK-44 (Hinweis in Bereich 3).</li>
 *   <li>{@code ERSATZ_SKALIERT} (125 und 150 Prozent, direkte Starts mit {@code -Dsun.java2d.uiScale}): AK-34 und AK-44
 *       bei der Mindestgroesse des Fensters.</li>
 * </ul>
 * Der Fokusrahmen und die Alt-Kuerzel brauchen ein aktives Fenster. Wird es nicht aktiv, steht der Schritt als
 * "nicht geprueft" in der Ergebnisdatei und der Test endet als uebersprungen (nach allen uebrigen Pruefungen), nie als
 * bestanden.
 *
 * <p><b>Nicht geprueft, weil nur ein Mensch es beurteilt oder das System es nicht zulaesst:</b> ob der Fokusrahmen fuer
 * einen Menschen deutlich genug ist (AK-35); dass Windows die Unterstreichung der Kuerzel erst nach Alt zeigt (AK-36);
 * AK-37 (Datentraeger voll am echten Ziel, braucht Administratorrechte) und AK-38 (symbolische Links, wenn sie sich
 * nicht anlegen lassen) stehen als eigene uebersprungene Tests.
 *
 * <p><b>Ohne Bildschirm ist jeder Test mit Fenster "uebersprungen", nie "bestanden" (AK-21).</b> Mit Bildschirm
 * ({@code -Dui.headless=false}) erscheinen Fenster; der Rechner darf waehrenddessen nicht bedient werden, die Windows-
 * Zwischenablage wird mit erfundenem Text ueberschrieben und am Ende geleert. Der Lauf braucht etwa 4 bis 8
 * Minuten; bei 125 und 150 Prozent ist das Fenster am Mindestmass 900 mal 640 (mal Skalierung gross).
 */
// Die 60 Sekunden der Klasse verlangt der Waechter BildschirmZeitgrenzeTest (T-2). Jede Testmethode ueberschreibt sie
// mit 15 Minuten (Plan OF-10: Szenario 5 Minuten, Methode hoechstens 15); eine neue Methode ohne Wert erbt 60 s.
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ErsatzpruefungenIT {

    private static final Duration FRIST = Probestart.FRIST_SZENARIO;
    private static final Path QUELLE_ATTRAPPE = Path.of("..", "skillshield-io", "src", "test", "java", "de",
            "skillshield", "io", "TresorSchreibstelleTest.java");

    /** Nach dem Lauf, auch nach einem Fehlschlag: Die Zwischenablage des Rechners wird geleert (ohne Auslesen). */
    @AfterAll
    static void zwischenablageLeeren() throws InterruptedException {
        if (System.getProperty("skillshield.paket") != null && !GraphicsEnvironment.isHeadless()) {
            Laufpruefung.zwischenablageLeeren();
        }
    }

    /** AK-33, AK-34, AK-35, AK-36, AK-44 bei 100 Prozent. */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void ersatz_100Prozent_rueckfrageLage_statuszeile_fokusrahmen_altKuerzel_hinweis() throws Exception {
        Laufpruefung.voraussetzungen();
        Probenumgebung.Schnappschuss echt = Probenumgebung.echterBereich();
        Probenumgebung u = Laufpruefung.vorbereiten("ersatz");

        Probestart.Ergebnis e = Probestart.direkt(u, Szenario.ERSATZ, List.of(), FRIST);

        Set<String> nicht = Laufpruefung.ergebnis(Szenario.ERSATZ, e.schritte(),
                Set.of("fokusrahmen", "alt-kuerzel-ausloesen"));
        assertEquals(0, e.code(), "Rueckgabewert 0; Schritte: " + e.schritte());
        Laufpruefung.umgebung(u, Set.of(), List.of(Laufpruefung.tresordateiName()));
        assertTrue(Laufpruefung.zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        assertEquals(echt, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
        assumeTrue(nicht.isEmpty(), "nicht geprueft: " + nicht + " (das Fenster wurde nicht aktiv)");
    }

    /** AK-34 und AK-44 bei Skalierung 125 Prozent. */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void ersatzSkaliert_125Prozent_statuszeileUndHinweisBeiMindestgroesse() throws Exception {
        skaliert("1.25", "ersatz-125");
    }

    /** AK-34 und AK-44 bei Skalierung 150 Prozent. */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void ersatzSkaliert_150Prozent_statuszeileUndHinweisBeiMindestgroesse() throws Exception {
        skaliert("1.5", "ersatz-150");
    }

    private static void skaliert(String faktor, String name) throws Exception {
        Laufpruefung.voraussetzungen();
        Probenumgebung.Schnappschuss echt = Probenumgebung.echterBereich();
        Probenumgebung u = Laufpruefung.vorbereiten(name);

        Probestart.Ergebnis e = Probestart.direkt(u, Szenario.ERSATZ_SKALIERT,
                List.of("-Dsun.java2d.uiScale=" + faktor), FRIST);

        Laufpruefung.ergebnis(Szenario.ERSATZ_SKALIERT, e.schritte(), Set.of());
        assertEquals(0, e.code(), "Rueckgabewert 0 bei Skalierung " + faktor + "; Schritte: " + e.schritte());
        Laufpruefung.umgebung(u, Set.of(), List.of());
        assertTrue(Laufpruefung.zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        assertEquals(echt, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
    }

    /**
     * AK-37 nicht geprueft: Ein echtes volles Ziel braucht ein virtuelles Laufwerk oder ein Kontingent, beides nur mit
     * Administratorrechten. Der Fehlerweg "Datentraeger voll" ist mit einer Attrappe getestet
     * ({@code TresorSchreibstelleTest}); dass dieser Fall dort steht, belegt der Test vor dem Ausweisen.
     */
    @Test
    @Disabled("nicht geprueft (AK-37): volles Ziel nur mit Administratorrechten; Fehlerweg nur mit Attrappe")
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void datentraegerVoll_nurMitAttrappe_nichtGeprueft() {
        // bewusst leer: ausgewiesen als uebersprungen, nie als bestanden
    }

    /** Die Attrappe fuer AK-37 gibt es und sie nennt den Fall (damit das Ausweisen als "nur Attrappe" stimmt). */
    @Test
    void datentraegerVoll_dieAttrappeNenntDenFall() throws IOException {
        String quelle = Files.readString(QUELLE_ATTRAPPE, StandardCharsets.UTF_8);
        assertTrue(quelle.contains("Datentraeger voll"), "TresorSchreibstelleTest nennt den Fall Datentraeger voll");
    }

    /**
     * AK-38: Die 10 io-Tests zu symbolischen Links laufen nur, wo sich Links anlegen lassen. Dieser Test weist nur
     * aus, ob das auf diesem Rechner geht: Er legt einen Link an. Gelingt das nicht (Entwicklermodus aus, kein
     * Sonderrecht), sind die 10 Tests "nicht geprueft" und dieser Test ist uebersprungen, mit der Zahl im Grund; er
     * prueft die 10 Tests nicht selbst. Der Ordner liegt unter {@code target/hauptprobe} (nie im echten Temp-Ordner)
     * und wird ohne Verweisen zu folgen geloescht.
     */
    @Test
    void symbolischeLinks_weistNurAus_obSieAnlegbarSind() throws IOException {
        String paket = System.getProperty("skillshield.paket");
        try (Probenumgebung umgebung = Probenumgebung.anlegen(
                paket != null ? Path.of(paket) : Path.of("target", "SkillShield"), "symlink-versuch")) {
            Path ordner = umgebung.wurzel();
            Path ziel = Files.createDirectory(ordner.resolve("ziel"));
            boolean anlegbar;
            try {
                Files.createSymbolicLink(ordner.resolve("link"), ziel);
                anlegbar = true;
            } catch (IOException | UnsupportedOperationException | SecurityException e) {
                anlegbar = false;
            }
            assumeTrue(anlegbar, "nicht geprueft (AK-38): Links nicht anlegbar, 10 Tests in skillshield-io");
            assertTrue(Files.isSymbolicLink(ordner.resolve("link")), "ein symbolischer Link ist anlegbar");
        }
    }
}
