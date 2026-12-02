package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Waechter fuer die Testdaten des Features server-hosts-erkennung (Plan Kapitel 6.2, T-1; Anforderung D-16, AK-52,
 * OF-10). Er ergaenzt die bestehenden Waechter, ohne einen zu aendern: Er prueft alle Dateien unter
 * {@code src/test/resources/de/skillshield/core/server/} (ab T-2; fehlt der Ordner, gibt es dort nichts zu pruefen)
 * und alle Testklassen dieses Features unter {@code src/test/java} (Dateinamen beginnen mit {@code Server},
 * {@code Ipv6}, {@code Fqdn}, {@code Oracle} oder {@code Odbc}, dazu {@code SynthetischeServer} und
 * {@code TextScannerStandServer}). Je Datei muss strikt UTF-8 ohne BOM gelten, und es darf je Zeile nicht stehen:
 * <ol>
 * <li>(a) eine IPv6-Form nach Plan 1.7 ausserhalb von {@code 2001:db8::/32} und {@code fe80::/10}
 * ({@code ::1} und {@code ::} sind nach 1.7 keine Form und damit erlaubt);</li>
 * <li>(b) eine Namenskette mit mindestens drei Labels, deren letztes Label ein internes Suffix ist (D-4) und deren
 * vorletztes Label weder {@code kvbsp}, {@code kv-beispiel}, {@code beispiel}, {@code example} noch hoechstens
 * drei Zeichen lang ist;</li>
 * <li>(c) eine Namenskette mit mindestens drei Labels und dem letzten Label {@code de}, {@code com}, {@code org},
 * {@code net}, {@code eu}, {@code io} oder {@code info}, deren vorletztes Label nicht {@code example} oder
 * {@code kvbsp} ist ({@code wiki.kvbsp.de} aus AK-5 ist damit erlaubt, P-8);</li>
 * <li>(d) die Regeln von {@code GeheimnisKorpusWaechterTest#pruefeText}: E-Mail-Adresse mit nicht reservierter
 * Endung, IPv4 ausserhalb der Dokumentationsnetze, Formen nach AK-50 der Geheimnis-Erkennung.</li>
 * </ol>
 * Meldungen nennen Datei, Zeile und Art, nie den Wert. Die Selbsttests belegen jede Art; ihre Beispiele werden zur
 * Laufzeit zusammengesetzt, damit diese Datei sich selbst nicht meldet.
 *
 * <p>Grenze (Abweichung von der Wortlaut-Lesart des Plans, gemeldet): Zwei-Label-Namen wie {@code fileserver.local}
 * oder {@code ASP.NET} prueft der Waechter nicht. AK-4, AK-37 und AK-38 verlangen genau solche Namen als
 * Negativbeispiele (Dateinamen, Bezeichner); ein Waechter, der sie meldet, liesse die Pflichtbeispiele nicht zu.
 * Ein echter Zwei-Label-Name (Domaene mit Suffix oder oeffentlicher Endung) wird damit nicht erkannt; die
 * Durchsicht durch reviewer und security deckt das, wie bei den bestehenden Waechtern fuer Namen. Ebenfalls
 * ungeprueft: Formen ueber Zeilengrenzen und Dateien in anderen Modulen.
 */
class ServerKorpusWaechterTest {

    private static final Path KORPUS = Path.of("src", "test", "resources", "de", "skillshield", "core", "server");
    private static final Path JAVA = Path.of("src", "test", "java");

    private static final List<String> NAMENS_ANFAENGE = List.of("Server", "Ipv6", "Fqdn", "Oracle", "Odbc");
    private static final List<String> ZUSATZ_DATEIEN = List.of("SynthetischeServer.java",
            "TextScannerStandServer.java");

    private static final List<String> INTERNE_SUFFIXE = List.of("local", "intern", "lan", "corp", "internal");
    private static final List<String> ERFUNDENE_DOMAENEN = List.of("kvbsp", "kv-beispiel", "beispiel", "example");
    private static final List<String> OEFFENTLICHE_ENDUNGEN = List.of("de", "com", "org", "net", "eu", "io", "info");

    static final String ART_IPV6 = "IPv6 ausserhalb der Dokumentationsnetze";
    static final String ART_INTERN = "interner Name mit nicht erfundener Domaene";
    static final String ART_OEFFENTLICH = "Name mit oeffentlicher Endung und nicht erfundener Domaene";

    // ------------------------------------------------------------------ Zeichenklassen

    private static boolean wortzeichen(int cp) {
        if (Character.isLetterOrDigit(cp)) {
            return true;
        }
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    private static boolean hexOderDoppelpunkt(char c) {
        return c == ':' || (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static boolean namenszeichen(char c) {
        return c == '.' || c == '-' || (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    // ------------------------------------------------------------------ (a) IPv6

    /** Die Laeufe einer Zeile, die nach Plan 1.7 (Grenzen und Form) eine IPv6-Adresse sind. */
    static List<String> ipv6Formen(String zeile) {
        List<String> formen = new ArrayList<>();
        int n = zeile.length();
        int i = 0;
        while (i < n) {
            if (!hexOderDoppelpunkt(zeile.charAt(i))) {
                i++;
                continue;
            }
            int start = i;
            while (i < n && hexOderDoppelpunkt(zeile.charAt(i))) {
                i++;
            }
            if (grenzeDavorOffen(zeile, start) && grenzeDahinterOffen(zeile, i)
                    && istIpv6(zeile.substring(start, i))) {
                formen.add(zeile.substring(start, i));
            }
        }
        return formen;
    }

    private static boolean grenzeDavorOffen(String zeile, int start) {
        if (start == 0) {
            return true;
        }
        int cp = zeile.codePointBefore(start);
        return !wortzeichen(cp) && cp != '_' && cp != '-';
    }

    private static boolean grenzeDahinterOffen(String zeile, int ende) {
        if (ende >= zeile.length()) {
            return true;
        }
        int cp = zeile.codePointAt(ende);
        if (wortzeichen(cp) || cp == '_' || cp == '-') {
            return false;
        }
        boolean punktZiffer = cp == '.' && ende + 1 < zeile.length() && zeile.charAt(ende + 1) >= '0'
                && zeile.charAt(ende + 1) <= '9';
        return !punktZiffer;
    }

    /** Form nach Plan 1.7: volle Form (acht Gruppen) oder verkuerzte Form (ein {@code ::}, 2 bis 7 Gruppen). */
    static boolean istIpv6(String lauf) {
        if (lauf.contains(":::")) {
            return false;
        }
        int doppel = lauf.indexOf("::");
        if (doppel >= 0 && lauf.indexOf("::", doppel + 2) >= 0) {
            return false;
        }
        if ((lauf.startsWith(":") && !lauf.startsWith("::")) || (lauf.endsWith(":") && !lauf.endsWith("::"))) {
            return false;
        }
        List<String> gruppen = new ArrayList<>();
        for (String teil : lauf.split(":", -1)) {
            if (!teil.isEmpty()) {
                gruppen.add(teil);
            }
        }
        for (String g : gruppen) {
            if (g.length() > 4) {
                return false;
            }
        }
        if (doppel < 0) {
            return gruppen.size() == 8;
        }
        if (gruppen.size() < 2 || gruppen.size() > 7) {
            return false;
        }
        int hexziffern = 0;
        boolean dezimal = false;
        for (String g : gruppen) {
            hexziffern += g.length();
            for (int k = 0; k < g.length(); k++) {
                dezimal |= g.charAt(k) >= '0' && g.charAt(k) <= '9';
            }
        }
        return hexziffern >= 5 && dezimal;
    }

    /** {@code true}, wenn die Adresse in {@code 2001:db8::/32} oder {@code fe80::/10} liegt. */
    static boolean imDokumentationsnetz(String lauf) {
        if (lauf.startsWith(":")) {
            return false;
        }
        int erster = lauf.indexOf(':');
        int g1 = Integer.parseInt(lauf.substring(0, erster), 16);
        if (g1 >= 0xFE80 && g1 <= 0xFEBF) {
            return true;
        }
        if (g1 != 0x2001 || lauf.charAt(erster + 1) == ':') {
            return false;
        }
        int zweiter = lauf.indexOf(':', erster + 1);
        String g2 = zweiter < 0 ? lauf.substring(erster + 1) : lauf.substring(erster + 1, zweiter);
        return Integer.parseInt(g2, 16) == 0x0DB8;
    }

    // ------------------------------------------------------------------ (b), (c) Namensketten

    /** Die Arten der Verstoesse gegen (b) und (c) in einer Zeile, je Kette hoechstens eine. */
    static List<String> namensketten(String zeile) {
        List<String> arten = new ArrayList<>();
        int n = zeile.length();
        int i = 0;
        while (i < n) {
            if (!namenszeichen(zeile.charAt(i))) {
                i++;
                continue;
            }
            int start = i;
            while (i < n && namenszeichen(zeile.charAt(i))) {
                i++;
            }
            List<String> labels = new ArrayList<>();
            for (String teil : zeile.substring(start, i).split("\\.", -1)) {
                if (!teil.isEmpty()) {
                    labels.add(teil.toLowerCase(Locale.ROOT));
                }
            }
            if (labels.size() < 3) {
                continue;
            }
            String letztes = labels.get(labels.size() - 1);
            String vorletztes = labels.get(labels.size() - 2);
            if (INTERNE_SUFFIXE.contains(letztes)) {
                if (!ERFUNDENE_DOMAENEN.contains(vorletztes) && vorletztes.length() > 3) {
                    arten.add(ART_INTERN);
                }
            } else if (OEFFENTLICHE_ENDUNGEN.contains(letztes)
                    && !vorletztes.equals("example") && !vorletztes.equals("kvbsp")) {
                arten.add(ART_OEFFENTLICH);
            }
        }
        return arten;
    }

    // ------------------------------------------------------------------ Pruefung eines Textes

    /** Prueft einen (schon dekodierten, LF-normalisierten) Text; Meldungen ohne Zeileninhalt. */
    static List<String> pruefeText(String datei, String text) {
        List<String> meldungen = new ArrayList<>(GeheimnisKorpusWaechterTest.pruefeText(datei, text));
        String[] zeilen = text.split("\n", -1);
        for (int i = 0; i < zeilen.length; i++) {
            String ort = datei + ":" + (i + 1) + ": ";
            for (String form : ipv6Formen(zeilen[i])) {
                if (!imDokumentationsnetz(form)) {
                    meldungen.add(ort + ART_IPV6);
                }
            }
            for (String art : namensketten(zeilen[i])) {
                meldungen.add(ort + art);
            }
        }
        return meldungen;
    }

    private static List<Path> dateienUnter(Path ordner, boolean nurFeatureDateien) {
        if (!Files.isDirectory(ordner)) {
            return List.of();
        }
        try (Stream<Path> s = Files.walk(ordner)) {
            return s.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .filter(p -> !nurFeatureDateien || istFeatureDatei(p.getFileName().toString()))
                    .sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static boolean istFeatureDatei(String name) {
        if (!name.endsWith(".java")) {
            return false;
        }
        if (ZUSATZ_DATEIEN.contains(name)) {
            return true;
        }
        for (String anfang : NAMENS_ANFAENGE) {
            if (name.startsWith(anfang)) {
                return true;
            }
        }
        return false;
    }

    /** Prueft alle Dateien eines Ordners (rekursiv); ein fehlender Ordner hat keine Meldung. */
    static List<String> pruefeOrdner(Path ordner, boolean nurFeatureDateien) throws IOException {
        List<String> meldungen = new ArrayList<>();
        for (Path datei : dateienUnter(ordner, nurFeatureDateien)) {
            String name = datei.getFileName().toString();
            String text = SynthetischeGeheimnisse.dekodiere(Files.readAllBytes(datei), name);
            meldungen.addAll(pruefeText(name, text));
        }
        return meldungen;
    }

    // ------------------------------------------------------------------ Lauf ueber die Dateien

    @Test
    void featureTestklassen_keineVerbotenenFormen_keinBomKeinUngueltigesUtf8() throws IOException {
        List<String> namen = dateienUnter(JAVA, true).stream().map(p -> p.getFileName().toString()).toList();
        for (String erwartet : List.of("SynthetischeServer.java", "ServerKorpusWaechterTest.java",
                "ServerStand.java", "TextScannerStandServer.java", "ServerVorabMessungTest.java",
                "ServerDifferenzTest.java")) {
            assertTrue(namen.contains(erwartet), "Feature-Datei fehlt im Lauf: " + erwartet);
        }
        assertEquals(List.of(), pruefeOrdner(JAVA, true));
    }

    @Test
    void korpusdateien_keineVerbotenenFormen() throws IOException {
        // ab T-2 liegen Dateien unter .../core/server/; vorher gibt es den Ordner nicht
        assertEquals(List.of(), pruefeOrdner(KORPUS, false));
    }

    @Test
    void featureDateien_auswahlNachNamen() {
        assertTrue(istFeatureDatei("ServerDifferenzTest.java"));
        assertTrue(istFeatureDatei("Ipv6RecognizerTest.java"));
        assertTrue(istFeatureDatei("FqdnRegelTest.java"));
        assertTrue(istFeatureDatei("OracleRegelTest.java"));
        assertTrue(istFeatureDatei("OdbcRegelTest.java"));
        assertTrue(istFeatureDatei("SynthetischeServer.java"));
        assertTrue(istFeatureDatei("TextScannerStandServer.java"));
        assertFalse(istFeatureDatei("Ipv4RecognizerTest.java"));
        assertFalse(istFeatureDatei("ProfilDifferenzTest.java"));
        assertFalse(istFeatureDatei("ServerDifferenzTest.txt"));
    }

    // ------------------------------------------------------------------ Selbsttests (a) IPv6

    @Test
    void selbsttest_ipv6_dokumentationsnetzeErlaubt() {
        assertEquals(List.of(), pruefeText("d", "Adressen 2001:db8::1 und 2001:DB8:85a3:0:0:8a2e:370:7334"));
        assertEquals(List.of(), pruefeText("d", "Link fe80::1%eth0 und febf::1 und [2001:db8::1]:8443"));
        assertEquals(List.of(), pruefeText("d", "Netz 2001:db8::/32 und 2001:0db8::1"));
    }

    @Test
    void selbsttest_ipv6_andereNetzeWerdenGemeldet_ohneWert() {
        String fremd = "2001:" + "db9" + "::1";
        assertEquals(List.of("d:2: " + ART_IPV6), pruefeText("d", "ok\nAdresse " + fremd));
        assertEquals(List.of("d:1: " + ART_IPV6), pruefeText("d", "fec0" + "::1"));
        assertEquals(List.of("d:1: " + ART_IPV6), pruefeText("d", "fe7f" + "::1"));
        assertEquals(List.of("d:1: " + ART_IPV6), pruefeText("d", "3fff" + ":db8::1"));
        assertEquals(List.of("d:1: " + ART_IPV6), pruefeText("d", "2001" + "::db8:1"));
        assertEquals(List.of("d:1: " + ART_IPV6), pruefeText("d", "3fff" + ":8071:85a3:0:0:8a2e:370:7334"));
        for (String m : pruefeText("d", "Adresse " + fremd)) {
            assertFalse(m.contains("db9"), "Meldung enthaelt den Wert");
        }
    }

    @Test
    void selbsttest_ipv6_keineFormen_werdenNichtGemeldet() {
        // Loopback, Bezeichner, Zeiten, MAC, Gruppenzahlen und Grenzen (Plan 1.7, AK-25)
        for (String kein : List.of("::1", "::", "1::", "a::b", "dead::beef", "Add::Bad", "std::string",
                "Foo::bar()", "12:30:45", "3:1", "Port:8080", "ab:cd", "00:1A:2B:3C:4D:5E",
                "00-1A-2B-3C-4D-5E", "2026-02-12T10:30:45", "20010:" + "db8::1", "2001::" + "db8::1",
                "x2001:" + "db9::1", "2001:" + "db9::1x", ":2001:" + "db9::1",
                "2001:" + "db9:85a3:0:0:8a2e:370", "2001:" + "db9:85a3:0:0:8a2e:370:" + "7334:1",
                "::ffff:" + "192.0.2.1", "_2001:" + "db9::1", "2001:" + "db9::1_")) {
            assertEquals(List.of(), ipv6Formen(kein), "keine Form erwartet, Laenge " + kein.length());
        }
    }

    @Test
    void selbsttest_ipv6_grenzenDerFormen() {
        assertEquals(1, ipv6Formen("a " + "2001:" + "db9::1.").size(), "Satzende-Punkt ist erlaubt");
        assertEquals(1, ipv6Formen("[" + "2001:" + "db9::1]:8443").size(), "Klammer ist erlaubt");
        assertEquals(1, ipv6Formen("2001:" + "db9::1%eth0").size(), "Zone ist erlaubt");
        assertEquals(2, ipv6Formen("2001:" + "db9::1, 2001:" + "db9::2").size());
        String umlaut = String.valueOf((char) 0xFC);
        assertEquals(0, ipv6Formen(umlaut + "2001:" + "db9::1").size(), "Umlaut davor ist ein Wortzeichen");
    }

    // ------------------------------------------------------------------ Selbsttests (b), (c) Namen

    @Test
    void selbsttest_namen_erfundeneUndKurzeDomaenenErlaubt() {
        assertEquals(List.of(), pruefeText("d", "Dienst app01.kvbsp.local und APP01.KVBSP.INTERN laeuft"));
        assertEquals(List.of(), pruefeText("d", "a.b.c.kvbsp.lan und x.a.b.local und a..b.local"));
        assertEquals(List.of(), pruefeText("d", "mail.kv-beispiel.corp und srv.beispiel.internal und h.example.lan"));
        assertEquals(List.of(), pruefeText("d", "wiki.kvbsp.de und www.example.com und mail.kv-beispiel.example"));
        assertEquals(List.of(), pruefeText("d", "a.b.local.json und host.kvbsp.local.bak und a.b.localhost"));
    }

    @Test
    void selbsttest_namen_zweiLabelNamenWerdenNichtGeprueft() {
        // Pflichtbeispiele AK-4, AK-37 (Grenze im Javadoc)
        assertEquals(List.of(), pruefeText("d", "fileserver.local appsettings.local srv01.lan config.local ASP.NET"));
        assertEquals(List.of(), pruefeText("d", "praxis-beispielname." + "local und musterfirma-xyz." + "de"));
    }

    @Test
    void selbsttest_namen_internerNameMitFremdemVorletztenLabel_wirdGemeldet() {
        String name = "app01.praxis-beispielname" + ".local";
        assertEquals(List.of("d:2: " + ART_INTERN), pruefeText("d", "ok\nDienst " + name + " laeuft"));
        assertEquals(List.of("d:1: " + ART_INTERN), pruefeText("d", "x.praxis-beispielname" + ".INTERN"));
        assertEquals(List.of("d:1: " + ART_INTERN), pruefeText("d", "a.b.praxis" + ".lan"));
        assertEquals(List.of("d:1: " + ART_INTERN), pruefeText("d", "a.b.praxis" + ".corp"));
        assertEquals(List.of("d:1: " + ART_INTERN), pruefeText("d", "a.b.praxis" + ".internal."));
        for (String m : pruefeText("d", name)) {
            assertFalse(m.contains("praxis"), "Meldung enthaelt den Wert");
        }
    }

    @Test
    void selbsttest_namen_oeffentlicheEndungMitFremdemVorletztenLabel_wirdGemeldet() {
        for (String ende : List.of("de", "com", "org", "net", "eu", "io", "info", "DE")) {
            assertEquals(List.of("d:1: " + ART_OEFFENTLICH), pruefeText("d", "wiki.praxis-beispielname" + "." + ende),
                    "Endung " + ende);
        }
        assertEquals(List.of(), pruefeText("d", "wiki.praxis-beispielname" + ".example"));
    }

    @Test
    void selbsttest_namen_genauEineMeldungJeKette() {
        String text = "a.praxis-beispielname" + ".local und b.praxis-beispielwert" + ".intern";
        assertEquals(List.of("d:1: " + ART_INTERN, "d:1: " + ART_INTERN), pruefeText("d", text));
    }

    // ------------------------------------------------------------------ Selbsttests (d) und Ordner

    @Test
    void selbsttest_emailUndIpv4_werdenWieImBestandsWaechterGemeldet() {
        String mail = "erika" + "@" + "musterfirma-xyz" + ".local";
        assertEquals(List.of("d:2: E-Mail-Adresse mit nicht reservierter Endung"), pruefeText("d", "ok\n" + mail));
        assertEquals(List.of("d:1: IPv4 ausserhalb der Dokumentationsnetze"),
                pruefeText("d", "Server 10." + "20.30.47 antwortet"));
        assertEquals(List.of(), pruefeText("d", "Server 192.0.2.47 und a" + "@" + "b.example"));
    }

    @Test
    void selbsttest_ordner_meldetDateiUndZeile_fehlenderOrdnerIstLeer(@TempDir Path ordner) throws IOException {
        assertEquals(List.of(), pruefeOrdner(ordner.resolve("gibtEsNicht"), false));
        Files.writeString(ordner.resolve("gut.txt"), "Dienst app01.kvbsp.local\n2001:db8::1\n");
        assertEquals(List.of(), pruefeOrdner(ordner, false));
        Files.writeString(ordner.resolve("schlecht.txt"), "ok\nAdresse " + "2001:" + "db9::1\n");
        assertEquals(List.of("schlecht.txt:2: " + ART_IPV6), pruefeOrdner(ordner, false));
    }

    @Test
    void selbsttest_ordner_featureDateienNachNamen(@TempDir Path ordner) throws IOException {
        Files.writeString(ordner.resolve("ServerBeispielTest.java"), "// Adresse " + "2001:" + "db9::1\n");
        Files.writeString(ordner.resolve("AndereTest.java"), "// Adresse " + "2001:" + "db9::1\n");
        assertEquals(List.of("ServerBeispielTest.java:1: " + ART_IPV6), pruefeOrdner(ordner, true));
        assertEquals(2, pruefeOrdner(ordner, false).size());
    }
}
