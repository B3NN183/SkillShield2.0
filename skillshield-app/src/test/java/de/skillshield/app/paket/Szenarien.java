package de.skillshield.app.paket;

import de.skillshield.app.HeimSicherung;
import de.skillshield.app.paket.Bedienung.ProbeFehler;
import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.FundZeile;
import de.skillshield.ui.logik.ScanZustand;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.HauptPanel;
import de.skillshield.vault.TresorTestdaten;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPasswordField;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.MenuSelectionManager;
import javax.swing.text.JTextComponent;

/**
 * Die Szenarien der zweiten JVM (einsatzreife T-5, Plan Kap. 9; nur Testcode, steht in der {@code agent.jar}): Sie
 * laufen im Prozess des Programms auf einem eigenen Faden, bedienen das echte Fenster ueber {@link Bedienung} und
 * schreiben nur Schrittnamen in die Ergebnisdatei ({@link Protokoll}). Kein Schritt schreibt einen Wert, ein Passwort
 * oder einen Begriff in eine Meldung oder Datei; jeder Fehler nennt den Schrittnamen und einen festen Grund.
 *
 * <p>Ablauf: {@link #starten} (aus {@code ProbeAgent.premain}) legt einen Abschlusshaken, einen Wachfaden (Frist je
 * Szenario 5 Minuten) und den Faden des Szenarios an. Scheitert ein Schritt oder laeuft eine Frist ab, steht
 * {@code fehler <schritt>: <grund>} in der Ergebnisdatei und der Prozess endet mit Code 4; ein offenes Fenster oder
 * ein verwaister Prozess bleibt nicht zurueck. Am Ende jedes Szenarios steht "Beenden" mit der Antwort "Ja": Das
 * Programm beendet sich selbst; der Abschlusshaken schreibt dann {@code ok ende}, aber nur, wenn alle Schritte des
 * Szenarios ({@link Szenario#schritte()}) erledigt sind.
 *
 * <p>Ohne Bildschirm tut {@link #starten} nichts ausser der Zeile {@code nicht-geprueft szenario: kein Bildschirm}
 * (das Programm endet dann selbst mit Code 2): Ein Szenario mit Fenster ist ohne Bildschirm nie bestanden.
 *
 * <p>Einsatzreife T-6: Dazu kommen die Fehlerfaelle ({@code FEHLER_EINGABEN}, {@code PROFIL_FEHLER},
 * {@code TRESOR_BESCHAEDIGT}, {@code TRESOR_FEHLT}, AK-32) und die Ersatzpruefungen ({@code ERSATZ},
 * {@code ERSATZ_SKALIERT}, AK-33 bis AK-36, AK-44). Ein Schritt, den das Fenster nicht zulaesst (der Fokusrahmen und
 * die Alt-Kuerzel brauchen ein aktives Fenster), steht als {@code nicht-geprueft <schritt>: <Grund>} in der
 * Ergebnisdatei und gilt fuer die Vollstaendigkeit als erledigt, nie als bestanden.
 *
 * <p>Die Sitzung des Programms wird ueber das Feld {@code sitzung} des {@code HauptPanel} gelesen (Reflexion, nur im
 * Testcode; das Produkt bekommt dafuer nichts): Nur so sind Typ, Bereich, Konfidenz und Quelle der Funde zu
 * vergleichen. Alle anderen Eingaben gehen ueber Komponenten, Knoepfe und die Zwischenablage.
 */
final class Szenarien {

    /** Frist bis das Hauptfenster erscheint (Virenscanner und Windows koennen den ersten Start verzoegern, R-7). */
    static final Duration FRIST_START = Duration.ofSeconds(60);

    /** Frist je Szenario (Plan Kap. 9). */
    static final Duration FRIST_SZENARIO = Duration.ofMinutes(5);

    private static final String SENTINEL = "sentinel";
    private static final Set<String> STUFEN = Set.of("sicher", "wahrscheinlich", "fraglich");

    private final Szenario szenario;
    private final Path ergebnis;
    private final Path heim;
    private final Bedienung b;
    private final String ticket = ReferenzTicketStand.ticket();
    private final Set<String> erledigt = new HashSet<>();
    private final Set<String> nichtGeprueft = new HashSet<>();
    private volatile boolean beendenAngefordert;
    private final AtomicBoolean fehlerGemeldet = new AtomicBoolean();

    private JFrame fenster;
    private HauptPanel hauptPanel;
    private Sitzung sitzung;
    private JTextArea eingabe;
    private JTextArea antwort;
    private JTextArea ergebnisFeld;
    private JTable tabelle;
    private JList<?> nichtListe;
    private AbstractButton scannen;
    private AbstractButton alleAnwaehlen;
    private AbstractButton markieren;
    private AbstractButton begriffMerken;
    private AbstractButton fuerKiKopieren;
    private AbstractButton zurueckuebersetzen;
    private AbstractButton beendenKnopf;
    private AbstractButton tresorKnopf;
    private AbstractButton begriffeKnopf;
    private AbstractButton zuruecksetzenKnopf;
    /** Nur bei fehlerhaftem Profil vorhanden, sonst {@code null}. */
    private AbstractButton profilfehlerKnopf;
    private JTextComponent leerFunde;
    /** Umgestellt durch einsatzreife T-6: der Profilstatus ist ein umbrechender Text, kein JLabel mehr (Plan 1.7). */
    private JTextComponent statusProfil;
    private JLabel statusTresor;
    private JLabel statusMeldung;
    private JLabel statusZuordnung;

    /** {@code false}: Rueckfragen erscheinen nicht als Dialog (ein Test ohne Fenster antwortet in der Attrappe). */
    private final boolean rueckfragenAlsDialog;

    Szenarien(Auftrag auftrag, Bedienung bedienung) {
        this(auftrag, bedienung, true);
    }

    /**
     * @param rueckfragenAlsDialog {@code false} nur im Test ohne Fenster: Die Attrappe der Dialoge beantwortet jede
     *                             Rueckfrage mit "Ja", es gibt keinen Dialog, auf den gewartet werden kann
     */
    Szenarien(Auftrag auftrag, Bedienung bedienung, boolean rueckfragenAlsDialog) {
        this.szenario = auftrag.szenario();
        this.ergebnis = Path.of(auftrag.ergebnis());
        this.heim = Path.of(auftrag.heim());
        this.b = bedienung;
        this.rueckfragenAlsDialog = rueckfragenAlsDialog;
    }

    // ------------------------------------------------------------------ Einstieg

    /**
     * Startet das Szenario des Auftrags im laufenden Prozess (aus {@code premain}, nach der Sicherung des Heims).
     * Kehrt sofort zurueck; die Arbeit macht ein Daemon-Faden.
     */
    static void starten(Auftrag auftrag) throws IOException {
        Path datei = Path.of(auftrag.ergebnis());
        // Auch ohne Bildschirm erst bauen: Das laedt das Referenz-Ticket (Ressource der agent.jar) und scheitert
        // sichtbar, wenn es im Arbeitsordner der zweiten JVM nicht lesbar ist.
        Szenarien lauf = new Szenarien(auftrag, Bedienung.amSystem());
        if (GraphicsEnvironment.isHeadless()) {
            Protokoll.schreibe(datei, Protokoll.nichtGeprueft("szenario", "kein Bildschirm"));
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(lauf::abschluss, "probe-abschluss"));
        Thread arbeit = new Thread(lauf::lauf, "probe-szenario");
        arbeit.setDaemon(true);
        arbeit.start();
        Thread wache = new Thread(lauf::wache, "probe-wache");
        wache.setDaemon(true);
        wache.start();
    }

    private void wache() {
        try {
            Thread.sleep(FRIST_SZENARIO.toMillis());
        } catch (InterruptedException e) {
            return;
        }
        fehlschlag("szenario-frist", "Szenario braucht laenger als 5 Minuten");
    }

    /**
     * Wartet, bis das Programm seinen Start eingerichtet hat: {@code SkillShieldApp.starte} setzt den Standardhandler
     * fuer unbehandelte Ausnahmen, gleich nachdem es das Standardgebiet auf Deutsch gestellt hat. Vorher fasst der
     * Agent weder AWT noch Swing an, damit er die Einrichtung des Programms nicht beeinflusst.
     */
    private void warteAufStartDesProgramms() {
        long ende = System.nanoTime() + FRIST_START.toNanos();
        while (Thread.getDefaultUncaughtExceptionHandler() == null) {
            if (System.nanoTime() > ende) {
                throw new ProbeFehler("fenster-titel", "Programm richtet seinen Start nicht ein");
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new ProbeFehler("fenster-titel", "unterbrochen");
            }
        }
    }

    private void lauf() {
        try {
            warteAufStartDesProgramms();
            switch (szenario) {
                case HAUPTWEG -> hauptweg();
                case NEUSTART -> neustart();
                case OHNE_TRESOR_KNOPF -> ohneTresor(false);
                case OHNE_TRESOR_ESC -> ohneTresor(true);
                case BEISPIELPROFIL -> beispielprofil();
                case FEHLER_EINGABEN -> fehlerEingaben();
                case PROFIL_FEHLER -> profilFehler();
                case TRESOR_BESCHAEDIGT -> tresorBeschaedigt();
                case TRESOR_FEHLT -> tresorFehlt();
                case ERSATZ -> ersatz();
                case ERSATZ_SKALIERT -> ersatzSkaliert();
                default -> throw new ProbeFehler("szenario", "Szenario ohne Ablauf");
            }
            // Nach "Beenden" endet der Prozess von selbst; tut er es nicht, ist das ein Fehler.
            Thread.sleep(Bedienung.FRIST.toMillis());
            fehlschlag("beenden-angefordert", "Prozess endet nicht");
        } catch (ProbeFehler e) {
            fehlschlag(e.schritt(), e.grund());
        } catch (InterruptedException e) {
            fehlschlag("szenario", "unterbrochen");
        } catch (Throwable e) {
            fehlschlag("szenario", "Ausnahme " + e.getClass().getSimpleName());
        }
    }

    private void fehlschlag(String schritt, String grund) {
        if (fehlerGemeldet.compareAndSet(false, true)) {
            try {
                Protokoll.schreibe(ergebnis, Protokoll.fehler(schritt, grund));
            } catch (IOException | RuntimeException e) {
                // nichts mehr zu melden; der Rueckgabewert 4 zeigt den Fehler
            }
        }
        System.exit(HeimSicherung.CODE_FEHLER);
    }

    /** Abschlusshaken: {@code ok ende} nur nach "Beenden" ohne Fehler und mit allen Schritten des Szenarios. */
    void abschluss() {
        try {
            if (!beendenAngefordert || fehlerGemeldet.get()) {
                return;
            }
            // Umgestellt durch einsatzreife T-6: ein Schritt, der als nicht geprueft gemeldet ist, gilt als erledigt
            // (er steht als eigene Zeile in der Ergebnisdatei und ist nie "ok").
            Set<String> gemeldet = new HashSet<>(erledigt);
            gemeldet.addAll(nichtGeprueft);
            if (!gemeldet.containsAll(szenario.schritte())) {
                Protokoll.schreibe(ergebnis, Protokoll.fehler("vollstaendigkeit", "Schritte fehlen"));
                return;
            }
            Protokoll.schreibe(ergebnis, "ok ende");
        } catch (IOException | RuntimeException e) {
            // Prozessende laeuft schon; ohne die Zeile "ok ende" scheitert die Probe
        }
    }

