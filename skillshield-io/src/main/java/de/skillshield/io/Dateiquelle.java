package de.skillshield.io;

/**
 * Eine vom Anwender gewaehlte Quelldatei, undurchsichtig (datei-import-stufe1 5.1): Sie traegt den Pfad als
 * Zeichenkette und das Format. {@link #aus(String)} oeffnet nichts und fragt kein Dateisystem ab; es wertet nur den
 * Namen aus (D-17). {@code toString()} nennt weder Pfad noch Namen (D-11). Der Name wird nicht auf schuetzenswerte
 * Werte geprueft (G-4); eine Datei auf einem Netzlaufwerk ist nur ein Pfad, den das Betriebssystem bedient (G-11).
 */
public final class Dateiquelle {

    private final String pfad;
    private final String anzeigename;
    private final Dateiformat format;

    private Dateiquelle(String pfad, String anzeigename, Dateiformat format) {
        this.pfad = pfad;
        this.anzeigename = anzeigename;
        this.format = format;
    }

    /**
     * Prueft nur den Namen, ohne Dateizugriff: zuerst die Endung (M-1), dann die Namensregel (M-2); ein leerer Pfad
     * ist M-2. Ob die Datei besteht und eine normale Datei ist, prueft erst das Laden.
     *
     * @param pfad der vom Anwender gewaehlte Pfad
     * @throws DateiAbgelehnt M-1 oder M-2
     */
    public static Dateiquelle aus(String pfad) throws DateiAbgelehnt {
        if (pfad == null || pfad.isBlank()) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_LESBAR);
        }
        Dateiformat format = Dateiformat.ausDateiname(pfad)
                .orElseThrow(() -> new DateiAbgelehnt(Ablehnung.FORMAT));
        int ordner = Math.max(pfad.lastIndexOf('/'), pfad.lastIndexOf('\\'));
        String name = pfad.substring(ordner + 1);
        if (!Dateiname.zulaessig(name)) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_LESBAR);
        }
        return new Dateiquelle(pfad, name, format);
    }

    /** Das Format, bestimmt allein aus der Endung. */
    public Dateiformat format() {
        return format;
    }

    /** Der Dateiname ohne Ordner, nur fuer das Anzeigefeld der Oberflaeche (D-11). */
    public String anzeigename() {
        return anzeigename;
    }

    /** Der Pfad, wie der Anwender ihn gewaehlt hat; nur fuer die Lese- und Schreibstelle. */
    String pfad() {
        return pfad;
    }

    @Override
    public String toString() {
        return "Dateiquelle[format=" + format + "]";
    }
}
