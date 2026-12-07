package de.skillshield.app.paket;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.ui.logik.Texte;
import java.awt.Component;
import java.awt.Container;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.JTextComponent;

/**
 * Die Pruefung der Statusleiste und der Hinweise (einsatzreife T-6, AK-34, AK-44; nur Testcode, steht in der
 * {@code agent.jar}): Fuer jeden Zustand der Statusleiste (Plan Kap. 1.7: Profil mal Tresor in den ersten beiden
 * Zeilen, jeder Zustand der eigenen Begriffe in der dritten) setzt sie den Text, den die {@code Texte}-Funktionen
 * liefern, in das echte Bauteil, ordnet neu an und prueft, dass nichts abgeschnitten ist:
 * <ul>
 *   <li>Etiketten und Knoepfe: Die mit der verwendeten Schrift gemessene Textbreite ist hoechstens die zugeteilte
 *       Breite, und der Text, den Swing zeigt ({@code SwingUtilities.layoutCompoundLabel}), ist gleich dem vollen Text
 *       (kein "...").</li>
 *   <li>Umbrechender Text (Profilstatus, Hinweis): Jedes Zeichen liegt innerhalb der zugeteilten Flaeche, und die
 *       bevorzugte Hoehe des umbrochenen Textes ist hoechstens die zugeteilte Hoehe.</li>
 *   <li>Lage: Der linke Teil der Statusleiste ueberlappt die Zuordnungsanzeige nicht, alle Teile liegen im linken Teil,
 *       die Statusleiste liegt im Panel, und die vier Bereiche behalten mindestens ihre Mindestgroesse.</li>
 * </ul>
 * Die Meldungen nennen nur feste Bezeichnungen der Zustaende und Bauteile, nie einen Text. Die Pruefung laeuft ohne
 * Fenster (Layout bei 100 Prozent, {@code StatuszeileBreiteTest}) und im echten Fenster (Bildschirmlauf, Szenarien
 * {@code ERSATZ} und {@code ERSATZ_SKALIERT}).
 */
final class Statuszeilenpruefung {

    /** Die ersten zwoelf Zeichen der Pruefsumme, wie das Programm sie in der Statuszeile zeigt. */
    static final String PRUEFSUMME_12 = "a1b2c3d4e5f6";

    /** Ein Zustand eines Teils der Statusleiste: feste Bezeichnung und der Text, den das Programm erzeugt. */
    record Zustand(String bezeichnung, String text) { }

    private Statuszeilenpruefung() {
    }

    // ------------------------------------------------------------------ Zustaende (Plan Kap. 1.7)

    /** Das breiteste Zeichen, das ein Profilname haben darf (Buchstabe oder Ziffer), mit der Schrift der Komponente. */
    static int breitestesNamenszeichen(Component komponente) {
        FontMetrics metrik = komponente.getFontMetrics(komponente.getFont());
        int bestes = 'W';
        int beste = metrik.stringWidth("W");
        for (int cp = 0; cp <= 0x2FFFF; cp++) {
            if (!Character.isLetter(cp) && !Character.isDigit(cp)) {
                continue;
            }
            int breite = metrik.stringWidth(Character.toString(cp));
            if (breite > beste) {
                beste = breite;
                bestes = cp;
            }
        }
        return bestes;
    }

    /** Alle Zustaende des Profilstatus; die zwei Namen mit 60 Zeichen sind die laengsten, die das Programm kennt. */
    static List<Zustand> profilZustaende(int breitestesZeichen) {
        String zeichen = Character.toString(breitestesZeichen);
        return List.of(new Zustand("kein", Texte.PROFIL_KEIN),
                new Zustand("ohneFortgefahren", Texte.PROFIL_OHNE_FORTGEFAHREN),
                new Zustand("geladenKurz", Texte.profilGeladen("Beispiel-KV", 19, PRUEFSUMME_12)),
                new Zustand("geladenW60", Texte.profilGeladen("W".repeat(60), ProfilLeser.MAX_EINTRAEGE,
                        PRUEFSUMME_12)),
                new Zustand("geladenBreit60", Texte.profilGeladen(zeichen.repeat(60), ProfilLeser.MAX_EINTRAEGE,
                        PRUEFSUMME_12)),
                new Zustand("fehlerhaft", Texte.profilFehlerhaft(ProfilLeser.MAX_GEMELDET, true)));
    }

