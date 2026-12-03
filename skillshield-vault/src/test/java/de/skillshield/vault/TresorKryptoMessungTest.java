package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.CharBuffer;
import java.security.GeneralSecurityException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import javax.security.auth.DestroyFailedException;
import javax.security.auth.Destroyable;
import org.junit.jupiter.api.Test;

/**
 * Messung des echten Verhaltens von JDK 21 bei Schluesselableitung und Verschluesselung (tresor-grundlage T-1, Plan
 * Kap. 7.1, V-6 und V-7; Anforderung AK-20, AK-30): Dauer von PBKDF2-HMAC-SHA-256 mit 100 000, 600 000 und 1 000 000
 * Iterationen, Unterstuetzung von {@code destroy()} bei Schluesselobjekten, dazu die Verfuegbarkeit der Verfahren des
 * Plans (AES-256-GCM mit Zusatzdaten, {@code Normalizer.isNormalized} fuer {@code CharBuffer}). Ab Abnahme von T-1
 * sind die Ist-Werte eingefroren (Plan 6.2). Kein Produktcode, keine Datei; Passwoerter sind erkennbar erfundene
 * Testwerte. Meldungen nennen nur Fall-IDs, Zahlen und Klassennamen, nie ein Passwort oder einen Schluessel.
 *
 * <p>Gemessen am 03.12.2026 (Windows 11, Temurin 21.0.13), je Wert die Millisekunden der schnellsten von fuenf
 * Ableitungen: 100 000 Iterationen etwa 25 ms, 600 000 etwa 110 ms, 1 000 000 etwa 190 ms. Die Plan-Grenzen
 * (0,4 s, 2 s, 3,5 s) werden um mehr als das Zehnfache unterschritten; V-6 ist bestaetigt. {@code destroy()}
 * wird weder vom Ergebnis von {@code generateSecret} ({@code PBKDF2KeyImpl}) noch von {@code SecretKeySpec}
 * unterstuetzt: beide sind {@link Destroyable}, werfen aber {@link DestroyFailedException}, {@code isDestroyed()}
 * bleibt {@code false}, {@code getEncoded()} liefert weiter den Schluessel (V-7: Grenze G-2 gilt). Zusaetzlich
 * haelt das Ergebnis von {@code generateSecret} intern eine Kopie des Passworts und einen mit dem Passwort
 * geschluesselten Mac; beides wird erst durch die Speicherbereinigung freigegeben und ist von aussen nicht
 * loeschbar (Nachtrag zu T-1, Punkt 5). Das wird hier nicht durch Reflexion in JDK-Interna geprueft.
 */
class TresorKryptoMessungTest {

    /** Erkennbar erfundenes Testpasswort (kein echtes, kein ueblicher Wert). */
    private static final char[] TESTPASSWORT = "Beispiel-Tresor-Passwort-7".toCharArray();

    private static final int MIN_ITERATIONEN = 100_000;
    /**
     * Gemessen werden drei Stufen: 100 000 (untere Lesegrenze), 600 000 (OWASP-Richtwert) und 1 000 000
     * (Produktstandard laut berichtigtem Nachtrag und obere Lesegrenze).
     */
    private static final int OWASP_ITERATIONEN = 600_000;
    private static final int MAX_ITERATIONEN = 1_000_000;

    private static SecretKeyFactory fabrik() throws NoSuchAlgorithmException {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
    }

