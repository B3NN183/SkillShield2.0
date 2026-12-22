package de.skillshield.core.profil;

import static de.skillshield.core.profil.ProfilLeserHilfen.MARKE;
import static de.skillshield.core.profil.ProfilLeserHilfen.fehlerListe;
import static de.skillshield.core.profil.ProfilLeserHilfen.lesen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Prueft die Administrationsanleitung {@code docs/betrieb/profil-anleitung.md} (AK-59, OF-6): Jeder Block
 * {@code profil} laedt fehlerfrei, jeder Block {@code profil-fehler} liefert genau die in seiner ersten Zeile
 * ({@code # erwartet: ART Zeile n}) genannte Fehlerart an der genannten Zeile; die Anleitung nennt Ort, Zustaende,
 * Pruefsumme, alle Fehlerarten, Obergrenzen und die Gegenmittel gegen {@code T_Shirt}. Die Datei wird ueber
 * {@code ../docs/betrieb/} gelesen (Arbeitsverzeichnis ist das Modulverzeichnis).
 */
class ProfilAnleitungTest {

    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "profil-anleitung.md");

    private record Block(String art, String inhalt) {
    }

    private static String anleitung() {
        assertTrue(Files.isRegularFile(ANLEITUNG), "Anleitung fehlt");
        try {
            byte[] b = Files.readAllBytes(ANLEITUNG);
            return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Alle Bloecke mit den Zaeunen {@code profil} und {@code profil-fehler}; Zeilenenden als LF. */
    static List<Block> bloecke(String text) {
        List<Block> liste = new ArrayList<>();
        String art = null;
        StringBuilder inhalt = null;
        boolean fremd = false;
        for (String zeile : text.replace("\r\n", "\n").split("\n", -1)) {
            if (art == null && !fremd) {
                if (zeile.equals("```profil") || zeile.equals("```profil-fehler")) {
                    art = zeile.substring(3);
                    inhalt = new StringBuilder();
                } else if (zeile.startsWith("```")) {
                    fremd = true;
                }
            } else if (zeile.equals("```")) {
                if (art != null) {
                    liste.add(new Block(art, inhalt.toString()));
                }
                art = null;
                inhalt = null;
                fremd = false;
            } else if (art != null) {
                inhalt.append(zeile).append('\n');
            }
        }
        return liste;
    }

    private static final String ERWARTET = "# erwartet: ";

    @Test
    void jederProfilBlockLaedtFehlerfrei() {
        List<Block> profile = bloecke(anleitung()).stream().filter(b -> b.art().equals("profil")).toList();
        assertTrue(profile.size() >= 5, "Beispiele: " + profile.size());
        for (int i = 0; i < profile.size(); i++) {
            ProfilZustand z = lesen(profile.get(i).inhalt());
            assertEquals(List.of(), fehlerListe(z), "profil-Block " + i);
            assertEquals(ProfilZustand.Art.GELADEN, z.art(), "profil-Block " + i);
        }
        // das grosse Beispiel hat sieben Abschnitte und neun Eintraege
        ProfilZustand gross = lesen(profile.get(0).inhalt());
        assertEquals(7, gross.abschnitte().size());
        assertEquals(9, gross.eintraege());
    }

    @Test
    void jederFehlerBlockLiefertGenauDieGenannteFehlerartAnDerGenanntenZeile() {
        List<Block> fehler = bloecke(anleitung()).stream().filter(b -> b.art().equals("profil-fehler")).toList();
        assertTrue(fehler.size() >= 12, "Fehlerbeispiele: " + fehler.size());
        Set<Fehlerart> gezeigt = EnumSet.noneOf(Fehlerart.class);
        for (int i = 0; i < fehler.size(); i++) {
            String inhalt = fehler.get(i).inhalt();
            String erste = inhalt.substring(0, inhalt.indexOf('\n'));
            assertTrue(erste.startsWith(ERWARTET), "erste Zeile Block " + i);
            String[] teile = erste.substring(ERWARTET.length()).split(" Zeile ");
            assertEquals(2, teile.length, "Format Block " + i);
            Fehlerart art = Fehlerart.valueOf(teile[0]);
            int zeile = Integer.parseInt(teile[1]);
            assertEquals(List.of(zeile + ":" + art.name()), fehlerListe(lesen(inhalt)), "fehler-Block " + i);
            gezeigt.add(art);
        }
        assertTrue(gezeigt.size() >= 12, "verschiedene Fehlerarten: " + gezeigt.size());
    }

    @Test
    void jedeFehlerartMitDemTextAusDemProgrammSteht_inDerAnleitung() {
        String text = anleitung();
        for (Fehlerart a : Fehlerart.values()) {
            String zeile = "| `" + a.name() + "` | " + a.text() + " |";
            assertTrue(text.contains(zeile), "Fehlerart in der Tabelle: " + a.name());
        }
    }

    @Test
    void anleitungNenntOrtZustaendePruefsummeGrenzenUndGegenmittel() {
        String t = anleitung();
        List<String> pflicht = List.of("skillshield-profil.txt", "skillshield.jar",
                "neben `skillshield.jar` im Programmordner `SkillShield`", "Arbeitsverzeichnis",
                "einmal beim Start", "Kein Profil geladen (optional)", "Profil geladen",
                "Profil fehlerhaft, Scan gesperrt",
                "Ohne Profil fortfahren", "Get-FileHash -Algorithm SHA256", "sha256sum", "262 144", "512 Zeichen",
                "2 000", "`wort`", "`praefix`", "`muster`", "`stufe`", "`kontext`", "`schreibweise`", "`ausser`",
                "`anzeige`", "`domaene`", "T_Shirt", "stufe = fraglich", "kontext = Tabelle, View",
                "schreibweise = gross", "ausser = T_Shirt", "profil-version = 1", "profil-name",
                "Kommentare am Zeilenende gibt es nicht");
        for (String p : pflicht) {
            assertTrue(t.contains(p), "Anleitung nennt: " + p);
        }
    }

    @Test
    void anleitungEnthaeltBeispieleDerGegenmittelFuerTShirt_undKeineMarke() {
        String t = anleitung();
        assertFalse(t.contains(MARKE));
        long mitTShirt = bloecke(t).stream().filter(b -> b.inhalt().contains("T_*")).count();
        assertTrue(mitTShirt >= 4, "Gegenmittel-Beispiele: " + mitTShirt);
    }

    @Test
    void selbsttest_blockerkennung() {
        String text = "x\n```profil\na\nb\n```\ny\n```java\nc\n```\n```profil-fehler\nd\n```\n```\nprofil\n```\n";
        List<Block> b = bloecke(text);
        assertEquals(2, b.size());
        assertEquals(new Block("profil", "a\nb\n"), b.get(0));
        assertEquals(new Block("profil-fehler", "d\n"), b.get(1));
    }
}
