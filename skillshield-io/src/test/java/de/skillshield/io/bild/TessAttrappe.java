package de.skillshield.io.bild;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Eine Attrappe der C-Schnittstelle von Tesseract fuer die Tests der Anbindung ohne die echte Bibliothek
 * (datei-import-screenshots T-8): Sie merkt sich jeden Aufruf in {@link #aufrufe} und liefert feste, einstellbare
 * Werte. Die nativen Puffer fuer Handles und Texte sind echter JNA-Speicher; sie werden mit {@link #schliessen()}
 * freigegeben. Nur Testcode, ohne echte Daten.
 */
final class TessAttrappe implements TesseractAnbindung.Nativ.Tess {

    /** Der Name der Sprachen beim gemeinsamen Init. */
    static final String BEIDE_SPRACHEN = "deu+eng";

    final List<String> aufrufe = new ArrayList<>();
    final List<String> initSprachen = new ArrayList<>();
    /** Die rohen Bytes des Modellordners je Init (mit Nullbyte am Ende). */
    final List<byte[]> initOrdner = new ArrayList<>();
    final List<Integer> fristenMs = new ArrayList<>();
    final List<Integer> bildMasse = new ArrayList<>();
    byte[] bildInhalt;
    int abgerufeneTexte;
    int offeneTexte;

    int initGemeinsam;
    final Map<String, Integer> initEinzeln = new HashMap<>();
    List<String> geladeneSprachen = List.of("deu", "eng");
    int erkennenCode;
    String text = "Beispieltext";
    String tsv = "";
    /** Ab dem wievielten Aufruf von Create (ab 1) kein Handle mehr geliefert wird. */
    int keinHandleAb = Integer.MAX_VALUE;
    int erzeugt;
    boolean ohneText;
    boolean ohneTsv;
    long schlafMs;
    String werfeBei = "";
    Throwable wurf = new IllegalStateException("Attrappe");

    private final List<Memory> speicher = new ArrayList<>();

    private Memory neu(long groesse) {
        Memory m = new Memory(groesse);
        speicher.add(m);
        return m;
    }

    private Pointer zeichenfolge(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        Memory m = neu(b.length + 1L);
        m.write(0L, b, 0, b.length);
        m.setByte(b.length, (byte) 0);
        return m;
    }

    private void aufruf(String name) {
        aufrufe.add(name);
        if (name.equals(werfeBei)) {
            if (wurf instanceof Error e) {
                throw e;
            }
            throw (RuntimeException) wurf;
        }
    }

    private static String ausBytes(byte[] z) {
        int n = 0;
        while (n < z.length && z[n] != 0) {
            n++;
        }
        return new String(z, 0, n, StandardCharsets.UTF_8);
    }

    /** Gibt den Speicher der Attrappe frei. */
    void schliessen() {
        for (Memory m : speicher) {
            m.close();
        }
    }

    @Override
    public Pointer TessBaseAPICreate() {
        aufruf("Create");
        erzeugt++;
        return erzeugt >= keinHandleAb ? null : neu(Native.POINTER_SIZE);
    }

    @Override
    public void TessBaseAPIDelete(Pointer handle) {
        aufruf("Delete");
    }

    @Override
    public void TessBaseAPIEnd(Pointer handle) {
        aufruf("End");
    }

    @Override
    public int TessBaseAPIInit4(Pointer handle, byte[] datapath, byte[] language, int oem, Pointer configs,
            int configsSize, Pointer varsVec, Pointer varsValues, long varsVecSize, int setOnlyNonDebug) {
        aufruf("Init4");
        initOrdner.add(datapath.clone());
        String sprachen = ausBytes(language);
        initSprachen.add(sprachen);
        return sprachen.equals(BEIDE_SPRACHEN) ? initGemeinsam : initEinzeln.getOrDefault(sprachen, 0);
    }

    @Override
    public int TessBaseAPISetVariable(Pointer handle, byte[] name, byte[] value) {
        aufruf("SetVariable:" + ausBytes(name) + "=" + ausBytes(value));
        return 1;
    }

    @Override
    public Pointer TessBaseAPIGetLoadedLanguagesAsVector(Pointer handle) {
        aufruf("GetLoadedLanguages");
        Memory felder = neu((long) Native.POINTER_SIZE * (geladeneSprachen.size() + 1));
        for (int i = 0; i < geladeneSprachen.size(); i++) {
            felder.setPointer((long) Native.POINTER_SIZE * i, zeichenfolge(geladeneSprachen.get(i)));
        }
        felder.setPointer((long) Native.POINTER_SIZE * geladeneSprachen.size(), null);
        return felder;
    }

    @Override
    public void TessDeleteTextArray(Pointer felder) {
        aufruf("DeleteTextArray");
    }

    @Override
    public void TessBaseAPISetPageSegMode(Pointer handle, int mode) {
        aufruf("SetPageSegMode:" + mode);
    }

    @Override
    public void TessBaseAPISetImage(Pointer handle, Pointer daten, int breite, int hoehe, int bytesJePixel,
            int bytesJeZeile) {
        aufruf("SetImage");
        bildMasse.add(breite);
        bildMasse.add(hoehe);
        bildMasse.add(bytesJePixel);
        bildMasse.add(bytesJeZeile);
        bildInhalt = daten.getByteArray(0L, breite * hoehe);
    }

    @Override
    public void TessBaseAPISetSourceResolution(Pointer handle, int ppi) {
        aufruf("SetSourceResolution:" + ppi);
    }

    @Override
    public Pointer TessMonitorCreate() {
        aufruf("MonitorCreate");
        return neu(Native.POINTER_SIZE);
    }

    @Override
    public void TessMonitorSetDeadlineMSecs(Pointer monitor, int millisekunden) {
        aufruf("MonitorSetDeadline");
        fristenMs.add(millisekunden);
    }

    @Override
    public void TessMonitorDelete(Pointer monitor) {
        aufruf("MonitorDelete");
    }

    @Override
    public int TessBaseAPIRecognize(Pointer handle, Pointer monitor) {
        aufruf("Recognize");
        if (schlafMs > 0L) {
            try {
                Thread.sleep(schlafMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return erkennenCode;
    }

    @Override
    public Pointer TessBaseAPIGetUTF8Text(Pointer handle) {
        aufruf("GetUTF8Text");
        abgerufeneTexte++;
        offeneTexte++;
        return ohneText ? null : zeichenfolge(text);
    }

    @Override
    public Pointer TessBaseAPIGetTsvText(Pointer handle, int seite) {
        aufruf("GetTsvText");
        abgerufeneTexte++;
        offeneTexte++;
        return ohneTsv ? null : zeichenfolge(tsv);
    }

    @Override
    public void TessDeleteText(Pointer text) {
        aufruf("DeleteText");
        offeneTexte--;
    }
}
