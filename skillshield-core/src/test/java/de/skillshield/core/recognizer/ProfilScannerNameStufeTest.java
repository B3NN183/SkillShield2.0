package de.skillshield.core.recognizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeNamen;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.name.NameRecognizer;
import de.skillshield.core.recognizer.name.NameTypen;
import java.io.IOException;
import java.io.InputStream;
import java.util.BitSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die NAME-Stufe hinter Profil und eigenen Begriffen im {@link ProfilScanner} (Plan personennamen-erkennung, Kapitel
 * 1.1, D-11; Anforderung AK-15): Ein Profil- oder Begriffs-Fund ueber einem NAME-Kandidaten bleibt feldgleich, der
 * Kandidat wird zugeschnitten (Rest mit Buchstaben ungekuerzt, Rest ohne Buchstaben entfaellt); ohne NAME-Kandidaten
 * ist das Ergebnis das der Profil- und Begriffs-Stufe; die Fehlerindizes sind 14 (Profil) und 15 (Begriffe).
 * Die Namen stammen aus {@link SynthetischeNamen}; Meldungen nennen nie einen Text.
 */
class ProfilScannerNameStufeTest {

    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String ANNA = SynthetischeNamen.ANNA;
    private static final FindingType PROGRAMM = new FindingType("PROGRAMM");
    private static final String PRUEFSUMME = "ab".repeat(32);
    private static final Recognizer KEIN_PROFIL = text -> List.of();

    private static Recognizer fest(Finding... funde) {
        List<Finding> liste = List.of(funde);
        return text -> liste;
    }

    private static Finding profilFund(String text, String teil) {
        int start = text.indexOf(teil);
        assertTrue(start >= 0, "Testtext passt nicht zum Fund");
        return new Finding(PROGRAMM, teil, start, start + teil.length(), 0.95, "profil-wort");
    }

    private static Recognizer begriffe(String... woerter) {
        EigeneBegriffe e = EigeneBegriffe.leer();
        for (String w : woerter) {
            e = e.mitBegriff(w, "PROGRAMM", "Programm");
        }
        return e.erkenner().orElseThrow();
    }

    private static Recognizer profil(String datei) {
        try (InputStream in = ProfilScannerNameStufeTest.class.getResourceAsStream("/de/skillshield/core/profil/"
                + datei)) {
            return ProfilLeser.lesen(in.readAllBytes(), PRUEFSUMME).erkenner();
        } catch (IOException e) {
            throw new IllegalStateException("Ressource nicht lesbar");
        }
    }

    private static List<String> werte(List<Finding> funde) {
        return funde.stream().map(Finding::originalValue).toList();
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        for (Finding f : funde) {
            bits.set(f.start(), f.end());
        }
        return bits;
    }

    // ------------------------------------------------------------------ Profil vor NAME

    @Test
    void profilFundUeberDemName_bleibtFeldgleich_keinNameFund() {
        String text = "Herr " + B + " ruft an";
        Finding profil = profilFund(text, B);
        List<Finding> ergebnis = new ProfilScanner(TextScanner.standard(), fest(profil)).scan(text);
        assertEquals(List.of(profil), ergebnis, "nur der Profil-Fund, feldgleich");
        // ohne Profil ist derselbe Text ein NAME-Fund
        List<Finding> ohne = new ProfilScanner(TextScanner.standard(), KEIN_PROFIL).scan(text);
        assertEquals(1, ohne.size());
        assertEquals(NameTypen.NAME, ohne.get(0).type());
        assertEquals(B, ohne.get(0).originalValue());
    }

    @Test
    void profilFundTeilweiseImName_derRestMitBuchstabenBleibtUngekuerzt() {
        String text = "Herr " + ANNA + " " + B + " ruft an";
        Finding profil = profilFund(text, B);
        List<Finding> ergebnis = new ProfilScanner(TextScanner.standard(), fest(profil)).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(ANNA + " ", ergebnis.get(0).originalValue(), "Rest vor dem Profil-Fund, ungekuerzt");
        assertEquals(NameTypen.NAME, ergebnis.get(0).type());
        assertEquals(NameRecognizer.QUELLE_ANREDE, ergebnis.get(0).source());
        assertEquals(profil, ergebnis.get(1), "Profil-Fund feldgleich");
        assertEquals(abdeckung(List.of(new Finding(NameTypen.NAME, ANNA + " " + B, 5, 5 + ANNA.length() + 1
                + B.length(), 0.9, "name-anrede"))), abdeckung(ergebnis), "jede Position bleibt geschuetzt");
    }

