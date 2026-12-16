package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import de.skillshield.io.pdf.PruefstandZugang;
import de.skillshield.io.pdf.PruefstandZugang.Erwartung;
import de.skillshield.io.pdf.PruefstandZugang.Stelle;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.DateiAttrappen.DateiDialoge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

/**
 * Der Gesamt-Lecktest ueber die Sitzung (datei-import-pdf T-7; AK-29, das zentrale Sicherheitskriterium; N-52 Nr. 2):
 * Alle 58 Stellen des Pruefstands laufen als echte {@code .pdf}-Dateien durch die {@link Sitzung} (Laden, Scannen,
 * Speichern als {@code .txt}) mit den Dialogen der Tests. Das Ergebnis jeder Stelle ist "Datei abgelehnt" oder "die
 * Marke steht nirgends roh in der Ausgabe" (Bytes in UTF-8, UTF-16 und Latin-1, und im Text), und zusaetzlich steht sie
 * nicht in Bericht, Statuszeile, Fenstertitel, Fehlertexten, Rueckfragetexten, Namensvorschlag und den
 * Textdarstellungen der Sitzung. Einzige Ausnahme ist das Anzeigefeld, das den Namen der Quelle zeigt (G-4). Dazu
 * loesen zwei Tests M-2 (Quelle nicht lesbar) und M-17 (Schreibfehler beim Speichern) mit PDF-Quelle ueber die
 * Sitzung aus und pruefen den Text ohne Marke; die uebrigen Gruende der Matrix sind fuer PDF nicht erreichbar und
 * werden benannt (N-52).
 *
 * <p>Die Stellen liefert {@link PruefstandZugang} aus dem eingefrorenen Pruefstand von skillshield-io. Der io-Test
 * {@code PdfLecktestIoTest} belegt dieselben Stellen ueber die Fassade. Alle Daten sind erfunden; alle Dateien liegen
 * in {@code @TempDir}.
 */
class PdfLecktestGesamtTest {

    /** Eine Marke in Namen von Datei und Ordner fuer M-2 und M-17: darf nur im Anzeigefeld erscheinen. */
    private static final String NAMENSMARKE = "lecktestgesamt-xk9";

    @TempDir
    Path wurzel;

    private static List<Stelle> stellen() {
        return PruefstandZugang.stellen();
    }

    @Test
    void esGibtGenau58StellenOhneLuecke_undJedeMarkeStehtInDerEingabeAnIhrerStelle() {
        List<Stelle> alle = stellen();
        assertEquals(58, alle.size());
        Set<Integer> nummern = new HashSet<>();
        for (Stelle s : alle) {
            assertTrue(nummern.add(s.nr()), "doppelte Nummer " + s.nr());
            assertTrue(s.nachweisImEingang(), "Stelle " + s.nr() + ": Marke nicht an ihrer Stelle");
        }
    }

    @TestFactory
    Stream<DynamicTest> jedeStelleLiefertAbgelehntOderDieMarkeStehtNirgendsInAusgabeBerichtStatusUndDialogen() {
        return stellen().stream().map(s -> DynamicTest.dynamicTest(String.format("%02d %s", s.nr(), s.name()),
                () -> pruefe(s)));
    }

    private void pruefe(Stelle s) throws IOException {
        Path ordner = s.quellordner() != null ? wurzel.resolve("s" + s.nr()).resolve(s.quellordner())
                : wurzel.resolve("s" + s.nr());
        Files.createDirectories(ordner);
        Path quelle = Files.write(ordner.resolve(s.quellname() != null ? s.quellname() : "stelle.pdf"), s.datei());
        if (s.beilageName() != null) {
            Files.write(ordner.resolve(s.beilageName()), s.beilage());
        }
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        dialoge.oeffnenPfade.add(quelle.toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));