    /** Alle Zustaende des Tresorstatus. */
    static List<Zustand> tresorZustaende() {
        return List.of(new Zustand("kein", Texte.TRESOR_KEIN), new Zustand("gesperrt", Texte.TRESOR_GESPERRT),
                new Zustand("entsperrt", Texte.TRESOR_ENTSPERRT),
                new Zustand("nichtLesbar", Texte.TRESOR_NICHT_LESBAR_STATUS),
                new Zustand("ohneFortgefahren", Texte.TRESOR_OHNE_FORTGEFAHREN));
    }

    /** Alle Zustaende der eigenen Begriffe. */
    static List<Zustand> begriffeZustaende() {
        return List.of(new Zustand("angewendetMax", Texte.begriffeAngewendet(EigeneBegriffe.MAX_BEGRIFFE)),
                new Zustand("keinTresor", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_KEIN_TRESOR),
                new Zustand("gesperrt", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_GESPERRT),
                new Zustand("ohneTresor", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_OHNE_TRESOR),
                new Zustand("tresordatei", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_TRESORDATEI),
                new Zustand("nichtLesbar", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_NICHT_LESBAR));
    }

    // ------------------------------------------------------------------ die Pruefung

    private static String textVon(Component c) {
        if (c instanceof JLabel l) {
            return l.getText();
        }
        return c instanceof JTextComponent t ? t.getText() : "";
    }

    private static void setzeText(Component c, String text) {
        if (c instanceof JLabel l) {
            l.setText(text);
        } else if (c instanceof JTextComponent t) {
            t.setText(text);
        }
    }

    /**
     * Prueft jeden Zustand der Statusleiste im Panel in seiner jetzigen Groesse. {@code anordnen} muss das Layout
     * synchron neu berechnen (ohne Fenster: Groesse setzen und rekursiv {@code doLayout}; im Fenster {@code validate}).
     * Die Texte werden am Ende zurueckgesetzt.
     *
     * @return die Maengel als feste Zeilen; leer, wenn jeder Zustand vollstaendig sichtbar ist
     */
    static List<String> pruefe(Container panel, Runnable anordnen) {
        return pruefe(panel, anordnen, new Messwerte());
    }

    /** Wie {@link #pruefe(Container, Runnable)}; die Hoehen von Bereichen und Statusleiste landen in messwerte. */
    static List<String> pruefe(Container panel, Runnable anordnen, Messwerte messwerte) {
        List<String> maengel = new ArrayList<>();
        Component profil = Bedienung.suche(panel, "statusProfil", Component.class);
        JLabel tresor = Bedienung.suche(panel, "statusTresor", JLabel.class);
        JLabel begriffe = Bedienung.suche(panel, "statusBegriffe", JLabel.class);
        if (profil == null || tresor == null || begriffe == null || !(profil instanceof JLabel
                || profil instanceof JTextComponent)) {
            maengel.add("Bauteil der Statusleiste fehlt");
            return maengel;
        }
        String profilVorher = textVon(profil);
        String tresorVorher = tresor.getText();
        String begriffeVorher = begriffe.getText();
        List<Zustand> profile = profilZustaende(breitestesNamenszeichen(tresor));
        try {
            // Ausgangszustand: so, wie die Texte jetzt stehen (die Hoehe der Bereiche ohne jede Verlaengerung)
            neuAnordnen(anordnen, profil, tresor, begriffe);
            Messwerte ausgang = new Messwerte();
            bereiche(new ArrayList<>(), "ausgang", panel, ausgang);
            messwerte.ausgangshoehe = ausgang.kleinsteBereichshoehe;
            for (Zustand p : profile) {
                for (Zustand t : tresorZustaende()) {
                    setzeText(profil, p.text());
                    tresor.setText(t.text());
                    begriffe.setText(begriffeVorher);
                    neuAnordnen(anordnen, profil, tresor, begriffe);
                    zeile(maengel, "profil=" + p.bezeichnung() + " tresor=" + t.bezeichnung(), panel, p.text(),
                            t.text(), begriffeVorher, messwerte);
                }
            }
            Zustand breit = profile.get(profile.size() - 2);
            for (Zustand b : begriffeZustaende()) {
                setzeText(profil, breit.text());
                tresor.setText(Texte.TRESOR_KEIN);
                begriffe.setText(b.text());
                neuAnordnen(anordnen, profil, tresor, begriffe);
                zeile(maengel, "profil=" + breit.bezeichnung() + " begriffe=" + b.bezeichnung(), panel, breit.text(),
                        Texte.TRESOR_KEIN, b.text(), messwerte);
            }
        } finally {
            setzeText(profil, profilVorher);
            tresor.setText(tresorVorher);
            begriffe.setText(begriffeVorher);
            neuAnordnen(anordnen, profil, tresor, begriffe);
        }
        return maengel;
    }

