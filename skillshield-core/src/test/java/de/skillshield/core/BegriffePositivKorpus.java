package de.skillshield.core;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Positivkorpus des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-45, AK-17, AK-26, AK-28, AK-31):
 * Faelle mit Begriffen samt Art, Text und den erwarteten Funden. Kategorien {@link #WORT} (Treffer und
 * Nicht-Treffer, Schreibweisen, Ersatzzeichenpaare, Faltung), {@link #RAND} (Textrand, Trenner, Laengen) und
 * {@link #ZUSAMMENSPIEL} (Bestandsfunde und Luecken, Admin-Profil). Ab Abnahme von T-2 eingefroren (Plan, Kapitel
 * 6.2); erlaubt sind nur Ist-Zahlen.
 *
 * <p>Der Text steht im Quelltext mit Markierungen: {@code <<TYP|stueck>>} ist ein erwarteter eigener Fund (Typ der
 * Art, Konfidenz 0,95, Quelle {@code eigener-begriff}), {@code {{TYP|wert}}} ein Fund einer frueheren Stufe
 * (Standard-Erkenner, gegebenenfalls Admin-Profil). Die Markierungen gehoeren nicht zum Text. Die erwartete Fundliste
 * eines Falls ist {@link Fall#funde()}: die Funde des Bestands (Standard-Scan, mit Profil der Profil-Scan) unveraendert
 * und die eigenen Funde der Markierungen, aufsteigend nach Beginn; {@link Fall#bestand()} haelt die Bereiche der
 * Bestandsfunde, wie der Quelltext sie angibt, damit ein Test den Bestand gegen die Angabe prueft. {@code toString()}
 * nennt keinen Inhalt.
 */
public final class BegriffePositivKorpus {

    public static final String WORT = "WORT";
    public static final String RAND = "RAND";
    public static final String ZUSAMMENSPIEL = "ZUSAMMENSPIEL";
    public static final List<String> KATEGORIEN = List.of(WORT, RAND, ZUSAMMENSPIEL);

    /** Ein Bestandsfund nach Angabe des Quelltextes: Typ und Bereich. */
    public record Marke(String typ, int start, int ende) {
    }

    /**
     * Ein Fall.
     *
     * @param profil   {@code null}, {@code "A"} oder {@code "B"} (Admin-Profil der Testressourcen)
     * @param funde    die erwartete Fundliste der Scanfunktion
     * @param bestand  die Bestandsfunde nach Angabe des Quelltextes (Typ, Bereich)
     * @param eigene   die erwarteten eigenen Funde
     */
    public record Fall(String id, String kategorie, String profil, List<Eintrag> begriffe, String text,
            List<Finding> funde, List<Marke> bestand, List<Finding> eigene) {
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }
    }

    private static final String NBSP = String.valueOf((char) 0xA0);
    private static final String COMB = String.valueOf((char) 0x301);
    private static final String UE_GROSS = Character.toString(0xDC);
    private static final String UE_KLEIN = Character.toString(0xFC);
    private static final String SZ = Character.toString(0xDF);
    private static final String I_PUNKT = Character.toString(0x130);
    private static final String ANF_UNTEN = Character.toString(0x201E);
    private static final String ANF_OBEN = Character.toString(0x201C);
    private static final String EMOJI = Character.toString(0x1F600);
    private static final String UEBUNG = UE_GROSS + "bungsraum";
    private static final String DESERET_GROSS = Character.toString(0x10400) + Character.toString(0x10401)
            + Character.toString(0x10402);
    private static final String DESERET_KLEIN = Character.toString(0x10428) + Character.toString(0x10429)
            + Character.toString(0x1042A);
    private static final String STRASSE_GROSS = "STRA" + SZ + "ENWACHT";
    private static final String STRASSENWACHT = "Stra" + SZ + "enwacht";
    private static final String LANG128 = "Kupferlotse".repeat(11) + "kupfers";

    private static final List<Fall> FAELLE = baue();

    private BegriffePositivKorpus() {
    }

    public static List<Fall> faelle() {
        return FAELLE;
    }

    // ------------------------------------------------------------------ Bausteine

    private static Eintrag prog(String w) {
        return new Eintrag(w, EigeneBegriffeTestdaten.PROGRAMM);
    }

    private static Eintrag host(String w) {
        return new Eintrag(w, EigeneBegriffeTestdaten.HOST);
    }

    private static Eintrag konto(String w) {
        return new Eintrag(w, EigeneBegriffeTestdaten.KONTO);
    }

    private static Eintrag projekt(String w) {
        return new Eintrag(w, EigeneBegriffeTestdaten.PROJEKT);
    }

    private static Eintrag begriff(String w) {
        return new Eintrag(w, EigeneBegriffeTestdaten.BEGRIFF);
    }

    private static Eintrag rolle(String w) {
        return new Eintrag(w, EigeneBegriffeTestdaten.ROLLE);
    }

    private static List<Eintrag> l(Eintrag... e) {
        return List.of(e);
    }

    private static Fall fall(String id, String kategorie, String profil, List<Eintrag> begriffe, String spec) {
        StringBuilder text = new StringBuilder();
        List<Finding> eigene = new ArrayList<>();
        List<Marke> bestand = new ArrayList<>();
        int i = 0;
        while (i < spec.length()) {
            boolean eig = spec.startsWith("<<", i);
            boolean alt = spec.startsWith("{{", i);
            if (!eig && !alt) {
                text.append(spec.charAt(i));
                i++;
                continue;
            }
            int bis = spec.indexOf(eig ? ">>" : "}}", i + 2);
            String inner = spec.substring(i + 2, bis);
            int strich = inner.indexOf('|');
            String typ = inner.substring(0, strich);
            String wert = inner.substring(strich + 1);
            int start = text.length();
            text.append(wert);
            int ende = text.length();
            if (eig) {
                eigene.add(new Finding(new FindingType(typ), wert, start, ende, BegriffePruefstand.SICHER,
                        BegriffePruefstand.QUELLE));
            } else {
                bestand.add(new Marke(typ, start, ende));
            }
            i = bis + 2;
        }
        String t = text.toString();
        Function<String, List<Finding>> alt = profil == null ? TextScanner.standard()::scan
                : new ProfilScanner(TextScanner.standard(),
                        ProfilLeser.lesen(BegriffePruefstand.adminProfil(profil), "ab".repeat(32)).erkenner())::scan;
        List<Finding> funde = new ArrayList<>(alt.apply(t));
        funde.addAll(eigene);
        funde.sort((a, b) -> Integer.compare(a.start(), b.start()));
        return new Fall(id, kategorie, profil, begriffe, t, List.copyOf(funde), List.copyOf(bestand),
                List.copyOf(eigene));
    }

    private static List<Fall> baue() {
        List<Fall> f = new ArrayList<>();
        List<Eintrag> e1 = EigeneBegriffeTestdaten.e1Begriffe();
        List<Eintrag> drei = l(prog("ArvisPro"), host("SRV-APP07"), konto("svc_abr_export"));
        String nicht500 = "nicht ".repeat(500);

        // ---- WORT
        f.add(fall("W-01", WORT, null, e1, "Der <<PROGRAMM|ArvisPro>> startet nicht."));
        f.add(fall("W-02", WORT, null, e1, "Der <<PROGRAMM|arvispro>> startet nicht."));
        f.add(fall("W-03", WORT, null, e1, "<<PROGRAMM|ARVISPRO>> und <<HOST|srv-app07>> melden sich."));
        f.add(fall("W-04", WORT, null, e1, "Server <<HOST|SRV-APP07>> antwortet nicht."));
        f.add(fall("W-05", WORT, null, drei, "Konto <<KONTO|svc_abr_export>> ist gesperrt."));
        f.add(fall("W-06", WORT, null, e1,
                "<<PROGRAMM|ArvisPro>> startet, danach stoppt <<PROGRAMM|ArvisPro>> wieder."));
        f.add(fall("W-07", WORT, null, drei,
                "Auf <<HOST|SRV-APP07>> laeuft <<PROGRAMM|ArvisPro>> unter <<KONTO|svc_abr_export>>."));
        f.add(fall("W-08", WORT, null, e1, "Der Dienst <<PROGRAMM|ArvisPro>>."));
        f.add(fall("W-09", WORT, null, e1, "Er sagte " + ANF_UNTEN + "<<PROGRAMM|ArvisPro>>" + ANF_OBEN
                + " sei defekt."));
        f.add(fall("W-10", WORT, null, e1, "Zeile eins\n<<PROGRAMM|ArvisPro>>\nZeile drei"));
        f.add(fall("W-11", WORT, null, l(begriff(UEBUNG)), "Im <<BEGRIFF|" + UE_GROSS + "BUNGSRAUM>> sitzt niemand."));
        f.add(fall("W-12", WORT, null, l(begriff(UEBUNG)), "Die <<BEGRIFF|" + UE_KLEIN + "bungsraum>> sind frei."));
        f.add(fall("W-13", WORT, null, l(begriff(DESERET_GROSS)),
                "Das <<BEGRIFF|" + DESERET_KLEIN + ">> steht hier."));
        f.add(fall("W-14", WORT, null, l(begriff(STRASSENWACHT)),
                "<<BEGRIFF|" + STRASSE_GROSS + ">> steht an."));
        f.add(fall("W-15", WORT, null, l(begriff(STRASSENWACHT)), "STRASSENWACHT steht an."));
        f.add(fall("W-16", WORT, null, l(begriff("Istanbulwache")),
                "<<BEGRIFF|" + I_PUNKT + "stanbulwache>> meldet sich."));
        f.add(fall("W-17", WORT, null, e1,
                "ArvisProfi, MeinArvisPro, ArvisPro2, _ArvisPro, ArvisPro_x, ArvisPro-neu und neu-ArvisPro."));
        f.add(fall("W-18", WORT, null, e1, "Der ArvisPro" + COMB + " laeuft."));
        f.add(fall("W-19", WORT, null, e1, "Der ArvisPro" + Character.toString(0x10428) + " laeuft."));
        f.add(fall("W-20", WORT, null, e1, "Der -<<PROGRAMM|ArvisPro>>- laeuft."));
        f.add(fall("W-21", WORT, null, e1, "Der --<<HOST|SRV-APP07>>-- laeuft."));
        f.add(fall("W-22", WORT, null, e1, "Der SRV-APP07-neu laeuft."));
        f.add(fall("W-23", WORT, null, List.of(), "Der ArvisPro startet."));
        f.add(fall("W-24", WORT, null, e1, "Der <<PROGRAMM|aRvIsPrO>> startet."));
        f.add(fall("W-25", WORT, null, l(projekt("ProjektMerkur"), begriff("Quantenzirkel")),
                "<<BEGRIFF|Quantenzirkel>> und <<PROJEKT|ProjektMerkur>> gehoeren zusammen."));
        f.add(fall("W-26", WORT, null, e1, "Der Dienst arvis laeuft, das Modul Pro fehlt."));

        // ---- RAND
        f.add(fall("R-01", RAND, null, e1, "<<PROGRAMM|ArvisPro>> laeuft."));
        f.add(fall("R-02", RAND, null, e1, "Es laeuft <<PROGRAMM|ArvisPro>>"));
        f.add(fall("R-03", RAND, null, e1, "<<PROGRAMM|ArvisPro>>"));
        f.add(fall("R-04", RAND, null, e1, "Eins\t<<PROGRAMM|ArvisPro>>\tzwei\n<<HOST|SRV-APP07>>"));
        f.add(fall("R-05", RAND, null, e1, "<<PROGRAMM|ArvisPro>>-"));
        f.add(fall("R-06", RAND, null, drei,
                "<<PROGRAMM|ArvisPro>>/<<HOST|SRV-APP07>>,<<KONTO|svc_abr_export>>;"));
        f.add(fall("R-07", RAND, null, e1, "<<PROGRAMM|ArvisPro>>" + NBSP + "startet"));
        f.add(fall("R-08", RAND, null, l(begriff("Qat")), "<<BEGRIFF|qat>> und <<BEGRIFF|QAT>> und Qa."));
        f.add(fall("R-09", RAND, null, l(begriff(LANG128)), "Der <<BEGRIFF|" + LANG128 + ">> laeuft."));
        f.add(fall("R-10", RAND, null, l(begriff(LANG128)), "Der " + LANG128 + "x laeuft."));
        f.add(fall("R-11", RAND, null, e1, "Der ArvisPro5 laeuft."));
        f.add(fall("R-12", RAND, null, e1, "<<HOST|SRV-APP07>>-"));
        f.add(fall("R-13", RAND, null, e1, nicht500 + "<<PROGRAMM|ArvisPro>>"));
        f.add(fall("R-14", RAND, null, e1, "<<PROGRAMM|ArvisPro>>?<<HOST|SRV-APP07>>!"));
        f.add(fall("R-15", RAND, null, e1, "[<<PROGRAMM|ArvisPro>>] und (<<HOST|SRV-APP07>>)"));
        f.add(fall("R-16", RAND, null, drei, "svc_abr_export_alt und _svc_abr_export sind keine Treffer."));
        f.add(fall("R-17", RAND, null, e1, "Zeile\r\n<<PROGRAMM|ArvisPro>>\r\nEnde"));
        f.add(fall("R-18", RAND, null, e1, "xSRV-APP07 und SRV-APP077 und SRV-APP07a"));
        f.add(fall("R-19", RAND, null, l(begriff("a-b-c")), "Die <<BEGRIFF|a-b-c>> gilt."));
        // Wortlauf ueber 256 Zeichen, der mit einem Begriff beginnt: kein Fund (AK-31)
        f.add(fall("R-20", RAND, null, e1, "Dienst ArvisPro" + "x".repeat(300) + " laeuft"));
        f.add(fall("R-21", RAND, null, e1, "Dienst <<PROGRAMM|ArvisPro>>.exe laeuft"));
        f.add(fall("R-22", RAND, null, e1, "Dienst <<PROGRAMM|ArvisPro>>/logs laeuft"));
        f.add(fall("R-23", RAND, null, e1, "Dienst (<<PROGRAMM|ArvisPro>>) laeuft"));
        f.add(fall("R-24", RAND, null, e1,
                "Dienst " + EMOJI + "<<PROGRAMM|ArvisPro>>" + EMOJI + " laeuft"));
        f.add(fall("R-25", RAND, null, e1, "Dienst " + EMOJI + "<<PROGRAMM|ArvisPro>> laeuft"));
        f.add(fall("R-26", RAND, null, e1, "Dienst <<PROGRAMM|ArvisPro>>" + EMOJI + " laeuft"));
        f.add(fall("R-27", RAND, null, e1, ""));
        f.add(fall("R-28", RAND, null, e1, " \t\n  \r\n "));
        f.add(fall("R-29", RAND, null, e1, EMOJI + "<<PROGRAMM|ArvisPro>>" + EMOJI));

        // ---- ZUSAMMENSPIEL: Bestandsfunde und Luecken (Standard-Erkenner)
        f.add(fall("Z-01", ZUSAMMENSPIEL, null, l(prog("ArvisPro-192")),
                "Aus: <<PROGRAMM|ArvisPro->>{{IP|192.0.2.10}} ist down."));
        f.add(fall("Z-02", ZUSAMMENSPIEL, null, l(prog("147-ArvisPro")),
                "Ziel {{IP|192.0.2.147}}<<PROGRAMM|-ArvisPro>> laeuft."));
        f.add(fall("Z-03", ZUSAMMENSPIEL, null, l(begriff("Kontaktstelle")),
                "Mail an {{EMAIL|kontaktstelle@example.org}} bitte."));
        f.add(fall("Z-04", ZUSAMMENSPIEL, null, l(begriff("Tulpenfeld")),
                "Siehe {{URL|https://tulpenfeld.example.org/seite}} dazu."));
        f.add(fall("Z-05", ZUSAMMENSPIEL, null, l(begriff("Tulpenfeld")),
                "Datei {{PFAD|C:\\Daten\\Tulpenfeld\\x.txt}} fehlt."));
        f.add(fall("Z-06", ZUSAMMENSPIEL, null, l(begriff("Tulpenfeld")),
                "Siehe {{HOST|tulpenfeld.kvbsp.local}} jetzt."));
        f.add(fall("Z-07", ZUSAMMENSPIEL, null, l(begriff("Lindwurm-17")),
                "Passwort: {{PASSWORT|Lindwurm-17}} gilt."));
        f.add(fall("Z-08", ZUSAMMENSPIEL, null, e1,
                "{{IP|192.0.2.10}} meldet <<PROGRAMM|ArvisPro>> als Dienst."));
        f.add(fall("Z-09", ZUSAMMENSPIEL, null, e1,
                "Von {{EMAIL|admin@example.org}} an <<HOST|SRV-APP07>> via {{IP|192.0.2.5}}."));
        f.add(fall("Z-10", ZUSAMMENSPIEL, null, e1,
                "Datei {{PFAD|D:\\Apps\\ArvisPro\\logs\\export.log}} bleibt Pfad."));
        f.add(fall("Z-11", ZUSAMMENSPIEL, null, e1,
                "Link {{URL|https://example.org/ArvisPro}} und danach <<PROGRAMM|ArvisPro>>."));
        // ---- ZUSAMMENSPIEL: Admin-Profil B (ArvisPro als Wort des Profils, Praefix svc_ fuer Konten)
        f.add(fall("Z-12", ZUSAMMENSPIEL, "B", l(prog("ArvisPro"), projekt("Tulpenfeld")),
                "{{PROGRAMM|ArvisPro}} und <<PROJEKT|Tulpenfeld>> laufen."));
        f.add(fall("Z-13", ZUSAMMENSPIEL, "B", l(konto("svc_abr_export"), projekt("Tulpenfeld")),
                "Konto {{KONTO|svc_abr_export}} und <<PROJEKT|Tulpenfeld>> laufen."));
        f.add(fall("Z-14", ZUSAMMENSPIEL, "B", l(rolle("Quantenzirkel")),
                "Die Gruppe <<ROLLE|Quantenzirkel>> prueft das."));
        // ---- ZUSAMMENSPIEL: Typkonflikt (AK-36): derselbe Begriff mit anderem Typ im Profil und bei den eigenen
        // Begriffen; der Fund des Profils bleibt, der eigene Begriff entfaellt
        f.add(fall("Z-15", ZUSAMMENSPIEL, "A", l(host("ArvisPro")), "Dienst {{PROGRAMM|ArvisPro}} laeuft"));
        f.add(fall("Z-16", ZUSAMMENSPIEL, "B", l(projekt("ArvisPro"), host("Tulpenfeld")),
                "Dienst {{PROGRAMM|ArvisPro}} und <<HOST|Tulpenfeld>> laufen"));
        return List.copyOf(f);
    }
}
