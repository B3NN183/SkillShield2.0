package de.skillshield.io;

import static de.skillshield.io.TresorDateiTestHilfe.OHNE_FOLGEN;
import static de.skillshield.io.TresorDateiTestHilfe.inhalt;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die gemeinsame Attributregel von Lese- und Schreibstelle (tresor-grundlage T-5; AK-27): Nur normale Dateien und
 * normale Ordner zaehlen; Geraet, Pipe, Sonderfall, Link und Verbindungspunkt nicht. Der Quelltext-Waechter
 * ({@code LeseStellenTest}) stellt sicher, dass beide Stellen genau diese Regel benutzen. Alle Dateien liegen in
 * {@code @TempDir}.
 */
class TresorDateiArtTest {

    @TempDir
    Path wurzel;

    /** Eine feste Attributauskunft. */
    private record Art(boolean datei, boolean ordner, boolean link, boolean sonder) implements BasicFileAttributes {
        @Override
        public FileTime lastModifiedTime() {
            return FileTime.fromMillis(0);
        }

        @Override
        public FileTime lastAccessTime() {
            return FileTime.fromMillis(0);
        }

        @Override
        public FileTime creationTime() {
            return FileTime.fromMillis(0);
        }

        @Override
        public boolean isRegularFile() {
            return datei;
        }

        @Override
        public boolean isDirectory() {
            return ordner;
        }

        @Override
        public boolean isSymbolicLink() {
            return link;
        }

        @Override
        public boolean isOther() {
            return sonder;
        }

        @Override
        public long size() {
            return 0;
        }

        @Override
        public Object fileKey() {
            return null;
        }
    }

    @Test
    void attributregel_nurNormaleDateienUndOrdnerZaehlen_geraetLinkUndVerbindungspunktNicht() {
        // normal
        assertTrue(TresorDateiArt.istNormaleDatei(new Art(true, false, false, false)));
        assertTrue(TresorDateiArt.istNormalerOrdner(new Art(false, true, false, false)));
        // Geraet, Pipe und andere Sonderdateien melden isOther
        assertFalse(TresorDateiArt.istNormaleDatei(new Art(false, false, false, true)), "Geraet als Datei");
        assertFalse(TresorDateiArt.istNormalerOrdner(new Art(false, false, false, true)), "Geraet als Ordner");
        assertFalse(TresorDateiArt.istNormaleDatei(new Art(true, false, false, true)), "Sonderfall und Datei");
        // Verbindungspunkt: isDirectory und isOther (Messung V-5)
        assertFalse(TresorDateiArt.istNormalerOrdner(new Art(false, true, false, true)), "Verbindungspunkt");
        // symbolischer Link
        assertFalse(TresorDateiArt.istNormaleDatei(new Art(true, false, true, false)), "Link als Datei");
        assertFalse(TresorDateiArt.istNormalerOrdner(new Art(false, true, true, false)), "Link als Ordner");
        // falsche Art
        assertFalse(TresorDateiArt.istNormaleDatei(new Art(false, true, false, false)), "Ordner als Datei");
        assertFalse(TresorDateiArt.istNormalerOrdner(new Art(true, false, false, false)), "Datei als Ordner");
        assertFalse(TresorDateiArt.istNormaleDatei(new Art(false, false, false, false)), "weder noch");
    }

    @Test
    void attributregel_stimmtMitDerEchtenAuskunftUeberein() throws IOException {
        Path ordner = Files.createDirectory(wurzel.resolve("SkillShield"));
        Path d = Files.write(ordner.resolve("skillshield-tresor.bin"), inhalt(1, 1));

        BasicFileAttributes ordnerArt = Files.readAttributes(ordner, BasicFileAttributes.class, OHNE_FOLGEN);
        BasicFileAttributes dateiArt = Files.readAttributes(d, BasicFileAttributes.class, OHNE_FOLGEN);

        assertTrue(TresorDateiArt.istNormalerOrdner(ordnerArt));
        assertTrue(TresorDateiArt.istNormaleDatei(dateiArt));
        assertFalse(TresorDateiArt.istNormaleDatei(ordnerArt));
        assertFalse(TresorDateiArt.istNormalerOrdner(dateiArt));
    }
}
