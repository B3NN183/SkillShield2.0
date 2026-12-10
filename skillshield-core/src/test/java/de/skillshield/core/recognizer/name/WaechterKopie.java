package de.skillshield.core.recognizer.name;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Liest die unabhaengige Kopie der Ausloeserlisten aus {@code NamenWaechterTest} (Plan 6.2: "Produktliste ist
 * Teilmenge der Waechter-Kopie"). Der Waechter steht im Paket {@code de.skillshield.core} und ist paketintern; der
 * Test im Paket des Produkts liest die Felder deshalb per Reflexion. Die Listen im Waechter werden dadurch nicht
 * veraendert und nicht beruehrt.
 */
final class WaechterKopie {

    private WaechterKopie() {
    }

    private static Object feld(String name) {
        try {
            Class<?> klasse = Class.forName("de.skillshield.core.NamenWaechterTest");
            Field f = klasse.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Waechter-Kopie nicht lesbar: " + name);
        }
    }

    /** Die Ausloeserlisten des Waechters je Art (Name der Art, Eintraege kleingeschrieben). */
    static Map<String, List<String>> ausloeser() {
        Map<String, List<String>> ergebnis = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) feld("AUSLOESER")).entrySet()) {
            ergebnis.put(e.getKey().toString(), toStrings((List<?>) e.getValue()));
        }
        return ergebnis;
    }

    /** Die Titel des Waechters. */
    static List<String> titel() {
        return toStrings((List<?>) feld("TITEL"));
    }

    private static List<String> toStrings(List<?> liste) {
        return liste.stream().map(Object::toString).toList();
    }
}
