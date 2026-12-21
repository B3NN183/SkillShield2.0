package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.swing.TresorFormular.Art;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorZustand;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Dialoge (A-3, AK-2, Sicherheitsvorgabe 7): Optionen, Standardoption und Zuordnung Rückgabewert zu Antwort ohne
 * sichtbaren Dialog, über eine Attrappe der Anzeige. Keine Ausnahme beim Anzeigen wird in eine Antwort umgedeutet.
 */
class SwingDialogeTest {

    /** Aufruf der Anzeige, wie ihn die Attrappe sieht. */
    private record Aufruf(String text, String titel, int art, Object[] optionen, Object standard, boolean auf) { }

    private final List<Aufruf> aufrufe = new ArrayList<>();

    private SwingDialoge dialoge(int rueckgabe) {
        return new SwingDialoge(() -> null, (eltern, text, titel, art, optionen, standard) -> {
            aufrufe.add(new Aufruf(text, titel, art, optionen, standard, SwingUtilities.isEventDispatchThread()));
            return rueckgabe;
        });
    }

    @Test
    void rueckfragenHabenJaUndAbbrechenMitStandardAbbrechen() {
        for (Rueckfrage frage : List.of(Rueckfrage.UNVERAENDERT_KOPIEREN, Rueckfrage.NEUER_SCAN,
                Rueckfrage.ZURUECKSETZEN, Rueckfrage.BEENDEN)) {
            assertArrayEquals(new Object[] {"Ja", "Abbrechen"}, SwingDialoge.optionen(frage), frage.name());
            assertEquals("Abbrechen", SwingDialoge.standardOption(frage), frage.name());
        }
    }

    // datei-import-screenshots T-11 (AK-46): Ja und Abbrechen, Standard Abbrechen; Esc und Schließen bestätigen nie
    @Test
    void dieRueckfrageTexterkennungHatAbbrechenAlsStandardUndEscBestaetigtNie() {
        Rueckfrage frage = Rueckfrage.TEXTERKENNUNG;
        assertArrayEquals(new Object[] {"Ja", "Abbrechen"}, SwingDialoge.optionen(frage));
        assertEquals("Abbrechen", SwingDialoge.standardOption(frage));
        assertFalse(dialoge(JOptionPane.CLOSED_OPTION).bestaetigt(frage), "Esc und Schließen");
        assertFalse(dialoge(1).bestaetigt(frage), "Abbrechen");
        assertTrue(dialoge(0).bestaetigt(frage), "Ja");
    }

    @Test
    void zwischenablageRueckfrageHatErneutVersuchenAlsStandard() {
        Rueckfrage frage = Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT;
        assertArrayEquals(new Object[] {"Erneut versuchen", "Trotzdem beenden"}, SwingDialoge.optionen(frage));
        assertEquals("Erneut versuchen", SwingDialoge.standardOption(frage));
    }

    @Test
    void nurJaBestaetigt() {
        assertTrue(SwingDialoge.bestaetigtNach(0));
        assertFalse(SwingDialoge.bestaetigtNach(1));
        assertFalse(SwingDialoge.bestaetigtNach(JOptionPane.CLOSED_OPTION));
        assertFalse(SwingDialoge.bestaetigtNach(5));
    }

    @Test
    void nurAusdruecklichesTrotzdemBeendenIstKeinErneutVersuchen() {
        assertTrue(SwingDialoge.erneutVersuchenNach(0));
        assertFalse(SwingDialoge.erneutVersuchenNach(1));
        assertTrue(SwingDialoge.erneutVersuchenNach(JOptionPane.CLOSED_OPTION), "Esc und Schließen: erneut versuchen");
    }

    @Test
    void bestaetigtZeigtFestenTextMitDenOptionen() {
        SwingDialoge dialoge = dialoge(0);
        assertTrue(dialoge.bestaetigt(Rueckfrage.BEENDEN));
        Aufruf aufruf = aufrufe.get(0);
        assertEquals(SwingDialoge.umbrechen(Rueckfrage.BEENDEN.text(), SwingDialoge.UMBRUCH), aufruf.text());
        assertEquals(Rueckfrage.BEENDEN.text(), aufruf.text().replace('\n', ' '));
        assertEquals(Texte.TITEL_RUECKFRAGE, aufruf.titel());
        assertEquals(JOptionPane.QUESTION_MESSAGE, aufruf.art());
        assertArrayEquals(new Object[] {"Ja", "Abbrechen"}, aufruf.optionen());
        assertEquals("Abbrechen", aufruf.standard());
        assertFalse(dialoge(1).bestaetigt(Rueckfrage.ZURUECKSETZEN));
        assertFalse(dialoge(JOptionPane.CLOSED_OPTION).bestaetigt(Rueckfrage.NEUER_SCAN));
    }

