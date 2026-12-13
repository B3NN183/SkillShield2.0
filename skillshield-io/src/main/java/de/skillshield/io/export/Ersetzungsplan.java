package de.skillshield.io.export;

import de.skillshield.core.model.Finding;
import de.skillshield.core.model.FindingType;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PlaceholderSyntax;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Berechnet die Ersetzungen fuer eine Office-Datei (datei-import-stufe1 T-5, D-22; AK-49, AK-61): Bereiche ueber dem
 * Gesamttext der Einheiten, die zusammen genau den Text aus Bereich 3 ergeben. Die Datei wird so nie aus einem
 * eigenen Textvergleich gebaut, sondern aus diesen Bereichen.
 *
 * <p><b>Vorwaerts ({@link #ausAuswahl}).</b> Die angewaehlten Funde, je mit dem Platzhalter, den die Zuordnung fuer
 * Typ und Originalwert nennt, dazu die Token in den Luecken, die der Literalschutz des {@code Pseudonymizer} als
 * {@code TEXT} schuetzt (dieselbe Regel: zuerst mit den Typen der Funde tokenisieren, bei einem Treffer {@code TEXT}
 * dazunehmen und neu tokenisieren). <b>Pflichtprobe:</b> Die Bereiche, auf den Text angewandt, muessen genau
 * Bereich 3 ergeben; sonst wird nicht gespeichert (M-17). Eine Abweichung vom {@code Pseudonymizer} kann damit nur zu
 * "nicht gespeichert" fuehren, nie zu einer falschen Datei.
 *
 * <p><b>Rueckwaerts ({@link #ausPlatzhaltern}).</b> Jeder bekannte Platzhalter im Text wird durch seinen
 * Originalwert ersetzt, wie {@code Reidentifier.restore}. Ein Platzhalter, auch einer, der in der Datei ueber mehrere
 * Textabschnitte verteilt ist, liegt im Gesamttext zusammenhaengend (er enthaelt nie {@code \n}).
 *
 * <p>Alle Schritte sind linear in Text und Zahl der Funde; es gibt keinen regulaeren Ausdruck. Ausnahmen tragen nur
 * den Aufzaehlungswert (D-27). Ein Fund ueber zwei Einheiten oder eine Trennstelle ist nicht ersetzbar (D-4, D-20;
 * Grenzen G-3, G-20); dass die Abschnittsgrenzen nach der Rueckuebersetzung nicht wiederkommen, ist G-7.
 */
public final class Ersetzungsplan {

    private Ersetzungsplan() {
    }

    /**
     * Die Ersetzungen fuer die angewaehlten Funde.
     *
     * @param text        der Gesamttext der Einheiten, auf den sich die Funde beziehen
     * @param angewaehlt  die angewaehlten Funde, ohne Ueberlappung
     * @param zuordnung   die Zuordnung des gueltigen Scans (zu Bereich 3)
     * @param bereich3    der Text aus Bereich 3 ({@code text} mit den Funden als Platzhalter)
     * @return die Ersetzungen aufsteigend nach Anfang
     * @throws DateiAbgelehnt M-17, wenn die Pflichtprobe scheitert oder ein Platzhalter nicht gefunden wird
     */
    public static List<Ersetzung> ausAuswahl(String text, List<Finding> angewaehlt, PlaceholderMapping zuordnung,
            String bereich3) throws DateiAbgelehnt {
        List<Finding> sortiert = new ArrayList<>(angewaehlt);
        sortiert.sort(Comparator.comparingInt(Finding::start).thenComparingInt(Finding::end));
        for (int i = 0; i < sortiert.size(); i++) {
            Finding f = sortiert.get(i);
            boolean ueberlappt = i > 0 && f.start() < sortiert.get(i - 1).end();
            if (ueberlappt || f.end() > text.length()
                    || !text.regionMatches(f.start(), f.originalValue(), 0, f.originalValue().length())) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
            }
        }
        Map<String, String> platzhalter = rueckwaerts(zuordnung);
        Set<String> bekannt = literalTypen(text, sortiert);
        List<Ersetzung> plan = new ArrayList<>();
        int pos = 0;
        for (Finding f : sortiert) {
            luecke(text, pos, f.start(), bekannt, platzhalter, plan);
            plan.add(new Ersetzung(f.start(), f.end(), nachschlagen(platzhalter, f.type().name(), f.originalValue())));
            pos = f.end();
        }
        luecke(text, pos, text.length(), bekannt, platzhalter, plan);
        probe(text, plan, bereich3);
        return plan;
    }

    /**
     * Die Ersetzungen fuer die Rueckuebersetzung: jeder Platzhalter im Text, den die Zuordnung kennt, wird durch
     * seinen Originalwert ersetzt; unbekannte und beschaedigte bleiben stehen.
     *
     * @param text      der Text (Gesamttext der Einheiten)
     * @param zuordnung die Zuordnung der Sitzung
     * @return die Ersetzungen aufsteigend nach Anfang
     */
    public static List<Ersetzung> ausPlatzhaltern(String text, PlaceholderMapping zuordnung) {
        List<Ersetzung> plan = new ArrayList<>();
        for (PlaceholderSyntax.Token t : PlaceholderSyntax.tokenize(text, 0, text.length(),
                zuordnung.typeNames())) {
            if (t.kind() == PlaceholderSyntax.Token.Kind.PLATZHALTER) {
                zuordnung.resolve(t.canonical()).ifPresent(original -> plan.add(new Ersetzung(t.start(), t.end(),
                        original)));
            }
        }
        return plan;
    }

    /** Die Typnamen, mit denen die Luecken tokenisiert werden; {@code null}: kein Literalschutz noetig. */
    private static Set<String> literalTypen(String text, List<Finding> sortiert) {
        Set<String> bekannt = new HashSet<>();
        for (Finding f : sortiert) {
            bekannt.add(f.type().name());
        }
        int pos = 0;
        boolean gefunden = false;
        for (Finding f : sortiert) {
            if (!PlaceholderSyntax.tokenize(text, pos, f.start(), bekannt).isEmpty()) {
                gefunden = true;
                break;
            }
            pos = f.end();
        }
        if (!gefunden && PlaceholderSyntax.tokenize(text, pos, text.length(), bekannt).isEmpty()) {
            return null;
        }
        bekannt.add(FindingType.TEXT.name());
        return bekannt;
    }

    private static void luecke(String text, int von, int bis, Set<String> bekannt, Map<String, String> platzhalter,
            List<Ersetzung> plan) throws DateiAbgelehnt {
        if (bekannt == null) {
            return;
        }
        for (PlaceholderSyntax.Token t : PlaceholderSyntax.tokenize(text, von, bis, bekannt)) {
            plan.add(new Ersetzung(t.start(), t.end(),
                    nachschlagen(platzhalter, FindingType.TEXT.name(), text.substring(t.start(), t.end()))));
        }
    }

    /** Typ und Originalwert zum Platzhalter; der Schluessel trennt mit einem Nullzeichen (kommt in Typen nie vor). */
    private static Map<String, String> rueckwaerts(PlaceholderMapping zuordnung) {
        Map<String, String> karte = new HashMap<>();
        for (String p : zuordnung.placeholders()) {
            int unter = p.lastIndexOf('_');
            String typ = p.substring(2, unter);
            zuordnung.resolve(p).ifPresent(wert -> karte.put(typ + '\u0000' + wert, p));
        }
        return karte;
    }

    private static String nachschlagen(Map<String, String> karte, String typ, String wert) throws DateiAbgelehnt {
        String p = karte.get(typ + '\u0000' + wert);
        if (p == null) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
        return p;
    }

    /** Pflichtprobe (D-22): Die Bereiche angewandt ergeben genau Bereich 3. */
    private static void probe(String text, List<Ersetzung> plan, String bereich3) throws DateiAbgelehnt {
        StringBuilder sb = new StringBuilder(bereich3.length());
        int pos = 0;
        for (Ersetzung r : plan) {
            if (r.start() < pos) {
                throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
            }
            sb.append(text, pos, r.start()).append(r.neu());
            pos = r.ende();
        }
        sb.append(text, pos, text.length());
        if (!sb.toString().equals(bereich3)) {
            throw new DateiAbgelehnt(Ablehnung.NICHT_GESPEICHERT);
        }
    }
}
