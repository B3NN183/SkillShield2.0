package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.office.Grenzfaelle;
import de.skillshield.io.office.OoxmlBaukasten;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Vorab-Messungen von datei-import-stufe1 T-1 (Plan Kap. 4 OF-4, OF-5, OF-10 und Kap. 11 T-1): Die Tests messen vor
 * jedem Produktcode, was der Plan nur vermutet. Sie halten Zahlen in {@code target/datei-messung} fest und pruefen
 * nur Folgerichtiges (die Messung ist nicht leer, die Eingabe ist wie beschrieben); ein Messwert ist nie ein
 * Pruefkriterium dieses Tests. Die Entscheidung "anhalten" trifft der Bericht (V-2 ueber 4). Alle Daten sind
 * erfunden; Meldungen nennen nur Kennungen und Zahlen.
 *
 * <p>V-2 (OF-5): Mehraufwand des Einzelscans. Gemessen wird nur der Scan: 50.000 kurze Einheiten (Zellen) und 10.000
 * Absaetze je Einheit einzeln gegen derselbe Text am Stueck ({@code \n} als Trenner, wie die Sitzung ihn bekommt),
 * ohne Profil und mit Profil B. Eine Einheit ist die kleinste Textmenge, die einzeln geprueft wird (D-4).
 */
class DateiVorabMessungTest {

    private static final int MAX_ZEICHEN = 1_000_000;
    private static final int ZELLEN = 50_000;
    private static final int LAEUFE = 3;

    private static final List<String> KORPORA = List.of("geheimnis/negativkorpus.txt", "server/negativkorpus.txt",
            "profil/negativkorpus.txt", "begriffe/begriffe-negativkorpus.txt", "geheimnis/verbindung-stichprobe.txt",
            "name/negativkorpus.txt", "telefon/negativkorpus.txt", "oracle/negativkorpus.txt");

    /** Kurze Zellwerte, wie sie in Tabellen stehen (erfunden; mit und ohne schuetzenswerten Wert). */
    private static final List<String> ZELLEN_HAND = List.of("Server", "Export", "Version 4.2", "Ticket #48213",
            "CHG0012345", "offen", "erledigt", "Dienst neu gestartet", "Berechtigungsfehler", "Abrechnungsexport",
            "SRV-APP07", "dbsrv-ora01", "192.0.2.47", "svc_abr_export", "ABR_STAGE", "T_EXPORT_QUEUE",
            "KVBSP\\tkrueger", "GG-ABR-Export-Lesen", "Thomas Kr" + (char) 0xFC + "ger",
            DateiTestHilfe.ticketPasswort(), "ja", "nein",
            "Benutzer", "Rolle", "Schema", "Tabelle", "L" + (char) 0xF6 + "sung", "Update", "Doku", "Q3");

    private static List<String> pool(int minLaenge, int maxLaenge) {
        List<String> pool = new ArrayList<>();
        for (String korpus : KORPORA) {
            for (String satz : DateiTestHilfe.saetze(korpus)) {
                String ohneUmbruch = satz.replace('\n', ' ').replace('\t', ' ');
                if (ohneUmbruch.length() >= minLaenge && ohneUmbruch.length() <= maxLaenge) {
                    pool.add(ohneUmbruch);
                }
            }
        }
        return pool;
    }

    /** Zieht Einheiten aus dem Pool, bis die Zahl erreicht oder die Zeichengrenze der Sitzung ausgeschoepft ist. */
    private static List<String> ziehe(List<String> pool, int zahl, long saat) {
        Random zufall = new Random(saat);
        List<String> einheiten = new ArrayList<>();
        int zeichen = 0;
        while (einheiten.size() < zahl) {
            String e = pool.get(zufall.nextInt(pool.size()));
            if (zeichen + e.length() + 1 > MAX_ZEICHEN) {
                break;
            }
            zeichen += e.length() + 1;
            einheiten.add(e);
        }
        return einheiten;
    }

