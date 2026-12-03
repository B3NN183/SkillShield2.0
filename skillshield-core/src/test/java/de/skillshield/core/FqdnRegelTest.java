package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.ServerPositivGenerator.Text;
import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.TextScannerStandServer;
import de.skillshield.core.recognizer.server.ServerRecognizer;
import de.skillshield.core.recognizer.server.ServerTypen;
import de.skillshield.core.reidentify.ReidentificationResult;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests der FQDN-Regel im {@link ServerRecognizer} (Plan server-hosts-erkennung, T-4; Anforderung AK-1 bis AK-10,
 * AK-37 bis AK-41, AK-42, AK-43, AK-44, AK-48 jeweils FQDN-Teil): Fund und Fundgrenzen, Suffixe, zwei Labels,
 * fehlendes Suffix, Grenzen davor und dahinter, Label-Form und Laengen, erstes Label, Kontextwoerter, Bestand in der
 * Kette, Pseudonymisierung, Mensch-entscheidet, Randfaelle und ein Vergleich mit der unabhaengigen Referenz des
 * Pruefstands. Alle Namen sind erfunden ({@code kvbsp}); Meldungen nennen nie einen Text.
 */
class FqdnRegelTest {

    private static final ServerRecognizer ERKENNER = new ServerRecognizer();
    private static final String FQDN = SynthetischeServer.FQDN;

    private static List<String> werte(String text) {
        List<String> liste = new ArrayList<>();
        for (Finding f : ERKENNER.detect(text)) {
            liste.add(f.originalValue());
        }
        return liste;
    }

    private static String u(String s) {
        return s.replace("{ue}", String.valueOf((char) 0xFC)).replace("{ae}", String.valueOf((char) 0xE4));
    }

    // ------------------------------------------------------------------ AK-1: Referenz

    @Test
    void ak1_referenz_genauEinFundMitTypBereichKonfidenzStufeUndQuelle() {
        String text = "Dienst l" + (char) 0xE4 + "uft auf " + FQDN + " seit gestern.";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(1, funde.size());
        Finding f = funde.get(0);
        assertEquals(ServerTypen.HOST, f.type());
        assertEquals(text.indexOf(FQDN), f.start());
        assertEquals(text.indexOf(FQDN) + FQDN.length(), f.end());
        assertTrue(FQDN.equals(f.originalValue()), "Originalwert");
        assertTrue(FQDN.equals(text.substring(f.start(), f.end())), "Teilstring-Invariante");
        assertEquals(0.90, f.confidence());
        assertEquals(ConfidenceLevel.SICHER, f.level());
        assertEquals("fqdn", f.source());
        assertEquals(ServerRecognizer.QUELLE_FQDN, f.source());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(("Dienst l" + (char) 0xE4 + "uft auf [[HOST_1]] seit gestern.").equals(p.text()), "Platzhalter");
    }

    // ------------------------------------------------------------------ AK-2: Suffixe

    @ParameterizedTest
    @ValueSource(strings = {"app01.kvbsp.local", "app01.kvbsp.intern", "app01.kvbsp.lan", "app01.kvbsp.corp",
            "app01.kvbsp.internal", "APP01.KVBSP.LOCAL", "a.b.c.kvbsp.local", "App01.Kvbsp.Local",
            "a.b.c.d.e.f.kvbsp.internal"})
    void ak2_suffixe_genauEinFundUeberDieKette(String kette) {
        assertEquals(List.of(kette), werte("Der Rechner " + kette + " ist erreichbar"));
    }

    @Test
    void ak2_alleFuenfSuffixeKommenAusDerFestenListe() {
        for (String suffix : SynthetischeServer.SUFFIXE) {
            assertEquals(List.of("a.kvbsp." + suffix), werte("x a.kvbsp." + suffix + " y"), suffix);
        }
    }

    // ------------------------------------------------------------------ AK-3: Ende des Funds

