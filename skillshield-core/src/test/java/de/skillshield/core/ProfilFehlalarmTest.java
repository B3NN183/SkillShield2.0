package de.skillshield.core;

import static de.skillshield.core.ProfilPruefstand.hex;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.TextScanner;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Fehlalarm-Pruefstand des Features profil-grundlage (Plan Kapitel 7.2, T-2; Anforderung AK-41, AK-42, AK-55 Eingaben,
 * AK-61). Er steht vor der Erkennerlogik und ist ab Abnahme von T-2 eingefroren (Plan, Kapitel 6.3): Ein Treffer
 * aendert die Regel, nie den Korpus.
 *
 * <ul>
 * <li>Negativkorpus ({@code negativkorpus.txt}): mindestens 300 Saetze in sechs Kategorien mit je mindestens
 * 20 Saetzen; mit Profil B darf kein Profil-Eintrag treffen.</li>
 * <li>Negativ-Generator ({@link ProfilNegativGenerator}): 100 000 Saetze mit festem Seed, 0 Profil-Funde; jeder
 * Fast-Treffer hat einen Grundsatz mit passendem Wort, der trifft.</li>
 * <li>Grenzlast-Eingaben ({@link ProfilGrenzlastEingaben}): das Maximalprofil und elf Eingaben mit Schranke (AK-55)
 * samt erwarteter Fundzahl; dazu vier Gegner-Faelle zu G-16 mit eigenen Gegnerprofilen, die nur gemessen werden und
 * keine Laufzeitschranke haben (erwartet 0 Funde). Der Referenz-Auswerter belegt die Eingaben voll oder an einer
 * Stichprobe.</li>
 * <li>Gegenproben: kuenstliche Auswertungen (alles ist Fund, Teilwort-Treffer ohne Wortgrenze, Treffer ohne Kontext)
 * schlagen im Korpus und im Generator an; fuer die Grenzlast verfehlen ein Auswerter ohne Fund, ein Profil ohne das
 * Fundwort und ein Text ohne Kontextwort die Erwartung.</li>
 * <li>{@code SIEGEL_*}: SHA-256 ueber Korpus, Generator-Ausgabe, die Profile (A, B, Maximalprofil und vier
 * Gegnerprofile) und alle Eingaben samt Profil und Stichprobe; eine Aenderung faellt auf.</li>
 * </ul>
 *
 * <p>Solange es keinen Profil-Erkenner gibt (bis T-4), laufen die Tests gegen den Referenz-Auswerter
 * ({@link ProfilPruefstand#REFERENZ}); die Tests gegen den echten Erkenner sind mit {@link #ECHT_AKTIV} abgeschaltet.
 * Meldungen nennen nur Kategorie, Index und Zahlen, nie einen Satz oder ein Profilwort.
 */
class ProfilFehlalarmTest {

    /** Ab T-4 {@code true}: dann laufen Korpus und Generator zusaetzlich gegen den echten Erkenner. */
    static final boolean ECHT_AKTIV = true;

    private static final List<String> KATEGORIEN = List.of("FACHBEGRIFF", "VERSION", "DATUM", "NUMMER",
            "FASTTREFFER", "KONTEXT");

    // ------------------------------------------------------------------ Istwerte und Siegel (eingefroren)

    static final int KORPUS_SAETZE_IST = 380;

    /**
     * SHA-256 der Dateien (LF-normalisiert, UTF-8) in Gruppen zu acht Hexzeichen: Der Waechter
     * {@code TestdatenSynthetischTest} meldet jede Ziffernfolge ab neun Stellen im Quelltext, und ein Hash enthaelt
     * zufaellig solche Folgen (er ist keine Nummer). Der Waechter bleibt dafuer unveraendert.
     */
    static final String SIEGEL_NEGATIVKORPUS = hex("decca8f3", "bb9571e0", "7ea354cc", "a37fd273", "6cee88c9",
            "aa7a4ddf", "172da287", "d79ed9fc");
    static final String SIEGEL_PROFIL_A = hex("e6a63c78", "668168a2", "d9ee821f", "42deb36d", "8db45da0",
            "44fc201d", "1cabd8c7", "43fea69b");
    static final String SIEGEL_PROFIL_B = hex("c737bf34", "44e83f2a", "45aeb775", "c6dc279f", "5ad6c4a3",
            "d9b93250", "9a385592", "91ec2c05");
    /** SHA-256 ueber die Saetze des Generators (alle 100 000) und ueber seine Grundsaetze. */
    static final String SIEGEL_GENERATOR_TEXTE = hex("c4d067fa", "1d4c3c3f", "da47760b", "184ddba3", "f3bc897b",
            "cc80898d", "c85fa475", "bf6f53fc");
    static final String SIEGEL_GENERATOR_BASEN = hex("450ff328", "3e6f06b8", "58cbcb4a", "9613e34f", "a332afac",
            "31885d34", "1cff3b17", "0c4a4ff8");
    /**
     * SHA-256 des Maximalprofils, der vier Gegnerprofile (Gegnerprofil, Gegnerprofil Zwei, Faltung, Sonderfach) und
     * ueber alle Eingaben (elf mit Schranke, vier Gegner-Faelle) samt Profil und Stichprobe.
     */
    static final String SIEGEL_PROFIL_MAX = hex("19df7b50", "03ed6457", "54318597", "6f61a118", "0ab7e86d",
            "98fb7633", "465689b8", "cca27481");
    static final String SIEGEL_PROFIL_GEGNER_FALTUNG = hex("cc3ff535", "f9f395d4", "12d01bcc", "4d25205e",
            "cf4fc51c", "f70af9d4", "8076557a", "701f8b32");
    static final String SIEGEL_PROFIL_GEGNER_SONDERFACH = hex("be9592d1", "3f229631", "02450abb", "66271f9b",
            "60ae4a92", "689cf430", "901173a1", "c8adfc61");
    static final String SIEGEL_PROFIL_GEGNER2 = hex("6aa29894", "9f1879c9", "414bcd07", "29c9aecb", "89a65cc3",
            "47eaffe2", "76320cbb", "1f1c6509");
    static final String SIEGEL_PROFIL_GEGNER = hex("11ac5cc0", "04b53ffa", "4ad84425", "b1e246b0", "6a220e9e",
            "124b7e21", "421ede61", "cf6ad5ac");
    static final String SIEGEL_EINGABEN = hex("12e4787f", "91e7874f", "bfc0606e", "cd7336bd", "e66aa130",
            "f8fbae9b", "224f8e0f", "91ed41b7");

    // ------------------------------------------------------------------ Hilfen

    private static String u(String s) {
        return ProfilPositivKorpus.u(s);
    }

    private static Function<String, List<Finding>> referenzB() {
        return ProfilPruefstand.REFERENZ.apply(ProfilPruefstand.profilB());
    }

    /** Meldungen {@code Kategorie, Index} fuer jeden Satz mit mindestens einem Profil-Fund. */
    static List<String> treffer(Function<String, List<Finding>> scan, Map<String, List<String>> korpus) {
        List<String> meldungen = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : korpus.entrySet()) {
            for (int i = 0; i < e.getValue().size(); i++) {
                if (ProfilPruefstand.profilFunde(scan.apply(e.getValue().get(i))) > 0) {
                    meldungen.add(e.getKey() + ", Index " + i);
                }
            }
        }
        return meldungen;
    }

    /** Alle Woerter als Funde (kuenstlicher Erkenner "alles ist Fund"). */
    private static Function<String, List<Finding>> allesIstFund() {
        return text -> {
            List<Finding> funde = new ArrayList<>();
            for (int[] w : ProfilPruefstand.Referenz.woerter(text)) {
                funde.add(new Finding(new FindingType("ALLES"), text.substring(w[0], w[1]), w[0], w[1], 0.8,
                        "profil-wort"));
            }
            return funde;
        };
    }

    private static final List<String> NADELN = List.of("ArvisPro", "svc_", "GG-", "srv-", "dbsrv-");
    private static final List<String> NADELN_OHNE_KONTEXT = List.of("ABR_STAGE", "T_");

    /** Kuenstlicher Erkenner: jede Fundstelle einer Nadel, auch mitten im Wort (keine Wortgrenze). */
    private static Function<String, List<Finding>> teilwort(List<String> nadeln) {
        return text -> {
            List<Finding> funde = new ArrayList<>();
            for (String nadel : nadeln) {
                for (int p = text.indexOf(nadel); p >= 0; p = text.indexOf(nadel, p + nadel.length())) {
                    funde.add(new Finding(new FindingType("TEIL"), nadel, p, p + nadel.length(), 0.8,
                            "profil-wort"));
                }
            }
            return funde;
        };
    }

    // ------------------------------------------------------------------ Negativkorpus: Aufbau

    @Test
    void korpus_aufbau_mindestzahlenUndSechsKategorien() {
        Map<String, List<String>> korpus = ProfilPruefstand.negativkorpus();
        assertEquals(KATEGORIEN, List.copyOf(korpus.keySet()), "Kategorien");
        int summe = 0;
        for (Map.Entry<String, List<String>> e : korpus.entrySet()) {
            assertTrue(e.getValue().size() >= 20, "weniger als 20 Saetze in " + e.getKey());
            summe += e.getValue().size();
        }
        assertTrue(summe >= 300, "weniger als 300 Saetze: " + summe);
        assertEquals(KORPUS_SAETZE_IST, summe, "Istwert der Satzzahl");
    }

    @Test
    void korpus_saetzeSindEinmalig_nichtLeer_ohneFuehrendenOderNachgestelltenLeerraum() {
        List<String> alle = ProfilPruefstand.negativSaetze();
        assertEquals(alle.size(), new HashSet<>(alle).size(), "doppelte Saetze im Korpus");
        for (int i = 0; i < alle.size(); i++) {
            String satz = alle.get(i);
            assertFalse(satz.isBlank(), "leerer Satz, Index " + i);
            assertEquals(satz.stripLeading().length(), satz.length(), "fuehrender Leerraum, Index " + i);
            assertEquals(satz.stripTrailing().length(), satz.length(), "nachgestellter Leerraum, Index " + i);
        }
    }

    @Test
    void korpus_enthaeltDieBeispieleAusAk41() {
        List<String> alle = ProfilPruefstand.negativSaetze();
        String text = String.join("\n", alle);
        List<String> beispiele = List.of("COVID-19", "UTF-8", "SHA-256", "Windows-10", "TLS-1.2", "ISO-27001",
                "Server-2019", "4.2", "v4.2.1", "2.0-rc1", "12.02.2026", "2026-02-12", "Ticket #48213", "CHG0012345",
                "INC0004711", "xsvc_a", "MyGG-A", "T_Shirt", "abr_stage", "Abr_Stage", "ArvisPro-Server",
                "ArvisProfi", "Arvis Pro", "Das Schema wurde ge{ae}ndert", "Tabelle 3 zeigt", "View {oe}ffnen");
        for (int i = 0; i < beispiele.size(); i++) {
            assertTrue(text.contains(u(beispiele.get(i))), "Beispiel aus AK-41 fehlt, Nr. " + i);
        }
        // Kontextwort getrennt durch Zeilenumbruch und durch Komma, Praefix ohne Rest
        assertTrue(alle.stream().anyMatch(s -> s.contains("Schema:\nABR_STAGE")), "Umbruch zwischen Kontext und Wort");
        assertTrue(alle.stream().anyMatch(s -> s.contains("Schema, ABR_STAGE")), "Komma zwischen Kontext und Wort");
    }

    @Test
    void korpus_enthaeltSaetzeMitUmlauten() {
        long mitUmlaut = ProfilPruefstand.negativSaetze().stream()
                .filter(s -> s.chars().anyMatch(c -> c == 0xE4 || c == 0xF6 || c == 0xFC || c == 0xDF)).count();
        assertTrue(mitUmlaut >= 10, "zu wenige Saetze mit Umlauten: " + mitUmlaut);
    }

    // ------------------------------------------------------------------ Negativkorpus: kein Fund

    @Test
    void korpus_referenzAuswerter_keinProfilFundMitProfilB() {
        assertEquals(List.of(), treffer(referenzB(), ProfilPruefstand.negativkorpus()));
    }

    @Test
    void korpus_echterErkenner_keinProfilFundMitProfilB() {
        if (!ECHT_AKTIV) {
            assertTrue(ProfilPruefstand.ECHT == null, "ECHT ist gesetzt, aber der Test ist abgeschaltet");
            return;
        }
        assertTrue(ProfilPruefstand.ECHT != null, "ECHT_AKTIV, aber kein echter Erkenner gesetzt");
        assertEquals(List.of(), treffer(ProfilPruefstand.ECHT.apply(ProfilPruefstand.profilB()),
                ProfilPruefstand.negativkorpus()));
    }

    @Test
    void generator_echterErkenner_keinProfilFundMitProfilB() {
        if (!ECHT_AKTIV) {
            assertTrue(ProfilPruefstand.ECHT == null, "ECHT ist gesetzt, aber der Test ist abgeschaltet");
            return;
        }
        assertTrue(ProfilPruefstand.ECHT != null, "ECHT_AKTIV, aber kein echter Erkenner gesetzt");
        Function<String, List<Finding>> scan = ProfilPruefstand.ECHT.apply(ProfilPruefstand.profilB());
        List<String> texte = vollerLauf().texte();
        assertEquals(100_000, texte.size());
        int funde = 0;
        int erster = -1;
        for (int i = 0; i < texte.size(); i++) {
            int n = ProfilPruefstand.profilFunde(scan.apply(texte.get(i)));
            if (n > 0 && erster < 0) {
                erster = i;
            }
            funde += n;
        }
        assertEquals(0, funde, "Funde im Negativ-Generator (echter Erkenner), erster Text: " + erster);
    }

    // ------------------------------------------------------------------ Negativ-Generator

    private static ProfilNegativGenerator.Lauf vollerLauf;

    private static synchronized ProfilNegativGenerator.Lauf vollerLauf() {
        if (vollerLauf == null) {
            vollerLauf = ProfilNegativGenerator.lauf();
        }
        return vollerLauf;
    }

    @Test
    void generator_kennzahlen_100000Saetze_neunKategorienGleichmaessig() {
        ProfilNegativGenerator.Lauf lauf = vollerLauf();
        assertEquals(100_000, lauf.texte().size());
        assertEquals(ProfilNegativGenerator.ANZAHL, lauf.texte().size());
        assertEquals(lauf.texte().size(), lauf.basen().size());
        assertEquals(9, lauf.jeKategorie().length);
        int summe = 0;
        for (int i = 0; i < 9; i++) {
            assertTrue(lauf.jeKategorie()[i] >= 11_111,
                    "Kategorie selten: " + ProfilNegativGenerator.KATEGORIEN.get(i));
            summe += lauf.jeKategorie()[i];
        }
        assertEquals(100_000, summe);
        assertTrue(new HashSet<>(lauf.texte()).size() >= 10_000, "zu wenige verschiedene Saetze");
        for (String text : lauf.texte()) {
            assertFalse(text.isBlank());
        }
    }

    @Test
    void generator_istDeterministisch_gleicherSeedGleicheSaetze_ersteTexteSindPraefix() {
        ProfilNegativGenerator.Lauf a = ProfilNegativGenerator.lauf(ProfilNegativGenerator.SEED, 3000);
        ProfilNegativGenerator.Lauf b = ProfilNegativGenerator.lauf(ProfilNegativGenerator.SEED, 3000);
        assertTrue(a.texte().equals(b.texte()), "gleicher Seed, gleiche Saetze");
        ProfilNegativGenerator.Lauf c = ProfilNegativGenerator.lauf(ProfilNegativGenerator.SEED + 1, 3000);
        assertFalse(a.texte().equals(c.texte()), "anderer Seed muss andere Texte liefern");
        assertTrue(a.texte().equals(vollerLauf().texte().subList(0, 3000)), "Praefix des vollen Laufs");
    }

    @Test
    void generator_hunderttausendSaetze_referenzAuswerterFindetKeinenProfilFund() {
        Function<String, List<Finding>> scan = referenzB();
        List<String> texte = vollerLauf().texte();
        int funde = 0;
        int erster = -1;
        for (int i = 0; i < texte.size(); i++) {
            int n = ProfilPruefstand.profilFunde(scan.apply(texte.get(i)));
            if (n > 0 && erster < 0) {
                erster = i;
            }
            funde += n;
        }
        assertEquals(0, funde, "Funde im Negativ-Generator, erster Text: " + erster);
    }

    @Test
    void generator_jederFastTreffer_hatEinenGrundsatzDerTrifft_dieUebrigenKeinen() {
        Function<String, List<Finding>> scan = referenzB();
        ProfilNegativGenerator.Lauf lauf = vollerLauf();
        int ohneTreffer = 0;
        int fast = 0;
        for (int i = 0; i < lauf.texte().size(); i++) {
            String kategorie = ProfilNegativGenerator.KATEGORIEN.get(i % 9);
            String basis = lauf.basen().get(i);
            if (kategorie.startsWith("FAST_")) {
                fast++;
                if (ProfilPruefstand.profilFunde(scan.apply(basis)) == 0) {
                    ohneTreffer++;
                }
            } else {
                assertTrue(basis.isEmpty(), "Grundsatz ausserhalb der Fast-Treffer, Index " + i);
            }
        }
        int erwartetFast = 0;
        for (int i = 0; i < lauf.texte().size(); i++) {
            if (i % 9 >= 5) {
                erwartetFast++;
            }
        }
        assertEquals(erwartetFast, fast, "Zahl der Fast-Treffer");
        assertTrue(fast >= 44_444, "weniger als 44444 Fast-Treffer");
        assertEquals(0, ohneTreffer, "Fast-Treffer ohne treffenden Grundsatz");
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_allesIstFund_schlaegtImKorpusAn() {
        List<String> meldungen = treffer(allesIstFund(), ProfilPruefstand.negativkorpus());
        assertEquals(KORPUS_SAETZE_IST, meldungen.size(), "alle Saetze haben ein Wort, also einen Fund");
    }

    @Test
    void gegenprobe_teilwortTreffer_schlagenImKorpusUndImGeneratorAn() {
        Map<String, List<String>> korpus = ProfilPruefstand.negativkorpus();
        List<String> meldungen = treffer(teilwort(NADELN), korpus);
        assertTrue(meldungen.stream().filter(m -> m.startsWith("FASTTREFFER")).count() >= 20,
                "Teilwort-Treffer im Korpus zu wenige: " + meldungen.size());
        List<String> texte = vollerLauf().texte();
        int fastWort = 0;
        int fastPraefix = 0;
        Function<String, List<Finding>> scan = teilwort(NADELN);
        for (int i = 0; i < texte.size(); i++) {
            if (ProfilPruefstand.profilFunde(scan.apply(texte.get(i))) > 0) {
                if (i % 9 == 5) {
                    fastWort++;
                } else if (i % 9 == 6) {
                    fastPraefix++;
                }
            }
        }
        assertTrue(fastWort >= 3_000, "Teilwort-Treffer in FAST_WORT zu wenige: " + fastWort);
        assertTrue(fastPraefix >= 2_000, "Teilwort-Treffer in FAST_PRAEFIX zu wenige: " + fastPraefix);
    }

    @Test
    void gegenprobe_trefferOhneKontext_schlagenInDenKontextSaetzenAn() {
        Map<String, List<String>> korpus = ProfilPruefstand.negativkorpus();
        List<String> meldungen = treffer(teilwort(NADELN_OHNE_KONTEXT), korpus);
        assertTrue(meldungen.stream().filter(m -> m.startsWith("KONTEXT")).count() >= 20,
                "Treffer ohne Kontext im Korpus zu wenige: " + meldungen.size());
        List<String> texte = vollerLauf().texte();
        int fastKontext = 0;
        Function<String, List<Finding>> scan = teilwort(NADELN_OHNE_KONTEXT);
        for (int i = 8; i < texte.size(); i += 9) {
            if (ProfilPruefstand.profilFunde(scan.apply(texte.get(i))) > 0) {
                fastKontext++;
            }
        }
        assertTrue(fastKontext >= 9_000, "Treffer ohne Kontext in FAST_KONTEXT zu wenige: " + fastKontext);
    }

    // ------------------------------------------------------------------ Referenz-Ticket mit Profil B (AK-58)

    private static final class Stelle {
        final String wort;
        final int start;
        final String typ;
        final String art;

        Stelle(String wort, int start, String typ, String art) {
            this.wort = wort;
            this.start = start;
            this.typ = typ;
            this.art = art;
        }
    }

    @Test
    void referenzTicket_profilB_dieElfFundeUndZweiWoerterInEingebautenFunden() {
        String ticket = SynthetischeGeheimnisse.korpusText("referenz-ticket.txt");
        List<Finding> funde = referenzB().apply(ticket);
        List<Stelle> erwartet = List.of(
                new Stelle("ABR_Sachbearbeitung_RW", 170, "ROLLE", "muster"),
                new Stelle("GG-ABR-Export-Lesen", 204, "GRUPPE", "praefix"),
                new Stelle("ArvisPro", 261, "PROGRAMM", "wort"),
                new Stelle("srv-fs02", 293, "HOST", "praefix"),
                new Stelle("svc_abr_export", 389, "KONTO", "praefix"),
                new Stelle("SRV-APP07", 408, "HOST", "praefix"),
                new Stelle("ArvisPro", 451, "PROGRAMM", "wort"),
                new Stelle("dbsrv-ora01", 509, "HOST", "praefix"),
                new Stelle("dbsrv-ora01", 553, "HOST", "praefix"),
                new Stelle("ABR_STAGE", 598, "SCHEMA", "wort"),
                new Stelle("T_EXPORT_QUEUE", 617, "TABELLE", "muster"),
                new Stelle("svc_abr_export", 657, "KONTO", "praefix"),
                new Stelle("GG-ABR-Export-Schreiben", 761, "GRUPPE", "praefix"));
        assertEquals(erwartet.size(), funde.size(), "Zahl der Profil-Funde im Ticket");
        for (int i = 0; i < erwartet.size(); i++) {
            Stelle s = erwartet.get(i);
            Finding f = funde.get(i);
            assertEquals(s.start, f.start(), "Beginn, Fund " + i);
            assertEquals(s.start + s.wort.length(), f.end(), "Ende, Fund " + i);
            assertEquals(s.typ, f.type().name(), "Typ, Fund " + i);
            assertEquals("profil-" + s.art, f.source(), "Quelle, Fund " + i);
            assertTrue(ticket.substring(f.start(), f.end()).equals(s.wort), "Wort, Fund " + i);
        }
        // Von den 13 liegen ArvisPro im Laufwerkspfad [451,459) und srv-fs02 im UNC-Pfad [293,301) ganz in
        // eingebauten Funden (T-1 gemessen); es bleiben die elf Funde aus AK-58 Punkt 3.
        List<Finding> eingebaut = TextScanner.standard().scan(ticket);
        int frei = 0;
        for (Finding f : funde) {
            boolean ganzBedeckt = eingebaut.stream().anyMatch(e -> e.start() <= f.start() && f.end() <= e.end());
            if (!ganzBedeckt) {
                frei++;
            }
        }
        // Umgestellt durch server-hosts-erkennung T-5: alt: 11; neu: 10. dbsrv-ora01[553,564) in der
        // Verbindungszeile liegt jetzt ganz im eingebauten Fund HOST[553,576) (jdbc-host, Vorrang vor dem Profil,
        // AK-32); die uebrigen zehn Profil-Funde sind unveraendert.
        assertEquals(10, frei, "Zahl der Profil-Funde ausserhalb eingebauter Funde");
    }

    // ------------------------------------------------------------------ Grenzlast-Eingaben (AK-55)

    private static final String KOPF_PROFIL_MAX = "profil-version = 1\nprofil-name = Maximalprofil\n";

    @Test
    void maximalprofil_hatGenau2000EintraegeDavon1000MusterMitDreiSternen() {
        String profil = ProfilGrenzlastEingaben.profilMax();
        assertTrue(profil.startsWith(KOPF_PROFIL_MAX));
        int eintraege = 0;
        int muster = 0;
        Set<String> abschnitte = new HashSet<>();
        Set<String> einmalig = new HashSet<>();
        for (String zeile : profil.split("\n", -1)) {
            assertTrue(zeile.length() <= 512, "Zeile zu lang");
            if (zeile.startsWith("[")) {
                String typ = zeile.substring(1, zeile.length() - 1);
                assertTrue(typ.matches("[A-Z][A-Z0-9]{0,31}"), "Typname ungueltig");
                assertTrue(abschnitte.add(typ), "Abschnitt doppelt");
                continue;
            }
            for (String art : List.of("wort", "praefix", "muster")) {
                if (zeile.startsWith(art + " = ")) {
                    eintraege++;
                    String wert = zeile.substring(art.length() + 3);
                    assertTrue(einmalig.add(art + "|" + wert.toLowerCase(Locale.ROOT)), "Eintrag doppelt");
                    assertTrue(wert.length() <= 128, "Eintrag zu lang");
                    assertTrue(wert.matches("[A-Za-z0-9_*-]+"), "Zeichen im Eintrag");
                    assertFalse(wert.startsWith("-"), "Eintrag beginnt mit Bindestrich");
                    if (art.equals("muster")) {
                        muster++;
                        assertEquals(3, wert.chars().filter(c -> c == '*').count(), "Sterne je Muster");
                        assertTrue(wert.chars().filter(c -> c != '*').count() >= 2, "zu wenige feste Zeichen");
                        assertFalse(wert.endsWith("-"));
                    }
                }
            }
        }
        assertEquals(ProfilGrenzlastEingaben.EINTRAEGE, eintraege, "Zahl der Eintraege");
        assertEquals(ProfilGrenzlastEingaben.MUSTER, muster, "Zahl der Muster");
        assertTrue(profil.getBytes(StandardCharsets.UTF_8).length <= 262_144, "Datei zu gross");
        // Auswertungspfade: Faltung mit Ausnahmeliste und 127 verschiedene Praefixlaengen
        assertTrue(profil.contains("\nschreibweise = egal\nausser = "), "Abschnitt mit egal und ausser fehlt");
        Set<Integer> praefixLaengen = new HashSet<>();
        for (String zeile : profil.split("\n", -1)) {
            if (zeile.matches("praefix = a+Q")) {
                praefixLaengen.add(zeile.length() - "praefix = ".length());
            }
        }
        assertEquals(127, praefixLaengen.size(), "Zahl der Praefixlaengen a...aQ");
        assertEquals(2, Collections.min(praefixLaengen));
        assertEquals(128, Collections.max(praefixLaengen));
    }

    @Test
    void gegnerProfil2_hat2000MusterMitDreiSternen_mittelsegmentUndXAusDemVorrat() {
        String profil = ProfilGrenzlastEingaben.gegnerProfil2();
        Set<String> einmalig = new HashSet<>();
        int muster = 0;
        for (String zeile : profil.split("\n", -1)) {
            if (zeile.startsWith("muster = ")) {
                String wert = zeile.substring(9);
                muster++;
                assertTrue(einmalig.add(wert), "Muster doppelt");
                assertEquals(3, wert.chars().filter(c -> c == '*').count());
                assertTrue(wert.matches("a\\*a+[c-s]\\*a\\*b"), "Form des Musters");
                assertTrue(wert.length() <= 128);
            }
        }
        assertEquals(2_000, muster);
        assertTrue(profil.getBytes(StandardCharsets.UTF_8).length <= 262_144, "Datei zu gross");
    }

    @Test
    void gegnerProfil_hat2000LangeMusterMitDreiSternen_alleMitAnfangUndEndeBeiA() {
        String profil = ProfilGrenzlastEingaben.gegnerProfil();
        Set<String> einmalig = new HashSet<>();
        int muster = 0;
        for (String zeile : profil.split("\n", -1)) {
            if (zeile.startsWith("muster = ")) {
                String wert = zeile.substring(9);
                muster++;
                assertTrue(einmalig.add(wert), "Muster doppelt");
                assertEquals(3, wert.chars().filter(c -> c == '*').count());
                assertTrue(wert.startsWith("a") && wert.endsWith("*b"));
                assertTrue(wert.length() <= 128);
            }
        }
        assertEquals(2_000, muster);
        assertTrue(profil.getBytes(StandardCharsets.UTF_8).length <= 262_144, "Datei zu gross");
    }

    @Test
    void gegnerProfilFaltung_hat2000GrossgeschriebeneMusterImAbschnittMitEgal() {
        String profil = ProfilGrenzlastEingaben.gegnerProfilFaltung();
        assertTrue(profil.contains("\n[GEGNERFALTUNG]\nschreibweise = egal\n"), "Abschnitt mit egal");
        Set<String> einmalig = new HashSet<>();
        for (String zeile : profil.split("\n", -1)) {
            if (zeile.startsWith("muster = ")) {
                String wert = zeile.substring(9);
                assertTrue(einmalig.add(wert.toLowerCase(Locale.ROOT)), "Muster doppelt (ohne Schreibweise)");
                assertEquals(3, wert.chars().filter(c -> c == '*').count());
                assertTrue(wert.matches("A\\*A+[C-S]\\*A\\*B"), "Form des Musters");
                assertTrue(wert.length() <= 128);
            }
        }
        assertEquals(2_000, einmalig.size());
        assertTrue(profil.getBytes(StandardCharsets.UTF_8).length <= 262_144, "Datei zu gross");
    }

    @Test
    void gegnerProfilSonderfach_hat2000MusterMitStern_FragezeichenOderRaute_amAnfang() {
        String profil = ProfilGrenzlastEingaben.gegnerProfilSonderfach();
        Set<String> einmalig = new HashSet<>();
        int[] jeAnfang = new int[3];
        for (String zeile : profil.split("\n", -1)) {
            if (zeile.startsWith("muster = ")) {
                String wert = zeile.substring(9);
                assertTrue(einmalig.add(wert), "Muster doppelt");
                assertTrue(wert.matches("[*?#]a+[c-s]\\*a\\*b"), "Form des Musters");
                jeAnfang["*?#".indexOf(wert.charAt(0))]++;
                long sterne = wert.chars().filter(c -> c == '*').count();
                assertTrue(sterne <= 3, "mehr als drei Sterne");
                assertTrue(wert.length() <= 128);
            }
        }
        assertEquals(2_000, einmalig.size());
        for (int n : jeAnfang) {
            assertTrue(n >= 600, "Anfangszeichen selten: " + n);
        }
        assertTrue(profil.getBytes(StandardCharsets.UTF_8).length <= 262_144, "Datei zu gross");
    }

    /** Wertet eine Eingabe am Referenz-Auswerter aus (voll oder an der Stichprobe) und prueft die Fundzahl. */
    private static void pruefeEingabe(ProfilGrenzlastEingaben.Eingabe e,
            Map<String, Function<String, List<Finding>>> scanner) {
        assertEquals(ProfilGrenzlastEingaben.LAENGE, e.text().length(), "Laenge, " + e.name());
        Function<String, List<Finding>> scan = scanner.computeIfAbsent(e.profil(),
                p -> ProfilPruefstand.REFERENZ.apply(p.getBytes(StandardCharsets.UTF_8)));
        if (e.stichprobe() == null) {
            assertEquals(e.funde(), ProfilPruefstand.profilFunde(scan.apply(e.text())), "Fundzahl, " + e.name());
        } else {
            assertTrue(e.text().startsWith(e.stichprobe()), "Stichprobe ist kein Anfangsstueck, " + e.name());
            assertEquals(e.stichprobeFunde(), ProfilPruefstand.profilFunde(scan.apply(e.stichprobe())),
                    "Fundzahl der Stichprobe, " + e.name());
        }
    }

    @Test
    void eingaben_elfMitSchrankeUndErwarteterFundzahl_nachDemReferenzAuswerter() {
        List<ProfilGrenzlastEingaben.Eingabe> eingaben = ProfilGrenzlastEingaben.eingaben();
        assertEquals(11, eingaben.size());
        Map<String, Function<String, List<Finding>>> scanner = new HashMap<>();
        int ausStichprobe = 0;
        for (ProfilGrenzlastEingaben.Eingabe e : eingaben) {
            pruefeEingabe(e, scanner);
            assertEquals(ProfilPruefstand.sha256(ProfilGrenzlastEingaben.profilMax()), ProfilPruefstand.sha256(
                    e.profil()), "Eingabe mit Schranke nicht gegen das Maximalprofil: " + e.name());
            if (e.stichprobe() != null) {
                ausStichprobe++;
            }
        }
        // Nur die Eingabe mit dem teuren Musterpfad (volles Fach) wird am Referenz-Auswerter stichprobenweise belegt
        assertEquals(1, ausStichprobe, "Zahl der Eingaben mit Stichprobe");
        assertEquals(10_000, eingaben.get(1).funde());
        assertEquals(45_454, eingaben.get(10).funde());
    }

    @Test
    void gegnerEingaben_vierOhneSchranke_erwartetNullFunde_nachDemReferenzAuswerter() {
        List<ProfilGrenzlastEingaben.Eingabe> gegner = ProfilGrenzlastEingaben.gegnerEingaben();
        assertEquals(4, gegner.size());
        assertEquals(gegner.get(0), ProfilGrenzlastEingaben.gegnerEingabe());
        Map<String, Function<String, List<Finding>>> scanner = new HashMap<>();
        Set<String> profile = new HashSet<>();
        for (ProfilGrenzlastEingaben.Eingabe e : gegner) {
            pruefeEingabe(e, scanner);
            assertEquals(0, e.funde(), "Gegner-Fall mit Funden: " + e.name());
            assertTrue(e.stichprobe() != null, "Gegner-Fall ohne Stichprobe: " + e.name());
            assertTrue(profile.add(e.profil()), "Gegnerprofil doppelt: " + e.name());
            assertFalse(e.profil().equals(ProfilGrenzlastEingaben.profilMax()), "Gegner-Fall mit Maximalprofil");
        }
        // keine Eingabe steht in beiden Listen
        for (ProfilGrenzlastEingaben.Eingabe e : ProfilGrenzlastEingaben.eingaben()) {
            assertTrue(gegner.stream().noneMatch(g -> g.name().equals(e.name())), "Name in beiden Listen");
        }
    }

    @Test
    void eingaben_gegenprobe_einAuswerterOhneFundOderOhneKontextVerfehltDieErwartung() {
        List<ProfilGrenzlastEingaben.Eingabe> eingaben = ProfilGrenzlastEingaben.eingaben();
        ProfilGrenzlastEingaben.Eingabe einFundJe100 = eingaben.get(1);
        assertNotEquals(0, einFundJe100.funde());
        assertEquals(0, ProfilPruefstand.profilFunde(teilwort(List.of("gibtEsNicht")).apply(einFundJe100.text())),
                "ein Auswerter ohne Fund");
        // ohne das Fundwort im Profil bleibt der Satz ohne Fund
        String ohneFundwort = ProfilGrenzlastEingaben.profilMax().replace(
                "wort = " + ProfilGrenzlastEingaben.FUNDWORT, "wort = AnderesWortQ8");
        Function<String, List<Finding>> scan = ProfilPruefstand.REFERENZ.apply(
                ohneFundwort.getBytes(StandardCharsets.UTF_8));
        assertEquals(0, ProfilPruefstand.profilFunde(scan.apply(einFundJe100.text())));
        // mit Kontext "Schema" und dem Kontextziel gaebe es einen Fund; ohne Kontextwort davor keinen
        Function<String, List<Finding>> normal = ProfilPruefstand.REFERENZ.apply(
                ProfilGrenzlastEingaben.profilMax().getBytes(StandardCharsets.UTF_8));
        assertEquals(1, ProfilPruefstand.profilFunde(normal.apply("Schema " + ProfilGrenzlastEingaben.KONTEXTZIEL)));
        assertEquals(0, ProfilPruefstand.profilFunde(normal.apply("Datei " + ProfilGrenzlastEingaben.KONTEXTZIEL)));
    }

    // ------------------------------------------------------------------ Profile

    @Test
    void profile_aUndB_habenDieErwartetenAbschnitteUndEintraege() {
        String a = ProfilPruefstand.text("profil-a.txt");
        assertEquals(1, a.lines().filter(z -> z.startsWith("wort = ")).count());
        String b = ProfilPruefstand.text("profil-b.txt");
        List<String> abschnitte = b.lines().filter(z -> z.startsWith("[")).toList();
        assertEquals(List.of("[PROGRAMM]", "[KONTO]", "[ROLLE]", "[GRUPPE]", "[HOST]", "[SCHEMA]", "[TABELLE]"),
                abschnitte);
        long eintraege = b.lines().filter(z -> z.startsWith("wort = ") || z.startsWith("praefix = ")
                || z.startsWith("muster = ")).count();
        assertEquals(9, eintraege, "Zahl der Eintraege in Profil B");
        assertFalse(b.contains("domaene"), "Profil B enthaelt die Art domaene nicht");
    }

    // ------------------------------------------------------------------ Siegel

    @Test
    void siegel_korpusProfileGeneratorUndEingabenSindEingefroren() {
        List<String> alle = new ArrayList<>();
        List<ProfilGrenzlastEingaben.Eingabe> alleEingaben = new ArrayList<>(ProfilGrenzlastEingaben.eingaben());
        alleEingaben.addAll(ProfilGrenzlastEingaben.gegnerEingaben());
        for (ProfilGrenzlastEingaben.Eingabe e : alleEingaben) {
            String probe = e.stichprobe() == null ? "voll"
                    : ProfilPruefstand.sha256(e.stichprobe()) + "," + e.stichprobeFunde();
            alle.add(e.name() + "|" + e.funde() + "|" + ProfilPruefstand.sha256(e.text()) + "|"
                    + ProfilPruefstand.sha256(e.profil()) + "|" + probe);
        }
        List<String> soll = List.of(
                "Negativkorpus=" + SIEGEL_NEGATIVKORPUS, "Profil A=" + SIEGEL_PROFIL_A,
                "Profil B=" + SIEGEL_PROFIL_B, "Generator-Saetze=" + SIEGEL_GENERATOR_TEXTE,
                "Grundsaetze=" + SIEGEL_GENERATOR_BASEN, "Maximalprofil=" + SIEGEL_PROFIL_MAX,
                "Gegnerprofil=" + SIEGEL_PROFIL_GEGNER, "Gegnerprofil Zwei=" + SIEGEL_PROFIL_GEGNER2,
                "Gegnerprofil Faltung=" + SIEGEL_PROFIL_GEGNER_FALTUNG,
                "Gegnerprofil Sonderfach=" + SIEGEL_PROFIL_GEGNER_SONDERFACH,
                "Eingaben=" + SIEGEL_EINGABEN);
        List<String> ist = List.of(
                "Negativkorpus=" + ProfilPruefstand.sha256(ProfilPruefstand.text("negativkorpus.txt")),
                "Profil A=" + ProfilPruefstand.sha256(ProfilPruefstand.text("profil-a.txt")),
                "Profil B=" + ProfilPruefstand.sha256(ProfilPruefstand.text("profil-b.txt")),
                "Generator-Saetze=" + ProfilPruefstand.sha256Ueber(vollerLauf().texte()),
                "Grundsaetze=" + ProfilPruefstand.sha256Ueber(vollerLauf().basen()),
                "Maximalprofil=" + ProfilPruefstand.sha256(ProfilGrenzlastEingaben.profilMax()),
                "Gegnerprofil=" + ProfilPruefstand.sha256(ProfilGrenzlastEingaben.gegnerProfil()),
                "Gegnerprofil Zwei=" + ProfilPruefstand.sha256(ProfilGrenzlastEingaben.gegnerProfil2()),
                "Gegnerprofil Faltung=" + ProfilPruefstand.sha256(ProfilGrenzlastEingaben.gegnerProfilFaltung()),
                "Gegnerprofil Sonderfach="
                        + ProfilPruefstand.sha256(ProfilGrenzlastEingaben.gegnerProfilSonderfach()),
                "Eingaben=" + ProfilPruefstand.sha256Ueber(alle));
        assertEquals(soll, ist, "Siegel");
    }

    @Test
    void siegel_selbsttest_eineAenderungFaelltAuf() {
        String text = ProfilPruefstand.text("negativkorpus.txt");
        assertEquals(64, ProfilPruefstand.sha256(text).length());
        assertNotEquals(ProfilPruefstand.sha256(text), ProfilPruefstand.sha256(text + "x"));
        assertNotEquals(ProfilPruefstand.sha256(text), ProfilPruefstand.sha256(text.replaceFirst("Server", "Dienst")));
        List<String> texte = List.of("a", "b");
        assertNotEquals(ProfilPruefstand.sha256Ueber(texte), ProfilPruefstand.sha256Ueber(List.of("ab")));
        assertNotEquals(ProfilPruefstand.sha256Ueber(texte), ProfilPruefstand.sha256Ueber(List.of("a", "c")));
    }
}
