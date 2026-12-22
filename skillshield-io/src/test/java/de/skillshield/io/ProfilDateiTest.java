package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.Fehlerart;
import de.skillshield.core.profil.ProfilFehler;
import de.skillshield.core.profil.ProfilZustand;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemException;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die einzige Lesestelle (profil-grundlage T-7; AK-1 bis AK-4, AK-6, AK-19, AK-21, AK-53, AK-54, AK-61): jeder
 * Dateizustand, die Grenzen des Lesens und der Anwendungsordner. Dateien entstehen nur in {@code @TempDir}; die
 * Profile sind erfunden. Meldungen nennen nur Fall-IDs und Zahlen, nie Dateiinhalt oder Pfade.
 */
class ProfilDateiTest {

    /** Marke, die in keiner Ausgabe vorkommen darf (nur Testcode). */
    private static final String MARKE = "ProfilMarke7Q";

    private static final String PROFIL_A = "profil-version = 1\nprofil-name = Beispiel-KV\n[PROGRAMM]\n"
            + "anzeige = Programm\nstufe = sicher\nwort = ArvisPro\n";

    private static final int GRENZE = 262_144;

    @TempDir
    Path ordner;

    private Path datei() {
        return ordner.resolve(ProfilDatei.DATEINAME);
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String sha256(byte[] daten) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(daten));
    }

    private static Fehlerart einzigerFehler(ProfilZustand z) {
        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art());
        assertEquals(1, z.fehler().size(), "genau ein Fehler");
        assertFalse(z.weitereFehler());
        return z.fehler().get(0).art();
    }

    /** Ein Oeffner, der zaehlt und scheitert: beweist, dass die Datei nicht geoeffnet wurde. */
    private static ProfilDatei.Oeffner nieOeffnen(AtomicInteger aufrufe) {
        return d -> {
            aufrufe.incrementAndGet();
            throw new IOException("darf nicht geoeffnet werden");
        };
    }

    /** Strom ohne Ende (oder bis {@code laenge}), der zaehlt, wie viele Byte geliefert wurden. */
    private static final class ZaehlStrom extends InputStream {
        private final long laenge;
        long geliefert;

        ZaehlStrom(long laenge) {
            this.laenge = laenge;
        }

        @Override
        public int read() {
            if (geliefert >= laenge) {
                return -1;
            }
            geliefert++;
            return 'a';
        }

        @Override
        public int read(byte[] puffer, int von, int anzahl) {
            if (geliefert >= laenge) {
                return -1;
            }
            int n = (int) Math.min(anzahl, laenge - geliefert);
            Arrays.fill(puffer, von, von + n, (byte) 'a');
            geliefert += n;
            return n;
        }
    }

    // ------------------------------------------------------------------ Datei fehlt (AK-1)

    @Test
    void ohneDatei_keinProfil() {
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, ProfilDatei.laden(ordner).art());
    }

    @Test
    void ohneDatei_ordnerFehlt_keinProfil() {
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, ProfilDatei.laden(ordner.resolve("gibt-es-nicht")).art());
    }

    // ------------------------------------------------------------------ gueltige Datei (AK-2, AK-6)

    @Test
    void profilA_geladen_pruefsummeIstSha256DerBytes() throws Exception {
        byte[] daten = bytes(PROFIL_A);
        Files.write(datei(), daten);

        ProfilZustand z = ProfilDatei.laden(ordner);

        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals("Beispiel-KV", z.name());
        assertEquals(1, z.eintraege());
        assertTrue(sha256(daten).equals(z.pruefsumme()), "Pruefsumme gegen MessageDigest des Tests");
        assertEquals(64, z.pruefsumme().length());
        assertEquals(z.pruefsumme().toLowerCase(Locale.ROOT), z.pruefsumme());
    }

    @Test
    void pruefsummeAendertSichBeiJedemByte_undGleicheBytesGebenGleicheSumme() throws Exception {
        Files.write(datei(), bytes(PROFIL_A));
        String a = ProfilDatei.laden(ordner).pruefsumme();
        Files.write(datei(), bytes(PROFIL_A + "# x\n"));
        String b = ProfilDatei.laden(ordner).pruefsumme();
        Files.write(datei(), bytes(PROFIL_A));

        assertNotEquals(a, b);
        assertEquals(a, ProfilDatei.laden(ordner).pruefsumme());
    }

    @Test
    void inhaltlichFehlerhafteDatei_istFehlerhaft_ohneAusnahme() throws Exception {
        Files.write(datei(), bytes("profil-version = 1\nprofil-name = N\n" + MARKE + " = x\n"));

        ProfilZustand z = ProfilDatei.laden(ordner);

        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art());
        assertEquals(Fehlerart.UNBEKANNTER_SCHLUESSEL, z.fehler().get(0).art());
        assertEquals(3, z.fehler().get(0).zeile());
    }

    @Test
    void leereDatei_istFehlerhaft_ohneAusnahme() throws Exception {
        Files.write(datei(), new byte[0]);

        assertEquals(ProfilZustand.Art.FEHLERHAFT, ProfilDatei.laden(ordner).art());
    }

    // ------------------------------------------------------------------ keine normale Datei (AK-3, AK-54)

    @Test
    void ordnerStattDatei_keineNormaleDatei_ohneOeffnen() throws Exception {
        Files.createDirectory(datei());
        AtomicInteger aufrufe = new AtomicInteger();

        ProfilZustand z = ProfilDatei.laden(datei(), nieOeffnen(aufrufe));

        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(z));
        assertEquals(0, z.fehler().get(0).zeile(), "Dateifehler ohne Zeilennummer");
        assertEquals(0, aufrufe.get(), "nicht geoeffnet");
        assertEquals(ProfilZustand.Art.FEHLERHAFT, ProfilDatei.laden(ordner).art());
    }

    @Test
    void symbolischerLink_aufEineGueltigeDatei_keineNormaleDatei_ohneOeffnen() throws Exception {
        Path ziel = ordner.resolve("ziel.txt");
        Files.write(ziel, bytes(PROFIL_A));
        linkAnlegen(datei(), ziel);
        AtomicInteger aufrufe = new AtomicInteger();

        ProfilZustand z = ProfilDatei.laden(datei(), nieOeffnen(aufrufe));

        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(z));
        assertEquals(0, aufrufe.get(), "nicht geoeffnet");
        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(ProfilDatei.laden(ordner)));
    }

    /** Echter Reparse-Punkt unter Windows: eine Junction braucht keine Adminrechte; sonst "nicht geprueft". */
    @Test
    void windowsJunctionAlsProfildatei_keineNormaleDatei_ohneOeffnen() throws Exception {
        Assumptions.assumeTrue(System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows"),
                "keine Windows-Junction auf diesem System: nicht geprueft");
        Path ziel = Files.createDirectory(ordner.resolve("junction-ziel"));
        Files.write(ziel.resolve("inhalt.txt"), bytes(PROFIL_A));
        Assumptions.assumeTrue((datei().toString() + ziel).chars().noneMatch(c -> "&|<>^%\"!".indexOf(c) >= 0),
                "TempDir-Pfad mit cmd-Metazeichen: nicht ausfuehrbar");
        Process prozess = new ProcessBuilder("cmd", "/c", "mklink", "/J", datei().toString(), ziel.toString())
                .redirectErrorStream(true).start();
        boolean fertig = prozess.waitFor(30, TimeUnit.SECONDS);
        if (!fertig) {
            prozess.destroyForcibly();
        }
        Assumptions.assumeTrue(fertig, "mklink nicht rechtzeitig fertig: nicht ausfuehrbar");
        prozess.getInputStream().readAllBytes();
        Assumptions.assumeTrue(prozess.exitValue() == 0 && Files.exists(datei(), LinkOption.NOFOLLOW_LINKS),
                "Junction nicht anlegbar: nicht geprueft");
        try {
            AtomicInteger aufrufe = new AtomicInteger();

            ProfilZustand z = ProfilDatei.laden(datei(), nieOeffnen(aufrufe));

            assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(z));
            assertEquals(0, aufrufe.get(), "nicht geoeffnet");
            assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(ProfilDatei.laden(ordner)));
        } finally {
            Files.deleteIfExists(datei());
        }
    }

    @Test
    void symbolischerLink_insLeere_keineNormaleDatei_nichtKeinProfil() throws Exception {
        linkAnlegen(datei(), ordner.resolve("gibt-es-nicht.txt"));

        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(ProfilDatei.laden(ordner)));
    }

    /** Dateiattribute mit einstellbarer Art: ersetzt Links, Geraete, Pipes und Reparse-Punkte (nicht anlegbar). */
    private record Art(boolean datei, boolean ordner, boolean link, boolean anderes)
            implements BasicFileAttributes {
        @Override
        public FileTime lastModifiedTime() {
            return FileTime.fromMillis(0);
        }

        @Override
        public FileTime lastAccessTime() {
            return lastModifiedTime();
        }

        @Override
        public FileTime creationTime() {
            return lastModifiedTime();
        }

        @Override
        public boolean isRegularFile() {
            return datei;
        }

        @Override
        public boolean isDirectory() {
            return ordner;
        }

        @Override
        public boolean isSymbolicLink() {
            return link;
        }

        @Override
        public boolean isOther() {
            return anderes;
        }

        @Override
        public long size() {
            return 1;
        }

        @Override
        public Object fileKey() {
            return null;
        }
    }

    @Test
    void nurEineNormaleDateiGilt_linkGeraetPipeReparsePunktUndOrdnerNicht() {
        assertTrue(ProfilDatei.istNormaleDatei(new Art(true, false, false, false)), "normale Datei");
        assertFalse(ProfilDatei.istNormaleDatei(new Art(false, true, false, false)), "Ordner");
        assertFalse(ProfilDatei.istNormaleDatei(new Art(false, false, true, false)), "symbolischer Link");
        assertFalse(ProfilDatei.istNormaleDatei(new Art(true, false, true, false)), "Link, der sich als Datei meldet");
        assertFalse(ProfilDatei.istNormaleDatei(new Art(false, false, false, true)), "Geraet, Pipe, Reparse-Punkt");
        assertFalse(ProfilDatei.istNormaleDatei(new Art(true, false, false, true)), "Datei mit Sonderkennzeichen");
        assertFalse(ProfilDatei.istNormaleDatei(new Art(false, false, false, false)), "nichts von allem");
    }

    /** Legt einen Link an oder bricht den Test ab: Das System darf es nicht immer (Windows ohne Berechtigung). */
    private static void linkAnlegen(Path link, Path ziel) throws IOException {
        try {
            Files.createSymbolicLink(link, ziel);
        } catch (UnsupportedOperationException | FileSystemException e) {
            Assumptions.abort("symbolische Links auf diesem System nicht anlegbar: nicht geprueft");
        }
    }

    // ------------------------------------------------------------------ zu gross (AK-4)

    @Test
    void einByteZuGross_dateiZuGross_ohneOeffnen() throws Exception {
        Files.write(datei(), new byte[GRENZE + 1]);
        AtomicInteger aufrufe = new AtomicInteger();

        ProfilZustand z = ProfilDatei.laden(datei(), nieOeffnen(aufrufe));

        assertEquals(Fehlerart.DATEI_ZU_GROSS, einzigerFehler(z));
        assertEquals(0, z.fehler().get(0).zeile());
        assertEquals(0, aufrufe.get(), "die Groesse wird vor dem Lesen geprueft");
        assertEquals(Fehlerart.DATEI_ZU_GROSS, einzigerFehler(ProfilDatei.laden(ordner)));
    }

    @Test
    void genauAnDerGrenze_wirdGelesenUndGeprueft_nichtAlsZuGrossAbgelehnt() throws Exception {
        Files.write(datei(), new byte[GRENZE]);
        AtomicInteger aufrufe = new AtomicInteger();

        ProfilZustand z = ProfilDatei.laden(datei(), d -> {
            aufrufe.incrementAndGet();
            return Files.newInputStream(d);
        });

        assertEquals(1, aufrufe.get());
        assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art());
        assertTrue(z.fehler().stream().noneMatch(f -> f.art() == Fehlerart.DATEI_ZU_GROSS));
    }

    // ------------------------------------------------------------------ Strom (AK-19)

    @Test
    void stromVonEinerGiB_liefertDateiZuGross_undLiestHoechstens262145Byte() throws Exception {
        ZaehlStrom strom = new ZaehlStrom(1L << 30);

        ProfilZustand z = ProfilDatei.lesen(strom);

        assertEquals(Fehlerart.DATEI_ZU_GROSS, einzigerFehler(z));
        assertTrue(strom.geliefert <= GRENZE + 1L, "gelesen: " + strom.geliefert);
        assertEquals(GRENZE + 1L, strom.geliefert, "genau Grenze plus eins");
    }

    @Test
    void stromOhneEnde_wirdBeiGrenzePlusEinsAbgebrochen() throws Exception {
        ZaehlStrom strom = new ZaehlStrom(Long.MAX_VALUE);

        ProfilZustand z = ProfilDatei.lesen(strom);

        assertEquals(Fehlerart.DATEI_ZU_GROSS, einzigerFehler(z));
        assertEquals(GRENZE + 1L, strom.geliefert);
    }

    @Test
    void dateiWaechstZwischenPruefungUndLesen_nieMehrAlsDieGrenzeGelesen() throws Exception {
        Files.write(datei(), bytes(PROFIL_A));
        ZaehlStrom[] strom = new ZaehlStrom[1];

        ProfilZustand z = ProfilDatei.laden(datei(), d -> strom[0] = new ZaehlStrom(1L << 30));

        assertEquals(Fehlerart.DATEI_ZU_GROSS, einzigerFehler(z));
        assertEquals(GRENZE + 1L, strom[0].geliefert);
    }

    @Test
    void kleinerStrom_wirdWieEineDateiGeprueft() throws Exception {
        byte[] daten = bytes(PROFIL_A);

        ProfilZustand z = ProfilDatei.lesen(new ByteArrayInputStream(daten));

        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertTrue(sha256(daten).equals(z.pruefsumme()), "Pruefsumme der gelesenen Bytes");
    }

    // ------------------------------------------------------------------ Fehler beim Oeffnen (AK-21)

    @Test
    void oeffnenScheitert_keineNormaleDatei_ohneDateinameOderPfadInDerMeldung() throws Exception {
        Files.write(datei(), bytes(PROFIL_A));

        ProfilZustand z = ProfilDatei.laden(datei(), d -> {
            throw new IOException(d + " " + MARKE);
        });

        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(z));
        alsMeldungenOhnePfadUndMarke(z);
    }

    @Test
    void laufzeitausnahmeBeimOeffnen_keineNormaleDatei() throws Exception {
        Files.write(datei(), bytes(PROFIL_A));

        ProfilZustand z = ProfilDatei.laden(datei(), d -> {
            throw new SecurityException(MARKE);
        });

        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(z));
        alsMeldungenOhnePfadUndMarke(z);
    }

    private void alsMeldungenOhnePfadUndMarke(ProfilZustand z) {
        StringBuilder alles = new StringBuilder(z.toString());
        for (ProfilFehler f : z.fehler()) {
            alles.append(f).append(f.art().text());
        }
        assertFalse(alles.toString().contains(MARKE), "keine Marke");
        assertFalse(alles.toString().contains(ordner.toString()), "kein Pfad");
        assertFalse(alles.toString().contains(ProfilDatei.DATEINAME), "kein Dateiname");
    }

    // ------------------------------------------------------------------ nur lesen (AK-53)

    @Test
    void laden_schreibtNichtsUndLaesstDieDateiUnveraendert() throws Exception {
        byte[] daten = bytes(PROFIL_A);
        Files.write(datei(), daten);
        long zeit = Files.getLastModifiedTime(datei()).toMillis();
        List<String> vorher = namen();

        ProfilDatei.laden(ordner);
        ProfilDatei.laden(ordner);

        assertEquals(vorher, namen(), "keine neue Datei im Ordner");
        assertTrue(Arrays.equals(daten, Files.readAllBytes(datei())), "Bytes unveraendert");
        assertEquals(zeit, Files.getLastModifiedTime(datei()).toMillis());
    }

    private List<String> namen() throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    // ------------------------------------------------------------------ Anwendungsordner (D-2, OF-1)

    @Test
    void anwendungsordner_jar_istDerElternordner() {
        Path jar = ordner.resolve("app").resolve("skillshield.jar");

        assertEquals(Optional.of(ordner.resolve("app")), ProfilDatei.anwendungsordner(jar.toUri()));
    }

    @Test
    void anwendungsordner_jarEndungOhneRuecksichtAufGrossschreibung() {
        Path jar = ordner.resolve("app").resolve("SkillShield.JAR");

        assertEquals(Optional.of(ordner.resolve("app")), ProfilDatei.anwendungsordner(jar.toUri()));
    }

    @Test
    void anwendungsordner_klassenordner_istDerOrdnerSelbst_g18() {
        Path klassen = ordner.resolve("target").resolve("classes");

        assertEquals(Optional.of(klassen), ProfilDatei.anwendungsordner(klassen.toUri()));
        assertEquals(Optional.of(klassen), ProfilDatei.anwendungsordner(URI.create(klassen.toUri() + "/")));
    }

    @Test
    void anwendungsordner_fremdesSchemaOderNull_istLeer() {
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner((URI) null));
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner(URI.create("http://example.org/skillshield.jar")));
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner(
                URI.create("jar:file:/tmp/skillshield.jar!/")));
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner(URI.create("ftp://example.org/x")));
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner(URI.create("relativ/skillshield.jar")));
    }

    @Test
    void anwendungsordner_unbrauchbareDateiUri_istLeer() {
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner(URI.create("file:skillshield.jar")),
                "opake URI");
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner(URI.create("file:/x/y.jar?a=b")),
                "URI mit Abfrage");
    }

    @Test
    void anwendungsordnerAusKlasse_istDerKlassenordnerImTest_undLeerOhneKlasseOderCodeOrt() {
        Optional<Path> ordner = ProfilDatei.anwendungsordner(ProfilDatei.class);
        assertTrue(ordner.isPresent(), "die Klasse hat einen Code-Ort");
        assertTrue(Files.isDirectory(ordner.get()), "im Test der Klassenordner (G-18)");
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner((Class<?>) null));
        assertEquals(Optional.empty(), ProfilDatei.anwendungsordner(String.class), "kein Code-Ort");
    }

    @Test
    void ladenAmAnwendungsort_ohneKlasseOderOhneCodeOrt_sperrt_wirftNicht() {
        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(ProfilDatei.ladenAmAnwendungsort(null)));
        // Eine Klasse der Laufzeit hat keinen Code-Ort: der Ort ist nicht bestimmbar, der Scan bleibt gesperrt.
        assertEquals(Fehlerart.KEINE_NORMALE_DATEI, einzigerFehler(ProfilDatei.ladenAmAnwendungsort(String.class)));
    }

    @Test
    void ladenAmAnwendungsort_ausDemKlassenordnerDerEntwicklung_findetKeineDatei_keinProfil() {
        // Im Test liegt ProfilDatei in target/classes: dieser Ordner ist der Anwendungsordner (G-18), dort liegt keine
        // Profildatei (AK-61).
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, ProfilDatei.ladenAmAnwendungsort(ProfilDatei.class).art());
    }

    // ------------------------------------------------------------------ bekannte Grenzen (AK-60)

    @Test
    void bekannteGrenze_g7_aenderungNachDemLadenWirktErstNachDemNeustart() throws Exception {
        Files.write(datei(), bytes(PROFIL_A));
        ProfilZustand beimStart = ProfilDatei.laden(ordner);
        String summe = beimStart.pruefsumme();

        Files.write(datei(), bytes(PROFIL_A.replace("ArvisPro", "ArvisNeu")));

        assertEquals(summe, beimStart.pruefsumme(), "der geladene Zustand aendert sich nie");
        assertNotEquals(summe, ProfilDatei.laden(ordner).pruefsumme(), "erst ein neues Laden (Neustart) sieht es");
    }

    @Test
    void bekannteGrenze_g9_geloeschteDateiLaeuftOhneFehlerOhneProfilWeiter() throws Exception {
        Files.write(datei(), bytes(PROFIL_A));
        assertEquals(ProfilZustand.Art.GELADEN, ProfilDatei.laden(ordner).art());

        Files.delete(datei());

        ProfilZustand z = ProfilDatei.laden(ordner);
        assertEquals(ProfilZustand.Art.KEIN_PROFIL, z.art());
        assertEquals(List.of(), z.fehler(), "kein Fehler: der Verlust ist nur an der Statuszeile erkennbar");
    }

    @Test
    void bekannteGrenze_g10_pruefsummeBelegtDieVersionNichtDieHerkunft() throws Exception {
        Path zweiterOrdner = Files.createDirectory(ordner.resolve("anderswo"));
        byte[] daten = bytes(PROFIL_A);
        Files.write(datei(), daten);
        Files.write(zweiterOrdner.resolve(ProfilDatei.DATEINAME), daten);

        // Gleiche Bytes von anderer Hand oder an anderem Ort: dieselbe Pruefsumme, keine Signatur, kein Urheber.
        assertEquals(ProfilDatei.laden(ordner).pruefsumme(), ProfilDatei.laden(zweiterOrdner).pruefsumme());
    }

    @Test
    void bekannteGrenze_g12_dasProfilWirktNurAufTextDieLesestelleLiestNurDieProfildatei() throws Exception {
        // Neben der Profildatei liegende andere Dateien werden nie gelesen oder beachtet.
        Files.write(ordner.resolve("anderes-profil.txt"), bytes(PROFIL_A));
        Files.write(ordner.resolve("bild.png"), new byte[] {1, 2, 3});

        assertEquals(ProfilZustand.Art.KEIN_PROFIL, ProfilDatei.laden(ordner).art());
    }

    @Test
    void bekannteGrenze_g17_harterLinkIstEineNormaleDatei() throws Exception {
        Path ziel = ordner.resolve("ziel.txt");
        Files.write(ziel, bytes(PROFIL_A));
        try {
            Files.createLink(datei(), ziel);
        } catch (UnsupportedOperationException | FileSystemException e) {
            Assumptions.abort("harte Links auf diesem System nicht anlegbar: nicht geprueft");
        }

        assertEquals(ProfilZustand.Art.GELADEN, ProfilDatei.laden(ordner).art());
    }

    @Test
    void bekannteGrenze_g18_dieEntwicklungsumgebungNutztDenKlassenordner() {
        Path klassen = ordner.resolve("module").resolve("target").resolve("classes");

        assertEquals(Optional.of(klassen), ProfilDatei.anwendungsordner(klassen.toUri()));
    }
}
