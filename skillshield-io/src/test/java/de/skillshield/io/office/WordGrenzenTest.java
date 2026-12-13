package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Teilart;
import de.skillshield.io.export.Restsuche;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Die bekannten Grenzen der Word-Verarbeitung (datei-import-stufe1 T-5; AK-84): je Grenze ein Test, der sie festhaelt.
 * G-19 bis G-25 stehen in der Anforderung und im Plan; neu in T-5 sind G-34 bis G-39 (G-39 steht in
 * {@code DateienWordTest}). Der Rest der Restrisiken aus T-4 (V-8, G-33) ist hier als Test festgehalten, die Dokumente
 * pflegt T-8. Alle Daten sind erfunden.
 */
class WordGrenzenTest {

    private static final String MAIL = "grenze-3b7c@example.org";

    private static OoxmlBaukasten.Docx basis() {
        return new OoxmlBaukasten.Docx().absatz("Betriebshandbuch");
    }

    @Test
    void bekannteGrenzeG34_mcAlternateContentWirdAuchOhneZeichnungAlsObjektAbgelehnt() {
        byte[] docx = basis().absatzXml("<mc:AlternateContent><mc:Choice Requires=\"w14\"><w:r><w:t>x</w:t></w:r>"
                + "</mc:Choice><mc:Fallback><w:r><w:t>x</w:t></w:r></mc:Fallback></mc:AlternateContent>").bytes();

        DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(docx));

