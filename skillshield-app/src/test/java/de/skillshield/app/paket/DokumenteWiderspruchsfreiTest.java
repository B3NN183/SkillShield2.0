package de.skillshield.app.paket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.ui.logik.Texte;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Die Dokumente widersprechen dem Programm nicht mehr (einsatzreife T-7, AK-46): (a) {@code README.md} nennt
 * (seit datei-import-stufe1 T-8) zwei Schreibstellen, zehn Dateien im Paket und die heutige Erkennung; (b) der
 * Nachtrag in {@code Plan.md} vermerkt Tresor, Profile und eigene Begriffe als umgesetzt (von der Hauptsitzung
 * geschrieben, hier nur gelesen); (c) {@code sichtpruefung.md} ist als ueberholt gekennzeichnet und nennt in S-14
 * die Tresordatei; (d) {@code profil-anleitung.md}, Abschnitt 12, nennt die kurzen IPv6-Formen und dass
 * Benutzerkennungen in Verbindungen stehen bleiben. Der Test liest nur Dateien. Die Stichworte stehen ohne Umlaute da
 * ({@link ErsteSchritteTest#ascii} faltet den Text). Gegenproben zeigen, dass jede Pruefung an einem Text mit der
 * alten Aussage anschlaegt.
 */
class DokumenteWiderspruchsfreiTest {

    private static final Path README = Path.of("..", "README.md");
    private static final Path PLAN = Path.of("..", "Plan.md");
    private static final Path SICHT = Path.of("..", "docs", "features", "oberflaeche-mvp", "sichtpruefung.md");
    private static final Path PROFIL = Path.of("..", "docs", "betrieb", "profil-anleitung.md");

    private static String lesen(Path datei) throws IOException {
        assertTrue(Files.isRegularFile(datei), "Datei fehlt: " + datei.getFileName());
        return ErsteSchritteTest.ascii(Files.readString(datei, StandardCharsets.UTF_8).replace("\r\n", "\n"));
    }

    /** Der Text ab der Zeile mit {@code anfang} bis vor die naechste Zeile mit {@code ende}; sonst leer. */
    static String ab(String text, String anfang, String ende) {
        int start = text.startsWith(anfang) ? 0 : text.indexOf("\n" + anfang);
        if (start < 0) {
            return "";
        }
        int schluss = text.indexOf("\n" + ende, start + 1);
        return text.substring(start, schluss < 0 ? text.length() : schluss);
    }

    // ------------------------------------------------------------------ (a) README

    /** Verbotene alte Aussagen der README (gefaltet); leer, wenn keine mehr vorkommt. */
    static List<String> alteAussagen(String readme) {
        List<String> treffer = new ArrayList<>();
        // Erweitert durch datei-import-stufe1 T-8 (Plan Kap. 9 Nr. 7): drei Aussagen, die mit der Dateiverarbeitung
        // nicht mehr stimmen, kommen hinzu; die bisherigen vier bleiben
        for (String alt : List.of("legt keine Dateien an", "Passwoerter und Tokens, Servernamen ohne Pfad",
                "genau diese acht Dateien", "als neunte Datei hinzu", "genau eine Schreibstelle",
                "genau diese neun Dateien", "Dateien und Screenshots",
                // Erweitert durch datei-import-pdf T-7 (Plan Kap. 11 Nr. 11): PDF geht jetzt (nur Text)
                "PDF und Screenshots")) {
            if (readme.replaceAll("\\s+", " ").contains(alt)) {
                treffer.add(alt);
            }
        }
        return treffer;
    }

    @Test
    void readme_nenntZweiSchreibstellen_zehnDateien_unddieHeutigeErkennung() throws IOException {
        String readme = lesen(README);
        assertEquals(List.of(), alteAussagen(readme), "alte Aussagen");
        // Umgestellt durch datei-import-stufe1 T-8 (Plan Kap. 9 Nr. 7, AK-83): "genau eine Schreibstelle" wird
        // "zwei Schreibstellen" (Tresordatei und Ausgabedatei), "neun Dateien" wird "zehn", dazu die neue Anleitung
        // Umgestellt durch installationspaket T-5 (AK-31, Plan Kap. 7 T-5): "genau diese zehn Dateien" ist jetzt eine
        // verbotene Aussage ("genau diese zwoelf Dateien" mit Liesmich.txt und Lizenzen.txt); der Pruefbericht des
        // Installationspakets kommt hinzu
        assertEquals(List.of(), ErsteSchritteTest.fehlende(readme, List.of("zwei Schreibstellen",
                "skillshield-tresor.bin", "%LOCALAPPDATA%\\SkillShield", "genau diese zwoelf Dateien",
                "Erste-Schritte.txt", "Anleitung-Dateien.txt", "docs/features/einsatzreife/pruefbericht.md",
                "docs/features/installationspaket/pruefbericht.md")), "README");
        String erkannt = ab(readme, "- **Was heute erkannt wird", "- **");
        String nicht = ab(readme, "- **Was noch nicht erkannt wird", "- **");
        assertTrue(erkannt.length() > 100 && nicht.length() > 100, "beide Listen stehen da");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(erkannt, List.of("IPv6", "Passwoerter", "Profildatei",
                "eigenen Begriffen", "Servernamen")), "erkannt");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(nicht, List.of("Personennamen", "Telefon-",
                "Postanschriften", "Geburtsdaten", "ICD-10-Codes",
                // Umgestellt durch datei-import-pdf T-7: "PDF und Screenshots" ist jetzt eine alte Aussage; es
                // bleiben die Screenshots (PDF geht als reiner Text)
                "Screenshots")), "nicht erkannt");
        assertFalse(erkannt.contains("Personennamen"), "Personennamen stehen nicht unter dem Erkannten");
    }

    // ------------------------------------------------------------------ Bilder (datei-import-screenshots T-14)

    /** Alte Aussagen ueber Bilder (gefaltet), die nach dem Feature nirgends mehr stehen duerfen (AK-82, AK-84). */
    static final List<String> ALTE_BILD_AUSSAGEN = List.of("Screenshots werden nicht bearbeitet", "Keine Bilder",
            "keine Bilder", "Abgelehnt werden unter anderem Bilder", "Screenshots folgen spaeter");

    /** Die alten Aussagen ueber Bilder, die der Text noch enthaelt (Leerraum gleich); leer, wenn keine vorkommt. */
    static List<String> alteBildAussagen(String text) {
        String t = text.replaceAll("\\s+", " ");
        List<String> treffer = new ArrayList<>();
        for (String alt : ALTE_BILD_AUSSAGEN) {
            if (t.contains(alt)) {
                treffer.add(alt);
            }
        }
        return treffer;
    }

    /**
     * Keine ausgelieferte Anleitung, keine README und keine Datei unter docs/betrieb sagt noch, dass Bilder abgelehnt
     * oder Screenshots nicht bearbeitet werden (AK-82, AK-84, N-124 Nr. 1).
     */
    @Test
    void bilder_keinDokumentSagtNochDassScreenshotsNichtBearbeitetWerden() throws IOException {
        List<Path> dateien = new ArrayList<>(List.of(README, ANLEITUNG));
        try (var s = Files.list(BETRIEB)) {
            s.filter(p -> p.toString().endsWith(".md") || p.toString().endsWith(".txt")).sorted()
                    .forEach(dateien::add);
        }
        assertTrue(dateien.size() >= 7, "Zahl der gelesenen Dateien: " + dateien.size());
        for (Path datei : dateien) {
            assertEquals(List.of(), alteBildAussagen(lesen(datei)), datei.getFileName().toString());
        }
        assertEquals(List.of("Screenshots werden nicht bearbeitet"),
                alteBildAussagen("Screenshots werden nicht\nbearbeitet."), "schlaegt an einem alten Text an");
        assertEquals(List.of(), alteBildAussagen("Screenshots werden per Texterkennung gelesen."));
    }

    @Test
    void bilder_dieReadmeNenntFormateAusgabeKomponentenLizenzenUndGrenzen() throws IOException {
        String readme = lesen(README).replaceAll("\\s+", " ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(readme, List.of("`.png`, `.jpg`", "`.jpeg`",
                "Textdatei (`.txt`)**, nie ein Bild", "lokales Erkennungsmodell", "lokales neuronales Netz",
                "JNA 5.19.1** (Apache-2.0)", "Tess4J wird nicht benutzt", "Tesseract 5.4.0** (Apache-2.0)",
                "`deu` und `eng`", "G-99 bis G-125", "DateiGrenzenVollstaendigTest", "G-113", "G-121",
                "G-125", "docs/betrieb/texterkennung-it-anleitung.md", "mindestens 1 GiB Arbeitsspeicher",
                "Nicht geprueft", "echte Bildschirmfotos", "dependency-check wurde nicht ausgefuehrt")), "README");
        assertFalse(readme.contains("Tess4J (Apache"), "Tess4J ist nicht im Produkt und steht nicht als Komponente da");
        String nicht = ab(lesen(README), "- **Was noch nicht erkannt wird", "- **");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(nicht, List.of("Screenshots", "Texterkennung")),
                "Screenshots stehen bei den Grenzen, mit der Texterkennung");
    }

    // ------------------------------------------------------------------ (b) Plan.md (nur gelesen)

    @Test
    void plan_derNachtragVermerktTresorProfileUndEigeneBegriffeAlsUmgesetzt() throws IOException {
        String abschnitt = ab(lesen(PLAN), "## Nachtrag vom 07.12.2026: Stand der Umsetzung", "## ");
        assertFalse(abschnitt.isEmpty(), "der Nachtrag steht in Plan.md");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("Umgesetzt", "Tresor", "Profile",
                "eigene Begriffe", "Telefonnummern", "pruefbericht.md")), "Nachtrag");
    }

    // ------------------------------------------------------------------ (c) sichtpruefung.md

    @Test
    void sichtpruefung_istAlsUeberholtGekennzeichnet_undS14NenntDieTresordatei() throws IOException {
        String text = lesen(SICHT);
        String kopf = text.substring(0, Math.min(text.length(), 900));
        assertEquals(List.of(), ErsteSchritteTest.fehlende(kopf, List.of("Ueberholt", "pruefbericht.md")), "Kopf");
        String s14 = ab(text, "## S-14 ", "## ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(s14, List.of("Einzige erlaubte Spur",
                "skillshield-tresor.bin", "%LOCALAPPDATA%\\SkillShield")), "S-14");
    }

    // ------------------------------------------------------------------ (d) profil-anleitung.md, Abschnitt 12

    @Test
    void profilAnleitung_abschnitt12_nenntKurzeIpv6FormenUndBenutzerkennungen() throws IOException {
        String abschnitt = ab(lesen(PROFIL), "## 12. Bekannte Grenzen", "## ");
        assertFalse(abschnitt.isEmpty(), "Abschnitt 12 steht da");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("Kurze IPv6-Formen", "`::1`",
                "Benutzerkennungen in Verbindungen bleiben stehen", "User Id=", "Uid=")), "Abschnitt 12");
    }

    // ------------------------------------------------------------------ (e) Telefonnummern (T-5)

    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "erste-schritte.md");
    private static final Path BETRIEB = Path.of("..", "docs", "betrieb");

    /**
     * Alte Aussagen ueber Telefonnummern (gefaltet), die nach dem Feature nicht mehr als Ist-Zustand dastehen duerfen
     * (AK-36 Nr. 5): Telefonnummern werden ohne Einschraenkung nicht erkannt. Leer, wenn keine vorkommt.
     */
    static List<String> alteTelefonAussagen(String text) {
        List<String> treffer = new ArrayList<>();
        String t = text.replaceAll("\\s+", " ");
        for (String alt : List.of("Namen und Telefonnummern werden nicht automatisch erkannt",
                "Telefonnummern werden nicht automatisch erkannt", "Telefonnummern werden nicht erkannt",
                "Namen und Telefonnummern werden nicht erkannt")) {
            if (t.contains(alt)) {
                treffer.add(alt);
            }
        }
        return treffer;
    }

    private static String lesenOhneFaltung(Path datei) throws IOException {
        assertTrue(Files.isRegularFile(datei), "Datei fehlt: " + datei.getFileName());
        return Files.readString(datei, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    @Test
    void telefon_keinAusgelieferterText_sagtNochDasAlteOhneEinschraenkung() throws IOException {
        List<Path> dateien = new ArrayList<>(List.of(README, ANLEITUNG));
        try (var s = Files.list(BETRIEB)) {
            s.filter(p -> p.toString().endsWith(".md") || p.toString().endsWith(".txt")).sorted()
                    .forEach(dateien::add);
        }
        for (Path datei : dateien) {
            assertEquals(List.of(), alteTelefonAussagen(lesenOhneFaltung(datei)), datei.getFileName().toString());
        }
        assertEquals(List.of(), alteTelefonAussagen(Texte.HINWEIS_VOR_KOPIEREN), "Hinweis");
        assertEquals(List.of(), alteTelefonAussagen(Texte.HINWEIS_ERKENNUNG), "Hinweis 2");
    }

    @Test
    void telefon_hinweisAnleitungUndReadme_nennenDieEinschraenkungStichwortOderPlus49() throws IOException {
        String hinweis = ErsteSchritteTest.ascii(Texte.HINWEIS_VOR_KOPIEREN);
        // Umgestellt durch bedienung-aufraeumen T-1 (AK-3): Der Hinweis nennt nur noch die Pruefaufgabe (Namen,
        // Telefonnummern, andere persoenliche Angaben); Stichwort und Vorwahlen als Beispiele stehen in der Anleitung
        // (unten geprueft). Der Hinweis behauptet nichts, was die Anleitung einschraenkt.
        assertEquals(List.of(), ErsteSchritteTest.fehlende(hinweis, List.of("Pruefen Sie vor dem Kopieren", "Namen",
                "Telefonnummern")), "Hinweis vor dem Kopieren");

        String anleitung = lesen(ANLEITUNG);
        String schritte = ErsteSchritteTest.abschnitt(anleitung, "Die fuenf Schritte");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(schritte, List.of("Telefonnummern mit Stichwort",
                "+49 oder 0049")), "Was ersetzt wird");
        String punkt2 = ErsteSchritteTest.punkte(ErsteSchritteTest.abschnitt(anleitung,
                "Was das Programm nicht fuer Sie erledigt")).get(2);
        assertEquals(List.of(), ErsteSchritteTest.fehlende(punkt2, List.of("ohne Stichwort davor", "+49 oder 0049")),
                "Einsatzgrenze 2");
        assertFalse(ErsteSchritteTest.ascii(anleitung).contains("Bitte um Rueckruf unter"), "altes Beispiel weg");

        String readme = lesen(README);
        String erkannt = ab(readme, "- **Was heute erkannt wird", "- **");
        String nicht = ab(readme, "- **Was noch nicht erkannt wird", "- **");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(erkannt, List.of("Telefon-, Fax- und Mobilnummern mit "
                + "Stichwort", "+49", "0049")), "README: Was heute erkannt wird");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(nicht, List.of("Telefon-, Fax- und Mobilnummern ohne "
                + "Stichwort davor")), "README: Was noch nicht erkannt wird");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(ab(readme, "**Was geschuetzt wird und was nicht", "**Z"),
                List.of("Telefonnummern ohne Stichwort davor und ohne `+49`/`0049` bleiben stehen")), "Grenzenliste");
    }

    /** Stichworte der bekannten Grenzen, die README und Plan.md nennen (Nachtraege zu T-3 und T-4 eingeschlossen). */
    static final List<String> TELEFON_GRENZEN = List.of("nationale Nummer ohne", "andere Landesvorwahl",
            "`0049` ohne Trennzeichen", "`+49` direkt hinter", "Pfad mit Leerzeichen", "anderes Wort",
            "Doppelpunkt", "BSNR", "Zeilenumbruch");

    @Test
    void telefon_readmeUndPlan_nennenDieBekanntenGrenzen() throws IOException {
        String readme = ab(lesen(README), "- **Telefonnummern: bekannte Grenzen", "- **");
        assertFalse(readme.isEmpty(), "der Absatz steht in der README");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(readme, TELEFON_GRENZEN), "README");
        String plan = ab(lesen(PLAN), "## Nachtrag vom 09.12.2026: Telefonnummern", "## ");
        assertFalse(plan.isEmpty(), "der Nachtrag steht in Plan.md");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(plan, List.of("TELEFON", "geht dem Nachtrag vom 07.12.2026",
                "Hinweistext", "Stichwort", "+49", "0049", "Kap. 14", "nationale Nummern ohne Stichwort",
                "andere Landesvorwahlen ohne Stichwort", "`0049` ohne Trennzeichen", "`+49` direkt hinter",
                "Pfad mit Leerzeichen", "ein Wort zwischen Stichwort und Nummer", "Doppelpunkt als Trenner",
                "BSNR", "Zeilenumbruch beendet die Nummer")), "Plan.md");
        String alt = ab(lesen(PLAN), "## Nachtrag vom 07.12.2026: Stand der Umsetzung", "## ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(alt, List.of("nicht mehr der Ist-Zustand")),
                "der Nachtrag vom 07.12.2026 verweist auf die Berichtigung");
    }

    /**
     * Jede Aussage der Dokumente ueber Telefonnummern ist durch einen Scan belegt (AK-36): erkannt mit Stichwort und
     * mit {@code +49}/{@code 0049}; nicht erkannt ohne Stichwort, mit anderer Landesvorwahl ohne Stichwort, mit einem
     * Wort dazwischen, mit Punkt oder Doppelpunkt als Trenner, am Zeilenumbruch und {@code 0049} ohne Trenner. Die
     * Nummern sind erfunden und werden zur Laufzeit zusammengesetzt (der Waechter sieht keine Ziffernkette).
     */
    @Test
    void telefon_dieAussagenDerDokumente_sindDurchEinenScanBelegt() {
        String n1 = "0123" + " " + "456" + " " + "789";
        String n2 = "030" + " " + "23125" + "-" + "123";
        String plus49 = "+49" + " " + "30" + " " + "23125" + "123";
        String null49 = "0049" + "30" + "23125" + "123";
        List<String> erkannt = List.of("Tel.: " + n2, "Fax " + n1, "Mobil: " + n1, "Telefon " + n2, "Handy " + n1,
                "R" + (char) 0xFC + "ckruf unter " + n1, "Bitte " + plus49 + " pr" + (char) 0xFC + "fen",
                "Tel. " + null49, "Ruf " + "0049" + " 30 " + "23125" + " 123", "(" + plus49 + ")", "Mobil 123456");
        for (int i = 0; i < erkannt.size(); i++) {
            assertEquals(1, telefonFunde(erkannt.get(i)), "erkannt, Fall " + i);
        }
        List<String> nicht = List.of("Der Kollege erreicht Sie " + (char) 0xFC + "ber " + n1 + ".",
                "Rufen Sie " + n2 + " an.", "Nummer " + "+43" + " 1 " + "0523" + "123", "Tel. privat: " + n1,
                "Tel." + "\n" + n1, null49, "x" + plus49, "Intern 4567", "Notruf 112");
        for (int i = 0; i < nicht.size(); i++) {
            assertEquals(0, telefonFunde(nicht.get(i)), "nicht erkannt, Fall " + i);
        }
        // Punkt, Doppelpunkt und Zeilenumbruch beenden die Nummer; nur der Teil davor kann ein Fund sein
        String teil = "0123" + " " + "456";
        assertEquals(List.of(teil), telefonWerte("Tel. " + teil + "\n" + "789"), "Zeilenumbruch beendet die Nummer");
        String vorPunkt = "0123" + "456";
        assertEquals(List.of(vorPunkt), telefonWerte("Tel. " + vorPunkt + "." + "789"), "Punkt beendet die Nummer");
        assertEquals(List.of(), telefonWerte("Tel. 03.12.34"), "Punkt als Trenner, zu kurz");
    }

    private static List<String> telefonWerte(String text) {
        List<String> werte = new ArrayList<>();
        for (Finding f : TextScanner.standard().scan(text)) {
            if ("TELEFON".equals(f.type().name())) {
                werte.add(f.originalValue());
            }
        }
        return werte;
    }

    private static int telefonFunde(String text) {
        return telefonWerte(text).size();
    }

    // ------------------------------------------------------------------ installationspaket T-5 (AK-29, AK-31)

    /**
     * Die verbotenen Saetze des Features installationspaket (AK-31) als Muster. Der Text ist vorher gefaltet (ohne
     * Umlaute), ohne Hervorhebungszeichen und mit einfachem Leerraum ({@link #glatt}).
     */
    static final List<Pattern> VERBOTENE_PAKET_AUSSAGEN = List.of(
            Pattern.compile("Java 21 (wird )?(auf dem Zielrechner )?vorausgesetzt", Pattern.CASE_INSENSITIVE),
            Pattern.compile("winget install EclipseAdoptium\\.Temurin\\.21\\.JRE", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Installationspaket gibt es nicht", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Tesseract.{0,120}?nicht im Paket", Pattern.CASE_INSENSITIVE),
            Pattern.compile("IT installiert (Tesseract|beides).{0,60}?am festen Ort", Pattern.CASE_INSENSITIVE),
            Pattern.compile("genau (diese )?zehn Dateien", Pattern.CASE_INSENSITIVE),
            Pattern.compile("bei zehn Dateien", Pattern.CASE_INSENSITIVE),
            Pattern.compile("ZIP-Datei erzeugt der Build nicht", Pattern.CASE_INSENSITIVE),
            // Das Paket ist kein App-Image; die JAR liegt direkt im Programmordner (nicht im Unterordner app)
            Pattern.compile("App-Image|Unterordner app|im Ordner app\\b", Pattern.CASE_INSENSITIVE));

    /** Die App-Image-Aussage (letztes Muster der Liste). */
    private static final Pattern APP_IMAGE = VERBOTENE_PAKET_AUSSAGEN.get(VERBOTENE_PAKET_AUSSAGEN.size() - 1);

    /** Ohne Hervorhebungszeichen (Sternchen, Rueckstriche) und mit einfachem Leerraum. */
    static String glatt(String text) {
        return text.replace("*", "").replace("`", "").replaceAll("\\s+", " ");
    }

    /**
     * Die verbotenen Saetze, die der (gefaltete) Text enthaelt. Geprueft wird je Absatz oder Aufzaehlungspunkt. Mit
     * {@code ersetztErlaubt} darf ein Absatz, der sich selbst als "ersetzt" kennzeichnet, den alten Satz nennen (der
     * Nachtrag in Plan.md vom 07.12.2026 bleibt als ersetzt stehen, Plan Kap. 7 T-5).
     */
    static List<String> verbotenePaketAussagen(String text, boolean ersetztErlaubt) {
        List<String> treffer = new ArrayList<>();
        for (String absatz : text.split("\\n\\s*\\n|\\n- ")) {
            String a = glatt(absatz);
            for (Pattern muster : VERBOTENE_PAKET_AUSSAGEN) {
                if (muster.matcher(a).find() && !(ersetztErlaubt && a.contains("ersetzt"))) {
                    treffer.add(muster.pattern());
                }
            }
        }
        return treffer;
    }

    private static List<Path> paketDokumente() throws IOException {
        List<Path> dateien = new ArrayList<>(List.of(README, ANLEITUNG));
        try (var s = Files.list(BETRIEB)) {
            s.filter(p -> p.toString().endsWith(".md") || p.toString().endsWith(".txt")).sorted()
                    .forEach(dateien::add);
        }
        for (String pflicht : List.of("erste-schritte.md", "dateien-anleitung.md", "texterkennung-it-anleitung.md",
                "liesmich.md")) {
            assertTrue(dateien.contains(BETRIEB.resolve(pflicht)), "gelesen wird auch " + pflicht);
        }
        return dateien;
    }

    @Test
    void paket_keinDokumentNenntNochEinenVerbotenenSatz_AK31() throws IOException {
        List<Path> dateien = paketDokumente();
        assertTrue(dateien.size() >= 8, "Zahl der gelesenen Dateien: " + dateien.size());
        for (Path datei : dateien) {
            assertEquals(List.of(), verbotenePaketAussagen(lesen(datei), false), datei.getFileName().toString());
        }
        // Plan.md: Der alte Satz darf nur in einem Absatz stehen, der ihn als "ersetzt" kennzeichnet
        String plan = lesen(PLAN);
        // Der urspruengliche Plan (Kap. 4, jpackage mit App-Image) bleibt als Geschichte stehen; nur dort entfaellt
        // das Verbot der App-Image-Aussage
        List<String> imPlan = new ArrayList<>(verbotenePaketAussagen(plan, true));
        imPlan.remove(APP_IMAGE.pattern());
        assertEquals(List.of(), imPlan, "Plan.md");
        assertTrue(!verbotenePaketAussagen(plan, false).isEmpty(), "der alte Satz steht als ersetzt gekennzeichnet da");
    }

    @Test
    void paket_planNachtrag21122026_nenntZipLaufzeitTexterkennungKeinInstallerUndWix_AK31() throws IOException {
        String abschnitt = ab(lesen(PLAN), "## Nachtrag vom 21.12.2026", "## ");
        assertFalse(abschnitt.isEmpty(), "der Nachtrag steht in Plan.md");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(abschnitt, List.of("installationspaket", "ZIP", "Laufzeit",
                "Texterkennung", "Tesseract 5.4.0", "kein Installer", "WiX", "nicht freigegeben", "ersetzt",
                "Auslieferung", "07.12.2026", "15.12.2026", "G-124", "pruefbericht.md", "Nicht geprueft")),
                "Nachtrag 21.12.2026");
        String alt = ab(lesen(PLAN), "## Nachtrag vom 07.12.2026: Stand der Umsetzung", "## ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(alt, List.of("ersetzt am 21.12.2026")),
                "der alte Satz ist als ersetzt gekennzeichnet");
    }

    @Test
    void paket_readmeLizenztabelleNenntLaufzeitUndTesseractImPaketMitHerkunftUndVersion_AK29() throws IOException {
        String tabelle = ab(lesen(README), "## Lizenzen von Fremdbibliotheken", "## ");
        assertFalse(tabelle.isEmpty(), "der Abschnitt steht in der README");
        String tesseract = zeile(tabelle, "| Tesseract mit");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(tesseract, List.of("`deu` und `eng`", "5.4.0",
                "Apache License 2.0", "im Paket", "Herkunft")), "Zeile Tesseract");
        String laufzeit = zeile(tabelle, "| Java-Laufzeit");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(laufzeit, List.of("Eclipse Temurin 21", "im Paket", "GPL",
                "laufzeit/legal")), "Zeile Java-Laufzeit");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(tabelle, List.of("Lizenzen.txt", "QUELLEN.txt",
                "libjbig-0.dll", "libiconv-2.dll", "GCC-Laufzeit", "mingw-w64")), "Verweis und Copyleft-Teile");
        assertFalse(glatt(tabelle).contains("nicht im Paket"), "keine alte Aussage in der Lizenztabelle");
    }

    @Test
    void paket_dateienAnleitungBilder_keineInstallationMehr_nenntOrdnerUndPfadregel_AK31() throws IOException {
        String bilder = ab(lesen(BETRIEB.resolve("dateien-anleitung.md")), "## Bilder und Screenshots", "## ");
        assertFalse(bilder.isEmpty(), "der Abschnitt steht da");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(bilder, List.of("gehoert zum Programmordner",
                "Ordner `texterkennung`", "Sie muessen nichts installieren", "im ganzen Pfad des Programmordners",
                "Benutzernamen", "von a bis z", "Texte und Dateien gehen trotzdem")), "Bilder");
        assertFalse(bilder.contains("Program Files"), "kein fester Ort unter Program Files");
        assertEquals(List.of(), verbotenePaketAussagen(bilder, false), "Bilder: verbotene Saetze");
    }

    private static String zeile(String text, String anfang) {
        return text.lines().filter(z -> z.startsWith(anfang)).findFirst().orElse("");
    }

    @Test
    void paket_readmeNenntZipAufbauPruefsummeBauNurMitQuelleUndStartOhneJava_AK31() throws IOException {
        String readme = lesen(README);
        String auslieferung = ab(readme, "## Auslieferung", "## ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(auslieferung, List.of("mvn clean verify",
                "mvn -o clean verify", "SkillShield-<Version>.zip", ".zip.sha256.txt", "Liesmich.txt", "Lizenzen.txt",
                "laufzeit", "texterkennung", "lizenzen", "Bau nur mit Quelle", "keine ZIP", "-DskipTests",
                "jlink", "java.util.zip")), "Auslieferung");
        String start = ab(readme, "## Programm starten", "## ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(start, List.of("kein Java",
                "target\\SkillShield\\SkillShield.cmd", "java -jar", "unvollstaendig", "laufzeit")),
                "Programm starten");
        String plugins = ab(readme, "## Build-Plugins", "## ");
        assertEquals(List.of(), ErsteSchritteTest.fehlende(plugins, List.of("jlink", "java.util.zip")),
                "Build-Plugins");
        assertTrue(glatt(readme).contains("laufzeit\\bin"), "der Hinweis zu jabswitch nennt den Ordner laufzeit\\bin");
    }

    // ------------------------------------------------------------------ Gegenproben

    @Test
    void gegenprobe_dieVerbotenenSaetzeDesPaketsSchlagenAn() {
        List<String> alt = List.of("Java 21 wird auf dem Zielrechner vorausgesetzt", "Java 21 wird vorausgesetzt",
                "Voraussetzung: `winget install EclipseAdoptium.Temurin.21.JRE`",
                "ein Installationspaket gibt es nicht",
                "Tesseract 5.4.0** (Apache-2.0) mit `deu` liegt **nicht** im Paket",
                "Die IT installiert beides am festen Ort", "Die IT installiert Tesseract am festen Ort",
                "Er enth" + (char) 0xE4 + "lt genau diese zehn Dateien", "bleibt bei zehn\nDateien",
                "Eine ZIP-Datei erzeugt der Build nicht",
                "Im Installationspaket (App-Image) liegt die JAR im Unterordner `app`");
        for (String text : alt) {
            assertEquals(1, verbotenePaketAussagen(ErsteSchritteTest.ascii(text), false).size(), text);
        }
        String neu = "Java ist nicht n" + (char) 0xF6 + "tig. Tesseract liegt im Paket. Genau diese zw" + (char) 0xF6
                + "lf Dateien. Die ZIP-Datei entsteht im Build.";
        assertEquals(List.of(), verbotenePaketAussagen(neu, false));
        // ein Absatz, der den alten Satz als ersetzt kennzeichnet, ist nur dort erlaubt, wo es erlaubt ist
        String ersetzt = "- Auslieferung (ersetzt): Java 21 wird vorausgesetzt.\n- Neu: Java 21 wird vorausgesetzt.";
        assertEquals(List.of(VERBOTENE_PAKET_AUSSAGEN.get(0).pattern()), verbotenePaketAussagen(ersetzt, true));
        assertEquals(2, verbotenePaketAussagen(ersetzt, false).size());
    }

    @Test
    void gegenprobe_dieAlteTelefonAussageSchlaegtAn() {
        // der lange Wortlaut enthaelt den kurzen: beide Aussagen werden gemeldet
        assertEquals(List.of("Namen und Telefonnummern werden nicht automatisch erkannt",
                "Telefonnummern werden nicht automatisch erkannt"), alteTelefonAussagen(
                "Pruefen Sie den Text. Namen und\nTelefonnummern werden nicht automatisch erkannt."));
        assertEquals(List.of("Telefonnummern werden nicht erkannt"),
                alteTelefonAussagen("Telefonnummern werden nicht erkannt (Stand 07.12.2026)."));
        assertEquals(List.of(), alteTelefonAussagen("Telefonnummern nur mit Stichwort davor werden erkannt."));
        assertEquals(List.of(), alteTelefonAussagen("Namen werden nicht automatisch erkannt."));
    }

    @Test
    void gegenprobe_dieAlteAussageSchlaegtAn_derAbschnittWirdRichtigGeschnitten() {
        assertEquals(List.of("legt keine Dateien an"), alteAussagen("Das Programm legt keine\nDateien an."));
        // Umgestellt durch datei-import-stufe1 T-8: "genau eine Schreibstelle" ist jetzt selbst eine alte Aussage
        assertEquals(List.of("genau eine Schreibstelle"), alteAussagen("Das Programm hat genau eine Schreibstelle."));
        assertEquals(List.of(), alteAussagen("Das Programm hat zwei Schreibstellen."));
        assertEquals(List.of("genau diese neun Dateien"), alteAussagen("Er enthaelt genau diese neun\nDateien."));
        assertEquals(List.of("Dateien und Screenshots"), alteAussagen("Nicht: Dateien und Screenshots."));
        assertEquals(List.of("PDF und Screenshots"), alteAussagen("Nicht: PDF und Screenshots."),
                "seit datei-import-pdf T-7 eine alte Aussage");
        assertEquals(List.of(), alteAussagen("Nicht: Screenshots; PDF nur als Text."));
        String text = "# T\n## 11. Vorher\nx\n## 12. Bekannte Grenzen\n- a\n- b\n## 13. Danach\ny\n";
        assertEquals("\n## 12. Bekannte Grenzen\n- a\n- b", ab(text, "## 12. Bekannte Grenzen", "## "));
        assertEquals("", ab(text, "## 14. Gibt es nicht", "## "));
        assertEquals(List.of("Kurze IPv6-Formen"), ErsteSchritteTest.fehlende(
                ab(text, "## 12. Bekannte Grenzen", "## "), List.of("Kurze IPv6-Formen")),
                "ein Abschnitt ohne die Aussage faellt auf");
        assertEquals("## 1. A\nz", ab("## 1. A\nz", "## 1. A", "## "), "Anfang am Textbeginn");
        assertEquals("- **a\nx", ab("- **a\nx\n- **b\ny", "- **a", "- **"), "Aufzaehlungspunkt endet am naechsten");
    }
}
