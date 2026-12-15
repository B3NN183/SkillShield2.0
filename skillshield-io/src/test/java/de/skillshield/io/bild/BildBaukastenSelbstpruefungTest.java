package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildLeckStellen.Erwartung;
import de.skillshield.io.bild.BildLeckStellen.Stelle;
import de.skillshield.io.bild.BoeseBilder.Boese;
import de.skillshield.io.bild.BoeseBilder.Stufe;
import de.skillshield.io.bild.ZufallsBilder.ZufallsBild;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Selbstpruefung der Pruefbilder (datei-import-screenshots T-3, AK-76 bis AK-78, Plan D-29): Die gueltigen Dateien
 * liest der unabhaengige Leser des JDK ({@link JdkLeser}) mit den Massen aus den Bytes; die ungueltigen tragen ihren
 * Fehler wirklich (Nachweis aus dem Rohleser), und der Leser lehnt sie ab oder liest sie anders als das Produkt es
 * darf (er entscheidet nicht fuer das Produkt; seine Abweichung wird nur gemessen und nie ausgenutzt). Dazu: Zahl und
 * Form der Dateien, die Importe der Baukaesten (kein Bildpaket des JDK, keine Texterkennung) und die Zufallsbilder.
 */
class BildBaukastenSelbstpruefungTest {

    /** Ab dieser Pixelzahl wird nur der Kopf gelesen (kein Dekodieren eines Riesenbildes im Selbsttest). */
    private static final long PIXEL_GRENZE_VOLL = 26_000_000L;

    private static boolean istPng(Boese b) {
        return b.endung().equals("png");
    }

    private static long pixel(byte[] d) {
        long[] m = BildRohleser.pngMasse(d);
        if (m != null) {
            return m[0] * m[1];
        }
        int[] j = BildRohleser.jpegMasse(d);
        return j == null ? 0 : (long) j[0] * j[1];
    }

    // ------------------------------------------------------------------------------------------- Form der Listen

    @Test
    void boeseBilder_mindestensVierzig_eindeutigUndMitGenauEinemSollwert() {
        List<Boese> alle = BoeseBilder.alle();
        long boese = alle.stream().filter(b -> !b.gueltig()).count();
        assertTrue(boese >= 40, "boese Dateien: " + boese);
        assertTrue(alle.size() >= 80, "alle Dateien: " + alle.size());
        Set<String> namen = new HashSet<>();
        Set<String> erlaubt = Set.of("GELADEN", "M-3", "M-4", "M-7", "M-23");
        for (Boese b : alle) {
            assertTrue(namen.add(b.name()), "doppelter Name " + b.name());
            assertTrue(erlaubt.contains(b.erwartung()), b.name() + ": " + b.erwartung());
            assertTrue(Set.of(5, 10, 30).contains(b.fristSekunden()), b.name());
            assertEquals(b.gueltig(), b.erwartung().equals("GELADEN"), b.name());
            assertEquals(b.gueltig(), b.stufe() == Stufe.KEINE, b.name());
            assertTrue(b.endung().equals("png") || b.endung().equals("jpg"), b.name());
            assertTrue(b.auchErlaubt() == null || b.name().equals("adam7-5000x5000"), b.name());
        }
        Set<String> gruppen = new HashSet<>();
        alle.forEach(b -> gruppen.add(b.gruppe()));
        assertTrue(gruppen.containsAll(Set.of("Kopf", "Masse", "Bloecke", "Pruefsummen", "Abschneiden", "Varianten",
                "Bomben", "Metadaten", "Palette", "Gueltig", "Tabellen", "Formfehler")), gruppen.toString());
        long dekodierer = alle.stream().filter(b -> b.stufe() == Stufe.DEKODIERER).count();
        assertEquals(19, dekodierer, "Dateien der Stufe DEKODIERER");
        assertTrue(alle.stream().filter(b -> b.stufe() == Stufe.DEKODIERER)
                .allMatch(b -> b.gruppe().equals("Tabellen") && b.fristSekunden() == 5 && b.erwartung().equals("M-7")));
    }

    @Test
    void jedeDateiTraegtIhrenFehlerOderIhreGrenzeigenschaft() {
        List<String> ohneNachweis = new ArrayList<>();
        for (Boese b : BoeseBilder.alle()) {
            byte[] d = b.datei().get();
            if (!b.nachweis().test(d)) {
                ohneNachweis.add(b.name());
            }
            assertTrue(d.length <= 14 * BoeseBilder.MIB, b.name() + " ist zu gross");
        }
        assertEquals(List.of(), ohneNachweis);
    }

