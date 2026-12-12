package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.export.Ersetzung;
import de.skillshield.io.export.Ersetzungsplan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Funde ueber mehrere Textabschnitte (Laeufe) und Leerraum (datei-import-stufe1 T-5, D-21; AK-39, AK-40, G-7): Der
 * Platzhalter steht in dem Abschnitt, in dem der Fund beginnt, die uebrigen verlieren nur die Zeichen, jedes Element
 * bleibt (auch ein leer gewordenes) mit seiner Formatierung, und kein Leerzeichen geht verloren. Gelesen wird mit
 * dem JDK-DOM, unabhaengig vom Produkt. Alle Daten sind erfunden.
 */
class WordLaeufeTest {

    private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String XML = "http://www.w3.org/XML/1998/namespace";

    /** Ein Lauf, wie der unabhaengige Leser ihn sieht: Formatierung, Text und Leerraum-Kennzeichnung. */
    private record Lauf(String format, String text, String leerraum) {
    }

    private static List<Lauf> laeufe(byte[] docx, int absatz) {
        byte[] teil = WordTestHilfe.teileMitJdk(docx).get("word/document.xml");
        Element p = (Element) WordTestHilfe.dom(teil).getElementsByTagNameNS(W, "p").item(absatz);
        List<Lauf> liste = new ArrayList<>();
        NodeList rs = p.getElementsByTagNameNS(W, "r");
        for (int i = 0; i < rs.getLength(); i++) {
            Element r = (Element) rs.item(i);
            StringBuilder format = new StringBuilder();
            NodeList rpr = r.getElementsByTagNameNS(W, "rPr");
            if (rpr.getLength() > 0) {
                for (var k = rpr.item(0).getFirstChild(); k != null; k = k.getNextSibling()) {
                    format.append(k.getLocalName());
                }
            }
            NodeList ts = r.getElementsByTagNameNS(W, "t");
            Element t = (Element) ts.item(0);
            liste.add(new Lauf(format.toString(), t == null ? null : t.getTextContent(),
                    t == null ? "" : t.getAttributeNS(XML, "space")));
        }
        return liste;
    }

