package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Der Lexer der Vorpruefung (datei-import-pdf D-15.3, ISO 32000-1 Kap. 7.2 und 7.3): Leerraum, Trenner, Kommentar,
 * Zahl, Name mit {@code #xx}, Zeichenfolge mit Klammern und Escapes, Hex-Zeichenfolge, Feld, Woerterbuch,
 * Verweis {@code n g R}, {@code true}, {@code false}, {@code null}. Linear und ohne regulaeren Ausdruck; jedes Byte
 * wird hoechstens zweimal betrachtet (die Vorausschau auf einen Verweis liest hoechstens zwei Zahlen). Die
 * Verschachtelung ist durch {@code maxTiefe} begrenzt (G-71, M-7), die Rekursion damit ebenfalls.
 *
 * <p>Gespeichert werden nur Werte unter den Schluesseln aus {@link #SCHLUESSEL} (und Zahlen, Namen, Felder auf der
 * obersten Ebene); alles andere wird nur geprueft und verworfen. Das haelt den Speicher unabhaengig von der Breite
 * einer Datei und verhindert, dass ein riesiges Woerterbuch Platz belegt. Ein Schluessel aus der Liste darf in einem
 * Woerterbuch nur einmal stehen (zwei Leser koennten sonst verschiedene Werte nehmen): sonst M-7. Ein Feld behaelt
 * hoechstens {@link #MAX_FELD} Elemente, die Zahl der Elemente zaehlt es ganz. Jeder Fehler ist M-7 ohne Text.
 */
final class PdfLexer {

    /** Die Schluessel, deren Werte gespeichert werden (alles, was die Vorpruefung auswertet). */
    static final Set<String> SCHLUESSEL = Set.of("Encrypt", "Type", "Subtype", "Filter", "F", "FFilter",
            "FDecodeParms", "Length", "DecodeParms", "N", "First", "W", "Index", "Size", "Prev", "XRefStm",
            "Predictor", "Columns", "Colors", "BitsPerComponent", "DP");

    /** Hoechste Zahl der gespeicherten Elemente eines Feldes. */
    static final int MAX_FELD = 4096;

    private static final int MAX_NAME = 4096;
    private static final int MAX_ZAHL = 64;
    private static final int MAX_GANZ_STELLEN = 18;

    /** Ein gelesener Wert. Die Ausgabe von {@code toString()} nennt nur die Art, nie einen Inhalt. */
    static final class Wert {

        /** Die Arten. {@code ANDERES} ist ein geprueftes, aber nicht gespeichertes Stueck. */
        enum Art { GANZ, REELL, NAME, TEXT, FELD, WOERTERBUCH, VERWEIS, LOGISCH, NULL, ANDERES }

        static final Wert ANDERES = new Wert(Art.ANDERES, 0, null, null, 0, null);
        static final Wert TEXT = new Wert(Art.TEXT, 0, null, null, 0, null);
        static final Wert NULL = new Wert(Art.NULL, 0, null, null, 0, null);
        static final Wert LOGISCH = new Wert(Art.LOGISCH, 0, null, null, 0, null);
        static final Wert REELL = new Wert(Art.REELL, 0, null, null, 0, null);

        final Art art;
        /** Bei {@code GANZ} der Wert, bei {@code VERWEIS} die Nummer, bei {@code FELD} die ganze Elementzahl. */
        final long zahl;
        /** Bei {@code NAME} der Name (nach Aufloesen von {@code #xx}). */
        final String name;
        /** Die gespeicherten Elemente eines Feldes (hoechstens {@link PdfLexer#MAX_FELD}). */
        final List<Wert> feld;
        /** Bei {@code VERWEIS} die Generation. */
        final int gen;
        private final Map<String, Wert> woerterbuch;

        private Wert(Art art, long zahl, String name, List<Wert> feld, int gen, Map<String, Wert> woerterbuch) {
            this.art = art;
            this.zahl = zahl;
            this.name = name;
            this.feld = feld;
            this.gen = gen;
            this.woerterbuch = woerterbuch;
        }

        static Wert ganz(long wert) {
            return new Wert(Art.GANZ, wert, null, null, 0, null);
        }

        static Wert name(String name) {
            return new Wert(Art.NAME, 0, name, null, 0, null);
        }

        static Wert verweis(long nr, int gen) {
            return new Wert(Art.VERWEIS, nr, null, null, gen, null);
        }

        static Wert feld(List<Wert> elemente, int groesse) {
            return new Wert(Art.FELD, groesse, null, elemente, 0, null);
        }

        static Wert woerterbuch(Map<String, Wert> eintraege) {
            return new Wert(Art.WOERTERBUCH, 0, null, null, 0, eintraege);
        }

        /** Der Wert unter dem Schluessel oder {@code null}; nur fuer ein Woerterbuch. */
        Wert get(String schluessel) {
            return woerterbuch == null ? null : woerterbuch.get(schluessel);
        }

        boolean istWoerterbuch() {
            return art == Art.WOERTERBUCH;
        }

        boolean istName(String erwartet) {
            return art == Art.NAME && name.equals(erwartet);
        }

        @Override
        public String toString() {
            return "Wert[" + art + "]";
        }
    }

    private final byte[] b;
    private final int ende;
    private final int maxTiefe;
    private final Frist frist;
    private int pos;
    private int schritte;

    /** Ein Lexer ueber {@code b[von, ende)}; {@code frist} wird alle 256 Zeichen geprueft. */
    PdfLexer(byte[] b, int von, int ende, int maxTiefe, Frist frist) {
        this.b = b;
        this.pos = von;
        this.ende = ende;
        this.maxTiefe = maxTiefe;
        this.frist = frist;
    }

    int pos() {
        return pos;
    }

    void setzePos(int neu) {
        pos = neu;
    }

    /** Das Byte an der Stelle oder -1 am Ende; ohne Weiterschalten. */
    int peek() {
        return pos < ende ? b[pos] & 0xFF : -1;
    }

    static boolean istLeerraum(int c) {
        return c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32;
    }

    static boolean istTrenner(int c) {
        return c == '(' || c == ')' || c == '<' || c == '>' || c == '[' || c == ']' || c == '{' || c == '}'
                || c == '/' || c == '%';
    }

    static boolean istRegulaer(int c) {
        return c >= 0 && !istLeerraum(c) && !istTrenner(c);
    }

    static boolean istZiffer(int c) {
        return c >= '0' && c <= '9';
    }

    private static DateiAbgelehnt ungueltig() {
        return new DateiAbgelehnt(Ablehnung.UNGUELTIG);
    }

    private void takt() {
        if ((++schritte & 0xFF) == 0) {
            frist.pruefen();
        }
    }

    /** Ueberspringt Leerraum, nicht aber Kommentare. */
    void nurLeerraum() {
        while (pos < ende && istLeerraum(b[pos] & 0xFF)) {
            pos++;
        }
    }

    /** Ueberspringt Leerraum und Kommentare (ein Kommentar reicht bis zum Zeilenende). */
    void leerraum() {
        while (pos < ende) {
            int c = b[pos] & 0xFF;
            if (istLeerraum(c)) {
                pos++;
            } else if (c == '%') {
                while (pos < ende && b[pos] != '\n' && b[pos] != '\r') {
                    pos++;
                }
                takt();
            } else {
                return;
            }
        }
    }

    /** Liest eine Folge regulaerer Zeichen (hoechstens 64) als Schluesselwort; leer, wenn keine folgt. */
    String schluesselwort() throws DateiAbgelehnt {
        int von = pos;
        while (pos < ende && istRegulaer(b[pos] & 0xFF)) {
            pos++;
            if (pos - von > MAX_ZAHL) {
                throw ungueltig();
            }
        }
        return new String(b, von, pos - von, StandardCharsets.ISO_8859_1);
    }

    /** Liest eine vorzeichenlose Ganzzahl aus hoechstens 18 Ziffern (ab der aktuellen Stelle). */
    long ganzzahl() throws DateiAbgelehnt {
        int von = pos;
        long wert = 0;
        while (pos < ende && istZiffer(b[pos] & 0xFF)) {
            wert = wert * 10 + (b[pos] - '0');
            pos++;
            if (pos - von > MAX_GANZ_STELLEN) {
                throw ungueltig();
            }
        }
        if (pos == von) {
            throw ungueltig();
        }
        return wert;
    }

    /** Liest einen Wert; gespeichert wird, soweit {@code speichern} gilt (sonst {@link Wert#ANDERES}). */
    Wert wert(boolean speichern) throws DateiAbgelehnt {
        return lies(0, speichern);
    }

    private Wert lies(int tiefe, boolean speichern) throws DateiAbgelehnt {
        takt();
        leerraum();
        int c = peek();
        if (c < 0) {
            throw ungueltig();
        }
        switch (c) {
            case '<':
                if (pos + 1 < ende && b[pos + 1] == '<') {
                    pos += 2;
                    return woerterbuch(tiefe + 1, speichern);
                }
                hexText();
                return speichern ? Wert.TEXT : Wert.ANDERES;
            case '(':
                text();
                return speichern ? Wert.TEXT : Wert.ANDERES;
            case '[':
                pos++;
                return feld(tiefe + 1, speichern);
            case '/':
                String n = name();
                return speichern ? Wert.name(n) : Wert.ANDERES;
            default:
                break;
        }
        if (c == '+' || c == '-' || c == '.' || istZiffer(c)) {
            return zahl(speichern);
        }
        String wort = schluesselwort();
        switch (wort) {
            case "true", "false":
                return speichern ? Wert.LOGISCH : Wert.ANDERES;
            case "null":
                return speichern ? Wert.NULL : Wert.ANDERES;
            default:
                throw ungueltig();
        }
    }

    private Wert feld(int tiefe, boolean speichern) throws DateiAbgelehnt {
        if (tiefe > maxTiefe) {
            throw ungueltig();
        }
        List<Wert> elemente = speichern ? new ArrayList<>() : null;
        int groesse = 0;
        while (true) {
            leerraum();
            int c = peek();
            if (c < 0) {
                throw ungueltig();
            }
            if (c == ']') {
                pos++;
                return speichern ? Wert.feld(elemente, groesse) : Wert.ANDERES;
            }
            boolean behalten = speichern && groesse < MAX_FELD;
            Wert w = lies(tiefe, behalten);
            if (behalten) {
                elemente.add(w);
            }
            groesse++;
        }
    }

    private Wert woerterbuch(int tiefe, boolean speichern) throws DateiAbgelehnt {
        if (tiefe > maxTiefe) {
            throw ungueltig();
        }
        Map<String, Wert> eintraege = speichern ? new HashMap<>() : null;
        while (true) {
            leerraum();
            int c = peek();
            if (c < 0) {
                throw ungueltig();
            }
            if (c == '>') {
                if (pos + 1 < ende && b[pos + 1] == '>') {
                    pos += 2;
                    return speichern ? Wert.woerterbuch(eintraege) : Wert.ANDERES;
                }
                throw ungueltig();
            }
            if (c != '/') {
                throw ungueltig();
            }
            String schluessel = name();
            boolean behalten = speichern && SCHLUESSEL.contains(schluessel);
            Wert w = lies(tiefe, behalten);
            if (behalten && eintraege.put(schluessel, w) != null) {
                throw ungueltig();
            }
        }
    }

    /** Liest einen Namen ab dem Schraegstrich; {@code #xx} wird aufgeloest, ein kaputtes {@code #} ist M-7. */
    private String name() throws DateiAbgelehnt {
        pos++;
        StringBuilder sb = new StringBuilder();
        while (pos < ende && istRegulaer(b[pos] & 0xFF)) {
            int c = b[pos] & 0xFF;
            if (c == '#') {
                if (pos + 2 >= ende) {
                    throw ungueltig();
                }
                int h1 = hex(b[pos + 1] & 0xFF);
                int h2 = hex(b[pos + 2] & 0xFF);
                if (h1 < 0 || h2 < 0) {
                    throw ungueltig();
                }
                c = h1 * 16 + h2;
                pos += 2;
            }
            sb.append((char) c);
            pos++;
            if (sb.length() > MAX_NAME) {
                throw ungueltig();
            }
        }
        return sb.toString();
    }

    private static int hex(int c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        return -1;
    }

    private void text() throws DateiAbgelehnt {
        pos++;
        int tiefe = 1;
        while (pos < ende) {
            int c = b[pos] & 0xFF;
            pos++;
            if (c == '\\') {
                if (pos >= ende) {
                    throw ungueltig();
                }
                // auch eine maskierte schliessende Klammer laeuft bei der Bibliothek durch die Endepruefung (M-A)
                boolean klammer = b[pos] == ')';
                pos++;
                if (klammer && endetBeiPdfbox()) {
                    throw ungueltig();
                }
            } else if (c == '(') {
                tiefe++;
            } else if (c == ')') {
                tiefe--;
                if (tiefe == 0) {
                    takt();
                    return;
                }
                if (endetBeiPdfbox()) {
                    throw ungueltig();
                }
            }
        }
        throw ungueltig();
    }

    /**
     * Die Bibliothek beendet eine Zeichenfolge mit offenen Klammern vorzeitig, wenn auf eine schliessende Klammer ein
     * Zeilenende und dann {@code /} oder {@code >} folgt; der Lexer zaehlt Klammern streng und saehe dahinter noch
     * Text. Dieser Unterschied versteckt Schluessel (S-1) und wird abgelehnt, auch mit Leerraum nach dem Zeilenende.
     */
    private boolean endetBeiPdfbox() {
        if (pos >= ende || (b[pos] != '\n' && b[pos] != '\r')) {
            return false;
        }
        int q = pos;
        while (q < ende && istLeerraum(b[q] & 0xFF)) {
            q++;
        }
        return q < ende && (b[q] == '/' || b[q] == '>');
    }

    private void hexText() throws DateiAbgelehnt {
        pos++;
        while (pos < ende) {
            int c = b[pos] & 0xFF;
            pos++;
            if (c == '>') {
                takt();
                return;
            }
            if (hex(c) < 0 && !istLeerraum(c)) {
                throw ungueltig();
            }
        }
        throw ungueltig();
    }

    private Wert zahl(boolean speichern) throws DateiAbgelehnt {
        int von = pos;
        boolean vorzeichen = false;
        if (b[pos] == '+' || b[pos] == '-') {
            vorzeichen = true;
            pos++;
        }
        int ziffern = 0;
        boolean punkt = false;
        while (pos < ende) {
            int c = b[pos] & 0xFF;
            if (istZiffer(c)) {
                ziffern++;
            } else if (c == '.' && !punkt) {
                punkt = true;
            } else {
                break;
            }
            pos++;
            if (pos - von > MAX_ZAHL) {
                throw ungueltig();
            }
        }
        if (ziffern == 0 || (pos < ende && istRegulaer(b[pos] & 0xFF))) {
            throw ungueltig();
        }
        if (punkt) {
            return speichern ? Wert.REELL : Wert.ANDERES;
        }
        if (ziffern > MAX_GANZ_STELLEN) {
            throw ungueltig();
        }
        long wert = 0;
        for (int i = vorzeichen ? von + 1 : von; i < pos; i++) {
            wert = wert * 10 + (b[i] - '0');
        }
        if (b[von] == '-') {
            wert = -wert;
        }
        if (!vorzeichen) {
            Wert verweis = verweis(wert, speichern);
            if (verweis != null) {
                return verweis;
            }
        }
        return speichern ? Wert.ganz(wert) : Wert.ANDERES;
    }

    /** Die Vorausschau auf {@code g R} nach einer Ganzzahl; {@code null} und Stelle unveraendert, wenn keiner folgt. */
    private Wert verweis(long nr, boolean speichern) {
        int merke = pos;
        nurLeerraum();
        if (pos > merke && pos < ende && istZiffer(b[pos] & 0xFF)) {
            long gen = 0;
            int von = pos;
            while (pos < ende && istZiffer(b[pos] & 0xFF) && pos - von <= 6) {
                gen = gen * 10 + (b[pos] - '0');
                pos++;
            }
            int nach = pos;
            nurLeerraum();
            if (nach < ende && pos > nach && pos < ende && b[pos] == 'R' && gen <= 65_535 && nr <= Integer.MAX_VALUE
                    && (pos + 1 >= ende || !istRegulaer(b[pos + 1] & 0xFF))) {
                pos++;
                return speichern ? Wert.verweis(nr, (int) gen) : Wert.ANDERES;
            }
        }
        pos = merke;
        return null;
    }
}
