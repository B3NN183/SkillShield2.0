package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Texterkennung;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [T] Die Anbindung mit der echten Texterkennung (datei-import-screenshots T-8; AK-16, AK-30 bis AK-32, N-15, N-44,
 * N-41). Braucht Tesseract mit {@code deu} und {@code eng} am festen Ort; fehlt es, werden die Tests uebersprungen
 * ("uebersprungen, nicht geprueft"), nie bestanden. Solange {@code jnidispatch.dll} nicht am festen Ort liegt (F-19),
 * laedt der Test die byte-gleiche Kopie unter {@code target}; die Rechte- und Besitzerpruefung des festen Ortes laeuft
 * dabei echt, nur der Ordner der Kopie gilt als geschuetzt. Die Tests lesen am festen Ort nur Attribute und kopieren
 * ein Modell in einen {@code @TempDir}; sie schreiben nie dorthin. Die Standardausgabe der nativen Bibliothek erfasst
 * nur die zweite JVM von T-12; hier wird nur der Fehlerstrom von Java beobachtet.
 */
class TesseractAnbindungEchtTest {

    private static final long EINE_MINUTE = 60_000_000_000L;
    private static final long FUENFZIG_MILLIS = 50_000_000L;
    private static final int GROSSES_BILD_ZEILEN = 45;
    private static final int ABGESCHNITTEN = 1_000;
    private static final int MINDEST_WOERTER = 8;
    private static final int VARIABLENPUFFER = 8;

    private static Path jna;

    @TempDir
    Path modelle;

    /** Echte Abfrage; der Ordner mit der Kopie von {@code jnidispatch.dll} gilt als geschuetzt. */
    private static final class HalbEcht implements OrtPruefung.Abfrage {
        private final OrtPruefung.Abfrage echt = OrtPruefung.echteAbfrage();
        private final UserPrincipal admin = new OrtTestHilfe.Gruppe(OrtTestHilfe.ADMIN_SID.hashCode());

        private boolean kopie(Path p) {
            return p.toAbsolutePath().startsWith(jna);
        }

        @Override
        public boolean istDatei(Path p) {
            return echt.istDatei(p);
        }

        @Override
        public boolean istOrdner(Path p) {
            return echt.istOrdner(p);
        }

        @Override
        public long groesse(Path p) throws IOException {
            return echt.groesse(p);
        }

        @Override
        public boolean schreibbar(Path p) {
            return !kopie(p) && echt.schreibbar(p);
        }

        @Override
        public UserPrincipal besitzer(Path p) throws IOException {
            return kopie(p) ? admin : echt.besitzer(p);
        }

        @Override
        public UserPrincipal konto(Path bezug, String name) throws IOException {
            return echt.konto(bezug, name);
        }
    }

    @BeforeAll
    static void vorbereiten() throws IOException {
        Assumptions.assumeTrue(TesseractOrt.vorhanden(),
                "uebersprungen, nicht geprueft: Tesseract mit deu und eng liegt nicht am festen Ort");
        jna = JnaTestOrt.ordner();
    }

    private static TesseractAnbindung anbindung() {
        return new TesseractAnbindung(new OrtPruefung(TesseractOrt.ORDNER, jna, new HalbEcht()));
    }

    private static Texterkennung.Ergebnis erkennen(Texterkennung t, MessBild.Bild b, long frist)
            throws DateiAbgelehnt {
        return t.erkennen(b.grau(), b.breite(), b.hoehe(), frist);
    }

    private static String ohneLeerraum(String s) {
        return s.replaceAll("\\s+", " ").strip();
    }

    private static DateiAbgelehnt mitModellordner(Path ordner) {
        MessBild.Bild b = MessBild.standard();
        return assertThrows(DateiAbgelehnt.class, () -> TesseractAnbindung.Nativ.erkennen(
                TesseractOrt.bibliothek().toString(), jna.toString(), ordner.toString(), b.grau(), b.breite(),
                b.hoehe(), Frist.ab(EINE_MINUTE)));
    }

    private void modell(String name, boolean echt, int bytes) throws IOException {
        Path ziel = modelle.resolve(name + ".traineddata");
        if (echt) {
            Files.copy(TesseractOrt.tessdata().resolve(name + ".traineddata"), ziel);
        } else {
            Files.write(ziel, new byte[bytes]);
        }
    }

    private void abgeschnitten(String name) throws IOException {
        byte[] ganz = Files.readAllBytes(TesseractOrt.tessdata().resolve(name + ".traineddata"));
        Files.write(modelle.resolve(name + ".traineddata"), Arrays.copyOf(ganz, ABGESCHNITTEN));
    }

