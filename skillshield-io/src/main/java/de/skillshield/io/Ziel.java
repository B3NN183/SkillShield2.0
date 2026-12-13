package de.skillshield.io;

import java.util.List;

/**
 * Ein geprueftes Ziel einer Ausgabedatei, undurchsichtig (datei-import-stufe1 5.1): der Pfad mit der Endung der Quelle
 * und ob die Zieldatei beim Pruefen schon bestand. {@code toString()} nennt weder Pfad noch Namen (D-11). Stuetzt
 * sich auf D-10 (Name, Endung, Ziel ungleich Quelle, Ersetzen nur nach Rueckfrage) und die Grenzen G-4 (Dateinamen
 * werden nicht geprueft), G-11 (Netzlaufwerke), G-12 (Zwischendatei) und G-13 (Dateisystemangaben).
 */
public final class Ziel {

    private final String pfad;
    private final boolean besteht;
    private final List<String> quellen;

    Ziel(String pfad, boolean besteht, List<String> quellen) {
        this.pfad = pfad;
        this.besteht = besteht;
        this.quellen = List.copyOf(quellen);
    }

    /** Die Pfade der Quellen der Sitzung, gegen die geprueft wurde; vor dem Ersetzen prueft die Schreibstelle neu. */
    List<String> quellen() {
        return quellen;
    }

    /** {@code true}, wenn die Zieldatei beim Pruefen schon bestand; dann ist eine Rueckfrage zum Ersetzen noetig. */
    public boolean besteht() {
        return besteht;
    }

    /** Der gepruefte, absolute Pfad; nur fuer die Schreibstelle. */
    String pfad() {
        return pfad;
    }

    @Override
    public String toString() {
        return "Ziel[besteht=" + besteht + "]";
    }
}
