package de.skillshield.io.bild;

import com.sun.jna.Library;
import com.sun.jna.Pointer;

/**
 * Eigene Deklaration der C-Schnittstelle von Tesseract 5 fuer die Messung von datei-import-screenshots T-2 (Weg B,
 * D-23): nur JNA, kein Tess4J. Es sind die Funktionen, die der Plan nennt (Kap. 13, V-5); Zeichenketten gehen als
 * nullterminierte UTF-8-Bytes hinein ({@code byte[]}), Texte kommen als {@link Pointer} zurueck und werden mit
 * {@link #TessDeleteText} freigegeben. {@code BOOL} der C-Schnittstelle ist {@code int}. Nur Testcode; die
 * Produktumsetzung (ab T-8) bekommt ihre eigene Deklaration in {@code TesseractAnbindung}.
 */
public interface TessCApi extends Library {

    /** Versionstext der Programmbibliothek. */
    String TessVersion();

    /** Neue Instanz. */
    Pointer TessBaseAPICreate();

    /** Instanz loeschen. */
    void TessBaseAPIDelete(Pointer handle);

    /** Einfache Initialisierung: Modellordner und Sprachen. 0 bei Erfolg. */
    int TessBaseAPIInit3(Pointer handle, byte[] datapath, byte[] language);

    /** Initialisierung mit Einstellungen ({@code configs}, {@code vars} duerfen {@code null} sein). 0 bei Erfolg. */
    int TessBaseAPIInit4(Pointer handle, byte[] datapath, byte[] language, int oem, Pointer configs, int configsSize,
            Pointer varsVec, Pointer varsValues, long varsVecSize, int setOnlyNonDebugParams);

    /** Einstellung setzen; 1 bei Erfolg. */
    int TessBaseAPISetVariable(Pointer handle, byte[] name, byte[] value);

    /** Liest eine Wahrheitseinstellung ({@code wert} zeigt auf 4 Byte); 1, wenn es sie gibt (T-5, Kontrolle). */
    int TessBaseAPIGetBoolVariable(Pointer handle, byte[] name, Pointer wert);

    /** Liest eine ganzzahlige Einstellung ({@code wert} zeigt auf 4 Byte); 1, wenn es sie gibt (T-5b, Kontrolle). */
    int TessBaseAPIGetIntVariable(Pointer handle, byte[] name, Pointer wert);

    /** Liest eine Kommazahl-Einstellung ({@code wert} zeigt auf 8 Byte); 1, wenn es sie gibt (T-5b, Kontrolle). */
    int TessBaseAPIGetDoubleVariable(Pointer handle, byte[] name, Pointer wert);

    /** Seitenaufteilung. */
    void TessBaseAPISetPageSegMode(Pointer handle, int mode);

    /** Aufloesung der Quelle in Punkten je Zoll. */
    void TessBaseAPISetSourceResolution(Pointer handle, int ppi);

    /** Rohdaten setzen (Tesseract kopiert sie). */
    void TessBaseAPISetImage(Pointer handle, Pointer daten, int breite, int hoehe, int bytesJePixel,
            int bytesJeZeile);

    /** Erkennen; 0 bei Erfolg. {@code monitor} darf {@code null} sein. */
    int TessBaseAPIRecognize(Pointer handle, Pointer monitor);

    /** Erkannter Text (UTF-8, mit {@link #TessDeleteText} freizugeben). */
    Pointer TessBaseAPIGetUTF8Text(Pointer handle);

    /**
     * Erkannter Text als TSV (mit {@link #TessDeleteText} freizugeben). Der Name heisst in Tesseract 5.4 mit kleinem
     * "sv" ({@code GetTsvText}); {@code GetTSVText} gibt es dort nicht (gemessen, V-5).
     */
    Pointer TessBaseAPIGetTsvText(Pointer handle, int seite);

    /** Nach dem Initialisieren wirklich geladene Sprachen: {@code char**}, mit null abgeschlossen. */
    Pointer TessBaseAPIGetLoadedLanguagesAsVector(Pointer handle);

    /** Gibt ein {@code char**} (null-abgeschlossene Liste von Texten) frei. */
    void TessDeleteTextArray(Pointer felder);

    /** Mittlere Sicherheit 0 bis 100. */
    int TessBaseAPIMeanTextConf(Pointer handle);

    /** Text freigeben. */
    void TessDeleteText(Pointer text);

    /** Ergebnisse verwerfen. */
    void TessBaseAPIClear(Pointer handle);

    /** Instanz beenden. */
    void TessBaseAPIEnd(Pointer handle);

    /** Neuer Monitor fuer Frist und Abbruch. */
    Pointer TessMonitorCreate();

    /** Monitor loeschen. */
    void TessMonitorDelete(Pointer monitor);

    /** Frist in Millisekunden ab dem Aufruf von {@code Recognize}. */
    void TessMonitorSetDeadlineMSecs(Pointer monitor, int millisekunden);

    /** Fortschritt 0 bis 100. */
    int TessMonitorGetProgress(Pointer monitor);
}
