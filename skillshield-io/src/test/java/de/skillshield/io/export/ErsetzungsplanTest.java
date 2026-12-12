package de.skillshield.io.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Der Ersetzungsplan (datei-import-stufe1 T-5, D-22; AK-49, AK-61): Die Bereiche, angewandt auf den Text, ergeben genau
 * Bereich 3, auch mit dem Literalschutz des {@code Pseudonymizer}; eine Abweichung fuehrt zu M-17, nie zu einer
 * falschen Datei. Rueckwaerts entsteht genau das Ergebnis von {@code Reidentifier}. Alle Daten sind erfunden.
 */
class ErsetzungsplanTest {

    private static String anwenden(String text, List<Ersetzung> plan) {
        StringBuilder sb = new StringBuilder();
        int pos = 0;
        for (Ersetzung r : plan) {
            sb.append(text, pos, r.start()).append(r.neu());
            pos = r.ende();
        }
        return sb.append(text.substring(pos)).toString();
    }

    private static Finding fund(FindingType typ, String text, String wert) {
        int start = text.indexOf(wert);
        return Finding.manual(typ, wert, start, start + wert.length());
    }

    @Test
    void ohneFundeIstDerPlanLeerUndBereich3GleichDemText() throws Exception {
        String text = "Dienst neu gestartet";
        assertEquals(List.of(), Ersetzungsplan.ausAuswahl(text, List.of(), PlaceholderMapping.empty(), text));
    }

    @Test
    void jederAngewaehlteFundBekommtSeinenPlatzhalter_dieBereicheErgebenBereich3() throws Exception {
        String text = "Mail a@example.org und b@example.org, nochmal a@example.org";
        List<Finding> funde = List.of(fund(FindingType.EMAIL, text, "a@example.org"),
                Finding.manual(FindingType.EMAIL, "b@example.org", text.indexOf("b@"), text.indexOf("b@") + 13),
                Finding.manual(FindingType.EMAIL, "a@example.org", text.lastIndexOf("a@"), text.length()));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(text, funde);

        List<Ersetzung> plan = Ersetzungsplan.ausAuswahl(text, funde, r.mapping(), r.text());

        assertEquals(3, plan.size());
        assertEquals(r.text(), anwenden(text, plan));
        assertEquals("[[EMAIL_1]]", plan.get(0).neu());
        assertEquals("[[EMAIL_1]]", plan.get(2).neu(), "gleicher Wert, gleicher Platzhalter");
    }

    @Test
    void dieFundeDerEingabeReihenfolgeSpielenKeineRolle() throws Exception {
        String text = "x a@example.org y b@example.org z";
        Finding a = fund(FindingType.EMAIL, text, "a@example.org");
        Finding b = fund(FindingType.EMAIL, text, "b@example.org");
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(text, List.of(a, b));

        List<Ersetzung> plan = Ersetzungsplan.ausAuswahl(text, List.of(b, a), r.mapping(), r.text());

        assertEquals(r.text(), anwenden(text, plan));
    }

    // ------------------------------------------------------------------ Literalschutz

    @Test
    void einPlatzhalterAlsEchterTextInDerLueckeWirdWieTextGeschuetzt() throws Exception {
        String text = "Wert [[EMAIL_1]] steht da und a@example.org";
        List<Finding> funde = List.of(fund(FindingType.EMAIL, text, "a@example.org"));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(text, funde);

        List<Ersetzung> plan = Ersetzungsplan.ausAuswahl(text, funde, r.mapping(), r.text());

        assertEquals(2, plan.size());
        assertEquals(r.text(), anwenden(text, plan));
        assertTrue(r.text().contains("[[TEXT_"), "der Literalschutz hat den echten Platzhalter ersetzt");
    }

    @Test
    void auchEinBeschaedigterPlatzhalterBekannterArtInDerLueckeIstGeschuetzt() throws Exception {
        String text = "defekt [EMAIL_3 oder [[ EMAIL_4 ]] und a@example.org";
        List<Finding> funde = List.of(fund(FindingType.EMAIL, text, "a@example.org"));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(text, funde);

        List<Ersetzung> plan = Ersetzungsplan.ausAuswahl(text, funde, r.mapping(), r.text());

        assertEquals(r.text(), anwenden(text, plan));
        assertEquals(text, new Reidentifier().restore(r.text(), r.mapping()).text());
    }

