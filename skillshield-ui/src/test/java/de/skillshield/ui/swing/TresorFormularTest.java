package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.logik.Tresorbedienung;
import de.skillshield.ui.swing.TresorFormular.Art;
import de.skillshield.ui.swing.TresorFormular.Ausfuehrung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorZustand;
import java.awt.Component;
import java.awt.datatransfer.Clipboard;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JPasswordField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import org.junit.jupiter.api.Test;

/**
 * Das Formular des Tresors ohne Fenster (tresor-grundlage T-6; AK-3 bis AK-6, AK-11, AK-12, AK-20, AK-30, AK-35):
 * Arten und Felder, Freigabe des Knopfes erst bei gueltigen Passwoertern, Live-Hinweis, leere Felder nach Absenden
 * und Schliessen, "Bitte warten ..." mit angehaltener {@link Ausfuehrung}, gesperrte Bedienelemente, Ergebnis auf dem
 * Ereignis-Thread, Esc-Semantik, kein Kopieren und kein Anzeigeknopf, zugaengliche Namen. Die Handlung laeuft in den
 * Tests auf dem Test-Thread (nie auf dem Ereignis-Thread). Die Zwischenablage des Rechners wird nicht beruehrt.
 *
 * <p>Nur am Fenster pruefbar (nicht hier): der Fokus im ersten Feld beim Oeffnen, die sichtbare Wirkung von
 * {@code showRevealButton: false} unter FlatLaf (misst {@code TresorPasswortFeldMessungTest} in {@code app}), Aussehen
 * und Groesse des Dialogs.
 */
class TresorFormularTest {

    private static final Path QUELLE = Path.of("src", "main", "java", "de", "skillshield", "ui", "swing",
            "TresorFormular.java");

    /** Haelt die Handlung an, bis der Test sie auf seinem eigenen Thread fortsetzt (nie auf dem Ereignis-Thread). */
    private static final class Angehalten implements Ausfuehrung {
        Supplier<?> hintergrund;
        Consumer<Object> ergebnis;
        Consumer<Throwable> fehler;
        int aufrufe;

        @Override
        @SuppressWarnings("unchecked")
        public <T> void ausfuehren(Supplier<T> h, Consumer<T> e, Consumer<Throwable> f) {
            aufrufe++;
            hintergrund = h;
            ergebnis = (Consumer<Object>) (Consumer<?>) e;
            fehler = f;
        }

        boolean angehalten() {
            return hintergrund != null;
        }

        /** Fuehrt die Handlung auf dem Test-Thread aus und liefert das Ergebnis auf dem Ereignis-Thread ab. */
        void fortsetzen() {
            Supplier<?> h = hintergrund;
            Consumer<Object> e = ergebnis;
            Consumer<Throwable> f = fehler;
            hintergrund = null;
            Object ergebnisWert = null;
            Throwable ausnahme = null;
            try {
                ergebnisWert = h.get();
            } catch (RuntimeException ex) {
                ausnahme = ex;
            }
            Object wert = ergebnisWert;
            Throwable fehlerWert = ausnahme;
            edt(() -> {
                if (fehlerWert != null) {
                    f.accept(fehlerWert);
                } else {
                    e.accept(wert);
                }
            });
        }
    }

    /** Ein Formular mit Zaehlern fuer Erfolg und Gegenwahl. */
    private static final class Probe {
        final Angehalten ausfuehrung = new Angehalten();
        final AtomicInteger erfolge = new AtomicInteger();
        final AtomicInteger gegenwahlen = new AtomicInteger();
        final AtomicBoolean erfolgAufEdt = new AtomicBoolean();
        final Tresorbedienung bedienung;
        final TresorFormular formular;

        Probe(Art art, Tresor tresor) {
            bedienung = new Tresorbedienung(tresor);
            formular = edt(() -> new TresorFormular(art, bedienung, Texte.ABBRECHEN, ausfuehrung, () -> {
                erfolge.incrementAndGet();
                erfolgAufEdt.set(SwingUtilities.isEventDispatchThread());
            }, gegenwahlen::incrementAndGet));
        }

        /** Tippt das Passwort Zeichen fuer Zeichen ein (nie ein String aus dem Passwort) und leert den Puffer. */
        void tippe(int feld, char[] passwort) {
            edt(() -> {
                JPasswordField f = formular.felder().get(feld);
                f.setText("");
                try {
                    for (char c : passwort) {
                        f.getDocument().insertString(f.getDocument().getLength(), Character.toString(c), null);
                    }
                } catch (BadLocationException e) {
                    throw new IllegalStateException(e);
                }
            });
            Arrays.fill(passwort, '\0');
        }

        void absenden() {
            edt(formular::absenden);
        }
    }

    private static boolean allesNull(Document dokument) throws BadLocationException {
        String text = dokument.getText(0, dokument.getLength());
        return text.chars().allMatch(c -> c == 0);
    }

    // ------------------------------------------------------------------------------------ Arten, Felder, Namen

    @Test
    void arten_habenDieFelderDesPlans() {
        assertEquals(List.of("Passwort", "Passwort wiederholen"), feldNamen(Art.EINRICHTEN));
        assertEquals(List.of("Passwort"), feldNamen(Art.ENTSPERREN));
        assertEquals(List.of("Bisheriges Passwort", "Neues Passwort", "Neues Passwort wiederholen"),
                feldNamen(Art.AENDERN));
        assertEquals(List.of("Neues Passwort", "Neues Passwort wiederholen"), feldNamen(Art.ZURUECKSETZEN));
    }

    private static List<String> feldNamen(Art art) {
        Probe p = new Probe(art, Tresor.ohneDatei());
        return edt(() -> p.formular.felder().stream()
                .map(f -> f.getAccessibleContext().getAccessibleName()).toList());
    }