    private static void neuAnordnen(Runnable anordnen, Component... geaendert) {
        for (Component c : geaendert) {
            c.invalidate();
        }
        anordnen.run();
    }

    /** Prueft alle Bauteile der Statusleiste in einem Zustand. */
    private static void zeile(List<String> maengel, String fall, Container panel, String profilText, String tresorText,
                              String begriffeText, Messwerte messwerte) {
        Component profil = Bedienung.suche(panel, "statusProfil", Component.class);
        JLabel tresor = Bedienung.suche(panel, "statusTresor", JLabel.class);
        JLabel begriffe = Bedienung.suche(panel, "statusBegriffe", JLabel.class);
        JButton tresorKnopf = Bedienung.suche(panel, "tresor", JButton.class);
        JButton begriffeKnopf = Bedienung.suche(panel, "begriffe", JButton.class);
        Container links = Bedienung.suche(panel, "statusLinks", Container.class);
        Component zuordnung = Bedienung.suche(panel, "statusZuordnung", Component.class);
        Container leiste = Bedienung.suche(panel, "statusleiste", Container.class);
        if (tresorKnopf == null || begriffeKnopf == null || links == null || zuordnung == null || leiste == null) {
            maengel.add(fall + ": Bauteil fehlt");
            return;
        }
        if (profil instanceof JLabel l) {
            etikett(maengel, fall, "profil", l, profilText);
        } else if (profil instanceof JTextComponent t) {
            textfeld(maengel, fall, "profil", t, profilText);
        }
        etikett(maengel, fall, "tresor", tresor, tresorText);
        knopf(maengel, fall, "tresorKnopf", tresorKnopf);
        etikett(maengel, fall, "begriffe", begriffe, begriffeText);
        knopf(maengel, fall, "begriffeKnopf", begriffeKnopf);
        lage(maengel, fall, panel, links, zuordnung, leiste, List.of(profil, tresor, tresorKnopf, begriffe,
                begriffeKnopf));
        bereiche(maengel, fall, panel, messwerte);
        // Zuletzt: Die bevorzugte Groesse des umbrechenden Textes setzt dessen Groesse (kein Einfluss auf das Ergebnis
        // dieses Zustands; der naechste Zustand ordnet neu an).
        if (profil instanceof JTextComponent t) {
            int zugeteilt = t.getHeight();
            if (t.getPreferredSize().height > zugeteilt) {
                maengel.add(fall + ": profil bevorzugte Hoehe groesser als zugeteilt");
            }
        }
    }

    // ------------------------------------------------------------------ einzelne Bauteile

    /** Ein Etikett: Textbreite innerhalb der Zuteilung, voller Text sichtbar. */
    private static void etikett(List<String> maengel, String fall, String bauteil, JLabel etikett, String erwartet) {
        if (!erwartet.equals(etikett.getText())) {
            maengel.add(fall + ": " + bauteil + " zeigt nicht den erwarteten Text");
        }
        Insets rand = etikett.getInsets();
        int innen = etikett.getWidth() - rand.left - rand.right;
        FontMetrics metrik = etikett.getFontMetrics(etikett.getFont());
        if (metrik.stringWidth(etikett.getText()) > innen) {
            maengel.add(fall + ": " + bauteil + " Text breiter als zugeteilt");
        }
        Rectangle ansicht = new Rectangle(rand.left, rand.top, innen, etikett.getHeight() - rand.top - rand.bottom);
        String gezeigt = SwingUtilities.layoutCompoundLabel(etikett, metrik, etikett.getText(), etikett.getIcon(),
                etikett.getVerticalAlignment(), etikett.getHorizontalAlignment(), etikett.getVerticalTextPosition(),
                etikett.getHorizontalTextPosition(), ansicht, new Rectangle(), new Rectangle(),
                etikett.getIconTextGap());
        if (!etikett.getText().equals(gezeigt)) {
            maengel.add(fall + ": " + bauteil + " wird gekuerzt");
        }
    }

