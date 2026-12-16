package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.bild.BildPositivKorpus.Marke;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import de.skillshield.io.bild.GuetemessungAuswertung.Ausgang;
import de.skillshield.io.bild.GuetemessungAuswertung.Lage;
import de.skillshield.io.bild.GuetemessungAuswertung.PflichtAusgang;
import de.skillshield.io.bild.GuetemessungAuswertung.Urteil;
import de.skillshield.io.bild.GuetemessungAuswertung.Woerter;
import de.skillshield.io.bild.OcrMessHilfe.Einstellung;
import de.skillshield.io.bild.OcrMessHilfe.Grau;
import de.skillshield.io.bild.OcrMessHilfe.Invertieren;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * [L] Die Rechnung der Guetemessung (datei-import-screenshots T-5) ohne Tesseract: Mit dem Soll-Text als "erkanntem"
 * Text muss jede Rechnung die Idealwerte liefern (alle Marken gefunden, null Fehlalarme, Zeichenfehlerrate 0), und
 * jede Art von Fehler muss die feste Ursache bekommen. Dazu die reinen Teile der Messhilfe (Einstellungskennung,
 * Vergroesserung, Invertieren). Alle Werte sind erfunden und stammen aus {@link BildTestwerte}; keine Meldung traegt
 * einen Fundwert.
 */
class GuetemessungAuswertungTest {

    private static final Function<String, List<Finding>> SCANNER = DateiTestHilfe.standard();

    private static String text(List<String> zeilen) {
        return String.join("\n", zeilen);
    }

    // ------------------------------------------------------------------------------------------------ Abstand

    @Test
    void abstand_zaehltFalscheFehlendeUndUeberzaehligeZeichen() {
        assertEquals(0, GuetemessungAuswertung.abstand("abc", "abc"));
        assertEquals(1, GuetemessungAuswertung.abstand("abc", "abd"));
        assertEquals(1, GuetemessungAuswertung.abstand("abc", "ab"));
        assertEquals(1, GuetemessungAuswertung.abstand("abc", "abcd"));
        assertEquals(3, GuetemessungAuswertung.abstand("", "abc"));
        assertEquals(3, GuetemessungAuswertung.abstand("kitten", "sitting"));
    }

    @Test
    void bestesTeilstueck_findetDenKleinstenAbstandInnerhalbEinesTextes() {
        int[] genau = GuetemessungAuswertung.bestesTeilstueck("Wolke", "Dies ist eine Wolke im Text");
        assertEquals(0, genau[0]);
        assertEquals("Dies ist eine Wolke".length(), genau[1]);
        assertEquals(1, GuetemessungAuswertung.bestesTeilstueck("Wolke", "Dies ist eine Wolka im Text")[0]);
    }

    @Test
    void zeichenfehler_nullBeiGleichemText_leereZeilenUndLeerraumzaehlenNicht() {
        List<String> soll = UmlautBilder.DEUTSCH;
        assertEquals(0, GuetemessungAuswertung.zeichenfehler(soll, text(soll)));
        assertEquals(0, GuetemessungAuswertung.zeichenfehler(soll, "\n" + text(soll).replace(" ", "  ") + "\n\n\f"));
        assertEquals(2, GuetemessungAuswertung.zeichenfehler(soll, text(soll).replaceFirst("Größe", "Grösse")),
                "ein ss statt ß: ein Zeichen falsch, eines zu viel");
        assertEquals(1, GuetemessungAuswertung.zeichenfehler(soll, text(soll).replaceFirst("Größe", "Gröse")));
        assertTrue(GuetemessungAuswertung.sollZeichen(soll) > 400);
    }

    @Test
    void bereinigt_loestLigaturenUndGeschuetzteLeerzeichenAufUndEntferntSeitenvorschub() {
        String roh = "Einﬁ ng Wert Test\f";
        assertEquals("Einfi ng Wert Test", GuetemessungAuswertung.bereinigt(roh));
    }

