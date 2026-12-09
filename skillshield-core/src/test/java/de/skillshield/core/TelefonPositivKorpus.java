package de.skillshield.core;

import static de.skillshield.core.SynthetischeTelefon.N1;
import static de.skillshield.core.SynthetischeTelefon.N2;
import static de.skillshield.core.SynthetischeTelefon.N3;

import de.skillshield.core.model.ConfidenceLevel;
import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.List;

/**
 * Positivkorpus (Plan telefonnummern-erkennung, Kapitel 7.3, T-2; Anforderung AK-25): synthetische Faelle mit den
 * erwarteten Funden dieses Features (Typ {@code TELEFON}, Bereich, Konfidenz, Stufe, Quelle). Jeder Fall nennt
 * Fall-ID, Kategorie ({@code KONTEXT}, {@code DURCHWAHL}, {@code LANDESVORWAHL}), den Text und die erwarteten
 * Bereiche. Die Bereiche entstehen beim Zusammensetzen aus {@link Bau}: Text und markierte Nummer werden nacheinander
 * angehaengt, die Positionen sind damit nie von Hand gezaehlt.
 *
 * <p>Abgedeckt sind alle Kontextwoerter aus D-4 und D-5 (dazu {@code Fax-Nr.} und {@code Mobil-Nr.} aus dem Nachtrag
 * zu T-1) in verschiedenen Schreibweisen und Luecken, alle Formen der Nummer aus D-7 (Gruppen, Trenner, Einzelziffer,
 * {@code (0)}, Vorwahl in Klammern, andere Landesvorwahlen mit Kontextwort, lange Nummern aus Laufzeit-Bausteinen),
 * {@code +49} und {@code 0049} ohne Kontextwort, alle Satzzeichen-Grenzen, Gross- und Kleinschreibung, mehrere Funde
 * in einer Zeile, Anfuehrungszeichen, Emoji neben der Nummer und Zeilenumbrueche zwischen zwei Zeilen.
 *
 * <p>Alle Nummern sind erfunden (Anforderung D-16): {@code 0123 ...}, {@code 030 23125-...}, {@code 0391 123-...}
 * und die Nummern aus {@link SynthetischeTelefon}; Zusammensetzungen mit neun und mehr Ziffern entstehen zur Laufzeit.
 * Nummern anderer Laender stammen aus {@link SynthetischeTelefon#fremdeLaender()}.
 *
 * <p><b>Planaenderung zu P-2 (Hauptsitzung, T-2).</b> Die erste Gruppe direkt hinter einer Landesvorwahl mit
 * {@code +} oder {@code 00} zaehlt auch als Einzelziffer mit Leerzeichen davor: {@code Tel. +43 1 ...} und
 * {@code Tel. 0043 1 ...} sind ein Fund ueber die ganze Nummer; die Landesvorwahl darf einstellig sein
 * ({@code +1 555 ...}). Die Form {@code +43-1-...} steht zusaetzlich im Korpus.
 *
 * <p><b>Erwartung je Fall.</b> Der Scanner liefert dieselben Funde wie {@code ALT} und dazu genau die hier genannten
 * Funde dieses Features. Kein Fall liegt auf einer Position, die {@code ALT} schon abdeckt; das haelt
 * {@code TelefonPositivKorpusTest} fest (sonst gaelte die Lueckenregel und die Erwartung waere eine andere).
 *
 * <p>Eingefroren ab Abnahme T-2 (Plan Kapitel 6.3).
 */
final class TelefonPositivKorpus {

    static final String KONTEXT = TelefonPruefstand.KONTEXT;
    static final String DURCHWAHL = TelefonPruefstand.DURCHWAHL;
    static final String LANDESVORWAHL = TelefonPruefstand.LANDESVORWAHL;

    private static final String UE = String.valueOf((char) 0xFC);
    private static final String UE_GROSS = String.valueOf((char) 0xDC);
    private static final String AE = String.valueOf((char) 0xE4);
    private static final String NBSP = String.valueOf((char) 0xA0);
    private static final String EMOJI = new String(Character.toChars(0x1F600));

    /** Ein erwarteter Fund dieses Features. */
    record Erwartung(int start, int end, double konfidenz, String quelle) {

        Finding finding(String text) {
            return new Finding(TelefonPruefstand.TELEFON, text.substring(start, end), start, end, konfidenz, quelle);
        }

        ConfidenceLevel stufe() {
            return ConfidenceLevel.of(konfidenz);
        }
    }

    /**
     * Ein Fall des Positivkorpus.
     *
     * @param id        Fall-ID (Kategorie und laufende Nummer), die einzige Angabe in Testmeldungen
     * @param kategorie eine der {@link TelefonPruefstand#KATEGORIEN}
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

    /** Eine markierte Nummer mit Konfidenz und Quelle. */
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

