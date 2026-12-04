package de.skillshield.io;

import static de.skillshield.io.TresorDateiTestHilfe.OHNE_FOLGEN;
import static de.skillshield.io.TresorDateiTestHilfe.gleich;
import static de.skillshield.io.TresorDateiTestHilfe.inhalt;
import static de.skillshield.io.TresorDateiTestHilfe.namen;
import static de.skillshield.io.TresorDateiTestHilfe.symbolischerLink;
import static de.skillshield.io.TresorDateiTestHilfe.verbindungspunkt;
import static de.skillshield.io.TresorDateiTestHilfe.windows;
import static de.skillshield.io.TresorDateiTestHilfe.zwischendateien;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.TresorSchreibstelle.Schritt;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die einzige Schreibstelle des Produkts (tresor-grundlage T-5, Plan 1.7, Nachtraege zu T-1 Punkt 1, 9 und 10 und zu
 * T-4 Punkt 6; AK-10, AK-25 bis AK-28, G-15 bis G-18). Alles arbeitet in {@code @TempDir}; nie wird in den echten
 * Benutzerbereich geschrieben. Fehler an jedem Schritt werden ueber den Stoer-Haken nachgestellt, die Wartezeit ueber
 * den Warte-Haken: Die Tests haengen nicht von der Uhr ab (ausser einer einzigen Messung des Programm-Wegs unter
 * Windows, die nur eine untere Grenze prueft). Verbindungspunkte entstehen mit {@code mklink /J} und werden im
 * {@code finally} entfernt; symbolische Links nur mit Annahme (unter Windows meist "nicht geprueft"). Meldungen
 * nennen nur Fall-IDs, nie Pfade oder Inhalt; Inhalte werden nie mit {@code assertArrayEquals} verglichen.
 */
class TresorSchreibstelleTest {

    private static final String DATEINAME = TresorAblage.DATEINAME;

    @TempDir
    Path wurzel;

    /** Der Tresorordner (noch nicht angelegt); sein Elternordner ist {@code wurzel} und besteht. */
    private Path ordner() {
        return wurzel.resolve("SkillShield");
    }

    private Path ziel() {
        return ordner().resolve(DATEINAME);
    }

    private Path ordnerAnlegen() throws IOException {
        return Files.createDirectory(ordner());
    }

    private static byte[] lesen(Path datei) throws IOException {
        return Files.readAllBytes(datei);
    }

    /** Fehler an einem Schritt: wird mit dem Schritt und der Nummer des Aufrufs dieses Schritts gerufen. */
    @FunctionalInterface
    private interface Fehler {
        void pruefe(Schritt schritt, int nummer) throws IOException;
    }

    /** Stoer- und Warte-Haken in einem: protokolliert alles und stellt auf Wunsch Fehler nach. */
    private static final class Haken implements TresorSchreibstelle.Stoerung, TresorSchreibstelle.Wartehaken {
        final List<Schritt> schritte = new ArrayList<>();
        final List<Integer> wartungen = new ArrayList<>();
        Fehler fehler = (schritt, nummer) -> { };
        Runnable beimWarten = () -> { };
        InterruptedException unterbrechung;
        RuntimeException wartenWirft;

        int anzahl(Schritt schritt) {
            return (int) schritte.stream().filter(s -> s == schritt).count();
        }

        @Override
        public void vor(Schritt schritt) throws IOException {
            schritte.add(schritt);
            fehler.pruefe(schritt, anzahl(schritt));
        }

        @Override
        public void warten(int versuch) throws InterruptedException {
            wartungen.add(versuch);
            beimWarten.run();
            if (unterbrechung != null) {
                throw unterbrechung;
            }
            if (wartenWirft != null) {
                throw wartenWirft;
            }
        }

        TresorSchreibstelle stelle() {
            return TresorSchreibstelle.mitHaken(this, this);
        }
    }

    private void erwarteFesteAusnahme(IOException e) {
        assertEquals("Tresordatei", e.getMessage());
        assertNull(e.getCause(), "keine weitergereichte Ursache");
        assertEquals(0, e.getSuppressed().length, "nichts unterdrueckt");
        assertFalse(e.toString().contains(wurzel.toString()), "kein Pfad im Text");
        assertFalse(e.toString().contains(System.getProperty("user.name", "?")), "kein Benutzername im Text");
    }

    private void ersetzenScheitert(TresorSchreibstelle stelle, Path ort, byte[] neu) {
        erwarteFesteAusnahme(assertThrows(IOException.class, () -> stelle.ersetzen(ort, neu)));
    }

    // ------------------------------------------------------------------ Normalfall

    @Test
    void konstanten_dreiVersuche_hundertMillisekunden_sechzehnReste() {
        assertEquals(3, TresorSchreibstelle.MAX_VERSUCHE);
        assertEquals(100, TresorSchreibstelle.WARTEZEIT_MS);
        assertEquals(16, TresorSchreibstelle.MAX_RESTE);
        assertEquals(16, TresorSchreibstelle.HEX_ZEICHEN);
        assertEquals("skillshield-tresor.bin.", TresorSchreibstelle.ANFANG);
        assertEquals(".neu", TresorSchreibstelle.ENDE);
    }

    @Test
    void neuanlage_legtDenOrdnerAnUndSchreibtDieDatei_keineZwischendateiBleibt() throws IOException {
        byte[] neu = inhalt(1000, 1);

        TresorSchreibstelle.imProgramm().ersetzen(ordner(), neu);

        assertTrue(Files.isDirectory(ordner(), OHNE_FOLGEN), "Ordner angelegt");
        assertTrue(gleich(neu, lesen(ziel())), "Inhalt byte-gleich");
        assertEquals(List.of(DATEINAME), namen(ordner()), "genau eine Datei, keine Zwischendatei");
    }

    @Test
    void ersetzen_ersetztEinVorhandenesZielVollstaendig() throws IOException {
        ordnerAnlegen();
        Files.write(ziel(), inhalt(500, 1));
        byte[] neu = inhalt(900, 2);

        TresorSchreibstelle.imProgramm().ersetzen(ordner(), neu);

        assertTrue(gleich(neu, lesen(ziel())), "neuer Inhalt");
        assertEquals(List.of(DATEINAME), namen(ordner()));
    }

    @Test
    void ersetzen_vieleGroessen_leerEinsZweiUngeradeUndEinMebibyte() throws IOException {
        for (int laenge : new int[] {0, 1, 2, 3, 77, 4097, 1_049_600}) {
            byte[] neu = inhalt(laenge, laenge);

            TresorSchreibstelle.imProgramm().ersetzen(ordner(), neu);

            assertTrue(gleich(neu, lesen(ziel())), "Laenge " + laenge);
            assertEquals(List.of(DATEINAME), namen(ordner()), "Laenge " + laenge);
        }
    }

