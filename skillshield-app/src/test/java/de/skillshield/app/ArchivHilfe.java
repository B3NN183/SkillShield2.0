package de.skillshield.app;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Suche in den Teilen eines Archivs (datei-import-stufe1 T-7, AK-56, AK-69): fuer {@code DateiProbe} und
 * {@code SpurenfreiheitIT}. Nur Testcode, nur erfundene Werte.
 */
final class ArchivHilfe {

    private static final List<Charset> ZEICHENSAETZE = List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE,
            StandardCharsets.UTF_16BE);

    private ArchivHilfe() {
    }

    /** Ob ein Teilname oder der Inhalt eines Teils die Zeichenfolge enthaelt (Inhalt in UTF-8 und UTF-16). */
    static boolean teileEnthalten(byte[] archiv, String gesucht) throws IOException {
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(archiv))) {
            for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
                if (e.getName().contains(gesucht)) {
                    return true;
                }
                byte[] inhalt = z.readAllBytes();
                for (Charset cs : ZEICHENSAETZE) {
                    if (new String(inhalt, cs).contains(gesucht)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
