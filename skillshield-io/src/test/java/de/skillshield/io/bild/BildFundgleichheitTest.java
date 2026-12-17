package de.skillshield.io.bild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.DateiTestHilfe;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.bild.BildKorpusSaetze.Korpus;
import de.skillshield.io.bild.BildPositivKorpus.PositivBild;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Fundgleichheit mit eingefuegtem Text ueber die Fassade {@link Dateien} (datei-import-screenshots AK-29 [L], AK-20,
 * Leitlinie "Fehlalarme sind fast so schaedlich wie Luecken", Plan Kap. 10): Das Referenz-Ticket und alle Positiv- und
 * Negativkorpora des Kerns, als feste Ausgabe der Texterkennung (auch mit eingestreuten Ligaturen, geschuetzten
 * Leerzeichen und weichen Trennstrichen) und die Soll-Texte des Positivkorpus der gezeichneten Pruefbilder ergeben
 * ueber {@code Dateien.laden} einer echten Bilddatei denselben Text und im Scanner <b>dieselben Funde</b> (Typ,
 * Lage, Konfidenz, Quelle) wie derselbe Text, der eingefuegt wird, ohne und mit Profil und eigenen Begriffen. Der Weg
 * "Bild" aendert den Scanner nicht. Alle Texte sind erfundene Korpustexte des Kerns.
 */
class BildFundgleichheitTest {

    private static final String PROFIL = "profil/profil-a.txt";
    private static final int MINDEST_SAETZE = 1000;
    private static final int MINDEST_MARKEN = 150;

    @TempDir
    Path wurzel;

    private Dateiquelle quelle;

    @BeforeEach
    void legeBildAn() throws IOException, DateiAbgelehnt {
        Path bild = Files.write(wurzel.resolve("a.png"), BildFassadeHilfe.png());
        quelle = Dateiquelle.aus(bild.toString());
    }

    /** Laedt das Bild; die feste Ausgabe der Texterkennung ist {@code ausgabe}. */
    private GeladeneDatei laden(String ausgabe) throws DateiAbgelehnt {
        return Dateien.laden(quelle, FesteTexterkennung.fest(ausgabe));
    }

    private static List<String> funde(Function<String, List<Finding>> scanner, String text) {
        return DateiTestHilfe.beschreibe(scanner.apply(text));
    }

    /** Der geladene Text ist der eingefuegte Text, und der Scanner (mit Umschlag der Datei) findet dasselbe. */
    private static boolean gleich(Function<String, List<Finding>> scanner, String soll, GeladeneDatei d) {
        return soll.equals(d.text()) && funde(scanner, soll).equals(funde(d.einheitenweise(scanner), d.text()));
    }

    // ------------------------------------------------------------------------------------------------ Korpora

    @Test
    void jederKorpusUndDasReferenzTicket_ergibtUeberDieFassadeDenselbenTextUndDieselbenFunde() throws Exception {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        List<String> abweichend = new ArrayList<>();
        int saetze = 0;
        int funde = 0;
        for (Korpus k : BildKorpusSaetze.alle()) {
            String soll = String.join("\n", k.saetze());
            String stoer = String.join("\n", k.stoer());
            for (String ausgabe : List.of(soll, stoer)) {
                GeladeneDatei d = laden(ausgabe);
                if (!gleich(scanner, soll, d)) {
                    abweichend.add(k.quelle() + (ausgabe == soll ? " fest" : " mit Stoerzeichen"));
                }
            }
            saetze += k.saetze().size();
            funde += funde(scanner, soll).size();
        }
        assertEquals(List.of(), abweichend, "Text und Funde gleich dem eingefuegten Text");
        assertTrue(saetze > MINDEST_SAETZE, "die Korpora wurden gefunden: " + saetze);
        assertTrue(funde > 0, "der Vergleich ist nicht leer: " + funde);
    }

    @Test
    void dasReferenzTicket_ergibtAuchMitProfilUndEigenenBegriffenDieselbenFunde() throws Exception {
        String ticket = String.join("\n", BildKorpusSaetze.brauchbar("geheimnis/referenz-ticket.txt", new int[1]));
        GeladeneDatei d = laden(ticket);
        assertEquals(ticket, d.text());
        for (Function<String, List<Finding>> scanner : List.of(DateiTestHilfe.mitProfil(PROFIL),
                DateiTestHilfe.mitArvisPro())) {
            List<String> soll = funde(scanner, ticket);
            assertFalse(soll.isEmpty(), "das Referenz-Ticket hat Funde");
            assertEquals(soll, funde(d.einheitenweise(scanner), d.text()));
        }
    }

    @Test
    void jederSollTextDesPositivkorpus_ergibtUeberDieFassadeDieselbenFundeUndJedeMarkeWirdGefunden()
            throws Exception {
        Function<String, List<Finding>> scanner = DateiTestHilfe.standard();
        int marken = 0;
        List<String> abweichend = new ArrayList<>();
        for (PositivBild b : BildPositivKorpus.alle()) {
            String soll = String.join("\n", b.zeilen());
            GeladeneDatei d = laden(soll);
            if (!gleich(scanner, soll, d)) {
                abweichend.add(b.name());
            }
            for (BildPositivKorpus.Marke m : b.marken()) {
                marken++;
                boolean gefunden = d.einheitenweise(scanner).apply(d.text()).stream()
                        .anyMatch(f -> f.type().name().equals(m.typ()) && f.originalValue().equals(m.text()));
                if (!gefunden) {
                    abweichend.add(b.name() + " Marke " + m.typ());
                }
            }
        }
        assertEquals(List.of(), abweichend);
        assertTrue(marken >= MINDEST_MARKEN, "Marken: " + marken);
    }
}
