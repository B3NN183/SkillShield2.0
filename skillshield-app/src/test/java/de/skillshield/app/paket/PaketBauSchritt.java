package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

/**
 * Der Paketbau (einsatzreife T-4, Plan 1.2, AK-10, AK-14, AK-47): baut den Auslieferungsordner
 * {@code skillshield-app/target/SkillShield/}. Das ist ein Bauschritt, kein Test des Produkts; er laeuft nur in der
 * Surefire-Ausfuehrung {@code paket-bauen} (Phase {@code pre-integration-test}, nach dem Packen), die die
 * Systemeigenschaft {@code skillshield.paketbau=ja} setzt. Ohne sie meldet die Klasse "uebersprungen", damit gezielte
 * Laeufe mit {@code -Dtest=...} ihn nicht an falscher Stelle ausfuehren. Es entsteht kein neues Plugin.
 *
 * <p>Der Schritt loescht und schreibt ausschliesslich den Ordner {@code <...>/target/SkillShield}: Der Zielpfad wird
 * vor jedem Loeschen geprueft (Name {@code SkillShield}, Elternordner {@code target}), und das Loeschen folgt keinem
 * Verweis (symbolischer Link, Junction; {@link Probenumgebung#loeschen}). Kopiert wird byte-gleich: die gebaute
 * {@code skillshield.jar}, das Startskript, die Anleitungen und das Beispielprofil aus {@code docs/betrieb} (Zielnamen
 * siehe {@link #ANLEITUNGEN}) und die Lizenz von FlatLaf aus {@code META-INF/LICENSE} der JAR. {@code Stand.txt}
 * enthaelt Version, Datum des Baus, die SHA-256-Pruefsumme der JAR und (installationspaket T-2) die Java-Version der
 * Laufzeit. Es sind zehn Dateien (einsatzreife T-7 hat {@code Erste-Schritte.txt} ergaenzt, datei-import-stufe1 T-8
 * {@code Anleitung-Dateien.txt}) und der Ordner {@code laufzeit} mit dem {@code jlink}-Bild. Mit
 * {@code -DskipTests} entsteht kein Paket (ein Paket gibt es nur aus einem geprueften Build).
 */
final class PaketBauSchritt {

    /** Eine Anleitung oder Vorlage: Zielname im Paket und Quelldatei unter {@code docs/betrieb}. */
    record Kopie(String ziel, String quelle) { }

    /** Die Dateien aus {@code docs/betrieb} und ihre Zielnamen im Paket (Endung {@code .txt}, Inhalt byte-gleich). */
    static final List<Kopie> ANLEITUNGEN = List.of(
            new Kopie("Erste-Schritte.txt", "erste-schritte.md"),
            new Kopie("Anleitung-Tresor.txt", "tresor-anleitung.md"),
            new Kopie("Anleitung-Eigene-Begriffe.txt", "eigene-begriffe-anleitung.md"),
            new Kopie("Anleitung-Profil-fuer-Administratoren.txt", "profil-anleitung.md"),
            // Erweitert durch datei-import-stufe1 T-8: die Anleitung fuer Dateien (AK-83)
            new Kopie("Anleitung-Dateien.txt", "dateien-anleitung.md"),
            new Kopie("Beispiel-Profil.txt", "beispiel-profil.txt"));

    static final String NAME_PAKET = "SkillShield";
    static final String NAME_JAR = "skillshield.jar";
    static final String NAME_SKRIPT = "SkillShield.cmd";
    static final String NAME_LIZENZ = "Lizenz-FlatLaf.txt";
    static final String NAME_STAND = "Stand.txt";
    static final String NAME_LAUFZEIT = "laufzeit";
    static final String LIZENZ_IN_JAR = "META-INF/LICENSE";

    /**
     * Module der Java-Laufzeit im Paket (installationspaket T-2, Plan 2.4). {@code java.base} und {@code java.desktop}
     * nennt {@code jdeps}; {@code java.logging} braucht commons-logging; {@code jdk.localedata} braucht den
     * Tausenderpunkt in {@code String.format(Locale.GERMANY, ...)}; {@code jdk.accessibility} braucht die Java Access
     * Bridge fuer Bildschirmleser. {@code java.instrument} ist absichtlich nicht dabei (nur das Probebild hat es).
     */
    static final List<String> LAUFZEIT_MODULE = List.of("java.base", "java.desktop", "java.logging", "jdk.localedata",
            "jdk.accessibility");

    /** Baut die Java-Laufzeit in den (noch nicht vorhandenen) Zielordner; Tests nutzen eine Attrappe statt jlink. */
    @FunctionalInterface
    interface Laufzeitbauer {
        void bauen(Path ziel) throws IOException;
    }

