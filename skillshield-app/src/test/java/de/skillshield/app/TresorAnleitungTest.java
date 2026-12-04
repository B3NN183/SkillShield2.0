package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.TresorAblage;
import de.skillshield.ui.logik.Texte;
import de.skillshield.vault.ReferenzTresor;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorTestdaten;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Die Anleitung {@code docs/betrieb/tresor-anleitung.md} stimmt mit dem Produkt und der Referenz ueberein
 * (tresor-grundlage T-7; AK-37, AK-38, AK-39; Plan OF-8): (a) Alle Texte des Tresors aus {@code Texte} (Meldungen,
 * Statuszeile, Dialoge, Felder, Menueeintraege) stehen woertlich in der Anleitung; (b) die Formattabelle und die
 * genannten Zahlen sind gleich den Konstanten von Produkt und Referenz, und die Tabelle trifft die Felder der
 * eingefrorenen Formatvektoren; (c) die Grenzen G-1 bis G-18 stehen je einmal als Ueberschrift und die vom Plan
 * verlangten Aussagen (G-9 erweitert, G-13, G-14, G-16 genau, Netzlaufwerk, Sicherungen, G-10, neue Meldung) sind
 * enthalten. Der Test liest nur die Anleitung und Konstanten; er schreibt nichts.
 */
