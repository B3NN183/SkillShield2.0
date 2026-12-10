package de.skillshield.core.recognizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeGeheimnisse;
import de.skillshield.core.SynthetischeKvNummern;
import de.skillshield.core.SynthetischeTelefon;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;
import de.skillshield.core.recognizer.server.ServerTypen;
import de.skillshield.core.recognizer.telefon.TelefonRecognizer;
import de.skillshield.core.recognizer.telefon.TelefonTypen;
import de.skillshield.core.reidentify.Reidentifier;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die letzte Lueckenstufe des {@link TextScanner} fuer den Typ TELEFON (Plan telefonnummern-erkennung, Kapitel 1.1,
 * T-3), mit kuenstlichen Erkennern, die genau die genannten Kandidaten liefern: TELEFON-Kandidaten veraendern keinen
 * bestehenden Fund (KV, IPv4, Pfad, URL, Passwort, Host), werden an ihm zugeschnitten und bleiben als ungekuerzte
 * Reststuecke erhalten; ohne Kandidaten ist der Scan der bisherige; die Reihenfolge der Erkenner ist gleichgueltig;
 * kein Fund dieser Stufe hat die Quelle {@code zusammengelegt}; mit Profil hat ein TELEFON-Fund Vorrang vor einem
 * Profil-Fund, der ganz in ihm liegt. Alle Texte sind erfunden; Meldungen nennen nie einen Text.
 */
class TextScannerTelefonStufeTest {

    private static final FindingType TELEFON = TelefonTypen.TELEFON;
    private static final FindingType LANR = new FindingType("LANR");
    private static final String QUELLE = TelefonRecognizer.QUELLE_LANDESVORWAHL;

    /** Ein Erkenner, der unabhaengig vom Text feste Kandidaten liefert. */
    private static Recognizer fest(Finding... funde) {
        List<Finding> liste = List.of(funde);
        return text -> liste;
    }

    private static Finding fund(String text, FindingType typ, String teil, double konfidenz, String quelle) {
        int start = text.indexOf(teil);
        assertTrue(start >= 0, "Testtext passt nicht zum Fund");
        return new Finding(typ, teil, start, start + teil.length(), konfidenz, quelle);
    }

    private static Finding fund(String text, FindingType typ, String von, String bis, double konfidenz,
            String quelle) {
        int start = text.indexOf(von);
        int ende = text.indexOf(bis, start) + bis.length();
        assertTrue(start >= 0 && ende > start, "Testtext passt nicht zum Fund");
        return new Finding(typ, text.substring(start, ende), start, ende, konfidenz, quelle);
    }

    private static Finding telefon(String text, String von, String bis) {
        return fund(text, TELEFON, von, bis, TelefonRecognizer.KONFIDENZ_SICHER, QUELLE);
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        for (Finding f : funde) {
            bits.set(f.start(), f.end());
        }
        return bits;
    }

    private static void pruefeUeberlappungsfrei(List<Finding> funde) {
        for (int i = 1; i < funde.size(); i++) {
            assertTrue(funde.get(i - 1).end() <= funde.get(i).start(), "ueberlappungsfrei, Index " + i);
        }
        for (Finding f : funde) {
            assertFalse(Finding.SOURCE_MERGED.equals(f.source()), "kein zusammengelegter Fund");
        }
    }

    // ------------------------------------------------------------------ Ueber den Bestand

