package de.skillshield.ui.swing;

import static de.skillshield.ui.swing.SwingAttrappen.alleKomponenten;
import static de.skillshield.ui.swing.SwingAttrappen.edt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.Dateiformat;
import de.skillshield.ui.logik.Texte;
import java.awt.Component;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.basic.BasicFileChooserUI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * datei-import-stufe1 T-3, D-29, AK-8 und Vorgabe 4 und 7: Die Dateiauswahl wird ohne Bildschirm gebaut, aber nie
 * angezeigt. Der Startordner ist ein Testordner ({@code @TempDir}), nie der Heimordner des Rechners. Geprüft wird,
 * was ohne Anzeige prüfbar ist: schreibgeschützt (kein "Neuer Ordner"), deutsch, Filter, Auswahlmodus, Vorschlagsname
 * und dass die Klasse nur Text herausgibt, ohne abschließenden Schrägstrich. Der Dialog selbst (Darstellung, Esc) ist
 * nur am Bildschirm prüfbar (AK-8 [U]).
 */
class DateiAuswahlTest {

    @TempDir
    Path ordner;

    private JFileChooser bauen(boolean speichern, String vorschlag, Dateiformat format) {
        return edt(() -> DateiAuswahl.bauen(ordner.toString(), speichern, vorschlag, format));
    }

    private static int knoepfe(JFileChooser dialog) {
        int zahl = 0;
        for (Component k : alleKomponenten(dialog)) {
            if (k instanceof JButton && !SwingAttrappen.istRollbalkenTeil(k)) {
                zahl++;
            }
        }
        return zahl;
    }

    @Test
    void derStartordnerIstDerTestordnerNieDerHeimordner() throws java.io.IOException {
        JFileChooser dialog = bauen(false, null, null);

        // Kurznamen (8.3) und lange Namen meinen denselben Ordner: verglichen wird ueber den echten Pfad.
        assertEquals(ordner.toRealPath(), dialog.getCurrentDirectory().toPath().toRealPath());
    }

    @Test
    void derDialogIstSchreibgeschuetztOhneNeuenOrdner() {
        JFileChooser mit = bauen(false, null, null);
        Object vorher = UIManager.get("FileChooser.readOnly");
        int schreibgeschuetzt = knoepfe(mit);
        assertEquals(Boolean.TRUE, UIManager.get("FileChooser.readOnly"));
        try {
            UIManager.put("FileChooser.readOnly", Boolean.FALSE);
            int offen = knoepfe(edt(() -> new JFileChooser(ordner.toString())));
            assertTrue(schreibgeschuetzt < offen, "ohne Schreibschutz gäbe es mehr Knöpfe (Neuer Ordner): "
                    + schreibgeschuetzt + " gegen " + offen);
        } finally {
            UIManager.put("FileChooser.readOnly", vorher);
        }
    }

    @Test
    void oeffnenIstDeutschMitEinemFilterAufDieZehnEndungenOhneAlleDateien() {
        JFileChooser dialog = bauen(false, null, null);

        assertEquals(Locale.GERMANY, dialog.getLocale());
        assertEquals(Texte.TITEL_DATEI_OEFFNEN, dialog.getDialogTitle());
        assertEquals(Texte.TITEL_DATEI_OEFFNEN, dialog.getApproveButtonText());
        assertEquals(JFileChooser.FILES_ONLY, dialog.getFileSelectionMode());
        assertFalse(dialog.isMultiSelectionEnabled(), "eine Datei zur Zeit");
        assertFalse(dialog.isAcceptAllFileFilterUsed(), "kein Filter 'Alle Dateien'");
        FileNameExtensionFilter filter = (FileNameExtensionFilter) dialog.getFileFilter();
        // Erweitert durch datei-import-pdf T-6 (AK-53, Kap. 11 Nr. 10): die sechs Endungen der Stufe 1 bleiben,
        // pdf kommt dazu. Erweitert durch datei-import-screenshots T-11 (N-113 Nr. 6): dazu png, jpg und jpeg, denn
        // die Endung des Formats JPEG ist nur jpg, erlaubt sind aber beide Endungen
        assertEquals(List.of("txt", "md", "log", "csv", "docx", "xlsx", "pdf", "png", "jpg", "jpeg"),
                List.of(filter.getExtensions()));
        assertEquals("jpg", Dateiformat.JPEG.endung());
        assertTrue(filter.accept(new java.io.File("a.jpeg")) && filter.accept(new java.io.File("a.JPG"))
                && filter.accept(new java.io.File("a.png")), "alle drei Bildendungen");
        assertFalse(filter.accept(new java.io.File("a.gif")), "andere Bildformate bleiben draußen");
        assertEquals(Texte.FILTER_UNTERSTUETZT, filter.getDescription());
    }

