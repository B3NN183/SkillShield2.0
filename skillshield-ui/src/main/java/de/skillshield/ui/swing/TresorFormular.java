package de.skillshield.ui.swing;

import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.logik.Tresorbedienung.Antwort;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.PlainDocument;

/**
 * Das Formular des Tresors (tresor-grundlage T-6, Plan 1.8; AK-3 bis AK-6, AK-11, AK-12, AK-20, AK-30, AK-35): die
 * Passwortfelder je {@link Art}, der Live-Hinweis zu den Regeln, die Meldung, der Wartehinweis und die zwei Knoepfe.
 * Das Formular ist ein {@code JPanel} und ohne Fenster testbar; der modale Rahmen ist {@link TresorDialog}. Es
 * enthaelt keine Tresorlogik: Regeln, Texte und Handlungen kommen aus {@link Tresorbedienung}.
 *
 * <p><b>Ablauf.</b> Beim Absenden (Ereignis-Thread) holt das Formular die {@code char[]} der Felder, leert und
 * ueberschreibt die Felder, sperrt alle Bedienelemente einschliesslich Esc und Schliessen, zeigt "Bitte warten ..."
 * und laesst die Handlung ueber eine {@link Ausfuehrung} laufen (Produkt: {@link SwingWorker}, nie auf dem
 * Ereignis-Thread; Test: steuerbar). Das Ergebnis wird auf dem Ereignis-Thread angewendet: Erfolg ruft {@code erfolg},
 * sonst steht die feste Meldung als Text im Formular, die Felder sind leer und der Fokus liegt im ersten Feld. Beginn
 * und Ende der Handlung melden sich bei der {@link Tresorbedienung}, damit nichts den Tresor auf dem Ereignis-Thread
 * anfasst, waehrend er rechnet.
 *
 * <p><b>Passwoerter (D-11, AK-30).</b> Gelesen wird nur ueber {@code getPassword()}, nie als Text, nie als
 * {@code String}. Jedes geholte Feld wird nach dem Gebrauch ueberschrieben; das Feld selbst wird ueberschrieben (mit
 * Nullzeichen) und bekommt ein neues Dokument. Die Felder zeigen Punkte und erlauben kein Kopieren und Ausschneiden:
 * {@code JPasswordField.cutCopyAllowed} wird nie gesetzt. Einfuegen bleibt erlaubt (Passwortmanager). Der
 * Anzeigeknopf von FlatLaf ist ausdruecklich aus: {@code FlatLaf.style = showRevealButton: false} (Nachtrag zu T-1,
 * Punkt 3).
 *
 * <p>Meldungen, Hinweise, Namen und {@link #toString()} enthalten nie ein Passwort oder einen Pfad.
 */
final class TresorFormular extends JPanel {

    /** Die vier Arten des Formulars und ihre Felder (Plan 1.8). */
    enum Art {
        /** Passwort und Wiederholung. */
        EINRICHTEN,
        /** Nur das Passwort. */
        ENTSPERREN,
        /** Bisheriges Passwort, neues Passwort, Wiederholung. */
        AENDERN,
        /** Neues Passwort und Wiederholung. */
        ZURUECKSETZEN
    }

    /**
     * Fuehrt eine Handlung im Hintergrund aus und liefert ihr Ergebnis oder ihren Fehler auf dem Ereignis-Thread ab.
     * Im Produkt ein {@link SwingWorker}; im Test steuerbar (angehalten).
     */
    interface Ausfuehrung {
        <T> void ausfuehren(Supplier<T> hintergrund, Consumer<T> ergebnis, Consumer<Throwable> fehler);
    }

    /** Die Ausfuehrung des Produkts: ein {@link SwingWorker}; Ergebnis und Fehler kommen auf dem Ereignis-Thread. */
    static Ausfuehrung imHintergrund() {
        return new Ausfuehrung() {
            @Override
            public <T> void ausfuehren(Supplier<T> hintergrund, Consumer<T> ergebnis, Consumer<Throwable> fehler) {
                new SwingWorker<T, Void>() {
                    @Override
                    protected T doInBackground() {
                        return hintergrund.get();
                    }

                    @Override
                    protected void done() {
                        try {
                            ergebnis.accept(get());
                        } catch (ExecutionException e) {
                            fehler.accept(e.getCause() != null ? e.getCause() : e);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            fehler.accept(e);
                        }
                    }
                }.execute();
            }
        };
    }

