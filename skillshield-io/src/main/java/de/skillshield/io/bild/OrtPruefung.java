package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipal;

/**
 * Der feste Ort der Texterkennung und seine Pruefung vor jedem Laden nativer Dateien (datei-import-screenshots D-23,
 * N-40, N-41, A-T8-1, A-T8-2; AK-30, AK-32, AK-34, AK-59). Hier stehen die festen Ortskonstanten und, als einzige
 * Stelle neben {@code TesseractAnbindung}, der Zugriff auf Dateiattribute: nur {@code Files.isRegularFile},
 * {@code isDirectory}, {@code size}, {@code isWritable} und {@code getOwner}, nie Inhalt, nie das Auflisten eines
 * Ordners (AK-53). Kein Teil des Ortes kommt aus Umgebung, Eigenschaft, Datei oder Bild.
 *
 * <p><b>Befund</b> ist jede dieser Lagen, bei Programmbibliothek und {@code jnidispatch.dll} (M-24) und bei Modellen
 * (M-25, Zahl 1 {@code deu}, 2 {@code eng}, 3 beide oder der Ordner): Datei oder Ordner fehlt (Modell: auch Groesse 0
 * oder keine normale Datei); sie ist fuer den angemeldeten Benutzer schreibbar; ihr Besitzer ist kein Systemkonto; die
 * Abfrage wirft oder liefert nichts. Die Pruefung schlaegt immer zur sicheren Seite hin fehl.
 *
 * <p><b>Systemkonto</b> (A-T8-1): Der Besitzer ist gleich dem aufgeloesten {@code NT AUTHORITY\SYSTEM} oder
 * {@code NT SERVICE\TrustedInstaller} (beide Namen sind in jeder Sprache gleich), oder er ist eine Gruppe, deren
 * {@code hashCode()} dem der Zeichenfolge der SID der Administratorengruppe entspricht. Der Name dieser Gruppe ist
 * sprachabhaengig und ihre SID laesst sich mit den oeffentlichen Mitteln des JDK nicht lesen; der Vergleich beruht
 * darum auf dem Verhalten des JDK (gemessen unter Temurin 21.0.13 auf Windows 11). Faellt es einmal weg, wird
 * abgelehnt, nie durchgelassen. Ein Benutzerkonto ist keine Gruppe; der Hash allein reicht nicht. Die Erkennung der
 * Administratorengruppe beruht also auf dem {@code hashCode()} des JDK. Eine Gleichheit des Hashs laesst sich nur mit
 * Administratorrechten herbeifuehren (die Gruppe muss schon Besitzer sein oder zum Besitzer gemacht werden), und alles
 * Unklare (Ausnahme, kein Ergebnis, keine Gruppe, anderer Hash) wird abgelehnt. Grenzen: G-124 (die Erkennung der
 * Administratorengruppe beruht auf einem Verhalten des JDK, das nicht zugesichert ist) und G-120 (geprueft werden nur
 * die benannten Dateien, nicht die weiteren DLLs des Ortes).
 */
final class OrtPruefung {

    /** Der feste Ort von Tesseract und {@code jnidispatch.dll} (F-19 Weg a). */
    static final String ORT = "C:\\Program Files\\Tesseract-OCR";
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

    private static final String KONTO_SYSTEM = "NT AUTHORITY\\SYSTEM";
    private static final String KONTO_INSTALLER = "NT SERVICE\\TrustedInstaller";
    /** SID der Administratorengruppe (S-1-5-32-544); beruht auf dem Verhalten des JDK, siehe Klassenkommentar. */
    private static final String ADMIN_SID = "S-1-5-32-544";
    private static final int ADMIN_HASH = ADMIN_SID.hashCode();

    /** Die Abfragen an das Dateisystem; Tests geben eine eigene (paketintern, nur im Testcode). */
    interface Abfrage {
        /** Ob es eine normale Datei ist (ohne Links zu folgen). */
        boolean istDatei(Path p);

        /** Ob es ein Ordner ist (ohne Links zu folgen). */
        boolean istOrdner(Path p);

        /** Die Groesse einer Datei in Byte. */
        long groesse(Path p) throws IOException;

        /** Ob der angemeldete Benutzer schreiben darf (wirksame Rechte). */
        boolean schreibbar(Path p);

        /** Der Besitzer. */
        UserPrincipal besitzer(Path p) throws IOException;

        /** Das Konto zu einem Namen (Aufloesung ueber das Dateisystem von {@code bezug}). */
        UserPrincipal konto(Path bezug, String name) throws IOException;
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