    // ------------------------------------------------------------------ Hilfen

    private void schreibe(String zeile) {
        try {
            Protokoll.schreibe(ergebnis, zeile);
        } catch (IOException e) {
            throw new ProbeFehler("ergebnisdatei", "nicht schreibbar");
        }
    }

    /** Meldet einen Schritt als bestanden (nur Schritte, die das Szenario nennt). */
    void ok(String schritt) {
        if (!szenario.schritte().contains(schritt)) {
            throw new ProbeFehler("szenario", "Schritt nicht im Szenario: " + schritt);
        }
        erledigt.add(schritt);
        schreibe(Protokoll.ok(schritt));
    }

    /**
     * Meldet einen Schritt als nicht geprueft (einsatzreife T-6): feste Zeile mit festem Grund, nie "ok". Nur fuer
     * Schritte, die das Szenario nennt.
     */
    void nichtGeprueft(String schritt, String grund) {
        if (!szenario.schritte().contains(schritt)) {
            throw new ProbeFehler("szenario", "Schritt nicht im Szenario: " + schritt);
        }
        nichtGeprueft.add(schritt);
        schreibe(Protokoll.nichtGeprueft(schritt, grund));
    }

    /** Ein Mangel als fester Grund fuer die Ergebnisdatei: nur erlaubte Zeichen, hoechstens 110 Zeichen. */
    static String kurz(String mangel) {
        String sauber = mangel.replaceAll("[^A-Za-z0-9 .,:;()/_-]", "_");
        return sauber.length() > 110 ? sauber.substring(0, 110) : sauber;
    }

    private static void pruefe(String schritt, String grund, boolean bedingung) {
        if (!bedingung) {
            throw new ProbeFehler(schritt, grund);
        }
    }

