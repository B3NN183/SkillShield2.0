package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.KONTO;
import static de.skillshield.ui.logik.BegriffeTestAufbau.PROGRAMM;
import static de.skillshield.ui.logik.BegriffeTestAufbau.SATZ;
import static de.skillshield.ui.logik.BegriffeTestAufbau.SERVER;
import static de.skillshield.ui.logik.BegriffeTestAufbau.eigeneFunde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.manuelleFundeAn;
import static de.skillshield.ui.logik.BegriffeTestAufbau.stelle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.io.ProfilDatei;
import de.skillshield.io.TresorAblage;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import de.skillshield.vault.Lesung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorZustand;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Gesamtnachweis mit echter Datei (eigene-begriffe T-6; AK-1, AK-10, AK-21 (Datei), AK-22 (Datei)): Die Sitzung des
 * Produktwegs arbeitet mit einem echten {@code Tresor} auf der echten Datei-Ablage
 * ({@code TresorAblage.imOrdner(@TempDir)}); der echte Benutzerbereich wird nie beruehrt. Gemerkt und entfernt wird
 * ueber {@code Sitzung.begriffMerken} und die {@code Begriffsliste}, gelesen ueber einen zweiten {@code Tresor} auf
 * demselben Ordner. Alle Begriffe, Passwoerter und Texte sind erfunden; Vergleiche von Bytes mit Begriffen laufen
 * als {@code assertTrue(...equals..., "Fall")}, keine Meldung nennt einen Inhalt.
 *
 * <p>Nicht anlegbar ist hier der Fehler "Datentraeger voll": Er laesst sich ohne ein eigenes Dateisystem nicht
 * erzeugen; die Meldung des Tresors ist dieselbe wie bei "kein Schreibrecht" und wird in {@code SitzungBegriffeTest}
 * mit dem Fehlerhaken der In-Speicher-Ablage nachgestellt.
 */
class BegriffeDateiTest {

    private static final String DATEINAME = TresorAblage.DATEINAME;
    private static final String MARKE = EigeneBegriffeTestdaten.MARKE;
    private static final String MARKE_SATZ = "Die Kennung " + MARKE + " steht im Ticket";

    @TempDir
    Path wurzel;

    private final BegriffeDialoge dialoge = new BegriffeDialoge();

    private Path ordner() {
        return wurzel.resolve("SkillShield");
    }

    private Path datei() {
        return ordner().resolve(DATEINAME);
    }

