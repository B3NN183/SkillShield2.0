package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.TresorAblage;
import de.skillshield.vault.Lesung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorZustand;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Der echte {@code Tresor} auf der echten Datei-Ablage (tresor-grundlage T-5, Plan Kap. 9, T-5; AK-10, AK-25, AK-28,
 * AK-29, AK-31, G-6): {@code Tresor.Leser} und {@code Tresor.Schreiber} werden mit {@code ablage::lesen} und
 * {@code ablage::ersetzen} gefuellt, genau wie die Verdrahtung in app es spaeter tut. Der Test liegt in {@code app},
 * weil nur dort {@code io} und {@code vault} zusammen auf dem Klassenpfad sind ({@code io} darf nicht von
 * {@code vault} abhaengen). Alles arbeitet in {@code @TempDir} ueber die Test-Fabrik der Ablage; nie wird der echte
 * Benutzerbereich beruehrt. Passwoerter, Marke und Iterationszahl kommen zentral aus {@code TresorTestdaten} (Test-JAR
 * des Moduls vault, ab T-7 Test-Abhaengigkeit von app); die Marke im Inhalt darf nie in der Datei oder ihren Namen
 * stehen.
 */
class TresorDateiGesamtTest {

    private static final String DATEINAME = TresorAblage.DATEINAME;
    private static final int ITERATIONEN = TresorTestdaten.TEST_ITERATIONEN;
    private static final String MARKE = TresorTestdaten.MARKE;

    @TempDir
    Path wurzel;

    private Path ordner() {
        return wurzel.resolve("SkillShield");
    }

    private Path datei() {
        return ordner().resolve(DATEINAME);
    }

    private static char[] passwortA() {
        return TresorTestdaten.passwortA();
    }

    private static char[] passwortB() {
        return TresorTestdaten.passwortB();
    }

    /** UTF-8-Bytes eines Passworts, ohne je einen {@code String} zu bilden. */
    private static byte[] utf8(char[] zeichen) {
        java.nio.ByteBuffer puffer = StandardCharsets.UTF_8.encode(java.nio.CharBuffer.wrap(zeichen));
        byte[] bytes = new byte[puffer.remaining()];
        puffer.get(bytes);
        return bytes;
    }

    private static byte[] marke() {
        return MARKE.getBytes(StandardCharsets.UTF_8);
    }

