package de.skillshield.io.bild;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Der Grundaufruf von Tesseract ueber JNA (Weg B) fuer die Messungen von datei-import-screenshots T-2: laedt die
 * Programmbibliothek mit absolutem Pfad, erkennt ein Graubild und liefert Text und TSV. Alle nativen Puffer werden im
 * {@code finally} freigegeben. Die JNA-Eigenschaften werden gesetzt, <em>bevor</em> die erste JNA-Klasse geladen wird
 * ({@link #jnaEinstellen}); sie sind die Kandidaten fuer die festen Konstanten der Produktumsetzung (T-8).
 * Nur Testcode.
 */
public final class TesseractProbe {

    /** Ergebnis eines Aufrufs; {@code toString} nur Zahlen und die Namen der geladenen Sprachen. */
    public record Ergebnis(int initCode, int erkennenCode, int sicherheit, String text, String tsv, long nanos,
            List<String> sprachen) {
        @Override
        public String toString() {
            return "Ergebnis init=" + initCode + " erkennen=" + erkennenCode + " sicherheit=" + sicherheit
                    + " textLaenge=" + text.length() + " tsvLaenge=" + tsv.length() + " ms=" + nanos / 1_000_000
                    + " geladeneSprachen=" + sprachen;
        }
    }

    private TesseractProbe() { }

    /**
     * Stellt JNA so ein, dass es nichts auspackt und {@code jnidispatch.dll} nur aus dem gegebenen Ordner laedt:
     * Ladeort fest, kein Suchen im Systempfad, kein Suchen im Klassenpfad, kein Entpacken (JNA-Quelltext
     * {@code Native.loadNativeDispatchLibrary}, JNA 5.19.1).
     */
    public static void jnaEinstellen(Path jnidispatchOrdner) {
        System.setProperty("jna.boot.library.path", jnidispatchOrdner.toString());
        System.setProperty("jna.nosys", "true");
        System.setProperty("jna.noclasspath", "true");
        System.setProperty("jna.nounpack", "true");
    }

    /** Laedt die Programmbibliothek mit absolutem Pfad (Windows sucht ihre DLLs zuerst in ihrem Ordner, V-4). */
    public static TessCApi laden(Path bibliothek) {
        return Native.load(bibliothek.toAbsolutePath().toString(), TessCApi.class);
    }

    /** Nullterminierte UTF-8-Bytes. */
    public static byte[] z(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        byte[] r = new byte[b.length + 1];
        System.arraycopy(b, 0, r, 0, b.length);
        return r;
    }

    private static String text(TessCApi api, Pointer p) {
        if (p == null) {
            return "";
        }
        try {
            return p.getString(0, "UTF-8");
        } finally {
            api.TessDeleteText(p);
        }
    }

    /** Die Namen der Sprachen, die nach dem Initialisieren wirklich geladen sind. */
    static List<String> geladeneSprachen(TessCApi api, Pointer h) {
        Pointer felder = api.TessBaseAPIGetLoadedLanguagesAsVector(h);
        List<String> namen = new ArrayList<>();
        if (felder == null) {
            return namen;
        }
        try {
            for (int i = 0; i < 64; i++) {
                Pointer eintrag = felder.getPointer(8L * i);
                if (eintrag == null) {
                    break;
                }
                namen.add(eintrag.getString(0, "UTF-8"));
            }
        } finally {
            api.TessDeleteTextArray(felder);
        }
        return namen;
    }

    /**
     * Messung von installationspaket T-1 (V-2): Der Modellordner geht dem Aufruf in der gegebenen Kodierung (UTF-8
     * oder die ANSI-Codepage des Systems) zu; erkannt wird das Standardbild der Messungen. Die Zeilen
     * {@code schluessel=wert} enthalten nur Zahlen, Kennungen und die Pruefsumme des Textes, nie den Text.
     *
     * @param ordner Ordner mit Programmbibliothek, {@code jnidispatch.dll} und {@code tessdata}
     */
    public static List<String> erkennenInKodierung(Path ordner, Charset kodierung)
            throws NoSuchAlgorithmException {
        List<String> zeilen = new ArrayList<>();
        Path modelle = ordner.resolve("tessdata").toAbsolutePath();
        zeilen.add("kodierung=" + kodierung.name());
        zeilen.add("darstellbar=" + kodierung.newEncoder().canEncode(modelle.toString()));
        jnaEinstellen(ordner.toAbsolutePath());
        TessCApi api = laden(ordner.resolve("libtesseract-5.dll"));
        zeilen.add("version=" + api.TessVersion());
        Pointer h = api.TessBaseAPICreate();
        try {
            int init = api.TessBaseAPIInit4(h, zKodiert(modelle.toString(), kodierung), zKodiert("deu+eng", kodierung),
                    3, null, 0, null, null, 0L, 0);
            zeilen.add("init=" + init);
            if (init == 0) {
                MessBild.Bild bild = MessBild.standard();
                Memory daten = new Memory(bild.grau().length);
                daten.write(0, bild.grau(), 0, bild.grau().length);
                api.TessBaseAPISetPageSegMode(h, 3);
                api.TessBaseAPISetImage(h, daten, bild.breite(), bild.hoehe(), 1, bild.breite());
                api.TessBaseAPISetSourceResolution(h, 150);
                zeilen.add("erkennen=" + api.TessBaseAPIRecognize(h, null));
                String t = text(api, api.TessBaseAPIGetUTF8Text(h));
                byte[] hash = MessageDigest.getInstance("SHA-256")
                        .digest(t.getBytes(StandardCharsets.UTF_8));
                zeilen.add("text=" + t.length() + ";" + HexFormat.of().formatHex(hash));
            }
        } finally {
            api.TessBaseAPIEnd(h);
            api.TessBaseAPIDelete(h);
        }
        return zeilen;
    }

    private static byte[] zKodiert(String s, Charset kodierung) {
        byte[] b = s.getBytes(kodierung);
        byte[] r = new byte[b.length + 1];
        System.arraycopy(b, 0, r, 0, b.length);
        return r;
    }

    /**
     * Ein vollstaendiger Lauf: Instanz, Einstellungen, Modelle, Bild, Erkennen, Text, TSV, Freigabe.
     *
     * @param debugDatei ob {@code debug_file} auf die Null-Ausgabe gelenkt wird (V-6)
     * @param fristMs Frist in Millisekunden oder 0 fuer keine Frist (V-5)
     */
    public static Ergebnis erkennen(TessCApi api, Path tessdata, String sprachen, MessBild.Bild bild,
            boolean debugDatei, int fristMs) {
        long t0 = System.nanoTime();
        Pointer h = api.TessBaseAPICreate();
        Pointer monitor = null;
        Memory daten = null;
        try {
            if (debugDatei) {
                api.TessBaseAPISetVariable(h, z("debug_file"), z("NUL"));
            }
            int init = api.TessBaseAPIInit4(h, z(tessdata.toAbsolutePath().toString()), z(sprachen), 3, null, 0, null,
                    null, 0L, 0);
            if (init != 0) {
                return new Ergebnis(init, -1, -1, "", "", System.nanoTime() - t0, List.of());
            }
            List<String> sprachenGeladen = geladeneSprachen(api, h);
            api.TessBaseAPISetPageSegMode(h, 3);
            daten = new Memory(bild.grau().length);
            daten.write(0, bild.grau(), 0, bild.grau().length);
            api.TessBaseAPISetImage(h, daten, bild.breite(), bild.hoehe(), 1, bild.breite());
            // gemessen (V-6): vor SetImage aufgerufen, wirkt es nicht und schreibt einen Hinweis auf den Fehlerstrom
            api.TessBaseAPISetSourceResolution(h, 150);
            if (fristMs > 0) {
                monitor = api.TessMonitorCreate();
                api.TessMonitorSetDeadlineMSecs(monitor, fristMs);
            }
            int erkennen = api.TessBaseAPIRecognize(h, monitor);
            String t = text(api, api.TessBaseAPIGetUTF8Text(h));
            String tsv = text(api, api.TessBaseAPIGetTsvText(h, 0));
            int konf = api.TessBaseAPIMeanTextConf(h);
            return new Ergebnis(init, erkennen, konf, t, tsv, System.nanoTime() - t0, sprachenGeladen);
        } finally {
            if (monitor != null) {
                api.TessMonitorDelete(monitor);
            }
            api.TessBaseAPIEnd(h);
            api.TessBaseAPIDelete(h);
        }
    }
}
