package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.skillshield.app.Minidokument;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Die Java-Laufzeit aus dem Paket, erste Stufe ohne Bild (installationspaket T-2, AK-10, AK-13, AK-25, AK-26): Der
 * Probeordner {@code Test Ordner (aeoeue)} enthaelt eine Kopie der obersten Dateien des Pakets und von
 * {@code laufzeit}. Gestartet wird {@code laufzeit\bin\java.exe -Djava.awt.headless=true -jar skillshield.jar} mit
 * dem Suchpfad nur {@code System32}, Heim, Temp, {@code LOCALAPPDATA} und {@code APPDATA} auf Wegwerf- und
 * Fallenordnern. Erwartet sind Rueckgabewert 2 und genau die eine Zeile "SkillShield benoetigt eine grafische
 * Oberflaeche." auf der Fehlerausgabe, nichts auf der Standardausgabe, keine Aenderung am Probeordner und leere
 * Fallenordner.
 *
 * <p>Laeuft nur im Lauf {@code jar-tests} nach dem Paketbau ({@code skillshield.paket} und
 * {@code skillshield.testclasses} gesetzt); sonst "uebersprungen". Kein Fenster, kein Zugriff auf den Benutzerordner
 * (das Heim ist das Wegwerf-Heim).
 *
 * <p>Zweite Stufe (installationspaket T-3; AK-13, AK-18, AK-21 bis AK-26, AK-34): Probeordner {@code Test Ordner
 * (aeoeue)} mit Kopie von JAR, {@code laufzeit} und {@code texterkennung}. Eine zweite JVM mit der Laufzeit aus dem
 * Paket ({@code PaketLaufzeitProbe}) benutzt nur den Standardweg des Produkts: Referenz-Ticket, je eine {@code .txt},
 * {@code .docx}, {@code .xlsx} und {@code .pdf}, ein PNG und ein JPEG ueber die Sitzung, die Modulliste, die Texte der
 * 56 Pruefbilder gegen {@code texterkennung-alt.txt} (nur Laenge und Pruefsumme) und fehlende Teile. Ohne
 * {@code texterkennung} im Paket (Bau ohne Quelle) "uebersprungen, nicht geprueft".
 */
class PaketLaufzeitIT {

    private static final Duration FRIST = Duration.ofSeconds(60);
    private static final Path SKRIPT_QUELLE = Path.of("src", "main", "start", "SkillShield.cmd");

    /** Der feste Text ohne Bildschirm (wie {@code SkillShieldApp.KEIN_BILDSCHIRM}, dort nicht sichtbar). */
    private static final String KEIN_BILDSCHIRM = "SkillShield benötigt eine grafische Oberfläche.";

    static Path paket() {
        String ordner = System.getProperty("skillshield.paket");
        assumeTrue(ordner != null && System.getProperty("skillshield.testclasses") != null,
                "nur im Lauf jar-tests nach dem Paketbau (skillshield.paket oder skillshield.testclasses fehlt)");
        assumeTrue(System.getProperty("os.name", "").startsWith("Windows"), "die Laufzeit im Paket ist fuer Windows");
        Path paket = Path.of(ordner);
        assertTrue(Files.isDirectory(paket.resolve("laufzeit")), "die Laufzeit im Paket fehlt (paket-bauen)");
        return paket;
    }

