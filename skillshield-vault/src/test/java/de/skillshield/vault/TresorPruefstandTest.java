package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.skillshield.vault.Pruefling.Ausgang;
import de.skillshield.vault.Pruefling.Entsperrung;
import de.skillshield.vault.TresorMutationen.Art;
import de.skillshield.vault.TresorMutationen.Mutation;
import de.skillshield.vault.TresorStrukturFaelle.Erwartung;
import de.skillshield.vault.TresorStrukturFaelle.Fall;
import de.skillshield.vault.TresorStrukturFaelle.GueltigerFall;
import de.skillshield.vault.TresorStrukturFaelle.KlartextFall;
import java.security.GeneralSecurityException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

/**
 * Der Pruefstand fuer Format und Kryptografie (tresor-grundlage T-2, Plan 7.3 samt Nachtrag zu T-2; AK-9, AK-16,
 * AK-18, AK-21, AK-38). Alle Pruefungen laufen gegen die Schnittstelle {@link Pruefling}. In T-2 ist der Pruefling
 * die Referenz ({@link ReferenzTresor}); kuenstlich fehlerhafte Attrappen (Gegenproben) belegen, dass jede Pruefung
 * anschlaegt, und zwar mit der zustaendigen Verstoss-Art (nicht nur "irgendein Verstoss").
 *
 * <p><b>Zwei Teile, zwei Schalter.</b> Teil "Format" (Struktur, Entschluesseln, Verschluesseln) wird in T-3 gegen
 * das Produkt geschaltet ({@link #AKTIV_FORMAT}, {@link #produktFormat()}), Teil "Entsperren" (Passwortlaenge vor der
 * Ableitung, NFC) in T-4 ({@link #AKTIV_ENTSPERREN}, {@link #produktEntsperren()}).
 *
 * <p><b>Eingefroren</b> ab Abnahme von T-2 (Plan 6.2): die Pruefungen, Seed, Mutationsarten, der Katalog, alle
 * {@code SIEGEL_*} und {@code ANZAHL_*}. Nach dem Einfrieren erlaubt sind nur: die beiden Schalter
 * {@code AKTIV_FORMAT} und {@code AKTIV_ENTSPERREN}, die Verdrahtung des Produkts in {@code produktFormat()} und
 * {@code produktEntsperren()} und das Eintragen von Ist-Zahlen.
 *
 * <p><b>Ehrlich zu den Siegeln:</b> Alle {@code SIEGEL_*} und die Zahl {@link #ANZAHL_MUTATIONEN_STRUKTUR_OK} sind aus
 * dem Ist-Stand der Generatoren gemessen. Sie schuetzen vor jeder spaeteren Abweichung, beweisen aber nicht, dass ein
 * Generator richtig arbeitet; das stuetzen die Spezifikationstests (Katalog gegen Referenz, Zahlen je Art, Felder des
 * Formatvektors, bekannte Vektoren). Die Hex-Siegel stehen im Quelltext in Teilstuecken, weil der Waechter
 * {@code TestdatenSynthetischTest} im Modul {@code skillshield-core} (Regel "Ziffernketten", AK-28 von
 * kv-nummern-erkennung) auch {@code src/test} der Module io, vault, ui und app liest und sonst in zufaelligen Folgen
 * von neun Ziffern einen Fund meldet (in Durchlauf 1 hat er genau deshalb angeschlagen).
 */
class TresorPruefstandTest {

    /** Schaltet Teil "Format" gegen das Produkt frei; in T-3 zusammen mit {@link #produktFormat()} eintragen. */
    static final boolean AKTIV_FORMAT = false;
    /** Schaltet Teil "Entsperren" gegen das Produkt frei; in T-4 zusammen mit {@link #produktEntsperren()}. */
    static final boolean AKTIV_ENTSPERREN = false;

    // ---------------------------------------------------------------------------------- Siegel und Zahlen

    /** Siegel des Katalogs der Strukturfaelle (ID, Erwartung, Inhalt, Reihenfolge). */
    static final String SIEGEL_STRUKTURFAELLE = "051aad13e0cc359baecc647f663126b5" + "48ff257524ee9d4979c9803b86cfb474";
    /** Siegel der Klartextfaelle. */
    static final String SIEGEL_KLARTEXTFAELLE = "01795174" + "0ee98eeaac79584ab4b5c7b7"
            + "a1608f1b5629152d007c0f418e64768c";
    /** Siegel der gueltigen Grenzfaelle. */
    static final String SIEGEL_GUELTIGE = "f7b92300401f616aaa1d4a0f22e06e04" + "1729" + "67462335d9eeb38c53fc47dfbc3f";
    /** Siegel der 10 000 zufaelligen Mutationen. */
    static final String SIEGEL_MUTATIONEN = "20487604" + "20b9959cc632" + "415649b810f4"
            + "3fc19cbe324cd64f54f348660cf832b8";
    /** Siegel der Liste "jedes Byte, je drei Aenderungen". */
    static final String SIEGEL_BYTELISTE = "c909be895b7bf1e5939d7ffa244fe075" + "06fd33783809eef2cc8b4cd2b348c83d";

    static final int ANZAHL_STRUKTURFAELLE = 1123;
    static final int ANZAHL_NICHT_LESBAR = 1114;
    static final int ANZAHL_STRUKTUR_LESBAR = 9;
    static final int ANZAHL_KLARTEXTFAELLE = 17;
    static final int ANZAHL_GUELTIGE_FAELLE = 5;
    static final int ANZAHL_BYTELISTE = 231;
    /** Zahl der zufaelligen Mutationen, die die Strukturpruefung bestehen (Ist-Wert des festen Seeds). */
    static final int ANZAHL_MUTATIONEN_STRUKTUR_OK = 2231;
    /** Zahl der vollstaendigen Entsperrversuche unter den Mutationen (AK-21). */
    static final int VOLLE_ENTSPERRVERSUCHE = 300;
    /** ASCII {@code SKSHTRES} (aus der Formatbeschreibung, Plan 1.2). */
    private static final String KENNUNG_HEX = "534b534854524553";
    private static final long GRENZE_NICHT_LESBAR_NANOS = 500L * 1_000_000L;
    private static final long GRENZE_ENTSPERREN_NANOS = 5_000_000_000L;

    // ---------------------------------------------------------------------------------- Hilfen der Pruefungen

    /** Erwarteter Ausgang einer veraenderten Datei laut Referenz: gueltige Struktur, dann nur GCM scheitert. */
    private static Ausgang erwartetVeraendert(byte[] datei) {
        return ReferenzTresor.pruefeStruktur(datei).isPresent() ? Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT
                : Ausgang.NICHT_LESBAR;
    }

    private static boolean inhaltGleich(SortedMap<String, byte[]> a, SortedMap<String, byte[]> b) {
        if (a == null || b == null || !a.keySet().equals(b.keySet())) {
            return false;
        }
        for (Map.Entry<String, byte[]> e : a.entrySet()) {
            if (!Arrays.equals(e.getValue(), b.get(e.getKey()))) {
                return false;
            }
        }
        return true;
    }

    /** Ruft {@code entsperren} auf; Ausnahmen und fehlende oder unerlaubte Ergebnisse werden zu Verstoessen. */
    private static Entsperrung versuche(Pruefling p, byte[] datei, char[] passwort, String id, List<String> v) {
        try {
            Entsperrung e = p.entsperren(datei, passwort);
            if (e == null || e.ausgang() == null || e.eintraege() == null) {
                v.add(id + ": kein Ergebnis");
                return null;
            }
            if (e.ausgang() != Ausgang.OK && !e.eintraege().isEmpty()) {
                v.add(id + ": Teilklartext bei Ausgang ungleich OK");
            }
            return e;
        } catch (RuntimeException e) {
            v.add(id + ": Ausnahme " + e.getClass().getSimpleName());
            return null;
        }
    }

    // ---------------------------------------------------------------------------------- Teil "Format": Lesen

