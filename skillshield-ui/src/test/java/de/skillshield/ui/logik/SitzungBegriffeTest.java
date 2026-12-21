package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.NAME;
import static de.skillshield.ui.logik.BegriffeTestAufbau.SATZ;
import static de.skillshield.ui.logik.BegriffeTestAufbau.ablageMit;
import static de.skillshield.ui.logik.BegriffeTestAufbau.eigeneFunde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.entsperrt;
import static de.skillshield.ui.logik.BegriffeTestAufbau.funde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.gleicheFunde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.manuelleFundeAn;
import static de.skillshield.ui.logik.BegriffeTestAufbau.sitzung;
import static de.skillshield.ui.logik.BegriffeTestAufbau.stelle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.TresorTestAufbau.Aussenwelt;
import de.skillshield.ui.logik.Attrappen.TestDialoge;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import de.skillshield.vault.TresorZustand;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Die Sitzung mit eigenen Begriffen (eigene-begriffe T-4, Plan 1.1, 1.6, 1.7; AK-2 bis AK-6, AK-11 bis AK-14, AK-16,
 * AK-18 bis AK-21, AK-24, AK-30, AK-36, AK-38, AK-52 und die Grenzen G-5, G-8, G-9, G-12): Scan mit und ohne
 * Begriffe (objektgleiche Scanfunktion ohne Erkenner), Hinweis nach dem Scan, Bedienzustand und Sperrgruende, Merken
 * mit Markierung vor dem Schreiben, Abbrechen, Ablehnungen, Speicherfehler, zweites Programm und die Folgezustaende
 * nach "veraendert". Alles in der In-Speicher-Ablage; alle Begriffe sind erfunden, Vergleiche von Funden und Texten mit
 * Begriffen laufen ueber {@code assertTrue(...equals..., "Fall")}.
 */
class SitzungBegriffeTest {

    private static final String HINWEIS = " " + Texte.SCAN_OHNE_BEGRIFFE;
    private static final String NEUES = "ProjektMerkur";
    private static final String NEUER_SATZ = "Das Vorhaben " + NEUES + " startet im Sommer, " + NEUES + " bleibt offen";

    private final BegriffeDialoge dialoge = new BegriffeDialoge();

    private static byte[] datei(SpeicherAblage ablage) {
        return ablage.inhaltKopie().orElseThrow();
    }

    private static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    private static void scannen(Sitzung s, String text) {
        Attrappen.scannen(s, text);
    }

    private static Object feld(Object objekt, String name) {
        try {
            Field f = objekt.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(objekt);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Feld " + name + " nicht erreichbar");
        }
    }

    private static byte[] eintrag(SpeicherAblage ablage) {
        Tresor tresor = entsperrt(ablage);
        try {
            return tresor.eintragLesen(NAME).inhalt().orElse(null);
        } finally {
            tresor.sperren();
        }
    }