    /** Ein Knopf: Textbreite innerhalb der Zuteilung, voller Text sichtbar. */
    private static void knopf(List<String> maengel, String fall, String bauteil, AbstractButton knopf) {
        Insets rand = knopf.getInsets();
        int innen = knopf.getWidth() - rand.left - rand.right;
        FontMetrics metrik = knopf.getFontMetrics(knopf.getFont());
        if (knopf.getWidth() < knopf.getPreferredSize().width || metrik.stringWidth(knopf.getText()) > innen) {
            maengel.add(fall + ": " + bauteil + " Text breiter als zugeteilt");
        }
        Rectangle ansicht = new Rectangle(rand.left, rand.top, innen, knopf.getHeight() - rand.top - rand.bottom);
        String gezeigt = SwingUtilities.layoutCompoundLabel(knopf, metrik, knopf.getText(), knopf.getIcon(),
                knopf.getVerticalAlignment(), knopf.getHorizontalAlignment(), knopf.getVerticalTextPosition(),
                knopf.getHorizontalTextPosition(), ansicht, new Rectangle(), new Rectangle(), knopf.getIconTextGap());
        if (!knopf.getText().equals(gezeigt)) {
            maengel.add(fall + ": " + bauteil + " wird gekuerzt");
        }
    }

    /** Ein umbrechender Text: voller Text, jedes Zeichen innerhalb der zugeteilten Flaeche. */
    static void textfeld(List<String> maengel, String fall, String bauteil, JTextComponent feld, String erwartet) {
        if (!erwartet.equals(feld.getText())) {
            maengel.add(fall + ": " + bauteil + " zeigt nicht den erwarteten Text");
        }
        if (feld.getWidth() <= 0 || feld.getHeight() <= 0) {
            maengel.add(fall + ": " + bauteil + " ohne Flaeche");
            return;
        }
        int abgeschnitten = 0;
        for (int i = 0; i < feld.getDocument().getLength(); i++) {
            if (!feld.getText().substring(i, i + 1).isBlank() && !zeichenSichtbar(feld, i)) {
                abgeschnitten++;
            }
        }
        if (abgeschnitten > 0) {
            maengel.add(fall + ": " + bauteil + " hat abgeschnittene Zeichen: " + abgeschnitten);
        }
    }

    /** Ob das Zeichen an der Stelle ganz innerhalb der Flaeche des Textfeldes liegt. */
    private static boolean zeichenSichtbar(JTextComponent feld, int stelle) {
        try {
            Rectangle2D r = feld.modelToView2D(stelle);
            return r != null && r.getX() >= -0.5 && r.getY() >= -0.5 && r.getMaxX() <= feld.getWidth() + 0.5
                    && r.getMaxY() <= feld.getHeight() + 0.5;
        } catch (BadLocationException e) {
            return false;
        }
    }

    /**
     * Prueft einen umbrechenden Text im jetzigen Layout (AK-44): voller Text, kein abgeschnittenes Zeichen, bevorzugte
     * Hoehe hoechstens die zugeteilte.
     */
    static List<String> hinweisPruefen(String fall, JTextComponent hinweis, String erwartet) {
        List<String> maengel = new ArrayList<>();
        textfeld(maengel, fall, "hinweis", hinweis, erwartet);
        // Erst die zugeteilte Hoehe lesen: Die bevorzugte Groesse eines umbrechenden Hinweises setzt dessen Groesse.
        int zugeteilt = hinweis.getHeight();
        if (hinweis.getPreferredSize().height > zugeteilt) {
            maengel.add(fall + ": hinweis bevorzugte Hoehe groesser als zugeteilt");
        }
        return maengel;
    }

    // ------------------------------------------------------------------ Lage

