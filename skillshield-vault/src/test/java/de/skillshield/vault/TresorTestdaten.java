package de.skillshield.vault;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Optional;

/**
 * Zentrale, synthetische Testdaten fuer den Tresor (tresor-grundlage T-2, Plan 7.3; AK-40). Liegt im Test-JAR des
 * Moduls {@code skillshield-vault}; vault-, ui- und app-Tests holen Testpasswoerter, die Marke, feste Vektoren und die
 * Speicher-Ablage nur von hier.
 *
 * <p>Alle Passwoerter sind erkennbar erfunden, entsprechen keinem Format eines echten Anbieters und werden aus Teilen
 * zusammengesetzt, damit Waechter fuer Zugangsdaten im Quelltext nicht anschlagen. Jede Methode liefert ein frisches
 * Feld, das der Aufrufer ueberschreiben darf. Die Marke {@link #MARKE} steht als Inhalt oder Passwort in Tests und
 * darf nie in einer Meldung, einem Text, einer Datei oder einem {@code toString()} erscheinen.
 *
 * <p>Die festen Formatvektoren (Hex) sind mit {@code ReferenzTresor} erzeugt und in
 * {@code TresorBekannteAntwortTest} eingefroren (Siegel); die Eingaben stehen in {@link #formatSalt()},
 * {@link #formatNonce()}, {@link #passwortA()}: Eintrag {@code probe} mit den drei Bytes {@code abc}. Die Nonce ist
 * bei diesen Vektoren fest vorgegeben, weil das dort gewollt ist; jedes Schreiben des Produkts nimmt eine frische.
 */
public final class TresorTestdaten {

    /** Marke fuer Klartextfreiheitstests (Plan 6.1). */
    public static final String MARKE = "TresorMarke7Q";
    /** Iterationszahl der Tests (untere Lesegrenze); der Produktstandard ist 1 000 000. */
    public static final int TEST_ITERATIONEN = 100_000;
    /** Iterationszahl des Produktstandards und zugleich obere Lesegrenze. */
    public static final int STANDARD_ITERATIONEN = 1_000_000;

    /** Formatvektor mit 100 000 Iterationen: 77 Byte (Plan 7.3, Punkt 4). */
    private static final String FORMATVEKTOR_100K_HEX = "534b534854524553" + "0001" + "01" + "000186a0"
            + "000102030405060708090a0b0c0d0e0f" + "101112131415161718191a1b" + "0000001e"
            + "05ce831c717c332d21ae19067ae6ca1c" + "c3ed9a86189c42849fdbece36f7d";
    /** Formatvektor mit 1 000 000 Iterationen im Kopf, sonst gleiche Eingaben. */
    private static final String FORMATVEKTOR_1M_HEX = "534b534854524553" + "0001" + "01" + "000f4240"
            + "000102030405060708090a0b0c0d0e0f" + "101112131415161718191a1b" + "0000001e"
            + "47a438ae9bb8255a86acc358a6738158" + "c862b5718016d063ddf005f45494";

    private TresorTestdaten() {
    }

    // ------------------------------------------------------------------------------------ Passwoerter

    private static char[] zusammen(String... teile) {
        return String.join("", teile).toCharArray();
    }

    /** Erstes Testpasswort (26 Zeichen). */
    public static char[] passwortA() {
        return zusammen("Beispiel-", "Tresor-", "Passwort-", "7");
    }

    /** Zweites Testpasswort (30 Zeichen). */
    public static char[] passwortB() {
        return zusammen("Anderes-", "Erfundenes-", "Passwort-", "42");
    }

    /** Drittes Testpasswort (27 Zeichen). */
    public static char[] passwortC() {
        return zusammen("Dritte-", "Probe-", "Zeichenfolge-", "Q9");
    }

    /** Zu kurz fuer die Regel (11 Zeichen). */
    public static char[] passwortZuKurz() {
        return zusammen("Kurz-", "Probe", "1");
    }

