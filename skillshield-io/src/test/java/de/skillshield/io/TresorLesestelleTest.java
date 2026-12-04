package de.skillshield.io;

import static de.skillshield.io.TresorDateiTestHilfe.OHNE_FOLGEN;
import static de.skillshield.io.TresorDateiTestHilfe.gleich;
import static de.skillshield.io.TresorDateiTestHilfe.inhalt;
import static de.skillshield.io.TresorDateiTestHilfe.namen;
import static de.skillshield.io.TresorDateiTestHilfe.symbolischerLink;
import static de.skillshield.io.TresorDateiTestHilfe.verbindungspunkt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die einzige Lesestelle der Tresordatei (tresor-grundlage T-5, Plan 1.7; AK-9 (Groesse), AK-10, AK-23 (Strom),
 * AK-27, AK-28). Alle Dateien liegen in {@code @TempDir}; Verbindungspunkte entstehen mit {@code mklink /J} und
 * werden im {@code finally} entfernt, symbolische Links nur mit Annahme (unter Windows meist "nicht geprueft").
 * Meldungen nennen nur Fall-IDs, nie Pfade oder Inhalt; der Inhalt wird nie mit {@code assertArrayEquals} verglichen.
 */
class TresorLesestelleTest {

    @TempDir
    Path wurzel;

    private Path tresorordner() throws IOException {
        return Files.createDirectory(wurzel.resolve("SkillShield"));
    }

    private static Path datei(Path ordner) {
        return ordner.resolve(TresorAblage.DATEINAME);
    }

    /** Eine Ausnahme der Lesestelle: fester Text, keine Ursache, nichts Unterdrueckt, kein Pfad. */
    private void erwarteFesteAusnahme(IOException e) {
        assertEquals("Tresordatei", e.getMessage());
        assertNull(e.getCause(), "keine weitergereichte Ursache");
        assertEquals(0, e.getSuppressed().length, "nichts unterdrueckt");
        assertFalse(e.toString().contains(wurzel.toString()), "kein Pfad im Text");
        assertFalse(e.toString().contains(System.getProperty("user.name", "?")), "kein Benutzername im Text");
    }

    private IOException lesenScheitert(Path ordner) {
        IOException e = assertThrows(IOException.class, () -> TresorLesestelle.lesen(ordner));
        erwarteFesteAusnahme(e);
        return e;
    }

    /** Ein Strom, der zaehlt, wie viele Byte gelesen wurden, und weiss, ob er geschlossen ist; ohne Ende. */
    private static final class ZaehlStrom extends InputStream {
        private final AtomicLong gelesen = new AtomicLong();
        private final AtomicBoolean zu = new AtomicBoolean();
        private final long grenze;

        private ZaehlStrom(long grenze) {
            this.grenze = grenze;
        }

        @Override
        public int read() {
            if (gelesen.get() >= grenze) {
                return -1;
            }
            gelesen.incrementAndGet();
            return 0;
        }

        @Override
        public int read(byte[] b, int off, int len) {
            long rest = grenze - gelesen.get();
            if (rest <= 0) {
                return -1;
            }
            int n = (int) Math.min(len, rest);
            gelesen.addAndGet(n);
            return n;
        }

        @Override
        public void close() {
            zu.set(true);
        }
    }

    // ------------------------------------------------------------------ fehlt

    @Test
    void ordnerFehlt_keinTresor() throws IOException {
        assertTrue(TresorLesestelle.lesen(wurzel.resolve("gibt-es-nicht")).isEmpty());
    }

    @Test
    void elternordnerFehlt_keinTresor_nichtsAngelegt() throws IOException {
        Path ordner = wurzel.resolve("a").resolve("b").resolve("SkillShield");

        assertTrue(TresorLesestelle.lesen(ordner).isEmpty());
        assertEquals(List.of(), namen(wurzel), "nichts wurde angelegt");
    }

    @Test
    void dateiFehlt_keinTresor() throws IOException {
        assertTrue(TresorLesestelle.lesen(tresorordner()).isEmpty());
    }

    // ------------------------------------------------------------------ normaler Fall, Grenzen

    @Test
    void normaleDatei_wirdByteGleichGelesen_undNichtsWirdVeraendert() throws IOException {
        Path ordner = tresorordner();
        byte[] inhalt = inhalt(4097, 1);
        Files.write(datei(ordner), inhalt);
        Files.setLastModifiedTime(datei(ordner), FileTime.fromMillis(1_000_000_000_000L));
        List<String> vorher = namen(ordner);

        Optional<byte[]> gelesen = TresorLesestelle.lesen(ordner);

        assertTrue(gelesen.isPresent());
        assertTrue(gleich(inhalt, gelesen.get()), "Inhalt byte-gleich");
        assertEquals(vorher, namen(ordner), "nichts angelegt oder geloescht");
        assertTrue(gleich(inhalt, Files.readAllBytes(datei(ordner))), "Datei unveraendert");
        assertEquals(1_000_000_000_000L, Files.getLastModifiedTime(datei(ordner)).toMillis(), "Zeit unveraendert");
    }

