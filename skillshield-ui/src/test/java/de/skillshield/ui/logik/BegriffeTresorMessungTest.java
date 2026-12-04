package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.io.TresorAblage;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.TresorTestAufbau.Aussenwelt;
import de.skillshield.ui.logik.Attrappen.TestDialoge;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.vault.Lesung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import de.skillshield.vault.TresorZustand;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Messung der Tresor-Schnittstelle fuer das Feature eigene-begriffe (Plan Kapitel 7.1 V-8 und 7.5, T-1): Der Abgleich
 * kompiliert und laeuft gegen den Tresor aus {@code tresor-grundlage}: {@code zustand()} (alle fuenf Werte),
 * {@code eintragLesen} (Lesung mit Kopie, {@code ueberschreiben()}, liest die Datei bei jedem Aufruf neu),
 * {@code eintragSchreiben} und {@code eintragEntfernen} mit allen Ergebnissen, "Tresor veraendert" mit dem Zustand
 * nach der frischen Datei (Nachtrag der Hauptsitzung vom 04.12.2026: nicht immer "gesperrt"), die Fehlerhaken der
 * Speicher-Ablage, {@code Sitzung.mitProfilUndTresor}, {@code tresorbedienung().tresor()} und
 * {@code tresorGeaendert()}; dazu die Dauer von {@code eintragSchreiben} mit 200 000 Byte (Median aus 20, In-Speicher
 * und echte Datei in {@code @TempDir}; Schwelle 150 ms). Die gemessenen Werte stehen als Ist-Werte in den Tests; sie
 * sind ab Abnahme von T-1 eingefroren (Plan 6.2). Alles im Arbeitsspeicher oder in {@code @TempDir}; der echte
 * Benutzerbereich wird nie beruehrt. Die Eintragsinhalte sind synthetisch; die Marke steht in keiner Meldung.
 *
 * <p>Gemessen in T-1: Die Schnittstelle des Plans (Kapitel 2.2 von tresor-grundlage) stimmt in Namen, Signaturen
 * und Bedeutung; abweichend vom Wortlaut des Plans eigene-begriffe (Kapitel 1.6, 1.7) bleibt der Zustand nach
 * {@code VERAENDERT} nicht "gesperrt", sondern folgt der frischen Datei (kein Tresor, gesperrt, nicht lesbar), wie
 * der Nachtrag der Hauptsitzung es vorwegnimmt.
 */
class BegriffeTresorMessungTest {

    private static final String NAME = "begriffe";
    private static final String KOPF = "profil-version = 1\nprofil-name = Eigene Begriffe\n";

    @TempDir
    Path wurzel;

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Synthetischer Inhalt mit mindestens {@code mindestens} Byte (nur Kopf und Wortzeilen). */
    private static byte[] inhalt(int mindestens) {
        StringBuilder b = new StringBuilder(KOPF).append("[PROGRAMM]\nanzeige = Programm\nstufe = sicher\n");
        b.append("schreibweise = egal\n");
        for (int i = 0; b.length() < mindestens; i++) {
            b.append("wort = WortNr").append(i).append("Q\n");
        }
        return bytes(b.toString());
    }

