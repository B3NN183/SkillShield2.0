package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die Fehler- und Randfaelle am ausgelieferten Paket (einsatzreife T-6, AK-32): Das Programm aus dem Paket startet in
 * einer zweiten JVM mit echtem Fenster; der Probe-Agent ({@code Szenarien}) spielt je Fall ein Szenario ab. Jedes
 * Szenario prueft die erwartete Meldung, dass das Fenster bedienbar bleibt und dass keine Meldung einen Wert aus AK-26
 * enthaelt. Danach prueft der Test die Umgebung: Paketdateien byte-gleich, im Tresorordner nur die erwarteten Dateien,
 * kein Klartext in neuen Dateien und Ausgaben, die Zwischenablage ist leer, der echte Benutzerbereich ist unveraendert.
 *
 * <p><b>Ohne Bildschirm ist jeder Test "uebersprungen", nie "bestanden" (AK-21).</b> Mit Bildschirm
 * ({@code -Dui.headless=false}) erscheinen Fenster; der Rechner darf waehrenddessen nicht bedient werden, die Windows-
 * Zwischenablage wird mit erfundenem Text ueberschrieben und am Ende geleert. Der Lauf braucht etwa 4 bis 8 Minuten.
 *
 * <p><b>Nicht geprueft (AK-32 j):</b> eine gesperrte Zwischenablage. Java kann die Sperre durch ein anderes Programm
 * nicht herstellen; die Logik ("Erneut versuchen", "Trotzdem beenden") ist mit einer Attrappe der Zwischenablage in
 * {@code skillshield-ui} getestet.
 */
