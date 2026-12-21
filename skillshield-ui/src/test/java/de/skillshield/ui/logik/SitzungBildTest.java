package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.Texterkennung;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-screenshots T-11: Laden, Status, Rückfrage, Speichern und Rückübersetzen mit einer Bildquelle über die
 * {@link Sitzung} (AK-4 bis AK-7, AK-44 bis AK-46, AK-48 bis AK-50, N-113), ohne Bildschirm und ohne Dialog. Die
 * Bilder baut der Baukasten von skillshield-io, die Erkennung ist {@link FesteTexterkennung}; die echte
 * Texterkennung wird nie gebraucht. Alle Werte sind erfunden, alle Dateien liegen in {@code @TempDir}.
 */
class SitzungBildTest {

    private static final String MAIL = "anna.beispiel@example.org";
    private static final String TEXT = "Melder " + MAIL + " meldet Fehler im Dienst";
    private static final int WOERTER = 6;
    /** Ein erfundener, von der Erkennung entstellter Wert (Buchstabe O statt Null): AK-49, Grenze G-72. */
    private static final String GELESENER_WERT = "Zebra7O26xq";
    /** Eine Marke im Namen von Datei und Ordner: darf nirgends außer im Anzeigefeld erscheinen (AK-5). */
    private static final String NAMENSMARKE = "bildnamensmarke-qz7";
    private static final long WARTEN_MS = 60_000;
    private static final String TXT_NAME = "ausgabe.txt";
    /**
     * Die drei bekannten Aufrufe der privaten {@code ablegen} in {@code Sitzung}: {@code fuerKiKopieren},
     * {@code textKopieren} und {@code ergebnisKopieren}.
     */
    private static final int AUFRUFE_ABLEGEN = 3;
    private static final String NICHT_GELADEN ="Es wurde nichts geladen.";

    @TempDir
    Path ordner;

    private final DateiDialoge dialoge = new DateiDialoge();

    private Sitzung sitzung(Texterkennung erkennung) {
        return BildSitzungHilfe.sitzung(erkennung, dialoge);
    }

    private Path bild(String name) throws IOException {
        return BildSitzungHilfe.pngDatei(ordner, name);
    }

    private static void scannen(Sitzung s) {
        Attrappen.scannen(s, "ignoriert im Dateimodus");
    }

    /** Lädt ein Bild und scannt; liefert den Pfad der Ausgabe (noch nicht geschrieben). */
    private Path geladenUndGescannt(Sitzung s) throws IOException {
        BildSitzungHilfe.laden(s, dialoge, bild("a.png"));
        scannen(s);
        assertEquals(ScanZustand.GUELTIG, s.scanZustand());
        return ordner.resolve(TXT_NAME);
    }

    // ------------------------------------------------------------------ Laden und Status (AK-4, AK-7, N-113 Nr. 6)

    @Test
    void ladenZeigtDenStatusTexterkennungLaeuftUndDanachDieStatuszeileMitDenZahlen() throws IOException {
        FesteTexterkennung erkennung = FesteTexterkennung.fest(TEXT);
        Sitzung s = sitzung(erkennung);
        dialoge.oeffnenPfade.add(bild("a.png").toString());

        DateiAuftrag auftrag = s.dateiOeffnenAnfordern("").orElseThrow();

        assertEquals("Texterkennung läuft …", s.statusleiste().meldung());
        assertEquals(0, erkennung.aufrufe(), "gelesen wird erst im Hintergrund");
        DateiAttrappen.ausfuehren(s, Optional.of(auftrag));
        assertEquals("Datei geladen: Bild (PNG), 40 × 30 Pixel, " + WOERTER + " Wörter", s.statusleiste().meldung());
        assertEquals(1, erkennung.aufrufe());
        // die Fassade darf vergrößern; die Erkennung bekommt nur Grauwerte, nie einen Pfad
        assertTrue(erkennung.letzteBreite() >= BildSitzungHilfe.BREITE, "Breite");
        assertTrue(erkennung.letzteHoehe() >= BildSitzungHilfe.HOEHE, "Höhe");
        assertEquals(erkennung.letzteBreite() * erkennung.letzteHoehe(), erkennung.letztesGrau().length);
        assertEquals(TEXT, s.geladeneDatei().orElseThrow().text());
        assertTrue(s.dateibericht().orElseThrow().startsWith("Format: Bild (PNG)."), "Bericht nach AK-7");
        assertFalse(s.bedienzustand().istAktiv(Funktion.EINGABE_BEARBEITEN));
        assertEquals(ScanZustand.KEIN_SCAN, s.scanZustand());
    }

    /** bedienung-aufraeumen T-1 (AK-2, AK-4, AK-7, V-2): der Hinweis zur Datei folgt dem Lebenslauf des Berichts. */
    @Test
    void derDateihinweisIstLeerVorLadenWaehrendDesAuftragsNachAblehnungUndNachZuruecksetzen() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        assertTrue(s.dateihinweis().isEmpty(), "vor dem Laden");

