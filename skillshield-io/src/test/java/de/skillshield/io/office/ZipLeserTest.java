package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Zufallsdateien;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests von {@link ZipLeser} (datei-import-stufe1 T-4; AK-20 bis AK-26, AK-65). Alle 32 boesen Archive des
 * Pruefstands (T-1) werden mit genau dem Grund abgelehnt, den {@link BoeseArchive} vorsieht; die Grenzen werden an der
 * Grenze und bei Grenze plus eins geprueft; die Bombe bricht schnell ab und entpackt nie mehr als Grenze plus ein
 * Byte. Alle Daten sind erfunden.
 */
class ZipLeserTest {

    private static byte[] fall(String id) {
        return BoeseArchive.alle().stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow().bytes();
    }

    private static byte[] grenzfall(String id) {
        return Grenzfaelle.office().stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow().bytes();
    }

    // ------------------------------------------------------------------ gueltige Archive

    @Test
    void einGueltigesArchivWirdWieVomJdkGelesen_NamenInhaltReihenfolge() throws DateiAbgelehnt {
        byte[] archiv = BoeseArchive.kontrolleBytes();
        List<ZipLeser.Teil> teile = ZipLeser.lesen(archiv);
        List<OoxmlBaukasten.Teil> jdk = BoeseArchive.entpacke(archiv);
        assertEquals(jdk.size(), teile.size());
        assertEquals(BoeseArchive.kontrolleEintraege(), teile.size());
        for (int i = 0; i < jdk.size(); i++) {
            assertEquals(jdk.get(i).name(), teile.get(i).name());
            assertArrayEquals(jdk.get(i).daten(), teile.get(i).daten());
        }
    }