// Die 60 Sekunden der Klasse verlangt der Waechter BildschirmZeitgrenzeTest (T-2). Jede Testmethode ueberschreibt sie
// mit 15 Minuten (Plan OF-10: Szenario 5 Minuten, Methode hoechstens 15); eine neue Methode ohne Wert erbt 60 s.
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class FehlerfaelleIT {

    private static final Duration FRIST = Probestart.FRIST_SZENARIO;
    private static final String PROFILDATEI = "skillshield-profil.txt";

    /** Nach dem Lauf, auch nach einem Fehlschlag: Die Zwischenablage des Rechners wird geleert (ohne Auslesen). */
    @AfterAll
    static void zwischenablageLeeren() throws InterruptedException {
        if (System.getProperty("skillshield.paket") != null && !GraphicsEnvironment.isHeadless()) {
            Laufpruefung.zwischenablageLeeren();
        }
    }

    /** AK-32 (a) bis (f): leer, nur Leerraum, zu lang, ohne Fund, Beenden und Zuruecksetzen mit Abbrechen und Esc. */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void eingaben_leerLeerraumZuLangOhneFund_beendenUndZuruecksetzenMitAbbrechenUndEsc() throws Exception {
        Laufpruefung.voraussetzungen();
        Probenumgebung.Schnappschuss echt = Probenumgebung.echterBereich();
        Probenumgebung u = Laufpruefung.vorbereiten("fehler-eingaben");

        Probestart.Ergebnis e = Probestart.direkt(u, Szenario.FEHLER_EINGABEN, List.of(), FRIST);

        Laufpruefung.ergebnis(Szenario.FEHLER_EINGABEN, e.schritte(), Set.of());
        assertEquals(0, e.code(), "Rueckgabewert 0; Schritte: " + e.schritte());
        Laufpruefung.umgebung(u, Set.of(), List.of());
        assertTrue(Laufpruefung.zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        assertEquals(echt, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
    }

    /** AK-32 (g): Profil mit erfundenem Tippfehler: Scan gesperrt, Fehlerliste ohne Inhalt, ohne Profil weiter. */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void profilMitTippfehler_scanGesperrt_fehlerlisteOhneInhalt_ohneProfilFortfahrenGibtScanFrei() throws Exception {
        Laufpruefung.voraussetzungen();
        Probenumgebung.Schnappschuss echt = Probenumgebung.echterBereich();
        Probenumgebung u = Laufpruefung.vorbereiten("profil-fehler");
        Path profil = u.probeordner().resolve(PROFILDATEI);
        Files.write(profil, Fehlerdaten.profilBytes());

        Probestart.Ergebnis e = Probestart.direkt(u, Szenario.PROFIL_FEHLER, List.of(), FRIST);

        // Alt+P braucht ein aktives Fenster; ohne ist dieser eine Schritt nicht geprueft (und der Test uebersprungen).
        Set<String> nicht = Laufpruefung.ergebnis(Szenario.PROFIL_FEHLER, e.schritte(), Set.of("kuerzel-profilfehler"));
        assertEquals(0, e.code(), "Rueckgabewert 0; Schritte: " + e.schritte());
        assertArrayEquals(Fehlerdaten.profilBytes(), Files.readAllBytes(profil), "Profildatei unveraendert");
        Laufpruefung.umgebung(u, Set.of(PROFILDATEI), List.of());
        assertTrue(Laufpruefung.zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        assertEquals(echt, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
        assumeTrue(nicht.isEmpty(), "nicht geprueft: " + nicht + " (das Fenster wurde nicht aktiv)");
    }

    /** AK-32 (h): Tresordatei halbiert: Meldung "nicht lesbar", Datei byte-gleich, das Programm laeuft ohne Tresor. */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void tresordateiHalbiert_meldungNichtLesbar_dateiByteGleich_programmLaeuftOhneTresor() throws Exception {
        Laufpruefung.voraussetzungen();
        Probenumgebung.Schnappschuss echt = Probenumgebung.echterBereich();
        Probenumgebung u = Laufpruefung.vorbereiten("tresor-beschaedigt");
        Probestart.tresorAnlegen(u);
        byte[] ganz = Files.readAllBytes(u.tresordatei());
        byte[] halb = Arrays.copyOf(ganz, ganz.length / 2);
        assertTrue(halb.length > 0 && halb.length < ganz.length, "die Haelfte der Tresordatei");
        Files.write(u.tresordatei(), halb);

        Probestart.Ergebnis e = Probestart.direkt(u, Szenario.TRESOR_BESCHAEDIGT, List.of(), FRIST);

        Laufpruefung.ergebnis(Szenario.TRESOR_BESCHAEDIGT, e.schritte(), Set.of());
        assertEquals(0, e.code(), "Rueckgabewert 0; Schritte: " + e.schritte());
        assertArrayEquals(halb, Files.readAllBytes(u.tresordatei()), "Tresordatei byte-gleich");
        Laufpruefung.umgebung(u, Set.of(), List.of(Laufpruefung.tresordateiName()));
        assertTrue(Laufpruefung.zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        assertEquals(echt, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
    }

    /** AK-32 (i): Tresordatei im Lauf geloescht, "Begriff merken": Stelle geschuetzt, "Nichts gemerkt.". */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void tresordateiImLaufGeloescht_begriffMerken_stelleGeschuetzt_nichtsGemerkt_keineDateiEntsteht() throws Exception {
        Laufpruefung.voraussetzungen();
        Probenumgebung.Schnappschuss echt = Probenumgebung.echterBereich();
        Probenumgebung u = Laufpruefung.vorbereiten("tresor-fehlt");

        Probestart.Ergebnis e = Probestart.direkt(u, Szenario.TRESOR_FEHLT, List.of(), FRIST);

        Laufpruefung.ergebnis(Szenario.TRESOR_FEHLT, e.schritte(), Set.of());
        assertEquals(0, e.code(), "Rueckgabewert 0; Schritte: " + e.schritte());
        assertFalse(Files.exists(u.tresordatei()), "Die Tresordatei ist nicht wieder entstanden");
        Laufpruefung.umgebung(u, Set.of(), List.of());
        assertTrue(Laufpruefung.zwischenablageLeer(), "Die Zwischenablage ist nach Beenden leer");
        assertEquals(echt, Probenumgebung.echterBereich(), "echter Bereich unveraendert");
    }

    /**
     * AK-32 (j) nicht geprueft: Java kann die Sperre der Zwischenablage durch ein anderes Programm nicht erzeugen. Die
     * Logik ist mit einer Attrappe getestet; hier steht nur das Ergebnis "nicht geprueft" fuer den Bericht.
     */
    @Test
    @Disabled("nicht geprueft (AK-32 j): gesperrte Zwischenablage nicht aus Java herstellbar; Logik mit Attrappe")
    @Timeout(value = 15, unit = TimeUnit.MINUTES, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void zwischenablageGesperrt_nichtGeprueft() {
        // bewusst leer: ausgewiesen als uebersprungen, nie als bestanden
    }
}
