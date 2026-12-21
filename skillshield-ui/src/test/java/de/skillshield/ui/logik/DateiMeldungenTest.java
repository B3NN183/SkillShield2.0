package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateien;
import de.skillshield.io.Teilart;
import de.skillshield.io.pdf.PdfBaukasten;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-stufe1 T-3 (AK-68, D-13, D-27): Es gibt genau die Meldungen M-1 bis M-18; jede entsteht nur aus dem
 * Aufzählungswert (mit Teilart und Zahl), trägt ihr Stichwort aus der Anforderung und nie einen Namen, Pfad,
 * Ausnahmetext oder Inhalt. Die sechs Gründe, die für Textdateien auslösbar sind (M-1 bis M-6), laufen außerdem durch
 * die {@link Sitzung} mit Marken in Dateiname und Ordnername; M-16 und M-17 über das Speichern. Die übrigen Gründe der
 * Office-Formate (M-7 bis M-15, M-18 bei Office) lösen erst T-4 bis T-6 aus; hier ist ihr Text belegt.
 */
class DateiMeldungenTest {

    private static final String MARKE = "meldungsmarke-k4z";
    private static final String MAIL = "carla.beispiel@example.org";

    /** Das Stichwort je Meldung (Anforderung D-13); jede Meldung muss es tragen. */
    private static final Map<Ablehnung, String> STICHWORT = new EnumMap<>(Ablehnung.class);

    static {
        STICHWORT.put(Ablehnung.FORMAT, "Format");
        STICHWORT.put(Ablehnung.NICHT_LESBAR, "nicht gelesen");
        STICHWORT.put(Ablehnung.KEIN_TEXT, "kein Text");
        STICHWORT.put(Ablehnung.ZU_GROSS, "zu groß");
        STICHWORT.put(Ablehnung.ZU_LANG, "zu lang");
        STICHWORT.put(Ablehnung.ZEICHENSATZ, "Zeichensatz");
        STICHWORT.put(Ablehnung.UNGUELTIG, "gültig");
        STICHWORT.put(Ablehnung.GESCHUETZT, "Passwort");
        STICHWORT.put(Ablehnung.MAKROS, "Makros");
        STICHWORT.put(Ablehnung.ARCHIVGRENZEN, "zu groß oder zu viele Teile");
        STICHWORT.put(Ablehnung.ARCHIVAUFBAU, "Aufbau");
        STICHWORT.put(Ablehnung.XML, "XML");
        STICHWORT.put(Ablehnung.NICHT_GEPRUEFT, "nicht geprüft");
        STICHWORT.put(Ablehnung.RESTFUND, "Stelle");
        STICHWORT.put(Ablehnung.NICHT_ERSETZBAR, "nicht ersetzbar");
        STICHWORT.put(Ablehnung.ZIEL, "Ziel");
        STICHWORT.put(Ablehnung.NICHT_GESPEICHERT, "nicht gespeichert");
        STICHWORT.put(Ablehnung.NICHT_DARSTELLBAR, "nicht darstellbar");
        // Erweitert durch datei-import-pdf T-4 (Kap. 11 Nr. 7): M-19 bis M-22 mit den Stichworten der Anforderung
        STICHWORT.put(Ablehnung.SEITEN_OHNE_TEXT, "ohne Text");
        STICHWORT.put(Ablehnung.TEXT_UNLESBAR, "nicht lesbar");
        STICHWORT.put(Ablehnung.ZU_AUFWENDIG, "zu aufwendig");
        STICHWORT.put(Ablehnung.PDF_NICHT_ZURUECK, "Textdatei");
        // Erweitert durch datei-import-screenshots T-6 (Kap. 11 Nr. 7): M-23 bis M-27 mit Stichworten der Anforderung
        STICHWORT.put(Ablehnung.BILDMASSE, "Maße");
        STICHWORT.put(Ablehnung.TEXTERKENNUNG_FEHLT, "nicht verfügbar");
        STICHWORT.put(Ablehnung.SPRACHMODELL_FEHLT, "Sprachmodell");
        STICHWORT.put(Ablehnung.NICHT_SICHER_LESBAR, "nicht sicher");
        STICHWORT.put(Ablehnung.TEXTERKENNUNG_FEHLER, "fehlgeschlagen");
    }

    @TempDir
    Path ordner;