    @Test
    void telefonUeberKvFund_kvFundBleibtFeldgleich_nurDerRestBleibtUngekuerzt() {
        String text = "Wert 123456 78 Ende";
        Finding kv = fund(text, LANR, "123456", 0.9, "lanr");
        Finding tel = telefon(text, "123456", "78");
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(tel))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(kv, ergebnis.get(0), "KV-Fund feldgleich");
        assertEquals(TELEFON, ergebnis.get(1).type());
        assertEquals(kv.end(), ergebnis.get(1).start());
        assertEquals(tel.end(), ergebnis.get(1).end());
        assertTrue(" 78".equals(ergebnis.get(1).originalValue()), "Reststueck ungekuerzt (auch Leerraum)");
        assertEquals(QUELLE, ergebnis.get(1).source());
        assertEquals(TelefonRecognizer.KONFIDENZ_SICHER, ergebnis.get(1).confidence());
        pruefeUeberlappungsfrei(ergebnis);
        assertEquals(abdeckung(List.of(kv, tel)), abdeckung(ergebnis), "Abdeckung");
    }

    @Test
    void telefonGanzImBestandsfund_entfaelltBestandBleibtFeldgleich() {
        String text = "Seite http://wiki.kvbsp.local/12345 hier";
        Finding url = fund(text, FindingType.URL, "http://", "12345", 0.95, "url");
        Finding tel = telefon(text, "12345", "12345");
        assertEquals(List.of(url), new TextScanner(List.of(fest(url), fest(tel))).scan(text));
    }

    @Test
    void telefonUeberIpv4Fund_ipv4BleibtFeldgleich() {
        String text = "Adresse 192.0.2.10 Ende";
        Finding ip = fund(text, FindingType.IP, "192.0.2.10", 0.85, "ipv4");
        Finding tel = telefon(text, "192", "2.10");
        assertEquals(List.of(ip), new TextScanner(List.of(fest(ip), fest(tel))).scan(text));
        Finding ueberstand = telefon(text, "2.10 Ende", "Ende");
        // Geaendert durch die Hauptsitzung zu telefonnummern-erkennung T-3 (Reststuecke ohne Ziffer entfallen): alte
        // Erwartung: ein zweiter Fund ueber das Reststueck " Ende"; neue Erwartung: nur der IPv4-Fund (das Reststueck
        // hat keine Ziffer).
        List<Finding> ergebnis = new TextScanner(List.of(fest(ip), fest(ueberstand))).scan(text);
        assertEquals(List.of(ip), ergebnis);
    }

    @Test
    void reststueckOhneZiffer_entfaellt_reststueckMitZifferBleibtUngekuerzt() {
        String text = "Wert 12345 und 67890 Ende";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        // Rest " und" (keine Ziffer) entfaellt; ein Rest mit Ziffer bleibt, auch mit Leerraum und Buchstaben
        Finding ohneZiffer = telefon(text, "12345", "und");
        assertEquals(List.of(kv), new TextScanner(List.of(fest(kv), fest(ohneZiffer))).scan(text));
        Finding mitZiffer = telefon(text, "12345", "67890");
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(mitZiffer))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(kv, ergebnis.get(0));
        assertTrue(" und 67890".equals(ergebnis.get(1).originalValue()), "Rest mit Ziffer ungekuerzt");
        // nur Trennzeichen: Plus, Strich, Schraegstrich, Klammern, Leerzeichen
        String trenner = "A 12345 + -/() Z";
        Finding kv2 = fund(trenner, LANR, "12345", 0.9, "lanr");
        Finding tel2 = fund(trenner, TELEFON, "12345", "Z", 0.9, QUELLE);
        assertEquals(List.of(kv2), new TextScanner(List.of(fest(kv2), fest(tel2))).scan(trenner));
        // ein Kandidat ohne Ueberlappung mit dem Bestand bleibt unveraendert, auch ohne Ziffer im Rest davor
        Finding allein = fund(trenner, TELEFON, "+ -/()", 0.9, QUELLE);
        assertEquals(List.of(kv2, allein), new TextScanner(List.of(fest(kv2), fest(allein))).scan(trenner));
    }

    @Test
    void telefonUeberPfadFund_pfadBleibtFeldgleich_restHinterDemPfad() {
        String text = "Datei D:\\Tel\\x 12345 ok";
        Finding pfad = fund(text, FindingType.PFAD, "D:\\Tel\\x", 0.95, "pfad-laufwerk");
        Finding tel = telefon(text, "Tel", "12345");
        List<Finding> ergebnis = new TextScanner(List.of(fest(pfad), fest(tel))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(pfad, ergebnis.get(0));
        assertEquals(pfad.end(), ergebnis.get(1).start());
        assertEquals(tel.end(), ergebnis.get(1).end());
        assertEquals(TELEFON, ergebnis.get(1).type());
    }

    @Test
    void telefonUeberPasswort_passwortBleibtFeldgleich() {
        String text = "Passwort: abc12345 und 4711 Ende";
        Finding pw = fund(text, GeheimnisTypen.PASSWORT, "abc12345", 0.95, "passwort-kontext");
        Finding tel = telefon(text, "12345", "4711");
        List<Finding> ergebnis = new TextScanner(List.of(fest(pw), fest(tel))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(pw, ergebnis.get(0));
        assertEquals(pw.end(), ergebnis.get(1).start());
        assertEquals(tel.end(), ergebnis.get(1).end());
    }

    @Test
    void telefonUeberHostFund_hostBleibtFeldgleich() {
        String text = "Dienst db01.kvbsp.local 5432 Ende";
        Finding host = fund(text, ServerTypen.HOST, "db01.kvbsp.local", 0.9, "fqdn");
        Finding tel = telefon(text, "kvbsp", "5432");
        List<Finding> ergebnis = new TextScanner(List.of(fest(host), fest(tel))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(host, ergebnis.get(0));
        assertEquals(host.end(), ergebnis.get(1).start());
        assertEquals(tel.end(), ergebnis.get(1).end());
    }

    @Test
    void telefonUeberMehrereBestandsfunde_restStueckeZwischenUndHinterDenFunden() {
        String text = "abc 11111 mm 22222 yy 33333 zz";
        Finding a = fund(text, LANR, "11111", 0.9, "lanr");
        Finding b = fund(text, FindingType.IP, "22222", 0.85, "ipv4");
        Finding tel = telefon(text, "abc", "zz");
        List<Finding> ergebnis = new TextScanner(List.of(fest(a), fest(b), fest(tel))).scan(text);
        assertTrue(ergebnis.contains(a) && ergebnis.contains(b), "beide Bestandsfunde feldgleich");
        // Geaendert durch die Hauptsitzung zu telefonnummern-erkennung T-3: alte Erwartung: fuenf Funde (drei
        // Reststuecke und zwei Bestandsfunde); neue Erwartung: drei, die Reststuecke "abc " und " mm " haben keine
        // Ziffer und entfallen; das Reststueck hinter dem zweiten Bestandsfund hat Ziffern und bleibt.
        assertEquals(3, ergebnis.size(), "ein Reststueck mit Ziffer und zwei Bestandsfunde");
        pruefeUeberlappungsfrei(ergebnis);
        Finding rest = ergebnis.get(2);
        assertTrue(" yy 33333 zz".equals(rest.originalValue()), "Reststueck mit Ziffern ungekuerzt");
        assertEquals(abdeckung(List.of(a, b, rest)), abdeckung(ergebnis), "Abdeckung");
        for (Finding f : ergebnis) {
            if (f != a && f != b) {
                assertEquals(TELEFON, f.type());
                assertEquals(QUELLE, f.source());
            }
        }
    }

    @Test
    void telefonAngrenzendAnBestand_bleibtUnveraendert() {
        String text = "x 12345" + "67890 y";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        Finding tel = telefon(text, "67890", "67890");
        assertEquals(List.of(kv, tel), new TextScanner(List.of(fest(kv), fest(tel))).scan(text));
    }

    // ------------------------------------------------------------------ Ohne Kandidaten, Reihenfolge, Typ

    @Test
    void ohneTelefonKandidaten_istDerScanDerBisherige() {
        String text = "Wert 12345 und 192.0.2.10 Passwort: abc12345 Ende";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        Finding ip = fund(text, FindingType.IP, "192.0.2.10", 0.85, "ipv4");
        Finding pw = fund(text, GeheimnisTypen.PASSWORT, "abc12345", 0.95, "passwort-kontext");
        List<Recognizer> basis = List.of(fest(kv), fest(ip), fest(pw));
        List<Recognizer> mitLeerem = new ArrayList<>(basis);
        mitLeerem.add(fest());
        assertEquals(new TextScanner(basis).scan(text), new TextScanner(mitLeerem).scan(text));
        assertEquals(List.of(kv, ip, pw), new TextScanner(mitLeerem).scan(text));
        assertEquals(new TextScanner(basis).scan(text), new TextScanner(List.of(fest(kv), fest(ip), fest(pw),
                new TelefonRecognizer())).scan(text), "der echte Erkenner findet hier nichts");
    }

    @Test
    void reihenfolgeDerErkennerIstGleichgueltig() {
        String text = "Der Rechner Passwort: abc12345 am Server 12345 78 Ende";
        Finding pw = fund(text, GeheimnisTypen.PASSWORT, "abc12345", 0.95, "passwort-kontext");
        Finding host = fund(text, ServerTypen.HOST, "Rechner", 0.9, "fqdn");
        Finding kv = fund(text, LANR, "12345 78", "12345", 0.9, "lanr");
        Finding tel = telefon(text, "abc", "78");
        List<Recognizer> basis = List.of(fest(pw), fest(host), fest(kv), fest(tel));
        List<Finding> erste = new TextScanner(basis).scan(text);
        List<Recognizer> umgekehrt = new ArrayList<>(basis);
        Collections.reverse(umgekehrt);
        assertEquals(erste, new TextScanner(umgekehrt).scan(text));
        assertEquals(erste, new TextScanner(List.of(fest(tel), fest(kv), fest(pw), fest(host))).scan(text));
        assertTrue(erste.contains(pw) && erste.contains(host), "PASSWORT und HOST stehen feldgleich im Ergebnis");
        pruefeUeberlappungsfrei(erste);
    }

    @Test
    void einordnungFolgtDemTyp_auchBeiAndererQuelle() {
        String text = "Wert 12345 und 4711 Ende";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        Finding fremd = fund(text, TELEFON, "12345 und 4711", 0.9, "eigene-quelle");
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(fremd))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(kv, ergebnis.get(0));
        assertEquals("eigene-quelle", ergebnis.get(1).source());
        assertEquals(kv.end(), ergebnis.get(1).start());
    }

    @Test
    void zweiTelefonKandidatenOhneUeberlappung_beideBleiben_keinZusammengelegterFund() {
        String text = "Tel 11111 und Fax 22222 Ende";
        Finding a = telefon(text, "11111", "11111");
        Finding b = telefon(text, "22222", "22222");
        List<Finding> ergebnis = new TextScanner(List.of(fest(a, b))).scan(text);
        assertEquals(List.of(a, b), ergebnis);
        pruefeUeberlappungsfrei(ergebnis);
    }

    @Test
    void zweiTelefonKandidatenMitStufeDavor_ergebnisBleibtUeberlappungsfrei() {
        String text = "Wert 12345 und 67890 Ende";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        Finding a = telefon(text, "12345", "und");
        Finding b = telefon(text, "67890", "67890");
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(a, b))).scan(text);
        pruefeUeberlappungsfrei(ergebnis);
        assertTrue(ergebnis.contains(kv));
        // Geaendert durch die Hauptsitzung zu telefonnummern-erkennung T-3: das Reststueck " und" hat keine Ziffer
        // und entfaellt; Abdeckung alt: kv, dazu b.
        assertEquals(List.of(kv, b), ergebnis);
        assertEquals(abdeckung(List.of(kv, b)), abdeckung(ergebnis));
    }

    // ------------------------------------------------------------------ Mit Profil

    @Test
    void mitProfil_profilKandidatGanzImTelefonFund_entfaelltUndTeilweiseUeberlappterBleibtAlsTeilstueck() {
        String text = "Ruf +49 30 abcde bitte";
        Finding tel = telefon(text, "+49", "abcde");
        Finding ganz = fund(text, new FindingType("PROGRAMM"), "abcde", 0.95, "profil-wort");
        Finding teil = new Finding(new FindingType("PROGRAMM"), "abcde bitte",
                text.indexOf("abcde"), text.indexOf("abcde") + "abcde bitte".length(), 0.95, "profil-wort");
        ProfilScanner nurGanz = new ProfilScanner(new TextScanner(List.of(fest(tel))), fest(ganz));
        assertEquals(List.of(tel), nurGanz.scan(text), "der Profil-Fund liegt ganz im Fund des Features");
        ProfilScanner teilweise = new ProfilScanner(new TextScanner(List.of(fest(tel))), fest(teil));
        List<Finding> ergebnis = teilweise.scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(tel, ergebnis.get(0));
        assertTrue(" bitte".equals(ergebnis.get(1).originalValue()), "Profil-Teilstueck hinter dem Fund");
        assertEquals("profil-wort", ergebnis.get(1).source());
    }

    @Test
    void mitProfil_profilKandidatOhneUeberlappung_bleibtUnveraendert() {
        String text = "Ruf +49 30 231 bitte ArvisPro";
        Finding tel = telefon(text, "+49", "231");
        Finding programm = fund(text, new FindingType("PROGRAMM"), "ArvisPro", 0.95, "profil-wort");
        List<Finding> ergebnis = new ProfilScanner(new TextScanner(List.of(fest(tel))), fest(programm)).scan(text);
        assertEquals(List.of(tel, programm), ergebnis);
    }

    // ------------------------------------------------------------------ Standard

    @Test
    void standard_hatDenTelefonErkennerAnIndex12_unddieZwoelfBisherigenDavor() {
        List<Recognizer> liste = TextScanner.standard().recognizers();
        // Umgestellt durch personennamen-erkennung T-3 (Regel Liste, Plan 6.4): alte Erwartung: dreizehn Erkenner;
        // neue Erwartung: vierzehn, der TelefonRecognizer bleibt an Index 12, dahinter der NameRecognizer (Index 13).
        assertEquals(14, liste.size());
        assertTrue(liste.get(12) instanceof TelefonRecognizer, "Index 12");
        for (int i = 0; i < 12; i++) {
            assertFalse(liste.get(i) instanceof TelefonRecognizer, "Index " + i);
        }
    }

    @Test
    void ak31_jeEinFundAllerBestehendenArtenPlusTelefon_elfFundeInDerReihenfolgeDesTextes() {
        String text = String.join("\n", "Mail kontakt@example.invalid", "IP 192.0.2.17",
                "URL https://example.invalid/praxis", "Pfad C:\\Praxis\\Muster\\x.txt",
                "LANR " + SynthetischeKvNummern.LANR_GUELTIG, "IK " + SynthetischeKvNummern.IK_GUELTIG,
                "KVNR " + SynthetischeKvNummern.KVNR_GUELTIG, "BSNR " + SynthetischeKvNummern.BSNR_BEKANNT,
                "Passwort: " + SynthetischeGeheimnisse.P1, "Token: " + SynthetischeGeheimnisse.T,
                "Ruf " + SynthetischeTelefon.N3);
        List<Finding> funde = TextScanner.standard().scan(text);
        assertEquals(List.of(FindingType.EMAIL, FindingType.IP, FindingType.URL, FindingType.PFAD, FindingType.LANR,
                FindingType.IK, FindingType.KVNR, FindingType.BSNR, GeheimnisTypen.PASSWORT, GeheimnisTypen.TOKEN,
                TELEFON), funde.stream().map(Finding::type).toList(), "Typen und Reihenfolge der elf Funde");
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(text, funde);
        assertEquals(11, r.mapping().size(), "Zahl der Platzhalter");
        assertTrue(r.text().contains("[[TELEFON_11]]"), "Platzhalter des Funds des Features");
        assertTrue(text.equals(new Reidentifier().restore(r.text(), r.mapping()).text()), "Roundtrip");
    }

    @Test
    void standard_liefertDenFundDesFeaturesNebenAllenBisherigenArten() {
        String text = "Bitte unter +49 30 23125123 zurueckrufen, Mail anna@kv-beispiel.example, Host 192.0.2.10";
        List<Finding> ergebnis = TextScanner.standard().scan(text);
        long telefon = ergebnis.stream().filter(f -> TelefonTypen.istTelefontyp(f.type())).count();
        assertEquals(1, telefon, "ein Fund des Features");
        assertTrue(ergebnis.stream().anyMatch(f -> f.type().equals(FindingType.EMAIL)), "E-Mail bleibt");
        assertTrue(ergebnis.stream().anyMatch(f -> f.type().equals(FindingType.IP)), "IP bleibt");
        pruefeUeberlappungsfrei(ergebnis);
    }
}
