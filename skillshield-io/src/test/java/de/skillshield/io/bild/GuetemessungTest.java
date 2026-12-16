package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import de.skillshield.io.bild.GuetemessungKind.Lauf;
import de.skillshield.io.bild.GuetemessungLauf.Ergebnis;
import de.skillshield.io.bild.GuetemessungLauf.Umfang;
import de.skillshield.io.bild.OcrMessHilfe.Einstellung;
import de.skillshield.io.bild.OcrMessHilfe.Erkannt;
import de.skillshield.io.bild.OcrMessHilfe.Grau;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * [T] Guetemessung der Texterkennung (datei-import-screenshots T-5, D-17, AK-17, AK-18, AK-23, AK-26, AK-39, AK-69 bis
 * AK-75, V-8, V-12, N-31). Braucht Tesseract mit {@code deu} und {@code eng} am festen Ort; fehlt es, gelten die Tests
 * als "uebersprungen" (nie als bestanden). Der normale Lauf misst eine kleine, feste Auswahl der Pruefbilder und
 * prueft die Eigenschaften, die nie von der Guete abhaengen (Wiederholbarkeit, keine Teiltexte, keine Fundwerte in den
 * Ausgaben). <b>Die Vorgaben selbst (Wiederfinden, Fehlalarme, Zeit) sind hier keine Behauptungen</b>: Erreichen die
 * Zahlen eine Vorgabe nicht, ist das ein Messergebnis und steht im Bericht {@code messung-t5.txt}. Die volle Messreihe
 * (alle Bilder je Einstellung) laeuft nur mit der Systemeigenschaft {@code skillshield.guetemessung.reihe} (Namen der
 * Reihen in {@link GuetemessungReihe}), die schweren Speicherlaeufe nur mit {@code skillshield.guetemessung.speicher}.
 * Alle Ausgaben stehen unter {@code target/datei-messung/t5} und enthalten nur Zahlen.
 */
class GuetemessungTest {

    /** Name der Systemeigenschaft fuer die volle Reihe. */
    static final String EIGENSCHAFT_REIHE = "skillshield.guetemessung.reihe";
    /** Name der Systemeigenschaft fuer die schweren Speicherlaeufe. */
    static final String EIGENSCHAFT_SPEICHER = "skillshield.guetemessung.speicher";

    @BeforeAll
    static void voraussetzung() {
        Assumptions.assumeTrue(OcrMessHilfe.vorhanden(), "Tesseract mit deu und eng liegt nicht am festen Ort");
    }

    private static Grau standardBild() {
        MessBild.Bild b = MessBild.standard();
        return new Grau(b.grau(), b.breite(), b.hoehe());
    }

    // ---------------------------------------------------------------------------------- Aufruf und Wiederholung

    @Test
    void umgebung_fuerDenBericht_betriebssystemJdkSchriftabdruckVersionUndModellgroessen() throws IOException {
        long deu = Files.size(TesseractOrt.tessdata().resolve("deu.traineddata"));
        long eng = Files.size(TesseractOrt.tessdata().resolve("eng.traineddata"));
        String abdruck = PruefbildMaler.schriftabdruck();
        Runtime rt = Runtime.getRuntime();
        List<String> z = List.of(
                "Betriebssystem " + System.getProperty("os.name") + " " + System.getProperty("os.version") + " "
                        + System.getProperty("os.arch"),
                "JDK " + System.getProperty("java.vendor") + " " + System.getProperty("java.version"),
                "Prozessoren der JVM " + rt.availableProcessors() + ", Heap-Grenze des Testprozesses MiB "
                        + rt.maxMemory() / 1048576,
                "Schriftabdruck " + abdruck,
                "Tesseract " + OcrMessHilfe.api().TessVersion(),
                "Modelle: deu " + deu + " Bytes, eng " + eng + " Bytes");
        DateiTestHilfe.schreibeMessung("t5/umgebung.txt", z);
        assertFalse(abdruck.isBlank());
        assertTrue(deu > 1_000_000 && eng > 1_000_000);
    }