    @Test
    void ablauf_dieSchritteInDerFestenReihenfolge() throws IOException {
        Haken haken = new Haken();

        haken.stelle().ersetzen(ordner(), inhalt(100, 1));

        assertEquals(List.of(Schritt.ORDNER_ANLEGEN, Schritt.AUFRAEUMEN, Schritt.ZWISCHENDATEI_ANLEGEN,
                Schritt.ERSTE_HAELFTE, Schritt.ZWEITE_HAELFTE, Schritt.SICHERN, Schritt.ERSETZEN,
                Schritt.AUFRAEUMEN), haken.schritte);
        assertEquals(List.of(), haken.wartungen, "ohne Fehler kein Warten");

        Haken zweiter = new Haken();
        zweiter.stelle().ersetzen(ordner(), inhalt(100, 2));

        assertEquals(List.of(Schritt.AUFRAEUMEN, Schritt.ZWISCHENDATEI_ANLEGEN, Schritt.ERSTE_HAELFTE,
                Schritt.ZWEITE_HAELFTE, Schritt.SICHERN, Schritt.ERSETZEN, Schritt.AUFRAEUMEN), zweiter.schritte,
                "bei vorhandenem Ordner wird er nicht noch einmal angelegt");
    }

    @Test
    void zwischendatei_liegtImSelbenOrdner_wirdInHaelftenGeschrieben_istVorDemVerschiebenVollstaendig()
            throws IOException {
        ordnerAnlegen();
        Files.write(ziel(), inhalt(300, 1));
        byte[] neu = inhalt(1001, 2);
        List<String> beobachtung = new ArrayList<>();
        Haken haken = new Haken();
        haken.fehler = (schritt, nummer) -> {
            if (schritt == Schritt.ERSTE_HAELFTE || schritt == Schritt.ZWEITE_HAELFTE || schritt == Schritt.SICHERN
                    || schritt == Schritt.ERSETZEN) {
                List<String> z = zwischendateien(ordner());
                Path zwischen = ordner().resolve(z.get(0));
                beobachtung.add(schritt + ":" + z.size() + ":" + Files.size(zwischen));
                if (schritt == Schritt.ERSETZEN) {
                    beobachtung.add(gleich(neu, lesen(zwischen)) ? "vollstaendig" : "unvollstaendig");
                    beobachtung.add(gleich(inhalt(300, 1), lesen(ziel())) ? "ziel-alt" : "ziel-veraendert");
                }
            }
        };

        haken.stelle().ersetzen(ordner(), neu);

        assertEquals(List.of("ERSTE_HAELFTE:1:0", "ZWEITE_HAELFTE:1:" + (neu.length / 2), "SICHERN:1:" + neu.length,
                "ERSETZEN:1:" + neu.length, "vollstaendig", "ziel-alt"), beobachtung);
        assertEquals(List.of(DATEINAME), namen(ordner()));
    }

    @Test
    void zwischendateinamen_sindZufaellig_16Hex_undPassenZumMuster() throws IOException {
        Set<String> gesehen = new HashSet<>();
        Haken haken = new Haken();
        haken.fehler = (schritt, nummer) -> {
            if (schritt == Schritt.ERSTE_HAELFTE) {
                List<String> z = zwischendateien(ordner());
                assertEquals(1, z.size());
                gesehen.add(z.get(0));
            }
        };
        for (int i = 0; i < 40; i++) {
            haken.stelle().ersetzen(ordner(), inhalt(10, i));
        }

        assertEquals(40, gesehen.size(), "jeder Aufruf hat einen eigenen Namen");
        for (String name : gesehen) {
            assertEquals(43, name.length());
            assertTrue(name.startsWith("skillshield-tresor.bin.") && name.endsWith(".neu"), "Anfang und Ende");
            assertTrue(TresorSchreibstelle.istZwischendateiname(name), "Muster");
        }
    }

    @Test
    void istZwischendateiname_nurExaktDasMuster() {
        String a = "skillshield-tresor.bin.";
        assertTrue(TresorSchreibstelle.istZwischendateiname(a + "0123456789abcdef.neu"));
        assertTrue(TresorSchreibstelle.istZwischendateiname(a + "ffffffffffffffff.neu"));
        assertTrue(TresorSchreibstelle.istZwischendateiname(a + "0000000000000000.neu"));
        assertFalse(TresorSchreibstelle.istZwischendateiname(a + "0123456789ABCDEF.neu"), "Grossbuchstaben");
        assertFalse(TresorSchreibstelle.istZwischendateiname(a + "0123456789abcde.neu"), "15 Zeichen");
        assertFalse(TresorSchreibstelle.istZwischendateiname(a + "0123456789abcdef0.neu"), "17 Zeichen");
        assertFalse(TresorSchreibstelle.istZwischendateiname(a + "0123456789abcdeg.neu"), "kein Hex");
        assertFalse(TresorSchreibstelle.istZwischendateiname(a + "0123456789abcdef.neu.bak"), "Anhang");
        assertFalse(TresorSchreibstelle.istZwischendateiname(a + "0123456789abcdef.tmp"), "andere Endung");
        assertFalse(TresorSchreibstelle.istZwischendateiname("x" + a + "0123456789abcdef.neu"), "Vorsilbe");
        assertFalse(TresorSchreibstelle.istZwischendateiname("skillshield-tresor.bin"), "die Tresordatei selbst");
        assertFalse(TresorSchreibstelle.istZwischendateiname("skillshield-profil.txt"), "das Profil");
        assertFalse(TresorSchreibstelle.istZwischendateiname(""), "leer");
        assertFalse(TresorSchreibstelle.istZwischendateiname(a + "0123456789abcdefä.neu"), "Umlaut");
    }

    // ------------------------------------------------------------------ Fehler an jedem Schritt (AK-26, AK-28)

    private record Lage(String name, boolean zielVorhanden, int laenge) {
    }

    private static final List<Lage> LAGEN = List.of(new Lage("einrichten", false, 77),
            new Lage("eintrag", true, 300), new Lage("aendern", true, 1000), new Lage("ruecksetzen", true, 64));

    private static final List<Schritt> SCHRITTE = List.of(Schritt.ORDNER_ANLEGEN, Schritt.ZWISCHENDATEI_ANLEGEN,
            Schritt.ERSTE_HAELFTE, Schritt.ZWEITE_HAELFTE, Schritt.SICHERN, Schritt.ERSETZEN);

    private static IOException fehlerart(int art) {
        return switch (art) {
            case 0 -> new IOException("allgemein");
            case 1 -> new FileSystemException("x", null, "Datentraeger voll");
            case 2 -> new AccessDeniedException("x", null, "kein Schreibrecht");
            default -> new NoSuchFileException("x");
        };
    }