    @Test
    void erneutVersuchenZeigtDieZweiAntworten() {
        assertTrue(dialoge(0).erneutVersuchen(Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT));
        assertFalse(dialoge(1).erneutVersuchen(Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT));
        assertTrue(dialoge(JOptionPane.CLOSED_OPTION).erneutVersuchen(Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT));
        Aufruf aufruf = aufrufe.get(0);
        assertArrayEquals(new Object[] {"Erneut versuchen", "Trotzdem beenden"}, aufruf.optionen());
        assertEquals("Erneut versuchen", aufruf.standard());
    }

    @Test
    void zwischenablageRueckfrageGehtNieUeberBestaetigt() {
        assertThrows(IllegalArgumentException.class,
                () -> dialoge(0).bestaetigt(Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT));
        assertEquals(List.of(), aufrufe, "es wurde nichts angezeigt");
    }

    @Test
    void andereRueckfragenGehenNieUeberErneutVersuchen() {
        assertThrows(IllegalArgumentException.class, () -> dialoge(0).erneutVersuchen(Rueckfrage.BEENDEN));
        assertEquals(List.of(), aufrufe);
    }

    @Test
    void eineAusnahmeBeimAnzeigenWirdWeitergegebenNieAlsAntwortGeliefert() {
        SwingDialoge defekt = new SwingDialoge(() -> null, (eltern, text, titel, art, optionen, standard) -> {
            throw new IllegalStateException("kein Bildschirm");
        });
        assertThrows(IllegalStateException.class,
                () -> defekt.erneutVersuchen(Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT));
        assertThrows(IllegalStateException.class, () -> defekt.bestaetigt(Rueckfrage.BEENDEN));
    }

    @Test
    void ohneBildschirmWirftDieEchteAnzeigeStattEineAntwortZuGeben() {
        Assumptions.assumeTrue(GraphicsEnvironment.isHeadless(), "nur ohne Bildschirm");
        SwingDialoge echt = new SwingDialoge(() -> null);
        assertThrows(HeadlessException.class,
                () -> echt.erneutVersuchen(Rueckfrage.ZWISCHENABLAGE_NICHT_GELEERT));
        assertThrows(HeadlessException.class, () -> echt.bestaetigt(Rueckfrage.BEENDEN));
    }

    @Test
    void fehlerdialogHatNurOkUndFestenTextAufDemEreignisThread() {
        SwingDialoge dialoge = dialoge(0);
        String text = Texte.FEHLER + " (java.lang.IllegalStateException)";
        edt(() -> dialoge.fehler(text));
        assertEquals(1, aufrufe.size());
        Aufruf aufruf = aufrufe.get(0);
        assertEquals(text, aufruf.text().replace('\n', ' '));
        assertEquals(Texte.TITEL_FEHLER, aufruf.titel());
        assertEquals(JOptionPane.ERROR_MESSAGE, aufruf.art());
        assertArrayEquals(new Object[] {"OK"}, aufruf.optionen());
        assertEquals("OK", aufruf.standard());
        assertTrue(aufruf.auf());
    }

    @Test
    void fehlerVonEinemAnderenThreadWerdenAufDemEreignisThreadGezeigt() {
        SwingDialoge dialoge = dialoge(0);
        dialoge.fehler("Fehler aus dem Hintergrund");
        edt(() -> { });
        assertEquals(1, aufrufe.size());
        assertTrue(aufrufe.get(0).auf());
    }

