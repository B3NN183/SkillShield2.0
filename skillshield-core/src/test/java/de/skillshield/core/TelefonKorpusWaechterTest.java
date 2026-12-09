package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Waechter fuer die Testdaten des Features telefonnummern-erkennung (Plan Kapitel 6.2, T-1; Anforderung D-16, OF-A7).
 * Er ergaenzt die bestehenden Waechter, ohne einen zu aendern: Er prueft alle Dateien unter
 * {@code src/test/resources/de/skillshield/core/telefon/} (ab T-2; fehlt der Ordner, gibt es dort nichts zu pruefen)
 * und alle Testklassen dieses Features unter {@code src/test/java} (Dateinamen beginnen mit {@code Telefon}, dazu
 * {@code SynthetischeTelefon} und {@code TextScannerStandTelefon}). Je Datei muss strikt UTF-8 ohne BOM gelten, und
 * es darf je Zeile nicht stehen:
 * <ol>
 * <li>(a) eine Zeichenfolge, die mit der Landesvorwahl {@code +49} oder {@code 0049} beginnt (davor kein Wortzeichen
 * und keines aus {@code _ . - / \ @ #}) und mit 5 bis 13 Ziffern danach als Nummer gelesen wird, deren Ziffern nicht in
 * einem der erlaubten Bereiche liegen;</li>
 * <li>(b) eine Zeichenfolge hinter einem Kontextwort aus D-4 oder D-5 (geschlossene Liste der Anforderung, Lesen wie
 * in Plan 1.3), die mit 6 bis 17 Ziffern als Nummer gelesen wird, keine Datumsform ist und deren Ziffern nicht in einem
 * der erlaubten Bereiche liegen;</li>
 * <li>(c) eine Nummer mit {@code +} und einer anderen Landesvorwahl als 49 (ab sechs Ziffern), die nicht in der
 * geschlossenen Liste der Faelle aus AK-3 und AK-12 steht ({@code SynthetischeTelefon#fremdeLaender()}, hier als
 * reine Ziffernfolgen);</li>
 * <li>(d) die Regeln von {@code GeheimnisKorpusWaechterTest#pruefeText}: E-Mail-Adresse mit nicht reservierter
 * Endung, IPv4 ausserhalb der Dokumentationsnetze, Formen nach AK-50 der Geheimnis-Erkennung.</li>
 * </ol>
 * <b>Erlaubte Bereiche</b> (nach Entfernen von {@code (0)}, ohne Trenner, ohne die Landesvorwahl {@code 49} oder
 * {@code 0049} und ohne eine fuehrende {@code 0}): der Rest beginnt mit {@code 123} (nicht vergebene Vorwahl
 * {@code 0123}), mit {@code 3023125} ({@code 030 23125}, Film und Fernsehen) oder mit {@code 391123} (die Nummer des
 * Referenz-Tickets); ein kuerzerer Rest ab fuenf Ziffern, der Anfang einer dieser Folgen ist, gilt ebenfalls. Ohne
 * Landesvorwahl und ohne fuehrende {@code 0} gilt zusaetzlich ein Rest, der mit {@code 23125} beginnt (Durchwahlteil
 * des Anschlusses {@code 23125}).
 *
 * <p><b>Lesen einer Nummer.</b> Beginn ist eine Ziffer, ein {@code +} mit Ziffer oder eine Klammer mit Ziffer; weiter
 * gehoeren Ziffern und Trenner (Leerzeichen, geschuetztes Leerzeichen, {@code -}, {@code /}, Klammern) dazu, solange
 * die Trennerfolge hoechstens drei Zeichen lang ist. Eine Nummer, deren Gruppen die Form {@code TT?MM?JJJJ} oder
 * {@code JJJJ?MM?TT} haben ({@code ?} ist {@code -}, {@code /} oder ein Leerzeichen; ohne Pruefung des Wertebereichs,
 * damit auch {@code 2026-13-45} und {@code 12 02 2026} aus AK-16 und G-10 zulaessig sind), ist keine Rufnummer. Das
 * Lesen ist einfacher und unabhaengig vom Produkt (nur Zeichenklassen, keine Logik des Erkenners); es ist bewusst
 * gruendlicher als noetig: Die Waechterpruefung meldet lieber zu viel.
 *
 * <p>Meldungen nennen Datei, Zeile und Art, nie den Wert. Die Selbsttests belegen jede Art; ihre Beispiele werden zur
 * Laufzeit zusammengesetzt, damit diese Datei sich selbst nicht meldet. Zur Laufzeit zusammengesetzte Werte in den
 * Testklassen sieht der Waechter nicht; sie pruefen reviewer und security von Hand.
 *
 * <p>Grenze: Formen ueber Zeilengrenzen, Dateien in anderen Modulen und Nummern ohne Kontextwort und ohne
 * {@code +49}/{@code 0049}/{@code +} (zum Beispiel {@code 0043}) werden nicht erkannt; die geschlossene Liste der
 * Fremdlaender-Faelle stellt nur sicher, dass keine weiteren hinzukommen, die mit {@code +} oder hinter einem
 * Kontextwort stehen. Ab Abnahme von T-1 eingefroren; es sind nur Ergaenzungen erlaubt.
 */
class TelefonKorpusWaechterTest {

    private static final Path KORPUS = Path.of("src", "test", "resources", "de", "skillshield", "core", "telefon");
    private static final Path JAVA = Path.of("src", "test", "java");

    private static final List<String> NAMENS_ANFAENGE = List.of("Telefon");
    // Ergaenzt durch telefonnummern-erkennung T-3 (nur Ergaenzung): die Testklassen des Features ohne Namensanfang
    // Telefon beziehungsweise in Unterpaketen.
    // Ergaenzt durch telefonnummern-erkennung T-4 (nur Ergaenzung): KontextwoerterTest.
    private static final List<String> ZUSATZ_DATEIEN = List.of("SynthetischeTelefon.java",
            "TextScannerStandTelefon.java", "RufnummerTest.java", "TelefonZeichenTest.java",
            "TextScannerTelefonStufeTest.java", "KontextwoerterTest.java");

    /**
     * Die 27 Kontextwoerter aus D-4, kleingeschrieben (geschlossene Liste der Anforderung), dazu {@code fax-nr.} und
     * {@code mobil-nr.} (Nachtrag zu T-1 Nr. 6; Ergaenzung durch telefonnummern-erkennung T-4).
     */
    private static final List<String> KONTEXT_D4 = List.of("tel", "tel.", "tel.-nr.", "tel.nr.", "tel./fax",
            "tel/fax", "telefon", "telefonnummer", "telefonnr.", "rufnummer", "rufnr.", "fax", "telefax", "faxnummer",
            "faxnr.", "mobil", "mobilnummer", "mobilnr.", "mobiltelefon", "handy", "handynummer", "r" + (char) 0xFC
                    + "ckruf", "r" + (char) 0xFC + "ckrufnummer", "r" + (char) 0xFC + "ckruf unter",
            "erreichbar unter", "phone", "mobile", "fax-nr.", "mobil-nr.");

    /** Die Durchwahl-Woerter aus D-5. */
    private static final List<String> KONTEXT_D5 = List.of("durchwahl", "durchwahl-nr.", "nebenstelle");

    /** Reste (ohne Landesvorwahl und fuehrende 0), mit denen eine erlaubte Nummer beginnt. */
    private static final List<String> ERLAUBTE_RESTE = List.of("123", "3023125", "391123");

    /** Die Nummern anderer Laender als reine Ziffernfolgen (AK-3, AK-12); entspricht {@code fremdeLaender()}. */
    private static final Set<String> FREMDE_ZIFFERN = ziffernDerFremdenLaender();

    static final String ART_LANDESVORWAHL = "Landesvorwahl 49 mit Nummer ausserhalb der erlaubten Bereiche";
    static final String ART_KONTEXT = "Nummer hinter Kontextwort ausserhalb der erlaubten Bereiche";
    static final String ART_FREMD = "Nummer eines anderen Landes nicht in der geschlossenen Liste";

    private static Set<String> ziffernDerFremdenLaender() {
        Set<String> menge = new HashSet<>();
        for (String nummer : SynthetischeTelefon.fremdeLaender()) {
            menge.add(nurZiffern(nummer));
        }
        return Set.copyOf(menge);
    }

    // ------------------------------------------------------------------ Zeichenklassen

    private static boolean wortzeichen(int cp) {
        if (Character.isLetterOrDigit(cp) || cp == '_') {
            return true;
        }
        int typ = Character.getType(cp);
        return typ == Character.NON_SPACING_MARK || typ == Character.COMBINING_SPACING_MARK
                || typ == Character.ENCLOSING_MARK;
    }

    private static boolean ziffer(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean leerraum(char c) {
        return c == ' ' || c == '\t' || c == (char) 0xA0 || c == (char) 0x2007 || c == (char) 0x202F;
    }

    private static boolean trenner(char c) {
        return c == ' ' || c == (char) 0xA0 || c == (char) 0x2007 || c == (char) 0x202F || c == '-' || c == '/'
                || c == '(' || c == ')';
    }

    private static String nurZiffern(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (ziffer(s.charAt(i))) {
                sb.append(s.charAt(i));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ Lesen einer Nummer

    /** Eine gelesene Nummer: Bereich in der Zeile; nur Zahlen, kein Text. */
    record Lauf(int start, int ende, String ziffern, boolean mitPlus, boolean datum) {
    }

    /** {@code true}, wenn an {@code pos} eine Nummer beginnt (Ziffer, Plus mit Ziffer, Klammer mit Ziffer). */
    static boolean beginntNummer(String zeile, int pos) {
        if (pos >= zeile.length()) {
            return false;
        }
        char c = zeile.charAt(pos);
        if (ziffer(c)) {
            return true;
        }
        return (c == '+' || c == '(') && pos + 1 < zeile.length() && ziffer(zeile.charAt(pos + 1));
    }

    /** Liest die laengste Kette ab {@code start} (dort muss {@link #beginntNummer} gelten). */
    static Lauf lese(String zeile, int start) {
        int n = zeile.length();
        int i = start;
        int letzteZiffer = start;
        int trennerLaenge = 0;
        if (zeile.charAt(i) == '+') {
            i++;
        }
        while (i < n) {
            char c = zeile.charAt(i);
            if (ziffer(c)) {
                letzteZiffer = i;
                trennerLaenge = 0;
            } else if (trenner(c)) {
                trennerLaenge++;
                if (trennerLaenge > 3) {
                    break;
                }
            } else {
                break;
            }
            i++;
        }
        String roh = zeile.substring(start, letzteZiffer + 1);
        boolean plus = roh.charAt(0) == '+';
        String ohneNull = roh.replace("(0)", "");
        return new Lauf(start, letzteZiffer + 1, nurZiffern(ohneNull), plus, istDatum(roh));
    }

    /** Gruppen zu 2-2-4 oder 4-2-2 Ziffern, getrennt durch je genau ein {@code -}, {@code /} oder Leerzeichen. */
    static boolean istDatum(String roh) {
        List<String> gruppen = new ArrayList<>();
        StringBuilder gruppe = new StringBuilder();
        char trenner = 0;
        for (int i = 0; i < roh.length(); i++) {
            char c = roh.charAt(i);
            if (ziffer(c)) {
                gruppe.append(c);
            } else if (c == '-' || c == '/' || c == ' ') {
                if (gruppe.length() == 0) {
                    return false;
                }
                gruppen.add(gruppe.toString());
                gruppe.setLength(0);
                trenner = c;
            } else {
                return false;
            }
        }
        if (gruppe.length() > 0) {
            gruppen.add(gruppe.toString());
        }
        if (gruppen.size() != 3 || trenner == 0) {
            return false;
        }
        int a = gruppen.get(0).length();
        int b = gruppen.get(1).length();
        int c = gruppen.get(2).length();
        // Die Jahresgruppe muss mit 19 oder 20 beginnen; Tag und Monat werden nicht geprueft (2026-13-45, AK-16)
        if (a == 2 && b == 2 && c == 4) {
            return jahr(gruppen.get(2));
        }
        return a == 4 && b == 2 && c == 2 && jahr(gruppen.get(0));
    }

    private static boolean jahr(String gruppe) {
        return gruppe.startsWith("19") || gruppe.startsWith("20");
    }

    /** {@code true}, wenn die Ziffern einer Nummer in einem erlaubten Bereich liegen (siehe Klassenbeschreibung). */
    static boolean erlaubt(Lauf lauf) {
        String z = lauf.ziffern();
        if (FREMDE_ZIFFERN.contains(z)) {
            return true;
        }
        String rest;
        boolean ohneVorwahl = false;
        if (z.startsWith("0049")) {
            rest = z.substring(4);
        } else if (lauf.mitPlus()) {
            if (!z.startsWith("49")) {
                return false; // Nummern anderer Laender nur aus der geschlossenen Liste (oben)
            }
            rest = z.substring(2);
        } else if (z.startsWith("0")) {
            rest = z.substring(1);
        } else {
            rest = z;
            ohneVorwahl = true;
        }
        for (String erlaubt : ERLAUBTE_RESTE) {
            if (rest.startsWith(erlaubt) || (rest.length() >= 5 && erlaubt.startsWith(rest))) {
                return true;
            }
        }
        return ohneVorwahl && rest.startsWith("23125");
    }

    // ------------------------------------------------------------------ Kontextwoerter

    /** Laenge des laengsten Kontextwortes, das an {@code pos} beginnt und dessen Ende stimmt; 0 ohne Treffer. */
    private static int kontextwortLaenge(String zeile, int pos, List<String> woerter) {
        if (pos > 0 && wortzeichen(zeile.codePointBefore(pos))) {
            return 0;
        }
        int beste = 0;
        for (String w : woerter) {
            int len = w.length();
            if (len > beste && zeile.regionMatches(true, pos, w, 0, len)) {
                int ende = pos + len;
                if (ende >= zeile.length() || !wortzeichen(zeile.codePointAt(ende))) {
                    beste = len;
                }
            }
        }
        return beste;
    }

    /** Position hinter der Luecke (Leerraum, hoechstens ein {@code :} oder {@code =}, bei D-5 ein {@code -}). */
    private static int hinterLuecke(String zeile, int pos, boolean durchwahl) {
        int n = zeile.length();
        int i = pos;
        boolean zeichen = false;
        while (i < n) {
            char c = zeile.charAt(i);
            if (leerraum(c)) {
                i++;
            } else if (!zeichen && (c == ':' || c == '=')) {
                zeichen = true;
                i++;
            } else {
                break;
            }
        }
        if (durchwahl && i + 1 < n && zeile.charAt(i) == '-' && ziffer(zeile.charAt(i + 1))) {
            i++;
        }
        return i;
    }

    // ------------------------------------------------------------------ Pruefung einer Zeile

    /** Die Arten der Verstoesse in einer Zeile (je gelesener Nummer hoechstens eine). */
    static List<String> pruefeZeile(String zeile) {
        List<String> arten = new ArrayList<>();
        Set<Integer> gelesen = new HashSet<>();
        int n = zeile.length();
        for (int i = 0; i < n; i++) {
            // (b) hinter einem Kontextwort
            int k5 = kontextwortLaenge(zeile, i, KONTEXT_D5);
            int k4 = kontextwortLaenge(zeile, i, KONTEXT_D4);
            int k = Math.max(k4, k5);
            if (k > 0) {
                int j = hinterLuecke(zeile, i + k, k5 >= k4);
                if (beginntNummer(zeile, j) && gelesen.add(j)) {
                    pruefeKontext(zeile, j, arten);
                }
                continue;
            }
            // (a) und (c) mit Plus oder 0049 am Wortanfang
            if (zeile.charAt(i) == '+' && beginntNummer(zeile, i) && plusAmWortanfang(zeile, i)) {
                if (gelesen.add(i)) {
                    pruefePlus(zeile, i, arten);
                }
            } else if (zeile.startsWith("0049", i) && landesvorwahlAmWortanfang(zeile, i) && gelesen.add(i)) {
                Lauf lauf = lese(zeile, i);
                int nach = lauf.ziffern().length() - 4;
                if (nach >= 5 && nach <= 13 && !erlaubt(lauf)) {
                    arten.add(ART_LANDESVORWAHL);
                }
            }
        }
        return arten;
    }

    private static boolean plusAmWortanfang(String zeile, int pos) {
        return pos == 0 || !wortzeichen(zeile.codePointBefore(pos));
    }

    private static boolean landesvorwahlAmWortanfang(String zeile, int pos) {
        if (pos == 0) {
            return true;
        }
        int cp = zeile.codePointBefore(pos);
        return !wortzeichen(cp) && "._-/\\@#".indexOf(cp) < 0;
    }

    private static void pruefePlus(String zeile, int pos, List<String> arten) {
        Lauf lauf = lese(zeile, pos);
        String z = lauf.ziffern();
        if (z.startsWith("49")) {
            int nach = z.length() - 2;
            if (landesvorwahlAmWortanfang(zeile, pos) && nach >= 5 && nach <= 13 && !erlaubt(lauf)) {
                arten.add(ART_LANDESVORWAHL);
            }
        } else if (z.length() >= 6 && !lauf.datum() && !erlaubt(lauf)) {
            arten.add(ART_FREMD);
        }
    }

    private static void pruefeKontext(String zeile, int pos, List<String> arten) {
        Lauf lauf = lese(zeile, pos);
        int anzahl = lauf.ziffern().length();
        if (anzahl < 6 || anzahl > 17 || lauf.datum() || erlaubt(lauf)) {
            return;
        }
        arten.add(lauf.mitPlus() && !lauf.ziffern().startsWith("49") ? ART_FREMD : ART_KONTEXT);
    }

    // ------------------------------------------------------------------ Pruefung eines Textes

    /** Prueft einen (schon dekodierten, LF-normalisierten) Text; Meldungen ohne Zeileninhalt. */
    static List<String> pruefeText(String datei, String text) {
        List<String> meldungen = new ArrayList<>(GeheimnisKorpusWaechterTest.pruefeText(datei, text));
        String[] zeilen = text.split("\n", -1);
        for (int i = 0; i < zeilen.length; i++) {
            String ort = datei + ":" + (i + 1) + ": ";
            for (String art : pruefeZeile(zeilen[i])) {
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
    void featureTestklassen_keineNummernAusserhalbDerErlaubtenBereiche_keinBomKeinUngueltigesUtf8()
            throws IOException {
        List<String> namen = dateienUnter(JAVA, true).stream().map(p -> p.getFileName().toString()).toList();
        for (String erwartet : List.of("SynthetischeTelefon.java", "TelefonKorpusWaechterTest.java",
                "TelefonStand.java", "TextScannerStandTelefon.java", "TelefonVorabMessungTest.java",
                "TelefonDifferenzTest.java")) {
            assertTrue(namen.contains(erwartet), "Feature-Datei fehlt im Lauf: " + erwartet);
        }
        assertEquals(List.of(), pruefeOrdner(JAVA, true));
    }

    @Test
    void korpusdateien_keineNummernAusserhalbDerErlaubtenBereiche() throws IOException {
        // ab T-2 liegen Dateien unter .../core/telefon/; vorher gibt es den Ordner nicht
        assertEquals(List.of(), pruefeOrdner(KORPUS, false));
    }

    @Test
    void featureDateien_auswahlNachNamen() {
        assertTrue(istFeatureDatei("TelefonDifferenzTest.java"));
        assertTrue(istFeatureDatei("TelefonPositivGenerator.java"));
        assertTrue(istFeatureDatei("SynthetischeTelefon.java"));
        assertTrue(istFeatureDatei("TextScannerStandTelefon.java"));
        assertFalse(istFeatureDatei("TextScannerTest.java"));
        assertFalse(istFeatureDatei("ServerDifferenzTest.java"));
        assertFalse(istFeatureDatei("TelefonDifferenzTest.txt"));
    }

    // ------------------------------------------------------------------ Selbsttests: erlaubte Nummern

    private static final String TEL = "Tel" + ". ";
    private static final String PLUS = "+" + "49";

    @Test
    void selbsttest_erlaubteNummern_werdenNichtGemeldet() {
        List<String> erlaubt = new ArrayList<>();
        for (String nummer : List.of(SynthetischeTelefon.N1, SynthetischeTelefon.N2, SynthetischeTelefon.N3,
                SynthetischeTelefon.REFERENZ, SynthetischeTelefon.mitEinzelziffer(),
                SynthetischeTelefon.ohneTrenner(), SynthetischeTelefon.landesvorwahlOhneTrenner(),
                SynthetischeTelefon.landesvorwahl123(), SynthetischeTelefon.referenzMitLandesvorwahl(),
                "0123/" + "456789", "(0123) " + "456789", "0123 / 456 - " + "789")) {
            erlaubt.add(TEL + nummer);
            erlaubt.add("Bitte unter " + nummer + " zurueckrufen, " + nummer);
        }
        erlaubt.add("Bitte unter " + SynthetischeTelefon.NULL49 + " 30 23125 123 anrufen");
        erlaubt.add("Bitte unter " + PLUS + " (0) 30 23125-123 anrufen");
        erlaubt.add("Bitte unter " + PLUS + "-30-23125" + "123 anrufen");
        erlaubt.add(TEL + PLUS + "(0)30-23125-" + "123");
        erlaubt.add("R" + (char) 0xFC + "ckruf unter " + "23125 " + "123");
        for (int i = 0; i < erlaubt.size(); i++) {
            assertEquals(List.of(), pruefeZeile(erlaubt.get(i)), "erlaubte Nummer wurde gemeldet, Fall " + i);
        }
    }

    @Test
    void selbsttest_fremdeLaender_ausDerGeschlossenenListe_werdenNichtGemeldet() {
        for (String nummer : SynthetischeTelefon.fremdeLaender()) {
            assertEquals(List.of(), pruefeZeile("Wert " + nummer + " fertig"), "ohne Kontextwort");
            assertEquals(List.of(), pruefeZeile(TEL + nummer), "mit Kontextwort");
        }
        assertEquals(5, FREMDE_ZIFFERN.size());
    }

    @Test
    void selbsttest_keineNummern_werdenNichtGemeldet() {
        // zu wenige und zu viele Ziffern, Datumsformen, Uhrzeit, Version, IP, Zahlen mit Plus, Kennungen
        String sieben = SynthetischeTelefon.ziffern(7).replace('0', '9');
        String achtzehn = SynthetischeTelefon.ziffern(18).replace('0', '9');
        for (String text : List.of(TEL + "9999", "Mobil " + "2026", "Telefon " + "999", "Fax " + "9",
                TEL + "2026-02-" + "12", "Telefon " + "12-02-" + "2026", "Fax " + "12/02/" + "2026",
                TEL + "2026-13-" + "45", TEL + "12 02 " + "2026", TEL + "12.02." + "2026", TEL + "10:" + "30:45",
                TEL + "192.0.2." + "47", "Version " + "4.2.1", "Preis " + "+" + "49,90 EUR", "Tage " + "+" + "49 Tage",
                "Wert " + "+" + "30 Tage", "Ticket #" + "4821399", "CHG" + "0012345", "0x" + "80070005",
                TEL + achtzehn, "Durchwahl " + "4567", "Telefonanlage " + sieben, "x" + PLUS + " 30 23125 999",
                "a@" + PLUS + " 30 99999 9", "/" + PLUS + " 30 99999 9", PLUS + " 30 " + "23", PLUS + "abc",
                "ID-" + SynthetischeTelefon.NULL49 + " 30 99999 9")) {
            assertEquals(List.of(), pruefeZeile(text), "keine Nummer ausserhalb der Bereiche erwartet");
        }
    }

    // ------------------------------------------------------------------ Selbsttests: Verstoesse je Art

    private static final String FREMD_ZIFFERN = "99" + "9999";

    @Test
    void selbsttest_landesvorwahl_nummerAusserhalbDerBereiche_wirdGemeldet() {
        assertEquals(List.of(ART_LANDESVORWAHL), pruefeZeile("Bitte unter " + PLUS + " 30 " + FREMD_ZIFFERN));
        assertEquals(List.of(ART_LANDESVORWAHL), pruefeZeile("Bitte unter " + SynthetischeTelefon.NULL49 + " 40 "
                + FREMD_ZIFFERN));
        assertEquals(List.of(ART_LANDESVORWAHL), pruefeZeile("(" + PLUS + " 89 " + FREMD_ZIFFERN + ")"));
        assertEquals(List.of(ART_LANDESVORWAHL), pruefeZeile("Fehler: " + PLUS + "-30-" + FREMD_ZIFFERN + "."));
    }

    @Test
    void selbsttest_kontextwort_nummerAusserhalbDerBereiche_wirdGemeldet() {
        for (String wort : List.of("Tel" + ". ", "Tel" + ": ", "TEL" + ". ", "Fax" + " ", "Mobil" + " ",
                "Telefon" + " = ", "Handy" + "\t", "R" + (char) 0xFC + "ckruf unter" + " ", "erreichbar unter" + " ",
                "Durchwahl" + ": ", "Durchwahl" + ": -", "Nebenstelle" + " ", "Tel" + "./Fax" + " ",
                "Tel" + ".-Nr" + ". ")) {
            assertEquals(List.of(ART_KONTEXT), pruefeZeile(wort + "0777 " + FREMD_ZIFFERN), wort);
        }
        assertEquals(List.of(ART_KONTEXT), pruefeZeile(TEL + "(0777) " + FREMD_ZIFFERN));
        assertEquals(List.of(ART_KONTEXT), pruefeZeile(TEL + "0777/" + FREMD_ZIFFERN + " Herr"));
        assertEquals(List.of(ART_KONTEXT, ART_KONTEXT),
                pruefeZeile(TEL + "0777 " + FREMD_ZIFFERN + ", Fax" + " 0888 " + FREMD_ZIFFERN));
    }

    /** Ergaenzt durch T-4: die Stichwoerter {@code Fax-Nr.} und {@code Mobil-Nr.} (Nachtrag zu T-1 Nr. 6). */
    @Test
    void selbsttest_kontextwort_faxNrUndMobilNr_nummerAusserhalbDerBereiche_wirdGemeldet() {
        for (String wort : List.of("Fax" + "-Nr" + ". ", "Mobil" + "-Nr" + ". ", "Fax" + "-Nr" + ".: ",
                "FAX" + "-NR" + ". ")) {
            assertEquals(List.of(ART_KONTEXT), pruefeZeile(wort + "0777 " + FREMD_ZIFFERN), wort);
        }
        // Gegenprobe: ein erlaubter Bereich hinter dem Stichwort wird nicht gemeldet
        assertEquals(List.of(), pruefeZeile("Fax" + "-Nr" + ". " + SynthetischeTelefon.N1));
        assertEquals(List.of(), pruefeZeile("Mobil" + "-Nr" + ". " + SynthetischeTelefon.N2));
    }

    @Test
    void selbsttest_kontextwort_wortgrenzenUndLuecke() {
        String nummer = "0777 " + FREMD_ZIFFERN;
        // Wortteil davor oder dahinter, Wort dazwischen, Zeilenumbruch: kein Kontextwort-Treffer
        assertEquals(List.of(), pruefeZeile("x" + TEL + nummer));
        assertEquals(List.of(), pruefeZeile("Telefon" + "anlage " + nummer));
        assertEquals(List.of(), pruefeZeile("Tel" + ". privat: " + nummer));
        assertEquals(List.of(), pruefeZeile("Telefon" + ":" + ":" + nummer));
    }

    @Test
    void selbsttest_fremdesLand_nichtInDerListe_wirdGemeldet() {
        String nummer = "+" + "44 20 " + "7946 " + "0999";
        assertEquals(List.of(ART_FREMD), pruefeZeile("Wert " + nummer + " fertig"));
        assertEquals(List.of(ART_FREMD), pruefeZeile(TEL + nummer));
        // die geschlossene Liste gilt nur fuer genau diese Nummern, nicht fuer andere mit gleicher Landesvorwahl
        String oesterreichAnders = "+" + "43 1 " + "0999" + "999";
        assertEquals(List.of(ART_FREMD), pruefeZeile("Wert " + oesterreichAnders));
    }

    @Test
    void selbsttest_zweiVerstoesseInEinerZeile_werdenEinzelnGemeldet() {
        String zeile = "Unter " + PLUS + " 30 " + FREMD_ZIFFERN + " oder " + SynthetischeTelefon.NULL49 + " 40 "
                + FREMD_ZIFFERN;
        assertEquals(List.of(ART_LANDESVORWAHL, ART_LANDESVORWAHL), pruefeZeile(zeile));
    }

    // ------------------------------------------------------------------ Selbsttests: Lesen und Meldungen

    @Test
    void selbsttest_lesen_trennerUndEnde() {
        assertEquals("0777999999", lese("0777 " + FREMD_ZIFFERN, 0).ziffern());
        assertEquals("0777", lese("0777 " + " " + " " + " " + FREMD_ZIFFERN, 0).ziffern(), "vier Leerzeichen beenden");
        assertEquals("0777", lese("0777, " + FREMD_ZIFFERN, 0).ziffern(), "Komma ist kein Trenner");
        assertEquals("0777", lese("0777." + FREMD_ZIFFERN, 0).ziffern(), "Punkt ist kein Trenner");
        assertEquals("49" + "3099", lese("+" + "49 (0) 30 99", 0).ziffern(), "(0) zaehlt nicht");
        assertTrue(lese("+" + "49 30", 0).mitPlus());
        assertTrue(beginntNummer("(0777)", 0));
        assertFalse(beginntNummer("(abc)", 0));
        assertFalse(beginntNummer("+" + " 49", 0));
    }

    @Test
    void selbsttest_datum_nurFormUndKeinWertebereich() {
        assertTrue(istDatum("2026-02-" + "12"));
        assertTrue(istDatum("12/02/" + "2026"));
        assertTrue(istDatum("2026 13 " + "45"));
        assertFalse(istDatum("2026-02"));
        assertFalse(istDatum("2026-02-" + "12-01"));
        assertFalse(istDatum("20260212"));
        assertFalse(istDatum("0777 " + FREMD_ZIFFERN));
        // Jahresgruppe muss mit 19 oder 20 beginnen: kein Schlupfloch fuer andere Ziffern in Datumsform
        assertFalse(istDatum("12 34 " + "5678"));
        assertFalse(istDatum("5678 34 " + "12"));
        assertTrue(istDatum("12 02 " + "2026"));
        assertTrue(istDatum("1999-12-" + "31"));
        assertEquals(List.of(ART_KONTEXT), pruefeZeile(TEL + "99 34 " + "5678"));
        assertEquals(List.of(ART_KONTEXT), pruefeZeile(TEL + "5678-34-" + "99"));
    }

    @Test
    void selbsttest_fremdesLand_mitPlusUndZiffern123_wirdGemeldet() {
        // "+1 23x ..." ist keine zugelassene Nummer: nur die geschlossene Liste gilt
        String nummer = "+" + "1 234 " + "5678";
        assertEquals(List.of(ART_FREMD), pruefeZeile("Wert " + nummer + " fertig"), "ohne Kontextwort");
        assertEquals(List.of(ART_FREMD), pruefeZeile(TEL + nummer), "hinter Kontextwort");
    }

    @Test
    void selbsttest_meldungen_nennenDateiZeileUndArt_nieDenWert() {
        String text = "ok\nBitte unter " + PLUS + " 30 " + FREMD_ZIFFERN + " zurueckrufen";
        List<String> meldungen = pruefeText("d", text);
        assertEquals(List.of("d:2: " + ART_LANDESVORWAHL), meldungen);
        for (String m : meldungen) {
            assertFalse(m.contains("9999"), "Meldung enthaelt den Wert");
            assertFalse(m.contains("zurueckrufen"), "Meldung enthaelt Zeileninhalt");
        }
    }

    @Test
    void selbsttest_emailUndIpv4_werdenWieImBestandsWaechterGemeldet() {
        String mail = "erika" + "@" + "musterfirma-xyz" + ".local";
        assertEquals(List.of("d:2: E-Mail-Adresse mit nicht reservierter Endung"), pruefeText("d", "ok\n" + mail));
        assertEquals(List.of("d:1: IPv4 ausserhalb der Dokumentationsnetze"),
                pruefeText("d", "Server 10." + "20.30.47 antwortet"));
        assertEquals(List.of(), pruefeText("d", "Server 192.0.2.47 und a" + "@" + "b.example"));
    }

    // ------------------------------------------------------------------ Selbsttests: Ordner und Kodierung

    @Test
    void selbsttest_ordner_meldetDateiUndZeile_fehlenderOrdnerIstLeer(@TempDir Path ordner) throws IOException {
        assertEquals(List.of(), pruefeOrdner(ordner.resolve("gibtEsNicht"), false));
        Files.writeString(ordner.resolve("gut.txt"), TEL + SynthetischeTelefon.N2 + "\n" + PLUS + " 30 23125123\n");
        assertEquals(List.of(), pruefeOrdner(ordner, false));
        Files.writeString(ordner.resolve("schlecht.txt"), "ok\n" + TEL + "0777 " + FREMD_ZIFFERN + "\n");
        assertEquals(List.of("schlecht.txt:2: " + ART_KONTEXT), pruefeOrdner(ordner, false));
    }

    @Test
    void selbsttest_ordner_featureDateienNachNamen(@TempDir Path ordner) throws IOException {
        Files.writeString(ordner.resolve("TelefonBeispielTest.java"), "// " + TEL + "0777 " + FREMD_ZIFFERN + "\n");
        Files.writeString(ordner.resolve("AndereTest.java"), "// " + TEL + "0777 " + FREMD_ZIFFERN + "\n");
        assertEquals(List.of("TelefonBeispielTest.java:1: " + ART_KONTEXT), pruefeOrdner(ordner, true));
        assertEquals(2, pruefeOrdner(ordner, false).size());
    }

    @Test
    void selbsttest_ordner_bomUndUngueltigesUtf8_sindFehler(@TempDir Path ordner) throws IOException {
        Files.write(ordner.resolve("bom.txt"), new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a'});
        assertThrows(IllegalStateException.class, () -> pruefeOrdner(ordner, false));
        Files.delete(ordner.resolve("bom.txt"));
        Files.write(ordner.resolve("kaputt.txt"), new byte[] {'a', (byte) 0xC3, 'b'});
        assertThrows(IllegalStateException.class, () -> pruefeOrdner(ordner, false));
        Files.delete(ordner.resolve("kaputt.txt"));
        Files.write(ordner.resolve("gut.txt"), "Rückruf\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(List.of(), pruefeOrdner(ordner, false));
    }
}
