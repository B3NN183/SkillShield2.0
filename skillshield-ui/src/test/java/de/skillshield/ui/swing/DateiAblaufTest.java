package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.alleKomponenten;
import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.Texterkennung;
import de.skillshield.ui.logik.BildSitzungHilfe;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Funktion;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.SwingAttrappen.TestZwischenablage;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-stufe1 T-3: Der Dateimodus in der Ansicht, ohne Bildschirm (AK-4 bis AK-7, AK-10 ohne Darstellung,
 * AK-51, AK-59, AK-70, AK-73 und AK-74 ohne Darstellung, AK-76). Die Dateiarbeit läuft über einen synchronen Starter;
 * der Auswahldialog ist eine Attrappe mit festen Pfaden in {@code @TempDir}: Es erscheint nie ein Dialog, und kein Test
 * berührt den Benutzerbereich.
 */
class DateiAblaufTest {

    private static final String MAIL = "doris.beispiel@example.org";
    private static final String TEXT = "Erste Zeile\r\nZweite Zeile\r\nMail " + MAIL + "\r\nVierte Zeile Wort\r\n";
    private static final String NAMENSMARKE = "ablaufmarke-p5v";

    @TempDir
    Path ordner;

    /** Dialoge mit festen Pfaden und Antworten; zeigt nie etwas an. */
    static final class DateiDialoge implements Dialoge {
        final ArrayDeque<String> oeffnenPfade = new ArrayDeque<>();
        final ArrayDeque<String> speichernPfade = new ArrayDeque<>();
        final List<Rueckfrage> fragen = new ArrayList<>();
        final List<String> fehler = new ArrayList<>();
        int auswahlAufrufe;
        /** Die Rückfrage, die mit "Abbrechen" beantwortet wird; {@code null}: alle mit "Ja". */
        Rueckfrage abbrechenBei;

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            fragen.add(frage);
            return frage != abbrechenBei;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public Optional<String> dateiZumOeffnen() {
            auswahlAufrufe++;
            return Optional.ofNullable(oeffnenPfade.poll());
        }

        @Override
        public Optional<String> dateiZumSpeichern(String vorschlag, Dateiformat format) {
            auswahlAufrufe++;
            return Optional.ofNullable(speichernPfade.poll());
        }