    private static int einzeln(Function<String, List<Finding>> scanner, List<String> einheiten) {
        int funde = 0;
        for (String e : einheiten) {
            funde += scanner.apply(e).size();
        }
        return funde;
    }

    private static long median(long[] werte) {
        long[] kopie = werte.clone();
        Arrays.sort(kopie);
        return kopie[kopie.length / 2];
    }

    /**
     * Misst {@link #LAEUFE} Laeufe nach einem Aufwaermlauf; liefert
     * {@code {einzelnMs, amStueckMs, fundeEinzeln, fundeGanz}}.
     */
    private static long[] miss(Function<String, List<Finding>> scanner, List<String> einheiten) {
        String ganz = String.join("\n", einheiten);
        int fundeEinzeln = einzeln(scanner, einheiten);
        int fundeGanz = scanner.apply(ganz).size();
        long[] einzelnZeit = new long[LAEUFE];
        long[] ganzZeit = new long[LAEUFE];
        for (int i = 0; i < LAEUFE; i++) {
            long t0 = System.nanoTime();
            einzeln(scanner, einheiten);
            long t1 = System.nanoTime();
            scanner.apply(ganz);
            long t2 = System.nanoTime();
            einzelnZeit[i] = (t1 - t0) / 1_000_000;
            ganzZeit[i] = (t2 - t1) / 1_000_000;
        }
        return new long[] {median(einzelnZeit), median(ganzZeit), fundeEinzeln, fundeGanz};
    }

    private static void messeSzenario(String kennung, List<String> einheiten, List<String> ausgabe) {
        long zeichen = einheiten.stream().mapToLong(String::length).sum() + einheiten.size() - 1;
        ausgabe.add("V-2 " + kennung + ": Einheiten=" + einheiten.size() + ", Zeichen=" + zeichen
                + " (Grenze " + MAX_ZEICHEN + ")");
        assertTrue(zeichen <= MAX_ZEICHEN, "Zeichengrenze " + kennung);
        String[] namen = {"ohne Profil", "mit Profil B"};
        List<Function<String, List<Finding>>> scanner = List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        for (int i = 0; i < namen.length; i++) {
            long[] m = miss(scanner.get(i), einheiten);
            double verhaeltnis = (double) m[0] / Math.max(1, m[1]);
            ausgabe.add(String.format(java.util.Locale.ROOT,
                    "V-2 %s, %s: einzeln %d ms, am Stueck %d ms, Verhaeltnis %.2f; Funde einzeln %d, am Stueck %d",
                    kennung, namen[i], m[0], m[1], verhaeltnis, m[2], m[3]));
        }
    }

    @Test
    void v2_einzelscanGegenAmStueck_zellenUndAbsaetze() {
        List<String> ausgabe = new ArrayList<>();
        List<String> kurz = new ArrayList<>(ZELLEN_HAND);
        kurz.addAll(pool(3, 24));
        List<String> zellen = ziehe(kurz, ZELLEN, 20261211L);
        assertEquals(ZELLEN, zellen.size(), "50.000 Zellen passen in die Zeichengrenze");
        messeSzenario("Zellen", zellen, ausgabe);

        List<String> absaetze = ziehe(pool(60, 140), 10_000, 20261212L);
        assertFalse(absaetze.isEmpty(), "Absaetze");
        messeSzenario("Absaetze", absaetze, ausgabe);

        DateiTestHilfe.schreibeMessung("v2-einzelscan.txt", ausgabe);
    }

    // ------------------------------------------------------------------ V-3: StAX

    private static final String EXTERN_INHALT = "extern-inhalt-v3-marke";

