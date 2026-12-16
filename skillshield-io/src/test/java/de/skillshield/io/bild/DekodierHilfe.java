package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.bild.BoeseBilder.Boese;
import de.skillshield.io.bild.Graustufen.Graubild;
import java.awt.image.BufferedImage;

/**
 * Gemeinsame Hilfen der Tests des Dekodierens (datei-import-screenshots T-7): die Kette Vorpruefung, Dekodieren,
 * Graustufen ohne Fassade (die Fassade kommt mit T-9), ein Kernbild um Bytes ohne Vorpruefung (fuer die Gegenprobe
 * "Originaldatei gegen Kernbytes" und fuer Dateien, die die Vorpruefung nie durchlassen wuerde) und die Pruefung der
 * abgelehnten Ausnahme.
 */
final class DekodierHilfe {

    private DekodierHilfe() { }

    static Frist frist() {
        return VorpruefungHilfe.frist(60);
    }

    static Kernbild.Art art(String endung) {
        return VorpruefungHilfe.istPng(endung) ? Kernbild.Art.PNG : Kernbild.Art.JPEG;
    }

    /** Ein Kernbild um beliebige Bytes, ohne Vorpruefung; die Masse stehen im Kopf der Bytes. */
    static Kernbild umBytes(String endung, byte[] d) {
        if (VorpruefungHilfe.istPng(endung)) {
            long[] m = BildRohleser.pngMasse(d);
            return new Kernbild(Kernbild.Art.PNG, (int) m[0], (int) m[1], d);
        }
        int[] m = BildRohleser.jpegMasse(d);
        return new Kernbild(Kernbild.Art.JPEG, m[1], m[0], d);
    }

    /** Vorpruefung, dann Dekodieren (die Kette ohne Fassade). */
    static BufferedImage dekodiere(String endung, byte[] d) throws DateiAbgelehnt {
        Kernbild k = VorpruefungHilfe.pruefen(endung, d, frist());
        return BildDekodierer.dekodieren(k, frist());
    }

    /** Vorpruefung, Dekodieren, Graustufen mit dem Faktor des Produkts. */
    static Graubild kette(String endung, byte[] d) throws DateiAbgelehnt {
        BufferedImage b = dekodiere(endung, d);
        return Graustufen.aus(b, Graustufen.faktor(b.getWidth(), b.getHeight()), frist());
    }

    /** Dekodieren und Graustufen mit Faktor 1 aus Bytes ohne Vorpruefung (Vergleich Original gegen Kernbytes). */
    static Graubild grauOhneVorpruefung(String endung, byte[] d) throws DateiAbgelehnt {
        BufferedImage b = BildDekodierer.dekodieren(umBytes(endung, d), frist());
        return Graustufen.aus(b, 1, frist());
    }

    /** Dasselbe fuer die Kernbytes (nach der Vorpruefung), Faktor 1. */
    static Graubild grauKernbytes(String endung, byte[] d) throws DateiAbgelehnt {
        Kernbild k = VorpruefungHilfe.pruefen(endung, d, frist());
        return Graustufen.aus(BildDekodierer.dekodieren(k, frist()), 1, frist());
    }

    /** Das Dekodieren dieses Kernbildes wird abgelehnt; die Ausnahme traegt nur den Wertnamen. */
    static DateiAbgelehnt abgelehnt(Kernbild k) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> BildDekodierer.dekodieren(k, frist()));
        assertEquals(e.grund().name(), e.getMessage(), "nur der Wertname");
        assertNull(e.getCause());
        assertEquals(0, e.zahl());
        return e;
    }

    /** Die Nummer der Meldung, mit der das Dekodieren abgelehnt wird. */
    static int meldung(Kernbild k) {
        return abgelehnt(k).grund().nummer();
    }

    static Boese boese(String name) {
        return BoeseBilder.alle().stream().filter(b -> b.name().equals(name)).findFirst().orElseThrow();
    }
}