        @Override
        public void fehler(String text) {
            fehler.add(text);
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

    /** Sitzung und Panel mit synchronen Startern. */
    private final class Aufbau {
        final DateiDialoge dialoge = new DateiDialoge();
        final TestZwischenablage ablage = new TestZwischenablage();
        final Sitzung sitzung;
        final HauptPanel panel;

        Aufbau() {
            this(synchron());
        }

        Aufbau(DateiStarter starter) {
            this(starter, FesteTexterkennung.leer());
        }

        /** Mit fester Texterkennung für Bilddateien (datei-import-screenshots T-11); nie die echte. */
        Aufbau(DateiStarter starter, Texterkennung erkennung) {
            Object[] teile = edt(() -> {
                Sitzung s = new Sitzung(TextScanner.standard()::scan, ablage, dialoge, erkennung);
                HauptPanel p = new HauptPanel(s, ablage, dialoge, () -> { }, SwingAttrappen.synchron(), starter);
                return new Object[] {s, p};
            });
            sitzung = (Sitzung) teile[0];
            panel = (HauptPanel) teile[1];
        }

        Path datei(String name, String text) throws IOException {
            return Files.writeString(ordner.resolve(name), text, StandardCharsets.UTF_8);
        }

        void oeffnen(Path pfad) {
            dialoge.oeffnenPfade.add(pfad.toString());
            edt(() -> panel.eingabeBereich().oeffnen().doClick());
        }

        void scannen() {
            edt(() -> panel.eingabeBereich().scannen().doClick());
        }

        void speichern(Path ziel) {
            dialoge.speichernPfade.add(ziel.toString());
            edt(() -> panel.kiTextBereich().speichern().doClick());
        }

        String statusmeldung() {
            return edt(() -> ((JLabel) panel.komponente("statusMeldung")).getText());
        }
    }

    // ------------------------------------------------------------------ Laden (AK-4, AK-6, AK-7, AK-76)

    @Test
    void oeffnenLaedtDieDateiInsSchreibgeschuetzteFeldUndZeigtBerichtUndNamen() throws IOException {
        Aufbau a = new Aufbau();
        Path quelle = a.datei("tickets-" + NAMENSMARKE + ".txt", TEXT);

        a.oeffnen(quelle);

        edt(() -> {
            TextBereich eingabe = a.panel.eingabeBereich().eingabe();
            assertEquals(TEXT, eingabe.getText(), "das Feld zeigt den dekodierten Text mit allen Wagenrückläufen");
            assertFalse(eingabe.isEditable(), "im Dateimodus schreibgeschützt");
            assertTrue(a.panel.eingabeBereich().dateianzeige().isVisible());
            assertEquals("tickets-" + NAMENSMARKE + ".txt", a.panel.eingabeBereich().dateianzeige().getText());
            assertTrue(a.panel.eingabeBereich().dateibericht().isVisible());
            assertEquals("Format: Textdatei. Zeichensatz: UTF-8 ohne Kennung. Einheiten: 1.",
                    a.panel.eingabeBereich().dateibericht().getText());
            assertEquals("Datei geladen: Textdatei, 1 Einheit", a.statusmeldung());
        });
    }

    @Test
    void nurDasAnzeigefeldNenntDenDateinamenNieStatusTooltipsOderNamen() throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(a.datei("tickets-" + NAMENSMARKE + ".txt", TEXT));
        a.scannen();
        a.speichern(ordner.resolve("aus-" + NAMENSMARKE + ".txt"));

        edt(() -> {
            JComponent anzeige = a.panel.eingabeBereich().dateianzeige();
            for (Component k : alleKomponenten(a.panel)) {
                if (k == anzeige || k instanceof JTextComponent text && text == a.panel.eingabeBereich().eingabe()) {
                    continue;
                }
                if (k instanceof JComponent c) {
                    assertFalse(String.valueOf(c.getToolTipText()).contains(NAMENSMARKE), c.getName());
                    assertFalse(String.valueOf(c.getAccessibleContext().getAccessibleName()).contains(NAMENSMARKE),
                            c.getName());
                    assertFalse(String.valueOf(c.getAccessibleContext().getAccessibleDescription())
                            .contains(NAMENSMARKE), c.getName());
                }
                if (k instanceof JLabel l) {
                    assertFalse(l.getText().contains(NAMENSMARKE), "Etikett " + l.getName());
                }
                if (k instanceof AbstractButton b) {
                    assertFalse(b.getText().contains(NAMENSMARKE), b.getName());
                }
                if (k instanceof JTextComponent t) {
                    assertFalse(t.getText().contains(NAMENSMARKE), t.getName());
                }
            }
            assertFalse(a.statusmeldung().contains(NAMENSMARKE));
            assertFalse(a.dialoge.fehler.toString().contains(NAMENSMARKE));
            assertFalse(a.panel.toString().contains(NAMENSMARKE));
        });
    }

    @Test
    void dasLadenIstOhneAuswahlOderBeiAbbrechenOhneWirkung() {
        Aufbau a = new Aufbau();

        edt(() -> a.panel.eingabeBereich().oeffnen().doClick());

        edt(() -> {
            assertEquals(1, a.dialoge.auswahlAufrufe);
            assertTrue(a.panel.eingabeBereich().eingabe().isEditable());
            assertFalse(a.panel.eingabeBereich().dateianzeige().isVisible());
            assertFalse(a.panel.eingabeBereich().dateibericht().isVisible());
            assertEquals(Texte.BEREIT, a.statusmeldung());
        });
    }

    @Test
    void eineAbgelehnteDateiAendertDasFeldNichtUndZeigtDenFestenText() throws IOException {
        Aufbau a = new Aufbau();
        edt(() -> a.panel.eingabeBereich().eingabe().setText("eigener Text"));

        // Erweitert durch datei-import-pdf T-5: .pdf wird jetzt angenommen; durch datei-import-screenshots T-10
        // (Kap. 11 Nr. 5): .png ebenso, die abgelehnte Endung ist jetzt .gif
        a.oeffnen(a.datei("x.gif", "%PDF"));

        edt(() -> {
            assertEquals("eigener Text", a.panel.eingabeBereich().eingabe().getText());
            assertTrue(a.panel.eingabeBereich().eingabe().isEditable());
            assertTrue(a.statusmeldung().contains("Format"));
            assertEquals(List.of(a.statusmeldung()), a.dialoge.fehler);
            assertEquals(List.of(), a.dialoge.fragen, "bei M-1 wird nichts gefragt");
        });
    }