    @Test
    void alleDateienDesPruefstandsMitDatenbeschreibernWerdenWieVomJdkGelesen() throws DateiAbgelehnt {
        // OoxmlBaukasten packt mit dem JDK: Datenbeschreiber (Bit 3), Kopf mit Nullen
        int n = 0;
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            vergleiche(d.bytes());
            n++;
        }
        for (Zufallsdateien.Datei d : Zufallsdateien.alle()) {
            if (d.format() == Zufallsdateien.PruefFormat.DOCX || d.format() == Zufallsdateien.PruefFormat.XLSX) {
                vergleiche(d.bytes());
                n++;
            }
        }
        for (LeckStellen.Stelle s : LeckStellen.alle()) {
            vergleiche(s.bau().apply(LeckStellen.marke(1)));
            n++;
        }
        assertTrue(n >= 290, "es wurden Dateien geprueft: " + n);
    }

    private static void vergleiche(byte[] archiv) throws DateiAbgelehnt {
        List<ZipLeser.Teil> teile = ZipLeser.lesen(archiv);
        List<OoxmlBaukasten.Teil> jdk = BoeseArchive.entpacke(archiv);
        assertEquals(jdk.size(), teile.size());
        for (int i = 0; i < jdk.size(); i++) {
            assertEquals(jdk.get(i).name(), teile.get(i).name());
            assertArrayEquals(jdk.get(i).daten(), teile.get(i).daten());
        }
    }

    @Test
    void einArchivkommentarMitPassenderLaengeIstErlaubt() throws DateiAbgelehnt {
        BoeseArchive.Zip z = BoeseArchive.kontrolle();
        z.kommentar = "abc".getBytes(StandardCharsets.UTF_8);
        assertEquals(BoeseArchive.kontrolleEintraege(), ZipLeser.lesen(z.bytes()).size());
    }

    @Test
    void einDatenbeschreiberOhneKennungWirdGelesen_einFalscherIstM11() throws DateiAbgelehnt {
        byte[] daten = "<a>text</a>".getBytes(StandardCharsets.UTF_8);
        assertEquals(1, ZipLeser.lesen(mitBeschreiber(daten, true, 0)).size());
        assertEquals(1, ZipLeser.lesen(mitBeschreiber(daten, false, 0)).size());
        assertEquals(Ablehnung.ARCHIVAUFBAU,
                OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(mitBeschreiber(daten, true, 5))).grund());
        assertEquals(Ablehnung.ARCHIVAUFBAU,
                OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(mitBeschreiber(daten, false, 5))).grund());
    }

    /** Ein Archiv mit einem gespeicherten Eintrag, Bit 3 gesetzt, Kopf ohne Werte und Datenbeschreiber danach. */
    private static byte[] mitBeschreiber(byte[] daten, boolean mitKennung, int fehler) {
        CRC32 crc = new CRC32();
        crc.update(daten);
        byte[] name = "a.xml".getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        zahl32(aus, 0x04034B50);
        zahl16(aus, 20);
        zahl16(aus, 8);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl16(aus, 0x21);
        zahl32(aus, 0);
        zahl32(aus, 0);
        zahl32(aus, 0);
        zahl16(aus, name.length);
        zahl16(aus, 0);
        aus.writeBytes(name);
        aus.writeBytes(daten);
        if (mitKennung) {
            zahl32(aus, 0x08074B50);
        }
        zahl32(aus, crc.getValue());
        zahl32(aus, daten.length);
        zahl32(aus, daten.length + fehler);
        int verzeichnis = aus.size();
        zahl32(aus, 0x02014B50);
        zahl16(aus, 20);
        zahl16(aus, 20);
        zahl16(aus, 8);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl16(aus, 0x21);
        zahl32(aus, crc.getValue());
        zahl32(aus, daten.length);
        zahl32(aus, daten.length);
        zahl16(aus, name.length);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl32(aus, 0);
        zahl32(aus, 0);
        aus.writeBytes(name);
        int groesse = aus.size() - verzeichnis;
        zahl32(aus, 0x06054B50);
        zahl16(aus, 0);
        zahl16(aus, 0);
        zahl16(aus, 1);
        zahl16(aus, 1);
        zahl32(aus, groesse);
        zahl32(aus, verzeichnis);
        zahl16(aus, 0);
        return aus.toByteArray();
    }

    private static void zahl16(ByteArrayOutputStream aus, int w) {
        aus.write(w & 0xFF);
        aus.write((w >>> 8) & 0xFF);
    }

    private static void zahl32(ByteArrayOutputStream aus, long w) {
        zahl16(aus, (int) (w & 0xFFFF));
        zahl16(aus, (int) ((w >>> 16) & 0xFFFF));
    }

    // ------------------------------------------------------------------ boese Archive (AK-20 bis AK-26)

    @Test
    void alle32BoesenArchiveWerdenMitDemErwartetenGrundAbgelehnt() {
        List<BoeseArchive.Fall> faelle = BoeseArchive.alle();
        assertEquals(32, faelle.size());
        List<String> abweichungen = new ArrayList<>();
        for (BoeseArchive.Fall f : faelle) {
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(f.bytes()));
            if (e.grund() != OfficeTestHilfe.grund(f.erwartet())) {
                abweichungen.add(f.id() + ": erwartet " + f.erwartet() + ", war M-" + e.grund().nummer());
            }
        }
        assertEquals(List.of(), abweichungen);
    }

    @Test
    void dieKontrolleDesPruefstandsWirdGelesen() {
        assertDoesNotThrow(() -> ZipLeser.lesen(BoeseArchive.kontrolleBytes()));
    }

    @Test
    void jedeAblehnungHatKeineUrsacheKeinenTextUndKeineMarke() {
        for (BoeseArchive.Fall f : BoeseArchive.alle()) {
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(f.bytes()));
            OfficeTestHilfe.ohneSpur(e, "word/", "styles", "aussen", "versteckt");
        }
    }

    @Test
    void markenInTeilnamenUndInhaltLandenInKeinerAblehnung() {
        String marke = "marke-4f2a-vertraulich";
        List<byte[]> archive = new ArrayList<>();
        for (String name : List.of("../" + marke + ".xml", "/" + marke, "word\\" + marke, "word//" + marke,
                "wö" + marke, marke + "/", "C:" + marke)) {
            BoeseArchive.Zip z = BoeseArchive.kontrolle();
            z.eintraege.add(new BoeseArchive.Eintrag(name, ("<x>" + marke + "</x>").getBytes(StandardCharsets.UTF_8)));
            archive.add(z.bytes());
        }
        BoeseArchive.Zip doppelt = BoeseArchive.kontrolle();
        doppelt.eintraege.add(new BoeseArchive.Eintrag(marke + ".xml", marke.getBytes(StandardCharsets.UTF_8)));
        doppelt.eintraege.add(new BoeseArchive.Eintrag(marke.toUpperCase() + ".XML",
                marke.getBytes(StandardCharsets.UTF_8)));
        archive.add(doppelt.bytes());
        BoeseArchive.Zip falscheSumme = BoeseArchive.kontrolle();
        BoeseArchive.Eintrag e0 = new BoeseArchive.Eintrag(marke + ".xml", marke.getBytes(StandardCharsets.UTF_8));
        e0.kopfCrc = 1L;
        e0.verzCrc = 1L;
        falscheSumme.eintraege.add(e0);
        archive.add(falscheSumme.bytes());
        for (byte[] a : archive) {
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(a));
            OfficeTestHilfe.ohneSpur(e, marke, marke.toUpperCase());
        }
    }

    @Test
    void verschluesselungStarkeUndMaskierteKoepfeSindM8_AesFeldAuchImLokalenKopf() {
        for (int bit : new int[] {1, 1 << 6, 1 << 13}) {
            BoeseArchive.Zip z = BoeseArchive.kontrolle();
            BoeseArchive.Eintrag e = z.eintrag("word/styles.xml");
            e.kopfFlags = e.flags | bit;
            e.verzFlags = e.flags | bit;
            assertEquals(Ablehnung.GESCHUETZT, OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(z.bytes())).grund());
        }
    }

    @Test
    void einZusatzfeldMitZip64OderKaputtemAufbauIstM11() {
        byte[] zip64 = {0x01, 0x00, 0x08, 0x00, 1, 0, 0, 0, 0, 0, 0, 0};
        byte[] kaputt = {0x55, 0x54, 0x20, 0x00, 1};
        for (byte[] extra : List.of(zip64, kaputt)) {
            BoeseArchive.Zip z = BoeseArchive.kontrolle();
            z.eintrag("word/styles.xml").extra = extra;
            assertEquals(Ablehnung.ARCHIVAUFBAU, OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(z.bytes())).grund());
        }
    }

    @Test
    void einUnbedenklichesZusatzfeldWirdAufgebautGeprueftUndVerworfen() throws DateiAbgelehnt {
        BoeseArchive.Zip z = BoeseArchive.kontrolle();
        z.eintrag("word/styles.xml").extra = new byte[] {0x55, 0x54, 0x01, 0x00, 0x01};
        assertEquals(BoeseArchive.kontrolleEintraege(), ZipLeser.lesen(z.bytes()).size());
    }

    @Test
    void einKurzerEndsatzOderNurDieKennungIstM7() {
        for (int laenge : new int[] {0, 3, 4, 21, 22}) {
            byte[] kurz = new byte[laenge];
            if (laenge >= 4) {
                kurz[0] = 'P';
                kurz[1] = 'K';
                kurz[2] = 3;
                kurz[3] = 4;
            }
            assertEquals(Ablehnung.UNGUELTIG, OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(kurz)).grund());
        }
    }

    @Test
    void jederAbgeschnittenePraefixEinerKontrolleIstM7oderM11_nieEineAndereAusnahme() {
        byte[] gut = BoeseArchive.kontrolleBytes();
        for (int laenge = 0; laenge < gut.length; laenge += 7) {
            byte[] kurz = java.util.Arrays.copyOf(gut, laenge);
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(kurz));
            assertTrue(e.grund() == Ablehnung.UNGUELTIG || e.grund() == Ablehnung.ARCHIVAUFBAU,
                    "Grund bei Laenge " + laenge + ": " + e.grund());
        }
    }

    // ------------------------------------------------------------------ Namen

    @Test
    void teilnamenRegeln() {
        for (String gut : List.of("a", "word/document.xml", "_rels/.rels", "[Content_Types].xml", "a b/c",
                "a/..b", "a/.b", "a/b...", "x".repeat(255))) {
            assertTrue(ZipLeser.nameZulaessig(gut.getBytes(StandardCharsets.UTF_8)), gut);
        }
        for (String schlecht : List.of("", ".", "..", "a/.", "a/..", "../a", "a/../b", "/a", "a/", "a//b", "a\\b",
                "a:b", "a\u0000b", "a\u001Fb", "a\u007Fb", "aäb", "x".repeat(256))) {
            assertFalse(ZipLeser.nameZulaessig(schlecht.getBytes(StandardCharsets.UTF_8)), schlecht);
        }
    }

    @Test
    void zipSlipLegtNichtsAusserhalbAn(@TempDir Path wurzel) throws IOException {
        Path ziel = Files.createDirectories(wurzel.resolve("ziel"));
        for (String id : List.of("name-punktpunkt", "name-absolut", "name-laufwerk", "name-rueckwaerts")) {
            assertEquals(Ablehnung.ARCHIVAUFBAU, OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(fall(id))).grund());
        }
        BoeseArchive.Zip z = BoeseArchive.kontrolle();
        z.eintraege.add(new BoeseArchive.Eintrag("../außerhalb.xml", "<x/>".getBytes(StandardCharsets.UTF_8)));
        OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(z.bytes()));
        try (Stream<Path> s = Files.list(wurzel)) {
            assertEquals(Set.of("ziel"), new TreeSet<>(s.map(p -> p.getFileName().toString()).toList()));
        }
        try (Stream<Path> s = Files.list(ziel)) {
            assertEquals(0, s.count());
        }
    }

    // ------------------------------------------------------------------ Grenzen (AK-23)

    @Test
    void grenzeAnzahlEintraege_300UndEinsDarueber() throws DateiAbgelehnt {
        assertEquals(300, ZipLeser.lesen(grenzfall("eintraege-300")).size());
        assertEquals(Ablehnung.ARCHIVGRENZEN,
                OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(grenzfall("eintraege-301"))).grund());
        assertEquals(ZipLeser.MAX_EINTRAEGE, 300);
    }

    @Test
    void grenzeGroesseEinesEintrags_16MiBUndEinsDarueber() throws DateiAbgelehnt {
        long[] gezaehlt = new long[1];
        List<ZipLeser.Teil> teile = ZipLeser.lesen(grenzfall("eintrag-16mib-genau"), gezaehlt);
        assertEquals(16L * 1024 * 1024, teile.stream().mapToLong(t -> t.daten().length).max().orElse(0));
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(
                () -> ZipLeser.lesen(grenzfall("eintrag-16mib-plus-1"), gezaehlt));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        // die kleinen Teile vor dem grossen zaehlen mit; der grosse selbst hoechstens bis Grenze plus ein Byte
        assertTrue(gezaehlt[0] <= (long) ZipLeser.MAX_ENTPACKT_EINTRAG + 1 + 200_000, "gezaehlt " + gezaehlt[0]);
        assertTrue(gezaehlt[0] >= (long) ZipLeser.MAX_ENTPACKT_EINTRAG + 1, "gezaehlt " + gezaehlt[0]);
    }

    @Test
    void grenzeGesamtgroesse_32MiBUndEinsDarueber() throws DateiAbgelehnt {
        long[] gezaehlt = new long[1];
        List<ZipLeser.Teil> teile = ZipLeser.lesen(grenzfall("gesamt-32mib-genau"), gezaehlt);
        assertEquals(32L * 1024 * 1024, teile.stream().mapToLong(t -> t.daten().length).sum());
        assertEquals(32L * 1024 * 1024, gezaehlt[0]);
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(grenzfall("gesamt-32mib-plus-1"), gezaehlt));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertEquals(32L * 1024 * 1024 + 1, gezaehlt[0], "genau Grenze plus ein Byte entpackt");
    }

    // ------------------------------------------------------------------ Bombe (AK-24)

    @Test
    void dieBombeBrichtInUnterFuenfSekundenAbUndEntpacktNieMehrAlsGrenzePlusEinByte() {
        for (String id : List.of("bombe-ehrlich", "bombe-kopf-klein")) {
            byte[] bombe = fall(id);
            assertTrue(bombe.length < 200_000, "klein: " + bombe.length);
            long[] gezaehlt = new long[1];
            DateiAbgelehnt e = assertTimeoutPreemptively(Duration.ofSeconds(5),
                    () -> OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(bombe, gezaehlt)));
            assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
            // die kleinen Teile vor der Bombe zaehlen mit; die Bombe selbst hoechstens bis Grenze plus ein Byte
            long uebrige = BoeseArchive.entpacke(BoeseArchive.kontrolleBytes()).stream()
                    .filter(t -> !t.name().equals("word/styles.xml")).mapToLong(t -> t.daten().length).sum();
            assertTrue(gezaehlt[0] >= (long) ZipLeser.MAX_ENTPACKT_EINTRAG + 1, id);
            assertTrue(gezaehlt[0] <= (long) ZipLeser.MAX_ENTPACKT_EINTRAG + 1 + uebrige, id);
        }
    }

    @Test
    void vieleBombenEintraegeZusammenWerdenAmGesamtzaehlerGestoppt() {
        // drei Eintraege je 12 MiB entpackt (je unter der Grenze), zusammen ueber 32 MiB: Abbruch bei Gesamt + 1
        byte[] nullen = new byte[12 * 1024 * 1024];
        BoeseArchive.Zip z = new BoeseArchive.Zip();
        for (int i = 0; i < 4; i++) {
            BoeseArchive.Eintrag e = new BoeseArchive.Eintrag("word/teil" + i + ".xml", new byte[0]);
            deflate(e, nullen);
            z.eintraege.add(e);
        }
        long[] gezaehlt = new long[1];
        DateiAbgelehnt e = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> OfficeTestHilfe.abgelehnt(() -> ZipLeser.lesen(z.bytes(), gezaehlt)));
        assertEquals(Ablehnung.ARCHIVGRENZEN, e.grund());
        assertEquals((long) ZipLeser.MAX_ENTPACKT_GESAMT + 1, gezaehlt[0]);
    }

    private static void deflate(BoeseArchive.Eintrag e, byte[] daten) {
        java.util.zip.Deflater d = new java.util.zip.Deflater(9, true);
        d.setInput(daten);
        d.finish();
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        byte[] puffer = new byte[65_536];
        while (!d.finished()) {
            aus.write(puffer, 0, d.deflate(puffer));
        }
        d.end();
        CRC32 c = new CRC32();
        c.update(daten);
        e.daten = daten;
        e.gepackt = aus.toByteArray();
        e.methode = 8;
        e.crc = c.getValue();
        e.cSize = e.gepackt.length;
        e.uSize = daten.length;
    }

    // ------------------------------------------------------------------ Robustheit

    @Test
    void beschaedigteArchiveEndenImmerAlsDateiAbgelehntOderGelesen_nieAlsAndereAusnahme() {
        Random zufall = new Random(20261212L);
        List<byte[]> basen = List.of(BoeseArchive.kontrolleBytes(),
                new OoxmlBaukasten.Docx().absatz("Betriebshandbuch").tabelle(new String[][] {{"a", "b"}}).bytes(),
                mitBeschreiber("<a/>".getBytes(StandardCharsets.UTF_8), true, 0));
        int abgelehnt = 0;
        int gelesen = 0;
        for (byte[] basis : basen) {
            for (int i = 0; i < 1500; i++) {
                byte[] kopie = basis.clone();
                int aenderungen = 1 + zufall.nextInt(3);
                for (int k = 0; k < aenderungen; k++) {
                    kopie[zufall.nextInt(kopie.length)] = (byte) zufall.nextInt(256);
                }
                try {
                    ZipLeser.lesen(kopie);
                    gelesen++;
                } catch (DateiAbgelehnt e) {
                    abgelehnt++;
                    OfficeTestHilfe.ohneSpur(e);
                } catch (RuntimeException | Error e) {
                    throw new AssertionError("Unerwartete Ausnahme " + e.getClass().getName(), e);
                }
            }
        }
        assertTrue(abgelehnt > 1000, "die meisten Veraenderungen werden abgelehnt: " + abgelehnt);
        assertTrue(gelesen + abgelehnt == 4500);
    }

    @Test
    void teilHatKeinenNamenImText() throws DateiAbgelehnt {
        for (ZipLeser.Teil t : ZipLeser.lesen(BoeseArchive.kontrolleBytes())) {
            assertFalse(t.toString().contains("word"));
            assertFalse(t.toString().contains(t.name()));
        }
    }
}