    @Test
    void zufaelligeTexteMitPlatzhalternErgebenDieselbeAusgabeWieDerPseudonymizer() throws Exception {
        Random zufall = new Random(20261211L);
        String[] bausteine = {"a@example.org", "b@example.org", "[[EMAIL_2]]", "[[TEXT_5]]", "[EMAIL_3", "wort ",
            " [[ PFAD_1 ]] ", "srv-app07.kvbsp.local", "[[", "]]", "x", "192.0.2.47"};
        for (int lauf = 0; lauf < 300; lauf++) {
            StringBuilder sb = new StringBuilder();
            List<int[]> stellen = new ArrayList<>();
            int n = 1 + zufall.nextInt(10);
            for (int i = 0; i < n; i++) {
                String b = bausteine[zufall.nextInt(bausteine.length)];
                if (b.endsWith("example.org") && zufall.nextInt(3) > 0) {
                    stellen.add(new int[] {sb.length(), sb.length() + b.length()});
                }
                sb.append(b);
                if (zufall.nextBoolean()) {
                    sb.append(' ');
                }
            }
            String text = sb.toString();
            List<Finding> funde = new ArrayList<>();
            for (int[] s : stellen) {
                funde.add(Finding.manual(FindingType.EMAIL, text.substring(s[0], s[1]), s[0], s[1]));
            }
            PseudonymizationResult r = new Pseudonymizer().pseudonymize(text, funde);

            List<Ersetzung> plan = Ersetzungsplan.ausAuswahl(text, funde, r.mapping(), r.text());

            assertEquals(r.text(), anwenden(text, plan), "Lauf " + lauf);
            assertEquals(text, new Reidentifier().restore(r.text(), r.mapping()).text(), "Lauf " + lauf);
        }
    }

    // ------------------------------------------------------------------ Pflichtprobe (D-22)

    @Test
    void weichtBereich3AbIstDieAntwortM17() {
        String text = "Mail a@example.org";
        List<Finding> funde = List.of(fund(FindingType.EMAIL, text, "a@example.org"));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(text, funde);

        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> Ersetzungsplan.ausAuswahl(text, funde, r.mapping(), r.text() + "!"));
        assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
        assertFalse(e.getMessage().contains("example"));
    }

    @Test
    void einFundOhnePlatzhalterInDerZuordnungIstM17() {
        String text = "Mail a@example.org";
        List<Finding> funde = List.of(fund(FindingType.EMAIL, text, "a@example.org"));

        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> Ersetzungsplan.ausAuswahl(text, funde, PlaceholderMapping.empty(), "Mail [[EMAIL_1]]"));
        assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
    }

    @Test
    void ungueltigeFundeSindM17_ueberlappung_ausserhalb_andererWert() {
        String text = "Mail a@example.org";
        PlaceholderMapping z = PlaceholderMapping.of(Map.of("[[EMAIL_1]]", "a@example.org"));
        Finding gut = fund(FindingType.EMAIL, text, "a@example.org");
        Finding ueberlappt = Finding.manual(FindingType.EMAIL, "example.org", text.indexOf("example"), text.length());
        Finding aussen = Finding.manual(FindingType.EMAIL, "a@example.org", 10, 23);
        Finding falsch = Finding.manual(FindingType.EMAIL, "b@example.org", 5, 18);
        for (List<Finding> funde : List.of(List.of(gut, ueberlappt), List.of(aussen), List.of(falsch))) {
            DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                    () -> Ersetzungsplan.ausAuswahl(text, funde, z, "Mail [[EMAIL_1]]"));
            assertEquals(Ablehnung.NICHT_GESPEICHERT, e.grund());
        }
    }

    @Test
    void derPlanTraegtNurZahlenImToString() {
        Ersetzung r = new Ersetzung(3, 9, "geheim@example.org");
        assertFalse(r.toString().contains("geheim"));
        assertEquals("Ersetzung[start=3, ende=9, laenge=18]", r.toString());
    }

    // ------------------------------------------------------------------ Rueckwaerts

    @Test
    void ausPlatzhalternErsetztNurBekannteUndErgibtDasErgebnisDesReidentifiers() {
        PlaceholderMapping z = PlaceholderMapping.of(Map.of("[[EMAIL_1]]", "a@example.org", "[[PFAD_2]]",
                "C:\\\\x\\y"));
        String text = "A [[EMAIL_1]] B [[ pfad_2 ]] C [[EMAIL_9]] D [EMAIL_1 E";

        List<Ersetzung> plan = Ersetzungsplan.ausPlatzhaltern(text, z);

        assertEquals(2, plan.size());
        assertEquals(new Reidentifier().restore(text, z).text(), anwenden(text, plan));
    }

    @Test
    void ausPlatzhalternOhneTokenIstLeer() {
        assertEquals(List.of(), Ersetzungsplan.ausPlatzhaltern("kein Platzhalter", PlaceholderMapping.empty()));
    }
}
