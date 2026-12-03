package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.ServerStand;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Belegt jeden Rat im Abschnitt 13 der Anleitung {@code docs/betrieb/profil-anleitung.md} (Feature
 * server-hosts-erkennung, T-7): Das dort gezeigte Beispielprofil {@code Beispiel-Hosts-Grenzen} wird aus der
 * Anleitung gelesen, geladen und gegen die Texte der bekannten Grenzen laufen gelassen; ausserdem wird geklaert, dass
 * keine Profil-Art einen Namen mit Punkt fassen kann. Alle Namen sind erfunden; Meldungen nennen keinen Text.
 */
class ServerAnleitungRatTest {

    private static final Path ANLEITUNG = Path.of("..", "docs", "betrieb", "profil-anleitung.md");
    private static final String PROFILNAME = "Beispiel-Hosts-Grenzen";
    private static final String AT = SynthetischeServer.AT;
    private static final String PRUEFSUMME = "ab".repeat(32);

    private static String beispielprofil() {
        try {
            String text = Files.readString(ANLEITUNG, StandardCharsets.UTF_8).replace("\r\n", "\n");
            int ende = 0;
            while (true) {
                int von = text.indexOf("```profil\n", ende);
                assertTrue(von >= 0, "Beispielprofil " + PROFILNAME + " in der Anleitung");
                int bis = text.indexOf("\n```", von + 10);
                String block = text.substring(von + 10, bis + 1);
                if (block.contains("profil-name = " + PROFILNAME)) {
                    return block;
                }
                ende = bis + 4;
            }
        } catch (IOException e) {
            throw new IllegalStateException("Anleitung nicht lesbar", e);
        }
    }

    private static ProfilScanner scannerMit(String profil) {
        return new ProfilScanner(TextScanner.standard(),
                ProfilLeser.lesen(profil.getBytes(StandardCharsets.UTF_8), PRUEFSUMME).erkenner());
    }

    private static String ersetzt(String text) {
        List<Finding> funde = scannerMit(beispielprofil()).scan(text);
        return new Pseudonymizer().pseudonymize(text, funde).text();
    }

    private static String ohneProfil(String text) {
        return new Pseudonymizer().pseudonymize(text, TextScanner.standard().scan(text)).text();
    }

    @Test
    void beispielprofil_ausDerAnleitung_laedtUndHatDieErwartetenArten() {
        ProfilZustand z = ProfilLeser.lesen(beispielprofil().getBytes(StandardCharsets.UTF_8), PRUEFSUMME);
        assertEquals(ProfilZustand.Art.GELADEN, z.art());
        assertEquals(PROFILNAME, z.name());
    }

    /** Ein Grenz-Text und der Name, der ohne Profil im Klartext stehen bleibt. */
    private record Fall(String grenze, String text, String name) {
    }

    private static final String ZWEITE_STELLE = " Danach wurde dbx02 neu gestartet und Abrx geprueft.";

    private static List<Fall> faelle() {
        return List.of(
                new Fall("G-2", "Der Rechner srv01.local ist aus.", "srv01"),
                new Fall("G-4", "Setzen Sie Server=db01 in der Verbindungszeichenfolge", "db01"),
                new Fall("G-6", "jdbc:oracle:thin:" + AT + "dbsrv-ora01", "dbsrv-ora01"),
                new Fall("G-16a", "cs: \"Database=Demo;Server=db01\"", "db01"),
                new Fall("G-16a", "Server=\"db01\";Database='Demo'", "db01"),
                new Fall("G-16a", "Server = tcp:db01 , 1433;Database=Demo", "db01"),
                new Fall("G-16b", "Data Source=db01/ABRPROD;User Id=u", "db01"),
                new Fall("G-16b", "Data Source=db01/ABRPROD;User Id=u", "ABRPROD"),
                new Fall("G-17", "jdbc:oracle:thin:" + AT + "(DESCRIPTION=(ADDRESS=(HOST=db01)(PORT=1521)))", "db01"),
                new Fall("G-18", "sqlplus scott/\"a" + AT + "b\"" + AT + "db01:1521/ABRPROD", "db01"),
                new Fall("G-18", "sqlplus scott/\"a" + AT + "b\"" + AT + "db01:1521/ABRPROD", "ABRPROD"),
                new Fall("G-13a", "der app01.kvbsp.local-Dienst laeuft", "app01"),
                new Fall("G-7", "Address=dbx02;Database=Abrx;User Id=u", "dbx02"),
                new Fall("G-7", "Network Address=dbx02;Database=Abrx;User Id=u", "dbx02"),
                new Fall("G-7", "SID=ABRX;Uid=u", "ABRX"),
                new Fall("G-7", "Service Name=ABRX;Uid=u", "ABRX"),
                new Fall("G-7", "Dbq=ABRX;Uid=u", "ABRX"),
                new Fall("G-7", "host=dbx02 port=5432 dbname=abrx", "dbx02"),
                new Fall("G-7", "host=dbx02 port=5432 dbname=abrx", "abrx"),
                new Fall("G-13", "Server=dbx02;Database=Abrx;" + ZWEITE_STELLE, "dbx02 neu"),
                new Fall("G-13", "Server=dbx02;Database=Abrx;" + ZWEITE_STELLE, "Abrx geprueft"),
                new Fall("G-13", "jdbc:oracle:thin:" + AT + "dbx02:1521/Abrx" + ZWEITE_STELLE, "dbx02 neu"),
                new Fall("G-13", "jdbc:oracle:thin:" + AT + "dbx02:1521/Abrx" + ZWEITE_STELLE, "Abrx geprueft"));
    }

