package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.NamePositivKorpus.Erwartung;
import de.skillshield.core.NamePositivKorpus.Fall;
import de.skillshield.core.NamePruefstand.Status;
import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScannerStandName;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Pruefstand des Positivkorpus (Plan personennamen-erkennung, Kapitel 7.3, T-2; Anforderung AK-22): mindestens 80
 * Faelle mit den erwarteten Funden (Typ, Bereich, Konfidenz, Stufe, Quelle). Jeder Test laeuft gegen eine
 * Scanfunktion {@code Function<String, List<Finding>>}:
 * <ul>
 * <li>gegen {@code standard()} fuer die Faelle, deren Quellen alle den Status {@code AKTIV} haben
 * ({@link NamePruefstand#QUELLEN_STATUS}; Stand T-2: keine, der Erkenner fehlt), erwartet wird dort {@code ALT} und
 * dazu genau die Funde des Korpus; fuer eine {@code ENTFALLEN}e Quelle wird an der markierten Stelle kein Fund dieser
 * Quelle erwartet (Plan 6.6);</li>
 * <li>gegen die Referenzlesung ({@link NamePruefstand#referenz(String)}) fuer alle Faelle (sie ist die Attrappe eines
 * richtigen Erkenners und beweist, dass der Korpus zu den Regeln des Plans passt);</li>
 * <li>Gegenproben: keine Funde, alles ist Fund, falscher Bereich, falsche Quelle, falsche Konfidenz, falscher Typ und
 * fehlender zweiter Fund schlagen an.</li>
 * </ul>
 * Meldungen nennen nur Fall-ID und Zahlen, nie einen Text. Ab Abnahme von T-2 eingefroren (Plan Kapitel 6.3).
 */
class NamePositivKorpusTest {

    // ------------------------------------------------------------------ Siegel und Istwerte (eingefroren)

    static final String SIEGEL_POSITIVKORPUS = "0103a272";

    /** Zahl der Faelle und der erwarteten Funde (Istwerte). */
    static final int FAELLE_IST = 176;
    static final int FUNDE_IST = 185;

    /** Faelle je Kategorie in der Reihenfolge der Quellen von D-3 (Istwerte). */
    static final List<Integer> FAELLE_JE_KATEGORIE_IST = List.of(46, 45, 16, 51, 18);

    /** Funde von {@code ALT} (alle Typen) auf allen Faellen (Istwert, Stand vor dem Feature). */
    static final int ALT_FUNDE_IST = 8;

    // ------------------------------------------------------------------ Hilfen

    private static List<Fall> faelle(String kategorie) {
        return NamePositivKorpus.faelle().stream().filter(f -> f.kategorie().equals(kategorie)).toList();
    }

    private static Status status(String quelle) {
        return NamePruefstand.QUELLEN_STATUS.get(quelle);
    }

    private static boolean alleQuellenAktiv(Fall f) {
        return f.funde().stream().allMatch(e -> status(e.quelle()) == Status.AKTIV);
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
            List<Finding> name = NamePruefstand.nameFunde(funde);
            List<Finding> erwartet = fall.erwarteteFunde();
            boolean ok = name.size() == erwartet.size();
            for (int i = 0; ok && i < erwartet.size(); i++) {
                ok = gleichesFeld(erwartet.get(i), name.get(i))
                        && ConfidenceLevel.of(name.get(i).confidence()) == fall.funde().get(i).stufe();
            }
            if (ok && alt != null) {
                List<Finding> rest = new ArrayList<>(funde);
                rest.removeAll(name);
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
            for (Finding f : NamePruefstand.referenz(text)) {
                int s = Math.max(0, f.start() + delta);
                int e = Math.max(s + 1, f.end() + delta);
                if (e <= text.length()) {
                    liste.add(new Finding(f.type(), text.substring(s, e), s, e, f.confidence(), f.source()));
                }
            }
            return liste;
        };
    }

    private static Function<String, List<Finding>> mitQuelle(String quelle, double konfidenz, FindingType typ) {
        return text -> {
            List<Finding> liste = new ArrayList<>();
            for (Finding f : NamePruefstand.referenz(text)) {
                liste.add(new Finding(typ, f.originalValue(), f.start(), f.end(), konfidenz, quelle));
            }
            return liste;
        };
    }

    // ------------------------------------------------------------------ Aufbau

    @Test
    void korpus_aufbau_mindestzahlenUndKategorien() {
        List<Fall> alle = NamePositivKorpus.faelle();
        assertTrue(alle.size() >= 80, "weniger als 80 Faelle: " + alle.size());
        int funde = alle.stream().mapToInt(f -> f.funde().size()).sum();
        List<Integer> jeKategorie = new ArrayList<>();
        for (String kategorie : NamePruefstand.QUELLEN) {
            jeKategorie.add(faelle(kategorie).size());
            assertTrue(faelle(kategorie).size() >= 10, "weniger als 10 Faelle in " + kategorie);
        }
        assertAll(() -> assertEquals(FAELLE_IST, alle.size(), "Istwert der Fallzahl"),
                () -> assertEquals(FUNDE_IST, funde, "Istwert der erwarteten Funde"),
                () -> assertEquals(FAELLE_JE_KATEGORIE_IST, jeKategorie, "Istwerte je Kategorie"));
    }

    @Test
    void korpus_idsEinmalig_texteEinmalig_erwartungenGueltig() {
        Set<String> ids = new HashSet<>();
        Set<String> texte = new HashSet<>();
        for (Fall f : NamePositivKorpus.faelle()) {
            assertTrue(ids.add(f.id()), "doppelte ID");
            assertTrue(texte.add(f.text()), "doppelter Text, " + f.id());
            assertTrue(NamePruefstand.QUELLEN.contains(f.kategorie()), "unbekannte Kategorie, " + f.id());
            assertFalse(f.funde().isEmpty(), "Fall ohne erwarteten Fund, " + f.id());
            assertEquals(f.kategorie(), f.funde().get(0).quelle(), "Kategorie ist die Quelle des ersten Fundes");
            int davor = 0;
            for (Erwartung e : f.funde()) {
                assertTrue(e.start() >= davor && e.start() < e.end() && e.end() <= f.text().length(),
                        "Bereich ungueltig, " + f.id());
                davor = e.end();
                assertTrue(NamePruefstand.QUELLEN.contains(e.quelle()), "unbekannte Quelle, " + f.id());
                boolean sicher = e.konfidenz() >= ConfidenceLevel.SCHWELLE_SICHER;
                assertEquals(sicher ? ConfidenceLevel.SICHER : ConfidenceLevel.WAHRSCHEINLICH, e.stufe(),
                        "Stufe, " + f.id());
            }
        }
    }

    @Test
    void korpus_konfidenzUndStufeJeQuelle_nachD3() {
        for (Fall f : NamePositivKorpus.faelle()) {
            for (Erwartung e : f.funde()) {
                double erwartet = switch (e.quelle()) {
                    case NamePruefstand.Q_ANREDE -> e.konfidenz() == NamePruefstand.K_KOLLEGE
                            ? NamePruefstand.K_KOLLEGE : NamePruefstand.K_ANREDE;
                    case NamePruefstand.Q_ROLLE -> NamePruefstand.K_ROLLE;
                    case NamePruefstand.Q_VON -> NamePruefstand.K_VON;
                    case NamePruefstand.Q_SIGNATUR -> NamePruefstand.K_SIGNATUR;
                    default -> NamePruefstand.K_GRUSS;
                };
                assertEquals(erwartet, e.konfidenz(), "Konfidenz, " + f.id());
            }
        }
        assertEquals(0.90, NamePruefstand.K_ANREDE);
        assertEquals(0.85, NamePruefstand.K_KOLLEGE);
        assertEquals(0.85, NamePruefstand.K_ROLLE);
        assertEquals(0.80, NamePruefstand.K_VON);
        assertEquals(0.80, NamePruefstand.K_SIGNATUR);
        assertEquals(0.75, NamePruefstand.K_GRUSS);
    }

    @Test
    void korpus_namenImFund_stammenAusDenBausteinen() {
        for (Fall f : NamePositivKorpus.faelle()) {
            for (Erwartung e : f.funde()) {
                String wert = f.text().substring(e.start(), e.end());
                for (String teil : wert.replace(",", " ").split(" ")) {
                    boolean initiale = teil.length() == 2 && teil.endsWith(".");
                    if (!initiale && !SynthetischeNamen.PARTIKEL.contains(teil) && !teil.isEmpty()) {
                        assertTrue(NamenWaechterTest.istErlaubt(teil), "Namenswort nicht aus Bausteinen, " + f.id());
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Abdeckung (AK-22)

    private static String alleTexte() {
        StringBuilder sb = new StringBuilder();
        for (Fall f : NamePositivKorpus.faelle()) {
            sb.append(f.text()).append((char) 1);
        }
        return sb.toString();
    }

    @Test
    void abdeckung_jedeFormUndJederAusloeser_stehtImKorpus() {
        String alles = alleTexte().toLowerCase(Locale.ROOT);
        for (String wort : List.of("herr ", "herrn ", "hr. ", "frau ", "fr. ", "dr. ", "prof. ", "kollege ",
                "kollegin ")) {
            assertTrue(alles.contains(wort), "Anrede fehlt: " + wort.trim());
        }
        for (String wort : NamePositivKorpus.ROLLENWOERTER) {
            assertTrue(alles.contains(wort.toLowerCase(Locale.ROOT) + ": "), "Rollenwort fehlt: " + wort);
        }
        for (String form : NamePositivKorpus.VON_FORMEN) {
            assertTrue(alles.contains(form.toLowerCase(Locale.ROOT) + " "), "Form fehlt: " + form);
        }
        for (String formel : NamePositivKorpus.VERABSCHIEDUNGEN) {
            assertTrue(alles.contains(NamePruefstand.u(formel).toLowerCase(Locale.ROOT)), "Formel fehlt");
        }
        assertEquals(20, NamePositivKorpus.ROLLENWOERTER.size());
        assertEquals(11, NamePositivKorpus.VON_FORMEN.size());
        assertEquals(17, NamePositivKorpus.VERABSCHIEDUNGEN.size());
        assertEquals(9, NamePositivKorpus.BEGRUESSUNGEN.size());
        for (String gruss : NamePositivKorpus.BEGRUESSUNGEN) {
            assertTrue(alles.contains(gruss.toLowerCase(Locale.ROOT) + " "), "Begruessung fehlt: " + gruss);
        }
    }

    @Test
    void abdeckung_listenDesKorpus_gleichenDenListenDesWaechters() {
        List<String> rollen = new ArrayList<>();
        for (String w : NamePositivKorpus.ROLLENWOERTER) {
            rollen.add(w.toLowerCase(Locale.ROOT));
        }
        assertEquals(NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.ROLLE), rollen);
        List<String> von = new ArrayList<>();
        for (String w : NamePositivKorpus.VON_FORMEN) {
            von.add(w.toLowerCase(Locale.ROOT));
        }
        assertEquals(NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.VON), von);
        List<String> sig = new ArrayList<>();
        for (String w : NamePositivKorpus.VERABSCHIEDUNGEN) {
            sig.add(NamePruefstand.u(w).toLowerCase(Locale.ROOT));
        }
        // Umgestellt durch personennamen-erkennung T-6 (Nachtrag T-5 Nr. 5 b): Der Waechter kennt neun Umschriften ohne
        // Umlaut ("gruess..."), die der eingefrorene Positivkorpus nicht enthaelt (er bleibt unveraendert); sie sind
        // durch NameGrussTest.t6_umschriftOhneUmlaut_... und AusloeserTest belegt. Die uebrigen 17 Formeln muessen wie
        // bisher genau die des Korpus sein.
        Set<String> waechter = new HashSet<>(NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.SIGNATUR));
        Set<String> umschriften = new HashSet<>();
        for (String s : waechter) {
            if (s.contains("gruess")) {
                umschriften.add(s);
            }
        }
        assertEquals(9, umschriften.size(), "neun Umschriften ohne Umlaut (T-6)");
        waechter.removeAll(umschriften);
        assertEquals(waechter, new HashSet<>(sig));
        List<String> gruss = new ArrayList<>();
        for (String w : NamePositivKorpus.BEGRUESSUNGEN) {
            gruss.add(w.toLowerCase(Locale.ROOT));
        }
        assertEquals(NamenWaechterTest.AUSLOESER.get(NamenWaechterTest.Art.GRUSS), gruss);
    }

    @Test
    void abdeckung_formenDerNamensfolge_undZeilenenden() {
        List<String> werte = new ArrayList<>();
        for (Fall f : NamePositivKorpus.faelle()) {
            for (Erwartung e : f.funde()) {
                werte.add(f.text().substring(e.start(), e.end()));
            }
        }
        assertTrue(werte.stream().anyMatch(w -> w.startsWith("T. ")), "Initiale fehlt");
        assertTrue(werte.stream().anyMatch(w -> w.contains(" von ")), "Partikel fehlt");
        assertTrue(werte.stream().anyMatch(w -> w.contains("-")), "Doppelname fehlt");
        assertTrue(werte.stream().anyMatch(w -> w.contains("'")), "Apostroph fehlt");
        assertTrue(werte.stream().anyMatch(w -> w.indexOf((char) 0x2019) > 0), "typografischer Apostroph fehlt");
        assertTrue(werte.stream().anyMatch(w -> w.endsWith("s") && !w.contains(" ")), "Genitiv fehlt");
        assertTrue(werte.stream().anyMatch(w -> w.indexOf((char) 0xFC) > 0), "Umlaut fehlt");
        assertTrue(werte.stream().anyMatch(w -> w.contains(", ")), "Komma-Form fehlt");
        assertTrue(werte.stream().anyMatch(w -> w.split(" ").length == 2 && !w.contains(",")), "zwei Woerter fehlen");
        String alles = alleTexte();
        assertTrue(alles.contains("\r\n"), "CR LF fehlt");
        assertTrue(alles.contains("\n"), "LF fehlt");
        assertTrue(alles.contains("\t"), "Tabulator fehlt");
        assertTrue(alles.indexOf((char) 0xA0) > 0, "geschuetztes Leerzeichen fehlt");
        long mehrere = NamePositivKorpus.faelle().stream().filter(f -> f.funde().size() >= 2).count();
        assertTrue(mehrere >= 5, "mehrere Funde in einem Text: " + mehrere);
        long briefe = NamePositivKorpus.faelle().stream().filter(f -> f.text().indexOf('\n') >= 0
                && f.funde().size() >= 2).count();
        assertTrue(briefe >= 3, "mehrzeilige Briefe: " + briefe);
        assertTrue(werte.stream().anyMatch(w -> w.equals(SynthetischeNamen.CARL + " Maria")), "G-10 fehlt");
    }

    // ------------------------------------------------------------------ ALT: keine Ueberdeckung

    @Test
    void alt_deckeKeineErwarteteStelleAb_istwert() {
        Function<String, List<Finding>> alt = TextScannerStandName.ALT::scan;
        int alle = 0;
        for (Fall f : NamePositivKorpus.faelle()) {
            List<Finding> altFunde = alt.apply(f.text());
            alle += altFunde.size();
            for (Erwartung e : f.funde()) {
                for (Finding a : altFunde) {
                    assertTrue(a.end() <= e.start() || a.start() >= e.end(), "ALT ueberdeckt die Erwartung, "
                            + f.id());
                }
            }
        }
        assertEquals(ALT_FUNDE_IST, alle, "Funde von ALT auf den Faellen (alle Typen)");
    }

    // ------------------------------------------------------------------ Referenz: der Korpus gegen den Plan

    @Test
    void referenz_liefertAufJedemFallGenauDieErwartung() {
        assertEquals(List.of(), abweichungen(NamePositivKorpus.faelle(), NamePruefstand.orakel(), null),
                "Faelle, in denen die Referenzlesung abweicht");
    }

    @Test
    void referenzMitAlt_alsAttrappeEinesFertigenScanners_besteht_undEinVerlorenerAltFundSchlaegtAn() {
        Function<String, List<Finding>> alt = TextScannerStandName.ALT::scan;
        Function<String, List<Finding>> fertig = text -> {
            List<Finding> liste = new ArrayList<>(alt.apply(text));
            liste.addAll(NamePruefstand.referenz(text));
            liste.sort(java.util.Comparator.comparingInt(Finding::start));
            return liste;
        };
        assertEquals(List.of(), abweichungen(NamePositivKorpus.faelle(), fertig, alt),
                "Attrappe aus ALT und Referenz");
        Function<String, List<Finding>> ohneAlt = NamePruefstand.orakel();
        assertFalse(abweichungen(NamePositivKorpus.faelle(), ohneAlt, alt).isEmpty(),
                "ein fehlender Bestandsfund wird bemerkt (Faelle mit E-Mail, Telefon, Passwort)");
    }

    // ------------------------------------------------------------------ Scanner: je nach Status der Quellen

    @Test
    void standard_aktiveQuellen_genauDieErwartetenFunde_undSonstWieAlt() {
        Function<String, List<Finding>> alt = TextScannerStandName.ALT::scan;
        List<Fall> aktiv = NamePositivKorpus.faelle().stream().filter(NamePositivKorpusTest::alleQuellenAktiv)
                .toList();
        assertEquals(List.of(), abweichungen(aktiv, NamePruefstand.standard(), alt),
                "Faelle, in denen standard() abweicht (aktive Quellen)");
    }

    @Test
    void standard_entfalleneQuellen_keinFundDieserQuelleAnDerMarkiertenStelle() {
        for (Fall f : NamePositivKorpus.faelle()) {
            List<Finding> name = NamePruefstand.nameFunde(NamePruefstand.standard().apply(f.text()));
            for (Erwartung e : f.funde()) {
                if (status(e.quelle()) == Status.ENTFALLEN) {
                    for (Finding g : name) {
                        boolean gleicheStelle = g.start() < e.end() && g.end() > e.start();
                        assertFalse(gleicheStelle && g.source().equals(e.quelle()),
                                "Fund einer entfallenen Quelle, " + f.id());
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_keineFunde_schlaegtAn() {
        List<String> ids = abweichungen(NamePositivKorpus.faelle(), text -> List.of(), null);
        assertEquals(NamePositivKorpus.faelle().size(), ids.size());
    }

    @Test
    void gegenprobe_alleSindFund_schlaegtAn() {
        Function<String, List<Finding>> immer = text -> List.of(new Finding(NamePruefstand.NAME, text, 0,
                text.length(), 0.9, NamePruefstand.Q_ANREDE));
        List<String> ids = abweichungen(NamePositivKorpus.faelle(), immer, null);
        assertEquals(NamePositivKorpus.faelle().size(), ids.size());
    }

    @Test
    void gegenprobe_falscherBereich_schlaegtAn() {
        assertEquals(NamePositivKorpus.faelle().size(),
                abweichungen(NamePositivKorpus.faelle(), verschoben(1), null).size(), "um eins nach rechts");
        List<String> links = abweichungen(NamePositivKorpus.faelle(), verschoben(-1), null);
        assertEquals(NamePositivKorpus.faelle().size(), links.size(), "um eins nach links");
    }

    @Test
    void gegenprobe_falscheQuelle_falscheKonfidenz_falscherTyp_schlagenAn() {
        List<Fall> faelle = NamePositivKorpus.faelle();
        int n = faelle.size();
        long nurGruss = faelle.stream()
                .filter(f -> f.funde().stream().allMatch(e -> e.quelle().equals(NamePruefstand.Q_GRUSS))).count();
        assertEquals(n - nurGruss, abweichungen(faelle,
                mitQuelle(NamePruefstand.Q_GRUSS, NamePruefstand.K_GRUSS, NamePruefstand.NAME), null).size(),
                "falsche Quelle: nur die Faelle der Quelle selbst bleiben richtig");
        assertEquals(n, abweichungen(faelle, mitQuelle(NamePruefstand.Q_ANREDE, 0.5, NamePruefstand.NAME), null)
                .size(), "falsche Konfidenz");
        assertEquals(n, abweichungen(faelle,
                mitQuelle(NamePruefstand.Q_ANREDE, NamePruefstand.K_ANREDE, FindingType.TEXT), null).size(),
                "falscher Typ: kein Fall bleibt richtig");
    }

    @Test
    void gegenprobe_fehlenderZweiterFund_schlaegtAn() {
        Function<String, List<Finding>> nurErster = text -> {
            List<Finding> alle = NamePruefstand.referenz(text);
            return alle.isEmpty() ? alle : List.of(alle.get(0));
        };
        List<Fall> mehrere = NamePositivKorpus.faelle().stream().filter(f -> f.funde().size() >= 2).toList();
        assertFalse(mehrere.isEmpty());
        assertEquals(mehrere.size(), abweichungen(mehrere, nurErster, null).size());
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_positivkorpus() {
        StringBuilder sb = new StringBuilder();
        for (Fall f : NamePositivKorpus.faelle()) {
            sb.append(f.id()).append('|').append(f.text());
            for (Erwartung e : f.funde()) {
                sb.append('|').append(e.start()).append('-').append(e.end()).append(':').append(e.quelle())
                        .append(':').append(e.konfidenz());
            }
            sb.append((char) 1);
        }
        assertEquals(SIEGEL_POSITIVKORPUS, NamePruefstand.siegel(sb.toString()), "Siegel des Positivkorpus");
    }
}