    @Test
    void nichtLeresFeldFragtVorDemLaden() throws IOException {
        Aufbau a = new Aufbau();
        edt(() -> a.panel.eingabeBereich().eingabe().setText("eigener Text"));

        a.oeffnen(a.datei("a.txt", TEXT));

        assertEquals(List.of(Rueckfrage.EINGABE_ERSETZEN), a.dialoge.fragen);
        edt(() -> assertEquals(TEXT, a.panel.eingabeBereich().eingabe().getText()));
    }

    // ---------------------------------------------------------------- Scan, Markieren, Speichern (AK-5, AK-49, AK-59)

    @Test
    void scanUndFundInZeile4EinerCrlfDateiImFeldKeinVersatzBeimMarkieren() throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(a.datei("a.txt", TEXT));
        a.scannen();

        edt(() -> {
            TextBereich eingabe = a.panel.eingabeBereich().eingabe();
            int start = TEXT.indexOf("Wort");
            eingabe.select(start, start + "Wort".length());
            a.panel.markieren();
            assertEquals("Wort", eingabe.getSelectedText(), "die Auswahl im Feld passt zum Text mit Wagenrücklauf");
            assertEquals("Erste Zeile\r\nZweite Zeile\r\nMail [[EMAIL_1]]\r\nVierte Zeile [[TEXT_2]]\r\n",
                    a.sitzung.textFuerKi());
        });
    }

    @Test
    void speichernKnopfIstVorDemScanGesperrtMitGrundUndDanachBedienbar() throws IOException {
        Aufbau a = new Aufbau();
        edt(() -> {
            assertFalse(a.panel.kiTextBereich().speichern().isEnabled());
            assertEquals(Texte.ERST_DATEI_OEFFNEN, a.panel.kiTextBereich().speichern().getToolTipText());
        });
        a.oeffnen(a.datei("a.txt", TEXT));
        edt(() -> {
            assertFalse(a.panel.kiTextBereich().speichern().isEnabled());
            assertEquals(Texte.ERST_SCANNEN, a.panel.kiTextBereich().speichern().getToolTipText());
        });
        a.scannen();
        edt(() -> {
            assertTrue(a.panel.kiTextBereich().speichern().isEnabled());
            assertNull(a.panel.kiTextBereich().speichern().getToolTipText());
        });
    }

    @Test
    void speichernSchreibtBereich3UndMeldetOhneNamenUndPfad() throws IOException {
        Aufbau a = new Aufbau();
        Path quelle = a.datei("a.txt", TEXT);
        byte[] vorher = Files.readAllBytes(quelle);
        a.oeffnen(quelle);
        a.scannen();
        Path ziel = ordner.resolve("aus.txt");

        a.speichern(ziel);

        assertEquals(a.sitzung.textFuerKi(), Files.readString(ziel, StandardCharsets.UTF_8));
        assertArrayEquals(vorher, Files.readAllBytes(quelle));
        assertEquals("Datei gespeichert (1 Stelle ersetzt). Die Originaldatei ist unverändert.", a.statusmeldung());
        assertEquals(1, a.sitzung.zeilen().size());
    }

    @Test
    void nachGeaendertemTextImFeldIstSpeichernWiederGesperrtUndDerKnopfSagtWarum() throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(a.datei("a.txt", TEXT));
        a.scannen();

        edt(() -> a.sitzung.eingabeGeaendert());

