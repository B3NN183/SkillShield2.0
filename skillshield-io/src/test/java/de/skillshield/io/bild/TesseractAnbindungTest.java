package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import de.skillshield.io.Texterkennung;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [L] Die Anbindung der Texterkennung ohne die echte Bibliothek (datei-import-screenshots T-8; AK-16, AK-30 bis AK-32,
 * N-15, N-74 Nr. 2): Ort fehlt, Unsinn statt Programmbibliothek, Modelle fehlen, Ablauf und Fehlerwege mit einer
 * Attrappe der C-Schnittstelle. Der Ort entsteht unter {@code @TempDir}, {@code jnidispatch.dll} kommt als Kopie unter
 * {@code target}. Testdaten sind erfunden.
 */
class TesseractAnbindungTest {

    private static final int BREITE = 8;
    private static final int HOEHE = 5;
    private static final long EINE_MINUTE = 60_000_000_000L;
    private static final long FUENF_SEKUNDEN = 5_000_000_000L;
    private static final long DREISSIG_MILLIS = 30_000_000L;
    private static final long WARTEZEIT_MS = 150L;
    private static final String TSV = tsvZeile("1", "1", "96.5", "Hallo") + tsvZeile("1", "2", "42", "Welt")
            + tsvZeile("2", "1", "60", "Zeile");
    private static final List<String> NORMALER_ABLAUF = List.of("Create", "SetVariable:debug_file=NUL", "Init4",
            "GetLoadedLanguages", "DeleteTextArray", "SetPageSegMode:4", "SetImage", "SetSourceResolution:150",
            "MonitorCreate", "MonitorSetDeadline", "Recognize", "GetUTF8Text", "DeleteText", "GetTsvText",
            "DeleteText", "MonitorDelete", "End", "Delete");

    /** Eine Wortzeile der TSV-Ausgabe (Stufe 5, Block, Absatz 1) mit Zeile, Wort, Sicherheit und Text. */
    private static String tsvZeile(String zeile, String wort, String sicherheit, String text) {
        return String.join("\t", "5", "1", "1", "1", zeile, wort, "0", "0", "5", "5", sicherheit, text) + "\n";
    }

    @TempDir
    Path ort;

    private final TessAttrappe tess = new TessAttrappe();

    @BeforeAll
    static void jnaEinstellen() throws IOException {
        JnaTestOrt.ordner();
    }

    @AfterEach
    void aufraeumen() {
        tess.schliessen();
    }

