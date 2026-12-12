package de.skillshield.io.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Zufallsdateien;
import de.skillshield.io.export.Ersetzungsplan;
import de.skillshield.io.export.Restsuche;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Roundtrip der {@code .docx} (datei-import-stufe1 T-5; AK-62, AK-33, AK-61, G-5, G-7): laden, je Einheit scannen,
 * pseudonymisiert speichern, die gespeicherte Datei zurueckuebersetzen, speichern. Die Einheitentexte sind gleich dem
 * Original, die geprueften Teile XML-gleich, mit den benannten Ausnahmen: entfernte Eigenschaften (G-5) und das
 * hinzugefuegte Leerraum-Kennzeichen (G-7). Der Test laeuft fuer 100 Zufallsdateien (fester Seed) und eine
 * {@code .docx} aus dem Referenz-Ticket. Funde an nicht ersetzbarer Stelle (Trennstellen) waehlt der Test ab, wie es
 * der Anwender muss. Messwerte stehen in {@code target/datei-messung}. Alle Daten sind erfunden.
 */
class WordRoundtripTest {

    private static final String LEERRAUM = " http://www.w3.org/XML/1998/namespace|xml:space=preserve";

    /** Fundliste je Einheit wie der Umschlag der Sitzung, ohne die an nicht ersetzbarer Stelle. */
    private record Funde(List<Finding> ersetzbar, int nichtErsetzbar) {
    }

    private static Funde funde(Auszug a, Function<String, List<Finding>> scanner) {
        List<Finding> gut = new ArrayList<>();
        int nicht = 0;
        int pos = 0;
        for (Einheit e : a.einheiten()) {
            for (Finding f : scanner.apply(e.text())) {
                Finding g = new Finding(f.type(), f.originalValue(), f.start() + pos, f.end() + pos, f.confidence(),
                        f.source());
                if (a.ersetzbar(g.start(), g.end())) {
                    gut.add(g);
                } else {
                    nicht++;
                }
            }
            pos += e.text().length() + 1;
        }
        return new Funde(gut, nicht);
    }

    /** Das Ergebnis eines Durchlaufs. */
    private record Ergebnis(byte[] pseudo, byte[] zurueck, int funde, int nichtErsetzbar, String urtext,
            int spannende) {
    }

    /** Zahl der Funde, die ueber mindestens zwei Segmente (Textabschnitte) einer Einheit reichen (G-7). */
    private static int spannende(Auszug a, List<Finding> funde) {
        int zahl = 0;
        for (Finding f : funde) {
            int u = 0;
            while (u + 1 < a.einheiten().size() && a.einheitAnfang(u + 1) <= f.start()) {
                u++;
            }
            int pos = a.einheitAnfang(u);
            int beruehrt = 0;
            for (Einheit.Stueck s : a.einheiten().get(u).stuecke()) {
                int bis = pos + s.text().length();
                if (!s.trennstelle() && pos < f.end() && bis > f.start()) {
                    beruehrt++;
                }
                pos = bis;
            }
            if (beruehrt >= 2) {
                zahl++;
            }
        }
        return zahl;
    }

    private static Ergebnis durchlauf(byte[] docx, Function<String, List<Finding>> scanner) throws Exception {
        Auszug a = WordTestHilfe.auszug(docx);
        assertEquals(0, Restsuche.pruefen(a.resttexte(), scanner, Set.of()).sperrend());
        Funde f = funde(a, scanner);
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(a.text(), f.ersetzbar());
        byte[] pseudo = a.schreiben(Ersetzungsplan.ausAuswahl(a.text(), f.ersetzbar(), r.mapping(), r.text()),
                r.text());
        Auszug b = WordTestHilfe.auszug(pseudo);
        assertEquals(r.text(), b.text(), "AK-49: Einheitentexte der Ausgabe gleich Bereich 3");
        String erwartet = new Reidentifier().restore(b.text(), r.mapping()).text();
        byte[] zurueck = b.schreiben(Ersetzungsplan.ausPlatzhaltern(b.text(), r.mapping()), erwartet);
        return new Ergebnis(pseudo, zurueck, f.ersetzbar().size(), f.nichtErsetzbar(), a.text(),
                spannende(a, f.ersetzbar()));
    }

    private static void gleich(Object erwartet, Object tatsaechlich, String meldung) {
        assertTrue(erwartet.equals(tatsaechlich), meldung);
    }

    /**
     * Die geprueften Teile sind XML-gleich (AK-62): Der Haupttext hat denselben Aufbau, je Absatz denselben Text und
     * sich nur dort in der Verteilung des Textes auf die Laeufe unterscheidet, wo ein Fund ueber Laeufe reichte
     * (G-7: hoechstens so viele Absaetze wie spannende Funde); jeder andere Teil ist baumgleich, ausser den
     * Eigenschaften (G-5) und dem Leerraum-Kennzeichen (G-7).
     */
    private static void xmlGleich(byte[] original, byte[] zurueck, String id, int spannende) {
        Map<String, byte[]> vorher = WordTestHilfe.teileMitJdk(original);
        Map<String, byte[]> nachher = WordTestHilfe.teileMitJdk(zurueck);
        gleich(List.copyOf(vorher.keySet()), List.copyOf(nachher.keySet()), id + " Teile");
        for (String name : vorher.keySet()) {
            if (name.startsWith("docProps/")) {
                continue;
            }
            if (name.equals("word/document.xml")) {
                gleich(WordTestHilfe.aufbau(vorher.get(name)), WordTestHilfe.aufbau(nachher.get(name)),
                        id + " Aufbau " + name);
                List<List<String>> a = WordTestHilfe.laufTexte(vorher.get(name));
                List<List<String>> b = WordTestHilfe.laufTexte(nachher.get(name));
                gleich(a.size(), b.size(), id + " Absaetze");
                int abweichend = 0;
                for (int i = 0; i < a.size(); i++) {
                    gleich(String.join("", a.get(i)), String.join("", b.get(i)), id + " Absatztext " + i);
                    if (!a.get(i).equals(b.get(i))) {
                        abweichend++;
                    }
                }
                assertTrue(abweichend <= spannende, id + ": abweichende Absaetze " + abweichend + " > " + spannende);
            } else {
                gleich(OfficeTestHilfe.kanon(vorher.get(name)).replace(LEERRAUM, ""),
                        OfficeTestHilfe.kanon(nachher.get(name)).replace(LEERRAUM, ""), id + " " + name);
            }
        }
    }

