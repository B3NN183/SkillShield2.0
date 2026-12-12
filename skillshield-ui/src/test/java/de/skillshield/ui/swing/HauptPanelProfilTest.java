package de.skillshield.ui.swing;

import static de.skillshield.ui.ProfilTestdaten.MARKE;
import static de.skillshield.ui.swing.SwingAttrappen.alleKomponenten;
import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.FundZeile;
import de.skillshield.ui.logik.ScanZustand;
import de.skillshield.ui.logik.Texte;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.List;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.jupiter.api.Test;

/**
 * Ansicht des Profilzustands (profil-grundlage T-6; AK-1, AK-7 bis AK-9, AK-48 bis AK-52): Etikett
 * {@code statusProfil} in allen Zustaenden, der Knopf "Profilfehler ..." nur bei fehlerhaftem Profil (Tab-Reihenfolge,
 * Alt+P), Scan-Sperre auch ueber das Kuerzel, "Ohne Profil fortfahren" blendet den Knopf aus, der Text im Eingabefeld
 * bleibt, die Fundtabelle zeigt den Anzeigenamen. Nur am sichtbaren Fenster pruefbar (nicht hier): Aussehen und
 * Platz der Statuszeile bei langem Profilnamen, echtes Dialogfenster, Alt+P mit der echten Tastatur.
 */
class HauptPanelProfilTest {

    private static final String PROGRAMM_TEXT = "Das Programm ArvisPro stuerzt auf Server 192.0.2.10 ab.";
    private static final KeyStroke STRG_ENTER = KeyStroke.getKeyStroke("ctrl ENTER");

    // Umgestellt durch einsatzreife T-6: JLabel -> Hinweistext (der Profilstatus ist ein umbrechender Text, Plan 1.7)
    private static Hinweistext statusProfil(ProfilAufbau a) {
        return (Hinweistext) edt(() -> a.panel.komponente("statusProfil"));
    }

    private static Component knopf(ProfilAufbau a) {
        return edt(() -> a.panel.komponente("profilfehler"));
    }

    private static List<Component> reihenfolge(ProfilAufbau a) {
        return ((Fokusreihenfolge) a.panel.getFocusTraversalPolicy()).reihenfolge();
    }

    private static String name(Component c) {
        return c.getName();
    }

    // ------------------------------------------------------------------ Etikett (AK-49, AK-50, AK-52)