    @Test
    void titelUndHauptknopf_jeArtMitFestemText() {
        assertEquals("Tresor einrichten", TresorFormular.titel(Art.EINRICHTEN));
        assertEquals("Tresor entsperren", TresorFormular.titel(Art.ENTSPERREN));
        assertEquals("Passwort ändern", TresorFormular.titel(Art.AENDERN));
        assertEquals("Tresor zurücksetzen", TresorFormular.titel(Art.ZURUECKSETZEN));
        for (Art art : Art.values()) {
            Probe p = new Probe(art, Tresor.ohneDatei());
            edt(() -> {
                assertFalse(p.formular.hauptKnopf().getText().isBlank());
                assertEquals(p.formular.hauptKnopf().getText(),
                        p.formular.hauptKnopf().getAccessibleContext().getAccessibleName());
                assertEquals(Texte.ABBRECHEN, p.formular.gegenKnopf().getText());
                assertEquals(TresorFormular.titel(art), p.formular.getAccessibleContext().getAccessibleName());
            });
        }
        assertEquals("Entsperren", edt(() -> new Probe(Art.ENTSPERREN, Tresor.ohneDatei())
                .formular.hauptKnopf().getText()));
    }

    @Test
    void zugaenglicheNamen_anFeldernEtikettenHinweisenUndWartehinweis() {
        for (Art art : Art.values()) {
            Probe p = new Probe(art, Tresor.ohneDatei());
            edt(() -> {
                for (JPasswordField feld : p.formular.felder()) {
                    assertNotNull(feld.getName());
                    assertFalse(feld.getAccessibleContext().getAccessibleName().isBlank());
                }
                assertEquals(Texte.NAME_REGELHINWEIS,
                        p.formular.hinweisFlaeche().getAccessibleContext().getAccessibleName());
                assertEquals(Texte.NAME_TRESORMELDUNG,
                        p.formular.meldungFlaeche().getAccessibleContext().getAccessibleName());
                assertEquals(Texte.NAME_BITTE_WARTEN,
                        p.formular.wartenEtikett().getAccessibleContext().getAccessibleName());
            });
        }
    }

    @Test
    void bedienreihenfolge_felderDannHauptknopfDannGegenknopf() {
        for (Art art : Art.values()) {
            Probe p = new Probe(art, Tresor.ohneDatei());
            edt(() -> {
                p.formular.setSize(p.formular.getPreferredSize());
                p.formular.doLayout();
                List<Component> elemente = p.formular.bedienelemente();
                assertEquals(p.formular.felder().size() + 2, elemente.size());
                assertEquals(p.formular.felder().get(0), elemente.get(0), "erstes Feld zuerst (AK-35)");
                int letzteZeile = -1;
                for (Component c : elemente.subList(0, elemente.size() - 2)) {
                    assertTrue(c.getY() > letzteZeile, "Felder untereinander in Reihenfolge");
                    letzteZeile = c.getY();
                }
                assertEquals(p.formular.hauptKnopf(), elemente.get(elemente.size() - 2));
                assertEquals(p.formular.gegenKnopf(), elemente.get(elemente.size() - 1));
                p.formular.fokusErstesFeld();
            });
        }
    }

    // ------------------------------------------------------------------------------------ Freigabe, Live-Hinweis

    @Test
    void einrichten_knopfErstBeiGueltigenPasswoertern_mitLiveHinweis() {
        Probe p = new Probe(Art.EINRICHTEN, Tresor.ohneDatei());
        assertFalse(edt(() -> p.formular.hauptKnopf().isEnabled()));
        assertEquals(Texte.PASSWORT_LEER, p.formular.hinweisText());

        p.tippe(0, TresorTestAufbau.passwortZuKurz());
        assertEquals(Texte.PASSWORT_ZU_KURZ, p.formular.hinweisText());
        assertEquals(Texte.PASSWORT_ZU_KURZ, edt(() -> p.formular.hinweisFlaeche().getText()));
        assertFalse(edt(() -> p.formular.hauptKnopf().isEnabled()));

        p.tippe(0, TresorTestAufbau.passwortA());
        assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND, p.formular.hinweisText());
        assertFalse(edt(() -> p.formular.hauptKnopf().isEnabled()));

