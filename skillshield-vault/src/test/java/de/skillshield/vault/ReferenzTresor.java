package de.skillshield.vault;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Unabhaengige Referenz des Tresor-Dateiformats Version 1 (tresor-grundlage T-2, Plan 1.2 und 7.3; AK-16, AK-38).
 *
 * <p>Diese Klasse ist allein nach der Formatbeschreibung geschrieben (alle Zahlen vorzeichenlos, Big Endian):
 * Offset 0 acht Byte ASCII {@code SKSHTRES}; 8 zwei Byte Formatversion {@code 0001}; 10 ein Byte Verfahren
 * {@code 01} (PBKDF2-HMAC-SHA-256, Schluessel 32 Byte, AES-256-GCM, Tag 128 Bit); 11 vier Byte Iterationszahl
 * (100 000 bis 1 000 000); 15 sechzehn Byte Salt; 31 zwoelf Byte Nonce; 43 vier Byte Chiffratlaenge L (gleich
 * Dateigroesse minus 47, 16 bis 1 049 185); 47 L Byte Chiffretext samt Tag. Die Bytes 0 bis 46 sind der Kopf und
 * zugleich die zugehoerigen Daten (AAD) der GCM-Pruefung. Der Klartext ist: ein Byte Zahl der Eintraege (0 bis 16),
 * je Eintrag ein Byte Namenslaenge (1 bis 32), der Name (erstes Zeichen a-z, weitere a-z, 0-9, Bindestrich), vier
 * Byte Datenlaenge, die Daten; Namen aufsteigend nach Bytevergleich, keine doppelten, Summe der Daten hoechstens
 * 1 048 576, kein Byte nach dem letzten Eintrag. Schluessel: PBKDF2-HMAC-SHA-256 ueber das Passwort in
 * Normalform NFC (UTF-8), den Salt und die Iterationszahl aus der Datei, 256 Bit.
 *
 * <p>Die Klasse benutzt ausschliesslich {@code java.*} und {@code javax.*} und keinen Typ des Produkts; das prueft
 * {@code ReferenzUnabhaengigkeitTest}. Sie ist die zweite Meinung zum Produkt. Jede Ableitung zaehlt die Instanz
 * ({@link #ableitungen()}), damit Tests nachweisen koennen, dass vor bestandener Strukturpruefung nichts abgeleitet
 * wird. Ausnahmen und {@code toString()} nennen nie Passwort, Schluessel, Salt, Nonce oder Inhalt.
 */
public final class ReferenzTresor {

    /** ASCII {@code SKSHTRES}. */
    private static final byte[] KENNUNG = {0x53, 0x4B, 0x53, 0x48, 0x54, 0x52, 0x45, 0x53};
    /** Laenge des Kopfes in Byte (Offset 0 bis 46). */
    public static final int KOPFLAENGE = 47;
    public static final long MIN_ITERATIONEN = 100_000L;
    public static final long MAX_ITERATIONEN = 1_000_000L;
    /** Standard beim Anlegen (berichtigter Nachtrag, Punkt 4). */
    public static final long STANDARD_ITERATIONEN = 1_000_000L;
    public static final int MIN_DATEI = 63;
    public static final int MAX_DATEI_LESEN = 1_049_600;
    public static final int MIN_CHIFFRAT = 16;
    public static final int MAX_CHIFFRAT = 1_049_185;
    public static final int MAX_EINTRAEGE = 16;
    public static final int MAX_NAME = 32;
    public static final long MAX_DATENSUMME = 1_048_576L;
    public static final int MIN_PASSWORT = 12;
    public static final int MAX_PASSWORT = 128;

    private static final SecureRandom ZUFALL = new SecureRandom();

    /** Ausgang einer Entschluesselung. */
    public enum Ausgang { OK, NICHT_LESBAR, PASSWORT_FALSCH_ODER_VERAENDERT }

    /** Werte aus einem strukturell gueltigen Kopf; {@code toString()} ohne Werte. */
    public record Kopfwerte(long iterationen, byte[] salt, byte[] nonce, int chiffratLaenge) {
        @Override
        public String toString() {
            return "Kopfwerte";
        }
    }

    /** Ergebnis; Eintraege nur bei {@link Ausgang#OK}, sonst leer. {@code toString()} ohne Inhalt. */
    public record Ergebnis(Ausgang ausgang, SortedMap<String, byte[]> eintraege) {
        @Override
        public String toString() {
            return "Ergebnis[" + ausgang + "]";
        }
    }

    private int ableitungen;

    /** Zahl der Schluesselableitungen dieser Instanz (Strukturpruefung und Passwortlaenge zaehlen nicht). */
    public int ableitungen() {
        return ableitungen;
    }

    @Override
    public String toString() {
        return "ReferenzTresor";
    }

    // ------------------------------------------------------------------------------------ Zufall

    /** Frische Bytes aus {@link SecureRandom} (Salt, Nonce ausserhalb fester Vektoren). */
    public static byte[] zufallsbytes(int anzahl) {
        byte[] b = new byte[anzahl];
        ZUFALL.nextBytes(b);
        return b;
    }

    // ------------------------------------------------------------------------------------ Zahlen

    private static long u16(byte[] b, int o) {
        return ((b[o] & 0xFFL) << 8) | (b[o + 1] & 0xFFL);
    }

    private static long u32(byte[] b, int o) {
        return ((b[o] & 0xFFL) << 24) | ((b[o + 1] & 0xFFL) << 16) | ((b[o + 2] & 0xFFL) << 8) | (b[o + 3] & 0xFFL);
    }

    private static void schreibe32(ByteArrayOutputStream aus, long wert) {
        aus.write((int) (wert >>> 24) & 0xFF);
        aus.write((int) (wert >>> 16) & 0xFF);
        aus.write((int) (wert >>> 8) & 0xFF);
        aus.write((int) wert & 0xFF);
    }

    // ------------------------------------------------------------------------------------ Struktur

    /**
     * Strukturpruefung ohne Ableitung (Plan 1.3, Punkt 2): Laenge 63 bis 1 049 600, Kennung, Version 1, Verfahren 1,
     * Iterationszahl (vorzeichenlos) 100 000 bis 1 000 000, L gleich Dateigroesse minus 47, 16 bis 1 049 185.
     */
    public static Optional<Kopfwerte> pruefeStruktur(byte[] datei) {
        if (datei == null || datei.length < MIN_DATEI || datei.length > MAX_DATEI_LESEN) {
            return Optional.empty();
        }
        for (int i = 0; i < KENNUNG.length; i++) {
            if (datei[i] != KENNUNG[i]) {
                return Optional.empty();
            }
        }
        if (u16(datei, 8) != 1L || (datei[10] & 0xFF) != 1) {
            return Optional.empty();
        }
        long iter = u32(datei, 11);
        if (iter < MIN_ITERATIONEN || iter > MAX_ITERATIONEN) {
            return Optional.empty();
        }
        long laenge = u32(datei, 43);
        if (laenge != (long) datei.length - KOPFLAENGE || laenge < MIN_CHIFFRAT || laenge > MAX_CHIFFRAT) {
            return Optional.empty();
        }
        return Optional.of(new Kopfwerte(iter, Arrays.copyOfRange(datei, 15, 31), Arrays.copyOfRange(datei, 31, 43),
                (int) laenge));
    }

    /**
     * Baut einen Kopf (47 Byte). Die Zahlen sind vorzeichenlose 32-Bit-Werte als {@code long}; es wird nichts
     * geprueft ausser den Feldlaengen, damit Tests auch unzulaessige Kopfe herstellen koennen.
     */
    public static byte[] kopf(long iterationen, byte[] salt, byte[] nonce, long chiffratLaenge) {
        if (salt.length != 16 || nonce.length != 12) {
            throw new IllegalArgumentException("Feldlaenge");
        }
        ByteArrayOutputStream aus = new ByteArrayOutputStream(KOPFLAENGE);
        aus.writeBytes(KENNUNG);
        aus.write(0);
        aus.write(1);
        aus.write(1);
        schreibe32(aus, iterationen);
        aus.writeBytes(salt);
        aus.writeBytes(nonce);
        schreibe32(aus, chiffratLaenge);
        return aus.toByteArray();
    }

    // ------------------------------------------------------------------------------------ Klartext

    private static boolean namensregel(String name) {
        if (name.isEmpty() || name.length() > MAX_NAME) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean buchstabe = c >= 'a' && c <= 'z';
            boolean ziffer = c >= '0' && c <= '9';
            if (i == 0 ? !buchstabe : !(buchstabe || ziffer || c == '-')) {
                return false;
            }
        }
        return true;
    }

    /**
     * Baut den Klartext aus den Eintraegen (aufsteigend nach Name). Verletzt etwas die Regeln (mehr als 16
     * Eintraege, ungueltiger Name, Summe ueber 1 048 576), wirft die Methode eine {@link IllegalArgumentException}
     * mit festem Text.
     */
    public static byte[] klartext(Map<String, byte[]> eintraege) {
        if (eintraege.size() > MAX_EINTRAEGE) {
            throw new IllegalArgumentException("eintraege");
        }
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        aus.write(eintraege.size());
        long summe = 0;
        for (Map.Entry<String, byte[]> e : new TreeMap<>(eintraege).entrySet()) {
            if (!namensregel(e.getKey())) {
                throw new IllegalArgumentException("name");
            }
            byte[] name = e.getKey().getBytes(StandardCharsets.US_ASCII);
            byte[] daten = e.getValue();
            summe += daten.length;
            if (summe > MAX_DATENSUMME) {
                throw new IllegalArgumentException("daten");
            }
            aus.write(name.length);
            aus.writeBytes(name);
            schreibe32(aus, daten.length);
            aus.writeBytes(daten);
        }
        return aus.toByteArray();
    }

    /** Zerlegt den Klartext nach Plan 1.2; leer bei jedem Verstoss. */
    public static Optional<SortedMap<String, byte[]>> zerlegeKlartext(byte[] klartext) {
        if (klartext.length < 1) {
            return Optional.empty();
        }
        int n = klartext[0] & 0xFF;
        if (n > MAX_EINTRAEGE) {
            return Optional.empty();
        }
        TreeMap<String, byte[]> ergebnis = new TreeMap<>();
        long pos = 1;
        long summe = 0;
        String vorher = null;
        for (int i = 0; i < n; i++) {
            if (pos >= klartext.length) {
                return Optional.empty();
            }
            int k = klartext[(int) pos] & 0xFF;
            pos++;
            if (k < 1 || k > MAX_NAME || pos + k + 4 > klartext.length) {
                return Optional.empty();
            }
            String name = new String(klartext, (int) pos, k, StandardCharsets.ISO_8859_1);
            pos += k;
            if (!namensregel(name) || (vorher != null && vorher.compareTo(name) >= 0)) {
                return Optional.empty();
            }
            long d = u32(klartext, (int) pos);
            pos += 4;
            summe += d;
            if (summe > MAX_DATENSUMME || pos + d > klartext.length) {
                return Optional.empty();
            }
            ergebnis.put(name, Arrays.copyOfRange(klartext, (int) pos, (int) (pos + d)));
            pos += d;
            vorher = name;
        }
        return pos == klartext.length ? Optional.of(ergebnis) : Optional.empty();
    }

    // ------------------------------------------------------------------------------------ Schluessel

    /** NFC-Form des Passworts als Zeichenfeld (Kopie). */
    private static char[] nfc(char[] passwort) {
        return Normalizer.normalize(new String(passwort), Normalizer.Form.NFC).toCharArray();
    }

    /** Schluessel mit dem JDK ({@code PBKDF2WithHmacSHA256}, 256 Bit); das Passwort wird in NFC gebracht. */
    public static byte[] schluessel(char[] passwort, byte[] salt, long iterationen) {
        char[] normal = nfc(passwort);
        PBEKeySpec spec = new PBEKeySpec(normal, salt, (int) iterationen, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ableitung");
        } finally {
            spec.clearPassword();
            Arrays.fill(normal, '\0');
        }
    }

    /**
     * PBKDF2-HMAC-SHA-256 nach RFC 8018 mit {@link Mac} (langsame zweite Rechnung, ohne {@code SecretKeyFactory}).
     * {@code passwort} sind die Bytes, bei Tresoren das UTF-8 der NFC-Form.
     */
    public static byte[] pbkdf2Langsam(byte[] passwort, byte[] salt, int iterationen, int laenge) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(passwort, "HmacSHA256"));
            int hLen = mac.getMacLength();
            int bloecke = (laenge + hLen - 1) / hLen;
            ByteArrayOutputStream aus = new ByteArrayOutputStream();
            for (int i = 1; i <= bloecke; i++) {
                mac.update(salt);
                mac.update(new byte[] {(byte) (i >>> 24), (byte) (i >>> 16), (byte) (i >>> 8), (byte) i});
                byte[] u = mac.doFinal();
                byte[] t = u.clone();
                for (int j = 2; j <= iterationen; j++) {
                    u = mac.doFinal(u);
                    for (int x = 0; x < t.length; x++) {
                        t[x] ^= u[x];
                    }
                }
                aus.writeBytes(t);
            }
            return Arrays.copyOf(aus.toByteArray(), laenge);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ableitung");
        }
    }

    /** Schluessel wie {@link #schluessel}, aber ueber {@link #pbkdf2Langsam} mit UTF-8 der NFC-Form. */
    public static byte[] schluesselLangsam(char[] passwort, byte[] salt, long iterationen) {
        char[] normal = nfc(passwort);
        byte[] utf8 = new String(normal).getBytes(StandardCharsets.UTF_8);
        try {
            return pbkdf2Langsam(utf8, salt, (int) iterationen, 32);
        } finally {
            Arrays.fill(normal, '\0');
            Arrays.fill(utf8, (byte) 0);
        }
    }

    // ------------------------------------------------------------------------------------ Bauen

    /** Baut eine Datei aus einem fertigen Klartext (auch einem fehlerhaften); Iterationszahl 100 000 bis 1 000 000. */
    public static byte[] bauenAusKlartext(char[] passwort, byte[] salt, byte[] nonce, long iterationen,
            byte[] klartext) {
        if (iterationen < MIN_ITERATIONEN || iterationen > MAX_ITERATIONEN) {
            throw new IllegalArgumentException("iterationen");
        }
        byte[] schluessel = schluessel(passwort, salt, iterationen);
        try {
            return bauenMitSchluessel(schluessel, salt, nonce, iterationen, klartext);
        } finally {
            Arrays.fill(schluessel, (byte) 0);
        }
    }

    /**
     * Baut eine Datei mit einem schon abgeleiteten Schluessel (neue {@link Cipher}-Instanz, ganzer Kopf als AAD).
     * Salt und Iterationszahl muessen die sein, aus denen der Schluessel stammt; das wird nicht geprueft.
     */
    public static byte[] bauenMitSchluessel(byte[] schluessel, byte[] salt, byte[] nonce, long iterationen,
            byte[] klartext) {
        if (iterationen < MIN_ITERATIONEN || iterationen > MAX_ITERATIONEN) {
            throw new IllegalArgumentException("iterationen");
        }
        byte[] kopf = kopf(iterationen, salt, nonce, (long) klartext.length + 16);
        try {
            Cipher chiffre = Cipher.getInstance("AES/GCM/NoPadding");
            chiffre.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "AES"), new GCMParameterSpec(128, nonce));
            chiffre.updateAAD(kopf);
            byte[] chiffrat = chiffre.doFinal(klartext);
            byte[] datei = Arrays.copyOf(kopf, kopf.length + chiffrat.length);
            System.arraycopy(chiffrat, 0, datei, kopf.length, chiffrat.length);
            return datei;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Verschluesselung");
        }
    }

    /**
     * Schreibt als Pruefling: Iterationszahl des Produktstandards (1 000 000), Salt und Nonce frisch aus
     * {@link SecureRandom}, eine Ableitung (wird gezaehlt).
     */
    public byte[] schreiben(char[] passwort, Map<String, byte[]> eintraege) {
        byte[] klartext = klartext(eintraege);
        byte[] salt = zufallsbytes(16);
        ableitungen++;
        byte[] schluessel = schluessel(passwort, salt, STANDARD_ITERATIONEN);
        try {
            return bauenMitSchluessel(schluessel, salt, zufallsbytes(12), STANDARD_ITERATIONEN, klartext);
        } finally {
            Arrays.fill(schluessel, (byte) 0);
        }
    }

    /**
     * Schreibt {@code anzahl} Dateien wie bei wiederholtem Schreiben in einen entsperrten Tresor: eine Ableitung (wird
     * gezaehlt), gleicher Salt und gleiche Iterationszahl, fuer jede Datei eine frische Nonce aus {@link SecureRandom}.
     */
    public List<byte[]> schreibenMehrfach(char[] passwort, Map<String, byte[]> eintraege, int anzahl) {
        byte[] klartext = klartext(eintraege);
        byte[] salt = zufallsbytes(16);
        ableitungen++;
        byte[] schluessel = schluessel(passwort, salt, STANDARD_ITERATIONEN);
        try {
            List<byte[]> dateien = new ArrayList<>(anzahl);
            for (int i = 0; i < anzahl; i++) {
                dateien.add(bauenMitSchluessel(schluessel, salt, zufallsbytes(12), STANDARD_ITERATIONEN, klartext));
            }
            return dateien;
        } finally {
            Arrays.fill(schluessel, (byte) 0);
        }
    }

    /** Baut eine Datei aus Passwort, Salt, Nonce, Iterationszahl und Eintraegen. */
    public static byte[] bauen(char[] passwort, byte[] salt, byte[] nonce, long iterationen,
            Map<String, byte[]> eintraege) {
        return bauenAusKlartext(passwort, salt, nonce, iterationen, klartext(eintraege));
    }

    /** Wie {@link #bauen}, Salt und Nonce frisch aus {@link SecureRandom}. */
    public static byte[] bauenMitZufall(char[] passwort, long iterationen, Map<String, byte[]> eintraege) {
        return bauen(passwort, zufallsbytes(16), zufallsbytes(12), iterationen, eintraege);
    }

    // ------------------------------------------------------------------------------------ Entschluesseln

    /**
     * Prueft und entschluesselt (Plan 1.3): Struktur ohne Ableitung; Passwort (NFC) unter 12 oder ueber 128 Zeichen
     * (Codepoints) ohne Ableitung als falsch; Ableitung mit Salt und Iterationszahl aus der Datei; GCM mit dem
     * ganzen Kopf als AAD; Klartext zerlegen. Bei jedem Fehlschlag gibt es keinen Teilklartext.
     */
    public Ergebnis entschluesseln(byte[] datei, char[] passwort) {
        Optional<Kopfwerte> kopf = pruefeStruktur(datei);
        if (kopf.isEmpty()) {
            return new Ergebnis(Ausgang.NICHT_LESBAR, new TreeMap<>());
        }
        String normal = Normalizer.normalize(new String(passwort), Normalizer.Form.NFC);
        int zeichen = normal.codePointCount(0, normal.length());
        if (zeichen < MIN_PASSWORT || zeichen > MAX_PASSWORT) {
            return new Ergebnis(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, new TreeMap<>());
        }
        Kopfwerte werte = kopf.get();
        ableitungen++;
        byte[] schluessel = schluessel(passwort, werte.salt(), werte.iterationen());
        try {
            return gcmUndKlartext(datei, werte, schluessel);
        } finally {
            Arrays.fill(schluessel, (byte) 0);
        }
    }

    /**
     * Wie {@link #entschluesseln}, aber mit einem vom Aufrufer abgeleiteten Schluessel (keine Ableitung, kein
     * Zaehler): Struktur, GCM mit dem ganzen Kopf als AAD, Klartext zerlegen. Fuer Reihen von Dateien mit gleichem
     * Salt, damit nicht jede Datei eine eigene Ableitung braucht.
     */
    public static Ergebnis entschluesselnMitSchluessel(byte[] datei, byte[] schluessel) {
        Optional<Kopfwerte> kopf = pruefeStruktur(datei);
        if (kopf.isEmpty()) {
            return new Ergebnis(Ausgang.NICHT_LESBAR, new TreeMap<>());
        }
        return gcmUndKlartext(datei, kopf.get(), schluessel);
    }

    private static Ergebnis gcmUndKlartext(byte[] datei, Kopfwerte werte, byte[] schluessel) {
        byte[] klartext = null;
        try {
            Cipher chiffre = Cipher.getInstance("AES/GCM/NoPadding");
            chiffre.init(Cipher.DECRYPT_MODE, new SecretKeySpec(schluessel, "AES"),
                    new GCMParameterSpec(128, werte.nonce()));
            chiffre.updateAAD(datei, 0, KOPFLAENGE);
            klartext = chiffre.doFinal(datei, KOPFLAENGE, werte.chiffratLaenge());
            Optional<SortedMap<String, byte[]>> eintraege = zerlegeKlartext(klartext);
            if (eintraege.isEmpty()) {
                return new Ergebnis(Ausgang.NICHT_LESBAR, new TreeMap<>());
            }
            return new Ergebnis(Ausgang.OK, eintraege.get());
        } catch (AEADBadTagException e) {
            return new Ergebnis(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, new TreeMap<>());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Entschluesselung");
        } finally {
            if (klartext != null) {
                Arrays.fill(klartext, (byte) 0);
            }
        }
    }
}
