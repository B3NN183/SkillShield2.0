package de.skillshield.io;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Set;

/**
 * Die einzige Schreibstelle des Produkts (tresor-grundlage T-5, Plan 1.7, Nachtraege zu T-1 Punkt 1, 9 und 10 und zu
 * T-4 Punkt 6; AK-10, AK-25 bis AK-28). Sie schreibt genau eine Datei, die Tresordatei, samt ihrer eigenen
 * Zwischendatei und dem eigenen Unterordner. Sie loescht nur Zwischendateien mit dem eigenen Namensmuster; es gibt
 * kein Netzwerk und keinen Ausweg ohne atomares Verschieben. {@code LeseStellenTest} haelt das am Quelltext fest.
 *
 * <h2>Ablauf von {@link #ersetzen(Path, byte[])}</h2>
 * <ol>
 * <li>Der Elternordner des Tresorordners (unter Windows {@code AppData\Local}) muss als normaler Ordner bestehen
 * (ohne Linkverfolgung); er wird nie angelegt.</li>
 * <li>Der Tresorordner (ohne Linkverfolgung): fehlt er, wird er einmalig angelegt (unter POSIX mit
 * {@code rwx------}); besteht er, ist aber kein normaler Ordner, gibt es eine Ausnahme und nichts ist veraendert.</li>
 * <li>Die Zieldatei (ohne Linkverfolgung): besteht sie, ist aber keine normale Datei, gibt es eine Ausnahme.</li>
 * <li>Reste frueherer Abstuerze werden entfernt: Eintraege, deren Name genau {@code skillshield-tresor.bin.} plus 16
 * Zeichen {@code 0}-{@code 9}/{@code a}-{@code f} plus {@code .neu} lautet und die normale Dateien sind, hoechstens
 * 16 je Durchgang; andere Dateien und Links bleiben unberuehrt. Fehler dabei werden verschluckt.</li>
 * <li>Zwischendatei mit Zufallsnamen {@code skillshield-tresor.bin.<16 hex>.neu} im selben Ordner, angelegt mit
 * {@code CREATE_NEW} ohne Linkverfolgung (unter POSIX mit {@code rw-------}; Windows erbt die Rechte des Ordners,
 * G-17). Der Inhalt wird in zwei Haelften geschrieben, auf den Datentraeger gesichert, die Datei geschlossen.</li>
 * <li>Das Verschieben der Zwischendatei auf das Ziel mit ATOMIC_MOVE. Nur bei einer {@link AccessDeniedException}
 * (gemessen: ein offener Lesestrom, schreibgeschuetztes Ziel) wird derselbe Vorgang mit derselben, vollstaendig
 * geschriebenen Zwischendatei wiederholt: Versuch 1, Warten, Versuch 2, Warten, Versuch 3; danach kein weiterer
 * Versuch, also hoechstens 3 Versuche und hoechstens 200 ms. Jede andere Ausnahme (ausdruecklich auch
 * {@link java.nio.file.AtomicMoveNotSupportedException} und jede allgemeine {@code FileSystemException}) beendet das
 * Speichern sofort. Es gibt keinen Ausweg ohne {@code ATOMIC_MOVE}.</li>
 * <li>Ein zweiter Aufraeumdurchgang wie in Schritt 4. Er ist Bestleistung: jeder Fehler wird verschluckt, und er
 * kann das Ergebnis nicht mehr aendern (die Methode wirft nach dem Verschieben nie).</li>
 * <li>{@code finally}: wurde die Zwischendatei dieses Aufrufs angelegt, aber nicht verschoben, wird sie geloescht
 * (nur der eigene Name dieses Aufrufs); ein Fehler dabei wird verschluckt.</li>
 * </ol>
 *
 * <p><b>Fehler.</b> Scheitert etwas bis einschliesslich des Verschiebens, wirft die Methode eine {@link IOException}
 * mit dem festen Text {@value #MELDUNG} (kein Pfad, kein Benutzername, kein Inhalt, keine weitergereichte Ursache);
 * die alte Datei bleibt unveraendert, die Zwischendatei wird entfernt. <b>Nach einem gelungenen Verschieben wirft die
 * Methode nie</b> (Nachtrag zu T-4, Punkt 6): Fehler im Aufraeumen danach werden verschluckt, damit ein Fehler
 * nicht "nicht gespeichert" meldet, obwohl die Datei schon den neuen Stand traegt.
 *
 * <p><b>Warte-Haken.</b> Das Warten zwischen den Versuchen laeuft ueber einen Haken, der als {@code final}-Feld ueber
 * einen paketinternen Weg in die Schreibstelle kommt; der Weg des Programms schlaeft fest 100 Millisekunden. Der
 * Haken bekommt nur die Nummer des gerade gescheiterten Versuchs. Wird der Faden unterbrochen, wird das
 * Unterbrechungs-Flag wiederhergestellt und das Speichern sofort beendet; wirft der Haken, loescht das
 * {@code finally} trotzdem die Zwischendatei.
 *
 * <p><b>Bekannte Grenzen (je ein Test {@code bekannteGrenze...} in {@code TresorSchreibstelleTest}).</b> G-15: Nach
 * einem harten Absturz kann eine Zwischendatei bis zum naechsten erfolgreichen Speichern liegen bleiben. G-16: Der
 * Pfad oberhalb des Elternordners wird nicht geprueft, und zwischen Pruefung und Oeffnen oder Verschieben kann
 * jemand mit Schreibrecht im Benutzerprofil einen Ordner austauschen. Wird der Tresorordner nach der Pruefung gegen
 * einen Verbindungspunkt getauscht, entsteht die Zwischendatei am Ziel des Punkts, eine dort liegende Tresordatei
 * wird ersetzt, und Reste mit dem Namensmuster werden dort geloescht; das setzt Schreibrecht im Benutzerprofil
 * voraus (wer das kann, handelt als der Benutzer) und betrifft nur Chiffrat. G-17: Unter Windows werden keine Rechte
 * gesetzt, die Datei erbt sie. G-18: Der Ordner wird nach dem Ersetzen nicht gesichert; bei einem Stromausfall gilt
 * der alte oder der neue Stand.
 *
 * <p><b>G-9 (gleichzeitige Programme).</b> Es gibt keine Sperre: Der Tresor liest die Datei vor dem Ersetzen neu,
 * ersetzt dann aber blind. Entsteht eine Tresordatei genau zwischen diesem letzten Lesen und dem Verschieben (ein
 * zweites Programm richtet im selben Augenblick ein, oder ein Netzlaufwerk meldet kurz "Datei nicht vorhanden"),
 * ersetzt das Verschieben einen ganzen vorhandenen Tresor durch den neuen. Betroffen ist die Verfuegbarkeit
 * (gemerkte Inhalte gehen verloren), nie die Vertraulichkeit.
 *
 * <p><b>Netzlaufwerk.</b> Liegt das Benutzerprofil auf einem Netzlaufwerk, kann eine Umbenennung beim Server gelingen,
 * waehrend der Rechner einen Fehler meldet. Dann lautet die Meldung "nicht gespeichert, altes Passwort gilt", obwohl
 * schon das neue gilt. Ausserdem koennen dort Administratoren und Sicherungen die verschluesselte Datei lesen (G-6).
 */
