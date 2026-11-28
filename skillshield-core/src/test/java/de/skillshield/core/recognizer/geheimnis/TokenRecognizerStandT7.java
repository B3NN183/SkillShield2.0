package de.skillshield.core.recognizer.geheimnis;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.Recognizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Eingefrorene Kopie des {@code TokenRecognizer} im Stand {@code ge-t7-formen} (Plan geheimnisse-erkennung, T-8): die
 * Methoden {@code detect}, {@code vereinige} und {@code stueck} sind woertlich der Quelltext von T-7 (nur der Aufruf
 * der Durchgaenge heisst {@link ZweiDurchgaengeStandT6}, die woertliche Kopie der Durchgaenge, die zwischen
 * {@code ge-t6-token} und {@code ge-t7-formen} unveraendert blieben; die Formen liest die unveraenderte
 * {@code TokenFormen}). Der Javadoc des Stands T-7 ist hier nicht wiederholt. Sie ist oeffentlich, damit Tests
 * ausserhalb des Pakets den Stand T-7 als Massstab nutzen koennen. Nicht aendern.
 */
public final class TokenRecognizerStandT7 implements Recognizer {

    @Override
    public List<Finding> detect(String text) {
        Objects.requireNonNull(text, "text");
        List<Finding> kontext = ZweiDurchgaengeStandT6.finde(text, Art.TOKEN);
        List<Finding> formen = TokenFormen.finde(text);
        if (formen.isEmpty()) {
            return kontext;
        }
        return vereinige(text, kontext, formen);
    }

    /**
     * Vereinigt zwei aufsteigende, je ueberlappungsfreie Listen: Kontext-Kandidaten bleiben feldgleich, ausser einer
     * mit genau dem Bereich eines Formen-Kandidaten (er wird durch diesen ersetzt); ein Formen-Kandidat wird auf die
     * Teile ausserhalb aller Kontext-Kandidaten zugeschnitten (ohne Kuerzung). Ein Durchlauf ueber beide Listen.
     */
    private static List<Finding> vereinige(String text, List<Finding> kontext, List<Finding> formen) {
        boolean[] ersetzt = new boolean[kontext.size()];
        List<Finding> neu = new ArrayList<>(formen.size());
        int k = 0;
        for (Finding form : formen) {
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