    private static String ereignisName(int t) {
        return switch (t) {
            case XMLStreamConstants.START_DOCUMENT -> "START_DOCUMENT";
            case XMLStreamConstants.END_DOCUMENT -> "END_DOCUMENT";
            case XMLStreamConstants.START_ELEMENT -> "START_ELEMENT";
            case XMLStreamConstants.END_ELEMENT -> "END_ELEMENT";
            case XMLStreamConstants.CHARACTERS -> "CHARACTERS";
            case XMLStreamConstants.SPACE -> "SPACE";
            case XMLStreamConstants.COMMENT -> "COMMENT";
            case XMLStreamConstants.DTD -> "DTD";
            case XMLStreamConstants.ENTITY_REFERENCE -> "ENTITY_REFERENCE";
            case XMLStreamConstants.PROCESSING_INSTRUCTION -> "PI";
            case XMLStreamConstants.CDATA -> "CDATA";
            default -> "E" + t;
        };
    }

    /** Die Fabrik des Plans (OF-1 e); {@code unterstuetzt} sammelt, welche Einstellung das JDK annimmt. */
    private static XMLInputFactory fabrik(int[] resolverAufrufe, List<String> unterstuetzt) {
        XMLInputFactory f = XMLInputFactory.newDefaultFactory();
        String[] namen = {XMLInputFactory.SUPPORT_DTD, XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES,
            XMLInputFactory.IS_VALIDATING, XMLInputFactory.IS_COALESCING, XMLInputFactory.IS_NAMESPACE_AWARE,
            XMLConstants.ACCESS_EXTERNAL_DTD};
        Object[] werte = {Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.TRUE, Boolean.TRUE, ""};
        for (int i = 0; i < namen.length; i++) {
            try {
                f.setProperty(namen[i], werte[i]);
                unterstuetzt.add(namen[i].substring(namen[i].lastIndexOf('/') + 1) + "=ok");
            } catch (IllegalArgumentException e) {
                unterstuetzt.add(namen[i].substring(namen[i].lastIndexOf('/') + 1) + "=NICHT UNTERSTUETZT");
            }
        }
        f.setXMLResolver((publicId, systemId, baseUri, ns) -> {
            resolverAufrufe[0]++;
            throw new XMLStreamException("nicht aufloesen");
        });
        return f;
    }

