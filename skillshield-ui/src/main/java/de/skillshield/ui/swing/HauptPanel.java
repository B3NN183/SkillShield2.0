package de.skillshield.ui.swing;

import de.skillshield.ui.logik.Bedienzustand;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.Profilanzeige;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Statusleiste;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.logik.Zwischenablage;
import de.skillshield.vault.TresorHandlung;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;

/**
 * Hauptpanel der Oberfläche: die vier Bereiche (1 Eingabe, 2 Funde, 3 Text für die KI, 4 Rückübersetzung), die
 * Fußleiste mit "Zurücksetzen" und "Beenden" und die Statusleiste (links in drei Zeilen: der Profilstatus als
 * umbrechender Text, Tresorstatus mit dem Knopf "Tresor …" und seinem Menü, der Status der eigenen Begriffe mit
 * "Eigene Begriffe …"; Mitte Meldung, rechts Zuordnung; tresor-grundlage T-6, eigene-begriffe T-5, einsatzreife T-6).
 * Das Panel ist
 * eine dünne Ansicht: Jedes Ereignis geht an die {@link Sitzung}, und nach jeder Benachrichtigung der Sitzung
 * zeichnet {@link #aktualisieren()} den Zustand neu. Es erzeugt kein Fenster; ein {@code JFrame} und die
 * System-Zwischenablage kommen erst mit dem Startprogramm (T-8) und werden von außen hereingereicht.
 *
 * <p>Nur auf dem Ereignis-Thread benutzen. Der Scan läuft im Hintergrund ({@link ScanStarter}); alle Aufrufe der
 * Sitzung sind über {@link Kontext#sicher} abgesichert, eine Ausnahme erscheint als fester Text mit Klassennamen.
 */
public final class HauptPanel extends JPanel {

    /** Mindestgröße des Hauptfensters; das Layout überlappt auch bei dieser Größe nicht (AK-3). */
    public static final Dimension MINDESTGROESSE = new Dimension(900, 640);

    /**
     * Größte bevorzugte Breite des Profilstatus in Pixeln (einsatzreife T-6): so breit wie die Zeile der eigenen
     * Begriffe im längsten Zustand ("Eigene Begriffe werden nicht angewendet: …" mit Knopf, gemessen 494 Pixel).
     * Ein längerer Profilstatus bricht um; die Mitte der Statusleiste verliert dadurch nie mehr Platz als heute.
     */
    static final int PROFIL_HOECHSTBREITE = 480;

    private final Kontext kontext;
    private final Sitzung sitzung;
    private final ScanStarter starter;
    private final DateiStarter dateiStarter;
    private final Runnable beenden;
    private final EingabeBereich bereich1;
    private final FundeBereich bereich2;
    private final KiTextBereich bereich3;
    private final AntwortBereich bereich4;
    private final JButton zuruecksetzen;
    private final JButton beendenKnopf;
    private final JLabel statusMeldung = Bausteine.etikett(Texte.BEREIT, "statusMeldung");
    private final JLabel statusZuordnung = Bausteine.etikett(Texte.KEINE_ZUORDNUNG, "statusZuordnung");
    /**
     * Profilstatus (einsatzreife T-6): ein umbrechender Text in eigener Zeile (derselbe {@link Hinweistext} wie der
     * Hinweis in Bereich 3). Ein Profilname mit 60 breiten Zeichen passt auch allein in einer Zeile nicht neben die
     * Zuordnungsanzeige; er wird deshalb umbrochen, nie gekürzt.
     */
    private final Hinweistext statusProfil;
    private final JLabel statusTresor = Bausteine.etikett(Texte.TRESOR_KEIN, "statusTresor");
    /** "Tresor …": öffnet das Menü der Handlungen (Alt+O); in jedem Zustand bedienbar (tresor-grundlage T-6). */
    private final JButton tresorKnopf;
    /** Status der eigenen Begriffe (eigene-begriffe T-5): fester Text der Sitzung, nie ein Begriff. */
    private final JLabel statusBegriffe = Bausteine.etikett(Texte.begriffeAngewendet(0), "statusBegriffe");
    /** "Eigene Begriffe …": öffnet die Liste (Alt+G); gesperrt mit Sperrgrund, solange sie nicht angewendet werden. */
    private final JButton begriffeKnopf;
    /** "Profilfehler …": nur vorhanden, wenn das Profil beim Start fehlerhaft ist; sonst {@code null} (AK-8). */
    private final JButton profilfehler;
    /** Der Text, der zuletzt zum Scan angenommen wurde; nur gegen diesen Text passen die Fundpositionen. */
    private String gescannterText = "";