    @Test
    void grundaufruf_gewaehlteEinstellung_erkenntDenProbetext() {
        Erkannt e = OcrMessHilfe.erkenne(GuetemessungReihe.GEWAEHLT, standardBild());
        String t = GuetemessungAuswertung.bereinigt(e.text());
        assertTrue(t.contains("Server") && t.contains("Zertifikat"), "Zeile 1 gelesen");
        assertTrue(t.contains("Konto") && t.contains("gesperrt"), "Zeile 2 gelesen");
        assertTrue(GuetemessungAuswertung.woerterAusTsv(e.tsv()).gesamt() >= 8);
    }

    @Test
    void einstellungenDerEngine_kommenBeimInitialisierenAn_N22Nr2() {
        Einstellung an = Einstellung.BASIS;
        Einstellung aus = an.mitWoerterbuechern(false).mitInvertieren(OcrMessHilfe.Invertieren.NIE);
        assertEquals(1, OcrMessHilfe.boolVariable(an, "load_system_dawg"));
        assertEquals(1, OcrMessHilfe.boolVariable(an, "load_freq_dawg"));
        assertEquals(1, OcrMessHilfe.boolVariable(an, "tessedit_do_invert"));
        assertEquals(0, OcrMessHilfe.boolVariable(aus, "load_system_dawg"));
        assertEquals(0, OcrMessHilfe.boolVariable(aus, "load_freq_dawg"));
        assertEquals(0, OcrMessHilfe.boolVariable(aus, "tessedit_do_invert"));
        assertEquals(-1, OcrMessHilfe.boolVariable(an, "gibt_es_nicht"));
    }

    /** Eine Variable, die T-5b an der installierten Fassung pruefen soll (Name, ganzzahlig, neuer Wert). */
    private record Probe(String name, boolean ganzzahl, String neuerWert) { }

    /** Die Variablen der Binarisierung, die T-5b an der installierten Fassung prueft. */
    private static final List<Probe> BINARISIERUNG = List.of(
            new Probe("thresholding_method", true, "1"),
            new Probe("thresholding_window_size", false, "0.25"),
            new Probe("thresholding_kfactor", false, "0.25"),
            new Probe("thresholding_score_fraction", false, "0.25"),
            new Probe("thresholding_tile_size", false, "0.25"),
            new Probe("thresholding_smooth_kernel_size", false, "0.25"),
            new Probe("gibt_es_nicht_t5b", false, "0.25"));

    @Test
    void binarisierung_variablenUndWerteAnDerInstalliertenFassung_befundFuerDenBericht_T5b() throws IOException {
        List<String> z = new ArrayList<>();
        Map<String, Boolean> vorhanden = new java.util.TreeMap<>();
        for (Probe v : BINARISIERUNG) {
            OcrMessHilfe.Variablenbefund b = OcrMessHilfe.variablenProbe(v.name(), v.ganzzahl(), v.neuerWert());
            vorhanden.put(v.name(), b.vorhanden());
            z.add(v.name() + ": vorhanden " + (b.vorhanden() ? "ja" : "nein") + ", Voreinstellung " + b.standardwert()
                    + ", SetVariable nach Init " + (b.angenommen() ? "angenommen" : "abgelehnt") + ", Wert danach "
                    + b.nachSetzen());
        }
        // Welche Werte von thresholding_method die Erkennung annimmt (Rueckgabe von SetVariable und Recognize)
        List<Grau> proben = List.of(standardBild(), GuetemessungLauf.ticket(ReferenzTicketBild.Fassung.B).grau());
        List<String> ohneEingriff = new ArrayList<>();
        for (Grau g : proben) {
            ohneEingriff.add(OcrMessHilfe.abdruck(OcrMessHilfe.erkenne(GuetemessungReihe.GEWAEHLT, g).text()));
        }
        List<List<String>> abdruecke = new ArrayList<>();
        for (int s = 0; s <= OcrMessHilfe.MAX_SCHWELLE + 1; s++) {
            StringBuilder zeile = new StringBuilder("thresholding_method=" + s);
            List<String> meine = new ArrayList<>();
            for (int i = 0; i < proben.size(); i++) {
                OcrMessHilfe.Rohlauf r = OcrMessHilfe.erkennenMitRohwert(GuetemessungReihe.GEWAEHLT, proben.get(i),
                        "thresholding_method", Integer.toString(s));
                zeile.append(i == 0 ? ": SetVariable " + r.gesetzt() + ", Recognize " : ", ").append(r.erkannt());
                meine.add(r.abdruck());
            }
            zeile.append("; Text gleich dem ohne Eingriff bei ").append(gleich(meine, ohneEingriff));
            for (int k = 0; k < abdruecke.size(); k++) {
                zeile.append(", gleich dem von Wert ").append(k).append(" bei ")
                        .append(gleich(meine, abdruecke.get(k)));
            }
            abdruecke.add(meine);
            z.add(zeile + " (von " + proben.size() + " Bildern)");
        }
        DateiTestHilfe.schreibeMessung("t5/variablen-t5b.txt", z);
        assertTrue(vorhanden.get("thresholding_method"), "Variable der Binarisierung fehlt: Reihe nicht messbar");
        assertFalse(vorhanden.get("gibt_es_nicht_t5b"), "unbekannte Variable darf nicht vorhanden sein");
    }

