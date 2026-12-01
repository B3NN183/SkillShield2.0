package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static de.skillshield.ui.swing.SwingAttrappen.synchron;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.ProfilDialoge;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.swing.SwingAttrappen.TestZwischenablage;

/**
 * Hauptpanel mit einem Profilzustand fuer die Ansichtstests (profil-grundlage T-6): auf dem Ereignis-Thread gebaut,
 * mit synchronem Scan, Dialog-Attrappe (merkt die Fehlerlisten) und Zwischenablage im Arbeitsspeicher. Nur
 * synthetische Daten.
 */
final class ProfilAufbau {

    final ProfilDialoge dialoge = new ProfilDialoge();
    final TestZwischenablage zwischenablage = new TestZwischenablage();
    final Sitzung sitzung;
    final HauptPanel panel;

    ProfilAufbau(ProfilZustand profil) {
        dialoge.bestaetigung = false;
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
