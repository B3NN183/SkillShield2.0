package de.skillshield.app;

import de.skillshield.io.pdf.PdfBaukasten;
import de.skillshield.io.pdf.PdfBaukasten.Schrift;
import de.skillshield.io.pdf.PdfSchriftMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdfparser.PDFParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Programm der zweiten JVM fuer die Spurenmessung (datei-import-pdf T-1; V-3, V-4, V-5, V-11, V-14, AK-30, AK-48,
 * AK-49).
 * Der Aufrufer ({@link PdfSpurenMessungIT}) startet es mit leerem Heim-, Temp- und Arbeitsordner und mit umgelenkten
 * Umgebungsvariablen {@code LOCALAPPDATA} und {@code APPDATA}; das Programm bricht ohne jeden Zugriff auf PDFBox ab,
 * wenn die Umlenkung nicht stimmt (Schutz des echten Benutzerprofils). Modi: {@code schriften-ohne} (Standardzuordnung
 * der Bibliothek, nur um die Spuren zu zeigen), {@code schriften-mit} (Zuordnung ohne Systemschriften, V-4),
 * {@code protokoll} (Handler am Wurzel-Logger und umgeleitete Standardstroeme, V-3, AK-49), {@code netz}
 * (Zaehlhaken fuer Namensaufloesung, Proxy-Auswahl und Kindprozesse, V-14, AK-30), {@code speicher} (Laden grosser
 * Strome, V-5). Ausgabe: eine Zeile {@code schluessel=wert} je Messwert, nie ein Text aus einer Pruefdatei. Nur
 * Testcode.
 */
public final class PdfSpurenMessung {

    private static final Map<String, String> AUS = new LinkedHashMap<>();

    private PdfSpurenMessung() { }

    private static void ausgabe(String schluessel, Object wert) {
        AUS.put(schluessel, String.valueOf(wert));
    }

    /** Streng laden (kein Reparaturmodus, reine Speicher-Zwischenablage) und den Text lesen. */
    private static String lesen(byte[] bytes) throws IOException {
        try (PDDocument d = new PDFParser(new RandomAccessReadBuffer(bytes), "", null, null,
                IOUtils.createMemoryOnlyStreamCache()).parse(false)) {
            PDFTextStripper s = new PDFTextStripper();
            s.setSortByPosition(true);
            return s.getText(d);
        }
    }

    private static String marke(int nr) {
        return String.format("lecktest-%02d@example.org", nr);
    }

    /** Die Pruefdateien der Messung; alle aus Bytes ohne PDFBox gebaut. */
    private static Map<String, byte[]> dateien(String externeDatei) {
        Map<String, byte[]> m = new LinkedHashMap<>();
        PdfBaukasten e = PdfBaukasten.neu();
        e.seite().zeile(50, 700, 12, "Marke " + marke(1)).zeile(50, 680, 12, "Umlaute äöü",
                Schrift.HELVETICA).zeile(50, 660, 12, "Sonder €   ﬁ", Schrift.TYPE0);
        m.put("einfach", e.bytes());
        PdfBaukasten x = PdfBaukasten.neu().flate(true).xrefStrom(true);
        x.seite().zeile(50, 700, 12, "Marke " + marke(2));
        m.put("xrefstrom", x.bytes());
        PdfBaukasten d = PdfBaukasten.neu();
        int diff = d.objekt("<< /Type /Font /Subtype /Type1 /BaseFont /MarkeSchriftname /Encoding << /Type /Encoding "
                + "/Differences [65 /xyzzy] >> >>");
        d.schriftZusatz("/F3 " + diff + " 0 R");
        d.seite().roh(PdfBaukasten.bt("F3", 12, 50, 600, "(ABC)")).zeile(50, 700, 12, "Marke " + marke(3));
        m.put("differences", d.bytes());
        PdfBaukasten a = PdfBaukasten.neu();
        int uri = a.objekt("<< /Type /Annot /Subtype /Link /Rect [0 0 10 10] /A << /S /URI "
                + "/URI (http://beispiel.invalid/pfad) >> >>");
        int launch = a.objekt("<< /Type /Annot /Subtype /Link /Rect [0 0 10 10] /A << /S /Launch "
                + "/F (cmd.exe) >> >>");
        int remote = a.objekt("<< /Type /Annot /Subtype /Link /Rect [0 0 10 10] /A << /S /GoToR "
                + "/F (andere.pdf) /D [0 /Fit] >> >>");
        a.katalogZusatz("/OpenAction << /S /JavaScript /JS (app.launchURL\\('http://beispiel.invalid/'\\)) >>");
        a.seite().seitenZusatz("/Annots [" + uri + " 0 R " + launch + " 0 R " + remote + " 0 R] /AA << /O << /S "
                + "/JavaScript /JS (this.print\\(\\)) >> >>").zeile(50, 700, 12, "Marke " + marke(4));
        m.put("aktionen", a.bytes());
        PdfBaukasten s = PdfBaukasten.neu();
        byte[] leer = "".getBytes(StandardCharsets.ISO_8859_1);
        int ext = s.stromRoh("<< /Type /XObject /Subtype /Form /BBox [0 0 600 800] /F (" + externeDatei.replace("\\",
                "\\\\") + ") /Length 0 >>", leer);
        s.seite().ressourcen("/XObject << /Fm1 " + ext + " 0 R >>").roh("/Fm1 Do").zeile(50, 700, 12, "Marke "
                + marke(5));
        m.put("externer-strom", s.bytes());
        PdfBaukasten j = PdfBaukasten.neu();
        int icc = j.strom("/N 3 /Alternate /DeviceRGB", "kein ICC".getBytes(StandardCharsets.ISO_8859_1), false);
        int jpx = j.strom("/Type /XObject /Subtype /Image /Width 10 /Height 10 /ColorSpace /DeviceGray "
                + "/BitsPerComponent 8 /Filter /JPXDecode", "kein JPX".getBytes(StandardCharsets.ISO_8859_1), false);
        j.seite().ressourcen("/XObject << /Im1 " + jpx + " 0 R >> /ColorSpace << /Cs1 [/ICCBased " + icc + " 0 R] >>")
                .roh("/Cs1 cs 0.5 0.5 0.5 sc " + PdfBaukasten.cm(100, 100, 10, 10) + " /Im1 Do Q")
                .zeile(50, 700, 12, "Marke " + marke(6));
        m.put("bild-und-profil", j.bytes());
        String kaputt = new String(e.bytes(), StandardCharsets.ISO_8859_1);
        int p = kaputt.lastIndexOf("startxref");
        m.put("kaputt", (kaputt.substring(0, p) + "startxref\n7\n%%EOF\n").getBytes(StandardCharsets.ISO_8859_1));
        return m;
    }