        String marke = s.marke();
        String anfang = marke.substring(0, marke.indexOf('@'));
        if (sitzung.geladeneDatei().isEmpty()) {
            Ablehnung erwartet = switch (s.erwartung()) {
                case M7 -> Ablehnung.UNGUELTIG;
                case M8 -> Ablehnung.GESCHUETZT;
                case M13 -> Ablehnung.NICHT_GEPRUEFT;
                default -> throw new AssertionError("Stelle " + s.nr() + " abgelehnt, erwartet: " + s.erwartung());
            };
            assertEquals(1, dialoge.fehler.size(), "Stelle " + s.nr() + ": genau eine Fehlermeldung");
            assertTrue(sitzung.statusleiste().meldung().equals(dialoge.fehler.get(0)), "Stelle " + s.nr());
            assertTrue(dialoge.fehler.get(0).startsWith(abgelehntAnfang(erwartet)),
                    "Stelle " + s.nr() + ": falscher Grund");
            ohneMarke(sichtbar(sitzung, dialoge, false), marke, anfang, s.nr(), "abgelehnt");
            assertEquals(ScanZustand.KEIN_SCAN, sitzung.scanZustand(), "Stelle " + s.nr());
            return;
        }
        assertTrue(s.erwartung() == Erwartung.ERSETZT || s.erwartung() == Erwartung.NICHT_UEBERNOMMEN,
                "Stelle " + s.nr() + " wurde geladen, erwartet war: " + s.erwartung());
        boolean namenStelle = s.quellname() != null || s.quellordner() != null;
        // das Anzeigefeld darf den Namen der Quelle zeigen; sonst steht die Marke nirgends in den Texten
        ohneMarke(sichtbar(sitzung, dialoge, false), marke, anfang, s.nr(), "nach dem Laden");
        if (!namenStelle) {
            ohneMarke(sitzung.dateianzeige().orElse(""), marke, anfang, s.nr(), "Anzeigefeld");
        }

        Attrappen.scannen(sitzung, "ignoriert im Dateimodus");
        Path ziel = wurzel.resolve("aus-" + s.nr() + ".txt");
        dialoge.speichernPfade.add(ziel.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());

