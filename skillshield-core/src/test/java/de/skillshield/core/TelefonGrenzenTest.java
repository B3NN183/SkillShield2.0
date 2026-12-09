package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.core.recognizer.telefon.TelefonTypen;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Bekannte Grenzen des Features telefonnummern-erkennung, soweit sie mit dem Stand T-3 (Landesvorwahl) pruefbar sind
 * (Anforderung G-1, G-4, G-5, G-15; Plan Kapitel 10), und das gemessene Ist-Verhalten bei Wechselwirkung mit dem
 * Bestand (Nachtrag zu T-1, V-4 und V-6; OF-A3): Jede Grenze ist ein Test {@code bekannteGrenze...}, jedes
 * Ist-Verhalten ein Test {@code istVerhalten...}. Die Tests halten fest, was heute passiert, und sagen nicht, dass es
 * so sein soll; wo ein Text nach dem Scan eine Nummer im Klartext laesst, steht das ausdruecklich dabei. Alle Nummern
 * sind erfunden. Ab T-4 kommen G-2, G-3, G-6, G-8 bis G-17 hinzu.
 */
class TelefonGrenzenTest {

    private static final String N1 = SynthetischeTelefon.N1;
    private static final String N2 = SynthetischeTelefon.N2;
    private static final String N3 = SynthetischeTelefon.N3;
    private static final TextScanner SCANNER = TextScanner.standard();

