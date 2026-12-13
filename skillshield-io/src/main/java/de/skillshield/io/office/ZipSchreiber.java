package de.skillshield.io.office;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Packt Teile immer neu (datei-import-stufe1 T-4, D-23, AK-32): Deflate ueber {@link Deflater} ohne Kopf (nowrap),
 * Stufe 6, keine Datenbeschreiber, keine Zusatzfelder, kein Archivkommentar, kein Eintragskommentar, als Zeit der
 * 1. Januar 1980 00:00 (DOS-Format {@code 0x0021}, {@code 0x0000}), Reihenfolge und Namen der gegebenen Liste. Bei
 * gleicher Eingabe sind die Bytes gleich. Der Schreiber legt keine Datei an und schreibt nirgends hin; er liefert
 * die Bytes des Archivs.
 *
 * <p>Die Namen muessen den Regeln des {@link ZipLeser} entsprechen (der Leser hat sie schon geprueft); ein
 * unzulaessiger Name ist ein Programmfehler und ergibt eine {@link IllegalArgumentException} ohne Namen. Das
 * Archiv ist nach dem Schreiben nicht byte-gleich zum Original (Grenzen G-5, G-32; D-9).
 */
public final class ZipSchreiber {

    private static final int DOS_ZEIT = 0x0000;
    private static final int DOS_DATUM = 0x0021;
    private static final int STUFE = 6;
    /** 0xFFFF waere die ZIP64-Marke; hoechstens eine weniger. */
    private static final int MAX_TEILE = 0xFFFF;

    private ZipSchreiber() {
    }

    /** Ein bereits gepackter Eintrag. */
    private record Gepackt(byte[] name, byte[] daten, byte[] komprimiert, long crc, int offset) {
    }

    /**
     * Schreibt das Archiv.
     *
     * @param teile die Teile in der gewuenschten Reihenfolge
     * @return die Bytes des Archivs
     * @throws IllegalArgumentException bei mehr als 65534 Teilen oder einem unzulaessigen Namen
     */
    public static byte[] schreiben(List<ZipLeser.Teil> teile) {
        if (teile.size() >= MAX_TEILE) {
            throw new IllegalArgumentException("Zu viele Teile");
        }
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        Gepackt[] eintraege = new Gepackt[teile.size()];
        for (int i = 0; i < eintraege.length; i++) {
            ZipLeser.Teil t = teile.get(i);
            byte[] name = t.name().getBytes(StandardCharsets.US_ASCII);
            if (!ZipLeser.nameZulaessig(name) || !t.name().equals(new String(name, StandardCharsets.US_ASCII))) {
                throw new IllegalArgumentException("Unzulaessiger Teilname");
            }
            byte[] komprimiert = komprimieren(t.daten());
            CRC32 crc = new CRC32();
            crc.update(t.daten(), 0, t.daten().length);
            eintraege[i] = new Gepackt(name, t.daten(), komprimiert, crc.getValue(), aus.size());
            kopf(aus, eintraege[i]);
        }
        int verzeichnisStart = aus.size();
        for (Gepackt e : eintraege) {
            verzeichnis(aus, e);
        }
        int verzeichnisGroesse = aus.size() - verzeichnisStart;
        zahl32(aus, ZipLeser.SIG_ENDE);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl16(aus, eintraege.length);
        zahl16(aus, eintraege.length);
        zahl32(aus, verzeichnisGroesse);
        zahl32(aus, verzeichnisStart);
        zahl16(aus, 0);
        return aus.toByteArray();
    }

    private static void kopf(ByteArrayOutputStream aus, Gepackt e) {
        zahl32(aus, ZipLeser.SIG_LOKAL);
        zahl16(aus, ZipLeser.VERSION);
        zahl16(aus, 0);
        zahl16(aus, ZipLeser.METHODE_DEFLATE);
        zahl16(aus, DOS_ZEIT);
        zahl16(aus, DOS_DATUM);
        zahl32(aus, e.crc());
        zahl32(aus, e.komprimiert().length);
        zahl32(aus, e.daten().length);
        zahl16(aus, e.name().length);
        zahl16(aus, 0);
        aus.writeBytes(e.name());
        aus.writeBytes(e.komprimiert());
    }

    private static void verzeichnis(ByteArrayOutputStream aus, Gepackt e) {
        zahl32(aus, ZipLeser.SIG_VERZEICHNIS);
        zahl16(aus, ZipLeser.VERSION);
        zahl16(aus, ZipLeser.VERSION);
        zahl16(aus, 0);
        zahl16(aus, ZipLeser.METHODE_DEFLATE);
        zahl16(aus, DOS_ZEIT);
        zahl16(aus, DOS_DATUM);
        zahl32(aus, e.crc());
        zahl32(aus, e.komprimiert().length);
        zahl32(aus, e.daten().length);
        zahl16(aus, e.name().length);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl32(aus, 0);
        zahl32(aus, e.offset());
        aus.writeBytes(e.name());
    }

    private static byte[] komprimieren(byte[] daten) {
        Deflater deflater = new Deflater(STUFE, true);
        try {
            deflater.setInput(daten);
            deflater.finish();
            ByteArrayOutputStream aus = new ByteArrayOutputStream(Math.max(64, daten.length / 2));
            byte[] puffer = new byte[65_536];
            while (!deflater.finished()) {
                int n = deflater.deflate(puffer);
                aus.write(puffer, 0, n);
            }
            return aus.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static void zahl16(ByteArrayOutputStream aus, int wert) {
        aus.write(wert & 0xFF);
        aus.write((wert >>> 8) & 0xFF);
    }

    private static void zahl32(ByteArrayOutputStream aus, long wert) {
        zahl16(aus, (int) (wert & 0xFFFF));
        zahl16(aus, (int) ((wert >>> 16) & 0xFFFF));
    }
}