        assertTrue(Files.exists(ziel), "Stelle " + s.nr() + ": gespeichert");
        assertEquals(List.of(), dialoge.fehler, "Stelle " + s.nr() + ": keine Fehlermeldung");
        String text = sitzung.geladeneDatei().orElseThrow().text();
        byte[] ausgabe = Files.readAllBytes(ziel);
        if (s.erwartung() == Erwartung.ERSETZT) {
            assertTrue(text.contains(marke), "Stelle " + s.nr() + ": die Marke ist Seitentext");
            assertTrue(sitzung.zeilen().stream().anyMatch(z -> z.fund().originalValue().equals(marke)),
                    "Stelle " + s.nr() + ": die Marke ist ein Fund");
        } else {
            assertFalse(text.contains(marke), "Stelle " + s.nr() + ": die Marke ist nicht im Text");
        }
        assertFalse(sitzung.textFuerKi().contains(marke), "Stelle " + s.nr() + ": Bereich 3");
        assertFalse(sitzung.textFuerKi().contains(anfang), "Stelle " + s.nr() + ": Bereich 3, Anfang");
        for (var cs : List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16BE,
                StandardCharsets.ISO_8859_1)) {
            assertFalse(enthaelt(ausgabe, marke.getBytes(cs)), "Stelle " + s.nr() + ": roh in der Ausgabe " + cs);
            assertFalse(enthaelt(ausgabe, anfang.getBytes(cs)), "Stelle " + s.nr() + ": Anfang roh " + cs);
        }
        assertEquals(sitzung.textFuerKi(), new String(ausgabe, StandardCharsets.UTF_8), "Stelle " + s.nr());
        // die Texte der Oberflaeche nach dem Speichern: Statuszeile, Bericht, Rueckfragen, Vorschlag, Textdarstellungen
        String sichtbar = sichtbar(sitzung, dialoge, true);
        if (namenStelle) {
            // nur das Anzeigefeld nennt den Namen; alles andere bleibt ohne Marke
            assertTrue(sitzung.dateianzeige().orElseThrow().length() > 0);
        }
        ohneMarke(sichtbar, marke, anfang, s.nr(), "nach dem Speichern");
        assertEquals(Texte.dateiGespeichert((int) sitzung.zeilen().stream().filter(FundZeile::angewaehlt).count()),
                sitzung.statusleiste().meldung(), "Stelle " + s.nr());
    }

    /** Alle Texte, die die Oberflaeche zu Dateien zeigt, ausser dem Anzeigefeld mit dem Namen der Quelle. */
    private static String sichtbar(Sitzung sitzung, DateiDialoge dialoge, boolean nachSpeichern) {
        StringBuilder b = new StringBuilder();
        b.append(sitzung.statusleiste().meldung()).append('|').append(sitzung.statusleiste().zuordnung());
        b.append('|').append(sitzung.dateibericht().orElse(""));
        b.append('|').append(sitzung).append('|').append(sitzung.dateibedienung());
        sitzung.geladeneDatei().ifPresent(d -> b.append('|').append(d).append('|').append(d.bericht()));
        b.append('|').append(Texte.FENSTERTITEL);
        b.append('|').append(dialoge.fehler).append('|').append(dialoge.fragetexte).append('|')
                .append(dialoge.vorschlaege).append('|').append(dialoge.fragen);
        b.append('|').append(sitzung.bedienzustand().sperrgrund().values());
        if (nachSpeichern) {
            b.append('|').append(sitzung.zeilen().stream().map(z -> z.platzhalter()).toList());
        }
        return b.toString();
    }

    private static void ohneMarke(String text, String marke, String anfang, int nr, String wo) {
        assertFalse(text.contains(marke), "Stelle " + nr + ": Marke in " + wo);
        assertFalse(text.contains(anfang), "Stelle " + nr + ": Anfang der Marke in " + wo);
    }

    /** Der feste Anfang der Meldung zu einem Grund (aus dem Text des Programms, nicht aus diesem Test). */
    private static String abgelehntAnfang(Ablehnung grund) {
        String m = Texte.ablehnung(new DateiAbgelehnt(grund), Dateiformat.PDF);
        return m.substring(0, Math.min(m.length(), 24));
    }

    private static boolean enthaelt(byte[] heu, byte[] nadel) {
        for (int i = 0; i + nadel.length <= heu.length; i++) {
            int j = 0;
            while (j < nadel.length && heu[i + j] == nadel[j]) {
                j++;
            }
            if (j == nadel.length) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ N-52 Nr. 2: M-2 und M-17 mit PDF-Quelle

    @Test
    void m2_eineNichtLesbarePdfQuelleMeldetDenFestenTextOhneNamenUndPfad() throws IOException {
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        Path ordnerMitMarke = Files.createDirectory(wurzel.resolve("ordner-" + NAMENSMARKE));
        List<Path> quellen = new ArrayList<>();
        quellen.add(ordnerMitMarke.resolve("fehlt-" + NAMENSMARKE + ".pdf")); // nicht vorhanden
        quellen.add(Files.createDirectory(ordnerMitMarke.resolve("ordner-" + NAMENSMARKE + ".pdf"))); // ein Ordner
        String erwartet = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_LESBAR));

        for (Path quelle : quellen) {
            dialoge.oeffnenPfade.add(quelle.toString());
            DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));

            assertEquals(erwartet, sitzung.statusleiste().meldung());
            assertEquals(erwartet, dialoge.fehler.get(dialoge.fehler.size() - 1));
            assertTrue(sitzung.geladeneDatei().isEmpty(), "nichts geladen");
            assertEquals(ScanZustand.KEIN_SCAN, sitzung.scanZustand());
            ohneMarke(sichtbar(sitzung, dialoge, false), NAMENSMARKE, NAMENSMARKE, 0, "M-2");
        }
        assertEquals(2, dialoge.fehler.size());
    }

    @Test
    void m17_einSchreibfehlerBeimSpeichernEinerPdfQuelleMeldetDenFestenTextOhnePfadUndLaesstDenScanGueltig()
            throws IOException {
        Stelle s = stellen().get(0);
        DateiDialoge dialoge = new DateiDialoge();
        Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
        Path quelle = Files.write(wurzel.resolve("quelle.pdf"), s.datei());
        dialoge.oeffnenPfade.add(quelle.toString());
        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
        Attrappen.scannen(sitzung, "egal");
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand());
        // der Zielordner fehlt: kein Schreiben moeglich
        Path ziel = wurzel.resolve("fehlt-" + NAMENSMARKE).resolve("aus.txt");
        dialoge.speichernPfade.add(ziel.toString());

        DateiAttrappen.ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());

        String erwartet = Texte.ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT));
        assertEquals(erwartet, sitzung.statusleiste().meldung());
        assertEquals(erwartet, dialoge.fehler.get(dialoge.fehler.size() - 1));
        assertFalse(Files.exists(ziel.getParent()), "es wurde nichts angelegt");
        assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand(), "der Scan bleibt gueltig");
        assertTrue(sitzung.bedienzustand().istAktiv(Funktion.DATEI_SPEICHERN), "erneut speichern ist moeglich");
        assertFalse(sitzung.bedienzustand().istAktiv(Funktion.DATEI_ZURUECKUEBERSETZEN), "nichts eingefroren");
        ohneMarke(sichtbar(sitzung, dialoge, false), NAMENSMARKE, NAMENSMARKE, 0, "M-17");
        ohneMarke(sichtbar(sitzung, dialoge, false), s.marke(), s.marke().substring(0, s.marke().indexOf('@')), 0,
                "M-17, Inhalt");
    }

    // ------------------------------------------------------------------ N-52 Nr. 2: die uebrigen Gruende

    /** Die Gruende der Matrix, die mit einer PDF-Quelle nicht erreichbar sind, mit dem Grund dafuer (N-52 Nr. 2). */
    private static Map<Ablehnung, String> nichtAnwendbar() {
        Map<Ablehnung, String> m = new EnumMap<>(Ablehnung.class);
        m.put(Ablehnung.ZEICHENSATZ, "M-6 prueft nur die Textformate (UTF-8, Windows-1252); PDF hat keinen");
        m.put(Ablehnung.MAKROS, "M-9 gilt nur fuer Word- und Excel-Dateien mit Makros");
        m.put(Ablehnung.ARCHIVAUFBAU, "M-11 betrifft den ZIP-Aufbau von Word und Excel");
        m.put(Ablehnung.XML, "M-12 betrifft das XML von Word und Excel");
        m.put(Ablehnung.RESTFUND, "M-14 ist die Restsuche der Office-Dateien; PDF hat keinen uebrigen Text");
        m.put(Ablehnung.NICHT_ERSETZBAR, "M-15 betrifft Einheiten und Trennstellen der Office-Dateien");
        m.put(Ablehnung.NICHT_DARSTELLBAR, "M-18 tritt nur beim Zurueckuebersetzen einer Textdatei auf, nie bei UTF-8");
        // Erweitert durch datei-import-screenshots T-6 (Kap. 11, Regel fuer unerwartete Faelle: nur neue Werte): M-23
        // bis M-27 betreffen Bilddateien und die Texterkennung, nie eine PDF-Datei
        m.put(Ablehnung.BILDMASSE, "M-23 betrifft nur die Masse von Bildern");
        m.put(Ablehnung.TEXTERKENNUNG_FEHLT, "M-24 betrifft nur die Texterkennung fuer Bilder");
        m.put(Ablehnung.SPRACHMODELL_FEHLT, "M-25 betrifft nur die Sprachmodelle der Texterkennung fuer Bilder");
        m.put(Ablehnung.NICHT_SICHER_LESBAR, "M-26 betrifft nur den erkannten Text eines Bildes");
        m.put(Ablehnung.TEXTERKENNUNG_FEHLER, "M-27 betrifft nur die Texterkennung fuer Bilder");
        return m;
    }

    @Test
    void dieUebrigenGruendeDerMatrixSindFuerPdfNichtErreichbar_keineStelleLiefertSie() throws IOException {
        Map<Ablehnung, String> nicht = nichtAnwendbar();
        assertEquals(12, nicht.size(), "sieben der Stufe 1 und M-23 bis M-27 (datei-import-screenshots T-6)");
        Set<Ablehnung> erreicht = EnumSet.noneOf(Ablehnung.class);
        Set<String> gesehen = new HashSet<>();
        for (Stelle s : stellen()) {
            Path quelle = Files.write(wurzel.resolve("n" + s.nr() + ".pdf"), s.datei());
            if (s.beilageName() != null) {
                Files.write(wurzel.resolve(s.beilageName()), s.beilage());
            }
            DateiDialoge dialoge = new DateiDialoge();
            Sitzung sitzung = Sitzung.standard(new TestZwischenablage(), dialoge);
            dialoge.oeffnenPfade.add(quelle.toString());
            DateiAttrappen.ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
            if (sitzung.geladeneDatei().isPresent()) {
                continue;
            }
            String meldung = sitzung.statusleiste().meldung();
            gesehen.add(meldung);
            for (Ablehnung grund : Ablehnung.values()) {
                for (Teilart teil : teilarten(grund)) {
                    DateiAbgelehnt a = teil == null ? new DateiAbgelehnt(grund, 1) : new DateiAbgelehnt(grund, teil, 1);
                    if (meldung.equals(Texte.ablehnung(a, Dateiformat.PDF))) {
                        erreicht.add(grund);
                    }
                }
            }
        }
        assertFalse(gesehen.isEmpty(), "es gab Ablehnungen");
        for (Ablehnung grund : nicht.keySet()) {
            assertFalse(erreicht.contains(grund), "M-" + grund.nummer() + " ist fuer PDF nicht anwendbar: "
                    + nicht.get(grund));
        }
        assertTrue(erreicht.containsAll(EnumSet.of(Ablehnung.UNGUELTIG, Ablehnung.GESCHUETZT,
                Ablehnung.NICHT_GEPRUEFT)), "die erreichbaren Gruende der Stellen: " + erreicht);
        // jeder Grund steht in einer Gruppe: nicht anwendbar, durch eine Stelle belegt oder gesondert belegt
        Set<Ablehnung> gesondert = EnumSet.of(Ablehnung.FORMAT, Ablehnung.NICHT_LESBAR, Ablehnung.KEIN_TEXT,
                Ablehnung.ZU_GROSS, Ablehnung.ZU_LANG, Ablehnung.ARCHIVGRENZEN, Ablehnung.ZIEL,
                Ablehnung.NICHT_GESPEICHERT, Ablehnung.SEITEN_OHNE_TEXT, Ablehnung.TEXT_UNLESBAR,
                Ablehnung.ZU_AUFWENDIG, Ablehnung.PDF_NICHT_ZURUECK);
        Set<Ablehnung> alle = EnumSet.noneOf(Ablehnung.class);
        alle.addAll(nicht.keySet());
        alle.addAll(erreicht);
        alle.addAll(gesondert);
        assertEquals(EnumSet.allOf(Ablehnung.class), alle, "jeder der 27 Gruende ist einer Gruppe zugeordnet");
    }

    private static List<Teilart> teilarten(Ablehnung grund) {
        List<Teilart> l = new ArrayList<>();
        if (grund == Ablehnung.NICHT_GEPRUEFT) {
            l.addAll(List.of(Teilart.values()));
        } else {
            l.add(null);
        }
        return l;
    }
}