    @Test
    void ohneText_nurLeerraumSteuerzeichenUndErsatzzeichen() {
        assertTrue(GuetemessungAuswertung.ohneText(""));
        assertTrue(GuetemessungAuswertung.ohneText(" \n\t\f\u0001� "));
        assertFalse(GuetemessungAuswertung.ohneText("  x "));
        assertEquals(0, GuetemessungAuswertung.woerter("  \n "));
        assertEquals(3, GuetemessungAuswertung.woerter(" a b\nc "));
    }

    // ------------------------------------------------------------------------------------------------- TSV

    private static String zeile(int stufe, String konf) {
        // zwoelf Spalten wie in der TSV-Ausgabe: Stufe, fuenf Nummern, vier Masse, Sicherheit, Text
        List<String> spalten = new ArrayList<>();
        spalten.add(String.valueOf(stufe));
        spalten.addAll(java.util.Collections.nCopies(4, "1"));
        spalten.add("2");
        spalten.addAll(java.util.Collections.nCopies(4, "7"));
        spalten.add(konf);
        spalten.add("x");
        return String.join("\t", spalten);
    }

    @Test
    void tsv_grenzeSechzig_unsicherIstUnterSechzig_kommazahlenUndMinusEinsWerdenBeachtet() {
        String tsv = String.join("\n", zeile(1, "-1"), zeile(5, "60"), zeile(5, "59.9"), zeile(5, "59,9"),
                zeile(5, "-1"), zeile(4, "10"), "kaputt", zeile(5, "99.5"));
        Woerter w = GuetemessungAuswertung.woerterAusTsv(tsv);
        assertEquals(4, w.gesamt(), "Stufe 5 mit Sicherheit ab 0");
        assertEquals(2, w.unsicher(), "59.9 und 59,9 sind unsicher, 60 nicht");
    }

    @Test
    void ablehnungM26_anDenGrenzenDerAnforderung() {
        assertFalse(new Woerter(10, 5).ablehnung(), "genau 50 Prozent wird geladen");
        assertTrue(new Woerter(10, 6).ablehnung());
        assertTrue(new Woerter(100, 51).ablehnung());
        assertFalse(new Woerter(9, 9).ablehnung(), "unter 10 Woertern keine Ablehnung nach dem Anteil");
    }

    // ------------------------------------------------------------------------------------------ Positivkorpus

    @Test
    void positivKorpus_mitDemSollTextAlsErkanntemText_istJedeMarkeGefunden() {
        int marken = 0;
        for (PositivBild b : BildPositivKorpus.alle()) {
            String ocr = text(b.zeilen());
            List<Finding> funde = SCANNER.apply(ocr);
            HashSet<Finding> verbraucht = new HashSet<>();
            for (Marke m : b.marken()) {
                Urteil u = GuetemessungAuswertung.urteil(m, b.zeilen(), ocr, funde, verbraucht);
                assertEquals(Ausgang.GEFUNDEN, u.ausgang(), b.name() + " Typ " + m.typ() + " Zeile " + m.zeile());
                marken++;
            }
            assertEquals(0, GuetemessungAuswertung.zeichenfehler(b.zeilen(), ocr));
        }
        assertTrue(marken >= 150);
    }

    private static PositivBild bildMitMarke(String typ) {
        for (PositivBild b : BildPositivKorpus.alle()) {
            for (Marke m : b.marken()) {
                if (m.typ().equals(typ) && b.zeilen().get(m.zeile()).indexOf(m.text()) > 4) {
                    return b;
                }
            }
        }
        throw new IllegalStateException("kein Bild");
    }

    private static Marke ersteMarke(PositivBild b, String typ) {
        for (Marke m : b.marken()) {
            if (m.typ().equals(typ) && b.zeilen().get(m.zeile()).indexOf(m.text()) > 4) {
                return m;
            }
        }
        throw new IllegalStateException("keine Marke");
    }

    private static Urteil urteil(PositivBild b, Marke m, String ocr) {
        return GuetemessungAuswertung.urteil(m, b.zeilen(), ocr, SCANNER.apply(ocr), new HashSet<>());
    }

