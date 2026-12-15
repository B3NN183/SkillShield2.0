package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildLeckStellen.Erwartung;
import de.skillshield.io.bild.BildLeckStellen.PixelStelle;
import de.skillshield.io.bild.BildLeckStellen.Stelle;
import de.skillshield.io.bild.BildPositivKorpus.Art;
import de.skillshield.io.bild.BildPositivKorpus.Fassung;
import de.skillshield.io.bild.BildPositivKorpus.Marke;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import de.skillshield.io.bild.BildFehlalarmKorpus.FehlalarmBild;
import de.skillshield.io.bild.BilderOhneText.OhneText;
import de.skillshield.io.bild.BildRohleser.JpegAbschnitt;
import de.skillshield.io.bild.BildRohleser.PngBlock;
import de.skillshield.io.bild.PruefbildMaler.Farben;
import de.skillshield.io.bild.PruefbildMaler.Format;
import de.skillshield.io.bild.PruefbildMaler.Gezeichnet;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Selbstpruefung der gezeichneten Pruefbilder und Korpora (datei-import-screenshots T-4, AK-76, AK-77, AK-78, Plan
 * Kap. 10: "der Pruefstand ist richtig"). Der Scanner prueft die Soll-Texte: Fehlalarm-Korpus, Umlaut- und Tabellenbild
 * ohne Fund, jede Marke des Positivkorpus vollstaendig gefunden (Typ und Fundtext gleich) und kein Fund ohne Marke. Der
 * Fremdleser des JDK ({@code JdkLeser}) liest jede gezeichnete Datei mit den angegebenen Massen und ohne Warnung; die
 * Rohbytes zeigen, dass die Dateien nur die Pflichtbloecke tragen (kein Text, keine Zeit, keine Aufloesung, kein
 * Programmname). Ein Fund im Fehlalarm-Korpus ist ein Fehler des Korpus, nicht des Produkts. Der Test schreibt nur nach
 * {@code target/datei-messung}: Zahlen, Betriebssystem, JDK, Schriftabdruck und die Pruefsumme der gezeichneten Bytes
 * je Gruppe (nur im Bericht, nie im Siegel, weil sie von den Schriften des Rechners abhaengen).
 */
class BildKorpusSelbstpruefungTest {

    private static final Function<String, List<Finding>> SCANNER = DateiTestHilfe.standard();

    private static String text(List<String> zeilen) {
        return String.join("\n", zeilen);
    }

    // ------------------------------------------------------------------------------------------- Fehlalarm-Korpus

    @Test
    void fehlalarmKorpus_mindestens40Bilder_3000Woerter_keinFundImSollText_nichtsAussortiert() {
        List<FehlalarmBild> alle = BildFehlalarmKorpus.alle();
        assertTrue(alle.size() >= 40, "Bilder: " + alle.size());
        int woerter = 0;
        List<String> probleme = new ArrayList<>();
        Set<Integer> groessen = new HashSet<>();
        Set<Farben> farben = new HashSet<>();
        Set<Format> formate = new HashSet<>();
        Set<Integer> arten = new HashSet<>();
        Set<String> namen = new HashSet<>();
        StringBuilder alleText = new StringBuilder();
        for (FehlalarmBild b : alle) {
            woerter += b.woerter();
            namen.add(b.name());
            groessen.add(b.parameter().groesse());
            farben.add(b.parameter().farben());
            formate.add(b.parameter().format());
            arten.add(b.art());
            if (b.verworfen() != 0) {
                probleme.add(b.name() + ": aussortierte Zeilen " + b.verworfen());
            }
            List<Finding> funde = SCANNER.apply(text(b.zeilen()));
            if (!funde.isEmpty()) {
                probleme.add(b.name() + ": Funde " + DateiTestHilfe.beschreibe(funde));
            }
            alleText.append(text(b.zeilen())).append('\n');
        }
        assertEquals(List.of(), probleme, "Fehlalarm-Korpus: ein Fund ist ein Fehler des Korpus");
        assertTrue(woerter >= 3000, "Woerter: " + woerter);
        assertEquals(alle.size(), namen.size(), "Namen verschieden");
        for (int g = 9; g <= 16; g++) {
            assertTrue(groessen.contains(g), "Schriftgroesse " + g);
        }
        assertEquals(Set.of(Farben.DUNKEL_AUF_HELL, Farben.HELL_AUF_DUNKEL), farben);
        assertEquals(Set.of(Format.PNG, Format.JPEG75), formate);
        assertEquals(8, arten.size(), "acht Arten");
        for (String s : MUSS_STEHEN_BLEIBEN) {
            assertTrue(alleText.toString().contains(s), "AK-69/AK-70: im Korpus fehlt: " + s);
        }
    }

