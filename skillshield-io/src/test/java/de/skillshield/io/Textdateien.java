package de.skillshield.io;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Textdateien-Matrix des Pruefstands (datei-import-stufe1 T-1, Plan Kap. 8; AK-11 bis AK-17): Zeichensatz (UTF-8 ohne
 * Kennung, UTF-8 mit Kennung, Windows-1252) mal Zeilenende (LF, CRLF, CR, gemischt) mal letzter Umbruch (mit, ohne)
 * sind 24 Faelle mit Bytes und erwartetem Text; dazu die Ablehnungsfaelle von AK-12 bis AK-14 mit dem erwarteten Grund
 * (M-3 oder M-6). Der erwartete Text ist der dekodierte Text ohne Kennung, mit allen Zeilenenden. Der Inhalt ist das
 * erfundene Referenz-Ticket plus zwei Zeilen mit Euro-Zeichen und Anfuehrungszeichen (alles in Windows-1252
 * darstellbar). Eingefroren (Siegel); alle Daten sind erfunden.
 */
public final class Textdateien {

    /** Zeichensatz einer Datei der Matrix. */
    public enum Zs { UTF8, UTF8_MIT_KENNUNG, WINDOWS_1252 }

    /** Zeilenende einer Datei der Matrix. */
    public enum Ende { LF, CRLF, CR, GEMISCHT }

