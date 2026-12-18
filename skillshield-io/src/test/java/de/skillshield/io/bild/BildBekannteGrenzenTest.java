package de.skillshield.io.bild;

import static de.skillshield.io.bild.VorpruefungHilfe.angenommen;
import static de.skillshield.io.bild.VorpruefungHilfe.meldung;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.Ausgabe;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.Texterkennung;
import de.skillshield.io.Ziel;
import de.skillshield.io.bild.BildBaukasten.Block;
import de.skillshield.io.bild.BildBaukasten.Jpeg;
import de.skillshield.io.bild.BildBaukasten.Png;
import de.skillshield.io.bild.BildBaukasten.Segment;
import de.skillshield.io.pdf.PdfBaukasten;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die bekannten Grenzen G-99 bis G-119 des Features datei-import-screenshots, die sich mit fester Ausgabe der
 * Texterkennung belegen lassen [L] (T-14, AK-83; die Nummern sind die Nummern 71 bis 86 der Anforderung plus G-115 bis
 * G-119 der Architektur). Je Grenze ein Test {@code bekannteGrenzeG<n>_...}, der das benannte Verhalten pruefen muss:
 * G-99 und G-110 (nur Text, nie ein Bild, kein Schwaerzen), G-100 (die Erkennung irrt, nichts wird korrigiert), G-102
 * (Schwellen), G-105 (keine Abbruchtaste), G-108 (Formate, Masse, Transparenz), G-109 (Metadaten), G-112 (gescannte
 * PDF-Seiten), G-115 (strenger Aufbau), G-116 (haengende Erkennung), G-118 (Vergroesserung bis zur Pixelgrenze) und
 * G-119 (Farbprofile). Mit echter Erkennung [T] belegt {@code BildBekannteGrenzenEchtTest}: G-101, G-103, G-106, G-107,
 * G-114 und G-117. G-104 und G-121 bis G-123 haben ihre Tests in {@code BildEinordnungTest}, {@code BildGueteTest} und
 * {@code BildLaufzeitTest}, G-120 und G-124 in {@code BildOrtGrenzenTest}, G-111 und G-113 stehen als Quelltext- und
 * Dokumentenpruefung in der app ({@code BildGrenzenDokumenteTest}), G-125 in {@code SitzungBildTest} (ui). Alle Werte
 * sind erfunden; alle Dateien liegen in {@code @TempDir}.
 */
class BildBekannteGrenzenTest {

    private static final String MARKE = "metadatenmarke-qz4";
    private static final int KLEIN = 24;
    private static final int M7 = Ablehnung.UNGUELTIG.nummer();
    private static final int M21 = Ablehnung.ZU_AUFWENDIG.nummer();
    private static final int M23 = Ablehnung.BILDMASSE.nummer();
    private static final int M26 = Ablehnung.NICHT_SICHER_LESBAR.nummer();
    private static final int WEISS = 255;
    private static final int UNSICHER_ZEHN = 10;
    private static final long KURZ_NANOS = TimeUnit.MILLISECONDS.toNanos(100);
    private static final long MAX_WARTEN_MS = BildFassadeHilfe.WARTEN_MS;
    private static final String PNG = "png";
    private static final String JPG = "jpg";

    @TempDir
    Path wurzel;

    private final List<FesteTexterkennung> haengende = new ArrayList<>();