    private static byte[] ersetzen(byte[] docx, String wert) throws Exception {
        Auszug a = WordTestHilfe.auszug(docx);
        int start = a.text().indexOf(wert);
        assertTrue(start >= 0, "der Wert steht im Text");
        List<Finding> funde = List.of(Finding.manual(FindingType.EMAIL, wert, start, start + wert.length()));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);
        return a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());
    }

    // ------------------------------------------------------------------ AK-39

    @Test
    void einFundUeberZweiLaeufeStehtImLaufDesAnfangsUndDerRestVerliertNurZeichen() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzLaeufe("Mail max.muster@", "example.org gesendet").bytes();

        List<Lauf> l = laeufe(ersetzen(docx, "max.muster@example.org"), 0);

        assertEquals(List.of(new Lauf("b", "Mail [[EMAIL_1]]", ""), new Lauf("i", " gesendet", "preserve")), l);
    }

    @Test
    void einFundUeberDreiLaeufeMitFettUndKursivBleibtAlsDreiElementeErhalten() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzLaeufe("Vorne max.mu", "ster@exam", "ple.org hinten").bytes();

        List<Lauf> l = laeufe(ersetzen(docx, "max.muster@example.org"), 0);

        assertEquals(3, l.size());
        assertEquals(new Lauf("b", "Vorne [[EMAIL_1]]", ""), l.get(0));
        assertEquals(new Lauf("i", "", ""), l.get(1), "der leer gewordene Lauf bleibt als Element erhalten");
        assertEquals(new Lauf("", " hinten", "preserve"), l.get(2));
    }

    @Test
    void textVorUndNachDemFundBleibtUnveraendert_auchBeiMehrerenFundenImAbsatz() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzLaeufe("a@example.org und b@exa", "mple.org und c@example.org")
                .bytes();
        Auszug a = WordTestHilfe.auszug(docx);
        List<Finding> funde = DateiTestHilfe.standard().apply(a.text());
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);

        byte[] aus = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());

        assertEquals("[[EMAIL_1]] und [[EMAIL_2]] und [[EMAIL_3]]", WordTestHilfe.text(aus));
        assertEquals(2, laeufe(aus, 0).size());
    }

    // ------------------------------------------------------------------ AK-40

    @Test
    void einLaufDerDurchDenAbzugMitLeerraumBeginntBekommtDieKennzeichnungLeerraumErhalten() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(OoxmlBaukasten.Docx.lauf("Adresse max@exam", "")
                + "<w:r><w:t>ple.org der Firma</w:t></w:r>").bytes();

        List<Lauf> l = laeufe(ersetzen(docx, "max@example.org"), 0);

        assertEquals(" der Firma", l.get(1).text());
        assertEquals("preserve", l.get(1).leerraum());
    }

    @Test
    void einVorhandenesLeerraumErhaltenBleibtUndEinDefaultWirdAufPreserveGesetzt() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml("<w:r><w:t xml:space=\"preserve\">  max@exam</w:t></w:r>"
                + "<w:r><w:t xml:space=\"default\">ple.org der</w:t></w:r>").bytes();

        List<Lauf> l = laeufe(ersetzen(docx, "max@example.org"), 0);

        assertEquals("  [[EMAIL_1]]", l.get(0).text());
        assertEquals("preserve", l.get(0).leerraum());
        assertEquals(" der", l.get(1).text());
        assertEquals("preserve", l.get(1).leerraum());
    }

    @Test
    void werteMitXmlSonderzeichenBleibenWohlgeformt_dasOriginalIstNachDerRueckuebersetzungGleich() throws Exception {
        PlaceholderMapping z = PlaceholderMapping.of(Map.of("[[TEXT_1]]", "A&B <x> \"y\" 'z'"));
        byte[] docx = new OoxmlBaukasten.Docx().absatzLaeufe("vor [[TE", "XT_1]] nach").bytes();
        Auszug a = WordTestHilfe.auszug(docx);
        List<Ersetzung> plan = Ersetzungsplan.ausPlatzhaltern(a.text(), z);
        String erwartet = new Reidentifier().restore(a.text(), z).text();

        byte[] aus = a.schreiben(plan, erwartet);

        assertEquals("vor A&B <x> \"y\" 'z' nach", WordTestHilfe.text(aus));
        assertEquals("vor A&B <x> \"y\" 'z' nach", WordTestHilfe.textOhneFelder(aus));
        WordTestHilfe.dom(WordTestHilfe.teileMitJdk(aus).get("word/document.xml"));
    }

    @Test
    void bekannteGrenzeG7_dasHinzugefuegteLeerraumErhaltenBleibtNachDerRueckuebersetzungStehen() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatzXml(OoxmlBaukasten.Docx.lauf("Adresse max@exam", "")
                + "<w:r><w:t>ple.org der Firma</w:t></w:r>").bytes();
        Auszug a = WordTestHilfe.auszug(docx);
        List<Finding> funde = List.of(Finding.manual(FindingType.EMAIL, "max@example.org", 8, 23));
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), funde);
        byte[] pseudo = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), funde, r.mapping(), r.text()), r.text());

        Auszug b = WordTestHilfe.auszug(pseudo);
        byte[] zurueck = b.schreiben(Ersetzungsplan.ausPlatzhaltern(b.text(), r.mapping()), a.text());

        assertEquals(a.text(), WordTestHilfe.text(zurueck));
        List<Lauf> l = laeufe(zurueck, 0);
        assertEquals("preserve", l.get(1).leerraum(), "G-7: xml:space bleibt stehen");
        assertEquals(2, l.size(), "die Laeufe bleiben, die Abschnittsgrenze liegt aber am ersten Lauf (G-7)");
        assertEquals("Adresse max@example.org", l.get(0).text());
        assertEquals(" der Firma", l.get(1).text());
        assertFalse(WordTestHilfe.text(docx).isEmpty());
    }
}
