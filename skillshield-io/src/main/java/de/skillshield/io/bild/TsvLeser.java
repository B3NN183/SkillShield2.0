package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.util.Arrays;

/**
 * Liest die TSV-Ausgabe von Tesseract (datei-import-screenshots N-15 Nr. 6, D-23): rein, ohne Bibliothek, linear, ohne
 * regulaeren Ausdruck. Die Ausgabe hat keine Kopfzeile; jede Zeile hat genau zwoelf durch Tabulator getrennte Felder:
 * Stufe, Seite, Block, Absatz, Zeile, Wort, links, oben, Breite, Hoehe, Sicherheit, Text. Nur Zeilen der Stufe 5 sind
 * Woerter; Zeilen der Stufen 1 bis 4 werden auf Feldzahl und Stufe geprueft und sonst uebergangen, ebenso Woerter ohne
 * Text oder nur mit Leerraum. Jede Zeile mit anderem Aufbau ist M-27. Das Ergebnis traegt nie den Text der Woerter.
 *
 * <p>Die Sicherheit steht als Kommazahl mit Punkt ({@code 59.99}); sie wird abgerundet, damit {@code 59.99} unsicher
 * (unter 60) und {@code 60.00} sicher bleibt. Ein negativer Wert zaehlt als 0 (zur sicheren Seite). Die Zeilennummer
 * ist laufend: Sie steigt, wenn sich Block, Absatz oder Zeile gegenueber dem Wort davor aendern (die Zeilenspalte
 * allein ist nur je Absatz eindeutig; A-T8-3). Grenzen: G-102 (die Schwelle 60 ist eine Festlegung; ein falsch
 * gelesenes Wort kann mit hoher Sicherheit gelesen sein) und G-103 (die Reihenfolge der Woerter folgt der Erkennung).
 */
final class TsvLeser {

    /** Anzahl der Felder je Zeile. */
    static final int FELDER = 12;

    private static final int STUFE_WORT = 5;
    private static final int STUFE_KLEINSTE = 1;
    private static final int FELD_STUFE = 0;
    private static final int FELD_BLOCK = 2;
    private static final int FELD_ABSATZ = 3;
    private static final int FELD_ZEILE = 4;
    private static final int FELD_SICHERHEIT = 10;
    private static final int FELD_TEXT = 11;
    private static final int MAX_ZIFFERN = 9;
    private static final int MAX_NACHKOMMA_ZIFFERN = 12;
    private static final int MAX_SICHERHEIT = 100;
    private static final int ZEHN = 10;
    private static final int ANFANGSGROESSE = 64;
    private static final char TAB = '\t';
    private static final char ZEILENENDE = '\n';
    private static final char WAGENRUECKLAUF = '\r';
    private static final char PUNKT = '.';
    private static final char MINUS = '-';

    /**
     * Die Woerter einer Seite: Sicherheit und laufende Zeilennummer je Wort.
     *
     * @param sicherheit 0 bis 100, abgerundet
     * @param zeile laufende Zeilennummer ab 0
     */
    record Woerter(int[] sicherheit, int[] zeile) { }

    private TsvLeser() { }

