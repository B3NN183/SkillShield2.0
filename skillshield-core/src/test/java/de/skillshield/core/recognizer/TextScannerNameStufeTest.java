package de.skillshield.core.recognizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.SynthetischeNamen;
import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.recognizer.geheimnis.GeheimnisTypen;
import de.skillshield.core.recognizer.name.NameRecognizer;
import de.skillshield.core.recognizer.name.NameTypen;
import de.skillshield.core.recognizer.server.ServerTypen;
import de.skillshield.core.recognizer.telefon.TelefonTypen;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die letzte Lueckenstufe des {@link TextScanner} fuer den Typ NAME (Plan personennamen-erkennung, Kapitel 1.1, T-3),
 * mit kuenstlichen Erkennern, die genau die genannten Kandidaten liefern: NAME-Kandidaten veraendern keinen bestehenden
 * Fund (E-Mail, Pfad, URL, KV, Telefon, Passwort, Host), werden an ihm zugeschnitten; ein Reststueck mit Buchstaben
 * bleibt ungekuerzt, eines ohne Buchstaben entfaellt; ohne Kandidaten ist der Scan der bisherige (dieselbe Liste); die
 * Reihenfolge der Erkenner ist gleichgueltig; kein Fund hat die Quelle {@code zusammengelegt};
 * {@code stufen().bisher()} ist die alte Scan-Liste. Alle Texte sind erfunden; Meldungen nennen nie einen Text.
 */
class TextScannerNameStufeTest {

    private static final FindingType NAME = NameTypen.NAME;
    private static final FindingType LANR = new FindingType("LANR");
    private static final String QUELLE = NameRecognizer.QUELLE_ANREDE;
    private static final String B = SynthetischeNamen.BEISPIELMANN;
    private static final String F = SynthetischeNamen.BEISPIELFRAU;
    private static final String M = SynthetischeNamen.MUSTERFRAU;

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

    private static Finding name(String text, String von, String bis) {
        return fund(text, NAME, von, bis, NameRecognizer.KONFIDENZ_ANREDE, QUELLE);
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
    void nameUeberKvFund_kvFundBleibtFeldgleich_nurDerRestMitBuchstabenBleibtUngekuerzt() {
        String text = "Frau " + B + " " + F + " Ende";
        Finding kv = fund(text, LANR, B, 0.9, "lanr");
        Finding name = name(text, B, F);
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(name))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(kv, ergebnis.get(0), "KV-Fund feldgleich");
        assertEquals(NAME, ergebnis.get(1).type());
        assertEquals(kv.end(), ergebnis.get(1).start());
        assertEquals(name.end(), ergebnis.get(1).end());
        assertEquals(" " + F, ergebnis.get(1).originalValue(), "Reststueck ungekuerzt (auch Leerraum)");
        assertEquals(QUELLE, ergebnis.get(1).source());
        assertEquals(NameRecognizer.KONFIDENZ_ANREDE, ergebnis.get(1).confidence());
        pruefeUeberlappungsfrei(ergebnis);
        assertEquals(abdeckung(List.of(kv, name)), abdeckung(ergebnis), "Abdeckung");
    }

    @Test
    void nameGanzImBestandsfund_entfaelltBestandBleibtFeldgleich() {
        String text = "Seite http://wiki.kvbsp.local/Frau-Muster hier";
        Finding url = fund(text, FindingType.URL, "http://", "Muster", 0.95, "url");
        Finding name = name(text, "Muster", "Muster");
        assertEquals(List.of(url), new TextScanner(List.of(fest(url), fest(name))).scan(text));
        String mail = "Mail anna.beispiel@kv-beispiel.example Ende";
        Finding email = fund(mail, FindingType.EMAIL, "anna.", ".example", 0.95, "email");
        assertEquals(List.of(email),
                new TextScanner(List.of(fest(email), fest(name(mail, "beispiel", "kv")))).scan(mail));
    }

