package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Beleg der Unabhaengigkeit der Referenz des Features eigene-begriffe (Plan Kapitel 7.3, T-2): Die Klasse
 * {@code BegriffePruefstand.Referenz} (Wortzerlegung, Faltung, Kanonik-Schreibweise, Luecken- und Markierungsregel)
 * benutzt weder {@code EigeneBegriffe} noch {@code ProfilErkenner} noch {@code ProfilZeichen} noch eine Klasse der
 * Erkenner ({@code TextScanner}, {@code ProfilScanner}, {@code ProfilLeser}); die Datei importiert diese Produktklassen
 * nur dort, wo die Frueheren Stufen als Bestand gebraucht werden (ausserhalb der Referenz). Der Test liest den
 * Quelltext. Ab Abnahme von T-2 eingefroren (Plan, Kapitel 6.2). Meldungen nennen nur Zeilennummern und Namen.
 */
class BegriffeReferenzUnabhaengigkeitTest {

    private static final Path QUELLE = Path.of("src", "test", "java", "de", "skillshield", "core",
            "BegriffePruefstand.java");
    private static final String BEGINN_REFERENZ = "public static final class Referenz {";

    /** Namen, die der Text der Referenz nicht enthalten darf. */
    static final List<String> VERBOTEN_IN_REFERENZ = List.of("EigeneBegriffe.", "EigeneBegriffe;", "ProfilErkenner",
            "ProfilZeichen", "ProfilLeser", "ProfilScanner", "TextScanner", "ProfilZustand", "Recognizer");

    /** Importe, die die Datei nicht enthalten darf (auch ausserhalb der Referenz). */
    static final List<String> VERBOTENE_IMPORTE = List.of("de.skillshield.core.profil.EigeneBegriffe;",
            "de.skillshield.core.profil.ProfilErkenner;", "de.skillshield.core.profil.ProfilZeichen;");

    static String lesen() {
        try {
            return Files.readString(QUELLE, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Meldungen (Name des verbotenen Bezugs) zu einem Quelltext; leer, wenn die Referenz unabhaengig ist. */
    static List<String> verstoesse(String quelltext) {
        List<String> meldungen = new ArrayList<>();
        int beginn = quelltext.indexOf(BEGINN_REFERENZ);
        if (beginn < 0) {
            meldungen.add("Klasse Referenz fehlt");
            return meldungen;
        }
        String referenz = quelltext.substring(beginn);
        for (String name : VERBOTEN_IN_REFERENZ) {
            if (referenz.contains(name)) {
                meldungen.add("Referenz nennt " + name);
            }
        }
        for (String zeile : quelltext.split("\n", -1)) {
            String t = zeile.strip();
            if (t.startsWith("import ")) {
                for (String imp : VERBOTENE_IMPORTE) {
                    if (t.endsWith(imp)) {
                        meldungen.add("Import " + imp);
                    }
                }
            }
        }
        return meldungen;
    }

    @Test
    void referenz_benutztNichtsAusDemProdukt() {
        List<String> verstoesse = verstoesse(lesen());
        assertTrue(verstoesse.isEmpty(), "Referenz nicht unabhaengig: " + verstoesse);
    }

    @Test
    void referenz_istEineEigeneKlasseMitEigenerWortzerlegungUndKanonik() {
        String text = lesen();
        int beginn = text.indexOf(BEGINN_REFERENZ);
        assertTrue(beginn > 0, "Klasse Referenz");
        String referenz = text.substring(beginn);
        // die eigenen Bausteine stehen in der Referenz selbst
        for (String baustein : List.of("Character.isLetter", "Character.toLowerCase", "wortzeichen(", "kanonisch(",
                "mitBestand(", "pruefeMarkierung(", "pruefeNeu(", "profil-version = 1")) {
            assertTrue(referenz.contains(baustein), "Baustein fehlt in der Referenz: " + baustein);
        }
    }

    @Test
    void gegenprobe_erkenntEinenVerbotenenBezugUndEinenVerbotenenImport() {
        String sauber = "import java.util.List;\npublic final class X {\n    public static final class Referenz {\n"
                + "        int a;\n    }\n}\n";
        assertTrue(verstoesse(sauber).isEmpty(), "sauberer Quelltext");
        for (String name : VERBOTEN_IN_REFERENZ) {
            String schlecht = sauber.replace("int a;", "Object o = " + name + "x;");
            assertFalse(verstoesse(schlecht).isEmpty(), "Bezug nicht erkannt: " + name);
        }
        for (String imp : VERBOTENE_IMPORTE) {
            String schlecht = "import " + imp + "\n" + sauber;
            assertFalse(verstoesse(schlecht).isEmpty(), "Import nicht erkannt: " + imp);
        }
        assertFalse(verstoesse("class Y {}").isEmpty(), "Datei ohne Referenz");
    }
}