    /**
     * Die Liste "Muss stehen bleiben" der Uebersicht (Abschnitt 6, jeder Begriff genau so geschrieben) und die
     * weiteren Inhalte aus AK-69: Jeder Begriff steht im Text des Fehlalarmkorpus, ohne Fund.
     */
    private static final List<String> MUSS_STEHEN_BLEIBEN = List.of("Ticket #48213", "Version 4.2", "CHG0012345",
            "Export", "Abrechnungsexport", "Dienst neu gestartet", "Berechtigungsfehler", "Benutzer", "Rolle",
            "AD-Gruppe", "Schema", "Tabelle", "Verbindung", "Doku", "Lösung", "Update", "Temporäres Passwort für",
            "jdbc:oracle:thin:@", ":1521", "0x80070005", "Wartungsfenster", "Caused by", "Exception in thread",
            "Traceback", "Datei   Bearbeiten");

    private static List<String> typUndWert(List<Finding> funde) {
        List<String> l = new ArrayList<>();
        for (Finding f : funde) {
            l.add(f.type().name() + "=" + f.originalValue());
        }
        java.util.Collections.sort(l);
        return l;
    }

    // ------------------------------------------------------------------------------------------- Positivkorpus

    private static List<Finding> fundeAnZeile(List<Finding> funde, List<String> zeilen, int zeile) {
        int von = 0;
        for (int i = 0; i < zeile; i++) {
            von += zeilen.get(i).length() + 1;
        }
        int bis = von + zeilen.get(zeile).length();
        List<Finding> l = new ArrayList<>();
        for (Finding f : funde) {
            if (f.start() >= von && f.end() <= bis) {
                l.add(f);
            }
        }
        return l;
    }

    @Test
    void positivKorpus_40Bilder_150Marken_zehnJeTyp_jedeMarkeVollstaendigGefunden_keinFundOhneMarke() {
        List<PositivBild> alle = BildPositivKorpus.alle();
        assertTrue(alle.size() >= 40, "Bilder: " + alle.size());
        Map<String, Integer> jeTyp = new TreeMap<>();
        Map<Art, Integer> jeArt = new TreeMap<>();
        int marken = 0;
        List<String> probleme = new ArrayList<>();
        for (PositivBild b : alle) {
            List<String> zeilen = b.zeilen();
            List<Finding> funde = SCANNER.apply(text(zeilen));
            Set<Finding> gedeckt = new HashSet<>();
            for (Marke m : b.marken()) {
                marken++;
                jeTyp.merge(m.typ(), 1, Integer::sum);
                jeArt.merge(b.art(), 1, Integer::sum);
                assertTrue(zeilen.get(m.zeile()).contains(m.text()), b.name() + ": Marke steht nicht in ihrer Zeile");
                Finding gefunden = null;
                for (Finding f : fundeAnZeile(funde, zeilen, m.zeile())) {
                    if (f.type().name().equals(m.typ()) && f.originalValue().equals(m.text())) {
                        gefunden = f;
                    }
                }
                if (gefunden == null) {
                    probleme.add(b.name() + ": Marke Typ " + m.typ() + " in Zeile " + m.zeile()
                            + " nicht vollstaendig gefunden; Funde der Zeile: "
                            + DateiTestHilfe.beschreibe(fundeAnZeile(funde, zeilen, m.zeile())));
                } else {
                    gedeckt.add(gefunden);
                }
            }
            for (Finding f : funde) {
                if (!gedeckt.contains(f)) {
                    probleme.add(b.name() + ": Fund ohne Marke " + DateiTestHilfe.beschreibe(f));
                }
            }
        }
        assertEquals(List.of(), probleme, "Positivkorpus: Soll-Text und Marken muessen zum Scanner passen");
        assertTrue(marken >= 150, "Marken: " + marken);
        assertEquals(14, jeTyp.size(), "Typen: " + jeTyp);
        for (Map.Entry<String, Integer> e : jeTyp.entrySet()) {
            assertTrue(e.getValue() >= 10, "Typ " + e.getKey() + ": " + e.getValue());
        }
        assertEquals(3, jeArt.size(), "Fliesstext, Tabelle und Konsole tragen Marken: " + jeArt);
        for (Map.Entry<Art, Integer> e : jeArt.entrySet()) {
            assertTrue(e.getValue() >= 40, "Art " + e.getKey() + ": " + e.getValue());
        }
    }

