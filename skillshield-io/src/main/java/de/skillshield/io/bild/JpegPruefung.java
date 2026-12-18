package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.util.Arrays;

/**
 * Die Vorpruefung einer JPEG-Datei ohne Bibliothek (datei-import-screenshots D-20, N-6, N-8; AK-2, AK-8, AK-11,
 * AK-12, AK-14, AK-36, AK-38). Ein einziger Gang vorwaerts ueber die Abschnitte, ohne Ruecksprung: Kennung
 * {@code FF D8 FF}, jeder Marker nach {@code FF} (Fuellbytes {@code FF} erlaubt), Laenge innerhalb der Datei, genau ein
 * {@code SOF} vor dem ersten {@code SOS}, nur {@code SOF0} bis {@code SOF2} mit 8 Bit und 1 oder 3 Komponenten, Masse
 * vor allem Weiteren (M-23), Hoehe 0 (DNL) abgelehnt, hoechstens {@link #MAX_SCANS} Scans und
 * {@link #MAX_ABSCHNITTE} Abschnitte, {@code EOI} Pflicht. Die Entropiedaten nach {@code SOS} werden bis zum naechsten
 * echten Marker uebersprungen ({@code FF 00} und {@code RST0} bis {@code RST7} gehoeren zu den Daten). Weitere
 * Inhaltspruefungen gibt es nur, wo der Plan sie verlangt: die Genauigkeit jeder Quantisierungstabelle (8 Bit, N-6
 * Nr. 1) und die Form des {@code APP14} (N-8). Alles andere liest der Dekodierer des JDK.
 *
 * <p>Das Ergebnis ist ein {@link Kernbild}: {@code SOI}, bei drei Komponenten mit {@code APP14} ("Adobe", genau 12
 * Byte) ein selbst gebautes {@code APP14} mit dem Umwandlungs-Byte (sonst wuerden RGB-Dateien als YCbCr gelesen),
 * dann {@code DQT}, {@code DHT}, {@code DRI}, {@code SOF} und {@code SOS} samt Daten in Dateireihenfolge, am Ende
 * {@code EOI}. Alle uebrigen {@code APPn} (EXIF, XMP, IPTC, Profile, JFIF), {@code COM} und alles nach {@code EOI}
 * entfallen. Weil der JFIF-Kopf bei drei Komponenten die Farbdeutung des Lesers bestimmen kann, wird er vorher
 * ausgewertet: JFIF zusammen mit einem Adobe-{@code APP14} oder mit anderen Komponentenkennungen als 1, 2, 3 ist M-7.
 * Der Zwischenpuffer der Kernbytes wird am Ende jedes Laufs mit 0 ueberschrieben, auch bei Ablehnung und
 * Fristablauf. Jeder Fehler ist M-7, ausser den Massen (M-23). Kein Text und kein Byte der Datei gelangt in eine
 * Ausnahme.
 *
 * <p>Bekannte Grenze: G-115 (strenger Bildaufbau: ein JPEG ohne {@code EOI}, mit mehr als 64 Scans oder 10 000
 * Abschnitten, verlustfrei, hierarchisch, arithmetisch kodiert, mit 12 Bit oder in CMYK/YCCK wird abgelehnt).
 */
final class JpegPruefung {

    /** Hoechstens so viele {@code SOS} je Datei (M-7, AK-36). */
    static final int MAX_SCANS = 64;
    /** Hoechstens so viele Abschnitte je Datei (M-7, AK-38). */
    static final int MAX_ABSCHNITTE = 10_000;

