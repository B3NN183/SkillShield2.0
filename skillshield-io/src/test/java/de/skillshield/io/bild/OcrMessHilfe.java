package de.skillshield.io.bild;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Graustufen, Vergroesserung und Aufruf von Tesseract nur fuer die Guetemessung von datei-import-screenshots T-5
 * (Plan Kap. 14 T-5, N-22 Nr. 2, N-31 Nr. 2). Der Aufruf geht nur ueber {@link TessCApi} und {@link TesseractProbe}
 * (Weg B, nie Tess4J) und haelt die Reihenfolge aus N-15 Nr. 3 ein: {@code debug_file} vor dem Initialisieren, Init
 * mit genau {@code deu+eng} und Abgleich der geladenen Sprachen, Seitenaufteilung, {@code SetImage}, danach
 * {@code SetSourceResolution}, Frist, {@code Recognize}. Init oder {@code Recognize} ungleich 0 und eine
 * Sprachabweichung sind ein Fehlschlag der Messung ({@link IllegalStateException} ohne Text), nie ein Teiltext. Der
 * Bildpuffer wird vor der Freigabe mit Nullen ueberschrieben. {@code jnidispatch.dll} kommt als byte-gleiche Kopie
 * unter {@code target}; es wird nichts nach {@code C:\Program Files} geschrieben. Nur Testcode; Ausgaben nur Zahlen.
 */
final class OcrMessHilfe {

    /** Ob dunkle Bilder vor der Erkennung invertiert werden. */
    enum Invertieren {
        /** Nie invertieren, auch nicht die Engine ({@code tessedit_do_invert=0}). */
        NIE,
        /** Nach der mittleren Helligkeit des Bildes (unter 128) selbst invertieren, die Engine nicht. */
        HELLIGKEIT,
        /** Nichts selbst tun; die Voreinstellung der Engine ({@code tessedit_do_invert} an). */
        ENGINE
    }

    /**
     * Eine Einstellung der Messung.
     *
     * @param seitenmodus Seitenaufteilung (3 automatisch, 4 eine Spalte, 6 ein Block, 11 verstreut)
     * @param faktor Vergroesserung (1, 2 oder 3)
     * @param invertieren Regel fuer dunkle Bilder
     * @param woerterbuecher ob die Woerterbuecher (System und Haeufige) geladen werden
     * @param engine Engine-Art ({@code oem}: 0 nur klassisch, 1 nur LSTM, 3 Voreinstellung)
     * @param dpi Aufloesungsangabe an Tesseract; 0 heisst: keine Angabe
     */
    record Einstellung(int seitenmodus, int faktor, Invertieren invertieren, boolean woerterbuecher, int engine,
            int dpi) {

        /** Pruefung der Bereiche: nur bekannte Werte (die Eigenschaft der vollen Reihe kommt von aussen). */
        Einstellung {
            if (!List.of(3, 4, 6, 11).contains(seitenmodus) || faktor < 1 || faktor > 3 || invertieren == null
                    || !List.of(0, 1, 3).contains(engine) || dpi != 0 && (dpi < 50 || dpi > 600)) {
                throw new IllegalArgumentException("Einstellung ausserhalb des erlaubten Bereichs");
            }
        }

        /** Der Ausgangspunkt jeder Reihe (die Voreinstellung von Tesseract, wie sie T-2 benutzt hat). */
        static final Einstellung BASIS = new Einstellung(3, 1, Invertieren.ENGINE, true, 3, 150);

        Einstellung mitSeitenmodus(int neu) {
            return new Einstellung(neu, faktor, invertieren, woerterbuecher, engine, dpi);
        }

        Einstellung mitFaktor(int neu) {
            return new Einstellung(seitenmodus, neu, invertieren, woerterbuecher, engine, dpi);
        }

        Einstellung mitInvertieren(Invertieren neu) {
            return new Einstellung(seitenmodus, faktor, neu, woerterbuecher, engine, dpi);
        }

        Einstellung mitWoerterbuechern(boolean neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, neu, engine, dpi);
        }

