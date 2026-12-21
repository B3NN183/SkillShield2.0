package de.skillshield.ui.swing;

import de.skillshield.io.GeladeneDatei;
import de.skillshield.ui.logik.Bedienzustand;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.Texte;
import java.awt.BorderLayout;
import java.util.Optional;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Bereich 1 "Text eingeben": das Eingabefeld, "Scannen" und "Datei öffnen …". Jede Änderung des Dokuments (Tippen,
 * Einfügen, Löschen, programmatisches Setzen) meldet {@code eingabeGeaendert()} an die Sitzung (D-4, AK-12). Das Feld
 * ist während des Scans nicht bearbeitbar (D-11) und im Dateimodus schreibgeschützt (datei-import-stufe1 D-3); dann
 * zeigt es genau den dekodierten Text der geladenen Datei (D-18). Unter dem Feld stehen im Dateimodus das Anzeigefeld
 * mit dem Dateinamen (ohne Ordner), der Dateibericht und der Hinweis zum Format der Datei (bedienung-aufraeumen).
 *
 * <p>Die Ansicht hält keinen Verweis auf die geladene Datei: Sie merkt sich nur den Zählerstand
 * ({@code Sitzung.dateiStand()}), an dem sie erkennt, dass das Feld neu zu setzen ist (AK-6).
 */
final class EingabeBereich extends JPanel {

    private final Kontext kontext;
    private final TextBereich eingabe = new TextBereich("eingabe", 8);
    private final JButton scannen;
    private final JButton oeffnen;
    private final JLabel dateianzeige = Bausteine.etikett("", "dateianzeige");
    private final Hinweistext dateibericht;
    private final Hinweistext hinweisDateien;
    private long angezeigterStand;

    EingabeBereich(Kontext kontext, Runnable scannenAktion, Runnable oeffnenAktion) {
        super(new BorderLayout(0, 4));
        this.kontext = kontext;
        setName("bereich1");
        Bausteine.innenabstand(this);
        eingabe.getAccessibleContext().setAccessibleName(Texte.NAME_EINGABE);
        Textaktionen.installiere(eingabe, Textaktionen.Rolle.BEARBEITBAR, kontext);
        eingabe.aenderungenMelden(() -> kontext.sicher(kontext.sitzung::eingabeGeaendert));
        JLabel ueberschrift = Bausteine.etikett(Texte.BEREICH_1, "ueberschrift1");
        ueberschrift.setLabelFor(eingabe);
        scannen = Bausteine.knopf(Texte.SCANNEN, "scannen", scannenAktion);
        oeffnen = Bausteine.knopf(Texte.DATEI_OEFFNEN, "dateiOeffnen", oeffnenAktion);
        oeffnen.getAccessibleContext().setAccessibleName(Texte.NAME_DATEI_OEFFNEN);
        add(Bausteine.kopfzeile(ueberschrift, scannen, oeffnen), BorderLayout.NORTH);
        add(Bausteine.scroll(eingabe, "scrollEingabe"), BorderLayout.CENTER);

        dateianzeige.getAccessibleContext().setAccessibleName(Texte.NAME_DATEIANZEIGE);
        dateianzeige.setVisible(false);
        dateibericht = new Hinweistext("dateibericht", "", Texte.NAME_DATEIBERICHT, kontext, 1, 0);
        dateibericht.setVisible(false);
        hinweisDateien = new Hinweistext("hinweisDateien", "", Texte.NAME_HINWEIS_DATEIEN, kontext, 1, 0);
        hinweisDateien.setVisible(false);
        JPanel unten = new JPanel();
        unten.setName("untenEingabe");
        unten.setLayout(new BoxLayout(unten, BoxLayout.Y_AXIS));
        unten.add(dateianzeige);
        unten.add(dateibericht);
        unten.add(hinweisDateien);
        add(unten, BorderLayout.SOUTH);
    }

    TextBereich eingabe() {
        return eingabe;
    }

    JButton scannen() {
        return scannen;
    }

    JButton oeffnen() {
        return oeffnen;
    }

    JLabel dateianzeige() {
        return dateianzeige;
    }

    Hinweistext dateibericht() {
        return dateibericht;
    }

    void aktualisieren(Bedienzustand zustand) {
        eingabe.setEditable(zustand.istAktiv(Funktion.EINGABE_BEARBEITEN));
        scannen.setEnabled(zustand.istAktiv(Funktion.SCANNEN));
        Bausteine.sperrgrund(scannen, zustand, Funktion.SCANNEN);
        oeffnen.setEnabled(zustand.istAktiv(Funktion.DATEI_OEFFNEN));
        Bausteine.sperrgrund(oeffnen, zustand, Funktion.DATEI_OEFFNEN);
        dateiAnzeigen();
    }

    /** Setzt das Feld neu, wenn eine Datei geladen wurde, und zeigt Dateiname und Bericht nur im Dateimodus. */
    private void dateiAnzeigen() {
        long stand = kontext.sitzung.dateiStand();
        if (stand != angezeigterStand) {
            angezeigterStand = stand;
            Optional<GeladeneDatei> datei = kontext.sitzung.geladeneDatei();
            if (datei.isPresent()) {
                eingabe.textSetzen(datei.get().text());
                eingabe.setCaretPosition(0);
            }
        }
        Optional<String> name = kontext.sitzung.dateianzeige();
        dateianzeige.setText(name.orElse(""));
        dateianzeige.setVisible(name.isPresent());
        dateianzeige.getAccessibleContext().setAccessibleDescription(name.orElse(null));
        String bericht = kontext.sitzung.dateibericht().orElse("");
        if (!bericht.equals(dateibericht.getText())) {
            dateibericht.setText(bericht);
        }
        dateibericht.setVisible(!bericht.isEmpty());
        String hinweis = kontext.sitzung.dateihinweis().orElse("");
        if (!hinweis.equals(hinweisDateien.getText())) {
            hinweisDateien.setText(hinweis);
        }
        hinweisDateien.setVisible(!hinweis.isEmpty());
    }

    /** Verwirft den Text samt Zeichenpuffer (nach dem Zurücksetzen oder Beenden); die Sitzung ist dann schon leer. */
    void leeren() {
        eingabe.zuruecksetzen();
    }
}