    @Test
    void leereDatei_wirdAlsLeereByteFolgeGeliefert_dieDeutungIstSacheDesTresors() throws IOException {
        Path ordner = tresorordner();
        Files.write(datei(ordner), new byte[0]);

        Optional<byte[]> gelesen = TresorLesestelle.lesen(ordner);

        assertTrue(gelesen.isPresent());
        assertEquals(0, gelesen.get().length);
    }

    @Test
    void groessteZulaessigeDatei_wirdGelesen_eineMehrNicht() throws IOException {
        Path ordner = tresorordner();
        byte[] genau = inhalt(TresorLesestelle.MAX_DATEI, 2);
        Files.write(datei(ordner), genau);

        assertTrue(gleich(genau, TresorLesestelle.lesen(ordner).orElseThrow()), "1 049 600 Byte werden gelesen");

        Files.write(datei(ordner), inhalt(TresorLesestelle.MAX_DATEI + 1, 2));

        lesenScheitert(ordner);
    }

    @Test
    void zuGrosseDatei_wirdOhneOeffnenAbgelehnt() throws IOException {
        Path ordner = tresorordner();
        Files.write(datei(ordner), inhalt(TresorLesestelle.MAX_DATEI + 1, 3));
        AtomicLong oeffnungen = new AtomicLong();
        TresorLesestelle.Oeffner zaehler = d -> {
            oeffnungen.incrementAndGet();
            return Files.newInputStream(d);
        };

        IOException e = assertThrows(IOException.class, () -> TresorLesestelle.lesen(ordner, zaehler));

        erwarteFesteAusnahme(e);
        assertEquals(0L, oeffnungen.get(), "die Datei wurde nie geoeffnet");
    }

    @Test
    void dateiWaechstNachDerPruefung_esWirdNieMehrAlsDieGrenzeGelesen() throws IOException {
        Path ordner = tresorordner();
        Files.write(datei(ordner), inhalt(10, 4));
        ZaehlStrom strom = new ZaehlStrom(Long.MAX_VALUE);

        IOException e = assertThrows(IOException.class, () -> TresorLesestelle.lesen(ordner, d -> strom));

        erwarteFesteAusnahme(e);
        assertTrue(strom.gelesen.get() <= TresorLesestelle.MAX_LESEN, "hoechstens 1 049 601 Byte gelesen");
        assertTrue(strom.zu.get(), "der Strom wurde geschlossen");
    }

    @Test
    void stromVonEinemGibibyte_wirdNachHoechstens1049601ByteAbgebrochen() throws IOException {
        ZaehlStrom strom = new ZaehlStrom(1L << 30);

        IOException e = assertThrows(IOException.class, () -> TresorLesestelle.lesen(strom));

        erwarteFesteAusnahme(e);
        assertEquals(1_049_601L, TresorLesestelle.MAX_LESEN);
        assertTrue(strom.gelesen.get() <= 1_049_601L, "gelesen: hoechstens 1 049 601 Byte, nicht ein Gibibyte");
    }

    @Test
    void stromMitGenauDerGrenze_wirdGeliefert() throws IOException {
        ZaehlStrom strom = new ZaehlStrom(TresorLesestelle.MAX_DATEI);

        assertEquals(TresorLesestelle.MAX_DATEI, TresorLesestelle.lesen(strom).length);
    }

    @Test
    void derStromWirdVorDemRueckgabeGeschlossen_auchBeiFehler() throws IOException {
        Path ordner = tresorordner();
        Files.write(datei(ordner), inhalt(100, 5));
        ZaehlStrom gut = new ZaehlStrom(100);
        ZaehlStrom zuViel = new ZaehlStrom(Long.MAX_VALUE);

        assertEquals(100, TresorLesestelle.lesen(ordner, d -> gut).orElseThrow().length);
        assertTrue(gut.zu.get(), "geschlossen nach Erfolg");
        assertThrows(IOException.class, () -> TresorLesestelle.lesen(ordner, d -> zuViel));
        assertTrue(zuViel.zu.get(), "geschlossen nach Fehler");
    }

