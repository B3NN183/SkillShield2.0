package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import java.awt.datatransfer.DataFlavor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Hilfen der Hauptprobe, die ohne Fenster pruefbar sind (einsatzreife T-5): die Szenarien und ihre Schritte, der
 * Auftrag an den Agenten, das Format der Ergebnisdatei, die Suche nach Klartext, die Optionen aus dem Startskript und
 * der Kontrollschritt ohne Start. Alle Daten sind erfunden; Werte aus dem Referenz-Ticket kommen nur aus
 * {@link ReferenzTicketStand}.
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ProbeHilfenTest {

    private static final Path SZENARIEN_QUELLE = Path.of("src", "test", "java", "de", "skillshield", "app", "paket",
            "Szenarien.java");
    private static final Path STARTSKRIPT = Path.of("src", "main", "start", "SkillShield.cmd");

    @TempDir
    Path wurzel;

    // ------------------------------------------------------------------ Szenarien

    @Test
    void szenarien_schrittnamenSindZulaessig_ohneDoppelte_unddieOhneFensterHabenKeine() {
        Pattern gueltig = Pattern.compile("[a-z0-9-]{1,60}");
        for (Szenario s : Szenario.values()) {
            List<String> schritte = s.schritte();
            assertEquals(schritte.size(), new HashSet<>(schritte).size(), "doppelter Schritt in " + s);
            schritte.forEach(n -> assertTrue(gueltig.matcher(n).matches(), "Schrittname in " + s));
            assertEquals(s.mitFenster(), !schritte.isEmpty(), "Fenster und Schritte passen zusammen in " + s);
        }
        assertFalse(Szenario.START_OHNE_FENSTER.mitFenster());
        assertFalse(Szenario.KONTROLLE.mitFenster());
        // Umgestellt durch einsatzreife T-6: fuenf -> elf Szenarien mit Fenster (Fehlerfaelle, Ersatzpruefungen)
        assertEquals(List.of(Szenario.HAUPTWEG, Szenario.NEUSTART, Szenario.OHNE_TRESOR_KNOPF,
                Szenario.OHNE_TRESOR_ESC, Szenario.BEISPIELPROFIL, Szenario.FEHLER_EINGABEN, Szenario.PROFIL_FEHLER,
                Szenario.TRESOR_BESCHAEDIGT, Szenario.TRESOR_FEHLT, Szenario.ERSATZ, Szenario.ERSATZ_SKALIERT),
                List.of(Szenario.values()).stream().filter(Szenario::mitFenster).toList());
    }

    /** Jeder genannte Schritt kommt im Quelltext der Szenarien vor, und kein Schrittname dort ist ein Tippfehler. */
    @Test
    void szenarien_schrittnamenImQuelltextUndInDerEnumGleich() throws IOException {
        String quelle = Files.readString(SZENARIEN_QUELLE, StandardCharsets.UTF_8);
        Set<String> deklariert = new HashSet<>();
        for (Szenario s : Szenario.values()) {
            for (String name : s.schritte()) {
                deklariert.add(name);
                assertTrue(quelle.contains("\"" + name + "\""), "Schritt steht nicht im Quelltext: " + name);
            }
        }
        // Zeichenketten in Kebab-Schreibweise mit mindestens einem Bindestrich: Schrittnamen und diese Ausnahmen.
        Set<String> sonstige = Set.of("skillshield-tresor-gegenwahl", "ohne-tresor-gewaehlt-knoepfe",
                "szenario-frist", "text-fuer-ki", "probe-abschluss", "probe-szenario", "probe-wache");
        Matcher m = Pattern.compile("\"([a-z0-9]+(?:-[a-z0-9]+)+)\"").matcher(quelle);
        while (m.find()) {
            String name = m.group(1);
            assertTrue(deklariert.contains(name) || sonstige.contains(name), "Schrittname nicht in der Enum: " + name);
        }
        // Schaerfer: Jeder Aufruf ok("<name>") nennt einen Schritt der Enum (sonst scheitert er erst im Fensterlauf).
        Matcher aufruf = Pattern.compile("\\bok\\(\"([^\"]+)\"\\)").matcher(quelle);
        int zahl = 0;
        while (aufruf.find()) {
            zahl++;
            assertTrue(deklariert.contains(aufruf.group(1)), "ok(...) nicht in der Enum: " + aufruf.group(1));
        }
        assertTrue(zahl >= 15, "die ok(...)-Aufrufe wurden gefunden: " + zahl);
    }

    // ------------------------------------------------------------------ Auftrag

    @Test
    void auftrag_schreibenUndLesen_gleich_mitUndOhneBild() throws IOException {
        Path datei = wurzel.resolve("auftrag.properties");
        String heim = wurzel.resolve("Test Ordner " + (char) 0xE4 + (char) 0xF6 + (char) 0xFC).toString();
        Auftrag mit = new Auftrag(Szenario.HAUPTWEG, heim, "C:\\Benutzer\\echt", wurzel.resolve("e.txt").toString(),
                "C:/bild");
        mit.schreiben(datei);
        assertEquals(mit, Auftrag.lesen(datei));

        Auftrag ohne = new Auftrag(Szenario.NEUSTART, heim, "echt", "ergebnis", null);
        ohne.schreiben(datei);
        assertEquals(ohne, Auftrag.lesen(datei));
        assertEquals("Auftrag[NEUSTART]", ohne.toString(), "toString nennt nur das Szenario");
    }

    @Test
    void auftrag_fehlenderSchluesselOderUnbekanntesSzenario_scheitertOhneWertInDerMeldung() throws IOException {
        Path datei = wurzel.resolve("kaputt.properties");
        Files.writeString(datei, "szenario=HAUPTWEG\nheim=h\necht=e\n", StandardCharsets.UTF_8);
        IllegalArgumentException fehlt = assertThrows(IllegalArgumentException.class, () -> Auftrag.lesen(datei));
        assertEquals("ergebnis fehlt", fehlt.getMessage());

        Files.writeString(datei, "szenario=GIBTESNICHT\nheim=h\necht=e\nergebnis=x\n", StandardCharsets.UTF_8);
        IllegalArgumentException unbekannt = assertThrows(IllegalArgumentException.class, () -> Auftrag.lesen(datei));
        assertEquals("szenario unbekannt", unbekannt.getMessage());
    }

    // ------------------------------------------------------------------ Ergebnisdatei

    @Test
    void protokoll_formen_ok_fehler_nichtGeprueft() {
        assertEquals("ok scan-fundliste", Protokoll.ok("scan-fundliste"));
        assertEquals("fehler scan-fundliste: Fundliste weicht ab, Zahl 8 statt 9",
                Protokoll.fehler("scan-fundliste", "Fundliste weicht ab, Zahl 8 statt 9"));
        assertEquals("nicht-geprueft szenario: kein Bildschirm",
                Protokoll.nichtGeprueft("szenario", "kein Bildschirm"));
    }

    @Test
    void protokoll_unzulaessigeNamenUndGruende_werdenDurchFesteTexteErsetzt() {
        // Ein Wert, ein Pfad oder ein Umlaut darf nie in die Datei: Der Name wird verworfen.
        assertEquals("ok unzulaessiger Schrittname", Protokoll.ok("Thomas"));
        assertEquals("ok unzulaessiger Schrittname", Protokoll.ok("mit leerzeichen"));
        assertEquals("ok unzulaessiger Schrittname", Protokoll.ok(null));
        String pfad = ReferenzTicketStand.PFLICHT_SCHUTZ.get(8);
        String umlaut = "Wert " + (char) 0xE4;
        assertEquals("fehler x: unzulaessiger Grund", Protokoll.fehler("x", "Wert " + pfad));
        assertEquals("fehler x: unzulaessiger Grund", Protokoll.fehler("x", umlaut));
        assertEquals("fehler x: unzulaessiger Grund", Protokoll.fehler("x", "mit @ Zeichen"));
        assertEquals("fehler unzulaessiger Schrittname: unzulaessiger Grund", Protokoll.fehler("X", "a".repeat(121)));
        assertFalse(Protokoll.fehler("x", "Wert " + pfad).contains(pfad));
    }

    @Test
    void protokoll_schreibenLesenUndMangel() throws IOException {
        Path datei = wurzel.resolve("ergebnis.txt");
        assertEquals(List.of(), Protokoll.lesen(datei), "fehlende Datei ist leer");
        Protokoll.schreibe(datei, "ok heim");
        Protokoll.schreibe(datei, Protokoll.ok("fenster-titel"));
        assertEquals(List.of("ok heim", "ok fenster-titel"), Protokoll.lesen(datei));
        assertFalse(Protokoll.hatMangel(Protokoll.lesen(datei)));
        assertTrue(Protokoll.hatMangel(List.of("ok heim", "fehler x: y")));
        assertTrue(Protokoll.hatMangel(List.of("abbruch heim")));
        assertTrue(Protokoll.hatMangel(List.of("nicht-geprueft szenario: kein Bildschirm")));
    }

    // ------------------------------------------------------------------ Klartextsuche

    @Test
    void klartextsuche_findetUtf8Utf16UndZaehltJedenWertEinmal() {
        List<String> pflicht = ReferenzTicketStand.PFLICHT_SCHUTZ;
        List<String> werte = List.of(pflicht.get(1), pflicht.get(8), pflicht.get(9));
        String eins = werte.get(0);
        String zwei = werte.get(1);
        assertEquals(0, Klartextsuche.treffer("nichts dabei".getBytes(StandardCharsets.UTF_8), werte));
        assertEquals(1, Klartextsuche.treffer(("vorne " + eins + " hinten").getBytes(StandardCharsets.UTF_8), werte));
        assertEquals(1, Klartextsuche.treffer(zwei.getBytes(StandardCharsets.UTF_16LE), werte), "UTF-16 klein");
        assertEquals(1, Klartextsuche.treffer(zwei.getBytes(StandardCharsets.UTF_16BE), werte), "UTF-16 gross");
        assertEquals(1, Klartextsuche.treffer(zwei.getBytes(StandardCharsets.UTF_16), werte), "UTF-16 mit Marke");
        assertEquals(1, Klartextsuche.treffer((eins + eins).getBytes(StandardCharsets.UTF_8), werte), "je Wert einmal");
        assertEquals(2, Klartextsuche.treffer((eins + zwei).getBytes(StandardCharsets.UTF_8), werte));
        assertEquals(0, Klartextsuche.treffer(new byte[0], werte));
        assertEquals(0, Klartextsuche.treffer(eins.getBytes(StandardCharsets.UTF_8), List.of("")), "leerer Wert");
    }

    @Test
    void klartextsuche_dateienUndOrdner_zaehlenNurDateienMitTreffer() throws IOException {
        String wert = ReferenzTicketStand.PFLICHT_SCHUTZ.get(8);
        Path ordner = Files.createDirectories(wurzel.resolve("a").resolve("b"));
        Files.writeString(ordner.resolve("treffer.txt"), "x " + wert + " y", StandardCharsets.UTF_8);
        Files.write(wurzel.resolve("a").resolve("utf16.txt"), wert.getBytes(StandardCharsets.UTF_16LE));
        Files.writeString(wurzel.resolve("a").resolve("leer.txt"), "nichts", StandardCharsets.UTF_8);
        assertEquals(1, Klartextsuche.treffer(ordner.resolve("treffer.txt"), List.of(wert)));
        assertEquals(2, Klartextsuche.dateienMitTreffern(wurzel.resolve("a"), List.of(wert)));
        assertEquals(0, Klartextsuche.dateienMitTreffern(wurzel.resolve("gibt-es-nicht"), List.of(wert)));
    }

    // ------------------------------------------------------------------ Startskript

    @Test
    void optionenAusStartskript_dasEchteSkript_genauDieVierOptionen() throws IOException {
        assertEquals(List.of("-XX:-UsePerfData", "-XX:+DisableAttachMechanism", "-XX:ErrorFile=NUL",
                "-XX:-CreateCoredumpOnCrash"), Probestart.optionenAusStartskript(STARTSKRIPT));
    }

    @Test
    void optionenAusStartskript_ohneStartzeile_scheitert_undNurDieXXWoerterZaehlen() throws IOException {
        Path ohne = wurzel.resolve("ohne.cmd");
        Files.writeString(ohne, "@echo off\necho hallo -XX:-Falsch\n", StandardCharsets.ISO_8859_1);
        assertThrows(IllegalStateException.class, () -> Probestart.optionenAusStartskript(ohne));

        Path mit = wurzel.resolve("mit.cmd");
        Files.writeString(mit, "rem start \"\" kein Treffer -XX:-Falsch\n"
                + "start \"\" \"x\" -XX:-A -Dfoo=1 -XX:+B -jar \"y\"\n", StandardCharsets.ISO_8859_1);
        assertEquals(List.of("-XX:-A", "-XX:+B"), Probestart.optionenAusStartskript(mit));
    }

    // ------------------------------------------------------------------ Probestart und Kontrollschritt

    @Test
    void prozessnummer_ausDenZeilen() {
        assertEquals(4711, Probestart.prozessnummer(List.of("ok heim", "ok prozess 4711", "ok ende")));
        assertEquals(-1, Probestart.prozessnummer(List.of("ok heim")));
        assertEquals(-1, Probestart.prozessnummer(List.of("ok prozess abc")));
    }

    @Test
    void mitSchraegstrich_ersetztRueckwaerts() {
        assertEquals("a/b", Probestart.mitSchraegstrich(Path.of("a", "b")));
    }

    @Test
    void beendeProgramme_nurDerGenaueProgrammpfad_keinAndererProzess() {
        ProcessHandle ich = ProcessHandle.current();
        Path meinProgramm = Path.of(ich.info().command().orElseThrow());
        assertTrue(Probestart.istProgramm(ich, meinProgramm), "der eigene Prozess ist sein Programm");
        assertTrue(Probestart.istProgramm(ich, Path.of(meinProgramm.toString().toUpperCase())), "Schreibweise egal");
        assertFalse(Probestart.istProgramm(ich, wurzel.resolve("bin").resolve("javaw.exe")), "anderer Pfad");
        assertEquals(0, Probestart.beendeProgramme(wurzel.resolve("bin").resolve("javaw.exe")),
                "kein Prozess dieses Programms: nichts beendet");
        assertTrue(ich.isAlive(), "der eigene Prozess lebt");
    }

    @Test
    void klartextsuche_bekannteDateienImOrdner_werdenUebergangen_neueNicht() throws IOException {
        String wert = ReferenzTicketStand.PFLICHT_SCHUTZ.get(9);
        Files.writeString(wurzel.resolve("Beispiel-Profil.txt"), "a " + wert, StandardCharsets.UTF_8);
        Files.writeString(wurzel.resolve("skillshield-profil.txt"), "a " + wert, StandardCharsets.UTF_8);
        assertEquals(2, Klartextsuche.dateienMitTreffern(wurzel, List.of(wert)));
        Set<String> bekannt = Set.of("Beispiel-Profil.txt", "skillshield-profil.txt");
        assertEquals(0, Klartextsuche.dateienMitTreffern(wurzel, List.of(wert), bekannt), "bekannte Dateien");
        Files.writeString(wurzel.resolve("neu.txt"), wert, StandardCharsets.UTF_16LE);
        assertEquals(1, Klartextsuche.dateienMitTreffern(wurzel, List.of(wert), bekannt), "eine neue Datei trifft");
    }

    /** Namen werden nur im obersten Ordner uebergangen: gleichnamige Dateien in Unterordnern zaehlen. */
    @Test
    void klartextsuche_gleichnamigeDateiImUnterordner_zaehltTrotzdem() throws IOException {
        String wert = ReferenzTicketStand.PFLICHT_SCHUTZ.get(9);
        Set<String> bekannt = Set.of("Beispiel-Profil.txt");
        Path unter = Files.createDirectories(wurzel.resolve("unter"));
        Files.writeString(unter.resolve("Beispiel-Profil.txt"), wert, StandardCharsets.UTF_8);
        assertEquals(1, Klartextsuche.dateienMitTreffern(wurzel, List.of(wert), bekannt));
        // ein anderer Ordner, dem nichts uebergeben wird, zaehlt jede Datei
        assertEquals(1, Klartextsuche.dateienMitTreffern(unter, List.of(wert), Set.of()));
        assertEquals(0, Klartextsuche.dateienMitTreffern(unter, List.of(wert), bekannt), "nur im Ordner selbst");
    }

    @Test
    void istProgramm_kurznameUngueltigerPfadUndFehlendeDatei() {
        ProcessHandle ich = ProcessHandle.current();
        Path echt = Path.of(ich.info().command().orElseThrow());
        assertTrue(Probestart.istProgramm(ich, echt));
        assertFalse(Probestart.istProgramm(ich, Path.of(echt.toString() + ".gibtEsNicht")), "fehlende Datei");
        assertFalse(Probestart.istProgramm(ich, wurzel.resolve("a").resolve("..").resolve("b.exe")));
        // 8.3-Kurzname des Ordners (falls das Dateisystem Kurznamen kennt): gleicher Prozess, gleicher Treffer
        String kurz = kurzname(echt);
        if (kurz != null) {
            assertTrue(Probestart.istProgramm(ich, Path.of(kurz)), "Kurzname");
        }
    }

    /** Der 8.3-Kurzname des Pfades ueber {@code cmd}-freie Mittel: nur wenn Windows ihn liefert, sonst {@code null}. */
    private static String kurzname(Path pfad) {
        try {
            Process p = new ProcessBuilder(Path.of(System.getenv("SystemRoot"), "System32", "cmd.exe").toString(),
                    "/d", "/c", "for %I in (\"" + pfad + "\") do @echo %~sI").redirectErrorStream(true).start();
            String aus = new String(p.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1).strip();
            p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS);
            return aus.isEmpty() || aus.equalsIgnoreCase(pfad.toString()) || !aus.contains("~") ? null : aus;
        } catch (IOException | InterruptedException | RuntimeException e) {
            return null;
        }
    }

    /** Einrichten (HAUPTWEG) und Entsperren (NEUSTART) nutzen dieselbe Passwortquelle; ein anderes scheitert. */
    @Test
    void tresorPasswort_einrichtenUndEntsperren_gleicheQuelle_falschesScheitert() {
        TresorTestdaten.SpeicherAblage ablage = new TresorTestdaten.SpeicherAblage();
        Tresor neuer = Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, TresorTestdaten.TEST_ITERATIONEN);
        assertEquals(12, Szenarien.tresorPasswort().length, "genau die zwoelf Zeichen der Untergrenze");
        assertEquals(TresorErgebnis.OK, neuer.einrichten(Szenarien.tresorPasswort(), Szenarien.tresorPasswort()));

        Tresor richtig = Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen,
                TresorTestdaten.TEST_ITERATIONEN);
        assertEquals(TresorErgebnis.OK, richtig.entsperren(Szenarien.tresorPasswort()));
        Tresor falsch = Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen,
                TresorTestdaten.TEST_ITERATIONEN);
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, falsch.entsperren(TresorTestdaten.passwortB()));
    }

    @Test
    void nurTextFormate_stringUndPlain_ja_htmlRtfDateiBild_nein() throws Exception {
        DataFlavor plain = new DataFlavor("text/plain;class=java.io.InputStream");
        assertTrue(Szenarien.nurTextFormate(List.of(DataFlavor.stringFlavor)));
        assertTrue(Szenarien.nurTextFormate(List.of(DataFlavor.stringFlavor, plain)));
        assertFalse(Szenarien.nurTextFormate(List.of(plain)), "ohne stringFlavor");
        assertFalse(Szenarien.nurTextFormate(List.of(DataFlavor.stringFlavor,
                new DataFlavor("text/html;class=java.lang.String"))));
        assertFalse(Szenarien.nurTextFormate(List.of(DataFlavor.stringFlavor,
                new DataFlavor("text/rtf;class=java.io.InputStream"))));
        assertFalse(Szenarien.nurTextFormate(List.of(DataFlavor.stringFlavor, DataFlavor.javaFileListFlavor)));
        assertFalse(Szenarien.nurTextFormate(List.of(DataFlavor.stringFlavor, DataFlavor.imageFlavor)));
    }

    @Test
    void probenumgebung_legtDenElternordnerDesTresorordnersAn_aberNieDenTresorordnerSelbst() throws IOException {
        try (Probenumgebung umgebung = Probenumgebung.anlegen(wurzel.resolve("SkillShield"), "elternordner")) {
            Path tresorordner = Probenumgebung.tresorordner(umgebung.heim());
            assertTrue(Files.isDirectory(tresorordner.getParent()), "Elternordner besteht");
            assertFalse(Files.exists(tresorordner), "der Tresorordner entsteht erst durch das Programm");
            assertFalse(Files.exists(umgebung.tresordatei()));
        }
    }
}
