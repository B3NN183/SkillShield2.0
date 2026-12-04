package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatLightLaf;
import de.skillshield.core.profil.Fehlerart;
import de.skillshield.core.profil.ProfilFehler;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Fehlerbehandlung;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.swing.AwtZwischenablage;
import de.skillshield.vault.Lesung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorZustand;
import de.skillshield.ui.swing.HauptPanel;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Startklasse und Verdrahtung ohne sichtbares Fenster (AK-1, AK-2, AK-43, AK-50, AK-51, AK-52). */
class SkillShieldAppTest {

    private static final String MARKER = "klartext-marker-zeta@example.org";

    private static final String FLATLAF_EIGENSCHAFT = "flatlaf.useNativeLibrary";

    private Thread.UncaughtExceptionHandler vorherigerHandler;
    private Locale vorherigeSprache;
    private String vorherigeEigenschaft;

    @BeforeEach
    void globalenZustandMerken() {
        vorherigerHandler = Thread.getDefaultUncaughtExceptionHandler();
        vorherigeSprache = Locale.getDefault();
        vorherigeEigenschaft = System.getProperty(FLATLAF_EIGENSCHAFT);
    }

    @AfterEach
    void globalenZustandZuruecksetzen() {
        Thread.setDefaultUncaughtExceptionHandler(vorherigerHandler);
        Locale.setDefault(vorherigeSprache);
        if (vorherigeEigenschaft == null) {
            System.clearProperty(FLATLAF_EIGENSCHAFT);
        } else {
            System.setProperty(FLATLAF_EIGENSCHAFT, vorherigeEigenschaft);
        }
    }

    /** Dialoge mit fester Antwort; merkt sich die Fragen. */
    private static final class Antwort implements Dialoge {
        final boolean ja;
        final List<Rueckfrage> fragen = new ArrayList<>();

        Antwort(boolean ja) {
            this.ja = ja;
        }

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            fragen.add(frage);
            return ja;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public void fehler(String text) {
        }
    }

    private static void imEreignisThread(Runnable aktion) throws InterruptedException, InvocationTargetException {
        SwingUtilities.invokeAndWait(aktion);
    }

    private static List<Component> alle(Component wurzel) {
        List<Component> liste = new ArrayList<>();
        liste.add(wurzel);
        if (wurzel instanceof Container c) {
            for (Component kind : c.getComponents()) {
                liste.addAll(alle(kind));
            }
        }
        return liste;
    }

    private static Sitzung sitzungMitZuordnung(Dialoge dialoge, Clipboard ablage) {
        Sitzung sitzung = Sitzung.standard(new AwtZwischenablage(ablage), dialoge);
        ScanAuftrag auftrag = sitzung.scanAnfordern("Mail " + MARKER).orElseThrow();
        sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
        sitzung.alleAnwaehlen();
        return sitzung;
    }

    // ------------------------------------------------------------------ Start ohne Bildschirm

    @Test
    void starteOhneBildschirmLiefertCode2UndGenauDenFestenText() {
        Assumptions.assumeTrue(GraphicsEnvironment.isHeadless(), "nur ohne Bildschirm");
        ByteArrayOutputStream puffer = new ByteArrayOutputStream();

        int code = SkillShieldApp.starte(new PrintStream(puffer, true, StandardCharsets.UTF_8));

        assertEquals(2, code);
        assertEquals("SkillShield benötigt eine grafische Oberfläche." + System.lineSeparator(),
                puffer.toString(StandardCharsets.UTF_8));
    }

    @Test
    void starteInstalliertDenZentralenFehlerHandlerAuchOhneBildschirm() {
        Assumptions.assumeTrue(GraphicsEnvironment.isHeadless(), "nur ohne Bildschirm");

        SkillShieldApp.starte(new PrintStream(new ByteArrayOutputStream()));

        assertInstanceOf(Fehlerbehandlung.class, Thread.getDefaultUncaughtExceptionHandler());
        assertEquals("false", System.getProperty("flatlaf.useNativeLibrary"));
    }

