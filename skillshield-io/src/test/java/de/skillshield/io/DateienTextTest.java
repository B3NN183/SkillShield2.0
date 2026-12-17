package de.skillshield.io;

import static de.skillshield.io.TextDateiHilfe.ablehnung;
import static de.skillshield.io.TextDateiHilfe.lade;
import static de.skillshield.io.TextDateiHilfe.schreibe;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.reidentify.UnresolvedPlaceholder;
import de.skillshield.io.TextDateiHilfe.Lauf;
import de.skillshield.io.TextDateiHilfe.Zustand;
import de.skillshield.io.export.Ersetzung;
import de.skillshield.io.text.Textdatei;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Fassade fuer die Textformate (datei-import-stufe1 T-2; AK-1, AK-3, AK-11 bis AK-19, AK-48, AK-49, AK-61, AK-62
 * im io-Teil, AK-65, AK-67, AK-68): Laden ueber echte Dateien in {@code @TempDir}, Pseudonymisieren, Speichern und
 * Zurueckuebersetzen mit den Dateien des eingefrorenen Pruefstands. Nichts liegt im Benutzerbereich. Alle Daten sind
 * erfunden; Meldungen nennen nur Kennungen und Zahlen, nie Inhalt.
 */
class DateienTextTest {

    private static final String[] ENDUNGEN = {"txt", "md", "log", "csv"};

    @TempDir
    Path wurzel;

