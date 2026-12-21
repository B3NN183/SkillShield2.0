package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateiformat;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Wortlaut der Hinweistexte nach bedienung-aufraeumen T-1 (AK-1 bis AK-9; Pruefregeln aus Plan Abschnitt 6): Die
 * Dauerhinweise der Bereiche 2 bis 4 sind je ein kurzer Satz und behalten ihre Schutzaussagen (nicht vollstaendig,
 * pruefen; Namen, Telefon; nur solange geoeffnet, nicht gespeichert). Je Formatgruppe gibt es einen Dateihinweis mit
 * seinen Pflichtaussagen und ohne die Aussagen der anderen Gruppen. Umlaute stehen als Unicode-Escape im Quelltext,
 * damit er ASCII bleibt.
 */
class TexteHinweisTest {

    /** Ein Satz endet mit ".", "!" oder "?" und Leerzeichen oder Textende; Semikolon und Doppelpunkt trennen nicht. */
    private static List<String> saetze(String text) {
        List<String> liste = new ArrayList<>();
        for (String s : text.split("(?<=[.!?])(\\s+|$)")) {
            if (!s.isBlank()) {
                liste.add(s);
            }
        }
        return liste;
    }

    private static void hoechstens140ZeichenJeSatz(String text) {
        for (String satz : saetze(text)) {
            assertTrue(satz.length() <= 140, "Satz mit " + satz.length() + " Zeichen: " + satz);
        }
    }