    @Test
    void fehlerAnJedemSchritt_alterStandBleibt_keineZwischendatei() throws IOException {
        int faelle = 0;
        for (Lage lage : LAGEN) {
            for (Schritt schritt : SCHRITTE) {
                if (schritt == Schritt.ORDNER_ANLEGEN && lage.zielVorhanden()) {
                    continue; // der Ordner besteht schon: der Schritt kommt nicht vor
                }
                for (int art = 0; art < 5; art++) {
                    faelle++;
                    Path fall = Files.createDirectory(wurzel.resolve("fall" + faelle));
                    Path ort = fall.resolve("SkillShield");
                    byte[] alt = inhalt(200, 1);
                    if (lage.zielVorhanden()) {
                        Files.createDirectory(ort);
                        Files.write(ort.resolve(DATEINAME), alt);
                    }
                    Haken haken = new Haken();
                    final int fehlerArt = art;
                    haken.fehler = (s, n) -> {
                        if (s == schritt) {
                            if (fehlerArt == 4) {
                                throw new IllegalStateException("laufzeitfehler");
                            }
                            throw fehlerart(fehlerArt);
                        }
                    };
                    String id = lage.name() + "/" + schritt + "/" + art;

                    ersetzenScheitert(haken.stelle(), ort, inhalt(lage.laenge(), 9));

                    if (lage.zielVorhanden()) {
                        assertTrue(gleich(alt, lesen(ort.resolve(DATEINAME))), "alter Stand byte-gleich: " + id);
                        assertEquals(List.of(DATEINAME), namen(ort), "keine Zwischendatei: " + id);
                    } else if (schritt == Schritt.ORDNER_ANLEGEN) {
                        assertFalse(Files.exists(ort, OHNE_FOLGEN), "Ordner nicht angelegt: " + id);
                    } else {
                        assertEquals(List.of(), namen(ort), "keine Datei, keine Zwischendatei: " + id);
                    }
                }
            }
        }
        assertTrue(faelle >= 100, "alle Faelle gelaufen: " + faelle);
    }

    @Test
    void ordnerNichtAnlegbar_elternordnerFehlt_wirdNieAngelegt() throws IOException {
        Path ort = wurzel.resolve("gibt-es-nicht").resolve("SkillShield");

        ersetzenScheitert(TresorSchreibstelle.imProgramm(), ort, inhalt(10, 1));

        assertEquals(List.of(), namen(wurzel), "weder der Elternordner noch der Tresorordner wurde angelegt");
    }

    @Test
    void elternordnerIstEineDatei_ausnahme_nichtsVeraendert() throws IOException {
        Files.write(wurzel.resolve("datei"), inhalt(5, 1));

        ersetzenScheitert(TresorSchreibstelle.imProgramm(), wurzel.resolve("datei").resolve("SkillShield"),
                inhalt(10, 1));

        assertTrue(gleich(inhalt(5, 1), lesen(wurzel.resolve("datei"))));
        assertEquals(List.of("datei"), namen(wurzel));
    }

    @Test
    void ohneOrdnerOderOhneInhalt_ausnahme() {
        TresorSchreibstelle stelle = TresorSchreibstelle.imProgramm();

        ersetzenScheitert(stelle, null, inhalt(1, 1));
        ersetzenScheitert(stelle, ordner(), null);
        ersetzenScheitert(stelle, wurzel.getRoot(), inhalt(1, 1));
    }

    // ------------------------------------------------------------------ Wiederholregel (Nachtrag zu T-1, Punkt 1)

    @Test
    void i_dauerhaftVerweigert_genauDreiVersuche_zweiMalWarten_alterStandBleibt() throws IOException {
        ordnerAnlegen();
        byte[] alt = inhalt(400, 1);
        Files.write(ziel(), alt);
        Haken haken = new Haken();
        haken.fehler = (s, n) -> {
            if (s == Schritt.ERSETZEN) {
                throw new AccessDeniedException("x");
            }
        };

        ersetzenScheitert(haken.stelle(), ordner(), inhalt(900, 2));

        assertEquals(3, haken.anzahl(Schritt.ERSETZEN), "genau 3 Versuche");
        assertEquals(List.of(1, 2), haken.wartungen, "genau 2 Aufrufe des Warte-Hakens, mit der Nummer des Versuchs");
        assertTrue(gleich(alt, lesen(ziel())), "Ziel byte-gleich");
        assertEquals(List.of(DATEINAME), namen(ordner()), "keine Zwischendatei");
    }

    @Test
    void wiederholung_zweiterVersuchGelingt_dieselbeZwischendateiNichtsNeuGeschrieben() throws IOException {
        ordnerAnlegen();
        Files.write(ziel(), inhalt(400, 1));
        byte[] neu = inhalt(900, 2);
        List<String> namenBeiVersuch = new ArrayList<>();
        List<FileTime> zeitBeiVersuch = new ArrayList<>();
        Haken haken = new Haken();
        haken.fehler = (s, n) -> {
            if (s == Schritt.ERSETZEN) {
                List<String> z = zwischendateien(ordner());
                namenBeiVersuch.add(String.join(",", z));
                zeitBeiVersuch.add(Files.getLastModifiedTime(ordner().resolve(z.get(0))));
                assertTrue(gleich(neu, lesen(ordner().resolve(z.get(0)))), "vollstaendig bei Versuch " + n);
                if (n < 3) {
                    throw new AccessDeniedException("x");
                }
            }
        };

        haken.stelle().ersetzen(ordner(), neu);

        assertEquals(3, haken.anzahl(Schritt.ERSETZEN), "zwei Verweigerungen, dann gelingt Versuch 3");
        assertEquals(List.of(1, 2), haken.wartungen);
        assertEquals(1, new HashSet<>(namenBeiVersuch).size(), "bei jedem Versuch dieselbe Zwischendatei");
        assertEquals(1, new HashSet<>(zeitBeiVersuch).size(), "und sie wurde nicht neu geschrieben");
        assertEquals(1, haken.anzahl(Schritt.ZWISCHENDATEI_ANLEGEN), "keine neue Zwischendatei");
        assertEquals(1, haken.anzahl(Schritt.ERSTE_HAELFTE), "nichts neu geschrieben");
        assertEquals(1, haken.anzahl(Schritt.ZWEITE_HAELFTE), "nichts neu geschrieben");
        assertEquals(1, haken.anzahl(Schritt.SICHERN), "nicht noch einmal gesichert");
        assertTrue(gleich(neu, lesen(ziel())), "neuer Inhalt lesbar");
        assertEquals(List.of(DATEINAME), namen(ordner()));
    }

