package de.skillshield.io.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.pdf.BoesePdfs.Boese;
import de.skillshield.io.pdf.PdfFehlalarmKorpus.Pdf;
import de.skillshield.io.pdf.PdfKorpusSaetze.KorpusPdf;
import de.skillshield.io.pdf.PdfLeckStellen.Stelle;
import de.skillshield.io.pdf.ZufallsPdfs.ZufallsPdf;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Testdaten der Pruefdateien (datei-import-pdf T-2, AK-65 [L]): Es gibt keine Binaerressource (keine {@code .pdf} und
 * kein anderes Binaerformat in den Quellbaeumen), jede Pruefdatei entsteht zur Laufzeit aus Bytes, ihre
 * Erzeugerangaben sind fest ({@code /Producer (Pruefstand)}, festes Datum, keine weiteren Datums- oder
 * Programmangaben),
 * keine Datei enthaelt Angaben des Rechners (Benutzername, Benutzerordner, Arbeitsordner), und jede Marke und jede
 * Adresse der Dateien liegt in einer reservierten Domain ({@code example.org}, {@code example.com},
 * {@code example.net}, {@code example.invalid}). Geprueft werden die Bytes und die in ihnen entpackten Stroeme.
 */
class PdfTestdatenTest {

    private static final List<String> ERLAUBTE_DOMAINS = List.of("example.org", "example.com", "example.net",
            "example.invalid");
    /** Reservierte letzte Namensteile (RFC 2606), wie im Waechter des Kerns zugelassen. */
    private static final List<String> RESERVIERTE_ENDUNGEN = List.of("example", "invalid", "test", "localhost");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@([A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+)");
    private static final Pattern PRODUCER = Pattern.compile("/Producer \\(([^)]*)\\)");
    private static final Pattern DATUM = Pattern.compile("/(CreationDate|ModDate) \\(([^)]*)\\)");

    private static List<byte[]> alleDateien() {
        List<byte[]> l = new ArrayList<>();
        for (Boese b : BoesePdfs.alle()) {
            byte[] d = b.datei().get();
            if (d.length <= 2 << 20) {
                l.add(d);
            }
        }
        for (Stelle s : PdfLeckStellen.alle()) {
            l.add(s.datei().get());
        }
        for (Pdf p : PdfFehlalarmKorpus.alle()) {
            l.add(p.bytes());
        }
        for (KorpusPdf k : PdfKorpusSaetze.standard()) {
            l.add(k.bytes());
        }
        l.add(ReferenzTicketPdf.fliesstext());
        l.add(ReferenzTicketPdf.tabelle());
        l.add(ReferenzTicketPdf.umbruch());
        l.add(PdfBerichtDateien.silbentrennung());
        l.add(PdfBerichtDateien.zaehlung());
        for (ZufallsPdf z : ZufallsPdfs.alle()) {
            l.add(z.bytes());
        }
        return l;
    }

    /** Bytes als Text samt aller entpackten Stroeme (bis 2 MiB je Strom). */
    private static String volltext(byte[] d) {
        StringBuilder s = new StringBuilder(new String(d, StandardCharsets.ISO_8859_1));
        for (PdfPruefLese.Strom st : PdfPruefLese.stroeme(d)) {
            if (st.flate() && !st.bild()) {
                s.append('\n').append(new String(PdfPruefLese.entpackt(st.daten(), 2 << 20),
                        StandardCharsets.ISO_8859_1));
            }
        }
        return s.toString();
    }

    @Test
    void keineBinaerressourcenImQuellbaum() throws IOException {
        List<String> gefunden = new ArrayList<>();
        for (String modul : List.of("skillshield-core", "skillshield-io", "skillshield-vault", "skillshield-ui",
                "skillshield-app")) {
            Path wurzel = Path.of("..", modul, "src");
            if (!Files.isDirectory(wurzel)) {
                continue;
            }
            try (Stream<Path> s = Files.walk(wurzel)) {
                for (Path p : s.filter(Files::isRegularFile).toList()) {
                    String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (name.endsWith(".pdf") || name.endsWith(".fdf") || name.endsWith(".xfdf")
                            || name.endsWith(".ps") || name.endsWith(".eps") || name.endsWith(".ai")) {
                        gefunden.add(modul + "/" + name);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        assertEquals(List.of(), gefunden, "Pruefdateien entstehen zur Laufzeit aus Bytes, nie als Ressource");
    }

    @Test
    void erzeugerangabenSindFest_keineRechnerdaten() {
        String benutzer = System.getProperty("user.name", "");
        String heim = System.getProperty("user.home", "");
        String arbeit = Path.of("").toAbsolutePath().toString();
        int dateien = 0;
        int mitProducer = 0;
        for (byte[] d : alleDateien()) {
            dateien++;
            String text = volltext(d);
            Matcher p = PRODUCER.matcher(text);
            while (p.find()) {
                String wert = p.group(1);
                assertTrue(wert.equals("Pruefstand") || wert.matches("lecktest-\\d\\d@example\\.org"),
                        "Erzeuger fest: " + (wert.length() > 40 ? "(lang)" : wert));
                mitProducer++;
            }
            Matcher dm = DATUM.matcher(text);
            while (dm.find()) {
                assertEquals("D:20261213000000Z", dm.group(2), "festes Datum");
                assertEquals("CreationDate", dm.group(1), "kein Aenderungsdatum");
            }
            assertFalse(text.contains("/ModDate"), "kein Aenderungsdatum");
            assertFalse(text.contains("/Creator (") && !text.contains("/Creator (lecktest-"), "kein Erstellerprogramm");
            if (benutzer.length() >= 6) {
                assertFalse(text.contains(benutzer), "kein Benutzername in einer Pruefdatei");
            }
            if (heim.length() >= 6) {
                assertFalse(text.contains(heim), "kein Benutzerordner in einer Pruefdatei");
            }
            if (arbeit.length() >= 6) {
                assertFalse(text.contains(arbeit), "kein Arbeitsordner in einer Pruefdatei");
            }
        }
        assertTrue(dateien > 200, "Dateien geprueft: " + dateien);
        assertTrue(mitProducer > 100, "Erzeugerangaben gesehen: " + mitProducer);
    }

    @Test
    void jedeAdresseLiegtInEinerReserviertenDomain() {
        int adressen = 0;
        List<byte[]> dateien = alleDateien();
        for (KorpusPdf k : PdfKorpusSaetze.mitStoerzeichen()) {
            dateien.add(k.bytes());
        }
        for (byte[] d : dateien) {
            Matcher m = EMAIL.matcher(volltext(d));
            while (m.find()) {
                String domain = m.group(1).toLowerCase(Locale.ROOT);
                String letztes = domain.substring(domain.lastIndexOf('.') + 1);
                boolean erlaubt = ERLAUBTE_DOMAINS.stream().anyMatch(e -> domain.equals(e) || domain.endsWith("." + e))
                        || RESERVIERTE_ENDUNGEN.contains(letztes);
                assertTrue(erlaubt, "Domain ausserhalb der reservierten: " + domain);
                adressen++;
            }
        }
        assertTrue(adressen > 100, "Adressen gesehen: " + adressen);
    }
}