    @Test
    void dateienEntstehenDeterministischUndSindKeineGleichen() {
        List<Boese> eins = BoeseBilder.alle();
        List<Boese> zwei = BoeseBilder.alle();
        java.util.Map<String, String> hashes = new java.util.HashMap<>();
        List<String> gleiche = new ArrayList<>();
        for (int i = 0; i < eins.size(); i++) {
            byte[] a = eins.get(i).datei().get();
            byte[] b = zwei.get(i).datei().get();
            assertTrue(Arrays.equals(a, b), eins.get(i).name());
            String vorher = hashes.put(DateiTestHilfe.sha256(a), eins.get(i).name());
            if (vorher != null) {
                gleiche.add(vorher + " = " + eins.get(i).name());
            }
        }
        assertEquals(List.of("kopf-leer-png = kopf-leer-jpg", "kopf-text-als-png = kopf-text-als-jpg"), gleiche,
                "nur die Dateien ohne Bildkopf sind unter beiden Endungen gleich");
    }

    @Test
    void grenzpaare_liegenGenauAnDerGrenze() {
        Set<String> gesehen = new HashSet<>();
        for (Boese b : BoeseBilder.alle()) {
            long px = pixel(b.datei().get());
            if (b.name().equals("masse-5000x5000-png")) {
                assertEquals(25_000_000L, px);
                gesehen.add(b.name());
            }
            if (b.name().equals("masse-5101x4901-png") || b.name().equals("masse-5101x4901-jpeg")) {
                assertEquals(25_000_001L, px);
                gesehen.add(b.name());
            }
            if (b.name().equals("masse-20x20-png")) {
                assertEquals(400L, px);
                gesehen.add(b.name());
            }
        }
        assertEquals(Set.of("masse-5000x5000-png", "masse-5101x4901-png", "masse-5101x4901-jpeg", "masse-20x20-png"),
                gesehen, "alle vier Grenzdateien sind vorhanden");
    }

    // ------------------------------------------------------------------------------------------- JDK-Leser

    @Test
    void alleGueltigenDateienLiestDerJdkLeserMitDenMassenAusDenBytes() {
        List<String> fehler = new ArrayList<>();
        int gelesen = 0;
        for (Boese b : BoeseBilder.alle()) {
            if (!b.gueltig()) {
                continue;
            }
            byte[] d = b.datei().get();
            long px = pixel(d);
            boolean voll = px <= PIXEL_GRENZE_VOLL;
            JdkLeser.Ergebnis e = voll ? JdkLeser.lese(d, istPng(b)) : JdkLeser.masse(d, istPng(b));
            long[] m = istPng(b) ? BildRohleser.pngMasse(d)
                    : new long[] {BildRohleser.jpegMasse(d)[1], BildRohleser.jpegMasse(d)[0]};
            boolean gut = e.art() == (voll ? JdkLeser.Art.GELESEN : JdkLeser.Art.NUR_MASSE) && e.breite() == m[0]
                    && e.hoehe() == m[1] && e.warnungen() == 0;
            if (!gut) {
                fehler.add(b.name() + ": " + e.zeile());
            }
            gelesen++;
        }
        assertEquals(List.of(), fehler);
        assertTrue(gelesen >= 40, "gelesene gueltige Dateien: " + gelesen);
    }

    @Test
    void gueltigeLeckstellenLiestDerJdkLeser_ungueltigeNachweislichNicht() {
        List<String> fehler = new ArrayList<>();
        for (Stelle s : BildLeckStellen.alle()) {
            byte[] d = s.datei().get();
            boolean png = s.endung().equals("png");
            JdkLeser.Ergebnis e = JdkLeser.lese(d, png);
            if (s.erwartung() == Erwartung.NICHT_UEBERNOMMEN
                    && (e.art() != JdkLeser.Art.GELESEN || e.warnungen() != 0)) {
                fehler.add(s.name() + ": " + e.zeile());
            }
        }
        assertEquals(List.of(), fehler);
    }