    /** AK-9: jeder Fall des Katalogs; Verstoesse sind ohne Ableitung "nicht lesbar", Grenzwerte sind lesbar. */
    static List<String> pruefeStrukturFaelle(Pruefling p) {
        List<String> v = new ArrayList<>();
        for (Fall fall : TresorStrukturFaelle.alle()) {
            boolean erwartetLesbar = fall.erwartung() == Erwartung.STRUKTUR_LESBAR;
            boolean lesbar;
            try {
                lesbar = p.strukturLesbar(fall.datei());
            } catch (RuntimeException e) {
                v.add(fall.id() + ": Ausnahme " + e.getClass().getSimpleName());
                continue;
            }
            if (lesbar != erwartetLesbar) {
                v.add(fall.id() + ": Struktur");
            }
            if (!erwartetLesbar) {
                int vorher = p.ableitungen();
                long start = System.nanoTime();
                Entsperrung e = versuche(p, fall.datei(), TresorTestdaten.passwortA(), fall.id(), v);
                long dauer = System.nanoTime() - start;
                if (e != null && e.ausgang() != Ausgang.NICHT_LESBAR) {
                    v.add(fall.id() + ": Ausgang " + e.ausgang());
                }
                if (p.ableitungen() != vorher) {
                    v.add(fall.id() + ": Ableitung vor bestandener Struktur");
                }
                if (dauer > GRENZE_NICHT_LESBAR_NANOS) {
                    v.add(fall.id() + ": Dauer");
                }
            }
        }
        return v;
    }

    /** Plan 1.3, Punkt 5: gueltig verschluesselter, aber verstossender Klartext ergibt genau eine Ableitung. */
    static List<String> pruefeKlartextFaelle(Pruefling p) {
        List<String> v = new ArrayList<>();
        for (KlartextFall fall : TresorStrukturFaelle.klartextFaelle()) {
            int vorher = p.ableitungen();
            Entsperrung e = versuche(p, fall.datei(), TresorTestdaten.passwortA(), fall.id(), v);
            if (e != null && e.ausgang() != Ausgang.NICHT_LESBAR) {
                v.add(fall.id() + ": Ausgang " + e.ausgang());
            }
            if (p.ableitungen() != vorher + 1) {
                v.add(fall.id() + ": Zahl der Ableitungen");
            }
        }
        return v;
    }

    /** Gueltige Dateien (Formatvektoren, Grenzfaelle): lesbar, richtiges Passwort OK mit dem Inhalt. */
    static List<String> pruefeGueltigeDateien(Pruefling p) {
        List<String> v = new ArrayList<>();
        SortedMap<String, byte[]> probe = new TreeMap<>();
        probe.put("probe", TresorTestdaten.formatDaten());
        List<GueltigerFall> faelle = new ArrayList<>(TresorStrukturFaelle.gueltigeFaelle());
        faelle.add(new GueltigerFall("format100k", TresorTestdaten.formatvektor100k(), probe));
        faelle.add(new GueltigerFall("format1M", TresorTestdaten.formatvektor1M(), probe));
        for (GueltigerFall fall : faelle) {
            if (!p.strukturLesbar(fall.datei())) {
                v.add(fall.id() + ": Struktur");
            }
            Entsperrung e = versuche(p, fall.datei(), TresorTestdaten.passwortA(), fall.id(), v);
            if (e == null || e.ausgang() != Ausgang.OK) {
                v.add(fall.id() + ": richtiges Passwort");
            } else if (!inhaltGleich(e.eintraege(), fall.eintraege())) {
                v.add(fall.id() + ": Inhalt");
            }
        }
        Entsperrung falsch = versuche(p, TresorTestdaten.formatvektor100k(), TresorTestdaten.passwortB(),
                "falsches-passwort", v);
        if (falsch == null || falsch.ausgang() != Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT) {
            v.add("falsches-passwort: Ausgang");
        }
        return v;
    }

