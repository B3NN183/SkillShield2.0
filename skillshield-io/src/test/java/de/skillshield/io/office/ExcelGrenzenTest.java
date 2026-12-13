package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Teilart;
import de.skillshield.io.Zufallsdateien;
import de.skillshield.io.export.Restsuche;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen von T-6 (datei-import-stufe1 Kap. 13, ab G-40) und die Fehlalarm-Messung der erweiterten
 * Normalform der Restsuche (G-37: Umlaute, Bindestriche). Jede Grenze ist ein Test {@code bekannteGrenze...}, der
 * festhalten soll, was das Programm nicht leistet. Alle Daten sind erfunden.
 */
class ExcelGrenzenTest {

    private static final String MARKE = "grenze-6b0e@example.org";
    private static final String BLATT = "xl/worksheets/sheet1.xml";

    private static OoxmlBaukasten.Xlsx basis() {
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", "Betriebsliste");
        return m;
    }

    private static int sperrend(String rest, String wert) {
        // Erweitert durch datei-import-stufe1 T-7: die eine Fassung von pruefen
        return Restsuche.pruefen(List.of(rest), Set.of(), text -> List.of(), Set.of(), Set.of(wert)).sperrend();
    }

    // ------------------------------------------------------------------ G-37 (Rest, nach der Erweiterung von T-6)

    @Test
    void bekannteGrenzeG37_wasDieWoertlicheSucheImRestAuchNachT6NichtFindet() {
        assertEquals(0, sperrend("Muller", "Müller"), "ein Umlaut, der ohne Punkte geschrieben ist (u statt ue)");
        assertEquals(0, sperrend("Müller", "Müller"), "ein Umlaut aus zwei Zeichen (Grundbuchstabe, Punkte)");
        assertEquals(0, sperrend("Wiki", "wiki-test.example.org"), "ein Teil eines Servernamens mit Bindestrich");
        assertEquals(0, sperrend("xMustermannx", "Mustermann"), "ein Wortteil in einem laengeren Wort");
        assertEquals(0, sperrend("Mustermann", "Mu"), "ein Wert unter der Mindestlaenge");
        assertEquals(0, sperrend("Ann", "Ann-Lisa Mustermann Probe"), "ein Teilwort unter vier Buchstaben");
    }

