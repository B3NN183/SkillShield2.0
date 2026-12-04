package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Nachweis zu {@code Lesung.ueberschreiben()} (tresor-grundlage T-5, Nachtrag zu T-4, Punkt 9a): Die interne Kopie des
 * Inhalts wird mit Nullen gefuellt, nicht nur freigegeben. Der Test holt sich per Reflexion (nur im Testbaum) einen
 * Verweis auf das interne Feld {@code kopie} und prueft den Inhalt des Feldes nach dem Ueberschreiben. Der Inhalt ist
 * erfunden; der Wert der Kopie wird nie mit {@code assertArrayEquals} verglichen oder ausgegeben.
 */
class LesungTest {

    private static byte[] internesFeld(Lesung lesung) throws ReflectiveOperationException {
        Field feld = Lesung.class.getDeclaredField("kopie");
        feld.setAccessible(true);
        return (byte[]) feld.get(lesung);
    }

    private static boolean nurNullen(byte[] feld) {
        for (byte b : feld) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    private static byte[] inhaltAusMarke() {
        byte[] inhalt = new byte[64];
        for (int i = 0; i < inhalt.length; i++) {
            inhalt[i] = (byte) (i + 1);
        }
        return inhalt;
    }

    @Test
    void ueberschreiben_fuelltDieInterneKopieMitNullen_undDannLiefertInhaltNichts() throws Exception {
        byte[] quelle = inhaltAusMarke();
        Lesung lesung = new Lesung(TresorErgebnis.OK, Optional.of(quelle));
        byte[] intern = internesFeld(lesung);
        assertFalse(nurNullen(intern), "vorher steht der Inhalt in der internen Kopie");
        assertFalse(intern == quelle, "die interne Kopie ist nicht das uebergebene Feld");

        lesung.ueberschreiben();

        assertTrue(nurNullen(intern), "das interne Feld ist mit Nullen gefuellt");
        assertEquals(64, intern.length, "und wurde nicht nur verkuerzt");
        assertTrue(lesung.inhalt().isEmpty(), "danach liefert inhalt() nichts mehr");
        assertNull(internesFeld(lesung), "der Verweis ist freigegeben");
        assertFalse(nurNullen(quelle), "das uebergebene Feld des Aufrufers bleibt seine Sache");
    }

    @Test
    void ueberschreiben_kopienDesAufrufersBleibenUnberuehrt_undWiederholtesUeberschreibenIstHarmlos() throws Exception {
        Lesung lesung = new Lesung(TresorErgebnis.OK, Optional.of(inhaltAusMarke()));
        byte[] kopieDesAufrufers = lesung.inhalt().orElseThrow();
        byte[] intern = internesFeld(lesung);

        lesung.ueberschreiben();
        lesung.ueberschreiben();

        assertTrue(nurNullen(intern), "intern genullt");
        assertFalse(nurNullen(kopieDesAufrufers), "die Kopie des Aufrufers ist seine Sache");
        assertTrue(lesung.inhalt().isEmpty());
    }

    @Test
    void ueberschreiben_ohneInhalt_wirftNicht() {
        Lesung leer = new Lesung(TresorErgebnis.NICHT_LESBAR, Optional.empty());

        leer.ueberschreiben();

        assertTrue(leer.inhalt().isEmpty());
        assertEquals("Lesung[NICHT_LESBAR]", leer.toString());
    }
}
