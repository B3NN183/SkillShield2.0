package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Attrappen.TestDialoge;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.ui.logik.TresorStandSiegelTest.Messung;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorZustand;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Differenz alt gegen neu fuer jeden Zustand des Tresors (tresor-grundlage T-6; AK-14, AK-40, Plan 7.2): Dieselben
 * Mengen wie in {@link TresorStandSiegelTest} (24 Mengen und das Referenz-Ticket mit Profil A und B) laufen ueber die
 * oeffentliche Sitzung, deren Tresor in je einem der sieben Zustaende ist (kein Tresor, {@code ohneDatei}, gesperrt,
 * nicht lesbar, ohne Tresor fortgefahren, entsperrt ohne Eintraege, entsperrt mit Eintrag {@code probe}). Jede Menge
 * muss <b>dasselbe</b> Siegel liefern wie vor dem Tresor-Feature (in T-1 gemessen): gleiche Zahl der Texte, der Funde
 * und derselbe SHA-256 ueber {@code typ|start|end|konfidenz|quelle}. Das Siegel wird nicht angepasst.
 */
class TresorZustandSiegelTest {

    private static Sitzung sitzung(ProfilZustand profil, Tresor tresor) {
        TestDialoge dialoge = new TestDialoge();
        dialoge.antwort = true;
        return Sitzung.mitProfilUndTresor(profil, tresor, new TestZwischenablage(), dialoge);
    }

    /** Ein Tresor im erwarteten Zustand (er wird auch nach jeder Messung geprueft; der Scan aendert ihn nie). */
    private static Tresor bereit(Supplier<Tresor> tresor, TresorZustand erwartet) {
        Tresor t = tresor.get();
        assertEquals(erwartet, t.zustand(), "Zustand vor der Messung");
        return t;
    }

    private static void pruefe(Supplier<Tresor> tresor, TresorZustand erwartet) {
        Tresor ohneProfil = bereit(tresor, erwartet);
        List<String> abweichungen = TresorStandSiegelTest.abweichungen(TresorStandSiegelTest.NAMEN,
                sitzung(ProfilZustand.keinProfil(), ohneProfil));
        assertEquals(List.of(), abweichungen);
        assertEquals(erwartet, ohneProfil.zustand(), "Zustand nach den 24 Mengen");
        Tresor mitA = bereit(tresor, erwartet);
        Messung a = TresorStandSiegelTest.messe("Referenz-Ticket", TresorStandSiegelTest.texte("Referenz-Ticket"),
                sitzung(ProfilTestdaten.profilA(), mitA));
        assertEquals(TresorStandSiegelTest.REFERENZ_TICKET_PROFIL_A, a.kurz());
        assertEquals(erwartet, mitA.zustand(), "Zustand nach dem Referenz-Ticket mit Profil A");
        Tresor mitB = bereit(tresor, erwartet);
        Messung b = TresorStandSiegelTest.messe("Referenz-Ticket", TresorStandSiegelTest.texte("Referenz-Ticket"),
                sitzung(ProfilTestdaten.profilB(), mitB));
        assertEquals(TresorStandSiegelTest.REFERENZ_TICKET_PROFIL_B, b.kurz());
        assertEquals(erwartet, mitB.zustand(), "Zustand nach dem Referenz-Ticket mit Profil B");
    }

    @Test
    void siegel_keinTresor_dateiFehlt() {
        pruefe(TresorTestAufbau::keinTresor, TresorZustand.KEIN_TRESOR);
    }

    @Test
    void siegel_ohneDatei_wieDieBestehendenFabriken() {
        pruefe(Tresor::ohneDatei, TresorZustand.KEIN_TRESOR);
    }

    @Test
    void siegel_gesperrt() {
        pruefe(TresorTestAufbau::gesperrt, TresorZustand.GESPERRT);
    }

    @Test
    void siegel_nichtLesbar() {
        pruefe(TresorTestAufbau::nichtLesbar, TresorZustand.NICHT_LESBAR);
    }

    @Test
    void siegel_ohneTresorFortgefahren() {
        pruefe(TresorTestAufbau::ohneTresorFortgefahren, TresorZustand.OHNE_TRESOR_FORTGEFAHREN);
    }

    @Test
    void siegel_entsperrtOhneEintraege() {
        pruefe(TresorTestAufbau::entsperrtLeer, TresorZustand.ENTSPERRT);
    }

    @Test
    void siegel_entsperrtMitEintragProbe() {
        pruefe(TresorTestAufbau::entsperrtMitEintrag, TresorZustand.ENTSPERRT);
    }
}
