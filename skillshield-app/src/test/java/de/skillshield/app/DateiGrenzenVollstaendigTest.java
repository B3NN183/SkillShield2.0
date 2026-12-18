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
 * bis G-125 dieses Features nennen. Seit T-13 haben G-104 und G-121 bis G-123 einen Test; fuer die uebrigen Nummern
 * nennt der Test die noch offene Liste (Auftrag T-14, zusammen mit dem Abschnitt der Anleitung je Grenze).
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
    /** Die Grenze, deren Test AK-21 schon in T-9 verlangt (Zeilenumbruch). */
    private static final int BILD_ERSTE_TESTGRENZE = 104;
    /**
     * Die Grenzen G-121, G-122 und G-123, deren Tests T-13 mit der Messung des Produkts schreibt (N-146 Nr. 13; die
     * gemessene Zahl steht im Bericht {@code messung-t13.txt}, nicht im Testcode).
     */
    private static final List<Integer> BILD_GRENZTESTS_T13 = List.of(121, 122, 123);
    /**
     * Die Grenzen von G-99 bis G-125, die nach T-13 noch keinen Test {@code bekannteGrenze...} im Paket bild haben:
     * Der Auftrag liegt bei T-14 (unter anderem G-124 und G-125, zusammen mit dem Abschnitt der Anleitung je Grenze).
     * T-14 verkleinert diese Liste, bis sie leer ist.
     */
    private static final List<Integer> BILD_OFFEN_FUER_T14 = offeneBildGrenzen();

    private static List<Integer> offeneBildGrenzen() {
        List<Integer> l = new ArrayList<>();
        for (int n = PDF_ENDE + 1; n <= BILD_ENDE; n++) {
            if (n != BILD_ERSTE_TESTGRENZE && !BILD_GRENZTESTS_T13.contains(n)) {
                l.add(n);
            }
        }
        return l;
    }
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
        assertEquals(bereich(1, PDF_ENDE), nummern(grenzen), "G-1 bis G-98, je einmal, in Reihenfolge");
        assertEquals(bereich(1, PDF_ENDE), nummern(anleitung), "keine Grenze ausserhalb des Abschnitts");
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
        // datei-import-screenshots: Grenztests im Paket bild nur im Bereich G-99 bis G-125. T-13 hat die Tests mit
        // echter Erkennung oder Messung geschrieben (G-121 bis G-123); fuer die uebrigen Grenzen verlangt dieser
        // Test genau die Liste der noch offenen Nummern (T-14 schreibt sie und verkleinert die Liste).
        assertTrue(bild.contains(BILD_ERSTE_TESTGRENZE), "der Test fuer G-104 (AK-21) wurde gefunden: " + bild);
        assertTrue(bild.containsAll(BILD_GRENZTESTS_T13), "die Tests fuer G-121 bis G-123 (T-13): " + bild);
        assertTrue(bild.first() >= BILD_ANFANG, "die niedrigste Nummer im Paket bild: G-" + bild.first());
        assertTrue(bild.last() <= BILD_ENDE, "die hoechste Nummer im Paket bild: G-" + bild.last());
        List<Integer> ohneTest = new ArrayList<>(bereich(BILD_ANFANG, BILD_ENDE));
        ohneTest.removeAll(bild);
        assertEquals(BILD_OFFEN_FUER_T14, ohneTest, "Grenzen G-99 bis G-125 ohne Test bekannteGrenze: Auftrag T-14");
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