class TresorAnleitungTest {

    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "tresor-anleitung.md");

    private static String roh() throws IOException {
        assertTrue(Files.isRegularFile(ANLEITUNG), "die Anleitung fehlt");
        return Files.readString(ANLEITUNG, StandardCharsets.UTF_8);
    }

    /** Leerraum (auch Zeilenumbrueche) auf ein Leerzeichen zusammengezogen: Umbrueche der Anleitung sind egal. */
    private static String normal(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    private static String anleitung() throws IOException {
        return normal(roh());
    }

    /** Der Text eines Abschnitts: von der Ueberschrift {@code "## <nummer>."} bis zur naechsten Ueberschrift. */
    private static String abschnitt(int nummer) throws IOException {
        String text = roh();
        int start = text.indexOf("\n## " + nummer + ". ");
        assertTrue(start >= 0, "Abschnitt " + nummer + " fehlt");
        int ende = text.indexOf("\n## ", start + 1);
        return text.substring(start, ende < 0 ? text.length() : ende);
    }

    // ------------------------------------------------------------------ (a) Texte

    private static boolean tresorText(String name) {
        return name.startsWith("TRESOR_") || name.startsWith("PASSWORT_") || name.startsWith("MENUE_")
                || name.startsWith("FELD_") || name.equals("WIEDERHOLUNG_ABWEICHEND") || name.equals("BITTE_WARTEN")
                || name.equals("OHNE_TRESOR_FORTFAHREN");
    }

    @Test
    void alleTexteDesTresorsAusTexteStehenWoertlichInDerAnleitung() throws Exception {
        String anleitung = anleitung();
        List<String> fehlt = new ArrayList<>();
        int gepruefte = 0;
        for (Field feld : Texte.class.getDeclaredFields()) {
            if (!Modifier.isStatic(feld.getModifiers()) || feld.getType() != String.class
                    || !tresorText(feld.getName())) {
                continue;
            }
            gepruefte++;
            String text = normal((String) feld.get(null));
            if (!anleitung.contains(text)) {
                fehlt.add(feld.getName());
            }
        }
        assertTrue(gepruefte >= 30, "es wurden Tresor-Texte gefunden: " + gepruefte);
        assertEquals(List.of(), fehlt, "diese Texte fehlen woertlich in der Anleitung");
    }

    @Test
    void diePasswortregelnDerAnleitungSindDieDerReferenz() throws IOException {
        String anleitung = anleitung();

        assertTrue(anleitung.contains("Mindestens **" + ReferenzTresor.MIN_PASSWORT + "** und höchstens **"
                + ReferenzTresor.MAX_PASSWORT + "**"));
        assertTrue(Texte.PASSWORT_ZU_KURZ.contains("mindestens " + ReferenzTresor.MIN_PASSWORT));
        assertTrue(Texte.PASSWORT_ZU_LANG.contains("höchstens " + ReferenzTresor.MAX_PASSWORT));
    }

    // ------------------------------------------------------------------ (b) Format

    private record Zeile(int offset, String laenge, String feld, String inhalt) {
    }

    private static List<Zeile> formatTabelle() throws IOException {
        Pattern zeile = Pattern.compile("^\\|\\s*(\\d+)\\s*\\|\\s*(\\d+|L)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*(.*?)\\s*\\|$");
        List<Zeile> zeilen = new ArrayList<>();
        for (String s : abschnitt(14).split("\n")) {
            Matcher m = zeile.matcher(s.strip());
            if (m.matches()) {
                zeilen.add(new Zeile(Integer.parseInt(m.group(1)), m.group(2), m.group(3), m.group(4)));
            }
        }
        return zeilen;
    }

    private static int u32(byte[] daten, int ab) {
        return ((daten[ab] & 0xFF) << 24) | ((daten[ab + 1] & 0xFF) << 16) | ((daten[ab + 2] & 0xFF) << 8)
                | (daten[ab + 3] & 0xFF);
    }

    @Test
    void dieFormattabelleTrifftDieFelderDerEingefrorenenFormatvektoren() throws IOException {
        List<Zeile> tabelle = formatTabelle();
        byte[] datei = TresorTestdaten.formatvektor100k();

        assertEquals(8, tabelle.size(), "acht Felder: " + tabelle);
        List<Integer> offsets = tabelle.stream().map(Zeile::offset).toList();
        List<String> laengen = tabelle.stream().map(Zeile::laenge).toList();
        assertEquals(List.of(0, 8, 10, 11, 15, 31, 43, 47), offsets, "Offsets der Anleitung");
        assertEquals(List.of("8", "2", "1", "4", "16", "12", "4", "L"), laengen, "Laengen der Anleitung");

        // Die Tabelle gegen die Bytes des eingefrorenen Formatvektors gelesen
        assertEquals("SKSHTRES", new String(datei, offsets.get(0), Integer.parseInt(laengen.get(0)),
                StandardCharsets.US_ASCII));
        assertTrue(tabelle.get(0).inhalt().contains("SKSHTRES"), "Kennung in der Tabelle");
        assertEquals(1, ((datei[8] & 0xFF) << 8) | (datei[9] & 0xFF), "Formatversion 1");
        assertTrue(tabelle.get(1).inhalt().contains("00 01"), "Version in der Tabelle");
        assertEquals(1, datei[10], "Verfahren 1");
        assertTrue(tabelle.get(2).inhalt().startsWith("01 = PBKDF2-HMAC-SHA-256"), "Verfahren in der Tabelle");
        assertEquals(TresorTestdaten.TEST_ITERATIONEN, u32(datei, 11), "Iterationszahl des Vektors");
        assertTrue(tabelle.get(3).inhalt().contains(ReferenzTresor.MIN_ITERATIONEN + " bis "
                + ReferenzTresor.MAX_ITERATIONEN), "Bereich der Iterationszahl");
        assertTrue(tabelle.get(3).inhalt().contains("beim Einrichten " + ReferenzTresor.STANDARD_ITERATIONEN),
                "Standard beim Einrichten");
        assertTrue(Arrays.equals(TresorTestdaten.formatSalt(), Arrays.copyOfRange(datei, 15, 31)), "Salt");
        assertTrue(Arrays.equals(TresorTestdaten.formatNonce(), Arrays.copyOfRange(datei, 31, 43)), "Nonce");
        assertEquals(datei.length - ReferenzTresor.KOPFLAENGE, u32(datei, 43), "Chiffratlaenge = Dateigroesse - 47");
        assertEquals(ReferenzTresor.KOPFLAENGE, offsets.get(7), "Chiffretext beginnt hinter dem Kopf");
        assertTrue(tabelle.get(6).inhalt().contains("minus " + ReferenzTresor.KOPFLAENGE), "Chiffratlaenge in der Tabelle");
        assertTrue(tabelle.get(6).inhalt().contains(ReferenzTresor.MIN_CHIFFRAT + " bis "
                + ReferenzTresor.MAX_CHIFFRAT), "Bereich der Chiffratlaenge");
    }

    @Test
    void dieZahlenDerAnleitungSindDieKonstantenVonProduktUndReferenz() throws IOException {
        String format = normal(abschnitt(14));

        assertEquals(ReferenzTresor.MIN_ITERATIONEN, Tresor.MIN_ITERATIONEN);
        assertEquals(ReferenzTresor.MAX_ITERATIONEN, Tresor.MAX_ITERATIONEN);
        assertEquals(ReferenzTresor.STANDARD_ITERATIONEN, Tresor.STANDARD_ITERATIONEN);
        assertEquals(ReferenzTresor.MAX_DATEI_LESEN, Tresor.MAX_DATEI);
        assertEquals(ReferenzTresor.MAX_EINTRAEGE, Tresor.MAX_EINTRAEGE);
        assertEquals(ReferenzTresor.MAX_NAME, Tresor.MAX_NAME);
        assertEquals(ReferenzTresor.MAX_DATENSUMME, Tresor.MAX_INHALT);
        assertTrue(format.contains("Bytes 0 bis " + (ReferenzTresor.KOPFLAENGE - 1) + " (" + ReferenzTresor.KOPFLAENGE
                + " Byte)"), "Kopf");
        assertTrue(format.contains("kleinste gültige Datei hat " + ReferenzTresor.MIN_DATEI + " Byte"), "kleinste Datei");
        assertTrue(format.contains("ein leerer Tresor " + (ReferenzTresor.MIN_DATEI + 1) + " Byte"), "leerer Tresor");
        assertTrue(format.contains("größte gültige Datei "
                + (ReferenzTresor.KOPFLAENGE + ReferenzTresor.MAX_CHIFFRAT) + " Byte"), "groesste Datei");
        assertTrue(format.contains("nie mehr als " + ReferenzTresor.MAX_DATEI_LESEN + " Byte"), "Lesegrenze");
        assertTrue(format.contains("(0 bis " + ReferenzTresor.MAX_EINTRAEGE + ")"), "Zahl der Eintraege");
        assertTrue(format.contains("(1 bis " + ReferenzTresor.MAX_NAME + ")"), "Namenslaenge");
        assertTrue(format.contains("höchstens " + ReferenzTresor.MAX_DATENSUMME), "Summe der Daten");
        assertTrue(format.contains("PBKDF2WithHmacSHA256"), "Verfahren der Gegenprobe");
        assertTrue(format.contains("AES/GCM/NoPadding"), "Verfahren der Gegenprobe");
        assertTrue(format.contains("GCMParameterSpec(128, nonce)"), "Tag 128 Bit");
        assertTrue(format.contains("updateAAD"), "Kopf als zugehoerige Daten");
    }

    // ------------------------------------------------------------------ Ort und Name

    @Test
    void ortUndNameStehenInDerAnleitung_nichtImRoaming() throws IOException {
        String anleitung = anleitung();

        assertEquals("skillshield-tresor.bin", TresorAblage.DATEINAME);
        assertTrue(anleitung.contains("`" + TresorAblage.DATEINAME + "`"));
        assertTrue(anleitung.contains("AppData\\Local\\SkillShield\\" + TresorAblage.DATEINAME));
        assertTrue(anleitung.contains(".local/share/skillshield/" + TresorAblage.DATEINAME));
        assertTrue(anleitung.contains("**Nicht** im Roaming-Bereich"));
        assertTrue(anleitung.contains("hängt **nicht** vom Arbeitsverzeichnis ab"));
        assertTrue(anleitung.contains("skillshield-tresor.bin.<16 Zeichen aus 0 bis 9 und a bis f>.neu"),
                "Muster der Zwischendatei");
    }

    // ------------------------------------------------------------------ (c) Grenzen und Pflichtaussagen

    private static final int ANZAHL_GRENZEN = 18;

    @Test
    void dieGrenzenG1BisG18StehenJeEinmalAlsUeberschrift_undNurDiese() throws IOException {
        Matcher m = Pattern.compile("\\*\\*G-(\\d+)[ .]").matcher(roh());
        List<Integer> nummern = new ArrayList<>();
        while (m.find()) {
            nummern.add(Integer.parseInt(m.group(1)));
        }

        Set<Integer> erwartet = new TreeSet<>();
        for (int n = 1; n <= ANZAHL_GRENZEN; n++) {
            erwartet.add(n);
        }
        assertEquals(erwartet.stream().toList(), nummern, "G-1 bis G-18, je einmal, in dieser Reihenfolge");
    }

    @Test
    void diePflichtaussagenDesPlansStehenInDerAnleitung() throws IOException {
        String anleitung = anleitung();
        String grenzen = normal(abschnitt(15));
        String sicherung = normal(abschnitt(13));

        // G-9 erweitert
        assertTrue(grenzen.contains("ganzer vorhandener Tresor"), "G-9 erweitert");
        assertTrue(grenzen.contains("nie die Vertraulichkeit"), "G-9 erweitert: nur Verfuegbarkeit");
        // G-14: Zeichen ab U+0300, nicht loeschbare Kopien
        assertTrue(grenzen.contains("mindestens ein Zeichen ab U+0300"), "G-14");
        assertTrue(grenzen.contains("nicht löschbare Textkopien"), "G-14");
        // G-16 genau
        assertTrue(grenzen.contains("nach der Prüfung** gegen einen Verbindungspunkt getauscht"), "G-16");
        assertTrue(grenzen.contains("eine dort liegende `skillshield-tresor.bin` wird ersetzt"), "G-16");
        assertTrue(grenzen.contains("Reste mit dem Namensmuster der Zwischendatei werden dort gelöscht"), "G-16");
        assertTrue(grenzen.contains("Schreibrecht im Benutzerprofil"), "G-16");
        // G-13
        assertTrue(grenzen.contains("`user.home`") && grenzen.contains("`-Duser.home`"), "G-13");
        // G-10, G-12, G-6, G-4
        assertTrue(grenzen.contains("**G-10 Kein Sperren während der Sitzung.**"), "G-10");
        assertTrue(anleitung.contains("**Während der Sitzung wird nie automatisch gesperrt**"), "G-10");
        assertTrue(anleitung.contains("**Jeder Benutzer und jeder Rechner hat einen eigenen Tresor**"), "G-12");
        assertTrue(anleitung.contains("**Ein vergessenes Passwort bedeutet: Der Inhalt des Tresors ist verloren.**"),
                "G-4");
        // Netzlaufwerk
        assertTrue(sicherung.contains("Benutzerprofil auf einem Netzlaufwerk"), "Netzlaufwerk");
        assertTrue(sicherung.contains("Eine Umbenennung kann beim Server gelingen, während Ihr Rechner einen Fehler meldet"),
                "Netzlaufwerk: Umbenennung");
        assertTrue(sicherung.contains("versuchen Sie das **neue** Passwort"), "Netzlaufwerk: neues Passwort versuchen");
        assertTrue(sicherung.contains("**ohne Zeitgrenze**"), "Netzlaufwerk: Raten");
        // Sicherungen und Schattenkopien enthalten alte Staende
        assertTrue(sicherung.contains("Volumenschattenkopien"), "Schattenkopien");
        assertTrue(sicherung.contains("enthalten alte Stände der Datei"), "alte Staende");
        // Kopie, Zuruecksetzen, ohne Tresor, vergessenes Passwort
        assertTrue(sicherung.contains("Die Kopie lässt sich mit demselben Passwort entsperren"), "Kopie");
        assertTrue(anleitung.contains("Es gibt kein Hintertürchen, keine Wiederherstellung"), "kein Hintertuerchen");
        assertTrue(anleitung.contains("**Ohne Tresor fortfahren:**"), "ohne Tresor fortfahren");
        assertTrue(anleitung.contains("**Tresor zurücksetzen**"), "zuruecksetzen");
        assertTrue(anleitung.contains("**Passwort ändern**"), "Passwort aendern");
        // die neue Meldung
        assertTrue(anleitung.contains(Texte.TRESOR_NICHT_MEHR_VORHANDEN), "Tresordatei nicht mehr vorhanden");
        // Hinweis fuer Administratoren
        assertTrue(anleitung.contains("Keine zentrale Wiederherstellung"), "Administratoren");
        assertTrue(anleitung.contains("Die Datei gehört nicht in Roaming oder Cloud"), "Administratoren");
    }

    @Test
    void dieAnleitungEnthaeltKeinPasswortUndKeineMarke() throws IOException {
        String anleitung = roh();

        assertFalse(anleitung.contains(TresorTestdaten.MARKE));
        for (char[] passwort : List.of(TresorTestdaten.passwortA(), TresorTestdaten.passwortB(),
                TresorTestdaten.passwortC())) {
            assertFalse(enthaelt(anleitung, passwort), "ein Testpasswort steht in der Anleitung");
            Arrays.fill(passwort, '\0');
        }
    }

    /** Sucht die Zeichen zeichenweise im Text, ohne aus dem Passwort je einen {@code String} zu bilden. */
    private static boolean enthaelt(String text, char[] nadel) {
        for (int i = 0; i + nadel.length <= text.length(); i++) {
            int j = 0;
            while (j < nadel.length && text.charAt(i + j) == nadel[j]) {
                j++;
            }
            if (j == nadel.length) {
                return true;
            }
        }
        return false;
    }
}