    private static boolean enthaeltAlle(String text, String... stichworte) {
        String klein = text.toLowerCase(Locale.GERMAN);
        for (String s : stichworte) {
            if (!klein.contains(s.toLowerCase(Locale.GERMAN))) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ Dauerhinweise der Bereiche 2 bis 4

    @Test
    void dauerhinweiseDerBereiche2Bis4_sindGenauEinSatzMitHoechstens140Zeichen() {
        for (String hinweis : List.of(Texte.HINWEIS_ERKENNUNG, Texte.HINWEIS_VOR_KOPIEREN, Texte.HINWEIS_ZUORDNUNG)) {
            assertEquals(1, saetze(hinweis).size(), hinweis);
            hoechstens140ZeichenJeSatz(hinweis);
        }
    }

    @Test
    void dauerhinweise_behaltenDieSchutzaussagen() {
        assertTrue(enthaeltAlle(Texte.HINWEIS_ERKENNUNG, "nicht vollständig", "prüfen"));
        assertTrue(enthaeltAlle(Texte.HINWEIS_VOR_KOPIEREN, "prüfen", "Namen", "Telefon"));
        assertTrue(enthaeltAlle(Texte.HINWEIS_ZUORDNUNG, "geöffnet", "nicht gespeichert"));
    }

    @Test
    void dauerhinweise_tragenKeineBeispielwoerterMehr_dieSindInDerAnleitung() {
        assertFalse(Texte.HINWEIS_VOR_KOPIEREN.contains("Melder:"));
        assertFalse(Texte.HINWEIS_VOR_KOPIEREN.contains("+49/0049"));
        assertFalse(Texte.HINWEIS_ERKENNUNG.contains("Adressen noch nicht"));
        assertFalse(Texte.HINWEIS_ZUORDNUNG.contains("kein neuer Scan"));
    }

    // ------------------------------------------------------------------ Dateihinweise je Formatgruppe

    @Test
    void dateihinweise_habenHoechstensDreiSaetzeMitJeHoechstens140Zeichen() {
        for (String hinweis : List.of(Texte.HINWEIS_DATEI_TEXT, Texte.HINWEIS_DATEI_PDF, Texte.HINWEIS_DATEI_BILD)) {
            assertTrue(saetze(hinweis).size() <= 3, hinweis);
            hoechstens140ZeichenJeSatz(hinweis);
        }
    }

    @Test
    void dateihinweisTextUndOffice_nenntSeineGrenzen_aberWederPdfNochTexterkennung() {
        String h = Texte.HINWEIS_DATEI_TEXT;
        assertTrue(enthaeltAlle(h, "nur als Text", "Eigenschaften", "Autor", "entfernt", "Word- und Excel-Dateien",
                "Bilder", "Kommentare", "Änderungen", "Formeln", "Ablehnung", "Zahlen in Excel-Zellen",
                "Dateinamen", "nicht geprüft"), h);
        assertFalse(h.contains("PDF"));
        assertFalse(h.contains("Texterkennung"));
    }

    @Test
    void dateihinweisPdf_nenntSeineGrenzen_aberNichtDieDerAnderen() {
        String h = Texte.HINWEIS_DATEI_PDF;
        assertTrue(enthaeltAlle(h, "PDF", "nur als Text gelesen", "als Textdatei gespeichert", "Gescannte Seiten",
                "Text in Bildern", "Dateinamen", "nicht geprüft"), h);
        for (String verboten : List.of("Excel", "Formeln", "Kommentare", "Texterkennung")) {
            assertFalse(h.contains(verboten), verboten);
        }
    }

    @Test
    void dateihinweisBild_nenntSeineGrenzen_aberNichtDieDerAnderen() {
        String h = Texte.HINWEIS_DATEI_BILD;
        assertTrue(enthaeltAlle(h, "Texterkennung", "als Textdatei gespeichert", "Grafiken und Metadaten",
                "nicht übernommen", "auslassen oder falsch lesen", "Vergleichen Sie den Text", "mit dem Bild",
                "Dateinamen", "nicht geprüft"), h);
        for (String verboten : List.of("Excel", "Formeln", "Kommentare", "Ablehnung")) {
            assertFalse(h.contains(verboten), verboten);
        }
    }

    @Test
    void dateihinweis_liefertFuerJedesFormatDenPassendenText() {
        for (Dateiformat format : Dateiformat.values()) {
            String soll = switch (format) {
                case TXT, MD, LOG, CSV, DOCX, XLSX -> Texte.HINWEIS_DATEI_TEXT;
                case PDF -> Texte.HINWEIS_DATEI_PDF;
                case PNG, JPEG -> Texte.HINWEIS_DATEI_BILD;
            };
            assertEquals(soll, Texte.dateihinweis(format), format.name());
        }
    }

    // ------------------------------------------------------------------ AK-9 ueber alle Konstanten

    @Test
    void ak9_keinTextNenntDieAblehnungOhneWordUndExcelImSelbenSatz_keinDateihinweisMischtBildUndAblehnung()
            throws IllegalAccessException {
        int geprueft = 0;
        for (Field feld : Texte.class.getDeclaredFields()) {
            if (Modifier.isStatic(feld.getModifiers()) && feld.getType() == String.class) {
                feld.setAccessible(true);
                String text = (String) feld.get(null);
                geprueft++;
                for (String satz : saetze(text)) {
                    if (satz.contains("Bilder, Kommentare, Änderungen und Formeln führen zur Ablehnung")) {
                        assertTrue(satz.contains("Word- und Excel-Dateien"), feld.getName());
                    }
                }
            }
        }
        assertTrue(geprueft > 100, "alle String-Konstanten wurden gelesen");
        for (String hinweis : List.of(Texte.HINWEIS_DATEI_PDF, Texte.HINWEIS_DATEI_BILD)) {
            assertFalse(hinweis.contains("Ablehnung"));
        }
        assertFalse(Texte.HINWEIS_DATEI_BILD.contains("PNG") && Texte.HINWEIS_DATEI_BILD.contains("Ablehnung"));
    }

    // ------------------------------------------------------------------ unveraendert

    @Test
    void leerNachScan_nenntDieEinschraenkungFuerNamen_nichtMehrDenAlten() {
        // P-11 (Freigabepunkt 4): kein ausgelieferter Text sagt, dass Namen ohne Einschraenkung nicht erkannt werden
        assertEquals("Keine Fundstelle erkannt. Das heißt nicht, dass der Text keine "
                + "personenbezogenen Daten enthält: Namen werden nur nach Anrede oder Stichwort erkannt, "
                + "Adressen noch nicht. Bitte prüfen Sie den Text und markieren Sie fehlende Stellen von "
                + "Hand.", Texte.LEER_NACH_SCAN);
        assertFalse(Texte.LEER_NACH_SCAN.contains("Namen und Adressen werden noch nicht erkannt"));
    }

    @Test
    void nameDesHinweises_bleibtUnveraendert() {
        assertEquals("Hinweis vor dem Kopieren", Texte.NAME_HINWEIS_VOR_KOPIEREN);
    }
}
