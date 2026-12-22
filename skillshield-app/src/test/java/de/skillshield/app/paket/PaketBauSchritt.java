package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.skillshield.io.PaketVorab;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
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
 *
 * <p>Installationspaket T-3: Dazu kommt der Ordner {@code texterkennung} mit den 29 Teilen der Soll-Liste
 * ({@link #SOLL_LISTE}, eingefroren in T-1): Jeder Teil wird vor dem Loeschen an der Quelle (die vorhandene
 * Installation, nur gelesen, und {@code jnidispatch.dll} aus dem JNA-JAR) und nach dem Kopieren gegen Groesse und
 * SHA-256 geprueft; {@code Stand.txt} nennt jede Pruefsumme. Fehlt die Quelle ganz, entsteht der Ordner ohne
 * Texterkennung, {@code Stand.txt} sagt es, und der Schritt meldet "uebersprungen" (der Build bleibt gruen). Ist die
 * Quelle da, aber falsch, scheitert der Bau; die Meldung nennt nur den Namen des Teils.
 *
 * <p>Installationspaket T-4: Dazu kommen {@code Liesmich.txt} (byte-gleich zu {@code docs/betrieb/liesmich.md}, in
 * {@link #ANLEITUNGEN}), {@code Lizenzen.txt} (die Uebersicht, byte-gleich zu {@code src/main/lizenzen/Lizenzen.txt})
 * und der Ordner {@code lizenzen} (byte-gleiche Kopie von {@code src/main/lizenzen} ohne die Uebersicht). Ist die
 * Texterkennung vollstaendig, packt {@link #zipBauen} den Ordner zu {@code target/SkillShield-<Version>.zip} (ein
 * oberster Ordner {@code SkillShield}), daneben liegt {@code SkillShield-<Version>.zip.sha256.txt} mit der SHA-256 der
 * ZIP. Ohne Quelle der Texterkennung entsteht keine ZIP; alte {@code SkillShield-*.zip} in {@code target} werden vor
 * dem Bau geloescht (AK-1 "genau eine"). Die Lizenztexte der Texterkennung muessen unter
 * {@code src/main/lizenzen/texterkennung} liegen, sonst scheitert der Bau (AK-28).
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
            new Kopie("Beispiel-Profil.txt", "beispiel-profil.txt"),
            // Erweitert durch installationspaket T-4: die Liesmich-Datei fuer Endnutzer (AK-30)
            new Kopie("Liesmich.txt", "liesmich.md"));

    static final String NAME_PAKET = "SkillShield";
    static final String NAME_JAR = "skillshield.jar";
    static final String NAME_SKRIPT = "SkillShield.cmd";
    static final String NAME_LIZENZ = "Lizenz-FlatLaf.txt";
    static final String NAME_STAND = "Stand.txt";
    static final String NAME_LAUFZEIT = "laufzeit";
    /** Der Ordner der Lizenztexte im Paket und die Uebersicht (installationspaket T-4, AK-27, AK-28). */
    static final String NAME_LIZENZEN = "lizenzen";
    static final String NAME_LIZENZEN_UEBERSICHT = "Lizenzen.txt";
    /** Der Unterordner der Lizenztexte der Texterkennung (unter {@code src/main/lizenzen} und im Paket). */
    static final String NAME_LIZENZEN_TEXTERKENNUNG = "texterkennung";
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

    /**
     * Ein Teil der Texterkennung: Pfad relativ zu {@code texterkennung/} (mit {@code /}), Groesse und SHA-256 (der
     * Soll-Wert aus {@code texterkennung-soll.txt}, eingefroren in installationspaket T-1).
     */
    record Teil(String pfad, long groesse, String sha256) { }

    /**
     * Die Quellen des Baus. {@code tesseract} ist der Ordner der vorhandenen Installation (nur gelesen) und
     * {@code jnidispatch} die Kopie von {@code jnidispatch.dll} aus dem JNA-JAR; {@code soll} ist die Liste der Teile
     * der Texterkennung. Fehlt {@code tesseract} (oder {@code libtesseract-5.dll} darin), gilt die Quelle als nicht
     * vorhanden: Das Paket entsteht ohne Texterkennung und ist als unvollstaendig gekennzeichnet. {@code lizenzen} ist
     * der Ordner {@code src/main/lizenzen} mit {@code Lizenzen.txt} und den Lizenztexten.
     */
    record Quellen(Path jar, Path skript, Path betrieb, Path lizenzen, Path tesseract, Path jnidispatch,
                   List<Teil> soll) { }

    /** Die Soll-Liste der Texterkennung (29 Zeilen {@code pfad;groesse;sha256}); sie bleibt in den Dokumenten. */
    static final Path SOLL_LISTE = Path.of("..", "docs", "features", "installationspaket",
            "texterkennung-soll.txt");
    static final String NAME_TEXTERKENNUNG = "texterkennung";
    static final String NAME_JNIDISPATCH = "jnidispatch.dll";
    static final String NAME_BIBLIOTHEK = "libtesseract-5.dll";
    static final String FEHLT_ZEILE = "Texterkennung: fehlt. Paket unvollständig, nicht weitergeben.";
    static final String ABBRUCH_OHNE_QUELLE = "Keine ZIP gebaut: Die Texterkennung fehlt (Quelle nicht vorhanden).";

    /**
     * Liest die Soll-Liste ({@code pfad;groesse;sha256}, LF oder CRLF, keine Leerzeilen). Jede Zeile muss genau drei
     * Felder haben, der Pfad relativ und ohne {@code ..}, die Groesse eine Zahl und die Summe 64 Hexzeichen sein.
     */
    static List<Teil> sollListe(Path datei) throws IOException {
        List<Teil> teile = new java.util.ArrayList<>();
        for (String zeile : Files.readAllLines(datei, StandardCharsets.UTF_8)) {
            if (zeile.isBlank()) {
                continue;
            }
            String[] f = zeile.strip().split(";", -1);
            if (f.length != 3 || !f[0].matches("[A-Za-z0-9._+/-]+") || f[0].startsWith("/")
                    || f[0].contains("..") ||!f[1].matches("[0-9]{1,12}") || !f[2].matches("[0-9a-f]{64}")) {
                throw new IllegalStateException("Die Soll-Liste der Texterkennung ist fehlerhaft (Zeile "
                        + (teile.size() + 1) + ")");
            }
            teile.add(new Teil(f[0], Long.parseLong(f[1]), f[2]));
        }
        return List.copyOf(teile);
    }

    /** Der Bauschritt in der Ausfuehrung {@code paket-bauen}; sonst uebersprungen. */
    @Test
    void paketBauen() throws Exception {
        assumeTrue("ja".equals(System.getProperty("skillshield.paketbau")),
                "nur in der Ausfuehrung paket-bauen (skillshield.paketbau=ja)");
        // Das Arbeitsverzeichnis ist das Modul skillshield-app: nur dessen target/SkillShield darf gebaut werden.
        // Vor jedem Loeschen: ohne jlink und jmods des Build-JDK gibt es keine Laufzeit und damit kein Paket.
        if (!Laufzeitbild.moeglich()) {
            throw new IllegalStateException("Das JDK 21 (Temurin) ist fuer den Bau vorausgesetzt: jlink oder jmods "
                    + "fehlen.");
        }
        Path tesseract = PaketVorab.quelle();
        boolean quelleDa = Files.isRegularFile(tesseract.resolve(NAME_BIBLIOTHEK));
        Path jnidispatch = quelleDa
                ? PaketVorab.jnidispatchKopie(Path.of("target", "paketbau-jna")).resolve(NAME_JNIDISPATCH) : null;
        Quellen quellen = new Quellen(Path.of(eigenschaft("skillshield.jar")), Path.of(eigenschaft("skillshield.cmd")),
                Path.of("..", "docs", "betrieb"), Path.of("src", "main", "lizenzen"), quelleDa ? tesseract : null,
                jnidispatch, sollListe(SOLL_LISTE));
        boolean vollstaendig = bauen(quellen, Path.of(eigenschaft("skillshield.paket")),
                Path.of("target", "SkillShield"), eigenschaft("skillshield.version"), LocalDate.now(),
                PaketBauSchritt::jlinkLaufzeit);
        assumeTrue(vollstaendig, ABBRUCH_OHNE_QUELLE);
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
     * @param q           die Quellen: gebaute JAR, Startskript, {@code docs/betrieb} und die Texterkennung
     * @param paketOrdner der Zielordner; muss {@code SkillShield} heissen und direkt unter {@code target} liegen
     * @param erwartet    der einzig erlaubte Zielordner ({@code target/SkillShield} des Moduls); {@code paketOrdner}
     *                    muss absolut und normalisiert genau dieser Pfad sein, und {@code target} darf kein Verweis
     *                    sein
     * @param version     die Version fuer {@code Stand.txt} (eine Zeile)
     * @param datum       das Datum des Baus fuer {@code Stand.txt}
     * @param laufzeit    baut die Java-Laufzeit nach {@code <paketOrdner>/laufzeit}; danach muss dort
     *                    {@code bin/javaw.exe} und eine {@code release}-Datei mit {@code JAVA_VERSION} liegen
     * @throws IllegalArgumentException wenn der Zielordner nicht {@code target/SkillShield} ist oder die Version
     *                                  mehr als eine Zeile hat (vor jedem Loeschen)
     * @throws IllegalStateException    wenn eine Quelle fehlt oder die JAR keine Lizenz enthaelt oder ein Teil der
     *                                  Texterkennung von der Soll-Liste abweicht (vor jedem Loeschen; der bisherige
     *                                  Ordner bleibt dann unveraendert) oder die gebaute Laufzeit unvollstaendig
     *                                  ist (die Meldung nennt den Teil)
     * @return ob der Ordner vollstaendig ist (mit Texterkennung); ohne Quelle der Texterkennung {@code false}, und
     *         {@code Stand.txt} nennt es
     */
    static boolean bauen(Quellen q, Path paketOrdner, Path erwartet, String version, LocalDate datum,
                         Laufzeitbauer laufzeit) throws IOException {
        Path paket = pruefeZiel(paketOrdner, erwartet);
        if (version == null || version.isBlank() || version.indexOf('\n') >= 0 || version.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("Version muss eine nicht leere Zeile sein");
        }
        if (!version.matches("[A-Za-z0-9._+-]{1,60}")) {
            throw new IllegalArgumentException("Version darf nur Buchstaben, Ziffern und . _ + - enthalten");
        }
        for (Path quelle : List.of(q.jar(), q.skript())) {
            pruefeQuelle(quelle);
        }
        for (Kopie kopie : ANLEITUNGEN) {
            pruefeQuelle(q.betrieb().resolve(kopie.quelle()));
        }
        pruefeQuelle(q.lizenzen().resolve(NAME_LIZENZEN_UEBERSICHT));
        List<String> lizenztexte = dateienUnter(q.lizenzen());
        byte[] lizenz = lizenzAusJar(q.jar());
        // Die Texterkennung: ohne Quelle entsteht ein Paket ohne sie (Stand.txt sagt es); mit Quelle muss jeder Teil
        // zur Soll-Liste passen, sonst scheitert der Bau (vor dem Loeschen, der bisherige Ordner bleibt).
        boolean mitTexterkennung = q.tesseract() != null && Files.isRegularFile(q.tesseract().resolve(NAME_BIBLIOTHEK));
        if (mitTexterkennung) {
            for (Teil teil : q.soll()) {
                pruefeTeil(quelleVon(q, teil), teil);
            }
            // AK-28: Ohne Lizenztexte der Texterkennung kommt keine Texterkennung ins Paket.
            if (lizenztexte.stream().noneMatch(n -> n.startsWith(NAME_LIZENZEN_TEXTERKENNUNG + "/"))) {
                throw new IllegalStateException("Lizenztexte der Texterkennung fehlen: "
                        + NAME_LIZENZEN + "/" + NAME_LIZENZEN_TEXTERKENNUNG);
            }
        }

        // Eine alte ZIP darf nie neben einem neuen Ordner liegen (AK-1 "genau eine", AK-8 "nie stillschweigend").
        alteZipsLoeschen(paket.getParent());
        Probenumgebung.loeschen(paket);
        Files.createDirectories(paket);
        kopiere(q.jar(), paket.resolve(NAME_JAR));
        kopiere(q.skript(), paket.resolve(NAME_SKRIPT));
        for (Kopie kopie : ANLEITUNGEN) {
            kopiere(q.betrieb().resolve(kopie.quelle()), paket.resolve(kopie.ziel()));
        }
        kopiere(q.lizenzen().resolve(NAME_LIZENZEN_UEBERSICHT), paket.resolve(NAME_LIZENZEN_UEBERSICHT));
        for (String relativ : lizenztexte) {
            Path ziel = paket.resolve(NAME_LIZENZEN).resolve(relativ);
            Files.createDirectories(ziel.getParent());
            kopiere(q.lizenzen().resolve(relativ), ziel);
        }
        Files.write(paket.resolve(NAME_LIZENZ), lizenz);
        Path laufzeitOrdner = paket.resolve(NAME_LAUFZEIT);
        laufzeit.bauen(laufzeitOrdner);
        if (!Files.isRegularFile(laufzeitOrdner.resolve("bin").resolve("javaw.exe"))) {
            throw new IllegalStateException("Die Java-Laufzeit ist unvollstaendig: " + NAME_LAUFZEIT
                    + "/bin/javaw.exe fehlt");
        }
        StringBuilder stand = new StringBuilder("SkillShield\nVersion: ").append(version).append("\nStand: ")
                .append(datum).append("\nSHA-256 ").append(NAME_JAR).append(": ")
                .append(sha256(paket.resolve(NAME_JAR))).append("\nJava-Laufzeit: ")
                .append(javaVersion(laufzeitOrdner)).append('\n');
        if (mitTexterkennung) {
            texterkennungKopieren(q, paket.resolve(NAME_TEXTERKENNUNG));
            stand.append(tesseractZeile()).append("\nSprachmodelle: deu, eng\n");
            for (Teil teil : q.soll()) {
                stand.append("SHA-256 ").append(NAME_TEXTERKENNUNG).append('/').append(teil.pfad()).append(": ")
                        .append(teil.sha256()).append('\n');
            }
        } else {
            stand.append(FEHLT_ZEILE).append('\n');
        }
        Files.write(paket.resolve(NAME_STAND), stand.toString().getBytes(StandardCharsets.UTF_8));
        if (mitTexterkennung) {
            Path zip = zipPfad(paket, version);
            zipBauen(paket, zip);
            Files.write(pruefsummenPfad(zip), pruefsummenZeile(zip).getBytes(StandardCharsets.UTF_8));
        }
        return mitTexterkennung;
    }

    /** Der Name der ZIP und der Pruefsummendatei (AK-1, AK-5): {@code SkillShield-<Version>.zip}. */
    static final String ZIP_VORNAME = NAME_PAKET + "-";
    static final String ZIP_ENDUNG = ".zip";
    static final String PRUEFSUMME_ENDUNG = ".sha256.txt";

    /** Die ZIP direkt neben dem Paketordner (in {@code target}): {@code SkillShield-<Version>.zip}. */
    static Path zipPfad(Path paket, String version) {
        return paket.toAbsolutePath().normalize().resolveSibling(ZIP_VORNAME + version + ZIP_ENDUNG);
    }

    /** Die Pruefsummendatei neben der ZIP: {@code <ZIP-Name>.sha256.txt}. */
    static Path pruefsummenPfad(Path zip) {
        return zip.resolveSibling(zip.getFileName() + PRUEFSUMME_ENDUNG);
    }

    /** Der Inhalt der Pruefsummendatei: eine Zeile {@code SHA-256 <ZIP-Name>: <hex>} mit LF am Ende (AK-5). */
    static String pruefsummenZeile(Path zip) throws IOException {
        return "SHA-256 " + zip.getFileName() + ": " + sha256(zip) + "\n";
    }

    /**
     * Loescht {@code SkillShield-*.zip} und {@code SkillShield-*.zip.sha256.txt} (nur normale Dateien, nur direkt in
     * {@code target}); Ordner und Verweise bleiben unberuehrt.
     */
    static void alteZipsLoeschen(Path target) throws IOException {
        if (target == null || !Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> dateien = Files.list(target)) {
            for (Path datei : dateien.toList()) {
                String name = datei.getFileName().toString();
                boolean zip = name.startsWith(ZIP_VORNAME)
                        && (name.endsWith(ZIP_ENDUNG) || name.endsWith(ZIP_ENDUNG + PRUEFSUMME_ENDUNG));
                if (zip && Files.isRegularFile(datei, LinkOption.NOFOLLOW_LINKS)) {
                    Files.delete(datei);
                }
            }
        }
    }

    /**
     * Die relativen Pfade (mit {@code /}) aller Dateien unter einem Ordner, sortiert, ohne {@code Lizenzen.txt} auf
     * der obersten Ebene (sie liegt im Paket oben). Verweise und andere Nicht-Dateien scheitern mit einem Satz, der
     * nur den Namen nennt.
     */
    static List<String> dateienUnter(Path ordner) throws IOException {
        if (!Files.isDirectory(ordner, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalStateException("Quelle fehlt: " + ordner.getFileName());
        }
        List<String> namen = new java.util.ArrayList<>();
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (a.isSymbolicLink() || a.isOther()) {
                    throw new IllegalStateException("Verweis in den Lizenztexten: " + p.getFileName());
                }
                String relativ = ordner.relativize(p).toString().replace('\\', '/');
                if (a.isRegularFile() && !relativ.equals(NAME_LIZENZEN_UEBERSICHT)) {
                    namen.add(relativ);
                }
            }
        }
        namen.sort(String::compareTo);
        return List.copyOf(namen);
    }

    /**
     * Packt den Paketordner zu einer ZIP mit dem einen obersten Ordner {@code SkillShield/} (AK-1): Eintragsnamen mit
     * {@code /}, Ordner mit {@code /} am Ende, sortiert, nur normale Dateien und Ordner (ein Verweis scheitert).
     * Die ZIP muss direkt neben dem Paketordner liegen und {@code SkillShield-<Version>.zip} heissen. Bei einem
     * Fehler bleibt keine halbe ZIP zurueck. Nur {@code java.util.zip}, kein Plugin.
     */
    static void zipBauen(Path paket, Path zip) throws IOException {
        Path wurzel = paket.toAbsolutePath().normalize();
        Path ziel = zip.toAbsolutePath().normalize();
        String name = ziel.getFileName().toString();
        if (!wurzel.getParent().equals(ziel.getParent()) || !name.startsWith(ZIP_VORNAME) || !name.endsWith(ZIP_ENDUNG)
                || !NAME_PAKET.equals(wurzel.getFileName().toString())) {
            throw new IllegalArgumentException("Die ZIP muss SkillShield-<Version>.zip neben dem Paketordner heissen");
        }
        try (OutputStream roh = Files.newOutputStream(ziel); ZipOutputStream aus = new ZipOutputStream(roh)) {
            List<Path> alle;
            try (Stream<Path> baum = Files.walk(wurzel)) {
                alle = baum.sorted().toList();
            }
            for (Path p : alle) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (a.isSymbolicLink() || a.isOther()) {
                    throw new IllegalStateException("Verweis im Paket: " + p.getFileName());
                }
                String relativ = wurzel.relativize(p).toString().replace('\\', '/');
                String eintrag = relativ.isEmpty() ? NAME_PAKET + "/"
                        : NAME_PAKET + "/" + relativ + (a.isDirectory() ? "/" : "");
                ZipEntry e = new ZipEntry(eintrag);
                e.setLastModifiedTime(a.lastModifiedTime());
                aus.putNextEntry(e);
                if (a.isRegularFile()) {
                    Files.copy(p, aus);
                }
                aus.closeEntry();
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(ziel);
            throw e;
        }
    }

    /**
     * Die Datei mit der gemessenen Version von Tesseract (eine Zeile, ein Wert; wie die Soll-Liste in den Dokumenten:
     * die Versionsnummer enthaelt eine lange Ziffernfolge, die der {@code TestdatenWaechterTest} im Testbaum nicht
     * duldet).
     */
    static final Path VERSION_DATEI = Path.of("..", "docs", "features", "installationspaket",
            "texterkennung-version.txt");

    /** Die Zeile {@code Tesseract: <Version>} fuer {@code Stand.txt}. */
    static String tesseractZeile() throws IOException {
        List<String> zeilen = Files.readAllLines(VERSION_DATEI, StandardCharsets.UTF_8);
        if (zeilen.size() != 1 || zeilen.get(0).isBlank()) {
            throw new IllegalStateException("Die Datei mit der Version der Texterkennung ist fehlerhaft.");
        }
        return "Tesseract: " + zeilen.get(0).strip();
    }

    /** Die Quelle eines Teils: {@code jnidispatch.dll} aus der Kopie des JNA-JAR, alles andere aus der Installation. */
    private static Path quelleVon(Quellen q, Teil teil) {
        if (teil.pfad().equals(NAME_JNIDISPATCH)) {
            if (q.jnidispatch() == null) {
                throw new IllegalStateException("Texterkennung: " + teil.pfad() + " fehlt.");
            }
            return q.jnidispatch();
        }
        return q.tesseract().resolve(teil.pfad());
    }

    /**
     * Ein Teil muss eine normale Datei mit Groesse und Pruefsumme des Soll-Werts sein; die Meldung nennt nur den
     * Namen.
     */
    private static void pruefeTeil(Path datei, Teil teil) throws IOException {
        if (!Files.isRegularFile(datei, LinkOption.NOFOLLOW_LINKS) || Files.size(datei) != teil.groesse()
                || !teil.sha256().equals(sha256(datei))) {
            throw new IllegalStateException("Texterkennung: " + teil.pfad()
                    + " fehlt oder weicht von der Soll-Liste ab (Groesse oder Pruefsumme).");
        }
    }

    /** Kopiert alle Teile nach {@code texterkennung/} und prueft die Kopien erneut gegen die Soll-Liste. */
    private static void texterkennungKopieren(Quellen q, Path ordner) throws IOException {
        Path normal = ordner.toAbsolutePath().normalize();
        for (Teil teil : q.soll()) {
            Path ziel = normal.resolve(teil.pfad()).normalize();
            if (!ziel.startsWith(normal) || ziel.equals(normal)) {
                throw new IllegalStateException("Texterkennung: " + teil.pfad() + " liegt nicht im Zielordner.");
            }
            Files.createDirectories(ziel.getParent());
            kopiere(quelleVon(q, teil), ziel);
            pruefeTeil(ziel, teil);
        }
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
        try (InputStream strom = Files.newInputStream(datei)) {
            MessageDigest summe = MessageDigest.getInstance("SHA-256");
            byte[] puffer = new byte[1 << 16];
            for (int n = strom.read(puffer); n >= 0; n = strom.read(puffer)) {
                summe.update(puffer, 0, n);
            }
            return HexFormat.of().formatHex(summe.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt", e);
        }
    }
}