    @Test
    void positivKorpus_vierFassungenMitDenGeforderten_parametern() {
        for (PositivBild b : BildPositivKorpus.alle()) {
            var sauber = b.parameter(Fassung.SAUBER);
            assertTrue(sauber.groesse() >= 11 && sauber.groesse() <= 14, b.name() + " sauber");
            assertEquals(Farben.DUNKEL_AUF_HELL, sauber.farben());
            assertEquals(Format.PNG, sauber.format());
            var dunkel = b.parameter(Fassung.DUNKEL);
            assertEquals(Farben.HELL_AUF_DUNKEL, dunkel.farben());
            assertEquals("Monospaced", dunkel.schrift());
            var klein = b.parameter(Fassung.KLEIN);
            assertTrue(klein.groesse() >= 8 && klein.groesse() <= 9, b.name() + " klein");
            assertEquals(Format.PNG, klein.format());
            var jpeg = b.parameter(Fassung.JPEG75);
            assertEquals(Format.JPEG75, jpeg.format());
            assertTrue(jpeg.groesse() >= 11 && jpeg.groesse() <= 14);
        }
    }

    // ------------------------------------------------------------------------------------------- gezeichnete Dateien

    private static final Set<Integer> JPEG_ERLAUBT = Set.of(0xE0, 0xDB, 0xC0, 0xC4, 0xDA, 0xD9);

    /** Prueft Aufbau und Lesbarkeit; liefert das gelesene Bild. */
    private static BufferedImage pruefeDatei(String name, byte[] d, int breite, int hoehe) {
        boolean png = BildRohleser.istPng(d);
        assertTrue(png || BildRohleser.istJpeg(d), name + ": weder PNG noch JPEG");
        if (png) {
            Set<String> typen = new HashSet<>();
            for (PngBlock b : BildRohleser.pngBloecke(d)) {
                assertTrue(b.crcStimmt(), name + ": Pruefsumme eines Blocks");
                typen.add(b.typ());
            }
            assertEquals(Set.of("IHDR", "IDAT", "IEND"), typen, name + ": nur die Pflichtbloecke");
        } else {
            List<JpegAbschnitt> a = BildRohleser.jpegAbschnitte(d);
            for (JpegAbschnitt s : a) {
                assertTrue(JPEG_ERLAUBT.contains(s.marker()), name + ": Abschnitt " + Integer.toHexString(s.marker()));
            }
            assertEquals(1, BildRohleser.anzahlJpeg(a, 0xE0), name + ": ein JFIF-Abschnitt");
            JpegAbschnitt jfif = a.get(0);
            assertEquals(0xE0, jfif.marker());
            assertEquals("JFIF", new String(d, jfif.offset() + 4, 4, StandardCharsets.ISO_8859_1));
            assertEquals(0, d[jfif.offset() + 11], name + ": JFIF ohne Aufloesungseinheit");
            assertEquals(1, BildRohleser.anzahlJpeg(a, 0xD9), name + ": ein Ende");
        }
        BufferedImage[] bild = new BufferedImage[1];
        JdkLeser.Ergebnis e = JdkLeser.lese(d, png, bild);
        assertEquals(JdkLeser.Art.GELESEN, e.art(), name + ": " + e.zeile());
        assertEquals(0, e.warnungen(), name + ": Warnungen");
        assertEquals(breite, e.breite(), name + ": Breite");
        assertEquals(hoehe, e.hoehe(), name + ": Hoehe");
        return bild[0];
    }

    /** Anteil der Pixel, die deutlich vom Hintergrund (linke obere Ecke) abweichen. */
    private static double vordergrundAnteil(BufferedImage bild) {
        int grund = hell(bild.getRGB(0, 0));
        long n = 0;
        for (int y = 0; y < bild.getHeight(); y++) {
            for (int x = 0; x < bild.getWidth(); x++) {
                if (Math.abs(hell(bild.getRGB(x, y)) - grund) > 80) {
                    n++;
                }
            }
        }
        return (double) n / ((double) bild.getWidth() * bild.getHeight());
    }

