package de.skillshield.ui.swing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.swing.BegriffDialog.Anzeigeschritt;
import de.skillshield.ui.swing.BegriffeSwingAufbau.Aufbau;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Die Dialoge der Begriffe vergessen den Begriff auch dann, wenn die Anzeige mit einer Ausnahme endet
 * (einsatzreife T-2, AK-2). Der Anzeigeschritt wird ersetzt; kein Fenster, kein Bildschirm noetig. Alle Begriffe
 * sind erfunden.
 */
class BegriffDialogLeerenTest {

    private static final List<Begriffsart> ARTEN = Begriffsart.zurWahl(ProfilZustand.keinProfil());

    private static final String BEGRIFF = "Beispielwort";

    private static Anzeigeschritt wirft(AtomicReference<Object> inhalt, AtomicBoolean verworfen) {
        return (eltern, titel, inhaltsflaeche, standard, ereignisse, schliesserMelden) -> {
            inhalt.set(inhaltsflaeche);
            schliesserMelden.accept(() -> verworfen.set(true));
            throw new IllegalStateException("Anzeige gescheitert");
        };
    }

    @Test
    void merken_anzeigeWirft_dieAusnahmeKommtDurch_dasEtikettIstGeleert_derRahmenVerworfen() {
        AtomicReference<Object> inhalt = new AtomicReference<>();
        AtomicBoolean verworfen = new AtomicBoolean();

        assertThrows(IllegalStateException.class,
                () -> BegriffDialog.merken(null, BEGRIFF, ARTEN, wirft(inhalt, verworfen)));

        BegriffMerkenFormular formular = (BegriffMerkenFormular) inhalt.get();
        assertEquals("", formular.begriffEtikett().getText(), "der Begriff ist vergessen");
        assertTrue(verworfen.get(), "der Rahmen wurde verworfen");
    }

    @Test
    void merken_derBegriffSteht_solangeDieAnzeigeLaeuft() {
        AtomicBoolean gesehen = new AtomicBoolean();
        Optional<Begriffsart> ergebnis = BegriffDialog.merken(null, BEGRIFF, ARTEN,
                (eltern, titel, inhalt, standard, ereignisse, schliesserMelden) ->
                        gesehen.set(!((BegriffMerkenFormular) inhalt).begriffEtikett().getText().isEmpty()));
        assertTrue(gesehen.get(), "vor dem Schliessen ist der Begriff zu sehen (der Test misst also etwas)");
        assertTrue(ergebnis.isEmpty());
    }

    @Test
    void merken_normalesEnde_istGeleert_undLiefertDieGewaehlteArt() {
        AtomicReference<Object> inhalt = new AtomicReference<>();
        Optional<Begriffsart> ergebnis = BegriffDialog.merken(null, BEGRIFF, ARTEN,
                (eltern, titel, flaeche, standard, ereignisse, schliesserMelden) -> {
                    inhalt.set(flaeche);
                    BegriffMerkenFormular formular = (BegriffMerkenFormular) flaeche;
                    formular.artenListe().setSelectedIndex(0);
                    formular.merken();
                });
        assertEquals(Optional.of(ARTEN.get(0)), ergebnis);
        assertEquals("", ((BegriffMerkenFormular) inhalt.get()).begriffEtikett().getText());
    }

    @Test
    void merken_abbrechen_liefertLeer_undIstGeleert() {
        AtomicReference<Object> inhalt = new AtomicReference<>();
        Optional<Begriffsart> ergebnis = BegriffDialog.merken(null, BEGRIFF, ARTEN,
                (eltern, titel, flaeche, standard, ereignisse, schliesserMelden) -> {
                    inhalt.set(flaeche);
                    ((BegriffMerkenFormular) flaeche).abbrechen();
                });
        assertTrue(ergebnis.isEmpty());
        assertEquals("", ((BegriffMerkenFormular) inhalt.get()).begriffEtikett().getText());
    }

