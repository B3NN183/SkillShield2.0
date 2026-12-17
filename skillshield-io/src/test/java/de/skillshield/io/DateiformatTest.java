package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Endungsliste und Quelle (datei-import-stufe1 T-2; AK-1, D-17): Das Format kommt nur aus dem Namen, ohne jeden
 * Dateizugriff. Alle Namen sind erfunden; die Quellen dieser Tests zeigen auf Dateien, die es nicht gibt.
 */
class DateiformatTest {

    // Erweitert durch datei-import-pdf T-5 (Kap. 11 Nr. 2): a.pdf ist ein angenommenes Format, nicht mehr abgelehnt
    // Erweitert durch datei-import-screenshots T-10 (Kap. 11 Nr. 2): a.png und a.jpg sind angenommen, abgelehnt sind
    // a.gif, a.bmp, a.tif, a.webp, a.jpe und a.jfif
    private static final List<String> ABGELEHNT = List.of("a.gif", "a.bmp", "a.tif", "a.webp", "a.jpe", "a.jfif",
            "a.doc", "a.xls", "a.docm", "a.xlsm", "a.dotx", "a.dotm", "a.xltx", "a.rtf", "a.odt", "a.html", "a.json",
            "a.xml", "a.zip", "a.exe", "a.lnk", "a.docx.exe", "datei", "a.txt.", "a.", ".", "", "a.tx", "a.txtx",
            "a.t xt", "a.txt ");

    @Test
    void dieSechsEndungenWerdenInJederSchreibweiseAngenommen() {
        for (Dateiformat f : Dateiformat.values()) {
            String klein = "datei." + f.endung();
            assertEquals(Optional.of(f), Dateiformat.ausDateiname(klein), klein);
            assertEquals(Optional.of(f), Dateiformat.ausDateiname("DATEI." + f.endung().toUpperCase()), f.name());
            assertEquals(Optional.of(f), Dateiformat.ausDateiname("a.b." + mischschreibung(f.endung())), f.name());
        }
        // Erweitert durch datei-import-pdf T-5: sechs Formate der Stufe 1 und PDF; die Stufe-1-Formate bleiben gleich
        // Erweitert durch datei-import-screenshots T-10 (N-4): dazu PNG und JPEG, neun Formate
        assertEquals(9, Dateiformat.values().length);
        assertEquals(Optional.of(Dateiformat.PDF), Dateiformat.ausDateiname("a.pdf"));
        assertEquals(Dateiformat.TXT, Dateiformat.PDF.ausgabe(), "eine PDF-Datei wird als Textdatei ausgegeben");
        assertFalse(Dateiformat.PDF.istText() || Dateiformat.PDF.istOffice());
        for (Dateiformat f : List.of(Dateiformat.TXT, Dateiformat.MD, Dateiformat.LOG, Dateiformat.CSV,
                Dateiformat.DOCX, Dateiformat.XLSX)) {
            assertEquals(f, f.ausgabe(), "Stufe 1: die Ausgabe hat das Format der Quelle");
            assertEquals(f == Dateiformat.DOCX || f == Dateiformat.XLSX, f.istOffice(), f.name());
        }
    }

