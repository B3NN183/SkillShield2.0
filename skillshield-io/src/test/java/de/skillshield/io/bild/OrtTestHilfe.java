package de.skillshield.io.bild;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Testhilfe fuer die Pruefung des festen Ortes (datei-import-screenshots T-8): erfundene Konten und eine Abfrage, die
 * Rechte und Besitzer frei einstellbar macht, ohne Dateirechte zu aendern. Nur Testcode; die Namen der Systemkonten
 * sind die festen Namen des Betriebssystems, keine Benutzerdaten.
 */
final class OrtTestHilfe {

    /** Die SID der Administratorengruppe als Zeichenfolge; ihr Hash ist das Merkmal der Besitzer-Regel. */
    static final String ADMIN_SID = "S-1-5-32-544";
    /** Der feste Name des Systemkontos, wie ihn {@code OrtPruefung} aufloest. */
    static final String NAME_SYSTEM = "NT AUTHORITY\\SYSTEM";
    /** Der feste Name des Installationskontos. */
    static final String NAME_INSTALLER = "NT SERVICE\\TrustedInstaller";

    /** Ein erfundenes Benutzerkonto mit einem festen Hash; gleich ist nur dasselbe Objekt. */
    static final class Benutzer implements UserPrincipal {
        private final int hash;

        Benutzer(int hash) {
            this.hash = hash;
        }

        @Override
        public String getName() {
            return "erfunden";
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object o) {
            return this == o;
        }
    }

    /** Eine erfundene Gruppe mit einem festen Hash; gleich ist nur dasselbe Objekt. */
    static final class Gruppe implements GroupPrincipal {
        private final int hash;

        Gruppe(int hash) {
            this.hash = hash;
        }

        @Override
        public String getName() {
            return "erfunden";
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object o) {
            return this == o;
        }
    }

    /** Die Abfrage: echte Dateiattribute fuer Vorhandensein und Groesse, einstellbar fuer Rechte und Besitzer. */
    static final class Abfrage implements OrtPruefung.Abfrage {
        final UserPrincipal system = new Benutzer(1);
        final UserPrincipal installer = new Benutzer(2);
        final Set<Path> schreibbar = new HashSet<>();
        final Map<Path, UserPrincipal> besitzer = new HashMap<>();
        final Set<Path> besitzerWirftIo = new HashSet<>();
        final Set<Path> schreibbarWirft = new HashSet<>();
        final Set<Path> groesseWirft = new HashSet<>();
        final Map<String, UserPrincipal> konten = new HashMap<>();
        RuntimeException kontoWirftLaufzeit;
        boolean kontoWirftIo;
        int kontoAnfragen;
        /** Die Zahl aller Abfragen an diese Attrappe (AK-33: vor dem ersten Erkennen 0). */
        int anfragen;

        Abfrage() {
            konten.put(NAME_SYSTEM, system);
            konten.put(NAME_INSTALLER, installer);
        }

        /** Der Besitzer, wenn nichts anderes eingestellt ist: das Systemkonto. */
        private UserPrincipal besitzerOderSystem(Path p) {
            return besitzer.getOrDefault(p, system);
        }

        @Override
        public boolean istDatei(Path p) {
            anfragen++;
            return Files.isRegularFile(p);
        }

        @Override
        public boolean istOrdner(Path p) {
            anfragen++;
            return Files.isDirectory(p);
        }

        @Override
        public long groesse(Path p) throws IOException {
            anfragen++;
            if (groesseWirft.contains(p)) {
                throw new IOException("Attrappe");
            }
            return Files.size(p);
        }

        @Override
        public boolean schreibbar(Path p) {
            anfragen++;
            if (schreibbarWirft.contains(p)) {
                throw new SecurityException("Attrappe");
            }
            return schreibbar.contains(p);
        }

        @Override
        public UserPrincipal besitzer(Path p) throws IOException {
            anfragen++;
            if (besitzerWirftIo.contains(p)) {
                throw new IOException("Attrappe");
            }
            return besitzerOderSystem(p);
        }

        @Override
        public UserPrincipal konto(Path bezug, String name) throws IOException {
            anfragen++;
            kontoAnfragen++;
            if (kontoWirftIo) {
                throw new IOException("Attrappe");
            }
            if (kontoWirftLaufzeit != null) {
                throw kontoWirftLaufzeit;
            }
            return konten.get(name);
        }
    }

    private OrtTestHilfe() { }

    /** Legt einen vollstaendigen, erfundenen Ort an: Programmbibliothek, {@code jnidispatch.dll} und zwei Modelle. */
    static Path ortAnlegen(Path wurzel) throws IOException {
        Files.createDirectories(wurzel.resolve("tessdata"));
        for (String name : new String[] {"libtesseract-5.dll", "jnidispatch.dll", "tessdata/deu.traineddata",
            "tessdata/eng.traineddata"}) {
            Files.write(wurzel.resolve(name), new byte[] {1, 2, 3});
        }
        return wurzel;
    }
}
