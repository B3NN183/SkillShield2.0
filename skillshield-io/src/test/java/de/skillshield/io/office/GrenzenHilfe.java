package de.skillshield.io.office;

/**
 * Hilfen der Tests fuer Einheitsgrenzen im Gesamttext (datei-import-stufe1 T-7): Die Abfragen standen bis T-6 im
 * Produkt, wurden dort aber nur von Tests benutzt; sie liegen jetzt hier. Der Gesamttext ist eine Zeile je Einheit,
 * ein Zeilenumbruch im Gesamttext ist also genau eine Einheitsgrenze (AK-36, D-20).
 */
public final class GrenzenHilfe {

    private GrenzenHilfe() {
    }

    /** Der Anfang der Einheit {@code i} im Gesamttext. */
    public static int einheitAnfang(Auszug a, int i) {
        int pos = 0;
        for (int k = 0; k < i; k++) {
            pos += a.einheiten().get(k).text().length() + 1;
        }
        return pos;
    }

    /** Ob der Bereich {@code [start, ende)} des Gesamttextes einen Zeilenumbruch, also eine Grenze, enthaelt. */
    public static boolean ueberEinheitsgrenze(String gesamttext, int start, int ende) {
        if (start < 0 || ende <= start || ende > gesamttext.length()) {
            return false;
        }
        return gesamttext.substring(start, ende).indexOf('\n') >= 0;
    }
}
