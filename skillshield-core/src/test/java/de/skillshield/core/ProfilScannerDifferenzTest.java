package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.ProfilScannerStand;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Differenztest "Zwei-Argument-Weg von {@link ProfilScanner} gegen die eingefrorene Kopie {@link ProfilScannerStand}"
 * (Plan eigene-begriffe, Kapitel 6.2 und 7.2, T-1; Anforderung AK-33, AK-57): Fuer alle Texte gilt
 * {@code new ProfilScanner(standard(), P).scan(t)} gleich {@code new ProfilScannerStand(standard(), P).scan(t)}
 * (Listen gleich, Feld fuer Feld), mit Profil A und mit Profil B. Die Mengen: die 22 versiegelten Mengen von
 * {@link ProfilStandSiegelTest}, die Server-Korpora (Negativkorpus, Positivkorpus, Grenzfaelle und je die ersten
 * 20 000 Texte des Negativ-Generators und der drei Positiv-Generatoren FQDN, Verbindung, IPv6) und die Profil-Korpora
 * (Negativkorpus, Positivkorpus, die ersten 20 000 Texte des Negativ-Generators). Dazu gleiche Ausnahmen (Klasse,
 * Meldung, keine Ursache, keine unterdrueckten Ausnahmen) bei {@code null}-Argumenten, bei einem werfenden Erkenner
 * und bei fehlerhaften Kandidaten, gleiche {@code recognizers()} und gleiches {@code toString()}.
 *
 * <p>Ab Abnahme von T-1 ist der Test eingefroren (Plan 6.2): Er bleibt in T-3 unveraendert gruen, wenn
 * {@code ProfilScanner} den Konstruktor mit Stufen bekommt. Zulaessige Ausnahmen gibt es keine. Meldungen nennen nur
 * Menge, Textindex und Zahlen, nie Text oder Fundwert. Die Gegenproben belegen, dass der Vergleich anschlaegt.
 *
 * <p>Abweichung vom Wortlaut des Plans (Paket {@code recognizer}): Die Mengen sind in diesem Paket
 * ({@code de.skillshield.core}) paketintern; die Kopie {@link ProfilScannerStand} ist oeffentlich und erreichbar.
 */
class ProfilScannerDifferenzTest {

    static final String SERVER_NEGATIVKORPUS = "Server-Negativkorpus";
    static final String SERVER_POSITIVKORPUS = "Server-Positivkorpus";
    static final String SERVER_GRENZFAELLE = "Server-Grenzfaelle";
    static final String SERVER_GEN_NEGATIV = "Server-Negativ-Generator (20000)";
    static final String SERVER_GEN_FQDN = "Server-FQDN-Generator (20000)";
    static final String SERVER_GEN_VERBINDUNG = "Server-Verbindung-Generator (20000)";
    static final String SERVER_GEN_IPV6 = "Server-IPv6-Generator (20000)";
    static final String PROFIL_NEGATIVKORPUS = "Profil-Negativkorpus";
    static final String PROFIL_POSITIVKORPUS = "Profil-Positivkorpus";
    static final String PROFIL_GENERATOR_20000 = "Profil-Negativ-Generator (20000)";

    private static final int ERSTE = 20_000;
    private static final String PRUEFSUMME = "ab".repeat(32);
    private static final FindingType HOST = new FindingType("HOST");

    /** Ergebnis des Vergleichs einer Menge. */
    record Messung(String menge, int texte, int funde, List<String> abweichungen) {
    }

    // ------------------------------------------------------------------ Mengen

    private static List<String> erste(List<String> texte) {
        assertTrue(texte.size() >= ERSTE, "Generator hat zu wenige Texte");
        return new ArrayList<>(texte.subList(0, ERSTE));
    }

    private static List<String> textwerte(List<ServerPositivGenerator.Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (ServerPositivGenerator.Text t : texte) {
            liste.add(t.text());
        }
        return liste;
    }