    @Test
    void nameUeberPfadPasswortHostTelefon_alleBleibenFeldgleich() {
        String text = "Satz Aaaaa Bbbbb Ccccc Ddddd Eeeee Ende";
        Finding pfad = fund(text, FindingType.PFAD, "Aaaaa", 0.85, "pfad");
        Finding passwort = fund(text, GeheimnisTypen.PASSWORT, "Bbbbb", 0.9, "passwort");
        Finding host = fund(text, ServerTypen.HOST, "Ccccc", 0.9, "server");
        Finding telefon = fund(text, TelefonTypen.TELEFON, "Ddddd", 0.9, "telefon-kontext");
        Finding ip = fund(text, FindingType.IP, "Eeeee", 0.9, "ipv4");
        Finding name = name(text, "Aaaaa", "Eeeee");
        List<Finding> ergebnis = new TextScanner(List.of(fest(pfad, passwort, host, telefon, ip), fest(name)))
                .scan(text);
        assertTrue(ergebnis.containsAll(List.of(pfad, passwort, host, telefon, ip)), "jeder Bestandsfund feldgleich");
        // die vier einzelnen Leerzeichen zwischen den Funden haben keinen Buchstaben und entfallen
        assertEquals(5, ergebnis.size());
        assertEquals(abdeckung(List.of(pfad, passwort, host, telefon, ip)), abdeckung(ergebnis));
    }

