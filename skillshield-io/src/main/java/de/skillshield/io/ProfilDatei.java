package de.skillshield.io;

import de.skillshield.core.profil.Fehlerart;
import de.skillshield.core.profil.ProfilFehler;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Die einzige Stelle des Produkts, die eine Datei liest (profil-grundlage T-7; D-2, D-8, D-10, AK-53). Gelesen wird
 * genau eine Datei, {@value #DATEINAME}, im Anwendungsordner. Es wird nie geschrieben, angelegt, geloescht oder
 * umbenannt, und es gibt keinen Netzwerkzugriff; {@code LeseStellenTest} haelt das am Quelltext fest.
 *
 * <h2>Ort (D-2)</h2>
 * Der Anwendungsordner ergibt sich nur aus dem Code-Ort einer Klasse des Programms
 * ({@link #ladenAmAnwendungsort(Class)}): liegt sie in einer {@code .jar}, ist es der Ordner dieser JAR, sonst der
 * Klassenordner selbst (G-18). Im App-Image liegt die JAR im Unterordner {@code app}; dort gehoert die Datei hin.
 * Arbeitsverzeichnis, Umgebungsvariablen, Systemeigenschaften, Argumente, Eingaben und Einstellungen spielen keine
 * Rolle. Der Ort wird nicht per Dateisystemabfrage "gesucht".
 *
 * <h2>Zustaende je Dateizustand</h2>
 * <ul>
 * <li>Datei fehlt: {@link ProfilZustand#keinProfil()} (G-9);</li>
 * <li>normale Datei bis 262 144 Byte: das Ergebnis von {@link ProfilLeser#lesen(byte[], String)} mit dem SHA-256
 * der gelesenen Bytes (kleingeschriebenes Hex) als Pruefsumme;</li>
 * <li>Ordner, symbolischer Link, Geraet, Pipe, Reparse-Punkt unter Windows (soweit das Dateisystem sie als "anderes"
 * meldet), nicht lesbar oder jede Ausnahme: fehlerhaft mit {@link Fehlerart#KEINE_NORMALE_DATEI};</li>
 * <li>mehr als 262 144 Byte: fehlerhaft mit {@link Fehlerart#DATEI_ZU_GROSS}, ohne die Datei zu oeffnen;</li>
 * <li>Ort nicht bestimmbar (kein Code-Ort, anderes Schema als {@code file}, Ausnahme): fehlerhaft mit
 * {@link Fehlerart#KEINE_NORMALE_DATEI}; der Schutz geht vor, der Scan bleibt gesperrt (D-10).</li>
 * </ul>
 * Keine Meldung und kein Pfad einer Ausnahme wird weitergegeben, nichts wird protokolliert; die Methoden werfen nie.
 *
 * <h2>Lesen</h2>
 * Vor dem Lesen werden Dateiart und Groesse mit {@link LinkOption#NOFOLLOW_LINKS} geprueft; geoeffnet wird ebenfalls
 * ohne Linkverfolgung. Beim Lesen werden nie mehr als {@value #MAX_LESEN} Byte gelesen, auch wenn die Datei zwischen
 * Pruefung und Lesen waechst; ein Strom ohne Ende liefert deshalb hoechstens diese Menge.
 *
 * <h2>Bekannte Grenzen (je ein Test {@code bekannteGrenze...} in {@code ProfilDateiTest})</h2>
 * <ul>
 * <li>G-7: Es wird einmal beim Start geladen. Eine spaetere Aenderung der Datei wirkt erst nach einem Neustart; es
 * gibt kein Nachladen.</li>
 * <li>G-9: Wird die Datei geloescht oder umbenannt, laeuft das Produkt ohne Fehler ohne Profil weiter; der Verlust
 * ist nur an der Statuszeile ("Kein Profil geladen") erkennbar. Eine Pflicht zum Profil gibt es nicht.</li>
 * <li>G-10: Die Pruefsumme belegt die Version der Datei, nicht ihre Herkunft; es gibt keine Signatur. Wer die Datei
 * ersetzen kann, kann zusaetzliche Funde, aber keine verringerten Funde erzeugen.</li>
 * <li>G-12: Das Profil wirkt nur auf Text im Scan (Beschreibung in der Administrationsanleitung).</li>
 * <li>G-17: Wer im Anwendungsordner schreiben darf, kann die Datei zwischen Pruefung und Oeffnen gegen eine Pipe
 * tauschen (unter Linux blockiert dann der Start); harte Links sind nicht erkennbar, sie sind normale Dateien. Nur
 * die Datei selbst wird ohne Linkverfolgung geoeffnet, nicht die Ordner davor.</li>
 * <li>G-18: In der Entwicklungsumgebung gilt der Klassenordner als Anwendungsordner.</li>
 * </ul>
 */
public final class ProfilDatei {

    /** Name der Profildatei, fest (D-2). */
    public static final String DATEINAME = "skillshield-profil.txt";

    /** Hoechstzahl der gelesenen Byte: die Grenze der Pruefung plus eins, damit "zu gross" erkannt wird. */
    static final int MAX_LESEN = ProfilLeser.MAX_BYTES + 1;

    private static final String ENDUNG_JAR = ".jar";
    private static final String SCHEMA_DATEI = "file";

    /** Oeffnet die Datei zum Lesen; im Test ersetzbar, im Programm {@link #oeffnen(Path)}. */
    @FunctionalInterface
    interface Oeffner {
        InputStream oeffnen(Path datei) throws IOException;
    }

    private ProfilDatei() {
    }

    /**
     * Laedt die Profildatei im Anwendungsordner, der sich aus dem Code-Ort der Klasse ergibt. Wirft nie.
     *
     * @param anker eine Klasse des Programms (im Programm {@code SkillShieldApp})
     * @return der Zustand; ist der Ort nicht bestimmbar, fehlerhaft mit {@link Fehlerart#KEINE_NORMALE_DATEI}
     */
    public static ProfilZustand ladenAmAnwendungsort(Class<?> anker) {
        return anwendungsordner(anker).map(ProfilDatei::laden)
                .orElseGet(() -> fehlerhaft(Fehlerart.KEINE_NORMALE_DATEI));
    }

    /**
     * Der Anwendungsordner aus dem Code-Ort der Klasse (Ordner der JAR, sonst der Klassenordner); leer, wenn er nicht
     * bestimmbar ist. Das ist die einzige Stelle des Produkts, die den Code-Ort einer Klasse liest; auch der Ort der
     * Texterkennung leitet sich daraus ab. Wirft nie.
     *
     * @param anker eine Klasse des Programms
     * @return der Ordner, sonst leer
     */
    public static Optional<Path> anwendungsordner(Class<?> anker) {
        try {
            if (anker != null && anker.getProtectionDomain().getCodeSource() != null
                    && anker.getProtectionDomain().getCodeSource().getLocation() != null) {
                return anwendungsordner(anker.getProtectionDomain().getCodeSource().getLocation().toURI());
            }
        } catch (Exception e) {
            // Jede Ausnahme (auch ein ungueltiger Code-Ort) heisst: Ort nicht bestimmbar, der Scan bleibt gesperrt.
            return Optional.empty();
        }
        return Optional.empty();
    }

    /**
     * Laedt {@value #DATEINAME} aus dem Ordner. Das Programm ruft nur {@link #ladenAmAnwendungsort(Class)}; diese
     * Methode ist fuer Tests und den Gesamtnachweis offen. Wirft nie.
     *
     * @param ordner der Ordner, in dem die Datei liegen soll
     * @return der Zustand (siehe Klassenbeschreibung)
     */
    public static ProfilZustand laden(Path ordner) {
        try {
            return laden(ordner.resolve(DATEINAME), ProfilDatei::oeffnen);
        } catch (RuntimeException e) {
            return fehlerhaft(Fehlerart.KEINE_NORMALE_DATEI);
        }
    }

    /** Der Ablauf: pruefen ohne Linkverfolgung, Groesse vor dem Lesen, dann hoechstens {@value #MAX_LESEN} Byte. */
    static ProfilZustand laden(Path datei, Oeffner oeffner) {
        try {
            BasicFileAttributes attribute;
            try {
                attribute = Files.readAttributes(datei, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            } catch (NoSuchFileException e) {
                return ProfilZustand.keinProfil();
            }
            if (!istNormaleDatei(attribute)) {
                return fehlerhaft(Fehlerart.KEINE_NORMALE_DATEI);
            }
            if (attribute.size() > ProfilLeser.MAX_BYTES) {
                return fehlerhaft(Fehlerart.DATEI_ZU_GROSS);
            }
            try (InputStream strom = oeffner.oeffnen(datei)) {
                return lesen(strom);
            }
        } catch (IOException | RuntimeException e) {
            return fehlerhaft(Fehlerart.KEINE_NORMALE_DATEI);
        }
    }

    /**
     * Nur eine normale Datei zaehlt: kein Ordner, kein symbolischer Link, kein Geraet, keine Pipe, kein sonstiger
     * Sonderfall ({@code isOther}, unter Windows auch ein Reparse-Punkt, den das Dateisystem so meldet).
     */
    static boolean istNormaleDatei(BasicFileAttributes attribute) {
        return attribute.isRegularFile() && !attribute.isSymbolicLink() && !attribute.isDirectory()
                && !attribute.isOther();
    }

    /**
     * Liest hoechstens {@value #MAX_LESEN} Byte aus dem Strom, bildet das SHA-256 genau dieser Bytes und prueft sie.
     * Ein Strom mit mehr Bytes liefert den Fehler "Datei zu gross"; der Rest wird nie gelesen. Schliesst den Strom
     * nicht.
     */
    static ProfilZustand lesen(InputStream strom) throws IOException {
        byte[] daten = strom.readNBytes(MAX_LESEN);
        return ProfilLeser.lesen(daten, pruefsumme(daten));
    }

    /**
     * Der Anwendungsordner zu einem Code-Ort: nur das Schema {@code file}; endet der Pfad auf {@code .jar}, der
     * Ordner der JAR, sonst der Ordner selbst. Keine Dateisystemabfrage. Leer, wenn der Ort nicht bestimmbar ist.
     */
    static Optional<Path> anwendungsordner(URI codeOrt) {
        try {
            if (codeOrt == null || !SCHEMA_DATEI.equals(codeOrt.getScheme())) {
                return Optional.empty();
            }
            Path pfad = Path.of(codeOrt);
            if (pfad.getFileName() != null
                    && pfad.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(ENDUNG_JAR)) {
                return Optional.ofNullable(pfad.getParent());
            }
            return Optional.of(pfad);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static InputStream oeffnen(Path datei) throws IOException {
        return Files.newInputStream(datei, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
    }

    private static String pruefsumme(byte[] daten) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(daten));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    private static ProfilZustand fehlerhaft(Fehlerart art) {
        return ProfilZustand.fehlerhaft(List.of(new ProfilFehler(0, art)), false);
    }
}
