package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.PROGRAMM;
import static de.skillshield.ui.logik.BegriffeTestAufbau.SERVER;
import static de.skillshield.ui.logik.BegriffeTestAufbau.eigeneFunde;
import static de.skillshield.ui.logik.BegriffeTestAufbau.stelle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.io.TresorAblage;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Neustart auf derselben Ablage (eigene-begriffe T-6; AK-25, AK-3, AK-11, AK-24): Eine Sitzung merkt Begriffe in einem
 * echten {@code Tresor} auf der echten Datei-Ablage ({@code @TempDir}); danach beginnt eine neue Sitzung mit einem
 * neuen {@code Tresor}-Objekt auf derselben Datei, so wie ein neuer Programmstart. Ohne Entsperren entsteht kein
 * eigener Fund (und der Hinweis erscheint), mit Entsperren ab dem naechsten Scan der Fund aus AK-23. Alle Namen sind
 * erfunden; Texte mit Begriffen werden nur ueber {@code assertTrue(...equals..., "Fall")} verglichen.
 */
class BegriffeNeustartTest {

    private static final String SATZ_PROGRAMM = "Seit dem Update auf Version 4.2 von ArvisPro kann der Dienst nicht "
            + "starten";
    private static final String SATZ_SERVER = "Der Server SRV-APP07 antwortet nicht";
    private static final String ANDERER_TEXT = "Heute startet ArvisPro neu, danach l" + Character.toString(0xE4)
            + "uft SRV-APP07 wieder";

    @TempDir
    Path wurzel;

    private final BegriffeDialoge dialoge = new BegriffeDialoge();

    /** Ein "Programmstart": ein neuer Tresor auf der Datei im Ordner, noch nicht entsperrt. */
    private Tresor start() {
        TresorAblage ablage = TresorAblage.imOrdner(wurzel.resolve("SkillShield"));
        return Tresor.oeffnenMitIterationen(ablage::lesen, ablage::ersetzen, TresorTestdaten.TEST_ITERATIONEN);
    }

    private Sitzung sitzung(Tresor tresor) {
        return Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), tresor, new TestZwischenablage(), dialoge);
    }

    private void merken(Sitzung s, String text, String wort, int art) {
        Attrappen.scannen(s, text);
        int[] st = stelle(text, wort);
        dialoge.artIndex = art;
        s.begriffMerken(st[0], st[1]);
    }

    /** Die erste Sitzung: einrichten, ArvisPro (Programm) und SRV-APP07 (Server) merken, Beenden (Sperren). */
    private void ersteSitzung() {
        Tresor tresor = start();
        assertEquals(TresorErgebnis.OK, tresor.einrichten(TresorTestAufbau.passwortA(),
                TresorTestAufbau.passwortA()));
        Sitzung s = sitzung(tresor);
        merken(s, SATZ_PROGRAMM, "ArvisPro", PROGRAMM);
        merken(s, SATZ_SERVER, "SRV-APP07", SERVER);
        assertEquals("Eigene Begriffe: 2", s.begriffeanzeige());
        assertTrue(s.beendenAnfordern(), "Beenden sperrt den Tresor");
    }

    @Test
    void ak25_neueSitzungMitEntsperren_derBegriffWirdOhneWeitereHandlungWiedererkannt() {
        ersteSitzung();

        Tresor tresor = start();
        Sitzung neu = sitzung(tresor);
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt", neu.begriffeanzeige());
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        neu.tresorGeaendert();
        assertEquals("Eigene Begriffe: 2", neu.begriffeanzeige(), "AK-11: nach dem Entsperren angewendet");

        Attrappen.scannen(neu, ANDERER_TEXT);

        assertEquals(2, eigeneFunde(neu), "ArvisPro und SRV-APP07 werden ohne weitere Handlung erkannt");
        List<Finding> funde = BegriffeTestAufbau.funde(neu);
        assertEquals("PROGRAMM", funde.get(0).type().name());
        assertEquals(EigeneBegriffe.QUELLE, funde.get(0).source());
        assertEquals("HOST", funde.get(1).type().name());
        neu.fuerKiKopieren();
        String fuerKi = neu.textFuerKi();
        assertTrue(fuerKi.startsWith("Heute startet [[PROGRAMM_1]] neu, danach l" + Character.toString(0xE4)
                + "uft [[HOST_2]] wieder"), "Platzhalter nach Messung");
        neu.zurueckuebersetzen(fuerKi);
        assertTrue(ANDERER_TEXT.equals(neu.rueckuebersetzung().orElseThrow().text()), "Rueckuebersetzung");
        assertFalse(neu.statusleiste().meldung().contains(Texte.SCAN_OHNE_BEGRIFFE));
    }

    @Test
    void ak25_neueSitzungOhneEntsperren_keinEigenerFund_hinweis_dieDateiBleibtUnberuehrt() throws Exception {
        ersteSitzung();
        Path datei = wurzel.resolve("SkillShield").resolve(TresorAblage.DATEINAME);
        byte[] vorher = java.nio.file.Files.readAllBytes(datei);

        Sitzung neu = sitzung(start());
        Attrappen.scannen(neu, ANDERER_TEXT);

        assertEquals(0, eigeneFunde(neu), "AK-3: ohne Entsperren kein eigener Fund");
        assertTrue(neu.statusleiste().meldung().endsWith(Texte.SCAN_OHNE_BEGRIFFE), "Hinweis nach dem Scan");
        assertTrue(neu.begriffeanzeige().startsWith("Eigene Begriffe werden nicht angewendet: "), "Statuszeile");
        assertTrue(java.util.Arrays.equals(vorher, java.nio.file.Files.readAllBytes(datei)),
                "ein Programmlauf ohne Merken und Entfernen schreibt nichts (AK-50)");
    }

    @Test
    void ak25_sitzungNachDemEntsperren_gebaut_liestDieBegriffeSofort_undDerAktuelleScanBleibt() {
        ersteSitzung();
        Tresor tresor = start();
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));

        Sitzung neu = sitzung(tresor);

        assertEquals("Eigene Begriffe: 2", neu.begriffeanzeige());
        Attrappen.scannen(neu, SATZ_PROGRAMM);
        assertEquals(1, eigeneFunde(neu));
    }

    @Test
    void ak24_ak25_entferntInDerZweitenSitzung_dieDritteErkenntDenBegriffNichtMehr() {
        ersteSitzung();
        Tresor tresor = start();
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        Sitzung zweite = sitzung(tresor);
        dialoge.entfernenBestaetigt = true;
        dialoge.beiVerwalten = liste -> {
            for (int i = liste.anzahl() - 1; i >= 0; i--) {
                if (liste.zeilen().get(i).begriff().equals("ArvisPro")) {
                    liste.entfernen(i);
                }
            }
        };
        zweite.begriffeVerwalten();
        assertEquals("Eigene Begriffe: 1", zweite.begriffeanzeige());
        assertTrue(zweite.beendenAnfordern());

        Tresor dritter = start();
        assertEquals(TresorErgebnis.OK, dritter.entsperren(TresorTestAufbau.passwortA()));
        Sitzung dritte = sitzung(dritter);
        Attrappen.scannen(dritte, ANDERER_TEXT);

        assertEquals(1, eigeneFunde(dritte), "nur noch SRV-APP07");
        assertEquals("HOST", BegriffeTestAufbau.funde(dritte).get(0).type().name());
    }
}
