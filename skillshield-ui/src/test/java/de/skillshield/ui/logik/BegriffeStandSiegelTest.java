package de.skillshield.ui.logik;

import static de.skillshield.ui.logik.BegriffeTestAufbau.ablageMit;
import static de.skillshield.ui.logik.BegriffeTestAufbau.entsperrt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.BegriffeTestAufbau.BegriffeDialoge;
import de.skillshield.vault.Tresor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Siegel der Fundlisten ueber die Sitzung mit eigenen Begriffen (eigene-begriffe T-4, Plan 7.2; AK-33): Ohne anwendbare
 * Begriffe liefert die Sitzung des Produktwegs ({@code mitProfilUndTresor}) dieselben Fundlisten wie vor dem Feature.
 * (a) In jedem der acht Zustaende (kein Tresor, ohne Datei, gesperrt mit vorher gemerkten Begriffen, Tresordatei
 * nicht lesbar, ohne Tresor fortgefahren, entsperrt ohne Eintrag, entsperrt nur mit Kopf, entsperrt mit nicht
 * lesbarem Eintrag), ohne Profil und mit Profil A und B, ist die Scanfunktion des {@code ScanAuftrags} dasselbe
 * Objekt wie die Funktion der Sitzung, die beim Bau gewaehlt wurde (und die ist die des Weges ohne Begriffe, wie
 * bei {@code mitProfil}); die Funktion einer Sitzung vor dem Feature und die der Sitzungen hier haben dieselbe
 * Klasse. (b) Fuer drei Zustaende (gesperrt mit vorher gemerkten Begriffen, entsperrt nur mit Kopf, Begriffe nicht
 * lesbar) zusaetzlich alle 24 Siegel von {@link TresorStandSiegelTest} ohne Profil und das Referenz-Ticket mit
 * Profil A und B. (c) Die Erkennerliste ist die von heute. Die Siegelwerte stehen nur in
 * {@code TresorStandSiegelTest} (dort eingefroren) und werden hier gelesen.
 */
class BegriffeStandSiegelTest {

    private static final Map<String, Supplier<Tresor>> ZUSTAENDE = zustaende();

    private static Map<String, Supplier<Tresor>> zustaende() {
        Map<String, Supplier<Tresor>> m = new LinkedHashMap<>();
        m.put("kein Tresor", TresorTestAufbau::keinTresor);
        m.put("ohne Datei", Tresor::ohneDatei);
        m.put("gesperrt mit Begriffen", () -> TresorTestAufbau.oeffnen(ablageMit(EigeneBegriffeTestdaten.e1())));
        m.put("Tresordatei nicht lesbar", TresorTestAufbau::nichtLesbar);
        m.put("ohne Tresor fortgefahren", TresorTestAufbau::ohneTresorFortgefahren);
        m.put("entsperrt ohne Eintrag", () -> entsperrt(ablageMit(null)));
        m.put("entsperrt nur Kopf", () -> entsperrt(ablageMit(EigeneBegriffeTestdaten.nurKopf())));
        m.put("Begriffe nicht lesbar",
                () -> entsperrt(ablageMit(EigeneBegriffeTestdaten.utf8("# " + EigeneBegriffeTestdaten.MARKE))));
        return m;
    }

    private static final List<String> DREI = List.of("gesperrt mit Begriffen", "entsperrt nur Kopf",
            "Begriffe nicht lesbar");

    private static Sitzung sitzung(ProfilZustand profil, Tresor tresor) {
        BegriffeDialoge dialoge = new BegriffeDialoge();
        return Sitzung.mitProfilUndTresor(profil, tresor, new TestZwischenablage(), dialoge);
    }

    private static Object feld(Object objekt, String name) {
        try {
            Field f = objekt.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(objekt);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Feld " + name + " nicht erreichbar");
        }
    }

    // ------------------------------------------------------------------ (a) objektgleiche Scanfunktion

    @Test
    void a_achtZustaende_ohneProfilUndMitProfilAundB_scanfunktionIstDieDerSitzung() {
        List<ProfilZustand> profile = List.of(ProfilZustand.keinProfil(), ProfilTestdaten.profilA(),
                ProfilTestdaten.profilB());
        for (Map.Entry<String, Supplier<Tresor>> zustand : ZUSTAENDE.entrySet()) {
            for (int p = 0; p < profile.size(); p++) {
                Sitzung s = sitzung(profile.get(p), zustand.getValue().get());
                ScanAuftrag auftrag = s.scanAnfordern("Mail an a@example.org und Server 192.0.2.7").orElseThrow();
                assertSame(feld(s, "scanner"), feld(auftrag, "scanner"),
                        zustand.getKey() + ", Profil " + p + ": dasselbe Objekt");
                assertEquals(0, BegriffeTestAufbau.eigeneFunde(s));
            }
        }
        assertEquals(8, ZUSTAENDE.size());
    }

