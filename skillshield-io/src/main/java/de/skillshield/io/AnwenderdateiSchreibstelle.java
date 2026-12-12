package de.skillshield.io;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributes;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * Die einzige Stelle, die vom Anwender gewaehlte Ausgabedateien schreibt (datei-import-stufe1 OF-7, AK-50 bis AK-55,
 * AK-65, D-10, D-26; Plan A-2, "genau eine Schreibstelle je Zweck"). Sie liest keine Anwenderdateien, nur die
 * Eigenschaften des Ziels. {@code LeseStellenTest} haelt das am Quelltext fest.
 *
 * <p><b>Pruefen ({@link #pruefen}).</b> Der Name bekommt die verlangte Endung, wenn er keine hat; eine andere Endung
 * und jeder Verstoss gegen die Namensregel ergeben M-16. Besteht das Ziel, muss es eine normale Datei sein (kein
 * Ordner, Link, Geraet; ohne Linkverfolgung geprueft) und darf nicht schreibgeschuetzt sein (Windows-Attribut; es wird
 * nie geaendert), und es darf nicht dieselbe Datei sein wie eine der Quellen der Sitzung (Vergleich mit
 * {@code isSameFile}: Schreibweise, Kurzname, harte Verknuepfung, Verbindung und Link). Besteht das Ziel nicht, kann es
 * keine Quelle sein. Pruefen schreibt nie etwas.
 *
 * <p><b>Schreiben ({@link #schreiben}).</b> Ein neues Ziel wird nur mit {@code CREATE_NEW} und ohne Linkverfolgung
 * angelegt, geschrieben, auf den Datentraeger gesichert und geschlossen; entsteht die Datei zwischen Rueckfrage und
 * Schreiben, wird sie nicht ueberschrieben (M-17). Ein bestehendes Ziel wird nur nach Bestaetigung ersetzt: Die
 * Zwischendatei {@code skillshield-ausgabe-<16 Hex>.tmp} entsteht im Zielordner (angelegt wie oben), dann folgt
 * das Verschieben mit {@code ATOMIC_MOVE}. Es gibt kein Ausweichen ohne atomares Verschieben, keine Wiederholung und
 * kein Aufraeumen nach Namensmuster: Nur die eigene, in diesem Aufruf angelegte Datei wird im {@code finally}
 * geloescht, auch eine halb geschriebene neue Zieldatei, aber nie eine fremde. Jeder Fehler wird zu M-17, ohne Pfad,
 * Name und Ausnahmetext.
 *
 * <p><b>Bekannte Grenzen.</b> G-12: Stuerzt das Programm beim Ersetzen ab, kann die Zwischendatei im Zielordner
 * bleiben. G-13: Die Ausgabe traegt den Zeitpunkt des Speicherns und die Rechte des Zielordners. G-11: Auf einem
 * Netzlaufwerk schreibt das Betriebssystem. G-29 (neu in datei-import-stufe1 T-2): Das Schreibschutz-Attribut kennt
 * nur Windows; unter anderen Systemen entfaellt diese Pruefung, dort entscheidet das Betriebssystem beim Verschieben.
 * V-6: Kurznamen (8.3) sind nicht gemessen. Der Pfad oberhalb des Zielordners wird nicht geprueft. Die Pruefung gegen
 * die Quellen laeuft beim Pruefen und noch einmal unmittelbar vor dem Verschieben; zwischen beidem bleibt ein
 * winziges Fenster (G-17-artig).
 */
final class AnwenderdateiSchreibstelle {

    /** Die Schritte, an denen ein Test einen Fehler nachstellen kann. */
    enum Schritt {
        ANLEGEN, SCHREIBEN, SICHERN, ERSETZEN
    }

    /** Stoer-Haken: wird vor jedem Schritt gerufen und darf werfen; im Programm tut er nichts. */
    @FunctionalInterface
    interface Stoerung {
        void vor(Schritt schritt) throws IOException;
    }

    private static final int HEX_ZEICHEN = 16;

    /** Die Zufallsquelle der Zwischennamen; im Programm die einzige. */
    private static final SecureRandom STANDARD_ZUFALL = new SecureRandom();

    private final Stoerung stoerung;
    private final SecureRandom zufall;

    private AnwenderdateiSchreibstelle(Stoerung stoerung, SecureRandom zufall) {
        this.stoerung = stoerung;
        this.zufall = zufall;
    }

    /** Die Schreibstelle des Programms: leerer Stoer-Haken. */
    static AnwenderdateiSchreibstelle imProgramm() {
        return new AnwenderdateiSchreibstelle(schritt -> { }, STANDARD_ZUFALL);
    }

    /** Nur fuer Tests: Schreibstelle mit eigenem Stoer-Haken. */
    static AnwenderdateiSchreibstelle mitStoerung(Stoerung stoerung) {
        return new AnwenderdateiSchreibstelle(stoerung, STANDARD_ZUFALL);
    }

    /** Nur fuer Tests: Stoer-Haken und eigene Zufallsquelle, damit der Zwischenname vorhersehbar ist. */
    static AnwenderdateiSchreibstelle mitStoerungUndZufall(Stoerung stoerung, SecureRandom zufall) {
        return new AnwenderdateiSchreibstelle(stoerung, zufall);
    }

    /**
     * Prueft ein Ziel, ohne etwas zu schreiben.
     *
     * @param pfad    der vom Anwender gewaehlte Pfad
     * @param endung  die Endung der Quelle ohne Punkt
     * @param quellen die Pfade der Quellen der Sitzung (geladene Datei, Quelle der Rueckuebersetzung)
     * @return das gepruefte Ziel
     * @throws DateiAbgelehnt M-16
     */
    Ziel pruefen(String pfad, String endung, List<String> quellen) throws DateiAbgelehnt {
        if (pfad == null || pfad.isBlank()) {
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
        char letztes = pfad.charAt(pfad.length() - 1);
        if (letztes == '/' || letztes == '\\') {
            // ein Pfad auf einen Ordner: der Name ist leer
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
        Path ziel = zielpfad(pfad, endung);
        BasicFileAttributes art;
        try {
            art = attribute(ziel);
        } catch (NoSuchFileException e) {
            return new Ziel(ziel.toString(), false, quellen);
        } catch (IOException | RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
        if (!normaleDatei(art) || schreibgeschuetzt(ziel)) {
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
        keineQuelle(ziel, quellen);
        return new Ziel(ziel.toString(), true, quellen);
    }

    /** M-16, wenn das Ziel dieselbe Datei ist wie eine der Quellen. */
    private static void keineQuelle(Path ziel, List<String> quellen) throws DateiAbgelehnt {
        for (String quelle : quellen) {
            if (gleicheDatei(ziel, quelle)) {
                throw new DateiAbgelehnt(Ablehnung.ZIEL);
            }
        }
    }

    /**
     * Schreibt die Bytes ins gepruefte Ziel, vollstaendig oder gar nicht.
     *
     * @param ziel     das Ziel aus {@link #pruefen}
     * @param bytes    der vollstaendige neue Inhalt
     * @param ersetzen {@code true}, wenn der Anwender das Ersetzen einer bestehenden Datei bestaetigt hat
     * @throws DateiAbgelehnt M-17, oder M-16, wenn das bestehende Ziel inzwischen keine normale Datei mehr ist
     */
    void schreiben(Ziel ziel, byte[] bytes, boolean ersetzen) throws DateiAbgelehnt {
        if (ziel == null || bytes == null || (ziel.besteht() && !ersetzen)) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
        Path pfad;
        try {
            pfad = Path.of(ziel.pfad());
        } catch (InvalidPathException e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
        try {
            if (ziel.besteht()) {
                atomarErsetzen(pfad, bytes, ziel.quellen());
            } else {
                neuSchreiben(pfad, bytes);
            }
        } catch (IOException | RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
    }

    /** Ersetzen: Zwischendatei im Zielordner, dann atomar auf das Ziel; die eigene Zwischendatei bleibt nie liegen. */
    private void atomarErsetzen(Path ziel, byte[] bytes, List<String> quellen) throws IOException, DateiAbgelehnt {
        Path ordner = ziel.getParent();
        if (ordner == null) {
            throw new IOException();
        }
        Path zwischen = ordner.resolve("skillshield-ausgabe-" + HexFormat.of().formatHex(zufallsBytes()) + ".tmp");
        // Scheitert das Anlegen (etwa weil dort schon eine fremde Datei liegt), raeumt neuSchreiben nur auf, was es
        // selbst angelegt hat; das finally unten gilt erst fuer eine vollstaendig geschriebene eigene Zwischendatei.
        neuSchreiben(zwischen, bytes);
        boolean verschoben = false;
        try {
            stoerung.vor(Schritt.ERSETZEN);
            if (!normaleDatei(attribute(ziel))) {
                throw new DateiAbgelehnt(Ablehnung.ZIEL);
            }
            // zwischen Pruefung und Schreiben kann das Ziel gegen eine Quelle der Sitzung getauscht worden sein
            keineQuelle(ziel, quellen);
            Files.move(zwischen, ziel, StandardCopyOption.ATOMIC_MOVE);
            verschoben = true;
        } finally {
            if (!verschoben) {
                loeschen(zwischen);
            }
        }
    }

    /**
     * Legt die Datei neu an ({@code CREATE_NEW}, nur Schreiben, ohne Linkverfolgung), schreibt, sichert und schliesst.
     * Eine Datei, die schon besteht, wird nie angefasst und nie geloescht; scheitert etwas, nachdem diese Methode die
     * Datei angelegt hat, wird genau diese Datei wieder entfernt.
     */
    private void neuSchreiben(Path datei, byte[] bytes) throws IOException {
        stoerung.vor(Schritt.ANLEGEN);
        boolean angelegt = false;
        boolean fertig = false;
        Set<OpenOption> optionen = Set.of(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS);
        try {
            try (FileChannel kanal = FileChannel.open(datei, optionen)) {
                angelegt = true;
                stoerung.vor(Schritt.SCHREIBEN);
                ByteBuffer puffer = ByteBuffer.wrap(bytes);
                while (puffer.hasRemaining()) {
                    kanal.write(puffer);
                }
                stoerung.vor(Schritt.SICHERN);
                kanal.force(true);
            }
            fertig = true;
        } finally {
            if (angelegt && !fertig) {
                loeschen(datei);
            }
        }
    }

    /** Der absolute Zielpfad mit der verlangten Endung; M-16 bei ungueltigem Pfad, Namen oder anderer Endung. */
    private static Path zielpfad(String pfad, String endung) throws DateiAbgelehnt {
        try {
            Path absolut = Path.of(pfad).toAbsolutePath();
            Path name = absolut.getFileName();
            if (name == null) {
                throw new DateiAbgelehnt(Ablehnung.ZIEL);
            }
            return absolut.resolveSibling(Dateiname.mitEndung(name.toString(), endung));
        } catch (InvalidPathException | SecurityException e) {
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
    }

    /** {@code true}, wenn das Ziel dieselbe Datei ist wie die Quelle; eine fehlende Quelle ist nie dieselbe Datei. */
    private static boolean gleicheDatei(Path ziel, String quelle) throws DateiAbgelehnt {
        try {
            return Files.isSameFile(ziel, Path.of(quelle));
        } catch (NoSuchFileException e) {
            return false;
        } catch (IOException | RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
    }

    /** Das Schreibschutz-Attribut (Windows); wo es das nicht gibt, ist die Antwort "nein". */
    private static boolean schreibgeschuetzt(Path datei) throws DateiAbgelehnt {
        try {
            return Files.readAttributes(datei, DosFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isReadOnly();
        } catch (UnsupportedOperationException e) {
            return false;
        } catch (IOException | RuntimeException e) {
            throw new DateiAbgelehnt(Ablehnung.ZIEL);
        }
    }

    /** Eine Datei, aber kein Ordner, kein Link, kein Geraet, keine Pipe, kein Sonderfall (Kopie der Tresor-Regel). */
    private static boolean normaleDatei(BasicFileAttributes art) {
        return art.isRegularFile() && !art.isSymbolicLink() && !art.isDirectory() && !art.isOther();
    }

    private static BasicFileAttributes attribute(Path pfad) throws IOException {
        return Files.readAttributes(pfad, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    /** Loescht eine Datei, wenn sie da ist; ein Fehler wird verschluckt (die Meldung bleibt die des Ursprungs). */
    private static void loeschen(Path datei) {
        try {
            Files.deleteIfExists(datei);
        } catch (IOException | RuntimeException e) {
            // Bestleistung: ein Rest bleibt hoechstens als Teil des Ergebnisses liegen (G-12)
        }
    }

    private byte[] zufallsBytes() {
        byte[] bytes = new byte[HEX_ZEICHEN / 2];
        zufall.nextBytes(bytes);
        return bytes;
    }
}