    private static int hell(int rgb) {
        return (299 * ((rgb >> 16) & 0xFF) + 587 * ((rgb >> 8) & 0xFF) + 114 * (rgb & 0xFF)) / 1000;
    }

    private static void pruefeGezeichnet(String name, Gezeichnet g) {
        assertEquals(g.parameter().format() == Format.PNG, BildRohleser.istPng(g.bytes()), name + ": Format");
        BufferedImage b = pruefeDatei(name, g.bytes(), g.breite(), g.hoehe());
        double a = vordergrundAnteil(b);
        assertTrue(a > 0.003 && a < 0.5, name + ": Anteil der Schriftpixel " + a);
        assertTrue(g.breite() > 0 && g.breite() <= 6000 && g.hoehe() > 0 && g.hoehe() <= 3000, name + ": Masse");
    }

    @Test
    void alleGezeichnetenDateien_sindGueltig_ohneMetadaten_undZeigenText_undBerichtMitSchriftabdruck() {
        List<String> bericht = new ArrayList<>();
        bericht.add("Bericht T-4 (Pruefbilder). Die Bytes der gezeichneten Bilder haengen von den Schriften ab");
        bericht.add("und sind nicht gesiegelt (D-29). Betriebssystem: " + System.getProperty("os.name") + " "
                + System.getProperty("os.version") + " " + System.getProperty("os.arch"));
        bericht.add("JDK: " + System.getProperty("java.vendor") + " " + System.getProperty("java.version"));
        bericht.add("Schriftabdruck (Breite der Probezeile bei 12 Punkt): " + PruefbildMaler.schriftabdruck());

        Map<String, StringBuilder> summen = new TreeMap<>();
        Map<String, Integer> zahlen = new TreeMap<>();
        for (PositivBild b : BildPositivKorpus.alle()) {
            for (Fassung f : Fassung.values()) {
                Gezeichnet g = b.zeichne(f);
                pruefeGezeichnet(b.name() + "/" + f, g);
                merke(summen, zahlen, "positiv-" + f.name().toLowerCase(java.util.Locale.ROOT), g.bytes());
            }
        }
        for (FehlalarmBild b : BildFehlalarmKorpus.alle()) {
            Gezeichnet g = b.zeichne();
            pruefeGezeichnet(b.name(), g);
            merke(summen, zahlen, "fehlalarm", g.bytes());
        }
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            Gezeichnet g = ReferenzTicketBild.zeichne(f);
            pruefeGezeichnet("referenz-" + f, g);
            merke(summen, zahlen, "referenz", g.bytes());
        }
        for (Gezeichnet g : List.of(UmlautBilder.deutsch(), UmlautBilder.englisch(), UmlautBilder.gesamt())) {
            pruefeGezeichnet("umlaut", g);
            merke(summen, zahlen, "umlaut", g.bytes());
        }
        Gezeichnet tabelle = TabellenBild.zeichne();
        pruefeGezeichnet("tabelle", tabelle);
        merke(summen, zahlen, "tabelle", tabelle.bytes());
        for (PixelStelle p : BildLeckStellen.pixelStellen()) {
            Stelle s = p.stelle();
            byte[] d = s.datei().get();
            assertTrue(s.nachweis().test(d), "Nachweis der Stelle " + s.nr());
            boolean png = BildRohleser.istPng(d);
            BufferedImage[] bild = new BufferedImage[1];
            JdkLeser.Ergebnis e = JdkLeser.lese(d, png, bild);
            assertEquals(JdkLeser.Art.GELESEN, e.art(), "Stelle " + s.nr() + ": " + e.zeile());
            assertEquals(0, e.warnungen());
            merke(summen, zahlen, "leck-pixel", d);
        }
        for (OhneText o : BilderOhneText.alle()) {
            byte[] d = o.bytes();
            pruefeDatei(o.name(), d, o.breite(), o.hoehe());
            merke(summen, zahlen, "ohne-text", d);
        }
        for (Map.Entry<String, Integer> e : zahlen.entrySet()) {
            bericht.add(String.format("%-20s Dateien %4d  SHA-256 ueber die Bytes %s", e.getKey(), e.getValue(),
                    DateiTestHilfe.sha256(summen.get(e.getKey()).toString())));
        }
        bericht.addAll(zahlenZeilen());
        DateiTestHilfe.schreibeMessung("bild-t4-pruefbilder-bericht.txt", bericht);
        assertTrue(zahlen.getOrDefault("positiv-sauber", 0) >= 40);
    }

    private static List<String> zahlenZeilen() {
        List<String> z = new ArrayList<>();
        List<PositivBild> positiv = BildPositivKorpus.alle();
        Map<String, Integer> jeTyp = new TreeMap<>();
        int marken = 0;
        for (PositivBild b : positiv) {
            for (Marke m : b.marken()) {
                marken++;
                jeTyp.merge(m.typ(), 1, Integer::sum);
            }
        }
        z.add("Positivkorpus: " + positiv.size() + " Bilder, " + marken + " Marken, je Typ " + jeTyp);
        List<FehlalarmBild> fehl = BildFehlalarmKorpus.alle();
        int woerter = 0;
        long zeichen = 0;
        int zeilen = 0;
        for (FehlalarmBild b : fehl) {
            woerter += b.woerter();
            zeilen += b.zeilen().size();
            for (String s : b.zeilen()) {
                zeichen += s.length();
            }
        }
        z.add("Fehlalarm-Korpus: " + fehl.size() + " Bilder, " + zeilen + " Zeilen, " + woerter + " Woerter, " + zeichen
                + " Zeichen (ohne Zeilenenden), Funde im Soll-Text 0");
        return z;
    }

    private static void merke(Map<String, StringBuilder> summen, Map<String, Integer> zahlen, String gruppe,
            byte[] bytes) {
        summen.computeIfAbsent(gruppe, k -> new StringBuilder()).append(DateiTestHilfe.sha256(bytes)).append('\n');
        zahlen.merge(gruppe, 1, Integer::sum);
    }

    // ------------------------------------------------------------------------------------------- Bilder ohne Text

    @Test
    void bilderOhneText_zwanzig_dieArtenDerAnforderung_deterministisch() {
        List<OhneText> alle = BilderOhneText.alle();
        assertEquals(20, alle.size());
        Set<String> namen = new HashSet<>();
        for (OhneText o : alle) {
            assertTrue(namen.add(o.name()), "Name doppelt");
            assertTrue(java.util.Arrays.equals(o.bytes(), o.bytes()), o.name() + ": zwei Zeichnungen gleich");
        }
        for (String s : List.of("einfarbig-weiss", "einfarbig-schwarz", "verlauf", "linien-und-kreise", "schachbrett",
                "rauschen-farbig", "sehr-kleine-muster", "text-nur-aus-linien")) {
            assertTrue(alle.stream().anyMatch(o -> o.name().startsWith(s)), "Art fehlt: " + s);
        }
        assertTrue(alle.stream().anyMatch(o -> o.format() == Format.JPEG75));
        assertTrue(alle.stream().anyMatch(o -> o.format() == Format.PNG));
    }

    // ----------------------------------------------------------------------------- Referenz, Umlaute, Tabelle

    @Test
    void referenzTicket_dreiFassungen_sollTextIstDasTicket_scannerLiefertDieFundeDesTickets() {
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        List<String> zeilen = ReferenzTicketBild.zeilen();
        List<String> ticketFunde = typUndWert(SCANNER.apply(ticket));
        assertTrue(ticketFunde.size() > 5, "das Ticket hat Funde: " + ticketFunde.size());
        for (ReferenzTicketBild.Fassung f : ReferenzTicketBild.Fassung.values()) {
            List<String> soll = BildFehlalarmKorpus.soll(ReferenzTicketBild.paare(f));
            assertEquals(zeilen, soll, "Fassung " + f + ": Soll-Text ist das Ticket");
            assertEquals(ticketFunde, typUndWert(SCANNER.apply(text(soll))),
                    "Fassung " + f + ": gleiche Funde (Typ und Fundtext) wie das vollstaendige Ticket");
        }
        assertEquals(Farben.DUNKEL_AUF_HELL, ReferenzTicketBild.parameter(ReferenzTicketBild.Fassung.A).farben());
        assertEquals("Dialog", ReferenzTicketBild.parameter(ReferenzTicketBild.Fassung.A).schrift());
        assertEquals(12, ReferenzTicketBild.parameter(ReferenzTicketBild.Fassung.A).groesse());
        assertEquals("Monospaced", ReferenzTicketBild.parameter(ReferenzTicketBild.Fassung.B).schrift());
        assertEquals(Farben.HELL_AUF_DUNKEL, ReferenzTicketBild.parameter(ReferenzTicketBild.Fassung.B).farben());
        assertEquals(6, ReferenzTicketBild.tabellenzeilen(), "sechs Zeilen mit zwei Spalten in Fassung C");
        long zweiSpaltig = ReferenzTicketBild.paare(ReferenzTicketBild.Fassung.C).stream().filter(p -> p[1] != null)
                .count();
        assertEquals(6, zweiSpaltig);
        assertEquals(0, ReferenzTicketBild.paare(ReferenzTicketBild.Fassung.A).stream().filter(p -> p[1] != null)
                .count());
    }

    @Test
    void umlautBilder_zehnDeutscheUndZehnEnglischeZeilen_keinFund_umlauteUndEszettVorhanden() {
        assertEquals(10, UmlautBilder.DEUTSCH.size());
        assertEquals(10, UmlautBilder.ENGLISCH.size());
        assertEquals(20, UmlautBilder.beide().size());
        assertEquals(List.of(), SCANNER.apply(text(UmlautBilder.beide())));
        String d = text(UmlautBilder.DEUTSCH);
        for (char c : new char[] {'ä', 'ö', 'ü', 'Ä', 'Ö', 'Ü', 'ß'}) {
            assertTrue(d.indexOf(c) >= 0, "Zeichen fehlt: " + (int) c);
        }
        for (String z : UmlautBilder.ENGLISCH) {
            assertTrue(z.chars().allMatch(c -> c < 128), "englisch bleibt ASCII");
        }
        assertEquals(UmlautBilder.beide(), UmlautBilder.gesamt().zeilen());
    }

    @Test
    void tabellenBild_zwanzigZeilen_beschriftungZuerst_einzeiligeZellen_keinFund() {
        List<String[]> paare = TabellenBild.paare();
        assertEquals(20, paare.size());
        for (String[] p : paare) {
            assertTrue(p[0].endsWith(":"), "Beschriftung endet mit Doppelpunkt");
            assertFalse(p[0].contains("\n") || p[1].contains("\n"), "einzeilig");
        }
        assertEquals(List.of(), SCANNER.apply(text(TabellenBild.zeilen())));
        assertEquals(TabellenBild.zeilen(), TabellenBild.zeichne().zeilen());
    }

    // ----------------------------------------------------------------------------- Leckstellen (Pixel-Teil)

    @Test
    void leckstellenPixelTeil_nummern101Bis110_zusammenMitDenMetadatenMehrAlsDreissig() {
        List<PixelStelle> pixel = BildLeckStellen.pixelStellen();
        assertEquals(10, pixel.size());
        Set<String> marken = new HashSet<>();
        BildLeckStellen.alle().forEach(s -> marken.add(s.marke()));
        for (int i = 0; i < pixel.size(); i++) {
            Stelle s = pixel.get(i).stelle();
            assertEquals(101 + i, s.nr());
            assertTrue(marken.add(s.marke()), "Marke " + s.nr() + " doppelt");
            assertEquals(BildLeckStellen.marke(s.nr()), s.marke());
            assertTrue(s.nachweis().test(s.datei().get()), "Nachweis " + s.nr());
            switch (s.gruppe()) {
                case "Pixeltext" -> {
                    assertEquals(Erwartung.ERSETZT_ODER_NICHT_GELESEN, s.erwartung());
                    List<String> soll = pixel.get(i).sollZeilen();
                    assertTrue(soll.contains(s.marke()));
                    List<Finding> funde = SCANNER.apply(text(soll));
                    assertEquals(1, funde.size(), "Stelle " + s.nr() + ": ein Fund im Soll-Text");
                    assertEquals("EMAIL", funde.get(0).type().name());
                    assertEquals(s.marke(), funde.get(0).originalValue(), "die Marke wird vollstaendig gefunden");
                }
                case "Vorschaubild" -> {
                    assertEquals(Erwartung.NICHT_UEBERNOMMEN, s.erwartung());
                    assertEquals(List.of(s.marke()), pixel.get(i).sollZeilen());
                }
                case "Namen" -> {
                    assertEquals(Erwartung.NICHT_UEBERNOMMEN, s.erwartung());
                    assertTrue(BildLeckStellen.namensart(s) != null);
                    assertFalse(BildRohleser.roh(s.datei().get(), s.marke()), "die Marke steht nur im Namen");
                }
                default -> throw new AssertionError("Gruppe " + s.gruppe());
            }
        }
        assertEquals(Set.of("datei", "ordner", "ziel"), pixel.stream().map(p -> BildLeckStellen.namensart(p.stelle()))
                .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet()));
        // AK-61: Pixeltext in zwei Groessen, hell auf dunkel, auf Muster
        Set<Integer> groessen = new HashSet<>();
        for (PixelStelle p : pixel) {
            if ("Pixeltext".equals(p.stelle().gruppe())) {
                groessen.add(Integer.valueOf(p.parameter().split("/")[1]));
            }
        }
        assertTrue(groessen.size() >= 2, "mindestens zwei Schriftgroessen: " + groessen);
        assertTrue(pixel.stream().anyMatch(p -> p.parameter().contains("HELL_AUF_DUNKEL")));
        assertTrue(pixel.stream().anyMatch(p -> p.parameter().contains("MUSTER")));
        int gesamt = BildLeckStellen.gesamt().size();
        assertEquals(33 + 10, gesamt);
        assertTrue(gesamt >= 30, "Plan Kap. 10: zusammen mindestens 30 Stellen");
    }

    // ------------------------------------------------------------------------------------------- Korpussaetze

    @Test
    void korpusSaetze_dreizehnQuellen_stoerFassungenErgebenBereinigtDenSatz() {
        List<BildKorpusSaetze.Korpus> alle = BildKorpusSaetze.alle();
        assertEquals(13, alle.size());
        int saetze = 0;
        int ligaturen = 0;
        int geschuetzt = 0;
        int weich = 0;
        for (BildKorpusSaetze.Korpus k : alle) {
            assertEquals(k.saetze().size(), k.stoer().size());
            assertFalse(k.saetze().isEmpty(), k.quelle());
            for (int i = 0; i < k.saetze().size(); i++) {
                String satz = k.saetze().get(i);
                String stoer = k.stoer().get(i);
                assertEquals(satz, BildKorpusSaetze.bereinigeProbe(stoer), k.quelle() + " Satz " + i);
                saetze++;
                ligaturen += stoer.codePoints().filter(c -> c >= 0xFB00 && c <= 0xFB02).count() > 0 ? 1 : 0;
                geschuetzt += stoer.indexOf(BildKorpusSaetze.GESCHUETZTES_LEERZEICHEN) >= 0 ? 1 : 0;
                weich += stoer.indexOf(BildKorpusSaetze.WEICHER_TRENNSTRICH) >= 0 ? 1 : 0;
            }
        }
        assertTrue(saetze > 1000, "Saetze: " + saetze);
        assertTrue(ligaturen > 50 && geschuetzt > 100 && weich > 100,
                "Stoerzeichen kommen vor: " + ligaturen + " " + geschuetzt + " " + weich);
        assertEquals(BildKorpusSaetze.alle().get(0).stoer(), alle.get(0).stoer(), "deterministisch");
    }

    // ----------------------------------------------------------------------------- Testwerte und Maler (Fehlerfaelle)

    @Test
    void testwerte_sindDeterministisch_nachbarnVerschieden_unddieMarkenDesKorpusHabenNurErlaubteFormen() {
        for (String typ : BildTestwerte.TYPEN) {
            for (int n = 0; n < 40; n++) {
                assertEquals(BildTestwerte.wert(typ, n), BildTestwerte.wert(typ, n), typ + " deterministisch");
                assertFalse(BildTestwerte.wert(typ, n).equals(BildTestwerte.wert(typ, n + 1)),
                        typ + ": n und n+1 verschieden");
            }
        }
        java.util.regex.Pattern ik = java.util.regex.Pattern.compile("00\\d{7}");
        java.util.regex.Pattern kvnr = java.util.regex.Pattern.compile("Z0000\\d{5}");
        java.util.regex.Pattern bsnr = java.util.regex.Pattern.compile("(17|52|43)00000\\d{2}");
        java.util.regex.Pattern telefon = java.util.regex.Pattern.compile("030 23125-\\d{3}|0123 456 \\d{3}");
        java.util.regex.Pattern ip = java.util.regex.Pattern
                .compile("(192\\.0\\.2|198\\.51\\.100|203\\.0\\.113)\\.\\d+");
        Map<String, Integer> geprueft = new TreeMap<>();
        for (PositivBild b : BildPositivKorpus.alle()) {
            for (Marke m : b.marken()) {
                String w = m.text();
                boolean ok = switch (m.typ()) {
                    case "IK", "LANR" -> ik.matcher(w).matches();
                    case "KVNR" -> kvnr.matcher(w).matches();
                    case "BSNR" -> bsnr.matcher(w).matches();
                    case "TELEFON" -> telefon.matcher(w).matches();
                    case "IP" -> ip.matcher(w).matches();
                    case "EMAIL" -> w.endsWith("@example.org") || w.endsWith("@example.com")
                            || w.endsWith("@example.net") || w.endsWith("@kv-beispiel.example")
                            || w.endsWith("@firma-beispiel.example");
                    default -> true;
                };
                assertTrue(ok, b.name() + ": Wert vom Typ " + m.typ() + " hat keine erlaubte Form");
                geprueft.merge(m.typ(), 1, Integer::sum);
            }
        }
        for (String typ : List.of("IK", "LANR", "KVNR", "BSNR", "TELEFON", "IP", "EMAIL")) {
            assertTrue(geprueft.getOrDefault(typ, 0) >= 10, "geprueft: " + typ);
        }
    }

    @Test
    void maler_brichtAbBeiNichtDarstellbaremZeichen_undBeiKeinenZeilen_ohneTextInDerMeldung() {
        var p = PruefbildMaler.Parameter.von("Dialog", 12, Farben.DUNKEL_AUF_HELL, Format.PNG);
        String geheim = "Geheimtext" + '￿';
        IllegalStateException e = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> PruefbildMaler.zeichne(List.of(geheim), p));
        assertFalse(e.getMessage().contains("Geheimtext"), "die Meldung nennt den Text nicht");
        IllegalArgumentException a = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> PruefbildMaler.zeichne(List.of(), p));
        assertEquals("keine Zeilen", a.getMessage());
    }

    // ------------------------------------------------------------------------------------------- Importe (AK-78, N-10)

    private static final List<String> NEUE_QUELLEN = List.of("PruefbildMaler.java", "BildTestwerte.java",
            "BildPositivKorpus.java", "BildFehlalarmKorpus.java", "BilderOhneText.java", "ReferenzTicketBild.java",
            "UmlautBilder.java", "TabellenBild.java", "BildKorpusSaetze.java", "BildLeckStellen.java",
            "BildKorpusSelbstpruefungTest.java", "BildKorpusSiegelTest.java");

    @Test
    void importe_keineTexterkennung_keinJna_nurDerMalerUndDieLeserBenutzenDasBildpaket() throws IOException {
        Path ordner = Path.of("src", "test", "java", "de", "skillshield", "io", "bild");
        for (String q : NEUE_QUELLEN) {
            String t = Files.readString(ordner.resolve(q), StandardCharsets.UTF_8);
            assertFalse(t.contains("com.sun." + "jna"), q);
            assertFalse(t.contains("net." + "sourceforge"), q);
        }
        Set<String> mitBildpaket = new TreeSet<>();
        try (var s = Files.list(ordner)) {
            for (Path p : s.filter(x -> x.toString().endsWith(".java")).toList()) {
                String t = Files.readString(p, StandardCharsets.UTF_8);
                if (t.contains("import javax." + "imageio")) {
                    mitBildpaket.add(p.getFileName().toString());
                }
            }
        }
        assertEquals(Set.of("JdkLeser.java", "JdkLeserMessungTest.java", "PruefbildMaler.java"), mitBildpaket,
                "Plan N-10 Nr. 2: die einzigen Testquellen mit dem Bildpaket des JDK");
        for (String q : List.of("BildBaukasten.java", "BildRohleser.java", "BoeseBilder.java", "ZufallsBilder.java",
                "BildLeckStellen.java", "BildTestwerte.java", "BildKorpusSaetze.java")) {
            String t = Files.readString(ordner.resolve(q), StandardCharsets.UTF_8);
            assertFalse(t.contains("java." + "awt"), q + " zeichnet nicht");
        }
    }
}
