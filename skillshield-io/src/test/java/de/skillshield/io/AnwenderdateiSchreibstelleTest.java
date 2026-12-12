package de.skillshield.io;

import static de.skillshield.io.TresorDateiTestHilfe.inhalt;
import static de.skillshield.io.TresorDateiTestHilfe.symbolischerLink;
import static de.skillshield.io.TresorDateiTestHilfe.verbindungspunkt;
import static de.skillshield.io.TresorDateiTestHilfe.windows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.AnwenderdateiSchreibstelle.Schritt;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Schreibstelle fuer Anwenderdateien (datei-import-stufe1 T-2; AK-48, AK-50, AK-52 bis AK-55, OF-7, D-26, G-12,
 * G-13). Alles arbeitet in {@code @TempDir}; nie wird in den echten Benutzerbereich geschrieben. Fehler an jedem
 * Schritt werden ueber den Stoer-Haken nachgestellt: kein Recht, Ordner fehlt, Datentraeger voll, Pfad zu lang,
 * gesperrt, nicht atomar. Verbindungspunkte entstehen mit {@code mklink /J} und werden im {@code finally} entfernt;
 * symbolische Links nur mit Annahme (unter Windows meist "nicht geprueft"). Meldungen nennen nur Kennungen und Zahlen;
 * Inhalte werden nie mit {@code assertArrayEquals} verglichen.
 */
class AnwenderdateiSchreibstelleTest {

    private static final String MARKE = "lecktest";

    @TempDir
    Path wurzel;

    private final AnwenderdateiSchreibstelle imProgramm = AnwenderdateiSchreibstelle.imProgramm();

    private Path datei(String name, byte[] bytes) throws IOException {
        Path d = wurzel.resolve(name);
        Files.write(d, bytes);
        return d;
    }

    private static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    private Ziel pruefen(String pfad, List<String> quellen) throws DateiAbgelehnt {
        return imProgramm.pruefen(pfad, "txt", quellen);
    }

