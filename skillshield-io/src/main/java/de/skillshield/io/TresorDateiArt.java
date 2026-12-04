package de.skillshield.io;

import java.nio.file.attribute.BasicFileAttributes;

/**
 * Die eine Regel, was beim Tresor ein "normaler Ordner" und eine "normale Datei" ist (tresor-grundlage T-5, Nachtrag
 * zu T-1, Punkt 2; AK-27). Lesestelle und Schreibstelle benutzen genau diese Regel, damit sie nie auseinanderlaufen;
 * die Klasse oeffnet nichts und fragt nichts ab, sie wertet nur eine fertige Attributauskunft aus.
 *
 * <p>Ein Verbindungspunkt (Windows) meldet ohne Linkverfolgung sowohl "Ordner" als auch "anderes"; deshalb zaehlt
 * {@code isDirectory} allein nicht. Links, Verbindungspunkte, Geraete, Pipen und sonstige Sonderdateien sind weder
 * normaler Ordner noch normale Datei: kein Zugriff, sichere Richtung.
 */
final class TresorDateiArt {

    private TresorDateiArt() {
    }

    /** Ein Ordner, aber kein Link, kein Verbindungspunkt und keine Sonderdatei. */
    static boolean istNormalerOrdner(BasicFileAttributes art) {
        return art.isDirectory() && !art.isOther() && !art.isSymbolicLink();
    }

    /** Eine Datei, aber kein Ordner, kein Link, kein Geraet, keine Pipe und kein Sonderfall. */
    static boolean istNormaleDatei(BasicFileAttributes art) {
        return art.isRegularFile() && !art.isSymbolicLink() && !art.isDirectory() && !art.isOther();
    }
}