    @Test
    void a_dieFunktionDerSitzungIstDieDesWegesVorDemFeature_gleicheKlasseWieMitProfil() {
        for (ProfilZustand profil : List.of(ProfilZustand.keinProfil(), ProfilTestdaten.profilA(),
                ProfilTestdaten.profilB())) {
            Sitzung alt = Sitzung.mitProfil(profil, new TestZwischenablage(), new BegriffeDialoge());
            Object altFunktion = feld(alt, "scanner");
            for (Map.Entry<String, Supplier<Tresor>> zustand : ZUSTAENDE.entrySet()) {
                Sitzung s = sitzung(profil, zustand.getValue().get());
                assertSame(altFunktion.getClass(), feld(s, "scanner").getClass(), zustand.getKey());
                assertNotSame(altFunktion, feld(s, "scanner"), "jede Sitzung baut ihre eigene Funktion");
            }
        }
    }

    @Test
    void a_mitAnwendbarenBegriffen_dagegenEineAndereFunktion() {
        Sitzung s = sitzung(ProfilZustand.keinProfil(), entsperrt(ablageMit(EigeneBegriffeTestdaten.e1())));
        ScanAuftrag auftrag = s.scanAnfordern("Mail an a@example.org").orElseThrow();
        assertNotSame(feld(s, "scanner"), feld(auftrag, "scanner"));
    }

    // ------------------------------------------------------------------ (b) alle Siegel fuer drei Zustaende

    @Test
    void b_alle24Siegel_ohneProfil_fuerGesperrtMitBegriffen() {
        assertEquals(List.of(), siegelAbweichungen("gesperrt mit Begriffen"));
    }

    @Test
    void b_alle24Siegel_ohneProfil_fuerEntsperrtNurKopf() {
        assertEquals(List.of(), siegelAbweichungen("entsperrt nur Kopf"));
    }

    @Test
    void b_alle24Siegel_ohneProfil_fuerBegriffeNichtLesbar() {
        assertEquals(List.of(), siegelAbweichungen("Begriffe nicht lesbar"));
    }

    private static List<String> siegelAbweichungen(String zustand) {
        // die Dialoge der Sitzung bestaetigen Rueckfragen ("Neuer Scan") mit "Ja"
        Sitzung s = sitzung(ProfilZustand.keinProfil(), ZUSTAENDE.get(zustand).get());
        return TresorStandSiegelTest.abweichungen(TresorStandSiegelTest.NAMEN, s);
    }

    @Test
    void b_referenzTicket_mitProfilAundB_fuerDreiZustaende() {
        for (String zustand : DREI) {
            Sitzung a = sitzung(ProfilTestdaten.profilA(), ZUSTAENDE.get(zustand).get());
            assertEquals(TresorStandSiegelTest.REFERENZ_TICKET_PROFIL_A,
                    TresorStandSiegelTest.messe("Referenz-Ticket", TresorStandSiegelTest.texte("Referenz-Ticket"), a)
                            .kurz(), zustand + ", Profil A");
            Sitzung b = sitzung(ProfilTestdaten.profilB(), ZUSTAENDE.get(zustand).get());
            assertEquals(TresorStandSiegelTest.REFERENZ_TICKET_PROFIL_B,
                    TresorStandSiegelTest.messe("Referenz-Ticket", TresorStandSiegelTest.texte("Referenz-Ticket"), b)
                            .kurz(), zustand + ", Profil B");
        }
    }

    // ------------------------------------------------------------------ (c) Erkennerliste

    @Test
    void c_erkennerliste_istDieVonHeute() {
        List<String> klassen = new ArrayList<>();
        TextScanner.standard().recognizers().forEach(r -> klassen.add(r.getClass().getName()));
        // Umgestellt durch telefonnummern-erkennung T-3 (Regel Liste, Plan 8.1): alte Erwartung: zwoelf Erkenner;
        // neue Erwartung: dreizehn, dahinter der TelefonRecognizer (Index 12).
        // Umgestellt durch personennamen-erkennung T-3 (Regel Liste, Plan 6.4): alte Erwartung: dreizehn Erkenner;
        // neue Erwartung: vierzehn, dahinter der NameRecognizer (Index 13).
        assertEquals(TresorStandSiegelTest.ERKENNER, klassen);
        assertEquals(14, klassen.size());
    }
}
