package de.skillshield.ui.logik;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Attrappen und Hilfen der Dateitests (datei-import-stufe1 T-3): Dialoge mit festen Antworten, die nie einen Dialog
 * zeigen, und der synchrone Ablauf der Hintergrundarbeit. Alle Pfade zeigen in Testordner ({@code @TempDir}), nie in
 * den Benutzerbereich. Nur synthetische Daten.
 */
final class DateiAttrappen {

    private DateiAttrappen() {
    }

    /** Dialoge mit festen Antworten; merkt sich Fragen, Vorschläge, Fehlertexte und die Zahl der Auswahl-Aufrufe. */
    static final class DateiDialoge implements Dialoge {
        final List<Rueckfrage> fragen = new ArrayList<>();
        final List<String> fehler = new ArrayList<>();
        final List<String> vorschlaege = new ArrayList<>();
        final List<Integer> csvZahlen = new ArrayList<>();
        /** Antworten je Rückfrage; nicht eingetragen heißt "Ja". */
        final Map<Rueckfrage, Boolean> antworten = new EnumMap<>(Rueckfrage.class);
        /** Die Pfade, die der Öffnen-Dialog der Reihe nach liefert; danach leer ("Abbrechen"). */
        final ArrayDeque<String> oeffnenPfade = new ArrayDeque<>();
        /** Die Pfade, die der Speichern-Dialog der Reihe nach liefert; danach leer ("Abbrechen"). */
        final ArrayDeque<String> speichernPfade = new ArrayDeque<>();
        int oeffnenAufrufe;
        int speichernAufrufe;
        /** Wird bei jeder Rückfrage vor der Antwort ausgeführt (ändert z. B. den Zustand der Sitzung währenddessen). */
        Runnable beiFrage = () -> { };
        /** Wird im Öffnen-Dialog vor der Antwort ausgeführt. */
        Runnable beiOeffnenDialog = () -> { };
        /** Wird im Speichern-Dialog vor der Antwort ausgeführt. */
        Runnable beiSpeichernDialog = () -> { };

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            fragen.add(frage);
            beiFrage.run();
            return antworten.getOrDefault(frage, true);
        }

        @Override
        public boolean bestaetigtMitZahl(Rueckfrage frage, int zahl) {
            csvZahlen.add(zahl);
            return bestaetigt(frage);
        }

        /** Die festen Fragetexte der Rückfragen mit Text (datei-import-pdf T-6, AK-28). */
        final List<String> fragetexte = new ArrayList<>();

        @Override
        public boolean bestaetigtMitText(Rueckfrage frage, String text) {
            fragetexte.add(text);
            return bestaetigt(frage);
        }

        /** Die Formate, mit denen der Speichern-Dialog aufgerufen wurde (datei-import-pdf T-6, AK-53). */
        final List<Dateiformat> speichernFormate = new ArrayList<>();

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public Optional<String> dateiZumOeffnen() {
            oeffnenAufrufe++;
            beiOeffnenDialog.run();
            return Optional.ofNullable(oeffnenPfade.poll());
        }

        @Override
        public Optional<String> dateiZumSpeichern(String vorschlag, Dateiformat format) {
            speichernAufrufe++;
            vorschlaege.add(vorschlag);
            speichernFormate.add(format);
            beiSpeichernDialog.run();
            return Optional.ofNullable(speichernPfade.poll());
        }

        @Override
        public void fehler(String text) {
            fehler.add(text);
        }
    }

    /**
     * Führt den Auftrag synchron aus und übergibt das Ergebnis der Sitzung wie der {@code DateiStarter}; ein
     * Folgeauftrag wird ebenso ausgeführt.
     */
    static void ausfuehren(Sitzung sitzung, Optional<DateiAuftrag> auftrag) {
        Optional<DateiAuftrag> aktuell = auftrag;
        while (aktuell.isPresent()) {
            DateiAuftrag a = aktuell.get();
            try {
                aktuell = sitzung.dateiAbgeschlossen(a, a.ausfuehren());
            } catch (DateiAbgelehnt e) {
                sitzung.dateiAbgelehnt(a, e);
                aktuell = Optional.empty();
            }
        }
    }
}