        @Override
        public boolean schreibbar(Path p) {
            return Files.isWritable(p);
        }

        @Override
        public UserPrincipal besitzer(Path p) throws IOException {
            return Files.getOwner(p, LinkOption.NOFOLLOW_LINKS);
        }

        @Override
        public UserPrincipal konto(Path bezug, String name) throws IOException {
            return bezug.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName(name);
        }
    }

    private final Path ort;
    private final Path jnaOrdner;
    private final Abfrage abfrage;

    /** Der feste Ort des Produkts mit der echten Abfrage. */
    static OrtPruefung festerOrt() {
        Path fest = Path.of(ORT);
        return new OrtPruefung(fest, fest, new Echt());
    }

    /** Die echte Abfrage (fuer den Stolperdraht-Test gegen das JDK). */
    static Abfrage echteAbfrage() {
        return new Echt();
    }

    /**
     * Ein Ort fuer Tests.
     *
     * @param ort Ordner der Programmbibliothek und des Modellordners
     * @param jnaOrdner Ordner von {@code jnidispatch.dll} (im Produkt gleich {@code ort})
     */
    OrtPruefung(Path ort, Path jnaOrdner, Abfrage abfrage) {
        this.ort = ort;
        this.jnaOrdner = jnaOrdner;
        this.abfrage = abfrage;
    }

    /** Der absolute Pfad der Programmbibliothek als Zeichenfolge. */
    String bibliothek() {
        return ort.resolve(BIBLIOTHEK).toAbsolutePath().toString();
    }

    /** Der absolute Pfad des Ordners von {@code jnidispatch.dll}. */
    String jnaOrdner() {
        return jnaOrdner.toAbsolutePath().toString();
    }

    /** Der absolute Pfad des Modellordners. */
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
        Path bibliothekPfad = ort.resolve(BIBLIOTHEK);
        Path jnaPfad = jnaOrdner.resolve(JNA_DATEI);
        boolean vorhanden = abfrage.istOrdner(ort) && abfrage.istDatei(bibliothekPfad)
                && abfrage.istOrdner(jnaOrdner) && abfrage.istDatei(jnaPfad);
        if (!vorhanden || !geschuetzt(ort) || !geschuetzt(bibliothekPfad) || !geschuetzt(jnaOrdner)
                || !geschuetzt(jnaPfad)) {
            throw new DateiAbgelehnt(Ablehnung.TEXTERKENNUNG_FEHLT);
        }
        Path modelle = ort.resolve(MODELLORDNER);
        int fehlend = 0;
        if (!abfrage.istOrdner(modelle) || !geschuetzt(modelle)) {
            fehlend = SprachPruefung.BEIDE;
        }
        if (!modellGeschuetzt(modelle.resolve(MODELL_DEU))) {
            fehlend |= SprachPruefung.DEU;
        }
        if (!modellGeschuetzt(modelle.resolve(MODELL_ENG))) {
            fehlend |= SprachPruefung.ENG;
        }
        if (fehlend != 0) {
            throw new DateiAbgelehnt(Ablehnung.SPRACHMODELL_FEHLT, fehlend);
        }
    }

    /** Normale Datei, nicht leer (nur Attribute) und geschuetzt. */
    private boolean modellGeschuetzt(Path modell) {
        try {
            return abfrage.istDatei(modell) && abfrage.groesse(modell) > 0L && geschuetzt(modell);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Nicht schreibbar fuer den angemeldeten Benutzer und im Besitz eines Systemkontos; jede Ausnahme ist Befund. */
    private boolean geschuetzt(Path p) {
        try {
            return !abfrage.schreibbar(p) && istSystemkonto(abfrage.besitzer(p), p);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Ob der Besitzer ein Systemkonto ist (A-T8-1). Jede nicht aufloesbare Abfrage zaehlt als "nein".
     *
     * @param bezug ein Pfad im selben Dateisystem, ueber das die Konten aufgeloest werden
     */
    boolean istSystemkonto(UserPrincipal besitzer, Path bezug) {
        if (besitzer == null) {
            return false;
        }
        if (gleichKonto(besitzer, bezug, KONTO_SYSTEM) || gleichKonto(besitzer, bezug, KONTO_INSTALLER)) {
            return true;
        }
        return besitzer instanceof GroupPrincipal && besitzer.hashCode() == ADMIN_HASH;
    }

    private boolean gleichKonto(UserPrincipal besitzer, Path bezug, String name) {
        try {
            UserPrincipal konto = abfrage.konto(bezug, name);
            return konto != null && besitzer.equals(konto);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