    private static final int FF = 0xFF;
    private static final int SOI = 0xD8;
    private static final int EOI = 0xD9;
    private static final int SOS = 0xDA;
    private static final int DQT = 0xDB;
    private static final int DHT = 0xC4;
    private static final int DRI = 0xDD;
    private static final int APP14 = 0xEE;
    private static final int APP0 = 0xE0;
    private static final int SOF0 = 0xC0;
    private static final int SOF1 = 0xC1;
    private static final int SOF2 = 0xC2;
    private static final int ERSTER_SOF = 0xC0;
    private static final int LETZTER_SOF = 0xCF;
    private static final int JPG_RESERVIERT = 0xC8;
    private static final int DAC = 0xCC;
    private static final int DHP = 0xDE;
    private static final int EXP = 0xDF;
    private static final int RST0 = 0xD0;
    private static final int RST7 = 0xD7;
    private static final int BIT_8 = 8;
    private static final int KOMPONENTEN_GRAU = 1;
    private static final int KOMPONENTEN_FARBE = 3;
    /** Genauigkeit, Hoehe, Breite, Komponentenzahl im Kopf des {@code SOF}. */
    private static final int SOF_KOPF = 6;
    private static final int SOF_JE_KOMPONENTE = 3;
    private static final int TABELLE_8_BIT = 65;
    private static final byte[] ADOBE = {'A', 'd', 'o', 'b', 'e'};
    /** "Adobe", Version, zwei Kennzeichen und das Umwandlungs-Byte. */
    private static final int ADOBE_LAENGE = 12;
    private static final int ADOBE_UMWANDLUNG = 11;
    private static final int STUECK = 65_536;
    /** Marker und Laenge des festen APP14 (4 Byte) mit seiner Nutzlast. */
    private static final int APP14_GESAMT = 4 + ADOBE_LAENGE;
    private static final int SOI_LAENGE = 2;
    private static final int EOI_LAENGE = 2;
    /** Platz fuer SOI, EOI und das feste APP14 neben dem uebernommenen Rumpf (der nie laenger als die Datei ist). */
    private static final int PUFFER_ZUSCHLAG = SOI_LAENGE + EOI_LAENGE + APP14_GESAMT;
    /** Die gewoehnlichen Komponentenkennungen 1, 2, 3: der Leser deutet sie mit und ohne JFIF als YCbCr. */
    private static final byte[] KENNUNG_YCBCR = {1, 2, 3};
    private static final byte[] JFIF = {'J', 'F', 'I', 'F', 0};
    /** Der Leser wertet ein APP0 nur ab dieser Nutzlastlaenge als JFIF-Kopf. */
    private static final int JFIF_MINDESTLAENGE = 14;

    private final byte[] b;
    private final Frist frist;
    /** Der Zwischenpuffer der Kernbytes; am Ende jedes Laufs, auch bei Ablehnung, mit 0 ueberschrieben (S-6). */
    private final byte[] puffer;
    private int laenge;
    private boolean sofGesehen;
    private boolean jfif;
    private final byte[] kennungen = new byte[KOMPONENTEN_FARBE];
    private int scans;
    private int breite;
    private int hoehe;
    private int komponenten;
    private int umwandlung = -1;
    private boolean adobeFalsch;
    private int schritte;

    private JpegPruefung(byte[] b, Frist frist) {
        this.b = b;
        this.frist = frist;
        this.puffer = new byte[b.length + PUFFER_ZUSCHLAG];
        this.laenge = SOI_LAENGE;
    }

    /**
     * Prueft die Datei und baut die Kernbytes.
     *
     * @throws DateiAbgelehnt M-23 bei Massen ausserhalb der Grenzen (vor jedem Dekodieren), sonst M-7
     */
    static Kernbild pruefen(byte[] b, Frist frist) throws DateiAbgelehnt {
        JpegPruefung p = new JpegPruefung(b, frist);
        try {
            return p.lauf();
        } finally {
            Arrays.fill(p.puffer, (byte) 0);
        }
    }

