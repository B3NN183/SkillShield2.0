package de.skillshield.io.text;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Zeichensatz;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Dekodieren und Kodieren der Textformate (datei-import-stufe1 D-6, Plan 6.2 Schritt 4 und 5; AK-11 bis AK-13).
 *
 * <p><b>Dekodieren</b> in fester Reihenfolge, der erste Fehler gewinnt: (1) 0 Byte ergibt M-3; (2) eine Kennung fuer
 * UTF-16 oder UTF-32, ein NUL-Byte oder der Dateianfang {@code %PDF-} oder {@code PK\3\4} ergibt M-6; (3) mit
 * UTF-8-Kennung muss der Rest gueltiges UTF-8 sein, sonst M-6; (4) ohne Kennung entscheidet die strenge UTF-8-Pruefung,
 * sonst gilt Windows-1252, ausser die Datei enthaelt eines der Bytes 0x81, 0x8D, 0x8F, 0x90, 0x9D (M-6). Der Text
 * behaelt alle Zeilenenden; die Kennung gehoert nicht zum Text. Nie wird ein Ersatzzeichen eingesetzt.
 *
 * <p><b>Kodieren</b> ist die Umkehrung im selben Zeichensatz mit derselben Kennung. Ein Zeichen, das der Zeichensatz
 * nicht darstellt (auch eine einzelne Ersatzzeichenhaelfte), ergibt M-18; es wird nie ersetzt oder weggelassen.
 *
 * <p>Bekannte Grenzen. G-8: Die Erkennung kann sich irren, wenn eine Windows-1252-Datei zufaellig nur gueltige
 * UTF-8-Folgen enthaelt; der Anwender kann den Zeichensatz nicht waehlen. G-28 (neu in datei-import-stufe1 T-2): Eine
 * Datei, die mit den Bytes {@code FF FE} beginnt, gilt als UTF-16 und wird abgelehnt (M-6), auch wenn sie
 * Windows-1252 waere. Ausnahmen und Meldungen tragen nie Inhalt.
 */
public final class Textdatei {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private static final int[] UNBELEGT = {0x81, 0x8D, 0x8F, 0x90, 0x9D};

    /** Die Kennung (BOM) von UTF-8 am Dateianfang und ihre Laenge. */
    private static final int[] KENNUNG = {0xEF, 0xBB, 0xBF};
    private static final int KENNUNG_LAENGE = KENNUNG.length;

    private Textdatei() {
    }

    /**
     * Das Ergebnis des Dekodierens: der Text und der erkannte Zeichensatz. {@code toString()} nennt den Text nicht.
     *
     * @param text        der Text mit allen Zeilenenden, ohne Kennung
     * @param zeichensatz der erkannte Zeichensatz
     */
    public record Inhalt(String text, Zeichensatz zeichensatz) {
        @Override
        public String toString() {
            return "Inhalt[zeichen=" + text.length() + ", zeichensatz=" + zeichensatz + "]";
        }
    }

    /**
     * Dekodiert die Bytes einer Textdatei.
     *
     * @throws DateiAbgelehnt M-3 (leer) oder M-6 (Zeichensatz, keine Textdatei)
     */
    public static Inhalt dekodieren(byte[] bytes) throws DateiAbgelehnt {
        if (bytes.length == 0) {
            throw new DateiAbgelehnt(Ablehnung.KEIN_TEXT);
        }
        if (istKeineTextdatei(bytes)) {
            throw new DateiAbgelehnt(Ablehnung.ZEICHENSATZ);
        }
        if (hatUtf8Kennung(bytes)) {
            String text = strengUtf8(bytes, KENNUNG_LAENGE);
            if (text == null) {
                throw new DateiAbgelehnt(Ablehnung.ZEICHENSATZ);
            }
            return new Inhalt(text, Zeichensatz.UTF8_MIT_KENNUNG);
        }
        String utf8 = strengUtf8(bytes, 0);
        if (utf8 != null) {
            return new Inhalt(utf8, Zeichensatz.UTF8);
        }
        for (byte b : bytes) {
            if (unbelegt(b & 0xFF)) {
                throw new DateiAbgelehnt(Ablehnung.ZEICHENSATZ);
            }
        }
        try {
            String text = WINDOWS_1252.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            return new Inhalt(text, Zeichensatz.WINDOWS_1252);
        } catch (CharacterCodingException e) {
            throw new DateiAbgelehnt(Ablehnung.ZEICHENSATZ);
        }
    }

    /**
     * Kodiert den Text im Zeichensatz der Datei, mit der Kennung bei {@link Zeichensatz#UTF8_MIT_KENNUNG}.
     *
     * @throws DateiAbgelehnt M-18, wenn ein Zeichen im Zeichensatz nicht darstellbar ist
     */
    public static byte[] kodieren(String text, Zeichensatz zeichensatz) throws DateiAbgelehnt {
        Charset charset = zeichensatz == Zeichensatz.WINDOWS_1252 ? WINDOWS_1252 : StandardCharsets.UTF_8;
        ByteBuffer kodiert;
        try {
            kodiert = charset.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(text));
        } catch (CharacterCodingException e) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_DARSTELLBAR);
        }
        int kennung = zeichensatz == Zeichensatz.UTF8_MIT_KENNUNG ? KENNUNG_LAENGE : 0;
        byte[] ergebnis = new byte[kennung + kodiert.remaining()];
        for (int i = 0; i < kennung; i++) {
            ergebnis[i] = (byte) KENNUNG[i];
        }
        kodiert.get(ergebnis, kennung, kodiert.remaining());
        return ergebnis;
    }

    private static boolean unbelegt(int b) {
        for (int u : UNBELEGT) {
            if (u == b) {
                return true;
            }
        }
        return false;
    }

    private static boolean hatUtf8Kennung(byte[] b) {
        return beginntMit(b, KENNUNG);
    }

    /** UTF-16- und UTF-32-Kennung, NUL-Byte, PDF- und ZIP-Anfang: keine Textdatei im gemeinten Sinn. */
    private static boolean istKeineTextdatei(byte[] b) {
        if (b.length >= 2) {
            int a = b[0] & 0xFF;
            int c = b[1] & 0xFF;
            if ((a == 0xFF && c == 0xFE) || (a == 0xFE && c == 0xFF)) {
                return true;
            }
        }
        if (b.length >= 4 && b[0] == 0 && b[1] == 0 && (b[2] & 0xFF) == 0xFE && (b[3] & 0xFF) == 0xFF) {
            return true;
        }
        for (byte x : b) {
            if (x == 0) {
                return true;
            }
        }
        return beginntMit(b, '%', 'P', 'D', 'F', '-') || beginntMit(b, 'P', 'K', 3, 4);
    }

    private static boolean beginntMit(byte[] b, int... anfang) {
        if (b.length < anfang.length) {
            return false;
        }
        for (int i = 0; i < anfang.length; i++) {
            if ((b[i] & 0xFF) != anfang[i]) {
                return false;
            }
        }
        return true;
    }

    /** Strenge UTF-8-Dekodierung ab {@code von}; {@code null}, wenn die Bytes kein gueltiges UTF-8 sind. */
    private static String strengUtf8(byte[] bytes, int von) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, von, bytes.length - von)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }
}
