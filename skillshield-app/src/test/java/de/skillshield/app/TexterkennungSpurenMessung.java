package de.skillshield.app;

import com.sun.jna.Library;
import com.sun.jna.Native;
import de.skillshield.io.bild.MessBild;
import de.skillshield.io.bild.ProzessModule;
import de.skillshield.io.bild.TessCApi;
import de.skillshield.io.bild.TesseractOrt;
import de.skillshield.io.bild.TesseractProbe;
import java.io.IOException;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Programm der zweiten JVM fuer die Spurenmessung der Texterkennung (datei-import-screenshots T-2; V-2 bis V-7, V-9,
 * V-10; AK-33, AK-34, AK-54, AK-55, AK-56). {@link TexterkennungSpurenMessungIT} startet es mit leerem Heim-, Temp-
 * und Arbeitsordner, umgelenkten Umgebungsvariablen {@code LOCALAPPDATA}, {@code APPDATA}, {@code USERPROFILE} und
 * Staendig-Standardstroemen auf Prozessebene in Dateien. Das Programm bricht ohne jeden Zugriff auf JNA ab, wenn die
 * Umlenkung nicht stimmt. Argumente: Modus, Heim, Falle, Temp, Ordner mit {@code jnidispatch.dll}, Ordner der
 * Modelle fuer Fehlerfaelle. Modi: {@code jna-ohne} (JNA ohne Einstellungen, zeigt das Entpacken), {@code jna-mit}
 * (JNA mit festen Einstellungen), {@code jna-kein-ort} (feste Einstellungen, aber ohne native Datei am Ort),
 * {@code lauf} (voller Lauf; Zusatz {@code :debug} lenkt {@code debug_file} um, {@code :still} zusaetzlich die
 * Meldungen von Leptonica), {@code ort} (wie {@code lauf:debug}, aber mit Fallen in Umgebung und Eigenschaften),
 * {@code klein} (Mini-Bilder, Zusatz wie bei {@code lauf}), {@code fehler:<ordnername>} (Modelle aus dem Ordner
 * der Fehlerfaelle). Ausgabe: je Messwert eine Zeile {@code schluessel=wert}, nie ein erkannter Text ausser dem festen
 * synthetischen Probetext. Nur Testcode.
 */
public final class TexterkennungSpurenMessung {

    private static final List<String> NETZ_DLLS = List.of("ws2_32.dll", "wsock32.dll", "mswsock.dll", "winhttp.dll",
            "wininet.dll", "dnsapi.dll", "iphlpapi.dll", "winnsi.dll", "nsi.dll");

    private TexterkennungSpurenMessung() { }

    private static void aus(String schluessel, Object wert) {
        System.out.println(schluessel + "=" + wert);
        System.out.flush();
    }

    /** Leptonica-Funktion zum Abschalten seiner Meldungen. */
    interface Leptonica extends Library {
        int setMsgSeverity(int stufe);
    }

    private static List<String> namen(List<String> pfade) {
        List<String> n = new ArrayList<>();
        for (String p : pfade) {
            n.add(Path.of(p).getFileName().toString().toLowerCase(Locale.ROOT));
        }
        return n;
    }

    private static long eintraege(Path ordner) throws IOException {
        try (Stream<Path> s = Files.walk(ordner)) {
            return s.filter(p -> !p.equals(ordner)).count();
        }
    }

    public static void main(String[] args) throws Exception {
        String[] modus = args[0].split(":", 2);
        Path heim = Path.of(args[1]);
        Path falle = Path.of(args[2]);
        Path temp = Path.of(args[3]);
        Path jnaOrt = Path.of(args[4]);
        Path modellOrt = Path.of(args[5]);
        String lokal = System.getenv("LOCALAPPDATA");
        String roaming = System.getenv("APPDATA");
        String profil = System.getenv("USERPROFILE");
        boolean ok = Path.of(System.getProperty("user.home")).equals(heim)
                && Path.of(System.getProperty("java.io.tmpdir")).equals(temp)
                && lokal != null && Path.of(lokal).startsWith(falle)
                && roaming != null && Path.of(roaming).startsWith(falle)
                && profil != null && Path.of(profil).equals(heim);
        if (!ok) {
            aus("abbruch", "Umlenkung von user.home, java.io.tmpdir, USERPROFILE, LOCALAPPDATA oder APPDATA fehlt");
            System.exit(3);
            return;
        }
        aus("headless", java.awt.GraphicsEnvironment.isHeadless());
        aus("kindprozesse.start", ProcessHandle.current().children().count());
        String zusatz = modus.length > 1 ? modus[1] : "";
        switch (modus[0]) {
            case "jna-ohne" -> jnaOhne();
            case "jna-mit" -> jnaMit(jnaOrt);
            case "jna-kein-ort" -> jnaKeinOrt(jnaOrt);
            case "lauf", "ort" -> lauf(modus[0], zusatz, jnaOrt);
            case "klein" -> klein(zusatz, jnaOrt);
            case "fehler" -> fehler(zusatz, jnaOrt, modellOrt);
            default -> aus("abbruch", "unbekannter Modus");
        }
        aus("temp.eintraege", eintraege(temp));
        aus("heim.eintraege", eintraege(heim));
        aus("kindprozesse.ende", ProcessHandle.current().children().count());
    }

