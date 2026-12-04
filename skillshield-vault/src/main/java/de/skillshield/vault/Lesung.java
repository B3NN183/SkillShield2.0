package de.skillshield.vault;

import java.util.Arrays;
import java.util.Optional;

/**
 * Ergebnis von {@link Tresor#eintragLesen(String)} (tresor-grundlage T-4, Plan 2.2, Nachtrag zu T-4, Punkt 3).
 * {@link #inhalt()} ist eine Kopie der Daten des Eintrags; leer, wenn der Eintrag fehlt, das Ergebnis nicht
 * {@link TresorErgebnis#OK} ist oder die Lesung ueberschrieben wurde.
 *
 * <p><b>Klartext im Speicher (G-2).</b> Die Lesung haelt genau eine Kopie des Inhalts. Jeder Aufruf von
 * {@link #inhalt()} gibt dem Aufrufer eine eigene Kopie, die er nach Gebrauch selbst ueberschreibt. Wer mit der
 * Lesung fertig ist, ruft {@link #ueberschreiben()}: die interne Kopie wird mit Nullen ueberschrieben und
 * freigegeben, danach liefert {@link #inhalt()} nichts mehr. Bis dahin liegen Klartext-Kopien im Speicher, und das
 * JDK kann weitere Kopien (Zwischenpuffer, Speicherbereinigung) nicht garantiert loeschen.
 *
 * <p>{@link #toString()} nennt nur das Ergebnis, nie den Inhalt. Die Klasse ist nicht fuer mehrere Faeden
 * gedacht.
 */
public final class Lesung {

    private final TresorErgebnis ergebnis;
    private byte[] kopie;

    /**
     * Legt die Lesung an und kopiert den Inhalt einmal; {@code null} ist ein Programmfehler. Das uebergebene Feld
     * bleibt Sache des Aufrufers.
     */
    public Lesung(TresorErgebnis ergebnis, Optional<byte[]> inhalt) {
        if (ergebnis == null) {
            throw new NullPointerException("ergebnis");
        }
        if (inhalt == null) {
            throw new NullPointerException("inhalt");
        }
        this.ergebnis = ergebnis;
        this.kopie = inhalt.isPresent() ? inhalt.get().clone() : null;
    }

    /** Das Ergebnis des Lesens. */
    public TresorErgebnis ergebnis() {
        return ergebnis;
    }

    /** Eine eigene Kopie der Daten, die der Aufrufer ueberschreiben darf; leer nach {@link #ueberschreiben()}. */
    public Optional<byte[]> inhalt() {
        return kopie == null ? Optional.empty() : Optional.of(kopie.clone());
    }

    /** Ueberschreibt die interne Kopie mit Nullen und gibt sie frei; danach ist {@link #inhalt()} leer. */
    public void ueberschreiben() {
        if (kopie != null) {
            Arrays.fill(kopie, (byte) 0);
            kopie = null;
        }
    }

    @Override
    public String toString() {
        return "Lesung[" + ergebnis + "]";
    }
}
