package de.skillshield.io;

import static de.skillshield.io.TresorDateiTestHilfe.inhalt;
import static de.skillshield.io.TresorDateiTestHilfe.symbolischerLink;
import static de.skillshield.io.TresorDateiTestHilfe.verbindungspunkt;
import static de.skillshield.io.TresorDateiTestHilfe.windows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Lesestelle fuer Anwenderdateien (datei-import-stufe1 T-2; AK-2, AK-3, AK-48, OF-9, G-17, V-6). Alles arbeitet
 * in {@code @TempDir}; nie wird im echten Benutzerbereich gelesen oder geschrieben. Symbolische Links sind ohne
 * Administratorrechte unter Windows nicht anlegbar: Diese Tests brechen mit einer Annahme ab und stehen im Bericht
 * als "nicht geprueft". Meldungen nennen nur Kennungen und Zahlen, nie Inhalt oder Pfade.
 */
class AnwenderdateiLesestelleTest {

    private static final int GRENZE = 1000;

    @TempDir
    Path wurzel;

    private Path datei(String name, byte[] bytes) throws IOException {
        Path d = wurzel.resolve(name);
        Files.write(d, bytes);
        return d;
    }

    private static Ablehnung grund(Path pfad, int grenze) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> AnwenderdateiLesestelle.lesen(pfad.toString(),
                grenze));
        return e.grund();
    }

    // ------------------------------------------------------------------ Lesen

    @Test
    void eineNormaleDateiWirdByteGleichGelesen() throws Exception {
        for (int laenge : new int[] {0, 1, 2, 999, 1000}) {
            byte[] bytes = inhalt(laenge, laenge);
            Path d = datei("d" + laenge + ".bin", bytes);
            assertTrue(Arrays.equals(bytes, AnwenderdateiLesestelle.lesen(d.toString(), GRENZE)), "Laenge " + laenge);
        }
    }

    @Test
    void anDerGrenzeWirdGelesen_beiGrenzePlusEinsM4() throws Exception {
        Path genau = datei("genau.bin", inhalt(GRENZE, 1));
        Path eins = datei("eins.bin", inhalt(GRENZE + 1, 2));
        assertEquals(GRENZE, AnwenderdateiLesestelle.lesen(genau.toString(), GRENZE).length);
        assertEquals(Ablehnung.ZU_GROSS, grund(eins, GRENZE));
        assertEquals(Ablehnung.ZU_GROSS, grund(genau, GRENZE - 1));
        assertEquals(Ablehnung.ZU_GROSS, grund(eins, 0));
    }

    @Test
    void einOrdnerEineFehlendeDateiUndEinUngueltigerPfadSindM2() throws Exception {
        Path ordner = Files.createDirectory(wurzel.resolve("ordner.txt"));
        assertEquals(Ablehnung.NICHT_LESBAR, grund(ordner, GRENZE));
        assertEquals(Ablehnung.NICHT_LESBAR, grund(wurzel.resolve("gibt-es-nicht.txt"), GRENZE));
        for (String pfad : new String[] {"", "a\u0000b.txt", wurzel.toString() + "\u0000"}) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> AnwenderdateiLesestelle.lesen(pfad, GRENZE));
            assertEquals(Ablehnung.NICHT_LESBAR, e.grund(), "Fall " + pfad.length());
        }
    }

    @Test
    void einSymbolischerLinkAufEineDateiIstM2() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(10, 3));
        Path link = symbolischerLink(wurzel.resolve("link.txt"), ziel);
        assertEquals(Ablehnung.NICHT_LESBAR, grund(link, GRENZE));
    }

    @Test
    void einSymbolischerLinkAufEinenOrdnerIstM2() throws Exception {
        Path ziel = Files.createDirectory(wurzel.resolve("ordner"));
        Path link = symbolischerLink(wurzel.resolve("ordnerlink.txt"), ziel);
        assertEquals(Ablehnung.NICHT_LESBAR, grund(link, GRENZE));
    }

    @Test
    void einVerbindungspunktAlsQuelleIstM2_eineDateiHinterEinemVerbindungspunktImPfadWirdGelesen() throws Exception {
        Path echt = Files.createDirectory(wurzel.resolve("echt"));
        byte[] bytes = inhalt(50, 4);
        Files.write(echt.resolve("d.txt"), bytes);
        Path punkt = verbindungspunkt(wurzel.resolve("punkt.txt"), echt);
        try {
            // Der Verbindungspunkt selbst ist keine normale Datei (V-6); ein Ordner im Pfad darf einer sein (D-15)
            assertEquals(Ablehnung.NICHT_LESBAR, grund(punkt, GRENZE));
            assertTrue(Arrays.equals(bytes, AnwenderdateiLesestelle.lesen(punkt.resolve("d.txt").toString(), GRENZE)));
        } finally {
            Files.deleteIfExists(punkt);
        }
    }

    @Test
    void dieDateiOhneLeserechtIstM2() throws Exception {
        Assumptions.assumeTrue(windows(), "Zugriffsliste nur unter Windows geprueft: nicht geprueft");
        Path d = datei("gesperrt.txt", inhalt(20, 5));
        AclFileAttributeView ansicht = Files.getFileAttributeView(d, AclFileAttributeView.class);
        Assumptions.assumeTrue(ansicht != null, "keine Zugriffsliste: nicht geprueft");
        UserPrincipal besitzer = ansicht.getOwner();
        List<AclEntry> alt = ansicht.getAcl();
        List<AclEntry> neu = new ArrayList<>(alt);
        neu.add(0, AclEntry.newBuilder().setType(AclEntryType.DENY).setPrincipal(besitzer)
                .setPermissions(AclEntryPermission.READ_DATA).build());
        ansicht.setAcl(neu);
        try {
            boolean gesperrt = false;
            try (InputStream s = Files.newInputStream(d)) {
                s.read();
            } catch (IOException e) {
                gesperrt = true;
            }
            Assumptions.assumeTrue(gesperrt, "das Leserecht liess sich nicht sperren: nicht geprueft");
            assertEquals(Ablehnung.NICHT_LESBAR, grund(d, GRENZE));
        } finally {
            ansicht.setAcl(alt);
        }
    }

    // ------------------------------------------------------------------ AK-3: begrenzt lesen, sofort schliessen

    /** Ein Strom mit {@code gesamt} Byte, der zaehlt, wie viel ihm tatsaechlich entnommen wurde. */
    private static final class ZaehlStrom extends InputStream {
        private final long gesamt;
        private long entnommen;
        private boolean geschlossen;

        ZaehlStrom(long gesamt) {
            this.gesamt = gesamt;
        }

        @Override
        public int read() {
            if (entnommen >= gesamt) {
                return -1;
            }
            entnommen++;
            return 0;
        }

        @Override
        public int read(byte[] b, int off, int len) {
            if (entnommen >= gesamt) {
                return -1;
            }
            int n = (int) Math.min(len, gesamt - entnommen);
            Arrays.fill(b, off, off + n, (byte) 0);
            entnommen += n;
            return n;
        }

        @Override
        public void close() {
            geschlossen = true;
        }
    }

    @Test
    void einStromVonEinerGibibyteWirdAbgelehnt_undEsWerdenNichtMehrAlsGrenzePlusEinsByteGelesen() throws Exception {
        long gibibyte = 1L << 30;
        ZaehlStrom strom = new ZaehlStrom(gibibyte);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> AnwenderdateiLesestelle.lesen(strom, Dateien.MAX_TEXTDATEI));
        assertEquals(Ablehnung.ZU_GROSS, e.grund());
        assertEquals(Dateien.MAX_TEXTDATEI + 1L, strom.entnommen, "entnommene Byte");
        assertFalse(strom.geschlossen, "die Stelle schliesst einen fremden Strom nicht");
    }

    @Test
    void einStromGenauAnDerGrenzeWirdGelesen_einStromMitFehlerIstM2() throws Exception {
        ZaehlStrom genau = new ZaehlStrom(GRENZE);
        assertEquals(GRENZE, AnwenderdateiLesestelle.lesen(genau, GRENZE).length);
        assertEquals(GRENZE, genau.entnommen);
        ZaehlStrom leer = new ZaehlStrom(0);
        assertEquals(0, AnwenderdateiLesestelle.lesen(leer, GRENZE).length);
        InputStream kaputt = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("lecktest-pfad-Z:\\geheim\\lecktest.txt");
            }
        };
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> AnwenderdateiLesestelle.lesen(kaputt, GRENZE));
        assertEquals(Ablehnung.NICHT_LESBAR, e.grund());
        assertFalse(TextDateiHilfe.sichtbar(e).contains("lecktest"), "Ausnahmetext des Stroms in der Meldung");
    }

    @Test
    void direktNachDemLesenLaesstSichDieQuelleLoeschenUndVerschieben() throws Exception {
        Path d = datei("quelle.txt", inhalt(300, 6));
        AnwenderdateiLesestelle.lesen(d.toString(), GRENZE);
        Path neu = wurzel.resolve("verschoben.txt");
        Files.move(d, neu);
        assertFalse(Files.exists(d));
        AnwenderdateiLesestelle.lesen(neu.toString(), GRENZE);
        Files.delete(neu);
        assertFalse(Files.exists(neu));
    }

    @Test
    void dieQuelleBleibtUnveraendert_auchDieAttribute() throws Exception {
        Path d = datei("original.txt", inhalt(400, 7));
        Files.setLastModifiedTime(d, java.nio.file.attribute.FileTime.fromMillis(1_700_000_000_000L));
        TextDateiHilfe.Zustand vorher = TextDateiHilfe.zustand(d);
        List<String> ordnerVorher = TextDateiHilfe.namen(wurzel);
        AnwenderdateiLesestelle.lesen(d.toString(), GRENZE);
        assertThrows(DateiAbgelehnt.class, () -> AnwenderdateiLesestelle.lesen(d.toString(), 10));
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(d)), "Zustand der Quelle");
        assertEquals(ordnerVorher, TextDateiHilfe.namen(wurzel), "nichts Neues im Ordner");
    }

    // ------------------------------------------------------------------ V-6, G-17: Grenzen

    @Test
    void bekannteGrenze_harteVerknuepfungAlsQuelleWirdWieEineNormaleDateiGelesen_G27() throws Exception {
        byte[] bytes = inhalt(80, 8);
        Path original = datei("original.txt", bytes);
        Path verknuepfung = wurzel.resolve("hart.txt");
        try {
            Files.createLink(verknuepfung, original);
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.abort("harte Verknuepfung nicht anlegbar: nicht geprueft");
        }
        // V-6: Sie ist als Quelle nicht von einer normalen Datei zu unterscheiden; AK-2 ist dafuer nicht erfuellbar
        assertTrue(Arrays.equals(bytes, AnwenderdateiLesestelle.lesen(verknuepfung.toString(), GRENZE)));
    }

    @Test
    void vorabpruefung_eineDateiDieVorDemLesenDieGrenzeUeberschreitetIstM4_G17() throws Exception {
        // G-17: gelesen wird, was beim Oeffnen in der Datei steht; mehr gibt das JDK ohne Bibliothek nicht her.
        // Dieser Test prueft nur die Vorabpruefung (Groesse vor dem Oeffnen); die Nachpruefung nach dem Lesen
        // pruefen die Tests von unveraendert(...) mit einer Attributattrappe.
        Path d = datei("wachsend.txt", inhalt(GRENZE, 9));
        assertEquals(GRENZE, AnwenderdateiLesestelle.lesen(d.toString(), GRENZE).length);
        Files.write(d, inhalt(GRENZE + 1, 9));
        assertEquals(Ablehnung.ZU_GROSS, grund(d, GRENZE));
    }

    /** Eine Attributattrappe: nur Art, Groesse und Aenderungszeit, mehr braucht die Nachpruefung nicht. */
    private record Attrappe(boolean normal, long groesse, long zeit) implements BasicFileAttributes {
        @Override
        public FileTime lastModifiedTime() {
            return FileTime.fromMillis(zeit);
        }

        @Override
        public FileTime lastAccessTime() {
            return lastModifiedTime();
        }

        @Override
        public FileTime creationTime() {
            return lastModifiedTime();
        }

        @Override
        public boolean isRegularFile() {
            return normal;
        }

        @Override
        public boolean isDirectory() {
            return !normal;
        }

        @Override
        public boolean isSymbolicLink() {
            return false;
        }

        @Override
        public boolean isOther() {
            return false;
        }

        @Override
        public long size() {
            return groesse;
        }

        @Override
        public Object fileKey() {
            return null;
        }
    }

    @Test
    void nachpruefung_einUnveraenderteDateiBestehtDieNachpruefung() {
        Attrappe vorher = new Attrappe(true, 100, 5_000);
        assertTrue(AnwenderdateiLesestelle.unveraendert(vorher, new Attrappe(true, 100, 5_000), 100));
    }

    @Test
    void nachpruefung_weichtDieGroesseVonDerLesezahlAb_istEsNichtMehrDieselbeDatei_G17() {
        Attrappe vorher = new Attrappe(true, 100, 5_000);
        assertFalse(AnwenderdateiLesestelle.unveraendert(vorher, new Attrappe(true, 101, 5_000), 100));
        assertFalse(AnwenderdateiLesestelle.unveraendert(vorher, new Attrappe(true, 100, 5_000), 99));
    }

    @Test
    void nachpruefung_weichtDieAenderungszeitAb_istEsNichtMehrDieselbeDatei_G17() {
        Attrappe vorher = new Attrappe(true, 100, 5_000);
        assertFalse(AnwenderdateiLesestelle.unveraendert(vorher, new Attrappe(true, 100, 5_001), 100));
    }

    @Test
    void nachpruefung_istDieDateiNichtMehrEineNormaleDatei_istEsNichtMehrDieselbe_G17() {
        Attrappe vorher = new Attrappe(true, 100, 5_000);
        assertFalse(AnwenderdateiLesestelle.unveraendert(vorher, new Attrappe(false, 100, 5_000), 100));
    }

    @Test
    void keineMeldungNenntPfadOderOrdnerOderName() throws Exception {
        Path ordner = Files.createDirectory(wurzel.resolve("lecktest-ordner"));
        Path ziel = datei("lecktest-name.txt", inhalt(GRENZE + 5, 10));
        List<Path> faelle = List.of(ordner, ziel, wurzel.resolve("lecktest-fehlt.txt"));
        for (Path fall : faelle) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> AnwenderdateiLesestelle.lesen(fall.toString(), GRENZE));
            String sichtbar = TextDateiHilfe.sichtbar(e);
            assertFalse(sichtbar.contains("lecktest"), "Marke in der Ausnahme");
            assertFalse(sichtbar.contains(wurzel.getFileName().toString()), "Ordnername in der Ausnahme");
        }
    }
}