    @Test
    void zentralerHandlerSchreibtNichtsAufDieKonsoleAuchNichtMitMarkerInDerAusnahme() throws Exception {
        PrintStream aus = System.out;
        PrintStream fehler = System.err;
        ByteArrayOutputStream ausPuffer = new ByteArrayOutputStream();
        ByteArrayOutputStream fehlerPuffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(ausPuffer, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(fehlerPuffer, true, StandardCharsets.UTF_8));
            SkillShieldApp.fehlerhandlerInstallieren(() -> null);
            Thread thread = new Thread(() -> {
                throw new IllegalStateException(MARKER);
            });
            thread.start();
            thread.join();
            imEreignisThread(() -> { });
        } finally {
            System.setOut(aus);
            System.setErr(fehler);
        }

        assertEquals("", ausPuffer.toString(StandardCharsets.UTF_8));
        assertEquals("", fehlerPuffer.toString(StandardCharsets.UTF_8));
    }

    @Test
    void handlerMeldetNurFestenTextMitKlassennameOhneMarker() {
        List<String> angezeigt = new ArrayList<>();
        Fehlerbehandlung handler = new Fehlerbehandlung(angezeigt::add);

        handler.uncaughtException(Thread.currentThread(), new IllegalStateException(MARKER));

        assertEquals(List.of(Texte.FEHLER + " (java.lang.IllegalStateException)"), angezeigt);
        assertFalse(angezeigt.get(0).contains(MARKER));
    }

    // ------------------------------------------------------------------ Oberflaeche einrichten

    @Test
    void oberflaecheEinrichtenSetztFlatLafUndDeutscheTexte() {
        System.setProperty(FLATLAF_EIGENSCHAFT, "false"); // wie im Start, vor dem Laden von FlatLaf
        SkillShieldApp.oberflaecheEinrichten();

        assertInstanceOf(FlatLightLaf.class, UIManager.getLookAndFeel());
        assertEquals("Ja", UIManager.getString("OptionPane.yesButtonText"));
        assertEquals("Nein", UIManager.getString("OptionPane.noButtonText"));
        assertEquals("Abbrechen", UIManager.getString("OptionPane.cancelButtonText"));
        assertEquals("OK", UIManager.getString("OptionPane.okButtonText"));
    }

    @Test
    void fenstertitelIstGenauSkillShield() {
        assertEquals("SkillShield", Texte.FENSTERTITEL);
    }

    // ------------------------------------------------------------------ Fenster scheitert

    @Test
    void scheitertDasOeffnenDesFenstersZeigtDerHandlerNurFestenTextUndDerProzessEndetMitCode1() {
        List<String> angezeigt = new ArrayList<>();
        Thread.setDefaultUncaughtExceptionHandler(new Fehlerbehandlung(angezeigt::add));
        List<Integer> codes = new ArrayList<>();

        SkillShieldApp.fensterGeschuetztOeffnen(() -> {
            throw new IllegalStateException(MARKER);
        }, codes::add);

        assertEquals(List.of(1), codes);
        assertEquals(List.of(Texte.FEHLER + " (java.lang.IllegalStateException)"), angezeigt);
        assertFalse(angezeigt.get(0).contains(MARKER));
    }

    @Test
    void scheitertDasOeffnenMitEinemErrorEndetDerProzessEbenfallMitCode1() {
        List<String> angezeigt = new ArrayList<>();
        Thread.setDefaultUncaughtExceptionHandler(new Fehlerbehandlung(angezeigt::add));
        List<Integer> codes = new ArrayList<>();

        SkillShieldApp.fensterGeschuetztOeffnen(() -> {
            throw new AssertionError(MARKER);
        }, codes::add);

        assertEquals(List.of(1), codes);
        assertEquals(1, angezeigt.size());
        assertFalse(angezeigt.get(0).contains(MARKER));
    }

    @Test
    void gelingtDasOeffnenDesFensterBleibtDerProzessUnberuehrt() {
        List<Integer> codes = new ArrayList<>();
        AtomicInteger schritte = new AtomicInteger();

        SkillShieldApp.fensterGeschuetztOeffnen(schritte::incrementAndGet, codes::add);

        assertEquals(1, schritte.get());
        assertEquals(List.of(), codes);
    }

    // ------------------------------------------------------------------ Verdrahtung

    @Test
    void bauenLiefertPanelMitAllenBindungenOhneFenster() throws Exception {
        AtomicInteger ende = new AtomicInteger();
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];

        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true),
                ende::incrementAndGet));

        HauptPanel panel = bausatz[0].panel();
        assertNotNull(bausatz[0].sitzung());
        assertEquals("hauptPanel", panel.getName());
        assertEquals(HauptPanel.MINDESTGROESSE, panel.getMinimumSize());
        assertEquals(0, ende.get());
        List<String> namen = alle(panel).stream().map(Component::getName).toList();
        assertTrue(namen.contains("beenden"));
        assertTrue(namen.contains("zuruecksetzen"));
        assertEquals("Bausatz", bausatz[0].toString());
    }

    // ------------------------------------------------------------------ Profil beim Start (profil-grundlage T-7)

    @Test
    void bauenMitFehlerhaftemProfilSperrtDenScanUndZeigtDenZustand() throws Exception {
        ProfilZustand fehlerhaft = ProfilZustand.fehlerhaft(
                List.of(new ProfilFehler(3, Fehlerart.UNBEKANNTER_SCHLUESSEL)), false);
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];

        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true),
                () -> { }, fehlerhaft));

        Sitzung sitzung = bausatz[0].sitzung();
        assertTrue(sitzung.profilFehlerhaft());
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.SCANNEN));
        assertTrue(sitzung.scanAnfordern("Mail " + MARKER).isEmpty(), "gesperrt: kein Scan-Auftrag");
        assertEquals(Texte.profilFehlerhaft(1, false), sitzung.profilanzeige().text());
        List<String> namen = alle(bausatz[0].panel()).stream().map(Component::getName).toList();
        assertTrue(namen.contains("profilfehler"), "Knopf Profilfehler ...");
    }

    @Test
    void bauenOhneProfilAngabeBleibtOhneProfilUndScanntWieBisher() throws Exception {
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];

        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true),
                () -> { }));

        Sitzung sitzung = bausatz[0].sitzung();
        assertFalse(sitzung.profilFehlerhaft());
        assertEquals(Texte.PROFIL_KEIN, sitzung.profilanzeige().text());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.SCANNEN));
        assertTrue(sitzung.scanAnfordern("Mail " + MARKER).isPresent());
        assertFalse(alle(bausatz[0].panel()).stream().map(Component::getName).toList().contains("profilfehler"));
    }

    @Test
    void bauenMitKeinProfilIstDasselbeWieOhneAngabe() throws Exception {
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];

        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true),
                () -> { }, ProfilZustand.keinProfil()));

        assertEquals(Texte.PROFIL_KEIN, bausatz[0].sitzung().profilanzeige().text());
        assertTrue(bausatz[0].sitzung().bedienzustand().istAktiv(Funktion.SCANNEN));
    }

    @Test
    void bauenOhneProfilzustandWirftMitFesterMeldung() {
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true), () -> { }, null));

        assertEquals("profil", e.getMessage());
    }

    // ------------------------------------------------------------------ Tresor (tresor-grundlage T-7)

    private static final int ITERATIONEN = TresorTestdaten.TEST_ITERATIONEN;

    /** Ein Tresor auf der Speicher-Ablage (nie auf einer Datei); die Verdrahtung am Benutzerort wird hier nie gerufen. */
    private static Tresor tresorImSpeicher(TresorTestdaten.SpeicherAblage ablage) {
        return Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, ITERATIONEN);
    }

    /** Dialoge, die den Startdialog des Tresors mitzaehlen und die Bedienung merken. */
    private static final class StartDialoge implements Dialoge {
        final List<Tresorbedienung> starts = new ArrayList<>();

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return true;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public void fehler(String text) {
        }

        @Override
        public void tresorStart(Tresorbedienung bedienung) {
            starts.add(bedienung);
            bedienung.ohneTresorFortfahren();
        }
    }

    @Test
    void bauenMitTresor_dieSitzungTeiltDenTresorUndDerStartdialogKommtUeberSieAnDieDialoge() throws Exception {
        TresorTestdaten.SpeicherAblage ablage = new TresorTestdaten.SpeicherAblage();
        Tresor tresor = tresorImSpeicher(ablage);
        StartDialoge dialoge = new StartDialoge();
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];

        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), dialoge, () -> { },
                ProfilZustand.keinProfil(), tresor));
        imEreignisThread(() -> bausatz[0].panel().tresorStart());

        assertSame(tresor, bausatz[0].sitzung().tresorbedienung().tresor());
        assertEquals(1, dialoge.starts.size(), "der Startdialog wird genau einmal gezeigt");
        assertSame(bausatz[0].sitzung().tresorbedienung(), dialoge.starts.get(0));
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, tresor.zustand());
        assertEquals(0, ablage.schreibungen(), "der Start schreibt nichts (AK-1, AK-7)");
    }

    @Test
    void beendenSperrtDenTresor_schluesselWeg_keinZugriffMehr_dieDateiBleibtUnveraendert() throws Exception {
        TresorTestdaten.SpeicherAblage ablage = new TresorTestdaten.SpeicherAblage();
        Tresor tresor = tresorImSpeicher(ablage);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("probe", TresorTestdaten.formatDaten()));
        byte[] stand = ablage.inhaltKopie().orElseThrow();
        int schreibungen = ablage.schreibungen();
        AtomicInteger ende = new AtomicInteger();
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];
        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true),
                ende::incrementAndGet, ProfilZustand.keinProfil(), tresor));
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand());

        bausatz[0].beenden().run();

        assertEquals(1, ende.get());
        assertEquals(TresorZustand.GESPERRT, tresor.zustand());
        assertEquals(TresorErgebnis.GESPERRT, tresor.eintragSchreiben("probe", new byte[] {1}));
        Lesung lesung = tresor.eintragLesen("probe");
        assertEquals(TresorErgebnis.GESPERRT, lesung.ergebnis());
        assertTrue(lesung.inhalt().isEmpty());
        assertEquals(schreibungen, ablage.schreibungen(), "Beenden schreibt nichts");
        assertTrue(Arrays.equals(stand, ablage.inhaltKopie().orElseThrow()), "die Datei blieb byte-gleich");
        Tresor neu = tresorImSpeicher(ablage);
        assertEquals(TresorZustand.GESPERRT, neu.zustand(), "ein neuer Start verlangt wieder das Passwort");
        assertEquals(TresorErgebnis.PASSWORT_FALSCH_ODER_VERAENDERT, neu.entsperren(TresorTestdaten.passwortB()));
        assertEquals(TresorErgebnis.OK, neu.entsperren(TresorTestdaten.passwortA()));
        neu.sperren();
    }

    @Test
    void beendenMitRueckfrageAbbrechenSperrtDenTresorNicht() throws Exception {
        TresorTestdaten.SpeicherAblage ablage = new TresorTestdaten.SpeicherAblage();
        Tresor tresor = tresorImSpeicher(ablage);
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()));
        Antwort nein = new Antwort(false);
        Clipboard zwischenablage = new Clipboard("test");
        AtomicInteger ende = new AtomicInteger();
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];
        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(zwischenablage, nein, ende::incrementAndGet,
                ProfilZustand.keinProfil(), tresor));
        Sitzung sitzung = bausatz[0].sitzung();
        ScanAuftrag auftrag = sitzung.scanAnfordern("Mail " + MARKER).orElseThrow();
        sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
        sitzung.alleAnwaehlen();

        bausatz[0].beenden().run();

        assertEquals(List.of(Rueckfrage.BEENDEN), nein.fragen);
        assertEquals(0, ende.get());
        assertEquals(TresorZustand.ENTSPERRT, tresor.zustand(), "abgebrochenes Beenden: nichts gesperrt");
        tresor.sperren();
    }

    @Test
    void aeltereUeberladungenBauenOhneTresor_keinZugriffAufEineDatei() throws Exception {
        SkillShieldApp.Bausatz[] drei = new SkillShieldApp.Bausatz[1];
        SkillShieldApp.Bausatz[] vier = new SkillShieldApp.Bausatz[1];

        imEreignisThread(() -> {
            drei[0] = SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true), () -> { });
            vier[0] = SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true), () -> { },
                    ProfilZustand.keinProfil());
        });

        for (SkillShieldApp.Bausatz bausatz : List.of(drei[0], vier[0])) {
            Tresor tresor = bausatz.sitzung().tresorbedienung().tresor();
            assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
            assertEquals(TresorErgebnis.NICHT_GESPEICHERT,
                    tresor.einrichten(TresorTestdaten.passwortA(), TresorTestdaten.passwortA()),
                    "ohne Datei und ohne Schreibmoeglichkeit: Speichern scheitert");
        }
    }

    @Test
    void bauenOhneTresorWirftMitFesterMeldung() {
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true), () -> { },
                        ProfilZustand.keinProfil(), null));

        assertEquals("tresor", e.getMessage());
    }

    @Test
    void derBenutzerortWirdImProduktAnGenauEinerStelleGeholt_inDerStartklasse() throws IOException {
        String wort = "amBenutzer" + "ort";
        int anzahl = 0;
        for (String modul : List.of("core", "io", "vault", "ui")) {
            Path wurzel = Path.of("..", "skillshield-" + modul, "src", "main", "java");
            try (Stream<Path> s = Files.walk(wurzel)) {
                for (Path datei : s.filter(p -> p.toString().endsWith(".java")).toList()) {
                    if (!datei.getFileName().toString().equals("TresorAblage.java")) {
                        anzahl += zaehleWort(Files.readString(datei, StandardCharsets.UTF_8), wort);
                    }
                }
            }
        }
        String start = Files.readString(
                Path.of("src", "main", "java", "de", "skillshield", "app", "SkillShieldApp.java"),
                StandardCharsets.UTF_8);

        assertEquals(0, anzahl, "ausserhalb der Ablage und der Startklasse wird der Benutzerort nie geholt");
        assertEquals(1, zaehleWort(start, wort), "die Startklasse holt ihn genau einmal");
    }

    private static int zaehleWort(String text, String wort) {
        int summe = 0;
        for (int i = text.indexOf(wort); i >= 0; i = text.indexOf(wort, i + 1)) {
            summe++;
        }
        return summe;
    }

    @Test
    void dieProfildateiWirdImStartAnGenauEinerStelleUeberDenCodeOrtGeladen() throws IOException {
        Path quelle = Path.of("src", "main", "java", "de", "skillshield", "app", "SkillShieldApp.java");
        String text = Files.readString(quelle, StandardCharsets.UTF_8);
        String aufruf = "ProfilDatei.ladenAmAnwendungsort(SkillShieldApp.class)";

        assertEquals(text.indexOf(aufruf), text.lastIndexOf(aufruf));
        assertTrue(text.contains(aufruf));
        assertFalse(text.contains("ProfilDatei.laden("), "kein Ordner aus dem Programm");
    }

    @Test
    void schaltflaecheBeendenRuftDenGemeinsamenAblaufUndBeendetDenProzess() throws Exception {
        AtomicInteger ende = new AtomicInteger();
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];
        imEreignisThread(() -> bausatz[0] = SkillShieldApp.bauen(new Clipboard("test"), new Antwort(true),
                ende::incrementAndGet));
        JButton knopf = alle(bausatz[0].panel()).stream().filter(c -> "beenden".equals(c.getName()))
                .map(JButton.class::cast).findFirst().orElseThrow();

        imEreignisThread(knopf::doClick);

        assertEquals(1, ende.get());
    }

    @Test
    void beendenAblaufMitRueckfrageAbbrechenBeendetNichtUndVerwirftNichts() throws Exception {
        Antwort nein = new Antwort(false);
        Clipboard ablage = new Clipboard("test");
        Sitzung sitzung = sitzungMitZuordnung(nein, ablage);
        List<String> ablauf = new ArrayList<>();

        Runnable beenden = SkillShieldApp.beendenAblauf(sitzung, () -> ablauf.add("felder"),
                () -> ablauf.add("ende"));
        beenden.run();

        assertEquals(List.of(Rueckfrage.BEENDEN), nein.fragen);
        assertEquals(List.of(), ablauf);
    }

    @Test
    void beendenAblaufMitJaVerwirftFelderDannBeendetUndLeertEigenenInhaltDerAblage() {
        Antwort ja = new Antwort(true);
        Clipboard ablage = new Clipboard("test");
        Sitzung sitzung = sitzungMitZuordnung(ja, ablage);
        sitzung.fuerKiKopieren();
        assertTrue(ablage.isDataFlavorAvailable(DataFlavor.stringFlavor));
        List<String> ablauf = new ArrayList<>();

        SkillShieldApp.beendenAblauf(sitzung, () -> ablauf.add("felder"), () -> ablauf.add("ende")).run();

        assertEquals(List.of("felder", "ende"), ablauf);
        assertFalse(ablage.isDataFlavorAvailable(DataFlavor.stringFlavor));
        assertEquals("", sitzung.textFuerKi());
    }

    @Test
    void beendenAblaufOhneZuordnungBeendetOhneRueckfrage() {
        Antwort ja = new Antwort(true);
        Sitzung sitzung = Sitzung.standard(new AwtZwischenablage(new Clipboard("t")), ja);
        AtomicInteger ende = new AtomicInteger();

        SkillShieldApp.beendenAblauf(sitzung, () -> { }, ende::incrementAndGet).run();

        assertEquals(1, ende.get());
        assertEquals(List.of(), ja.fragen);
    }

    @Test
    void beendenAblaufWirftDieAusnahmeWeiterUndBeendetDannNicht() {
        Dialoge kaputt = new Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                throw new IllegalStateException(MARKER);
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return false;
            }

            @Override
            public void fehler(String text) {
            }
        };
        Sitzung sitzung = sitzungMitZuordnung(kaputt, new Clipboard("test"));
        AtomicInteger ende = new AtomicInteger();

        Runnable beenden = SkillShieldApp.beendenAblauf(sitzung, () -> { }, ende::incrementAndGet);

        assertThrows(IllegalStateException.class, beenden::run);
        assertEquals(0, ende.get());
    }

    // ------------------------------------------------------------------ Quelltext-Einstieg

    @Test
    void dieSystemzwischenablageWirdImGanzenProduktivcodeAnGenauEinerStelleGeholt() throws IOException {
        int anzahl = 0;
        for (String modul : List.of("core", "io", "vault", "ui")) {
            anzahl += zaehle(Path.of("..", "skillshield-" + modul, "src", "main", "java"));
        }
        anzahl += zaehle(Path.of("src", "main", "java"));

        assertEquals(1, anzahl);
        assertTrue(Files.readString(Path.of("src", "main", "java", "de", "skillshield", "app", "SkillShieldApp.java"))
                .contains("getSystemClipboard"));
    }

    private static int zaehle(Path wurzel) throws IOException {
        if (!Files.isDirectory(wurzel)) {
            return 0;
        }
        List<Path> dateien;
        try (Stream<Path> s = Files.walk(wurzel)) {
            dateien = s.filter(p -> p.toString().endsWith(".java")).toList();
        }
        int summe = 0;
        for (Path datei : dateien) {
            String text = Files.readString(datei, StandardCharsets.UTF_8);
            for (int i = text.indexOf("getSystemClipboard"); i >= 0; i = text.indexOf("getSystemClipboard", i + 1)) {
                summe++;
            }
        }
        return summe;
    }
}
