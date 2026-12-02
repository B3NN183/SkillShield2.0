package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.ServerGrenzlastEingaben.Eingabe;
import de.skillshield.core.ServerPositivGenerator.Text;
import de.skillshield.core.ServerPositivKorpus.Erwartung;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScannerStandServer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand fuer die Generatoren und die Grenzlast-Eingaben (Plan server-hosts-erkennung, Kapitel 7.3, T-2;
 * Anforderung AK-39, AK-41, AK-49). Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3).
 *
 * <ul>
 * <li>Negativ-Generator: 100 000 Saetze, kein Fund dieses Features ({@code standard()}); eine unabhaengige Referenz
 * der FQDN-Regel und der IPv6-Form findet darin nichts; die Zahl der Saetze je Art steht fest.</li>
 * <li>Positiv-Generator: drei Laeufe zu je 100 000 Texten (FQDN; Oracle und ODBC; IPv6), je mit der erwarteten
 * Fundliste; die Referenz stimmt mit der Erwartung ueberein, kein erwarteter Bereich liegt auf einem Fund von
 * {@code ALT}; dazu 100 000 Folgen, die D-9 verletzen (Erwartung 0, auch laut Referenz).</li>
 * <li>Grenzlast: 15 Eingaben zu je mindestens einer Million Zeichen, je mit der Formel fuer die Fundzahl
 * ({@link ServerGrenzlastEingaben}); die Formeln der FQDN- und IPv6-Eingaben werden gegen die Referenz geprueft,
 * die der uebrigen gegen unabhaengiges Zaehlen der Bausteine.</li>
 * <li>Gegenproben: kuenstliche Funktionen (nichts, alles, falsche Quelle, falsche Zahl) schlagen an; der Orakel-
 * Scanner mit den erwarteten Funden besteht.</li>
 * <li>Siegel ueber die ersten 1 000 Texte und ueber alle 100 000 Texte jedes Laufs (Kurz- und Vollsiegel).</li>
 * </ul>
 * Die Tests gegen den echten Scanner laufen fuer die Positivlaeufe und die Grenzlast nur fuer Kategorien in
 * {@link ServerPruefstand#AKTIVE_KATEGORIEN} (in T-2 keine); der Negativlauf gilt immer. Meldungen nennen nur
 * Zahlen und Indizes, nie einen Text.
 */
class ServerGeneratorTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    static final String SIEGEL_NEGATIV_KURZ = "4da7f363";
    static final String SIEGEL_NEGATIV_VOLL = "2e4d379b";
    static final String SIEGEL_FQDN_KURZ = "bbe919d6";
    static final String SIEGEL_FQDN_VOLL = "21287c25";
    static final String SIEGEL_VERBINDUNG_KURZ = "c8a125df";
    static final String SIEGEL_VERBINDUNG_VOLL = "992a7f04";
    static final String SIEGEL_IPV6_KURZ = "e481ce27";
    static final String SIEGEL_IPV6_VOLL = "734a9ea4";
    static final String SIEGEL_VERLETZEND_KURZ = "f43b9515";
    static final String SIEGEL_VERLETZEND_VOLL = "a049663a";

    /** Zahl der Woerter der Negativ-Wortliste (ohne die fuenf Suffixe) und der ASCII-Woerter (Istwerte). */
    static final int WOERTER_IST = 267;
    static final int ASCII_WOERTER_IST = 267;

    /** Saetze je Art des Negativ-Generators (Istwerte, Reihenfolge von {@code ServerNegativGenerator.Art}). */
    static final List<Integer> NEGATIV_JE_ART_IST = List.of(9991, 9796, 10078, 10003, 9915, 10129, 10077, 10048,
            10085, 9878);
    /** Funde von {@code ALT} (alle Typen) im Negativ-Generator (Istwert, Stand vor dem Feature). */
    static final int NEGATIV_ALT_FUNDE_IST = 0;
    /** Saetze, in denen die naiven Gegenproben im Negativ-Generator treffen (Istwerte). */
    static final int NEGATIV_NAIV_HOST_IST = 48221;
    static final int NEGATIV_NAIV_IPV6_IST = 17566;

    /** FQDN-Lauf: Texte mit einer / mit zwei Ketten (Istwerte). */
    static final List<Integer> FQDN_JE_ART_IST = List.of(100000, 22203);
    /** Oracle-und-ODBC-Lauf: Texte Oracle, ODBC (Istwerte); erwartete Funde je Quelle in Reihenfolge QUELLEN. */
    static final List<Integer> VERBINDUNG_JE_ART_IST = List.of(50163, 49837);
    static final List<Integer> VERBINDUNG_FUNDE_JE_QUELLE_IST = List.of(59237, 47641, 38316, 33860);
    /** IPv6-Lauf: Adressen in voller Form, verkuerzt (Istwerte). */
    static final List<Integer> IPV6_JE_ART_IST = List.of(40871, 82408);
    /** Verletzend-Lauf: Texte je Art (sieben, neun Gruppen, zwei ::, Fuenfergruppe, Grenze). */
    static final List<Integer> VERLETZEND_JE_ART_IST = List.of(20237, 19803, 19940, 20025, 19995);

    /** Funde von {@code ALT} (alle Typen) in den Positivlaeufen und im Verletzend-Lauf (Istwerte). */
    static final List<Integer> POSITIV_ALT_FUNDE_IST = List.of(0, 24366, 0, 0);

    private static final String[] QUELLEN = {"jdbc-host", "jdbc-dienst", "odbc-host", "odbc-dienst"};
    private static final FindingType HOST = new FindingType("HOST");

    // ------------------------------------------------------------------ Hilfen

    private static String fingerabdruck(Text t) {
        StringBuilder sb = new StringBuilder(t.text());
        for (Erwartung e : t.funde()) {
            sb.append((char) 2).append(e.typ().name()).append(',').append(e.start()).append(',').append(e.end())
                    .append(',').append(e.konfidenz()).append(',').append(e.quelle());
        }
        return sb.toString();
    }

    private static List<String> fingerabdruecke(List<Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (Text t : texte) {
            liste.add(fingerabdruck(t));
        }
        return liste;
    }

    private static boolean ueberlappt(Finding a, Erwartung e) {
        return a.start() < e.end() && e.start() < a.end();
    }

    private static List<Finding> erwartet(Text t) {
        List<Finding> liste = new ArrayList<>();
        for (Erwartung e : t.funde()) {
            liste.add(e.finding(t.text()));
        }
        return liste;
    }

    /** Pruefung gegen den Scanner von heute: Zahl der Funde von ALT, dabei kein Server-Fund und keine Ueberlappung. */
    private static int pruefeGegenAlt(List<Text> texte) {
        int funde = 0;
        for (int i = 0; i < texte.size(); i++) {
            Text t = texte.get(i);
            List<Finding> alt = TextScannerStandServer.ALT.scan(t.text());
            funde += alt.size();
            assertEquals(0, ServerPruefstand.serverFunde(alt).size(), "ALT hat einen Server-Fund, Index " + i);
            for (Finding a : alt) {
                for (Erwartung e : t.funde()) {
                    assertFalse(ueberlappt(a, e), "Erwartung ueberlappt einen Fund von ALT, Index " + i);
                }
            }
        }
        return funde;
    }

    /** Indizes der Texte, in denen die Scanfunktion nicht genau die erwarteten Funde dieses Features liefert. */
    private static List<Integer> verstoesse(Function<String, List<Finding>> scan, List<Text> texte) {
        List<Integer> indizes = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            Text t = texte.get(i);
            if (!ServerPruefstand.serverFunde(scan.apply(t.text())).equals(erwartet(t))) {
                indizes.add(i);
            }
        }
        return indizes;
    }

    private static Function<String, List<Finding>> orakel(List<Text> texte) {
        Map<String, List<Finding>> nachText = new HashMap<>();
        for (Text t : texte) {
            nachText.put(t.text(), erwartet(t));
        }
        return text -> nachText.getOrDefault(text, List.of());
    }

    private static List<Text> kopf(List<Text> texte, int n) {
        return texte.subList(0, n);
    }

    private static List<String> textwerte(List<Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (Text t : texte) {
            liste.add(t.text());
        }
        return liste;
    }

    private static int summe(int[] werte) {
        int s = 0;
        for (int w : werte) {
            s += w;
        }
        return s;
    }

    private static List<Integer> liste(int[] werte) {
        List<Integer> l = new ArrayList<>();
        for (int w : werte) {
            l.add(w);
        }
        return l;
    }

    // ------------------------------------------------------------------ Negativ-Generator

    @Test
    void negativ_wortliste_mindestens200Woerter_keinSuffix() {
        List<String> woerter = ServerNegativGenerator.woerter();
        assertTrue(woerter.size() >= 200, "weniger als 200 Woerter: " + woerter.size());
        assertEquals(WOERTER_IST, woerter.size(), "Istwert der Wortzahl");
        assertEquals(ASCII_WOERTER_IST, ServerNegativGenerator.asciiWoerter().size(), "Istwert ASCII-Woerter");
        for (String wort : woerter) {
            assertFalse(SynthetischeServer.SUFFIXE.contains(wort.toLowerCase(Locale.ROOT)), "Suffix als Wort");
        }
    }

    @Test
    void negativ_lauf_hunderttausendSaetze_deterministisch_kurzerLaufIstPraefix() {
        ServerNegativGenerator.Lauf lauf = ServerNegativGenerator.lauf();
        assertEquals(100_000, lauf.texte().size());
        assertEquals(ServerNegativGenerator.ANZAHL, lauf.texte().size());
        assertEquals(ServerNegativGenerator.ANZAHL, summe(lauf.jeArt()), "Summe der Arten");
        assertEquals(NEGATIV_JE_ART_IST, liste(lauf.jeArt()), "Saetze je Art (Istwerte)");
        for (int zahl : lauf.jeArt()) {
            assertTrue(zahl > 0, "eine Art fehlt");
        }
        ServerNegativGenerator.Lauf kurz = ServerNegativGenerator.lauf(ServerNegativGenerator.SEED, 3000);
        assertEquals(-1, ServerPruefstand.ersteAbweichung(lauf.texte().subList(0, 3000), kurz.texte()),
                "Praefix, Abweichung");
        assertTrue(ServerPruefstand.ersteAbweichung(lauf.texte().subList(0, 50),
                ServerNegativGenerator.lauf(ServerNegativGenerator.SEED + 1, 50).texte()) >= 0,
                "Seed ohne Wirkung");
    }

    private static final Pattern NEUN_ZIFFERN = Pattern.compile("[0-9]{9}");

    @Test
    void negativ_saetze_keinAtKeineLangeZiffernfolge_nichtLeer() {
        List<String> texte = ServerNegativGenerator.lauf().texte();
        for (int i = 0; i < texte.size(); i++) {
            String t = texte.get(i);
            assertFalse(t.isBlank(), "leerer Satz, Index " + i);
            assertFalse(t.contains("@"), "At-Zeichen, Index " + i);
            assertFalse(NEUN_ZIFFERN.matcher(t).find(), "Ziffernfolge ab neun Stellen, Index " + i);
        }
    }

    @Test
    void negativ_referenz_fqdnUndIpv6_findenNichts() {
        List<String> texte = ServerNegativGenerator.lauf().texte();
        for (int i = 0; i < texte.size(); i++) {
            assertEquals(0, ServerPruefstand.referenzFqdn(texte.get(i)).size(), "FQDN-Referenz trifft, Index " + i);
            assertEquals(0, ServerKorpusWaechterTest.ipv6Formen(texte.get(i)).size(),
                    "IPv6-Referenz trifft, Index " + i);
        }
    }

    @Test
    void negativ_standard_keinFundDiesesFeatures_hunderttausendSaetze() {
        assertEquals(List.of(), ServerPruefstand.treffer(ServerPruefstand.standard(),
                ServerNegativGenerator.lauf().texte()), "Treffer im Negativ-Generator (Indizes)");
    }

    @Test
    void negativ_alt_keinFundDiesesFeatures_istwert() {
        List<String> texte = ServerNegativGenerator.lauf().texte();
        int funde = 0;
        for (String t : texte) {
            List<Finding> alt = TextScannerStandServer.ALT.scan(t);
            funde += alt.size();
            assertEquals(0, ServerPruefstand.serverFunde(alt).size(), "ALT hat einen Server-Fund");
        }
        assertEquals(NEGATIV_ALT_FUNDE_IST, funde, "Funde von ALT im Negativ-Generator (alle Typen)");
    }

    @Test
    void negativ_gegenproben_naiveRegelnTreffen_alleIstFundTrifftJedenSatz() {
        List<String> texte = ServerNegativGenerator.lauf().texte();
        assertEquals(NEGATIV_NAIV_HOST_IST,
                ServerPruefstand.treffer(ServerPruefstand::naivHost, texte).size(),
                "Saetze mit Treffer der naiven Hostregel");
        assertEquals(NEGATIV_NAIV_IPV6_IST,
                ServerPruefstand.treffer(ServerPruefstand::naivIpv6, texte).size(),
                "Saetze mit Treffer der naiven IPv6-Regel");
        assertTrue(NEGATIV_NAIV_HOST_IST >= 20_000, "die naive Hostregel muss deutlich treffen");
        assertTrue(NEGATIV_NAIV_IPV6_IST >= 5_000, "die naive IPv6-Regel muss deutlich treffen");
        List<String> kurz = texte.subList(0, 2000);
        assertEquals(kurz.size(), ServerPruefstand.treffer(
                t -> List.of(new Finding(HOST, t, 0, t.length(), 0.9, "fqdn")), kurz).size());
        assertEquals(0, ServerPruefstand.treffer(t -> List.of(), kurz).size());
    }

    @Test
    void negativ_siegel_kurzUndVoll() {
        List<String> texte = ServerNegativGenerator.lauf().texte();
        assertEquals(SIEGEL_NEGATIV_KURZ,
                ServerPruefstand.siegelUeberTexte(texte, ServerNegativGenerator.SIEGEL_ANZAHL), "Kurzsiegel");
        assertEquals(SIEGEL_NEGATIV_VOLL, ServerPruefstand.siegelUeberTexte(texte, texte.size()), "Vollsiegel");
    }

    // ------------------------------------------------------------------ Positiv-Generator: FQDN

    @Test
    void positivFqdn_hunderttausend_deterministisch_ketteMitReferenzUndAlt() {
        ServerPositivGenerator.Lauf lauf = ServerPositivGenerator.fqdn();
        List<Text> texte = lauf.texte();
        assertEquals(100_000, texte.size());
        assertEquals(FQDN_JE_ART_IST, liste(lauf.jeArt()), "Texte mit einer / zwei Ketten (Istwerte)");
        assertEquals(-1, ServerPruefstand.ersteAbweichung(texte.subList(0, 3000),
                ServerPositivGenerator.fqdn(ServerPositivGenerator.SEED_FQDN, 3000).texte()), "Praefix, Abweichung");
        for (int i = 0; i < texte.size(); i++) {
            Text t = texte.get(i);
            List<String> ketten = new ArrayList<>();
            for (int[] b : ServerPruefstand.referenzFqdn(t.text())) {
                ketten.add(t.text().substring(b[0], b[1]));
            }
            List<String> erwartet = new ArrayList<>();
            for (Erwartung e : t.funde()) {
                assertEquals("fqdn", e.quelle(), "Quelle, Index " + i);
                assertEquals(0.90, e.konfidenz(), "Konfidenz, Index " + i);
                erwartet.add(t.text().substring(e.start(), e.end()));
            }
            ServerPruefstand.gleich(erwartet, ketten, "Referenz weicht ab, Index " + i);
            assertTrue(erwartet.size() == 1 || erwartet.size() == 2, "Zahl der Ketten, Index " + i);
            assertEquals(0, ServerKorpusWaechterTest.ipv6Formen(t.text()).size(), "IPv6 im FQDN-Text, Index " + i);
        }
    }

    // ------------------------------------------------------------------ Positiv-Generator: Oracle und ODBC

    private static final Set<String> AUSGESCHLOSSENE_HOSTS = Set.of("localhost", "(local)", ".");

    @Test
    void positivVerbindung_hunderttausend_deterministisch_werteZulaessig() {
        ServerPositivGenerator.Lauf lauf = ServerPositivGenerator.oracleOdbc();
        List<Text> texte = lauf.texte();
        assertEquals(100_000, texte.size());
        assertEquals(VERBINDUNG_JE_ART_IST, liste(lauf.jeArt()), "Texte Oracle, ODBC (Istwerte)");
        assertEquals(-1, ServerPruefstand.ersteAbweichung(texte.subList(0, 3000),
                ServerPositivGenerator.oracleOdbc(ServerPositivGenerator.SEED_VERBINDUNG, 3000).texte()),
                "Praefix, Abweichung");
        Map<String, Integer> jeQuelle = new LinkedHashMap<>();
        for (String q : QUELLEN) {
            jeQuelle.put(q, 0);
        }
        Set<String> standard = ServerPruefstand.STANDARD_DIENSTE;
        for (int i = 0; i < texte.size(); i++) {
            Text t = texte.get(i);
            assertTrue(!t.funde().isEmpty(), "Text ohne Erwartung, Index " + i);
            for (Erwartung e : t.funde()) {
                jeQuelle.merge(e.quelle(), 1, Integer::sum);
                String wert = t.text().substring(e.start(), e.end());
                boolean host = e.typ().name().equals("HOST");
                assertEquals(host ? "HOST" : "DBDIENST", e.typ().name());
                assertFalse(AUSGESCHLOSSENE_HOSTS.contains(wert.toLowerCase(Locale.ROOT)), "Ausgeschlossener Host");
                assertFalse(!host && standard.contains(wert.toLowerCase(Locale.ROOT)), "Standard-Dienstname");
                assertTrue(Character.isLetter(wert.charAt(0)) && wert.charAt(0) < 128,
                        "Wert beginnt nicht mit Buchstabe");
                for (int k = 0; k < wert.length(); k++) {
                    char c = wert.charAt(k);
                    boolean erlaubt = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                            || c == '-' || c == '_' || c == '.' || (!host && (c == '$' || c == '#'));
                    assertTrue(erlaubt, "Zeichen ausserhalb der Menge, Index " + i);
                }
                assertFalse(wert.endsWith("."), "Punkt am Ende");
            }
            if (t.art() == 1) {
                assertTrue(t.text().chars().filter(c -> c == '=').count() >= 2, "ODBC ohne zweites Paar, " + i);
            }
            assertEquals(0, ServerKorpusWaechterTest.ipv6Formen(t.text()).size(), "IPv6 im Verbindungstext, " + i);
            for (int[] b : ServerPruefstand.referenzFqdn(t.text())) {
                assertTrue(t.funde().stream().anyMatch(e -> b[0] < e.end() && e.start() < b[1]),
                        "FQDN-Referenz ohne Ueberlappung mit einem Fund, Index " + i);
            }
        }
        assertEquals(VERBINDUNG_FUNDE_JE_QUELLE_IST, List.copyOf(jeQuelle.values()),
                "erwartete Funde je Quelle (jdbc-host, jdbc-dienst, odbc-host, odbc-dienst)");
    }

    // ------------------------------------------------------------------ Positiv-Generator: IPv6 und verletzend

    @Test
    void positivIpv6_hunderttausend_deterministisch_referenzStimmtUndAdressenImDokumentationsnetz() {
        ServerPositivGenerator.Lauf lauf = ServerPositivGenerator.ipv6();
        List<Text> texte = lauf.texte();
        assertEquals(100_000, texte.size());
        assertEquals(IPV6_JE_ART_IST, liste(lauf.jeArt()), "Adressen voll, verkuerzt (Istwerte)");
        assertEquals(-1, ServerPruefstand.ersteAbweichung(texte.subList(0, 3000),
                ServerPositivGenerator.ipv6(ServerPositivGenerator.SEED_IPV6, 3000).texte()), "Praefix, Abweichung");
        for (int i = 0; i < texte.size(); i++) {
            Text t = texte.get(i);
            List<String> erwartet = new ArrayList<>();
            for (Erwartung e : t.funde()) {
                String wert = t.text().substring(e.start(), e.end());
                assertEquals("ipv6", e.quelle(), "Quelle, Index " + i);
                assertEquals("IP", e.typ().name(), "Typ, Index " + i);
                assertEquals(wert.contains("::") ? 0.85 : 0.90, e.konfidenz(), "Konfidenz, Index " + i);
                assertTrue(ServerKorpusWaechterTest.imDokumentationsnetz(wert), "Adresse ausserhalb, Index " + i);
                erwartet.add(wert);
            }
            ServerPruefstand.gleich(erwartet, ServerKorpusWaechterTest.ipv6Formen(t.text()),
                    "Referenz weicht ab, Index " + i);
            assertTrue(erwartet.size() == 1 || erwartet.size() == 2, "Zahl der Adressen, Index " + i);
            assertEquals(0, ServerPruefstand.referenzFqdn(t.text()).size(), "FQDN im IPv6-Text, Index " + i);
        }
    }

    @Test
    void verletzend_hunderttausend_deterministisch_keineFormLautReferenz() {
        ServerPositivGenerator.Lauf lauf = ServerPositivGenerator.verletzend();
        List<Text> texte = lauf.texte();
        assertEquals(100_000, texte.size());
        assertEquals(100_000, summe(lauf.jeArt()));
        assertEquals(VERLETZEND_JE_ART_IST, liste(lauf.jeArt()), "Texte je Art (Istwerte)");
        assertEquals(-1, ServerPruefstand.ersteAbweichung(texte.subList(0, 3000),
                ServerPositivGenerator.verletzend(ServerPositivGenerator.SEED_VERLETZEND, 3000).texte()),
                "Praefix, Abweichung");
        for (int i = 0; i < texte.size(); i++) {
            Text t = texte.get(i);
            assertTrue(t.funde().isEmpty(), "Erwartung nicht leer, Index " + i);
            assertTrue(t.text().contains(t.kern()), "Folge fehlt im Text, Index " + i);
            if (t.art() == ServerPositivGenerator.GRENZE) {
                assertTrue(ServerKorpusWaechterTest.istIpv6(t.kern()), "Grenzfall ohne gueltige Adresse, " + i);
            } else {
                assertFalse(ServerKorpusWaechterTest.istIpv6(t.kern()), "Folge ist eine Adresse, Index " + i);
            }
            assertTrue(ServerKorpusWaechterTest.ipv6Formen(t.text()).isEmpty(), "Referenz trifft, Index " + i);
            assertTrue(ServerKorpusWaechterTest.imDokumentationsnetz(t.kern()), "Folge ausserhalb, Index " + i);
        }
    }

    // ------------------------------------------------------------------ Siegel der Positivlaeufe

    @Test
    void positiv_siegel_kurzUndVoll() {
        List<String> ist = new ArrayList<>();
        for (List<Text> texte : List.of(ServerPositivGenerator.fqdn().texte(),
                ServerPositivGenerator.oracleOdbc().texte(), ServerPositivGenerator.ipv6().texte(),
                ServerPositivGenerator.verletzend().texte())) {
            List<String> abdruecke = fingerabdruecke(texte);
            ist.add(ServerPruefstand.siegelUeberTexte(abdruecke, ServerPositivGenerator.SIEGEL_ANZAHL));
            ist.add(ServerPruefstand.siegelUeberTexte(abdruecke, abdruecke.size()));
        }
        assertEquals(List.of(SIEGEL_FQDN_KURZ, SIEGEL_FQDN_VOLL, SIEGEL_VERBINDUNG_KURZ, SIEGEL_VERBINDUNG_VOLL,
                SIEGEL_IPV6_KURZ, SIEGEL_IPV6_VOLL, SIEGEL_VERLETZEND_KURZ, SIEGEL_VERLETZEND_VOLL), ist,
                "Siegel (FQDN, Verbindung, IPv6, verletzend je kurz und voll)");
    }

    // ------------------------------------------------------------------ ALT: der Stand vor dem Feature

    @Test
    void positiv_alt_keinFundDiesesFeatures_keineUeberlappungMitErwartung_istwerte() {
        List<Integer> funde = List.of(pruefeGegenAlt(ServerPositivGenerator.fqdn().texte()),
                pruefeGegenAlt(ServerPositivGenerator.oracleOdbc().texte()),
                pruefeGegenAlt(ServerPositivGenerator.ipv6().texte()),
                pruefeGegenAlt(ServerPositivGenerator.verletzend().texte()));
        assertEquals(POSITIV_ALT_FUNDE_IST, funde, "Funde von ALT (FQDN, Verbindung, IPv6, verletzend)");
    }

    // ------------------------------------------------------------------ Echter Scanner (je Kategorie freigeschaltet)

    @Test
    void standard_aktiveKategorien_liefernGenauDieErwartetenFunde_alleLaeufe() {
        Function<String, List<Finding>> scan = ServerPruefstand.standard();
        if (ServerPruefstand.AKTIVE_KATEGORIEN.contains("FQDN")) {
            assertEquals(List.of(), verstoesse(scan, ServerPositivGenerator.fqdn().texte()), "FQDN-Lauf");
        }
        // der gemischte Lauf wird nach Text.art() geteilt: 0 = Oracle (Kategorie ORACLE), 1 = ODBC (Kategorie ODBC)
        List<Text> verbindung = ServerPositivGenerator.oracleOdbc().texte();
        if (ServerPruefstand.AKTIVE_KATEGORIEN.contains("ORACLE")) {
            assertEquals(List.of(), verstoesse(scan, verbindung.stream().filter(t -> t.art() == 0).toList()),
                    "Verbindungs-Lauf, Oracle-Texte");
        }
        if (ServerPruefstand.AKTIVE_KATEGORIEN.contains("ODBC")) {
            assertEquals(List.of(), verstoesse(scan, verbindung.stream().filter(t -> t.art() == 1).toList()),
                    "Verbindungs-Lauf, ODBC-Texte");
        }
        if (ServerPruefstand.AKTIVE_KATEGORIEN.contains("IPV6")) {
            assertEquals(List.of(), verstoesse(scan, ServerPositivGenerator.ipv6().texte()), "IPv6-Lauf");
            List<String> verletzend = textwerte(ServerPositivGenerator.verletzend().texte());
            assertEquals(List.of(), ServerPruefstand.treffer(scan, verletzend), "verletzende Folgen");
        }
    }

    // ------------------------------------------------------------------ Gegenproben der Positivlaeufe

    @Test
    void gegenprobe_orakelBesteht_nichtsAllesFalscheQuelleSchlagenAn() {
        List<List<Text>> laeufe = List.of(kopf(ServerPositivGenerator.fqdn().texte(), 5000),
                kopf(ServerPositivGenerator.oracleOdbc().texte(), 5000),
                kopf(ServerPositivGenerator.ipv6().texte(), 5000));
        for (List<Text> texte : laeufe) {
            assertEquals(List.of(), verstoesse(orakel(texte), texte), "Orakel");
            assertEquals(texte.size(), verstoesse(t -> List.of(), texte).size(), "kein Fund");
            assertEquals(texte.size(), verstoesse(
                    t -> List.of(new Finding(new FindingType("DBDIENST"), t, 0, t.length(), 0.9, "odbc-dienst")),
                    texte).size(), "alles ist Fund");
            Function<String, List<Finding>> orakel = orakel(texte);
            assertEquals(texte.size(), verstoesse(t -> orakel.apply(t).stream()
                    .map(f -> new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence(),
                            "profil-wort"))
                    .toList(), texte).size(), "falsche Quelle");
            assertEquals(texte.size(), verstoesse(t -> orakel.apply(t).stream()
                    .map(f -> new Finding(new FindingType("PFAD"), f.originalValue(), f.start(), f.end(),
                            f.confidence(), f.source())).toList(), texte).size(), "falscher Typ");
            assertEquals(texte.size(), verstoesse(t -> orakel.apply(t).stream()
                    .map(f -> new Finding(f.type(), f.originalValue(), f.start(), f.end(), f.confidence() - 0.05,
                            f.source())).toList(), texte).size(), "falsche Konfidenz");
            assertEquals(texte.size(), verstoesse(t -> orakel.apply(t).stream()
                    .map(f -> new Finding(f.type(), "x".repeat(f.end() - f.start()), f.start() + 1, f.end() + 1,
                            f.confidence(), f.source())).toList(), texte).size(), "falscher Bereich");
        }
    }

    @Test
    void gegenprobe_abweichungsmeldungen_enthaltenKeinenText() {
        String a = "geheim-" + SynthetischeServer.FQDN;
        String b = "anders-" + SynthetischeServer.FQDN;
        AssertionError fehler = assertThrows(AssertionError.class, () -> ServerPruefstand.gleich(a, b, "Index 7"));
        assertFalse(String.valueOf(fehler.getMessage()).contains("geheim"), "Meldung enthaelt den Wert");
        assertFalse(String.valueOf(fehler.getMessage()).contains(SynthetischeServer.KURZNAME), "Meldung: Wert");
        assertEquals(1, ServerPruefstand.ersteAbweichung(List.of(a, a), List.of(a, b)));
        assertEquals(-1, ServerPruefstand.ersteAbweichung(List.of(a), List.of(a)));
        Text text = new Text(a, List.of(), a, 0);
        assertFalse(text.toString().contains("geheim"), "toString von Text enthaelt den Wert");
        assertFalse(new ServerPositivGenerator.Lauf(List.of(text), new int[0]).toString().contains("geheim"));
        assertFalse(new ServerNegativGenerator.Lauf(List.of(a), new int[0]).toString().contains("geheim"));
    }

    @Test
    void gegenprobe_verletzend_alleIstFundSchlaegtAn_nichtsBesteht() {
        List<String> texte = textwerte(ServerPositivGenerator.verletzend().texte()).subList(0, 5000);
        assertEquals(0, ServerPruefstand.treffer(t -> List.of(), texte).size());
        assertEquals(texte.size(), ServerPruefstand.treffer(
                t -> List.of(new Finding(FindingType.IP, t, 0, t.length(), 0.9, "ipv6")), texte).size());
        assertTrue(ServerPruefstand.treffer(ServerPruefstand::naivIpv6, texte).size() > texte.size() / 2,
                "die naive IPv6-Regel muss die verletzenden Folgen mehrheitlich treffen");
    }

    // ------------------------------------------------------------------ Grenzlast

    private static int vorkommen(String text, String baustein) {
        int n = 0;
        for (int i = text.indexOf(baustein); i >= 0; i = text.indexOf(baustein, i + baustein.length())) {
            n++;
        }
        return n;
    }

    /** {@code true}, wenn die Scanfunktion genau die erwartete Zahl von Funden dieses Features liefert. */
    static boolean grenzlastStimmt(Function<String, List<Finding>> scan, Eingabe eingabe) {
        return ServerPruefstand.serverFunde(scan.apply(eingabe.text())).size() == eingabe.erwartet();
    }

    @Test
    void grenzlast_fuenfzehnEingaben_mindestensEineMillionZeichen_gleichDenEingabenAusT1() {
        List<Eingabe> alle = ServerGrenzlastEingaben.alle();
        assertEquals(15, alle.size());
        Map<String, String> aus1 = ServerVorabMessungTest.grenzlastEingaben();
        assertEquals(List.copyOf(aus1.keySet()), alle.stream().map(Eingabe::name).toList());
        for (Eingabe e : alle) {
            assertTrue(e.text().length() >= ServerGrenzlastEingaben.MIN_ZEICHEN, e.name() + ": zu kurz");
            ServerPruefstand.gleich(aus1.get(e.name()), e.text(), e.name() + ": weicht von T-1 ab");
            assertTrue(ServerPruefstand.KATEGORIEN.contains(e.kategorie()), e.name());
        }
    }

    @Test
    void grenzlast_formeln_erwartungenDerEingaben() {
        Map<String, Integer> erwartet = new LinkedHashMap<>();
        for (Eingabe e : ServerGrenzlastEingaben.alle()) {
            erwartet.put(e.name().substring(0, 3), e.erwartet());
        }
        assertEquals(83_334, erwartet.get("G03"));
        assertEquals(83_334, erwartet.get("G09"));
        assertEquals(111_112, erwartet.get("G11"));
        assertEquals(2 * 45_455 - 1, erwartet.get("G14"));
        long ohneFunde = erwartet.values().stream().filter(n -> n == 0).count();
        assertEquals(11, ohneFunde, "Eingaben mit Formel 0");
    }

    @Test
    void grenzlast_formeln_stimmenMitReferenzUndUnabhaengigemZaehlen() {
        for (Eingabe e : ServerGrenzlastEingaben.alle()) {
            switch (e.kategorie()) {
                case "FQDN":
                    assertEquals(e.erwartet(), ServerPruefstand.referenzFqdn(e.text()).size(), e.name());
                    break;
                case "IPV6":
                    assertEquals(e.erwartet(), ServerKorpusWaechterTest.ipv6Formen(e.text()).size(), e.name());
                    break;
                default:
                    break;
            }
        }
        Map<String, Eingabe> nach = new LinkedHashMap<>();
        for (Eingabe e : ServerGrenzlastEingaben.alle()) {
            nach.put(e.name().substring(0, 3), e);
        }
        assertEquals(nach.get("G03").erwartet(), vorkommen(nach.get("G03").text(), "ab.cd.local "));
        assertEquals(nach.get("G09").erwartet(), vorkommen(nach.get("G09").text(), "2001:db8::1 "));
        assertEquals(nach.get("G11").erwartet(), vorkommen(nach.get("G11").text(), "Server=a;"));
        String anker = "jdbc:oracle:thin:" + SynthetischeServer.AT + "a:1/";
        assertEquals(nach.get("G14").erwartet(), 2 * vorkommen(nach.get("G14").text(), anker) - 1);
        assertEquals(0, vorkommen(nach.get("G12").text(), ";"), "G12 hat keinen Abschnittstrenner");
        assertEquals(0, vorkommen(nach.get("G13").text(), ":1"), "G13 hat keinen Port");
        assertEquals(0, vorkommen(nach.get("G15").text(), ":"), "G15 hat keinen Port");
    }

    @Test
    void grenzlast_alt_keinFundDiesesFeatures_inAllenFuenfzehnEingaben() {
        for (Eingabe e : ServerGrenzlastEingaben.alle()) {
            assertEquals(0, ServerPruefstand.serverFunde(TextScannerStandServer.ALT.scan(e.text())).size(), e.name());
        }
    }

    @Test
    void grenzlast_standard_aktiveKategorien_liefernDieErwarteteFundzahl() {
        for (Eingabe e : ServerGrenzlastEingaben.alle()) {
            if (ServerPruefstand.AKTIVE_KATEGORIEN.contains(e.kategorie())) {
                assertTrue(grenzlastStimmt(ServerPruefstand.standard(), e), e.name() + ": Zahl der Funde");
            }
        }
    }

    @Test
    void gegenprobe_grenzlast_nichtsAllesUndFalscheZahlSchlagenAn() {
        List<Eingabe> alle = ServerGrenzlastEingaben.alle();
        int nichtsStimmt = 0;
        for (Eingabe e : alle) {
            if (grenzlastStimmt(t -> List.of(), e)) {
                nichtsStimmt++;
            } else {
                assertTrue(e.erwartet() > 0, e.name());
            }
            assertEquals(e.erwartet() == 1, grenzlastStimmt(t -> funde(1), e), e.name() + ": ein Fund");
            assertTrue(grenzlastStimmt(t -> funde(e.erwartet()), e), e.name() + ": Orakel");
            assertFalse(grenzlastStimmt(t -> funde(e.erwartet() + 1), e), e.name() + ": ein Fund zu viel");
            if (e.erwartet() > 0) {
                assertFalse(grenzlastStimmt(t -> funde(e.erwartet() - 1), e), e.name() + ": ein Fund zu wenig");
            }
        }
        assertEquals(11, nichtsStimmt, "ohne Fund stimmen genau die Eingaben mit Formel 0");
    }

    private static List<Finding> funde(int anzahl) {
        List<Finding> liste = new ArrayList<>(anzahl);
        for (int i = 0; i < anzahl; i++) {
            liste.add(new Finding(HOST, "a", i, i + 1, 0.9, "fqdn"));
        }
        return liste;
    }
}