    @Test
    void binarisierung_fensterUndKfaktorWirkenBeiLokalemOtsuNicht_belegtDurchAbdruckvergleich_T5b() throws IOException {
        Einstellung thr1 = GuetemessungReihe.GEWAEHLT.mitSchwelle(1);
        List<Grau> proben = List.of(standardBild(), GuetemessungLauf.ticket(ReferenzTicketBild.Fassung.B).grau(),
                GuetemessungLauf.tabelle().grau());
        List<Einstellung> varianten = List.of(thr1.mitFenster(20), thr1.mitFenster(50), thr1.mitKfaktor(20),
                thr1.mitKfaktor(50));
        List<String> z = new ArrayList<>();
        int abweichend = 0;
        for (Einstellung v : varianten) {
            int gleich = 0;
            for (Grau g : proben) {
                gleich += OcrMessHilfe.abdruck(OcrMessHilfe.erkenne(thr1, g).text())
                        .equals(OcrMessHilfe.abdruck(OcrMessHilfe.erkenne(v, g).text())) ? 1 : 0;
            }
            abweichend += proben.size() - gleich;
            z.add(v.kennung() + ": Text gleich dem von thr1 ohne Parameter bei " + gleich + " von " + proben.size());
        }
        DateiTestHilfe.schreibeMessung("t5/thr1-parameter-wirkung.txt", z);
        // Belegt ist nur: kein Abdruck weicht ab. Vermutlich gehoeren die beiden Parameter zu Sauvola (nicht belegt).
        assertEquals(0, abweichend, "window_size und kfactor wirken bei thresholding_method=1");
    }

    @Test
    void vorverarbeitung_randKontrastUndBinarisierung_erkennenDenProbetext_T5b() {
        Einstellung basis = GuetemessungReihe.GEWAEHLT;
        List<Einstellung> alle = List.of(basis.mitRand(8), basis.mitRand(16).mitRandHintergrund(true),
                basis.mitKontrast(OcrMessHilfe.Kontrast.VOLL), basis.mitKontrast(OcrMessHilfe.Kontrast.PROZENT),
                basis.mitSchwelle(1), basis.mitSchwelle(2).mitFenster(33).mitKfaktor(34));
        for (Einstellung e : alle) {
            String t = GuetemessungAuswertung.bereinigt(OcrMessHilfe.erkenne(e, standardBild()).text());
            assertTrue(t.contains("Server") && t.contains("Zertifikat"), "Zeile 1 gelesen: " + e.kennung());
        }
    }

