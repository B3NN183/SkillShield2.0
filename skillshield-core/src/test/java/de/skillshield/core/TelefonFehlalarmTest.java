package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScannerStandTelefon;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Fehlalarm-Pruefstand fuer die Erkennung von Telefon-, Fax- und Mobilnummern (Plan telefonnummern-erkennung,
 * Kapitel 7.3, T-2; Anforderung AK-23). Er steht vor der Erkennerlogik und ist ab Abnahme von T-2 eingefroren (Plan
 * Kapitel 6.3): Ein Treffer aendert die Regel, nie den Korpus.
 *
 * <ul>
 * <li>Der Negativkorpus ({@code telefon/negativkorpus.txt}): mindestens 300 Saetze in neun Kategorien (a) bis (i) der
 * Anforderung (je mindestens 20 Saetze); er enthaelt alle Faelle aus AK-5 bis AK-9 und AK-11 bis AK-17, die nach der
 * Anforderung und dem Plan kein Fund sind. {@code standard()} liefert darauf 0 Funde dieses Features (Typ
 * {@code TELEFON} oder eine der drei Quellen).</li>
 * <li>Die Laufzeit-Grenzfaelle ({@link TelefonPruefstand#grenzfaelle()}): Saetze mit langen Ziffernfolgen, Nummern
 * anderer Laender und Zeichen ausserhalb von ASCII (AK-5, AK-11, AK-12, AK-15, AK-33, G-14, G-15), die nur zur
 * Laufzeit entstehen.</li>
 * <li>Zusaetzlich die unabhaengige Referenzlesung ({@link TelefonPruefstand#referenz(String)}): Sie findet im Korpus
 * und in den Grenzfaellen nichts; das prueft den Korpus gegen den Plan, ohne dass ein Erkenner existiert.</li>
 * <li>Gegenproben: Kuenstliche Funktionen (alles ist Fund, falscher Typ, falsche Quelle, naive Regeln) belegen, dass
 * der Pruefstand wirklich anschlaegt; die naiven Regeln liefern auf dem Korpus Treffer (Istwerte).</li>
 * <li>{@code SIEGEL_*}: die ersten acht Hexziffern des SHA-256 ueber Korpus und Grenzfaelle; eine Aenderung faellt
 * auf.</li>
 * </ul>
 * Meldungen nennen nur Kategorie, Index und Zahlen, nie einen Satz.
 */
class TelefonFehlalarmTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    /** Siegel der Datei {@code negativkorpus.txt} (LF-normalisiert, UTF-8). */
    static final String SIEGEL_NEGATIVKORPUS = "3c2fe50f";
    /** Siegel der Laufzeit-Grenzfaelle (SHA-256 ueber alle Saetze, getrennt durch das Zeichen 1). */
    // Nachgezogen durch die Hauptsitzung zu telefonnummern-erkennung T-3 (Aenderung von D-6): 18 Grenzfaelle mit
    // 0049 ohne Trenner ergaenzt (alt: 00c4c62f, 44 Faelle, 0 Funde von ALT)
    static final String SIEGEL_GRENZFAELLE = "31b0540c";

    /** Zahl der Saetze des Negativkorpus (Istwert). */
    static final int KORPUS_SAETZE_IST = 409;
    /** Zahl der Laufzeit-Grenzfaelle (Istwert). */
    static final int GRENZFAELLE_IST = 62;
    /** Saetze je Kategorie (Istwerte, in der Reihenfolge von {@link TelefonPruefstand#NEGATIV_KATEGORIEN}). */
    static final List<Integer> KATEGORIE_SAETZE_IST = List.of(43, 40, 42, 38, 39, 39, 77, 42, 49);

    /** Funde von {@code ALT} (alle Typen) auf Korpus und Grenzfaellen (Istwerte, Stand vor dem Feature). */
    static final int ALT_FUNDE_KORPUS_IST = 30;
    // Nachgezogen (T-3, Aenderung von D-6): die neuen Grenzfaelle mit KV-Wort und neun Ziffern liefern vier
    // Bestandsfunde von ALT (alt: 0); die Funde sind KV-Funde, keine des Features.
    static final int ALT_FUNDE_GRENZFAELLE_IST = 4;

    /** Treffer der naiven Gegenproben auf dem Korpus (Istwerte, Zahl der Saetze). */
    static final int GEGENPROBE_NAIV_ZIFFERN_IST = 159;
    static final int GEGENPROBE_NAIV_KONTEXT_IST = 75;

    // ------------------------------------------------------------------ Hilfen

    /** Ersetzt {ue} und {ae} durch die Umlaute (kein rohes Nicht-ASCII im Quelltext). */
    private static String u(String s) {
        return s.replace("{ue}", String.valueOf((char) 0xFC)).replace("{ae}", String.valueOf((char) 0xE4));
    }

    private static List<String> alleNegativTexte() {
        List<String> alle = new ArrayList<>(TelefonPruefstand.negativSaetze());
        alle.addAll(TelefonPruefstand.grenzfaelle());
        return alle;
    }

    private static Function<String, List<Finding>> immer(FindingType typ, String quelle) {
        return text -> List.of(new Finding(typ, text, 0, text.length(), 0.9, quelle));
    }

    // ------------------------------------------------------------------ Aufbau des Negativkorpus

    @Test
    void korpus_aufbau_mindestzahlenUndKategorien() {
        Map<String, List<String>> korpus = TelefonPruefstand.negativkorpus();
        List<String> alle = TelefonPruefstand.negativSaetze();
        assertTrue(alle.size() >= 300, "weniger als 300 Saetze: " + alle.size());
        assertEquals(TelefonPruefstand.NEGATIV_KATEGORIEN, List.copyOf(korpus.keySet()), "Kategorien in Reihenfolge");
        List<Integer> jeKategorie = new ArrayList<>();
        for (String kategorie : TelefonPruefstand.NEGATIV_KATEGORIEN) {
            int n = korpus.get(kategorie).size();
            assertTrue(n >= 20, "weniger als 20 Saetze in " + kategorie + ": " + n);
            jeKategorie.add(n);
        }
        assertAll(() -> assertEquals(KORPUS_SAETZE_IST, alle.size(), "Istwert der Satzzahl"),
                () -> assertEquals(KATEGORIE_SAETZE_IST, jeKategorie, "Istwerte je Kategorie"));
    }

    @Test
    void korpus_saetzeSindEinmalig_nichtLeer_ohneFuehrendenOderNachgestelltenLeerraum() {
        List<String> alle = TelefonPruefstand.negativSaetze();
        Set<String> einmalig = new LinkedHashSet<>(alle);
        assertEquals(alle.size(), einmalig.size(), "doppelte Saetze im Korpus");
        for (int i = 0; i < alle.size(); i++) {
            String satz = alle.get(i);
            assertFalse(satz.isBlank(), "leerer Satz, Index " + i);
            assertEquals(satz.stripLeading().length(), satz.length(), "fuehrender Leerraum, Index " + i);
            assertEquals(satz.stripTrailing().length(), satz.length(), "nachgestellter Leerraum, Index " + i);
        }
    }

    // ------------------------------------------------------------------ Die Faelle der Anforderung

    private static final Map<String, List<String>> AK_FAELLE = new LinkedHashMap<>();

    static {
        AK_FAELLE.put("AK-5", List.of("Tel. 12345", "Mobil 2026", "Telefon 123", "Fax 4"));
        AK_FAELLE.put("AK-6", List.of("Telefon:\n0123 456 789",
                "Name\tTelefon\tFax\nBeispiel\t0391 123-4567\t030 23125-123"));
        AK_FAELLE.put("AK-7", List.of("Tel. privat: 0123 456 789", "Tel. dienstlich 0123 456 789",
                "Telefon bitte 0123 456 789", "R{ue}ckruf bitte unter 0123 456 789", "Telefonanlage 0123 456 789",
                "Faxger{ae}t 0123 456 789", "Mobilit{ae}t 123456", "Handyvertrag 0123 456 789", "xTel. 0123 456 789",
                "Telefonie 123456"));
        AK_FAELLE.put("AK-8", List.of("Telefon nicht erreichbar", "Tel. erreichbar", "Fax defekt",
                "Mobil nicht verf{ue}gbar", "R{ue}ckruf erbeten", "Das Telefon klingelt nicht."));
        AK_FAELLE.put("AK-9", List.of("Durchwahl 12", "Durchwahl 1", "Durchwahl nicht bekannt", "Durchwahl\n4567",
                "intern 4567", "-4567", "App. 4567", "Nebenstellenanlage 4567"));
        AK_FAELLE.put("AK-11", List.of("+49", "+49 30", "+49 30 23", "0049", "0049 30 23"));
        AK_FAELLE.put("AK-13", List.of("x+49 30 23125123", "A0049 30 23125 123", "1+49 30 23125123",
                "ID-+49 30 23125123", "/+49 30 23125123", "\\0049 30 23125 123", "a@+49 30 23125123",
                "#+49 30 23125123", "0049abc", "+49 30 23125123abc", "+49 30 23125123_x"));
        AK_FAELLE.put("AK-14", List.of("+49 Tage", "+49%", "+49,90 EUR", "Diff +49 / -12", "+4,9", "+49.123.456",
                "+30 Tage", "Wert +12345"));
        AK_FAELLE.put("AK-15", List.of(SynthetischeTelefon.N1, SynthetischeTelefon.N2, "0123/456789",
                "(0123) 456789", "01234 567890"));
        AK_FAELLE.put("AK-16", List.of("Tel. 2026-02-12", "Telefon 12-02-2026", "Fax 12/02/2026", "Tel. 2026/02/12",
                "Tel. 12.02.2026", "Tel. 10:30", "Tel. 10:30:45", "Stand 2026-02-12 10:30"));
        AK_FAELLE.put("AK-17", List.of("Ticket #48213", "#48213", "CHG0012345", "INC0004711", "Version 4.2", "4.2.1",
                "v4.2.1-rc1", "1.2.3.4.5", "192.0.2.47", "Tel. 192.0.2.47", "2001:db8::1", "Port 1521", ":1521",
                "0x80070005", "Fehler 80070005", "HTTP 404", "SHA-256", "UTF-8", "TLS-1.2", "COVID-19", "512 MB",
                "1.024,50 EUR", "PLZ 39104", "IBAN DE00 3704 0044 0532 0130 00",
                "00494f2a-1b2c-4d3e-8f4a-5b6c7d8e9f00", "Windows-10"));
    }

    /**
     * Faelle der Anforderung, die nach dem Plan einen Fund haben und deshalb nicht im Negativkorpus stehen (sie stehen
     * im Positivkorpus): der Zeilenumbruch in der Nummer (AK-6, Plan G-15: der erste Teil mit sieben Ziffern ist ein
     * Fund; Entscheidung der Hauptsitzung). Die Nummer {@code +43 1 ...} hinter einem Kontextwort ist seit der
     * Planaenderung zu P-2 ebenfalls ein Fund (siehe {@link TelefonPositivKorpus}).
     */
    private static final List<String> AUSGENOMMEN = List.of("Tel. 0123 456\n789");

    @Test
    void korpus_enthaeltAlleFaelleDerAnforderung_dieKeinFundSind() {
        String alles = String.join(String.valueOf((char) 1), alleNegativTexte());
        int geprueft = 0;
        for (Map.Entry<String, List<String>> e : AK_FAELLE.entrySet()) {
            for (String fall : e.getValue()) {
                assertTrue(alles.contains(u(fall)),
                        "Fall fehlt: " + e.getKey() + ", Index " + e.getValue().indexOf(fall));
                geprueft++;
            }
        }
        assertEquals(93, geprueft, "Zahl der geprueften Faelle");
        assertEquals(1, AUSGENOMMEN.size());
        for (String ausnahme : AUSGENOMMEN) {
            assertFalse(alles.contains(ausnahme), "Ausgenommener Fall steht im Negativkorpus");
        }
    }

    @Test
    void grenzfaelle_enthaltenDieFremdenNummernUndLangeFolgen() {
        String alles = String.join(String.valueOf((char) 1), TelefonPruefstand.grenzfaelle());
        for (String nummer : SynthetischeTelefon.fremdeLaender()) {
            assertTrue(alles.contains(nummer), "Nummer eines anderen Landes fehlt (AK-12)");
        }
        assertTrue(alles.contains(SynthetischeTelefon.ziffern(18)), "18 Ziffern fehlen (AK-5)");
        assertTrue(alles.contains(SynthetischeTelefon.ohneTrenner()), "Ziffernfolge ohne Trenner fehlt (AK-15)");
        assertTrue(alles.contains(SynthetischeTelefon.PLUS49 + " " + SynthetischeTelefon.ziffern(14)),
                "14 Ziffern nach +49 fehlen (AK-11)");
    }

    // ------------------------------------------------------------------ Kein Fund: echter Scanner und ALT

    @Test
    void korpus_standard_keinFundDiesesFeatures() {
        assertEquals(List.of(), TelefonPruefstand.treffer(TelefonPruefstand.standard(),
                TelefonPruefstand.negativSaetze()), "Treffer im Negativkorpus (Indizes)");
    }

    @Test
    void grenzfaelle_standard_keinFundDiesesFeatures() {
        assertEquals(GRENZFAELLE_IST, TelefonPruefstand.grenzfaelle().size());
        assertEquals(List.of(), TelefonPruefstand.treffer(TelefonPruefstand.standard(),
                TelefonPruefstand.grenzfaelle()), "Treffer in den Grenzfaellen (Indizes)");
    }

    @Test
    void alt_korpusUndGrenzfaelle_keinFundDiesesFeatures_istwerte() {
        Function<String, List<Finding>> alt = TextScannerStandTelefon.ALT::scan;
        assertEquals(List.of(), TelefonPruefstand.treffer(alt, alleNegativTexte()));
        int korpus = 0;
        for (String satz : TelefonPruefstand.negativSaetze()) {
            korpus += alt.apply(satz).size();
        }
        int grenzfaelle = 0;
        for (String satz : TelefonPruefstand.grenzfaelle()) {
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
    void referenz_findetImNegativkorpusUndInDenGrenzfaellenNichts() {
        List<String> alle = alleNegativTexte();
        for (int i = 0; i < alle.size(); i++) {
            assertEquals(0, TelefonPruefstand.referenz(alle.get(i)).size(), "Referenz trifft, Index " + i);
        }
    }

    @Test
    void referenz_findetEineNummer_wennSieVorkommt_undDieAusnahmenSindEinFund() {
        String text = "Melder: Anna Beispielfrau, Tel. " + SynthetischeTelefon.N2 + ".";
        List<Finding> funde = TelefonPruefstand.referenz(text);
        assertEquals(1, funde.size());
        TelefonPruefstand.gleich(SynthetischeTelefon.N2, funde.get(0).originalValue(), "Referenz: Nummer");
        for (String ausnahme : AUSGENOMMEN) {
            assertEquals(1, TelefonPruefstand.referenz(ausnahme).size(), "Ausnahme ist ein Fund (G-15)");
        }
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_alleSindFund_trifftJedenSatz() {
        List<String> saetze = TelefonPruefstand.negativSaetze();
        assertEquals(saetze.size(), TelefonPruefstand.treffer(immer(TelefonPruefstand.TELEFON, "telefon-kontext"),
                saetze).size());
        assertEquals(saetze.size(), TelefonPruefstand.treffer(immer(TelefonPruefstand.TELEFON, "x"), saetze).size(),
                "Typ TELEFON genuegt");
        assertEquals(saetze.size(), TelefonPruefstand.treffer(immer(FindingType.IP, "telefon-landesvorwahl"),
                saetze).size(), "eine der drei Quellen genuegt");
    }

    @Test
    void gegenprobe_ohneFund_undFundOhneDieseMerkmale_trifftKeinenSatz() {
        List<String> saetze = TelefonPruefstand.negativSaetze();
        assertEquals(0, TelefonPruefstand.treffer(text -> List.of(), saetze).size());
        assertEquals(0, TelefonPruefstand.treffer(immer(FindingType.IP, "ipv4"), saetze).size(),
                "ein IPv4-Fund ist kein Fund dieses Features");
        assertEquals(0, TelefonPruefstand.treffer(immer(FindingType.URL, "url"), saetze).size());
    }

    @Test
    void gegenprobe_naiveRegeln_treffenDenKorpus_istwerte() {
        List<String> saetze = TelefonPruefstand.negativSaetze();
        assertAll(() -> assertEquals(GEGENPROBE_NAIV_ZIFFERN_IST,
                TelefonPruefstand.treffer(TelefonPruefstand::naivZiffern, saetze).size(),
                "Saetze mit Treffer der naiven Ziffernregel"),
                () -> assertEquals(GEGENPROBE_NAIV_KONTEXT_IST,
                        TelefonPruefstand.treffer(TelefonPruefstand::naivKontext, saetze).size(),
                        "Saetze mit Treffer der naiven Kontextregel"));
        assertTrue(GEGENPROBE_NAIV_ZIFFERN_IST >= 100, "die naive Ziffernregel muss den Korpus deutlich treffen");
        assertTrue(GEGENPROBE_NAIV_KONTEXT_IST >= 50, "die naive Kontextregel muss den Korpus deutlich treffen");
    }

    @Test
    void gegenprobe_naiveRegeln_findenEchteFunde_alsoPruefenSieWirklich() {
        String text = "Rueckruf Tel. " + SynthetischeTelefon.N2 + " und Fax " + SynthetischeTelefon.N1;
        assertEquals(2, TelefonPruefstand.naivZiffern(text).size());
        assertEquals(2, TelefonPruefstand.naivKontext(text).size());
    }

    @Test
    void gegenprobe_dieReferenzSchlaegtAn_wennKorpusSatzEineNummerHat() {
        // Ein Satz mit einer Nummer nach D-4 im Negativkorpus waere ein Treffer: die Referenz meldet ihn.
        List<String> saetze = new ArrayList<>(TelefonPruefstand.negativSaetze());
        saetze.add("Tel. " + SynthetischeTelefon.N2);
        List<Integer> treffer = TelefonPruefstand.treffer(TelefonPruefstand.orakel(), saetze);
        assertEquals(List.of(saetze.size() - 1), treffer);
        List<Integer> keine = TelefonPruefstand.treffer(TelefonPruefstand.orakel(),
                TelefonPruefstand.negativSaetze());
        assertEquals(List.of(), keine);
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_negativkorpusUndGrenzfaelle() {
        List<String> grenzfaelle = TelefonPruefstand.grenzfaelle();
        assertAll(() -> assertEquals(SIEGEL_NEGATIVKORPUS,
                TelefonPruefstand.siegel(TelefonPruefstand.korpusText("negativkorpus.txt")),
                "Siegel des Negativkorpus"),
                () -> assertEquals(SIEGEL_GRENZFAELLE,
                        TelefonPruefstand.siegelUeberTexte(grenzfaelle, grenzfaelle.size()),
                        "Siegel der Grenzfaelle"));
    }

    @Test
    void siegel_aenderungFaelltAuf() {
        String text = TelefonPruefstand.korpusText("negativkorpus.txt");
        assertFalse(TelefonPruefstand.siegel(text).equals(TelefonPruefstand.siegel(text + "x")));
    }
}
