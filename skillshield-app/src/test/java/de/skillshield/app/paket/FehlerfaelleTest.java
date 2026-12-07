package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatLightLaf;
import de.skillshield.app.paket.Bedienung.ProbeFehler;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.AwtZwischenablage;
import de.skillshield.ui.swing.HauptPanel;
import de.skillshield.vault.Tresor;
import java.awt.EventQueue;
import java.awt.datatransfer.Clipboard;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Die Fehlerfaelle von AK-32 (einsatzreife T-6), soweit sie ohne Fenster pruefbar sind: ein echtes {@code HauptPanel}
 * (ohne {@code JFrame}) mit lokaler Zwischenablage; die Schritte (a) leere Eingabe, (b) nur Leerraum, (c) zu lang und
 * danach ein kleiner Scan und (d) Text ohne Fund laufen genau wie im Bildschirmlauf. Die Schritte mit Rueckfragen
 * ((e), (f)) und die Fehlerfaelle mit Profil und Tresor brauchen Dialoge und ein Fenster ({@code FehlerfaelleIT}).
 * Die Zwischenablage des Rechners wird nicht angefasst, es oeffnet sich kein Fenster.
 */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class FehlerfaelleTest {

    @TempDir
    Path wurzel;

    private final List<String> fehlertexte = new ArrayList<>();
    private Clipboard zwischenablage;
    private HauptPanel panel;
    private Bedienung bedienung;

    @BeforeAll
    static void lookAndFeel() throws Exception {
        System.setProperty("flatlaf.useNativeLibrary", "false");
        EventQueue.invokeAndWait(FlatLightLaf::setup);
    }

    @BeforeEach
    void aufbauen() throws Exception {
        zwischenablage = new Clipboard("probe");
        Dialoge ja = new Dialoge() {
            @Override
            public boolean bestaetigt(Rueckfrage frage) {
                return true;
            }

            @Override
            public boolean erneutVersuchen(Rueckfrage frage) {
                return false;
            }

            @Override
            public void fehler(String text) {
                fehlertexte.add(text);
            }
        };
        EventQueue.invokeAndWait(() -> {
            AwtZwischenablage adapter = new AwtZwischenablage(zwischenablage);
            Sitzung sitzung = Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), Tresor.ohneDatei(), adapter, ja);
            panel = new HauptPanel(sitzung, adapter, ja, () -> { });
        });
        bedienung = new Bedienung(zwischenablage, () -> List.of(panel), Duration.ofMillis(150), true);
    }

    private Szenarien szenarien(Szenario s) throws Exception {
        Auftrag auftrag = new Auftrag(s, "heim", "echt", wurzel.resolve("ergebnis.txt").toString(), null);
        Szenarien szenarien = new Szenarien(auftrag, bedienung, false);
        szenarien.komponenten(panel);
        return szenarien;
    }

    private List<String> zeilen() throws Exception {
        return Protokoll.lesen(wurzel.resolve("ergebnis.txt"));
    }

    // ------------------------------------------------------------------ AK-32 (a) bis (d) wie im Bildschirmlauf

    @Test
    void schritteAbcd_inDerReihenfolgeDesSzenarios_alleOk_keinFehlerdialog() throws Exception {
        Szenarien s = szenarien(Szenario.FEHLER_EINGABEN);

        s.leereEingabe();
        s.textOhneFund();
        s.nurLeerraum();
        s.zuLang();
        s.scanNachZuLang();

        assertEquals(List.of("ok leere-eingabe", "ok text-ohne-fund", "ok nur-leerraum", "ok zu-lang",
                "ok scan-nach-zu-lang"), zeilen());
        assertEquals(List.of(), fehlertexte, "kein Fehlerdialog");
        JLabel zuordnung = bedienung.finde("zuordnung", "statusZuordnung", JLabel.class);
        assertFalse(Texte.KEINE_ZUORDNUNG.equals(zuordnung.getText()), "nach dem kleinen Scan besteht eine Zuordnung");
    }

    @Test
    void leereEingabe_mitTextImFeld_scheitertSofortMitSchrittnameUndFestemGrund() throws Exception {
        Szenarien s = szenarien(Szenario.FEHLER_EINGABEN);
        bedienung.einfuegen("vorbereitung", bedienung.finde("v", "eingabe", JTextArea.class), "Text");

        ProbeFehler fehler = assertThrows(ProbeFehler.class, s::leereEingabe);

        assertEquals("leere-eingabe", fehler.schritt());
        assertEquals("Eingabefeld ist nicht leer", fehler.grund());
        assertEquals(List.of(), zeilen(), "kein ok bei Fehlschlag");
    }

    @Test
    void zuLang_istGenauEinZeichenUeberDerGrenze_undEnthaeltKeinenWertAusDemTicket() {
        String lang = Szenarien.langerText(Sitzung.MAX_ZEICHEN + 1);

        assertEquals(Sitzung.MAX_ZEICHEN + 1, lang.length());
        for (String wert : ReferenzTicketStand.PFLICHT_SCHUTZ) {
            assertFalse(lang.contains(wert), "ein Wert aus AK-26 im langen Text");
        }
        assertEquals(1000, Szenarien.langerText(5000).indexOf('\n') + 1, "Zeilen zu 1000 Zeichen");
        assertEquals(7, Szenarien.langerText(7).length());
    }

    // ------------------------------------------------------------------ nicht geprueft ist nie bestanden

    @Test
    void nichtGeprueft_stehtAlsEigeneZeile_gilltFuerDieVollstaendigkeitAlsErledigt_nieAlsOk() throws Exception {
        Szenarien s = szenarien(Szenario.ERSATZ);
        for (String schritt : Szenario.ERSATZ.schritte()) {
            if (schritt.equals("fokusrahmen")) {
                s.nichtGeprueft(schritt, "Fenster nicht aktiv");
            } else {
                s.ok(schritt);
            }
        }
        s.beendenAngefordertSetzen();
        s.abschluss();

        List<String> z = zeilen();
        assertTrue(z.contains("nicht-geprueft fokusrahmen: Fenster nicht aktiv"), z.toString());
        assertFalse(z.contains("ok fokusrahmen"), "nicht geprueft ist nie bestanden");
        assertEquals("ok ende", z.get(z.size() - 1));
        assertEquals(Set.of("fokusrahmen"), Laufpruefung.nichtGepruefteSchritte(z));
    }

    @Test
    void fehlenderSchritt_auchBeiNichtGeprueftemAnderen_meldetFehlerVollstaendigkeit() throws Exception {
        Szenarien s = szenarien(Szenario.ERSATZ);
        s.nichtGeprueft("fokusrahmen", "Fenster nicht aktiv");
        s.ok("fenster-titel");
        s.beendenAngefordertSetzen();
        s.abschluss();

        List<String> z = zeilen();
        assertEquals("fehler vollstaendigkeit: Schritte fehlen", z.get(z.size() - 1));
        assertFalse(z.contains("ok ende"));
    }

    @Test
    void nichtGeprueft_nurFuerSchritteDesSzenarios() throws Exception {
        Szenarien s = szenarien(Szenario.FEHLER_EINGABEN);

        ProbeFehler fehler = assertThrows(ProbeFehler.class, () -> s.nichtGeprueft("fokusrahmen", "x"));

        assertEquals("szenario", fehler.schritt());
        assertEquals(List.of(), zeilen());
    }

    @Test
    void kurz_ersetztUnerlaubteZeichen_undKuerztAuf110() {
        assertEquals("profil_geladenW60 tresor_kein: x", Szenarien.kurz("profil=geladenW60 tresor=kein: x"));
        assertEquals(110, Szenarien.kurz("a".repeat(300)).length());
        // das Ergebnis besteht den Filter der Ergebnisdatei (sonst stuende dort "unzulaessiger Grund")
        String zeile = Protokoll.fehler("statuszeile-breite", "Statusleiste: 2 Maengel, erster: "
                + Szenarien.kurz("profil=kein tresor=kein: profil bevorzugte Hoehe groesser als zugeteilt"));
        assertFalse(zeile.contains("unzulaessig"), zeile);
    }

    // ------------------------------------------------------------------ die Daten der Fehlerfaelle

    @Test
    void tippfehlerProfil_istFehlerhaft_einFehlerInZeile8_dieFehlerlisteNenntNieDenZeileninhalt() {
        ProfilZustand profil = Fehlerdaten.profilZustand();

        assertEquals(ProfilZustand.Art.FEHLERHAFT, profil.art());
        assertEquals(1, profil.fehler().size());
        assertEquals(Fehlerdaten.FEHLERZEILE_NUMMER, profil.fehler().get(0).zeile());
        String liste = Texte.profilFehlerliste(profil.fehler(), profil.weitereFehler());
        assertTrue(liste.contains("Zeile " + Fehlerdaten.FEHLERZEILE_NUMMER + ": "), "Zeilennummer und Fehlerart");
        assertFalse(liste.contains("wrot") || liste.contains("Beispielwort") || liste.contains("Zweitwort"),
                "kein Zeileninhalt");
        assertEquals(Fehlerdaten.FEHLERZEILE, Fehlerdaten.PROFIL.split("\n")[Fehlerdaten.FEHLERZEILE_NUMMER - 1]);
        assertTrue(Texte.profilFehlerhaft(1, false).startsWith("Profil fehlerhaft, Scan gesperrt ("));
    }

    @Test
    void neueSzenarienMitFenster_nennenDenStartUndEndenMitBeenden() {
        for (Szenario s : List.of(Szenario.FEHLER_EINGABEN, Szenario.PROFIL_FEHLER, Szenario.TRESOR_BESCHAEDIGT,
                Szenario.TRESOR_FEHLT, Szenario.ERSATZ, Szenario.ERSATZ_SKALIERT)) {
            assertTrue(s.mitFenster(), s.toString());
            assertTrue(s.schritte().contains("fenster-titel"), s.toString());
            assertEquals("beenden-angefordert", s.schritte().get(s.schritte().size() - 1), s.toString());
        }
    }
}
