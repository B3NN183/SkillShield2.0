package de.skillshield.io;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Optional;

/**
 * Die einzige Stelle, die die Tresordatei liest (tresor-grundlage T-5, Plan 1.7; AK-9, AK-10, AK-23, AK-27, AK-28).
 * Neben {@code ProfilDatei} ist sie die einzige Klasse des Produkts, die eine Datei zum Lesen oeffnet;
 * {@code LeseStellenTest} haelt das am Quelltext fest. Sie schreibt, legt an, loescht und benennt nie etwas.
 *
 * <p>Ablauf von {@link #lesen(Path)}: Der Ordner wird ohne Linkverfolgung geprueft (fehlt er, gibt es keinen
 * Tresor; ein Link, ein Verbindungspunkt oder eine Sonderdatei ist kein normaler Ordner und fuehrt zur Ausnahme),
 * ebenso die Datei (fehlt sie: leer; keine normale Datei: Ausnahme; mehr als {@value #MAX_DATEI} Byte: Ausnahme,
 * ohne sie zu oeffnen). Dann wird sie ohne Linkverfolgung geoeffnet und es werden nie mehr als {@value #MAX_LESEN}
 * Byte gelesen, auch wenn die Datei zwischen Pruefung und Lesen waechst. Der Strom wird immer geschlossen, bevor die
 * Methode zurueckkehrt (try-with-resources), damit ein spaeteres Ersetzen der Datei nicht an einem offenen Handle
 * des eigenen Prozesses scheitert (Nachtrag zu T-1, Punkt 1).
 *
 * <p>Jede {@link IOException}, {@link SecurityException} und {@link RuntimeException} wird zu einer
 * {@link IOException} mit dem festen Text {@value #MELDUNG}: kein Pfad, kein Benutzername, kein Inhalt, keine
 * weitergereichte Ursache. Der Inhalt der Datei wird hier nicht gedeutet; Pruefung und Entschluesselung sind Sache
 * des Tresors.
 */
final class TresorLesestelle {

    /** Groesste zulaessige Datei: 1 MiB plus 1 KiB (Plan 1.2, D-7). */
    static final int MAX_DATEI = 1_049_600;

    /** Hoechstzahl der gelesenen Byte: die Grenze plus eins, damit "zu gross" erkannt wird. */
    static final int MAX_LESEN = MAX_DATEI + 1;

    /** Fester Text jeder Ausnahme dieser Klasse. */
    static final String MELDUNG = "Tresordatei";

    /** Oeffnet die Datei zum Lesen; im Test ersetzbar (Zaehler, Nachweis "nicht geoeffnet"). */
    @FunctionalInterface
    interface Oeffner {
        InputStream oeffnen(Path datei) throws IOException;
    }

    private TresorLesestelle() {
    }

    /**
     * Liest die Tresordatei im Ordner.
     *
     * @param ordner der Ordner, in dem die Datei liegen soll
     * @return die Bytes der Datei (hoechstens {@value #MAX_DATEI}); leer, wenn der Ordner oder die Datei fehlt
     * @throws IOException mit dem festen Text {@value #MELDUNG}, wenn der Ordner oder die Datei kein normaler
     *         Ordner bzw. keine normale Datei ist, die Datei zu gross ist oder das Lesen scheitert
     */
    static Optional<byte[]> lesen(Path ordner) throws IOException {
        return lesen(ordner, TresorLesestelle::oeffnen);
    }

    /** Der Ablauf mit ersetzbarem Oeffner. */
    static Optional<byte[]> lesen(Path ordner, Oeffner oeffner) throws IOException {
        try {
            BasicFileAttributes ordnerArt;
            try {
                ordnerArt = attribute(ordner);
            } catch (NoSuchFileException e) {
                return Optional.empty();
            }
            if (!TresorDateiArt.istNormalerOrdner(ordnerArt)) {
                throw new IOException(MELDUNG);
            }
            Path datei = ordner.resolve(TresorAblage.DATEINAME);
            BasicFileAttributes dateiArt;
            try {
                dateiArt = attribute(datei);
            } catch (NoSuchFileException e) {
                return Optional.empty();
            }
            if (!TresorDateiArt.istNormaleDatei(dateiArt) || dateiArt.size() > MAX_DATEI) {
                throw new IOException(MELDUNG);
            }
            try (InputStream strom = oeffner.oeffnen(datei)) {
                return Optional.of(lesen(strom));
            }
        } catch (IOException | RuntimeException e) {
            throw new IOException(MELDUNG);
        }
    }

    /**
     * Liest hoechstens {@value #MAX_LESEN} Byte aus dem Strom; ein Strom mit mehr Bytes fuehrt zur Ausnahme, der Rest
     * wird nie gelesen. Schliesst den Strom nicht. Fuer Tests mit einem Strom ohne Ende (AK-23).
     */
    static byte[] lesen(InputStream strom) throws IOException {
        byte[] daten = strom.readNBytes(MAX_LESEN);
        if (daten.length > MAX_DATEI) {
            throw new IOException(MELDUNG);
        }
        return daten;
    }

    private static BasicFileAttributes attribute(Path pfad) throws IOException {
        return Files.readAttributes(pfad, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    private static InputStream oeffnen(Path datei) throws IOException {
        return Files.newInputStream(datei, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
    }
}