    @Test
    void v3_stax_dtdEntityUndExterneEntitaet(@TempDir Path ordner) throws Exception {
        Path extern = ordner.resolve("extern.txt");
        Files.write(extern, EXTERN_INHALT.getBytes(StandardCharsets.UTF_8));
        String uri = extern.toUri().toString();
        Map<String, String> faelle = new LinkedHashMap<>();
        // Jeder Fall traegt eine eigene Marke (%M%) in Elementnamen, Entitaetsnamen, Text und Kommentar.
        faelle.put("A-normal", "<a%M%><b x=\"1\">text%M%</b></a%M%>");
        faelle.put("B-doctype", "<!DOCTYPE a%M%><a%M%>text%M%</a%M%>");
        faelle.put("C-interne-entitaet", "<!DOCTYPE a%M% [<!ENTITY e%M% \"wert%M%\">]><a%M%>&e%M%;</a%M%>");
        String l1 = "&l0;".repeat(10);
        String l2 = "&l1;".repeat(10);
        faelle.put("D-milliarden-lachen", "<!DOCTYPE a%M% [<!ENTITY l0 \"lol%M%\"><!ENTITY l1 \"" + l1
                + "\"><!ENTITY l2 \"" + l2 + "\">]><a%M%>&l2;</a%M%>");
        faelle.put("E-externe-entitaet", "<!DOCTYPE a%M% [<!ENTITY e%M% SYSTEM \"" + uri
                + "\">]><a%M%>&e%M%;</a%M%>");
        faelle.put("F-externe-dtd", "<!DOCTYPE a%M% SYSTEM \"" + uri + "\"><a%M%>text%M%</a%M%>");
        faelle.put("G-xinclude", "<a%M% xmlns:xi=\"http://www.w3.org/2001/XInclude\"><xi:include href=\"" + uri
                + "\" parse=\"text\"/>text%M%</a%M%>");
        faelle.put("H-undeklarierte-entitaet", "<a%M%>&x%M%;</a%M%>");
        faelle.put("I-unbekannte-kodierung", "<?xml version=\"1.0\" encoding=\"X-GIBTS-NICHT\"?><a%M%/>");
        faelle.put("J-schlecht-geformt", "<a%M%>text%M%</b%M%>");
        faelle.put("K-externe-parameterentitaet", "<!DOCTYPE a%M% [<!ENTITY % p%M% SYSTEM \"" + uri
                + "\"> %p%M%;]><a%M%/>");
        faelle.put("L-tiefe-10000", "<a%M%>".repeat(10_000) + "</a%M%>".repeat(10_000));
        faelle.put("M-ungueltiges-zeichen", "<a%M%>text%M%\u0001</a%M%>");
        faelle.put("N-kommentar-mit-doctype", "<a%M%><!-- <!DOCTYPE x%M%> --></a%M%>");
        List<String> ausgabe = new ArrayList<>();
        boolean sichtbar = false;
        for (Map.Entry<String, String> fall : faelle.entrySet()) {
            String marke = "marke" + fall.getKey().substring(0, 1).toLowerCase(java.util.Locale.ROOT);
            String dokument = fall.getValue().replace("%M%", marke);
            int[] aufrufe = {0};
            List<String> einstellungen = new ArrayList<>();
            XMLInputFactory f = fabrik(aufrufe, einstellungen);
            List<String> ereignisse = new ArrayList<>();
            StringBuilder text = new StringBuilder();
            String fehler = "-";
            String meldungEnthaeltInhalt = "-";
            try {
                XMLStreamReader r = f.createXMLStreamReader(new ByteArrayInputStream(
                        dokument.getBytes(StandardCharsets.UTF_8)));
                while (r.hasNext()) {
                    int t = r.next();
                    String name = ereignisName(t);
                    if (ereignisse.isEmpty() || !ereignisse.get(ereignisse.size() - 1).equals(name)) {
                        ereignisse.add(name);
                    }
                    if (t == XMLStreamConstants.CHARACTERS || t == XMLStreamConstants.ENTITY_REFERENCE
                            || t == XMLStreamConstants.DTD || t == XMLStreamConstants.COMMENT) {
                        text.append(r.getText());
                    }
                }
            } catch (XMLStreamException e) {
                fehler = e.getClass().getSimpleName();
                String m = String.valueOf(e.getMessage());
                meldungEnthaeltInhalt = Boolean.toString(m.contains(marke) || m.contains(EXTERN_INHALT));
                sichtbar |= m.contains(EXTERN_INHALT);
            }
            sichtbar |= text.indexOf(EXTERN_INHALT) >= 0;
            // Befund von V-3, auf dem T-4 aufbaut: Es wird nie etwas aufgeloest. Kippt er, wird der Test rot.
            assertEquals(0, aufrufe[0], "V-3 Resolver-Aufrufe im Fall " + fall.getKey());
            String ereignisKurz = ereignisse.size() > 8 ? ereignisse.size() + " Ereignisarten"
                    : String.join(",", ereignisse);
            ausgabe.add("V-3 " + fall.getKey() + ": Ereignisse " + ereignisKurz + "; Ausnahme " + fehler
                    + "; Meldung enthaelt Dokumentinhalt " + meldungEnthaeltInhalt + "; Resolver-Aufrufe "
                    + aufrufe[0] + "; Text enthaelt Inhalt der externen Datei "
                    + (text.indexOf(EXTERN_INHALT) >= 0));
            if (fall.getKey().startsWith("A-")) {
                ausgabe.add("V-3 Einstellungen: " + String.join(", ", einstellungen));
            }
        }
        DateiTestHilfe.schreibeMessung("v3-stax.txt", ausgabe);
        assertFalse(sichtbar, "der Inhalt der externen Datei ist nie sichtbar (V-3)");
    }

    // ------------------------------------------------------------------ V-6: Links

    private static boolean windows() {
        return System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win");
    }