    private static void jnaOhne() {
        try {
            aus("jna.nativeSize", Native.getNativeSize(long.class));
            aus("jna.geladen", "ja");
        } catch (Throwable t) {
            aus("jna.geladen", "Fehler:" + t.getClass().getSimpleName());
        }
        aus("jna.jnidispatchPathGesetzt", System.getProperty("jnidispatch.path") != null);
    }

    private static void jnaMit(Path jnaOrt) {
        TesseractProbe.jnaEinstellen(jnaOrt);
        try {
            aus("jna.nativeSize", Native.getNativeSize(long.class));
            aus("jna.geladen", "ja");
        } catch (Throwable t) {
            aus("jna.geladen", "Fehler:" + t.getClass().getSimpleName());
        }
        String pfad = System.getProperty("jnidispatch.path");
        aus("jna.ausOrt", pfad != null && Path.of(pfad).startsWith(jnaOrt));
    }

    private static void jnaKeinOrt(Path leererOrt) {
        TesseractProbe.jnaEinstellen(leererOrt);
        try {
            Native.getNativeSize(long.class);
            aus("jna.geladen", "ja");
        } catch (Throwable t) {
            aus("jna.geladen", "Fehler:" + t.getClass().getSimpleName());
        }
    }

    private static void netzHaken(AtomicInteger proxy) {
        ProxySelector.setDefault(new ProxySelector() {
            @Override
            public List<java.net.Proxy> select(URI uri) {
                proxy.incrementAndGet();
                return List.of(java.net.Proxy.NO_PROXY);
            }

            @Override
            public void connectFailed(URI uri, SocketAddress sa, IOException ioe) { }
        });
    }

    private static void module(String vorher, List<String> vor, List<String> nach) {
        List<String> neu = new ArrayList<>(nach);
        neu.removeAll(vor);
        List<String> neuNamen = namen(neu);
        List<String> netz = neuNamen.stream().filter(n -> NETZ_DLLS.contains(n) || n.startsWith("libcurl")).toList();
        String tess = TesseractOrt.ORDNER.toString().toLowerCase(Locale.ROOT);
        String windows = "c:\\windows\\";
        String jdk = System.getProperty("java.home").toLowerCase(Locale.ROOT);
        List<String> fremd = neu.stream().filter(p -> !p.toLowerCase(Locale.ROOT).startsWith(tess)
                && !p.toLowerCase(Locale.ROOT).startsWith(windows) && !p.toLowerCase(Locale.ROOT).startsWith(jdk))
                .map(p -> Path.of(p).getFileName().toString()).toList();
        aus(vorher + "module.neu", neuNamen.stream().sorted().toList());
        aus(vorher + "module.neuAnzahl", neu.size());
        aus(vorher + "module.netzNeu", netz);
        aus(vorher + "module.ausTesseractOrdner", neu.stream().filter(p -> p.toLowerCase(Locale.ROOT)
                .startsWith(tess)).count());
        aus(vorher + "module.weder.TesseractOrdner.noch.Windows", fremd);
    }

