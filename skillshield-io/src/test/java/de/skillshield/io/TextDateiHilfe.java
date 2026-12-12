package de.skillshield.io;

import de.skillshield.core.model.Finding;
import de.skillshield.core.pseudonymize.PlaceholderMapping;
import de.skillshield.core.pseudonymize.PseudonymizationResult;
import de.skillshield.core.pseudonymize.Pseudonymizer;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Gemeinsame Hilfen der Tests fuer die Textformate (datei-import-stufe1 T-2, nur Testcode): Dateien in einem Ordner
 * anlegen, laden, wie die Sitzung scannen und pseudonymisieren, den Zustand einer Datei festhalten und vergleichen.
 * Alle Daten sind erfunden. Meldungen nennen nur Kennungen und Zahlen, nie Inhalt.
 */
final class TextDateiHilfe {

    private TextDateiHilfe() {
    }

    /** Ergebnis eines Scans samt Pseudonymisierung, wie die Sitzung es bildet; {@code toString} ohne Inhalt. */
    record Lauf(String bereich3, PlaceholderMapping zuordnung, List<Finding> funde) {
        @Override
        public String toString() {
            return "Lauf[funde=" + funde.size() + ", zuordnung=" + zuordnung.size() + "]";
        }
    }

    /** Der Zustand einer Datei, soweit AK-48 ihn verlangt: Bytes, Groesse, Aenderungszeit, Attribute. */
    record Zustand(byte[] bytes, long groesse, FileTime geaendert, boolean schreibschutz, boolean versteckt,
            boolean system, boolean archiv) {
        @Override
        public String toString() {
            return "Zustand[groesse=" + groesse + "]";
        }

        boolean gleich(Zustand anderer) {
            return Arrays.equals(bytes, anderer.bytes) && groesse == anderer.groesse
                    && geaendert.equals(anderer.geaendert) && schreibschutz == anderer.schreibschutz
                    && versteckt == anderer.versteckt && system == anderer.system && archiv == anderer.archiv;
        }
    }

    static Path schreibe(Path ordner, String name, byte[] bytes) throws IOException {
        Path datei = ordner.resolve(name);
        Files.write(datei, bytes);
        return datei;
    }

    static GeladeneDatei lade(Path datei) throws DateiAbgelehnt {
        return Dateien.laden(Dateiquelle.aus(datei.toString()));
    }

    /** Der Grund, aus dem das Laden der Datei abgelehnt wird; scheitert, wenn nichts abgelehnt wird. */
    static Ablehnung ablehnung(Path datei) {
        try {
            lade(datei);
        } catch (DateiAbgelehnt e) {
            return e.grund();
        }
        throw new AssertionError("nicht abgelehnt");
    }

    /** Scannt mit dem Standard-Scanner den ganzen Text und pseudonymisiert alle Funde in einem Aufruf. */
    static Lauf pseudonymisiere(GeladeneDatei d) {
        return pseudonymisiere(d.text(), DateiTestHilfe.standard().apply(d.text()));
    }

    static Lauf pseudonymisiere(String text, List<Finding> funde) {
        PseudonymizationResult r = new Pseudonymizer().pseudonymize(text, funde);
        return new Lauf(r.text(), r.mapping(), funde);
    }

    static Ausgabe ausgabe(GeladeneDatei d, Lauf l) throws DateiAbgelehnt {
        return Dateien.pseudonymisiert(d, l.bereich3(), l.funde(), l.zuordnung(), DateiTestHilfe.standard(),
                Set.of());
    }

    static Zustand zustand(Path datei) throws IOException {
        BasicFileAttributes basis = Files.readAttributes(datei, BasicFileAttributes.class);
        boolean dos = datei.getFileSystem().supportedFileAttributeViews().contains("dos");
        DosFileAttributes d = dos ? Files.readAttributes(datei, DosFileAttributes.class) : null;
        return new Zustand(Files.readAllBytes(datei), basis.size(), basis.lastModifiedTime(),
                d != null && d.isReadOnly(), d != null && d.isHidden(), d != null && d.isSystem(),
                d != null && d.isArchive());
    }

    /** Die Namen aller Eintraege des Ordners, sortiert. */
    static List<String> namen(Path ordner) throws IOException {
        try (var s = Files.list(ordner)) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    /** Die Ablehnung als Zeichenkette mit allem, was ein Aufrufer sehen koennte: Meldung, Text, Ursache, Stapel. */
    static String sichtbar(Throwable t) {
        StringWriter w = new StringWriter();
        t.printStackTrace(new PrintWriter(w));
        return t.getMessage() + "|" + t + "|" + t.getCause() + "|" + t.getLocalizedMessage() + "|" + w;
    }

    /** Die Laenge der gemeinsamen Anfaenge zweier Bytefolgen. */
    static int gemeinsamerAnfang(byte[] a, byte[] b) {
        int n = Math.min(a.length, b.length);
        int i = 0;
        while (i < n && a[i] == b[i]) {
            i++;
        }
        return i;
    }

    /** Die Laenge der gemeinsamen Enden zweier Bytefolgen. */
    static int gemeinsamesEnde(byte[] a, byte[] b) {
        int n = Math.min(a.length, b.length);
        int i = 0;
        while (i < n && a[a.length - 1 - i] == b[b.length - 1 - i]) {
            i++;
        }
        return i;
    }
}