    @Test
    void speichernFiltertAufDieEndungDerQuelleUndSetztDenVorschlagsnamenAlsText() {
        for (Dateiformat format : Dateiformat.values()) {
            String vorschlag = "pseudonymisiert." + format.endung();
            JFileChooser dialog = bauen(true, vorschlag, format);

            assertEquals(Texte.TITEL_DATEI_SPEICHERN, dialog.getDialogTitle());
            assertEquals(Texte.TITEL_DATEI_SPEICHERN, dialog.getApproveButtonText());
            FileNameExtensionFilter filter = (FileNameExtensionFilter) dialog.getFileFilter();
            assertEquals(List.of(format.endung()), List.of(filter.getExtensions()));
            assertFalse(dialog.isAcceptAllFileFilterUsed());
            assertTrue(dialog.getUI() instanceof BasicFileChooserUI, "Standard- oder FlatLaf-Oberfläche");
            assertEquals(vorschlag, ((BasicFileChooserUI) dialog.getUI()).getFileName());
        }
    }

    // datei-import-pdf T-6 (AK-53): bei einer PDF-Quelle bekommt der Dialog das Ausgabeformat .txt
    @Test
    void speichernBeiEinerPdfQuelleBietetNurTxtMitDemVorschlagPseudonymisiertTxt() {
        JFileChooser dialog = bauen(true, "pseudonymisiert." + Dateiformat.PDF.ausgabe().endung(),
                Dateiformat.PDF.ausgabe());

        FileNameExtensionFilter filter = (FileNameExtensionFilter) dialog.getFileFilter();
        assertEquals(List.of("txt"), List.of(filter.getExtensions()));
        assertEquals(Texte.formatName(Dateiformat.TXT) + " (.txt)", filter.getDescription());
        assertEquals("pseudonymisiert.txt", ((BasicFileChooserUI) dialog.getUI()).getFileName());
    }

    @Test
    void oeffnenBekommtKeinenVorschlagsnamen() {
        JFileChooser dialog = bauen(false, "pseudonymisiert.txt", Dateiformat.TXT);

        String name = ((BasicFileChooserUI) dialog.getUI()).getFileName();

        assertTrue(name == null || name.isEmpty(), "beim Öffnen kein Vorschlag: " + name);
    }

    @Test
    void pfadeHabenNieEinenAbschliessendenSchraegstrich() {
        assertEquals("C:\\Ordner\\datei.txt", DateiAuswahl.pfadOhneSchraegstrich("C:\\Ordner\\datei.txt"));
        assertEquals("C:\\Ordner\\datei.txt", DateiAuswahl.pfadOhneSchraegstrich("C:\\Ordner\\datei.txt\\"));
        assertEquals("/ordner/datei.txt", DateiAuswahl.pfadOhneSchraegstrich("/ordner/datei.txt//"));
        assertEquals("/ordner/datei.txt", DateiAuswahl.pfadOhneSchraegstrich("/ordner/datei.txt/\\/"));
        assertEquals("/", DateiAuswahl.pfadOhneSchraegstrich("/"), "ein reiner Trenner bleibt");
        assertEquals("", DateiAuswahl.pfadOhneSchraegstrich(""));
    }

    @Test
    void dieKlasseGibtNurTextHerausUndKenntKeinDateiObjektImNutzbarenTeil() {
        for (Method m : DateiAuswahl.class.getDeclaredMethods()) {
            if (Modifier.isPrivate(m.getModifiers()) || m.isSynthetic()) {
                continue;
            }
            for (Class<?> typ : m.getParameterTypes()) {
                assertFalse(typ.getName().equals("java.io.File"), m.getName());
            }
            assertFalse(m.getReturnType().getName().equals("java.io.File"), m.getName());
        }
        Class<?> rueckgabeOeffnen = rueckgabe("oeffnen");
        assertEquals(Optional.class, rueckgabeOeffnen);
        assertEquals(Optional.class, rueckgabe("speichern"));
        assertEquals(String.class, rueckgabe("pfadOhneSchraegstrich"));
    }

    private static Class<?> rueckgabe(String name) {
        for (Method m : DateiAuswahl.class.getDeclaredMethods()) {
            if (m.getName().equals(name)) {
                return m.getReturnType();
            }
        }
        throw new AssertionError("Methode fehlt: " + name);
    }