    private static String mischschreibung(String endung) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < endung.length(); i++) {
            b.append(i % 2 == 0 ? Character.toUpperCase(endung.charAt(i)) : endung.charAt(i));
        }
        return b.toString();
    }

    @Test
    void alleGenanntenAndereEndungenUndDieSonderformenSindAbgelehnt() {
        for (String name : ABGELEHNT) {
            assertEquals(Optional.empty(), Dateiformat.ausDateiname(name), "Fall " + ABGELEHNT.indexOf(name));
        }
        assertEquals(Optional.empty(), Dateiformat.ausDateiname(null));
    }

    @Test
    void esZaehltNurDerLetzteNameImPfad() {
        assertEquals(Optional.empty(), Dateiformat.ausDateiname("ordner.txt/datei"));
        assertEquals(Optional.empty(), Dateiformat.ausDateiname("ordner.txt\\datei"));
        assertEquals(Optional.of(Dateiformat.CSV), Dateiformat.ausDateiname("ordner.pdf/datei.CSV"));
        assertEquals(Optional.of(Dateiformat.LOG), Dateiformat.ausDateiname("C:\\ordner.exe\\datei.log"));
    }

    @Test
    void einFremdzeichenWirdNieZurEndung() {
        // das lange s (U+017F) wird beim Gross-Kleinvergleich des JDK zu "s"; hier zaehlt nur ASCII
        assertEquals(Optional.empty(), Dateiformat.ausDateiname("a.c\u017Fv"));
        // das Kelvin-Zeichen (U+212A) wird zu "k"; keine Endung der Liste enthaelt ein k, ASCII bleibt ASCII
        assertEquals(Optional.empty(), Dateiformat.ausDateiname("a.\u212Aog"));
        assertEquals(Optional.empty(), Dateiformat.ausDateiname("a.txt\u0000"));
    }

    @Test
    void textFormateUndOfficeFormateSindUnterschieden() {
        for (Dateiformat f : List.of(Dateiformat.TXT, Dateiformat.MD, Dateiformat.LOG, Dateiformat.CSV)) {
            assertTrue(f.istText(), f.name());
        }
        assertFalse(Dateiformat.DOCX.istText());
        assertFalse(Dateiformat.XLSX.istText());
        assertEquals("docx", Dateiformat.DOCX.endung());
        assertEquals("md", Dateiformat.MD.endung());
    }

    // ------------------------------------------------------------------ Dateiquelle: nur der Name, kein Zugriff

    @Test
    void dieQuelleBrauchtKeineDateiUndZeigtNurDenNamen() throws DateiAbgelehnt {
        Dateiquelle q = Dateiquelle.aus("Z:\\gibt-es-nicht\\lecktest-ordner\\Bericht.TXT");
        assertEquals(Dateiformat.TXT, q.format());
        assertEquals("Bericht.TXT", q.anzeigename());
        assertEquals(Dateiformat.MD, Dateiquelle.aus("/gibt/es/nicht/notiz.md").format());
        assertEquals("notiz.md", Dateiquelle.aus("/gibt/es/nicht/notiz.md").anzeigename());
        assertEquals(Dateiformat.DOCX, Dateiquelle.aus("nur-name.docx").format());
    }

    @Test
    void dieEndungWirdVorDemNamenGeprueft_ohneDateizugriff() {
        // M-1 und nicht M-2: Die Datei besteht nicht, wuerde aber erst beim Laden geprueft
        // Erweitert durch datei-import-pdf T-5: die Beispiele mit .pdf behalten ihre Erwartung mit einer abgelehnten
        // Endung (.png): Z:\\gibt-es-nicht\\a.png und a:b.png
        // Erweitert durch datei-import-screenshots T-10 (Kap. 11 Nr. 2): .png ist jetzt angenommen, die Beispiele
        // behalten ihre Erwartung mit einer abgelehnten Endung (.gif)
        for (String pfad : List.of("Z:\\gibt-es-nicht\\a.gif", "/gibt/es/nicht/a.exe", "a.docx.exe", "datei",
                "ordner/a.txt.", "a:b.gif")) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateiquelle.aus(pfad), pfad.length() + "");
            assertEquals(Ablehnung.FORMAT, e.grund(), "Laenge " + pfad.length());
        }
    }

    @Test
    void einLeererOderUnzulaessigerNameIstM2() {
        for (String pfad : new String[] {null, "", "   ", "ordner/a:b.txt", "a?.txt", "a*.txt", "x/CON.txt",
            "x/nul.csv", "x/COM1.log", "ordner/lpt9.md", "a\u0001.txt", "a|b.txt", "a\"b.txt", "a<b>.txt"}) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateiquelle.aus(pfad));
            assertEquals(Ablehnung.NICHT_LESBAR, e.grund(), "Fall " + (pfad == null ? -1 : pfad.length()));
        }
        // ohne passende Endung bleibt es M-1, auch bei einem unzulaessigen Namen
        DateiAbgelehnt ohneEndung = assertThrows(DateiAbgelehnt.class, () -> Dateiquelle.aus(".txt ."));
        assertEquals(Ablehnung.FORMAT, ohneEndung.grund());
    }

    @Test
    void toStringDerQuelleNenntWederPfadNochName() throws DateiAbgelehnt {
        Dateiquelle q = Dateiquelle.aus("Z:\\lecktest-ordner\\lecktest-name.txt");
        String text = q.toString();
        assertFalse(text.contains("lecktest"), "toString nennt Pfad oder Namen");
        assertTrue(text.contains("TXT"));
    }
}