    private static List<Finding> telefonFunde(String text) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : SCANNER.scan(text)) {
            if (TelefonTypen.istTelefontyp(f.type())) {
                liste.add(f);
            }
        }
        return liste;
    }

    private static BitSet abdeckung(List<Finding> funde) {
        BitSet bits = new BitSet();
        for (Finding f : funde) {
            bits.set(f.start(), f.end());
        }
        return bits;
    }

    private static String ersetzt(String text) {
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, SCANNER.scan(text));
        return p.text();
    }

    // ------------------------------------------------------------------ G-1

    @Test
    void bekannteGrenze_g1_nationaleNummerOhneKontextwort_bleibtStehen() {
        List<String> texte = List.of("Rufen Sie " + N2 + " an.", "Der Kollege erreicht Sie " + (char) 0xFC + "ber "
                + N1 + ".", "Nummer " + SynthetischeTelefon.ohneTrenner() + " im Text", N1, N2,
                "Bitte " + SynthetischeTelefon.REFERENZ + " waehlen");
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            assertEquals(0, telefonFunde(text).size(), "G-1, Fall " + i + ": kein Fund");
            assertTrue(text.equals(ersetzt(text)), "G-1, Fall " + i + ": der Text bleibt unveraendert");
        }
    }

    // ------------------------------------------------------------------ G-4

    @Test
    void bekannteGrenze_g4_andereLandesvorwahlOhneKontextwort_bleibtStehen() {
        for (String nummer : SynthetischeTelefon.fremdeLaender()) {
            String text = "Die Nummer " + nummer + " wurde notiert.";
            assertEquals(0, telefonFunde(text).size(), "G-4: kein Fund");
            assertTrue(text.equals(ersetzt(text)), "G-4: der Text bleibt unveraendert");
        }
    }

    // ------------------------------------------------------------------ G-5

    @Test
    void bekannteGrenze_g5_nummerInUrlPfadUndEmail_gehtImBestandsfundAuf() {
        List<String> texte = List.of("Mehr unter https://wiki.kv-beispiel.example/tel/+49-30-23125123 und gut",
                "Mail an anna+49-30-23125123@kv-beispiel.example fertig", "Datei D:\\Tel\\+49-30-23125123.txt ist da",
                "Pfad /tel/+49-30-23125123 ende", "Seite http://x.kv-beispiel.example/a?t=+49%2030%2023125123");
        for (int i = 0; i < texte.size(); i++) {
            String text = texte.get(i);
            List<Finding> alle = SCANNER.scan(text);
            assertEquals(1, alle.size(), "G-5, Fall " + i + ": genau der Bestandsfund");
            assertFalse(TelefonTypen.istTelefontyp(alle.get(0).type()), "G-5, Fall " + i + ": kein TELEFON-Fund");
            // die Landesvorwahl liegt im Bestandsfund (Schutz); die Nummer hat keinen eigenen Platzhalter
            int nummer = text.indexOf("+49");
            assertTrue(alle.get(0).start() <= nummer, "G-5, Fall " + i + ": der Fund beginnt vor der Nummer");
            assertTrue(alle.get(0).end() >= nummer + 3, "G-5, Fall " + i + ": der Fund umfasst die Landesvorwahl");
        }
    }

    // ------------------------------------------------------------------ G-15 (Teil)

    @Test
    void bekannteGrenze_g15_tabulatorOderZeilenumbruchInDerNummerBeendetSie() {
        // der erste Teil ist ein Fund, wenn er genug Ziffern hat; der Rest bleibt stehen
        String teil = "+49 30 " + SynthetischeTelefon.B_23125;
        String mitUmbruch = "Ruf " + teil + "\n123 ende";
        List<Finding> funde = telefonFunde(mitUmbruch);
        assertEquals(1, funde.size());
        assertTrue(teil.equals(funde.get(0).originalValue()), "nur der Teil vor dem Zeilenumbruch");
        String mitTab = "Ruf " + teil + "\t123 ende";
        assertEquals(1, telefonFunde(mitTab).size());
        assertTrue(teil.equals(telefonFunde(mitTab).get(0).originalValue()), "nur der Teil vor dem Tab");
        // bleibt der erste Teil unter fuenf Ziffern, ist es kein Fund
        assertEquals(0, telefonFunde("Ruf +49 30\n23125123 ende").size());
        assertEquals(0, telefonFunde("Ruf +49 30\t23125123 ende").size());
    }

    // ------------------------------------------------------------------ Ist-Verhalten, V-6 (Pfade)

    @Test
    void istVerhalten_v6_windowsPfadMitLeerzeichen_vorDerNummerEinPfadzeichen_keinFundDesFeatures() {
        // Der Pfad-Fund endet am ersten Leerzeichen. Die Nummer beginnt direkt hinter dem Rueckwaertsstrich; D-6
        // verlangt vor dem Plus kein Pfadzeichen (D-6, AK-13): Es gibt keinen Fund des Features, und der Rest der
        // Nummer hinter dem Leerzeichen bleibt im Klartext stehen (Grenze des Bestands: Pfade enden am Leerzeichen).
        String text = "Datei D:\\Tel\\+49 30 23125123.txt ist da";
        List<Finding> alle = SCANNER.scan(text);
        assertEquals(1, alle.size());
        assertEquals(FindingType.PFAD, alle.get(0).type());
        assertTrue("D:\\Tel\\+49".equals(alle.get(0).originalValue()), "der Pfad endet am Leerzeichen");
        assertEquals(0, telefonFunde(text).size());
        assertTrue(ersetzt(text).contains(" 30 23125123.txt"), "Rest der Nummer bleibt im Klartext (Ist-Verhalten)");
    }

    @Test
    void istVerhalten_v6_unixPfadMitLeerzeichen_keinFundDesFeatures() {
        String text = "Pfad /tel/+49 30 23125123 ende";
        List<Finding> alle = SCANNER.scan(text);
        assertEquals(1, alle.size());
        assertEquals(FindingType.PFAD, alle.get(0).type());
        assertTrue("/tel/+49".equals(alle.get(0).originalValue()), "pfad-unix endet am Leerzeichen");
        assertEquals(0, telefonFunde(text).size());
        assertTrue(ersetzt(text).contains(" 30 23125123"), "Rest der Nummer bleibt im Klartext (Ist-Verhalten)");
    }

    @Test
    void istVerhalten_v6_leerzeichenVorDerNummer_pfadEndetDavor_nummerIstEinFund() {
        String text = "Datei C:\\Mein Ordner " + N3 + " ok";
        List<Finding> funde = telefonFunde(text);
        assertEquals(1, funde.size());
        assertTrue(N3.equals(funde.get(0).originalValue()));
        assertEquals(2, SCANNER.scan(text).size(), "Pfad-Fund und Fund des Features");
    }

    // ------------------------------------------------------------------ Ist-Verhalten, Schraegstrich (pfad-unix)

    @Test
    void istVerhalten_leerzeichenVorDemSchraegstrich_keineWechselwirkungMitPfadUnix() {
        // Nachtrag zu T-2, Punkt 4: Der Positiv-Generator kommt ohne Leerzeichen vor dem Schraegstrich aus; gemessen
        // (T-3): Auch mit Leerzeichen vor und hinter dem Schraegstrich findet der Pfad-Erkenner nichts, die ganze
        // Nummer ist genau ein Fund des Features.
        String b = SynthetischeTelefon.B_23125;
        List<String> formen = List.of("+49 30 /" + b + "123", "+49 30 / " + b + "123", "+49 30 " + b + " /123",
                "+49 30 " + b + " / 123", "0049 30 " + b + " / 123", "+49 30/" + b + "123",
                "+49 30 " + b + "-123 / 4", "+49 30 " + b + "-123 /4", "+49 (0) 30 / " + b + "-123",
                "+49 30 " + b + "123/45");
        for (int i = 0; i < formen.size(); i++) {
            String form = formen.get(i);
            String text = "Ruf " + form + " an";
            List<Finding> alle = SCANNER.scan(text);
            assertEquals(1, alle.size(), "Form " + i + ": genau ein Fund");
            assertTrue(form.equals(alle.get(0).originalValue()), "Form " + i + ": die ganze Nummer");
            assertEquals(TelefonTypen.TELEFON, alle.get(0).type(), "Form " + i + ": Typ");
        }
    }

    // ------------------------------------------------------------------ Ist-Verhalten, V-4 und OF-A3

    @Test
    void istVerhalten_v4_kvFundHinterKvNummerDecktDieNummerAb_dasPlusBleibtOhnePlatzhalter() {
        // Hinter einer KV-Nummer mit Kontextwort deckt ein Bestandsfund (Konfidenz 0,4, laenge-abweichend) die Nummer
        // ab 49 ab. Der Fund des Features wird nach der Lueckenregel auf das Plus davor zugeschnitten; dieses
        // Reststueck hat keine Ziffer und entfaellt (Entscheidung der Hauptsitzung zu T-3; vorher ein Fund "+").
        // Jede Position ab 49 ist durch den KV-Fund geschuetzt (OF-A3); das Plus bleibt im Klartext.
        List<String> kvTexte = List.of("BSNR " + SynthetischeKvNummern.BSNR_BEKANNT, "LANR "
                + SynthetischeKvNummern.LANR_GUELTIG, "IK " + SynthetischeKvNummern.IK_GUELTIG, "KVNR "
                + SynthetischeKvNummern.KVNR_GUELTIG);
        for (int i = 0; i < kvTexte.size(); i++) {
            String basis = kvTexte.get(i);
            String text = basis + " " + N3 + " ok";
            List<Finding> ohne = SCANNER.scan(basis);
            List<Finding> mit = SCANNER.scan(text);
            assertEquals(1, ohne.size());
            assertEquals(ohne.get(0), mit.get(0), "Fall " + i + ": der KV-Fund ist feldgleich");
            List<Finding> tel = telefonFunde(text);
            assertEquals(0, tel.size(), "Fall " + i + ": kein Fund des Features (das Reststueck + hat keine Ziffer)");
            int nummer = text.indexOf(N3);
            BitSet abgedeckt = abdeckung(mit);
            assertFalse(abgedeckt.get(nummer), "Fall " + i + ": das Plus bleibt im Klartext");
            for (int p = nummer + 1; p < nummer + N3.length(); p++) {
                assertTrue(abgedeckt.get(p), "Fall " + i + ": Position " + (p - nummer) + " der Nummer geschuetzt");
            }
            for (Finding f : mit) {
                assertFalse(Finding.SOURCE_MERGED.equals(f.source()), "Fall " + i + ": kein zusammengelegter Fund");
            }
        }
    }

    @Test
    void istVerhalten_of_a3_emailNachPlus_dasPlusBleibtOhnePlatzhalter() {
        // Geaendert durch die Hauptsitzung zu telefonnummern-erkennung T-3: alte Erwartung: TELEFON "+" vor der
        // E-Mail-Adresse; neue Erwartung: nur der E-Mail-Fund (Reststueck ohne Ziffer entfaellt).
        String text = "Mail an +49-30-23125123@kv-beispiel.example fertig";
        List<Finding> alle = SCANNER.scan(text);
        assertEquals(1, alle.size());
        assertEquals(FindingType.EMAIL, alle.get(0).type());
        assertEquals(text.indexOf("49-30"), alle.get(0).start());
    }

    @Test
    void istVerhalten_reststueckMitZiffer_bleibt() {
        // Gegenprobe: Ein Reststueck mit Ziffer bleibt ungekuerzt. Der lokale Teil der E-Mail-Adresse beginnt hinter
        // dem letzten Leerzeichen; die Nummer davor (mit Ziffern) bleibt ein Fund.
        String text = "Mail an +49 30 " + SynthetischeTelefon.B_23125 + "123@kv-beispiel.example fertig";
        List<Finding> alle = SCANNER.scan(text);
        assertEquals(2, alle.size());
        assertEquals(TelefonTypen.TELEFON, alle.get(0).type());
        assertTrue("+49 30 ".equals(alle.get(0).originalValue()), "Reststueck mit Ziffern, ungekuerzt");
        assertEquals(FindingType.EMAIL, alle.get(1).type());
    }

    @Test
    void istVerhalten_ipv4VorDerNummer_beideSindFunde_ipv4OhneLeerzeichenDavor_keinFundDesFeatures() {
        String mit = "Adresse 192.0.2.47 " + N3;
        List<Finding> alle = SCANNER.scan(mit);
        assertEquals(2, alle.size());
        assertEquals(FindingType.IP, alle.get(0).type());
        assertTrue(N3.equals(alle.get(1).originalValue()));
        assertEquals(0, telefonFunde("Adresse 192.0.2.47" + N3).size(), "Wortzeichen direkt davor");
    }
}