    @Test
    void ak3_satzzeichenPortPfadUndTextgrenzen_gehoerenNichtZumFund() {
        for (String text : List.of(FQDN + ".", "(" + FQDN + ")", "\"" + FQDN + "\"", FQDN + ",", FQDN + ":1521",
                FQDN + "/share", FQDN + ";", FQDN, "Auf " + FQDN, FQDN + " Ende", "'" + FQDN + "'", "[" + FQDN + "]",
                "<" + FQDN + ">", FQDN + "\n", FQDN + "!", FQDN + "?")) {
            List<Finding> funde = ERKENNER.detect(text);
            assertEquals(1, funde.size());
            Finding f = funde.get(0);
            assertTrue(FQDN.equals(f.originalValue()), "Fund ist die Kette");
            assertEquals(text.indexOf(FQDN), f.start());
        }
    }

    @Test
    void ak3_derPortBleibtStehen_nachDerPseudonymisierung() {
        String text = "Zugriff auf " + FQDN + ":1521 und " + FQDN + "/share.";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("Zugriff auf [[HOST_1]]:1521 und [[HOST_1]]/share.".equals(p.text()), "Struktur bleibt");
    }

    // ------------------------------------------------------------------ AK-4: zwei Labels (G-2)

    @ParameterizedTest
    @ValueSource(strings = {"fileserver.local", "appsettings.local", "srv01.lan", "config.local", "srv01.local",
            "fileserver.lan", "a.intern", "a.corp", "a.internal"})
    void ak4_zweiLabels_keinFund(String name) {
        assertEquals(List.of(), werte("Datei " + name + " liegt dort"));
        assertEquals(List.of(), werte(name));
    }

    // ------------------------------------------------------------------ AK-5: kein internes Suffix

    @ParameterizedTest
    @ValueSource(strings = {"wiki.kvbsp.de", "www.example.com", "mail.kv-beispiel.example", "a.b.localhost",
            "a.b.locale", "a.b.internals", "a.b.local.json", "host.kvbsp.local.bak", "a.b.example", "a.b.invalid",
            "a.b.test", "a.example.org", "a.b.lan2", "a.b.locall", "a.b.loca", "a.b.l", "a.b.corporate"})
    void ak5_keinInternesSuffix_keinFund(String name) {
        assertEquals(List.of(), werte("Der Name " + name + " gilt"));
    }

    // ------------------------------------------------------------------ AK-6: Grenzen davor und dahinter

    @ParameterizedTest
    @ValueSource(strings = {".config.dev.local", "x_a.b.local", "a-.b.local", "-a.b.local", "a..b.local",
            "a.b.local_x", "a.b.local-", "a.-b.local", "a.b-.local", "a.b..local", "_a.b.local", "a.b._local"})
    void ak6_nahtreffer_keinFundUndKeinTeilfund(String name) {
        assertEquals(List.of(), werte("Der Name " + name + " gilt"));
        assertEquals(List.of(), werte(name));
    }

    @Test
    void ak6_einBuchstabeAlsTeilDerKette_derFundIstDieGanzeKette() {
        assertEquals(List.of("x.a.b.local"), werte("Der Name x.a.b.local gilt"));
        assertEquals(List.of("xa.b.local"), werte("Der Name xa.b.local gilt"));
    }

