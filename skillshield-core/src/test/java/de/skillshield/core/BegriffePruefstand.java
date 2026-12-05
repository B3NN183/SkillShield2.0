package de.skillshield.core;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.profil.EigeneBegriffeBruecke;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Art;
import de.skillshield.core.profil.EigeneBegriffeTestdaten.Eintrag;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import de.skillshield.core.reidentify.Reidentifier;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.Recognizer;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Pruefstand des Features eigene-begriffe (Plan Kapitel 7.3, T-2; Anforderung AK-7 bis AK-9, AK-17, AK-18, AK-26,
 * AK-43 bis AK-46, AK-51): die unabhaengige Referenz, die Pruefschnittstellen fuer das spaetere Produkt und die
 * Pruefregeln, die gegen Referenz und Produkt gleich laufen. Die Klasse steht vor jeder Produktlogik und ist ab
 * Abnahme von T-2 eingefroren (Plan, Kapitel 6.2); danach erlaubt sind nur das Belegen von {@code ECHT_*} und
 * {@code BegriffePruefstandTest.AKTIVE_KATEGORIEN}.
 *
 * <p><b>Unabhaengigkeit.</b> Die {@link Referenz} ist eine langsame, einfache zweite Umsetzung der Regeln aus Plan 1.3
 * bis 1.5 (eigene Wortzerlegung mit {@code Character.isLetter/isDigit}, {@code _}, {@code -} und kombinierenden
 * Zeichen, Bindestrich-Raender, Faltung je Codepoint, eigene Kanonik-Schreibweise als Textbaustein, eigene
 * Lueckenregel). Sie benutzt nichts aus {@code EigeneBegriffe}, {@code ProfilErkenner}, {@code ProfilZeichen} und
 * kein Ergebnis des Produkts; {@code BegriffeReferenzUnabhaengigkeitTest} belegt das am Quelltext. Zum Vergleich
 * dient sie nur an zwei Stellen als Quelle des Bestands: {@link #REFERENZ} nimmt fuer die Funde frueherer Stufen
 * den Bestandsscanner ({@code TextScanner.standard()}, gegebenenfalls mit dem Admin-Profil), der selbst nicht
 * Gegenstand dieses Features ist.
 *
 * <p><b>Pruefschnittstellen.</b> Die Pruefregeln laufen gegen {@link ScanFabrik} (Bytes eines Admin-Profils oder
 * {@code null} und Bytes eines Eintrags auf die Scanfunktion), {@link InhaltsPruefer} (Bytes auf den Grund),
 * {@link MarkierungsPruefer} und {@link NeuPruefer}. {@link #ECHT}, {@link #ECHT_INHALT}, {@link #ECHT_MARKIERUNG}
 * und {@link #ECHT_NEU} sind in T-2 {@code null} (es gibt kein Produkt); T-3 belegt sie. Meldungen des Pruefstands
 * nennen nur Fall-IDs, Kategorien, Indizes und Zahlen, nie ein Wort, einen Satz oder einen Inhalt.
 *
 * <p><b>Hinweis fuer T-3.</b> {@link #ECHT_INHALT} (und die anderen {@code ECHT_*}) darf nur ueber eine Bruecken-
 * klasse im Testpaket {@code de.skillshield.core.profil} belegt werden, die das paketprivate Produkt aufruft; dieser
 * Pruefstand importiert nichts aus dem Produkt (Importverbot, belegt von {@code BegriffeReferenzUnabhaengigkeitTest}).
 *
 * <p><b>Abnahmekriterium.</b> In T-6 ist kein {@code produkt_*}-Test der Pruefstands-Testklassen uebersprungen und
 * jede Kategorie in {@code BegriffePruefstandTest.AKTIVE_KATEGORIEN} aktiv.
 */
public final class BegriffePruefstand {

    /** Die Quelle der Funde aus eigenen Begriffen. */
    public static final String QUELLE = EigeneBegriffeTestdaten.QUELLE;
    /** Konfidenz der Stufe sicher. */
    public static final double SICHER = 0.95;
    /** Hoechste Zahl von Begriffen (Anforderung D-11). */
    public static final int MAX_BEGRIFFE = 500;
    /** Laenge eines Begriffs in UTF-16-Einheiten (Plan P-7). */
    public static final int MIN_ZEICHEN = 3;
    public static final int MAX_ZEICHEN = 128;
    /** Hoechste Laenge eines Wortlaufs, den der Erkenner liest (Plan 1.4 Schritt 7). */
    public static final int MAX_WORT = 256;
    /** Groesse, die ein Eintrag nicht ueberschreiten darf (256 KiB, Nachtrag zu T-1 Punkt 4). */
    public static final int MAX_BYTES = 262_144;

    /** Die Gruende, aus denen ein Inhalt abgelehnt wird; Namen wie {@code EigeneBegriffe.Grund} (Plan 1.3). */
    public enum Grund { GUELTIG, PROFILPRUEFUNG, FORM, BEGRIFF, ANZAHL, DOPPELT, KANONIK }

    /** Die Ablehnungen einer Markierung; Namen wie {@code EigeneBegriffe.Ablehnung} (Plan 1.4). */
    public enum Ablehnung {
        LEER, MEHRERE_WOERTER, UNZULAESSIGES_ZEICHEN, ZU_KURZ, ZU_LANG, KEIN_BUCHSTABE, BINDESTRICH_AM_RAND,
        WORTTEIL, BEREITS_GEMERKT, GRENZE_ERREICHT
    }

    /** Ergebnis der Markierungspruefung: Bereich nach dem Kuerzen des Leerraums und Ablehnung ({@code null} = ok). */
    public record Markierung(int start, int ende, Ablehnung ablehnung) {
        @Override
        public String toString() {
            return "Markierung[" + start + "," + ende + "," + ablehnung + "]";
        }
    }

    /** Fabrik: Bytes eines Admin-Profils (oder {@code null}) und eines Eintrags auf die Scanfunktion. */
    public interface ScanFabrik {
        Function<String, List<Finding>> bauen(byte[] adminProfil, byte[] begriffe);
    }

    /** Liefert zu den Bytes eines Eintrags den Namen des {@link Grund} ({@code GUELTIG}, wenn er besteht). */
    public interface InhaltsPruefer {
        String grund(byte[] inhalt);
    }

    /** Prueft eine Markierung (Plan 1.4); wirft {@code NullPointerException("text")} oder {@code IndexOutOfBounds}. */
    public interface MarkierungsPruefer {
        Markierung pruefe(String text, int start, int ende);
    }

    /** Prueft ein Wort gegen die gemerkten Woerter und die Grenze ({@code null} = ok, sonst der Name). */
    public interface NeuPruefer {
        String pruefe(List<String> gemerkt, String wort);
    }

    /** Der echte Erkenner (ab T-3): Scanfunktion aus Standard, Admin-Profil und eigenen Begriffen. */
    public static final ScanFabrik ECHT = EigeneBegriffeBruecke.scanFabrik();
    /** Die echte Inhaltspruefung (ab T-3). */
    public static final InhaltsPruefer ECHT_INHALT = EigeneBegriffeBruecke.inhaltsPruefer();
    /** Die echte Markierungspruefung (ab T-3). */
    public static final MarkierungsPruefer ECHT_MARKIERUNG = EigeneBegriffeBruecke.markierungsPruefer();
    /** Die echte Pruefung eines neuen Wortes (ab T-3). */
    public static final NeuPruefer ECHT_NEU = EigeneBegriffeBruecke.neuPruefer();

    /** Die Referenz als Scanfabrik: Bestandsscan (mit Admin-Profil) plus Kandidaten der Referenz in den Luecken. */
    public static final ScanFabrik REFERENZ = (adminProfil, begriffe) -> {
        TextScanner standard = TextScanner.standard();
        Function<String, List<Finding>> alt = standard::scan;
        if (adminProfil != null) {
            Recognizer profil = ProfilLeser.lesen(adminProfil, "ab".repeat(32)).erkenner();
            alt = new ProfilScanner(standard, profil)::scan;
        }
        Referenz referenz = Referenz.aus(begriffe);
        if (referenz == null || referenz.leer()) {
            Function<String, List<Finding>> ohne = alt;
            return text -> {
                if (text == null) {
                    throw new NullPointerException("text");
                }
                return ohne.apply(text);
            };
        }
        Function<String, List<Finding>> basis = alt;
        return text -> {
            if (text == null) {
                throw new NullPointerException("text");
            }
            return Referenz.mitBestand(text, basis.apply(text), referenz.kandidaten(text));
        };
    };

    /** Die Referenz als Inhaltspruefer. */
    public static final InhaltsPruefer REFERENZ_INHALT = inhalt -> Referenz.grund(inhalt).name();
    /** Die Referenz als Markierungspruefer. */
    public static final MarkierungsPruefer REFERENZ_MARKIERUNG = Referenz::pruefeMarkierung;
    /** Die Referenz als Pruefer eines neuen Wortes. */
    public static final NeuPruefer REFERENZ_NEU = (gemerkt, wort) -> {
        Ablehnung a = Referenz.pruefeNeu(gemerkt, wort);
        return a == null ? null : a.name();
    };

    private static final String RESSOURCE = "/de/skillshield/core/begriffe/";
    private static final String KATEGORIE_PRAEFIX = "# Kategorie: ";

    private BegriffePruefstand() {
    }

    // ------------------------------------------------------------------ Ressourcen

    /** Der Text einer Ressource unter {@code de/skillshield/core/begriffe/}: strikt UTF-8, ohne BOM, LF. */
    public static String ressource(String name) {
        return ressourcePfad(RESSOURCE + name);
    }

    /** Der Text einer Ressource mit vollem Pfad (zum Beispiel einer Datei der Vorgaenger): strikt UTF-8, ohne BOM. */
    public static String ressourcePfad(String pfad) {
        byte[] bytes;
        try (InputStream in = BegriffePruefstand.class.getResourceAsStream(pfad)) {
            if (in == null) {
                throw new IllegalStateException("Ressource fehlt: " + pfad);
            }
            bytes = in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Ressource nicht lesbar: " + pfad);
        }
        return SynthetischeGeheimnisse.dekodiere(bytes, pfad);
    }

    /** Die Saetze des Negativkorpus je Kategorie in Dateireihenfolge ({@code \n} und {@code \t} aufgeloest). */
    public static Map<String, List<String>> negativkorpus() {
        Map<String, List<String>> kategorien = new LinkedHashMap<>();
        String aktuell = null;
        for (String zeile : ressource("begriffe-negativkorpus.txt").split("\n", -1)) {
            if (zeile.isEmpty()) {
                continue;
            }
            if (zeile.charAt(0) == '#') {
                if (zeile.startsWith(KATEGORIE_PRAEFIX)) {
                    aktuell = zeile.substring(KATEGORIE_PRAEFIX.length());
                    kategorien.put(aktuell, new ArrayList<>());
                }
                continue;
            }
            if (aktuell == null) {
                throw new IllegalStateException("Satz vor der ersten Kategoriezeile");
            }
            kategorien.get(aktuell).add(zeile.replace("\\n", "\n").replace("\\t", "\t"));
        }
        return kategorien;
    }

    /** Alle Saetze des Negativkorpus in Dateireihenfolge. */
    public static List<String> negativSaetze() {
        List<String> alle = new ArrayList<>();
        negativkorpus().values().forEach(alle::addAll);
        return alle;
    }

    /** Die Bytes von Profil A oder B (Testressourcen des Admin-Profils). */
    public static byte[] adminProfil(String name) {
        return switch (name) {
            case "A" -> ProfilPruefstand.bytes("profil-a.txt");
            case "B" -> ProfilPruefstand.bytes("profil-b.txt");
            default -> throw new IllegalArgumentException("Profil");
        };
    }

    /** Zahl der Funde mit der Quelle {@code eigener-begriff}. */
    public static int eigeneFunde(List<Finding> funde) {
        int n = 0;
        for (Finding f : funde) {
            if (QUELLE.equals(f.source())) {
                n++;
            }
        }
        return n;
    }

    /** Die Funde mit der Quelle {@code eigener-begriff}. */
    public static List<Finding> eigene(List<Finding> funde) {
        List<Finding> liste = new ArrayList<>();
        for (Finding f : funde) {
            if (QUELLE.equals(f.source())) {
                liste.add(f);
            }
        }
        return liste;
    }

    // ------------------------------------------------------------------ Pruefregeln (gegen Referenz und Produkt)

    /** Meldungen {@code Kategorie, Index} fuer jeden Korpussatz mit einem eigenen Fund (erwartet: keine). */
    public static List<String> korpusTreffer(ScanFabrik fabrik, byte[] begriffe) {
        Function<String, List<Finding>> scan = fabrik.bauen(null, begriffe);
        List<String> meldungen = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : negativkorpus().entrySet()) {
            for (int i = 0; i < e.getValue().size(); i++) {
                if (eigeneFunde(scan.apply(e.getValue().get(i))) > 0) {
                    meldungen.add(e.getKey() + ", Index " + i);
                }
            }
        }
        return meldungen;
    }

    /** Meldungen {@code Index i} fuer jeden Text mit einem eigenen Fund (erwartet: keine). */
    public static List<String> trefferIn(Function<String, List<Finding>> scan, List<String> texte) {
        List<String> meldungen = new ArrayList<>();
        for (int i = 0; i < texte.size(); i++) {
            if (eigeneFunde(scan.apply(texte.get(i))) > 0) {
                meldungen.add("Index " + i);
            }
        }
        return meldungen;
    }

    /** Fall-IDs des Positivkorpus (aktive Kategorien), deren Fundliste nicht genau der erwarteten entspricht. */
    public static List<String> positivAbweichungen(ScanFabrik fabrik, Set<String> kategorien) {
        List<String> abweichungen = new ArrayList<>();
        for (BegriffePositivKorpus.Fall f : BegriffePositivKorpus.faelle()) {
            if (!kategorien.contains(f.kategorie())) {
                continue;
            }
            byte[] profil = f.profil() == null ? null : adminProfil(f.profil());
            List<Finding> ist = fabrik.bauen(profil, EigeneBegriffeTestdaten.inhalt(f.begriffe())).apply(f.text());
            if (!ist.equals(f.funde())) {
                abweichungen.add(f.id());
            }
        }
        return abweichungen;
    }

    /**
     * Indizes der Faelle des Positiv-Generators (Lauf), in denen die Scanfunktion nicht genau einen Fund ueber das
     * Wort liefert (Typ, Bereich, Quelle eigener-begriff, Konfidenz 0,95). Je Gruppe zu 500 wird ein Eintrag
     * gebaut.
     */
    public static List<String> generatorAbweichungen(ScanFabrik fabrik, BegriffePositivGenerator.Lauf lauf) {
        List<String> abweichungen = new ArrayList<>();
        List<BegriffePositivGenerator.Fall> faelle = lauf.faelle();
        for (int g = 0; g * BegriffePositivGenerator.GRUPPE < faelle.size(); g++) {
            Function<String, List<Finding>> scan = fabrik.bauen(null, lauf.gruppenInhalt(g));
            int von = g * BegriffePositivGenerator.GRUPPE;
            int bis = Math.min(faelle.size(), von + BegriffePositivGenerator.GRUPPE);
            for (int i = von; i < bis; i++) {
                BegriffePositivGenerator.Fall f = faelle.get(i);
                List<Finding> ist = scan.apply(f.text());
                if (!ist.equals(List.of(f.erwartet()))) {
                    abweichungen.add("Index " + i);
                }
            }
        }
        return abweichungen;
    }

    /** Fall-IDs des Katalogs, deren Grund nicht der erwartete ist ({@code GUELTIG} oder einer aus {@code gemeint}). */
    public static List<String> inhaltAbweichungen(InhaltsPruefer pruefer) {
        List<String> abweichungen = new ArrayList<>();
        for (BegriffeInhaltFaelle.Fall f : BegriffeInhaltFaelle.faelle()) {
            String ist = pruefer.grund(f.inhalt());
            boolean ok = f.gueltig() ? Grund.GUELTIG.name().equals(ist) : f.gemeint().stream()
                    .anyMatch(g -> g.name().equals(ist));
            if (!ok) {
                abweichungen.add(f.id());
            }
        }
        return abweichungen;
    }

    /** Fall-IDs der Markierungsfaelle, deren Ergebnis nicht das erwartete ist. */
    public static List<String> markierungAbweichungen(MarkierungsPruefer pruefer) {
        List<String> abweichungen = new ArrayList<>();
        for (BegriffeMarkierungFaelle.Fall f : BegriffeMarkierungFaelle.faelle()) {
            Markierung m;
            try {
                m = pruefer.pruefe(f.text(), f.start(), f.ende());
            } catch (RuntimeException e) {
                abweichungen.add(f.id());
                continue;
            }
            boolean ok = f.ablehnung() == null
                    ? m.ablehnung() == null && m.start() == f.erwartetStart() && m.ende() == f.erwartetEnde()
                    : m.ablehnung() == f.ablehnung();
            if (!ok) {
                abweichungen.add(f.id());
            }
        }
        return abweichungen;
    }

    /** Fall-IDs der Neu-Faelle (gemerkte Woerter, neues Wort), deren Ablehnung nicht die erwartete ist. */
    public static List<String> neuAbweichungen(NeuPruefer pruefer) {
        List<String> abweichungen = new ArrayList<>();
        for (BegriffeMarkierungFaelle.NeuFall f : BegriffeMarkierungFaelle.neuFaelle()) {
            String ist = pruefer.pruefe(f.gemerkt(), f.wort());
            String soll = f.ablehnung() == null ? null : f.ablehnung().name();
            if (soll == null ? ist != null : !soll.equals(ist)) {
                abweichungen.add(f.id());
            }
        }
        return abweichungen;
    }

    /** Fall-IDs, in denen ein ungueltiger Bereich oder ein {@code null}-Text nicht die erwartete Ausnahme ergibt. */
    public static List<String> bereichsfehlerAbweichungen(MarkierungsPruefer pruefer) {
        List<String> abweichungen = new ArrayList<>();
        for (BegriffeMarkierungFaelle.Bereichsfehler f : BegriffeMarkierungFaelle.bereichsfehler()) {
            try {
                pruefer.pruefe(f.text(), f.start(), f.ende());
                abweichungen.add(f.id());
            } catch (NullPointerException e) {
                if (f.text() != null || !"text".equals(e.getMessage())) {
                    abweichungen.add(f.id());
                }
            } catch (IndexOutOfBoundsException e) {
                if (f.text() == null || !zahlenUndKeinText(e.getMessage())) {
                    abweichungen.add(f.id());
                }
            } catch (RuntimeException e) {
                abweichungen.add(f.id());
            }
        }
        return abweichungen;
    }

    /**
     * Meldungen fuer jede Scanfunktion (ohne und mit Admin-Profil, mit Begriffen), die bei {@code null} nicht
     * {@code NullPointerException} mit der Meldung {@code text} wirft (AK-31).
     */
    public static List<String> nullAbweichungen(ScanFabrik fabrik) {
        List<String> abweichungen = new ArrayList<>();
        byte[][] profile = {null, adminProfil("A")};
        for (int i = 0; i < profile.length; i++) {
            Function<String, List<Finding>> scan = fabrik.bauen(profile[i], EigeneBegriffeTestdaten.e1());
            try {
                scan.apply(null);
                abweichungen.add("Profil " + i + ": keine Ausnahme");
            } catch (NullPointerException e) {
                if (!"text".equals(e.getMessage())) {
                    abweichungen.add("Profil " + i + ": falsche Meldung");
                }
            } catch (RuntimeException e) {
                abweichungen.add("Profil " + i + ": falsche Ausnahme");
            }
        }
        return abweichungen;
    }

    /**
     * Roundtrip und Strukturerhalt (AK-28, AK-29) ueber den Positivkorpus: Die Pseudonymisierung der Funde der
     * Scanfunktion und die Rueckuebersetzung ergeben den Text zeichengleich; jeder erwartete eigene Fund steht als
     * Platzhalter seines Typs im pseudonymisierten Text; Text vor dem ersten und hinter dem letzten Fund bleibt
     * gleich. Ergebnis: Fall-IDs der Abweichungen.
     */
    public static List<String> roundtripPositivAbweichungen(ScanFabrik fabrik, Set<String> kategorien) {
        List<String> abweichungen = new ArrayList<>();
        for (BegriffePositivKorpus.Fall f : BegriffePositivKorpus.faelle()) {
            if (!kategorien.contains(f.kategorie())) {
                continue;
            }
            byte[] profil = f.profil() == null ? null : adminProfil(f.profil());
            List<Finding> ist = fabrik.bauen(profil, EigeneBegriffeTestdaten.inhalt(f.begriffe())).apply(f.text());
            if (!roundtripOk(f.text(), ist, f.eigene())) {
                abweichungen.add(f.id());
            }
        }
        return abweichungen;
    }

    /** Roundtrip und Strukturerhalt fuer die ersten {@code anzahl} Faelle des Positiv-Generators. */
    public static List<String> roundtripGeneratorAbweichungen(ScanFabrik fabrik,
            BegriffePositivGenerator.Lauf lauf, int anzahl) {
        List<String> abweichungen = new ArrayList<>();
        List<BegriffePositivGenerator.Fall> faelle = lauf.faelle();
        int ende = Math.min(anzahl, faelle.size());
        for (int g = 0; g * BegriffePositivGenerator.GRUPPE < ende; g++) {
            Function<String, List<Finding>> scan = fabrik.bauen(null, lauf.gruppenInhalt(g));
            int von = g * BegriffePositivGenerator.GRUPPE;
            int bis = Math.min(ende, von + BegriffePositivGenerator.GRUPPE);
            for (int i = von; i < bis; i++) {
                BegriffePositivGenerator.Fall f = faelle.get(i);
                if (!roundtripOk(f.text(), scan.apply(f.text()), List.of(f.erwartet()))) {
                    abweichungen.add("Index " + i);
                }
            }
        }
        return abweichungen;
    }

    private static boolean roundtripOk(String text, List<Finding> funde, List<Finding> erwarteteEigene) {
        PseudonymizationResult p = new Pseudonymizer().pseudonymize(text, funde);
        if (!text.equals(new Reidentifier().restore(p.text(), p.mapping()).text())) {
            return false;
        }
        for (Finding e : erwarteteEigene) {
            if (!p.text().contains("[[" + e.type().name() + "_")) {
                return false;
            }
        }
        if (funde.isEmpty()) {
            return text.equals(p.text());
        }
        Finding erster = funde.get(0);
        Finding letzter = funde.get(funde.size() - 1);
        return p.text().startsWith(text.substring(0, erster.start()))
                && p.text().endsWith(text.substring(letzter.end()));
    }

    /** Ob eine Ausnahmemeldung nur aus Zahlen, Trennzeichen und festen Woertern besteht (kein Textinhalt). */
    private static boolean zahlenUndKeinText(String meldung) {
        return meldung != null && meldung.length() <= 100 && meldung.codePoints().allMatch(
                cp -> (cp >= 'a' && cp <= 'z') || (cp >= '0' && cp <= '9') || cp == ' ' || cp == ',' || cp == '='
                        || cp == '-' || cp == ':' || cp == '[' || cp == ']' || cp == '(' || cp == ')'
                        || cp == '.' || cp == '_');
    }

    // ------------------------------------------------------------------ Siegel

    /** SHA-256 ueber die Texte, getrennt durch das Zeichen mit dem Wert 1 (kein Text enthaelt es). */
    public static String sha256Ueber(List<String> texte) {
        return ProfilPruefstand.sha256Ueber(texte);
    }

    /** SHA-256 ueber einen Text. */
    public static String sha256(String text) {
        return ProfilPruefstand.sha256(text);
    }

    /** SHA-256 ueber Bytefolgen, getrennt durch eine Laengenangabe (so verschmelzen zwei Folgen nie). */
    public static String sha256Bytes(List<byte[]> folgen) {
        List<String> texte = new ArrayList<>();
        for (byte[] b : folgen) {
            texte.add(b.length + ":" + new String(b, StandardCharsets.ISO_8859_1));
        }
        return sha256Ueber(texte);
    }

    /** Setzt Gruppen zu einem Hexwert zusammen (Quelltext ohne Ziffernfolgen ab neun Stellen). */
    public static String hex(String... gruppen) {
        return String.join("", gruppen);
    }

    // ================================================================== Referenz

    /**
     * Die unabhaengige Referenz: Inhaltspruefung (mit Kanonik), Markierungsregel, Erkenner-Kandidaten und
     * Lueckenregel. Jede Regel ist die direkteste Umsetzung des Plans und auf Verstaendlichkeit gebaut, nicht auf
     * Geschwindigkeit.
     */
    public static final class Referenz {

        private static final Set<String> EINGEBAUTE_TYPEN = Set.of("PFAD", "EMAIL", "IP", "URL", "IK", "LANR", "KVNR",
                "BSNR", "PASSWORT", "TOKEN", "TEXT");
        private static final String NAME = "Eigene Begriffe";

        private final Map<String, Eintrag> index;

        private Referenz(Map<String, Eintrag> index) {
            this.index = index;
        }

        /** Die Referenz zu einem gueltigen Eintrag; {@code null}, wenn der Eintrag nicht besteht. */
        public static Referenz aus(byte[] inhalt) {
            List<Eintrag> eintraege = lesen(inhalt);
            return eintraege == null ? null : von(eintraege);
        }

        /** Die Referenz zu Eintraegen (ohne Pruefung des Inhalts). */
        public static Referenz von(List<Eintrag> eintraege) {
            Map<String, Eintrag> index = new HashMap<>();
            for (Eintrag e : eintraege) {
                index.put(falte(e.wort()), e);
            }
            return new Referenz(index);
        }

        public boolean leer() {
            return index.isEmpty();
        }

        // ---------------------------------------------------------- Zeichenklassen

        /** Wortzeichen: Buchstabe, Ziffer, {@code _}, {@code -}, kombinierende Zeichen. */
        public static boolean wortzeichen(int cp) {
            if (Character.isLetter(cp) || Character.isDigit(cp) || cp == '_' || cp == '-') {
                return true;
            }
            int t = Character.getType(cp);
            return t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK
                    || t == Character.ENCLOSING_MARK;
        }

        /** Faltung nach {@code egal}: je Codepoint {@code Character.toLowerCase(int)}. */
        public static String falte(String s) {
            StringBuilder b = new StringBuilder(s.length());
            s.codePoints().forEach(cp -> b.appendCodePoint(Character.toLowerCase(cp)));
            return b.toString();
        }

        private static boolean leerraum(int cp) {
            return Character.isWhitespace(cp) || Character.isSpaceChar(cp);
        }

        // ---------------------------------------------------------- Erkenner

        /** Die Woerter eines Textes als {start, ende}: Laeufe aus Wortzeichen, Bindestriche am Rand abgeschnitten. */
        public static List<int[]> woerter(String text) {
            List<int[]> liste = new ArrayList<>();
            int i = 0;
            int n = text.length();
            while (i < n) {
                int cp = text.codePointAt(i);
                if (!wortzeichen(cp)) {
                    i += Character.charCount(cp);
                    continue;
                }
                int von = i;
                while (i < n && wortzeichen(text.codePointAt(i))) {
                    i += Character.charCount(text.codePointAt(i));
                }
                int ws = von;
                int we = i;
                while (ws < we && text.charAt(ws) == '-') {
                    ws++;
                }
                while (we > ws && text.charAt(we - 1) == '-') {
                    we--;
                }
                if (ws < we) {
                    liste.add(new int[] {ws, we});
                }
            }
            return liste;
        }

        /** Die Kandidaten (Funde ohne Ruecksicht auf fruehere Stufen): ganze Woerter, Schreibweise egal. */
        public List<Finding> kandidaten(String text) {
            if (text == null) {
                throw new NullPointerException("text");
            }
            List<Finding> liste = new ArrayList<>();
            for (int[] w : woerter(text)) {
                if (w[1] - w[0] > MAX_WORT) {
                    continue;
                }
                String wort = text.substring(w[0], w[1]);
                Eintrag e = index.get(falte(wort));
                if (e != null) {
                    liste.add(new Finding(new FindingType(e.art().typ()), wort, w[0], w[1], SICHER, QUELLE));
                }
            }
            return liste;
        }

        // ---------------------------------------------------------- Luecken

        /**
         * Die Lueckenregel (Plan 1.2): jeder frueherer Fund bleibt feldgleich; von jedem Kandidaten bleiben die
         * Stuecke ausserhalb aller fruehren Funde, ungekuerzt, mit Typ, Konfidenz und Quelle des Kandidaten; liegt
         * er ganz in einem fruehren Fund, entfaellt er. Ergebnis aufsteigend nach Beginn.
         */
        public static List<Finding> mitBestand(String text, List<Finding> alt, List<Finding> kandidaten) {
            List<Finding> sortiert = new ArrayList<>(alt);
            sortiert.sort((a, b) -> Integer.compare(a.start(), b.start()));
            List<Finding> ergebnis = new ArrayList<>(alt);
            for (Finding k : kandidaten) {
                int cursor = k.start();
                for (Finding a : sortiert) {
                    if (a.end() <= k.start() || a.start() >= k.end()) {
                        continue;
                    }
                    if (a.start() > cursor) {
                        ergebnis.add(stueck(text, k, cursor, a.start()));
                    }
                    cursor = Math.max(cursor, a.end());
                }
                if (cursor < k.end()) {
                    ergebnis.add(stueck(text, k, cursor, k.end()));
                }
            }
            ergebnis.sort((a, b) -> Integer.compare(a.start(), b.start()));
            return ergebnis;
        }

        private static Finding stueck(String text, Finding k, int von, int bis) {
            return new Finding(k.type(), text.substring(von, bis), von, bis, k.confidence(), k.source());
        }

        // ---------------------------------------------------------- Markierung

        /** Die Begriffsregel (Plan 1.4, ohne die Lage im Text): Zeichen, Laenge, Buchstabe, Bindestrich-Rand. */
        public static boolean begriffGueltig(String w) {
            if (w.length() < MIN_ZEICHEN || w.length() > MAX_ZEICHEN) {
                return false;
            }
            boolean buchstabe = false;
            for (int i = 0; i < w.length();) {
                int cp = w.codePointAt(i);
                if (!wortzeichen(cp)) {
                    return false;
                }
                buchstabe |= Character.isLetter(cp);
                i += Character.charCount(cp);
            }
            return buchstabe && w.charAt(0) != '-' && w.charAt(w.length() - 1) != '-';
        }

        /** Plan 1.4: die sieben Schritte, in dieser Reihenfolge. */
        public static Markierung pruefeMarkierung(String text, int start, int ende) {
            if (text == null) {
                throw new NullPointerException("text");
            }
            if (start < 0 || ende > text.length() || start > ende) {
                throw new IndexOutOfBoundsException("start=" + start + ", ende=" + ende + ", laenge="
                        + text.length());
            }
            String m = text.substring(start, ende);
            int links = 0;
            int rechts = m.length();
            while (links < rechts && leerraum(m.codePointAt(links))) {
                links += Character.charCount(m.codePointAt(links));
            }
            while (rechts > links && leerraum(m.codePointBefore(rechts))) {
                rechts -= Character.charCount(m.codePointBefore(rechts));
            }
            int s = start + links;
            int e = start + rechts;
            m = m.substring(links, rechts);
            if (m.isEmpty()) {
                return new Markierung(s, e, Ablehnung.LEER);
            }
            if (m.codePoints().anyMatch(BegriffePruefstand.Referenz::leerraum)) {
                return new Markierung(s, e, Ablehnung.MEHRERE_WOERTER);
            }
            if (m.codePoints().anyMatch(cp -> !wortzeichen(cp))) {
                return new Markierung(s, e, Ablehnung.UNZULAESSIGES_ZEICHEN);
            }
            if (m.length() < MIN_ZEICHEN) {
                return new Markierung(s, e, Ablehnung.ZU_KURZ);
            }
            if (m.length() > MAX_ZEICHEN) {
                return new Markierung(s, e, Ablehnung.ZU_LANG);
            }
            if (m.codePoints().noneMatch(Character::isLetter)) {
                return new Markierung(s, e, Ablehnung.KEIN_BUCHSTABE);
            }
            if (m.charAt(0) == '-' || m.charAt(m.length() - 1) == '-') {
                return new Markierung(s, e, Ablehnung.BINDESTRICH_AM_RAND);
            }
            // ganzes Wort im Sinn des Erkenners: der Lauf aus Wortzeichen um die Markierung, Raender ohne -
            int l = s;
            while (l > 0 && wortzeichen(text.codePointBefore(l))) {
                l -= Character.charCount(text.codePointBefore(l));
            }
            int r = e;
            while (r < text.length() && wortzeichen(text.codePointAt(r))) {
                r += Character.charCount(text.codePointAt(r));
            }
            while (l < r && text.charAt(l) == '-') {
                l++;
            }
            while (r > l && text.charAt(r - 1) == '-') {
                r--;
            }
            if (l != s || r != e || r - l > MAX_WORT) {
                return new Markierung(s, e, Ablehnung.WORTTEIL);
            }
            return new Markierung(s, e, null);
        }

        /** Gegen den Stand: schon gemerkt (gefaltet, jede Art) vor Grenze erreicht ({@code null} = ok). */
        public static Ablehnung pruefeNeu(List<String> gemerkt, String wort) {
            String gefaltet = falte(wort);
            for (String g : gemerkt) {
                if (falte(g).equals(gefaltet)) {
                    return Ablehnung.BEREITS_GEMERKT;
                }
            }
            return gemerkt.size() >= MAX_BEGRIFFE ? Ablehnung.GRENZE_ERREICHT : null;
        }

        // ---------------------------------------------------------- Inhalt

        private static final class Abschnitt {
            final String typ;
            String anzeige;
            String stufe;
            String schreibweise;
            final List<String> woerter = new ArrayList<>();

            Abschnitt(String typ) {
                this.typ = typ;
            }
        }

        private record Geparst(Grund grund, List<Abschnitt> abschnitte) {
        }

        private static Geparst fehler(Grund g) {
            return new Geparst(g, List.of());
        }

        /** Der Grund der Ablehnung nach der Abfolge der Referenz ({@code GUELTIG}, wenn der Inhalt besteht). */
        public static Grund grund(byte[] inhalt) {
            return parse(inhalt).grund();
        }

        /** Die Eintraege eines gueltigen Inhalts in Eintragsreihenfolge, sonst {@code null}. */
        public static List<Eintrag> lesen(byte[] inhalt) {
            Geparst g = parse(inhalt);
            if (g.grund() != Grund.GUELTIG) {
                return null;
            }
            List<Eintrag> liste = new ArrayList<>();
            for (Abschnitt a : g.abschnitte()) {
                Art art = new Art(a.typ, a.anzeige);
                for (String w : a.woerter) {
                    liste.add(new Eintrag(w, art));
                }
            }
            return liste;
        }

        private static String dekodiere(byte[] b) {
            try {
                return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();
            } catch (CharacterCodingException e) {
                return null;
            }
        }

        private static String trimmen(String s) {
            int von = 0;
            int bis = s.length();
            while (von < bis && (s.charAt(von) == ' ' || s.charAt(von) == '\t')) {
                von++;
            }
            while (bis > von && (s.charAt(bis - 1) == ' ' || s.charAt(bis - 1) == '\t')) {
                bis--;
            }
            return s.substring(von, bis);
        }

        private static boolean typnameGueltig(String t) {
            if (t.isEmpty() || t.length() > 32 || t.charAt(0) < 'A' || t.charAt(0) > 'Z') {
                return false;
            }
            for (int i = 1; i < t.length(); i++) {
                char c = t.charAt(i);
                if (!((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9'))) {
                    return false;
                }
            }
            return true;
        }

        private static boolean anzeigeGueltig(String a) {
            int n = a.codePointCount(0, a.length());
            if (n < 1 || n > 40) {
                return false;
            }
            return a.codePoints().allMatch(cp -> Character.isLetter(cp) || Character.isDigit(cp) || cp == ' '
                    || cp == '-');
        }

        /** Die kanonische Form (eigene Schreibweise, Plan 1.3) zu den Abschnitten. */
        private static String kanonisch(List<Abschnitt> abschnitte) {
            TreeMap<String, Abschnitt> sortiert = new TreeMap<>();
            for (Abschnitt a : abschnitte) {
                sortiert.put(a.typ, a);
            }
            StringBuilder b = new StringBuilder("profil-version = 1\nprofil-name = " + NAME + "\n");
            for (Abschnitt a : sortiert.values()) {
                b.append('[').append(a.typ).append("]\nanzeige = ").append(a.anzeige == null ? a.typ : a.anzeige)
                        .append("\nstufe = sicher\nschreibweise = egal\n");
                for (String w : a.woerter) {
                    b.append("wort = ").append(w).append('\n');
                }
            }
            return b.toString();
        }

        private static Geparst parse(byte[] b) {
            if (b.length > MAX_BYTES) {
                return fehler(Grund.PROFILPRUEFUNG);
            }
            String text = dekodiere(b);
            if (text == null) {
                return fehler(Grund.PROFILPRUEFUNG);
            }
            if (!text.isEmpty() && text.charAt(0) == (char) 0xFEFF) {
                text = text.substring(1);
            }
            List<String> zeilen = new ArrayList<>();
            if (!text.isEmpty()) {
                zeilen.addAll(Arrays.asList(text.split("\n", -1)));
                if (text.endsWith("\n")) {
                    zeilen.remove(zeilen.size() - 1);
                }
            }
            for (int i = 0; i < zeilen.size(); i++) {
                String z = zeilen.get(i);
                if (z.endsWith("\r")) {
                    z = z.substring(0, z.length() - 1);
                    zeilen.set(i, z);
                }
                if (z.codePointCount(0, z.length()) > 512
                        || z.codePoints().anyMatch(cp -> cp != '\t' && Character.getType(cp) == Character.CONTROL)) {
                    return fehler(Grund.PROFILPRUEFUNG);
                }
            }
            List<Abschnitt> liste = new ArrayList<>();
            Set<String> typen = new HashSet<>();
            Abschnitt aktuell = null;
            boolean version = false;
            boolean name = false;
            for (String z : zeilen) {
                String t = trimmen(z);
                if (t.isEmpty() || t.charAt(0) == '#') {
                    continue;
                }
                if (t.length() >= 2 && t.charAt(0) == '[' && t.charAt(t.length() - 1) == ']') {
                    String typ = t.substring(1, t.length() - 1);
                    if (!typnameGueltig(typ) || EINGEBAUTE_TYPEN.contains(typ) || typ.equals("DBDIENST")
                            || !typen.add(typ)) {
                        return fehler(Grund.FORM);
                    }
                    aktuell = new Abschnitt(typ);
                    liste.add(aktuell);
                    continue;
                }
                int gleich = t.indexOf('=');
                if (gleich < 0) {
                    return fehler(Grund.FORM);
                }
                String schluessel = trimmen(t.substring(0, gleich));
                String wert = trimmen(t.substring(gleich + 1));
                if (aktuell == null) {
                    if (schluessel.equals("profil-version") && !version && wert.equals("1")) {
                        version = true;
                    } else if (schluessel.equals("profil-name") && !name && wert.equals(NAME)) {
                        name = true;
                    } else {
                        return fehler(Grund.FORM);
                    }
                    continue;
                }
                switch (schluessel) {
                    case "anzeige" -> {
                        if (aktuell.anzeige != null || !anzeigeGueltig(wert)) {
                            return fehler(Grund.FORM);
                        }
                        aktuell.anzeige = wert;
                    }
                    case "stufe" -> {
                        if (aktuell.stufe != null || !wert.equals("sicher")) {
                            return fehler(Grund.FORM);
                        }
                        aktuell.stufe = wert;
                    }
                    case "schreibweise" -> {
                        if (aktuell.schreibweise != null || !wert.equals("egal")) {
                            return fehler(Grund.FORM);
                        }
                        aktuell.schreibweise = wert;
                    }
                    case "wort" -> aktuell.woerter.add(wert);
                    default -> {
                        return fehler(Grund.FORM);
                    }
                }
            }
            if (!version || !name) {
                return fehler(Grund.FORM);
            }
            int anzahl = 0;
            for (Abschnitt a : liste) {
                // fehlende stufe und schreibweise heissen wahrscheinlich und genau: nicht erlaubt
                if (a.stufe == null || a.schreibweise == null || a.woerter.isEmpty()) {
                    return fehler(Grund.FORM);
                }
                anzahl += a.woerter.size();
            }
            for (Abschnitt a : liste) {
                for (String w : a.woerter) {
                    if (!begriffGueltig(w)) {
                        return fehler(Grund.BEGRIFF);
                    }
                }
            }
            if (anzahl > MAX_BEGRIFFE) {
                return fehler(Grund.ANZAHL);
            }
            Set<String> gesehen = new HashSet<>();
            for (Abschnitt a : liste) {
                for (String w : a.woerter) {
                    if (!gesehen.add(falte(w))) {
                        return fehler(Grund.DOPPELT);
                    }
                }
            }
            if (!Arrays.equals(kanonisch(liste).getBytes(StandardCharsets.UTF_8), b)) {
                return fehler(Grund.KANONIK);
            }
            return new Geparst(Grund.GUELTIG, liste);
        }
    }
}
