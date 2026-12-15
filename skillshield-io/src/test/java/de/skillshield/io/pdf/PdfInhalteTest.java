package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateibericht;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Einordnung, Zaehlung und nicht uebernommene Inhalte (datei-import-pdf T-5; AK-19 bis AK-23, AK-26, AK-27, AK-31,
 * AK-36; D-11, D-19, D-20, G-66, G-76): Die Zaehl-Datei des Pruefstands liefert genau die Zahlen von AK-27, kein
 * nicht uebernommener Inhalt steht im Text, die Rueckfrage ist nur bei Kommentaren, ausgefuellten Feldern, Anhaengen
 * oder Seiten mit seitenfuellendem Bild noetig, die Hauptgrenze eines seitenfuellenden Bildes liegt genau bei der
 * Haelfte der Seitenflaeche, und eine Seite ist nur dann leer, wenn sie wirklich nichts hat. Alle Dateien baut
 * {@link PdfBaukasten} (ohne Bibliothek); alle Daten sind erfunden.
 */
class PdfInhalteTest {

    private static Dateibericht.Pdf bericht(byte[] datei, String name) {
        return geladen(datei, 30, name).bericht();
    }

    // ------------------------------------------------------------------------------------------------ AK-27

    @Test
    void ak27_dieZaehlDateiLiefertGenauDieZahlenDesPlans() {
        PdfDatei.Ergebnis r = geladen(PdfBerichtDateien.zaehlung(), 30, "Zaehlung");
        Dateibericht.Pdf b = r.bericht();
        PdfBerichtDateien.Zaehlung e = PdfBerichtDateien.ERWARTET;
        assertEquals(e.links(), b.links());
        assertEquals(e.kommentare(), b.kommentare());
        assertEquals(e.felder(), b.formularfelder());
        assertEquals(e.feldAusgefuellt(), b.ausgefuellteFelder());
        assertEquals(e.anhaenge(), b.anhaenge());
        assertEquals(e.ebenen(), b.ebenen());
        assertEquals(e.lesezeichen(), b.lesezeichen());
        assertEquals(e.bilder(), b.bilder());
        assertEquals(e.javascript(), b.javaScript());
        assertEquals(2, b.seiten());
        assertEquals(0, b.leereSeiten());
        assertEquals(0, b.seitenMitGrossemBild(), "die Bilder sind klein (40 mal 40)");
        assertTrue(b.rueckfrageNoetig(), "Kommentare, ausgefuellte Felder und Anhaenge (D-11)");
    }

    @Test
    void ak27_keinNichtUebernommenerInhaltStehtImText() {
        String text = geladen(PdfBerichtDateien.zaehlung(), 30, "Zaehlung").text();
        assertEquals("Normaler Text auf Seite eins.\n\nNormaler Text auf Seite zwei.", text);
        for (String nie : new String[] {"beispiel.example.invalid", "Erster Kommentar", "Autor Eins", "Freitext",
                "Genehmigt", "FeldA", "Wert A", "anlage", "Ebene Eins", "Kapitel", "var x"}) {
            assertFalse(text.contains(nie), nie);
        }
    }

