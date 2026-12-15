package de.skillshield.io.bild;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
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