    private static int lauf(Map<String, byte[]> dateien, String praefix) {
        int fehler = 0;
        for (Map.Entry<String, byte[]> en : dateien.entrySet()) {
            String ergebnis;
            try {
                String t = lesen(en.getValue());
                ergebnis = "gelesen" + (t.contains("lecktest-") ? ",Marke" : ",ohne Marke")
                        + (t.contains("MARKE-AUS-EXTERNER") ? ",EXTERNE MARKE GELESEN" : "");
            } catch (IOException | RuntimeException x) {
                ergebnis = "Fehler:" + x.getClass().getSimpleName();
                fehler++;
            }
            ausgabe(praefix + en.getKey(), ergebnis);
        }
        return fehler;
    }

    public static void main(String[] args) throws Exception {
        String modus = args[0];
        Path heim = Path.of(args[1]);
        Path falle = Path.of(args[2]);
        String lokal = System.getenv("LOCALAPPDATA");
        Path temp = Path.of(args[3]);
        String roaming = System.getenv("APPDATA");
        String profil = System.getenv("USERPROFILE");
        boolean ok = Path.of(System.getProperty("user.home")).equals(heim)
                && Path.of(System.getProperty("java.io.tmpdir")).equals(temp)
                && lokal != null && Path.of(lokal).startsWith(falle)
                && roaming != null && Path.of(roaming).startsWith(falle)
                && profil != null && Path.of(profil).equals(heim)
                && System.getProperty("pdfbox.fontcache") == null;
        if (!ok) {
            System.out.println("abbruch=Umlenkung von user.home, java.io.tmpdir, USERPROFILE, LOCALAPPDATA oder "
                    + "APPDATA fehlt oder pdfbox.fontcache ist gesetzt");
            System.exit(3);
            return;
        }
        ausgabe("headless", java.awt.GraphicsEnvironment.isHeadless());
        ausgabe("kindprozesse.start", ProcessHandle.current().children().count());
        String extern = Files.createTempFile(Path.of(System.getProperty("java.io.tmpdir")), "extern", ".txt")
                .toString();
        Files.writeString(Path.of(extern), "MARKE-AUS-EXTERNER-DATEI", StandardCharsets.UTF_8);
        Map<String, byte[]> dateien = dateien(extern);
        switch (modus) {
            case "schriften-ohne" -> lauf(dateien, "datei.");
            case "schriften-mit" -> {
                PdfSchriftMapper.installieren();
                lauf(dateien, "datei.");
            }
            case "protokoll" -> protokoll(dateien);
            case "netz" -> netz(dateien);
            case "speicher" -> speicher();
            default -> ausgabe("abbruch", "unbekannter Modus");
        }
        Files.deleteIfExists(Path.of(extern));
        ausgabe("kindprozesse.ende", ProcessHandle.current().children().count());
        AUS.forEach((k, v) -> System.out.println(k + "=" + v));
    }

