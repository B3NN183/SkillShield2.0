package de.skillshield.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Quelltext-Waechter der Lesestelle (profil-grundlage T-7; AK-53, AK-57): Im Produktivcode aller fuenf Module darf
 * nur {@code ProfilDatei.java} Dateien oeffnen oder Ressourcen lesen; dort sind ausserdem Schreiben, Netzwerk (ausser
 * dem Datentyp {@code java.net.URI}), Arbeitsverzeichnis, Umgebungsvariablen und Systemeigenschaften verboten, und
 * von {@code Files} sind nur {@code readAttributes} und {@code newInputStream} erlaubt, ohne Linkverfolgung.
 *
 * <p>Fuer alle Quellen von skillshield-io gelten ausserdem die allgemeinen Verbote (Netz ausser {@code java.net.URI},
 * Prozesse, Konsole, Umgebungsvariablen, Systemeigenschaften, {@code Desktop}). Der Plan nannte {@code Scanner(} als
 * reinen Teilstring; das traefe {@code KvNumberScanner(} und Prosa wie "Scanner (Teil 1a)". Deshalb sucht der Test
 * {@code new Scanner(}, {@code java.util.Scanner} und {@code Scanner::new}; die Abdeckung ist gleich.
 *
 * <p>Geprueft wird jedes Vorkommen als Teilstring mit Wortgrenze davor, auch in Kommentaren (konservativ). Vor dem
 * Abgleich werden Unicode-Escapes aufgeloest und Leerraum um Punkt und {@code ::} sowie vor {@code (} entfernt. Der
 * Test ist ein Sicherheitsnetz gegen Versehen, kein Beweis: Reflection mit zusammengesetzten Zeichenketten und Aufrufe
 * ueber Hilfsklassen fremder Bibliotheken erkennt er nicht; dafuer gilt die Review-Pflicht. Die Selbsttests zeigen,
 * dass die Suche anschlaegt und nicht zu breit ist.
 *
 * <p>Erweitert durch tresor-grundlage T-5 (Plan 7.4, Nachtraege zu T-1 Punkt 10 und zu T-4 Punkt 9); alle
 * bisherigen Regeln und Selbsttests gelten wortgleich weiter, es kamen nur benannte, engere Regeln dazu:
 * <ul>
 * <li>{@code TresorLesestelle.java}: wie {@code ProfilDatei.java} nur {@code Files.readAttributes} und
 * {@code Files.newInputStream} (nur {@code READ}, ohne Linkverfolgung), alle Schreib-APIs verboten.</li>
 * <li>{@code TresorSchreibstelle.java}: die einzige Klasse mit Schreib-APIs, und dort nur die Positivliste
 * ({@code Files.readAttributes}, {@code createDirectory}, {@code move} nur mit {@code ATOMIC_MOVE},
 * {@code deleteIfExists}, {@code newDirectoryStream}, {@code FileChannel.open} nur mit {@code CREATE_NEW},
 * {@code WRITE}, {@code NOFOLLOW_LINKS}), als einzige Ausnahme von {@code IO_VERBOTEN} der Import von
 * {@code FileChannel}, dazu genau ein {@code Thread.sleep} und ein {@code Thread.currentThread().interrupt()}.</li>
 * <li>{@code TresorAblage.java}: {@code Path} und genau ein {@code System.getProperty("user.home")}; keine
 * {@code Files}-Aufrufe.</li>
 * <li>Aufrufer: die Tresor-Stellen nur aus {@code TresorAblage}; die Testeinstiege ({@code imOrdner},
 * {@code mitHaken}, {@code oeffnenMitIterationen}, {@code schluesselFeldFuerTests}) in keinem Produktivcode aller
 * Module ausser ihrer Definition; der Zugriff auf den Ort des Benutzers nur in {@code SkillShieldApp}, hoechstens
 * einmal (T-7: genau einmal).</li>
 * </ul>
 */
class LeseStellenTest {

    private static final List<String> MODULE = List.of("core", "io", "vault", "ui", "app");
    private static final String LESESTELLE = "ProfilDatei.java";
    private static final Path LESESTELLE_PFAD = Path.of("src", "main", "java", "de", "skillshield", "io",
            LESESTELLE);

    /** Lese- und Datei-APIs: ausserhalb der Lesestelle verboten. */
    static final List<String> LESE_APIS = List.of("Files.", "FileInputStream", "FileReader", "RandomAccessFile",
            "newByteChannel", "FileChannel", "new Scanner(", "java.util.Scanner", "Scanner::new",
            "getResource", "getSystemResource", "ResourceBundle", "openStream", "openConnection",
            "ImageIO.read", "createImageInputStream", "getImage", "createImage(", "new ImageIcon(", "setPage(",
            "ZipFile", "JarFile", "java.nio.file", "java.io.File", "new File(", "FileSystems", "Paths.",
            "Path.of", "newBufferedReader", "readAllBytes", "readString", "readAllLines",
            "Files::");

    /** Davon darf die Lesestelle selbst nur benutzen: den Pfad-Typ und {@code Files} (dort eigens eingeengt). */
    static final Set<String> IN_LESESTELLE_ERLAUBT = Set.of("Files.", "Files::", "java.nio.file", "Path.of");

    /** Zusaetzlich verboten in der Lesestelle selbst: Schreiben, Ort aus der Umgebung, Systemzugriff. */
    static final List<String> NUR_LESEN_VERBOTEN = List.of("newOutputStream", "FileOutputStream", "FileWriter",
            "PrintWriter", "BufferedWriter", "deleteIfExists", "renameTo", "setLastModified", "createNewFile",
            "user.dir", "System.", "import static", "Class.forName", "getDeclared");

    /** Verboten in allen Quellen von skillshield-io (Netz, Prozesse, Konsole, Umgebung); Netz zusaetzlich per Regex. */
    static final List<String> IO_VERBOTEN = List.of("Socket", "URLConnection", "HttpClient", "InetAddress",
            "ProcessBuilder", "Runtime.getRuntime", ".exec(", "System.out", "System.err", "getenv", "getProperty",
            "Desktop", "javax.net.", "java.nio.channels", "java.rmi", "java.util.prefs", "provider(", "::provider",
            "toFile", "FileSystemProvider");

    private static final Set<String> ERLAUBTE_FILES = Set.of("readAttributes", "newInputStream");

    // ------------------------------------------------------------------ T-5: die Tresor-Klassen

    private static final String TRESOR_LESESTELLE = "TresorLesestelle.java";
    private static final String TRESOR_SCHREIBSTELLE = "TresorSchreibstelle.java";
    private static final String TRESOR_ABLAGE = "TresorAblage.java";
    private static final String TRESOR_DATEI_ART = "TresorDateiArt.java";

    // Erweitert durch datei-import-stufe1 T-2: die beiden neuen, benannten Stellen fuer Anwenderdateien
    private static final String ANWENDER_LESESTELLE = "AnwenderdateiLesestelle.java";
    private static final String ANWENDER_SCHREIBSTELLE = "AnwenderdateiSchreibstelle.java";
    private static final Path IO_QUELLE = Path.of("src", "main", "java", "de", "skillshield", "io");

    /**
     * Schreib-, Loesch-, Umbenenn- und Anlege-APIs: in allen fuenf Modulen nur in {@code TresorSchreibstelle.java}
     * erlaubt (Plan 7.4, erste sieben Eintraege vollstaendig, dazu verwandte APIs).
     */
    static final List<String> SCHREIB_APIS = List.of("Files.write", "Files::write", "Files::copy", "Files::delete",
            "Files::move", "Files::create", "newOutputStream", "Files.move", "Files.copy",
            "Files.delete", "createDirector", "createFile", "createTemp", "FileChannel", "FileOutputStream",
            "RandomAccessFile", "renameTo", "mkdir", "FileWriter", "PrintWriter", "BufferedWriter",
            "newBufferedWriter", "setLastModified", "createNewFile", "Files.setAttribute", "Files.createLink",
            "Files.createSymbolicLink", "setPosixFilePermissions", "setOwner");

    /**
     * Die Lese-APIs, die {@code TresorSchreibstelle} aus {@link #LESE_APIS} benutzen darf (dort eigens eingeengt).
     * {@code Files::} fehlt absichtlich: Methodenreferenzen sind dort ganz verboten, damit die Optionen der
     * Aufrufe (etwa {@code ATOMIC_MOVE}) pruefbar bleiben.
     */
    static final Set<String> IN_SCHREIBSTELLE_ERLAUBT = Set.of("Files.", "FileChannel", "java.nio.file");

    /**
     * Erweitert durch datei-import-stufe1 T-2: Die Lese-APIs, die {@code AnwenderdateiSchreibstelle} benutzen darf
     * (dort eigens eingeengt, siehe {@link #verstoesseDerAnwenderSchreibstelle}). {@code Path.of} kommt zu den Tresor-
     * Angaben dazu, weil die Stelle den vom Anwender gewaehlten Pfad aus einer Zeichenkette bildet.
     */
    static final Set<String> IN_ANWENDER_SCHREIBSTELLE_ERLAUBT = Set.of("Files.", "FileChannel", "java.nio.file",
            "Path.of");

    /** Die Lese-APIs, die {@code TresorAblage} benutzen darf: nur der Pfad-Typ und sein {@code of}. */
    static final Set<String> IN_ABLAGE_ERLAUBT = Set.of("java.nio.file", "Path.of");

    /** Zusaetzlich verboten in der Schreibstelle (Plan 7.4) und was sonst nirgends hingehoert. */
    static final List<String> NUR_SCHREIBSTELLE_VERBOTEN = List.of("newInputStream", "readAllBytes",
            "TRUNCATE_EXISTING", "APPEND", "REPLACE_EXISTING", "Files.write", "Files.copy", "Files.delete(", "toFile",
            "java.io.File", "user.dir", "System.", "import static", "Class.forName", "getDeclared", "newOutputStream",
            "FileOutputStream", "RandomAccessFile", "renameTo", "mkdir", "createFile", "createTemp", "newByteChannel",
            "Files.setAttribute", "Files.createLink", "Files.createSymbolicLink");

    private static final Set<String> ERLAUBTE_FILES_SCHREIBSTELLE = Set.of("readAttributes", "createDirectory",
            "move", "deleteIfExists", "newDirectoryStream");
    private static final Set<String> ERLAUBTE_OEFFNUNGSARTEN_SCHREIBSTELLE = Set.of("CREATE_NEW", "WRITE");
    private static final Set<String> ERLAUBTE_KOPIEROPTIONEN_SCHREIBSTELLE = Set.of("ATOMIC_MOVE");
    private static final String KANAL_IMPORT = "import java.nio.channels.FileChannel;";
    private static final String HEIM_AUFRUF = "System.getProperty(\"user.home\")";
    private static final String SLEEP = "Thread.sleep(";
    private static final String UNTERBRECHEN = "Thread.currentThread().interrupt()";

    private static final Pattern KOPIEROPTION = Pattern.compile("StandardCopyOption\\.(\\w+)");
    private static final Pattern VERAENDERBARES_STATISCHES_FELD =
            Pattern.compile("(?m)^\\s*(?:public |private |protected )?static (?!final )[^(){}=]*[;=]");
    private static final Pattern IMPORT_ZEILE = Pattern.compile("(?m)^\\s*import\\s+([\\w.*]+);");

    /** Anzahl der Vorkommen als ganzes Wort (vorher und nachher kein Bezeichnerzeichen), nach der Normalisierung. */
    static int wort(String text, String wort) {
        String t = normalisiert(text);
        int anzahl = 0;
        for (int i = t.indexOf(wort); i >= 0; i = t.indexOf(wort, i + 1)) {
            boolean links = i == 0 || !Character.isJavaIdentifierPart(t.charAt(i - 1));
            int ende = i + wort.length();
            boolean rechts = ende >= t.length() || !Character.isJavaIdentifierPart(t.charAt(ende));
            if (links && rechts) {
                anzahl++;
            }
        }
        return anzahl;
    }

    /** Entfernt das erste Vorkommen von {@code teil}; ohne Vorkommen unveraendert. */
    private static String ohneErstes(String text, String teil) {
        int i = text.indexOf(teil);
        return i < 0 ? text : text.substring(0, i) + text.substring(i + teil.length());
    }

    /**
     * Verstoesse gegen die allgemeinen Verbote fuer {@code TresorSchreibstelle.java}: wie {@link #verstoesseImIo},
     * aber mit dem einen erlaubten Import von {@code FileChannel} (jedes andere {@code java.nio.channels} bleibt
     * verboten).
     */
    static List<String> verstoesseImIoSchreibstelle(String text) {
        return verstoesseImIo(normalisiert(text).replace(KANAL_IMPORT, ""));
    }

    /** Verstoesse gegen die allgemeinen Verbote fuer {@code TresorAblage.java}; ein {@code getProperty} ist frei. */
    static List<String> verstoesseImIoAblage(String text) {
        return verstoesseImIo(ohneErstes(normalisiert(text), HEIM_AUFRUF));
    }

    /** Verstoesse gegen die Positivliste der Schreibstelle (Plan 7.4, Nachtrag zu T-1, Punkt 10). */
    static List<String> verstoesseDerSchreibstelle(String text) {
        String t = normalisiert(text);
        List<String> verstoesse = new ArrayList<>(verstoesseImIoSchreibstelle(t));
        verstoesse.addAll(treffer(t, NUR_SCHREIBSTELLE_VERBOTEN));
        List<String> lesen = new ArrayList<>(LESE_APIS);
        lesen.removeAll(IN_SCHREIBSTELLE_ERLAUBT);
        verstoesse.addAll(treffer(t, lesen));
        Matcher files = FILES_AUFRUF.matcher(t);
        while (files.find()) {
            if (!ERLAUBTE_FILES_SCHREIBSTELLE.contains(files.group(1))) {
                verstoesse.add("Files." + files.group(1));
            }
        }
        Matcher art = OEFFNUNGSART.matcher(t);
        while (art.find()) {
            if (!ERLAUBTE_OEFFNUNGSARTEN_SCHREIBSTELLE.contains(art.group(1))) {
                verstoesse.add("StandardOpenOption." + art.group(1));
            }
        }
        Matcher kopie = KOPIEROPTION.matcher(t);
        while (kopie.find()) {
            if (!ERLAUBTE_KOPIEROPTIONEN_SCHREIBSTELLE.contains(kopie.group(1))) {
                verstoesse.add("StandardCopyOption." + kopie.group(1));
            }
        }
        // genau ein Schlafen und ein Wiederherstellen der Unterbrechung; jedes weitere Thread. ist ein Verstoss
        String rest = ohneErstes(ohneErstes(t, SLEEP), UNTERBRECHEN);
        if (vorkommen(rest, "Thread.") > 0) {
            verstoesse.add("Thread.");
        }
        if (VERAENDERBARES_STATISCHES_FELD.matcher(text).find()) {
            verstoesse.add("veraenderbares statisches Feld");
        }
        return verstoesse;
    }

    /** Verstoesse gegen die Regeln der Ablage: nur {@code Path}, genau eine Systemeigenschaft, keine Datei-API. */
    static List<String> verstoesseDerAblage(String text) {
        String t = normalisiert(text);
        List<String> verstoesse = new ArrayList<>(verstoesseImIoAblage(t));
        verstoesse.addAll(treffer(ohneErstes(t, HEIM_AUFRUF), NUR_LESEN_VERBOTEN));
        verstoesse.addAll(treffer(t, SCHREIB_APIS));
        verstoesse.addAll(treffer(t, List.of("toFile", "newInputStream", "readNBytes")));
        List<String> lesen = new ArrayList<>(LESE_APIS);
        lesen.removeAll(IN_ABLAGE_ERLAUBT);
        verstoesse.addAll(treffer(t, lesen));
        if (VERAENDERBARES_STATISCHES_FELD.matcher(text).find()) {
            verstoesse.add("veraenderbares statisches Feld");
        }
        return verstoesse;
    }

    /** Die Importe einer Quelle (voll qualifiziert). */
    static List<String> importe(String text) {
        List<String> importe = new ArrayList<>();
        Matcher m = IMPORT_ZEILE.matcher(text);
        while (m.find()) {
            importe.add(m.group(1));
        }
        return importe;
    }

    private static final Pattern UNICODE_ESCAPE = Pattern.compile("\\\\u+([0-9a-fA-F]{4})");
    private static final Pattern FILES_AUFRUF = Pattern.compile("(?<![\\p{L}\\p{N}_$])Files(?:\\.|::)(\\w+)");
    private static final Pattern OEFFNUNGSART = Pattern.compile("StandardOpenOption\\.(\\w+)");
    private static final Pattern NETZ = Pattern.compile("java\\.net\\.(\\*|\\w+)");

    // ------------------------------------------------------------------ Suche

    /** Loest Unicode-Escapes auf und entfernt Leerraum um Punkt und Methodenverweis sowie vor einer Klammer. */
    static String normalisiert(String text) {
        String t = UNICODE_ESCAPE.matcher(text).replaceAll(
                m -> Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        t = t.replaceAll("\\s+", " ");
        t = t.replaceAll("\\s*\\.\\s*", ".");
        t = t.replaceAll("\\s*::\\s*", "::");
        return t.replaceAll("\\s+\\(", "(");
    }

    /** Anzahl der Vorkommen der Zeichenfolge mit Wortgrenze davor (kein Bezeichnerzeichen unmittelbar davor). */
    static int vorkommen(String text, String api) {
        String t = normalisiert(text);
        int anzahl = 0;
        // Wortgrenze nur, wenn das Muster selbst mit einem Bezeichnerzeichen beginnt (nicht bei fuehrendem Punkt).
        boolean wortgrenze = !api.isEmpty() && Character.isJavaIdentifierPart(api.charAt(0));
        for (int i = t.indexOf(api); i >= 0; i = t.indexOf(api, i + 1)) {
            if (!wortgrenze || i == 0 || !Character.isJavaIdentifierPart(t.charAt(i - 1))) {
                anzahl++;
            }
        }
        return anzahl;
    }

    static List<String> treffer(String text, List<String> apis) {
        List<String> gefunden = new ArrayList<>();
        for (String api : apis) {
            if (vorkommen(text, api) > 0) {
                gefunden.add(api);
            }
        }
        return gefunden;
    }

    /** Verstoesse gegen die allgemeinen Verbote fuer jede Quelle von skillshield-io (auch Netz ausser URI). */
    static List<String> verstoesseImIo(String text) {
        List<String> verstoesse = new ArrayList<>(treffer(text, IO_VERBOTEN));
        Matcher netz = NETZ.matcher(normalisiert(text));
        while (netz.find()) {
            if (!"URI".equals(netz.group(1))) {
                verstoesse.add("java.net." + netz.group(1));
            }
        }
        return verstoesse;
    }

    /** Verstoesse gegen die zusaetzlichen Regeln der Lesestelle (zusaetzlich zu {@link #verstoesseImIo}). */
    static List<String> verstoesseDerLesestelle(String text) {
        List<String> verstoesse = new ArrayList<>(verstoesseImIo(text));
        verstoesse.addAll(treffer(text, NUR_LESEN_VERBOTEN));
        List<String> lesen = new ArrayList<>(LESE_APIS);
        lesen.removeAll(IN_LESESTELLE_ERLAUBT);
        verstoesse.addAll(treffer(text, lesen));
        String t = normalisiert(text);
        Matcher files = FILES_AUFRUF.matcher(t);
        while (files.find()) {
            if (!ERLAUBTE_FILES.contains(files.group(1))) {
                verstoesse.add("Files." + files.group(1));
            }
        }
        Matcher art = OEFFNUNGSART.matcher(t);
        while (art.find()) {
            if (!"READ".equals(art.group(1))) {
                verstoesse.add("StandardOpenOption." + art.group(1));
            }
        }
        return verstoesse;
    }

    // ------------------------------------------------------------------ Quellen

    private static Path quelle(String modul) {
        return Path.of("..", "skillshield-" + modul, "src", "main", "java");
    }

    private static List<Path> javaDateien(String modul) throws IOException {
        Path wurzel = quelle(modul);
        assertTrue(Files.isDirectory(wurzel), "Quellordner fehlt: " + modul);
        try (Stream<Path> s = Files.walk(wurzel)) {
            return s.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static String text(Path datei) throws IOException {
        return Files.readString(datei, StandardCharsets.UTF_8);
    }

    private static boolean istLesestelle(String modul, Path datei) {
        return "io".equals(modul) && datei.getFileName().toString().equals(LESESTELLE);
    }

    private static boolean istDatei(String modul, Path datei, String modulName, String dateiName) {
        return modulName.equals(modul) && datei.getFileName().toString().equals(dateiName);
    }

    /** Die Lese-APIs, die diese Datei zusaetzlich zu {@link #LESE_APIS} frei hat (nur die benannten Tresor-Klassen). */
    private static Set<String> leseApisFrei(String modul, Path datei) {
        if (istDatei(modul, datei, "io", TRESOR_SCHREIBSTELLE)) {
            return IN_SCHREIBSTELLE_ERLAUBT;
        }
        if (istDatei(modul, datei, "io", ANWENDER_SCHREIBSTELLE)) {
            return IN_ANWENDER_SCHREIBSTELLE_ERLAUBT;
        }
        if (istDatei(modul, datei, "io", TRESOR_ABLAGE)) {
            return IN_ABLAGE_ERLAUBT;
        }
        if (istDatei(modul, datei, "io", TRESOR_DATEI_ART)) {
            return Set.of("java.nio.file");
        }
        if (istOrtPruefung(modul, datei)) {
            return IN_ORT_PRUEFUNG_ERLAUBT;
        }
        return Set.of();
    }

    // ------------------------------------------------------------------ datei-import-screenshots T-8 (N-40 Nr. 4)

    private static final String ORT_PRUEFUNG = "OrtPruefung.java";

    /**
     * Erweitert durch datei-import-screenshots T-8 (N-40 Nr. 4, A-T8-2, von der Hauptsitzung entschieden): Die
     * Pruefung des festen Ortes der Texterkennung darf {@code Files.}, {@code java.nio.file} und {@code Path.of}
     * nennen, und zwar nur in {@code io/bild/OrtPruefung.java}; welche Aufrufe von {@code Files} dort erlaubt sind,
     * regelt {@link #verstoesseDerOrtPruefung}. Alle uebrigen Regeln gelten dort wortgleich weiter.
     */
    static final Set<String> IN_ORT_PRUEFUNG_ERLAUBT = Set.of("Files.", "java.nio.file");

    /**
     * Die einzigen Aufrufe von {@code Files} in der Ortspruefung: nur Attribute, nie Inhalt, nie Ordnerinhalt.
     * Enger durch installationspaket T-3 (OF-4): {@code isWritable} und {@code getOwner} entfallen mit der Rechte- und
     * Besitzerpruefung, ebenso {@code Path.of} (der Ort kommt aus {@code ProfilDatei.anwendungsordner}).
     */
    static final Set<String> ERLAUBTE_FILES_ORT_PRUEFUNG = Set.of("isRegularFile", "isDirectory", "size");

    private static boolean istOrtPruefung(String modul, Path datei) {
        return "io".equals(modul) && datei.getFileName().toString().equals(ORT_PRUEFUNG)
                && datei.getParent().getFileName().toString().equals("bild");
    }

    /**
     * Verstoesse der Ortspruefung: die allgemeinen Verbote des Moduls, alle Schreib-APIs, jede Methode von
     * {@code Files} ausser {@link #ERLAUBTE_FILES_ORT_PRUEFUNG}, jede Oeffnungsart und das Lesen von Inhalt.
     */
    static List<String> verstoesseDerOrtPruefung(String text) {
        List<String> verstoesse = new ArrayList<>(verstoesseImIo(text));
        verstoesse.addAll(treffer(text, SCHREIB_APIS));
        verstoesse.addAll(treffer(text, List.of("newInputStream", "readAllBytes", "readString", "newDirectoryStream",
                "Files.list", "Files.walk", "toFile", "java.io.File", "new File(", "getResource", "System.")));
        Matcher files = FILES_AUFRUF.matcher(normalisiert(text));
        while (files.find()) {
            if (!ERLAUBTE_FILES_ORT_PRUEFUNG.contains(files.group(1))) {
                verstoesse.add("Files." + files.group(1));
            }
        }
        Matcher art = OEFFNUNGSART.matcher(normalisiert(text));
        while (art.find()) {
            verstoesse.add("StandardOpenOption." + art.group(1));
        }
        return verstoesse;
    }

    @Test
    void dieOrtPruefungKenntNurAttribute_keinInhalt_keinSchreiben_keineRechteOderBesitzer() throws IOException {
        String quelltext = Files.readString(IO_QUELLE.resolve("bild").resolve(ORT_PRUEFUNG), StandardCharsets.UTF_8);

        assertEquals(List.of(), verstoesseDerOrtPruefung(quelltext));
        assertEquals(0, vorkommen(quelltext, "Files.isWritable"), "keine Rechtepruefung (OF-4)");
        assertEquals(0, vorkommen(quelltext, "Files.getOwner"), "keine Besitzerpruefung (OF-4)");
        assertEquals(0, vorkommen(quelltext, "lookupPrincipalByName"), "keine Aufloesung von Konten (OF-4)");
        assertEquals(1, vorkommen(quelltext, "Files.size"));
        assertEquals(2, vorkommen(quelltext, "LinkOption.NOFOLLOW_LINKS"), "Datei und Ordner ohne Linkverfolgung");
        assertEquals(0, vorkommen(quelltext, "Path.of("), "der Ort kommt nur aus ProfilDatei.anwendungsordner");
        assertEquals(1, vorkommen(quelltext, "ProfilDatei.anwendungsordner("), "an genau einer Stelle");
    }

    @Test
    void selbsttest_dieRegelnDerOrtPruefungSchlagenAn() {
        assertEquals(List.of(), verstoesseDerOrtPruefung("Files.isRegularFile(p); Files.size(p);"));
        assertTrue(verstoesseDerOrtPruefung("Files.isWritable(p)").contains("Files.isWritable"), "enger als vorher");
        assertTrue(verstoesseDerOrtPruefung("Files.getOwner(p, x)").contains("Files.getOwner"), "enger als vorher");
        for (String quelle : List.of("Files.newInputStream(p)", "Files.list(p)", "Files.write(p, b)",
                "Files . walk(p)", "Files.readAllBytes(p)", "Files.readString(p)", "Files.copy(a, b)",
                "StandardOpenOption.READ", "System.exit(1)", "System.getenv(x)", "p.toFile()", "new File(x)",
                "Files.setAttribute(p, a, b)", "Files.newDirectoryStream(p)", "x.getResource(y)")) {
            assertFalse(verstoesseDerOrtPruefung(quelle).isEmpty(), "muss anschlagen: " + quelle);
        }
        assertTrue(verstoesseDerOrtPruefung("Files.list(p)").contains("Files.list"), "auch ueber die Namenliste");
    }

    // ------------------------------------------------------------------ Ersatzschrift von PdfLeser (N-29)

    /** Der feste Pfad der einen Ressource, die {@code PdfLeser.java} lesen darf (Ersatzschrift in der pdfbox-JAR). */
    static final String ERSATZSCHRIFT_PFAD = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";

    /**
     * Erweitert durch datei-import-pdf T-4a, vom Nutzer am 14.12.2026 freigegeben, N-29: Die eigene Schriftzuordnung
     * von {@code io/pdf/PdfLeser.java} liest die mitgelieferte Ersatzschrift der PDF-Bibliothek aus deren JAR, damit
     * die Bibliothek nie Systemschriften sucht und keinen Zwischenspeicher im Benutzerordner anlegt. Die Ausnahme gilt
     * nur fuer diese Datei und nur fuer genau einen Aufruf {@code FontMapper.class.getResourceAsStream(ERSATZ)} mit der
     * Konstante {@code private static final String ERSATZ} mit genau dem Wert von {@link #ERSATZSCHRIFT_PFAD}.
     * {@code getResource(}, {@code getSystemResource}, {@code ResourceBundle}, {@code ClassLoader}, {@code openStream},
     * {@code openConnection} und jede andere Lese-API bleiben auch dort verboten.
     *
     * @return die Abweichungen der Quelle von dieser Form (leer: die Ausnahme gilt)
     */
    static List<String> abweichungenDerErsatzschrift(String text) {
        List<String> a = new ArrayList<>();
        if (vorkommen(text, "getResource") != 1) {
            a.add("getResource nicht genau einmal");
        }
        if (vorkommen(text, "FontMapper.class.getResourceAsStream(ERSATZ)") != 1) {
            a.add("der Aufruf ist nicht genau einmal FontMapper.class.getResourceAsStream(ERSATZ)");
        }
        if (vorkommen(text, "private static final String ERSATZ = \"" + ERSATZSCHRIFT_PFAD + "\";") != 1) {
            a.add("ERSATZ ist nicht genau einmal die feste Konstante");
        }
        if (vorkommen(text, "ClassLoader") > 0) {
            a.add("ClassLoader");
        }
        // Verschaerft (datei-import-pdf T-4b, niedriger Hinweis aus T-4a): Der Bezeichner ERSATZ darf im Code, also
        // ohne Kommentare und Zeichenketten, genau zweimal vorkommen (die Erklaerung und der eine Aufruf). Ein
        // verschattender Bezeichner (Parameter, lokale Variable, Feld) gleichen Namens faende sich sonst nicht.
        // Unicode-Escapes werden vor dem Entfernen aufgeloest, wie es der Compiler tut: sonst liesse sich ein
        // Bezeichner oder ein Zeilenende (etwa nach einem Zeilenkommentar) per Escape am Zaehlen vorbeischmuggeln.
        String aufgeloest = UNICODE_ESCAPE.matcher(text).replaceAll(
                m -> Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        if (wort(ohneKommentareUndZeichenketten(aufgeloest), "ERSATZ") != 2) {
            a.add("der Bezeichner ERSATZ kommt im Code nicht genau zweimal vor (Erklaerung und Aufruf)");
        }
        return a;
    }

    /**
     * Entfernt Kommentare ({@code //} und Blockkommentare) und den Inhalt von Zeichen- und Zeichenkettenliteralen
     * sowie von Textbloecken; Zeilenumbrueche bleiben. Nur fuer die Zaehlung des Bezeichners ERSATZ.
     */
    static String ohneKommentareUndZeichenketten(String q) {
        StringBuilder b = new StringBuilder(q.length());
        int i = 0;
        int n = q.length();
        while (i < n) {
            char c = q.charAt(i);
            if (c == '/' && i + 1 < n && q.charAt(i + 1) == '/') {
                while (i < n && q.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < n && q.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < n && !(q.charAt(i) == '*' && q.charAt(i + 1) == '/')) {
                    if (q.charAt(i) == '\n') {
                        b.append('\n');
                    }
                    i++;
                }
                i = Math.min(n, i + 2);
                b.append(' ');
            } else if (c == '"' && q.startsWith("\"\"\"", i)) {
                i += 3;
                while (i < n && !q.startsWith("\"\"\"", i)) {
                    if (q.charAt(i) == '\\') {
                        i++;
                    }
                    if (i < n && q.charAt(i) == '\n') {
                        b.append('\n');
                    }
                    i++;
                }
                i = Math.min(n, i + 3);
                b.append("\"\"");
            } else if (c == '"' || c == '\'') {
                i++;
                while (i < n && q.charAt(i) != c && q.charAt(i) != '\n') {
                    if (q.charAt(i) == '\\') {
                        i++;
                    }
                    i++;
                }
                i = Math.min(n, i + 1);
                b.append(c).append(c);
            } else {
                b.append(c);
                i++;
            }
        }
        return b.toString();
    }

    /**
     * Die Funde von {@code getResource} in einer Quelle nach Abzug der Ausnahme: nur {@code istPdfLeser} (die Datei
     * {@code io/pdf/PdfLeser.java}) darf den einen Aufruf in der festen Form haben.
     */
    static List<String> getResourceFunde(boolean istPdfLeser, String text) {
        List<String> funde = new ArrayList<>(treffer(text, List.of("getResource")));
        if (istPdfLeser) {
            List<String> a = abweichungenDerErsatzschrift(text);
            if (a.isEmpty()) {
                funde.remove("getResource");
            } else {
                funde.addAll(a);
            }
        }
        return funde;
    }

    private static boolean istPdfLeser(String modul, Path datei) {
        return "io".equals(modul) && datei.getFileName().toString().equals("PdfLeser.java")
                && datei.getParent().getFileName().toString().equals("pdf");
    }

    private static final String ERSATZ_QUELLE = "class X { private static final String ERSATZ = \""
            + ERSATZSCHRIFT_PFAD + "\"; void f() { FontMapper.class.getResourceAsStream(ERSATZ); } }";

    @Test
    void selbsttest_dieAusnahmeFuerDieErsatzschriftIstGenauSoEng() {
        assertEquals(List.of(), getResourceFunde(true, ERSATZ_QUELLE), "die feste Form ist erlaubt");
        assertEquals(List.of(), getResourceFunde(true, ERSATZ_QUELLE.replace("FontMapper.class.",
                "FontMapper . class . ")), "Leerraum aendert nichts");
        // dieselbe Zeile in einer anderen Datei
        assertEquals(List.of("getResource"), getResourceFunde(false, ERSATZ_QUELLE));
        // ein zweites Vorkommen in PdfLeser.java
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE + " class Y { void g() { "
                + "FontMapper.class.getResourceAsStream(ERSATZ); } }").isEmpty());
        // anderer Pfad, andere Konstante
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("LiberationSans-Regular", "Anders")).isEmpty());
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("ERSATZ", "FONT")).isEmpty());
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("(ERSATZ)", "(\"/x\")")).isEmpty());
        // anderer Empfaenger
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("FontMapper.class", "Eigene.class")).isEmpty());
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("FontMapper.class", "Object.class")).isEmpty());
        // getResource( statt getResourceAsStream(
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("getResourceAsStream", "getResource")).isEmpty());
        // weitere Lese-APIs bleiben auch dort verboten
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE + " // ClassLoader").isEmpty());
        // Verschaerfung T-4b: der Bezeichner ERSATZ genau zweimal im Code (Erklaerung, Aufruf)
        assertEquals(List.of(), getResourceFunde(true, ERSATZ_QUELLE + " // ERSATZ ERSATZ /* ERSATZ */"),
                "Kommentare zaehlen nicht");
        assertEquals(List.of(), getResourceFunde(true, ERSATZ_QUELLE + " class Z { String s = \"ERSATZ ERSATZ\"; }"),
                "Zeichenketten zaehlen nicht");
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("void f() {", "void f(String ERSATZ) {")).isEmpty(),
                "ein Parameter gleichen Namens verschattet die Konstante");
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("void f() {", "void f() { String ERSATZ = \"/x\";"))
                .isEmpty(), "eine lokale Variable gleichen Namens verschattet die Konstante");
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE + " class Y { int ERSATZ; }").isEmpty(),
                "ein weiteres Feld gleichen Namens");
        // Verschaerfung T-4b, Durchlauf 2: Escapes werden vor dem Zaehlen aufgeloest
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("(ERSATZ); } }",
                "(ERSATZ); // \\u000a String ERSATZ = \"/x\"; } }")).isEmpty(), "Zeilenende per Escape nach //");
        assertFalse(getResourceFunde(true, ERSATZ_QUELLE.replace("void f() {", "void f(String ERSA\\u0054Z) {"))
                .isEmpty(), "Bezeichner per Escape");
        assertEquals(2, wort(ohneKommentareUndZeichenketten(ERSATZ_QUELLE), "ERSATZ"));
        assertEquals(0, wort(ohneKommentareUndZeichenketten("x = \"ERSATZ\"; // ERSATZ\n/* ERSATZ */ 'a'"), "ERSATZ"));
        assertTrue(treffer(ERSATZ_QUELLE + " x.getSystemResource(a);", LESE_APIS).contains("getSystemResource"));
        assertTrue(treffer(ERSATZ_QUELLE + " ResourceBundle b;", LESE_APIS).contains("ResourceBundle"));
        assertTrue(treffer(ERSATZ_QUELLE + " u.openStream();", LESE_APIS).contains("openStream"));
        assertTrue(treffer(ERSATZ_QUELLE + " u.openConnection();", LESE_APIS).contains("openConnection"));
    }

    // ------------------------------------------------------------------ der Wachtest

    @Test
    void nurDieLesestelleOeffnetDateienOderLiestRessourcen_inAllenFuenfModulen() throws IOException {
        int dateien = 0;
        List<String> verstoesse = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                dateien++;
                // Lesestellen (ProfilDatei, TresorLesestelle) haben eigene, engere Tests; Schreibstelle und Ablage
                // haben nur ihre benannte Teilmenge frei (T-5); die Lesestelle fuer Anwenderdateien hat einen eigenen,
                // engeren Test (datei-import-stufe1 T-2)
                if (!istLesestelle(modul, datei) && !istDatei(modul, datei, "io", TRESOR_LESESTELLE)
                        && !istDatei(modul, datei, "io", ANWENDER_LESESTELLE)) {
                    List<String> gefunden = new ArrayList<>(treffer(text(datei), LESE_APIS));
                    gefunden.removeAll(leseApisFrei(modul, datei));
                    if (istPdfLeser(modul, datei)) {
                        // Erweitert durch datei-import-pdf T-4a (N-29): nur die eine feste Ersatzschrift
                        gefunden.remove("getResource");
                        gefunden.addAll(getResourceFunde(true, text(datei)));
                    }
                    for (String api : gefunden) {
                        verstoesse.add(modul + "/" + datei.getFileName() + ": " + api);
                    }
                }
            }
        }
        assertTrue(dateien > 100, "es wurden Quelldateien gefunden: " + dateien);
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void alleQuellenVonIoHabenKeinNetzKeinenProzessKeineKonsoleKeineUmgebung() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        List<Path> dateien = javaDateien("io");
        for (Path datei : dateien) {
            String name = datei.getFileName().toString();
            // benannte, enge Ausnahmen (T-5): der Import von FileChannel nur in der Schreibstelle, die eine
            // Systemeigenschaft nur in der Ablage; alle anderen Dateien unveraendert
            List<String> gefunden = switch (name) {
                case TRESOR_SCHREIBSTELLE, ANWENDER_SCHREIBSTELLE -> verstoesseImIoSchreibstelle(text(datei));
                case TRESOR_ABLAGE -> verstoesseImIoAblage(text(datei));
                default -> verstoesseImIo(text(datei));
            };
            for (String v : gefunden) {
                verstoesse.add(name + ": " + v);
            }
        }
        assertTrue(!dateien.isEmpty());
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void selbsttest_dieAllgemeinenVerboteImIoSchlagenAn() {
        assertEquals(List.of("ProcessBuilder"), verstoesseImIo("new ProcessBuilder(x)"));
        assertEquals(List.of("Runtime.getRuntime", ".exec("), verstoesseImIo("Runtime.getRuntime().exec(x)"));
        assertEquals(List.of("System.out"), verstoesseImIo("System . out.println(1)"));
        assertEquals(List.of("Desktop"), verstoesseImIo("Desktop.getDesktop()"));
        assertEquals(List.of("java.net.http"), verstoesseImIo("import java.net.http;"));
        assertEquals(List.of("java.net.URL"), verstoesseImIo("new java.net.URL(s)"));
        assertEquals(List.of(), verstoesseImIo("import java.net.URI; URI u; // harmlos"));
        assertEquals(List.of("getenv"), verstoesseImIo("x.getenv()"));
    }

    @Test
    void selbsttest_musterMitFuehrendemPunktGreifen_auchNachBezeichner() {
        assertEquals(List.of(".exec("), verstoesseImIo("meinRuntime.exec(cmd)"));
        assertEquals(List.of(".exec("), verstoesseImIo("proc . exec (cmd)"));
        assertEquals(1, vorkommen("a.exec(x)", ".exec("));
        // bestehende Ausnahme: Muster mit Bezeichneranfang behalten die Wortgrenze davor
        assertEquals(0, vorkommen("MyFiles.lines()", "Files."));
        assertEquals(List.of(), verstoesseImIo("Dieser Text erwaehnt exec ohne Klammer"));
    }

    @Test
    void selbsttest_dieErgaenztenNetzVerboteSchlagenAn() {
        assertEquals(List.of("javax.net."), verstoesseImIo("import javax.net.ssl.SSLContext;"));
        assertEquals(List.of("java.nio.channels"), verstoesseImIo("import java.nio.channels.Channels;"));
        assertEquals(List.of("java.rmi"), verstoesseImIo("import java.rmi.Remote;"));
    }

    @Test
    void selbsttest_dieNeuenLeseApisSchlagenAn() {
        for (String api : List.of("ClassLoader.getSystemResource(x)", "ResourceBundle.getBundle(x)",
                "url.openStream()", "url.openConnection()", "Toolkit.getDefaultToolkit().getImage(x)",
                "tk.createImage(x)", "new ImageIcon(x)", "pane.setPage(u)", "ImageIO.createImageInputStream(f)",
                "list.map(Scanner::new)")) {
            assertFalse(treffer(api, LESE_APIS).isEmpty(), api);
        }
        assertEquals(List.of(), verstoesseDerLesestelle("Path.of(u); Files.readAttributes(p, A.class);"));
    }

    @Test
    void dieLesestelleStehtImModulIoUndEsGibtSieGenauEinmal() throws IOException {
        assertTrue(Files.isRegularFile(LESESTELLE_PFAD), "ProfilDatei.java fehlt");
        int anzahl = 0;
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                if (datei.getFileName().toString().equals(LESESTELLE)) {
                    anzahl++;
                    assertTrue(istLesestelle(modul, datei), "ProfilDatei.java in einem anderen Modul");
                }
            }
        }
        assertEquals(1, anzahl);
    }

    @Test
    void dieLesestelleKenntNurLesen_keinNetz_keinOrtAusDerUmgebung() throws IOException {
        String quelltext = text(LESESTELLE_PFAD);

        assertEquals(List.of(), verstoesseDerLesestelle(quelltext));
        assertTrue(vorkommen(quelltext, "Files.readAttributes") == 1, "genau eine Pruefung");
        assertTrue(vorkommen(quelltext, "Files.newInputStream") == 1, "genau ein Oeffnen");
        assertTrue(vorkommen(quelltext, "LinkOption.NOFOLLOW_LINKS") >= 2, "beide ohne Linkverfolgung");
        assertTrue(vorkommen(quelltext, "StandardOpenOption.READ") == 1, "nur Lesen");
        assertTrue(vorkommen(quelltext, "readNBytes(MAX_LESEN)") == 1, "begrenztes Lesen");
        assertTrue(vorkommen(quelltext, "getCodeSource()") >= 1, "der Ort kommt aus dem Code-Ort");
    }

    @Test
    void keinProduktivcodeAusserDerLesestelleRuftDieOrdnerVarianteAuf() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                if (!istLesestelle(modul, datei) && vorkommen(text(datei), "ProfilDatei.laden(") > 0) {
                    verstoesse.add(modul + "/" + datei.getFileName());
                }
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void nurDieAppLaedtDasProfil_ueberDenAnkerUndNurEinmal() throws IOException {
        List<String> aufrufer = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                if (!istLesestelle(modul, datei)
                        && vorkommen(text(datei), "ProfilDatei.ladenAmAnwendungsort(") > 0) {
                    aufrufer.add(modul + "/" + datei.getFileName());
                }
            }
        }
        assertEquals(List.of("app/SkillShieldApp.java"), aufrufer);
    }

    // ------------------------------------------------------------------ Selbsttests der Suche

    @Test
    void selbsttest_dieSucheSchlaegtAn_auchBeiLeerraumEscapeUndKommentar() {
        assertEquals(List.of("Files.", "readAllBytes"), treffer("byte[] b = Files.readAllBytes(p);", LESE_APIS));
        assertEquals(List.of("Files."), treffer("Files . newInputStream (p)", List.of("Files.")));
        assertEquals(List.of("Files."), treffer("Fil" + "\\" + "u0065s.lines(p)", List.of("Files.")));
        assertEquals(List.of("Files."), treffer("Files\n   .lines(p)", List.of("Files.")));
        assertEquals(List.of("Files."), treffer("// Files.lines(p) steht nur im Kommentar", List.of("Files.")));
        assertEquals(List.of("getResource"), treffer("Foo.class.getResourceAsStream(\"x\")", LESE_APIS));
        assertEquals(List.of("new Scanner("), treffer("new  Scanner (System.in)", List.of("new Scanner(")));
        assertEquals(List.of("java.util.Scanner"), treffer("new java.util.Scanner(x)", LESE_APIS));
        assertEquals(List.of("java.nio.file"), treffer("import java.nio.file.Path;", List.of("java.nio.file")));
    }

    @Test
    void selbsttest_dieSucheIstNichtZuBreit_aehnlicheNamenSindKeinTreffer() {
        assertEquals(List.of(), treffer("new KvNumberScanner(); new TextScanner(x); new ProfilScanner(a, b)",
                LESE_APIS));
        assertEquals(List.of(), treffer("MyFiles.lines(); ProfilFiles.x(); getResources", List.of("Files.")));
        assertEquals(List.of(), treffer("Dateien. Danach", List.of("Files.")));
        assertEquals(List.of(), treffer("Dieser Scanner (Teil 1a) findet nichts", LESE_APIS));
        assertEquals(List.of(), treffer("ProfilDatei.ladenAmAnwendungsort(x)", List.of("ProfilDatei.laden(")));
        assertEquals(1, vorkommen("a ProfilDatei.laden(x)", "ProfilDatei.laden("));
    }

    @Test
    void selbsttest_dieRegelnDerLesestelleSchlagenAn() {
        assertEquals(List.of("Files.write"), verstoesseDerLesestelle("Files.write(p, b);"));
        assertEquals(List.of("Files.delete"), verstoesseDerLesestelle("Files . delete(p);"));
        assertEquals(List.of("readString", "Files.readString"), verstoesseDerLesestelle("Files.readString(p);"));
        assertEquals(List.of(), verstoesseDerLesestelle("Files.readAttributes(p); Files.newInputStream(p);"));
        assertEquals(List.of("StandardOpenOption.APPEND"), verstoesseDerLesestelle("StandardOpenOption.APPEND"));
        assertEquals(List.of(), verstoesseDerLesestelle("StandardOpenOption.READ"));
        assertEquals(List.of("java.net.URL"), verstoesseDerLesestelle("java.net.URL u;"));
        assertEquals(List.of("java.net.*"), verstoesseDerLesestelle("import java.net.*;"));
        assertEquals(List.of(), verstoesseDerLesestelle("import java.net.URI;"));
        assertEquals(new TreeSet<>(List.of("user.dir", "getenv", "getProperty", "System.")),
                new TreeSet<>(verstoesseDerLesestelle("System.getProperty(\"user.dir\"); System.getenv();")));
        assertEquals(List.of("newOutputStream"), verstoesseDerLesestelle("Files.newOutputStream(p)").stream()
                .filter(v -> !v.startsWith("Files.")).toList());
        assertFalse(verstoesseDerLesestelle("Socket s;").isEmpty());
    }

    // ------------------------------------------------------------------ T-5: Schreib-APIs, die Tresor-Klassen

    private static String tresorText(String datei) throws IOException {
        return text(IO_QUELLE.resolve(datei));
    }

    @Test
    void nurDieTresorSchreibstelleSchreibtLoeschtBenenntOderLegtAn_inAllenFuenfModulen() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                // Erweitert durch datei-import-stufe1 T-2: genau eine Schreibstelle je Zweck (Tresor, Anwenderdatei)
                if (!istDatei(modul, datei, "io", TRESOR_SCHREIBSTELLE)
                        && !istDatei(modul, datei, "io", ANWENDER_SCHREIBSTELLE)) {
                    for (String api : treffer(text(datei), SCHREIB_APIS)) {
                        verstoesse.add(modul + "/" + datei.getFileName() + ": " + api);
                    }
                }
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    @Test
    void dieTresorLesestelleKenntNurLesen_wieDieProfilLesestelle() throws IOException {
        String quelltext = tresorText(TRESOR_LESESTELLE);

        assertEquals(List.of(), verstoesseDerLesestelle(quelltext));
        assertEquals(List.of(), treffer(quelltext, SCHREIB_APIS));
        assertEquals(1, vorkommen(quelltext, "Files.readAttributes"), "genau eine Pruefung (Ordner und Datei)");
        assertEquals(1, vorkommen(quelltext, "Files.newInputStream"), "genau ein Oeffnen");
        assertTrue(vorkommen(quelltext, "LinkOption.NOFOLLOW_LINKS") >= 2, "beide ohne Linkverfolgung");
        assertEquals(1, vorkommen(quelltext, "StandardOpenOption.READ"), "nur Lesen");
        assertEquals(1, vorkommen(quelltext, "readNBytes(MAX_LESEN)"), "begrenztes Lesen");
        assertEquals(1, vorkommen(quelltext, "TresorDateiArt.istNormalerOrdner"), "die gemeinsame Ordnerregel");
        assertEquals(1, vorkommen(quelltext, "TresorDateiArt.istNormaleDatei"), "die gemeinsame Dateiregel");
        assertEquals(0, vorkommen(quelltext, "boolean istNormale"), "keine eigene Kopie der Attributregel");
        assertEquals(List.of("java.io.IOException", "java.io.InputStream", "java.nio.file.Files",
                "java.nio.file.LinkOption", "java.nio.file.NoSuchFileException", "java.nio.file.Path",
                "java.nio.file.StandardOpenOption", "java.nio.file.attribute.BasicFileAttributes",
                "java.util.Optional"), importe(quelltext));
    }

    @Test
    void dieTresorSchreibstelleKenntNurDiePositivliste() throws IOException {
        String quelltext = tresorText(TRESOR_SCHREIBSTELLE);

        assertEquals(List.of(), verstoesseDerSchreibstelle(quelltext));
        assertEquals(1, vorkommen(quelltext, "Files.readAttributes"), "genau eine Attributabfrage");
        assertEquals(1, vorkommen(quelltext, "Files.createDirectory"), "genau eine Anlage des Ordners");
        assertEquals(1, vorkommen(quelltext, "Files.move"), "genau ein Verschieben");
        assertEquals(1, vorkommen(quelltext, "StandardCopyOption.ATOMIC_MOVE"), "nur atomar, kein Ausweichen");
        assertEquals(1, vorkommen(quelltext, "Files.deleteIfExists"), "genau ein Loeschen (nur eigene Dateien)");
        assertEquals(1, vorkommen(quelltext, "Files.newDirectoryStream"), "genau ein Auflisten");
        assertEquals(1, vorkommen(quelltext, "FileChannel.open"), "genau ein Anlegen der Zwischendatei");
        assertEquals(1, vorkommen(quelltext, "StandardOpenOption.CREATE_NEW"), "kein Ueberschreiben");
        assertEquals(1, vorkommen(quelltext, "StandardOpenOption.WRITE"), "nur Schreiben");
        assertTrue(vorkommen(quelltext, "LinkOption.NOFOLLOW_LINKS") >= 2, "ohne Linkverfolgung");
        assertEquals(1, vorkommen(quelltext, "force(true)"), "genau ein Sichern");
        assertEquals(1, vorkommen(quelltext, SLEEP), "genau ein Schlafen (Produkt-Haken)");
        assertEquals(1, vorkommen(quelltext, UNTERBRECHEN), "genau ein Wiederherstellen der Unterbrechung");
        assertEquals(1, vorkommen(quelltext, "new SecureRandom()"), "Zufallsname aus SecureRandom");
        assertEquals(1, wort(quelltext, "mitHaken"), "der Testeinstieg wird nur definiert");
        assertEquals(2, vorkommen(quelltext, "TresorDateiArt.istNormalerOrdner"), "die gemeinsame Ordnerregel");
        assertEquals(2, vorkommen(quelltext, "TresorDateiArt.istNormaleDatei"), "die gemeinsame Dateiregel");
        assertEquals(0, vorkommen(quelltext, "boolean istNormale"), "keine eigene Kopie der Attributregel");
        assertEquals(List.of("java.io.IOException", "java.nio.ByteBuffer", "java.nio.channels.FileChannel",
                "java.nio.file.AccessDeniedException", "java.nio.file.DirectoryStream", "java.nio.file.Files",
                "java.nio.file.LinkOption", "java.nio.file.NoSuchFileException", "java.nio.file.OpenOption",
                "java.nio.file.Path", "java.nio.file.StandardCopyOption", "java.nio.file.StandardOpenOption",
                "java.nio.file.attribute.BasicFileAttributes", "java.nio.file.attribute.FileAttribute",
                "java.nio.file.attribute.PosixFilePermissions", "java.security.SecureRandom",
                "java.util.HexFormat", "java.util.Set"), importe(quelltext));
    }

    @Test
    void dieTresorAblageKenntNurPfadUndEineSystemeigenschaft() throws IOException {
        String quelltext = tresorText(TRESOR_ABLAGE);

        assertEquals(List.of(), verstoesseDerAblage(quelltext));
        assertEquals(1, vorkommen(quelltext, "getProperty"), "genau ein getProperty");
        assertEquals(1, vorkommen(quelltext, HEIM_AUFRUF), "und zwar user.home");
        assertEquals(0, vorkommen(quelltext, "Files."), "keine Files-Aufrufe");
        assertEquals(0, vorkommen(quelltext, "getenv"), "keine Umgebungsvariable");
        assertEquals(List.of("java.io.IOException", "java.nio.file.Path", "java.util.Optional"), importe(quelltext));
        assertEquals(1, wort(quelltext, "imOrdner"), "die Test-Fabrik wird nur definiert");
    }

    @Test
    void dieTresorDateiArtWertetNurFertigeAttributeAus() throws IOException {
        String quelltext = tresorText(TRESOR_DATEI_ART);

        List<String> lesen = new ArrayList<>(treffer(quelltext, LESE_APIS));
        lesen.remove("java.nio.file");
        assertEquals(List.of(), lesen);
        assertEquals(List.of(), treffer(quelltext, SCHREIB_APIS));
        assertEquals(List.of(), verstoesseImIo(quelltext));
        assertEquals(List.of("java.nio.file.attribute.BasicFileAttributes"), importe(quelltext));
        assertEquals(0, vorkommen(quelltext, "Files"), "kein Dateizugriff");
    }

    @Test
    void keineTresorKlasseHaeltEinVeraenderbaresStatischesFeld() throws IOException {
        for (String name : List.of(TRESOR_LESESTELLE, TRESOR_SCHREIBSTELLE, TRESOR_ABLAGE, TRESOR_DATEI_ART)) {
            assertFalse(VERAENDERBARES_STATISCHES_FELD.matcher(tresorText(name)).find(), name);
        }
    }

    /** Wer eine Tresor-Klasse nennen darf: Schluessel ist der Klassenname, Wert die erlaubten Dateien (Modul/Datei). */
    static final Map<String, Set<String>> ERLAUBTE_NUTZER = Map.of(
            "TresorLesestelle", Set.of("io/TresorAblage.java", "io/TresorLesestelle.java"),
            "TresorSchreibstelle", Set.of("io/TresorAblage.java", "io/TresorSchreibstelle.java"),
            "TresorDateiArt", Set.of("io/TresorLesestelle.java", "io/TresorSchreibstelle.java",
                    "io/TresorDateiArt.java"));

    /**
     * Regel "Lese-, Schreibstelle und gemeinsame Attributregel nur aus der erlaubten Nachbarschaft": Verstoesse einer
     * Datei ({@code modul} und Dateiname) mit ihrem Text.
     */
    static List<String> nutzerVerstoesse(String modul, String datei, String text) {
        List<String> verstoesse = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : ERLAUBTE_NUTZER.entrySet()) {
            if (wort(text, e.getKey()) > 0 && !e.getValue().contains(modul + "/" + datei)) {
                verstoesse.add(modul + "/" + datei + ": " + e.getKey());
            }
        }
        return verstoesse;
    }

    @Test
    void dieTresorLesestelleUndDieTresorSchreibstelleKommenNurAusDerAblage() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                verstoesse.addAll(nutzerVerstoesse(modul, datei.getFileName().toString(), text(datei)));
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    /**
     * Regel "keine ungeschuetzten Test-Haken der Lesestelle": Ausserhalb von {@code TresorLesestelle.java} kommt weder
     * {@code Oeffner} noch eine Methodenreferenz auf die Lesestelle vor, und jeder Aufruf von
     * {@code TresorLesestelle.lesen(} hat genau das Argument {@code ordner} (also weder den Oeffner noch einen Strom).
     */
    static List<String> lesestelleHakenVerstoesse(String modul, String datei, String text) {
        List<String> verstoesse = new ArrayList<>();
        if ("io/TresorLesestelle.java".equals(modul + "/" + datei)) {
            return verstoesse;
        }
        // ProfilDatei hat einen eigenen, davon unabhaengigen Oeffner (profil-grundlage)
        if (wort(text, "Oeffner") > 0 && !"io/ProfilDatei.java".equals(modul + "/" + datei)) {
            verstoesse.add(modul + "/" + datei + ": Oeffner");
        }
        String t = normalisiert(text);
        if (t.contains("TresorLesestelle::")) {
            verstoesse.add(modul + "/" + datei + ": Methodenreferenz auf TresorLesestelle");
        }
        String aufruf = "TresorLesestelle.lesen(";
        for (int i = t.indexOf(aufruf); i >= 0; i = t.indexOf(aufruf, i + 1)) {
            int tiefe = 1;
            int j = i + aufruf.length();
            while (j < t.length() && tiefe > 0) {
                tiefe += t.charAt(j) == '(' ? 1 : t.charAt(j) == ')' ? -1 : 0;
                j++;
            }
            String argument = t.substring(i + aufruf.length(), Math.max(i + aufruf.length(), j - 1)).strip();
            if (!argument.equals("ordner")) {
                verstoesse.add(modul + "/" + datei + ": lesen(" + argument + ")");
            }
        }
        return verstoesse;
    }

    @Test
    void dieLesestelleHatKeineUngeschuetztenTestHakenImProduktivcode() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                verstoesse.addAll(lesestelleHakenVerstoesse(modul, datei.getFileName().toString(), text(datei)));
            }
        }
        assertEquals(List.of(), verstoesse);
    }

    /** Dateien (Modul/Name) im Produktivcode aller Module, in denen das Wort vorkommt, mit Anzahl. */
    private static List<String> fundstellen(String wort) throws IOException {
        List<String> fund = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                int n = wort(text(datei), wort);
                if (n > 0) {
                    fund.add(modul + "/" + datei.getFileName() + "=" + n);
                }
            }
        }
        return fund;
    }

    @Test
    void dieTestEinstiegeRuftKeinProduktivcodeAuf() throws IOException {
        // jeder Testeinstieg steht genau in einer Datei, und dort nur an seiner Definition (Javadoc nennt ihn nicht)
        assertEquals(List.of("io/TresorAblage.java=1"), fundstellen("imOrdner"));
        assertEquals(List.of("io/TresorSchreibstelle.java=1"), fundstellen("mitHaken"));
        // die beiden des Tresors: nur in Tresor.java (vault); dort zaehlt der Vault-Waechter die Aufrufe im Code
        for (String einstieg : List.of("oeffnenMitIterationen", "schluesselFeldFuerTests")) {
            for (String fund : fundstellen(einstieg)) {
                assertTrue(fund.startsWith("vault/Tresor.java="), einstieg + " in " + fund);
            }
        }
    }

    /** Das Wort wird aus zwei Teilen gebaut, damit TresorSpurenWaechterTest diese Datei nicht als Aufrufer sieht. */
    private static final String BENUTZERORT = "amBenutzer" + "ort";

    /**
     * Regel "der Benutzerort wird nur in der App gelesen, hoechstens einmal": {@code quellen} bildet
     * {@code Modul/Datei} auf den Text ab. Die Definition in {@code io/TresorAblage.java} (mit Verweisen im
     * Javadoc) ist ausgenommen; in {@code app/SkillShieldApp.java} ist hoechstens ein Vorkommen erlaubt (T-7: genau
     * eines), in jeder anderen Datei, auch in ui, keines.
     */
    static List<String> benutzerortVerstoesse(Map<String, String> quellen) {
        List<String> verstoesse = new ArrayList<>();
        for (Map.Entry<String, String> e : new TreeMap<>(quellen).entrySet()) {
            int n = wort(e.getValue(), BENUTZERORT);
            if (e.getKey().equals("io/TresorAblage.java") || n == 0) {
                continue;
            }
            if (!e.getKey().equals("app/SkillShieldApp.java")) {
                verstoesse.add(e.getKey() + ": Benutzerort ausserhalb der App");
            } else if (n > 1) {
                verstoesse.add(e.getKey() + ": Benutzerort " + n + " mal gelesen");
            }
        }
        return verstoesse;
    }

    @Test
    void dasBenutzerverzeichnisLiestNurDieApp_hoechstensEinmal() throws IOException {
        Map<String, String> quellen = new TreeMap<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                quellen.put(modul + "/" + datei.getFileName(), text(datei));
            }
        }
        assertEquals(List.of(), benutzerortVerstoesse(quellen));
    }

    @Test
    void selbsttest_nutzerRegel_trifftFremdeDateien_nichtDieErlaubten() {
        String art = "TresorDateiArt.istNormaleDatei(a)";
        assertEquals(List.of(), nutzerVerstoesse("io", "TresorAblage.java",
                "TresorLesestelle.lesen(o); TresorSchreibstelle x;"));
        assertEquals(List.of(), nutzerVerstoesse("io", "TresorSchreibstelle.java", art));
        assertEquals(List.of(), nutzerVerstoesse("io", "TresorLesestelle.java", art));
        assertEquals(List.of("ui/Fremd.java: TresorLesestelle"),
                nutzerVerstoesse("ui", "Fremd.java", "TresorLesestelle . lesen(o)"));
        assertEquals(List.of("io/Fremd.java: TresorSchreibstelle"),
                nutzerVerstoesse("io", "Fremd.java", "x = TresorSchreibstelle::ersetzen;"));
        assertEquals(List.of("io/TresorLesestelle.java: TresorSchreibstelle"),
                nutzerVerstoesse("io", "TresorLesestelle.java", "TresorSchreibstelle.imProgramm()"));
        assertEquals(List.of("io/TresorAblage.java: TresorDateiArt"),
                nutzerVerstoesse("io", "TresorAblage.java", "TresorDateiArt.istNormaleDatei(a)"));
        assertEquals(List.of("app/A.java: TresorDateiArt"), nutzerVerstoesse("app", "A.java", "TresorDateiArt.x()"));
        assertEquals(List.of(), nutzerVerstoesse("ui", "Fremd.java", "MeineTresorLesestelleX y; TresorLesestellen z;"),
                "ganze Woerter");
    }

    @Test
    void selbsttest_lesestelleHaken_oeffnerUndFremdeArgumenteSchlagenAn() {
        assertEquals(List.of(),
                lesestelleHakenVerstoesse("io", "TresorAblage.java", "return TresorLesestelle.lesen(ordner);"));
        assertEquals(List.of(),
                lesestelleHakenVerstoesse("io", "TresorAblage.java", "TresorLesestelle . lesen ( ordner )"));
        assertEquals(List.of(), lesestelleHakenVerstoesse("io", "TresorLesestelle.java",
                "interface Oeffner { } lesen(ordner, TresorLesestelle::oeffnen)"));
        assertEquals(List.of(), lesestelleHakenVerstoesse("io", "ProfilDatei.java", "interface Oeffner { }"));
        assertEquals(List.of("io/TresorAblage.java: Oeffner"),
                lesestelleHakenVerstoesse("io", "TresorAblage.java", "TresorLesestelle.Oeffner o;"));
        assertEquals(List.of("io/TresorAblage.java: lesen(ordner, o)"),
                lesestelleHakenVerstoesse("io", "TresorAblage.java", "TresorLesestelle.lesen(ordner, o)"));
        assertEquals(List.of("io/TresorAblage.java: lesen(strom)"),
                lesestelleHakenVerstoesse("io", "TresorAblage.java", "TresorLesestelle.lesen(strom)"));
        assertEquals(List.of("io/TresorAblage.java: lesen(Path.of(x))"),
                lesestelleHakenVerstoesse("io", "TresorAblage.java", "TresorLesestelle.lesen(Path.of(x))"));
        assertEquals(List.of("ui/X.java: Methodenreferenz auf TresorLesestelle"),
                lesestelleHakenVerstoesse("ui", "X.java", "Function f = TresorLesestelle::lesen;"));
        assertEquals(List.of("app/X.java: Oeffner", "app/X.java: lesen(a, b)"),
                lesestelleHakenVerstoesse("app", "X.java", "Oeffner o; TresorLesestelle.lesen(a, b);"));
    }

    @Test
    void selbsttest_benutzerortRegel_einAufrufInDerAppErlaubt_inUiOderZweimalVerboten() {
        String aufruf = "TresorAblage." + BENUTZERORT + "();";
        assertEquals(List.of(), benutzerortVerstoesse(Map.of("app/SkillShieldApp.java", aufruf)), "einmal in der App");
        assertEquals(List.of(), benutzerortVerstoesse(Map.of("app/SkillShieldApp.java", "nichts")), "keiner (vor T-7)");
        assertEquals(List.of(), benutzerortVerstoesse(Map.of("io/TresorAblage.java", aufruf + aufruf)), "Definition");
        assertEquals(List.of("ui/HauptPanel.java: Benutzerort ausserhalb der App"),
                benutzerortVerstoesse(Map.of("ui/HauptPanel.java", aufruf)));
        assertEquals(List.of("app/SkillShieldApp.java: Benutzerort 2 mal gelesen"),
                benutzerortVerstoesse(Map.of("app/SkillShieldApp.java", aufruf + " " + aufruf)));
        assertEquals(List.of("app/Andere.java: Benutzerort ausserhalb der App"),
                benutzerortVerstoesse(Map.of("app/Andere.java", "TresorAblage\n . " + BENUTZERORT + " ()")));
        assertEquals(List.of("vault/X.java: Benutzerort ausserhalb der App"),
                benutzerortVerstoesse(Map.of("vault/X.java", "Supplier s = TresorAblage::" + BENUTZERORT)));
    }

    @Test
    void selbsttest_neueVerboteImIo_methodenreferenzenProviderToFilePrefs() {
        for (String api : List.of("Files::write", "Files :: writeString", "Files::copy", "Files::delete",
                "Files::move", "Files::newOutputStream", "list.forEach(Files::deleteIfExists)")) {
            assertFalse(treffer(api, LESE_APIS).isEmpty(), api);
            assertFalse(treffer(api, SCHREIB_APIS).isEmpty(), api);
        }
        assertEquals(List.of("Files::"), treffer("map(Files::readAllLines)", List.of("Files::")));
        assertTrue(verstoesseDerLesestelle("x = Files::write;").contains("Files.write"));
        assertTrue(verstoesseDerLesestelle("x = Files :: delete;").contains("Files.delete"));
        assertEquals(List.of(), verstoesseDerLesestelle("x = Files::readAttributes;"));
        assertTrue(verstoesseDerSchreibstelle("x = Files::write;").contains("Files.write"));
        assertTrue(verstoesseDerSchreibstelle("x = Files::copy;").contains("Files.copy"));
        assertTrue(verstoesseDerSchreibstelle("x = Files::newInputStream;").contains("Files.newInputStream"));
        // in der Schreibstelle ist jede Methodenreferenz auf Files verboten, auch eine sonst erlaubte
        for (String referenz : List.of("Files::move", "Files :: move", "Files::deleteIfExists",
                "Files::readAttributes", "Files::createDirectory", "run(Files::move)")) {
            assertTrue(verstoesseDerSchreibstelle("x = " + referenz + ";").contains("Files::"), referenz);
        }
        assertEquals(List.of(), verstoesseDerSchreibstelle("Files.move(a, b, StandardCopyOption.ATOMIC_MOVE);"));
        assertEquals(List.of(), verstoesseDerSchreibstelle(
                "Files.readAttributes(p, A.class); Files.deleteIfExists(p); MyFiles::move;"));
        assertEquals(List.of("provider("), verstoesseImIo("p.provider().newInputStream(x)"));
        assertEquals(List.of("::provider"), verstoesseImIo("Function f = Path::provider;"));
        assertEquals(List.of("::provider"), verstoesseImIo("Function f = Path :: provider;"));
        assertEquals(List.of("toFile"), verstoesseImIo("path.toFile()"));
        assertEquals(List.of("java.util.prefs"), verstoesseImIo("import java.util.prefs.Preferences;"));
        assertEquals(List.of("FileSystemProvider"), verstoesseImIo("FileSystemProvider.installedProviders()"));
        assertEquals(List.of(), verstoesseImIo("Provider x = null; getProvider();"));
    }

    // ------------------------------------------------------------------ T-5: Selbsttests der neuen Regeln

    @Test
    void selbsttest_schreibApisSchlagenAn() {
        for (String api : List.of("Files.write(p, b)", "Files.writeString(p, s)", "Files.newOutputStream(p)",
                "Files.move(a, b)", "Files.copy(a, b)", "Files.delete(p)", "Files.deleteIfExists(p)",
                "Files.createDirectories(p)", "Files.createDirectory(p)", "Files.createFile(p)",
                "Files.createTempFile(a, b)", "FileChannel.open(p)", "new FileOutputStream(f)",
                "new RandomAccessFile(f, m)", "f.renameTo(g)", "f.mkdirs()", "new PrintWriter(f)",
                "f.setLastModified(1)", "f.createNewFile()")) {
            assertFalse(treffer(api, SCHREIB_APIS).isEmpty(), api);
        }
        assertEquals(List.of(), treffer("Files.readAttributes(p, A.class); Files.newInputStream(p);", SCHREIB_APIS));
        assertEquals(List.of(), treffer("MyFiles.delete(p); Dateien.move(a)", SCHREIB_APIS));
    }

    @Test
    void selbsttest_schreibstelle_positivlisteSchlaegtAn() {
        String gut = "import java.nio.channels.FileChannel; Files.readAttributes(p, A.class); Files.createDirectory(p);"
                + " Files.move(a, b, StandardCopyOption.ATOMIC_MOVE); Files.deleteIfExists(p);"
                + " Files.newDirectoryStream(p); FileChannel.open(p, StandardOpenOption.CREATE_NEW,"
                + " StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS); Thread.sleep(100);"
                + " Thread.currentThread().interrupt();";
        assertEquals(List.of(), verstoesseDerSchreibstelle(gut));

        for (String schlecht : List.of("Files.newInputStream(p)", "Files.readAllBytes(p)", "Files.write(p, b)",
                "Files.copy(a, b)", "Files.delete(p)", "Files.lines(p)", "Files.readString(p)", "p.toFile()",
                "new java.io.File(x)", "StandardOpenOption.TRUNCATE_EXISTING", "StandardOpenOption.APPEND",
                "StandardOpenOption.READ", "StandardCopyOption.REPLACE_EXISTING", "StandardCopyOption.COPY_ATTRIBUTES",
                "Files.move(a, b, StandardCopyOption.REPLACE_EXISTING)", "Files.createFile(p)",
                "Files.createTempFile(a, b)", "Files.setAttribute(p, a, b)", "Files.newByteChannel(p)",
                "System.getProperty(\"user.home\")", "System.getenv()", "System.out.println(1)", "Thread.sleep(5);",
                "Thread.currentThread().getName()", "Thread.yield()", "Thread.currentThread().interrupt();",
                "import java.nio.channels.Channels;", "java.nio.channels.FileChannel k;", "new Socket()",
                "new RandomAccessFile(f, m)", "static int zaehler;", "private static byte[] puffer;",
                "import static java.nio.file.Files.*;", "new FileOutputStream(f)", "Class.forName(x)")) {
            assertFalse(verstoesseDerSchreibstelle(gut + "\n" + schlecht).isEmpty(), schlecht);
        }
        // Thread: ein zweites Schlafen oder zweites Unterbrechen ist ein Verstoss, die Zaehlung geht auf
        assertFalse(verstoesseDerSchreibstelle(gut + " Thread.sleep(1);").isEmpty());
        assertFalse(verstoesseDerSchreibstelle(gut + " Thread.currentThread().interrupt();").isEmpty());
        // konstante statische Felder sind erlaubt
        assertEquals(List.of(), verstoesseDerSchreibstelle(gut + "\n    static final int X = 1;\n"
                + "    private static final String Y = \"y\";\n    static boolean f(int a) { return true; }\n"));
        assertFalse(verstoesseDerSchreibstelle(gut + "\n    private static int zaehler = 0;\n").isEmpty());
        assertFalse(verstoesseDerSchreibstelle(gut + "\n    static Object halter;\n").isEmpty());
    }

    @Test
    void selbsttest_schreibstelle_umgehungenMitLeerraumUndEscape() {
        assertFalse(verstoesseDerSchreibstelle("Files\n   . newInputStream (p)").isEmpty());
        assertFalse(verstoesseDerSchreibstelle("Files . delete (p);").isEmpty());
        assertFalse(verstoesseDerSchreibstelle("Fil" + "\\" + "u0065s.write(p, b);").isEmpty());
        assertFalse(verstoesseDerSchreibstelle("Thread . sleep (5) Thread . sleep (5)").isEmpty());
        assertFalse(verstoesseDerSchreibstelle("StandardOpenOption .  APPEND").isEmpty());
        assertEquals(List.of(), verstoesseDerSchreibstelle("Thread . sleep (100);"));
    }

    @Test
    void selbsttest_ablage_regelnSchlagenAn() {
        String gut = "import java.nio.file.Path; Path p = Path.of(System.getProperty(\"user.home\"));"
                + " p.resolve(\"a\"); // user.home";
        assertEquals(List.of(), verstoesseDerAblage(gut));
        assertEquals(List.of(), verstoesseDerAblage("Path . of ( System . getProperty(\"user.home\") )"));

        for (String schlecht : List.of("System.getProperty(\"user.dir\")", "System.getProperty(\"user.home\")",
                "System.getenv(\"LOCALAPPDATA\")", "System.getProperty(\"java.io.tmpdir\")", "Files.exists(p)",
                "Files.readAttributes(p, A.class)", "Files.newInputStream(p)", "Files.move(a, b)",
                "new File(x)", "FileSystems.getDefault()", "Paths.get(x)", "p.toFile()",
                "import static java.lang.System.*;", "FileChannel.open(p)", "System.out.println(1)",
                "System.setProperty(a, b)", "static int zaehler;", "Desktop.getDesktop()")) {
            assertFalse(verstoesseDerAblage(gut + "\n" + schlecht).isEmpty(), schlecht);
        }
        // das zweite getProperty ist ein Verstoss, auch mit user.home
        assertFalse(verstoesseImIoAblage(gut + " System.getProperty(\"user.home\")").isEmpty());
        assertEquals(List.of(), verstoesseImIoAblage(gut));
    }

    @Test
    void selbsttest_ausnahmenSindEng_kanalImportNurDerEine_getPropertyNurAbgemeldet() {
        assertEquals(List.of(), verstoesseImIoSchreibstelle("import java.nio.channels.FileChannel;"));
        assertEquals(List.of("java.nio.channels"), verstoesseImIoSchreibstelle(
                "import java.nio.channels.FileChannel; import java.nio.channels.Channels;"));
        assertEquals(List.of("java.nio.channels"),
                verstoesseImIoSchreibstelle("java.nio.channels.FileChannel k = null;"));
        assertEquals(List.of("getenv"), verstoesseImIoSchreibstelle("x.getenv()"));
        // ausserhalb der benannten Klassen bleibt alles verboten
        assertEquals(List.of("java.nio.channels"), verstoesseImIo("import java.nio.channels.FileChannel;"));
        assertEquals(List.of("getProperty"), verstoesseImIo("System.getProperty(\"user.home\")"));
    }

    @Test
    void selbsttest_wort_zaehltGanzeWoerter() {
        assertEquals(1, wort("static TresorAblage imOrdner(Path p)", "imOrdner"));
        assertEquals(1, wort("TresorAblage . imOrdner (p)", "imOrdner"));
        assertEquals(0, wort("imOrdnerX(p); meinimOrdner(p)", "imOrdner"));
        assertEquals(0, wort("schluesselFeldFuerTests()", "fuerTests"));
        assertEquals(2, wort("x.mitHaken(a); mitHaken(b);", "mitHaken"));
        assertEquals(List.of("java.io.IOException", "java.util.List"),
                importe("import java.io.IOException;\nimport   java.util.List;\n// import x.y;"));
    }

    // ------------------------------------------------------------------ datei-import-stufe1 T-2: zwei neue Stellen

    /** Die Files-Aufrufe, die die Schreibstelle fuer Anwenderdateien benutzen darf. */
    private static final Set<String> ERLAUBTE_FILES_ANWENDER_SCHREIBSTELLE = Set.of("readAttributes", "isSameFile",
            "move", "deleteIfExists");

    /**
     * Wer die neuen Stellen nennen darf: Schluessel ist der Klassenname, Wert die erlaubten Dateien (Modul/Datei).
     * Eine eigene Karte; {@link #ERLAUBTE_NUTZER} bleibt wortgleich.
     */
    static final Map<String, Set<String>> ANWENDER_NUTZER = Map.of(
            "AnwenderdateiLesestelle", Set.of("io/Dateien.java", "io/AnwenderdateiLesestelle.java"),
            "AnwenderdateiSchreibstelle", Set.of("io/Dateien.java", "io/AnwenderdateiSchreibstelle.java"));

    /** Verstoesse gegen die Positivliste der Schreibstelle fuer Anwenderdateien (enger als die des Tresors). */
    static List<String> verstoesseDerAnwenderSchreibstelle(String text) {
        String t = normalisiert(text);
        List<String> verstoesse = new ArrayList<>(verstoesseImIoSchreibstelle(t));
        verstoesse.addAll(treffer(t, NUR_SCHREIBSTELLE_VERBOTEN));
        verstoesse.addAll(treffer(t, List.of("newDirectoryStream", "createDirector", "setPosixFilePermissions")));
        List<String> lesen = new ArrayList<>(LESE_APIS);
        lesen.removeAll(IN_ANWENDER_SCHREIBSTELLE_ERLAUBT);
        verstoesse.addAll(treffer(t, lesen));
        Matcher files = FILES_AUFRUF.matcher(t);
        while (files.find()) {
            if (!ERLAUBTE_FILES_ANWENDER_SCHREIBSTELLE.contains(files.group(1))) {
                verstoesse.add("Files." + files.group(1));
            }
        }
        Matcher art = OEFFNUNGSART.matcher(t);
        while (art.find()) {
            if (!ERLAUBTE_OEFFNUNGSARTEN_SCHREIBSTELLE.contains(art.group(1))) {
                verstoesse.add("StandardOpenOption." + art.group(1));
            }
        }
        Matcher kopie = KOPIEROPTION.matcher(t);
        while (kopie.find()) {
            if (!ERLAUBTE_KOPIEROPTIONEN_SCHREIBSTELLE.contains(kopie.group(1))) {
                verstoesse.add("StandardCopyOption." + kopie.group(1));
            }
        }
        if (vorkommen(t, "Thread.") > 0) {
            verstoesse.add("Thread.");
        }
        if (VERAENDERBARES_STATISCHES_FELD.matcher(text).find()) {
            verstoesse.add("veraenderbares statisches Feld");
        }
        return verstoesse;
    }

    /** Regel "die neuen Stellen nur aus der Fassade": Verstoesse einer Datei ({@code modul} und Dateiname). */
    static List<String> anwenderNutzerVerstoesse(String modul, String datei, String text) {
        List<String> verstoesse = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : ANWENDER_NUTZER.entrySet()) {
            if (wort(text, e.getKey()) > 0 && !e.getValue().contains(modul + "/" + datei)) {
                verstoesse.add(modul + "/" + datei + ": " + e.getKey());
            }
        }
        return verstoesse;
    }

    @Test
    void dieAnwenderLesestelleKenntNurLesen_ohneSchreibApi_mitBegrenztemLesenOhneLinkverfolgung() throws IOException {
        String quelltext = tresorText(ANWENDER_LESESTELLE);

        assertEquals(List.of(), verstoesseDerLesestelle(quelltext));
        assertEquals(List.of(), treffer(quelltext, SCHREIB_APIS));
        assertEquals(1, vorkommen(quelltext, "Files.readAttributes"), "eine Attributabfrage (Hilfsmethode)");
        assertEquals(2, vorkommen(quelltext, "attribute(datei)"), "zweimal: vor und nach dem Lesen");
        assertEquals(1, vorkommen(quelltext, "Files.newInputStream"), "genau ein Oeffnen");
        assertEquals(1, vorkommen(quelltext, "StandardOpenOption.READ"), "nur Lesen");
        assertEquals(2, vorkommen(quelltext, "LinkOption.NOFOLLOW_LINKS"), "Attribute und Oeffnen ohne Linkverfolgung");
        assertEquals(2, vorkommen(quelltext, "readNBytes(grenze + 1)"), "begrenztes Lesen: Datei und Strom");
        assertEquals(1, vorkommen(quelltext, "Path.of("), "der Pfad entsteht an genau einer Stelle");
        assertEquals(List.of("java.io.IOException", "java.io.InputStream", "java.nio.file.Files",
                "java.nio.file.LinkOption", "java.nio.file.Path", "java.nio.file.StandardOpenOption",
                "java.nio.file.attribute.BasicFileAttributes"), importe(quelltext));
        assertFalse(VERAENDERBARES_STATISCHES_FELD.matcher(quelltext).find());
    }

    @Test
    void dieAnwenderSchreibstelleKenntNurDiePositivliste() throws IOException {
        String quelltext = tresorText(ANWENDER_SCHREIBSTELLE);

        assertEquals(List.of(), verstoesseDerAnwenderSchreibstelle(quelltext));
        assertEquals(2, vorkommen(quelltext, "Files.readAttributes"), "Attribute des Ziels und Schreibschutz");
        assertEquals(1, vorkommen(quelltext, "Files.isSameFile"), "genau ein Vergleich mit den Quellen");
        assertEquals(1, vorkommen(quelltext, "Files.move"), "genau ein Verschieben");
        assertEquals(1, vorkommen(quelltext, "StandardCopyOption.ATOMIC_MOVE"), "nur atomar, kein Ausweichen");
        assertEquals(1, vorkommen(quelltext, "Files.deleteIfExists"), "genau ein Loeschen (nur eigene Dateien)");
        assertEquals(1, vorkommen(quelltext, "FileChannel.open"), "genau ein Anlegen");
        assertEquals(1, vorkommen(quelltext, "StandardOpenOption.CREATE_NEW"), "kein Ueberschreiben");
        assertEquals(1, vorkommen(quelltext, "StandardOpenOption.WRITE"), "nur Schreiben");
        assertTrue(vorkommen(quelltext, "LinkOption.NOFOLLOW_LINKS") >= 3, "ohne Linkverfolgung");
        assertEquals(1, vorkommen(quelltext, "force(true)"), "genau ein Sichern");
        assertEquals(1, vorkommen(quelltext, "new SecureRandom()"), "Zufallsname aus SecureRandom");
        assertEquals(0, vorkommen(quelltext, "newInputStream"), "kein Lesen");
        assertEquals(0, vorkommen(quelltext, "newDirectoryStream"), "kein Aufraeumen nach Namensmuster");
        assertEquals(0, vorkommen(quelltext, "REPLACE_EXISTING"), "kein Ersetzen ohne ATOMIC_MOVE");
        assertEquals(0, vorkommen(quelltext, "Thread"), "kein Schlafen, kein Warten");
        assertEquals(1, wort(quelltext, "mitStoerung"), "der Testeinstieg wird nur definiert");
        assertEquals(1, wort(quelltext, "mitStoerungUndZufall"), "der zweite Testeinstieg wird nur definiert");
        assertEquals(List.of("java.io.IOException", "java.nio.ByteBuffer", "java.nio.channels.FileChannel",
                "java.nio.file.Files", "java.nio.file.InvalidPathException", "java.nio.file.LinkOption",
                "java.nio.file.NoSuchFileException", "java.nio.file.OpenOption", "java.nio.file.Path",
                "java.nio.file.StandardCopyOption", "java.nio.file.StandardOpenOption",
                "java.nio.file.attribute.BasicFileAttributes", "java.nio.file.attribute.DosFileAttributes",
                "java.security.SecureRandom", "java.util.HexFormat", "java.util.List", "java.util.Set"),
                importe(quelltext));
    }

    @Test
    void dieNeuenStellenKommenNurAusDerFassade_dieTestEinstiegeRuftKeinProduktivcodeAuf() throws IOException {
        List<String> verstoesse = new ArrayList<>();
        for (String modul : MODULE) {
            for (Path datei : javaDateien(modul)) {
                verstoesse.addAll(anwenderNutzerVerstoesse(modul, datei.getFileName().toString(), text(datei)));
            }
        }
        assertEquals(List.of(), verstoesse);
        assertEquals(List.of("io/AnwenderdateiSchreibstelle.java=1"), fundstellen("mitStoerung"));
        assertEquals(List.of("io/AnwenderdateiSchreibstelle.java=1"), fundstellen("mitStoerungUndZufall"));
        assertEquals(1, wort(tresorText("Dateien.java"), "AnwenderdateiLesestelle"),
                "genau ein Aufruf der Lesestelle in der Fassade");
    }

    @Test
    void selbsttest_anwenderNutzerRegel_trifftFremdeDateien_nichtDieErlaubten() {
        assertEquals(List.of(), anwenderNutzerVerstoesse("io", "Dateien.java",
                "AnwenderdateiLesestelle.lesen(p, g); AnwenderdateiSchreibstelle.imProgramm();"));
        assertEquals(List.of(), anwenderNutzerVerstoesse("io", "AnwenderdateiLesestelle.java",
                "final class AnwenderdateiLesestelle { }"));
        assertEquals(List.of("ui/Fremd.java: AnwenderdateiLesestelle"),
                anwenderNutzerVerstoesse("ui", "Fremd.java", "AnwenderdateiLesestelle . lesen(p, 1)"));
        assertEquals(List.of("io/Dateiquelle.java: AnwenderdateiSchreibstelle"),
                anwenderNutzerVerstoesse("io", "Dateiquelle.java", "x = AnwenderdateiSchreibstelle::imProgramm;"));
        assertEquals(List.of("io/AnwenderdateiLesestelle.java: AnwenderdateiSchreibstelle"),
                anwenderNutzerVerstoesse("io", "AnwenderdateiLesestelle.java", "AnwenderdateiSchreibstelle.x()"));
        assertEquals(List.of(), anwenderNutzerVerstoesse("ui", "Fremd.java", "MeineAnwenderdateiLesestelleX y;"),
                "ganze Woerter");
    }

    @Test
    void selbsttest_anwenderSchreibstelle_positivlisteSchlaegtAn() {
        String gut = "import java.nio.channels.FileChannel; Files.readAttributes(p, A.class);"
                + " Files.isSameFile(a, b); Files.move(a, b, StandardCopyOption.ATOMIC_MOVE); Files.deleteIfExists(p);"
                + " FileChannel.open(p, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,"
                + " LinkOption.NOFOLLOW_LINKS); Path.of(x);";
        assertEquals(List.of(), verstoesseDerAnwenderSchreibstelle(gut));

        for (String schlecht : List.of("Files.newInputStream(p)", "Files.readAllBytes(p)", "Files.write(p, b)",
                "Files.copy(a, b)", "Files.delete(p)", "Files.lines(p)", "Files.readString(p)", "Files.exists(p)",
                "Files.newDirectoryStream(p)", "Files.createDirectory(p)", "Files.createFile(p)",
                "Files.createTempFile(a, b)", "Files.setAttribute(p, a, b)", "Files.newByteChannel(p)",
                "p.toFile()", "new java.io.File(x)", "StandardOpenOption.TRUNCATE_EXISTING",
                "StandardOpenOption.APPEND", "StandardOpenOption.READ", "StandardCopyOption.REPLACE_EXISTING",
                "StandardCopyOption.COPY_ATTRIBUTES", "Files.move(a, b, StandardCopyOption.REPLACE_EXISTING)",
                "System.getProperty(\"user.home\")", "System.getenv()", "System.out.println(1)",
                "Thread.sleep(5);", "Thread.currentThread().interrupt();", "import java.nio.channels.Channels;",
                "java.nio.channels.FileChannel k;", "new Socket()", "new RandomAccessFile(f, m)",
                "static int zaehler;", "private static byte[] puffer;", "import static java.nio.file.Files.*;",
                "new FileOutputStream(f)", "Class.forName(x)", "run(Files::move)", "Paths.get(x)",
                "FileSystems.getDefault()")) {
            assertFalse(verstoesseDerAnwenderSchreibstelle(gut + "\n" + schlecht).isEmpty(), schlecht);
        }
        // konstante statische Felder sind erlaubt
        assertEquals(List.of(), verstoesseDerAnwenderSchreibstelle(gut + "\n    static final int X = 1;\n"
                + "    private static final String Y = \"y\";\n    static boolean f(int a) { return true; }\n"));
    }

    @Test
    void selbsttest_anwenderSchreibstelle_umgehungenMitLeerraumUndEscape() {
        assertFalse(verstoesseDerAnwenderSchreibstelle("Files\n   . newInputStream (p)").isEmpty());
        assertFalse(verstoesseDerAnwenderSchreibstelle("Files . delete (p);").isEmpty());
        assertFalse(verstoesseDerAnwenderSchreibstelle("Fil" + "\\" + "u0065s.write(p, b);").isEmpty());
        assertFalse(verstoesseDerAnwenderSchreibstelle("Thread . sleep (5)").isEmpty());
        assertFalse(verstoesseDerAnwenderSchreibstelle("StandardOpenOption .  APPEND").isEmpty());
        assertEquals(List.of(), verstoesseDerAnwenderSchreibstelle("Files . isSameFile (a, b);"));
    }
}
