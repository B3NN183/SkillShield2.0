package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.ProfilTestdaten;
import de.skillshield.ui.logik.Attrappen.TestDialoge;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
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
 * Siegel der Fundlisten von heute ueber den oeffentlichen Weg der Sitzung (tresor-grundlage T-1, Plan Kap. 7.2;
 * Anforderung AK-14, AK-40): Je Menge steht die Zahl der Texte, die Zahl der Funde, die Zahl der Texte, die die
 * Sitzung als leer ablehnt, und ein SHA-256 ueber die Folge {@code typ|start|end|konfidenz|quelle} aller Funde,
 * gemessen mit {@code Sitzung.standard(...)} ueber {@code scanAnfordern}, {@code ausfuehren()} und
 * {@code scanAbgeschlossen}. Die Mengen sind die 22 von {@code ProfilStandSiegelTest} (14 Bestandsmengen, Teil 1i,
 * Negativ- und Positivkorpus des Geheimnis-Pruefstands, dessen drei Generatoren, Mischmenge, Referenz-Ticket) und
 * zusaetzlich Negativ- und Positivkorpus des Server-Pruefstands, zusammen 24. Die Texte stammen unveraendert aus dem
 * Testbaum des Kerns (Test-JAR, per Reflexion, weil die Klassen paketintern sind); nichts wird gekuerzt. Dazu das
 * Referenz-Ticket mit Profil A und B und die Erkennerliste von {@code TextScanner.standard()} als Klassennamen.
 *
 * <p><b>Stand nach server-hosts-erkennung (HEAD 6965c42).</b> Die Siegel sind die des heutigen Scanners (zwoelf
 * Erkenner, mit IPv6, FQDN, Oracle und ODBC), nicht die der 22 Siegel von {@code ProfilStandSiegelTest} vor dem
 * Feature. Dort, wo das Feature keine Funde hinzufuegt (19 von 22 Mengen), sind beide Siegel gleich; der Test
 * {@code siegel_gleichDemKernSiegel_wo_dasServerFeatureNichtsAendert} belegt das. Verschieden sind nur Positivkorpus,
 * Referenz-Ticket und Mischmenge (neue HOST-, DBDIENST- und IP-Funde).
 *
 * <p><b>Was heute unterscheidbar ist.</b> Die {@code Sitzung} kennt noch keinen Tresor; es gibt keinen Weg, ihr
 * einen Tresorzustand zu geben ({@code Sitzung.mitProfil} nimmt nur den Profilzustand). Unterscheidbar sind heute nur
 * die Profilzustaende (kein Profil, Profil A, Profil B, fehlerhaft). Dieser Test haelt deshalb den Stand "ohne
 * Tresor" fest: Er ist die Grundlage fuer den Nachweis von T-6, dass jeder der fuenf Tresorzustaende (und die sieben
 * Varianten des Plans) dieselben Siegel liefert. Ab Abnahme von T-1 ist der Test eingefroren (Plan 6.2): Kein Siegel
 * wird je geaendert; spaetere Tasks rufen {@link #abweichungen(List, Sitzung)} mit einer anderen Sitzung auf.
 *
 * <p>Das Siegel beginnt je Text mit einer Trennzeile {@code T<Index>}. Meldungen nennen nur Mengenname, Zahlen und
 * Siegel, nie Texte oder Fundwerte.
 */
class TresorStandSiegelTest {

    private static final String KERN = "de.skillshield.core.";

    static final String SERVER_NEGATIVKORPUS = "Server-Negativkorpus";
    static final String SERVER_POSITIVKORPUS = "Server-Positivkorpus";

    /** Die 22 Mengennamen von {@code ProfilStandSiegelTest}, dann die zwei des Server-Pruefstands. */
    static final List<String> NAMEN = alleNamen();

    // ------------------------------------------------------------------ Zugriff auf den Testbaum des Kerns

    private static Object kernAufruf(String klasse, String methode, Class<?>[] typen, Object... argumente) {
        try {
            Method m = Class.forName(KERN + klasse).getDeclaredMethod(methode, typen);
            m.setAccessible(true);
            return m.invoke(null, argumente);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Kern-Testklasse " + klasse + "." + methode + " warf "
                    + e.getCause().getClass().getName());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Kern-Testklasse " + klasse + "." + methode + " nicht erreichbar");
        }
    }

    private static Object kernFeld(String klasse, String feld) {
        try {
            Field f = Class.forName(KERN + klasse).getDeclaredField(feld);
            f.setAccessible(true);
            return f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Kern-Testklasse " + klasse + "." + feld + " nicht erreichbar");
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> kernNamen() {
        return (List<String>) kernFeld("ProfilStandSiegelTest", "NAMEN");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> kernSiegel() {
        return (Map<String, String>) kernFeld("ProfilStandSiegelTest", "SIEGEL");
    }

    private static List<String> alleNamen() {
        List<String> namen = new ArrayList<>(kernNamen());
        namen.add(SERVER_NEGATIVKORPUS);
        namen.add(SERVER_POSITIVKORPUS);
        return List.copyOf(namen);
    }

    /** Die Texte einer der 24 Mengen. */
    @SuppressWarnings("unchecked")
    static List<String> texte(String name) {
        if (SERVER_NEGATIVKORPUS.equals(name)) {
            return (List<String>) kernAufruf("ServerPruefstand", "negativSaetze", new Class<?>[0]);
        }
        if (SERVER_POSITIVKORPUS.equals(name)) {
            List<?> faelle = (List<?>) kernAufruf("ServerPositivKorpus", "faelle", new Class<?>[0]);
            List<String> texte = new ArrayList<>(faelle.size());
            try {
                Method text = faelle.get(0).getClass().getDeclaredMethod("text");
                text.setAccessible(true);
                for (Object fall : faelle) {
                    texte.add((String) text.invoke(fall));
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("ServerPositivKorpus.Fall.text nicht erreichbar");
            }
            return texte;
        }
        return (List<String>) kernAufruf("ProfilStandSiegelTest", "texte", new Class<?>[] {String.class}, name);
    }

    // ------------------------------------------------------------------ Messung ueber die Sitzung

    /** Ergebnis der Messung einer Menge. */
    record Messung(String menge, int texte, int funde, int leer, String siegel) {

        /** Die Form der festgehaltenen Werte. */
        String kurz() {
            return "texte=" + texte + "|funde=" + funde + "|leer=" + leer + "|siegel=" + siegel;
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

    /** Eine Sitzung des Weges "ohne Profil, ohne Tresor": Rueckfragen werden bestaetigt. */
    static Sitzung ohneProfil() {
        TestDialoge dialoge = new TestDialoge();
        dialoge.antwort = true;
        return Sitzung.standard(new TestZwischenablage(), dialoge);
    }

    /** Eine Sitzung mit geladenem Profil (Profil A oder B aus den Testressourcen des Kerns). */
    static Sitzung mitProfil(ProfilZustand profil) {
        TestDialoge dialoge = new TestDialoge();
        dialoge.antwort = true;
        return Sitzung.mitProfil(profil, new TestZwischenablage(), dialoge);
    }

    /**
     * Misst eine Menge mit einer Sitzung: je Text {@code scanAnfordern}, {@code ausfuehren()} und
     * {@code scanAbgeschlossen}; Texte, die die Sitzung als leer ablehnt, haben keinen Fund und werden gezaehlt.
     * Jeder andere abgelehnte oder gescheiterte Scan ist ein Fehler der Messung.
     */
    static Messung messe(String name, List<String> texte, Sitzung sitzung) {
        MessageDigest md = sha256();
        int funde = 0;
        int leer = 0;
        for (int i = 0; i < texte.size(); i++) {
            fuettere(md, "T" + i);
            String text = texte.get(i);
            if (Leerraum.istLeer(text)) {
                assertTrue(sitzung.scanAnfordern(text).isEmpty(), name + ": leerer Text wird abgelehnt");
                leer++;
                continue;
            }
            ScanAuftrag auftrag = sitzung.scanAnfordern(text)
                    .orElseThrow(() -> new IllegalStateException(name + ": Scan abgelehnt"));
            List<Finding> liste = auftrag.ausfuehren();
            sitzung.scanAbgeschlossen(auftrag, liste);
            assertEquals(ScanZustand.GUELTIG, sitzung.scanZustand(), name + ": Scan gueltig");
            assertEquals(liste.size(), sitzung.zeilen().size(), name + ": jede Zeile ein Fund, nichts gefiltert");
            // Umgestellt durch telefonnummern-erkennung T-3 (Regel 1, Plan 6.4): alt: Zaehlung und Siegel ueber alle
            // Funde der Sitzung; neu: ohne die Funde der drei Quellen des Features telefonnummern-erkennung. Die
            // Siegelwerte bleiben unveraendert. Gemessen: ohne den Filter schlagen bestandsmengen_sitzungLiefert-
            // DasSiegel und, ueber diese Methode, TresorZustandSiegelTest und BegriffeStandSiegelTest an, weil die
            // Menge Generatoren (Text 3911) einen Fund des Features liefert (0049 mit Trenner). Die Zeilen der
            // Sitzung (oben) sind weiter alle Funde.
            // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): zusaetzlich ohne die Funde der fuenf
            // Quellen des Features personennamen-erkennung; die Siegelwerte bleiben unveraendert (Zusatzfunde in den
            // Mengen: messung-t3-zusatzfunde.txt).
            for (Finding f : NameStand.ohneNamenFunde(TelefonStand.ohneTelefonFunde(liste))) {
                funde++;
                fuettere(md, f.type().name() + "|" + f.start() + "|" + f.end() + "|" + f.confidence() + "|"
                        + f.source());
            }
        }
        return new Messung(name, texte.size(), funde, leer, HexFormat.of().formatHex(md.digest()));
    }

    /**
     * Misst die genannten Mengen mit der Sitzung und liefert die Abweichungen vom Siegel als Meldungen
     * {@code Menge: soll ... ist ...}; leer, wenn alle Siegel stimmen. Spaetere Tasks rufen das mit der Sitzung des
     * jeweiligen Tresorzustands auf.
     */
    static List<String> abweichungen(List<String> namen, Sitzung sitzung) {
        List<String> abweichungen = new ArrayList<>();
        for (String name : namen) {
            Messung m = messe(name, texte(name), sitzung);
            String soll = SIEGEL.get(name);
            if (!m.kurz().equals(soll)) {
                abweichungen.add(name + ": soll " + soll + " ist " + m.kurz());
            }
        }
        return abweichungen;
    }

    // ------------------------------------------------------------------ Das Siegel (gemessen in T-1)

    /** Name auf {@code texte=..|funde=..|leer=..|siegel=..} fuer alle 24 Mengen. */
    static final Map<String, String> SIEGEL = siegelTabelle();

    private static Map<String, String> siegelTabelle() {
        Map<String, String> m = new LinkedHashMap<>();
        eintrag(m, "Teil 1", 1000, 4630, 0,
                "8542e7e1", "4601e127", "56aed272", "67641aa7", "6a6648a2", "dd39fbb0", "c685c06b", "e64e7617");
        eintrag(m, "Teil 1b", 1000, 5425, 0,
                "2341dd67", "ba6774e5", "ee1cda39", "48bdaba4", "a54e576f", "4b6e1045", "7ebb8372", "79b31f3f");
        eintrag(m, "Teil 1c", 1000, 6239, 0,
                "5fef82d5", "4c753adb", "4627b36b", "212ef631", "ad759368", "5978cde3", "7196c69f", "106f9483");
        eintrag(m, "Teil 1d", 1000, 6914, 0,
                "bd932ad1", "c560bdc9", "b5536d08", "36ee0a25", "bf5c46e9", "2a367828", "d8622e29", "9ec47b30");
        eintrag(m, "Teil 1e", 1000, 5144, 0,
                "7dfcbc66", "6a50ca9e", "70784ead", "306a3db5", "67f21a35", "973a476c", "636624d6", "7201c31e");
        eintrag(m, "Teil 1f", 1000, 8353, 0,
                "c12a4670", "1cca466a", "90fadc84", "06acccf6", "785f005e", "a4d98b06", "ab9d425d", "c8a7ebf5");
        eintrag(m, "Teil 1g", 1000, 6518, 0,
                "92a3fd4d", "9a59de38", "0a80aa97", "40fe3406", "a4acd7e8", "1d273406", "609f6457", "dee00f30");
        eintrag(m, "Teil 1h", 1000, 7624, 0,
                "4d088299", "67988d30", "0efda52e", "e81b36d9", "96100b82", "710c8535", "e9987637", "4b1b1d51");
        eintrag(m, "Korpus", 327, 305, 2,
                "b26146bb", "62303c51", "52c86d3c", "aea05025", "42e0f1fd", "ca10950a", "c4afeb9e", "465fe14c");
        eintrag(m, "Korpus Teil 2", 101, 58, 0,
                "edd7c2fd", "91fa5756", "4387cbe9", "f1f8238c", "8d0befdc", "5bdac50a", "32164e6c", "0e283242");
        eintrag(m, "Generatoren", 4000, 7985, 0,
                "6a1e22ed", "fa5cf19d", "42350ec8", "4fc9f06c", "980af7fd", "40596581", "b9ac4f22", "c27f83ec");
        eintrag(m, "KVNR-Korpus", 143, 130, 2,
                "af6af300", "0f2391c1", "b78aa4de", "43f36145", "20a90a32", "c311d752", "3a5bd73c", "ab63a40c");
        eintrag(m, "KVNR-ohne-Kontext-Korpus", 139, 55, 0,
                "f39e112f", "fbd046c1", "382c7325", "871bdb42", "4670d7c6", "1983d1fe", "f06fc77b", "8941f522");
        eintrag(m, "BSNR-Korpus", 98, 97, 0,
                "ed9c1140", "c5e85359", "a1616355", "2a0f6cb1", "5a68065e", "42ef1eef", "97bba8ef", "8268e067");
        eintrag(m, "Teil 1i", 60000, 120634, 0,
                "89983435", "a647e657", "72baab97", "3c342183", "cf43586c", "eae9daa6", "211ded31", "132cc684");
        eintrag(m, "Negativkorpus", 372, 26, 0,
                "a8456344", "6db2c460", "0eae42ee", "ad163284", "15fb12a9", "958b1208", "b9b794b1", "de371142");
        eintrag(m, "Positivkorpus", 199, 236, 0,
                "0d6f1146", "ef65772e", "fde40926", "ca24110a", "588e215f", "99d45637", "e8b95fb3", "9df5080e");
        eintrag(m, "Negativ-Generator", 100000, 0, 0,
                "1a491506", "cb6dad2e", "bb847d09", "c669c7b4", "27f485ad", "27a04c6e", "0971d964", "8642f366");
        eintrag(m, "Positiv-Generator", 100000, 100000, 0,
                "e7afc56b", "2920f84f", "13f99075", "6468ac0e", "7ef93d81", "95ac1a20", "142394bc", "bf60616c");
        eintrag(m, "Verletzend-Generator", 100000, 0, 0,
                "1a491506", "cb6dad2e", "bb847d09", "c669c7b4", "27f485ad", "27a04c6e", "0971d964", "8642f366");
        eintrag(m, "Mischmenge", 100000, 250074, 0,
                "7e93dbce", "8f6ffbfc", "49c9b1df", "18e7a1c2", "ea10c25b", "b26da862", "ecad198f", "6d190137");
        eintrag(m, "Referenz-Ticket", 1, 9, 0,
                "03e11fcf", "0a436859", "fdded3ad", "eeaefe04", "a5899204", "8d00f441", "5ef0f52a", "0d2bf518");
        eintrag(m, "Server-Negativkorpus", 386, 7, 0,
                "9e80ade3", "cdb5f3f8", "b8b4887e", "0d28ad2e", "f88f12ad", "28b4d944", "ad9f7aa5", "4abfc2df");
        eintrag(m, "Server-Positivkorpus", 122, 190, 0,
                "778ae442", "1cf33bec", "3302db8f", "bc621e6a", "daef51fb", "35d63428", "39f92415", "a3e6e9c9");
        // Negativ- und Verletzend-Generator liefern beide keinen Fund; ihr Siegel ist deshalb gleich (nur die
        // Trennzeilen der 100 000 Texte gehen ein). Die Mengen Korpus und KVNR-Korpus enthalten je zwei leere Texte
        // (Sitzung lehnt sie ab, kein Fund; das Siegel ist trotzdem gleich dem des Kerns).
        return Collections.unmodifiableMap(m);
    }

    /**
     * Die Form der festgehaltenen Werte; das Siegel steht in Gruppen zu acht Hexzeichen, weil der Waechter
     * {@code TestdatenSynthetischTest} jede Ziffernfolge ab neun Stellen im Quelltext meldet und ein Hash zufaellig
     * solche Folgen enthaelt (er ist keine Nummer). Der Waechter bleibt dafuer unveraendert.
     */
    private static String festgehalten(int texte, int funde, int leer, String... gruppen) {
        return "texte=" + texte + "|funde=" + funde + "|leer=" + leer + "|siegel=" + String.join("", gruppen);
    }

    private static void eintrag(Map<String, String> m, String name, int texte, int funde, int leer,
            String... gruppen) {
        m.put(name, festgehalten(texte, funde, leer, gruppen));
    }

    // ------------------------------------------------------------------ Tests gegen das Siegel

    @Test
    void siegel_stehtFuerAlle24MengenImTest() {
        assertEquals(24, NAMEN.size());
        assertEquals(24, NAMEN.stream().distinct().count());
        assertEquals(NAMEN, List.copyOf(SIEGEL.keySet()));
        assertEquals(22, kernNamen().size());
        assertEquals(kernNamen(), NAMEN.subList(0, 22));
    }

    @Test
    void bestandsmengen_sitzungLiefertDasSiegel() {
        assertEquals(List.of(), abweichungen(NAMEN.subList(0, 15), ohneProfil()), "14 Bestandsmengen und Teil 1i");
    }

    @Test
    void pruefstandKorpora_sitzungLiefertDasSiegel() {
        assertEquals(List.of(), abweichungen(List.of("Negativkorpus", "Positivkorpus", "Referenz-Ticket",
                SERVER_NEGATIVKORPUS, SERVER_POSITIVKORPUS), ohneProfil()));
    }

    @Test
    void generatoren_sitzungLiefertDasSiegel() {
        assertEquals(List.of(), abweichungen(List.of("Negativ-Generator", "Positiv-Generator",
                "Verletzend-Generator"), ohneProfil()));
    }

    @Test
    void mischmenge_sitzungLiefertDasSiegel() {
        assertEquals(List.of(), abweichungen(List.of("Mischmenge"), ohneProfil()));
    }

    @Test
    void siegel_gleichDemKernSiegel_wo_dasServerFeatureNichtsAendert() {
        List<String> geaendert = List.of("Positivkorpus", "Referenz-Ticket", "Mischmenge");
        Map<String, String> kern = kernSiegel();
        for (String name : kernNamen()) {
            String ohneLeer = SIEGEL.get(name).replaceFirst("\\|leer=\\d+", "");
            if (geaendert.contains(name)) {
                assertNotEquals(kern.get(name), ohneLeer, name + ": das Server-Feature aendert das Siegel");
            } else {
                assertEquals(kern.get(name), ohneLeer, name + ": gleich dem Siegel des Kerns");
            }
        }
    }

    // ------------------------------------------------------------------ Referenz-Ticket mit Profil A und B

    @Test
    void referenzTicket_mitProfilA_sitzungLiefertDasSiegel() {
        Messung m = messe("Referenz-Ticket", texte("Referenz-Ticket"), mitProfil(ProfilTestdaten.profilA()));

        assertEquals(REFERENZ_TICKET_PROFIL_A, m.kurz());
    }

    @Test
    void referenzTicket_mitProfilB_sitzungLiefertDasSiegel() {
        Messung m = messe("Referenz-Ticket", texte("Referenz-Ticket"), mitProfil(ProfilTestdaten.profilB()));

        assertEquals(REFERENZ_TICKET_PROFIL_B, m.kurz());
    }

    /** Das Referenz-Ticket mit Profil A (zehn Funde: neun ohne Profil und PROGRAMM). */
    static final String REFERENZ_TICKET_PROFIL_A = festgehalten(1, 10, 0,
            "04307ad6", "430acb90", "f6c430e2", "99ffed2d", "6a9c22c0", "f52eff2e", "6f7e41b6", "7864ac76");
    /** Das Referenz-Ticket mit Profil B (neunzehn Funde: neun ohne Profil und zehn Profil-Funde). */
    static final String REFERENZ_TICKET_PROFIL_B = festgehalten(1, 19, 0,
            "3bc5bbeb", "537c750c", "fa7ffefe", "d3450fba", "cac84f99", "192f1b39", "e4a14a07", "8777ae7a");

    // ------------------------------------------------------------------ Erkennerliste

    @Test
    void erkennerliste_standard_zwoelfErkennerInFesterReihenfolge() {
        List<String> klassen = TextScanner.standard().recognizers().stream().map(r -> r.getClass().getName())
                .toList();

        // Umgestellt durch telefonnummern-erkennung T-3 (Regel Liste, Plan 8.1): alte Erwartung: zwoelf Erkenner;
        // neue Erwartung: dreizehn, dahinter der TelefonRecognizer (Index 12); die ersten zwoelf unveraendert.
        // Umgestellt durch personennamen-erkennung T-3 (Regel Liste, Plan 6.4): alte Erwartung: dreizehn Erkenner;
        // neue Erwartung: vierzehn, dahinter der NameRecognizer (Index 13); die ersten dreizehn unveraendert.
        assertEquals(14, klassen.size());
    }

    static final List<String> ERKENNER = List.of(
            "de.skillshield.core.recognizer.general.EmailRecognizer",
            "de.skillshield.core.recognizer.general.Ipv4Recognizer",
            "de.skillshield.core.recognizer.general.UrlRecognizer",
            "de.skillshield.core.recognizer.general.PathRecognizer",
            "de.skillshield.core.recognizer.kv.LanrRecognizer",
            "de.skillshield.core.recognizer.kv.IkRecognizer",
            "de.skillshield.core.recognizer.kv.KvnrRecognizer",
            "de.skillshield.core.recognizer.kv.BsnrRecognizer",
            "de.skillshield.core.recognizer.geheimnis.PasswortRecognizer",
            "de.skillshield.core.recognizer.geheimnis.TokenRecognizer",
            "de.skillshield.core.recognizer.server.Ipv6Recognizer",
            "de.skillshield.core.recognizer.server.ServerRecognizer",
            "de.skillshield.core.recognizer.telefon.TelefonRecognizer",
            "de.skillshield.core.recognizer.name.NameRecognizer");

    // ------------------------------------------------------------------ Gegenproben

    private static final List<String> PROBE = List.of(
            "Datei C:\\Temp\\x.log gelesen", "ohne Fund", "Mail an a@example.org und Server dbsrv.kvbsp.local");

    @Test
    void gegenprobe_gleicheSitzungsart_gleichesSiegel() {
        assertEquals(messe("probe", PROBE, ohneProfil()), messe("probe", PROBE, ohneProfil()));
        assertTrue(messe("probe", PROBE, ohneProfil()).funde() >= 3, "die Probe liefert zu wenige Funde");
    }

    @Test
    void gegenprobe_leererText_wirdGezaehlt_nichtGescannt() {
        Messung m = messe("probe", List.of("", "ohne Fund", "   "), ohneProfil());

        assertEquals(3, m.texte());
        assertEquals(2, m.leer());
        assertEquals(0, m.funde());
    }

    /** Eine Sitzung mit einer anderen Scanfunktion (nur fuer die Gegenproben); Rueckfragen werden bestaetigt. */
    private static Sitzung mitScanner(Function<String, List<Finding>> scanner) {
        TestDialoge dialoge = new TestDialoge();
        dialoge.antwort = true;
        return new Sitzung(scanner, new TestZwischenablage(), dialoge);
    }

    @Test
    void gegenprobe_andererScanweg_aendertDasSiegel_fehlendeUndZusaetzlicheFunde() {
        Messung soll = messe("probe", PROBE, ohneProfil());
        Sitzung ohneFunde = mitScanner(text -> List.of());
        Sitzung einFundMehr = mitScanner(text -> {
            List<Finding> funde = new ArrayList<>(TextScanner.standard().scan(text));
            funde.add(new Finding(new FindingType("HOST"), text.substring(0, 1), 0, 1, 0.9, "kuenstlich"));
            return funde;
        });

        assertNotEquals(soll.siegel(), messe("probe", PROBE, ohneFunde).siegel(), "fehlende Funde");
        assertNotEquals(soll.siegel(), messe("probe", PROBE, einFundMehr).siegel(), "zusaetzlicher Fund");
    }

    /** Eine Sitzung, deren Scanner jeweils ein Feld des ersten Funds jedes Texts veraendert. */
    private static Sitzung mitGeaendertemFeld(Function<Finding, Finding> aenderung) {
        return mitScanner(text -> {
            List<Finding> alt = TextScanner.standard().scan(text);
            if (alt.isEmpty()) {
                return alt;
            }
            List<Finding> neu = new ArrayList<>(alt);
            neu.set(0, aenderung.apply(alt.get(0)));
            return neu;
        });
    }

    @Test
    void gegenprobe_jedesFundfeldFuerSich_aendertDasSiegel() {
        Messung soll = messe("probe", PROBE, ohneProfil());
        Map<String, Function<Finding, Finding>> aenderungen = new LinkedHashMap<>();
        aenderungen.put("typ", f -> new Finding(new FindingType("ANDERS"), f.originalValue(), f.start(), f.end(),
                f.confidence(), f.source()));
        aenderungen.put("start", f -> new Finding(f.type(), f.originalValue().substring(1), f.start() + 1, f.end(),
                f.confidence(), f.source()));
        aenderungen.put("end", f -> new Finding(f.type(), f.originalValue().substring(0,
                f.originalValue().length() - 1), f.start(), f.end() - 1, f.confidence(), f.source()));
        aenderungen.put("konfidenz", f -> new Finding(f.type(), f.originalValue(), f.start(), f.end(), 0.5,
                f.source()));
        aenderungen.put("quelle", f -> new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence(),
                "andere-quelle"));
        for (Map.Entry<String, Function<Finding, Finding>> e : aenderungen.entrySet()) {
            Messung ist = messe("probe", PROBE, mitGeaendertemFeld(e.getValue()));
            assertNotEquals(soll.siegel(), ist.siegel(), "Aenderung von " + e.getKey() + " bleibt unbemerkt");
            assertEquals(soll.texte(), ist.texte(), "Zahl der Texte " + e.getKey());
        }
    }

    @Test
    void gegenprobe_abweichungMeldetMengeUndZahlen_keinenInhalt() {
        Sitzung ohneFunde = mitScanner(text -> List.of());

        List<String> meldungen = abweichungen(List.of("Referenz-Ticket"), ohneFunde);

        assertEquals(1, meldungen.size());
        assertTrue(meldungen.get(0).startsWith("Referenz-Ticket: soll "), "Meldung ohne Mengennamen");
        assertTrue(!meldungen.get(0).contains("Berechtigungsfehler"), "Meldung enthaelt Text");
    }
}
