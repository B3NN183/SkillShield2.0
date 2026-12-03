package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Antworten fuer Schluesselableitung, Verschluesselung und Dateiformat (tresor-grundlage T-2, Plan 7.3;
 * AK-16, AK-38). Ab Abnahme von T-2 eingefroren (Plan 6.2): Vektoren, Siegel und Erwartungen werden nicht angepasst,
 * damit ein Test gruen wird.
 *
 * <p><b>Herkunft der Vektoren (ehrliche Angabe; die Werte stimmen nach Nachrechnung mit OpenSSL durch security):</b>
 * <ul>
 *   <li><b>RFC 7914, Kapitel 11</b> (PBKDF2-HMAC-SHA-256, zwei Faelle: {@code P="passwd", S="salt", c=1,
 *       dkLen=64} und {@code P="Password", S="NaCl", c=80000, dkLen=64}). Quelle: RFC 7914 "The scrypt
 *       Password-Based Key Derivation Function" (rfc-editor.org/rfc/rfc7914). Die Ausgabewerte wurden am 03.12.2026
 *       aus dem abgerufenen Text des RFC gelesen und mit den hier eingetragenen verglichen: gleich. Zusaetzlich
 *       bestaetigt das JDK jeden Wert ({@code SecretKeyFactory}) und die langsame Nachrechnung ueber {@code Mac}.</li>
 *   <li><b>GCM-Testfall 16</b> (AES-256, 60 Byte Klartext, 20 Byte zusaetzliche Daten, 96-Bit-IV, 128-Bit-Tag).
 *       Offizielle Quelle: McGrew und Viega, "The Galois/Counter Mode of Operation (GCM)", Anhang B, Test Case 16
 *       (die Spezifikation der NIST-Einreichung, csrc.nist.gov, Gruppe Modes of Operation; dieselben Vektoren
 *       stehen als AES-256-Faelle in den NIST-CAVP-Dateien, z. B. {@code gcmEncryptExtIV256}). Der Wortlaut wurde
 *       ehrlich nur aus einer Spiegelung abgelesen (csrc.nist.rip/groups/ST/toolkit/BCM/documents/proposedmodes/gcm/
 *       gcm-spec.pdf, Seite 39, als Bild gelesen); K, P, A, IV, C und T stimmen mit den hier eingetragenen
 *       ueberein. Das Ablesen aus einem Bild ist kein maschineller Vergleich. Bestaetigt ist der Vektor durch das
 *       JDK ({@code AES/GCM/NoPadding}: Chiffretext, Tag, Entschluesselung) und unabhaengig vom JDK durch OpenSSL
 *       (Nachrechnung von security am 03.12.2026).</li>
 *   <li><b>Formatvektoren</b> ({@link TresorTestdaten#formatvektor100k()}, {@link TresorTestdaten#formatvektor1M()}):
 *       keine Fremdquelle, sondern eigene, mit {@link ReferenzTresor} erzeugte und hier eingefrorene Dateien.
 *       Ihre Felder werden unten Byte fuer Byte gegen die Formatbeschreibung gelesen, der Klartext gegen einen
 *       von Hand hingeschriebenen Wert, und die Entschluesselung laeuft mit reinen JDK-Aufrufen ohne die
 *       Referenz.</li>
 * </ul>
 * Passwoerter der RFC-Vektoren stehen als Hex, die der Formatvektoren aus Teilen in {@link TresorTestdaten}.
 * Meldungen nennen nur Fall-IDs, nie ein Passwort, einen Schluessel oder einen Klartext.
 */
class TresorBekannteAntwortTest {

    // ---------------------------------------------------------------------------------- RFC 7914, Kapitel 11

    private static final String RFC_P1_HEX = "706173737764"; // "passwd"
    private static final String RFC_S1_HEX = "73616c74"; // "salt"
    private static final String RFC_DK1_HEX = "55ac046e56e3089fec1691c22544b605" + "f94185216dde0465e68b9d57c20dacbc"
            + "49ca9cccf179b6459916" + "64b39d77ef317c71b845b1e30bd50911" + "2041d3a19783";

    private static final String RFC_P2_HEX = "50617373776f7264"; // "Password"
    private static final String RFC_S2_HEX = "4e61436c"; // "NaCl"
    private static final String RFC_DK2_HEX = "4ddcd8f60b98be21830cee5ef22701f9" + "641a4418d04c0414aeff08876b34ab56"
            + "a1d425a1225833549adb841b51c9b317" + "6a272bdebba1d078478f62b397f33c8d";

    // ---------------------------------------------------------------------------------- GCM, Testfall 16

    private static final String GCM_K_HEX = "feffe9928665731c6d6a8f9467308308" + "feffe9928665731c6d6a8f9467308308";
    private static final String GCM_P_HEX = "d9313225f88406e5a55909c5aff5269a" + "86a7a9531534f7da2e4c303d8a318a72"
            + "1c3c0c95956809532fcf0e2449a6b525" + "b16aedf5aa0de657ba637b39";
    private static final String GCM_A_HEX = "feedfacedeadbeeffeedfacedeadbeef" + "abaddad2";
    private static final String GCM_IV_HEX = "cafebabefacedbaddecaf888";
    private static final String GCM_C_HEX = "522dc1f099567d07f47f37a32a84427d" + "643a8cdcbfe5c0c97598a2bd2555d1aa"
            + "8cb08e48590dbb3da7b08b1056828838" + "c5f61e6393ba7a0abcc9f662";
    private static final String GCM_T_HEX = "76fc6ece0f4e1768cddf8853bb2d551b";

    // ---------------------------------------------------------------------------------- Siegel der Formatvektoren

    /** SHA-256 der 77 Byte des Formatvektors mit 100 000 Iterationen. */
    static final String SIEGEL_FORMATVEKTOR_100K = "ed1cda1f4241340e18ccaf6c364980e1a736d4d1a761f1e0977e0af38c5d91d8";
    /** SHA-256 der 77 Byte des Formatvektors mit 1 000 000 Iterationen. */
    static final String SIEGEL_FORMATVEKTOR_1M = "47bb87f6e8080ffdbce57a7f93e6be12c8edfc30a4ef4d98f753db1e60ef0a60";

    /** Klartext der Formatvektoren: 01, 05, "probe", 00000003, "abc" (von Hand geschrieben). */
    private static final String FORMAT_KLARTEXT_HEX = "01" + "05" + "70726f6265" + "00000003" + "616263";

    // ---------------------------------------------------------------------------------- Hilfen

    private static byte[] jdkSchluessel(byte[] passwortAscii, byte[] salt, int iterationen, int bits)
            throws GeneralSecurityException {
        char[] pw = new String(passwortAscii, StandardCharsets.ISO_8859_1).toCharArray();
        PBEKeySpec spec = new PBEKeySpec(pw, salt, iterationen, bits);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    private static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    /** Reiner JDK-Weg (ohne Referenz): Ableiten, GCM mit den ersten 47 Byte als AAD, Klartext. */
    private static byte[] jdkEntschluesseln(byte[] datei, char[] passwort) throws GeneralSecurityException {
        long iter = ((datei[11] & 0xFFL) << 24) | ((datei[12] & 0xFFL) << 16) | ((datei[13] & 0xFFL) << 8)
                | (datei[14] & 0xFFL);
        byte[] salt = Arrays.copyOfRange(datei, 15, 31);
        byte[] nonce = Arrays.copyOfRange(datei, 31, 43);
        PBEKeySpec spec = new PBEKeySpec(passwort, salt, (int) iter, 256);
        byte[] schluessel = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        Cipher chiffre = Cipher.getInstance("AES/GCM/NoPadding");
        chiffre.init(Cipher.DECRYPT_MODE, new SecretKeySpec(schluessel, "AES"), new GCMParameterSpec(128, nonce));
        chiffre.updateAAD(datei, 0, 47);
        return chiffre.doFinal(datei, 47, datei.length - 47);
    }

    // ---------------------------------------------------------------------------------- (1) RFC 7914

    @Test
    void rfc7914_fall1_jdkLiefertDenWert() throws GeneralSecurityException {
        byte[] dk = jdkSchluessel(TresorTestdaten.hex(RFC_P1_HEX), TresorTestdaten.hex(RFC_S1_HEX), 1, 512);

        assertEquals(64, dk.length, "rfc7914-fall1: Laenge");
        assertTrue(gleich(dk, TresorTestdaten.hex(RFC_DK1_HEX)), "rfc7914-fall1: JDK gleich Vektor");
    }

    @Test
    void rfc7914_fall1_langsameNachrechnungLiefertDenWert() {
        byte[] dk = ReferenzTresor.pbkdf2Langsam(TresorTestdaten.hex(RFC_P1_HEX), TresorTestdaten.hex(RFC_S1_HEX), 1,
                64);

        assertTrue(gleich(dk, TresorTestdaten.hex(RFC_DK1_HEX)), "rfc7914-fall1: Nachrechnung gleich Vektor");
    }

    @Test
    void rfc7914_fall2_jdkLiefertDenWert() throws GeneralSecurityException {
        byte[] dk = jdkSchluessel(TresorTestdaten.hex(RFC_P2_HEX), TresorTestdaten.hex(RFC_S2_HEX), 80_000, 512);

        assertEquals(64, dk.length, "rfc7914-fall2: Laenge");
        assertTrue(gleich(dk, TresorTestdaten.hex(RFC_DK2_HEX)), "rfc7914-fall2: JDK gleich Vektor");
    }

    @Test
    void rfc7914_fall2_langsameNachrechnungLiefertDenWert() {
        byte[] dk = ReferenzTresor.pbkdf2Langsam(TresorTestdaten.hex(RFC_P2_HEX), TresorTestdaten.hex(RFC_S2_HEX),
                80_000, 64);

        assertTrue(gleich(dk, TresorTestdaten.hex(RFC_DK2_HEX)), "rfc7914-fall2: Nachrechnung gleich Vektor");
    }

    @Test
    void rfc7914_vektorenSindNichtLeerUndVerschieden() {
        assertEquals(64, TresorTestdaten.hex(RFC_DK1_HEX).length, "fall1: 64 Byte");
        assertEquals(64, TresorTestdaten.hex(RFC_DK2_HEX).length, "fall2: 64 Byte");
        assertFalse(gleich(TresorTestdaten.hex(RFC_DK1_HEX), TresorTestdaten.hex(RFC_DK2_HEX)), "verschieden");
    }

    // ---------------------------------------------------------------------------------- (2) GCM Testfall 16

    @Test
    void gcmTestfall16_jdkVerschluesseltZuC_undT() throws GeneralSecurityException {
        Cipher chiffre = Cipher.getInstance("AES/GCM/NoPadding");
        chiffre.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(TresorTestdaten.hex(GCM_K_HEX), "AES"),
                new GCMParameterSpec(128, TresorTestdaten.hex(GCM_IV_HEX)));
        chiffre.updateAAD(TresorTestdaten.hex(GCM_A_HEX));
        byte[] aus = chiffre.doFinal(TresorTestdaten.hex(GCM_P_HEX));

        byte[] erwartet = TresorTestdaten.hex(GCM_C_HEX + GCM_T_HEX);
        assertEquals(60 + 16, aus.length, "gcm16: Chiffretext plus Tag");
        assertTrue(gleich(aus, erwartet), "gcm16: JDK gleich C und T");
    }

    @Test
    void gcmTestfall16_jdkEntschluesseltZuP() throws GeneralSecurityException {
        Cipher chiffre = Cipher.getInstance("AES/GCM/NoPadding");
        chiffre.init(Cipher.DECRYPT_MODE, new SecretKeySpec(TresorTestdaten.hex(GCM_K_HEX), "AES"),
                new GCMParameterSpec(128, TresorTestdaten.hex(GCM_IV_HEX)));
        chiffre.updateAAD(TresorTestdaten.hex(GCM_A_HEX));
        byte[] klartext = chiffre.doFinal(TresorTestdaten.hex(GCM_C_HEX + GCM_T_HEX));

        assertTrue(gleich(klartext, TresorTestdaten.hex(GCM_P_HEX)), "gcm16: Entschluesselung gleich P");
    }

    @Test
    void gcmTestfall16_andereZusatzdatenOderFalscherTag_schlagenFehl() throws GeneralSecurityException {
        byte[] a = TresorTestdaten.hex(GCM_A_HEX);
        a[a.length - 1] ^= 1;
        Cipher mitAndererAad = Cipher.getInstance("AES/GCM/NoPadding");
        mitAndererAad.init(Cipher.DECRYPT_MODE, new SecretKeySpec(TresorTestdaten.hex(GCM_K_HEX), "AES"),
                new GCMParameterSpec(128, TresorTestdaten.hex(GCM_IV_HEX)));
        mitAndererAad.updateAAD(a);
        byte[] ct = TresorTestdaten.hex(GCM_C_HEX + GCM_T_HEX);
        assertThrows(AEADBadTagException.class, () -> mitAndererAad.doFinal(ct), "gcm16: andere AAD");

        byte[] falscherTag = ct.clone();
        falscherTag[falscherTag.length - 1] ^= 1;
        Cipher mitFalschemTag = Cipher.getInstance("AES/GCM/NoPadding");
        mitFalschemTag.init(Cipher.DECRYPT_MODE, new SecretKeySpec(TresorTestdaten.hex(GCM_K_HEX), "AES"),
                new GCMParameterSpec(128, TresorTestdaten.hex(GCM_IV_HEX)));
        mitFalschemTag.updateAAD(TresorTestdaten.hex(GCM_A_HEX));
        assertThrows(AEADBadTagException.class, () -> mitFalschemTag.doFinal(falscherTag), "gcm16: falscher Tag");
    }

    // ---------------------------------------------------------------------------------- (3) nicht-ASCII-Passwort

    @Test
    void nichtAscii_nachrechnungGleichJdk_bei100000Iterationen() {
        char[] pw = TresorTestdaten.passwortUmlaute();
        byte[] salt = TresorTestdaten.formatSalt();

        byte[] jdk = ReferenzTresor.schluessel(pw, salt, 100_000);
        byte[] langsam = ReferenzTresor.schluesselLangsam(pw, salt, 100_000);

        assertEquals(32, jdk.length, "umlaute: Schluessellaenge");
        assertTrue(gleich(jdk, langsam), "umlaute: Nachrechnung (UTF-8 der NFC-Form) gleich JDK");
    }

    @Test
    void nichtAscii_zerlegteFormGibtDenselbenSchluessel_weilNfcGebildetWird() {
        byte[] salt = TresorTestdaten.formatSalt();
        char[] zerlegt = TresorTestdaten.passwortUmlauteZerlegt();
        char[] zusammengesetzt = TresorTestdaten.passwortUmlaute();

        assertFalse(Arrays.equals(zerlegt, zusammengesetzt), "NFD und NFC sind verschiedene Zeichenfolgen");
        assertTrue(gleich(ReferenzTresor.schluessel(zerlegt, salt, 100_000),
                ReferenzTresor.schluessel(zusammengesetzt, salt, 100_000)), "umlaute: NFD gleich NFC (JDK-Weg)");
        assertTrue(gleich(ReferenzTresor.schluesselLangsam(zerlegt, salt, 100_000),
                ReferenzTresor.schluesselLangsam(zusammengesetzt, salt, 100_000)),
                "umlaute: NFD gleich NFC (Nachrechnung)");
    }

    @Test
    void nichtAscii_ohneNormalisierungWaereDerSchluesselAnders() {
        // Gegenprobe: UTF-8 der zerlegten Form ohne NFC ergibt einen anderen Schluessel als die NFC-Form.
        byte[] salt = TresorTestdaten.formatSalt();
        byte[] ohneNfc = new String(TresorTestdaten.passwortUmlauteZerlegt()).getBytes(StandardCharsets.UTF_8);
        byte[] roh = ReferenzTresor.pbkdf2Langsam(ohneNfc, salt, 1_000, 32);
        byte[] nfc = ReferenzTresor.pbkdf2Langsam(
                new String(TresorTestdaten.passwortUmlaute()).getBytes(StandardCharsets.UTF_8), salt, 1_000, 32);

        assertFalse(gleich(roh, nfc), "umlaute: ohne NFC ein anderer Schluessel");
    }

    // ---------------------------------------------------------------------------------- (4) Formatvektor 100 000

    @Test
    void formatvektor100k_referenzBautDieEingefroreneDatei() {
        byte[] gebaut = ReferenzTresor.bauen(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                TresorTestdaten.formatNonce(), 100_000, Map.of("probe", TresorTestdaten.formatDaten()));

        assertEquals(77, gebaut.length, "format100k: 77 Byte");
        assertTrue(gleich(gebaut, TresorTestdaten.formatvektor100k()), "format100k: Referenz baut den Vektor");
    }

    @Test
    void formatvektor100k_felderByteFuerByteNachDerFormatbeschreibung() {
        byte[] v = TresorTestdaten.formatvektor100k();

        assertEquals(77, v.length, "format100k: Gesamtlaenge 47 + 30");
        assertTrue(gleich(Arrays.copyOfRange(v, 0, 8), "SKSHTRES".getBytes(StandardCharsets.US_ASCII)),
                "format100k: Kennung");
        assertTrue(gleich(Arrays.copyOfRange(v, 8, 10), new byte[] {0, 1}), "format100k: Version 0001");
        assertEquals(1, v[10], "format100k: Verfahren 01");
        assertTrue(gleich(Arrays.copyOfRange(v, 11, 15), new byte[] {0, 1, (byte) 0x86, (byte) 0xA0}),
                "format100k: Iterationszahl 100000 (000186a0)");
        assertTrue(gleich(Arrays.copyOfRange(v, 15, 31), TresorTestdaten.formatSalt()), "format100k: Salt 00..0f");
        assertTrue(gleich(Arrays.copyOfRange(v, 31, 43), TresorTestdaten.formatNonce()), "format100k: Nonce 10..1b");
        assertTrue(gleich(Arrays.copyOfRange(v, 43, 47), new byte[] {0, 0, 0, 30}),
                "format100k: Chiffratlaenge 30 = Klartext 14 + Tag 16");
    }

    @Test
    void formatvektor100k_reinerJdkWegEntschluesseltZumHandgeschriebenenKlartext() throws GeneralSecurityException {
        byte[] klartext = jdkEntschluesseln(TresorTestdaten.formatvektor100k(), TresorTestdaten.passwortA());

        assertEquals(14, klartext.length, "format100k: Klartextlaenge");
        assertTrue(gleich(klartext, TresorTestdaten.hex(FORMAT_KLARTEXT_HEX)), "format100k: Klartext von Hand");
    }

    @Test
    void formatvektor100k_referenzEntschluesseltZuProbeAbc_undZaehltEineAbleitung() {
        ReferenzTresor referenz = new ReferenzTresor();

        ReferenzTresor.Ergebnis e = referenz.entschluesseln(TresorTestdaten.formatvektor100k(),
                TresorTestdaten.passwortA());

        assertEquals(ReferenzTresor.Ausgang.OK, e.ausgang());
        assertEquals(1, e.eintraege().size(), "format100k: ein Eintrag");
        assertTrue(gleich(e.eintraege().get("probe"), TresorTestdaten.formatDaten()), "format100k: probe = abc");
        assertEquals(1, referenz.ableitungen(), "format100k: genau eine Ableitung");
    }

    @Test
    void formatvektor100k_schluesselNachrechnungGleichJdk() {
        byte[] salt = TresorTestdaten.formatSalt();

        assertTrue(gleich(ReferenzTresor.schluessel(TresorTestdaten.passwortA(), salt, 100_000),
                ReferenzTresor.schluesselLangsam(TresorTestdaten.passwortA(), salt, 100_000)),
                "format100k: Schluessel Nachrechnung gleich JDK");
    }

    @Test
    void formatvektor100k_falschesPasswortUndKurzesPasswort() {
        ReferenzTresor referenz = new ReferenzTresor();

        assertEquals(ReferenzTresor.Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, referenz.entschluesseln(
                TresorTestdaten.formatvektor100k(), TresorTestdaten.passwortB()).ausgang(), "falsches Passwort");
        assertEquals(1, referenz.ableitungen(), "falsches Passwort leitet einmal ab");
        assertEquals(ReferenzTresor.Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, referenz.entschluesseln(
                TresorTestdaten.formatvektor100k(), TresorTestdaten.passwortZuKurz()).ausgang(), "zu kurz");
        assertEquals(ReferenzTresor.Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT, referenz.entschluesseln(
                TresorTestdaten.formatvektor100k(), TresorTestdaten.passwortZuLang()).ausgang(), "zu lang");
        assertEquals(1, referenz.ableitungen(), "zu kurz und zu lang ohne Ableitung");
    }

    @Test
    void formatvektor100k_siegel() {
        assertEquals(SIEGEL_FORMATVEKTOR_100K, TresorTestdaten.sha256Hex(TresorTestdaten.formatvektor100k()),
                "Siegel Formatvektor 100k (oeffentliche Pruefsumme, kein Geheimnis)");
    }

    // ---------------------------------------------------------------------------------- (4b) Formatvektor 1 000 000

    @Test
    void formatvektor1M_standardUndObergrenzeLiegenImPruefstand() {
        byte[] v = TresorTestdaten.formatvektor1M();

        assertEquals(1_000_000L, ReferenzTresor.STANDARD_ITERATIONEN, "Standard 1 000 000");
        assertEquals(ReferenzTresor.STANDARD_ITERATIONEN, ReferenzTresor.MAX_ITERATIONEN, "Standard gleich Obergrenze");
        assertTrue(gleich(Arrays.copyOfRange(v, 11, 15), new byte[] {0, 0x0F, 0x42, 0x40}),
                "format1M: Iterationszahl 1000000 (000f4240) im Kopf");
        assertTrue(ReferenzTresor.pruefeStruktur(v).isPresent(), "format1M: Struktur gueltig");
        assertEquals(1_000_000L, ReferenzTresor.pruefeStruktur(v).get().iterationen(), "format1M: gelesen");
    }

    @Test
    void formatvektor1M_referenzBautUndEntschluesseltUndJdkWegStimmt() throws GeneralSecurityException {
        byte[] gebaut = ReferenzTresor.bauen(TresorTestdaten.passwortA(), TresorTestdaten.formatSalt(),
                TresorTestdaten.formatNonce(), 1_000_000, Map.of("probe", TresorTestdaten.formatDaten()));
        assertTrue(gleich(gebaut, TresorTestdaten.formatvektor1M()), "format1M: Referenz baut den Vektor");

        ReferenzTresor.Ergebnis e = new ReferenzTresor().entschluesseln(TresorTestdaten.formatvektor1M(),
                TresorTestdaten.passwortA());
        assertEquals(ReferenzTresor.Ausgang.OK, e.ausgang());
        assertTrue(gleich(e.eintraege().get("probe"), TresorTestdaten.formatDaten()), "format1M: probe = abc");
        assertTrue(gleich(jdkEntschluesseln(TresorTestdaten.formatvektor1M(), TresorTestdaten.passwortA()),
                TresorTestdaten.hex(FORMAT_KLARTEXT_HEX)), "format1M: reiner JDK-Weg");
    }

    @Test
    void formatvektor1M_unterscheidetSichVomVektor100kNurInIterationszahlUndChiffrat() {
        byte[] a = TresorTestdaten.formatvektor100k();
        byte[] b = TresorTestdaten.formatvektor1M();

        assertTrue(gleich(Arrays.copyOfRange(a, 0, 11), Arrays.copyOfRange(b, 0, 11)), "Kennung bis Verfahren gleich");
        assertFalse(gleich(Arrays.copyOfRange(a, 11, 15), Arrays.copyOfRange(b, 11, 15)), "Iterationszahl anders");
        assertTrue(gleich(Arrays.copyOfRange(a, 15, 47), Arrays.copyOfRange(b, 15, 47)), "Salt, Nonce, Laenge gleich");
        assertFalse(gleich(Arrays.copyOfRange(a, 47, 77), Arrays.copyOfRange(b, 47, 77)), "anderer Schluessel");
    }

    @Test
    void formatvektor1M_siegel() {
        assertEquals(SIEGEL_FORMATVEKTOR_1M, TresorTestdaten.sha256Hex(TresorTestdaten.formatvektor1M()),
                "Siegel Formatvektor 1M (oeffentliche Pruefsumme, kein Geheimnis)");
    }

    // ---------------------------------------------------------------------------------- Referenz im Ganzen

    @Test
    void referenz_bauenVerweigertIterationszahlenAusserhalbDesBereichs() {
        byte[] salt = TresorTestdaten.formatSalt();
        byte[] nonce = TresorTestdaten.formatNonce();
        Map<String, byte[]> leer = new TreeMap<>();

        assertThrows(IllegalArgumentException.class, () -> ReferenzTresor.bauen(TresorTestdaten.passwortA(), salt,
                nonce, 99_999, leer), "99999");
        assertThrows(IllegalArgumentException.class, () -> ReferenzTresor.bauen(TresorTestdaten.passwortA(), salt,
                nonce, 1_000_001, leer), "1000001");
    }

    @Test
    void referenz_leererTresorIst64Byte_undRoundtripMitZufallswerten() {
        char[] pw = TresorTestdaten.passwortB();

        byte[] leer = ReferenzTresor.bauenMitZufall(pw, 100_000, new TreeMap<>());
        assertEquals(64, leer.length, "leerer Tresor: 64 Byte");
        assertEquals(ReferenzTresor.Ausgang.OK, new ReferenzTresor().entschluesseln(leer, pw).ausgang());

        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        eintraege.put("a", new byte[0]);
        eintraege.put("zeta-9", new byte[] {0, 1, 2, (byte) 0xFF});
        eintraege.put("b".repeat(32), TresorTestdaten.hex("00ff00ff"));
        byte[] datei = ReferenzTresor.bauenMitZufall(pw, 100_000, eintraege);
        ReferenzTresor.Ergebnis e = new ReferenzTresor().entschluesseln(datei, pw);

        assertEquals(ReferenzTresor.Ausgang.OK, e.ausgang());
        assertEquals(3, e.eintraege().size(), "drei Eintraege");
        for (Map.Entry<String, byte[]> x : eintraege.entrySet()) {
            assertTrue(gleich(x.getValue(), e.eintraege().get(x.getKey())), "Eintrag " + x.getKey().length());
        }
    }

    @Test
    void referenz_zweiSchreibvorgaengeMitZufallHabenVerschiedeneSaltsUndNoncen() {
        byte[] a = ReferenzTresor.bauenMitZufall(TresorTestdaten.passwortA(), 100_000, new TreeMap<>());
        byte[] b = ReferenzTresor.bauenMitZufall(TresorTestdaten.passwortA(), 100_000, new TreeMap<>());

        assertFalse(gleich(Arrays.copyOfRange(a, 15, 31), Arrays.copyOfRange(b, 15, 31)), "Salt verschieden");
        assertFalse(gleich(Arrays.copyOfRange(a, 31, 43), Arrays.copyOfRange(b, 31, 43)), "Nonce verschieden");
    }

    @Test
    void referenz_grenzfaelleDerPasswortlaenge() {
        byte[] salt = TresorTestdaten.formatSalt();
        byte[] nonce = TresorTestdaten.formatNonce();
        ReferenzTresor referenz = new ReferenzTresor();

        byte[] min = ReferenzTresor.bauen(TresorTestdaten.passwortMinimum(), salt, nonce, 100_000, new TreeMap<>());
        byte[] max = ReferenzTresor.bauen(TresorTestdaten.passwortMaximum(), salt, nonce, 100_000, new TreeMap<>());

        assertEquals(ReferenzTresor.Ausgang.OK, referenz.entschluesseln(min, TresorTestdaten.passwortMinimum())
                .ausgang(), "12 Zeichen");
        assertEquals(ReferenzTresor.Ausgang.OK, referenz.entschluesseln(max, TresorTestdaten.passwortMaximum())
                .ausgang(), "128 Zeichen");
        assertEquals(2, referenz.ableitungen(), "zwei Ableitungen");
    }

    @Test
    void referenz_toStringUndErgebnisNennenKeinenInhalt() {
        ReferenzTresor.Ergebnis e = new ReferenzTresor().entschluesseln(TresorTestdaten.formatvektor100k(),
                TresorTestdaten.passwortA());

        assertEquals("Ergebnis[OK]", e.toString());
        assertEquals("ReferenzTresor", new ReferenzTresor().toString());
        assertEquals("Kopfwerte", ReferenzTresor.pruefeStruktur(TresorTestdaten.formatvektor100k()).get().toString());
    }
}
