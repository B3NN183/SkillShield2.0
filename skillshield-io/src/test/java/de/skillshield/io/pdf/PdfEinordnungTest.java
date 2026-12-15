package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Einordnung ohne Bibliothek (datei-import-pdf T-5, D-19, D-20, N-37; AK-17, AK-19 bis AK-23): Seiten als
 * Zahlen-Records, genau die Faelle der Regel (leer, ohne Text, unlesbar, mit Text), die Reihenfolge M-19 vor M-20 vor
 * M-3, die Zahl in der Meldung, der Bericht und die Endpruefung am fertigen Text (Schicht 3 des Zeichenbudgets, M-5).
 * Die Seiten sind erfundene Zahlen und kurze Platzhalterwoerter; kein Test braucht eine PDF-Datei.
 */
class PdfEinordnungTest {

    /** Eine Seite mit Text: {@code lesbar} lesbare Glyphen, {@code unlesbar} unlesbare, sonst nichts. */
    private static PdfLeser.Seite seite(String text, int lesbar, int unlesbar, int vorgaenge, int bilder, int grosse,
            int anmerkungen) {
        return new PdfLeser.Seite(text, lesbar, unlesbar, lesbar + unlesbar, 0, 0, 0, 0, vorgaenge, bilder, grosse,
                anmerkungen);
    }

    private static PdfLeser.Seite mitText(String text) {
        return seite(text, text.length(), 0, 0, 0, 0, 0);
    }

    private static PdfLeser.Seite leer() {
        return seite("", 0, 0, 0, 0, 0, 0);
    }

    private static PdfLeser.Inhalt inhalt(PdfLeser.Seite... seiten) {
        return new PdfLeser.Inhalt(List.of(seiten), 0, 0, 0, 0, 0, 0, false, 0);
    }

    private static DateiAbgelehnt abgelehnt(PdfLeser.Inhalt i) {
        return assertThrows(DateiAbgelehnt.class, () -> PdfEinordnung.einordnen(i));
    }

    // ------------------------------------------------------------------------------------------ die drei Arten

    @Test
    void eineSeiteIstNurLeer_wennSieKeineGlypheKeinenZeichenvorgangUndKeineAnmerkungHat() {
        assertTrue(PdfEinordnung.leer(leer()));
        assertFalse(PdfEinordnung.leer(seite("", 0, 0, 1, 0, 0, 0)), "ein Zeichenvorgang");
        assertFalse(PdfEinordnung.leer(seite("", 0, 0, 0, 0, 0, 1)), "eine Anmerkung");
        assertFalse(PdfEinordnung.leer(new PdfLeser.Seite("", 0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0)),
                "drei Glyphen aus Leerzeichen");
    }

    @Test
    void eineSeiteOhneTextIstNichtLeerUndHatWederLesbaresNochUnlesbares() {
        assertTrue(PdfEinordnung.ohneText(seite("", 0, 0, 1, 1, 0, 0)), "nur ein Bild");
        assertTrue(PdfEinordnung.ohneText(new PdfLeser.Seite("   ", 0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0)),
                "nur Leerzeichen");
        assertTrue(PdfEinordnung.ohneText(seite("", 0, 0, 0, 0, 0, 2)), "nur Anmerkungen");
        assertFalse(PdfEinordnung.ohneText(leer()));
        assertFalse(PdfEinordnung.ohneText(mitText("Hallo")));
        assertFalse(PdfEinordnung.ohneText(seite("", 0, 4, 0, 0, 0, 0)), "nur Unlesbares ist M-20, nicht M-19");
    }

    @Test
    void eineSeiteIstUnlesbar_beiMehrAlsZehnProzentUnlesbarenGlyphen_dieGrenzeSelbstNicht() {
        assertFalse(PdfEinordnung.unlesbar(seite("x", 90, 10, 0, 0, 0, 0)), "genau 10 Prozent");
        assertTrue(PdfEinordnung.unlesbar(seite("x", 89, 11, 0, 0, 0, 0)), "ueber 10 Prozent");
        assertFalse(PdfEinordnung.unlesbar(seite("x", 5, 0, 0, 0, 0, 0)));
        assertTrue(PdfEinordnung.unlesbar(seite("", 0, 1, 0, 0, 0, 0)), "nur Unlesbares");
        assertFalse(PdfEinordnung.unlesbar(leer()));
        assertTrue(PdfEinordnung.unlesbar(seite("x", Integer.MAX_VALUE, Integer.MAX_VALUE / 5, 0, 0, 0, 0)),
                "kein Ueberlauf bei sehr grossen Zahlen");
    }

    // ------------------------------------------------------------------------------------------ die Reihenfolge

    @Test
    void m19KommtVorM20_mitDerZahlDerSeiten() {
        DateiAbgelehnt e = abgelehnt(inhalt(mitText("Text"), seite("", 0, 5, 0, 0, 0, 0), seite("", 0, 0, 1, 1, 0, 0),
                seite("", 0, 0, 1, 0, 0, 0)));
        assertEquals(Ablehnung.SEITEN_OHNE_TEXT, e.grund());
        assertEquals(2, e.zahl(), "zwei Seiten ohne Text");
    }