    @Test
    void ii_zweiterVersuchGelingt_nachEinemWarten() throws IOException {
        ordnerAnlegen();
        Files.write(ziel(), inhalt(400, 1));
        Haken haken = new Haken();
        haken.fehler = (s, n) -> {
            if (s == Schritt.ERSETZEN && n == 1) {
                throw new AccessDeniedException("x");
            }
        };

        haken.stelle().ersetzen(ordner(), inhalt(77, 5));

        assertEquals(2, haken.anzahl(Schritt.ERSETZEN));
        assertEquals(List.of(1), haken.wartungen);
        assertTrue(gleich(inhalt(77, 5), lesen(ziel())));
    }

    @Test
    void iii_nichtAtomarUnterstuetzt_einVersuch_keinWarten_keinAusweichen() throws IOException {
        ordnerAnlegen();
        byte[] alt = inhalt(400, 1);
        Files.write(ziel(), alt);
        List<IOException> andere = List.of(new AtomicMoveNotSupportedException("a", "b", "x"),
                new FileSystemException("allgemein"), new IOException("io"), new NoSuchFileException("x"),
                new FileAlreadyExistsException("x"));
        for (IOException ausnahme : andere) {
            Haken haken = new Haken();
            haken.fehler = (s, n) -> {
                if (s == Schritt.ERSETZEN) {
                    throw ausnahme;
                }
            };

            ersetzenScheitert(haken.stelle(), ordner(), inhalt(900, 2));

            String id = ausnahme.getClass().getSimpleName();
            assertEquals(1, haken.anzahl(Schritt.ERSETZEN), "genau 1 Versuch: " + id);
            assertEquals(List.of(), haken.wartungen, "kein Aufruf des Warte-Hakens: " + id);
            assertTrue(gleich(alt, lesen(ziel())), "Ziel byte-gleich, kein Ausweichen ohne ATOMIC_MOVE: " + id);
            assertEquals(List.of(DATEINAME), namen(ordner()), "keine Zwischendatei, keine Kopie: " + id);
        }
    }

    @Test
    void unterbrechungImWarten_flagWiederhergestellt_keinWeitererVersuch() throws IOException {
        ordnerAnlegen();
        byte[] alt = inhalt(400, 1);
        Files.write(ziel(), alt);
        Haken haken = new Haken();
        haken.fehler = (s, n) -> {
            if (s == Schritt.ERSETZEN) {
                throw new AccessDeniedException("x");
            }
        };
        haken.unterbrechung = new InterruptedException("unterbrochen");
        try {
            ersetzenScheitert(haken.stelle(), ordner(), inhalt(900, 2));

            assertTrue(Thread.currentThread().isInterrupted(), "das Unterbrechungs-Flag ist wiederhergestellt");
        } finally {
            Thread.interrupted(); // Flag loeschen, damit es nicht in andere Tests hineinwirkt
        }

        assertEquals(1, haken.anzahl(Schritt.ERSETZEN), "kein weiterer Versuch");
        assertEquals(List.of(1), haken.wartungen);
        assertTrue(gleich(alt, lesen(ziel())), "Ziel byte-gleich");
        assertEquals(List.of(DATEINAME), namen(ordner()), "Zwischendatei entfernt");
    }

    @Test
    void werfenderWarteHaken_zwischendateiWirdTrotzdemGeloescht() throws IOException {
        ordnerAnlegen();
        byte[] alt = inhalt(400, 1);
        Files.write(ziel(), alt);
        Haken haken = new Haken();
        haken.fehler = (s, n) -> {
            if (s == Schritt.ERSETZEN) {
                throw new AccessDeniedException("x");
            }
        };
        haken.wartenWirft = new IllegalStateException("haken kaputt");

        ersetzenScheitert(haken.stelle(), ordner(), inhalt(900, 2));

        assertEquals(1, haken.anzahl(Schritt.ERSETZEN));
        assertTrue(gleich(alt, lesen(ziel())));
        assertEquals(List.of(DATEINAME), namen(ordner()), "das finally hat die eigene Zwischendatei geloescht");
    }

    @Test
    void echteVerweigerung_offenerLesestromAufDemZiel_dreiVersuche_unterWindows() throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows gemessen: nicht geprueft");
        ordnerAnlegen();
        byte[] alt = inhalt(400, 1);
        Files.write(ziel(), alt);
        Haken haken = new Haken();

        try (InputStream offen = Files.newInputStream(ziel())) {
            ersetzenScheitert(haken.stelle(), ordner(), inhalt(900, 2));

            assertEquals(alt[0] & 0xff, offen.read(), "der Strom blieb benutzbar und liest den alten Inhalt");
        }

