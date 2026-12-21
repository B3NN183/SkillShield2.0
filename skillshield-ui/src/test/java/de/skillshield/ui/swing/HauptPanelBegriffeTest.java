package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.alleKomponenten;
import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.BegriffeSwingAufbau.Aufbau;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorHandlung;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JTable;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.Test;

/**
 * Eigene Begriffe im Hauptpanel (eigene-begriffe T-5; AK-2, AK-4, AK-6, AK-11, AK-13, AK-14, AK-15, AK-27, AK-48,
 * AK-52, AK-53): das Etikett mit allen sechs Zustandstexten, die Knoepfe mit Sperrgruenden, die Kuerzel Alt+B und
 * Alt+G, die Tab-Reihenfolge, der Weg Markierung, Dialog, Sitzung, die Anzeigenamen in der Fundtabelle und die
 * Klartextfreiheit der Oberflaeche. Alles ohne Bildschirm; der Tresor liegt immer in einer In-Speicher-Ablage.
 *
 * <p>Nur am Fenster pruefbar (nicht hier): die sichtbare Breite der zweizeiligen Statuszeile bei 900 px, der sichtbare
 * Fokusrahmen, die Unterstreichung der Kuerzel.
 */
class HauptPanelBegriffeTest {

    private static final String MARKE = EigeneBegriffeTestdaten.MARKE;
    private static final String SATZ = "Der Dienst " + MARKE + " startet nicht mehr.";

    private static String etikett(Aufbau a) {
        return edt(() -> a.panel.begriffeStatusEtikett().getText());
    }

    // ------------------------------------------------------------------------------------ Etikett (AK-2, AK-4)

    @Test
    void etikett_zeigtDieSechsZustaendeMitFestenTexten() {
        String nicht = Texte.BEGRIFFE_NICHT_ANGEWENDET;
        assertEquals(Texte.begriffeAngewendet(2), etikett(new Aufbau(BegriffeSwingAufbau.entsperrtMitE1())));
        assertEquals(Texte.begriffeAngewendet(0), etikett(new Aufbau(TresorTestAufbau.entsperrtLeer())));
        assertEquals(Texte.BEGRIFFE_KEIN_TRESOR_STATUS, etikett(new Aufbau(TresorTestAufbau.keinTresor())));
        assertEquals(nicht + Texte.BEGRIFFE_GRUND_GESPERRT, etikett(new Aufbau(TresorTestAufbau.gesperrt())));
        assertEquals(nicht + Texte.BEGRIFFE_GRUND_OHNE_TRESOR,
                etikett(new Aufbau(TresorTestAufbau.ohneTresorFortgefahren())));
        assertEquals(nicht + Texte.BEGRIFFE_GRUND_TRESORDATEI, etikett(new Aufbau(TresorTestAufbau.nichtLesbar())));
        assertEquals(nicht + Texte.BEGRIFFE_GRUND_NICHT_LESBAR,
                etikett(new Aufbau(BegriffeSwingAufbau.entsperrtMit(new byte[] {1, 2, 3}))));
    }

    /** AK-20 a, c: die Startzustände sagen "optional", haben einen Satz ohne Schlusspunkt, die Aussage bleibt. */
    @Test
    void ak20_startzustaende_sindOptional_einSatz_undSagenDassKeineBegriffeAngewendetWerden() {
        for (String text : List.of(Texte.PROFIL_KEIN, Texte.TRESOR_KEIN, Texte.BEGRIFFE_KEIN_TRESOR_STATUS)) {
            assertTrue(text.contains("optional"), text);
            assertFalse(text.endsWith("."), text);
            assertFalse(text.contains(". "), text);
        }
        assertTrue(Texte.BEGRIFFE_KEIN_TRESOR_STATUS.toLowerCase(java.util.Locale.ROOT)
                .contains("keine eigenen begriffe angewendet"), "die Aussage bleibt erkennbar (AK-20)");
        assertEquals("Eigene Begriffe: 0", Texte.begriffeAngewendet(0), "angewendet bleibt unverändert");
    }