    /** Der Bauschritt in der Ausfuehrung {@code paket-bauen}; sonst uebersprungen. */
    @Test
    void paketBauen() throws IOException {
        assumeTrue("ja".equals(System.getProperty("skillshield.paketbau")),
                "nur in der Ausfuehrung paket-bauen (skillshield.paketbau=ja)");
        // Das Arbeitsverzeichnis ist das Modul skillshield-app: nur dessen target/SkillShield darf gebaut werden.
        // Vor jedem Loeschen: ohne jlink und jmods des Build-JDK gibt es keine Laufzeit und damit kein Paket.
        if (!Laufzeitbild.moeglich()) {
            throw new IllegalStateException("Das JDK 21 (Temurin) ist fuer den Bau vorausgesetzt: jlink oder jmods "
                    + "fehlen.");
        }
        bauen(Path.of(eigenschaft("skillshield.jar")), Path.of(eigenschaft("skillshield.cmd")),
                Path.of(eigenschaft("skillshield.paket")), Path.of("target", "SkillShield"),
                Path.of("..", "docs", "betrieb"), eigenschaft("skillshield.version"), LocalDate.now(),
                PaketBauSchritt::jlinkLaufzeit);
    }

    /**
     * Die echte Laufzeit: {@code jlink} aus dem JDK des Baus, Module {@link #LAUFZEIT_MODULE}, nur die Sprachen de und
     * en, ohne Debug-Symbole, Kopfdateien und Handbuecher, ohne {@code keytool.exe} (es kann Netzverbindungen
     * aufbauen und wird nicht gebraucht). Es gibt keine {@code --add-options}: alle Startoptionen stehen im Skript.
     */
    static void jlinkLaufzeit(Path ziel) throws IOException {
        Laufzeitbild.jlink(List.of("--module-path", Path.of(System.getProperty("java.home"), "jmods").toString(),
                "--add-modules", String.join(",", LAUFZEIT_MODULE), "--output", ziel.toString(),
                "--include-locales=de,en", "--strip-debug", "--no-header-files", "--no-man-pages",
                "--exclude-files=**keytool.exe"));
    }

    private static String eigenschaft(String name) {
        String wert = System.getProperty(name);
        if (wert == null || wert.isBlank()) {
            throw new IllegalStateException("Systemeigenschaft fehlt: " + name);
        }
        return wert;
    }