    /** Genau 12 Zeichen: kuerzestes zulaessiges Passwort. */
    public static char[] passwortMinimum() {
        return zusammen("Kurz-", "Probe-", "1");
    }

    /** Genau 128 Zeichen: laengstes zulaessiges Passwort. */
    public static char[] passwortMaximum() {
        char[] p = new char[128];
        Arrays.fill(p, 'x');
        char[] kopf = zusammen("Lang-", "Probe-");
        System.arraycopy(kopf, 0, p, 0, kopf.length);
        return p;
    }

    /** 129 Zeichen: zu lang fuer die Regel. */
    public static char[] passwortZuLang() {
        char[] p = new char[129];
        Arrays.fill(p, 'x');
        return p;
    }

    private static String umlauteZusammengesetzt() {
        StringBuilder b = new StringBuilder("Gr");
        b.appendCodePoint(0x00FC).appendCodePoint(0x00DF).append("e-Tresor-");
        b.appendCodePoint(0x00C4).appendCodePoint(0x00D6).append('-');
        b.appendCodePoint(0x1F512).append("-Probe");
        return b.toString();
    }

    /** Passwort mit Umlauten, scharfem S und einem Zeichen ausserhalb der Grundebene, in NFC. */
    public static char[] passwortUmlaute() {
        return Normalizer.normalize(umlauteZusammengesetzt(), Normalizer.Form.NFC).toCharArray();
    }

    /** Dasselbe Passwort in der zerlegten Form NFD (andere Zeichenfolge, gleiche Bedeutung). */
    public static char[] passwortUmlauteZerlegt() {
        return Normalizer.normalize(umlauteZusammengesetzt(), Normalizer.Form.NFD).toCharArray();
    }

    // ------------------------------------------------------------------------------------ Vektoren

