package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatLightLaf;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.AwtZwischenablage;
import de.skillshield.ui.swing.HauptPanel;
import de.skillshield.vault.Tresor;
import java.awt.Component;
import java.awt.Container;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.datatransfer.Clipboard;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Messung V-6 und V-7 (einsatzreife T-1, ohne Fenster): Wie breit sind die Teile der Statusleiste in jedem Zustand,
 * und wie hoch wird der geplante Hinweis in Bereich 3? Das echte {@code HauptPanel} (FlatLaf, Produktverdrahtung) wird
 * ohne Fenster in 900 Pixel Breite und die Mindesthoehe gelegt ({@code doLayout} rekursiv); die Texte kommen aus den
 * {@code Texte}-Funktionen und werden in die echten Etiketten gesetzt. Die Ergebnisse stehen als Zeilen
 * {@code MESSUNG ...} in der Ausgabe; sie sind eine Messung, kein Vertrag: Der Test prueft nur, dass die Messung
 * gelingt und die Voraussetzungen stimmen (Namensregel des Profils, Komponenten vorhanden), nicht ihren Ausgang. Die
 * Pruefung der Breiten selbst folgt in T-6 ({@code StatuszeileBreiteTest}).
 *
 * <p>Alle Namen und Texte sind erfunden; die Zeichen des Profilnamens sind nur Buchstaben.
 */
class StatuszeileBreiteMessungTest {

    private static final int BREITE = HauptPanel.MINDESTGROESSE.width;
    private static final int HOEHE = HauptPanel.MINDESTGROESSE.height;
    /** Typische Breite des Inhaltsbereichs eines Fensters von 900 Pixeln mit Rahmen von Windows. */
    private static final int BREITE_MIT_RAHMEN = 884;
    private static final String PRUEFSUMME_12 = "a1b2c3d4e5f6";

    @BeforeAll
    static void lafEinrichten() {
        System.setProperty("flatlaf.useNativeLibrary", "false");
        FlatLightLaf.setup();
    }

    private static final Dialoge DIALOGE = new Dialoge() {
        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return false;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public void fehler(String text) {
        }
    };