    private static int zaehle(String text, String teil) {
        int zahl = 0;
        for (int i = text.indexOf(teil); i >= 0; i = text.indexOf(teil, i + 1)) {
            zahl++;
        }
        return zahl;
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    /** Die Sitzung des Programms (Reflexion auf das Feld {@code sitzung} des Hauptpanels; nur Testcode). */
    static Sitzung sitzungVon(HauptPanel panel) {
        try {
            Field feld = HauptPanel.class.getDeclaredField("sitzung");
            feld.setAccessible(true);
            return (Sitzung) feld.get(panel);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new ProbeFehler("fenster-titel", "Sitzung nicht lesbar");
        }
    }

    private <T extends java.awt.Component> T komponente(HauptPanel panel, String name, Class<T> typ) {
        return b.findeIn("fenster-titel", panel, name, typ);
    }

    /** Holt alle Komponenten des Hauptpanels, die die Szenarien bedienen (feste Namen der Oberflaeche). */
    void komponenten(HauptPanel panel) {
        sitzung = sitzungVon(panel);
        eingabe = komponente(panel, "eingabe", JTextArea.class);
        antwort = komponente(panel, "antwort", JTextArea.class);
        ergebnisFeld = komponente(panel, "ergebnis", JTextArea.class);
        tabelle = komponente(panel, "funde", JTable.class);
        nichtListe = komponente(panel, "nichtZurueckuebersetzt", JList.class);
        scannen = komponente(panel, "scannen", AbstractButton.class);
        alleAnwaehlen = komponente(panel, "alleAnwaehlen", AbstractButton.class);
        markieren = komponente(panel, "markieren", AbstractButton.class);
        begriffMerken = komponente(panel, "begriffMerken", AbstractButton.class);
        fuerKiKopieren = komponente(panel, "fuerKiKopieren", AbstractButton.class);
        zurueckuebersetzen = komponente(panel, "zurueckuebersetzen", AbstractButton.class);
        beendenKnopf = komponente(panel, "beenden", AbstractButton.class);
        tresorKnopf = komponente(panel, "tresor", AbstractButton.class);
        begriffeKnopf = komponente(panel, "begriffe", AbstractButton.class);
        zuruecksetzenKnopf = komponente(panel, "zuruecksetzen", AbstractButton.class);
        leerFunde = komponente(panel, "leerFunde", JTextComponent.class);
        profilfehlerKnopf = Bedienung.suche(panel, "profilfehler", AbstractButton.class);
        statusProfil = komponente(panel, "statusProfil", JTextComponent.class);
        statusTresor = komponente(panel, "statusTresor", JLabel.class);
        statusMeldung = komponente(panel, "statusMeldung", JLabel.class);
        statusZuordnung = komponente(panel, "statusZuordnung", JLabel.class);
        hauptPanel = panel;
    }

    /** Wartet auf das Hauptfenster, prueft den Titel und holt die Komponenten (Schritt {@code fenster-titel}). */
    private void fensterBereit() {
        fenster = b.hauptfenster("fenster-titel", "SkillShield", FRIST_START);
        String titel = b.edt("fenster-titel", () -> fenster.getTitle());
        pruefe("fenster-titel", "Titel weicht ab", "SkillShield".equals(titel));
        komponenten(b.findeIn("fenster-titel", fenster, "hauptPanel", HauptPanel.class));
        ok("fenster-titel");
    }

    String ki() {
        return b.edt("text-fuer-ki", () -> sitzung.textFuerKi());
    }

    private String text(JLabel etikett) {
        return b.edt("anzeige", () -> etikett.getText());
    }

    private String text(JTextComponent feld) {
        return b.edt("anzeige", () -> feld.getText());
    }

    private List<String> fundliste() {
        return b.edt("fundliste", () -> sitzung.zeilen().stream().map(z -> beschreibe(z.fund())).toList());
    }

    void vergleicheFundliste(String schritt, List<String> erwartet) {
        List<String> ist = fundliste();
        if (!ist.equals(erwartet)) {
            int i = 0;
            while (i < ist.size() && i < erwartet.size() && ist.get(i).equals(erwartet.get(i))) {
                i++;
            }
            throw new ProbeFehler(schritt, "Fundliste weicht ab, Zahl " + ist.size() + " statt " + erwartet.size()
                    + ", erste Abweichung bei " + i);
        }
    }

    private Path tresordatei() {
        return Probenumgebung.tresorordner(heim).resolve("skillshield-tresor.bin");
    }

    // ------------------------------------------------------------------ Bausteine der Bedienung

    /**
     * Start ohne Tresordatei (bedienung-aufraeumen T-2): Es erscheint kein Dialog, der Tresorstatus bleibt "Kein
     * Tresor eingerichtet". Die beiden Schritte des frueheren Startdialogs gelten damit als belegt.
     */
    private void keinDialogBeimStart(String schrittKnoepfe, String schrittWahl) {
        pruefe(schrittWahl, "Beim Start ist ein Dialog offen", !b.edt(schrittWahl,
                () -> java.util.Arrays.stream(java.awt.Window.getWindows())
                        .anyMatch(w -> w instanceof JDialog d && d.isShowing())));
        pruefe(schrittWahl, "Tresorstatus weicht ab", Texte.TRESOR_KEIN.equals(text(statusTresor)));
        if (szenario.schritte().contains(schrittKnoepfe)) {
            ok(schrittKnoepfe);
        }
        ok(schrittWahl);
    }

    /**
     * Der Startdialog, wenn "Ohne Tresor fortfahren" gewaehlt wird: Knoepfe pruefen, Knopf oder Esc, Dialog zu,
     * Tresorstatus "Ohne Tresor fortgefahren" (AK-29 (1), (7)).
     */
    private void startdialogOhneTresor(String dialogTitel, String hauptText, boolean esc, String schrittKnoepfe,
                                       String schrittWahl) {
        JDialog dialog = b.dialog(schrittKnoepfe, dialogTitel);
        AbstractButton haupt = b.findeIn(schrittKnoepfe, dialog, "tresorHauptKnopf", AbstractButton.class);
        AbstractButton gegen = b.findeIn(schrittKnoepfe, dialog, "tresorGegenKnopf", AbstractButton.class);
        pruefe(schrittKnoepfe, "Hauptknopf anders beschriftet",
                hauptText.equals(b.edt(schrittKnoepfe, () -> haupt.getText())));
        pruefe(schrittKnoepfe, "Gegenknopf anders beschriftet",
                "Ohne Tresor fortfahren".equals(b.edt(schrittKnoepfe, () -> gegen.getText())));
        if (szenario.schritte().contains(schrittKnoepfe)) {
            ok(schrittKnoepfe);
        }
        if (esc) {
            JComponent feld = b.findeIn(schrittWahl, dialog, "tresorFeld1", JComponent.class);
            b.taste(feld, KeyEvent.VK_ESCAPE, 0, (char) 27);
            if (!b.wartet(schrittWahl, () -> !dialog.isShowing(), Duration.ofSeconds(3))) {
                if (!b.ersatzwegErlaubt()) {
                    throw new ProbeFehler(schrittWahl, "Esc wirkt nicht");
                }
                // Ersatzweg (nur im Test ohne Fenster): die Aktion, die die Esc-Taste im Formular ausloest
                b.edt(schrittWahl, () -> {
                    JComponent formular = Bedienung.suche(dialog, "tresorFormular", JComponent.class);
                    Action aktion = formular == null ? null
                            : formular.getActionMap().get("skillshield-tresor-gegenwahl");
                    if (aktion == null) {
                        throw new ProbeFehler(schrittWahl, "Aktion der Esc-Taste fehlt");
                    }
                    aktion.actionPerformed(new ActionEvent(formular, ActionEvent.ACTION_PERFORMED, "esc"));
                });
            }
        } else {
            b.klick(schrittWahl, gegen);
        }
        b.warteBis(schrittWahl, "Startdialog bleibt offen", () -> !dialog.isShowing(), Bedienung.FRIST);
        b.warteBis(schrittWahl, "Tresorstatus nicht Ohne Tresor",
                () -> Texte.TRESOR_OHNE_FORTGEFAHREN.equals(statusTresor.getText()), Bedienung.FRIST);
        ok(schrittWahl);
    }

    /** Fuegt das Referenz-Ticket ein und prueft, dass das Feld zeichengleich ist (AK-22). */
    void ticketEinfuegen(String schritt) {
        textEinfuegen(schritt, ticket);
        pruefe(schritt, "Eingabetext nicht zeichengleich", ticket.equals(b.edt(schritt, () -> eingabe.getText())));
    }

    private void textEinfuegen(String schritt, String text) {
        b.einfuegen(schritt, eingabe, text);
    }

    /** "Scannen" (bei bestehender Zuordnung mit der Rueckfrage "Ja") und warten auf den neuen, gueltigen Scan. */
    void scanne(String schritt, boolean mitRueckfrage) {
        List<FundZeile> vorher = b.edt(schritt, () -> sitzung.zeilen());
        b.klick(schritt, scannen);
        if (mitRueckfrage && rueckfragenAlsDialog) {
            b.antworte(schritt, Texte.TITEL_RUECKFRAGE, Texte.JA);
        }
        b.warteBis(schritt, "Scan wird nicht gueltig",
                () -> sitzung.scanZustand() == ScanZustand.GUELTIG && sitzung.zeilen() != vorher, Bedienung.FRIST);
    }

    /**
     * "Fuer KI kopieren": die Zwischenablage ist vorher mit einem Merkwort belegt und danach genau der Text fuer die
     * KI; sie bietet nur Textarten an (AK-28). Liefert den Text fuer die KI.
     */
    private String kopiere(String schritt) {
        String erwartet = ki();
        b.zwischenablageSetzen(schritt, SENTINEL);
        b.klick(schritt, fuerKiKopieren);
        b.warteBis(schritt, "Zwischenablage nicht gleich dem Text fuer die KI",
                () -> b.zwischenablageText(schritt).filter(erwartet::equals).isPresent(), Bedienung.FRIST);
        List<DataFlavor> formate = b.zwischenablageFormate(schritt);
        pruefe(schritt, "Zwischenablage bietet keinen Text an", formate.contains(DataFlavor.stringFlavor));
        pruefe(schritt, "Zwischenablage bietet eine andere Datenart an", nurTextFormate(formate));
        return erwartet;
    }

    /**
     * Ob die Datenarten nur reiner Text sind: {@code stringFlavor} oder Text der Unterart {@code plain} (kein HTML,
     * kein RTF, keine Dateiliste, kein Bild) und {@code stringFlavor} dabei ist.
     */
    static boolean nurTextFormate(List<DataFlavor> formate) {
        return formate.contains(DataFlavor.stringFlavor) && formate.stream().allMatch(
                f -> f.equals(DataFlavor.stringFlavor) || (f.isFlavorTextType() && "plain".equals(f.getSubType())));
    }

    /** Fuer den Test des Abschlusses: "Beenden" wurde angefordert. */
    void beendenAngefordertSetzen() {
        beendenAngefordert = true;
    }

    /** Markiert die erste Fundstelle des Wertes im Eingabetext und fuegt sie als Fund hinzu (AK-25). */
    private void handmarkieren(String schritt, String wert) {
        String text = b.edt(schritt, () -> eingabe.getText());
        int von = text.indexOf(wert);
        pruefe(schritt, "Wert steht nicht im Eingabetext", von >= 0);
        int bis = von + wert.length();
        b.edt(schritt, () -> eingabe.select(von, bis));
        b.klick(schritt, markieren);
        b.warteBis(schritt, "Wert bleibt im Text fuer die KI", () -> !sitzung.textFuerKi().contains(wert),
                Bedienung.FRIST);
    }

    /** Markiert jeden Wert der Liste von Hand. */
    void handarbeit(String schritt, List<String> werte) {
        for (String wert : werte) {
            handmarkieren(schritt, wert);
        }
    }

    int pflichtwerteImKiText() {
        String ki = ki();
        return (int) ReferenzTicketStand.PFLICHT_SCHUTZ.stream().filter(ki::contains).count();
    }

    void keinPflichtwertImKiText(String schritt) {
        int zahl = pflichtwerteImKiText();
        pruefe(schritt, "Pflichtwerte im Text fuer die KI: " + zahl, zahl == 0);
        ok(schritt);
    }

    void fachbegriffeBleiben(String schritt) {
        String ki = ki();
        long fehlen = ReferenzTicketStand.FACHBEGRIFFE.stream().filter(w -> !ki.contains(w)).count();
        pruefe(schritt, "Fachbegriffe fehlen im Text fuer die KI: " + fehlen, fehlen == 0);
        ok(schritt);
    }

    /** Antwort einfuegen, zurueckuebersetzen und das Ergebnis pruefen (AK-28). */
    private void rueckuebersetze(String schritt, String antwortText, boolean ausZwischenablage,
                                 String erwartetesErgebnis) {
        if (ausZwischenablage) {
            b.einfuegenAusZwischenablage(schritt, antwort, antwortText);
        } else {
            b.einfuegen(schritt, antwort, antwortText);
        }
        b.klick(schritt, zurueckuebersetzen);
        b.warteBis(schritt, "Rueckuebersetzung weicht ab",
                () -> erwartetesErgebnis.equals(ergebnisFeld.getText()), Bedienung.FRIST);
    }

    private void beenden() {
        kopiere("beenden-angefordert");
        beendenAngefordert = true;
        ok("beenden-angefordert");
        b.klick("beenden-angefordert", beendenKnopf);
        b.antworte("beenden-angefordert", Texte.TITEL_RUECKFRAGE, Texte.JA);
    }

    // ------------------------------------------------------------------ Tresor-Dialoge

    private JDialog tresorMenue(String schritt, String handlung, String dialogTitel) {
        b.klick(schritt, tresorKnopf);
        AbstractButton eintrag = b.finde(schritt, "tresorHandlung" + handlung, AbstractButton.class);
        b.klick(schritt, eintrag);
        JDialog dialog = b.dialog(schritt, dialogTitel);
        // Das Menue bleibt nach dem Klick sonst offen; es wird erst jetzt geschlossen (der Klick ist durch).
        b.edt(schritt, () -> MenuSelectionManager.defaultManager().clearSelectedPath());
        return dialog;
    }

    /**
     * Das Passwort des Tresors in HAUPTWEG (Einrichten, 12 Zeichen) und NEUSTART (Entsperren): eine gemeinsame Quelle.
     * Das falsche Passwort ist {@code TresorTestdaten.passwortB()}.
     */
    static char[] tresorPasswort() {
        return TresorTestdaten.passwortMinimum();
    }

    private void passwortSetzen(String schritt, JDialog dialog, String feldName, char[] passwort) {
        JPasswordField feld = b.findeIn(schritt, dialog, feldName, JPasswordField.class);
        String text = new String(passwort);
        Arrays.fill(passwort, '\0');
        b.edt(schritt, () -> feld.setText(text));
    }

    // ------------------------------------------------------------------ HAUPTWEG

    private void hauptweg() {
        fensterBereit();
        keinDialogBeimStart("startdialog-knoepfe", "ohne-tresor-gewaehlt");
        b.warteBis("fokus-eingabefeld", "Eingabefeld hat nicht den Fokus",
                () -> fenster.getMostRecentFocusOwner() == eingabe, Bedienung.FRIST);
        ok("fokus-eingabefeld");

        ticketEinfuegen("einfuegen-zeichengleich");
        ok("einfuegen-zeichengleich");
        scanne("scan-fundliste", false);
        vergleicheFundliste("scan-fundliste", ReferenzTicketStand.OHNE_PROFIL);
        ok("scan-fundliste");
        pruefe("statuszeile-profil-tresor", "Profilstatus weicht ab", Texte.PROFIL_KEIN.equals(text(statusProfil)));
        pruefe("statuszeile-profil-tresor", "Tresorstatus weicht ab",
                Texte.TRESOR_KEIN.equals(text(statusTresor)));
        ok("statuszeile-profil-tresor");
        // ohne Tresordatei kein Anhang "Scan ohne eigene Begriffe." (A-1)
        pruefe("scan-meldung-ohne-begriffe", "Meldung hat den Hinweis",
                !text(statusMeldung).contains(Texte.SCAN_OHNE_BEGRIFFE));
        ok("scan-meldung-ohne-begriffe");

        tabelleBedienen();
        kopierenUndRueckuebersetzen();
        tresorEinrichten();
        begriffMerkenAblauf();
        neuerScanMitProgramm();
        markierungNachAenderung();

        handarbeit("handarbeit", ReferenzTicketStand.HANDARBEIT_OHNE_PROFIL);
        ok("handarbeit");
        manuellTyp();
        keinPflichtwertImKiText("kein-pflichtwert-im-ki-text");
        fachbegriffeBleiben("fachbegriffe-bleiben");
        zweitesVorkommen();

        List<String> werte = new ArrayList<>(ReferenzTicketStand.PFLICHT_SCHUTZ);
        werte.addAll(ReferenzTicketStand.GEMERKT);
        try {
            int treffer = Klartextsuche.treffer(tresordatei(), werte);
            pruefe("tresordatei-ohne-klartext", "Tresordatei enthaelt Klartext: " + treffer, treffer == 0);
        } catch (IOException e) {
            throw new ProbeFehler("tresordatei-ohne-klartext", "Tresordatei nicht lesbar");
        }
        ok("tresordatei-ohne-klartext");
        beenden();
    }

    /** Fund abwaehlen und anwaehlen, "Alle anwaehlen", Sicherheit als Wort (AK-24). */
    void tabelleBedienen() {
        String schritt = "abwaehlen-anwaehlen";
        List<FundZeile> zeilen = b.edt(schritt, () -> sitzung.zeilen());
        pruefe(schritt, "Zahl der Zeilen weicht ab", zeilen.size() == ReferenzTicketStand.OHNE_PROFIL.size()
                && b.edt(schritt, () -> tabelle.getRowCount()) == zeilen.size());
        String vorher = ki();
        // Die Platzhalter sind nach Position durchnummeriert: Wer einen Fund abwaehlt, verschiebt die Nummern aller
        // spaeteren. Darum wird der letzte Fund abgewaehlt (davor aendert sich nichts).
        int letzte = zeilen.size() - 1;
        FundZeile fund = zeilen.get(letzte);
        String platzhalter = fund.platzhalter();
        pruefe(schritt, "Platzhalter fehlt oder nicht eindeutig",
                platzhalter != null && zaehle(vorher, platzhalter) == 1);
        b.edt(schritt, () -> tabelle.setValueAt(Boolean.FALSE, letzte, 0));
        b.warteBis(schritt, "Fund bleibt angewaehlt", () -> !sitzung.zeilen().get(letzte).angewaehlt(),
                Bedienung.FRIST);
        String erwartet = vorher.replace(platzhalter, fund.fund().originalValue());
        pruefe(schritt, "Text nach dem Abwaehlen weicht ab", erwartet.equals(ki()));
        pruefe(schritt, "Platzhalterspalte nach dem Abwaehlen",
                Texte.NICHT_ERSETZT.equals(b.edt(schritt, () -> tabelle.getValueAt(letzte, 4))));
        b.edt(schritt, () -> tabelle.setValueAt(Boolean.TRUE, letzte, 0));
        b.warteBis(schritt, "Fund bleibt abgewaehlt", () -> sitzung.zeilen().get(letzte).angewaehlt(),
                Bedienung.FRIST);
        pruefe(schritt, "Text nach dem Anwaehlen weicht ab", vorher.equals(ki()));
        pruefe(schritt, "Platzhalterspalte nach dem Anwaehlen",
                platzhalter.equals(b.edt(schritt, () -> tabelle.getValueAt(letzte, 4))));
        ok(schritt);

        String alle = "alle-anwaehlen";
        b.edt(alle, () -> {
            tabelle.setValueAt(Boolean.FALSE, letzte, 0);
            tabelle.setValueAt(Boolean.FALSE, letzte - 1, 0);
        });
        b.warteBis(alle, "Funde bleiben angewaehlt",
                () -> !sitzung.zeilen().get(letzte).angewaehlt() && !sitzung.zeilen().get(letzte - 1).angewaehlt(),
                Bedienung.FRIST);
        b.klick(alle, alleAnwaehlen);
        b.warteBis(alle, "Nicht alle Funde angewaehlt",
                () -> sitzung.zeilen().stream().allMatch(FundZeile::angewaehlt), Bedienung.FRIST);
        pruefe(alle, "Text nach Alle anwaehlen weicht ab", vorher.equals(ki()));
        ok(alle);

        String stufe = "sicherheit-als-wort";
        int zahl = b.edt(stufe, () -> tabelle.getRowCount());
        for (int zeile = 0; zeile < zahl; zeile++) {
            int z = zeile;
            Object wert = b.edt(stufe, () -> tabelle.getValueAt(z, 3));
            pruefe(stufe, "Sicherheit ist kein Wort in Zeile " + z, wert instanceof String s && STUFEN.contains(s));
        }
        ok(stufe);
    }

    /** Kopieren (nur Text), Rueckuebersetzung zeichengleich, unbekannter Platzhalter (AK-28). */
    void kopierenUndRueckuebersetzen() {
        String kiText = kopiere("kopieren-nur-text");
        ok("kopieren-nur-text");
        // Der Text liegt dank "Fuer KI kopieren" in der Zwischenablage; er wird von dort als KI-Antwort eingefuegt.
        rueckuebersetze("rueckuebersetzung-zeichengleich", kiText, true, ticket);
        ok("rueckuebersetzung-zeichengleich");

        String unbekannt = "unbekannter-platzhalter";
        String marke = "[[HOST_99]]";
        rueckuebersetze(unbekannt, kiText + "\n" + marke, false, ticket + "\n" + marke);
        b.warteBis(unbekannt, "Liste Nicht zurueckuebersetzt weicht ab",
                () -> nichtListe.getModel().getSize() == 1
                        && String.valueOf(nichtListe.getModel().getElementAt(0)).startsWith(marke), Bedienung.FRIST);
        ok(unbekannt);
    }

    /** Tresor einrichten: 11 Zeichen werden abgelehnt, 12 angenommen; die Datei liegt im Probeheim (AK-29 (2), (3)). */
    private void tresorEinrichten() {
        String kurz = "tresor-einrichten-11-abgelehnt";
        JDialog dialog = tresorMenue(kurz, "EINRICHTEN", Texte.TRESOR_EINRICHTEN);
        passwortSetzen(kurz, dialog, "tresorFeld1", TresorTestdaten.passwortZuKurz());
        passwortSetzen(kurz, dialog, "tresorFeld2", TresorTestdaten.passwortZuKurz());
        AbstractButton haupt = b.findeIn(kurz, dialog, "tresorHauptKnopf", AbstractButton.class);
        JTextArea hinweis = b.findeIn(kurz, dialog, "tresorHinweis", JTextArea.class);
        b.warteBis(kurz, "Hinweis zu kurz fehlt", () -> Texte.PASSWORT_ZU_KURZ.equals(hinweis.getText()),
                Bedienung.FRIST);
        pruefe(kurz, "Einrichten ist bedienbar", !b.edt(kurz, () -> haupt.isEnabled()));
        pruefe(kurz, "Tresordatei entstanden", !Files.exists(tresordatei()));
        ok(kurz);

        String zwoelf = "tresor-einrichten-12";
        passwortSetzen(zwoelf, dialog, "tresorFeld1", tresorPasswort());
        passwortSetzen(zwoelf, dialog, "tresorFeld2", tresorPasswort());
        b.klick(zwoelf, haupt);
        b.warteBis(zwoelf, "Dialog bleibt offen", () -> !dialog.isShowing(), Bedienung.FRIST);
        b.warteBis(zwoelf, "Tresor nicht entsperrt", () -> Texte.TRESOR_ENTSPERRT.equals(statusTresor.getText()),
                Bedienung.FRIST);
        ok(zwoelf);
        pruefe("tresordatei-im-probeheim", "Tresordatei fehlt im Probeheim", Files.isRegularFile(tresordatei()));
        ok("tresordatei-im-probeheim");
    }

    /** "ArvisPro" merken (Art Programm): die Fundliste behaelt alle Funde (AK-30). */
    private void begriffMerkenAblauf() {
        String schritt = "begriff-merken";
        int von = ticket.indexOf("ArvisPro");
        pruefe(schritt, "Wort steht nicht im Ticket", von >= 0);
        int bis = von + "ArvisPro".length();
        b.edt(schritt, () -> eingabe.select(von, bis));
        b.klick(schritt, begriffMerken);
        JDialog dialog = b.dialog(schritt, Texte.TITEL_BEGRIFF_MERKEN);
        JList<?> arten = b.findeIn(schritt, dialog, "begriffMerkenArten", JList.class);
        AbstractButton merken = b.findeIn(schritt, dialog, "begriffMerkenHauptKnopf", AbstractButton.class);
        pruefe(schritt, "Art ist vorgewaehlt", b.edt(schritt, () -> arten.getSelectedIndex()) < 0);
        pruefe(schritt, "Merken ist ohne Wahl bedienbar", !b.edt(schritt, () -> merken.isEnabled()));
        b.edt(schritt, () -> {
            for (int i = 0; i < arten.getModel().getSize(); i++) {
                if (arten.getModel().getElementAt(i) instanceof Begriffsart a && "Programm".equals(a.anzeige())) {
                    arten.setSelectedIndex(i);
                    return;
                }
            }
            throw new ProbeFehler(schritt, "Art Programm fehlt");
        });
        b.klick(schritt, merken);
        b.warteBis(schritt, "Dialog bleibt offen", () -> !dialog.isShowing(), Bedienung.FRIST);
        b.warteBis(schritt, "Meldung Begriff gemerkt fehlt",
                () -> statusMeldung.getText().contains(Texte.BEGRIFF_GEMERKT), Bedienung.FRIST);
        ok(schritt);

        String nachher = "fundliste-nach-merken";
        List<String> ist = fundliste();
        pruefe(nachher, "Ein Fund der Fundliste fehlt oder hat sich geaendert",
                ist.containsAll(ReferenzTicketStand.OHNE_PROFIL));
        List<String> zusaetzlich = ist.stream().filter(s -> !ReferenzTicketStand.OHNE_PROFIL.contains(s)).toList();
        pruefe(nachher, "Zusaetzlicher Fund ist nicht manuell: " + zusaetzlich.size(),
                zusaetzlich.size() == 1 && zusaetzlich.get(0).startsWith("TEXT["));
        ok(nachher);
    }

    /** Neuer Scan nach dem Merken: PROGRAMM im Satz, im Pfad Teil des Pfad-Funds (AK-30). */
    private void neuerScanMitProgramm() {
        String schritt = "neuer-scan-mit-programm";
        scanne(schritt, true);
        vergleicheFundliste(schritt, ReferenzTicketStand.MIT_ARVISPRO);
        String ki = ki();
        pruefe(schritt, "Platzhalter fuer das Programm fehlt", ki.contains("[[PROGRAMM_"));
        pruefe(schritt, "Programmname steht noch im Text fuer die KI", !ki.contains("ArvisPro"));
        ok(schritt);
    }

    /** Aendert der Test den Text nach dem Scan, lehnt das Programm die Markierung ab und meldet es (AK-25). */
    private void markierungNachAenderung() {
        String schritt = "markierung-nach-aenderung-abgelehnt";
        int laenge = b.edt(schritt, () -> eingabe.getDocument().getLength());
        b.edt(schritt, () -> eingabe.append("x"));
        b.warteBis(schritt, "Meldung Text geaendert fehlt oder Markierung bedienbar",
                () -> Texte.NEUER_SCAN_NOETIG.equals(statusMeldung.getText()) && !markieren.isEnabled(),
                Bedienung.FRIST);
        b.edt(schritt, () -> eingabe.replaceRange("", laenge, laenge + 1));
        pruefe(schritt, "Eingabetext nicht wieder gleich", ticket.equals(b.edt(schritt, () -> eingabe.getText())));
        scanne(schritt, true);
        vergleicheFundliste(schritt, ReferenzTicketStand.MIT_ARVISPRO);
        ok(schritt);
    }

    private void manuellTyp() {
        String schritt = "manuell-typ";
        boolean manuell = b.edt(schritt, () -> {
            for (int zeile = 0; zeile < tabelle.getRowCount(); zeile++) {
                if ("Manuell".equals(tabelle.getValueAt(zeile, 1))) {
                    return Boolean.TRUE;
                }
            }
            return Boolean.FALSE;
        });
        pruefe(schritt, "Keine Zeile vom Typ Manuell", manuell);
        ok(schritt);
    }

    /** Name und Rufnummer stehen im Testtext ein zweites Mal; beide Stellen sind nach dem Markieren ersetzt (AK-25). */
    void zweitesVorkommen() {
        String schritt = "zweites-vorkommen";
        // Umgestellt durch personennamen-erkennung T-4 (Freigabepunkt 2): alte Quelle HANDARBEIT_MIT_PROFIL.get(0)
        // (der Name); er ist seit T-4 ein NAME-Fund und steht nicht mehr in der Handarbeitsliste. Der Ablauf und die
        // Aussage bleiben: das zweite Vorkommen ohne Ausloeser wird durch das Markieren mitgeschuetzt.
        String name = ReferenzTicketStand.PFLICHT_SCHUTZ.get(1);
        // Umgestellt durch telefonnummern-erkennung T-4 (Freigabe des Nutzers): alte Quelle
        // HANDARBEIT_MIT_PROFIL.get(1) (die Rufnummer); sie ist seit T-4 ein Fund und steht nicht mehr in der
        // Handarbeitsliste. Der Ablauf bleibt: das zweite Vorkommen ohne Stichwort wird durch das Markieren
        // mitgeschuetzt.
        String nummer = ReferenzTicketStand.PFLICHT_SCHUTZ.get(2);
        textEinfuegen(schritt, ticket + "\n" + name + "\n" + nummer + "\n");
        scanne(schritt, true);
        handmarkieren(schritt, name);
        handmarkieren(schritt, nummer);
        String ki = ki();
        pruefe(schritt, "Name oder Rufnummer steht noch im Text fuer die KI",
                !ki.contains(name) && !ki.contains(nummer));
        ok(schritt);
    }

    // ------------------------------------------------------------------ NEUSTART

    private void neustart() {
        fensterBereit();
        byte[] datei = tresordateiLesen("tresordatei-ohne-klartext");
        List<String> werte = new ArrayList<>(ReferenzTicketStand.PFLICHT_SCHUTZ);
        werte.addAll(ReferenzTicketStand.GEMERKT);
        int treffer = Klartextsuche.treffer(datei, werte);
        pruefe("tresordatei-ohne-klartext", "Tresordatei enthaelt Klartext: " + treffer, treffer == 0);
        ok("tresordatei-ohne-klartext");

        JDialog dialog = b.dialog("entsperren-dialog", Texte.TRESOR_ENTSPERREN_TITEL);
        AbstractButton haupt = b.findeIn("entsperren-dialog", dialog, "tresorHauptKnopf", AbstractButton.class);
        AbstractButton gegen = b.findeIn("entsperren-dialog", dialog, "tresorGegenKnopf", AbstractButton.class);
        pruefe("entsperren-dialog", "Hauptknopf anders beschriftet",
                "Entsperren".equals(b.edt("entsperren-dialog", () -> haupt.getText())));
        pruefe("entsperren-dialog", "Gegenknopf anders beschriftet",
                "Ohne Tresor fortfahren".equals(b.edt("entsperren-dialog", () -> gegen.getText())));
        ok("entsperren-dialog");

        String falsch = "falsches-passwort";
        passwortSetzen(falsch, dialog, "tresorFeld1", TresorTestdaten.passwortB());
        b.klick(falsch, haupt);
        JTextArea meldung = b.findeIn(falsch, dialog, "tresorMeldung", JTextArea.class);
        String erwartetMeldung = Texte.KENNZEICHEN_FEHLER + Texte.PASSWORT_FALSCH;
        b.warteBis(falsch, "Meldung Passwort falsch fehlt", () -> erwartetMeldung.equals(meldung.getText()),
                Bedienung.FRIST);
        pruefe(falsch, "Tresordatei hat sich geaendert", Arrays.equals(datei, tresordateiLesen(falsch)));
        JPasswordField feld = b.findeIn(falsch, dialog, "tresorFeld1", JPasswordField.class);
        pruefe(falsch, "Dialog ist nicht bedienbar", b.edt(falsch, () -> haupt.isEnabled() && feld.isEnabled()));
        ok(falsch);

        String richtig = "richtiges-passwort";
        passwortSetzen(richtig, dialog, "tresorFeld1", tresorPasswort());
        b.klick(richtig, haupt);
        b.warteBis(richtig, "Dialog bleibt offen", () -> !dialog.isShowing(), Bedienung.FRIST);
        b.warteBis(richtig, "Tresor nicht entsperrt", () -> Texte.TRESOR_ENTSPERRT.equals(statusTresor.getText()),
                Bedienung.FRIST);
        ok(richtig);

        String mit = "scan-mit-programm";
        ticketEinfuegen(mit);
        scanne(mit, false);
        vergleicheFundliste(mit, ReferenzTicketStand.MIT_ARVISPRO);
        pruefe(mit, "Platzhalter fuer das Programm fehlt", ki().contains("[[PROGRAMM_"));
        ok(mit);

        begriffeEntfernen();

        String ohne = "scan-ohne-programm";
        scanne(ohne, true);
        vergleicheFundliste(ohne, ReferenzTicketStand.OHNE_PROFIL);
        ok(ohne);
        beenden();
    }

    private byte[] tresordateiLesen(String schritt) {
        try {
            return Files.readAllBytes(tresordatei());
        } catch (IOException e) {
            throw new ProbeFehler(schritt, "Tresordatei nicht lesbar");
        }
    }

    /** "Eigene Begriffe ...": Entfernen mit der Vorgabe "Abbrechen", dann mit "Entfernen" (AK-30). */
    private void begriffeEntfernen() {
        String oeffnen = "begriffe-dialog";
        b.klick(oeffnen, begriffeKnopf);
        JDialog dialog = b.dialog(oeffnen, Texte.TITEL_BEGRIFFE);
        JList<?> liste = b.findeIn(oeffnen, dialog, "begriffeListe", JList.class);
        AbstractButton entfernen = b.findeIn(oeffnen, dialog, "begriffeEntfernen", AbstractButton.class);
        AbstractButton schliessen = b.findeIn(oeffnen, dialog, "begriffeSchliessen", AbstractButton.class);
        b.warteBis(oeffnen, "Liste hat nicht genau einen Begriff", () -> liste.getModel().getSize() == 1,
                Bedienung.FRIST);
        ok(oeffnen);

        String vorgabe = "entfernen-vorgabe-abbrechen";
        b.edt(vorgabe, () -> liste.setSelectedIndex(0));
        b.klick(vorgabe, entfernen);
        JDialog frage = b.dialog(vorgabe, Texte.TITEL_BEGRIFF_ENTFERNEN);
        JOptionPane tafel = b.edt(vorgabe, () -> Bedienung.sucheTyp(frage, JOptionPane.class));
        pruefe(vorgabe, "Rueckfrage hat keine Optionstafel", tafel != null);
        pruefe(vorgabe, "Vorgabe der Rueckfrage ist nicht Abbrechen",
                Texte.ABBRECHEN.equals(b.edt(vorgabe, () -> tafel.getInitialValue())));
        b.antworte(vorgabe, Texte.TITEL_BEGRIFF_ENTFERNEN, Texte.ABBRECHEN);
        int uebrig = b.edt(vorgabe, () -> liste.getModel().getSize());
        pruefe(vorgabe, "Begriff wurde trotz Abbrechen entfernt", uebrig == 1);
        ok(vorgabe);

        String weg = "entfernen";
        b.edt(weg, () -> liste.setSelectedIndex(0));
        b.klick(weg, entfernen);
        b.antworte(weg, Texte.TITEL_BEGRIFF_ENTFERNEN, Texte.ENTFERNEN);
        b.warteBis(weg, "Begriff bleibt in der Liste", () -> liste.getModel().getSize() == 0, Bedienung.FRIST);
        b.klick(weg, schliessen);
        b.warteBis(weg, "Dialog bleibt offen", () -> !dialog.isShowing(), Bedienung.FRIST);
        ok(weg);
    }

    // ------------------------------------------------------------------ weitere Starts ohne Tresor

    private void ohneTresor(boolean esc) {
        fensterBereit();
        byte[] vorher = tresordateiLesen("tresordatei-unveraendert");
        startdialogOhneTresor(Texte.TRESOR_ENTSPERREN_TITEL, "Entsperren", esc, "entsperren-dialog",
                "ohne-tresor-gewaehlt");
        String schritt = "scan-meldung-ohne-begriffe";
        ticketEinfuegen(schritt);
        scanne(schritt, false);
        pruefe(schritt, "Meldung ohne Hinweis", text(statusMeldung).contains(Texte.SCAN_OHNE_BEGRIFFE));
        vergleicheFundliste(schritt, ReferenzTicketStand.OHNE_PROFIL);
        ok(schritt);
        pruefe("tresordatei-unveraendert", "Tresordatei hat sich geaendert",
                Arrays.equals(vorher, tresordateiLesen("tresordatei-unveraendert")));
        ok("tresordatei-unveraendert");
        beenden();
    }

    // ------------------------------------------------------------------ BEISPIELPROFIL

    private void beispielprofil() {
        fensterBereit();
        keinDialogBeimStart("ohne-tresor-gewaehlt-knoepfe", "ohne-tresor-gewaehlt");
        String profil = "profil-geladen";
        String probe = Texte.profilGeladen("x", 1, "y");
        String anfang = probe.substring(0, probe.indexOf('x'));
        pruefe(profil, "Profilstatus zeigt kein geladenes Profil", text(statusProfil).startsWith(anfang));
        ok(profil);

        ticketEinfuegen("einfuegen-zeichengleich");
        ok("einfuegen-zeichengleich");
        scanne("scan-fundliste", false);
        vergleicheFundliste("scan-fundliste", ReferenzTicketStand.BEISPIELPROFIL);
        ok("scan-fundliste");
        handarbeit("handarbeit", ReferenzTicketStand.HANDARBEIT_MIT_PROFIL);
        ok("handarbeit");
        keinPflichtwertImKiText("kein-pflichtwert-im-ki-text");
        fachbegriffeBleiben("fachbegriffe-bleiben");
        String kiText = kopiere("rueckuebersetzung-zeichengleich");
        rueckuebersetze("rueckuebersetzung-zeichengleich", kiText, true, ticket);
        ok("rueckuebersetzung-zeichengleich");
        beenden();
    }

    // ================================================================== einsatzreife T-6: Hilfen

    private static final String KEIN_FUND_TEXT = "Guten Tag, das Wetter ist sch" + (char) 0xF6 + "n.";
    private static final String NUR_LEERRAUM = "   \n\t  \n ";
    private static final Duration FRIST_LANG = Duration.ofSeconds(25);
    private static final Duration FRIST_KUERZEL = Duration.ofSeconds(3);

    /** Ein Text genau dieser Laenge: Zeilen zu 1000 Zeichen aus Woertern und ein Rest (nie ein Wert des Tickets). */
    static String langerText(int laenge) {
        String zeile = "abcdefgh ".repeat(111) + "\n";
        StringBuilder text = new StringBuilder(laenge);
        while (text.length() + zeile.length() <= laenge) {
            text.append(zeile);
        }
        while (text.length() < laenge) {
            text.append('x');
        }
        return text.toString();
    }

    /** Leerraum zusammengezogen: Der Text eines Dialogs ist mit Zeilenumbruechen umbrochen, der feste Text nicht. */
    static String normal(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    /** Der Zustand der Ansicht, der sich durch eine abgebrochene Rueckfrage nicht aendern darf (nie ausgegeben). */
    private record Stand(String eingabe, String kiText, List<String> funde, String zuordnung, String ablage) {
        @Override
        public String toString() {
            return "Stand";
        }
    }

    private Stand stand(String schritt) {
        return new Stand(b.edt(schritt, () -> eingabe.getText()), ki(), fundliste(), text(statusZuordnung),
                b.zwischenablageText(schritt).orElse(null));
    }

    /** Das Fenster zeigt sich und bleibt bedienbar, und die Meldung enthaelt keinen Wert aus AK-26 (AK-32). */
    private void meldungSauber(String schritt, boolean scanBedienbar) {
        String meldung = b.edt(schritt, () -> statusMeldung.getText() + "\n" + statusZuordnung.getText());
        long treffer = ReferenzTicketStand.PFLICHT_SCHUTZ.stream().filter(meldung::contains).count();
        pruefe(schritt, "Werte in der Meldung: " + treffer, treffer == 0);
        // Ohne Fenster (nur im Test ohne Bildschirm, wo es keinen Rahmen gibt) gilt nur der Zustand der Bedienelemente.
        boolean bedienbar = b.edt(schritt, () -> (fenster == null || fenster.isShowing()) && eingabe.isEnabled()
                && (!scanBedienbar || scannen.isEnabled()));
        pruefe(schritt, "Fenster nicht bedienbar", bedienbar);
    }

    /** "Scannen" klicken und die Ablehnung mit dieser Meldung erwarten; Funde und Zuordnung bleiben gleich. */
    private void scanAbgelehnt(String schritt, String meldung) {
        String zuordnungVorher = text(statusZuordnung);
        List<String> fundeVorher = fundliste();
        b.klick(schritt, scannen);
        b.warteBis(schritt, "Meldung der Ablehnung fehlt", () -> meldung.equals(statusMeldung.getText()),
                Bedienung.FRIST);
        pruefe(schritt, "Fundliste hat sich geaendert", fundeVorher.equals(fundliste()));
        pruefe(schritt, "Zuordnung hat sich geaendert", zuordnungVorher.equals(text(statusZuordnung)));
        meldungSauber(schritt, true);
    }

    /**
     * Das Tresor-Formular (kein Tresor), seit bedienung-aufraeumen T-2 ueber das Menue des Knopfes "Tresor ..." statt
     * ueber einen Startdialog geoeffnet: einrichten mit 12 Zeichen, danach "Tresor entsperrt".
     */
    private void startdialogEinrichten(String schritt) {
        JDialog dialog = tresorMenue(schritt, "EINRICHTEN", Texte.TRESOR_EINRICHTEN);
        passwortSetzen(schritt, dialog, "tresorFeld1", tresorPasswort());
        passwortSetzen(schritt, dialog, "tresorFeld2", tresorPasswort());
        AbstractButton haupt = b.findeIn(schritt, dialog, "tresorHauptKnopf", AbstractButton.class);
        b.klick(schritt, haupt);
        b.warteBis(schritt, "Startdialog bleibt offen", () -> !dialog.isShowing(), Bedienung.FRIST);
        b.warteBis(schritt, "Tresor nicht entsperrt", () -> Texte.TRESOR_ENTSPERRT.equals(statusTresor.getText()),
                Bedienung.FRIST);
        pruefe(schritt, "Tresordatei fehlt im Probeheim", Files.isRegularFile(tresordatei()));
        ok(schritt);
    }

    /** Das Ticket einfuegen, scannen und die Fundliste ohne Profil und ohne Begriffe pruefen. */
    private void ticketScannen(String schritt) {
        ticketEinfuegen(schritt);
        scanne(schritt, false);
        vergleicheFundliste(schritt, ReferenzTicketStand.OHNE_PROFIL);
        ok(schritt);
    }

    /** Beenden ohne Zuordnung: keine Rueckfrage, der Prozess endet (der Abschlusshaken schreibt "ok ende"). */
    private void beendenOhneZuordnung() {
        beendenAngefordert = true;
        ok("beenden-angefordert");
        b.klick("beenden-angefordert", beendenKnopf);
    }

    /** Waehlt in "Begriff merken" die Art Programm und klickt "Merken". */
    private void artProgrammMerken(String schritt, JDialog dialog) {
        JList<?> arten = b.findeIn(schritt, dialog, "begriffMerkenArten", JList.class);
        AbstractButton merken = b.findeIn(schritt, dialog, "begriffMerkenHauptKnopf", AbstractButton.class);
        b.edt(schritt, () -> {
            for (int i = 0; i < arten.getModel().getSize(); i++) {
                if (arten.getModel().getElementAt(i) instanceof Begriffsart a && "Programm".equals(a.anzeige())) {
                    arten.setSelectedIndex(i);
                    return;
                }
            }
            throw new ProbeFehler(schritt, "Art Programm fehlt");
        });
        b.klick(schritt, merken);
    }

    // ================================================================== FEHLER_EINGABEN (AK-32 a bis f)

    private void fehlerEingaben() {
        fensterBereit();
        keinDialogBeimStart("startdialog-knoepfe", "ohne-tresor-gewaehlt");
        leereEingabe();
        textOhneFund();
        nurLeerraum();
        zuLang();
        scanNachZuLang();
        beendenAbbrechen();
        zuruecksetzenAbbrechen();
        zuruecksetzenEsc();
        beenden();
    }

    /** (a) Leere Eingabe: der Hinweis, dass nichts zu scannen ist; keine Zuordnung entsteht. */
    void leereEingabe() {
        String schritt = "leere-eingabe";
        pruefe(schritt, "Eingabefeld ist nicht leer", b.edt(schritt, () -> eingabe.getText().isEmpty()));
        scanAbgelehnt(schritt, Texte.TEXT_FEHLT);
        pruefe(schritt, "Zuordnung entstanden", Texte.KEINE_ZUORDNUNG.equals(text(statusZuordnung)));
        pruefe(schritt, "Scan ist nicht mehr im Ausgangszustand",
                b.edt(schritt, () -> sitzung.scanZustand() == ScanZustand.KEIN_SCAN));
        ok(schritt);
    }

    /** (d) Text ohne Fund: der Hinweis, dass keine Fundstelle erkannt wurde und das nicht "unbedenklich" heisst. */
    void textOhneFund() {
        String schritt = "text-ohne-fund";
        textEinfuegen(schritt, KEIN_FUND_TEXT);
        b.klick(schritt, scannen);
        b.warteBis(schritt, "Scan wird nicht gueltig", () -> sitzung.scanZustand() == ScanZustand.GUELTIG,
                Bedienung.FRIST);
        pruefe(schritt, "Fundliste ist nicht leer", fundliste().isEmpty());
        b.warteBis(schritt, "Hinweis ohne Fund fehlt", () -> Texte.LEER_NACH_SCAN.equals(leerFunde.getText())
                && leerFunde.isVisible(), Bedienung.FRIST);
        String nicht = "hei" + (char) 0xDF + "t nicht";
        pruefe(schritt, "Hinweis sagt nicht, dass es nicht unbedenklich heisst", text(leerFunde).contains(nicht));
        meldungSauber(schritt, true);
        ok(schritt);
    }

    /** (b) Nur Leerraum: wie (a), und die Zuordnung des vorigen Scans bleibt unveraendert. */
    void nurLeerraum() {
        String schritt = "nur-leerraum";
        textEinfuegen(schritt, NUR_LEERRAUM);
        b.warteBis(schritt, "Meldung Text geaendert fehlt", () -> Texte.NEUER_SCAN_NOETIG.equals(
                statusMeldung.getText()), Bedienung.FRIST);
        scanAbgelehnt(schritt, Texte.TEXT_FEHLT);
        ok(schritt);
    }

    /** (c) Eingabe ueber 1.000.000 Zeichen: Meldung, das Programm bleibt bedienbar. */
    void zuLang() {
        String schritt = "zu-lang";
        String lang = langerText(Sitzung.MAX_ZEICHEN + 1);
        // Im Programm braucht das Einfuegen von einer Million Zeichen mehr als die 3 Sekunden der Tasten; im Test ohne
        // Fenster wirkt die Taste nie, dort gilt gleich der Ersatzweg des Feldes.
        b.einfuegen(schritt, eingabe, lang, b.ersatzwegErlaubt() ? Duration.ofMillis(200) : FRIST_LANG);
        scanAbgelehnt(schritt, Texte.zuLang(Sitzung.MAX_ZEICHEN));
        ok(schritt);
    }

    /** (c) danach: ein kleiner Scan gelingt, die Fundliste ist die des Referenz-Tickets. */
    void scanNachZuLang() {
        String schritt = "scan-nach-zu-lang";
        ticketEinfuegen(schritt);
        scanne(schritt, false);
        vergleicheFundliste(schritt, ReferenzTicketStand.OHNE_PROFIL);
        meldungSauber(schritt, true);
        ok(schritt);
    }

    /** (e) Beenden mit "Abbrechen": Fenster, Zuordnung und Zwischenablage bleiben unveraendert. */
    private void beendenAbbrechen() {
        String schritt = "beenden-abbrechen";
        kopiere(schritt);
        Stand vorher = stand(schritt);
        b.klick(schritt, beendenKnopf);
        b.antworte(schritt, Texte.TITEL_RUECKFRAGE, Texte.ABBRECHEN);
        pruefe(schritt, "Fenster nicht mehr sichtbar", b.edt(schritt, () -> fenster.isShowing()));
        pruefe(schritt, "Ansicht oder Zwischenablage hat sich geaendert", vorher.equals(stand(schritt)));
        meldungSauber(schritt, true);
        ok(schritt);
    }

    /** (f) Zuruecksetzen mit "Abbrechen": nichts wird geloescht. */
    private void zuruecksetzenAbbrechen() {
        String schritt = "zuruecksetzen-abbrechen";
        Stand vorher = stand(schritt);
        b.klick(schritt, zuruecksetzenKnopf);
        b.antworte(schritt, Texte.TITEL_RUECKFRAGE, Texte.ABBRECHEN);
        pruefe(schritt, "Ansicht oder Zwischenablage hat sich geaendert", vorher.equals(stand(schritt)));
        meldungSauber(schritt, true);
        ok(schritt);
    }

    /** (f) Zuruecksetzen mit Esc: nichts wird geloescht. */
    private void zuruecksetzenEsc() {
        String schritt = "zuruecksetzen-esc";
        Stand vorher = stand(schritt);
        b.klick(schritt, zuruecksetzenKnopf);
        JDialog dialog = b.dialog(schritt, Texte.TITEL_RUECKFRAGE);
        AbstractButton abbrechen = b.edt(schritt, () -> Bedienung.knopfMitText(dialog, Texte.ABBRECHEN));
        pruefe(schritt, "Knopf im Dialog nicht gefunden", abbrechen != null);
        b.taste(abbrechen, KeyEvent.VK_ESCAPE, 0, (char) 27);
        pruefe(schritt, "Esc schliesst die Rueckfrage nicht", b.wartet(schritt, () -> !dialog.isShowing(),
                Duration.ofSeconds(3)));
        pruefe(schritt, "Ansicht oder Zwischenablage hat sich geaendert", vorher.equals(stand(schritt)));
        meldungSauber(schritt, true);
        ok(schritt);
    }

    // ================================================================== PROFIL_FEHLER (AK-32 g)

    private void profilFehler() {
        fensterBereit();
        keinDialogBeimStart("startdialog-knoepfe", "ohne-tresor-gewaehlt");
        ProfilZustand profil = Fehlerdaten.profilZustand();
        pruefe("profil-fehlerhaft", "Testprofil ist nicht fehlerhaft", profil.art() == ProfilZustand.Art.FEHLERHAFT);
        String liste = normal(Texte.profilFehlerliste(profil.fehler(), profil.weitereFehler()));

        String status = "profil-fehlerhaft";
        String erwartet = Texte.profilFehlerhaft(profil.fehler().size(), profil.weitereFehler());
        b.warteBis(status, "Profilstatus weicht ab", () -> erwartet.equals(statusProfil.getText()), Bedienung.FRIST);
        pruefe(status, "Knopf Profilfehler fehlt", profilfehlerKnopf != null && b.edt(status,
                () -> profilfehlerKnopf.isShowing()));
        ok(status);

        scanGesperrt();
        kuerzelProfilfehler();

        String schritt = "fehlerliste-ohne-inhalt";
        b.klick(schritt, profilfehlerKnopf);
        JDialog dialog = b.dialog(schritt, Texte.TITEL_PROFILFEHLER);
        JOptionPane tafel = b.edt(schritt, () -> Bedienung.sucheTyp(dialog, JOptionPane.class));
        pruefe(schritt, "Dialog hat keine Optionstafel", tafel != null);
        String angezeigt = normal(String.valueOf(b.edt(schritt, () -> tafel.getMessage())));
        pruefe(schritt, "Text der Fehlerliste weicht ab", liste.equals(angezeigt));
        pruefe(schritt, "Zeilennummer fehlt", angezeigt.contains("Zeile " + Fehlerdaten.FEHLERZEILE_NUMMER + ": "));
        pruefe(schritt, "Zeileninhalt in der Fehlerliste", !angezeigt.contains("wrot")
                && !angezeigt.contains(Fehlerdaten.FEHLERZEILE) && !angezeigt.contains("Zweitwort")
                && !angezeigt.contains("Beispielwort"));
        pruefe(schritt, "Vorgabe ist nicht Abbrechen", Texte.ABBRECHEN.equals(b.edt(schritt,
                () -> tafel.getInitialValue())));
        b.antworte(schritt, Texte.TITEL_PROFILFEHLER, Texte.ABBRECHEN);
        pruefe(schritt, "Profilstatus hat sich geaendert", erwartet.equals(text(statusProfil)));
        pruefe(schritt, "Scan nicht mehr gesperrt", !b.edt(schritt, () -> scannen.isEnabled()));
        ok(schritt);

        schritt = "ohne-profil-fortfahren";
        b.klick(schritt, profilfehlerKnopf);
        b.antworte(schritt, Texte.TITEL_PROFILFEHLER, Texte.OHNE_PROFIL_FORTFAHREN);
        b.warteBis(schritt, "Profilstatus nicht Ohne Profil fortgefahren",
                () -> Texte.PROFIL_OHNE_FORTGEFAHREN.equals(statusProfil.getText()), Bedienung.FRIST);
        b.warteBis(schritt, "Scan bleibt gesperrt", () -> scannen.isEnabled(), Bedienung.FRIST);
        pruefe(schritt, "Knopf Profilfehler noch sichtbar", !b.edt(schritt, () -> profilfehlerKnopf.isVisible()));
        ok(schritt);

        schritt = "scan-mit-hinweis";
        ticketEinfuegen(schritt);
        scanne(schritt, false);
        vergleicheFundliste(schritt, ReferenzTicketStand.OHNE_PROFIL);
        pruefe(schritt, "Profilstatus zeigt den Hinweis nicht",
                Texte.PROFIL_OHNE_FORTGEFAHREN.equals(text(statusProfil)));
        // ohne Tresordatei kein Anhang "Scan ohne eigene Begriffe." (A-1)
        pruefe(schritt, "Meldung hat den Hinweis", !text(statusMeldung).contains(Texte.SCAN_OHNE_BEGRIFFE));
        ok(schritt);
        beenden();
    }

    /** Bei fehlerhaftem Profil ist "Scannen" gesperrt: Schaltflaeche, Sperrgrund und das Kuerzel Strg+Enter. */
    private void scanGesperrt() {
        String schritt = "scan-gesperrt";
        pruefe(schritt, "Scannen ist nicht gesperrt", !b.edt(schritt, () -> scannen.isEnabled()));
        pruefe(schritt, "Sperrgrund weicht ab", Texte.PROFIL_GESPERRT.equals(b.edt(schritt,
                () -> scannen.getToolTipText())));
        ticketEinfuegen(schritt);
        String meldung = text(statusMeldung);
        b.taste(eingabe, KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK, '\n');
        b.wartet(schritt, () -> false, Duration.ofMillis(600));
        pruefe(schritt, "Strg+Enter hat gescannt", b.edt(schritt, () -> sitzung.scanZustand() == ScanZustand.KEIN_SCAN
                && sitzung.zeilen().isEmpty()) && meldung.equals(text(statusMeldung)));
        ok(schritt);
    }

    /** Alt+P oeffnet die Fehlerliste (AK-36), "Abbrechen" laesst alles. Ohne aktives Fenster: nicht geprueft. */
    private void kuerzelProfilfehler() {
        String schritt = "kuerzel-profilfehler";
        if (!b.fensterAktivieren(schritt, fenster)) {
            nichtGeprueft(schritt, "Fenster nicht aktiv");
            return;
        }
        List<String> struktur = b.edt(schritt, () -> Ersatzmessung.kuerzelStruktur(hauptPanel));
        pruefe(schritt, "Kuerzelstruktur: " + kurz(struktur.isEmpty() ? "" : struktur.get(0)), struktur.isEmpty());
        AtomicInteger zaehler = ausloeseZaehler(schritt, profilfehlerKnopf);
        b.edt(schritt, () -> eingabe.requestFocusInWindow());
        altDruecken(schritt, profilfehlerKnopf, zaehler, true);
        b.antworte(schritt, Texte.TITEL_PROFILFEHLER, Texte.ABBRECHEN);
        pruefe(schritt, "Scan nicht mehr gesperrt", !b.edt(schritt, () -> scannen.isEnabled()));
        ok(schritt);
    }

    // ================================================================== TRESOR_BESCHAEDIGT (AK-32 h)

    private void tresorBeschaedigt() {
        fensterBereit();
        byte[] vorher = tresordateiLesen("tresor-nicht-lesbar");
        String schritt = "tresor-nicht-lesbar";
        b.warteBis(schritt, "Tresorstatus weicht ab", () -> Texte.TRESOR_NICHT_LESBAR_STATUS.equals(
                statusTresor.getText()), Bedienung.FRIST);
        JDialog dialog = b.dialog(schritt, Texte.TRESOR_TITEL);
        JOptionPane tafel = b.edt(schritt, () -> Bedienung.sucheTyp(dialog, JOptionPane.class));
        pruefe(schritt, "Dialog hat keine Optionstafel", tafel != null);
        pruefe(schritt, "Meldung weicht ab", normal(Texte.TRESOR_NICHT_LESBAR).equals(normal(String.valueOf(
                b.edt(schritt, () -> tafel.getMessage())))));
        pruefe(schritt, "Vorgabe ist nicht Ohne Tresor fortfahren", Texte.OHNE_TRESOR_FORTFAHREN.equals(b.edt(
                schritt, () -> tafel.getInitialValue())));
        ok(schritt);

        schritt = "ohne-tresor-fortgefahren";
        b.antworte(schritt, Texte.TRESOR_TITEL, Texte.OHNE_TRESOR_FORTFAHREN);
        b.warteBis(schritt, "Tresorstatus nicht Ohne Tresor", () -> Texte.TRESOR_OHNE_FORTGEFAHREN.equals(
                statusTresor.getText()), Bedienung.FRIST);
        ok(schritt);

        schritt = "tresordatei-unveraendert";
        pruefe(schritt, "Tresordatei hat sich geaendert", Arrays.equals(vorher, tresordateiLesen(schritt)));
        ok(schritt);

        schritt = "scan-ohne-tresor";
        ticketEinfuegen(schritt);
        scanne(schritt, false);
        vergleicheFundliste(schritt, ReferenzTicketStand.OHNE_PROFIL);
        pruefe(schritt, "Meldung ohne Hinweis", text(statusMeldung).contains(Texte.SCAN_OHNE_BEGRIFFE));
        meldungSauber(schritt, true);
        ok(schritt);
        beenden();
    }

    // ================================================================== TRESOR_FEHLT (AK-32 i)

    private void tresorFehlt() {
        fensterBereit();
        startdialogEinrichten("tresor-eingerichtet");
        ticketScannen("scan-ticket");

        String schritt = "begriff-markiert";
        int von = ticket.indexOf("ArvisPro");
        pruefe(schritt, "Wort steht nicht im Ticket", von >= 0);
        int bis = von + "ArvisPro".length();
        b.edt(schritt, () -> eingabe.select(von, bis));
        pruefe(schritt, "Begriff merken ist nicht bedienbar", b.edt(schritt, () -> begriffMerken.isEnabled()));
        String kiVorher = ki();
        ok(schritt);

        schritt = "tresordatei-geloescht";
        try {
            Files.delete(tresordatei());
        } catch (IOException e) {
            throw new ProbeFehler(schritt, "Tresordatei nicht loeschbar");
        }
        pruefe(schritt, "Tresordatei besteht noch", !Files.exists(tresordatei()));
        ok(schritt);

        schritt = "begriff-merken-ohne-datei";
        b.klick(schritt, begriffMerken);
        JDialog dialog = b.dialog(schritt, Texte.TITEL_BEGRIFF_MERKEN);
        artProgrammMerken(schritt, dialog);
        b.antworte(schritt, Texte.TITEL_FEHLER, Texte.OK);
        String nichts = Texte.NICHTS_GEMERKT.strip();
        b.warteBis(schritt, "Meldung Nichts gemerkt fehlt", () -> statusMeldung.getText().contains(nichts),
                Bedienung.FRIST);
        pruefe(schritt, "Fenster nicht bedienbar", b.edt(schritt, () -> fenster.isShowing() && eingabe.isEnabled()));
        ok(schritt);

        schritt = "stelle-geschuetzt";
        List<String> ist = fundliste();
        List<String> zusaetzlich = ist.stream().filter(s -> !ReferenzTicketStand.OHNE_PROFIL.contains(s)).toList();
        pruefe(schritt, "Zusaetzlicher Fund ist nicht genau ein manueller: " + zusaetzlich.size(),
                ist.containsAll(ReferenzTicketStand.OHNE_PROFIL) && zusaetzlich.size() == 1
                        && zusaetzlich.get(0).startsWith("TEXT["));
        pruefe(schritt, "Die markierte Stelle steht noch im Text fuer die KI", !kiVorher.equals(ki()));
        // Schutz geht vor: Der markierte Wert steht nirgends mehr im Text fuer die KI (jedes Vorkommen ist geschuetzt).
        pruefe(schritt, "Der geschuetzte Wert steht noch im Text fuer die KI", !ki().contains("ArvisPro"));
        ok(schritt);

        schritt = "keine-datei-entstanden";
        pruefe(schritt, "Tresordatei ist wieder da", dateienImTresorordner(schritt) == 0);
        ok(schritt);
        beenden();
    }

    /** Die Zahl der Dateien im Tresorordner des Probeheims (0, wenn es ihn nicht gibt). */
    private long dateienImTresorordner(String schritt) {
        Path ordner = Probenumgebung.tresorordner(heim);
        if (!Files.exists(ordner)) {
            return 0;
        }
        try (Stream<Path> baum = Files.walk(ordner)) {
            return baum.filter(Files::isRegularFile).count();
        } catch (IOException e) {
            throw new ProbeFehler(schritt, "Tresorordner nicht lesbar");
        }
    }

    // ============================================================ ERSATZ, ERSATZ_SKALIERT (AK-33 bis AK-36, AK-44)

    private void ersatz() {
        fensterBereit();
        startdialogEinrichten("tresor-eingerichtet");
        ticketScannen("scan-ticket");
        kopierenUndRueckuebersetzen();
        fokusrahmen();
        statuszeileBreite("statuszeile-breite");
        hinweisBereich3("hinweis-bereich-3");
        begriffMerkenAblauf();
        rueckfrageLage("rueckfrage-lage-standard", false);
        rueckfrageLage("rueckfrage-lage-mindestgroesse", true);
        altKuerzel();
    }

    private void ersatzSkaliert() {
        fensterBereit();
        keinDialogBeimStart("startdialog-knoepfe", "ohne-tresor-gewaehlt");
        statuszeileBreite("statuszeile-breite");
        hinweisBereich3("hinweis-bereich-3");
        ticketScannen("scan-ticket");
        hinweisBereich3("hinweis-nach-scan");
        beenden();
    }

    /** Fuehrt die Pruefung bei der Mindestgroesse des Fensters aus und stellt die Groesse danach wieder her. */
    private <T> T beiMindestgroesse(String schritt, Supplier<T> messung) {
        Dimension vorher = b.edt(schritt, () -> fenster.getSize());
        try {
            return b.edt(schritt, () -> {
                fenster.setSize(HauptPanel.MINDESTGROESSE);
                fenster.validate();
                return messung.get();
            });
        } finally {
            b.edt(schritt, () -> {
                fenster.setSize(vorher);
                fenster.validate();
            });
        }
    }

    /** AK-34: Jeder Zustand der Statusleiste ist bei der Mindestgroesse des Fensters vollstaendig sichtbar. */
    private void statuszeileBreite(String schritt) {
        List<String> maengel = beiMindestgroesse(schritt, () -> Statuszeilenpruefung.pruefe(hauptPanel, () -> {
            fenster.validate();
        }));
        pruefe(schritt, "Statusleiste: " + maengel.size() + " Maengel, erster: "
                + kurz(maengel.isEmpty() ? "" : maengel.get(0)), maengel.isEmpty());
        ok(schritt);
    }

    /** AK-44: Der Hinweis in Bereich 3 ist sichtbar, vollstaendig, nicht fokussierbar und ohne Tab-Halt. */
    private void hinweisBereich3(String schritt) {
        JTextComponent hinweis = b.findeIn(schritt, hauptPanel, "hinweisVorKopieren", JTextComponent.class);
        List<String> maengel = beiMindestgroesse(schritt, () -> {
            List<String> m = new ArrayList<>(Statuszeilenpruefung.hinweisPruefen("hinweis", hinweis,
                    Texte.HINWEIS_VOR_KOPIEREN));
            if (!hinweis.isShowing()) {
                m.add("hinweis nicht sichtbar");
            }
            if (hinweis.isFocusable() || Ersatzmessung.tabFolge(hauptPanel).contains(hinweis)) {
                m.add("hinweis ist ein Tab-Halt");
            }
            if (!Texte.NAME_HINWEIS_VOR_KOPIEREN.equals(hinweis.getAccessibleContext().getAccessibleName())) {
                m.add("hinweis ohne zugaenglichen Namen");
            }
            fenster.validate();
            return m;
        });
        pruefe(schritt, "Hinweis: " + maengel.size() + " Maengel, erster: " + kurz(maengel.isEmpty() ? ""
                : maengel.get(0)), maengel.isEmpty());
        ok(schritt);
    }

    /**
     * AK-35: Fuer jedes bedienbare Element der Tab-Folge unterscheidet sich das gezeichnete Bild mit Fokus von dem ohne
     * Fokus im Randstreifen. Der Rahmen erscheint nur im aktiven Fenster; wird es nicht aktiv, ist der Schritt nicht
     * geprueft.
     */
    private void fokusrahmen() {
        String schritt = "fokusrahmen";
        if (!b.fensterAktivieren(schritt, fenster)) {
            nichtGeprueft(schritt, "Fenster nicht aktiv");
            return;
        }
        List<Component> folge = b.edt(schritt, () -> Ersatzmessung.tabFolge(hauptPanel).stream()
                .filter(c -> c.isEnabled() && c.isShowing() && c.isFocusable()).toList());
        pruefe(schritt, "Tab-Folge zu kurz: " + folge.size(), folge.size() >= 10);
        List<String> ohneRahmen = new ArrayList<>();
        for (int i = 0; i < folge.size(); i++) {
            Component element = folge.get(i);
            Component anderes = folge.get((i + 1) % folge.size());
            BufferedImage mit = fokusUndZeichne(schritt, element, element);
            BufferedImage ohne = fokusUndZeichne(schritt, anderes, element);
            if (mit == null || ohne == null) {
                nichtGeprueft(schritt, "Fokus nicht erhalten");
                return;
            }
            if (!Ersatzmessung.randUnterschied(mit, ohne)) {
                ohneRahmen.add(element.getName());
            }
        }
        b.edt(schritt, () -> eingabe.requestFocusInWindow());
        pruefe(schritt, "Elemente ohne Fokusrahmen: " + kurz(String.join(" ", ohneRahmen)), ohneRahmen.isEmpty());
        ok(schritt);
    }

    /** Holt den Fokus auf das Ziel und zeichnet das Bauteil; {@code null}, wenn der Fokus nicht ankommt. */
    private BufferedImage fokusUndZeichne(String schritt, Component fokusZiel, Component gezeichnet) {
        b.edt(schritt, () -> fokusZiel.requestFocusInWindow());
        boolean hat = b.wartet(schritt, () -> KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .getPermanentFocusOwner() == fokusZiel, Duration.ofSeconds(3));
        if (!hat) {
            return null;
        }
        return b.edt(schritt, () -> Ersatzmessung.zeichne(Ersatzmessung.rahmenZiel(gezeichnet)));
    }

    /**
     * AK-33: Die Rueckfrage zum Entfernen liegt vor dem Dialog "Eigene Begriffe", sichtbar, modal und im sichtbaren
     * Bildschirmbereich; der Dialog bleibt dahinter sichtbar. Bei Standardgroesse und bei Mindestgroesse des Dialogs.
     */
    private void rueckfrageLage(String schritt, boolean mindestgroesse) {
        b.klick(schritt, begriffeKnopf);
        JDialog dialog = b.dialog(schritt, Texte.TITEL_BEGRIFFE);
        JList<?> liste = b.findeIn(schritt, dialog, "begriffeListe", JList.class);
        AbstractButton entfernen = b.findeIn(schritt, dialog, "begriffeEntfernen", AbstractButton.class);
        b.warteBis(schritt, "Liste hat nicht genau einen Begriff", () -> liste.getModel().getSize() == 1,
                Bedienung.FRIST);
        if (mindestgroesse) {
            b.edt(schritt, () -> {
                dialog.setSize(dialog.getMinimumSize());
                dialog.validate();
            });
        }
        b.edt(schritt, () -> liste.setSelectedIndex(0));
        b.klick(schritt, entfernen);
        JDialog frage = b.dialog(schritt, Texte.TITEL_BEGRIFF_ENTFERNEN);
        List<String> maengel = b.edt(schritt, () -> Ersatzmessung.lageDerRueckfrage(frage.getBounds(),
                dialog.getBounds(), Ersatzmessung.sichtbarerBereich(frage), frage.isShowing(), frage.isModal(),
                frage.getOwner() == dialog, dialog.isShowing()));
        b.antworte(schritt, Texte.TITEL_BEGRIFF_ENTFERNEN, Texte.ABBRECHEN);
        b.warteBis(schritt, "Begriff wurde trotz Abbrechen entfernt", () -> liste.getModel().getSize() == 1,
                Bedienung.FRIST);
        AbstractButton schliessen = b.findeIn(schritt, dialog, "begriffeSchliessen", AbstractButton.class);
        b.klick(schritt, schliessen);
        b.warteBis(schritt, "Dialog bleibt offen", () -> !dialog.isShowing(), Bedienung.FRIST);
        pruefe(schritt, "Lage der Rueckfrage: " + kurz(maengel.isEmpty() ? "" : maengel.get(0)), maengel.isEmpty());
        ok(schritt);
    }

    private static final List<String> KUERZEL_NAMEN = List.of("scannen", "alleAnwaehlen", "markieren", "begriffMerken",
            "fuerKiKopieren", "zurueckuebersetzen", "ergebnisKopieren", "zuruecksetzen", "beenden", "tresor",
            "begriffe");

    private AtomicInteger ausloeseZaehler(String schritt, AbstractButton knopf) {
        AtomicInteger zaehler = new AtomicInteger();
        b.edt(schritt, () -> knopf.addActionListener(e -> zaehler.incrementAndGet()));
        return zaehler;
    }

    /** Sendet Alt+Kuerzel (als Ereignis, nie ueber Robot) an das Eingabefeld und wartet auf die Ausloesung. */
    private void altDruecken(String schritt, AbstractButton knopf, AtomicInteger zaehler, boolean warten) {
        int vorher = zaehler.get();
        int taste = b.edt(schritt, () -> knopf.getMnemonic());
        b.taste(eingabe, taste, InputEvent.ALT_DOWN_MASK, Character.toLowerCase((char) taste));
        if (warten) {
            b.warteBis(schritt, "Alt-Kuerzel loest nicht aus: " + knopf.getName(), () -> zaehler.get() > vorher,
                    FRIST_KUERZEL);
        }
    }

    /**
     * AK-36: Jede Schaltflaeche mit Alt-Kuerzel hat den Buchstaben in ihrer Beschriftung und einen gesetzten
     * Unterstreichungsindex (Struktur); Alt+Kuerzel loest sie aus (Ereignis). Handlungen mit Rueckfrage werden mit
     * "Abbrechen" beantwortet, ausser "Zuruecksetzen" ("Ja", damit am Ende keine Zuordnung mehr besteht); Alt+E
     * ("Beenden") kommt zuletzt und beendet das Programm. Ohne aktives Fenster ist das Ausloesen nicht geprueft.
     */
    private void altKuerzel() {
        String struktur = "alt-kuerzel-struktur";
        List<AbstractButton> knoepfe = b.edt(struktur, () -> Ersatzmessung.kuerzelKnoepfe(hauptPanel));
        List<String> maengel = b.edt(struktur, () -> Ersatzmessung.kuerzelStruktur(hauptPanel));
        Map<String, AbstractButton> nachName = new LinkedHashMap<>();
        for (AbstractButton knopf : knoepfe) {
            nachName.put(knopf.getName(), knopf);
        }
        pruefe(struktur, "Schaltflaeche ohne Kuerzel: " + KUERZEL_NAMEN.stream().filter(n -> !nachName.containsKey(n))
                .toList(), nachName.keySet().containsAll(KUERZEL_NAMEN));
        pruefe(struktur, "Kuerzel nicht eindeutig", knoepfe.stream().map(AbstractButton::getMnemonic).distinct()
                .count() == knoepfe.size());
        pruefe(struktur, "Kuerzelstruktur: " + kurz(maengel.isEmpty() ? "" : maengel.get(0)), maengel.isEmpty());
        ok(struktur);

        String schritt = "alt-kuerzel-ausloesen";
        if (!b.fensterAktivieren(schritt, fenster)) {
            nichtGeprueft(schritt, "Fenster nicht aktiv");
            beenden();
            return;
        }
        Map<String, AtomicInteger> zaehler = new LinkedHashMap<>();
        for (String name : KUERZEL_NAMEN) {
            zaehler.put(name, ausloeseZaehler(schritt, nachName.get(name)));
        }
        b.edt(schritt, () -> {
            eingabe.requestFocusInWindow();
            eingabe.select(0, 0);
        });
        alt(schritt, nachName, zaehler, "alleAnwaehlen");
        alt(schritt, nachName, zaehler, "markieren");
        alt(schritt, nachName, zaehler, "begriffMerken");
        alt(schritt, nachName, zaehler, "fuerKiKopieren");
        String kiText = ki();
        b.einfuegen(schritt, antwort, kiText);
        alt(schritt, nachName, zaehler, "zurueckuebersetzen");
        b.warteBis(schritt, "Rueckuebersetzung bleibt leer", () -> !ergebnisFeld.getText().isEmpty(),
                Bedienung.FRIST);
        alt(schritt, nachName, zaehler, "ergebnisKopieren");
        alt(schritt, nachName, zaehler, "scannen");
        b.antworte(schritt, Texte.TITEL_RUECKFRAGE, Texte.ABBRECHEN);
        alt(schritt, nachName, zaehler, "tresor");
        b.edt(schritt, () -> MenuSelectionManager.defaultManager().clearSelectedPath());
        alt(schritt, nachName, zaehler, "begriffe");
        b.antworte(schritt, Texte.TITEL_BEGRIFFE, Texte.SCHLIESSEN);
        alt(schritt, nachName, zaehler, "zuruecksetzen");
        b.antworte(schritt, Texte.TITEL_RUECKFRAGE, Texte.JA);
        b.warteBis(schritt, "Zuruecksetzen leert die Eingabe nicht", () -> eingabe.getText().isEmpty(),
                Bedienung.FRIST);
        ok(schritt);

        // Alt+E beendet das Programm; ohne Zuordnung gibt es keine Rueckfrage. Dass die Taste wirkt, zeigt das Ende des
        // Prozesses (sonst scheitert "beenden-angefordert" nach der Frist).
        beendenAngefordert = true;
        ok("beenden-angefordert");
        altDruecken("beenden-angefordert", nachName.get("beenden"), zaehler.get("beenden"), false);
    }

    private void alt(String schritt, Map<String, AbstractButton> knoepfe, Map<String, AtomicInteger> zaehler,
                     String name) {
        altDruecken(schritt, knoepfe.get(name), zaehler.get(name), true);
    }
}