    @Test
    void begriffsFundUeberDemName_bleibtEinBegriffsFund_mitProfilDavor() {
        String text = "Herr " + B + " und ArvisPro";
        List<Finding> ergebnis = new ProfilScanner(TextScanner.standard(), profil("profil-a.txt"),
                begriffe(B)).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(PROGRAMM, ergebnis.get(0).type());
        assertEquals(EigeneBegriffe.QUELLE, ergebnis.get(0).source(), "der gemerkte Begriff gewinnt gegen NAME");
        assertEquals(B, ergebnis.get(0).originalValue());
        assertEquals("ArvisPro", ergebnis.get(1).originalValue());
        assertEquals(PROGRAMM, ergebnis.get(1).type());
    }

    @Test
    void begriffeOhneProfilDatei_gleicheLueckenregel() {
        String text = "Frau " + ANNA + " " + B;
        List<Finding> ergebnis = new ProfilScanner(TextScanner.standard(), KEIN_PROFIL, begriffe(B)).scan(text);
        assertEquals(List.of(ANNA + " ", B), werte(ergebnis));
        assertEquals(NameTypen.NAME, ergebnis.get(0).type());
        assertEquals(EigeneBegriffe.QUELLE, ergebnis.get(1).source());
    }

    @Test
    void profilUndBegriffeFangenNameKandidatenEin_restOhneBuchstabeEntfaellt() {
        String text = "Satz Aaaaa , Bbbbb Ende";
        int a = text.indexOf("Aaaaa");
        int b = text.indexOf("Bbbbb");
        Finding kandidat = new Finding(NameTypen.NAME, text.substring(a, b + 5), a, b + 5, 0.9, "name-anrede");
        TextScanner basis = new TextScanner(List.of(fest(kandidat)));
        Finding profil = profilFund(text, "Aaaaa");
        Finding begriff = new Finding(PROGRAMM, "Bbbbb", b, b + 5, 0.95, EigeneBegriffe.QUELLE);
        List<Finding> ergebnis = new ProfilScanner(basis, fest(profil), fest(begriff)).scan(text);
        assertEquals(List.of(profil, begriff), ergebnis, "Rest ' , ' hat keinen Buchstaben und entfaellt");
        // ohne die Profil-Stufe bleibt der Rest, weil ein Buchstabe dabei ist
        List<Finding> nur = new ProfilScanner(basis, fest(profil)).scan(text);
        assertEquals(List.of("Aaaaa", " , Bbbbb"), werte(nur));
    }

    // ------------------------------------------------------------------ Ohne NAME-Kandidaten

    @Test
    void ohneNameKandidaten_istDasErgebnisDerProfilUndBegriffsStufe() {
        String text = "Siehe ArvisPro und http://wiki.kv-beispiel.example/Seite, " + B + " bleibt frei";
        Recognizer profil = profil("profil-a.txt");
        Recognizer eigene = begriffe(B);
        assertEquals(NameStand.altMitProfil(profil).apply(text),
                new ProfilScanner(TextScanner.standard(), profil).scan(text));
        assertEquals(NameStand.altMitProfilUndBegriffen(profil, eigene).apply(text),
                new ProfilScanner(TextScanner.standard(), profil, eigene).scan(text));
        assertEquals(NameStand.altMitProfilUndBegriffen(null, eigene).apply(text),
                new ProfilScanner(TextScanner.standard(), KEIN_PROFIL, eigene).scan(text));
    }

    @Test
    void mitStandardOhneName_istDerProfilScannerDerBisherige() {
        String text = "Herr " + B + " und ArvisPro, " + ANNA + " " + B;
        Recognizer profil = profil("profil-a.txt");
        assertEquals(NameStand.altMitProfil(profil).apply(text),
                new ProfilScanner(NameStand.standardOhneName(), profil).scan(text));
    }

    // ------------------------------------------------------------------ Fehlerindex

    @Test
    void fehlerIndex_profilVierzehn_begriffeFuenfzehn() {
        Recognizer wirft = text -> {
            throw new IllegalArgumentException("Herr " + B);
        };
        IllegalStateException a = assertThrows(IllegalStateException.class,
                () -> new ProfilScanner(TextScanner.standard(), wirft).scan("x"));
        assertEquals("Erkenner an Index 14 fehlgeschlagen: java.lang.IllegalArgumentException", a.getMessage());
        IllegalStateException b = assertThrows(IllegalStateException.class,
                () -> new ProfilScanner(TextScanner.standard(), KEIN_PROFIL, wirft).scan("x"));
        assertEquals("Erkenner an Index 15 fehlgeschlagen: java.lang.IllegalArgumentException", b.getMessage());
        assertEquals(14, TextScanner.standard().recognizers().size());
        assertEquals(15, new ProfilScanner(TextScanner.standard(), KEIN_PROFIL).recognizers().size());
        assertEquals("ProfilScanner[erkenner=15]",
                new ProfilScanner(TextScanner.standard(), KEIN_PROFIL).toString());
    }
}
