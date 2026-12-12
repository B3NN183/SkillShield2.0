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
import de.skillshield.ui.logik.Funktion;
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
 * datei-import-stufe1 T-5: Die Ansicht einer Word-Datei ohne Bildschirm (AK-7, AK-36, AK-38, AK-76): der Bericht, die
 * Kennzeichnung eines Fundes an nicht ersetzbarer Stelle in der Typspalte der Fundtabelle und die gesperrte Funktion
 * "Datei speichern". Der Auswahldialog ist eine Attrappe mit festen Pfaden in {@code @TempDir}; es erscheint nie ein
 * Dialog. Alle Werte sind erfunden.
 */
class DateiOfficeAnsichtTest {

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
                int i = text.indexOf("ab\tcd");
                return i < 0 ? List.of() : List.of(Finding.manual(FindingType.TEXT, "ab\tcd", i, i + 5));
            }, ablage, dialoge);
            HauptPanel p = new HauptPanel(s, ablage, dialoge, () -> { }, SwingAttrappen.synchron(), synchron());
            return new Object[] {s, p};
        });
        sitzung = (Sitzung) teile[0];
        panel = (HauptPanel) teile[1];
    }

    private void oeffnen(byte[] docx) throws IOException {
        Path datei = Files.write(ordner.resolve("a.docx"), docx);
        dialoge.oeffnen.add(datei.toString());
        edt(() -> panel.eingabeBereich().oeffnen().doClick());
    }

    @Test
    void derBerichtDerWordDateiNenntDieEigenschaftenUndDieStatuszeileFormatUndEinheiten() throws IOException {
        aufbauen();

        oeffnen(Minidokument.docxMitAutor("autor-sicht", "eins", "zwei"));

        edt(() -> {
            assertEquals("Datei geladen: Word-Dokument, 2 Einheiten",
                    ((JLabel) panel.komponente("statusMeldung")).getText());
            assertEquals("Format: Word-Dokument. Einheiten: 2. Eigenschaften, die beim Speichern entfernt werden: 1.",
                    panel.eingabeBereich().dateibericht().getText());
            assertEquals("eins\nzwei", panel.eingabeBereich().eingabe().getText());
            assertFalse(panel.eingabeBereich().eingabe().isEditable());
        });
    }

    @Test
    void einFundAnNichtErsetzbarerStelleIstInDerTypspalteGekennzeichnetUndDasSpeichernGesperrt() throws IOException {
        aufbauen();
        oeffnen(Minidokument.docxMitTabulator("ab", "cd"));
        edt(() -> panel.eingabeBereich().scannen().doClick());

        edt(() -> {
            var tabelle = panel.fundeBereich().tabelle();
            assertEquals(1, tabelle.getRowCount());
            String typ = String.valueOf(tabelle.getValueAt(0, 1));
            assertTrue(typ.endsWith(Texte.NICHT_ERSETZBAR_ZUSATZ), typ);
            assertFalse(panel.kiTextBereich().speichern().isEnabled());
            assertEquals(sitzung.bedienzustand().sperrgrund().get(Funktion.DATEI_SPEICHERN),
                    panel.kiTextBereich().speichern().getToolTipText());
            assertTrue(panel.kiTextBereich().speichern().getToolTipText().contains("nicht ersetzbar"));
        });

        sitzung.anwaehlen(0, false);

        edt(() -> {
            assertTrue(panel.kiTextBereich().speichern().isEnabled());
            assertFalse(String.valueOf(panel.fundeBereich().tabelle().getValueAt(0, 1)).isEmpty());
        });
    }

    @Test
    void einFundInEinerWordDateiOhneTrennstelleHatKeinenZusatz() throws IOException {
        aufbauen();
        oeffnen(Minidokument.docx("ab\tcd"));
        edt(() -> panel.eingabeBereich().scannen().doClick());

        edt(() -> {
            String typ = String.valueOf(panel.fundeBereich().tabelle().getValueAt(0, 1));
            assertFalse(typ.contains("nicht ersetzbar"), typ);
        });
    }
}