    @Test
    void ak6_abschliessendePunkte_werdenAbgezogen_derFundEndetDavor_keinBindestrich() {
        // Umgestellt durch Nachtrag zu T-4: alte Erwartung: zwei Punkte dahinter = kein Fund; Bindestriche am Ende
        // werden nicht abgezogen (G-13a)
        assertEquals(List.of(FQDN), werte("Auf " + FQDN + ". Danach"));
        assertEquals(List.of(FQDN), werte("Auf " + FQDN + ".. Danach"));
        assertEquals(List.of(FQDN), werte(FQDN + "."));
        String text = "Ping auf app01.kvbsp.local... keine Antwort";
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(1, funde.size());
        assertEquals(9, funde.get(0).start());
        assertEquals(26, funde.get(0).end());
        assertTrue("app01.kvbsp.local".equals(funde.get(0).originalValue()), "Fund ohne Punkte");
        text = "app01.kvbsp.local.. weiter";
        assertEquals(0, ERKENNER.detect(text).get(0).start());
        assertEquals(17, ERKENNER.detect(text).get(0).end());
        // Bindestrich am Ende: kein Fund (letztes Label "local-"); auch nach Punkten und doppelt
        assertEquals(List.of(), werte("app01.kvbsp.local-"));
        assertEquals(List.of(), werte("x app01.kvbsp.local-- y"));
        assertEquals(List.of(), werte("x app01.kvbsp.local.- y"));
        assertEquals(List.of(), werte("x app01.kvbsp.local-. y"));
        assertEquals(List.of(FQDN), werte("x " + FQDN + "..."));
        assertEquals(List.of(), werte("a.b.local_x..."), "Unterstrich dahinter bleibt kein Fund");
        assertEquals(List.of(), werte("..."));
        assertEquals(List.of(), werte("---"));
    }

    @Test
    void ak6_atZeichenDavor_keinFund_auchHinterDemAt() {
        String at = SynthetischeServer.AT;
        assertEquals(List.of(), werte("t.krueger" + at + "srv.kvbsp.local"));
        assertEquals(List.of(), werte("jdbc:oracle:thin:" + at + "host.kvbsp.local"));
        assertEquals(List.of("host.kvbsp.local"), werte("jdbc:oracle:thin: host.kvbsp.local"));
    }

    // ------------------------------------------------------------------ AK-7: Label-Form und Laengen

    @Test
    void ak7_unterstrichUndUmlautImLabel_keinFundUndKeinTeilfund() {
        assertEquals(List.of(), werte("Der Eintrag _ldap._tcp.kvbsp.local gilt"));
        assertEquals(List.of(), werte(u("Das b{ue}ro.kvbsp.local gilt")));
        assertEquals(List.of(), werte(u("Das {ue}ber.kvbsp.local gilt")));
        assertEquals(List.of(), werte(u("Das app01.kvbsp.local{ae} gilt")));
        assertEquals(List.of(), werte(u("Das app{ue}01.kvbsp.local gilt")));
        assertEquals(List.of(), werte(u("Das app01.kvbsp.l{ue}cal gilt")));
    }

    @Test
    void ak7_labelMit63Zeichen_istEinFund_mit64Zeichen_nicht() {
        String label63 = "a".repeat(63);
        String label64 = "a".repeat(64);
        assertEquals(List.of(label63 + ".kvbsp.local"), werte("Name " + label63 + ".kvbsp.local ok"));
        assertEquals(List.of(), werte("Name " + label64 + ".kvbsp.local ok"));
        assertEquals(List.of("app01." + label63 + ".local"), werte("Name app01." + label63 + ".local ok"));
        assertEquals(List.of(), werte("Name app01." + label64 + ".local ok"));
    }

    @Test
    void ak7_ketteMit253Zeichen_istEinFund_254Zeichen_nicht() {
        String k253 = ServerPruefstand.kette(253);
        String k254 = ServerPruefstand.kette(254);
        assertEquals(253, k253.length());
        assertEquals(254, k254.length());
        assertEquals(List.of(k253), werte("Name " + k253 + " ok"));
        assertEquals(List.of(), werte("Name " + k254 + " ok"));
        assertEquals(List.of(k253), werte(k253));
        assertEquals(List.of(k253), werte(k253 + "."));
        assertEquals(List.of(), werte(k254 + "."));
    }

    // ------------------------------------------------------------------ AK-8: erstes Label

    @ParameterizedTest
    @ValueSource(strings = {"4.2.local", "10.20.local", "1.2.3.local", "1-2.kvbsp.local", "12.34.56.intern"})
    void ak8_ersteLabelOhneBuchstabe_keinFund(String name) {
        assertEquals(List.of(), werte("Der Wert " + name + " gilt"));
    }