    // ------------------------------------------------------------------------------------ Grundaufruf

    @Test
    void grundaufruf_erkenntDenProbetext_mitWoerternSicherheitenUndZeilen() throws DateiAbgelehnt {
        Texterkennung.Ergebnis e = erkennen(anbindung(), MessBild.standard(), EINE_MINUTE);
        String text = ohneLeerraum(e.text());
        assertTrue(text.contains("Server") && text.contains("Zertifikat"), "Probezeile 1 erkannt: " + text);
        assertTrue(text.contains("Konto") && text.contains("gesperrt"), "Probezeile 2 erkannt: " + text);
        assertTrue(e.wortSicherheit().length >= MINDEST_WOERTER, "Woerter: " + e.wortSicherheit().length);
        assertEquals(e.wortSicherheit().length, e.wortZeile().length);
        for (int s : e.wortSicherheit()) {
            assertTrue(s >= 0 && s <= 100, "Sicherheit im Bereich: " + s);
        }
        assertEquals(0, e.wortZeile()[0], "die Zeilennummer beginnt bei 0");
        int zeilen = 1;
        for (int i = 1; i < e.wortZeile().length; i++) {
            assertTrue(e.wortZeile()[i] >= e.wortZeile()[i - 1], "Zeilennummern fallen nie");
            if (e.wortZeile()[i] != e.wortZeile()[i - 1]) {
                zeilen++;
            }
        }
        assertEquals(2, zeilen, "zwei gezeichnete Zeilen");
    }

    @Test
    void grundaufruf_istWiederholbar_undSchreibtNichtsAufDenFehlerstromVonJava() throws DateiAbgelehnt {
        PrintStream alt = System.err;
        ByteArrayOutputStream puffer = new ByteArrayOutputStream();
        Texterkennung.Ergebnis a;
        Texterkennung.Ergebnis b;
        System.setErr(new PrintStream(puffer, true));
        try {
            a = erkennen(anbindung(), MessBild.standard(), EINE_MINUTE);
            b = erkennen(anbindung(), MessBild.standard(), EINE_MINUTE);
        } finally {
            System.setErr(alt);
        }
        assertEquals(a.text(), b.text());
        assertTrue(Arrays.equals(a.wortSicherheit(), b.wortSicherheit()));
        assertEquals(0, puffer.size(), "keine Zeile auf dem Fehlerstrom von Java");
    }

    @Test
    void dasUebergebeneBildBleibtUnveraendert() throws DateiAbgelehnt {
        MessBild.Bild b = MessBild.standard();
        byte[] kopie = b.grau().clone();
        erkennen(anbindung(), b, EINE_MINUTE);
        assertTrue(Arrays.equals(kopie, b.grau()));
    }

    // ------------------------------------------------------------------------------------ Frist

