package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.pdf.BoesePdfs.Boese;
import de.skillshield.io.pdf.PdfFehlalarmKorpus.Pdf;
import de.skillshield.io.pdf.PdfKorpusSaetze.KorpusPdf;
import de.skillshield.io.pdf.PdfLeckStellen.Stelle;
import de.skillshield.io.pdf.ZufallsPdfs.ZufallsPdf;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Selbstpruefung des Pruefstands (datei-import-pdf T-2, Plan Kap. 10, AK-65 [L]): Jede gueltige Pruefdatei liest PDFBox
 * (als unabhaengiger Leser, streng, nur ueber {@link PdfMessHilfe} mit der Schriftzuordnung ohne Systemschriften) ohne
 * Fehler; jede boese Datei traegt genau ihren einen Fehler (Nachweis auf den Bytes), ihr gueltiger Zwilling liest sich;
 * jede Marke steht an ihrer Stelle; der Fehlalarm-Korpus liefert im gelesenen Text 0 Funde; die Korpus-PDFs, das
 * Referenz-Ticket und die Zufalls-PDFs kommen zeichengleich zurueck. PDFBox liest nie eine boese Datei im Textauszug
 * (die Zwillinge und die gueltigen Grenzdateien ja); gegenseitig rekursive Formulare und Schleifen werden nie
 * ausgefuehrt. Alle Dateien sind ohne PDFBox gebaut ({@link #baukastenKenntKeinePdfbox}). Der Bericht nennt nur Zahlen
 * und schreibt nach {@code target/datei-messung}.
 *
 * <p>Zuordnung Plan-Name zu Pruefstand (Plan Kap. 14, T-2): alle zehn Namen des Plans stehen unveraendert im
 * Paket ({@code PdfBaukasten}, {@code BoesePdfs}, {@code PdfLeckStellen}, {@code PdfFehlalarmKorpus},
 * {@code PdfKorpusSaetze}, {@code ReferenzTicketPdf}, {@code ZufallsPdfs}, {@code PdfPruefstandSiegelTest},
 * {@code PdfBaukastenSelbstpruefungTest}, {@code PdfTestdatenTest}); hinzu kommen die Hilfen
 * {@code PdfPruefLese} (unabhaengiger Leser), {@code PdfVerschluesselung} (Bordmittel des JDK) und
 * {@code PdfBerichtDateien} (Zahlen des Dateiberichts).
 */
class PdfBaukastenSelbstpruefungTest {

    private static final PdfMessHilfe.Bericht BERICHT = new PdfMessHilfe.Bericht("pdf-pruefstand-messung.txt");
    private static final Set<String> ERWARTUNGEN = Set.of("M-3", "M-4", "M-5", "M-7", "M-8", "M-10", "M-13", "M-19",
            "M-20", "GELADEN");

    @BeforeAll
    static void vorbereiten() {
        PdfSchriftMapper.installieren();
    }

    @AfterAll
    static void schreiben() {
        BERICHT.schreibe();
    }

    private static Boese boese(List<Boese> alle, String name) {
        return alle.stream().filter(b -> b.name().equals(name)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------------------------------ ohne PDFBox gebaut

    @Test
    void baukastenKenntKeinePdfbox() throws IOException {
        List<String> ohne = List.of("PdfBaukasten", "BoesePdfs", "PdfLeckStellen", "PdfKorpusSaetze",
                "ReferenzTicketPdf", "ZufallsPdfs", "PdfFehlalarmKorpus", "PdfVerschluesselung", "PdfBerichtDateien");
        for (String name : ohne) {
            Path p = Path.of("src", "test", "java", "de", "skillshield", "io", "pdf", name + ".java");
            String text = Files.readString(p, StandardCharsets.UTF_8);
            assertFalse(text.contains("org.apache"), name + " darf keine Bibliothek ausser dem JDK kennen");
        }
        BERICHT.zeile("AK-65: gebaut ohne PDFBox: " + ohne.size()
                + " Klassen des Pruefstands (Quelltext ohne org.apache)");
    }

    // ------------------------------------------------------------------------------------------ Lecktest

    @Test
    void leckStellen_markeStehtAnIhrerStelle_undPdfboxLiestWieErwartet() throws IOException {
        List<Stelle> stellen = PdfLeckStellen.alle();
        assertTrue(stellen.size() >= 40, "mindestens 40 Stellen: " + stellen.size());
        Set<String> namen = new HashSet<>();
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        int ersetzt = 0;
        int nicht = 0;
        int abgelehnt = 0;
        for (int i = 0; i < stellen.size(); i++) {
            Stelle s = stellen.get(i);
            assertEquals(i + 1, s.nr(), "Nummern ohne Luecke");
            assertTrue(namen.add(s.name()), "Name eindeutig: " + s.name());
            assertTrue(s.marke().matches("lecktest-\\d\\d@example\\.org"), "Form der Marke");
            List<Finding> funde = scanner.apply("Marke " + s.marke());
            assertTrue(funde.stream().anyMatch(f -> f.originalValue().equals(s.marke())),
                    s.name() + ": der Scanner erkennt die Marke als Fund");
            byte[] datei = s.datei().get();
            assertTrue(Arrays.equals(datei, s.datei().get()), s.name() + ": deterministisch");
            assertTrue(s.nachweis().test(datei), s.name() + ": die Marke steht nicht an ihrer Stelle");
            if (s.quellname() != null) {
                assertTrue(s.quellname().contains(s.marke()));
            }
            if (s.quellordner() != null) {
                assertTrue(s.quellordner().contains(s.marke()));
            }
            assertTrue(s.nr() != 51 || s.quellname() != null, "Stelle 51 traegt die Marke im Dateinamen");
            assertTrue(s.nr() != 52 || s.quellordner() != null, "Stelle 52 traegt die Marke im Ordnernamen");
            if (s.beilage() != null) {
                assertTrue(new String(s.beilage(), StandardCharsets.ISO_8859_1).contains(s.marke()));
                assertFalse(PdfPruefLese.enthaelt(datei, s.marke()), s.name() + ": die Marke steht nur in der Beilage");
            }
            switch (s.erwartung()) {
                case ERSETZT -> {
                    ersetzt++;
                    assertTrue(PdfPruefLese.text(datei).contains(s.marke()),
                            s.name() + ": PDFBox liefert die Marke als Seitentext");
                }
                case NICHT_UEBERNOMMEN -> {
                    nicht++;
                    String text = PdfPruefLese.text(datei);
                    assertFalse(text.contains(s.marke()), s.name() + ": die Marke steht nicht im Seitentext");
                    if (s.nr() == 45) {
                        assertTrue(text.contains(PdfLeckStellen.marke(145)), "aktuelle Fassung gelesen");
                    }
                }
                case M7 -> {
                    abgelehnt++;
                    assertThrowsLaden(datei, s.name());
                }
                case M8 -> {
                    abgelehnt++;
                    assertTrue(PdfPruefLese.text(datei).contains(s.marke()),
                            s.name() + ": mit leerem Kennwort entschluesselt PDFBox (Marke ist Seitentext)");
                }
                case M13 -> {
                    abgelehnt++;
                    assertFalse(PdfPruefLese.text(datei).contains(s.marke()), s.name() + ": nicht im Text");
                }
                default -> fail();
            }
        }
        BERICHT.zeile("AK-29: Lecktest-Stellen=" + stellen.size() + " (Marke im Seitentext=" + ersetzt
                + ", nicht uebernommen=" + nicht + ", abgelehnt=" + abgelehnt + "), jede mit Nachweis 'Marke steht an "
                + "ihrer Stelle', jede Marke vom Scanner als Fund erkannt");
    }

    private static void assertThrowsLaden(byte[] datei, String name) {
        try {
            PdfPruefLese.ladeStreng(datei);
        } catch (IOException e) {
            return;
        }
        fail(name + ": PDFBox haette die zerstoerte Datei streng laden muessen");
    }

    // ------------------------------------------------------------------------------------------ boese Dateien

    @Test
    void boeseDateien_jedeTraegtGenauIhrenFehler_derZwillingLiestSich() throws IOException {
        List<Boese> alle = BoesePdfs.alle();
        Set<String> namen = new HashSet<>();
        int gueltig = 0;
        int boese = 0;
        int klein = 0;
        List<String> ausnahmen = new ArrayList<>();
        java.util.Map<String, Integer> proKapitel = new java.util.TreeMap<>();
        java.util.Map<String, Integer> proStufe = new java.util.TreeMap<>();
        for (Boese b : alle) {
            assertTrue(namen.add(b.name()), "Name eindeutig: " + b.name());
            assertTrue(ERWARTUNGEN.contains(b.erwartung()), b.name() + ": Erwartung " + b.erwartung());
            assertEquals(b.gueltig(), b.erwartung().equals("GELADEN"), b.name() + ": GELADEN nur bei gueltigen");
            assertEquals(b.gueltig(), b.stufe() == BoesePdfs.Stufe.KEINE, b.name() + ": Stufe nur bei boesen");
            assertTrue(b.fristSekunden() >= 5 && b.fristSekunden() <= BoesePdfs.FRIST_STANDARD, b.name() + ": Frist");
            proKapitel.merge(b.kapitel(), 1, Integer::sum);
            proStufe.merge(b.stufe().name(), 1, Integer::sum);
            byte[] datei = b.datei().get();
            assertNotNull(datei);
            assertTrue(b.nachweis().test(datei), b.name() + ": die Datei traegt ihren Fehler nicht");
            if (b.gueltig()) {
                gueltig++;
                PdfPruefLese.ladeStreng(datei);
                PdfPruefLese.text(datei);
            } else {
                boese++;
                assertNotNull(b.zwilling(), b.name() + ": ohne Zwilling");
                byte[] zwilling = b.zwilling().get();
                assertFalse(Arrays.equals(datei, zwilling), b.name() + ": gleich ihrem Zwilling");
                PdfPruefLese.ladeStreng(zwilling);
                int diff = diffBereich(datei, zwilling);
                if (b.ausnahme() == null) {
                    klein++;
                    assertTrue(diff > 0 && diff <= BoesePdfs.KLEINER_EINGRIFF,
                            b.name() + ": Differenzbereich zum Zwilling " + diff + " Bytes");
                } else {
                    assertFalse(b.ausnahme().isBlank(), b.name() + ": Ausnahme ohne Begruendung");
                    ausnahmen.add(b.name());
                }
            }
        }
        assertTrue(alle.size() >= 15, "mindestens 15 Pruefdateien ohne PDFBox gebaut");
        BERICHT.zeile("AK-65/AK-34: Pruefdateien=" + alle.size() + " (boese mit Zwilling=" + boese
                + ", gueltige Grenzdateien=" + gueltig + "), je Kapitel " + proKapitel + ", je Stufe " + proStufe);
        BERICHT.zeile("'Genau ein Fehler': kleiner Eingriff (Differenzbereich zum Zwilling hoechstens "
                + BoesePdfs.KLEINER_EINGRIFF + " Bytes, geprueft)=" + klein + ", begruendet ausgenommen="
                + ausnahmen.size() + " " + ausnahmen);
    }

    /** Laenge des Bereichs zwischen dem gemeinsamen Anfang und dem gemeinsamen Ende zweier Dateien. */
    private static int diffBereich(byte[] a, byte[] b) {
        int min = Math.min(a.length, b.length);
        int p = 0;
        while (p < min && a[p] == b[p]) {
            p++;
        }
        int s = 0;
        while (s < min - p && a[a.length - 1 - s] == b[b.length - 1 - s]) {
            s++;
        }
        return Math.max(a.length, b.length) - p - s;
    }

    @Test
    void gueltigKodierteFilterLesenSich_dasBoeseIstNurDerFilter() throws IOException {
        List<Boese> alle = BoesePdfs.alle();
        for (String name : List.of("kette-a85-flate", "lzw-inhalt", "runlength-inhalt")) {
            String text = PdfPruefLese.text(boese(alle, name).datei().get());
            assertTrue(text.contains("Marke lecktest-"), name + ": PDFBox liest die gueltig kodierten Daten");
        }
        // PDFBox liefert aus der doppelten Flate-Kette keinen Text (gemessen); der Beleg ist hier zweimal Inflater.
        boolean gesehen = false;
        for (PdfPruefLese.Strom s : PdfPruefLese.stroeme(boese(alle, "flate-flate").datei().get())) {
            if (s.woerterbuch().contains("/Filter [/FlateDecode /FlateDecode]")) {
                byte[] innen = PdfPruefLese.entpackt(PdfPruefLese.entpackt(s.daten(), 1 << 20), 1 << 20);
                assertTrue(new String(innen, StandardCharsets.ISO_8859_1).contains("Marke lecktest-"));
                gesehen = true;
            }
        }
        assertTrue(gesehen, "flate-flate: Strom mit Kette gefunden");
    }

    private static double flaechenverhaeltnis(byte[] datei) {
        String s = new String(datei, StandardCharsets.ISO_8859_1);
        java.util.regex.Matcher bild = java.util.regex.Pattern
                .compile("q (\\d+) 0 0 (\\d+) \\d+ \\d+ cm /Im1 Do Q").matcher(s);
        assertTrue(bild.find(), "Bildaufruf");
        java.util.regex.Matcher crop = java.util.regex.Pattern.compile("/CropBox \\[0 0 (\\d+) (\\d+)\\]").matcher(s);
        java.util.regex.Matcher media = java.util.regex.Pattern.compile("/MediaBox \\[0 0 (\\d+) (\\d+)\\]")
                .matcher(s);
        java.util.regex.Matcher box = crop.find() ? crop : media;
        assertTrue(box == crop || media.find(), "Seitenbox");
        return (double) Integer.parseInt(bild.group(1)) * Integer.parseInt(bild.group(2))
                / ((double) Integer.parseInt(box.group(1)) * Integer.parseInt(box.group(2)));
    }

    @Test
    void grenzdateien_habenGenauDieZahlenDerGrenze() throws IOException {
        List<Boese> alle = BoesePdfs.alle();
        assertEquals(1_000_000, PdfPruefLese.text(boese(alle, "zeichen-1000000").datei().get()).length());
        assertEquals(1_000_001, PdfPruefLese.text(boese(alle, "zeichen-1000001").datei().get()).length());
        assertEquals(200, PdfPruefLese.seitenzahl(boese(alle, "seiten-200").datei().get()));
        assertEquals(201, PdfPruefLese.seitenzahl(boese(alle, "seiten-201").datei().get()));
        assertEquals(10 * BoesePdfs.MIB, boese(alle, "datei-10-mib-genau").datei().get().length);
        assertEquals(10 * BoesePdfs.MIB + 1, boese(alle, "datei-10-mib-plus1").datei().get().length);
        assertEquals(16L * BoesePdfs.MIB, PdfPruefLese.groessterStrom(boese(alle, "strom-16mib-genau").datei().get(),
                20L * BoesePdfs.MIB));
        assertEquals(16L * BoesePdfs.MIB + 1, PdfPruefLese.groessterStrom(
                boese(alle, "strom-16mib-plus1").datei().get(), 20L * BoesePdfs.MIB));
        assertEquals(32L * BoesePdfs.MIB, PdfPruefLese.entpacktGesamt(
                boese(alle, "viele-stroeme-32mib-genau").datei().get(), 40L * BoesePdfs.MIB));
        assertEquals(32L * BoesePdfs.MIB + 1, PdfPruefLese.entpacktGesamt(
                boese(alle, "viele-stroeme-32mib-plus1").datei().get(), 40L * BoesePdfs.MIB));
        assertEquals(0.5, flaechenverhaeltnis(boese(alle, "bild-halb").datei().get()), "Bild genau halbe MediaBox");
        assertTrue(flaechenverhaeltnis(boese(alle, "bild-knapp-darunter").datei().get()) < 0.5, "knapp darunter");
        assertEquals(0.5, flaechenverhaeltnis(boese(alle, "bild-halb-cropbox").datei().get()), "halbe CropBox");
        assertTrue(flaechenverhaeltnis(boese(alle, "bild-knapp-cropbox").datei().get()) < 0.5, "knapp unter halber "
                + "CropBox");
        assertTrue(flaechenverhaeltnis(boese(alle, "bild-logo-klein").datei().get()) < 0.5, "Logo");
        BERICHT.zeile("AK-32: Grenzdateien genau an der Grenze und bei Grenze plus eins (Zeichen 1000000/1000001, "
                + "Seiten 200/201, Datei 10 MiB/+1 Byte, Strom 16 MiB/+1, alle Stroeme 32 MiB/+1, Bild halbe Seite) "
                + "nachgemessen");
    }

    @Test
    void zweiFassungen_liefernNurDieAktuelleFassung() throws IOException {
        List<Boese> alle = BoesePdfs.alle();
        byte[] zwei = boese(alle, "zwei-fassungen").datei().get();
        String roh = new String(zwei, StandardCharsets.ISO_8859_1);
        int a = roh.indexOf("lecktest-");
        String markeA = roh.substring(a, roh.indexOf("@example.org", a) + "@example.org".length());
        int b = roh.indexOf("lecktest-", a + 1);
        String markeB = roh.substring(b, roh.indexOf("@example.org", b) + "@example.org".length());
        assertNotEquals(markeA, markeB, "zwei verschiedene Marken in den Bytes");
        String text = PdfPruefLese.text(zwei);
        assertTrue(text.contains(markeB), "Text der aktuellen Fassung");
        assertFalse(text.contains(markeA), "Marke der alten Fassung steht nicht im Text");
        BERICHT.zeile("AK-26: Datei mit zwei Fassungen: beide Marken in den Bytes, PDFBox liefert nur die aktuelle");
    }

    // ------------------------------------------------------------------------------------------ Verschluesselung

    @Test
    void verschluesselung_pdfboxEntschluesseltMitLeeremKennwort_ausserZertifikat() throws IOException {
        int gelesen = 0;
        for (PdfVerschluesselung.Art art : PdfVerschluesselung.Art.values()) {
            String marke = PdfLeckStellen.marke(77);
            byte[] datei = BoesePdfs.verschluesselt(art, false, marke);
            assertFalse(PdfPruefLese.enthaelt(datei, marke), art + ": Marke nicht im Klartext");
            if (art == PdfVerschluesselung.Art.ZERTIFIKAT) {
                // Gemessen (PDFBox 3.0.5): Ohne Bouncy Castle (nicht eingebunden, AK-45) wirft PDFBox beim Laden einen
                // Error, keine Exception. Die Vorpruefung auf Encrypt (D-15) muss vor jedem Laden stehen.
                Throwable fehler = null;
                try (PDDocument d = PdfMessHilfe.streng(datei)) {
                    assertFalse(PdfMessHilfe.text(d).contains(marke), "nie Text aus einer Zertifikatsdatei");
                } catch (IOException | NoClassDefFoundError e) {
                    fehler = e;
                }
                assertTrue(fehler instanceof NoClassDefFoundError, "Zertifikatsdatei: Error beim Laden: " + fehler);
                BERICHT.zeile("AK-18: Zertifikatsschutz: PDFBox laedt nicht (NoClassDefFoundError); ein Error, keine "
                        + "Exception: Hinweis fuer T-3/T-4 (Vorpruefung zuerst, Throwable fangen)");
                continue;
            }
            try (PDDocument d = PdfMessHilfe.streng(datei)) {
                assertTrue(d.isEncrypted(), art + ": isEncrypted");
                assertTrue(PdfMessHilfe.text(d).contains(marke), art + ": Marke nach Entschluesselung im Seitentext");
                gelesen++;
            }
        }
        assertEquals(5, gelesen);
        BERICHT.zeile("AK-18: Verschluesselungsarten=" + PdfVerschluesselung.Art.values().length
                + " (RC4 40, RC4 128, AES 128, AES 256, nur Berechtigung, Zertifikat) mit Bordmitteln des JDK gebaut; "
                + "fuenf davon entschluesselt PDFBox mit leerem Kennwort (Nachweis, dass die Bytes stimmen)");
    }

    // ------------------------------------------------------------------------------------------ Fehlalarm-Korpus

    @Test
    void fehlalarmKorpus_32DateienMit120SeitenUndNullFunden() throws IOException {
        List<Pdf> korpus = PdfFehlalarmKorpus.alle();
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        assertEquals(PdfFehlalarmKorpus.DATEIEN, korpus.size());
        int seiten = 0;
        long zeichen = 0;
        int verworfen = 0;
        int funde = 0;
        List<Integer> vorlagen = new ArrayList<>();
        Set<Integer> arten = new HashSet<>();
        for (Pdf p : korpus) {
            arten.add(p.art());
            assertEquals(p.seiten(), PdfPruefLese.seitenzahl(p.bytes()), p.name());
            String text = PdfPruefLese.bereinigt(PdfPruefLese.text(p.bytes()));
            PdfPruefLese.gleich(p.erwartet(), text, p.name() + ": gelesener Text gleich dem geschriebenen");
            funde += scanner.apply(text).size();
            seiten += p.seiten();
            zeichen += text.length();
            verworfen += p.verworfen();
            vorlagen.addAll(p.verworfeneVorlagen());
        }
        assertTrue(korpus.size() >= 30, "mindestens 30 Dateien");
        assertTrue(seiten >= 100, "mindestens 100 Seiten: " + seiten);
        assertEquals(8, arten.size(), "alle acht Arten");
        assertEquals(0, funde, "AK-60: der gelesene Text enthaelt keinen schuetzenswerten Wert");
        assertEquals(0, verworfen, "kein Kandidat des Korpus hatte einen Fund (sonst wuerde der Korpus Fehlalarme "
                + "still ausblenden): Vorlagen " + vorlagen);
        BERICHT.zeile("AK-60: Fehlalarm-Korpus: Dateien=" + korpus.size() + ", Seiten=" + seiten
                + ", Zeichen=" + zeichen + ", Funde im gelesenen Text=" + funde
                + ", beim Bauen aussortierte Kandidaten mit Fund=" + verworfen + " (Vorlagen " + vorlagen + ")");
    }

    // ------------------------------------------------------------------------------------------ Korpus-Saetze

    private static List<String> zeilen(String text) {
        List<String> z = new ArrayList<>(Arrays.asList(text.split("\n", -1)));
        z.removeIf(String::isEmpty);
        return z;
    }

    @Test
    void korpusPdfs_kommenZeichengleichZurueck_auchMitStoerzeichen() throws IOException {
        int saetze = 0;
        int ausgeschlossen = 0;
        int seiten = 0;
        for (KorpusPdf k : PdfKorpusSaetze.standard()) {
            List<String> gelesen = zeilen(PdfPruefLese.text(k.bytes()));
            PdfPruefLese.gleich(k.saetze(), gelesen, k.korpus() + ": je Satz eine Zeile, zeichengleich");
            assertTrue(k.seiten() <= 200);
            saetze += k.saetze().size();
            ausgeschlossen += k.ausgeschlossen();
            seiten += k.seiten();
        }
        int stoer = 0;
        for (KorpusPdf k : PdfKorpusSaetze.mitStoerzeichen()) {
            List<String> gelesen = zeilen(PdfPruefLese.text(k.bytes()));
            assertEquals(k.saetze().size(), gelesen.size(), k.korpus());
            for (int i = 0; i < gelesen.size(); i++) {
                PdfPruefLese.gleich(k.saetze().get(i), PdfPruefLese.bereinigt(gelesen.get(i)),
                        k.korpus() + " Satz " + i + ": bereinigt gleich dem Satz");
            }
            stoer += gelesen.size();
        }
        BERICHT.zeile("AK-14/AK-59: Korpus-PDFs=" + PdfKorpusSaetze.KORPORA.size() + ", Saetze als Zeile=" + saetze
                + " (zeichengleich), ausgeschlossen wegen Steuerzeichen=" + ausgeschlossen + ", Seiten=" + seiten
                + "; Fassung mit Ligaturen, geschuetzten Leerzeichen und weichen Trennstrichen: " + stoer
                + " Saetze, bereinigt gleich dem Satz");
        assertEquals(5826 - 68, saetze, "5758 Saetze wie in der Vorab-Messung V-7 (T-1)");
    }

    // ------------------------------------------------------------------------------------------ Referenz-Ticket

    @Test
    void referenzTicket_dreiFassungen() throws IOException {
        List<String> fliess = zeilen(PdfPruefLese.text(ReferenzTicketPdf.fliesstext()));
        PdfPruefLese.gleich(ReferenzTicketPdf.erwartetZeilen(), fliess, "Fliesstext");
        List<String> tabelle = zeilen(PdfPruefLese.text(ReferenzTicketPdf.tabelle()));
        PdfPruefLese.gleich(ReferenzTicketPdf.erwartetZeilen(), tabelle,
                "Tabelle: Beschriftung und Wert mit genau einem Leerzeichen");
        List<String> umbruch = new ArrayList<>();
        for (String z : zeilen(PdfPruefLese.text(ReferenzTicketPdf.umbruch()))) {
            umbruch.add(z.strip());
        }
        PdfPruefLese.gleich(ReferenzTicketPdf.erwartetUmbruch(), umbruch, "Umbruch");
        assertEquals(6, ReferenzTicketPdf.tabellenzeilen());
        assertTrue(ReferenzTicketPdf.erwartetUmbruch().size() > fliess.size());
        BERICHT.zeile("AK-61 bis AK-63: Referenz-Ticket in drei Fassungen: Fliesstext " + fliess.size()
                + " Zeilen, Tabelle (" + ReferenzTicketPdf.tabellenzeilen() + " Zeilen in zwei Spalten) "
                + tabelle.size() + " Zeilen, Umbruch nach " + ReferenzTicketPdf.UMBRUCH + " Zeichen " + umbruch.size()
                + " Zeilen");
    }

    // ------------------------------------------------------------------------------------------ Berichtsdateien

    private static int zaehle(String roh, String muster) {
        int n = 0;
        for (int i = roh.indexOf(muster); i >= 0; i = roh.indexOf(muster, i + 1)) {
            n++;
        }
        return n;
    }

    @Test
    void berichtsDateien_silbentrennungUndZaehlung() throws IOException {
        List<String> zeilen = zeilen(PdfPruefLese.text(PdfBerichtDateien.silbentrennung()));
        PdfPruefLese.gleich(PdfBerichtDateien.SILBENTRENNUNG, zeilen, "Silbentrennung");
        assertEquals(PdfBerichtDateien.ZEILEN_MIT_TRENNSTRICH, zeilen.stream().filter(z -> z.endsWith("-")).count());
        byte[] z = PdfBerichtDateien.zaehlung();
        String roh = new String(z, StandardCharsets.ISO_8859_1);
        PdfBerichtDateien.Zaehlung e = PdfBerichtDateien.ERWARTET;
        assertEquals(e.links(), zaehle(roh, "/Subtype /Link"));
        assertEquals(e.kommentare(), zaehle(roh, "/Subtype /Text") + zaehle(roh, "/Subtype /FreeText")
                + zaehle(roh, "/Subtype /Stamp"));
        assertEquals(e.felder(), zaehle(roh, "/Subtype /Widget"));
        assertEquals(e.feldAusgefuellt(), zaehle(roh, " /V (Wert"));
        assertEquals(e.anhaenge(), zaehle(roh, "/Type /EmbeddedFile"));
        assertEquals(e.ebenen(), zaehle(roh, "/Type /OCG"));
        assertEquals(e.lesezeichen(), zaehle(roh, "/Title (Kapitel"));
        assertEquals(e.bilder(), zaehle(roh, "/Im1 Do"));
        assertEquals(e.javascript() ? 1 : 0, zaehle(roh, "/S /JavaScript"));
        assertEquals(List.of("Normaler Text auf Seite eins.", "Normaler Text auf Seite zwei."),
                PdfPruefLese.seitenTexte(z));
        BERICHT.zeile("AK-7/AK-15/AK-27: Berichtsdateien: Silbentrennung mit "
                + PdfBerichtDateien.ZEILEN_MIT_TRENNSTRICH + " Zeilen mit Trennstrich, Zaehl-Datei " + e);
    }

    // ------------------------------------------------------------------------------------------ Zufalls-PDFs

    @Test
    void zufallsPdfs_hundertDateienKommenZurueck() throws IOException {
        List<ZufallsPdf> alle = ZufallsPdfs.alle();
        assertEquals(ZufallsPdfs.ANZAHL, alle.size());
        int seiten = 0;
        int zeilen = 0;
        for (ZufallsPdf z : alle) {
            List<String> gelesen = PdfPruefLese.seitenTexte(z.bytes());
            assertEquals(z.seitenZeilen().size(), gelesen.size(), "Datei " + z.nr());
            for (int s = 0; s < gelesen.size(); s++) {
                PdfPruefLese.gleich(String.join("\n", z.seitenZeilen().get(s)), gelesen.get(s),
                        "Datei " + z.nr() + " Seite " + (s + 1));
                zeilen += z.seitenZeilen().get(s).size();
            }
            seiten += gelesen.size();
        }
        BERICHT.zeile("AK-42: Zufalls-PDFs=" + alle.size() + " (Startzahl " + ZufallsPdfs.STARTZAHL + "), Seiten="
                + seiten + ", Zeilen=" + zeilen + ", alle zeichengleich gelesen");
    }
}