    private Kernbild lauf() throws DateiAbgelehnt {
        if (b.length < 3 || (b[0] & 0xFF) != FF || (b[1] & 0xFF) != SOI || (b[2] & 0xFF) != FF) {
            throw ungueltig();
        }
        int pos = 2;
        int abschnitte = 0;
        boolean ende = false;
        while (!ende) {
            frist.pruefen();
            int marker = markerBei(pos);
            if (++abschnitte > MAX_ABSCHNITTE) {
                throw ungueltig();
            }
            int danach = naechsteStelle(pos);
            if (marker == EOI) {
                ende = true;
            } else if (marker < ERSTER_SOF || marker >= RST0 && marker <= SOI) {
                throw ungueltig(); // reservierte Marker, TEM, RSTn ausserhalb der Daten, ein zweites SOI
            } else {
                pos = abschnitt(marker, danach);
            }
        }
        if (!sofGesehen || scans == 0 || komponenten == KOMPONENTEN_FARBE && (adobeFalsch || jfifMehrdeutig())) {
            throw ungueltig();
        }
        return new Kernbild(Kernbild.Art.JPEG, breite, hoehe, zusammensetzen());
    }

    /**
     * Bei drei Komponenten bestimmt ein JFIF-Kopf, wie der Leser die Farben deutet; die Kernbytes enthalten ihn nicht.
     * Wo er die Deutung aendern koennte, wird abgelehnt (D-20): JFIF zusammen mit einem Adobe-APP14 oder mit anderen
     * Komponentenkennungen als 1, 2, 3 (gemessen am JDK-Leser: Nur bei 1, 2, 3 liest er mit und ohne JFIF YCbCr; bei
     * allen anderen Kennungen ohne JFIF als RGB, mit JFIF als YCbCr).
     *
     * <p><b>Begruendung mit der Unterabtastung</b> (N-63 Nr. 2, N-66 Nr. 2, G-115): Zwei Messungen am Leser waren
     * scheinbar verschieden und stimmen beide. Mit der Abtastung 1x1 (keine Unterabtastung) liest der Leser ohne JFIF
     * alle Kennungen ausser 1, 2, 3 als RGB. Mit der Abtastung 4:2:0 liest er ohne JFIF nur die Kennungen R, G und B
     * als RGB. Die Deutung haengt also von der Unterabtastung ab. Darum genuegt es nicht, nur die Kennungen zu
     * vergleichen: Wo JFIF vorkommt und die Kennungen nicht 1, 2, 3 sind, wird abgelehnt, auch wenn ein JFIF-Kopf erst
     * nach dem Scan steht und der Leser ihn ignoriert (eine Ablehnung zu viel, kein Leck). Gemessen wurden 144
     * Faelle: Keine angenommene Datei wird aus dem Original und aus den Kernbytes verschieden gelesen. Wie oft die
     * Regel echte Dateien trifft, ist nicht gemessen (Probelauf B-2).
     */
    private boolean jfifMehrdeutig() {
        return jfif && (umwandlung >= 0 || !Arrays.equals(kennungen, KENNUNG_YCBCR));
    }

    /** Die Stelle des ersten Bytes ab {@code von}, das kein Fuellbyte {@code FF} ist (oder das Dateiende). */
    private int hinterFuellbytes(int von) {
        int q = von;
        while (q < b.length && (b[q] & 0xFF) == FF) {
            q++;
        }
        return q;
    }

    /** Der Marker an der Stelle {@code pos}: ein {@code FF}, beliebig viele Fuellbytes {@code FF}, dann das Byte. */
    private int markerBei(int pos) throws DateiAbgelehnt {
        if (pos >= b.length || (b[pos] & 0xFF) != FF) {
            throw ungueltig();
        }
        int q = hinterFuellbytes(pos + 1);
        if (q >= b.length) {
            throw ungueltig();
        }
        return b[q] & 0xFF;
    }

    /** Die Stelle hinter dem Markerbyte (hinter allen Fuellbytes) der Stelle {@code pos}. */
    private int naechsteStelle(int pos) {
        return hinterFuellbytes(pos + 1) + 1;
    }

