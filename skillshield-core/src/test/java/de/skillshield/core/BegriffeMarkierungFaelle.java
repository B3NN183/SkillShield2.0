package de.skillshield.core;

import de.skillshield.core.BegriffePruefstand.Ablehnung;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import java.util.ArrayList;
import java.util.List;

/**
 * Faelle zur Markierung (Plan Kapitel 7.3, T-2; Anforderung AK-17, AK-18, AK-47): Text, markierter Bereich und
 * erwartete {@link Ablehnung} oder erwarteter Bereich nach dem Abschneiden des Leerraums (Plan 1.4); dazu die Faelle
 * der Pruefung eines neuen Wortes gegen den Stand ({@link NeuFall}) und die Eingaben mit ungueltigem Bereich
 * ({@link Bereichsfehler}). Ab Abnahme von T-2 eingefroren (Plan, Kapitel 6.2).
 *
 * <p>Der Bereich steht im Quelltext als {@code <<...>>} im Text (die Zeichen {@code <<} und {@code >>} sind nicht
 * Teil des Textes); bei angenommenen Faellen steht der erwartete Bereich nach dem Abschneiden fest, er wird aus dem
 * Kern des Wortes ({@code kern}) im markierten Stueck abgeleitet. Alle Woerter sind erfunden. {@code toString()}
 * nennt keinen Inhalt.
 */
public final class BegriffeMarkierungFaelle {