    private static int gleich(List<String> a, List<String> b) {
        int n = 0;
        for (int i = 0; i < a.size(); i++) {
            n += a.get(i).equals(b.get(i)) ? 1 : 0;
        }
        return n;
    }

    @Test
    void binarisierung_einstellungKommtBeimInitialisierenAn_T5b() {
        Einstellung e = GuetemessungReihe.GEWAEHLT.mitSchwelle(2).mitFenster(20).mitKfaktor(50).mitAnteil(5);
        assertEquals(2, OcrMessHilfe.intVariable(e, "thresholding_method"));
        assertEquals(0.20, OcrMessHilfe.doubleVariable(e, "thresholding_window_size"), 1e-9);
        assertEquals(0.50, OcrMessHilfe.doubleVariable(e, "thresholding_kfactor"), 1e-9);
        assertEquals(0.05, OcrMessHilfe.doubleVariable(e, "thresholding_score_fraction"), 1e-9);
        assertEquals(0, OcrMessHilfe.intVariable(GuetemessungReihe.GEWAEHLT, "thresholding_method"),
                "ohne Angabe bleibt die Voreinstellung");
        assertEquals(OcrMessHilfe.NICHT_VORHANDEN, OcrMessHilfe.intVariable(e, "gibt_es_nicht_t5b"));
        assertTrue(Double.isNaN(OcrMessHilfe.doubleVariable(e, "gibt_es_nicht_t5b")));
    }

