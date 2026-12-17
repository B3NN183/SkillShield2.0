package de.skillshield.io.bild;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Eine Frist, deren Ablauf der Test genau setzt (datei-import-screenshots T-9, N-66 Nr. 3, N-73, AK-37): Sie zaehlt
 * jede Abfrage der Restzeit und laeuft nach einer festen Zahl von Abfragen ab, oder wenn der Test {@link #ablaufen()}
 * ruft. So ist "mitten im Entpacken" und "nach dem Dekodieren" kein Zeitraten, sondern eine Zahl. Ein Faden, der die
 * Fassade ruft und nur wartet (der Test selbst), zaehlt nicht mit und bekommt eine eigene, kurze Wartezeit; vorher
 * laeuft ein Haken ({@code beimWarten}), mit dem der Test abwartet, bis die Arbeit begonnen hat. Die Frist des
 * Arbeitsfadens ist dagegen lang: kein Test haengt von knappen Millisekunden ab. Auf Wunsch wirft die Abfrage
 * stattdessen bei einer bestimmten Nummer einen Fehler (Fehlerwege der Fassade).
 */
final class SteuerFrist extends Frist {

    /** Die lange Frist des Arbeitsfadens: eine Stunde. */
    static final long LANG = TimeUnit.HOURS.toNanos(1);

    private static final Runnable NICHTS = () -> { };

    private final long bisAblauf;
    private final Thread wartender;
    private final long wartenNanos;
    private final Runnable beimWarten;
    private final long fehlerBei;
    private final Supplier<Error> fehler;
    private final AtomicLong zaehler = new AtomicLong();
    private final AtomicBoolean abgelaufen = new AtomicBoolean();

    private SteuerFrist(long bisAblauf, Thread wartender, long wartenNanos, Runnable beimWarten, long fehlerBei,
            Supplier<Error> fehler) {
        super(0L);
        this.bisAblauf = bisAblauf;
        this.wartender = wartender;
        this.wartenNanos = wartenNanos;
        this.beimWarten = beimWarten;
        this.fehlerBei = fehlerBei;
        this.fehler = fehler;
    }

    /** Zaehlt alle Abfragen in jedem Faden und laeuft nie ab (Messen der Zahl der Pruefungen). */
    static SteuerFrist zaehlend() {
        return new SteuerFrist(-1, null, LANG, NICHTS, -1, null);
    }

    /** Laeuft nach {@code bisAblauf} Abfragen ab; in jedem Faden gezaehlt (der Test ruft die Arbeit selbst). */
    static SteuerFrist ablaufNach(long bisAblauf) {
        return new SteuerFrist(bisAblauf, null, LANG, NICHTS, -1, null);
    }

    /**
     * Fuer {@code BildDatei.lesen}: Der ruffende Faden (der Test) zaehlt nicht und wartet nach dem Haken
     * {@code beimWarten} hoechstens {@code wartenNanos} auf die Arbeit; die Abfragen des Arbeitsfadens zaehlen, ab
     * {@code bisAblauf} (negativ: nie) ist die Frist abgelaufen.
     */
    static SteuerFrist fuerLesen(long bisAblauf, long wartenNanos, Runnable beimWarten) {
        return new SteuerFrist(bisAblauf, Thread.currentThread(), wartenNanos, beimWarten, -1, null);
    }

    /** Wirft bei der Abfrage Nummer {@code bei} (ab 1) den Fehler, den {@code fehler} liefert; sonst lang. */
    static SteuerFrist mitFehlerBeiAbfrage(long bei, Supplier<Error> fehler) {
        return new SteuerFrist(-1, null, LANG, NICHTS, bei, fehler);
    }

    /** Wie {@link #mitFehlerBeiAbfrage}, fuer {@code BildDatei.lesen}: der ruffende Faden (der Test) zaehlt nicht. */
    static SteuerFrist fuerLesenMitFehler(long bei, Supplier<Error> fehler) {
        return new SteuerFrist(-1, Thread.currentThread(), LANG, NICHTS, bei, fehler);
    }

    /** Die Frist ist ab jetzt abgelaufen. */
    void ablaufen() {
        abgelaufen.set(true);
    }

    /** Die Zahl der bisher gezaehlten Abfragen. */
    long zaehler() {
        return zaehler.get();
    }

    @Override
    long restNanos() {
        if (wartender != null && Thread.currentThread() == wartender) {
            beimWarten.run();
            return wartenNanos;
        }
        long n = zaehler.incrementAndGet();
        if (n == fehlerBei) {
            throw fehler.get();
        }
        if (abgelaufen.get() || bisAblauf >= 0 && n > bisAblauf) {
            return 0L;
        }
        return LANG;
    }
}