    private static String artVon(Path p) throws IOException {
        BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        return "isRegularFile=" + a.isRegularFile() + ", isDirectory=" + a.isDirectory() + ", isSymbolicLink="
                + a.isSymbolicLink() + ", isOther=" + a.isOther();
    }

    @Test
    void v6_linksOhneAdministratorrechte(@TempDir Path ordner) throws Exception {
        List<String> ausgabe = new ArrayList<>();
        ausgabe.add("V-6 System: " + System.getProperty("os.name") + ", Benutzer ohne Sonderrechte (Testlauf)");
        Path ziel = ordner.resolve("ziel.txt");
        Files.write(ziel, "x".getBytes(StandardCharsets.UTF_8));
        Path sym = ordner.resolve("sym.txt");
        try {
            Files.createSymbolicLink(sym, ziel);
            ausgabe.add("V-6 symbolischer Link: anlegbar; NOFOLLOW: " + artVon(sym));
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            ausgabe.add("V-6 symbolischer Link: nicht anlegbar (" + e.getClass().getSimpleName() + ")");
        }
        Path hart = ordner.resolve("hart.txt");
        try {
            Files.createLink(hart, ziel);
            ausgabe.add("V-6 harte Verknuepfung: anlegbar; NOFOLLOW: " + artVon(hart) + "; isSameFile="
                    + Files.isSameFile(hart, ziel));
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            ausgabe.add("V-6 harte Verknuepfung: nicht anlegbar (" + e.getClass().getSimpleName() + ")");
        }
        if (windows()) {
            Path echterOrdner = Files.createDirectory(ordner.resolve("echt"));
            Files.write(echterOrdner.resolve("d.txt"), "x".getBytes(StandardCharsets.UTF_8));
            Path junction = ordner.resolve("junction");
            Process p = new ProcessBuilder("cmd.exe", "/c", "mklink", "/J", junction.toString(),
                    echterOrdner.toString()).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            boolean fertig = p.waitFor(30, TimeUnit.SECONDS);
            if (!fertig) {
                p.destroyForcibly();
                p.waitFor(10, TimeUnit.SECONDS);
            }
            if (fertig && p.exitValue() == 0 && Files.exists(junction)) {
                ausgabe.add("V-6 Verbindungspunkt (Junction): anlegbar; NOFOLLOW: " + artVon(junction));
                ausgabe.add("V-6 Datei hinter dem Verbindungspunkt (Ordner im Pfad ist ein Link): "
                        + artVon(junction.resolve("d.txt")));
                Files.delete(junction);
            } else {
                ausgabe.add("V-6 Verbindungspunkt (Junction): nicht anlegbar");
            }
        } else {
            ausgabe.add("V-6 Verbindungspunkt: nur unter Windows, nicht geprueft");
        }
        DateiTestHilfe.schreibeMessung("v6-links.txt", ausgabe);
        assertTrue(ausgabe.size() >= 3);
    }

    // ------------------------------------------------------------------ V-7: Speicher