    private static void lage(List<String> maengel, String fall, Container panel, Container links, Component zuordnung,
                             Container leiste, List<Component> teile) {
        if (links.getX() + links.getWidth() > zuordnung.getX()) {
            maengel.add(fall + ": linker Teil ueberlappt die Zuordnungsanzeige");
        }
        for (Component teil : teile) {
            if (teil.getX() < 0 || teil.getY() < 0 || teil.getX() + teil.getWidth() > links.getWidth()
                    || teil.getY() + teil.getHeight() > links.getHeight()) {
                maengel.add(fall + ": " + teil.getName() + " ragt aus dem linken Teil");
            }
        }
        Rectangle imPanel = SwingUtilities.convertRectangle(leiste, new Rectangle(0, 0, leiste.getWidth(),
                leiste.getHeight()), panel);
        if (imPanel.getMaxY() > panel.getHeight() || imPanel.getMaxX() > panel.getWidth()) {
            maengel.add(fall + ": Statusleiste ragt aus dem Panel");
        }
    }

    /**
     * Die vier Bereiche behalten bei der Mindestgroesse des Fensters ihre nutzbare Groesse (Entscheidung der
     * Hauptsitzung zu T-6): Sie liegen im Panel, ueberlappen einander und die Statusleiste nicht, jeder ist
     * mindestens {@link #MIN_BEREICH_BREITE} Pixel breit und mindestens {@link #ANTEIL_HOEHE_PROZENT} Prozent so hoch
     * wie im Ausgangszustand derselben Pruefung (die Statusleiste nimmt nie mehr als ein Fuenftel der Hoehe weg). Die
     * Mindestgroesse, die Swing fuer einen Bereich meldet, taugt nicht: Ein umbrechender Hinweistext meldet ohne
     * Breite eine riesige Hoehe.
     */
    private static void bereiche(List<String> maengel, String fall, Container panel, Messwerte messwerte) {
        List<Rectangle> flaechen = new ArrayList<>();
        for (String name : List.of("bereich1", "bereich2", "bereich3", "bereich4", "statusleiste")) {
            Component bereich = Bedienung.suche(panel, name, Component.class);
            if (bereich == null) {
                maengel.add(fall + ": " + name + " fehlt");
                continue;
            }
            Rectangle flaeche = SwingUtilities.convertRectangle(bereich.getParent(), bereich.getBounds(), panel);
            flaechen.add(flaeche);
            if (!name.equals("statusleiste")) {
                messwerte.kleinsteBereichshoehe = Math.min(messwerte.kleinsteBereichshoehe, flaeche.height);
                if (flaeche.width < MIN_BEREICH_BREITE
                        || flaeche.height * 100 < messwerte.ausgangshoehe * ANTEIL_HOEHE_PROZENT) {
                    maengel.add(fall + ": " + name + " unter der nutzbaren Groesse (" + flaeche.width + "x"
                            + flaeche.height + ")");
                }
            } else {
                messwerte.groessteLeistenhoehe = Math.max(messwerte.groessteLeistenhoehe, flaeche.height);
            }
            if (flaeche.x < 0 || flaeche.y < 0 || flaeche.getMaxX() > panel.getWidth()
                    || flaeche.getMaxY() > panel.getHeight()) {
                maengel.add(fall + ": " + name + " liegt nicht im Panel");
            }
        }
        for (int i = 0; i < flaechen.size(); i++) {
            for (int j = i + 1; j < flaechen.size(); j++) {
                if (flaechen.get(i).intersects(flaechen.get(j))) {
                    maengel.add(fall + ": Flaechen " + i + " und " + j + " ueberlappen");
                }
            }
        }
    }

    /** Kleinste Hoehe eines Bereichs und groesste Hoehe der Statusleiste ueber alle geprueften Zustaende (Messung). */
    static final class Messwerte {
        int kleinsteBereichshoehe = Integer.MAX_VALUE;
        int groessteLeistenhoehe;
        /** Kleinste Bereichshoehe im Ausgangszustand (Texte, wie sie beim Start der Pruefung stehen). */
        int ausgangshoehe;

        @Override
        public String toString() {
            return "ausgangBereichHoehe=" + ausgangshoehe + " kleinsterBereichHoehe=" + kleinsteBereichshoehe
                    + " groessteLeistenHoehe=" + groessteLeistenhoehe;
        }
    }

    /** Kleinste nutzbare Breite eines Bereichs in Pixeln. */
    static final int MIN_BEREICH_BREITE = 400;
    /** Anteil der Bereichshoehe des Ausgangszustands, den jeder Zustand der Statusleiste den Bereichen lassen muss. */
    static final int ANTEIL_HOEHE_PROZENT = 80;
}