    private static void lauf(String art, String zusatz, Path jnaOrt) throws Exception {
        TesseractProbe.jnaEinstellen(jnaOrt);
        AtomicInteger proxy = new AtomicInteger();
        netzHaken(proxy);
        aus("netz.dienstDateien", java.util.Collections.list(ClassLoader.getSystemResources(
                "META-INF/services/java.net.spi.InetAddressResolverProvider")).size());
        aus("netz.hakenRegistriert", java.util.ServiceLoader.load(java.net.spi.InetAddressResolverProvider.class,
                ClassLoader.getSystemClassLoader()).stream().anyMatch(p -> p.type() == NetzHaken.class));
        // Selbsttest der Haken: eine absichtliche Namensaufloesung und Verbindung muessen gezaehlt werden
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
        aus("netz.selbsttest.aufloesungen", NetzHaken.AUFLOESUNGEN.get());
        aus("netz.selbsttest.proxyAuswahl", proxy.get());
        int a0 = NetzHaken.AUFLOESUNGEN.get();
        int p0 = proxy.get();
        List<String> vor = ProzessModule.pfade();
        long k0 = ProcessHandle.current().children().count();
        TessCApi api = TesseractProbe.laden(TesseractOrt.bibliothek());
        if (zusatz.contains("still")) {
            Native.load(TesseractOrt.ORDNER.resolve("libleptonica-6.dll").toString(), Leptonica.class)
                    .setMsgSeverity(5);
        }
        aus("version", api.TessVersion());
        System.err.println("--vor-erkennung--");
        TesseractProbe.Ergebnis e = TesseractProbe.erkennen(api, TesseractOrt.tessdata(), "deu+eng",
                MessBild.standard(), zusatz.contains("debug"), 0);
        System.err.println("--nach-erkennung--");
        String t = e.text().replaceAll("\\s+", " ").strip();
        aus("lauf.init", e.initCode());
        aus("lauf.erkennen", e.erkennenCode());
        aus("lauf.textErkannt", t.contains("Server") && t.contains("Zertifikat") && t.contains("gesperrt"));
        aus("lauf.sprachen", e.sprachen());
        TesseractProbe.Ergebnis zweites = TesseractProbe.erkennen(api, TesseractOrt.tessdata(), "deu+eng",
                MessBild.gross(8), zusatz.contains("debug"), 0);
        aus("lauf.zweites.erkennen", zweites.erkennenCode());
        aus("lauf.zweites.woerterTsv", zweites.tsv().lines().count());
        aus("netz.aufloesungen", NetzHaken.AUFLOESUNGEN.get() - a0);
        aus("netz.proxyAuswahl", proxy.get() - p0);
        aus("netz.neueKindprozesse", ProcessHandle.current().children().count() - k0);
        aus("jna.ausOrt", System.getProperty("jnidispatch.path") != null
                && Path.of(System.getProperty("jnidispatch.path")).startsWith(jnaOrt));
        module("", vor, ProzessModule.pfade());
        if (art.equals("ort")) {
            aus("ort.tessdataPrefixGesetzt", System.getenv("TESSDATA_PREFIX") != null);
        }
    }

    private static void klein(String zusatz, Path jnaOrt) {
        TesseractProbe.jnaEinstellen(jnaOrt);
        TessCApi api = TesseractProbe.laden(TesseractOrt.bibliothek());
        if (zusatz.contains("still")) {
            Native.load(TesseractOrt.ORDNER.resolve("libleptonica-6.dll").toString(), Leptonica.class)
                    .setMsgSeverity(5);
        }
        boolean debug = zusatz.contains("debug");
        int[][] masse = {{1, 1}, {3, 3}, {64, 64}};
        for (int[] m : masse) {
            byte[] grau = new byte[m[0] * m[1]];
            java.util.Arrays.fill(grau, (byte) 0xFF);
            System.err.println("--bild-" + m[0] + "x" + m[1] + "--");
            TesseractProbe.Ergebnis e = TesseractProbe.erkennen(api, TesseractOrt.tessdata(), "deu+eng",
                    new MessBild.Bild(grau, m[0], m[1]), debug, 0);
            aus("klein." + m[0] + "x" + m[1] + ".erkennen", e.erkennenCode());
            aus("klein." + m[0] + "x" + m[1] + ".textLaenge", e.text().strip().length());
        }
    }

    private static void fehler(String ordnerName, Path jnaOrt, Path modellOrt) {
        TesseractProbe.jnaEinstellen(jnaOrt);
        TessCApi api = TesseractProbe.laden(TesseractOrt.bibliothek());
        Path modelle = modellOrt.resolve(ordnerName);
        System.err.println("--fehler-" + ordnerName + "--");
        TesseractProbe.Ergebnis e = TesseractProbe.erkennen(api, modelle, "deu+eng", MessBild.standard(), true, 0);
        aus("fehler.init", e.initCode());
        aus("fehler.erkennen", e.erkennenCode());
        aus("fehler.sprachen", e.sprachen());
        aus("fehler.textLaenge", e.text().strip().length());
        aus("fehler.ende", "erreicht");
    }
}
