package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.pdf.PdfFassadeHilfe.Lauf;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die bekannten Grenzen G-52 bis G-70 der Anforderung (datei-import-pdf T-7, AK-69): je ein Test
 * {@code bekannteGrenzeGnn_...}, der die Grenze als Absicht festhaelt (Beschreibung: Anforderung, Abschnitt "Bekannte
 * Grenzen"; Entscheidungen D-1 bis D-24 des Plans). Die Tests bauen eigene kleine Dateien mit {@link PdfBaukasten}
 * oder benutzen benannte Dateien des Pruefstands ({@link PdfLeseHilfe#boese}); sie aendern nichts am Pruefstand.
 * Ausgaben und Meldungen enthalten nie einen Dateinamen; alle Daten sind erfunden.
 */
class PdfBekannteGrenzenTextTest {

    @TempDir
    Path wurzel;

    private static Dateibericht.Pdf bericht(byte[] datei, String name) {
        return geladen(datei, 30, name).bericht();
    }

    private static byte[] pruefdatei(String name) {
        return PdfLeseHilfe.boese(name).datei().get();
    }

    private static byte[] mitBild(int breite, int hoehe, String zeile) {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        PdfBaukasten.Seite s = k.seite();
        s.xobjekt("Im1", bild).zeichne("Im1", breite, hoehe, 0, 0);
        if (zeile != null) {
            s.zeile(50, 800, 12, zeile);
        }
        return k.bytes();
    }

    @Test
    void bekannteGrenzeG52_dieAusgabeIstNurTextUndNieWiederEinePdf_dasLayoutGehtVerloren() throws Exception {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().tabelle(new double[] {50, 300}, 700, 14, 10, new String[][] {{"Melder", "Anna"}, {"Ort", "Nord"}});
        GeladeneDatei d = PdfFassadeHilfe.laden(PdfFassadeHilfe.schreibe(wurzel, "t.pdf", k.bytes()));
        Lauf l = PdfFassadeHilfe.pseudonymisiere(d);
        Ausgabe a = PdfFassadeHilfe.ausgabe(d, l);

        assertEquals(Dateiformat.TXT, Dateiformat.PDF.ausgabe(), "die Ausgabe einer PDF ist eine Textdatei");
        assertEquals(l.bereich3(), new String(a.bytes(), StandardCharsets.UTF_8));
        assertFalse(new String(a.bytes(), StandardCharsets.ISO_8859_1).startsWith("%PDF"), "nie eine PDF");
        assertFalse(d.text().contains("\t"), "die Tabellenform ist nur noch Leerraum und Zeilen");
    }

    @Test
    void bekannteGrenzeG53_gescannteSeitenWerdenAbgelehnt_eineKurzeTextebeneZaehltAlsText() {
        sollwert("M-19", lauf(pruefdatei("scan-alle-seiten"), 30, "G-53"), "gescannte Seiten ohne Text");
        // nur eine Seitenzahl ueber einem Bild: die Seite zaehlt als Seite mit Text, ihr Bildinhalt fehlt
        Dateibericht.Pdf b = bericht(mitBild(100, 100, "Seite 3"), "Seitenzahl ueber Bild");
        assertEquals(1, b.bilder());
        assertEquals(0, b.leereSeiten());
    }

    @Test
    void bekannteGrenzeG54_textInBildernWirdWederGeprueftNochAusgegeben_derBerichtNenntDieZahlDerBilder() {
        String marke = marke(710);
        byte[] bildDaten = new byte[64];
        byte[] m = marke.getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(m, 0, bildDaten, 0, m.length);
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, bildDaten, false, "");
        k.seite().zeile(50, 800, 12, "Seitentext").xobjekt("Im1", bild).zeichne("Im1", 100, 100, 50, 600);
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "G-54");
        assertFalse(r.text().contains(marke), "der Text im Bild steht nicht im Text");
        assertEquals(1, r.bericht().bilder());
    }

    @Test
    void bekannteGrenzeG56_eineAndereLeserichtungKannDasKontextwortVomWertTrennen() {
        PdfBaukasten k = PdfBaukasten.neu();
        // linke Spalte: Stichwoerter auf zwei Zeilen; der Wert der ersten steht zwischen den Zeilen
        k.seite().zeile(50, 700, 12, "Melder:").zeile(50, 670, 12, "Server:").zeile(300, 685, 12, "WertEins");
        String text = geladen(k.bytes(), 30, "G-56").text();
        for (String zeile : text.split("\n")) {
            assertFalse(zeile.contains("Melder:") && zeile.contains("WertEins"),
                    "das Stichwort steht nicht in einer Zeile mit seinem Wert");
        }
        assertTrue(text.contains("WertEins") && text.contains("Melder:"), "beides wird ausgegeben");
    }

    @Test
    void bekannteGrenzeG57_formularwerteKommentareLinksAnhaengeUndMetadatenWerdenNichtUebernommen() {
        String[] m = {marke(711), marke(712), marke(713), marke(714), marke(715)};
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 700, 12, "Seitentext");
        k.kommentar(s, m[0], "Autor");
        k.feld(s, "F1", m[1], null);
        k.link(s, "https://beispiel.example.invalid/" + m[2]);
        k.anhang("anlage.txt", m[3].getBytes(StandardCharsets.ISO_8859_1));
        k.info("/Author (" + m[4] + ")");
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "G-57");
        assertEquals("Seitentext", r.text());
        for (String wert : m) {
            assertFalse(r.text().contains(wert));
        }
        Dateibericht.Pdf b = r.bericht();
        assertEquals(1, b.kommentare());
        assertEquals(1, b.ausgefuellteFelder());
        assertEquals(1, b.links());
        assertEquals(1, b.anhaenge());
        assertTrue(b.rueckfrageNoetig(), "das Programm fragt vor dem Speichern");
    }

    @Test
    void bekannteGrenzeG58_gelesenWirdNurDieAktuelleFassung_dasOriginalEnthaeltDieAlteWeiter() {
        String alt = marke(716);
        String neu = marke(717);
        byte[] datei = BoesePdfs.zweiFassungen(alt, neu);
        assertTrue(BoesePdfs.text(datei).contains(alt), "das Original enthaelt die alte Fassung weiter");
        String text = geladen(datei, 30, "G-58").text();
        assertTrue(text.contains(neu));
        assertFalse(text.contains(alt), "die Ausgabe enthaelt die alte Fassung nicht");
    }

    @Test
    void bekannteGrenzeG59_beschaedigteOderNurDurchReparaturLesbareDateienWerdenAbgelehnt() {
        for (String name : List.of("ende-daten-danach", "xref-eintrag-falsch", "ende-startxref-falsch",
                "muell-zwischen-objekten", "laenge-falsch")) {
            sollwert("M-7", lauf(pruefdatei(name), 30, name), name);
        }
    }

    @Test
    void bekannteGrenzeG60_textAlsZeichnungWirdNichtGelesen_eineSeiteNurDaraus_istM19() {
        PdfBaukasten nur = PdfBaukasten.neu();
        nur.seite().roh("100 100 m 150 180 l 200 100 l S");
        sollwert("M-19", lauf(nur.bytes(), 30, "nur Kurven"), "Seite nur aus Kurven");
        PdfBaukasten gemischt = PdfBaukasten.neu();
        gemischt.seite().zeile(50, 700, 12, "Echter Text").roh("100 100 m 150 180 l 200 100 l S");
        assertEquals("Echter Text", geladen(gemischt.bytes(), 30, "gemischt").text());
    }

    @Test
    void bekannteGrenzeG61_biszu10ProzentUnlesbarerZeichenWerdenEntferntUndGezaehlt_darueberM20() {
        PdfDatei.Ergebnis r = geladen(BoesePdfs.schriftAnteil(90, 10), 30, "G-61");
        assertEquals(10, r.bericht().unlesbareZeichen());
        assertEquals(90, r.text().replace(" ", "").length(), "nur die lesbaren Zeichen bleiben");
        sollwert("M-20", lauf(BoesePdfs.schriftAnteil(89, 11), 30, "11 Prozent"), "ueber 10 Prozent");
    }

    @Test
    void bekannteGrenzeG62_gesperrterSatzWirdAlsEinzelneZeichenMitLeerzeichenAusgegeben() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "S").zeile(80, 700, 12, "R").zeile(110, 700, 12, "V");
        String text = geladen(k.bytes(), 30, "G-62").text();
        assertEquals("S R V", text, "der Abstand zwischen den Buchstaben wird zu Leerzeichen");
    }

    @Test
    void bekannteGrenzeG63_dasLesenHatKeineAbbruchfunktion_nurDieZeitgrenzeVon60SekundenBegrenztDieDauer()
            throws Exception {
        assertEquals(60, PdfDatei.MAX_DAUER_SEKUNDEN);
        int oeffentlich = 0;
        for (Method m : PdfDatei.class.getDeclaredMethods()) {
            if (Modifier.isPublic(m.getModifiers())) {
                oeffentlich++;
                assertEquals("lesen", m.getName(), "keine Abbruch- oder Fortschrittsfunktion");
            }
        }
        assertEquals(1, oeffentlich);
    }

    @Test
    void bekannteGrenzeG64_dieBereinigungVeraendertDenText_dieRueckuebersetzungStelltSieNichtWiederHer() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Die Datei wurde ge­prüft: ﬁle");
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "G-64");
        assertFalse(r.text().contains(" "), "geschuetztes Leerzeichen wird zu Leerzeichen");
        assertFalse(r.text().contains("­"), "weicher Trennstrich entfaellt");
        assertFalse(r.text().contains("ﬁ"), "die Ligatur wird aufgeloest");
        assertTrue(r.text().contains("file"));
        assertTrue(r.bericht().aufgeloesteZeichen() + r.bericht().entfernteZeichen() >= 3);
    }

    @Test
    void bekannteGrenzeG65_dieSchwelleSeitenfuellendIstDieHaelfteDerSeitenflaeche() {
        assertEquals(1, bericht(pruefdatei("bild-halb"), "genau die Haelfte").seitenMitGrossemBild());
        assertEquals(0, bericht(pruefdatei("bild-knapp-darunter"), "knapp darunter").seitenMitGrossemBild());
        assertFalse(bericht(pruefdatei("bild-knapp-darunter"), "knapp darunter").rueckfrageNoetig(),
                "ein Scan unter der Haelfte mit kurzer Textebene loest keine Rueckfrage aus");
    }

    @Test
    void bekannteGrenzeG66_eineSeiteMitUnsichtbarerLinieOhneTextWirdAbgelehnt_imZweifelNichtLeer() {
        sollwert("M-19", lauf(pruefdatei("seite-nur-unsichtbare-linie"), 30, "Linie"), "unsichtbare Linie");
        sollwert("M-19", lauf(pruefdatei("seite-nur-rahmen"), 30, "Rahmen"), "Rahmen");
    }

    @Test
    void bekannteGrenzeG67_signaturenWerdenWederGeprueftNochAusgegeben() {
        String grund = marke(718);
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 700, 12, "Text");
        k.signatur(s, "Sig1", grund, "Ort");
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "G-67");
        assertEquals("Text", r.text());
        assertFalse(r.text().contains(grund));
    }

    @Test
    void bekannteGrenzeG68_voneinerSammlungWirdNurDasDeckblattGelesen_dieAnhaengeWerdenNichtGeoeffnet() {
        String inhalt = marke(719);
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Deckblatt");
        k.anhang("teil.txt", inhalt.getBytes(StandardCharsets.ISO_8859_1));
        k.katalogZusatz("/Collection << /Type /Collection >>");
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "G-68");
        assertEquals("Deckblatt", r.text());
        assertEquals(1, r.bericht().anhaenge());
        assertTrue(r.bericht().rueckfrageNoetig());
    }

    @Test
    void bekannteGrenzeG69_dateienUeber10MiBOder200SeitenWerdenAbgelehnt() {
        assertEquals(10 * 1024 * 1024, Dateien.MAX_PDFDATEI);
        assertEquals(200, PdfDatei.MAX_SEITEN);
        sollwert("M-10", lauf(pruefdatei("seiten-201"), 30, "201 Seiten"), "201 Seiten");
        assertNull(lauf(pruefdatei("seiten-200"), 30, "200 Seiten"));
    }

    @Test
    void bekannteGrenzeG70_dieErkennungNutztDenGelesenenTextNichtDieOptik_aehnlicheZeichenWerdenNichtAngeglichen() {
        String ascii = "anna-beispiel@example.org";
        String typografisch = "anna‐beispiel@example.org"; // anderer Bindestrich, sieht gleich aus
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Mail " + typografisch);
        String text = geladen(k.bytes(), 30, "G-70").text();
        assertTrue(text.contains("‐"), "das aehnliche Zeichen bleibt ein anderes Zeichen");
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        assertTrue(scanner.apply("Mail " + ascii).stream().anyMatch(f -> f.originalValue().equals(ascii)),
                "mit dem gewoehnlichen Bindestrich wird der ganze Wert gefunden");
        assertTrue(scanner.apply(text).stream().noneMatch(f -> f.originalValue().equals(typografisch)),
                "mit dem aehnlichen Zeichen wird nicht derselbe Wert gefunden");
    }

    @Test
    void dieAblehnungenDerGrenzenFuehrenKeinenNamenImText() throws IOException {
        DateiAbgelehnt e = PdfFassadeHilfe.ablehnung(PdfFassadeHilfe.schreibe(wurzel.resolve("ordner-" + marke(720)),
                "datei-" + marke(720) + ".pdf", pruefdatei("scan-alle-seiten")), 30);
        assertEquals(Ablehnung.SEITEN_OHNE_TEXT, e.grund());
        assertFalse(PdfFassadeHilfe.sichtbar(e).contains(marke(720)));
    }
}