    private static long benutzt() {
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    private static String mib(long bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f MiB", bytes / 1048576.0);
    }

    @Test
    void v7_speicher_standardHeapGegenGrenzenPlusModell() throws Exception {
        List<String> ausgabe = new ArrayList<>();
        com.sun.management.OperatingSystemMXBean os =
                (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        long ram = os.getTotalMemorySize();
        long max = Runtime.getRuntime().maxMemory();
        ausgabe.add("V-7 Rechner: Arbeitsspeicher " + mib(ram) + ", Standard-Heap der Test-JVM " + mib(max)
                + " (" + Math.round(100.0 * max / ram)
                + " % des Arbeitsspeichers; die JVM nimmt ohne -Xmx ein Viertel)");
        ausgabe.add("V-7 SkillShield.cmd: startet javaw mit -XX:-UsePerfData -XX:+DisableAttachMechanism "
                + "-XX:ErrorFile=NUL -XX:-CreateCoredumpOnCrash, ohne -Xmx und ohne -Xms: Standard-Heap gilt");
        long grundlage = benutzt();
        Grenzfaelle.Fall quelle = null;
        Grenzfaelle.Fall gesamt = null;
        for (Grenzfaelle.Fall f : Grenzfaelle.office()) {
            if (f.id().equals("office-10mib-genau")) {
                quelle = f;
            } else if (f.id().equals("gesamt-32mib-genau")) {
                gesamt = f;
            }
        }
        // Stufe 1: Quellbytes (Office-Grenze 10 MiB)
        byte[] quellBytes = quelle.bytes();
        long s1 = benutzt() - grundlage;
        // Stufe 2: die Teile entpackt (Grenze 32 MiB gesamt)
        Map<String, byte[]> teile = new LinkedHashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(gesamt.bytes()))) {
            for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
                teile.put(e.getName(), z.readAllBytes());
            }
        }
        long s2 = benutzt() - grundlage;
        // Stufe 3: Einheiten (100.000 Zeichenfolgen) und der Text (1.000.000 Zeichen)
        List<String> einheiten = new ArrayList<>();
        for (int i = 0; i < 100_000; i++) {
            einheiten.add("Zelle " + i + " ä");
        }
        String text = String.join("\n", einheiten);
        long s3 = benutzt() - grundlage;
        // Stufe 4: die Ausgabe (neu geschriebene Teile, ebenfalls 32 MiB) und das gepackte Archiv
        Map<String, byte[]> neu = new LinkedHashMap<>();
        teile.forEach((k, v) -> neu.put(k, v.clone()));
        long s4 = benutzt() - grundlage;
        byte[] archiv = OoxmlBaukasten.zip(neu.entrySet().stream()
                .map(e -> new OoxmlBaukasten.Teil(e.getKey(), e.getValue())).toList());
        long s5 = benutzt() - grundlage;
        long spitze = Math.max(Math.max(s1, s2), Math.max(Math.max(s3, s4), s5));
        ausgabe.add("V-7 Modell, belegter Heap ueber dem Ausgangswert (" + mib(grundlage) + "): Quelle 10 MiB "
                + mib(s1) + "; plus entpackte Teile 32 MiB " + mib(s2) + "; plus 100.000 Einheiten und Text "
                + mib(s3) + "; plus Ausgabeteile " + mib(s4) + "; plus gepacktes Archiv " + mib(s5)
                + " (Archiv " + mib(archiv.length) + ", Text " + text.length() + " Zeichen)");
        ausgabe.add("V-7 Spitze des Modells " + mib(spitze) + " (ohne Oberflaeche, Scan und Fundlisten)");
        for (long gb : new long[] {2, 4, 8}) {
            long heap = gb * 1024L * 1048576L / 4;
            ausgabe.add("V-7 Rechner mit " + gb + " GiB: Standard-Heap " + mib(heap) + " -> Spitze des Modells "
                    + Math.round(100.0 * spitze / heap) + " % des Heaps");
        }
        assertTrue(quellBytes.length == 10 * 1048576 && teile.size() > 5 && !text.isEmpty() && archiv.length > 0);
        DateiTestHilfe.schreibeMessung("v7-speicher.txt", ausgabe);
    }

    // ------------------------------------------------------------------ OF-10: Groessen

    private static int maxTiefe(byte[] xml) throws Exception {
        int[] aktuell = {0};
        int[] max = {0};
        SAXParserFactory f = SAXParserFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.newSAXParser().parse(new ByteArrayInputStream(xml), new DefaultHandler() {
            @Override
            public void startElement(String u, String l, String q, org.xml.sax.Attributes a) {
                aktuell[0]++;
                max[0] = Math.max(max[0], aktuell[0]);
            }

            @Override
            public void endElement(String u, String l, String q) {
                aktuell[0]--;
            }
        });
        return max[0];
    }

    private static void messeGroessen(String kennung, byte[] archiv, long einheiten, long zeichen,
            List<String> ausgabe) throws Exception {
        long eintraege = 0;
        long gesamt = 0;
        long groesster = 0;
        int tiefe = 0;
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(archiv))) {
            for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
                byte[] daten = z.readAllBytes();
                eintraege++;
                gesamt += daten.length;
                groesster = Math.max(groesster, daten.length);
                if (e.getName().endsWith(".xml") || e.getName().endsWith(".rels")) {
                    tiefe = Math.max(tiefe, maxTiefe(daten));
                }
            }
        }
        ausgabe.add(String.format(java.util.Locale.ROOT,
                "OF-10 %s: Datei %s von 10 MiB (%.1f %%); Eintraege %d von 300; groesster entpackter Teil %s von"
                        + " 16 MiB; entpackt gesamt %s von 32 MiB; Einheiten %d von 100000; Zeichen %d von 1000000;"
                        + " groesste Tiefe %d von 100",
                kennung, mib(archiv.length), 100.0 * archiv.length / (10 * 1048576), eintraege, mib(groesster),
                mib(gesamt), einheiten, zeichen, tiefe));
        if (zeichen > 1_000_000) {
            ausgabe.add("OF-10 " + kennung + ": die Zeichengrenze von 1.000.000 ist ueberschritten (M-5): "
                    + "Mittel " + zeichen / Math.max(1, einheiten) + " Zeichen je Einheit");
        }
        assertTrue(archiv.length < 10 * 1048576 && eintraege <= 300 && groesster <= 16 * 1048576
                && gesamt <= 32 * 1048576 && einheiten <= 100_000 && tiefe <= 100,
                kennung + ": eine Archivgrenze reicht nicht");
    }

    @Test
    void of10_realistischeDateienGegenAlleGrenzen() throws Exception {
        List<String> ausgabe = new ArrayList<>();
        // Word: 200 Seiten Ticket- und Betriebstext mit Tabellen, Kopf- und Fusszeilen, Fussnoten
        List<String> saetze = pool(40, 110);
        OoxmlBaukasten.Docx d = new OoxmlBaukasten.Docx().kern("title", "Betriebshandbuch")
                .kopfzeile("default", "Betriebshandbuch Abrechnung").kopfzeile("first", "Titelseite")
                .fusszeileMitSeitenzahl("default", "Seite ");
        long einheiten = 2;
        long zeichen = "Betriebshandbuch Abrechnung".length() + "Titelseite".length() + 2;
        for (int seite = 0; seite < 200; seite++) {
            String kopf = "Abschnitt " + (seite + 1);
            d.absatz(kopf);
            einheiten++;
            zeichen += kopf.length() + 1;
            for (int a = 0; a < 40; a++) {
                String s = saetze.get((seite * 40 + a) % saetze.size());
                d.absatzLaeufe(s.substring(0, s.length() / 2), s.substring(s.length() / 2));
                einheiten++;
                zeichen += s.length() + 1;
            }
            String[][] zellen = new String[4][3];
            for (int z = 0; z < 4; z++) {
                for (int sp = 0; sp < 3; sp++) {
                    zellen[z][sp] = "Wert " + seite + "." + z + "." + sp;
                    einheiten++;
                    zeichen += zellen[z][sp].length() + 1;
                }
            }
            d.tabelle(zellen);
            if (seite % 10 == 0) {
                d.fussnote("Siehe Anmerkung", "Anmerkung zu Seite " + seite);
                einheiten += 2;
                zeichen += "Siehe Anmerkung".length() + ("Anmerkung zu Seite " + seite).length() + 2;
            }
        }
        messeGroessen("Word 200 Seiten", d.bytes(), einheiten, zeichen, ausgabe);
        // Excel: 50.000 Textzellen (10.000 Zeilen mal 5 Spalten), jede Zeichenfolge verschieden (ungeuenstigster Fall)
        for (int laenge : new int[] {6, 20}) {
            OoxmlBaukasten.Xlsx x = new OoxmlBaukasten.Xlsx().kern("title", "Auswertung");
            OoxmlBaukasten.Blatt blatt = x.blatt("Tabelle1");
            long xz = 0;
            for (int z = 1; z <= 10_000; z++) {
                for (char sp = 'A'; sp <= 'E'; sp++) {
                    String t = saetze.get((z * 5 + sp) % saetze.size()).substring(0, laenge) + " " + z + sp;
                    blatt.zelleText("" + sp + z, x.gemeinsam(t));
                    x.zaehleVerweis();
                    xz += t.length() + 1;
                }
            }
            messeGroessen("Excel 50000 Textzellen (Text " + laenge + " Zeichen plus Nummer)", x.bytes(), 50_000, xz,
                    ausgabe);
        }
        ausgabe.add("OF-10 Textformate: 1.000.000 Zeichen sind hoechstens 3.000.000 Byte UTF-8; eine Datei an der"
                + " 4-MiB-Grenze besteht die Bytepruefung und scheitert dann an M-5 (Grenzfall text-4mib-genau)");
        DateiTestHilfe.schreibeMessung("of10-groessen.txt", ausgabe);
    }

    // ------------------------------------------------------------------ CRLF gegen LF (Information)

    private static String beschreibeAbgebildet(Finding f, int[] lfPosVonCrlf) {
        return f.type().name() + "[" + lfPosVonCrlf[f.start()] + "," + lfPosVonCrlf[f.end()] + ")" + f.confidence()
                + ":" + f.source();
    }

    @Test
    void crlfGegenLf_informationUeberDieKorpora() throws IOException {
        List<String> ausgabe = new ArrayList<>();
        ausgabe.add("CRLF/LF (nur Information, Eigenschaft des Bestands): je Datei als eine Einheit gescannt; Funde"
                + " mit CRLF auf LF-Positionen zurueckgerechnet und mit den Funden der LF-Fassung verglichen");
        List<String> dateien = new ArrayList<>(DateiStandSiegelTest.KORPORA);
        dateien.add(DateiStandSiegelTest.TICKET);
        Map<String, Function<String, List<Finding>>> fassungen = new LinkedHashMap<>();
        fassungen.put("ohne Profil", DateiTestHilfe.standard());
        fassungen.put("Profil B", DateiTestHilfe.mitProfil("profil/profil-b.txt"));
        int abweichend = 0;
        for (String datei : dateien) {
            String lf = DateiTestHilfe.kernText(datei);
            String crlf = lf.replace("\n", "\r\n");
            int[] abbildung = new int[crlf.length() + 1];
            int lfPos = 0;
            for (int i = 0; i < crlf.length(); i++) {
                abbildung[i] = lfPos;
                if (crlf.charAt(i) != '\r') {
                    lfPos++;
                }
            }
            abbildung[crlf.length()] = lfPos;
            for (Map.Entry<String, Function<String, List<Finding>>> e : fassungen.entrySet()) {
                List<String> a = DateiTestHilfe.beschreibe(e.getValue().apply(lf));
                List<String> b = new ArrayList<>();
                for (Finding f : e.getValue().apply(crlf)) {
                    b.add(beschreibeAbgebildet(f, abbildung));
                }
                boolean gleich = a.equals(b);
                abweichend += gleich ? 0 : 1;
                ausgabe.add("CRLF " + datei + " (" + e.getKey() + "): LF " + a.size() + " Funde, CRLF " + b.size()
                        + " Funde, Listen " + (gleich ? "gleich" : "VERSCHIEDEN"));
            }
        }
        ausgabe.add("CRLF Zusammenfassung: " + abweichend + " von " + dateien.size() * fassungen.size()
                + " Kombinationen mit verschiedenen Funden");
        DateiTestHilfe.schreibeMessung("crlf-gegen-lf.txt", ausgabe);
        assertFalse(dateien.isEmpty());
    }
}
