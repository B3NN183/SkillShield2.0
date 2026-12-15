package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Teilart;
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
    }

    @TempDir
    Path ordner;

    // Erweitert durch datei-import-pdf T-4: M-1 bis M-18 der Stufe 1 bleiben, M-19 bis M-22 kommen dazu (22 Werte)
    @Test
    void esGibtGenauZweiundzwanzigMeldungenUndJedeHatEinStichwort() {
        assertEquals(22, Ablehnung.values().length);
        assertEquals(Ablehnung.NICHT_DARSTELLBAR, Ablehnung.values()[17], "M-18 bleibt an seiner Stelle");
        assertEquals(Ablehnung.SEITEN_OHNE_TEXT, Ablehnung.values()[18]);
        assertEquals(Ablehnung.PDF_NICHT_ZURUECK, Ablehnung.values()[21]);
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
        for (String endung : List.of(".txt", ".md", ".log", ".csv", ".docx", ".xlsx")) {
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
    @Test
    void m19BisM22NennenIhreStichworteUndDieZahlDerSeiten() {
        String eine = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, 1));
        String drei = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, 3));
        assertTrue(eine.startsWith("1 Seite ohne Text") && eine.contains("gescannt"), eine);
        assertTrue(drei.startsWith("3 Seiten ohne Text") && drei.contains("gescannt"), drei);
        assertTrue(eine.contains("nichts geladen") && drei.contains("Texterkennung"), drei);
        String unlesbar = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.TEXT_UNLESBAR, 2));
        assertTrue(unlesbar.contains("2 Seiten") && unlesbar.contains("nicht lesbar"), unlesbar);
        assertTrue(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.TEXT_UNLESBAR, 1)).contains("1 Seite ist"));
        assertFalse(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.TEXT_UNLESBAR)).contains("0"));
        assertFalse(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT)).contains("0"));
        String aufwendig = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG));
        assertTrue(aufwendig.contains("zu aufwendig") && aufwendig.contains("Zeit oder Speicher"), aufwendig);
        String zurueck = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.PDF_NICHT_ZURUECK));
        assertTrue(zurueck.contains("Textdatei") && zurueck.contains("zurück") && zurueck.contains("PDF"), zurueck);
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
        assertTrue(ueberDieSitzung("datei-" + MARKE + ".png", "%PDF-1.4".getBytes(StandardCharsets.UTF_8))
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
        // Erweitert durch datei-import-pdf T-4: Text und Stichwort von M-19 bis M-22; die Ausloesung ueber die Sitzung
        // folgt mit der Fassade (T-5, T-6)
        for (Ablehnung a : List.of(Ablehnung.SEITEN_OHNE_TEXT, Ablehnung.TEXT_UNLESBAR, Ablehnung.ZU_AUFWENDIG,
                Ablehnung.PDF_NICHT_ZURUECK)) {
            belege.put(a, List.of("DateiMeldungenTest#m19BisM22NennenIhreStichworteUndDieZahlDerSeiten"));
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
}
