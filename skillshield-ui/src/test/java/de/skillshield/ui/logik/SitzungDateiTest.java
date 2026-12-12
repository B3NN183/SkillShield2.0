package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-stufe1 T-3: Öffnen, Scannen, Speichern und Zurückübersetzen einer Textdatei über die {@link Sitzung}
 * (AK-4 bis AK-7, AK-49, AK-51, AK-53, AK-59 bis AK-64, AK-70, AK-76), ohne Bildschirm und ohne Dialog. Alle Dateien
 * liegen in {@code @TempDir}; alle Werte sind erfunden.
 */
class SitzungDateiTest {

    private static final String MAIL = "anna.beispiel@example.org";
    private static final String MAIL2 = "bernd.beispiel@example.org";
    /** Ein Text mit zwei Funden (zwei verschiedene E-Mail-Adressen) und einem Wiederholungsfund. */
    private static final String TEXT = "Zeile eins " + MAIL + "\r\nZeile zwei " + MAIL2 + "\r\nZeile drei " + MAIL
            + "\r\n";
    /** Eine Marke, die in Dateiname und Ordnername steht und nirgends erscheinen darf (AK-68, AK-70). */
    private static final String NAMENSMARKE = "namensmarke-qz7";

    @TempDir
    Path ordner;

    private final DateiDialoge dialoge = new DateiDialoge();
    private final TestZwischenablage ablage = new TestZwischenablage();
    private Sitzung sitzung;

    @BeforeEach
    void aufbau() {
        sitzung = Sitzung.standard(ablage, dialoge);
    }

    private Path datei(String name, String text) throws IOException {
        return Files.writeString(ordner.resolve(name), text, StandardCharsets.UTF_8);
    }