    /**
     * @param sitzung        Zustand und Regeln (dieselbe Instanz, die {@code zwischenablage} und {@code dialoge}
     *                       benutzt)
     * @param zwischenablage der Adapter, aus dem Einfügen liest
     * @param dialoge        Anzeige von Fehlern, die aus Aktionen der Oberfläche aufsteigen
     * @param beenden        wird bei "Beenden" gerufen; ruft {@code sitzung.beendenAnfordern()} und beendet das
     *                       Programm, wenn das {@code true} liefert (T-8)
     */
    public HauptPanel(Sitzung sitzung, Zwischenablage zwischenablage, Dialoge dialoge, Runnable beenden) {
        this(sitzung, zwischenablage, dialoge, beenden, null);
    }

    /** Wie der öffentliche Konstruktor, mit austauschbarem Scan-Starter ({@code null}: Hintergrund-Scan). */
    HauptPanel(Sitzung sitzung, Zwischenablage zwischenablage, Dialoge dialoge, Runnable beenden,
               ScanStarter scanStarter) {
        this(sitzung, zwischenablage, dialoge, beenden, scanStarter, null);
    }

    /** Wie oben, mit austauschbarem Starter für Dateiarbeit ({@code null}: Hintergrund). */
    HauptPanel(Sitzung sitzung, Zwischenablage zwischenablage, Dialoge dialoge, Runnable beenden,
               ScanStarter scanStarter, DateiStarter dateiStarter) {
        super(new BorderLayout(0, 4));
        this.sitzung = Objects.requireNonNull(sitzung, "sitzung");
        this.beenden = Objects.requireNonNull(beenden, "beenden");
        this.kontext = new Kontext(sitzung, zwischenablage, dialoge);
        this.statusProfil = new Hinweistext("statusProfil", Texte.PROFIL_KEIN, Texte.NAME_PROFILSTATUS, kontext, 1,
                PROFIL_HOECHSTBREITE);
        this.starter = scanStarter != null ? scanStarter : ScanStarter.imHintergrund(kontext::melden);
        this.dateiStarter = dateiStarter != null ? dateiStarter : DateiStarter.imHintergrund(kontext::melden);
        setName("hauptPanel");
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        setMinimumSize(MINDESTGROESSE);

        bereich1 = new EingabeBereich(kontext, this::scannen, this::dateiOeffnen);
        bereich2 = new FundeBereich(kontext, bereich1.eingabe(), this::alleAnwaehlen, this::markieren,
                this::begriffMerken);
        bereich3 = new KiTextBereich(kontext, this::fuerKiKopieren, this::dateiSpeichern);
        bereich4 = new AntwortBereich(kontext, this::zurueckuebersetzen, this::ergebnisKopieren,
                this::dateiZurueckuebersetzen);
        zuruecksetzen = Bausteine.knopf(Texte.ZURUECKSETZEN, "zuruecksetzen", this::zuruecksetzen);
        beendenKnopf = Bausteine.knopf(Texte.BEENDEN, "beenden", this::beenden);
        profilfehler = sitzung.profilFehlerhaft()
                ? Bausteine.knopf(Texte.PROFILFEHLER, "profilfehler", this::profilfehlerZeigen) : null;
        tresorKnopf = Bausteine.knopf(Texte.TRESOR_KNOPF, "tresor", this::tresorMenueOeffnen);
        begriffeKnopf = Bausteine.knopf(Texte.BEGRIFFE_KNOPF, "begriffe", this::begriffeVerwalten);

        JPanel raster = new JPanel(new GridLayout(2, 2, 8, 8));
        raster.setName("bereiche");
        raster.add(bereich1);
        raster.add(bereich2);
        raster.add(bereich3);
        raster.add(bereich4);
        JPanel fussleiste = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        fussleiste.setName("fussleiste");
        if (profilfehler != null) {
            fussleiste.add(profilfehler);
        }
        fussleiste.add(zuruecksetzen);
        fussleiste.add(beendenKnopf);
        JPanel status = new JPanel(new BorderLayout(8, 0));
        status.setName("statusleiste");
        status.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
        // Drei Zeilen (einsatzreife T-6): Profil (umbrechender Text über die ganze Breite des linken Teils), Tresor
        // mit Knopf, eigene Begriffe mit Knopf. Der Hinweis "werden nicht angewendet: <Grund>" ist lang und passt mit
        // dem Rest bei der Mindestgröße nicht in eine Zeile, ein langer Profilname erst recht nicht. Alle fünf Teile
        // bleiben Kinder von statusLinks, in der Reihenfolge Profil, Tresor, Tresorknopf, Begriffe, Begriffeknopf.
        JPanel statusLinks = new JPanel(new GridBagLayout());
        statusLinks.setName("statusLinks");
        GridBagConstraints profilZeile = new GridBagConstraints();
        profilZeile.gridy = 0;
        profilZeile.gridwidth = 2;
        profilZeile.weightx = 1;
        profilZeile.fill = GridBagConstraints.HORIZONTAL;
        profilZeile.anchor = GridBagConstraints.WEST;
        profilZeile.insets = new Insets(0, 0, 0, 8);
        statusLinks.add(statusProfil, profilZeile);
        statusZeile(statusLinks, 1, statusTresor, tresorKnopf);
        statusZeile(statusLinks, 2, statusBegriffe, begriffeKnopf);
        status.add(statusLinks, BorderLayout.WEST);
        status.add(statusMeldung, BorderLayout.CENTER);
        status.add(statusZuordnung, BorderLayout.EAST);
        JPanel unten = new JPanel(new BorderLayout(0, 2));
        unten.setName("unten");
        unten.add(fussleiste, BorderLayout.NORTH);
        unten.add(status, BorderLayout.SOUTH);
        add(raster, BorderLayout.CENTER);
        add(unten, BorderLayout.SOUTH);
        namenSetzen(fussleiste, status);
        statusLinks.getAccessibleContext().setAccessibleName(Texte.NAME_STATUS_LINKS);
        tastaturEinrichten();

        sitzung.beobachten(this::aktualisieren);
        aktualisieren();
    }