    @Test
    void ak8_ersteLabelMitBuchstabe_istEinFund() {
        assertEquals(List.of("4a.kvbsp.local"), werte("Der Wert 4a.kvbsp.local gilt"));
        assertEquals(List.of("a4.kvbsp.local"), werte("Der Wert a4.kvbsp.local gilt"));
        assertEquals(List.of("4-a.kvbsp.local"), werte("Der Wert 4-a.kvbsp.local gilt"));
        assertEquals(List.of(), werte("Der Wert 1.2a.local gilt"), "nur das erste Label zaehlt");
    }

    // ------------------------------------------------------------------ AK-9: Kontextwoerter ohne Folge (G-4)

    @ParameterizedTest
    @ValueSource(strings = {"Server: SRV-APP07", "Host: dbsrv-ora01", "Server: Windows-10", "Host: SQL2019",
            "Rechner: l{ae}uft", "Server SRV-APP07", "Der Server dbsrv-ora01 antwortet nicht"})
    void ak9_kontextwoerterOhneSuffix_keinFund(String satz) {
        assertEquals(List.of(), ServerPruefstand.serverFunde(TextScanner.standard().scan(u(satz))));
    }

    @Test
    void ak9_hostMitFqdn_derFundIstDerFqdn_nachD4NichtWegenDesKontextworts() {
        String text = "Host: wiki.kvbsp.local";
        List<Finding> funde = ServerPruefstand.serverFunde(TextScanner.standard().scan(text));
        assertEquals(1, funde.size());
        assertTrue("wiki.kvbsp.local".equals(funde.get(0).originalValue()), "Fund");
        assertEquals(6, funde.get(0).start());
        assertEquals("fqdn", funde.get(0).source());
        assertEquals(List.of("wiki.kvbsp.local"), werte("Server wiki.kvbsp.local"));
        assertEquals(List.of("wiki.kvbsp.local"), werte("Rechner=wiki.kvbsp.local"));
    }

    // ------------------------------------------------------------------ AK-10: Bestand in der Kette (G-1)

