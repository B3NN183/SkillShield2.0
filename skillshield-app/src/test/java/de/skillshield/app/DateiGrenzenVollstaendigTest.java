package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Jede bekannte Grenze G-1 bis G-51 von {@code datei-import-stufe1} hat einen vorhandenen Test (T-8; AK-84): einen
 * Test {@code bekannteGrenze...} oder, wo der Bestand die Grenze unter anderem Namen schon festhielt, einen benannten
 * gleichwertigen Test (siehe {@link #GLEICHWERTIG}). Die Nummern kommen aus den Dokumenten, nicht aus diesem Test:
 * Die Anforderung (G-1 bis G-51), Kap. 13 der Architektur (G-19 bis G-51), die Anleitung (je einmal als Absatz in
 * der Reihenfolge) und die README muessen sie nennen, und die Liste hier muss genau diese Nummern enthalten. Die
 * Nummern gelten nur in diesem Feature; die Tests anderer Features (Tresor, Profil, Begriffe) zaehlen nicht. Der Test
 * liest nur Quelltext und Dokumente. Seit datei-import-screenshots T-9 duerfen Tests im Paket {@code bild} Grenzen G-99
 * bis G-125 dieses Features nennen. Seit T-14 hat <b>jede</b> Grenze G-99 bis G-125 einen vorhandenen Test
 * {@code bekannteGrenze...} (Liste {@link #BILD_GRENZEN}, die offene Liste von T-13 ist leer), und die Nummern stimmen
 * mit Anforderung (Nachtrag), Architektur, Anleitung und README ueberein (AK-83).
 */
class DateiGrenzenVollstaendigTest {

    private static final int ANZAHL = 51;
    /** Erweitert durch datei-import-pdf T-7: die Grenzen dieses Features gehen von G-52 bis G-98. */
    private static final int PDF_ANFANG = ANZAHL + 1;
    private static final int PDF_ENDE = 98;
    /**
     * Erweitert durch datei-import-screenshots T-9: die Grenzen dieses Features gehen von G-99 (Architektur Kap. 16)
     * bis G-124 (Nachtrag N-85); die Quellen sind {@code docs/features/datei-import-screenshots/architektur.md}
     * Kap. 16 und die Nachtraege N-54 (G-120 bis G-123) und N-85 (G-124). Erweitert durch T-13 um G-125 (N-121 Nr. 2).
     */
    private static final int BILD_ANFANG = PDF_ENDE + 1;
    private static final int BILD_ENDE = 125;
    /** Die Grenzen, deren Test AK-21 schon in T-9 verlangt (Zeilenumbruch), und die von T-13 (G-121 bis G-123). */
    private static final int BILD_ERSTE_TESTGRENZE = 104;
    private static final List<Integer> BILD_GRENZTESTS_T13 = List.of(121, 122, 123);
    /** Die Module, in denen die Tests der Grenzen G-99 bis G-125 liegen. */
    private static final String IO = "io";
    private static final String APP = "app";
    private static final String UI = "ui";
    /** Die Nummern der Grenzen, deren Test nicht im Paket {@code bild} von skillshield-io liegt. */
    private static final List<Integer> BILD_AUSSERHALB_IO = List.of(111, 113, 125);
    private static final Path PDF_ANFORDERUNG = Path.of("..", "docs", "features", "datei-import-pdf",
            "anforderung.md");
    private static final Path PDF_ARCHITEKTUR = Path.of("..", "docs", "features", "datei-import-pdf",
            "architektur.md");
    private static final Path WURZEL = Path.of("..");
    private static final Path ANFORDERUNG = WURZEL.resolve(Path.of("docs", "features", "datei-import-stufe1",
            "anforderung.md"));
    private static final Path ARCHITEKTUR = WURZEL.resolve(Path.of("docs", "features", "datei-import-stufe1",
            "architektur.md"));
    private static final Path ANLEITUNG = WURZEL.resolve(Path.of("docs", "betrieb", "dateien-anleitung.md"));
    private static final Path README = WURZEL.resolve("README.md");
    private static final Path BILD_ANFORDERUNG = WURZEL.resolve(Path.of("docs", "features",
            "datei-import-screenshots", "anforderung.md"));
    private static final Path BILD_ARCHITEKTUR = WURZEL.resolve(Path.of("docs", "features",
            "datei-import-screenshots", "architektur.md"));
    private static final Path IT_ANLEITUNG = WURZEL.resolve(Path.of("docs", "betrieb",
            "texterkennung-it-anleitung.md"));
    /** Die Nummern G-71 bis G-86 der Anforderung heissen im Code G-99 bis G-114 (Abweichung A-7 der Architektur). */
    private static final int NUMMERNVERSATZ = 28;

    /** Eine Grenze und ihr Test: Modul, Datei unter {@code src/test/java/de/skillshield}, Methodenname. */
    record Eintrag(String modul, String datei, String methode) {
        boolean benannt() {
            return methode.startsWith("bekannteGrenze");
        }
    }

    private static final Map<Integer, Eintrag> GRENZEN = new TreeMap<>();

    private static void g(int nummer, String modul, String datei, String methode) {
        assertTrue(GRENZEN.put(nummer, new Eintrag(modul, datei, methode)) == null, "doppelt: G-" + nummer);
    }

    static {
        String neu = "io/office/DateiBekannteGrenzenTest.java";
        String text = "io/DateiGrenzenTextTest.java";
        String paket = "io/office/OfficepaketTest.java";
        String wort = "io/office/WordGrenzenTest.java";
        String excel = "io/office/ExcelGrenzenTest.java";
        String kinder = "io/office/ExcelKinderTest.java";
        g(1, "io", neu, "bekannteGrenzeG1_bilderKommentareAenderungenFormelnUndObjekteLassenDieDateiScheitern");
        g(2, "io", neu, "bekannteGrenzeG2_zahlenInExcelZellenWerdenNichtGeprueftUndBleibenUnveraendert");
        g(3, "io", neu, "bekannteGrenzeG3_einStichwortInDerNachbarzelleOderImAbsatzDavorWirdNichtGesehen");
        g(4, "io", text, "bekannteGrenze_dieDateinamenWerdenNichtAufWerteGeprueft_G4");
        g(5, "io", neu, "bekannteGrenzeG5_eigenschaftenWerdenEntferntUndNichtWiederhergestellt");
        g(6, "ui", "ui/logik/SitzungDateiTest.java",
                "nachZuruecksetzenUndNeuemScanIstDieRueckuebersetzungDerDateiNichtMehrMoeglich");
        g(7, "io", "io/office/WordLaeufeTest.java",
                "bekannteGrenzeG7_dasHinzugefuegteLeerraumErhaltenBleibtNachDerRueckuebersetzungStehen");
        g(8, "io", text, "bekannteGrenze_derZeichensatzHaengtAmInhalt_nichtAnDerEndung_G8");
        g(9, "io", text, "anDerGrenzeVonEinerMillionZeichenWirdGeladen_nichtsWirdAbgeschnitten_G9");
        g(10, "io", neu, "bekannteGrenzeG10_einHarmloserTeilAusserhalbDerPositivlisteLehntDieDateiAb"
                + "AuchWennErHarmlosIst");
        g(11, "io", neu, "bekannteGrenzeG11_einNetzlaufwerkGehoertDemBetriebssystem_dasProgrammHatKeinenNetzcode");
        g(12, "io", "io/AnwenderdateiSchreibstelleTest.java",
                "waehrendDesErsetzensLiegtGenauEineZwischendateiImZielordner_G12");
        g(13, "io", "io/AnwenderdateiSchreibstelleTest.java", "dieAusgabeTraegtDenZeitpunktDesSpeicherns_G13");
        // Erweitert durch datei-import-screenshots T-10 (Kap. 11 Nr. 4): umbenannt, PNG und JPEG sind Formate
        g(14, "io", neu, "bekannteGrenzeG14_andereBildformateWerdenAbgelehnt");
        g(15, "io", neu, "bekannteGrenzeG15_dasLadenHatKeinenAbbruchUndKeinenFortschritt");
        g(16, "io", "io/DateienTextTest.java",
                "bekannteGrenze_einErsetzterWertMitTrennzeichenKannDieSpaltenAendern_G16");
        g(17, "io", "io/AnwenderdateiLesestelleTest.java",
                "nachpruefung_weichtDieGroesseVonDerLesezahlAb_istEsNichtMehrDieselbeDatei_G17");
        g(18, "io", neu, "bekannteGrenzeG18_dieReihenfolgeDerEinheitenFolgtDemDokumentUndZeigtKeineTabellenform");
        g(19, "io", neu, "bekannteGrenzeG19_textfelderFormenMitAltTextUndSmartArtLehnenDieDateiAb");
        g(20, "io", neu, "bekannteGrenzeG20_einZeilenumbruchImAbsatzIstEineTrennstelleUndEinFundDarueber"
                + "NichtErsetzbar");
        g(21, "io", paket, "bekannteGrenzeG21_UnicodeNamenUtf16TeileZip64UndVerzeichniseintraegeWerdenAbgelehnt");
        g(22, "io", neu, "bekannteGrenzeG22_excelMaskierungenDerFormX000dWerdenNichtAufgeloest");
        g(23, "io", neu, "bekannteGrenzeG23_esGibtKeinZiehenUndAblegenVonDateien");
        g(24, "io", paket, "bekannteGrenzeG24_NurNamensraeumeDerFestenHerstellerpraefixe");
        g(25, "io", neu, "bekannteGrenzeG25_einErsetztesHyperlinkZielIstKeineGueltigeAdresseMehr");
        g(26, "io", text, "bekannteGrenze_eineTextdateiNurMitWagenruecklaufBleibtEineEinheit_G26");
        g(27, "io", "io/AnwenderdateiLesestelleTest.java",
                "bekannteGrenze_harteVerknuepfungAlsQuelleWirdWieEineNormaleDateiGelesen_G27");
        g(28, "io", text, "bekannteGrenze_eineWindows1252DateiMitAnfangYUmlautThornWirdAlsUtf16Abgelehnt_G28");
        g(29, "io", "io/AnwenderdateiSchreibstelleTest.java",
                "bekannteGrenze_dasSchreibschutzAttributKenntNurSystemeMitDosAttributen_G29");
        g(30, "io", paket, "bekannteGrenzeG30_EineAusnahmeFuerEinenFehlendenTeilIstM7");
        g(31, "io", paket, "bekannteGrenzeG31_KommentareTextUndUnbekannteElementeInDenHuellenteilenSindM7");
        g(32, "io", paket, "bekannteGrenzeG32_EinGeaenderterTeilWirdNeuSerialisiert_BaumGleichAberNichtByteGleich");
        g(33, "io", paket, "bekannteGrenzeG33_UnuebelicheTeilnamenIdsEndungenUndZieleWerdenAbgelehnt");
        g(34, "io", wort, "bekannteGrenzeG34_mcAlternateContentWirdAuchOhneZeichnungAlsObjektAbgelehnt");
        g(35, "io", wort, "bekannteGrenzeG35_felderDieEineExterneQuelleLadenOderEtwasAusfuehrenWerdenAbgelehnt");
        g(36, "io", wort, "bekannteGrenzeG36_eineUnbekannteNamensraumAdresseWirdWieTextDurchsuchtUndKannSperren");
        g(37, "io", wort, "bekannteGrenzeG37_einFundImRestIstNurDurchEinenGleichenAbgewaehltenWertFrei");
        g(38, "io", wort, "bekannteGrenzeG38_textAusserhalbVonWtIstRestUndWirdNieErsetzt");
        g(39, "io", "io/DateienWordTest.java", "bekannteGrenzeG39_einOriginalwertMitTabulatorOderUmbruchLaesstSichIn"
                + "EinerOfficeDateiNichtZuruecksetzen");
        g(40, "io", excel, "bekannteGrenzeG40_einEingebauterNameAnEinerStandardstelleWirdNichtAlsTeilwortGefunden");
        g(41, "io", excel, "bekannteGrenzeG41_ineinerDruckzeileHaengtDemFundEinFormatcodeAn");
        g(42, "io", excel, "bekannteGrenzeG42_jedeFormelLehntDieDateiAb_auchEineeinfacheSumme_"
                + "nurBezuegeZahlenUndListenNicht");
        g(43, "io", excel, "bekannteGrenzeG43_einZelltextMitWagenruecklaufIstRestUndNichtErsetzbar");
        g(44, "io", excel, "bekannteGrenzeG44_eineZelleHatHoechstens32767Zeichen_derPlatzhalterDarfSie"
                + "NichtDarueberHeben");
        g(45, "io", kinder, "bekannteGrenzeG45_einKindOhneEintragAufDerListeLehntDieDateiAb_auchWennEsHarmlosIst");
        g(46, "io", kinder, "bekannteGrenzeG46_unbekannteElementeInHerstellerNamensraeumenWerdenGeladenUndNur"
                + "Durchsucht");
        g(47, "io", kinder, "bekannteGrenzeG47_einUnbekanntesKindInChoiceOderFallbackDirektUnterDerWurzelLehnt"
                + "DieDateiAb");
        g(48, "io", "io/office/ExcelBenutzerangabenTest.java",
                "bekannteGrenzeG48_eineNichtLeereSicherheitskennungEinesGeschuetztenBereichsLehntDieDateiAb");
        g(49, "io", "io/office/WordSerienbriefTest.java",
                "bekannteGrenzeG49_eineSerienbriefDatenverbindungLehntDieDateiAb_auchOhneAussenwirkung");
        g(50, "io", "io/office/GrenzenT7Test.java",
                "bekannteGrenzeG50_diePositivlisteGiltNurInTiefeZweiUndEinerEbeneMc_tieferLaeuftNurDieSperrliste");
        g(51, "io", "io/office/GrenzenT7Test.java",
                "bekannteGrenzeG51_kennwortHashesUndAnwenderNamenBleibenAlsDurchsuchterRestTextStehen");
    }

    /** Die Grenzen, deren Test im Bestand schon unter einem anderen Namen als {@code bekannteGrenze...} stand. */
    private static final List<Integer> GLEICHWERTIG = List.of(6, 9, 12, 13, 17);

    /** Die Grenzen G-99 bis G-125 des Features datei-import-screenshots und ihre Tests (T-14, AK-83). */
    private static final Map<Integer, Eintrag> BILD_GRENZEN = new TreeMap<>();

    private static void b(int nummer, String modul, String datei, String methode) {
        assertTrue(BILD_GRENZEN.put(nummer, new Eintrag(modul, datei, methode)) == null, "doppelt: G-" + nummer);
    }

    static {
        String l = "io/bild/BildBekannteGrenzenTest.java";
        String t = "io/bild/BildBekannteGrenzenEchtTest.java";
        String ort = "io/bild/BildOrtGrenzenTest.java";
        String doku = "app/paket/BildGrenzenDokumenteTest.java";
        b(99, IO, l, "bekannteGrenzeG99_nurTextNieEinBild_auchDieRueckuebersetzungLiefertKeinBild");
        b(100, IO, l, "bekannteGrenzeG100_dieErkennungIrrt_einFalschGelesenerWertWirdNichtKorrigiert");
        b(101, IO, t, "bekannteGrenzeG101_blasseSchriftWirdAusgelassen_ohneDassDasProgrammEsMerktOderZaehlt");
        b(102, IO, l, "bekannteGrenzeG102_dieSchwellenSindFestlegungen_unsichereWoerterWerdenNurGezaehlt");
        b(103, IO, t, "bekannteGrenzeG103_zweiSpaltenWerdenZeileFuerZeileVermischt_dieSpaltenFolgenNichtNacheinander");
        b(104, IO, "io/bild/BildEinordnungTest.java",
                "bekannteGrenzeG104_einWertUeberEinZeilenendeWirdNichtErkannt_eineMarkierungVonHandErsetztIhn");
        b(105, IO, l, "bekannteGrenzeG105_keineAbbruchtaste_nurDieFristBeendetDasErkennen");
        b(106, IO, t, "bekannteGrenzeG106_gedrehteUndGespiegelteBilderWerdenNichtGelesen_dasProgrammDrehtNichts");
        b(107, IO, t, "bekannteGrenzeG107_nurLateinischeSchrift_KyrillischWirdNichtGelesen");
        b(108, IO, l, "bekannteGrenzeG108_nurPngUndJpeg_MasseUndGroesseBegrenzt_DurchsichtigesLiegtAufWeiss");
        b(109, IO, l, "bekannteGrenzeG109_metadatenWerdenWederGeprueftNochAusgegeben_dasOriginalBehaeltSie");
        b(110, IO, l, "bekannteGrenzeG110_keinSchwaerzenImBild_dasOriginalBleibtUndEsEntstehtNurText");
        b(111, APP, doku, "bekannteGrenzeG111_keinEinfuegenAusDerZwischenablage_keineVorschau_keinZiehenUndAblegen");
        b(112, IO, l, "bekannteGrenzeG112_gescanntePdfSeitenWerdenNichtGelesen_derWegIstEinPngBild");
        b(113, APP, doku, "bekannteGrenzeG113_einAbsturzDesNativenTeilsBeendetDasProgramm_dieVorkehrungenSind"
                + "DokumentiertUndGesetzt");
        b(114, IO, t, "bekannteGrenzeG114_dasErgebnisHaengtVonDerEingabeAb_dieMessungGiltNurFuerDieGetesteAuswahl");
        b(115, IO, l, "bekannteGrenzeG115_nichtSicherDeutbarerAufbauWirdAbgelehnt_AuchWennEinLeserEsZeigt");
        b(116, IO, l, "bekannteGrenzeG116_haengendeErkennung_M21_einBildGehtZweiSperrenAlleWeiteren");
        b(117, IO, t, "bekannteGrenzeG117_graustufen_FarbigerTextSoHellWieDerGrundWirdNichtGelesen");
        b(118, IO, l, "bekannteGrenzeG118_kleineBilderWerdenVerdoppelt_grosseNurBisZurPixelgrenze");
        b(119, IO, l, "bekannteGrenzeG119_farbprofileWerdenNichtAngewandt_beiJpegKannDieHelligkeitAbweichen");
        b(120, IO, ort, "bekannteGrenzeG120_nurDieBenanntenDateienWerdenGeprueft_dieWeiterenDllsNicht");
        b(121, IO, "io/bild/BildGueteTest.java",
                "bekannteGrenzeG121_wertartenWieHostPfadUrlDbdienstTokenWerdenOftNichtVollstaendigErkannt");
        b(122, IO, "io/bild/BildGueteTest.java",
                "bekannteGrenzeG122_kleineSchriftWirdNurZumTeilVollstaendigErkannt_ZahlDesProdukts");
        b(123, IO, "io/bild/BildLaufzeitTest.java",
                "bekannteGrenzeG123_eineVolleSeiteIn25MegapixelnWirdNachDerFristMitM21Abgelehnt");
        b(124, IO, ort, "bekannteGrenzeG124_entfaelltMitDerRechtepruefung_einSchreibbarerOrtWirdAngenommen");
        b(125, UI, "ui/logik/SitzungBildTest.java",
                "bekannteGrenzeG125_strgCAufMarkiertemTextKopiertOhneRueckfrage_auchBeiBildern_FuerKiKopierenFragt");
    }

    // ------------------------------------------------------------------ Hilfen (rein, an Gegenproben geprueft)

    private static String lesen(Path datei) throws IOException {
        assertTrue(Files.isRegularFile(datei), "Datei fehlt: " + datei.getFileName());
        return Files.readString(datei, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static Path testdatei(Eintrag e) {
        return WURZEL.resolve("skillshield-" + e.modul()).resolve(Path.of("src", "test", "java", "de", "skillshield"))
                .resolve(e.datei());
    }

    /** Ob der Quelltext eine Testmethode dieses Namens hat: {@code @Test} direkt davor, {@code void name(}. */
    static boolean hatTest(String quelltext, String methode) {
        Matcher m = Pattern.compile("void\\s+" + Pattern.quote(methode) + "\\s*\\(").matcher(quelltext);
        if (!m.find()) {
            return false;
        }
        // die Annotationszeilen direkt ueber der Methode (Kommentarzeilen dazwischen werden uebersprungen)
        String[] zeilen = quelltext.substring(0, m.start()).split("\n", -1);
        boolean test = false;
        for (int i = zeilen.length - 1; i >= 0; i--) {
            String z = zeilen[i].strip();
            if (z.startsWith("@")) {
                if (z.startsWith("@Disabled")) {
                    return false; // ein abgeschalteter Grenztest zaehlt nicht
                }
                test |= z.startsWith("@Test");
            } else if (!(z.isEmpty() && i == zeilen.length - 1) && !z.startsWith("//") && !z.startsWith("*")
                    && !z.startsWith("/**")) {
                break;
            }
        }
        return test;
    }

    /** Die Nummern der Grenzen, die ein Text als {@code **G-n} (Fettdruck) nennt, in der Reihenfolge des Auftretens. */
    static List<Integer> nummern(String text) {
        List<Integer> liste = new ArrayList<>();
        Matcher m = Pattern.compile("\\*\\*G-(\\d+)(?=[ .*])").matcher(text);
        while (m.find()) {
            liste.add(Integer.parseInt(m.group(1)));
        }
        return liste;
    }

    /** Der Text von der Ueberschrift mit {@code anfang} bis zur naechsten Ueberschrift zweiter Ebene. */
    static String abschnitt(String text, String anfang) {
        int start = text.indexOf("\n" + anfang);
        if (start < 0) {
            return "";
        }
        int ende = text.indexOf("\n## ", start + 1);
        return text.substring(start, ende < 0 ? text.length() : ende);
    }

    private static List<Integer> bereich(int von, int bis) {
        List<Integer> liste = new ArrayList<>();
        for (int n = von; n <= bis; n++) {
            liste.add(n);
        }
        return liste;
    }

    // ------------------------------------------------------------------ AK-84

    @Test
    void jedeGrenzeG1BisG51HatEinenVorhandenenTest() throws IOException {
        assertEquals(bereich(1, ANZAHL), new ArrayList<>(GRENZEN.keySet()), "die Liste nennt G-1 bis G-" + ANZAHL);
        List<String> fehlt = new ArrayList<>();
        for (Map.Entry<Integer, Eintrag> e : GRENZEN.entrySet()) {
            String quelltext = lesen(testdatei(e.getValue()));
            if (!hatTest(quelltext, e.getValue().methode())) {
                fehlt.add("G-" + e.getKey() + ": " + e.getValue().methode());
            }
        }
        assertEquals(List.of(), fehlt, "Grenzen ohne vorhandenen Test");
    }

    @Test
    void nurDieBenanntenGleichwertigenTestsHabenNichtDenNamenBekannteGrenze() {
        List<Integer> ohneNamen = new ArrayList<>();
        for (Map.Entry<Integer, Eintrag> e : GRENZEN.entrySet()) {
            if (!e.getValue().benannt()) {
                ohneNamen.add(e.getKey());
            }
        }
        // G-4, G-8, G-16, G-26 bis G-29 tragen den Namen schon im Bestand; alle anderen haben ihn, bis auf diese
        assertEquals(GLEICHWERTIG, ohneNamen, "gleichwertige Tests statt bekannteGrenze");
    }

    @Test
    void dieNummernDerListeSindDieDerDokumente() throws IOException {
        String anforderung = lesen(ANFORDERUNG);
        List<Integer> inAnforderung = new ArrayList<>(new TreeSet<>(nummern(anforderung)));
        assertEquals(bereich(1, ANZAHL), inAnforderung, "Anforderung: G-1 bis G-" + ANZAHL);
        assertEquals(new ArrayList<>(GRENZEN.keySet()), inAnforderung, "Liste gleich Anforderung");

        String kap13 = abschnitt(lesen(ARCHITEKTUR), "## 13. ");
        assertFalse(kap13.isEmpty(), "Kap. 13 steht in der Architektur");
        // G-7 steht dort als Praezisierung (nicht als neue Grenze); gezaehlt wird ab G-19
        List<Integer> inKap13 = new ArrayList<>(new TreeSet<>(nummern(kap13).stream().filter(n -> n >= 19).toList()));
        assertEquals(bereich(19, ANZAHL), inKap13, "Architektur Kap. 13: G-19 bis G-" + ANZAHL);
        assertTrue(kap13.contains("G-1 bis G-18 stehen in der Anforderung"), "Verweis auf G-1 bis G-18");
    }

    @Test
    void dieAnleitungNenntJedeGrenzeEinmalInDerReihenfolge() throws IOException {
        String anleitung = lesen(ANLEITUNG);
        String grenzen = abschnitt(anleitung, "## Bekannte Grenzen");
        assertFalse(grenzen.isEmpty(), "der Abschnitt Bekannte Grenzen steht in der Anleitung");
        // Erweitert durch datei-import-pdf T-7 (Plan Kap. 11 Nr. 11): die Anleitung nennt jetzt G-1 bis G-98; die
        // Erwartung G-1 bis G-51 je einmal in Reihenfolge bleibt als Anfang der Liste erhalten.
        assertEquals(bereich(1, ANZAHL), nummern(grenzen).subList(0, ANZAHL),
                "G-1 bis G-" + ANZAHL + ", je einmal, in Reihenfolge");
        // Erweitert durch datei-import-screenshots T-14 (AK-79, AK-83): die Anleitung nennt jetzt G-1 bis G-125, je
        // einmal in Reihenfolge; die Erwartung G-1 bis G-98 bleibt als Anfang der Liste erhalten.
        assertEquals(bereich(1, PDF_ENDE), nummern(grenzen).subList(0, PDF_ENDE),
                "G-1 bis G-98, je einmal, in Reihenfolge");
        assertEquals(bereich(1, BILD_ENDE), nummern(grenzen), "G-1 bis G-125, je einmal, in Reihenfolge");
        assertEquals(bereich(1, BILD_ENDE), nummern(anleitung), "keine Grenze ausserhalb des Abschnitts");
    }

    @Test
    void dieReadmeNenntDieGrenzenUndDenTestDerVollstaendigkeit() throws IOException {
        String readme = lesen(README).replaceAll("\\s+", " ");
        assertTrue(readme.contains("G-1 bis G-" + ANZAHL), "README nennt G-1 bis G-" + ANZAHL);
        assertTrue(readme.contains("DateiGrenzenVollstaendigTest"), "README nennt den Test");
        assertTrue(readme.contains("Anleitung-Dateien.txt"), "README nennt die Anleitung");
    }

    @Test
    void keinTestDesFeaturesNenntEineGrenzeJenseitsVonG51() throws IOException {
        Path io = WURZEL.resolve(Path.of("skillshield-io", "src", "test", "java", "de", "skillshield", "io"));
        Pattern methode = Pattern.compile("void\\s+(bekannteGrenze\\w*)\\s*\\(");
        Pattern nummer = Pattern.compile("[Gg](\\d+)(?!\\d)");
        TreeSet<Integer> gefunden = new TreeSet<>();
        // Erweitert durch datei-import-pdf T-4 (Plan Kap. 14, T-4: bekannteGrenze-Tests fuer G-79 bis G-86): Die Tests
        // im Paket pdf gehoeren zu G-52 bis G-87 des Features datei-import-pdf; ihre Nummern werden getrennt geprueft
        // (nur im Bereich 52 bis 87), die Liste dieses Tests mit G-1 bis G-51 bleibt fuer alle anderen unveraendert.
        // Die vollstaendige Liste G-52 bis G-87 folgt in T-7 (Kap. 11 Nr. 11).
        TreeSet<Integer> pdf = new TreeSet<>();
        // Erweitert durch datei-import-screenshots T-9 (N-93 Nr. 3, AK-21: Test bekannteGrenzeG104_...): Die Tests im
        // Paket bild gehoeren zu den Grenzen G-99 bis G-124 dieses Features; ihre Nummern werden getrennt und nur in
        // diesem Bereich zugelassen. Die Pruefungen fuer Stufe 1 und pdf bleiben unveraendert.
        TreeSet<Integer> bild = new TreeSet<>();
        try (Stream<Path> s = Files.walk(io)) {
            for (Path datei : s.filter(p -> p.toString().endsWith(".java")).toList()) {
                String name = datei.getFileName().toString();
                if (name.startsWith("Profil") || name.startsWith("Tresor")) {
                    continue; // Grenzen anderer Features mit eigenen Nummern
                }
                String paketName = datei.getParent().getFileName().toString();
                TreeSet<Integer> ziel = paketName.equals("pdf") ? pdf : paketName.equals("bild") ? bild : gefunden;
                Matcher m = methode.matcher(lesen(datei));
                while (m.find()) {
                    Matcher n = nummer.matcher(m.group(1));
                    if (n.find()) {
                        ziel.add(Integer.parseInt(n.group(1)));
                    }
                }
            }
        }
        assertTrue(gefunden.size() >= 30, "es wurden Grenztests gefunden: " + gefunden);
        assertTrue(gefunden.last() <= ANZAHL, "die hoechste Nummer eines Tests: G-" + gefunden.last());
        assertTrue(GRENZEN.keySet().containsAll(gefunden), "jede Nummer eines Tests steht in der Liste");
        // Umgestellt durch datei-import-pdf T-7 (Plan Kap. 11 Nr. 13): die Grenztests im Paket pdf decken G-52 bis G-98
        // vollstaendig ab, keine Nummer fehlt und keine liegt ausserhalb.
        assertEquals(bereich(PDF_ANFANG, PDF_ENDE), new ArrayList<>(pdf),
                "Grenztests im Paket pdf fuer G-52 bis G-98: " + pdf);
        // datei-import-screenshots: Grenztests im Paket bild nur im Bereich G-99 bis G-125. Umgestellt durch T-14: Die
        // offene Liste ist leer; jede Grenze hat einen Test. Im Paket bild von skillshield-io liegen alle ausser G-111
        // und G-113 (Quelltext und Dokumente, app) und G-125 (Sitzung, ui).
        assertTrue(bild.contains(BILD_ERSTE_TESTGRENZE), "der Test fuer G-104 (AK-21) wurde gefunden: " + bild);
        assertTrue(bild.containsAll(BILD_GRENZTESTS_T13), "die Tests fuer G-121 bis G-123 (T-13): " + bild);
        assertTrue(bild.first() >= BILD_ANFANG, "die niedrigste Nummer im Paket bild: G-" + bild.first());
        assertTrue(bild.last() <= BILD_ENDE, "die hoechste Nummer im Paket bild: G-" + bild.last());
        List<Integer> ohneTest = new ArrayList<>(bereich(BILD_ANFANG, BILD_ENDE));
        ohneTest.removeAll(bild);
        assertEquals(BILD_AUSSERHALB_IO, ohneTest, "Grenzen G-99 bis G-125 ohne Test im Paket bild (liegen anderswo)");
    }

    // ------------------------------------------------------------------ datei-import-screenshots T-14: G-99 bis G-125

    @Test
    void jedeGrenzeG99BisG125HatEinenVorhandenenTestBekannteGrenze() throws IOException {
        assertEquals(bereich(BILD_ANFANG, BILD_ENDE), new ArrayList<>(BILD_GRENZEN.keySet()),
                "die Liste nennt G-99 bis G-125");
        List<String> fehlt = new ArrayList<>();
        for (Map.Entry<Integer, Eintrag> e : BILD_GRENZEN.entrySet()) {
            int n = e.getKey();
            Eintrag eintrag = e.getValue();
            String quelltext = lesen(testdatei(eintrag));
            if (!eintrag.methode().startsWith("bekannteGrenzeG" + n + "_") || !hatTest(quelltext, eintrag.methode())) {
                fehlt.add("G-" + n + ": " + eintrag.methode());
            }
            boolean ausserhalb = !eintrag.modul().equals(IO);
            assertEquals(BILD_AUSSERHALB_IO.contains(n), ausserhalb, "Modul von G-" + n);
        }
        assertEquals(List.of(), fehlt, "Grenzen ohne vorhandenen Test bekannteGrenze (AK-83)");
        // die Tests im Paket bild sind genau die benannten (kein Test ohne Eintrag in der Liste)
        Set<String> inListe = new TreeSet<>();
        BILD_GRENZEN.values().forEach(e -> inListe.add(e.methode()));
        Pattern methode = Pattern.compile("void\\s+(bekannteGrenze\\w*)\\s*\\(");
        Set<String> imPaket = new TreeSet<>();
        Path bildTests = WURZEL.resolve(Path.of("skillshield-io", "src", "test", "java", "de", "skillshield", "io",
                "bild"));
        try (Stream<Path> s = Files.walk(bildTests)) {
            for (Path datei : s.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher m = methode.matcher(lesen(datei));
                while (m.find()) {
                    imPaket.add(m.group(1));
                }
            }
        }
        assertTrue(inListe.containsAll(imPaket), "jeder Grenztest im Paket bild steht in der Liste: " + imPaket);
    }

    @Test
    void dieNummernG99BisG125SindDieDerDokumente() throws IOException {
        // Anforderung (Nachtrag T-14): die Zuordnung G-71 bis G-86 zu G-99 bis G-114 und je ein Satz zu G-115 bis G-125
        String nachtrag = abschnitt(lesen(BILD_ANFORDERUNG), "## Nachtrag T-14");
        assertFalse(nachtrag.isEmpty(), "der Nachtrag steht in der Anforderung");
        String flach = nachtrag.replaceAll("\\s+", " ");
        assertTrue(flach.contains("G-71 bis G-86") && flach.contains("G-99 bis G-114"), "Zuordnung der Nummern");
        for (int n = 71; n <= 86; n++) {
            assertTrue(flach.contains("G-" + n + " ist G-" + (n + NUMMERNVERSATZ)), "Zuordnung G-" + n);
        }
        // fett steht ausserdem der Bereich G-99 bis G-125 der Einleitung; je mit einem Satz sind G-115 bis G-125
        assertEquals(bereich(115, BILD_ENDE), nummern(nachtrag).stream().filter(n -> n >= 115).toList(),
                "Anforderung (Nachtrag): G-115 bis G-125, je einmal, in Reihenfolge");
        // Architektur: jede Grenze G-99 bis G-125 steht dort (Kap. 16 und die Nachtraege N-39, N-76, N-85, N-121)
        String architektur = lesen(BILD_ARCHITEKTUR);
        for (int n = BILD_ANFANG; n <= BILD_ENDE; n++) {
            assertTrue(Pattern.compile("G-" + n + "(?!\\d)").matcher(architektur).find(), "Architektur nennt G-" + n);
        }
        // Anleitung der Anwender: die Grenzen G-99 bis G-125 als Absaetze, in Reihenfolge, je einmal
        String grenzen = abschnitt(lesen(ANLEITUNG), "## Bekannte Grenzen");
        assertEquals(bereich(BILD_ANFANG, BILD_ENDE), nummern(grenzen).subList(PDF_ENDE, BILD_ENDE),
                "Anleitung: G-99 bis G-125, je einmal, in Reihenfolge");
        assertTrue(grenzen.contains("Die folgenden Grenzen G-99 bis G-125 betreffen Bilder und Screenshots."));
        // README und Anleitung fuer die IT
        String readme = lesen(README).replaceAll("\\s+", " ");
        assertTrue(readme.contains("G-99 bis G-125"), "README nennt G-99 bis G-125");
        String it = lesen(IT_ANLEITUNG);
        // Umgestellt durch installationspaket T-3: G-124 entfaellt, die IT-Anleitung nennt es nicht mehr
        for (String grenze : List.of("G-113", "G-114", "G-116", "G-120")) {
            assertTrue(it.contains(grenze), "die Anleitung fuer die IT nennt " + grenze);
        }
    }

    // ------------------------------------------------------------------ datei-import-pdf T-7: G-52 bis G-98

    /** Die Testdatei (unter skillshield-io, Paket pdf) der Grenze {@code n} des Features datei-import-pdf. */
    private static String pdfDatei(int n) {
        if (n == 55 || n >= 77 && n <= 87) {
            return "io/pdf/PdfBekannteGrenzenTest.java";
        }
        return n <= 70 ? "io/pdf/PdfBekannteGrenzenTextTest.java" : "io/pdf/PdfBekannteGrenzenSicherheitTest.java";
    }

    /** Der Name der ersten Testmethode {@code bekannteGrenzeG<n>_...} im Quelltext oder {@code null}. */
    static String grenzTest(String quelltext, int n) {
        Matcher m = Pattern.compile("void\\s+(bekannteGrenzeG" + n + "_\\w*)\\s*\\(").matcher(quelltext);
        return m.find() ? m.group(1) : null;
    }

    @Test
    void jedeGrenzeG52BisG98HatEinenVorhandenenTestBekannteGrenze() throws IOException {
        List<String> fehlt = new ArrayList<>();
        for (int n = PDF_ANFANG; n <= PDF_ENDE; n++) {
            Eintrag e = new Eintrag("io", pdfDatei(n), "");
            String quelltext = lesen(testdatei(e));
            String name = grenzTest(quelltext, n);
            if (name == null || !hatTest(quelltext, name)) {
                fehlt.add("G-" + n);
            }
        }
        assertEquals(List.of(), fehlt, "Grenzen ohne vorhandenen Test bekannteGrenze (AK-69)");
    }

    @Test
    void dieNummernDerPdfGrenzenSindDieDerDokumente() throws IOException {
        String anforderung = lesen(PDF_ANFORDERUNG);
        assertEquals(bereich(PDF_ANFANG, PDF_ENDE), new ArrayList<>(new TreeSet<>(nummern(anforderung))),
                "Anforderung: G-52 bis G-98 (G-71 bis G-98 im Nachtrag)");
        assertEquals(bereich(PDF_ANFANG, PDF_ENDE), nummern(anforderung), "Anforderung: je einmal, in Reihenfolge");
        String kap16 = abschnitt(lesen(PDF_ARCHITEKTUR), "## 16. ");
        assertFalse(kap16.isEmpty(), "Kap. 16 steht in der Architektur");
        assertEquals(bereich(71, PDF_ENDE), new ArrayList<>(new TreeSet<>(nummern(kap16))),
                "Architektur Kap. 16: G-71 bis G-98");
        String readme = lesen(README).replaceAll("\\s+", " ");
        assertTrue(readme.contains("G-52 bis G-98"), "README nennt G-52 bis G-98");
        assertTrue(readme.contains("DateiGrenzenVollstaendigTest"), "README nennt den Test");
        String anleitung = lesen(ANLEITUNG);
        assertTrue(anleitung.contains("G-52 bis G-98"), "die Anleitung leitet die PDF-Grenzen ein");
    }

    @Test
    void gegenprobe_dieGrenzTestSucheSchlaegtAn() {
        String quelle = "    @Test\n    void bekannteGrenzeG5_x() {\n    }\n    @Test\n"
                + "    void bekannteGrenzeG52_y() {\n    }\n";
        assertEquals("bekannteGrenzeG52_y", grenzTest(quelle, 52));
        assertEquals("bekannteGrenzeG5_x", grenzTest(quelle, 5));
        assertEquals(null, grenzTest(quelle, 53), "fehlende Grenze");
        assertEquals(null, grenzTest(quelle, 2), "G-2 ist nicht G-52");
        assertEquals(PDF_ENDE - PDF_ANFANG + 1, 47);
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_dieHilfenSchlagenAnEinemSchlechtenTextAn() {
        String quelle = "    @Test\n    void bekannteGrenzeG1_x() {\n    }\n\n    void keinTest_G2() {\n    }\n"
                + "    @Test\n    @Disabled(\"grund\")\n    void bekannteGrenzeG3_y() {\n    }\n";
        assertTrue(hatTest(quelle, "bekannteGrenzeG1_x"));
        assertFalse(hatTest(quelle, "keinTest_G2"), "ohne @Test zaehlt es nicht");
        assertFalse(hatTest(quelle, "bekannteGrenzeG3_y"), "ein abgeschalteter Test zaehlt nicht");
        String anders = "    @Disabled\n    @Test\n    void bekannteGrenzeG4_a() {\n    }\n"
                + "    @Test\n    @SuppressWarnings(\"x\")\n    void bekannteGrenzeG5_b() {\n    }\n";
        assertFalse(hatTest(anders, "bekannteGrenzeG4_a"), "auch @Disabled vor @Test");
        assertTrue(hatTest(anders, "bekannteGrenzeG5_b"), "mit weiterer Annotation");
        assertFalse(hatTest(quelle, "bekannteGrenzeG9_z"), "fehlende Methode");
        assertFalse(hatTest(quelle, "bekannteGrenzeG"), "nur ein Namensteil zaehlt nicht");

        assertEquals(List.of(1, 20, 3), nummern("**G-1 a.** und **G-20** sowie\n**G-3. b**"));
        assertEquals(List.of(), nummern("G-1 ohne Fettdruck und **G-x**"));
        assertEquals("", abschnitt("## 1. A\nx\n", "## 13. "));
        assertEquals("\n## 13. Grenzen\n- **G-19**", abschnitt("## 12. A\n\n## 13. Grenzen\n- **G-19**\n## 14. B\n",
                "## 13. ").stripTrailing());
    }
}
