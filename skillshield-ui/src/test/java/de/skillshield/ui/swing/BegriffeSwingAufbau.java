package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static de.skillshield.ui.swing.SwingAttrappen.synchron;
import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Begriffsliste;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.swing.SwingAttrappen.TestZwischenablage;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Aufbau der Oberflaechentests der eigenen Begriffe (eigene-begriffe T-5): Tresoren mit dem Eintrag {@code begriffe}
 * auf der In-Speicher-Ablage aus {@code TresorTestdaten} (nie eine Datei, nie der echte Benutzerordner), Sitzungen
 * ueber {@code mitProfilUndTresor}, ein Hauptpanel ohne Hintergrund-Scan und eine Dialog-Attrappe. Alle Begriffe,
 * Passwoerter und Texte sind erfunden; Begriffe kommen aus {@link EigeneBegriffeTestdaten}.
 */
final class BegriffeSwingAufbau {

    /** Name des Tresor-Eintrags der Begriffe. */
    static final String EINTRAG = "begriffe";

    /** Ein Begriff, der nicht im Inhalt E1 steht (fuer das Merken); erfunden. */
    static final String NEUER_BEGRIFF = EigeneBegriffeTestdaten.GRENZLAST_BEGRIFF;

    private BegriffeSwingAufbau() {
    }

    /** Ein entsperrter Tresor mit dem Eintrag {@code begriffe} (Inhalt {@code inhalt}). */
    static Tresor entsperrtMit(byte[] inhalt) {
        Tresor tresor = TresorTestAufbau.entsperrtLeer();
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(EINTRAG, inhalt));
        return tresor;
    }

    /** Eine Ablage mit gesperrtem Tresor (Passwort A) und dem Eintrag {@code begriffe} (Inhalt {@code inhalt}). */
    static SpeicherAblage ablageMit(byte[] inhalt) {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        Tresor tresor = TresorTestAufbau.oeffnen(ablage);
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(EINTRAG, inhalt));
        tresor.sperren();
        return ablage;
    }

    /** Ein gesperrter Tresor (Passwort A) mit dem Eintrag {@code begriffe} im Inhalt E1. */
    static Tresor gesperrtMitE1() {
        return TresorTestAufbau.oeffnen(ablageMit(EigeneBegriffeTestdaten.e1()));
    }

    /** Ein entsperrter Tresor mit Inhalt E1 (ArvisPro als Programm, SRV-APP07 als Server). */
    static Tresor entsperrtMitE1() {
        return entsperrtMit(EigeneBegriffeTestdaten.e1());
    }

    /** Dialoge, die jeden Aufruf zaehlen und die Antworten vorgeben. */
    static final class BegriffeDialoge implements Dialoge {
        /** Index der gewaehlten Art in der angebotenen Liste; negativ: Abbrechen. */
        int artIndex = 0;
        int merkenAufrufe;
        String letzterBegriff = "";
        List<Begriffsart> letzteArten = List.of();
        int verwaltenAufrufe;
        Begriffsliste liste;
        boolean entfernenBestaetigt;
        int entfernenFragen;
        final List<String> fehler = new ArrayList<>();
        final List<de.skillshield.vault.TresorHandlung> handlungen = new ArrayList<>();
        int starts;
        /** Wird bei Start und Handlung des Tresors ausgefuehrt (zum Beispiel das Entsperren). */
        java.util.function.Consumer<de.skillshield.ui.logik.Tresorbedienung> beiTresor = b -> { };

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return true;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public Optional<Begriffsart> begriffMerken(String begriff, List<Begriffsart> arten) {
            merkenAufrufe++;
            letzterBegriff = begriff;
            letzteArten = arten;
            return artIndex < 0 ? Optional.empty() : Optional.of(arten.get(artIndex));
        }

        @Override
        public void begriffeVerwalten(Begriffsliste neueListe) {
            verwaltenAufrufe++;
            liste = neueListe;
        }

        @Override
        public boolean begriffEntfernenBestaetigt() {
            entfernenFragen++;
            return entfernenBestaetigt;
        }

        @Override
        public void tresorStart(de.skillshield.ui.logik.Tresorbedienung bedienung) {
            starts++;
            beiTresor.accept(bedienung);
        }

        @Override
        public void tresorDialog(de.skillshield.ui.logik.Tresorbedienung bedienung,
                                 de.skillshield.vault.TresorHandlung handlung) {
            handlungen.add(handlung);
            beiTresor.accept(bedienung);
        }

        @Override
        public void fehler(String text) {
            fehler.add(text);
        }
    }

    /** Sitzung (Produktweg mit Tresor-Anbindung) und Hauptpanel auf dem Ereignis-Thread. */
    static final class Aufbau {
        final BegriffeDialoge dialoge = new BegriffeDialoge();
        final TestZwischenablage zwischenablage = new TestZwischenablage();
        final Sitzung sitzung;
        final HauptPanel panel;

        Aufbau(Tresor tresor) {
            this(ProfilZustand.keinProfil(), tresor);
        }

        Aufbau(ProfilZustand profil, Tresor tresor) {
            Object[] teile = edt(() -> {
                Sitzung s = Sitzung.mitProfilUndTresor(profil, tresor, zwischenablage, dialoge);
                HauptPanel p = new HauptPanel(s, zwischenablage, dialoge, () -> { }, synchron());
                return new Object[] {s, p};
            });
            sitzung = (Sitzung) teile[0];
            panel = (HauptPanel) teile[1];
        }

        /** Setzt den Text, scannt synchron. */
        void scannen(String text) {
            edt(() -> {
                panel.eingabeBereich().eingabe().setText(text);
                panel.scannen();
            });
        }

        /** Markiert die erste Fundstelle von {@code wort} im Eingabefeld. */
        void markieren(String wort) {
            edt(() -> {
                String text = panel.eingabeBereich().eingabe().getText();
                int start = text.indexOf(wort);
                if (start < 0) {
                    throw new IllegalStateException("Wort nicht im Text");
                }
                panel.eingabeBereich().eingabe().select(start, start + wort.length());
            });
        }

        /** Die Liste der Begriffe, wie die Sitzung sie dem Dialog gibt. */
        Begriffsliste liste() {
            edt(sitzung::begriffeVerwalten);
            return dialoge.liste;
        }
    }
}