    /**
     * Liest die TSV-Ausgabe.
     *
     * @throws DateiAbgelehnt M-27, wenn eine Zeile nicht den erwarteten Aufbau hat
     */
    static Woerter lesen(String tsv) throws DateiAbgelehnt {
        int[] sicherheit = new int[ANFANGSGROESSE];
        int[] zeile = new int[ANFANGSGROESSE];
        int anzahl = 0;
        int laufend = -1;
        int[] letzte = {-1, -1, -1};
        int start = 0;
        int laenge = tsv.length();
        while (start < laenge) {
            int ende = tsv.indexOf(ZEILENENDE, start);
            if (ende < 0) {
                ende = laenge;
            }
            int bis = ende > start && tsv.charAt(ende - 1) == WAGENRUECKLAUF ? ende - 1 : ende;
            int[] f = felder(tsv, start, bis);
            int stufe = ganzzahl(tsv, f[FELD_STUFE], f[FELD_STUFE + 1] - 1);
            if (stufe < STUFE_KLEINSTE || stufe > STUFE_WORT) {
                throw fehler();
            }
            if (stufe == STUFE_WORT) {
                int[] kennung = {ganzzahl(tsv, f[FELD_BLOCK], f[FELD_BLOCK + 1] - 1),
                    ganzzahl(tsv, f[FELD_ABSATZ], f[FELD_ABSATZ + 1] - 1),
                    ganzzahl(tsv, f[FELD_ZEILE], f[FELD_ZEILE + 1] - 1)};
                int konf = sicherheit(tsv, f[FELD_SICHERHEIT], f[FELD_SICHERHEIT + 1] - 1);
                if (kennung[0] < 0 || kennung[1] < 0 || kennung[2] < 0) {
                    throw fehler();
                }
                if (!nurLeerraum(tsv, f[FELD_TEXT], bis)) {
                    if (!Arrays.equals(kennung, letzte)) {
                        laufend++;
                        letzte = kennung;
                    }
                    if (anzahl == sicherheit.length) {
                        sicherheit = Arrays.copyOf(sicherheit, anzahl * 2);
                        zeile = Arrays.copyOf(zeile, anzahl * 2);
                    }
                    sicherheit[anzahl] = konf;
                    zeile[anzahl] = laufend;
                    anzahl++;
                }
            }
            start = ende + 1;
        }
        return new Woerter(Arrays.copyOf(sicherheit, anzahl), Arrays.copyOf(zeile, anzahl));
    }

    /** Ob {@code [von, bis)} leer ist oder nur Leerraum enthaelt (ein solches Wort zaehlt nicht). */
    private static boolean nurLeerraum(String t, int von, int bis) {
        for (int i = von; i < bis; i++) {
            if (!Character.isWhitespace(t.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static DateiAbgelehnt fehler() {
        return new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER);
    }

    /**
     * Die Anfaenge der zwoelf Felder einer Zeile {@code [start, bis)}; der letzte Eintrag ist {@code bis + 1}, damit
     * Feld {@code i} immer bis {@code f[i + 1] - 1} reicht. Eine Zeile ohne genau elf Tabulatoren ist M-27.
     */
    private static int[] felder(String t, int start, int bis) throws DateiAbgelehnt {
        int[] f = new int[FELDER + 1];
        int n = 0;
        f[n++] = start;
        for (int i = start; i < bis; i++) {
            if (t.charAt(i) == TAB) {
                if (n >= FELDER) {
                    throw fehler();
                }
                f[n++] = i + 1;
            }
        }
        if (n != FELDER) {
            throw fehler();
        }
        f[FELDER] = bis + 1;
        return f;
    }

    /** Eine Ganzzahl aus Ziffern in {@code [von, bis)}; -1, wenn das Feld leer, zu lang oder keine Ziffernfolge ist. */
    private static int ganzzahl(String t, int von, int bis) {
        int laenge = bis - von;
        if (laenge < 1 || laenge > MAX_ZIFFERN) {
            return -1;
        }
        int wert = 0;
        for (int i = von; i < bis; i++) {
            char c = t.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            wert = wert * ZEHN + (c - '0');
        }
        return wert;
    }

    /** Die Sicherheit aus {@code [von, bis)}: ganzzahliger Teil, abgerundet; negativ ergibt 0; ueber 100 ist M-27. */
    private static int sicherheit(String t, int von, int bis) throws DateiAbgelehnt {
        int i = von;
        boolean negativ = i < bis && t.charAt(i) == MINUS;
        if (negativ) {
            i++;
        }
        int ganzEnde = i;
        while (ganzEnde < bis && t.charAt(ganzEnde) != PUNKT) {
            ganzEnde++;
        }
        int ganz = ganzzahl(t, i, ganzEnde);
        if (ganz < 0) {
            throw fehler();
        }
        if (ganzEnde < bis) {
            int nachkomma = bis - ganzEnde - 1;
            if (nachkomma < 1 || nachkomma > MAX_NACHKOMMA_ZIFFERN) {
                throw fehler();
            }
            for (int k = ganzEnde + 1; k < bis; k++) {
                char c = t.charAt(k);
                if (c < '0' || c > '9') {
                    throw fehler();
                }
            }
        }
        if (negativ) {
            return 0;
        }
        if (ganz > MAX_SICHERHEIT) {
            throw fehler();
        }
        return ganz;
    }
}