final class TresorSchreibstelle {

    /** Fester Text jeder Ausnahme dieser Klasse. */
    static final String MELDUNG = "Tresordatei";

    /** Das Muster der Zwischendateien: Anfang, 16 Zeichen Hex, Ende. */
    static final String ANFANG = TresorAblage.DATEINAME + ".";
    static final String ENDE = ".neu";
    static final int HEX_ZEICHEN = 16;

    /** Hoechstzahl der entfernten Reste je Aufraeumdurchgang. */
    static final int MAX_RESTE = 16;

    /** Hoechstzahl der Versuche des Verschiebens. */
    static final int MAX_VERSUCHE = 3;

    /** Wartezeit zwischen zwei Versuchen im Programm, Millisekunden. */
    static final int WARTEZEIT_MS = 100;

    /** Die Schritte, an denen ein Test einen Fehler nachstellen kann (Plan 1.7). */
    enum Schritt {
        ORDNER_ANLEGEN, ZWISCHENDATEI_ANLEGEN, ERSTE_HAELFTE, ZWEITE_HAELFTE, SICHERN, ERSETZEN, AUFRAEUMEN
    }

    /** Stoer-Haken: wird vor jedem Schritt gerufen und darf werfen; im Programm tut er nichts. */
    @FunctionalInterface
    interface Stoerung {
        void vor(Schritt schritt) throws IOException;
    }

    /** Warte-Haken: bekommt nur die Nummer des gescheiterten Versuchs; im Programm schlaeft er 100 Millisekunden. */
    @FunctionalInterface
    interface Wartehaken {
        void warten(int versuch) throws InterruptedException;
    }