    private static void passwortAendernDurchZweitesProgramm(SpeicherAblage ablage) {
        assertEquals(TresorErgebnis.OK, entsperrt(ablage).passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
    }

    // ------------------------------------------------------------------ AK-2, AK-4: Zustaende der Statuszeile

    @Test
    void ak2_ak4_begriffeanzeige_jeZustandMitFestemText() {
        Map<String, Sitzung> faelle = new LinkedHashMap<>();
        faelle.put("Eigene Begriffe werden nicht angewendet: Tresor nicht eingerichtet",
                sitzung(TresorTestAufbau.keinTresor(), dialoge));
        faelle.put("Eigene Begriffe werden nicht angewendet: Tresor gesperrt",
                sitzung(TresorTestAufbau.gesperrt(), dialoge));
        faelle.put("Eigene Begriffe werden nicht angewendet: ohne Tresor fortgefahren",
                sitzung(TresorTestAufbau.ohneTresorFortgefahren(), dialoge));
        faelle.put("Eigene Begriffe werden nicht angewendet: Tresordatei nicht lesbar",
                sitzung(TresorTestAufbau.nichtLesbar(), dialoge));
        faelle.put("Eigene Begriffe werden nicht angewendet: Begriffe nicht lesbar",
                sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.utf8("# " + EigeneBegriffeTestdaten.MARKE))),
                        dialoge));
        faelle.put("Eigene Begriffe: 2", sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge));
        faelle.put("Eigene Begriffe: 0", sitzung(entsperrt(ablageMit(null)), dialoge));
        for (Map.Entry<String, Sitzung> e : faelle.entrySet()) {
            assertEquals(e.getKey(), e.getValue().begriffeanzeige());
        }
    }

    @Test
    void ak2_keinEintrag_wirdNichtAngelegt_nichtsGeschrieben() {
        SpeicherAblage ablage = ablageMit(null);
        int schreibungen = ablage.schreibungen();
        byte[] vorher = datei(ablage);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, SATZ);
        s.tresorGeaendert();
        s.begriffeVerwalten();
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(gleich(vorher, datei(ablage)), "Tresordatei byte-gleich");
        assertTrue(eintrag(ablage) == null, "der Eintrag wurde nicht angelegt");
    }

    // ------------------------------------------------------------------ AK-3, AK-4, G-8: ohne entsperrten Tresor

    private List<Sitzung> sitzungenOhneBegriffe() {
        List<Sitzung> liste = new ArrayList<>();
        liste.add(sitzung(TresorTestAufbau.keinTresor(), dialoge));
        liste.add(sitzung(Tresor.ohneDatei(), dialoge));
        liste.add(sitzung(TresorTestAufbau.gesperrt(), dialoge));
        liste.add(sitzung(TresorTestAufbau.nichtLesbar(), dialoge));
        liste.add(sitzung(TresorTestAufbau.ohneTresorFortgefahren(), dialoge));
        liste.add(sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.utf8("# " + EigeneBegriffeTestdaten.MARKE))),
                dialoge));
        // gesperrt, obwohl die Begriffe vorher gemerkt waren
        liste.add(sitzung(TresorTestAufbau.oeffnen(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge));
        return liste;
    }

    @Test
    void bekannteGrenze_g8_ak3_ak4_ohneAnwendbareBegriffe_scanFrei_gleicheFundeWieVorDemFeature_hinweisInDerMeldung() {
        Sitzung alt = Sitzung.standard(new TestZwischenablage(), dialoge);
        scannen(alt, SATZ);
        List<Finding> soll = funde(alt);
        int fall = 0;
        for (Sitzung s : sitzungenOhneBegriffe()) {
            fall++;
            String id = "Fall " + fall;
            scannen(s, SATZ);
            assertEquals(ScanZustand.GUELTIG, s.scanZustand(), id);
            assertEquals(0, eigeneFunde(s), id + ": kein eigener Fund");
            assertTrue(gleicheFunde(soll, funde(s)), id + ": Fundliste gleich der von heute");
            if (s.begriffsbedienung().zustand() == Begriffszustand.TRESOR_NICHT_EINGERICHTET) {
                // A-1: ohne Tresordatei gibt es keinen gemerkten Begriff, der ungeschuetzt bliebe: kein Anhang
                assertFalse(s.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE), id + ": kein Anhang");
            } else {
                assertTrue(s.statusleiste().meldung().endsWith(HINWEIS), id + ": Hinweis nach dem Scan");
            }
            assertTrue(s.begriffeanzeige().startsWith("Eigene Begriffe werden nicht angewendet: "), id);
        }
    }

    @Test
    void ak4_mitAngewendetenBegriffen_keinHinweis_auchNichtBeiNullBegriffen() {
        for (byte[] inhalt : new byte[][] {EigeneBegriffeTestdaten.e1(), null, EigeneBegriffeTestdaten.nurKopf()}) {
            Sitzung s = sitzung(entsperrt(ablageMit(inhalt)), dialoge);
            scannen(s, SATZ);
            assertFalse(s.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE));
            assertFalse(s.begriffeanzeige().contains("nicht angewendet"));
        }
    }

    @Test
    void aeltereFabriken_bleibenWieVorDemFeature_keinHinweis_beideFunktionenGesperrt() {
        Sitzung standard = Sitzung.standard(new TestZwischenablage(), dialoge);
        Sitzung profil = Sitzung.mitProfil(ProfilZustand.keinProfil(), new TestZwischenablage(), dialoge);
        Sitzung testkonstruktor = new Sitzung(TextScanner.standard()::scan,
                new TestZwischenablage(), dialoge);
        for (Sitzung s : List.of(standard, profil, testkonstruktor)) {
            scannen(s, SATZ);
            assertFalse(s.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE), "kein Hinweis");
            assertEquals("Eigene Begriffe werden nicht angewendet: Tresor nicht eingerichtet", s.begriffeanzeige());
            Bedienzustand b = s.bedienzustand();
            assertFalse(b.istAktiv(Funktion.BEGRIFF_MERKEN));
            assertFalse(b.istAktiv(Funktion.BEGRIFFE_VERWALTEN));
            assertEquals(Texte.BEGRIFFE_SPERRE_KEIN_TRESOR, b.sperrgrund().get(Funktion.BEGRIFF_MERKEN));
            assertEquals(Texte.BEGRIFFE_SPERRE_KEIN_TRESOR, b.sperrgrund().get(Funktion.BEGRIFFE_VERWALTEN));
        }
    }

    // ------------------------------------------------------------------ Scanfunktion objektgleich ohne Begriffe

    @Test
    void scanfunktion_ohneAnwendbarenErkenner_istDasObjektDerSitzung_mitErkenner_nicht() {
        List<Sitzung> ohne = sitzungenOhneBegriffe();
        ohne.add(sitzung(entsperrt(ablageMit(null)), dialoge));
        ohne.add(sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.nurKopf())), dialoge));
        ohne.add(Sitzung.mitProfil(ProfilZustand.keinProfil(), new TestZwischenablage(), dialoge));
        int fall = 0;
        for (Sitzung s : ohne) {
            fall++;
            ScanAuftrag auftrag = s.scanAnfordern(SATZ).orElseThrow();
            assertSame(feld(s, "scanner"), feld(auftrag, "scanner"), "Fall " + fall + ": objektgleich");
        }
        Sitzung mit = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge);
        ScanAuftrag auftrag = mit.scanAnfordern(SATZ).orElseThrow();
        assertNotSame(feld(mit, "scanner"), feld(auftrag, "scanner"), "mit Begriffen eine eigene Stufe");
    }

    @Test
    void scanfunktion_ohneBegriffe_ProfilAundB_bleibtDieDesProfils() {
        for (ProfilZustand profil : List.of(ProfilTestdaten.profilA(), ProfilTestdaten.profilB())) {
            Sitzung s = sitzung(profil, TresorTestAufbau.gesperrt(), dialoge);
            ScanAuftrag auftrag = s.scanAnfordern(SATZ).orElseThrow();
            assertSame(feld(s, "scanner"), feld(auftrag, "scanner"));
        }
    }

    @Test
    void derScanLiestUndSchreibtDenTresorNie_auchMitBegriffen() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        int lesungen = ablage.lesungen();
        int schreibungen = ablage.schreibungen();
        scannen(s, SATZ);
        scannen(s, NEUER_SATZ);
        s.zuruecksetzenAnfordern();
        scannen(s, SATZ);
        assertEquals(lesungen, ablage.lesungen(), "kein Lesen beim Scan");
        assertEquals(schreibungen, ablage.schreibungen(), "kein Schreiben beim Scan");
    }

    // ------------------------------------------------------------------ AK-23, AK-24: Wirkung ab dem naechsten Scan

    @Test
    void ak23_mitE1_zweiEigeneFunde_pseudonymisiertMitArtImPlatzhalter() {
        Sitzung s = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge);
        scannen(s, SATZ);
        assertEquals(2, eigeneFunde(s));
        String ki = s.textFuerKi();
        // der Zaehler der Platzhalter laeuft ueber alle Typen (P-9): zuerst PROGRAMM_1, dann HOST_2
        assertTrue(ki.contains("[[PROGRAMM_1]]") && ki.contains("[[HOST_2]]"), "Platzhalter mit Typname");
        assertFalse(ki.contains("ArvisPro") || ki.contains("SRV-APP07"), "Begriffe ersetzt");
        assertTrue(ki.equals("Seit dem Update auf Version 4.2 von [[PROGRAMM_1]] kann der Dienst auf [[HOST_2]] "
                + "nicht starten"), "Satzbau und Version bleiben byte-gleich");
    }

    @Test
    void ak36_beideZustaendeUnabhaengig_fehlerhaftesProfilSperrtDenScan_tresorZustandBleibt() {
        Sitzung s = sitzung(ProfilTestdaten.fehlerhaft(1), entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())),
                dialoge);
        assertTrue(s.scanAnfordern(SATZ).isEmpty(), "Scan nach Profil D-10 gesperrt");
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        // die Vorgabe der Dialoge ist "Abbrechen"; "Ohne Profil fortfahren" kommt hier von einer Attrappe
        Dialoge fortfahren = new Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return true;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return false;
            }

            @Override
            public boolean ohneProfilFortfahren(String fehlerliste) {
                return true;
            }

            @Override
            public void fehler(String text) {
            }
        };
        Sitzung t = sitzung(ProfilTestdaten.fehlerhaft(1), entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())),
                fortfahren);
        t.ohneProfilFortfahren();
        scannen(t, SATZ);
        assertEquals(2, eigeneFunde(t), "ohne Profil fortgefahren: eigene Begriffe wirken trotzdem");
        assertEquals("Eigene Begriffe: 2", t.begriffeanzeige());
    }

    @Test
    void ak36_profilUndBegriffeZusammen_gleichesWortGiltDasProfil_einFund() {
        Sitzung s = sitzung(ProfilTestdaten.profilA(), entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge);
        scannen(s, SATZ);
        List<Finding> liste = funde(s);
        long arvis = liste.stream().filter(f -> f.type().name().equals("PROGRAMM")).count();
        assertEquals(1, arvis, "genau ein Fund fuer ArvisPro");
        Finding programm = liste.stream().filter(f -> f.type().name().equals("PROGRAMM")).findFirst().orElseThrow();
        assertEquals("profil-wort", programm.source(), "Vorrang des Admin-Profils");
        assertEquals(1, eigeneFunde(s), "SRV-APP07 bleibt ein eigener Fund");
        assertTrue(s.textFuerKi().contains("[[PROGRAMM_1]]"));
    }

    @Test
    void ak38_manuelleMarkierungBleibt_dieselbeStelleNachDemMerkenKeinDoppelterSchutz() {
        Sitzung s = sitzung(entsperrt(ablageMit(null)), dialoge);
        scannen(s, NEUER_SATZ);
        int[] stelle = stelle(NEUER_SATZ, NEUES);
        dialoge.artIndex = BegriffeTestAufbau.PROGRAMM;
        s.begriffMerken(stelle[0], stelle[1]);
        int zeilen = s.zeilen().size();
        s.markierungHinzufuegen(stelle[0], stelle[1]);
        assertEquals(zeilen, s.zeilen().size(), "kein doppelter Schutz");
        assertTrue(s.statusleiste().meldung().contains("bereits geschützt")
                || s.statusleiste().meldung().contains("hinzugefügt"));
    }

    // ------------------------------------------------------------------ AK-6, AK-13: Bedienzustand und Sperrgruende

    @Test
    void ak6_gesperrteFunktionen_mitSperrgrund_keinDialog_nichtsGeschrieben() {
        Map<Sitzung, String> faelle = new LinkedHashMap<>();
        faelle.put(sitzung(TresorTestAufbau.gesperrt(), dialoge), Texte.BEGRIFFE_SPERRE_GESPERRT);
        faelle.put(sitzung(TresorTestAufbau.ohneTresorFortgefahren(), dialoge), Texte.BEGRIFFE_SPERRE_OHNE_TRESOR);
        faelle.put(sitzung(TresorTestAufbau.nichtLesbar(), dialoge), Texte.BEGRIFFE_SPERRE_TRESORDATEI);
        faelle.put(sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.utf8("# x"))), dialoge),
                Texte.BEGRIFFE_SPERRE_NICHT_LESBAR);
        for (Map.Entry<Sitzung, String> e : faelle.entrySet()) {
            Sitzung s = e.getKey();
            scannen(s, SATZ);
            Bedienzustand b = s.bedienzustand();
            assertFalse(b.istAktiv(Funktion.BEGRIFF_MERKEN));
            assertFalse(b.istAktiv(Funktion.BEGRIFFE_VERWALTEN));
            assertEquals(e.getValue(), b.sperrgrund().get(Funktion.BEGRIFF_MERKEN));
            assertEquals(e.getValue(), b.sperrgrund().get(Funktion.BEGRIFFE_VERWALTEN));
            int[] stelle = stelle(SATZ, "ArvisPro");
            s.begriffMerken(stelle[0], stelle[1]);
            s.begriffeVerwalten();
        }
        assertEquals(0, dialoge.merkenAufrufe);
        assertEquals(0, dialoge.verwaltenAufrufe);
        assertTrue(dialoge.fehler.isEmpty());
    }

    @Test
    void ak6_sperrgruende_nennenDenTresorKnopfUndDenWeg_ohneBegriffUndArt() {
        List<String> texte = List.of(Texte.BEGRIFFE_SPERRE_KEIN_TRESOR, Texte.BEGRIFFE_SPERRE_GESPERRT,
                Texte.BEGRIFFE_SPERRE_OHNE_TRESOR, Texte.BEGRIFFE_SPERRE_TRESORDATEI, Texte.BEGRIFFE_SPERRE_HANDLUNG);
        for (String text : texte.subList(0, 4)) {
            assertTrue(text.contains("Alt+O"), "der Weg per Tastatur steht im Text");
            assertTrue(text.contains("Tresor"), text);
        }
        assertTrue(Texte.BEGRIFFE_SPERRE_KEIN_TRESOR.contains("einrichten"));
        assertTrue(Texte.BEGRIFFE_SPERRE_GESPERRT.contains("entsperren"));
    }

    @Test
    void ak13_merkenNurNachGueltigemScan_verwaltenAuchOhne_nichtWaehrendDesScans() {
        Sitzung s = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge);
        Bedienzustand vorScan = s.bedienzustand();
        assertFalse(vorScan.istAktiv(Funktion.BEGRIFF_MERKEN));
        assertEquals(Texte.ERST_SCANNEN, vorScan.sperrgrund().get(Funktion.BEGRIFF_MERKEN));
        assertTrue(vorScan.istAktiv(Funktion.BEGRIFFE_VERWALTEN));

        ScanAuftrag auftrag = s.scanAnfordern(SATZ).orElseThrow();
        Bedienzustand waehrend = s.bedienzustand();
        assertFalse(waehrend.istAktiv(Funktion.BEGRIFF_MERKEN));
        assertFalse(waehrend.istAktiv(Funktion.BEGRIFFE_VERWALTEN));
        assertEquals(Texte.SCAN_LAEUFT, waehrend.sperrgrund().get(Funktion.BEGRIFFE_VERWALTEN));
        s.scanAbgeschlossen(auftrag, auftrag.ausfuehren());
        assertTrue(s.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN));
        assertTrue(s.bedienzustand().istAktiv(Funktion.BEGRIFFE_VERWALTEN));

        s.eingabeGeaendert();
        assertFalse(s.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN));
        assertEquals(Texte.NEUER_SCAN_NOETIG, s.bedienzustand().sperrgrund().get(Funktion.BEGRIFF_MERKEN));
    }

    @Test
    void ak13_leereOderNurLeerraumMarkierung_keinDialog_nichtsImTresor() {
        SpeicherAblage ablage = ablageMit(null);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, SATZ);
        int schreibungen = ablage.schreibungen();
        List<Finding> vorher = funde(s);
        s.begriffMerken(4, 4);
        assertEquals(Texte.MARKIERUNG_FEHLT, s.statusleiste().meldung());
        int[] leerraum = stelle(SATZ, " ");
        s.begriffMerken(leerraum[0], leerraum[1]);
        assertEquals(Texte.MARKIERUNG_FEHLT, s.statusleiste().meldung());
        assertEquals(0, dialoge.merkenAufrufe);
        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(gleicheFunde(vorher, funde(s)));
    }

    @Test
    void begriffMerken_markierungAusserhalbDesTextes_IndexOutOfBounds_nurMitZahlen() {
        Sitzung s = sitzung(entsperrt(ablageMit(null)), dialoge);
        scannen(s, SATZ);
        IndexOutOfBoundsException e = assertThrows(IndexOutOfBoundsException.class,
                () -> s.begriffMerken(5, 9999));
        assertFalse(e.getMessage().contains("Seit"), "kein Text in der Meldung");
        assertEquals(0, dialoge.merkenAufrufe);
    }

    // ------------------------------------------------------------------ AK-14: Abbrechen

    @Test
    void ak14_abbrechen_nichtsGeschieht_keineMeldung_keineMarkierung_tresorByteGleich() {
        SpeicherAblage ablage = ablageMit(null);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        List<Finding> vorher = funde(s);
        Statusleiste status = s.statusleiste();
        byte[] dateiVorher = datei(ablage);
        int schreibungen = ablage.schreibungen();
        dialoge.artIndex = -1;
        int[] stelle = stelle(NEUER_SATZ, NEUES);

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(1, dialoge.merkenAufrufe);
        assertEquals(5, dialoge.letzteArten.size(), "ohne Profil genau fuenf Arten");
        assertTrue(dialoge.letzterBegriff.equals(NEUES), "der Dialog bekommt das Wort");
        assertEquals(status, s.statusleiste(), "keine Meldung");
        assertTrue(gleicheFunde(vorher, funde(s)), "keine Markierung");
        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(gleich(dateiVorher, datei(ablage)), "Tresor byte-gleich");
        assertTrue(dialoge.fehler.isEmpty());
    }

    // ------------------------------------------------------------------ AK-16, AK-24, G-9: Merken

    @Test
    void bekannteGrenze_g9_ak16_ak24_merken_schuetztDieStelleSofort_derBegriffGiltAbDemNaechstenScan() {
        SpeicherAblage ablage = ablageMit(null);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        List<Finding> vorher = funde(s);
        assertEquals(0, eigeneFunde(s));
        dialoge.artIndex = 3;
        int[] stelle = stelle(NEUER_SATZ, NEUES);

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals("Eigene Begriffe: 1", s.begriffeanzeige());
        // die Fundliste des aktuellen Scans: alle alten Funde unveraendert, dazu nur die manuellen TEXT-Funde
        List<Finding> nachher = funde(s);
        assertEquals(vorher.size() + 2, nachher.size(), "beide Vorkommen als manuelle Funde geschuetzt");
        long manuell = nachher.stream().filter(f -> f.type().equals(FindingType.TEXT)).count();
        assertEquals(2, manuell, "Typ TEXT, alle zeichengleichen Vorkommen");
        assertEquals(0, eigeneFunde(s), "im aktuellen Scan kein eigener Fund (G-9)");
        assertTrue(s.statusleiste().meldung().endsWith(Texte.BEGRIFF_GEMERKT), "Hinweis gilt ab dem naechsten Scan");
        byte[] soll = EigeneBegriffe.leer().mitBegriff(NEUES, "PROJEKT", "Projekt").inhalt();
        assertTrue(gleich(soll, eintrag(ablage)), "Tresor-Eintrag in der Form von Inhalt E1");

        scannen(s, NEUER_SATZ);
        assertEquals(2, eigeneFunde(s), "ab dem naechsten Scan zwei eigene Funde");
        assertTrue(s.textFuerKi().contains("[[PROJEKT_1]]"), "Platzhalter traegt den Typnamen");
    }

    @Test
    void ak16_merkenDerAusgewaehltenArt_hostUndKonto() {
        for (int art : new int[] {BegriffeTestAufbau.SERVER, BegriffeTestAufbau.KONTO}) {
            SpeicherAblage ablage = ablageMit(null);
            Sitzung s = sitzung(entsperrt(ablage), dialoge);
            scannen(s, NEUER_SATZ);
            dialoge.artIndex = art;
            int[] stelle = stelle(NEUER_SATZ, NEUES);
            s.begriffMerken(stelle[0], stelle[1]);
            String typ = art == BegriffeTestAufbau.SERVER ? "HOST" : "KONTO";
            String anzeige = art == BegriffeTestAufbau.SERVER ? "Server" : "Konto";
            assertTrue(gleich(EigeneBegriffe.leer().mitBegriff(NEUES, typ, anzeige).inhalt(), eintrag(ablage)),
                    "Art " + typ);
        }
    }

    @Test
    void ak16_markierungMitLeerraumDavorDahinter_gespeichertWirdDasWort() {
        SpeicherAblage ablage = ablageMit(null);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        int[] stelle = stelle(NEUER_SATZ, " " + NEUES + " ");
        s.begriffMerken(stelle[0], stelle[1]);
        assertTrue(dialoge.letzterBegriff.equals(NEUES), "ohne Leerraum");
        assertEquals("Eigene Begriffe: 1", s.begriffeanzeige());
    }

    @Test
    void ak30_abgewaehlterEigenerFund_textBleibt_begriffBleibtImTresor() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, SATZ);
        byte[] vorher = datei(ablage);
        int zeile = 0;
        for (int i = 0; i < s.zeilen().size(); i++) {
            if (s.zeilen().get(i).fund().type().name().equals("PROGRAMM")) {
                zeile = i;
            }
        }
        s.anwaehlen(zeile, false);
        assertTrue(s.textFuerKi().contains("ArvisPro"), "abgewaehlt: der Text bleibt an dieser Stelle");
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        assertTrue(gleich(vorher, datei(ablage)), "der Begriff bleibt im Tresor");
    }

    // ------------------------------------------------------------------ AK-18, AK-19, AK-20: Ablehnungen

    private void abgelehnt(String text, String teil, EigeneBegriffe.Ablehnung erwartet, String fall) {
        SpeicherAblage ablage = ablageMit(null);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, text);
        List<Finding> vorher = funde(s);
        byte[] dateiVorher = datei(ablage);
        int dialoge0 = dialoge.merkenAufrufe;
        int[] stelle = stelle(text, teil);

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(dialoge0, dialoge.merkenAufrufe, fall + ": kein Dialog");
        assertTrue(gleicheFunde(vorher, funde(s)), fall + ": keine Markierung");
        assertTrue(gleich(dateiVorher, datei(ablage)), fall + ": nichts gespeichert");
        assertEquals(Texte.begriffAblehnung(erwartet), s.statusleiste().meldung(), fall);
        assertFalse(s.statusleiste().meldung().contains(teil.strip()), fall + ": der Begriff steht nie in der Meldung");
    }

    @Test
    void ak18_abgelehnteMarkierungen_keineMarkierung_nichtsGespeichert_hinweisOhneBegriff() {
        abgelehnt("Das Kuerzel Ab steht hier", "Ab", EigeneBegriffe.Ablehnung.ZU_KURZ, "ZU_KURZ");
        abgelehnt("Das Wort " + "Q".repeat(129) + " steht hier", "Q".repeat(129), EigeneBegriffe.Ablehnung.ZU_LANG,
                "ZU_LANG");
        abgelehnt("Das Vorhaben Arvis Pro startet", "Arvis Pro", EigeneBegriffe.Ablehnung.MEHRERE_WOERTER, "mehrere");
        abgelehnt("Das Vorhaben Version 4 startet", "Version 4", EigeneBegriffe.Ablehnung.MEHRERE_WOERTER, "Version 4");
        abgelehnt("Datei ArvisPro.exe laeuft", "ArvisPro.exe", EigeneBegriffe.Ablehnung.UNZULAESSIGES_ZEICHEN, "Punkt");
        abgelehnt("Pfad ArvisPro/logs offen", "ArvisPro/logs", EigeneBegriffe.Ablehnung.UNZULAESSIGES_ZEICHEN,
                "Strich");
        abgelehnt("Das Vorhaben 48213 startet", "48213", EigeneBegriffe.Ablehnung.KEIN_BUCHSTABE, "Ziffern");
        abgelehnt("Das Jahr 2026 startet", "2026", EigeneBegriffe.Ablehnung.KEIN_BUCHSTABE, "Jahr");
        abgelehnt("Das Vorhaben --- startet", "---", EigeneBegriffe.Ablehnung.KEIN_BUCHSTABE, "Striche");
        abgelehnt("Das Vorhaben -ArvisPro startet", "-ArvisPro", EigeneBegriffe.Ablehnung.BINDESTRICH_AM_RAND, "Rand");
        abgelehnt("Das Vorhaben ArvisPro startet", "Arvis", EigeneBegriffe.Ablehnung.WORTTEIL, "Arvis in ArvisPro");
        abgelehnt("Der Server ArvisPro-Server startet", "ArvisPro", EigeneBegriffe.Ablehnung.WORTTEIL,
                "vor Bindestrich");
        abgelehnt("Das Vorhaben MyPro startet", "Pro", EigeneBegriffe.Ablehnung.WORTTEIL, "Pro in MyPro");
    }

    @Test
    void ak19_bereitsGemerkt_gefaltetUndJedeArt_keinDialog_tresorByteGleich() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        String text = "Der Dienst arvispro und SRV-APP07 laufen";
        scannen(s, text);
        byte[] vorher = datei(ablage);
        List<Finding> funde = funde(s);
        for (String wort : List.of("arvispro", "SRV-APP07")) {
            int[] stelle = stelle(text, wort);
            s.begriffMerken(stelle[0], stelle[1]);
            assertEquals(Texte.begriffAblehnung(EigeneBegriffe.Ablehnung.BEREITS_GEMERKT),
                    s.statusleiste().meldung());
        }
        assertEquals(0, dialoge.merkenAufrufe);
        assertTrue(gleich(vorher, datei(ablage)));
        assertTrue(gleicheFunde(funde, funde(s)), "keine Markierung");
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
    }

    @Test
    void ak20_grenze500_dieHunderterErsteWirdAbgelehnt_tresorByteGleich() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.inhalt500OhneTicketwoerter());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, SATZ);
        assertEquals("Eigene Begriffe: 500", s.begriffeanzeige());
        byte[] vorher = datei(ablage);
        int[] stelle = stelle(SATZ, "ArvisPro");

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(Texte.begriffAblehnung(EigeneBegriffe.Ablehnung.GRENZE_ERREICHT), s.statusleiste().meldung());
        assertEquals(0, dialoge.merkenAufrufe);
        assertTrue(gleich(vorher, datei(ablage)));
    }

    // ------------------------------------------------------------------ AK-21: Speicherfehler

    @Test
    void ak21_kannNichtGespeichertWerden_markierungBleibt_meldungDesTresors_bedienbar() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        byte[] vorher = datei(ablage);
        List<Finding> funde0 = funde(s);
        ablage.schreibfehlerSetzen(true);
        int[] stelle = stelle(NEUER_SATZ, NEUES);

        s.begriffMerken(stelle[0], stelle[1]);

        String erwartet = Texte.TRESOR_NICHT_GESPEICHERT + Texte.NICHTS_GEMERKT;
        assertEquals(erwartet, s.statusleiste().meldung());
        assertEquals(List.of(erwartet), dialoge.fehler, "Fehlerdialog mit dem Tresortext");
        assertTrue(gleich(vorher, datei(ablage)), "Tresor byte-gleich");
        assertEquals(funde0.size() + 2, s.zeilen().size(), "die Markierung bleibt (Schutz geht vor)");
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        assertTrue(s.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN), "bleibt bedienbar");
        scannen(s, NEUER_SATZ);
        assertEquals(ScanZustand.GUELTIG, s.scanZustand(), "der Scan laeuft weiter");
        ablage.schreibfehlerSetzen(false);
    }

    @Test
    void ak21_nichtGespeichert_derNeueBegriffGiltImNaechstenScanNicht() {
        SpeicherAblage ablage = ablageMit(null);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        ablage.schreibfehlerSetzen(true);
        int[] stelle = stelle(NEUER_SATZ, NEUES);
        s.begriffMerken(stelle[0], stelle[1]);
        scannen(s, NEUER_SATZ);
        assertEquals(0, eigeneFunde(s), "nicht gespeichert: der Begriff gilt nicht");
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
    }

    @Test
    void ak21_grenzeDesTresors_nichtGespeichert_markierungBleibt() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.nurKopf());
        Tresor tresor = entsperrt(ablage);
        Sitzung s = sitzung(tresor, dialoge);
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben("fuell",
                new byte[Tresor.MAX_INHALT - EigeneBegriffeTestdaten.nurKopf().length]));
        scannen(s, NEUER_SATZ);
        int[] stelle = stelle(NEUER_SATZ, NEUES);
        int vorher = s.zeilen().size();

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(Texte.TRESOR_NICHT_GESPEICHERT + Texte.NICHTS_GEMERKT, s.statusleiste().meldung());
        assertEquals(1, dialoge.fehler.size());
        assertEquals(vorher + 2, s.zeilen().size(), "die Markierung bleibt");
    }

    @Test
    void eintragKannBegriffNichtAufnehmen_festeMeldungOhneInhalt_markierungBleibt_nichtsGeschrieben() {
        // Nachtrag zu T-3, Punkt 2: der Eintrag wuerde 256 KiB ueberschreiten (kein Fehler des Tresors)
        String cjk = Character.toString(0x4E01);
        EigeneBegriffe stand = EigeneBegriffe.leer();
        String langerTyp = "T" + "A".repeat(20) + "1000";
        boolean voll = false;
        for (int i = 0; i < 500 && !voll; i++) {
            String wort = Character.toString(0x4E00 + i) + cjk.repeat(127);
            try {
                stand = stand.mitBegriff(wort, "T" + "A".repeat(20) + (1000 + i), cjk.repeat(40));
            } catch (IllegalArgumentException e) {
                voll = true;
            }
        }
        assertTrue(voll, "Vorbedingung: die Grenze wird erreicht");
        for (int j = 0; j < 5 && stand.anzahl() < 499; j++) {
            try {
                stand = stand.mitBegriff(Character.toString(0x5000 + j) + cjk.repeat(127), langerTyp, cjk.repeat(40));
            } catch (IllegalArgumentException e) {
                break;
            }
        }
        SpeicherAblage ablage = ablageMit(stand.inhalt());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        int anzahl = s.begriffsbedienung().anzahl();
        String wort = Character.toString(0x5100) + cjk.repeat(127);
        String text = "Das Vorhaben " + wort + " startet";
        scannen(s, text);
        int zeilen = s.zeilen().size();
        byte[] vorher = datei(ablage);
        int schreibungen = ablage.schreibungen();
        int[] stelle = stelle(text, wort);

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(1, dialoge.merkenAufrufe, "die Wahl der Art kam vor der Ablehnung des Eintrags");
        assertEquals(Texte.BEGRIFF_NICHT_AUFGENOMMEN, s.statusleiste().meldung());
        assertTrue(dialoge.fehler.isEmpty(), "kein Tresorfehler, kein Fehlerdialog");
        assertEquals(zeilen + 1, s.zeilen().size(), "die Markierung bleibt (Schutz geht vor)");
        assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben");
        assertTrue(gleich(vorher, datei(ablage)), "Tresor byte-gleich");
        assertEquals(anzahl, s.begriffsbedienung().anzahl(), "Stand unveraendert");
        assertFalse(s.statusleiste().meldung().contains(wort));
    }

    @Test
    void waehrendEinerTresorHandlung_sindDieFunktionenGesperrt_undNichtsWirdGelesen() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, SATZ);
        int lesungen = ablage.lesungen();
        s.tresorbedienung().handlungBeginnt();

        Bedienzustand b = s.bedienzustand();
        assertFalse(b.istAktiv(Funktion.BEGRIFF_MERKEN));
        assertFalse(b.istAktiv(Funktion.BEGRIFFE_VERWALTEN));
        assertEquals(Texte.BEGRIFFE_SPERRE_HANDLUNG, b.sperrgrund().get(Funktion.BEGRIFF_MERKEN));
        s.tresorGeaendert();
        s.begriffeVerwalten();
        assertEquals(lesungen, ablage.lesungen(), "waehrend einer Handlung liest die Sitzung den Tresor nicht");
        assertEquals(0, dialoge.verwaltenAufrufe);

        s.tresorbedienung().handlungEndet();
        assertTrue(s.bedienzustand().istAktiv(Funktion.BEGRIFFE_VERWALTEN));
    }

    @Test
    void derLeereProfilErkenner_stehtImProduktAnGenauEinerStelle() throws IOException {
        Path wurzel = Path.of("src", "main", "java");
        int treffer = 0;
        try (var dateien = Files.walk(wurzel)) {
            for (Path datei : dateien.filter(p -> p.toString().endsWith(".java")).toList()) {
                String quelltext = Files.readString(datei, StandardCharsets.UTF_8);
                int von = 0;
                while ((von = quelltext.indexOf("-> List.of()", von)) >= 0) {
                    treffer++;
                    von++;
                }
            }
        }
        assertEquals(1, treffer, "genau ein Erkenner-Lambda, das nie etwas findet");
    }

    // ------------------------------------------------------------------ AK-12, G-5: zweites Programm

    @Test
    void bekannteGrenze_g5_ak12_aenderungEinesZweitenProgramms_wirktErstNachNeuLesen() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        String text = SATZ + " und ZweitWortQ5";
        scannen(s, text);
        assertEquals(2, eigeneFunde(s));
        Tresor zweites = entsperrt(ablage);
        byte[] drei = EigeneBegriffe.lesen(EigeneBegriffeTestdaten.e1()).orElseThrow()
                .mitBegriff("ZweitWortQ5", "KONTO", "Konto").inhalt();
        assertEquals(TresorErgebnis.OK, zweites.eintragSchreiben(NAME, drei));

        // Statuszeile und Fundlisten bleiben, bis neu gelesen wird
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        scannen(s, text);
        assertEquals(2, eigeneFunde(s), "der alte Stand gilt bis zum Neu-Lesen");

        s.begriffeVerwalten();
        assertEquals("Eigene Begriffe: 3", s.begriffeanzeige());
        assertEquals(1, dialoge.verwaltenAufrufe);
        scannen(s, text);
        assertEquals(3, eigeneFunde(s), "der gelesene Stand gilt fuer den naechsten Scan");
    }

    @Test
    void ak12_vorDemMerkenWirdNeuGelesen_dieAenderungDesZweitenProgrammsGehtNichtVerloren() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        dialoge.beiMerken = () -> {
            Tresor zweites = entsperrt(ablage);
            byte[] drei = EigeneBegriffe.lesen(EigeneBegriffeTestdaten.e1()).orElseThrow()
                    .mitBegriff("ZweitWortQ5", "KONTO", "Konto").inhalt();
            assertEquals(TresorErgebnis.OK, zweites.eintragSchreiben(NAME, drei));
        };
        int[] stelle = stelle(NEUER_SATZ, NEUES);

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals("Eigene Begriffe: 4", s.begriffeanzeige());
        EigeneBegriffe imTresor = EigeneBegriffe.lesen(eintrag(ablage)).orElseThrow();
        assertEquals(4, imTresor.anzahl());
        assertTrue(imTresor.pruefeNeu("ZweitWortQ5").isPresent(), "das Wort des zweiten Programms ist noch da");
    }

    @Test
    void ak19_zweitesProgrammMerktDasWortWaehrendDesDialogs_stelleBleibtMarkiert_ablehnungGemeldet_nichtsGeschrieben() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        List<Finding> vorher = funde(s);
        byte[][] nachZweitem = new byte[1][];
        int[] schreibungenNachZweitem = new int[1];
        dialoge.beiMerken = () -> {
            byte[] drei = EigeneBegriffe.lesen(EigeneBegriffeTestdaten.e1()).orElseThrow()
                    .mitBegriff(NEUES, "PROJEKT", "Projekt").inhalt();
            assertEquals(TresorErgebnis.OK, entsperrt(ablage).eintragSchreiben(NAME, drei));
            nachZweitem[0] = datei(ablage);
            schreibungenNachZweitem[0] = ablage.schreibungen();
        };
        int[] stelle = stelle(NEUER_SATZ, NEUES);

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(Texte.begriffAblehnung(EigeneBegriffe.Ablehnung.BEREITS_GEMERKT), s.statusleiste().meldung());
        assertEquals(vorher.size() + 2, funde(s).size(), "die Stelle bleibt markiert (beide Vorkommen)");
        assertEquals(1, manuelleFundeAn(s, stelle), "genau ein manueller Fund an der Stelle");
        assertEquals(schreibungenNachZweitem[0], ablage.schreibungen(), "diese Sitzung schrieb nichts");
        assertTrue(gleich(nachZweitem[0], datei(ablage)), "Tresordatei byte-gleich nach dem zweiten Programm");
    }

    @Test
    void ak12_zweitesProgrammHatDasPasswortGeaendert_nichtsGeschrieben_gesperrt_tresortextUnveraendert() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        List<Finding> vorher = funde(s);
        byte[][] dateiNachDemZweitenProgramm = new byte[1][];
        dialoge.beiMerken = () -> {
            passwortAendernDurchZweitesProgramm(ablage);
            dateiNachDemZweitenProgramm[0] = datei(ablage);
        };
        int[] stelle = stelle(NEUER_SATZ, NEUES);

        s.begriffMerken(stelle[0], stelle[1]);

        String erwartet = Texte.TRESOR_VERAENDERT + Texte.NICHTS_GEMERKT;
        assertEquals(erwartet, s.statusleiste().meldung());
        assertEquals(List.of(erwartet), dialoge.fehler);
        assertTrue(gleich(dateiNachDemZweitenProgramm[0], datei(ablage)), "nichts geschrieben");
        assertEquals(TresorZustand.GESPERRT, s.tresorbedienung().tresor().zustand());
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
        assertEquals(vorher.size() + 2, funde(s).size(), "die Markierung bleibt (beide Vorkommen, Schutz geht vor)");
        assertEquals(1, manuelleFundeAn(s, stelle), "genau ein manueller Fund");
        assertFalse(s.begriffsbedienung().haeltBegriffe(), "Begriffe und Erkenner verworfen");
    }

    // ------------------------------------------------------------------ Folgezustaende nach "veraendert"

    private void nachVeraendertPruefen(Sitzung s, String anzeige, String id) {
        assertEquals(anzeige, s.begriffeanzeige(), id);
        assertFalse(s.begriffsbedienung().haeltBegriffe(), id + ": Begriffe und Erkenner verworfen");
        scannen(s, SATZ);
        assertEquals(0, eigeneFunde(s), id + ": kein eigener Fund nach dem Verwerfen");
        if (s.begriffsbedienung().zustand() == Begriffszustand.TRESOR_NICHT_EINGERICHTET) {
            // A-1: ohne Tresordatei kein Anhang; in allen Zustaenden mit Datei bleibt er
            assertFalse(s.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE), id + ": kein Anhang");
        } else {
            assertTrue(s.statusleiste().meldung().endsWith(HINWEIS), id + ": Scan mit Hinweis");
        }
    }

    @Test
    void nachVeraendert_folgezustandGesperrt_verworfen_scanFreiMitHinweis() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        passwortAendernDurchZweitesProgramm(ablage);
        int[] stelle = stelle(NEUER_SATZ, NEUES);
        s.begriffMerken(stelle[0], stelle[1]);
        nachVeraendertPruefen(s, "Eigene Begriffe werden nicht angewendet: Tresor gesperrt", "GESPERRT");
    }

    @Test
    void nachVeraendert_folgezustandKeinTresor_verworfen_scanFreiMitHinweis() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Aussenwelt welt = new Aussenwelt(ablage);
        Tresor tresor = welt.tresor();
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        Sitzung s = sitzung(tresor, dialoge);
        scannen(s, NEUER_SATZ);
        welt.loeschen();
        int[] stelle = stelle(NEUER_SATZ, NEUES);
        s.begriffMerken(stelle[0], stelle[1]);
        assertEquals(TresorZustand.KEIN_TRESOR, tresor.zustand());
        assertEquals(Texte.TRESOR_NICHT_MEHR_VORHANDEN + Texte.NICHTS_GEMERKT, s.statusleiste().meldung());
        nachVeraendertPruefen(s, "Eigene Begriffe werden nicht angewendet: Tresor nicht eingerichtet", "KEIN_TRESOR");
    }

    @Test
    void nachVeraendert_folgezustandTresordateiNichtLesbar_verworfen_scanFreiMitHinweis() throws IOException {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        ablage.ersetzen(new byte[] {1, 2, 3});
        int[] stelle = stelle(NEUER_SATZ, NEUES);
        s.begriffMerken(stelle[0], stelle[1]);
        assertEquals(Texte.TRESOR_NICHT_LESBAR + Texte.NICHTS_GEMERKT, s.statusleiste().meldung());
        assertEquals(1, manuelleFundeAn(s, stelle), "genau ein manueller Fund an der Stelle");
        nachVeraendertPruefen(s, "Eigene Begriffe werden nicht angewendet: Tresordatei nicht lesbar", "NICHT_LESBAR");
    }

    // ------------------------------------------------------------------ AK-11, G-8: nachtraeglich entsperren

    @Test
    void ak11_nachtraeglichEntsperren_zahlErscheint_fundlisteBleibt_erstDerNaechsteScanWendetAn() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = TresorTestAufbau.oeffnen(ablage);
        Sitzung s = sitzung(tresor, dialoge);
        scannen(s, SATZ);
        List<Finding> vorher = funde(s);
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
        assertFalse(s.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN));

        assertTrue(s.tresorbedienung().entsperren(TresorTestAufbau.passwortA()).erfolg());
        s.tresorGeaendert();

        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        assertTrue(gleicheFunde(vorher, funde(s)), "die Fundliste des aktuellen Scans bleibt");
        assertTrue(s.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN));
        assertTrue(s.bedienzustand().istAktiv(Funktion.BEGRIFFE_VERWALTEN));
        scannen(s, SATZ);
        assertEquals(2, eigeneFunde(s));
        assertFalse(s.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE));
    }

    @Test
    void ak11_nachEinrichten_nullBegriffe() {
        SpeicherAblage ablage = new SpeicherAblage();
        Tresor tresor = TresorTestAufbau.oeffnen(ablage);
        Sitzung s = sitzung(tresor, dialoge);
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor nicht eingerichtet", s.begriffeanzeige());
        assertTrue(s.tresorbedienung().einrichten(TresorTestAufbau.passwortA(), TresorTestAufbau.passwortA())
                .erfolg());
        s.tresorGeaendert();
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
        assertTrue(eintrag(ablage) == null, "nichts angelegt");
    }

    @Test
    void nachZuruecksetzenDesTresors_keineAltenBegriffeMehr() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = entsperrt(ablage);
        Sitzung s = sitzung(tresor, dialoge);
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        assertTrue(s.tresorbedienung().zuruecksetzen(TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB())
                .erfolg());
        s.tresorGeaendert();
        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
        scannen(s, SATZ);
        assertEquals(0, eigeneFunde(s));
    }

    @Test
    void tresorStartUndHandlungAnfordern_lesenDieBegriffeNeu() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = TresorTestAufbau.oeffnen(ablage);
        Dialoge entsperrenDialog = new Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return true;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return false;
            }

            @Override
            public void tresorStart(Tresorbedienung bedienung) {
                assertTrue(bedienung.entsperren(TresorTestAufbau.passwortA()).erfolg());
            }

            @Override
            public void fehler(String text) {
            }
        };
        Sitzung s = sitzung(tresor, entsperrenDialog);
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
        s.tresorStart();
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
    }

    @Test
    void tresorHandlungAnfordern_liestDieBegriffeNeu() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = TresorTestAufbau.oeffnen(ablage);
        Dialoge entsperrenDialog = new Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return true;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return false;
            }

            @Override
            public void tresorDialog(Tresorbedienung bedienung, TresorHandlung handlung) {
                assertEquals(TresorHandlung.ENTSPERREN, handlung);
                assertTrue(bedienung.entsperren(TresorTestAufbau.passwortA()).erfolg());
            }

            @Override
            public void fehler(String text) {
            }
        };
        Sitzung s = sitzung(tresor, entsperrenDialog);
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
        int lesungen = ablage.lesungen();

        s.tresorHandlungAnfordern(TresorHandlung.ENTSPERREN);

        assertTrue(ablage.lesungen() > lesungen, "der Eintrag wurde neu gelesen");
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        scannen(s, SATZ);
        assertEquals(2, eigeneFunde(s));
    }

    // ------------------------------------------------------------------ Handlung beginnt vor dem Schreiben

    @Test
    void beginntEineTresorHandlungVorDemSchreiben_wirdNichtGemerkt_keinSchreiben() {
        SpeicherAblage ablage = ablageMit(null);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        scannen(s, NEUER_SATZ);
        int[] stelle = stelle(NEUER_SATZ, NEUES);
        int zeilen = s.zeilen().size();
        dialoge.beiMerken = () -> s.tresorbedienung().handlungBeginnt();
        int schreibungen = ablage.schreibungen();

        s.begriffMerken(stelle[0], stelle[1]);

        assertEquals(Texte.BEGRIFFE_SPERRE_HANDLUNG + Texte.NICHTS_GEMERKT, s.statusleiste().meldung());
        assertEquals(schreibungen, ablage.schreibungen(), "nicht geschrieben");
        assertEquals(zeilen + 2, s.zeilen().size(), "die Markierung bleibt (beide Vorkommen, Schutz geht vor)");
        assertEquals(1, manuelleFundeAn(s, stelle), "genau ein manueller Fund");
        assertEquals(0, s.begriffsbedienung().anzahl());
        s.tresorbedienung().handlungEndet();
    }

    @Test
    void beginntEineTresorHandlungVorDemEntfernen_wirdNichtEntfernt_keinSchreiben() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        byte[] vorher = datei(ablage);
        int schreibungen = ablage.schreibungen();
        dialoge.entfernenBestaetigt = true;
        dialoge.beiVerwalten = liste -> {
            s.tresorbedienung().handlungBeginnt();
            assertEquals(Texte.BEGRIFFE_SPERRE_HANDLUNG + Texte.NICHTS_ENTFERNT, liste.entfernen(0));
            s.tresorbedienung().handlungEndet();
        };

        s.begriffeVerwalten();

        assertEquals(Texte.BEGRIFFE_SPERRE_HANDLUNG + Texte.NICHTS_ENTFERNT, s.statusleiste().meldung());
        assertEquals(schreibungen, ablage.schreibungen(), "nicht geschrieben");
        assertTrue(gleich(vorher, datei(ablage)));
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
    }

    // ------------------------------------------------------------------ G-12: Verweise verworfen

    @Test
    void bekannteGrenze_g12_beimBeendenUndNachSperrenSindDieBegriffeVerworfen_stringsNichtPruefbar() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Tresor tresor = entsperrt(ablage);
        Sitzung s = sitzung(tresor, dialoge);
        assertTrue(s.begriffsbedienung().haeltBegriffe());
        scannen(s, SATZ);

        assertTrue(s.beendenAnfordern());

        assertFalse(s.begriffsbedienung().haeltBegriffe(), "Begriffe und Erkenner verworfen");
        assertEquals(TresorZustand.GESPERRT, tresor.zustand());
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
        assertEquals(0, s.begriffsbedienung().anzahl());
    }

    @Test
    void bekannteGrenze_g12_auchOhneEreignis_zeigtJederZugriffNurVerworfenes() {
        Tresor tresor = entsperrt(ablageMit(EigeneBegriffeTestdaten.e1()));
        Sitzung s = sitzung(tresor, dialoge);
        tresor.sperren();
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
        assertFalse(s.begriffsbedienung().haeltBegriffe());
    }

    // ------------------------------------------------------------------ AK-52: Beschriftungen

    @Test
    void ak52_typBeschriftung_festeArtenEigeneProfilUndEingebaute() {
        Sitzung s = sitzung(entsperrt(ablageMit(null)), dialoge);
        assertEquals("Programm", s.typBeschriftung(fund("PROGRAMM")));
        assertEquals("Server", s.typBeschriftung(fund("HOST")), "eingebaut");
        assertEquals("Konto", s.typBeschriftung(fund("KONTO")));
        assertEquals("Projekt", s.typBeschriftung(fund("PROJEKT")));
        assertEquals("Sonstiger Begriff", s.typBeschriftung(fund("BEGRIFF")));
        assertEquals("ROLLE", s.typBeschriftung(fund("ROLLE")), "unbekannter Typ: der Typname");
        assertEquals("Pfad", s.typBeschriftung(fund("PFAD")));
    }

    @Test
    void ak52_eigeneBegriffeUeberschreibenFesteArten_profilGehtVor() {
        byte[] eigene = EigeneBegriffe.leer().mitBegriff("EinWortQ1", "ROLLE", "Eigene Rolle")
                .mitBegriff("AnderesWortQ2", "KONTO", "Dienstkonto").inhalt();
        Sitzung ohneProfil = sitzung(entsperrt(ablageMit(eigene)), dialoge);
        assertEquals("Eigene Rolle", ohneProfil.typBeschriftung(fund("ROLLE")));
        assertEquals("Dienstkonto", ohneProfil.typBeschriftung(fund("KONTO")), "eigene vor fester Art");

        String profilText = "profil-version = 1\nprofil-name = Beispiel-KV\n[ROLLE]\nanzeige = Funktionsrolle\n"
                + "stufe = sicher\nwort = Hausmeister\n[KONTO]\nanzeige = Betriebskonto\nstufe = sicher\n"
                + "wort = svcbetrieb\n";
        ProfilZustand profil = ProfilTestdaten.lesen(EigeneBegriffeTestdaten.utf8(profilText));
        assertEquals(ProfilZustand.Art.GELADEN, profil.art());
        Sitzung mitProfil = sitzung(profil, entsperrt(ablageMit(eigene)), dialoge);
        assertEquals("Funktionsrolle", mitProfil.typBeschriftung(fund("ROLLE")), "Admin-Profil vor eigenen Begriffen");
        assertEquals("Betriebskonto", mitProfil.typBeschriftung(fund("KONTO")));
    }

    @Test
    void ak52_ohneAnwendbareBegriffe_verschwindenDieEigenenAnzeigenamen_festeBleiben() {
        byte[] eigene = EigeneBegriffe.leer().mitBegriff("EinWortQ1", "ROLLE", "Eigene Rolle").inhalt();
        Tresor tresor = entsperrt(ablageMit(eigene));
        Sitzung s = sitzung(tresor, dialoge);
        assertEquals("Eigene Rolle", s.typBeschriftung(fund("ROLLE")));
        tresor.sperren();
        assertEquals("ROLLE", s.typBeschriftung(fund("ROLLE")));
        assertEquals("Programm", s.typBeschriftung(fund("PROGRAMM")));
    }

    @Test
    void aeltereFabriken_typBeschriftung_wieVorDemFeature() {
        Sitzung s = Sitzung.standard(new TestZwischenablage(), new TestDialoge());
        assertEquals("PROGRAMM", s.typBeschriftung(fund("PROGRAMM")), "ohne Anbindung kein fester Anzeigename");
        assertEquals("Server", s.typBeschriftung(fund("HOST")));
    }

    private static Finding fund(String typ) {
        return new Finding(new FindingType(typ), "xyz", 0, 3, 0.95, "test");
    }

    // ------------------------------------------------------------------ toString

    @Test
    void toStringUndMeldungen_nennenKeinenBegriff() {
        byte[] mitMarke = EigeneBegriffe.leer().mitBegriff(EigeneBegriffeTestdaten.MARKE, "PROGRAMM", "Programm")
                .inhalt();
        Sitzung s = sitzung(entsperrt(ablageMit(mitMarke)), dialoge);
        String text = "Der Dienst " + EigeneBegriffeTestdaten.MARKE + " startet";
        scannen(s, text);
        StringBuilder gesehen = new StringBuilder();
        gesehen.append(s).append(s.begriffsbedienung()).append(s.begriffeanzeige()).append(s.statusleiste())
                .append(s.bedienzustand());
        assertEquals(1, eigeneFunde(s));
        assertFalse(gesehen.toString().contains(EigeneBegriffeTestdaten.MARKE));
    }
}