    @Test
    void urteil_fehlendeZeile_ursacheZeileFehlt() {
        PositivBild b = bildMitMarke("IP");
        Marke m = ersteMarke(b, "IP");
        List<String> ohne = new ArrayList<>(b.zeilen());
        ohne.set(m.zeile(), "");
        Urteil u = urteil(b, m, text(ohne));
        assertEquals(Ausgang.NICHT_GEFUNDEN, u.ausgang());
        assertEquals(GuetemessungAuswertung.U_ZEILE_FEHLT, u.ursache());
    }

    @Test
    void urteil_einFalschGelesenesZeichenImWert_ursacheZeichenFalschGelesen() {
        PositivBild b = bildMitMarke("HOST");
        Marke m = ersteMarke(b, "HOST");
        String falsch = "Q" + m.text().substring(1);
        String ocr = text(b.zeilen()).replace(m.text(), falsch);
        // ohne Funde (kein Fund gleichen Typs in der Zeile): eindeutig "Zeichen falsch gelesen"
        Urteil u = GuetemessungAuswertung.urteil(m, b.zeilen(), ocr, List.of(), new HashSet<>());
        assertEquals(Ausgang.NICHT_GEFUNDEN, u.ausgang());
        assertEquals(GuetemessungAuswertung.U_ZEICHEN, u.ursache());
        // mit dem echten Scanner ist es nie "gefunden"
        assertNotEquals(Ausgang.GEFUNDEN, urteil(b, m, ocr).ausgang());
    }

    private static Finding fund(de.skillshield.core.model.FindingType typ, String ocr, String teil, int laenge) {
        int von = ocr.indexOf(teil);
        return Finding.manual(typ, ocr.substring(von, von + laenge), von, von + laenge);
    }

    @Test
    void urteil_anderer_typ_nach_kontextwort_am_zeilenende_ist_ANDERER_TYP_KV_sonst_teilweise() {
        String ip = BildTestwerte.ip(2);
        Marke m = new Marke("IP", ip, 0);
        List<String> soll = List.of("Dienst auf " + ip + " erreichbar");
        String mitKontext = "Nummer IK:\n" + ip;
        Urteil kv = GuetemessungAuswertung.urteil(m, soll, mitKontext,
                List.of(fund(de.skillshield.core.model.FindingType.IK, mitKontext, ip, ip.length())), new HashSet<>());
        assertEquals(Ausgang.ANDERER_TYP_KV, kv.ausgang());
        assertEquals(GuetemessungAuswertung.U_TYP, kv.ursache());
        String ohneKontext = "Dienst auf " + ip + " erreichbar";
        Urteil teilweise = GuetemessungAuswertung.urteil(m, soll, ohneKontext,
                List.of(fund(de.skillshield.core.model.FindingType.IK, ohneKontext, ip, ip.length())), new HashSet<>());
        assertEquals(Ausgang.TEILWEISE, teilweise.ausgang());
        assertEquals(GuetemessungAuswertung.U_TYP, teilweise.ursache());
    }

    @Test
    void urteil_fund_zu_kurz_ist_teilweise_mit_ursache_laenge() {
        String ip = BildTestwerte.ip(5);
        String ocr = "Dienst auf " + ip + " erreichbar";
        Urteil u = GuetemessungAuswertung.urteil(new Marke("IP", ip, 0), List.of(ocr), ocr,
                List.of(fund(de.skillshield.core.model.FindingType.IP, ocr, ip, ip.length() - 2)), new HashSet<>());
        assertEquals(Ausgang.TEILWEISE, u.ausgang());
        assertEquals(GuetemessungAuswertung.U_LAENGE, u.ursache());
    }

