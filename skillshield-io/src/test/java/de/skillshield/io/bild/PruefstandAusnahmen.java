package de.skillshield.io.bild;

import java.util.Map;

/**
 * Die benannten Ausnahmen des eingefrorenen Pruefstands {@code BoeseBilder} (datei-import-screenshots N-64): Dateien,
 * die dem Plan widersprechen. Der Pruefstand wird nie geaendert; das Produkt folgt dem Plan. Eine einzige Stelle fuer
 * alle Tests, die den Pruefstand durchlaufen. Kommt eine weitere Datei hinzu, ist das ein Befund an die Hauptsitzung.
 */
final class PruefstandAusnahmen {

    /**
     * Name der Datei und die Meldung, die der Plan verlangt: {@code jpeg-exif-drehung-90} ist ein gueltiges Bild mit
     * der Hoehe 16, laut AK-9 und D-20 aber unter der kleinsten Kante von 20 Pixeln (M-23).
     */
    static final Map<String, String> WIDERSPRUCH_ZUM_PLAN = Map.of("jpeg-exif-drehung-90", "M-23");

    private PruefstandAusnahmen() { }
}
