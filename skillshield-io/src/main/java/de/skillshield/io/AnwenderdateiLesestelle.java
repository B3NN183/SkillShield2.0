package de.skillshield.io;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * Die einzige Stelle, die vom Anwender gewaehlte Dateien liest (datei-import-stufe1 OF-9, AK-2, AK-3, AK-48, AK-65;
 * Plan A-2). Neben den beiden Lesestellen fuer Profil und Tresor ist sie die dritte Klasse des Produkts, die eine
 * Datei zum Lesen oeffnet. Sie hat keine Schreib-API: sie schreibt, loescht, legt an und benennt nie etwas.
 * {@code LeseStellenTest} haelt das am Quelltext fest.
 *
 * <p><b>Ablauf von {@link #lesen(String, int)}</b> (jeder Fehler ist ein {@link DateiAbgelehnt} mit festem Wert, nie
 * mit Pfad, Name, Inhalt oder Ausnahmetext):
 * <ol>
 * <li>Die Attribute der Datei, ohne Linkverfolgung. Eine Datei, die fehlt oder nicht lesbar ist, eine nicht normale
 * Datei (Ordner, symbolischer Link, Verbindungspunkt, Geraet, Pipe) und ein ungueltiger Pfad ergeben M-2; eine
 * normale Datei ueber der Grenze ergibt M-4, ohne dass sie geoeffnet wird.</li>
 * <li>Oeffnen nur mit {@code READ}, ohne Linkverfolgung; gelesen werden nie mehr als Grenze plus ein Byte. Mehr als
 * die Grenze ergibt M-4. Der Strom ist geschlossen, bevor die Methode zurueckkehrt (try-with-resources): Direkt danach
 * laesst sich die Quelldatei loeschen oder verschieben.</li>
 * <li>Die Attribute noch einmal: weiterhin eine normale Datei, die Groesse gleich der Zahl der gelesenen Byte und die
 * Aenderungszeit unveraendert, sonst M-2 (wurde die Datei waehrend des Lesens ausgetauscht oder veraendert).</li>
 * </ol>
 *
 * <p><b>Bekannte Grenzen.</b> G-17: Mehr als diese Pruefung vor und nach dem Lesen gibt das JDK ohne Bibliothek nicht
 * her; wird die Quelle zwischen Auswahl und Oeffnen ausgetauscht, gilt, was beim Oeffnen gelesen wurde. G-11: Eine
 * Datei auf einem Netzlaufwerk liest das Betriebssystem. V-6: Eine harte Verknuepfung ist als Quelle nicht von einer
 * normalen Datei zu unterscheiden (die Attribute melden "normale Datei"); sie wird wie eine normale Datei gelesen,
 * AK-2 ist dafuer nicht erfuellbar. Als Ziel greift die Pruefung auf dieselbe Datei in der Schreibstelle. Diese
 * Grenze heisst G-27 (neu in datei-import-stufe1 T-2; die Nummer gibt es auch im Feature personennamen-erkennung).
 */
final class AnwenderdateiLesestelle {

    private AnwenderdateiLesestelle() {
    }

    /**
     * Liest die Datei vollstaendig, hoechstens {@code grenze} Byte.
     *
     * @param pfad   der Pfad der Quelldatei
     * @param grenze die groesste zulaessige Zahl Byte
     * @return die Bytes der Datei (hoechstens {@code grenze}, auch 0)
     * @throws DateiAbgelehnt M-2 oder M-4
     */
    static byte[] lesen(String pfad, int grenze) throws DateiAbgelehnt {
        try {
            Path datei = Path.of(pfad);
            BasicFileAttributes vorher = attribute(datei);
            if (!normaleDatei(vorher)) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_LESBAR);
            }
            if (vorher.size() > grenze) {
                throw new DateiAbgelehnt(Ablehnung.ZU_GROSS);
            }
            byte[] daten;
            try (InputStream strom = Files.newInputStream(datei, StandardOpenOption.READ,
                    LinkOption.NOFOLLOW_LINKS)) {
                daten = strom.readNBytes(grenze + 1);
            }
            if (daten.length > grenze) {
                throw new DateiAbgelehnt(Ablehnung.ZU_GROSS);
            }
            BasicFileAttributes nachher = attribute(datei);
            if (!unveraendert(vorher, nachher, daten.length)) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_LESBAR);
            }
            return daten;
        } catch (IOException | RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_LESBAR);
        }
    }

    /**
     * Die Nachpruefung nach dem Lesen (G-17): Die Datei ist weiterhin eine normale Datei, ihre Groesse ist gleich der
     * Zahl der gelesenen Byte und ihre Aenderungszeit ist gleich der vor dem Lesen.
     */
    static boolean unveraendert(BasicFileAttributes vorher, BasicFileAttributes nachher, int gelesen) {
        return normaleDatei(nachher) && nachher.size() == gelesen
                && nachher.lastModifiedTime().equals(vorher.lastModifiedTime());
    }

    /**
     * Liest hoechstens {@code grenze} plus ein Byte aus dem Strom (AK-3, Test mit einem Strom ohne Ende); mehr
     * als die Grenze ergibt M-4, der Rest wird nie gelesen. Schliesst den Strom nicht.
     *
     * @throws DateiAbgelehnt M-2 bei einem Lesefehler, M-4 bei mehr als {@code grenze} Byte
     */
    static byte[] lesen(InputStream strom, int grenze) throws DateiAbgelehnt {
        byte[] daten;
        try {
            daten = strom.readNBytes(grenze + 1);
        } catch (IOException | RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_LESBAR);
        }
        if (daten.length > grenze) {
            throw new DateiAbgelehnt(Ablehnung.ZU_GROSS);
        }
        return daten;
    }

    /** Eine Datei, aber kein Ordner, kein Link, kein Geraet, keine Pipe, kein Sonderfall (Kopie der Tresor-Regel). */
    private static boolean normaleDatei(BasicFileAttributes art) {
        return art.isRegularFile() && !art.isSymbolicLink() && !art.isDirectory() && !art.isOther();
    }

    private static BasicFileAttributes attribute(Path pfad) throws IOException {
        return Files.readAttributes(pfad, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }
}