    /** Legt die Teile einer Zeile von {@code statusLinks} von links nach rechts ab (in der Reihenfolge der Kinder). */
    private static void statusZeile(JPanel flaeche, int zeile, JComponent... teile) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = zeile;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 0, 8);
        for (JComponent teil : teile) {
            flaeche.add(teil, c);
        }
    }

    /** Feste zugängliche Namen für Bereiche, Fußleiste und Statusleiste (AK-47). */
    private void namenSetzen(JPanel fussleiste, JPanel status) {
        bereich1.getAccessibleContext().setAccessibleName(Texte.BEREICH_1);
        bereich2.getAccessibleContext().setAccessibleName(Texte.BEREICH_2);
        bereich3.getAccessibleContext().setAccessibleName(Texte.BEREICH_3);
        bereich4.getAccessibleContext().setAccessibleName(Texte.BEREICH_4);
        fussleiste.getAccessibleContext().setAccessibleName(Texte.NAME_FUSSLEISTE);
        status.getAccessibleContext().setAccessibleName(Texte.NAME_STATUSLEISTE);
        statusMeldung.getAccessibleContext().setAccessibleName(Texte.NAME_STATUSMELDUNG);
        statusZuordnung.getAccessibleContext().setAccessibleName(Texte.NAME_ZUORDNUNGSANZEIGE);
        statusProfil.getAccessibleContext().setAccessibleName(Texte.NAME_PROFILSTATUS);
        statusTresor.getAccessibleContext().setAccessibleName(Texte.NAME_TRESORSTATUS);
        tresorKnopf.getAccessibleContext().setAccessibleName(Texte.NAME_TRESOR_KNOPF);
        statusBegriffe.getAccessibleContext().setAccessibleName(Texte.NAME_STATUS_BEGRIFFE);
        begriffeKnopf.getAccessibleContext().setAccessibleName(Texte.NAME_BEGRIFFE_KNOPF);
        if (profilfehler != null) {
            profilfehler.getAccessibleContext().setAccessibleName(Texte.NAME_PROFILFEHLER);
        }
    }

    /**
     * Tastenkürzel (D-14), Alt-Kürzel, Tab-Tasten und Tab-Reihenfolge (AK-45, AK-46). Die Kürzel rufen dieselben
     * Aktionsmethoden wie die Schaltflächen.
     */
    private void tastaturEinrichten() {
        // datei-import-stufe1 D-28: jeder Dateiknopf steht direkt hinter dem genannten Element; die bisherige
        // Reihenfolge bleibt als Teilfolge unverändert.
        List<JComponent> reihenfolge = new ArrayList<>(List.of(bereich1.eingabe(), bereich1.scannen(),
                bereich1.oeffnen(), bereich2.tabelle(), bereich2.alleAnwaehlen(), bereich2.markieren(),
                bereich2.begriffMerken(), bereich3.text(), bereich3.kopieren(), bereich3.speichern(),
                bereich4.antwort(), bereich4.zurueckuebersetzen(), bereich4.ergebnis(), bereich4.ergebnisKopieren(),
                bereich4.dateiZurueck(), bereich4.liste()));
        if (profilfehler != null) {
            reihenfolge.add(profilfehler);
        }
        reihenfolge.add(zuruecksetzen);
        reihenfolge.add(beendenKnopf);
        reihenfolge.add(tresorKnopf);
        reihenfolge.add(begriffeKnopf);
        Map<Tastatur.Kuerzel, Runnable> aktionen = new EnumMap<>(Tastatur.Kuerzel.class);
        aktionen.put(Tastatur.Kuerzel.SCANNEN, this::scannen);
        aktionen.put(Tastatur.Kuerzel.FUER_KI_KOPIEREN, this::fuerKiKopieren);
        aktionen.put(Tastatur.Kuerzel.ZURUECKUEBERSETZEN, this::zurueckuebersetzen);
        aktionen.put(Tastatur.Kuerzel.MARKIEREN, this::markieren);
        aktionen.put(Tastatur.Kuerzel.DATEI_OEFFNEN, this::dateiOeffnen);
        aktionen.put(Tastatur.Kuerzel.DATEI_SPEICHERN, this::dateiSpeichern);
        aktionen.put(Tastatur.Kuerzel.DATEI_ZURUECKUEBERSETZEN, this::dateiZurueckuebersetzen);
        Tastatur.kuerzelBinden(this, reihenfolge, aktionen, sitzung::bedienzustand);
        for (JComponent komponente : reihenfolge) {
            if (komponente instanceof TextBereich) {
                Tastatur.tabIstFokustaste(komponente, kontext);
            }
        }
        Tastatur.tabelleBelegen(bereich2.tabelle(), kontext);

        Tastatur.alt(bereich1.scannen(), 'S', "S");
        Tastatur.alt(bereich1.oeffnen(), 'D', "D");
        Tastatur.alt(bereich3.speichern(), 'H', "h");
        Tastatur.alt(bereich4.dateiZurueck(), 'U', "u");
        Tastatur.alt(bereich2.alleAnwaehlen(), 'A', "A");
        Tastatur.alt(bereich2.markieren(), 'M', "M");
        Tastatur.alt(bereich3.kopieren(), 'K', "KI");
        Tastatur.alt(bereich4.zurueckuebersetzen(), 'R', "r");
        Tastatur.alt(bereich4.ergebnisKopieren(), 'T', "Text");
        if (profilfehler != null) {
            Tastatur.alt(profilfehler, 'P', "P");
        }
        Tastatur.alt(zuruecksetzen, 'Z', "Z");
        Tastatur.alt(beendenKnopf, 'E', "e");
        Tastatur.alt(tresorKnopf, 'O', "o");
        Tastatur.alt(bereich2.begriffMerken(), 'B', "B");
        Tastatur.alt(begriffeKnopf, 'G', "g");
        for (int i = 1; i <= 4; i++) {
            Tastatur.alt((JLabel) komponente("ueberschrift" + i), (char) ('0' + i));
        }

        Fokusreihenfolge reihe = new Fokusreihenfolge(reihenfolge);
        setFocusCycleRoot(true);
        setFocusTraversalPolicy(reihe);
    }

    // ------------------------------------------------------------------ Aktionen (Schaltflächen, Kürzel)

    /** "Scannen": nimmt den Text des Eingabefeldes und startet den Hintergrund-Scan, wenn die Sitzung zustimmt. */
    void scannen() {
        kontext.sicher(() -> {
            String text = bereich1.eingabe().getText();
            Optional<ScanAuftrag> auftrag = sitzung.scanAnfordern(text);
            auftrag.ifPresent(a -> {
                gescannterText = text;
                starten(a);
            });
        });
    }

    private void starten(ScanAuftrag auftrag) {
        try {
            starter.starte(sitzung, auftrag);
        } catch (RuntimeException e) {
            sitzung.scanFehlgeschlagen(auftrag, e);
        }
    }

    /** "Alle anwählen". */
    void alleAnwaehlen() {
        kontext.sicher(sitzung::alleAnwaehlen);
    }

    /**
     * "Markierung als Fund hinzufügen": gibt die Grenzen der Auswahl im Eingabefeld an die Sitzung, aber nur, solange
     * das Feld genau den gescannten Text zeigt (sonst passen die Positionen nicht). Die Offsets sind die des
     * Dokuments, dessen Text auch gescannt wurde, auch bei Zeilenenden mit Wagenrücklauf.
     */
    void markieren() {
        kontext.sicher(() -> {
            TextBereich eingabe = bereich1.eingabe();
            if (!sitzung.bedienzustand().istAktiv(Funktion.MARKIERUNG_HINZUFUEGEN)
                    || !eingabe.getText().equals(gescannterText)) {
                return;
            }
            sitzung.markierungHinzufuegen(eingabe.getSelectionStart(), eingabe.getSelectionEnd());
        });
    }

    /**
     * "Begriff merken …" (Alt+B): gibt die Grenzen der Auswahl im Eingabefeld an die Sitzung, aber nur, solange die
     * Funktion aktiv ist und das Feld genau den gescannten Text zeigt (wie bei {@link #markieren()}). Den Dialog, die
     * Prüfung und das Schreiben übernimmt die Sitzung; hier liegt keine Logik der Begriffe.
     */
    void begriffMerken() {
        kontext.sicher(() -> {
            TextBereich eingabe = bereich1.eingabe();
            if (!sitzung.bedienzustand().istAktiv(Funktion.BEGRIFF_MERKEN)
                    || !eingabe.getText().equals(gescannterText)) {
                return;
            }
            sitzung.begriffMerken(eingabe.getSelectionStart(), eingabe.getSelectionEnd());
        });
    }

    /** "Eigene Begriffe …" (Alt+G): die Sitzung öffnet die Liste, wenn die Begriffe angewendet werden. */
    void begriffeVerwalten() {
        kontext.sicher(() -> {
            sitzung.begriffeVerwalten();
            begriffeKnopf.requestFocusInWindow();
        });
    }

    /** "Für KI kopieren". */
    void fuerKiKopieren() {
        kontext.sicher(sitzung::fuerKiKopieren);
    }

    /** "Zurückübersetzen" mit dem Text des Feldes "KI-Antwort". */
    void zurueckuebersetzen() {
        kontext.sicher(() -> sitzung.zurueckuebersetzen(bereich4.antwort().getText()));
    }

    /** "Rückübersetzten Text kopieren". */
    void ergebnisKopieren() {
        kontext.sicher(sitzung::ergebnisKopieren);
    }

    /** "Datei öffnen …" (Alt+D, Strg+O): Auswahl, Rückfrage und Laden im Hintergrund über die Sitzung. */
    void dateiOeffnen() {
        kontext.sicher(() -> sitzung.dateiOeffnenAnfordern(bereich1.eingabe().getText())
                .ifPresent(this::dateiStarten));
    }

    /** "Datei speichern …" (Alt+H, Strg+S): nur Bereich 3 des gültigen Scans, die Sitzung prüft alles. */
    void dateiSpeichern() {
        kontext.sicher(() -> sitzung.dateiSpeichernAnfordern().ifPresent(this::dateiStarten));
    }

    /** "Datei zurückübersetzen …" (Alt+U, Strg+Umschalt+D). */
    void dateiZurueckuebersetzen() {
        kontext.sicher(() -> sitzung.dateiZurueckuebersetzenAnfordern().ifPresent(this::dateiStarten));
    }

    private void dateiStarten(DateiAuftrag auftrag) {
        try {
            dateiStarter.starte(sitzung, auftrag);
        } catch (RuntimeException e) {
            sitzung.dateiFehlgeschlagen(auftrag, e);
        }
    }

    /**
     * "Profilfehler …": zeigt die Fehlerliste und fragt, ob ohne Profil fortgefahren wird. Nach "Ohne Profil
     * fortfahren" ist der Knopf ausgeblendet ({@link #aktualisieren()}) und der Fokus wandert ins Eingabefeld.
     */
    void profilfehlerZeigen() {
        kontext.sicher(() -> {
            sitzung.ohneProfilFortfahren();
            if (!sitzung.profilFehlerhaft()) {
                bereich1.eingabe().requestFocusInWindow();
            }
        });
    }

    /** "Zurücksetzen": nach der Zustimmung der Sitzung werden Eingabe und KI-Antwort verworfen. */
    void zuruecksetzen() {
        kontext.sicher(() -> {
            if (sitzung.zuruecksetzenAnfordern()) {
                felderVerwerfen();
            }
        });
    }

    /**
     * Verwirft allen Text der Felder Eingabe, KI-Antwort und Ergebnis samt Zeichenpuffer (neue Dokumente) und den
     * gemerkten gescannten Text. Ruft die Sitzung nicht. Das Zurücksetzen tut das selbst; das Startprogramm (T-8)
     * ruft es nach einem erfolgreichen {@code sitzung.beendenAnfordern()}, bevor der Prozess endet (die Bereiche 2
     * und 3 hat die Sitzung dann schon über ihre Benachrichtigung geleert).
     */
    public void felderVerwerfen() {
        bereich1.leeren();
        bereich4.leeren();
        bereich2.rendererZuruecksetzen();
        gescannterText = "";
    }

    /**
     * Setzt den Fokus auf das erste Element der Tab-Reihenfolge, das Eingabefeld (AK-45: ohne Maus beginnen). Das
     * Startprogramm (T-8) ruft das, sobald das Fenster sichtbar ist; vorher kann kein Fokus vergeben werden.
     */
    public void anfangsfokus() {
        bereich1.eingabe().requestFocusInWindow();
    }

    /** "Beenden": der Weg der Schaltfläche; die Logik und das eigentliche Beenden steckt im {@code Runnable}. */
    void beenden() {
        kontext.sicher(beenden);
    }

    // ------------------------------------------------------------------ Tresor (tresor-grundlage T-6)

    /**
     * Startdialog des Tresors (D-8): einrichten, entsperren oder "nicht lesbar", modal über dem Fenster. Das
     * Startprogramm (T-7) ruft das über {@code invokeLater}, nachdem das Fenster angezeigt ist. Danach liegt der Fokus
     * wieder im Eingabefeld.
     */
    public void tresorStart() {
        kontext.sicher(() -> {
            sitzung.tresorStart();
            sitzung.tresorGeaendert();
            anfangsfokus();
        });
    }

    /**
     * "Tresor …" (Knopf, Alt+O): prüft die Datei erneut (nur die Struktur, nie während einer Handlung) und zeigt das
     * Menü der erlaubten Handlungen über dem Knopf.
     */
    void tresorMenueOeffnen() {
        kontext.sicher(() -> {
            JPopupMenu menue = tresorMenueAktualisiert();
            menue.show(tresorKnopf, 0, -menue.getPreferredSize().height);
        });
    }

    /**
     * Der testbare Teil von {@link #tresorMenueOeffnen()} (ohne Anzeige): prüft die Datei erneut (nur die Struktur;
     * läuft eine Handlung, geschieht nichts), meldet die Änderung den Beobachtern und liefert das Menü der jetzt
     * erlaubten Handlungen (Plan 1.4, AK-8).
     */
    JPopupMenu tresorMenueAktualisiert() {
        sitzung.tresorbedienung().aktualisieren();
        sitzung.tresorGeaendert();
        return tresorMenue();
    }

    /**
     * Das Menü der Handlungen, die der Zustand der Tresordatei jetzt erlaubt, in fester Reihenfolge (Einrichten,
     * Entsperren, Passwort ändern, Zurücksetzen). Ein Eintrag ruft die Handlung über die Sitzung (Dialog) und gibt
     * den Fokus danach an den Knopf zurück. Es wird nichts angezeigt; die Anzeige braucht einen Bildschirm.
     */
    JPopupMenu tresorMenue() {
        JPopupMenu menue = new JPopupMenu();
        menue.setName("tresorMenue");
        menue.getAccessibleContext().setAccessibleName(Texte.NAME_TRESOR_MENUE);
        for (TresorHandlung handlung : sitzung.tresorbedienung().handlungen()) {
            JMenuItem eintrag = Bausteine.menueeintrag(Tresorbedienung.menuetext(handlung));
            eintrag.setName("tresorHandlung" + handlung.name());
            eintrag.getAccessibleContext().setAccessibleName(Tresorbedienung.menuetext(handlung));
            eintrag.addActionListener(e -> kontext.sicher(() -> {
                sitzung.tresorHandlungAnfordern(handlung);
                // eigene-begriffe T-5: nach jeder Tresor-Handlung liest die Sitzung die Begriffe neu
                sitzung.tresorGeaendert();
                tresorKnopf.requestFocusInWindow();
            }));
            menue.add(eintrag);
        }
        return menue;
    }

    // ------------------------------------------------------------------ Anzeige

    /** Zeichnet den Zustand der Sitzung neu; wird nach jeder Zustandsänderung der Sitzung gerufen. */
    private void aktualisieren() {
        Bedienzustand zustand = sitzung.bedienzustand();
        Statusleiste leiste = sitzung.statusleiste();
        bereich1.aktualisieren(zustand);
        bereich2.aktualisieren(zustand);
        bereich3.aktualisieren(zustand);
        bereich4.aktualisieren(zustand);
        zuruecksetzen.setEnabled(zustand.istAktiv(Funktion.ZURUECKSETZEN));
        Bausteine.sperrgrund(zuruecksetzen, zustand, Funktion.ZURUECKSETZEN);
        beendenKnopf.setEnabled(zustand.istAktiv(Funktion.BEENDEN));
        Bausteine.sperrgrund(beendenKnopf, zustand, Funktion.BEENDEN);
        statusMeldung.setText(leiste.meldung());
        statusZuordnung.setText(leiste.zuordnung());
        Profilanzeige profil = sitzung.profilanzeige();
        String kurzinfo = profil.kurzinfo().isEmpty() ? null : profil.kurzinfo();
        begriffeKnopf.setEnabled(zustand.istAktiv(Funktion.BEGRIFFE_VERWALTEN));
        Bausteine.sperrgrund(begriffeKnopf, zustand, Funktion.BEGRIFFE_VERWALTEN);
        statusBegriffe.setText(sitzung.begriffeanzeige());
        statusTresor.setText(sitzung.tresorbedienung().statustext());
        if (!profil.text().equals(statusProfil.getText())) {
            statusProfil.setText(profil.text());
        }
        statusProfil.setToolTipText(kurzinfo);
        statusProfil.getAccessibleContext().setAccessibleDescription(kurzinfo);
        if (profilfehler != null) {
            profilfehler.setVisible(sitzung.profilFehlerhaft());
        }
    }

    // ------------------------------------------------------------------ Zugriff für Tests und Tastatur

    EingabeBereich eingabeBereich() {
        return bereich1;
    }

    FundeBereich fundeBereich() {
        return bereich2;
    }

    KiTextBereich kiTextBereich() {
        return bereich3;
    }

    AntwortBereich antwortBereich() {
        return bereich4;
    }

    /** Der Knopf "Profilfehler …"; {@code null}, wenn das Profil beim Start nicht fehlerhaft war. */
    JButton profilfehlerKnopf() {
        return profilfehler;
    }

    Hinweistext profilStatusEtikett() {
        return statusProfil;
    }

    JButton zuruecksetzenKnopf() {
        return zuruecksetzen;
    }

    JButton beendenKnopf() {
        return beendenKnopf;
    }

    /** Der Knopf "Tresor …" in der Statuszeile. */
    JButton tresorKnopf() {
        return tresorKnopf;
    }

    JLabel tresorStatusEtikett() {
        return statusTresor;
    }

    /** Das Etikett der Statuszeile zu den eigenen Begriffen. */
    JLabel begriffeStatusEtikett() {
        return statusBegriffe;
    }

    /** Der Knopf "Eigene Begriffe …" in der Statuszeile. */
    JButton begriffeKnopf() {
        return begriffeKnopf;
    }

    /** Sucht eine Komponente anhand ihres Namens im ganzen Baum; {@code null}, wenn es keine gibt. */
    Component komponente(String name) {
        return suche(this, name);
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

    /** Nur Zustand, nie Text. */
    @Override
    public String toString() {
        return "HauptPanel[" + sitzung + "]";
    }
}
