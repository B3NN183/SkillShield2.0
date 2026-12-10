package de.skillshield.core.recognizer.geheimnis.standoracle;

import de.skillshield.core.model.Finding;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Vereinigt zwei Kandidatenlisten eines Geheimnis-Erkenners (T-7: Kontextregel und Formen des
 * {@link TokenRecognizer}; T-8: Kontextregel und {@link Verbindungsregel}). Beide Listen sind aufsteigend und je
 * ueberlappungsfrei; das Ergebnis ist es auch. Die Kandidaten der Basis ({@code kontext}) bleiben feldgleich, ausser
 * einer mit genau dem Bereich eines Kandidaten der zweiten Liste ({@code andere}): er wird durch diesen ersetzt
 * (gleicher Typ, gleicher Bereich, die Position bleibt geschuetzt; die Konfidenz der zweiten Liste ist nie kleiner).
 * Ein Kandidat der zweiten Liste wird sonst auf die Teile ausserhalb aller Basis-Kandidaten zugeschnitten (ohne
 * Kuerzung, damit keine Position frei wird). Ein Durchlauf ueber beide Listen, linear.
 */
final class Vereinigung {

    private Vereinigung() {
    }

    /** Die Vereinigung, unveraenderlich, aufsteigend und ueberlappungsfrei. */
    static List<Finding> vereinige(String text, List<Finding> kontext, List<Finding> andere) {
        boolean[] ersetzt = new boolean[kontext.size()];
        List<Finding> neu = new ArrayList<>(andere.size());
        int k = 0;
        for (Finding form : andere) {
            while (k < kontext.size() && kontext.get(k).end() <= form.start()) {
                k++;
            }
            int ab = form.start();
            int j = k;
            boolean gleich = false;
            while (j < kontext.size() && kontext.get(j).start() < form.end()) {
                Finding kf = kontext.get(j);
                if (kf.start() == form.start() && kf.end() == form.end()) {
                    ersetzt[j] = true;
                    gleich = true;
                    break;
                }
                if (kf.start() > ab) {
                    neu.add(stueck(text, form, ab, kf.start()));
                }
                ab = Math.max(ab, kf.end());
                j++;
            }
            if (gleich) {
                neu.add(form);
            } else if (ab < form.end()) {
                neu.add(stueck(text, form, ab, form.end()));
            }
        }
        List<Finding> ergebnis = new ArrayList<>(kontext.size() + neu.size());
        for (int i = 0; i < kontext.size(); i++) {
            if (!ersetzt[i]) {
                ergebnis.add(kontext.get(i));
            }
        }
        ergebnis.addAll(neu);
        ergebnis.sort(Comparator.comparingInt(Finding::start));
        return List.copyOf(ergebnis);
    }

    private static Finding stueck(String text, Finding form, int von, int bis) {
        if (von == form.start() && bis == form.end()) {
            return form;
        }
        return new Finding(form.type(), text.substring(von, bis), von, bis, form.confidence(), form.source());
    }
}
