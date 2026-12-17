package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.Texterkennung;
import de.skillshield.io.bild.BildBaukasten.Png;
import java.util.concurrent.TimeUnit;

/**
 * Gemeinsame Hilfen der Tests der Fassade {@link BildDatei} (datei-import-screenshots T-9): ein kleines gueltiges
 * Bild aus dem Baukasten (ohne das Bildpaket des JDK), der Aufruf mit fester Ausgabe der Texterkennung und die Pruefung
 * der abgelehnten Ausnahme (nur Wertname, keine Ursache).
 */
final class BildFassadeHilfe {

    /** Breite des kleinen Bildes. */
    static final int BREITE = 40;
    /** Hoehe des kleinen Bildes. */
    static final int HOEHE = 30;
    /** Zeit, die ein Test hoechstens auf einen Faden wartet (Millisekunden); keine knappe Annahme. */
    static final long WARTEN_MS = 60_000;

    private BildFassadeHilfe() { }

    /** Ein kleines gueltiges PNG (Graustufen, 8 Bit). */
    static byte[] png() {
        return Png.neu(BREITE, HOEHE, 0, 8).bytes();
    }

    static Frist frist60() {
        return Frist.ab(TimeUnit.SECONDS.toNanos(BildDatei.MAX_DAUER_SEKUNDEN));
    }

    /** Liest das kleine Bild mit der Texterkennung {@code t} und der Frist von 60 Sekunden. */
    static BildDatei.Ergebnis lesen(Texterkennung t) throws DateiAbgelehnt {
        return BildDatei.lesen(png(), Kernbild.Art.PNG, t, frist60());
    }

    /** Liest das kleine Bild mit fester Ausgabe: jedes Wort sicher. */
    static BildDatei.Ergebnis lesen(String ausgabe) throws DateiAbgelehnt {
        return lesen(FesteTexterkennung.fest(ausgabe));
    }

    /** Das Lesen wird abgelehnt; die Ausnahme traegt nur den Wertnamen und keine Ursache. */
    static DateiAbgelehnt abgelehnt(Texterkennung t) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> lesen(t));
        nurWertname(e);
        return e;
    }

    /** Die Ausnahme traegt nur den Wertnamen: keine Ursache, keine unterdrueckten Ausnahmen. */
    static void nurWertname(DateiAbgelehnt e) {
        assertEquals(e.grund().name(), e.getMessage(), "nur der Wertname");
        assertNull(e.getCause());
        assertEquals(0, e.getSuppressed().length);
    }

    /** Die Nummer der Meldung, mit der das kleine Bild bei dieser Erkennung abgelehnt wird. */
    static int meldung(Texterkennung t) {
        return abgelehnt(t).grund().nummer();
    }
}
