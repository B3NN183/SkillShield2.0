package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.ui.Minidokument;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.SwingAttrappen.TestZwischenablage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import javax.swing.JLabel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-stufe1 T-6: Die Ansicht einer Excel-Tabelle ohne Bildschirm (AK-7, AK-45, AK-76): der Bericht mit der
 * Zahl der ausgeblendeten Blaetter, Zeilen und Spalten und dem Satz zu den Zahlenzellen, die Statuszeile, die
 * Zeilen im Eingabefeld und die Meldung bei einer Tabelle mit Formeln. Der Auswahldialog ist eine Attrappe mit festen
 * Pfaden in {@code @TempDir}; es erscheint nie ein Dialog. Alle Werte sind erfunden.
 */
class DateiExcelAnsichtTest {

    @TempDir
    Path ordner;

    /** Dialoge mit festen Pfaden; zeigt nie etwas an. */
    private static final class Pfade implements Dialoge {
        final ArrayDeque<String> oeffnen = new ArrayDeque<>();

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return true;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public Optional<String> dateiZumOeffnen() {
            return Optional.ofNullable(oeffnen.poll());
        }

        @Override
        public Optional<String> dateiZumSpeichern(String vorschlag, Dateiformat format) {
            return Optional.empty();
        }

        @Override
        public void fehler(String text) {
            // Fehlertexte prueft die Sitzung selbst; hier genuegt, dass kein Dialog erscheint
        }
    }

    private static DateiStarter synchron() {
        return new DateiStarter() {
            @Override
            public void starte(Sitzung sitzung, DateiAuftrag auftrag) {
                try {
                    sitzung.dateiAbgeschlossen(auftrag, auftrag.ausfuehren()).ifPresent(f -> starte(sitzung, f));
                } catch (DateiAbgelehnt e) {
                    sitzung.dateiAbgelehnt(auftrag, e);
                }
            }
        };
    }

    private Sitzung sitzung;
    private HauptPanel panel;
    private final Pfade dialoge = new Pfade();

    private void aufbauen() {
        TestZwischenablage ablage = new TestZwischenablage();
        Object[] teile = edt(() -> {
            Sitzung s = new Sitzung(text -> {
                int i = text.indexOf("Server");
                return i < 0 ? List.of() : List.of(Finding.manual(FindingType.TEXT, "Server", i, i + 6));
            }, ablage, dialoge);
            HauptPanel p = new HauptPanel(s, ablage, dialoge, () -> { }, SwingAttrappen.synchron(), synchron());
            return new Object[] {s, p};
        });
        sitzung = (Sitzung) teile[0];
        panel = (HauptPanel) teile[1];
    }

    private void oeffnen(byte[] xlsx) throws IOException {
        Path datei = Files.write(ordner.resolve("a.xlsx"), xlsx);
        dialoge.oeffnen.add(datei.toString());
        edt(() -> panel.eingabeBereich().oeffnen().doClick());
    }

    @Test
    void derBerichtDerExcelTabelleNenntEigenschaftenAusgeblendetesUndDenZahlenSatz() throws IOException {
        aufbauen();

        oeffnen(Minidokument.xlsxMitAusgeblendetemBlatt("eins", "zwei"));

        edt(() -> {
            assertEquals("Datei geladen: Excel-Tabelle, 2 Einheiten",
                    ((JLabel) panel.komponente("statusMeldung")).getText());
            assertEquals("Format: Excel-Tabelle. Einheiten: 2. Eigenschaften, die beim Speichern entfernt werden: 0."
                    + " Ausgeblendet (wird mitgeprüft): 1 Blatt, 0 Zeilen, 0 Spalten. Zahlen-, Datums-, Wahrheits-"
                    + " und Fehlerzellen werden nicht geprüft.", panel.eingabeBereich().dateibericht().getText());
            assertEquals("eins\nzwei", panel.eingabeBereich().eingabe().getText());
            assertFalse(panel.eingabeBereich().eingabe().isEditable());
        });
    }

    @Test
    void einFundInEinerExcelTabelleHatKeinenZusatzNichtErsetzbar() throws IOException {
        aufbauen();
        oeffnen(Minidokument.xlsx("Server alpha", "Zelle"));
        edt(() -> panel.eingabeBereich().scannen().doClick());

        edt(() -> {
            assertEquals(1, panel.fundeBereich().tabelle().getRowCount());
            String typ = String.valueOf(panel.fundeBereich().tabelle().getValueAt(0, 1));
            assertFalse(typ.contains("nicht ersetzbar"), typ);
            assertTrue(panel.kiTextBereich().speichern().isEnabled());
        });
    }

    @Test
    void eineTabelleMitFormelnZeigtDieMeldungMitZahlUndWegUndLaedtNichts() throws IOException {
        aufbauen();

        oeffnen(Minidokument.xlsxMitFormel("Zelle"));

        edt(() -> {
            String meldung = ((JLabel) panel.komponente("statusMeldung")).getText();
            assertTrue(meldung.contains("Formeln (1 Stelle)") && meldung.contains("Als Werte einfügen"), meldung);
            assertEquals(Texte.ablehnung(new DateiAbgelehnt(de.skillshield.io.Ablehnung.NICHT_GEPRUEFT,
                    de.skillshield.io.Teilart.FORMELN, 1)), meldung);
            assertTrue(sitzung.geladeneDatei().isEmpty());
        });
    }
}
