package de.skillshield.vault;

import java.nio.CharBuffer;
import java.security.GeneralSecurityException;
import java.text.Normalizer;
import java.util.Arrays;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.security.auth.DestroyFailedException;

/**
 * Die einzige Stelle des Produkts, an der aus einem Passwort ein Schluessel abgeleitet wird (tresor-grundlage T-3,
 * Plan 1.2 und 1.5; D-2, D-5, D-11; Nachtrag zu T-2, Punkt 3 und 6c). PBKDF2 mit HMAC-SHA-256
 * ({@code PBKDF2WithHmacSHA256}), 256 Bit Schluessellaenge, Salt und Iterationszahl aus dem Aufruf. Ein Waechtertest
 * ({@code VaultQuellenWaechterTest}) belegt, dass es im Produkt keine zweite Stelle mit {@code PBKDF2} oder
 * {@code SecretKeyFactory} gibt.
 *
 * <p><b>NFC (D-5, G-14).</b> Das Passwort wird vor der Ableitung in die Unicode-Normalform NFC gebracht, damit
 * {@code ue} als ein Zeichen und {@code u} plus Trema denselben Schluessel ergeben. Vorpruefung ohne
 * {@code Normalizer}: Sind alle Zeichen kleiner als U+0300, liegt das Passwort sicher in NFC vor; dann wird nur das
 * Feld kopiert, und es entsteht kein {@code String}. Nur sonst wird der {@code Normalizer} benutzt; er ruft
 * intern {@code toString()} auf, ueber die Eingabe und fuer das Ergebnis entstehen dabei bis zu zwei nicht
 * loeschbare {@code String}-Kopien des Passworts, die bis zur Speicherbereinigung im Speicher bleiben (G-14). Davon
 * sind Passwoerter nur aus Zeichen unter U+0300 (ASCII, deutsche Umlaute und scharfes S als Einzelzeichen, uebliche
 * westeuropaeische Buchstaben) nicht betroffen; Zeichen ab U+0300 sind kombinierende Zeichen, aber auch zum Beispiel
 * das Euro-Zeichen, griechische oder kyrillische Buchstaben und Emoji. Dass im ersten Zweig kein {@code String}
 * entsteht, ist durch keinen Verhaltenstest beobachtbar; es ist ueber den Waechtertest abgesichert (der Zweig
 * enthaelt keinen {@code Normalizer}-, {@code CharBuffer}- oder {@code String}-Aufruf, und
 * {@code Normalizer.isNormalized} ist im Produkt verboten). Das uebergebene Feld wird hier nie veraendert; das
 * Ueberschreiben des eigenen Feldes ist Sache des Aufrufers.
 *
 * <p><b>Aufraeumen (G-2).</b> Das Schluesselobjekt des JDK bleibt lokal und wird sofort verworfen. Mit
 * {@code PBEKeySpec.clearPassword()} wird die Kopie im Spezifikationsobjekt geloescht, die eigene NFC-Kopie wird
 * ueberschrieben, und {@code destroy()} wird nur versucht: das JDK unterstuetzt es fuer diese Schluesselobjekte
 * nicht, der Fehler wird ignoriert. Das JDK haelt intern weitere Kopien, die erst die Speicherbereinigung freigibt.
 * Die zurueckgegebenen 32 Schluesselbytes gehoeren dem Aufrufer, der sie nach Gebrauch ueberschreibt.
 *
 * <p><b>Ableitungszaehler.</b> {@link #ableitungen()} zaehlt die begonnenen Ableitungen dieser Laufzeit. Er ist ein
 * bewusst vorgesehener Haken fuer den Pruefstand (Nachweis "keine Ableitung vor bestandener Struktur"), nur lesbar und
 * paketintern; ein Waechtertest schuetzt ihn vor Aufrufen aus dem Produktivcode.
 *
 * <p>Fehler: ungueltige Argumente und Ausnahmen des JDK werden zu Ausnahmen mit festem Text ohne Ursache; nie ein
 * Passwort, Salt oder eine Iterationszahl in einer Meldung.
 */
final class Schluesselableitung {

    /** Laenge des abgeleiteten Schluessels in Byte (AES-256). */
    static final int SCHLUESSEL_BYTES = 32;

    private static final int SCHLUESSEL_BITS = SCHLUESSEL_BYTES * 8;
    private static int zaehler;