    private Ablehnung pruefGrund(String pfad, List<String> quellen) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> pruefen(pfad, quellen));
        return e.grund();
    }

    private Ablehnung schreibGrund(AnwenderdateiSchreibstelle stelle, Ziel ziel, byte[] bytes, boolean ersetzen) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> stelle.schreiben(ziel, bytes, ersetzen));
        assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE), "Marke in der Ausnahme");
        assertFalse(TextDateiHilfe.sichtbar(e).contains(wurzel.getFileName().toString()), "Ordnername in der Ausnahme");
        return e.grund();
    }

    private List<String> namen() throws IOException {
        return TextDateiHilfe.namen(wurzel);
    }

    // ------------------------------------------------------------------ AK-50: Name und Endung

    @Test
    void fehltDieEndung_wirdSieAngehaengt_undPruefenSchreibtNichts() throws Exception {
        List<String> vorher = namen();
        Ziel ziel = pruefen(wurzel.resolve("ausgabe").toString(), List.of());
        assertFalse(ziel.besteht());
        imProgramm.schreiben(ziel, inhalt(10, 1), false);
        assertEquals(List.of("ausgabe.txt"), namen());
        assertEquals(List.of(), vorher);
    }

    @Test
    void dieGleicheEndungInJederSchreibweiseBleibt() throws Exception {
        for (String name : List.of("a.txt", "b.TXT", "c.TxT", "d.e.txt")) {
            Ziel ziel = pruefen(wurzel.resolve(name).toString(), List.of());
            imProgramm.schreiben(ziel, inhalt(5, 2), false);
            assertTrue(Files.exists(wurzel.resolve(name)), name);
        }
        assertEquals(4, namen().size());
    }

    @Test
    void eineAndereEndungIstM16() throws Exception {
        for (String name : List.of("a.md", "a.exe", "a.txt.exe", "a.docx", "a.v2", ".txt")) {
            assertEquals(Ablehnung.ZIEL, pruefGrund(wurzel.resolve(name).toString(), List.of()), name);
        }
        assertEquals(List.of(), namen());
    }

    @Test
    void jederVerstossGegenDieNamensregelIstM16() throws Exception {
        List<String> namen = List.of("a:b.txt", "datei.txt:strom", "CON", "con.txt", "NUL.txt", "aux", "COM1",
                "com9.csv", "LPT1.txt", "lpt9", "a.txt.", "a.", "a ", "a<b.txt", "a>b.txt", "a\"b.txt", "a|b.txt",
                "a?b.txt",
                "a*b.txt", "a\u0001b.txt", "a\tb.txt", "a\u007Fb.txt", "");
        for (String name : namen) {
            assertEquals(Ablehnung.ZIEL, pruefGrund(wurzel + "/" + name, List.of()), "Fall " + name.length());
        }
        for (String pfad : new String[] {null, "", "   ", wurzel + "/", wurzel + "\\", wurzel + "/a\u0000b.txt"}) {
            assertEquals(Ablehnung.ZIEL, pruefGrund(pfad, List.of()), "Fall " + (pfad == null ? -1 : pfad.length()));
        }
        assertEquals(List.of(), namen());
    }

    @Test
    void einNameMitLeerzeichenUndUmlautenIstZulaessig() throws Exception {
        Ziel ziel = pruefen(wurzel.resolve("Bericht f\u00FCr Dezember (2)").toString(), List.of());
        imProgramm.schreiben(ziel, inhalt(3, 3), false);
        assertEquals(List.of("Bericht f\u00FCr Dezember (2).txt"), namen());
    }

    // ------------------------------------------------------------------ AK-53, AK-52: bestehendes Ziel

    @Test
    void einBestehendesZielMeldetBesteht_undPruefenAendertNichts() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(30, 4));
        TextDateiHilfe.Zustand vorher = TextDateiHilfe.zustand(ziel);
        Ziel z = pruefen(ziel.toString(), List.of());
        assertTrue(z.besteht());
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(ziel)));
        assertEquals(List.of("ziel.txt"), namen());
    }

    @Test
    void einOrdnerAlsZielIstM16() throws Exception {
        Files.createDirectory(wurzel.resolve("ordner.txt"));
        assertEquals(Ablehnung.ZIEL, pruefGrund(wurzel.resolve("ordner.txt").toString(), List.of()));
        assertEquals(Ablehnung.ZIEL, pruefGrund(wurzel.resolve("ordner").toString(), List.of()));
    }

    @Test
    void einVerbindungspunktAlsZielIstM16() throws Exception {
        Path echt = Files.createDirectory(wurzel.resolve("echt"));
        Path punkt = verbindungspunkt(wurzel.resolve("punkt.txt"), echt);
        try {
            assertEquals(Ablehnung.ZIEL, pruefGrund(punkt.toString(), List.of()));
        } finally {
            Files.deleteIfExists(punkt);
        }
    }

    @Test
    void einSymbolischerLinkAlsZielIstM16() throws Exception {
        Path datei = datei("echt.txt", inhalt(5, 5));
        Path link = symbolischerLink(wurzel.resolve("link.txt"), datei);
        assertEquals(Ablehnung.ZIEL, pruefGrund(link.toString(), List.of()));
        Path ordner = Files.createDirectory(wurzel.resolve("ordner"));
        Path ordnerLink = symbolischerLink(wurzel.resolve("ordnerlink.txt"), ordner);
        assertEquals(Ablehnung.ZIEL, pruefGrund(ordnerLink.toString(), List.of()));
    }

    @Test
    void eineSchreibgeschuetzteDateiAlsZielIstM16_dasAttributWirdNieGeaendert() throws Exception {
        Assumptions.assumeTrue(windows(), "das Schreibschutz-Attribut gibt es nur unter Windows: nicht geprueft");
        Path ziel = datei("ziel.txt", inhalt(30, 6));
        Files.setAttribute(ziel, "dos:readonly", true);
        try {
            assertEquals(Ablehnung.ZIEL, pruefGrund(ziel.toString(), List.of()));
            assertTrue((Boolean) Files.getAttribute(ziel, "dos:readonly"), "Attribut bleibt gesetzt");
        } finally {
            Files.setAttribute(ziel, "dos:readonly", false);
        }
    }

    // ------------------------------------------------------------------ AK-52: Ziel gleich Quelle

    @Test
    void dasZielGleichDerQuelleIstM16_ohneRueckfrageUndOhneZuSchreiben() throws Exception {
        Path quelle = datei("quelle.txt", inhalt(40, 7));
        TextDateiHilfe.Zustand vorher = TextDateiHilfe.zustand(quelle);
        assertEquals(Ablehnung.ZIEL, pruefGrund(quelle.toString(), List.of(quelle.toString())));
        // eine zweite Quelle der Sitzung (Rueckuebersetzung) zaehlt ebenso, auch an zweiter Stelle der Liste
        Path andere = datei("andere.txt", inhalt(41, 7));
        assertEquals(Ablehnung.ZIEL, pruefGrund(andere.toString(), List.of(quelle.toString(), andere.toString())));
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(quelle)));
        assertEquals(List.of("andere.txt", "quelle.txt"), namen());
    }

    @Test
    void dieGleicheDateiUeberEinenUmwegAusPunktPunktIstM16() throws Exception {
        Path quelle = datei("quelle.txt", inhalt(40, 8));
        Files.createDirectory(wurzel.resolve("unter"));
        String umweg = wurzel.resolve("unter").resolve("..").resolve("quelle.txt").toString();
        assertEquals(Ablehnung.ZIEL, pruefGrund(umweg, List.of(quelle.toString())));
    }

    @Test
    void dieGleicheDateiInAndererSchreibweiseIstM16() throws Exception {
        Assumptions.assumeTrue(windows(), "Gross-Kleinschreibung ist nur unter Windows egal: nicht geprueft");
        Path quelle = datei("Quelle.txt", inhalt(40, 9));
        String anders = wurzel.resolve("QUELLE.TXT").toString();
        assertEquals(Ablehnung.ZIEL, pruefGrund(anders, List.of(quelle.toString())));
    }

    @Test
    void eineHarteVerknuepfungAufDieQuelleAlsZielIstM16() throws Exception {
        Path quelle = datei("quelle.txt", inhalt(40, 10));
        Path hart = wurzel.resolve("hart.txt");
        try {
            Files.createLink(hart, quelle);
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.abort("harte Verknuepfung nicht anlegbar: nicht geprueft");
        }
        assertEquals(Ablehnung.ZIEL, pruefGrund(hart.toString(), List.of(quelle.toString())));
    }

    @Test
    void einPfadUeberEinenVerbindungspunktAufDieQuelleIstM16() throws Exception {
        Path echt = Files.createDirectory(wurzel.resolve("echt"));
        Path quelle = Files.write(echt.resolve("quelle.txt"), inhalt(40, 11));
        Path punkt = verbindungspunkt(wurzel.resolve("punkt"), echt);
        try {
            assertEquals(Ablehnung.ZIEL, pruefGrund(punkt.resolve("quelle.txt").toString(),
                    List.of(quelle.toString())));
            // ohne die Quelle der Sitzung ist es dasselbe Ziel wie jedes andere
            assertTrue(pruefen(punkt.resolve("quelle.txt").toString(), List.of()).besteht());
        } finally {
            Files.deleteIfExists(punkt);
        }
    }

    @Test
    void einPfadUeberEinenSymbolischenLinkAufDieQuelleIstM16() throws Exception {
        Path echt = Files.createDirectory(wurzel.resolve("echt"));
        Path quelle = Files.write(echt.resolve("quelle.txt"), inhalt(40, 12));
        Path link = symbolischerLink(wurzel.resolve("ordnerlink"), echt);
        assertEquals(Ablehnung.ZIEL, pruefGrund(link.resolve("quelle.txt").toString(), List.of(quelle.toString())));
    }

    @Test
    void bekannteGrenze_kurznamenDerQuelleSindNichtGemessen() {
        // V-6: Eine Datei mit 8.3-Kurznamen wurde nicht angelegt; ob der Datentraeger sie fuehrt, ist nicht gemessen.
        // isSameFile erfasst sie nach Angabe des JDK, nachgewiesen ist das hier nicht.
        Assumptions.abort("nicht geprueft: Kurznamen (8.3) sind nicht gemessen");
    }

    @Test
    void eineGeloeschteQuelleIstNieDieselbeDateiWieDasZiel() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(10, 13));
        Path quelle = datei("quelle.txt", inhalt(11, 13));
        Files.delete(quelle);
        assertTrue(pruefen(ziel.toString(), List.of(quelle.toString(), "Z:\\gibt-es-nicht\\q.txt")).besteht());
        // besteht das Ziel nicht, kann es keine Quelle sein, auch wenn der Pfad textgleich ist
        Ziel neu = pruefen(quelle.toString(), List.of(quelle.toString()));
        assertFalse(neu.besteht());
    }

    @Test
    void einUngueltigerQuellpfadIstDieSichereRichtung_M16() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(10, 14));
        assertEquals(Ablehnung.ZIEL, pruefGrund(ziel.toString(), List.of("a\u0000b.txt")));
    }

    // ------------------------------------------------------------------ Schreiben

    @Test
    void einNeuesZielWirdVollstaendigGeschrieben_ohneZwischendatei() throws Exception {
        byte[] bytes = inhalt(5000, 15);
        Ziel ziel = pruefen(wurzel.resolve("neu.txt").toString(), List.of());
        List<List<String>> waehrend = new ArrayList<>();
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(schritt -> {
            if (schritt == Schritt.SICHERN) {
                waehrend.add(namen());
            }
        });
        stelle.schreiben(ziel, bytes, false);
        assertTrue(gleich(bytes, Files.readAllBytes(wurzel.resolve("neu.txt"))));
        assertEquals(List.of("neu.txt"), namen());
        // ein neues Ziel wird direkt geschrieben: keine Zwischendatei, auch nicht waehrend des Schreibens
        assertEquals(List.of(List.of("neu.txt")), waehrend);
    }

    @Test
    void auchEineLeereAusgabeWirdGeschrieben() throws Exception {
        imProgramm.schreiben(pruefen(wurzel.resolve("leer.txt").toString(), List.of()), new byte[0], false);
        assertEquals(0L, Files.size(wurzel.resolve("leer.txt")));
    }

    @Test
    void einBestehendesZielWirdNurNachBestaetigungErsetzt() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(100, 16));
        byte[] alt = Files.readAllBytes(ziel);
        byte[] neu = inhalt(200, 17);
        Ziel z = pruefen(ziel.toString(), List.of());
        assertTrue(z.besteht());
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(imProgramm, z, neu, false));
        assertTrue(gleich(alt, Files.readAllBytes(ziel)), "ohne Bestaetigung unveraendert");
        imProgramm.schreiben(z, neu, true);
        assertTrue(gleich(neu, Files.readAllBytes(ziel)));
        assertEquals(List.of("ziel.txt"), namen(), "keine Zwischendatei bleibt");
    }

    @Test
    void waehrendDesErsetzensLiegtGenauEineZwischendateiImZielordner_G12() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(100, 18));
        Ziel z = pruefen(ziel.toString(), List.of());
        List<List<String>> beimVerschieben = new ArrayList<>();
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(schritt -> {
            if (schritt == Schritt.ERSETZEN) {
                beimVerschieben.add(namen());
            }
        });
        stelle.schreiben(z, inhalt(150, 19), true);
        assertEquals(1, beimVerschieben.size());
        List<String> namen = beimVerschieben.get(0);
        assertEquals(2, namen.size());
        String zwischen = namen.stream().filter(n -> !n.equals("ziel.txt")).findFirst().orElseThrow();
        assertEquals("skillshield-ausgabe-".length() + 16 + ".tmp".length(), zwischen.length());
        assertTrue(zwischen.startsWith("skillshield-ausgabe-") && zwischen.endsWith(".tmp"));
        for (char c : zwischen.substring(20, 36).toCharArray()) {
            assertTrue((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'), "Hexzeichen");
        }
        assertEquals(List.of("ziel.txt"), namen());
    }

    @Test
    void jedeAusgabeBekommtEinenAnderenZwischennamen() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(10, 20));
        Ziel z = pruefen(ziel.toString(), List.of());
        List<String> gesehen = new ArrayList<>();
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(schritt -> {
            if (schritt == Schritt.ERSETZEN) {
                namen().stream().filter(n -> !n.equals("ziel.txt")).forEach(gesehen::add);
            }
        });
        for (int i = 0; i < 5; i++) {
            stelle.schreiben(z, inhalt(10 + i, 21), true);
        }
        assertEquals(5, gesehen.size());
        assertEquals(5, gesehen.stream().distinct().count(), "Namen aus SecureRandom wiederholen sich nicht");
    }

    @Test
    void dieAusgabeTraegtDenZeitpunktDesSpeicherns_G13() throws Exception {
        Path quelle = datei("quelle.txt", inhalt(10, 22));
        FileTime alt = FileTime.fromMillis(1_000_000_000_000L);
        Files.setLastModifiedTime(quelle, alt);
        Ziel z = pruefen(wurzel.resolve("ausgabe.txt").toString(), List.of(quelle.toString()));
        imProgramm.schreiben(z, inhalt(10, 23), false);
        assertTrue(Files.getLastModifiedTime(wurzel.resolve("ausgabe.txt")).compareTo(alt) > 0);
        assertEquals(alt, Files.getLastModifiedTime(quelle), "die Quelle behaelt ihre Zeit");
    }

    // ------------------------------------------------------------------ AK-54: Ziel entsteht vor dem Schreiben

    @Test
    void entstehtDasZielZwischenRueckfrageUndSchreiben_wirdEsNichtUeberschrieben() throws Exception {
        Path ziel = wurzel.resolve("neu.txt");
        Ziel z = pruefen(ziel.toString(), List.of());
        assertFalse(z.besteht());
        byte[] fremd = inhalt(70, 24);
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(schritt -> {
            if (schritt == Schritt.ANLEGEN) {
                Files.write(ziel, fremd);
            }
        });
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(stelle, z, inhalt(80, 25), false));
        assertTrue(gleich(fremd, Files.readAllBytes(ziel)), "die fremde Datei bleibt, auch die eigene Meldung");
        assertEquals(List.of("neu.txt"), namen());
    }

    @Test
    void wirdDasBestehendeZielWaehrendDesErsetzensEinOrdner_istEsM16_undNichtsBleibtLiegen() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(10, 26));
        Ziel z = pruefen(ziel.toString(), List.of());
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(schritt -> {
            if (schritt == Schritt.ERSETZEN) {
                Files.delete(ziel);
                Files.createDirectory(ziel);
            }
        });
        assertEquals(Ablehnung.ZIEL, schreibGrund(stelle, z, inhalt(20, 27), true));
        assertEquals(List.of("ziel.txt"), namen());
        assertTrue(Files.isDirectory(ziel));
    }

    @Test
    void verschwindetDasBestehendeZielWaehrendDesErsetzens_istEsM17_undKeineZwischendateiBleibt() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(10, 28));
        Ziel z = pruefen(ziel.toString(), List.of());
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(schritt -> {
            if (schritt == Schritt.ERSETZEN) {
                Files.delete(ziel);
            }
        });
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(stelle, z, inhalt(20, 29), true));
        assertEquals(List.of(), namen());
    }

    /** Eine Zufallsquelle, die immer dieselben Byte liefert: Der Zwischenname ist dann vorhersehbar. */
    private static final class FesteZufallsquelle extends java.security.SecureRandom {
        private static final long serialVersionUID = 1L;

        @Override
        public void nextBytes(byte[] bytes) {
            Arrays.fill(bytes, (byte) 0x1A);
        }
    }

    @Test
    void liegtUnterDemZwischennamenSchonEineFremdeDatei_bleibtSieUnveraendert_ErgebnisIstM17() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(10, 45));
        TextDateiHilfe.Zustand zielVorher = TextDateiHilfe.zustand(ziel);
        Ziel z = pruefen(ziel.toString(), List.of());
        Path fremd = wurzel.resolve("skillshield-ausgabe-1a1a1a1a1a1a1a1a.tmp");
        byte[] fremdeBytes = inhalt(33, 46);
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerungUndZufall(s -> {
            if (s == Schritt.ANLEGEN) {
                Files.write(fremd, fremdeBytes);
            }
        }, new FesteZufallsquelle());
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(stelle, z, inhalt(20, 47), true));
        assertTrue(gleich(fremdeBytes, Files.readAllBytes(fremd)), "die fremde Datei ist unveraendert");
        assertTrue(zielVorher.gleich(TextDateiHilfe.zustand(ziel)), "das Ziel ist unveraendert");
        assertEquals(List.of("skillshield-ausgabe-1a1a1a1a1a1a1a1a.tmp", "ziel.txt"), namen());
    }

    @Test
    void wirdDasZielZwischenPruefungUndVerschiebenDieselbeDateiWieEineQuelle_istEsM16_nichtsWirdErsetzt()
            throws Exception {
        Path ziel = datei("ziel.txt", inhalt(10, 48));
        Path spaeter = wurzel.resolve("spaeter-quelle.txt");
        Ziel z = pruefen(ziel.toString(), List.of(spaeter.toString()));
        assertTrue(z.besteht());
        byte[] quelleBytes = inhalt(25, 49);
        Path probe = wurzel.resolve("probe.txt");
        try {
            Files.createLink(probe, ziel);
            Files.delete(probe);
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.abort("harte Verknuepfung nicht anlegbar: nicht geprueft");
        }
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(s -> {
            if (s == Schritt.ERSETZEN) {
                // das Ziel wird gegen eine harte Verknuepfung auf die (jetzt vorhandene) Quelle getauscht
                Files.write(spaeter, quelleBytes);
                Files.delete(ziel);
                Files.createLink(ziel, spaeter);
            }
        });
        assertEquals(Ablehnung.ZIEL, schreibGrund(stelle, z, inhalt(20, 50), true));
        assertTrue(gleich(quelleBytes, Files.readAllBytes(spaeter)), "die Quelle bleibt unveraendert");
        assertTrue(gleich(quelleBytes, Files.readAllBytes(ziel)), "das Ziel (dieselbe Datei) bleibt unveraendert");
        assertEquals(List.of("spaeter-quelle.txt", "ziel.txt"), namen(), "keine Zwischendatei");
    }

    // ------------------------------------------------------------------ AK-55: Schreibfehler

    private static IOException[] fehler() {
        return new IOException[] {
            new AccessDeniedException("Z:\\" + MARKE + "-ordner\\" + MARKE + "-name.txt"),
            new NoSuchFileException("Z:\\" + MARKE + "-ordner\\" + MARKE + "-name.txt"),
            new FileSystemException("Z:\\" + MARKE + "-ordner\\" + MARKE + "-name.txt", null,
                    "Auf dem Datentraeger ist nicht genug Platz " + MARKE),
            new FileSystemException("Z:\\" + MARKE + "-name.txt", null, "Der Dateiname ist zu lang " + MARKE),
            new FileSystemException("Z:\\" + MARKE + "-name.txt", null,
                    "Der Prozess kann nicht auf die Datei zugreifen " + MARKE),
            new AtomicMoveNotSupportedException("a", "b", MARKE),
            new IOException(MARKE)
        };
    }

    @Test
    void einFehlerAnJedemSchrittBeimNeuAnlegen_istM17_ohneRestUndOhnePfad() throws Exception {
        byte[] bytes = inhalt(100, 30);
        for (Schritt schritt : List.of(Schritt.ANLEGEN, Schritt.SCHREIBEN, Schritt.SICHERN)) {
            for (IOException fehler : fehler()) {
                Path ziel = wurzel.resolve("neu.txt");
                Ziel z = pruefen(ziel.toString(), List.of());
                AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(s -> {
                    if (s == schritt) {
                        throw fehler;
                    }
                });
                assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(stelle, z, bytes, false),
                        schritt + " " + fehler.getClass().getSimpleName());
                assertEquals(List.of(), namen(), "unvollstaendige Teildatei oder Rest nach " + schritt);
            }
        }
    }

    @Test
    void einFehlerAnJedemSchrittBeimErsetzen_istM17_dasZielBleibtUnveraendert_keineZwischendatei() throws Exception {
        Path ziel = datei("ziel.txt", inhalt(100, 31));
        TextDateiHilfe.Zustand vorher = TextDateiHilfe.zustand(ziel);
        byte[] bytes = inhalt(200, 32);
        for (Schritt schritt : Schritt.values()) {
            for (IOException fehler : fehler()) {
                Ziel z = pruefen(ziel.toString(), List.of());
                AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(s -> {
                    if (s == schritt) {
                        throw fehler;
                    }
                });
                assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(stelle, z, bytes, true),
                        schritt + " " + fehler.getClass().getSimpleName());
                assertEquals(List.of("ziel.txt"), namen(), "Zwischendatei nach " + schritt);
                assertTrue(vorher.gleich(TextDateiHilfe.zustand(ziel)), "Ziel veraendert nach " + schritt);
            }
        }
    }

    @Test
    void eineLaufzeitausnahmeImHakenWirdZuM17() throws Exception {
        Ziel z = pruefen(wurzel.resolve("neu.txt").toString(), List.of());
        AnwenderdateiSchreibstelle stelle = AnwenderdateiSchreibstelle.mitStoerung(s -> {
            if (s == Schritt.SCHREIBEN) {
                throw new IllegalStateException(MARKE);
            }
        });
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(stelle, z, inhalt(10, 33), false));
        assertEquals(List.of(), namen());
    }

    @Test
    void fehltDerZielordner_istM17_undEsEntstehtNichts() throws Exception {
        Ziel z = pruefen(wurzel.resolve("fehlt").resolve("neu.txt").toString(), List.of());
        assertFalse(z.besteht());
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(imProgramm, z, inhalt(10, 34), false));
        assertEquals(List.of(), namen());
    }

    @Test
    void istDieZieldateiGesperrt_istM17_dasZielBleibtUnveraendert() throws Exception {
        Assumptions.assumeTrue(windows(), "Ersetzen einer geoeffneten Datei nur unter Windows gemessen");
        Path ziel = datei("ziel.txt", inhalt(100, 35));
        TextDateiHilfe.Zustand vorher = TextDateiHilfe.zustand(ziel);
        Ziel z = pruefen(ziel.toString(), List.of());
        try (InputStream offen = Files.newInputStream(ziel)) {
            assertTrue(offen.read() >= 0);
            assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(imProgramm, z, inhalt(120, 36), true));
        }
        assertEquals(List.of("ziel.txt"), namen());
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(ziel)));
    }

    @Test
    void nachEinemFehlerGehtDasSpeichernMitDemselbenZielErneut() throws Exception {
        Ziel z = pruefen(wurzel.resolve("neu.txt").toString(), List.of());
        AnwenderdateiSchreibstelle fehlerhaft = AnwenderdateiSchreibstelle.mitStoerung(s -> {
            if (s == Schritt.SICHERN) {
                throw new IOException(MARKE);
            }
        });
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(fehlerhaft, z, inhalt(10, 37), false));
        byte[] bytes = inhalt(10, 38);
        imProgramm.schreiben(z, bytes, false);
        assertTrue(gleich(bytes, Files.readAllBytes(wurzel.resolve("neu.txt"))));
    }

    @Test
    void ungueltigeAufrufeSindM17() throws Exception {
        Ziel z = pruefen(wurzel.resolve("neu.txt").toString(), List.of());
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(imProgramm, null, inhalt(1, 1), false));
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(imProgramm, z, null, false));
        assertEquals(List.of(), namen());
    }

    @Test
    void dieQuelleBleibtBeiJedemAblaufUnveraendert_AK48() throws Exception {
        Path quelle = datei("quelle.txt", inhalt(300, 39));
        Files.setLastModifiedTime(quelle, FileTime.fromMillis(1_100_000_000_000L));
        TextDateiHilfe.Zustand vorher = TextDateiHilfe.zustand(quelle);
        List<String> q = List.of(quelle.toString());
        // Ablehnung (Ziel gleich Quelle), neues Ziel, Fehler, Ersetzen-Abbruch (ohne Bestaetigung), Ersetzen
        assertEquals(Ablehnung.ZIEL, pruefGrund(quelle.toString(), q));
        Ziel neu = pruefen(wurzel.resolve("neu.txt").toString(), q);
        AnwenderdateiSchreibstelle fehlerhaft = AnwenderdateiSchreibstelle.mitStoerung(s -> {
            if (s == Schritt.SICHERN) {
                throw new IOException(MARKE);
            }
        });
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(fehlerhaft, neu, inhalt(9, 40), false));
        imProgramm.schreiben(neu, inhalt(9, 41), false);
        Ziel vorhanden = pruefen(wurzel.resolve("neu.txt").toString(), q);
        assertEquals(Ablehnung.NICHT_GESPEICHERT, schreibGrund(imProgramm, vorhanden, inhalt(9, 42), false));
        imProgramm.schreiben(vorhanden, inhalt(9, 43), true);
        assertTrue(vorher.gleich(TextDateiHilfe.zustand(quelle)), "Zustand der Quelle");
        assertEquals(List.of("neu.txt", "quelle.txt"), namen());
    }

    @Test
    void zielUndAusnahmenNennenWederPfadNochName() throws Exception {
        Path ordner = Files.createDirectory(wurzel.resolve(MARKE + "-ordner"));
        Ziel z = pruefen(ordner.resolve(MARKE + "-name.txt").toString(), List.of());
        assertFalse(z.toString().contains(MARKE), "toString des Ziels");
        assertTrue(z.toString().contains("besteht=false"));
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> pruefen(ordner.resolve(MARKE + "-name.md").toString(), List.of()));
        assertFalse(TextDateiHilfe.sichtbar(e).contains(MARKE), "Ausnahme beim Pruefen");
    }

    @Test
    void bekannteGrenze_dasSchreibschutzAttributKenntNurSystemeMitDosAttributen_G29() throws Exception {
        // G-29 (neu in T-2): Mit DOS-Attributen (Windows) ist ein schreibgeschuetztes Ziel M-16; ohne sie entfaellt
        // die Pruefung, und ein Ziel ohne Schreibrecht wird von pruefen angenommen (das Betriebssystem entscheidet
        // erst beim Verschieben).
        Path ziel = datei("ziel.txt", inhalt(10, 44));
        if (ziel.getFileSystem().supportedFileAttributeViews().contains("dos")) {
            Files.setAttribute(ziel, "dos:readonly", true);
            try {
                assertEquals(Ablehnung.ZIEL, pruefGrund(ziel.toString(), List.of()));
            } finally {
                Files.setAttribute(ziel, "dos:readonly", false);
            }
        } else {
            Files.setPosixFilePermissions(ziel, java.nio.file.attribute.PosixFilePermissions.fromString("r--r--r--"));
            try {
                assertTrue(pruefen(ziel.toString(), List.of()).besteht());
            } finally {
                Files.setPosixFilePermissions(ziel, java.nio.file.attribute.PosixFilePermissions
                        .fromString("rw-r--r--"));
            }
        }
    }
}