    @Test
    void dieErweiterteNormalformFindetUmlauteUndBindestricheAmKorpusOhneFehlalarm_messung() throws Exception {
        Set<String> werte = new HashSet<>();
        for (int i = 0; i < Zufallsdateien.JE_FORMAT; i++) {
            for (Zufallsdateien.PruefFormat f : List.of(Zufallsdateien.PruefFormat.DOCX,
                    Zufallsdateien.PruefFormat.XLSX)) {
                for (String einheit : Zufallsdateien.erzeuge(f, i).einheiten()) {
                    DateiTestHilfe.standard().apply(einheit).forEach(fund -> werte.add(fund.originalValue()));
                }
            }
        }
        for (String zeile : DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt").split("\n", -1)) {
            DateiTestHilfe.standard().apply(zeile).forEach(fund -> werte.add(fund.originalValue()));
        }
        int ausDateien = werte.size();
        werte.addAll(List.of("Anna-Lena Müller", "Hans-Peter Groß", "Jörg Köhler", "Dr. Erika Musterfrau",
                "Kunde Müller-Lüdenscheidt GmbH", "srv-app07.kvbsp.local", "wiki-test.example.org",
                "Maria-Theresia von Beispiel", "Bäckerei Schröder", "Straße Nord-Ost"));
        Function<String, List<Finding>> keiner = text -> List.of();
        int treffer = 0;
        int dateien = 0;
        int resttexte = 0;
        for (OfficeFehlalarmKorpus.Datei d : OfficeFehlalarmKorpus.alle()) {
            Auszug a = d.docx() ? WordTestHilfe.auszug(d.bytes()) : ExcelTestHilfe.auszug(d.bytes());
            resttexte += a.resttexte().size();
            treffer += Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), keiner, Set.of(), werte).sperrend();
            dateien++;
        }
        assertEquals(0, treffer);
        DateiTestHilfe.schreibeMessung("t6-restsuche-normalform.txt", List.of("angewaehlteWerte=" + werte.size()
                + " davonAusDateien=" + ausDateien + " korpusDateien=" + dateien + " resttexte=" + resttexte
                + " treffer=" + treffer));
    }

    // ------------------------------------------------------------------ G-40 bis G-44

    @Test
    void bekannteGrenzeG40_einEingebauterNameAnEinerStandardstelleWirdNichtAlsTeilwortGefunden() throws Exception {
        // G-40: Steht ein eingebauter Name (Liste in Restsuche) an einer Standardstelle, trifft ihn die Teilwort-Suche
        // nicht; ein Fund "Anna Office" findet das Wort im Namen des Designs also nicht. Der ganze Wert und der Scanner
        // suchen dort weiter. Jeder andere Name, auch an einer Standardstelle, wird nach Teilwoertern gesucht.
        Auszug a = ExcelTestHilfe.auszug(basis().bytes());
        Function<String, List<Finding>> keiner = text -> List.of();

        assertTrue(a.resttexteNurGanz().contains("Office"));
        // Erweitert durch datei-import-stufe1 T-7: die Liste der eingebauten Namen steht in Paketregeln
        assertTrue(Paketregeln.eingebaut("Office") && Paketregeln.eingebaut("table grid"));
        assertFalse(Paketregeln.eingebaut("Mustermann") || Paketregeln.eingebaut("Roman")
                || Paketregeln.eingebaut("Light"));
        assertEquals(0, Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), keiner, Set.of(),
                Set.of("Anna Office")).sperrend());
        assertEquals(1, Restsuche.pruefen(a.resttexte(), a.resttexteNurGanz(), keiner, Set.of(),
                Set.of("Office")).sperrend(), "der ganze Wert wird dort weiter gefunden");
    }

    @Test
    void bekannteGrenzeG41_ineinerDruckzeileHaengtDemFundEinFormatcodeAn() throws Exception {
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleInline("A1", "x").druckkopf(MARKE, "Seite");
        Auszug a = ExcelTestHilfe.auszug(m.bytes());
        Set<String> werte = new HashSet<>();
        for (String rest : a.resttexte()) {
            DateiTestHilfe.standard().apply(rest).forEach(f -> werte.add(f.originalValue()));
        }

        // der Scanner findet die Adresse samt dem Code "&L" (hier das L); abwaehlen laesst sich nur dieser Wert
        assertTrue(werte.stream().anyMatch(w -> w.endsWith(MARKE) && !w.equals(MARKE)), werte.toString());
    }

    @Test
    void bekannteGrenzeG42_jedeFormelLehntDieDateiAb_auchEineeinfacheSumme_nurBezuegeZahlenUndListenNicht() {
        OoxmlBaukasten.Xlsx m = basis();
        m.blatt("Zwei").zelleFormel("A1", "1+2", "3");
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> ExcelTestHilfe.auszug(m.bytes()));
        assertEquals(Ablehnung.NICHT_GEPRUEFT, e.grund());
        assertEquals(Teilart.FORMELN, e.teilart().orElseThrow());
        assertEquals(1, e.zahl());
        // Gegenstueck: ein definierter Name mit Bezug, eine Zahl und eine woertliche Liste sind zulaessig
        assertTrue(ExcelRegeln.reinerBezug("Tabelle1!$A$1:$B$3"));
        assertTrue(ExcelRegeln.zahl("100"));
        assertTrue(ExcelRegeln.literaleListe("\"a,b\""));
    }

    @Test
    void bekannteGrenzeG43_einZelltextMitWagenruecklaufIstRestUndNichtErsetzbar() throws Exception {
        byte[] xlsx = WordAbgelehntTest.ersetzeTeil(basis().bytes(), BLATT, "</sheetData>",
                "<row r=\"3\"><c r=\"A3\" t=\"inlineStr\"><is><t>vor&#13;nach " + MARKE
                        + "</t></is></c></row></sheetData>");
        Auszug a = ExcelTestHilfe.auszug(xlsx);

        assertEquals("Betriebsliste", a.text());
        assertTrue(a.resttexte().stream().anyMatch(s -> s.contains(MARKE)), "der Text steht im Rest");
    }

    @Test
    void bekannteGrenzeG44_eineZelleHatHoechstens32767Zeichen_derPlatzhalterDarfSieNichtDarueberHeben()
            throws Exception {
        assertEquals(32_767, Auszug.MAX_ZELLE);
        List<String> zeilen = new ArrayList<>(List.of("y".repeat(Auszug.MAX_ZELLE)));
        OoxmlBaukasten.Xlsx m = new OoxmlBaukasten.Xlsx();
        m.blatt("Tabelle1").zelleInline("A1", zeilen.get(0));
        Auszug a = ExcelTestHilfe.auszug(m.bytes());
        // eine um ein Zeichen laengere Zelle nach dem Ersetzen waere nicht mehr speicherbar
        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> a.schreiben(List.of(), a.text() + "z"));
        assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
        assertFalse(a.text().contains("z"));
    }
}
