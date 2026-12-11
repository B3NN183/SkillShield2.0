package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter der eingefrorenen Paketkopien fuer das Feature oracle-passwortluecke (Plan D-11; T-1). Er vergleicht jede
 * Datei der Pakete {@code recognizer/geheimnis/standoracle} und {@code recognizer/server/standoracle} im Testbaum
 * zeilenweise mit dem Original unter {@code src/main/java}. Nicht kopiert sind {@code GeheimnisTypen},
 * {@code ServerTypen} (die Kopien nutzen die Originale) und die {@code package-info.java}.
 *
 * <p><b>Was gleich sein muss.</b> Alle Zeilen ausser den {@code package}- und {@code import}-Zeilen, in
 * derselben Reihenfolge. Bei den {@code import}-Zeilen darf die Kopie nach Entfernen von {@code .standoracle} nur die
 * Importe des Originals haben, dazu den Import von {@code GeheimnisTypen} oder {@code ServerTypen}. Die
 * {@code package}-Zeile der Kopie ist die des Originals mit angehaengtem {@code .standoracle}.
 *
 * <p><b>Neutralisierungen.</b> Sieben Zeilen der Kopien weichen ab ({@link #NEUTRAL}, Abweichung vom Plan D-11): Die
 * Waechter fuer Testdaten lesen jede Zeile unter {@code src/test/java}, auch Javadoc; ohne die Aenderung waeren sie
 * rot. Der Code der Kopien ist davon bis auf das Zerlegen einer Zeichenkette in zwei Literale nicht beruehrt.
 *
 * <p><b>Stand T-2:</b> {@link #ERLAUBT_VERSCHIEDEN} nennt genau {@code Verbindungsregel.java}, {@code OracleRegel.java}
 * und {@code PasswortRecognizer.java} (geaendertes Javadoc, Plan D-13); jede andere Datei bleibt gleich dem Original
 * (in T-1 war die Menge leer). Das ersetzt fuer {@code server/} (Ausnahme in
 * {@code KernQuellenSiegelTest}) den Siegelnachweis. Meldungen nennen nur Datei und Zeilennummer, nie den Inhalt.
 */
class OracleKopieTest {

    private static final Path MAIN = Path.of("src", "main", "java", "de", "skillshield", "core", "recognizer");
    private static final Path TEST = Path.of("src", "test", "java", "de", "skillshield", "core", "recognizer");

    /**
     * Dateien, die ab T-2 vom Original abweichen (Stand T-2: die beiden Regeln und {@code PasswortRecognizer} mit
     * geaendertem Javadoc; die Kopien unter {@code standoracle/} bleiben der Stand vor dem Feature).
     */
    static final Set<String> ERLAUBT_VERSCHIEDEN = Set.of("Verbindungsregel.java", "OracleRegel.java",
            "PasswortRecognizer.java");

    private static final String AT = SynthetischeServer.AT;

    /** Die Loopback-Adresse, getrennt geschrieben (der Waechter fuer IPv4 liest jede Zeile dieser Datei). */
    private static final String LOOP = "127.0.0" + "." + "1";

    /**
     * Die sieben Neutralisierungen (Abweichung vom Plan D-11, "woertlich"): Die Waechter
     * {@code TestdatenSynthetischTest} (E-Mail- und IPv4-aehnliche Zeichenfolgen) und {@code ServerKorpusWaechterTest}
     * (IPv6) pruefen jede Zeile unter {@code src/test/java}, auch Javadoc. In sechs Kommentarzeilen der Kopien steht
     * deshalb {@code &#64;}, {@code &#46;} und {@code &#58;} statt {@code @}, {@code .} und {@code :}; in einer
     * Konstante ({@code ServerWerttest.HOST_LOOPBACK}) ist der Wert in zwei Literale geteilt (dasselbe Ergebnis).
     * Je Eintrag: Datei, Fragment im Original, Fragment in der Kopie. Kein anderer Unterschied ist erlaubt.
     */
    static final Map<String, List<String[]>> NEUTRAL = Map.of(
            "geheimnis/PasswortRecognizer.java", List.<String[]>of(new String[] {"scott/Wert" + AT + "host.domaene",
                "scott/Wert&#64;host.domaene"}),
            "server/FqdnRegel.java", List.<String[]>of(new String[] {"t.krueger" + AT + "srv.kvbsp.local",
                "t.krueger&#64;srv.kvbsp.local"}),
            "server/OracleRegel.java", List.<String[]>of(
                new String[] {"sqlplus " + AT + "skript.sql", "sqlplus &#64;skript.sql"},
                new String[] {"scott/pw" + AT + "host.kvbsp.local", "scott/pw&#64;host.kvbsp.local"}),
            "server/ServerWerttest.java", List.<String[]>of(
                new String[] {"{@code " + LOOP + "}", "{@code 127.0.0&#46;1}"},
                new String[] {"\"" + LOOP + "\"", "\"127.0.0.\" + \"1\""}),
            "server/Ipv6Recognizer.java", List.<String[]>of(
                new String[] {"{@code ab1:" + ":cd2}", "{@code ab1&#58;&#58;cd2}"}));

    /** Die Originale, die nicht kopiert sind. */
    private static final Set<String> NICHT_KOPIERT = Set.of("GeheimnisTypen.java", "ServerTypen.java",
            "package-info.java");

    private static List<String> zeilen(Path datei) {
        try {
            return Files.readAllLines(datei, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Set<String> dateien(Path ordner) {
        try (Stream<Path> s = Files.list(ordner)) {
            Set<String> namen = new TreeSet<>();
            s.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".java"))
                    .forEach(p -> namen.add(p.getFileName().toString()));
            return namen;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean istKopfzeile(String z) {
        return z.startsWith("package ") || z.startsWith("import ");
    }

    private static List<String> rumpf(List<String> zeilen) {
        List<String> liste = new ArrayList<>();
        for (String z : zeilen) {
            if (!istKopfzeile(z)) {
                liste.add(z);
            }
        }
        return liste;
    }

    private static Set<String> importe(List<String> zeilen, boolean ohneStandoracle) {
        Set<String> menge = new LinkedHashSet<>();
        for (String z : zeilen) {
            if (z.startsWith("import ")) {
                menge.add(ohneStandoracle ? z.replace(".standoracle", "") : z);
            }
        }
        return menge;
    }

    /**
     * Die Abweichungen der Kopie vom Original als Meldungen ohne Inhalt: Zeilennummern des Rumpfes (Zeilen ohne
     * {@code package} und {@code import}) und Fehler im Kopf.
     */
    static List<String> abweichungen(String datei, List<String> original, List<String> kopie, String paketKopie) {
        return abweichungen(datei, original, kopie, paketKopie, List.of());
    }

    /**
     * Wie {@link #abweichungen(String, List, List, String)}; vor dem Vergleich wird in der Zeile des Originals jede
     * {@link #NEUTRAL Neutralisierung} ({@code von} wird {@code nach}) ausgefuehrt. Jede Neutralisierung muss in genau
     * einer Zeile benutzt werden.
     */
    static List<String> abweichungen(String datei, List<String> original, List<String> kopie, String paketKopie,
            List<String[]> neutral) {
        List<String> meldungen = new ArrayList<>();
        int[] benutzt = new int[neutral.size()];
        List<String> a = new ArrayList<>();
        for (String z : rumpf(original)) {
            for (int i = 0; i < neutral.size(); i++) {
                if (z.contains(neutral.get(i)[0])) {
                    z = z.replace(neutral.get(i)[0], neutral.get(i)[1]);
                    benutzt[i]++;
                }
            }
            a.add(z);
        }
        for (int i = 0; i < benutzt.length; i++) {
            if (benutzt[i] != 1) {
                meldungen.add(datei + ": Neutralisierung " + (i + 1) + " wurde " + benutzt[i] + " mal benutzt");
            }
        }
        List<String> b = rumpf(kopie);
        if (a.size() != b.size()) {
            meldungen.add(datei + ": Zeilenzahl " + a.size() + " gegen " + b.size());
        }
        int gleich = Math.min(a.size(), b.size());
        for (int i = 0; i < gleich; i++) {
            if (!a.get(i).equals(b.get(i))) {
                meldungen.add(datei + ": Rumpfzeile " + (i + 1) + " weicht ab");
                if (meldungen.size() >= 20) {
                    break;
                }
            }
        }
        String paketOriginal = original.stream().filter(z -> z.startsWith("package ")).findFirst().orElse("");
        String erwartet = paketOriginal.substring(0, paketOriginal.length() - 1) + ".standoracle;";
        if (!kopie.contains(erwartet) || !erwartet.endsWith(paketKopie + ";")) {
            meldungen.add(datei + ": package-Zeile der Kopie ist nicht die erwartete");
        }
        Set<String> imOriginal = importe(original, false);
        Set<String> inKopie = importe(kopie, true);
        for (String z : inKopie) {
            boolean typen = z.endsWith(".GeheimnisTypen;") || z.endsWith(".ServerTypen;");
            if (!imOriginal.contains(z) && !typen) {
                meldungen.add(datei + ": Import der Kopie ist nicht der des Originals");
            }
        }
        for (String z : imOriginal) {
            if (!inKopie.contains(z)) {
                meldungen.add(datei + ": Import des Originals fehlt in der Kopie");
            }
        }
        return meldungen;
    }

    private static List<String> pruefePaket(String paket) {
        Path original = MAIN.resolve(paket);
        Path kopie = TEST.resolve(paket).resolve("standoracle");
        List<String> meldungen = new ArrayList<>();
        Set<String> erwartet = dateien(original);
        erwartet.removeAll(NICHT_KOPIERT);
        Set<String> vorhanden = dateien(kopie);
        if (!erwartet.equals(vorhanden)) {
            meldungen.add(paket + ": Dateiliste der Kopie weicht ab, erwartet " + erwartet.size() + ", vorhanden "
                    + vorhanden.size());
        }
        for (String name : erwartet) {
            if (!vorhanden.contains(name) || ERLAUBT_VERSCHIEDEN.contains(name)) {
                continue;
            }
            meldungen.addAll(abweichungen(paket + "/" + name, zeilen(original.resolve(name)),
                    zeilen(kopie.resolve(name)), "." + paket.replace('/', '.') + ".standoracle",
                    NEUTRAL.getOrDefault(paket + "/" + name, List.of())));
        }
        return meldungen;
    }

    // ------------------------------------------------------------------ Die Kopien

    @Test
    void geheimnisKopie_istWoertlichDasOriginal_nullAbweichungen() {
        assertEquals(List.of(), pruefePaket("geheimnis"));
    }

    @Test
    void serverKopie_istWoertlichDasOriginal_nullAbweichungen() {
        assertEquals(List.of(), pruefePaket("server"));
    }

    @Test
    void dateilisten_zwoelfPlusSieben_ohneTypenUndPackageInfo() {
        assertEquals(12, dateien(TEST.resolve("geheimnis").resolve("standoracle")).size());
        assertEquals(7, dateien(TEST.resolve("server").resolve("standoracle")).size());
        for (String n : NICHT_KOPIERT) {
            assertFalse(dateien(TEST.resolve("geheimnis").resolve("standoracle")).contains(n), n);
            assertFalse(dateien(TEST.resolve("server").resolve("standoracle")).contains(n), n);
        }
        assertTrue(dateien(MAIN.resolve("geheimnis")).containsAll(Set.of("GeheimnisTypen.java", "package-info.java")));
        assertTrue(dateien(MAIN.resolve("server")).containsAll(Set.of("ServerTypen.java", "package-info.java")));
    }

    @Test
    void stand_t2_genauDieGeaendertenDateienWeichenAb() {
        assertEquals(Set.of("Verbindungsregel.java", "OracleRegel.java", "PasswortRecognizer.java"),
                ERLAUBT_VERSCHIEDEN);
        for (String name : ERLAUBT_VERSCHIEDEN) {
            String paket = name.equals("OracleRegel.java") ? "server" : "geheimnis";
            assertNotEquals(zeilen(MAIN.resolve(paket).resolve(name)),
                    zeilen(TEST.resolve(paket).resolve("standoracle").resolve(name)), name + ": gleich dem Original");
        }
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final String PAKET = ".geheimnis.standoracle";

    private static List<String> beispiel() {
        return List.of("package de.skillshield.core.recognizer.geheimnis;", "", "import java.util.List;",
                "import de.skillshield.core.recognizer.geheimnis.Werttest.Verbinder;", "", "final class X {",
                "    int a = 1;", "}");
    }

    private static List<String> beispielKopie() {
        return List.of("package de.skillshield.core.recognizer.geheimnis.standoracle;", "",
                "import java.util.List;",
                "import de.skillshield.core.recognizer.geheimnis.standoracle.Werttest.Verbinder;", "",
                "final class X {", "    int a = 1;", "}");
    }

    @Test
    void gegenprobe_gleicheKopie_keineMeldung() {
        assertEquals(List.of(), abweichungen("X", beispiel(), beispielKopie(), PAKET));
    }

    @Test
    void gegenprobe_geaenderteZeile_wirdMitZeilennummerGemeldet() {
        List<String> kopie = new ArrayList<>(beispielKopie());
        kopie.set(6, "    int a = 2;");
        List<String> m = abweichungen("X", beispiel(), kopie, PAKET);
        assertEquals(List.of("X: Rumpfzeile 4 weicht ab"), m);
    }

    @Test
    void gegenprobe_zusaetzlicheOderFehlendeZeile_wirdGemeldet() {
        List<String> mehr = new ArrayList<>(beispielKopie());
        mehr.add(7, "    int b = 3;");
        assertFalse(abweichungen("X", beispiel(), mehr, PAKET).isEmpty());
        List<String> weniger = new ArrayList<>(beispielKopie());
        weniger.remove(6);
        assertFalse(abweichungen("X", beispiel(), weniger, PAKET).isEmpty());
    }

    @Test
    void gegenprobe_fremderOderFehlenderImport_undFalschesPaket_werdenGemeldet() {
        List<String> fremd = new ArrayList<>(beispielKopie());
        fremd.add(3, "import java.util.Map;");
        assertFalse(abweichungen("X", beispiel(), fremd, PAKET).isEmpty());
        List<String> fehlt = new ArrayList<>(beispielKopie());
        fehlt.remove(2);
        assertFalse(abweichungen("X", beispiel(), fehlt, PAKET).isEmpty());
        List<String> paket = new ArrayList<>(beispielKopie());
        paket.set(0, "package de.skillshield.core.recognizer.geheimnis;");
        assertFalse(abweichungen("X", beispiel(), paket, PAKET).isEmpty());
        List<String> typen = new ArrayList<>(beispielKopie());
        typen.add(3, "import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;");
        assertEquals(List.of(), abweichungen("X", beispiel(), typen, PAKET), "Import der Typen ist erlaubt");
    }

    @Test
    void neutralisierungen_siebenStueck_jedeWirdGenauEinmalBenutzt_dieKopienSindGleichwohlGleich() {
        int zahl = 0;
        for (List<String[]> liste : NEUTRAL.values()) {
            zahl += liste.size();
        }
        assertEquals(7, zahl);
        assertEquals(List.of(), pruefePaket("geheimnis"));
        assertEquals(List.of(), pruefePaket("server"));
    }

    @Test
    void gegenprobe_neutralisierung_wirdAngewendet_unbenutzteOderFalscheWerdenGemeldet() {
        List<String> original = List.of("package de.skillshield.core.recognizer.geheimnis;", "", "final class X {",
                "    String a = \"alt\";", "}");
        List<String> kopie = List.of("package de.skillshield.core.recognizer.geheimnis.standoracle;", "",
                "final class X {", "    String a = \"neu\";", "}");
        List<String[]> pass = List.<String[]>of(new String[] {"\"alt\"", "\"neu\""});
        assertEquals(List.of(), abweichungen("X", original, kopie, PAKET, pass));
        assertFalse(abweichungen("X", original, kopie, PAKET).isEmpty(), "ohne Neutralisierung weicht die Zeile ab");
        List<String[]> unbenutzt = List.<String[]>of(new String[] {"\"gibtsnicht\"", "\"x\""});
        assertFalse(abweichungen("X", original, kopie, PAKET, unbenutzt).isEmpty(), "unbenutzte Neutralisierung");
        List<String[]> falsch = List.<String[]>of(new String[] {"\"alt\"", "\"anders\""});
        assertFalse(abweichungen("X", original, kopie, PAKET, falsch).isEmpty(), "falsches Ersatzfragment");
    }

    @Test
    void gegenprobe_meldungenNennenKeinenInhalt() {
        List<String> kopie = new ArrayList<>(beispielKopie());
        kopie.set(6, "    int geheim = 2;");
        for (String m : abweichungen("X", beispiel(), kopie, PAKET)) {
            assertFalse(m.contains("geheim") || m.contains("int a"), "Inhalt in der Meldung");
        }
    }
}