    @Test
    void m20MitDerZahlDerUnlesbarenSeiten_wennKeineSeiteOhneTextIst() {
        DateiAbgelehnt e = abgelehnt(inhalt(mitText("Text"), seite("x", 8, 2, 0, 0, 0, 0),
                seite("", 0, 3, 0, 0, 0, 0)));
        assertEquals(Ablehnung.TEXT_UNLESBAR, e.grund());
        assertEquals(2, e.zahl());
    }

    @Test
    void m3_wennKeineSeiteOderNurLeereSeitenOderNurLeerraum() {
        assertEquals(Ablehnung.KEIN_TEXT, abgelehnt(inhalt()).grund(), "keine Seite");
        assertEquals(Ablehnung.KEIN_TEXT, abgelehnt(inhalt(leer(), leer())).grund(), "nur leere Seiten");
        assertEquals(Ablehnung.KEIN_TEXT, abgelehnt(inhalt(seite("", 1, 0, 0, 0, 0, 0))).grund(),
                "ein lesbares Zeichen, das die Bereinigung entfernt hat: nur Leerraum");
        assertEquals(0, abgelehnt(inhalt()).zahl());
    }

    @Test
    void eineLeereSeiteZwischenTextseitenIstErlaubt_derBerichtZaehltSie() throws DateiAbgelehnt {
        PdfDatei.Ergebnis r = PdfEinordnung.einordnen(inhalt(mitText("Eins"), leer(), mitText("Zwei")));
        assertEquals("Eins\n\nZwei", r.text());
        assertEquals(3, r.bericht().seiten());
        assertEquals(1, r.bericht().leereSeiten());
        assertEquals("Eins\n\nZwei".length(), r.bericht().zeichen());
    }

    // ------------------------------------------------------------------------------------------ Bericht

    @Test
    void derBerichtSummiertDieZahlenDerSeitenUndNimmtDieZahlenDerDateiUnveraendert() throws DateiAbgelehnt {
        PdfLeser.Seite a = new PdfLeser.Seite("Eins", 4, 0, 4, 2, 1, 1, 0, 3, 2, 1, 1);
        PdfLeser.Seite b = new PdfLeser.Seite("Zwei", 40, 1, 41, 1, 2, 3, 0, 0, 1, 0, 0);
        PdfLeser.Inhalt i = new PdfLeser.Inhalt(List.of(a, b), 2, 3, 4, 2, 1, 2, true, 5);
        de.skillshield.io.Dateibericht.Pdf p = PdfEinordnung.einordnen(i).bericht();
        assertEquals(2, p.seiten());
        assertEquals(0, p.leereSeiten());
        assertEquals(1, p.seitenMitGrossemBild(), "nur Seite a hat ein grosses Bild");
        assertEquals(3, p.bilder());
        assertEquals(2, p.links());
        assertEquals(3, p.kommentare());
        assertEquals(4, p.formularfelder());
        assertEquals(2, p.ausgefuellteFelder());
        assertEquals(1, p.anhaenge());
        assertEquals(2, p.ebenen());
        assertTrue(p.javaScript());
        assertEquals(5, p.lesezeichen());
        assertEquals(3, p.aufgeloesteZeichen());
        assertEquals(4, p.entfernteZeichen());
        assertEquals(1, p.unlesbareZeichen());
        assertEquals(3, p.zeilenMitTrennstrich());
        assertTrue(p.rueckfrageNoetig());
    }

    @Test
    void ergebnisUndBerichtNennenKeinenText() throws DateiAbgelehnt {
        PdfDatei.Ergebnis r = PdfEinordnung.einordnen(inhalt(mitText("Geheimer Satz")));
        assertFalse(r.toString().contains("Geheimer"));
        assertFalse(r.bericht().toString().contains("Geheimer"));
    }

    // ------------------------------------------------------------------------------------------ Schicht 3

    @Test
    void schicht3_dieEndpruefungAmFertigenText_genauDieGrenzeWirdGeladen_einZeichenDarueberIstM5()
            throws DateiAbgelehnt {
        String genau = "a".repeat(Dateien.MAX_ZEICHEN);
        assertEquals(Dateien.MAX_ZEICHEN, PdfEinordnung.einordnen(inhalt(mitText(genau))).text().length());
        DateiAbgelehnt e = abgelehnt(inhalt(mitText(genau + "a")));
        assertEquals(Ablehnung.ZU_LANG, e.grund());
        // der Trenner zaehlt mit: zwei Seiten, 500 000 und 499 999 Zeichen, ergeben genau 1 000 001
        DateiAbgelehnt zwei = abgelehnt(inhalt(mitText("a".repeat(500_000)), mitText("a".repeat(499_999))));
        assertEquals(Ablehnung.ZU_LANG, zwei.grund());
        assertEquals(Dateien.MAX_ZEICHEN, PdfEinordnung.einordnen(inhalt(mitText("a".repeat(500_000)),
                mitText("a".repeat(499_998)))).text().length());
    }
}
