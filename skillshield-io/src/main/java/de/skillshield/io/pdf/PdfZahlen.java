package de.skillshield.io.pdf;

import de.skillshield.io.Ablehnung;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Die Zaehler der Datei fuer den Bericht (datei-import-pdf D-20, N-37; AK-7, AK-27): Links, Kommentare, Formularfelder,
 * ausgefuellte Felder, Anhaenge, Ebenen und Lesezeichen, dazu die Knoten der eigenen Durchlaeufe, die zusammen
 * {@code MAX_OBJEKTE} (100 000) nicht ueberschreiten duerfen (M-10, G-72). Ohne Bibliothek; {@code PdfLeser} fuellt die
 * Zaehler aus den COS-Schluesseln. {@code toString} nennt nur Zahlen.
 */
final class PdfZahlen {

    private final PdfBudget.Takt takt;
    private int knoten;
    int links;
    int kommentare;
    int felder;
    int ausgefuellt;
    int anhaenge;
    int ebenen;
    int lesezeichen;

    PdfZahlen(PdfBudget.Takt takt) {
        this.takt = takt;
    }

    /** Zaehlt einen Knoten eines Durchlaufs (und einen Schritt der Frist); der {@code MAX_OBJEKTE + 1}. ist M-10. */
    void knoten() {
        takt.schritt();
        if (++knoten > PdfVorpruefung.MAX_OBJEKTE) {
            throw new PdfLeser.Abbruch(Ablehnung.ARCHIVGRENZEN);
        }
    }

    /**
     * Der gemeinsame iterative Durchlauf von Feldbaum, Namensbaum und Gliederung: jeder Knoten zaehlt (M-10), kommt er
     * wieder (nach {@code schluessel}, Identitaet) oder ist die Tiefe ueber {@code MAX_BAUMTIEFE}, ist das M-7;
     * {@code besuch} zaehlt und liefert die Folgeknoten.
     */
    <K> void durchlauf(List<K> start, ToIntFunction<K> tiefe, Function<K, Object> schluessel,
            Function<K, List<K>> besuch) {
        Set<Object> besucht = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<K> offen = new ArrayDeque<>(start);
        while (!offen.isEmpty()) {
            K k = offen.pop();
            knoten();
            if (!besucht.add(schluessel.apply(k)) || tiefe.applyAsInt(k) > PdfLeser.MAX_BAUMTIEFE) {
                throw new PdfLeser.Abbruch(Ablehnung.UNGUELTIG);
            }
            besuch.apply(k).forEach(offen::push);
        }
    }

    /**
     * Tiefensuche ueber {@code kanten}: ein Knoten, der auf dem aktuellen Pfad wiederkehrt, ist M-7 (N-2.5, G-82);
     * fertig besuchte Knoten werden nicht erneut betreten (linear); jeder Schritt prueft die Frist.
     */
    static <K> void kreisfrei(List<K> starts, Function<K, List<K>> kanten, PdfBudget.Takt takt) {
        Map<K, Boolean> zustand = new IdentityHashMap<>();
        for (K start : starts) {
            if (zustand.containsKey(start)) {
                continue;
            }
            Deque<K> pfad = new ArrayDeque<>();
            Deque<Iterator<K>> iter = new ArrayDeque<>();
            zustand.put(start, Boolean.TRUE);
            pfad.push(start);
            iter.push(kanten.apply(start).iterator());
            while (!iter.isEmpty()) {
                takt.schritt();
                Iterator<K> it = iter.peek();
                if (!it.hasNext()) {
                    iter.pop();
                    zustand.put(pfad.pop(), Boolean.FALSE);
                    continue;
                }
                K n = it.next();
                Boolean z = zustand.get(n);
                if (Boolean.TRUE.equals(z)) {
                    throw new PdfLeser.Abbruch(Ablehnung.UNGUELTIG);
                }
                if (z == null) {
                    zustand.put(n, Boolean.TRUE);
                    pfad.push(n);
                    iter.push(kanten.apply(n).iterator());
                }
            }
        }
    }

    /**
     * Ordnet eine Anmerkung nach ihrem Untertyp ein (D-20): {@code Link} ist ein Link, {@code FileAttachment} ein
     * Anhang, jede andere ausser {@code Widget} und {@code Popup} ein Kommentar oder eine Anmerkung.
     */
    void anmerkung(String untertyp) {
        if ("Link".equals(untertyp)) {
            links++;
        } else if ("FileAttachment".equals(untertyp)) {
            anhaenge++;
        } else if (!"Widget".equals(untertyp) && !"Popup".equals(untertyp)) {
            kommentare++;
        }
    }

    @Override
    public String toString() {
        return "PdfZahlen[links=" + links + ", kommentare=" + kommentare + ", felder=" + felder + ", ausgefuellt="
                + ausgefuellt + ", anhaenge=" + anhaenge + ", ebenen=" + ebenen + ", lesezeichen=" + lesezeichen
                + "]";
    }
}
