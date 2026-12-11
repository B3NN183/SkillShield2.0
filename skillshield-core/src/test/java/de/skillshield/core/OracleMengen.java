package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Die Textmengen des Vergleichs "alt gegen neu" im Feature oracle-passwortluecke (Plan T-1; Anforderung AK-16, AK-20)
 * und der Zaehlung der betroffenen Zeilen (OF-6): die 22 versiegelten Mengen von {@link ProfilStandSiegelTest}, die
 * Korpora und Generatoren der Features server-hosts-erkennung, telefonnummern-erkennung und personennamen-erkennung
 * (die Liste von {@code NameDifferenzTest}, hier kopiert, weil sie dort privat ist) samt dem Hold-out der Namen und die
 * Mengen dieses Features (Negativkorpus, Positivkorpus, Generator). Je Menge steht, ob sie ein Generator ist: Der
 * Vergleich nimmt von jedem Generator die ersten {@link #GENERATOR_TEXTE} Texte (Plan 7.2; ab T-3 vollstaendig), die
 * Zaehlung alle. Eingefroren ab Abnahme T-1; es sind nur Ergaenzungen erlaubt.
 */
final class OracleMengen {

    /**
     * Zahl der Texte je Generator im Vergleich (T-1 und T-2: die ersten 20 000; ab T-3 vollstaendig, bis zu 100 000;
     * kein Generator ist groesser). Die Zahl der ersten Texte, auf die sich die Zahlen von T-2 beziehen, steht in
     * {@link OracleDifferenzTest#ERSTE}.
     */
    static final int GENERATOR_TEXTE = 100_000;

    static final String NAME_HOLDOUT = "name-holdout";
    static final String ORACLE_NEGATIVKORPUS = "oracle-negativkorpus";
    static final String ORACLE_POSITIVKORPUS = "oracle-positivkorpus";
    static final String ORACLE_GENERATOR = "oracle-generator";

    /** Eine Menge: Name, ob Generator, und die Texte (je Aufruf neu erzeugt). */
    record Menge(String name, boolean generator, Supplier<List<String>> texte) {

        /** Die Texte fuer den Vergleich: seit T-3 alle, auch bei einem Generator (hoechstens GENERATOR_TEXTE). */
        List<String> vergleichsTexte() {
            List<String> alle = texte.get();
            assertTrue(alle.size() <= GENERATOR_TEXTE, name + ": mehr Texte als die Obergrenze");
            return alle;
        }
    }

    private OracleMengen() {
    }

    private static List<String> serverTextwerte(List<ServerPositivGenerator.Text> texte) {
        List<String> liste = new ArrayList<>(texte.size());
        for (ServerPositivGenerator.Text t : texte) {
            liste.add(t.text());
        }
        return liste;
    }

    private static List<String> telefonPositiv(TelefonPositivGenerator.Lauf lauf) {
        return lauf.texte().stream().map(TelefonPositivGenerator.Text::text).toList();
    }

    /** Die 22 versiegelten Mengen von {@link ProfilStandSiegelTest}. */
    static List<Menge> versiegelte() {
        List<Menge> liste = new ArrayList<>();
        for (String name : ProfilStandSiegelTest.NAMEN) {
            liste.add(new Menge(name, false, () -> ProfilStandSiegelTest.texte(name)));
        }
        return liste;
    }

    /** Die weiteren Mengen der Vorgaenger-Features (Server, Telefon, Name) samt Hold-out der Namen. */
    static List<Menge> vorgaenger() {
        List<Menge> m = new ArrayList<>();
        m.add(new Menge("server-negativkorpus", false, ServerPruefstand::negativSaetze));
        m.add(new Menge("server-positivkorpus", false,
                () -> ServerPositivKorpus.faelle().stream().map(ServerPositivKorpus.Fall::text).toList()));
        m.add(new Menge("server-grenzfaelle", false, ServerPruefstand::grenzfaelle));
        m.add(new Menge("server-gen-negativ", true, () -> ServerNegativGenerator.lauf().texte()));
        m.add(new Menge("server-gen-fqdn", true, () -> serverTextwerte(ServerPositivGenerator.fqdn().texte())));
        m.add(new Menge("server-gen-verbindung", true,
                () -> serverTextwerte(ServerPositivGenerator.oracleOdbc().texte())));
        m.add(new Menge("server-gen-ipv6", true, () -> serverTextwerte(ServerPositivGenerator.ipv6().texte())));
        m.add(new Menge("server-gen-verletzend", true,
                () -> serverTextwerte(ServerPositivGenerator.verletzend().texte())));
        m.add(new Menge("telefon-negativkorpus", false, TelefonPruefstand::negativSaetze));
        m.add(new Menge("telefon-positivkorpus", false,
                () -> TelefonPositivKorpus.faelle().stream().map(TelefonPositivKorpus.Fall::text).toList()));
        m.add(new Menge("telefon-grenzfaelle", false, TelefonPruefstand::grenzfaelle));
        m.add(new Menge("telefon-gen-negativ-wort", true, () -> TelefonNegativGenerator.wortlauf(
                TelefonNegativGenerator.SEED_WORT, 100_000).texte()));
        m.add(new Menge("telefon-gen-negativ-kontext", true, () -> TelefonNegativGenerator.kontextlauf(
                TelefonNegativGenerator.SEED_KONTEXT, 100_000).texte()));
        m.add(new Menge("telefon-gen-positiv-kontext", true, () -> telefonPositiv(TelefonPositivGenerator.kontext(
                TelefonPositivGenerator.SEED_KONTEXT, 100_000))));
        m.add(new Menge("telefon-gen-positiv-landesvorwahl", true, () -> telefonPositiv(
                TelefonPositivGenerator.landesvorwahl(TelefonPositivGenerator.SEED_LANDESVORWAHL, 100_000))));
        m.add(new Menge("telefon-gen-positiv-durchwahl", true, () -> telefonPositiv(TelefonPositivGenerator.durchwahl(
                TelefonPositivGenerator.SEED_DURCHWAHL, 100_000))));
        m.add(new Menge("name-negativkorpus", false, NamePruefstand::negativSaetze));
        m.add(new Menge("name-grenzfaelle", false, NamePruefstand::grenzfaelle));
        m.add(new Menge("name-positivkorpus", false,
                () -> NamePositivKorpus.faelle().stream().map(NamePositivKorpus.Fall::text).toList()));
        m.add(new Menge("name-ticketkorpus", false,
                () -> NamePruefstand.tickets().stream().map(NamePruefstand.Ticket::text).toList()));
        m.add(new Menge("name-gen-negativ-wort", true, () -> NameNegativGenerator.wortlauf().texte()));
        m.add(new Menge("name-gen-negativ-verletzt", true, () -> NameNegativGenerator.verletztlauf().texte()));
        m.add(new Menge("name-gen-positiv", true, () -> NamePositivGenerator.lauf().texte().stream()
                .map(NamePositivGenerator.Text::text).toList()));
        m.add(new Menge(NAME_HOLDOUT, false, NamePruefstand::holdoutSaetze));
        return m;
    }

    /** Die Mengen dieses Features. */
    static List<Menge> oracle() {
        List<Menge> m = new ArrayList<>();
        m.add(new Menge(ORACLE_NEGATIVKORPUS, false, OraclePruefstand::negativSaetze));
        m.add(new Menge(ORACLE_POSITIVKORPUS, false,
                () -> OraclePositivKorpus.faelle().stream().map(OraclePositivKorpus.Fall::text).toList()));
        m.add(new Menge(ORACLE_GENERATOR, true, () -> OraclePruefstand.texte(OracleGenerator.lauf())));
        return m;
    }

    /** Alle Mengen: versiegelte, Vorgaenger, dieses Feature. */
    static List<Menge> alle() {
        List<Menge> alle = new ArrayList<>(versiegelte());
        alle.addAll(vorgaenger());
        alle.addAll(oracle());
        assertTrue(alle.size() == 22 + 24 + 3, "Zahl der Mengen: " + alle.size());
        return alle;
    }
}
