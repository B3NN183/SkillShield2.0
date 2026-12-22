package de.skillshield.io.bild;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Texterkennung;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Die einzige Anbindung der Texterkennung (datei-import-screenshots D-23, Weg B, N-14, N-15, N-40, N-41, N-44;
 * AK-16, AK-30 bis AK-34, AK-53, AK-56, AK-59): Tesseract 5 als Programmbibliothek ueber JNA, mit eigener kleiner
 * Deklaration der benutzten C-Funktionen ({@link Nativ.Tess}). Sie bekommt nur Grauwerte, nie einen Pfad, ruft nie
 * Funktionen auf, die Dateien lesen oder schreiben, und startet keinen Prozess. Der Ort ist fest ({@link OrtPruefung}:
 * der Ordner {@code texterkennung} neben {@code skillshield.jar}); vor jedem Laden prueft {@code OrtPruefung}
 * Vorhandensein und Groesse der benannten Dateien, nicht Rechte oder Besitzer. Der Modellordner geht in der
 * ANSI-Codepage {@link Nativ#ANSI} an Tesseract (Umlaute im Pfad), siehe {@link Nativ#modellPfad}. Das Laden
 * geschieht erst im ersten {@link #erkennen}; ein Fehlschlag wird nicht gemerkt, das naechste Bild versucht es erneut
 * (AK-31). Die Sprachen sind genau {@value #SPRACHEN} (AK-16); es gibt keine Einstellung dafuer. Das uebergebene
 * Graufeld bleibt unveraendert (N-74 Nr. 2); der native Puffer wird vor der Freigabe mit Nullen ueberschrieben
 * (N-15 Nr. 7). Alle Ausnahmen werden zu {@link DateiAbgelehnt} (M-21, M-24, M-25, M-27), nie mit Text der
 * Bibliothek. Grenzen: G-113 (ein Absturz des nativen Teils beendet das Programm), G-114 (das Ergebnis haengt von
 * Version und Modellen ab), G-116 (haengende Erkennung) und G-120 (nur die benannten Dateien des Ortes werden
 * geprueft).
 */
public final class TesseractAnbindung implements Texterkennung {

    /** Die festen Sprachen (AK-16). */
    static final String SPRACHEN = "deu+eng";

    private final OrtPruefung ort;

    /** Die Anbindung am festen Ort (D-23); kein Parameter, keine Einstellung. */
    public TesseractAnbindung() {
        this(OrtPruefung.festerOrt());
    }

    /** Nur fuer Tests: ein anderer Ort mit eigener Abfrage. */
    TesseractAnbindung(OrtPruefung ort) {
        this.ort = ort;
    }

    @Override
    public Ergebnis erkennen(byte[] grau, int breite, int hoehe, long fristNanos) throws DateiAbgelehnt {
        Frist frist = Frist.ab(fristNanos);
        if (grau == null || breite <= 0 || hoehe <= 0 || (long) breite * hoehe != grau.length) {
            throw new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER);
        }
        try {
            frist.pruefen();
            ort.pruefen();
            return Nativ.erkennen(ort.bibliothek(), ort.jnaOrdner(), ort.modellOrdner(), grau, breite, hoehe, frist);
        } catch (Frist.Abgelaufen e) {
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        }
    }

    /** Alles, was JNA beruehrt (AK-33: diese Klasse wird erst beim ersten Erkennen geladen). */
    static final class Nativ {

        // Die fuenf festen Eigenschaften von JNA (N-15 Nr. 1, dazu der feste Dateiname): Ladeort fest, kein Suchen im
        // Systempfad und im Klassenpfad, kein Entpacken. Sie werden gesetzt, bevor die erste JNA-Klasse laedt.
        static final String EIGENSCHAFT_LADEORT = "jna.boot.library.path";
        static final String EIGENSCHAFT_KEIN_SYSTEMPFAD = "jna.nosys";
        static final String EIGENSCHAFT_KEIN_KLASSENPFAD = "jna.noclasspath";
        static final String EIGENSCHAFT_KEIN_ENTPACKEN = "jna.nounpack";
        static final String EIGENSCHAFT_DATEINAME = "jna.boot.library.name";
        static final String DATEINAME_JNA = "jnidispatch";
        static final String WAHR = "true";
        /**
         * Die ANSI-Codepage des Modellpfads: Windows-1252 (Deutsch und Westeuropa), fest. Die Systemcodepage laesst
         * sich hier nicht lesen: Der Quelltext des Moduls liest keine Systemeigenschaft und keine Umgebung (Waechter).
         * Auf einem Rechner mit anderer Codepage scheitert ein Pfad mit Umlauten (M-25), ein ASCII-Pfad nie.
         */
        static final Charset ANSI = Charset.forName("windows-1252");

        // Feste Einstellungen von Tesseract (T-5, N-44): Engine 1, Seitenaufteilung 4, 150 dpi, ohne Woerterbuecher
        static final int ENGINE = 1;
        static final int SEITENAUFTEILUNG = 4;
        static final int AUFLOESUNG_DPI = 150;
        static final String DEBUG_DATEI = "debug_file";
        static final String NULL_AUSGABE = "NUL";
        static final String WOERTERBUCH_SYSTEM = "load_system_dawg";
        static final String WOERTERBUCH_HAEUFIG = "load_freq_dawg";
        static final String AUS = "0";
        static final int VARIABLEN_ANZAHL = 2;

        private static final int MAX_SPRACHEN = 64;
        private static final long NANOS_JE_MILLIS = 1_000_000L;
        private static final String UTF8 = "UTF-8";
        private static final int NUR_INIT = 0;
        private static final int BYTES_JE_PIXEL = 1;

        /** Die benutzten C-Funktionen von Tesseract 5.4 (nur diese; N-14 Nr. 2). Texte gehen als UTF-8-Bytes. */
        interface Tess extends Library {
            Pointer TessBaseAPICreate();

            void TessBaseAPIDelete(Pointer handle);

            void TessBaseAPIEnd(Pointer handle);

            int TessBaseAPIInit4(Pointer handle, byte[] datapath, byte[] language, int oem, Pointer configs,
                    int configsSize, Pointer varsVec, Pointer varsValues, long varsVecSize, int setOnlyNonDebug);

            int TessBaseAPISetVariable(Pointer handle, byte[] bezeichner, byte[] belegung);

            Pointer TessBaseAPIGetLoadedLanguagesAsVector(Pointer handle);

            void TessDeleteTextArray(Pointer felder);

            void TessBaseAPISetPageSegMode(Pointer handle, int mode);

            void TessBaseAPISetImage(Pointer handle, Pointer daten, int breite, int hoehe, int bytesJePixel,
                    int bytesJeZeile);

            void TessBaseAPISetSourceResolution(Pointer handle, int ppi);

            Pointer TessMonitorCreate();

            void TessMonitorSetDeadlineMSecs(Pointer monitor, int millisekunden);

            void TessMonitorDelete(Pointer monitor);

            int TessBaseAPIRecognize(Pointer handle, Pointer monitor);

            Pointer TessBaseAPIGetUTF8Text(Pointer handle);

            Pointer TessBaseAPIGetTsvText(Pointer handle, int seite);

            void TessDeleteText(Pointer text);
        }

        private Nativ() { }

        /** Laedt die Programmbibliothek und erkennt; Ladefehler jeder Art sind M-24. */
        static Ergebnis erkennen(String bibliothek, String jnaOrdner, String modelle, byte[] grau, int breite,
                int hoehe, Frist frist) throws DateiAbgelehnt {
            return erkennen(() -> laden(bibliothek, jnaOrdner), modelle, grau, breite, hoehe, frist);
        }

        /** Wie oben mit einem eigenen Lader (Naht fuer Tests); jeder Fehler des Laders ist M-24, Speicher M-21. */
        static Ergebnis erkennen(Supplier<Tess> lader, String modelle, byte[] grau, int breite, int hoehe,
                Frist frist) throws DateiAbgelehnt {
            Tess api;
            try {
                api = lader.get();
            } catch (OutOfMemoryError e) {
                throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
            } catch (Throwable e) {
                throw new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLT);
            }
            return lauf(api, modelle, grau, breite, hoehe, frist);
        }

        private static Tess laden(String bibliothek, String jnaOrdner) {
            System.setProperty(EIGENSCHAFT_LADEORT, jnaOrdner);
            System.setProperty(EIGENSCHAFT_DATEINAME, DATEINAME_JNA);
            System.setProperty(EIGENSCHAFT_KEIN_SYSTEMPFAD, WAHR);
            System.setProperty(EIGENSCHAFT_KEIN_KLASSENPFAD, WAHR);
            System.setProperty(EIGENSCHAFT_KEIN_ENTPACKEN, WAHR);
            return Native.load(bibliothek, Tess.class);
        }

        private static byte[] z(String s) {
            byte[] b = s.getBytes(StandardCharsets.UTF_8);
            byte[] r = new byte[b.length + 1];
            System.arraycopy(b, 0, r, 0, b.length);
            return r;
        }

        private static Pointer zeichenfolge(String s, List<Memory> halter) {
            byte[] z = z(s);
            Memory m = new Memory(z.length);
            m.write(0, z, 0, z.length);
            halter.add(m);
            return m;
        }

        /** Der ganze Ablauf je Bild (N-15 Nr. 3); Fehler: M-21 (Frist, Speicher), M-25 (Modell), sonst M-27. */
        static Ergebnis lauf(Tess t, String modelle, byte[] grau, int breite, int hoehe, Frist frist)
                throws DateiAbgelehnt {
            List<Memory> halter = new ArrayList<>();
            Pointer h = null;
            Pointer monitor = null;
            Memory daten = null;
            try {
                frist.pruefen();
                h = t.TessBaseAPICreate();
                if (h == null) {
                    throw new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER);
                }
                initialisieren(t, h, modelle, halter);
                t.TessBaseAPISetPageSegMode(h, SEITENAUFTEILUNG);
                daten = new Memory(grau.length);
                daten.write(0, grau, 0, grau.length);
                t.TessBaseAPISetImage(h, daten, breite, hoehe, BYTES_JE_PIXEL, breite);
                t.TessBaseAPISetSourceResolution(h, AUFLOESUNG_DPI);
                monitor = t.TessMonitorCreate();
                t.TessMonitorSetDeadlineMSecs(monitor, restMillis(frist));
                if (t.TessBaseAPIRecognize(h, monitor) != 0) {
                    throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
                }
                frist.pruefen();
                String text = text(t, t.TessBaseAPIGetUTF8Text(h));
                TsvLeser.Woerter w = TsvLeser.lesen(text(t, t.TessBaseAPIGetTsvText(h, 0)));
                frist.pruefen();
                return new Ergebnis(text, w.sicherheit(), w.zeile());
            } catch (DateiAbgelehnt e) {
                throw e;
            } catch (Frist.Abgelaufen | OutOfMemoryError e) {
                throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
            } catch (Throwable e) {
                throw new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER);
            } finally {
                freigeben(t, h, monitor, daten, halter);
            }
        }

        static int restMillis(Frist frist) {
            long ms = frist.restNanos() / NANOS_JE_MILLIS;
            return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, ms));
        }

        /**
         * Der Modellordner als nullterminierte Bytes in der ANSI-Codepage {@link #ANSI}.
         * Tesseract oeffnet die Modelle mit einem 8-Bit-Pfad: In UTF-8 scheitert ein Pfad mit Umlauten (gemessen in
         * installationspaket T-1, V-2). Ein Zeichen, das in dieser Codepage nicht darstellbar ist, ergibt M-25 fuer
         * beide Sprachen; der Pfad wird nie ersetzt oder gekuerzt.
         */
        static byte[] modellPfad(String modelle, Charset ansi) throws DateiAbgelehnt {
            try {
                ByteBuffer b = ansi.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(modelle));
                byte[] r = new byte[b.remaining() + 1];
                b.get(r, 0, r.length - 1);
                return r;
            } catch (CharacterCodingException e) {
                throw new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, SprachPruefung.BEIDE);
            }
        }

        /** debug_file, Init mit festen Variablen, Abgleich der geladenen Sprachen (N-15 Nr. 3 und 4). */
        static void initialisieren(Tess t, Pointer h, String ordner, List<Memory> halter)
                throws DateiAbgelehnt {
            byte[] modelle = modellPfad(ordner, ANSI);
            t.TessBaseAPISetVariable(h, z(DEBUG_DATEI), z(NULL_AUSGABE));
            Memory namen = new Memory((long) Native.POINTER_SIZE * VARIABLEN_ANZAHL);
            Memory werte = new Memory((long) Native.POINTER_SIZE * VARIABLEN_ANZAHL);
            halter.add(namen);
            halter.add(werte);
            namen.setPointer(0L, zeichenfolge(WOERTERBUCH_SYSTEM, halter));
            namen.setPointer(Native.POINTER_SIZE, zeichenfolge(WOERTERBUCH_HAEUFIG, halter));
            werte.setPointer(0L, zeichenfolge(AUS, halter));
            werte.setPointer(Native.POINTER_SIZE, zeichenfolge(AUS, halter));
            int init = t.TessBaseAPIInit4(h, modelle, z(SPRACHEN), ENGINE, null, NUR_INIT, namen, werte,
                    VARIABLEN_ANZAHL, 0);
            if (init != 0) {
                throw new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, einzeln(t, modelle));
            }
            int fehlend = SprachPruefung.fehlende(geladeneSprachen(t, h));
            if (fehlend != 0) {
                throw new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, fehlend);
            }
        }

        /** Nach einem Fehler beim Init: je Sprache einzeln versuchen, um das Modell zu nennen (nie mit einer). */
        private static int einzeln(Tess t, byte[] modelle) {
            int fehlend = 0;
            if (!sprachGeht(t, modelle, "deu")) {
                fehlend |= SprachPruefung.DEU;
            }
            if (!sprachGeht(t, modelle, "eng")) {
                fehlend |= SprachPruefung.ENG;
            }
            return fehlend == 0 ? SprachPruefung.BEIDE : fehlend;
        }

        private static boolean sprachGeht(Tess t, byte[] modelle, String sprache) {
            Pointer h = t.TessBaseAPICreate();
            if (h == null) {
                return false;
            }
            try {
                return t.TessBaseAPIInit4(h, modelle, z(sprache), ENGINE, null, NUR_INIT, null, null, 0L, 0) == 0;
            } finally {
                t.TessBaseAPIEnd(h);
                t.TessBaseAPIDelete(h);
            }
        }

        /** Die Namen der Sprachen, die nach dem Init wirklich geladen sind. */
        private static List<String> geladeneSprachen(Tess t, Pointer h) {
            List<String> namen = new ArrayList<>();
            Pointer felder = t.TessBaseAPIGetLoadedLanguagesAsVector(h);
            if (felder == null) {
                return namen;
            }
            try {
                for (int i = 0; i < MAX_SPRACHEN; i++) {
                    Pointer eintrag = felder.getPointer((long) Native.POINTER_SIZE * i);
                    if (eintrag == null) {
                        break;
                    }
                    namen.add(eintrag.getString(0L, UTF8));
                }
            } finally {
                t.TessDeleteTextArray(felder);
            }
            return namen;
        }

        private static String text(Tess t, Pointer p) throws DateiAbgelehnt {
            if (p == null) {
                throw new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER);
            }
            try {
                return p.getString(0L, UTF8);
            } finally {
                t.TessDeleteText(p);
            }
        }

        /** Freigabe im finally (N-15 Nr. 7); der native Bildpuffer wird zuerst mit Nullen ueberschrieben. */
        private static void freigeben(Tess t, Pointer h, Pointer monitor, Memory daten, List<Memory> halter) {
            leise(() -> {
                if (daten != null) {
                    daten.clear();
                    daten.close();
                }
            });
            if (monitor != null) {
                leise(() -> t.TessMonitorDelete(monitor));
            }
            if (h != null) {
                leise(() -> t.TessBaseAPIEnd(h));
                leise(() -> t.TessBaseAPIDelete(h));
            }
            for (Memory m : halter) {
                leise(m::close);
            }
        }

        /** Ein Schritt der Freigabe; ein Fehler dabei aendert das Ergebnis nicht und stoppt die Freigabe nicht. */
        private static void leise(Runnable schritt) {
            try {
                schritt.run();
            } catch (Throwable e) {
                // Throwable mit Absicht, auch OutOfMemoryError: Die uebrigen Schritte muessen trotzdem laufen, sonst
                // blieben native Handles und der Bildpuffer liegen; das Ergebnis des Bildes steht schon fest.
                return;
            }
        }
    }
}