    @Test
    void ak10_bestandImmerGleich_keinHostFundNebenDemBestandsfund() {
        String bs = "\\";
        List<String> texte = List.of("https://wiki.kvbsp.local/display/IT", bs + bs + "srv-fs02.kvbsp.local" + bs
                + "Abrechnung" + bs + "Export" + bs + "Q3", "D:" + bs + "Daten" + bs + "srv.kvbsp.local" + bs + "x",
                "t.krueger" + SynthetischeServer.AT + "srv.kvbsp.local", "srv.kvbsp.local:/export");
        List<String> typen = List.of("URL", "PFAD", "PFAD", "EMAIL", "PFAD");
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            List<Finding> neu = TextScanner.standard().scan(text);
            assertEquals(TextScannerStandServer.ALT.scan(text), neu, "Fund wie ohne dieses Feature, Text " + i);
            assertEquals(1, neu.size(), "genau ein Fund, Text " + i);
            assertEquals(typen.get(i), neu.get(0).type().name(), "Typ, Text " + i);
            assertEquals(List.of(), ServerPruefstand.serverFunde(neu), "kein HOST-Fund, Text " + i);
        }
    }

    // ------------------------------------------------------------------ AK-37: die genannten Fehlalarm-Faelle

    @ParameterizedTest
    @ValueSource(strings = {"export.log", "batch.log", "/var/log/arvis/batch.log", "Node.js", "Vue.js", "ASP.NET",
            "System.Net.Http", "java.util.List", "z.B.", "d.h.", "u.a.", "bzw.", "Version 4.2", "4.2.1",
            "v4.2.1-rc1", "12.02.2026", "2026-02-12", "Ticket #48213", "CHG0012345", "INC0004711", "UTF-8",
            "SHA-256", "COVID-19", "Windows-10", "TLS-1.2", "10:30", "12:30:45", "1521", "Port 1521"})
    void ak37_genannteFaelle_keinFundDiesesFeatures(String fall) {
        String satz = "Im Ticket steht " + fall + " in der Beschreibung.";
        assertEquals(List.of(), ServerPruefstand.serverFunde(TextScanner.standard().scan(satz)));
        assertEquals(List.of(), ServerPruefstand.serverFunde(TextScanner.standard().scan(fall)));
    }

    // ------------------------------------------------------------------ AK-48: Determinismus und Randfaelle

    @Test
    void ak48_nullLeerUndLeerraum() {
        NullPointerException npe = assertThrows(NullPointerException.class, () -> ERKENNER.detect(null));
        assertEquals("text", npe.getMessage());
        assertEquals(List.of(), ERKENNER.detect(""));
        assertEquals(List.of(), ERKENNER.detect("   \n\t  "));
        assertEquals(List.of(), ERKENNER.detect("."));
        assertEquals(List.of(), ERKENNER.detect("..."));
    }

    @Test
    void ak48_gleicherTextGleicheFundliste_sortiertUeberlappungsfrei() {
        String text = "a.kvbsp.local, b.kvbsp.lan und c.kvbsp.corp; (d.kvbsp.intern) e.kvbsp.internal.";
        List<Finding> eins = ERKENNER.detect(text);
        assertEquals(eins, ERKENNER.detect(text));
        assertEquals(5, eins.size());
        for (int i = 1; i < eins.size(); i++) {
            assertTrue(eins.get(i - 1).end() <= eins.get(i).start(), "Reihenfolge und Ueberlappung " + i);
        }
        for (Finding f : eins) {
            assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring-Invariante");
        }
    }

    @Test
    void ak48_emojiDirektVorUndHinterDerKette_derFundBeginntUndEndetNichtImSurrogatpaar() {
        String emoji = new String(Character.toChars(0x1F600));
        String text = emoji + FQDN + emoji;
        List<Finding> funde = ERKENNER.detect(text);
        assertEquals(1, funde.size());
        Finding f = funde.get(0);
        assertEquals(emoji.length(), f.start());
        assertEquals(emoji.length() + FQDN.length(), f.end());
        assertFalse(Character.isLowSurrogate(text.charAt(f.start())), "Anfang im Surrogatpaar");
        assertFalse(Character.isHighSurrogate(text.charAt(f.end() - 1)), "Ende im Surrogatpaar");
        String ohneLeerraum = "a" + emoji + "b " + FQDN + emoji + emoji;
        assertEquals(List.of(FQDN), werte(ohneLeerraum));
        // einzelne (unpaarige) Surrogate sind keine Wortzeichen: die Kette bleibt ein Fund mit richtigen Grenzen
        String einzeln = String.valueOf((char) 0xD83D) + FQDN + (char) 0xDE00;
        List<Finding> mitEinzelnen = ERKENNER.detect(einzeln);
        assertEquals(1, mitEinzelnen.size());
        assertEquals(1, mitEinzelnen.get(0).start());
        assertEquals(1 + FQDN.length(), mitEinzelnen.get(0).end());
    }

    @Test
    void ak48_kombinierendesZeichenGiltAlsBuchstabe_keinFundUndKeinTeilfund() {
        String akzent = String.valueOf((char) 0x301);
        assertEquals(List.of(), werte("e" + akzent + "app01.kvbsp.local"));
        assertEquals(List.of(), werte("app01.kvbsp.local" + akzent));
        assertEquals(List.of(FQDN), werte(" " + FQDN + " "));
    }

    @Test
    void ak48_andereZeilenumbrueche_trennenDieKetten() {
        for (char c : new char[] {'\n', '\r', (char) 0x85, (char) 0x2028, (char) 0x2029, '\t', ' '}) {
            assertEquals(List.of(FQDN, FQDN), werte(FQDN + c + FQDN), "Trenner " + (int) c);
        }
    }

    // ------------------------------------------------------------------ AK-42, AK-43, AK-44: Pseudonymisierung

    @Test
    void ak42_gleicheKetteGleicherPlatzhalter_verschiedeneKettenVerschiedene_strukturBleibt() {
        String text = "(" + FQDN + ") und " + FQDN + ", app01.kvbsp.local:1521/x; \"app01.kvbsp.local\"";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertTrue("([[HOST_1]]) und [[HOST_1]], [[HOST_2]]:1521/x; \"[[HOST_2]]\"".equals(p.text()), "Platzhalter");
    }

    @Test
    void ak42_grossUndKleinschreibungSindVerschiedeneWerte() {
        String text = "app01.kvbsp.local und APP01.KVBSP.LOCAL";
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
        assertEquals(2, p.mapping().size());
    }

    @Test
    void ak43_roundtrip_zeichengleich_ueberKorpusUndReferenzTicket() {
        List<String> texte = new ArrayList<>();
        for (ServerPositivKorpus.Fall fall : ServerPositivKorpus.faelle()) {
            texte.add(fall.text());
        }
        texte.add(SynthetischeServer.ticket());
        for (String text : texte) {
            PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text));
            ReidentificationResult zurueck = new Reidentifier().restore(p.text(), p.mapping());
            assertTrue(text.equals(zurueck.text()), "Roundtrip");
            assertTrue(zurueck.unresolved().isEmpty(), "unaufgeloeste Platzhalter");
        }
    }

    @Test
    void ak44_einAbgewaehlterFundBleibtKlartext() {
        String text = "Dienste " + FQDN + " und app01.kvbsp.local laufen";
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(2, ServerPruefstand.serverFunde(funde).size());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, List.of(funde.get(1)));
        assertTrue(("Dienste " + FQDN + " und [[HOST_1]] laufen").equals(p.text()), "nur der uebergebene Fund");
        assertTrue(text.equals(new Pseudonymizer().pseudonymize(text, List.of()).text()), "ohne Funde unveraendert");
    }

    // ------------------------------------------------------------------ AK-38 bis AK-41: Korpora und Generatoren

    @Test
    void ak38_ak39_negativkorpusUndNegativGenerator_nullFunde_ausgabeErkenner() {
        List<String> alle = new ArrayList<>(ServerPruefstand.negativSaetze());
        alle.addAll(ServerPruefstand.grenzfaelle());
        alle.addAll(ServerNegativGenerator.lauf().texte().subList(0, 20_000));
        for (int i = 0; i < alle.size(); i++) {
            assertEquals(0, ERKENNER.detect(alle.get(i)).size(), "FQDN-Treffer im Negativtext, Index " + i);
        }
    }

    @Test
    void ak40_ak41_fqdnGenerator_jederTextGenauDieErwartetenKetten_unabhaengigVonDerReferenz() {
        List<Text> texte = ServerPositivGenerator.fqdn().texte();
        int geprueft = 0;
        for (int i = 0; i < texte.size(); i += 5) {
            String text = texte.get(i).text();
            List<int[]> referenz = ServerPruefstand.referenzFqdn(text);
            List<Finding> ist = ERKENNER.detect(text);
            assertEquals(referenz.size(), ist.size(), "Zahl der Ketten, Text " + i);
            for (int k = 0; k < ist.size(); k++) {
                assertEquals(referenz.get(k)[0], ist.get(k).start(), "Anfang, Text " + i);
                assertEquals(referenz.get(k)[1], ist.get(k).end(), "Ende, Text " + i);
            }
            geprueft++;
        }
        assertTrue(geprueft >= 20_000, "zu wenige Texte geprueft: " + geprueft);
    }

    // ------------------------------------------------------------------ Vergleich mit der Referenz (Zufallsfolgen)

    private static String zufall(Random r, List<String> bausteine) {
        StringBuilder sb = new StringBuilder();
        int n = 1 + r.nextInt(14);
        for (int i = 0; i < n; i++) {
            sb.append(bausteine.get(r.nextInt(bausteine.size())));
        }
        return sb.toString();
    }

    @Test
    void referenz_zufallsfolgenAusNahtstellenBausteinen_gleicheBereicheWieDieReferenz() {
        List<String> bausteine = List.of("a", "b", "ab", "kvbsp", "local", "intern", "lan", "corp", "internal", "LOCAL",
                "Lan", "1", "42", "-", ".", ".", ".", "_", String.valueOf(SynthetischeServer.AT), " ", ":", "/",
                "x-y", String.valueOf((char) 0xFC), "e" + (char) 0x301, new String(Character.toChars(0x1F600)), "\n",
                "(", ")", ",", "locale", "json", "4", "z9", "app01.kvbsp.local", "srv.kvbsp.", "a.b.lan", "host.kvbsp.",
                "a.b.", ".kvbsp.corp", "dbsrv-ora01.kvbsp.local", "x.local", "10.20.local");
        Random r = new Random(20261203L);
        int mitFund = 0;
        for (int i = 0; i < 100_000; i++) {
            String text = zufall(r, bausteine);
            List<int[]> referenz = ServerPruefstand.referenzFqdn(text);
            List<Finding> ist = ERKENNER.detect(text);
            assertEquals(referenz.size(), ist.size(), "Zahl der Ketten, Zufallstext " + i);
            for (int k = 0; k < ist.size(); k++) {
                assertEquals(referenz.get(k)[0], ist.get(k).start(), "Anfang, Zufallstext " + i);
                assertEquals(referenz.get(k)[1], ist.get(k).end(), "Ende, Zufallstext " + i);
                assertEquals(0.90, ist.get(k).confidence());
                assertEquals("fqdn", ist.get(k).source());
                assertEquals(ServerTypen.HOST, ist.get(k).type());
                if (k > 0) {
                    assertTrue(ist.get(k - 1).end() <= ist.get(k).start(), "Ueberlappung, Zufallstext " + i);
                }
            }
            if (!ist.isEmpty()) {
                mitFund++;
            }
        }
        assertTrue(mitFund > 500 && mitFund < 99_000, "Zufallsfolgen ohne Aussagekraft: " + mitFund);
    }

    @Test
    void ausgabe_istSortiertUeberlappungsfreiUndHatNurDieQuelleFqdn_ueberAlleKorpora() {
        List<String> texte = new ArrayList<>(ServerPruefstand.negativSaetze());
        for (ServerPositivKorpus.Fall fall : ServerPositivKorpus.faelle()) {
            texte.add(fall.text());
        }
        texte.add(SynthetischeServer.ticket());
        for (String text : texte) {
            List<Finding> funde = ERKENNER.detect(text);
            for (int i = 0; i < funde.size(); i++) {
                Finding f = funde.get(i);
                // Umgestellt durch server-hosts-erkennung T-5: alt: jeder Fund des ServerRecognizer hat die Quelle fqdn
                // und den Typ HOST; neu: der Erkenner liefert auch die Oracle-Funde (jdbc-host: HOST, jdbc-dienst:
                // DBDIENST); die Sortierung und Ueberlappungsfreiheit unten gelten fuer alle, die FQDN-Quelle bleibt
                // exakt wie bisher.
                // Umgestellt durch server-hosts-erkennung T-6: alt: Quellen fqdn, jdbc-host (HOST) und jdbc-dienst
                // (DBDIENST); neu: dazu die ODBC-Funde odbc-host (HOST) und odbc-dienst (DBDIENST); die FQDN-Quelle
                // bleibt exakt wie bisher, Sortierung und Ueberlappungsfreiheit gelten fuer alle.
                if ("jdbc-dienst".equals(f.source()) || "odbc-dienst".equals(f.source())) {
                    assertEquals(ServerTypen.DBDIENST, f.type());
                } else {
                    assertTrue("fqdn".equals(f.source()) || "jdbc-host".equals(f.source())
                            || "odbc-host".equals(f.source()), "Quelle");
                    assertEquals(ServerTypen.HOST, f.type());
                }
                assertTrue(text.substring(f.start(), f.end()).equals(f.originalValue()), "Teilstring-Invariante");
                if (i > 0) {
                    assertTrue(funde.get(i - 1).end() <= f.start(), "Ueberlappung oder Reihenfolge");
                }
            }
        }
    }
}
