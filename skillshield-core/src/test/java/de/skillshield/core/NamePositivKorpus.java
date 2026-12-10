package de.skillshield.core;

import static de.skillshield.core.SynthetischeNamen.ANNA;
import static de.skillshield.core.SynthetischeNamen.ANNA_BEISPIELFRAU;
import static de.skillshield.core.SynthetischeNamen.BEISPIELFRAU;
import static de.skillshield.core.SynthetischeNamen.BEISPIELMANN;
import static de.skillshield.core.SynthetischeNamen.BEISPIEL_MUSTERFRAU;
import static de.skillshield.core.SynthetischeNamen.CARL;
import static de.skillshield.core.SynthetischeNamen.CARL_TESTMANN;
import static de.skillshield.core.SynthetischeNamen.DEMOBERG;
import static de.skillshield.core.SynthetischeNamen.JUERGEN;
import static de.skillshield.core.SynthetischeNamen.MUSTERFRAU;
import static de.skillshield.core.SynthetischeNamen.O_BEISPIEL;
import static de.skillshield.core.SynthetischeNamen.PROBESTEIN;
import static de.skillshield.core.SynthetischeNamen.PRUEFSTEIN;
import static de.skillshield.core.SynthetischeNamen.TESTMANN;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Positivkorpus (Plan personennamen-erkennung, Kapitel 7.3, T-2; Anforderung AK-22): synthetische Faelle mit den
 * erwarteten Funden dieses Features (Typ {@code NAME}, Bereich, Konfidenz, Stufe, Quelle). Jeder Fall nennt Fall-ID,
 * Kategorie (die Quelle des ersten erwarteten Fundes), den Text und die erwarteten Bereiche. Die Bereiche entstehen
 * beim Zusammensetzen aus {@link Bau}: Text und markierter Name werden nacheinander angehaengt, die Positionen sind
 * damit nie von Hand gezaehlt.
 *
 * <p>Abgedeckt sind alle Ausloeser aus D-4 bis D-7 (Anrede mit Titeln, Kollege, die 20 Rollenwoerter, die elf
 * "von"-Formen, die 17 Verabschiedungen, die neun Begruessungen), alle Formen der Namensfolge aus D-8 (ein und zwei
 * Woerter, Initiale, Partikel, Doppelname, Apostroph gerade und typografisch, Genitiv, Umlaut, mehr als zwei
 * Woerter), die Komma-Form hinter einem Rollenwort (D-10), Gross- und Kleinschreibung der Ausloeser, alle
 * Satzzeichen-Grenzen, geschuetztes Leerzeichen, Tabulator, mehrere Funde in einer Zeile, mehrzeilige Briefe mit
 * Begruessung und Verabschiedung sowie Zeilenumbrueche LF und CRLF. Namen stammen ausschliesslich aus
 * {@link SynthetischeNamen}; der Name des Referenz-Tickets steht in keiner Datei (Plan P-9).
 *
 * <p><b>Erwartung je Fall.</b> Der Scanner liefert dieselben Funde wie {@code ALT} und dazu genau die hier genannten
 * Funde dieses Features. Kein Fall liegt auf einer Position, die {@code ALT} schon abdeckt; das haelt
 * {@code NamePositivKorpusTest} fest (sonst gaelte die Lueckenregel und die Erwartung waere eine andere).
 *
 * <p>Eingefroren ab Abnahme T-2 (Plan Kapitel 6.3).
 */
final class NamePositivKorpus {

    private static final String UE = String.valueOf((char) 0xFC);
    private static final String SS = String.valueOf((char) 0xDF);
    private static final String NBSP = String.valueOf((char) 0xA0);
    private static final String APOSTROPH_TYPO = String.valueOf((char) 0x2019);
    private static final String EMAIL = "anna.beispielfrau@kv-beispiel.example";

    /** Ein erwarteter Fund dieses Features. */
    record Erwartung(int start, int end, double konfidenz, String quelle) {

        Finding finding(String text) {
            return new Finding(NamePruefstand.NAME, text.substring(start, end), start, end, konfidenz, quelle);
        }

        ConfidenceLevel stufe() {
            return ConfidenceLevel.of(konfidenz);
        }
    }

    /**
     * Ein Fall des Positivkorpus.
     *
     * @param id        Fall-ID (Quelle und laufende Nummer), die einzige Angabe in Testmeldungen
     * @param kategorie die Quelle des ersten erwarteten Fundes
     * @param text      der Text (steht nie in einer Meldung)
     * @param funde     die erwarteten Funde, aufsteigend, ueberlappungsfrei
     */
    record Fall(String id, String kategorie, String text, List<Erwartung> funde) {

