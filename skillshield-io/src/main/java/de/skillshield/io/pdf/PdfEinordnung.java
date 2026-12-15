package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import java.util.List;

/**
 * Die Einordnung der gelesenen Seiten und der Bericht (datei-import-pdf D-19, D-20, N-37; AK-17, AK-19 bis AK-23,
 * AK-27; Grenzen G-66, G-76 bis G-78): aus dem Ergebnis des Lesers wird der Text der Datei oder eine Ablehnung. Ohne
 * Bibliothek, rein und linear; kein Text steht in einer Ausnahme oder Textdarstellung.
 *
 * <p>Eine Seite ist <b>leer</b>, wenn sie keine Glyphe, keinen Zeichenvorgang und keine Anmerkung hat. Eine <b>Seite
 * ohne Text</b> ist nicht leer und hat weder ein lesbares Nicht-Leerraum-Zeichen noch eine unlesbare Glyphe (gescannt,
 * nur ein Bild, nur ein Rahmen, nur Leerzeichen, nur eine Anmerkung). Eine <b>unlesbare Seite</b> hat mehr als 10
 * Prozent unlesbare Glyphen (unlesbar mal 10 groesser als lesbar plus unlesbar). Reihenfolge der Ablehnung: M-19 (mit
 * Zahl der Seiten) vor M-20 (mit Zahl), danach keine Seite oder nur leere Seiten M-3, dann mehr als {@code
 * MAX_ZEICHEN} Zeichen M-5 (Endpruefung am fertigen Text, dritte Schicht des Zeichenbudgets) und nur Leerraum M-3.
 */
final class PdfEinordnung {

    private PdfEinordnung() { }

    /** Ob die Seite leer ist: keine Glyphe, kein Zeichenvorgang, keine Anmerkung (D-19). */
    static boolean leer(PdfLeser.Seite s) {
        return s.glyphen() == 0 && s.zeichenvorgaenge() == 0 && s.anmerkungen() == 0;
    }

    /** Ob die Seite ohne Text und nicht leer ist (M-19). */
    static boolean ohneText(PdfLeser.Seite s) {
        return !leer(s) && s.lesbarNichtLeer() == 0 && s.unlesbar() == 0;
    }

    /** Ob der Text der Seite unlesbar ist: mehr als 10 Prozent der Glyphen ohne Zuordnung (M-20). */
    static boolean unlesbar(PdfLeser.Seite s) {
        return (long) s.unlesbar() * 10 > (long) s.lesbarNichtLeer() + s.unlesbar();
    }

    /**
     * Ordnet das Gelesene ein.
     *
     * @return der Text (Seiten mit Text, durch eine Leerzeile getrennt) und die Zahlen des Berichts
     * @throws DateiAbgelehnt M-19, M-20, M-3 oder M-5
     */
    static PdfDatei.Ergebnis einordnen(PdfLeser.Inhalt inhalt) throws DateiAbgelehnt {
        List<PdfLeser.Seite> seiten = inhalt.seiten();
        int leere = 0;
        int ohneText = 0;
        int unlesbar = 0;
        int grosse = 0;
        int bilder = 0;
        int aufgeloest = 0;
        int entfernt = 0;
        int unlesbareZeichen = 0;
        int trennstrich = 0;
        for (PdfLeser.Seite s : seiten) {
            leere += leer(s) ? 1 : 0;
            ohneText += ohneText(s) ? 1 : 0;
            unlesbar += unlesbar(s) ? 1 : 0;
            grosse += s.grosseBilder() > 0 ? 1 : 0;
            bilder += s.bilder();
            aufgeloest += s.aufgeloest();
            entfernt += s.entfernt();
            unlesbareZeichen += s.unlesbar();
            trennstrich += s.trennstrichZeilen();
        }
        if (ohneText > 0) {
            throw new DateiAbgelehnt(Ablehnung.SEITEN_OHNE_TEXT, ohneText);
        }
        if (unlesbar > 0) {
            throw new DateiAbgelehnt(Ablehnung.TEXT_UNLESBAR, unlesbar);
        }
        if (seiten.isEmpty() || leere == seiten.size()) {
            throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
        }
        String text = PdfBereinigung.verbinden(seiten.stream().map(PdfLeser.Seite::text).toList());
        if (text.length() > Dateien.MAX_ZEICHEN) {
            throw new DateiAbgelehnt(Ablehnung.ZU_LANG);
        }
        if (text.codePoints().allMatch(PdfBereinigung::istLeerraum)) {
            throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
        }
        return new PdfDatei.Ergebnis(text, new Dateibericht.Pdf(seiten.size(), text.length(), leere, grosse, bilder,
                inhalt.links(), inhalt.kommentare(), inhalt.felder(), inhalt.ausgefuellt(), inhalt.anhaenge(),
                inhalt.ebenen(), inhalt.javaScript(), inhalt.lesezeichen(), aufgeloest, entfernt, unlesbareZeichen,
                trennstrich));
    }
}
