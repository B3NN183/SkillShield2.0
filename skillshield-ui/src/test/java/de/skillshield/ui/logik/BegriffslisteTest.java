package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.NAME;
import static de.skillshield.ui.logik.BegriffeTestAufbau.SATZ;
import static de.skillshield.ui.logik.BegriffeTestAufbau.ablageMit;
import static de.skillshield.ui.logik.BegriffeTestAufbau.eigeneFunde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.entsperrt;
import static de.skillshield.ui.logik.BegriffeTestAufbau.sitzung;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import de.skillshield.vault.TresorZustand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Liste und Entfernen (eigene-begriffe T-4, Plan 1.8; D-10, AK-39 bis AK-42, AK-12, AK-21): Reihenfolge und Zahl, Text
 * der leeren Liste, Oeffnen und Schliessen schreiben nichts, Bestaetigung mit Vorgabe "Abbrechen", Entfernen schreibt
 * den Stand ohne den Begriff (der letzte laesst den Kopf bestehen), schon entfernt, Speicherfehler und "veraendert".
 * Alles in der In-Speicher-Ablage; Begriffe stehen nur als Zeilen der Liste, Vergleiche laufen ueber
 * {@code assertTrue(...equals..., "Fall")}.
 */
class BegriffslisteTest {

    private final BegriffeDialoge dialoge = new BegriffeDialoge();

    private static byte[] datei(SpeicherAblage ablage) {
        return ablage.inhaltKopie().orElseThrow();
    }

    private static boolean gleich(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

    private static byte[] eintrag(SpeicherAblage ablage) {
        Tresor tresor = entsperrt(ablage);
        try {
            return tresor.eintragLesen(NAME).inhalt().orElse(null);
        } finally {
            tresor.sperren();
        }
    }

    private static int zeileVon(Begriffsliste liste, String wort) {
        List<Begriffsliste.Zeile> zeilen = liste.zeilen();
        for (int i = 0; i < zeilen.size(); i++) {
            if (zeilen.get(i).begriff().equals(wort)) {
                return i;
            }
        }
        throw new IllegalStateException("Begriff nicht in der Liste");
    }

    private static boolean enthaelt(Begriffsliste liste, String wort) {
        return liste.zeilen().stream().anyMatch(z -> z.begriff().equals(wort));
    }

    // ------------------------------------------------------------------ AK-39: Liste

    @Test
    void ak39_zeilenInEintragsreihenfolge_mitArtUndZahl() {
        Sitzung s = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge);
        List<Begriffsliste.Zeile> gesehen = new ArrayList<>();
        int[] zahl = new int[1];
        dialoge.beiVerwalten = liste -> {
            gesehen.addAll(liste.zeilen());
            zahl[0] = liste.anzahl();
        };

        s.begriffeVerwalten();

        assertEquals(2, zahl[0]);
        assertEquals(2, gesehen.size());
        // Abschnitte nach Typname aufsteigend: HOST vor PROGRAMM
        assertTrue(gesehen.get(0).begriff().equals("SRV-APP07") && gesehen.get(0).art().equals("Server"), "Zeile 1");
        assertTrue(gesehen.get(1).begriff().equals("ArvisPro") && gesehen.get(1).art().equals("Programm"), "Zeile 2");
        assertEquals("Zeile", gesehen.get(0).toString());
    }

    @Test
    void ak39_leereListe_leertext() {
        Sitzung s = sitzung(entsperrt(ablageMit(null)), dialoge);
        String[] text = new String[1];
        dialoge.beiVerwalten = liste -> {
            assertTrue(liste.zeilen().isEmpty());
            assertEquals(0, liste.anzahl());
            text[0] = liste.leertext();
        };
        s.begriffeVerwalten();
        assertEquals(1, dialoge.verwaltenAufrufe);
        assertEquals("Keine eigenen Begriffe gemerkt", text[0]);
    }

