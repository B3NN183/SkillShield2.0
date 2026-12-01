package de.skillshield.ui;

import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import java.util.ArrayList;
import java.util.List;

/**
 * Gemeinsame Dialog-Attrappe der Profiltests (profil-grundlage T-7, reviewer-Anmerkung zu T-6): merkt die
 * Fehlerlisten, die Rueckfragen und die Fehlertexte und antwortet mit den eingestellten Werten. Ohne Bildschirm.
 */
public final class ProfilDialoge implements Dialoge {

    /** Die Fehlerlisten, mit denen "Ohne Profil fortfahren" gefragt wurde. */
    public final List<String> listen = new ArrayList<>();
    /** Die Rueckfragen (Bestaetigung und "erneut versuchen"). */
    public final List<Rueckfrage> fragen = new ArrayList<>();
    /** Die Fehlertexte. */
    public final List<String> fehler = new ArrayList<>();
    /** Antwort auf "Ohne Profil fortfahren". */
    public boolean fortfahren;
    /** Antwort auf Bestaetigungen; "erneut versuchen" antwortet immer mit {@code true}. */
    public boolean bestaetigung = true;

    @Override
    public boolean bestaetigt(Rueckfrage frage) {
        fragen.add(frage);
        return bestaetigung;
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

    /** Alles, was die Anwenderin in den Dialogen gesehen hat, als ein Text (fuer Klartext-Pruefungen). */
    public String gesehen() {
        StringBuilder alles = new StringBuilder();
        fragen.forEach(f -> alles.append(f.text()).append('\n'));
        listen.forEach(l -> alles.append(l).append('\n'));
        fehler.forEach(f -> alles.append(f).append('\n'));
        return alles.toString();
    }

    @Override
    public String toString() {
        return "ProfilDialoge";
    }
}