        assertEquals(Teilart.OBJEKTE, e.teilart().orElseThrow());
    }

    @Test
    void bekannteGrenzeG35_felderDieEineExterneQuelleLadenOderEtwasAusfuehrenWerdenAbgelehnt() {
        for (String feld : List.of("INCLUDETEXT", "INCLUDEPICTURE", "LINK", "DDE", "DDEAUTO", "IMPORT", "EMBED",
                "DATABASE", "MACROBUTTON")) {
            DateiAbgelehnt e = OfficeTestHilfe.abgelehnt(() -> WordTestHilfe.auszug(
                    basis().feld("", feld + " x", "r").bytes()));
            assertEquals(Teilart.EXTERNE_VERWEISE, e.teilart().orElseThrow(), feld);
        }
    }

    @Test
    void bekannteGrenzeG36_eineUnbekannteNamensraumAdresseWirdWieTextDurchsuchtUndKannSperren() throws Exception {
        String adresse = "http://schemas.microsoft.com/office/word/2099/neu";
        byte[] docx = basis().blockXml("<w:p xmlns:n=\"" + adresse + "\"><w:r><w:t>x</w:t></w:r></w:p>").bytes();

        Auszug a = WordTestHilfe.auszug(docx);

        assertTrue(a.resttexte().contains(adresse), "die Adresse ist Resttext");
        assertFalse(WordTestHilfe.auszug(basis().bytes()).resttexte().contains(
                "http://schemas.openxmlformats.org/wordprocessingml/2006/main"), "bekannte Adressen nicht");
        // ein Scanner, der Adressen findet, laesst die Datei am Rest scheitern (Fehlalarm moeglich, aber sicher)
        Function<String, List<Finding>> adressen = text -> text.startsWith("http://")
                ? List.of(Finding.manual(de.skillshield.core.model.FindingType.TEXT, text, 0, text.length()))
                : List.of();
        // Erweitert durch datei-import-stufe1 T-7: die eine Fassung von pruefen
        assertEquals(1, Restsuche.pruefen(a.resttexte(), Set.of(), adressen, Set.of(), Set.of()).sperrend());
    }

    @Test
    void bekannteGrenzeG37_einFundImRestIstNurDurchEinenGleichenAbgewaehltenWertFrei() {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        List<String> rest = List.of("Lesezeichen " + MAIL);

        assertEquals(1, Restsuche.pruefen(rest, Set.of(), scanner, Set.of(), Set.of()).sperrend());
        assertEquals(1, Restsuche.pruefen(rest, Set.of(), scanner, Set.of("anderer@example.org"), Set.of())
                .sperrend());
        assertEquals(new Restsuche.Ergebnis(0, 1), Restsuche.pruefen(rest, Set.of(), scanner, Set.of(MAIL), Set.of()));
        // verbleibendes Restrisiko (S-3): ein angewaehlter Wert unter der Mindestlaenge oder nicht als ganzes Wort
        // im Rest bleibt dort unerkannt, wenn der Scanner ihn nicht kennt
        Function<String, List<Finding>> keiner = text -> List.of();
        assertEquals(0, Restsuche.pruefen(List.of("ab", "Mustermannx"), Set.of(), keiner, Set.of(),
                Set.of("ab", "Mustermann")).sperrend());
    }

    @Test
    void bekannteGrenzeG37_einWertAlsWortteilOderMitZiffernDahinterBleibtImRestUnerkannt_r5_r6() {
        Function<String, List<Finding>> keiner = text -> List.of();

        assertEquals(0, Restsuche.pruefen(List.of("Mustermannsdorf"), Set.of(), keiner, Set.of(),
                Set.of("Mustermann")).sperrend(), "R5: Wert mitten in einem laengeren Wort");
        assertEquals(0, Restsuche.pruefen(List.of("Mustermann7"), Set.of(), keiner, Set.of(),
                Set.of("Mustermann")).sperrend(), "R6: Ziffer direkt dahinter");
        assertEquals(0, Restsuche.pruefen(List.of("Ann Mus"), Set.of(), keiner, Set.of(),
                Set.of("Anna Mustermann")).sperrend(), "ein Teilwort unter vier Buchstaben wird nicht einzeln gesucht");
        assertEquals(0, Restsuche.pruefen(List.of("Max"), Set.of(), keiner, Set.of(), Set.of("Max Mustermann"))
                .sperrend());
    }

    @Test
    void bekannteGrenzeG37_einAngewaehlterWertGleichEinemElementnamenSperrtDasSpeichern_m3() throws Exception {
        byte[] docx = basis().bytes();
        List<String> rest = WordTestHilfe.auszug(docx).resttexte();
        assertTrue(rest.contains("body"), "der Elementname ist Resttext");

        assertEquals(1, Restsuche.pruefen(rest, Set.of(), text -> List.of(), Set.of(), Set.of("body")).sperrend());
    }

    @Test
    void bekannteGrenzeG38_textAusserhalbVonWtIstRestUndWirdNieErsetzt() throws Exception {
        byte[] docx = basis().blockXml("<w:p><m:oMath xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/"
                + "math\"><m:r><m:t>" + MAIL + "</m:t></m:r></m:oMath></w:p>").bytes();

        Auszug a = WordTestHilfe.auszug(docx);

        assertEquals("Betriebshandbuch", a.text(), "der Formeltext ist keine Einheit");
        assertTrue(a.resttexte().contains(MAIL));
        assertEquals(1, Restsuche.pruefen(a.resttexte(), Set.of(), DateiTestHilfe.standard(), Set.of(), Set.of())
                .sperrend());
    }

    @Test
    void bekannteGrenzeG33undV8_dieVerweisKennungHatBisSechsZiffern_diePruefstandsformDerTeilnamenIstZulaessig()
            throws Exception {
        assertTrue(Paketregeln.verweisIdUeblich("rId999999"));
        assertFalse(Paketregeln.verweisIdUeblich("rId1000000"));
        assertTrue(Paketregeln.teilNameUeblich(Dateiformat.DOCX, "word/headerx123456.xml"));
        assertTrue(Paketregeln.teilNameUeblich(Dateiformat.DOCX, "word/footerx1.xml"));
        assertFalse(Paketregeln.teilNameUeblich(Dateiformat.DOCX, "word/headerxy1.xml"));
        // Restrisiko V-8: Die Ziffern einer Kennung sind kein Resttext (hoechstens sechs je Verweis)
        byte[] docx = basis().kopfzeile("default", "Kopf").bytes();
        docx = WordAbgelehntTest.ersetzeTeil(docx, "word/_rels/document.xml.rels", "Id=\"rId1\"", "Id=\"rId999999\"");
        docx = WordAbgelehntTest.ersetzeTeil(docx, "word/document.xml", "r:id=\"rId1\"", "r:id=\"rId999999\"");

        List<String> rest = WordTestHilfe.auszug(docx).resttexte();

        assertFalse(rest.contains("rId999999") || rest.contains("999999"));
    }

    @Test
    void bekannteGrenzeG38_einTextknotenMitZeilenumbruchIstRest() throws Exception {
        byte[] docx = basis().absatzXml("<w:r><w:t xml:space=\"preserve\">a&#10;" + MAIL + "</w:t></w:r>").bytes();

        Auszug a = WordTestHilfe.auszug(docx);

        assertEquals("Betriebshandbuch", a.text());
        assertTrue(a.resttexte().contains("a\n" + MAIL));
    }
}