    @AfterEach
    void raeumeAuf() throws InterruptedException {
        haengende.forEach(FesteTexterkennung::freigeben);
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS), "kein haengender Faden nach dem Test");
    }

    private static Function<String, List<Finding>> scanner() {
        return DateiTestHilfe.standard();
    }

    private static boolean hatFund(String text, String wert) {
        return scanner().apply(text).stream().anyMatch(f -> f.originalValue().equals(wert));
    }

    private static Finding vonHand(String text, String wert) {
        int von = text.indexOf(wert);
        return Finding.manual(FindingType.TEXT, wert, von, von + wert.length());
    }

    private Path datei(String name, byte[] bytes) throws IOException {
        return Files.write(wurzel.resolve(name), bytes);
    }

    // ------------------------------------------------------------------------------------------------ G-99, G-110

    @Test
    void bekannteGrenzeG99_nurTextNieEinBild_auchDieRueckuebersetzungLiefertKeinBild() throws Exception {
        String text = "Server " + BildTestwerte.host(0) + " antwortet nicht";
        Path quelle = datei("quelle.png", BildFassadeHilfe.png());
        GeladeneDatei d = Dateien.laden(Dateiquelle.aus(quelle.toString()), FesteTexterkennung.fest(text));
        assertEquals(Dateiformat.PNG, d.format());
        assertEquals(Dateiformat.TXT, d.format().ausgabe(), "die Ausgabe eines Bildes ist eine Textdatei");

        List<Finding> funde = scanner().apply(d.text());
        assertFalse(funde.isEmpty(), "Vorbedingung: der Servername ist ein Fund");
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), scanner(), Set.of());
        assertEquals(r.text(), new String(a.bytes(), StandardCharsets.UTF_8), "die Ausgabe ist der Text");
        assertFalse(BildRohleser.istPng(a.bytes()) || BildRohleser.istJpeg(a.bytes()), "kein Bild");

        // das Ziel muss eine Textdatei sein: eine Bildendung lehnt das Programm ab (M-16), .txt geht
        List<Dateiquelle> quellen = List.of(Dateiquelle.aus(quelle.toString()));
        for (String endung : List.of(".png", ".jpg", ".jpeg")) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateien.zielPruefen(
                    wurzel.resolve("ziel" + endung).toString(), Dateiformat.PNG, quellen));
            assertEquals(Ablehnung.ZIEL, e.grund(), endung);
        }
        Ziel ziel = Dateien.zielPruefen(wurzel.resolve("ziel.txt").toString(), Dateiformat.PNG, quellen);
        assertNotNull(ziel, "ein Ziel .txt wird angenommen");

        // auch die Rueckuebersetzung liefert keine Bilddatei: sie wird fuer ein Bild abgelehnt (M-22)
        DateiAbgelehnt zurueck = assertThrows(DateiAbgelehnt.class, () -> Dateien.zurueckuebersetzt(d, r.mapping()));
        assertEquals(Ablehnung.PDF_NICHT_ZURUECK, zurueck.grund());
    }

    @Test
    void bekannteGrenzeG110_keinSchwaerzenImBild_dasOriginalBleibtUndEsEntstehtNurText() throws Exception {
        String host = BildTestwerte.host(1);
        byte[] original = BildFassadeHilfe.png();
        Path quelle = datei("quelle.png", original.clone());
        GeladeneDatei d = Dateien.laden(Dateiquelle.aus(quelle.toString()), FesteTexterkennung.fest("Server " + host));
        List<Finding> funde = scanner().apply(d.text());
        assertTrue(funde.stream().anyMatch(f -> f.originalValue().equals(host)), "Vorbedingung: ein Fund");
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(d.text(), funde);
        Ausgabe a = Dateien.pseudonymisiert(d, r.text(), funde, r.mapping(), scanner(), Set.of());
        Ziel ziel = Dateien.zielPruefen(wurzel.resolve("ausgabe.txt").toString(), Dateiformat.PNG,
                List.of(Dateiquelle.aus(quelle.toString())));
        Dateien.schreiben(ziel, a.bytes(), false);

        assertArrayEquals(original, Files.readAllBytes(quelle), "das Originalbild bleibt unveraendert");
        try (Stream<Path> s = Files.list(wurzel)) {
            assertEquals(Set.of("quelle.png", "ausgabe.txt"), s.map(p -> p.getFileName().toString())
                    .collect(Collectors.toSet()), "es entsteht nur eine Textdatei, kein zweites Bild");
        }
        String ausgabe = Files.readString(wurzel.resolve("ausgabe.txt"), StandardCharsets.UTF_8);
        assertFalse(ausgabe.contains(host), "der Wert fehlt im Text; das Bild selbst wird nicht geschwaerzt");
        assertTrue(ausgabe.contains("[["), "an seiner Stelle steht ein Platzhalter im Text");
    }

    // ------------------------------------------------------------------------------------------------ G-100

    @Test
    void bekannteGrenzeG100_dieErkennungIrrt_einFalschGelesenerWertWirdNichtKorrigiert() throws Exception {
        String passwort = BildTestwerte.passwort(0);
        String richtig = "Passwort: " + passwort;
        assertTrue(hatFund(richtig, passwort), "Vorbedingung: richtig gelesen ist das Kennwort ein Fund");

        // das Kontextwort wird falsch gelesen (Null statt o): der Wert wird nicht mehr als Kennwort erkannt
        String gelesenesStichwort = "Passw0rt: " + passwort;
        BildDatei.Ergebnis e1 = BildFassadeHilfe.lesen(gelesenesStichwort);
        assertEquals(gelesenesStichwort, e1.text(), "das Programm korrigiert nichts");
        assertFalse(hatFund(e1.text(), passwort), "G-100: der falsch gelesene Zusammenhang wird nicht erkannt");

        // der Wert selbst wird falsch gelesen (Buchstabe O statt Null): von Hand markiert, ersetzt das Programm ihn
        String gelesenerWert = passwort.replace('0', 'O');
        assertNotEquals(passwort, gelesenerWert);
        String gelesen = "Passwort: " + gelesenerWert;
        BildDatei.Ergebnis e2 = BildFassadeHilfe.lesen(gelesen);
        assertEquals(gelesen, e2.text(), "der entstellte Wert steht genau so im Text");
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(e2.text(), List.of(vonHand(e2.text(),
                gelesenerWert)));
        assertFalse(r.text().contains(gelesenerWert), "nach dem Markieren von Hand fehlt der gelesene Wert");
        // die Rueckuebersetzung liefert den GELESENEN Wert, nicht den, der auf dem Bild steht
        String zurueck = new Reidentifier().restore(r.text(), r.mapping()).text();
        assertEquals(gelesen, zurueck);
        assertFalse(zurueck.contains(passwort), "der Wert auf dem Bild kommt nicht zurueck");
    }

    // ------------------------------------------------------------------------------------------------ G-102

    @Test
    void bekannteGrenzeG102_dieSchwellenSindFestlegungen_unsichereWoerterWerdenNurGezaehlt() throws Exception {
        assertEquals(60, BildEinordnung.SICHER_AB);
        assertEquals(UNSICHER_ZEHN, BildEinordnung.MIN_WOERTER_FUER_ANTEIL);
        // genau die Haelfte unsicher ist keine Ablehnung, mehr als die Haelfte ist M-26 (ab 10 Woertern)
        BildDatei.Ergebnis haelfte = BildFassadeHilfe.lesen(FesteTexterkennung.mitAnteil(UNSICHER_ZEHN, 5));
        assertEquals(5, haelfte.bericht().unsichereWoerter(), "die unsicheren Woerter werden gezaehlt");
        assertFalse(haelfte.text().contains("?") || haelfte.text().contains("*"), "und nicht im Text markiert");
        assertEquals(M26, BildFassadeHilfe.meldung(FesteTexterkennung.mitAnteil(UNSICHER_ZEHN, 6)));
        DateiAbgelehnt e = BildFassadeHilfe.abgelehnt(FesteTexterkennung.mitAnteil(UNSICHER_ZEHN, 6));
        assertEquals(6, e.zahl());
        assertEquals(UNSICHER_ZEHN, e.gesamt());
        // unter zehn Woertern gibt es die Ablehnung nach dem Anteil nicht, auch wenn alle unsicher sind
        assertEquals(9, BildFassadeHilfe.lesen(FesteTexterkennung.mitAnteil(9, 9)).bericht().unsichereWoerter());
        // ein falsch gelesenes Wort kann mit hoher Sicherheit gelesen werden: es zaehlt nicht als unsicher
        String entstellt = "Passwort: " + BildTestwerte.passwort(0).replace('0', 'O');
        BildDatei.Ergebnis hoch = BildFassadeHilfe.lesen(FesteTexterkennung.fest(entstellt));
        assertEquals(0, hoch.bericht().unsichereWoerter(), "das entstellte Wort gilt als sicher");
        assertEquals(entstellt, hoch.text());
    }

    // ------------------------------------------------------------------------------------------------ G-105, G-116

    private static Runnable bisBeginn(FesteTexterkennung t) {
        return () -> {
            try {
                assertTrue(t.warteAufBeginn(MAX_WARTEN_MS), "die Erkennung hat begonnen");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
    }

    /** Liest das kleine Bild; die Fassade wartet nach dem Beginn der Erkennung nur 100 ms plus den Nachlauf. */
    private static DateiAbgelehnt lesenBisZurMeldung(FesteTexterkennung t) {
        SteuerFrist f = SteuerFrist.fuerLesen(-1, KURZ_NANOS, bisBeginn(t));
        return assertThrows(DateiAbgelehnt.class,
                () -> BildDatei.lesen(BildFassadeHilfe.png(), Kernbild.Art.PNG, t, f));
    }

    private FesteTexterkennung haengend() {
        FesteTexterkennung t = FesteTexterkennung.haengend("haengender Text");
        haengende.add(t);
        return t;
    }

    @Test
    void bekannteGrenzeG105_keineAbbruchtaste_nurDieFristBeendetDasErkennen() {
        assertEquals(60, BildDatei.MAX_DAUER_SEKUNDEN);
        // kein Aufruf der Fassade, der Dateien oder der Texterkennung heisst oder wirkt wie ein Abbruch
        for (Class<?> klasse : List.of(BildDatei.class, Dateien.class, Texterkennung.class)) {
            for (Method m : klasse.getMethods()) {
                String name = m.getName().toLowerCase(Locale.ROOT);
                assertFalse(name.contains("abbr") || name.contains("cancel") || name.contains("stop")
                        || name.contains("unterbr"), klasse.getSimpleName() + "." + m.getName());
            }
        }
        // eine langsame Erkennung endet nur mit M-21 nach der Frist; ein Ergebnis kommt nie
        FesteTexterkennung langsam = FesteTexterkennung.verlangsamt("langsamer Text", TimeUnit.MINUTES.toMillis(10));
        DateiAbgelehnt e = assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(langsam));
        assertEquals(M21, e.grund().nummer());
        assertEquals(0, langsam.geliefert(), "es gibt kein Ergebnis");
    }

    @Test
    void bekannteGrenzeG116_haengendeErkennung_M21_einBildGehtZweiSperrenAlleWeiteren() throws Exception {
        FesteTexterkennung erste = haengend();
        assertEquals(M21, assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(erste))
                .grund().nummer());
        assertEquals(1, BildDatei.haengende(), "die Erkennung laeuft im Hintergrund weiter");
        assertFalse(erste.letztesGrau() == null, "und haelt die Grauwerte des Bildes");
        // ein weiteres Bild geht
        FesteTexterkennung zweitesBild = FesteTexterkennung.fest("zweites Bild");
        assertEquals("zweites Bild", BildFassadeHilfe.lesen(zweitesBild).text());
        // haengt auch eine zweite, wird jedes weitere Bild ohne Erkennung mit M-21 abgelehnt
        FesteTexterkennung zweite = haengend();
        assertEquals(M21, assertTimeoutPreemptively(Duration.ofMinutes(2), () -> lesenBisZurMeldung(zweite))
                .grund().nummer());
        assertEquals(2, BildDatei.haengende());
        FesteTexterkennung drittes = FesteTexterkennung.fest("drittes Bild");
        assertEquals(M21, BildFassadeHilfe.meldung(drittes));
        assertEquals(0, drittes.aufrufe(), "das dritte Bild erreicht die Erkennung nie");
        // enden die haengenden Laeufe, geht das naechste Bild wieder
        erste.freigeben();
        zweite.freigeben();
        assertTrue(BildDatei.warteAufHaengende(MAX_WARTEN_MS));
        assertEquals("viertes Bild", BildFassadeHilfe.lesen("viertes Bild").text());
    }

    // ------------------------------------------------------------------------------------------------ G-108

    @Test
    void bekannteGrenzeG108_nurPngUndJpeg_MasseUndGroesseBegrenzt_DurchsichtigesLiegtAufWeiss() throws Exception {
        // nur PNG und JPEG: jede andere Bildendung ist M-1
        for (String ok : List.of("a.png", "a.jpg", "a.jpeg", "A.PNG")) {
            assertTrue(Dateiquelle.aus(ok).format().istBild(), ok);
        }
        for (String nein : List.of("a.gif", "a.bmp", "a.tif", "a.tiff", "a.webp", "a.svg")) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class, () -> Dateiquelle.aus(nein), nein);
            assertEquals(Ablehnung.FORMAT, e.grund(), nein);
        }
        // Masse: Kante unter 20 oder ueber 10.000 Pixeln, ueber 25 Millionen Pixel: M-23, ohne etwas zu entpacken
        assertEquals(20, Dateien.BILD_MIN_KANTE);
        assertEquals(10_000, Dateien.BILD_MAX_KANTE);
        assertEquals(25_000_000L, Dateien.BILD_MAX_PIXEL);
        long[][] masse = {{Dateien.BILD_MIN_KANTE - 1, KLEIN}, {KLEIN, Dateien.BILD_MIN_KANTE - 1},
            {Dateien.BILD_MAX_KANTE + 1L, KLEIN}, {KLEIN, Dateien.BILD_MAX_KANTE + 1L}, {5001, 5000}};
        for (long[] m : masse) {
            Png p = Png.grau(KLEIN, KLEIN);
            p.ersetze("IHDR", Block.von("IHDR", BildBaukasten.ihdr(m[0], m[1], 0, 8, 0, 0, 0)));
            assertEquals(M23, meldung(PNG, p.bytes()), m[0] + " x " + m[1]);
        }
        // eine Bilddatei ueber 10 MiB lehnt das Programm vor dem Dekodieren ab (M-4)
        FesteTexterkennung nie = FesteTexterkennung.fest("nie gelesen");
        DateiAbgelehnt zuGross = assertThrows(DateiAbgelehnt.class, () -> BildDatei.lesen(
                new byte[Dateien.MAX_BILDDATEI + 1], Dateiformat.PNG, nie));
        assertEquals(Ablehnung.ZU_GROSS, zuGross.grund());
        assertEquals(0, nie.aufrufe());
        // Transparenz wird auf Weiss gelegt: weisse Schrift auf durchsichtigem Grund ist danach unsichtbar
        BufferedImage bild = new BufferedImage(KLEIN, KLEIN, BufferedImage.TYPE_INT_ARGB);
        BufferedImage dunkel = new BufferedImage(KLEIN, KLEIN, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < KLEIN; y++) {
            for (int x = 0; x < KLEIN; x++) {
                boolean schrift = x % 3 == 0;
                bild.setRGB(x, y, schrift ? 0xFFFFFFFF : 0x00000000);
                dunkel.setRGB(x, y, schrift ? 0xFF000000 : 0x00000000);
            }
        }
        byte[] weissAufDurchsichtig = Graustufen.aus(bild, 1, BildFassadeHilfe.frist60()).grau();
        for (byte b : weissAufDurchsichtig) {
            assertEquals(WEISS, b & 0xFF, "weisse Schrift auf durchsichtigem Grund: nur Weiss");
        }
        boolean dunkleStelle = false;
        for (byte b : Graustufen.aus(dunkel, 1, BildFassadeHilfe.frist60()).grau()) {
            dunkleStelle |= (b & 0xFF) == 0;
        }
        assertTrue(dunkleStelle, "dunkle Schrift auf durchsichtigem Grund bleibt sichtbar");
    }

    // ------------------------------------------------------------------------------------------------ G-109

    @Test
    void bekannteGrenzeG109_metadatenWerdenWederGeprueftNochAusgegeben_dasOriginalBehaeltSie()
            throws Exception {
        byte[] png = Png.grau(BildFassadeHilfe.BREITE, BildFassadeHilfe.HOEHE)
                .zusatz(BildBaukasten.tEXt("Autor", MARKE)).bytes();
        Jpeg jpeg = Jpeg.baseline(BildFassadeHilfe.BREITE, BildFassadeHilfe.HOEHE, 1);
        jpeg.nachSoi(BildBaukasten.com(MARKE), 0);
        jpeg.nachSoi(BildBaukasten.xmp("<x>" + MARKE + "</x>"), 0);
        jpeg.nachSoi(BildBaukasten.iptc(5, MARKE), 0);
        int nummer = 0;
        for (byte[] original : List.of(png, jpeg.bytes())) {
            nummer++;
            assertTrue(BildRohleser.suche(original, MARKE.getBytes(StandardCharsets.UTF_8)), "Vorbedingung " + nummer);
            Path quelle = datei("meta" + nummer + (nummer == 1 ? ".png" : ".jpg"), original.clone());
            GeladeneDatei d = Dateien.laden(Dateiquelle.aus(quelle.toString()),
                    FesteTexterkennung.fest("Text ohne Metadaten"));
            List<Finding> keine = List.of();
            Ausgabe a = Dateien.pseudonymisiert(d, d.text(), keine, new Pseudonymizer().pseudonymize(d.text(), keine)
                    .mapping(), scanner(), Set.of());
            String alles = d.text() + " " + d.bericht() + " " + new String(a.bytes(), StandardCharsets.UTF_8);
            assertFalse(alles.contains(MARKE), "die Metadaten stehen in keinem Text und keiner Ausgabe: " + nummer);
            assertArrayEquals(original, Files.readAllBytes(quelle), "das Original behaelt sie unveraendert");
        }
    }

    // ------------------------------------------------------------------------------------------------ G-112

    @Test
    void bekannteGrenzeG112_gescanntePdfSeitenWerdenNichtGelesen_derWegIstEinPngBild() throws Exception {
        PdfBaukasten k = PdfBaukasten.neu();
        int bild = k.bild(8, 8, new byte[64], false, "");
        k.seite().xobjekt("Im1", bild).zeichne("Im1", 600, 800, 0, 0);
        Path scan = datei("scan.pdf", k.bytes());
        FesteTexterkennung erkennung = FesteTexterkennung.fest("Text aus dem Bild");
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> Dateien.laden(Dateiquelle.aus(scan.toString()), erkennung));
        assertEquals(Ablehnung.SEITEN_OHNE_TEXT, e.grund(), "eine gescannte Seite ist M-19");
        assertEquals(0, erkennung.aufrufe(), "die Texterkennung wird fuer eine PDF-Datei nie gerufen");
        // der Weg: dieselbe Seite als PNG-Bild speichern und diese Datei oeffnen
        Path seite = datei("seite.png", BildFassadeHilfe.png());
        GeladeneDatei d = Dateien.laden(Dateiquelle.aus(seite.toString()), erkennung);
        assertEquals("Text aus dem Bild", d.text());
        assertEquals(1, erkennung.aufrufe());
    }

    // ------------------------------------------------------------------------------------------------ G-115

    private static Jpeg farbeMit(int[] ids, boolean jfif) {
        Jpeg j = Jpeg.baseline(KLEIN, KLEIN, 3);
        int s = j.erster(0xC0);
        byte[] sof = j.segmente.get(s).nutzlast().clone();
        int d = j.erster(0xDA);
        Segment sos = j.segmente.get(d);
        byte[] sosNutzlast = sos.nutzlast().clone();
        for (int i = 0; i < ids.length; i++) {
            sof[6 + 3 * i] = (byte) ids[i];
            sosNutzlast[1 + 2 * i] = (byte) ids[i];
        }
        j.segmente.set(s, Segment.von(0xC0, sof));
        j.segmente.set(d, new Segment(0xDA, sosNutzlast, sos.daten(), false, null));
        if (jfif) {
            j.nachSoi(BildBaukasten.jfif(), 0);
        }
        return j;
    }

    private static byte[] jpegMitSof(int marker, int genauigkeit, int komponenten) {
        Jpeg j = Jpeg.baseline(KLEIN, KLEIN, 1);
        j.segmente.set(j.erster(0xC0), Segment.von(marker, BildBaukasten.sofNutzlast(genauigkeit, KLEIN, KLEIN,
                komponenten)));
        return j.bytes();
    }

    @Test
    void bekannteGrenzeG115_nichtSicherDeutbarerAufbauWirdAbgelehnt_AuchWennEinLeserEsZeigt() throws Exception {
        // Kontrolle: die gueltigen Grundformen werden angenommen
        angenommen(PNG, Png.grau(KLEIN, KLEIN).bytes());
        angenommen(JPG, Jpeg.baseline(KLEIN, KLEIN, 1).bytes());
        // PNG: falsche Pruefsumme, abweichende Laenge, unbekannter Pflichtblock, unterbrochene IDAT-Folge, kein IEND
        Png crc = Png.grau(KLEIN, KLEIN);
        crc.ersetze("IDAT", crc.bloecke.get(crc.erster("IDAT")).mitCrc(0x12345678));
        Png laenge = Png.grau(KLEIN, KLEIN);
        laenge.ersetze("IDAT", Block.von("IDAT", BildBaukasten.pngDaten(KLEIN, KLEIN, 0, 8, 0, 0,
                new BildBaukasten.Roh(1, 0, 0))));
        Png pflicht = Png.grau(KLEIN, KLEIN).zusatz(Block.von("ABCD", new byte[] {1}));
        Png unterbrochen = Png.grau(KLEIN, KLEIN).idatTeile(2);
        unterbrochen.bloecke.add(unterbrochen.erster("IDAT") + 1, BildBaukasten.tEXt("Titel", "x"));
        Png ohneEnde = Png.grau(KLEIN, KLEIN).entferne("IEND");
        List<byte[]> pngs = List.of(crc.bytes(), laenge.bytes(), pflicht.bytes(), unterbrochen.bytes(),
                ohneEnde.bytes());
        for (int i = 0; i < pngs.size(); i++) {
            assertEquals(M7, meldung(PNG, pngs.get(i)), "PNG-Fall " + i);
        }
        // JPEG: fehlendes Ende, verlustfrei, hierarchisch, arithmetisch kodiert, 12 Bit, vier Farbteile (CMYK)
        List<byte[]> jpegs = List.of(Jpeg.baseline(KLEIN, KLEIN, 1).entferne(0xD9).bytes(),
                jpegMitSof(0xC3, 8, 1), jpegMitSof(0xC5, 8, 1), jpegMitSof(0xC9, 8, 1), jpegMitSof(0xC1, 12, 1),
                Jpeg.baseline(KLEIN, KLEIN, 4).bytes());
        for (int i = 0; i < jpegs.size(); i++) {
            assertEquals(M7, meldung(JPG, jpegs.get(i)), "JPEG-Fall " + i);
        }
        // JPEG mit ungewoehnlicher Farbkennzeichnung: JFIF und Kennungen R, G, B werden abgelehnt (Ablehnung zu viel)
        int[] rgb = {'R', 'G', 'B'};
        assertEquals(M7, meldung(JPG, farbeMit(rgb, true).bytes()), "JFIF mit fremden Kennungen");
        angenommen(JPG, farbeMit(rgb, false).bytes());
        angenommen(JPG, farbeMit(new int[] {1, 2, 3}, true).bytes());
    }

    // ------------------------------------------------------------------------------------------------ G-118

    @Test
    void bekannteGrenzeG118_kleineBilderWerdenVerdoppelt_grosseNurBisZurPixelgrenze() {
        assertEquals(2, Graustufen.WUNSCH_FAKTOR);
        assertEquals(2, Graustufen.faktor(BildFassadeHilfe.BREITE, BildFassadeHilfe.HOEHE), "kleines Bild");
        // genau an der Grenze: 2500 x 2500 mal vier ist 25 Millionen, eine Spalte mehr ist zu viel
        assertEquals(2, Graustufen.faktor(2500, 2500));
        assertEquals(1, Graustufen.faktor(2501, 2500));
        assertEquals(1, Graustufen.faktor(4000, 3000), "sehr gross: nicht vergroessert");
        assertEquals(1, Graustufen.faktor(5000, 5000));
        for (int[] m : new int[][] {{2500, 2500}, {2501, 2500}, {4000, 3000}, {40, 30}, {10_000, 2500}}) {
            long pixel = (long) m[0] * m[1] * Graustufen.faktor(m[0], m[1]) * Graustufen.faktor(m[0], m[1]);
            assertTrue(pixel <= Kernbild.MAX_PIXEL, m[0] + " x " + m[1]);
        }
        BufferedImage klein = new BufferedImage(BildFassadeHilfe.BREITE, BildFassadeHilfe.HOEHE,
                BufferedImage.TYPE_BYTE_GRAY);
        Graustufen.Graubild g = Graustufen.aus(klein, Graustufen.faktor(klein.getWidth(), klein.getHeight()),
                BildFassadeHilfe.frist60());
        assertEquals(2 * BildFassadeHilfe.BREITE, g.breite());
        assertEquals(2 * BildFassadeHilfe.HOEHE, g.hoehe());
    }

    // ------------------------------------------------------------------------------------------------ G-119

    @Test
    void bekannteGrenzeG119_farbprofileWerdenNichtAngewandt_beiJpegKannDieHelligkeitAbweichen() throws Exception {
        // PNG mit Farbangaben (sRGB, gAMA, cHRM, iCCP): wird angenommen, die Angaben bleiben ausserhalb der Kernbytes
        Png png = Png.neu(KLEIN, KLEIN, 2, 8);
        png.zusatz(Block.von("sRGB", BildBaukasten.b(0)));
        png.zusatz(Block.von("gAMA", BildBaukasten.u32(10_000L)));
        png.zusatz(BildBaukasten.iCCP("linear", ICC_Profile.getInstance(ColorSpace.CS_LINEAR_RGB).getData()));
        Kernbild kern = angenommen(PNG, png.bytes());
        assertEquals(0, BildRohleser.anzahl(BildRohleser.pngBloecke(kern.kernbytes()), "iCCP"), "das Profil entfaellt");
        assertArrayEquals(DekodierHilfe.grauOhneVorpruefung(PNG, png.bytes()).grau(),
                DekodierHilfe.grauKernbytes(PNG, png.bytes()).grau(), "PNG: gleiche Grauwerte, keine Abweichung");
        // JPEG (drei Farbteile) mit linearem Profil: angenommen, das Profil entfaellt, die Helligkeit weicht ab
        Jpeg jpeg = Jpeg.baseline(KLEIN, KLEIN, 3);
        jpeg.nachSoi(BildBaukasten.icc(ICC_Profile.getInstance(ColorSpace.CS_LINEAR_RGB).getData()), 0);
        byte[] datei = jpeg.bytes();
        Kernbild k = angenommen(JPG, datei);
        assertEquals(0, BildRohleser.anzahlJpeg(BildRohleser.jpegAbschnitte(k.kernbytes()), 0xE2), "kein Profil");
        byte[] original = DekodierHilfe.grauOhneVorpruefung(JPG, datei).grau();
        byte[] ohneProfil = DekodierHilfe.grauKernbytes(JPG, datei).grau();
        int groesste = 0;
        for (int i = 0; i < original.length; i++) {
            groesste = Math.max(groesste, Math.abs((original[i] & 0xFF) - (ohneProfil[i] & 0xFF)));
        }
        assertTrue(groesste > 0, "G-119: die Helligkeit weicht ab, weil das Profil nicht angewandt wird");
    }
}