    /** Stil, der den Anzeigeknopf von FlatLaf ausdruecklich abschaltet (die Eigenschaft des Plans gibt es nicht). */
    static final String STIL_OHNE_ANZEIGEKNOPF = "showRevealButton: false";
    /** Schluessel der Client-Eigenschaft fuer den FlatLaf-Stil (als Zeichenkette; das Modul kennt FlatLaf nicht). */
    static final String STIL_SCHLUESSEL = "FlatLaf.style";
    /** Aktionsname der Esc-Taste. */
    static final String ESC_AKTION = "skillshield-tresor-gegenwahl";

    private final Art art;
    private final Tresorbedienung bedienung;
    private final Ausfuehrung ausfuehrung;
    private final Runnable erfolg;
    private final Runnable gegen;
    private final List<JPasswordField> felder = new ArrayList<>();
    private final List<JLabel> feldEtiketten = new ArrayList<>();
    private final JButton hauptKnopf;
    private final JButton gegenKnopf;
    private final JTextArea hinweis = textflaeche("tresorHinweis", Texte.NAME_REGELHINWEIS);
    private final JTextArea meldung = meldungsflaeche();
    /** Der Satz zum Zweck des Tresors; nur bei {@link Art#EINRICHTEN} (AK-14), sonst {@code null}. */
    private final JTextArea zweck;
    private final JLabel warten = Bausteine.etikett("", "tresorWarten");
    /** Der feste Text des Hinweises (der Text der Flaeche wird nie gelesen). */
    private String hinweisText = "";
    /** Der feste Text der Meldung. */
    private String meldungText = "";
    private boolean beschaeftigt;
    private boolean unterdrueckt;

    /**
     * @param art         welche Felder das Formular hat
     * @param bedienung   Regeln, Texte, Handlungen
     * @param gegenText   Beschriftung des Gegenknopfes ("Ohne Tresor fortfahren" im Startdialog, sonst "Abbrechen")
     * @param ausfuehrung fuehrt die Handlung im Hintergrund aus
     * @param erfolg      wird auf dem Ereignis-Thread nach einer gelungenen Handlung gerufen (der Rahmen schliesst)
     * @param gegen       wird bei Gegenknopf, Esc und Schliessen gerufen, solange keine Handlung laeuft
     */
    TresorFormular(Art art, Tresorbedienung bedienung, String gegenText, Ausfuehrung ausfuehrung, Runnable erfolg,
                   Runnable gegen) {
        super(new GridBagLayout());
        this.art = Objects.requireNonNull(art, "art");
        this.bedienung = Objects.requireNonNull(bedienung, "bedienung");
        this.ausfuehrung = Objects.requireNonNull(ausfuehrung, "ausfuehrung");
        this.erfolg = Objects.requireNonNull(erfolg, "erfolg");
        this.gegen = Objects.requireNonNull(gegen, "gegen");
        Objects.requireNonNull(gegenText, "gegenText");
        setName("tresorFormular");
        zweck = art == Art.EINRICHTEN ? zweckflaeche() : null;
        getAccessibleContext().setAccessibleName(titel(art));
        felderAnlegen();
        hauptKnopf = Bausteine.knopf(hauptText(art), "tresorHauptKnopf", this::absenden);
        gegenKnopf = Bausteine.knopf(gegenText, "tresorGegenKnopf", this::gegenwahl);
        hauptKnopf.getAccessibleContext().setAccessibleName(hauptText(art));
        gegenKnopf.getAccessibleContext().setAccessibleName(gegenText);
        warten.getAccessibleContext().setAccessibleName(Texte.NAME_BITTE_WARTEN);
        aufbauen();
        escBelegen();
        pruefen();
    }

    // ------------------------------------------------------------------------------------ Aufbau

    /** Der feste Titel des Formulars und des Dialogs je Art. */
    static String titel(Art art) {
        return switch (art) {
            case EINRICHTEN -> Texte.TRESOR_EINRICHTEN;
            case ENTSPERREN -> Texte.TRESOR_ENTSPERREN_TITEL;
            case AENDERN -> Texte.TRESOR_PASSWORT_AENDERN;
            case ZURUECKSETZEN -> Texte.TRESOR_ZURUECKSETZEN;
        };
    }

    private static String hauptText(Art art) {
        return switch (art) {
            case EINRICHTEN -> Texte.TRESOR_EINRICHTEN;
            case ENTSPERREN -> Texte.TRESOR_ENTSPERREN_KNOPF;
            case AENDERN -> Texte.TRESOR_PASSWORT_AENDERN;
            case ZURUECKSETZEN -> Texte.TRESOR_ZURUECKSETZEN;
        };
    }