    /** AK-21 Wortlaut: die echten Probleme sind wortgleich zum Stand vor dem Feature. */
    @Test
    void ak21_echteProbleme_sindWortgleichZumAltenStand() {
        assertEquals("Tresor gesperrt", Texte.TRESOR_GESPERRT);
        assertEquals("Tresordatei nicht lesbar", Texte.TRESOR_NICHT_LESBAR_STATUS);
        assertEquals("Profil fehlerhaft: siehe „Profilfehler …“", Texte.PROFIL_GESPERRT);
        assertEquals("Scan ohne eigene Begriffe.", Texte.SCAN_OHNE_BEGRIFFE);
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresor gesperrt",
                Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_GESPERRT);
        assertEquals("Eigene Begriffe werden nicht angewendet: Tresordatei nicht lesbar",
                Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_TRESORDATEI);
    }

    /** AK-20 b, AK-21 Darstellung: alle Zustände von Tresor- und Begriffszeile gleiche Farbe, Schrift, kein Symbol. */
    @Test
    void ak20_alleZustaende_habenDieselbeDarstellung_keinSymbol() {
        List<Aufbau> aufbauten = List.of(new Aufbau(TresorTestAufbau.keinTresor()),
                new Aufbau(TresorTestAufbau.gesperrt()), new Aufbau(TresorTestAufbau.nichtLesbar()),
                new Aufbau(TresorTestAufbau.ohneTresorFortgefahren()), new Aufbau(TresorTestAufbau.entsperrtLeer()));
        for (String name : List.of("statusBegriffe", "statusTresor")) {
            JLabel erstes = (JLabel) edt(() -> aufbauten.get(0).panel.komponente(name));
            for (Aufbau a : aufbauten) {
                JLabel etikett = (JLabel) edt(() -> a.panel.komponente(name));
                edt(() -> {
                    assertEquals(erstes.getForeground(), etikett.getForeground(), name);
                    assertEquals(erstes.getFont(), etikett.getFont(), name);
                    assertNull(etikett.getIcon(), name);
                });
            }
        }
    }

    @Test
    void etikett_zeigtImmerDenTextDerSitzung_nieEinenBegriff() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        assertEquals(a.sitzung.begriffeanzeige(), etikett(a));
        assertFalse(etikett(a).contains("ArvisPro"));
        assertFalse(etikett(a).contains("SRV-APP07"));
    }

    @Test
    void etikett_hatNameUndZugaenglichenNamen_keinHtml_keinTooltip() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        edt(() -> {
            JLabel e = a.panel.begriffeStatusEtikett();
            assertEquals("statusBegriffe", e.getName());
            assertEquals(Texte.NAME_STATUS_BEGRIFFE, e.getAccessibleContext().getAccessibleName());
            assertEquals(Boolean.TRUE, e.getClientProperty("html.disable"));
            assertNull(e.getClientProperty(BasicHTML.propertyKey));
            assertNull(e.getToolTipText());
            assertEquals(Boolean.TRUE, e.createToolTip().getClientProperty("html.disable"));
        });
    }

    @Test
    void etikett_folgtDerSitzung_nachTresorHandlungUndNachDemNaechstenScan() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.gesperrtMitE1());
        assertEquals(Texte.BEGRIFFE_NICHT_ANGEWENDET + Texte.BEGRIFFE_GRUND_GESPERRT, etikett(a));
        a.dialoge.beiTresor = b -> assertTrue(b.entsperren(TresorTestAufbau.passwortA()).erfolg());
        edt(() -> a.panel.tresorStart());
        assertEquals(Texte.begriffeAngewendet(2), etikett(a));
    }

    // ------------------------------------------------------------------------------------ Knoepfe (AK-6)

    @Test
    void knoepfe_beschriftungNamenUndKeinHtml() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        edt(() -> {
            AbstractButton merken = a.panel.fundeBereich().begriffMerken();
            AbstractButton verwalten = a.panel.begriffeKnopf();
            assertEquals("Begriff merken …", merken.getText());
            assertEquals("Eigene Begriffe …", verwalten.getText());
            assertEquals("begriffMerken", merken.getName());
            assertEquals("begriffe", verwalten.getName());
            assertEquals(Texte.NAME_BEGRIFF_MERKEN_KNOPF, merken.getAccessibleContext().getAccessibleName());
            assertEquals("Eigene Begriffe verwalten", verwalten.getAccessibleContext().getAccessibleName());
            assertEquals(Texte.NAME_BEGRIFFE_KNOPF, verwalten.getAccessibleContext().getAccessibleName());
            for (AbstractButton knopf : List.of(merken, verwalten)) {
                assertEquals(Boolean.TRUE, knopf.getClientProperty("html.disable"));
                assertEquals(Boolean.TRUE, ((JComponent) knopf).createToolTip().getClientProperty("html.disable"));
            }
        });
    }

    @Test
    void knoepfe_ohneGueltigenScan_istMerkenGesperrtMitDemGrundWieMarkieren() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        edt(() -> {
            assertFalse(a.panel.fundeBereich().begriffMerken().isEnabled());
            assertEquals(Texte.ERST_SCANNEN, a.panel.fundeBereich().begriffMerken().getToolTipText());
            assertEquals(a.panel.fundeBereich().markieren().getToolTipText(),
                    a.panel.fundeBereich().begriffMerken().getToolTipText());
            assertTrue(a.panel.begriffeKnopf().isEnabled(), "die Liste geht auch ohne Scan");
            assertNull(a.panel.begriffeKnopf().getToolTipText());
        });
    }

    @Test
    void knoepfe_jeZustandSperrgrundAlsTooltipUndBeschreibung() {
        record Fall(Tresor tresor, String grund) { }
        List<Fall> faelle = List.of(
                new Fall(TresorTestAufbau.gesperrt(), Texte.BEGRIFFE_SPERRE_GESPERRT),
                new Fall(TresorTestAufbau.ohneTresorFortgefahren(), Texte.BEGRIFFE_SPERRE_OHNE_TRESOR),
                new Fall(TresorTestAufbau.nichtLesbar(), Texte.BEGRIFFE_SPERRE_TRESORDATEI),
                new Fall(BegriffeSwingAufbau.entsperrtMit(new byte[] {1, 2, 3}), Texte.BEGRIFFE_SPERRE_NICHT_LESBAR));
        for (Fall fall : faelle) {
            Aufbau a = new Aufbau(fall.tresor());
            a.scannen(SATZ);
            edt(() -> {
                for (AbstractButton knopf : List.of(a.panel.fundeBereich().begriffMerken(), a.panel.begriffeKnopf())) {
                    assertFalse(knopf.isEnabled(), knopf.getName());
                    assertEquals(fall.grund(), knopf.getToolTipText(), knopf.getName());
                    assertEquals(fall.grund(), knopf.getAccessibleContext().getAccessibleDescription(),
                            knopf.getName());
                }
                assertEquals(fall.grund(), a.sitzung.bedienzustand().sperrgrund().get(Funktion.BEGRIFFE_VERWALTEN));
            });
        }
    }

    @Test
    void knoepfe_ohneTresordatei_sindBedienbarOhneSperrgrund_bedienungAufraeumenT2() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        a.scannen(SATZ);
        edt(() -> {
            for (AbstractButton knopf : List.of(a.panel.fundeBereich().begriffMerken(), a.panel.begriffeKnopf())) {
                assertTrue(knopf.isEnabled(), knopf.getName());
                assertNull(knopf.getToolTipText(), knopf.getName());
            }
        });
    }

    @Test
    void knoepfe_imZustandAngewendetNachScan_sindBeideBedienbarOhneTooltip() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        a.scannen(SATZ);
        edt(() -> {
            for (AbstractButton knopf : List.of(a.panel.fundeBereich().begriffMerken(), a.panel.begriffeKnopf())) {
                assertTrue(knopf.isEnabled(), knopf.getName());
                assertNull(knopf.getToolTipText(), knopf.getName());
                assertNull(knopf.getAccessibleContext().getAccessibleDescription(), knopf.getName());
            }
        });
    }

    @Test
    void knoepfe_nachEinerAenderungDesTextes_istMerkenGesperrtMitDemGrundDerSitzung() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        a.scannen(SATZ);
        edt(() -> a.panel.eingabeBereich().eingabe().setText(SATZ + " Neu."));
        edt(() -> {
            assertFalse(a.panel.fundeBereich().begriffMerken().isEnabled());
            assertEquals(Texte.NEUER_SCAN_NOETIG, a.panel.fundeBereich().begriffMerken().getToolTipText());
            a.panel.begriffMerken();
            assertEquals(0, a.dialoge.merkenAufrufe, "gesperrt: kein Dialog");
        });
    }

    // ------------------------------------------------------------------------------------ Kuerzel

    @Test
    void kuerzel_altB_undAltG_sindGebundenUndStehenInDerBeschriftung() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        edt(() -> {
            AbstractButton merken = a.panel.fundeBereich().begriffMerken();
            AbstractButton verwalten = a.panel.begriffeKnopf();
            assertEquals(KeyEvent.VK_B, merken.getMnemonic());
            assertEquals(KeyEvent.VK_G, verwalten.getMnemonic());
            assertTrue(merken.getDisplayedMnemonicIndex() >= 0);
            assertTrue(verwalten.getDisplayedMnemonicIndex() >= 0);
            assertEquals('b', Character.toLowerCase(merken.getText().charAt(merken.getDisplayedMnemonicIndex())));
            assertEquals('g', Character.toLowerCase(verwalten.getText().charAt(verwalten.getDisplayedMnemonicIndex())));
            List<Integer> codes = new ArrayList<>();
            for (Component k : alleKomponenten(a.panel)) {
                if (k instanceof AbstractButton b && !SwingAttrappen.istRollbalkenTeil(k) && b.getMnemonic() != 0) {
                    assertFalse(codes.contains(b.getMnemonic()), b.getName() + ": Kuerzel doppelt");
                    codes.add(b.getMnemonic());
                }
            }
        });
    }

    @Test
    void kuerzel_dieKnoepfeRufenDieSitzung_dieSitzungOeffnetDenDialog() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        a.scannen(SATZ);
        a.markieren(MARKE);
        edt(() -> {
            a.panel.begriffeKnopf().doClick();
            assertEquals(1, a.dialoge.verwaltenAufrufe, "Alt+G: die Liste");
            a.panel.fundeBereich().begriffMerken().doClick();
            assertEquals(1, a.dialoge.merkenAufrufe, "Alt+B: der Dialog zum Merken");
            assertTrue(a.dialoge.letzterBegriff.equals(MARKE), "der Dialog bekommt den markierten Begriff");
        });
    }

    // ------------------------------------------------------------------------------------ Tab-Reihenfolge

    @Test
    void tabReihenfolge_merkenDirektNachMarkieren_begriffeDirektNachTresor() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        a.scannen(SwingAttrappen.DREI_FUNDE);
        edt(() -> {
            Fokusreihenfolge politik = (Fokusreihenfolge) a.panel.getFocusTraversalPolicy();
            List<Component> liste = politik.reihenfolge();
            int markieren = liste.indexOf(a.panel.fundeBereich().markieren());
            int tresor = liste.indexOf(a.panel.tresorKnopf());
            assertSame(a.panel.fundeBereich().begriffMerken(), liste.get(markieren + 1));
            assertSame(a.panel.begriffeKnopf(), liste.get(tresor + 1));
            assertEquals(liste.size() - 1, liste.indexOf(a.panel.begriffeKnopf()), "ganz am Ende");
            // bedienbar: nach "markieren" kommt "begriffMerken", nach "tresor" "begriffe", dann wieder "eingabe"
            assertSame(a.panel.fundeBereich().begriffMerken(),
                    politik.getComponentAfter(a.panel, a.panel.fundeBereich().markieren()));
            assertSame(a.panel.begriffeKnopf(), politik.getComponentAfter(a.panel, a.panel.tresorKnopf()));
            assertSame(a.panel.begriffeKnopf(), politik.getLastComponent(a.panel));
            assertEquals("eingabe", politik.getComponentAfter(a.panel, a.panel.begriffeKnopf()).getName());
        });
    }

    @Test
    void tabReihenfolge_gesperrteBegriffeKnoepfeWerdenUebersprungen() {
        Aufbau a = new Aufbau(TresorTestAufbau.gesperrt());
        a.scannen(SwingAttrappen.DREI_FUNDE);
        edt(() -> {
            Fokusreihenfolge politik = (Fokusreihenfolge) a.panel.getFocusTraversalPolicy();
            assertSame(a.panel.tresorKnopf(), politik.getLastComponent(a.panel));
            assertSame(a.panel.kiTextBereich().text(),
                    politik.getComponentAfter(a.panel, a.panel.fundeBereich().markieren()));
        });
    }

    // ------------------------------------------------------------------------------------ Merken (AK-11, AK-13, AK-14)

    @Test
    void merken_gewaehlteArt_gemerktMitMeldungOhneBegriff_undEtikettZaehltHoch() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        a.scannen(SATZ);
        a.markieren(MARKE);
        edt(() -> a.panel.begriffMerken());
        assertEquals(1, a.dialoge.merkenAufrufe);
        assertEquals(5, a.dialoge.letzteArten.size(), "ohne Admin-Profil genau fuenf Arten");
        String meldung = edt(() -> a.sitzung.statusleiste().meldung());
        assertTrue(meldung.endsWith(Texte.BEGRIFF_GEMERKT), "die Meldung sagt, dass er ab dem naechsten Scan gilt");
        assertFalse(meldung.contains(MARKE), "die Meldung nennt den Begriff nicht");
        assertEquals(Texte.begriffeAngewendet(3), etikett(a));
        assertEquals(List.of(), a.dialoge.fehler);
    }

    @Test
    void merken_mitAdminProfil_stehenDieFuenfFestenArtenZuerst_dahinterDieDesProfils() {
        Aufbau ohne = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        Aufbau mit = new Aufbau(de.skillshield.ui.ProfilTestdaten.profilA(), BegriffeSwingAufbau.entsperrtMitE1());
        for (Aufbau a : List.of(ohne, mit)) {
            a.scannen(SATZ);
            a.markieren(MARKE);
            edt(() -> a.panel.begriffMerken());
        }
        assertEquals(5, ohne.dialoge.letzteArten.size(), "ohne Profil genau fuenf Arten");
        assertTrue(mit.dialoge.letzteArten.size() >= 5);
        assertEquals(ohne.dialoge.letzteArten, mit.dialoge.letzteArten.subList(0, 5), "die festen Arten stehen zuerst");
        assertEquals(List.of("Programm", "Server", "Konto", "Projekt", "Sonstiger Begriff"),
                ohne.dialoge.letzteArten.stream().map(art -> art.anzeige()).toList());
    }

    @Test
    void merken_abbrechenImDialog_aendertNichtsUndMeldetNichts() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        a.scannen(SATZ);
        String vorher = edt(() -> a.sitzung.statusleiste().meldung());
        a.dialoge.artIndex = -1;
        a.markieren(MARKE);
        edt(() -> a.panel.begriffMerken());
        assertEquals(1, a.dialoge.merkenAufrufe);
        assertTrue(edt(() -> a.sitzung.statusleiste().meldung()).equals(vorher), "keine neue Meldung");
        assertEquals(Texte.begriffeAngewendet(2), etikett(a));
    }

    @Test
    void merken_eineUngueltigeMarkierung_zeigtDenGrundOhneDialog() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        a.scannen(SATZ);
        a.markieren("Der Dienst");
        edt(() -> a.panel.begriffMerken());
        assertEquals(0, a.dialoge.merkenAufrufe);
        assertEquals(Texte.begriffAblehnung(EigeneBegriffe.Ablehnung.MEHRERE_WOERTER),
                edt(() -> a.sitzung.statusleiste().meldung()));
        assertEquals(Texte.begriffeAngewendet(2), etikett(a));
    }

    // ------------------------------------------------------------------------------------ Tresor-Handlungen

    @Test
    void nachJederTresorHandlungRuftDasPanelTresorGeaendert_menueUndStart() {
        // Referenz: wie oft die Sitzung allein benachrichtigt (ohne Panel), dann mit dem Panel: genau einmal mehr
        AtomicInteger ohnePanel = new AtomicInteger();
        Aufbau referenz = new Aufbau(BegriffeSwingAufbau.gesperrtMitE1());
        edt(() -> {
            referenz.sitzung.beobachten(ohnePanel::incrementAndGet);
            referenz.sitzung.tresorHandlungAnfordern(TresorHandlung.ENTSPERREN);
        });
        AtomicInteger startOhne = new AtomicInteger();
        Aufbau referenzStart = new Aufbau(BegriffeSwingAufbau.gesperrtMitE1());
        edt(() -> {
            referenzStart.sitzung.beobachten(startOhne::incrementAndGet);
            referenzStart.sitzung.tresorStart();
        });

        Aufbau a = new Aufbau(BegriffeSwingAufbau.gesperrtMitE1());
        AtomicInteger mitPanel = new AtomicInteger();
        edt(() -> {
            a.sitzung.beobachten(mitPanel::incrementAndGet);
            JMenuItem eintrag = (JMenuItem) a.panel.tresorMenue().getComponent(0);
            assertEquals("tresorHandlungENTSPERREN", eintrag.getName());
            eintrag.doClick();
        });
        assertEquals(ohnePanel.get() + 1, mitPanel.get(), "das Panel ruft nach der Handlung tresorGeaendert");

        Aufbau b = new Aufbau(BegriffeSwingAufbau.gesperrtMitE1());
        AtomicInteger startMit = new AtomicInteger();
        edt(() -> {
            b.sitzung.beobachten(startMit::incrementAndGet);
            b.panel.tresorStart();
        });
        assertEquals(startOhne.get() + 1, startMit.get(), "das Panel ruft nach dem Startdialog tresorGeaendert");
    }

    @Test
    void nachDemEntsperrenAusDemMenue_zeigtDasEtikettDieZahlUndDieKnoepfeSindFrei() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.gesperrtMitE1());
        a.dialoge.beiTresor = b -> assertTrue(b.entsperren(TresorTestAufbau.passwortA()).erfolg());
        edt(() -> ((JMenuItem) a.panel.tresorMenue().getComponent(0)).doClick());
        assertEquals(Texte.begriffeAngewendet(2), etikett(a));
        edt(() -> assertTrue(a.panel.begriffeKnopf().isEnabled()));
    }

    // ------------------------------------------------------------------------------------ Fundtabelle (AK-27)

    @Test
    void fundtabelle_zeigtDenAnzeigenamenDerArt() {
        for (EigeneBegriffeTestdaten.Art art : List.of(EigeneBegriffeTestdaten.KONTO,
                EigeneBegriffeTestdaten.PROGRAMM, EigeneBegriffeTestdaten.BEGRIFF, EigeneBegriffeTestdaten.PROJEKT)) {
            byte[] inhalt = EigeneBegriffeTestdaten.inhalt(List.of(new Eintrag(MARKE, art)));
            Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMit(inhalt));
            a.scannen(SATZ);
            edt(() -> {
                JTable tabelle = a.panel.fundeBereich().tabelle();
                int zeile = -1;
                for (int i = 0; i < tabelle.getRowCount(); i++) {
                    if (MARKE.equals(tabelle.getValueAt(i, 2))) {
                        zeile = i;
                    }
                }
                assertTrue(zeile >= 0, "der gemerkte Begriff ist ein Fund");
                assertEquals(art.anzeige(), tabelle.getValueAt(zeile, 1));
            });
        }
    }

    // ------------------------------------------------------------------------------------ Klartextfreiheit (AK-48)

    @Test
    void keinBegriffInNamenBeschreibungenTooltipsEtikettenMeldungenOderToString() {
        Aufbau a = new Aufbau(BegriffeSwingAufbau.entsperrtMitE1());
        a.scannen(SATZ);
        a.markieren(MARKE);
        edt(() -> a.panel.begriffMerken());
        edt(a.sitzung::begriffeVerwalten);
        for (String begriff : List.of(MARKE, "ArvisPro", "SRV-APP07")) {
            edt(() -> {
                for (Component k : alleKomponenten(a.panel)) {
                    if (!(k instanceof JComponent c)) {
                        continue;
                    }
                    assertFalse(c.getName() != null && c.getName().contains(begriff), "Name " + c.getName());
                    String name = c.getAccessibleContext().getAccessibleName();
                    String beschreibung = c.getAccessibleContext().getAccessibleDescription();
                    assertFalse(name != null && name.contains(begriff), c.getName() + ": zugaenglicher Name");
                    assertFalse(beschreibung != null && beschreibung.contains(begriff), c.getName() + ": Beschreibung");
                    assertFalse(c.getToolTipText() != null && c.getToolTipText().contains(begriff),
                            c.getName() + ": Tooltip");
                    boolean anwenderText = c instanceof JTextComponent || c instanceof JTable || c instanceof JList<?>;
                    if (!anwenderText && c instanceof JLabel l) {
                        assertFalse(l.getText() != null && l.getText().contains(begriff), c.getName() + ": Etikett");
                    }
                    if (!anwenderText && c instanceof AbstractButton b) {
                        assertFalse(b.getText() != null && b.getText().contains(begriff), c.getName() + ": Knopf");
                    }
                }
                assertFalse(a.panel.toString().contains(begriff), "toString des Panels");
                assertFalse(a.sitzung.statusleiste().meldung().contains(begriff), "Meldung");
                assertFalse(a.sitzung.statusleiste().zuordnung().contains(begriff), "Zuordnungsanzeige");
                assertFalse(a.sitzung.begriffeanzeige().contains(begriff), "Statuszeile der Begriffe");
                assertFalse(a.sitzung.toString().contains(begriff), "toString der Sitzung");
            });
        }
    }

    @Test
    void dieStatuszeileHatFuenfKinderInZweiZeilen_alleSichtbarImPanel() {
        Aufbau a = new Aufbau(TresorTestAufbau.keinTresor());
        edt(() -> {
            a.panel.setSize(HauptPanel.MINDESTGROESSE);
            layouten(a.panel);
            Container links = (Container) a.panel.komponente("statusLinks");
            assertEquals(5, links.getComponentCount());
            for (Component kind : links.getComponents()) {
                assertTrue(kind.getWidth() > 0 && kind.getHeight() > 0, kind.getName() + " hat keine Flaeche");
                assertTrue(kind.getX() + kind.getWidth() <= links.getWidth(), kind.getName() + " ragt rechts heraus");
            }
            Component mitte = a.panel.komponente("statusMeldung");
            assertTrue(links.getX() + links.getWidth() <= mitte.getX() + 1, "statusLinks ueberlappt die Meldung nicht");
            assertNotNull(a.panel.komponente("statusBegriffe"));
        });
    }

    private static void layouten(Container c) {
        c.doLayout();
        for (Component k : c.getComponents()) {
            if (k instanceof Container kind) {
                layouten(kind);
            }
        }
    }
}