        assertEquals(3, haken.anzahl(Schritt.ERSETZEN), "genau 3 Versuche");
        assertEquals(List.of(1, 2), haken.wartungen, "2 Aufrufe des Warte-Hakens");
        assertTrue(gleich(alt, lesen(ziel())), "Zieldatei byte-gleich");
        assertEquals(List.of(DATEINAME), namen(ordner()), "keine Zwischendatei uebrig");
    }

    @Test
    void echteVerweigerung_hakenSchliesstDenStoerendenStrom_versuchZweiGelingt_unterWindows() throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows gemessen: nicht geprueft");
        ordnerAnlegen();
        Files.write(ziel(), inhalt(400, 1));
        byte[] neu = inhalt(900, 2);
        InputStream[] offen = {Files.newInputStream(ziel())};
        Haken haken = new Haken();
        haken.beimWarten = () -> {
            try {
                offen[0].close();
            } catch (IOException e) {
                throw new IllegalStateException("schliessen");
            }
        };
        try {
            haken.stelle().ersetzen(ordner(), neu);
        } finally {
            offen[0].close();
        }

        assertEquals(2, haken.anzahl(Schritt.ERSETZEN), "Versuch 2 gelingt");
        assertEquals(List.of(1), haken.wartungen);
        assertTrue(gleich(neu, lesen(ziel())), "neuer Inhalt lesbar");
        assertEquals(List.of(DATEINAME), namen(ordner()));
    }

    @Test
    void echteVerweigerung_schreibgeschuetztesZiel_dreiVersuche_unterWindows() throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows gemessen: nicht geprueft");
        ordnerAnlegen();
        byte[] alt = inhalt(400, 1);
        Files.write(ziel(), alt);
        Files.setAttribute(ziel(), "dos:readonly", true);
        Haken haken = new Haken();
        try {
            ersetzenScheitert(haken.stelle(), ordner(), inhalt(900, 2));
            assertEquals(3, haken.anzahl(Schritt.ERSETZEN));
            assertEquals(List.of(1, 2), haken.wartungen);
            assertTrue(gleich(alt, lesen(ziel())), "Ziel unveraendert");
        } finally {
            Files.setAttribute(ziel(), "dos:readonly", false);
        }
        assertEquals(List.of(DATEINAME), namen(ordner()), "keine Zwischendatei");
    }

    @Test
    void programmWeg_wartetEchte100Millisekunden_unterWindows() throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows gemessen: nicht geprueft");
        ordnerAnlegen();
        Files.write(ziel(), inhalt(400, 1));
        long beginn;
        try (InputStream offen = Files.newInputStream(ziel())) {
            beginn = System.nanoTime();
            ersetzenScheitert(TresorSchreibstelle.imProgramm(), ordner(), inhalt(900, 2));
        }
        long dauerMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - beginn);

        // zweimal 100 ms; nur die untere Grenze (mit Toleranz fuer die Uhrenaufloesung) wird geprueft
        assertTrue(dauerMs >= 150, "es wurde zweimal gewartet");
        assertEquals(List.of(DATEINAME), namen(ordner()));
    }

    // ------------------------------------------------------------------ nach dem Verschieben nie werfen (T-4, Punkt 6)

    @Test
    void nachGelungenemVerschieben_wirftErsetzenNie_fehlerImAufraeumenWerdenVerschluckt() throws IOException {
        List<IOException> ausnahmen = List.of(new IOException("io"), new AccessDeniedException("x"),
                new FileSystemException("x"));
        for (IOException ausnahme : ausnahmen) {
            // nur der Durchgang NACH dem Verschieben scheitert (der zweite Aufruf des Schritts)
            Haken nach = new Haken();
            nach.fehler = (s, n) -> {
                if (s == Schritt.AUFRAEUMEN && n == 2) {
                    throw ausnahme;
                }
            };
            byte[] neu = inhalt(333, ausnahme.hashCode());

            nach.stelle().ersetzen(ordner(), neu);

            assertEquals(2, nach.anzahl(Schritt.AUFRAEUMEN), "der Durchgang danach lief");
            assertTrue(gleich(neu, lesen(ziel())), "der neue Stand liegt in der Datei");
        }
        Haken laufzeit = new Haken();
        laufzeit.fehler = (s, n) -> {
            if (s == Schritt.AUFRAEUMEN) {
                throw new IllegalStateException("aufraeumen");
            }
        };
        byte[] neu = inhalt(40, 7);

        laufzeit.stelle().ersetzen(ordner(), neu);

        assertEquals(2, laufzeit.anzahl(Schritt.AUFRAEUMEN), "beide Durchgaenge scheiterten und wurden verschluckt");
        assertTrue(gleich(neu, lesen(ziel())), "neuer Stand");
        assertEquals(List.of(DATEINAME), namen(ordner()));
    }

    @Test
    void aufraeumFehlerVorDemSchreiben_verhindertDasSpeichernNicht() throws IOException {
        ordnerAnlegen();
        Files.write(ziel(), inhalt(100, 1));
        for (IOException ausnahme : List.of(new IOException("io"), new AccessDeniedException("x"),
                new FileSystemException("x"))) {
            // nur der erste Durchgang (vor dem Schreiben) scheitert
            Haken vor = new Haken();
            vor.fehler = (s, n) -> {
                if (s == Schritt.AUFRAEUMEN && n == 1) {
                    throw ausnahme;
                }
            };
            byte[] neu = inhalt(150, ausnahme.hashCode());

            vor.stelle().ersetzen(ordner(), neu);

            assertTrue(gleich(neu, lesen(ziel())), "trotz Fehler im ersten Aufraeumen gespeichert");
            assertEquals(List.of(DATEINAME), namen(ordner()));
            assertEquals(2, vor.anzahl(Schritt.AUFRAEUMEN));
        }
    }

    @Test
    void nachGelungenemVerschieben_echterFehlerImAufraeumen_schreibgeschuetzterRest_unterWindows()
            throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows gemessen: nicht geprueft");
        ordnerAnlegen();
        Path rest = ordner().resolve("skillshield-tresor.bin.0123456789abcdef.neu");
        Files.write(rest, inhalt(10, 1));
        Files.setAttribute(rest, "dos:readonly", true);
        byte[] neu = inhalt(55, 3);
        try {
            TresorSchreibstelle.imProgramm().ersetzen(ordner(), neu);

            assertTrue(gleich(neu, lesen(ziel())), "gespeichert, kein Fehler trotz nicht loeschbarem Rest");
            assertTrue(Files.exists(rest), "der Rest blieb liegen (Loeschen scheiterte, verschluckt)");
        } finally {
            Files.setAttribute(rest, "dos:readonly", false);
        }
    }

    // ------------------------------------------------------------------ Aufraeumen (Plan 1.7 Schritt 4, Punkt 8/9)

    private static final String RESTMUSTER_A = "skillshield-tresor.bin.0123456789abcdef.neu";
    private static final String RESTMUSTER_B = "skillshield-tresor.bin.fedcba9876543210.neu";
    private static final String RESTMUSTER_C = "skillshield-tresor.bin.00000000ffffffff.neu";

    @Test
    void reste_nachMusterWerdenEntfernt_aehnlichBenannteDateienUndOrdnerBleiben() throws IOException {
        ordnerAnlegen();
        Files.write(ziel(), inhalt(100, 1));
        for (String name : List.of(RESTMUSTER_A, RESTMUSTER_B, RESTMUSTER_C)) {
            Files.write(ordner().resolve(name), inhalt(20, 2));
        }
        // Grossbuchstaben mit einem anderen Hex-Wert: NTFS unterscheidet Gross- und Kleinschreibung nicht
        List<String> bleiben = List.of("skillshield-tresor.bin.89ABCDEF01234567.neu",
                "skillshield-tresor.bin.0123456789abcde.neu", "skillshield-tresor.bin.0123456789abcdef0.neu",
                "skillshield-tresor.bin.0123456789abcdeg.neu", "skillshield-tresor.bin.0123456789abcdef.neu.bak",
                "skillshield-tresor.bin.0123456789abcdef.tmp", "x-skillshield-tresor.bin.0123456789abcdef.neu",
                "skillshield-tresor.bin.alt", "skillshield-profil.txt", "andere.neu");
        for (String name : bleiben) {
            Files.write(ordner().resolve(name), inhalt(30, name.length()));
        }
        Path ordnerMitMuster = Files.createDirectory(ordner().resolve("skillshield-tresor.bin.1111111111111111.neu"));
        Files.write(ordnerMitMuster.resolve("innen.bin"), inhalt(4, 4));
        byte[] neu = inhalt(150, 5);

        TresorSchreibstelle.imProgramm().ersetzen(ordner(), neu);

        List<String> erwartet = new ArrayList<>(bleiben);
        erwartet.add(DATEINAME);
        erwartet.add("skillshield-tresor.bin.1111111111111111.neu");
        erwartet.sort(null);
        assertEquals(erwartet, namen(ordner()), "nur die drei normalen Dateien mit dem Muster sind weg");
        for (String name : bleiben) {
            assertTrue(gleich(inhalt(30, name.length()), lesen(ordner().resolve(name))), "unveraendert: " + name);
        }
        assertTrue(Files.isRegularFile(ordnerMitMuster.resolve("innen.bin")), "der Ordner mit dem Muster blieb");
        assertTrue(gleich(neu, lesen(ziel())));
    }

    @Test
    void reste_hoechstens16JeAufruf() throws IOException {
        ordnerAnlegen();
        for (int i = 0; i < 20; i++) {
            Files.write(ordner().resolve(String.format("skillshield-tresor.bin.%016x.neu", i)), inhalt(5, i));
        }

        TresorSchreibstelle.imProgramm().ersetzen(ordner(), inhalt(10, 1));

        assertEquals(4, zwischendateien(ordner()).size(), "von 20 Resten sind nach einem Aufruf 16 weg, 4 bleiben");

        TresorSchreibstelle.imProgramm().ersetzen(ordner(), inhalt(10, 2));

        assertEquals(List.of(), zwischendateien(ordner()), "der naechste Aufruf raeumt den Rest");
    }

    @Test
    void reste_linksUndVerbindungspunkteMitMusterBleibenUnberuehrt() throws Exception {
        ordnerAnlegen();
        Path fremd = Files.write(wurzel.resolve("fremd.bin"), inhalt(9, 1));
        Path ziel = Files.createDirectory(wurzel.resolve("ziel-ordner"));
        Files.write(ziel.resolve("innen.bin"), inhalt(4, 4));
        Path punkt = verbindungspunkt(ordner().resolve(RESTMUSTER_A), ziel);
        try {
            TresorSchreibstelle.imProgramm().ersetzen(ordner(), inhalt(10, 1));

            assertTrue(Files.exists(punkt, OHNE_FOLGEN), "der Verbindungspunkt blieb");
            assertTrue(Files.isRegularFile(ziel.resolve("innen.bin")), "sein Ziel blieb unberuehrt");
        } finally {
            Files.delete(punkt);
        }
        assertTrue(gleich(inhalt(9, 1), lesen(fremd)));
    }

    @Test
    void reste_symbolischerLinkMitMusterBleibtUnberuehrt_nurMitAnnahme() throws IOException {
        ordnerAnlegen();
        Path fremd = Files.write(wurzel.resolve("fremd.bin"), inhalt(9, 1));
        Path link = symbolischerLink(ordner().resolve(RESTMUSTER_A), fremd);

        TresorSchreibstelle.imProgramm().ersetzen(ordner(), inhalt(10, 1));

        assertTrue(Files.isSymbolicLink(link), "der Link blieb");
        assertTrue(gleich(inhalt(9, 1), lesen(fremd)), "die fremde Datei blieb unveraendert");
    }

    @Test
    void nachErfolgreichemPasswortwechsel_liegenKeineZwischendateienMehrImOrdner() throws IOException {
        // Einrichten, Eintrag, Passwortwechsel, Ruecksetzen: vier Schreibvorgaenge hintereinander
        TresorSchreibstelle stelle = TresorSchreibstelle.imProgramm();
        stelle.ersetzen(ordner(), inhalt(77, 1));
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Einrichten");
        stelle.ersetzen(ordner(), inhalt(300, 2));
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Eintrag");

        // ein Rest eines frueheren Absturzes: der Schreibvorgang scheitert im Fenster und laesst eine Kopie liegen
        Haken absturz = new Haken();
        absturz.fehler = (s, n) -> {
            if (s == Schritt.ERSETZEN) {
                List<String> z = zwischendateien(ordner());
                Files.copy(ordner().resolve(z.get(0)), ordner().resolve(RESTMUSTER_C));
                throw new IOException("Absturz");
            }
        };
        ersetzenScheitert(absturz.stelle(), ordner(), inhalt(500, 3));
        assertEquals(List.of(RESTMUSTER_C), zwischendateien(ordner()), "der Rest liegt da (G-15)");

        byte[] neuesPasswort = inhalt(500, 4);
        stelle.ersetzen(ordner(), neuesPasswort);

        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Passwortwechsel: keine Zwischendatei (Muster)");
        assertTrue(gleich(neuesPasswort, lesen(ziel())));
        stelle.ersetzen(ordner(), inhalt(64, 5));
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Ruecksetzen");
    }

    // ------------------------------------------------------------------ Ziel, Ordner: Link, Ordner, Sonderfall

    @Test
    void zielIstEinOrdner_ausnahme_nichtsVeraendert() throws IOException {
        ordnerAnlegen();
        Files.createDirectory(ziel());
        Files.write(ziel().resolve("x.bin"), inhalt(8, 1));

        ersetzenScheitert(TresorSchreibstelle.imProgramm(), ordner(), inhalt(10, 1));

        assertTrue(gleich(inhalt(8, 1), lesen(ziel().resolve("x.bin"))), "Inhalt des Ordners bleibt");
        assertEquals(List.of(DATEINAME), namen(ordner()), "keine Zwischendatei");
    }

    @Test
    void tresorordnerIstEineDatei_ausnahme_nichtsVeraendert() throws IOException {
        Files.write(ordner(), inhalt(8, 1));

        ersetzenScheitert(TresorSchreibstelle.imProgramm(), ordner(), inhalt(10, 1));

        assertTrue(gleich(inhalt(8, 1), lesen(ordner())), "die Datei blieb");
        assertEquals(List.of("SkillShield"), namen(wurzel));
    }

    @Test
    void tresorordnerIstEinVerbindungspunkt_ausnahme_imZielNichtsAngelegt() throws Exception {
        Path echt = Files.createDirectory(wurzel.resolve("echt"));
        Files.write(echt.resolve(DATEINAME), inhalt(50, 1));
        Path punkt = verbindungspunkt(ordner(), echt);
        try {
            ersetzenScheitert(TresorSchreibstelle.imProgramm(), ordner(), inhalt(10, 1));
        } finally {
            Files.delete(punkt);
        }
        assertEquals(List.of(DATEINAME), namen(echt), "im Ziel des Punkts wurde nichts angelegt");
        assertTrue(gleich(inhalt(50, 1), lesen(echt.resolve(DATEINAME))), "Ziel byte-gleich");
    }

    @Test
    void elternordnerIstEinVerbindungspunkt_ausnahme_imZielNichtsAngelegt() throws Exception {
        Path echt = Files.createDirectory(wurzel.resolve("echt-eltern"));
        Path punkt = verbindungspunkt(wurzel.resolve("punkt"), echt);
        try {
            ersetzenScheitert(TresorSchreibstelle.imProgramm(), punkt.resolve("SkillShield"), inhalt(10, 1));
        } finally {
            Files.delete(punkt);
        }
        assertEquals(List.of(), namen(echt), "im Ziel des Punkts wurde nichts angelegt");
    }

    @Test
    void zielIstEinVerbindungspunkt_ausnahme_zielUnveraendert() throws Exception {
        ordnerAnlegen();
        Path zielOrdner = Files.createDirectory(wurzel.resolve("ziel-ordner"));
        Files.write(zielOrdner.resolve("innen.bin"), inhalt(4, 4));
        Path punkt = verbindungspunkt(ziel(), zielOrdner);
        try {
            ersetzenScheitert(TresorSchreibstelle.imProgramm(), ordner(), inhalt(10, 1));
        } finally {
            Files.delete(punkt);
        }
        assertEquals(List.of("innen.bin"), namen(zielOrdner), "der Inhalt des Ziels blieb");
        assertEquals(List.of(), namen(ordner()), "keine Zwischendatei");
    }

    @Test
    void tresorordnerIstEinSymbolischerLink_ausnahme_nurMitAnnahme() throws IOException {
        Path echt = Files.createDirectory(wurzel.resolve("echt"));
        Files.write(echt.resolve(DATEINAME), inhalt(50, 1));
        Path link = symbolischerLink(ordner(), echt);

        ersetzenScheitert(TresorSchreibstelle.imProgramm(), link, inhalt(10, 1));

        assertEquals(List.of(DATEINAME), namen(echt));
        assertTrue(gleich(inhalt(50, 1), lesen(echt.resolve(DATEINAME))));
    }

    @Test
    void zielIstEinSymbolischerLink_ausnahme_dasZielDesLinksBleibtUnveraendert_nurMitAnnahme() throws IOException {
        ordnerAnlegen();
        Path echt = Files.write(wurzel.resolve("echt.bin"), inhalt(50, 1));
        symbolischerLink(ziel(), echt);

        ersetzenScheitert(TresorSchreibstelle.imProgramm(), ordner(), inhalt(10, 1));

        assertTrue(Files.isSymbolicLink(ziel()), "der Link blieb");
        assertTrue(gleich(inhalt(50, 1), lesen(echt)), "das Ziel des Links blieb unveraendert");
        assertEquals(List.of(DATEINAME), namen(ordner()));
    }

    @Test
    void elternordnerIstEinSymbolischerLink_ausnahme_nurMitAnnahme() throws IOException {
        Path echt = Files.createDirectory(wurzel.resolve("echt-eltern"));
        Path link = symbolischerLink(wurzel.resolve("link"), echt);

        ersetzenScheitert(TresorSchreibstelle.imProgramm(), link.resolve("SkillShield"), inhalt(10, 1));

        assertEquals(List.of(), namen(echt));
    }

    @Test
    void profilDateiImSelbenOrdner_bleibtByteUndZeitgleich() throws IOException {
        ordnerAnlegen();
        Path profil = ordner().resolve("skillshield-profil.txt");
        byte[] inhaltProfil = "profil: synthetisch\n".getBytes(StandardCharsets.UTF_8);
        Files.write(profil, inhaltProfil);
        Files.setLastModifiedTime(profil, FileTime.fromMillis(1_100_000_000_000L));
        Files.write(ziel(), inhalt(40, 1));
        FileTime vorher = Files.getLastModifiedTime(profil);

        TresorSchreibstelle.imProgramm().ersetzen(ordner(), inhalt(60, 2));
        TresorSchreibstelle.imProgramm().ersetzen(ordner(), inhalt(80, 3));

        assertTrue(gleich(inhaltProfil, lesen(profil)), "Profil byte-gleich");
        assertEquals(vorher, Files.getLastModifiedTime(profil), "Profil zeitgleich");
        assertEquals(List.of("skillshield-profil.txt", DATEINAME), namen(ordner()));
    }

    @Test
    void ausnahmen_habenFestenTextOhnePfadUndUrsache_auchBeiFehlernMitPfadInDerUrsache() throws IOException {
        ordnerAnlegen();
        Haken haken = new Haken();
        haken.fehler = (s, n) -> {
            throw new FileSystemException(wurzel.toString(), wurzel.toString(), "geheimer-benutzer");
        };

        IOException e = assertThrows(IOException.class, () -> haken.stelle().ersetzen(ordner(), inhalt(5, 1)));

        erwarteFesteAusnahme(e);
        assertFalse(e.toString().contains("geheimer-benutzer"));
        assertEquals("java.io.IOException: Tresordatei", e.toString());
    }

    // ------------------------------------------------------------------ bekannte Grenzen G-15 bis G-18

    /**
     * G-15: Nach einem harten Absturz (Prozess getoetet) kann im Schreibfenster eine Zwischendatei liegen bleiben; sie
     * bleibt bis zum naechsten erfolgreichen Speichern. Hier ein echter Abbruch: Eine zweite JVM haelt nach dem
     * Sichern der Zwischendatei an und wird hart beendet.
     */
    @Test
    void bekannteGrenze_g15_nachHartemAbsturz() throws Exception {
        ordnerAnlegen();
        byte[] alt = inhalt(200, 1);
        Files.write(ziel(), alt);
        Path fremdesTemp = Files.createDirectory(wurzel.resolve("jvm-temp"));
        Path fehlerDatei = wurzel.resolve("jvm-fehler.txt");
        Path klassenProbe = Path.of(SchreibProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path klassenProdukt = Path.of(TresorAblage.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> befehl = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Djava.awt.headless=true",
                "-XX:-UsePerfData", "-XX:-CreateCoredumpOnCrash", "-Djava.io.tmpdir=" + fremdesTemp));
        if (windows()) {
            befehl.add("-XX:ErrorFile=NUL");
        }
        befehl.addAll(List.of("-cp", klassenProdukt + File.pathSeparator + klassenProbe,
                SchreibProbe.class.getName(), ordner().toString(), "3001"));
        ProcessBuilder bauer = new ProcessBuilder(befehl).redirectError(fehlerDatei.toFile());
        bauer.environment().remove("JAVA_TOOL_OPTIONS");
        bauer.environment().remove("JDK_JAVA_OPTIONS");
        bauer.environment().remove("_JAVA_OPTIONS");
        Process prozess = bauer.start();
        try {
            CompletableFuture<String> wort = CompletableFuture.supplyAsync(() -> {
                try {
                    return new String(prozess.getInputStream().readNBytes(6), StandardCharsets.UTF_8);
                } catch (IOException e) {
                    return "";
                }
            });
            assertEquals("bereit", wort.get(120, TimeUnit.SECONDS), "die zweite JVM steht im Schreibfenster");
        } catch (TimeoutException e) {
            Assumptions.abort("zweite JVM nicht rechtzeitig im Schreibfenster: nicht ausfuehrbar");
        } finally {
            prozess.destroyForcibly();
            prozess.waitFor(30, TimeUnit.SECONDS);
        }

        // Zustand nach dem Abbruch: der alte Stand ist byte-gleich, eine vollstaendige Zwischendatei liegt da
        assertTrue(gleich(alt, lesen(ziel())), "Zieldatei unveraendert");
        List<String> reste = zwischendateien(ordner());
        assertEquals(1, reste.size(), "eine Zwischendatei blieb liegen (G-15)");
        assertEquals(3001L, Files.size(ordner().resolve(reste.get(0))), "und sie ist vollstaendig geschrieben");

        // beim naechsten erfolgreichen Speichern wird sie entfernt
        byte[] neu = inhalt(120, 2);
        TresorSchreibstelle.imProgramm().ersetzen(ordner(), neu);

        assertEquals(List.of(DATEINAME), namen(ordner()), "der Rest ist entfernt");
        assertTrue(gleich(neu, lesen(ziel())));
    }

    /** G-16: Zwischen Pruefung und Oeffnen kann jemand mit Schreibrecht den Ordner austauschen, unerkannt. */
    @Test
    void bekannteGrenze_g16_ordnerAustauschZwischenPruefungUndOeffnenWirdNichtErkannt() throws IOException {
        ordnerAnlegen();
        Files.write(ziel(), inhalt(100, 1));
        Path beiseite = wurzel.resolve("SkillShield-beiseite");
        Haken haken = new Haken();
        haken.fehler = (s, n) -> {
            if (s == Schritt.ZWISCHENDATEI_ANLEGEN) {
                Files.move(ordner(), beiseite); // nach der Pruefung ausgetauscht
                Files.createDirectory(ordner());
            }
        };
        byte[] neu = inhalt(150, 2);

        haken.stelle().ersetzen(ordner(), neu);

        assertTrue(gleich(neu, lesen(ziel())), "geschrieben wird in den ausgetauschten Ordner");
        assertTrue(gleich(inhalt(100, 1), lesen(beiseite.resolve(DATEINAME))), "der alte Ordner blieb unberuehrt");
    }

    /** G-16: Der Pfad oberhalb des Elternordners wird nicht geprueft (hier ein Verbindungspunkt weiter oben). */
    @Test
    void bekannteGrenze_g16_pfadObenDruebermWirdNichtGeprueft() throws Exception {
        Path echt = Files.createDirectory(wurzel.resolve("echt-oben"));
        Files.createDirectory(echt.resolve("Local"));
        Path punkt = verbindungspunkt(wurzel.resolve("AppData-punkt"), echt);
        byte[] neu = inhalt(50, 1);
        try {
            TresorSchreibstelle.imProgramm().ersetzen(punkt.resolve("Local").resolve("SkillShield"), neu);
        } finally {
            // Ordner und Datei im Ziel liegen lassen, nur den Punkt entfernen
            Files.delete(punkt);
        }

        assertTrue(gleich(neu, lesen(echt.resolve("Local").resolve("SkillShield").resolve(DATEINAME))),
                "ein Verbindungspunkt oberhalb des Elternordners wird nicht erkannt (G-16)");
    }

    /** G-17: Unter Windows werden keine Rechte gesetzt, die Datei erbt sie; unter POSIX gilt 600 und 700. */
    @Test
    void bekannteGrenze_g17_rechteWerdenUnterWindowsGeerbtNichtGesetzt() throws IOException {
        TresorSchreibstelle.imProgramm().ersetzen(ordner(), inhalt(50, 1));

        if (windows()) {
            Path vergleich = Files.write(ordner().resolve("vergleich.bin"), inhalt(5, 1));
            AclFileAttributeView tresor = Files.getFileAttributeView(ziel(), AclFileAttributeView.class);
            AclFileAttributeView normal = Files.getFileAttributeView(vergleich, AclFileAttributeView.class);
            Assumptions.assumeTrue(tresor != null && normal != null, "keine ACL-Sicht: nicht geprueft");
            List<AclEntry> a = tresor.getAcl();
            List<AclEntry> b = normal.getAcl();
            assertEquals(b, a, "die Datei hat dieselben (geerbten) Rechte wie jede andere Datei im Ordner");
        } else {
            Assumptions.assumeTrue(ordner().getFileSystem().supportedFileAttributeViews().contains("posix"),
                    "kein POSIX: nicht geprueft");
            assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(ziel()));
            assertEquals(PosixFilePermissions.fromString("rwx------"), Files.getPosixFilePermissions(ordner()));
            Set<PosixFilePermission> nurBesitzer = Files.getPosixFilePermissions(ziel());
            assertFalse(nurBesitzer.contains(PosixFilePermission.GROUP_READ), "keine Gruppenrechte");
        }
    }

    /** G-18: Der Ordner wird nach dem Ersetzen nicht gesichert; sichtbar ist der alte oder der neue Stand. */
    @Test
    void bekannteGrenze_g18_ordnerWirdNachDemErsetzenNichtGesichert_altOderNeuNieHalb() throws IOException {
        ordnerAnlegen();
        byte[] alt = inhalt(400, 1);
        byte[] neu = inhalt(900, 2);
        Files.write(ziel(), alt);
        List<String> zustaende = new ArrayList<>();
        Haken haken = new Haken();
        haken.fehler = (s, n) -> {
            if (s == Schritt.ERSETZEN || s == Schritt.AUFRAEUMEN) {
                byte[] sichtbar = lesen(ziel());
                zustaende.add(s + ":" + (gleich(alt, sichtbar) ? "alt" : gleich(neu, sichtbar) ? "neu" : "halb"));
            }
        };

        haken.stelle().ersetzen(ordner(), neu);

        assertEquals(List.of("AUFRAEUMEN:alt", "ERSETZEN:alt", "AUFRAEUMEN:neu"), zustaende,
                "vor dem Ersetzen der alte, danach der neue Stand, nie ein halber");
        // Der Quelltext sichert genau die Zwischendatei, nicht den Ordner (nur ein Sichern, kein Kanal auf den Ordner)
        String quelltext = Files.readString(Path.of("src", "main", "java", "de", "skillshield", "io",
                "TresorSchreibstelle.java"), StandardCharsets.UTF_8);
        assertEquals(1, quelltext.split("force\\(true\\)", -1).length - 1, "genau ein Sichern: die Zwischendatei");
    }
}