    /** Behandelt einen Abschnitt mit Laengenfeld an {@code danach}; liefert die Stelle des naechsten Markers. */
    private int abschnitt(int marker, int danach) throws DateiAbgelehnt {
        if (danach + 2 > b.length) {
            throw ungueltig();
        }
        int laenge = u16(danach);
        if (laenge < 2 || danach + laenge > b.length) {
            throw ungueltig();
        }
        int nutzlast = danach + 2;
        int nutzlaenge = laenge - 2;
        int ende = danach + laenge;
        boolean sof = marker >= ERSTER_SOF && marker <= LETZTER_SOF && marker != DHT && marker != JPG_RESERVIERT
                && marker != DAC;
        if (sof) {
            kopf(marker, nutzlast, nutzlaenge);
            uebernehmen(marker, danach, ende);
            return ende;
        }
        if (marker == JPG_RESERVIERT || marker == DAC || marker == DHP || marker == EXP) {
            throw ungueltig(); // arithmetische und hierarchische Kodierung
        }
        if (marker == SOS) {
            return scan(danach, ende);
        }
        if (marker == DQT) {
            genauigkeitPruefen(nutzlast, nutzlaenge);
            uebernehmen(marker, danach, ende);
        } else if (marker == DHT || marker == DRI) {
            uebernehmen(marker, danach, ende);
        } else if (marker == APP14) {
            adobe(nutzlast, nutzlaenge);
        } else if (marker == APP0 && nutzlaenge >= JFIF_MINDESTLAENGE && beginntMit(b, nutzlast, JFIF)) {
            jfif = true;
        }
        return ende; // alle anderen Abschnitte (APPn, COM, DNL, ...) entfallen
    }

    /** Der {@code SOF}: genau einer, vor dem ersten {@code SOS}; Masse zuerst (M-23), dann die Variante. */
    private void kopf(int marker, int nutzlast, int nutzlaenge) throws DateiAbgelehnt {
        if (sofGesehen || scans > 0 || nutzlaenge < SOF_KOPF) {
            throw ungueltig();
        }
        int genauigkeit = b[nutzlast] & 0xFF;
        int h = u16(nutzlast + 1);
        int w = u16(nutzlast + 3);
        int n = b[nutzlast + 5] & 0xFF;
        if (h == 0 || w == 0) {
            throw ungueltig(); // Hoehe 0 hiesse DNL, Breite 0 gibt es nicht
        }
        Kernbild.masseAbpruefen(w, h);
        boolean unterstuetzt = marker == SOF0 || marker == SOF1 || marker == SOF2;
        boolean komponentenOk = n == KOMPONENTEN_GRAU || n == KOMPONENTEN_FARBE;
        if (!unterstuetzt || genauigkeit != BIT_8 || !komponentenOk || nutzlaenge != SOF_KOPF + SOF_JE_KOMPONENTE * n) {
            throw ungueltig();
        }
        sofGesehen = true;
        for (int i = 0; i < n && n == KOMPONENTEN_FARBE; i++) {
            kennungen[i] = b[nutzlast + SOF_KOPF + SOF_JE_KOMPONENTE * i];
        }
        breite = w;
        hoehe = h;
        komponenten = n;
    }

    /** Der {@code SOS}: Kopf und Entropiedaten bis zum naechsten echten Marker werden uebernommen. */
    private int scan(int danach, int ende) throws DateiAbgelehnt {
        if (!sofGesehen || ++scans > MAX_SCANS) {
            throw ungueltig();
        }
        uebernehmen(SOS, danach, ende);
        int p = ende;
        while (true) {
            if (++schritte % STUECK == 0) {
                frist.pruefen();
            }
            if (p >= b.length) {
                throw ungueltig(); // das Bild ist abgeschnitten: EOI fehlt
            }
            if ((b[p] & 0xFF) != FF) {
                p++;
                continue;
            }
            int q = hinterFuellbytes(p + 1);
            if (q >= b.length) {
                throw ungueltig();
            }
            int c = b[q] & 0xFF;
            if (c == 0 || c >= RST0 && c <= RST7) {
                p = q + 1; // ein gestopftes FF oder ein Neustart-Marker: gehoert zu den Daten
                continue;
            }
            schreibe(b, ende, p - ende);
            return p;
        }
    }

