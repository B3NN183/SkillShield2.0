package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.pdf.PdfBaukasten.Schrift;
import de.skillshield.io.pdf.PdfBaukasten.Seite;
import de.skillshield.io.pdf.PdfLeckStellen.Erwartung;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Der Text-Durchgang ueber {@link PdfDatei} (datei-import-pdf T-4b: AK-8 bis AK-13, AK-15, AK-16 Textteil, AK-17, AK-5
 * und AK-52, soweit io): Vollstaendigkeit und Reihenfolge, Seitentrenner, Tabellenzeile, Kopf- und Fusszeilen,
 * verborgener Text, Bereinigung an echten Pruefdateien, Silbentrennung, Lesbarkeit. Alle Pruefdateien baut
 * {@link PdfBaukasten} ohne Bibliothek; ein Test liest Dateien nie roh durch die Bibliothek. Die Einordnung (M-19,
 * M-20, M-3), die Zaehlung der uebrigen Inhalte und die Ausgabe gehoeren zu T-5 und T-6; hier werden die Zahlen
 * belegt, auf die sie sich stuetzen. Alle Daten sind erfunden.
 */
class PdfTextTest {

    private static final Function<String, List<Finding>> SCANNER = DateiTestHilfe.standard();

    private static PdfDatei.Ergebnis lies(byte[] datei, String name) {
        return geladen(datei, 30, name);
    }

    /** Eine einseitige Datei, deren Zeilen alle in der Type0-Schrift stehen (jedes Zeichen ueber die Zuordnung). */
    private static byte[] typ0(String... zeilen) {
        PdfBaukasten k = PdfBaukasten.neu();
        Seite s = k.seite();
        double y = 800;
        for (String z : zeilen) {
            s.zeile(50, y, 12, z, Schrift.TYPE0);
            y -= 16;
        }
        return k.bytes();
    }

    private static boolean istFund(String text, String wert) {
        return SCANNER.apply(text).stream().anyMatch(f -> f.originalValue().equals(wert));
    }

    private static int vorkommen(String text, String teil) {
        int n = 0;
        for (int i = text.indexOf(teil); i >= 0; i = text.indexOf(teil, i + 1)) {
            n++;
        }
        return n;
    }

    // ---------------------------------------------------------------------------------------------- AK-8, AK-9

    private static byte[] fuenfSeiten() {
        PdfBaukasten k = PdfBaukasten.neu();
        for (int i = 1; i <= 5; i++) {
            k.seite().zeile(50, 780, 12, "Seite " + i + " Marke " + marke(500 + i))
                    .zeile(50, 760, 12, "Kennwort Seite " + i + ": " + DateiTestHilfe.ticketPasswort() + i)
                    .zeile(50, 740, 12, "Ende der Seite " + i);
        }
        return k.bytes();
    }

    private static String erwartetSeite(int i) {
        return "Seite " + i + " Marke " + marke(500 + i) + "\nKennwort Seite " + i + ": "
                + DateiTestHilfe.ticketPasswort() + i + "\nEnde der Seite " + i;
    }