    @Test
    void urteil_wert_falsch_gelesen_aber_fund_gleichen_typs_in_der_zeile_ist_teilweise_abweichend() {
        String ip = BildTestwerte.ip(5);
        String falsch = ip.substring(0, ip.length() - 1) + "Q";
        String soll = "Dienst auf " + ip + " erreichbar";
        String ocr = "Dienst auf " + falsch + " erreichbar";
        Urteil u = GuetemessungAuswertung.urteil(new Marke("IP", ip, 0), List.of(soll), ocr,
                List.of(fund(de.skillshield.core.model.FindingType.IP, ocr, falsch, falsch.length() - 1)),
                new HashSet<>());
        assertEquals(Ausgang.TEILWEISE, u.ausgang());
        assertEquals(GuetemessungAuswertung.U_ABWEICHEND, u.ursache());
    }

    @Test
    void urteil_wert_steht_richtig_aber_umgebung_falsch_oder_zeile_gleich_ohne_fund() {
        String host = BildTestwerte.host(3);
        String soll = "Der Server " + host + " antwortet nicht";
        Marke m = new Marke("HOST", host, 0);
        String umgebung = "Der Zerver " + host + " antwortet nicht";
        Urteil u1 = GuetemessungAuswertung.urteil(m, List.of(soll), umgebung, List.of(), new HashSet<>());
        assertEquals(Ausgang.NICHT_GEFUNDEN, u1.ausgang());
        assertEquals(GuetemessungAuswertung.U_UMGEBUNG, u1.ursache());
        Urteil u2 = GuetemessungAuswertung.urteil(m, List.of(soll), soll, List.of(), new HashSet<>());
        assertEquals(Ausgang.NICHT_GEFUNDEN, u2.ausgang());
        assertEquals(GuetemessungAuswertung.U_ERKENNER, u2.ursache());
    }

    @Test
    void urteil_zwei_gleiche_marken_verbrauchen_je_einen_fund() {
        String ip = BildTestwerte.ip(7);
        String ocr = "Erster Dienst " + ip + " und zweiter Dienst " + ip + " laufen";
        List<String> soll = List.of(ocr);
        Marke m = new Marke("IP", ip, 0);
        int zweite = ocr.lastIndexOf(ip);
        Finding f1 = Finding.manual(de.skillshield.core.model.FindingType.IP, ip, ocr.indexOf(ip),
                ocr.indexOf(ip) + ip.length());
        Finding f2 = Finding.manual(de.skillshield.core.model.FindingType.IP, ip, zweite, zweite + ip.length());
        HashSet<Finding> verbraucht = new HashSet<>();
        assertEquals(Ausgang.GEFUNDEN, GuetemessungAuswertung.urteil(m, soll, ocr, List.of(f1, f2), verbraucht)
                .ausgang());
        assertEquals(Ausgang.GEFUNDEN, GuetemessungAuswertung.urteil(m, soll, ocr, List.of(f1, f2), verbraucht)
                .ausgang());
        assertEquals(2, verbraucht.size());
        // mit nur einem Fund: die zweite Marke bleibt ohne Fund (kein Fund zaehlt doppelt)
        HashSet<Finding> eins = new HashSet<>();
        assertEquals(Ausgang.GEFUNDEN, GuetemessungAuswertung.urteil(m, soll, ocr, List.of(f1), eins).ausgang());
        assertNotEquals(Ausgang.GEFUNDEN, GuetemessungAuswertung.urteil(m, soll, ocr, List.of(f1), eins).ausgang());
    }

    @Test
    void pflicht_gelesenNichtErsetzt_ursachen_kontextGetrennt_erkenner_umgebung() {
        String wert = BildTestwerte.host(4);
        String soll = "Passwort fuer das Konto: " + wert + " Ende";
        assertEquals("Kontextwort getrennt", GuetemessungAuswertung.pflicht(wert, soll,
                "Passwort fuer das Konto:\n" + wert + " Ende", List.of()).ursache());
        assertEquals("Erkenner", GuetemessungAuswertung.pflicht(wert, soll, soll, List.of()).ursache());
        assertEquals("Umgebung falsch gelesen", GuetemessungAuswertung.pflicht(wert, soll,
                "Pazzwort fuer das Konto: " + wert + " Ende", List.of()).ursache());
        assertEquals(PflichtAusgang.GELESEN_NICHT_ERSETZT, GuetemessungAuswertung.pflicht(wert, soll, soll,
                List.of()).ausgang());
    }

