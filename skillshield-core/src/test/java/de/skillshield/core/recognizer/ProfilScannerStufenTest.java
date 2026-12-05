package de.skillshield.core.recognizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die letzte Lueckenstufe von {@link ProfilScanner} (Plan eigene-begriffe T-3, Nachtrag zu T-1 Punkt 1; Anforderung
 * AK-33 bis AK-37): der Konstruktor mit drei Argumenten, {@code null} als keine Stufe, der Index in der Meldung
 * einer gekapselten Ausnahme je Stufe, die Lueckenregel je Stufe (Begriff in einem frueheren Fund, Profil vor
 * eigenen Begriffen, Teilueberlappung nach G-11, Geheimnis-Funde unveraendert). Der Zwei-Argument-Weg belegt
 * {@code ProfilScannerDifferenzTest} gegen die eingefrorene Kopie. Vergleiche von Fundlisten laufen als
 * {@code assertTrue(equals, Fall-ID)}.
 */
class ProfilScannerStufenTest {

    private static final String PRUEFSUMME = "ab".repeat(32);
    private static final Recognizer KEIN_PROFIL = text -> {
        java.util.Objects.requireNonNull(text, "text");
        return List.of();
    };

    private static byte[] ressource(String name) {
        try (InputStream in = ProfilScannerStufenTest.class.getResourceAsStream("/de/skillshield/core/profil/"
                + name)) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Ressource nicht lesbar");
        }
    }

    private static Recognizer profil(String datei) {
        return ProfilLeser.lesen(ressource(datei), PRUEFSUMME).erkenner();
    }

    private static Recognizer begriffe(byte[] inhalt) {
        return EigeneBegriffe.lesen(inhalt).orElseThrow().erkenner().orElseThrow();
    }

    private static ProfilScanner mit(Recognizer profil, byte[] inhalt) {
        return new ProfilScanner(TextScanner.standard(), profil == null ? KEIN_PROFIL : profil, begriffe(inhalt));
    }

    private static ProfilScanner ohne(Recognizer profil) {
        return new ProfilScanner(TextScanner.standard(), profil == null ? KEIN_PROFIL : profil);
    }

    private static List<Finding> eigene(List<Finding> funde) {
        List<Finding> l = new ArrayList<>();
        for (Finding f : funde) {
            if (EigeneBegriffe.QUELLE.equals(f.source())) {
                l.add(f);
            }
        }
        return l;
    }

    private static boolean obermenge(List<Finding> neu, List<Finding> alt) {
        return neu.containsAll(alt);
    }

    // ------------------------------------------------------------------ Konstruktor

    @Test
    void konstruktorMitDreiArgumenten_pruefeArgumente() {
        TextScanner basis = TextScanner.standard();
        NullPointerException a = assertThrows(NullPointerException.class,
                () -> new ProfilScanner(null, KEIN_PROFIL, KEIN_PROFIL));
        assertEquals("basis", a.getMessage());
        NullPointerException b = assertThrows(NullPointerException.class,
                () -> new ProfilScanner(basis, null, KEIN_PROFIL));
        assertEquals("profil", b.getMessage());
        NullPointerException c = assertThrows(NullPointerException.class,
                () -> new ProfilScanner(basis, null));
        assertEquals("profil", c.getMessage());
    }

    @Test
    void recognizers_nennenBeideStufenInReihenfolge_nullBegriffeIstKeineStufe() {
        TextScanner basis = TextScanner.standard();
        Recognizer p = profil("profil-a.txt");
        Recognizer b = begriffe(EigeneBegriffeTestdaten.e1());
        ProfilScanner drei = new ProfilScanner(basis, p, b);
        assertEquals(basis.recognizers().size() + 2, drei.recognizers().size());
        assertTrue(drei.recognizers().get(basis.recognizers().size()) == p, "Profil-Stufe");
        assertTrue(drei.recognizers().get(basis.recognizers().size() + 1) == b, "Begriffe-Stufe");
        ProfilScanner nullStufe = new ProfilScanner(basis, p, null);
        ProfilScanner zwei = new ProfilScanner(basis, p);
        assertTrue(nullStufe.recognizers().equals(zwei.recognizers()), "null ist keine Stufe");
        assertEquals(zwei.toString(), nullStufe.toString());
        assertEquals("ProfilScanner[erkenner=" + (basis.recognizers().size() + 2) + "]", drei.toString());
    }

    @Test
    void nullAlsBegriffe_liefertGenauDasErgebnisDesZweiArgumentWegs() {
        Recognizer p = profil("profil-a.txt");
        ProfilScanner nullStufe = new ProfilScanner(TextScanner.standard(), p, null);
        ProfilScanner zwei = ohne(p);
        String[] texte = {"", "ArvisPro startet", "Passwort: Sommer2026! auf srv-fs02.kvbsp.local", "mail@example.org",
            "D:\\Apps\\ArvisPro\\logs\\export.log 192.0.2.47"};
        for (int i = 0; i < texte.length; i++) {
            assertTrue(nullStufe.scan(texte[i]).equals(zwei.scan(texte[i])), "Text " + i);
        }
        assertThrows(NullPointerException.class, () -> nullStufe.scan(null));
    }

    @Test
    void scanNull_wirftNullPointerMitText() {
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> mit(null, EigeneBegriffeTestdaten.e1()).scan(null));
        assertEquals("text", e.getMessage());
    }

    // ------------------------------------------------------------------ Ausnahmen je Stufe

    @Test
    void ausnahmeDerBegriffeStufe_trageIndexUndKlassennamenOhneInhaltUndOhneUrsache() {
        TextScanner basis = TextScanner.standard();
        String marke = EigeneBegriffeTestdaten.MARKE;
        Recognizer wirft = text -> {
            throw new IllegalArgumentException(marke + text);
        };
        ProfilScanner s = new ProfilScanner(basis, KEIN_PROFIL, wirft);
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> s.scan("Text mit " + marke));
        assertEquals("Erkenner an Index " + (basis.recognizers().size() + 1) + " fehlgeschlagen: "
                + IllegalArgumentException.class.getName(), e.getMessage());
        assertNull(e.getCause());
        assertEquals(0, e.getSuppressed().length);
        // die Profil-Stufe behaelt ihren bisherigen Index
        ProfilScanner p = new ProfilScanner(basis, wirft, null);
        IllegalStateException e0 = assertThrows(IllegalStateException.class, () -> p.scan("Text"));
        assertEquals("Erkenner an Index " + basis.recognizers().size() + " fehlgeschlagen: "
                + IllegalArgumentException.class.getName(), e0.getMessage());
    }

    @Test
    void fehlerhafteKandidatenDerBegriffeStufe_werdenAbgelehnt() {
        TextScanner basis = TextScanner.standard();
        ProfilScanner nullListe = new ProfilScanner(basis, KEIN_PROFIL, text -> null);
        assertThrows(NullPointerException.class, () -> nullListe.scan("abc def"));
        Recognizer falsch = text -> List.of(new Finding(new FindingType("PROGRAMM"), "zzz", 0, 3, 0.95,
                EigeneBegriffe.QUELLE));
        ProfilScanner s = new ProfilScanner(basis, KEIN_PROFIL, falsch);
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> s.scan("abc def"));
        assertTrue(!e.getMessage().contains("zzz"), "Fundwert in der Meldung");
    }

    // ------------------------------------------------------------------ AK-34, G-3

    @Test
    void ak34_wortInEinemFruehrenFund_derFruehereFundBleibtUnveraendert_keinEigenerFund() {
        String[] texte = {"D:\\Apps\\ArvisPro\\logs\\export.log", "https://wiki.kvbsp.local/ArvisPro",
            "arvis@ArvisPro.example", "Dienst SRV-APP07.kvbsp.local:1521 antwortet", "/opt/ArvisPro/bin/start"};
        for (int i = 0; i < texte.length; i++) {
            List<Finding> alt = ohne(null).scan(texte[i]);
            List<Finding> neu = mit(null, EigeneBegriffeTestdaten.e1()).scan(texte[i]);
            assertTrue(!alt.isEmpty(), "Bestand findet etwas in Text " + i);
            assertTrue(neu.equals(alt), "Fundliste unveraendert in Text " + i);
            assertTrue(eigene(neu).isEmpty(), "eigener Fund in Text " + i);
        }
    }

    // ------------------------------------------------------------------ AK-36 Vorrang des Profils

    @Test
    void ak36_profilA_dasselbeWortInBeiden_genauEinFundMitDerQuelleDesProfils() {
        String text = "Seit dem Update von ArvisPro kann man nicht drucken.";
        List<Finding> funde = mit(profil("profil-a.txt"), EigeneBegriffeTestdaten.e1()).scan(text);
        assertEquals(1, funde.size());
        assertEquals("profil-wort", funde.get(0).source());
        assertEquals("PROGRAMM", funde.get(0).type().name());
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        assertTrue(p.text().equals("Seit dem Update von [[PROGRAMM_1]] kann man nicht drucken."), "Platzhalter");
    }

    @Test
    void ak36_typkonflikt_dasselbeWortMitAnderemTypUnterDenEigenenBegriffen_gilt_derTypDesProfils() {
        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("ArvisPro", "HOST", "Server").inhalt();
        String text = "ArvisPro startet";
        List<Finding> funde = mit(profil("profil-a.txt"), inhalt).scan(text);
        assertEquals(1, funde.size());
        assertEquals("PROGRAMM", funde.get(0).type().name());
        assertEquals("profil-wort", funde.get(0).source());
        // anders geschrieben trifft das Profil nicht (schreibweise genau), der eigene Begriff schon
        List<Finding> klein = mit(profil("profil-a.txt"), inhalt).scan("arvispro startet");
        assertEquals(1, klein.size());
        assertEquals("HOST", klein.get(0).type().name());
        assertEquals(EigeneBegriffe.QUELLE, klein.get(0).source());
    }

    @Test
    void ak36_profilA_alleFundeDesProfilsBleibenUndEigeneKommenDazu() {
        String text = "ArvisPro und SRV-APP07 und svc_abr_export, dazu arvispro.";
        List<Finding> ohneBegriffe = ohne(profil("profil-a.txt")).scan(text);
        List<Finding> neu = mit(profil("profil-a.txt"), EigeneBegriffeTestdaten.inhalt(
                EigeneBegriffeTestdaten.satz500())).scan(text);
        assertTrue(obermenge(neu, ohneBegriffe), "Obermenge");
        assertEquals(ohneBegriffe.size() + 3, neu.size());
        assertTrue(eigene(neu).stream().allMatch(f -> f.confidence() == 0.95), "Konfidenz");
    }

    // ------------------------------------------------------------------ AK-37

    @Test
    void ak37_geheimnisFundeBleiben_einBegriffImPasswortAendertNichts() {
        String text = "Passwort: Sommer2026! gilt";
        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("Sommer2026", "BEGRIFF", "Sonstiger Begriff").inhalt();
        List<Finding> alt = ohne(null).scan(text);
        List<Finding> neu = mit(null, inhalt).scan(text);
        assertTrue(alt.stream().anyMatch(f -> f.type().name().equals("PASSWORT")), "PASSWORT-Fund vorhanden");
        assertTrue(neu.equals(alt), "unveraenderte Fundliste");
        assertTrue(eigene(neu).isEmpty(), "eigener Fund im Passwort");
    }

    @Test
    void ak32_obermengeBeiBegriffNebenFremdenFunden_keinFruehererFundAendertSich() {
        String text = "Server SRV-APP07 (192.0.2.47) mit mail@example.org und ArvisPro, Token ghp_ nein.";
        List<Finding> alt = ohne(profil("profil-b.txt")).scan(text);
        List<Finding> neu = mit(profil("profil-b.txt"), EigeneBegriffeTestdaten.e1()).scan(text);
        assertTrue(obermenge(neu, alt), "Obermenge mit Profil B");
        for (Finding f : neu) {
            if (!alt.contains(f)) {
                assertEquals(EigeneBegriffe.QUELLE, f.source());
            }
        }
    }

    // ------------------------------------------------------------------ G-11

    @Test
    void g11_teilueberlappung_derFruehereFundBleibt_dasStueckAusserhalbBleibtMitEigenemTyp() {
        byte[] inhalt = EigeneBegriffe.leer().mitBegriff("ArvisPro-192", "PROGRAMM", "Programm").inhalt();
        String text = "Der ArvisPro-192.0.2.47 laeuft";
        List<Finding> alt = ohne(null).scan(text);
        List<Finding> neu = mit(null, inhalt).scan(text);
        assertTrue(!alt.isEmpty() && alt.get(0).type().name().equals("IP"), "Bestand findet die IP");
        assertTrue(obermenge(neu, alt), "frueherer Fund unveraendert");
        List<Finding> eigene = eigene(neu);
        assertEquals(1, eigene.size());
        assertEquals("PROGRAMM", eigene.get(0).type().name());
        assertTrue(eigene.get(0).end() <= alt.get(0).start(), "Stueck liegt vor dem frueheren Fund");
        assertEquals(4, eigene.get(0).start());
    }
}
