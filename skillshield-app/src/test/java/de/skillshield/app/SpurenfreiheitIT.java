package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.TresorAblage;
import de.skillshield.io.bild.BildProbeQuellen;
import de.skillshield.io.pdf.PdfBaukasten;
import de.skillshield.vault.TresorTestdaten;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Nachweis in einer zweiten JVM mit der gebauten JAR (laeuft nach {@code package}, siehe Surefire-Lauf
 * {@code jar-tests}): Start ohne Bildschirm (AK-1), nichts auf der Platte (AK-44), keine Konsolenausgabe ausser dem
 * festen Text (AK-51), ganze Sitzung ueber den zentralen Handler ohne Spuren (AK-44, AK-50, AK-51).
 */
class SpurenfreiheitIT {

    private static final String FESTER_TEXT = "SkillShield benötigt eine grafische Oberfläche."
            + System.lineSeparator();

    private static Path jar() {
        String pfad = System.getProperty("skillshield.jar");
        assertTrue(pfad != null && Files.isRegularFile(Path.of(pfad)),
                "skillshield.jar fehlt (nur im Lauf jar-tests nach package vorhanden)");
        return Path.of(pfad);
    }

    @Test
    void ohneBildschirmEndetDieJarMitCode2UndDemFestenTextUndHinterlaesstNichts(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);

        ZweiteJvm.Ergebnis ergebnis = jvm.starte(List.of("-jar", jar().toString()));