        Einstellung mitEngine(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, neu, dpi);
        }

        Einstellung mitDpi(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, neu);
        }

        /** Eine feste Kennung aus Zahlen und Namen. */
        String kennung() {
            return "psm" + seitenmodus + "-f" + faktor + "-inv" + invertieren.name().toLowerCase(Locale.ROOT)
                    + "-dawg" + (woerterbuecher ? "an" : "aus") + "-oem" + engine + "-dpi" + dpi;
        }

        /** Aus {@link #kennung()} zurueck (fuer die zweite JVM). */
        static Einstellung aus(String kennung) {
            try {
                String[] t = kennung.split("-");
                if (t.length != 6 || !t[0].startsWith("psm") || !t[1].startsWith("f") || !t[2].startsWith("inv")
                        || !t[3].matches("dawg(an|aus)") || !t[4].startsWith("oem") || !t[5].startsWith("dpi")) {
                    throw new IllegalArgumentException();
                }
                return new Einstellung(Integer.parseInt(t[0].substring(3)), Integer.parseInt(t[1].substring(1)),
                        Invertieren.valueOf(t[2].substring(3).toUpperCase(Locale.ROOT)), t[3].endsWith("an"),
                        Integer.parseInt(t[4].substring(3)), Integer.parseInt(t[5].substring(3)));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Kennung der Einstellung ungueltig oder ausserhalb des erlaubten "
                        + "Bereichs");
            }
        }
    }

    /**
     * Grauwerte eines Bildes (1 Byte je Pixel, Zeilenlaenge gleich Breite).
     *
     * @param pixel die Grauwerte
     * @param breite Breite
     * @param hoehe Hoehe
     */
    record Grau(byte[] pixel, int breite, int hoehe) {
        /** Nur Zahlen. */
        @Override
        public String toString() {
            return "Grau " + breite + "x" + hoehe;
        }
    }

    /**
     * Ergebnis einer Erkennung.
     *
     * @param text der Text (nur im Speicher der Messung, nie in einem Bericht)
     * @param tsv die TSV-Ausgabe (ebenso)
     * @param nanosVorbereitung Zeit fuer Vergroessern und Invertieren
     * @param nanosErkennen Zeit von Create bis Freigabe
     */
    record Erkannt(String text, String tsv, long nanosVorbereitung, long nanosErkennen) {
        /** Nur Laengen und Zeiten. */
        @Override
        public String toString() {
            return "Erkannt text=" + text.length() + " tsv=" + tsv.length() + " ms=" + nanosErkennen / 1_000_000;
        }
    }

    /**
     * Der Ordner der Messung unter {@code target} des Moduls, am Fundort dieser Klasse festgemacht
     * ({@code target/test-classes}). Wird die Messung nicht im Modulordner gestartet (die anderen Testhilfen schreiben
     * relativ zum Arbeitsverzeichnis), bricht schon das Laden dieser Klasse ab, statt ausserhalb zu schreiben.
     */
    static final Path ARBEIT = arbeitsordner();

    private static Path arbeitsordner() {
        try {
            Path klassen = Path.of(OcrMessHilfe.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toAbsolutePath().normalize();
            Path target = klassen.getParent();
            if (!klassen.getFileName().toString().equals("test-classes") || target == null
                    || !target.getFileName().toString().equals("target")
                    || !Path.of("").toAbsolutePath().normalize().equals(target.getParent())) {
                throw new IllegalStateException("Die Messung muss im Modulordner skillshield-io starten");
            }
            return target.resolve("datei-messung").resolve("t5");
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException("Fundort der Testklassen nicht lesbar");
        }
    }

    /** Eintrag der nativen Datei von JNA fuer Windows 64 Bit im JNA-JAR (wie in {@link TesseractOrt}). */
    private static final String JNIDISPATCH_IM_JAR = "com/sun/jna/win32-x86-64/jnidispatch.dll";

    /** Frist je Erkennung (Schutz der Messung, kein Produktwert). */
    static final int FRIST_MS = 300_000;

    /** Obergrenze der Pixel nach der Vergroesserung (Plan D-22, G-118; gleich {@code MAX_PIXEL}). */
    static final long MAX_PIXEL = 25_000_000L;

    private static TessCApi api;

    private OcrMessHilfe() { }

    /** Ob Tesseract mit {@code deu} und {@code eng} am festen Ort liegt (nur Dateiattribute). */
    static boolean vorhanden() {
        return TesseractOrt.vorhanden();
    }

    /** Laedt die Programmbibliothek einmal; JNA zeigt auf die Kopie von {@code jnidispatch.dll} in {@code target}. */
    static synchronized TessCApi api() {
        if (api == null) {
            try {
                TesseractProbe.jnaEinstellen(jnaOrdner());
            } catch (IOException e) {
                throw new UncheckedIOException("jnidispatch.dll konnte nicht kopiert werden", e);
            } catch (java.net.URISyntaxException e) {
                throw new IllegalStateException("Fundort von JNA nicht lesbar");
            }
            api = TesseractProbe.laden(TesseractOrt.bibliothek());
        }
        return api;
    }

    /**
     * Der Ordner mit {@code jnidispatch.dll}: ein fester Ordner, solange die Datei dort byte-gleich mit der im JNA-JAR
     * liegt (sie wird nie ueberschrieben, eine geladene DLL liesse sich nicht ueberschreiben). Fehlt sie, wird sie
     * unter einem eigenen Namen geschrieben und atomar an ihren Platz bewegt (eine zweite JVM sieht nie eine halbe
     * Datei). Weicht sie ab oder gelingt das nicht, bekommt dieser Prozess einen eigenen Ordner.
     */
    private static Path jnaOrdner() throws IOException, java.net.URISyntaxException {
        byte[] soll;
        try (java.util.jar.JarFile jar = new java.util.jar.JarFile(TesseractOrt.jnaJar().toFile())) {
            java.util.zip.ZipEntry eintrag = jar.getEntry(JNIDISPATCH_IM_JAR);
            if (eintrag == null) {
                throw new IOException("jnidispatch.dll fehlt im JNA-JAR");
            }
            try (java.io.InputStream in = jar.getInputStream(eintrag)) {
                soll = in.readAllBytes();
            }
        }
        Path fest = ARBEIT.resolve("jna-ort");
        Path dll = fest.resolve("jnidispatch.dll");
        if (!Files.exists(dll)) {
            Files.createDirectories(fest);
            Path vorlaeufig = fest.resolve("jnidispatch-" + ProcessHandle.current().pid() + ".tmp");
            Files.write(vorlaeufig, soll);
            try {
                Files.move(vorlaeufig, dll, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                // eine andere JVM war schneller; ob ihre Datei stimmt, entscheidet der Vergleich unten
                Files.deleteIfExists(vorlaeufig);
            }
        }
        if (Files.isRegularFile(dll) && java.util.Arrays.equals(Files.readAllBytes(dll), soll)) {
            return fest;
        }
        return TesseractOrt.jnidispatchKopie(ARBEIT.resolve("jna-ort-" + ProcessHandle.current().pid()));
    }

    // ------------------------------------------------------------------------------------------------ Grauwerte

    /** Grauwerte aus den Bytes einer PNG- oder JPEG-Datei (Leser des JDK, Formel wie D-22). */
    static Grau ausBytes(byte[] bytes) {
        boolean png = bytes.length > 1 && (bytes[0] & 0xFF) == 0x89;
        BufferedImage[] bild = new BufferedImage[1];
        JdkLeser.Ergebnis e = JdkLeser.lese(bytes, png, bild);
        if (e.art() != JdkLeser.Art.GELESEN) {
            throw new IllegalStateException("Pruefbild nicht lesbar: " + e.art());
        }
        return new Grau(JdkLeser.grau(bild[0]), bild[0].getWidth(), bild[0].getHeight());
    }

    /** Mittlere Helligkeit 0 bis 255. */
    static double mittelwert(Grau g) {
        long summe = 0;
        for (byte b : g.pixel()) {
            summe += b & 0xFF;
        }
        return (double) summe / g.pixel().length;
    }

    /** Ob die mittlere Helligkeit unter 128 liegt. */
    static boolean dunkel(Grau g) {
        return mittelwert(g) < 128;
    }

    /** Grauwerte ins Gegenteil ({@code 255 - v}). */
    static Grau invertiert(Grau g) {
        byte[] neu = new byte[g.pixel().length];
        for (int i = 0; i < neu.length; i++) {
            neu[i] = (byte) (255 - (g.pixel()[i] & 0xFF));
        }
        return new Grau(neu, g.breite(), g.hoehe());
    }

    /**
     * Der Faktor, der wirklich gilt (Plan D-22): der gewuenschte, solange Breite mal Hoehe mal Faktor zum Quadrat
     * hoechstens {@link #MAX_PIXEL} ergibt, sonst der groesste passende Faktor, mindestens 1.
     */
    static int wirksamerFaktor(Grau g, int gewuenscht) {
        int f = gewuenscht;
        while (f > 1 && (long) g.breite() * g.hoehe() * f * f > MAX_PIXEL) {
            f--;
        }
        return f;
    }

    /**
     * Vergroesserung um den ganzen Faktor {@code f} mit bilinearer Interpolation in Ganzzahlen (8 Bit Nachkomma,
     * Pixelmitte), wiederholbar.
     */
    static Grau vergroessert(Grau g, int f) {
        if (f == 1) {
            return g;
        }
        int b = g.breite();
        int h = g.hoehe();
        int nb = Math.multiplyExact(b, f);
        int nh = Math.multiplyExact(h, f);
        byte[] aus = new byte[Math.multiplyExact(nb, nh)];
        int[] x0 = new int[nb];
        int[] x1 = new int[nb];
        int[] fx = new int[nb];
        for (int x = 0; x < nb; x++) {
            int s = (int) Math.max(0L, Math.min((b - 1) * 256L, ((2L * x + 1) * 256) / (2L * f) - 128));
            x0[x] = s >> 8;
            x1[x] = Math.min(b - 1, x0[x] + 1);
            fx[x] = s & 255;
        }
        byte[] p = g.pixel();
        for (int y = 0; y < nh; y++) {
            int s = (int) Math.max(0L, Math.min((h - 1) * 256L, ((2L * y + 1) * 256) / (2L * f) - 128));
            int y0 = s >> 8;
            int y1 = Math.min(h - 1, y0 + 1);
            int fy = s & 255;
            for (int x = 0; x < nb; x++) {
                int a = p[y0 * b + x0[x]] & 0xFF;
                int c = p[y0 * b + x1[x]] & 0xFF;
                int d = p[y1 * b + x0[x]] & 0xFF;
                int e = p[y1 * b + x1[x]] & 0xFF;
                int oben = a * (256 - fx[x]) + c * fx[x];
                int unten = d * (256 - fx[x]) + e * fx[x];
                aus[y * nb + x] = (byte) ((oben * (256 - fy) + unten * fy + 32768) >> 16);
            }
        }
        return new Grau(aus, nb, nh);
    }

    // --------------------------------------------------------------------------------------------- Erkennung

    private static Pointer zeichenfolge(String s, List<Memory> halter) {
        byte[] z = TesseractProbe.z(s);
        Memory m = new Memory(z.length);
        m.write(0, z, 0, z.length);
        halter.add(m);
        return m;
    }

    private static String text(TessCApi a, Pointer p) {
        if (p == null) {
            return "";
        }
        try {
            return p.getString(0, "UTF-8");
        } finally {
            a.TessDeleteText(p);
        }
    }

    /** Die Variablen, die nur beim Initialisieren wirken. */
    private static List<String[]> initVariablen(Einstellung e) {
        List<String[]> v = new ArrayList<>();
        if (!e.woerterbuecher()) {
            v.add(new String[] {"load_system_dawg", "0"});
            v.add(new String[] {"load_freq_dawg", "0"});
        }
        if (e.invertieren() != Invertieren.ENGINE) {
            v.add(new String[] {"tessedit_do_invert", "0"});
        }
        return v;
    }

    /** {@code debug_file}, Init mit den Variablen der Einstellung, Abgleich der Sprachen (N-15 Nr. 3 und 4). */
    private static void initialisiere(TessCApi a, Pointer h, Einstellung e, List<Memory> halter) {
        a.TessBaseAPISetVariable(h, TesseractProbe.z("debug_file"), TesseractProbe.z("NUL"));
        List<String[]> vars = initVariablen(e);
        Memory namen = null;
        Memory werte = null;
        if (!vars.isEmpty()) {
            namen = new Memory(8L * vars.size());
            werte = new Memory(8L * vars.size());
            for (int i = 0; i < vars.size(); i++) {
                namen.setPointer(8L * i, zeichenfolge(vars.get(i)[0], halter));
                werte.setPointer(8L * i, zeichenfolge(vars.get(i)[1], halter));
            }
            halter.add(namen);
            halter.add(werte);
        }
        int init = a.TessBaseAPIInit4(h, TesseractProbe.z(TesseractOrt.tessdata().toAbsolutePath().toString()),
                TesseractProbe.z("deu+eng"), e.engine(), null, 0, namen, werte, vars.size(), 0);
        if (init != 0) {
            throw new IllegalStateException("Init ungleich 0");
        }
        List<String> sprachen = TesseractProbe.geladeneSprachen(a, h);
        if (sprachen.size() != 2 || !sprachen.containsAll(List.of("deu", "eng"))) {
            throw new IllegalStateException("Sprachen weichen ab: " + sprachen.size());
        }
    }

    /**
     * Liest nach dem Initialisieren mit der Einstellung eine Wahrheitseinstellung der Engine zurueck (Kontrolle, dass
     * eine Einstellung wirklich ankommt).
     *
     * @return 1 oder 0, oder -1, wenn es die Einstellung nicht gibt
     */
    static int boolVariable(Einstellung e, String name) {
        TessCApi a = api();
        Pointer h = a.TessBaseAPICreate();
        List<Memory> halter = new ArrayList<>();
        try (Memory wert = new Memory(4)) {
            initialisiere(a, h, e, halter);
            wert.setInt(0, -7);
            if (a.TessBaseAPIGetBoolVariable(h, TesseractProbe.z(name), wert) == 0) {
                return -1;
            }
            return wert.getInt(0) != 0 ? 1 : 0;
        } finally {
            a.TessBaseAPIEnd(h);
            a.TessBaseAPIDelete(h);
            halter.forEach(Memory::close);
        }
    }

    /**
     * Erkennt ein Graubild mit der Einstellung; eine neue Instanz je Bild (Plan A-8).
     *
     * @throws IllegalStateException bei Init, Sprachabweichung oder {@code Recognize} ungleich 0 (kein Teiltext)
     */
    static Erkannt erkenne(Einstellung e, Grau grau) {
        return erkenne(e, grau, FRIST_MS);
    }

    /** Wie {@link #erkenne(Einstellung, Grau)} mit einer Frist in Millisekunden (Messung der Fristregel). */
    static Erkannt erkenne(Einstellung e, Grau grau, int fristMs) {
        TessCApi a = api();
        long t0 = System.nanoTime();
        Grau v = vergroessert(grau, wirksamerFaktor(grau, e.faktor()));
        if (e.invertieren() == Invertieren.HELLIGKEIT && dunkel(grau)) {
            v = invertiert(v);
        }
        long t1 = System.nanoTime();
        Pointer h = a.TessBaseAPICreate();
        Pointer monitor = null;
        Memory daten = null;
        List<Memory> halter = new ArrayList<>();
        try {
            initialisiere(a, h, e, halter);
            a.TessBaseAPISetPageSegMode(h, e.seitenmodus());
            daten = new Memory(v.pixel().length);
            daten.write(0, v.pixel(), 0, v.pixel().length);
            a.TessBaseAPISetImage(h, daten, v.breite(), v.hoehe(), 1, v.breite());
            if (e.dpi() > 0) {
                a.TessBaseAPISetSourceResolution(h, e.dpi());
            }
            monitor = a.TessMonitorCreate();
            a.TessMonitorSetDeadlineMSecs(monitor, fristMs);
            int rc = a.TessBaseAPIRecognize(h, monitor);
            if (rc != 0) {
                throw new IllegalStateException("Recognize ungleich 0");
            }
            String t = text(a, a.TessBaseAPIGetUTF8Text(h));
            String tsv = text(a, a.TessBaseAPIGetTsvText(h, 0));
            return new Erkannt(t, tsv, t1 - t0, System.nanoTime() - t1);
        } finally {
            if (monitor != null) {
                a.TessMonitorDelete(monitor);
            }
            a.TessBaseAPIEnd(h);
            a.TessBaseAPIDelete(h);
            if (daten != null) {
                daten.clear();
                daten.close();
            }
            for (Memory m : halter) {
                m.close();
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ Speicher

    /** Die benutzten Funktionen von kernel32. */
    interface Kernel32 extends Library {
        Pointer GetCurrentProcess();

        int K32GetProcessMemoryInfo(Pointer prozess, Pointer zaehler, int groesse);
    }

    /**
     * Spitzenwerte des Prozesses seit seinem Start in Bytes: {@code {PeakWorkingSetSize, PeakPagefileUsage}} (die
     * zweite Zahl ist der hoechste zugesagte Speicher). Leer, wenn Windows nichts liefert.
     */
    static long[] prozessSpitzen() {
        Kernel32 k = Native.load("kernel32", Kernel32.class);
        try (Memory m = new Memory(80)) {
            m.clear();
            m.setInt(0, 72);
            if (k.K32GetProcessMemoryInfo(k.GetCurrentProcess(), m, 72) == 0) {
                return new long[0];
            }
            return new long[] {m.getLong(8), m.getLong(64)};
        }
    }

    /** Hoechster belegter Java-Heap des Prozesses in Bytes (Summe der Spitzen der Heap-Bereiche). */
    static long heapSpitze() {
        long summe = 0;
        for (MemoryPoolMXBean p : ManagementFactory.getMemoryPoolMXBeans()) {
            if (p.getType() == MemoryType.HEAP && p.getPeakUsage() != null) {
                summe += p.getPeakUsage().getUsed();
            }
        }
        return summe;
    }

    /** Liest eine Datei (fuer die Messung; ein Fehler ist ein Fehlschlag der Messung). */
    static byte[] lies(Path datei) {
        try {
            return Files.readAllBytes(datei);
        } catch (IOException e) {
            throw new UncheckedIOException("Messdatei nicht lesbar", e);
        }
    }

    /** Pruefsumme eines Textes (statt des Textes im Bericht). */
    static String abdruck(String text) {
        return de.skillshield.io.DateiTestHilfe.sha256(text).substring(0, 16);
    }
}
