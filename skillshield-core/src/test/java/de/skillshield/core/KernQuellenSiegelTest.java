package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Siegel der unveraenderlichen Kerndateien (Plan profil-grundlage, Kapitel 6.2 und 7.1, T-1; Anforderung AK-35,
 * AK-40): SHA-256 jeder Datei unter {@code skillshield-core/src/main/java} ausser {@code de/skillshield/core/profil/}
 * und {@code de/skillshield/core/recognizer/ProfilScanner.java}, nach Umwandlung von CR LF in LF (damit gilt das
 * Siegel auf Rechnern mit und ohne Zeilenumwandlung der Versionsverwaltung). Jede Aenderung, jedes Loeschen und jede
 * neue Datei ausserhalb der beiden Ausnahmen schlaegt an; das belegt, dass ConflictResolver, TextScanner und alle
 * Erkenner unveraendert sind. Siegel-Nachtrag server-hosts-erkennung T-3 (Plan Kapitel 6.5): Eine dritte Ausnahme ist
 * das Paket {@code de/skillshield/core/recognizer/server/}, und {@code TextScanner.java} hat einen neuen Wert; kein
 * anderer Siegelwert ist veraendert. Siegel-Nachtrag server-hosts-erkennung T-4: {@code TextScanner.java} hat erneut
 * einen neuen Wert (zweiter Eintrag in {@code standard()}). Siegel-Nachtrag telefonnummern-erkennung T-3: Eine
 * vierte Ausnahme war das Paket {@code de/skillshield/core/recognizer/telefon/}, und {@code TextScanner.java} hat
 * erneut einen neuen Wert (Lueckenstufe TELEFON, Erkenner an Index 12); kein anderer Siegelwert ist veraendert.
 * Siegel-Nachtrag telefonnummern-erkennung T-5 (Plan Kapitel 6.5): Die Ausnahme fuer {@code telefon/} entfaellt; die
 * sechs Dateien des Pakets haben feste Siegelwerte, damit ist der Erkenner nach dem Feature genauso versiegelt wie
 * der Rest des Kerns (es bleiben die Ausnahmen {@code profil/}, {@code ProfilScanner.java} und {@code server/}).
 * Siegel-Nachtrag personennamen-erkennung T-3: Eine fuenfte Ausnahme war das Paket
 * {@code de/skillshield/core/recognizer/name/}, und {@code TextScanner.java} hat erneut einen neuen Wert (Luecken-
 * stufe NAME, Erkenner an Index 13). Siegel-Nachtrag personennamen-erkennung T-6 (Plan Kapitel 6.5): Die Ausnahme fuer
 * {@code name/} entfaellt; die sieben Dateien des Pakets haben feste Siegelwerte (es bleiben die Ausnahmen
 * {@code profil/}, {@code ProfilScanner.java} und {@code server/}). Siegel-Nachtrag oracle-passwortluecke T-2
 * (Plan D-13): {@code Verbindungsregel.java} (Optionen bis 8, Anfuehrung vor dem Benutzer) und
 * {@code PasswortRecognizer.java} (nur Javadoc) haben neue Siegelwerte; kein anderer Siegelwert ist veraendert
 * ({@code server/OracleRegel.java} liegt in der Ausnahme {@code server/}). Ab
 * Abnahme von T-1 ist dieser Test eingefroren (Plan,
 * Kapitel 6.2): Das Siegel wird nie angepasst (ausser durch genau diese dokumentierten Nachtraege).
 *
 * <p>Die Siegel stehen in Gruppen zu acht Hexzeichen, die {@link #hex(String...)} zusammensetzt: Der Waechter
 * {@code TestdatenSynthetischTest} meldet jede Ziffernfolge ab neun Stellen im Quelltext, und ein Hash enthaelt
 * zufaellig solche Folgen (er ist keine Nummer). Der Waechter bleibt dafuer unveraendert.
 *
 * <p>Meldungen nennen nur den relativen Pfad und die Art der Abweichung, nie Dateiinhalt. Die Selbsttests belegen
 * mit Dateien in einem temporaeren Ordner, dass eine geaenderte, eine geloeschte und eine neue Datei anschlagen, dass
 * Zeilenenden keinen Unterschied machen und dass nur die beiden Ausnahmen uebergangen werden.
 */
class KernQuellenSiegelTest {

    private static final Path QUELLE = Path.of("src", "main", "java");
    private static final String PROFIL_ORDNER = "de/skillshield/core/profil/";
    private static final String PROFIL_SCANNER = "de/skillshield/core/recognizer/ProfilScanner.java";
    /** Siegel-Nachtrag server-hosts-erkennung T-3: das neue Paket der Server-Erkenner (wie {@code profil/}). */
    private static final String SERVER_ORDNER = "de/skillshield/core/recognizer/server/";
    /**
     * Das Paket der Telefon-Erkenner. Siegel-Nachtrag telefonnummern-erkennung T-3: bis T-4 eine Ausnahme (wie
     * {@code server/}); Siegel-Nachtrag T-5: keine Ausnahme mehr, die Dateien tragen feste Siegelwerte. Die Konstante
     * dient nur noch den Selbsttests.
     */
    private static final String TELEFON_ORDNER = "de/skillshield/core/recognizer/telefon/";
    /**
     * Das Paket der Namen-Erkenner. Siegel-Nachtrag personennamen-erkennung T-3 (Plan Kapitel 6.5): bis T-5 eine
     * Ausnahme (wie {@code server/} und {@code telefon/} es waren); Siegel-Nachtrag T-6: keine Ausnahme mehr, die
     * sieben Dateien tragen feste Siegelwerte. Die Konstante dient nur noch den Selbsttests.
     */
    private static final String NAME_ORDNER = "de/skillshield/core/recognizer/name/";

    /** Setzt die Gruppen zu einem Hexwert zusammen. */
    private static String hex(String... gruppen) {
        return String.join("", gruppen);
    }

    /** Das Siegel: relativer Pfad (mit Schraegstrich) auf SHA-256 (kleingeschriebenes Hex) der LF-Fassung. */
    private static final Map<String, String> ERWARTET = Map.ofEntries(
        Map.entry("de/skillshield/core/conflict/ConflictResolver.java",
            hex("96e409d6", "11804465", "b467cfbb", "2011cfd1", "cbf2f757", "c531c44d", "82f7c70b", "4a241a95")),
        Map.entry("de/skillshield/core/model/ConfidenceLevel.java",
            hex("440f9a76", "6873a8ac", "074fb982", "5f17abac", "8b1cd108", "142dfa50", "8dc43266", "256f4ef4")),
        Map.entry("de/skillshield/core/model/Finding.java",
            hex("431d0e3e", "33b15056", "f8705ed7", "645c43dd", "9197cac1", "0c919256", "314fc98a", "b6243d5b")),
        Map.entry("de/skillshield/core/model/FindingType.java",
            hex("2e5d2bc1", "633e8033", "1da381fe", "ca31170f", "89a9d904", "e6a86a12", "4fdbe8bd", "7a13afe8")),
        Map.entry("de/skillshield/core/package-info.java",
            hex("183892d0", "46a44539", "6bfa9953", "0f205709", "bc68f963", "f3b7e540", "6764b8ad", "9985fc79")),
        Map.entry("de/skillshield/core/pseudonymize/InvalidFindingException.java",
            hex("e97caed0", "6c61f35f", "63b94b9b", "9a0cd4a1", "a28775f2", "871f0868", "7389e763", "0101628c")),
        Map.entry("de/skillshield/core/pseudonymize/PlaceholderMapping.java",
            hex("76dff0ec", "b48c8c5d", "eaf7ae90", "1e6fd1d1", "cfbcb731", "85ef34d8", "9485e906", "81bbc11b")),
        Map.entry("de/skillshield/core/pseudonymize/PlaceholderSyntax.java",
            hex("12aceba1", "185dc6ba", "e9cacca5", "c7f1c3f8", "038d68b2", "ecdea55f", "175215af", "fc8ace06")),
        Map.entry("de/skillshield/core/pseudonymize/PseudonymizationResult.java",
            hex("0c151ff7", "5322f091", "19187552", "ccc014b9", "5e301093", "cb643a3f", "a40e7305", "9d411c77")),
        Map.entry("de/skillshield/core/pseudonymize/Pseudonymizer.java",
            hex("df373b81", "952c434a", "0927b09e", "bc4c4f97", "6282ccda", "f3e371a8", "7600f9d0", "07bb9a6d")),
        Map.entry("de/skillshield/core/recognizer/Recognizer.java",
            hex("3ce661c7", "c0e0b9dc", "d14171f7", "dfcb6fa6", "7c5fa871", "f5f39dc9", "7259ec06", "232a9c24")),
        // Siegel-Nachtrag server-hosts-erkennung T-3: TextScanner - zwei weitere Lueckenstufen (IPv6, Server) und
        // der Ipv6Recognizer an Index 10 von standard() (Plan Kapitel 1.1 und 6.5). Der alte Wert steht in der
        // Versionsverwaltung (Tag sh-t2-pruefstand).
        // Siegel-Nachtrag server-hosts-erkennung T-4: TextScanner - der ServerRecognizer an Index 11 von standard()
        // und das Javadoc dazu (Plan Kapitel 6.5). Der Wert von T-3 steht in der Versionsverwaltung (Tag sh-t3-ipv6).
        // Siegel-Nachtrag telefonnummern-erkennung T-3: TextScanner - Lueckenstufe TELEFON, TelefonRecognizer an
        // Index 12 (Plan Kapitel 6.5); danach (ebenfalls T-3, Entscheidung der Hauptsitzung): die Telefon-Stufe
        // verwirft Reststuecke ohne Ziffer. Der Wert von server-hosts-erkennung T-4 steht in der Versionsverwaltung
        // (Tag tel-t2-pruefstand).
        // Siegel-Nachtrag personennamen-erkennung T-3: TextScanner - Lueckenstufe NAME, stufen(), NameRecognizer an
        // Index 13 (Plan Kapitel 6.5); der Wert von telefonnummern-erkennung T-5 steht in der Versionsverwaltung
        // (Tag name-t2-pruefstand).
        Map.entry("de/skillshield/core/recognizer/TextScanner.java",
            hex("4e4061ed", "256c741f", "9d8e3720", "c1272854", "f9e63561", "bdfcb3fa", "1b6fdcd6", "9b4604cc")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/Art.java",
            hex("c543c255", "daaf5d41", "ec078e7a", "95496180", "9f719a65", "c58b0c86", "dd4297d7", "d160ebb9")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/GeheimnisTypen.java",
            hex("5791057c", "0cd38f61", "44e8d478", "25876965", "83a591be", "3e53995d", "2b320cbe", "5d462be8")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/GeheimnisZeichen.java",
            hex("48b5d0ce", "85deb2b8", "19af5954", "98918d65", "ef3911d5", "8a5d13e8", "256267ca", "865252c4")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/KontextRegel.java",
            hex("0fafb548", "0ad34954", "c52f8175", "a363722e", "330b669a", "e2f78ce7", "5f59752b", "af7449c6")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/PasswortRecognizer.java",
            // Siegel-Nachtrag oracle-passwortluecke T-2: Optionen bis 8, Anfuehrung vor dem Benutzer (nur Javadoc)
            hex("b20b129f", "72c7c025", "82d1bb37", "3d82129e", "51dba34e", "cac9fe06", "4568022b", "a772656a")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/SchwacheVerbinder.java",
            hex("7fb9a273", "94af7397", "31ee79b2", "a4a60da3", "dce81c80", "50a9c1b0", "0561aff5", "4ac3a6bd")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/TokenFormen.java",
            hex("b862f67b", "72b93b63", "3d6a6656", "f4293c48", "b48955e6", "eae9b59c", "1403914b", "a42e892c")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/TokenKontext.java",
            hex("9b9bfa7c", "6d4085cb", "6bfac598", "23950d17", "77643586", "cd019cdb", "5fc63c7d", "f0808d3a")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/TokenRecognizer.java",
            hex("8a8e0993", "ccf38139", "eb688426", "0e8097f1", "3e12139f", "3e9fae2d", "d2456d6d", "0cb43ed0")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/Verbindungsregel.java",
            // Siegel-Nachtrag oracle-passwortluecke T-2: Optionen bis 8, Anfuehrung vor dem Benutzer; Durchlauf 2:
            // Suche hinter dem Anker bei drei bis acht Optionen oder Anfuehrung (S-1), Kandidaten geordnet
            hex("b4e71c27", "d320bc10", "21ec9338", "6b662dbf", "104f1396", "5b585141", "21aeb0a6", "95760a6a")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/Vereinigung.java",
            hex("006cc17a", "7dbc9878", "9d65ec3a", "d255c12e", "488e4e35", "b163438c", "31dbb93c", "2dace096")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/Werttest.java",
            hex("5d667197", "adc40e00", "8ac75841", "a80902b3", "37fbf8e1", "08051a29", "e2cb136f", "ac963853")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/ZweiDurchgaenge.java",
            hex("142e8d6a", "72e06d9c", "5e919583", "7c3f4951", "5c3acac7", "55388000", "fd2620aa", "1cc0f37b")),
        Map.entry("de/skillshield/core/recognizer/geheimnis/package-info.java",
            hex("f61acbdb", "0e192c9a", "b3521a23", "a02284ed", "b248d16e", "f484b8c5", "7e246867", "76d0f6c1")),
        Map.entry("de/skillshield/core/recognizer/general/EmailRecognizer.java",
            hex("9fe98d99", "84cae481", "d2a0aaa7", "61b122f2", "07f37769", "3fad0382", "e871703a", "ae37a866")),
        Map.entry("de/skillshield/core/recognizer/general/Ipv4Recognizer.java",
            hex("08154109", "0c6a550f", "247b4d20", "73db12fa", "4b2de229", "f299d739", "a78a5052", "f57f3a4b")),
        Map.entry("de/skillshield/core/recognizer/general/PathChars.java",
            hex("6d86789a", "c090c360", "a1f9d776", "8b68bde2", "43eba274", "6d11881b", "0dafee76", "bf40a1ab")),
        Map.entry("de/skillshield/core/recognizer/general/PathForm.java",
            hex("b512a5af", "6ff5582d", "70dea230", "c0dcb215", "77f966c9", "0bcd5f62", "910953d5", "f7791ead")),
        Map.entry("de/skillshield/core/recognizer/general/PathRecognizer.java",
            hex("a70a4127", "4edabd48", "3042690d", "57154600", "f162a01f", "786f3bd4", "52aaf03d", "e4db401d")),
        Map.entry("de/skillshield/core/recognizer/general/UrlRecognizer.java",
            hex("2e660f9b", "7fd26992", "b70b475a", "6dcc6a34", "1c129fed", "b3dc5c3b", "e09b9029", "c08d1a49")),
        Map.entry("de/skillshield/core/recognizer/kv/BsnrRecognizer.java",
            hex("0f25e980", "96cccc93", "b02588f0", "3dbe65c6", "1ef08ca4", "b5747ef5", "d23da085", "6dfdd81b")),
        Map.entry("de/skillshield/core/recognizer/kv/BsnrRegionalcodes.java",
            hex("1cf6bcc9", "4cefe175", "a85e6477", "2e05d107", "00e37025", "ef6723da", "c0d0d864", "77bdc442")),
        Map.entry("de/skillshield/core/recognizer/kv/IkRecognizer.java",
            hex("42881063", "35dd53d1", "30457940", "66fdc9bc", "8edc55bf", "46a1d0f0", "75525101", "af807c9f")),
        Map.entry("de/skillshield/core/recognizer/kv/KvArt.java",
            hex("bf013523", "43902b72", "0bb63319", "5dbfdb93", "81c485d6", "59a1d97b", "7cccf914", "513038db")),
        Map.entry("de/skillshield/core/recognizer/kv/KvCheckDigits.java",
            hex("afe6d97f", "7c136b70", "9b92a480", "696056f7", "99ff341b", "9ded19b5", "126b90dd", "f5ee9a01")),
        Map.entry("de/skillshield/core/recognizer/kv/KvDatum.java",
            hex("b2ee62d2", "2dd49cbb", "01bd73f2", "0566bb46", "c33ee8b6", "7434ea1a", "00f7d6a2", "22f066ae")),
        Map.entry("de/skillshield/core/recognizer/kv/KvNumberScanner.java",
            hex("9121f8fe", "24050c36", "5ed31b04", "22ceecc7", "eb1fe5e1", "06fb01ba", "501b1c2b", "529b9d73")),
        Map.entry("de/skillshield/core/recognizer/kv/KvnrOhneKontext.java",
            hex("0233af36", "9b979c9c", "8e5c3719", "a6a0d1d5", "3fc7cfe4", "736f1276", "9d5a8283", "fbb63ef7")),
        Map.entry("de/skillshield/core/recognizer/kv/KvnrPruefziffer.java",
            hex("9ea99bd1", "90348f5f", "6ffce431", "46173ba1", "0bd8606b", "8cc020b1", "f6ecde65", "1c671c61")),
        Map.entry("de/skillshield/core/recognizer/kv/KvnrRecognizer.java",
            hex("36517903", "401e5b39", "83168e9b", "b7c5a591", "6cf8cdaf", "055ab326", "ad92628c", "ef1d545f")),
        Map.entry("de/skillshield/core/recognizer/kv/LanrRecognizer.java",
            hex("cdba62d2", "06ed2527", "37a47ae6", "f6b7445c", "db222b23", "5e188f44", "4abc6385", "303faa38")),
        Map.entry("de/skillshield/core/recognizer/kv/package-info.java",
            hex("35256691", "87e60de1", "6b6b528f", "4cbd439b", "9a592b31", "f3aa94dc", "2cc2a7f7", "7ad60dcc")),
        // Siegel-Nachtrag telefonnummern-erkennung T-5 (Plan Kapitel 6.5): Die Ausnahme fuer das Paket
        // recognizer/telefon/ ist entfallen; seine sechs Dateien sind jetzt wie alle anderen versiegelt.
        Map.entry("de/skillshield/core/recognizer/telefon/Kontextwoerter.java",
            hex("ae4f3cde", "852a851b", "efacb697", "df39d321", "bd1d7d4d", "57b1d724", "65882eb1", "1dff4e47")),
        Map.entry("de/skillshield/core/recognizer/telefon/Rufnummer.java",
            hex("05f353a3", "63482c23", "e10082e0", "033081c3", "b09a511d", "d55f3b6e", "e5b3a529", "39b646f3")),
        Map.entry("de/skillshield/core/recognizer/telefon/TelefonRecognizer.java",
            // Javadoc-Berichtigung zu T-5 (Hauptsitzung): G-7 genannt, Satz zu V-6 berichtigt; nur Kommentare
            hex("0caa8bfa", "a818c02e", "e5462c25", "cfc589a8", "f0f678e1", "bbc27b06", "7b312a7e", "d7558ee4")),
        Map.entry("de/skillshield/core/recognizer/telefon/TelefonTypen.java",
            hex("5b44de56", "a8f2a46a", "ce19aedd", "7563f5c8", "4d7aff1b", "260620e7", "692623bd", "33b41f88")),
        Map.entry("de/skillshield/core/recognizer/telefon/TelefonZeichen.java",
            hex("23ff0349", "f69b3b76", "40891d0b", "0213dd91", "905c9788", "7b5b5c11", "f80af3a4", "a633b999")),
        Map.entry("de/skillshield/core/recognizer/telefon/package-info.java",
            hex("a8299369", "fd01a182", "a2537647", "06261e39", "348e5fd1", "4809bcc5", "1f979573", "ac60747b")),
        // Siegel-Nachtrag personennamen-erkennung T-6 (Plan Kapitel 6.5): Die Ausnahme fuer das Paket recognizer/name/
        // ist entfallen; seine sieben Dateien sind jetzt wie alle anderen versiegelt (Endstand des Features).
        Map.entry("de/skillshield/core/recognizer/name/Ausloeser.java",
            hex("a52ed54f", "3f6a4417", "318e3a5d", "ac99e1af", "b0f75e26", "86083ed5", "6d06763d", "05bc60bc")),
        Map.entry("de/skillshield/core/recognizer/name/Ausnahmen.java",
            hex("0e46829d", "22b8ddd0", "fd008069", "5a24a9b8", "44b50a8d", "fbcf8874", "4793d6df", "d135039d")),
        Map.entry("de/skillshield/core/recognizer/name/NameRecognizer.java",
            hex("b3472e96", "b4c98c79", "b02b9b19", "d774d210", "56f25b57", "1a7b49a0", "09c68748", "f6589541")),
        Map.entry("de/skillshield/core/recognizer/name/NameTypen.java",
            hex("94279faa", "24a0ffc6", "0cec8448", "32d83eba", "2826a11e", "d7ebb68a", "70b3d172", "3a80a500")),
        Map.entry("de/skillshield/core/recognizer/name/NameZeichen.java",
            hex("37940d9a", "6527e34f", "3436c55d", "051e93ce", "779b5ff4", "beda784f", "7c72743f", "d302b87b")),
        Map.entry("de/skillshield/core/recognizer/name/Namensfolge.java",
            hex("2c48a4a3", "762085a3", "c7ba86fe", "7b7e32f4", "d8198710", "49fc0a2d", "f710926e", "1f9a4de3")),
        Map.entry("de/skillshield/core/recognizer/name/package-info.java",
            hex("5071a27d", "60f2bad5", "32b6e6d3", "89ddd8b6", "02274de3", "2483705e", "1f6d00c8", "54cfd2cf")),
        Map.entry("de/skillshield/core/reidentify/ReidentificationResult.java",
            hex("38c31d76", "f874fc7c", "21c734a3", "c3406d2e", "0de1d056", "f8bafcd9", "51624623", "4b052c0c")),
        Map.entry("de/skillshield/core/reidentify/Reidentifier.java",
            hex("02c2cc3a", "bb32b1a8", "d924cda4", "56f1d65b", "b3b60753", "e746c65f", "82b2b3a3", "ab370d05")),
        Map.entry("de/skillshield/core/reidentify/UnresolvedPlaceholder.java",
            hex("3f2b6b66", "14f2df69", "a648967c", "f1585a67", "c6408191", "aaa10abf", "0e3dffec", "2d96e33f")));

    // ------------------------------------------------------------------ Berechnung

    private static boolean istAusnahme(String relativ) {
        return relativ.startsWith(PROFIL_ORDNER) || relativ.equals(PROFIL_SCANNER)
                || relativ.startsWith(SERVER_ORDNER);
    }

    /** Wandelt jedes CR LF in LF; ein einzelnes CR bleibt. */
    static byte[] ohneCr(byte[] bytes) {
        ByteArrayOutputStream aus = new ByteArrayOutputStream(bytes.length);
        for (int i = 0; i < bytes.length; i++) {
            if (bytes[i] == '\r' && i + 1 < bytes.length && bytes[i + 1] == '\n') {
                continue;
            }
            aus.write(bytes[i]);
        }
        return aus.toByteArray();
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    /** Siegel aller Dateien unter der Wurzel, ohne die beiden Ausnahmen, sortiert nach Pfad. */
    static Map<String, String> siegel(Path wurzel) {
        Map<String, String> ergebnis = new TreeMap<>();
        try (Stream<Path> s = Files.walk(wurzel)) {
            List<Path> dateien = s.filter(f -> Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)).toList();
            for (Path p : dateien) {
                String relativ = wurzel.relativize(p).toString().replace('\\', '/');
                if (!istAusnahme(relativ)) {
                    ergebnis.put(relativ, sha256(ohneCr(Files.readAllBytes(p))));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return ergebnis;
    }

    /** Abweichungen als Meldungen {@code Art: Pfad}, sortiert; leer, wenn beide Siegel gleich sind. */
    static List<String> abweichungen(Map<String, String> erwartet, Map<String, String> ist) {
        List<String> meldungen = new ArrayList<>();
        for (Map.Entry<String, String> e : new TreeMap<>(erwartet).entrySet()) {
            String h = ist.get(e.getKey());
            if (h == null) {
                meldungen.add("fehlt: " + e.getKey());
            } else if (!h.equals(e.getValue())) {
                meldungen.add("geaendert: " + e.getKey());
            }
        }
        for (String pfad : new TreeMap<>(ist).keySet()) {
            if (!erwartet.containsKey(pfad)) {
                meldungen.add("neu: " + pfad);
            }
        }
        return meldungen;
    }

    // ------------------------------------------------------------------ Das Siegel

    @Test
    void kerndateien_stimmenMitDemSiegelUeberein() {
        Map<String, String> ist = siegel(QUELLE);
        assertEquals(List.of(), abweichungen(ERWARTET, ist));
        assertEquals(ERWARTET.size(), ist.size(), "Zahl der versiegelten Dateien");
    }

    @Test
    void siegel_enthaeltDieKernklassenDesPlans() {
        for (String datei : List.of("de/skillshield/core/conflict/ConflictResolver.java",
                "de/skillshield/core/recognizer/TextScanner.java", "de/skillshield/core/recognizer/Recognizer.java",
                "de/skillshield/core/model/Finding.java", "de/skillshield/core/model/FindingType.java",
                "de/skillshield/core/recognizer/general/PathRecognizer.java",
                "de/skillshield/core/recognizer/geheimnis/PasswortRecognizer.java")) {
            assertTrue(ERWARTET.containsKey(datei), "nicht versiegelt: " + datei);
        }
        assertTrue(ERWARTET.keySet().stream().noneMatch(KernQuellenSiegelTest::istAusnahme),
                "eine Ausnahme steht im Siegel");
        for (String hash : ERWARTET.values()) {
            assertTrue(hash.matches("[0-9a-f]{64}"), "ein Siegel ist kein SHA-256-Hex");
        }
    }

    @Test
    void siegel_enthaeltAlleDateienDesTelefonPakets_keineAusnahmeMehr() throws IOException {
        List<String> imSiegel = ERWARTET.keySet().stream().filter(p -> p.startsWith(TELEFON_ORDNER)).sorted().toList();
        List<String> aufPlatte;
        try (Stream<Path> s = Files.list(QUELLE.resolve(TELEFON_ORDNER))) {
            aufPlatte = s.map(p -> TELEFON_ORDNER + p.getFileName()).sorted().toList();
        }
        assertEquals(6, aufPlatte.size(), "das Paket hat sechs Dateien");
        assertEquals(aufPlatte, imSiegel, "jede Datei des Pakets ist versiegelt");
        assertTrue(imSiegel.contains(TELEFON_ORDNER + "Kontextwoerter.java"), "auch die Kontextwoerter");
        assertTrue(!istAusnahme(TELEFON_ORDNER + "Kontextwoerter.java"), "telefon/ ist keine Ausnahme");
    }

    // ------------------------------------------------------------------ Selbsttests

    private static void schreibe(Path wurzel, String relativ, String inhalt) throws IOException {
        Path datei = wurzel.resolve(relativ);
        Files.createDirectories(datei.getParent());
        Files.write(datei, inhalt.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void selbsttest_unveraenderterOrdner_keineAbweichung(@TempDir Path ordner) throws IOException {
        schreibe(ordner, "a/A.java", "class A {\n}\n");
        schreibe(ordner, "a/B.java", "class B {\n}\n");
        Map<String, String> soll = siegel(ordner);
        assertEquals(2, soll.size());
        assertEquals(List.of(), abweichungen(soll, siegel(ordner)));
    }

    @Test
    void selbsttest_geaenderteDatei_schlaegtAn(@TempDir Path ordner) throws IOException {
        schreibe(ordner, "a/A.java", "class A {\n}\n");
        schreibe(ordner, "a/B.java", "class B {\n}\n");
        Map<String, String> soll = siegel(ordner);
        schreibe(ordner, "a/B.java", "class B {\n    int x;\n}\n");
        assertEquals(List.of("geaendert: a/B.java"), abweichungen(soll, siegel(ordner)));
        // schon ein einzelnes Zeichen
        schreibe(ordner, "a/B.java", "class C {\n}\n");
        assertEquals(List.of("geaendert: a/B.java"), abweichungen(soll, siegel(ordner)));
    }

    @Test
    void selbsttest_geloeschteUndNeueDatei_schlagenAn(@TempDir Path ordner) throws IOException {
        schreibe(ordner, "a/A.java", "class A {\n}\n");
        Map<String, String> soll = siegel(ordner);
        Files.delete(ordner.resolve("a/A.java"));
        assertEquals(List.of("fehlt: a/A.java"), abweichungen(soll, siegel(ordner)));
        schreibe(ordner, "a/A.java", "class A {\n}\n");
        schreibe(ordner, "a/Neu.java", "class Neu {\n}\n");
        assertEquals(List.of("neu: a/Neu.java"), abweichungen(soll, siegel(ordner)));
    }

    @Test
    void selbsttest_zeilenenden_machenKeinenUnterschied(@TempDir Path ordner) throws IOException {
        schreibe(ordner, "a/A.java", "class A {\n    int x;\n}\n");
        Map<String, String> soll = siegel(ordner);
        schreibe(ordner, "a/A.java", "class A {\r\n    int x;\r\n}\r\n");
        assertEquals(List.of(), abweichungen(soll, siegel(ordner)));
        // ein einzelnes CR ist kein Zeilenende und zaehlt als Aenderung
        schreibe(ordner, "a/A.java", "class A {\r    int x;\r}\r");
        assertEquals(List.of("geaendert: a/A.java"), abweichungen(soll, siegel(ordner)));
    }

    @Test
    void selbsttest_nurDieDreiAusnahmenWerdenUebergangen_dasTelefonPaketGehoertZumSiegel(@TempDir Path ordner)
            throws IOException {
        schreibe(ordner, "de/skillshield/core/model/Finding.java", "class Finding {\n}\n");
        Map<String, String> soll = siegel(ordner);
        schreibe(ordner, PROFIL_ORDNER + "ProfilLeser.java", "class ProfilLeser {\n}\n");
        schreibe(ordner, PROFIL_ORDNER + "tief/Neu.java", "class Neu {\n}\n");
        schreibe(ordner, PROFIL_SCANNER, "class ProfilScanner {\n}\n");
        // Siegel-Nachtrag server-hosts-erkennung T-3: auch das Paket der Server-Erkenner wird uebergangen
        schreibe(ordner, SERVER_ORDNER + "Ipv6Recognizer.java", "class Ipv6Recognizer {\n}\n");
        schreibe(ordner, SERVER_ORDNER + "tief/Neu.java", "class Neu {\n}\n");
        assertEquals(List.of(), abweichungen(soll, siegel(ordner)));
        // Siegel-Nachtrag personennamen-erkennung T-6: das Paket der Namen-Erkenner wird nicht mehr uebergangen; eine
        // neue Datei darin schlaegt an (bis T-5 war es eine Ausnahme)
        schreibe(ordner, NAME_ORDNER + "NameRecognizer.java", "class NameRecognizer {\n}\n");
        assertEquals(List.of("neu: " + NAME_ORDNER + "NameRecognizer.java"), abweichungen(soll, siegel(ordner)));
        Files.delete(ordner.resolve(NAME_ORDNER + "NameRecognizer.java"));
        // Siegel-Nachtrag telefonnummern-erkennung T-5: das Paket der Telefon-Erkenner wird nicht mehr uebergangen;
        // eine neue Datei darin schlaegt an (bis T-4 war es eine Ausnahme)
        schreibe(ordner, TELEFON_ORDNER + "TelefonRecognizer.java", "class TelefonRecognizer {\n}\n");
        assertEquals(List.of("neu: " + TELEFON_ORDNER + "TelefonRecognizer.java"),
                abweichungen(soll, siegel(ordner)));
        Files.delete(ordner.resolve(TELEFON_ORDNER + "TelefonRecognizer.java"));
        schreibe(ordner, "de/skillshield/core/recognizer/ProfilScannerX.java", "class ProfilScannerX {\n}\n");
        schreibe(ordner, "de/skillshield/core/profilx/Fremd.java", "class Fremd {\n}\n");
        schreibe(ordner, "de/skillshield/core/recognizer/serverx/Fremd.java", "class Fremd {\n}\n");
        schreibe(ordner, "de/skillshield/core/recognizer/ServerRecognizer.java", "class ServerRecognizer {\n}\n");
        schreibe(ordner, "de/skillshield/core/recognizer/telefonx/Fremd.java", "class Fremd {\n}\n");
        schreibe(ordner, "de/skillshield/core/recognizer/TelefonRecognizer.java", "class TelefonRecognizer {\n}\n");
        schreibe(ordner, "de/skillshield/core/recognizer/namex/Fremd.java", "class Fremd {\n}\n");
        schreibe(ordner, "de/skillshield/core/recognizer/NameRecognizer.java", "class NameRecognizer {\n}\n");
        assertEquals(List.of("neu: de/skillshield/core/profilx/Fremd.java",
                "neu: de/skillshield/core/recognizer/NameRecognizer.java",
                "neu: de/skillshield/core/recognizer/ProfilScannerX.java",
                "neu: de/skillshield/core/recognizer/ServerRecognizer.java",
                "neu: de/skillshield/core/recognizer/TelefonRecognizer.java",
                "neu: de/skillshield/core/recognizer/namex/Fremd.java",
                "neu: de/skillshield/core/recognizer/serverx/Fremd.java",
                "neu: de/skillshield/core/recognizer/telefonx/Fremd.java"), abweichungen(soll, siegel(ordner)));
    }

    @Test
    void siegel_enthaeltAlleDateienDesNamePakets_keineAusnahmeMehr() throws IOException {
        List<String> imSiegel = ERWARTET.keySet().stream().filter(p -> p.startsWith(NAME_ORDNER)).sorted().toList();
        List<String> aufPlatte;
        try (Stream<Path> s = Files.list(QUELLE.resolve(NAME_ORDNER))) {
            aufPlatte = s.map(p -> NAME_ORDNER + p.getFileName()).sorted().toList();
        }
        assertEquals(7, aufPlatte.size(), "das Paket hat sieben Dateien");
        assertEquals(aufPlatte, imSiegel, "jede Datei des Pakets ist versiegelt");
        assertTrue(imSiegel.contains(NAME_ORDNER + "NameRecognizer.java"), "auch der Erkenner");
        assertTrue(!istAusnahme(NAME_ORDNER + "NameRecognizer.java"), "name/ ist keine Ausnahme");
        assertTrue(!istAusnahme(NAME_ORDNER + "tief/Neu.java"), "auch kein Unterordner");
    }

    @Test
    void selbsttest_meldungenNennenNurPfadUndArt(@TempDir Path ordner) throws IOException {
        schreibe(ordner, "a/A.java", "class A { String s = \"GEHEIMNISINHALT\"; }\n");
        Map<String, String> soll = siegel(ordner);
        schreibe(ordner, "a/A.java", "class A { String s = \"ANDERERINHALT\"; }\n");
        List<String> meldungen = abweichungen(soll, siegel(ordner));
        assertEquals(1, meldungen.size());
        for (String meldung : meldungen) {
            assertTrue(!meldung.contains("INHALT"), "Meldung enthaelt Dateiinhalt");
        }
    }

    @Test
    void selbsttest_hash_istSha256UeberDieLfFassung() {
        // SHA-256 der leeren Eingabe (bekannter Wert) und Unterschied bei unterschiedlichen Bytes
        assertEquals(hex("e3b0c442", "98fc1c14", "9afbf4c8", "996fb924", "27ae41e4", "649b934c", "a495991b",
                "7852b855"), sha256(new byte[0]));
        assertNotEquals(sha256(new byte[] {'a'}), sha256(new byte[] {'b'}));
        assertEquals(sha256(new byte[] {'a', '\n', 'b'}), sha256(ohneCr(new byte[] {'a', '\r', '\n', 'b'})));
    }
}