    @Test
    void etikettUndTooltipDerStatuszeileDeutenKeinHtml() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.profilA());

        edt(() -> {
            Hinweistext etikett = statusProfil(a);
            assertEquals(Boolean.TRUE, etikett.getClientProperty("html.disable"));
            assertNull(etikett.getClientProperty(BasicHTML.propertyKey), "keine HTML-Ansicht");
            assertNotNull(etikett.getToolTipText(), "Kurzinfo mit der Pruefsumme");
            assertEquals(Boolean.TRUE, etikett.createToolTip().getClientProperty("html.disable"));
            // Auch ein spaeter gesetzter Text, der wie HTML beginnt, bleibt Text.
            etikett.setText("<html><b>x</b>");
            assertNull(etikett.getClientProperty(BasicHTML.propertyKey));
        });
    }

    @Test
    void ohneProfilZeigtDasEtikettKeinProfilGeladenUndEsGibtKeinenKnopf() {
        ProfilAufbau a = new ProfilAufbau(ProfilZustand.keinProfil());

        assertEquals(Texte.PROFIL_KEIN, statusProfil(a).getText());
        assertNull(knopf(a));
        assertNull(a.panel.profilfehlerKnopf());
        assertEquals(Texte.NAME_PROFILSTATUS, statusProfil(a).getAccessibleContext().getAccessibleName());
        assertNull(statusProfil(a).getToolTipText());
    }

    @Test
    void dasEtikettStehtLinksInDerStatusleisteVorMeldungUndZuordnung() {
        ProfilAufbau a = new ProfilAufbau(ProfilZustand.keinProfil());
        edt(() -> {
            Component leiste = a.panel.komponente("statusleiste");
            List<Component> kinder = List.of(((java.awt.Container) leiste).getComponents());
            // Umgestellt durch tresor-grundlage T-6: statusProfil, statusMeldung, statusZuordnung ->
            // statusLinks, statusMeldung, statusZuordnung; statusProfil liegt in statusLinks (Plan 8.1)
            assertEquals(List.of("statusLinks", "statusMeldung", "statusZuordnung"),
                    kinder.stream().map(c -> c.getName()).toList());
            java.awt.Container links = (java.awt.Container) kinder.get(0);
            assertEquals("statusProfil", links.getComponent(0).getName());
        });
    }

    @Test
    void geladenesProfilZeigtNameZahlPruefsummeUndKurzinfoMitDerVollenPruefsumme() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.profilA());
        String summe = ProfilTestdaten.sha256(ProfilTestdaten.bytesA());

        assertEquals("Profil „Beispiel-KV“: 1 Eintrag, Prüfsumme " + summe.substring(0, 12),
                statusProfil(a).getText());
        assertEquals("Prüfsumme (SHA-256) der Profildatei: " + summe, statusProfil(a).getToolTipText());
        assertEquals("Prüfsumme (SHA-256) der Profildatei: " + summe,
                statusProfil(a).getAccessibleContext().getAccessibleDescription());
        assertNull(knopf(a));
    }

    @Test
    void profilBHatKeinenKnopfUndZeigtDieZahlDerEintraege() {
        ProfilZustand b = ProfilTestdaten.profilB();
        ProfilAufbau a = new ProfilAufbau(b);

        assertTrue(statusProfil(a).getText().contains(": " + b.eintraege() + " Einträge, Prüfsumme "));
        assertNull(knopf(a));
    }

    @Test
    void dasEtikettDeutetKeinHtml() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.profilA());
        edt(() -> {
            Hinweistext etikett = statusProfil(a);
            assertEquals(Boolean.TRUE, etikett.getClientProperty("html.disable"));
            etikett.setText("<html><img src=\"http://example.org/bild.png\">");
            assertNull(etikett.getClientProperty(BasicHTML.propertyKey));
        });
    }

    // ------------------------------------------------------------------ Knopf nur bei FEHLERHAFT (AK-8, AK-52)

    @Test
    void beiFehlerhaftemProfilGibtEsEtikettUndKnopfMitNamenUndKuerzel() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(2));
        JButton knopf = a.panel.profilfehlerKnopf();

        assertNotNull(knopf);
        assertSame(knopf, knopf(a));
        assertEquals("Profilfehler …", knopf.getText());
        assertEquals(Texte.NAME_PROFILFEHLER, knopf.getAccessibleContext().getAccessibleName());
        assertEquals(KeyEvent.VK_P, knopf.getMnemonic());
        assertEquals(0, knopf.getDisplayedMnemonicIndex());
        assertEquals(Boolean.TRUE, knopf.getClientProperty("html.disable"));
        assertTrue(knopf.isVisible());
        assertTrue(knopf.isEnabled());
        assertTrue(statusProfil(a).getText().startsWith("Profil fehlerhaft, Scan gesperrt ("));
        assertNull(statusProfil(a).getToolTipText());
    }

    @Test
    void derKnopfSitztInDerFussleisteLinksVonZuruecksetzen() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(1));
        edt(() -> {
            java.awt.Container leiste = (java.awt.Container) a.panel.komponente("fussleiste");
            assertEquals(List.of("profilfehler", "zuruecksetzen", "beenden"),
                    List.of(leiste.getComponents()).stream().map(Component::getName).toList());
        });
    }

    @Test
    void dieTabReihenfolgeNenntDenKnopfVorZuruecksetzenUndSonstNichts() {
        ProfilAufbau ohne = new ProfilAufbau(ProfilZustand.keinProfil());
        ProfilAufbau mit = new ProfilAufbau(ProfilTestdaten.fehlerhaft(1));

        List<String> alt = reihenfolge(ohne).stream().map(HauptPanelProfilTest::name).toList();
        List<String> neu = reihenfolge(mit).stream().map(HauptPanelProfilTest::name).toList();

        // Umgestellt durch tresor-grundlage T-6: Tab-Zahlen 14/15 -> 15/16 (Knopf "tresor" am Ende, Plan 8.1)
        // Umgestellt durch eigene-begriffe T-5: Tab-Zahlen 15/16 -> 17/18 ("begriffMerken" nach "markieren",
        // "begriffe" nach "tresor", Plan 8.1)
        // Erweitert durch datei-import-stufe1 T-3: Tab-Zahlen 17/18 -> 20/21 (drei Dateiknoepfe, Plan 9 Nr. 3)
        assertEquals(20, alt.size());
        assertFalse(alt.contains("profilfehler"));
        assertEquals(21, neu.size());
        int i = neu.indexOf("profilfehler");
        assertEquals("zuruecksetzen", neu.get(i + 1));
        assertEquals("beenden", neu.get(i + 2));
        assertEquals("tresor", neu.get(i + 3));
        assertEquals("begriffe", neu.get(i + 4));
        List<String> ohneKnopf = new java.util.ArrayList<>(neu);
        ohneKnopf.remove("profilfehler");
        assertEquals(alt, ohneKnopf);
    }

    @Test
    void ohneProfilfehlerHatKeinElementDasKuerzelAltP() {
        for (ProfilZustand z : List.of(ProfilZustand.keinProfil(), ProfilTestdaten.profilA(),
                ProfilTestdaten.profilB())) {
            ProfilAufbau a = new ProfilAufbau(z);
            edt(() -> {
                for (Component c : alleKomponenten(a.panel)) {
                    if (c instanceof javax.swing.AbstractButton b) {
                        assertTrue(b.getMnemonic() != KeyEvent.VK_P, name(b));
                    }
                }
            });
        }
    }

    @Test
    void keinMnemonicKommtDoppeltVor() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(1));
        edt(() -> {
            java.util.Set<Integer> gesehen = new java.util.HashSet<>();
            for (Component c : alleKomponenten(a.panel)) {
                if (c instanceof javax.swing.AbstractButton b && b.getMnemonic() != 0) {
                    assertTrue(gesehen.add(b.getMnemonic()), "Mnemonic doppelt: " + name(b));
                }
            }
            assertTrue(gesehen.contains(KeyEvent.VK_P));
        });
    }

    // ------------------------------------------------------------------ Sperre (AK-7)

    @Test
    void beiFehlerhaftemProfilIstScannenGesperrtMitSperrgrundAlsTooltip() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(1));
        JButton scannen = a.panel.eingabeBereich().scannen();

        assertFalse(edt(scannen::isEnabled));
        assertEquals(Texte.PROFIL_GESPERRT, scannen.getToolTipText());
        assertEquals(Texte.PROFIL_GESPERRT, scannen.getAccessibleContext().getAccessibleDescription());
        assertTrue(edt(() -> a.panel.eingabeBereich().eingabe().isEnabled()));
    }

    @Test
    void dasKuerzelStrgEnterScanntBeiFehlerhaftemProfilNicht() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(1));
        edt(() -> a.panel.eingabeBereich().eingabe().setText(PROGRAMM_TEXT));

        edt(() -> {
            JComponent eingabe = a.panel.eingabeBereich().eingabe();
            Object name = eingabe.getInputMap(JComponent.WHEN_FOCUSED).get(STRG_ENTER);
            Action aktion = eingabe.getActionMap().get(name);
            assertNotNull(aktion);
            assertFalse(aktion.isEnabled(), "Strg+Enter ist gesperrt");
            aktion.actionPerformed(new ActionEvent(eingabe, ActionEvent.ACTION_PERFORMED, ""));
        });

        assertEquals(ScanZustand.KEIN_SCAN, a.sitzung.scanZustand());
        assertEquals(List.of(), a.sitzung.zeilen());
    }

    @Test
    void scannenAufrufAmPanelScanntNichtUndLaesstDenTextUnveraendert() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(1));
        edt(() -> a.panel.eingabeBereich().eingabe().setText(PROGRAMM_TEXT));

        edt(() -> a.panel.scannen());

        assertEquals(ScanZustand.KEIN_SCAN, a.sitzung.scanZustand());
        assertEquals(PROGRAMM_TEXT, edt(() -> a.panel.eingabeBereich().eingabe().getText()));
        assertEquals(Texte.PROFIL_GESPERRT, ((JLabel) edt(() -> a.panel.komponente("statusMeldung"))).getText());
    }

    // ------------------------------------------------------------------ Fortfahren (AK-8, AK-9, AK-18)

    @Test
    void derKnopfOeffnetDieFehlerlisteUndAbbrechenLaesstAllesWieEs() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(2));
        a.dialoge.fortfahren = false;

        edt(() -> a.panel.profilfehlerKnopf().doClick());

        assertEquals(1, a.dialoge.listen.size());
        assertTrue(a.dialoge.listen.get(0).contains("Zeile "), "Fehlerliste mit Zeilennummer");
        assertFalse(a.dialoge.listen.get(0).contains(MARKE));
        assertTrue(a.panel.profilfehlerKnopf().isVisible());
        assertFalse(edt(() -> a.panel.eingabeBereich().scannen().isEnabled()));
        assertTrue(statusProfil(a).getText().startsWith("Profil fehlerhaft"));
    }

    @Test
    void ohneProfilFortfahrenBlendetDenKnopfAusUndGibtDenScanFrei() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(2));
        a.dialoge.fortfahren = true;
        edt(() -> a.panel.eingabeBereich().eingabe().setText(PROGRAMM_TEXT));

        edt(() -> a.panel.profilfehlerKnopf().doClick());

        assertFalse(a.panel.profilfehlerKnopf().isVisible());
        assertEquals("Ohne Profil fortgefahren", statusProfil(a).getText());
        assertNull(statusProfil(a).getToolTipText());
        assertTrue(edt(() -> a.panel.eingabeBereich().scannen().isEnabled()));
        assertNull(a.panel.eingabeBereich().scannen().getToolTipText());
        assertEquals(PROGRAMM_TEXT, edt(() -> a.panel.eingabeBereich().eingabe().getText()));
        Fokusreihenfolge reihe = (Fokusreihenfolge) a.panel.getFocusTraversalPolicy();
        Component davor = a.panel.zuruecksetzenKnopf();
        assertNotSame(a.panel.profilfehlerKnopf(), edt(() -> reihe.getComponentBefore(a.panel, davor)));

        edt(() -> a.panel.scannen());

        assertEquals(ScanZustand.GUELTIG, a.sitzung.scanZustand());
        List<Finding> funde = a.sitzung.zeilen().stream().map(FundZeile::fund).toList();
        assertTrue(TextScanner.standard().scan(PROGRAMM_TEXT).equals(funde), "Fundliste gleich Standard-Scan");
        assertTrue(funde.stream().noneMatch(f -> f.type().name().equals("PROGRAMM")));
    }

    @Test
    void nachDemFortfahrenZeigtEinKlickAufDenAusgeblendetenKnopfKeinenDialogMehr() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(1));
        a.dialoge.fortfahren = true;
        edt(() -> a.panel.profilfehlerKnopf().doClick());

        edt(() -> a.panel.profilfehlerKnopf().doClick());

        assertEquals(1, a.dialoge.listen.size(), "der Dialog wird nur einmal gezeigt");
    }

    // ------------------------------------------------------------------ Anzeigename (AK-51)

    @Test
    void dieFundtabelleZeigtDenAnzeigenamenDesProfils() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.profilA());
        a.scannen(PROGRAMM_TEXT);
        edt(() -> {
            JTable tabelle = a.panel.fundeBereich().tabelle();
            int programm = -1;
            for (int i = 0; i < tabelle.getRowCount(); i++) {
                if ("ArvisPro".equals(tabelle.getValueAt(i, 2))) {
                    programm = i;
                }
            }
            assertTrue(programm >= 0, "ArvisPro steht in der Tabelle");
            assertEquals("Programm", tabelle.getValueAt(programm, 1));
            Component zelle = tabelle.prepareRenderer(tabelle.getCellRenderer(programm, 1), programm, 1);
            assertEquals("Programm", ((JLabel) zelle).getText());
            assertEquals(Boolean.TRUE, ((JComponent) zelle).getClientProperty("html.disable"));
            // eingebaute Typen behalten ihre Beschriftung
            boolean ip = false;
            for (int i = 0; i < tabelle.getRowCount(); i++) {
                ip |= "IP-Adresse".equals(tabelle.getValueAt(i, 1));
            }
            assertTrue(ip, "IP-Adresse behaelt ihre Beschriftung");
        });
    }

    @Test
    void einProfilFundIstInDerTabelleAbwaehlbar() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.profilA());
        a.scannen(PROGRAMM_TEXT);
        edt(() -> {
            JTable tabelle = a.panel.fundeBereich().tabelle();
            int programm = -1;
            for (int i = 0; i < tabelle.getRowCount(); i++) {
                if ("ArvisPro".equals(tabelle.getValueAt(i, 2))) {
                    programm = i;
                }
            }
            assertTrue(programm >= 0);
            assertEquals(Boolean.TRUE, tabelle.getValueAt(programm, 0));
            assertTrue(a.sitzung.bedienzustand().istAktiv(Funktion.FUND_UMSCHALTEN));
            tabelle.setValueAt(Boolean.FALSE, programm, 0);
            assertEquals(Boolean.FALSE, tabelle.getValueAt(programm, 0));
            assertEquals(Texte.NICHT_ERSETZT, tabelle.getValueAt(programm, 4));
            assertTrue(a.sitzung.textFuerKi().contains("ArvisPro"));
        });
    }

    @Test
    void keineMarkeInKomponentenNamenUndTexten() {
        ProfilAufbau a = new ProfilAufbau(ProfilTestdaten.fehlerhaft(12));
        edt(() -> {
            for (Component c : alleKomponenten(a.panel)) {
                if (c instanceof JLabel l) {
                    assertFalse(String.valueOf(l.getText()).contains(MARKE), name(l));
                    assertFalse(String.valueOf(l.getToolTipText()).contains(MARKE), name(l));
                }
                if (c instanceof javax.swing.AbstractButton b) {
                    assertFalse(String.valueOf(b.getText()).contains(MARKE), name(b));
                    assertFalse(String.valueOf(b.getToolTipText()).contains(MARKE), name(b));
                }
            }
            assertFalse(a.panel.toString().contains(MARKE));
        });
    }
}
