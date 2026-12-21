package de.skillshield.ui.logik;

import static de.skillshield.ui.ProfilTestdaten.MARKE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.Fehlerart;
import de.skillshield.core.profil.ProfilFehler;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.logik.Attrappen.TestDialoge;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Texte der Profilanzeige (profil-grundlage T-6; AK-49, AK-50): die vier Zustaende, 12 und 64 Zeichen der
 * Pruefsumme, Namen als reiner Text, und die Fehlerliste mit jeder Fehlerart ohne Profilinhalt.
 */
class ProfilAnzeigeTest {

    private static final String SUMME = "0a1b2c3d4e5f6a7b".repeat(4);
    private static final String ZWOELF = "0a1b2c3d4e5f";

    @Test
    void dieVierZustaendeHabenDieVorgesehenenTexte() {
        assertEquals("Kein Profil geladen (optional)", Texte.PROFIL_KEIN);
        assertEquals("Ohne Profil fortgefahren", Texte.PROFIL_OHNE_FORTGEFAHREN);
        assertEquals("Profil „Beispiel-KV“: 3 Einträge, Prüfsumme " + ZWOELF,
                Texte.profilGeladen("Beispiel-KV", 3, SUMME.substring(0, 12)));
        assertEquals("Profil fehlerhaft, Scan gesperrt (2 Fehler)", Texte.profilFehlerhaft(2, false));
        assertEquals("Profil fehlerhaft, Scan gesperrt (10 Fehler, weitere nicht aufgeführt)",
                Texte.profilFehlerhaft(10, true));
    }

    @Test
    void eineProfilDateiMitNullEintraegenIstGeladenMitDerZahlNull() {
        byte[] nurKopf = "profil-version = 1\nprofil-name = Beispiel-KV\n".getBytes(StandardCharsets.UTF_8);
        ProfilZustand z = ProfilTestdaten.lesen(nurKopf);
        Sitzung s = Sitzung.mitProfil(z, new TestZwischenablage(), new TestDialoge());

        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(0, z.eintraege());
        assertTrue(s.profilanzeige().text().startsWith("Profil „Beispiel-KV“: 0 Einträge, Prüfsumme "));
    }

    @Test
    void einEintragStehtInDerEinzahl() {
        assertEquals("Profil „A“: 1 Eintrag, Prüfsumme " + ZWOELF, Texte.profilGeladen("A", 1, ZWOELF));
    }

    @Test
    void diePruefsummeStehtMitZwoelfZeichenInDerZeileUndMitVierundsechzigInDerKurzinfo() {
        byte[] bytes = ProfilTestdaten.bytesA();
        String summe = ProfilTestdaten.sha256(bytes);
        Profilanzeige a = Sitzung.mitProfil(ProfilTestdaten.profilA(), new TestZwischenablage(), new TestDialoge())
                .profilanzeige();

        assertEquals(64, summe.length());
        assertTrue(summe.matches("[0-9a-f]{64}"), "Kleinbuchstaben-Hex");
        assertTrue(a.text().endsWith("Prüfsumme " + summe.substring(0, 12)));
        assertFalse(a.text().contains(summe.substring(0, 13)), "nur 12 Zeichen in der Zeile");
        assertEquals("Prüfsumme (SHA-256) der Profildatei: " + summe, a.kurzinfo());
        assertEquals(Texte.profilKurzinfo(summe), a.kurzinfo());
    }

    @Test
    void einNameMitUndZeichenOderMarkupBleibtReinerText() {
        String name = "A & B <b>x</b>";

        String text = Texte.profilGeladen(name, 2, ZWOELF);

        assertEquals("Profil „A & B <b>x</b>“: 2 Einträge, Prüfsumme " + ZWOELF, text);
    }

    @Test
    void jedeFehlerartHatEineZeileMitZeilennummerOderDateiUndFestemText() {
        List<ProfilFehler> alle = new ArrayList<>();
        for (Fehlerart art : Fehlerart.values()) {
            alle.add(new ProfilFehler(art.dateiweit() ? 0 : 7, art));
        }
        for (ProfilFehler f : alle) {
            String liste = Texte.profilFehlerliste(List.of(f), false);
            String erwartet = (f.zeile() == 0 ? "Datei" : "Zeile 7") + ": " + f.art().text();
            assertTrue(liste.lines().anyMatch(erwartet::equals), "Zeile fuer " + f.art().name());
            assertFalse(liste.contains(MARKE));
            assertFalse(liste.contains("weitere Fehler nicht aufgeführt"));
        }
    }

    @Test
    void dieFehlerlisteNenntKopfsatzWeitereFehlerUndDieFolgeDesFortfahrens() {
        String liste = Texte.profilFehlerliste(List.of(new ProfilFehler(12, Fehlerart.UNBEKANNTER_SCHLUESSEL)), true);

        assertTrue(liste.startsWith("Die Profildatei ist fehlerhaft."));
        assertTrue(liste.contains("Zeile 12: unbekannter Schlüssel"));
        assertTrue(liste.contains("(weitere Fehler nicht aufgeführt)"));
        assertTrue(liste.contains("„Ohne Profil fortfahren“"));
        assertTrue(liste.contains("Namen aus dem Profil werden dann nicht geschützt"));
    }

    @Test
    void festeTexteEnthaltenKeinenProfilinhalt() {
        for (String text : List.of(Texte.PROFIL_KEIN, Texte.PROFIL_OHNE_FORTGEFAHREN, Texte.PROFIL_GESPERRT,
                Texte.PROFILFEHLER, Texte.OHNE_PROFIL_FORTFAHREN, Texte.NAME_PROFILSTATUS,
                Texte.NAME_PROFILFEHLER, Texte.TITEL_PROFILFEHLER)) {
            assertFalse(text.contains(MARKE));
        }
        assertEquals("Profil fehlerhaft: siehe „Profilfehler …“", Texte.PROFIL_GESPERRT);
        assertEquals("Profilfehler …", Texte.PROFILFEHLER);
    }

    @Test
    void dieAnzeigeEinesFehlerhaftenProfilsEnthaeltNurZahlen() {
        for (int anzahl : List.of(1, 2, 10, 11, 40)) {
            ProfilZustand z = ProfilTestdaten.fehlerhaft(anzahl);
            Profilanzeige a = Sitzung.mitProfil(z, new TestZwischenablage(), new TestDialoge()).profilanzeige();

            assertEquals(Texte.profilFehlerhaft(z.fehler().size(), z.weitereFehler()), a.text());
            assertEquals("", a.kurzinfo());
            assertFalse(a.text().contains(MARKE));
        }
    }
}
