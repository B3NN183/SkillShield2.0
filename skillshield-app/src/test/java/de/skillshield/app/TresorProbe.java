package de.skillshield.app;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.vault.Lesung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorZustand;
import java.awt.datatransfer.Clipboard;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;

/**
 * Hauptklasse der zweiten JVM der Tresor-Nachweise in {@code SpurenfreiheitIT} (tresor-grundlage T-7, nur Testcode).
 * Sie benutzt die Verdrahtung des Programms ({@code SkillShieldApp.tresorOeffnen()}, die einzige Stelle, die die
 * Ablage am Benutzerort holt) mit umgelenktem {@code user.home} und spielt zwei Abläufe ab:
 * <ul>
 *   <li>{@value #MODUS_OHNE}: Tresor öffnen (kein Tresor), Startdialog mit der Vorgabe ohne Bildschirm ("Ohne Tresor
 *       fortfahren"), Scan, Beenden. Es wird nichts eingerichtet und deshalb nichts geschrieben (AK-1, AK-7, AK-32).</li>
 *   <li>{@value #MODUS_EINRICHTEN}: einrichten mit einem Testpasswort, Eintrag schreiben, Beenden (sperrt, AK-13);
 *       dann ein neuer Tresor auf derselben Ablage: verlangt das Passwort (falsches wird abgelehnt, richtiges
 *       entsperrt, der Eintrag ist lesbar).</li>
 * </ul>
 * Bei Erfolg steht genau {@code ok} auf der Standardausgabe; bei einem Fehlschlag nur der Name des Schritts auf der
 * Fehlerausgabe (Code 4), nie ein Pfad oder Inhalt.
 *
 * <p><b>Sicherung gegen den echten Benutzerbereich (Nachträge zu T-5).</b> Die Probe bekommt drei Argumente: Modus,
 * erwarteter Heimpfad und echter Heimpfad der Eltern-JVM. Vor jedem Zugriff, auch bevor die Verdrahtung gerufen wird,
 * gilt: Die Probe gibt das Wort {@value #ABBRUCH} aus und endet mit Code 3, ohne etwas anzulegen, zu öffnen oder zu
 * lesen, wenn (a) es nicht genau drei Argumente gibt oder der Modus unbekannt ist, (b) {@code user.home} nicht genau
 * der erwartete Pfad ist oder der erwartete Pfad nicht absolut ist, (c) der wirkliche Ort ({@code toRealPath()}) des
 * erwarteten oder des echten Heims nicht bestimmbar ist, (d) der erwartete Heimordner derselbe Ordner wie das echte
 * Heim ist ({@code Files.isSameFile}) oder das echte Heim enthält, oder (e) der wirkliche Ort von
 * {@code <erwartetes Heim>\AppData\Local} (sonst {@code .local/share}) derselbe ist wie der von
 * {@code <echtes Heim>\AppData\Local} (Verbindungspunkt im Wegwerf-Heim). Ein Heimordner unter dem echten Heim ist
 * erlaubt (der Temp-Ordner liegt unter Windows im Benutzerprofil).
 */
public final class TresorProbe {

    /** Wort der Ausgabe bei Abbruch der Sicherung. */
    static final String ABBRUCH = "abbruch";
    /** Modus: nichts einrichten. */
    static final String MODUS_OHNE = "ohne";
    /** Modus: einrichten, Eintrag schreiben, beenden, neu öffnen. */
    static final String MODUS_EINRICHTEN = "einrichten";
    /** Ausgabe bei Erfolg. */
    static final String OK = "ok";
    /** Exit-Code des Abbruchs der Sicherung. */
    static final int CODE_ABBRUCH = 3;
    /** Exit-Code eines Fehlschlags im Ablauf. */
    static final int CODE_FEHLER = 4;

    private TresorProbe() {
    }