        edt(() -> {
            assertFalse(a.panel.kiTextBereich().speichern().isEnabled());
            assertEquals(Texte.NEUER_SCAN_NOETIG, a.panel.kiTextBereich().speichern().getToolTipText());
        });
    }

    // ------------------------------------------------ Sperre waehrend der Dateiarbeit (Nachbesserung Durchlauf 2)

    @Test
    void waehrendDerDateiarbeitSindKnoepfeFundlisteUndKuerzelGesperrtUndKeinDialogErscheint() throws IOException {
        Path ziel = ordner.resolve("aus.txt");
        // Laden läuft sofort durch; ein Speicherauftrag bleibt "laufend" (hängt)
        Aufbau c = new Aufbau((sitzung, auftrag) -> {
            if (auftrag.art() == DateiAuftrag.Art.LADEN) {
                synchron().starte(sitzung, auftrag);
            }
        });
        c.oeffnen(c.datei("c.txt", TEXT));
        c.scannen();
        c.dialoge.speichernPfade.add(ziel.toString());
        edt(() -> c.panel.kiTextBereich().speichern().doClick());

        edt(() -> {
            assertFalse(c.panel.kiTextBereich().kopieren().isEnabled());
            assertFalse(c.panel.fundeBereich().alleAnwaehlen().isEnabled());
            assertFalse(c.panel.fundeBereich().markieren().isEnabled());
            assertFalse(c.panel.antwortBereich().zurueckuebersetzen().isEnabled());
            assertFalse(c.panel.antwortBereich().ergebnisKopieren().isEnabled());
            assertFalse(c.panel.eingabeBereich().scannen().isEnabled());
            assertFalse(c.panel.fundeBereich().tabelle().getModel().isCellEditable(0, 0), "Fundliste gesperrt");
            assertEquals(Texte.DATEI_ARBEIT_LAEUFT, c.panel.kiTextBereich().kopieren().getToolTipText());
            int fragen = c.dialoge.fragen.size();
            c.panel.fuerKiKopieren();
            c.panel.alleAnwaehlen();
            assertEquals(fragen, c.dialoge.fragen.size());
            assertEquals(0, c.ablage.gesetzt.size(), "nichts in der Zwischenablage");
        });
        assertFalse(Files.exists(ziel), "der haengende Auftrag hat nichts geschrieben");
    }

    // ------------------------------------------------------------------ Zurücksetzen (AK-6) und Zurückübersetzen

    @Test
    void zuruecksetzenBeendetDenDateimodusUndLeertFeldAnzeigeUndBericht() throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(a.datei("a.txt", TEXT));
        a.scannen();

        edt(() -> {
            a.panel.zuruecksetzen();
            TextBereich eingabe = a.panel.eingabeBereich().eingabe();
            assertEquals("", eingabe.getText());
            assertTrue(eingabe.isEditable(), "wieder bearbeitbar");
            assertFalse(a.panel.eingabeBereich().dateianzeige().isVisible());
            assertEquals("", a.panel.eingabeBereich().dateianzeige().getText());
            assertFalse(a.panel.eingabeBereich().dateibericht().isVisible());
            assertEquals("", a.panel.eingabeBereich().dateibericht().getText());
            assertFalse(a.panel.kiTextBereich().speichern().isEnabled());
        });
        assertTrue(a.sitzung.geladeneDatei().isEmpty());
    }

    @Test
    void dasLadenEinerAnderenDateiZeigtDieNeueUndNichtMehrDieAlte() throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(a.datei("a.txt", TEXT));
        a.scannen();

        a.oeffnen(a.datei("b.txt", "Neuer Text " + MAIL));

        edt(() -> {
            assertEquals("Neuer Text " + MAIL, a.panel.eingabeBereich().eingabe().getText());
            assertEquals("b.txt", a.panel.eingabeBereich().dateianzeige().getText());
            assertFalse(a.panel.kiTextBereich().speichern().isEnabled(), "neue Datei: erst wieder scannen");
            assertEquals("", a.sitzung.textFuerKi());
        });
    }

    @Test
    void zurueckuebersetzenDerDateiUeberDenKnopfStelltDasOriginalHer() throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(a.datei("a.txt", TEXT));
        a.scannen();
        Path ausgabe = ordner.resolve("aus.txt");
        a.speichern(ausgabe);
        edt(() -> assertTrue(a.panel.antwortBereich().dateiZurueck().isEnabled(), "nach dem Speichern bedienbar"));
        Path rueck = ordner.resolve("rueck.txt");
        a.dialoge.oeffnenPfade.add(ausgabe.toString());
        a.dialoge.speichernPfade.add(rueck.toString());

        edt(() -> a.panel.antwortBereich().dateiZurueck().doClick());

        assertEquals(TEXT, Files.readString(rueck, StandardCharsets.UTF_8));
        assertTrue(a.dialoge.fragen.contains(Rueckfrage.KLARTEXT_SPEICHERN));
        edt(() -> {
            assertEquals(TEXT, a.panel.antwortBereich().ergebnis().getText());
            assertTrue(a.statusmeldung().startsWith("Datei gespeichert (1 Stelle zurückübersetzt)"));
        });
    }

    @Test
    void dieAnsichtHaeltNachDemZuruecksetzenKeinenVerweisAufDieDatei() throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(a.datei("a.txt", TEXT));
        java.lang.ref.WeakReference<Object> schwach = new java.lang.ref.WeakReference<>(
                a.sitzung.geladeneDatei().orElseThrow());
        edt(() -> a.panel.zuruecksetzen());

        for (int i = 0; i < 30 && schwach.get() != null; i++) {
            System.gc();
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        assertNull(schwach.get(), "weder Sitzung noch Ansicht halten die geladene Datei");
    }

    // ------------------------------------------------------------------ Hinweis (AK-74) und Funktionen (AK-73)

    /** Umgestellt durch bedienung-aufraeumen T-1 (AK-2): Der Hinweis zur Datei erscheint nur im Dateimodus. */
    @Test
    void derHinweisZurDateiErscheintNurImDateimodusUndNimmtImNormalzustandKeinenPlatz() throws IOException {
        Aufbau a = new Aufbau();
        edt(() -> {
            Hinweistext hinweis = (Hinweistext) a.panel.komponente("hinweisDateien");
            assertFalse(hinweis.isVisible(), "ohne Datei unsichtbar");
            assertEquals("", hinweis.getText());
            Container unten = (Container) a.panel.komponente("untenEingabe");
            assertEquals(0, unten.getPreferredSize().height, "V-1: unsichtbar heißt kein Platz im BoxLayout");
            assertFalse(hinweis.isFocusable());
            assertEquals(Texte.NAME_HINWEIS_DATEIEN, hinweis.getAccessibleContext().getAccessibleName());
        });

        a.oeffnen(a.datei("a.txt", TEXT));
        edt(() -> {
            Hinweistext hinweis = (Hinweistext) a.panel.komponente("hinweisDateien");
            assertTrue(hinweis.isVisible(), "mit Datei sichtbar");
            assertEquals(Texte.HINWEIS_DATEI_TEXT, hinweis.getText());
            assertFalse(hinweis.isFocusable());
        });

        edt(() -> a.panel.zuruecksetzen());
        edt(() -> {
            Hinweistext hinweis = (Hinweistext) a.panel.komponente("hinweisDateien");
            assertFalse(hinweis.isVisible(), "nach dem Zurücksetzen wieder unsichtbar");
            assertEquals("", hinweis.getText());
        });
    }

    @Test
    void jederDateihinweisIstBeiDerMindestbreiteVollstaendigSichtbar() throws IOException {
        Aufbau text = new Aufbau();
        text.oeffnen(text.datei("a.txt", TEXT));
        Aufbau pdf = new Aufbau();
        pdf.oeffnen(Files.write(ordner.resolve("ticket.pdf"), pdfMitKommentar()));
        Aufbau bild = new Aufbau(synchron(), FesteTexterkennung.fest(BILD_TEXT));
        bild.oeffnen(bild("a.png"));
        for (Object[] fall : new Object[][] {{text, Texte.HINWEIS_DATEI_TEXT}, {pdf, Texte.HINWEIS_DATEI_PDF},
                {bild, Texte.HINWEIS_DATEI_BILD}}) {
            Aufbau a = (Aufbau) fall[0];
            String soll = (String) fall[1];
            edt(() -> {
                a.panel.setSize(HauptPanel.MINDESTGROESSE);
                layoutRekursiv(a.panel);
                Hinweistext hinweis = (Hinweistext) a.panel.komponente("hinweisDateien");
                assertEquals(soll, hinweis.getText());
                assertTrue(hinweis.getHeight() >= hinweis.getPreferredSize().height,
                        "Höhe " + hinweis.getHeight() + " gegen " + hinweis.getPreferredSize().height);
                assertTrue(hinweis.getWidth() > 0 && hinweis.getWidth() <= HauptPanel.MINDESTGROESSE.width);
                Container bereich1 = (Container) a.panel.komponente("bereich1");
                assertTrue(hinweis.getY() + hinweis.getHeight() <= bereich1.getHeight(), "bleibt im Bereich 1");
                assertTrue(a.panel.eingabeBereich().eingabe().getHeight() > 0, "das Eingabefeld hat noch Platz");
            });
        }
    }

    // ------------------------------------------------------------------ PDF (datei-import-pdf T-6; AK-7, AK-28, AK-55)

    /** Eine einseitige Prüf-PDF mit einer Adresse und einem Kommentar (löst die Rückfrage aus). */
    private static byte[] pdfMitKommentar() {
        de.skillshield.io.pdf.PdfBaukasten k = de.skillshield.io.pdf.PdfBaukasten.neu();
        de.skillshield.io.pdf.PdfBaukasten.Seite s = k.seite().zeile(50, 800, 12, "Mail " + MAIL)
                .zeile(50, 784, 12, "Dienst neu gestartet");
        k.kommentar(s, "Hinweis", "Autor");
        return k.bytes();
    }

    @Test
    void eineAngenommenePdfZeigtBerichtMitZahlenStatusUndTextImSchreibgeschuetztenFeld() throws IOException {
        Aufbau a = new Aufbau();
        Path quelle = Files.write(ordner.resolve("ticket-" + NAMENSMARKE + ".pdf"), pdfMitKommentar());

        a.oeffnen(quelle);

        edt(() -> {
            assertEquals("Mail " + MAIL + "\nDienst neu gestartet", a.panel.eingabeBereich().eingabe().getText());
            assertFalse(a.panel.eingabeBereich().eingabe().isEditable());
            assertEquals("Datei geladen: PDF-Dokument, 1 Seite", a.statusmeldung());
            String bericht = a.panel.eingabeBereich().dateibericht().getText();
            assertTrue(a.panel.eingabeBereich().dateibericht().isVisible());
            assertTrue(bericht.startsWith("Format: PDF-Dokument. Seiten: 1. "), bericht);
            assertTrue(bericht.contains("Kommentare und Anmerkungen: 1."), bericht);
            assertFalse(bericht.contains(NAMENSMARKE) || bericht.contains("Autor") || bericht.contains(MAIL));
        });
    }

    @Test
    void derPdfBerichtBleibtBisZumVerwerfenSichtbarUndDasSpeichernFragtUndSchreibtEineTxt() throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(Files.write(ordner.resolve("ticket.pdf"), pdfMitKommentar()));
        a.scannen();
        Path ziel = ordner.resolve("aus.txt");

        a.speichern(ziel);

        assertEquals(List.of(Rueckfrage.PDF_NICHT_UEBERNOMMEN), a.dialoge.fragen);
        assertEquals(a.sitzung.textFuerKi(), Files.readString(ziel, StandardCharsets.UTF_8));
        edt(() -> {
            assertTrue(a.statusmeldung().startsWith("Datei gespeichert (1 Stelle ersetzt)"), a.statusmeldung());
            assertTrue(a.panel.eingabeBereich().dateibericht().isVisible(), "der Bericht bleibt sichtbar");
            a.panel.zuruecksetzen();
            assertFalse(a.panel.eingabeBereich().dateibericht().isVisible(), "verworfen: kein Bericht mehr");
        });
    }

    // ------------------------------------------------------------------ Bilder (datei-import-screenshots T-11)

    private static final String BILD_TEXT = "Melder " + MAIL + " meldet Fehler im Dienst";

    private Path bild(String name) throws IOException {
        return Files.write(ordner.resolve(name), BildSitzungHilfe.png());
    }

    @Test
    void waehrendDieTexterkennungLaeuftZeigtDieStatuszeileDenStatusUndOeffnenUndScannenSindGesperrt()
            throws IOException {
        List<DateiAuftrag> gestartet = new ArrayList<>();
        Aufbau a = new Aufbau((sitzung, auftrag) -> gestartet.add(auftrag), FesteTexterkennung.fest(BILD_TEXT));

        a.oeffnen(bild("a.png"));

        assertEquals(1, gestartet.size(), "der Auftrag läuft im Hintergrund (der Starter), nicht im Klick");
        edt(() -> {
            assertEquals("Texterkennung läuft …", a.statusmeldung());
            assertFalse(a.panel.eingabeBereich().oeffnen().isEnabled(), "Datei öffnen gesperrt");
            assertFalse(a.panel.eingabeBereich().scannen().isEnabled(), "Scannen gesperrt");
            assertEquals(Texte.DATEI_ARBEIT_LAEUFT, a.panel.eingabeBereich().oeffnen().getToolTipText());
            int aufrufe = a.dialoge.auswahlAufrufe;
            a.panel.eingabeBereich().oeffnen().doClick();
            assertEquals(aufrufe, a.dialoge.auswahlAufrufe, "kein zweiter Auswahldialog");
        });
        assertEquals(1, gestartet.size(), "kein zweiter Auftrag");

        synchron().starte(a.sitzung, gestartet.get(0));
        edt(() -> {
            assertEquals("Datei geladen: Bild (PNG), 40 × 30 Pixel, 6 Wörter", a.statusmeldung());
            assertTrue(a.panel.eingabeBereich().oeffnen().isEnabled(), "danach wieder frei");
            assertTrue(a.panel.eingabeBereich().dateibericht().getText().startsWith("Format: Bild (PNG)."));
        });
    }

    @Test
    void dasSpeichernEinesBildesFragtZuerstNachDerTexterkennungUndAbbrechenSchreibtNichts() throws IOException {
        Aufbau a = new Aufbau(synchron(), FesteTexterkennung.fest(BILD_TEXT));
        a.oeffnen(bild("a.png"));
        a.scannen();
        Path ziel = ordner.resolve("aus.txt");
        a.dialoge.abbrechenBei = Rueckfrage.TEXTERKENNUNG;

        a.speichern(ziel);

        assertEquals(List.of(Rueckfrage.TEXTERKENNUNG), a.dialoge.fragen);
        assertFalse(Files.exists(ziel), "bei Abbrechen und Esc wird nichts geschrieben");
        assertEquals(1, a.dialoge.speichernPfade.size(), "der Zieldialog hat den Pfad nicht abgeholt");

        a.dialoge.abbrechenBei = null;
        a.dialoge.speichernPfade.clear();
        a.speichern(ziel);

        assertEquals(Rueckfrage.TEXTERKENNUNG, a.dialoge.fragen.get(1), "bei jedem Speichern wieder zuerst");
        assertEquals(a.sitzung.textFuerKi(), Files.readString(ziel, StandardCharsets.UTF_8));
        assertFalse(Files.readString(ziel, StandardCharsets.UTF_8).contains(MAIL));
    }

    @Test
    void derPdfBerichtIstBeiDerMindestbreiteNichtAbgeschnittenUndDieDateifunktionenBleibenBedienbar()
            throws IOException {
        Aufbau a = new Aufbau();
        a.oeffnen(Files.write(ordner.resolve("ticket.pdf"), pdfMitKommentar()));
        edt(() -> {
            a.panel.setSize(HauptPanel.MINDESTGROESSE);
            layoutRekursiv(a.panel);
            Hinweistext bericht = a.panel.eingabeBereich().dateibericht();
            assertTrue(bericht.getHeight() >= bericht.getPreferredSize().height,
                    "Höhe " + bericht.getHeight() + " gegen " + bericht.getPreferredSize().height);
            assertTrue(bericht.getWidth() > 0 && bericht.getWidth() <= HauptPanel.MINDESTGROESSE.width);
            Container bereich1 = (Container) a.panel.komponente("bereich1");
            assertTrue(bericht.getY() + bericht.getHeight() <= bereich1.getHeight(), "bleibt im Bereich 1");
            assertTrue(a.panel.eingabeBereich().eingabe().getHeight() > 0, "das Eingabefeld hat noch Platz");
        });
    }

    private static void layoutRekursiv(Component c) {
        if (c instanceof Container container) {
            container.doLayout();
            for (Component kind : container.getComponents()) {
                layoutRekursiv(kind);
            }
        }
    }

    @Test
    void dieDreiDateiknoepfeHabenBeschriftungNameUndKuerzel() {
        Aufbau a = new Aufbau();
        edt(() -> {
            AbstractButton oeffnen = a.panel.eingabeBereich().oeffnen();
            AbstractButton speichern = a.panel.kiTextBereich().speichern();
            AbstractButton zurueck = a.panel.antwortBereich().dateiZurueck();
            assertEquals(Texte.DATEI_OEFFNEN, oeffnen.getText());
            assertEquals(Texte.DATEI_SPEICHERN, speichern.getText());
            assertEquals(Texte.DATEI_ZURUECKUEBERSETZEN, zurueck.getText());
            assertEquals(Texte.NAME_DATEI_OEFFNEN, oeffnen.getAccessibleContext().getAccessibleName());
            assertEquals(Texte.NAME_DATEI_SPEICHERN, speichern.getAccessibleContext().getAccessibleName());
            assertEquals(Texte.NAME_DATEI_ZURUECKUEBERSETZEN, zurueck.getAccessibleContext().getAccessibleName());
            assertTrue(a.sitzung.bedienzustand().istAktiv(Funktion.DATEI_OEFFNEN));
            assertTrue(oeffnen.isEnabled());
            assertFalse(zurueck.isEnabled());
            assertEquals(Texte.ERST_SCANNEN, zurueck.getToolTipText());
        });
    }
}
