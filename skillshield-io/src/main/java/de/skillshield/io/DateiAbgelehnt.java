package de.skillshield.io;

import java.util.Optional;

/**
 * Die einzige Ausnahme, die {@code skillshield-io} nach aussen wirft (datei-import-stufe1 D-27): ein Aufzaehlungswert
 * {@link Ablehnung} (M-1 bis M-22), optional eine {@link Teilart} und eine Zahl. Sie hat keine Ursache, keine
 * weitergereichte Meldung und keinen Text ausser dem Namen des Werts; damit kann sie nie Inhalt, Pfad, Namen oder
 * Parsertext tragen (D-13). {@code toString()} ist Klassenname plus Wertname. Grenzen: G-1 (viele echte Dokumente
 * werden abgelehnt) und G-10 (die Positivliste kann zu eng sein).
 */
public final class DateiAbgelehnt extends Exception {

    private static final long serialVersionUID = 1L;

    private final Ablehnung grund;
    private final Teilart teilart;
    private final int zahl;

    /** Ablehnung ohne Teilart und ohne Zahl. */
    public DateiAbgelehnt(Ablehnung grund) {
        this(grund, null, 0);
    }

    /** Ablehnung mit Teilart (M-13). */
    public DateiAbgelehnt(Ablehnung grund, Teilart teilart) {
        this(grund, teilart, 0);
    }

    /** Ablehnung mit Zahl (M-14, M-15). */
    public DateiAbgelehnt(Ablehnung grund, int zahl) {
        this(grund, null, zahl);
    }

    /** Ablehnung mit Teilart und Zahl. */
    public DateiAbgelehnt(Ablehnung grund, Teilart teilart, int zahl) {
        super(grund.name());
        this.grund = grund;
        this.teilart = teilart;
        this.zahl = zahl;
    }

    /** Der Grund (M-1 bis M-22). */
    public Ablehnung grund() {
        return grund;
    }

    /** Die Teilart, nur bei M-13. */
    public Optional<Teilart> teilart() {
        return Optional.ofNullable(teilart);
    }

    /** Die Zahl, nur bei M-14 und M-15; sonst 0. */
    public int zahl() {
        return zahl;
    }
}