    /**
     * Wahr, wenn die Probe laufen darf (Abbruchbedingung der Klassenbeschreibung, Punkte b bis e). Verglichen wird der
     * wirkliche Ort, nicht die Schreibweise; im Zweifel (Ort nicht bestimmbar) ist das Ergebnis {@code false}.
     */
    static boolean darfLaufen(String userHome, String erwartet, String echtesHeim) {
        if (userHome == null || erwartet == null || echtesHeim == null || !userHome.equals(erwartet)) {
            return false;
        }
        try {
            Path erwartetPfad = Path.of(erwartet);
            if (!erwartetPfad.isAbsolute()) {
                return false;
            }
            Path echt = Path.of(echtesHeim).toRealPath();
            Path erwartetWirklich = erwartetPfad.toRealPath();
            return !Files.isSameFile(erwartetWirklich, echt) && !echt.startsWith(erwartetWirklich)
                    && !elternordnerIdentisch(erwartetWirklich, echt);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Wahr, wenn der wirkliche Ort von {@code <erwartetes Heim>\AppData\Local} (sonst {@code .local/share}) derselbe
     * ist wie der von {@code <echtes Heim>\AppData\Local}. Fehlt einer der beiden Ordner, gibt es keinen Alias; jeder
     * andere Fehler beim Bestimmen des Orts wird weitergereicht.
     */
    static boolean elternordnerIdentisch(Path erwartetesHeim, Path echtesHeim) throws IOException {
        Path erwartet = elternordner(erwartetesHeim);
        Path echt = elternordner(echtesHeim);
        Path echtWirklich;
        Path erwartetWirklich;
        try {
            echtWirklich = echt.toRealPath();
            erwartetWirklich = erwartet.toRealPath();
        } catch (NoSuchFileException e) {
            return false;
        }
        return erwartetWirklich.equals(echtWirklich) || Files.isSameFile(erwartetWirklich, echtWirklich);
    }

    /** Der Elternordner des Tresorordners: {@code AppData\Local} unter Windows, sonst {@code .local/share}. */
    static Path elternordner(Path heim) {
        boolean windows = "\\".equals(heim.getFileSystem().getSeparator());
        return windows ? heim.resolve("AppData").resolve("Local") : heim.resolve(".local").resolve("share");
    }

    /** Argumente: Modus, erwarteter Heimpfad, echter Heimpfad. */
    public static void main(String[] args) throws Exception {
        boolean modusBekannt = args.length == 3 && (MODUS_OHNE.equals(args[0]) || MODUS_EINRICHTEN.equals(args[0]));
        if (!modusBekannt || !darfLaufen(System.getProperty("user.home"), args[1], args[2])) {
            System.out.print(ABBRUCH + "\n");
            System.out.flush();
            System.exit(CODE_ABBRUCH);
            return;
        }
        System.setProperty("flatlaf.useNativeLibrary", "false");
        Locale.setDefault(Locale.GERMANY);
        SkillShieldApp.oberflaecheEinrichten();
        SkillShieldApp.fehlerhandlerInstallieren(() -> null);
        String[] schritt = {"start"};
        try {
            SwingUtilities.invokeAndWait(() -> ablauf(args[0], schritt));
        } catch (Throwable e) {
            System.err.println("PROBE-FEHLER im Schritt " + schritt[0] + ": " + e.getClass().getName());
            System.exit(CODE_FEHLER);
            return;
        }
        System.out.print(OK + "\n");
        System.out.flush();
        System.exit(0);
    }

    private static void pruefen(boolean bedingung, String[] schritt, String name) {
        schritt[0] = name;
        if (!bedingung) {
            throw new IllegalStateException(name);
        }
    }

    private static void ablauf(String modus, String[] schritt) {
        Dialoge ja = new Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return true;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return false;
            }

            @Override
            public void fehler(String text) {
            }
        };
        AtomicInteger beendet = new AtomicInteger();
        Tresor tresor = SkillShieldApp.tresorOeffnen();
        pruefen(tresor.zustand() == TresorZustand.KEIN_TRESOR, schritt, "oeffnen-ohne-datei");
        SkillShieldApp.Bausatz bausatz = SkillShieldApp.bauen(new Clipboard("probe"), ja, beendet::incrementAndGet,
                ProfilZustand.keinProfil(), tresor);
        Sitzung sitzung = bausatz.sitzung();
        if (MODUS_OHNE.equals(modus)) {
            ohne(sitzung, tresor, schritt);
        } else {
            einrichten(sitzung, tresor, schritt);
        }
        schritt[0] = "beenden";
        bausatz.beenden().run();
        pruefen(beendet.get() == 1, schritt, "beenden-prozessende");
        if (MODUS_EINRICHTEN.equals(modus)) {
            neuOeffnen(tresor, schritt);
        }
    }

    private static void ohne(Sitzung sitzung, Tresor tresor, String[] schritt) {
        schritt[0] = "startdialog";
        sitzung.tresorStart(); // ohne Bildschirm: Vorgabe "Ohne Tresor fortfahren"
        pruefen(tresor.zustand() == TresorZustand.OHNE_TRESOR_FORTGEFAHREN, schritt, "ohne-tresor-fortgefahren");
        schritt[0] = "scan";
        ScanAuftrag auftrag = sitzung.scanAnfordern("Kontakt probe@example.org, Server 192.0.2.7.").orElseThrow();
        sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
        pruefen(!sitzung.zeilen().isEmpty(), schritt, "scan-funde");
    }

    private static void einrichten(Sitzung sitzung, Tresor tresor, String[] schritt) {
        Tresorbedienung bedienung = sitzung.tresorbedienung();
        schritt[0] = "einrichten";
        Tresorbedienung.Antwort antwort = bedienung.einrichten(TresorTestdaten.passwortA(),
                TresorTestdaten.passwortA());
        pruefen(antwort.erfolg() && tresor.zustand() == TresorZustand.ENTSPERRT, schritt, "einrichten-entsperrt");
        pruefen(tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()) == TresorErgebnis.OK, schritt,
                "eintrag-schreiben");
    }

    private static void neuOeffnen(Tresor alter, String[] schritt) {
        pruefen(alter.zustand() == TresorZustand.GESPERRT, schritt, "nach-beenden-gesperrt");
        Lesung gesperrt = alter.eintragLesen("probe");
        pruefen(gesperrt.ergebnis() == TresorErgebnis.GESPERRT && gesperrt.inhalt().isEmpty(), schritt,
                "nach-beenden-kein-zugriff");
        Tresor neu = SkillShieldApp.tresorOeffnen();
        pruefen(neu.zustand() == TresorZustand.GESPERRT, schritt, "neuer-start-verlangt-passwort");
        pruefen(neu.entsperren(TresorTestdaten.passwortB()) == TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT,
                schritt, "falsches-passwort");
        pruefen(neu.entsperren(TresorTestdaten.passwortA()) == TresorErgebnis.OK, schritt, "richtiges-passwort");
        Lesung lesung = neu.eintragLesen("probe");
        boolean gleich = lesung.ergebnis() == TresorErgebnis.OK && lesung.inhalt().isPresent()
                && Arrays.equals(lesung.inhalt().get(), TresorTestdaten.formatDaten());
        lesung.ueberschreiben();
        neu.sperren();
        pruefen(gleich, schritt, "eintrag-lesen");
    }
}
