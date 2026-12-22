package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.ProfilDatei;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Prueft den fertigen Auslieferungsordner {@code skillshield-app/target/SkillShield} (einsatzreife T-4): Inhalt gegen
 * eine eigene, vom Bauschritt unabhaengige Positivliste (AK-11), nichts Gefaehrliches (AK-12, S-1), das Beispielprofil
 * (AK-13: laedt ohne Fehler, liefert am Referenz-Ticket die Fundliste {@link ReferenzTicketStand#BEISPIELPROFIL}),
 * Stand und Pruefsumme (AK-14) und Gleichheit mit den Quellen (AK-47, S-2). Laeuft im Lauf {@code jar-tests} nach dem
 * Paketbau; ohne die Systemeigenschaft {@code skillshield.paket} "uebersprungen". Fehlt der Ordner trotz gesetzter
 * Eigenschaft, schlaegt der Test fehl. Kein Fenster, kein Zugriff auf den Benutzerordner. Meldungen nennen nur
 * Dateinamen des Pakets, nie einen Inhalt.
 *
 * <p>Die Anleitungen im Paket sind die vorhandenen (erfundene Namen wie {@code SRV-APP07}); fuer sie gilt wie in
 * S-1 des Plans: keine Zeile des Referenz-Tickets (ab 20 Zeichen) und keiner der vier Werte E-Mail-Adresse, Name,
 * Rufnummer, Passwort. Das Beispielprofil enthaelt ausser seinen Regelwoertern {@code ArvisPro} und {@code ABR_STAGE}
 * keinen der Pflichtwerte (AK-26). Die JAR wird nicht auf Text geprueft (komprimiert); ihr Inhalt ist durch
 * {@code StartbareJarIT} und die Byte-Gleichheit mit der gebauten JAR belegt.
 */
class PaketInhaltIT {

    /**
     * Eigene Positivliste (AK-11): zehn Dateien. Umgestellt durch einsatzreife T-7: 8 -> 9 Dateien (neu:
     * {@code Erste-Schritte.txt}). Erweitert durch datei-import-stufe1 T-8: 9 -> 10 Dateien (neu:
     * {@code Anleitung-Dateien.txt}, AK-83).
     */
    static final Set<String> POSITIVLISTE = Set.of("skillshield.jar", "SkillShield.cmd", "Beispiel-Profil.txt",
            "Erste-Schritte.txt", "Anleitung-Tresor.txt", "Anleitung-Eigene-Begriffe.txt",
            "Anleitung-Profil-fuer-Administratoren.txt", "Anleitung-Dateien.txt", "Lizenz-FlatLaf.txt", "Stand.txt",
            // Erweitert durch installationspaket T-4: zehn -> zwoelf Dateien (AK-2, AK-27, AK-30)
            "Liesmich.txt", "Lizenzen.txt");

    /** Eigene Zuordnung Paketname zu Quelle unter {@code docs/betrieb} (AK-47), unabhaengig vom Bauschritt. */
    static final Map<String, String> QUELLEN = Map.of(
            "Erste-Schritte.txt", "erste-schritte.md",
            "Anleitung-Tresor.txt", "tresor-anleitung.md",
            "Anleitung-Eigene-Begriffe.txt", "eigene-begriffe-anleitung.md",
            "Anleitung-Profil-fuer-Administratoren.txt", "profil-anleitung.md",
            // Erweitert durch datei-import-stufe1 T-8 (AK-83)
            "Anleitung-Dateien.txt", "dateien-anleitung.md",
            "Beispiel-Profil.txt", "beispiel-profil.txt",
            // Erweitert durch installationspaket T-4 (AK-32: Liesmich byte-gleich zu ihrer Quelle)
            "Liesmich.txt", "liesmich.md");

    private static final Path DOCS = Path.of("..", "docs", "betrieb");
    private static final Path SKRIPT_QUELLE = Path.of("src", "main", "start", "SkillShield.cmd");

    /** Endungen, die nie im Paket liegen (AK-12); gilt fuer die oberste Ebene (ohne {@code laufzeit}). */
    private static final List<String> VERBOTENE_ENDUNGEN = List.of(".bin", ".class", ".java", ".xml", ".log");

    /**
     * Installationspaket T-2: Der Ordner der Java-Laufzeit und seine eigene, begruendete Liste (AK-3). Verboten sind
     * Klassen, Quelltext, Archive, Protokolle, Tresordateien, Debug-Symbole und Kopfdateien.
     */
    static final String LAUFZEIT = "laufzeit";
    private static final List<String> VERBOTENE_ENDUNGEN_LAUFZEIT = List.of(".class", ".java", ".jar", ".jmod", ".log",
            ".bin", ".pdb", ".map", ".h");

    /**
     * Die einzige JAR im Bild: {@code lib/jrt-fs.jar} legt {@code jlink} immer in ein Bild (Dateisystem fuer
     * {@code jrt:}). Sie gehoert zur Java-Laufzeit, nicht zu SkillShield (gemessen in installationspaket T-2; der Plan
     * kannte sie nicht).
     */
    private static final String JAR_DER_LAUFZEIT = "lib/jrt-fs.jar";

    /** Die {@code .exe}-Dateien in {@code laufzeit/bin} (gemessen in installationspaket T-1, ohne keytool.exe). */
    private static final List<String> LAUFZEIT_EXE = List.of("jabswitch.exe", "jaccessinspector.exe",
            "jaccesswalker.exe", "java.exe", "javaw.exe");

    /** Die Pflichtwerte, die das Beispielprofil als Regelwoerter enthalten darf (Programm und Schema). */
    private static final Set<String> REGELWOERTER = Set.of("ArvisPro", "ABR_STAGE");

    // ------------------------------------------------------------------ Hilfen

    private static Path paket() {
        String ordner = System.getProperty("skillshield.paket");
        assumeTrue(ordner != null, "nur im Lauf jar-tests nach package (skillshield.paket fehlt)");
        Path paket = Path.of(ordner);
        assertTrue(Files.isDirectory(paket), "der Auslieferungsordner fehlt (Ausfuehrung paket-bauen)");
        return paket;
    }

    /**
     * Die Namen der Dateien auf der obersten Ebene; jeder Eintrag muss eine normale Datei oder ein Ordner sein (kein
     * Verweis, nichts anderes).
     */
    private static List<String> dateinamen(Path paket) throws IOException {
        return obersteEbene(paket, false);
    }

    /** Die Namen der Ordner auf der obersten Ebene (installationspaket T-2: {@code laufzeit}). */
    private static List<String> ordnernamen(Path paket) throws IOException {
        return obersteEbene(paket, true);
    }

    private static List<String> obersteEbene(Path paket, boolean ordner) throws IOException {
        List<String> namen = new ArrayList<>();
        try (Stream<Path> eintraege = Files.list(paket)) {
            for (Path p : eintraege.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                assertTrue(!a.isSymbolicLink() && !a.isOther() && (a.isRegularFile() || a.isDirectory()),
                        p.getFileName() + " ist weder normale Datei noch Ordner (oder ein Verweis)");
                if (a.isDirectory() == ordner) {
                    namen.add(p.getFileName().toString());
                }
            }
        }
        namen.sort(String::compareTo);
        return namen;
    }

    /** Alle Dateien unter einem Ordner als relative Pfade mit {@code /}; Verweise und anderes scheitern. */
    private static List<String> alleDateien(Path ordner) throws IOException {
        List<String> namen = new ArrayList<>();
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                assertTrue(!a.isSymbolicLink() && !a.isOther(), "Verweis oder anderes im Paket: "
                        + ordner.relativize(p).toString().replace('\\', '/'));
                if (a.isRegularFile()) {
                    namen.add(ordner.relativize(p).toString().replace('\\', '/'));
                }
            }
        }
        namen.sort(String::compareTo);
        return namen;
    }

    /** Ob der relative Pfad in {@code laufzeit} nach der Liste verboten ist (keytool, Endungen; eine JAR erlaubt). */
    static boolean verbotenInLaufzeit(String relativerPfad) {
        String klein = relativerPfad.toLowerCase(Locale.ROOT);
        if (klein.endsWith("/keytool.exe") || klein.equals("keytool.exe")) {
            return true;
        }
        if (klein.equals(JAR_DER_LAUFZEIT)) {
            return false;
        }
        return VERBOTENE_ENDUNGEN_LAUFZEIT.stream().anyMatch(klein::endsWith);
    }

    /** Ob die Bytes den Text in ASCII oder in UTF-16LE enthalten (Manifeste in Programmen, nur zum Suchen). */
    static boolean enthaeltText(byte[] daten, String text) {
        String inhalt = new String(daten, StandardCharsets.ISO_8859_1);
        return inhalt.contains(text)
                || inhalt.contains(new String(text.getBytes(StandardCharsets.UTF_16LE), StandardCharsets.ISO_8859_1));
    }

    /** Abweichungen vom Soll: je Name "fehlt: ..." oder "unerwartet: ...". */
    static List<String> abweichungen(Set<String> soll, Collection<String> ist) {
        List<String> meldungen = new ArrayList<>();
        for (String name : new TreeSet<>(soll)) {
            if (!ist.contains(name)) {
                meldungen.add("fehlt: " + name);
            }
        }
        for (String name : new TreeSet<>(ist)) {
            if (!soll.contains(name)) {
                meldungen.add("unerwartet: " + name);
            }
        }
        return meldungen;
    }

    /** Verbotene Namen nach AK-12: das aktive Profil, Tresordateien, Quelltext, Berichte (nur Namen, ohne Inhalt). */
    static List<String> gefaehrlicheNamen(Collection<String> namen) {
        List<String> meldungen = new ArrayList<>();
        for (String name : namen) {
            String klein = name.toLowerCase(Locale.ROOT);
            if (klein.equals("skillshield-profil.txt")) {
                meldungen.add("aktives Profil: " + name);
            }
            for (String endung : VERBOTENE_ENDUNGEN) {
                if (klein.endsWith(endung)) {
                    meldungen.add("verbotene Endung " + endung + ": " + name);
                }
            }
        }
        return meldungen;
    }

    private static String text(Path datei) throws IOException {
        return new String(Files.readAllBytes(datei), StandardCharsets.UTF_8);
    }

    /** Die Zeilen des Referenz-Tickets ab 20 Zeichen (getrimmt): keine darf irgendwo im Paket stehen (S-1). */
    private static List<String> ticketZeilen() {
        return ReferenzTicketStand.ticket().lines().map(String::strip).filter(z -> z.length() >= 20).toList();
    }

    /** Die vier Werte aus S-1: E-Mail-Adresse, Name, Rufnummer und Passwort des Referenz-Tickets. */
    private static List<String> werteAusS1() {
        List<String> werte = new ArrayList<>(ReferenzTicketStand.PFLICHT_SCHUTZ.subList(0, 3));
        werte.add("Sommer2026!");
        return werte;
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    // ------------------------------------------------------------------ AK-11

    @Test
    void ordnerEnthaeltGenauDiePositivliste_dazuDieOrdnerLaufzeitUndTexterkennung_keineVerweise()
            throws IOException {
        // Umgestellt durch installationspaket T-2: oben zehn Dateien plus der Ordner laufzeit (vorher keine Ordner).
        // Erweitert durch T-3: dazu der Ordner texterkennung, wenn die Quelle beim Bau da war (sonst Zeile "fehlt").
        // Erweitert durch T-4: dazu der Ordner lizenzen (immer).
        List<String> namen = dateinamen(paket());
        assertEquals(List.of(), abweichungen(POSITIVLISTE, namen), "Positivliste");
        assertEquals(POSITIVLISTE.size(), namen.size(), "keine Datei doppelt");
        assertEquals(texterkennungFehlt() ? List.of(LAUFZEIT, LIZENZEN) : List.of(LAUFZEIT, LIZENZEN, TEXTERKENNUNG),
                ordnernamen(paket()), "Ordner auf der obersten Ebene");
    }

    // ------------------------------------------------------------------ Texterkennung (installationspaket T-3)

    /** Der Ordner der Texterkennung im Paket (AK-2). */
    static final String TEXTERKENNUNG = "texterkennung";
    private static final Path SOLL_LISTE = PaketBauSchritt.SOLL_LISTE;

    /** Die Namen der 29 Teile, eigene Liste (AK-2): 26 DLLs, jnidispatch.dll und die beiden Modelle. */
    static final List<String> TEXTERKENNUNG_NAMEN = List.of("jnidispatch.dll", "libarchive-13.dll", "libb2-1.dll",
            "libbz2-1.dll", "libcrypto-3-x64.dll", "libdeflate.dll", "libexpat-1.dll", "libgcc_s_seh-1.dll",
            "libgif-7.dll", "libiconv-2.dll", "libjbig-0.dll", "libjpeg-8.dll", "libLerc.dll", "libleptonica-6.dll",
            "liblz4.dll", "liblzma-5.dll", "libopenjp2-7.dll", "libpng16-16.dll", "libsharpyuv-0.dll",
            "libstdc++-6.dll", "libtesseract-5.dll", "libtiff-6.dll", "libwebp-7.dll", "libwebpmux-3.dll",
            "libwinpthread-1.dll", "libzstd.dll", "tessdata/deu.traineddata", "tessdata/eng.traineddata",
            "zlib1.dll");

    /** Ob {@code Stand.txt} sagt, dass die Texterkennung fehlt (Bau ohne Quelle). */
    private static boolean texterkennungFehlt() throws IOException {
        List<String> zeilen = Files.readAllLines(paket().resolve("Stand.txt"), StandardCharsets.UTF_8);
        boolean sagtFehlt = zeilen.contains(PaketBauSchritt.FEHLT_ZEILE);
        assertEquals(sagtFehlt, !Files.exists(paket().resolve(TEXTERKENNUNG)),
                "Stand.txt und der Ordner texterkennung sind nicht widerspruchsfrei");
        return sagtFehlt;
    }

    private static Path texterkennung() throws IOException {
        assumeTrue(!texterkennungFehlt(), "uebersprungen, nicht geprueft: Das Paket wurde ohne Texterkennung gebaut");
        return paket().resolve(TEXTERKENNUNG);
    }

    @Test
    void texterkennung_enthaeltGenauDieNeunundzwanzigTeile_nachEigenerNamensliste() throws IOException {
        Path ordner = texterkennung();
        assertEquals(29, TEXTERKENNUNG_NAMEN.size());
        assertEquals(TEXTERKENNUNG_NAMEN.stream().sorted().toList(), alleDateien(ordner), "Dateien in texterkennung");
        try (Stream<Path> s = Files.list(ordner)) {
            assertEquals(List.of("tessdata"), s.filter(Files::isDirectory).map(p -> p.getFileName().toString())
                    .toList(), "ein Unterordner");
        }
    }

    @Test
    void texterkennung_jedeDateiHatGroesseUndPruefsummeDerSollListe_dieFuenfHauptdateienStimmen()
            throws IOException {
        Path ordner = texterkennung();
        List<PaketBauSchritt.Teil> soll = PaketBauSchritt.sollListe(SOLL_LISTE);
        assertEquals(TEXTERKENNUNG_NAMEN.stream().sorted().toList(),
                soll.stream().map(PaketBauSchritt.Teil::pfad).sorted().toList(),
                "die Soll-Liste und die eigene Namensliste nennen dieselben Teile");
        for (PaketBauSchritt.Teil t : soll) {
            Path datei = ordner.resolve(t.pfad());
            assertEquals(t.groesse(), Files.size(datei), "Groesse: " + t.pfad());
            assertEquals(t.sha256(), PaketBauSchritt.sha256(datei), "Pruefsumme: " + t.pfad());
        }
        // AK-23: die fuenf Hauptdateien (Programmbibliothek, Leptonica, beide Modelle, jnidispatch) sind darin
        for (String name : List.of("libtesseract-5.dll", "libleptonica-6.dll", "tessdata/deu.traineddata",
                "tessdata/eng.traineddata", "jnidispatch.dll")) {
            assertTrue(soll.stream().anyMatch(t -> t.pfad().equals(name)), name);
        }
    }

    @Test
    void stand_nenntTesseractSprachmodelleUndAlleNeunundzwanzigPruefsummen_ohneAnderesZuVerlieren()
            throws IOException {
        texterkennung();
        List<String> zeilen = Files.readAllLines(paket().resolve("Stand.txt"), StandardCharsets.UTF_8);
        assertTrue(zeilen.size() >= 5 + 2 + 29, "Zeilen in Stand.txt: " + zeilen.size());
        assertTrue(zeilen.contains(PaketBauSchritt.tesseractZeile()), "Zeile Tesseract");
        assertTrue(PaketBauSchritt.tesseractZeile().startsWith("Tesseract: 5.4.0 "));
        assertTrue(zeilen.contains("Sprachmodelle: deu, eng"));
        for (PaketBauSchritt.Teil t : PaketBauSchritt.sollListe(SOLL_LISTE)) {
            assertTrue(zeilen.contains("SHA-256 texterkennung/" + t.pfad() + ": " + t.sha256()), t.pfad());
        }
        assertEquals(29, zeilen.stream().filter(z -> z.startsWith("SHA-256 texterkennung/")).count());
        assertFalse(zeilen.contains(PaketBauSchritt.FEHLT_ZEILE));
    }

    @Test
    void stand_ohneTexterkennung_nenntDieZeileFehlt_undDerOrdnerFehlt() throws IOException {
        assumeTrue(texterkennungFehlt(), "uebersprungen: Das Paket wurde mit Texterkennung gebaut");
        assertFalse(Files.exists(paket().resolve(TEXTERKENNUNG)));
        assertEquals("Texterkennung: fehlt. Paket unvollständig, nicht weitergeben.", PaketBauSchritt.FEHLT_ZEILE);
    }

    // ------------------------------------------------------------------ Laufzeit (installationspaket T-2)

    @Test
    void laufzeit_hatJavaUndJavawUndLegalUndRelease_dieExeListeIstDieGemessene_keinKeytool() throws IOException {
        Path laufzeit = paket().resolve(LAUFZEIT);
        assertTrue(Files.isRegularFile(laufzeit.resolve("bin").resolve("java.exe")), "bin/java.exe");
        assertTrue(Files.isRegularFile(laufzeit.resolve("bin").resolve("javaw.exe")), "bin/javaw.exe");
        assertTrue(Files.isRegularFile(laufzeit.resolve("release")), "release");
        try (Stream<Path> legal = Files.list(laufzeit.resolve("legal"))) {
            assertTrue(legal.findAny().isPresent(), "legal/ mit den Lizenztexten der Laufzeit bleibt erhalten");
        }
        try (Stream<Path> bin = Files.list(laufzeit.resolve("bin"))) {
            assertEquals(LAUFZEIT_EXE, bin.map(p -> p.getFileName().toString())
                    .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".exe")).sorted().toList(), "exe-Liste in bin");
        }
        assertEquals(List.of(), alleDateien(laufzeit).stream()
                .filter(n -> n.toLowerCase(Locale.ROOT).endsWith("keytool.exe")).toList(), "kein keytool.exe");
    }

    @Test
    void laufzeit_enthaeltKeineKlassenArchiveQuelltextProtokolleTresordateienDebugSymboleKopfdateien()
            throws IOException {
        List<String> funde = alleDateien(paket().resolve(LAUFZEIT)).stream()
                .filter(PaketInhaltIT::verbotenInLaufzeit).toList();
        assertEquals(List.of(), funde, "verbotene Dateien in laufzeit");
        assertEquals(List.of(), alleDateien(paket().resolve(LAUFZEIT)).stream()
                .filter(n -> n.substring(n.lastIndexOf('/') + 1).startsWith("skillshield-tresor")).toList());
    }

    /** AK-15 [L] und AK-16 [L]: nichts im Paket fordert Adminrechte, installiert oder legt Verknuepfungen an. */
    @Test
    void paket_keineDateiFordertAdminrechte_keinInstallerKeineSkripteKeineVerknuepfungen() throws IOException {
        Path paket = paket();
        for (String name : alleDateien(paket)) {
            String klein = name.toLowerCase(Locale.ROOT);
            for (String endung : List.of(".msi", ".ps1", ".vbs", ".lnk", ".url")) {
                assertFalse(klein.endsWith(endung), "Datei mit Endung " + endung + ": " + name);
            }
            if (klein.endsWith(".exe") || klein.endsWith(".dll")) {
                byte[] daten = Files.readAllBytes(paket.resolve(name));
                assertFalse(enthaeltText(daten, "requireAdministrator"), "fordert Administratorrechte: " + name);
                assertFalse(enthaeltText(daten, "highestAvailable"), "fordert hoechste Rechte: " + name);
            }
        }
    }

    // ------------------------------------------------------------------ AK-12, S-1, S-2

    @Test
    void nichtsGefaehrlichesImPaket_keinAktivesProfil_keineTresordatei_keinQuelltext_keinTicket() throws IOException {
        Path paket = paket();
        List<String> namen = dateinamen(paket);
        assertEquals(List.of(), gefaehrlicheNamen(namen), "gefaehrliche Dateinamen");
        try (ZipFile jar = new ZipFile(paket.resolve("skillshield.jar").toFile())) {
            for (ZipEntry e : Collections.list(jar.entries())) {
                assertFalse(e.getName().startsWith("de/skillshield/app/paket/"), "Testklasse in der JAR");
                assertFalse(e.getName().contains("referenz-ticket"), "Referenz-Ticket in der JAR");
            }
        }
        List<String> zeilen = ticketZeilen();
        assertTrue(zeilen.size() >= 8, "das Referenz-Ticket hat Zeilen ab 20 Zeichen");
        List<String> werte = werteAusS1();
        for (String name : namen) {
            if (name.equals("skillshield.jar")) {
                continue;
            }
            String inhalt = text(paket.resolve(name));
            for (int i = 0; i < zeilen.size(); i++) {
                assertFalse(inhalt.contains(zeilen.get(i)), name + " enthaelt Zeile " + i + " des Referenz-Tickets");
            }
            for (int i = 0; i < werte.size(); i++) {
                assertFalse(inhalt.contains(werte.get(i)), name + " enthaelt Wert " + i + " aus S-1");
            }
        }
    }

    @Test
    void ausserDenDreiLangenAnleitungen_enthaeltKeineDateiEinenPflichtwert_dasBeispielprofilNurSeineRegelwoerter()
            throws IOException {
        Path paket = paket();
        // Umgestellt durch einsatzreife T-7: dazu Erste-Schritte.txt (neue Anleitung, strenge Pruefung AK-12, P-2).
        // Erweitert durch installationspaket T-4: die strenge Pruefung gilt auch fuer Liesmich.txt und Lizenzen.txt.
        for (String name : List.of("Beispiel-Profil.txt", "Erste-Schritte.txt", "Lizenz-FlatLaf.txt", "Stand.txt",
                "SkillShield.cmd", "Liesmich.txt", "Lizenzen.txt")) {
            String inhalt = text(paket.resolve(name));
            List<String> pflicht = ReferenzTicketStand.PFLICHT_SCHUTZ;
            for (int i = 0; i < pflicht.size(); i++) {
                boolean erlaubt = name.equals("Beispiel-Profil.txt") && REGELWOERTER.contains(pflicht.get(i));
                assertTrue(erlaubt || !inhalt.contains(pflicht.get(i)), name + " enthaelt Pflichtwert " + i);
            }
        }
    }

    @Test
    void startskriptImPaket_istDasUnveraenderteSkriptDerQuelle() throws IOException {
        assertArrayEquals(Files.readAllBytes(SKRIPT_QUELLE), Files.readAllBytes(paket().resolve("SkillShield.cmd")),
                "SkillShield.cmd im Paket gleich src/main/start/SkillShield.cmd");
    }

    // ------------------------------------------------------------------ AK-47

    @Test
    void anleitungenUndBeispielprofil_sindByteGleichZuIhrerQuelle_keineZweiteFassung() throws IOException {
        Path paket = paket();
        // Umgestellt durch einsatzreife T-7: 4 -> 5 (Erste-Schritte.txt); durch datei-import-stufe1 T-8: 5 -> 6
        // Erweitert durch installationspaket T-4: 6 -> 7 (Liesmich.txt)
        assertEquals(7, QUELLEN.size());
        for (Map.Entry<String, String> e : QUELLEN.entrySet()) {
            assertTrue(Files.isRegularFile(DOCS.resolve(e.getValue())), "Quelle fehlt: " + e.getValue());
            assertArrayEquals(Files.readAllBytes(DOCS.resolve(e.getValue())),
                    Files.readAllBytes(paket.resolve(e.getKey())), e.getKey() + " gleich " + e.getValue());
        }
    }

    @Test
    void jarImPaket_istByteGleichZurGebautenJar_lizenzByteGleichZumEintragDerJar() throws IOException {
        Path paket = paket();
        String gebaut = System.getProperty("skillshield.jar");
        assumeTrue(gebaut != null, "skillshield.jar fehlt");
        assertArrayEquals(Files.readAllBytes(Path.of(gebaut)), Files.readAllBytes(paket.resolve("skillshield.jar")),
                "skillshield.jar im Paket gleich der gebauten JAR");
        try (ZipFile jar = new ZipFile(paket.resolve("skillshield.jar").toFile())) {
            ZipEntry lizenz = jar.getEntry("META-INF/LICENSE");
            assertTrue(lizenz != null, "die JAR enthaelt META-INF/LICENSE");
            try (InputStream strom = jar.getInputStream(lizenz)) {
                assertArrayEquals(strom.readAllBytes(), Files.readAllBytes(paket.resolve("Lizenz-FlatLaf.txt")),
                        "Lizenz-FlatLaf.txt gleich dem Eintrag");
            }
        }
        assertTrue(text(paket.resolve("Lizenz-FlatLaf.txt")).contains("Apache License"), "Lizenztext von FlatLaf");
    }

    // ------------------------------------------------------------------ AK-14

    @Test
    void standDatei_nenntVersionDatumUndPruefsummeDerJarImPaket() throws IOException {
        Path paket = paket();
        byte[] roh = Files.readAllBytes(paket.resolve("Stand.txt"));
        String stand = new String(roh, StandardCharsets.UTF_8);
        assertArrayEquals(roh, stand.getBytes(StandardCharsets.UTF_8), "gueltiges UTF-8");
        assertFalse(stand.contains("\r"), "nur LF");
        assertTrue(stand.endsWith("\n"), "endet mit einem Zeilenende");
        List<String> zeilen = stand.lines().toList();
        // Umgestellt durch installationspaket T-2: mindestens fuenf Zeilen, die ersten vier wie bisher; Zeile 5 nennt
        // die Java-Version der Laufzeit (JAVA_VERSION aus laufzeit/release).
        assertTrue(zeilen.size() >= 5, "mindestens fuenf Zeilen");
        assertEquals("Java-Laufzeit: " + PaketBauSchritt.javaVersion(paket.resolve(LAUFZEIT)), zeilen.get(4),
                "Zeile Java-Laufzeit");

        assertTrue(zeilen.get(1).startsWith("Version: ") && zeilen.get(1).length() > "Version: ".length(),
                "Zeile Version");
        assertTrue(zeilen.get(2).startsWith("Stand: "), "Zeile Stand");
        LocalDate datum = LocalDate.parse(zeilen.get(2).substring("Stand: ".length()));
        assertFalse(datum.isAfter(LocalDate.now()), "das Datum liegt nicht in der Zukunft");

        String praefix = "SHA-256 skillshield.jar: ";
        assertTrue(zeilen.get(3).startsWith(praefix), "Zeile Pruefsumme");
        String summe = zeilen.get(3).substring(praefix.length());
        assertTrue(summe.matches("[0-9a-f]{64}"), "64 Kleinbuchstaben und Ziffern");
        assertEquals(PaketBauSchritt.sha256(paket.resolve("skillshield.jar")), summe,
                "Pruefsumme neu berechnet gleich der Zeile");
    }

    // ------------------------------------------------------------------ AK-13 (ohne Fenster)

    @Test
    void beispielprofil_beginntMitKommentaren_ladenOhneFehler_liefertAmTicketDieFundlisteBeispielprofil(
            @TempDir Path probe) throws IOException {
        Path datei = paket().resolve("Beispiel-Profil.txt");
        assertFalse(datei.getFileName().toString().equalsIgnoreCase(ProfilDatei.DATEINAME),
                "anderer Name als das aktive Profil");

        List<String> zeilen = Files.readAllLines(datei, StandardCharsets.UTF_8);
        int ersteOhneKommentar = 0;
        while (ersteOhneKommentar < zeilen.size() && zeilen.get(ersteOhneKommentar).startsWith("#")) {
            ersteOhneKommentar++;
        }
        String kopf = String.join("\n", zeilen.subList(0, ersteOhneKommentar));
        assertTrue(ersteOhneKommentar >= 3, "beginnt mit Kommentarzeilen");
        assertTrue(kopf.contains("umbenennen"), "sagt, dass die Kopie umbenannt wird");
        assertTrue(kopf.contains(ProfilDatei.DATEINAME), "nennt den aktiven Namen");
        assertTrue(kopf.contains("erfunden"), "sagt, dass alle Namen erfunden sind");

        // unter dem festen Namen in einem Probeordner laden, wie das Programm es neben der JAR tut
        Files.copy(datei, probe.resolve(ProfilDatei.DATEINAME));
        ProfilZustand zustand = ProfilDatei.laden(probe);
        assertEquals(ProfilZustand.Art.GELADEN, zustand.art(),
                "Beispielprofil laedt ohne Fehler (Fehler: " + zustand.fehler().size() + ")");
        assertEquals(List.of(), zustand.fehler(), "keine Profilfehler");

        List<String> ist = new ArrayList<>();
        new ProfilScanner(TextScanner.standard(), zustand.erkenner()).scan(ReferenzTicketStand.ticket())
                .forEach(f -> ist.add(beschreibe(f)));
        assertEquals(ReferenzTicketStand.BEISPIELPROFIL, ist, "Fundliste am Referenz-Ticket gleich BEISPIELPROFIL");
    }

    // ------------------------------------------------------------------ ZIP (installationspaket T-4: AK-1, AK-4, AK-5)

    /** Der Ordner der Lizenztexte im Paket (AK-28) und seine Quelle im Projekt. */
    static final String LIZENZEN = "lizenzen";
    private static final Path LIZENZEN_QUELLE = Path.of("src", "main", "lizenzen");

    private static Path target() {
        return paket().toAbsolutePath().normalize().getParent();
    }

    private static String version() throws IOException {
        String zeile = Files.readAllLines(paket().resolve("Stand.txt"), StandardCharsets.UTF_8).get(1);
        assertTrue(zeile.startsWith("Version: "), "Zeile Version in Stand.txt");
        return zeile.substring("Version: ".length());
    }

    private static List<String> namenImTarget(String vorne, String hinten) throws IOException {
        try (Stream<Path> s = Files.list(target())) {
            return s.map(p -> p.getFileName().toString()).filter(n -> n.startsWith(vorne) && n.endsWith(hinten))
                    .sorted().toList();
        }
    }

    @Test
    void zip_genauEineMitDerVersionImNamen_diePruefsummendateiStimmt_ohneTexterkennungKeineZip() throws IOException {
        List<String> zips = namenImTarget("SkillShield-", ".zip");
        List<String> summen = namenImTarget("SkillShield-", ".zip.sha256.txt");
        if (texterkennungFehlt()) {
            assertEquals(List.of(), zips, "AK-8: ohne Texterkennung entsteht keine ZIP");
            assertEquals(List.of(), summen, "und keine Pruefsummendatei");
            return;
        }
        String name = "SkillShield-" + version() + ".zip";
        assertEquals(List.of(name), zips, "AK-1: genau eine ZIP, der Name nennt Programm und Version");
        assertEquals(List.of(name + ".sha256.txt"), summen, "genau eine Pruefsummendatei");
        byte[] roh = Files.readAllBytes(target().resolve(name + ".sha256.txt"));
        assertEquals("SHA-256 " + name + ": " + PaketBauSchritt.sha256(target().resolve(name)) + "\n",
                new String(roh, StandardCharsets.UTF_8), "AK-5: die Pruefsumme stimmt mit der ZIP ueberein");
        assertTrue(Files.size(target().resolve(name)) > Files.size(paket().resolve("skillshield.jar")),
                "die ZIP enthaelt mehr als die JAR");
    }

    @Test
    void laengsterPfadImPaket_hatHoechstens150Zeichen_AK4() throws IOException {
        Path paket = paket();
        String laengster = "";
        try (Stream<Path> baum = Files.walk(paket)) {
            for (Path p : baum.toList()) {
                String relativ = paket.relativize(p).toString().replace('\\', '/');
                if (relativ.length() > laengster.length()) {
                    laengster = relativ;
                }
            }
        }
        assertTrue(laengster.length() <= 150, "laengster Pfad hat " + laengster.length() + " Zeichen: " + laengster);
    }

    // ------------------------------------------------------------------ Lizenzen (T-4: AK-27, AK-28)

    /** Eine Zeile der Tabelle in {@code Lizenzen.txt}: Komponente, Version, Lizenz, Dateien, Ort des Lizenztexts. */
    record Eintrag(String komponente, String version, String lizenz, List<String> dateien, List<String> texte) { }

    /** Die Tabellenzeilen von {@code Lizenzen.txt} (fuenf Felder, getrennt durch {@code " | "}). */
    static List<Eintrag> eintraege(String text) {
        List<Eintrag> liste = new ArrayList<>();
        for (String zeile : text.split("\n", -1)) {
            String[] f = zeile.split(" \\| ", -1);
            boolean kopf = zeile.startsWith("Komponente | ") || zeile.startsWith("Aufbau ");
            if (f.length == 5 && !kopf) {
                liste.add(new Eintrag(f[0].strip(), f[1].strip(), f[2].strip(), aufteilen(f[3]), aufteilen(f[4])));
            }
        }
        return liste;
    }

    private static List<String> aufteilen(String spalte) {
        return List.of(spalte.strip().split(", ")).stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    /** Die Pfade, die {@code Lizenzen.txt} als Dateien im Paket nennt (Spalte 4). */
    private static Set<String> genannteDateien(List<Eintrag> eintraege) {
        Set<String> alle = new TreeSet<>();
        eintraege.forEach(e -> alle.addAll(e.dateien()));
        return alle;
    }

    /**
     * Die Komponenten, die {@code skillshield.jar} mitbringt: die erlaubten Bibliotheks-Pakete in der JAR (AK-27). Ein
     * Eintrag der JAR mit anderem Anfang scheitert; dann fehlt die Bibliothek in {@code Lizenzen.txt} und hier.
     */
    private static final Map<String, String> BIBLIOTHEKEN_IN_JAR = Map.of(
            "com/formdev/flatlaf/", "flatlaf", "com/sun/jna/", "jna", "org/apache/pdfbox/", "pdfbox",
            "org/apache/fontbox/", "fontbox", "org/apache/commons/logging/", "commons-logging");

    @Test
    void lizenzen_jedeDateiDerTexterkennungUndJedeBibliothekDerJarHatEinenEintrag_AK27() throws IOException {
        String text = text(paket().resolve("Lizenzen.txt"));
        List<Eintrag> eintraege = eintraege(text);
        assertTrue(eintraege.size() >= 37, "Eintraege in Lizenzen.txt: " + eintraege.size());
        Set<String> genannt = genannteDateien(eintraege);
        // die Texterkennung: jede DLL und jedes Modell (nur wenn das Paket sie enthaelt)
        if (!texterkennungFehlt()) {
            Path te = paket().resolve(TEXTERKENNUNG);
            List<String> ohneEintrag = new ArrayList<>();
            for (String datei : alleDateien(te)) {
                if (!genannt.contains(TEXTERKENNUNG + "/" + datei)) {
                    ohneEintrag.add(datei);
                }
            }
            assertEquals(List.of(), ohneEintrag, "Dateien der Texterkennung ohne Eintrag in Lizenzen.txt");
            for (String datei : TEXTERKENNUNG_NAMEN) {
                assertTrue(genannt.contains(TEXTERKENNUNG + "/" + datei), "kein Eintrag fuer " + datei);
            }
        }
        // die Bibliotheken in der JAR: jede bekannte hat einen Eintrag, und die JAR enthaelt keine andere
        Set<String> gefunden = new TreeSet<>();
        List<String> unbekannt = new ArrayList<>();
        try (ZipFile jar = new ZipFile(paket().resolve("skillshield.jar").toFile())) {
            for (ZipEntry e : Collections.list(jar.entries())) {
                String name = e.getName();
                if (name.startsWith("de/skillshield/") || name.startsWith("META-INF/") || name.endsWith("/")
                        || !name.contains("/")) {
                    continue;
                }
                String bib = BIBLIOTHEKEN_IN_JAR.entrySet().stream().filter(b -> name.startsWith(b.getKey()))
                        .map(Map.Entry::getValue).findFirst().orElse(null);
                if (bib == null) {
                    unbekannt.add(name.substring(0, name.indexOf('/') + 1));
                } else {
                    gefunden.add(bib);
                }
            }
        }
        assertEquals(List.of(), unbekannt.stream().distinct().sorted().toList(),
                "Teile in der JAR, die in Lizenzen.txt und hier nicht bekannt sind");
        assertEquals(new TreeSet<>(BIBLIOTHEKEN_IN_JAR.values()), gefunden, "alle Bibliotheken sind in der JAR");
        for (String bib : gefunden) {
            assertTrue(eintraege.stream().anyMatch(e -> e.dateien().contains("skillshield.jar")
                    && e.komponente().toLowerCase(Locale.ROOT).contains(bib)), "kein Eintrag fuer " + bib);
        }
        assertTrue(eintraege.stream().anyMatch(e -> e.komponente().toLowerCase(Locale.ROOT).contains("pdfbox-io")),
                "pdfbox-io hat einen eigenen Eintrag");
        // die Laufzeit und die Modelle
        assertTrue(genannt.contains("laufzeit/"), "Eintrag fuer die Java-Laufzeit");
        assertTrue(genannt.contains("texterkennung/tessdata/deu.traineddata"), "Eintrag fuer das Modell deu");
        assertTrue(genannt.contains("texterkennung/tessdata/eng.traineddata"), "Eintrag fuer das Modell eng");
        assertTrue(genannt.contains("texterkennung/libtesseract-5.dll"), "Eintrag fuer Tesseract");
        for (Eintrag e : eintraege) {
            assertFalse(e.version().isBlank() || e.lizenz().isBlank(), "Version und Lizenz fehlen: " + e.komponente());
        }
    }

    @Test
    void lizenzen_jederGenannteTextLiegtImPaket_undJederTextDesOrdnersIstGenannt_AK28() throws IOException {
        Path paket = paket();
        String text = text(paket.resolve("Lizenzen.txt"));
        List<Eintrag> eintraege = eintraege(text);
        List<String> fehlen = new ArrayList<>();
        for (Eintrag e : eintraege) {
            assertFalse(e.texte().isEmpty(), "kein Lizenztext genannt: " + e.komponente());
            for (String pfad : e.texte()) {
                assertTrue(!pfad.startsWith("/") && !pfad.contains(".."), "Pfad im Paket: " + pfad);
                Path datei = paket.resolve(pfad);
                if (pfad.endsWith("/") ? !Files.isDirectory(datei) : !Files.isRegularFile(datei)) {
                    fehlen.add(pfad);
                }
            }
        }
        assertEquals(List.of(), fehlen, "genannte Lizenztexte, die im Paket fehlen");
        try (Stream<Path> legal = Files.list(paket.resolve(LAUFZEIT).resolve("legal"))) {
            assertTrue(legal.findAny().isPresent(), "laufzeit/legal/ ist nicht leer");
        }
        assertTrue(Files.isRegularFile(paket.resolve("Lizenz-FlatLaf.txt")));
        List<String> ungenannt = new ArrayList<>();
        for (String datei : alleDateien(paket.resolve(LIZENZEN))) {
            boolean genannt = text.contains(LIZENZEN + "/" + datei)
                    || (datei.startsWith("texterkennung/") && text.contains(datei.substring(datei.indexOf('/') + 1)));
            if (!genannt) {
                ungenannt.add(datei);
            }
        }
        assertEquals(List.of(), ungenannt, "Texte im Ordner lizenzen, die Lizenzen.txt nicht nennt");
    }

    @Test
    void lizenzen_derOrdnerUndDieUebersichtSindByteGleichZurQuelle_dieTexteDerTexterkennungSindDa()
            throws IOException {
        Path paket = paket();
        assertArrayEquals(Files.readAllBytes(LIZENZEN_QUELLE.resolve("Lizenzen.txt")),
                Files.readAllBytes(paket.resolve("Lizenzen.txt")), "Lizenzen.txt gleich ihrer Quelle");
        List<String> quelle = alleDateien(LIZENZEN_QUELLE).stream().filter(n -> !n.equals("Lizenzen.txt")).toList();
        assertEquals(quelle, alleDateien(paket.resolve(LIZENZEN)), "dieselben Dateien wie src/main/lizenzen");
        for (String datei : quelle) {
            assertArrayEquals(Files.readAllBytes(LIZENZEN_QUELLE.resolve(datei)),
                    Files.readAllBytes(paket.resolve(LIZENZEN).resolve(datei)), datei);
        }
        assertTrue(quelle.contains("texterkennung/QUELLEN.txt"), "QUELLEN.txt kommt mit ins Paket");
        assertTrue(quelle.stream().filter(n -> n.startsWith("texterkennung/")).count() >= 40,
                "die 39 Lizenztexte der Texterkennung und QUELLEN.txt");
        for (String ordner : List.of("pdfbox", "fontbox", "pdfbox-io", "commons-logging", "jna")) {
            assertTrue(quelle.stream().anyMatch(n -> n.startsWith(ordner + "/")), "Texte fuer " + ordner);
        }
    }

    // ------------------------------------------------------------------ Liesmich (T-4: AK-30, AK-32, AK-36)

    /** Die Stichworte von AK-30 a bis h; jedes steht (kleingeschrieben) im Text der Liesmich. */
    static final Map<String, List<String>> LIESMICH_STICHWORTE = Map.of(
            "a entpacken", List.of("zip-datei zuerst", "alle extrahieren", "eigenen rechner", "synchronisiert",
                    "netzfreigabe"),
            "b doppelklick", List.of("doppelklicken", "skillshield.cmd"),
            "c kein java", List.of("kein java", "keine installation"),
            "d windows 64", List.of("windows 64 bit"),
            "e warnung", List.of("sicherheitswarnung", "ansprechpartner"),
            "f tresor und profil", List.of("tresor", "anwendungsdaten", "benutzerkontos", "profildatei",
                    "neben skillshield.jar"),
            "g entfernen", List.of("entfernen", "löschen sie den ordner"),
            "h anleitung", List.of("erste-schritte.txt"));

    /** Die Zahl der Woerter: durch Leerraum getrennte Stuecke. */
    static int woerter(String text) {
        String strip = text.strip();
        return strip.isEmpty() ? 0 : strip.split("\\s+").length;
    }

    @Test
    void liesmich_hatHoechstens200Woerter_nenntAlleStichworteAbisH_undDenOrdnerpfad() throws IOException {
        String text = text(paket().resolve("Liesmich.txt"));
        String klein = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        assertTrue(woerter(text) <= 200, "Woerter in Liesmich.txt: " + woerter(text));
        assertTrue(woerter(text) >= 50, "die Liesmich ist nicht leer");
        for (Map.Entry<String, List<String>> e : LIESMICH_STICHWORTE.entrySet()) {
            for (String wort : e.getValue()) {
                assertTrue(klein.contains(wort), "AK-30 " + e.getKey() + ": Stichwort fehlt: " + wort);
            }
        }
        // die Einschraenkung des Ordnerpfads (installationspaket T-1, V-2): der ganze Pfad, auch der Benutzername
        assertTrue(klein.contains("ganze pfad") && klein.contains("benutzername") && klein.contains("buchstaben")
                && klein.contains("bilder"), "Satz zur Einschraenkung des Ordnerpfads");
        // installationspaket T-5: der Pfadsatz nennt die erlaubten Zeichen und was trotzdem geht; die Profildatei gibt
        // es nur auf Wunsch des Ansprechpartners; der Tresor bleibt beim Entfernen erhalten
        for (String wort : List.of("von a bis z", "ä, ö, ü und ß", "ziffern", "leerzeichen",
                "texte und dateien gehen trotzdem", "nur wenn sie von ihrem ansprechpartner eine profildatei",
                "nehmen sie sie mit", "der tresor bleibt dabei erhalten")) {
            assertTrue(klein.contains(wort), "Liesmich: Stichwort fehlt: " + wort);
        }
        assertFalse(text.contains("\r"), "nur LF");
        assertTrue(text.endsWith("\n"));
    }

    /** Ein Pfad mit Laufwerk (Buchstabe, Doppelpunkt, Strich); eine Webadresse wie {@code http://} ist keiner. */
    private static final java.util.regex.Pattern LAUFWERK = java.util.regex.Pattern.compile(
            "(?<![A-Za-z0-9])[A-Za-z]:(?:\\\\|/(?!/))");

    @Test
    void neueTexte_nennenKeinenPfadMitLaufwerkUndKeinenBenutzernamen_AK36() throws IOException {
        String benutzer = System.getProperty("user.name", "");
        for (String name : List.of("Liesmich.txt", "Lizenzen.txt", "Stand.txt", "SkillShield.cmd")) {
            String text = text(paket().resolve(name));
            assertFalse(LAUFWERK.matcher(text).find(), name + " nennt einen Pfad mit Laufwerk");
            assertFalse(text.contains("\\Users\\") || text.contains("/Users/") || text.contains("%USERPROFILE%"),
                    name + " nennt einen Benutzerordner");
            if (benutzer.length() >= 4) {
                assertFalse(text.toLowerCase(Locale.ROOT).contains(benutzer.toLowerCase(Locale.ROOT)),
                        name + " nennt den Benutzernamen");
            }
        }
        for (String datei : alleDateien(paket().resolve(LIZENZEN))) {
            assertFalse(LAUFWERK.matcher(text(paket().resolve(LIZENZEN).resolve(datei))).find(),
                    "Pfad mit Laufwerk in lizenzen/" + datei);
        }
    }

    // ------------------------------------------------------------------ AK-3 fuer den ganzen Ordner (T-4)

    @Test
    void imGanzenOrdner_keineTresordateiKeinAktivesProfilKeinVerweis_keineZeileDesTicketsInDenTexten()
            throws IOException {
        Path paket = paket();
        List<String> alle = alleDateien(paket); // scheitert bei einem Verweis
        for (String name : alle) {
            String datei = name.substring(name.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
            assertFalse(datei.startsWith("skillshield-tresor") || datei.equals("skillshield-profil.txt"),
                    "Tresordatei oder aktives Profil im Paket: " + datei);
        }
        List<String> zeilen = ticketZeilen();
        List<String> werte = werteAusS1();
        for (String name : alle) {
            boolean text = name.startsWith(LIZENZEN + "/") || name.startsWith(LAUFZEIT + "/legal/")
                    || name.equals(LAUFZEIT + "/release");
            if (!text) {
                continue;
            }
            String inhalt = text(paket.resolve(name));
            for (int i = 0; i < zeilen.size(); i++) {
                assertFalse(inhalt.contains(zeilen.get(i)), name + " enthaelt Zeile " + i + " des Referenz-Tickets");
            }
            for (int i = 0; i < werte.size(); i++) {
                assertFalse(inhalt.contains(werte.get(i)), name + " enthaelt Wert " + i + " aus S-1");
            }
        }
    }

    // ------------------------------------------------------------------ Selbsttests der Pruefhilfen

    @Test
    void selbsttest_positivlisteErkenntFehlendeUndUnerwarteteDateien() {
        assertEquals(List.of(), abweichungen(POSITIVLISTE, POSITIVLISTE));
        List<String> mitExtra = new ArrayList<>(POSITIVLISTE);
        mitExtra.add("Zusatz.txt");
        mitExtra.remove("Stand.txt");
        assertEquals(List.of("fehlt: Stand.txt", "unerwartet: Zusatz.txt"), abweichungen(POSITIVLISTE, mitExtra));
        // Umgestellt durch einsatzreife T-7: 8 -> 9 Dateien; durch datei-import-stufe1 T-8: 9 -> 10
        assertEquals(12, POSITIVLISTE.size(), "zwoelf Dateien (installationspaket T-4: dazu Liesmich, Lizenzen)");
        assertTrue(POSITIVLISTE.contains("Erste-Schritte.txt"));
        assertTrue(POSITIVLISTE.contains("Anleitung-Dateien.txt"));
        assertTrue(POSITIVLISTE.contains("Liesmich.txt"));
        assertTrue(POSITIVLISTE.contains("Lizenzen.txt"));
    }

    @Test
    void selbsttest_gefaehrlicheNamenWerdenGefunden() {
        assertEquals(List.of(), gefaehrlicheNamen(POSITIVLISTE));
        assertEquals(1, gefaehrlicheNamen(List.of("skillshield-profil.txt")).size());
        assertEquals(1, gefaehrlicheNamen(List.of("Skillshield-Profil.TXT")).size());
        for (String name : List.of("skillshield-tresor.bin", "A.class", "A.java", "pom.xml", "hs_err_pid1.log")) {
            assertEquals(1, gefaehrlicheNamen(List.of(name)).size(), name);
        }
    }

    @Test
    void selbsttest_verbotenInLaufzeit_erkenntKeytoolUndDieEndungen_erlaubtNurDieJarDerLaufzeit() {
        for (String name : List.of("bin/keytool.exe", "keytool.exe", "lib/A.class", "x/B.java", "lib/andere.jar",
                "jrt-fs.jar", "jmods/x.jmod", "a.LOG", "t.bin", "d.pdb", "m.map", "include/jni.h")) {
            assertTrue(verbotenInLaufzeit(name), name);
        }
        for (String name : List.of("lib/jrt-fs.jar", "bin/java.exe", "bin/server/jvm.dll", "release", "lib/modules",
                "legal/java.base/LICENSE", "lib/jvm.lib")) {
            assertFalse(verbotenInLaufzeit(name), name);
        }
    }

    @Test
    void selbsttest_enthaeltText_findetAsciiUndUtf16() {
        assertTrue(enthaeltText("xx requireAdministrator yy".getBytes(StandardCharsets.ISO_8859_1),
                "requireAdministrator"));
        assertTrue(enthaeltText("highestAvailable".getBytes(StandardCharsets.UTF_16LE), "highestAvailable"));
        assertFalse(enthaeltText("asInvoker".getBytes(StandardCharsets.ISO_8859_1), "requireAdministrator"));
    }

    @Test
    void selbsttest_laufwerkMuster_erkenntPfadeMitLaufwerk_keineWebadressen() {
        for (String pfad : List.of("C:\\Users\\x", "d:\\a", "Datei in C:/Daten", "(E:\\)")) {
            assertTrue(LAUFWERK.matcher(pfad).find(), pfad);
        }
        for (String text : List.of("http://example.org/", "https://example.org", "Version: 2", "a:b", "ab:\\x")) {
            assertFalse(LAUFWERK.matcher(text).find(), text);
        }
    }

    @Test
    void selbsttest_lizenzenTabelle_unddieWoerterzaehlung() {
        String text = "Aufbau jeder Zeile: Komponente | Version | Lizenz | Dateien | Ort\n"
                + "Komponente | Version | Lizenz | Dateien im Paket | Ort des Lizenztexts\n"
                + "Beispiel | 1.0 | MIT | a.dll, b.dll | lizenzen/x.txt, lizenzen/y.txt\n"
                + "Text mit | nur einem Strich\nKein Eintrag\n";
        List<Eintrag> liste = eintraege(text);
        assertEquals(1, liste.size());
        assertEquals(new Eintrag("Beispiel", "1.0", "MIT", List.of("a.dll", "b.dll"),
                List.of("lizenzen/x.txt", "lizenzen/y.txt")), liste.get(0));
        assertEquals(0, woerter("  \n"));
        assertEquals(3, woerter(" eins  zwei\ndrei \n"));
    }

    @Test
    void selbsttest_ticketZeilenUndWerteSindVorhanden() {
        assertTrue(ticketZeilen().size() >= 8);
        List<String> werte = werteAusS1();
        assertEquals(4, werte.size());
        for (String wert : werte) {
            assertTrue(ReferenzTicketStand.ticket().contains(wert), "Wert steht im Ticket");
        }
    }
}