    private static Tresor entsperrt(SpeicherAblage ablage) {
        Tresor tresor = TresorTestAufbau.oeffnen(ablage);
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());
        return tresor;
    }

    private static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    private static String zeilen(Map<String, String> ist) {
        StringBuilder b = new StringBuilder();
        ist.forEach((k, v) -> b.append(k).append('=').append(v).append('\n'));
        return b.toString();
    }

    // ------------------------------------------------------------------ Lesen, Schreiben, Entfernen

    @Test
    void lesenSchreibenEntfernen_ergebnisseKopieUndNeuLesen() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Aussenwelt welt = new Aussenwelt(ablage);
        Tresor tresor = welt.tresor();
        assertEquals(TresorZustand.GESPERRT, tresor.zustand(), "Datei vorhanden, nicht entsperrt");
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());

        // Fehlender Eintrag: OK ohne Inhalt; jeder Aufruf liest die Datei neu
        int lesungen0 = welt.lesungen();
        Lesung leer = tresor.eintragLesen(NAME);
        assertEquals(TresorErgebnis.OK, leer.ergebnis());
        assertTrue(leer.inhalt().isEmpty(), "fehlender Eintrag liefert keinen Inhalt");
        assertEquals(lesungen0 + 1, welt.lesungen(), "Lesen liest die Datei neu");
        tresor.eintragLesen(NAME);
        assertEquals(lesungen0 + 2, welt.lesungen(), "jedes Lesen liest neu");

        // Schreiben: Lesen vor Schreiben, genau ein Schreibvorgang, die Daten des Aufrufers werden kopiert
        String mitMarke = new String(inhalt(1000), StandardCharsets.UTF_8) + "wort = " + TresorTestdaten.MARKE + "\n";
        byte[] daten = bytes(mitMarke);
        byte[] original = daten.clone();
        int lesungen1 = welt.lesungen();
        int schreibungen1 = welt.schreibungen();
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(NAME, daten));
        assertTrue(welt.lesungen() > lesungen1, "Schreiben liest vorher die Datei");
        assertEquals(schreibungen1 + 1, welt.schreibungen(), "ein Schreibvorgang");
        Arrays.fill(daten, (byte) 0);
        Lesung gelesen = tresor.eintragLesen(NAME);
        assertEquals(TresorErgebnis.OK, gelesen.ergebnis());
        assertTrue(gleich(original, gelesen.inhalt().orElseThrow()), "Inhalt unveraendert gespeichert");

        // Der Inhalt enthaelt die Marke; toString darf sie auch bei gefuellter Lesung nicht nennen
        assertTrue(new String(gelesen.inhalt().orElseThrow(), StandardCharsets.UTF_8).contains(TresorTestdaten.MARKE),
                "Vorbedingung: der Inhalt enthaelt die Marke");
        assertFalse(gelesen.toString().contains(TresorTestdaten.MARKE), "toString ohne Inhalt (gefuellt)");

        // Kopie: Aenderung an der gelieferten Kopie wirkt nicht auf die Lesung; ueberschreiben() leert sie
        byte[] kopie = gelesen.inhalt().orElseThrow();
        Arrays.fill(kopie, (byte) 0);
        assertTrue(gleich(original, gelesen.inhalt().orElseThrow()), "jede Kopie ist eigen");
        gelesen.ueberschreiben();
        assertTrue(gelesen.inhalt().isEmpty(), "nach ueberschreiben() kein Inhalt");
        assertEquals(TresorErgebnis.OK, gelesen.ergebnis(), "Ergebnis bleibt");
        assertFalse(gelesen.toString().contains(TresorTestdaten.MARKE), "toString ohne Inhalt");

        // Nur Kopf als Inhalt, dann ersetzen und lesen
        byte[] nurKopf = bytes(KOPF);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(NAME, nurKopf));
        assertTrue(gleich(nurKopf, tresor.eintragLesen(NAME).inhalt().orElseThrow()), "nur Kopf");

        // Entfernen: vorhanden OK; danach leer; fehlend OK ohne Schreiben
        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen(NAME));
        assertTrue(tresor.eintragLesen(NAME).inhalt().isEmpty(), "entfernt");
        int schreibungen2 = welt.schreibungen();
        assertEquals(TresorErgebnis.OK, tresor.eintragEntfernen(NAME), "fehlender Eintrag");
        assertEquals(schreibungen2, welt.schreibungen(), "nichts geschrieben");
    }

    @Test
    void zustaende_alleFuenfWerte_undNichtEntsperrtLiefertGesperrt() {
        Tresor kein = TresorTestAufbau.keinTresor();
        Tresor gesperrt = TresorTestAufbau.gesperrt();
        Tresor nichtLesbar = TresorTestAufbau.nichtLesbar();
        Tresor ohne = TresorTestAufbau.ohneTresorFortgefahren();
        Tresor ohneDatei = Tresor.ohneDatei();
        Tresor frei = TresorTestAufbau.entsperrtLeer();
        assertEquals(TresorZustand.KEIN_TRESOR, kein.zustand());
        assertEquals(TresorZustand.GESPERRT, gesperrt.zustand());
        assertEquals(TresorZustand.NICHT_LESBAR, nichtLesbar.zustand());
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, ohne.zustand());
        assertEquals(TresorZustand.KEIN_TRESOR, ohneDatei.zustand());
        assertEquals(TresorZustand.ENTSPERRT, frei.zustand());
        byte[] daten = inhalt(100);
        for (Tresor t : new Tresor[] {kein, gesperrt, nichtLesbar, ohne, ohneDatei}) {
            TresorZustand vorher = t.zustand();
            Lesung lesung = t.eintragLesen(NAME);
            assertEquals(TresorErgebnis.GESPERRT, lesung.ergebnis(), "Lesen ohne Entsperren: " + vorher);
            assertTrue(lesung.inhalt().isEmpty());
            assertEquals(TresorErgebnis.GESPERRT, t.eintragSchreiben(NAME, daten), "Schreiben: " + vorher);
            assertEquals(TresorErgebnis.GESPERRT, t.eintragEntfernen(NAME), "Entfernen: " + vorher);
            assertEquals(vorher, t.zustand(), "der Zustand aendert sich nicht");
        }
    }

    // ------------------------------------------------------------------ Tresor veraendert (Nachtrag 04.12.2026)

    @Test
    void veraendert_zweitesProgrammAendertDasPasswort_zustandFolgtDerFrischenDatei() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor erstes = entsperrt(ablage);
        assertEquals(TresorErgebnis.OK, erstes.eintragSchreiben(NAME, bytes(KOPF)));
        Tresor zweites = entsperrt(ablage);
        assertEquals(TresorErgebnis.OK, zweites.passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
        int schreibungen = ablage.schreibungen();
        assertEquals(TresorErgebnis.VERAENDERT, erstes.eintragSchreiben(NAME, inhalt(100)), "Schreiben");
        assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben");
        assertEquals(TresorZustand.GESPERRT, erstes.zustand(), "Datei vorhanden und lesbar: gesperrt");
        assertEquals(TresorErgebnis.GESPERRT, erstes.eintragLesen(NAME).ergebnis(), "danach nicht entsperrt");
    }

    @Test
    void veraendert_leseVorSchreiben_zumErgebnisVeraendert_lesenLiefertVeraendert() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor erstes = entsperrt(ablage);
        Tresor zweites = entsperrt(ablage);
        assertEquals(TresorErgebnis.OK, zweites.passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
        Lesung lesung = erstes.eintragLesen(NAME);
        assertEquals(TresorErgebnis.VERAENDERT, lesung.ergebnis(), "Lesen");
        assertTrue(lesung.inhalt().isEmpty());
        assertEquals(TresorZustand.GESPERRT, erstes.zustand());
    }

    @Test
    void veraendert_dateiGeloescht_zustandKeinTresor() {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Aussenwelt welt = new Aussenwelt(ablage);
        Tresor tresor = welt.tresor();
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        welt.loeschen();
        int schreibungen = welt.schreibungen();
        assertEquals(TresorErgebnis.VERAENDERT, tresor.eintragSchreiben(NAME, bytes(KOPF)));
        assertEquals(schreibungen, welt.schreibungen(), "nichts geschrieben");
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand(), "frische Datei: keine");
    }

    @Test
    void veraendert_dateiUnlesbar_zustandNichtLesbar() throws Exception {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = entsperrt(ablage);
        ablage.ersetzen(new byte[] {1, 2, 3});
        assertEquals(TresorErgebnis.VERAENDERT, tresor.eintragSchreiben(NAME, bytes(KOPF)));
        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand(), "frische Datei: nicht lesbar");
    }

    // ------------------------------------------------------------------ Fehlerhaken und Grenzen

    /**
     * Gemessen in T-1: Ein Schreibfehler der Ablage (kein Schreibrecht, Datentraeger voll) liefert
     * {@code NICHT_GESPEICHERT}, der Tresor bleibt entsperrt, die Datei ist byte-gleich, der alte Stand ist lesbar.
     * Ein Lesefehler beim Lesen vor dem Schreiben liefert {@code VERAENDERT}, der Zustand folgt der Datei
     * ({@code NICHT_LESBAR}). Grenzen: 1 MiB plus 1 Byte {@code GRENZE_UEBERSCHRITTEN}, genau 1 MiB und 200 000 Byte
     * {@code OK}.
     */
    private static final String SOLL_FEHLER = """
            schreibfehler.ergebnis=NICHT_GESPEICHERT
            schreibfehler.zustand=ENTSPERRT
            schreibfehler.dateiGleich=true
            schreibfehler.altGelesen=true
            lesefehler.schreiben=VERAENDERT
            lesefehler.zustand=NICHT_LESBAR
            grenze.einMiBPlusEins=GRENZE_UEBERSCHRITTEN
            grenze.genauEinMiB=OK
            grenze.200000=OK
            konstanten=1048576 max, 16 eintraege, 32 name
            """;

    @Test
    void fehlerhaken_undGrenzen_gemesseneErgebnisse() throws Exception {
        Map<String, String> ist = new LinkedHashMap<>();
        // Schreibfehler (kein Schreibrecht, Datentraeger voll): nichts veraendert, Zustand bleibt entsperrt
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = entsperrt(ablage);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(NAME, bytes(KOPF)));
        byte[] vorher = ablage.inhaltKopie().orElseThrow();
        ablage.schreibfehlerSetzen(true);
        ist.put("schreibfehler.ergebnis", tresor.eintragSchreiben(NAME, inhalt(500)).name());
        ist.put("schreibfehler.zustand", tresor.zustand().name());
        ist.put("schreibfehler.dateiGleich", String.valueOf(gleich(vorher, ablage.inhaltKopie().orElseThrow())));
        ablage.schreibfehlerSetzen(false);
        ist.put("schreibfehler.altGelesen", String.valueOf(gleich(bytes(KOPF),
                tresor.eintragLesen(NAME).inhalt().orElseThrow())));
        // Lesefehler der Ablage: wie eine nicht lesbare Datei
        ablage.lesefehlerSetzen(true);
        ist.put("lesefehler.schreiben", tresor.eintragSchreiben(NAME, inhalt(500)).name());
        ist.put("lesefehler.zustand", tresor.zustand().name());
        ablage.lesefehlerSetzen(false);
        // Grenzen: 1 MiB plus 1 Byte, genau 1 MiB, 200 000 Byte
        SpeicherAblage ablage2 = TresorTestAufbau.ablageMitTresor();
        Tresor t2 = entsperrt(ablage2);
        ist.put("grenze.einMiBPlusEins", t2.eintragSchreiben(NAME, new byte[Tresor.MAX_INHALT + 1]).name());
        ist.put("grenze.genauEinMiB", t2.eintragSchreiben(NAME, new byte[Tresor.MAX_INHALT]).name());
        ist.put("grenze.200000", t2.eintragSchreiben(NAME, inhalt(200_000)).name());
        ist.put("konstanten", Tresor.MAX_INHALT + " max, " + Tresor.MAX_EINTRAEGE + " eintraege, "
                + Tresor.MAX_NAME + " name");
        assertEquals(SOLL_FEHLER, zeilen(ist), "Fehlerhaken und Grenzen");
    }

    // ------------------------------------------------------------------ Sitzung

    @Test
    void sitzung_mitProfilUndTresor_gibtDenTresorHeraus_undMeldetAenderungen() {
        Tresor tresor = TresorTestAufbau.entsperrtLeer();
        Sitzung sitzung = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), tresor, new TestZwischenablage(),
                new TestDialoge());
        assertSame(tresor, sitzung.tresorbedienung().tresor(), "derselbe Tresor");
        AtomicInteger aufrufe = new AtomicInteger();
        sitzung.beobachten(aufrufe::incrementAndGet);
        sitzung.tresorGeaendert();
        assertEquals(1, aufrufe.get(), "tresorGeaendert meldet den Beobachtern");
        // Die Sitzung liest den Tresor beim Scannen nie (heute): Zaehler der Ablage
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Aussenwelt welt = new Aussenwelt(ablage);
        Tresor beobachtet = welt.tresor();
        assertEquals(TresorErgebnis.OK, beobachtet.entsperren(TresorTestAufbau.passwortA()));
        Sitzung zwei = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), beobachtet, new TestZwischenablage(),
                new TestDialoge());
        int lesungen = welt.lesungen();
        Attrappen.scannen(zwei, "Mail a@example.org und 192.0.2.47");
        assertEquals(lesungen, welt.lesungen(), "ein Scan liest den Tresor nicht");
        assertEquals(0, welt.schreibungen(), "ein Scan schreibt nicht");
    }

    // ------------------------------------------------------------------ Dauer (V-8)

    private static long mittel(long[] werte) {
        long[] kopie = werte.clone();
        Arrays.sort(kopie);
        return kopie[kopie.length / 2];
    }

    private static long[] messeSchreiben(Tresor tresor, byte[] daten) {
        long[] schreiben = new long[20];
        long[] lesen = new long[20];
        for (int i = 0; i < 20; i++) {
            long t0 = System.nanoTime();
            TresorErgebnis e = tresor.eintragSchreiben(NAME, daten);
            long t1 = System.nanoTime();
            Lesung l = tresor.eintragLesen(NAME);
            long t2 = System.nanoTime();
            assertEquals(TresorErgebnis.OK, e, "Schreiben " + i);
            assertEquals(TresorErgebnis.OK, l.ergebnis(), "Lesen " + i);
            l.ueberschreiben();
            schreiben[i] = (t1 - t0) / 1_000;
            lesen[i] = (t2 - t1) / 1_000;
        }
        return new long[] {mittel(schreiben), mittel(lesen)};
    }

    /**
     * V-8: Median aus 20 Schreibvorgaengen mit 200 000 Byte (in Mikrosekunden gemessen), In-Speicher-Ablage und echte
     * Datei in {@code @TempDir}; Schwelle des Plans 150 ms. Gemessen in T-1 (Entwicklungsrechner, ein Lauf, Mediane):
     * Schreiben im Speicher 5 ms, Lesen im Speicher 2,4 ms; Schreiben in die Datei 8,3 ms, Lesen aus der Datei 3,0 ms.
     * Zeiten lassen sich nicht festschreiben; eingefroren ist die Schwelle von 150 ms.
     */
    @Test
    void dauer_eintragSchreiben200000Byte_medianAus20_unter150ms() {
        byte[] daten = inhalt(200_000);
        assertTrue(daten.length >= 200_000 && daten.length < 200_100, "Groesse des Inhalts");
        Tresor imSpeicher = entsperrt(TresorTestAufbau.ablageMitTresor());
        long[] speicher = messeSchreiben(imSpeicher, daten);

        TresorAblage datei = TresorAblage.imOrdner(wurzel.resolve("SkillShield"));
        Tresor echt = Tresor.oeffnenMitIterationen(datei::lesen, datei::ersetzen, TresorTestdaten.TEST_ITERATIONEN);
        assertEquals(TresorErgebnis.OK, echt.einrichten(TresorTestAufbau.passwortA(), TresorTestAufbau.passwortA()));
        long[] echteDatei = messeSchreiben(echt, daten);

        assertTrue(speicher[0] < 150_000, "Schreiben im Speicher: " + speicher[0] + " us");
        assertTrue(echteDatei[0] < 150_000, "Schreiben in die Datei: " + echteDatei[0] + " us");
        assertTrue(speicher[1] < 150_000, "Lesen im Speicher: " + speicher[1] + " us");
        assertTrue(echteDatei[1] < 150_000, "Lesen aus der Datei: " + echteDatei[1] + " us");
    }
}
