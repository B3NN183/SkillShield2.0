package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter: {@code ReferenzTresor} ist unabhaengig vom Produkt (tresor-grundlage T-2, Plan 7.3, 7.4). Die Referenz
 * liegt im selben Paket wie der spaetere Produktcode und koennte dessen paketinterne Typen ohne Import benutzen;
 * deshalb prueft der Test den Quelltext (Kommentare und Zeichenketten abgezogen) auf drei Dinge: (1) jeder Import
 * beginnt mit {@code java.} oder {@code javax.}, es gibt keinen Import und keine Nennung von {@code de.skillshield}
 * ausser der Paketzeile; (2) keiner der Typnamen des Produkts kommt als Name vor (abgeleitet aus den Dateien unter
 * {@code src/main/java/de/skillshield/vault}, nicht fest eingetragen); (3) keine Nutzung der
 * Testhilfen ({@code TresorTestdaten}, {@code Pruefling}). Selbsttests belegen, dass jede der drei Regeln anschlaegt.
 */
class ReferenzUnabhaengigkeitTest {

    private static final Path QUELLE = Path.of("src/test/java/de/skillshield/vault/ReferenzTresor.java");

    private static final Path PRODUKT = Path.of("src/main/java/de/skillshield/vault");

    /** Testhilfen, die die Referenz ebenfalls nicht benutzen darf. */
    private static final Set<String> TESTHILFEN = Set.of("TresorTestdaten", "Pruefling", "TresorStrukturFaelle",
            "TresorMutationen");