    @Test
    void ak8_fuenfSeitenInSeitenreihenfolge_jedeMarkeGenauEinmal_undAlsFund() {
        PdfDatei.Ergebnis r = lies(fuenfSeiten(), "fuenf Seiten");
        List<String> seiten = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            seiten.add(erwartetSeite(i));
        }
        PdfPruefLese.gleich(String.join("\n\n", seiten), r.text(), "fuenf Seiten");
        assertEquals(5, r.bericht().seiten());
        for (int i = 1; i <= 5; i++) {
            assertEquals(1, vorkommen(r.text(), marke(500 + i)), "Marke " + i + " genau einmal");
            assertTrue(istFund(r.text(), marke(500 + i)), "Marke " + i + " ist ein Fund");
        }
    }

    /** Dreht die Reihenfolge der Kinder im Seitenbaum um (gleiche Laenge): die Seiten liegen anders in der Datei. */
    private static byte[] kinderUmgekehrt(byte[] datei) {
        String s = new String(datei, StandardCharsets.ISO_8859_1);
        int von = s.indexOf("/Kids [") + "/Kids [".length();
        int bis = s.indexOf(']', von);
        String[] teile = s.substring(von, bis).trim().split(" 0 R ?");
        List<String> nummern = new ArrayList<>(List.of(teile));
        Collections.reverse(nummern);
        StringBuilder neu = new StringBuilder();
        for (String n : nummern) {
            neu.append(neu.length() == 0 ? "" : " ").append(n).append(" 0 R");
        }
        String alt = s.substring(von, bis);
        String rand = alt.substring(alt.stripTrailing().length()); // Leerraum vor der schliessenden Klammer bleibt
        assertEquals(alt.length(), neu.length() + rand.length(), "der Tausch aendert die Laenge nicht");
        return (s.substring(0, von) + neu + rand + s.substring(bis)).getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void ak8_vertauschteAblage_derTextFolgtDemSeitenbaum_nichtDerReihenfolgeDerDateiteile() {
        byte[] umgekehrt = kinderUmgekehrt(fuenfSeiten());
        assertFalse(java.util.Arrays.equals(umgekehrt, fuenfSeiten()));
        PdfDatei.Ergebnis r = lies(umgekehrt, "vertauscht");
        List<String> seiten = new ArrayList<>();
        for (int i = 5; i >= 1; i--) {
            seiten.add(erwartetSeite(i));
        }
        PdfPruefLese.gleich(String.join("\n\n", seiten), r.text(), "vertauscht");
        assertEquals(5, r.bericht().seiten());
    }

    @Test
    void ak8_innerhalbEinerSeiteStehenDieZeilenVonObenNachUnten_auchBeiVertauschterReihenfolgeImInhalt() {
        PdfBaukasten k = PdfBaukasten.neu();
        // im Inhaltsstrom zuerst die untere, dann die obere Zeile
        k.seite().zeile(50, 500, 12, "unten").zeile(50, 700, 12, "oben").zeile(50, 600, 12, "mitte");
        assertEquals("oben\nmitte\nunten", lies(k.bytes(), "Reihenfolge").text());
    }

    @Test
    void ak9_zwischenZweiSeitenStehtGenauEineLeerzeile_nichtsWirdEingefuegt() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().zeile(50, 780, 12, "erste Zeile").zeile(50, 760, 12, "letzte der ersten");
        k.seite().zeile(50, 780, 12, "zweite Seite");
        String text = lies(k.bytes(), "Trenner").text();
        assertEquals("erste Zeile\nletzte der ersten\n\nzweite Seite", text);
        assertFalse(text.contains("\r"));
        assertFalse(text.contains("\n\n\n"));
    }

    @Test
    void ak9_seitenOhneTextEntfallen_leereSeitenAmAnfangUndEndeStehenNicht() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite();
        k.seite().zeile(50, 780, 12, "nur diese");
        k.seite();
        PdfDatei.Ergebnis r = lies(k.bytes(), "leere Seiten");
        assertEquals("nur diese", r.text());
        assertEquals(3, r.bericht().seiten());
    }

    // ---------------------------------------------------------------------------------------------- AK-10

    @Test
    void ak10_tabellenzeile_beschriftungUndWertStehenInDerselbenZeile_diefundeSindGleichDerEinzeiligenFassung() {
        List<String> soll = ReferenzTicketPdf.erwartetZeilen();
        String tabelle = lies(ReferenzTicketPdf.tabelle(), "Tabelle").text();
        String fliess = lies(ReferenzTicketPdf.fliesstext(), "Fliesstext").text();
        PdfPruefLese.gleich(String.join("\n", soll), fliess, "Fliesstext");
        PdfPruefLese.gleich(String.join("\n", soll), tabelle, "Beschriftung und Wert stehen in einer Zeile");
        assertTrue(ReferenzTicketPdf.tabellenzeilen() >= 5, "die Tabelle hat mindestens fuenf Zeilen");
        List<String> ausFliess = DateiTestHilfe.beschreibe(SCANNER.apply(fliess));
        List<String> ausTabelle = DateiTestHilfe.beschreibe(SCANNER.apply(tabelle));
        assertEquals(ausFliess, ausTabelle, "Typ, Lage, Konfidenz und Quelle der Funde sind gleich");
        PdfPruefLese.gleich(SCANNER.apply(fliess).stream().map(Finding::originalValue).toList(),
                SCANNER.apply(tabelle).stream().map(Finding::originalValue).toList(), "Fundtexte");
        assertFalse(SCANNER.apply(tabelle).isEmpty(), "das Referenz-Ticket enthaelt Funde");
    }

    @Test
    void ak10_eineTabelleMitBeschriftungUndWert_stehtInEinerZeile_beschriftungZuerst() {
        PdfBaukasten k = PdfBaukasten.neu();
        k.seite().tabelle(new double[] {50, 250}, 700, 14, 10,
                new String[][] {{"Melder:", marke(510)}, {"Betroffen:", "Druckdienst"}, {"Status:", "Offen"}});
        assertEquals("Melder: " + marke(510) + "\nBetroffen: Druckdienst\nStatus: Offen",
                lies(k.bytes(), "Tabelle klein").text());
    }

    // ---------------------------------------------------------------------------------------------- AK-11

    @Test
    void ak11_kopfUndFusszeilen_stehenEinmalJeSeiteAnIhrerStelle_undSindFunde() {
        PdfBaukasten k = PdfBaukasten.neu();
        for (int i = 1; i <= 3; i++) {
            k.seite().zeile(50, 820, 9, "Kopf " + marke(520))
                    .zeile(50, 700, 12, "Inhalt " + i)
                    .zeile(50, 20, 9, "Fuss " + marke(521) + " Seite " + i);
        }
        PdfDatei.Ergebnis r = lies(k.bytes(), "Kopf und Fuss");
        List<String> seiten = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            seiten.add("Kopf " + marke(520) + "\nInhalt " + i + "\nFuss " + marke(521) + " Seite " + i);
        }
        PdfPruefLese.gleich(String.join("\n\n", seiten), r.text(), "Kopf und Fuss");
        long kopf = SCANNER.apply(r.text()).stream().filter(f -> f.originalValue().equals(marke(520))).count();
        long fuss = SCANNER.apply(r.text()).stream().filter(f -> f.originalValue().equals(marke(521))).count();
        assertEquals(3, kopf, "der Wert im Kopf ist auf jeder Seite ein Fund");
        assertEquals(3, fuss, "der Wert im Fuss ist auf jeder Seite ein Fund");
    }

    // ---------------------------------------------------------------------------------------------- AK-12

    @TestFactory
    Stream<DynamicTest> ak12_jederSeitentextDerLeckStellen1Bis12_stehtImTextUndIstEinFund() {
        List<PdfLeckStellen.Stelle> stellen = PdfLeckStellen.alle().stream()
                .filter(s -> s.nr() >= 1 && s.nr() <= 12).toList();
        assertEquals(12, stellen.size(), "alle zwoelf verborgenen und sichtbaren Stellen");
        return stellen.stream().map(s -> DynamicTest.dynamicTest(s.name(), () -> {
            assertEquals(Erwartung.ERSETZT, s.erwartung(), s.name());
            PdfDatei.Ergebnis r = lies(s.datei().get(), s.name());
            assertEquals(1, vorkommen(r.text(), s.marke()), s.name() + ": die Marke steht genau einmal im Text");
            assertTrue(istFund(r.text(), s.marke()), s.name() + ": die Marke ist ein Fund");
        }));
    }

    @Test
    void ak12_nichtUebernommeneStellen_zeigenIhreMarkeNieImText() {
        List<String> verstoesse = new ArrayList<>();
        int geprueft = 0;
        for (PdfLeckStellen.Stelle s : PdfLeckStellen.alle()) {
            if (s.erwartung() != Erwartung.NICHT_UEBERNOMMEN || s.datei() == null || s.quellname() != null) {
                continue;
            }
            byte[] datei = s.datei().get();
            if (datei == null) {
                continue;
            }
            try {
                String text = PdfDatei.lesen(datei).text();
                geprueft++;
                if (text.contains(s.marke())) {
                    verstoesse.add(s.name());
                }
            } catch (DateiAbgelehnt e) {
                // eine Ablehnung traegt nie Text; sie ist hier kein Verstoss (T-5 ordnet sie ein)
                assertEquals(e.grund().name(), e.getMessage());
            }
        }
        assertTrue(geprueft >= 30, "die nicht uebernommenen Stellen wurden gelesen: " + geprueft);
        assertEquals(List.of(), verstoesse);
    }

    // ---------------------------------------------------------------------------------------------- AK-13

    @Test
    void ak13_ligatur_wirdZuFi_undIstGezaehlt() {
        PdfDatei.Ergebnis r = lies(typ0("Dateiserver: " + Character.toString(0xFB01) + "leserver01 laeuft"), "Ligatur");
        assertEquals("Dateiserver: fileserver01 laeuft", r.text());
        assertEquals(1, r.bericht().aufgeloesteZeichen());
        assertEquals(0, r.bericht().entfernteZeichen());
    }

    @Test
    void ak13_geschuetztesLeerzeichen_wirdLeerzeichen() {
        String roh = "Tel." + Character.toString(0xA0) + "Nummer" + Character.toString(0x202F) + "x";
        PdfDatei.Ergebnis r = lies(typ0(roh), "NBSP");
        assertEquals("Tel. Nummer x", r.text());
        assertEquals(2, r.bericht().aufgeloesteZeichen());
    }

    @Test
    void ak13_weicherTrennstrichUndZeichenOhneBreite_werdenEntfernt_auchMitteninEinerMarke_sieIstDannEinFund() {
        String m = marke(530);
        String roh = m.substring(0, 5) + Character.toString(0xAD) + m.substring(5, 12) + Character.toString(0x200B)
                + m.substring(12, 15) + Character.toString(0x2060) + m.substring(15);
        PdfDatei.Ergebnis r = lies(typ0("Mail " + roh + " ok"), "unsichtbare Zeichen");
        assertEquals("Mail " + m + " ok", r.text());
        assertEquals(3, r.bericht().entfernteZeichen());
        assertTrue(istFund(r.text(), m), "nach der Bereinigung ist die Marke ein Fund");
        assertFalse(istFund(roh, m), "ohne Bereinigung waere sie keiner");
    }

    @Test
    void ak13_steuerzeichen_wirdEntfernt_unddasErsatzzeichenFFFDIstEineUnlesbareGlyphe() {
        // Erweitert durch datei-import-pdf T-5: mit der Einordnung (D-19) lehnt die Seite ab, wenn mehr als 10 Prozent
        // der Glyphen unlesbar sind; darum steht hinter den Zeichen des Falls genug lesbarer Text (eine von 30)
        PdfDatei.Ergebnis r = lies(typ0("ab" + Character.toString(7) + "cd" + Character.toString(0xFFFD)
                + "ef und noch genug weiterer Text"), "Steuerzeichen");
        // die entfernte Glyphe hinterlaesst eine Luecke, an der die Bibliothek ein Leerzeichen setzen kann (G-77)
        assertEquals("abcdefundnochgenugweitererText", r.text().replace(" ", ""));
        assertFalse(r.text().contains(Character.toString(7)));
        assertFalse(r.text().contains(Character.toString(0xFFFD)));
        assertEquals(1, r.bericht().entfernteZeichen(), "das Steuerzeichen wird nach D-4 entfernt");
        assertEquals(1, r.bericht().unlesbareZeichen(), "U+FFFD hat keine gueltige Zuordnung (D-19)");
    }

    @Test
    void ak13_umlauteEszettEuroAnfuehrungszeichenBindestricheBleibenUnveraendert_dieZahlenStimmen() {
        String z = "äöü ÄÖÜ ß € „Anführung“ a-b – — x";
        PdfDatei.Ergebnis r = lies(typ0(z), "unveraendert");
        assertEquals(z, r.text());
        assertEquals(0, r.bericht().aufgeloesteZeichen());
        assertEquals(0, r.bericht().entfernteZeichen());
        assertEquals(0, r.bericht().unlesbareZeichen());
        assertEquals(z.length(), r.bericht().zeichen());
    }

    // ---------------------------------------------------------------------------------------------- AK-15, AK-16

    @Test
    void ak15_dreiZeilenMitBindestrichAmEnde_stehenUnveraendertImText_derBerichtNenntDrei() {
        PdfDatei.Ergebnis r = lies(PdfBerichtDateien.silbentrennung(), "Silbentrennung");
        assertEquals(String.join("\n", PdfBerichtDateien.SILBENTRENNUNG), r.text(), "kein Umbruch entfaellt");
        assertEquals(PdfBerichtDateien.ZEILEN_MIT_TRENNSTRICH, r.bericht().zeilenMitTrennstrich());
        assertEquals(3, r.bericht().zeilenMitTrennstrich());
    }

    @Test
    void ak15_derWeicheTrennstrichAmZeilenendeWirdVorDerBereinigungGezaehlt() {
        PdfDatei.Ergebnis r = lies(typ0("Der Dienst laeuft auf dbsrv" + Character.toString(0xAD), "ora01 weiter",
                "ein Satz ohne Strich", "mit Strich - ", "nach Ziffer 12-", "allein -"), "weich");
        assertEquals("Der Dienst laeuft auf dbsrv\nora01 weiter\nein Satz ohne Strich\nmit Strich - \nnach Ziffer 12-\n"
                + "allein -", r.text());
        assertEquals(2, r.bericht().zeilenMitTrennstrich(),
                "der weiche Strich nach Buchstabe, der Bindestrich nach Ziffer; ein Strich nach Leerzeichen nicht");
    }

    // ---------------------------------------------------------------------------------------------- AK-17

    /** Die Zahlen des Lesers fuer eine Datei (nur zur Pruefung der Zaehlung, die die Einordnung in T-5 braucht). */
    private static PdfLeser.Inhalt leser(byte[] datei) throws DateiAbgelehnt {
        PdfVorpruefung.Befund befund = PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L));
        return PdfLeser.lesen(datei, befund, Frist.ab(30_000_000_000L));
    }

    @Test
    void ak17_schriftOhneZuordnung_dieUnlesbarenGlyphenWerdenEntferntUndGezaehlt_beiGenauZehnProzentUndGrenzePlusEins()
            throws DateiAbgelehnt {
        // 90 lesbare und 10 unlesbare Zeichen: genau 10 Prozent; 89 und 11: Grenze plus ein Zeichen
        PdfLeser.Seite genau = leser(BoesePdfs.schriftAnteil(90, 10)).seiten().get(0);
        assertEquals(90, genau.lesbarNichtLeer());
        assertEquals(10, genau.unlesbar());
        assertFalse(genau.unlesbar() * 10 > genau.lesbarNichtLeer() + genau.unlesbar(), "genau 10 Prozent: geladen");
        PdfLeser.Seite plus1 = leser(BoesePdfs.schriftAnteil(89, 11)).seiten().get(0);
        assertEquals(89, plus1.lesbarNichtLeer());
        assertEquals(11, plus1.unlesbar());
        assertTrue(plus1.unlesbar() * 10 > plus1.lesbarNichtLeer() + plus1.unlesbar(), "ueber 10 Prozent (T-5: M-20)");
        PdfDatei.Ergebnis r = lies(BoesePdfs.schriftAnteil(90, 10), "10 Prozent");
        assertEquals(10, r.bericht().unlesbareZeichen());
        // die Zeichen sind entfernt, der Rohcode steht nie im Text: nur die 90 lesbaren Buchstaben (gebaut wie in
        // BoesePdfs.schriftAnteil)
        StringBuilder lesbar = new StringBuilder();
        for (int i = 0; i < 90; i++) {
            if (i > 0 && i % 10 == 0) {
                lesbar.append(' ');
            }
            lesbar.append((char) ('a' + i % 26));
        }
        assertEquals(lesbar.toString(), r.text(), "nur die lesbaren Zeichen stehen im Text");
    }

    @Test
    void ak17_privaterBereichUndEinCodeDerInDerZuordnungFehlt_sindUnlesbar_nieDerRohcode() throws DateiAbgelehnt {
        PdfLeser.Seite privat = leser(BoesePdfs.alle().stream().filter(b -> b.name().equals("schrift-privater-bereich"))
                .findFirst().orElseThrow().datei().get()).seiten().get(0);
        assertEquals(20, privat.unlesbar());
        assertEquals(0, privat.lesbarNichtLeer());
        assertEquals("", privat.text());
        // N-5: Type0-Schrift MIT Zuordnung, der ein Code fehlt: die Bibliothek wuerde den Code selbst nehmen
        PdfBaukasten k = PdfBaukasten.neu();
        PdfBaukasten.Seite s = k.seite().zeile(50, 700, 12, "ein Wort ä", Schrift.TYPE0);
        s.zeileCodes(50, 680, 12, 900, 901, 902, 903, 904);
        PdfLeser.Seite fehlt = leser(k.bytes()).seiten().get(0);
        assertEquals(5, fehlt.unlesbar(), "fuenf Codes ohne Eintrag in der Zuordnung");
        assertEquals("ein Wort ä", fehlt.text());
    }

    // ---------------------------------------------------------------------------------------------- Trenner (N-7)

    @Test
    void n7_derRohtextHatKeinenWagenruecklauf_dieAusGlyphenKommen() throws DateiAbgelehnt {
        for (byte[] datei : List.of(fuenfSeiten(), ReferenzTicketPdf.tabelle(), PdfBerichtDateien.silbentrennung())) {
            for (PdfLeser.Seite s : leser(datei).seiten()) {
                assertEquals(0, s.rohCr(), "kein Systemzeilenende im Rohtext");
            }
        }
        // ein Wagenruecklauf, den eine Glyphe liefert, wird gezaehlt (und im Text zum Zeilenumbruch, D-4 (5))
        PdfLeser.Seite s = leser(typ0("a" + Character.toString(13) + "b")).seiten().get(0);
        assertEquals(1, s.rohCr());
        assertEquals("a\nb", s.text());
    }

    // ---------------------------------------------------------------------------------------------- AK-5, AK-52

    @Test
    void ak5_dasErgebnisHaeltNurTextUndZahlen_keineBytesKeineObjekteDerBibliothek() {
        var teile = PdfDatei.Ergebnis.class.getRecordComponents();
        assertEquals(2, teile.length);
        assertEquals(String.class, teile[0].getType());
        assertEquals(de.skillshield.io.Dateibericht.Pdf.class, teile[1].getType());
        for (var c : de.skillshield.io.Dateibericht.Pdf.class.getRecordComponents()) {
            assertTrue(c.getType() == int.class || c.getType() == boolean.class, "nur Zahlen: " + c.getName());
        }
        for (var c : PdfLeser.Seite.class.getRecordComponents()) {
            assertTrue(c.getType() == int.class || c.getType() == String.class, c.getName());
        }
        // Erweitert durch datei-import-pdf T-5: der Inhalt traegt die Seiten (Liste) und die Zahlen der Datei (D-20)
        for (var c : PdfLeser.Inhalt.class.getRecordComponents()) {
            assertTrue(c.getType() == List.class || c.getType() == int.class || c.getType() == boolean.class,
                    c.getName());
        }
    }

    @Test
    void ak52_dieTextdarstellungenNennenWederTextNochNamenNochPfade() throws DateiAbgelehnt {
        byte[] datei = fuenfSeiten();
        PdfDatei.Ergebnis r = lies(datei, "toString");
        List<String> alle = new ArrayList<>(List.of(r.toString(), r.bericht().toString(), leser(datei).toString()));
        for (PdfLeser.Seite s : leser(datei).seiten()) {
            alle.add(s.toString());
        }
        alle.add(PdfBereinigung.seite("geheim " + Character.toString(0xFB01)).toString());
        for (String t : alle) {
            assertFalse(t.contains("lecktest"), t);
            assertFalse(t.contains("Kennwort"), t);
            assertFalse(t.contains("Seite 1 Marke"), t);
            assertFalse(t.contains("geheim"), t);
            assertFalse(t.contains("@"), t);
        }
    }

    // ---------------------------------------------------------------------------------------------- AK-50

    @Test
    void ak50_dasLesenOeffnetKeinFenster_auchMitSchriftenOhneEinbettung() {
        PdfDatei.Ergebnis a = lies(fuenfSeiten(), "Helvetica");
        PdfDatei.Ergebnis b = lies(typ0("Umlaute äöü", Character.toString(0xFB01) + "x"), "Type0");
        assertTrue(a.text().length() > 0 && b.text().length() > 0);
        assertEquals(0, java.awt.Window.getWindows().length, "kein Fenster");
        assertEquals(0, java.awt.Frame.getFrames().length, "kein Rahmen");
    }

    // ---------------------------------------------------------------------------------------------- Bericht (T-4b)

    @Test
    void derBericht_nenntSeitenZeichenUndDieZahlenDesTextDurchgangs_dieDateiTraegtNichtUebernommenes() {
        PdfDatei.Ergebnis r = lies(PdfBerichtDateien.zaehlung(), "Zaehlung");
        assertEquals(2, r.bericht().seiten());
        assertEquals("Normaler Text auf Seite eins.\n\nNormaler Text auf Seite zwei.", r.text());
        assertEquals(r.text().length(), r.bericht().zeichen());
        assertEquals(0, r.bericht().aufgeloesteZeichen());
        assertEquals(0, r.bericht().entfernteZeichen());
        assertEquals(0, r.bericht().unlesbareZeichen());
        // Erweitert durch datei-import-pdf T-5: die Zaehl-Datei traegt Kommentare, ausgefuellte Felder und Anhaenge
        assertTrue(r.bericht().rueckfrageNoetig(), "Kommentare, ausgefuellte Felder und Anhaenge (D-11)");
        assertFalse(lies(fuenfSeiten(), "fuenf").bericht().rueckfrageNoetig(), "reiner Text: keine Rueckfrage");
    }

    @Test
    void dieZahlDerZeichenImBerichtIstDieLaengeDesTextes_mitSeitentrennern() {
        PdfDatei.Ergebnis r = lies(fuenfSeiten(), "Laenge");
        assertEquals(r.text().length(), r.bericht().zeichen());
        assertEquals(4, vorkommen(r.text(), PdfBereinigung.SEITENTRENNER), "vier Trenner zwischen fuenf Seiten");
    }
}