    // Erweitert durch datei-import-pdf T-4: M-1 bis M-18 der Stufe 1 bleiben, M-19 bis M-22 kommen dazu (22 Werte).
    // Erweitert durch datei-import-screenshots T-6 (Kap. 11 Nr. 7, N-4): M-23 bis M-27 kommen dazu (27 Werte)
    @Test
    void esGibtGenauSiebenundzwanzigMeldungenUndJedeHatEinStichwort() {
        assertEquals(27, Ablehnung.values().length);
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, Ablehnung.values()[17], "M-18 bleibt an seiner Stelle");
        assertEquals(Ablehnung.SEITEN_OHNE_TEXT, Ablehnung.values()[18]);
        assertEquals(Ablehnung.PDF_NICHT_ZURUECK, Ablehnung.values()[21]);
        assertEquals(Ablehnung.BILDMASSE, Ablehnung.values()[22]);
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, Ablehnung.values()[26]);
        assertEquals(Ablehnung.values().length, STICHWORT.size());
        for (Ablehnung grund : Ablehnung.values()) {
            String text = Texte.ablehnung(new DateiAbgelehnt(grund));
            assertTrue(text.contains(STICHWORT.get(grund)), grund + ": " + text);
            assertFalse(text.isBlank());
        }
    }

    @Test
    void dieMeldungenSindVerschiedenUndEndenMitPunkt() {
        List<String> texte = new ArrayList<>();
        for (Ablehnung grund : Ablehnung.values()) {
            String text = Texte.ablehnung(new DateiAbgelehnt(grund));
            assertFalse(texte.contains(text), "doppelte Meldung: " + grund);
            assertTrue(text.endsWith(".") || text.endsWith(")"), grund + ": " + text);
            texte.add(text);
        }
    }

    @Test
    void m1NenntDieErlaubtenEndungenUndM4DieGrenzenInMib() {
        String m1 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.FORMAT));
        // Erweitert durch datei-import-pdf T-6 (Kap. 11 Nr. 7): M-1 nennt auch .pdf
        // Erweitert durch datei-import-screenshots T-10 (AK-1): und .png, .jpg, .jpeg
        for (String endung : List.of(".txt", ".md", ".log", ".csv", ".docx", ".xlsx", ".pdf", ".png", ".jpg",
                ".jpeg")) {
            assertTrue(m1.contains(endung), endung);
        }
        String m4 = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.ZU_GROSS));
        assertTrue(m4.contains("4 MiB") && m4.contains("10 MiB"), m4);
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.ZU_LANG)).contains("1.000.000"));
    }

    @Test
    void m13NenntDieTeilartOhneTeilnamen() {
        Map<Teilart, String> erwartet = new EnumMap<>(Teilart.class);
        erwartet.put(Teilart.BILDER, "Bilder");
        erwartet.put(Teilart.KOMMENTARE, "Kommentare");
        erwartet.put(Teilart.AENDERUNGEN, "Änderungen");
        erwartet.put(Teilart.FORMELN, "Formeln");
        erwartet.put(Teilart.OBJEKTE, "Diagramme oder Objekte");
        erwartet.put(Teilart.EXTERNE_VERWEISE, "externe Verweise");
        erwartet.put(Teilart.SONSTIGES, "sonstiges");
        erwartet.put(Teilart.FORMULARE_XFA, "Formulare (XFA)"); // Erweitert durch datei-import-pdf T-4 (N-14)
        assertEquals(Teilart.values().length, erwartet.size());
        for (Map.Entry<Teilart, String> e : erwartet.entrySet()) {
            String text = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, e.getKey()));
            assertTrue(text.contains(e.getValue()) && text.contains("nicht geprüft"), text);
        }
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT)).contains("sonstiges"));
    }

    // Erweitert durch datei-import-stufe1 T-6: M-13 "Formeln" nennt die Zahl und den Weg (AK-44)
    @Test
    void m13FormelnNenntDieZahlUndDenWeg() {
        String eine = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.FORMELN, 1));
        String mehrere = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.FORMELN, 12));
        String ohne = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.FORMELN));

        assertTrue(eine.contains("Formeln (1 Stelle)"), eine);
        assertTrue(mehrere.contains("Formeln (12 Stellen)"), mehrere);
        assertTrue(ohne.contains("Formeln.") && !ohne.contains("("), ohne);
        for (String text : List.of(eine, mehrere, ohne)) {
            assertTrue(text.contains("Als Werte einfügen") && text.contains("nicht geprüft"), text);
        }
        assertFalse(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.BILDER, 5)).contains("(5"),
                "die Zahl steht nur bei Formeln");
    }

    // Erweitert durch datei-import-pdf T-4: M-19 bis M-22 aus dem Aufzaehlungswert, mit Zahl der Seiten, ohne Inhalt
    // Erweitert durch datei-import-screenshots T-6 (D-26, AK-9, AK-41, AK-60): M-23 bis M-27 aus dem Aufzaehlungswert,
    // mit den Zahlen, ohne Marke, Pfad oder Ausnahmetext; M-24 und M-25 ursachenneutral (N-17 Nr. 5)
    @Test
    void m23BisM27NennenIhreStichworteGrenzenUndZahlen_ohneMarkePfadOderAusnahmetext() {
        String masse = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.BILDMASSE));
        assertTrue(masse.contains("Maße") && masse.contains("Pixel"), masse);
        for (String grenze : List.of("20", "10.000", "25.000.000")) {
            assertTrue(masse.contains(grenze), "M-23 nennt die Grenze " + grenze + ": " + masse);
        }
        assertTrue(masse.contains("nichts geladen"), masse);

        String fehlt = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLT));
        assertTrue(fehlt.contains("Texterkennung") && fehlt.contains("nicht verfügbar"), fehlt);
        String modell = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, 1));
        for (String neutral : List.of(fehlt, modell)) {
            assertTrue(neutral.contains("nicht vollständig oder nicht geschützt eingerichtet")
                    && neutral.contains("IT"), "ursachenneutral, mit dem Weg: " + neutral);
            assertFalse(neutral.contains("nicht vorhanden") || neutral.contains("beschädigt")
                    || neutral.contains("Schreibrecht") || neutral.contains("manipuliert"), neutral);
        }

        String fehler = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER));
        assertTrue(fehler.contains("Texterkennung") && fehler.contains("fehlgeschlagen") && fehler.contains("IT"),
                fehler);
        for (Ablehnung grund : List.of(Ablehnung.BILDMASSE, Ablehnung.TEXTERKENNUNG_FEHLT,
                Ablehnung.SPRACHMODELL_FEHLT, Ablehnung.NICHT_SICHER_LESBAR, Ablehnung.TEXTERKENNUNG_FEHLER)) {
            for (int zahl : new int[] {0, 1, 2, 3, 7}) {
                String text = Texte.ablehnung(new DateiAbgelehnt(grund, zahl, 12));
                assertFalse(text.contains(MARKE) || text.contains(MAIL) || text.contains(ordner.toString()), text);
                assertFalse(text.contains("Exception") || text.contains("DateiAbgelehnt")
                        || text.contains("Tesseract") || text.contains("tessdata") || text.contains("\\"), text);
                assertTrue(text.endsWith("."), text);
            }
        }
    }

    // Erweitert durch datei-import-screenshots T-11 (N-113 Nr. 5): die Zahlen kommen aus io, der Text bleibt gleich
    @Test
    void m23BildetDieZahlenAusDenKonstantenVonIo_derTextBleibtZeichengleich() {
        assertEquals(20, Dateien.BILD_MIN_KANTE);
        assertEquals(10_000, Dateien.BILD_MAX_KANTE);
        assertEquals(25_000_000L, Dateien.BILD_MAX_PIXEL);
        assertEquals("Die Maße des Bildes sind nicht zulässig: Breite und Höhe müssen je zwischen 20 und 10.000 "
                + "Pixeln liegen, das ganze Bild darf höchstens 25.000.000 Pixel haben. Bitte nur den nötigen "
                + "Ausschnitt aufnehmen oder das Bild verkleinern. Es wurde nichts geladen.",
                Texte.ablehnung(new DateiAbgelehnt(Ablehnung.BILDMASSE)));
    }

    @Test
    void dieNeuenFestenTexteDerBildOberflaecheHabenDenWortlautDesPlans() {
        assertEquals("Texterkennung läuft …", Texte.TEXTERKENNUNG_LAEUFT);
        assertEquals("Der Text stammt aus einer Texterkennung. Sie kann Text auslassen oder falsch lesen. "
                + "Haben Sie das Ergebnis mit dem Bild verglichen? Fortfahren?", Rueckfrage.TEXTERKENNUNG.text());
        // Umgestellt durch bedienung-aufraeumen T-1 (AK-4 bis AK-7): ein Hinweis je Formatgruppe; die Aussagen zum
        // Bild und zum PDF bleiben, sie stehen jetzt nur im passenden Hinweis.
        assertTrue(Texte.HINWEIS_DATEI_BILD.contains("per Texterkennung gelesen und als Textdatei gespeichert"),
                Texte.HINWEIS_DATEI_BILD);
        assertTrue(Texte.HINWEIS_DATEI_BILD.contains("Die Texterkennung kann Text auslassen oder falsch lesen"));
        assertTrue(Texte.HINWEIS_DATEI_BILD.contains("Vergleichen Sie den Text vor der Weitergabe mit dem Bild"));
        assertTrue(Texte.HINWEIS_DATEI_BILD.contains("Grafiken und Metadaten werden nicht übernommen"));
        assertTrue(Texte.HINWEIS_DATEI_PDF.contains("nur als Text gelesen und als Textdatei gespeichert"));
        assertTrue(Texte.HINWEIS_DATEI_PDF.contains("Text in Bildern"), "der Satz zu PDF bleibt");
        assertTrue(Texte.HINWEIS_DATEI_TEXT.contains("In Word- und Excel-Dateien führen Bilder, Kommentare, "
                + "Änderungen und Formeln zur Ablehnung."), "die Ablehnung bleibt, jetzt nur für Word und Excel");
    }

    @Test
    void m25NenntDasSprachmodellMitSeinemFestenNamen_deuEngOderBeide() {
        String deu = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, 1));
        String eng = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, 2));
        String beide = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, 3));
        String unbekannt = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT));
        assertTrue(deu.startsWith("Das Sprachmodell deu ist") && !deu.contains("eng"), deu);
        assertTrue(eng.startsWith("Das Sprachmodell eng ist") && !eng.contains("deu"), eng);
        assertTrue(beide.startsWith("Die Sprachmodelle deu und eng sind"), beide);
        assertTrue(unbekannt.startsWith("Ein Sprachmodell (deu oder eng) ist"), unbekannt);
        assertEquals(unbekannt, Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, 9)));
        assertEquals(4, java.util.Set.of(deu, eng, beide, unbekannt).size(), "vier verschiedene Texte");
    }

    @Test
    void m26NenntUnsichereUndAlleWoerterUndDenAnteil_ohneZahlenDerFesteSatz() {
        String sechsVonZehn = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, 6, 10));
        assertTrue(sechsVonZehn.contains("nicht sicher") && sechsVonZehn.contains("6 von 10")
                && sechsVonZehn.contains("(60 %)"), sechsVonZehn);
        String einundfuenfzig = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, 51, 100));
        assertTrue(einundfuenfzig.contains("51 von 100") && einundfuenfzig.contains("(51 %)"), einundfuenfzig);
        String alle = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, 9, 9));
        assertTrue(alle.contains("9 von 9") && alle.contains("(100 %)"), alle);
        String gerundet = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, 2, 3));
        assertTrue(gerundet.contains("2 von 3") && gerundet.contains("(67 %)"), gerundet);
        for (String weg : List.of("größer", "Textbereich", "PNG")) {
            assertTrue(sechsVonZehn.contains(weg), "M-26 nennt den Weg " + weg + ": " + sechsVonZehn);
        }
        String ohne = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR));
        String unsinn = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, 11, 10));
        assertEquals(ohne, unsinn, "mehr unsichere als alle Woerter: kein Anteil");
        assertTrue(ohne.contains("nicht sicher") && ohne.contains("Hälfte") && !ohne.matches(".*\\d.*"), ohne);
        assertEquals(ohne, Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, 5, 0)));
    }

    @Test
    void m19BisM22NennenIhreStichworteUndDieZahlDerSeiten() {
        String eine = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, 1));
        String drei = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, 3));
        assertTrue(eine.startsWith("1 Seite ohne Text") && eine.contains("gescannt"), eine);
        assertTrue(drei.startsWith("3 Seiten ohne Text") && drei.contains("gescannt"), drei);
        // Geändert durch datei-import-screenshots T-11 (N-113 Nr. 4, Kap. 11 Nr. 7): der Wegsatz nennt jetzt PNG
        assertTrue(eine.contains("nichts geladen") && drei.contains("PNG"), drei);
        assertTrue(drei.contains("Bitte die Seite als PNG-Bild speichern und diese Datei öffnen."), drei);
        assertFalse(drei.contains("folgt später"), "der alte Wegsatz ist weg");
        String unlesbar = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.TEXT_UNLESBAR, 2));
        assertTrue(unlesbar.contains("2 Seiten") && unlesbar.contains("nicht lesbar"), unlesbar);
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.TEXT_UNLESBAR, 1)).contains("1 Seite ist"));
        assertFalse(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.TEXT_UNLESBAR)).contains("0"));
        assertFalse(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT)).contains("0"));
        String aufwendig = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG));
        assertTrue(aufwendig.contains("zu aufwendig") && aufwendig.contains("Zeit oder Speicher"), aufwendig);
        String zurueck = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.PDF_NICHT_ZURUECK));
        assertTrue(zurueck.contains("Textdatei") && zurueck.contains("zurück") && zurueck.contains("PDF"), zurueck);
        // Geändert durch datei-import-screenshots T-11 (N-113 Nr. 3): ein Text für PDF und Bild
        assertEquals("Eine PDF-Datei oder ein Bild kann nicht zurückübersetzt werden. Bitte die pseudonymisierte "
                + "Textdatei (.txt) wählen.", zurueck);
        assertEquals(zurueck, Texte.ablehnung(new DateiAbgelehnt(Ablehnung.PDF_NICHT_ZURUECK), Dateiformat.PNG));
        assertEquals(zurueck, Texte.ablehnung(new DateiAbgelehnt(Ablehnung.PDF_NICHT_ZURUECK), Dateiformat.PDF));
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GEPRUEFT, Teilart.FORMULARE_XFA))
                .contains("Formulare (XFA)"));
    }

    @Test
    void m14UndM15NennenDieZahl() {
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.RESTFUND, 1)).startsWith("1 Stelle"));
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.RESTFUND, 7)).startsWith("7 Stellen"));
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_ERSETZBAR, 1)).startsWith("1 Fund ist"));
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_ERSETZBAR, 3)).startsWith("3 Funde sind"));
    }

    @Test
    void keineMeldungTraegtMarkenPfadeOderAusnahmetext() {
        for (Ablehnung grund : Ablehnung.values()) {
            for (Teilart teilart : Teilart.values()) {
                DateiAbgelehnt abgelehnt = new DateiAbgelehnt(grund, teilart, 5);
                String text = Texte.ablehnung(abgelehnt);
                assertFalse(text.contains(MARKE) || text.contains(ordner.toString()), text);
                assertFalse(text.contains("DateiAbgelehnt") || text.contains("Exception"), text);
                assertEquals(grund.name(), abgelehnt.getMessage(), "die Ausnahme trägt nur den Wertnamen");
            }
        }
    }

    // ------------------------------------------------------------------ durch die Sitzung ausgelöst (M-1 bis M-6)

    private String ueberDieSitzung(String dateiname, byte[] inhalt) throws IOException {
        Path unterordner = Files.createDirectories(ordner.resolve("ordner-" + MARKE));
        Path datei = Files.write(unterordner.resolve(dateiname), inhalt);
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        dialoge.oeffnenPfade.add(datei.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));

        String meldung = sitzung.statusleiste().meldung();
        assertFalse(meldung.contains(MARKE), meldung);
        assertFalse(meldung.contains(ordner.toString()), meldung);
        assertEquals(List.of(meldung), dialoge.fehler, "der Fehlerdialog zeigt genau diese feste Meldung");
        assertFalse(sitzung.toString().contains(MARKE) || sitzung.dateibedienung().toString().contains(MARKE));
        assertTrue(sitzung.geladeneDatei().isEmpty(), "bei einer Ablehnung wird nichts geladen");
        return meldung;
    }

    @Test
    void m1UeberDieSitzung() throws IOException {
        // Erweitert durch datei-import-pdf T-5 (Kap. 11 Nr. 5): .pdf wird angenommen, abgelehnt wird jetzt .png
        // Erweitert durch datei-import-screenshots T-10 (Kap. 11 Nr. 5): .png ist angenommen, abgelehnt wird jetzt .gif
        assertTrue(ueberDieSitzung("datei-" + MARKE + ".gif", "%PDF-1.4".getBytes(StandardCharsets.UTF_8))
                .contains("Format"));
    }

    @Test
    void m3UeberDieSitzung() throws IOException {
        assertTrue(ueberDieSitzung("datei-" + MARKE + ".txt", new byte[0]).contains("kein Text"));
    }

    @Test
    void m4UeberDieSitzung() throws IOException {
        byte[] gross = new byte[4 * 1024 * 1024 + 1];
        java.util.Arrays.fill(gross, (byte) 'a');
        assertTrue(ueberDieSitzung("datei-" + MARKE + ".log", gross).contains("zu groß"));
    }

    @Test
    void m5UeberDieSitzung() throws IOException {
        byte[] lang = ("a".repeat(Sitzung.MAX_ZEICHEN) + "b").getBytes(StandardCharsets.UTF_8);
        assertTrue(ueberDieSitzung("datei-" + MARKE + ".md", lang).contains("zu lang"));
    }

    @Test
    void m6UeberDieSitzung() throws IOException {
        byte[] utf16 = ("Mail " + MAIL).getBytes(StandardCharsets.UTF_16LE);
        byte[] mitKennung = new byte[utf16.length + 2];
        mitKennung[0] = (byte) 0xFF;
        mitKennung[1] = (byte) 0xFE;
        System.arraycopy(utf16, 0, mitKennung, 2, utf16.length);
        String meldung = ueberDieSitzung("datei-" + MARKE + ".csv", mitKennung);
        assertTrue(meldung.contains("Zeichensatz"));
        assertFalse(meldung.contains(MAIL));
    }

    @Test
    void m2UeberDieSitzungOhneNameOhnePfad() throws IOException {
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        dialoge.oeffnenPfade.add(ordner.resolve("ordner-" + MARKE).resolve("fehlt-" + MARKE + ".txt").toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));

        String meldung = sitzung.statusleiste().meldung();
        assertTrue(meldung.contains("nicht gelesen"));
        assertFalse(meldung.contains(MARKE) || meldung.contains(ordner.toString()));
        assertEquals(List.of(meldung), dialoge.fehler);
    }

    @Test
    void ordnerAlsQuelleIstM2() throws IOException {
        Path unter = Files.createDirectory(ordner.resolve("ordner.txt"));
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        dialoge.oeffnenPfade.add(unter.toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));

        assertTrue(sitzung.statusleiste().meldung().contains("nicht gelesen"));
    }

    @Test
    void m16UndM17UeberDasSpeichern() throws IOException {
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        Path quelle = Files.writeString(ordner.resolve("q-" + MARKE + ".txt"), "Mail " + MAIL);
        dialoge.oeffnenPfade.add(quelle.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
        Attrappen.scannen(sitzung, "x");

        dialoge.speichernPfade.add(ordner.resolve("aus-" + MARKE + ".exe").toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
        String m16 = sitzung.statusleiste().meldung();
        assertTrue(m16.contains("Ziel"));

        dialoge.speichernPfade.add(ordner.resolve("fehlt-" + MARKE).resolve("aus.txt").toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
        String m17 = sitzung.statusleiste().meldung();
        assertTrue(m17.contains("nicht gespeichert"), m17);
        for (String meldung : List.of(m16, m17)) {
            assertFalse(meldung.contains(MARKE) || meldung.contains(MAIL) || meldung.contains(ordner.toString()));
        }
        for (String fehler : dialoge.fehler) {
            assertFalse(fehler.contains(MARKE) || fehler.contains(MAIL) || fehler.contains(ordner.toString()));
        }
    }

    // ------------------------------------------------------------------ Erweitert durch datei-import-stufe1 T-7
    // Die vollstaendige Matrix (AK-68): M-7 bis M-12 durch die Sitzung, mit Marken in Dateiname, Ordnername, Teilnamen
    // und Inhalt; fuer jede Meldung M-1 bis M-18 ein benannter Test, dessen Dasein ein Test pruefen kann.

    private static byte[] ersetzeInTeil(byte[] archiv, String teil, String alt, String neu) throws IOException {
        java.io.ByteArrayOutputStream aus = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipInputStream ein = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(archiv)); java.util.zip.ZipOutputStream z =
                new java.util.zip.ZipOutputStream(aus)) {
            for (java.util.zip.ZipEntry e = ein.getNextEntry(); e != null; e = ein.getNextEntry()) {
                String inhalt = new String(ein.readAllBytes(), StandardCharsets.UTF_8);
                if (e.getName().equals(teil)) {
                    assertTrue(inhalt.contains(alt), "Zeichenfolge vorhanden");
                    inhalt = inhalt.replace(alt, neu);
                }
                z.putNextEntry(new java.util.zip.ZipEntry(e.getName()));
                z.write(inhalt.getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return aus.toByteArray();
    }

    private static byte[] mitZusatzTeilen(byte[] archiv, List<String> namen, String inhalt) throws IOException {
        java.io.ByteArrayOutputStream aus = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipInputStream ein = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(archiv)); java.util.zip.ZipOutputStream z =
                new java.util.zip.ZipOutputStream(aus)) {
            for (java.util.zip.ZipEntry e = ein.getNextEntry(); e != null; e = ein.getNextEntry()) {
                z.putNextEntry(new java.util.zip.ZipEntry(e.getName()));
                z.write(ein.readAllBytes());
                z.closeEntry();
            }
            for (String name : namen) {
                z.putNextEntry(new java.util.zip.ZipEntry(name));
                z.write(inhalt.getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return aus.toByteArray();
    }

    @Test
    void m7BisM12UeberDieSitzungMitMarkenInNamenTeilnamenUndInhalt() throws IOException {
        byte[] gut = de.skillshield.ui.Minidokument.docx("Text " + MARKE);
        List<String> viele = new ArrayList<>();
        for (int i = 0; i < 301; i++) {
            viele.add("extra/" + MARKE + "-" + i + ".xml");
        }
        byte[] ole = new byte[200];
        byte[] kopf = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
        System.arraycopy(kopf, 0, ole, 0, kopf.length);
        Map<Ablehnung, byte[]> faelle = new EnumMap<>(Ablehnung.class);
        faelle.put(Ablehnung.UNGUELTIG, ("keine Archivdatei " + MARKE).getBytes(StandardCharsets.UTF_8));
        faelle.put(Ablehnung.GESCHUETZT, ole);
        faelle.put(Ablehnung.MAKROS, ersetzeInTeil(gut, "[Content_Types].xml",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml",
                "application/vnd.ms-word.document.macroEnabled.main+xml"));
        faelle.put(Ablehnung.ARCHIVGRENZEN, mitZusatzTeilen(gut, viele, "<x/>"));
        faelle.put(Ablehnung.ARCHIVAUFBAU, mitZusatzTeilen(gut, List.of("word/ü-" + MARKE + ".xml"), "<x/>"));
        faelle.put(Ablehnung.XML, ersetzeInTeil(gut, "word/document.xml", "<w:document ",
                "<!DOCTYPE d [<!ENTITY e \"" + MARKE + "\">]><w:document "));
        for (Map.Entry<Ablehnung, byte[]> fall : faelle.entrySet()) {
            String meldung = ueberDieSitzung("datei-" + MARKE + ".docx", fall.getValue());
            assertEquals(Texte.ablehnung(new DateiAbgelehnt(fall.getKey())), meldung, fall.getKey().name());
            assertTrue(meldung.contains(STICHWORT.get(fall.getKey())), fall.getKey() + ": " + meldung);
        }
        assertEquals(6, faelle.size());
    }

    @Test
    void jedeMeldungM1BisM18HatEinenBenanntenTestUndDerTestGibtEs() throws Exception {
        Map<Ablehnung, List<String>> belege = new EnumMap<>(Ablehnung.class);
        belege.put(Ablehnung.FORMAT, List.of("DateiMeldungenTest#m1UeberDieSitzung"));
        belege.put(Ablehnung.NICHT_LESBAR, List.of("DateiMeldungenTest#m2UeberDieSitzungOhneNameOhnePfad"));
        belege.put(Ablehnung.KEIN_TEXT, List.of("DateiMeldungenTest#m3UeberDieSitzung"));
        belege.put(Ablehnung.ZU_GROSS, List.of("DateiMeldungenTest#m4UeberDieSitzung"));
        belege.put(Ablehnung.ZU_LANG, List.of("DateiMeldungenTest#m5UeberDieSitzung"));
        belege.put(Ablehnung.ZEICHENSATZ, List.of("DateiMeldungenTest#m6UeberDieSitzung"));
        for (Ablehnung a : List.of(Ablehnung.UNGUELTIG, Ablehnung.GESCHUETZT, Ablehnung.MAKROS,
                Ablehnung.ARCHIVGRENZEN, Ablehnung.ARCHIVAUFBAU, Ablehnung.XML)) {
            belege.put(a, List.of("DateiMeldungenTest#m7BisM12UeberDieSitzungMitMarkenInNamenTeilnamenUndInhalt"));
        }
        belege.put(Ablehnung.NICHT_GEPRUEFT, List.of("SitzungOfficeTest#"
                + "eineDocxMitKommentaranker_wirdMitM13AbgelehntOhneNamenUndOhneZustandsaenderung"));
        belege.put(Ablehnung.RESTFUND, List.of("SitzungOfficeTest#"
                + "einFundAnNichtErsetzbarerStelleSperrtDasSpeichern_M14MitZahl_derScanBleibtGueltig"));
        belege.put(Ablehnung.NICHT_ERSETZBAR, List.of("SitzungOfficeTest#"
                + "einFundUeberEinenTabulatorIstGekennzeichnetUndSperrtDasSpeichernBisErAbgewaehltIst"));
        belege.put(Ablehnung.ZIEL, List.of("DateiMeldungenTest#m16UndM17UeberDasSpeichern"));
        belege.put(Ablehnung.NICHT_GESPEICHERT, List.of("DateiMeldungenTest#m16UndM17UeberDasSpeichern"));
        belege.put(Ablehnung.NICHT_DARSTELLBAR, List.of("SitzungDateiTest#"
                + "nichtDarstellbarerOriginalwertErgibtM18UndNichtsWirdGeschrieben"));
        // Erweitert durch datei-import-pdf T-4: Text und Stichwort von M-19 bis M-22; T-6: die Ausloesung ueber die
        // Sitzung (M-21 ueber den Rueckruf eines Ladeauftrags, M-22 ueber die Rueckuebersetzung)
        for (Ablehnung a : List.of(Ablehnung.SEITEN_OHNE_TEXT, Ablehnung.TEXT_UNLESBAR, Ablehnung.ZU_AUFWENDIG,
                Ablehnung.PDF_NICHT_ZURUECK)) {
            belege.put(a, List.of("DateiMeldungenTest#m19BisM22NennenIhreStichworteUndDieZahlDerSeiten",
                    "DateiMeldungenTest#pdfMeldungenUeberDieSitzungMitMarkenInNameOrdnerMetadatenSchriftUndText"));
        }
        // Erweitert durch datei-import-screenshots T-6: Text, Stichwort, Zahlen und Marken von M-23 bis M-27; die
        // Ausloesung ueber die Sitzung folgt mit dem Laden von Bildern (T-10, T-11)
        for (Ablehnung a : List.of(Ablehnung.BILDMASSE, Ablehnung.TEXTERKENNUNG_FEHLT, Ablehnung.SPRACHMODELL_FEHLT,
                Ablehnung.NICHT_SICHER_LESBAR, Ablehnung.TEXTERKENNUNG_FEHLER)) {
            belege.put(a, List.of("DateiMeldungenTest#m23BisM27NennenIhreStichworteGrenzenUndZahlen_ohneMarkePfadOder"
                    + "Ausnahmetext"));
        }
        assertEquals(Ablehnung.values().length, belege.size(), "jede Meldung hat einen Beleg");
        for (Map.Entry<Ablehnung, List<String>> e : belege.entrySet()) {
            for (String beleg : e.getValue()) {
                String[] teile = beleg.split("#");
                Class<?> klasse = Class.forName("de.skillshield.ui.logik." + teile[0]);
                assertTrue(java.util.Arrays.stream(klasse.getDeclaredMethods())
                        .anyMatch(m -> m.getName().equals(teile[1]) && m.isAnnotationPresent(Test.class)),
                        e.getKey() + ": " + beleg);
            }
        }
    }

    // ------------------------------------------------------------------ Erweitert durch datei-import-pdf T-6
    // Die Matrix M-1 bis M-22 mit PDF-Fassungen (AK-37, AK-51, D-21): Marken in Dateiname, Ordnername, Metadaten,
    // Schriftname und Text; jede Meldung ist der feste Text zum Aufzaehlungswert und Quellformat.

    private static final String PDF_MARKE = MARKE + "-pdf";

    /** Eine kleine Pruefdatei mit Marken in Metadaten, Schriftname und Text. */
    private static PdfBaukasten mitMarken() {
        PdfBaukasten k = PdfBaukasten.neu()
                .info("/Title (" + PDF_MARKE + ") /Author (" + MAIL + ") /Producer (Pruefstand)");
        k.schrift(PDF_MARKE);
        k.seite().zeile(50, 800, 12, "Text " + PDF_MARKE + " " + MAIL);
        return k;
    }

    private void pruefeMeldung(String meldung, Ablehnung grund, String fall) {
        assertTrue(meldung.contains(STICHWORT.get(grund)), fall + ": " + meldung);
        assertFalse(meldung.contains(MARKE) || meldung.contains(MAIL) || meldung.contains(PDF_MARKE), fall);
        assertFalse(meldung.contains("org.apache") || meldung.contains("Exception") || meldung.contains(" obj"), fall);
    }

    @Test
    void pdfMeldungenUeberDieSitzungMitMarkenInNameOrdnerMetadatenSchriftUndText() throws IOException {
        // M-1: Endung nicht unterstuetzt, mit Marke im Namen (die Endungsliste nennt .pdf)
        // Erweitert durch datei-import-screenshots T-10 (Kap. 11 Nr. 5): .png ist angenommen, es ist jetzt eine .gif
        assertTrue(ueberDieSitzung("datei-" + PDF_MARKE + ".gif", mitMarken().bytes()).contains(".pdf"));

        // M-3: eine Seite ohne jeden Inhalt
        PdfBaukasten leer = PdfBaukasten.neu().info("/Title (" + PDF_MARKE + ")");
        leer.seite();
        String m3 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf", leer.bytes());
        assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.KEIN_TEXT), Dateiformat.PDF), m3);
        pruefeMeldung(m3, Ablehnung.KEIN_TEXT, "M-3");

        // M-4: ueber 10 MiB, PDF-Fassung mit Weg
        byte[] gross = new byte[10 * 1024 * 1024 + 1];
        byte[] kopf = ("%PDF-1.4\n% " + PDF_MARKE + "\n").getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(kopf, 0, gross, 0, kopf.length);
        String m4 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf", gross);
        assertEquals("Die PDF-Datei ist zu groß (höchstens 10 MiB). Längere Dokumente bitte vorher teilen.", m4);

        // M-5: mehr als 1.000.000 Zeichen (200 Seiten mit je 55 Zeilen zu 100 Zeichen)
        PdfBaukasten lang = PdfBaukasten.neu().flate(true);
        String zeile = "a".repeat(100);
        for (int s = 0; s < 200; s++) {
            PdfBaukasten.Seite seite = lang.seite();
            for (int z = 0; z < 55; z++) {
                seite.zeile(10, 800 - 14 * z, 8, zeile);
            }
        }
        String m5 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf", lang.bytes());
        assertTrue(m5.contains("zu lang") && m5.contains("1.000.000"), m5);

        // M-7: kein gueltiges PDF, mit PDF-Weg
        String m7 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf",
                ("%PDF-1.4\nkaputt " + PDF_MARKE + " " + MAIL).getBytes(StandardCharsets.ISO_8859_1));
        assertTrue(m7.contains("gültig") && m7.contains("als PDF speichern oder als PDF drucken"), m7);
        pruefeMeldung(m7, Ablehnung.UNGUELTIG, "M-7");

        // M-8: verschluesselt
        PdfBaukasten verschluesselt = mitMarken().trailerZusatz(
                "/Encrypt << /Filter /Standard /V 1 /R 2 /O (aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa) "
                + "/U (bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb) /P -4 >>");
        String m8 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf", verschluesselt.bytes());
        pruefeMeldung(m8, Ablehnung.GESCHUETZT, "M-8");

        // M-10: mehr als 200 Seiten, PDF-Fassung
        PdfBaukasten viele = PdfBaukasten.neu();
        for (int s = 0; s < 201; s++) {
            viele.seite().zeile(50, 800, 12, "Seite " + s);
        }
        String m10 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf", viele.bytes());
        assertEquals("Die PDF-Datei hat zu viele Seiten oder zu große Inhalte (höchstens 200 Seiten).", m10);

        // M-13: dynamisches Formular (XFA)
        PdfBaukasten xfa = mitMarken().xfa("<xdp>" + PDF_MARKE + "</xdp>");
        String m13 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf", xfa.bytes());
        assertTrue(m13.contains("Formulare (XFA)") && m13.contains("nicht geprüft"), m13);
        pruefeMeldung(m13, Ablehnung.NICHT_GEPRUEFT, "M-13");

        // M-19: eine Seite nur mit seitenfuellendem Bild (gescannt)
        PdfBaukasten bildSeite = PdfBaukasten.neu().info("/Title (" + PDF_MARKE + ")");
        int bild = bildSeite.bild(8, 8, new byte[64], false, "");
        bildSeite.seite().xobjekt("Im1", bild).zeichne("Im1", 595, 842, 0, 0);
        String m19 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf", bildSeite.bytes());
        assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, 1)), m19);
        assertTrue(m19.startsWith("1 Seite ohne Text") && m19.contains("gescannt"), m19);

        // M-20: Schrift ohne Zuordnung (Text nicht lesbar)
        PdfBaukasten unlesbar = mitMarken().ohneToUnicode(true);
        unlesbar.seite(1).zeileCodes(50, 700, 12, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21);
        String m20 = ueberDieSitzung("datei-" + PDF_MARKE + ".pdf", unlesbar.bytes());
        assertTrue(m20.contains("nicht lesbar"), m20);
        pruefeMeldung(m20, Ablehnung.TEXT_UNLESBAR, "M-20");
    }

    @Test
    void m21UndM22UeberDieSitzung_m21ueberDenRueckrufDesLadeauftrags_m22ueberDieRueckuebersetzung()
            throws IOException {
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        Path pdf = Files.write(ordner.resolve("q-" + PDF_MARKE + ".pdf"), mitMarken().bytes());
        dialoge.oeffnenPfade.add(pdf.toString());
        // M-21 entsteht in io erst durch Zeit oder Speicher; die Sitzung nimmt die Ablehnung wie jede andere an
        DateiAuftrag auftrag = sitzung.dateiOeffnenAnfordern("").orElseThrow();
        assertEquals(Texte.DATEI_WIRD_GELESEN, sitzung.statusleiste().meldung());
        sitzung.dateiAbgelehnt(auftrag, new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG));
        String m21 = sitzung.statusleiste().meldung();
        assertTrue(m21.contains("zu aufwendig") && m21.contains("nichts geladen"), m21);
        assertEquals(List.of(m21), dialoge.fehler);
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), "die Funktion ist wieder frei");

        // M-22: nach einem Speichern wird eine .pdf als Quelle der Rueckuebersetzung abgelehnt
        Path quelle = Files.writeString(ordner.resolve("q.txt"), "Mail " + MAIL);
        dialoge.oeffnenPfade.add(quelle.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
        Attrappen.scannen(sitzung, "x");
        dialoge.speichernPfade.add(ordner.resolve("a.txt").toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
        dialoge.oeffnenPfade.add(pdf.toString());
        assertTrue(sitzung.dateiZurueckuebersetzenAnfordern().isEmpty());
        String m22 = sitzung.statusleiste().meldung();
        assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.PDF_NICHT_ZURUECK)), m22);
        assertTrue(m22.contains("Textdatei") && m22.contains("zurück"), m22);
        assertFalse(m22.contains(PDF_MARKE) || m22.contains(ordner.toString()));
    }

    @Test
    void m16UeberDasSpeichernEinerPdfQuelleHatDenWegZurTextdateiOhneNameUndPfad() throws IOException {
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        Path ordnerMitMarke = Files.createDirectories(ordner.resolve("ordner-" + PDF_MARKE));
        Path quelle = Files.write(ordnerMitMarke.resolve("q-" + PDF_MARKE + ".pdf"), mitMarken().bytes());
        dialoge.oeffnenPfade.add(quelle.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
        Attrappen.scannen(sitzung, "x");

        for (String ziel : List.of("aus-" + PDF_MARKE + ".pdf", "aus-" + PDF_MARKE + ".exe")) {
            dialoge.speichernPfade.add(ordnerMitMarke.resolve(ziel).toString());
            DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            String m16 = sitzung.statusleiste().meldung();
            assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.ZIEL), Dateiformat.PDF), m16);
            assertTrue(m16.contains("Ziel") && m16.contains(".txt"), m16);
            assertFalse(m16.contains(PDF_MARKE) || m16.contains(ordner.toString()) || m16.contains(MAIL), m16);
            assertFalse(Files.exists(ordnerMitMarke.resolve(ziel)));
        }
    }

    @Test
    void diePdfFassungenGibtEsNurFuerM4M7M10UndM16_alleAnderenTexteUndAlleAnderenQuellenBleibenWortgleich() {
        java.util.Set<Ablehnung> eigene = java.util.EnumSet.of(Ablehnung.ZU_GROSS, Ablehnung.UNGUELTIG,
                Ablehnung.ARCHIVGRENZEN, Ablehnung.ZIEL);
        for (Ablehnung grund : Ablehnung.values()) {
            for (Teilart teilart : Teilart.values()) {
                DateiAbgelehnt a = new DateiAbgelehnt(grund, teilart, 3);
                String alt = Texte.ablehnung(a);
                assertEquals(alt, Texte.ablehnung(a, null), grund + ": ohne Quellformat");
                for (Dateiformat quelle : Dateiformat.values()) {
                    // Erweitert durch datei-import-screenshots T-10: Bilder haben eigene Fassungen (eigener Test)
                    if (quelle != Dateiformat.PDF && !quelle.istBild()) {
                        assertEquals(alt, Texte.ablehnung(a, quelle), grund + ": Stufe-1-Text bei " + quelle);
                    }
                }
                String pdf = Texte.ablehnung(a, Dateiformat.PDF);
                if (eigene.contains(grund)) {
                    assertNotEquals(alt, pdf, grund + ": eigene PDF-Fassung");
                    assertTrue(pdf.contains("PDF") || grund == Ablehnung.UNGUELTIG || grund == Ablehnung.ZIEL, pdf);
                } else {
                    assertEquals(alt, pdf, grund + ": gleicher Text");
                }
                assertFalse(pdf.isBlank());
                assertTrue(pdf.endsWith(".") || pdf.endsWith(")"), pdf);
            }
        }
        DateiAbgelehnt unguelt = new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        assertTrue(Texte.ablehnung(unguelt, Dateiformat.PDF).startsWith(Texte.ablehnung(unguelt)),
                "M-7: Stufe-1-Text plus Weg");
        DateiAbgelehnt ziel = new DateiAbgelehnt(Ablehnung.ZIEL);
        assertTrue(Texte.ablehnung(ziel, Dateiformat.PDF).startsWith(Texte.ablehnung(ziel)),
                "M-16: Stufe-1-Text plus Weg");
    }
}