    @Test
    void klassischeEngine_nurWennBeideModelleSieEnthalten_sonstFehlschlagOhneTeiltext() throws IOException {
        // Messung (T-5): Ob die installierten Modelle die klassische Engine tragen, haengt von der Fassung ab.
        String ergebnis;
        try {
            OcrMessHilfe.erkenne(Einstellung.BASIS.mitEngine(0), standardBild());
            ergebnis = "beide Modelle tragen die klassische Engine";
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage().startsWith("Sprachen weichen ab") || e.getMessage().startsWith("Init"),
                    e.getMessage());
            ergebnis = "nicht nutzbar: " + e.getMessage();
        }
        DateiTestHilfe.schreibeMessung("t5/engine-klassisch.txt", List.of("oem 0 mit deu+eng: " + ergebnis));
    }

    @Test
    void frist_einMillisekundeAnEinemGrossenBild_istEinFehlschlagOhneTeiltext() {
        MessBild.Bild gross = MessBild.gross(60);
        Grau g = new Grau(gross.grau(), gross.breite(), gross.hoehe());
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> OcrMessHilfe.erkenne(GuetemessungReihe.GEWAEHLT, g, 1));
        assertEquals("Recognize ungleich 0", e.getMessage());
    }

    @Test
    void wiederholbar_dasselbeBildZweimalImSelbenLauf_zeichengleich_AK23() {
        List<Grau> bilder = new ArrayList<>();
        bilder.add(standardBild());
        bilder.add(GuetemessungLauf.ticket(ReferenzTicketBild.Fassung.A).grau());
        bilder.add(GuetemessungLauf.ticket(ReferenzTicketBild.Fassung.B).grau());
        bilder.add(GuetemessungLauf.umlaut(2).grau());
        bilder.add(GuetemessungLauf.tabelle().grau());
        for (Grau g : bilder) {
            String a = OcrMessHilfe.erkenne(GuetemessungReihe.GEWAEHLT, g).text();
            String b = OcrMessHilfe.erkenne(GuetemessungReihe.GEWAEHLT, g).text();
            assertEquals(OcrMessHilfe.abdruck(a), OcrMessHilfe.abdruck(b), "gleicher Text im selben Lauf");
            assertEquals(a.length(), b.length());
        }
    }

    // ---------------------------------------------------------------------------------------- kleine Messung

    @Test
    void kleineMessung_gewaehlteEinstellung_zahlenSindPlausibel_undEnthaltenKeinenText() throws IOException {
        Ergebnis r = GuetemessungLauf.messe(GuetemessungReihe.GEWAEHLT, Umfang.KLEIN);
        GuetemessungReihe.schreibe(r);
        for (Map.Entry<String, Double> w : r.werte().entrySet()) {
            assertFalse(w.getValue().isNaN(), w.getKey());
            assertTrue(w.getValue() >= 0, w.getKey());
        }
        for (Fassung f : Fassung.values()) {
            String n = "wieder." + f.name().toLowerCase(java.util.Locale.ROOT);
            assertTrue(r.wert(n + ".marken") >= 30, n + ": Marken gemessen");
            assertTrue(r.wert(n + ".anteil") <= 1.0 && r.wert(n + ".cer") <= 1.0, n);
            // keine Vorgabe, nur ein Schutz gegen eine kaputte Kette (nichts gelesen, nichts gefunden)
            assertTrue(r.wert(n + ".anteil") > 0, n + ": nichts wiedergefunden");
        }
        assertTrue(r.wert("fa.woerter") > 500, "Fehlalarm: Woerter gezaehlt");
        assertTrue(r.wert("ohne.bilder") >= 5);
        assertTrue(r.wert("tabelle.streng") <= 1 && r.wert("tabelle.tolerant") <= 1, "Anteile bis 1");
        // Die Ausgabedatei traegt nur Zahlen und feste Ursachen: kein Satz aus einem Pruefbild.
        String datei = Files.readString(GuetemessungReihe.datei(GuetemessungReihe.GEWAEHLT, Umfang.KLEIN));
        for (PositivBild b : BildPositivKorpus.alle()) {
            String zeile = b.zeilen().get(0);
            assertFalse(datei.contains(zeile), "kein Soll-Text in der Ausgabedatei");
        }
        for (String s : UmlautBilder.beide()) {
            assertFalse(datei.contains(s), "kein Soll-Text in der Ausgabedatei");
        }
    }

    // ---------------------------------------------------------------------------------------- volle Reihe

    @Test
    void volleReihe_nurMitSystemeigenschaft() {
        String reihe = System.getProperty(EIGENSCHAFT_REIHE);
        Assumptions.assumeTrue(reihe != null && !reihe.isBlank(),
                "volle Messreihe nur mit -D" + EIGENSCHAFT_REIHE + "=<Reihe> (uebersprungen)");
        List<Ergebnis> alle = GuetemessungReihe.laufe(reihe, Umfang.VOLL);
        assertFalse(alle.isEmpty());
        for (Ergebnis r : alle) {
            assertTrue(Files.isRegularFile(GuetemessungReihe.datei(r.einstellung(), Umfang.VOLL)));
        }
    }

    // --------------------------------------------------------------------- zweite JVM: V-8, AK-23, V-12, AK-74

    private static List<Path> schreibeBilder(String ordnerName, List<byte[]> bytes) throws IOException {
        Path ordner = OcrMessHilfe.ARBEIT.resolve("kind").resolve(ordnerName);
        Files.createDirectories(ordner);
        List<Path> pfade = new ArrayList<>();
        for (int i = 0; i < bytes.size(); i++) {
            Path p = ordner.resolve(String.format(java.util.Locale.ROOT, "bild-%02d.png", i));
            Files.write(p, bytes.get(i));
            pfade.add(p);
        }
        return pfade;
    }

    private static List<byte[]> kleineBilder() {
        List<byte[]> l = new ArrayList<>();
        List<PositivBild> alle = BildPositivKorpus.alle();
        for (int i : new int[] {0, 1, 2, 3, 4, 5}) {
            l.add(alle.get(i).zeichne(i % 2 == 0 ? Fassung.SAUBER : Fassung.DUNKEL).bytes());
        }
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            l.add(ReferenzTicketBild.zeichne(f).bytes());
        }
        l.add(UmlautBilder.gesamt().bytes());
        l.add(TabellenBild.zeichne().bytes());
        return l;
    }

    @Test
    void zweiteJvm_gleicherTextWieImTestprozess_undEinKernOderViele_V8_AK23() throws IOException {
        List<byte[]> bytes = kleineBilder();
        List<Path> pfade = schreibeBilder("v8", bytes);
        Einstellung e = GuetemessungReihe.GEWAEHLT;
        Lauf a = GuetemessungKind.starte("v8-a", e, pfade, "1g", Map.of(), 15);
        Lauf b = GuetemessungKind.starte("v8-b", e, pfade, "1g", Map.of(), 15);
        Lauf eins = GuetemessungKind.starte("v8-c-ein-faden", e, pfade, "1g", Map.of("OMP_THREAD_LIMIT", "1"), 15);
        Lauf woerterbuch = GuetemessungKind.starte("v8-d-woerterbuch", e.mitWoerterbuechern(!e.woerterbuecher()), pfade,
                "1g", Map.of(), 15);
        assertEquals(bytes.size(), a.zeilen().size());
        assertEquals(a.abdruecke(), b.abdruecke(), "zwei JVMs, gleiche Einstellung: zeichengleich (AK-23)");
        int woerterbuchAbweichend = 0;
        for (int i = 0; i < bytes.size(); i++) {
            if (!a.zeilen().get(i).abdruck().equals(woerterbuch.zeilen().get(i).abdruck())) {
                woerterbuchAbweichend++;
            }
        }
        int abweichend = 0;
        for (int i = 0; i < bytes.size(); i++) {
            Grau g = OcrMessHilfe.ausBytes(bytes.get(i));
            String imProzess = OcrMessHilfe.abdruck(OcrMessHilfe.erkenne(e, g).text());
            assertEquals(a.zeilen().get(i).abdruck(), imProzess, "Bild " + i + ": Testprozess gleich zweiter JVM");
            if (!a.zeilen().get(i).abdruck().equals(eins.zeilen().get(i).abdruck())) {
                abweichend++;
            }
        }
        List<String> z = new ArrayList<>();
        z.add("V-8 Einstellung " + e.kennung() + ": Bilder " + bytes.size() + ", Kerne der JVM " + a.kerne()
                + ", zwei JVMs mit allen Kernen: abweichende Bilder 0, Testprozess gegen JVM: 0, "
                + "ein Faden (OMP_THREAD_LIMIT=1) gegen alle Kerne: abweichende Bilder " + abweichend
                + ", Woerterbuecher an gegen aus: abweichende Bilder " + woerterbuchAbweichend
                + ", Laufzeit alle Kerne ms "
                + a.wandMs() + ", ein Faden ms " + eins.wandMs());
        DateiTestHilfe.schreibeMessung("t5/v8-" + e.kennung() + ".txt", z);
    }

    @Test
    void kind_bildpfadAusserhalbDesArbeitsordners_wirdAbgelehnt_ohneAusgabedatei(
            @org.junit.jupiter.api.io.TempDir Path fremd) {
        Path ausserhalb = fremd.resolve("bild.png"); // nur als Argument, es wird dort nichts geschrieben
        IllegalStateException e = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> GuetemessungKind.starte("abgelehnt", GuetemessungReihe.GEWAEHLT, List.of(ausserhalb), "256m",
                        Map.of(), 5));
        assertTrue(e.getMessage().contains("endete mit Code"), e.getMessage());
        assertFalse(e.getMessage().contains("Code 0"), e.getMessage());
        assertFalse(Files.exists(OcrMessHilfe.ARBEIT.resolve("kind").resolve("abgelehnt.txt")),
                "keine Ausgabedatei");
        assertFalse(Files.exists(ausserhalb), "ausserhalb wurde nichts geschrieben");
    }

    @Test
    void speicherUndZeit_fullHdMitEtwa500Woertern_imNormalenLauf_AK74() throws IOException {
        List<Path> p = schreibeBilder("hd", List.of(GuetemessungGrossbild.fullHd()));
        List<String> zeilen = new ArrayList<>();
        for (int faktor : new int[] {GuetemessungReihe.GEWAEHLT.faktor(), 1, 3}) {
            Einstellung e = GuetemessungReihe.GEWAEHLT.mitFaktor(faktor);
            Lauf l = GuetemessungKind.starte("hd-f" + faktor, e, p, "1g", Map.of(), 15);
            GuetemessungKind.Zeile z = l.zeilen().get(0);
            assertEquals(GuetemessungGrossbild.FHD_BREITE + "x" + GuetemessungGrossbild.FHD_HOEHE, z.masse());
            assertTrue(z.laenge() > 1000, "Text erkannt");
            assertTrue(l.heapMax() <= 1024L * 1024 * 1024, "die zweite JVM lief mit hoechstens 1 GiB Heap");
            zeilen.add("Full HD " + e.kennung() + ": Dekodieren ms " + z.dekodierMs() + ", Vorbereiten ms "
                    + z.vorbereitungMs() + ", Erkennen ms " + z.erkennenMs() + ", Arbeitsspeicher Spitze MiB "
                    + l.spitzeArbeitsset() / 1048576 + ", zugesagt Spitze MiB " + l.spitzeZugesagt() / 1048576
                    + ", Heap Spitze MiB " + l.heapSpitze() / 1048576 + ", Kerne " + l.kerne());
        }
        DateiTestHilfe.schreibeMessung("t5/speicher-hd-" + GuetemessungReihe.GEWAEHLT.kennung() + ".txt", zeilen);
    }

    @Test
    void speicherUndZeit_25Megapixel_nurMitSystemeigenschaft_V12_AK39_AK74() throws IOException {
        Assumptions.assumeTrue(Boolean.getBoolean(EIGENSCHAFT_SPEICHER),
                "25-Megapixel-Laeufe nur mit -D" + EIGENSCHAFT_SPEICHER + "=true (uebersprungen)");
        Einstellung e = GuetemessungReihe.GEWAEHLT;
        List<String> z = new ArrayList<>();
        byte[] klein = PruefbildMaler.zeichne(List.of(MessBild.ZEILE_1), UmlautBilder.parameter()).bytes();
        Lauf leer = GuetemessungKind.starte("mp-basis", e, schreibeBilder("mp-basis", List.of(klein)),
                "1g", Map.of(), 15);
        z.add("Grundlast der zweiten JVM (kleines Bild): Arbeitsspeicher Spitze MiB " + leer.spitzeArbeitsset()
                / 1048576 + ", zugesagt MiB " + leer.spitzeZugesagt() / 1048576);
        String[] namen = {"duenn", "dicht"};
        List<byte[]> bilder = List.of(GuetemessungGrossbild.megapixel25Duenn(),
                GuetemessungGrossbild.megapixel25Dicht());
        for (int i = 0; i < 2; i++) {
            Lauf l = GuetemessungKind.starte("mp-" + namen[i], e, schreibeBilder("mp-" + namen[i],
                    List.of(bilder.get(i))), "1g", Map.of(), 30);
            GuetemessungKind.Zeile zl = l.zeilen().get(0);
            assertEquals("5000x5000", zl.masse());
            assertTrue(zl.laenge() > 0, "Text erkannt");
            z.add("25 Megapixel " + namen[i] + " " + e.kennung() + ": Dateigroesse Bytes " + bilder.get(i).length
                    + ", Dekodieren und Graustufen ms " + zl.dekodierMs() + ", Vorbereiten ms "
                    + zl.vorbereitungMs() + ", Erkennen ms " + zl.erkennenMs() + ", Zeichen " + zl.laenge()
                    + ", Arbeitsspeicher Spitze MiB " + l.spitzeArbeitsset() / 1048576 + ", zugesagt Spitze MiB "
                    + l.spitzeZugesagt() / 1048576 + ", Heap Spitze MiB " + l.heapSpitze() / 1048576
                    + ", Heap Grenze MiB " + l.heapMax() / 1048576);
        }
        DateiTestHilfe.schreibeMessung("t5/speicher-25mp-" + e.kennung() + ".txt", z);
    }
}
