package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Texterkennung;
import java.awt.image.BufferedImage;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Die Fassade des Pakets {@code de.skillshield.io.bild} (datei-import-screenshots D-24, D-25, N-61, N-73, N-74;
 * Grenzen G-72, G-116). Sie fuehrt Vorpruefung, Dekodieren, Graustufen, Texterkennung, Bereinigung und Einordnung in
 * einem eigenen Daemon-Faden aus und wartet hoechstens bis zur Frist (60 Sekunden ab Beginn) plus zwei Sekunden. Im
 * Faden wird jedes {@link Throwable} gefangen: {@link Frist.Abgelaufen} und {@link OutOfMemoryError} ergeben M-21, ein
 * anderer Fehler der Texterkennung M-27, jeder andere Fehler M-7, nie mit Text oder Ursache.
 *
 * <p>Reihenfolge (Plan Kap. 8.2): Vorpruefung ({@link PngPruefung}, {@link JpegPruefung}), Dekodieren
 * ({@link BildDekodierer}), Graustufen ({@link Graustufen}), Erkennung ({@link Texterkennung}), dann
 * {@link BildEinordnung} mit Bereinigung (M-5, M-3, M-26) und Bericht. Die Verfuegbarkeit der Texterkennung (M-24,
 * M-25) prueft die Umsetzung selbst beim Erkennen; sie kommt darum nach dem Dekodieren (Abweichung A-T9-2 von Kap. 8.2
 * (6) vor (7)). Das Ergebnis ist der Text und die Zahlen des Berichts; es haelt weder Bytes noch Pixel (AK-6).
 *
 * <p>Besitz der Puffer (S-6, N-73, N-74): Die Kernbytes und das Graubild gehoeren dieser Fassade und werden nach der
 * Verarbeitung im {@code finally} mit 0 ueberschrieben, auch bei Ablehnung und bei Fristablauf. Die Bytes der Datei
 * gehoeren dem Aufrufer.
 *
 * <p>Bekannte Grenze G-116: Kehrt der Faden trotz Frist nicht zurueck (die Erkennung haengt), meldet diese Klasse M-21
 * und merkt den Faden. Ein haengender Faden blockiert das naechste Bild nicht; erst wenn zwei haengen, wird jedes
 * weitere Bild sofort mit M-21 abgelehnt ({@link #MAX_HAENGENDE}). Das spaete Ergebnis eines haengenden Fadens wird
 * verworfen. Ein Graubild, das ein haengender Faden noch benutzt, wird erst ueberschrieben, wenn er zurueckkehrt. Es
 * gibt keine Abbruchtaste (G-77). Die Klasse ist ohne Zustand ausser diesem Merker. Bei Zeitablauf und bei einer
 * Unterbrechung wird der Auftrag abgebrochen ({@code cancel(true)}); ein spaeter zurueckkehrender Faden legt sein
 * Ergebnis dann nicht mehr ab.
 *
 * <p>Die Bilder werden nacheinander gelesen (N-102): {@link #MAX_HAENGENDE} zaehlt nur die haengenden Faeden, nicht die
 * gleichzeitig laufenden Aufrufe; darum nimmt der oeffentliche Einstieg {@link #lesen(byte[], Dateiformat,
 * Texterkennung)} eine feste faire Sperre, und ein zweiter Aufrufer wartet, bis der erste fertig ist.
 */
public final class BildDatei {

    /** Kleinste Breite und Hoehe in Pixeln (M-23); der Wert steht nur in {@link Kernbild}. */
    public static final int MIN_KANTE = Kernbild.MIN_KANTE;
    /** Groesste Breite und Hoehe in Pixeln (M-23); der Wert steht nur in {@link Kernbild}. */
    public static final int MAX_KANTE = Kernbild.MAX_KANTE;
    /** Groesste Pixelzahl, Breite mal Hoehe (M-23); der Wert steht nur in {@link Kernbild}. */
    public static final long MAX_PIXEL = Kernbild.MAX_PIXEL;
    /** Hoechste Dauer des Lesens in Sekunden (M-21). */
    public static final int MAX_DAUER_SEKUNDEN = 60;
    /** Zahl der haengenden Erkennungsfaeden, die das naechste Bild noch nicht blockieren (G-116). */
    public static final int MAX_HAENGENDE = 1;

    /** Zusaetzliche Wartezeit nach der Frist, bevor der Faden als haengend gilt. */
    private static final long NACHLAUF_NANOS = TimeUnit.SECONDS.toNanos(2);

    private static final Object SPERRE = new Object();

    /** Die feste faire Sperre: Bilder werden nacheinander gelesen (N-102 Nr. 1). */
    private static final ReentrantLock NACHEINANDER = new ReentrantLock(true);

    /** Die haengenden Faeden (G-116), solange sie leben. */
    private static final Set<Thread> HAENGENDE = ConcurrentHashMap.newKeySet();

    private BildDatei() { }

    /**
     * Das Ergebnis des Lesens: der bereinigte Text und die Zahlen des Berichts. Es haelt weder Bytes noch Pixel;
     * {@code toString} nennt nur Zahlen, nie den Text.
     *
     * @param text der bereinigte Text der Datei (eine Einheit)
     * @param bericht die Zahlen des Berichts
     */
    public record Ergebnis(String text, Dateibericht.Bild bericht) {

        @Override
        public String toString() {
            return "Ergebnis[" + bericht.breite() + " x " + bericht.hoehe() + ", zeichen=" + text.length()
                    + ", woerter=" + bericht.woerter() + "]";
        }
    }

    /**
     * Der oeffentliche Einstieg (N-61, N-102, N-105 Nr. 1): bildet {@code PNG} und {@code JPEG} auf die Art ab (jedes
     * andere Format ist ein Programmfehler), lehnt mehr als {@link Dateien#MAX_BILDDATEI} Byte mit M-4 ab (zweite
     * Sicherung zur Lesestelle) und liest die Bilder dann <b>nacheinander</b>: Eine feste faire Sperre wird vor der
     * Arbeit genommen und erst frei gegeben, wenn die Fassade zurueckkehrt (Ergebnis, Ablehnung oder M-21 nach
     * Fristablauf). Die Frist von 60 Sekunden beginnt erst <b>nach</b> dem Erhalt der Sperre; ein haengender Faden
     * haelt die Sperre nicht (er zaehlt nur fuer {@link #MAX_HAENGENDE}). Wer an der Sperre wartet, wartet ohne
     * Grenze; wird er dabei unterbrochen, ist das M-21 und sein Unterbrechungszeichen bleibt gesetzt.
     *
     * @param bytes die Bytes der Datei; sie gehoeren dem Aufrufer und werden hier nicht veraendert
     * @param f     {@code PNG} oder {@code JPEG}
     * @throws IllegalArgumentException bei jedem anderen Format (fester Text, nichts aus der Datei)
     * @throws DateiAbgelehnt M-4, M-7, M-21, M-23 bis M-27, M-3 oder M-5 (nie mit Text)
     */
    public static Ergebnis lesen(byte[] bytes, Dateiformat f, Texterkennung t) throws DateiAbgelehnt {
        Kernbild.Art art = f == Dateiformat.PNG ? Kernbild.Art.PNG : f == Dateiformat.JPEG ? Kernbild.Art.JPEG : null;
        if (art == null) {
            throw new IllegalArgumentException("kein Bildformat");
        }
        if (bytes.length > Dateien.MAX_BILDDATEI) {
            throw new DateiAbgelehnt(Ablehnung.ZU_GROSS);
        }
        return gesperrt(bytes, art, t, () -> Frist.ab(TimeUnit.SECONDS.toNanos(MAX_DAUER_SEKUNDEN)));
    }

    /**
     * Nimmt die Sperre, legt <b>danach</b> die Frist an und liest (N-102 Nr. 1). Paketintern, damit Tests die
     * Reihenfolge und eine kurze Frist pruefen koennen; ein Waechter verbietet den Aufruf aus Hauptquellen ausser
     * dieser Datei.
     *
     * @param frist legt die Frist an; wird erst nach dem Erhalt der Sperre gerufen
     */
    static Ergebnis gesperrt(byte[] bytes, Kernbild.Art art, Texterkennung t, Supplier<Frist> frist)
            throws DateiAbgelehnt {
        try {
            NACHEINANDER.lockInterruptibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        }
        try {
            return lesen(bytes, art, t, frist.get());
        } finally {
            NACHEINANDER.unlock();
        }
    }

    /**
     * Liest das Bild mit der Frist von 60 Sekunden ab dem Aufruf, <b>ohne</b> die Sperre des oeffentlichen Einstiegs
     * (N-61: paketinterner Einstieg nur fuer Tests im Paket; ein Waechter verbietet den Aufruf aus Hauptquellen
     * ausser dieser Datei, N-102).
     *
     * @throws DateiAbgelehnt M-7, M-21, M-23 bis M-27, M-3 oder M-5 (nie mit Text)
     */
    static Ergebnis lesen(byte[] bytes, Kernbild.Art art, Texterkennung t) throws DateiAbgelehnt {
        return lesen(bytes, art, t, Frist.ab(TimeUnit.SECONDS.toNanos(MAX_DAUER_SEKUNDEN)));
    }

    /** Wie {@link #lesen(byte[], Kernbild.Art, Texterkennung)} mit eigener Frist (Tests, AK-37). */
    static Ergebnis lesen(byte[] bytes, Kernbild.Art art, Texterkennung t, Frist frist) throws DateiAbgelehnt {
        FutureTask<Ergebnis> aufgabe = new FutureTask<>(() -> arbeit(bytes, art, t, frist));
        Thread faden = new Thread(aufgabe, "bild-lesen");
        faden.setDaemon(true);
        // Pruefen der haengenden Faeden und Starten des eigenen unter einer Sperre; gewartet wird ausserhalb
        synchronized (SPERRE) {
            HAENGENDE.removeIf(h -> !h.isAlive());
            if (HAENGENDE.size() > MAX_HAENGENDE) {
                throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
            }
            faden.start();
        }
        try {
            return aufgabe.get(Math.max(0L, frist.restNanos()) + NACHLAUF_NANOS, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            merken(faden);
            // abbrechen (und den Faden unterbrechen): ein spaet zurueckkehrendes Ergebnis wird nicht mehr abgelegt
            aufgabe.cancel(true);
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        } catch (InterruptedException e) {
            merken(faden);
            aufgabe.cancel(true);
            Thread.currentThread().interrupt();
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        } catch (ExecutionException | CancellationException e) {
            // scheitert schon das Anlegen der Ablehnung im Faden, kommt der Fehler selbst hier an; die
            // CancellationException ist Vorsorge (von hier aus nicht erreichbar, nur dieser Aufrufer bricht ab)
            throw ablehnungAus(e instanceof ExecutionException ? e.getCause() : e);
        }
    }

    /**
     * Die Abbildung eines Fehlers auf eine Ablehnung (D-24), an einer Stelle: eine {@link DateiAbgelehnt} bleibt, eine
     * abgelaufene Frist, ein Speichermangel und ein abgebrochener Auftrag sind {@code zuAufwendig} (M-21), alles
     * andere ist {@code sonst}. Die Ablehnungen kommen als Parameter, damit sie vorab (vor einem Speichermangel)
     * angelegt werden koennen.
     */
    static DateiAbgelehnt ablehnungAus(Throwable ursache, DateiAbgelehnt zuAufwendig, DateiAbgelehnt sonst) {
        if (ursache instanceof DateiAbgelehnt d) {
            return d;
        }
        if (ursache instanceof Frist.Abgelaufen || ursache instanceof OutOfMemoryError
                || ursache instanceof CancellationException) {
            return zuAufwendig;
        }
        return sonst;
    }

    /** Wie oben mit neu angelegten Ablehnungen M-21 und M-7 (im aufrufenden Faden). */
    static DateiAbgelehnt ablehnungAus(Throwable ursache) {
        return ablehnungAus(ursache, new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG),
                new DateiAbgelehnt(Ablehnung.UNGUELTIG));
    }

    private static void merken(Thread faden) {
        synchronized (SPERRE) {
            HAENGENDE.add(faden);
        }
    }

    /** Die Zahl der haengenden Faeden, die noch leben (Test). */
    static int haengende() {
        HAENGENDE.removeIf(h -> !h.isAlive());
        return HAENGENDE.size();
    }

    /**
     * Wartet hoechstens {@code maxMillis} Millisekunden auf das Ende aller gemerkten Faeden (Test) und meldet, ob
     * keiner mehr lebt.
     */
    static boolean warteAufHaengende(long maxMillis) throws InterruptedException {
        long ende = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(maxMillis);
        for (Thread h : HAENGENDE) {
            long rest = TimeUnit.NANOSECONDS.toMillis(ende - System.nanoTime());
            if (rest > 0) {
                h.join(rest);
            }
        }
        return haengende() == 0;
    }

    /** Die Arbeit im Faden; jedes {@link Throwable} wird zu einer Ablehnung (D-24). */
    private static Ergebnis arbeit(byte[] bytes, Kernbild.Art art, Texterkennung t, Frist frist)
            throws DateiAbgelehnt {
        // die Ablehnungen vorab anlegen, damit sie nach einem OutOfMemoryError nicht neu entstehen muessen
        DateiAbgelehnt zuAufwendig = new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        DateiAbgelehnt ungueltig = new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        try {
            Kernbild k = art == Kernbild.Art.PNG ? PngPruefung.pruefen(bytes, frist)
                    : JpegPruefung.pruefen(bytes, frist);
            return verarbeiten(k, t, frist);
        } catch (Throwable e) {
            throw ablehnungAus(e, zuAufwendig, ungueltig);
        }
    }

    /**
     * Dekodieren, Graustufen, Erkennung, Einordnung. Das Kernbild und das Graubild gehoeren dieser Methode und
     * werden im {@code finally} mit 0 ueberschrieben (N-73, N-74). Ein Ablauf der Frist in jedem Schritt ist M-21.
     */
    static Ergebnis verarbeiten(Kernbild k, Texterkennung t, Frist frist) throws DateiAbgelehnt {
        DateiAbgelehnt zuAufwendig = new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        DateiAbgelehnt ungueltig = new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        DateiAbgelehnt erkennungFehler = new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER);
        Graustufen.Graubild grau = null;
        try {
            BufferedImage bild = BildDekodierer.dekodieren(k, frist);
            grau = Graustufen.aus(bild, Graustufen.faktor(k.breite(), k.hoehe()), frist);
            bild = null; // das dekodierte Bild wird nicht mehr gebraucht: die Pixel koennen freigegeben werden
            frist.pruefen();
            Texterkennung.Ergebnis roh = erkennen(t, grau, frist, zuAufwendig, erkennungFehler);
            frist.pruefen();
            return BildEinordnung.einordnen(roh, k);
        } catch (Throwable e) {
            throw ablehnungAus(e, zuAufwendig, ungueltig);
        } finally {
            k.ueberschreiben();
            if (grau != null) {
                grau.ueberschreiben();
            }
        }
    }

    /**
     * Ruft die Texterkennung. Sie darf nur M-21, M-24, M-25 und M-27 werfen (D-23); jede andere Ablehnung und jeder
     * andere Fehler sind M-27, ein Speichermangel ist M-21.
     */
    private static Texterkennung.Ergebnis erkennen(Texterkennung t, Graustufen.Graubild grau, Frist frist,
            DateiAbgelehnt zuAufwendig, DateiAbgelehnt erkennungFehler) throws DateiAbgelehnt {
        try {
            Texterkennung.Ergebnis roh = t.erkennen(grau.grau(), grau.breite(), grau.hoehe(), frist.restNanos());
            if (roh == null) {
                throw erkennungFehler; // Vertragsbruch der Erkennung: M-27
            }
            return roh;
        } catch (DateiAbgelehnt e) {
            Ablehnung g = e.grund();
            boolean erlaubt = g == Ablehnung.ZU_AUFWENDIG || g == Ablehnung.TEXTERKENNUNG_FEHLT
                    || g == Ablehnung.SPRACHMODELL_FEHLT || g == Ablehnung.TEXTERKENNUNG_FEHLER;
            throw erlaubt ? e : erkennungFehler;
        } catch (Throwable e) {
            throw ablehnungAus(e, zuAufwendig, erkennungFehler);
        }
    }
}