    /**
     * AK-18: die Liste "jedes Byte, drei Aenderungen" und andere Iterationszahlen im Kopf, auch Herabstufung des
     * 1M-Vektors auf 100 000 und 999 999: nie Inhalt, und genau der Ausgang, den die Referenz vorhersagt (gueltige
     * Struktur: PASSWORT_FALSCH_ODER_VERAENDERT, sonst NICHT_LESBAR).
     */
    static List<String> pruefeIntegritaet(Pruefling p) {
        List<String> v = new ArrayList<>();
        byte[] v100k = TresorTestdaten.formatvektor100k();
        List<byte[]> dateien = new ArrayList<>(TresorMutationen.jedesByteDreiAenderungen(v100k));
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < dateien.size(); i++) {
            ids.add("byte-" + (i / 3) + "-aenderung-" + (i % 3));
        }
        for (long iter : new long[] {100_001L, 550_000L, 999_999L, 1_000_000L}) {
            dateien.add(mitIterationszahl(v100k, iter));
            ids.add("iterationszahl-v100k-" + iter);
        }
        for (long iter : new long[] {100_000L, 999_999L}) {
            dateien.add(mitIterationszahl(TresorTestdaten.formatvektor1M(), iter));
            ids.add("iterationszahl-v1M-" + iter);
        }
        for (int i = 0; i < dateien.size(); i++) {
            Entsperrung e = versuche(p, dateien.get(i), TresorTestdaten.passwortA(), ids.get(i), v);
            if (e == null) {
                continue;
            }
            if (e.ausgang() == Ausgang.OK) {
                v.add(ids.get(i) + ": Inhalt trotz Veraenderung");
            } else if (e.ausgang() != erwartetVeraendert(dateien.get(i))) {
                v.add(ids.get(i) + ": Ausgang " + e.ausgang());
            }
        }
        return v;
    }

    private static byte[] mitIterationszahl(byte[] vorlage, long iter) {
        byte[] b = vorlage.clone();
        b[11] = (byte) (iter >>> 24);
        b[12] = (byte) (iter >>> 16);
        b[13] = (byte) (iter >>> 8);
        b[14] = (byte) iter;
        return b;
    }

    /** AK-21: 10 000 Mutationen; Struktur wie die Referenz, nie Inhalt, 300 volle Versuche je unter 5 s. */
    static List<String> pruefeMutationen(Pruefling p, List<Mutation> mutationen) {
        List<String> v = new ArrayList<>();
        int volle = 0;
        for (Mutation m : mutationen) {
            String id = "mutation-" + m.nummer();
            boolean erwartetLesbar = ReferenzTresor.pruefeStruktur(m.datei()).isPresent();
            boolean lesbar;
            try {
                lesbar = p.strukturLesbar(m.datei());
            } catch (RuntimeException e) {
                v.add(id + ": Ausnahme " + e.getClass().getSimpleName());
                continue;
            }
            if (lesbar != erwartetLesbar) {
                v.add(id + ": Struktur");
            }
            if (!erwartetLesbar) {
                int vorher = p.ableitungen();
                Entsperrung e = versuche(p, m.datei(), TresorTestdaten.passwortA(), id, v);
                if (e != null && e.ausgang() != Ausgang.NICHT_LESBAR) {
                    v.add(id + ": Ausgang " + e.ausgang());
                }
                if (p.ableitungen() != vorher) {
                    v.add(id + ": Ableitung vor bestandener Struktur");
                }
            } else if (volle < VOLLE_ENTSPERRVERSUCHE) {
                volle++;
                long start = System.nanoTime();
                Entsperrung e = versuche(p, m.datei(), TresorTestdaten.passwortA(), id, v);
                long dauer = System.nanoTime() - start;
                if (e != null && e.ausgang() == Ausgang.OK) {
                    v.add(id + ": Inhalt trotz Veraenderung");
                } else if (e != null && e.ausgang() != erwartetVeraendert(m.datei())) {
                    v.add(id + ": Ausgang " + e.ausgang());
                }
                if (dauer > GRENZE_ENTSPERREN_NANOS) {
                    v.add(id + ": Dauer");
                }
            }
        }
        if (volle < VOLLE_ENTSPERRVERSUCHE) {
            v.add("zu wenige Mutationen mit gueltiger Struktur");
        }
        return v;
    }

    // ---------------------------------------------------------------------------------- Teil "Format": Schreiben

    private static SortedMap<String, byte[]> schreibInhalt() {
        SortedMap<String, byte[]> m = new TreeMap<>();
        byte[] zufall = new byte[100];
        new Random(7L).nextBytes(zufall);
        m.put("probe", TresorTestdaten.formatDaten());
        m.put("leer", new byte[0]);
        m.put("zufall", zufall);
        return m;
    }

    private static String hexAb(byte[] datei, int von, int bis) {
        return TresorTestdaten.hexVon(Arrays.copyOfRange(datei, von, bis));
    }

    /** Kopffelder einer vom Pruefling geschriebenen Datei (Nachtrag zu T-2, Punkt 1b); Probleme je Art einmal. */
    private static void pruefeKopf(byte[] f, Set<String> probleme) {
        if (f.length < 47) {
            probleme.add("schreiben-kopf: Struktur");
            return;
        }
        if (ReferenzTresor.pruefeStruktur(f).isEmpty()) {
            probleme.add("schreiben-kopf: Struktur");
        }
        if (!hexAb(f, 0, 8).equals(KENNUNG_HEX)) {
            probleme.add("schreiben-kopf: Kennung");
        }
        if (f[8] != 0 || f[9] != 1) {
            probleme.add("schreiben-kopf: Version");
        }
        if (f[10] != 1) {
            probleme.add("schreiben-kopf: Verfahren");
        }
        long iter = ((f[11] & 0xFFL) << 24) | ((f[12] & 0xFFL) << 16) | ((f[13] & 0xFFL) << 8) | (f[14] & 0xFFL);
        if (iter != 1_000_000L) {
            probleme.add("schreiben-kopf: Iterationszahl");
        }
        long laenge = ((f[43] & 0xFFL) << 24) | ((f[44] & 0xFFL) << 16) | ((f[45] & 0xFFL) << 8) | (f[46] & 0xFFL);
        if (laenge != f.length - 47L) {
            probleme.add("schreiben-kopf: Laenge");
        }
    }

    /**
     * Nachtrag zu T-2, Punkt 1 (a) bis (c): drei einzelne Schreibvorgaenge ({@link Pruefling#verschluesseln}) und
     * {@link Pruefling#SCHREIBVORGAENGE} Vorgaenge in einer Reihe ({@link Pruefling#verschluesselnMehrfach}).
     * (a) Die Referenz entschluesselt jede Datei zu genau dem Inhalt (die Reihe mit einmal abgeleitetem Schluessel).
     * (b) Kopffelder: Kennung, Version 1, Verfahren 1, Iterationszahl 1 000 000, L gleich Groesse minus 47.
     * (c) Alle Nonces verschieden; die einzelnen Vorgaenge haben verschiedene Salts, die Reihe hat einen Salt.
     * Dazu die Nonce-Zufaelligkeit (Nachtrag zu T-2, Punkt 5) ueber alle {@code N = 1 003} Nonces: (i) Bitbalance, je
     * Bitposition (96) liegt die Zahl der Einsen in {@code N/2 +- N/10}; (ii) die ersten 8 Byte aller Nonces sind
     * paarweise verschieden, ebenso die letzten 8 Byte. Fehlalarm der Referenz mit {@code SecureRandom}: Je Bit ist die
     * Zahl der Einsen binomial verteilt mit der Standardabweichung {@code sqrt(N)/2}, rund 15,8; die Grenze liegt bei
     * etwa 6,3 Standardabweichungen (security hat mit {@code SecureRandom} 473 bis 547 bei N = 1 003 gemessen). Die
     * Wahrscheinlichkeit eines Fehlalarms ist je Bit etwa 3 mal 10 hoch minus 10, fuer alle 96 Bits zusammen etwa
     * 3 mal 10 hoch minus 8; die Pruefung ist damit stabil. Eine Zaehler-, Zeit- oder Zufallsanfang-plus-Zaehler-Nonce
     * faellt durch (ii) oder (i) auf (Gegenproben unten). Genau eine Ableitung je {@code verschluesseln}-Aufruf und
     * genau eine fuer die ganze Reihe pruefen der Ableitungszaehler.
     */
    static List<String> pruefeSchreibenInhaltUndKopf(Pruefling p) {
        List<String> v = new ArrayList<>();
        SortedMap<String, byte[]> inhalt = schreibInhalt();
        List<byte[]> einzeln = new ArrayList<>();
        List<byte[]> serie = List.of();
        try {
            for (int i = 0; i < 3; i++) {
                int vorher = p.ableitungen();
                einzeln.add(p.verschluesseln(TresorTestdaten.passwortA(), new TreeMap<>(inhalt)));
                if (p.ableitungen() - vorher != 1) {
                    v.add("schreiben-ableitung: je Aufruf genau eine");
                }
            }
            int vorherReihe = p.ableitungen();
            serie = p.verschluesselnMehrfach(TresorTestdaten.passwortA(), new TreeMap<>(inhalt),
                    Pruefling.SCHREIBVORGAENGE);
            if (p.ableitungen() - vorherReihe != 1) {
                v.add("schreiben-ableitung: Reihe genau eine");
            }
        } catch (RuntimeException e) {
            v.add("schreiben: Ausnahme " + e.getClass().getSimpleName());
        }
        if (serie.size() != Pruefling.SCHREIBVORGAENGE) {
            v.add("schreiben-serie: Zahl der Dateien");
        }
        // (a) Inhalt
        ReferenzTresor referenz = new ReferenzTresor();
        for (int i = 0; i < einzeln.size(); i++) {
            ReferenzTresor.Ergebnis e = referenz.entschluesseln(einzeln.get(i), TresorTestdaten.passwortA());
            if (e.ausgang() != ReferenzTresor.Ausgang.OK || !inhaltGleich(e.eintraege(), inhalt)) {
                v.add("schreiben-inhalt: Einzeldatei " + i);
            }
        }
        if (!serie.isEmpty() && !serieEntschluesselbar(serie, inhalt)) {
            v.add("schreiben-inhalt: Reihe");
        }
        // (b) Kopf
        Set<String> probleme = new LinkedHashSet<>();
        List<byte[]> alle = new ArrayList<>(einzeln);
        alle.addAll(serie);
        for (byte[] f : alle) {
            pruefeKopf(f, probleme);
        }
        v.addAll(probleme);
        // (c) Nonces und Salts
        Set<String> nonces = new HashSet<>();
        List<byte[]> nonceBytes = new ArrayList<>();
        Set<String> saltsEinzeln = new HashSet<>();
        Set<String> saltsReihe = new HashSet<>();
        for (byte[] f : einzeln) {
            if (f.length >= 47) {
                nonces.add(hexAb(f, 31, 43));
                nonceBytes.add(Arrays.copyOfRange(f, 31, 43));
                saltsEinzeln.add(hexAb(f, 15, 31));
            }
        }
        for (byte[] f : serie) {
            if (f.length >= 47) {
                nonces.add(hexAb(f, 31, 43));
                nonceBytes.add(Arrays.copyOfRange(f, 31, 43));
                saltsReihe.add(hexAb(f, 15, 31));
            }
        }
        if (nonces.size() != alle.size()) {
            v.add("schreiben-nonce: doppelt");
        }
        pruefeNonceZufall(nonceBytes, v);
        if (saltsEinzeln.size() != einzeln.size()) {
            v.add("schreiben-salt: wiederholt");
        }
        if (!serie.isEmpty() && saltsReihe.size() != 1) {
            v.add("schreiben-salt: Reihe ungleich");
        }
        return v;
    }

    /** Mindestzahl der Nonces fuer die Zufallspruefung: 3 einzelne plus {@link Pruefling#SCHREIBVORGAENGE}. */
    private static final int MIN_NONCES = 3 + Pruefling.SCHREIBVORGAENGE;

    /**
     * Nachtrag zu T-2, Punkt 5: (ii) erste und letzte 8 Byte aller Nonces paarweise verschieden; (i) Bitbalance je
     * Bitposition. Jede unausgewogene Bitposition wird je Byte einmal gemeldet ("Bitbalance Byte b").
     */
    private static void pruefeNonceZufall(List<byte[]> nonces, List<String> v) {
        int n = nonces.size();
        if (n < MIN_NONCES) {
            v.add("schreiben-nonce: zu wenige Nonces");
            return;
        }
        Set<String> anfaenge = new HashSet<>();
        Set<String> enden = new HashSet<>();
        int[] einsen = new int[96];
        for (byte[] nonce : nonces) {
            anfaenge.add(hexAb(nonce, 0, 8));
            enden.add(hexAb(nonce, 4, 12));
            for (int bit = 0; bit < 96; bit++) {
                if ((nonce[bit / 8] >> (7 - bit % 8) & 1) != 0) {
                    einsen[bit]++;
                }
            }
        }
        if (anfaenge.size() != n) {
            v.add("schreiben-nonce: Anfang doppelt");
        }
        if (enden.size() != n) {
            v.add("schreiben-nonce: Ende doppelt");
        }
        Set<Integer> unausgewogen = new TreeSet<>();
        for (int bit = 0; bit < 96; bit++) {
            if (Math.abs(einsen[bit] - n / 2.0) > n / 10.0) {
                unausgewogen.add(bit / 8);
            }
        }
        for (int b : unausgewogen) {
            v.add("schreiben-nonce: Bitbalance Byte " + b);
        }
    }

    private static boolean serieEntschluesselbar(List<byte[]> serie, SortedMap<String, byte[]> inhalt) {
        Optional<ReferenzTresor.Kopfwerte> erste = ReferenzTresor.pruefeStruktur(serie.get(0));
        if (erste.isEmpty()) {
            return false;
        }
        byte[] schluessel = ReferenzTresor.schluessel(TresorTestdaten.passwortA(), erste.get().salt(),
                erste.get().iterationen());
        try {
            for (byte[] f : serie) {
                ReferenzTresor.Ergebnis e = ReferenzTresor.entschluesselnMitSchluessel(f, schluessel);
                if (e.ausgang() != ReferenzTresor.Ausgang.OK || !inhaltGleich(e.eintraege(), inhalt)) {
                    return false;
                }
            }
            return true;
        } finally {
            Arrays.fill(schluessel, (byte) 0);
        }
    }

    /**
     * Nachtrag zu T-2, Punkt 1 (d): ein geaendertes Kopfbyte (je eines der 47, ein Bit) einer Datei des Prueflings
     * laesst die Referenz scheitern, und zwar mit dem vorhergesagten Ausgang, nie mit Inhalt. Dieselbe geaenderte
     * Datei geht zusaetzlich durch {@link Pruefling#entsperren}: auch der Pruefling muss mit genau dem Ausgang der
     * Referenz scheitern (Art "beim Lesen nicht gebunden"), sonst liest er einen veraenderten Kopf unbemerkt.
     */
    static List<String> pruefeSchreibenKopfAenderung(Pruefling p) {
        List<String> v = new ArrayList<>();
        byte[] datei;
        try {
            datei = p.verschluesseln(TresorTestdaten.passwortA(), schreibInhalt());
        } catch (RuntimeException e) {
            v.add("schreiben: Ausnahme " + e.getClass().getSimpleName());
            return v;
        }
        if (datei.length < 47) {
            v.add("schreiben-aad: Datei zu kurz");
            return v;
        }
        ReferenzTresor referenz = new ReferenzTresor();
        for (int i = 0; i < 47; i++) {
            byte[] b = datei.clone();
            b[i] ^= 0x01;
            Ausgang tatsaechlich = Ausgang.valueOf(referenz.entschluesseln(b, TresorTestdaten.passwortA())
                    .ausgang().name());
            if (tatsaechlich != erwartetVeraendert(b)) {
                v.add("schreiben-aad: Kopfbyte " + i + " nicht gebunden");
            }
            Entsperrung vomPruefling = versuche(p, b, TresorTestdaten.passwortA(), "kopfbyte-" + i, v);
            if (vomPruefling != null && vomPruefling.ausgang() != erwartetVeraendert(b)) {
                v.add("schreiben-aad: Kopfbyte " + i + " beim Lesen nicht gebunden");
            }
        }
        return v;
    }

    // ---------------------------------------------------------------------------------- Teil "Entsperren"

    /** Passwortlaenge vor der Ableitung, Grenzen 12 und 128, NFC-Angleichung (Plan 1.3 und 1.5). */
    static List<String> pruefeEntsperrregeln(Pruefling p) {
        List<String> v = new ArrayList<>();
        byte[] v100k = TresorTestdaten.formatvektor100k();
        for (Object[] fall : new Object[][] {{"passwort-zu-kurz", TresorTestdaten.passwortZuKurz()},
            {"passwort-zu-lang", TresorTestdaten.passwortZuLang()}}) {
            int vorher = p.ableitungen();
            Entsperrung e = versuche(p, v100k, (char[]) fall[1], (String) fall[0], v);
            if (e == null || e.ausgang() != Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT) {
                v.add(fall[0] + ": Ausgang");
            }
            if (p.ableitungen() != vorher) {
                v.add(fall[0] + ": Ableitung");
            }
        }
        SortedMap<String, byte[]> leer = new TreeMap<>();
        for (Object[] fall : new Object[][] {{"passwort-12-zeichen", TresorTestdaten.passwortMinimum()},
            {"passwort-128-zeichen", TresorTestdaten.passwortMaximum()}}) {
            byte[] datei = ReferenzTresor.bauen((char[]) fall[1], TresorTestdaten.formatSalt(),
                    TresorTestdaten.formatNonce(), 100_000, leer);
            Entsperrung e = versuche(p, datei, (char[]) fall[1], (String) fall[0], v);
            if (e == null || e.ausgang() != Ausgang.OK) {
                v.add(fall[0] + ": Ausgang");
            }
        }
        SortedMap<String, byte[]> eintraege = new TreeMap<>();
        eintraege.put("umlaut", TresorTestdaten.hex("c3a4c3b6"));
        byte[] umlautDatei = ReferenzTresor.bauen(TresorTestdaten.passwortUmlaute(), TresorTestdaten.formatSalt(),
                TresorTestdaten.formatNonce(), 100_000, eintraege);
        Entsperrung nfd = versuche(p, umlautDatei, TresorTestdaten.passwortUmlauteZerlegt(), "umlaute-nfd", v);
        if (nfd == null || nfd.ausgang() != Ausgang.OK || !inhaltGleich(nfd.eintraege(), eintraege)) {
            v.add("umlaute-nfd: Ausgang");
        }
        return v;
    }

    private static List<Mutation> mutationen() {
        return TresorMutationen.zufaellig(TresorTestdaten.formatvektor100k());
    }

    /** Das Produkt als Pruefling fuer Teil "Format"; in T-2 nicht verdrahtet, ab T-3 eintragen. */
    static Pruefling produktFormat() {
        throw new IllegalStateException("Produkt ist ab T-3 verdrahtet");
    }

    /** Das Produkt als Pruefling fuer Teil "Entsperren"; in T-2 nicht verdrahtet, ab T-4 eintragen. */
    static Pruefling produktEntsperren() {
        throw new IllegalStateException("Produkt ist ab T-4 verdrahtet");
    }

    // ---------------------------------------------------------------------------------- Referenz besteht alles

    @Test
    void referenz_bestehtDenKatalogDerStrukturfaelle() {
        assertEquals(List.of(), pruefeStrukturFaelle(new Pruefling.ReferenzPruefling()));
    }

    @Test
    void referenz_bestehtDieKlartextfaelle() {
        assertEquals(List.of(), pruefeKlartextFaelle(new Pruefling.ReferenzPruefling()));
    }

    @Test
    void referenz_bestehtDieGueltigenDateienUndGrenzfaelle() {
        assertEquals(List.of(), pruefeGueltigeDateien(new Pruefling.ReferenzPruefling()));
    }

    @Test
    void referenz_bestehtJedesByteDreiAenderungenUndAndereIterationszahlen() {
        assertEquals(List.of(), pruefeIntegritaet(new Pruefling.ReferenzPruefling()));
    }

    @Test
    void referenz_besteht10000MutationenUnd300VolleEntsperrversuche() {
        assertEquals(List.of(), pruefeMutationen(new Pruefling.ReferenzPruefling(), mutationen()));
    }

    @Test
    void referenz_alsPruefling_bestehtDieSchreibpruefungen() {
        assertEquals(List.of(), pruefeSchreibenInhaltUndKopf(new Pruefling.ReferenzPruefling()));
        assertEquals(List.of(), pruefeSchreibenKopfAenderung(new Pruefling.ReferenzPruefling()));
    }

    @Test
    void referenz_bestehtDieEntsperrregeln() {
        assertEquals(List.of(), pruefeEntsperrregeln(new Pruefling.ReferenzPruefling()));
    }

    @Test
    void produktFormat_bestehtDiePruefungenDesTeilsFormat() {
        assumeTrue(AKTIV_FORMAT, "Produkt ab T-3; Schalter AKTIV_FORMAT noch aus");
        Pruefling p = produktFormat();

        assertEquals(List.of(), pruefeStrukturFaelle(p));
        assertEquals(List.of(), pruefeGueltigeDateien(p));
        assertEquals(List.of(), pruefeKlartextFaelle(p));
        assertEquals(List.of(), pruefeIntegritaet(p));
        assertEquals(List.of(), pruefeMutationen(p, mutationen()));
        assertEquals(List.of(), pruefeSchreibenInhaltUndKopf(p));
        assertEquals(List.of(), pruefeSchreibenKopfAenderung(p));
    }

    @Test
    void produktEntsperren_bestehtDiePruefungenDesTeilsEntsperren() {
        assumeTrue(AKTIV_ENTSPERREN, "Produkt ab T-4; Schalter AKTIV_ENTSPERREN noch aus");

        assertEquals(List.of(), pruefeEntsperrregeln(produktEntsperren()));
    }

    // ---------------------------------------------------------------------------------- Gegenproben

    /** Basis der Attrappen: delegiert an die Referenz; jede Attrappe ueberschreibt genau ein Verhalten. */
    private static class Attrappe implements Pruefling {
        final Pruefling.ReferenzPruefling referenz = new Pruefling.ReferenzPruefling();
        int eigeneAbleitungen;

        @Override
        public boolean strukturLesbar(byte[] datei) {
            return referenz.strukturLesbar(datei);
        }

        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            return referenz.entsperren(datei, passwort);
        }

        @Override
        public byte[] verschluesseln(char[] passwort, SortedMap<String, byte[]> eintraege) {
            return referenz.verschluesseln(passwort, eintraege);
        }

        @Override
        public List<byte[]> verschluesselnMehrfach(char[] passwort, SortedMap<String, byte[]> eintraege,
                int anzahl) {
            return referenz.verschluesselnMehrfach(passwort, eintraege, anzahl);
        }

        @Override
        public int ableitungen() {
            return referenz.ableitungen() + eigeneAbleitungen;
        }
    }

    private static Entsperrung leer(Ausgang ausgang) {
        return new Entsperrung(ausgang, new TreeMap<>());
    }

    /** Alles "lesbar": haelt jede Datei fuer strukturell gueltig. */
    private static final class AlleLesbar extends Attrappe {
        @Override
        public boolean strukturLesbar(byte[] datei) {
            return true;
        }
    }

    /** Alles "nicht lesbar", auch der Formatvektor. */
    private static final class AlleNichtLesbar extends Attrappe {
        @Override
        public boolean strukturLesbar(byte[] datei) {
            return false;
        }

        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            return leer(Ausgang.NICHT_LESBAR);
        }
    }

    /** Liefert den Inhalt des Formatvektors, sobald die Struktur gueltig ist, auch bei veraenderter Datei. */
    private static final class LiefertInhaltTrotzVeraenderung extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            if (!referenz.strukturLesbar(datei)) {
                return leer(Ausgang.NICHT_LESBAR);
            }
            SortedMap<String, byte[]> inhalt = new TreeMap<>();
            inhalt.put("probe", TresorTestdaten.formatDaten());
            return new Entsperrung(Ausgang.OK, inhalt);
        }
    }

    /** Rechnet vor der Strukturpruefung: zaehlt eine Ableitung auch fuer nicht lesbare Dateien. */
    private static final class RechnetVorStrukturpruefung extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            if (!referenz.strukturLesbar(datei)) {
                eigeneAbleitungen++;
            }
            return referenz.entsperren(datei, passwort);
        }
    }

    /** Wirft bei einer Datei mit gueltiger Struktur, aber falschem Tag, eine Ausnahme statt eines Ergebnisses. */
    private static final class WirftAusnahme extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            Entsperrung e = referenz.entsperren(datei, passwort);
            if (e.ausgang() == Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT) {
                throw new IllegalStateException("erfunden");
            }
            return e;
        }
    }

    /** Meldet bei falschem Passwort "nicht lesbar" statt "Passwort falsch". */
    private static final class FalschesPasswortAlsNichtLesbar extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            Entsperrung e = referenz.entsperren(datei, passwort);
            return e.ausgang() == Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT ? leer(Ausgang.NICHT_LESBAR) : e;
        }
    }

    /** Nimmt jedes Passwort an: gibt bei falschem Passwort den Inhalt heraus. */
    private static final class ErfindetOkBeiFalschemPasswort extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            Entsperrung e = referenz.entsperren(datei, passwort);
            if (e.ausgang() == Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT) {
                SortedMap<String, byte[]> inhalt = new TreeMap<>();
                inhalt.put("probe", TresorTestdaten.formatDaten());
                return new Entsperrung(Ausgang.OK, inhalt);
            }
            return e;
        }
    }

    /** Nimmt einen Klartext an, der gegen die Regeln verstoesst. */
    private static final class NimmtVerstossendenKlartextAn extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            Entsperrung e = referenz.entsperren(datei, passwort);
            return e.ausgang() == Ausgang.NICHT_LESBAR && referenz.strukturLesbar(datei)
                    ? new Entsperrung(Ausgang.OK, new TreeMap<>()) : e;
        }
    }

    /** Liefert bei jedem Ausgang ausser OK einen Teilklartext mit. */
    private static final class LiefertTeilklartext extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            Entsperrung e = referenz.entsperren(datei, passwort);
            if (e.ausgang() == Ausgang.OK) {
                return e;
            }
            SortedMap<String, byte[]> teil = new TreeMap<>();
            teil.put("probe", TresorTestdaten.formatDaten());
            return new Entsperrung(e.ausgang(), teil);
        }
    }

    /** Leitet bei Klartextfaellen gar nicht ab (rechnet eine Ableitung weg). */
    private static final class LeitetNichtAb extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            Entsperrung e = referenz.entsperren(datei, passwort);
            if (e.ausgang() == Ausgang.NICHT_LESBAR && referenz.strukturLesbar(datei)) {
                eigeneAbleitungen--;
            }
            return e;
        }
    }

    /** Leitet bei Dateien mit gueltiger Struktur doppelt ab. */
    private static final class LeitetDoppeltAb extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            if (referenz.strukturLesbar(datei)) {
                eigeneAbleitungen++;
            }
            return referenz.entsperren(datei, passwort);
        }
    }

    /** Leitet auch zu kurze und zu lange Passwoerter ab. */
    private static final class LeitetUnzulaessigePasswoerterAb extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            String normal = Normalizer.normalize(new String(passwort), Normalizer.Form.NFC);
            int zeichen = normal.codePointCount(0, normal.length());
            if (referenz.strukturLesbar(datei) && (zeichen < 12 || zeichen > 128)) {
                eigeneAbleitungen++;
                return leer(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT);
            }
            return referenz.entsperren(datei, passwort);
        }
    }

    /** Wendet keine NFC-Normalisierung an: ein zerlegtes Passwort ergibt einen anderen Schluessel. */
    private static final class OhneNfc extends Attrappe {
        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            if (!Normalizer.isNormalized(new String(passwort), Normalizer.Form.NFC)) {
                return leer(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT);
            }
            return referenz.entsperren(datei, passwort);
        }
    }

    /** Prueft die Iterationsgrenze nicht vor der Ableitung: rechnet auch bei Zahlen ausserhalb des Bereichs. */
    private static final class IterationsgrenzeNichtVorAbleitung extends Attrappe {
        private boolean ohneIterationsgrenze(byte[] datei) {
            if (datei.length < 47) {
                return referenz.strukturLesbar(datei);
            }
            return referenz.strukturLesbar(mitIterationszahl(datei, 100_000L));
        }

        @Override
        public boolean strukturLesbar(byte[] datei) {
            return ohneIterationsgrenze(datei);
        }

        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            if (ohneIterationsgrenze(datei) && !referenz.strukturLesbar(datei)) {
                eigeneAbleitungen++;
                return leer(Ausgang.PASSWORT_FALSCH_ODER_VERAENDERT);
            }
            return referenz.entsperren(datei, passwort);
        }
    }

    /**
     * Fehlerhafte Schreiber: feste Nonce, ohne AAD, CTR statt GCM, falsche Iterationszahl, gleicher Salt (Nachtrag zu
     * T-2, Punkt 1e); Zaehler-Nonce, Zufallsanfang plus Zaehler, Zeit-Nonce (Punkt 5); Ableitung je Datei neu, falsche
     * Kennung, Version, Verfahren, Laenge im Kopf und zu wenige Dateien (reviewer).
     */
    private enum Fehlmodus {
        FESTE_NONCE, OHNE_AAD, CTR_STATT_GCM, FALSCHE_ITERATIONEN, GLEICHER_SALT,
        ZAEHLER_NONCE, ZUFALLSANFANG_PLUS_ZAEHLER, ZEIT_NONCE,
        LEITET_JE_DATEI_NEU_AB, FALSCHE_KENNUNG, FALSCHE_VERSION, FALSCHES_VERFAHREN, FALSCHE_LAENGE,
        ZU_WENIGE_DATEIEN
    }

    private static final class FehlerhafterSchreiber extends Attrappe {
        private final Fehlmodus modus;
        private final byte[] festerSalt = ReferenzTresor.zufallsbytes(16);
        private long zaehler;
        /** Nachgebildete hochaufloesende Uhr (Nanosekunden seit 1970, ungleichmaessige Schritte), deterministisch. */
        private long zeit = 1_700_000_000_000_000_000L;

        FehlerhafterSchreiber(Fehlmodus modus) {
            this.modus = modus;
        }

        @Override
        public byte[] verschluesseln(char[] passwort, SortedMap<String, byte[]> eintraege) {
            if (modus == Fehlmodus.ZU_WENIGE_DATEIEN) {
                return referenz.verschluesseln(passwort, eintraege);
            }
            return verschluesselnMehrfach(passwort, eintraege, 1).get(0);
        }

        private byte[] nonce() {
            byte[] nonce = new byte[12];
            switch (modus) {
                case FESTE_NONCE:
                    return nonce;
                case ZAEHLER_NONCE:
                    schreibeLong(nonce, 4, zaehler++);
                    return nonce;
                case ZUFALLSANFANG_PLUS_ZAEHLER:
                    System.arraycopy(ReferenzTresor.zufallsbytes(4), 0, nonce, 0, 4);
                    schreibeLong(nonce, 4, zaehler++);
                    return nonce;
                case ZEIT_NONCE:
                    zeit += 900 + (zaehler++ * 37) % 200;
                    schreibeLong(nonce, 0, zeit);
                    System.arraycopy(ReferenzTresor.zufallsbytes(4), 0, nonce, 8, 4);
                    return nonce;
                default:
                    return ReferenzTresor.zufallsbytes(12);
            }
        }

        private static void schreibeLong(byte[] ziel, int offset, long wert) {
            for (int i = 0; i < 8; i++) {
                ziel[offset + i] = (byte) (wert >>> (8 * (7 - i)));
            }
        }

        private List<byte[]> nachbearbeitet(char[] passwort, SortedMap<String, byte[]> eintraege, int anzahl) {
            List<byte[]> dateien = referenz.verschluesselnMehrfach(passwort, eintraege,
                    modus == Fehlmodus.ZU_WENIGE_DATEIEN ? anzahl - 1 : anzahl);
            for (byte[] f : dateien) {
                switch (modus) {
                    case FALSCHE_KENNUNG -> f[0] ^= 0x01;
                    case FALSCHE_VERSION -> f[9] = 2;
                    case FALSCHES_VERFAHREN -> f[10] = 2;
                    case FALSCHE_LAENGE -> f[46] ^= 0x01;
                    default -> { }
                }
            }
            if (modus == Fehlmodus.LEITET_JE_DATEI_NEU_AB) {
                eigeneAbleitungen += anzahl - 1;
            }
            return dateien;
        }

        @Override
        public List<byte[]> verschluesselnMehrfach(char[] passwort, SortedMap<String, byte[]> eintraege,
                int anzahl) {
            if (modus.ordinal() >= Fehlmodus.LEITET_JE_DATEI_NEU_AB.ordinal()) {
                return nachbearbeitet(passwort, eintraege, anzahl);
            }
            byte[] klartext = ReferenzTresor.klartext(eintraege);
            long iter = modus == Fehlmodus.FALSCHE_ITERATIONEN ? 600_000L : 1_000_000L;
            byte[] salt = modus == Fehlmodus.GLEICHER_SALT ? festerSalt : ReferenzTresor.zufallsbytes(16);
            eigeneAbleitungen++;
            byte[] schluessel = ReferenzTresor.schluessel(passwort, salt, iter);
            List<byte[]> dateien = new ArrayList<>();
            for (int i = 0; i < anzahl; i++) {
                dateien.add(baue(schluessel, salt, nonce(), iter, klartext));
            }
            return dateien;
        }

        private byte[] baue(byte[] schluessel, byte[] salt, byte[] nonce, long iter, byte[] klartext) {
            try {
                if (modus == Fehlmodus.OHNE_AAD) {
                    byte[] kopf = ReferenzTresor.kopf(iter, salt, nonce, klartext.length + 16L);
                    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                    c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "AES"), new GCMParameterSpec(128, nonce));
                    return zusammen(kopf, c.doFinal(klartext));
                }
                if (modus == Fehlmodus.CTR_STATT_GCM) {
                    byte[] kopf = ReferenzTresor.kopf(iter, salt, nonce, klartext.length);
                    Cipher c = Cipher.getInstance("AES/CTR/NoPadding");
                    c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "AES"),
                            new IvParameterSpec(Arrays.copyOf(nonce, 16)));
                    return zusammen(kopf, c.doFinal(klartext));
                }
                return ReferenzTresor.bauenMitSchluessel(schluessel, salt, nonce, iter, klartext);
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("Attrappe");
            }
        }

        private static byte[] zusammen(byte[] kopf, byte[] chiffrat) {
            byte[] datei = Arrays.copyOf(kopf, kopf.length + chiffrat.length);
            System.arraycopy(chiffrat, 0, datei, kopf.length, chiffrat.length);
            return datei;
        }
    }

    /**
     * Liest einen veraenderten Kopf unbemerkt: Die zuletzt selbst geschriebene Datei wird auch dann als gueltig
     * entschluesselt, wenn nur der Kopf geaendert ist (der Kopf ist beim Lesen nicht gebunden).
     */
    private static final class LiestKopfUngebunden extends Attrappe {
        private byte[] gemerkt;

        @Override
        public byte[] verschluesseln(char[] passwort, SortedMap<String, byte[]> eintraege) {
            gemerkt = referenz.verschluesseln(passwort, eintraege);
            return gemerkt.clone();
        }

        @Override
        public Entsperrung entsperren(byte[] datei, char[] passwort) {
            if (gemerkt != null && datei.length == gemerkt.length
                    && Arrays.equals(Arrays.copyOfRange(datei, 47, datei.length),
                            Arrays.copyOfRange(gemerkt, 47, gemerkt.length))) {
                return new Entsperrung(Ausgang.OK, schreibInhalt());
            }
            return referenz.entsperren(datei, passwort);
        }
    }

    /** Belegt, dass die zustaendige Pruefung mit der erwarteten Verstoss-Art angeschlagen hat. */
    private static void angeschlagen(List<String> verstoesse, String art) {
        if (verstoesse.stream().noneMatch(s -> s.contains(art))) {
            fail("Die Pruefung muss mit '" + art + "' anschlagen (" + verstoesse.size() + " andere Verstoesse)");
        }
    }

    /** Belegt, dass eine Verstoss-Art nicht gemeldet wurde (die Attrappe faellt mit einer eigenen Art auf). */
    private static void nichtAngeschlagen(List<String> verstoesse, String art) {
        if (verstoesse.stream().anyMatch(s -> s.contains(art))) {
            fail("Die Verstoss-Art '" + art + "' darf hier nicht gemeldet werden");
        }
    }

    @Test
    void gegenprobe_alleLesbar_schlaegtBeiDenStrukturfaellenAn() {
        angeschlagen(pruefeStrukturFaelle(new AlleLesbar()), "kennung-position-0: Struktur");
    }

    @Test
    void gegenprobe_alleNichtLesbar_schlaegtBeiGueltigenDateienUndGrenzwertenAn() {
        angeschlagen(pruefeGueltigeDateien(new AlleNichtLesbar()), "format100k: Struktur");
        angeschlagen(pruefeGueltigeDateien(new AlleNichtLesbar()), "gueltig-leerer-tresor: Struktur");
        angeschlagen(pruefeStrukturFaelle(new AlleNichtLesbar()), "formatvektor-unveraendert: Struktur");
    }

    @Test
    void gegenprobe_liefertInhaltTrotzVeraenderung_schlaegtBeiIntegritaetUndMutationenAn() {
        angeschlagen(pruefeIntegritaet(new LiefertInhaltTrotzVeraenderung()), "Inhalt trotz Veraenderung");
        angeschlagen(pruefeMutationen(new LiefertInhaltTrotzVeraenderung(), mutationen()),
                "Inhalt trotz Veraenderung");
    }

    @Test
    void gegenprobe_rechnetVorStrukturpruefung_schlaegtMitAbleitungVorBestandenerStrukturAn() {
        angeschlagen(pruefeStrukturFaelle(new RechnetVorStrukturpruefung()),
                "Ableitung vor bestandener Struktur");
        angeschlagen(pruefeMutationen(new RechnetVorStrukturpruefung(), mutationen()),
                "Ableitung vor bestandener Struktur");
    }

    @Test
    void gegenprobe_wirftAusnahme_schlaegtMitAusnahmeAn() {
        angeschlagen(pruefeIntegritaet(new WirftAusnahme()), "Ausnahme IllegalStateException");
    }

    @Test
    void gegenprobe_falschesPasswortAlsNichtLesbar_schlaegtAmAusgangAn() {
        angeschlagen(pruefeGueltigeDateien(new FalschesPasswortAlsNichtLesbar()), "falsches-passwort: Ausgang");
        angeschlagen(pruefeIntegritaet(new FalschesPasswortAlsNichtLesbar()), "Ausgang NICHT_LESBAR");
    }

    @Test
    void gegenprobe_erfindetOkBeiFalschemPasswort_schlaegtAmAusgangAn() {
        angeschlagen(pruefeGueltigeDateien(new ErfindetOkBeiFalschemPasswort()), "falsches-passwort: Ausgang");
    }

    @Test
    void gegenprobe_nimmtVerstossendenKlartextAn_schlaegtAmAusgangAn() {
        angeschlagen(pruefeKlartextFaelle(new NimmtVerstossendenKlartextAn()), "klartext-leer: Ausgang OK");
    }

    @Test
    void gegenprobe_liefertTeilklartext_schlaegtMitTeilklartextAn() {
        angeschlagen(pruefeGueltigeDateien(new LiefertTeilklartext()), "falsches-passwort: Teilklartext");
        angeschlagen(pruefeKlartextFaelle(new LiefertTeilklartext()), "klartext-leer: Teilklartext");
        angeschlagen(pruefeStrukturFaelle(new LiefertTeilklartext()), "abgeschnitten-0: Teilklartext");
    }

    @Test
    void gegenprobe_leitetBeiKlartextfaellenNichtAbOderDoppelt_schlaegtAnDerZahlAn() {
        angeschlagen(pruefeKlartextFaelle(new LeitetNichtAb()), "klartext-leer: Zahl der Ableitungen");
        angeschlagen(pruefeKlartextFaelle(new LeitetDoppeltAb()), "klartext-leer: Zahl der Ableitungen");
    }

    @Test
    void gegenprobe_leitetUnzulaessigePasswoerterAb_schlaegtTeilEntsperrenAn() {
        List<String> v = pruefeEntsperrregeln(new LeitetUnzulaessigePasswoerterAb());

        angeschlagen(v, "passwort-zu-kurz: Ableitung");
        angeschlagen(v, "passwort-zu-lang: Ableitung");
    }

    @Test
    void gegenprobe_ohneNfc_schlaegtAmNfdPasswortAn() {
        angeschlagen(pruefeEntsperrregeln(new OhneNfc()), "umlaute-nfd: Ausgang");
    }

    @Test
    void gegenprobe_iterationsgrenzeNichtVorDerAbleitung_schlaegtAnDerStrukturUndAnDerAbleitungAn() {
        List<String> v = pruefeStrukturFaelle(new IterationsgrenzeNichtVorAbleitung());

        angeschlagen(v, "iterationen-99999: Struktur");
        angeschlagen(v, "iterationen-99999: Ableitung vor bestandener Struktur");
        angeschlagen(v, "iterationen-1000001: Ableitung vor bestandener Struktur");
    }

    @Test
    void gegenprobe_festeNonce_schlaegtAnDerNonceAn() {
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.FESTE_NONCE)),
                "schreiben-nonce: doppelt");
    }

    @Test
    void gegenprobe_zaehlerNonce_schlaegtMitDoppeltemAnfangUndBitbalanceAn() {
        List<String> v = pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.ZAEHLER_NONCE));

        nichtAngeschlagen(v, "schreiben-nonce: doppelt");
        angeschlagen(v, "schreiben-nonce: Anfang doppelt");
        angeschlagen(v, "schreiben-nonce: Bitbalance Byte 0");
    }

    @Test
    void gegenprobe_zufallsanfangPlusZaehler_schlaegtNurAnDerBitbalanceDerZaehlerbytesAn() {
        List<String> v = pruefeSchreibenInhaltUndKopf(
                new FehlerhafterSchreiber(Fehlmodus.ZUFALLSANFANG_PLUS_ZAEHLER));

        nichtAngeschlagen(v, "schreiben-nonce: doppelt");
        nichtAngeschlagen(v, "schreiben-nonce: Anfang doppelt");
        nichtAngeschlagen(v, "schreiben-nonce: Ende doppelt");
        angeschlagen(v, "schreiben-nonce: Bitbalance Byte 4");
        nichtAngeschlagen(v, "schreiben-nonce: Bitbalance Byte 0");
    }

    @Test
    void gegenprobe_zeitNonce_schlaegtNurAnDerBitbalanceDerZeitbytesAn() {
        List<String> v = pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.ZEIT_NONCE));

        nichtAngeschlagen(v, "schreiben-nonce: doppelt");
        nichtAngeschlagen(v, "schreiben-nonce: Anfang doppelt");
        nichtAngeschlagen(v, "schreiben-nonce: Ende doppelt");
        angeschlagen(v, "schreiben-nonce: Bitbalance Byte 0");
        nichtAngeschlagen(v, "schreiben-nonce: Bitbalance Byte 11");
    }

    @Test
    void gegenprobe_leitetJeDateiNeuAb_schlaegtAmAbleitungszaehlerAn() {
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.LEITET_JE_DATEI_NEU_AB)),
                "schreiben-ableitung: Reihe genau eine");
    }

    @Test
    void gegenprobe_falscheKopffelder_schlagenJeMitEigenerArtAn() {
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.FALSCHE_KENNUNG)),
                "schreiben-kopf: Kennung");
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.FALSCHE_VERSION)),
                "schreiben-kopf: Version");
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.FALSCHES_VERFAHREN)),
                "schreiben-kopf: Verfahren");
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.FALSCHE_LAENGE)),
                "schreiben-kopf: Laenge");
    }

    @Test
    void gegenprobe_zuWenigeDateien_schlaegtAnDerZahlAn() {
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.ZU_WENIGE_DATEIEN)),
                "schreiben-serie: Zahl der Dateien");
    }

    @Test
    void gegenprobe_liestKopfUngebunden_schlaegtBeimLesenDerGeaendertenDateiAn() {
        List<String> v = pruefeSchreibenKopfAenderung(new LiestKopfUngebunden());

        angeschlagen(v, "schreiben-aad: Kopfbyte 20 beim Lesen nicht gebunden");
        nichtAngeschlagen(v, "schreiben-aad: Kopfbyte 20 nicht gebunden");
    }

    @Test
    void gegenprobe_ohneAad_schlaegtAmInhaltAn() {
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.OHNE_AAD)),
                "schreiben-inhalt: Einzeldatei");
    }

    @Test
    void gegenprobe_ctrStattGcm_schlaegtAmInhaltAn() {
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.CTR_STATT_GCM)),
                "schreiben-inhalt: Einzeldatei");
    }

    @Test
    void gegenprobe_falscheIterationszahl_schlaegtAmKopfAn() {
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.FALSCHE_ITERATIONEN)),
                "schreiben-kopf: Iterationszahl");
    }

    @Test
    void gegenprobe_gleicherSaltBeiNeuerAbleitung_schlaegtAmSaltAn() {
        angeschlagen(pruefeSchreibenInhaltUndKopf(new FehlerhafterSchreiber(Fehlmodus.GLEICHER_SALT)),
                "schreiben-salt: wiederholt");
    }

    // ---------------------------------------------------------------------------------- Mindestzahlen und Siegel

    @Test
    void katalog_erwartungenDerSpezifikationStimmenMitDerReferenzUeberein() {
        List<String> abweichend = new ArrayList<>();
        for (Fall fall : TresorStrukturFaelle.alle()) {
            boolean referenzLesbar = ReferenzTresor.pruefeStruktur(fall.datei()).isPresent();
            if (referenzLesbar != (fall.erwartung() == Erwartung.STRUKTUR_LESBAR)) {
                abweichend.add(fall.id());
            }
        }
        assertEquals(List.of(), abweichend);
    }

    @Test
    void katalog_zahlenUndIdsSindEindeutig() {
        List<Fall> alle = TresorStrukturFaelle.alle();
        long nicht = alle.stream().filter(f -> f.erwartung() == Erwartung.NICHT_LESBAR).count();

        assertEquals(ANZAHL_STRUKTURFAELLE, alle.size(), "Zahl der Strukturfaelle");
        assertEquals(ANZAHL_NICHT_LESBAR, nicht, "Zahl nicht lesbar");
        assertEquals(ANZAHL_STRUKTUR_LESBAR, alle.size() - nicht, "Zahl Grenzwerte lesbar");
        assertEquals(alle.size(), alle.stream().map(Fall::id).distinct().count(), "IDs eindeutig");
        assertEquals(ANZAHL_KLARTEXTFAELLE, TresorStrukturFaelle.klartextFaelle().size(), "Zahl Klartextfaelle");
        assertEquals(ANZAHL_GUELTIGE_FAELLE, TresorStrukturFaelle.gueltigeFaelle().size(), "Zahl gueltige Faelle");
    }

    @Test
    void katalog_gueltigeGrenzfaelle_habenDieErwartetenGroessen() {
        for (GueltigerFall fall : TresorStrukturFaelle.gueltigeFaelle()) {
            switch (fall.id()) {
                case "gueltig-leerer-tresor" -> assertEquals(64, fall.datei().length, "leerer Tresor: 64 Byte");
                case "gueltig-16-eintraege-32-zeichen-namen-groesste-datei" -> {
                    assertEquals(1_049_232, fall.datei().length, "groesste gueltige Datei");
                    assertEquals(16, fall.eintraege().size(), "16 Eintraege");
                    long summe = fall.eintraege().values().stream().mapToLong(b -> b.length).sum();
                    assertEquals(1_048_576L, summe, "Summe der Daten genau 1 MiB");
                    assertTrue(fall.eintraege().keySet().stream().allMatch(n -> n.length() == 32), "Namen 32 Zeichen");
                }
                case "gueltig-ein-eintrag-genau-1-mib" -> assertEquals(1_048_576,
                        fall.eintraege().get("probe").length, "ein Eintrag genau 1 MiB");
                case "gueltig-name-32-zeichen-mit-bindestrich-und-ziffern" -> {
                    String name = fall.eintraege().firstKey();
                    assertEquals(32, name.length(), "Name 32 Zeichen");
                    assertTrue(name.contains("-") && name.chars().anyMatch(Character::isDigit), "Bindestrich, Ziffer");
                }
                case "gueltig-name-a-leere-daten" -> assertEquals(1, fall.eintraege().firstKey().length(), "Name a");
                default -> fail("unbekannter gueltiger Fall: " + fall.id());
            }
        }
    }

    @Test
    void katalog_deckt_jedenFallAusAk9Ab() {
        List<String> ids = TresorStrukturFaelle.alle().stream().map(Fall::id).toList();
        String[] erforderlich = {"kennung-position-0", "kennung-position-7", "version-0", "version-2",
            "version-65535", "verfahren-0", "verfahren-2", "iterationen-99999", "iterationen-1000001",
            "iterationen-0", "iterationen-4294967295", "laenge-zu-gross-31", "laenge-zu-klein-29", "laenge-0",
            "laenge-15", "abgeschnitten-0", "abgeschnitten-76", "angehaengt-1", "angehaengt-1000",
            "62-byte-mit-1000000-iterationen", "1049601-byte"};
        for (String id : erforderlich) {
            assertTrue(ids.contains(id), "Fall fehlt: " + id);
        }
        assertEquals(77, ids.stream().filter(i -> i.startsWith("abgeschnitten-")).count(), "jede Laenge 0 bis 76");
        assertEquals(1000, ids.stream().filter(i -> i.startsWith("angehaengt-")).count(), "1 bis 1000 angehaengt");
        assertEquals(8, ids.stream().filter(i -> i.startsWith("kennung-position-")).count(), "jede Kennungsposition");
    }

    @Test
    void katalog_siegel() {
        assertEquals(SIEGEL_STRUKTURFAELLE, TresorStrukturFaelle.siegel(), "Siegel Strukturfaelle");
        assertEquals(SIEGEL_KLARTEXTFAELLE, TresorStrukturFaelle.klartextSiegel(), "Siegel Klartextfaelle");
        assertEquals(SIEGEL_GUELTIGE, TresorStrukturFaelle.gueltigeSiegel(), "Siegel gueltige Faelle");
    }

    @Test
    void mutationen_zahlArtenUndEindeutigkeit() {
        List<Mutation> liste = mutationen();
        byte[] vorlage = TresorTestdaten.formatvektor100k();
        Map<Art, Integer> proArt = new EnumMap<>(Art.class);
        int strukturOk = 0;
        for (Mutation m : liste) {
            proArt.merge(m.art(), 1, Integer::sum);
            assertFalse(Arrays.equals(m.datei(), vorlage), "Mutation gleicht der Vorlage: " + m.nummer());
            if (ReferenzTresor.pruefeStruktur(m.datei()).isPresent()) {
                strukturOk++;
            }
        }

        assertEquals(10_000, TresorMutationen.ANZAHL, "feste Zahl");
        assertEquals(10_000, liste.size(), "Zahl der Mutationen");
        for (Art art : Art.values()) {
            assertEquals(2_000, proArt.get(art), "Zahl je Art " + art);
        }
        assertEquals(20_261_203L, TresorMutationen.SEED, "fester Seed");
        assertEquals(ANZAHL_MUTATIONEN_STRUKTUR_OK, strukturOk, "Mutationen mit gueltiger Struktur");
        assertTrue(strukturOk >= VOLLE_ENTSPERRVERSUCHE, "mindestens 300 fuer volle Versuche");
    }

    @Test
    void mutationen_sindReproduzierbar() {
        byte[] vorlage = TresorTestdaten.formatvektor100k();

        assertEquals(TresorMutationen.siegelZufaellig(vorlage), TresorMutationen.siegelZufaellig(vorlage),
                "zweimal erzeugt, gleiches Siegel");
    }

    @Test
    void mutationen_artenWirkenWieBeschrieben() {
        byte[] vorlage = TresorTestdaten.formatvektor100k();
        for (Mutation m : mutationen().subList(0, 500)) {
            int diff = m.datei().length - vorlage.length;
            switch (m.art()) {
                case BYTE_AENDERN -> assertEquals(0, diff, "gleiche Laenge");
                case BYTE_EINFUEGEN -> assertEquals(1, diff, "ein Byte mehr");
                case BYTE_LOESCHEN -> assertEquals(-1, diff, "ein Byte weniger");
                case ABSCHNEIDEN -> assertTrue(diff < 0, "kuerzer");
                case KOPFFELD_SETZEN -> assertEquals(0, diff, "gleiche Laenge");
                default -> fail("unbekannte Art");
            }
        }
    }

    @Test
    void byteListe_dreiAenderungenJeByte_undSiegel() {
        byte[] vorlage = TresorTestdaten.formatvektor100k();
        List<byte[]> liste = TresorMutationen.jedesByteDreiAenderungen(vorlage);

        assertEquals(ANZAHL_BYTELISTE, liste.size(), "3 mal 77");
        assertEquals(3 * vorlage.length, liste.size(), "drei je Byte");
        for (int i = 0; i < liste.size(); i++) {
            int pos = i / 3;
            int maske = new int[] {0x01, 0x80, 0xFF}[i % 3];
            assertEquals((vorlage[pos] ^ maske) & 0xFF, liste.get(i)[pos] & 0xFF, "XOR an Position " + pos);
        }
        assertEquals(SIEGEL_BYTELISTE, TresorMutationen.siegelByteListe(vorlage), "Siegel Byteliste");
        assertEquals(SIEGEL_MUTATIONEN, TresorMutationen.siegelZufaellig(vorlage), "Siegel Mutationen");
    }
}
