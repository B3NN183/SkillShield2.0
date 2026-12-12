package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests von {@link ZipSchreiber} (datei-import-stufe1 T-4; AK-32): Reihenfolge und Namen bleiben, keine Zusatzfelder,
 * kein Kommentar, Zeit 1. Januar 1980, zweimal gleich, vom JDK und vom eigenen Leser lesbar. Alle Daten sind erfunden.
 */
class ZipSchreiberTest {

    private static List<ZipLeser.Teil> teile() {
        List<ZipLeser.Teil> t = new ArrayList<>();
        t.add(new ZipLeser.Teil("[Content_Types].xml", "<Types/>".getBytes(StandardCharsets.UTF_8)));
        t.add(new ZipLeser.Teil("_rels/.rels", "<Relationships/>".getBytes(StandardCharsets.UTF_8)));
        t.add(new ZipLeser.Teil("word/document.xml", "<w:document>Betriebshandbuch</w:document>"
                .repeat(200).getBytes(StandardCharsets.UTF_8)));
        t.add(new ZipLeser.Teil("word/leer.xml", new byte[0]));
        return t;
    }

    @Test
    void dasArchivIstMitDemEigenenLeserUndDemJdkLesbarUndHatNamenInhaltUndReihenfolge(@TempDir Path ordner)
            throws IOException, DateiAbgelehnt {
        List<ZipLeser.Teil> teile = teile();
        byte[] archiv = ZipSchreiber.schreiben(teile);
        List<ZipLeser.Teil> gelesen = ZipLeser.lesen(archiv);
        assertEquals(teile.size(), gelesen.size());
        for (int i = 0; i < teile.size(); i++) {
            assertEquals(teile.get(i).name(), gelesen.get(i).name());
            assertArrayEquals(teile.get(i).daten(), gelesen.get(i).daten());
        }
        Path datei = ordner.resolve("probe.zip");
        Files.write(datei, archiv);
        try (ZipFile z = new ZipFile(datei.toFile())) {
            List<String> namen = Collections.list(z.entries()).stream().map(ZipEntry::getName).toList();
            assertEquals(teile.stream().map(ZipLeser.Teil::name).toList(), namen);
            for (ZipLeser.Teil t : teile) {
                assertArrayEquals(t.daten(), z.getInputStream(z.getEntry(t.name())).readAllBytes());
            }
            assertEquals(null, z.getComment());
        }
    }

    @Test
    void keineZusatzfelderKeinKommentarKeineDatenbeschreiberZeitDer1Januar1980(@TempDir Path ordner)
            throws IOException {
        byte[] archiv = ZipSchreiber.schreiben(teile());
        Path datei = ordner.resolve("probe.zip");
        Files.write(datei, archiv);
        try (ZipFile z = new ZipFile(datei.toFile())) {
            for (ZipEntry e : Collections.list(z.entries())) {
                assertEquals(0, e.getExtra() == null ? 0 : e.getExtra().length, "keine Zusatzfelder");
                assertEquals(null, e.getComment());
                assertEquals(LocalDateTime.of(1980, 1, 1, 0, 0, 0), e.getTimeLocal());
                assertEquals(ZipEntry.DEFLATED, e.getMethod());
            }
        }
        // Endsatz: Kommentarlaenge 0 am Ende; kein Datenbeschreiber (Bit 3) im lokalen Kopf
        assertEquals(0, archiv[archiv.length - 1]);
        assertEquals(0, archiv[archiv.length - 2]);
        assertEquals(0, archiv[6] & 8);
        assertEquals('P', archiv[0]);
    }

    @Test
    void zweimalGeschriebenIstByteGleich_auchBeiLeerenTeilen() {
        assertArrayEquals(ZipSchreiber.schreiben(teile()), ZipSchreiber.schreiben(teile()));
        assertArrayEquals(ZipSchreiber.schreiben(List.of()), ZipSchreiber.schreiben(List.of()));
    }

    @Test
    void einLeeresArchivHatNurDenEndsatz() {
        byte[] leer = ZipSchreiber.schreiben(List.of());
        assertEquals(22, leer.length);
    }

    @Test
    void unzulaessigeNamenSindEinProgrammfehlerOhneNamenImText() {
        for (String name : List.of("../x.xml", "a\\b", "a//b", "/a", "wö.xml", "")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> ZipSchreiber.schreiben(List.of(new ZipLeser.Teil(name, new byte[1]))));
            assertTrue(!e.getMessage().contains("x.xml"));
        }
    }

    @Test
    void schreibenDesGelesenenArchivsAendertKeinenTeil() throws DateiAbgelehnt {
        byte[] original = new OoxmlBaukasten.Docx().absatz("Betriebshandbuch").tabelle(new String[][] {{"a", "b"}})
                .bytes();
        List<ZipLeser.Teil> gelesen = ZipLeser.lesen(original);
        List<ZipLeser.Teil> nochmal = ZipLeser.lesen(ZipSchreiber.schreiben(gelesen));
        assertEquals(gelesen.size(), nochmal.size());
        for (int i = 0; i < gelesen.size(); i++) {
            assertEquals(gelesen.get(i).name(), nochmal.get(i).name());
            assertArrayEquals(gelesen.get(i).daten(), nochmal.get(i).daten());
        }
    }
}