        Bau text(String s) {
            text.append(s);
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

    // ------------------------------------------------------------------ markierte Nummern

    /** Kontextwort der Liste D-4 davor (D-9): 0,90, {@code telefon-kontext}. */
    static Treffer k(String wert) {
        return new Treffer(wert, TelefonPruefstand.K_SICHER, TelefonPruefstand.Q_KONTEXT);
    }

    /** Kontextwort der Liste D-5 davor (D-9): 0,85, {@code telefon-durchwahl}. */
    static Treffer d(String wert) {
        return new Treffer(wert, TelefonPruefstand.K_WAHRSCHEINLICH, TelefonPruefstand.Q_DURCHWAHL);
    }

    /** {@code +49} oder {@code 0049} ohne Kontextwort (D-9): 0,90, {@code telefon-landesvorwahl}. */
    static Treffer l(String wert) {
        return new Treffer(wert, TelefonPruefstand.K_SICHER, TelefonPruefstand.Q_LANDESVORWAHL);
    }

    private TelefonPositivKorpus() {
    }

    // ------------------------------------------------------------------ Aufbau der Faelle

    private static final class Sammler {
        private final List<Fall> faelle = new ArrayList<>();
        private int nr;

        void add(String kategorie, Object... teile) {
            nr++;
            Bau bau = new Bau().teile(teile);
            String id = kategorie.substring(0, 1) + String.format("%03d", nr);
            faelle.add(new Fall(id, kategorie, bau.text(), bau.funde()));
        }
    }

    /** Die Kontextwoerter in verschiedenen Schreibweisen samt Luecke zur Nummer (AK-2, D-4). */
    static List<String> kontextFormen() {
        return List.of("Tel. ", "Tel: ", "tel ", "TEL. ", "Tel.-Nr.: ", "Tel.Nr. ", "Tel./Fax ", "Tel/Fax: ",
                "Telefon ", "Telefon: ", "Telefon = ", "Telefonnummer: ", "Rufnummer ", "Fax ", "Telefax ",
                "Faxnummer: ", "Mobil ", "Mobil: ", "Mobilnummer ", "Handy ", "Handynummer: ", "R" + UE + "ckruf ",
                "R" + UE + "ckruf unter ", "R" + UE + "ckrufnummer ", "erreichbar unter ", "Phone: ", "Mobile ",
                "Telefon\t", "Telefonnr. ", "Rufnr.: ", "Faxnr. ", "Mobilnr. ", "Mobiltelefon: ", "Fax-Nr.: ",
                "Mobil-Nr. ", "R" + UE + "ckruf  unter ", "R" + UE + "ckruf\tunter ", "TELEFON: ", "ERREICHBAR UNTER ",
                "R" + UE_GROSS + "CKRUF ", "Phone ", "Tel.:", "Tel:", "Fax =", "Mobil :", "Tel.\t:\t");
    }

    /** Alle Faelle des Positivkorpus in fester Reihenfolge (KONTEXT, DURCHWAHL, LANDESVORWAHL). */
    static List<Fall> faelle() {
        Sammler s = new Sammler();
        kontextFaelle(s);
        durchwahlFaelle(s);
        landesvorwahlFaelle(s);
        return List.copyOf(s.faelle);
    }

    private static void kontextFaelle(Sammler s) {
        // AK-1 (Referenz)
        s.add(KONTEXT, "Melder: Anna Beispielfrau, Tel. ", k(N2));
        // AK-2: jedes Kontextwort in mehreren Schreibweisen; Luecke mit Leerzeichen, Tabulator, ':' oder '='
        for (String form : kontextFormen()) {
            s.add(KONTEXT, form, k(N1));
        }
        // AK-3: Formen der Nummer hinter "Tel. "
        s.add(KONTEXT, "Tel. ", k("0123/456789"));
        s.add(KONTEXT, "Tel. ", k("0123-456789"));
        s.add(KONTEXT, "Tel. ", k("(0123) 456789"));
        s.add(KONTEXT, "Tel. ", k("(030) 23125-123"));
        s.add(KONTEXT, "Tel. ", k("0123 / 456 - 789"));
        s.add(KONTEXT, "Tel. ", k("030 23125 123"));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.mitEinzelziffer()));
        s.add(KONTEXT, "Tel. ", k(N2 + " / 4"));
        s.add(KONTEXT, "Tel. ", k(N3));
        s.add(KONTEXT, "Tel. ", k("+49 (0) 30 23125123"));
        s.add(KONTEXT, "Tel. ", k("+49(0)30-23125-123"));
        s.add(KONTEXT, "Tel. ", k("0049 30 23125 123"));
        // Ergaenzt auf Anordnung der Hauptsitzung (T-3, Durchlauf 2): mit Kontextwort bleibt 0049 ohne Trenner ein
        // Fund ueber die Kontextregel (Quelle telefon-kontext); ohne Kontextwort waere es keiner (D-6). Zur Laufzeit
        // zusammengesetzt (Ziffernkette). Wird erst mit T-4 scharf (Kategorie KONTEXT).
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.NULL49 + SynthetischeTelefon.B_030.substring(1)
                + SynthetischeTelefon.B_23125 + "123"));
        s.add(KONTEXT, "Tel. ", k("+43-1-0523123"));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.AT_NUMMER));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.AT_NUMMER_NULL));
        s.add(KONTEXT, "Mobil: ", k(SynthetischeTelefon.AT_NUMMER), ".");
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.chNummer()));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.US_NUMMER));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.ohneTrenner()));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.landesvorwahlOhneTrenner()));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.referenzMitLandesvorwahl()));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.REFERENZ));
        // AK-5: 6 Ziffern und 17 Ziffern (Gruppen und ungetrennt, zur Laufzeit gesetzt)
        s.add(KONTEXT, "Tel. ", k("123456"));
        s.add(KONTEXT, "Mobil ", k("1234567"));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.ziffern(6)));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.ziffern(17)));
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.gruppiert(17, 3)));
        // AK-4: Ende des Funds
        s.add(KONTEXT, "Der Anschluss ist Tel. ", k(N2), ".");
        s.add(KONTEXT, "(Tel. ", k(N2), ")");
        s.add(KONTEXT, "\"Tel. ", k(N2), "\"");
        s.add(KONTEXT, "Tel. ", k(N2), ";");
        s.add(KONTEXT, "Tel. ", k(N2), ", Fax ", k(N2));
        s.add(KONTEXT, "Tel. ", k(N1), ", Fax ", k(N2));
        s.add(KONTEXT, "Tel. ", k(N2), " 2 St" + UE + "ck");
        s.add(KONTEXT, "Tel. ", k(N2), " Herr Muster");
        s.add(KONTEXT, "Tel. ", k(N2), "\nweiter in der n" + AE + "chsten Zeile");
        s.add(KONTEXT, "Tel. ", k(N1), "\nTel. ", k(N2));
        s.add(KONTEXT, "Tel. ", k(N1), "\r\nFax ", k(N2));
        s.add(KONTEXT, "Tel. ", k(N1), "!");
        s.add(KONTEXT, "Ist es Tel. ", k(N1), "?");
        s.add(KONTEXT, "Tel. ", k(N1), " und Fax ", k(N2), ".");
        s.add(KONTEXT, EMOJI, "Tel. ", k(N1), EMOJI);
        // AK-6, G-15: ein Zeilenumbruch in der Nummer beendet sie, der erste Teil hat sieben Ziffern
        s.add(KONTEXT, "Tel. ", k("0123 456"), "\n789");
        // G-8: mehrere Nummern hinter einem Kontextwort: nur die erste ist ein Fund
        s.add(KONTEXT, "Tel. ", k(N1), ", ", N2);
        // G-9: Punkt als Trenner beendet die Nummer
        s.add(KONTEXT, "Tel. ", k(SynthetischeTelefon.ziffern(7)), ".789");
        // G-10: Datumsform mit Leerzeichen als Trenner ist ein Fund
        s.add(KONTEXT, "Tel. ", k("12 02 2026"));
        // G-11: zweistellige Gruppe hinter der Nummer gehoert dazu
        s.add(KONTEXT, "Tel. ", k(N2 + " 12"));
        // G-13: Zahl, die kein Telefon ist, aber hinter einem Kontextwort steht
        s.add(KONTEXT, "Mobil ", k("123456"), " Ger" + AE + "te");
        s.add(KONTEXT, "Fax ", k("1234 0815"));
        // AK-16: unplausibles Datum bleibt ein Fund
        s.add(KONTEXT, "Tel. ", k("2026-13-45"));
        s.add(KONTEXT, "Fax ", k("45-13-2026"));
        // P-7: geschuetzte Leerzeichen in der Luecke und in der Nummer
        s.add(KONTEXT, "Tel." + NBSP, k(N1));
        s.add(KONTEXT, "Tel. ", k("0123" + NBSP + "456" + NBSP + "789"));
        // Satzzeichen vor dem Kontextwort, Doppelpunkt ohne Leerzeichen
        s.add(KONTEXT, "Melder (Tel:", k(N1), ")");
        // AK-13: Kontextwort, Doppelpunkt, keine Luecke, Nummer mit Landesvorwahl
        s.add(KONTEXT, "Tel:", k(N3));
        s.add(KONTEXT, "Anna Beispielfrau; Handy: ", k(N1), "; Fax: ", k(N2));
        s.add(KONTEXT, "R" + UE + "ckruf unter ", k(N1), " erbeten.");
        s.add(KONTEXT, "Bitte um R" + UE + "ckruf ", k(N3));
        s.add(KONTEXT, "Bei Fragen: Telefon ", k(N2), ", Mobil ", k(N1), ".");
        s.add(KONTEXT, "Tel.: ", k("(0391) 123-4567"));
    }

    private static void durchwahlFaelle(Sammler s) {
        // AK-9 (D-5): Durchwahl-Kontext, 0,85
        s.add(DURCHWAHL, "Durchwahl ", d("4567"));
        s.add(DURCHWAHL, "Durchwahl: ", d("4567"));
        s.add(DURCHWAHL, "Nebenstelle ", d("123"));
        s.add(DURCHWAHL, "Durchwahl-Nr.: ", d("4567"));
        s.add(DURCHWAHL, "Durchwahl: -", d("4567"));
        s.add(DURCHWAHL, "Durchwahl ", d(N2));
        s.add(DURCHWAHL, "durchwahl ", d("4567"));
        s.add(DURCHWAHL, "DURCHWAHL ", d("4567"));
        s.add(DURCHWAHL, "Nebenstelle:\t", d("4567"));
        s.add(DURCHWAHL, "Zentrale 0123 456 789, Durchwahl ", d("4567"), ".");
        s.add(DURCHWAHL, "Nebenstelle -", d("123"));
        s.add(DURCHWAHL, "Durchwahl ", d("123456"));
        s.add(DURCHWAHL, "Durchwahl ", d(N1));
        s.add(DURCHWAHL, "Durchwahl ", d(SynthetischeTelefon.ziffern(17)));
        // P-6: hinter einem Durchwahl-Wort gilt immer telefon-durchwahl, auch mit +49
        s.add(DURCHWAHL, "Durchwahl ", d(N3));
        s.add(DURCHWAHL, "Tel. ", k(N2), ", Durchwahl ", d("4567"));
        s.add(DURCHWAHL, "(Nebenstelle ", d("4567"), ")");
        s.add(DURCHWAHL, "Nebenstelle ", d("4567"), " Herr Muster");
    }

    private static void landesvorwahlFaelle(Sammler s) {
        // AK-10 (Referenz)
        s.add(LANDESVORWAHL, "Bitte unter ", l(N3), " zur" + UE + "ckrufen.");
        s.add(LANDESVORWAHL, "Bitte unter ", l("0049 30 23125 123"), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l("+49 (0) 30 23125-123"), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l("+49-30-23125123"), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l(SynthetischeTelefon.landesvorwahl123()), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l("+49 30 231"), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l(SynthetischeTelefon.NULL49 + " " + "12345"), " melden.");
        // Ergaenzt durch die Hauptsitzung zu telefonnummern-erkennung T-3 (Aenderung von D-6): 0049 mit Trenner
        s.add(LANDESVORWAHL, "Bitte unter ", l("0049-30-23125123"), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l("0049 (0) 30 23125123"), " melden.");
        s.add(LANDESVORWAHL, l(N3), " ist die Zentrale.");
        s.add(LANDESVORWAHL, "Die Zentrale ist ", l(N3));
        s.add(LANDESVORWAHL, l(N3));
        s.add(LANDESVORWAHL, "Bitte unter ", l(SynthetischeTelefon.landesvorwahl123() + " 123"), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l(SynthetischeTelefon.PLUS49 + " 30 23125" + "-0"), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l(SynthetischeTelefon.referenzMitLandesvorwahl()), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l("0049 391 123-4567"), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l(SynthetischeTelefon.landesvorwahlOhneTrenner()), " melden.");
        s.add(LANDESVORWAHL, "Bitte unter ", l(N3), " Uhr melden.");
        // AK-13: Grenze davor und dahinter
        s.add(LANDESVORWAHL, "(", l(N3), ")");
        s.add(LANDESVORWAHL, "\"", l(N3), "\"");
        s.add(LANDESVORWAHL, l(N3), ",");
        s.add(LANDESVORWAHL, "Zentrale ", l(N3), "; Fax siehe unten");
        s.add(LANDESVORWAHL, "Anna Beispielfrau, ", l(N3));
        s.add(LANDESVORWAHL, EMOJI, l(N3), EMOJI);
        // mehrere Funde in einer Zeile und Zeilenumbruch zwischen zwei Zeilen
        s.add(LANDESVORWAHL, l(N3), " und ", l(SynthetischeTelefon.landesvorwahl123()), ".");
        s.add(LANDESVORWAHL, l(N3), "\n", l(SynthetischeTelefon.landesvorwahl123()));
        s.add(LANDESVORWAHL, "Zentrale:", l(N3));
        s.add(LANDESVORWAHL, "Zentrale\t", l(N3));
    }
}