    /** Ohne Profil bleibt in jedem Text genau der genannte Name im Klartext (Beleg, dass der Rat etwas aendert). */
    @Test
    void ohneProfil_bleibtJederNameDerGrenzenImKlartext() {
        for (Fall f : faelle()) {
            String ergebnis = ohneProfil(f.text());
            assertTrue(ergebnis.contains(f.name()), f.grenze() + ": Name steht ohne Profil im Klartext");
        }
    }

    /**
     * Der Rat "Name per Profil erfassen" gilt fuer Namen ohne Punkt: Mit dem Beispielprofil sind Host und Dienst in
     * allen Grenz-Texten (G-2, G-4, G-6, G-7, G-13, G-13a, G-16a, G-16b, G-17, G-18) nirgends mehr im Klartext.
     */
    @Test
    void beispielprofil_ersetztHostUndDienstInDenTextenDerGrenzen() {
        for (Fall f : faelle()) {
            String r = ersetzt(f.text());
            for (String name : List.of("db01", "srv01", "app01", "dbsrv-ora01", "ABRPROD", "Demo", "dbx02", "Abrx",
                    "abrx", "ABRX")) {
                assertFalse(r.contains(name), f.grenze() + ": Name im Ergebnis: " + name);
            }
        }
    }

    /** G-2 und G-13a: Es wird nur der Teil bis zum Punkt ersetzt, Punkt und Suffix bleiben stehen. */
    @Test
    void beispielprofil_ersetztNurDenTeilVorDemPunkt_suffixBleibtStehen() {
        assertEquals("Der Rechner [[HOST_1]].local ist aus.", ersetzt("Der Rechner srv01.local ist aus."));
        assertTrue(ersetzt("der app01.kvbsp.local-Dienst laeuft").contains(".kvbsp.local-Dienst"));
        assertTrue(ersetzt("cs: \"Database=Demo;Server=db01\"").contains("Server=[["));
    }

    /**
     * Klaerung: Keine Profil-Art kann einen Namen mit Punkt fassen. {@code wort}, {@code praefix} und {@code muster}
     * erlauben nur Wortzeichen (und im Muster {@code * ? #}); ein Punkt macht den Eintrag ungueltig, und ein
     * ungueltiger Eintrag lehnt das ganze Profil ab.
     */
    @Test
    void profil_wortPraefixMusterMitPunkt_sindUngueltig_dasGanzeProfilWirdAbgelehnt() {
        for (String eintrag : List.of("wort = srv01.local", "praefix = srv01.", "muster = srv##.local",
                "muster = *.kvbsp.local")) {
            String profil = "profil-version = 1\nprofil-name = Probe\n\n[HOST]\n" + eintrag + "\n";
            ProfilZustand z = ProfilLeser.lesen(profil.getBytes(StandardCharsets.UTF_8), PRUEFSUMME);
            assertEquals(ProfilZustand.Art.FEHLERHAFT, z.art(), "Eintrag mit Punkt wird abgelehnt");
            assertEquals(1, z.fehler().size());
        }
    }

    /** G-9: Nur die Adresse wird ersetzt; Klammer, Port, Praefixlaenge und Zone bleiben stehen. */
    @Test
    void g9_nurDieAdresseWirdErsetzt_klammerPortPraefixlaengeUndZoneBleiben() {
        assertTrue(ohneProfil("Dienst [2001:db8::1]:8443 offen").contains("]:8443"));
        assertFalse(ohneProfil("Dienst [2001:db8::1]:8443 offen").contains("2001:db8::1"));
        assertTrue(ohneProfil("Netz 2001:db8::/32 offen").contains("/32"));
        assertFalse(ohneProfil("Netz 2001:db8::/32 offen").contains("2001:db8"));
        assertTrue(ohneProfil("Adresse fe80::1%eth0 offen").contains("%eth0"));
        assertFalse(ohneProfil("Adresse fe80::1%eth0 offen").contains("fe80"));
    }

    /** Die Quellen-Pruefung des Differenztests kennt keine Profil-Quelle als Fund dieses Features. */
    @Test
    void profilFunde_sindKeineServerFunde() {
        List<Finding> funde = scannerMit(beispielprofil()).scan("Der Rechner srv01.local ist aus.");
        assertTrue(funde.stream().anyMatch(f -> f.source().startsWith("profil-")));
        assertTrue(funde.stream().noneMatch(ServerStand::istServerFund));
    }
}
