package de.skillshield.app.paket;

import de.skillshield.app.HeimSicherung;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.Properties;

/**
 * Probe-Agent (einsatzreife T-1, nur Testcode; Plan 1.3): wird mit {@code -javaagent:agent.jar=<Auftragsdatei>} vor
 * {@code SkillShieldApp.main} geladen. Er steht nur im Testcode und in der eigens gebauten {@code agent.jar} unter
 * {@code target/hauptprobe}, nie im Produkt und nie im Paket.
 *
 * <p>Ablauf von {@link #premain}: Auftrag lesen (Schluessel {@code szenario}, {@code heim}, {@code echt},
 * {@code ergebnis}, optional {@code bild}); dann, <b>bevor das Produkt irgendetwas liest</b>, die Sicherung gegen den
 * echten Benutzerbereich ({@link HeimSicherung}): stimmt {@code user.home} nicht, endet der Prozess mit
 * {@code Runtime.halt(3)}. Danach laeuft das Szenario ({@link Szenario}). {@code START_OHNE_FENSTER}: Ein
 * Abschlusshaken belegt beim Prozessende, dass im Wegwerf-Heim kein Tresor entstanden ist. {@code KONTROLLE}: nichts
 * weiter (der Kontrollschritt, AK-19). Alle Szenarien mit Fenster spielt {@link Szenarien} auf einem eigenen Faden
 * ab (einsatzreife T-5; ohne Bildschirm nur die Zeile {@code nicht-geprueft}).
 *
 * <p>In die Ergebnisdatei kommen nur Zeilen {@code ok <schritt>}, {@code fehler <schritt>} und
 * {@code abbruch <schritt>} (Schrittnamen, feste Woerter und die Nummer des eigenen Prozesses), nie ein Wert aus
 * Eingaben, Pfad oder Text. Kein Netz, kein {@code Robot} fuer Tasten. Die einzige Ausnahme (einsatzreife T-6,
 * {@code Bedienung#fensterAktivieren}): ein einziger Mausklick auf die Titelleiste des eigenen Fensters, und nur wenn
 * das Fenster nicht aktiv wird; dazu steht es fuer den Klick "immer oben" (sonst kein Klick, der Schritt ist "nicht
 * geprueft"), der Mauszeiger kehrt zurueck, es wird kein Bildschirmfoto gemacht.
 */
public final class ProbeAgent {

    /** Szenario dieses Tasks: Start ohne Fenster (das Programm endet mit Code 2). */
    static final String START_OHNE_FENSTER = "START_OHNE_FENSTER";

    /** Dieselben Rueckgabewerte wie {@code TresorProbe} (Konstanten, ohne {@code TresorProbe} zu laden). */
    private static final int CODE_ABBRUCH = HeimSicherung.CODE_ABBRUCH;

    private static final int CODE_FEHLER = HeimSicherung.CODE_FEHLER;

    private ProbeAgent() {
    }