    private static HauptPanel panel() {
        AwtZwischenablage zwischenablage = new AwtZwischenablage(new Clipboard("messung"));
        Sitzung sitzung = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), Tresor.ohneDatei(), zwischenablage,
                DIALOGE);
        return new HauptPanel(sitzung, zwischenablage, DIALOGE, () -> { });
    }

    private static Component suche(Container wurzel, String name) {
        for (Component kind : wurzel.getComponents()) {
            if (name.equals(kind.getName())) {
                return kind;
            }
            if (kind instanceof Container container) {
                Component treffer = suche(container, name);
                if (treffer != null) {
                    return treffer;
                }
            }
        }
        return null;
    }

    private static void legen(Component komponente, int breite) {
        if (komponente.getParent() == null) {
            komponente.setSize(breite, HOEHE);
        }
        layout(komponente);
    }

    private static void layout(Component komponente) {
        if (komponente instanceof Container container) {
            container.doLayout();
            for (Component kind : container.getComponents()) {
                layout(kind);
            }
        }
    }

    /** Das breiteste Zeichen, das ein Profilname haben darf (Buchstabe, Ziffer, Leerzeichen, Bindestrich). */
    private static int breitestesZeichen(Component etikett) {
        FontMetrics metrik = etikett.getFontMetrics(etikett.getFont());
        int bestesZeichen = 'W';
        int beste = metrik.stringWidth("W");
        for (int cp = 0; cp <= 0x2FFFF; cp++) {
            if (!Character.isLetter(cp) && !Character.isDigit(cp)) {
                continue;
            }
            int breite = metrik.stringWidth(Character.toString(cp));
            if (breite > beste) {
                beste = breite;
                bestesZeichen = cp;
            }
        }
        return bestesZeichen;
    }

    private static String wiederholt(int cp, int anzahl) {
        return Character.toString(cp).repeat(anzahl);
    }

    /** Ein Profil mit dem gegebenen Namen laesst sich vom Profil-Leser als gueltig lesen. */
    private static boolean profilNameErlaubt(String name) {
        String profil = "profil-version = 1\nprofil-name = " + name + "\n\n[PROGRAMM]\nanzeige = Programm\n"
                + "stufe = sicher\nwort = Beispielwort\n";
        ProfilZustand zustand = ProfilLeser.lesen(profil.getBytes(StandardCharsets.UTF_8), "ab".repeat(32));
        return zustand.art() == ProfilZustand.Art.GELADEN && name.equals(zustand.name());
    }

    private record Zustand(String bezeichnung, String text) { }

    /** Ergebnis einer Zeile: die Messwerte als Text fuer die Ausgabe und ob die Zeile in die Breite passt. */
    private record Messwert(String text, boolean passt) { }

    /** Misst die erste Zeile (Profil, Tresor, Knopf) mit den gegebenen Texten bei der gegebenen Breite. */
    private static Messwert zeile1(String profil, String tresor, int breite) {
        HauptPanel panel = panel();
        // Umgestellt durch einsatzreife T-6: JLabel -> JTextComponent (der Profilstatus ist ein umbrechender Text)
        JTextComponent profilEtikett = (JTextComponent) suche(panel, "statusProfil");
        JLabel tresorEtikett = (JLabel) suche(panel, "statusTresor");
        profilEtikett.setText(profil);
        tresorEtikett.setText(tresor);
        panel.setSize(breite, HOEHE);
        layout(panel);
        Component links = suche(panel, "statusLinks");
        Component zuordnung = suche(panel, "statusZuordnung");
        Component leiste = suche(panel, "statusleiste");
        Component knopf = suche(panel, "tresor");
        int benoetigt = links.getPreferredSize().width;
        Insets rand = ((Container) leiste).getInsets();
        int innen = leiste.getWidth() - rand.left - rand.right;
        int zuordnungBreite = zuordnung.getPreferredSize().width;
        boolean ueberlappt = links.getX() + links.getWidth() > zuordnung.getX();
        boolean abgeschnitten = profilEtikett.getWidth() < profilEtikett.getPreferredSize().width
                || tresorEtikett.getWidth() < tresorEtikett.getPreferredSize().width
                || knopf.getWidth() < knopf.getPreferredSize().width;
        int frei = innen - benoetigt - zuordnungBreite - 16;
        boolean passt = frei >= 0 && !ueberlappt && !abgeschnitten;
        // Zeile 1 allein (ohne die Spalten der zweiten Zeile): Profil, Tresor und Knopf mit je 8 Pixeln Abstand
        int nurZeile1 = profilEtikett.getPreferredSize().width + tresorEtikett.getPreferredSize().width
                + knopf.getPreferredSize().width + 24;
        int freiNurZeile1 = innen - nurZeile1 - zuordnungBreite - 16;
        return new Messwert("profilPx=" + profilEtikett.getPreferredSize().width + " tresorPx="
                + tresorEtikett.getPreferredSize().width + " knopfPx=" + knopf.getPreferredSize().width
                + " nurZeile1=" + nurZeile1 + " freiNurZeile1=" + freiNurZeile1 + " benoetigtMitSpalten=" + benoetigt
                + " innen=" + innen + " zuordnung=" + zuordnungBreite + " freiFuerMeldung=" + frei + " ueberlappt="
                + (ueberlappt ? "ja" : "nein") + " abgeschnitten=" + (abgeschnitten ? "ja" : "nein") + " passt="
                + (passt ? "ja" : "nein"), passt);
    }

    /** Wie viele Zeichen {@code zeichen} ein Profilname hoechstens hat, damit die Profilzeile allein passt. */
    private static int hoechsteNamenslaenge(int zeichen, int breite) {
        HauptPanel panel = panel();
        JTextComponent etikett = (JTextComponent) suche(panel, "statusProfil");
        panel.setSize(breite, HOEHE);
        layout(panel);
        Component leiste = suche(panel, "statusleiste");
        Insets rand = ((Container) leiste).getInsets();
        int innen = leiste.getWidth() - rand.left - rand.right;
        int platz = innen - suche(panel, "statusZuordnung").getPreferredSize().width - 16 - 8;
        int beste = 0;
        for (int n = 1; n <= 60; n++) {
            etikett.setText(Texte.profilGeladen(wiederholt(zeichen, n), ProfilLeser.MAX_EINTRAEGE, PRUEFSUMME_12));
            if (etikett.getPreferredSize().width <= platz) {
                beste = n;
            }
        }
        return beste;
    }

    private static Messwert zeile2(String begriffe, int breite) {
        HauptPanel panel = panel();
        JLabel etikett = (JLabel) suche(panel, "statusBegriffe");
        etikett.setText(begriffe);
        panel.setSize(breite, HOEHE);
        layout(panel);
        Component links = suche(panel, "statusLinks");
        Component zuordnung = suche(panel, "statusZuordnung");
        Component leiste = suche(panel, "statusleiste");
        Component knopf = suche(panel, "begriffe");
        int benoetigt = links.getPreferredSize().width;
        Insets rand = ((Container) leiste).getInsets();
        int innen = leiste.getWidth() - rand.left - rand.right;
        int frei = innen - benoetigt - zuordnung.getPreferredSize().width - 16;
        boolean abgeschnitten = etikett.getWidth() < etikett.getPreferredSize().width
                || knopf.getWidth() < knopf.getPreferredSize().width;
        boolean passt = frei >= 0 && !abgeschnitten && links.getX() + links.getWidth() <= zuordnung.getX();
        int nurZeile2 = etikett.getPreferredSize().width + knopf.getPreferredSize().width + 16;
        int freiNurZeile2 = innen - nurZeile2 - zuordnung.getPreferredSize().width - 16;
        return new Messwert("etikettPx=" + etikett.getPreferredSize().width + " knopfPx="
                + knopf.getPreferredSize().width + " nurZeile2=" + nurZeile2 + " freiNurZeile2=" + freiNurZeile2
                + " benoetigtMitSpalten=" + benoetigt + " innen=" + innen + " freiFuerMeldung=" + frei
                + " abgeschnitten=" + (abgeschnitten ? "ja" : "nein") + " passt=" + (passt ? "ja" : "nein"), passt);
    }

    @Test
    void messungProfilnameUndStatuszeile_V6() {
        HauptPanel vorlage = panel();
        legen(vorlage, BREITE);
        JTextComponent etikett = (JTextComponent) suche(vorlage, "statusProfil");
        assertNotNull(etikett, "Etikett statusProfil");
        int breitestes = breitestesZeichen(etikett);
        String name = wiederholt(breitestes, 60);
        FontMetrics metrik = etikett.getFontMetrics(etikett.getFont());
        System.out.println("MESSUNG V6 breitestesNamenszeichen=U+" + Integer.toHexString(breitestes).toUpperCase()
                + " breitePx=" + metrik.stringWidth(Character.toString(breitestes)) + " breiteW="
                + metrik.stringWidth("W") + " name60Px=" + metrik.stringWidth(name) + " profilNameErlaubt="
                + profilNameErlaubt(name) + " schrift=" + etikett.getFont().getName() + "/"
                + etikett.getFont().getSize());
        assertTrue(profilNameErlaubt(name), "ein Name aus dem breitesten Zeichen ist ein gueltiger Profilname");
        assertTrue(profilNameErlaubt(wiederholt('W', 60)), "ein Name aus 60 W ist ein gueltiger Profilname");
        for (int breite : new int[] {BREITE, BREITE_MIT_RAHMEN}) {
            System.out.println("MESSUNG V6 breite=" + breite + " hoechsteNamenslaengeInEigenerZeile: W="
                    + hoechsteNamenslaenge('W', breite) + " breitestesZeichen="
                    + hoechsteNamenslaenge(breitestes, breite));
        }

        String beispiel = Texte.profilGeladen("Beispiel-KV", 19, PRUEFSUMME_12);
        List<Zustand> profile = List.of(new Zustand("kein", Texte.PROFIL_KEIN),
                new Zustand("ohneFortgefahren", Texte.PROFIL_OHNE_FORTGEFAHREN),
                new Zustand("geladenKurz", beispiel),
                new Zustand("geladenW60", Texte.profilGeladen(wiederholt('W', 60), ProfilLeser.MAX_EINTRAEGE,
                        PRUEFSUMME_12)),
                new Zustand("geladenBreit60", Texte.profilGeladen(name, ProfilLeser.MAX_EINTRAEGE, PRUEFSUMME_12)),
                new Zustand("fehlerhaft", Texte.profilFehlerhaft(10, true)));
        List<Zustand> tresore = List.of(new Zustand("kein", Texte.TRESOR_KEIN),
                new Zustand("gesperrt", Texte.TRESOR_GESPERRT), new Zustand("entsperrt", Texte.TRESOR_ENTSPERRT),
                new Zustand("nichtLesbar", Texte.TRESOR_NICHT_LESBAR_STATUS),
                new Zustand("ohneFortgefahren", Texte.TRESOR_OHNE_FORTGEFAHREN));
        for (int breite : new int[] {BREITE, BREITE_MIT_RAHMEN}) {
            for (Zustand profil : profile) {
                for (Zustand tresor : tresore) {
                    Messwert zeile = zeile1(profil.text(), tresor.text(), breite);
                    System.out.println("MESSUNG V6 breite=" + breite + " zeile=1 profil=" + profil.bezeichnung()
                            + " tresor=" + tresor.bezeichnung() + " " + zeile.text());
                    // Befund V-6 (Ausgangsstand, messung-t1.md Kap. 4): nur die Profilnamen mit 60 breiten Zeichen
                    // passten nicht (Zeile 1 ueberlappte die Zuordnungsanzeige).
                    // Umgestellt durch einsatzreife T-6: Der Profilstatus hat eine eigene Zeile und ist ein
                    // umbrechender Text (Entscheidung der Hauptsitzung); jetzt passt jeder Zustand. Die vollstaendige
                    // Pruefung (Texte, Zeichen, Lage, Bereiche) steht in StatuszeileBreiteTest.
                    assertTrue(zeile.passt(), "Zeile 1 bei " + breite + " px: Profil " + profil.bezeichnung()
                            + ", Tresor " + tresor.bezeichnung());
                }
            }
        }
    }

    @Test
    void messungBegriffe_V6_zeile2() {
        List<Zustand> begriffe = List.of(new Zustand("angewendet500", Texte.begriffeAngewendet(500)),
                new Zustand("keinTresor", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_KEIN_TRESOR),
                new Zustand("gesperrt", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_GESPERRT),
                new Zustand("ohneTresor", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_OHNE_TRESOR),
                new Zustand("tresordatei", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_TRESORDATEI),
                new Zustand("nichtLesbar", Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_NICHT_LESBAR));
        for (int breite : new int[] {BREITE, BREITE_MIT_RAHMEN}) {
            for (Zustand zustand : begriffe) {
                Messwert zeile = zeile2(zustand.text(), breite);
                System.out.println("MESSUNG V6 breite=" + breite + " zeile=2 begriffe=" + zustand.bezeichnung() + " "
                        + zeile.text());
                assertTrue(zeile.passt(), "Zeile 2 passt bei " + breite + " px in jedem Zustand: "
                        + zustand.bezeichnung());
            }
        }
    }

    /** Gemessene Zeilenzahl des Hinweises in Bereich 3 bei 900 und 884 Pixeln (bedienung-aufraeumen T-1). */
    private static final int ZEILEN_HINWEIS_BEREICH3 = 2;

    @Test
    void messungHinweisBereich3_V7() {
        // Umgestellt durch einsatzreife T-6: der Wortlaut kommt aus Texte statt als Textkopie
        String hinweis = Texte.HINWEIS_VOR_KOPIEREN;
        for (int breite : new int[] {BREITE, BREITE_MIT_RAHMEN}) {
            HauptPanel p = panel();
            p.setSize(breite, HOEHE);
            layout(p);
            Component b3 = suche(p, "bereich3");
            assertNotNull(b3, "Bereich 3 gefunden");
            Insets r = ((Container) b3).getInsets();
            int innen = b3.getWidth() - r.left - r.right;
            assertTrue(innen > 0, "Bereich 3 hat Platz fuer Text");
            JTextComponent schriftquelle = (JTextComponent) suche(p, "statusProfil");
            FontMetrics metrik = schriftquelle.getFontMetrics(schriftquelle.getFont());
            int zeilen = umbruchZeilen(hinweis, metrik, innen);
            int zeilenKnapp = umbruchZeilen(hinweis, metrik, innen - 16);
            System.out.println("MESSUNG V7 breite=" + breite + " bereich3=" + b3.getWidth() + " innen=" + innen
                    + " textPx=" + metrik.stringWidth(hinweis) + " zeilen=" + zeilen + " zeilenMit16PxRand="
                    + zeilenKnapp + " zeilenhoehe=" + metrik.getHeight());
            // Umgestellt durch telefonnummern-erkennung T-5 (Regel 6.4): Alte Erwartung (Befund V-7, alter Hinweis):
            // zwei Zeilen bei 900 und bei 884 px, auch mit 16 px mehr Rand. Neue Erwartung: drei Zeilen, weil der
            // Hinweis laenger ist (neuer Wortlaut D-13/AK-36); er wird weiter vollstaendig angezeigt
            // (StatuszeileBreiteTest unveraendert gruen).
            // Nachgemessen durch personennamen-erkennung T-6 (neuer Wortlaut D-16, 166 statt 171 Zeichen): weiter drei
            // Zeilen bei 900 und bei 884 px (textPx 914), auch mit 16 px mehr Rand; die Erwartung ist die gemessene
            // Zeilenzahl und bleibt 3 (hoechstens drei). Am Bildschirm nicht geprueft.
            // Nachgemessen durch bedienung-aufraeumen T-1 (neuer Wortlaut, ein Satz mit 112 Zeichen): die gemessene
            // Zeilenzahl steht unten; der Hinweis ist nicht laenger als davor (hoechstens drei Zeilen).
            assertEquals(ZEILEN_HINWEIS_BEREICH3, zeilen, "Zeilen des Hinweises bei " + breite + " px");
            assertEquals(ZEILEN_HINWEIS_BEREICH3, zeilenKnapp,
                    "Zeilen des Hinweises bei " + breite + " px mit 16 px mehr Rand");
        }
    }

    /** Zahl der Zeilen eines Textes bei Umbruch an Leerzeichen in der gegebenen Breite (gieriger Umbruch). */
    private static int umbruchZeilen(String text, FontMetrics metrik, int breite) {
        int zeilen = 1;
        int aktuell = 0;
        int leer = metrik.stringWidth(" ");
        for (String wort : text.split(" ")) {
            int w = metrik.stringWidth(wort);
            if (aktuell > 0 && aktuell + leer + w > breite) {
                zeilen++;
                aktuell = w;
            } else {
                aktuell += (aktuell > 0 ? leer : 0) + w;
            }
        }
        return zeilen;
    }
}
