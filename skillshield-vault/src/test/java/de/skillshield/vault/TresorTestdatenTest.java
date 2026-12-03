package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Prueft die zentralen Testdaten (tresor-grundlage T-2, AK-40): Passwortregeln, Hex, Speicher-Ablage. */
class TresorTestdatenTest {

    private static int zeichen(char[] pw) {
        String s = Normalizer.normalize(new String(pw), Normalizer.Form.NFC);
        return s.codePointCount(0, s.length());
    }

    @Test
    void passwoerter_habenDieErwartetenLaengen() {
        assertEquals(26, zeichen(TresorTestdaten.passwortA()), "A");
        assertTrue(zeichen(TresorTestdaten.passwortB()) >= 12, "B mindestens 12");
        assertTrue(zeichen(TresorTestdaten.passwortC()) >= 12, "C mindestens 12");
        assertEquals(11, zeichen(TresorTestdaten.passwortZuKurz()), "zu kurz");
        assertEquals(12, zeichen(TresorTestdaten.passwortMinimum()), "Minimum");
        assertEquals(128, zeichen(TresorTestdaten.passwortMaximum()), "Maximum");
        assertEquals(129, zeichen(TresorTestdaten.passwortZuLang()), "zu lang");
        assertTrue(zeichen(TresorTestdaten.passwortUmlaute()) >= 12, "Umlaute mindestens 12");
    }

    @Test
    void passwoerter_sindVerschieden_undJederAufrufLiefertEinFrischesFeld() {
        List<char[]> alle = List.of(TresorTestdaten.passwortA(), TresorTestdaten.passwortB(),
                TresorTestdaten.passwortC(), TresorTestdaten.passwortUmlaute());
        for (int i = 0; i < alle.size(); i++) {
            for (int j = i + 1; j < alle.size(); j++) {
                assertFalse(Arrays.equals(alle.get(i), alle.get(j)), "Passwoerter " + i + " und " + j);
            }
        }
        char[] erstes = TresorTestdaten.passwortA();
        Arrays.fill(erstes, '\0');
        assertTrue(TresorTestdaten.passwortA()[0] != '\0', "neues Feld bleibt unberuehrt");
    }

    @Test
    void umlautePasswort_istNfc_undDieZerlegteFormIstEineAndereZeichenfolge() {
        char[] nfc = TresorTestdaten.passwortUmlaute();
        char[] nfd = TresorTestdaten.passwortUmlauteZerlegt();

        assertTrue(Normalizer.isNormalized(new String(nfc), Normalizer.Form.NFC), "NFC");
        assertFalse(Normalizer.isNormalized(new String(nfd), Normalizer.Form.NFC), "NFD nicht NFC");
        assertTrue(nfd.length > nfc.length, "zerlegt ist laenger");
        assertTrue(new String(nfc).codePoints().anyMatch(c -> c > 0xFFFF), "ein Zeichen ausserhalb der Grundebene");
    }

    @Test
    void hex_roundtripUndFehlerfaelle() {
        byte[] daten = {0, 1, (byte) 0x7F, (byte) 0x80, (byte) 0xFF};

        assertEquals("00017f80ff", TresorTestdaten.hexVon(daten));
        assertTrue(Arrays.equals(daten, TresorTestdaten.hex("00017F80ff")), "Gross- und Kleinschreibung");
        assertThrows(IllegalArgumentException.class, () -> TresorTestdaten.hex("abc"), "ungerade Laenge");
        assertThrows(IllegalArgumentException.class, () -> TresorTestdaten.hex("zz"), "keine Hexziffern");
    }

    @Test
    void formatEingaben_sindDieVereinbartenBytes() {
        byte[] salt = TresorTestdaten.formatSalt();
        byte[] nonce = TresorTestdaten.formatNonce();

        assertEquals(16, salt.length);
        assertEquals(12, nonce.length);
        assertEquals(0x00, salt[0]);
        assertEquals(0x0F, salt[15]);
        assertEquals(0x10, nonce[0]);
        assertEquals(0x1B, nonce[11]);
        assertEquals("abc", new String(TresorTestdaten.formatDaten(), java.nio.charset.StandardCharsets.US_ASCII));
        assertEquals("TresorMarke7Q", TresorTestdaten.MARKE);
        assertEquals(100_000, TresorTestdaten.TEST_ITERATIONEN);
        assertEquals(1_000_000, TresorTestdaten.STANDARD_ITERATIONEN);
    }

    @Test
    void speicherAblage_leseUndSchreibzaehler_kopienUndFehler() throws IOException {
        TresorTestdaten.SpeicherAblage ablage = new TresorTestdaten.SpeicherAblage();

        assertEquals(Optional.empty(), ablage.lesen(), "ohne Datei");
        byte[] neu = {1, 2, 3};
        ablage.ersetzen(neu);
        neu[0] = 9;
        byte[] gelesen = ablage.lesen().get();
        gelesen[1] = 9;

        assertTrue(Arrays.equals(new byte[] {1, 2, 3}, ablage.inhaltKopie().get()), "Kopien in beide Richtungen");
        assertEquals(2, ablage.lesungen(), "zwei Lesungen");
        assertEquals(1, ablage.schreibungen(), "eine Schreibung");

        ablage.schreibfehlerSetzen(true);
        assertThrows(IOException.class, () -> ablage.ersetzen(new byte[] {7}), "Schreibfehler");
        assertTrue(Arrays.equals(new byte[] {1, 2, 3}, ablage.inhaltKopie().get()), "Inhalt unveraendert");
        assertEquals(2, ablage.schreibungen(), "fehlgeschlagene Schreibung zaehlt");
        ablage.schreibfehlerSetzen(false);

        ablage.lesefehlerSetzen(true);
        IOException e = assertThrows(IOException.class, ablage::lesen, "Lesefehler");
        assertEquals("Tresordatei", e.getMessage(), "fester Text");
        ablage.lesefehlerSetzen(false);
        assertTrue(ablage.lesen().isPresent(), "wieder lesbar");
        assertEquals("SpeicherAblage", ablage.toString());
    }

    @Test
    void speicherAblage_mitAnfangsinhalt() throws IOException {
        byte[] anfang = {5, 6};
        TresorTestdaten.SpeicherAblage ablage = new TresorTestdaten.SpeicherAblage(anfang);
        anfang[0] = 0;

        assertTrue(Arrays.equals(new byte[] {5, 6}, ablage.lesen().get()), "Kopie des Anfangsinhalts");
    }

    @Test
    void siegelHilfen_stimmenMitBekanntemSha256() {
        // SHA-256 von drei Bytes "abc" (FIPS 180-4, Beispiel)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                TresorTestdaten.sha256Hex(TresorTestdaten.formatDaten()), "SHA-256 abc");
    }
}
