package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.OraclePositivKorpus.Fall;
import de.skillshield.core.OraclePruefstand.Auswertung;
import de.skillshield.core.OraclePruefstand.Ergebnis;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.OracleStand;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand fuer Fehlalarme und Treffer des Features oracle-passwortluecke (Plan D-12, T-1; Anforderung AK-13,
 * AK-14, AK-15). Er prueft den Negativkorpus (Ressource {@code oracle/negativkorpus.txt}, Gruppen (a) bis (h)), den
 * Positivkorpus ({@link OraclePositivKorpus}) und den Generator ({@link OracleGenerator}) mit {@link OracleStand#ALT}
 * (Scanner vor dem Feature) und {@code TextScanner.standard()} (Stand T-1: gleich) und siegelt Korpus und
 * Generatorausgabe (SHA-256).
 *
 * <p><b>Die einzige Stelle, die T-2 aendert,</b> sind {@link #ERWARTET_VERPASST_POSITIV} und
 * {@link #ERWARTET_VERPASST_GENERATOR} (T-1: gemessene Zahl, genau die Faelle mit mindestens drei Optionen oder
 * Anfuehrung, ohne Punkt im Ziel und ohne {@code $} im Benutzer; T-2: 0, gilt fuer {@code standard()}). Der alte
 * Stand bleibt in {@link #ALT_VERPASST_POSITIV} und {@link #ALT_VERPASST_GENERATOR} fuer die Pruefung von
 * {@code ALT} (eingefroren). Die Berichte nach {@code target} nennen nur Fall-ID, Typ, Bereich und Quelle.
 * <b>Ein Treffer im Korpus aendert die Regel, nie den Korpus.</b> Faelle mit Punkt im Ziel sind schon heute
 * geschuetzt: Der Bestandsfund E-Mail deckt die Zeichenfolge (Plan V-2, G-6). Dasselbe gilt fuer Benutzer mit
 * {@code $} ({@code app$x}): Der Bestandsfund Pfad
 * ({@code pfad-umgebung}, Umgebungsvariable) deckt sie (Messung T-1). Beide zaehlen als {@code BESTAND}, nicht als
 * verpasst. Abweichung von der Vermutung des Plans (Abnahme T-1: "gleich der Zahl der Faelle mit 3-8 Optionen oder
 * Anfuehrung"): Diese Zahl ist um die Faelle mit Punkt oder {@code $} kleiner.
 *
 * <p>Gegenproben: Ein Scanner ohne Funde, ein Scanner mit einem Fund ueber jeder Zeile und ein Scanner mit falscher
 * Quelle lassen jeden Pruefstandtest anschlagen.
 */
class OraclePruefstandTest {

    /** Verpasste Passwoerter (Hosts) im Positivkorpus mit {@code standard()}. Stand T-1: 79; seit T-2: 0. */
    static final int ERWARTET_VERPASST_POSITIV = 0;

    /** Verpasste Passwoerter in den Positivzeilen des Generators (k = 0 bis 8). Stand T-1: 26 579; seit T-2: 0. */
    static final int ERWARTET_VERPASST_GENERATOR = 0;

    /** Der gemessene Stand von {@link OracleStand#ALT} im Positivkorpus (eingefroren, T-1). */
    static final int ALT_VERPASST_POSITIV = 79;

    /** Der gemessene Stand von {@link OracleStand#ALT} im Generator (eingefroren, T-1). */
    static final int ALT_VERPASST_GENERATOR = 26_579;

    /** Siegel des Negativkorpus (nach dem Ersetzen der Platzhalter). */
    static final String SIEGEL_NEGATIVKORPUS = "26d562b6";

    /** Siegel der Generatorausgabe (alle Texte, getrennt durch das Zeichen 1). */
    static final String SIEGEL_GENERATOR = "bef82dd0";

    private static final Function<String, List<Finding>> ALT = OracleStand.ALT::scan;
    private static final Function<String, List<Finding>> STANDARD = TextScanner.standard()::scan;

    // ------------------------------------------------------------------ Negativkorpus

    @Test
    void negativkorpus_achtGruppenJeMindestensZwanzig_insgesamtMindestensHundertSechzig() {
        Map<String, List<String>> gruppen = OraclePruefstand.negativ();
        assertEquals(List.of("a", "b", "c", "d", "e", "f", "g", "h"), List.copyOf(gruppen.keySet()));
        int summe = 0;
        for (Map.Entry<String, List<String>> e : gruppen.entrySet()) {
            assertTrue(e.getValue().size() >= 20, "Gruppe " + e.getKey() + ": " + e.getValue().size());
            summe += e.getValue().size();
        }
        assertTrue(summe >= 160, "Zeilen: " + summe);
    }

    @Test
    void negativkorpus_jeGruppeMindestensDieHaelfteMitDreiBisAchtOptionenOderAnfuehrung() {
        for (Map.Entry<String, List<String>> e : OraclePruefstand.negativ().entrySet()) {
            long mit = e.getValue().stream().filter(OraclePruefstand::aehnlichBetroffen).count();
            assertTrue(mit * 2 >= e.getValue().size(), "Gruppe " + e.getKey() + ": " + mit + " von "
                    + e.getValue().size());
        }
    }

    @Test
    void negativkorpus_ohnePlatzhalterReste_keineDoppelten_keineLeerenZeilen() {
        List<String> saetze = OraclePruefstand.negativSaetze();
        Set<String> menge = new HashSet<>(saetze);
        assertEquals(saetze.size(), menge.size(), "doppelte Zeilen");
        for (String s : saetze) {
            assertFalse(s.contains("{AT}") || s.contains("{P}"), "Platzhalter nicht ersetzt");
            assertFalse(s.isBlank(), "leere Zeile");
            assertFalse(s.contains("\r"), "Zeilenende CR");
        }
    }

    @Test
    void negativkorpus_keinFehlalarm_mitAltUndMitStandard() {
        List<String> saetze = OraclePruefstand.negativSaetze();
        assertEquals(List.of(), OraclePruefstand.fehlalarme("negativkorpus", saetze, ALT), "Fehlalarme mit ALT");
        assertEquals(List.of(), OraclePruefstand.fehlalarme("negativkorpus", saetze, STANDARD),
                "Fehlalarme mit standard()");
    }

    @Test
    void negativkorpus_siegel() {
        assertEquals(SIEGEL_NEGATIVKORPUS, OraclePruefstand.siegelUeberTexte(OraclePruefstand.negativSaetze()));
    }

    // ------------------------------------------------------------------ Positivkorpus

    @Test
    void positivkorpus_mindestensSiebzigFaelle_alleKategorien_idsEindeutig() {
        List<Fall> faelle = OraclePositivKorpus.faelle();
        assertTrue(faelle.size() >= 70, "Faelle: " + faelle.size());
        Set<String> ids = new HashSet<>();
        Set<String> kategorien = new HashSet<>();
        for (Fall f : faelle) {
            assertTrue(ids.add(f.id()), "doppelte ID " + f.id());
            kategorien.add(f.kategorie());
            assertTrue(OraclePositivKorpus.KATEGORIEN.contains(f.kategorie()), f.id());
        }
        assertEquals(Set.copyOf(OraclePositivKorpus.KATEGORIEN), kategorien);
    }

    @Test
    void positivkorpus_deckt_nullBisAchtOptionen_beideAnfuehrungen_sechsAnker_punktUndOhnePunkt() {
        List<Fall> faelle = OraclePositivKorpus.faelle();
        Set<Integer> optionen = new HashSet<>();
        Set<Integer> anfuehrung = new HashSet<>();
        Set<String> anker = new HashSet<>();
        for (Fall f : faelle) {
            optionen.add(f.optionen());
            anfuehrung.add(f.anfuehrung());
            for (String a : OracleStand.ANKER) {
                if (f.text().toLowerCase(java.util.Locale.ROOT).contains(a + " ")) {
                    anker.add(a);
                }
            }
        }
        assertEquals(Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8), optionen);
        assertEquals(Set.of(0, 1, 2), anfuehrung);
        assertTrue(anker.containsAll(OracleStand.ANKER), "Anker: " + anker);
        assertTrue(faelle.stream().anyMatch(Fall::punkt) && faelle.stream().anyMatch(f -> !f.punkt()));
        for (String user : List.of("u_ser/", "app$x/", "ora#1/")) {
            assertTrue(faelle.stream().anyMatch(f -> f.text().contains(user)), "Benutzer " + user);
        }
        assertTrue(faelle.stream().anyMatch(f -> f.kategorie().equals(OraclePositivKorpus.NUR_ZIEL)));
    }

    @Test
    void positivkorpus_betroffenPasstZumPruefwort_undDerSchutzstehtGenauEinmalImText() {
        for (Fall f : OraclePositivKorpus.faelle()) {
            assertEquals(f.betroffen(), OracleStand.betroffen(f.text()), f.id() + ": betroffen");
            int von = f.text().indexOf(f.schutz());
            assertTrue(von >= 0 && von == f.text().lastIndexOf(f.schutz()), f.id() + ": Schutz genau einmal");
            assertEquals(f.punkt(), f.text().contains("kvbsp"), f.id() + ": Punkt im Ziel");
        }
    }

    /**
     * Die Zahl der Positivfaelle mit mindestens drei Optionen oder Anfuehrung, ohne Punkt im Ziel und ohne
     * {@code $} im Benutzer (die beiden anderen sind schon heute durch einen Bestandsfund gedeckt).
     */
    private static long betroffenOhnePunkt(List<Fall> faelle) {
        return faelle.stream().filter(f -> f.betroffen() && !f.punkt() && !f.dollar()).count();
    }

    private static void pruefePositiv(Auswertung a, List<Fall> faelle, int erwartetVerpasst) {
        assertEquals(erwartetVerpasst, a.verpasst(), "verpasst, Faelle: " + a.verpasstIds());
        assertEquals(0, a.falscheQuelle(), "falsche Quelle");
        assertEquals(faelle.size(), a.summe(), "Summe");
        assertEquals(faelle.stream().filter(f -> f.punkt() || f.dollar()).count(), a.bestand(),
                "Faelle mit Punkt im Ziel (E-Mail) oder $ im Benutzer (Pfad) sind durch einen Bestandsfund gedeckt");
    }

    @Test
    void positivkorpus_alt_verpasstGenauDieErwartetenFaelle_mitPunktIstBestand() {
        List<Fall> faelle = OraclePositivKorpus.faelle();
        Auswertung a = OraclePruefstand.bewertePositiv(faelle, ALT);
        pruefePositiv(a, faelle, ALT_VERPASST_POSITIV);
        assertEquals(betroffenOhnePunkt(faelle), ALT_VERPASST_POSITIV, "genau die betroffenen Faelle ohne Punkt");
    }

    @Test
    void positivkorpus_standard_verpasstNichts_jederFallGeschuetzt() {
        List<Fall> faelle = OraclePositivKorpus.faelle();
        Auswertung a = OraclePruefstand.bewertePositiv(faelle, STANDARD);
        pruefePositiv(a, faelle, ERWARTET_VERPASST_POSITIV);
        assertEquals(0, ERWARTET_VERPASST_POSITIV);
        assertEquals(faelle.size() - a.bestand(), a.richtig(), "alle anderen Faelle sind richtig gefunden");
    }

    @Test
    void positivkorpus_jederFallMitHoechstensZweiOptionenOhneAnfuehrung_istHeuteGeschuetzt() {
        for (Fall f : OraclePositivKorpus.faelle()) {
            if (!f.betroffen()) {
                int von = f.text().indexOf(f.schutz());
                Ergebnis e = OraclePruefstand.bewerte(von, von + f.schutz().length(), f.istPasswort(),
                        OracleStand.ALT.scan(f.text()));
                assertNotEquals(Ergebnis.VERPASST, e, f.id());
                assertNotEquals(Ergebnis.FALSCHE_QUELLE, e, f.id());
            }
        }
    }

    // ------------------------------------------------------------------ Generator

    private static List<OracleGenerator.Text> lauf() {
        return OracleGenerator.lauf();
    }

    @Test
    void generator_hunderttausendZeilen_festeStartzahl_gleichBeiZweiLaeufen() {
        List<OracleGenerator.Text> a = lauf();
        assertEquals(100_000, a.size());
        assertEquals(20261210L, OracleGenerator.SEED);
        assertEquals(OraclePruefstand.texte(a), OraclePruefstand.texte(OracleGenerator.lauf(OracleGenerator.SEED,
                OracleGenerator.ANZAHL)));
        assertNotEquals(OraclePruefstand.texte(a).subList(0, 100),
                OraclePruefstand.texte(OracleGenerator.lauf(OracleGenerator.SEED + 1, 100)));
    }

    @Test
    void generator_siegel() {
        assertEquals(SIEGEL_GENERATOR, OraclePruefstand.siegelUeberTexte(OraclePruefstand.texte(lauf())));
    }

    @Test
    void generator_deckt_nullBisNeunOptionen_dreiAnfuehrungen_dreiSchreibweisen_punktUndOhnePunkt_alleGruppen() {
        Set<Integer> k = new HashSet<>();
        Set<Integer> q = new HashSet<>();
        Set<String> gruppen = new HashSet<>();
        Set<String> schreibweisen = new HashSet<>();
        int punkt = 0;
        for (OracleGenerator.Text t : lauf()) {
            if (t.gruppe().equals(OracleGenerator.POSITIV) || t.gruppe().equals(OracleGenerator.NEUN)) {
                k.add(t.optionen());
                q.add(t.anfuehrung());
                if (t.punkt()) {
                    punkt++;
                }
                String z = t.text();
                for (String a : List.of("sqlplus", "SQLPLUS", "Sqlplus", "conn", "CONN", "Conn")) {
                    if (z.contains(a + " ")) {
                        schreibweisen.add(a);
                    }
                }
            }
            gruppen.add(t.gruppe());
        }
        assertEquals(Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), k);
        assertEquals(Set.of(0, 1, 2), q);
        assertEquals(Set.of("sqlplus", "SQLPLUS", "Sqlplus", "conn", "CONN", "Conn"), schreibweisen);
        assertTrue(punkt > 1000, "Zeilen mit Punkt im Ziel: " + punkt);
        assertEquals(Set.of("positiv", "neun", "a", "b", "c", "d", "e", "f", "g", "h"), gruppen);
    }

    @Test
    void generator_positivzeilen_betroffenPasstZumPruefwort() {
        int geprueft = 0;
        for (OracleGenerator.Text t : lauf()) {
            if (t.gruppe().equals(OracleGenerator.POSITIV)) {
                assertEquals(t.betroffen(), OracleStand.betroffen(t.text()),
                        "Zeile " + t.gruppe() + " k=" + t.optionen());
                geprueft++;
            }
        }
        assertTrue(geprueft > 50_000, "geprueft: " + geprueft);
    }

    @Test
    void generator_negativzeilen_keinFehlalarm_mitAltUndStandard_auchOhneOptionen() {
        List<OracleGenerator.Text> zeilen = lauf();
        assertEquals(List.of(), OraclePruefstand.fehlalarmeGenerator(zeilen, ALT), "ALT");
        assertEquals(List.of(), OraclePruefstand.fehlalarmeGenerator(zeilen, STANDARD), "standard()");
        List<String> zwillinge = new ArrayList<>();
        for (OracleGenerator.Text t : zeilen) {
            if (t.zwilling() != null) {
                zwillinge.add(t.zwilling());
            }
        }
        assertTrue(zwillinge.size() > 20_000, "Zwillinge: " + zwillinge.size());
        assertEquals(List.of(), OraclePruefstand.fehlalarme("zwilling", zwillinge, ALT),
                "ein Zwilling (ohne Optionen) ist selbst kein Oracle-Aufruf");
    }

    @Test
    void generator_alt_verpasstGenauDieErwartetenZeilen() {
        List<OracleGenerator.Text> zeilen = lauf();
        Auswertung a = OraclePruefstand.bewerteGenerator(zeilen, ALT);
        assertEquals(ALT_VERPASST_GENERATOR, a.verpasst(), "verpasst, Beispiele: " + a.verpasstIds());
        assertEquals(0, a.falscheQuelle(), "falsche Quelle");
        long positive = zeilen.stream().filter(OracleGenerator.Text::positiv).count();
        assertEquals(positive, a.summe());
        assertEquals(zeilen.stream().filter(t -> t.positiv() && (t.punkt() || t.dollar())).count(), a.bestand(),
                "Zeilen mit Punkt im Ziel (E-Mail) oder $ im Benutzer (Pfad) sind durch einen Bestandsfund gedeckt");
        long betroffenOhnePunkt = zeilen.stream()
                .filter(t -> t.positiv() && t.betroffen() && !t.punkt() && !t.dollar()).count();
        assertEquals(betroffenOhnePunkt, ALT_VERPASST_GENERATOR, "genau die betroffenen Zeilen ohne Punkt");
    }

    @Test
    void generator_standard_verpasstNichts_keinePositivzeileOffen() {
        List<OracleGenerator.Text> zeilen = lauf();
        Auswertung a = OraclePruefstand.bewerteGenerator(zeilen, STANDARD);
        assertEquals(ERWARTET_VERPASST_GENERATOR, a.verpasst(), "verpasst, Beispiele: " + a.verpasstIds());
        assertEquals(0, a.falscheQuelle(), "falsche Quelle");
        assertEquals(zeilen.stream().filter(OracleGenerator.Text::positiv).count(), a.summe());
        assertEquals(zeilen.stream().filter(t -> t.positiv() && (t.punkt() || t.dollar())).count(), a.bestand());
    }

    // ------------------------------------------------------------------ Gegenproben

    private static final Function<String, List<Finding>> OHNE_FUNDE = text -> List.of();

    private static Function<String, List<Finding>> fundUeberJederZeile(String typ, String quelle) {
        return text -> text.isEmpty() ? List.of()
                : List.of(new Finding(new FindingType(typ), text, 0, text.length(), 0.95, quelle));
    }

    @Test
    void gegenprobe_scannerOhneFunde_alleHaltenAn() {
        List<Fall> faelle = OraclePositivKorpus.faelle();
        Auswertung a = OraclePruefstand.bewertePositiv(faelle, OHNE_FUNDE);
        assertEquals(faelle.size(), a.verpasst(), "jeder Fall ist verpasst");
        assertThrows(AssertionError.class, () -> pruefePositiv(a, faelle, ERWARTET_VERPASST_POSITIV));
        List<OracleGenerator.Text> zeilen = lauf();
        Auswertung g = OraclePruefstand.bewerteGenerator(zeilen, OHNE_FUNDE);
        assertEquals(zeilen.stream().filter(OracleGenerator.Text::positiv).count(), g.verpasst());
        assertNotEquals(ERWARTET_VERPASST_GENERATOR, g.verpasst());
        assertEquals(List.of(), OraclePruefstand.fehlalarme("x", OraclePruefstand.negativSaetze(), OHNE_FUNDE));
    }

    @Test
    void gegenprobe_scannerMitFundUeberJederZeile_negativkorpusUndGeneratorMelden() {
        Function<String, List<Finding>> passwort = fundUeberJederZeile("PASSWORT", OraclePruefstand.Q_PASSWORT);
        List<String> saetze = OraclePruefstand.negativSaetze();
        assertEquals(saetze.size(), OraclePruefstand.fehlalarme("negativkorpus", saetze, passwort).size());
        assertFalse(OraclePruefstand.fehlalarmeGenerator(lauf(), passwort).isEmpty());
        Function<String, List<Finding>> host = fundUeberJederZeile("HOST", OraclePruefstand.Q_HOST);
        assertEquals(saetze.size(), OraclePruefstand.fehlalarme("negativkorpus", saetze, host).size());
        Function<String, List<Finding>> dienst = fundUeberJederZeile("DBDIENST", OraclePruefstand.Q_DIENST);
        assertEquals(saetze.size(), OraclePruefstand.fehlalarme("negativkorpus", saetze, dienst).size());
        Function<String, List<Finding>> email = fundUeberJederZeile("EMAIL", "email");
        assertEquals(List.of(), OraclePruefstand.fehlalarme("negativkorpus", saetze, email),
                "EMAIL ist kein Fehlalarm");
    }

    @Test
    void gegenprobe_falscheQuelle_wirdGemeldet_richtigeQuelleIstRichtig() {
        List<Fall> faelle = OraclePositivKorpus.faelle();
        Function<String, List<Finding>> falsch = fundUeberJederZeile("PASSWORT", "passwort-kontext");
        Auswertung a = OraclePruefstand.bewertePositiv(faelle, falsch);
        assertEquals(faelle.size(), a.falscheQuelle(), "alle Faelle: falsche Quelle");
        assertThrows(AssertionError.class, () -> pruefePositiv(a, faelle, 0));
        Auswertung richtig = OraclePruefstand.bewertePositiv(faelle.stream().filter(Fall::istPasswort).toList(),
                fundUeberJederZeile("PASSWORT", OraclePruefstand.Q_PASSWORT));
        assertEquals(0, richtig.falscheQuelle());
        assertEquals(faelle.stream().filter(Fall::istPasswort).count(), richtig.richtig());
        Auswertung host = OraclePruefstand.bewertePositiv(faelle.stream().filter(f -> !f.istPasswort()).toList(),
                fundUeberJederZeile("HOST", OraclePruefstand.Q_HOST));
        assertEquals(faelle.stream().filter(f -> !f.istPasswort()).count(), host.richtig());
    }

    @Test
    void gegenprobe_bewertung_teilweiseGedeckt_istVerpasst_bestandIstBestand() {
        String text = "sqlplus -S -L -M scott/" + SynthetischeGeheimnisse.P_ORACLE + SynthetischeServer.AT + "dbx";
        int von = text.indexOf(SynthetischeGeheimnisse.P_ORACLE);
        int bis = von + SynthetischeGeheimnisse.P_ORACLE.length();
        Finding teil = new Finding(new FindingType("PASSWORT"), text.substring(von, bis - 1), von, bis - 1, 0.95,
                OraclePruefstand.Q_PASSWORT);
        assertEquals(Ergebnis.VERPASST, OraclePruefstand.bewerte(von, bis, true, List.of(teil)));
        Finding mail = new Finding(FindingType.EMAIL, text.substring(von, bis), von, bis, 0.9, "email");
        assertEquals(Ergebnis.BESTAND, OraclePruefstand.bewerte(von, bis, true, List.of(mail)));
        Finding ganz = new Finding(new FindingType("PASSWORT"), text.substring(von, bis), von, bis, 0.95,
                OraclePruefstand.Q_PASSWORT);
        assertEquals(Ergebnis.RICHTIG, OraclePruefstand.bewerte(von, bis, true, List.of(ganz)));
        assertEquals(Ergebnis.VERPASST, OraclePruefstand.bewerte(von, bis, true, List.of()));
    }

    @Test
    void gegenprobe_siegel_aendertSichBeiJederAenderung() {
        List<String> saetze = new ArrayList<>(OraclePruefstand.negativSaetze());
        String vorher = OraclePruefstand.siegelUeberTexte(saetze);
        saetze.set(3, saetze.get(3) + " ");
        assertNotEquals(vorher, OraclePruefstand.siegelUeberTexte(saetze));
        saetze.set(3, saetze.get(3).trim());
        assertEquals(vorher, OraclePruefstand.siegelUeberTexte(saetze));
        assertEquals(8, vorher.length());
    }

    @Test
    void gegenprobe_meldungenNennenKeinenTextOderWert() {
        String text = "sqlplus -S -L -M scott/" + SynthetischeGeheimnisse.P_ORACLE + SynthetischeServer.AT + "dbx";
        List<String> m = OraclePruefstand.fehlalarme("menge", List.of(text),
                fundUeberJederZeile("PASSWORT", OraclePruefstand.Q_PASSWORT));
        assertEquals(1, m.size());
        assertFalse(m.get(0).contains("scott") || m.get(0).contains(SynthetischeGeheimnisse.P_ORACLE), "Inhalt");
        assertTrue(m.get(0).startsWith("menge#0: PASSWORT["));
    }

    @Test
    void messung_bestandOhnePunkt_schreibtUrsachenNachTarget() throws IOException {
        StringBuilder sb = new StringBuilder();
        for (Fall f : OraclePositivKorpus.faelle()) {
            int von = f.text().indexOf(f.schutz());
            List<Finding> funde = OracleStand.ALT.scan(f.text());
            Ergebnis e = OraclePruefstand.bewerte(von, von + f.schutz().length(), f.istPasswort(), funde);
            if (e == Ergebnis.BESTAND && !f.punkt()) {
                // Nur Fall-ID, Typ, Bereich und Quelle, nie der Text (oracle-passwortluecke T-2, Nachtrag Nr. 7)
                sb.append(f.id()).append(" | ");
                for (Finding x : funde) {
                    sb.append(x.type().name()).append('[').append(x.start()).append(',').append(x.end()).append(")")
                            .append(x.source()).append(' ');
                }
                sb.append('\n');
            }
        }
        Map<String, Integer> ursachen = new java.util.TreeMap<>();
        int gezeigt = 0;
        List<OracleGenerator.Text> zeilen = lauf();
        for (int i = 0; i < zeilen.size(); i++) {
            OracleGenerator.Text t = zeilen.get(i);
            if (!t.positiv() || t.punkt()) {
                continue;
            }
            List<Finding> funde = OracleStand.ALT.scan(t.text());
            Ergebnis e = OraclePruefstand.bewerte(t.schutzStart(), t.schutzEnde(), true, funde);
            if (e == Ergebnis.BESTAND) {
                StringBuilder art = new StringBuilder();
                for (Finding x : funde) {
                    if (x.start() < t.schutzEnde() && t.schutzStart() < x.end()) {
                        art.append(x.type().name()).append(':').append(x.source()).append(' ');
                    }
                }
                ursachen.merge(art.toString() + " k=" + t.optionen() + " q=" + t.anfuehrung(), 1, Integer::sum);
                if (gezeigt++ < 15) {
                    sb.append("gen#").append(i).append(" | ").append(art).append('\n');
                }
            }
        }
        ursachen.forEach((k, v) -> sb.append(v).append("x ").append(k).append('\n'));
        Path ziel = Path.of("target", "oracle-bestand.txt");
        Files.createDirectories(ziel.getParent());
        Files.writeString(ziel, sb.toString(), StandardCharsets.UTF_8);
    }

    /** Schreibt die gemessenen Zahlen nach {@code target} (nur Zahlen, nie Text). */
    @Test
    void messung_schreibtZahlenNachTarget() throws IOException {
        List<Fall> faelle = OraclePositivKorpus.faelle();
        Auswertung p = OraclePruefstand.bewertePositiv(faelle, ALT);
        List<OracleGenerator.Text> zeilen = lauf();
        Auswertung g = OraclePruefstand.bewerteGenerator(zeilen, ALT);
        StringBuilder sb = new StringBuilder();
        sb.append("positivkorpus faelle=").append(faelle.size()).append(' ').append(p.kurz()).append(" betroffen=")
                .append(faelle.stream().filter(Fall::betroffen).count()).append(" betroffenOhnePunkt=")
                .append(betroffenOhnePunkt(faelle)).append(" punkt=")
                .append(faelle.stream().filter(Fall::punkt).count()).append(" dollar=")
                .append(faelle.stream().filter(Fall::dollar).count()).append('\n');
        sb.append("generator zeilen=").append(zeilen.size()).append(' ').append(g.kurz()).append(" positiv=")
                .append(zeilen.stream().filter(OracleGenerator.Text::positiv).count()).append(" neun=")
                .append(zeilen.stream().filter(t -> t.gruppe().equals("neun")).count()).append(" negativ=")
                .append(zeilen.stream().filter(t -> t.zwilling() != null).count()).append('\n');
        sb.append("siegel negativkorpus=").append(OraclePruefstand.siegelUeberTexte(OraclePruefstand.negativSaetze()))
                .append(" generator=").append(OraclePruefstand.siegelUeberTexte(OraclePruefstand.texte(zeilen)))
                .append('\n');
        Map<String, List<String>> gruppen = OraclePruefstand.negativ();
        gruppen.forEach((k, v) -> sb.append("negativ ").append(k).append(' ').append(v.size()).append(" aehnlich=")
                .append(v.stream().filter(OraclePruefstand::aehnlichBetroffen).count()).append('\n'));
        Path ziel = Path.of("target", "oracle-pruefstand.txt");
        Files.createDirectories(ziel.getParent());
        Files.writeString(ziel, sb.toString(), StandardCharsets.UTF_8);
        assertTrue(Files.size(ziel) > 0);
    }
}