    /**
     * Typnamen des Produkts im Paket {@code de.skillshield.vault}: die Namen aller {@code *.java}-Dateien unter
     * {@code src/main/java/de/skillshield/vault} (ohne {@code package-info}). Heute gibt es dort nur
     * {@code package-info}; jede kuenftige Klasse macht diesen Test automatisch strenger.
     */
    static Set<String> produktTypnamen() throws IOException {
        Set<String> namen = new TreeSet<>(TESTHILFEN);
        try (Stream<Path> dateien = Files.list(PRODUKT)) {
            dateien.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).forEach(p -> {
                String name = p.getFileName().toString();
                if (name.endsWith(".java") && !name.equals("package-info.java")) {
                    namen.add(name.substring(0, name.length() - ".java".length()));
                }
            });
        }
        return namen;
    }

    /** Entfernt Zeilen- und Blockkommentare sowie Inhalte von Zeichen- und Zeichenkettenliteralen. */
    static String ohneKommentareUndLiterale(String quelle) {
        StringBuilder aus = new StringBuilder();
        int i = 0;
        int n = quelle.length();
        while (i < n) {
            char c = quelle.charAt(i);
            char d = i + 1 < n ? quelle.charAt(i + 1) : '\0';
            if (c == '/' && d == '/') {
                while (i < n && quelle.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && d == '*') {
                i += 2;
                while (i + 1 < n && !(quelle.charAt(i) == '*' && quelle.charAt(i + 1) == '/')) {
                    i++;
                }
                i += 2;
            } else if (c == '"' || c == '\'') {
                aus.append(c);
                i++;
                while (i < n && quelle.charAt(i) != c) {
                    i += quelle.charAt(i) == '\\' ? 2 : 1;
                }
                aus.append(c);
                i++;
            } else {
                aus.append(c);
                i++;
            }
        }
        return aus.toString();
    }

    /** Alle Verstoesse eines Quelltextes gegen die drei Regeln (leer: unabhaengig). */
    static List<String> verstoesse(String quelle, Set<String> verboteneNamen) {
        List<String> v = new ArrayList<>();
        String rein = ohneKommentareUndLiterale(quelle);
        for (String zeile : rein.split("\n")) {
            String z = zeile.strip();
            if (z.startsWith("import ")) {
                String ziel = z.substring("import ".length()).replace("static ", "").strip();
                if (!(ziel.startsWith("java.") || ziel.startsWith("javax."))) {
                    v.add("Import ausserhalb von java und javax");
                }
            }
            if (z.contains("de.skillshield") && !z.startsWith("package ")) {
                v.add("Nennung von de.skillshield");
            }
        }
        for (String teil : rein.split("[^A-Za-z0-9_$]+")) {
            if (verboteneNamen.contains(teil)) {
                v.add("Name " + teil);
            }
        }
        return v;
    }

    @Test
    void referenzTresor_importiertNurJdkUndNenntKeinenTypDesProdukts() throws IOException {
        assertTrue(Files.isRegularFile(QUELLE, LinkOption.NOFOLLOW_LINKS), "ReferenzTresor.java nicht gefunden");
        assertTrue(Files.isDirectory(PRODUKT, LinkOption.NOFOLLOW_LINKS), "Produktverzeichnis nicht gefunden");
        String quelle = Files.readString(QUELLE, StandardCharsets.UTF_8);

        assertEquals(List.of(), verstoesse(quelle, produktTypnamen()));
        assertTrue(quelle.contains("package de.skillshield.vault;"), "Paketzeile");
    }

    @Test
    void produktTypnamen_enthaeltDieTesthilfen_undKeinePackageInfo() throws IOException {
        Set<String> namen = produktTypnamen();

        assertTrue(namen.contains("TresorTestdaten") && namen.contains("Pruefling"), "Testhilfen");
        assertFalse(namen.contains("package-info"), "package-info ist kein Typ");
    }

    @Test
    void referenzTresor_nutztKeineKonsoleUndKeinJunit() throws IOException {
        String rein = ohneKommentareUndLiterale(Files.readString(QUELLE, StandardCharsets.UTF_8));

        assertFalse(rein.contains("org.junit"), "kein JUnit in der Referenz");
        assertFalse(rein.contains("System.out"), "keine Konsolenausgabe");
        assertFalse(rein.contains("System.err"), "keine Konsolenausgabe");
    }

    // ---------------------------------------------------------------------------------- Selbsttests

    @Test
    void selbsttest_importAusDemProdukt_wirdGefunden() {
        String quelle = "package de.skillshield.vault;\nimport de.skillshield.core.Finding;\nclass X { }\n";

        assertFalse(verstoesse(quelle, Set.of()).isEmpty(), "Import aus core muss auffallen");
    }

    @Test
    void selbsttest_nennungVonDeSkillshieldImCode_wirdGefunden() {
        String quelle = "package de.skillshield.vault;\nclass X { Object o = de.skillshield.core.Foo.BAR; }\n";

        assertFalse(verstoesse(quelle, Set.of()).isEmpty(), "volle Namensnennung muss auffallen");
    }

    @Test
    void selbsttest_typnameDesProdukts_wirdGefunden() {
        Set<String> namen = Set.of("Kopf", "Eintraege");

        assertFalse(verstoesse("package de.skillshield.vault;\nclass X { Kopf k; }\n", namen).isEmpty(), "Kopf");
        assertFalse(verstoesse("package de.skillshield.vault;\nclass X { Object o = Eintraege.zerlegen(); }\n",
                namen).isEmpty(), "Eintraege");
        assertFalse(verstoesse("package de.skillshield.vault;\nclass X { int x = TresorTestdaten.TEST; }\n",
                TESTHILFEN).isEmpty(), "Testhilfe");
    }

    @Test
    void selbsttest_kommentareUndLiterale_zaehlenNicht() {
        String quelle = "package de.skillshield.vault;\nimport java.util.List;\n"
                + "/** Kopf und Tresor und de.skillshield im Kommentar */\n"
                + "class X { // Kopf\n String s = \"Kopf de.skillshield\"; char c = '\\''; int kopf; }\n";

        assertEquals(List.of(), verstoesse(quelle, Set.of("Kopf", "Tresor")));
    }
}
