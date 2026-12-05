package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.logik.Begriffsart;
import de.skillshield.ui.logik.Texte;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Die Texte der Anleitung {@code docs/betrieb/eigene-begriffe-anleitung.md} sind die des Produkts (eigene-begriffe
 * T-6; AK-54, AK-52; Nachtrag zu T-5): Jeder feste Text der eigenen Begriffe aus {@code Texte} (Statuszeile, Gruende,
 * Sperrgruende, Meldungen, Knoepfe, Titel, Rueckfrage, die Gruende der Ablehnungen und die Namen der festen Arten)
 * steht woertlich in der Anleitung; Zeilenumbrueche der Anleitung sind gleichgueltig. Zugaengliche Namen
 * ({@code NAME_...}) sind Texte fuer Hilfsmittel und gehoeren nicht in die Anleitung. Der Test liest nur die Anleitung
 * und Konstanten; er schreibt nichts. Die Beispiele und Grenzen der Anleitung prueft {@code BegriffeAnleitungTest}
 * im Kern.
 */
class BegriffeAnleitungTexteTest {

    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "eigene-begriffe-anleitung.md");

    /** Namen der Konstanten von {@code Texte}, die zu den eigenen Begriffen gehoeren (ohne {@code NAME_...}). */
    private static final Set<String> EINZELNE = Set.of("SCAN_OHNE_BEGRIFFE", "NICHTS_GEMERKT", "NICHTS_ENTFERNT",
            "KEINE_EIGENEN_BEGRIFFE", "HINWEIS_BEGRIFF_MERKEN", "MERKEN", "ENTFERNEN_KNOPF", "ENTFERNEN",
            "SCHLIESSEN", "FRAGE_BEGRIFF_ENTFERNEN", "MARKIERUNG_FEHLT");

    private static String normal(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    private static String anleitung() throws IOException {
        assertTrue(Files.isRegularFile(ANLEITUNG), "die Anleitung fehlt");
        return normal(Files.readString(ANLEITUNG, StandardCharsets.UTF_8));
    }

    private static boolean begriffeText(String name) {
        if (name.startsWith("NAME_")) {
            return false;
        }
        return name.startsWith("BEGRIFF") || name.startsWith("TITEL_BEGRIFF") || EINZELNE.contains(name);
    }

    @Test
    void alleFestenTexteDerEigenenBegriffeAusTexteStehenWoertlichInDerAnleitung() throws Exception {
        String anleitung = anleitung();
        List<String> fehlt = new ArrayList<>();
        int gepruefte = 0;
        for (Field feld : Texte.class.getDeclaredFields()) {
            if (!Modifier.isStatic(feld.getModifiers()) || feld.getType() != String.class
                    || !begriffeText(feld.getName())) {
                continue;
            }
            gepruefte++;
            if (!anleitung.contains(normal((String) feld.get(null)))) {
                fehlt.add(feld.getName());
            }
        }
        assertTrue(gepruefte >= 30, "es wurden Texte der Begriffe gefunden: " + gepruefte);
        assertEquals(List.of(), fehlt, "diese Texte fehlen woertlich in der Anleitung");
    }

    @Test
    void dieTexteMitZahlUndDieGruendeDerAblehnungStehenWoertlichInDerAnleitung() throws IOException {
        String anleitung = anleitung();
        List<String> fehlt = new ArrayList<>();
        for (String text : List.of(Texte.begriffeAngewendet(2), Texte.begriffeZahl(2))) {
            if (!anleitung.contains(normal(text))) {
                fehlt.add("Zahlentext");
            }
        }
        for (EigeneBegriffe.Ablehnung a : EigeneBegriffe.Ablehnung.values()) {
            if (a == EigeneBegriffe.Ablehnung.LEER) {
                continue; // der Text ist MARKIERUNG_FEHLT und wird oben geprueft
            }
            String grund = Texte.begriffAblehnung(a).substring(Texte.BEGRIFF_ABGELEHNT.length());
            if (!anleitung.contains(normal(grund))) {
                fehlt.add("Grund " + a.name());
            }
        }
        assertEquals(List.of(), fehlt, "diese Texte fehlen woertlich in der Anleitung");
    }

    @Test
    void dieFestenArtenStehenInDerAnleitungMitIhremNamen() throws IOException {
        String anleitung = anleitung();
        List<Begriffsart> arten = Begriffsart.zurWahl(ProfilZustand.keinProfil());
        assertEquals(5, arten.size(), "ohne Profil genau fuenf Arten");
        for (Begriffsart art : arten) {
            assertTrue(anleitung.contains(art.anzeige()), "Art " + art.typ() + " fehlt");
        }
        assertTrue(anleitung.contains("Programm, Server, Konto, Projekt und Sonstiger Begriff"),
                "die Reihenfolge der Wahl");
    }
}
