package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Siegel der Fundlisten von heute (Plan profil-grundlage, Kapitel 7.1, T-1; Anforderung AK-35, AK-58 Punkt 1): Je
 * Menge steht die Zahl der Texte, die Zahl der Funde von {@code TextScanner.standard()} und ein SHA-256 ueber die
 * Folge {@code typ|start|end|konfidenz|quelle} aller Funde. Die Mengen: die 14 Bestandsmengen aus
 * {@link DatumMengen#NAMEN}, die Menge 1i ({@code DatumFuzzMengen.erzeugeKvI}), Negativ- und Positivkorpus des
 * Geheimnis-Pruefstands, dessen drei Generatoren (je 100 000 Texte), die Mischmenge und das Referenz-Ticket, zusammen
 * 22 Mengen. Ab Abnahme von T-1 ist der Test eingefroren (Plan, Kapitel 6.2): Kein Siegel wird je geaendert. Ab T-4
 * prueft derselbe Test ueber {@link #abweichungen(Function)} zusaetzlich, dass der Weg "ohne Profil" dieselben Siegel
 * liefert.
 *
 * <p>Das Siegel beginnt je Text mit einer Trennzeile {@code T<Index>}; damit unterscheidet es, in welchem Text ein
 * Fund steht, und eine leere Fundliste eines Textes geht nicht verloren. Meldungen nennen nur Mengenname, Zahlen
 * und Siegel, nie Texte oder Fundwerte. Die Gegenproben belegen, dass jede Aenderung eines Fundfelds, eines
 * zusaetzlichen oder fehlenden Funds und eine Verschiebung eines Funds in einen anderen Text das Siegel aendern.
 */
class ProfilStandSiegelTest {

    // ------------------------------------------------------------------ Mengen (Namen in fester Reihenfolge)

    static final String MENGE_1I = "Teil 1i";
    static final String NEGATIVKORPUS = "Negativkorpus";
    static final String POSITIVKORPUS = "Positivkorpus";
    static final String NEGATIV_GENERATOR = "Negativ-Generator";
    static final String POSITIV_GENERATOR = "Positiv-Generator";
    static final String VERLETZEND_GENERATOR = "Verletzend-Generator";
    static final String MISCHMENGE = "Mischmenge";
    static final String REFERENZ_TICKET = "Referenz-Ticket";

    /** Alle 22 Mengennamen in der Reihenfolge, in der sie versiegelt sind. */
    static final List<String> NAMEN = alleNamen();

    private static List<String> alleNamen() {
        List<String> namen = new ArrayList<>(DatumMengen.NAMEN);
        namen.addAll(List.of(MENGE_1I, NEGATIVKORPUS, POSITIVKORPUS, NEGATIV_GENERATOR, POSITIV_GENERATOR,
                VERLETZEND_GENERATOR, MISCHMENGE, REFERENZ_TICKET));
        return List.copyOf(namen);
    }

    /** Die Texte einer der 22 Mengen. */
    static List<String> texte(String name) {
        int index = DatumMengen.NAMEN.indexOf(name);
        if (index >= 0) {
            return DatumMengen.mengen().get(index);
        }
        switch (name) {
            case MENGE_1I:
                return DatumFuzzMengen.erzeugeKvI(DatumFuzzMengen.SEED_TEXTE_KV_I);
            case NEGATIVKORPUS:
                List<String> negativ = new ArrayList<>();
                GeheimnisFehlalarmTest.korpus().values().forEach(negativ::addAll);
                return negativ;
            case POSITIVKORPUS:
                List<String> positiv = new ArrayList<>();
                for (GeheimnisPositivKorpus.Fall f : GeheimnisPositivKorpus.faelle()) {
                    positiv.add(f.text());
                }
                return positiv;
            case NEGATIV_GENERATOR:
                return GeheimnisNegativGenerator.lauf().texte();
            case POSITIV_GENERATOR:
                List<String> generiert = new ArrayList<>();
                for (GeheimnisPositivGenerator.Text t : GeheimnisPositivGenerator.lauf().texte()) {
                    generiert.add(t.text());
                }
                return generiert;
            case VERLETZEND_GENERATOR:
                return GeheimnisPositivGenerator.verletzend().texte();
            case MISCHMENGE:
                return GeheimnisMischGenerator.texte();
            case REFERENZ_TICKET:
                return List.of(SynthetischeGeheimnisse.korpusText("referenz-ticket.txt"));
            default:
                throw new IllegalArgumentException("unbekannte Menge: " + name);
        }
    }

    // ------------------------------------------------------------------ Messung

    /** Ergebnis der Messung einer Menge. */
    record Messung(String menge, int texte, int funde, String siegel) {

        /** Die Form der festgehaltenen Werte: Zahl der Texte, Zahl der Funde, Siegel. */
        String kurz() {
            return "texte=" + texte + "|funde=" + funde + "|siegel=" + siegel;
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    private static void fuettere(MessageDigest md, String zeile) {
        md.update(zeile.getBytes(StandardCharsets.UTF_8));
        md.update((byte) '\n');
    }

    /** Messung einer Menge mit einer Scanfunktion: Zahl der Texte und Funde, SHA-256 ueber alle Funde. */
    static Messung messe(String name, List<String> texte, Function<String, List<Finding>> scan) {
        MessageDigest md = sha256();
        int funde = 0;
        for (int i = 0; i < texte.size(); i++) {
            fuettere(md, "T" + i);
            for (Finding f : scan.apply(texte.get(i))) {
                funde++;
                fuettere(md, f.type().name() + "|" + f.start() + "|" + f.end() + "|" + f.confidence() + "|"
                        + f.source());
            }
        }
        return new Messung(name, texte.size(), funde, HexFormat.of().formatHex(md.digest()));
    }

    /**
     * Misst die genannten Mengen mit der Scanfunktion und liefert die Abweichungen vom Siegel als Meldungen
     * {@code Menge: soll ... ist ...}; leer, wenn alle Siegel stimmen. Spaetere Tasks rufen das mit dem Weg
     * "ohne Profil" auf.
     */
    static List<String> abweichungen(List<String> namen, Function<String, List<Finding>> scan) {
        List<String> abweichungen = new ArrayList<>();
        for (String name : namen) {
            Messung m = messe(name, texte(name), scan);
            String soll = SIEGEL.get(name);
            if (!m.kurz().equals(soll)) {
                abweichungen.add(name + ": soll " + soll + " ist " + m.kurz());
            }
        }
        return abweichungen;
    }

    /** Wie {@link #abweichungen(List, Function)} ueber alle 22 Mengen. */
    static List<String> abweichungen(Function<String, List<Finding>> scan) {
        return abweichungen(NAMEN, scan);
    }

    // ------------------------------------------------------------------ Das Siegel (gemessen in T-1)

    /** Name auf {@code texte=..|funde=..|siegel=..} fuer alle 22 Mengen. */
    static final Map<String, String> SIEGEL = siegelTabelle();

    private static Map<String, String> siegelTabelle() {
        Map<String, String> m = new LinkedHashMap<>();
        eintrag(m, "Teil 1", 1000, 4630,
                "8542e7e1", "4601e127", "56aed272", "67641aa7", "6a6648a2", "dd39fbb0", "c685c06b", "e64e7617");
        eintrag(m, "Teil 1b", 1000, 5425,
                "2341dd67", "ba6774e5", "ee1cda39", "48bdaba4", "a54e576f", "4b6e1045", "7ebb8372", "79b31f3f");
        eintrag(m, "Teil 1c", 1000, 6239,
                "5fef82d5", "4c753adb", "4627b36b", "212ef631", "ad759368", "5978cde3", "7196c69f", "106f9483");
        eintrag(m, "Teil 1d", 1000, 6914,
                "bd932ad1", "c560bdc9", "b5536d08", "36ee0a25", "bf5c46e9", "2a367828", "d8622e29", "9ec47b30");
        eintrag(m, "Teil 1e", 1000, 5144,
                "7dfcbc66", "6a50ca9e", "70784ead", "306a3db5", "67f21a35", "973a476c", "636624d6", "7201c31e");
        eintrag(m, "Teil 1f", 1000, 8353,
                "c12a4670", "1cca466a", "90fadc84", "06acccf6", "785f005e", "a4d98b06", "ab9d425d", "c8a7ebf5");
        eintrag(m, "Teil 1g", 1000, 6518,
                "92a3fd4d", "9a59de38", "0a80aa97", "40fe3406", "a4acd7e8", "1d273406", "609f6457", "dee00f30");
        eintrag(m, "Teil 1h", 1000, 7624,
                "4d088299", "67988d30", "0efda52e", "e81b36d9", "96100b82", "710c8535", "e9987637", "4b1b1d51");
        eintrag(m, "Korpus", 327, 305,
                "b26146bb", "62303c51", "52c86d3c", "aea05025", "42e0f1fd", "ca10950a", "c4afeb9e", "465fe14c");
        eintrag(m, "Korpus Teil 2", 101, 58,
                "edd7c2fd", "91fa5756", "4387cbe9", "f1f8238c", "8d0befdc", "5bdac50a", "32164e6c", "0e283242");
        eintrag(m, "Generatoren", 4000, 7985,
                "6a1e22ed", "fa5cf19d", "42350ec8", "4fc9f06c", "980af7fd", "40596581", "b9ac4f22", "c27f83ec");
        eintrag(m, "KVNR-Korpus", 143, 130,
                "af6af300", "0f2391c1", "b78aa4de", "43f36145", "20a90a32", "c311d752", "3a5bd73c", "ab63a40c");
        eintrag(m, "KVNR-ohne-Kontext-Korpus", 139, 55,
                "f39e112f", "fbd046c1", "382c7325", "871bdb42", "4670d7c6", "1983d1fe", "f06fc77b", "8941f522");
        eintrag(m, "BSNR-Korpus", 98, 97,
                "ed9c1140", "c5e85359", "a1616355", "2a0f6cb1", "5a68065e", "42ef1eef", "97bba8ef", "8268e067");
        eintrag(m, "Teil 1i", 60000, 120634,
                "89983435", "a647e657", "72baab97", "3c342183", "cf43586c", "eae9daa6", "211ded31", "132cc684");
        eintrag(m, "Negativkorpus", 372, 26,
                "a8456344", "6db2c460", "0eae42ee", "ad163284", "15fb12a9", "958b1208", "b9b794b1", "de371142");
        eintrag(m, "Positivkorpus", 199, 223,
                "b280196b", "f742ea5d", "725c1739", "9182e779", "537e43bf", "b564fb04", "34c2584b", "faa1ac2f");
        eintrag(m, "Negativ-Generator", 100000, 0,
                "1a491506", "cb6dad2e", "bb847d09", "c669c7b4", "27f485ad", "27a04c6e", "0971d964", "8642f366");
        eintrag(m, "Positiv-Generator", 100000, 100000,
                "e7afc56b", "2920f84f", "13f99075", "6468ac0e", "7ef93d81", "95ac1a20", "142394bc", "bf60616c");
        eintrag(m, "Verletzend-Generator", 100000, 0,
                "1a491506", "cb6dad2e", "bb847d09", "c669c7b4", "27f485ad", "27a04c6e", "0971d964", "8642f366");
        eintrag(m, "Mischmenge", 100000, 238145,
                "cc1ff2d5", "3b8d8617", "ac210f3a", "d2e9f4f6", "03a2d558", "eb9040fb", "b67b9f56", "b731055e");
        eintrag(m, "Referenz-Ticket", 1, 7,
                "72446d26", "8de0f21c", "8ed22f8f", "3a0ac11d", "0179eb91", "04cd397c", "542cc8c4", "a5d10735");
        // Negativ- und Verletzend-Generator liefern beide keinen Fund; ihr Siegel ist deshalb gleich (nur die
        // Trennzeilen der 100 000 Texte gehen ein).
        return Collections.unmodifiableMap(m);
    }

    /**
     * Traegt eine Menge ein; das Siegel steht in Gruppen zu acht Hexzeichen, weil der Waechter
     * {@code TestdatenSynthetischTest} jede Ziffernfolge ab neun Stellen im Quelltext meldet und ein Hash
     * zufaellig solche Folgen enthaelt (er ist keine Nummer). Der Waechter bleibt dafuer unveraendert.
     */
    private static void eintrag(Map<String, String> m, String name, int texte, int funde, String... gruppen) {
        m.put(name, "texte=" + texte + "|funde=" + funde + "|siegel=" + String.join("", gruppen));
    }

    // ------------------------------------------------------------------ Tests gegen das Siegel

    @Test
    void siegel_stehtFuerAlle22MengenImTest() {
        assertEquals(22, NAMEN.size());
        assertEquals(22, NAMEN.stream().distinct().count());
        assertEquals(NAMEN, List.copyOf(SIEGEL.keySet()));
    }

    @Test
    void bestandsmengen_standardLiefertDasSiegel() {
        List<String> namen = new ArrayList<>(DatumMengen.NAMEN);
        namen.add(MENGE_1I);
        // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): alt: Scanfunktion
        // TextScanner.standard()::scan; neu: dieselbe Funktion ohne die Funde der drei Quellen des Features; das
        // Siegel bleibt unveraendert. Gemessen: ohne Filter schlaegt der Test an, weil die Menge Generatoren (Text
        // 3911) einen Fund des Features liefert (0049 mit Trenner; TelefonDifferenzTest#ZUSAETZLICH_T3 = 1).
        // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der fuenf
        // Quellen des Features personennamen-erkennung; das Siegel bleibt unveraendert. Gemessen: ohne Filter schlaegt
        // der Test an (Teil 1c: 23 Funde mehr, siehe messung-t3-zusatzfunde.txt).
        assertEquals(List.of(), abweichungen(namen,
                NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(TextScanner.standard()::scan))));
    }

    @Test
    void pruefstandMengen_standardLiefertDasSiegel() {
        // Umgestellt durch server-hosts-erkennung T-5: alt: Scanfunktion TextScanner.standard()::scan; neu: dieselbe
        // Funktion ohne die Funde der sechs Quellen des Features (Plan 6.6); die Siegelwerte bleiben unveraendert.
        // Betroffen sind zwei Mengen: Positivkorpus (4 neue Funde in den Eintraegen 172, 176 und 178, Oracle-Ziele)
        // und Referenz-Ticket (HOST und DBDIENST der Verbindungszeile).
        // Umgestellt durch telefonnummern-erkennung T-4 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der drei
        // Quellen des Telefon-Features; gemessen: ohne Filter schlaegt der Test an, weil die Menge Referenz-Ticket
        // 1 Fund liefert (die Rufnummer, Quelle telefon-kontext). Das Siegel bleibt unveraendert.
        // Umgestellt durch personennamen-erkennung T-4 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der fuenf
        // Quellen des Features personennamen-erkennung; gemessen: ohne Filter schlaegt der Test an, weil die Menge
        // Referenz-Ticket 1 Fund liefert (der Name hinter Melder:, Quelle name-rolle). Das Siegel bleibt unveraendert.
        assertEquals(List.of(), abweichungen(List.of(NEGATIVKORPUS, POSITIVKORPUS, REFERENZ_TICKET),
                NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(
                        ServerStand.ohneServerFunde(TextScanner.standard()::scan)))));
    }

    @Test
    void generatoren_standardLiefertDasSiegel() {
        assertEquals(List.of(), abweichungen(List.of(NEGATIV_GENERATOR, POSITIV_GENERATOR, VERLETZEND_GENERATOR),
                TextScanner.standard()::scan));
    }

    @Test
    void mischmenge_standardLiefertDasSiegel() {
        // Umgestellt durch server-hosts-erkennung T-6: alt: Scanfunktion TextScanner.standard()::scan; neu: dieselbe
        // Funktion ohne die Funde der sechs Quellen des Features (Plan 6.6); das Siegel bleibt unveraendert. Die
        // Mischmenge enthaelt Zeichenfolgen Server=a;...;Database=b: 11 929 neue ODBC-Funde (9 109 HOST, 2 820
        // DBDIENST), einzeln festgeschrieben in ServerDifferenzTest#mischmenge_odbcFunde_einzelnFestgeschrieben.
        assertEquals(List.of(), abweichungen(List.of(MISCHMENGE), ServerStand.ohneServerFunde(
                TextScanner.standard()::scan)));
    }

    @Test
    void mengen_habenDieErwarteteGroesse() {
        assertEquals(GeheimnisMischGenerator.ANZAHL, texte(MISCHMENGE).size());
        assertEquals(GeheimnisNegativGenerator.ANZAHL, texte(NEGATIV_GENERATOR).size());
        assertEquals(GeheimnisPositivGenerator.ANZAHL, texte(POSITIV_GENERATOR).size());
        assertEquals(GeheimnisPositivGenerator.ANZAHL, texte(VERLETZEND_GENERATOR).size());
        assertEquals(1, texte(REFERENZ_TICKET).size());
        assertEquals(199, texte(POSITIVKORPUS).size());
        assertEquals(372, texte(NEGATIVKORPUS).size());
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final List<String> PROBE = List.of(
            "Datei C:\\Temp\\x.log gelesen", "ohne Fund",
            "Mail an a@b.example und Passwort: " + SynthetischeGeheimnisse.P1);

    private static final String VOR = "vor";

    private static Function<String, List<Finding>> standard() {
        return TextScanner.standard()::scan;
    }

    private static Messung probe(Function<String, List<Finding>> scan) {
        return messe("probe", PROBE, scan);
    }

    @Test
    void gegenprobe_unveraenderterScanner_gleichesSiegel() {
        assertEquals(probe(standard()), probe(standard()));
        assertTrue(probe(standard()).funde() >= 3, "die Probe liefert zu wenige Funde");
    }

    /** Veraendert jeweils ein Feld des ersten Funds jedes Texts. */
    private static Function<String, List<Finding>> geaendert(Function<Finding, Finding> aenderung) {
        return text -> {
            List<Finding> alt = TextScanner.standard().scan(text);
            if (alt.isEmpty()) {
                return alt;
            }
            List<Finding> neu = new ArrayList<>(alt);
            neu.set(0, aenderung.apply(alt.get(0)));
            return neu;
        };
    }

    @Test
    void gegenprobe_jedesFundfeld_aendertDasSiegel() {
        Messung soll = probe(standard());
        List<Function<Finding, Finding>> aenderungen = List.of(
                f -> new Finding(new FindingType("HOST"), f.originalValue(), f.start(), f.end(), f.confidence(),
                        f.source()),
                f -> new Finding(f.type(), f.originalValue().substring(1), f.start() + 1, f.end(), f.confidence(),
                        f.source()),
                f -> new Finding(f.type(), f.originalValue().substring(0, f.originalValue().length() - 1),
                        f.start(), f.end() - 1, f.confidence(), f.source()),
                f -> new Finding(f.type(), f.originalValue(), f.start(), f.end(), 0.5, f.source()),
                f -> new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence(), "andere-quelle"));
        for (int i = 0; i < aenderungen.size(); i++) {
            Messung ist = probe(geaendert(aenderungen.get(i)));
            assertNotEquals(soll.siegel(), ist.siegel(), "Aenderung " + i + " bleibt unbemerkt");
            assertEquals(soll.texte(), ist.texte());
        }
    }

    @Test
    void gegenprobe_zusaetzlicherFund_aendertSiegelUndZahl() {
        Recognizer marke = text -> {
            int p = text.indexOf(VOR);
            return p < 0 ? List.of() : List.of(new Finding(new FindingType("HOST"), VOR, p, p + VOR.length(), 0.9,
                    "kuenstlich"));
        };
        List<Recognizer> liste = new ArrayList<>(TextScanner.standard().recognizers());
        liste.add(marke);
        TextScanner mit = new TextScanner(liste);
        Messung soll = messe("probe", List.of("Dienst vor Ort", "nichts"), standard());
        Messung ist = messe("probe", List.of("Dienst vor Ort", "nichts"), mit::scan);
        assertEquals(soll.funde() + 1, ist.funde());
        assertNotEquals(soll.siegel(), ist.siegel());
    }

    @Test
    void gegenprobe_fehlenderFund_aendertSiegelUndZahl() {
        Messung soll = probe(standard());
        Messung ist = probe(text -> List.of());
        assertEquals(0, ist.funde());
        assertNotEquals(soll.siegel(), ist.siegel());
        List<Finding> alle = new ArrayList<>(TextScanner.standard().scan(PROBE.get(2)));
        assertTrue(alle.size() >= 2, "die Probe braucht zwei Funde in einem Text");
        Messung einerWeniger = probe(text -> {
            List<Finding> funde = new ArrayList<>(TextScanner.standard().scan(text));
            if (text.equals(PROBE.get(2))) {
                funde.remove(funde.size() - 1);
            }
            return funde;
        });
        assertEquals(soll.funde() - 1, einerWeniger.funde());
        assertNotEquals(soll.siegel(), einerWeniger.siegel());
    }

    @Test
    void gegenprobe_fundInAnderemText_aendertDasSiegel() {
        Finding fund = new Finding(new FindingType("HOST"), "ab", 0, 2, 0.9, "kuenstlich");
        Messung inErstem = messe("probe", List.of("ab", "cd"),
                text -> text.equals("ab") ? List.of(fund) : List.of());
        Messung inZweitem = messe("probe", List.of("cd", "ab"),
                text -> text.equals("ab") ? List.of(fund) : List.of());
        assertEquals(inErstem.funde(), inZweitem.funde());
        assertNotEquals(inErstem.siegel(), inZweitem.siegel());
    }

    @Test
    void gegenprobe_verglicheneMenge_meldetAbweichungOhneInhalt() {
        List<String> meldungen = abweichungen(List.of(REFERENZ_TICKET), text -> List.of());
        assertEquals(1, meldungen.size());
        String meldung = meldungen.get(0);
        assertTrue(meldung.startsWith(REFERENZ_TICKET + ": soll "), "Meldung ohne Mengennamen");
        assertTrue(!meldung.contains("Berechtigungsfehler"), "Meldung enthaelt Text");
    }

    @Test
    void messung_nenntZahlenUndSiegel_keinenInhalt() {
        Messung m = messe("probe", PROBE, standard());
        assertTrue(m.kurz().matches("texte=\\d+\\|funde=\\d+\\|siegel=[0-9a-f]{64}"), "Form der Messung");
        assertEquals(3, m.texte());
    }
}