    private static Tresor oeffnen(Path ordner) {
        TresorAblage ablage = TresorAblage.imOrdner(ordner);
        return Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, TresorTestdaten.TEST_ITERATIONEN);
    }

    /** Richtet einen Tresor im Ordner ein (Passwort A); er ist danach entsperrt. */
    private static Tresor eingerichtet(Path ordner) {
        Tresor tresor = oeffnen(ordner);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortA()));
        return tresor;
    }

    private Sitzung sitzung(Tresor tresor) {
        return Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), tresor, new TestZwischenablage(), dialoge);
    }

    private static List<String> namen(Path ordner) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private static boolean enthaelt(byte[] heu, byte[] n) {
        for (int i = 0; i + n.length <= heu.length; i++) {
            if (Arrays.equals(heu, i, i + n.length, n, 0, n.length)) {
                return true;
            }
        }
        return false;
    }

    /** Alle Begriffe, Arten, Anzeigenamen, Typ- und Schluesselwoerter des Eintrags, nach denen gesucht wird. */
    // Umgestellt durch einsatzreife T-2 (AK-6): kurze Suchtexte (unter 8 Zeichen: HOST, KONTO, PROJEKT, BEGRIFF,
    // [HOST], [KONTO], Server, Konto, Projekt, wort =, anzeige, stufe, sicher, egal) → die vollstaendige kanonische
    // Zeile bzw. der Abschnittskopf samt Anzeigezeile, in der sie stehen; kein Suchtext ist kuerzer als 8 Zeichen.
    private static final List<String> KLARTEXTE = List.of("ArvisPro", "SRV-APP07", "svc_abr_export", MARKE,
            "PROGRAMM", "[HOST]\nanzeige = Server", "[KONTO]\nanzeige = Konto", "[PROJEKT]\nanzeige = Projekt",
            "[BEGRIFF]\nanzeige = Sonstiger Begriff", "[PROGRAMM]", "Programm", "anzeige = Server", "anzeige = Konto",
            "anzeige = Projekt", "Sonstiger Begriff", "wort = ArvisPro", "wort = SRV-APP07", "stufe = sicher",
            "schreibweise = egal", "profil-name", "Eigene Begriffe");

    /**
     * Die kurzen Woerter, die vor T-2 einzeln gesucht wurden (AK-6, zweite Moeglichkeit): Sie werden zusaetzlich zu den
     * langen Zeilen einzeln gesucht, damit ein Leck in anderer Form (Zeilenende, Leerzeichen) nicht verdeckt wird.
     * Ein Zufallstreffer ist durch eine Gegenprobe ausgeschlossen: Es zaehlt nur ein Treffer, der nicht auch in einer
     * Tresordatei ohne diese Klartexte steht (nach dem Entfernen aller Begriffe).
     */
    private static final List<String> KURZE_WOERTER = List.of("HOST", "KONTO", "PROJEKT", "BEGRIFF", "[HOST]",
            "[KONTO]", "Server", "Konto", "Projekt", "wort =", "anzeige", "stufe", "sicher", "egal");

    /**
     * Nummer des ersten kurzen Wortes, das in {@code datei} steht, aber nicht in {@code kontrolle} (Datei ohne den
     * Klartext), sonst -1.
     */
    private static int kurzesWortNurInDatei(byte[] datei, byte[] kontrolle) {
        for (int i = 0; i < KURZE_WOERTER.size(); i++) {
            List<String> wort = List.of(KURZE_WOERTER.get(i));
            if (gefundenerKlartext(datei, wort) >= 0 && gefundenerKlartext(kontrolle, wort) < 0) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void ak6_kurzeWoerterEinzeln_gegenprobeSchliesstZufallstreffer_aus() {
        byte[] mitHost = "xxHOSTxx".getBytes(StandardCharsets.UTF_8);
        byte[] ohne = "xxxxxxxx".getBytes(StandardCharsets.UTF_8);
        assertEquals(0, kurzesWortNurInDatei(mitHost, ohne), "Selbsttest: Leck wird gefunden");
        assertEquals(-1, kurzesWortNurInDatei(mitHost, mitHost), "Selbsttest: Zufallstreffer (auch in der Kontrolle)");
        assertEquals(-1, kurzesWortNurInDatei(ohne, ohne), "Selbsttest: nichts gefunden");
        byte[] utf16 = "xxKONTOxx".getBytes(StandardCharsets.UTF_16LE);
        assertEquals(1, kurzesWortNurInDatei(utf16, ohne), "Selbsttest: auch in UTF-16");
    }

    /** Der kuerzeste erlaubte Suchtext (AK-6). */
    static final int MINDESTLAENGE_SUCHTEXT = 8;

    /** Die Nummer des ersten Suchtextes mit weniger als {@link #MINDESTLAENGE_SUCHTEXT} Zeichen, sonst -1. */
    private static int ersterZuKurzerSuchtext(List<String> texte) {
        for (int i = 0; i < texte.size(); i++) {
            if (texte.get(i).length() < MINDESTLAENGE_SUCHTEXT) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void ak6_keinSuchtextIstKuerzerAlsAchtZeichen_undDieLaengenpruefungSchlaegtBeiKurzemAn() {
        assertEquals(-1, ersterZuKurzerSuchtext(KLARTEXTE), "AK-6: Nummer des zu kurzen Suchtextes");
        assertEquals(1, ersterZuKurzerSuchtext(List.of("ArvisPro", "HOST", "SRV-APP07")), "Selbsttest: 4 Zeichen");
        assertEquals(-1, ersterZuKurzerSuchtext(List.of("12345678")), "Selbsttest: genau 8 Zeichen genuegen");
        assertEquals(0, ersterZuKurzerSuchtext(List.of("1234567")), "Selbsttest: 7 Zeichen genuegen nicht");
    }

    /** Ob einer der Texte in UTF-8, UTF-16LE oder UTF-16BE in den Bytes steht; liefert nur die Nummer des Textes. */
    private static int gefundenerKlartext(byte[] datei, List<String> texte) {
        for (int i = 0; i < texte.size(); i++) {
            for (Charset cs : List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16BE)) {
                if (enthaelt(datei, texte.get(i).getBytes(cs))) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** Scannt den Text und merkt das Wort mit der Art (Index der Liste). */
    private void merken(Sitzung s, String text, String wort, int art) {
        Attrappen.scannen(s, text);
        int[] st = stelle(text, wort);
        dialoge.artIndex = art;
        s.begriffMerken(st[0], st[1]);
    }

    /** Der Inhalt des Eintrags {@code begriffe}, gelesen ueber einen frischen Tresor auf der Datei. */
    private byte[] eintrag(Path ordner) {
        Tresor tresor = oeffnen(ordner);
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        Lesung lesung = tresor.eintragLesen(Begriffsbedienung.EINTRAG);
        assertEquals(TresorErgebnis.OK, lesung.ergebnis());
        byte[] kopie = lesung.inhalt().orElse(null);
        lesung.ueberschreiben();
        tresor.sperren();
        return kopie;
    }

    private void alleEntfernen(Sitzung s) {
        dialoge.entfernenBestaetigt = true;
        dialoge.beiVerwalten = liste -> {
            while (liste.anzahl() > 0) {
                liste.entfernen(0);
            }
        };
        s.begriffeVerwalten();
    }

    // ------------------------------------------------------------------ AK-1, AK-22

    @Test
    void ak1_ak22_nachMerkenUndEntfernen_genauDieTresordatei_keinKlartext_eintragIstE1() throws IOException {
        Sitzung s = sitzung(eingerichtet(ordner()));
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Einrichten genau die Tresordatei");

        merken(s, SATZ, "ArvisPro", PROGRAMM);
        merken(s, SATZ, "SRV-APP07", SERVER);
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());

        // AK-22: die vom Tresor gelieferten Bytes sind Inhalt E1 (Neu-Entsperren, Lesen)
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.e1(), eintrag(ordner())), "AK-22: Eintrag ist Inhalt E1");

        merken(s, MARKE_SATZ, MARKE, KONTO);
        assertEquals("Eigene Begriffe: 3", s.begriffeanzeige());
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Merken genau die Tresordatei");
        byte[] mitBegriffen = Files.readAllBytes(datei());
        assertEquals(-1, gefundenerKlartext(mitBegriffen, KLARTEXTE), "AK-1: Klartext in der Tresordatei (Nr.)");

        alleEntfernen(s);
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Entfernen genau die Tresordatei");
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.nurKopf(), eintrag(ordner())),
                "nach dem Entfernen bleibt der Eintrag mit dem Kopf");
        byte[] nachEntfernen = Files.readAllBytes(datei());
        assertEquals(-1, gefundenerKlartext(nachEntfernen, KLARTEXTE), "AK-1: Klartext nach dem Entfernen (Nr.)");
        // AK-6 (zweite Moeglichkeit): die kurzen Woerter einzeln, mit der Datei nach dem Entfernen als Gegenprobe
        assertEquals(-1, kurzesWortNurInDatei(mitBegriffen, nachEntfernen), "AK-6: kurzes Wort in der Datei (Nr.)");
        assertEquals(List.of(), namen(wurzel).stream().filter(n -> !n.equals("SkillShield")).toList(),
                "ausserhalb des Ordners entstand nichts (keine Begriffsdatei)");
    }

    @Test
    void ak22_fuenfhundertBegriffeUndUmlaute_schreibenNeuEntsperrenLesen_gleicherInhalt() throws IOException {
        Tresor tresor = eingerichtet(ordner());
        String umlaut = "Gr" + Character.toString(0xF6) + Character.toString(0xDF) + "enordnung";
        String satz = "Die " + umlaut + " ist gemeint";
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(Begriffsbedienung.EINTRAG,
                EigeneBegriffeTestdaten.inhalt500()));
        tresor.sperren();

        byte[] gelesen = eintrag(ordner());

        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.inhalt500(), gelesen), "500 Begriffe: gleicher Inhalt");
        assertEquals(500, EigeneBegriffe.lesen(gelesen).orElseThrow().anzahl(), "500 Begriffe");

        Tresor zweiter = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, zweiter.entsperren(TresorTestAufbau.passwortA()));
        Sitzung s2 = sitzung(zweiter);
        merken(s2, satz, umlaut, KONTO);
        assertEquals("Eigene Begriffe: 500", s2.begriffeanzeige(), "der 501. Begriff wird abgelehnt");
        assertTrue(s2.statusleiste().meldung().equals(Texte.begriffAblehnung(
                EigeneBegriffe.Ablehnung.GRENZE_ERREICHT)), "Ablehnung wegen der Grenze");
        assertTrue(Arrays.equals(EigeneBegriffeTestdaten.inhalt500(), eintrag(ordner())),
                "Eintrag byte-gleich nach der Ablehnung");

        // Umlaute: schreiben, neu entsperren, lesen: gleicher Inhalt, gleiche Begriffe
        Tresor dritter = eingerichtet(wurzel.resolve("Umlaute"));
        Sitzung s3 = sitzung(dritter);
        merken(s3, satz, umlaut, KONTO);
        byte[] mitUmlaut = eintrag(wurzel.resolve("Umlaute"));
        List<EigeneBegriffe.Begriff> begriffe = EigeneBegriffe.lesen(mitUmlaut).orElseThrow().begriffe();
        assertEquals(1, begriffe.size());
        assertTrue(begriffe.get(0).wort().equals(umlaut), "Umlaute bleiben zeichengleich");
        List<String> mitWort = new ArrayList<>(KLARTEXTE);
        mitWort.add(umlaut);
        assertEquals(-1, gefundenerKlartext(Files.readAllBytes(wurzel.resolve("Umlaute").resolve(DATEINAME)), mitWort),
                "Klartext in der Datei mit Umlauten (Nr.)");
    }

    // ------------------------------------------------------------------ AK-10

    @Test
    void ak10_profildatei_bleibtNachMerkenUndEntfernenByteUndZeitgleich_undIstNieQuelleDerBegriffe()
            throws IOException {
        Tresor tresor = eingerichtet(ordner());
        Path profil = ordner().resolve(ProfilDatei.DATEINAME);
        Files.write(profil, ProfilTestdaten.bytesA());
        Files.setLastModifiedTime(profil, FileTime.from(Instant.parse("2023-11-14T22:13:20Z")));
        byte[] vorher = Files.readAllBytes(profil);
        FileTime zeit = Files.getLastModifiedTime(profil);
        ProfilZustand zustand = ProfilDatei.laden(ordner());
        assertEquals(ProfilZustand.Art.GELADEN, zustand.art());
        Sitzung s = Sitzung.mitProfilUndTresor(zustand, tresor, new TestZwischenablage(), dialoge);
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige(), "das Admin-Profil liefert keine eigenen Begriffe");

        merken(s, SATZ, "SRV-APP07", SERVER);
        merken(s, SATZ, "ArvisPro", PROGRAMM);
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        Attrappen.scannen(s, SATZ);
        assertEquals(1, eigeneFunde(s), "ArvisPro steht im Profil (Vorrang), SRV-APP07 ist ein eigener Fund");
        alleEntfernen(s);

        assertTrue(Arrays.equals(vorher, Files.readAllBytes(profil)), "AK-10: Bytes der Profildatei");
        assertEquals(zeit, Files.getLastModifiedTime(profil), "AK-10: Aenderungszeit der Profildatei");
        assertEquals(List.of(DATEINAME, ProfilDatei.DATEINAME).stream().sorted().toList(), namen(ordner()),
                "im Ordner liegen nur Tresordatei und Profildatei");
    }

    // ------------------------------------------------------------------ AK-21 (Datei)

    @Test
    void ak21_keinSchreibrecht_meldungDesTresors_dateiByteGleich_markierungBleibt_nachherBedienbar_unterWindows()
            throws IOException {
        Assumptions.assumeTrue(System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows"),
                "nur unter Windows (schreibgeschuetzte Datei): nicht geprueft");
        Sitzung s = sitzung(eingerichtet(ordner()));
        Attrappen.scannen(s, SATZ);
        byte[] stand = Files.readAllBytes(datei());
        Files.setAttribute(datei(), "dos:readonly", true);
        try {
            int[] st = stelle(SATZ, "ArvisPro");
            dialoge.artIndex = PROGRAMM;
            s.begriffMerken(st[0], st[1]);

            assertTrue(s.statusleiste().meldung().contains(Texte.TRESOR_NICHT_GESPEICHERT), "Meldung des Tresors");
            assertTrue(s.statusleiste().meldung().contains("Nichts gemerkt."), "Nichts gemerkt");
            assertEquals(1, dialoge.fehler.size(), "ein Fehlerdialog");
            assertTrue(dialoge.fehler.get(0).startsWith(Texte.TRESOR_NICHT_GESPEICHERT), "Text des Tresors");
            assertFalse(dialoge.fehler.get(0).contains("ArvisPro"), "kein Begriff im Fehlerdialog");
            assertFalse(s.statusleiste().meldung().contains("ArvisPro"), "kein Begriff in der Meldung");
            assertTrue(Arrays.equals(stand, Files.readAllBytes(datei())), "Tresordatei byte-gleich");
            assertTrue(s.zeilen().stream().anyMatch(z -> z.fund().type().name().equals("TEXT")),
                    "die Markierung im aktuellen Text bleibt (D-8)");
        } finally {
            Files.setAttribute(datei(), "dos:readonly", false);
        }
        assertEquals(List.of(DATEINAME), namen(ordner()), "keine Zwischendatei");
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige(), "nichts wurde in den Erkenner uebernommen");

        merken(s, SATZ, "SRV-APP07", SERVER);
        assertEquals("Eigene Begriffe: 1", s.begriffeanzeige(), "das Programm bleibt bedienbar");
    }

    @Test
    void ak21_dateiVeraendert_meldungDesTresorsUnveraendert_dateiByteGleich_markierungBleibt_gesperrt()
            throws IOException {
        Sitzung s = sitzung(eingerichtet(ordner()));
        Attrappen.scannen(s, SATZ);
        // ein zweites Programm aendert das Passwort
        Tresor zweites = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, zweites.entsperren(TresorTestAufbau.passwortA()));
        assertEquals(TresorErgebnis.OK, zweites.passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
        byte[] stand = Files.readAllBytes(datei());

        int[] st = stelle(SATZ, "ArvisPro");
        dialoge.artIndex = PROGRAMM;
        s.begriffMerken(st[0], st[1]);

        assertTrue(s.statusleiste().meldung().contains(Texte.TRESOR_VERAENDERT), "Meldung des Tresors unveraendert");
        assertTrue(dialoge.fehler.stream().anyMatch(f -> f.contains(Texte.TRESOR_VERAENDERT)), "Fehlerdialog");
        assertTrue(Arrays.equals(stand, Files.readAllBytes(datei())), "es wurde nichts geschrieben");
        assertEquals(List.of(DATEINAME), namen(ordner()));
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
        assertEquals(1, manuelleFundeAn(s, st), "die Markierung bleibt (Schutz geht vor): genau ein manueller Fund");
        Attrappen.scannen(s, SATZ);
        assertEquals(0, eigeneFunde(s), "ohne entsperrten Tresor kein eigener Fund");
        assertTrue(s.statusleiste().meldung().endsWith(Texte.SCAN_OHNE_BEGRIFFE), "Hinweis nach dem Scan");
    }

    @Test
    void ak21_dateiNachDemEntsperrenGeloescht_nichtsWirdAngelegt_markierungBleibt() throws IOException {
        Sitzung s = sitzung(eingerichtet(ordner()));
        Attrappen.scannen(s, SATZ);
        Files.delete(datei());

        int[] st = stelle(SATZ, "ArvisPro");
        dialoge.artIndex = PROGRAMM;
        s.begriffMerken(st[0], st[1]);

        assertEquals(List.of(), namen(ordner()), "die Datei wurde nicht neu angelegt");
        assertFalse(s.begriffeanzeige().startsWith("Eigene Begriffe: "), "die Begriffe gelten nicht als angewendet");
        assertEquals(1, manuelleFundeAn(s, st), "die Markierung bleibt (Schutz geht vor): genau ein manueller Fund");
        assertTrue(s.statusleiste().meldung().contains("Nichts gemerkt."), "Nichts gemerkt");
        Tresor neu = oeffnen(ordner());
        assertEquals(TresorZustand.KEIN_TRESOR, neu.zustand());
    }
}