    @Test
    void reststueckOhneBuchstabe_entfaellt_reststueckMitBuchstabeBleibtUngekuerzt() {
        String text = "A Xyzab , Defgh Z";
        Finding kv = fund(text, LANR, "Xyzab", 0.9, "lanr");
        Finding ohneBuchstabe = fund(text, NAME, "Xyzab", ", ", 0.9, QUELLE);
        assertEquals(List.of(kv), new TextScanner(List.of(fest(kv), fest(ohneBuchstabe))).scan(text),
                "Rest nur aus Leerraum und Komma entfaellt");
        Finding mitBuchstabe = fund(text, NAME, "Xyzab", "Defgh", 0.9, QUELLE);
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(mitBuchstabe))).scan(text);
        assertEquals(2, ergebnis.size());
        assertEquals(kv, ergebnis.get(0));
        assertEquals(" , Defgh", ergebnis.get(1).originalValue(), "Rest mit Buchstabe ungekuerzt");
        // ein Kandidat ohne Ueberlappung mit dem Bestand bleibt unveraendert, auch aus Trennzeichen
        String trenner = "A Xyzab Z - - - Y";
        Finding kv2 = fund(trenner, LANR, "Xyzab", 0.9, "lanr");
        Finding allein = fund(trenner, NAME, "- - -", 0.9, QUELLE);
        assertEquals(List.of(kv2, allein), new TextScanner(List.of(fest(kv2), fest(allein))).scan(trenner));
        // der Rest einer Initiale (Buchstabe, Punkt, Leerzeichen) hat einen Buchstaben und bleibt
        String initiale = "Herr T. " + B + " Ende";
        Finding kv3 = fund(initiale, LANR, B, 0.9, "lanr");
        Finding folge = fund(initiale, NAME, "T. " + B, 0.9, QUELLE);
        List<Finding> r3 = new TextScanner(List.of(fest(kv3), fest(folge))).scan(initiale);
        assertEquals(List.of("T. ", B), r3.stream().map(Finding::originalValue).toList());
    }

    @Test
    void nameKandidatTeilweiseImBestand_beideSeitenBleiben_nurMitBuchstaben() {
        String text = "Herr " + F + " " + B + " " + M;
        Finding kv = fund(text, LANR, B, 0.9, "lanr");
        Finding name = fund(text, NAME, F, M, 0.9, QUELLE);
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(name))).scan(text);
        assertEquals(List.of(F + " ", B, " " + M), ergebnis.stream().map(Finding::originalValue).toList());
        assertEquals(kv, ergebnis.get(1));
        pruefeUeberlappungsfrei(ergebnis);
        assertEquals(abdeckung(List.of(name)), abdeckung(ergebnis));
    }

    // ------------------------------------------------------------------ Ohne Kandidaten, Reihenfolge, Quelle

    @Test
    void ohneNameKandidaten_istDerScanDerBisherige_dieselbeListe() {
        String text = "Wert 12345 Ende";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        TextScanner scanner = new TextScanner(List.of(fest(kv)));
        assertEquals(List.of(kv), scanner.scan(text));
        TextScanner.Stufen s = scanner.stufen(text);
        assertEquals(List.of(), s.namen());
        assertEquals(s.bisher(), scanner.scan(text));
        List<Finding> alt = List.of(kv);
        assertSame(alt, TextScanner.lueckenMitBuchstaben(text, List.of(), alt), "ohne Kandidaten dieselbe Liste");
    }

    @Test
    void reihenfolgeDerErkenner_istGleichgueltig() {
        String text = "Frau " + B + " " + F + " 12345 Ende";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        Finding name = name(text, B, "12345");
        List<Recognizer> liste = new ArrayList<>(List.of(fest(kv), fest(name), fest()));
        List<Finding> erwartet = new TextScanner(liste).scan(text);
        for (int i = 0; i < 6; i++) {
            Collections.rotate(liste, 1);
            assertEquals(erwartet, new TextScanner(liste).scan(text), "Drehung " + i);
        }
        Collections.reverse(liste);
        assertEquals(erwartet, new TextScanner(liste).scan(text));
    }

    @Test
    void keinFundDieserStufe_hatDieQuelleZusammengelegt_auchBeiAngrenzendenKandidaten() {
        String text = "Herr " + B + " " + F + " Ende";
        Finding a = fund(text, NAME, B, 0.9, QUELLE);
        Finding b = fund(text, NAME, F, 0.9, QUELLE);
        List<Finding> ergebnis = new TextScanner(List.of(fest(a, b))).scan(text);
        assertEquals(List.of(a, b), ergebnis);
        pruefeUeberlappungsfrei(ergebnis);
    }

    @Test
    void stufen_bisherIstDieAlteScanListe_namenSindDieKandidaten() {
        String text = "Wert 12345 Frau " + B + " Ende";
        Finding kv = fund(text, LANR, "12345", 0.9, "lanr");
        Finding name = name(text, B, B);
        TextScanner mit = new TextScanner(List.of(fest(kv), fest(name)));
        TextScanner ohne = new TextScanner(List.of(fest(kv)));
        TextScanner.Stufen s = mit.stufen(text);
        assertEquals(ohne.scan(text), s.bisher(), "bisher gleich dem Scan ohne NAME-Kandidaten");
        assertEquals(List.of(name), s.namen());
        assertEquals(List.of(kv, name), mit.scan(text));
        assertFalse(s.toString().contains(B), "kein Klartext in toString");
    }

    @Test
    void abdeckung_istBisherPlusKandidaten_abzueglichRestenOhneBuchstabe() {
        String text = "Satz 12 Xyzab 34 Ende";
        Finding kv = fund(text, LANR, "Xyzab", 0.9, "lanr");
        Finding name = fund(text, NAME, "12 Xyzab 34", 0.9, QUELLE);
        List<Finding> ergebnis = new TextScanner(List.of(fest(kv), fest(name))).scan(text);
        // Reststuecke "12 " und " 34" haben keinen Buchstaben: sie entfallen
        assertEquals(List.of(kv), ergebnis);
    }

    // ------------------------------------------------------------------ Aufbau von standard()

    private static List<String> klassen(List<Recognizer> liste) {
        return liste.stream().map(r -> r.getClass().getName()).toList();
    }

    @Test
    void standard_hatVierzehnErkenner_derNamenErkennerStehtAnIndexDreizehn() {
        List<Recognizer> liste = TextScanner.standard().recognizers();
        assertEquals(14, liste.size());
        assertEquals(NameRecognizer.class, liste.get(13).getClass());
        assertEquals(klassen(NameStand.standardOhneName().recognizers()), klassen(liste.subList(0, 13)));
        assertEquals(klassen(TextScannerStandName.ALT.recognizers()), klassen(liste.subList(0, 13)));
    }

    @Test
    void fehlerDesNamenErkenners_nenntIndexDreizehn_ohneText() {
        List<Recognizer> liste = new ArrayList<>(TextScanner.standard().recognizers());
        liste.set(13, text -> {
            throw new IllegalArgumentException("Herr " + SynthetischeNamen.BEISPIELMANN);
        });
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new TextScanner(liste).scan("Herr " + SynthetischeNamen.BEISPIELMANN));
        assertEquals("Erkenner an Index 13 fehlgeschlagen: java.lang.IllegalArgumentException", e.getMessage());
        assertFalse(e.getMessage().contains(SynthetischeNamen.BEISPIELMANN));
    }

    @Test
    void ohneAusloeserwoerter_istDieFundlisteGleichDerVonHeute() {
        String text = "Mail an a.b@kv-beispiel.example, siehe https://wiki.kv-beispiel.example/Seite und "
                + "D:\\Daten\\Export.log auf 192.0.2.10, Tel. 030 23125-123.";
        assertEquals(TextScannerStandName.ALT.scan(text), TextScanner.standard().scan(text));
    }
}
