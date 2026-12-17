package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Waechter fuer den Einstieg der Bildfassade (datei-import-screenshots N-102 Nr. 1, Bedingung der security): Bilder
 * werden nacheinander gelesen, weil der oeffentliche Einstieg {@code BildDatei.lesen(byte[], Dateiformat,
 * Texterkennung)} eine feste faire Sperre nimmt. Die paketinternen Einstiege ohne Sperre ({@code lesen} mit der Art
 * oder {@code gesperrt}) duerfen in den Hauptquellen nur in {@code BildDatei.java} stehen; ausserhalb des Pakets sind
 * sie nicht erreichbar, und der oeffentliche Einstieg steht ausser dort nur in {@code Dateien.java}. In {@code
 * BildDatei.java} ist die Sperre genau eine faire {@code ReentrantLock}, wird unterbrechbar genommen, im {@code
 * finally} frei gegeben, und die Frist wird erst danach angelegt. Geprueft wird wie in
 * {@link BildDekodiererWaechterTest} (Teilstring mit Wortgrenze, auch in Kommentaren); die Selbsttests zeigen, dass die
 * Suche anschlaegt.
 */
class BildEinstiegWaechterTest {

    private static final Path HAUPT = Path.of("src", "main", "java", "de", "skillshield", "io");
    private static final Path BILD = HAUPT.resolve("bild");
    private static final String DATEI = "BildDatei.java";
    private static final String EINSTIEG = "BildDatei.lesen(";
    private static final String SPERRE = "BildDatei.gesperrt(";
    /** Umwege um die Aufrufe: statischer Import und Methodenverweis (auch mit Paketnamen davor). */
    private static final String STATISCHER_IMPORT = "import static de.skillshield.io.bild.BildDatei";
    private static final String METHODENVERWEIS = "BildDatei::";

    /** Die Verstoesse einer Hauptquelle ausserhalb von {@code BildDatei.java}: sie ruft einen der Einstiege. */
    static List<String> aufrufe(String text) {
        List<String> v = new ArrayList<>();
        for (String s : List.of(EINSTIEG, SPERRE, STATISCHER_IMPORT, METHODENVERWEIS)) {
            if (BildDekodiererWaechterTest.vorkommen(text, s) > 0) {
                v.add(s);
            }
        }
        return v;
    }

    /** Die Verstoesse in {@code BildDatei.java}: Form der Sperre. */
    static List<String> sperreVerstoesse(String text) {
        List<String> v = new ArrayList<>();
        if (BildDekodiererWaechterTest.vorkommen(text, "new ReentrantLock(true)") != 1) {
            v.add("die Sperre ist nicht genau eine faire ReentrantLock");
        }
        if (BildDekodiererWaechterTest.vorkommen(text, "NACHEINANDER.lockInterruptibly()") != 1) {
            v.add("die Sperre wird nicht genau einmal unterbrechbar genommen");
        }
        if (BildDekodiererWaechterTest.vorkommen(text, "NACHEINANDER.lock()") != 0
                || BildDekodiererWaechterTest.vorkommen(text, "NACHEINANDER.tryLock(") != 0) {
            v.add("die Sperre wird anders genommen");
        }
        String t = BildDekodiererWaechterTest.normalisiert(text);
        int sperre = t.indexOf("NACHEINANDER.lockInterruptibly()");
        int frist = t.indexOf("frist.get()");
        if (sperre < 0 || frist < sperre) {
            v.add("die Frist wird vor der Sperre angelegt");
        }
        int finale = t.indexOf("finally { NACHEINANDER.unlock(); }");
        if (finale < frist) {
            v.add("die Sperre wird nicht im finally frei gegeben");
        }
        return v;
    }

    @Test
    void nurBildDateiRuftDiePaketinternenEinstiegeOhneSperre_DateienDenOeffentlichen() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        try (Stream<Path> s = Files.walk(HAUPT)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                String name = p.getFileName().toString();
                String text = Files.readString(p, StandardCharsets.UTF_8);
                boolean imBild = p.startsWith(BILD);
                if (name.equals(DATEI) && imBild) {
                    continue;
                }
                List<String> treffer = aufrufe(text);
                boolean erlaubt = name.equals("Dateien.java") && !imBild;
                if (!treffer.isEmpty() && !(erlaubt && treffer.equals(List.of(EINSTIEG)))) {
                    verstoesse.add(p.getFileName() + ": " + treffer);
                }
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void dieSperreInBildDatei_istEineFaireReentrantLock_unterbrechbar_imFinallyFrei_unddieFristKommtDanach()
            throws IOException {
        String text = Files.readString(BILD.resolve(DATEI), StandardCharsets.UTF_8);
        assertEquals(List.of(), sperreVerstoesse(text));
    }

    @Test
    void selbsttest_dieSuchenSchlagenAn() {
        assertEquals(List.of(EINSTIEG), aufrufe("return BildDatei.lesen(b, f, t);"));
        assertEquals(List.of(SPERRE), aufrufe("BildDatei . gesperrt(b, art, t, f)"));
        assertEquals(List.of(), aufrufe("BildDatei.Ergebnis e = x.lesen(b);"));
        assertEquals(List.of(STATISCHER_IMPORT), aufrufe("import static de.skillshield.io.bild.BildDatei.lesen;"));
        assertEquals(List.of(METHODENVERWEIS), aufrufe("Function<byte[], Object> f = BildDatei::lesen;"));
        assertEquals(List.of(METHODENVERWEIS), aufrufe("var f = de.skillshield.io.bild.BildDatei::gesperrt;"));
        String gut = "private static final ReentrantLock NACHEINANDER = new ReentrantLock(true);"
                + " try { NACHEINANDER.lockInterruptibly(); } catch (InterruptedException e) { }"
                + " try { return lesen(b, a, t, frist.get()); } finally { NACHEINANDER.unlock(); }";
        assertEquals(List.of(), sperreVerstoesse(gut));
        assertFalse(sperreVerstoesse(gut.replace("(true)", "()")).isEmpty(), "nicht fair");
        assertFalse(sperreVerstoesse(gut.replace("lockInterruptibly", "lock")).isEmpty(), "nicht unterbrechbar");
        assertFalse(sperreVerstoesse(gut.replace("try { NACHEINANDER", "frist.get(); try { NACHEINANDER")).isEmpty(),
                "Frist vor der Sperre");
        assertTrue(sperreVerstoesse(gut.replace("finally { NACHEINANDER.unlock(); }", "")).size() >= 1,
                "ohne finally");
    }
}
