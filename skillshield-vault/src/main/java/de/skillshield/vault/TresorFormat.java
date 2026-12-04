package de.skillshield.vault;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Dateiformat Version 1: Kopf bauen und pruefen, ver- und entschluesseln (tresor-grundlage T-3, Plan 1.2 und 1.3;
 * D-2, D-3, D-4, D-7). Die Klasse rechnet nur, sie oeffnet keine Datei und kennt keinen Zustand.
 *
 * <p><b>Dateiformat (alle Zahlen vorzeichenlos, hoechstwertiges Byte zuerst):</b>
 * <pre>
 * Offset Laenge Feld
 *      0      8 Kennung ASCII SKSHTRES = 53 4B 53 48 54 52 45 53
 *      8      2 Formatversion 00 01; jeder andere Wert ist "nicht lesbar"
 *     10      1 Verfahren 01 = PBKDF2-HMAC-SHA-256, Schluessel 32 Byte, AES-256-GCM, Tag 128 Bit
 *     11      4 Iterationszahl, 100 000 bis 1 000 000 (beide einschliesslich); Standard 1 000 000
 *     15     16 Salt, aus SecureRandom; neu bei Einrichten, Passwort aendern, Zuruecksetzen
 *     31     12 Nonce, aus SecureRandom, bei jedem Schreiben neu
 *     43      4 Chiffratlaenge L, gleich Dateigroesse minus 47, 16 bis 1 049 185
 *     47      L Chiffretext und Tag (AES/GCM/NoPadding; die letzten 16 Byte sind der Tag)
 * </pre>
 * Der Kopf sind die Bytes 0 bis 46 (47 Byte). <b>Die zugehoerigen Daten (AAD) der GCM-Pruefung sind der ganze
 * Kopf</b>: jede Aenderung eines Kopfbytes, die die Strukturpruefung besteht, laesst die Entschluesselung scheitern.
 * Der Schluessel ist {@code PBKDF2WithHmacSHA256} ueber das Passwort in NFC, den Salt und die Iterationszahl aus dem
 * Kopf mit 256 Bit ({@link Schluesselableitung}). Der Klartext ist der Aufbau aus {@link Eintraege}; die Namen der
 * Eintraege stehen nur dort (G-5). Die kleinste gueltige Datei hat 63 Byte, ein leerer Tresor 64, die groesste
 * gueltige 1 049 232 Byte; gelesen wird nie mehr als {@link #MAX_DATEI} (1 MiB plus 1 KiB) plus ein Byte.
 *
 * <p><b>Pruefreihenfolge beim Lesen (Plan 1.3, D-4):</b> erst die Struktur ohne Ableitung
 * ({@link #pruefeStruktur(byte[])}: Laenge, Kennung, Version, Verfahren, Iterationszahl im Bereich, Chiffratlaenge),
 * jeder Verstoss ist {@link Ausgang#NICHT_LESBAR}; erst danach die Ableitung mit Salt und Iterationszahl aus der Datei
 * und die GCM-Entschluesselung mit dem ganzen Kopf als AAD; {@link AEADBadTagException} ist
 * {@link Ausgang#PASSWORT_FALSCH_ODER_VERAENDERT}, ohne Teilklartext (es wird immer ueber das ganze Chiffrat
 * entschluesselt, das JDK gibt bei einem Fehler nichts heraus); zuletzt wird der Klartext zerlegt, ein Verstoss ist
 * {@link Ausgang#NICHT_LESBAR}. Mehr Ausgaenge gibt es nach aussen nicht (S-3). Die Regeln fuer die Passwortlaenge
 * (12 bis 128 Zeichen) gehoeren zum Entsperren im Tresor (T-4) und sind hier nicht enthalten.
 *
 * <p><b>Zufall und Nonce (S-1, Nachtrag zu T-2, Punkt 5 und 7):</b> Salt und Nonce kommen aus genau einem
 * {@code new SecureRandom()} (Standardquelle des Systems) in dieser Klasse, nicht von aussen austauschbar. Die
 * Nonce wird je Verschluesselung frisch erzeugt ({@code nextBytes} auf einem neuen 12-Byte-Feld), mit einer neuen
 * {@link Cipher}-Instanz; kein Zaehler, keine Zeit, kein Seed, nie eine gehaltene Nonce. Es gibt genau eine Stelle,
 * die verschluesselt ({@link #verschluesselnMitNonce}). Der Einstieg mit vorgegebener Nonce
 * ({@link #verschluesselnMitVorgaben}) ist nur fuer den eingefrorenen Formatvektor da, paketintern und per
 * Waechtertest vor Aufrufen aus dem Produktivcode geschuetzt.
 *
 * <p><b>Bekannte Grenzen dieser Klasse:</b> G-1 PBKDF2 statt Argon2id, nicht speicherhart (Test
 * {@code bekannteGrenze_g1} in {@code TresorFormatTest}); G-5 die Datei ist als Tresor erkennbar: Kennung, Parameter,
 * ungefaehre Groesse (Test {@code bekannteGrenze_g5}); G-2 Schluessel und Klartext liegen im Speicher, das JDK kann
 * Kopien nicht garantiert loeschen; G-8 ein aelterer gueltiger Stand wird nicht erkannt; G-11 die Iterationszahl
 * steht in der Datei und wird nie automatisch erhoeht. Die Tests zu G-2, G-8 und G-11 gehoeren zum Tresor (T-4).
 *
 * <p>Meldungen und {@code toString()}: nur feste Texte, nie Passwort, Schluessel, Klartext, Salt, Nonce,
 * Iterationszahl oder eine weitergereichte Ursache.
 */
final class TresorFormat {

    /** Kennung {@code SKSHTRES}. */
    private static final byte[] KENNUNG = {0x53, 0x4B, 0x53, 0x48, 0x54, 0x52, 0x45, 0x53};
    /** Formatversion 1. */
    static final int VERSION = 1;
    /** Verfahrenskennung 1: PBKDF2-HMAC-SHA-256, AES-256-GCM, Tag 128 Bit. */
    static final int VERFAHREN = 1;
    /** Laenge des Kopfes (und der AAD) in Byte. */
    static final int KOPF_BYTES = 47;
    static final int SALT_BYTES = 16;
    static final int NONCE_BYTES = 12;
    /** Laenge des GCM-Tags in Byte (128 Bit). */
    static final int TAG_BYTES = 16;
    /** Kleinste Iterationszahl, die gelesen wird (Herabstufung ausgeschlossen, S-2). */
    static final int MIN_ITERATIONEN = 100_000;
    /** Groesste Iterationszahl, die gelesen wird (Rechenzeit einer veraenderten Datei begrenzt, S-2). */
    static final int MAX_ITERATIONEN = 1_000_000;
    /** Iterationszahl beim Anlegen (Nachtrag zu T-1, Punkt 4). */
    static final int STANDARD_ITERATIONEN = 1_000_000;
    /** Kleinste gueltige Datei: Kopf plus Tag. */
    static final int MIN_DATEI = KOPF_BYTES + TAG_BYTES;
    /** Groesste Datei, die gelesen wird: 1 MiB plus 1 KiB. */
    static final int MAX_DATEI = 1_049_600;
    /** Kleinstes Chiffrat: nur der Tag (leerer Klartext). */
    static final int MIN_CHIFFRAT = TAG_BYTES;
    /** Groesstes Chiffrat: groesster Klartext plus Tag. */
    static final int MAX_CHIFFRAT = Eintraege.MAX_KLARTEXT + TAG_BYTES;

    private static final int OFFSET_VERSION = 8;
    private static final int OFFSET_VERFAHREN = 10;
    private static final int OFFSET_ITERATIONEN = 11;
    private static final int OFFSET_SALT = 15;
    private static final int OFFSET_NONCE = 31;
    private static final int OFFSET_LAENGE = 43;

    private static final SecureRandom ZUFALL = new SecureRandom();

    /** Die Ausgaenge einer Entschluesselung (Plan 1.3); nach aussen gibt es keine weitere Unterscheidung. */
    enum Ausgang { OK, NICHT_LESBAR, PASSWORT_FALSCH_ODER_VERAENDERT }

    /**
     * Ergebnis einer Entschluesselung. Die Eintraege gibt es nur bei {@link Ausgang#OK}, sonst ist die Map leer
     * (kein Teilklartext). {@code toString()} nennt nur den Ausgang.
     */
    record Entschluesselt(Ausgang ausgang, SortedMap<String, byte[]> eintraege) {
        @Override
        public String toString() {
            return "Entschluesselt[" + ausgang + "]";
        }
    }

    private TresorFormat() {
    }

    // ------------------------------------------------------------------------------------ Zufall

    /** 16 frische Byte aus {@link SecureRandom}: neuer Salt (Einrichten, Passwort aendern, Zuruecksetzen). */
    static byte[] neuerSalt() {
        byte[] salt = new byte[16];
        ZUFALL.nextBytes(salt);
        return salt;
    }

    // ------------------------------------------------------------------------------------ Kopf

    /** Vorzeichenlose 32-Bit-Zahl, hoechstwertiges Byte zuerst (auch fuer {@code Eintraege}). */
    static long zahl32(byte[] b, int offset) {
        return ((b[offset] & 0xFFL) << 24) | ((b[offset + 1] & 0xFFL) << 16) | ((b[offset + 2] & 0xFFL) << 8)
                | (b[offset + 3] & 0xFFL);
    }

    /**
     * Strukturpruefung ohne Ableitung (Plan 1.3, Punkt 2): Laenge 63 bis 1 049 600, Kennung, Version 1, Verfahren 1,
     * Iterationszahl (vorzeichenlos gelesen) 100 000 bis 1 000 000, Chiffratlaenge gleich Dateigroesse minus 47 und
     * 16 bis 1 049 185. Jeder Verstoss ergibt ein leeres Ergebnis; es wird nichts abgeleitet.
     */
    static Optional<Kopf> pruefeStruktur(byte[] datei) {
        if (datei == null || datei.length < MIN_DATEI || datei.length > MAX_DATEI) {
            return Optional.empty();
        }
        for (int i = 0; i < KENNUNG.length; i++) {
            if (datei[i] != KENNUNG[i]) {
                return Optional.empty();
            }
        }
        long version = ((datei[OFFSET_VERSION] & 0xFFL) << 8) | (datei[OFFSET_VERSION + 1] & 0xFFL);
        if (version != VERSION || (datei[OFFSET_VERFAHREN] & 0xFF) != VERFAHREN) {
            return Optional.empty();
        }
        long iterationen = zahl32(datei, OFFSET_ITERATIONEN);
        if (iterationen < MIN_ITERATIONEN || iterationen > MAX_ITERATIONEN) {
            return Optional.empty();
        }
        long laenge = zahl32(datei, OFFSET_LAENGE);
        if (laenge != (long) datei.length - KOPF_BYTES || laenge < MIN_CHIFFRAT || laenge > MAX_CHIFFRAT) {
            return Optional.empty();
        }
        return Optional.of(new Kopf((int) iterationen, Arrays.copyOfRange(datei, OFFSET_SALT, OFFSET_NONCE),
                Arrays.copyOfRange(datei, OFFSET_NONCE, OFFSET_LAENGE), (int) laenge));
    }

    /**
     * Baut den Kopf (47 Byte). Pruefen der Bereiche wie beim Lesen; ein Verstoss ist ein Programmfehler
     * ({@link IllegalArgumentException} mit festem Text).
     */
    static byte[] kopfBauen(int iterationen, byte[] salt, byte[] nonce, int chiffratLaenge) {
        if (iterationen < MIN_ITERATIONEN || iterationen > MAX_ITERATIONEN) {
            throw new IllegalArgumentException("iterationen");
        }
        if (salt == null || salt.length != SALT_BYTES) {
            throw new IllegalArgumentException("salt");
        }
        if (nonce == null || nonce.length != NONCE_BYTES) {
            throw new IllegalArgumentException("nonce");
        }
        if (chiffratLaenge < MIN_CHIFFRAT || chiffratLaenge > MAX_CHIFFRAT) {
            throw new IllegalArgumentException("laenge");
        }
        ByteBuffer kopf = ByteBuffer.allocate(KOPF_BYTES);
        kopf.put(KENNUNG);
        kopf.putShort((short) VERSION);
        kopf.put((byte) VERFAHREN);
        kopf.putInt(iterationen);
        kopf.put(salt);
        kopf.put(nonce);
        kopf.putInt(chiffratLaenge);
        return kopf.array();
    }

    // ------------------------------------------------------------------------------------ Verschluesseln

    /**
     * Verschluesselt den Klartext (Aufbau nach {@link Eintraege}) mit einem schon abgeleiteten Schluessel und gibt
     * die ganze Datei zurueck. {@code salt} und {@code iterationen} muessen die sein, aus denen der Schluessel
     * stammt (das wird nicht geprueft, der Tresor merkt sie sich, G-11). Die Nonce ist bei jedem Aufruf frisch.
     * Schluessel und Klartext gehoeren dem Aufrufer; er ueberschreibt sie nach Gebrauch.
     */
    static byte[] verschluesseln(byte[] schluessel, byte[] salt, int iterationen, byte[] klartext) {
        byte[] nonce = new byte[12];
        ZUFALL.nextBytes(nonce);
        return verschluesselnMitNonce(schluessel, salt, iterationen, nonce, klartext);
    }

    /**
     * Wie {@link #verschluesseln}, aber mit vorgegebener Nonce. Nur fuer den eingefrorenen Formatvektor (Nachtrag zu
     * T-2, Punkt 6c): kein Produktivcode darf das aufrufen, ein Waechtertest prueft es.
     */
    static byte[] verschluesselnMitVorgaben(byte[] schluessel, byte[] salt, int iterationen, byte[] nonce,
            byte[] klartext) {
        return verschluesselnMitNonce(schluessel, salt, iterationen, nonce, klartext);
    }

    /** Die einzige Verschluesselungsstelle: neue Cipher-Instanz, ganzer Kopf als AAD, 128-Bit-Tag. */
    private static byte[] verschluesselnMitNonce(byte[] schluessel, byte[] salt, int iterationen, byte[] nonce,
            byte[] klartext) {
        if (schluessel == null || schluessel.length != Schluesselableitung.SCHLUESSEL_BYTES) {
            throw new IllegalArgumentException("schluessel");
        }
        if (klartext == null || klartext.length > Eintraege.MAX_KLARTEXT) {
            throw new IllegalArgumentException("klartext");
        }
        byte[] kopf = kopfBauen(iterationen, salt, nonce, klartext.length + TAG_BYTES);
        byte[] chiffrat = null;
        try {
            Cipher chiffre = Cipher.getInstance("AES/GCM/NoPadding");
            chiffre.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "AES"),
                    new GCMParameterSpec(TAG_BYTES * 8, nonce));
            chiffre.updateAAD(kopf);
            chiffrat = chiffre.doFinal(klartext);
            if (chiffrat.length != klartext.length + TAG_BYTES) {
                throw new IllegalStateException("Verschluesselung");
            }
            byte[] datei = new byte[KOPF_BYTES + chiffrat.length];
            System.arraycopy(kopf, 0, datei, 0, KOPF_BYTES);
            System.arraycopy(chiffrat, 0, datei, KOPF_BYTES, chiffrat.length);
            return datei;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Verschluesselung");
        } finally {
            if (chiffrat != null) {
                Arrays.fill(chiffrat, (byte) 0);
            }
        }
    }

    // ------------------------------------------------------------------------------------ Entschluesseln

    /**
     * Prueft und entschluesselt (Plan 1.3): Struktur ohne Ableitung; dann Ableitung mit Salt und Iterationszahl aus
     * der Datei; dann {@link #entschluesselnMitSchluessel}. Das uebergebene Passwort wird nicht veraendert (der
     * Aufrufer ueberschreibt es); der abgeleitete Schluessel wird hier ueberschrieben. Keine Regel zur
     * Passwortlaenge (T-4).
     */
    static Entschluesselt entschluesseln(byte[] datei, char[] passwort) {
        Optional<Kopf> kopf = pruefeStruktur(datei);
        if (kopf.isEmpty()) {
            return new Entschluesselt(Ausgang.NICHT_LESBAR, new TreeMap<>());
        }
        byte[] schluessel = Schluesselableitung.ableiten(passwort, kopf.get().salt(), kopf.get().iterationen());
        try {
            return entschluesselnMitKopf(datei, kopf.get(), schluessel);
        } finally {
            Arrays.fill(schluessel, (byte) 0);
        }
    }

    /**
     * Wie {@link #entschluesseln}, aber mit einem vom Aufrufer schon abgeleiteten Schluessel (keine Ableitung):
     * Struktur, GCM mit dem ganzen Kopf als AAD, Klartext zerlegen. Fuer den entsperrten Tresor, der Schluessel,
     * Salt und Iterationszahl der Datei merkt.
     */
    static Entschluesselt entschluesselnMitSchluessel(byte[] datei, byte[] schluessel) {
        Optional<Kopf> kopf = pruefeStruktur(datei);
        if (kopf.isEmpty()) {
            return new Entschluesselt(Ausgang.NICHT_LESBAR, new TreeMap<>());
        }
        return entschluesselnMitKopf(datei, kopf.get(), schluessel);
    }

    private static Entschluesselt entschluesselnMitKopf(byte[] datei, Kopf kopf, byte[] schluessel) {
        if (schluessel == null || schluessel.length != Schluesselableitung.SCHLUESSEL_BYTES) {
            throw new IllegalArgumentException("schluessel");
        }
        byte[] klartext = null;
        try {
            Cipher chiffre = Cipher.getInstance("AES/GCM/NoPadding");
            chiffre.init(Cipher.DECRYPT_MODE, new SecretKeySpec(schluessel, "AES"),
                    new GCMParameterSpec(TAG_BYTES * 8, kopf.nonce()));
            chiffre.updateAAD(datei, 0, KOPF_BYTES);
            klartext = chiffre.doFinal(datei, KOPF_BYTES, kopf.chiffratLaenge());
            Optional<SortedMap<String, byte[]>> eintraege = Eintraege.zerlegen(klartext);
            if (eintraege.isEmpty()) {
                return new Entschluesselt(Ausgang.NICHT_LESBAR, new TreeMap<>());
            }
            return new Entschluesselt(Ausgang.OK, eintraege.get());
        } catch (AEADBadTagException e) {
            return new Entschluesselt(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, new TreeMap<>());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Entschluesselung");
        } finally {
            if (klartext != null) {
                Arrays.fill(klartext, (byte) 0);
            }
        }
    }
}