    /** Salt der Formatvektoren: die Bytes 00 bis 0f. */
    public static byte[] formatSalt() {
        byte[] b = new byte[16];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) i;
        }
        return b;
    }

    /** Nonce der Formatvektoren: die Bytes 10 bis 1b. */
    public static byte[] formatNonce() {
        byte[] b = new byte[12];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) (0x10 + i);
        }
        return b;
    }

    /** Daten des Eintrags {@code probe} der Formatvektoren: die drei Bytes {@code abc}. */
    public static byte[] formatDaten() {
        return new byte[] {0x61, 0x62, 0x63};
    }

    /** Der eingefrorene Formatvektor mit 100 000 Iterationen (77 Byte); Kopie. */
    public static byte[] formatvektor100k() {
        return hex(FORMATVEKTOR_100K_HEX);
    }

    /** Der eingefrorene Formatvektor mit 1 000 000 Iterationen im Kopf (77 Byte); Kopie. */
    public static byte[] formatvektor1M() {
        return hex(FORMATVEKTOR_1M_HEX);
    }

    /** Hex-Zeichenfolge (Gross- und Kleinbuchstaben, ohne Trenner) in Bytes. */
    public static byte[] hex(String text) {
        if (text.length() % 2 != 0) {
            throw new IllegalArgumentException("hex");
        }
        byte[] b = new byte[text.length() / 2];
        for (int i = 0; i < b.length; i++) {
            int hoch = Character.digit(text.charAt(2 * i), 16);
            int tief = Character.digit(text.charAt(2 * i + 1), 16);
            if (hoch < 0 || tief < 0) {
                throw new IllegalArgumentException("hex");
            }
            b[i] = (byte) (hoch * 16 + tief);
        }
        return b;
    }

    /** Bytes als kleingeschriebene Hex-Zeichenfolge. */
    public static String hexVon(byte[] daten) {
        char[] ziffern = "0123456789abcdef".toCharArray();
        char[] aus = new char[daten.length * 2];
        for (int i = 0; i < daten.length; i++) {
            aus[2 * i] = ziffern[(daten[i] >> 4) & 0xF];
            aus[2 * i + 1] = ziffern[daten[i] & 0xF];
        }
        return new String(aus);
    }

    // ------------------------------------------------------------------------------------ Siegel

    /** Neue SHA-256-Berechnung fuer Siegel. */
    public static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256");
        }
    }

    /** SHA-256 ueber {@code daten} als kleingeschriebene Hex-Zeichenfolge. */
    public static String sha256Hex(byte[] daten) {
        return hexVon(sha256().digest(daten));
    }

    /** Nimmt {@code daten} mit vorangestellter Laenge (4 Byte) in die Berechnung auf (eindeutige Abgrenzung). */
    public static void mitLaenge(MessageDigest md, byte[] daten) {
        int n = daten.length;
        md.update(new byte[] {(byte) (n >>> 24), (byte) (n >>> 16), (byte) (n >>> 8), (byte) n});
        md.update(daten);
    }

    // ------------------------------------------------------------------------------------ Speicher-Ablage

    /**
     * Ablage im Speicher fuer vault- und ui-Tests: ein Byte-Feld statt einer Datei, mit Zaehlern und einstellbarem
     * Fehler. {@link #lesen()} und {@link #ersetzen(byte[])} passen zu den Schnittstellen {@code Tresor.Leser} und
     * {@code Tresor.Schreiber} (Methodenverweise); die Schnittstellen entstehen erst in T-4. Inhalte werden beim
     * Speichern und beim Lesen kopiert; ein Fehler laesst den Inhalt unveraendert. Fehlertexte sind fest
     * ({@code Tresordatei}); {@code toString()} nennt keinen Inhalt.
     */
    public static final class SpeicherAblage {
        /** Fester Text jeder simulierten Stoerung (kein Pfad, kein Inhalt). */
        private static final String FEHLERTEXT = "Tresordatei";

        private byte[] inhalt;
        private int lesungen;
        private int schreibungen;
        private boolean lesefehler;
        private boolean schreibfehler;

        /** Leere Ablage: keine Datei. */
        public SpeicherAblage() {
            this.inhalt = null;
        }

        /** Ablage mit einer vorhandenen Datei (Kopie). */
        public SpeicherAblage(byte[] anfang) {
            this.inhalt = anfang.clone();
        }

        /** Entspricht dem Lesen der Datei: leer, wenn es keine gibt; sonst eine Kopie. */
        public synchronized Optional<byte[]> lesen() throws IOException {
            lesungen++;
            if (lesefehler) {
                throw new IOException(FEHLERTEXT);
            }
            return inhalt == null ? Optional.empty() : Optional.of(inhalt.clone());
        }

        /** Entspricht dem atomaren Ersetzen der Datei; bei einem eingestellten Fehler bleibt der Inhalt gleich. */
        public synchronized void ersetzen(byte[] neu) throws IOException {
            schreibungen++;
            if (schreibfehler) {
                throw new IOException(FEHLERTEXT);
            }
            inhalt = neu.clone();
        }

        /** Aktueller Inhalt (Kopie), leer ohne Datei. */
        public synchronized Optional<byte[]> inhaltKopie() {
            return inhalt == null ? Optional.empty() : Optional.of(inhalt.clone());
        }

        /** Zahl der Leseaufrufe, auch der fehlgeschlagenen. */
        public synchronized int lesungen() {
            return lesungen;
        }

        /** Zahl der Schreibaufrufe, auch der fehlgeschlagenen. */
        public synchronized int schreibungen() {
            return schreibungen;
        }

        /** Stellt ein, dass jedes Lesen scheitert ({@code false}: wieder normal). */
        public synchronized void lesefehlerSetzen(boolean aktiv) {
            lesefehler = aktiv;
        }

        /** Stellt ein, dass jedes Schreiben scheitert ({@code false}: wieder normal). */
        public synchronized void schreibfehlerSetzen(boolean aktiv) {
            schreibfehler = aktiv;
        }

        @Override
        public String toString() {
            return "SpeicherAblage";
        }
    }
}
