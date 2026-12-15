package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeseHilfe.geladen;
import static de.skillshield.io.pdf.PdfLeseHilfe.lauf;
import static de.skillshield.io.pdf.PdfLeseHilfe.ohneEntpacken;
import static de.skillshield.io.pdf.PdfLeseHilfe.sollwert;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.skillshield.io.DateiAbgelehnt;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Zuordnung der Objektstroeme (datei-import-pdf T-4 Teil a, Durchlauf 2, security S-1): Die Bibliothek entpackt einen
 * Objektstrom schon beim Laden, ohne Grenze. Ein Typ-2-Eintrag eines Querverweisstroms gilt darum nur, wenn der
 * wirksame Eintrag des Stroms ein Typ-1-Versatz mit Generation 0 ist, der genau auf den gezaehlten Objektstrom zeigt;
 * und eine Objektnummer, die mit einer ungezaehlten Fassung (Bild, Anhang) vorkommt, darf nur einmal vorkommen. Die
 * Dateien baut dieser Test von Hand (zwei Objekte mit derselben Nummer gibt der Baukasten nicht her). Die Ablehnung
 * kommt vor jedem Entpacken: gemessen an den zugeteilten Bytes.
 */
class PdfObjektstromTest {

    private static final String KATALOG = "<< /Type /Catalog /Pages 2 0 R >>";
    private static final String SEITEN = "<< /Type /Pages /Kids [3 0 R] /Count 1 >>";
    private static final String SEITE = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 100 100] >>";

    /** Ein von Hand gebautes PDF mit Querverweisstrom; die Versaetze der Objekte merkt es sich nach Name. */
    private static final class Bau {
        final ByteArrayOutputStream aus = new ByteArrayOutputStream();
        final List<String> namen = new ArrayList<>();
        final List<Integer> versaetze = new ArrayList<>();
        int gen;

        Bau() {
            roh("%PDF-1.7\n%âãÏÓ\n".getBytes(StandardCharsets.ISO_8859_1));
        }

        void roh(byte[] b) {
            aus.writeBytes(b);
        }

        int versatz(String name) {
            return versaetze.get(namen.indexOf(name));
        }

        /** Ein Strom-Objekt {@code nr 0 obj << woerterbuch /Length n >> stream}. */
        void strom(String name, int nr, String woerterbuch, byte[] daten) {
            namen.add(name);
            versaetze.add(aus.size());
            roh((nr + " " + gen + " obj\n<< " + woerterbuch + " /Length " + daten.length + " >>\nstream\n")
                    .getBytes(StandardCharsets.ISO_8859_1));
            roh(daten);
            roh("\nendstream\nendobj\n".getBytes(StandardCharsets.ISO_8859_1));
        }

        /** Der kleine, gueltige Objektstrom mit den Objekten 1 bis 3 (Katalog, Seitenbaum, Seite). */
        byte[] kleinerObjektstrom() {
            String b1 = KATALOG + "\n";
            String b2 = SEITEN + "\n";
            String b3 = SEITE + "\n";
            String kopf = "1 0 2 " + b1.length() + " 3 " + (b1.length() + b2.length()) + " ";
            return (kopf + b1 + b2 + b3).getBytes(StandardCharsets.ISO_8859_1);
        }

        int kopfLaenge() {
            String b1 = KATALOG + "\n";
            String b2 = SEITEN + "\n";
            return ("1 0 2 " + b1.length() + " 3 " + (b1.length() + b2.length()) + " ").length();
        }

        String objstmWoerterbuch() {
            return "/Type /ObjStm /N 3 /First " + kopfLaenge();
        }

        /** Schliesst mit einem Querverweisstrom (Objekt 11, Groesse 12), {@code eintraege} je Objekt 0 bis 11. */
        byte[] fertig(long[][] eintraege) {
            ByteArrayOutputStream e = new ByteArrayOutputStream();
            for (long[] x : eintraege) {
                e.write((int) x[0]);
                for (int s = 24; s >= 0; s -= 8) {
                    e.write((int) (x[1] >> s) & 0xFF);
                }
                e.write((int) (x[2] >> 8) & 0xFF);
                e.write((int) x[2] & 0xFF);
            }
            int xref = aus.size();
            byte[] daten = e.toByteArray();
            roh(("11 0 obj\n<< /Type /XRef /Size 12 /W [1 4 2] /Root 1 0 R /Length " + daten.length
                    + " >>\nstream\n").getBytes(StandardCharsets.ISO_8859_1));
            roh(daten);
            roh(("\nendstream\nendobj\nstartxref\n" + xref + "\n%%EOF\n").getBytes(StandardCharsets.ISO_8859_1));
            return aus.toByteArray();
        }
    }

    /** Eintraege 0 bis 11: frei, 1 bis 3 im Objektstrom 10, 4 bis 9 frei, 10 und 11 als Typ 1 an den Versaetzen. */
    private static long[][] eintraege(long versatz10, long versatz11, long typ10) {
        long[][] e = new long[12][];
        e[0] = new long[] {0, 0, 0xFFFF};
        for (int i = 1; i <= 3; i++) {
            e[i] = new long[] {2, 10, i - 1};
        }
        for (int i = 4; i <= 9; i++) {
            e[i] = new long[] {0, 0, 0};
        }
        e[10] = new long[] {typ10, versatz10, 0};
        e[11] = new long[] {1, versatz11, 0};
        return e;
    }

    /** Gueltig: ein kleiner Objektstrom 10, Katalog, Seitenbaum und Seite liegen darin. */
    private static byte[] gueltig() {
        Bau b = new Bau();
        b.strom("klein", 10, b.objstmWoerterbuch(), b.kleinerObjektstrom());
        int off11 = b.aus.size();
        return b.fertig(eintraege(b.versatz("klein"), off11, 1));
    }

    /** Zwei Objekte 10: erst der kleine Objektstrom, dann eine Bombe als Bild; der Eintrag 10 zeigt auf die Bombe. */
    private static byte[] bombeUnterGleicherNummer() {
        Bau b = new Bau();
        b.strom("klein", 10, b.objstmWoerterbuch(), b.kleinerObjektstrom());
        b.strom("bombe", 10, "/Subtype /Image /Filter /FlateDecode", PdfLeseHilfe.gross());
        int off11 = b.aus.size();
        return b.fertig(eintraege(b.versatz("bombe"), off11, 1));
    }

    /** Wie {@link #gueltig()}, dahinter aber eine unbenutzte Bombe unter derselben Nummer 10. */
    private static byte[] verwaisteBombe() {
        Bau b = new Bau();
        b.strom("klein", 10, b.objstmWoerterbuch(), b.kleinerObjektstrom());
        b.strom("bombe", 10, "/Subtype /Image /Filter /FlateDecode", PdfLeseHilfe.gross());
        int off11 = b.aus.size();
        return b.fertig(eintraege(b.versatz("klein"), off11, 1));
    }

    /** Schon die Vorpruefung (ohne Bibliothek) lehnt mit M-7 ab: die Regel bleibt von anderen Ablehnungen getrennt. */
    private static void vorpruefungLehntAb(byte[] datei, String name) {
        DateiAbgelehnt e = assertThrows(DateiAbgelehnt.class,
                () -> PdfVorpruefung.pruefen(datei, Frist.ab(30_000_000_000L)), name);
        sollwert("M-7", e, name + " (Vorpruefung)");
    }

    @Test
    void dieHandgebauteDateiIstGueltig_derObjektstromTraegtKatalogSeitenbaumUndSeite() throws Exception {
        assertDoesNotThrow(() -> PdfVorpruefung.pruefen(gueltig(), Frist.ab(30_000_000_000L))
                .ungezaehlteStroeme());
        // Erweitert durch datei-import-pdf T-5: Vorpruefung und Leser lesen die Datei (eine Seite); ihre einzige Seite
        // ist leer, darum lehnt die Einordnung sie mit M-3 ab (AK-22)
        PdfVorpruefung.Befund v = PdfVorpruefung.pruefen(gueltig(), Frist.ab(30_000_000_000L));
        assertEquals(1, PdfLeser.lesen(gueltig(), v, Frist.ab(30_000_000_000L)).seiten().size());
        sollwert("M-3", lauf(gueltig(), 10, "gueltig"), "nur leere Seiten");
    }

    @Test
    void zweiObjekteMitNummer10_derEintragZeigtAufDieBombe_istM7_ohneEntpacken() {
        byte[] datei = bombeUnterGleicherNummer();
        vorpruefungLehntAb(datei, "Bombe unter Nummer 10");
        ohneEntpacken("M-7", datei, "Bombe unter Nummer 10");
        sollwert("M-7", lauf(datei, 10, "Bombe unter Nummer 10"), "ueber PdfDatei");
    }

    @Test
    void eineUngezaehlteFassungUnterGleicherNummer_istM7_auchWennDerEintragAufDenKleinenZeigt() {
        byte[] datei = verwaisteBombe();
        vorpruefungLehntAb(datei, "verwaiste Bombe");
        ohneEntpacken("M-7", datei, "verwaiste Bombe");
        sollwert("M-7", lauf(datei, 10, "verwaiste Bombe"), "ueber PdfDatei");
    }

    @Test
    void derWirksameEintragDesStromsIstFrei_dieObjekteImStromSindM7() {
        Bau b = new Bau();
        b.strom("klein", 10, b.objstmWoerterbuch(), b.kleinerObjektstrom());
        int off11 = b.aus.size();
        byte[] datei = b.fertig(eintraege(0, off11, 0));
        vorpruefungLehntAb(datei, "Objektstrom ist frei");
        ohneEntpacken("M-7", datei, "Objektstrom ist frei");
    }

    @Test
    void derWirksameEintragDesStromsHatGeneration1_istM7() {
        // Objekt 10 mit Generation 1: der Querverweis nennt Generation 1, aber ein Objektstrom hat Generation 0
        Bau b = new Bau();
        b.gen = 1;
        b.strom("klein", 10, b.objstmWoerterbuch(), b.kleinerObjektstrom());
        int off11 = b.aus.size();
        long[][] e = eintraege(b.versatz("klein"), off11, 1);
        e[10][2] = 1;
        byte[] datei = b.fertig(e);
        vorpruefungLehntAb(datei, "Generation 1");
        ohneEntpacken("M-7", datei, "Generation 1");
    }

    @Test
    void einBildMitEigenerNummer_bleibtGueltig() {
        // Der Pruefstand mit zwei und drei Fassungen laedt weiter (PdfLeserBoeseTest, alle gueltigen Dateien)
        PdfBaukasten k = BoesePdfs.einSeite("lecktest-98@example.org");
        int bild = k.bild(10, 10, new byte[100], false, "");
        k.seite(1).xobjekt("Im1", bild).zeichne("Im1", 10, 10, 10, 10);
        assertEquals(1, geladen(k.bytes(), 10, "Bild mit eigener Nummer").seiten());
    }
}