    @Test
    void hundertZufallsdateienKommenGleichZurueck() throws Exception {
        int dateien = 0;
        int funde = 0;
        int nicht = 0;
        int spannend = 0;
        int einheiten = 0;
        for (int i = 0; i < Zufallsdateien.JE_FORMAT; i++) {
            Zufallsdateien.Datei d = Zufallsdateien.erzeuge(Zufallsdateien.PruefFormat.DOCX, i);
            Ergebnis e = durchlauf(d.bytes(), DateiTestHilfe.standard());
            assertEquals(e.urtext(), WordTestHilfe.text(e.zurueck()), d.toString());
            assertEquals(String.join("\n", d.einheiten().stream().filter(x -> !x.isEmpty()).toList()),
                    WordTestHilfe.text(e.zurueck()), d.toString());
            xmlGleich(d.bytes(), e.zurueck(), d.toString(), e.spannende());
            spannend += e.spannende();
            dateien++;
            funde += e.funde();
            nicht += e.nichtErsetzbar();
            einheiten += d.einheiten().size();
        }
        assertEquals(Zufallsdateien.JE_FORMAT, dateien);
        assertTrue(funde > 100, "die Zufallsdateien enthalten Funde: " + funde);
        DateiTestHilfe.schreibeMessung("t5-roundtrip-word.txt", List.of("zufalls-docx=" + dateien + " einheiten="
                + einheiten + " funde=" + funde + " nichtErsetzbar=" + nicht + " spannendeFunde=" + spannend));
    }

    @Test
    void jederPseudonymisierteTextHatKeinenFundMehr() throws Exception {
        for (int i = 0; i < 30; i++) {
            Zufallsdateien.Datei d = Zufallsdateien.erzeuge(Zufallsdateien.PruefFormat.DOCX, i);
            Ergebnis e = durchlauf(d.bytes(), DateiTestHilfe.standard());
            Auszug b = WordTestHilfe.auszug(e.pseudo());
            Funde rest = funde(b, DateiTestHilfe.standard());
            // was ersetzbar war, ist ersetzt: nur Funde an Trennstellen (nicht ersetzt) bleiben
            assertEquals(e.nichtErsetzbar(), rest.nichtErsetzbar() + rest.ersetzbar().size(), d.toString());
        }
    }

    @Test
    void dasReferenzTicketAlsDocxKommtGleichZurueck_einAbsatzJeZeile() throws Exception {
        String ticket = DateiTestHilfe.kernText("geheimnis/referenz-ticket.txt");
        OoxmlBaukasten.Docx docx = new OoxmlBaukasten.Docx();
        for (String zeile : ticket.split("\n", -1)) {
            docx.absatz(zeile);
        }
        byte[] bytes = docx.bytes();

        for (Function<String, List<Finding>> scanner : List.of(DateiTestHilfe.standard(),
                DateiTestHilfe.mitProfil("profil/profil-a.txt"))) {
            Ergebnis e = durchlauf(bytes, scanner);

            assertEquals(WordTestHilfe.text(bytes), WordTestHilfe.text(e.zurueck()));
            assertTrue(e.funde() > 5, "das Ticket enthaelt Funde");
            xmlGleich(bytes, e.zurueck(), "Referenz-Ticket", e.spannende());
            // nichts, was ersetzt wurde, steht noch in der pseudonymisierten Datei
            Auszug urspruenglich = WordTestHilfe.auszug(bytes);
            for (Finding f : funde(urspruenglich, scanner).ersetzbar()) {
                assertFalse(WordTestHilfe.text(e.pseudo()).contains(f.originalValue()), f.type().name());
            }
        }
    }

    @Test
    void mitMehrerenEinheitenGleichenWertenBekommenGleichePlatzhalter() throws Exception {
        byte[] docx = new OoxmlBaukasten.Docx().absatz("Mail a@example.org").kopfzeile("default", "a@example.org")
                .absatzLaeufe("und a@exam", "ple.org noch").bytes();

        Ergebnis e = durchlauf(docx, DateiTestHilfe.standard());

        assertEquals("Mail [[EMAIL_1]]\nund [[EMAIL_1]] noch\n[[EMAIL_1]]", WordTestHilfe.text(e.pseudo()));
        assertEquals(WordTestHilfe.text(docx), WordTestHilfe.text(e.zurueck()));
        assertTrue(new String(e.pseudo(), StandardCharsets.ISO_8859_1).length() > 0);
    }
}
