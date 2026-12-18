package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.app.Minidokument;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Teilart;
import de.skillshield.io.office.Auszug;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Texte;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Anleitung {@code docs/betrieb/dateien-anleitung.md} (datei-import-stufe1 T-8; AK-82, AK-84, AK-85): Gliederung,
 * einfache Sprache nach den Regeln von {@code einsatzreife} AK-40 (kein Fachwort der Liste, Saetze im Durchschnitt
 * hoechstens 20 und nie mehr als 35 Woerter, jede Abkuerzung beim ersten Auftreten erklaert), die fuenf Schritte mit
 * den Beschriftungen und Tastenkuerzeln des Programms, die Formate und Zahlen der Grenzen aus {@link Dateien}, zu jeder
 * der 18 Meldungen (und jeder Teilart) ein Zitat mit dem Weg, jedes Zitat wortgleich im Programm, jedes Beispiel
 * ({@code Beispiel: `Eingabe` -> `Text`}) an einer Textdatei, einer Word-Datei und einer Excel-Datei ueber die Fassade
 * belegt, und die vom Plan verlangten Aussagen (Eigenschaften, Zahlen in Excel, Dateinamen, Zuordnung, Ablageort,
 * "Zuletzt verwendet", Bereinigung vor dem Export, Zellgrenze). Die Grenzen G-1 bis G-51 prueft
 * {@code DateiGrenzenVollstaendigTest}. Der Test liest nur die Anleitung und Konstanten; Gegenproben zeigen, dass die
 * Pruefungen an schlechten Texten anschlagen. Quelltext bleibt ASCII ({@link ErsteSchritteTest#ascii} faltet).
 */
class DateiAnleitungTest {

    private static final Path QUELLE = Path.of("..", "docs", "betrieb", "dateien-anleitung.md");
    private static final Path TASTATUR = Path.of("..", "skillshield-ui", "src", "main", "java", "de", "skillshield",
            "ui", "swing", "Tastatur.java");

    /** Die Ueberschriften zweiter Ebene in der Reihenfolge der Anleitung (gefaltet). */
    static final List<String> UEBERSCHRIFTEN = List.of("Wofuer die Dateifunktion da ist", "Die fuenf Schritte",
            // Erweitert durch datei-import-screenshots T-14 (AK-79): der Abschnitt ueber Bilder steht hinter PDF
            "Welche Dateien gehen", "PDF-Dateien", "Bilder und Screenshots", "Was abgelehnt wird und was Sie dann tun",
            "Was das Programm entfernt und was es nicht prueft", "Vor dem Export aus Word oder Excel",
            "Datei zurueckuebersetzen", "Wohin mit den gespeicherten Dateien", "Bekannte Grenzen", "Fragen");

    /** Woerter, die in dieser Anleitung ausser der Liste von AK-40 nicht vorkommen sollen (innere Namen des Baus). */
    static final List<String> INNERE_NAMEN = List.of("Positivliste", "Restsuche", "Resttext", "Segment", "Fassade",
            "Sperrliste", "Regex", "Stacktrace",
            // Erweitert durch datei-import-stufe1 T-8 Durchlauf 2: Begriffe, die nur in Alltagswoertern erscheinen
            "ZIP64", "UTF-16", "AlternateContent", "Namensraum", "Namensr" + (char) 0xE4 + "ume", "Choice",
            "Fallback", "x14", "Textknoten", "Archiv", "Element", "Attribut", "Bytes");

    /** Zitate, die kein Text des Programms sind, sondern Namen aus Windows, Word oder Excel (gefaltet). */
    static final Set<String> FREMDE_ZITATE = Set.of("Zuletzt verwendet", "Als Werte einfuegen", "Tel.", "body",
            "Office", "Calibri", "Table Grid", "Wagenruecklauf", "sonstiges", "AlternateContent", "aus dem Internet",
            "persoenlich", "kein gueltiges Dokument");

    private static String anleitung() throws IOException {
        assertTrue(Files.isRegularFile(QUELLE), "die Anleitung fehlt");
        return Files.readString(QUELLE, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    // ------------------------------------------------------------------ Hilfen (rein, an Gegenproben geprueft)

    /** Alle festen Texte, die das Programm zu Dateien zeigt: Konstanten, Rueckfragen, Meldungen, Statuszeilen. */
    static List<String> programmTexte() throws IllegalAccessException {
        List<String> texte = new ArrayList<>();
        for (Field feld : Texte.class.getDeclaredFields()) {
            if (Modifier.isStatic(feld.getModifiers()) && Modifier.isPublic(feld.getModifiers())
                    && feld.getType() == String.class) {
                texte.add(((String) feld.get(null)).strip());
            }
        }
        for (Rueckfrage r : Rueckfrage.values()) {
            texte.add(r.text().strip());
        }
        for (String meldung : meldungen().values()) {
            texte.add(meldung);
        }
        texte.add(Texte.dateiGeladen(Dateiformat.DOCX, 212));
        texte.add(Texte.dateiGespeichert(3));
        texte.add(Texte.rueckDateiGespeichert(3));
        // Erweitert durch datei-import-pdf T-7: die eigenen Fassungen fuer PDF-Quellen (D-21) und die Rueckfrage
        for (Ablehnung grund : gruende()) {
            texte.add(Texte.ablehnung(new DateiAbgelehnt(grund, 1), Dateiformat.PDF));
        }
        texte.add(Texte.pdfNichtUebernommenFrage(new Dateibericht.Pdf(3, 100, 0, 0, 0, 0, 2, 0, 0, 0, 0, false, 0, 0,
                0, 0, 0)));
        // Erweitert durch datei-import-screenshots T-14 (Kap. 11 Nr. 13): die Fassungen der Meldungen fuer die Quelle
        // Bild (M-3, M-4, M-7, M-16; D-26)
        for (Ablehnung grund : List.of(Ablehnung.KEIN_TEXT, Ablehnung.ZU_GROSS, Ablehnung.UNGUELTIG,
                Ablehnung.ZIEL)) {
            texte.add(Texte.ablehnung(new DateiAbgelehnt(grund, 1), Dateiformat.PNG));
        }
        return texte;
    }

    /**
     * Aufgehoben durch datei-import-pdf T-7 (Plan Kap. 11 Nr. 11 und 13, N-30, N-50): Die Begrenzung auf M-1 bis M-18
     * und die sieben Teilarten der Stufe 1 entfaellt. Aufgehoben durch datei-import-screenshots T-14 (Kap. 11
     * Nr. 13): Die Anleitung zitiert alle 27 Meldungen und alle acht Teilarten; die Begrenzung auf M-1 bis M-22 und
     * ihr Stolperdraht entfallen.
     */
    static List<Ablehnung> gruende() {
        return List.of(Ablehnung.values());
    }

    /** Laenge des festen Anfangs einer Meldung, mit dem die Anleitung sie zitiert. */
    private static final int ANFANG_ZEICHEN = 24;

    static List<Teilart> teilarten() {
        return List.of(Teilart.values());
    }

    /** Alle Meldungen M-1 bis M-22 mit jeder Teilart und den Zahlen 0 bis 3, Schluessel nur zur Fehlersuche. */
    static Map<String, String> meldungen() {
        Map<String, String> map = new java.util.LinkedHashMap<>();
        for (Ablehnung grund : gruende()) {
            for (int zahl = 0; zahl <= 3; zahl++) {
                if (grund == Ablehnung.NICHT_GEPRUEFT) {
                    for (Teilart teilart : teilarten()) {
                        map.put(grund + "/" + teilart + "/" + zahl,
                                Texte.ablehnung(new DateiAbgelehnt(grund, teilart, zahl)));
                    }
                } else {
                    map.put(grund + "/" + zahl, Texte.ablehnung(new DateiAbgelehnt(grund, zahl)));
                }
            }
        }
        return map;
    }

    /** Ob das Zitat ein Text des Programms ist: gleich oder (ab 12 Zeichen) der feste Anfang eines Textes. */
    static boolean imProgramm(String zitat, List<String> texte) {
        String z = ErsteSchritteTest.ascii(zitat.strip());
        for (String text : texte) {
            String t = ErsteSchritteTest.ascii(text);
            if (t.equals(z) || z.length() >= 12 && t.startsWith(z)) {
                return true;
            }
        }
        return false;
    }

    static List<String> unbekannteZitate(String text, List<String> texte) {
        List<String> falsch = new ArrayList<>();
        for (String zitat : ErsteSchritteTest.zitate(text)) {
            String gefaltet = ErsteSchritteTest.ascii(zitat.strip());
            if (!imProgramm(zitat, texte) && !FREMDE_ZITATE.contains(gefaltet) && !gefaltet.equals(yThorn())) {
                falsch.add(zitat);
            }
        }
        return falsch;
    }

    /** Die Zeichen "y mit Trema" und "Thorn" (die Bytes FF FE einer Windows-1252-Datei), als Zitat von G-28. */
    private static String yThorn() {
        return "" + (char) 0xFF + (char) 0xFE;
    }

    /** Die Meldungen (Ablehnung und Teilart), zu denen kein Zitat der Anleitung passt. */
    static List<String> nichtZitierteMeldungen(String abschnitt) {
        List<String> zitate = ErsteSchritteTest.zitate(abschnitt);
        Map<String, String> alle = meldungen();
        List<String> fehlt = new ArrayList<>();
        for (Ablehnung grund : gruende()) {
            List<String> arten = new ArrayList<>();
            if (grund == Ablehnung.NICHT_GEPRUEFT) {
                for (Teilart t : teilarten()) {
                    arten.add("/" + t + "/");
                }
            } else {
                arten.add("/");
            }
            for (String art : arten) {
                boolean gefunden = false;
                for (Map.Entry<String, String> e : alle.entrySet()) {
                    String schluessel = e.getKey();
                    if (!schluessel.startsWith(grund + art) || gefunden) {
                        continue;
                    }
                    for (String zitat : zitate) {
                        if (zitat.length() >= 12 && ErsteSchritteTest.ascii(e.getValue())
                                .startsWith(ErsteSchritteTest.ascii(zitat.strip()))) {
                            gefunden = true;
                        }
                    }
                }
                if (!gefunden) {
                    fehlt.add(grund + art);
                }
            }
        }
        return fehlt;
    }

    /** Aufzaehlungspunkte ({@code - }) mit einem Zitat am Anfang, hinter dem kein Weg (weiterer Satz) steht. */
    static List<String> punkteOhneWeg(String abschnitt) {
        List<String> schlecht = new ArrayList<>();
        int nummer = 0;
        for (String zeile : abschnitt.split("\n")) {
            if (!zeile.startsWith("- ")) {
                continue;
            }
            nummer++;
            int bis = zeile.indexOf((char) 0x201C);
            String rest = bis < 0 ? "" : zeile.substring(bis + 1).replaceFirst("^[:.\\s]+", "");
            if (!zeile.startsWith("- " + (char) 0x201E) || rest.length() < 12) {
                schlecht.add("Meldung " + nummer);
            }
        }
        return schlecht;
    }

    // ------------------------------------------------------------------ Gliederung, Sprache

    @Test
    void gliederung_dieElfUeberschriftenInDerReihenfolgeDerAnleitung() throws IOException {
        String text = anleitung();
        assertEquals(UEBERSCHRIFTEN, ErsteSchritteTest.ueberschriften(text), "Ueberschriften zweiter Ebene");
        assertTrue(text.startsWith("# "), "Hauptueberschrift");
    }

    @Test
    void einfacheSprache_keinFachwortKeinInnererName_saetzeImDurchschnittHoechstens20_keinSatzUeber35()
            throws IOException {
        String text = anleitung();
        assertEquals(List.of(), ErsteSchritteTest.fachwoerter(text), "Fachwoerter aus AK-40");
        List<String> innere = new ArrayList<>();
        for (String name : INNERE_NAMEN) {
            if (Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(name) + "(?![\\p{L}\\p{N}])",
                    Pattern.CASE_INSENSITIVE).matcher(text).find()) {
                innere.add(name);
            }
        }
        assertEquals(List.of(), innere, "innere Namen");
        List<Integer> laengen = ErsteSchritteTest.satzlaengen(text);
        assertTrue(laengen.size() >= 100, "Zahl der Saetze: " + laengen.size());
        assertTrue(ErsteSchritteTest.durchschnitt(laengen) <= ErsteSchritteTest.MAX_DURCHSCHNITT,
                "Durchschnitt: " + ErsteSchritteTest.durchschnitt(laengen));
        int laengster = laengen.stream().mapToInt(Integer::intValue).max().orElse(0);
        assertTrue(laengster <= ErsteSchritteTest.MAX_SATZ, "laengster Satz: " + laengster + " Woerter");
    }

    @Test
    void jedeAbkuerzungIstBeimErstenAuftretenErklaert_keineKettenAusNeunZiffern() throws IOException {
        String text = anleitung();
        assertEquals(List.of(), ErsteSchritteTest.unerklaerteAbkuerzungen(text), "unerklaerte Abkuerzungen");
        assertTrue(text.contains("KI (k"), "die Erklaerung der KI steht da");
        assertFalse(Pattern.compile("\\d(?:[ .\\-/]?\\d){8,}").matcher(text).find(), "keine neun Ziffern in Folge");
    }

    @Test
    void keinPflichtwertUndKeineTicketzeileInDerAnleitung() throws IOException {
        String text = anleitung();
        for (String pflicht : ReferenzTicketStand.PFLICHT_SCHUTZ) {
            assertFalse(text.contains(pflicht), "ein Pflichtwert steht in der Anleitung");
        }
        for (String zeile : ReferenzTicketStand.ticket().lines().map(String::strip).filter(z -> z.length() >= 20)
                .toList()) {
            assertFalse(text.contains(zeile), "eine Zeile des Referenz-Tickets steht in der Anleitung");
        }
    }

    // ------------------------------------------------------------------ Inhalt nach AK-82

    @Test
    void dieFuenfSchritte_nennenDieBeschriftungenUndDieTastenkuerzelDesProgramms() throws IOException {
        String abschnitt = ErsteSchritteTest.abschnitt(anleitung(), "Die fuenf Schritte");
        assertEquals(List.of(1, 2, 3, 4, 5), new ArrayList<>(ErsteSchritteTest.punkte(abschnitt).keySet()),
                "fuenf nummerierte Schritte");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of(Texte.DATEI_OEFFNEN, Texte.SCANNEN,
                Texte.DATEI_SPEICHERN, Texte.VORSCHLAG_NAME, "Strg+O", "Strg+Enter", "Strg+S",
                "Einheit", Rueckfrage.EINGABE_ERSETZEN.text(),
                Rueckfrage.OHNE_ERSETZUNG_SPEICHERN.text(), Rueckfrage.ZIEL_ERSETZEN.text(),
                Texte.dateiGeladen(Dateiformat.DOCX, 212), Texte.dateiGespeichert(3))), "fuenf Schritte");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(ErsteSchritteTest.abschnitt(anleitung(),
                "Wofuer die Dateifunktion da ist"), List.of("Die Originaldatei bleibt immer unveraendert",
                "nur an zwei Stellen")), "Original und Schreibstellen");
        String tastatur = Files.readString(TASTATUR, StandardCharsets.UTF_8);
        assertTrue(tastatur.contains("KeyEvent.VK_O, STRG)") && tastatur.contains("KeyEvent.VK_S, STRG)")
                && tastatur.contains("KeyEvent.VK_D, STRG | UMSCHALT"), "die Kuerzel stehen im Programm");
        String rueck = ErsteSchritteTest.abschnitt(anleitung(), "Datei zurueckuebersetzen");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(rueck, List.of(Texte.DATEI_ZURUECKUEBERSETZEN,
                "Strg+Umschalt+D", Texte.DATEI_SPEICHERN, Texte.FUER_KI_KOPIEREN, Texte.NICHT_ZURUECKUEBERSETZT,
                Rueckfrage.KLARTEXT_SPEICHERN.text(), Texte.VORSCHLAG_NAME_RUECK, "nur, solange das Programm "
                + "geoeffnet ist", "nach dem Beenden", "nach einem neuen Scan", Texte.ZURUECKSETZEN)),
                "Rueckuebersetzung");
    }

    @Test
    void dieFormateUndZahlenSindDieDesProgramms() throws IOException {
        String abschnitt = ErsteSchritteTest.abschnitt(anleitung(), "Welche Dateien gehen");
        List<String> stichworte = new ArrayList<>(List.of("PDF", "Screenshots", "UTF-8", "Windows-1252",
                "selben Zeichensatz", "nicht waehlen"));
        // Erweitert durch datei-import-pdf T-7 (Plan Kap. 11 Nr. 11, N-30): PDF ist das siebte Format; der
        // Stolperdraht values().length == 7 ist erfuellt, die Anleitung nennt jede Endung.
        // Aufgehoben durch datei-import-screenshots T-14 (Kap. 11 Nr. 13): Es gibt neun Formate, und die Anleitung
        // nennt alle Endungen, auch .png, .jpg und .jpeg (die Begrenzung auf sieben Formate entfaellt)
        for (Dateiformat f : Dateiformat.values()) {
            stichworte.add("`." + (f.istBild() ? f.endung() : f.name().toLowerCase(Locale.ROOT)) + "`");
        }
        stichworte.add("`.jpeg`");
        assertEquals(9, Dateiformat.values().length, "neun Formate: sechs der Stufe 1, PDF und zwei Bildformate");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, stichworte), "Formate");
        assertEquals(4, Dateien.MAX_TEXTDATEI / (1024 * 1024));
        assertEquals(10, Dateien.MAX_OFFICEDATEI / (1024 * 1024));
        assertEquals(1_000_000, Dateien.MAX_ZEICHEN);
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("hoechstens 4 MiB",
                "hoechstens 10 MiB", "hoechstens 1.000.000 Zeichen", "Bilddatei darf hoechstens 10 MiB")),
                "Zahlen der Grenzen");
        assertEquals(10, Dateien.MAX_BILDDATEI / (1024 * 1024), "die Grenze der Bilddatei");
        assertEquals(32_767, Auszug.MAX_ZELLE);
    }

    /** Der feste Anfang der Meldungen M-19 bis M-27 (ohne Zahl), gefaltet, wie ihn die Anleitung zitieren muesste. */
    private static List<String> anfaengeNeuerMeldungen() {
        List<String> anfaenge = new ArrayList<>();
        List<Ablehnung> alle = List.of(Ablehnung.values());
        for (Ablehnung g : alle.subList(alle.indexOf(Ablehnung.SEITEN_OHNE_TEXT), alle.size())) {
            anfaenge.add(ErsteSchritteTest.ascii(Texte.ablehnung(new DateiAbgelehnt(g, 3)))
                    .substring(0, ANFANG_ZEICHEN));
        }
        return anfaenge;
    }

    /**
     * Ersetzt durch datei-import-pdf T-7 den Stolperdraht von T-4 (reviewer R-3, N-30): Die Begrenzung auf M-1 bis
     * M-18 ist aufgehoben. Ersetzt durch datei-import-screenshots T-14 (Kap. 11 Nr. 13) die Begrenzung auf M-1 bis
     * M-22 samt Stolperdraht: Die Anleitung nennt M-19 bis M-27 und die Teilart "Formulare (XFA)" und wird auf Zitat
     * und Weg geprueft wie die alten Meldungen.
     */
    @Test
    void dieAnleitungNenntM19BisM27UndDieTeilartXfa_keineBegrenzungMehr() throws IOException {
        assertEquals(27, Ablehnung.values().length, "M-1 bis M-27");
        assertEquals(27, gruende().size(), "alle Gruende werden geprueft");
        assertEquals(8, teilarten().size(), "alle Teilarten werden geprueft");
        String text = ErsteSchritteTest.ascii(anleitung());
        List<String> anfaenge = anfaengeNeuerMeldungen();
        assertEquals(9, anfaenge.size(), "M-19 bis M-27");
        for (String anfang : anfaenge) {
            assertTrue(text.contains(anfang), "die Anleitung nennt \"" + anfang + "\"");
        }
        assertTrue(text.contains("Formulare (XFA)"), "Teilart FORMULARE_XFA");
        assertTrue(text.contains("PDF als siebtes Format") || text.contains("PDF-Dateien gehen als siebtes Format"),
                "PDF als siebtes Format");
    }

    /**
     * Die neun Formate und ihre Endungen (Kap. 11 Nr. 13, N-65, A-T10-3): Die Anleitung nennt in "Welche Dateien gehen"
     * jede Endung, auch {@code .png}, {@code .jpg} und {@code .jpeg}; das Programm nimmt dieselben an.
     */
    @Test
    void dieAnleitungNenntJedeEndungDesProgramms_auchDieDerBilder() throws IOException {
        String abschnitt = ErsteSchritteTest.abschnitt(anleitung(), "Welche Dateien gehen");
        List<String> endungen = new ArrayList<>(List.of("jpeg"));
        for (Dateiformat f : Dateiformat.values()) {
            if (f.istBild()) {
                endungen.add(f.endung());
            }
        }
        assertEquals(List.of("jpeg", "png", "jpg"), endungen);
        for (String endung : endungen) {
            assertTrue(abschnitt.contains("`." + endung + "`"), "." + endung + " steht in der Anleitung");
            assertTrue(Dateiformat.ausDateiname("bild." + endung).isPresent(), "das Programm nimmt ." + endung);
        }
        assertTrue(Dateiformat.ausDateiname("bild.gif").isEmpty(), "andere Bildformate lehnt das Programm ab");
        assertTrue(abschnitt.contains("`.gif`"), "die Anleitung nennt .gif als Beispiel fuer ein abgelehntes Format");
    }

    @Test
    void jedeMeldungHatEinZitatMitDemWeg_undJedesZitatStehtWortgleichImProgramm() throws Exception {
        String text = anleitung();
        String abschnitt = ErsteSchritteTest.abschnitt(text, "Was abgelehnt wird und was Sie dann tun");
        // Erweitert durch datei-import-screenshots T-14: Das Programm kennt M-1 bis M-27, die Anleitung alle
        assertEquals(27, Ablehnung.values().length, "M-1 bis M-27");
        assertEquals(27, gruende().size(), "M-1 bis M-27 stehen in der Anleitung");
        assertEquals(List.of(), nichtZitierteMeldungen(abschnitt), "Meldungen ohne Zitat");
        assertEquals(List.of(), punkteOhneWeg(abschnitt), "Meldungen ohne Weg");
        assertEquals(List.of(), unbekannteZitate(text, programmTexte()), "Zitate, die es im Programm nicht gibt");
        assertTrue(ErsteSchritteTest.zitate(text).size() >= 50, "Zahl der Zitate");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("alle Kommentare",
                "alle Aenderungen an", "alle Bilder", "Als Werte einfuegen", "Passwortschutz", "ohne Makros")),
                "die Wege");
    }

    @Test
    void dieAussagenDerAnleitung_eigenschaftenZahlenDateinamenZuordnungAblageUndBereinigung() throws IOException {
        String text = anleitung();
        String entfernt = ErsteSchritteTest.abschnitt(text, "Was das Programm entfernt und was es nicht prueft");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(entfernt, List.of("Eigenschaften werden entfernt", "Autor",
                "Zahlen und Datumswerte in Excel-Zellen werden nicht geprueft", "Dateinamen und Ordnernamen werden "
                + "nicht geprueft", "Ausgeblendetes wird mitgeprueft", "bewusst abwaehlen", "nur aus Sonderzeichen",
                "von Hand", "32.767 Zeichen")), "entfernt und nicht geprueft");
        assertTrue(text.split("Zahlen und Datumswerte in Excel-Zellen werden nicht gepr").length >= 3,
                "der Satz steht deutlich (fett) im Abschnitt und bei G-2");
        String export = ErsteSchritteTest.abschnitt(text, "Vor dem Export aus Word oder Excel");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(export, List.of("Blattschutz", "Mappenschutz",
                "Dokumentschutz", "persoenliche Ansichten", "Dokumentvariablen", "Serienbrief-Verbindungen")),
                "Bereinigung vor dem Export");
        String ablage = ErsteSchritteTest.abschnitt(text, "Wohin mit den gespeicherten Dateien");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(ablage, List.of("lokalen Ordner", "synchronisierten Ordner",
                "Netzfreigabe", "Zuletzt verwendet", "Zwischendatei")), "Ablage");
        String schluss = ErsteSchritteTest.abschnitt(text, "Fragen");
        assertTrue(schluss.contains("[Name oder Postfach des Ansprechpartners hier eintragen]"), "Platzhalter");
    }

    // ------------------------------------------------------------------ Bilder und Screenshots (T-14, AK-79)

    /** Die Zahlen der Anleitung aus dem Bericht messung-t13.txt (endgueltige Werte, N-153); dort stehen die Belege. */
    private static final List<String> BILD_ZAHLEN = List.of("147 von 200", "73,5 %", "131 von 200", "65,5 %",
            "48 von 200", "24,0 %", "13 von 44", "33,3 %", "30,8 %", "35,7 %", "69,2 %", "0,5 %", "60 Sekunden",
            "25 Millionen", "72,5 %");

    /** Alte Aussagen, die nach dem Feature nicht mehr stimmen (gefaltet; AK-79, AK-84, N-124 Nr. 1). */
    private static final List<String> ALTE_BILD_AUSSAGEN = List.of("Screenshots folgen spaeter",
            "Bilddateien und Screenshots folgen", "Keine Bilder", "Texterkennung folgt spaeter",
            "kann Bilder noch nicht lesen", "Jedes Bild ergibt", "jedes Bild ergibt");

    @Test
    void derAbschnittBilderUndScreenshots_nenntDieAussagenDieZahlenUndDenHervorgehobenenVergleich()
            throws IOException {
        String text = anleitung();
        String abschnitt = ErsteSchritteTest.abschnitt(text, "Bilder und Screenshots");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("Die Texterkennung macht Fehler",
                "Sie uebersieht Text und liest falsch",
                "Vergleichen Sie den Text vor der Weitergabe immer mit dem Bild", "nie ein Bild",
                "Textdatei (`.txt`)", "als PNG-Datei", "Zwischenablage", "keine Vorschau",
                "Ziehen und Ablegen geht nicht", "Keine Abbruchtaste", Texte.DATEI_OEFFNEN, Texte.SCANNEN,
                Texte.DATEI_SPEICHERN, Texte.FUER_KI_KOPIEREN, Texte.TEXTERKENNUNG_LAEUFT,
                Rueckfrage.TEXTERKENNUNG.text(), "Die Rueckfrage kommt vor dem Speichern und vor", "Strg+C", "G-125",
                "markieren Sie ihn von Hand", "mindestens 1 GiB Arbeitsspeicher",
                "Echte Bildschirmfotos wurden nicht gemessen", "Weitere Empfehlungen sind nicht gemessen")),
                "Aussagen des Abschnitts");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, BILD_ZAHLEN), "gemessene Zahlen");
        // deutlich hervorgehoben (Fettdruck): der Vergleich mit dem Bild
        assertTrue(text.contains("**Die Texterkennung macht Fehler. Sie " + (char) 0xFC + "bersieht Text und liest "
                + "falsch. Vergleichen Sie den Text vor der Weitergabe immer mit dem Bild.**"), "Fettdruck");
    }

    @Test
    void keineAlteAussageUeberBilder_unddasWegsatzVonM19NenntPng() throws IOException {
        String text = ErsteSchritteTest.ascii(anleitung());
        List<String> gefunden = new ArrayList<>();
        for (String alt : ALTE_BILD_AUSSAGEN) {
            if (text.contains(alt)) {
                gefunden.add(alt);
            }
        }
        assertEquals(List.of(), gefunden, "alte Aussagen");
        // der Wegsatz des Programms (M-19) und der der Anleitung sagen dasselbe: die Seite als PNG-Bild speichern
        String m19 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, 3));
        assertTrue(m19.contains("PNG-Bild"), "Wegsatz des Programms");
        String pdf = ErsteSchritteTest.abschnitt(anleitung(), "PDF-Dateien");
        assertTrue(ErsteSchritteTest.ascii(pdf).contains("Speichern Sie die Seite als PNG-Bild"), "PDF-Abschnitt");
        String abgelehnt = ErsteSchritteTest.abschnitt(anleitung(), "Was abgelehnt wird und was Sie dann tun");
        assertTrue(ErsteSchritteTest.ascii(abgelehnt).contains("speichern Sie die Seite als PNG-Bild"), "Weg zu M-19");
    }

    @Test
    void fehltDieTexterkennung_meldetDasProgrammDasBeiJedemLesbarenBild_nichtBeiJedemBild() throws IOException {
        String abgelehnt = ErsteSchritteTest.ascii(ErsteSchritteTest.abschnitt(anleitung(),
                "Was abgelehnt wird und was Sie dann tun"));
        assertTrue(abgelehnt.contains("meldet das Programm das bei jedem lesbaren Bild"), "N-100 Nr. 3");
        assertTrue(abgelehnt.contains("lehnt es schon vorher als kein gueltiges Dokument ab"),
                "ein nicht lesbares Bild");
    }

    // ------------------------------------------------------------------ jedes Beispiel (wie einsatzreife AK-41)

    @TempDir
    Path wurzel;

    /** Der Text einer Datei, nachdem die Fassade sie geladen, gescannt, ersetzt, gespeichert und neu geladen hat. */
    private String ausgabeText(Dateiformat format, String eingabe) throws Exception {
        byte[] bytes = switch (format) {
            case DOCX -> Minidokument.docx(eingabe);
            case XLSX -> Minidokument.xlsx(eingabe);
            default -> eingabe.getBytes(StandardCharsets.UTF_8);
        };
        Path quelle = Files.write(wurzel.resolve("q-" + format + "." + format.name().toLowerCase(Locale.ROOT)), bytes);
        GeladeneDatei d = Dateien.laden(Dateiquelle.aus(quelle.toString()));
        Function<String, List<Finding>> scanner = TextScanner.standard()::scan;
        List<Finding> funde = d.einheitenweise(scanner).apply(d.text());
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), scanner, Set.of());
        Path ziel = Files.write(wurzel.resolve("z-" + format + "." + format.name().toLowerCase(Locale.ROOT)),
                a.bytes());
        assertEquals(r.text(), Dateien.laden(Dateiquelle.aus(ziel.toString())).text(), "gespeichert gleich Bereich 3");
        return r.text();
    }

    @Test
    void jedesBeispielIstAnTextWordUndExcelBelegt() throws Exception {
        List<ErsteSchritteBeispielTest.Beispiel> beispiele = ErsteSchritteBeispielTest.beispiele(anleitung());
        assertTrue(beispiele.size() >= 3, "Zahl der Beispiele: " + beispiele.size());
        assertEquals(List.of(), ErsteSchritteBeispielTest.abweichungen(beispiele), "Beispiele, die nicht stimmen");
        for (ErsteSchritteBeispielTest.Beispiel b : beispiele) {
            for (Dateiformat format : List.of(Dateiformat.TXT, Dateiformat.DOCX, Dateiformat.XLSX)) {
                assertEquals(b.erwartet(), ausgabeText(format, b.eingabe()), "Zeile " + b.zeile() + ", " + format);
            }
        }
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_einErfundenesZitatEineFehlendeMeldungUndEinPunktOhneWegSchlagenAn() throws Exception {
        List<String> texte = programmTexte();
        String o = String.valueOf((char) 0x201E);
        String s = String.valueOf((char) 0x201C);
        assertEquals(List.of("Das gibt es nicht im Programm"), unbekannteZitate("x " + o
                + "Das gibt es nicht im Programm" + s + " y", texte));
        assertEquals(List.of(), unbekannteZitate("x " + o + Texte.DATEI_OEFFNEN + s + " y " + o + "Tel." + s, texte));
        assertTrue(imProgramm("Die Datei ist zu gro" + (char) 0xDF, texte), "fester Anfang einer Meldung");
        assertFalse(imProgramm("Die Datei", texte), "zu kurz fuer einen Anfang");

        assertFalse(nichtZitierteMeldungen("- " + o + "Dieses Format wird nicht unterst" + (char) 0xFC + "tzt." + s
                + " Weg.\n").isEmpty(), "die uebrigen Meldungen fehlen");
        assertTrue(nichtZitierteMeldungen("").contains("FORMAT/"), "ohne Zitate fehlt jede Meldung");
        assertTrue(nichtZitierteMeldungen("").contains("NICHT_GEPRUEFT/BILDER/"), "auch jede Teilart");
        assertEquals(1, punkteOhneWeg("- " + o + "Dieses Format." + s + "\n").size(), "ohne Weg");
        assertEquals(1, punkteOhneWeg("- Ohne Zitat und ohne alles Weitere hier.\n").size(), "ohne Zitat");
        assertEquals(List.of(), punkteOhneWeg("- " + o + "Dieses Format." + s + " Waehlen Sie eine andere Datei.\n"));
        // 26 Gruende zu je vier Zahlen; M-13 mit acht Teilarten zu je vier Zahlen
        assertEquals(26 * 4 + teilarten().size() * 4, meldungen().size(), "Zahl der Meldungen");
    }
}