    @Test
    void merken_wirftDieAnzeigeErstNachDerWahl_istDieWahlVerloren_undGeleert() {
        AtomicReference<Object> inhalt = new AtomicReference<>();
        assertThrows(IllegalStateException.class, () -> BegriffDialog.merken(null, BEGRIFF, ARTEN,
                (eltern, titel, flaeche, standard, ereignisse, schliesserMelden) -> {
                    inhalt.set(flaeche);
                    BegriffMerkenFormular formular = (BegriffMerkenFormular) flaeche;
                    formular.artenListe().setSelectedIndex(0);
                    formular.merken();
                    throw new IllegalStateException("danach gescheitert");
                }));
        assertEquals("", ((BegriffMerkenFormular) inhalt.get()).begriffEtikett().getText());
    }

    @Test
    void verwalten_anzeigeWirft_dieAusnahmeKommtDurch_dieListeIstGeleert_derRahmenVerworfen() {
        Begriffsliste liste = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1()).liste();
        AtomicReference<Object> inhalt = new AtomicReference<>();
        AtomicBoolean verworfen = new AtomicBoolean();
        AtomicReference<Integer> vorher = new AtomicReference<>();

        assertThrows(IllegalStateException.class, () -> BegriffDialog.verwalten(null, BegriffeListePanel.von(liste),
                (eltern, titel, flaeche, standard, ereignisse, schliesserMelden) -> {
                    inhalt.set(flaeche);
                    vorher.set(((BegriffeListePanel) flaeche).liste().getModel().getSize());
                    schliesserMelden.accept(() -> verworfen.set(true));
                    throw new IllegalStateException("Anzeige gescheitert");
                }));

        BegriffeListePanel panel = (BegriffeListePanel) inhalt.get();
        assertEquals(2, vorher.get(), "vor dem Fehler zeigt die Liste die zwei Begriffe (der Test misst etwas)");
        assertEquals(0, panel.liste().getModel().getSize(), "die Liste ist geleert");
        assertTrue(verworfen.get(), "der Rahmen wurde verworfen");
    }

    @Test
    void merken_derSchliesserWirft_dasEtikettIstTrotzdemGeleert() {
        AtomicReference<Object> inhalt = new AtomicReference<>();
        assertThrows(IllegalStateException.class, () -> BegriffDialog.merken(null, BEGRIFF, ARTEN,
                (eltern, titel, flaeche, standard, ereignisse, schliesserMelden) -> {
                    inhalt.set(flaeche);
                    schliesserMelden.accept(() -> {
                        throw new IllegalStateException("dispose gescheitert");
                    });
                }));
        assertEquals("", ((BegriffMerkenFormular) inhalt.get()).begriffEtikett().getText(),
                "geleert, obwohl das Verwerfen des Rahmens wirft");
    }

    @Test
    void verwalten_derSchliesserWirft_dieListeIstTrotzdemGeleert() {
        Begriffsliste liste = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1()).liste();
        AtomicReference<Object> inhalt = new AtomicReference<>();
        assertThrows(IllegalStateException.class, () -> BegriffDialog.verwalten(null,
                BegriffeListePanel.von(liste),
                (eltern, titel, flaeche, standard, ereignisse, schliesserMelden) -> {
                    inhalt.set(flaeche);
                    schliesserMelden.accept(() -> {
                        throw new IllegalStateException("dispose gescheitert");
                    });
                }));
        assertEquals(0, ((BegriffeListePanel) inhalt.get()).liste().getModel().getSize(),
                "geleert, obwohl das Verwerfen des Rahmens wirft");
    }

    @Test
    void verwalten_normalesEnde_istGeleert() {
        Begriffsliste liste = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1()).liste();
        AtomicReference<Object> inhalt = new AtomicReference<>();
        BegriffDialog.verwalten(null, BegriffeListePanel.von(liste),
                (eltern, titel, flaeche, standard, ereignisse, schliesserMelden) -> inhalt.set(flaeche));
        assertEquals(0, ((BegriffeListePanel) inhalt.get()).liste().getModel().getSize());
    }
}