    /**
     * Einsprung der JVM. Ohne Programm ({@code sun.java.command} fehlt, etwa bei {@code java -version}, das
     * {@code SkillShield.cmd} zur Versionspruefung mit den Optionen des Laufzeitbildes aufruft) tut der Agent
     * ausser einer Pruefung nichts: Das Programm waere nicht auf dem Klassenpfad ({@code TresorProbe} liesse sich
     * nicht laden), und es laeuft keines. Die Pruefung ist klein und ohne Produktklassen: {@code user.home} muss das
     * erwartete Heim des Auftrags und darf nicht das echte Heim sein, sonst {@code Runtime.halt(3)} ohne Zeile in
     * der Ergebnisdatei; ein unlesbarer Auftrag gilt als Abweichung.
     */
    public static void premain(String auftragsdatei) {
        String javaBefehl = System.getProperty("sun.java.command");
        if (javaBefehl == null || javaBefehl.isBlank()) {
            heimOhneProgrammPruefen(auftragsdatei);
            return;
        }
        Path ergebnis = null;
        try {
            if (auftragsdatei == null || auftragsdatei.isBlank()) {
                Runtime.getRuntime().halt(CODE_ABBRUCH);
                return;
            }
            // Umgestellt durch einsatzreife T-5: der Auftrag kommt als Auftrag (Szenario, Heim, echtes Heim, ...).
            Auftrag auftrag = Auftrag.lesen(Path.of(auftragsdatei));
            ergebnis = Path.of(auftrag.ergebnis());
            String heim = auftrag.heim();
            if (!HeimSicherung.darfLaufen(System.getProperty("user.home"), heim, auftrag.echt())) {
                schreibe(ergebnis, "abbruch heim");
                Runtime.getRuntime().halt(CODE_ABBRUCH);
                return;
            }
            schreibe(ergebnis, "ok heim");
            schreibe(ergebnis, "ok geladen");
            schreibe(ergebnis, "ok prozess " + ProcessHandle.current().pid());
            String programm = ProcessHandle.current().info().command().orElse("").toLowerCase(Locale.ROOT);
            schreibe(ergebnis, programm.endsWith("javaw.exe") ? "ok launcher-javaw" : "ok launcher-java");
            String bild = auftrag.bild();
            if (bild != null) {
                schreibe(ergebnis, gleicherOrt(Path.of(System.getProperty("java.home")), Path.of(bild))
                        ? "ok bild" : "fehler bild");
            }
            if (auftrag.szenario() == Szenario.START_OHNE_FENSTER) {
                Path ziel = ergebnis;
                Path heimPfad = Path.of(heim);
                Runtime.getRuntime().addShutdownHook(new Thread(() -> abschluss(ziel, heimPfad)));
            } else if (auftrag.szenario() == Szenario.KONTROLLE) {
                // Kontrollschritt: nur das Heim ist geprueft; danach laeuft TresorProbe ohne weitere Steuerung.
                return;
            } else {
                Szenarien.starten(auftrag);
            }
        } catch (Throwable e) {
            try {
                if (ergebnis != null) {
                    schreibe(ergebnis, "fehler agent " + e.getClass().getSimpleName());
                }
            } catch (Throwable ignoriert) {
                // nichts mehr zu melden
            }
            Runtime.getRuntime().halt(CODE_FEHLER);
        }
    }

    private static void heimOhneProgrammPruefen(String auftragsdatei) {
        boolean ok = false;
        try {
            if (auftragsdatei != null && !auftragsdatei.isBlank()) {
                Properties auftrag = lesen(Path.of(auftragsdatei));
                String heim = System.getProperty("user.home");
                ok = heim != null && heim.equals(auftrag.getProperty("heim"))
                        && !heim.equals(auftrag.getProperty("echt"));
            }
        } catch (IOException | RuntimeException e) {
            ok = false;
        }
        if (!ok) {
            Runtime.getRuntime().halt(CODE_ABBRUCH);
        }
    }

    private static Properties lesen(Path datei) throws IOException {
        Properties p = new Properties();
        try (Reader leser = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
            p.load(leser);
        }
        return p;
    }

    private static boolean gleicherOrt(Path a, Path b) {
        try {
            return Files.isSameFile(a, b);
        } catch (IOException e) {
            return false;
        }
    }

    /** Beim Prozessende: im Wegwerf-Heim darf kein Tresorordner entstanden sein. */
    private static void abschluss(Path ergebnis, Path heim) {
        try {
            boolean keinTresor = !Files.exists(Probenumgebung.tresorordner(heim));
            schreibe(ergebnis, keinTresor ? "ok kein-tresor" : "fehler kein-tresor");
            schreibe(ergebnis, "ok ende");
        } catch (Throwable e) {
            // Prozessende laeuft schon; ohne Zeile "ok ende" scheitert die Probe
        }
    }

    private static void schreibe(Path ergebnis, String zeile) throws IOException {
        Files.writeString(ergebnis, zeile + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }
}