    @Test
    void dieSwingDialogeGebenOeffnenUndSpeichernAnDieAnzeigeWeiterOhneSelbstEtwasZuZeigen() {
        List<String> aufrufe = new java.util.ArrayList<>();
        SwingDialoge dialoge = new SwingDialoge(() -> null, (e, t, ti, m, o, s) -> 1, (e, a, b, s) -> false,
                (e, b, ar) -> Optional.empty(), (e, l) -> { }, (e, speichern, vorschlag, format) -> {
                    aufrufe.add(speichern + "|" + vorschlag + "|" + format);
                    return Optional.of(ordner.resolve("gewaehlt.txt").toString());
                });

        assertEquals(Optional.of(ordner.resolve("gewaehlt.txt").toString()), dialoge.dateiZumOeffnen());
        assertEquals(Optional.of(ordner.resolve("gewaehlt.txt").toString()),
                dialoge.dateiZumSpeichern("pseudonymisiert.txt", Dateiformat.TXT));
        assertEquals(List.of("false|null|null", "true|pseudonymisiert.txt|TXT"), aufrufe);
    }

    @Test
    void dieCsvRueckfrageNenntDieZahlUndHatDieVorgabeAbbrechen() {
        List<String> texte = new java.util.ArrayList<>();
        List<Object> standards = new java.util.ArrayList<>();
        SwingDialoge dialoge = new SwingDialoge(() -> null, (e, t, ti, m, o, s) -> {
            texte.add(t);
            standards.add(s);
            return 0;
        });

        assertTrue(dialoge.bestaetigtMitZahl(de.skillshield.ui.logik.Rueckfrage.CSV_AUFBAU, 3));
        assertTrue(dialoge.bestaetigtMitZahl(de.skillshield.ui.logik.Rueckfrage.CSV_AUFBAU, 1));

        assertTrue(texte.get(0).replace('\n', ' ').startsWith("3 Werte enthalten"), texte.get(0));
        assertTrue(texte.get(1).replace('\n', ' ').startsWith("1 Wert enthält"), texte.get(1));
        assertEquals(Texte.ABBRECHEN, standards.get(0));
    }

    @Test
    void dieRueckfrageMitTextZeigtDenFestenTextMitJaUndAbbrechenUndHatDieVorgabeAbbrechen() {
        List<String> texte = new java.util.ArrayList<>();
        List<Object> standards = new java.util.ArrayList<>();
        List<Object[]> optionen = new java.util.ArrayList<>();
        int[] antwort = {0};
        SwingDialoge dialoge = new SwingDialoge(() -> null, (e, t, ti, m, o, s) -> {
            texte.add(t);
            standards.add(s);
            optionen.add(o);
            return antwort[0];
        });
        String frage = "Aus dieser PDF-Datei wird nur der Seitentext übernommen. Nicht übernommen: 1 Anhang. "
                + "Fortfahren?";

        assertTrue(dialoge.bestaetigtMitText(de.skillshield.ui.logik.Rueckfrage.PDF_NICHT_UEBERNOMMEN, frage));
        antwort[0] = 1;
        assertFalse(dialoge.bestaetigtMitText(de.skillshield.ui.logik.Rueckfrage.PDF_NICHT_UEBERNOMMEN, frage),
                "Abbrechen");
        antwort[0] = -1;
        assertFalse(dialoge.bestaetigtMitText(de.skillshield.ui.logik.Rueckfrage.PDF_NICHT_UEBERNOMMEN, frage),
                "Esc und Schließen");

        assertEquals(frage, texte.get(0).replace('\n', ' '));
        assertEquals(Texte.ABBRECHEN, standards.get(0), "Vorgabe Abbrechen");
        assertEquals(List.of(Texte.JA, Texte.ABBRECHEN), List.of(optionen.get(0)));
    }

    @Test
    void eineAnzeigeOhneErgebnisGiltAlsAbbrechen() {
        SwingDialoge dialoge = new SwingDialoge(() -> null, (e, t, ti, m, o, s) -> 1, (e, a, b, s) -> false,
                (e, b, ar) -> Optional.empty(), (e, l) -> { }, (e, speichern, vorschlag, format) -> null);

        assertEquals(Optional.empty(), dialoge.dateiZumOeffnen());
        assertEquals(Optional.empty(), dialoge.dateiZumSpeichern("a.txt", Dateiformat.TXT));
    }
}
