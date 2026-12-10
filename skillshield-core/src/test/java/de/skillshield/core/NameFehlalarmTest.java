package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScannerStandName;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Fehlalarm-Pruefstand fuer die Erkennung von Personennamen (Plan personennamen-erkennung, Kapitel 7.3, T-2;
 * Anforderung AK-19). Er steht vor der Erkennerlogik und ist ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3): Ein
 * Treffer aendert die Regel, nie den Korpus.
 *
 * <ul>
 * <li>Der Negativkorpus ({@code name/negativkorpus.txt}): mindestens 400 Saetze in neun Kategorien (a) bis (i) der
 * Anforderung (je mindestens 25 Saetze); er enthaelt alle Negativbeispiele aus AK-3, AK-6 bis AK-8, AK-10 bis AK-13
 * und die Fast-Treffer (Wortteil, Zeilenumbruch, fehlender Doppelpunkt, Markdown, Rechtsform, nur Grossbuchstaben,
 * innerer Grossbuchstabe, Ziffer, Unterstrich). {@code standard()} liefert darauf 0 Funde dieses Features (eine der
 * fuenf Quellen).</li>
 * <li>Die Laufzeit-Grenzfaelle ({@link NamePruefstand#grenzfaelle()}): zerlegte Umlaute, Zeichen ausserhalb von
 * ASCII, sehr lange Woerter und Zeilenumbrueche am Ende, die nur zur Laufzeit entstehen.</li>
 * <li>Zusaetzlich die unabhaengige Referenzlesung ({@link NamePruefstand#referenz(String)}): Sie findet im Korpus und
 * in den Grenzfaellen nichts; das prueft den Korpus gegen den Plan, ohne dass ein Erkenner existiert.</li>
 * <li>Gegenproben: Kuenstliche Funktionen (alles ist Fund, falscher Typ, falsche Quelle, naive Regeln) belegen, dass
 * der Pruefstand wirklich anschlaegt; die naiven Regeln liefern auf dem Korpus Treffer (Istwerte).</li>
 * <li>{@code SIEGEL_*}: die ersten acht Hexziffern des SHA-256 ueber Korpus und Grenzfaelle; eine Aenderung faellt
 * auf.</li>
 * </ul>
 * Meldungen nennen nur Kategorie, Index und Zahlen, nie einen Satz.
 */
class NameFehlalarmTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    /** Siegel der Datei {@code negativkorpus.txt} (LF-normalisiert, UTF-8). */
    static final String SIEGEL_NEGATIVKORPUS = "b8bb1fb1";
    /** Siegel der Laufzeit-Grenzfaelle (SHA-256 ueber alle Saetze, getrennt durch das Zeichen 1). */
    static final String SIEGEL_GRENZFAELLE = "ee59c5e2";

    /** Zahl der Saetze des Negativkorpus (Istwert). */
    static final int KORPUS_SAETZE_IST = 531;
    /** Zahl der Laufzeit-Grenzfaelle (Istwert). */
    static final int GRENZFAELLE_IST = 35;
    /** Saetze je Kategorie (Istwerte, in der Reihenfolge von {@link NamePruefstand#NEGATIV_KATEGORIEN}). */
    static final List<Integer> KATEGORIE_SAETZE_IST = List.of(50, 78, 60, 83, 54, 56, 52, 44, 54);

    /** Funde von {@code ALT} (alle Typen) auf Korpus und Grenzfaellen (Istwerte, Stand vor dem Feature). */
    static final int ALT_FUNDE_KORPUS_IST = 13;
    static final int ALT_FUNDE_GRENZFAELLE_IST = 0;

    /** Treffer der naiven Gegenproben auf dem Korpus (Istwerte, Zahl der Saetze). */
    static final int GEGENPROBE_NAIV_AUSLOESER_IST = 149;
    static final int GEGENPROBE_NAIV_GROSS_IST = 498;

    // ------------------------------------------------------------------ Hilfen

    private static List<String> alleNegativTexte() {
        List<String> alle = new ArrayList<>(NamePruefstand.negativSaetze());
        alle.addAll(NamePruefstand.grenzfaelle());
        return alle;
    }

    private static Function<String, List<Finding>> immer(FindingType typ, String quelle) {
        return text -> List.of(new Finding(typ, text, 0, text.length(), 0.9, quelle));
    }

    // ------------------------------------------------------------------ Aufbau des Negativkorpus

    @Test
    void korpus_aufbau_mindestzahlenUndKategorien() {
        Map<String, List<String>> korpus = NamePruefstand.negativkorpus();
        List<String> alle = NamePruefstand.negativSaetze();
        assertTrue(alle.size() >= 400, "weniger als 400 Saetze: " + alle.size());
        assertEquals(NamePruefstand.NEGATIV_KATEGORIEN, List.copyOf(korpus.keySet()), "Kategorien in Reihenfolge");
        List<Integer> jeKategorie = new ArrayList<>();
        for (String kategorie : NamePruefstand.NEGATIV_KATEGORIEN) {
            int n = korpus.get(kategorie).size();
            assertTrue(n >= 25, "weniger als 25 Saetze in " + kategorie + ": " + n);
            jeKategorie.add(n);
        }
        assertAll(() -> assertEquals(KORPUS_SAETZE_IST, alle.size(), "Istwert der Satzzahl"),
                () -> assertEquals(KATEGORIE_SAETZE_IST, jeKategorie, "Istwerte je Kategorie"));
    }

    @Test
    void korpus_saetzeSindEinmalig_nichtLeer_ohneFuehrendenOderNachgestelltenLeerraum() {
        List<String> alle = NamePruefstand.negativSaetze();
        Set<String> einmalig = new LinkedHashSet<>(alle);
        assertEquals(alle.size(), einmalig.size(), "doppelte Saetze im Korpus");
        for (int i = 0; i < alle.size(); i++) {
            String satz = alle.get(i);
            assertFalse(satz.isBlank(), "leerer Satz, Index " + i);
            assertEquals(satz.stripLeading().length(), satz.length(), "fuehrender Leerraum, Index " + i);
            assertEquals(satz.stripTrailing().length(), satz.length(), "nachgestellter Leerraum, Index " + i);
        }
    }

    @Test
    void korpus_keineMarkierungenUndKeinPlatzhalterAusserDemGewollten() {
        for (String satz : NamePruefstand.negativSaetze()) {
            assertFalse(satz.contains("{{") || satz.contains("}}"), "Markierung im Negativkorpus");
        }
    }

    // ------------------------------------------------------------------ Die Faelle der Anforderung

    private static final Map<String, List<String>> AK_FAELLE = new LinkedHashMap<>();

    static {
        AK_FAELLE.put("AK-3", List.of("Herr der Ringe", "Frau und Herr", "Herr Administrator", "Frau Doktor",
                "Herr Kollege", "Herr 4711", "Herr tkrueger", "Herr BEISPIELMANN", "Herr ArvisPro",
                "Herr Beispielmann_2", "Herr Beispielmann@kv-beispiel.example", "Herr Beispielmann.pdf",
                "Dr. Web meldet einen Fund", "Fr. 12.02.2026", "Fr. 10:30", "Prof. Dr.", "Herr\nBeispielmann",
                "Herrmann Beispielmann", "Herrschaft Zugriff", "Frauenhofer", "xHerr Beispielmann",
                "Kollegen Zugriff gew{ae}hren"));
        AK_FAELLE.put("AK-6", List.of("Beispielfrau, Anna", "Export, Import", "Windows, Linux"));
        AK_FAELLE.put("AK-7", List.of("Melder: unbekannt", "Melder: 4711", "Melder: INC0004711", "Melder: tkrueger",
                "Melder: System", "Melder: Monitoring", "Melder: Nagios", "Bearbeiter: Helpdesk",
                "Ersteller: Support-Team", "Ansprechpartner: Firma Beispielmann GmbH", "Melder: Beispielmann GmbH",
                "Melder: Version 4.2", "Melder: Ticket #48213", "Melder\nAnna Beispielfrau",
                "Melder war Anna Beispielfrau", "Melder Anna Beispielfrau", "Melderliste: Anna Beispielfrau",
                "Melder-Konto: Anna Beispielfrau", "Betroffen: Anna Beispielfrau", "Kontakt: Anna Beispielfrau",
                "**Melder:** Anna Beispielfrau", "Melder: KVBSP\\abeispiel"));
        AK_FAELLE.put("AK-8", List.of("erstellt von Hand", "erstellt von Skript", "gemeldet von Nagios",
                "gemeldet von Kunden", "bearbeitet von Dritten", "bearbeitet von Support", "erstellt von System",
                "bearbeitet von 2 Personen", "i. A. gilt", "im Auftrag der Gesch{ae}ftsf{ue}hrung",
                "Das Ticket wurde gemeldet von", "gemeldet von\nAnna Beispielfrau", "Zugangsdaten erstellt vonAnna"));
        AK_FAELLE.put("AK-10", List.of("Ihr Helpdesk", "Support-Team", "IT-Betrieb",
                "Anna Beispielfrau, IT-Betrieb", "Anna Beispielfrau 4711", "Dein Beispielmann",
                "Viele Gr{ue}{ss}e\nAnna Beispielfrau Probestein Demoberg", "Viele Gr{ue}{ss}e\n\n\nAnna Beispielfrau",
                "Viele Gr{ue}{ss}e aus dem Rechenzentrum", "Viele Gr{ue}{ss}e an alle",
                "Danke und viele Gr{ue}{ss}e\nTel. " + SynthetischeTelefon.N2,
                "Ich schicke Viele Gr{ue}{ss}e Anna"));
        AK_FAELLE.put("AK-11", List.of("Hallo zusammen,", "Hallo Team,", "Hallo Kollegen,", "Hallo Helpdesk,",
                "Liebe" + " Gr" + (char) 0xFC + (char) 0xDF + "e,", "Hallo Welt", "Hallo Anna", "Hallo Server,",
                "Wir sagen Hallo Anna,"));
        AK_FAELLE.put("AK-12", List.of("Anna Beispielfrau hat sich ausgesperrt.", "Beispielfrau, Anna",
                "Die Datei von Anna Beispielfrau fehlt.", "Berta Muster, geboren am 14.03.1958, Diagnose J45.0.",
                "Kollegen Beispielmann"));
        AK_FAELLE.put("AK-13", List.of("Ticket #48213 " + (char) 0x2013 + " Berechtigungsfehler Abrechnungsexport",
                "Seit dem Update auf Version 4.2 von ArvisPro kann der Export nicht mehr geschrieben werden",
                "Siehe auch Change CHG0012345", "Windows Server 2022", "Microsoft Teams", "Exchange Online",
                "Dienst neu gestartet", "L{oe}sung: Gruppe GG-ABR-Export-Schreiben erg{ae}nzt",
                "Doku: https://wiki.kvbsp.local/display/IT/Abrechnungsexport"));
    }

    @Test
    void korpus_enthaeltAlleFaelleDerAnforderung_dieKeinFundSind() {
        String alles = String.join(String.valueOf((char) 1), alleNegativTexte());
        int geprueft = 0;
        for (Map.Entry<String, List<String>> e : AK_FAELLE.entrySet()) {
            for (String fall : e.getValue()) {
                assertTrue(alles.contains(NamePruefstand.u(fall)),
                        "Fall fehlt: " + e.getKey() + ", Index " + e.getValue().indexOf(fall));
                geprueft++;
            }
        }
        assertEquals(95, geprueft, "Zahl der geprueften Faelle");
    }

    @Test
    void korpus_enthaeltDieFastTreffer_jedeArtMindestensEinmal() {
        String alles = String.join(String.valueOf((char) 1), NamePruefstand.negativSaetze());
        List<String> arten = List.of("xHerr Beispielmann", "Herrmann", "Melder\nAnna", "Melder Anna Beispielfrau",
                "**Melder:**", "Beispielmann GmbH", "Herr BEISPIELMANN", "Herr ArvisPro", "Herr Anna2",
                "Herr Beispielmann_2", "Herr 4711", "Herr\nBeispielmann", "Hallo Anna" + (char) 1);
        for (String art : arten) {
            assertTrue(alles.contains(art), "Fast-Treffer fehlt, Index " + arten.indexOf(art));
        }
    }

    @Test
    void grenzfaelle_enthaltenZerlegteUmlauteUndLangeWoerter() {
        List<String> faelle = NamePruefstand.grenzfaelle();
        String zerlegt = java.text.Normalizer.normalize(SynthetischeNamen.PRUEFSTEIN,
                java.text.Normalizer.Form.NFD);
        assertTrue(faelle.stream().anyMatch(s -> s.contains(zerlegt)), "zerlegter Umlaut fehlt (G-6)");
        assertTrue(faelle.stream().anyMatch(s -> s.contains("B" + "e".repeat(30))), "31 Zeichen fehlen (D-8)");
        assertTrue(faelle.stream().anyMatch(s -> s.contains("\r\n")), "CR LF fehlt");
    }

    // ------------------------------------------------------------------ Kein Fund: echter Scanner und ALT

    @Test
    void korpus_standard_keinFundDiesesFeatures() {
        assertEquals(List.of(), NamePruefstand.treffer(NamePruefstand.standard(), NamePruefstand.negativSaetze()),
                "Treffer im Negativkorpus (Indizes)");
    }

    @Test
    void grenzfaelle_standard_keinFundDiesesFeatures() {
        assertEquals(GRENZFAELLE_IST, NamePruefstand.grenzfaelle().size());
        assertEquals(List.of(), NamePruefstand.treffer(NamePruefstand.standard(), NamePruefstand.grenzfaelle()),
                "Treffer in den Grenzfaellen (Indizes)");
    }

    @Test
    void alt_korpusUndGrenzfaelle_keinFundDiesesFeatures_istwerte() {
        Function<String, List<Finding>> alt = TextScannerStandName.ALT::scan;
        assertEquals(List.of(), NamePruefstand.treffer(alt, alleNegativTexte()));
        int korpus = 0;
        for (String satz : NamePruefstand.negativSaetze()) {
            korpus += alt.apply(satz).size();
        }
        int grenzfaelle = 0;
        for (String satz : NamePruefstand.grenzfaelle()) {
            grenzfaelle += alt.apply(satz).size();
        }
        int korpusIst = korpus;
        int grenzfaelleIst = grenzfaelle;
        assertAll(() -> assertEquals(ALT_FUNDE_KORPUS_IST, korpusIst, "Funde von ALT im Negativkorpus (alle Typen)"),
                () -> assertEquals(ALT_FUNDE_GRENZFAELLE_IST, grenzfaelleIst,
                        "Funde von ALT in den Grenzfaellen (alle Typen)"));
    }

    // ------------------------------------------------------------------ Referenz: der Korpus gegen den Plan

    @Test
    void referenz_findetImNegativkorpusUndInDenGrenzfaellenNichts_auchMitEngererForm() {
        List<String> alle = alleNegativTexte();
        for (int i = 0; i < alle.size(); i++) {
            assertEquals(0, NamePruefstand.referenz(alle.get(i)).size(), "Referenz trifft, Index " + i);
            assertEquals(0, NamePruefstand.referenz(alle.get(i), true).size(), "Referenz (E-2) trifft, Index " + i);
        }
    }

    @Test
    void referenz_findetEinenNamen_wennErVorkommt() {
        String text = "Melder: " + SynthetischeNamen.ANNA_BEISPIELFRAU + ", Tel. " + SynthetischeTelefon.N2 + ".";
        List<Finding> funde = NamePruefstand.referenz(text);
        assertEquals(1, funde.size());
        NamePruefstand.gleich(SynthetischeNamen.ANNA_BEISPIELFRAU, funde.get(0).originalValue(), "Referenz: Name");
        assertEquals(NamePruefstand.Q_ROLLE, funde.get(0).source());
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_alleSindFund_trifftJedenSatz() {
        List<String> saetze = NamePruefstand.negativSaetze();
        for (String quelle : NamePruefstand.QUELLEN) {
            assertEquals(saetze.size(), NamePruefstand.treffer(immer(NamePruefstand.NAME, quelle), saetze).size(),
                    "jede der fuenf Quellen genuegt");
        }
    }

    @Test
    void gegenprobe_ohneFund_undFundOhneDieseMerkmale_trifftKeinenSatz() {
        List<String> saetze = NamePruefstand.negativSaetze();
        assertEquals(0, NamePruefstand.treffer(text -> List.of(), saetze).size());
        assertEquals(0, NamePruefstand.treffer(immer(FindingType.IP, "ipv4"), saetze).size(),
                "ein IPv4-Fund ist kein Fund dieses Features");
        assertEquals(0, NamePruefstand.treffer(immer(NamePruefstand.NAME, "profil-wort"), saetze).size(),
                "ein Profil-Fund vom Typ NAME zaehlt nicht (Plan 1.1)");
        assertEquals(0, NamePruefstand.treffer(immer(FindingType.URL, "url"), saetze).size());
    }

    @Test
    void gegenprobe_naiveRegeln_treffenDenKorpus_istwerte() {
        List<String> saetze = NamePruefstand.negativSaetze();
        int ausloeser = NamePruefstand.treffer(NamePruefstand::naivAusloeser, saetze).size();
        int gross = NamePruefstand.treffer(NamePruefstand::naivGross, saetze).size();
        assertAll(() -> assertEquals(GEGENPROBE_NAIV_AUSLOESER_IST, ausloeser,
                "Saetze mit Treffer der naiven Ausloeserregel"),
                () -> assertEquals(GEGENPROBE_NAIV_GROSS_IST, gross,
                        "Saetze mit Treffer der naiven Grossschreibungsregel"));
        assertTrue(ausloeser >= 100, "die naive Ausloeserregel muss den Korpus deutlich treffen");
        assertTrue(gross >= 200, "die naive Grossschreibungsregel muss den Korpus deutlich treffen");
    }

    @Test
    void gegenprobe_naiveRegeln_findenEchteFunde_alsoPruefenSieWirklich() {
        String text = "Melder: " + SynthetischeNamen.ANNA_BEISPIELFRAU + " und Herr " + SynthetischeNamen.TESTMANN;
        assertEquals(2, NamePruefstand.naivAusloeser(text).size());
        assertTrue(NamePruefstand.naivGross(text).size() >= 2);
    }

    @Test
    void gegenprobe_dieReferenzSchlaegtAn_wennKorpusSatzEinenNamenHat() {
        List<String> saetze = new ArrayList<>(NamePruefstand.negativSaetze());
        saetze.add("Melder: " + SynthetischeNamen.ANNA_BEISPIELFRAU);
        assertEquals(List.of(saetze.size() - 1), NamePruefstand.treffer(NamePruefstand.orakel(), saetze));
        assertEquals(List.of(), NamePruefstand.treffer(NamePruefstand.orakel(), NamePruefstand.negativSaetze()));
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_negativkorpusUndGrenzfaelle() {
        List<String> grenzfaelle = NamePruefstand.grenzfaelle();
        assertAll(() -> assertEquals(SIEGEL_NEGATIVKORPUS,
                NamePruefstand.siegel(NamePruefstand.korpusText("negativkorpus.txt")), "Siegel des Negativkorpus"),
                () -> assertEquals(SIEGEL_GRENZFAELLE,
                        NamePruefstand.siegelUeberTexte(grenzfaelle, grenzfaelle.size()), "Siegel der Grenzfaelle"));
    }

    @Test
    void siegel_aenderungFaelltAuf() {
        String text = NamePruefstand.korpusText("negativkorpus.txt");
        assertFalse(NamePruefstand.siegel(text).equals(NamePruefstand.siegel(text + "x")));
    }
}