    @Test
    void umbruchHaeltWoerterGanzUndVeraendertDenInhaltNicht() {
        for (Rueckfrage frage : Rueckfrage.values()) {
            String umbrochen = SwingDialoge.umbrechen(frage.text(), SwingDialoge.UMBRUCH);
            assertEquals(frage.text(), umbrochen.replace('\n', ' '), frage.name());
            for (String zeile : umbrochen.split("\n")) {
                assertTrue(zeile.length() <= SwingDialoge.UMBRUCH, zeile);
            }
            assertFalse(frage.text().toLowerCase(Locale.ROOT).startsWith("<html"));
        }
        assertEquals("", SwingDialoge.umbrechen("", 10));
        assertEquals("langeswortohneumbruch", SwingDialoge.umbrechen("langeswortohneumbruch", 5));
    }

    @Test
    void festeBeschriftungenSindDeutsch() {
        assertEquals("Ja", Texte.JA);
        assertEquals("Abbrechen", Texte.ABBRECHEN);
        assertEquals("OK", Texte.OK);
        assertEquals("Erneut versuchen", Texte.ERNEUT_VERSUCHEN);
        assertEquals("Trotzdem beenden", Texte.TROTZDEM_BEENDEN);
    }

    @Test
    void elternfensterKommtVomLieferanten() {
        Component[] gesehen = new Component[1];
        JPanel eltern = new JPanel();
        SwingDialoge dialoge = new SwingDialoge(() -> eltern, (e, text, titel, art, optionen, standard) -> {
            gesehen[0] = e;
            return 0;
        });
        dialoge.bestaetigt(Rueckfrage.BEENDEN);
        assertSame(eltern, gesehen[0]);
    }

