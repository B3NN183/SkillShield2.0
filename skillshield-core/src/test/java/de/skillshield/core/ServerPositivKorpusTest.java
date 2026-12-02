package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.ServerPositivKorpus.Erwartung;
import de.skillshield.core.ServerPositivKorpus.Fall;
import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScannerStandServer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand fuer den Positivkorpus (Plan server-hosts-erkennung, Kapitel 7.3, T-2; Anforderung AK-40): mindestens
 * 60 Faelle in den Kategorien {@code IPV6}, {@code FQDN}, {@code ORACLE}, {@code ODBC}, je mit Typ, Bereich,
 * Konfidenz, Stufe und Quelle der erwarteten Funde.
 *
 * <p>Gegen den echten Scanner ({@code standard()}) laufen nur die Kategorien in
 * {@link ServerPruefstand#AKTIVE_KATEGORIEN}; in T-2 sind es keine. Die Strukturpruefungen laufen immer: Die
 * Erwartung stimmt mit der Tabelle D-10 ueberein, kein erwarteter Bereich liegt auf einem Fund von {@code ALT}
 * (sonst gaelte die Lueckenregel), {@code ALT} liefert keinen Fund dieses Features. Die Gegenproben belegen mit
 * kuenstlichen Funktionen, dass die Pruefung bei jedem Fehler anschlaegt: kein Fund, falscher Bereich, Typ, Quelle,
 * Konfidenz, ein Fund zu viel, ein Fund zu wenig. Meldungen nennen nur Fall-IDs, nie Texte.
 */
class ServerPositivKorpusTest {

    /** Zahl der Faelle je Kategorie (Istwerte, in der Reihenfolge von {@link ServerPruefstand#KATEGORIEN}). */
    static final List<Integer> FAELLE_JE_KATEGORIE_IST = List.of(25, 43, 31, 23);
    /** Zahl der erwarteten Funde je Kategorie (Istwerte). */
    static final List<Integer> FUNDE_JE_KATEGORIE_IST = List.of(28, 48, 61, 44);
    /** Funde von {@code ALT} (alle Typen) auf allen Faellen (Istwert, Stand vor dem Feature). */
    static final int ALT_FUNDE_IST = 9;
    /** Siegel ueber alle Faelle (Kategorie, ID, Text, Erwartung). */
    static final String SIEGEL_POSITIVKORPUS = "1d0c42e1";

    private static final String AT = SynthetischeServer.AT;

    // ------------------------------------------------------------------ Pruefung

    /** Die IDs der Faelle, in denen die Scanfunktion nicht genau die erwarteten Funde dieses Features liefert. */
    static List<String> verstoesse(Function<String, List<Finding>> scan, List<Fall> faelle) {
        List<String> ids = new ArrayList<>();
        for (Fall fall : faelle) {
            List<Finding> ist = ServerPruefstand.serverFunde(scan.apply(fall.text()));
            if (!ist.equals(fall.erwarteteFunde())) {
                ids.add(fall.id());
            }
        }
        return ids;
    }

    private static List<Fall> faelleDerKategorie(String kategorie) {
        List<Fall> liste = new ArrayList<>();
        for (Fall f : ServerPositivKorpus.faelle()) {
            if (f.kategorie().equals(kategorie)) {
                liste.add(f);
            }
        }
        return liste;
    }

    private static List<Fall> aktiveFaelle() {
        List<Fall> liste = new ArrayList<>();
        for (Fall f : ServerPositivKorpus.faelle()) {
            if (ServerPruefstand.AKTIVE_KATEGORIEN.contains(f.kategorie())) {
                liste.add(f);
            }
        }
        return liste;
    }

    // ------------------------------------------------------------------ Aufbau

    @Test
    void korpus_aufbau_mindestzahlenUndKategorien() {
        List<Fall> faelle = ServerPositivKorpus.faelle();
        assertTrue(faelle.size() >= 60, "weniger als 60 Faelle: " + faelle.size());
        List<Integer> jeKategorie = new ArrayList<>();
        List<Integer> funde = new ArrayList<>();
        for (String kategorie : ServerPruefstand.KATEGORIEN) {
            List<Fall> liste = faelleDerKategorie(kategorie);
            assertTrue(liste.size() >= 15, "zu wenige Faelle in " + kategorie + ": " + liste.size());
            jeKategorie.add(liste.size());
            funde.add(liste.stream().mapToInt(f -> f.funde().size()).sum());
        }
        assertEquals(faelle.size(), jeKategorie.stream().mapToInt(Integer::intValue).sum(), "Faelle ohne Kategorie");
        assertEquals(FAELLE_JE_KATEGORIE_IST, jeKategorie, "Istwerte Faelle je Kategorie");
        assertEquals(FUNDE_JE_KATEGORIE_IST, funde, "Istwerte Funde je Kategorie");
    }

    @Test
    void korpus_idsSindEinmalig_texteSindEinmalig() {
        Set<String> ids = new LinkedHashSet<>();
        Set<String> texte = new LinkedHashSet<>();
        for (Fall f : ServerPositivKorpus.faelle()) {
            assertTrue(ids.add(f.id()), "doppelte ID: " + f.id());
            assertTrue(texte.add(f.text()), "doppelter Text: " + f.id());
            assertTrue(f.id().startsWith(f.kategorie() + "-"), "ID passt nicht zur Kategorie: " + f.id());
        }
    }

    @Test
    void korpus_erwartung_bereicheLiegenImTextUndSindGeordnetUeberlappungsfrei() {
        for (Fall f : ServerPositivKorpus.faelle()) {
            assertTrue(!f.funde().isEmpty(), "Fall ohne Erwartung: " + f.id());
            int vorher = 0;
            for (Erwartung e : f.funde()) {
                assertTrue(e.start() >= vorher && e.end() > e.start() && e.end() <= f.text().length(),
                        "Bereich ungueltig: " + f.id());
                vorher = e.end();
                Finding fund = e.finding(f.text());
                ServerPruefstand.gleich(f.text().substring(e.start(), e.end()), fund.originalValue(),
                        "Teilstring: " + f.id());
            }
        }
    }

    @Test
    void korpus_erwartung_stimmtMitTabelleD10Ueberein() {
        Map<String, FindingType> typ = new LinkedHashMap<>();
        typ.put("fqdn", ServerPositivKorpus.HOST);
        typ.put("jdbc-host", ServerPositivKorpus.HOST);
        typ.put("odbc-host", ServerPositivKorpus.HOST);
        typ.put("jdbc-dienst", ServerPositivKorpus.DBDIENST);
        typ.put("odbc-dienst", ServerPositivKorpus.DBDIENST);
        typ.put("ipv6", FindingType.IP);
        Map<String, Double> konfidenz = Map.of("fqdn", 0.90, "jdbc-host", 0.95, "jdbc-dienst", 0.95, "odbc-host",
                0.90, "odbc-dienst", 0.90);
        Map<String, String> kategorieJeQuelle = Map.of("fqdn", "FQDN", "jdbc-host", "ORACLE", "jdbc-dienst",
                "ORACLE", "odbc-host", "ODBC", "odbc-dienst", "ODBC", "ipv6", "IPV6");
        Set<String> gesehen = new LinkedHashSet<>();
        for (Fall f : ServerPositivKorpus.faelle()) {
            for (Erwartung e : f.funde()) {
                assertEquals(typ.get(e.quelle()), e.typ(), "Typ passt nicht zur Quelle: " + f.id());
                assertEquals(kategorieJeQuelle.get(e.quelle()), f.kategorie(), "Quelle in falscher Kategorie: "
                        + f.id());
                gesehen.add(e.quelle());
                if (e.quelle().equals("ipv6")) {
                    boolean verkuerzt = f.text().substring(e.start(), e.end()).contains("::");
                    assertEquals(verkuerzt ? 0.85 : 0.90, e.konfidenz(), "Konfidenz IPv6: " + f.id());
                    assertEquals(verkuerzt ? ConfidenceLevel.WAHRSCHEINLICH : ConfidenceLevel.SICHER, e.stufe(),
                            "Stufe IPv6: " + f.id());
                } else {
                    assertEquals(konfidenz.get(e.quelle()), e.konfidenz(), "Konfidenz: " + f.id());
                    assertEquals(ConfidenceLevel.SICHER, e.stufe(), "Stufe: " + f.id());
                }
            }
        }
        assertEquals(6, gesehen.size(), "alle sechs Quellen kommen vor");
    }

    // ------------------------------------------------------------------ Pflichtfaelle der Anforderung

    private static final Map<String, List<String>> AK_POSITIV = new LinkedHashMap<>();

    static {
        String f = SynthetischeServer.FQDN;
        String p1 = SynthetischeServer.P1;
        String p3 = SynthetischeServer.P3;
        AK_POSITIV.put("AK-1", List.of("auf " + f + " seit gestern."));
        AK_POSITIV.put("AK-2", List.of("app01.kvbsp.local", "app01.kvbsp.intern", "app01.kvbsp.lan",
                "app01.kvbsp.corp", "app01.kvbsp.internal", "APP01.KVBSP.LOCAL", "a.b.c.kvbsp.local"));
        AK_POSITIV.put("AK-3", List.of(f + ".", "(" + f + ")", "\"" + f + "\"", f + ",", f + ":1521", f + "/share",
                f + ";"));
        AK_POSITIV.put("AK-6", List.of("x.a.b.local"));
        AK_POSITIV.put("AK-8", List.of("4a.kvbsp.local"));
        AK_POSITIV.put("AK-11", List.of("jdbc:oracle:thin:" + AT + f + ":1521/ABRPROD"));
        AK_POSITIV.put("AK-12", List.of("jdbc:oracle:thin:" + AT + "//dbsrv-ora01:1521/ABRPROD",
                "jdbc:oracle:thin:" + AT + "dbsrv-ora01:1521:ABRPROD",
                "JDBC:ORACLE:THIN:" + AT + "dbsrv-ora01:1521/ABRPROD",
                "jdbc:oracle:oci:" + AT + "dbsrv-ora01:1521/ABRPROD", "ABRPROD.kvbsp.local",
                "jdbc:oracle:thin:" + AT + "dbsrv-ora01:1521 "));
        AK_POSITIV.put("AK-13", List.of("jdbc:oracle:thin:scott/" + p3 + AT + "dbsrv-ora01:1521/ABRPROD"));
        AK_POSITIV.put("AK-14", List.of("sqlplus scott/" + p3 + AT + "dbsrv-ora01:1521/ABRPROD",
                "sqlplus -S scott/" + p3 + AT + "dbsrv-ora01:1521/ABRPROD",
                "CONNECT scott/" + p3 + AT + "dbsrv-ora01:1521/ABRPROD",
                "expdp scott/" + p3 + AT + "dbsrv-ora01:1521/ABRPROD"));
        AK_POSITIV.put("AK-17", List.of("Driver={X};Server=db01;Database=Demo;Uid=u;Pwd=" + p1 + ";",
                "Data Source=db01;Initial Catalog=Demo;User Id=u", "Host=db01.kvbsp.local;Database=Demo"));
        AK_POSITIV.put("AK-18", List.of("Server=tcp:db01,1433;Database=Demo;", "Server=db01:1433;Database=Demo;",
                "Server=db01\\SQLEXPRESS;Database=Demo;", "Data Source=dbsrv-ora01:1521/ABRPROD;Application Name=x"));
        AK_POSITIV.put("AK-23", List.of(SynthetischeServer.IPV6_VOLL, "2001:db8::1", "2001:DB8::8a2e:370:7334",
                "fe80::1", "2001:db8:: "));
        AK_POSITIV.put("AK-24", List.of("[2001:db8::1]:8443", "2001:db8::/32", "Gateway 2001:db8::1.",
                "2001:db8::1, 2001:db8::2", "fe80::1%eth0"));
    }

    @Test
    void korpus_enthaeltDiePositivbeispieleAusDerAnforderung() {
        String alles = String.join(String.valueOf((char) 1),
                ServerPositivKorpus.faelle().stream().map(Fall::text).toList());
        int geprueft = 0;
        for (Map.Entry<String, List<String>> e : AK_POSITIV.entrySet()) {
            for (String fall : e.getValue()) {
                String suche = fall.endsWith(" ") && !alles.contains(fall) ? fall.stripTrailing() : fall;
                assertTrue(alles.contains(suche), "Beispiel fehlt: " + e.getKey() + ", Index "
                        + e.getValue().indexOf(fall));
                geprueft++;
            }
        }
        assertEquals(46, geprueft, "Zahl der geprueften Beispiele");
    }

    @Test
    void korpus_deckt_alleSuffixeGrossKleinMehrfachfundZeilenumbruchAnfuehrungszeichenUndEmoji() {
        List<String> texte = ServerPositivKorpus.faelle().stream().map(Fall::text).toList();
        String alle = String.join(String.valueOf((char) 1), texte);
        for (String suffix : SynthetischeServer.SUFFIXE) {
            assertTrue(alle.contains(".kvbsp." + suffix), "Suffix fehlt: " + suffix);
        }
        assertTrue(texte.stream().anyMatch(t -> t.contains("\n") && !t.contains("\r")), "Zeilenumbruch fehlt");
        assertTrue(texte.stream().anyMatch(t -> t.contains("\r\n")), "CRLF fehlt");
        assertTrue(texte.stream().anyMatch(t -> t.contains("\"")), "Anfuehrungszeichen fehlen");
        assertTrue(texte.stream().anyMatch(t -> t.contains(new String(Character.toChars(0x1F600)))), "Emoji fehlt");
        assertTrue(ServerPositivKorpus.faelle().stream().anyMatch(f -> f.funde().size() >= 3), "Mehrfachfund fehlt");
    }

    // ------------------------------------------------------------------ ALT: der Stand vor dem Feature

    @Test
    void alt_keinFundDiesesFeatures_keinErwarteterBereichLiegtAufEinemFundVonAlt_istwert() {
        int altFunde = 0;
        for (Fall f : ServerPositivKorpus.faelle()) {
            List<Finding> alt = TextScannerStandServer.ALT.scan(f.text());
            altFunde += alt.size();
            assertEquals(List.of(), ServerPruefstand.serverFunde(alt), "ALT hat einen Server-Fund: " + f.id());
            for (Finding a : alt) {
                for (Erwartung e : f.funde()) {
                    assertTrue(a.end() <= e.start() || e.end() <= a.start(),
                            "Erwartung ueberlappt einen Fund von ALT: " + f.id());
                }
            }
        }
        assertEquals(ALT_FUNDE_IST, altFunde, "Funde von ALT auf den Positivfaellen (alle Typen)");
    }

    @Test
    void referenz_fqdnUndIpv6_stimmenMitDerErwartungUeberein() {
        for (Fall f : ServerPositivKorpus.faelle()) {
            List<String> fqdn = new ArrayList<>();
            for (int[] b : ServerPruefstand.referenzFqdn(f.text())) {
                fqdn.add(f.text().substring(b[0], b[1]));
            }
            List<String> erwartetFqdn = new ArrayList<>();
            List<String> erwartetIpv6 = new ArrayList<>();
            for (Erwartung e : f.funde()) {
                String wert = f.text().substring(e.start(), e.end());
                if (e.quelle().equals("fqdn")) {
                    erwartetFqdn.add(wert);
                } else if (e.quelle().equals("ipv6")) {
                    erwartetIpv6.add(wert);
                }
            }
            if (f.kategorie().equals("FQDN")) {
                ServerPruefstand.gleich(erwartetFqdn, fqdn, "FQDN-Referenz weicht ab: " + f.id());
            } else {
                // Plan 1.8: ein FQDN-Kandidat, der einen Oracle- oder ODBC-Fund ueberlappt, entfaellt
                for (int[] b : ServerPruefstand.referenzFqdn(f.text())) {
                    assertTrue(f.funde().stream().anyMatch(e -> b[0] < e.end() && e.start() < b[1]),
                            "FQDN-Referenz trifft ausserhalb von FQDN ohne Ueberlappung: " + f.id());
                }
            }
            ServerPruefstand.gleich(erwartetIpv6, ServerKorpusWaechterTest.ipv6Formen(f.text()),
                    "IPv6-Referenz weicht ab: " + f.id());
            for (String adresse : erwartetIpv6) {
                assertTrue(ServerKorpusWaechterTest.imDokumentationsnetz(adresse), "Adresse ausserhalb: " + f.id());
            }
        }
    }

    @Test
    void siegel_positivkorpus() {
        StringBuilder sb = new StringBuilder();
        for (Fall f : ServerPositivKorpus.faelle()) {
            sb.append(f.kategorie()).append((char) 1).append(f.id()).append((char) 1).append(f.text());
            for (Erwartung e : f.funde()) {
                sb.append((char) 1).append(e.typ().name()).append(',').append(e.start()).append(',').append(e.end())
                        .append(',').append(e.konfidenz()).append(',').append(e.quelle());
            }
            sb.append((char) 2);
        }
        assertEquals(SIEGEL_POSITIVKORPUS, ServerPruefstand.siegel(sb.toString()), "Siegel des Positivkorpus");
    }

    // ------------------------------------------------------------------ Echter Scanner (je Kategorie freigeschaltet)

    @Test
    void standard_aktiveKategorien_liefernGenauDieErwartetenFunde() {
        assertEquals(List.of(), verstoesse(ServerPruefstand.standard(), aktiveFaelle()),
                "Faelle mit abweichenden Funden (IDs)");
    }

    @Test
    void standard_aktiveKategorien_nurAusDerListeDerVierKategorien() {
        assertTrue(ServerPruefstand.KATEGORIEN.containsAll(ServerPruefstand.AKTIVE_KATEGORIEN));
    }

    // ------------------------------------------------------------------ Gegenproben

    private static Function<String, List<Finding>> orakel(List<Fall> faelle,
            UnaryOperator<List<Finding>> aenderung) {
        Map<String, List<Finding>> nachText = new LinkedHashMap<>();
        for (Fall f : faelle) {
            nachText.put(f.text(), f.erwarteteFunde());
        }
        return text -> aenderung.apply(nachText.getOrDefault(text, List.of()));
    }

    private static List<String> alleIds() {
        return ServerPositivKorpus.faelle().stream().map(Fall::id).toList();
    }

    @Test
    void gegenprobe_orakelMitDenErwartetenFunden_hatKeinenVerstoss() {
        List<Fall> faelle = ServerPositivKorpus.faelle();
        assertEquals(List.of(), verstoesse(orakel(faelle, funde -> funde), faelle));
    }

    @Test
    void gegenprobe_keinFund_undAllesIstFund_verletztJedenFall() {
        List<Fall> faelle = ServerPositivKorpus.faelle();
        assertEquals(alleIds(), verstoesse(text -> List.of(), faelle));
        assertEquals(alleIds(), verstoesse(text -> List.of(new Finding(ServerPositivKorpus.DBDIENST, text, 0,
                text.length(), 0.9, "odbc-dienst")), faelle));
    }

    private static Finding veraendert(Finding f, FindingType typ, int verschiebung, double konfidenz,
            String quelle) {
        String wert = verschiebung == 0 ? f.originalValue() : "x".repeat(f.end() - f.start());
        return new Finding(typ, wert, f.start() + verschiebung, f.end() + verschiebung, konfidenz, quelle);
    }

    private static void pruefeJedeAbweichung(String name, Function<Finding, Finding> aender) {
        List<Fall> faelle = ServerPositivKorpus.faelle();
        Function<String, List<Finding>> scan = orakel(faelle, funde -> {
            List<Finding> neu = new ArrayList<>();
            for (Finding f : funde) {
                neu.add(aender.apply(f));
            }
            return neu;
        });
        assertEquals(alleIds(), verstoesse(scan, faelle), name);
    }

    @Test
    void gegenprobe_falscherTypKonfidenzQuelleOderBereich_verletztJedenFall() {
        pruefeJedeAbweichung("falscher Typ", f -> veraendert(f, new FindingType("PFAD"), 0, f.confidence(),
                f.source()));
        pruefeJedeAbweichung("falsche Quelle", f -> veraendert(f, f.type(), 0, f.confidence(), "profil-wort"));
        pruefeJedeAbweichung("falsche Konfidenz", f -> veraendert(f, f.type(), 0, f.confidence() - 0.01,
                f.source()));
        pruefeJedeAbweichung("Bereich verschoben", f -> veraendert(f, f.type(), 1, f.confidence(), f.source()));
    }

    @Test
    void gegenprobe_einFundZuViel_oderEinFundZuWenig_verletztDieBetroffenenFaelle() {
        List<Fall> faelle = ServerPositivKorpus.faelle();
        Function<String, List<Finding>> zuViel = orakel(faelle, funde -> {
            List<Finding> neu = new ArrayList<>(funde);
            neu.add(new Finding(ServerPositivKorpus.HOST, "x", 100_000, 100_001, 0.9, "fqdn"));
            return neu;
        });
        assertEquals(alleIds(), verstoesse(zuViel, faelle));
        Function<String, List<Finding>> zuWenig = orakel(faelle, funde -> funde.subList(0, funde.size() - 1));
        assertEquals(alleIds(), verstoesse(zuWenig, faelle));
        List<String> mehrfach = faelle.stream().filter(f -> f.funde().size() >= 2).map(Fall::id).toList();
        assertTrue(mehrfach.size() >= 10, "zu wenige Mehrfachfaelle");
        Function<String, List<Finding>> ersterNur = orakel(faelle, funde -> funde.subList(0, 1));
        assertEquals(mehrfach, verstoesse(ersterNur, faelle));
    }

    @Test
    void gegenprobe_nurDerFundDiesesFeaturesZaehlt_andereFundeSindErlaubt() {
        List<Fall> faelle = ServerPositivKorpus.faelle();
        Function<String, List<Finding>> mitBestandsfund = orakel(faelle, funde -> {
            List<Finding> neu = new ArrayList<>(funde);
            neu.add(new Finding(FindingType.URL, "x", 100_000, 100_001, 0.9, "url"));
            return neu;
        });
        assertEquals(List.of(), verstoesse(mitBestandsfund, faelle));
    }
}