    @Test
    void zusaetzlicheFunde_alleZaehlen_aehnlicheGetrennt_kvKontextGetrennt() {
        java.util.Set<String> pflicht = java.util.Set.of("srv-fs-alpha");
        String ocr = "Zeile\nBSNR:\nsrv-fs-alpha2\nund anderer Wert";
        int a = ocr.indexOf("srv-fs-alpha2");
        int b = ocr.indexOf("anderer");
        List<Finding> funde = List.of(
                Finding.manual(de.skillshield.core.model.FindingType.TEXT, "srv-fs-alpha", 0, 12),
                Finding.manual(de.skillshield.core.model.FindingType.TEXT, "srv-fs-alpha2", a, a + 13),
                Finding.manual(de.skillshield.core.model.FindingType.TEXT, "anderer", b, b + 7));
        GuetemessungAuswertung.Zusaetzliche z = GuetemessungAuswertung.zusaetzliche(pflicht, ocr, funde);
        assertEquals(2, z.alle(), "der Pflichtwert selbst zaehlt nicht, jeder andere Fund zaehlt");
        assertEquals(1, z.aehnlich(), "der falsch gelesene Pflichtwert ist aehnlich, der andere nicht");
        assertEquals(1, z.kvKontext(), "nur der Fund in der Zeile nach dem Kontextwort");
        assertTrue(GuetemessungAuswertung.FUND_AEHNLICH_AB > 0.5 && GuetemessungAuswertung.FUND_AEHNLICH_AB < 1);
    }