    /**
     * Baut den Auslieferungsordner neu.
     *
     * @param jar         die gebaute {@code skillshield.jar}
     * @param skript      das kopierte {@code SkillShield.cmd} neben der JAR
     * @param paketOrdner der Zielordner; muss {@code SkillShield} heissen und direkt unter {@code target} liegen
     * @param erwartet    der einzig erlaubte Zielordner ({@code target/SkillShield} des Moduls); {@code paketOrdner}
     *                    muss absolut und normalisiert genau dieser Pfad sein, und {@code target} darf kein Verweis
     *                    sein
     * @param quellen    der Ordner {@code docs/betrieb}
     * @param version     die Version fuer {@code Stand.txt} (eine Zeile)
     * @param datum       das Datum des Baus fuer {@code Stand.txt}
     * @param laufzeit    baut die Java-Laufzeit nach {@code <paketOrdner>/laufzeit}; danach muss dort
     *                    {@code bin/javaw.exe} und eine {@code release}-Datei mit {@code JAVA_VERSION} liegen
     * @throws IllegalArgumentException wenn der Zielordner nicht {@code target/SkillShield} ist oder die Version
     *                                  mehr als eine Zeile hat (vor jedem Loeschen)
     * @throws IllegalStateException    wenn eine Quelle fehlt oder die JAR keine Lizenz enthaelt (vor jedem
     *                                  Loeschen; der bisherige Ordner bleibt dann unveraendert) oder die gebaute
     *                                  Laufzeit unvollstaendig ist (die Meldung nennt den Teil)
     */
    static void bauen(Path jar, Path skript, Path paketOrdner, Path erwartet, Path quellen, String version,
                      LocalDate datum, Laufzeitbauer laufzeit) throws IOException {
        Path paket = pruefeZiel(paketOrdner, erwartet);
        if (version == null || version.isBlank() || version.indexOf('\n') >= 0 || version.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("Version muss eine nicht leere Zeile sein");
        }
        for (Path quelle : List.of(jar, skript)) {
            pruefeQuelle(quelle);
        }
        for (Kopie kopie : ANLEITUNGEN) {
            pruefeQuelle(quellen.resolve(kopie.quelle()));
        }
        byte[] lizenz = lizenzAusJar(jar);

        Probenumgebung.loeschen(paket);
        Files.createDirectories(paket);
        kopiere(jar, paket.resolve(NAME_JAR));
        kopiere(skript, paket.resolve(NAME_SKRIPT));
        for (Kopie kopie : ANLEITUNGEN) {
            kopiere(quellen.resolve(kopie.quelle()), paket.resolve(kopie.ziel()));
        }
        Files.write(paket.resolve(NAME_LIZENZ), lizenz);
        Path laufzeitOrdner = paket.resolve(NAME_LAUFZEIT);
        laufzeit.bauen(laufzeitOrdner);
        if (!Files.isRegularFile(laufzeitOrdner.resolve("bin").resolve("javaw.exe"))) {
            throw new IllegalStateException("Die Java-Laufzeit ist unvollstaendig: " + NAME_LAUFZEIT
                    + "/bin/javaw.exe fehlt");
        }
        String stand = "SkillShield\nVersion: " + version + "\nStand: " + datum + "\nSHA-256 " + NAME_JAR + ": "
                + sha256(paket.resolve(NAME_JAR)) + "\nJava-Laufzeit: " + javaVersion(laufzeitOrdner) + "\n";
        Files.write(paket.resolve(NAME_STAND), stand.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Die {@code JAVA_VERSION} aus der Datei {@code release} der Laufzeit (ohne Anfuehrungszeichen). Die Datei eines
     * {@code jlink}-Bildes hat kein {@code JAVA_RUNTIME_VERSION} (gemessen in installationspaket T-1).
     */
    static String javaVersion(Path laufzeitOrdner) throws IOException {
        Path release = laufzeitOrdner.resolve("release");
        if (!Files.isRegularFile(release)) {
            throw new IllegalStateException("Die Java-Laufzeit ist unvollstaendig: " + NAME_LAUFZEIT
                    + "/release fehlt");
        }
        for (String zeile : Files.readAllLines(release, StandardCharsets.ISO_8859_1)) {
            if (zeile.startsWith("JAVA_VERSION=")) {
                String wert = zeile.substring("JAVA_VERSION=".length()).replace("\"", "").strip();
                if (!wert.isEmpty() && wert.indexOf(' ') < 0) {
                    return wert;
                }
            }
        }
        throw new IllegalStateException("Die Java-Laufzeit ist unvollstaendig: " + NAME_LAUFZEIT
                + "/release nennt keine JAVA_VERSION");
    }

    /**
     * Prueft, dass der Zielordner {@code <...>/target/SkillShield} und genau der erwartete Pfad ist und dass
     * {@code target} selbst kein Verweis (symbolischer Link, Junction) ist; liefert ihn absolut und normalisiert.
     */
    static Path pruefeZiel(Path ordner, Path erwartet) throws IOException {
        Path pfad = ordner.toAbsolutePath().normalize();
        Path eltern = pfad.getParent();
        if (pfad.getFileName() == null || !NAME_PAKET.equals(pfad.getFileName().toString()) || eltern == null
                || eltern.getFileName() == null || !"target".equals(eltern.getFileName().toString())) {
            throw new IllegalArgumentException("Zielordner ist nicht target/" + NAME_PAKET);
        }
        if (!pfad.equals(erwartet.toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("Zielordner ist nicht der erwartete Ordner dieses Moduls");
        }
        if (Files.exists(eltern, LinkOption.NOFOLLOW_LINKS)) {
            BasicFileAttributes a = Files.readAttributes(eltern, BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            if (a.isSymbolicLink() || a.isOther() || !a.isDirectory()) {
                throw new IllegalArgumentException("target ist ein Verweis oder kein Ordner");
            }
        }
        return pfad;
    }

    private static void pruefeQuelle(Path quelle) {
        if (!Files.isRegularFile(quelle)) {
            throw new IllegalStateException("Quelle fehlt: " + quelle.getFileName());
        }
    }

    private static void kopiere(Path quelle, Path ziel) throws IOException {
        Files.copy(quelle, ziel, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Der Inhalt von {@code META-INF/LICENSE} der fertigen JAR (Lizenz von FlatLaf), byte-gleich. */
    static byte[] lizenzAusJar(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry eintrag = zip.getEntry(LIZENZ_IN_JAR);
            if (eintrag == null || eintrag.isDirectory()) {
                throw new IllegalStateException("Die JAR enthaelt " + LIZENZ_IN_JAR + " nicht");
            }
            try (InputStream strom = zip.getInputStream(eintrag)) {
                return strom.readAllBytes();
            }
        }
    }

    /** SHA-256 einer Datei als 64 Kleinbuchstaben. */
    static String sha256(Path datei) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(datei)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt", e);
        }
    }
}