    private static SecretKey ableiten(SecretKeyFactory fabrik, int iterationen) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(TESTPASSWORT.clone(), new byte[16], iterationen, 256);
        try {
            return fabrik.generateSecret(spec);
        } finally {
            spec.clearPassword();
        }
    }

    /** Millisekunden der schnellsten Ableitung aus {@code versuche} Laeufen (nach einem Aufwaermlauf). */
    private static long schnellsteMillisekunden(int iterationen, int versuche) throws GeneralSecurityException {
        SecretKeyFactory fabrik = fabrik();
        ableiten(fabrik, MIN_ITERATIONEN);
        long schnellste = Long.MAX_VALUE;
        for (int i = 0; i < versuche; i++) {
            long start = System.nanoTime();
            SecretKey schluessel = ableiten(fabrik, iterationen);
            long dauer = (System.nanoTime() - start) / 1_000_000L;
            assertEquals(32, schluessel.getEncoded().length, "Schluessellaenge 32 Byte");
            schnellste = Math.min(schnellste, dauer);
        }
        return schnellste;
    }

    // ------------------------------------------------------------------ V-6: Dauer der Ableitung

    @Test
    void v6_pbkdf2_100000Iterationen_hoechstens400Millisekunden() throws GeneralSecurityException {
        long ms = schnellsteMillisekunden(MIN_ITERATIONEN, 5);

        assertTrue(ms <= 400, "100000 Iterationen: " + ms + " ms (Plan: hoechstens 400 ms)");
    }

    @Test
    void v6_pbkdf2_600000Iterationen_hoechstens2Sekunden() throws GeneralSecurityException {
        long ms = schnellsteMillisekunden(OWASP_ITERATIONEN, 3);

        assertTrue(ms <= 2000, "600000 Iterationen: " + ms + " ms (Plan: hoechstens 2000 ms)");
    }

    @Test
    void v6_pbkdf2_1000000Iterationen_hoechstens3500Millisekunden() throws GeneralSecurityException {
        long ms = schnellsteMillisekunden(MAX_ITERATIONEN, 3);

        assertTrue(ms <= 3500, "1000000 Iterationen: " + ms + " ms (Plan: hoechstens 3500 ms)");
    }

    @Test
    void v6_pbkdf2_mehrIterationenDauernLaenger_undGleicheEingabeGleicherSchluessel() throws GeneralSecurityException {
        SecretKeyFactory fabrik = fabrik();
        SecretKey a = ableiten(fabrik, MIN_ITERATIONEN);
        SecretKey b = ableiten(fabrik, MIN_ITERATIONEN);
        SecretKey c = ableiten(fabrik, MIN_ITERATIONEN + 1);

        assertTrue(Arrays.equals(a.getEncoded(), b.getEncoded()), "gleiche Eingabe, gleicher Schluessel");
        assertFalse(Arrays.equals(a.getEncoded(), c.getEncoded()), "andere Iterationszahl, anderer Schluessel");
        assertTrue(schnellsteMillisekunden(MAX_ITERATIONEN, 2) > schnellsteMillisekunden(MIN_ITERATIONEN, 2),
                "zehnfache Iterationszahl dauert laenger");
    }

    // ------------------------------------------------------------------ V-7: destroy() bei Schluesselobjekten

    @Test
    void v7_generateSecretErgebnis_istDestroyable_destroyWirftDestroyFailedException() throws GeneralSecurityException {
        SecretKey schluessel = ableiten(fabrik(), MIN_ITERATIONEN);

        // Das generateSecret-Ergebnis haelt intern eine Passwortkopie und einen geschluesselten Mac, die von aussen
        // nicht loeschbar sind (Nachtrag zu T-1, Punkt 5); darum das Schluesselobjekt nur lokal halten.
        assertTrue(schluessel.getClass().getName().equals("com.sun.crypto.provider.PBKDF2KeyImpl"),
                "JDK-Implementierung geaendert, V-7 neu messen");
        assertTrue(schluessel instanceof Destroyable, "Destroyable");
        Destroyable d = (Destroyable) schluessel;
        assertFalse(d.isDestroyed(), "vorher nicht zerstoert");
        assertThrows(DestroyFailedException.class, d::destroy);
        assertFalse(d.isDestroyed(), "nachher nicht zerstoert");
        assertEquals(32, schluessel.getEncoded().length, "getEncoded liefert weiter den Schluessel");
    }

    @Test
    void v7_secretKeySpec_istDestroyable_destroyWirftDestroyFailedException() {
        SecretKeySpec schluessel = new SecretKeySpec(new byte[32], "AES");

        assertTrue(schluessel instanceof Destroyable, "Destroyable");
        assertFalse(schluessel.isDestroyed(), "vorher nicht zerstoert");
        assertThrows(DestroyFailedException.class, schluessel::destroy);
        assertFalse(schluessel.isDestroyed(), "nachher nicht zerstoert");
        assertEquals(32, schluessel.getEncoded().length, "getEncoded liefert weiter den Schluessel");
    }

    @Test
    void v7_pbeKeySpec_clearPasswordLoeschtDasPasswort_getPasswordDanachWirftIllegalState() {
        char[] kopie = TESTPASSWORT.clone();
        PBEKeySpec spec = new PBEKeySpec(kopie, new byte[16], MIN_ITERATIONEN, 256);

        assertEquals(TESTPASSWORT.length, spec.getPassword().length, "Passwort der Spezifikation");
        spec.clearPassword();

        assertThrows(IllegalStateException.class, spec::getPassword);
        assertTrue(Arrays.equals(kopie, TESTPASSWORT), "PBEKeySpec haelt eine eigene Kopie: das Feld des Aufrufers "
                + "bleibt unveraendert und muss vom Aufrufer selbst ueberschrieben werden");
    }

    // ------------------------------------------------------------------ weitere Annahmen des Plans (1.2, 1.5)

    @Test
    void aesGcm_256Bit_mitZusatzdaten_verschluesseltUndEntschluesselt_beiAenderungBadTag() throws Exception {
        byte[] schluessel = new byte[32];
        byte[] nonce = new byte[12];
        byte[] kopf = new byte[47];
        new SecureRandom().nextBytes(schluessel);
        byte[] klartext = {0};
        Cipher chiffre = Cipher.getInstance("AES/GCM/NoPadding");
        chiffre.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "AES"), new GCMParameterSpec(128, nonce));
        chiffre.updateAAD(kopf);
        byte[] chiffrat = chiffre.doFinal(klartext);

        assertEquals(klartext.length + 16, chiffrat.length, "Chiffrat = Klartext plus 16 Byte Tag");
        Cipher zurueck = Cipher.getInstance("AES/GCM/NoPadding");
        zurueck.init(Cipher.DECRYPT_MODE, new SecretKeySpec(schluessel, "AES"), new GCMParameterSpec(128, nonce));
        zurueck.updateAAD(kopf);
        assertTrue(Arrays.equals(klartext, zurueck.doFinal(chiffrat)), "Entschluesselung liefert den Klartext");

        byte[] andererKopf = kopf.clone();
        andererKopf[11] ^= 1;
        Cipher falsch = Cipher.getInstance("AES/GCM/NoPadding");
        falsch.init(Cipher.DECRYPT_MODE, new SecretKeySpec(schluessel, "AES"), new GCMParameterSpec(128, nonce));
        falsch.updateAAD(andererKopf);
        assertThrows(AEADBadTagException.class, () -> falsch.doFinal(chiffrat), "veraenderter Kopf (AAD)");
    }

    @Test
    void normalizer_isNormalized_gibtEsFuerCharBuffer_undErkenntNichtNfc() {
        String umlaut = Character.toString(0x00E4);
        String zerlegt = "a" + Character.toString(0x0308);
        char[] nfc = (umlaut + "bc").toCharArray();
        char[] nfd = (zerlegt + "bc").toCharArray();

        assertTrue(Normalizer.isNormalized(CharBuffer.wrap(nfc), Normalizer.Form.NFC), "NFC erkannt");
        assertFalse(Normalizer.isNormalized(CharBuffer.wrap(nfd), Normalizer.Form.NFC), "NFD nicht als NFC");
        assertNotNull(Normalizer.normalize(CharBuffer.wrap(nfd), Normalizer.Form.NFC));
        assertEquals(3, Normalizer.normalize(CharBuffer.wrap(nfd), Normalizer.Form.NFC).length());
    }
}