    @Test
    void einstellung_bereiche_werdenGeprueft_festerText() {
        for (String kennung : List.of("psm5-f2-invengine-dawgaus-oem1-dpi150", "psm4-f0-invengine-dawgaus-oem1-dpi150",
                "psm4-f4-invengine-dawgaus-oem1-dpi150", "psm4-f2-invengine-dawgaus-oem2-dpi150",
                "psm4-f2-invengine-dawgaus-oem1-dpi9", "psm4-f2-invengine-dawgaus-oem1-dpi9000",
                "psm4-f2-invxyz-dawgaus-oem1-dpi150", "kaputt", "psm4-f2-invengine-dawgaus-oem1-dpix")) {
            IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> Einstellung.aus(kennung), kennung);
            assertEquals("Kennung der Einstellung ungueltig oder ausserhalb des erlaubten Bereichs", e.getMessage());
        }
        assertEquals(4, Einstellung.aus("psm4-f2-invengine-dawgaus-oem1-dpi0").seitenmodus());
    }

    @Test
    void urteil_wertAmZeilenanfangOhneKontext_ursacheKontextwortGetrennt() {
        // Das Zeilenende vor dem Wert trennt Kontext und Wert; ob der Scanner den Wert dann noch findet, haengt vom
        // Typ ab. Wo er ihn nicht findet, ist die Ursache "Kontextwort getrennt", nie eine andere.
        int getrennt = 0;
        int nochGefunden = 0;
        for (PositivBild b : BildPositivKorpus.alle()) {
            for (Marke m : b.marken()) {
                String zeile = b.zeilen().get(m.zeile());
                int i = zeile.indexOf(m.text());
                if (i < 4 || zeile.substring(0, i).isBlank() || text(b.zeilen()).indexOf(m.text())
                        != text(b.zeilen()).lastIndexOf(m.text())) {
                    continue;
                }
                List<String> l = new ArrayList<>(b.zeilen());
                l.set(m.zeile(), zeile.substring(0, i).stripTrailing() + "\n" + zeile.substring(i));
                Urteil u = urteil(b, m, text(l));
                if (u.ausgang() == Ausgang.NICHT_GEFUNDEN) {
                    assertEquals(GuetemessungAuswertung.U_KONTEXT_GETRENNT, u.ursache(), m.typ());
                    getrennt++;
                } else {
                    nochGefunden++;
                }
            }
        }
        assertTrue(getrennt >= 10, "Es gibt Marken, die ohne Kontext nicht mehr gefunden werden: " + getrennt);
        assertTrue(nochGefunden >= 10, "Es gibt Marken, die auch ohne Kontext gefunden werden: " + nochGefunden);
    }

    // --------------------------------------------------------------------------------------------- Die Lage

    @Test
    void lage_kontextwortAmZeilenende_mitFundInDerFolgezeile() {
        String nummer = BildTestwerte.telefon(3);
        String text = "Ein Satz ohne Wert.\nDie Nummer IK:\n" + nummer + "\nEnde.";
        Lage l = GuetemessungAuswertung.lage(text, SCANNER.apply(text));
        assertEquals(1, l.kontextwoerter());
        assertEquals(1, l.amZeilenende());
        assertEquals(1, l.folgezeileMitFund(), "die Folgezeile ergibt einen Fund");
        assertEquals(1, l.folgezeileNichtLeerMitFund());
        assertTrue(GuetemessungAuswertung.kontextVorZeile(text, text.indexOf(nummer)));
        assertFalse(GuetemessungAuswertung.kontextVorZeile(text, 2));
    }

    @Test
    void lage_ohneKontextwortAmEnde_istNull_leereZeileDazwischenZaehltNurBeiDerNichtLeerenFolgezeile() {
        String text = "Die Nummer IK: steht hier\nund weiter.";
        Lage l = GuetemessungAuswertung.lage(text, SCANNER.apply(text));
        assertEquals(1, l.kontextwoerter());
        assertEquals(0, l.amZeilenende());
        String nummer = BildTestwerte.telefon(4);
        String leer = "Die Nummer LANR:\n\n" + nummer + "\n";
        int von = leer.indexOf(nummer);
        List<Finding> funde = List.of(Finding.manual(de.skillshield.core.model.FindingType.TEXT, nummer, von,
                von + nummer.length()));
        Lage m = GuetemessungAuswertung.lage(leer, funde);
        assertEquals(1, m.amZeilenende());
        assertEquals(0, m.folgezeileMitFund(), "die direkte Folgezeile ist leer");
        assertEquals(1, m.folgezeileNichtLeerMitFund(), "die naechste nicht leere Zeile hat den Fund");
        assertEquals(Lage.NULL, Lage.NULL.plus(Lage.NULL));
    }

    // ----------------------------------------------------------------------------------------------- Tabelle

    @Test
    void tabellenzeile_streng_nurBeschriftungDannWertInEinerZeile() {
        assertTrue(GuetemessungAuswertung.tabellenzeileStreng("Status:", "In Arbeit",
                "Ticket: #1\nStatus:   In Arbeit"));
        assertFalse(GuetemessungAuswertung.tabellenzeileStreng("Status:", "In Arbeit", "Status:\nIn Arbeit"));
        assertFalse(GuetemessungAuswertung.tabellenzeileStreng("Status:", "In Arbeit", "In Arbeit Status:"));
        assertTrue(GuetemessungAuswertung.tabellenzeileTolerant("Status:", "In Arbeit", "Status: In Arbet"));
        assertFalse(GuetemessungAuswertung.tabellenzeileTolerant("Status:", "In Arbeit", "Status:\nIn Arbeit"));
    }

    @Test
    void tabellenbild_mitDemSollTextAlsErkanntemText_istJedeZeileGefunden() {
        String ocr = text(TabellenBild.zeilen());
        for (String[] p : TabellenBild.paare()) {
            assertTrue(GuetemessungAuswertung.tabellenzeileStreng(p[0], p[1], ocr));
        }
    }

    // --------------------------------------------------------------------------------------------- Fehlalarm

    @Test
    void fehlalarmUrsache_kvKontextUeberZeilenumbruchOderFehlerDerTexterkennung() {
        String nummer = BildTestwerte.telefon(5);
        String text = "Zeile eins\nBSNR:\n" + nummer;
        List<Finding> funde = SCANNER.apply(text);
        assertFalse(funde.isEmpty());
        assertEquals("KV-Kontext ueber Zeilenumbruch", GuetemessungAuswertung.ursacheFehlalarm(text, funde.get(0)));
        String ohne = "Zeile eins\nTel. " + nummer;
        List<Finding> f2 = SCANNER.apply(ohne);
        assertFalse(f2.isEmpty());
        assertEquals("Fehler der Texterkennung", GuetemessungAuswertung.ursacheFehlalarm(ohne, f2.get(0)));
    }

    @Test
    void mussStehenBleiben_vorkommenOhneFund_zaehltNurStellenOhneBeruehrungDurchEinenFund() {
        String text = "Ticket #48213 und Ticket #48213 Ende";
        assertEquals(2, GuetemessungAuswertung.vorkommen(text, "Ticket #48213"));
        assertEquals(2, GuetemessungAuswertung.vorkommenOhneFund(text, "Ticket #48213", List.of()));
        Finding f = Finding.manual(de.skillshield.core.model.FindingType.TEXT, "48213", 8, 13);
        assertEquals(1, GuetemessungAuswertung.vorkommenOhneFund(text, "Ticket #48213", List.of(f)));
    }

    // ---------------------------------------------------------------------------------------------- Ticket

    @Test
    void referenzTicket_mitDemTicketAlsErkanntemText_istJederPflichtwertErsetzt() {
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        List<Finding> funde = SCANNER.apply(ticket);
        assertTrue(funde.size() > 5);
        for (Finding f : funde) {
            assertEquals(PflichtAusgang.ERSETZT, GuetemessungAuswertung.pflicht(f.originalValue(), ticket, ticket,
                    funde).ausgang());
        }
    }

    @Test
    void referenzTicket_luecken_nichtGelesen_falschGelesen_gelesenAberNichtErsetzt() {
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        String passwort = DateiTestHilfe.ticketPasswort();
        // nicht gelesen: der Wert fehlt im Text ganz
        String ohne = ticket.replace(passwort, "");
        assertEquals(PflichtAusgang.NICHT_GELESEN, GuetemessungAuswertung.pflicht(passwort, ticket, ohne,
                SCANNER.apply(ohne)).ausgang());
        // falsch gelesen: ein Zeichen anders, und kein Fund deckt die Stelle (kein Kontext mehr)
        String falsch = ticket.replace(passwort, passwort.substring(0, 3) + "Q" + passwort.substring(4))
                .replace("Passwort", "Wort");
        PflichtAusgang a = GuetemessungAuswertung.pflicht(passwort, ticket, falsch, SCANNER.apply(falsch)).ausgang();
        assertTrue(a == PflichtAusgang.FALSCH_GELESEN || a == PflichtAusgang.ERSETZT_FALSCH_GELESEN, a.name());
        // gelesen, aber ohne Fund: der Wert allein in einem Text
        String allein = "Notiz " + passwort + " Ende";
        assertEquals(PflichtAusgang.GELESEN_NICHT_ERSETZT, GuetemessungAuswertung.pflicht(passwort, ticket, allein,
                List.of()).ausgang());
    }

    // ------------------------------------------------------------------------------------- Einstellung, Grau

    @Test
    void einstellung_kennungUndRueckweg() {
        Einstellung e = new Einstellung(6, 2, Invertieren.HELLIGKEIT, false, 1, 96);
        assertEquals("psm6-f2-invhelligkeit-dawgaus-oem1-dpi96", e.kennung());
        assertEquals(e, Einstellung.aus(e.kennung()));
        assertEquals(Einstellung.BASIS, Einstellung.aus(Einstellung.BASIS.kennung()));
    }

    private static Grau verlauf(int b, int h) {
        byte[] p = new byte[b * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < b; x++) {
                p[y * b + x] = (byte) ((x * 20 + y * 7) % 256);
            }
        }
        return new Grau(p, b, h);
    }

    @Test
    void vergroessern_faktorUndMasse_einfarbigBleibtEinfarbig_wiederholbar() {
        byte[] eins = new byte[12 * 5];
        java.util.Arrays.fill(eins, (byte) 200);
        Grau g = new Grau(eins, 12, 5);
        for (int f : new int[] {1, 2, 3}) {
            Grau v = OcrMessHilfe.vergroessert(g, f);
            assertEquals(12 * f, v.breite());
            assertEquals(5 * f, v.hoehe());
            for (byte x : v.pixel()) {
                assertEquals((byte) 200, x);
            }
        }
        Grau a = OcrMessHilfe.vergroessert(verlauf(9, 7), 3);
        Grau b = OcrMessHilfe.vergroessert(verlauf(9, 7), 3);
        assertTrue(java.util.Arrays.equals(a.pixel(), b.pixel()));
        assertSame(g, OcrMessHilfe.vergroessert(g, 1));
    }

    private static void assertSame(Object erwartet, Object ist) {
        org.junit.jupiter.api.Assertions.assertSame(erwartet, ist);
    }

    @Test
    void wirksamerFaktor_hoechstensMaxPixelNachDerVergroesserung_mindestensEins_D22() {
        Grau fhd = new Grau(new byte[0], 1920, 1080);
        assertEquals(3, OcrMessHilfe.wirksamerFaktor(fhd, 3), "2,07 MP mal 9 sind 18,7 MP");
        assertEquals(2, OcrMessHilfe.wirksamerFaktor(new Grau(new byte[0], 2000, 2000), 3), "36 MP zu viel, 16 MP ok");
        assertEquals(1, OcrMessHilfe.wirksamerFaktor(new Grau(new byte[0], 3600, 3600), 2), "52 MP zu viel");
        assertEquals(1, OcrMessHilfe.wirksamerFaktor(new Grau(new byte[0], 5000, 5000), 2), "genau 25 MP bleibt 1");
        assertEquals(2, OcrMessHilfe.wirksamerFaktor(new Grau(new byte[0], 2500, 2500), 2), "genau 25 MP nach Faktor");
        assertEquals(1, OcrMessHilfe.wirksamerFaktor(new Grau(new byte[0], 2501, 2500), 2), "ein Pixel zu viel");
        assertEquals(1, OcrMessHilfe.wirksamerFaktor(new Grau(new byte[0], 9000, 9000), 1), "1 bleibt 1");
    }

    @Test
    void vergroessern_bleibtInnerhalbDerNachbarwerte() {
        Grau v = OcrMessHilfe.vergroessert(verlauf(8, 6), 2);
        int min = 255;
        int max = 0;
        for (byte x : verlauf(8, 6).pixel()) {
            min = Math.min(min, x & 0xFF);
            max = Math.max(max, x & 0xFF);
        }
        for (byte x : v.pixel()) {
            assertTrue((x & 0xFF) >= min && (x & 0xFF) <= max, "Interpolation bleibt im Wertebereich");
        }
    }

    @Test
    void invertieren_zweimalIstDasOriginal_dunkelNachMittlererHelligkeit() {
        Grau g = verlauf(10, 4);
        assertTrue(java.util.Arrays.equals(g.pixel(), OcrMessHilfe.invertiert(OcrMessHilfe.invertiert(g)).pixel()));
        byte[] schwarz = new byte[20];
        byte[] weiss = new byte[20];
        java.util.Arrays.fill(weiss, (byte) 255);
        assertTrue(OcrMessHilfe.dunkel(new Grau(schwarz, 5, 4)));
        assertFalse(OcrMessHilfe.dunkel(new Grau(weiss, 5, 4)));
        assertEquals(0, OcrMessHilfe.mittelwert(new Grau(schwarz, 5, 4)), 0.0);
    }
}