    /** Ein Markierungsfall; {@code ablehnung == null} heisst angenommen mit dem Bereich {@code erwartet*}. */
    public record Fall(String id, String text, int start, int ende, Ablehnung ablehnung, int erwartetStart,
            int erwartetEnde) {
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }
    }

    /** Ein Fall der Pruefung eines neuen Wortes gegen die gemerkten Woerter. */
    public record NeuFall(String id, List<String> gemerkt, String wort, Ablehnung ablehnung) {
        @Override
        public String toString() {
            return "NeuFall[" + id + "]";
        }
    }

    /** Eine Eingabe, die eine Ausnahme ergeben muss (kein Text, oder ein Bereich ausserhalb des Textes). */
    public record Bereichsfehler(String id, String text, int start, int ende) {
        @Override
        public String toString() {
            return "Bereichsfehler[" + id + "]";
        }
    }

    private static final String NBSP = String.valueOf((char) 0xA0);
    private static final String AE = String.valueOf((char) 0xE4);
    private static final String OE = String.valueOf((char) 0xF6);
    private static final String UE = String.valueOf((char) 0xFC);
    private static final String UE_GROSS = String.valueOf((char) 0xDC);
    private static final String SZ = String.valueOf((char) 0xDF);
    private static final String UEBUNG = UE_GROSS + "bungsraum";
    private static final String DOPPELT_A = Character.toString(0x1D538) + Character.toString(0x1D539);
    private static final String DESERET3 = Character.toString(0x10400) + Character.toString(0x10401)
            + Character.toString(0x10402);
    private static final String DESERET_KLEIN = Character.toString(0x10428);
    private static final String SMILEY = Character.toString(0x1F600);
    private static final String EMSP = String.valueOf((char) 0x2003);
    private static final String COMB = String.valueOf((char) 0x301);
    private static final String HOCH = String.valueOf((char) 0xD83D);
    private static final String TIEF = String.valueOf((char) 0xDE00);
    private static final String NUL = String.valueOf((char) 0);
    private static final String ZWSP = String.valueOf((char) 0x200B);
    private static final String SHY = String.valueOf((char) 0xAD);

    private static final List<Fall> FAELLE = baueFaelle();
    private static final List<NeuFall> NEU = baueNeu();
    private static final List<Bereichsfehler> BEREICHSFEHLER = baueBereichsfehler();

    private BegriffeMarkierungFaelle() {
    }

    public static List<Fall> faelle() {
        return FAELLE;
    }

    public static List<NeuFall> neuFaelle() {
        return NEU;
    }

    public static List<Bereichsfehler> bereichsfehler() {
        return BEREICHSFEHLER;
    }

    // ------------------------------------------------------------------ Bausteine

    private static Fall abgelehnt(String id, String spec, Ablehnung a) {
        int von = spec.indexOf("<<");
        int bis = spec.indexOf(">>", von + 2);
        String text = spec.substring(0, von) + spec.substring(von + 2, bis) + spec.substring(bis + 2);
        return new Fall(id, text, von, bis - 2, a, -1, -1);
    }

    /** Angenommen; der erwartete Bereich ist der Kern im markierten Stueck. */
    private static Fall ok(String id, String spec, String kern) {
        int von = spec.indexOf("<<");
        int bis = spec.indexOf(">>", von + 2);
        String stueck = spec.substring(von + 2, bis);
        String text = spec.substring(0, von) + stueck + spec.substring(bis + 2);
        int k = stueck.indexOf(kern);
        return new Fall(id, text, von, bis - 2, null, von + k, von + k + kern.length());
    }

    private static List<Fall> baueFaelle() {
        List<Fall> f = new ArrayList<>();
        // angenommen: Wort im Text (AK-17, AK-47)
        f.add(ok("M-01", "Der <<ArvisPro>> startet nicht.", "ArvisPro"));
        f.add(ok("M-02", "<<SRV-APP07>> antwortet nicht.", "SRV-APP07"));
        f.add(ok("M-03", "Konto <<svc_abr_export>> ist gesperrt.", "svc_abr_export"));
        f.add(ok("M-04", "Der Begriff ist <<Tulpenfeld>>", "Tulpenfeld"));
        f.add(ok("M-05", "<<Lindwurm>>", "Lindwurm"));
        f.add(ok("M-06", "(<<ProjektOrion>>) wurde gestartet.", "ProjektOrion"));
        f.add(ok("M-07", "Siehe \"<<Quantenzirkel>>\", Seite zwei.", "Quantenzirkel"));
        f.add(ok("M-08", "Zeile eins\n<<ArvisPro>>\nZeile drei", "ArvisPro"));
        f.add(ok("M-09", "Hinweis:\t<<ArvisPro>>\tEnde", "ArvisPro"));
        // Leerraum um die Markierung wird abgeschnitten, der Bereich ist der des Wortes
        f.add(ok("M-10", "Der << ArvisPro >> startet.", "ArvisPro"));
        f.add(ok("M-11", "Der <<ArvisPro >>startet.", "ArvisPro"));
        f.add(ok("M-12", "x\n<<\tSRV-APP07\n>>y", "SRV-APP07"));
        f.add(ok("M-13", "Der <<" + NBSP + "ArvisPro" + NBSP + ">> startet.", "ArvisPro"));
        f.add(ok("M-14", "Der <<" + EMSP + "ArvisPro" + EMSP + ">> startet.", "ArvisPro"));
        // Bindestriche am Rand des Laufs gehoeren nicht zum Wort (Plan 1.4 Schritt 6)
        f.add(ok("M-15", "--<<ArvisPro>>--", "ArvisPro"));
        f.add(ok("M-16", "-<<SRV-APP07>>-", "SRV-APP07"));
        f.add(ok("M-17", "<<ab-c>>", "ab-c"));
        // Laenge in UTF-16-Einheiten: genau drei und genau 128
        f.add(ok("M-18", "<<Qat>> und mehr", "Qat"));
        f.add(ok("M-19", "<<" + "a".repeat(128) + ">>", "a".repeat(128)));
        f.add(ok("M-20", "Wort <<" + "ab".repeat(64) + ">> Ende", "ab".repeat(64)));
        // Ersatzzeichenpaare: zwei Zeichen ausserhalb der Grundebene sind vier Einheiten, also lang genug
        f.add(ok("M-21", "Das <<" + DOPPELT_A + ">> steht hier.", DOPPELT_A));
        f.add(ok("M-22", "Das <<" + DESERET3 + ">> auch.", DESERET3));
        // Umlaute, Ziffern, Unterstrich
        f.add(ok("M-23", "Der <<" + UEBUNG + ">> ist belegt.", UEBUNG));
        f.add(ok("M-24", "Die <<A1B2>> ist frei.", "A1B2"));
        f.add(ok("M-25", "<<a_b>>", "a_b"));
        // Satzzeichen am Rand sind keine Wortzeichen
        f.add(ok("M-26", "Wer ist <<ArvisPro>>?", "ArvisPro"));
        f.add(ok("M-27", "<<ArvisPro>>/SRV-APP07", "ArvisPro"));
        f.add(ok("M-28", "mit <<ArvisPro>>, dann", "ArvisPro"));

        // LEER (Schritt 1)
        f.add(abgelehnt("M-30", "Der <<>> startet.", Ablehnung.LEER));
        f.add(abgelehnt("M-31", "Der <<   >> startet.", Ablehnung.LEER));
        f.add(abgelehnt("M-32", "Der <<\t\n>> startet.", Ablehnung.LEER));
        f.add(abgelehnt("M-33", "Der <<" + NBSP + EMSP + ">> startet.", Ablehnung.LEER));
        // MEHRERE_WOERTER (Schritt 2)
        f.add(abgelehnt("M-34", "Der <<Arvis Pro>> startet.", Ablehnung.MEHRERE_WOERTER));
        f.add(abgelehnt("M-35", "Der <<Arvis\tPro>> startet.", Ablehnung.MEHRERE_WOERTER));
        f.add(abgelehnt("M-36", "Der <<Arvis\nPro>> startet.", Ablehnung.MEHRERE_WOERTER));
        f.add(abgelehnt("M-37", "Der <<Arvis" + NBSP + "Pro>> startet.", Ablehnung.MEHRERE_WOERTER));
        f.add(abgelehnt("M-38", "<<a b>>", Ablehnung.MEHRERE_WOERTER));
        f.add(abgelehnt("M-39", "<<ab, cd>>", Ablehnung.MEHRERE_WOERTER));
        // UNZULAESSIGES_ZEICHEN (Schritt 3)
        f.add(abgelehnt("M-40", "Der <<Arvis.Pro>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-41", "Der <<Arvis/Pro>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-42", "Der <<Arvis@Pro>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-43", "Der <<(ArvisPro)>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-44", "Der <<ArvisPro!>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-45", "Der <<Arvis:Pro>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-46", "Der <<Arvis" + SMILEY + "Pro>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-47", "<<a.>>", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-48", "Der <<SRV#APP>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        // die Markierung trennt ein Ersatzzeichenpaar (vorn: nur die tiefe Haelfte, hinten: nur die hohe Haelfte)
        f.add(abgelehnt("M-U1", "Der " + HOCH + "<<" + TIEF + "abcd>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-U2", "Der <<abcd" + HOCH + ">>" + TIEF + " startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        // einzelnes hohes und einzelnes tiefes Ersatzzeichen im Text
        f.add(abgelehnt("M-U3", "Der <<ab" + HOCH + "cd>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-U4", "Der <<ab" + TIEF + "cd>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        // Steuer- und unsichtbare Zeichen: NUL, Nullbreitenleerzeichen, weiches Trennzeichen
        f.add(abgelehnt("M-U5", "Der <<ab" + NUL + "cd>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-U6", "Der <<ab" + ZWSP + "cd>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        f.add(abgelehnt("M-U7", "Der <<ab" + SHY + "cd>> startet.", Ablehnung.UNZULAESSIGES_ZEICHEN));
        // ZU_KURZ (Schritt 4, Laenge): vor KEIN_BUCHSTABE
        f.add(abgelehnt("M-50", "Der <<ab>> startet.", Ablehnung.ZU_KURZ));
        f.add(abgelehnt("M-51", "Der <<a>> startet.", Ablehnung.ZU_KURZ));
        f.add(abgelehnt("M-52", "Der <<12>> startet.", Ablehnung.ZU_KURZ));
        f.add(abgelehnt("M-53", "Der <<_a>> startet.", Ablehnung.ZU_KURZ));
        f.add(abgelehnt("M-54", "Der <<" + AE + OE + ">> startet.", Ablehnung.ZU_KURZ));
        // ZU_LANG (Schritt 4, Laenge)
        f.add(abgelehnt("M-55", "<<" + "a".repeat(129) + ">>", Ablehnung.ZU_LANG));
        f.add(abgelehnt("M-56", "x <<" + "ab".repeat(100) + ">> y", Ablehnung.ZU_LANG));
        f.add(abgelehnt("M-57", "<<" + "-".repeat(130) + ">>", Ablehnung.ZU_LANG));
        // KEIN_BUCHSTABE (Schritt 5)
        f.add(abgelehnt("M-58", "Nummer <<123>> offen.", Ablehnung.KEIN_BUCHSTABE));
        f.add(abgelehnt("M-59", "Nummer <<48213>> offen.", Ablehnung.KEIN_BUCHSTABE));
        f.add(abgelehnt("M-60", "Nummer <<1-2-3>> offen.", Ablehnung.KEIN_BUCHSTABE));
        f.add(abgelehnt("M-61", "Nummer <<___>> offen.", Ablehnung.KEIN_BUCHSTABE));
        f.add(abgelehnt("M-62", "Nummer <<---->> offen.", Ablehnung.KEIN_BUCHSTABE));
        f.add(abgelehnt("M-63", "Nummer <<2026-12>> offen.", Ablehnung.KEIN_BUCHSTABE));
        // BINDESTRICH_AM_RAND (Schritt 6)
        f.add(abgelehnt("M-64", "Der <<-abc>> startet.", Ablehnung.BINDESTRICH_AM_RAND));
        f.add(abgelehnt("M-65", "Der <<abc->> startet.", Ablehnung.BINDESTRICH_AM_RAND));
        f.add(abgelehnt("M-66", "Der <<--abc>> startet.", Ablehnung.BINDESTRICH_AM_RAND));
        f.add(abgelehnt("M-67", "Der <<-a->> startet.", Ablehnung.BINDESTRICH_AM_RAND));
        f.add(abgelehnt("M-68", "Der <<-ArvisPro->> startet.", Ablehnung.BINDESTRICH_AM_RAND));
        // WORTTEIL (Schritt 7): Markierung ist nur ein Teil des Wortlaufs
        f.add(abgelehnt("M-70", "Der <<Arvis>>Pro startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-71", "Der Arvis<<Pro>> startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-72", "Der Arv<<isP>>ro startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-73", "Der x-<<abc>> startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-74", "Der <<abc>>-x startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-75", "Der _<<abc>> startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-76", "Der <<abc>>_def startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-77", "Der <<abc>>123 startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-78", "Der 12<<abc>> startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-80", "Der <<Cafe>>" + COMB + " startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-81", "Der <<abc>>" + DESERET_KLEIN + " startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-82", "<<Arvis>>Pro", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-83", "Arvis<<Pro>>", Ablehnung.WORTTEIL));
        // Leerraum um einen Wortteil: der abgeschnittene Bereich zaehlt
        f.add(abgelehnt("M-84", "Der << Arvis>>Pro startet.", Ablehnung.WORTTEIL));
        f.add(abgelehnt("M-85", "Der Arvis<<Pro >> startet.", Ablehnung.WORTTEIL));
        return List.copyOf(f);
    }

    private static List<NeuFall> baueNeu() {
        List<NeuFall> f = new ArrayList<>();
        List<String> drei = List.of("ArvisPro", "SRV-APP07", "svc_abr_export");
        List<String> voll = new ArrayList<>();
        for (EigeneBegriffeTestdaten.Eintrag e : EigeneBegriffeTestdaten.satz500OhneTicketwoerter()) {
            voll.add(e.wort());
        }
        List<String> fast = List.copyOf(voll.subList(0, 499));
        f.add(new NeuFall("N-01", List.of(), "ArvisPro", null));
        f.add(new NeuFall("N-02", drei, "Tulpenfeld", null));
        f.add(new NeuFall("N-03", drei, "ArvisPro", Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-04", drei, "arvispro", Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-05", drei, "ARVISPRO", Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-06", drei, "Srv-App07", Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-07", List.of(UEBUNG), UE + "bungsraum", Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-08", List.of(UEBUNG), UE_GROSS + "BUNGSRAUM", Ablehnung.BEREITS_GEMERKT));
        // ss und Eszett sind verschieden (Faltung je Codepoint, nicht je Zeichenfolge)
        f.add(new NeuFall("N-09", List.of("Strasse"), "Stra" + SZ + "e", null));
        f.add(new NeuFall("N-10", List.of("Stra" + SZ + "enwacht"), "STRA" + SZ + "ENWACHT",
                Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-11", drei, "ArvisPro2", null));
        f.add(new NeuFall("N-12", drei, "ArvisPr", null));
        // Grenze: 499 gemerkt sind noch Platz, 500 nicht; schon gemerkt geht vor Grenze erreicht
        f.add(new NeuFall("N-13", fast, "Tulpenfeld", null));
        f.add(new NeuFall("N-14", voll, "Tulpenfeld", Ablehnung.GRENZE_ERREICHT));
        f.add(new NeuFall("N-15", voll, voll.get(0), Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-16", voll, voll.get(499).toUpperCase(java.util.Locale.ROOT),
                Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-17", fast, voll.get(10).toLowerCase(java.util.Locale.ROOT), Ablehnung.BEREITS_GEMERKT));
        f.add(new NeuFall("N-18", voll, "Quantenzirkel", Ablehnung.GRENZE_ERREICHT));
        return List.copyOf(f);
    }

    private static List<Bereichsfehler> baueBereichsfehler() {
        List<Bereichsfehler> f = new ArrayList<>();
        f.add(new Bereichsfehler("B-01", null, 0, 0));
        f.add(new Bereichsfehler("B-02", null, 0, 3));
        f.add(new Bereichsfehler("B-03", "Der ArvisPro startet.", -1, 3));
        f.add(new Bereichsfehler("B-04", "Der ArvisPro startet.", 0, 22));
        f.add(new Bereichsfehler("B-05", "Der ArvisPro startet.", 4, 3));
        f.add(new Bereichsfehler("B-06", "Der ArvisPro startet.", 25, 30));
        f.add(new Bereichsfehler("B-07", "Der ArvisPro startet.", -5, -1));
        f.add(new Bereichsfehler("B-08", "", 0, 1));
        f.add(new Bereichsfehler("B-09", "", 1, 0));
        f.add(new Bereichsfehler("B-10", "Der ArvisPro startet.", 0, Integer.MAX_VALUE));
        f.add(new Bereichsfehler("B-11", "Der ArvisPro startet.", Integer.MIN_VALUE, 3));
        f.add(new Bereichsfehler("B-12", "Der ArvisPro startet.", 21, 22));
        return List.copyOf(f);
    }
}