    private final Stoerung stoerung;
    private final Wartehaken warten;
    private final SecureRandom zufall = new SecureRandom();

    private TresorSchreibstelle(Stoerung stoerung, Wartehaken warten) {
        this.stoerung = stoerung;
        this.warten = warten;
    }

    /** Die Schreibstelle des Programms: leerer Stoer-Haken, Warten durch Schlafen (100 Millisekunden). */
    static TresorSchreibstelle imProgramm() {
        return new TresorSchreibstelle(schritt -> { }, versuch -> Thread.sleep(WARTEZEIT_MS));
    }

    /** Nur fuer Tests: Schreibstelle mit eigenem Stoer- und Warte-Haken. */
    static TresorSchreibstelle mitHaken(Stoerung stoerung, Wartehaken warten) {
        return new TresorSchreibstelle(stoerung, warten);
    }

    /**
     * Ersetzt die Tresordatei im Ordner vollstaendig oder gar nicht (Ablauf siehe Klassenbeschreibung).
     *
     * @param ordner der Tresorordner; sein Elternordner muss bestehen
     * @param inhalt die vollstaendige neue Datei
     * @throws IOException mit dem festen Text {@value #MELDUNG}, wenn der alte Stand erhalten bleibt
     */
    void ersetzen(Path ordner, byte[] inhalt) throws IOException {
        Path zwischen = null;
        boolean angelegt = false;
        boolean verschoben = false;
        LoeschBudget budget = new LoeschBudget();
        try {
            if (ordner == null || inhalt == null || ordner.getParent() == null) {
                throw new IOException(MELDUNG);
            }
            if (!TresorDateiArt.istNormalerOrdner(attribute(ordner.getParent()))) {
                throw new IOException(MELDUNG);
            }
            ordnerVorbereiten(ordner);
            Path ziel = ordner.resolve(TresorAblage.DATEINAME);
            zielPruefen(ziel);
            aufraeumen(ordner, budget);
            zwischen = ordner.resolve(ANFANG + HexFormat.of().formatHex(zufallsBytes()) + ENDE);
            stoerung.vor(Schritt.ZWISCHENDATEI_ANLEGEN);
            try (FileChannel kanal = anlegen(zwischen)) {
                angelegt = true;
                int haelfte = inhalt.length / 2;
                stoerung.vor(Schritt.ERSTE_HAELFTE);
                schreiben(kanal, ByteBuffer.wrap(inhalt, 0, haelfte));
                stoerung.vor(Schritt.ZWEITE_HAELFTE);
                schreiben(kanal, ByteBuffer.wrap(inhalt, haelfte, inhalt.length - haelfte));
                stoerung.vor(Schritt.SICHERN);
                kanal.force(true);
            }
            verschieben(zwischen, ziel);
            verschoben = true;
        } catch (IOException | RuntimeException e) {
            throw new IOException(MELDUNG);
        } finally {
            if (angelegt && !verschoben) {
                loeschen(zwischen);
            }
        }
        aufraeumen(ordner, budget);
    }

    /** Legt den Tresorordner an, wenn er fehlt; ein vorhandener muss ein normaler Ordner sein. */
    private void ordnerVorbereiten(Path ordner) throws IOException {
        try {
            if (!TresorDateiArt.istNormalerOrdner(attribute(ordner))) {
                throw new IOException(MELDUNG);
            }
        } catch (NoSuchFileException e) {
            stoerung.vor(Schritt.ORDNER_ANLEGEN);
            Files.createDirectory(ordner, rechte(ordner, "rwx------"));
        }
    }

    /** Die Zieldatei darf fehlen; besteht sie, muss sie eine normale Datei sein. */
    private static void zielPruefen(Path ziel) throws IOException {
        try {
            if (!TresorDateiArt.istNormaleDatei(attribute(ziel))) {
                throw new IOException(MELDUNG);
            }
        } catch (NoSuchFileException e) {
            // fehlt: erlaubt, das Ersetzen legt sie an
        }
    }

    /** Legt die Zwischendatei neu an: {@code CREATE_NEW}, {@code WRITE}, ohne Linkverfolgung. */
    private static FileChannel anlegen(Path zwischen) throws IOException {
        Set<OpenOption> optionen = Set.of(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS);
        return FileChannel.open(zwischen, optionen, rechte(zwischen, "rw-------"));
    }