    private void felderAnlegen() {
        switch (art) {
            case EINRICHTEN -> {
                feld("tresorFeld1", Texte.FELD_PASSWORT);
                feld("tresorFeld2", Texte.FELD_WIEDERHOLUNG);
            }
            case ENTSPERREN -> feld("tresorFeld1", Texte.FELD_PASSWORT);
            case AENDERN -> {
                feld("tresorFeld1", Texte.FELD_BISHERIGES);
                feld("tresorFeld2", Texte.FELD_NEUES);
                feld("tresorFeld3", Texte.FELD_NEUES_WIEDERHOLUNG);
            }
            case ZURUECKSETZEN -> {
                feld("tresorFeld1", Texte.FELD_NEUES);
                feld("tresorFeld2", Texte.FELD_NEUES_WIEDERHOLUNG);
            }
        }
    }

    private void feld(String name, String beschriftung) {
        JPasswordField feld = new JPasswordField(28);
        feld.setName(name);
        feld.getAccessibleContext().setAccessibleName(beschriftung);
        feld.putClientProperty(STIL_SCHLUESSEL, STIL_OHNE_ANZEIGEKNOPF);
        feld.getDocument().addDocumentListener(beiAenderung());
        JLabel etikett = Bausteine.etikett(beschriftung, name + "Etikett");
        etikett.setLabelFor(feld);
        felder.add(feld);
        feldEtiketten.add(etikett);
    }