    @Test
    void ungueltigeDateien_derLeserLehntAbOderLiestAnders_nichtImmerEinfachSoWieDasProdukt() throws IOException {
        List<String> zeilen = new ArrayList<>();
        List<String> dekodierer = new ArrayList<>();
        int abgelehnt = 0;
        int gelesen = 0;
        List<String> kopfNichtAbgelehnt = new ArrayList<>();
        for (Boese b : BoeseBilder.alle()) {
            if (b.gueltig()) {
                continue;
            }
            byte[] d = b.datei().get();
            boolean png = istPng(b);
            boolean voll = pixel(d) <= 4_000_000L && d.length > 0;
            JdkLeser.Ergebnis e = d.length == 0 ? new JdkLeser.Ergebnis(JdkLeser.Art.ABGELEHNT, 0, 0, 0, 0,
                    "leer", 0) : voll ? JdkLeser.lese(d, png) : JdkLeser.masse(d, png);
            zeilen.add(b.name() + " | " + b.erwartung() + " | " + e.zeile());
            if (b.stufe() == Stufe.DEKODIERER) {
                String urteil = e.art() == JdkLeser.Art.ABGELEHNT ? "abgelehnt"
                        : e.art() == JdkLeser.Art.GELESEN && e.warnungen() > 0 ? "gelesen mit Warnung"
                        : e.art() == JdkLeser.Art.GELESEN ? "gelesen OHNE Warnung" : e.art().toString();
                dekodierer.add(b.name() + " | " + urteil + " | " + e.zeile());
                // Eine Datei der Stufe DEKODIERER muss der JDK-Leser ablehnen oder mit Warnung lesen; liest er sie
                // ohne Warnung, kann der Dekodierer sie nie ablehnen und die Stufe muss VORPRUEFUNG sein.
                assertTrue(e.art() == JdkLeser.Art.ABGELEHNT || e.art() == JdkLeser.Art.GELESEN && e.warnungen() > 0,
                        b.name() + " traegt Stufe DEKODIERER, der JDK-Leser liest sie aber ohne Warnung: " + urteil);
            }
            if (e.art() == JdkLeser.Art.ABGELEHNT) {
                abgelehnt++;
            } else if (e.art() == JdkLeser.Art.GELESEN) {
                gelesen++;
            }
            assertNotEquals(JdkLeser.Art.SPEICHER, e.art(), b.name() + " bringt den Leser an die Speichergrenze");
            assertNotEquals(JdkLeser.Art.ZEIT, e.art(), b.name() + " haengt den Leser");
            if (b.gruppe().equals("Kopf") && e.art() != JdkLeser.Art.ABGELEHNT) {
                kopfNichtAbgelehnt.add(b.name() + ": " + e.zeile());
            }
        }
        DateiTestHilfe.schreibeMessung("bild-t3-selbstpruefung-jdk-leser.txt", zeilen);
        DateiTestHilfe.schreibeMessung("bild-t3-dekodierer-jdk-leser.txt", dekodierer);
        assertEquals(List.of(), kopfNichtAbgelehnt, "Dateien mit falschem Kopf liest der JDK-Leser nicht");
        assertTrue(abgelehnt >= 20, "abgelehnt: " + abgelehnt);
        assertTrue(abgelehnt + gelesen > 40, "gelesen oder abgelehnt: " + (abgelehnt + gelesen));
    }

    // ------------------------------------------------------------------------------------------- Zufallsbilder

    @Test
    void zufallsbilder_zweihundert_festeStartzahl_nurEinEingriff_beideFormate() {
        List<ZufallsBild> eins = ZufallsBilder.alle();
        List<ZufallsBild> zwei = ZufallsBilder.alle();
        assertEquals(200, eins.size());
        assertEquals(20261215L, ZufallsBilder.STARTZAHL);
        Set<String> arten = new HashSet<>();
        Set<String> formate = new HashSet<>();
        Set<String> vorlagen = new HashSet<>();
        for (int i = 0; i < eins.size(); i++) {
            ZufallsBild z = eins.get(i);
            assertEquals(i + 1, z.nr());
            assertTrue(Arrays.equals(z.bytes(), zwei.get(i).bytes()), "Zufall " + z.nr() + " wiederholbar");
            assertFalse(Arrays.equals(z.bytes(), z.original()), "Zufall " + z.nr() + " unterscheidet sich");
            assertTrue(z.bytes().length >= 1 && z.bytes().length <= BoeseBilder.MIB, "Zufall " + z.nr());
            assertTrue(BildRohleser.istPng(z.original()) || BildRohleser.istJpeg(z.original()), z.vorlage());
            arten.add(z.art());
            formate.add(z.endung());
            vorlagen.add(z.vorlage());
        }
        assertEquals(Set.of("png", "jpg"), formate);
        assertTrue(arten.size() >= 8, "Arten des Eingriffs: " + arten);
        assertTrue(vorlagen.size() >= 10, "Vorlagen: " + vorlagen.size());
    }

