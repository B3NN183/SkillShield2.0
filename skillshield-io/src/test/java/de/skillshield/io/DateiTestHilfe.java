package de.skillshield.io;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.core.recognizer.ProfilScanner;
import de.skillshield.core.recognizer.TextScanner;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Function;

/**
 * Gemeinsame Hilfen der Pruefstaende von datei-import-stufe1 (T-1): Lesen der Korpora des Kerns ueber relative
 * Pfade (wie {@code KorpusZahlenTest} im Modul app; {@code io} hat kein Test-JAR des Kerns), die Scanner der drei
 * Fassungen des Referenz-Tickets, die Beschreibung eines Fundes ohne Wert und die Pruefsumme. Nur Test-Code; alle
 * Daten sind erfunden. Beschreibungen und Meldungen nennen nie einen Fundwert.
 */
public final class DateiTestHilfe {

    /** Ordner der Testressourcen des Kerns, relativ zum Modulordner {@code skillshield-io}. */
    public static final Path KERN = Path.of("..", "skillshield-core", "src", "test", "resources", "de",
            "skillshield", "core");

    /** Ausgabeordner der Messungen (nur {@code target}). */
    public static final Path MESSUNG = Path.of("target", "datei-messung");

    private DateiTestHilfe() {
    }

    /** Liest eine Ressource des Kerns als Bytes. */
    public static byte[] kernBytes(String relativ) {
        try {
            return Files.readAllBytes(KERN.resolve(relativ));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Dekodiert strikt als UTF-8 und bringt Zeilenenden auf LF (so liest der Pruefstand der Vorgaenger). */
    public static String lfUtf8(byte[] daten) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(daten)).toString()
                    .replace("\r\n", "\n");
        } catch (CharacterCodingException e) {
            throw new IllegalStateException("kein gueltiges UTF-8");
        }
    }

    /** Der Korpus als LF-Text. */
    public static String kernText(String relativ) {
        return lfUtf8(kernBytes(relativ));
    }

    /**
     * Die Saetze eines Korpus wie in {@code KorpusZahlenTest}: Zeilen ohne Leerzeilen und Kommentarzeilen, die
     * Zeichenfolgen {@code \n} und {@code \t} stehen fuer Zeilenumbruch und Tabulator.
     */
    public static List<String> saetze(String relativ) {
        List<String> saetze = new ArrayList<>();
        for (String zeile : kernText(relativ).split("\n", -1)) {
            if (!zeile.isEmpty() && zeile.charAt(0) != '#') {
                saetze.add(zeile.replace("\\n", "\n").replace("\\t", "\t"));
            }
        }
        return saetze;
    }

    /**
     * Das erfundene Beispielpasswort des Referenz-Tickets. Es steht nicht als Zeichenkette in den Quellen dieser
     * Pruefstaende, sondern wird dem Ticket (Ressource des Kerns) entnommen: der Rest der Zeile hinter dem
     * Konto {@code svc_abr_export:}.
     */
    public static String ticketPasswort() {
        String ticket = kernText("geheimnis/referenz-ticket.txt");
        int von = ticket.indexOf("svc_abr_export: ") + "svc_abr_export: ".length();
        return ticket.substring(von, ticket.indexOf('\n', von));
    }

    /** Scanner ohne Profil. */
    public static Function<String, List<Finding>> standard() {
        TextScanner scanner = TextScanner.standard();
        return scanner::scan;
    }

    /** Scanner mit einem Profil der Vorgaenger ({@code profil/profil-a.txt} oder {@code profil-b.txt}). */
    public static Function<String, List<Finding>> mitProfil(String relativ) {
        byte[] bytes = lfUtf8(kernBytes(relativ)).getBytes(StandardCharsets.UTF_8);
        ProfilZustand profil = ProfilLeser.lesen(bytes, "ab".repeat(32));
        if (profil.art() != ProfilZustand.Art.GELADEN) {
            throw new IllegalStateException("Profil nicht gueltig");
        }
        ProfilScanner scanner = new ProfilScanner(TextScanner.standard(), profil.erkenner());
        return scanner::scan;
    }

    /** Scanner ohne Profil mit dem gemerkten Begriff {@code ArvisPro} (Art Programm). */
    public static Function<String, List<Finding>> mitArvisPro() {
        EigeneBegriffe begriffe = EigeneBegriffe.leer().mitBegriff("ArvisPro", "PROGRAMM", "Programm");
        ProfilScanner scanner = new ProfilScanner(TextScanner.standard(), text -> List.of(),
                begriffe.erkenner().orElseThrow());
        return scanner::scan;
    }

    /** Beschreibung eines Fundes ohne Wert: {@code TYP[start,ende)konfidenz:quelle}. */
    public static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    /** Beschreibungen einer Fundliste. */
    public static List<String> beschreibe(List<Finding> funde) {
        List<String> liste = new ArrayList<>();
        funde.forEach(f -> liste.add(beschreibe(f)));
        return liste;
    }

    /** SHA-256 in Kleinbuchstaben. */
    public static String sha256(byte[] daten) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(daten));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    /** SHA-256 des Textes (UTF-8). */
    public static String sha256(String text) {
        return sha256(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Schreibt eine Messdatei unter {@code target/datei-messung} (nur Zahlen und Kennungen). */
    public static void schreibeMessung(String name, List<String> zeilen) {
        try {
            Files.createDirectories(MESSUNG);
            Files.write(MESSUNG.resolve(name), String.join("\n", zeilen).concat("\n")
                    .getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
