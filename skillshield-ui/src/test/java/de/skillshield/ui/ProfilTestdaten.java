package de.skillshield.ui;

import de.skillshield.core.profil.ProfilLeser;
import de.skillshield.core.profil.ProfilZustand;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Gemeinsame Profile der Oberflaechentests (profil-grundlage T-6). Profil A und B kommen aus den Testressourcen des
 * Kerns (test-jar), die Pruefsumme ist das echte SHA-256 der Bytes. Alle Namen und Werte sind erfunden. Die Marke
 * {@link #MARKE} steht nur in Testcode: Sie wird in fehlerhafte Zeilen gesetzt, um zu pruefen, dass kein Zeileninhalt
 * in der Oberflaeche, in {@code toString()} oder Meldungen erscheint.
 */
public final class ProfilTestdaten {

    /** Die Marke, die keine Anzeige und keine Meldung enthalten darf. */
    public static final String MARKE = "ProfilMarke7Q";

    private static final String PFAD = "/de/skillshield/core/profil/";
    private static final String KOPF = "profil-version = 1\nprofil-name = Beispiel-KV\n";

    private ProfilTestdaten() {
    }

    /** Profil A: ein Eintrag (Programm {@code ArvisPro}), Name {@code Beispiel-KV}. */
    public static ProfilZustand profilA() {
        return lesen(ressource("profil-a.txt"));
    }

    /** Profil B: mehrere Abschnitte, Name {@code Beispiel-KV}. */
    public static ProfilZustand profilB() {
        return lesen(ressource("profil-b.txt"));
    }

    /** Die Bytes von Profil A. */
    public static byte[] bytesA() {
        return ressource("profil-a.txt");
    }

    /** Die Bytes von Profil B. */
    public static byte[] bytesB() {
        return ressource("profil-b.txt");
    }

    /** Ein fehlerhaftes Profil mit {@code anzahl} fehlerhaften Zeilen, jede mit der Marke als Schluessel. */
    public static ProfilZustand fehlerhaft(int anzahl) {
        StringBuilder text = new StringBuilder(KOPF);
        for (int i = 0; i < anzahl; i++) {
            text.append(MARKE).append(i).append(" = x\n");
        }
        ProfilZustand zustand = lesen(text.toString().getBytes(StandardCharsets.UTF_8));
        if (zustand.art() != ProfilZustand.Art.FEHLERHAFT) {
            throw new IllegalStateException("Testprofil ist nicht fehlerhaft");
        }
        return zustand;
    }

    /** Das echte SHA-256 der Bytes als 64 Hexzeichen in Kleinbuchstaben. */
    public static String sha256(byte[] daten) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(daten));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt");
        }
    }

    /** Liest die Bytes wie ein Profil und prueft sie. */
    public static ProfilZustand lesen(byte[] daten) {
        return ProfilLeser.lesen(daten, sha256(daten));
    }

    private static byte[] ressource(String name) {
        try (InputStream ein = ProfilTestdaten.class.getResourceAsStream(PFAD + name)) {
            if (ein == null) {
                throw new IllegalStateException("Ressource fehlt: " + name);
            }
            return ein.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Ressource nicht lesbar: " + name);
        }
    }
}