    /** Relativer Pfad, Art, Groesse und Aenderungszeit aller Eintraege (nur Metadaten, sortiert, ohne Verweise). */
    static List<String> schnappschuss(Path ordner) throws IOException {
        List<String> eintraege = new ArrayList<>();
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                eintraege.add(ordner.relativize(p) + "|" + (a.isDirectory() ? "Ordner" : "Datei") + "|" + a.size() + "|"
                        + a.lastModifiedTime().toMillis());
            }
        }
        return eintraege.stream().sorted().toList();
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.MINUTES)
    void ohneBildschirm_mitDerLaufzeitAusDemPaket_code2_nurDerFesteSatz_nichtsGeschrieben() throws Exception {
        Path paket = paket();
        Probenumgebung.Schnappschuss vorherEcht = Probenumgebung.echterBereich();
        try (Probenumgebung umgebung = Probenumgebung.anlegen(paket, "paket-laufzeit")) {
            umgebung.kopiereOrdner(paket.resolve("laufzeit"));
            Path ordner = umgebung.probeordner();
            assertTrue(ordner.getFileName().toString().contains("(") && ordner.toString().contains(" "),
                    "der Probeordner hat Leerzeichen und Klammern");
            Path java = ordner.resolve("laufzeit").resolve("bin").resolve("java.exe");
            assertTrue(Files.isRegularFile(java), "java.exe der Laufzeit im Probeordner");
            List<String> vorher = schnappschuss(ordner);

            // Die vier Optionen des Startskripts gehoeren dazu (ohne -XX:-UsePerfData legt die JVM Dateien in Temp an).
            List<String> befehl = new ArrayList<>(List.of(java.toString()));
            befehl.addAll(StartketteIT.optionenAusStartskript(SKRIPT_QUELLE));
            befehl.addAll(List.of("-Djava.awt.headless=true", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
                    "-Duser.home=" + umgebung.heim(), "-Djava.io.tmpdir=" + umgebung.temp(), "-jar",
                    ordner.resolve("skillshield.jar").toString()));

            StartketteIT.Lauf lauf = StartketteIT.starte(umgebung, "laufzeit-ohne-bildschirm", befehl,
                    Map.of("PATH", Path.of(System.getenv("SystemRoot"), "System32").toString()), FRIST,
                    umgebung.ausgaben());

            assertEquals(2, lauf.code(), "Rueckgabewert ohne Bildschirm");
            assertEquals("", Files.readString(lauf.aus(), StandardCharsets.UTF_8), "nichts auf der Standardausgabe");
            assertEquals(KEIN_BILDSCHIRM + System.lineSeparator(), Files.readString(lauf.fehler(),
                    StandardCharsets.UTF_8), "genau die eine Zeile auf der Fehlerausgabe");
            assertEquals(vorher, schnappschuss(ordner), "der Probeordner blieb unveraendert");
            assertEquals(1, schnappschuss(umgebung.fallenLokal()).size(), "Fallenordner LOCALAPPDATA leer");
            assertEquals(1, schnappschuss(umgebung.fallenRoaming()).size(), "Fallenordner APPDATA leer");
            assertFalse(Files.exists(Probenumgebung.tresorordner(umgebung.heim())), "kein Tresorordner im Heim");
            try (Stream<Path> temp = Files.list(umgebung.temp())) {
                assertEquals(List.of(), temp.toList(), "Temp bleibt leer");
            }
        }
        assertEquals(vorherEcht, Probenumgebung.echterBereich(), "der echte Bereich blieb unveraendert");
    }

    // ------------------------------------------------------------------ zweite Stufe: mit Texterkennung (T-3)

    static final String HAUPTKLASSE = "de.skillshield.app.paket.PaketLaufzeitProbe";
    private static final String MESSPROBE = "de.skillshield.app.PaketVorabProbe";
    private static final Path ALT_LISTE = Path.of("..", "docs", "features", "installationspaket",
            "texterkennung-alt.txt");

    /** Das Paket, nur wenn es die Texterkennung enthaelt; sonst "uebersprungen, nicht geprueft". */
    static Path paketMitTexterkennung() {
        Path paket = paket();
        assumeTrue(Files.isRegularFile(paket.resolve("texterkennung").resolve("libtesseract-5.dll")),
                "uebersprungen, nicht geprueft: Das Paket wurde ohne Texterkennung gebaut");
        return paket;
    }

    private static String codeOrt(Class<?> klasse) throws Exception {
        return Path.of(klasse.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
    }

    /** Ein Probeordner mit Kopien von JAR, Skript, {@code laufzeit} und {@code texterkennung} (einmal je Klasse). */
    private static Probenumgebung umgebungMitTexterkennung(Path paket, String name) throws IOException {
        Probenumgebung umgebung = Probenumgebung.anlegen(paket, name);
        umgebung.kopiereOrdner(paket.resolve("laufzeit"));
        umgebung.kopiereOrdner(paket.resolve("texterkennung"));
        return umgebung;
    }

    /**
     * Startet eine Probe mit der Laufzeit aus dem Probeordner: Suchpfad nur {@code System32}, Heim, Temp,
     * {@code LOCALAPPDATA} und {@code APPDATA} auf Wegwerf- und Fallenordnern, Arbeitsordner der Modulordner (nicht der
     * Probeordner; dort liest {@code ReferenzTicketStand} das Referenz-Ticket relativ).
     */
    private static StartketteIT.Lauf starteProbe(Probenumgebung umgebung, String name, String hauptklasse,
            List<String> args, Map<String, String> zusatzUmgebung, List<String> zusatzOptionen) throws Exception {
        return starteProbe(umgebung, umgebung.probeordner(), name, hauptklasse, args, zusatzUmgebung, zusatzOptionen);
    }

    /**
     * Wie oben, aber mit einem Programmordner, der nicht der Probeordner selbst ist (installationspaket T-4: der
     * Ordner {@code SkillShield} der entpackten ZIP, {@code PaketZipIT}).
     */
    static StartketteIT.Lauf starteProbe(Probenumgebung umgebung, Path ordner, String name, String hauptklasse,
            List<String> args, Map<String, String> zusatzUmgebung, List<String> zusatzOptionen) throws Exception {
        List<String> befehl = new ArrayList<>(List.of(ordner.resolve("laufzeit").resolve("bin").resolve("java.exe")
                .toString()));
        befehl.addAll(StartketteIT.optionenAusStartskript(SKRIPT_QUELLE));
        befehl.addAll(List.of("-Djava.awt.headless=true", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
                "-Duser.home=" + umgebung.heim(), "-Djava.io.tmpdir=" + umgebung.temp()));
        befehl.addAll(zusatzOptionen);
        befehl.addAll(List.of("-cp", String.join(java.io.File.pathSeparator,
                ordner.resolve("skillshield.jar").toString(), System.getProperty("skillshield.testclasses"),
                codeOrt(de.skillshield.io.PaketVorab.class), codeOrt(Minidokument.class)), hauptklasse));
        befehl.addAll(args);
        Map<String, String> env = new java.util.LinkedHashMap<>();
        env.put("PATH", Path.of(System.getenv("SystemRoot"), "System32").toString());
        env.putAll(zusatzUmgebung);
        return StartketteIT.starte(umgebung, name, befehl, env, Duration.ofMinutes(4), Path.of("").toAbsolutePath());
    }

    /** Name, Groesse und SHA-256 jeder Datei (und jedes Ordners) unter dem Ordner, sortiert (AK-25). */
    static List<String> inhalt(Path ordner) throws IOException {
        List<String> zeilen = new ArrayList<>();
        try (Stream<Path> baum = Files.walk(ordner)) {
            for (Path p : baum.toList()) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                zeilen.add(ordner.relativize(p) + "|" + (a.isDirectory() ? "Ordner" : a.size() + "|"
                        + PaketBauSchritt.sha256(p)));
            }
        }
        return zeilen.stream().sorted().toList();
    }

    static Map<String, List<String>> bericht(Path datei) throws IOException {
        Map<String, List<String>> m = new java.util.LinkedHashMap<>();
        for (String zeile : Files.readAllLines(datei, StandardCharsets.UTF_8)) {
            int i = zeile.indexOf('=');
            if (i > 0) {
                m.computeIfAbsent(zeile.substring(0, i), k -> new ArrayList<>()).add(zeile.substring(i + 1));
            }
        }
        return m;
    }

    static String eins(Map<String, List<String>> w, String schluessel) {
        List<String> l = w.get(schluessel);
        assertTrue(l != null && l.size() == 1, "Schluessel nicht genau einmal im Bericht: " + schluessel);
        return l.get(0);
    }

    static boolean unter(String modul, Path ordner) {
        String o = ordner.toString().toLowerCase(java.util.Locale.ROOT);
        return modul.toLowerCase(java.util.Locale.ROOT).startsWith(o.endsWith("\\") ? o : o + "\\");
    }

    /** Die erfundenen Quellen der Probe: je eine .txt, .docx, .xlsx und .pdf, ein PNG und ein JPEG mit dem Satz. */
    static Path quellenAnlegen(Probenumgebung umgebung) throws IOException {
        Path quellen = Files.createDirectories(umgebung.wurzel().resolve("quellen"));
        Path dokumente = Files.createDirectories(quellen.resolve("dokumente"));
        Files.writeString(dokumente.resolve("probe.txt"), "Der Server 192.0.2.7 antwortet nicht.\n",
                StandardCharsets.UTF_8);
        Files.write(dokumente.resolve("probe.docx"), Minidokument.docx("Der Server 192.0.2.7 antwortet nicht."));
        Files.write(dokumente.resolve("probe.xlsx"), Minidokument.xlsx("Der Server 192.0.2.7 antwortet nicht."));
        Files.write(dokumente.resolve("probe.pdf"),
                de.skillshield.io.pdf.PdfBaukasten.einfach("Der Server 192.0.2.7 antwortet nicht."));
        Path bilder = Files.createDirectories(quellen.resolve("bilder"));
        Files.write(bilder.resolve("bild.png"), de.skillshield.io.PaketVorab.bildMitText(false,
                PaketLaufzeitProbe.SATZ));
        Files.write(bilder.resolve("bild.jpg"), de.skillshield.io.PaketVorab.bildMitText(true,
                PaketLaufzeitProbe.SATZ));
        return quellen;
    }

    /**
     * Prueft den Bericht des Modus {@code dateien} (AK-34, AK-18): die Fundliste am Referenz-Ticket, die vier
     * Dokumente, PNG und JPEG ueber die Sitzung und die Modulliste. Jede DLL der Texterkennung und
     * {@code jnidispatch.dll} kommen aus {@code <ordner>/texterkennung}, jedes Modul aus {@code ordner} oder Windows.
     * Wegen der Wiederverwendung in {@code PaketZipIT} (installationspaket T-4) aus dem Test herausgezogen.
     */
    static void pruefeDateienBericht(Map<String, List<String>> w, Path ordner) throws IOException {
        assertEquals("true", eins(w, "ticket.gleich"), "AK-34: die Fundliste des Referenz-Tickets ist gleich");
        assertEquals(List.of("probe.docx;DOCX;true", "probe.pdf;PDF;true", "probe.txt;TXT;true",
                "probe.xlsx;XLSX;true"), w.get("dokument"), "txt, docx, xlsx und pdf werden geladen");
        for (String art : List.of("png", "jpg")) {
            String bild = "bild." + art;
            assertEquals("0", eins(w, bild + ".ausgang"), bild + " geladen");
            assertEquals("true", eins(w, bild + ".satz"), bild + ": der Satz wurde erkannt");
            assertEquals(art.equals("png") ? "Bild (PNG)" : "Bild (JPEG)",
                    eins(w, bild + ".status").replaceFirst("^Datei geladen: ([^,]*).*$", "$1"),
                    bild + ": Statuszeile");
            assertEquals("true", eins(w, bild + ".rueckfrage"), bild + ": Rueckfrage vor Fuer KI kopieren");
            assertEquals("0", eins(w, bild + ".fehler"), bild + ": keine Fehlermeldung");
        }
        // AK-18: jede DLL der Texterkennung und jnidispatch.dll kommen aus dem Probeordner
        List<String> module = w.get("modul");
        Path texterkennung = ordner.resolve("texterkennung");
        List<String> tesseractNamen = PaketBauSchritt.sollListe(PaketBauSchritt.SOLL_LISTE).stream()
                .map(PaketBauSchritt.Teil::pfad).filter(p -> p.endsWith(".dll")).map(String::toLowerCase)
                .toList();
        List<String> aus = module.stream().filter(m -> unter(m, texterkennung)).toList();
        assertTrue(aus.stream().anyMatch(m -> m.toLowerCase().endsWith("\\libtesseract-5.dll")), "Bibliothek");
        assertTrue(aus.stream().anyMatch(m -> m.toLowerCase().endsWith("\\jnidispatch.dll")), "jnidispatch.dll");
        for (String m : module) {
            String name = m.substring(m.lastIndexOf('\\') + 1).toLowerCase();
            if (tesseractNamen.contains(name)) {
                assertTrue(unter(m, texterkennung), "Modul der Texterkennung nicht aus dem Probeordner: " + name);
            }
            assertFalse(m.toLowerCase().contains("program files\\tesseract-ocr"), "Modul aus dem alten Ort");
            assertTrue(unter(m, ordner) || unter(m, Path.of(System.getenv("SystemRoot"))),
                    "Modul ausserhalb von Probeordner, Laufzeit und Windows: "
                            + m.substring(m.lastIndexOf('\\') + 1));
        }
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    void mitTexterkennung_ticketDokumenteUndBilder_ausDemPaket_nurModuleAusDemProbeordner_nichtsGeschrieben()
            throws Exception {
        Path paket = paketMitTexterkennung();
        Probenumgebung.Schnappschuss vorherEcht = Probenumgebung.echterBereich();
        try (Probenumgebung umgebung = umgebungMitTexterkennung(paket, "paket-texterkennung")) {
            Path ordner = umgebung.probeordner();
            Path quellen = quellenAnlegen(umgebung);
            Path bericht = umgebung.ausgaben().resolve("bericht-dateien.txt");
            List<String> inhaltVorher = inhalt(ordner);
            List<String> heimVorher = schnappschuss(umgebung.heim());
            List<String> tempVorher = schnappschuss(umgebung.temp());
            // AK-22: Der Probeordner gehoert dem Benutzer und ist schreibbar; die Texterkennung wird trotzdem gelesen.
            assertTrue(Files.isWritable(ordner.resolve("texterkennung").resolve("libtesseract-5.dll")),
                    "der Ort ist schreibbar");

            StartketteIT.Lauf lauf = starteProbe(umgebung, "texterkennung-dateien", HAUPTKLASSE,
                    List.of("dateien", quellen.toString(), bericht.toString()), Map.of(), List.of());

            assertEquals(0, lauf.code(), "Probe endet mit 0: " + Files.readString(lauf.fehler()));
            assertEquals("", Files.readString(lauf.aus(), StandardCharsets.UTF_8), "AK-26: Standardausgabe leer");
            assertEquals("", Files.readString(lauf.fehler(), StandardCharsets.UTF_8), "AK-26: Fehlerausgabe leer");
            pruefeDateienBericht(bericht(bericht), ordner);
            // AK-25, AK-26: nichts geschrieben
            assertEquals(inhaltVorher, inhalt(ordner), "AK-25: der Probeordner ist byte-gleich zu vorher");
            assertEquals(heimVorher, schnappschuss(umgebung.heim()), "Heim unveraendert");
            assertEquals(tempVorher, schnappschuss(umgebung.temp()), "Temp unveraendert");
            assertEquals(1, schnappschuss(umgebung.fallenLokal()).size(), "Fallenordner LOCALAPPDATA leer");
            assertEquals(1, schnappschuss(umgebung.fallenRoaming()).size(), "Fallenordner APPDATA leer");
            assertFalse(Files.exists(Probenumgebung.tresorordner(umgebung.heim()).resolve("skillshield-tresor.bin")));
        }
        assertEquals(vorherEcht, Probenumgebung.echterBereich(), "der echte Bereich blieb unveraendert");
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.MINUTES)
    void mitTexterkennung_dieTexteDerPruefbilder_sindGleichDenenAmAltenOrt_AK23() throws Exception {
        Path paket = paketMitTexterkennung();
        try (Probenumgebung umgebung = umgebungMitTexterkennung(paket, "paket-texterkennung-alt")) {
            Path bilder = Files.createDirectories(umgebung.wurzel().resolve("pruefbilder"));
            int i = 0;
            for (de.skillshield.io.PaketVorab.Bild b : de.skillshield.io.PaketVorab.bilder()) {
                boolean png = b.bytes().length > 0 && (b.bytes()[0] & 0xFF) == 0x89;
                Files.write(bilder.resolve(String.format(java.util.Locale.ROOT, "%03d-%s.%s", i++,
                        b.name().replaceAll("[^A-Za-z0-9._-]", "_"), png ? "png" : "jpg")), b.bytes());
            }
            Path bericht = umgebung.ausgaben().resolve("bericht-bilder.txt");

            StartketteIT.Lauf lauf = starteProbe(umgebung, "texterkennung-bilder", MESSPROBE,
                    List.of("bilder", "standard", "-", bilder.toString(), bericht.toString()), Map.of(), List.of());

            assertEquals(0, lauf.code(), Files.readString(lauf.fehler()));
            List<String> alt = Files.readAllLines(ALT_LISTE, StandardCharsets.UTF_8).stream().map(String::strip)
                    .filter(z -> !z.isEmpty()).toList();
            assertEquals(56, alt.size(), "die eingefrorene Liste hat 56 Pruefbilder");
            List<String> neu = Files.readAllLines(bericht, StandardCharsets.UTF_8).stream()
                    .filter(z -> z.startsWith("bild=")).map(z -> z.substring("bild=".length())).toList();
            assertEquals(alt, neu, "AK-23: Laenge und Pruefsumme der Texte, alt gegen neu (kein Text im Bericht)");
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.MINUTES)
    void fehlteinTeil_lehntDasProgrammDasBildAbOhnePfad_nachDemZurueckbenennenWirdGelesen_AK21()
            throws Exception {
        Path paket = paketMitTexterkennung();
        try (Probenumgebung umgebung = umgebungMitTexterkennung(paket, "paket-texterkennung-fehlt")) {
            Path ordner = umgebung.probeordner();
            Path bild = Files.write(umgebung.wurzel().resolve("bild.png"),
                    de.skillshield.io.PaketVorab.bildMitText(false, PaketLaufzeitProbe.SATZ));
            Path bericht = umgebung.ausgaben().resolve("bericht-fehlt.txt");

            StartketteIT.Lauf lauf = starteProbe(umgebung, "texterkennung-fehlt", HAUPTKLASSE,
                    List.of("fehlt", bild.toString(), ordner.resolve("texterkennung").toString(),
                            bericht.toString()), Map.of(), List.of());

            assertEquals(0, lauf.code(), Files.readString(lauf.fehler()));
            assertEquals("", Files.readString(lauf.fehler(), StandardCharsets.UTF_8));
            Map<String, List<String>> w = bericht(bericht);
            de.skillshield.io.DateiAbgelehnt m24 = new de.skillshield.io.DateiAbgelehnt(
                    de.skillshield.io.Ablehnung.TEXTERKENNUNG_FEHLT);
            assertEquals("M-24/0", eins(w, "jnidispatch.dll.fehlt"));
            assertEquals("M-24/0", eins(w, "libtesseract-5.dll.fehlt"));
            assertEquals(de.skillshield.ui.logik.Texte.ablehnung(m24), eins(w, "jnidispatch.dll.fehlt.text"));
            assertEquals("M-25/1", eins(w, "deu.traineddata.fehlt"));
            assertEquals("M-25/2", eins(w, "eng.traineddata.fehlt"));
            assertEquals(de.skillshield.ui.logik.Texte.ablehnung(new de.skillshield.io.DateiAbgelehnt(
                    de.skillshield.io.Ablehnung.SPRACHMODELL_FEHLT, 1)), eins(w, "deu.traineddata.fehlt.text"));
            assertEquals("GELADEN", eins(w, "deu.traineddata.zurueck"), "nach dem Zurueckbenennen wird gelesen");
            assertEquals("GELADEN", eins(w, "eng.traineddata.zurueck"), "nach dem Zurueckbenennen wird gelesen");
            for (String text : w.entrySet().stream().filter(e -> e.getKey().endsWith(".text"))
                    .flatMap(e -> e.getValue().stream()).toList()) {
                assertFalse(text.contains("\\") || text.contains(":/") || text.contains("texterkennung"),
                        "die Meldung nennt keinen Pfad");
            }
        }
    }
}