    private void laden(Path pfad) {
        dialoge.oeffnenPfade.add(pfad.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
    }

    private void scannen() {
        Attrappen.scannen(sitzung, "ignoriert im Dateimodus");
    }

    private Optional<DateiAuftrag> speichernAnfordern(Path ziel) {
        dialoge.speichernPfade.add(ziel.toString());
        return sitzung.dateiSpeichernAnfordern();
    }

    // ------------------------------------------------------------------ Laden (AK-4, AK-6, AK-7, AK-76)

    @Test
    void ladenBeginntDenDateimodusOhneFundeUndMitUnveraenderterZuordnung() throws IOException {
        Attrappen.scannen(sitzung, "Mail " + MAIL + ".");
        assertEquals(1, sitzung.zeilen().size());
        var zuordnungVorher = sitzung.statusleiste().zuordnung();

        laden(datei("tickets.txt", TEXT));

        assertEquals(ScanZustand.KEIN_SCAN, sitzung.scanZustand());
        assertEquals(List.of(), sitzung.zeilen());
        assertEquals("", sitzung.textFuerKi());
        assertEquals(zuordnungVorher, sitzung.statusleiste().zuordnung(), "die Zuordnung bleibt bis zum nächsten Scan");
        assertEquals(TEXT, sitzung.geladeneDatei().orElseThrow().text(), "der Text behält alle Zeilenenden");
        assertEquals("Datei geladen: Textdatei, 1 Einheit", sitzung.statusleiste().meldung());
        assertTrue(sitzung.dateibericht().orElseThrow().contains("UTF-8 ohne Kennung"));
        assertEquals("tickets.txt", sitzung.dateianzeige().orElseThrow());
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.EINGABE_BEARBEITEN),
                "im Dateimodus ist das Eingabefeld schreibgeschützt");
        assertEquals(Texte.EINGABE_SCHREIBGESCHUETZT,
                sitzung.bedienzustand().sperrgrund().get(Funktion.EINGABE_BEARBEITEN));
    }

    @Test
    void nichtLeresEingabefeldFragtVorDemLadenUndAbbrechenAendertNichts() throws IOException {
        dialoge.antworten.put(Rueckfrage.EINGABE_ERSETZEN, false);
        dialoge.oeffnenPfade.add(datei("a.txt", TEXT).toString());

        Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("Text im Feld");

        assertTrue(auftrag.isEmpty());
        assertEquals(List.of(Rueckfrage.EINGABE_ERSETZEN), dialoge.fragen);
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertEquals(Texte.BEREIT, sitzung.statusleiste().meldung());
    }

    @Test
    void leeresOderLeerraumFeldFragtNicht() throws IOException {
        dialoge.oeffnenPfade.add(datei("a.txt", TEXT).toString());
        dialoge.oeffnenPfade.add(datei("b.txt", TEXT).toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern("  \n "));

        assertEquals(List.of(), dialoge.fragen);
    }

    @Test
    void dasLadenEinerAnderenDateiErsetztDieAlteUndZaehltDenStand() throws IOException {
        laden(datei("a.txt", TEXT));
        long stand = sitzung.dateiStand();

        laden(datei("b.txt", "Anderer Text " + MAIL2));

        assertEquals("Anderer Text " + MAIL2, sitzung.geladeneDatei().orElseThrow().text());
        assertEquals("b.txt", sitzung.dateianzeige().orElseThrow());
        assertTrue(sitzung.dateiStand() > stand);
    }

    @Test
    void ladenAbbrechenImAuswahldialogAendertNichts() {
        Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("");

        assertTrue(auftrag.isEmpty());
        assertEquals(1, dialoge.oeffnenAufrufe);
        assertEquals(Texte.BEREIT, sitzung.statusleiste().meldung());
        assertEquals(List.of(), dialoge.fehler);
    }

    @Test
    void falschesFormatWirdVorDemLadenMitM1AbgelehntOhneZustandsaenderung() throws IOException {
        Path pdf = datei("beispiel.pdf", "%PDF-1.4");
        dialoge.oeffnenPfade.add(pdf.toString());

        Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("");

        assertTrue(auftrag.isEmpty());
        assertTrue(sitzung.statusleiste().meldung().contains("Format"));
        assertTrue(sitzung.statusleiste().meldung().contains(".txt"));
        assertEquals(List.of(sitzung.statusleiste().meldung()), dialoge.fehler);
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertEquals(0, sitzung.dateiStand());
    }

    @Test
    void nichtVorhandeneDateiMeldetM2UndAendertNichts() {
        laden(ordner.resolve("gibt-es-nicht.txt"));

        assertTrue(sitzung.statusleiste().meldung().contains("nicht gelesen"));
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), "die Funktion ist wieder frei");
    }

    @Test
    void leereDateiMeldetM3() throws IOException {
        laden(datei("leer.txt", " \n"));

        assertTrue(sitzung.statusleiste().meldung().contains("kein Text"));
        assertTrue(sitzung.geladeneDatei().isEmpty());
    }

    @Test
    void ladenIstWaehrendEinesLaufendenScansGesperrt() {
        sitzung.scanAnfordern("Text " + MAIL).orElseThrow();

        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN));
        assertEquals(Texte.SCAN_LAEUFT, sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_OEFFNEN));
        assertTrue(sitzung.dateiOeffnenAnfordern("").isEmpty());
        assertEquals(0, dialoge.oeffnenAufrufe, "kein Dialog bei gesperrter Funktion");
    }

    // ------------------------------------------------------------------ Scan im Dateimodus (D-18, AK-5)

    @Test
    void scanImDateimodusNimmtDenTextDerDateiNieDenFeldinhalt() throws IOException {
        laden(datei("a.txt", TEXT));

        ScanAuftrag auftrag = sitzung.scanAnfordern("etwas ganz anderes ohne Fund").orElseThrow();
        sitzung.scanAbgeschlossen(auftrag, auftrag.ausfuehren());

        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        assertEquals(3, sitzung.zeilen().size(), "die drei Vorkommen der Datei, nicht der Feldinhalt");
        assertEquals(TEXT.replace(MAIL, "[[EMAIL_1]]").replace(MAIL2, "[[EMAIL_2]]"), sitzung.textFuerKi());
    }

    @Test
    void fundInZeile4EinerCrlfDateiHatKeinenVersatz() throws IOException {
        String text = "eins\r\nzwei\r\ndrei\r\nvier " + MAIL + "\r\n";
        laden(datei("log.log", text));
        scannen();

        Finding fund = sitzung.zeilen().get(0).fund();
        assertEquals(MAIL, text.substring(fund.start(), fund.end()));
        assertEquals("eins\r\nzwei\r\ndrei\r\nvier [[EMAIL_1]]\r\n", sitzung.textFuerKi());
    }

    // ------------------------------------------------------------------ Speichern (AK-49, AK-53 bis AK-55, AK-59)

    @Test
    void speichernSchreibtGenauBereich3UndLaesstDasOriginalUnveraendert() throws IOException {
        Path quelle = datei("tickets.txt", TEXT);
        laden(quelle);
        scannen();
        byte[] vorher = Files.readAllBytes(quelle);
        var zeitVorher = Files.getLastModifiedTime(quelle);
        Path ziel = ordner.resolve("ausgabe.txt");

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));

        String erwartet = sitzung.textFuerKi();
        assertEquals(erwartet, Files.readString(ziel, StandardCharsets.UTF_8));
        assertArrayEquals(erwartet.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(ziel));
        assertArrayEquals(vorher, Files.readAllBytes(quelle));
        assertEquals(zeitVorher, Files.getLastModifiedTime(quelle));
        assertEquals("Datei gespeichert (3 Stellen ersetzt). Die Originaldatei ist unverändert.",
                sitzung.statusleiste().meldung());
        assertEquals(List.of("pseudonymisiert.txt"), dialoge.vorschlaege, "der Vorschlag ist allgemein");
    }

    @Test
    void speichernFriertDieZuordnungEinUndSchaltetDasZurueckuebersetzenFrei() throws IOException {
        laden(datei("tickets.txt", TEXT));
        scannen();
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
        assertEquals(Texte.ERST_SPEICHERN_ODER_KOPIEREN,
                sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_ZURUECKUEBERSETZEN));

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("a.txt")));

        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
        assertEquals(Texte.zuordnung(2), sitzung.statusleiste().zuordnung());
    }

    @Test
    void nameMitMarkeStehtNurImAnzeigefeldNieInMeldungOderDialogen() throws IOException {
        Path ordnerMitMarke = Files.createDirectory(ordner.resolve("ordner-" + NAMENSMARKE));
        Path quelle = Files.writeString(ordnerMitMarke.resolve("datei-" + NAMENSMARKE + ".txt"), TEXT);
        laden(quelle);
        scannen();
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordnerMitMarke.resolve("aus-" + NAMENSMARKE + ".txt")));

        StringBuilder alles = new StringBuilder(sitzung.statusleiste().meldung());
        alles.append(sitzung.statusleiste().zuordnung()).append(sitzung).append(sitzung.dateibedienung())
                .append(sitzung.dateibericht().orElse("")).append(dialoge.fehler).append(dialoge.fragen)
                .append(dialoge.vorschlaege).append(sitzung.bedienzustand().sperrgrund().values());
        assertFalse(alles.toString().contains(NAMENSMARKE));
        assertTrue(sitzung.dateianzeige().orElseThrow().contains(NAMENSMARKE), "nur das Anzeigefeld nennt den Namen");
        assertFalse(sitzung.dateianzeige().orElseThrow().contains("ordner-"), "ohne Ordner");
    }

    @Test
    void ohneAngewaehltenFundFragtDasProgrammUndAbbrechenSchreibtNichts() throws IOException {
        laden(datei("a.txt", "Hallo Welt ohne Fund"));
        scannen();
        dialoge.antworten.put(Rueckfrage.OHNE_ERSETZUNG_SPEICHERN, false);
        Path ziel = ordner.resolve("aus.txt");

        Optional<DateiAuftrag> auftrag = speichernAnfordern(ziel);

        assertTrue(auftrag.isEmpty());
        assertEquals(List.of(Rueckfrage.OHNE_ERSETZUNG_SPEICHERN), dialoge.fragen);
        assertEquals(0, dialoge.speichernAufrufe, "der Zieldialog folgt erst nach der Zustimmung");
        assertFalse(Files.exists(ziel));
    }

    @Test
    void ohneFundMitZustimmungSchreibtDieDateiUnveraendert() throws IOException {
        laden(datei("a.txt", "Hallo Welt ohne Fund"));
        scannen();
        Path ziel = ordner.resolve("aus.txt");

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));

        assertEquals("Hallo Welt ohne Fund", Files.readString(ziel));
        assertEquals("Datei gespeichert (0 Stellen ersetzt). Die Originaldatei ist unverändert.",
                sitzung.statusleiste().meldung());
    }

    @Test
    void zielGleichQuelleWirdMitM16AbgelehntOhneRueckfrageUndOhneSchreiben() throws IOException {
        Path quelle = datei("a.txt", TEXT);
        laden(quelle);
        scannen();
        byte[] vorher = Files.readAllBytes(quelle);

        Optional<DateiAuftrag> auftrag = speichernAnfordern(quelle);

        assertTrue(auftrag.isEmpty());
        assertTrue(sitzung.statusleiste().meldung().contains("Ziel"));
        assertFalse(dialoge.fragen.contains(Rueckfrage.ZIEL_ERSETZEN), "ohne Rückfrage");
        assertArrayEquals(vorher, Files.readAllBytes(quelle));
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand(), "der Scan bleibt gültig");
    }

    @Test
    void zielInAnderemSchreibwegWieDieQuelleIstAuchM16() throws IOException {
        Path quelle = datei("Quelle.txt", TEXT);
        laden(quelle);
        scannen();
        Path andereSchreibweise = ordner.resolve("QUELLE.TXT");

        Optional<DateiAuftrag> auftrag = speichernAnfordern(andereSchreibweise);

        if (Files.exists(andereSchreibweise)) {
            assertTrue(auftrag.isEmpty(), "gleiche Datei in anderer Schreibweise");
            assertTrue(sitzung.statusleiste().meldung().contains("Ziel"));
        } else {
            assertTrue(auftrag.isPresent(), "auf diesem Dateisystem ist es eine andere Datei");
        }
    }

    @Test
    void bestehendesZielFragtUndAbbrechenLaesstEsByteGleich() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        Path ziel = datei("ziel.txt", "alter Inhalt");
        dialoge.antworten.put(Rueckfrage.ZIEL_ERSETZEN, false);

        Optional<DateiAuftrag> auftrag = speichernAnfordern(ziel);

        assertTrue(auftrag.isEmpty());
        assertEquals(List.of(Rueckfrage.ZIEL_ERSETZEN), dialoge.fragen);
        assertEquals("alter Inhalt", Files.readString(ziel));
    }

    @Test
    void bestehendesZielWirdNachJaErsetzt() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        Path ziel = datei("ziel.txt", "alter Inhalt");

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));

        assertEquals(sitzung.textFuerKi(), Files.readString(ziel));
        assertEquals(List.of(Rueckfrage.ZIEL_ERSETZEN), dialoge.fragen);
    }

    @Test
    void unzulaessigesZielMeldetM16UndSchreibtNichts() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();

        assertTrue(speichernAnfordern(ordner.resolve("aus.exe")).isEmpty());
        assertTrue(sitzung.statusleiste().meldung().contains("Ziel"));
        assertFalse(Files.exists(ordner.resolve("aus.exe")));
        assertTrue(speichernAnfordern(ordner.resolve("CON.txt")).isEmpty());
    }

    @Test
    void einPfadMitAbschliessendemSchraegstrichIstM16DarumLiefertDieAuswahlNieEinen() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        dialoge.speichernPfade.add(ordner + "/");

        Optional<DateiAuftrag> auftrag = sitzung.dateiSpeichernAnfordern();

        assertTrue(auftrag.isEmpty());
        assertTrue(sitzung.statusleiste().meldung().contains("Ziel"));
    }

    @Test
    void fehlenderOrdnerMeldetEinenFesteTextOhnePfadUndLaesstDenScanGueltig() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        Path ziel = ordner.resolve("fehlt-" + NAMENSMARKE).resolve("aus.txt");

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));

        String meldung = sitzung.statusleiste().meldung();
        assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT)), meldung);
        assertFalse(meldung.contains(NAMENSMARKE));
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN), "erneut speichern ist möglich");
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN),
                "ein Fehler friert die Zuordnung nicht ein");
    }

    // ------------------------------------------------------------------ Vorgabe 1: nur Bereich 3 des gültigen Scans

    @Test
    void derSpeicherauftragTraegtBereich3UndNieDenTextVonBereich1() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();

        DateiAuftrag auftrag = speichernAnfordern(ordner.resolve("aus.txt")).orElseThrow();

        assertEquals(DateiAuftrag.Art.SPEICHERN, auftrag.art());
        assertEquals(sitzung.textFuerKi(), auftrag.bereich3());
        assertNotEquals(sitzung.geladeneDatei().orElseThrow().text(), auftrag.bereich3(), "nie Bereich 1");
        assertFalse(auftrag.bereich3().contains(MAIL));
        assertEquals(3, auftrag.angewaehlt().size());
        for (Finding fund : auftrag.angewaehlt()) {
            assertTrue(sitzung.zeilen().stream().anyMatch(z -> z.angewaehlt() && z.fund().equals(fund)));
        }
    }

    @Test
    void nachAbwaehlenEinesFundsTraegtDerNeueAuftragDenNeuenBereich3UndDieNeueAuswahl() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        DateiAuftrag vorher = speichernAnfordern(ordner.resolve("eins.txt")).orElseThrow();
        String bereich3Vorher = vorher.bereich3();
        DateiAttrappen.ausfuehren(sitzung, Optional.of(vorher));
        sitzung.anwaehlen(1, false);

        DateiAuftrag nachher = speichernAnfordern(ordner.resolve("zwei.txt")).orElseThrow();

        assertEquals(sitzung.textFuerKi(), nachher.bereich3());
        assertNotEquals(bereich3Vorher, nachher.bereich3(), "kein veralteter Text");
        assertTrue(nachher.bereich3().contains(MAIL2), "der abgewählte Fund bleibt im Text stehen");
        assertEquals(2, nachher.angewaehlt().size());
        assertFalse(nachher.angewaehlt().stream().anyMatch(f -> f.originalValue().equals(MAIL2)));
    }

    @Test
    void nachAnwaehlenKommtDieAuswahlWiederEntsprechendDurch() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        sitzung.anwaehlen(1, false);
        sitzung.alleAnwaehlen();

        DateiAuftrag auftrag = speichernAnfordern(ordner.resolve("aus.txt")).orElseThrow();

        assertEquals(sitzung.textFuerKi(), auftrag.bereich3());
        assertEquals(3, auftrag.angewaehlt().size());
    }

    @Test
    void ausgabeDesAuftragsEntsprichtDemTextAusBereich3() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        sitzung.anwaehlen(0, false);
        Path ziel = ordner.resolve("aus.txt");

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));

        assertEquals(sitzung.textFuerKi(), Files.readString(ziel, StandardCharsets.UTF_8));
        assertTrue(Files.readString(ziel).contains(MAIL), "der abgewählte Fund steht in der Datei");
    }

    @Test
    void ohneScanIstSpeichernGesperrtUndKeinDialogErscheint() throws IOException {
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertEquals(Texte.ERST_DATEI_OEFFNEN, sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_SPEICHERN));
        laden(datei("a.txt", TEXT));
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN), "geladen, noch nicht gescannt");
        assertEquals(Texte.ERST_SCANNEN, sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_SPEICHERN));

        assertTrue(speichernAnfordern(ordner.resolve("aus.txt")).isEmpty());

        assertEquals(0, dialoge.speichernAufrufe);
    }

    @Test
    void nachGeaendertemTextIstSpeichernGesperrtBisZumNeuenScan() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));

        sitzung.eingabeGeaendert();

        assertEquals(ScanZustand.VERALTET, sitzung.scanZustand());
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertTrue(speichernAnfordern(ordner.resolve("aus.txt")).isEmpty());
        assertEquals(0, dialoge.speichernAufrufe);
        scannen();
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
    }

    @Test
    void nachNeuerDateiIstSpeichernGesperrtBisZumNeuenScanUndTraegtDenNeuenText() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        String alterBereich3 = sitzung.textFuerKi();

        laden(datei("b.txt", "Neu " + MAIL2));

        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertTrue(speichernAnfordern(ordner.resolve("aus.txt")).isEmpty());
        scannen();
        DateiAuftrag auftrag = speichernAnfordern(ordner.resolve("aus.txt")).orElseThrow();
        assertEquals("Neu [[EMAIL_1]]", auftrag.bereich3());
        assertNotEquals(alterBereich3, auftrag.bereich3());
    }

    @Test
    void nachZuruecksetzenUndBeendenIstSpeichernGesperrt() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        assertTrue(sitzung.zuruecksetzenAnfordern());

        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertTrue(speichernAnfordern(ordner.resolve("aus.txt")).isEmpty());

        laden(datei("b.txt", TEXT));
        scannen();
        assertTrue(sitzung.beendenAnfordern());
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertTrue(sitzung.geladeneDatei().isEmpty());
        assertTrue(speichernAnfordern(ordner.resolve("aus.txt")).isEmpty());
    }

    @Test
    void einFehlerhaftesProfilSperrtScanUndDamitDasSpeichern() throws IOException {
        Sitzung gesperrt = Sitzung.mitProfil(de.skillshield.ui.ProfilTestdaten.fehlerhaft(1),
                new TestZwischenablage(), dialoge);
        dialoge.oeffnenPfade.add(datei("a.txt", TEXT).toString());
        DateiAttrappen.ausfuehren(gesperrt, gesperrt.dateiOeffnenAnfordern(""));

        assertTrue(gesperrt.scanAnfordern("x").isEmpty(), "der Scan ist gesperrt");
        assertFalse(gesperrt.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertTrue(gesperrt.dateiSpeichernAnfordern().isEmpty());
    }

    // ------------------------------------------------------------------ Hintergrundarbeit sperrt (AK-10)

    @Test
    void solangeEinAuftragLaeuftSindScanZuruecksetzenUndDateifunktionenGesperrt() throws IOException {
        dialoge.oeffnenPfade.add(datei("a.txt", TEXT).toString());
        DateiAuftrag auftrag = sitzung.dateiOeffnenAnfordern("").orElseThrow();

        Bedienzustand zustand = sitzung.bedienzustand();
        for (Funktion f : List.of(Funktion.SCANNEN, Funktion.ZURUECKSETZEN, Funktion.DATEI_OEFFNEN,
                Funktion.DATEI_SPEICHERN, Funktion.DATEI_ZURUECKUEBERSETZEN, Funktion.EINGABE_BEARBEITEN)) {
            assertFalse(zustand.istAktiv(f), f.name());
            assertEquals(Texte.DATEI_ARBEIT_LAEUFT, zustand.sperrgrund().get(f), f.name());
        }
        assertEquals(Texte.DATEI_WIRD_GEPRUEFT, sitzung.statusleiste().meldung());
        assertTrue(sitzung.scanAnfordern("x " + MAIL).isEmpty());
        assertFalse(sitzung.zuruecksetzenAnfordern());
        assertFalse(sitzung.beendenAnfordern(), "Beenden wartet auf die Dateiarbeit");

        DateiAttrappen.ausfuehren(sitzung, Optional.of(auftrag));

        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.SCANNEN));
        assertTrue(sitzung.beendenAnfordern());
    }

    @Test
    void derRueckrufEinesFremdenAuftragsWirdIgnoriert() throws IOException {
        dialoge.oeffnenPfade.add(datei("a.txt", TEXT).toString());
        DateiAuftrag eigener = sitzung.dateiOeffnenAnfordern("").orElseThrow();
        DateiDialoge fremdeDialoge = new DateiDialoge();
        Sitzung andere = Sitzung.standard(new TestZwischenablage(), fremdeDialoge);
        fremdeDialoge.oeffnenPfade.add(datei("b.txt", TEXT).toString());
        DateiAuftrag fremder = andere.dateiOeffnenAnfordern("").orElseThrow();

        sitzung.dateiFehlgeschlagen(fremder, new IllegalStateException());

        assertEquals(List.of(), dialoge.fehler, "der fremde Rückruf zeigt nichts");
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), "der eigene Auftrag läuft weiter");
        DateiAttrappen.ausfuehren(sitzung, Optional.of(eigener));
        assertTrue(sitzung.geladeneDatei().isPresent());
    }

    @Test
    void einUnerwarteterFehlerMeldetNurDenKlassennamen() throws IOException {
        dialoge.oeffnenPfade.add(datei("a.txt", TEXT).toString());
        DateiAuftrag auftrag = sitzung.dateiOeffnenAnfordern("").orElseThrow();

        sitzung.dateiFehlgeschlagen(auftrag, new IllegalStateException("geheim " + NAMENSMARKE));

        assertEquals(Texte.FEHLER, sitzung.statusleiste().meldung());
        assertEquals(List.of(Texte.fehlerMeldung(new IllegalStateException())), dialoge.fehler);
        assertFalse(dialoge.fehler.get(0).contains(NAMENSMARKE));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN));
    }

    // ------------------------------------------------ Nachbesserung Durchlauf 2: Sperre waehrend der Dateiarbeit

    @Test
    void waehrendEinesSpeicherauftragsSindAuswahlMarkierenKopierenUndRueckuebersetzenGesperrt() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        sitzung.kiAntwortGeaendert(false);
        DateiAuftrag auftrag = speichernAnfordern(ordner.resolve("aus.txt")).orElseThrow();
        String bereich3 = sitzung.textFuerKi();
        String statusVorher = sitzung.statusleiste().zuordnung();

        Bedienzustand zustand = sitzung.bedienzustand();
        for (Funktion f : List.of(Funktion.FUER_KI_KOPIEREN, Funktion.ZURUECKUEBERSETZEN,
                Funktion.ERGEBNIS_KOPIEREN, Funktion.FUND_UMSCHALTEN, Funktion.ALLE_ANWAEHLEN,
                Funktion.MARKIERUNG_HINZUFUEGEN, Funktion.BEGRIFF_MERKEN, Funktion.SCANNEN)) {
            assertFalse(zustand.istAktiv(f), f.name());
            assertEquals(Texte.DATEI_ARBEIT_LAEUFT, zustand.sperrgrund().get(f), f.name());
        }
        // auch ueber die Methoden selbst (Tastatur, Tabelle, Kuerzel) aendert sich nichts
        sitzung.anwaehlen(0, false);
        sitzung.alleAnwaehlen();
        sitzung.markierungHinzufuegen(0, 5);
        sitzung.fuerKiKopieren();
        sitzung.zurueckuebersetzen("[[EMAIL_1]]");
        sitzung.ergebnisKopieren();
        assertEquals(bereich3, sitzung.textFuerKi());
        assertEquals(3, sitzung.zeilen().stream().filter(FundZeile::angewaehlt).count());
        assertEquals(0, ablage.zugriffe, "die Zwischenablage bleibt unberührt");
        assertEquals(statusVorher, sitzung.statusleiste().zuordnung());
        assertTrue(sitzung.rueckuebersetzung().isEmpty());

        DateiAttrappen.ausfuehren(sitzung, Optional.of(auftrag));

        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.FUND_UMSCHALTEN));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.FUER_KI_KOPIEREN));
    }

    @Test
    void aenderteSichDerStandWaehrendDesSpeichernsWirdDieZuordnungNichtEingefroren() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        Path ziel = ordner.resolve("aus.txt");
        DateiAuftrag auftrag = speichernAnfordern(ziel).orElseThrow();

        sitzung.eingabeGeaendert(); // z. B. der Text ändert sich über einen Weg, den die Sperre nicht kennt

        DateiAttrappen.ausfuehren(sitzung, Optional.of(auftrag));

        assertTrue(Files.exists(ziel), "die Datei wurde geschrieben");
        assertTrue(sitzung.statusleiste().meldung().startsWith("Datei gespeichert (3 Stellen ersetzt)"));
        assertTrue(sitzung.statusleiste().meldung().contains(Texte.NICHT_EINGEFROREN));
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nicht eingefroren");
        assertEquals(Texte.ZUORDNUNG_ERST_NACH_KOPIEREN, sitzung.statusleiste().zuordnung());
    }

    // ------------------------------------------------ Nachbesserung: Zustand aendert sich waehrend einer Rueckfrage

    @Test
    void aendertSichDerTextWaehrendDerRueckfrageZumErsetzenWirdNichtGeschrieben() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        Path ziel = datei("ziel.txt", "alter Inhalt");
        dialoge.beiFrage = sitzung::eingabeGeaendert;

        Optional<DateiAuftrag> auftrag = speichernAnfordern(ziel);

        assertTrue(auftrag.isEmpty());
        assertEquals(List.of(Rueckfrage.ZIEL_ERSETZEN), dialoge.fragen);
        assertEquals("alter Inhalt", Files.readString(ziel));
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
    }

    @Test
    void aendertSichDieAuswahlWaehrendDesZieldialogsWirdNichtMitDemAltenStandGeschrieben() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        Path ziel = ordner.resolve("aus.txt");
        dialoge.beiSpeichernDialog = () -> sitzung.anwaehlen(1, false);

        Optional<DateiAuftrag> auftrag = speichernAnfordern(ziel);

        assertTrue(auftrag.isEmpty(), "der Stand ist nicht mehr der, zu dem gefragt wurde");
        assertFalse(Files.exists(ziel));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN), "der Scan ist weiter gültig");
    }

    @Test
    void wirdWaehrendDesZieldialogsZurueckgesetztWirdNichtGeschrieben() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        Path ziel = ordner.resolve("aus.txt");
        dialoge.beiSpeichernDialog = sitzung::zuruecksetzenAnfordern;

        Optional<DateiAuftrag> auftrag = speichernAnfordern(ziel);

        assertTrue(auftrag.isEmpty());
        assertFalse(Files.exists(ziel));
        assertTrue(sitzung.geladeneDatei().isEmpty());
    }

    @Test
    void startetWaehrendDerRueckfrageZumLadenEinScanWirdNichtGeladen() throws IOException {
        dialoge.oeffnenPfade.add(datei("a.txt", TEXT).toString());
        dialoge.beiFrage = () -> sitzung.scanAnfordern("Text " + MAIL);

        Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("nicht leer");

        assertTrue(auftrag.isEmpty());
        assertEquals(List.of(Rueckfrage.EINGABE_ERSETZEN), dialoge.fragen);
        assertTrue(sitzung.geladeneDatei().isEmpty(), "es wurde nichts geladen");
        assertEquals(ScanZustand.LAEUFT, sitzung.scanZustand());
    }

    // ------------------------------------------------ Nachbesserung: Zwischenablage und bestehende Rueckfragen (AK-75)

    @Test
    void dieDateifunktionenBeruehrenDieZwischenablageNie() throws IOException {
        Path quelle = datei("a.txt", TEXT);
        laden(quelle);
        scannen();
        Path ausgabe = ordner.resolve("aus.txt");
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ausgabe));
        dialoge.speichernPfade.add(ordner.resolve("x.exe").toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern()); // Fehler: falsche Endung
        dialoge.oeffnenPfade.add(ordner.resolve("fehlt.txt").toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern("")); // Fehler: nicht vorhanden
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(ordner.resolve("rueck.txt").toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertTrue(Files.exists(ordner.resolve("rueck.txt")), "der Ablauf lief durch");
        assertEquals(0, ablage.zugriffe, "kein Lesen, Ablegen oder Leeren");
        assertEquals(0, ablage.leerAufrufe);
        assertEquals(List.of(), ablage.gesetzt);
        assertEquals(null, ablage.inhalt);
    }

    @Test
    void imDateimodusFragenScanZuruecksetzenUndBeendenBeiZuordnungWieBisherUndAbbrechenAendertNichts()
            throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("aus.txt")));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "Zuordnung mit Platzhalter");
        dialoge.fragen.clear();
        dialoge.antworten.put(Rueckfrage.NEUER_SCAN, false);
        dialoge.antworten.put(Rueckfrage.ZURUECKSETZEN, false);
        dialoge.antworten.put(Rueckfrage.BEENDEN, false);
        String text = sitzung.geladeneDatei().orElseThrow().text();
        long stand = sitzung.dateiStand();

        assertTrue(sitzung.scanAnfordern("egal").isEmpty(), "Abbrechen beim neuen Scan");
        assertFalse(sitzung.zuruecksetzenAnfordern(), "Abbrechen beim Zurücksetzen");
        assertFalse(sitzung.beendenAnfordern(), "Abbrechen beim Beenden");

        assertEquals(List.of(Rueckfrage.NEUER_SCAN, Rueckfrage.ZURUECKSETZEN, Rueckfrage.BEENDEN), dialoge.fragen);
        assertEquals(text, sitzung.geladeneDatei().orElseThrow().text());
        assertEquals(stand, sitzung.dateiStand());
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        assertEquals(Texte.zuordnung(2), sitzung.statusleiste().zuordnung());
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
        assertEquals(0, ablage.zugriffe, "Abbrechen leert die Zwischenablage nicht");
    }

    // ------------------------------------------------ Zwischenstand T-3 (C-1)

    @Test
    void zwischenstandT5XlsxIstNochM1UndAendertNichtsDieseErwartungAendertSichInT6() throws IOException {
        // Erweitert durch datei-import-stufe1 T-5: .docx geht jetzt (siehe SitzungOfficeTest); hier bleibt .xlsx
        // bis T-6 bei M-1, und eine .docx, die kein Dokument ist, ergibt M-7 ohne Zustandsaenderung.
        for (String name : List.of("b.xlsx", "C.XLSX")) {
            laden(datei(name, "PK"));

            assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.FORMAT)), sitzung.statusleiste().meldung(),
                    name);
            assertTrue(sitzung.geladeneDatei().isEmpty(), name);
            assertEquals(0, sitzung.dateiStand(), name);
            assertEquals(ScanZustand.KEIN_SCAN, sitzung.scanZustand(), name);
            assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), name);
        }
        for (String name : List.of("a.docx", "C.DOCX")) {
            laden(datei(name, "PK"));

            assertEquals(Texte.ablehnung(new DateiAbgelehnt(Ablehnung.UNGUELTIG)), sitzung.statusleiste().meldung(),
                    name);
            assertTrue(sitzung.geladeneDatei().isEmpty(), name);
            assertEquals(0, sitzung.dateiStand(), name);
            assertEquals(ScanZustand.KEIN_SCAN, sitzung.scanZustand(), name);
            assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), name);
        }
    }

    // ------------------------------------------------------------------ Zurückübersetzen (AK-60 bis AK-64)

    private Path pseudonymisiertGespeichert(String quellText, String name) throws IOException {
        laden(datei("quelle-" + name + ".txt", quellText));
        scannen();
        Path ziel = ordner.resolve(name + ".txt");
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ziel));
        return ziel;
    }

    @Test
    void zurueckuebersetzenErgibtDasOriginalByteGleichUndFragtVorDemSpeichern() throws IOException {
        Path ausgabe = pseudonymisiertGespeichert(TEXT, "ausgabe");
        dialoge.fragen.clear();
        dialoge.oeffnenPfade.add(ausgabe.toString());
        Path ziel = ordner.resolve("zurueck.txt");
        dialoge.speichernPfade.add(ziel.toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertArrayEquals(TEXT.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(ziel), "Roundtrip byte-gleich");
        assertEquals(List.of(Rueckfrage.KLARTEXT_SPEICHERN), dialoge.fragen);
        assertEquals(List.of("rueckuebersetzt.txt"), dialoge.vorschlaege.subList(1, 2));
        assertEquals(TEXT, sitzung.rueckuebersetzung().orElseThrow().text());
        assertTrue(sitzung.statusleiste().meldung().startsWith("Datei gespeichert (3 Stellen zurückübersetzt)"));
    }

    @Test
    void zurueckuebersetzenBrichtBeiAbbrechenDerKlartextRueckfrageOhneDateiAb() throws IOException {
        Path ausgabe = pseudonymisiertGespeichert(TEXT, "ausgabe");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.antworten.put(Rueckfrage.KLARTEXT_SPEICHERN, false);
        int speichernVorher = dialoge.speichernAufrufe;

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertEquals(speichernVorher, dialoge.speichernAufrufe, "kein Speichern-Dialog nach Abbrechen");
        assertTrue(sitzung.statusleiste().meldung().contains(Texte.RUECK_DATEI_NICHT_GESPEICHERT));
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "die Funktion ist wieder frei");
    }

    @Test
    void zielGleichQuelleDerRueckuebersetzungIstM16UndDieQuelleBleibtUnveraendert() throws IOException {
        Path ausgabe = pseudonymisiertGespeichert(TEXT, "ausgabe");
        byte[] vorher = Files.readAllBytes(ausgabe);
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(ausgabe.toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertTrue(sitzung.statusleiste().meldung().contains("Ziel"), sitzung.statusleiste().meldung());
        assertArrayEquals(vorher, Files.readAllBytes(ausgabe), "Vorgabe 5: auch die Rückübersetzungsquelle ist Quelle");
        assertFalse(dialoge.fragen.contains(Rueckfrage.ZIEL_ERSETZEN));
    }

    @Test
    void zielGleichGeladenerDateiNachDerRueckuebersetzungIstM16() throws IOException {
        Path ausgabe = pseudonymisiertGespeichert(TEXT, "ausgabe");
        Path geladen = ordner.resolve("quelle-ausgabe.txt");
        byte[] vorher = Files.readAllBytes(geladen);
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(geladen.toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertTrue(sitzung.statusleiste().meldung().contains("Ziel"));
        assertArrayEquals(vorher, Files.readAllBytes(geladen));
    }

    @Test
    void speichernNachRueckuebersetzungPruefenDasZielGegenBeideQuellen() throws IOException {
        Path ausgabe = pseudonymisiertGespeichert(TEXT, "ausgabe");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.antworten.put(Rueckfrage.KLARTEXT_SPEICHERN, false);
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());
        byte[] vorher = Files.readAllBytes(ausgabe);
        scannen();

        Optional<DateiAuftrag> auftrag = speichernAnfordern(ausgabe);

        assertTrue(auftrag.isEmpty(), "die Quelle der Rückübersetzung ist als Ziel verboten");
        assertTrue(sitzung.statusleiste().meldung().contains("Ziel"));
        assertArrayEquals(vorher, Files.readAllBytes(ausgabe));
    }

    @Test
    void nichtAufloesbarePlatzhalterBleibenStehenUndErscheinenInDerListe() throws IOException {
        pseudonymisiertGespeichert(TEXT, "ausgabe");
        Path fremd = datei("antwort.txt", "Antwort [[EMAIL_1]] und [[EMAIL_9]] fertig");
        dialoge.oeffnenPfade.add(fremd.toString());
        Path ziel = ordner.resolve("antwort-zurueck.txt");
        dialoge.speichernPfade.add(ziel.toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertEquals("Antwort " + MAIL + " und [[EMAIL_9]] fertig", Files.readString(ziel));
        Rueckuebersetzung r = sitzung.rueckuebersetzung().orElseThrow();
        assertEquals(1, r.offen().size());
        assertEquals(2, r.platzhalterGesamt());
    }

    @Test
    void nichtDarstellbarerOriginalwertErgibtM18UndNichtsWirdGeschrieben() throws IOException {
        // Die Eingabedatei trägt einen Wert mit einem Zeichen, das Windows-1252 nicht kennt (Omega, nur markiert).
        String omega = "Omega" + Character.toString(0x3A9) + "wort";
        // "für" ist in Windows-1252 ein einzelnes Byte und kein gueltiges UTF-8: Die Datei gilt dann als Windows-1252.
        laden(datei("quelle.txt", "Der Wert " + omega + " steht hier für alle"));
        scannen();
        sitzung.markierungHinzufuegen(9, 9 + omega.length());
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("ausgabe.txt")));
        // Die pseudonymisierte Fassung wird als Windows-1252-Datei vorgelegt (der Anwender hat sie so gespeichert).
        Path wie1252 = ordner.resolve("antwort.txt");
        Files.write(wie1252, sitzung.textFuerKi().getBytes(Charset.forName("windows-1252")));
        dialoge.oeffnenPfade.add(wie1252.toString());
        dialoge.speichernPfade.add(ordner.resolve("zurueck.txt").toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());

        assertTrue(sitzung.statusleiste().meldung().contains("nicht darstellbar"), sitzung.statusleiste().meldung());
        assertFalse(Files.exists(ordner.resolve("zurueck.txt")));
    }

    @Test
    void zurueckuebersetzenIstOhneEingefroreneZuordnungMitPlatzhalterGesperrt() throws IOException {
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
        assertEquals(Texte.ERST_SCANNEN, sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_ZURUECKUEBERSETZEN));
        assertTrue(sitzung.dateiZurueckuebersetzenAnfordern().isEmpty());
        assertEquals(0, dialoge.oeffnenAufrufe);

        laden(datei("a.txt", "Hallo Welt ohne Fund"));
        scannen();
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("aus.txt")));
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "ohne Platzhalter");
        assertEquals(Texte.KEIN_PLATZHALTER_ZUORDNUNG,
                sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_ZURUECKUEBERSETZEN));
    }

    @Test
    void nachZuruecksetzenUndNeuemScanIstDieRueckuebersetzungDerDateiNichtMehrMoeglich() throws IOException {
        pseudonymisiertGespeichert(TEXT, "ausgabe");
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));

        scannen();
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "neuer Scan hebt es auf");

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("zwei.txt")));
        assertTrue(sitzung.zuruecksetzenAnfordern());
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
    }

    // ------------------------------------------------------------------ CSV (AK-18)

    @Test
    void csvMitTrennzeichenImFundFragtMitDerZahlNachDemAufbau() throws IOException {
        laden(datei("tabelle.csv", "name;wert\nMüller, Hans;1\n"));
        scannen();
        int start = "name;wert\n".length();
        sitzung.markierungHinzufuegen(start, start + "Müller, Hans".length());
        dialoge.antworten.put(Rueckfrage.CSV_AUFBAU, false);

        Optional<DateiAuftrag> auftrag = speichernAnfordern(ordner.resolve("aus.csv"));

        assertTrue(auftrag.isEmpty());
        assertEquals(List.of(1), dialoge.csvZahlen);
        assertEquals(0, dialoge.speichernAufrufe, "die Frage kommt vor dem Zieldialog");
    }

    @Test
    void csvMitJaSpeichertUndTextdateiFragtNie() throws IOException {
        laden(datei("tabelle.csv", "name;wert\nMüller, Hans;1\n"));
        scannen();
        sitzung.markierungHinzufuegen(10, 10 + "Müller, Hans".length());

        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("aus.csv")));

        assertEquals("name;wert\n[[TEXT_1]];1\n", Files.readString(ordner.resolve("aus.csv")));

        DateiDialoge txt = new DateiDialoge();
        Sitzung s2 = Sitzung.standard(new TestZwischenablage(), txt);
        txt.oeffnenPfade.add(datei("t.txt", "name;wert\nMüller, Hans;1\n").toString());
        DateiAttrappen.ausfuehren(s2, s2.dateiOeffnenAnfordern(""));
        Attrappen.scannen(s2, "x");
        s2.markierungHinzufuegen(10, 10 + "Müller, Hans".length());
        txt.speichernPfade.add(ordner.resolve("aus2.txt").toString());
        DateiAttrappen.ausfuehren(s2, s2.dateiSpeichernAnfordern());
        assertEquals(List.of(), txt.csvZahlen);
    }

    // ------------------------------------------------------------------ AK-6: nichts bleibt hängen

    @Test
    void nachZuruecksetzenHaeltDerZustandKeinenVerweisMehrAufDieDatei() throws IOException {
        WeakReference<GeladeneDatei> schwach = ladenMitSchwachemVerweis();
        sitzung.zuruecksetzenAnfordern();

        assertTrue(abgeraeumt(schwach), "die geladene Datei ist nach dem Zurücksetzen nicht mehr erreichbar");
    }

    @Test
    void nachBeendenHaeltDerZustandKeinenVerweisMehrAufDieDatei() throws IOException {
        WeakReference<GeladeneDatei> schwach = ladenMitSchwachemVerweis();
        assertTrue(sitzung.beendenAnfordern());

        assertTrue(abgeraeumt(schwach));
    }

    @Test
    void beimLadenEinerAnderenDateiIstDieAlteNichtMehrErreichbar() throws IOException {
        WeakReference<GeladeneDatei> schwach = ladenMitSchwachemVerweis();
        laden(datei("andere.txt", "Andere " + MAIL2));
        scannen();
        DateiAttrappen.ausfuehren(sitzung, speichernAnfordern(ordner.resolve("fertig.txt")));

        assertTrue(abgeraeumt(schwach));
    }

    private WeakReference<GeladeneDatei> ladenMitSchwachemVerweis() throws IOException {
        laden(datei("a.txt", TEXT));
        scannen();
        return new WeakReference<>(sitzung.geladeneDatei().orElseThrow());
    }

    private static boolean abgeraeumt(WeakReference<GeladeneDatei> schwach) {
        for (int i = 0; i < 20 && schwach.get() != null; i++) {
            System.gc();
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return schwach.get() == null;
    }

    // ------------------------------------------------------------------ Grenzen (Vorgabe 3)

    @Test
    void dieZeichengrenzeDerSitzungIstDieDerDateien() {
        assertEquals(Sitzung.MAX_ZEICHEN, de.skillshield.io.Dateien.MAX_ZEICHEN);
    }

    @Test
    void genauAnDerZeichengrenzeWirdGeladenUndEinsDarueberAbgelehnt() throws IOException {
        String an = "a".repeat(Sitzung.MAX_ZEICHEN);
        laden(datei("grenze.txt", an));
        assertEquals(Sitzung.MAX_ZEICHEN, sitzung.geladeneDatei().orElseThrow().text().length());
        assertTrue(sitzung.scanAnfordern("x").isPresent(), "der Scan der geladenen Datei ist erlaubt");

        Sitzung zwei = Sitzung.standard(new TestZwischenablage(), dialoge);
        dialoge.oeffnenPfade.add(datei("drueber.txt", an + "b").toString());
        DateiAttrappen.ausfuehren(zwei, zwei.dateiOeffnenAnfordern(""));
        assertTrue(zwei.geladeneDatei().isEmpty());
        assertTrue(zwei.statusleiste().meldung().contains("zu lang"));
        assertTrue(zwei.statusleiste().meldung().contains("1.000.000"));
    }

    @Test
    void toStringNenntNurZustandUndZahlen() throws IOException {
        laden(datei("name-" + NAMENSMARKE + ".txt", TEXT));
        scannen();
        DateiAuftrag auftrag = speichernAnfordern(ordner.resolve("aus-" + NAMENSMARKE + ".txt")).orElseThrow();

        String alles = auftrag + " " + sitzung + " " + sitzung.dateibedienung() + " "
                + new DateiErgebnis(null, null, 3, 0) + " " + sitzung.geladeneDatei().orElseThrow();

        assertFalse(alles.contains(NAMENSMARKE));
        assertFalse(alles.contains(MAIL));
        assertFalse(alles.contains(ordner.toString()));
    }
}