    private static byte[] bild() {
        byte[] b = new byte[BREITE * HOEHE];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) (i * 7);
        }
        return b;
    }

    private TesseractAnbindung anbindung(OrtTestHilfe.Abfrage abfrage) throws IOException {
        OrtTestHilfe.ortAnlegen(ort);
        return new TesseractAnbindung(new OrtPruefung(ort, JnaTestOrt.ordner(), abfrage));
    }

    private static DateiAbgelehnt abgelehnt(Texterkennung t, byte[] grau, int breite, int hoehe, long frist) {
        return assertThrows(DateiAbgelehnt.class, () -> t.erkennen(grau, breite, hoehe, frist));
    }

    private DateiAbgelehnt lauf(long frist) {
        return assertThrows(DateiAbgelehnt.class, () -> TesseractAnbindung.Nativ.lauf(tess, "modelle", bild(), BREITE,
                HOEHE, Frist.ab(frist)));
    }

    private Texterkennung.Ergebnis lauf() throws DateiAbgelehnt {
        return TesseractAnbindung.Nativ.lauf(tess, "modelle", bild(), BREITE, HOEHE, Frist.ab(EINE_MINUTE));
    }

    private void assertFreigegeben() {
        assertEquals(0, tess.offeneTexte, "jeder abgerufene Text wurde freigegeben");
        List<String> a = tess.aufrufe;
        assertEquals(tess.erzeugt, a.stream().filter("Delete"::equals).count(), "jedes Handle wurde geloescht");
        assertEquals(tess.erzeugt, a.stream().filter("End"::equals).count(), "jedes Handle wurde beendet");
    }

    // ------------------------------------------------------------------------------------ Ort und Bibliothek

    @Test
    void fehlenderOrt_istM24_ohneAbsturzUndOhneSpur() throws IOException {
        Path leer = Files.createDirectory(ort.resolve("leer"));
        TesseractAnbindung t = new TesseractAnbindung(new OrtPruefung(leer, leer, new OrtTestHilfe.Abfrage()));
        DateiAbgelehnt e = abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE);
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund());
        assertEquals(0, e.zahl());
        assertEquals("TEXTERKENNUNG_FEHLT", e.getMessage(), "kein Pfad, kein Ausnahmetext");
        try (Stream<Path> s = Files.list(leer)) {
            assertEquals(0, s.count(), "nichts angelegt, nichts entpackt");
        }
    }

    @Test
    void fehlendeJnidispatch_istM24_undEsEntstehtKeineDatei() throws IOException {
        Path jna = Files.createDirectory(ort.resolve("jna-leer"));
        OrtTestHilfe.ortAnlegen(ort.resolve("ort"));
        TesseractAnbindung t = new TesseractAnbindung(new OrtPruefung(ort.resolve("ort"), jna,
                new OrtTestHilfe.Abfrage()));
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE).grund());
        try (Stream<Path> s = Files.list(jna)) {
            assertEquals(0, s.count());
        }
    }

    @Test
    void unsinnStattProgrammbibliothek_istM24_dieJvmLaeuftWeiter() throws IOException {
        TesseractAnbindung t = anbindung(new OrtTestHilfe.Abfrage());
        for (int i = 0; i < 2; i++) {
            DateiAbgelehnt e = abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE);
            assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund(), "auch beim zweiten Versuch");
        }
    }

    @Test
    void nachBehebungWirdBeimNaechstenBildNeuGeprueft_keinFehlerWirdGemerkt() throws IOException {
        TesseractAnbindung t = anbindung(new OrtTestHilfe.Abfrage());
        Files.delete(ort.resolve("tessdata").resolve("deu.traineddata"));
        DateiAbgelehnt erster = abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, erster.grund());
        assertEquals(SprachPruefung.DEU, erster.zahl());
        Files.delete(ort.resolve("libtesseract-5.dll"));
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE).grund(),
                "jetzt zuerst die Programmbibliothek");
        Files.write(ort.resolve("libtesseract-5.dll"), new byte[] {1});
        Files.write(ort.resolve("tessdata").resolve("deu.traineddata"), new byte[] {1});
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE).grund(),
                "behoben bis auf die Datei, die nur Unsinn ist: wieder nur M-24");
    }

    @Test
    void fehlendeModelle_nennenDasBetroffene_vorDemLaden() throws IOException {
        TesseractAnbindung t = anbindung(new OrtTestHilfe.Abfrage());
        Files.delete(ort.resolve("tessdata").resolve("eng.traineddata"));
        DateiAbgelehnt e = abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, e.grund());
        assertEquals(SprachPruefung.ENG, e.zahl());
    }

    @Test
    void leeresModell_istM25_leereProgrammbibliothek_istM24() throws IOException {
        TesseractAnbindung t = anbindung(new OrtTestHilfe.Abfrage());
        Files.write(ort.resolve("tessdata").resolve("deu.traineddata"), new byte[0]);
        DateiAbgelehnt modell = abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, modell.grund());
        assertEquals(SprachPruefung.DEU, modell.zahl());
        Files.write(ort.resolve("libtesseract-5.dll"), new byte[0]);
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE).grund());
    }

    @Test
    void nichtBestimmbarerOrt_istM24_ohneAnfrageAnDasDateisystem() {
        OrtTestHilfe.Abfrage abfrage = new OrtTestHilfe.Abfrage();
        TesseractAnbindung t = new TesseractAnbindung(new OrtPruefung(null, null, abfrage));
        DateiAbgelehnt e = abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE);
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund());
        assertEquals("TEXTERKENNUNG_FEHLT", e.getMessage(), "kein Pfad, kein Ausnahmetext");
        assertEquals(0, abfrage.anfragen, "ohne Ort gibt es nichts abzufragen");
    }

    // ------------------------------------------------------------------------------------ Modellpfad in ANSI

    @Test
    void modellPfad_inDerAnsiCodepage_mitUmlautenUndNullbyteAmEnde() throws DateiAbgelehnt {
        java.nio.charset.Charset ansi = java.nio.charset.Charset.forName("windows-1252");
        byte[] b = TesseractAnbindung.Nativ.modellPfad("C:\\Test Ordner (\u00e4\u00f6\u00fc)\\tessdata", ansi);
        byte[] soll = {'C', ':', '\\', 'T', 'e', 's', 't', ' ', 'O', 'r', 'd', 'n', 'e', 'r', ' ', '(', (byte) 0xE4,
            (byte) 0xF6, (byte) 0xFC, ')', '\\', 't', 'e', 's', 's', 'd', 'a', 't', 'a', 0};
        assertArrayEquals(soll, b, "ein Byte je Umlaut, nicht die zwei Bytes von UTF-8");
    }

    @Test
    void modellPfad_ohneUmlaute_istInAnsiUndUtf8Gleich() throws DateiAbgelehnt {
        String pfad = "C:\\Programm\\texterkennung\\tessdata";
        assertArrayEquals(TesseractAnbindung.Nativ.modellPfad(pfad, java.nio.charset.StandardCharsets.UTF_8),
                TesseractAnbindung.Nativ.modellPfad(pfad, java.nio.charset.Charset.forName("windows-1252")));
    }

    @Test
    void modellPfad_mitNichtDarstellbaremZeichen_istM25ImGanzen_nieErsetzt() {
        java.nio.charset.Charset ansi = java.nio.charset.Charset.forName("windows-1252");
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> TesseractAnbindung.Nativ.modellPfad("C:\\\u0416\\tessdata", ansi));
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, e.grund());
        assertEquals(SprachPruefung.BEIDE, e.zahl());
        assertEquals("SPRACHMODELL_FEHLT", e.getMessage(), "kein Pfad in der Meldung");
    }

    @Test
    void initialisieren_uebergibtDenModellordnerInAnsi() throws DateiAbgelehnt {
        String ordner = "C:\\Test Ordner (\u00e4)\\tessdata";
        TesseractAnbindung.Nativ.lauf(tess, ordner, bild(), BREITE, HOEHE, Frist.ab(EINE_MINUTE));
        byte[] erwartet = TesseractAnbindung.Nativ.modellPfad(ordner, TesseractAnbindung.Nativ.ANSI);
        assertEquals(1, tess.initOrdner.size());
        assertArrayEquals(erwartet, tess.initOrdner.get(0), "die Attrappe sieht die Bytes der ANSI-Codepage");
        assertTrue(Arrays.toString(tess.initOrdner.get(0)).contains("-28"), "ein Byte 0xE4 fuer das ae, nicht UTF-8");
    }

    // ------------------------------------------------------------------------------------ Eingabe und Frist

    @Test
    void unbrauchbareEingabe_istM27() throws IOException {
        TesseractAnbindung t = anbindung(new OrtTestHilfe.Abfrage());
        for (int[] masse : new int[][] {{0, HOEHE}, {BREITE, 0}, {-BREITE, -HOEHE}, {BREITE + 1, HOEHE},
            {BREITE, HOEHE - 1}, {Integer.MAX_VALUE, Integer.MAX_VALUE}}) {
            assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER,
                    abgelehnt(t, bild(), masse[0], masse[1], EINE_MINUTE).grund());
        }
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, abgelehnt(t, null, BREITE, HOEHE, EINE_MINUTE).grund());
    }

    @Test
    void abgelaufeneFrist_istM21_vorJederPruefungDesOrtes() throws IOException {
        Path leer = Files.createDirectory(ort.resolve("leer"));
        TesseractAnbindung t = new TesseractAnbindung(new OrtPruefung(leer, leer, new OrtTestHilfe.Abfrage()));
        assertEquals(Ablehnung.ZU_AUFWENDIG, abgelehnt(t, bild(), BREITE, HOEHE, 0L).grund());
        assertEquals(Ablehnung.ZU_AUFWENDIG, abgelehnt(t, bild(), BREITE, HOEHE, -1L).grund());
    }

    // ------------------------------------------------------------------------------------ Ablauf mit Attrappe

    @Test
    void normalerAblauf_hatDieReihenfolgeVonN15_unddasBildBleibtUnveraendert() throws DateiAbgelehnt {
        byte[] eingabe = bild();
        byte[] kopie = eingabe.clone();
        Texterkennung.Ergebnis e = TesseractAnbindung.Nativ.lauf(tess, "modelle", eingabe, BREITE, HOEHE,
                Frist.ab(EINE_MINUTE));
        assertEquals(NORMALER_ABLAUF, tess.aufrufe);
        assertEquals("Beispieltext", e.text());
        assertArrayEquals(kopie, eingabe, "das uebergebene Feld bleibt unveraendert (N-74 Nr. 2)");
        assertArrayEquals(kopie, tess.bildInhalt, "die Grauwerte kommen unveraendert in der Bibliothek an");
        assertEquals(List.of(BREITE, HOEHE, 1, BREITE), tess.bildMasse, "ein Byte je Pixel, Zeilenlaenge = Breite");
        assertEquals(List.of("deu+eng"), tess.initSprachen, "genau deu+eng (AK-16)");
        assertFreigegeben();
    }

    @Test
    void dieWoerterKommenAusDerTsvAusgabe() throws DateiAbgelehnt {
        tess.tsv = TSV;
        Texterkennung.Ergebnis e = lauf();
        assertArrayEquals(new int[] {96, 42, 60}, e.wortSicherheit());
        assertArrayEquals(new int[] {0, 0, 1}, e.wortZeile());
    }

    @Test
    void dieFristGehtAlsRestInMillisekundenAnDieBibliothek() throws DateiAbgelehnt {
        TesseractAnbindung.Nativ.lauf(tess, "modelle", bild(), BREITE, HOEHE, Frist.ab(FUENF_SEKUNDEN));
        int ms = tess.fristenMs.get(0);
        assertTrue(ms > 4_000 && ms <= 5_000, "Rest der Frist in ms: " + ms);
    }

    @Test
    void eineSehrLangeFristWirdAufDenGroesstenIntBegrenzt_eineKurzeAufMindestensEineMillisekunde() {
        assertEquals(Integer.MAX_VALUE, TesseractAnbindung.Nativ.restMillis(Frist.ab(Long.MAX_VALUE)));
        assertEquals(1, TesseractAnbindung.Nativ.restMillis(Frist.ab(0L)));
    }

    @Test
    void erkennenCodeUngleichNull_istM21_undDerTeiltextWirdNieAbgerufen() {
        tess.erkennenCode = -1;
        DateiAbgelehnt e = lauf(EINE_MINUTE);
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertEquals(0, tess.abgerufeneTexte);
        assertFalse(tess.aufrufe.contains("GetUTF8Text"));
        assertFalse(tess.aufrufe.contains("GetTsvText"));
        assertEquals(List.of("MonitorDelete", "End", "Delete"), tess.aufrufe.subList(tess.aufrufe.size() - 3,
                tess.aufrufe.size()));
        assertFreigegeben();
    }

    @Test
    void frist_dieWaehrendDerErkennungAblaeuft_istM21_ohneText() {
        tess.schlafMs = WARTEZEIT_MS;
        DateiAbgelehnt e = lauf(DREISSIG_MILLIS);
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertEquals(0, tess.abgerufeneTexte, "kein Text nach abgelaufener Frist");
        assertFreigegeben();
    }

    @Test
    void fristSchonVorDemStartAbgelaufen_istM21_ohneDieBibliothekAnzufassen() {
        DateiAbgelehnt e = lauf(0L);
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertEquals(List.of(), tess.aufrufe, "bei abgelaufener Frist wird die Bibliothek nicht mehr angefasst");
    }

    // ------------------------------------------------------------------------------------ Modelle (M-25)

    @Test
    void initFehler_nenntDieFehlendeSpracheEinzeln() {
        tess.initGemeinsam = -1;
        tess.initEinzeln.put("deu", -1);
        DateiAbgelehnt e = lauf(EINE_MINUTE);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, e.grund());
        assertEquals(SprachPruefung.DEU, e.zahl());
        assertEquals(List.of("deu+eng", "deu", "eng"), tess.initSprachen, "nie mit einer Sprache weiter");
        assertFalse(tess.aufrufe.contains("Recognize"));
        assertFreigegeben();
    }

    @Test
    void initFehler_mitDefektemEnglisch_nenntEng() {
        tess.initGemeinsam = -1;
        tess.initEinzeln.put("eng", -1);
        DateiAbgelehnt e = lauf(EINE_MINUTE);
        assertEquals(SprachPruefung.ENG, e.zahl());
    }

    @Test
    void initFehler_beiderModelle_nenntBeide() {
        tess.initGemeinsam = -1;
        tess.initEinzeln.put("deu", -1);
        tess.initEinzeln.put("eng", -1);
        assertEquals(SprachPruefung.BEIDE, lauf(EINE_MINUTE).zahl());
    }

    @Test
    void initFehler_beiGeheilterEinzelpruefung_nenntTrotzdemBeide() {
        tess.initGemeinsam = -1;
        assertEquals(SprachPruefung.BEIDE, lauf(EINE_MINUTE).zahl());
        assertFalse(tess.aufrufe.contains("Recognize"));
    }

    @Test
    void initFehler_ohneHandleBeiDerEinzelpruefung_gilt_alsFehlschlag() {
        tess.initGemeinsam = -1;
        tess.keinHandleAb = 2;
        DateiAbgelehnt e = lauf(EINE_MINUTE);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, e.grund());
        assertEquals(SprachPruefung.BEIDE, e.zahl());
        assertEquals(List.of("deu+eng"), tess.initSprachen, "ohne Handle wird nicht initialisiert");
    }

    @Test
    void nurEineGeladeneSprache_trotzInitNull_istM25() {
        tess.geladeneSprachen = List.of("eng");
        DateiAbgelehnt e = lauf(EINE_MINUTE);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, e.grund());
        assertEquals(SprachPruefung.DEU, e.zahl());
        assertFalse(tess.aufrufe.contains("SetImage"), "nie mit einer Sprache weitermachen");
        assertTrue(tess.aufrufe.contains("DeleteTextArray"), "die Liste wird auch dann freigegeben");
        assertFreigegeben();
    }

    @Test
    void keineGeladeneSpracheUndEinFremdesModell_sindM25() {
        tess.geladeneSprachen = List.of();
        assertEquals(SprachPruefung.BEIDE, lauf(EINE_MINUTE).zahl());
        tess.geladeneSprachen = List.of("deu", "eng", "osd");
        assertEquals(SprachPruefung.BEIDE, lauf(EINE_MINUTE).zahl());
    }

    // ------------------------------------------------------------------------------------ M-27 und Fehlerwege

    @Test
    void keinHandle_istM27() {
        tess.keinHandleAb = 1;
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, lauf(EINE_MINUTE).grund());
        assertEquals(List.of("Create"), tess.aufrufe, "ohne Handle gibt es nichts freizugeben");
    }

    @Test
    void keinText_oderKeineTsv_istM27() {
        tess.ohneText = true;
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, lauf(EINE_MINUTE).grund());
        tess.ohneText = false;
        tess.ohneTsv = true;
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, lauf(EINE_MINUTE).grund());
    }

    @Test
    void eineTsvMitFalschemAufbau_istM27_undDerTextBleibtNichtLiegen() {
        tess.tsv = "kaputt";
        DateiAbgelehnt e = lauf(EINE_MINUTE);
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, e.grund());
        assertEquals("TEXTERKENNUNG_FEHLER", e.getMessage(), "kein Text in der Ausnahme");
        assertFreigegeben();
    }

    @Test
    void jedeAusnahmeDerBibliothek_istM27_ohneIhrenText() {
        for (String stelle : List.of("Create", "SetVariable:debug_file=NUL", "Init4", "GetLoadedLanguages",
                "SetPageSegMode:4", "SetImage", "SetSourceResolution:150", "MonitorCreate", "MonitorSetDeadline",
                "Recognize", "GetUTF8Text", "GetTsvText")) {
            TessAttrappe a = new TessAttrappe();
            a.werfeBei = stelle;
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> TesseractAnbindung.Nativ.lauf(a, "modelle",
                    bild(), BREITE, HOEHE, Frist.ab(EINE_MINUTE)), stelle);
            assertEquals(Ablehnung.TEXTERKENNUNG_FEHLER, e.grund(), stelle);
            assertEquals("TEXTERKENNUNG_FEHLER", e.getMessage(), "keine Ausnahme der Bibliothek weitergegeben");
            a.schliessen();
        }
    }

    @Test
    void einFehlerInDerNativenBibliothek_gibtDieHandlesFrei() {
        tess.werfeBei = "SetImage";
        lauf(EINE_MINUTE);
        assertEquals(List.of("End", "Delete"), tess.aufrufe.subList(tess.aufrufe.size() - 2, tess.aufrufe.size()));
        assertFreigegeben();
    }

    @Test
    void speichermangelInDerErkennung_istM21() {
        tess.werfeBei = "SetImage";
        tess.wurf = new OutOfMemoryError();
        assertEquals(Ablehnung.ZU_AUFWENDIG, lauf(EINE_MINUTE).grund());
    }

    @Test
    void einFehlerBeimFreigeben_aendertDasErgebnisNicht_undStopptDieFreigabeNicht() throws DateiAbgelehnt {
        for (String stelle : List.of("MonitorDelete", "End", "Delete")) {
            TessAttrappe a = new TessAttrappe();
            a.werfeBei = stelle;
            Texterkennung.Ergebnis e = TesseractAnbindung.Nativ.lauf(a, "modelle", bild(), BREITE, HOEHE,
                    Frist.ab(EINE_MINUTE));
            assertEquals("Beispieltext", e.text(), stelle);
            assertEquals(NORMALER_ABLAUF, a.aufrufe, "alle Schritte wurden versucht: " + stelle);
            a.schliessen();
        }
    }

    // ------------------------------------------------------------------------------------ Laden

    private DateiAbgelehnt laden(Supplier<TesseractAnbindung.Nativ.Tess> lader) {
        return assertThrows(DateiAbgelehnt.class, () -> TesseractAnbindung.Nativ.erkennen(lader, "modelle", bild(),
                BREITE, HOEHE, Frist.ab(EINE_MINUTE)));
    }

    @Test
    void jederFehlerBeimLaden_istM24_ausserSpeichermangel() {
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, laden(() -> {
            throw new UnsatisfiedLinkError("Attrappe");
        }).grund());
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, laden(() -> {
            throw new IllegalStateException("Attrappe");
        }).grund());
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, laden(() -> {
            throw new NoClassDefFoundError("Attrappe");
        }).grund());
        assertEquals(Ablehnung.ZU_AUFWENDIG, laden(() -> {
            throw new OutOfMemoryError();
        }).grund());
    }

    @Test
    void einGeladenerLaderFuehrtZumAblauf() throws DateiAbgelehnt {
        Texterkennung.Ergebnis e = TesseractAnbindung.Nativ.erkennen(() -> tess, "modelle", bild(), BREITE, HOEHE,
                Frist.ab(EINE_MINUTE));
        assertEquals("Beispieltext", e.text());
    }

    @Test
    void dieFuenfFestenEigenschaftenVonJnaHabenDieVereinbartenWerte() {
        assertEquals("jna.boot.library.path", TesseractAnbindung.Nativ.EIGENSCHAFT_LADEORT);
        assertEquals("jna.nosys", TesseractAnbindung.Nativ.EIGENSCHAFT_KEIN_SYSTEMPFAD);
        assertEquals("jna.noclasspath", TesseractAnbindung.Nativ.EIGENSCHAFT_KEIN_KLASSENPFAD);
        assertEquals("jna.nounpack", TesseractAnbindung.Nativ.EIGENSCHAFT_KEIN_ENTPACKEN);
        assertEquals("jna.boot.library.name", TesseractAnbindung.Nativ.EIGENSCHAFT_DATEINAME);
        assertEquals("jnidispatch", TesseractAnbindung.Nativ.DATEINAME_JNA);
        assertEquals("true", TesseractAnbindung.Nativ.WAHR);
    }

    @Test
    void nachEinemLadeversuchStehenDieEigenschaftenAufDemFestenOrt() throws IOException {
        TesseractAnbindung t = anbindung(new OrtTestHilfe.Abfrage());
        abgelehnt(t, bild(), BREITE, HOEHE, EINE_MINUTE);
        assertEquals(JnaTestOrt.ordner().toString(), System.getProperty("jna.boot.library.path"));
        assertEquals("true", System.getProperty("jna.nosys"));
        assertEquals("true", System.getProperty("jna.noclasspath"));
        assertEquals("true", System.getProperty("jna.nounpack"));
        assertEquals("jnidispatch", System.getProperty("jna.boot.library.name"));
    }

    @Test
    void dieFesteEinstellungHatDieGemessenenWerte() {
        assertEquals("deu+eng", TesseractAnbindung.SPRACHEN);
        assertEquals(1, TesseractAnbindung.Nativ.ENGINE);
        assertEquals(4, TesseractAnbindung.Nativ.SEITENAUFTEILUNG);
        assertEquals(150, TesseractAnbindung.Nativ.AUFLOESUNG_DPI);
    }

    private static final String SENTINEL = "ak33-marke";

    /** Fuehrt {@code lauf} aus, waehrend der Ladeort von JNA eine Marke traegt; stellt ihn danach wieder her. */
    private static String ladeortNach(Runnable lauf) {
        String alt = System.getProperty("jna.boot.library.path");
        System.setProperty("jna.boot.library.path", SENTINEL);
        try {
            lauf.run();
            return System.getProperty("jna.boot.library.path");
        } finally {
            if (alt == null) {
                System.clearProperty("jna.boot.library.path");
            } else {
                System.setProperty("jna.boot.library.path", alt);
            }
        }
    }

    @Test
    void ak33_erzeugenPrueftDenOrtNichtUndLaedtNichts_erstErkennenTutEs() throws IOException {
        OrtTestHilfe.Abfrage abfrage = new OrtTestHilfe.Abfrage();
        TesseractAnbindung[] t = new TesseractAnbindung[1];
        String nachErzeugen = ladeortNach(() -> {
            try {
                t[0] = anbindung(abfrage);
            } catch (IOException e) {
                throw new IllegalStateException("Ort nicht angelegt");
            }
        });
        assertEquals(0, abfrage.anfragen, "das Erzeugen fragt den Ort nicht ab");
        assertEquals(SENTINEL, nachErzeugen, "das Erzeugen beruehrt JNA nicht");
        String nachErkennen = ladeortNach(() -> abgelehnt(t[0], bild(), BREITE, HOEHE, EINE_MINUTE));
        assertTrue(abfrage.anfragen > 0, "erst das Erkennen prueft den Ort");
        assertEquals(JnaTestOrt.ordner().toString(), nachErkennen, "erst das Erkennen richtet JNA ein");
    }

    @Test
    void ak33_dieStandardTexterkennungErzeugenRuehrtJnaNichtAn() {
        Texterkennung[] t = new Texterkennung[1];
        String nach = ladeortNach(() -> t[0] = Dateien.standardTexterkennung());
        assertEquals(SENTINEL, nach, "kein Laden und kein Einrichten von JNA beim Erzeugen");
        assertInstanceOf(TesseractAnbindung.class, t[0]);
    }

    @Test
    void dieStandardTexterkennungIstDieAnbindung_ohneSchalter() {
        Texterkennung t = Dateien.standardTexterkennung();
        assertInstanceOf(TesseractAnbindung.class, t);
        assertFalse(t.toString().contains("Tesseract-OCR"), "kein Pfad in der Textform");
    }
}