    private static Tresor oeffnen(Path ordner) {
        TresorAblage ablage = TresorAblage.imOrdner(ordner);
        return Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, ITERATIONEN);
    }

    private static List<String> namen(Path ordner) throws IOException {
        try (Stream<Path> s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private static boolean enthaelt(byte[] heu, byte[] nadel) {
        for (int i = 0; i + nadel.length <= heu.length; i++) {
            if (Arrays.equals(heu, i, i + nadel.length, nadel, 0, nadel.length)) {
                return true;
            }
        }
        return false;
    }

    private static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    // ------------------------------------------------------------------ Lebenslauf der Datei

    @Test
    void einrichtenEintragAendernZuruecksetzen_hinterlaesstJeweilsGenauEineDatei() throws IOException {
        Files.createDirectory(ordner()); // der Ordner darf auch fehlen; hier besteht er und ist leer
        Tresor tresor = oeffnen(ordner());
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());

        assertEquals(TresorErgebnis.OK, tresor.einrichten(passwortA(), passwortA()));
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Einrichten genau eine Datei");
        byte[] nachEinrichten = Files.readAllBytes(datei());

        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", marke()));
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Eintrag genau eine Datei");
        byte[] nachEintrag = Files.readAllBytes(datei());
        assertFalse(gleich(nachEinrichten, nachEintrag), "die Datei hat sich geaendert");

        assertEquals(TresorErgebnis.OK, tresor.passwortAendern(passwortA(), passwortB(), passwortB()));
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach der Passwortaenderung genau eine Datei");
        byte[] nachAendern = Files.readAllBytes(datei());
        assertFalse(gleich(nachEintrag, nachAendern), "neuer Stand");

        // ein zweites Programm mit demselben Ordner: das alte Passwort passt nicht mehr, das neue schon
        Tresor zweites = oeffnen(ordner());
        assertEquals(TresorZustand.GESPERRT, zweites.zustand());
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, zweites.entsperren(passwortA()));
        assertEquals(TresorErgebnis.OK, zweites.entsperren(passwortB()));
        Lesung lesung = zweites.eintragLesen("probe");
        assertEquals(TresorErgebnis.OK, lesung.ergebnis());
        assertTrue(gleich(marke(), lesung.inhalt().orElseThrow()), "der Eintrag ist nach der Aenderung lesbar");
        lesung.ueberschreiben();

        assertEquals(TresorErgebnis.OK, zweites.zuruecksetzen(passwortA(), passwortA()));
        assertEquals(List.of(DATEINAME), namen(ordner()), "nach dem Zuruecksetzen genau eine Datei");
        assertEquals(List.of(), zweites.namen().namen(), "der Tresor ist leer");
        Tresor drittes = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, drittes.entsperren(passwortA()));
        assertEquals(List.of(), drittes.namen().namen(), "auch in der Datei ist nichts mehr");
        assertEquals(List.of(DATEINAME), namen(ordner()));
    }

    @Test
    void ordnerFehlt_einrichtenLegtIhnAn_dateiUndSonstNichts() throws IOException {
        Tresor tresor = oeffnen(ordner());

        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(TresorErgebnis.OK, tresor.einrichten(passwortA(), passwortA()));

        assertEquals(List.of(DATEINAME), namen(ordner()));
        assertEquals(List.of("SkillShield"), namen(wurzel), "ausserhalb des Ordners entstand nichts");
    }

    @Test
    void elternordnerFehlt_einrichtenMeldetNichtGespeichert_nichtsWirdAngelegt() throws IOException {
        Path ort = wurzel.resolve("gibt-es-nicht").resolve("SkillShield");
        Tresor tresor = oeffnen(ort);

        assertEquals(TresorErgebnis.NICHT_GESPEICHERT, tresor.einrichten(passwortA(), passwortA()));

        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand(), "der Zustand blieb");
        assertEquals(List.of(), namen(wurzel), "weder Elternordner noch Tresorordner wurden angelegt");
    }

    @Test
    void dieDateiEnthaeltWederMarkeNochPasswortNochNamen_dieNamenAuchNicht() throws IOException {
        Tresor tresor = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, tresor.einrichten(passwortA(), passwortA()));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe-eintrag", marke()));

        byte[] inhalt = Files.readAllBytes(datei());

        assertFalse(enthaelt(inhalt, marke()), "die Marke steht nicht in der Datei");
        assertFalse(enthaelt(inhalt, utf8(passwortA())), "kein Passwort");
        assertFalse(enthaelt(inhalt, "probe-eintrag".getBytes(StandardCharsets.UTF_8)), "kein Eintragsname");
        assertFalse(enthaelt(inhalt, "Passwort".getBytes(StandardCharsets.UTF_8)), "kein Teil des Passwortes");
        for (String name : namen(ordner())) {
            assertFalse(name.contains(MARKE) || name.contains("probe"), "kein Inhalt in einem Dateinamen");
        }
    }

    @Test
    void ablageLiefertDieBytesDerDatei_undNichtsAnderes() throws IOException {
        TresorAblage ablage = TresorAblage.imOrdner(ordner());
        assertTrue(ablage.lesen().isEmpty(), "ohne Datei: leer");
        Tresor tresor = Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, ITERATIONEN);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(passwortA(), passwortA()));

        assertTrue(gleich(Files.readAllBytes(datei()), ablage.lesen().orElseThrow()), "Lesestelle gleich Datei");
        assertEquals("TresorAblage", ablage.toString());
    }

    // ------------------------------------------------------------------ zwei Programme

    @Test
    void zweiProgramme_aufDerselbenDatei_lesenVorSchreiben_keinEintragGehtVerloren() throws IOException {
        Tresor a = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, a.einrichten(passwortA(), passwortA()));
        Tresor b = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, b.entsperren(passwortA()));

        assertEquals(TresorErgebnis.OK, a.eintragSchreiben("a", marke()));
        assertEquals(TresorErgebnis.OK, b.eintragSchreiben("b", marke()));

        assertEquals(List.of("a", "b"), b.namen().namen(), "B las vor dem Schreiben neu und ueberschrieb A nicht");
        assertEquals(List.of("a", "b"), a.namen().namen());
        assertEquals(List.of(DATEINAME), namen(ordner()), "immer genau eine, vollstaendige Datei");
    }

    @Test
    void zweiProgramme_einesAendertDasPasswort_dasAndereSchreibtNicht_dieDateiBleibtDerStandDesErsten()
            throws IOException {
        Tresor a = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, a.einrichten(passwortA(), passwortA()));
        Tresor b = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, b.entsperren(passwortA()));
        assertEquals(TresorErgebnis.OK, a.passwortAendern(passwortA(), passwortB(), passwortB()));
        byte[] stand = Files.readAllBytes(datei());

        assertEquals(TresorErgebnis.VERAENDERT, b.eintragSchreiben("b", marke()));

        assertTrue(gleich(stand, Files.readAllBytes(datei())), "nichts wurde geschrieben");
        assertEquals(List.of(DATEINAME), namen(ordner()));
        assertEquals(TresorZustand.GESPERRT, b.zustand(), "B ist gesperrt und muss neu entsperren");
    }

    // ------------------------------------------------------------------ G-6

    @Test
    void bekannteGrenze_g6_kopieDerDateiIstMitDemPasswortEntsperrbar_ratenAusserhalbOhneGrenze() throws IOException {
        Tresor original = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, original.einrichten(passwortA(), passwortA()));
        assertEquals(TresorErgebnis.OK, original.eintragSchreiben("probe", marke()));
        Path kopieOrdner = Files.createDirectory(wurzel.resolve("kopie"));
        Files.copy(datei(), kopieOrdner.resolve(DATEINAME));

        Tresor kopie = oeffnen(kopieOrdner);

        assertEquals(TresorZustand.GESPERRT, kopie.zustand(), "die Kopie ist ein Tresor wie das Original");
        for (int i = 0; i < 5; i++) {
            assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, kopie.entsperren(passwortB()),
                    "beliebig viele Fehlversuche ausserhalb des Programms, keine Sperre");
        }
        assertEquals(TresorErgebnis.OK, kopie.entsperren(passwortA()), "mit dem Passwort oeffnet sich die Kopie");
        Lesung lesung = kopie.eintragLesen("probe");
        assertTrue(gleich(marke(), lesung.inhalt().orElseThrow()), "und liefert den Inhalt");
        lesung.ueberschreiben();
    }

    // ------------------------------------------------------------------ Fehler am Dateisystem

    @Test
    void zielIstEinOrdner_dieAblageKannNichtLesenUndNichtSchreiben() throws IOException {
        Files.createDirectories(datei());

        Tresor tresor = oeffnen(ordner());

        assertEquals(TresorZustand.NICHT_LESBAR, tresor.zustand());
        assertFalse(tresor.zuruecksetzen(passwortA(), passwortA()) == TresorErgebnis.OK,
                "auch das Schreiben (Zuruecksetzen) scheitert");
        assertEquals(List.of(DATEINAME), namen(ordner()), "nichts wurde veraendert oder angelegt");
        assertTrue(Files.isDirectory(datei()));
    }

    // ------------------------------------------------------------------ G-9

    /**
     * G-9 (erweitert, Nachtrag zu T-5, Punkt 3): Entsteht eine Tresordatei genau zwischen dem letzten Lesen und dem
     * Ersetzen, ersetzt {@code einrichten} einen ganzen vorhandenen Tresor. Deterministisch nachgestellt: Der
     * Schreiber-Haken richtet vor dem ersten Ersetzen ueber die Ablage einen zweiten Tresor mit Eintrag ein.
     */
    @Test
    void bekannteGrenze_g9_einrichtenErsetztEinenTresor_derZwischenLesenUndErsetzenEntsteht() throws IOException {
        TresorAblage ablage = TresorAblage.imOrdner(ordner());
        boolean[] eingeschoben = {false};
        Tresor a = Tresor.oeffnenMitIterationen(ablage::lesen, inhalt -> {
            if (!eingeschoben[0]) {
                eingeschoben[0] = true;
                Tresor b = oeffnen(ordner()); // das zweite Programm: liest "kein Tresor" und richtet im selben Zug ein
                assertEquals(TresorErgebnis.OK, b.einrichten(passwortB(), passwortB()));
                assertEquals(TresorErgebnis.OK, b.eintragSchreiben("wichtig", marke()));
            }
            ablage.ersetzen(inhalt);
        }, ITERATIONEN);
        assertEquals(TresorZustand.KEIN_TRESOR, a.zustand());

        assertEquals(TresorErgebnis.OK, a.einrichten(passwortA(), passwortA()));

        assertEquals(List.of(DATEINAME), namen(ordner()), "weiter genau eine Datei");
        Tresor pruefer = oeffnen(ordner());
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, pruefer.entsperren(passwortB()),
                "der Tresor des zweiten Programms wurde ersetzt");
        assertEquals(TresorErgebnis.OK, pruefer.entsperren(passwortA()));
        assertEquals(List.of(), pruefer.namen().namen(), "sein Eintrag ist weg (Verfuegbarkeit, nie Vertraulichkeit)");
    }

    @Test
    void passwortwechselScheitertAmDateisystem_meldetNichtGespeichert_altesPasswortGiltWeiter_unterWindows()
            throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows (schreibgeschuetztes Ziel): nicht geprueft");
        Tresor tresor = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, tresor.einrichten(passwortA(), passwortA()));
        byte[] stand = Files.readAllBytes(datei());
        Files.setAttribute(datei(), "dos:readonly", true);
        try {
            assertEquals(TresorErgebnis.NICHT_GESPEICHERT,
                    tresor.passwortAendern(passwortA(), passwortB(), passwortB()));
            assertTrue(gleich(stand, Files.readAllBytes(datei())), "die Datei blieb byte-gleich");
        } finally {
            Files.setAttribute(datei(), "dos:readonly", false);
        }

        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand(), "im Speicher gilt der alte Schluessel weiter");
        assertEquals(List.of(DATEINAME), namen(ordner()), "keine Zwischendatei");
        Tresor neu = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, neu.entsperren(passwortA()), "das alte Passwort gilt weiter");
    }

    @Test
    void passwortwechselMeldetOkAuchWennDasAufraeumenDanachScheitert_unterWindows() throws IOException {
        Assumptions.assumeTrue(windows(), "nur unter Windows (schreibgeschuetzter Rest): nicht geprueft");
        Tresor tresor = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, tresor.einrichten(passwortA(), passwortA()));
        Path rest = ordner().resolve("skillshield-tresor.bin.ab01cd23ef45ab67.neu");
        Files.write(rest, new byte[] {1, 2, 3});
        Files.setAttribute(rest, "dos:readonly", true);
        try {
            // das Loeschen des Rests scheitert vor und nach dem Verschieben; das Ergebnis bleibt OK
            assertEquals(TresorErgebnis.OK, tresor.passwortAendern(passwortA(), passwortB(), passwortB()));
        } finally {
            Files.setAttribute(rest, "dos:readonly", false);
        }

        Tresor neu = oeffnen(ordner());
        assertEquals(TresorErgebnis.OK, neu.entsperren(passwortB()), "die Datei traegt das neue Passwort");
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, oeffnen(ordner()).entsperren(passwortA()));
    }
}