    private static List<String> texteDerMenge(String name) {
        switch (name) {
            case SERVER_NEGATIVKORPUS:
                return ServerPruefstand.negativSaetze();
            case SERVER_POSITIVKORPUS:
                return ServerPositivKorpus.faelle().stream().map(ServerPositivKorpus.Fall::text).toList();
            case SERVER_GRENZFAELLE:
                return ServerPruefstand.grenzfaelle();
            case SERVER_GEN_NEGATIV:
                return erste(ServerNegativGenerator.lauf().texte());
            case SERVER_GEN_FQDN:
                return erste(textwerte(ServerPositivGenerator.fqdn().texte()));
            case SERVER_GEN_VERBINDUNG:
                return erste(textwerte(ServerPositivGenerator.oracleOdbc().texte()));
            case SERVER_GEN_IPV6:
                return erste(textwerte(ServerPositivGenerator.ipv6().texte()));
            case PROFIL_NEGATIVKORPUS:
                return ProfilPruefstand.negativSaetze();
            case PROFIL_POSITIVKORPUS:
                return ProfilPositivKorpus.faelle().stream().map(ProfilPositivKorpus.Fall::text).toList();
            case PROFIL_GENERATOR_20000:
                return erste(ProfilNegativGenerator.lauf().texte());
            default:
                return ProfilStandSiegelTest.texte(name);
        }
    }

    private static List<String> bestandsmengen() {
        List<String> namen = new ArrayList<>(DatumMengen.NAMEN);
        namen.add(ProfilStandSiegelTest.MENGE_1I);
        return namen;
    }

    // ------------------------------------------------------------------ Vergleich

    private static Recognizer erkenner(String datei) {
        return ProfilLeser.lesen(ProfilPruefstand.bytes(datei), PRUEFSUMME).erkenner();
    }

