package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatLightLaf;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.AwtZwischenablage;
import de.skillshield.ui.swing.HauptPanel;
import de.skillshield.vault.Tresor;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.datatransfer.Clipboard;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Jeder Zustand der Statusleiste ist bei der Mindestgroesse des Fensters vollstaendig sichtbar, und der Hinweis in
 * Bereich 3 ebenso (einsatzreife T-6, AK-34 und AK-44 bei 100 Prozent, ohne Fenster). Das echte {@code HauptPanel}
 * (FlatLaf, Produktverdrahtung) wird ohne Fenster in 900 mal 640 Pixel (und in 884 mal 592, die Flaeche eines Fensters
 * der Mindestgroesse ohne Rahmen von Windows) gelegt; die Texte kommen aus den {@code Texte}-Funktionen. Gemessen wird
 * in {@link Statuszeilenpruefung}. Bei 125 und 150 Prozent misst derselbe Code im Bildschirmlauf
 * ({@code ERSATZ_SKALIERT}).
 *
 * <p>Der Profilstatus ist ein umbrechender Text in eigener Zeile (Entscheidung der Hauptsitzung zu T-6): Ein Name aus
 * 60 breiten Zeichen passt auch allein in einer Zeile nicht neben die Zuordnungsanzeige (Messung T-1). Er wird nie
 * gekuerzt. Alle Namen und Texte sind erfunden.
 */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class StatuszeileBreiteTest {

    private static final Dimension[] GROESSEN = {HauptPanel.MINDESTGROESSE, new Dimension(884, 592)};

    private static final Dialoge DIALOGE = new Dialoge() {
        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return false;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public void fehler(String text) {
        }
    };

    @BeforeAll
    static void lafEinrichten() throws Exception {
        System.setProperty("flatlaf.useNativeLibrary", "false");
        EventQueue.invokeAndWait(FlatLightLaf::setup);
    }

    /** Fuehrt die Pruefung auf dem Ereignis-Thread aus (die Bauteile sind Swing-Bauteile). */
    private static void edt(Runnable lauf) throws Exception {
        try {
            EventQueue.invokeAndWait(lauf);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) {
                throw r;
            }
            if (e.getCause() instanceof Error fehler) {
                throw fehler;
            }
            throw e;
        }
    }

    private static HauptPanel panel() {
        Clipboard ablage = new Clipboard("statuszeile");
        AwtZwischenablage zwischenablage = new AwtZwischenablage(ablage);
        Sitzung sitzung = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), Tresor.ohneDatei(), zwischenablage,
                DIALOGE);
        return new HauptPanel(sitzung, zwischenablage, DIALOGE, () -> { });
    }

    private static void layout(Component komponente) {
        if (komponente instanceof Container container) {
            container.doLayout();
            for (Component kind : container.getComponents()) {
                layout(kind);
            }
        }
    }

    private static Runnable anordnen(HauptPanel panel, Dimension groesse) {
        return () -> {
            panel.setSize(groesse);
            layout(panel);
        };
    }

    // ------------------------------------------------------------------ AK-34

    @Test
    void jederZustandDerStatusleisteIstBeiMindestbreiteVollstaendigSichtbar() throws Exception {
        edt(() -> {
            for (Dimension groesse : GROESSEN) {
                HauptPanel panel = panel();
                Runnable anordnen = anordnen(panel, groesse);
                anordnen.run();
                Statuszeilenpruefung.Messwerte messwerte = new Statuszeilenpruefung.Messwerte();
                List<String> maengel = Statuszeilenpruefung.pruefe(panel, anordnen, messwerte);
                System.out.println("MESSUNG T6 groesse=" + groesse.width + "x" + groesse.height
                        + " zustaende=" + (Statuszeilenpruefung.profilZustaende('W').size()
                        * Statuszeilenpruefung.tresorZustaende().size()
                        + Statuszeilenpruefung.begriffeZustaende().size()) + " maengel=" + maengel.size()
                        + " " + messwerte);
                assertEquals(List.of(), maengel, "Maengel bei " + groesse.width + " x " + groesse.height);
            }
        });
    }

    /**
     * Messung des Ausgangszustands (Kein Profil, Kein Tresor): Bereichshoehe, Hoehe der Statusleiste und der
     * Profilzeile. Ohne die eigene Profilzeile (vor T-6 lag das Profil in der Zeile des Tresors) waeren die Bereiche
     * um die Hoehe der Profilzeile groesser; die Zahlen stehen in der Ausgabe und im Bericht.
     */
    @Test
    void ausgangszustand_dieEigeneProfilzeileKostetDieBereicheNurEineZeileHoehe() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            anordnen(panel, HauptPanel.MINDESTGROESSE).run();
            int bereich = Bedienung.suche(panel, "bereich1", Component.class).getHeight();
            int leiste = Bedienung.suche(panel, "statusleiste", Component.class).getHeight();
            int profilzeile = Bedienung.suche(panel, "statusProfil", Component.class).getHeight();
            System.out.println("MESSUNG T6 ausgangszustand bereichHoehe=" + bereich + " leistenHoehe=" + leiste
                    + " profilzeileHoehe=" + profilzeile);
            assertTrue(bereich >= 200, "Bereiche im Ausgangszustand nutzbar");
            assertTrue(profilzeile > 0 && profilzeile < 30, "eine Zeile hoch, wenn der Name kurz ist");
        });
    }

    @Test
    void dieZustaendeSindDieAusPlanKapitel17_dieLaengstenNamenHaben60Zeichen() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            int breitestes = Statuszeilenpruefung.breitestesNamenszeichen(
                    Bedienung.suche(panel, "statusTresor", JLabel.class));
            List<Statuszeilenpruefung.Zustand> profile = Statuszeilenpruefung.profilZustaende(breitestes);
            assertEquals(List.of("kein", "ohneFortgefahren", "geladenKurz", "geladenW60", "geladenBreit60",
                    "fehlerhaft"), profile.stream().map(Statuszeilenpruefung.Zustand::bezeichnung).toList());
            assertEquals(5, Statuszeilenpruefung.tresorZustaende().size());
            assertEquals(6, Statuszeilenpruefung.begriffeZustaende().size());
            String breitName = Character.toString(breitestes).repeat(60);
            assertTrue(profile.get(4).text().contains(breitName), "60 breite Zeichen im laengsten Profilnamen");
            // Der Name ist ein gueltiger Profilname fuer den Leser des Programms (sonst gaebe es ihn nicht).
            String profil = "profil-version = 1\nprofil-name = " + breitName + "\n\n[PROGRAMM]\nanzeige = Programm\n"
                    + "stufe = sicher\nwort = Beispielwort\n";
            ProfilZustand zustand = ProfilLeser.lesen(profil.getBytes(StandardCharsets.UTF_8),
                    "ab".repeat(32));
            assertEquals(ProfilZustand.Art.GELADEN, zustand.art());
            assertEquals(breitName, zustand.name());
        });
    }

    /** Gegenprobe: In einem zu schmalen Fenster findet die Pruefung Maengel, sie besteht nicht immer. */
    @Test
    void gegenprobe_inEinemSchmalenFensterFindetDiePruefungMaengel() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            Runnable anordnen = anordnen(panel, new Dimension(560, 640));
            anordnen.run();
            List<String> maengel = Statuszeilenpruefung.pruefe(panel, anordnen);
            assertFalse(maengel.isEmpty(), "bei 560 Pixeln passt nicht jeder Zustand");
        });
    }

    /**
     * Gegenprobe zur Entscheidung der Hauptsitzung: Mit dem alten Etikett (eine Zeile, nicht umbrechend) in derselben
     * Lage findet die Pruefung den Namen mit 60 breiten Zeichen (die Messung von T-1: Zeile 1 ueberlappt die
     * Zuordnungsanzeige).
     */
    @Test
    void gegenprobe_einEinzeiligesEtikettFuerDenProfilstatusWirdNichtVollstaendigAngezeigt() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            Container links = Bedienung.suche(panel, "statusLinks", Container.class);
            Component hinweis = Bedienung.suche(panel, "statusProfil", Component.class);
            GridBagConstraints lage = ((GridBagLayout) links.getLayout()).getConstraints(hinweis);
            links.remove(hinweis);
            JLabel alt = new JLabel(Texte.PROFIL_KEIN);
            alt.setName("statusProfil");
            links.add(alt, lage, 0);
            Runnable anordnen = anordnen(panel, HauptPanel.MINDESTGROESSE);
            anordnen.run();
            List<String> maengel = Statuszeilenpruefung.pruefe(panel, anordnen);
            assertTrue(maengel.stream().anyMatch(m -> m.contains("profil=geladenW60")), "Maengel: " + maengel.size());
            assertTrue(maengel.stream().noneMatch(m -> m.contains("profil=kein tresor=kein:")),
                    "kurze Zustaende passen auch im alten Etikett");
        });
    }

    // ------------------------------------------------------------------ der Profilstatus als umbrechender Text

    @Test
    void derProfilstatusIstEinNichtFokussierbarerUmbrechenderTextMitDenAltenEigenschaften() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            Container links = Bedienung.suche(panel, "statusLinks", Container.class);
            Component profil = Bedienung.suche(panel, "statusProfil", Component.class);
            assertTrue(profil instanceof JTextComponent, "umbrechender Text");
            JTextComponent text = (JTextComponent) profil;
            assertFalse(text.isFocusable(), "kein Tab-Halt");
            assertFalse(text.isEditable());
            assertEquals(Texte.PROFIL_KEIN, text.getText());
            assertEquals(Texte.NAME_PROFILSTATUS, text.getAccessibleContext().getAccessibleName());
            assertNull(text.getToolTipText(), "ohne Profil keine Kurzinfo");
            assertEquals(Boolean.TRUE, text.getClientProperty("html.disable"));
            assertEquals(List.of("statusProfil", "statusTresor", "tresor", "statusBegriffe", "begriffe"),
                    Arrays.stream(links.getComponents()).map(Component::getName).toList(),
                    "Reihenfolge der Kinder von statusLinks");
            assertEquals(List.of("statusLinks", "statusMeldung", "statusZuordnung"),
                    Arrays.stream(Bedienung.suche(panel, "statusleiste", Container.class).getComponents())
                            .map(Component::getName).toList());
            assertFalse(Ersatzmessung.tabFolge(panel).contains(profil), "nicht in der Tab-Folge");
        });
    }

    @Test
    void einLangerProfilnameBrichtUmUndWirdNieGekuerzt_dieStatusleisteWaechstNurInDerHoehe() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            Runnable anordnen = anordnen(panel, HauptPanel.MINDESTGROESSE);
            anordnen.run();
            JTextComponent profil = Bedienung.suche(panel, "statusProfil", JTextComponent.class);
            Component leiste = Bedienung.suche(panel, "statusleiste", Component.class);
            int hoeheKurz = leiste.getHeight();
            int zeileKurz = profil.getHeight();

            profil.setText(Texte.profilGeladen("W".repeat(60), ProfilLeser.MAX_EINTRAEGE,
                    Statuszeilenpruefung.PRUEFSUMME_12));
            profil.invalidate();
            anordnen.run();

            assertEquals(Texte.profilGeladen("W".repeat(60), ProfilLeser.MAX_EINTRAEGE,
                    Statuszeilenpruefung.PRUEFSUMME_12), profil.getText(), "voller Text");
            assertTrue(profil.getHeight() > zeileKurz, "umbrochen: mehr als eine Zeile");
            assertTrue(leiste.getHeight() > hoeheKurz, "die Statusleiste waechst in der Hoehe");
            assertEquals(List.of(), Statuszeilenpruefung.hinweisPruefen("profil", profil, profil.getText()));
        });
    }

    // ------------------------------------------------------------------ AK-44: Hinweis in Bereich 3

    private static JTextComponent hinweis(HauptPanel panel) {
        JTextComponent hinweis = Bedienung.suche(panel, "hinweisVorKopieren", JTextComponent.class);
        assertNotNull(hinweis, "Hinweis in Bereich 3");
        return hinweis;
    }

    @Test
    void derHinweisInBereich3StehtDauerhaftAuchSolangeDerBereichLeerIstUndPasstBeiMindestbreite() throws Exception {
        edt(() -> {
            for (Dimension groesse : GROESSEN) {
                HauptPanel panel = panel();
                Runnable anordnen = anordnen(panel, groesse);
                anordnen.run();
                JTextComponent hinweis = hinweis(panel);
                assertTrue(hinweis.getText().contains("Namen") && hinweis.getText().contains("Telefon"),
                        "Der Satz mit Namen und Telefon steht im Hinweis");
                assertEquals(Texte.HINWEIS_VOR_KOPIEREN, hinweis.getText());
                assertTrue(hinweis.isVisible() && hinweis.getHeight() > 0 && hinweis.getWidth() > 0,
                        "sichtbar, auch ohne Text in Bereich 3");
                assertEquals(List.of(), Statuszeilenpruefung.hinweisPruefen("hinweis", hinweis,
                        Texte.HINWEIS_VOR_KOPIEREN), "vollstaendig bei " + groesse.width + " Pixeln");
            }
        });
    }

    /**
     * bedienung-aufraeumen T-1 (AK-8, Teil 100 Prozent ohne Fenster): Die neuen Hinweise der Bereiche 2 und 4 und jeder
     * der drei Dateihinweise im Bereich 1 sind bei 900 mal 640 und bei 884 mal 592 Pixeln vollstaendig. Der
     * Dateihinweis wird hier ueber das Textfeld gesetzt (wie die Ansicht es bei geladener Datei tut); das echte Laden
     * pruefen die Tests im Modul ui.
     */
    @Test
    void dieNeuenHinweiseDerBereiche1Bis4SindBeiMindestbreiteVollstaendig() throws Exception {
        edt(() -> {
            for (Dimension groesse : GROESSEN) {
                HauptPanel panel = panel();
                Runnable anordnen = anordnen(panel, groesse);
                anordnen.run();
                String fall = " bei " + groesse.width + " Pixeln";
                JTextComponent erkennung = Bedienung.suche(panel, "hinweisErkennung", JTextComponent.class);
                assertEquals(List.of(), Statuszeilenpruefung.hinweisPruefen("erkennung", erkennung,
                        Texte.HINWEIS_ERKENNUNG), "Bereich 2" + fall);
                JTextComponent zuordnung = Bedienung.suche(panel, "hinweisZuordnung", JTextComponent.class);
                assertEquals(List.of(), Statuszeilenpruefung.hinweisPruefen("zuordnung", zuordnung,
                        Texte.HINWEIS_ZUORDNUNG), "Bereich 4" + fall);

                JTextComponent datei = Bedienung.suche(panel, "hinweisDateien", JTextComponent.class);
                assertNotNull(datei, "Hinweis zur Datei in Bereich 1");
                assertFalse(datei.isVisible(), "ohne Datei unsichtbar" + fall);
                for (String text : List.of(Texte.HINWEIS_DATEI_TEXT, Texte.HINWEIS_DATEI_PDF,
                        Texte.HINWEIS_DATEI_BILD)) {
                    datei.setText(text);
                    datei.setVisible(true);
                    anordnen.run();
                    assertEquals(List.of(), Statuszeilenpruefung.hinweisPruefen("datei", datei, text),
                            "Dateihinweis" + fall);
                }
            }
        });
    }

    /**
     * Gegenprobe zur Messung umbrechender Texte: Reicht die zugeteilte Flaeche nicht (zu hoch bzw. zu schmal gelegt),
     * meldet die Messung abgeschnittene Zeichen und eine zu grosse bevorzugte Hoehe; reicht sie, meldet sie nichts.
     */
    @Test
    void gegenprobe_einZuKleinGelegterHinweisWirdAlsAbgeschnittenGemeldet_einPassenderNicht() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            Runnable anordnen = anordnen(panel, HauptPanel.MINDESTGROESSE);
            anordnen.run();
            JTextComponent hinweis = hinweis(panel);
            assertEquals(List.of(), Statuszeilenpruefung.hinweisPruefen("hinweis", hinweis,
                    Texte.HINWEIS_VOR_KOPIEREN), "die zugeteilte Flaeche reicht");

            hinweis.setSize(100, 14);
            List<String> zuKlein = Statuszeilenpruefung.hinweisPruefen("hinweis", hinweis,
                    Texte.HINWEIS_VOR_KOPIEREN);
            assertTrue(zuKlein.stream().anyMatch(m -> m.contains("abgeschnittene Zeichen")), zuKlein.toString());
            assertTrue(zuKlein.stream().anyMatch(m -> m.contains("bevorzugte Hoehe")), zuKlein.toString());

            anordnen.run();
            assertEquals(List.of(), Statuszeilenpruefung.hinweisPruefen("hinweis", hinweis,
                    Texte.HINWEIS_VOR_KOPIEREN), "nach dem Neuanordnen reicht die Flaeche wieder");

            List<String> andererText = Statuszeilenpruefung.hinweisPruefen("hinweis", hinweis, "anderer Text");
            assertTrue(andererText.stream().anyMatch(m -> m.contains("nicht den erwarteten Text")));
        });
    }

    @Test
    void gegenprobe_einZuKleinGelegterProfilstatusWirdAlsAbgeschnittenGemeldet() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            anordnen(panel, HauptPanel.MINDESTGROESSE).run();
            JTextComponent profil = Bedienung.suche(panel, "statusProfil", JTextComponent.class);
            List<String> maengel = new ArrayList<>();
            Statuszeilenpruefung.textfeld(maengel, "fall", "profil", profil, profil.getText());
            assertEquals(List.of(), maengel, "passend gelegt");

            profil.setSize(30, 8);
            Statuszeilenpruefung.textfeld(maengel, "fall", "profil", profil, profil.getText());
            assertTrue(maengel.stream().anyMatch(m -> m.contains("abgeschnittene Zeichen")), maengel.toString());
        });
    }

    @Test
    void derHinweisInBereich3BleibtNachDemScanSichtbarUndVollstaendig() throws Exception {
        edt(() -> {
            Clipboard ablage = new Clipboard("hinweis");
            AwtZwischenablage zwischenablage = new AwtZwischenablage(ablage);
            Sitzung sitzung = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), Tresor.ohneDatei(),
                    zwischenablage, DIALOGE);
            HauptPanel panel = new HauptPanel(sitzung, zwischenablage, DIALOGE, () -> { });
            Runnable anordnen = anordnen(panel, HauptPanel.MINDESTGROESSE);
            anordnen.run();
            ScanAuftrag auftrag = sitzung.scanAnfordern(ReferenzTicketStand.ticket()).orElseThrow();
            sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
            anordnen.run();

            JTextComponent hinweis = hinweis(panel);
            assertFalse(sitzung.textFuerKi().isEmpty(), "Bereich 3 hat jetzt Text");
            assertTrue(hinweis.isVisible() && hinweis.getHeight() > 0);
            assertEquals(List.of(), Statuszeilenpruefung.hinweisPruefen("hinweis", hinweis,
                    Texte.HINWEIS_VOR_KOPIEREN));
        });
    }

    @Test
    void derHinweisHatEinenZugaenglichenNamen_keinenTabHalt_unddieAltKuerzelBleibenGleich() throws Exception {
        edt(() -> {
            HauptPanel panel = panel();
            Runnable anordnen = anordnen(panel, HauptPanel.MINDESTGROESSE);
            anordnen.run();
            JTextComponent hinweis = hinweis(panel);
            assertEquals(Texte.NAME_HINWEIS_VOR_KOPIEREN, hinweis.getAccessibleContext().getAccessibleName());
            assertFalse(hinweis.isFocusable(), "kein Tab-Halt");
            assertFalse(hinweis.isEditable());
            assertFalse(Ersatzmessung.tabFolge(panel).contains(hinweis));

            // Alt-Kuerzel der Schaltflaechen: genau die elf der Oberflaeche (AK-44: unveraendert)
            Map<String, Integer> kuerzel = new TreeMap<>();
            for (AbstractButton knopf : Ersatzmessung.kuerzelKnoepfe(panel)) {
                kuerzel.put(knopf.getName(), knopf.getMnemonic());
            }
            assertEquals(new TreeMap<>(Map.ofEntries(Map.entry("scannen", (int) 'S'),
                    Map.entry("alleAnwaehlen", (int) 'A'), Map.entry("markieren", (int) 'M'),
                    Map.entry("begriffMerken", (int) 'B'), Map.entry("fuerKiKopieren", (int) 'K'),
                    Map.entry("zurueckuebersetzen", (int) 'R'), Map.entry("ergebnisKopieren", (int) 'T'),
                    Map.entry("zuruecksetzen", (int) 'Z'), Map.entry("beenden", (int) 'E'),
                    Map.entry("tresor", (int) 'O'), Map.entry("begriffe", (int) 'G'),
                    // Erweitert durch datei-import-stufe1 T-3: drei neue Dateiknoepfe mit Alt+D, Alt+H, Alt+U
                    Map.entry("dateiOeffnen", (int) 'D'), Map.entry("dateiSpeichern", (int) 'H'),
                    Map.entry("dateiZurueckuebersetzen", (int) 'U'))), kuerzel);
            assertEquals(List.of(), Ersatzmessung.kuerzelStruktur(panel));
            List<String> namen = new ArrayList<>();
            Ersatzmessung.tabFolge(panel).forEach(c -> namen.add(c.getName()));
            assertFalse(namen.contains("hinweisVorKopieren") || namen.contains("statusProfil"), namen.toString());
        });
    }
}
