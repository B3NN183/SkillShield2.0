package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Die Zaehlung der Operanden eines Inhaltsstroms ohne Bibliothek (datei-import-pdf T-5; D-16, N-41, N-42; Grenzen
 * G-93 und G-94; Grundsatz N-18, N-37): {@code PDFStreamEngine} sammelt jedes Token mit {@code arguments.add}, bis der
 * naechste Operator kommt, und kennt keine Grenze; ein Strom aus {@code []}, {@code ()} oder Zahlen kostet 2 Byte
 * Eingabe und ein Vielfaches im Speicher. Darum zaehlt diese Klasse, bevor die Bibliothek einen Strom parst:
 * hoechstens {@link #MAX_OPERANDEN} Token zwischen zwei Operatoren, sonst M-10. Gezaehlt wird eher zu viel als zu
 * wenig: jedes Token einschliesslich jeder oeffnenden und schliessenden Klammer ({@code [ ] << >>}), Namen,
 * Zeichenfolgen und Zahlen, verschachtelt ebenso; damit ist auch jedes einzelne Feld und Woerterbuch auf weniger als
 * {@code MAX_OPERANDEN} Eintraege begrenzt. Eine Verschachtelung ueber {@code PdfVorpruefung.MAX_TIEFE} (100) ist M-7,
 * wie im Lexer der Vorpruefung (die Bibliothek wuerde dort mit einem Stapelueberlauf scheitern). Operanden am Ende der
 * Folge ohne Operator zaehlen mit. Mehrere Stroeme einer Seite laufen als eine Folge, wie bei der Bibliothek.
 *
 * <p>Inline-Bilder: das Woerterbuch zwischen {@code BI} und {@code ID} zaehlt wie jedes andere; die Rohdaten zwischen
 * {@code ID} und {@code EI} sind keine Token und werden uebersprungen. {@code EI} gilt dort, wo Leerraum davor und
 * Leerraum oder das Ende danach steht; steht ein solches {@code EI} zufaellig in den Rohdaten, zaehlt der Rest als
 * Text (Woerter, die keine Zahl sind, sind Operatoren und setzen die Zaehlung zurueck). Jedes Byte wird einmal
 * gelesen (linear), die Frist wird alle 4 096 Schritte geprueft. Derselbe einzelne Strom wird nur einmal gezaehlt;
 * insgesamt hoechstens das Vierfache von {@code MAX_STROEME} Byte (M-10). Kein Text steht in einer Ausnahme.
 */
final class PdfOperanden {

    /** Hoechste Zahl Token zwischen zwei Operatoren (M-10). */
    static final int MAX_OPERANDEN = 10_000;

    private static final long MAX_GESAMT = 4L * PdfVorpruefung.MAX_STROEME;

    private final PdfBudget.Takt takt;
    private final Set<Object> gesehen = Collections.newSetFromMap(new IdentityHashMap<>());
    private long gesamt;
    private byte[] daten = new byte[8_192];
    private int laenge;

    PdfOperanden(PdfBudget.Takt takt) {
        this.takt = takt;
    }

    /** Merkt den Strom; {@code false}, wenn er schon gezaehlt wurde (derselbe Strom wird nicht noch einmal gelesen). */
    boolean neu(Object strom) {
        return gesehen.add(strom);
    }

    /** Nimmt {@code n} entpackte Bytes der laufenden Folge auf. */
    void fuettere(byte[] b, int n) {
        gesamt += n;
        if (gesamt > MAX_GESAMT) {
            throw zuViel();
        }
        if (laenge + n > daten.length) {
            daten = Arrays.copyOf(daten, Math.max(daten.length * 2, laenge + n));
        }
        System.arraycopy(b, 0, daten, laenge, n);
        laenge += n;
    }

    /** Das Ende eines Stroms der Folge: die Bibliothek setzt dort Leerraum ein. */
    void trenner() {
        fuettere(new byte[] {' '}, 1);
    }

    private static PdfLeser.Abbruch zuViel() {
        return new PdfLeser.Abbruch(Ablehnung.ARCHIVGRENZEN);
    }

    private static boolean leer(byte c) {
        return c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\f' || c == 0;
    }

    private static boolean trennzeichen(byte c) {
        return c == '(' || c == ')' || c == '<' || c == '>' || c == '[' || c == ']' || c == '{' || c == '}'
                || c == '/' || c == '%';
    }

    /** Zaehlt die Folge und leert den Puffer; mehr als {@link #MAX_OPERANDEN} Token ohne Operator ist M-10. */
    void pruefen() {
        byte[] d = daten;
        int n = laenge;
        laenge = 0;
        int zahl = 0;
        int tiefe = 0;
        int schritte = 0;
        boolean inlineBild = false;
        int i = 0;
        while (i < n) {
            if ((++schritte & 4_095) == 0) {
                takt.schritt();
            }
            byte c = d[i];
            if (leer(c)) {
                i++;
                continue;
            }
            if (c == '%') {
                while (i < n && d[i] != '\n' && d[i] != '\r') {
                    i++;
                }
                continue;
            }
            int ende;
            boolean operand = true;
            if (c == '(') {
                ende = zeichenfolgeEnde(d, i, n);
            } else if (c == '<') {
                if (i + 1 < n && d[i + 1] == '<') {
                    ende = i + 2;
                } else {
                    ende = i + 1;
                    while (ende < n && d[ende] != '>') {
                        ende++;
                    }
                    ende = Math.min(n, ende + 1);
                }
            } else if (c == '>' && i + 1 < n && d[i + 1] == '>') {
                ende = i + 2;
            } else if (trennzeichen(c) && c != '/') {
                ende = i + 1;
            } else {
                ende = i + 1;
                while (ende < n && !leer(d[ende]) && !trennzeichen(d[ende])) {
                    ende++;
                }
                if (c != '/') {
                    operand = zahlOderWert(d, i, ende);
                }
            }
            boolean doppelt = i + 1 < n && d[i + 1] == c;
            if (c == '[' || c == '<' && doppelt) {
                tiefe++;
            } else if (c == ']' || c == '>' && doppelt) {
                tiefe = Math.max(0, tiefe - 1);
            }
            if (tiefe > PdfVorpruefung.MAX_TIEFE) { // wie der Lexer der Vorpruefung: zu tief verschachtelt ist M-7
                throw new PdfLeser.Abbruch(Ablehnung.UNGUELTIG);
            }
            if (operand) {
                if (++zahl > MAX_OPERANDEN) {
                    throw zuViel();
                }
            } else {
                zahl = 0;
                tiefe = 0;
                int laengeWort = ende - i;
                if (laengeWort == 2 && d[i] == 'B' && d[i + 1] == 'I') {
                    inlineBild = true;
                } else if (inlineBild && laengeWort == 2 && d[i] == 'I' && d[i + 1] == 'D') {
                    inlineBild = false;
                    ende = rohdatenEnde(d, Math.min(n, ende + 1), n);
                }
            }
            i = ende;
        }
    }

    /** Das Ende einer Klammer-Zeichenfolge ab {@code von} (verschachtelte Klammern, Rueckwaertsschraegstrich). */
    private static int zeichenfolgeEnde(byte[] d, int von, int n) {
        int tiefe = 0;
        for (int i = von; i < n; i++) {
            if (d[i] == '\\') {
                i++;
            } else if (d[i] == '(') {
                tiefe++;
            } else if (d[i] == ')' && --tiefe == 0) {
                return i + 1;
            }
        }
        return n;
    }

    /** Das Wort {@code [von, bis)} ist eine Zahl, {@code true}, {@code false} oder {@code null} (also ein Operand). */
    private static boolean zahlOderWert(byte[] d, int von, int bis) {
        boolean ziffer = false;
        boolean zahl = true;
        for (int i = von; i < bis; i++) {
            byte c = d[i];
            if (c >= '0' && c <= '9') {
                ziffer = true;
            } else if (c != '+' && c != '-' && c != '.') {
                zahl = false;
            }
        }
        if (zahl && ziffer) {
            return true;
        }
        int l = bis - von;
        if (l < 4 || l > 5 || d[von] != 't' && d[von] != 'f' && d[von] != 'n') {
            return false;
        }
        String w = new String(d, von, bis - von, StandardCharsets.ISO_8859_1);
        return w.equals("true") || w.equals("false") || w.equals("null");
    }

    /** Das Ende der Rohdaten eines Inline-Bildes: hinter dem ersten {@code EI} mit Leerraum davor und danach. */
    private static int rohdatenEnde(byte[] d, int von, int n) {
        for (int i = von; i + 1 < n; i++) {
            if (d[i] == 'E' && d[i + 1] == 'I' && (i == von || leer(d[i - 1])) && (i + 2 >= n || leer(d[i + 2]))) {
                return i + 2;
            }
        }
        return n;
    }

    @Override
    public String toString() {
        return "PdfOperanden[gesamt=" + gesamt + "]";
    }
}