    /** Jede Quantisierungstabelle hat 8 Bit Genauigkeit (obere vier Bit des ersten Bytes 0, N-6 Nr. 1). */
    private void genauigkeitPruefen(int nutzlast, int nutzlaenge) throws DateiAbgelehnt {
        for (int o = 0; o < nutzlaenge; o += TABELLE_8_BIT) {
            if ((b[nutzlast + o] & 0xF0) != 0) {
                throw ungueltig();
            }
        }
    }

    /** Merkt sich den Adobe-Abschnitt: genau 12 Byte gibt das Umwandlungs-Byte, sonst gilt er als falsch (N-8). */
    private void adobe(int nutzlast, int nutzlaenge) {
        if (nutzlaenge < ADOBE.length) {
            return;
        }
        for (int i = 0; i < ADOBE.length; i++) {
            if (b[nutzlast + i] != ADOBE[i]) {
                return;
            }
        }
        if (nutzlaenge == ADOBE_LAENGE) {
            umwandlung = b[nutzlast + ADOBE_UMWANDLUNG] & 0xFF;
        } else {
            adobeFalsch = true;
        }
    }

    /** Kopiert Marker, Laenge und Nutzlast des Abschnitts in die Kernbytes. */
    private void uebernehmen(int marker, int danach, int ende) {
        puffer[laenge++] = (byte) FF;
        puffer[laenge++] = (byte) marker;
        schreibe(b, danach, ende - danach);
    }

    private void schreibe(byte[] quelle, int von, int anzahl) {
        System.arraycopy(quelle, von, puffer, laenge, anzahl);
        laenge += anzahl;
    }

    private static boolean beginntMit(byte[] quelle, int von, byte[] muster) {
        for (int i = 0; i < muster.length; i++) {
            if (quelle[von + i] != muster[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * SOI, bei drei Komponenten das feste APP14, der Rumpf, EOI. Der Rumpf steht schon hinter dem SOI im Puffer; das
     * APP14 ersetzt einen Adobe-Abschnitt von gleicher Groesse, der Rumpf rueckt also nur nach hinten.
     */
    private byte[] zusammensetzen() {
        puffer[0] = (byte) FF;
        puffer[1] = (byte) SOI;
        if (komponenten == KOMPONENTEN_FARBE && umwandlung >= 0) {
            System.arraycopy(puffer, SOI_LAENGE, puffer, SOI_LAENGE + APP14_GESAMT, laenge - SOI_LAENGE);
            int p = SOI_LAENGE;
            puffer[p++] = (byte) FF;
            puffer[p++] = (byte) APP14;
            puffer[p++] = 0;
            puffer[p++] = (byte) (ADOBE_LAENGE + 2);
            System.arraycopy(ADOBE, 0, puffer, p, ADOBE.length);
            Arrays.fill(puffer, p + ADOBE.length, p + ADOBE_UMWANDLUNG, (byte) 0); // Version und Kennzeichen
            puffer[p + ADOBE_UMWANDLUNG] = (byte) umwandlung;
            laenge += APP14_GESAMT;
        }
        puffer[laenge++] = (byte) FF;
        puffer[laenge++] = (byte) EOI;
        return Arrays.copyOf(puffer, laenge);
    }

    private int u16(int pos) {
        return (b[pos] & 0xFF) << 8 | b[pos + 1] & 0xFF;
    }

    private static DateiAbgelehnt ungueltig() {
        return new DateiAbgelehnt(Ablehnung.UNGUELTIG);
    }
}
