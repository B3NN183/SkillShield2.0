package de.skillshield.io.bild;

/**
 * Die Frist der Bildverarbeitung (datei-import-screenshots D-24, G-116): ein fester Zeitpunkt, gegen den jede
 * Schleife der Vorpruefung kooperativ prueft. Ist die Frist abgelaufen, wirft {@link #pruefen()} eine ungepruefte
 * {@link Abgelaufen}; sie traegt weder Text noch Ursache. Die Fassade macht daraus spaeter die Meldung M-21. Die Form
 * ist die der Frist in {@code pdf}, damit sich beide gleich verhalten; die Klasse ist eigen, damit sich das PDF-Paket
 * nicht aendert.
 */
class Frist {

    /** Die Frist ist abgelaufen (spaeter M-21). Keine Meldung, keine Ursache, kein Stapel. */
    static final class Abgelaufen extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Abgelaufen() {
            super(null, null, false, false);
        }
    }

    private static final long HOECHSTENS = Long.MAX_VALUE / 4;

    private final long ende;

    /** Paketintern und nicht {@code final}, damit ein Test den Zeitpunkt des Ablaufs genau setzen kann (T-9). */
    Frist(long ende) {
        this.ende = ende;
    }

    /** Eine Frist, die {@code dauerNanos} nach jetzt ablaeuft (0 oder negativ: sofort). */
    static Frist ab(long dauerNanos) {
        long rest = Math.min(Math.max(0L, dauerNanos), HOECHSTENS);
        return new Frist(System.nanoTime() + rest);
    }

    /** Wirft {@link Abgelaufen}, wenn die Frist abgelaufen ist (Zeitpunkt gleich oder spaeter als das Ende). */
    void pruefen() {
        if (restNanos() <= 0L) {
            throw new Abgelaufen();
        }
    }

    /** Die Zeit bis zum Ende in Nanosekunden; 0 oder weniger heisst abgelaufen. */
    long restNanos() {
        return ende - System.nanoTime();
    }
}