        assertEquals(2, ergebnis.code());
        assertEquals("", ergebnis.standardausgabe());
        assertEquals(FESTER_TEXT, ergebnis.fehlerausgabe());
        assertEquals(List.of(), jvm.spuren());
    }

    @Test
    void zusaetzlicheArgumenteAendernNichtsAmVerhaltenOhneBildschirm(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);

        ZweiteJvm.Ergebnis ergebnis = jvm.starte(List.of("-jar", jar().toString(), "x", "y"));

        assertEquals(2, ergebnis.code());
        assertEquals(FESTER_TEXT, ergebnis.fehlerausgabe());
        assertEquals(List.of(), jvm.spuren());
    }

    @Test
    void vollstaendigeSitzungMitMarkernUndErzwungenenFehlernHinterlaesstNichtsUndSchweigt(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        String testklassen = System.getProperty("skillshield.testclasses");
        assertTrue(testklassen != null && Files.isDirectory(Path.of(testklassen)), "Testklassen fehlen");
        String klassenpfad = jar() + File.pathSeparator + testklassen;

        ZweiteJvm.Ergebnis ergebnis = jvm.starte(List.of("-cp", klassenpfad, "de.skillshield.app.SitzungsProbe"));

        assertEquals(0, ergebnis.code(), ergebnis.fehlerausgabe());
        assertEquals("", ergebnis.standardausgabe());
        assertEquals("", ergebnis.fehlerausgabe());
        assertFalse(ergebnis.standardausgabe().contains(SitzungsProbe.MARKER));
        assertFalse(ergebnis.fehlerausgabe().contains(SitzungsProbe.MARKER));
        assertEquals(List.of(), jvm.spuren());
    }

    // ------------------------------------------------------------------ Tresor (tresor-grundlage T-7, AK-1, AK-2,
    // AK-7, AK-13, AK-25, AK-32)

    /** Der Tresorordner unter einem Heimordner: so legt ihn {@code TresorAblage} an (Windows und sonst). */
    private static Path tresorOrdnerUnter(Path heim) {
        Path eltern = TresorProbe.elternordner(heim);
        return eltern.resolve(windows() ? "SkillShield" : "skillshield");
    }

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /**
     * Nur die Metadaten (Existenz, Groesse, Aenderungszeit) von Tresorordner und Tresordatei im echten Benutzerprofil
     * dieses Rechners; es wird nichts gelesen (kein Inhalt), nichts angelegt, nichts veraendert. Der Plan verlangt,
     * dass sie nach der Probe unveraendert sind (AK-32).
     */
    private static String metadatenDesEchtenTresorOrts() {
        Path ordner = tresorOrdnerUnter(Path.of(System.getProperty("user.home")));
        return metadaten(ordner) + "|" + metadaten(ordner.resolve(TresorAblage.DATEINAME));
    }

    private static String metadaten(Path pfad) {
        try {
            BasicFileAttributes a = Files.readAttributes(pfad, BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            return a.size() + "@" + a.lastModifiedTime();
        } catch (NoSuchFileException e) {
            return "fehlt";
        } catch (IOException e) {
            return "nicht-lesbar";
        }
    }

    /** Ergebnis einer Tresor-Probe samt den Fallenordnern fuer {@code LOCALAPPDATA} und {@code APPDATA}. */
    private record TresorLauf(ZweiteJvm jvm, ZweiteJvm.Ergebnis ergebnis, Path falleLokal, Path falleRoaming) {
    }

    /**
     * Startet {@link TresorProbe} in einer zweiten JVM mit der gebauten JAR, den Testklassen und den Testklassen des
     * Tresors (Testpasswoerter). Heim, Temp und Arbeitsverzeichnis sind leere Ordner in {@code wurzel}; im Heim
     * bestehen vorab nur {@code AppData\Local} (sonst {@code .local/share}). {@code LOCALAPPDATA}, {@code APPDATA} und
     * {@code XDG_DATA_HOME} der zweiten JVM zeigen auf leere Fallenordner. Die Probe selbst bricht vor jedem Zugriff
     * ab, wenn {@code user.home} nicht genau der Wegwerf-Heimordner ist (Sicherung der Klasse). Vorher und nachher
     * werden die Metadaten des echten Tresorortes verglichen.
     */
    private TresorLauf tresorProbe(Path wurzel, String modus) throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Files.createDirectories(TresorProbe.elternordner(jvm.heim()));
        Path falleLokal = Files.createDirectory(wurzel.resolve("falle-lokal"));
        Path falleRoaming = Files.createDirectory(wurzel.resolve("falle-roaming"));
        String testklassen = System.getProperty("skillshield.testclasses");
        assertTrue(testklassen != null && Files.isDirectory(Path.of(testklassen)), "Testklassen fehlen");
        String klassenpfad = jar() + File.pathSeparator + testklassen + File.pathSeparator
                + ZweiteJvm.klassenpfadDerKlassen(TresorTestdaten.class);
        String echtesHeim = System.getProperty("user.home");
        Assumptions.assumeTrue(TresorProbe.darfLaufen(jvm.heim().toString(), jvm.heim().toString(), echtesHeim),
                "Wegwerf-Heim ist das echte Heim oder enthaelt es: nicht ausfuehrbar");
        String vorher = metadatenDesEchtenTresorOrts();

        ZweiteJvm.Ergebnis ergebnis = jvm.starteGesichert(
                List.of("-cp", klassenpfad, "de.skillshield.app.TresorProbe", modus, jvm.heim().toString(),
                        echtesHeim),
                Map.of("LOCALAPPDATA", falleLokal.toString(), "APPDATA", falleRoaming.toString(),
                        "XDG_DATA_HOME", falleLokal.toString()));

        assertEquals(vorher, metadatenDesEchtenTresorOrts(),
                "der echte Tresorort dieses Rechners ist in Existenz, Groesse und Aenderungszeit unveraendert");
        return new TresorLauf(jvm, ergebnis, falleLokal, falleRoaming);
    }

    private static void erwarteErfolg(TresorLauf lauf) {
        assertEquals(0, lauf.ergebnis().code(), lauf.ergebnis().fehlerausgabe());
        assertEquals("ok\n", lauf.ergebnis().standardausgabe().replace("\r\n", "\n"));
        assertEquals("", lauf.ergebnis().fehlerausgabe());
    }

    private static List<String> vorabOrdner() {
        return windows() ? List.of("heim/AppData", "heim/AppData/Local")
                : List.of("heim/.local", "heim/.local/share");
    }

    private static List<String> leer(Path ordner) throws IOException {
        try (var s = Files.walk(ordner)) {
            return s.filter(p -> !p.equals(ordner)).map(p -> ordner.relativize(p).toString()).sorted().toList();
        }
    }

    @Test
    void tresorOhneHandlung_startOeffnenScanBeenden_hinterlaesstKeineSpurAusserDenVorabAngelegtenOrdnern(
            @TempDir Path wurzel) throws Exception {
        TresorLauf lauf = tresorProbe(wurzel, TresorProbe.MODUS_OHNE);

        erwarteErfolg(lauf);
        assertEquals(vorabOrdner(), lauf.jvm().spuren(), "keine Spur ausser den vorab angelegten Ordnern");
        assertEquals(List.of(), leer(lauf.falleLokal()), "LOCALAPPDATA der zweiten JVM bleibt leer");
        assertEquals(List.of(), leer(lauf.falleRoaming()), "APPDATA der zweiten JVM bleibt leer");
    }

    @Test
    void tresorEinrichten_legtGenauDieEineDateiAmBenutzerortAn_nirgendsSonst(@TempDir Path wurzel)
            throws Exception {
        TresorLauf lauf = tresorProbe(wurzel, TresorProbe.MODUS_EINRICHTEN);

        erwarteErfolg(lauf);
        Path ordner = tresorOrdnerUnter(lauf.jvm().heim());
        List<String> erwartet = new ArrayList<>(vorabOrdner());
        erwartet.add("heim/" + lauf.jvm().heim().relativize(ordner).toString().replace('\\', '/'));
        erwartet.add(erwartet.get(erwartet.size() - 1) + "/" + TresorAblage.DATEINAME);
        List<String> gesamt = new ArrayList<>(lauf.jvm().spuren());
        assertEquals(erwartet, gesamt, "genau diese Ordner und genau diese eine Datei, sonst nichts");
        assertTrue(Files.size(ordner.resolve(TresorAblage.DATEINAME)) > 0, "die Datei hat Inhalt");
        assertEquals(List.of(), leer(lauf.falleLokal()), "LOCALAPPDATA der zweiten JVM bleibt leer");
        assertEquals(List.of(), leer(lauf.falleRoaming()), "APPDATA der zweiten JVM bleibt leer");
        assertEquals(List.of(), leer(wurzel.resolve("arbeit")), "das Arbeitsverzeichnis bleibt leer");
    }

    @Test
    void eineDateiGleichenNamensImArbeitsverzeichnisWirdNieGelesenUndNieVeraendert(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Path attrappe = Files.write(wurzel.resolve("arbeit").resolve(TresorAblage.DATEINAME),
                new byte[] {9, 9, 9, 9, 9});
        Files.createDirectories(TresorProbe.elternordner(jvm.heim()));
        Path falle = Files.createDirectory(wurzel.resolve("falle-lokal"));
        String testklassen = System.getProperty("skillshield.testclasses");
        String klassenpfad = jar() + File.pathSeparator + testklassen + File.pathSeparator
                + ZweiteJvm.klassenpfadDerKlassen(TresorTestdaten.class);
        String echtesHeim = System.getProperty("user.home");
        Assumptions.assumeTrue(TresorProbe.darfLaufen(jvm.heim().toString(), jvm.heim().toString(), echtesHeim),
                "Wegwerf-Heim ist das echte Heim oder enthaelt es: nicht ausfuehrbar");

        ZweiteJvm.Ergebnis ergebnis = jvm.starteGesichert(
                List.of("-cp", klassenpfad, "de.skillshield.app.TresorProbe", TresorProbe.MODUS_OHNE,
                        jvm.heim().toString(), echtesHeim),
                Map.of("LOCALAPPDATA", falle.toString(), "APPDATA", falle.toString()));

        assertEquals(0, ergebnis.code(), ergebnis.fehlerausgabe());
        assertEquals("ok\n", ergebnis.standardausgabe().replace("\r\n", "\n"),
                "die Probe sah \"kein Tresor\": die Datei im Arbeitsverzeichnis wurde nicht gelesen");
        assertTrue(java.util.Arrays.equals(new byte[] {9, 9, 9, 9, 9}, Files.readAllBytes(attrappe)),
                "die Attrappe blieb byte-gleich");
        List<String> erwartet = new ArrayList<>(vorabOrdner());
        erwartet.add("arbeit/" + TresorAblage.DATEINAME);
        assertEquals(erwartet.stream().sorted().toList(), jvm.spuren().stream().sorted().toList(),
                "ausser den Vorab-Ordnern und der Attrappe entstand nichts");
    }

    // ---------------------------------------------------------- Dateien (datei-import-stufe1 T-3, AK-48, AK-56, AK-69)

    static final String DATEI_MARKE = "dateiprobe.marker-quarz@example.org";
    static final String NAMENS_MARKE = "namensmarke-dp";
    private static final String BILD_ADRESSE = "http://adresse-dp.example.invalid/profil";
    private static final String BILD_PFAD = "C:\\Ordner-dp\\datei.txt";

    /**
     * Die Quelldateien der Probe: vier Textformate (UTF-8, mit Kennung und CRLF, Windows-1252, CSV), Office, PDF und
     * (datei-import-screenshots T-12a) zwei gültige Bilder mit Marke und Verweisen in den Metadaten und ein nicht
     * dekodierbares Bild.
     */
    static Map<String, byte[]> dateiQuellen() {
        Map<String, byte[]> quellen = new java.util.LinkedHashMap<>();
        java.nio.charset.Charset w1252 = java.nio.charset.Charset.forName("windows-1252");
        quellen.put("a-" + NAMENS_MARKE + ".txt",
                ("Kontakt " + DATEI_MARKE + "\nServer 192.0.2.7 antwortet nicht\n")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        byte[] md = ("\r\nMail " + DATEI_MARKE + "\r\nzweite Zeile\r\n")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] mitKennung = new byte[md.length + 3];
        mitKennung[0] = (byte) 0xEF;
        mitKennung[1] = (byte) 0xBB;
        mitKennung[2] = (byte) 0xBF;
        System.arraycopy(md, 0, mitKennung, 3, md.length);
        quellen.put("b-" + NAMENS_MARKE + ".md", mitKennung);
        quellen.put("c-" + NAMENS_MARKE + ".log", ("Fehler für " + DATEI_MARKE + " um Mittag\r")
                .getBytes(w1252));
        quellen.put("d-" + NAMENS_MARKE + ".csv", ("name;wert\nQuarz;" + DATEI_MARKE + "\n")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        // datei-import-pdf T-6 (Kap. 11 Nr. 9): die bisherige "PDF"-Quelle (nur der Kopf %PDF-1.4) ist jetzt der Fall
        // "abgelehntes Format" und heisst .png; die PDF-Faelle folgen unten
        // Erweitert durch datei-import-screenshots T-10 (aus T-12 vorgezogen, A-T10-5): .png ist ein Format, es ist
        // jetzt eine .gif
        quellen.put("e-" + NAMENS_MARKE + ".gif", "%PDF-1.4".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        // Erweitert durch datei-import-stufe1 T-7 (AK-56, AK-69): Office-Dateien mit der Marke in Zelle, Hyperlink-Ziel
        // und Pfadangabe (absPath, werden ersetzt), in Kopfzeile und Hyperlink einer .docx (werden ersetzt) und in
        // Blattname, definiertem Namen und Kopfzeile der Druckansicht (Rest: Speichern gesperrt, M-14)
        quellen.put("f-" + NAMENS_MARKE + ".xlsx", Minidokument.xlsxMitZielUndPfad("Kontakt " + DATEI_MARKE,
                "mailto:" + DATEI_MARKE, "C:\\Daten\\" + DATEI_MARKE + "\\"));
        quellen.put(DateiProbe.VORSATZ_GESPERRT + NAMENS_MARKE + ".xlsx", Minidokument.xlsxMitNamenImRest(
                DATEI_MARKE, "n." + DATEI_MARKE, "k." + DATEI_MARKE, "Kontakt " + DATEI_MARKE));
        quellen.put("h-" + NAMENS_MARKE + ".docx", Minidokument.docxMitKopfzeileUndLink("Kontakt " + DATEI_MARKE,
                "Seite " + DATEI_MARKE, "mailto:" + DATEI_MARKE));
        // Erweitert durch datei-import-pdf T-6 (AK-30, AK-48, Kap. 11 Nr. 9): PDF-Dateien mit nicht eingebetteter
        // Schrift (sonst legt die Bibliothek einen Schriftenspeicher an), mit Kommentar (Rückfrage, Abbruch) und eine
        // defekte (Fehler); die Marken stehen in Text, Metadaten, Schriftname, Datei- und Ordnernamen
        byte[] pdfMitSchrift = pdfMitNichtEingebetteterSchrift(false);
        quellen.put("p-" + NAMENS_MARKE + ".pdf", pdfMitSchrift);
        quellen.put("k-" + NAMENS_MARKE + ".pdf", pdfMitNichtEingebetteterSchrift(true));
        quellen.put(DateiProbe.VORSATZ_DEFEKT + NAMENS_MARKE + ".pdf",
                java.util.Arrays.copyOf(pdfMitSchrift, pdfMitSchrift.length - 40));
        // Erweitert durch datei-import-screenshots T-12a (N-125, N-126): Bilder; die Texterkennung der Probe ist eine
        // feste Ausgabe (FesteTexterkennung), nicht die echte Erkennung. Die Marke steht in den Metadaten und im
        // erkannten Text, der Dateiname trägt die Namensmarke; ein Bild ist abgeschnitten (M-7, N-100 Nr. 4)
        quellen.put("i-" + NAMENS_MARKE + ".png", BildProbeQuellen.pngMitVerweisen(DATEI_MARKE, BILD_ADRESSE,
                BILD_PFAD));
        quellen.put("j-" + NAMENS_MARKE + ".jpg", BildProbeQuellen.jpegMitVerweisen(DATEI_MARKE, BILD_ADRESSE,
                BILD_PFAD));
        quellen.put(DateiProbe.VORSATZ_DEFEKT + NAMENS_MARKE + ".png", BildProbeQuellen.pngAbgeschnitten());
        return quellen;
    }

    /** Eine zweiseitige Prüf-PDF; die Schrift ist nicht eingebettet und kein Standardname, mit Marken. */
    private static byte[] pdfMitNichtEingebetteterSchrift(boolean mitKommentar) {
        PdfBaukasten k = PdfBaukasten.neu().flate(true).info("/Title (" + DATEI_MARKE + ") /Author (" + NAMENS_MARKE
                + ") /Producer (Pruefstand)");
        String schrift = k.schrift("Arial-" + NAMENS_MARKE);
        PdfBaukasten.Seite eins = k.seite().zeile(50, 800, 12, "Kontakt " + DATEI_MARKE);
        eins.roh(PdfBaukasten.bt(schrift, 12, 50, 780, PdfBaukasten.lit("Server 192.0.2.7 antwortet nicht")));
        k.seite().zeile(50, 800, 12, "Weiter mit Mail " + DATEI_MARKE + " am Mittag");
        if (mitKommentar) {
            k.kommentar(eins, "Hinweis " + DATEI_MARKE, "Autor " + NAMENS_MARKE);
        }
        return k.bytes();
    }

    /** Legt die Quelldateien an und gibt ihren Stand (Name zu Bytes) zurueck. */
    static Map<String, byte[]> quellenAnlegen(Path quellordner) throws IOException {
        Map<String, byte[]> quellen = dateiQuellen();
        for (Map.Entry<String, byte[]> e : quellen.entrySet()) {
            Files.write(quellordner.resolve(e.getKey()), e.getValue());
        }
        return quellen;
    }

    /** Die Namen der erwarteten Zieldateien: Ausgabe und Rueckfassung je Textformat. */
    private static List<String> erwarteteZiele(Map<String, byte[]> quellen) {
        List<String> namen = new ArrayList<>();
        for (String name : quellen.keySet()) {
            if (!DateiProbe.abgelehnt(name) && !name.startsWith(DateiProbe.VORSATZ_GESPERRT)) {
                // Erweitert durch datei-import-pdf T-6: bei einer PDF-Quelle sind beide Ziele Textdateien
                namen.add(DateiProbe.zielName(DateiProbe.VORSATZ_AUSGABE, name));
                namen.add(DateiProbe.zielName(DateiProbe.VORSATZ_RUECK, name));
            }
        }
        namen.sort(String::compareTo);
        return namen;
    }

    /**
     * Der Text einer Datei (mit dem Produkt geladen); bei einem Bild mit derselben festen Ausgabe der Texterkennung
     * wie in der Probe (datei-import-screenshots T-12a), nie mit der echten Erkennung.
     */
    private static String texteDerDatei(Path datei) {
        try {
            de.skillshield.io.Dateiquelle quelle = de.skillshield.io.Dateiquelle.aus(datei.toString());
            if (DateiProbe.istBild(datei.getFileName().toString())) {
                return de.skillshield.io.Dateien.laden(quelle,
                        FesteTexterkennung.fest(DateiProbe.bildText(DATEI_MARKE))).text();
            }
            return de.skillshield.io.Dateien.laden(quelle).text();
        } catch (de.skillshield.io.DateiAbgelehnt e) {
            throw new IllegalStateException(e.grund().name());
        }
    }

    private ZweiteJvm.Ergebnis dateiProbeStarten(ZweiteJvm jvm, Path quellordner, Path zielordner) throws Exception {
        String testklassen = System.getProperty("skillshield.testclasses");
        assertTrue(testklassen != null && Files.isDirectory(Path.of(testklassen)), "Testklassen fehlen");
        String klassenpfad = jar() + File.pathSeparator + testklassen + File.pathSeparator
                + ZweiteJvm.klassenpfadDerKlassen(FesteTexterkennung.class);
        return jvm.starte(List.of("-cp", klassenpfad, "de.skillshield.app.DateiProbe", quellordner.toString(),
                zielordner.toString(), DATEI_MARKE));
    }

    private static void pruefeDateiLauf(ZweiteJvm.Ergebnis ergebnis, Path quellordner, Path zielordner,
            Map<String, byte[]> quellen) throws IOException {
        assertEquals(0, ergebnis.code(), ergebnis.fehlerausgabe());
        assertEquals("", ergebnis.standardausgabe());
        assertEquals("", ergebnis.fehlerausgabe());
        assertFalse(ergebnis.standardausgabe().contains(DATEI_MARKE));
        assertFalse(ergebnis.fehlerausgabe().contains(DATEI_MARKE));
        for (Map.Entry<String, byte[]> e : quellen.entrySet()) {
            assertTrue(java.util.Arrays.equals(e.getValue(), Files.readAllBytes(quellordner.resolve(e.getKey()))),
                    "die Quelle bleibt byte-gleich: " + e.getKey().replace(NAMENS_MARKE, "x"));
        }
        assertEquals(quellen.keySet().stream().sorted().toList(), leer(quellordner),
                "im Quellordner entsteht nichts");
        assertEquals(erwarteteZiele(quellen), leer(zielordner),
                "im Zielordner entstehen nur die Zieldateien, keine Zwischendatei");
        for (String name : quellen.keySet()) {
            if (DateiProbe.abgelehnt(name) || name.startsWith(DateiProbe.VORSATZ_GESPERRT)) {
                continue;
            }
            byte[] ausgabe = Files.readAllBytes(zielordner.resolve(DateiProbe.zielName(DateiProbe.VORSATZ_AUSGABE,
                    name)));
            assertFalse(new String(ausgabe, java.nio.charset.StandardCharsets.ISO_8859_1).contains(DATEI_MARKE),
                    "die Ausgabe enthält die Marke nicht");
            if (name.endsWith(".pdf") || DateiProbe.istBild(name)) {
                // Erweitert durch datei-import-pdf T-6 (AK-38, AK-42) und screenshots T-12a: die Ausgabe ist UTF-8
                // ohne Kennung, die Rückfassung ist byte-gleich zum Text der Datei (bei Bildern der festen Ausgabe)
                byte[] rueck = Files.readAllBytes(zielordner.resolve(DateiProbe.zielName(DateiProbe.VORSATZ_RUECK,
                        name)));
                assertTrue(java.util.Arrays.equals(texteDerDatei(quellordner.resolve(name))
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8), rueck), "Roundtrip der PDF-Datei");
                assertFalse(ausgabe.length >= 3 && ausgabe[0] == (byte) 0xEF && ausgabe[1] == (byte) 0xBB,
                        "UTF-8 ohne Kennung");
                continue;
            }
            if (name.endsWith(".docx") || name.endsWith(".xlsx")) {
                // Erweitert durch datei-import-stufe1 T-7: Office wird neu gepackt; die Teile der Ausgabe tragen die
                // Marke nicht (UTF-8 und UTF-16), die Einheitentexte der Rueckfassung sind die des Originals
                assertFalse(ArchivHilfe.teileEnthalten(ausgabe, DATEI_MARKE)
                        || ArchivHilfe.teileEnthalten(ausgabe, "dateiprobe"),
                        "keine Marke in den Teilen der Ausgabe");
                assertEquals(texteDerDatei(quellordner.resolve(name)),
                        texteDerDatei(zielordner.resolve(DateiProbe.VORSATZ_RUECK + name)), "Roundtrip der Texte");
                continue;
            }
            assertTrue(java.util.Arrays.equals(quellen.get(name),
                    Files.readAllBytes(zielordner.resolve(DateiProbe.VORSATZ_RUECK + name))),
                    "Roundtrip byte-gleich");
        }
    }

    /**
     * Erweitert durch datei-import-pdf T-6 (AK-30): Die zweite JVM läuft mit dem Namenshaken ({@link NetzHaken}, über
     * eine Dienstdatei in einem eigenen Ordner registriert, V-14) und prüft selbst, dass der ganze Ablauf mit
     * PDF-Dateien keine Namensauflösung, keine Verbindung und keinen neuen Kindprozess auslöst (Code 4 sonst); der
     * Haken wird vorher mit einem absichtlichen Versuch geprüft.
     */
    @Test
    void dateiprobeMitPdfDateienHatKeineNamensaufloesungKeineVerbindungUndKeinenKindprozess(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        Path quellordner = Files.createDirectory(wurzel.resolve("quellen-" + NAMENS_MARKE));
        Path zielordner = Files.createDirectory(wurzel.resolve("ziele-" + NAMENS_MARKE));
        Map<String, byte[]> quellen = quellenAnlegen(quellordner);
        Path spi = Files.createDirectories(wurzel.resolve("spi").resolve("META-INF").resolve("services"));
        Files.writeString(spi.resolve("java.net.spi.InetAddressResolverProvider"), "de.skillshield.app.NetzHaken\n",
                java.nio.charset.StandardCharsets.UTF_8);
        String testklassen = System.getProperty("skillshield.testclasses");
        assertTrue(testklassen != null && Files.isDirectory(Path.of(testklassen)), "Testklassen fehlen");
        String klassenpfad = jar() + File.pathSeparator + testklassen + File.pathSeparator
                + ZweiteJvm.klassenpfadDerKlassen(FesteTexterkennung.class) + File.pathSeparator
                + wurzel.resolve("spi");

        ZweiteJvm.Ergebnis ergebnis = jvm.starte(List.of("-cp", klassenpfad, "de.skillshield.app.DateiProbe",
                quellordner.toString(), zielordner.toString(), DATEI_MARKE, "netz"));

        pruefeDateiLauf(ergebnis, quellordner, zielordner, quellen);
        assertEquals(List.of(), jvm.spuren(), "nichts in Arbeits-, Temp- und Heimordner der zweiten JVM");
    }

    @Test
    void dateiprobeMitAllenTextformatenUndFehlernHinterlaesstNurDieZieldateienUndSchweigt(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Path quellordner = Files.createDirectory(wurzel.resolve("quellen-" + NAMENS_MARKE));
        Path zielordner = Files.createDirectory(wurzel.resolve("ziele-" + NAMENS_MARKE));
        Map<String, byte[]> quellen = quellenAnlegen(quellordner);

        ZweiteJvm.Ergebnis ergebnis = dateiProbeStarten(jvm, quellordner, zielordner);

        pruefeDateiLauf(ergebnis, quellordner, zielordner, quellen);
        assertEquals(List.of(), jvm.spuren(), "nichts in Arbeits-, Temp- und Heimordner der zweiten JVM");
    }

    @Test
    void dateiprobeMitQuellUndZielordnerImHeimLaesstSpurenAusserDenZielenAus(@TempDir Path wurzel)
            throws Exception {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Path dokumente = Files.createDirectory(jvm.heim().resolve("Dokumente"));
        Path quellordner = Files.createDirectory(dokumente.resolve("quellen-" + NAMENS_MARKE));
        Path zielordner = Files.createDirectory(dokumente.resolve("ziele-" + NAMENS_MARKE));
        Map<String, byte[]> quellen = quellenAnlegen(quellordner);

        ZweiteJvm.Ergebnis ergebnis = dateiProbeStarten(jvm, quellordner, zielordner);

        pruefeDateiLauf(ergebnis, quellordner, zielordner, quellen);
        List<Path> erlaubt = new ArrayList<>(List.of(dokumente, quellordner, zielordner));
        quellen.keySet().forEach(n -> erlaubt.add(quellordner.resolve(n)));
        erwarteteZiele(quellen).forEach(n -> erlaubt.add(zielordner.resolve(n)));
        assertEquals(List.of(), jvm.spurenAusser(erlaubt),
                "ausser den vom Test angelegten Ordnern und den Zieldateien entsteht nichts");
        assertFalse(jvm.spuren().isEmpty(), "ohne die Ausnahmen waeren es die Ordner und Dateien des Tests");
    }

    /**
     * [T] AK-54 und AK-56 mit der echten Erkennung (datei-import-screenshots T-12b, N-136 Nr. 7): Laden, Scan,
     * Speichern als {@code .txt} und Abbruch über die Sitzung; Arbeits-, Temp- und Heimordner bleiben leer. Auf Java-
     * und Modulebene: keine Namensauflösung, keine Verbindung über {@code java.net}, kein neuer Kindprozess (die Probe
     * prüft das hart) und kein neues Modul für Namensauflösung oder Verbindungen gegenüber einem Lauf ohne Bild.
     * <b>Nicht belegt</b>: native Verbindungen von Tesseract; sie misst nur die Prüfung der security mit einem
     * Werkzeug des Betriebssystems.
     */
    @Test
    void echteErkennung_hinterlaesstNichtsUndOeffnetKeineVerbindungOderNetzModule(@TempDir Path wurzel)
            throws Exception {
        BildEchtHilfe.voraussetzung();

        BildEchtHilfe.SitzungsLauf echt = BildEchtHilfe.sitzung(wurzel, "echt", false);
        BildEchtHilfe.SitzungsLauf basis = BildEchtHilfe.sitzung(wurzel, "basis", true);

        assertEquals(0, echt.ergebnis().code(), echt.ergebnis().fehlerausgabe());
        assertEquals(0, basis.ergebnis().code(), basis.ergebnis().fehlerausgabe());
        assertEquals(List.of(), echt.jvm().spuren(), "AK-54: nichts in Arbeits-, Temp- und Heimordner");
        List<String> neu = BildEchtHilfe.neueModule(echt.bericht().get("module"), basis.bericht().get("module"));
        List<String> neuNetz = BildEchtHilfe.netzModule(neu);
        assertEquals(List.of(), neuNetz, "AK-56: kein neues Modul fuer Netz oder Namensaufloesung");
        assertTrue(neu.contains("libtesseract-5.dll"), "der Vergleich sieht die Bibliothek von Tesseract");
        BildItHilfe.bericht("bild-t12b-spuren.txt", List.of(
                "T-12b SpurenfreiheitIT [T]: echte Erkennung ueber die Sitzung, Modulebene",
                "Arbeits-, Temp- und Heimordner nach dem Lauf: leer",
                "neue Module gegenueber dem Lauf ohne Bild: " + neu.size(),
                "davon Netz oder Namensaufloesung: " + neuNetz,
                "Java-Ebene: keine Aufloesung, keine Verbindung, kein Kindprozess (Probe, Code 0)"));
    }

    @Test
    void hilfsklasseSpurenAusserNenntNurPfadeAusserDenGenauErlaubten(@TempDir Path wurzel) throws IOException {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        Path ordner = Files.createDirectory(jvm.heim().resolve("Dokumente"));
        Path datei = Files.writeString(ordner.resolve("erlaubt.txt"), "x");
        Files.writeString(ordner.resolve("fremd.txt"), "x");

        assertEquals(List.of("heim/Dokumente/fremd.txt"), jvm.spurenAusser(List.of(ordner, datei)));
        assertEquals(List.of("heim/Dokumente", "heim/Dokumente/erlaubt.txt", "heim/Dokumente/fremd.txt"),
                jvm.spuren().stream().sorted().toList());
    }

    @Test
    void hilfsklasseLiefertSpurenInAllenDreiVerzeichnissenAuchVerschachtelt(@TempDir Path wurzel)
            throws IOException {
        ZweiteJvm jvm = new ZweiteJvm(wurzel);
        assertEquals(List.of(), jvm.spuren());
        Files.writeString(wurzel.resolve("heim").resolve("x.txt"), "x");
        Files.writeString(wurzel.resolve("arbeit").resolve("hs_err_pid1.log"), "x");
        Files.writeString(Files.createDirectory(wurzel.resolve("temp").resolve("hsperfdata_u")).resolve("1"), "x");

        assertEquals(List.of("arbeit/hs_err_pid1.log", "temp/hsperfdata_u", "temp/hsperfdata_u/1", "heim/x.txt"),
                jvm.spuren());
    }
}
