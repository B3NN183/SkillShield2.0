package de.skillshield.ui.swing;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.DateiErgebnis;
import de.skillshield.ui.logik.Sitzung;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.SwingWorker;

/**
 * Startet einen {@link DateiAuftrag} im Hintergrund und gibt das Ergebnis an die {@link Sitzung} zurück
 * (datei-import-stufe1 AK-10), wie {@link ScanStarter}: Im Hintergrund läuft ausschließlich
 * {@link DateiAuftrag#ausfuehren()}; {@code dateiAbgeschlossen}, {@code dateiAbgelehnt} und
 * {@code dateiFehlgeschlagen} werden genau einmal je Auftrag auf dem Ereignis-Thread gerufen. Liefert die Sitzung
 * einen Folgeauftrag (Schreiben einer zurückübersetzten Datei), wird er ebenso gestartet. Eine Ablehnung ist ein
 * Aufzählungswert und trägt nie Text aus Datei, Pfad oder Parser. Im Test lässt sich der Starter durch einen
 * synchron ausführenden ersetzen. Stützt sich auf D-3 (Dateimodus) und D-13 (feste Meldungen) und auf die Grenze G-15
 * (das Laden hat keine Abbruchfunktion; die Grenzen aus D-5 begrenzen die Dauer).
 */
@FunctionalInterface
interface DateiStarter {

    /** Startet die Arbeit; kehrt sofort zurück. */
    void starte(Sitzung sitzung, DateiAuftrag auftrag);

    /**
     * Starter mit {@link SwingWorker}.
     *
     * @param unerwartet bekommt eine Ausnahme, die beim Übergeben des Ergebnisses an die Sitzung auftritt (auf dem
     *                   Ereignis-Thread); sie darf den Thread nicht beenden
     */
    static DateiStarter imHintergrund(Consumer<Throwable> unerwartet) {
        return imHintergrund(unerwartet, SwingWorker::execute);
    }

    /**
     * Wie {@link #imHintergrund(Consumer)}, mit austauschbarem Start des Workers (im Test lässt sich so ein
     * scheiternder Start nachstellen).
     */
    static DateiStarter imHintergrund(Consumer<Throwable> unerwartet, Consumer<SwingWorker<?, ?>> workerStart) {
        return new DateiStarter() {
            @Override
            public void starte(Sitzung sitzung, DateiAuftrag auftrag) {
                SwingWorker<DateiErgebnis, Void> worker = new SwingWorker<DateiErgebnis, Void>() {
                    @Override
                    protected DateiErgebnis doInBackground() throws DateiAbgelehnt {
                        return auftrag.ausfuehren();
                    }

                    @Override
                    protected void done() {
                        try {
                            uebergeben();
                        } catch (RuntimeException e) {
                            unerwartet.accept(e);
                        }
                    }

                    /** Scheitert schon der Start des Folgeauftrags, bleibt die Sitzung nicht gesperrt. */
                    private void folgeStarten(Sitzung s, DateiAuftrag folgeAuftrag) {
                        try {
                            starte(s, folgeAuftrag);
                        } catch (RuntimeException e) {
                            s.dateiFehlgeschlagen(folgeAuftrag, e);
                        }
                    }

                    private void uebergeben() {
                        DateiErgebnis ergebnis;
                        try {
                            ergebnis = get();
                        } catch (ExecutionException e) {
                            Throwable ursache = e.getCause() != null ? e.getCause() : e;
                            if (ursache instanceof DateiAbgelehnt abgelehnt) {
                                sitzung.dateiAbgelehnt(auftrag, abgelehnt);
                            } else {
                                sitzung.dateiFehlgeschlagen(auftrag, ursache);
                            }
                            return;
                        } catch (InterruptedException e) {
                            // done() läuft erst nach dem Ende des Auftrags; get() blockiert dann nicht.
                            Thread.currentThread().interrupt();
                            sitzung.dateiFehlgeschlagen(auftrag, e);
                            return;
                        }
                        Optional<DateiAuftrag> folge = sitzung.dateiAbgeschlossen(auftrag, ergebnis);
                        folge.ifPresent(a -> folgeStarten(sitzung, a));
                    }
                };
                workerStart.accept(worker);
            }
        };
    }
}