        dialoge.oeffnenPfade.add(bild("a.png").toString());
        DateiAuftrag auftrag = s.dateiOeffnenAnfordern("").orElseThrow();
        assertTrue(s.dateihinweis().isEmpty(), "während der Texterkennung");
        DateiAttrappen.ausfuehren(s, Optional.of(auftrag));
        assertEquals(Texte.HINWEIS_DATEI_BILD, s.dateihinweis().orElseThrow(), "mit geladenem Bild");

        assertTrue(s.zuruecksetzenAnfordern());
        assertTrue(s.dateihinweis().isEmpty(), "nach dem Zurücksetzen");

        BildSitzungHilfe.laden(s, dialoge, Files.write(ordner.resolve("kaputt.png"), new byte[] {1, 2, 3}));
        assertTrue(s.geladeneDatei().isEmpty(), "das kaputte Bild wurde abgelehnt");
        assertTrue(s.dateihinweis().isEmpty(), "nach der Ablehnung");
    }

    @Test
    void dieStatusmeldungBeimLadenRichtetSichNachDemFormatDerQuelle() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        for (String name : List.of("a.png", "a.jpg", "a.jpeg", "A.JPG")) {
            assertEquals(Texte.TEXTERKENNUNG_LAEUFT, statusBeimStart(s, name), name);
        }
        assertEquals(Texte.DATEI_WIRD_GELESEN, statusBeimStart(s, "a.pdf"));
        assertEquals(Texte.DATEI_WIRD_GEPRUEFT, statusBeimStart(s, "a.txt"));
        assertEquals(Texte.DATEI_WIRD_GEPRUEFT, statusBeimStart(s, "a.docx"));
    }

    /** Startet den Auftrag für eine Datei mit diesem Namen und bricht ihn gleich ab; liefert den Status beim Start. */
    private String statusBeimStart(Sitzung s, String name) throws IOException {
        dialoge.oeffnenPfade.add(Files.write(ordner.resolve(name), new byte[] {1}).toString());
        DateiAuftrag auftrag = s.dateiOeffnenAnfordern("").orElseThrow();
        String status = s.statusleiste().meldung();
        s.dateiAbgelehnt(auftrag, new DateiAbgelehnt(Ablehnung.UNGUELTIG));
        return status;
    }

    @Test
    void zuruecksetzenVerwirftDieBildDateiDenBerichtUndDieAnzeige() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        geladenUndGescannt(s);

        assertTrue(s.zuruecksetzenAnfordern());

        assertTrue(s.geladeneDatei().isEmpty());
        assertTrue(s.dateibericht().isEmpty());
        assertTrue(s.dateianzeige().isEmpty());
        assertEquals(Texte.BEREIT, s.statusleiste().meldung());
        assertEquals(List.of(Rueckfrage.ZURUECKSETZEN), dialoge.fragen);
    }

    // ------------------------------------------------------------------ Meldungen (AK-5, AK-60)

    private void ablehnungOhneName(Texterkennung erkennung, byte[] bytes, Ablehnung grund) throws IOException {
        Path unter = Files.createDirectory(ordner.resolve("ordner-" + NAMENSMARKE + grund.nummer()));
        Path datei = Files.write(unter.resolve("datei-" + NAMENSMARKE + ".png"), bytes);
        DateiDialoge d = new DateiDialoge();
        Sitzung s = BildSitzungHilfe.sitzung(erkennung, d);
        BildSitzungHilfe.laden(s, d, datei);

        String meldung = s.statusleiste().meldung();
        String m = "M-" + grund.nummer();
        assertEquals(List.of(meldung), d.fehler, m + ": eine Meldung, in Dialog und Statuszeile gleich");
        assertFalse(meldung.contains(NAMENSMARKE) || meldung.contains(ordner.toString()), m);
        assertFalse(meldung.contains(MAIL) || meldung.contains(".png"), m + ": kein Inhalt, keine Endung");
        assertTrue(s.geladeneDatei().isEmpty(), m + ": nichts geladen");
        assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), m + ": die Funktion ist wieder frei");
        assertTrue(s.dateianzeige().isEmpty(), m + ": nichts im Anzeigefeld");
    }

    @Test
    void jedeAblehnungDesBildWegsWirdOhneNamenGemeldetUndLaesstNichtsGeladen() throws IOException {
        FesteTexterkennung masse = FesteTexterkennung.fest(TEXT);
        ablehnungOhneName(masse, BildSitzungHilfe.png(10, 10), Ablehnung.BILDMASSE);
        assertEquals(0, masse.aufrufe(), "M-23 kommt vor der Texterkennung");
        ablehnungOhneName(FesteTexterkennung.fehlt(), BildSitzungHilfe.png(), Ablehnung.TEXTERKENNUNG_FEHLT);
        ablehnungOhneName(FesteTexterkennung.modellFehlt(3), BildSitzungHilfe.png(), Ablehnung.SPRACHMODELL_FEHLT);
        ablehnungOhneName(FesteTexterkennung.mitAnteil(10, 6), BildSitzungHilfe.png(), Ablehnung.NICHT_SICHER_LESBAR);
        ablehnungOhneName(FesteTexterkennung.defekt(), BildSitzungHilfe.png(), Ablehnung.TEXTERKENNUNG_FEHLER);
        ablehnungOhneName(FesteTexterkennung.zuAufwendig(), BildSitzungHilfe.png(), Ablehnung.ZU_AUFWENDIG);
        ablehnungOhneName(FesteTexterkennung.leer(), BildSitzungHilfe.png(), Ablehnung.KEIN_TEXT);
        ablehnungOhneName(FesteTexterkennung.fest(TEXT), new byte[] {1, 2, 3}, Ablehnung.UNGUELTIG);
    }

    @Test
    void dieMeldungenDerBildAblehnungenHabenDieFestenWortlaute() throws IOException {
        Path datei = bild("a.png");
        String[] erwartet = {
            "Die Texterkennung ist nicht verfügbar", "Die Sprachmodelle deu und eng sind",
            "Der Text im Bild ist nicht sicher lesbar: 6 von 10 erkannten Wörtern (60 %) sind unsicher.",
            "Die Texterkennung ist fehlgeschlagen"};
        Texterkennung[] erkennungen = {FesteTexterkennung.fehlt(), FesteTexterkennung.modellFehlt(3),
            FesteTexterkennung.mitAnteil(10, 6), FesteTexterkennung.defekt()};
        for (int i = 0; i < erwartet.length; i++) {
            DateiDialoge d = new DateiDialoge();
            Sitzung s = BildSitzungHilfe.sitzung(erkennungen[i], d);
            BildSitzungHilfe.laden(s, d, datei);
            String meldung = s.statusleiste().meldung();
            assertTrue(meldung.startsWith(erwartet[i]), "Fall " + i);
            assertTrue(meldung.endsWith(NICHT_GELADEN), "Fall " + i);
        }
    }

    // ------------------------------------------------------------------ Rückfrage zuerst (AK-46, D-11, D-28)

    @Test
    void dieRueckfrageTexterkennungKommtVorJederUebrigenRueckfrage() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        Path ziel = geladenUndGescannt(s);
        Files.writeString(ziel, "bestehend");

        BildSitzungHilfe.speichern(s, dialoge, ziel);

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG, Rueckfrage.ZIEL_ERSETZEN), dialoge.fragen);
        assertTrue(dialoge.fragetexte.isEmpty(), "mit dem festen Text der Rückfrage, ohne eigenen Text");
        assertEquals(s.textFuerKi(), Files.readString(ziel, StandardCharsets.UTF_8));
    }

    @Test
    void dieRueckfrageKommtAuchOhneUnsichereWoerterUndVorDerFrageOhneErsetzung() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest("Dienst neu gestartet"));
        Path ziel = geladenUndGescannt(s);
        assertTrue(s.zeilen().isEmpty(), "kein Fund");
        assertTrue(s.dateibericht().orElseThrow().contains("Unsichere Wörter: 0 (0 %)"), "der Bericht ist sicher");

        BildSitzungHilfe.speichern(s, dialoge, ziel);

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG, Rueckfrage.OHNE_ERSETZUNG_SPEICHERN), dialoge.fragen);
        assertEquals("Dienst neu gestartet", Files.readString(ziel, StandardCharsets.UTF_8));
    }

    @Test
    void dieRueckfrageKommtAuchMitUnsicherenWoertern() throws IOException {
        int unsicher = 2;
        FesteTexterkennung erkennung = FesteTexterkennung.mitSicherheiten(TEXT, FesteTexterkennung.UNSICHER,
                FesteTexterkennung.SICHER, FesteTexterkennung.SICHER, FesteTexterkennung.SICHER,
                FesteTexterkennung.SICHER, FesteTexterkennung.UNSICHER);
        Sitzung s = sitzung(erkennung);
        Path ziel = geladenUndGescannt(s);
        assertTrue(s.dateibericht().orElseThrow().contains("Unsichere Wörter: " + unsicher), "zwei unsichere Wörter");

        BildSitzungHilfe.speichern(s, dialoge, ziel);

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG), dialoge.fragen);
        assertTrue(Files.exists(ziel));
    }

    @Test
    void abbrechenBeiDerRueckfrageSchreibtNichtsUndLaesstDenScanGueltig() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        Path ziel = geladenUndGescannt(s);
        String textVorher = s.textFuerKi();
        var zuordnung = s.statusleiste().zuordnung();
        dialoge.antworten.put(Rueckfrage.TEXTERKENNUNG, false);
        dialoge.speichernPfade.add(ziel.toString());

        Optional<DateiAuftrag> auftrag = s.dateiSpeichernAnfordern();

        assertTrue(auftrag.isEmpty(), "Abbrechen und Esc ergeben keinen Auftrag");
        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG), dialoge.fragen, "keine weitere Frage");
        assertEquals(0, dialoge.speichernAufrufe, "kein Zieldialog");
        assertFalse(Files.exists(ziel), "nichts geschrieben");
        assertEquals(ScanZustand.GUELTIG, s.scanZustand());
        assertEquals(textVorher, s.textFuerKi());
        assertEquals(zuordnung, s.statusleiste().zuordnung());
        assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN));
        assertFalse(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nicht eingefroren");
    }

    @Test
    void dieRueckfrageGiltNurFuerBilderUndEinenWegAmDialogVorbeiGibtEsNicht() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        Path txt = Files.writeString(ordner.resolve("q.txt"), "Mail " + MAIL);
        BildSitzungHilfe.laden(s, dialoge, txt);
        scannen(s);
        BildSitzungHilfe.speichern(s, dialoge, ordner.resolve("t.txt"));
        assertFalse(dialoge.fragen.contains(Rueckfrage.TEXTERKENNUNG), "bei einer Textdatei keine Rückfrage");

        // genau eine Stelle baut den Auftrag zum Speichern, und sie liegt hinter der Rückfrage
        List<Path> treffer;
        try (var quellen = Files.walk(Path.of("src", "main", "java"))) {
            treffer = quellen.filter(p -> p.toString().endsWith(".java")).filter(SitzungBildTest::baut).toList();
        }
        assertEquals(1, treffer.size(), "nur die Sitzung erzeugt einen Speicher-Auftrag");
        assertEquals("Sitzung.java", treffer.get(0).getFileName().toString());
    }

    private static boolean baut(Path datei) {
        try {
            return Files.readString(datei, StandardCharsets.UTF_8).contains("DateiAuftrag.speichern(");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ Ausgabe (AK-42, AK-43, AK-44, AK-45)

    @Test
    void dieAusgabeIstGenauBereich3AlsUtf8OhneKennung_derVorschlagNenntNichtsVomQuellnamen() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        Path unter = Files.createDirectory(ordner.resolve("ordner-" + NAMENSMARKE));
        BildSitzungHilfe.laden(s, dialoge, BildSitzungHilfe.pngDatei(unter, "bild-" + NAMENSMARKE + ".png"));
        scannen(s);
        Path ziel = ordner.resolve(TXT_NAME);

        BildSitzungHilfe.speichern(s, dialoge, ziel);

        assertArrayEquals(s.textFuerKi().getBytes(StandardCharsets.UTF_8), Files.readAllBytes(ziel));
        assertNotEquals(TEXT, s.textFuerKi(), "es wurde ersetzt");
        assertFalse(s.textFuerKi().contains(MAIL));
        assertEquals(List.of("pseudonymisiert.txt"), dialoge.vorschlaege);
        assertEquals(List.of(Dateiformat.TXT), dialoge.speichernFormate);
        assertTrue(s.statusleiste().meldung().startsWith("Datei gespeichert (1 Stelle ersetzt)."),
                s.statusleiste().meldung());
        assertFalse(s.statusleiste().meldung().contains(NAMENSMARKE));
        assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "die Zuordnung ist eingefroren");
    }

    @Test
    void einZielMitBildEndungOderGleichDerQuelleWirdMitDerBildFassungVonM16AbgelehntUndNichtGeschrieben()
            throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        Path quelle = bild("a.png");
        BildSitzungHilfe.laden(s, dialoge, quelle);
        scannen(s);
        byte[] vorher = Files.readAllBytes(quelle);

        for (Path ziel : List.of(ordner.resolve("ziel.png"), ordner.resolve("ziel.jpg"), quelle)) {
            dialoge.fehler.clear();
            BildSitzungHilfe.speichern(s, dialoge, ziel);
            assertEquals(1, dialoge.fehler.size(), ziel.getFileName().toString());
            assertTrue(dialoge.fehler.get(0).endsWith("Bei Bildern wird als Textdatei (.txt) gespeichert."),
                    dialoge.fehler.get(0));
        }

        assertFalse(Files.exists(ordner.resolve("ziel.png")) || Files.exists(ordner.resolve("ziel.jpg")));
        assertArrayEquals(vorher, Files.readAllBytes(quelle), "das Original bleibt unverändert (AK-45)");
        assertEquals(ScanZustand.GUELTIG, s.scanZustand());
    }

    // ------------------------------------------------------------------ Rückübersetzen (AK-47 bis AK-50)

    private Path gespeichert(Sitzung s) throws IOException {
        Path ziel = geladenUndGescannt(s);
        BildSitzungHilfe.speichern(s, dialoge, ziel);
        assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN));
        return ziel;
    }

    @Test
    void einBildAlsQuelleDerRueckuebersetzungIstM22OhneErkennungUndOhneZustandsaenderung() throws IOException {
        FesteTexterkennung erkennung = FesteTexterkennung.fest(TEXT);
        Sitzung s = sitzung(erkennung);
        gespeichert(s);
        int aufrufe = erkennung.aufrufe();
        var zuordnung = s.statusleiste().zuordnung();
        String bedienungVorher = s.dateibedienung().toString();
        String m22 = "Eine PDF-Datei oder ein Bild kann nicht zurückübersetzt werden. Bitte die pseudonymisierte "
                + "Textdatei (.txt) wählen.";

        for (String name : List.of("b.png", "b.jpg", "b.jpeg", "B.PNG")) {
            dialoge.fehler.clear();
            dialoge.oeffnenPfade.add(Files.write(ordner.resolve(name), BildSitzungHilfe.png()).toString());

            Optional<DateiAuftrag> auftrag = s.dateiZurueckuebersetzenAnfordern();

            assertTrue(auftrag.isEmpty(), name + ": kein Auftrag");
            assertEquals(m22, s.statusleiste().meldung(), name);
            assertEquals(List.of(m22), dialoge.fehler, name);
        }
        assertEquals(aufrufe, erkennung.aufrufe(), "die Texterkennung wurde nicht aufgerufen");
        assertEquals(zuordnung, s.statusleiste().zuordnung());
        assertEquals(bedienungVorher, s.dateibedienung().toString(), "die Quelle wurde nicht gemerkt");
        assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "der Zustand bleibt");
        assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), "kein Auftrag läuft");
    }

    @Test
    void eineTxtAusEinemBildLaesstSichByteGleichZurueckuebersetzen() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        Path ausgabe = gespeichert(s);
        String original = s.geladeneDatei().orElseThrow().text();
        Path rueck = ordner.resolve("rueck.txt");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());

        DateiAttrappen.ausfuehren(s, s.dateiZurueckuebersetzenAnfordern());

        assertArrayEquals(original.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(rueck));
        assertTrue(dialoge.fragen.contains(Rueckfrage.KLARTEXT_SPEICHERN), "der Klartext-Hinweis bleibt");
        assertEquals(List.of(), dialoge.fehler);
    }

    @Test
    void einVonHandMarkierterFalschGelesenerWertKommtAlsGelesenerWertZurueck_grenzeG72() throws IOException {
        String gelesen = "Zugang mit " + GELESENER_WERT + " ist gesetzt";
        Sitzung s = sitzung(FesteTexterkennung.fest(gelesen));
        BildSitzungHilfe.laden(s, dialoge, bild("a.png"));
        scannen(s);
        int start = gelesen.indexOf(GELESENER_WERT);
        s.markierungHinzufuegen(start, start + GELESENER_WERT.length());
        Path ausgabe = ordner.resolve(TXT_NAME);
        BildSitzungHilfe.speichern(s, dialoge, ausgabe);
        assertFalse(Files.readString(ausgabe, StandardCharsets.UTF_8).contains(GELESENER_WERT));
        Path rueck = ordner.resolve("rueck.txt");
        dialoge.oeffnenPfade.add(ausgabe.toString());
        dialoge.speichernPfade.add(rueck.toString());

        DateiAttrappen.ausfuehren(s, s.dateiZurueckuebersetzenAnfordern());

        assertEquals(gelesen, Files.readString(rueck, StandardCharsets.UTF_8), "der gelesene, nicht der gedruckte");
    }

    @Test
    void nachZuruecksetzenUndNachNeuemScanKannDieTxtAusEinemBildNichtMehrZurueckuebersetztWerden() throws IOException {
        Sitzung s = sitzung(FesteTexterkennung.fest(TEXT));
        gespeichert(s);
        dialoge.antworten.put(Rueckfrage.NEUER_SCAN, true);
        assertTrue(s.scanAnfordern("egal").isPresent());
        assertFalse(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nach dem neuen Scan");

        Sitzung zweite = sitzung(FesteTexterkennung.fest(TEXT));
        gespeichert(zweite);
        assertTrue(zweite.zuruecksetzenAnfordern());
        assertFalse(zweite.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nach dem Zurücksetzen");
        int aufrufe = dialoge.oeffnenAufrufe;
        assertTrue(zweite.dateiZurueckuebersetzenAnfordern().isEmpty());
        assertEquals(aufrufe, dialoge.oeffnenAufrufe, "kein Auswahldialog bei gesperrter Funktion");
    }

    // ------------------------------------------------------------------ Zweites Laden (N-113 Nr. 7, N-102)

    private static Thread hintergrund(DateiAuftrag auftrag, AtomicReference<DateiErgebnis> ergebnis) {
        Thread faden = new Thread(() -> {
            try {
                ergebnis.set(auftrag.ausfuehren());
            } catch (DateiAbgelehnt e) {
                ergebnis.set(null);
            }
        });
        faden.setDaemon(true);
        return faden;
    }

    @Test
    void waehrendEinBildAuftragLaeuftStartetDateiLadenKeinenZweitenAuftrag() throws Exception {
        FesteTexterkennung erkennung = FesteTexterkennung.haengend(TEXT);
        try {
            zweitesLadenWaehrendAuftrag(erkennung);
        } finally {
            erkennung.freigeben(); // eine frühe Assertion darf den hängenden Faden nicht festhalten
        }
    }

    private void zweitesLadenWaehrendAuftrag(FesteTexterkennung erkennung) throws Exception {
        Sitzung s = sitzung(erkennung);
        Path zweites = bild("zweites.png");
        dialoge.oeffnenPfade.add(bild("erstes.png").toString());
        DateiAuftrag auftrag = s.dateiOeffnenAnfordern("").orElseThrow();
        AtomicReference<DateiErgebnis> ergebnis = new AtomicReference<>();
        Thread faden = hintergrund(auftrag, ergebnis);
        faden.start();
        assertTrue(erkennung.warteAufBeginn(WARTEN_MS), "die Erkennung läuft");

        // während der Erkennung: gesperrt, mit Sperrgrund, kein Dialog, kein zweiter Auftrag
        assertFalse(s.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN));
        assertEquals(Texte.DATEI_ARBEIT_LAEUFT, s.bedienzustand().sperrgrund().get(Funktion.DATEI_OEFFNEN));
        int dialogAufrufe = dialoge.oeffnenAufrufe;
        dialoge.oeffnenPfade.add(zweites.toString());
        assertTrue(s.dateiOeffnenAnfordern("").isEmpty(), "kein zweiter Auftrag");
        assertEquals(dialogAufrufe, dialoge.oeffnenAufrufe, "nicht einmal der Auswahldialog");
        assertEquals(1, erkennung.aufrufe(), "nur eine Erkennung gleichzeitig");
        assertFalse(s.beendenAnfordern(), "auch Beenden ist während der Dateiarbeit gesperrt");

        erkennung.freigeben();
        faden.join(WARTEN_MS);
        assertFalse(faden.isAlive());
        assertNotNull(ergebnis.get(), "der Auftrag lieferte ein Ergebnis");
        assertFalse(s.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), "bis zur Übernahme bleibt es gesperrt");

        // ein später Rückruf eines anderen (abgelösten) Auftrags wird nicht übernommen
        DateiAuftrag fremd = DateiAuftrag.laden(Dateiquelle.aus(zweites.toString()), erkennung);
        long stand = s.dateiStand();
        assertTrue(s.dateiAbgeschlossen(fremd, ergebnis.get()).isEmpty());
        assertEquals(stand, s.dateiStand());
        assertTrue(s.geladeneDatei().isEmpty(), "das Ergebnis des fremden Rückrufs ist nicht übernommen");
        assertFalse(s.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN), "der laufende Auftrag bleibt der laufende");

        // der eigene Rückruf wird übernommen; danach ist die Funktion wieder frei
        s.dateiAbgeschlossen(auftrag, ergebnis.get());
        assertTrue(s.geladeneDatei().isPresent());
        assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN));

        // und ein zweiter Rückruf desselben Auftrags ändert nichts mehr
        long standNachher = s.dateiStand();
        String meldung = s.statusleiste().meldung();
        s.dateiAbgeschlossen(auftrag, ergebnis.get());
        s.dateiAbgelehnt(auftrag, new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLER));
        assertEquals(standNachher, s.dateiStand());
        assertEquals(meldung, s.statusleiste().meldung());
        assertTrue(dialoge.fehler.isEmpty());
    }

    // ------------------------------------------------------------------ Für KI kopieren (D-11, S-7, Durchlauf 2)

    private final Attrappen.TestZwischenablage ablage = new Attrappen.TestZwischenablage();

    private Sitzung bildMitScan() throws IOException {
        Sitzung s = BildSitzungHilfe.sitzung(FesteTexterkennung.fest(TEXT), dialoge, ablage);
        BildSitzungHilfe.laden(s, dialoge, bild("a.png"));
        scannen(s);
        return s;
    }

    @Test
    void beimKopierenEinesBildesKommtDieRueckfrageTexterkennungZuerstUndJaKopiert() throws IOException {
        Sitzung s = bildMitScan();

        s.fuerKiKopieren();

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG), dialoge.fragen);
        assertEquals(List.of(s.textFuerKi()), ablage.gesetzt);
        assertTrue(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "die Zuordnung ist eingefroren");
    }

    @Test
    void beimKopierenOhneAngewaehlteFundeKommtTexterkennungVorUnveraendertKopieren() throws IOException {
        Sitzung s = bildMitScan();
        for (int i = 0; i < s.zeilen().size(); i++) {
            s.anwaehlen(i, false);
        }

        s.fuerKiKopieren();

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG, Rueckfrage.UNVERAENDERT_KOPIEREN), dialoge.fragen);
        assertEquals(List.of(TEXT), ablage.gesetzt);
    }

    @Test
    void abbrechenBeimKopierenEinesBildesLaesstDieZwischenablageUnberuehrtUndFriertNichtsEin() throws IOException {
        Sitzung s = bildMitScan();
        String meldung = s.statusleiste().meldung();
        dialoge.antworten.put(Rueckfrage.TEXTERKENNUNG, false);

        s.fuerKiKopieren();

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG), dialoge.fragen, "keine weitere Frage");
        assertTrue(ablage.gesetzt.isEmpty());
        assertEquals(0, ablage.zugriffe, "kein Zugriff auf die Zwischenablage");
        assertFalse(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nichts eingefroren");
        assertEquals(ScanZustand.GUELTIG, s.scanZustand());
        assertEquals(meldung, s.statusleiste().meldung());
    }

    @Test
    void wirdDerScanWaehrendDerRueckfrageTexterkennungUngueltigWirdNichtKopiert() throws IOException {
        Sitzung s = bildMitScan();
        dialoge.beiFrage = s::eingabeGeaendert;

        s.fuerKiKopieren();

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG), dialoge.fragen, "nur die Frage zum Bild, Funde angewählt");
        assertTrue(ablage.gesetzt.isEmpty());
        assertEquals(0, ablage.zugriffe, "kein Zugriff auf die Zwischenablage");
        assertNotEquals(ScanZustand.GUELTIG, s.scanZustand(), "der Scan wurde während der Frage ungültig");
        assertFalse(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nichts eingefroren");
    }

    @Test
    void aendertSichDerTextFuerDieKiWaehrendDerRueckfrageTexterkennungWirdNichtKopiert() throws IOException {
        Sitzung s = bildMitScan();
        String vorher = s.textFuerKi();
        dialoge.beiFrage = () -> s.anwaehlen(0, false);

        s.fuerKiKopieren();

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG), dialoge.fragen);
        assertNotEquals(vorher, s.textFuerKi(), "der Text für die KI hat sich während der Frage geändert");
        assertEquals(ScanZustand.GUELTIG, s.scanZustand(), "der Scan bleibt gültig, nur der Text ist ein anderer");
        assertTrue(ablage.gesetzt.isEmpty(), "der gefragte Text wird nicht kopiert");
        assertEquals(0, ablage.zugriffe, "kein Zugriff auf die Zwischenablage");
        assertFalse(s.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nichts eingefroren");
    }

    @Test
    void beiTextdateiOfficePdfUndOhneDateiGibtEsBeimKopierenKeineRueckfrageTexterkennung() throws IOException {
        Sitzung ohne = BildSitzungHilfe.sitzung(FesteTexterkennung.fest(TEXT), dialoge, ablage);
        Attrappen.scannen(ohne, "Mail " + MAIL);
        ohne.fuerKiKopieren();
        assertEquals(1, ablage.gesetzt.size(), "ohne Datei wird kopiert");
        // Office und PDF laden nur über ihre Baukästen; ihre Pfade laufen durch dieselbe Bedingung (istBild)
        for (String name : List.of("t.txt", "t.csv")) {
            Sitzung s = BildSitzungHilfe.sitzung(FesteTexterkennung.fest(TEXT), dialoge, ablage);
            BildSitzungHilfe.laden(s, dialoge, Files.writeString(ordner.resolve(name), "Mail " + MAIL));
            scannen(s);
            s.fuerKiKopieren();
        }
        assertFalse(dialoge.fragen.contains(Rueckfrage.TEXTERKENNUNG), "bei keinem anderen Format");
        assertEquals(3, ablage.gesetzt.size(), "ohne Datei, txt und csv");
    }

    // ------------------------------------------------------------------ G-125 (T-14, N-121)

    @Test
    void bekannteGrenzeG125_strgCAufMarkiertemTextKopiertOhneRueckfrage_auchBeiBildern_FuerKiKopierenFragt()
            throws IOException {
        Sitzung s = bildMitScan();
        String ausschnitt = MAIL;
        assertTrue(TEXT.contains(ausschnitt), "Vorbedingung: der markierte Ausschnitt steht im Originaltext");

        assertTrue(s.textKopieren(ausschnitt), "das Kopieren des markierten Ausschnitts gelingt");

        assertEquals(List.of(ausschnitt), ablage.gesetzt, "der markierte Originaltext liegt in der Zwischenablage");
        assertEquals(List.of(), dialoge.fragen, "G-125: ohne Rueckfrage, auch bei einem Bild");
        // Gegenprobe: der Weg fuer die Weitergabe, "Fuer KI kopieren", fragt bei einem Bild immer
        s.fuerKiKopieren();
        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG), dialoge.fragen, "Fuer KI kopieren fragt");
        assertEquals(List.of(ausschnitt, s.textFuerKi()), ablage.gesetzt);
        assertFalse(s.textFuerKi().contains(ausschnitt), "dort steht der Wert nicht mehr im Klartext");
    }

    // ------------------------------------------------------------------ Bild-Fassungen über die Sitzung

    @Test
    void dieBildFassungenVonM3M4M7UndM16KommenUeberDieSitzung() throws IOException {
        DateiDialoge d = new DateiDialoge();
        Sitzung s = BildSitzungHilfe.sitzung(FesteTexterkennung.leer(), d);
        BildSitzungHilfe.laden(s, d, bild("leer.png"));
        assertEquals("Die Bilddatei ist leer oder im Bild wurde kein Text erkannt: kein Text zum Prüfen.",
                s.statusleiste().meldung(), "M-3");

        BildSitzungHilfe.laden(s, d, Files.write(ordner.resolve("kaputt.png"), new byte[] {1, 2, 3}));
        assertTrue(s.statusleiste().meldung().endsWith("Bitte das Bild neu als PNG speichern."), "M-7");

        int zehnMiB = 10 * 1024 * 1024;
        BildSitzungHilfe.laden(s, d, Files.write(ordner.resolve("gross.png"), new byte[zehnMiB + 1]));
        assertEquals("Die Bilddatei ist zu groß (höchstens 10 MiB). Bitte nur den nötigen Ausschnitt aufnehmen oder "
                + "das Bild verkleinern.", s.statusleiste().meldung(), "M-4");

        Sitzung t = sitzung(FesteTexterkennung.fest(TEXT));
        Path ziel = geladenUndGescannt(t);
        dialoge.speichernPfade.add(ordner.resolve("x.png").toString());
        t.dateiSpeichernAnfordern();
        assertTrue(t.statusleiste().meldung().endsWith("Bei Bildern wird als Textdatei (.txt) gespeichert."), "M-16");
        assertFalse(Files.exists(ziel));
    }

    // ------------------------------------------------------------------ Wächter: Ausgabewege (S-7)

    /** Die Quelltexte aller Hauptquellen von ui, Schlüssel ist der Dateiname. */
    private static java.util.Map<String, String> hauptquellen() throws IOException {
        java.util.Map<String, String> quellen = new java.util.TreeMap<>();
        try (var s = Files.walk(Path.of("src", "main", "java"))) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                quellen.put(p.getFileName().toString(), Files.readString(p, StandardCharsets.UTF_8));
            }
        }
        return quellen;
    }

    private static int zaehle(String text, String muster) {
        return text.split(java.util.regex.Pattern.quote(muster), -1).length - 1;
    }

    /**
     * Bekannte Wege des Textes aus der Sitzung: in Sitzung genau drei Aufrufe der privaten {@code ablegen}
     * ({@code fuerKiKopieren} hinter der Rückfrage, {@code textKopieren} für Klartext aus Eingabe und Antwort,
     * {@code ergebnisKopieren} für die Rückübersetzung), ein Speicher-Auftrag hinter der Rückfrage.
     * Beschreibt jede Abweichung vom bekannten Satz der Ausgabestellen; leer, wenn alles bekannt und gesichert. */
    static List<String> ungesicherteStellen(java.util.Map<String, String> quellen) {
        List<String> fehler = new java.util.ArrayList<>();
        for (var e : quellen.entrySet()) {
            String name = e.getKey();
            String t = e.getValue();
            int setze = zaehle(t, ".setzeText(");
            int contents = zaehle(t, ".setContents(");
            int ablegenRegel = zaehle(t, "zwischenablage.ablegen(");
            int speichern = zaehle(t, "DateiAuftrag.speichern(");
            int privat = t.split("(?<![.\\w])ablegen\\(", -1).length - 1 - zaehle(t, "boolean ablegen(");
            if (setze != (name.equals("ZwischenablageRegel.java") ? 1 : 0)
                    || contents != (name.equals("AwtZwischenablage.java") ? 1 : 0)
                    || ablegenRegel != (name.equals("Sitzung.java") ? 1 : 0)
                    || speichern != (name.equals("Sitzung.java") ? 1 : 0)
                    || name.equals("Sitzung.java") && privat != AUFRUFE_ABLEGEN) {
                fehler.add(name + ": unbekannte Ausgabestelle");
            }
        }
        String sitzung = quellen.getOrDefault("Sitzung.java", "");
        if (!vorher(sitzung, "public void fuerKiKopieren()", "Rueckfrage.TEXTERKENNUNG",
                "Rueckfrage.UNVERAENDERT_KOPIEREN")) {
            fehler.add("fuerKiKopieren: Rückfrage Texterkennung nicht zuerst");
        }
        if (!vorher(sitzung, "dateiSpeichernAnfordern() {", "Rueckfrage.TEXTERKENNUNG", "DateiAuftrag.speichern(")) {
            fehler.add("dateiSpeichernAnfordern: Rückfrage Texterkennung nicht vor dem Auftrag");
        }
        return fehler;
    }

    /** {@code erstes} steht in der Methode ab {@code kopf} vor {@code zweites}. */
    private static boolean vorher(String quelle, String kopf, String erstes, String zweites) {
        int start = quelle.indexOf(kopf);
        int a = start < 0 ? -1 : quelle.indexOf(erstes, start);
        int b = start < 0 ? -1 : quelle.indexOf(zweites, start);
        return a >= 0 && b >= 0 && a < b;
    }

    @Test
    void jedeAusgabestelleDerHauptquellenIstBekanntUndBeiBildernHinterDerRueckfrage() throws IOException {
        assertEquals(List.of(), ungesicherteStellen(hauptquellen()));
    }

    @Test
    void selbsttest_eineNeueUngesicherteAusgabestelleSchlaegtAn() throws IOException {
        java.util.Map<String, String> quellen = new java.util.TreeMap<>(hauptquellen());
        quellen.put("Neu.java", "class Neu { void x() { zwischenablage.ablegen(t); } }");
        assertFalse(ungesicherteStellen(quellen).isEmpty(), "neue Stelle");
        java.util.Map<String, String> speicher = new java.util.TreeMap<>(hauptquellen());
        speicher.put("Neu.java", "class Neu { void x() { DateiAuftrag.speichern(a); } }");
        assertFalse(ungesicherteStellen(speicher).isEmpty(), "neuer Speicher-Auftrag");
        java.util.Map<String, String> ohneFrage = new java.util.TreeMap<>(hauptquellen());
        ohneFrage.put("Sitzung.java", ohneFrage.get("Sitzung.java").replace("Rueckfrage.TEXTERKENNUNG", "X"));
        assertFalse(ungesicherteStellen(ohneFrage).isEmpty(), "Rückfrage fehlt");
        assertTrue(vorher("m() { A; B; }", "m() {", "A", "B"));
        assertFalse(vorher("m() { B; A; }", "m() {", "A", "B"), "Reihenfolge vertauscht");
        assertFalse(vorher("m() { B; }", "m() {", "A", "B"), "erste Stelle fehlt");
    }
}