    @Test
    void fristVonFuenfzigMillisekunden_anEinemGrossenBild_istM21_ohneText() {
        MessBild.Bild gross = MessBild.gross(GROSSES_BILD_ZEILEN);
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> erkennen(anbindung(), gross, FUENFZIG_MILLIS));
        assertEquals(Ablehnung.ZU_AUFWENDIG, e.grund());
        assertEquals("ZU_AUFWENDIG", e.getMessage(), "kein Text im Ergebnis, nichts in der Ausnahme");
    }

    // ------------------------------------------------------------------------------------ Modelle

    @Test
    void ordnerNurMitEng_istM25_mitDeu() throws IOException {
        modell("eng", true, 0);
        DateiAbgelehnt e = mitModellordner(modelle);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, e.grund());
        assertEquals(SprachPruefung.DEU, e.zahl());
    }

    @Test
    void ordnerNurMitDeu_istM25_mitEng() throws IOException {
        modell("deu", true, 0);
        assertEquals(SprachPruefung.ENG, mitModellordner(modelle).zahl());
    }

    @Test
    void leererModellordner_istM25_mitBeiden() {
        DateiAbgelehnt e = mitModellordner(modelle);
        assertEquals(Ablehnung.SPRACHMODELL_FEHLT, e.grund());
        assertEquals(SprachPruefung.BEIDE, e.zahl());
    }

    @Test
    void abgeschnittenesDeutsch_istM25_mitDeu() throws IOException {
        abgeschnitten("deu");
        modell("eng", true, 0);
        assertEquals(SprachPruefung.DEU, mitModellordner(modelle).zahl());
    }

    @Test
    void abgeschnittenesEnglisch_istM25_mitEng() throws IOException {
        modell("deu", true, 0);
        abgeschnitten("eng");
        assertEquals(SprachPruefung.ENG, mitModellordner(modelle).zahl());
    }

    @Test
    void beideAbgeschnitten_oderLeer_sindM25_mitBeiden() throws IOException {
        abgeschnitten("deu");
        modell("eng", false, 0);
        assertEquals(SprachPruefung.BEIDE, mitModellordner(modelle).zahl());
    }

    @Test
    void nachBehebungDesModellsWirdBeimNaechstenBildErkannt() throws IOException, DateiAbgelehnt {
        modell("eng", true, 0);
        assertEquals(SprachPruefung.DEU, mitModellordner(modelle).zahl());
        modell("deu", true, 0);
        MessBild.Bild b = MessBild.standard();
        Texterkennung.Ergebnis e = TesseractAnbindung.Nativ.erkennen(TesseractOrt.bibliothek().toString(),
                jna.toString(), modelle.toString(), b.grau(), b.breite(), b.hoehe(), Frist.ab(EINE_MINUTE));
        assertTrue(ohneLeerraum(e.text()).contains("Server"));
    }

    // ------------------------------------------------------------------------------------ Einstellungen (N-44)

    private static long boolWert(TessCApi api, Pointer h, String name) {
        try (Memory wert = new Memory(VARIABLENPUFFER)) {
            wert.clear();
            assertEquals(1, api.TessBaseAPIGetBoolVariable(h, TesseractProbe.z(name), wert), "Variable gibt es");
            return wert.getInt(0L);
        }
    }

    @Test
    void nachDemInitSindDieWoerterbuecherAus_dieVoreinstellungHatSie() throws IOException {
        TessCApi api = TesseractProbe.laden(TesseractOrt.bibliothek());
        TesseractAnbindung.Nativ.Tess produkt = Native.load(TesseractOrt.bibliothek().toString(),
                TesseractAnbindung.Nativ.Tess.class);
        List<Memory> halter = new ArrayList<>();
        Pointer h = produkt.TessBaseAPICreate();
        Pointer kontrolle = api.TessBaseAPICreate();
        try {
            assertEquals(0, api.TessBaseAPIInit3(kontrolle, TesseractProbe.z(TesseractOrt.tessdata().toString()),
                    TesseractProbe.z("deu+eng")));
            assertEquals(1, boolWert(api, kontrolle, "load_system_dawg"), "Voreinstellung: Woerterbuch an");
            assertEquals(1, boolWert(api, kontrolle, "load_freq_dawg"), "Voreinstellung: Woerterbuch an");
            try {
                TesseractAnbindung.Nativ.initialisieren(produkt, h, TesseractOrt.tessdata().toString(), halter);
            } catch (DateiAbgelehnt e) {
                throw new AssertionError("Init des Produkts schlug fehl: " + e.grund());
            }
            assertEquals(0, boolWert(api, h, "load_system_dawg"), "Produkt: Systemwoerterbuch aus");
            assertEquals(0, boolWert(api, h, "load_freq_dawg"), "Produkt: Haeufigkeitswoerterbuch aus");
        } finally {
            api.TessBaseAPIEnd(h);
            api.TessBaseAPIDelete(h);
            api.TessBaseAPIEnd(kontrolle);
            api.TessBaseAPIDelete(kontrolle);
            halter.forEach(Memory::close);
        }
    }

    // ------------------------------------------------------------------------------------ fester Ort

    @Test
    void derFesteOrtOhneJnidispatch_istM24_mitDenEchtenRechten() {
        Assumptions.assumeFalse(JnaTestOrt.amFestenOrt(),
                "uebersprungen, nicht geprueft: jnidispatch.dll liegt schon am festen Ort");
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> OrtPruefung.festerOrt().pruefen());
        assertEquals(Ablehnung.TEXTERKENNUNG_FEHLT, e.grund());
    }

    @Test
    void derStandardwegAmFestenOrt_erkenntDenProbetext() throws DateiAbgelehnt {
        Assumptions.assumeTrue(JnaTestOrt.amFestenOrt(),
                "uebersprungen, nicht geprueft: jnidispatch.dll liegt nicht am festen Ort (F-19)");
        Texterkennung.Ergebnis e = erkennen(new TesseractAnbindung(), MessBild.standard(), EINE_MINUTE);
        assertNotEquals(0, e.wortSicherheit().length);
        assertTrue(ohneLeerraum(e.text()).contains("Zertifikat"));
    }
}
