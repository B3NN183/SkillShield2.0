package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatLightLaf;
import de.skillshield.app.paket.Bedienung.ProbeFehler;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.swing.AwtZwischenablage;
import de.skillshield.ui.swing.HauptPanel;
import de.skillshield.vault.Tresor;
import java.awt.EventQueue;
import java.awt.datatransfer.Clipboard;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javax.swing.JButton;
import javax.swing.JTextArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Probelauf der Bedienung und der Schritte der Szenarien ohne Fenster (einsatzreife T-5): Ein echtes
 * {@code HauptPanel} (ohne {@code JFrame}) mit einer lokalen Zwischenablage und einer Attrappe der Dialoge, die jede
 * Rueckfrage mit "Ja" beantwortet. Damit laufen im normalen Build die Teile der Hauptprobe, die kein Fenster
 * brauchen: Komponenten ueber ihre Namen finden, Einfuegen, Scannen, die Fundliste mit der eingefrorenen vergleichen,
 * die Tabelle bedienen, Kopieren, Rueckuebersetzen, von Hand markieren. Die Zwischenablage des Rechners wird nicht
 * angefasst, es oeffnet sich kein Fenster. Die Dialoge (Tresor, Begriffe, Rueckfragen am Bildschirm) und der Fokus
 * des Fensters sind nur im Bildschirmlauf pruefbar ({@code HauptprobeIT}).
 */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class BedienungTest {

    @TempDir
    Path wurzel;

    private final List<String> fehlertexte = new ArrayList<>();
    private Clipboard zwischenablage;
    private HauptPanel panel;
    private Bedienung bedienung;

    @BeforeAll
    static void lookAndFeel() throws Exception {
        System.setProperty("flatlaf.useNativeLibrary", "false");
        EventQueue.invokeAndWait(FlatLightLaf::setup);
    }

    @BeforeEach
    void aufbauen() throws Exception {
        zwischenablage = new Clipboard("probe");
        Dialoge ja = new Dialoge() {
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
                fehlertexte.add(text);
            }
        };
        EventQueue.invokeAndWait(() -> {
            AwtZwischenablage adapter = new AwtZwischenablage(zwischenablage);
            Sitzung sitzung = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), Tresor.ohneDatei(), adapter, ja);
            panel = new HauptPanel(sitzung, adapter, ja, () -> { });
        });
        // Ein Feld ohne Fenster nimmt keine Tastenereignisse an (der Fokusverwalter verwirft sie): kurze Frist, dann
        // gilt der Ersatzweg, die Aktion des Feldes. Im Bildschirmlauf wirkt das Ereignis selbst (Frist 3 s).
        bedienung = new Bedienung(zwischenablage, () -> List.of(panel), Duration.ofMillis(150), true);
    }

    private Szenarien szenarien(Szenario s) throws Exception {
        Auftrag auftrag = new Auftrag(s, "heim", "echt", wurzel.resolve("ergebnis.txt").toString(), null);
        Szenarien szenarien = new Szenarien(auftrag, bedienung, false);
        szenarien.komponenten(panel);
        return szenarien;
    }

    private List<String> zeilen() throws Exception {
        return Protokoll.lesen(wurzel.resolve("ergebnis.txt"));
    }

    // ------------------------------------------------------------------ Finden und Warten

    @Test
    void finde_unbekannterName_scheitertMitSchrittnameUndKomponentenname() {
        ProbeFehler fehler = assertThrows(ProbeFehler.class,
                () -> bedienung.finde("mein-schritt", "gibtEsNicht", JButton.class, Duration.ofMillis(200)));
        assertEquals("mein-schritt", fehler.schritt());
        assertEquals("Komponente nicht gefunden: gibtEsNicht", fehler.grund());
    }

    @Test
    void finde_nachName_undTyp_liefertDieRichtigeKomponente() {
        JButton scannen = bedienung.finde("s", "scannen", JButton.class, Duration.ofSeconds(5));
        assertEquals("scannen", scannen.getName());
        // gleicher Name, falscher Typ: nicht gefunden
        assertThrows(ProbeFehler.class, () -> bedienung.finde("s", "scannen", JTextArea.class, Duration.ofMillis(100)));
    }

    @Test
    void warteBis_ohneErfolg_scheitertNachDerFristMitDemFestenGrund() {
        ProbeFehler fehler = assertThrows(ProbeFehler.class,
                () -> bedienung.warteBis("warten", "Bedingung gilt nie", () -> false, Duration.ofMillis(200)));
        assertEquals("warten: Bedingung gilt nie", fehler.getMessage());
    }

    @Test
    void edt_ausnahmeImLieferanten_wirdZumProbeFehlerOhneMeldungDerAusnahme() {
        Supplier<String> werfer = () -> {
            throw new IllegalStateException("geheimer-wert");
        };
        ProbeFehler fehler = assertThrows(ProbeFehler.class, () -> bedienung.edt("lesen", werfer));
        assertEquals("lesen: Ausnahme IllegalStateException", fehler.getMessage());
    }

    @Test
    void komponenten_allesWasDieSzenarienBrauchen_istImPanelGefunden() throws Exception {
        szenarien(Szenario.HAUPTWEG);
    }

    // ------------------------------------------------------------------ der Weg ohne Dialoge

    @Test
    void einfuegen_legtDenTextInDasFeld_unddieZwischenablageBleibtLokal() {
        JTextArea eingabe = bedienung.finde("s", "eingabe", JTextArea.class, Duration.ofSeconds(5));
        bedienung.einfuegen("einfuegen", eingabe, "ein kurzer Text");
        assertEquals("ein kurzer Text", eingabe.getText());
        assertEquals("ein kurzer Text", bedienung.zwischenablageText("lesen").orElse(""));
    }

    @Test
    void ticket_einfuegen_scannen_fundlisteGleichOhneProfil_tabelle_kopieren_rueckuebersetzen() throws Exception {
        Szenarien s = szenarien(Szenario.HAUPTWEG);
        s.ticketEinfuegen("einfuegen-zeichengleich");
        s.scanne("scan-fundliste", false);
        s.vergleicheFundliste("scan-fundliste", ReferenzTicketStand.OHNE_PROFIL);

        s.tabelleBedienen();
        s.kopierenUndRueckuebersetzen();

        assertEquals(List.of("ok abwaehlen-anwaehlen", "ok alle-anwaehlen", "ok sicherheit-als-wort",
                "ok kopieren-nur-text", "ok rueckuebersetzung-zeichengleich", "ok unbekannter-platzhalter"),
                zeilen());
        assertEquals(List.of(), fehlertexte, "kein Fehlerdialog");
    }

    @Test
    void falscheFundliste_scheitertMitZahlUndStelle_nieMitWert() throws Exception {
        Szenarien s = szenarien(Szenario.HAUPTWEG);
        s.ticketEinfuegen("einfuegen-zeichengleich");
        s.scanne("scan-fundliste", false);
        List<String> falsch = new ArrayList<>(ReferenzTicketStand.OHNE_PROFIL);
        falsch.remove(3);
        ProbeFehler fehler = assertThrows(ProbeFehler.class, () -> s.vergleicheFundliste("scan-fundliste", falsch));
        assertEquals("scan-fundliste", fehler.schritt());
        // Umgestellt durch telefonnummern-erkennung T-4 (Freigabe des Nutzers, ReferenzTicketStand): alte Erwartung
        // "Zahl 9 statt 8" (neun Funde im Ticket); neu zehn Funde, also "Zahl 10 statt 9"; die Stelle bleibt 3.
        // Umgestellt durch personennamen-erkennung T-4 (Regel 3, Freigabepunkt 2): alte Erwartung "Zahl 10 statt 9"
        // (zehn Funde im Ticket); neu elf Funde (dazu NAME[62,75)), also "Zahl 11 statt 10"; die Stelle bleibt 3.
        assertEquals("Fundliste weicht ab, Zahl 11 statt 10, erste Abweichung bei 3", fehler.grund());
    }

    @Test
    void handarbeit_ohneProfil_nurArvisProBleibtStehen_unddasZweiteVorkommenIstErsetzt() throws Exception {
        Szenarien s = szenarien(Szenario.HAUPTWEG);
        s.ticketEinfuegen("einfuegen-zeichengleich");
        s.scanne("scan-fundliste", false);

        s.handarbeit("handarbeit", ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL);

        assertEquals(ReferenzTicketStand.GEMERKT.size(), s.pflichtwerteImKiText(),
                "ohne Tresor kann ArvisPro nicht gemerkt werden und bleibt als Einziges stehen");
        s.zweitesVorkommen();
        assertTrue(zeilen().contains("ok zweites-vorkommen"));
        assertEquals(List.of(), fehlertexte, "kein Fehlerdialog");
    }

    /** Gegenprobe zum Ersatzweg: Ohne ihn (so im Programm) scheitert der Schritt, wenn Strg+V nicht wirkt. */
    @Test
    void einfuegen_ohneErsatzweg_scheitertWennDieTasteNichtWirkt() {
        Bedienung streng = new Bedienung(zwischenablage, () -> List.of(panel), Duration.ofMillis(150), false);
        JTextArea eingabe = streng.finde("s", "eingabe", JTextArea.class, Duration.ofSeconds(5));
        ProbeFehler fehler = assertThrows(ProbeFehler.class, () -> streng.einfuegen("einfuegen", eingabe, "Text"));
        assertEquals("einfuegen: Strg+V wirkt nicht", fehler.getMessage());
        assertEquals("", eingabe.getText(), "nichts wurde eingefuegt");
        assertTrue(streng.ersatzwegErlaubt() == false && bedienung.ersatzwegErlaubt());
    }

    @Test
    void fachbegriffeBleiben_nachDerHandarbeit_ok_unddasMarkierenEinesFachbegriffsScheitert() throws Exception {
        Szenarien s = szenarien(Szenario.HAUPTWEG);
        s.ticketEinfuegen("einfuegen-zeichengleich");
        s.scanne("scan-fundliste", false);
        s.handarbeit("handarbeit", ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL);
        s.fachbegriffeBleiben("fachbegriffe-bleiben");
        assertTrue(zeilen().contains("ok fachbegriffe-bleiben"));

        // Gegenfall: Wer einen Fachbegriff von Hand markiert, ersetzt ihn; die Pruefung schlaegt an.
        s.handarbeit("handarbeit", List.of(ReferenzTicketStand.FACHBEGRIFFE.get(1)));
        ProbeFehler fehler = assertThrows(ProbeFehler.class, () -> s.fachbegriffeBleiben("fachbegriffe-bleiben"));
        assertEquals("fachbegriffe-bleiben", fehler.schritt());
        assertTrue(fehler.grund().startsWith("Fachbegriffe fehlen im Text fuer die KI: "), fehler.grund());
    }

    @Test
    void keinPflichtwertImKiText_ohneHandarbeitScheitert_mitAllerHandarbeitOk() throws Exception {
        Szenarien s = szenarien(Szenario.HAUPTWEG);
        s.ticketEinfuegen("einfuegen-zeichengleich");
        s.scanne("scan-fundliste", false);
        ProbeFehler fehler = assertThrows(ProbeFehler.class,
                () -> s.keinPflichtwertImKiText("kein-pflichtwert-im-ki-text"));
        assertTrue(fehler.grund().startsWith("Pflichtwerte im Text fuer die KI: "), fehler.grund());
        assertEquals(List.of(), zeilen(), "kein ok bei Fehlschlag");

        // ArvisPro kann ohne Tresor nicht gemerkt werden; hier wird es wie die uebrigen Werte von Hand markiert.
        List<String> alle = new ArrayList<>(ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL);
        alle.addAll(ReferenzTicketStand.GEMERKT);
        s.handarbeit("handarbeit", alle);
        s.keinPflichtwertImKiText("kein-pflichtwert-im-ki-text");
        assertEquals(List.of("ok kein-pflichtwert-im-ki-text"), zeilen());
    }

    /** Kernmechanik von AK-21: "ok ende" nur nach "Beenden" und mit allen Schritten des Szenarios. */
    @Test
    void abschluss_okEndeNurNachBeendenUndMitAllenSchritten_sonstFehlerVollstaendigkeit() throws Exception {
        Szenarien ohneBeenden = szenarien(Szenario.OHNE_TRESOR_KNOPF);
        ohneBeenden.abschluss();
        assertEquals(List.of(), zeilen(), "ohne Beenden schreibt der Haken nichts");

        Szenarien unvollstaendig = szenarien(Szenario.OHNE_TRESOR_KNOPF);
        unvollstaendig.ok("fenster-titel");
        unvollstaendig.beendenAngefordertSetzen();
        unvollstaendig.abschluss();
        assertEquals(List.of("ok fenster-titel", "fehler vollstaendigkeit: Schritte fehlen"), zeilen());
        assertFalse(zeilen().contains("ok ende"), "nie ok ende bei fehlenden Schritten");

        Files.delete(wurzel.resolve("ergebnis.txt"));
        Szenarien vollstaendig = szenarien(Szenario.OHNE_TRESOR_KNOPF);
        for (String schritt : Szenario.OHNE_TRESOR_KNOPF.schritte()) {
            vollstaendig.ok(schritt);
        }
        vollstaendig.beendenAngefordertSetzen();
        vollstaendig.abschluss();
        assertEquals("ok ende", zeilen().get(zeilen().size() - 1));
        assertEquals(Szenario.OHNE_TRESOR_KNOPF.schritte().size() + 1, zeilen().size());
    }

    @Test
    void ok_nurFuerSchritteDesSzenarios() throws Exception {
        Szenarien s = szenarien(Szenario.NEUSTART);
        ProbeFehler fehler = assertThrows(ProbeFehler.class, () -> s.ok("scan-fundliste"));
        assertEquals("szenario", fehler.schritt());
        s.ok("scan-mit-programm");
        assertEquals(List.of("ok scan-mit-programm"), zeilen());
    }
}