    /** Vergleicht zwei Scanfunktionen Text fuer Text; die Meldungen nennen nur Menge, Index und Zahlen. */
    static Messung vergleiche(String menge, List<String> texte, Function<String, List<Finding>> neu,
            Function<String, List<Finding>> stand) {
        int funde = 0;
        List<String> abweichungen = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            List<Finding> a = neu.apply(texte.get(i));
            List<Finding> b = stand.apply(texte.get(i));
            funde += b.size();
            if (!a.equals(b)) {
                abweichungen.add(menge + "#" + i + ": Listen verschieden (neu " + a.size() + ", Stand " + b.size()
                        + ")");
            }
        }
        return new Messung(menge, texte.size(), funde, abweichungen);
    }

    private static void pruefeMengen(List<String> namen, String profilDatei) {
        Recognizer profil = erkenner(profilDatei);
        TextScanner basis = TextScanner.standard();
        ProfilScanner neu = new ProfilScanner(basis, profil);
        ProfilScannerStand stand = new ProfilScannerStand(basis, profil);
        for (String name : namen) {
            List<String> texte = texteDerMenge(name);
            Messung m = vergleiche(name, texte, neu::scan, stand::scan);
            assertEquals(List.of(), m.abweichungen(), name + " mit " + profilDatei + ": Abweichungen");
            assertEquals(texte.size(), m.texte(), name + ": Zahl der Texte");
        }
    }

    // ------------------------------------------------------------------ Mit Profil A

    @Test
    void mitProfilA_bestandsmengen_gleichDerKopie() {
        pruefeMengen(bestandsmengen(), "profil-a.txt");
    }

    @Test
    void mitProfilA_korporaUndReferenzTicket_gleichDerKopie() {
        pruefeMengen(List.of(ProfilStandSiegelTest.NEGATIVKORPUS, ProfilStandSiegelTest.POSITIVKORPUS,
                ProfilStandSiegelTest.REFERENZ_TICKET), "profil-a.txt");
    }

    @Test
    void mitProfilA_generatoren_gleichDerKopie() {
        pruefeMengen(List.of(ProfilStandSiegelTest.NEGATIV_GENERATOR, ProfilStandSiegelTest.POSITIV_GENERATOR,
                ProfilStandSiegelTest.VERLETZEND_GENERATOR), "profil-a.txt");
    }

    @Test
    void mitProfilA_mischmenge_gleichDerKopie() {
        pruefeMengen(List.of(ProfilStandSiegelTest.MISCHMENGE), "profil-a.txt");
    }

    @Test
    void mitProfilA_serverUndProfilKorpora_gleichDerKopie() {
        pruefeMengen(List.of(SERVER_NEGATIVKORPUS, SERVER_POSITIVKORPUS, SERVER_GRENZFAELLE, SERVER_GEN_NEGATIV,
                SERVER_GEN_FQDN, SERVER_GEN_VERBINDUNG, SERVER_GEN_IPV6, PROFIL_NEGATIVKORPUS,
                PROFIL_POSITIVKORPUS, PROFIL_GENERATOR_20000), "profil-a.txt");
    }

    // ------------------------------------------------------------------ Mit Profil B

    @Test
    void mitProfilB_bestandsmengen_gleichDerKopie() {
        pruefeMengen(bestandsmengen(), "profil-b.txt");
    }

    @Test
    void mitProfilB_korporaUndReferenzTicket_gleichDerKopie() {
        pruefeMengen(List.of(ProfilStandSiegelTest.NEGATIVKORPUS, ProfilStandSiegelTest.POSITIVKORPUS,
                ProfilStandSiegelTest.REFERENZ_TICKET), "profil-b.txt");
    }

    @Test
    void mitProfilB_generatoren_gleichDerKopie() {
        pruefeMengen(List.of(ProfilStandSiegelTest.NEGATIV_GENERATOR, ProfilStandSiegelTest.POSITIV_GENERATOR,
                ProfilStandSiegelTest.VERLETZEND_GENERATOR), "profil-b.txt");
    }

    @Test
    void mitProfilB_mischmenge_gleichDerKopie() {
        pruefeMengen(List.of(ProfilStandSiegelTest.MISCHMENGE), "profil-b.txt");
    }

    @Test
    void mitProfilB_serverUndProfilKorpora_gleichDerKopie() {
        pruefeMengen(List.of(SERVER_NEGATIVKORPUS, SERVER_POSITIVKORPUS, SERVER_GRENZFAELLE, SERVER_GEN_NEGATIV,
                SERVER_GEN_FQDN, SERVER_GEN_VERBINDUNG, SERVER_GEN_IPV6, PROFIL_NEGATIVKORPUS,
                PROFIL_POSITIVKORPUS, PROFIL_GENERATOR_20000), "profil-b.txt");
    }

    @Test
    void mengen_sindErfasstUndLiefernFunde() {
        // Die Differenz muss etwas vergleichen: Positivkorpora und Referenz-Ticket liefern Funde (Kopie als Massstab)
        Recognizer b = erkenner("profil-b.txt");
        ProfilScannerStand stand = new ProfilScannerStand(TextScanner.standard(), b);
        for (String name : List.of(ProfilStandSiegelTest.POSITIVKORPUS, ProfilStandSiegelTest.REFERENZ_TICKET,
                PROFIL_POSITIVKORPUS, SERVER_POSITIVKORPUS)) {
            Messung m = vergleiche(name, texteDerMenge(name), stand::scan, stand::scan);
            assertTrue(m.funde() > 0, name + ": keine Funde");
        }
        assertEquals(22, ProfilStandSiegelTest.NAMEN.size(), "22 versiegelte Mengen");
    }

    // ------------------------------------------------------------------ Gleiche Form und gleiche Ausnahmen

    @Test
    void recognizersUndToString_gleichDerKopie() {
        Recognizer profil = erkenner("profil-a.txt");
        TextScanner basis = TextScanner.standard();
        ProfilScanner neu = new ProfilScanner(basis, profil);
        ProfilScannerStand stand = new ProfilScannerStand(basis, profil);
        assertEquals(stand.recognizers().size(), neu.recognizers().size(), "Zahl der Erkenner");
        for (int i = 0; i < stand.recognizers().size(); i++) {
            assertTrue(stand.recognizers().get(i) == neu.recognizers().get(i), "Erkenner " + i + " gleich");
        }
        assertEquals(stand.toString(), neu.toString(), "toString");
        assertEquals(basis.recognizers().size() + 1, neu.recognizers().size(), "Standard plus Profil");
    }

    /** Ergebnis oder Ausnahme (Klasse, Meldung, Ursache, unterdrueckte) eines Aufrufs. */
    private record Ausgang(Object ergebnis, String ausnahme) {
    }

    private static Ausgang ausgang(Callable<Object> aufruf) {
        try {
            return new Ausgang(aufruf.call(), null);
        } catch (Throwable t) {
            return new Ausgang(null, t.getClass().getName() + "|" + t.getMessage() + "|ursache=" + t.getCause()
                    + "|unterdrueckt=" + t.getSuppressed().length);
        }
    }

    private static void gleich(String fall, Callable<Object> neu, Callable<Object> stand) {
        Ausgang a = ausgang(neu);
        Ausgang b = ausgang(stand);
        assertTrue(a.equals(b), fall + ": Ausgang verschieden (neu Ausnahme " + (a.ausnahme() != null)
                + ", Stand Ausnahme " + (b.ausnahme() != null) + ")");
    }

    private static final String MARKE = "BegriffeDiffMarke7Q";

    private static Finding fund(String text, int von, int bis) {
        return new Finding(HOST, text.substring(von, bis), von, bis, 0.8, "profil-wort");
    }

    @Test
    void ausnahmen_gleichDerKopie() {
        TextScanner basis = TextScanner.standard();
        Recognizer leer = text -> List.of();
        gleich("basis null", () -> new ProfilScanner(null, leer), () -> new ProfilScannerStand(null, leer));
        gleich("profil null", () -> new ProfilScanner(basis, (Recognizer) null),
                () -> new ProfilScannerStand(basis, (Recognizer) null));
        gleich("text null", () -> new ProfilScanner(basis, leer).scan(null),
                () -> new ProfilScannerStand(basis, leer).scan(null));
        Recognizer wirft = text -> {
            throw new IllegalArgumentException(MARKE + " " + text);
        };
        gleich("RuntimeException", () -> new ProfilScanner(basis, wirft).scan("Text " + MARKE),
                () -> new ProfilScannerStand(basis, wirft).scan("Text " + MARKE));
        Recognizer fehler = text -> {
            throw new AssertionError("Zustand der JVM");
        };
        gleich("Error", () -> new ProfilScanner(basis, fehler).scan("x"),
                () -> new ProfilScannerStand(basis, fehler).scan("x"));
        gleich("null-Liste", () -> new ProfilScanner(basis, text -> null).scan("abc"),
                () -> new ProfilScannerStand(basis, text -> null).scan("abc"));
        gleich("null-Element", () -> new ProfilScanner(basis, text -> Collections.singletonList(null)).scan("abc"),
                () -> new ProfilScannerStand(basis, text -> Collections.singletonList(null)).scan("abc"));
        Finding falsch = new Finding(HOST, MARKE, 0, MARKE.length(), 0.8, "profil-wort");
        gleich("falscher Fund", () -> new ProfilScanner(basis, text -> List.of(falsch)).scan("abc def ghi jkl mno"),
                () -> new ProfilScannerStand(basis, text -> List.of(falsch)).scan("abc def ghi jkl mno"));
        Finding ueberEnde = new Finding(HOST, "bc", 2, 4, 0.8, "profil-wort");
        gleich("Fund ueber das Textende", () -> new ProfilScanner(basis, text -> List.of(ueberEnde)).scan("abc"),
                () -> new ProfilScannerStand(basis, text -> List.of(ueberEnde)).scan("abc"));
        gleich("Fund in einem Text ohne Standardfund", () -> new ProfilScanner(basis,
                text -> List.of(fund(text, 0, 3))).scan("abc def"), () -> new ProfilScannerStand(basis,
                text -> List.of(fund(text, 0, 3))).scan("abc def"));
    }

    @Test
    void ausnahmeMeldung_nenntKeinenText() {
        TextScanner basis = TextScanner.standard();
        Recognizer wirft = text -> {
            throw new IllegalArgumentException(MARKE + " " + text);
        };
        Ausgang a = ausgang(() -> new ProfilScanner(basis, wirft).scan("Text " + MARKE));
        assertTrue(a.ausnahme() != null, "Ausnahme erwartet");
        assertFalse(a.ausnahme().contains(MARKE), "Marke in der Meldung");
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final List<String> PROBE = List.of(
            "Mail a@kv-beispiel.example und ArvisPro am Rechner",
            "Pfad D:\\Apps\\ArvisPro\\logs\\x.log ok", "nichts Besonderes hier", "ArvisPro ArvisPro");

    private static Function<String, List<Finding>> stand() {
        return new ProfilScannerStand(TextScanner.standard(), erkenner("profil-a.txt"))::scan;
    }

    @Test
    void gegenprobe_gleicheScanfunktion_keineAbweichung() {
        Messung m = vergleiche("Probe", PROBE, stand(), stand());
        assertEquals(List.of(), m.abweichungen());
        assertTrue(m.funde() >= 4, "die Probe liefert zu wenige Funde");
    }

    @Test
    void gegenprobe_fehlenderFund_wirdGemeldet() {
        Messung m = vergleiche("Probe", PROBE, text -> {
            List<Finding> a = stand().apply(text);
            return a.isEmpty() ? a : a.subList(1, a.size());
        }, stand());
        assertFalse(m.abweichungen().isEmpty());
        assertTrue(m.abweichungen().get(0).startsWith("Probe#0: Listen verschieden"));
    }

    @Test
    void gegenprobe_veraendertesFeld_wirdGemeldet() {
        Messung m = vergleiche("Probe", PROBE, text -> {
            List<Finding> neu = new ArrayList<>();
            for (Finding f : stand().apply(text)) {
                neu.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence(), "andere"));
            }
            return neu;
        }, stand());
        assertFalse(m.abweichungen().isEmpty());
    }

    @Test
    void gegenprobe_zusaetzlicherFund_wirdGemeldet() {
        Messung m = vergleiche("Probe", PROBE, text -> {
            List<Finding> neu = new ArrayList<>(stand().apply(text));
            int p = text.indexOf("hier");
            if (p >= 0) {
                neu.add(new Finding(HOST, "hier", p, p + 4, 0.8, "profil-wort"));
            }
            return neu;
        }, stand());
        assertEquals(1, m.abweichungen().size());
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        Messung m = vergleiche("Probe", PROBE, text -> List.of(), stand());
        assertFalse(m.abweichungen().isEmpty());
        for (String s : m.abweichungen()) {
            assertFalse(s.contains("kv-beispiel") || s.contains("ArvisPro"), "Inhalt in der Meldung");
        }
    }

    @Test
    void gegenprobe_ausgangUnterscheidetAusnahmeUndMeldung() {
        Ausgang a = ausgang(() -> {
            throw new IllegalStateException("a");
        });
        Ausgang b = ausgang(() -> {
            throw new IllegalStateException("b");
        });
        Ausgang c = ausgang(() -> {
            throw new IllegalArgumentException("a");
        });
        assertFalse(a.equals(b), "Meldung");
        assertFalse(a.equals(c), "Klasse");
        assertEquals(a, ausgang(() -> {
            throw new IllegalStateException("a");
        }));
    }
}
