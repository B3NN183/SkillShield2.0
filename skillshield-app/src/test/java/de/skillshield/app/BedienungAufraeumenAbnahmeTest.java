package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.TresorAblage;
import de.skillshield.io.pdf.PdfBaukasten;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.FundZeile;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.swing.HauptPanel;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorTestdaten;
import de.skillshield.vault.TresorZustand;
import java.awt.Component;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.swing.JLabel;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Abnahme am Fehlerbild des Nutzers vom 21.12.2026 (bedienung-aufraeumen T-4, AK-25 ohne Bildschirm): Start mit einem
 * Benutzerordner, in dem {@code AppData\Local} fehlt, und ohne Tresordatei. Der Zusammenbau laeuft ueber
 * {@code SkillShieldApp.bauen}, die Dialoge sind eine Attrappe, die Zwischenablage ist eine lokale. Der Benutzerordner
 * ist ein {@code @TempDir}; der echte Benutzerordner wird nie beruehrt. Nicht pruefbar ohne Bildschirm (Plan Kap. 9):
 * wie die Meldung aussieht und ob sie bei 125 und 150 Prozent vollstaendig sichtbar ist (AK-8, AK-19 d, AK-25 Punkt 4);
 * ein Bild als Quelle belegt der Sitzungstest mit der Bild-Attrappe aus T-1, nicht dieser Test. Alle Daten sind
 * erfunden.
 */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class BedienungAufraeumenAbnahmeTest {

    private static final Path TICKET = Path.of("..", "skillshield-core", "src", "test", "resources", "de",
            "skillshield", "core", "geheimnis", "referenz-ticket.txt");
    private static final String TEXTDATEI = "Kontakt anna.beispiel@example.org erreichbar";

    @TempDir
    Path heim;

    @TempDir
    Path dateien;

    /** Dialoge ohne Bildschirm: merkt sich die Anfragen; das Formular "Tresor einrichten" versucht es und bricht ab. */
    private static final class Abnahmedialoge implements Dialoge {
        final List<TresorHandlung> tresorDialoge = new ArrayList<>();
        final List<Tresorbedienung.Antwort> einrichtenAntworten = new ArrayList<>();
        final List<String> fehler = new ArrayList<>();
        final ArrayDeque<String> oeffnenPfade = new ArrayDeque<>();
        int begriffDialoge;
        int begriffeListen;

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return true;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public void tresorDialog(Tresorbedienung bedienung, TresorHandlung handlung) {
            tresorDialoge.add(handlung);
            if (handlung == TresorHandlung.EINRICHTEN) {
                // wie das Formular: Einrichten versuchen, die Meldung merken, dann "Abbrechen"
                einrichtenAntworten.add(bedienung.einrichten(TresorTestdaten.passwortA(),
                        TresorTestdaten.passwortA()));
            }
        }

        @Override
        public Optional<Begriffsart> begriffMerken(String begriff, List<Begriffsart> arten) {
            begriffDialoge++;
            return Optional.empty();
        }

        @Override
        public void begriffeVerwalten(de.skillshield.ui.logik.Begriffsliste liste) {
            begriffeListen++;
        }

        @Override
        public Optional<String> dateiZumOeffnen() {
            return Optional.ofNullable(oeffnenPfade.poll());
        }

        @Override
        public void fehler(String text) {
            fehler.add(text);
        }
    }

    private static <T extends Component> T suche(Container wurzel, String name, Class<T> typ) {
        for (Component kind : wurzel.getComponents()) {
            if (name.equals(kind.getName()) && typ.isInstance(kind)) {
                return typ.cast(kind);
            }
            if (kind instanceof Container container) {
                T treffer = suche(container, name, typ);
                if (treffer != null) {
                    return treffer;
                }
            }
        }
        return null;
    }

    private static String text(HauptPanel panel, String name) {
        Component bauteil = suche(panel, name, Component.class);
        assertNotNull(bauteil, "Bauteil " + name);
        return bauteil instanceof JLabel etikett ? etikett.getText() : ((JTextComponent) bauteil).getText();
    }

    private static void abwarten() throws Exception {
        EventQueue.invokeAndWait(() -> { });
    }

    private static String referenzTicket() throws IOException {
        return Files.readString(TICKET, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static List<String> beschreibe(List<Finding> funde) {
        return funde.stream().map(f -> f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence()
                + ":" + f.source()).toList();
    }

    private static List<String> fundliste(Sitzung sitzung) {
        return beschreibe(sitzung.zeilen().stream().map(FundZeile::fund).toList());
    }

    private static void scannen(Sitzung sitzung, String text) {
        ScanAuftrag auftrag = sitzung.scanAnfordern(text).orElseThrow();
        sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
    }

    private static void laden(Sitzung sitzung) throws DateiAbgelehnt {
        Optional<DateiAuftrag> aktuell = sitzung.dateiOeffnenAnfordern("");
        while (aktuell.isPresent()) {
            DateiAuftrag auftrag = aktuell.get();
            aktuell = sitzung.dateiAbgeschlossen(auftrag, auftrag.ausfuehren());
        }
    }

    private Tresor tresorOhneOrdner() {
        Path ordner = heim.resolve("AppData").resolve("Local").resolve("SkillShield");
        TresorAblage ablage = TresorAblage.imOrdner(ordner);
        return Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, TresorTestdaten.TEST_ITERATIONEN);
    }

    private static SkillShieldApp.Bausatz bauen(Clipboard zwischenablage, Dialoge dialoge, Tresor tresor)
            throws Exception {
        SkillShieldApp.Bausatz[] bausatz = new SkillShieldApp.Bausatz[1];
        EventQueue.invokeAndWait(() -> bausatz[0] = SkillShieldApp.bauen(zwischenablage, dialoge, () -> { },
                ProfilZustand.keinProfil(), tresor));
        return bausatz[0];
    }

    private void keineSpurUnterHeim() throws IOException {
        try (Stream<Path> inhalt = Files.list(heim)) {
            assertEquals(List.of(), inhalt.toList(), "unter dem Benutzerordner entsteht weder Datei noch Ordner");
        }
    }

    @Test
    void schritte1Bis5_startOhneDialog_ticketKopieren_begriffMerkenOhneTresor_speichernScheitert_abbrechen()
            throws Exception {
        Abnahmedialoge dialoge = new Abnahmedialoge();
        Clipboard zwischenablage = new Clipboard("abnahme");
        Tresor tresor = tresorOhneOrdner();
        SkillShieldApp.Bausatz bausatz = bauen(zwischenablage, dialoge, tresor);
        Sitzung sitzung = bausatz.sitzung();
        HauptPanel panel = bausatz.panel();

        // (1) Start: kein Dialog, Zustand "kein Tresor", die drei Statuszeilen nach AK-20
        EventQueue.invokeAndWait(panel::tresorStart);
        abwarten();
        assertEquals(List.of(), dialoge.tresorDialoge, "kein Formular beim Start");
        assertTrue(sitzung.tresorbedienung().startart().isEmpty(), "kein Startdialog noetig");
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(Texte.PROFIL_KEIN, text(panel, "statusProfil"));
        assertEquals(Texte.TRESOR_KEIN, text(panel, "statusTresor"));
        assertEquals(Texte.BEGRIFFE_KEIN_TRESOR_STATUS, text(panel, "statusBegriffe"));
        for (String zeile : List.of(Texte.PROFIL_KEIN, Texte.TRESOR_KEIN, Texte.BEGRIFFE_KEIN_TRESOR_STATUS)) {
            assertTrue(zeile.contains("optional"), "Statuszeile nennt, dass es optional ist");
        }

        // (2) Ticket scannen und fuer die KI kopieren: ohne Tresor moeglich, die Hinweise stehen
        String ticket = referenzTicket();
        scannen(sitzung, ticket);
        assertEquals(beschreibe(TextScanner.standard().scan(ticket)), fundliste(sitzung),
                "die Fundliste ist die des Standard-Scanners (AK-11)");
        assertFalse(sitzung.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE),
                "ohne Tresordatei kein Anhang 'Scan ohne eigene Begriffe.' (A-1)");
        sitzung.fuerKiKopieren();
        String kopie = (String) zwischenablage.getData(DataFlavor.stringFlavor);
        assertEquals(sitzung.textFuerKi(), kopie, "kopiert wird genau der Text aus Bereich 3");
        assertTrue(kopie.contains("[["), "der kopierte Text enthaelt Platzhalter");
        abwarten();
        assertEquals(Texte.HINWEIS_ERKENNUNG, text(panel, "hinweisErkennung"));
        assertEquals(Texte.HINWEIS_VOR_KOPIEREN, text(panel, "hinweisVorKopieren"));
        assertEquals(Texte.HINWEIS_ZUORDNUNG, text(panel, "hinweisZuordnung"));
        for (String name : List.of("hinweisErkennung", "hinweisVorKopieren", "hinweisZuordnung")) {
            assertTrue(suche(panel, name, Component.class).isVisible(), name + " sichtbar");
        }
        assertFalse(suche(panel, "hinweisDateien", Component.class).isVisible(), "kein Dateihinweis ohne Datei");
        assertTrue(sitzung.dateihinweis().isEmpty());

        // (3) Markieren und "Begriff merken": ohne Tresor wird "Tresor einrichten" angeboten
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN), "bedienbar ohne Tresor");
        List<String> vorher = fundliste(sitzung);
        int von = ticket.indexOf("ArvisPro");
        sitzung.begriffMerken(von, von + "ArvisPro".length());
        assertEquals(List.of(TresorHandlung.EINRICHTEN), dialoge.tresorDialoge, "das Formular wurde angefragt");

        // (4) Das Speichern schlaegt fehl (kein AppData\Local): die feste Meldung, nichts geaendert
        assertEquals(1, dialoge.einrichtenAntworten.size());
        assertFalse(dialoge.einrichtenAntworten.get(0).erfolg());
        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT, dialoge.einrichtenAntworten.get(0).meldung());

        // (5) Abbrechen: zurueck im Hauptfenster, nichts gemerkt, nichts geschrieben
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(Texte.TRESOR_NICHT_EINGERICHTET_MELDUNG + Texte.NICHTS_GEMERKT,
                sitzung.statusleiste().meldung());
        assertEquals(0, dialoge.begriffDialoge, "ohne Tresor wird keine Art zur Wahl gestellt");
        assertEquals(List.of(), dialoge.fehler);
        assertEquals(vorher, fundliste(sitzung), "die Fundliste ist unveraendert");
        abwarten();
        assertEquals(Texte.TRESOR_KEIN, text(panel, "statusTresor"));
        assertEquals(Texte.BEGRIFFE_KEIN_TRESOR_STATUS, text(panel, "statusBegriffe"));
        keineSpurUnterHeim();
        assertTrue(Files.notExists(heim.resolve("AppData")), "AppData wurde nicht angelegt");

        // "Eigene Begriffe ...": dasselbe Formular, derselbe Abbruch, keine Liste
        sitzung.begriffeVerwalten();
        assertEquals(List.of(TresorHandlung.EINRICHTEN, TresorHandlung.EINRICHTEN), dialoge.tresorDialoge);
        assertEquals(0, dialoge.begriffeListen, "nach dem Abbruch oeffnet sich keine Liste");
        assertEquals(Texte.TRESOR_NICHT_EINGERICHTET_MELDUNG + Texte.NICHTS_GEMERKT,
                sitzung.statusleiste().meldung());
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        keineSpurUnterHeim();
    }

    @Test
    void schritt6_textdateiUndPruefPdfZeigenDenPassendenHinweis_nurImDateimodus() throws Exception {
        Abnahmedialoge dialoge = new Abnahmedialoge();
        Tresor tresor = tresorOhneOrdner();
        SkillShieldApp.Bausatz bausatz = bauen(new Clipboard("abnahme"), dialoge, tresor);
        Sitzung sitzung = bausatz.sitzung();
        HauptPanel panel = bausatz.panel();
        Component hinweis = suche(panel, "hinweisDateien", Component.class);
        assertNotNull(hinweis);
        assertFalse(hinweis.isVisible(), "vor dem Laden unsichtbar");

        Path textdatei = Files.writeString(dateien.resolve("a.txt"), TEXTDATEI, StandardCharsets.UTF_8);
        dialoge.oeffnenPfade.add(textdatei.toString());
        laden(sitzung);
        abwarten();
        assertEquals(Texte.HINWEIS_DATEI_TEXT, sitzung.dateihinweis().orElseThrow());
        assertTrue(hinweis.isVisible(), "mit Textdatei sichtbar");
        assertEquals(Texte.HINWEIS_DATEI_TEXT, ((JTextComponent) hinweis).getText());

        assertTrue(sitzung.zuruecksetzenAnfordern());
        abwarten();
        assertFalse(hinweis.isVisible(), "nach dem Zuruecksetzen wieder unsichtbar");

        PdfBaukasten pdf = PdfBaukasten.neu();
        pdf.seite().zeile(50, 800, 12, TEXTDATEI);
        Path pdfDatei = Files.write(dateien.resolve("b.pdf"), pdf.bytes());
        dialoge.oeffnenPfade.add(pdfDatei.toString());
        laden(sitzung);
        abwarten();
        assertEquals(Texte.HINWEIS_DATEI_PDF, sitzung.dateihinweis().orElseThrow());
        assertTrue(hinweis.isVisible(), "mit PDF-Datei sichtbar");
        assertEquals(Texte.HINWEIS_DATEI_PDF, ((JTextComponent) hinweis).getText());
        assertFalse(Texte.HINWEIS_DATEI_PDF.contains("Excel"), "der PDF-Hinweis nennt keine Excel-Grenzen");

        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(List.of(), dialoge.tresorDialoge, "das Laden fragt nie nach dem Tresor");
        keineSpurUnterHeim();
    }
}