    @Test
    void d11_dieRueckfrageIstNurBeiKommentarenAusgefuelltenFeldernAnhaengenOderBildseitenNoetig() {
        // Links, Lesezeichen, Ebenen und JavaScript allein: keine Rueckfrage
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 700, 12, "Text");
        k.link(s, "https://beispiel.example.invalid/");
        k.ebene("E", true);
        k.javascript("var x = 1;");
        k.gliederung(PdfBaukasten.lit("K"));
        Dateibericht.Pdf nur = bericht(k.bytes(), "nur Links");
        assertEquals(1, nur.links());
        assertEquals(1, nur.ebenen());
        assertEquals(1, nur.lesezeichen());
        assertTrue(nur.javaScript());
        assertFalse(nur.rueckfrageNoetig());
        // je einer der vier Ausloeser allein
        PdfBaukasten kommentar = PdfBaukasten.neu();
        kommentar.kommentar(kommentar.seite().zeile(50, 700, 12, "Text"), "Hinweis", "Autor");
        assertTrue(bericht(kommentar.bytes(), "Kommentar").rueckfrageNoetig());
        PdfBaukasten leeresFeld = PdfBaukasten.neu();
        leeresFeld.feld(leeresFeld.seite().zeile(50, 700, 12, "Text"), "F", null, null);
        Dateibericht.Pdf leer = bericht(leeresFeld.bytes(), "leeres Feld");
        assertEquals(1, leer.formularfelder());
        assertEquals(0, leer.ausgefuellteFelder());
        assertFalse(leer.rueckfrageNoetig(), "ein leeres Feld loest keine Rueckfrage aus");
        PdfBaukasten gefuellt = PdfBaukasten.neu();
        gefuellt.feld(gefuellt.seite().zeile(50, 700, 12, "Text"), "F", "Wert", null);
        assertTrue(bericht(gefuellt.bytes(), "gefuelltes Feld").rueckfrageNoetig());
        PdfBaukasten anhang = PdfBaukasten.neu();
        anhang.seite().zeile(50, 700, 12, "Text");
        anhang.anhang("a.txt", "x".getBytes(StandardCharsets.ISO_8859_1));
        assertTrue(bericht(anhang.bytes(), "Anhang").rueckfrageNoetig());
        PdfBaukasten bild = PdfBaukasten.neu();
        int nr = bild.bild(8, 8, new byte[64], false, "");
        bild.seite().zeile(50, 700, 12, "Text").xobjekt("Im1", nr).zeichne("Im1", 595, 842, 0, 0);
        assertTrue(bericht(bild.bytes(), "Bildseite").rueckfrageNoetig());
    }

    @Test
    void d20_anmerkungenWerdenNachUntertypGezaehlt_widgetUndPopupSindKeinKommentar_derDateianhangIstEinAnhang() {
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 700, 12, "Text");
        int text = k.kommentar(s, "Hinweis", "Autor");
        k.popup(s, text, "Popup");
        k.link(s, "https://beispiel.example.invalid/");
        int fs = k.anhang("a.txt", "x".getBytes(StandardCharsets.ISO_8859_1));
        k.anhangAnmerkung(s, fs);
        k.feld(s, "F", "Wert", null);
        Dateibericht.Pdf b = bericht(k.bytes(), "Untertypen");
        assertEquals(1, b.links());
        assertEquals(1, b.kommentare(), "nur die Textanmerkung; Popup, Link und Widget zaehlen nicht");
        assertEquals(2, b.anhaenge(), "ein Eintrag im Namensbaum und eine Dateianhang-Anmerkung (D-20)");
        assertEquals(1, b.formularfelder());
        assertEquals(1, b.ausgefuellteFelder());
    }

    // ------------------------------------------------------------------------------------------------ AK-26, AK-31

    @Test
    void ak26_nurDieAktuelleFassungWirdGelesen() {
        PdfDatei.Ergebnis r = geladen(BoesePdfs.zweiFassungen(marke(450), marke(451)), 30, "zwei Fassungen");
        assertTrue(r.text().contains(marke(451)));
        assertFalse(r.text().contains(marke(450)), "die Marke der ersten Fassung steht nirgends");
        assertFalse(r.toString().contains(marke(450)));
    }

    @Test
    void ak31_anhaengeAuchEinePdfInDerPdfMitKennwortWerdenNichtGeoeffnetNurGezaehlt() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Normaler Text");
        k.anhang("innen.pdf", BoesePdfs.gut(marke(452)));
        k.anhang("innen-geschuetzt.pdf",
                BoesePdfs.verschluesselt(PdfVerschluesselung.Art.RC4_128, false, marke(453)));
        k.anhang("anlage.txt", ("Inhalt " + marke(454)).getBytes(StandardCharsets.ISO_8859_1));
        PdfDatei.Ergebnis r = geladen(k.bytes(), 30, "Anhaenge");
        assertEquals(3, r.bericht().anhaenge());
        assertTrue(r.bericht().rueckfrageNoetig());
        assertEquals("Normaler Text", r.text());
    }

    // ------------------------------------------------------------------------------------------------ AK-19 bis AK-23

    @Test
    void ak21_eineLeereSeiteZaehltImBericht_eineSeiteMitRahmenOderAnmerkungIstNichtLeer() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Text");
        k.seite();
        k.seite();
        Dateibericht.Pdf b = bericht(k.bytes(), "leere Seiten");
        assertEquals(3, b.seiten());
        assertEquals(2, b.leereSeiten());
        for (String roh : new String[] {"0 0 10 10 re S", "1 G 0 0 m 100 100 l S", "0 0 10 10 re f", "0 0 10 10 re W n",
                "BT /F1 12 Tf 50 700 Td (   ) Tj ET"}) {
            PdfBaukasten p = PdfBaukasten.neu();
            p.seite().zeile(50, 700, 12, "Text");
            p.seite().roh(roh);
            sollwert("M-19", lauf(p.bytes(), 30, roh), roh);
        }
        PdfBaukasten anmerkung = PdfBaukasten.neu();
        anmerkung.seite().zeile(50, 700, 12, "Text");
        anmerkung.kommentar(anmerkung.seite(), "Nur ein Kommentar", "Autor");
        sollwert("M-19", lauf(anmerkung.bytes(), 30, "Anmerkung"), "nur eine Anmerkung");
    }

    @Test
    void ak19_ak20_dieZahlDerSeitenOhneTextStehtInDerMeldung_dieTextseitenWerdenNichtHalbGeladen() {
        for (int lage : new int[] {1, 5, 10}) {
            var e = lauf(BoesePdfs.mitBildSeite(lage, marke(455)), 30, "Bildseite " + lage);
            sollwert("M-19", e, "Bildseite " + lage);
            assertEquals(1, e.zahl(), "genau eine Seite ohne Text");
        }
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        for (int i = 0; i < 3; i++) {
            k.seite().xobjekt("Im1", bild).zeichne("Im1", 595, 842, 0, 0);
        }
        var e = lauf(k.bytes(), 30, "scan");
        sollwert("M-19", e, "scan");
        assertEquals(3, e.zahl());
    }

    @Test
    void ak22_eineDateiOhneSeiteUndEineDateiNurAusLeerenSeitenIstM3() {
        sollwert("M-3", lauf(PdfBaukasten.neu().bytes(), 30, "keine Seite"), "keine Seite");
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite();
        k.seite();
        sollwert("M-3", lauf(k.bytes(), 30, "leere Seiten"), "leere Seiten");
    }

    @Test
    void ak23_einBildAbDerHaelfteDerSeitenflaecheIstEineBildseite_darunterNurDieZaehlung() {
        // Seite 595 mal 842 = 500990, die Haelfte 250495; ein Bild 595 mal 421 ist genau die Haelfte
        Dateibericht.Pdf halb = bericht(mitBild(595, 421), "genau die Haelfte");
        assertEquals(1, halb.seitenMitGrossemBild());
        assertEquals(1, halb.bilder());
        assertTrue(halb.rueckfrageNoetig());
        Dateibericht.Pdf knapp = bericht(mitBild(595, 420), "knapp darunter");
        assertEquals(0, knapp.seitenMitGrossemBild());
        assertEquals(1, knapp.bilder());
        assertFalse(knapp.rueckfrageNoetig(), "ein Logo loest nur die Zaehlung aus");
        // die Flaeche kommt aus der Lage-Matrix, nicht aus den Pixelmassen (G-76: ueber den Rand zaehlt voll)
        assertEquals(1, bericht(mitBild(5000, 5000), "ueber den Rand").seitenMitGrossemBild());
        // zwei Bilder: es zaehlt die Summe der Flaechen je Seite (zwei halbe Seiten abzueglich nichts)
        PdfBaukasten zwei = PdfBaukasten.neu();
        int bild = zwei.bild(8, 8, new byte[64], false, "");
        zwei.seite().zeile(50, 700, 12, "Text").xobjekt("Im1", bild).zeichne("Im1", 595, 300, 0, 0)
                .zeichne("Im1", 595, 300, 0, 300);
        Dateibericht.Pdf z = bericht(zwei.bytes(), "zwei Bilder");
        assertEquals(2, z.bilder());
        assertEquals(1, z.seitenMitGrossemBild(), "zusammen 357000, die Haelfte der Seite sind 250495");
    }

    private static byte[] kacheln(int anzahl, int hoehe) {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        PdfBaukasten.Seite s = k.seite().zeile(50, 800, 12, "Text").xobjekt("Im1", bild);
        for (int i = 0; i < anzahl; i++) {
            s.zeichne("Im1", 595, hoehe, 0, 10 * i);
        }
        return k.bytes();
    }

    @Test
    void bildflaechenSumme_vieleKachelnZaehlenZusammen_wenigeKleineBilderNicht() {
        // fuenf Kacheln 595 mal 100 = 297500 (ueber der halben Seite 250495), vier = 238000 (darunter)
        Dateibericht.Pdf fuenf = bericht(kacheln(5, 100), "fuenf Kacheln");
        assertEquals(5, fuenf.bilder());
        assertEquals(1, fuenf.seitenMitGrossemBild());
        assertTrue(fuenf.rueckfrageNoetig());
        Dateibericht.Pdf vier = bericht(kacheln(4, 100), "vier Kacheln");
        assertEquals(0, vier.seitenMitGrossemBild());
        assertFalse(vier.rueckfrageNoetig());
        // zehn Logos 50 mal 50 = 25000: kein Fehlalarm
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        PdfBaukasten.Seite s = k.seite().zeile(50, 800, 12, "Text").xobjekt("Im1", bild);
        for (int i = 0; i < 10; i++) {
            s.zeichne("Im1", 50, 50, 60 * i, 10);
        }
        Dateibericht.Pdf logos = bericht(k.bytes(), "Logos");
        assertEquals(10, logos.bilder());
        assertEquals(0, logos.seitenMitGrossemBild());
        // die Seite zaehlt nur einmal, auch bei einer Summe weit ueber der Seitenflaeche
        assertEquals(1, bericht(kacheln(30, 842), "30 Seiten Bild").seitenMitGrossemBild());
    }

    @Test
    void waisenWidget_einWidgetOhneFeldImBaumIstEinFeld_ausgefuelltWennDerWertNichtLeerIst() {
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 700, 12, "Text");
        k.anmerkung(s, "Widget", "/FT /Tx /T (waise) /V (geheim)");
        k.anmerkung(s, "Widget", "/FT /Tx /T (leer)");
        Dateibericht.Pdf b = bericht(k.bytes(), "Waisen-Widgets");
        assertEquals(2, b.formularfelder());
        assertEquals(1, b.ausgefuellteFelder());
        assertTrue(b.rueckfrageNoetig());
        assertEquals(0, b.kommentare(), "ein Widget ist kein Kommentar");
        // ein Widget, das zu einem Feld des Baums gehoert, zaehlt nicht doppelt
        PdfBaukasten m = PdfBaukasten.neu();
        m.feld(m.seite().zeile(50, 700, 12, "Text"), "F", "Wert", null);
        assertEquals(1, bericht(m.bytes(), "Feld mit Widget").formularfelder());
    }

    private static byte[] mitBild(int breite, int hoehe) {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        k.seite().zeile(50, 780, 12, "Text neben dem Bild").xobjekt("Im1", bild).zeichne("Im1", breite, hoehe, 0, 0);
        return k.bytes();
    }

    @Test
    void ak23_dieGrenzeBeachtetDieCropBox() {
        // CropBox 400 mal 400, Bild 400 mal 200 ist genau die Haelfte der CropBox (die Seite ist 595 mal 842)
        assertEquals(1, bericht(BoesePdfs.mitCropBox(marke(456), 400, 200), "Crop genau").seitenMitGrossemBild());
        assertEquals(0, bericht(BoesePdfs.mitCropBox(marke(456), 400, 199), "Crop knapp").seitenMitGrossemBild());
    }

    // ------------------------------------------------------------------------------------------------ AK-36

    @Test
    void ak36_einBildMitHunderttausendMalHunderttausendPixelnWirdNurGezaehlt() {
        PdfDatei.Ergebnis r = geladen(PdfLeseHilfe.boese("bild-100000").datei().get(), 5, "bild-100000");
        assertEquals(1, r.bericht().bilder());
        assertNull(lauf(PdfLeseHilfe.boese("anhang-bombe-nie-entpackt").datei().get(), 5, "Anhang-Bombe"));
    }
}