    @Test
    void scheitertDieAnzeigeVonFremdemThreadWirdDasVerworfenStattAnDenEreignisThreadZuGeben() {
        List<Throwable> unbehandelt = new CopyOnWriteArrayList<>();
        Thread.UncaughtExceptionHandler alt = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, fehler) -> unbehandelt.add(fehler));
        try {
            SwingDialoge defekt = new SwingDialoge(() -> null, (eltern, text, titel, art, optionen, standard) -> {
                aufrufe.add(new Aufruf(text, titel, art, optionen, standard, true));
                throw new IllegalStateException("Marker-Anzeige");
            });
            defekt.fehler("Fehler aus dem Hintergrund");
            edt(() -> { });
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(alt);
        }
        assertEquals(1, aufrufe.size(), "die Anzeige wurde versucht");
        assertEquals(List.of(), unbehandelt, "keine Ausnahme auf dem Ereignis-Thread");
    }

    // ---- profil-grundlage T-6: Dialog "Profilfehler" (AK-8, AK-9, AK-52)

    @Test
    void profilfehlerDialogHatOhneProfilFortfahrenUndAbbrechenMitStandardAbbrechen() {
        assertArrayEquals(new Object[] {"Ohne Profil fortfahren", "Abbrechen"}, SwingDialoge.profilOptionen());
        assertEquals("Abbrechen", SwingDialoge.profilStandardOption());
    }

    @Test
    void nurAusdruecklichesOhneProfilFortfahrenGiltAlsFortfahren() {
        assertTrue(SwingDialoge.fortfahrenNach(0));
        assertFalse(SwingDialoge.fortfahrenNach(1));
        assertFalse(SwingDialoge.fortfahrenNach(JOptionPane.CLOSED_OPTION));
        assertFalse(SwingDialoge.fortfahrenNach(-1));
    }

    @Test
    void profilfehlerDialogZeigtDieFehlerlisteMitTitelOptionenUndStandard() {
        String liste = Texte.profilFehlerliste(
                List.of(new de.skillshield.core.profil.ProfilFehler(12,
                        de.skillshield.core.profil.Fehlerart.UNBEKANNTER_SCHLUESSEL)), false);

        assertTrue(dialoge(0).ohneProfilFortfahren(liste));

        assertEquals(1, aufrufe.size());
        Aufruf aufruf = aufrufe.get(0);
        assertEquals(Texte.TITEL_PROFILFEHLER, aufruf.titel());
        assertEquals(JOptionPane.WARNING_MESSAGE, aufruf.art());
        assertArrayEquals(new Object[] {"Ohne Profil fortfahren", "Abbrechen"}, aufruf.optionen());
        assertEquals("Abbrechen", aufruf.standard());
        assertTrue(aufruf.text().contains("Zeile 12: unbekannter Schlüssel"));
        assertTrue(aufruf.text().lines().allMatch(z -> z.length() <= SwingDialoge.UMBRUCH + 1),
                "jede Zeile ist umgebrochen");
    }

    @Test
    void profilfehlerDialogAbbrechenSchliessenUndEscFahrenNichtFort() {
        assertFalse(dialoge(1).ohneProfilFortfahren("Text"));
        assertFalse(dialoge(JOptionPane.CLOSED_OPTION).ohneProfilFortfahren("Text"));
    }

    @Test
    void profilfehlerDialogGibtEineAusnahmeBeimAnzeigenWeiterStattFortzufahren() {
        SwingDialoge defekt = new SwingDialoge(() -> null, (eltern, text, titel, art, optionen, standard) -> {
            throw new IllegalStateException("kein Bildschirm");
        });

        assertThrows(IllegalStateException.class, () -> defekt.ohneProfilFortfahren("Text"));
    }

    @Test
    void profilfehlerDialogVerlangtEinenText() {
        assertThrows(NullPointerException.class, () -> dialoge(0).ohneProfilFortfahren(null));
    }

    @Test
    void zeilenUmbrechenBrichtJedeZeileFuerSichUndBehaeltLeerzeilen() {
        String text = "a b\n\n" + "wort ".repeat(30).strip() + "\nEnde";

        String umbrochen = SwingDialoge.zeilenUmbrechen(text, 20);

        assertTrue(umbrochen.startsWith("a b\n\n"));
        assertTrue(umbrochen.endsWith("\nEnde"));
        assertTrue(umbrochen.lines().allMatch(z -> z.length() <= 20));
        assertEquals(text.replace('\n', ' ').replaceAll(" +", " ").strip(),
                umbrochen.replace('\n', ' ').replaceAll(" +", " ").strip());
    }

    @Test
    void dieStandardMethodeDerSchnittstelleFaehrtNieFort() {
        de.skillshield.ui.logik.Dialoge ohneUeberschreibung = new de.skillshield.ui.logik.Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return true;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return true;
            }

            @Override
            public void fehler(String text) {
                // nicht gebraucht
            }
        };

        assertFalse(ohneUeberschreibung.ohneProfilFortfahren("Text"));
    }

    // ------------------------------------------------------------------ Tresor (tresor-grundlage T-6)

    /** Aufruf des Formulars, wie ihn die Attrappe der Formularanzeige sieht. */
    private record FormularAufruf(Art art, boolean startdialog) { }

    private final List<FormularAufruf> formulare = new ArrayList<>();

    /** Dialoge mit festen Antworten der Reihe nach (leer: Schliessen) und einer Formularanzeige mit fester Antwort. */
    private SwingDialoge tresorDialoge(boolean formularGelungen, Integer... antworten) {
        java.util.ArrayDeque<Integer> reihe = new java.util.ArrayDeque<>(List.of(antworten));
        return new SwingDialoge(() -> null, (eltern, text, titel, art, optionen, standard) -> {
            aufrufe.add(new Aufruf(text, titel, art, optionen, standard, SwingUtilities.isEventDispatchThread()));
            Integer antwort = reihe.poll();
            return antwort == null ? JOptionPane.CLOSED_OPTION : antwort;
        }, (eltern, art, bedienung, startdialog) -> {
            formulare.add(new FormularAufruf(art, startdialog));
            return formularGelungen;
        });
    }

    @Test
    void zuruecksetzenBestaetigungHatVorgabeAbbrechenUndNenntDenVerlust() {
        SwingDialoge dialoge = tresorDialoge(false, 0);
        assertTrue(dialoge.tresorZuruecksetzenBestaetigt());
        Aufruf aufruf = aufrufe.get(0);
        assertArrayEquals(new Object[] {"Tresor zurücksetzen", "Abbrechen"}, aufruf.optionen());
        assertEquals("Abbrechen", aufruf.standard());
        assertEquals(JOptionPane.WARNING_MESSAGE, aufruf.art());
        assertEquals(Texte.TRESOR_ZURUECKSETZEN, aufruf.titel());
        assertEquals(Texte.TRESOR_ZURUECKSETZEN_FRAGE, aufruf.text().replace('\n', ' '));
        assertFalse(tresorDialoge(false, 1).tresorZuruecksetzenBestaetigt());
        assertFalse(tresorDialoge(false, JOptionPane.CLOSED_OPTION).tresorZuruecksetzenBestaetigt());
        assertFalse(tresorDialoge(false).tresorZuruecksetzenBestaetigt(), "Esc und Schliessen bestaetigen nie");
    }

    @Test
    void zuruecksetzenOptionenZuordnung() {
        assertTrue(SwingDialoge.zuruecksetzenBestaetigtNach(0));
        assertFalse(SwingDialoge.zuruecksetzenBestaetigtNach(1));
        assertFalse(SwingDialoge.zuruecksetzenBestaetigtNach(JOptionPane.CLOSED_OPTION));
        assertTrue(SwingDialoge.zuruecksetzenGewaehltNach(1));
        assertFalse(SwingDialoge.zuruecksetzenGewaehltNach(0));
        assertFalse(SwingDialoge.zuruecksetzenGewaehltNach(JOptionPane.CLOSED_OPTION));
    }

    @Test
    void nichtLesbarBeimStartHatVorgabeOhneTresorFortfahren() {
        for (int wahl : new int[] {0, JOptionPane.CLOSED_OPTION}) {
            aufrufe.clear();
            Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.nichtLesbar());
            tresorDialoge(false, wahl).tresorStart(bedienung);
            Aufruf aufruf = aufrufe.get(0);
            assertArrayEquals(new Object[] {"Ohne Tresor fortfahren", "Tresor zurücksetzen"}, aufruf.optionen());
            assertEquals("Ohne Tresor fortfahren", aufruf.standard());
            assertEquals(JOptionPane.WARNING_MESSAGE, aufruf.art());
            assertEquals(Texte.TRESOR_NICHT_LESBAR, aufruf.text().replace('\n', ' '));
            assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, bedienung.tresor().zustand(), "Wahl " + wahl);
            assertEquals(List.of(), formulare);
        }
    }

    @Test
    void nichtLesbarBeimStart_abgebrochenesZuruecksetzenFragtErneut() {
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.nichtLesbar());
        // Zuruecksetzen waehlen, Bestaetigung abbrechen, dann "Ohne Tresor fortfahren".
        tresorDialoge(false, 1, 1, 0).tresorStart(bedienung);
        assertEquals(3, aufrufe.size());
        assertEquals(List.of(), formulare);
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, bedienung.tresor().zustand());
    }

    @Test
    void nichtLesbarBeimStart_zuruecksetzenBestaetigtOeffnetDasFormularDerArtZuruecksetzen() {
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.nichtLesbar());
        tresorDialoge(true, 1, 0).tresorStart(bedienung);
        assertEquals(List.of(new FormularAufruf(Art.ZURUECKSETZEN, false)), formulare);
        assertEquals(2, aufrufe.size());
    }

    @Test
    void startdialogZeigtDasFormularJeZustand_undNichtsWennKeinStartNoetigIst() {
        Tresorbedienung ohneDatei = new Tresorbedienung(TresorTestAufbau.keinTresor());
        tresorDialoge(false).tresorStart(ohneDatei);
        assertEquals(List.of(), formulare, "ohne Tresordatei kein Startdialog (AK-10)");
        assertEquals(TresorZustand.KEIN_TRESOR, ohneDatei.tresor().zustand());
        tresorDialoge(false).tresorStart(new Tresorbedienung(TresorTestAufbau.gesperrt()));
        assertEquals(List.of(new FormularAufruf(Art.ENTSPERREN, true)), formulare);
        formulare.clear();
        tresorDialoge(false).tresorStart(new Tresorbedienung(TresorTestAufbau.entsperrtLeer()));
        tresorDialoge(false).tresorStart(new Tresorbedienung(TresorTestAufbau.ohneTresorFortgefahren()));
        assertEquals(List.of(), formulare);
        assertEquals(List.of(), aufrufe);
    }

    @Test
    void handlungenAusDerStatuszeileOeffnenDasFormularDerPassendenArt() {
        SwingDialoge dialoge = tresorDialoge(false);
        dialoge.tresorDialog(new Tresorbedienung(TresorTestAufbau.keinTresor()), TresorHandlung.EINRICHTEN);
        dialoge.tresorDialog(new Tresorbedienung(TresorTestAufbau.gesperrt()), TresorHandlung.ENTSPERREN);
        dialoge.tresorDialog(new Tresorbedienung(TresorTestAufbau.entsperrtLeer()), TresorHandlung.PASSWORT_AENDERN);
        assertEquals(List.of(new FormularAufruf(Art.EINRICHTEN, false), new FormularAufruf(Art.ENTSPERREN, false),
                new FormularAufruf(Art.AENDERN, false)), formulare);
        assertEquals(List.of(), aufrufe, "keine Rueckfrage ausser vor dem Zuruecksetzen");
    }

    @Test
    void zuruecksetzenAusDerStatuszeileFragtVorherUndBrichtBeiAbbrechenAb() {
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.gesperrt());
        tresorDialoge(true, 1).tresorDialog(bedienung, TresorHandlung.ZURUECKSETZEN);
        assertEquals(1, aufrufe.size());
        assertEquals(List.of(), formulare, "Abbrechen: kein Formular, nichts geaendert");
        assertEquals(TresorZustand.GESPERRT, bedienung.tresor().zustand());

        aufrufe.clear();
        tresorDialoge(true, 0).tresorDialog(bedienung, TresorHandlung.ZURUECKSETZEN);
        assertEquals(1, aufrufe.size());
        assertEquals(List.of(new FormularAufruf(Art.ZURUECKSETZEN, false)), formulare);
    }

    @Test
    void zuruecksetzenFragtNicht_wennDieDateiInzwischenFehlt() {
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.keinTresor());
        tresorDialoge(true, 0).tresorDialog(bedienung, TresorHandlung.ZURUECKSETZEN);
        assertEquals(List.of(), aufrufe);
        assertEquals(List.of(), formulare);
    }

    @Test
    void eineAusnahmeBeimAnzeigenDesFormularsWirdWeitergegeben() {
        SwingDialoge dialoge = new SwingDialoge(() -> null,
                (eltern, text, titel, art, optionen, standard) -> 0,
                (eltern, art, bedienung, startdialog) -> {
                    throw new HeadlessException();
                });
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.gesperrt());
        assertThrows(HeadlessException.class, () -> dialoge.tresorStart(bedienung));
        assertEquals(TresorZustand.GESPERRT, bedienung.tresor().zustand(), "nie still als Fortfahren gedeutet");
    }

    @Test
    void dieStandardMethodenDerSchnittstelleFahrenOhneTresorFortUndBestaetigenNie() {
        de.skillshield.ui.logik.Dialoge ohneUeberschreibung = new de.skillshield.ui.logik.Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return true;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return true;
            }

            @Override
            public void fehler(String text) {
                // nicht gebraucht
            }
        };
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.gesperrt());
        ohneUeberschreibung.tresorStart(bedienung);
        assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, bedienung.tresor().zustand());
        Tresorbedienung ohneDatei = new Tresorbedienung(TresorTestAufbau.keinTresor());
        ohneUeberschreibung.tresorStart(ohneDatei);
        assertEquals(TresorZustand.KEIN_TRESOR, ohneDatei.tresor().zustand(), "ohne Datei bleibt es dabei (AK-10)");
        ohneUeberschreibung.tresorDialog(bedienung, TresorHandlung.ZURUECKSETZEN);
        assertFalse(ohneUeberschreibung.tresorZuruecksetzenBestaetigt());
    }

    // ------------------------------------------------------------------ eigene-begriffe T-5

    private static final List<Begriffsart> ARTEN = List.of(new Begriffsart("PROGRAMM", "Programm"),
            new Begriffsart("HOST", "Server"));

    @Test
    void entfernenFragtMitEntfernenUndAbbrechenMitVorgabeAbbrechen_nurEntfernenBestaetigt() {
        assertArrayEquals(new Object[] {"Entfernen", "Abbrechen"}, SwingDialoge.begriffEntfernenOptionen());
        assertEquals("Abbrechen", SwingDialoge.begriffEntfernenStandard());
        assertTrue(SwingDialoge.begriffEntferntNach(0));
        assertFalse(SwingDialoge.begriffEntferntNach(1));
        assertFalse(SwingDialoge.begriffEntferntNach(JOptionPane.CLOSED_OPTION), "Esc und Schliessen: Abbrechen");
        assertFalse(SwingDialoge.begriffEntferntNach(5));
    }

    @Test
    void entfernenZeigtFestenTextOhneBegriffMitDenOptionen() {
        assertTrue(dialoge(0).begriffEntfernenBestaetigt());
        Aufruf aufruf = aufrufe.get(0);
        assertEquals(SwingDialoge.umbrechen(Texte.FRAGE_BEGRIFF_ENTFERNEN, SwingDialoge.UMBRUCH), aufruf.text());
        assertEquals(Texte.TITEL_BEGRIFF_ENTFERNEN, aufruf.titel());
        assertEquals(JOptionPane.WARNING_MESSAGE, aufruf.art());
        assertArrayEquals(new Object[] {"Entfernen", "Abbrechen"}, aufruf.optionen());
        assertEquals("Abbrechen", aufruf.standard(), "Vorgabe ist Abbrechen");
        assertFalse(aufruf.text().contains("<"), "kein HTML");
        assertFalse(dialoge(1).begriffEntfernenBestaetigt());
        assertFalse(dialoge(JOptionPane.CLOSED_OPTION).begriffEntfernenBestaetigt());
    }

    @Test
    void merkenGibtDieGewaehlteArtWeiter_leerBleibtLeer_eineFremdeArtZaehltNicht() {
        List<String> gesehen = new ArrayList<>();
        SwingDialoge waehlt = new SwingDialoge(() -> null, (e, t, ti, a, o, s) -> 0, (e, a, b, s) -> false,
                (eltern, begriff, arten) -> {
                    gesehen.add(begriff);
                    return java.util.Optional.of(arten.get(1));
                }, (eltern, liste) -> { });
        assertEquals(ARTEN.get(1), waehlt.begriffMerken("Wort", ARTEN).orElseThrow());
        assertEquals(List.of("Wort"), gesehen);

        SwingDialoge abbricht = new SwingDialoge(() -> null, (e, t, ti, a, o, s) -> 0, (e, a, b, s) -> false,
                (eltern, begriff, arten) -> java.util.Optional.empty(), (eltern, liste) -> { });
        assertTrue(abbricht.begriffMerken("Wort", ARTEN).isEmpty(), "Abbrechen, Esc, Schliessen: leer");

        SwingDialoge fremd = new SwingDialoge(() -> null, (e, t, ti, a, o, s) -> 0, (e, a, b, s) -> false,
                (eltern, begriff, arten) -> java.util.Optional.of(new Begriffsart("ANDERE", "Andere")),
                (eltern, liste) -> { });
        assertTrue(fremd.begriffMerken("Wort", ARTEN).isEmpty(), "nur eine angebotene Art gilt");
    }

    @Test
    void eineAusnahmeBeimAnzeigenVonMerkenOderListeWirdWeitergegeben_nieAlsWahlGedeutet() {
        SwingDialoge defekt = new SwingDialoge(() -> null, (e, t, ti, a, o, s) -> 0, (e, a, b, s) -> false,
                (eltern, begriff, arten) -> {
                    throw new HeadlessException();
                }, (eltern, liste) -> {
                    throw new HeadlessException();
                });
        assertThrows(HeadlessException.class, () -> defekt.begriffMerken("Wort", ARTEN));
        assertThrows(HeadlessException.class, () -> defekt.begriffeVerwalten(
                new BegriffeSwingAufbau.Aufbau(BegriffeSwingAufbau.entsperrtMitE1()).liste()));
    }

    @Test
    void verwaltenGibtDieListeAnDieAnzeigeWeiter() {
        List<Object> gesehen = new ArrayList<>();
        SwingDialoge dialoge = new SwingDialoge(() -> null, (e, t, ti, a, o, s) -> 0, (e, a, b, s) -> false,
                (eltern, begriff, arten) -> java.util.Optional.empty(), (eltern, liste) -> gesehen.add(liste));
        Begriffsliste liste = new BegriffeSwingAufbau.Aufbau(BegriffeSwingAufbau.entsperrtMitE1()).liste();
        dialoge.begriffeVerwalten(liste);
        assertEquals(1, gesehen.size());
        assertSame(liste, gesehen.get(0));
    }

    @Test
    void ohneBildschirmWirftDieEchteAnzeigeEineHeadlessException() {
        Assumptions.assumeTrue(GraphicsEnvironment.isHeadless(), "nur ohne Bildschirm");
        SwingDialoge echt = new SwingDialoge(() -> null);
        assertThrows(HeadlessException.class, () -> edt(() -> echt.begriffMerken("Wort", ARTEN)));
    }
}
