package de.skillshield.io;

import java.util.Optional;

/**
 * Die einzige Ausnahme, die {@code skillshield-io} nach aussen wirft (datei-import-stufe1 D-27): ein Aufzaehlungswert
 * {@link Ablehnung} (M-1 bis M-27), optional eine {@link Teilart} und bis zu zwei Zahlen. Sie hat keine Ursache,
 * keine weitergereichte Meldung und keinen Text ausser dem Namen des Werts; damit kann sie nie Inhalt, Pfad, Namen
 * oder Parsertext tragen (D-13). {@code toString()} ist Klassenname plus Wertname. Grenzen: G-1 (viele echte
 * Dokumente werden abgelehnt) und G-10 (die Positivliste kann zu eng sein).
 *
 * <p>Seit datei-import-screenshots T-6 (D-26) gibt es eine zweite Zahl {@link #gesamt()}; sie ist nur bei M-26
 * belegt (Zahl der Woerter insgesamt, {@link #zahl()} ist dort die Zahl der unsicheren Woerter), sonst 0. Bei M-25
 * hat {@link #zahl()} den Wert 1 (Sprachmodell {@code deu}), 2 ({@code eng}) oder 3 (beide).
 */
public final class DateiAbgelehnt extends Exception {

    private static final long serialVersionUID = 1L;

    private final Ablehnung grund;
    private final Teilart teilart;
    private final int zahl;
    private final int gesamt;

    /** Ablehnung ohne Teilart und ohne Zahl. */
    public DateiAbgelehnt(Ablehnung grund) {
        this(grund, null, 0, 0);
    }

    /** Ablehnung mit Teilart (M-13). */
    public DateiAbgelehnt(Ablehnung grund, Teilart teilart) {
        this(grund, teilart, 0, 0);
    }

    /** Ablehnung mit Zahl (M-14, M-15, M-19, M-20, M-25). */
    public DateiAbgelehnt(Ablehnung grund, int zahl) {
        this(grund, null, zahl, 0);
    }

    /** Ablehnung mit Teilart und Zahl. */
    public DateiAbgelehnt(Ablehnung grund, Teilart teilart, int zahl) {
        this(grund, teilart, zahl, 0);
    }

    /** Ablehnung mit zwei Zahlen (M-26: unsichere Woerter und Woerter insgesamt). */
    public DateiAbgelehnt(Ablehnung grund, int zahl, int gesamt) {
        this(grund, null, zahl, gesamt);
    }

    private DateiAbgelehnt(Ablehnung grund, Teilart teilart, int zahl, int gesamt) {
        super(grund.name());
        this.grund = grund;
        this.teilart = teilart;
        this.zahl = zahl;
        this.gesamt = gesamt;
    }

    /** Der Grund (M-1 bis M-27). */
    public Ablehnung grund() {
        return grund;
    }

    /** Die Teilart, nur bei M-13. */
    public Optional<Teilart> teilart() {
        return Optional.ofNullable(teilart);
    }

    /** Die Zahl, bei M-14, M-15, M-19, M-20, M-25, M-26; sonst 0. */
    public int zahl() {
        return zahl;
    }

    /** Die zweite Zahl, nur bei M-26 (Woerter insgesamt); sonst 0. */
    public int gesamt() {
        return gesamt;
    }
}