    private DocumentListener beiAenderung() {
        return new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                pruefen();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                pruefen();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                pruefen();
            }
        };
    }

    /**
     * Umbrechende Textflaeche mit fester Breite (Spaltenzahl): Die bevorzugte Hoehe passt zu dieser Breite, damit nie
     * eine Zeile abgeschnitten wird (gleiches Verfahren wie {@code Hinweistext.getPreferredSize}).
     */
    private static final class Textflaeche extends JTextArea {
        Textflaeche(int zeilen, int spalten) {
            super(zeilen, spalten);
        }

        @Override
        public Dimension getPreferredSize() {
            Insets rand = getInsets();
            int breite = Math.max(1, getColumns() * getColumnWidth() + rand.left + rand.right);
            setSize(breite, rand.top + rand.bottom + 1);
            Dimension d = super.getPreferredSize();
            return new Dimension(breite, d.height);
        }
    }

    /** Umbrechende, nicht bearbeitbare Textflaeche fuer feste Texte (nie HTML, kein Tab-Halt). */
    private static JTextArea textflaeche(String name, String zugaenglicherName) {
        JTextArea flaeche = new Textflaeche(2, 36);
        flaeche.setName(name);
        flaeche.setLineWrap(true);
        flaeche.setWrapStyleWord(true);
        flaeche.setEditable(false);
        flaeche.setFocusable(false);
        flaeche.setOpaque(false);
        flaeche.setBorder(null);
        Color farbe = UIManager.getColor("Label.foreground");
        if (farbe != null) {
            flaeche.setForeground(farbe);
        }
        flaeche.getAccessibleContext().setAccessibleName(zugaenglicherName);
        return flaeche;
    }

    private static JTextArea zweckflaeche() {
        JTextArea flaeche = textflaeche("tresorZweck", Texte.NAME_TRESOR_ZWECK);
        flaeche.setText(Texte.TRESOR_ZWECK);
        return flaeche;
    }

    /** Die Meldungsflaeche: Etikettschrift in fett (AK-19 b, c), unterscheidbar vom Regelhinweis. */
    private static JTextArea meldungsflaeche() {
        JTextArea flaeche = textflaeche("tresorMeldung", Texte.NAME_TRESORMELDUNG);
        Font etikett = UIManager.getFont("Label.font");
        Font basis = etikett != null ? etikett : flaeche.getFont();
        flaeche.setFont(basis.deriveFont(Font.BOLD));
        return flaeche;
    }

    private void aufbauen() {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(2, 8, 2, 8);
        int zeile = 0;
        if (zweck != null) {
            c.gridy = zeile++;
            add(zweck, c);
        }
        for (int i = 0; i < felder.size(); i++) {
            c.gridy = zeile++;
            add(feldEtiketten.get(i), c);
            c.gridy = zeile++;
            add(felder.get(i), c);
        }
        c.gridy = zeile++;
        add(hinweis, c);
        c.gridy = zeile++;
        add(meldung, c);
        c.gridy = zeile++;
        add(warten, c);
        c.gridy = zeile;
        c.gridwidth = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        c.anchor = GridBagConstraints.EAST;
        c.gridx = 0;
        c.weightx = 1;
        add(hauptKnopf, c);
        c.gridx = 1;
        c.weightx = 0;
        add(gegenKnopf, c);
    }

    private void escBelegen() {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), ESC_AKTION);
        getActionMap().put(ESC_AKTION, new AbstractAction(ESC_AKTION) {
            @Override
            public void actionPerformed(ActionEvent e) {
                gegenwahl();
            }
        });
    }

    // ------------------------------------------------------------------------------------ Live-Pruefung

    /**
     * Live-Hinweis und Freigabe des Hauptknopfes (AK-3): Bei Einrichten, Aendern und Zuruecksetzen prueft
     * {@link Tresorbedienung#regelhinweis} das (neue) Passwort mit der Wiederholung; Entsperren ist immer bedienbar
     * (AK-6: ein leeres Passwort ergibt "Passwort falsch ..."). Die Felder werden nur kopiert und danach
     * ueberschrieben.
     */
    private void pruefen() {
        if (unterdrueckt || hauptKnopf == null) {
            return;
        }
        if (art == Art.ENTSPERREN) {
            hinweisSetzen("");
            hauptKnopf.setEnabled(!beschaeftigt);
            return;
        }
        char[] neu = null;
        char[] wiederholung = null;
        try {
            neu = felder.get(felder.size() - 2).getPassword();
            wiederholung = felder.get(felder.size() - 1).getPassword();
            hinweisSetzen(bedienung.regelhinweis(neu, wiederholung).orElse(""));
            hauptKnopf.setEnabled(!beschaeftigt && bedienung.absendbar(neu, wiederholung));
        } finally {
            ueberschreiben(neu);
            ueberschreiben(wiederholung);
        }
    }

    private void hinweisSetzen(String text) {
        hinweisText = text;
        hinweis.setText(text);
    }

    /**
     * Setzt die Meldung (AK-19): angezeigt mit dem festen Kennzeichen, fett; der feste Text ohne Kennzeichen bleibt in
     * {@link #meldungText()}. Dieselbe Anzeige steht als zugaengliche Beschreibung am ersten Passwortfeld. Das Formular
     * wird neu angeordnet und das Fenster waechst, wenn es nicht mehr reicht (es wird nie verkleinert).
     */
    private void meldungSetzen(String text) {
        meldungText = text;
        String angezeigt = text.isEmpty() ? "" : Texte.KENNZEICHEN_FEHLER + text;
        meldung.setText(angezeigt);
        felder.get(0).getAccessibleContext().setAccessibleDescription(angezeigt.isEmpty() ? null : angezeigt);
        revalidate();
        Window fenster = SwingUtilities.getWindowAncestor(this);
        if (fenster != null) {
            Dimension jetzt = fenster.getSize();
            Dimension noetig = fenster.getPreferredSize();
            if (noetig.width > jetzt.width || noetig.height > jetzt.height) {
                fenster.setSize(Math.max(jetzt.width, noetig.width), Math.max(jetzt.height, noetig.height));
            }
            fenster.validate();
        }
    }

    // ------------------------------------------------------------------------------------ Absenden

    /**
     * Sendet das Formular ab (Hauptknopf, Enter). Nur auf dem Ereignis-Thread. Ist keine Freigabe da oder laeuft schon
     * eine Handlung, geschieht nichts.
     */
    void absenden() {
        if (beschaeftigt || !hauptKnopf.isEnabled()) {
            return;
        }
        char[][] eingabe = new char[felder.size()][];
        for (int i = 0; i < eingabe.length; i++) {
            eingabe[i] = felder.get(i).getPassword();
        }
        felderLeeren();
        beschaeftigt = true;
        meldungSetzen("");
        warten.setText(Texte.BITTE_WARTEN);
        sperren(true);
        bedienung.handlungBeginnt();
        Supplier<Antwort> handlung = () -> {
            try {
                return ausfuehren(eingabe);
            } finally {
                for (char[] feld : eingabe) {
                    ueberschreiben(feld);
                }
            }
        };
        try {
            ausfuehrung.ausfuehren(handlung, this::angewendet, this::fehlgeschlagen);
        } catch (RuntimeException e) {
            for (char[] feld : eingabe) {
                ueberschreiben(feld);
            }
            fehlgeschlagen(e);
        }
    }

    /** Die Handlung im Hintergrund; ueberschreibt die Felder (auch die Bedienung tut es auf jedem Weg). */
    private Antwort ausfuehren(char[][] eingabe) {
        return switch (art) {
            case EINRICHTEN -> bedienung.einrichten(eingabe[0], eingabe[1]);
            case ENTSPERREN -> bedienung.entsperren(eingabe[0]);
            case AENDERN -> bedienung.passwortAendern(eingabe[0], eingabe[1], eingabe[2]);
            case ZURUECKSETZEN -> bedienung.zuruecksetzen(eingabe[0], eingabe[1]);
        };
    }

    /** Ergebnis auf dem Ereignis-Thread. */
    private void angewendet(Antwort antwort) {
        abschliessen();
        if (antwort.erfolg()) {
            erfolg.run();
            return;
        }
        meldungSetzen(antwort.meldung());
        pruefen();
        fokusErstesFeld();
    }

    /** Fehler der Handlung auf dem Ereignis-Thread: fester Text mit Klassenname, nie die Meldung der Ausnahme. */
    private void fehlgeschlagen(Throwable fehler) {
        abschliessen();
        meldungSetzen(Texte.fehlerMeldung(fehler));
        pruefen();
        fokusErstesFeld();
    }

    private void abschliessen() {
        bedienung.handlungEndet();
        beschaeftigt = false;
        warten.setText("");
        sperren(false);
    }

    private void sperren(boolean gesperrt) {
        for (JPasswordField feld : felder) {
            feld.setEnabled(!gesperrt);
        }
        hauptKnopf.setEnabled(!gesperrt);
        gegenKnopf.setEnabled(!gesperrt);
    }

    /** Ueberschreibt jedes Feld mit Nullzeichen und gibt ihm ein neues, leeres Dokument. */
    private void felderLeeren() {
        unterdrueckt = true;
        try {
            for (JPasswordField feld : felder) {
                int laenge = feld.getDocument().getLength();
                if (laenge > 0) {
                    feld.setText("\0".repeat(laenge));
                }
                feld.setDocument(new PlainDocument());
                feld.getDocument().addDocumentListener(beiAenderung());
            }
        } finally {
            unterdrueckt = false;
        }
        pruefen();
    }

    // ------------------------------------------------------------------------------------ Gegenwahl, Schliessen

    /**
     * Gegenknopf, Esc und Schliessen des Rahmens (Plan 1.8): ruft {@code gegen}, solange keine Handlung laeuft;
     * waehrend der Ableitung sind alle Wege gesperrt. Die Felder werden vorher geleert.
     */
    void gegenwahl() {
        if (beschaeftigt) {
            return;
        }
        felderLeeren();
        gegen.run();
    }

    /** Leert die Felder, wenn der Rahmen geschlossen wird (Erfolg oder Gegenwahl). */
    void leeren() {
        felderLeeren();
    }

    /** {@code true}, solange eine Handlung laeuft (der Rahmen darf dann nicht schliessen). */
    boolean beschaeftigt() {
        return beschaeftigt;
    }

    /** Der Fokus beginnt im ersten Passwortfeld (AK-35). */
    void fokusErstesFeld() {
        felder.get(0).requestFocusInWindow();
    }

    // ------------------------------------------------------------------------------------ Zugriff (Tests, Rahmen)

    List<JPasswordField> felder() {
        return List.copyOf(felder);
    }

    JButton hauptKnopf() {
        return hauptKnopf;
    }

    JButton gegenKnopf() {
        return gegenKnopf;
    }

    /** Der Live-Hinweis zu den Regeln (fester Text oder leer). */
    String hinweisText() {
        return hinweisText;
    }

    /** Die Meldung nach der letzten Handlung (fester Text oder leer). */
    String meldungText() {
        return meldungText;
    }

    /** Der Wartehinweis ({@code "Bitte warten ..."} oder leer). */
    JLabel wartenEtikett() {
        return warten;
    }

    JTextArea hinweisFlaeche() {
        return hinweis;
    }

    JTextArea meldungFlaeche() {
        return meldung;
    }

    /** Die Textflaeche mit dem Satz zum Zweck; nur bei {@link Art#EINRICHTEN}, sonst leer. */
    java.util.Optional<JTextArea> zweckFlaeche() {
        return java.util.Optional.ofNullable(zweck);
    }

    /** Alle Komponenten, die der Anwender bedient (Felder, Knoepfe). */
    List<Component> bedienelemente() {
        List<Component> liste = new ArrayList<>(felder);
        liste.add(hauptKnopf);
        liste.add(gegenKnopf);
        return liste;
    }

    private static void ueberschreiben(char[] feld) {
        if (feld != null) {
            Arrays.fill(feld, '\0');
        }
    }

    /** Nur die Art und der Zustand der Bearbeitung, nie ein Feldinhalt. */
    @Override
    public String toString() {
        return "TresorFormular[" + art + ", beschaeftigt=" + beschaeftigt + "]";
    }
}