    private static Ablehnung grundDes(Dateiquelle q) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.laden(q));
        return e.grund();
    }

    // ------------------------------------------------------------------ Zwischenstand und Fassade

    @Test
    void xlsxIstImZwischenstandM1_ohneDateizugriff_docxWirdGeoeffnet() throws Exception {
        // Zwischenstand von T-2: Das Format ist bekannt (AK-1), laden lehnt es noch mit M-1 ab; die Datei gibt es
        // nicht, und es kommt trotzdem M-1 und nicht M-2: Es wird nichts geoeffnet. T-6 stellt .xlsx um.
        // Erweitert durch datei-import-stufe1 T-5: .docx wird jetzt geladen; die nicht vorhandene Datei ist M-2.
        assertEquals(Ablehnung.NICHT_LESBAR, grundDes(Dateiquelle.aus(wurzel.resolve("gibt-es-nicht.docx")
                .toString())));
        // Erweitert durch datei-import-stufe1 T-6: auch .xlsx wird geladen (siehe ExcelAuszugTest); die nicht
        // vorhandene Datei ist M-2 und nicht mehr M-1 (der Zwischenstand von T-2 bis T-5 entfaellt).
        assertEquals(Ablehnung.NICHT_LESBAR, grundDes(Dateiquelle.aus(wurzel.resolve("gibt-es-nicht.XLSX")
                .toString())));
    }

    @Test
    void dieFestenGrenzenStehenInDerFassade() {
        assertEquals(4 * 1024 * 1024, Dateien.MAX_TEXTDATEI);
        assertEquals(10 * 1024 * 1024, Dateien.MAX_OFFICEDATEI);
        assertEquals(1_000_000, Dateien.MAX_ZEICHEN);
    }

    @Test
    void eineNichtVorhandeneTextdateiIstM2() throws Exception {
        assertEquals(Ablehnung.NICHT_LESBAR, grundDes(Dateiquelle.aus(wurzel.resolve("gibt-es-nicht.txt").toString())));
        Files.createDirectory(wurzel.resolve("ordner.csv"));
        assertEquals(Ablehnung.NICHT_LESBAR, grundDes(Dateiquelle.aus(wurzel.resolve("ordner.csv").toString())));
    }

    // ------------------------------------------------------------------ Laden: Matrix, Ablehnungen

    @Test
    void jederFallDerMatrixWirdGeladen_mitText_Zeichensatz_UndBericht() throws Exception {
        int nr = 0;
        for (Textdateien.Fall f : Textdateien.matrix()) {
            String endung = ENDUNGEN[nr++ % ENDUNGEN.length];
            Path datei = schreibe(wurzel, "m" + nr + "." + endung, f.bytes());
            Zustand vorher = TextDateiHilfe.zustand(datei);
            GeladeneDatei d = lade(datei);
            assertTrue(d.text().equals(f.text()), "Text " + f.id());
            assertEquals(Dateiformat.valueOf(endung.toUpperCase()), d.format(), f.id());
            assertEquals(1, d.einheitenzahl(), f.id());
            Dateibericht b = d.bericht();
            assertEquals(Zeichensatz.valueOf(f.zs().name()), b.zeichensatz().orElseThrow(), f.id());
            assertEquals(d.format(), b.format(), f.id());
            assertEquals(1, b.einheiten(), f.id());
            assertEquals(0, b.eigenschaften() + b.ausgeblendeteBlaetter() + b.ausgeblendeteZeilen()
                    + b.ausgeblendeteSpalten(), f.id());
            assertTrue(vorher.gleich(TextDateiHilfe.zustand(datei)), "Quelle unveraendert " + f.id());
        }
        assertEquals(24, nr);
    }

    @Test
    void dieAblehnungsfaelleDesPruefstandsGebenGenauIhrenGrund_nichtsWirdGeladen() throws Exception {
        int nr = 0;
        for (Textdateien.Fall f : Textdateien.ablehnungen()) {
            Path datei = schreibe(wurzel, "a" + nr++ + "." + ENDUNGEN[nr % ENDUNGEN.length], f.bytes());
            Zustand vorher = TextDateiHilfe.zustand(datei);
            Ablehnung erwartet = Ablehnung.values()[Integer.parseInt(f.erwartet().substring(2)) - 1];
            assertEquals(erwartet, ablehnung(datei), f.id());
            assertTrue(vorher.gleich(TextDateiHilfe.zustand(datei)), "Quelle unveraendert " + f.id());
        }
        assertEquals(Textdateien.ablehnungen().size(), nr);
    }

    @Test
    void nurWindows1252WirdGeladen() throws Exception {
        Textdateien.Fall f = Textdateien.nurWindows1252();
        GeladeneDatei d = lade(schreibe(wurzel, "w.txt", f.bytes()));
        assertTrue(d.text().equals(f.text()));
        assertEquals(Zeichensatz.WINDOWS_1252, d.bericht().zeichensatz().orElseThrow());
    }

    @Test
    void leerOderNurLeerraumIstM3_auchMitKennungUndUnicodeLeerzeichen() throws Exception {
        byte[][] faelle = {
            new byte[0],
            {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
            {' ', '\t', '\r', '\n'},
            " 　 \n".getBytes(StandardCharsets.UTF_8),
            {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, ' ', '\n'},
            {(byte) 0xA0, ' '}
        };
        for (int i = 0; i < faelle.length; i++) {
            Path datei = schreibe(wurzel, "leer" + i + ".txt", faelle[i]);
            assertEquals(Ablehnung.KEIN_TEXT, ablehnung(datei), "Fall " + i);
        }
        // ein einziges Zeichen genuegt
        assertEquals(1, lade(schreibe(wurzel, "ein-zeichen.txt", new byte[] {'x'})).text().length());
    }

    @Test
    void eineDateiMitZipOderPdfAnfangIstM6_unterJederTextEndung() throws Exception {
        for (String endung : ENDUNGEN) {
            Path zip = schreibe(wurzel, "z." + endung, new byte[] {'P', 'K', 3, 4, 20, 0});
            Path pdf = schreibe(wurzel, "p." + endung, "%PDF-1.7\nText".getBytes(StandardCharsets.US_ASCII));
            assertEquals(Ablehnung.ZEICHENSATZ, ablehnung(zip), endung);
            assertEquals(Ablehnung.ZEICHENSATZ, ablehnung(pdf), endung);
        }
    }

    // ------------------------------------------------------------------ AK-16: Zeilenenden, Fund in Zeile 4

    @Test
    void einFundInZeile4EinerCrlfDateiWirdAnDerRichtigenStelleErsetzt() throws Exception {
        String vorne = "Zeile eins\r\nZeile zwei\r\nZeile drei\r\nKontakt: ";
        String fund = "max.beispiel@example.org";
        String hinten = " bitte melden\r\nEnde\r\n";
        byte[] bytes = (vorne + fund + hinten).getBytes(StandardCharsets.UTF_8);
        GeladeneDatei d = lade(schreibe(wurzel, "crlf.txt", bytes));
        List<Finding> funde = DateiTestHilfe.standard().apply(d.text());
        assertEquals(1, funde.size());
        assertEquals(vorne.length(), funde.get(0).start(), "kein Versatz in Zeile 4");
        assertEquals(fund.length(), funde.get(0).end() - funde.get(0).start());
        Lauf lauf = TextDateiHilfe.pseudonymisiere(d.text(), funde);
        Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
        byte[] vorneBytes = vorne.getBytes(StandardCharsets.UTF_8);
        byte[] hintenBytes = hinten.getBytes(StandardCharsets.UTF_8);
        assertTrue(TextDateiHilfe.gemeinsamerAnfang(bytes, a.bytes()) >= vorneBytes.length, "Anfang byte-gleich");
        assertTrue(TextDateiHilfe.gemeinsamesEnde(bytes, a.bytes()) >= hintenBytes.length, "Ende byte-gleich");
        assertEquals(1, a.ersetzt());
        assertEquals(0, a.stehenGeblieben());
        assertEquals(bytes.length - fund.length() + "[[EMAIL_1]]".length(), a.bytes().length);
    }

    @Test
    void zeilenendenUndLetzterUmbruchBleibenInDerAusgabeWieInDerEingabe() throws Exception {
        for (Textdateien.Fall f : Textdateien.matrix()) {
            GeladeneDatei d = lade(schreibe(wurzel, "e" + f.id() + ".txt", f.bytes()));
            Lauf lauf = TextDateiHilfe.pseudonymisiere(d);
            Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
            String aus = TextDateiHilfe.lade(schreibe(wurzel, "aus-" + f.id() + ".txt", a.bytes())).text();
            assertTrue(aus.equals(lauf.bereich3()), "Ausgabe gleich Bereich 3 " + f.id());
            assertEquals(count(d.text(), '\r'), count(aus, '\r'), "Wagenruecklaeufe " + f.id());
            assertEquals(count(d.text(), '\n'), count(aus, '\n'), "Zeilenvorschuebe " + f.id());
            assertEquals(d.text().endsWith("\n") || d.text().endsWith("\r"), aus.endsWith("\n") || aus.endsWith("\r"),
                    "letzter Umbruch " + f.id());
        }
    }

    private static long count(String s, char c) {
        return s.chars().filter(x -> x == c).count();
    }

    // ------------------------------------------------------------------ AK-17: Struktur bleibt

    @Test
    void ausserhalbDerErsetztenStellenIstDieAusgabeByteGleich_Struktur_Ansi_Tabulatoren_Markdown() throws Exception {
        String vorne = "\u001B[31mFEHLER\u001B[0m\t# Titel\r\n\r\n    - Einrueckung\t`code` * _kursiv_ <b>"
                + "\r\n\tServer: ";
        String hinten = "\r\n\r\n\u001B[1m  Ende\u001B[0m  \t";
        String text = vorne + "srv-app07.kvbsp.local, Kontakt max.beispiel@example.org" + hinten;
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        GeladeneDatei d = lade(schreibe(wurzel, "struktur.log", bytes));
        Lauf lauf = TextDateiHilfe.pseudonymisiere(d);
        assertFalse(lauf.funde().isEmpty(), "der Fall soll Funde haben");
        Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
        int erster = lauf.funde().stream().mapToInt(Finding::start).min().orElseThrow();
        int letzter = lauf.funde().stream().mapToInt(Finding::end).max().orElseThrow();
        assertTrue(TextDateiHilfe.gemeinsamerAnfang(bytes, a.bytes())
                >= text.substring(0, erster).getBytes(StandardCharsets.UTF_8).length, "Anfang");
        assertTrue(TextDateiHilfe.gemeinsamesEnde(bytes, a.bytes())
                >= text.substring(letzter).getBytes(StandardCharsets.UTF_8).length, "Ende");
        assertEquals(lauf.funde().size(), a.ersetzt());
        assertTrue(new String(a.bytes(), StandardCharsets.UTF_8).equals(lauf.bereich3()), "gleich Bereich 3 (AK-49)");
    }

    @Test
    void keineFundeKeineAenderung_dieAusgabeIstByteGleichDerEingabe() throws Exception {
        for (Textdateien.Fall f : Textdateien.matrix()) {
            GeladeneDatei d = lade(schreibe(wurzel, "k" + f.id() + ".txt", f.bytes()));
            Lauf ohne = TextDateiHilfe.pseudonymisiere(d.text(), List.of());
            Ausgabe a = TextDateiHilfe.ausgabe(d, ohne);
            assertTrue(Arrays.equals(f.bytes(), a.bytes()), "byte-gleich " + f.id());
            assertEquals(0, a.ersetzt());
        }
    }

    // ------------------------------------------------------------------ AK-18: CSV

    /** Zahl der Felder je Zeile; Trennzeichen und Zeilenende zaehlen nur ausserhalb von Anfuehrungszeichen. */
    private static List<Integer> felderJeZeile(String csv, char trenner) {
        List<Integer> zeilen = new ArrayList<>();
        boolean innen = false;
        int felder = 1;
        boolean offen = false;
        for (int i = 0; i < csv.length(); i++) {
            char c = csv.charAt(i);
            offen = true;
            if (c == '"') {
                innen = !innen;
            } else if (!innen && c == trenner) {
                felder++;
            } else if (!innen && c == '\n') {
                zeilen.add(felder);
                felder = 1;
                offen = false;
            }
        }
        if (offen) {
            zeilen.add(felder);
        }
        return zeilen;
    }

    @Test
    void csvZeilenUndFelderBleibenGleich_beiJedemTrennzeichen() throws Exception {
        char[] trenner = {',', ';', '\t'};
        for (char t : trenner) {
            String csv = String.join(String.valueOf(t), "Name", "Server", "Kontakt", "Bemerkung") + "\r\n"
                    + String.join(String.valueOf(t), "Dienst A", "srv-app07.kvbsp.local", "max.beispiel@example.org",
                            "\"Hinweis; mit Trenner, und \"\"Zitat\"\"\"") + "\r\n"
                    + String.join(String.valueOf(t), "Dienst B", "192.0.2.47", "erika.beispiel@example.org", "ok")
                    + "\r\nletzte Zeile ohne Umbruch" + t + "x" + t + "y" + t + "z";
            GeladeneDatei d = lade(schreibe(wurzel, "t" + (int) t + ".csv", csv.getBytes(StandardCharsets.UTF_8)));
            Lauf lauf = TextDateiHilfe.pseudonymisiere(d);
            assertTrue(lauf.funde().size() >= 3, "Funde im CSV " + (int) t);
            List<Integer> vorher = felderJeZeile(d.text(), t);
            Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
            List<Integer> nachher = felderJeZeile(new String(a.bytes(), StandardCharsets.UTF_8), t);
            assertEquals(vorher, nachher, "Felder je Zeile bei Trenner " + (int) t);
            assertEquals(4, vorher.size(), "Zeilenzahl");
        }
    }

    @Test
    void bekannteGrenze_einErsetzterWertMitTrennzeichenKannDieSpaltenAendern_G16() throws Exception {
        // G-16: Die Fassade schreibt genau Bereich 3; ob ein eingesetzter Wert die Spalten aendert, warnt erst die
        // Oberflaeche (T-3). Hier: Ein Fund wird ersetzt, die Felderzahl bleibt, weil der Platzhalter kein
        // Trennzeichen enthaelt; wird ein Wert mit Trennzeichen zurueckuebersetzt, aendert sie sich.
        String csv = "a;b;c\r\n1;WERT;3\r\n";
        GeladeneDatei d = lade(schreibe(wurzel, "g16.csv", csv.getBytes(StandardCharsets.UTF_8)));
        int start = csv.indexOf("WERT");
        Finding fund = Finding.manual(FindingType.TEXT, "WERT", start, start + 4);
        Lauf lauf = TextDateiHilfe.pseudonymisiere(d.text(), List.of(fund));
        Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
        assertEquals(felderJeZeile(d.text(), ';'), felderJeZeile(new String(a.bytes(), StandardCharsets.UTF_8), ';'));
        PlaceholderMapping wertMitTrenner = PlaceholderMapping.of(Map.of("[[TEXT_1]]", "x;y;z"));
        GeladeneDatei pseudo = lade(schreibe(wurzel, "g16-aus.csv", a.bytes()));
        Rueckgabe r = Dateien.zurueckuebersetzt(pseudo, wertMitTrenner);
        assertFalse(felderJeZeile(d.text(), ';').equals(felderJeZeile(r.text(), ';')), "Spalten haben sich geaendert");
    }

    // ------------------------------------------------------------------ AK-11: Zeichensaetze bleiben

    @Test
    void dieAusgabeBehaeltZeichensatzUndKennung() throws Exception {
        String text = "Server srv-app07.kvbsp.local kostet 5 € für „Test“, Größe: groß"
                + " Kontakt max.beispiel@example.org";
        for (Textdateien.Zs zs : Textdateien.Zs.values()) {
            byte[] bytes = Textdateien.kodiere(text, zs);
            GeladeneDatei d = lade(schreibe(wurzel, "zs" + zs + ".txt", bytes));
            Lauf lauf = TextDateiHilfe.pseudonymisiere(d);
            assertFalse(lauf.funde().isEmpty(), zs.name());
            Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
            boolean mitKennung = a.bytes().length >= 3 && (a.bytes()[0] & 0xFF) == 0xEF
                    && (a.bytes()[1] & 0xFF) == 0xBB && (a.bytes()[2] & 0xFF) == 0xBF;
            assertEquals(zs == Textdateien.Zs.UTF8_MIT_KENNUNG, mitKennung, "Kennung " + zs);
            GeladeneDatei zurueck = lade(schreibe(wurzel, "zs-aus-" + zs + ".txt", a.bytes()));
            assertEquals(Zeichensatz.valueOf(zs.name()), zurueck.bericht().zeichensatz().orElseThrow(), zs.name());
            assertTrue(zurueck.text().equals(lauf.bereich3()), "Text " + zs);
            if (zs == Textdateien.Zs.WINDOWS_1252) {
                assertTrue(contains(a.bytes(), (byte) 0x80), "das Euro-Zeichen bleibt ein Byte 0x80");
                assertFalse(contains(a.bytes(), (byte) 0xE2), "kein UTF-8 in der Windows-1252-Ausgabe");
            }
        }
    }

    private static boolean contains(byte[] bytes, byte b) {
        for (byte x : bytes) {
            if (x == b) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ AK-62 (io-Teil): Roundtrip byte-gleich

    /** Laden, scannen, speichern, die gespeicherte Datei laden, zurueckuebersetzen: das Ergebnis ist die Eingabe. */
    private int roundtrip(String name, byte[] bytes) throws Exception {
        Path quelle = schreibe(wurzel, name, bytes);
        GeladeneDatei d = lade(quelle);
        Lauf lauf = TextDateiHilfe.pseudonymisiere(d);
        Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
        assertEquals(lauf.funde().size(), a.ersetzt(), name);

        Ziel ziel = Dateien.zielPruefen(wurzel.resolve("aus-" + name).toString(), d.format(),
                List.of(Dateiquelle.aus(quelle.toString())));
        assertFalse(ziel.besteht(), name);
        Dateien.schreiben(ziel, a.bytes(), false);
        Path ausgabe = wurzel.resolve("aus-" + name);
        assertTrue(Arrays.equals(a.bytes(), Files.readAllBytes(ausgabe)), "gespeichert " + name);

        GeladeneDatei pseudo = lade(ausgabe);
        assertTrue(pseudo.text().equals(lauf.bereich3()), "Ausgabe gleich Bereich 3 " + name);
        Rueckgabe r = Dateien.zurueckuebersetzt(pseudo, lauf.zuordnung());
        assertTrue(r.text().equals(d.text()), "Text gleich dem Original " + name);
        assertEquals(0, r.offen().size(), name);
        assertEquals(lauf.zuordnung().size() > 0, r.platzhalterGesamt() > 0, name);
        if (pseudo.bericht().zeichensatz().equals(d.bericht().zeichensatz())) {
            assertTrue(Arrays.equals(bytes, r.bytes()), "byte-gleich " + name);
            return 0;
        }
        // G-8: Ein Windows-1252-Original, dessen einzige Nicht-ASCII-Stellen ersetzt wurden, ist als Ausgabe reines
        // ASCII und wird beim Laden als UTF-8 erkannt; der Text stimmt (oben), die Kodierung nicht.
        assertEquals(Zeichensatz.WINDOWS_1252, d.bericht().zeichensatz().orElseThrow(), name);
        for (byte b : a.bytes()) {
            assertTrue(b >= 0, "nur ASCII in der Ausgabe " + name);
        }
        return 1;
    }

    @Test
    void roundtripMatrixIstByteGleich() throws Exception {
        int abweichend = 0;
        for (Textdateien.Fall f : Textdateien.matrix()) {
            abweichend += roundtrip("matrix-" + f.id() + ".txt", f.bytes());
        }
        assertEquals(0, abweichend, "Zeichensatz der Ausgabe anders erkannt (G-8)");
    }

    @Test
    void roundtripAllerZufallsTextdateienIstByteGleich() throws Exception {
        int dateien = 0;
        int abweichend = 0;
        for (Zufallsdateien.Datei z : Zufallsdateien.alle()) {
            if (z.format() == Zufallsdateien.PruefFormat.DOCX || z.format() == Zufallsdateien.PruefFormat.XLSX) {
                continue;
            }
            abweichend += roundtrip("zufall-" + z.format() + "-" + z.nr() + "." + z.format().name().toLowerCase(),
                    z.bytes());
            dateien++;
        }
        assertEquals(400, dateien);
        // G-8 kommt in den Zufallsdateien nicht vor; kaeme es vor, wuerde roundtrip es erklaeren und zaehlen
        assertEquals(0, abweichend, "Zeichensatz der Ausgabe anders erkannt (G-8)");
    }

    @Test
    void bekannteGrenze_dieZeichensatzErkennungKannSichIrren_G8() throws Exception {
        // Das Original ist Windows-1252 (u-Umlaut als Byte 0xFC), der einzige Umlaut wird von Hand markiert und
        // ersetzt: Die Ausgabe ist reines ASCII und wird beim Laden als UTF-8 erkannt; zurueckuebersetzt ist der
        // Text gleich, die Kodierung UTF-8 statt Windows-1252.
        byte[] original = {'G', 'r', (byte) 0xFC, 'n'};
        GeladeneDatei d = lade(schreibe(wurzel, "g8.txt", original));
        assertEquals(Zeichensatz.WINDOWS_1252, d.bericht().zeichensatz().orElseThrow());
        Finding umlaut = Finding.manual(FindingType.TEXT, "ü", 2, 3);
        Lauf lauf = TextDateiHilfe.pseudonymisiere(d.text(), List.of(umlaut));
        Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
        GeladeneDatei pseudo = lade(schreibe(wurzel, "g8-aus.txt", a.bytes()));
        assertEquals(Zeichensatz.UTF8, pseudo.bericht().zeichensatz().orElseThrow());
        Rueckgabe r = Dateien.zurueckuebersetzt(pseudo, lauf.zuordnung());
        assertEquals("Grün", r.text());
        assertFalse(Arrays.equals(original, r.bytes()), "Kodierung ist nicht die des Originals");
    }

    // ------------------------------------------------------------------ AK-61, AK-63: Rueckuebersetzung

    @Test
    void nichtAufloesbarePlatzhalterBleibenStehenUndWerdenGezaehlt() throws Exception {
        String text = "Mail [[EMAIL_1]] und [[EMAIL_2]] sowie [[IP_9]] und kaputt [EMAIL_1] Ende";
        GeladeneDatei d = lade(schreibe(wurzel, "offen.txt", text.getBytes(StandardCharsets.UTF_8)));
        PlaceholderMapping z = PlaceholderMapping.of(Map.of("[[EMAIL_1]]", "max.beispiel@example.org"));
        Rueckgabe r = Dateien.zurueckuebersetzt(d, z);
        assertEquals("Mail max.beispiel@example.org und [[EMAIL_2]] sowie [[IP_9]] und kaputt [EMAIL_1] Ende",
                r.text());
        assertEquals(4, r.platzhalterGesamt());
        assertEquals(3, r.offen().size());
        assertEquals(UnresolvedPlaceholder.Reason.UNBEKANNT, r.offen().get(0).reason());
        assertEquals(UnresolvedPlaceholder.Reason.BESCHAEDIGT, r.offen().get(2).reason());
        assertTrue(new String(r.bytes(), StandardCharsets.UTF_8).equals(r.text()));
    }

    @Test
    void eineDateiOhnePlatzhalterBleibtGleich() throws Exception {
        byte[] bytes = "Nichts zu tun, auch kein Platzhalter.\r\n".getBytes(StandardCharsets.UTF_8);
        GeladeneDatei d = lade(schreibe(wurzel, "nichts.txt", bytes));
        Rueckgabe r = Dateien.zurueckuebersetzt(d, PlaceholderMapping.of(Map.of("[[EMAIL_1]]", "a@example.org")));
        assertTrue(Arrays.equals(bytes, r.bytes()));
        assertEquals(0, r.platzhalterGesamt());
        assertEquals(List.of(), r.offen());
        Rueckgabe leer = Dateien.zurueckuebersetzt(d, PlaceholderMapping.empty());
        assertTrue(Arrays.equals(bytes, leer.bytes()));
    }

    @Test
    void einNichtDarstellbarerWertIstM18_nichtsWirdErsetztOderAbgeschnitten() throws Exception {
        PlaceholderMapping z = PlaceholderMapping.of(Map.of("[[TEXT_1]]", "Lecktestłwert und 😀"));
        // das Byte 0xE4 macht die Datei zu Windows-1252 (kein gueltiges UTF-8)
        byte[] w1252 = "Wert [[TEXT_1]] hier ä".getBytes(StandardCharsets.ISO_8859_1);
        GeladeneDatei d = lade(schreibe(wurzel, "m18.txt", w1252));
        assertEquals(Zeichensatz.WINDOWS_1252, d.bericht().zeichensatz().orElseThrow());
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.zurueckuebersetzt(d, z));
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, e.grund());
        assertFalse(TextDateiHilfe.sichtbar(e).contains("Lecktest"), "Wert in der Ausnahme");
        // in UTF-8 ist derselbe Wert darstellbar
        GeladeneDatei utf8 = lade(schreibe(wurzel, "m18b.txt", "Wert [[TEXT_1]] hier ä".getBytes(
                StandardCharsets.UTF_8)));
        assertTrue(Dateien.zurueckuebersetzt(utf8, z).text().contains("Lecktestłwert"));
    }

    @Test
    void einNichtKodierbaresZeichenInBereich3IstM17_dasKodierenWirdNieErsetztOderAbgeschnitten() throws Exception {
        // Windows-1252-Datei (das Byte 0xE4 ist kein gueltiges UTF-8); Bereich 3 traegt ein Zeichen, das dort fehlt
        GeladeneDatei d = lade(schreibe(wurzel, "r1.txt", "Wert ä".getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals(Zeichensatz.WINDOWS_1252, d.bericht().zeichensatz().orElseThrow());
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.pseudonymisiert(d,
                "Lecktestłwert ä", List.of(), PlaceholderMapping.empty(), DateiTestHilfe.standard(),
                java.util.Set.of()));
        assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
        assertFalse(TextDateiHilfe.sichtbar(e).contains("Lecktest"), "Wert in der Ausnahme");
        assertNull(e.getCause());
    }

    @Test
    void eineQuelleOhnePlatzhalterMitAnderemFormatLaesstSichRueckuebersetzen() throws Exception {
        // AK-60: Als Quelle ist jede Endung zulaessig, auch ein anderes Format als die gescannte Datei
        PlaceholderMapping z = PlaceholderMapping.of(Map.of("[[IP_1]]", "192.0.2.47"));
        GeladeneDatei d = lade(schreibe(wurzel, "antwort.md", "Server [[IP_1]] pruefen".getBytes(
                StandardCharsets.UTF_8)));
        assertEquals(Dateiformat.MD, d.format());
        assertEquals("Server 192.0.2.47 pruefen", Dateien.zurueckuebersetzt(d, z).text());
    }

    // ------------------------------------------------------------------ AK-52, AK-53 ueber die Fassade

    @Test
    void zielPruefenHaengtDieEndungDerQuelleAn_undVergleichtMitAllenQuellen() throws Exception {
        Path quelle = schreibe(wurzel, "quelle.md", "Text".getBytes(StandardCharsets.UTF_8));
        Path rueck = schreibe(wurzel, "rueck.csv", "a;b".getBytes(StandardCharsets.UTF_8));
        List<Dateiquelle> quellen = List.of(Dateiquelle.aus(quelle.toString()), Dateiquelle.aus(rueck.toString()));
        Ziel neu = Dateien.zielPruefen(wurzel.resolve("pseudonymisiert").toString(), Dateiformat.MD, quellen);
        Dateien.schreiben(neu, "x".getBytes(StandardCharsets.UTF_8), false);
        assertTrue(Files.exists(wurzel.resolve("pseudonymisiert.md")));
        Map<Path, Dateiformat> formate = Map.of(quelle, Dateiformat.MD, rueck, Dateiformat.CSV);
        for (Map.Entry<Path, Dateiformat> eintrag : formate.entrySet()) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> Dateien.zielPruefen(eintrag.getKey().toString(), eintrag.getValue(), quellen));
            assertEquals(Ablehnung.ZIEL, e.grund());
        }
        assertEquals(List.of("pseudonymisiert.md", "quelle.md", "rueck.csv"), TextDateiHilfe.namen(wurzel));
    }

    // ------------------------------------------------------------------ AK-3: sofort geschlossen

    @Test
    void direktNachDemLadenLaesstSichDieQuelleLoeschenUndVerschieben() throws Exception {
        for (Dateiformat f : List.of(Dateiformat.TXT, Dateiformat.LOG)) {
            Path q = schreibe(wurzel, "q." + f.endung(), "Inhalt der Datei".getBytes(StandardCharsets.UTF_8));
            lade(q);
            Path neu = wurzel.resolve("verschoben." + f.endung());
            Files.move(q, neu);
            lade(neu);
            Files.delete(neu);
            assertFalse(Files.exists(neu));
        }
    }

    // ------------------------------------------------------------------ Fundgleichheit (AK-78, io-Teil)

    @Test
    void dieFundeUeberDenDateiwegSindDieDesEingefuegtenTextes() throws Exception {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        for (Textdateien.Fall f : Textdateien.matrix()) {
            GeladeneDatei d = lade(schreibe(wurzel, "f" + f.id() + ".txt", f.bytes()));
            List<String> ueberDatei = DateiTestHilfe.beschreibe(d.einheitenweise(scanner).apply(d.text()));
            List<String> eingefuegt = DateiTestHilfe.beschreibe(scanner.apply(f.text()));
            assertEquals(eingefuegt, ueberDatei, f.id());
        }
        // Textformate: kein Umschlag, es ist derselbe Scanner
        GeladeneDatei d = lade(schreibe(wurzel, "f.txt", "x".getBytes(StandardCharsets.UTF_8)));
        assertTrue(d.einheitenweise(scanner) == scanner);
    }

    @Test
    void ersetzbarUndEinheitsgrenzenBeiTextformaten() throws Exception {
        GeladeneDatei d = lade(schreibe(wurzel, "e.txt", "abcdef".getBytes(StandardCharsets.UTF_8)));
        assertTrue(d.ersetzbar(0, 6));
        assertTrue(d.ersetzbar(2, 3));
        assertFalse(d.ersetzbar(-1, 3));
        assertFalse(d.ersetzbar(3, 3));
        assertFalse(d.ersetzbar(4, 3));
        assertFalse(d.ersetzbar(0, 7));
        // Erweitert durch datei-import-stufe1 T-7: ueberEinheitsgrenze entfaellt im Produkt (nur Tests benutzten es)
        assertEquals(List.of(), d.resttexte());
        // Erweitert durch T-7: ein Textformat hat keine Einheitsgrenze; ueber den Zeilenumbruch ist ersetzbar
        GeladeneDatei mehrzeilig = lade(schreibe(wurzel, "m.txt", "abc\ndef".getBytes(StandardCharsets.UTF_8)));
        assertTrue(mehrzeilig.text().contains("\n"));
        assertTrue(mehrzeilig.ersetzbar(1, 6), "ueber den Zeilenumbruch hinweg");
        assertTrue(mehrzeilig.ersetzbar(3, 4), "der Zeilenumbruch selbst");
    }

    // ------------------------------------------------------------------ AK-68, AK-69: Meldungen ohne Inhalt

    @Test
    void keineAblehnungTraegtMarkenAusNameOrdnerOderInhalt() throws Exception {
        String marke = "lecktest-31@kv-beispiel.example";
        Path ordner = Files.createDirectory(wurzel.resolve("lecktest-ordner"));
        List<Path> faelle = new ArrayList<>();
        faelle.add(schreibe(ordner, "lecktest-name-leer.txt", new byte[0]));
        faelle.add(schreibe(ordner, "lecktest-name-nul.txt", (marke + "\u0000").getBytes(StandardCharsets.UTF_8)));
        faelle.add(schreibe(ordner, "lecktest-name-bom.txt", new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF,
            (byte) 0xE2, (byte) 0x82}));
        // Windows-1252 mit dem unbelegten Byte 0x81 hinter dem Wert: kein gueltiges UTF-8, kein Windows-1252
        byte[] ansi = ("Grün " + marke + " ").getBytes(StandardCharsets.ISO_8859_1);
        ansi[ansi.length - 1] = (byte) 0x81;
        faelle.add(schreibe(ordner, "lecktest-name-zeichensatz.log", ansi));
        byte[] zuLang = new byte[Dateien.MAX_ZEICHEN + 1];
        Arrays.fill(zuLang, (byte) 'a');
        faelle.add(schreibe(ordner, "lecktest-name-lang.csv", zuLang));
        faelle.add(ordner.resolve("lecktest-name-fehlt.md"));
        faelle.add(Files.createDirectory(ordner.resolve("lecktest-unter.txt")));
        for (Path fall : faelle) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> lade(fall));
            String sichtbar = TextDateiHilfe.sichtbar(e);
            assertFalse(sichtbar.contains("lecktest"), "Marke in der Ausnahme");
            assertFalse(sichtbar.contains("kv-beispiel"), "Marke aus dem Inhalt in der Ausnahme");
            assertFalse(sichtbar.contains(wurzel.getFileName().toString()), "Ordnername in der Ausnahme");
            assertNull(e.getCause());
            assertEquals(e.grund().name(), e.getMessage());
        }
        // Namen: Format, Ziel
        // Erweitert durch datei-import-screenshots T-10 (Kap. 11 Nr. 3): .png ist angenommen, .gif uebernimmt die Rolle
        DateiAbgelehnt format = assertThrows(DateiAbgelehnt.class, () -> Dateiquelle.aus("lecktest-ordner/x.gif"));
        assertFalse(TextDateiHilfe.sichtbar(format).contains("lecktest"));
        DateiAbgelehnt ziel = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.zielPruefen(ordner.resolve("lecktest-ziel.md").toString(), Dateiformat.TXT, List.of()));
        assertFalse(TextDateiHilfe.sichtbar(ziel).contains("lecktest"));
    }

    @Test
    void toStringDerNeuenTypenNenntWederInhaltNochNamenNochPfade() throws Exception {
        String marke = "lecktest-32@kv-beispiel.example";
        Path datei = schreibe(wurzel, "lecktest-ordner-datei.txt", (marke + " und 192.0.2.47").getBytes(
                StandardCharsets.UTF_8));
        Dateiquelle q = Dateiquelle.aus(datei.toString());
        GeladeneDatei d = Dateien.laden(q);
        Lauf lauf = TextDateiHilfe.pseudonymisiere(d);
        Ausgabe a = TextDateiHilfe.ausgabe(d, lauf);
        Rueckgabe r = Dateien.zurueckuebersetzt(d, lauf.zuordnung());
        Ziel ziel = Dateien.zielPruefen(wurzel.resolve("lecktest-ziel").toString(), Dateiformat.TXT, List.of(q));
        List<Object> objekte = List.of(q, d, a, r, ziel, d.bericht(), new Ersetzung(1, 2, marke),
                new Textdatei.Inhalt(marke, Zeichensatz.UTF8), lauf);
        for (Object o : objekte) {
            String s = o.toString();
            assertFalse(s.contains("lecktest"), "Marke in toString von " + o.getClass().getSimpleName());
            assertFalse(s.contains("kv-beispiel"), "Inhalt in toString von " + o.getClass().getSimpleName());
            assertFalse(s.contains("192.0.2"), "Inhalt in toString von " + o.getClass().getSimpleName());
            assertFalse(s.contains(wurzel.getFileName().toString()), "Ordner in toString");
        }
        assertTrue(d.toString().contains("zeichen=" + d.text().length()));
    }

    @Test
    void ersetzungPrueftDenBereichUndNenntNieDenNeuenText() {
        Ersetzung e = new Ersetzung(2, 5, "geheim");
        assertEquals(2, e.start());
        assertEquals(5, e.ende());
        assertEquals("geheim", e.neu());
        assertFalse(e.toString().contains("geheim"));
        assertEquals(new Ersetzung(3, 3, ""), new Ersetzung(3, 3, ""));
        assertThrows(IllegalArgumentException.class, () -> new Ersetzung(-1, 2, "x"));
        assertThrows(IllegalArgumentException.class, () -> new Ersetzung(4, 3, "x"));
        assertThrows(NullPointerException.class, () -> new Ersetzung(0, 1, null));
    }

}