    private static void protokoll(Map<String, byte[]> dateien) {
        PdfSchriftMapper.schriftenOhneSystem();
        List<String> aufzeichnung = new ArrayList<>();
        Handler h = new Handler() {
            @Override
            public void publish(LogRecord r) {
                aufzeichnung.add(r.getLevel().getName());
            }

            @Override
            public void flush() { }

            @Override
            public void close() { }
        };
        h.setLevel(Level.ALL);
        Logger wurzel = Logger.getLogger("");
        wurzel.addHandler(h);
        ByteArrayOutputStream ausStrom = new ByteArrayOutputStream();
        ByteArrayOutputStream fehlerStrom = new ByteArrayOutputStream();
        PrintStream altAus = System.out;
        PrintStream altFehler = System.err;
        System.setOut(new PrintStream(ausStrom, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(fehlerStrom, true, StandardCharsets.UTF_8));
        try {
            lauf(dateien, "vor.");
            int vorher = aufzeichnung.size();
            long fehlerVorher = fehlerStrom.size();
            PdfSchriftMapper.protokollAus();
            aufzeichnung.clear();
            long fehlerBytes0 = fehlerStrom.size();
            long ausBytes0 = ausStrom.size();
            altFehler.println("--nach--");
            altFehler.flush();
            lauf(dateien, "nach.");
            altAus.flush();
            ausgabe("protokoll.vorher.handlerEintraege", vorher);
            ausgabe("protokoll.vorher.stderrBytes", fehlerVorher);
            ausgabe("protokoll.nach.handlerEintraege", aufzeichnung.size());
            ausgabe("protokoll.nach.stderrBytes", fehlerStrom.size() - fehlerBytes0);
            ausgabe("protokoll.nach.stdoutBytes", ausStrom.size() - ausBytes0);
        } finally {
            System.setOut(altAus);
            System.setErr(altFehler);
            wurzel.removeHandler(h);
        }
    }

    private static void netz(Map<String, byte[]> dateien) throws Exception {
        PdfSchriftMapper.installieren();
        AtomicInteger proxy = new AtomicInteger();
        ProxySelector.setDefault(new ProxySelector() {
            @Override
            public List<java.net.Proxy> select(URI uri) {
                proxy.incrementAndGet();
                return List.of(java.net.Proxy.NO_PROXY);
            }

            @Override
            public void connectFailed(URI uri, SocketAddress sa, IOException ioe) { }
        });
        // Der Namenshaken muss registriert sein, sonst wuerde der Selbsttest eine echte DNS-Anfrage stellen
        boolean haken = java.util.ServiceLoader.load(java.net.spi.InetAddressResolverProvider.class,
                ClassLoader.getSystemClassLoader()).stream().anyMatch(p -> p.type() == NetzHaken.class);
        if (!haken) {
            ausgabe("abbruch", "NetzHaken nicht registriert");
            AUS.forEach((k, v) -> System.out.println(k + "=" + v));
            System.exit(4);
            return;
        }
        // Selbsttest der Haken: absichtliche Verbindung und Namensaufloesung muessen gezaehlt werden
        try {
            java.net.InetAddress.getByName("beispiel.invalid");
        } catch (java.net.UnknownHostException e) {
            // erwartet
        }
        try {
            URI.create("http://beispiel.invalid/").toURL().openConnection().connect();
        } catch (IOException e) {
            // erwartet
        }
        ausgabe("netz.selbsttest.aufloesungen", NetzHaken.AUFLOESUNGEN.get());
        ausgabe("netz.selbsttest.proxyAuswahl", proxy.get());
        int a0 = NetzHaken.AUFLOESUNGEN.get();
        int p0 = proxy.get();
        long k0 = ProcessHandle.current().children().count();
        int fehler = lauf(dateien, "datei.");
        ausgabe("netz.pdf.aufloesungen", NetzHaken.AUFLOESUNGEN.get() - a0);
        ausgabe("netz.pdf.proxyAuswahl", proxy.get() - p0);
        ausgabe("netz.pdf.neueKindprozesse", ProcessHandle.current().children().count() - k0);
        ausgabe("netz.pdf.fehler", fehler);
    }

    private static void speicher() throws IOException {
        PdfSchriftMapper.installieren();
        int polster = 48 << 20;
        PdfBaukasten k = PdfBaukasten.neu().flate(true).xrefStrom(true).objstmPolster(polster);
        k.seite().zeile(50, 700, 12, "Marke " + marke(7)).polster(polster);
        byte[] gross = k.bytes();
        ausgabe("speicher.dateiBytes", gross.length);
        ausgabe("speicher.streng", lesen(gross).contains(marke(7)) ? "gelesen" : "kein Text");
        try (PDDocument d = Loader.loadPDF(gross)) {
            PDFTextStripper s = new PDFTextStripper();
            ausgabe("speicher.loaderByteArray", s.getText(d).contains(marke(7)) ? "gelesen" : "kein Text");
        }
    }
}
