package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Dokumente widersprechen dem Programm nicht mehr (einsatzreife T-7, AK-46): (a) {@code README.md} nennt den
 * Tresor als einzige Schreibstelle, neun Dateien im Paket und die heutige Erkennung; (b) der Nachtrag in
 * {@code Plan.md} vermerkt Tresor, Profile und eigene Begriffe als umgesetzt (von der Hauptsitzung geschrieben, hier
 * nur gelesen); (c) {@code sichtpruefung.md} ist als ueberholt gekennzeichnet und nennt in S-14 die Tresordatei;
 * (d) {@code profil-anleitung.md}, Abschnitt 12, nennt die kurzen IPv6-Formen und dass Benutzerkennungen in
 * Verbindungen stehen bleiben. Der Test liest nur Dateien. Die Stichworte stehen ohne Umlaute da
 * ({@link ErsteSchritteTest#ascii} faltet den Text). Gegenproben zeigen, dass jede Pruefung an einem Text mit der
 * alten Aussage anschlaegt.
 */
class DokumenteWiderspruchsfreiTest {

    private static final Path README = Path.of("..", "README.md");
    private static final Path PLAN = Path.of("..", "Plan.md");
    private static final Path SICHT = Path.of("..", "docs", "features", "oberflaeche-mvp", "sichtpruefung.md");
    private static final Path PROFIL = Path.of("..", "docs", "betrieb", "profil-anleitung.md");

    private static String lesen(Path datei) throws IOException {
        assertTrue(Files.isRegularFile(datei), "Datei fehlt: " + datei.getFileName());
        return ErsteSchritteTest.ascii(Files.readString(datei, StandardCharsets.UTF_8).replace("\r\n", "\n"));
    }

    /** Der Text ab der Zeile mit {@code anfang} bis vor die naechste Zeile mit {@code ende}; sonst leer. */
    static String ab(String text, String anfang, String ende) {
        int start = text.startsWith(anfang) ? 0 : text.indexOf("\n" + anfang);
        if (start < 0) {
            return "";
        }
        int schluss = text.indexOf("\n" + ende, start + 1);
        return text.substring(start, schluss < 0 ? text.length() : schluss);
    }

    // ------------------------------------------------------------------ (a) README

    /** Verbotene alte Aussagen der README (gefaltet); leer, wenn keine mehr vorkommt. */
    static List<String> alteAussagen(String readme) {
        List<String> treffer = new ArrayList<>();
        for (String alt : List.of("legt keine Dateien an", "Passwoerter und Tokens, Servernamen ohne Pfad",
                "genau diese acht Dateien", "als neunte Datei hinzu")) {
            if (readme.replaceAll("\\s+", " ").contains(alt)) {
                treffer.add(alt);
            }
        }
        return treffer;
    }

    @Test
    void readme_nenntDenTresorAlsEinzigeSchreibstelle_neunDateien_unddieHeutigeErkennung() throws IOException {
        String readme = lesen(README);
        assertEquals(List.of(), alteAussagen(readme), "alte Aussagen");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(readme, List.of("genau eine Schreibstelle",
                "skillshield-tresor.bin", "%LOCALAPPDATA%\\SkillShield", "genau diese neun Dateien",
                "Erste-Schritte.txt", "docs/features/einsatzreife/pruefbericht.md")), "README");
        String erkannt = ab(readme, "- **Was heute erkannt wird", "- **");
        String nicht = ab(readme, "- **Was noch nicht erkannt wird", "- **");
        assertTrue(erkannt.length() > 100 && nicht.length() > 100, "beide Listen stehen da");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(erkannt, List.of("IPv6", "Passwoerter", "Profildatei",
                "eigenen Begriffen", "Servernamen")), "erkannt");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(nicht, List.of("Personennamen", "Telefon-",
                "Postanschriften", "Geburtsdaten", "ICD-10-Codes", "Dateien und Screenshots")), "nicht erkannt");
        assertFalse(erkannt.contains("Personennamen"), "Personennamen stehen nicht unter dem Erkannten");
    }

    // ------------------------------------------------------------------ (b) Plan.md (nur gelesen)

    @Test
    void plan_derNachtragVermerktTresorProfileUndEigeneBegriffeAlsUmgesetzt() throws IOException {
        String abschnitt = ab(lesen(PLAN), "## Nachtrag vom 07.12.2026: Stand der Umsetzung", "## ");
        assertFalse(abschnitt.isEmpty(), "der Nachtrag steht in Plan.md");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("Umgesetzt", "Tresor", "Profile",
                "eigene Begriffe", "Telefonnummern", "pruefbericht.md")), "Nachtrag");
    }

    // ------------------------------------------------------------------ (c) sichtpruefung.md

    @Test
    void sichtpruefung_istAlsUeberholtGekennzeichnet_undS14NenntDieTresordatei() throws IOException {
        String text = lesen(SICHT);
        String kopf = text.substring(0, Math.min(text.length(), 900));
        assertEquals(List.of(), ErsteSchritteTest.fehlende(kopf, List.of("Ueberholt", "pruefbericht.md")), "Kopf");
        String s14 = ab(text, "## S-14 ", "## ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(s14, List.of("Einzige erlaubte Spur",
                "skillshield-tresor.bin", "%LOCALAPPDATA%\\SkillShield")), "S-14");
    }

    // ------------------------------------------------------------------ (d) profil-anleitung.md, Abschnitt 12

    @Test
    void profilAnleitung_abschnitt12_nenntKurzeIpv6FormenUndBenutzerkennungen() throws IOException {
        String abschnitt = ab(lesen(PROFIL), "## 12. Bekannte Grenzen", "## ");
        assertFalse(abschnitt.isEmpty(), "Abschnitt 12 steht da");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("Kurze IPv6-Formen", "`::1`",
                "Benutzerkennungen in Verbindungen bleiben stehen", "User Id=", "Uid=")), "Abschnitt 12");
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_dieAlteAussageSchlaegtAn_derAbschnittWirdRichtigGeschnitten() {
        assertEquals(List.of("legt keine Dateien an"), alteAussagen("Das Programm legt keine\nDateien an."));
        assertEquals(List.of(), alteAussagen("Das Programm hat genau eine Schreibstelle."));
        String text = "# T\n## 11. Vorher\nx\n## 12. Bekannte Grenzen\n- a\n- b\n## 13. Danach\ny\n";
        assertEquals("\n## 12. Bekannte Grenzen\n- a\n- b", ab(text, "## 12. Bekannte Grenzen", "## "));
        assertEquals("", ab(text, "## 14. Gibt es nicht", "## "));
        assertEquals(List.of("Kurze IPv6-Formen"), ErsteSchritteTest.fehlende(
                ab(text, "## 12. Bekannte Grenzen", "## "), List.of("Kurze IPv6-Formen")),
                "ein Abschnitt ohne die Aussage faellt auf");
        assertEquals("## 1. A\nz", ab("## 1. A\nz", "## 1. A", "## "), "Anfang am Textbeginn");
        assertEquals("- **a\nx", ab("- **a\nx\n- **b\ny", "- **a", "- **"), "Aufzaehlungspunkt endet am naechsten");
    }
}
