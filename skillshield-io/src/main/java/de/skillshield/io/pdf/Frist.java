package de.skillshield.io.pdf;

/**
 * Die Frist der PDF-Verarbeitung (datei-import-pdf D-17, G-75): ein fester Zeitpunkt, gegen den jede Schleife der
 * Vorpruefung kooperativ prueft. Ist die Frist abgelaufen, wirft {@link #pruefen()} eine ungepruefte
 * {@link Abgelaufen}; sie traegt weder Text noch Ursache. T-4 macht daraus am Rand von {@code PdfDatei} die Meldung
 * M-21 (der Aufzaehlungswert dafuer entsteht erst dort; in T-3 bleibt {@code Ablehnung} unveraendert).
 */
final class Frist {

    /** Die Frist ist abgelaufen (spaeter M-21). Keine Meldung, keine Ursache, kein Stapel. */
    static final class Abgelaufen extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Abgelaufen() {
            super(null, null, false, false);
        }
    }

    private final long ende;

    private Frist(long ende) {
        this.ende = ende;
    }

    /** Eine Frist, die {@code dauerNanos} nach jetzt ablaeuft (0 oder negativ: sofort). */
    static Frist ab(long dauerNanos) {
        long rest = Math.min(Math.max(0L, dauerNanos), Long.MAX_VALUE / 4);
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
