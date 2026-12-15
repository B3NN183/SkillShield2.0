package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.Dateibericht;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Das Zaehlen der Anmerkungen, Felder, Anhaenge, Ebenen und Lesezeichen mit eigenen Durchlaeufen (datei-import-pdf T-5,
 * D-16, D-20, AK-27; Kap. 8.2 Schritt 9): jeder Durchlauf hat eine Besucht-Menge (ein Kreis ist M-7) und eine
 * Tiefengrenze
 * von 50 (M-7), die Knotenzahl ist begrenzt (M-10), und die Zaehler stehen ohne Text im Bericht. Alle Dateien baut
 * {@link PdfBaukasten} (ohne Bibliothek) aus erfundenen Werten; die Kreise laufen nur ueber {@link PdfDatei}.
 */
class PdfZaehlenTest {

    private static PdfBaukasten mitText() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Text " + marke(480));
        return k;
    }

    private static Dateibericht.Pdf bericht(PdfBaukasten k, String name) {
        return geladen(k.bytes(), 30, name).bericht();
    }

    // ------------------------------------------------------------------------------------------------ Kreise

    @Test
    void einKreisInDerGliederungIstM7_dieEinfacheKetteIstGueltig() {
        PdfBaukasten k = mitText();
        int a = k.naechsteNr();
        k.objekt("<< /Title (a) /Next " + (a + 1) + " 0 R >>");
        k.objekt("<< /Title (b) /Next " + a + " 0 R >>");
        int w = k.objekt("<< /Type /Outlines /First " + a + " 0 R >>");
        k.katalogZusatz("/Outlines " + w + " 0 R");
        sollwert("M-7", lauf(k.bytes(), 30, "Gliederung Kreis"), "Gliederung Kreis");
        assertEquals(3, bericht(mitText().gliederung("(a)", "(b)", "(c)"), "Kette").lesezeichen());
    }

    @Test
    void einKreisImFeldbaumIstM7() {
        PdfBaukasten k = mitText();
        int a = k.naechsteNr();
        k.objekt("<< /FT /Tx /T (a) /Kids [" + (a + 1) + " 0 R] >>");
        k.objekt("<< /FT /Tx /T (b) /Kids [" + a + " 0 R] >>");
        k.katalogZusatz("/AcroForm << /Fields [" + a + " 0 R] >>");
        sollwert("M-7", lauf(k.bytes(), 30, "Feld Kreis"), "Feld Kreis");
    }

    @Test
    void einKreisImNamensbaumDerAnhaengeIstM7() {
        PdfBaukasten k = mitText();
        int a = k.naechsteNr();
        k.objekt("<< /Kids [" + (a + 1) + " 0 R] >>");
        k.objekt("<< /Kids [" + a + " 0 R] >>");
        k.katalogZusatz("/Names << /EmbeddedFiles " + a + " 0 R >>");
        sollwert("M-7", lauf(k.bytes(), 30, "Namensbaum Kreis"), "Namensbaum Kreis");
    }

    // ------------------------------------------------------------------------------------------------ Tiefe

    private static PdfBaukasten gliederungTief(int ebenen) {
        PdfBaukasten k = mitText();
        int erste = k.naechsteNr();
        for (int i = 0; i < ebenen; i++) {
            k.objekt("<< /Title (x) " + (i < ebenen - 1 ? "/First " + (erste + i + 1) + " 0 R" : "") + " >>");
        }
        int w = k.objekt("<< /Type /Outlines /First " + erste + " 0 R >>");
        return k.katalogZusatz("/Outlines " + w + " 0 R");
    }

    @Test
    void dieGliederungHatHoechstensFuenfzigEbenen_dieEinundfuenfzigsteIstM7() {
        assertEquals(50, bericht(gliederungTief(50), "50 Ebenen").lesezeichen());
        sollwert("M-7", lauf(gliederungTief(51).bytes(), 30, "51 Ebenen"), "51 Ebenen");
    }

    private static PdfBaukasten felderTief(int ebenen) {
        PdfBaukasten k = mitText();
        int erste = k.naechsteNr();
        for (int i = 0; i < ebenen; i++) {
            k.objekt("<< /FT /Tx /T (f) " + (i < ebenen - 1 ? "/Kids [" + (erste + i + 1) + " 0 R]" : "") + " >>");
        }
        return k.katalogZusatz("/AcroForm << /Fields [" + erste + " 0 R] >>");
    }

    @Test
    void derFeldbaumHatHoechstensFuenfzigEbenen_dieEinundfuenfzigsteIstM7() {
        Dateibericht.Pdf b = bericht(felderTief(50), "50 Ebenen");
        assertEquals(1, b.formularfelder(), "nur der Endknoten ist ein Feld");
        sollwert("M-7", lauf(felderTief(51).bytes(), 30, "51 Ebenen"), "51 Ebenen");
    }

    // ------------------------------------------------------------------------------------------------ Felder, Namen

    @Test
    void einFeldErbtDenWertDesElternknotens_einWidgetOhneNamenIstKeinFeld() {
        PdfBaukasten k = mitText();
        int a = k.naechsteNr();
        k.objekt("<< /T (eltern) /V (x) /Kids [" + (a + 1) + " 0 R " + (a + 2) + " 0 R " + (a + 3) + " 0 R] >>");
        k.objekt("<< /FT /Tx /T (kind) >>");
        k.objekt("<< /FT /Tx /T (zweites) /V (y) >>");
        k.objekt("<< /Subtype /Widget /Rect [0 0 1 1] >>"); // ein Kind ohne Namen: nur ein Widget
        int b = k.naechsteNr();
        k.objekt("<< /FT /Tx /T (leer) /V () >>");
        k.katalogZusatz("/AcroForm << /Fields [" + a + " 0 R " + b + " 0 R] >>");
        Dateibericht.Pdf p = bericht(k, "Vererbung");
        assertEquals(3, p.formularfelder(), "kind, zweites und leer");
        assertEquals(2, p.ausgefuellteFelder(), "kind (geerbt) und zweites; ein leerer Wert ist nicht ausgefuellt");
        assertTrue(p.rueckfrageNoetig());
    }

    @Test
    void derNamensbaumZaehltDiePaareUeberAlleKnoten() {
        PdfBaukasten k = mitText();
        int a = k.naechsteNr();
        k.objekt("<< /Kids [" + (a + 1) + " 0 R " + (a + 2) + " 0 R] >>");
        k.objekt("<< /Names [(a) 1 0 R (b) 1 0 R] >>");
        k.objekt("<< /Names [(c) 1 0 R] >>");
        k.katalogZusatz("/Names << /EmbeddedFiles " + a + " 0 R >>");
        assertEquals(3, bericht(k, "Namensbaum").anhaenge());
    }

    @Test
    void dieEbenenWerdenAusDerListeDerGruppenGezaehlt() {
        PdfBaukasten k = mitText();
        k.ebene("Eins", true);
        k.ebene("Zwei", false);
        k.ebene("Drei", true);
        assertEquals(3, bericht(k, "Ebenen").ebenen());
    }

    // ------------------------------------------------------------------------------------------------ Anmerkungen

    @Test
    void ein_AnnotsDasKeinFeldIstIstM7_einNullWertIstKeineAnmerkung() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Text").seitenZusatz("/Annots 5");
        sollwert("M-7", lauf(k.bytes(), 30, "Annots keine Liste"), "Annots keine Liste");
        PdfBaukasten leer = PdfBaukasten.neu();
        leer.seite().zeile(50, 700, 12, "Text").seitenZusatz("/Annots null");
        assertNull(lauf(leer.bytes(), 30, "Annots null"));
        assertEquals(0, bericht(leer, "Annots null").kommentare());
    }

    @Test
    void eineAnmerkungOhneWoerterbuchWirdUebersprungen_dieSeiteBleibtOhneAnmerkung() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 700, 12, "Text").seitenZusatz("/Annots [null 5 (x)]");
        Dateibericht.Pdf b = bericht(k, "Annots ohne Woerterbuch");
        assertEquals(0, b.kommentare());
        assertEquals(0, b.links());
    }

    // ------------------------------------------------------------------------------------------------ Knoten

    @Test
    void jederKnotenZaehltGegenDieHoechstzahlDerObjekte_dieHunderttausendersteIstM10() {
        PdfZahlen z = new PdfZahlen(new PdfBudget.Takt(Frist.ab(60_000_000_000L), () -> { }));
        for (int i = 0; i < PdfVorpruefung.MAX_OBJEKTE; i++) {
            z.knoten();
        }
        PdfLeser.Abbruch a = assertThrows(PdfLeser.Abbruch.class, z::knoten);
        assertEquals(Ablehnung.ARCHIVGRENZEN, a.ablehnung().grund());
        assertEquals(100_000, PdfVorpruefung.MAX_OBJEKTE);
    }

    @Test
    void dieAnmerkungenWerdenNachUntertypEingeordnet() {
        PdfZahlen z = new PdfZahlen(new PdfBudget.Takt(Frist.ab(60_000_000_000L), () -> { }));
        for (String untertyp : new String[] {"Link", "Text", "FreeText", "Stamp", "Highlight", "Widget", "Popup",
                "FileAttachment", null}) {
            z.anmerkung(untertyp);
        }
        assertEquals(1, z.links);
        assertEquals(1, z.anhaenge);
        assertEquals(5, z.kommentare, "Text, FreeText, Stamp, Highlight und eine Anmerkung ohne Untertyp");
        assertTrue(z.toString().startsWith("PdfZahlen["));
    }

    @Test
    void einBildInEinemFormularUndEinInlineBildWerdenGezaehlt_dieFormularInhalteZaehlenAlsVorgang() {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        int f = k.formular("/XObject << /Im1 " + bild + " 0 R >>", PdfBaukasten.cm(50, 50, 0, 0) + " /Im1 Do Q");
        k.seite().zeile(50, 700, 12, "Text").xobjekt("Fm1", f).roh("/Fm1 Do")
                .roh(PdfBaukasten.cm(20, 20, 10, 10) + " BI /W 2 /H 2 /CS /G /BPC 8 ID abcd EI Q");
        Dateibericht.Pdf b = bericht(k, "Formular und Inline-Bild");
        assertEquals(2, b.bilder(), "ein Bild im Formular und ein Inline-Bild");
        assertEquals(0, b.seitenMitGrossemBild());
        // eine Seite, deren einziger Inhalt ein Formular mit einem Rahmen ist, hat keinen Text (M-19)
        PdfBaukasten rahmen = PdfBaukasten.neu();
        int r = rahmen.formular("", "0 0 10 10 re S");
        rahmen.seite().zeile(50, 700, 12, "Text");
        rahmen.seite().xobjekt("Fm1", r).roh("/Fm1 Do");
        sollwert("M-19", lauf(rahmen.bytes(), 30, "Formular mit Rahmen"), "Formular mit Rahmen");
    }

    @Test
    void dieZahlenImBerichtNennenKeinenText() {
        String text = new String(bericht(mitText().gliederung("(geheim)"), "x").toString()
                .getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        assertTrue(!text.contains("geheim") && !text.contains(marke(480)));
    }
}