    @Test
    void zufallsVorlagen_lesenGueltigMitDemJdkLeser() {
        Set<String> gesehen = new HashSet<>();
        for (ZufallsBild z : ZufallsBilder.alle()) {
            if (gesehen.add(z.vorlage())) {
                JdkLeser.Ergebnis e = JdkLeser.lese(z.original(), z.endung().equals("png"));
                assertEquals(JdkLeser.Art.GELESEN, e.art(), z.vorlage() + " " + e.zeile());
                assertEquals(0, e.warnungen(), z.vorlage());
            }
        }
        assertTrue(gesehen.size() >= 10);
    }

    // ------------------------------------------------------------------------------------------- Leckstellen

    @Test
    void leckstellen_mindestensDreissig_markeSteht_markenEindeutig() {
        List<Stelle> alle = BildLeckStellen.alle();
        assertTrue(alle.size() >= 30, "Stellen (Metadaten-Teil): " + alle.size());
        Set<String> marken = new HashSet<>();
        Set<String> namen = new HashSet<>();
        List<String> ohneMarke = new ArrayList<>();
        for (int i = 0; i < alle.size(); i++) {
            Stelle s = alle.get(i);
            assertEquals(i + 1, s.nr(), "Nummern ohne Luecke");
            assertTrue(marken.add(s.marke()), "Marke doppelt: " + s.name());
            assertTrue(namen.add(s.name()), "Name doppelt: " + s.name());
            if (!s.nachweis().test(s.datei().get())) {
                ohneMarke.add(s.name());
            }
            assertTrue(s.marke().equals(BildLeckStellen.marke(s.nr())) || s.marke().startsWith("LECK-"), s.name());
            assertTrue(s.endung().equals("png") || s.endung().equals("jpg"), s.name());
        }
        assertEquals(List.of(), ohneMarke, "die Marke steht in jeder Datei an ihrer Stelle");
        assertEquals("lecktest-07@example.org", BildLeckStellen.marke(7));
        long nichtUebernommen = alle.stream().filter(s -> s.erwartung() == Erwartung.NICHT_UEBERNOMMEN).count();
        assertTrue(nichtUebernommen >= 30, "nicht uebernommen: " + nichtUebernommen);
    }

    @Test
    void leckstellenAbgedeckt_exifFelderEinzeln_undAlleBlockarten() {
        Set<String> namen = new HashSet<>();
        BildLeckStellen.alle().forEach(s -> namen.add(s.name()));
        for (String n : List.of("exif-bildbeschreibung", "exif-kamerahersteller", "exif-kameramodell", "exif-software",
                "exif-autor", "exif-urheber", "exif-benutzerkommentar", "exif-seriennummer", "exif-aufnahmezeit",
                "exif-gps-verfahren", "exif-gps-ortsangabe", "exif-vorschaubild", "jpeg-kommentar", "jpeg-iptc",
                "jpeg-xmp", "jpeg-farbprofil-name", "png-text", "png-ztxt", "png-itxt", "png-itxt-komprimiert",
                "png-exif", "png-zeit", "png-farbprofil-name", "png-palettenvorschlag-name", "png-nach-iend",
                "jpeg-nach-eoi", "png-apng-zweites-einzelbild")) {
            assertTrue(namen.contains(n), "Stelle fehlt: " + n);
        }
    }

    // ------------------------------------------------------------------------------------------- AK-78

    /** Namen, die in den Quellen der Baukaesten fehlen muessen (zusammengesetzt, damit der Test sie nicht traegt). */
    private static final List<String> VERBOTEN = List.of("javax." + "imageio", "java.awt", "sourceforge." + "tess4j",
            "sourceforge." + "lept4j", "com.sun." + "jna");

    private static final List<String> QUELLEN = List.of("BildBaukasten.java", "BildRohleser.java", "BoeseBilder.java",
            "ZufallsBilder.java", "BildLeckStellen.java");

    @Test
    void baukaestenUndPruefdateien_benutzenWederDasBildpaketDesJdkNochEineBibliothek() throws IOException {
        Path ordner = Path.of("src", "test", "java", "de", "skillshield", "io", "bild");
        for (String q : QUELLEN) {
            String text = Files.readString(ordner.resolve(q), StandardCharsets.UTF_8);
            for (String v : VERBOTEN) {
                assertFalse(text.contains(v), q + " enthaelt " + v);
            }
        }
        assertTrue(Files.readString(ordner.resolve("JdkLeser.java"), StandardCharsets.UTF_8)
                .contains("javax." + "imageio"), "nur der Leser benutzt das Bildpaket");
    }
}