    private Schluesselableitung() {
    }

    /** Zahl der bisher begonnenen Ableitungen (nur lesbar, paketintern, nur fuer den Pruefstand und Tests). */
    static synchronized int ableitungen() {
        return zaehler;
    }

    private static synchronized void gezaehlt() {
        zaehler++;
    }

    /**
     * Leitet den Schluessel ab. Salt 16 Byte, Iterationszahl 100 000 bis 1 000 000; sonst
     * {@link IllegalArgumentException} (ohne dass abgeleitet oder gezaehlt wird). Das Passwort wird nicht veraendert.
     */
    static byte[] ableiten(char[] passwort, byte[] salt, int iterationen) {
        argumentePruefen(passwort, salt, iterationen);
        char[] normal = nfc(passwort);
        try {
            return ableitenAusNfc(normal, salt, iterationen);
        } finally {
            Arrays.fill(normal, '\0');
        }
    }

    /**
     * Wie {@link #ableiten}, aber das Passwort liegt schon in NFC vor ({@link #nfc(char[])}): es wird nicht noch einmal
     * angeglichen, damit ein Passwort ab U+0300 je Vorgang nur einmal den {@code Normalizer} durchlaeuft (G-14). Das
     * uebergebene Feld wird nicht veraendert; der Aufrufer ueberschreibt es. Die Pruefung der Argumente ist dieselbe.
     */
    static byte[] ableitenAusNfc(char[] normal, byte[] salt, int iterationen) {
        argumentePruefen(normal, salt, iterationen);
        PBEKeySpec spec = null;
        SecretKey schluessel = null;
        try {
            spec = new PBEKeySpec(normal, salt, iterationen, SCHLUESSEL_BITS);
            gezaehlt();
            schluessel = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec);
            byte[] bytes = schluessel.getEncoded();
            if (bytes == null || bytes.length != SCHLUESSEL_BYTES) {
                throw new IllegalStateException("Ableitung");
            }
            return bytes;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ableitung");
        } finally {
            if (spec != null) {
                spec.clearPassword();
            }
            verwerfen(schluessel);
        }
    }

    /** Gemeinsame Argumentpruefung beider Einstiege: {@code null}, Salt-Laenge, Iterationszahl im Bereich. */
    private static void argumentePruefen(char[] passwort, byte[] salt, int iterationen) {
        if (passwort == null) {
            throw new NullPointerException("passwort");
        }
        if (salt == null) {
            throw new NullPointerException("salt");
        }
        if (salt.length != TresorFormat.SALT_BYTES) {
            throw new IllegalArgumentException("salt");
        }
        if (iterationen < TresorFormat.MIN_ITERATIONEN || iterationen > TresorFormat.MAX_ITERATIONEN) {
            throw new IllegalArgumentException("iterationen");
        }
    }

    /** Alle Zeichen unter U+0300: sicher in NFC (kein Normalizer, kein String). */
    private static boolean nurUnterU0300(char[] passwort) {
        for (char c : passwort) {
            if (c >= 0x0300) {
                return false;
            }
        }
        return true;
    }

    /**
     * Bringt das Passwort in NFC; Kopie, das Original bleibt unveraendert; die Kopie gehoert dem Aufrufer, der sie
     * ueberschreibt. Paketintern, weil der Tresor und die Passwortregel (T-4) die Laenge und die Gleichheit in NFC
     * pruefen und dafuer denselben, einzigen {@code Normalizer}-Aufruf des Moduls benutzen (G-14).
     */
    static char[] nfc(char[] passwort) {
        if (nurUnterU0300(passwort)) {
            return Arrays.copyOf(passwort, passwort.length);
        }
        return Normalizer.normalize(CharBuffer.wrap(passwort), Normalizer.Form.NFC).toCharArray();
    }

    /** Versucht {@code destroy()}; das JDK unterstuetzt es hier nicht, der Fehler wird ignoriert (G-2). */
    private static void verwerfen(SecretKey schluessel) {
        if (schluessel == null) {
            return;
        }
        try {
            schluessel.destroy();
        } catch (DestroyFailedException e) {
            // erwartet: nicht unterstuetzt; die Bytes liegen beim Aufrufer, der sie ueberschreibt
        }
    }
}
