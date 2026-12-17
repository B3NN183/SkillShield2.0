package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateien;
import de.skillshield.io.Texterkennung;

/**
 * Die Einordnung des erkannten Textes eines Bildes und der Bericht (datei-import-screenshots D-10, D-25, AK-19 bis
 * AK-28; Grenzen G-72, G-73, G-74). Rein und ohne Bibliothek. Der Text wird mit {@link BildBereinigung} bereinigt;
 * kein Wort wird verkuerzt, ersetzt oder entfernt, weil es unsicher ist, und nichts wird nachkorrigiert (D-8, D-10).
 *
 * <p>Reihenfolge der Entscheidung (D-25): ist der bereinigte Text laenger als {@link Dateien#MAX_ZEICHEN}, M-5; besteht
 * er nur aus Leerraum, M-3; sind es mindestens {@link #MIN_WOERTER_FUER_ANTEIL} Woerter und ist mehr als die Haelfte
 * unsicher, M-26 (Zahl der unsicheren und aller Woerter in der Ablehnung). Ein Wort ist unsicher, wenn seine Sicherheit
 * unter {@link #SICHER_AB} liegt; die Texterkennung liefert die Sicherheit schon abgerundet (N-87), 59,9 ist also 59
 * und unsicher. Eine Zeile des Berichts ist eine Zeile des bereinigten Textes mit mindestens einem Zeichen, das kein
 * Leerraum ist. Die Zeilen mit unsicheren Woertern sind die verschiedenen Zeilennummern der Woerter ({@code
 * wortZeile}) mit mindestens einem unsicheren Wort.
 */
final class BildEinordnung {

    /** Sicherheit, ab der ein Wort sicher gilt (D-10, G-74). */
    static final int SICHER_AB = 60;
    /** Kleinste Zahl Woerter, ab der die Ablehnung nach dem Anteil gilt (D-10). */
    static final int MIN_WOERTER_FUER_ANTEIL = 10;

    private BildEinordnung() { }

    /**
     * Ordnet das Ergebnis der Texterkennung ein.
     *
     * @param roh das Ergebnis der Texterkennung
     * @param k das Kernbild (nur die Masse gehen in den Bericht)
     * @return der bereinigte Text und der Bericht
     * @throws DateiAbgelehnt M-5, M-3 oder M-26
     */
    static BildDatei.Ergebnis einordnen(Texterkennung.Ergebnis roh, Kernbild k) throws DateiAbgelehnt {
        BildBereinigung.Ergebnis bereinigt = BildBereinigung.bereinigen(roh.text());
        String text = bereinigt.text();
        if (text.length() > Dateien.MAX_ZEICHEN) {
            throw new DateiAbgelehnt(Ablehnung.ZU_LANG);
        }
        if (text.codePoints().allMatch(BildBereinigung::istLeerraum)) {
            throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
        }
        int woerter = roh.wortSicherheit().length;
        int unsicher = 0;
        int zeilenMitUnsicheren = 0;
        int letzteUnsichereZeile = Integer.MIN_VALUE;
        for (int i = 0; i < woerter; i++) {
            if (roh.wortSicherheit()[i] < SICHER_AB) {
                unsicher++;
                if (roh.wortZeile()[i] != letzteUnsichereZeile) {
                    zeilenMitUnsicheren++;
                    letzteUnsichereZeile = roh.wortZeile()[i];
                }
            }
        }
        if (woerter >= MIN_WOERTER_FUER_ANTEIL && (long) unsicher * 2 > woerter) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_SICHER_LESBAR, unsicher, woerter);
        }
        Dateibericht.Bild bericht = new Dateibericht.Bild(k.breite(), k.hoehe(), nichtLeereZeilen(text), woerter,
                unsicher, zeilenMitUnsicheren, BildBereinigung.zeilenMitTrennstrich(roh.text()),
                bereinigt.aufgeloest(), bereinigt.entfernt());
        return new BildDatei.Ergebnis(text, bericht);
    }

    /** Die Zahl der Zeilen mit mindestens einem Zeichen, das kein Leerraum ist. */
    private static int nichtLeereZeilen(String text) {
        int zahl = 0;
        boolean inhalt = false;
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (c == '\n') {
                zahl += inhalt ? 1 : 0;
                inhalt = false;
            } else if (!BildBereinigung.istLeerraum(c)) {
                inhalt = true;
            }
        }
        return zahl + (inhalt ? 1 : 0);
    }
}
