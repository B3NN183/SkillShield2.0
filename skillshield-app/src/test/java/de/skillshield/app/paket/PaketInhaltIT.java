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
            "Anleitung-Profil-fuer-Administratoren.txt", "Anleitung-Dateien.txt", "Lizenz-FlatLaf.txt", "Stand.txt");

    /** Eigene Zuordnung Paketname zu Quelle unter {@code docs/betrieb} (AK-47), unabhaengig vom Bauschritt. */
    static final Map<String, String> QUELLEN = Map.of(
            "Erste-Schritte.txt", "erste-schritte.md",
            "Anleitung-Tresor.txt", "tresor-anleitung.md",
            "Anleitung-Eigene-Begriffe.txt", "eigene-begriffe-anleitung.md",
            "Anleitung-Profil-fuer-Administratoren.txt", "profil-anleitung.md",
            // Erweitert durch datei-import-stufe1 T-8 (AK-83)
            "Anleitung-Dateien.txt", "dateien-anleitung.md",
            "Beispiel-Profil.txt", "beispiel-profil.txt");

    private static final Path DOCS = Path.of("..", "docs", "betrieb");
    private static final Path SKRIPT_QUELLE = Path.of("src", "main", "start", "SkillShield.cmd");

    /** Endungen, die nie im Paket liegen (AK-12). */
    private static final List<String> VERBOTENE_ENDUNGEN = List.of(".bin", ".class", ".java", ".xml", ".log");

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

    /** Die Namen aller Eintraege des Ordners; jeder muss eine normale Datei sein (kein Ordner, kein Verweis). */
    private static List<String> dateinamen(Path paket) throws IOException {
        List<String> namen = new ArrayList<>();
        try (Stream<Path> eintraege = Files.list(paket)) {
            for (Path p : eintraege.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                assertTrue(a.isRegularFile() && !a.isSymbolicLink() && !a.isOther(),
                        p.getFileName() + " ist keine normale Datei");
                namen.add(p.getFileName().toString());
            }
        }
        namen.sort(String::compareTo);
        return namen;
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
    void ordnerEnthaeltGenauDiePositivliste_keineUnterordner_keineVerweise() throws IOException {
        List<String> namen = dateinamen(paket());
        assertEquals(List.of(), abweichungen(POSITIVLISTE, namen), "Positivliste");
        assertEquals(POSITIVLISTE.size(), namen.size(), "keine Datei doppelt");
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
        for (String name : List.of("Beispiel-Profil.txt", "Erste-Schritte.txt", "Lizenz-FlatLaf.txt", "Stand.txt",
                "SkillShield.cmd")) {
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
        assertEquals(6, QUELLEN.size());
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
        assertEquals(4, zeilen.size(), "vier Zeilen");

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

    // ------------------------------------------------------------------ Selbsttests der Pruefhilfen

    @Test
    void selbsttest_positivlisteErkenntFehlendeUndUnerwarteteDateien() {
        assertEquals(List.of(), abweichungen(POSITIVLISTE, POSITIVLISTE));
        List<String> mitExtra = new ArrayList<>(POSITIVLISTE);
        mitExtra.add("Zusatz.txt");
        mitExtra.remove("Stand.txt");
        assertEquals(List.of("fehlt: Stand.txt", "unerwartet: Zusatz.txt"), abweichungen(POSITIVLISTE, mitExtra));
        // Umgestellt durch einsatzreife T-7: 8 -> 9 Dateien; durch datei-import-stufe1 T-8: 9 -> 10
        assertEquals(10, POSITIVLISTE.size(), "zehn Dateien");
        assertTrue(POSITIVLISTE.contains("Erste-Schritte.txt"));
        assertTrue(POSITIVLISTE.contains("Anleitung-Dateien.txt"));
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
    void selbsttest_ticketZeilenUndWerteSindVorhanden() {
        assertTrue(ticketZeilen().size() >= 8);
        List<String> werte = werteAusS1();
        assertEquals(4, werte.size());
        for (String wert : werte) {
            assertTrue(ReferenzTicketStand.ticket().contains(wert), "Wert steht im Ticket");
        }
    }
}
