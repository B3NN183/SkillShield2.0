package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static de.skillshield.ui.swing.SwingAttrappen.synchron;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.swing.SwingAttrappen.TestZwischenablage;
import java.util.ArrayList;
import java.util.List;

/**
 * Hauptpanel mit einem Profilzustand fuer die Ansichtstests (profil-grundlage T-6): auf dem Ereignis-Thread gebaut,
 * mit synchronem Scan, Dialog-Attrappe (merkt die Fehlerlisten) und Zwischenablage im Arbeitsspeicher. Nur
 * synthetische Daten.
 */
final class ProfilAufbau {

    /** Dialoge, die die Fehlerlisten merken und mit {@link #fortfahren} antworten. */
    static final class ProfilDialoge implements Dialoge {
        final List<String> listen = new ArrayList<>();
        final List<Rueckfrage> fragen = new ArrayList<>();
        final List<String> fehler = new ArrayList<>();
        boolean fortfahren;

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            fragen.add(frage);
            return false;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            fragen.add(frage);
            return true;
        }

        @Override
        public boolean ohneProfilFortfahren(String fehlerliste) {
            listen.add(fehlerliste);
            return fortfahren;
        }

        @Override
        public void fehler(String text) {
            fehler.add(text);
        }
    }

    final ProfilDialoge dialoge = new ProfilDialoge();
    final TestZwischenablage zwischenablage = new TestZwischenablage();
    final Sitzung sitzung;
    final HauptPanel panel;

    ProfilAufbau(ProfilZustand profil) {
        Object[] teile = edt(() -> {
            Sitzung s = Sitzung.mitProfil(profil, zwischenablage, dialoge);
            HauptPanel p = new HauptPanel(s, zwischenablage, dialoge, () -> { }, synchron());
            return new Object[] {s, p};
        });
        sitzung = (Sitzung) teile[0];
        panel = (HauptPanel) teile[1];
    }

    /** Setzt den Text und scannt synchron. */
    void scannen(String text) {
        edt(() -> {
            panel.eingabeBereich().eingabe().setText(text);
            panel.scannen();
        });
    }
}
