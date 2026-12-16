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

    /** Eigene Kontraststreckung vor der Vergroesserung (T-5b, E-4). */
    enum Kontrast {
        /** Keine Streckung (bisher). */
        AUS(0),
        /** Linear: kleinster Grauwert auf 0, groesster auf 255. */
        VOLL(1),
        /** Linear: je 1 % der dunkelsten und der hellsten Pixel ausgenommen (Histogramm). */
        PROZENT(2);

        /** Die feste Ziffer in der Kennung ({@code -kon<ziffer>}); unabhaengig von der Reihenfolge der Konstanten. */
        private final int kennziffer;

        Kontrast(int kennziffer) {
            this.kennziffer = kennziffer;
        }

        /** Die Konstante zu einer Ziffer der Kennung; unbekannte Ziffern sind ein {@link IllegalArgumentException}. */
        static Kontrast ausKennziffer(int ziffer) {
            for (Kontrast k : values()) {
                if (k.kennziffer == ziffer) {
                    return k;
                }
            }
            throw new IllegalArgumentException(FEHLER_BEREICH);
        }
    }

    /** Wert von {@code fenster}, {@code kfaktor} und {@code anteil} der {@link Einstellung}: nicht gesetzt. */
    static final int NICHT_GESETZT = -1;

    /** Obergrenze der Kommazahl-Werte der Binarisierung in Hundertsteln (1,00). */
    static final int MAX_HUNDERTSTEL = 100;

    /** Der hoechste Wert von {@code thresholding_method}, den 5.4.0 annimmt (Messung T-5b, Abschnitt 2). */
    static final int MAX_SCHWELLE = 2;

    /** Erlaubte Breiten des weissen Randes in Pixeln (T-5b, E-3). */
    static final List<Integer> RAENDER = List.of(0, 8, 16);

    /** Fester Fehlertext der Bereichspruefung. */
    static final String FEHLER_BEREICH = "Einstellung ausserhalb des erlaubten Bereichs";

    /**
     * Eine Einstellung der Messung.
     *
     * @param seitenmodus Seitenaufteilung (3 automatisch, 4 eine Spalte, 6 ein Block, 11 verstreut)
     * @param faktor Vergroesserung (1, 2 oder 3)
     * @param invertieren Regel fuer dunkle Bilder
     * @param woerterbuecher ob die Woerterbuecher (System und Haeufige) geladen werden
     * @param engine Engine-Art ({@code oem}: 0 nur klassisch, 1 nur LSTM, 3 Voreinstellung)
     * @param dpi Aufloesungsangabe an Tesseract; 0 heisst: keine Angabe
     * @param schwelle {@code thresholding_method}: 0 Voreinstellung (Otsu), 1 lokales Otsu von Leptonica, 2 Sauvola
     * @param fenster {@code thresholding_window_size} in Hundertsteln oder {@link #NICHT_GESETZT}
     * @param kfaktor {@code thresholding_kfactor} in Hundertsteln oder {@link #NICHT_GESETZT}
     * @param anteil {@code thresholding_score_fraction} in Hundertsteln oder {@link #NICHT_GESETZT}
     * @param rand Rand in Pixeln um das Graubild vor der Vergroesserung (0, 8 oder 16)
     * @param randHintergrund {@code false}: der Rand ist weiss (E-3 des Plans); {@code true}: der Rand hat den
     *     haeufigsten Grauwert am aeusseren Bildrand (Zusatzmessung, Abweichung A-T5b-1)
     * @param kontrast eigene Kontraststreckung
     */
    record Einstellung(int seitenmodus, int faktor, Invertieren invertieren, boolean woerterbuecher, int engine,
            int dpi, int schwelle, int fenster, int kfaktor, int anteil, int rand, boolean randHintergrund,
            Kontrast kontrast) {

        /** Pruefung der Bereiche: nur bekannte Werte (die Eigenschaft der vollen Reihe kommt von aussen). */
        Einstellung {
            if (!List.of(3, 4, 6, 11).contains(seitenmodus) || faktor < 1 || faktor > 3 || invertieren == null
                    || !List.of(0, 1, 3).contains(engine) || dpi != 0 && (dpi < 50 || dpi > 600)
                    || schwelle < 0 || schwelle > MAX_SCHWELLE || !hundertstel(fenster, 1)
                    || !hundertstel(kfaktor, 0) || !hundertstel(anteil, 0) || !RAENDER.contains(rand)
                    || randHintergrund && rand == 0 || kontrast == null) {
                throw new IllegalArgumentException(FEHLER_BEREICH);
            }
        }

        /** Wie die Einstellung von T-5: ohne Binarisierungsvariablen, ohne Rand, ohne Kontraststreckung. */
        Einstellung(int seitenmodus, int faktor, Invertieren invertieren, boolean woerterbuecher, int engine,
                int dpi) {
            this(seitenmodus, faktor, invertieren, woerterbuecher, engine, dpi, 0, NICHT_GESETZT, NICHT_GESETZT,
                    NICHT_GESETZT, 0, false, Kontrast.AUS);
        }

        private static boolean hundertstel(int wert, int kleinster) {
            return wert == NICHT_GESETZT || wert >= kleinster && wert <= MAX_HUNDERTSTEL;
        }

        /** Der Ausgangspunkt jeder Reihe (die Voreinstellung von Tesseract, wie sie T-2 benutzt hat). */
        static final Einstellung BASIS = new Einstellung(3, 1, Invertieren.ENGINE, true, 3, 150);

        Einstellung mitSeitenmodus(int neu) {
            return new Einstellung(neu, faktor, invertieren, woerterbuecher, engine, dpi, schwelle, fenster, kfaktor,
                    anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitFaktor(int neu) {
            return new Einstellung(seitenmodus, neu, invertieren, woerterbuecher, engine, dpi, schwelle, fenster,
                    kfaktor, anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitInvertieren(Invertieren neu) {
            return new Einstellung(seitenmodus, faktor, neu, woerterbuecher, engine, dpi, schwelle, fenster, kfaktor,
                    anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitWoerterbuechern(boolean neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, neu, engine, dpi, schwelle, fenster, kfaktor,
                    anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitEngine(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, neu, dpi, schwelle, fenster,
                    kfaktor, anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitDpi(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, neu, schwelle, fenster,
                    kfaktor, anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitSchwelle(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, dpi, neu, fenster,
                    kfaktor, anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitFenster(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, dpi, schwelle, neu,
                    kfaktor, anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitKfaktor(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, dpi, schwelle, fenster,
                    neu, anteil, rand, randHintergrund, kontrast);
        }

        Einstellung mitAnteil(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, dpi, schwelle, fenster,
                    kfaktor, neu, rand, randHintergrund, kontrast);
        }

        Einstellung mitRand(int neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, dpi, schwelle, fenster,
                    kfaktor, anteil, neu, randHintergrund, kontrast);
        }

        Einstellung mitRandHintergrund(boolean neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, dpi, schwelle, fenster,
                    kfaktor, anteil, rand, neu, kontrast);
        }

        Einstellung mitKontrast(Kontrast neu) {
            return new Einstellung(seitenmodus, faktor, invertieren, woerterbuecher, engine, dpi, schwelle, fenster,
                    kfaktor, anteil, rand, randHintergrund, neu);
        }

        /**
         * Eine feste Kennung aus Zahlen und Namen. Die Teile von T-5b stehen nur, wenn sie nicht der Voreinstellung
         * entsprechen und in dieser Reihenfolge: {@code -thr}, {@code -win}, {@code -kf}, {@code -sf}, {@code -rand},
         * {@code -kon}; so bleiben die Kennungen aus T-5 unveraendert.
         */
        String kennung() {
            StringBuilder s = new StringBuilder("psm" + seitenmodus + "-f" + faktor + "-inv"
                    + invertieren.name().toLowerCase(Locale.ROOT) + "-dawg" + (woerterbuecher ? "an" : "aus")
                    + "-oem" + engine + "-dpi" + dpi);
            if (schwelle != 0) {
                s.append("-thr").append(schwelle);
            }
            if (fenster != NICHT_GESETZT) {
                s.append("-win").append(fenster);
            }
            if (kfaktor != NICHT_GESETZT) {
                s.append("-kf").append(kfaktor);
            }
            if (anteil != NICHT_GESETZT) {
                s.append("-sf").append(anteil);
            }
            if (rand != 0) {
                s.append("-rand").append(rand).append(randHintergrund ? "h" : "");
            }
            if (kontrast != Kontrast.AUS) {
                s.append("-kon").append(kontrast.kennziffer);
            }
            return s.toString();
        }

        /** Aus {@link #kennung()} zurueck (fuer die zweite JVM). */
        static Einstellung aus(String kennung) {
            try {
                String[] t = kennung.split("-");
                if (t.length < 6 || !t[0].startsWith("psm") || !t[1].startsWith("f") || !t[2].startsWith("inv")
                        || !t[3].matches("dawg(an|aus)") || !t[4].startsWith("oem") || !t[5].startsWith("dpi")) {
                    throw new IllegalArgumentException();
                }
                int[] w = {0, NICHT_GESETZT, NICHT_GESETZT, NICHT_GESETZT, 0, 0};
                boolean hintergrund = false;
                int naechster = 0;
                for (int i = 6; i < t.length; i++) {
                    int k = naechster;
                    while (k < ZUSATZ_VORSILBEN.length && !t[i].startsWith(ZUSATZ_VORSILBEN[k])) {
                        k++;
                    }
                    if (k == ZUSATZ_VORSILBEN.length) {
                        throw new IllegalArgumentException();
                    }
                    String zahl = t[i].substring(ZUSATZ_VORSILBEN[k].length());
                    if (k == RAND_TEIL && zahl.endsWith("h")) {
                        hintergrund = true;
                        zahl = zahl.substring(0, zahl.length() - 1);
                    }
                    w[k] = Integer.parseInt(zahl);
                    naechster = k + 1;
                }
                Kontrast kontrast = Kontrast.ausKennziffer(w[5]);
                return new Einstellung(Integer.parseInt(t[0].substring(3)), Integer.parseInt(t[1].substring(1)),
                        Invertieren.valueOf(t[2].substring(3).toUpperCase(Locale.ROOT)), t[3].endsWith("an"),
                        Integer.parseInt(t[4].substring(3)), Integer.parseInt(t[5].substring(3)), w[0], w[1], w[2],
                        w[3], w[RAND_TEIL], hintergrund, kontrast);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Kennung der Einstellung ungueltig oder ausserhalb des erlaubten "
                        + "Bereichs");
            }
        }
    }

    /** Die Vorsilben der Teile von T-5b in der Reihenfolge der Kennung (Schwelle, Fenster, k, Anteil, Rand, ...). */
    private static final String[] ZUSATZ_VORSILBEN = {"thr", "win", "kf", "sf", "rand", "kon"};

    /** Stelle des Randes in {@link #ZUSATZ_VORSILBEN}. */
    private static final int RAND_TEIL = 4;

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
     * Eigene Kontraststreckung (T-5b, E-4), ganzzahlig und linear: {@code lo} wird 0, {@code hi} wird 255, dazwischen
     * {@code ((v - lo) * 255 + Spanne / 2) / Spanne}. Bei {@link Kontrast#VOLL} sind {@code lo} und {@code hi} der
     * kleinste und der groesste vorkommende Grauwert, bei {@link Kontrast#PROZENT} der kleinste Wert, ueber dem noch
     * mehr als 1 % der Pixel (ganzzahlig, abgerundet) dunkler liegen, und der groesste, ueber dem noch mehr als 1 %
     * heller liegen. Ist das Bild einfarbig oder die Spanne leer, bleibt es unveraendert.
     */
    static Grau kontrastGestreckt(Grau g, Kontrast k) {
        if (k == Kontrast.AUS) {
            return g;
        }
        long[] histogramm = new long[256];
        for (byte b : g.pixel()) {
            histogramm[b & 0xFF]++;
        }
        long ausnahme = k == Kontrast.PROZENT ? g.pixel().length / 100 : 0;
        int lo = 0;
        long summe = histogramm[0];
        while (lo < 255 && summe <= ausnahme) {
            lo++;
            summe += histogramm[lo];
        }
        int hi = 255;
        summe = histogramm[255];
        while (hi > 0 && summe <= ausnahme) {
            hi--;
            summe += histogramm[hi];
        }
        if (hi <= lo) {
            return g;
        }
        int spanne = hi - lo;
        byte[] tabelle = new byte[256];
        for (int v = 0; v < 256; v++) {
            tabelle[v] = (byte) (v <= lo ? 0 : v >= hi ? 255 : ((v - lo) * 255 + spanne / 2) / spanne);
        }
        byte[] neu = new byte[g.pixel().length];
        for (int i = 0; i < neu.length; i++) {
            neu[i] = tabelle[g.pixel()[i] & 0xFF];
        }
        return new Grau(neu, g.breite(), g.hoehe());
    }

    /**
     * Rand von {@code rand} Pixeln rund um das Bild (T-5b, E-3), weiss (Grauwert 255); mit {@code hintergrund} hat er
     * den haeufigsten Grauwert der aeussersten Pixelreihen des Bildes (bei gleicher Haeufigkeit der kleinere Wert,
     * Zusatzmessung A-T5b-1). Die Pixelgrenze {@link #MAX_PIXEL} gilt einschliesslich Rand: Wuerde das Bild mit Rand
     * die Grenze ueberschreiten, bleibt es ohne Rand (die Rechnung laeuft in {@code long}).
     */
    static Grau mitRand(Grau g, int rand, boolean hintergrund) {
        if (rand <= 0) {
            return g;
        }
        long nb = (long) g.breite() + 2L * rand;
        long nh = (long) g.hoehe() + 2L * rand;
        if (nb * nh > MAX_PIXEL) {
            return g;
        }
        byte[] aus = new byte[(int) (nb * nh)];
        java.util.Arrays.fill(aus, hintergrund ? (byte) randFarbe(g) : (byte) 255);
        for (int y = 0; y < g.hoehe(); y++) {
            System.arraycopy(g.pixel(), y * g.breite(), aus, (int) ((y + rand) * nb) + rand, g.breite());
        }
        return new Grau(aus, (int) nb, (int) nh);
    }

    /** Der haeufigste Grauwert der aeussersten Pixelreihen (oben, unten, links, rechts; Ecken einmal), 0 bis 255. */
    static int randFarbe(Grau g) {
        int[] zahl = new int[256];
        int b = g.breite();
        int h = g.hoehe();
        for (int y = 0; y < h; y++) {
            boolean ganzeReihe = y == 0 || y == h - 1;
            for (int x = 0; x < b; x += ganzeReihe || x == b - 1 ? 1 : b - 1) {
                zahl[g.pixel()[y * b + x] & 0xFF]++;
            }
        }
        int bester = 0;
        for (int v = 1; v < 256; v++) {
            if (zahl[v] > zahl[bester]) {
                bester = v;
            }
        }
        return bester;
    }

    /** Die Vorverarbeitung der Einstellung vor der Vergroesserung: erst Kontrast, dann Rand (T-5b). */
    static Grau vorverarbeitet(Grau g, Einstellung e) {
        return mitRand(kontrastGestreckt(g, e.kontrast()), e.rand(), e.randHintergrund());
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

    /** Ein Hundertstelwert als Kommazahl-Text mit Punkt, zum Beispiel 33 als {@code 0.33}. */
    static String hundertstelText(int hundertstel) {
        return (hundertstel / 100) + "." + String.format(Locale.ROOT, "%02d", hundertstel % 100);
    }

    /**
     * Die Variablen, die beim Initialisieren gesetzt werden (Name, Wert). Variablen, die der Voreinstellung
     * entsprechen, werden nicht gesetzt; die Binarisierung von T-5b kommt nur, wenn die Einstellung sie nennt.
     */
    static List<String[]> initVariablen(Einstellung e) {
        List<String[]> v = new ArrayList<>();
        if (!e.woerterbuecher()) {
            v.add(new String[] {"load_system_dawg", "0"});
            v.add(new String[] {"load_freq_dawg", "0"});
        }
        if (e.invertieren() != Invertieren.ENGINE) {
            v.add(new String[] {"tessedit_do_invert", "0"});
        }
        if (e.schwelle() != 0) {
            v.add(new String[] {"thresholding_method", Integer.toString(e.schwelle())});
        }
        if (e.fenster() != NICHT_GESETZT) {
            v.add(new String[] {"thresholding_window_size", hundertstelText(e.fenster())});
        }
        if (e.kfaktor() != NICHT_GESETZT) {
            v.add(new String[] {"thresholding_kfactor", hundertstelText(e.kfaktor())});
        }
        if (e.anteil() != NICHT_GESETZT) {
            v.add(new String[] {"thresholding_score_fraction", hundertstelText(e.anteil())});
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
        long w = zahlVariable(e, name, ArtVariable.WAHRHEIT);
        return w == NICHT_VORHANDEN ? -1 : (int) w;
    }

    /** Wert von {@link #intVariable}, wenn es die Einstellung in der installierten Fassung nicht gibt. */
    static final long NICHT_VORHANDEN = Long.MIN_VALUE;

    private enum ArtVariable { WAHRHEIT, GANZZAHL }

    private static long zahlVariable(Einstellung e, String name, ArtVariable art) {
        TessCApi a = api();
        Pointer h = a.TessBaseAPICreate();
        List<Memory> halter = new ArrayList<>();
        try (Memory wert = new Memory(4)) {
            initialisiere(a, h, e, halter);
            wert.setInt(0, -7);
            byte[] n = TesseractProbe.z(name);
            int da = art == ArtVariable.WAHRHEIT ? a.TessBaseAPIGetBoolVariable(h, n, wert)
                    : a.TessBaseAPIGetIntVariable(h, n, wert);
            if (da == 0) {
                return NICHT_VORHANDEN;
            }
            return art == ArtVariable.WAHRHEIT ? (wert.getInt(0) != 0 ? 1 : 0) : wert.getInt(0);
        } finally {
            a.TessBaseAPIEnd(h);
            a.TessBaseAPIDelete(h);
            halter.forEach(Memory::close);
        }
    }

    /**
     * Liest nach dem Initialisieren mit der Einstellung eine ganzzahlige Variable zurueck (T-5b, Kontrolle).
     *
     * @return der Wert oder {@link #NICHT_VORHANDEN}
     */
    static long intVariable(Einstellung e, String name) {
        return zahlVariable(e, name, ArtVariable.GANZZAHL);
    }

    /**
     * Liest nach dem Initialisieren mit der Einstellung eine Kommazahl-Variable zurueck (T-5b, Kontrolle).
     *
     * @return der Wert oder {@code NaN}, wenn es die Variable in der installierten Fassung nicht gibt
     */
    static double doubleVariable(Einstellung e, String name) {
        TessCApi a = api();
        Pointer h = a.TessBaseAPICreate();
        List<Memory> halter = new ArrayList<>();
        try (Memory wert = new Memory(8)) {
            initialisiere(a, h, e, halter);
            wert.setDouble(0, -7);
            if (a.TessBaseAPIGetDoubleVariable(h, TesseractProbe.z(name), wert) == 0) {
                return Double.NaN;
            }
            return wert.getDouble(0);
        } finally {
            a.TessBaseAPIEnd(h);
            a.TessBaseAPIDelete(h);
            halter.forEach(Memory::close);
        }
    }

    /**
     * Befund einer Variable an der installierten Fassung (T-5b, N-38 Nr. 4).
     *
     * @param vorhanden ob {@code Get...Variable} sie kennt
     * @param standardwert der Wert nach dem Initialisieren ohne eigene Einstellung ({@code NaN}, wenn nicht vorhanden)
     * @param angenommen ob {@code SetVariable} den Wert nach dem Initialisieren angenommen hat
     * @param nachSetzen der Wert danach ({@code NaN}, wenn nicht vorhanden)
     */
    record Variablenbefund(boolean vorhanden, double standardwert, boolean angenommen, double nachSetzen) { }

    private static double lies(TessCApi a, Pointer h, String name, boolean ganzzahl, Memory puffer) {
        puffer.setLong(0, 0);
        byte[] n = TesseractProbe.z(name);
        if (ganzzahl) {
            return a.TessBaseAPIGetIntVariable(h, n, puffer) == 0 ? Double.NaN : puffer.getInt(0);
        }
        return a.TessBaseAPIGetDoubleVariable(h, n, puffer) == 0 ? Double.NaN : puffer.getDouble(0);
    }

    /**
     * Prueft eine Variable an der installierten Fassung: gibt es sie, welchen Wert hat sie nach dem Initialisieren, und
     * nimmt {@code SetVariable} einen neuen Wert an (wirkt er danach)? Nur Zahlen, kein Text.
     */
    static Variablenbefund variablenProbe(String name, boolean ganzzahl, String neuerWert) {
        TessCApi a = api();
        Pointer h = a.TessBaseAPICreate();
        List<Memory> halter = new ArrayList<>();
        try (Memory puffer = new Memory(8)) {
            initialisiere(a, h, Einstellung.BASIS, halter);
            double vorher = lies(a, h, name, ganzzahl, puffer);
            boolean angenommen = a.TessBaseAPISetVariable(h, TesseractProbe.z(name), TesseractProbe.z(neuerWert)) != 0;
            return new Variablenbefund(!Double.isNaN(vorher), vorher, angenommen, lies(a, h, name, ganzzahl, puffer));
        } finally {
            a.TessBaseAPIEnd(h);
            a.TessBaseAPIDelete(h);
            halter.forEach(Memory::close);
        }
    }

    /**
     * Rueckgaben eines Laufs mit einem Rohwert.
     *
     * @param gesetzt Rueckgabe von {@code SetVariable} (1 angenommen)
     * @param erkannt Rueckgabe von {@code Recognize} (0 Erfolg)
     * @param abdruck Abdruck des Textes, leer bei einem Fehlschlag
     */
    record Rohlauf(int gesetzt, int erkannt, String abdruck) { }

    /**
     * Setzt nach dem Initialisieren eine Variable (ohne Bereichspruefung der Messung) und erkennt das Bild einmal.
     * Liefert nur die Rueckgabewerte und einen Abdruck des Textes (T-5b, Befund, welche Werte 5.4.0 annimmt).
     */
    static Rohlauf erkennenMitRohwert(Einstellung e, Grau grau, String name, String wert) {
        Ablauf r = ablauf(e, grau, FRIST_MS, new String[] {name, wert}, false);
        return new Rohlauf(r.gesetzt(), r.rc(), r.erkannt() == null ? "" : abdruck(r.erkannt().text()));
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
        return ablauf(e, grau, fristMs, null, true).erkannt();
    }

    /**
     * Ergebnis des gemeinsamen Ablaufs.
     *
     * @param erkannt Text und Zeiten; {@code null}, wenn {@code Recognize} ungleich 0 war und nicht geworfen wurde
     * @param gesetzt Rueckgabe von {@code SetVariable} der Zusatzvariable (0, wenn es keine gab)
     * @param rc Rueckgabe von {@code Recognize}
     */
    private record Ablauf(Erkannt erkannt, int gesetzt, int rc) { }

    /**
     * Der gemeinsame Ablauf von {@link #erkenne(Einstellung, Grau, int)} und {@link #erkennenMitRohwert}:
     * Vorverarbeitung, Init nach N-15, optional eine Zusatzvariable nach dem Init (Name und Wert), Erkennen und
     * Freigabe im {@code finally}.
     *
     * @param zusatz {@code null} oder Name und Wert einer Variable, die nach dem Init gesetzt wird (nur Messhilfe)
     * @param fehlerWerfen ob {@code Recognize} ungleich 0 eine {@link IllegalStateException} ohne Teiltext ist
     */
    private static Ablauf ablauf(Einstellung e, Grau grau, int fristMs, String[] zusatz, boolean fehlerWerfen) {
        TessCApi a = api();
        long t0 = System.nanoTime();
        Grau vor = vorverarbeitet(grau, e);
        Grau v = vergroessert(vor, wirksamerFaktor(vor, e.faktor()));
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
            int gesetzt = zusatz == null ? 0
                    : a.TessBaseAPISetVariable(h, TesseractProbe.z(zusatz[0]), TesseractProbe.z(zusatz[1]));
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
                if (fehlerWerfen) {
                    throw new IllegalStateException("Recognize ungleich 0");
                }
                return new Ablauf(null, gesetzt, rc);
            }
            String t = text(a, a.TessBaseAPIGetUTF8Text(h));
            String tsv = text(a, a.TessBaseAPIGetTsvText(h, 0));
            return new Ablauf(new Erkannt(t, tsv, t1 - t0, System.nanoTime() - t1), gesetzt, rc);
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
