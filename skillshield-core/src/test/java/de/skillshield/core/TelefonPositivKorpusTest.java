package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.TelefonPositivKorpus.Erwartung;
import de.skillshield.core.TelefonPositivKorpus.Fall;
import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.NameStand;
import de.skillshield.core.recognizer.TelefonStand;
import de.skillshield.core.recognizer.TextScannerStandTelefon;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand des Positivkorpus (Plan telefonnummern-erkennung, Kapitel 7.3, T-2; Anforderung AK-25): mindestens 60
 * Faelle in den Kategorien {@code KONTEXT}, {@code DURCHWAHL} und {@code LANDESVORWAHL} mit den erwarteten Funden
 * (Typ, Bereich, Konfidenz, Stufe, Quelle). Jeder Test laeuft gegen eine Scanfunktion
 * {@code Function<String, List<Finding>>}:
 * <ul>
 * <li>gegen {@code standard()} nur fuer die Kategorien in {@link TelefonPruefstand#AKTIVE_KATEGORIEN} (Stand T-3:
 * nur LANDESVORWAHL; KONTEXT und DURCHWAHL folgen mit T-4), erwartet wird dort {@code ALT} und dazu genau die Funde des
 * Korpus;</li>
 * <li>gegen die Referenzlesung ({@link TelefonPruefstand#referenz(String)}) fuer alle Kategorien (sie ist die Attrappe
 * eines richtigen Erkenners und beweist, dass der Korpus zu den Regeln des Plans passt);</li>
 * <li>Gegenproben: keine Funde, alles ist Fund, falscher Bereich, falsche Quelle, falsche Konfidenz, falscher Typ und
 * fehlender zweiter Fund schlagen an.</li>
 * </ul>
 * Meldungen nennen nur Fall-ID und Zahlen, nie einen Text. Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3).
 */
class TelefonPositivKorpusTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    // Nachgezogen durch die Hauptsitzung zu telefonnummern-erkennung T-3 (Aenderung von D-6): zwei Faelle mit 0049
    // und Trenner ergaenzt (alt: 7062abea, 151 Faelle, 161 Funde, Kategorien 107/18/26)
    // (Durchlauf 2: ein KONTEXT-Fall mit 0049 ohne Trenner ergaenzt; vorher 39f3c202, 153 Faelle, 163 Funde)
    static final String SIEGEL_POSITIVKORPUS = "c0e877c4";

    /** Zahl der Faelle und der erwarteten Funde (Istwerte). */
    static final int FAELLE_IST = 154;
    static final int FUNDE_IST = 164;

    /** Faelle je Kategorie in der Reihenfolge KONTEXT, DURCHWAHL, LANDESVORWAHL (Istwerte). */
    static final List<Integer> FAELLE_JE_KATEGORIE_IST = List.of(108, 18, 28);

    /** Funde von {@code ALT} (alle Typen) auf allen Faellen (Istwert, Stand vor dem Feature). */
    static final int ALT_FUNDE_IST = 0;

    // ------------------------------------------------------------------ Hilfen

    private static List<Fall> faelle(String kategorie) {
        return TelefonPositivKorpus.faelle().stream().filter(f -> f.kategorie().equals(kategorie)).toList();
    }

    private static List<Fall> aktiveFaelle() {
        return TelefonPositivKorpus.faelle().stream()
                .filter(f -> TelefonPruefstand.AKTIVE_KATEGORIEN.contains(f.kategorie())).toList();
    }

    private static boolean gleichesFeld(Finding a, Finding b) {
        return a.type().equals(b.type()) && a.start() == b.start() && a.end() == b.end()
                && a.originalValue().equals(b.originalValue()) && a.confidence() == b.confidence()
                && a.source().equals(b.source());
    }

    /**
     * Die IDs der Faelle, in denen die Funde dieses Features der Scanfunktion nicht genau die erwarteten sind
     * (Typ, Bereich, Originalwert, Konfidenz, Stufe, Quelle); mit {@code alt} zusaetzlich: alle uebrigen Funde sind
     * genau die von {@code ALT}.
     */
    static List<String> abweichungen(List<Fall> faelle, Function<String, List<Finding>> scan,
            Function<String, List<Finding>> alt) {
        List<String> ids = new ArrayList<>();
        for (Fall fall : faelle) {
            List<Finding> funde = scan.apply(fall.text());
            List<Finding> telefon = TelefonPruefstand.telefonFunde(funde);
            List<Finding> erwartet = fall.erwarteteFunde();
            boolean ok = telefon.size() == erwartet.size();
            for (int i = 0; ok && i < erwartet.size(); i++) {
                ok = gleichesFeld(erwartet.get(i), telefon.get(i))
                        && ConfidenceLevel.of(telefon.get(i).confidence()) == fall.funde().get(i).stufe();
            }
            if (ok && alt != null) {
                List<Finding> rest = new ArrayList<>(funde);
                rest.removeAll(telefon);
                ok = rest.equals(alt.apply(fall.text()));
            }
            if (!ok) {
                ids.add(fall.id());
            }
        }
        return ids;
    }

    private static Function<String, List<Finding>> verschoben(int delta) {
        return text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : TelefonPruefstand.referenz(text)) {
                int s = Math.max(0, f.start() + delta);
                liste.add(new Finding(f.type(), text.substring(s, f.end()), s, f.end(), f.confidence(),
                        f.source()));
            }
            return liste;
        };
    }

    private static Function<String, List<Finding>> mitQuelle(String quelle, double konfidenz) {
        return text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : TelefonPruefstand.referenz(text)) {
                liste.add(new Finding(f.type(), f.originalValue(), f.start(), f.end(), konfidenz, quelle));
            }
            return liste;
        };
    }

    // ------------------------------------------------------------------ Aufbau

    @Test
    void korpus_aufbau_mindestzahlenUndKategorien() {
        List<Fall> alle = TelefonPositivKorpus.faelle();
        assertTrue(alle.size() >= 60, "weniger als 60 Faelle: " + alle.size());
        int funde = alle.stream().mapToInt(f -> f.funde().size()).sum();
        List<Integer> jeKategorie = new ArrayList<>();
        for (String kategorie : TelefonPruefstand.KATEGORIEN) {
            jeKategorie.add(faelle(kategorie).size());
            assertTrue(faelle(kategorie).size() >= 10, "weniger als 10 Faelle in " + kategorie);
        }
        assertAll(() -> assertEquals(FAELLE_IST, alle.size(), "Istwert der Fallzahl"),
                () -> assertEquals(FUNDE_IST, funde, "Istwert der erwarteten Funde"),
                () -> assertEquals(FAELLE_JE_KATEGORIE_IST, jeKategorie, "Istwerte je Kategorie"));
    }

    @Test
    void korpus_idsEinmalig_texteEinmalig_erwartungenGueltig() {
        List<Fall> alle = TelefonPositivKorpus.faelle();
        Set<String> ids = new HashSet<>();
        Set<String> texte = new HashSet<>();
        for (Fall f : alle) {
            assertTrue(ids.add(f.id()), "doppelte ID");
            assertTrue(texte.add(f.text()), "doppelter Text, " + f.id());
            assertTrue(TelefonPruefstand.KATEGORIEN.contains(f.kategorie()), "unbekannte Kategorie, " + f.id());
            assertFalse(f.funde().isEmpty(), "Fall ohne erwarteten Fund, " + f.id());
            int davor = 0;
            for (Erwartung e : f.funde()) {
                assertTrue(e.start() >= davor && e.start() < e.end() && e.end() <= f.text().length(),
                        "Bereich ungueltig, " + f.id());
                davor = e.end();
                boolean durchwahl = e.quelle().equals(TelefonPruefstand.Q_DURCHWAHL);
                assertEquals(durchwahl ? ConfidenceLevel.WAHRSCHEINLICH : ConfidenceLevel.SICHER, e.stufe(),
                        "Stufe, " + f.id());
                assertEquals(durchwahl ? 0.85 : 0.90, e.konfidenz(), "Konfidenz, " + f.id());
            }
        }
    }

    @Test
    void korpus_jederFallHatDieQuelleSeinerKategorie() {
        for (Fall f : faelle(TelefonPruefstand.LANDESVORWAHL)) {
            for (Erwartung e : f.funde()) {
                assertEquals(TelefonPruefstand.Q_LANDESVORWAHL, e.quelle(), "Quelle, " + f.id());
            }
        }
        for (Fall f : faelle(TelefonPruefstand.KONTEXT)) {
            for (Erwartung e : f.funde()) {
                assertEquals(TelefonPruefstand.Q_KONTEXT, e.quelle(), "Quelle, " + f.id());
            }
        }
        for (Fall f : faelle(TelefonPruefstand.DURCHWAHL)) {
            assertTrue(f.funde().stream().anyMatch(e -> e.quelle().equals(TelefonPruefstand.Q_DURCHWAHL)),
                    "kein Durchwahl-Fund, " + f.id());
        }
    }

    // ------------------------------------------------------------------ Abdeckung (AK-25)

    private static String alleTexte() {
        StringBuilder sb = new StringBuilder();
        for (Fall f : TelefonPositivKorpus.faelle()) {
            sb.append(f.text()).append((char) 1);
        }
        return sb.toString();
    }

    @Test
    void abdeckung_jedesKontextwortDerListenD4UndD5_steht_imKorpus() {
        String alles = alleTexte().toLowerCase(Locale.ROOT);
        List<String> woerter = new ArrayList<>(TelefonPruefstand.KONTEXT_D4);
        woerter.addAll(TelefonPruefstand.KONTEXT_D5);
        assertEquals(32, woerter.size(), "29 Eintraege D-4 (27 plus Nachtrag) und 3 Eintraege D-5");
        for (int i = 0; i < woerter.size(); i++) {
            assertTrue(alles.contains(woerter.get(i)), "Kontextwort fehlt im Positivkorpus, Index " + i);
        }
    }

    @Test
    void abdeckung_formenSatzzeichenSchreibweisenUndMehrfachfunde() {
        String alles = alleTexte();
        List<String> pflicht = List.of("TEL.", "tel ", "Tel.-Nr.", "Tel./Fax", "Telefon = ", "Telefon\t", "Tel:",
                "Fax =", "(0)", "(0123)", "+49", "0049", "+43", "+1 ", "\"", "(Tel.", "\n", "\r\n", " / ", " - ");
        for (int i = 0; i < pflicht.size(); i++) {
            assertTrue(alles.contains(pflicht.get(i)), "Form fehlt im Positivkorpus, Index " + i);
        }
        assertTrue(TelefonPositivKorpus.faelle().stream().anyMatch(f -> f.funde().size() >= 2),
                "kein Fall mit mehreren Funden");
        assertTrue(TelefonPositivKorpus.faelle().stream()
                .anyMatch(f -> f.funde().size() >= 2 && f.text().contains("\n")), "kein Zeilenumbruch zwischen Funden");
        Set<String> quellen = new HashSet<>();
        TelefonPositivKorpus.faelle().forEach(f -> f.funde().forEach(e -> quellen.add(e.quelle())));
        assertEquals(3, quellen.size(), "alle drei Quellen");
    }

    @Test
    void abdeckung_alleLaengenGrenzen_sechsUndSiebzehnZiffern_fuenfNachLandesvorwahl() {
        int kleinsteKontext = Integer.MAX_VALUE;
        int groessteKontext = 0;
        int kleinsteLand = Integer.MAX_VALUE;
        for (Fall f : TelefonPositivKorpus.faelle()) {
            for (Erwartung e : f.funde()) {
                String wert = f.text().substring(e.start(), e.end());
                int z = TelefonPruefstand.lese(wert, 0).ziffern();
                if (e.quelle().equals(TelefonPruefstand.Q_KONTEXT)) {
                    kleinsteKontext = Math.min(kleinsteKontext, z);
                    groessteKontext = Math.max(groessteKontext, z);
                } else if (e.quelle().equals(TelefonPruefstand.Q_LANDESVORWAHL)) {
                    kleinsteLand = Math.min(kleinsteLand, z - (wert.startsWith("+") ? 2 : 4));
                }
            }
        }
        assertEquals(6, kleinsteKontext, "kleinste Ziffernzahl hinter einem D-4-Wort");
        assertEquals(17, groessteKontext, "groesste Ziffernzahl hinter einem D-4-Wort");
        assertEquals(5, kleinsteLand, "kleinste Ziffernzahl nach der Landesvorwahl");
    }

    // ------------------------------------------------------------------ Referenz: der Korpus gegen den Plan

    @Test
    void referenz_liefertAufJedemFallGenauDieErwarteteFundliste() {
        assertEquals(List.of(), abweichungen(TelefonPositivKorpus.faelle(), TelefonPruefstand.orakel(), null),
                "Faelle, in denen die Referenzlesung abweicht");
    }

    @Test
    void referenz_findetNurDieErwartetenFundeUndLieferUeberlappungsfreieSortierteListen() {
        for (Fall f : TelefonPositivKorpus.faelle()) {
            List<Finding> funde = TelefonPruefstand.referenz(f.text());
            assertEquals(f.funde().size(), funde.size(), "Zahl der Funde, " + f.id());
            for (int i = 1; i < funde.size(); i++) {
                assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "Ueberlappung, " + f.id());
            }
            for (Finding x : funde) {
                assertEquals(x.originalValue(), f.text().substring(x.start(), x.end()), "Teilstring, " + f.id());
                assertEquals(Math.max(0, f.text().lastIndexOf(x.originalValue(), x.start())), x.start(),
                        "Lage, " + f.id());
            }
        }
    }

    // ------------------------------------------------------------------ ALT: kein Fall liegt auf einem Bestandsfund

    @Test
    void alt_keinFallLiegtAufEinerPositionDesBestands_istwert() {
        int altFunde = 0;
        for (Fall f : TelefonPositivKorpus.faelle()) {
            List<Finding> alt = TextScannerStandTelefon.ALT.scan(f.text());
            altFunde += alt.size();
            for (Finding a : alt) {
                for (Erwartung e : f.funde()) {
                    assertTrue(a.end() <= e.start() || a.start() >= e.end(), "ALT ueberlappt die Nummer, " + f.id());
                }
            }
        }
        assertEquals(ALT_FUNDE_IST, altFunde, "Funde von ALT auf den Faellen (alle Typen)");
    }

    // ------------------------------------------------------------------ Scanner: freigeschaltete Kategorien

    @Test
    void standard_aktiveKategorien_liefernGenauDieErwartetenFunde() {
        // Stand T-3: AKTIVE_KATEGORIEN enthaelt nur LANDESVORWAHL, die Pruefung gilt nur fuer deren Faelle; sie wird je
        // Task mit der Freischaltung einer Kategorie scharf (T-3 LANDESVORWAHL, T-4 KONTEXT und DURCHWAHL).
        // Umgestellt durch personennamen-erkennung T-3 (Regel 1, Plan 6.4): alt: Scanfunktion
        // TelefonPruefstand.standard(); neu: dieselbe Funktion ohne die Funde der fuenf Quellen des Features. Gemessen:
        // ohne Filter schlaegt der Test an (Faelle K083 und D126, je ein Fund hinter "Herr"); Erwartungen unveraendert.
        assertEquals(List.of(), abweichungen(aktiveFaelle(), NameStand.ohneNamenFunde(TelefonPruefstand.standard()),
                TextScannerStandTelefon.ALT::scan), "Faelle mit abweichenden Funden (aktive Kategorien)");
    }

    @Test
    void standard_nurBekannteKategorienSindFreigeschaltet() {
        assertTrue(TelefonPruefstand.KATEGORIEN.containsAll(TelefonPruefstand.AKTIVE_KATEGORIEN));
    }

    @Test
    void standard_ohneErkenner_schlaegtDiePruefungAn_deshalbIstSieAbgeschaltet() {
        // Der Scanner vor dem Feature (ALT) hat keinen Telefon-Erkenner: Jeder Fall weicht ab. Das belegt, dass die
        // Pruefung oben nicht trivial besteht, sondern nur abgeschaltet ist, solange keine Kategorie freigegeben ist.
        List<Fall> alle = TelefonPositivKorpus.faelle();
        assertEquals(alle.size(), abweichungen(alle, TextScannerStandTelefon.ALT::scan, null).size());
    }

    // ------------------------------------------------------------------ Waechter der Freischaltung

    private static String kategorieDerQuelle(Finding f) {
        switch (f.source()) {
            case TelefonPruefstand.Q_KONTEXT:
                return TelefonPruefstand.KONTEXT;
            case TelefonPruefstand.Q_DURCHWAHL:
                return TelefonPruefstand.DURCHWAHL;
            default:
                return TelefonPruefstand.LANDESVORWAHL;
        }
    }

    /**
     * Zahl der Texte (Positivfaelle und je {@code probe} Texte der drei Positiv-Generatoren), in denen die Scanfunktion
     * einen Fund dieses Features (Quellen aus {@code TelefonStand#QUELLEN}) in einer Kategorie liefert, die nicht in
     * {@code aktiv} steht. Der Waechter verhindert, dass eine Kategorie ihren Erkenner schon hat, aber nicht
     * freigeschaltet ist (dann prueften die Treffer-Pruefungen nichts).
     */
    static int nichtFreigeschalteteFunde(Function<String, List<Finding>> scan, Set<String> aktiv, int probe) {
        List<String> texte = new ArrayList<>();
        TelefonPositivKorpus.faelle().forEach(f -> texte.add(f.text()));
        for (TelefonPositivGenerator.Lauf lauf : List.of(
                TelefonPositivGenerator.kontext(TelefonPositivGenerator.SEED_KONTEXT, probe),
                TelefonPositivGenerator.landesvorwahl(TelefonPositivGenerator.SEED_LANDESVORWAHL, probe),
                TelefonPositivGenerator.durchwahl(TelefonPositivGenerator.SEED_DURCHWAHL, probe))) {
            lauf.texte().forEach(t -> texte.add(t.text()));
        }
        int treffer = 0;
        for (String text : texte) {
            for (Finding f : scan.apply(text)) {
                if (TelefonStand.istTelefonFund(f) && !aktiv.contains(kategorieDerQuelle(f))) {
                    treffer++;
                }
            }
        }
        return treffer;
    }

    @Test
    void waechter_standard_liefertKeinenFundInEinerNichtFreigeschaltetenKategorie() {
        assertEquals(0, nichtFreigeschalteteFunde(TelefonPruefstand.standard(), TelefonPruefstand.AKTIVE_KATEGORIEN,
                5000), "Funde dieses Features in einer Kategorie, die nicht in AKTIVE_KATEGORIEN steht");
    }

    @Test
    void gegenprobe_waechter_schlaegtAn_wennDieKategorieNichtFreigeschaltetIst() {
        Function<String, List<Finding>> orakel = TelefonPruefstand.orakel();
        assertTrue(nichtFreigeschalteteFunde(orakel, Set.of(), 100) > 0, "nichts freigeschaltet");
        assertTrue(nichtFreigeschalteteFunde(orakel, Set.of(TelefonPruefstand.KONTEXT), 100) > 0,
                "nur KONTEXT freigeschaltet");
        assertTrue(nichtFreigeschalteteFunde(orakel, Set.of(TelefonPruefstand.LANDESVORWAHL,
                TelefonPruefstand.DURCHWAHL), 100) > 0, "KONTEXT fehlt");
        assertEquals(0, nichtFreigeschalteteFunde(orakel, Set.copyOf(TelefonPruefstand.KATEGORIEN), 100),
                "alles freigeschaltet");
        assertEquals(0, nichtFreigeschalteteFunde(TextScannerStandTelefon.ALT::scan, Set.of(), 100),
                "ein Scanner ohne Telefon-Erkenner schlaegt den Waechter nicht an");
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_orakelBesteht_nichtsAllesFalscherBereichQuelleKonfidenzSchlagenAn() {
        List<Fall> alle = TelefonPositivKorpus.faelle();
        assertEquals(List.of(), abweichungen(alle, TelefonPruefstand.orakel(), TextScannerStandTelefon.ALT::scan));
        assertEquals(alle.size(), abweichungen(alle, text -> List.of(), null).size(), "nichts findet");
        Function<String, List<Finding>> alles = text -> List.of(new Finding(TelefonPruefstand.TELEFON, text, 0,
                text.length(), 0.9, TelefonPruefstand.Q_KONTEXT));
        assertEquals(alle.size(), abweichungen(alle, alles, null).size(), "alles ist Fund");
        assertEquals(alle.size(), abweichungen(alle, verschoben(1), null).size(), "falscher Bereich");
        List<Fall> kontext = faelle(TelefonPruefstand.KONTEXT);
        assertEquals(kontext.size(), abweichungen(kontext, mitQuelle(TelefonPruefstand.Q_DURCHWAHL, 0.85), null)
                .size(), "falsche Quelle und Konfidenz");
        assertEquals(kontext.size(), abweichungen(kontext, mitQuelle(TelefonPruefstand.Q_LANDESVORWAHL, 0.90), null)
                .size(), "falsche Quelle");
        assertEquals(kontext.size(), abweichungen(kontext, mitQuelle(TelefonPruefstand.Q_KONTEXT, 0.70), null).size(),
                "falsche Konfidenz");
    }

    @Test
    void gegenprobe_falscherTypUndFehlenderZweiterFundSchlagenAn() {
        List<Fall> alle = TelefonPositivKorpus.faelle();
        Function<String, List<Finding>> andererTyp = text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : TelefonPruefstand.referenz(text)) {
                liste.add(new Finding(de.skillshield.core.model.FindingType.IP, f.originalValue(), f.start(),
                        f.end(), f.confidence(), "ipv4"));
            }
            return liste;
        };
        assertEquals(alle.size(), abweichungen(alle, andererTyp, null).size(), "Typ IP statt TELEFON");
        Function<String, List<Finding>> nurErster = text -> {
            List<Finding> r = TelefonPruefstand.referenz(text);
            return r.isEmpty() ? r : List.of(r.get(0));
        };
        List<String> mehrfach = abweichungen(alle, nurErster, null);
        long erwartet = alle.stream().filter(f -> f.funde().size() >= 2).count();
        assertEquals(erwartet, mehrfach.size(), "nur die Faelle mit mehreren Funden schlagen an");
        assertTrue(erwartet >= 8, "zu wenige Faelle mit mehreren Funden");
    }

    @Test
    void gegenprobe_zusaetzlicherBestandsfundWirdBemerkt_aberDerAltVergleichFaengtAbweichungen() {
        Fall fall = TelefonPositivKorpus.faelle().get(0);
        Function<String, List<Finding>> mitExtra = text -> {
            List<Finding> liste = new ArrayList<>(TelefonPruefstand.referenz(text));
            liste.add(new Finding(de.skillshield.core.model.FindingType.EMAIL, "x", 0, 1, 0.9, "email"));
            liste.sort(Comparator.comparingInt(Finding::start));
            return liste;
        };
        assertEquals(List.of(), abweichungen(List.of(fall), mitExtra, null), "ohne ALT-Vergleich unbemerkt");
        assertEquals(List.of(fall.id()), abweichungen(List.of(fall), mitExtra, TextScannerStandTelefon.ALT::scan),
                "mit ALT-Vergleich bemerkt");
    }

    @Test
    void gegenprobe_meldungenNennenNurDieFallId() {
        List<String> ids = abweichungen(TelefonPositivKorpus.faelle(), text -> List.of(), null);
        for (String id : ids) {
            assertTrue(id.matches("[KDL][0-9]{3}"), "Meldung ist nur die Fall-ID");
        }
        Fall f = TelefonPositivKorpus.faelle().get(0);
        assertFalse(f.toString().contains(f.text()));
        assertFalse(f.funde().get(0).toString().isEmpty());
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_positivkorpus() {
        StringBuilder sb = new StringBuilder();
        for (Fall f : TelefonPositivKorpus.faelle()) {
            sb.append(f.id()).append('|').append(f.kategorie()).append('|').append(f.text());
            for (Erwartung e : f.funde()) {
                sb.append('|').append(e.start()).append('-').append(e.end()).append(':').append(e.quelle())
                        .append(':').append(e.konfidenz());
            }
            sb.append((char) 1);
        }
        assertEquals(SIEGEL_POSITIVKORPUS, TelefonPruefstand.siegel(sb.toString()), "Siegel des Positivkorpus");
    }
}
