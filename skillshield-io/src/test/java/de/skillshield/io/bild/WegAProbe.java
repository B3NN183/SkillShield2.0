package de.skillshield.io.bild;

import com.sun.jna.Native;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Programm der zweiten JVM fuer die Messung "Weg A" (datei-import-screenshots T-2, D-23, V-2, V-10): Prueft, ob die
 * Schnittstellen-Klassen von Tess4J ohne dessen Lader und ohne die ausgeschlossenen Pakete (lept4j, commons-io,
 * jboss-vfs, slf4j-api) nutzbar sind. {@link TesseractWegAMessungTest} startet es mit umgelenktem Temp- und
 * Heim-Ordner und liest die Zeilen {@code schluessel=wert}. Tess4J-Klassen werden nur ueber ihren Namen geladen, damit
 * dieser Test auch ohne die Bibliothek uebersetzt. Ausgabe: nur Klassennamen von Ausnahmen und Zahlen, nie ein Pfad
 * aus einer Ausnahme. Nur Testcode.
 */
public final class WegAProbe {

    private static final List<String> AUS = new ArrayList<>();

    private WegAProbe() { }

    private static void ausgabe(String schluessel, Object wert) {
        AUS.add(schluessel + "=" + wert);
    }

    /** Klassenname der Ausnahme und der Ursachen (nie ein Text). */
    private static String kette(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable x = t; x != null && sb.length() < 400; x = x.getCause()) {
            sb.append(x.getClass().getName()).append(x instanceof NoClassDefFoundError ? ":" + x.getMessage() : "")
                    .append(" < ");
        }
        return sb.toString();
    }

    private static <T extends com.sun.jna.Library> T laden(String bibliothek, Class<T> schnittstelle) {
        return Native.load(bibliothek, schnittstelle);
    }

    private static int methoden(String klasse, ClassLoader cl) {
        try {
            return Class.forName(klasse, false, cl).getDeclaredMethods().length;
        } catch (ClassNotFoundException | LinkageError e) {
            return -1;
        }
    }

    public static void main(String[] args) throws IOException {
        TesseractProbe.jnaEinstellen(Path.of(args[0]));
        String bibliothek = args[1];
        ClassLoader cl = WegAProbe.class.getClassLoader();
        ausgabe("tess4j.ITessAPI.methoden", methoden("net.sourceforge.tess4j.ITessAPI", cl));
        ausgabe("tess4j.TessAPI.methoden", methoden("net.sourceforge.tess4j.TessAPI", cl));
        ausgabe("lept4j.Pix.vorhanden", methoden("net.sourceforge.lept4j.Pix", cl) >= 0);
        ausgabe("slf4j.vorhanden", methoden("org.slf4j.LoggerFactory", cl) >= 0);
        ausgabe("commonsIo.vorhanden", methoden("org.apache.commons.io.FileUtils", cl) >= 0);
        ausgabe("jbossVfs.vorhanden", methoden("org.jboss.vfs.VFS", cl) >= 0);
        try {
            Class<? extends com.sun.jna.Library> api = Class.forName("net.sourceforge.tess4j.TessAPI", false, cl)
                    .asSubclass(com.sun.jna.Library.class);
            laden(bibliothek, api);
            ausgabe("A1.nativeLoadMitTessAPI", "geladen");
        } catch (Throwable t) {
            ausgabe("A1.nativeLoadMitTessAPI", kette(t));
        }
        try {
            Class.forName("net.sourceforge.tess4j.TessAPI", true, cl);
            ausgabe("A2.TessAPIinitialisieren", "geladen");
        } catch (Throwable t) {
            ausgabe("A2.TessAPIinitialisieren", kette(t));
        }
        try {
            Class.forName("net.sourceforge.tess4j.util.LoadLibs", true, cl);
            ausgabe("A3.LoadLibsInitialisieren", "geladen");
        } catch (Throwable t) {
            ausgabe("A3.LoadLibsInitialisieren", kette(t));
        }
        try {
            Class.forName("net.sourceforge.tess4j.ITessAPI", true, cl);
            ausgabe("A4.ITessAPIinitialisieren", "geladen");
        } catch (Throwable t) {
            ausgabe("A4.ITessAPIinitialisieren", kette(t));
        }
        Path temp = Path.of(System.getProperty("java.io.tmpdir"));
        try (Stream<Path> s = Files.walk(temp)) {
            ausgabe("temp.neueEintraege", s.filter(p -> !p.equals(temp)).count());
        }
        AUS.forEach(System.out::println);
    }
}