    @Test
    void ausnahmenDerOeffnungOderDesLesens_werdenZuFestemTextOhneUrsache() throws IOException {
        Path ordner = tresorordner();
        Files.write(datei(ordner), inhalt(10, 6));
        String geheimerPfad = wurzel.resolve("geheim-nutzer").toString();

        erwarteFesteAusnahme(assertThrows(IOException.class,
                () -> TresorLesestelle.lesen(ordner, d -> {
                    throw new IOException(geheimerPfad);
                })));
        erwarteFesteAusnahme(assertThrows(IOException.class,
                () -> TresorLesestelle.lesen(ordner, d -> {
                    throw new SecurityException(geheimerPfad);
                })));
        erwarteFesteAusnahme(assertThrows(IOException.class,
                () -> TresorLesestelle.lesen(ordner, d -> {
                    throw new IllegalStateException(geheimerPfad);
                })));
        erwarteFesteAusnahme(assertThrows(IOException.class,
                () -> TresorLesestelle.lesen(ordner, d -> new InputStream() {
                    @Override
                    public int read() throws IOException {
                        throw new IOException(geheimerPfad);
                    }
                })));
    }

    // ------------------------------------------------------------------ keine normale Datei, kein normaler Ordner

    @Test
    void ordnerIstEineDatei_ausnahme() throws IOException {
        Files.write(wurzel.resolve("SkillShield"), inhalt(10, 7));

        lesenScheitert(wurzel.resolve("SkillShield"));
    }

    @Test
    void dateiIstEinOrdner_ausnahme_inhaltUnveraendert() throws IOException {
        Path ordner = tresorordner();
        Files.createDirectory(datei(ordner));
        Files.write(datei(ordner).resolve("x.bin"), inhalt(5, 8));

        lesenScheitert(ordner);

        assertTrue(Files.isRegularFile(datei(ordner).resolve("x.bin")), "Inhalt des Ordners bleibt");
    }

    @Test
    void elternKomponenteIstEineDatei_nieEinInhalt() throws IOException {
        Files.write(wurzel.resolve("datei"), inhalt(3, 9));
        Path ordner = wurzel.resolve("datei").resolve("SkillShield");

        // Windows meldet "Pfad nicht gefunden" (kein Tresor), POSIX "kein Verzeichnis" (Ausnahme): nie ein Inhalt
        try {
            assertTrue(TresorLesestelle.lesen(ordner).isEmpty(), "kein Tresor");
        } catch (IOException e) {
            erwarteFesteAusnahme(e);
        }
    }

    @Test
    void verbindungspunktAlsOrdner_keinZugriff() throws Exception {
        Path echt = tresorordner();
        Files.write(datei(echt), inhalt(50, 10));
        Path punkt = verbindungspunkt(wurzel.resolve("punkt"), echt);
        try {
            lesenScheitert(punkt);
        } finally {
            Files.delete(punkt);
        }
        assertTrue(gleich(inhalt(50, 10), Files.readAllBytes(datei(echt))), "das Ziel des Punkts blieb unveraendert");
    }

    @Test
    void verbindungspunktAlsDatei_keinZugriff() throws Exception {
        Path ordner = tresorordner();
        Path ziel = Files.createDirectory(wurzel.resolve("ziel"));
        Path punkt = verbindungspunkt(datei(ordner), ziel);
        try {
            lesenScheitert(ordner);
        } finally {
            Files.delete(punkt);
        }
        assertTrue(Files.isDirectory(ziel, OHNE_FOLGEN), "das Ziel des Punkts blieb bestehen");
    }

    @Test
    void symbolischerLinkAlsOrdner_keinZugriff_nurMitAnnahme() throws IOException {
        Path echt = tresorordner();
        Files.write(datei(echt), inhalt(50, 11));
        Path link = symbolischerLink(wurzel.resolve("link"), echt);

        lesenScheitert(link);

        assertTrue(gleich(inhalt(50, 11), Files.readAllBytes(datei(echt))));
    }

    @Test
    void symbolischerLinkAlsDatei_keinZugriff_nurMitAnnahme() throws IOException {
        Path ordner = tresorordner();
        Path echt = Files.write(wurzel.resolve("echt.bin"), inhalt(50, 12));
        symbolischerLink(datei(ordner), echt);

        lesenScheitert(ordner);

        assertTrue(gleich(inhalt(50, 12), Files.readAllBytes(echt)), "das Ziel des Links blieb unveraendert");
    }

    // Die Attributregel (Geraet, Pipe, Sonderfaelle: AK-27) steht in TresorDateiArt und wird in TresorDateiArtTest
    // geprueft; die Lesestelle benutzt sie, was der Quelltext-Waechter sicherstellt.
}