        /** Nur die ID, nie Text oder Werte. */
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }

        /** Die Erwartung als {@link Finding}-Liste. */
        List<Finding> erwarteteFunde() {
            List<Finding> liste = new ArrayList<>();
            for (Erwartung e : funde) {
                liste.add(e.finding(text));
            }
            return liste;
        }
    }

    /** Ein markierter Name mit Konfidenz und Quelle. */
    record Treffer(String wert, double konfidenz, String quelle) {

        /** Nur Quelle und Laenge, nie der Wert. */
        @Override
        public String toString() {
            return "Treffer[" + quelle + ", laenge=" + wert.length() + "]";
        }
    }

    /** Baut Text und erwartete Funde nacheinander auf. */
    static final class Bau {
        private final StringBuilder text = new StringBuilder();
        private final List<Erwartung> funde = new ArrayList<>();

        /** Haengt Text an; {ue}, {ae}, {oe}, {ss} werden vorher ersetzt, damit die Bereiche stimmen. */
        Bau text(String s) {
            text.append(NamePruefstand.u(s));
            return this;
        }

        Bau fund(Treffer t) {
            int start = text.length();
            text.append(t.wert());
            funde.add(new Erwartung(start, text.length(), t.konfidenz(), t.quelle()));
            return this;
        }

        /** Haengt Strings und {@link Treffer} in der gegebenen Reihenfolge an. */
        Bau teile(Object... teile) {
            for (Object t : teile) {
                if (t instanceof Treffer treffer) {
                    fund(treffer);
                } else {
                    text((String) t);
                }
            }
            return this;
        }

        String text() {
            return text.toString();
        }

        List<Erwartung> funde() {
            return List.copyOf(funde);
        }
    }

    // ------------------------------------------------------------------ markierte Namen (D-3)

    static Treffer anrede(String name) {
        return new Treffer(name, NamePruefstand.K_ANREDE, NamePruefstand.Q_ANREDE);
    }

    static Treffer kollege(String name) {
        return new Treffer(name, NamePruefstand.K_KOLLEGE, NamePruefstand.Q_ANREDE);
    }

    static Treffer rolle(String name) {
        return new Treffer(name, NamePruefstand.K_ROLLE, NamePruefstand.Q_ROLLE);
    }

    static Treffer von(String name) {
        return new Treffer(name, NamePruefstand.K_VON, NamePruefstand.Q_VON);
    }

    static Treffer signatur(String name) {
        return new Treffer(name, NamePruefstand.K_SIGNATUR, NamePruefstand.Q_SIGNATUR);
    }

    static Treffer gruss(String name) {
        return new Treffer(name, NamePruefstand.K_GRUSS, NamePruefstand.Q_GRUSS);
    }

    // ------------------------------------------------------------------ Ausloeser in Schreibweise der Faelle

    /** Die 20 Rollenwoerter aus D-5 in der Schreibweise der Anforderung. */
    static final List<String> ROLLENWOERTER = List.of("Melder", "Melderin", "Ansprechpartner", "Ansprechpartnerin",
            "Bearbeiter", "Bearbeiterin", "Anrufer", "Anruferin", "Ersteller", "Erstellerin", "Antragsteller",
            "Antragstellerin", "Auftraggeber", "Auftraggeberin", "Kontaktperson", "Reporter", "Requester", "Caller",
            "Assignee", "Assigned to");

    /** Die elf "von"-Formen aus D-6 in der Schreibweise der Anforderung. */
    static final List<String> VON_FORMEN = List.of("gemeldet von", "gemeldet durch", "erstellt von", "angelegt von",
            "bearbeitet von", "i. A.", "i.A.", "i. V.", "i.V.", "im Auftrag", "im Auftrag von");

    /** Die 17 Verabschiedungen aus D-7.1 in der Schreibweise der Anforderung. */
    static final List<String> VERABSCHIEDUNGEN = List.of("Viele Gr{ue}{ss}e", "Beste Gr{ue}{ss}e",
            "Liebe" + " Gr{ue}{ss}e", "Sch{oe}ne Gr{ue}{ss}e", "Herzliche Gr{ue}{ss}e", "Freundliche Gr{ue}{ss}e",
            "Mit freundlichen Gr{ue}{ss}en", "Mit besten Gr{ue}{ss}en", "Gru{ss}", "Gr{ue}{ss}e", "Gruss", "LG", "VG",
            "MfG", "Best regards", "Kind regards", "Regards");

    /** Die neun Begruessungen aus D-7.2 in der Schreibweise der Anforderung. */
    static final List<String> BEGRUESSUNGEN = List.of("Hallo", "Hi", "Hey", "Moin", "Liebe", "Lieber", "Guten Morgen",
            "Guten Tag", "Guten Abend");

    private NamePositivKorpus() {
    }

    // ------------------------------------------------------------------ Aufbau der Liste

    private static final class Sammler {
        final List<Fall> faelle = new ArrayList<>();
        final Map<String, Integer> zaehler = new LinkedHashMap<>();

        /** Ein Fall; die Kategorie ist die Quelle des ersten erwarteten Fundes. */
        void fall(Object... teile) {
            Bau bau = new Bau().teile(teile);
            String kategorie = bau.funde().get(0).quelle();
            int n = zaehler.merge(kategorie, 1, Integer::sum);
            faelle.add(new Fall(kategorie.replace("name-", "") + String.format("-%03d", n), kategorie, bau.text(),
                    bau.funde()));
        }
    }

    private static final List<Fall> FAELLE = bauen();

    /** Alle Faelle in fester Reihenfolge. */
    static List<Fall> faelle() {
        return FAELLE;
    }

    private static List<Fall> bauen() {
        Sammler s = new Sammler();
        // --- Anrede (AK-1, AK-2)
        s.fall("Sehr geehrter Herr ", anrede(BEISPIELMANN), ", vielen Dank.");
        s.fall("Bitte Herrn ", anrede(BEISPIELMANN), " zur" + UE + "ckrufen.");
        s.fall("Hr. ", anrede(BEISPIELMANN), " ist im Haus.");
        s.fall("Frau ", anrede(MUSTERFRAU), " hat angerufen.");
        s.fall("Fr. ", anrede(MUSTERFRAU), " ist im Urlaub.");
        s.fall("Dr. ", anrede(TESTMANN), " pr" + UE + "ft den Antrag.");
        s.fall("Prof. ", anrede(DEMOBERG), " leitet die Schulung.");
        s.fall("Herr Dr. ", anrede(BEISPIELMANN), " bittet um R" + UE + "ckruf.");
        s.fall("Frau Prof. Dr. med. ", anrede(BEISPIELFRAU), " hat die Freigabe erteilt.");
        s.fall("Kollege ", kollege(TESTMANN), " ist erreichbar.");
        s.fall("Kollegin ", kollege(MUSTERFRAU), " ist erreichbar.");
        s.fall("Herr ", anrede(CARL + " " + BEISPIELMANN), " hat angerufen.");
        s.fall("Frau ", anrede(ANNA + " " + BEISPIEL_MUSTERFRAU), " hat angerufen.");
        s.fall("Herr ", anrede(CARL + " von " + BEISPIELMANN), " hat angerufen.");
        s.fall("Herr ", anrede("T. " + BEISPIELMANN), " hat angerufen.");
        s.fall("Frau ", anrede("Dora " + O_BEISPIEL), " hat angerufen.");
        s.fall("Frau ", anrede("Dora O" + APOSTROPH_TYPO + "Beispiel"), " hat angerufen.");
        s.fall("Herr ", anrede(JUERGEN + " " + PROBESTEIN), " hat angerufen.");
        s.fall("Herr ", anrede(SynthetischeNamen.genitiv(BEISPIELMANN)), " Konto ist gesperrt.");
        s.fall("Herr ", anrede(BEISPIELMANN), ".");
        s.fall("Herr ", anrede(BEISPIELMANN), ", bitte melden.");
        s.fall("(Herr ", anrede(BEISPIELMANN), ")");
        s.fall("\"Herr ", anrede(BEISPIELMANN), "\"");
        s.fall("Herr ", anrede(BEISPIELMANN), " hat angerufen");
        s.fall("Danke an Herr ", anrede(BEISPIELMANN));
        s.fall("Herr ", anrede(BEISPIELMANN), "\nweiter im Text");
        s.fall("Herr ", anrede(CARL + " Maria"), " " + BEISPIELMANN + " ist G-10.");
        s.fall("HERR ", anrede(BEISPIELMANN), " hat angerufen.");
        s.fall("herr ", anrede(BEISPIELMANN), " hat angerufen.");
        s.fall("DR. ", anrede(TESTMANN), " hat angerufen.");
        s.fall("Herr ", anrede(BEISPIELMANN), "\r\nweiter im Text");
        s.fall("Herr" + NBSP, anrede(BEISPIELMANN), " hat angerufen.");
        s.fall("Hallo Herr ", anrede(BEISPIELMANN), ", guten Tag.");
        s.fall("Frau ", anrede(MUSTERFRAU), " und Herr ", anrede(TESTMANN), " sind da.");
        s.fall("Herr ", anrede(BEISPIELMANN), ", Tel. " + SynthetischeTelefon.N2 + ".");
        s.fall("Frau ", anrede(BEISPIELFRAU), ", Tel. " + SynthetischeTelefon.N2);
        s.fall("Dr. ", anrede(ANNA_BEISPIELFRAU), " ist zust" + "{ae}ndig.");
        s.fall("Prof. Dr. ", anrede(CARL_TESTMANN), " ist zust" + "{ae}ndig.");
        s.fall("Herr ", anrede(BEISPIEL_MUSTERFRAU), " hat angerufen.");
        s.fall("Frau ", anrede(PRUEFSTEIN), " hat angerufen.");
        s.fall("Kollege ", kollege(CARL_TESTMANN), " ist erreichbar.");
        s.fall("Herr  ", anrede(BEISPIELMANN), " (zwei Leerzeichen vor dem Namen).");
        s.fall("Frau Dr. Dr. ", anrede(BEISPIELFRAU), " hat die Freigabe erteilt.");

        // --- Rollenwort (AK-4 bis AK-6)
        s.fall("Melder: ", rolle(ANNA_BEISPIELFRAU), ", Tel. " + SynthetischeTelefon.N2);
        for (String wort : ROLLENWOERTER) {
            s.fall(wort + ": ", rolle(CARL_TESTMANN), " hat das Ticket angelegt.");
        }
        s.fall("melder: ", rolle(CARL_TESTMANN), " hat das Ticket angelegt.");
        s.fall("MELDER: ", rolle(CARL_TESTMANN), " hat das Ticket angelegt.");
        s.fall("Melder = ", rolle(CARL_TESTMANN), " hat das Ticket angelegt.");
        s.fall("Melder : ", rolle(CARL_TESTMANN), " hat das Ticket angelegt.");
        s.fall("Melder:\t", rolle(CARL_TESTMANN), " hat das Ticket angelegt.");
        s.fall("Melder:", rolle(CARL_TESTMANN), " hat das Ticket angelegt.");
        s.fall("Ansprechpartner: ", rolle(BEISPIELFRAU + ", " + ANNA));
        s.fall("Ansprechpartner: ", rolle(BEISPIELFRAU + ", " + ANNA), ".");
        s.fall("Melder: ", rolle(BEISPIELMANN), ", Tel. " + SynthetischeTelefon.N2);
        s.fall("Melder: ", rolle(ANNA_BEISPIELFRAU), " <" + EMAIL + ">");
        s.fall("Melder: ", rolle(ANNA_BEISPIELFRAU), ", Passwort: " + SynthetischeGeheimnisse.P1);
        s.fall("Herr ", anrede(BEISPIELMANN), " hat angerufen. Melder: ", rolle(BEISPIELMANN));
        s.fall("Melder: ", rolle(ANNA_BEISPIELFRAU), "\nBearbeiter: ", rolle(CARL_TESTMANN));
        s.fall("Melder: ", rolle(ANNA_BEISPIELFRAU), "\r\nBearbeiter: ", rolle(CARL_TESTMANN), "\r\n");
        s.fall("Melder: ", rolle(CARL + " von " + TESTMANN));
        s.fall("Melder: ", rolle("T. " + TESTMANN));
        s.fall("Melder: ", rolle(SynthetischeNamen.genitiv(TESTMANN)), " Konto.");
        s.fall("Ersteller: ", rolle(CARL_TESTMANN), ".");
        s.fall("Melder: ", rolle(ANNA + " " + BEISPIEL_MUSTERFRAU), ";");
        s.fall("Melder: ", rolle(DEMOBERG), ")");
        s.fall("Melder:   ", rolle(CARL_TESTMANN), " (drei Leerzeichen).");
        s.fall("Assigned   to: ", rolle(CARL_TESTMANN), " (drei Leerzeichen im Ausloeser).");
        s.fall("Melder: ", rolle(JUERGEN + " " + PRUEFSTEIN));
        s.fall("Melder: ", rolle("Dora " + O_BEISPIEL));

        // --- "von" und "im Auftrag" (AK-8)
        for (String form : VON_FORMEN) {
            s.fall("Das Ticket wurde " + form + " ", von(ANNA_BEISPIELFRAU), ".");
        }
        s.fall("GEMELDET VON ", von(CARL_TESTMANN), " am Montag.");
        s.fall("Zugangsdaten angelegt von ", von(BEISPIELMANN), ", danach gesperrt.");
        s.fall("Antwort i. A. ", von(CARL + " von " + TESTMANN), ", IT-Betrieb");
        s.fall("erstellt von ", von(JUERGEN + " " + PROBESTEIN));
        s.fall("Hinweis im Auftrag" + NBSP, von(BEISPIELFRAU), " folgt.");

        // --- Verabschiedung (AK-9)
        s.fall("Viele Gr" + UE + SS + "e\n", signatur(ANNA_BEISPIELFRAU));
        s.fall("Mit freundlichen Gr" + UE + SS + "en\n\n", signatur(ANNA_BEISPIELFRAU));
        s.fall("Viele Gr" + UE + SS + "e, ", signatur(ANNA));
        s.fall("Gru" + SS + " ", signatur(ANNA));
        s.fall("LG ", signatur(ANNA));
        s.fall("Best regards, ", signatur(CARL_TESTMANN));
        s.fall("  Viele Gr" + UE + SS + "e\n", signatur(ANNA_BEISPIELFRAU));
        for (String formel : VERABSCHIEDUNGEN) {
            s.fall(formel + "\n", signatur(CARL_TESTMANN));
        }
        for (String formel : VERABSCHIEDUNGEN) {
            s.fall(formel + " ", signatur(ANNA_BEISPIELFRAU));
        }
        s.fall("Viele Gr" + UE + SS + "e\n", signatur(ANNA_BEISPIELFRAU), ".");
        s.fall("Viele Gr" + UE + SS + "e\n", signatur(ANNA_BEISPIELFRAU), ",");
        s.fall("Viele Gr" + UE + SS + "e\r\n", signatur(ANNA_BEISPIELFRAU), "\r\n");
        s.fall("Viele Gr" + UE + SS + "e\n", signatur(ANNA_BEISPIELFRAU), "  ");
        s.fall("LG,\n", signatur(ANNA));
        s.fall("Viele Gr" + UE + SS + "e\n\t", signatur(ANNA_BEISPIELFRAU));
        s.fall("Viele Gr" + UE + SS + "e,\n\n", signatur(CARL + " von " + TESTMANN));
        s.fall("Mit freundlichen Gr" + UE + SS + "en, ", signatur("T. " + TESTMANN), ".");
        s.fall("Text.\nGru" + SS + "\n", signatur(ANNA), "\nNachtext");
        s.fall("VIELE GR" + (char) 0xDC + SS + "E\n", signatur(ANNA_BEISPIELFRAU));

        // --- Begruessung (AK-11)
        s.fall("Hallo ", gruss(ANNA), ",");
        s.fall("Hi ", gruss(ANNA), "!");
        s.fall("Hey ", gruss(CARL_TESTMANN), ",");
        s.fall("Moin ", gruss(ANNA), ",");
        s.fall("Liebe ", gruss(ANNA), ",");
        s.fall("Lieber ", gruss(CARL), ",");
        s.fall("Guten Tag ", gruss(ANNA), ",");
        s.fall("Guten Morgen ", gruss(ANNA), "!");
        s.fall("Guten Abend ", gruss(ANNA), ",");
        s.fall("Hallo ", gruss(CARL_TESTMANN), "!");
        s.fall("HALLO ", gruss(ANNA), ",");
        s.fall("  Hallo ", gruss(ANNA), ",");
        s.fall("Hallo ", gruss(ANNA_BEISPIELFRAU), ",");
        s.fall("Hallo ", gruss(CARL + " von " + TESTMANN), ",");
        s.fall("Text.\nHallo ", gruss(ANNA), ",\nder Server l" + UE + "uft wieder.");
        s.fall("Hallo ", gruss(ANNA), ",\r\nder Server l" + UE + "uft wieder.");
        s.fall("Hallo ", gruss(JUERGEN), ", danke.");

        // --- Briefe und gemischte Faelle
        s.fall("Hallo ", gruss(CARL), ",\n\nMelder: ", rolle(ANNA_BEISPIELFRAU), " hat angerufen.\n\nLG\n",
                signatur(ANNA));
        s.fall("Sehr geehrter Herr ", anrede(BEISPIELMANN), ",\n\nvielen Dank f" + UE
                + "r Ihre Nachricht.\n\nMit freundlichen Gr" + UE + SS + "en\n", signatur(ANNA_BEISPIELFRAU));
        s.fall("Sehr geehrte Frau ", anrede(MUSTERFRAU), ",\r\n\r\nvielen Dank.\r\n\r\nViele Gr" + UE + SS
                + "e\r\n", signatur(CARL_TESTMANN), "\r\n");
        s.fall("Ticket: Melder: ", rolle(ANNA_BEISPIELFRAU), " (" + EMAIL + "), Tel. " + SynthetischeTelefon.N2
                + "\nLG ", signatur(CARL));
        return List.copyOf(s.faelle);
    }
}
