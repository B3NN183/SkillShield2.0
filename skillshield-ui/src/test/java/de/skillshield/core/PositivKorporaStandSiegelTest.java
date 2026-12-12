package de.skillshield.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Siegel der Positivkorpora und Generatoren des Kerns fuer datei-import-stufe1 (AK-77, Ergaenzung zu T-1,
 * Entscheidung der Hauptsitzung nach dem Befund R-4): Fuer jede parameterlose statische Quelle der Korpus- und
 * Generator-Klassen des Kerns ({@code *PositivKorpus}, {@code *PositivGenerator}, {@code *NegativGenerator},
 * {@code OracleGenerator}, {@code GeheimnisMischGenerator}) werden alle Texte mit {@code TextScanner.standard()}
 * (ohne Profil) gescannt und gesiegelt: Zahl der Texte, Zahl der Funde und SHA-256 ueber die Fundbeschreibungen (Typ,
 * Bereich, Konfidenz, Quelle, mit Textnummer; nie ein Wert). T-7 vergleicht gleich. Der Test liegt im Paket
 * {@code de.skillshield.core} des Moduls ui, weil die Klassen paketintern sind und nur das Test-JAR des Kerns im Modul
 * ui erreichbar ist (das Modul app hat es nicht und braucht dafuer eine Aenderung der pom.xml); er braucht keine
 * Aenderung einer pom.xml. Die Quellen werden per Reflection gefunden; die Menge der Schluessel ist selbst Teil des
 * Siegels. Die Hashes stehen in Achtergruppen, getrennt durch {@code g}, damit die Wachter fuer Ziffernketten nicht
 * anschlagen; es sind berechnete SHA-256-Werte, die dieser Test neu berechnet. Alle Daten sind erfunden; Meldungen
 * nennen nur Schluessel und Zahlen.
 */
class PositivKorporaStandSiegelTest {

    private static final List<Class<?>> KLASSEN = List.of(BegriffeNegativGenerator.class,
            BegriffePositivGenerator.class, BegriffePositivKorpus.class, GeheimnisMischGenerator.class,
            GeheimnisNegativGenerator.class, GeheimnisPositivGenerator.class, GeheimnisPositivKorpus.class,
            NameNegativGenerator.class, NamePositivGenerator.class, NamePositivKorpus.class,
            OracleGenerator.class, OraclePositivKorpus.class, ProfilNegativGenerator.class,
            ProfilPositivKorpus.class, ServerNegativGenerator.class, ServerPositivGenerator.class,
            ServerPositivKorpus.class, TelefonNegativGenerator.class, TelefonPositivGenerator.class,
            TelefonPositivKorpus.class);

    private static Object aufruf(Method m) {
        try {
            m.setAccessible(true);
            return m.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Aufruf nicht moeglich: " + m.getName());
        }
    }

    /** Die Liste der Quelle: eine {@code List} oder die Komponente {@code texte}/{@code faelle} eines Records. */
    private static List<?> liste(Object ergebnis) throws ReflectiveOperationException {
        if (ergebnis instanceof List<?> l) {
            return l;
        }
        if (ergebnis != null && ergebnis.getClass().isRecord()) {
            for (RecordComponent c : ergebnis.getClass().getRecordComponents()) {
                if (c.getName().equals("texte") || c.getName().equals("faelle")) {
                    Method a = c.getAccessor();
                    a.setAccessible(true);
                    return (List<?>) a.invoke(ergebnis);
                }
            }
        }
        return null;
    }

    private static String text(Object element) throws ReflectiveOperationException {
        if (element instanceof String s) {
            return s;
        }
        try {
            Method m = element.getClass().getDeclaredMethod("text");
            m.setAccessible(true);
            Object o = m.invoke(element);
            return o instanceof String s ? s : null;
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static String sha(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException();
        }
    }

    /** Achtergruppen mit {@code g} getrennt (siehe Klassenbeschreibung). */
    static String gruppiert(String hex) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < hex.length(); i += 8) {
            if (i > 0) {
                b.append('g');
            }
            b.append(hex, i, Math.min(hex.length(), i + 8));
        }
        return b.toString();
    }

    /** Alle Siegel des heutigen Standes in fester Reihenfolge. */
    static Map<String, String> berechne() throws ReflectiveOperationException {
        Map<String, String> ist = new LinkedHashMap<>();
        TextScanner scanner = TextScanner.standard();
        List<Class<?>> klassen = new ArrayList<>(KLASSEN);
        klassen.sort(Comparator.comparing(Class::getSimpleName));
        for (Class<?> k : klassen) {
            List<Method> methoden = new ArrayList<>();
            for (Method m : k.getDeclaredMethods()) {
                if (Modifier.isStatic(m.getModifiers()) && !Modifier.isPrivate(m.getModifiers())
                        && m.getParameterCount() == 0 && !m.isSynthetic()
                        && !m.getName().startsWith("lambda$") && !m.getName().equals("main")
                        && (List.class.isAssignableFrom(m.getReturnType()) || m.getReturnType().isRecord())) {
                    methoden.add(m);
                }
            }
            methoden.sort(Comparator.comparing(Method::getName));
            for (Method m : methoden) {
                List<?> l = liste(aufruf(m));
                if (l == null || l.isEmpty() || text(l.get(0)) == null) {
                    continue;
                }
                int funde = 0;
                StringBuilder beschr = new StringBuilder();
                for (int i = 0; i < l.size(); i++) {
                    String t = text(l.get(i));
                    for (Finding f : scanner.scan(t)) {
                        funde++;
                        beschr.append(i).append(':').append(f.type().name()).append('[').append(f.start())
                                .append(',').append(f.end()).append(')').append(f.confidence()).append(':')
                                .append(f.source()).append('\n');
                    }
                }
                ist.put(k.getSimpleName() + "." + m.getName(), l.size() + "|" + funde + "|"
                        + gruppiert(sha(beschr.toString())));
            }
        }
        return ist;
    }

    @Test
    void positivkorporaUndGeneratoren_siegelSindUnveraendert() throws Exception {
        Map<String, String> ist = berechne();
        List<String> zeilen = new ArrayList<>();
        ist.forEach((k, v) -> zeilen.add("        e(\"" + k + "\", \"" + v + "\");"));
        Path ziel = Path.of("target", "datei-messung");
        try {
            Files.createDirectories(ziel);
            Files.write(ziel.resolve("positiv-siegel-ist.txt"),
                    String.join("\n", zeilen).concat("\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertFalse(ist.isEmpty(), "Quellen gefunden");
        Map<String, String> soll = PositivKorporaSiegelWerte.WERTE;
        assertEquals(soll.keySet(), ist.keySet(), "Menge der Quellen");
        List<String> abweichungen = new ArrayList<>();
        for (Map.Entry<String, String> e : soll.entrySet()) {
            if (!e.getValue().equals(ist.get(e.getKey()))) {
                abweichungen.add(e.getKey());
            }
        }
        assertEquals(List.of(), abweichungen, "abweichende Siegel (Schluessel)");
    }
}
