package de.skillshield.core.recognizer.telefon;

import java.util.List;

/**
 * Die zwei geschlossenen Listen der Kontextwoerter (Anforderung D-4 und D-5, Plan telefonnummern-erkennung, Kapitel
 * 1.3) und der Abgleich an einer Position. Die Klasse hat keinen Zustand, liefert nur Zahlen und Arten (nie Text) und
 * verwendet keinen regulaeren Ausdruck.
 *
 * <p><b>Abgleich.</b> Aufgerufen wird nur an einem Wortanfang (davor kein Wortzeichen, das prueft der Aufrufer). An
 * einer Position werden alle Eintraege beider Listen verglichen (feste Zahl, jeder hoechstens 16 Zeichen); der laengste
 * Eintrag, der passt und dessen Wortende stimmt, gewinnt ({@code Tel.-Nr.} vor {@code Tel.} vor {@code Tel},
 * {@code Rueckruf unter} vor {@code Rueckruf}, {@code Mobile} vor {@code Mobil}). Das Wortende stimmt, wenn hinter dem
 * Eintrag kein Wortzeichen ({@link TelefonZeichen#istWortzeichen(int)}, auch kein {@code _}) steht; deshalb sind
 * {@code Telefonanlage}, {@code Faxgeraet}, {@code Mobilitaet}, {@code Handyvertrag}, {@code Telefonie} und
 * {@code Nebenstellenanlage} keine Treffer. Der Vergleich faltet nur {@code A-Z} und den Umlaut U+00DC (P-5, kein
 * {@code toLowerCase}, keine Locale); ein Leerzeichen im Eintrag steht fuer ein oder mehr Leerzeichen oder Tabulatoren
 * derselben Zeile.
 *
 * <p><b>Luecke bis zur Nummer.</b> Zwischen Kontextwort und Nummer stehen nur Leerzeichen (auch geschuetzte) und
 * Tabulatoren, hoechstens ein {@code :} oder {@code =} an beliebiger Stelle der Luecke, kein Zeilenumbruch.
 * Hinter einem Wort der Liste D-5 darf direkt vor der ersten Ziffer ein einzelnes {@code -} stehen; es gehoert
 * nicht zum Fund.
 *
 * <p><b>Aufwand.</b> Je Wortanfang eine feste Zahl Vergleiche; die Luecke wird einmal gelesen und vom Aufrufer
 * uebersprungen. Zurueckgelesen wird nichts.
 */
final class Kontextwoerter {

    /** Art des Kontextwortes: Liste D-4 (Telefon) oder Liste D-5 (Durchwahl). */
    enum Art { TELEFON, DURCHWAHL }

    /**
     * Ergebnis des Abgleichs, nur Zahlen und Art.
     *
     * @param ende Ende des Kontextwortes im Text (exklusiv)
     * @param art  die Liste, aus der der Eintrag stammt
     */
    record Treffer(int ende, Art art) {
    }

    private static final char UE = (char) 0xFC;

    /**
     * Liste D-4 (geschlossen, pflegbar), kleingeschrieben: die 27 Eintraege der Anforderung und die Stichwoerter
     * {@code fax-nr.} und {@code mobil-nr.} (Nachtrag zu T-1, G-17). Hinter einem Eintrag gelten 6 bis 17 Ziffern und
     * die Quelle {@code telefon-kontext}.
     */
    private static final List<String> TELEFON_WOERTER = List.of("tel", "tel.", "tel.-nr.", "tel.nr.", "tel./fax",
            "tel/fax", "telefon", "telefonnummer", "telefonnr.", "rufnummer", "rufnr.", "fax", "telefax", "faxnummer",
            "faxnr.", "mobil", "mobilnummer", "mobilnr.", "mobiltelefon", "handy", "handynummer", "r" + UE + "ckruf",
            "r" + UE + "ckrufnummer", "r" + UE + "ckruf unter", "erreichbar unter", "phone", "mobile", "fax-nr.",
            "mobil-nr.");

    /**
     * Liste D-5 (geschlossen, pflegbar), kleingeschrieben. Hinter einem Eintrag gelten 3 bis 17 Ziffern und die Quelle
     * {@code telefon-durchwahl}.
     */
    private static final List<String> DURCHWAHL_WOERTER = List.of("durchwahl", "durchwahl-nr.", "nebenstelle");

    private Kontextwoerter() {
    }

    /**
     * Der laengste Eintrag, der an {@code pos} beginnt und dessen Wortende stimmt.
     *
     * @param text der Text, nicht {@code null}
     * @param pos  Position eines Wortanfangs im Text
     * @return Ende und Art des Treffers oder {@code null}
     */
    static Treffer laengster(String text, int pos) {
        int beste = 0;
        Art art = Art.TELEFON;
        for (String eintrag : TELEFON_WOERTER) {
            int laenge = passt(text, pos, eintrag);
            if (laenge > beste) {
                beste = laenge;
                art = Art.TELEFON;
            }
        }
        for (String eintrag : DURCHWAHL_WOERTER) {
            int laenge = passt(text, pos, eintrag);
            if (laenge > beste) {
                beste = laenge;
                art = Art.DURCHWAHL;
            }
        }
        return beste == 0 ? null : new Treffer(pos + beste, art);
    }

    /**
     * Ende der Luecke hinter einem Kontextwort: Leerzeichen und Tabulatoren, hoechstens ein {@code :} oder {@code =};
     * bei {@link Art#DURCHWAHL} dahinter ein einzelnes {@code -}, wenn direkt eine Ziffer folgt.
     *
     * @param text der Text, nicht {@code null}
     * @param ende Ende des Kontextwortes
     * @param art  die Art des Kontextwortes
     * @return die Position, an der eine Nummer beginnen kann (oder etwas anderes steht)
     */
    static int hinterLuecke(String text, int ende, Art art) {
        int n = text.length();
        int i = ende;
        boolean zeichen = false;
        while (i < n) {
            char c = text.charAt(i);
            if (TelefonZeichen.istLeerzeichen(c) || c == '\t') {
                i++;
            } else if (!zeichen && (c == ':' || c == '=')) {
                zeichen = true;
                i++;
            } else {
                break;
            }
        }
        if (art == Art.DURCHWAHL && i + 1 < n && text.charAt(i) == '-'
                && TelefonZeichen.istAsciiZiffer(text.charAt(i + 1))) {
            i++;
        }
        return i;
    }

    /** Laenge des Treffers von {@code eintrag} an {@code pos} (mit Wortende) oder {@code -1}. */
    private static int passt(String text, int pos, String eintrag) {
        int n = text.length();
        int i = pos;
        for (int k = 0; k < eintrag.length(); k++) {
            char e = eintrag.charAt(k);
            if (e == ' ') {
                int s = i;
                while (i < n && (TelefonZeichen.istLeerzeichen(text.charAt(i)) || text.charAt(i) == '\t')) {
                    i++;
                }
                if (i == s) {
                    return -1;
                }
            } else {
                if (i >= n || !TelefonZeichen.gleichOhneGross(text.charAt(i), e)) {
                    return -1;
                }
                i++;
            }
        }
        if (i < n && TelefonZeichen.istWortzeichen(text.codePointAt(i))) {
            return -1;
        }
        return i - pos;
    }
}