        p.tippe(1, TresorTestAufbau.passwortB());
        assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND, p.formular.hinweisText());
        assertFalse(edt(() -> p.formular.hauptKnopf().isEnabled()));

        p.tippe(1, TresorTestAufbau.passwortA());
        assertEquals("", p.formular.hinweisText());
        assertTrue(edt(() -> p.formular.hauptKnopf().isEnabled()));

        p.tippe(0, TresorTestAufbau.passwortZuLang());
        p.tippe(1, TresorTestAufbau.passwortZuLang());
        assertEquals(Texte.PASSWORT_ZU_LANG, p.formular.hinweisText());
        assertFalse(edt(() -> p.formular.hauptKnopf().isEnabled()));
    }

    @Test
    void aendernUndZuruecksetzen_pruefenDasNeuePasswortMitDerWiederholung() {
        Probe aendern = new Probe(Art.AENDERN, Tresor.ohneDatei());
        assertFalse(edt(() -> aendern.formular.hauptKnopf().isEnabled()));
        aendern.tippe(0, TresorTestAufbau.passwortA());
        aendern.tippe(1, TresorTestAufbau.passwortB());
        assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND, aendern.formular.hinweisText());
        aendern.tippe(2, TresorTestAufbau.passwortB());
        assertEquals("", aendern.formular.hinweisText());
        assertTrue(edt(() -> aendern.formular.hauptKnopf().isEnabled()));

        Probe zuruecksetzen = new Probe(Art.ZURUECKSETZEN, Tresor.ohneDatei());
        zuruecksetzen.tippe(0, TresorTestAufbau.passwortZuKurz());
        assertEquals(Texte.PASSWORT_ZU_KURZ, zuruecksetzen.formular.hinweisText());
        assertFalse(edt(() -> zuruecksetzen.formular.hauptKnopf().isEnabled()));
        zuruecksetzen.tippe(0, TresorTestAufbau.passwortC());
        zuruecksetzen.tippe(1, TresorTestAufbau.passwortC());
        assertTrue(edt(() -> zuruecksetzen.formular.hauptKnopf().isEnabled()));
    }

    @Test
    void entsperren_knopfImmerBedienbar_keinLiveHinweis() {
        Probe p = new Probe(Art.ENTSPERREN, TresorTestAufbau.gesperrt());
        assertTrue(edt(() -> p.formular.hauptKnopf().isEnabled()), "auch ein leeres Passwort wird abgesendet (AK-6)");
        assertEquals("", p.formular.hinweisText());
        p.tippe(0, TresorTestAufbau.passwortZuKurz());
        assertEquals("", p.formular.hinweisText());
        assertTrue(edt(() -> p.formular.hauptKnopf().isEnabled()));
    }

    @Test
    void absendenOhneFreigabe_tutNichts() {
        Probe p = new Probe(Art.EINRICHTEN, Tresor.ohneDatei());
        p.tippe(0, TresorTestAufbau.passwortZuKurz());
        p.absenden();
        assertEquals(0, p.ausfuehrung.aufrufe);
        assertFalse(p.bedienung.handlungLaeuft());
    }

    // ------------------------------------------------------------------------------------ Absenden

    @Test
    void absenden_leertDieFelder_undUeberschreibtDasAlteDokument() throws BadLocationException {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        p.tippe(0, TresorTestAufbau.passwortA());
        p.tippe(1, TresorTestAufbau.passwortA());
        List<Document> alt = edt(() -> p.formular.felder().stream().map(JPasswordField::getDocument).toList());
        int laenge = alt.get(0).getLength();
        assertTrue(laenge > 0);

        p.absenden();

        assertTrue(p.ausfuehrung.angehalten());
        edt(() -> {
            for (int i = 0; i < 2; i++) {
                JPasswordField feld = p.formular.felder().get(i);
                assertEquals(0, feld.getPassword().length, "Feld leer");
                assertNotSame(alt.get(i), feld.getDocument(), "neues Dokument");
            }
        });
        for (Document d : alt) {
            assertEquals(laenge, d.getLength());
            assertTrue(allesNull(d), "altes Dokument mit Nullzeichen ueberschrieben");
        }
        p.ausfuehrung.fortsetzen();
        assertEquals(1, p.erfolge.get());
    }

    @Test
    void absenden_zeigtBitteWarten_undSperrtAlleBedienelemente() {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        p.tippe(0, TresorTestAufbau.passwortA());
        p.tippe(1, TresorTestAufbau.passwortA());
        p.absenden();

        edt(() -> {
            assertEquals(Texte.BITTE_WARTEN, p.formular.wartenEtikett().getText());
            assertTrue(p.formular.beschaeftigt());
            for (Component c : p.formular.bedienelemente()) {
                assertFalse(c.isEnabled(), "gesperrt: " + c.getName());
            }
        });
        assertTrue(p.bedienung.handlungLaeuft());

        p.ausfuehrung.fortsetzen();
        assertFalse(p.bedienung.handlungLaeuft());
        edt(() -> assertEquals("", p.formular.wartenEtikett().getText()));
    }

    @Test
    void waehrendDerHandlung_sindEscGegenknopfUndZweitesAbsendenWirkungslos() {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        p.tippe(0, TresorTestAufbau.passwortA());
        p.tippe(1, TresorTestAufbau.passwortA());
        p.absenden();

        edt(() -> {
            Action esc = p.formular.getActionMap().get(TresorFormular.ESC_AKTION);
            esc.actionPerformed(null);
            p.formular.gegenKnopf().doClick();
            p.formular.gegenwahl();
            p.formular.absenden();
        });
        assertEquals(0, p.gegenwahlen.get(), "waehrend der Ableitung ist jede Gegenwahl gesperrt");
        assertEquals(1, p.ausfuehrung.aufrufe);

        p.ausfuehrung.fortsetzen();
        assertEquals(1, p.erfolge.get());
    }

    /**
     * Mit der angehaltenen Ausfuehrung: Das Formular wendet das Ergebnis an, wenn die Ausfuehrung es abliefert (hier
     * auf dem Ereignis-Thread); die Thread-Eigenschaften der echten Ausfuehrung pruefen die Tests von
     * {@code imHintergrund()} weiter unten, nicht dieser.
     */
    @Test
    void ergebnisDerAngehaltenenAusfuehrung_wirdAngewendet_erfolgLaeuftAufDemEreignisThread() {
        Probe p = new Probe(Art.ENTSPERREN, TresorTestAufbau.gesperrt());
        p.tippe(0, TresorTestAufbau.passwortA());
        p.absenden();
        p.ausfuehrung.fortsetzen();
        assertEquals(1, p.erfolge.get());
        assertTrue(p.erfolgAufEdt.get(), "der Erfolg wird auf dem Ereignis-Thread gemeldet");
        assertEquals(TresorZustand.ENTSPERRT, p.bedienung.tresor().zustand());
    }

    // ------------------------------------------------------------------ Die echte Ausfuehrung (SwingWorker, AK-20)

    @Test
    void imHintergrund_hintergrundNichtAufDemEreignisThread_ergebnisUndFehlerAufDemEreignisThread() throws Exception {
        Ausfuehrung ausfuehrung = TresorFormular.imHintergrund();
        AtomicBoolean hintergrundAufEdt = new AtomicBoolean(true);
        AtomicBoolean ergebnisAufEdt = new AtomicBoolean(false);
        AtomicReference<Object> ergebnis = new AtomicReference<>();
        CountDownLatch fertig = new CountDownLatch(1);

        ausfuehrung.ausfuehren(() -> {
            hintergrundAufEdt.set(SwingUtilities.isEventDispatchThread());
            return "Ergebnis";
        }, wert -> {
            ergebnisAufEdt.set(SwingUtilities.isEventDispatchThread());
            ergebnis.set(wert);
            fertig.countDown();
        }, fehler -> fertig.countDown());

        assertTrue(fertig.await(20, TimeUnit.SECONDS), "das Ergebnis kommt an");
        assertFalse(hintergrundAufEdt.get(), "(a) die Handlung laeuft nicht auf dem Ereignis-Thread");
        assertTrue(ergebnisAufEdt.get(), "(b) das Ergebnis kommt auf dem Ereignis-Thread an");
        assertEquals("Ergebnis", ergebnis.get());
    }

    @Test
    void imHintergrund_eineAusnahmeImHintergrundErreichtDenFehlerConsumerAufDemEreignisThread() throws Exception {
        Ausfuehrung ausfuehrung = TresorFormular.imHintergrund();
        AtomicBoolean fehlerAufEdt = new AtomicBoolean(false);
        AtomicBoolean ergebnisGerufen = new AtomicBoolean(false);
        AtomicReference<Throwable> fehler = new AtomicReference<>();
        CountDownLatch fertig = new CountDownLatch(1);

        ausfuehrung.<String>ausfuehren(() -> {
            throw new IllegalStateException("Marke");
        }, wert -> {
            ergebnisGerufen.set(true);
            fertig.countDown();
        }, ursache -> {
            fehlerAufEdt.set(SwingUtilities.isEventDispatchThread());
            fehler.set(ursache);
            fertig.countDown();
        });

        assertTrue(fertig.await(20, TimeUnit.SECONDS), "der Fehler kommt an");
        assertFalse(ergebnisGerufen.get());
        assertTrue(fehlerAufEdt.get(), "(b) der Fehler kommt auf dem Ereignis-Thread an");
        assertTrue(fehler.get() instanceof IllegalStateException, "(c) die urspruengliche Ausnahme, nicht ihre Huelle");
    }

    @Test
    void imHintergrund_ueberDasFormular_ableitungUndSchreibenLaufenNieAufDemEreignisThread() throws Exception {
        TresorTestAufbau.Aussenwelt welt = new TresorTestAufbau.Aussenwelt(TresorTestAufbau.ablageMitTresor());
        Tresorbedienung bedienung = new Tresorbedienung(welt.tresor());
        assertTrue(bedienung.entsperren(TresorTestAufbau.passwortA()).erfolg());
        int schreibungenVorher = welt.schreibungen();
        CountDownLatch fertig = new CountDownLatch(1);
        AtomicBoolean erfolgAufEdt = new AtomicBoolean(false);
        TresorFormular formular = edt(() -> new TresorFormular(Art.AENDERN, bedienung, Texte.ABBRECHEN,
                TresorFormular.imHintergrund(), () -> {
                    erfolgAufEdt.set(SwingUtilities.isEventDispatchThread());
                    fertig.countDown();
                }, () -> { }));
        edt(() -> {
            tippeInFeld(formular, 0, TresorTestAufbau.passwortA());
            tippeInFeld(formular, 1, TresorTestAufbau.passwortB());
            tippeInFeld(formular, 2, TresorTestAufbau.passwortB());
            formular.absenden();
            assertTrue(formular.beschaeftigt());
        });
        assertTrue(fertig.await(60, TimeUnit.SECONDS), "die Handlung ist fertig");
        assertTrue(erfolgAufEdt.get());
        assertTrue(welt.schreibungen() > schreibungenVorher, "das Passwort wurde geschrieben");
        assertEquals(0, welt.zugriffeAufEdt(), "kein Lesen und kein Schreiben der Datei auf dem Ereignis-Thread");
        assertFalse(bedienung.handlungLaeuft());
    }

    private static void tippeInFeld(TresorFormular formular, int feld, char[] passwort) {
        JPasswordField f = formular.felder().get(feld);
        try {
            for (char c : passwort) {
                f.getDocument().insertString(f.getDocument().getLength(), Character.toString(c), null);
            }
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
        Arrays.fill(passwort, '\0');
    }

    // ------------------------------------------------------------------ Zeichen ab U+0300 (Nachtrag zu T-4, Punkt 4)

    @Test
    void zeichenAbU0300_liveHinweisLeer_knopfFreiBeiNichtLeeremPasswort_felderUnveraendert() {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        p.tippe(0, TresorTestAufbau.passwortUmlaute());
        assertEquals("", p.formular.hinweisText(), "keine Pruefung moeglich, also kein Hinweis");
        assertTrue(edt(() -> p.formular.hauptKnopf().isEnabled()));
        p.tippe(1, TresorTestAufbau.passwortUmlaute());
        assertEquals("", p.formular.hinweisText());
        assertTrue(edt(() -> p.formular.hauptKnopf().isEnabled()));
        char[] soll = TresorTestAufbau.passwortUmlaute();
        edt(() -> {
            for (JPasswordField feld : p.formular.felder()) {
                char[] ist = feld.getPassword();
                assertTrue(Arrays.equals(soll, ist), "Feld unveraendert: " + feld.getName());
                Arrays.fill(ist, '\0');
            }
        });
    }

    @Test
    void zeichenAbU0300_leeresPasswort_knopfBleibtGesperrt() {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        p.tippe(1, TresorTestAufbau.passwortUmlaute());
        assertFalse(edt(() -> p.formular.hauptKnopf().isEnabled()));
        p.tippe(0, TresorTestAufbau.passwortUmlaute());
        assertTrue(edt(() -> p.formular.hauptKnopf().isEnabled()));
        edt(() -> p.formular.felder().get(0).setText(""));
        assertFalse(edt(() -> p.formular.hauptKnopf().isEnabled()));
    }

    @Test
    void zeichenAbU0300_absendenGelingtBeiGleicherWiederholung() {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        p.tippe(0, TresorTestAufbau.passwortUmlaute());
        p.tippe(1, TresorTestAufbau.passwortUmlaute());
        p.absenden();
        p.ausfuehrung.fortsetzen();
        assertEquals(1, p.erfolge.get());
        assertEquals(TresorZustand.ENTSPERRT, p.bedienung.tresor().zustand());
    }

    @Test
    void zeichenAbU0300_abweichendeWiederholungWirdErstBeimAbsendenGemeldet() {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        p.tippe(0, TresorTestAufbau.passwortUmlaute());
        p.tippe(1, TresorTestAufbau.passwortA());
        assertEquals("", p.formular.hinweisText(), "live noch kein Hinweis");
        assertTrue(edt(() -> p.formular.hauptKnopf().isEnabled()));
        p.absenden();
        p.ausfuehrung.fortsetzen();
        assertEquals(0, p.erfolge.get());
        assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND, p.formular.meldungText());
        assertEquals(TresorZustand.KEIN_TRESOR, p.bedienung.tresor().zustand());
    }

    @Test
    void dateiInzwischenFort_zeigtDieMeldungNichtMehrVorhanden() {
        TresorTestAufbau.Aussenwelt welt = new TresorTestAufbau.Aussenwelt(TresorTestAufbau.ablageMitTresor());
        Probe p = new Probe(Art.ENTSPERREN, welt.tresor());
        welt.loeschen();
        p.tippe(0, TresorTestAufbau.passwortA());
        p.absenden();
        p.ausfuehrung.fortsetzen();
        assertEquals(Texte.TRESOR_NICHT_MEHR_VORHANDEN, p.formular.meldungText());
        assertEquals(0, p.erfolge.get());
    }

    @Test
    void ergebnisFehler_zeigtFesteMeldung_felderBleibenLeer_bedienungWiederFrei() {
        Probe p = new Probe(Art.ENTSPERREN, TresorTestAufbau.gesperrt());
        p.tippe(0, TresorTestAufbau.passwortB());
        p.absenden();
        p.ausfuehrung.fortsetzen();

        assertEquals(0, p.erfolge.get());
        assertEquals(Texte.PASSWORT_FALSCH, p.formular.meldungText());
        edt(() -> {
            assertEquals(Texte.KENNZEICHEN_FEHLER + Texte.PASSWORT_FALSCH, p.formular.meldungFlaeche().getText());
            assertEquals(0, p.formular.felder().get(0).getPassword().length);
            assertTrue(p.formular.felder().get(0).isEnabled());
            assertTrue(p.formular.hauptKnopf().isEnabled());
            assertTrue(p.formular.gegenKnopf().isEnabled());
        });
        assertFalse(p.bedienung.handlungLaeuft());
        assertEquals(TresorZustand.GESPERRT, p.bedienung.tresor().zustand());
    }

    @Test
    void ausnahmeInDerHandlung_zeigtNurKlassennamen_nieDenText() {
        Probe p = new Probe(Art.ENTSPERREN, TresorTestAufbau.gesperrt());
        p.tippe(0, TresorTestAufbau.passwortA());
        p.absenden();
        p.ausfuehrung.hintergrund = () -> {
            throw new IllegalStateException("Geheimtext " + TresorTestAufbau.marke());
        };
        p.ausfuehrung.fortsetzen();
        assertFalse(p.formular.meldungText().contains(TresorTestAufbau.marke()));
        assertFalse(p.formular.meldungText().contains("Geheimtext"));
        assertFalse(p.formular.meldungText().isBlank());
        assertFalse(p.bedienung.handlungLaeuft());
        assertEquals(0, p.erfolge.get());
    }

    @Test
    void ausfuehrungWirftBeimStart_wirdAlsFehlerGemeldet_bedienungFrei() {
        Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.gesperrt());
        Ausfuehrung kaputt = new Ausfuehrung() {
            @Override
            public <T> void ausfuehren(Supplier<T> h, Consumer<T> e, Consumer<Throwable> f) {
                throw new IllegalStateException("Marke " + TresorTestAufbau.marke());
            }
        };
        TresorFormular formular = edt(() -> new TresorFormular(Art.ENTSPERREN, bedienung, Texte.ABBRECHEN, kaputt,
                () -> { }, () -> { }));
        edt(() -> formular.absenden());
        assertFalse(bedienung.handlungLaeuft());
        assertFalse(formular.meldungText().contains(TresorTestAufbau.marke()));
        assertFalse(formular.meldungText().isBlank());
        assertTrue(edt(() -> formular.hauptKnopf().isEnabled()));
    }

    @Test
    void aendern_ueberDasFormular_aendertDasPasswort() {
        Probe p = new Probe(Art.AENDERN, TresorTestAufbau.entsperrtLeer());
        p.tippe(0, TresorTestAufbau.passwortA());
        p.tippe(1, TresorTestAufbau.passwortB());
        p.tippe(2, TresorTestAufbau.passwortB());
        p.absenden();
        p.ausfuehrung.fortsetzen();
        assertEquals(1, p.erfolge.get());
        assertTrue(p.bedienung.sperren());
        assertTrue(p.bedienung.entsperren(TresorTestAufbau.passwortB()).erfolg());
    }

    @Test
    void zuruecksetzen_ueberDasFormular_richtetNeuEin() {
        Probe p = new Probe(Art.ZURUECKSETZEN, TresorTestAufbau.nichtLesbar());
        p.tippe(0, TresorTestAufbau.passwortC());
        p.tippe(1, TresorTestAufbau.passwortC());
        p.absenden();
        p.ausfuehrung.fortsetzen();
        assertEquals(1, p.erfolge.get());
        assertEquals(TresorZustand.ENTSPERRT, p.bedienung.tresor().zustand());
    }

    // ------------------------------------------------------------------------------------ Gegenwahl, Esc

    @Test
    void esc_istBelegtUndWirktWieDerGegenknopf() {
        Probe p = new Probe(Art.EINRICHTEN, Tresor.ohneDatei());
        KeyStroke esc = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
        assertEquals(TresorFormular.ESC_AKTION,
                p.formular.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(esc));
        edt(() -> p.formular.getActionMap().get(TresorFormular.ESC_AKTION).actionPerformed(null));
        assertEquals(1, p.gegenwahlen.get());
    }

    @Test
    void gegenwahl_leertDieFelder() throws BadLocationException {
        Probe p = new Probe(Art.EINRICHTEN, Tresor.ohneDatei());
        p.tippe(0, TresorTestAufbau.passwortA());
        p.tippe(1, TresorTestAufbau.passwortA());
        List<Document> alt = edt(() -> p.formular.felder().stream().map(JPasswordField::getDocument).toList());
        edt(() -> p.formular.gegenKnopf().doClick());
        assertEquals(1, p.gegenwahlen.get());
        edt(() -> p.formular.felder().forEach(f -> assertEquals(0, f.getPassword().length)));
        for (Document d : alt) {
            assertTrue(allesNull(d));
        }
    }

    @Test
    void startdialog_gegenwahlEscUndSchliessen_sindOhneTresorFortfahren() {
        for (int weg = 0; weg < 3; weg++) {
            Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.keinTresor());
            AtomicInteger geschlossen = new AtomicInteger();
            TresorFormular formular = edt(() -> TresorDialog.start(Art.EINRICHTEN, bedienung, new Angehalten(),
                    () -> { }, geschlossen::incrementAndGet));
            assertEquals(Texte.OHNE_TRESOR_FORTFAHREN, edt(() -> formular.gegenKnopf().getText()));
            final int gewaehlt = weg;
            edt(() -> {
                switch (gewaehlt) {
                    case 0 -> formular.gegenKnopf().doClick();
                    case 1 -> formular.getActionMap().get(TresorFormular.ESC_AKTION).actionPerformed(null);
                    default -> formular.gegenwahl();
                }
            });
            assertEquals(TresorZustand.OHNE_TRESOR_FORTGEFAHREN, bedienung.tresor().zustand(), "Weg " + weg);
            assertEquals(1, geschlossen.get(), "Weg " + weg);
        }
    }

    @Test
    void statuszeile_gegenwahlEscUndSchliessen_sindAbbrechen_derZustandBleibt() {
        for (int weg = 0; weg < 3; weg++) {
            Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.gesperrt());
            AtomicInteger geschlossen = new AtomicInteger();
            TresorFormular formular = edt(() -> TresorDialog.statuszeile(Art.ENTSPERREN, bedienung, new Angehalten(),
                    () -> { }, geschlossen::incrementAndGet));
            assertEquals(Texte.ABBRECHEN, edt(() -> formular.gegenKnopf().getText()));
            final int gewaehlt = weg;
            edt(() -> {
                switch (gewaehlt) {
                    case 0 -> formular.gegenKnopf().doClick();
                    case 1 -> formular.getActionMap().get(TresorFormular.ESC_AKTION).actionPerformed(null);
                    default -> formular.gegenwahl();
                }
            });
            assertEquals(TresorZustand.GESPERRT, bedienung.tresor().zustand(), "Weg " + weg);
            assertEquals(1, geschlossen.get(), "Weg " + weg);
        }
    }

    @Test
    void statuszeileEinrichten_gegenwahlEscUndSchliessen_sindAbbrechen_keinTresorUndNichtOhneTresorFortgefahren() {
        for (int weg = 0; weg < 3; weg++) {
            Tresorbedienung bedienung = new Tresorbedienung(TresorTestAufbau.keinTresor());
            AtomicInteger geschlossen = new AtomicInteger();
            TresorFormular formular = edt(() -> TresorDialog.statuszeile(Art.EINRICHTEN, bedienung, new Angehalten(),
                    () -> { }, geschlossen::incrementAndGet));
            assertEquals(Texte.ABBRECHEN, edt(() -> formular.gegenKnopf().getText()));
            final int gewaehlt = weg;
            edt(() -> {
                switch (gewaehlt) {
                    case 0 -> formular.gegenKnopf().doClick();
                    case 1 -> formular.getActionMap().get(TresorFormular.ESC_AKTION).actionPerformed(null);
                    default -> formular.gegenwahl();
                }
            });
            assertEquals(TresorZustand.KEIN_TRESOR, bedienung.tresor().zustand(), "Weg " + weg);
            assertEquals(1, geschlossen.get(), "Weg " + weg);
        }
    }

    // ------------------------------------------------------------------ Kein Kopieren, kein Anzeigeknopf

    @Test
    void passwortfelder_erlaubenKeinKopierenUndAusschneiden_nichtsGelangtInEineZwischenablage() {
        for (Art art : Art.values()) {
            Probe p = new Probe(art, Tresor.ohneDatei());
            for (int i = 0; i < p.formular.felder().size(); i++) {
                p.tippe(i, TresorTestAufbau.passwortA());
            }
            edt(() -> {
                for (JPasswordField feld : p.formular.felder()) {
                    // Nur wenn Kopieren ausgeschlossen ist, sind copy() und cut() ohne Zugriff auf die Zwischenablage.
                    assertNotEquals(Boolean.TRUE, feld.getClientProperty("JPasswordField.cutCopyAllowed"));
                    feld.selectAll();
                    Clipboard eigene = new Clipboard("test");
                    TransferHandler handler = feld.getTransferHandler();
                    if (handler != null) {
                        assertEquals(TransferHandler.NONE, handler.getSourceActions(feld));
                        handler.exportToClipboard(feld, eigene, TransferHandler.COPY);
                        handler.exportToClipboard(feld, eigene, TransferHandler.MOVE);
                        handler.exportToClipboard(feld, eigene, TransferHandler.COPY_OR_MOVE);
                    }
                    assertNull(eigene.getContents(null), "kein Passwort in der Zwischenablage");

                    // copy() und cut() selbst: ein Spaeher am Transfer-Handler sieht, ob je exportiert wuerde.
                    Spaeher spaeher = new Spaeher(handler);
                    feld.setTransferHandler(spaeher);
                    feld.copy();
                    feld.cut();
                    feld.setTransferHandler(handler);
                    assertEquals(0, spaeher.exporte, "copy() und cut() exportieren nichts");
                    assertNull(eigene.getContents(null), "auch nach copy() und cut() ist die Ablage leer");
                    char[] ist = feld.getPassword();
                    assertTrue(Arrays.equals(TresorTestAufbau.passwortA(), ist), "cut() hat nichts entfernt");
                    assertEquals(ist.length, feld.getSelectionEnd() - feld.getSelectionStart(), "Auswahl bleibt");
                    Arrays.fill(ist, '\0');
                }
            });
        }
    }

    /** Zaehlt jeden Export in eine Zwischenablage und reicht sonst an den echten Handler weiter. */
    private static final class Spaeher extends TransferHandler {
        private final TransferHandler echt;
        int exporte;

        Spaeher(TransferHandler echt) {
            this.echt = echt;
        }

        @Override
        public int getSourceActions(JComponent c) {
            return echt == null ? TransferHandler.NONE : echt.getSourceActions(c);
        }

        @Override
        public void exportToClipboard(JComponent comp, Clipboard clip, int action) {
            exporte++;
        }
    }

    @Test
    void passwortfelder_habenDenAnzeigeknopfAusdruecklichAbgeschaltet() {
        assertEquals("FlatLaf.style", TresorFormular.STIL_SCHLUESSEL);
        assertEquals("showRevealButton: false", TresorFormular.STIL_OHNE_ANZEIGEKNOPF);
        for (Art art : Art.values()) {
            Probe p = new Probe(art, Tresor.ohneDatei());
            edt(() -> {
                assertFalse(p.formular.felder().isEmpty());
                for (JPasswordField feld : p.formular.felder()) {
                    assertEquals("showRevealButton: false", feld.getClientProperty("FlatLaf.style"),
                            art + " " + feld.getName());
                }
            });
        }
    }

    @Test
    void passwortfelder_zeigenPunkteStattZeichen() {
        Probe p = new Probe(Art.EINRICHTEN, Tresor.ohneDatei());
        edt(() -> {
            for (JPasswordField feld : p.formular.felder()) {
                assertTrue(feld.echoCharIsSet());
            }
        });
    }

    // ------------------------------------------------------------------------------------ Quelltext, toString

    @Test
    void quelltext_liestKeinPasswortAlsTextUndBautKeinStringDaraus() throws IOException {
        String quelle = Files.readString(QUELLE, StandardCharsets.UTF_8);
        assertTrue(quelle.length() > 1000, "Quelltext nicht gefunden: Test laeuft am falschen Ort");
        assertFalse(quelle.contains("getText("), "kein getText( im Formular");
        assertFalse(quelle.contains("new String("), "kein new String( im Formular");
        assertFalse(quelle.contains("String.valueOf("), "kein String.valueOf( im Formular");
        assertTrue(quelle.contains("getPassword()"));
    }

    @Test
    void toString_nenntNurArtUndZustand_nieEinPasswort() {
        Probe p = new Probe(Art.EINRICHTEN, Tresor.ohneDatei());
        p.tippe(0, TresorTestAufbau.passwortA());
        String text = p.formular.toString();
        assertEquals("TresorFormular[EINRICHTEN, beschaeftigt=false]", text);
        assertFalse(TresorTestAufbau.enthaelt(text, TresorTestAufbau.passwortA()));
    }

    @Test
    void hinweisUndMeldung_sindNurFesteTexte_ohnePasswortOderMarke() {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        List<String> gesehen = new ArrayList<>();
        p.tippe(0, TresorTestAufbau.passwortA());
        gesehen.add(p.formular.hinweisText());
        p.tippe(1, TresorTestAufbau.passwortB());
        gesehen.add(p.formular.hinweisText());
        p.tippe(1, TresorTestAufbau.passwortA());
        p.absenden();
        p.ausfuehrung.fortsetzen();
        gesehen.add(p.formular.meldungText());
        edt(() -> {
            gesehen.add(p.formular.hinweisFlaeche().getText());
            gesehen.add(p.formular.meldungFlaeche().getText());
            gesehen.add(p.formular.wartenEtikett().getText());
        });
        for (String text : gesehen) {
            assertFalse(text.contains(TresorTestAufbau.marke()));
            assertFalse(TresorTestAufbau.enthaelt(text, TresorTestAufbau.passwortA()));
            assertFalse(TresorTestAufbau.enthaelt(text, TresorTestAufbau.passwortB()));
        }
    }

    // ------------------------------------------------------------------------------------ bedienung-aufraeumen T-3

    /** Alle festen Fehlermeldungen, die das Formular nach einer Handlung zeigen kann (AK-19), mit und ohne Wechsel. */
    private static List<String> alleFehlermeldungen() {
        return List.of(Texte.PASSWORT_ZU_KURZ, Texte.PASSWORT_ZU_LANG, Texte.PASSWORT_LEER,
                Texte.WIEDERHOLUNG_ABWEICHEND, Texte.PASSWORT_FALSCH, Texte.TRESOR_NICHT_LESBAR,
                Texte.TRESOR_VERAENDERT, Texte.TRESOR_NICHT_MEHR_VORHANDEN, Texte.TRESOR_NICHT_GESPEICHERT,
                Texte.TRESOR_NICHT_GESPEICHERT + Texte.PASSWORT_NICHT_GEAENDERT,
                Texte.fehlerMeldung(new IllegalStateException("x")));
    }

    /** Ein Formular "Einrichten", in dem die Handlung mit genau dieser Fehlermeldung endet. */
    private static Probe mitFehler(String meldung) {
        return mitFehler(Art.EINRICHTEN, meldung);
    }

    private static Probe mitFehler(Art art, String meldung) {
        Probe p = new Probe(art, TresorTestAufbau.keinTresor());
        for (int i = 0; i < edt(() -> p.formular.felder().size()); i++) {
            p.tippe(i, TresorTestAufbau.passwortA());
        }
        p.absenden();
        p.ausfuehrung.hintergrund = () -> new Tresorbedienung.Antwort(false, meldung);
        p.ausfuehrung.fortsetzen();
        return p;
    }

    private static void layoutRekursiv(Component c) {
        if (c instanceof java.awt.Container k) {
            k.doLayout();
            for (Component kind : k.getComponents()) {
                layoutRekursiv(kind);
            }
        }
    }

    private static Component finde(Component wurzel, String name) {
        if (name.equals(wurzel.getName())) {
            return wurzel;
        }
        if (wurzel instanceof java.awt.Container k) {
            for (Component kind : k.getComponents()) {
                Component treffer = finde(kind, name);
                if (treffer != null) {
                    return treffer;
                }
            }
        }
        return null;
    }

    @Test
    void ak14_einrichten_hatDenZwecksatzOberhalbDesErstenFeldes_nichtFokussierbar_mitZugaenglichemNamen() {
        Probe p = new Probe(Art.EINRICHTEN, Tresor.ohneDatei());
        edt(() -> {
            javax.swing.JTextArea zweck = p.formular.zweckFlaeche().orElseThrow();
            assertEquals(Texte.TRESOR_ZWECK, zweck.getText());
            assertEquals("tresorZweck", zweck.getName());
            assertEquals(Texte.NAME_TRESOR_ZWECK, zweck.getAccessibleContext().getAccessibleName());
            assertFalse(zweck.isFocusable());
            assertFalse(zweck.isEditable());
            p.formular.setSize(p.formular.getPreferredSize());
            layoutRekursiv(p.formular);
            Component etikett1 = finde(p.formular, "tresorFeld1Etikett");
            assertNotNull(etikett1);
            assertTrue(zweck.getY() + zweck.getHeight() <= etikett1.getY(), "Zweck steht über dem ersten Etikett");
            assertTrue(zweck.getY() < p.formular.felder().get(0).getY());
            assertFalse(p.formular.bedienelemente().contains(zweck));
        });
        assertEquals(1, Texte.TRESOR_ZWECK.split("(?<=[.!?])\\s+").length, "genau ein Satz");
    }

    @Test
    void ak14_dieDreiAnderenArten_habenKeinenZwecksatz() {
        for (Art art : List.of(Art.ENTSPERREN, Art.AENDERN, Art.ZURUECKSETZEN)) {
            Probe p = new Probe(art, Tresor.ohneDatei());
            assertTrue(p.formular.zweckFlaeche().isEmpty(), art.name());
            assertNull(edt(() -> finde(p.formular, "tresorZweck")), art.name());
        }
    }

    @Test
    void ak19_jedeFehlermeldung_beginntMitDemKennzeichen_istFettUndMindestensSoGrossWieDieEtiketten() {
        for (String meldung : alleFehlermeldungen()) {
            Probe p = mitFehler(meldung);
            assertEquals(meldung, p.formular.meldungText(), "der feste Text bleibt ohne Kennzeichen");
            edt(() -> {
                javax.swing.JTextArea flaeche = p.formular.meldungFlaeche();
                assertEquals(Texte.KENNZEICHEN_FEHLER + meldung, flaeche.getText());
                assertTrue(flaeche.getFont().isBold(), "fett");
                Component etikett = finde(p.formular, "tresorFeld1Etikett");
                assertTrue(flaeche.getFont().getSize2D() >= etikett.getFont().getSize2D(), "mindestens Etikettgröße");
                assertEquals(Texte.NAME_TRESORMELDUNG, flaeche.getAccessibleContext().getAccessibleName());
            });
        }
    }

    @Test
    void ak19_dieMeldungIstNieAbgeschnitten_beiJederArtUndJederMeldung() {
        for (Art art : Art.values()) {
            for (String meldung : alleFehlermeldungen()) {
                Probe q = mitFehler(art, meldung);
                edt(() -> {
                    q.formular.setSize(q.formular.getPreferredSize());
                    layoutRekursiv(q.formular);
                    javax.swing.JTextArea flaeche = q.formular.meldungFlaeche();
                    try {
                        int ende = flaeche.getDocument().getLength() - 1;
                        java.awt.geom.Rectangle2D letztes = flaeche.modelToView2D(ende);
                        assertNotNull(letztes);
                        assertTrue(letztes.getMaxY() <= flaeche.getHeight(),
                                "letztes Zeichen liegt in der Fläche: " + letztes.getMaxY() + " <= "
                                        + flaeche.getHeight());
                        assertTrue(letztes.getMaxX() <= flaeche.getWidth() + 1, "nicht rechts abgeschnitten");
                    } catch (BadLocationException e) {
                        throw new IllegalStateException(e);
                    }
                    assertTrue(flaeche.getY() + flaeche.getHeight() <= q.formular.getHeight(), "im Formular");
                });
            }
        }
    }

    @Test
    void ak19_dieLaengsteMeldungMachtDasFormularHoeher_nichtDieFlaecheEnger() {
        Probe kurz = new Probe(Art.EINRICHTEN, Tresor.ohneDatei());
        Probe lang = mitFehler(Texte.TRESOR_NICHT_GESPEICHERT + Texte.PASSWORT_NICHT_GEAENDERT);
        int hoeheKurz = edt(() -> kurz.formular.getPreferredSize().height);
        int hoeheLang = edt(() -> lang.formular.getPreferredSize().height);
        assertTrue(hoeheLang > hoeheKurz, "die Höhe wächst mit der Meldung");
    }

    @Test
    void ak19_meldungUndRegelhinweis_sindUnterscheidbar() {
        Probe p = new Probe(Art.EINRICHTEN, TresorTestAufbau.keinTresor());
        p.tippe(0, TresorTestAufbau.passwortA());
        p.tippe(1, TresorTestAufbau.passwortB());
        assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND, p.formular.hinweisText());
        edt(() -> {
            assertEquals(Texte.WIEDERHOLUNG_ABWEICHEND, p.formular.hinweisFlaeche().getText(), "ohne Kennzeichen");
            assertFalse(p.formular.hinweisFlaeche().getFont().isBold(), "Regelhinweis nicht fett");
        });
    }

    @Test
    void ak19_ersteFeldTraegtDieMeldungAlsZugaenglicheBeschreibung_bisZumNaechstenAbsenden() {
        Probe p = mitFehler(Texte.PASSWORT_FALSCH);
        edt(() -> {
            JPasswordField feld = p.formular.felder().get(0);
            assertEquals(Texte.KENNZEICHEN_FEHLER + Texte.PASSWORT_FALSCH,
                    feld.getAccessibleContext().getAccessibleDescription());
            assertEquals(Texte.FELD_PASSWORT, feld.getAccessibleContext().getAccessibleName());
            assertTrue(p.formular.gegenKnopf().isEnabled(), "Abbrechen bleibt bedienbar");
            assertTrue(feld.isEnabled());
        });
        p.tippe(0, TresorTestAufbau.passwortA());
        p.tippe(1, TresorTestAufbau.passwortA());
        p.absenden();
        edt(() -> assertNull(p.formular.felder().get(0).getAccessibleContext().getAccessibleDescription(),
                "beim nächsten Absenden geleert"));
        assertEquals("", p.formular.meldungText());
        edt(() -> assertEquals("", p.formular.meldungFlaeche().getText()));
    }
}