    @Test
    void ak39_reinerText_einHtmlWortImEintragWirdNichtAlsBegriffAngenommen() {
        // <b>x</b> kann kein gueltiger Begriff sein; die Liste zeigt jedes Wort als reinen Text (kein HTML-Auswerten)
        assertTrue(EigeneBegriffe.lesen(EigeneBegriffeTestdaten.utf8(EigeneBegriffeTestdaten.KOPF
                + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = <b>x</b>\n")).isEmpty());
        Sitzung s = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.utf8(EigeneBegriffeTestdaten.KOPF
                + "[PROGRAMM]\nanzeige = Programm\nstufe = sicher\nschreibweise = egal\nwort = <b>x</b>\n"))), dialoge);
        s.begriffeVerwalten();
        assertEquals(0, dialoge.verwaltenAufrufe, "nicht lesbar: keine Liste");
    }

    @Test
    void ak39_nichtBedienbar_ohneAngewendeteBegriffe_dialogOeffnetNicht() {
        List<Sitzung> sitzungen = List.of(sitzung(TresorTestAufbau.gesperrt(), dialoge),
                sitzung(TresorTestAufbau.keinTresor(), dialoge),
                sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.utf8("# x"))), dialoge));
        for (Sitzung s : sitzungen) {
            s.begriffeVerwalten();
        }
        assertEquals(0, dialoge.verwaltenAufrufe);
    }

    // ------------------------------------------------------------------ AK-42: Anzeigen veraendert nichts

    @Test
    void ak42_oeffnenUndSchliessen_schreibenNichts_dateiByteGleich_liestAberNeu() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        byte[] vorher = datei(ablage);
        int schreibungen = ablage.schreibungen();
        int lesungen = ablage.lesungen();

        s.begriffeVerwalten();

        assertEquals(1, dialoge.verwaltenAufrufe);
        assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben");
        assertTrue(gleich(vorher, datei(ablage)), "Tresordatei byte-gleich");
        assertEquals(lesungen + 1, ablage.lesungen(), "das Oeffnen liest den Eintrag neu");
        assertEquals(0, dialoge.entfernenFragen);
    }

    // ------------------------------------------------------------------ AK-40: Entfernen

    @Test
    void ak40_entfernenMitBestaetigung_eintragOhneBegriff_zahlSinkt_naechsterScanOhneFund() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        Attrappen.scannen(s, SATZ);
        assertEquals(2, eigeneFunde(s));
        List<Object> aktuell = new ArrayList<>();
        dialoge.entfernenBestaetigt = true;
        String[] meldung = new String[1];
        dialoge.beiVerwalten = liste -> {
            meldung[0] = liste.entfernen(zeileVon(liste, "ArvisPro"));
            assertEquals(1, liste.anzahl(), "Liste aus dem neuen Stand");
            assertFalse(enthaelt(liste, "ArvisPro"));
            assertTrue(enthaelt(liste, "SRV-APP07"));
            aktuell.add(liste);
        };

        s.begriffeVerwalten();

        assertEquals(Texte.BEGRIFF_ENTFERNT, meldung[0]);
        assertEquals(Texte.BEGRIFF_ENTFERNT, s.statusleiste().meldung());
        assertEquals("Eigene Begriffe: 1", s.begriffeanzeige());
        assertEquals(1, dialoge.entfernenFragen);
        byte[] soll = EigeneBegriffe.leer().mitBegriff("SRV-APP07", "HOST", "Server").inhalt();
        assertTrue(gleich(soll, eintrag(ablage)), "der Begriff ist weg, der leere Abschnitt entfaellt");
        // die Fundliste des aktuellen Scans bleibt; erst der naechste Scan wendet den Stand an
        assertEquals(2, eigeneFunde(s), "der aktuelle Scan bleibt unveraendert");
        Attrappen.scannen(s, SATZ);
        assertEquals(1, eigeneFunde(s), "ab dem naechsten Scan ohne den entfernten Begriff");
        assertEquals(1, aktuell.size());
    }

    @Test
    void ak40_abbrechenOderEsc_tresorByteGleich_keineMeldung() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        byte[] vorher = datei(ablage);
        int schreibungen = ablage.schreibungen();
        dialoge.entfernenBestaetigt = false;
        String[] meldung = {"unbesetzt"};
        Statusleiste[] status = new Statusleiste[2];
        dialoge.beiVerwalten = liste -> {
            status[0] = s.statusleiste();
            meldung[0] = liste.entfernen(0);
            status[1] = s.statusleiste();
            assertEquals(2, liste.anzahl());
        };

        s.begriffeVerwalten();

        assertEquals("", meldung[0]);
        assertEquals(status[0], status[1], "keine Meldung");
        assertEquals(1, dialoge.entfernenFragen);
        assertEquals(schreibungen, ablage.schreibungen());
        assertTrue(gleich(vorher, datei(ablage)));
    }

    @Test
    void ak40_letzterBegriff_eintragBleibtMitKopf_zahlNull() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffe.leer().mitBegriff("EinzigWortQ4", "PROJEKT", "Projekt")
                .inhalt());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        dialoge.entfernenBestaetigt = true;
        dialoge.beiVerwalten = liste -> {
            liste.entfernen(0);
            assertEquals(0, liste.anzahl());
            assertEquals("Keine eigenen Begriffe gemerkt", liste.leertext());
        };

        s.begriffeVerwalten();

        assertEquals("Eigene Begriffe: 0", s.begriffeanzeige());
        byte[] imTresor = eintrag(ablage);
        assertNotNull(imTresor, "der Eintrag besteht weiter");
        assertTrue(gleich(EigeneBegriffeTestdaten.nurKopf(), imTresor), "genau der Kopf");
    }

    @Test
    void entfernen_zeileAusserhalb_IndexOutOfBounds_nurMitZahlen_keineFrage() {
        Sitzung s = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge);
        dialoge.beiVerwalten = liste -> {
            IndexOutOfBoundsException e = assertThrows(IndexOutOfBoundsException.class, () -> liste.entfernen(2));
            assertFalse(e.getMessage().contains("ArvisPro"));
            assertThrows(IndexOutOfBoundsException.class, () -> liste.entfernen(-1));
        };
        s.begriffeVerwalten();
        assertEquals(0, dialoge.entfernenFragen);
    }

    // ------------------------------------------------------------------ AK-41: schon entfernt

    @Test
    void ak41_zweitesProgrammHatDenBegriffEntfernt_meldungOhneFehler_nichtsGeschrieben_listeAktuell() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        dialoge.entfernenBestaetigt = true;
        dialoge.beiVerwalten = liste -> {
            int zeile = zeileVon(liste, "ArvisPro");
            Tresor zweites = entsperrt(ablage);
            byte[] ohne = EigeneBegriffe.lesen(EigeneBegriffeTestdaten.e1()).orElseThrow().ohneBegriff("ArvisPro")
                    .orElseThrow().inhalt();
            assertEquals(TresorErgebnis.OK, zweites.eintragSchreiben(NAME, ohne));
            int schreibungen = ablage.schreibungen();
            byte[] vorher = datei(ablage);

            String meldung = liste.entfernen(zeile);

            assertEquals(Texte.BEGRIFF_SCHON_ENTFERNT, meldung);
            assertEquals(schreibungen, ablage.schreibungen(), "der Tresor wird nicht veraendert");
            assertTrue(gleich(vorher, datei(ablage)));
            assertEquals(1, liste.anzahl(), "die Liste zeigt den aktuellen Stand");
            assertFalse(enthaelt(liste, "ArvisPro"));
        };

        s.begriffeVerwalten();

        assertTrue(dialoge.fehler.isEmpty(), "ohne Fehler");
        assertEquals(Texte.BEGRIFF_SCHON_ENTFERNT, s.statusleiste().meldung());
        assertEquals("Eigene Begriffe: 1", s.begriffeanzeige());
    }

    // ------------------------------------------------------------------ AK-12, AK-21: Fehler beim Entfernen

    @Test
    void ak21_entfernenKannNichtGespeichertWerden_tresortextMitFehlerdialog_begriffBleibt() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        byte[] vorher = datei(ablage);
        dialoge.entfernenBestaetigt = true;
        dialoge.beiVerwalten = liste -> {
            ablage.schreibfehlerSetzen(true);
            liste.entfernen(zeileVon(liste, "ArvisPro"));
            assertEquals(2, liste.anzahl(), "der Begriff bleibt");
            ablage.schreibfehlerSetzen(false);
        };

        s.begriffeVerwalten();

        String erwartet = Texte.TRESOR_NICHT_GESPEICHERT + Texte.NICHTS_ENTFERNT;
        assertEquals(erwartet, s.statusleiste().meldung());
        assertEquals(List.of(erwartet), dialoge.fehler);
        assertTrue(gleich(vorher, datei(ablage)), "Tresor byte-gleich");
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
    }

    @Test
    void ak12_zweitesProgrammHatDasPasswortGeaendert_beimEntfernen_nichtsGeschrieben_listeLeer() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        dialoge.entfernenBestaetigt = true;
        dialoge.beiVerwalten = liste -> {
            assertEquals(TresorErgebnis.OK, entsperrt(ablage).passwortAendern(TresorTestAufbau.passwortA(),
                    TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
            int schreibungen = ablage.schreibungen();
            String meldung = liste.entfernen(0);
            assertEquals(Texte.TRESOR_VERAENDERT + Texte.NICHTS_ENTFERNT, meldung);
            assertEquals(schreibungen, ablage.schreibungen(), "nichts geschrieben");
            assertEquals(0, liste.anzahl(), "Begriffe verworfen: die Liste ist leer");
            assertTrue(liste.zeilen().isEmpty());
        };

        s.begriffeVerwalten();

        assertEquals(TresorZustand.GESPERRT, s.tresorbedienung().tresor().zustand());
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
        assertEquals(List.of(Texte.TRESOR_VERAENDERT + Texte.NICHTS_ENTFERNT), dialoge.fehler);
        assertFalse(s.begriffsbedienung().haeltBegriffe());
    }

    @Test
    void ak12_zweitesProgrammHatDasPasswortGeaendert_beimOeffnenDerListe_tresortext_keineListe() {
        SpeicherAblage ablage = ablageMit(EigeneBegriffeTestdaten.e1());
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        assertEquals(TresorErgebnis.OK, entsperrt(ablage).passwortAendern(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortB(), TresorTestAufbau.passwortB()));
        int schreibungen = ablage.schreibungen();

        s.begriffeVerwalten();

        assertEquals(0, dialoge.verwaltenAufrufe, "keine Liste");
        assertEquals(Texte.TRESOR_VERAENDERT, s.statusleiste().meldung());
        assertEquals(List.of(Texte.TRESOR_VERAENDERT), dialoge.fehler);
        assertEquals(schreibungen, ablage.schreibungen());
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", s.begriffeanzeige());
    }

    // ------------------------------------------------------------------ toString

    @Test
    void toString_nenntNurDieZahl() {
        Sitzung s = sitzung(entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())), dialoge);
        String[] text = new String[1];
        dialoge.beiVerwalten = liste -> text[0] = liste.toString();
        s.begriffeVerwalten();
        assertEquals("Begriffsliste[anzahl=2]", text[0]);
    }

    @Test
    void entfernen_keineMarkeInMeldungenUndFehlerdialogen() {
        byte[] mitMarke = EigeneBegriffe.leer().mitBegriff(EigeneBegriffeTestdaten.MARKE, "PROGRAMM", "Programm")
                .inhalt();
        SpeicherAblage ablage = ablageMit(mitMarke);
        Sitzung s = sitzung(entsperrt(ablage), dialoge);
        dialoge.entfernenBestaetigt = true;
        List<String> meldungen = new ArrayList<>();
        dialoge.beiVerwalten = liste -> {
            ablage.schreibfehlerSetzen(true);
            meldungen.add(liste.entfernen(0));
            ablage.schreibfehlerSetzen(false);
            meldungen.add(liste.entfernen(0));
            meldungen.add(liste.toString());
        };
        s.begriffeVerwalten();
        meldungen.addAll(dialoge.fehler);
        meldungen.add(s.statusleiste().meldung());
        assertEquals(5, meldungen.size());
        for (String text : meldungen) {
            assertFalse(text.contains(EigeneBegriffeTestdaten.MARKE), "Marke in einer Meldung");
        }
    }
}