    /**
     * Ein Fall.
     *
     * @param id       Kennung
     * @param bytes    Dateiinhalt
     * @param text     erwarteter dekodierter Text, {@code null} bei Ablehnung
     * @param zs       erwarteter Zeichensatz, {@code null} bei Ablehnung
     * @param erwartet {@code OK} oder der Grund ({@code M-3}, {@code M-6})
     */
    public record Fall(String id, byte[] bytes, String text, Zs zs, String erwartet) {
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }
    }

    private static final Charset W1252 = Charset.forName("windows-1252");

    private Textdateien() {
    }

    /** Die Zeilen des Inhalts. */
    static List<String> zeilen() {
        List<String> z = new ArrayList<>(List.of(DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt")
                .split("\n", -1)));
        z.add("Preis: 5 € für „Test“, Größe: groß");
        z.add("Letzte Zeile ohne Besonderheit");
        return z;
    }

    private static String ende(Ende e, int index) {
        return switch (e) {
            case LF -> "\n";
            case CRLF -> "\r\n";
            case CR -> "\r";
            case GEMISCHT -> new String[] {"\n", "\r\n", "\r"}[index % 3];
        };
    }

    /** Der Text mit dem Zeilenende; {@code letzterUmbruch} haengt hinter die letzte Zeile ein Ende. */
    static String text(Ende e, boolean letzterUmbruch) {
        List<String> z = zeilen();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < z.size(); i++) {
            b.append(z.get(i));
            if (i < z.size() - 1 || letzterUmbruch) {
                b.append(ende(e, i));
            }
        }
        return b.toString();
    }

    /** Kodiert wie die Matrix (Windows-1252 nur streng: Fehler, wenn ein Zeichen nicht darstellbar ist). */
    static byte[] kodiere(String text, Zs zs) {
        try {
            return switch (zs) {
                case UTF8 -> text.getBytes(StandardCharsets.UTF_8);
                case UTF8_MIT_KENNUNG -> {
                    byte[] roh = text.getBytes(StandardCharsets.UTF_8);
                    byte[] mit = new byte[roh.length + 3];
                    mit[0] = (byte) 0xEF;
                    mit[1] = (byte) 0xBB;
                    mit[2] = (byte) 0xBF;
                    System.arraycopy(roh, 0, mit, 3, roh.length);
                    yield mit;
                }
                case WINDOWS_1252 -> {
                    java.nio.ByteBuffer b = W1252.newEncoder()
                            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                            .encode(java.nio.CharBuffer.wrap(text));
                    byte[] roh = new byte[b.remaining()];
                    b.get(roh);
                    yield roh;
                }
            };
        } catch (java.nio.charset.CharacterCodingException e) {
            throw new IllegalStateException("Zeichen nicht darstellbar");
        }
    }

    /** Die 24 Faelle der Matrix. */
    public static List<Fall> matrix() {
        List<Fall> faelle = new ArrayList<>();
        for (Zs zs : Zs.values()) {
            for (Ende e : Ende.values()) {
                for (boolean letzter : new boolean[] {true, false}) {
                    String t = text(e, letzter);
                    faelle.add(new Fall(zs + "-" + e + (letzter ? "-mit-umbruch" : "-ohne-umbruch"), kodiere(t, zs),
                            t, zs, "OK"));
                }
            }
        }
        return faelle;
    }

    private static byte[] anhaengen(byte[] vorne, byte[] hinten) {
        byte[] r = new byte[vorne.length + hinten.length];
        System.arraycopy(vorne, 0, r, 0, vorne.length);
        System.arraycopy(hinten, 0, r, vorne.length, hinten.length);
        return r;
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    /** Die Ablehnungsfaelle (AK-12 bis AK-14). */
    public static List<Fall> ablehnungen() {
        List<Fall> f = new ArrayList<>();
        f.add(new Fall("utf16-le-kennung", anhaengen(new byte[] {(byte) 0xFF, (byte) 0xFE},
                "Test".getBytes(StandardCharsets.UTF_16LE)), null, null, "M-6"));
        f.add(new Fall("utf16-be-kennung", anhaengen(new byte[] {(byte) 0xFE, (byte) 0xFF},
                "Test".getBytes(StandardCharsets.UTF_16BE)), null, null, "M-6"));
        f.add(new Fall("utf32-le-kennung", new byte[] {(byte) 0xFF, (byte) 0xFE, 0, 0, 'T', 0, 0, 0}, null, null,
                "M-6"));
        f.add(new Fall("utf32-be-kennung", new byte[] {0, 0, (byte) 0xFE, (byte) 0xFF, 0, 0, 0, 'T'}, null, null,
                "M-6"));
        f.add(new Fall("nul-byte", new byte[] {'a', 'b', 'c', 0, 'd', 'e', 'f'}, null, null, "M-6"));
        f.add(new Fall("pdf-als-txt", ascii("%PDF-1.7\n1 0 obj\n<<>>\nendobj\n"), null, null, "M-6"));
        f.add(new Fall("zip-als-txt", new byte[] {'P', 'K', 3, 4, 20, 0, 0, 0}, null, null, "M-6"));
        for (int b : new int[] {0x81, 0x8D, 0x8F, 0x90, 0x9D}) {
            f.add(new Fall("unbelegtes-byte-" + Integer.toHexString(b),
                    anhaengen(anhaengen(ascii("Text "), new byte[] {(byte) b}), ascii(" Ende")), null, null, "M-6"));
        }
        f.add(new Fall("kennung-mit-ungueltigem-utf8", new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'G', 'r',
            (byte) 0xFC, 'n'}, null, null, "M-6"));
        f.add(new Fall("leer-0-byte", new byte[0], null, null, "M-3"));
        f.add(new Fall("nur-leerraum", ascii("  \r\n\t \n  "), null, null, "M-3"));
        return f;
    }

    /** Eine Datei, die kein gueltiges UTF-8 ist, aber nur belegte Windows-1252-Bytes hat: gilt als Windows-1252. */
    public static Fall nurWindows1252() {
        byte[] b = anhaengen(anhaengen(ascii("Gr"), new byte[] {(byte) 0xFC}), ascii("n und 5 "));
        b = anhaengen(b, new byte[] {(byte) 0x80});
        return new Fall("nur-windows-1252", b, "Grün und 5 €", Zs.WINDOWS_1252, "OK");
    }
}
