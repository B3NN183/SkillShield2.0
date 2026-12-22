package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.ProfilDatei;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/**
 * Der feste Ort der Texterkennung und seine Pruefung vor jedem Laden nativer Dateien (datei-import-screenshots D-23,
 * N-40, N-41; installationspaket 2.3, AK-19, AK-21, AK-22). Der Ort ist der Ordner {@value #ORDNER_IM_PROGRAMM}
 * neben {@code skillshield.jar}; er ergibt sich nur aus dem Code-Ort des Programms
 * ({@link ProfilDatei#anwendungsordner}), nie aus Umgebung, Eigenschaft, Datei, Bild oder Einstellung. Hier steht,
 * als einzige Stelle neben {@code TesseractAnbindung}, der Zugriff auf Dateiattribute: nur
 * {@code Files.isRegularFile}, {@code isDirectory} und {@code size}, nie Inhalt, nie das Auflisten eines Ordners
 * (AK-53).
 *
 * <p><b>Befund</b> ist jede dieser Lagen, bei Programmbibliothek und {@code jnidispatch.dll} (M-24) und bei Modellen
 * (M-25, Zahl 1 {@code deu}, 2 {@code eng}, 3 beide oder der Ordner): Datei oder Ordner fehlt, ist keine normale Datei
 * oder ist leer; die Abfrage wirft; der Ort des Programms ist nicht bestimmbar (immer M-24). Die Pruefung schlaegt
 * immer zur sicheren Seite hin fehl.
 *
 * <p><b>Keine Rechte- und Besitzerpruefung</b> (installationspaket OF-4, vom Nutzer freigegeben): Der Programmordner
 * gehoert dem Anwender und ist fuer ihn schreibbar. Wer unter dem Konto des Anwenders dort schreiben kann, kann eine
 * Datei der Texterkennung austauschen, genau wie {@code skillshield.jar}. Grenze G-120: Geprueft werden nur
 * Vorhandensein und Groesse der benannten Dateien, nicht Inhalt, Rechte oder Besitzer, und nicht die weiteren DLLs
 * des Ortes. Die Pruefsummen aller Teile stehen in {@code Stand.txt} im Programmordner.
 */
final class OrtPruefung {

    /** Name des Ordners der Texterkennung neben {@code skillshield.jar}. */
    static final String ORDNER_IM_PROGRAMM = "texterkennung";
    /** Name der Programmbibliothek. */
    static final String BIBLIOTHEK = "libtesseract-5.dll";
    /** Name der nativen Datei von JNA. */
    static final String JNA_DATEI = "jnidispatch.dll";
    /** Name des Modellordners. */
    static final String MODELLORDNER = "tessdata";
    /** Name des deutschen Modells. */
    static final String MODELL_DEU = "deu.traineddata";
    /** Name des englischen Modells. */
    static final String MODELL_ENG = "eng.traineddata";

    /** Die Abfragen an das Dateisystem; Tests geben eine eigene (paketintern, nur im Testcode). */
    interface Abfrage {
        /** Ob es eine normale Datei ist (ohne Links zu folgen). */
        boolean istDatei(Path p);

        /** Ob es ein Ordner ist (ohne Links zu folgen). */
        boolean istOrdner(Path p);

        /** Die Groesse einer Datei in Byte. */
        long groesse(Path p) throws IOException;
    }

    /** Die echte Abfrage ueber {@link Files}. */
    private static final class Echt implements Abfrage {
        @Override
        public boolean istDatei(Path p) {
            return Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS);
        }

        @Override
        public boolean istOrdner(Path p) {
            return Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS);
        }

        @Override
        public long groesse(Path p) throws IOException {
            return Files.size(p);
        }
    }

    private final Path ort;
    private final Path jnaOrdner;
    private final Abfrage abfrage;

    /**
     * Der feste Ort des Produkts mit der echten Abfrage: der Ordner {@value #ORDNER_IM_PROGRAMM} im Anwendungsordner.
     * Ist dieser nicht bestimmbar, liefert die Pruefung immer M-24.
     */
    static OrtPruefung festerOrt() {
        Path fest = ProfilDatei.anwendungsordner(OrtPruefung.class).map(o -> o.resolve(ORDNER_IM_PROGRAMM))
                .orElse(null);
        return new OrtPruefung(fest, fest, new Echt());
    }

    /** Die echte Abfrage (fuer den Stolperdraht-Test gegen das JDK). */
    static Abfrage echteAbfrage() {
        return new Echt();
    }

    /**
     * Ein Ort fuer Tests.
     *
     * @param ort Ordner der Programmbibliothek und des Modellordners; {@code null}: der Ort ist nicht bestimmbar
     * @param jnaOrdner Ordner von {@code jnidispatch.dll} (im Produkt gleich {@code ort})
     */
    OrtPruefung(Path ort, Path jnaOrdner, Abfrage abfrage) {
        this.ort = ort;
        this.jnaOrdner = jnaOrdner;
        this.abfrage = abfrage;
    }

    /** Der absolute Pfad der Programmbibliothek als Zeichenfolge (nach {@link #pruefen()}). */
    String bibliothek() {
        return ort.resolve(BIBLIOTHEK).toAbsolutePath().toString();
    }

    /** Der absolute Pfad des Ordners von {@code jnidispatch.dll} (nach {@link #pruefen()}). */
    String jnaOrdner() {
        return jnaOrdner.toAbsolutePath().toString();
    }

    /** Der absolute Pfad des Modellordners (nach {@link #pruefen()}). */
    String modellOrdner() {
        return ort.resolve(MODELLORDNER).toAbsolutePath().toString();
    }

    /**
     * Prueft den Ort vor jedem Laden: erst Programmbibliothek und {@code jnidispatch.dll} (M-24), dann die Modelle
     * (M-25).
     *
     * @throws DateiAbgelehnt M-24, oder M-25 mit 1 ({@code deu}), 2 ({@code eng}) oder 3 (beide oder der Ordner)
     */
    void pruefen() throws DateiAbgelehnt {
        if (ort == null || jnaOrdner == null || !abfrage.istOrdner(ort) || !nichtLeereDatei(ort.resolve(BIBLIOTHEK))
                || !abfrage.istOrdner(jnaOrdner) || !nichtLeereDatei(jnaOrdner.resolve(JNA_DATEI))) {
            throw new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLT);
        }
        Path modelle = ort.resolve(MODELLORDNER);
        int fehlend = 0;
        if (!abfrage.istOrdner(modelle)) {
            fehlend = SprachPruefung.BEIDE;
        }
        if (!nichtLeereDatei(modelle.resolve(MODELL_DEU))) {
            fehlend |= SprachPruefung.DEU;
        }
        if (!nichtLeereDatei(modelle.resolve(MODELL_ENG))) {
            fehlend |= SprachPruefung.ENG;
        }
        if (fehlend != 0) {
            throw new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, fehlend);
        }
    }

    /** Normale Datei, nicht leer (nur Attribute); jede Ausnahme der Abfrage ist Befund. */
    private boolean nichtLeereDatei(Path datei) {
        try {
            return abfrage.istDatei(datei) && abfrage.groesse(datei) > 0L;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