    private static void schreiben(FileChannel kanal, ByteBuffer puffer) throws IOException {
        while (puffer.hasRemaining()) {
            kanal.write(puffer);
        }
    }

    /**
     * Das atomare Verschieben mit der Wiederholregel: nur bei {@link AccessDeniedException} und nur derselbe Vorgang
     * mit derselben Zwischendatei, hoechstens {@value #MAX_VERSUCHE} Versuche, dazwischen der Warte-Haken.
     */
    private void verschieben(Path zwischen, Path ziel) throws IOException {
        for (int versuch = 1; ; versuch++) {
            try {
                stoerung.vor(Schritt.ERSETZEN);
                Files.move(zwischen, ziel, StandardCopyOption.ATOMIC_MOVE);
                return;
            } catch (AccessDeniedException e) {
                if (versuch >= MAX_VERSUCHE) {
                    throw new IOException(MELDUNG);
                }
            }
            try {
                warten.warten(versuch);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(MELDUNG);
            }
        }
    }

    /**
     * Aufraeumen vor und nach dem Schreiben: Bestleistung, jeder Fehler wird verschluckt (Plan 1.7, Schritt 4; nach dem
     * Verschieben wirft die Methode nie, Nachtrag zu T-4, Punkt 6).
     */
    private void aufraeumen(Path ordner, LoeschBudget budget) {
        try {
            stoerung.vor(Schritt.AUFRAEUMEN);
            resteEntfernen(ordner, budget);
        } catch (IOException | RuntimeException e) {
            // Bestleistung: ein Rest, der bleibt, ist nur Chiffrat und wird beim naechsten Speichern erneut versucht
        }
    }

    /** Wie viele Loeschversuche dem ganzen Aufruf noch bleiben (beide Aufraeumdurchgaenge zusammen). */
    private static final class LoeschBudget {
        private int uebrig = MAX_RESTE;

        boolean erschoepft() {
            return uebrig <= 0;
        }

        void verbrauchen() {
            uebrig--;
        }
    }

    /**
     * Entfernt normale Dateien mit genau dem eigenen Namensmuster, solange das Budget reicht; jeder Loeschversuch
     * verbraucht davon eines (hoechstens {@value #MAX_RESTE} je Aufruf).
     */
    private static void resteEntfernen(Path ordner, LoeschBudget budget) throws IOException {
        try (DirectoryStream<Path> eintraege = Files.newDirectoryStream(ordner)) {
            for (Path eintrag : eintraege) {
                if (budget.erschoepft()) {
                    return;
                }
                if (istZwischendateiname(eintrag.getFileName().toString())
                        && TresorDateiArt.istNormaleDatei(attribute(eintrag))) {
                    budget.verbrauchen();
                    loeschen(eintrag);
                }
            }
        }
    }

    /** Genau {@code skillshield-tresor.bin.} plus 16 Zeichen 0-9/a-f plus {@code .neu}; ohne regulaeren Ausdruck. */
    static boolean istZwischendateiname(String name) {
        if (name.length() != ANFANG.length() + HEX_ZEICHEN + ENDE.length() || !name.startsWith(ANFANG)
                || !name.endsWith(ENDE)) {
            return false;
        }
        for (int i = ANFANG.length(); i < ANFANG.length() + HEX_ZEICHEN; i++) {
            char c = name.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                return false;
            }
        }
        return true;
    }

    /** Loescht eine Datei, wenn sie da ist; ein Fehler wird verschluckt. */
    private static void loeschen(Path datei) {
        try {
            Files.deleteIfExists(datei);
        } catch (IOException | RuntimeException e) {
            // Bestleistung: der Rest ist nur Chiffrat und wird beim naechsten Speichern entfernt
        }
    }

    private byte[] zufallsBytes() {
        byte[] bytes = new byte[HEX_ZEICHEN / 2];
        zufall.nextBytes(bytes);
        return bytes;
    }

    /** Unter POSIX die Rechte; sonst keine Angabe (die Datei erbt die Rechte des Ordners). */
    private static FileAttribute<?>[] rechte(Path pfad, String muster) {
        if (pfad.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            FileAttribute<?> recht = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(muster));
            return new FileAttribute<?>[] {recht};
        }
        return new FileAttribute<?>[0];
    }

    private static BasicFileAttributes attribute(Path pfad) throws IOException {
        return Files.readAttributes(pfad, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }
}
