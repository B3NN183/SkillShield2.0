package de.skillshield.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Waechter ueber die Quelltexte des Produktivcodes von {@code skillshield-vault} (tresor-grundlage T-3, Plan 4, 7.4,
 * Nachtraege zu T-2, Punkt 3, 5, 6c und 7, und Nachtrag zu T-3, Punkt 2). Die Quellen werden rekursiv gelesen
 * (auch Unterpakete und {@code package-info}); Kommentare werden immer, Zeichenketten bei den meisten Regeln
 * abgezogen, Leerraum wird geglaettet, und gezaehlt wird ueber Token, nicht ueber {@code name(}. Regeln:
 * <ul>
 * <li>IMPORT, QUALIFIZIERT: nur die Pakete aus Plan Kap. 4, als Import und als voll qualifizierter Name im Code.
 * <li>API: keine Datei-, Netz-, Prozess-, Konsolen-, Logging-, Reflexions-, Aufrufhandle-, Umgebungs- und
 * Regex-APIs, kein {@code new String(}, {@code String.valueOf(}, {@code Arrays.toString(}, {@code getText(},
 * nichts aus {@code de.skillshield.core}, kein {@code getMessage(}/{@code getCause(}.
 * <li>STIL: Zeilen hoechstens 120 Zeichen, keine Unicode-Escapes.
 * <li>NORMALIZER: genau ein {@code normalize} (in {@code Schluesselableitung}), kein {@code isNormalized}; der
 * Zweig fuer Passwoerter unter U+0300 enthaelt keinen {@code Normalizer}-, {@code CharBuffer}- oder
 * {@code String}-Aufruf (Nachtrag zu T-3, Punkt 1).
 * <li>ABLEITUNG, AUFRAEUMEN: {@code PBKDF2}, {@code SecretKeyFactory}, {@code PBEKeySpec}, {@code generateSecret}
 * nur in {@code Schluesselableitung}, genau ein {@code getInstance} einer Schluesselfabrik; das Wort
 * {@code ableitungen} (Zaehler) kommt ausserhalb der Ableitung nie vor, auch nicht als Methodenreferenz.
 * <li>VERSCHLUESSELUNG, NONCE: je genau ein {@code ENCRYPT_MODE} und {@code DECRYPT_MODE}, zwei
 * {@code Cipher.getInstance}, nur AES/GCM/NoPadding, {@code new GCMParameterSpec(TAG_BYTES * 8, nonce)} in der
 * einzigen Stelle; {@code verschluesselnMitNonce} genau dreimal (Definition und zwei Aufrufe), die Rumpfe von
 * {@code verschluesseln}, {@code verschluesselnMitVorgaben} und {@code neuerSalt} sind auf ihren geglaetteten Text
 * festgelegt (zwischen {@code nextBytes} und dem Aufruf steht keine Anweisung).
 * <li>ZUFALL, FORMAT_VERBOTEN: {@code SecureRandom} nur in {@code TresorFormat}, genau ein Feld mit
 * {@code new SecureRandom()}; dort kein {@code Random}, keine Zeit, kein Seed, kein {@code getInstance},
 * kein {@code MessageDigest}, kein {@code Mac}.
 * <li>FELD: Positivliste fuer alle Klassen des Moduls: nur {@code static final}-Konstanten einfacher Typen mit
 * Initialisierer, {@code KENNUNG}, das eine Zufallsfeld und der benannte Ableitungszaehler.
 * <li>VORGABE: {@code verschluesselnMitVorgaben} kommt im Produkt genau einmal vor (Definition), auch nicht als
 * Methodenreferenz; im Testbaum nur in benannten Tests, nie in der Pruefstand-Huelle.
 * <li>FEHLERTEXT: {@code throw} nur mit {@code new} und festem Text oder ohne Argument.
 * <li>TOSTRING: kein {@code toString()} nennt Salt, Nonce, Iterationszahl, Schluessel, Passwort oder Inhalt.
 * <li>ZERLEGER: {@code Eintraege.zerlegen} ueberschreibt bei Ablehnung die kopierten Datenfelder.
 * </ul>
 * Selbsttests stellen jede Umgehung nach und belegen, dass die Regel anschlaegt.
 */
class VaultQuellenWaechterTest {

    private static final Path MAIN = Path.of("src/main/java/de/skillshield/vault");
    private static final Path TEST = Path.of("src/test/java/de/skillshield/vault");

    private static final Set<String> ERLAUBTE_NAMEN = Set.of("java.io.IOException", "java.nio.ByteBuffer",
            "java.nio.CharBuffer", "java.security.GeneralSecurityException", "java.security.MessageDigest",
            "java.security.SecureRandom", "java.text.Normalizer", "javax.security.auth.DestroyFailedException",
            "java.util.Arrays", "java.util.ArrayList", "java.util.Collections", "java.util.EnumSet",
            "java.util.HashMap", "java.util.HashSet", "java.util.LinkedHashMap", "java.util.List",
            "java.util.Map", "java.util.Objects", "java.util.Optional", "java.util.Set", "java.util.SortedMap",
            "java.util.TreeMap", "java.util.TreeSet");

    private static final List<String> VERBOTENE_APIS = List.of("java.nio.file", "java.io.File", "FileInputStream",
            "FileOutputStream", "RandomAccessFile", "java.net", "ProcessBuilder", "Runtime.", "System.console",
            "System.out", "System.err", "System.exit", "System.getProperty", "System.getenv", "java.lang.reflect",
            "java.lang.invoke", "java.util.logging", "Class.forName", "setAccessible", "getDeclared",
            "java.util.regex", "Pattern", ".matches(", ".split(", ".replaceAll(", ".replaceFirst(", "new String(",
            "String.valueOf(", "Arrays.toString(", "getText(", "de.skillshield.core", "getMessage(", "getCause(",
            "initCause(", "printStackTrace(", "addSuppressed(");

    private static final Set<String> VERBOTENE_TOKEN = Set.of("Mac", "MethodHandle", "MethodHandles", "VarHandle",
            "Logger", "PrintStream", "Unsafe", "Thread", "Process");

    private static final List<String> FORMAT_VERBOTEN_TEXT = List.of("System.nanoTime", "System.currentTimeMillis",
            "setSeed", "SecureRandom.getInstance", "getInstanceStrong", "java.util.Random");

    private static final Set<String> FORMAT_VERBOTEN_TOKEN = Set.of("Random", "ThreadLocalRandom",
            "SplittableRandom", "MessageDigest", "Mac", "Instant", "Clock", "LocalDateTime", "AtomicInteger",
            "AtomicLong", "LongAdder");

    private static final Set<String> TOSTRING_VERBOTEN = Set.of("salt", "nonce", "iterationen", "schluessel",
            "passwort", "klartext", "eintraege", "daten", "chiffratLaenge");

    private static final String ZUFALLSFELD = "private static final SecureRandom ZUFALL = new SecureRandom();";

    private static final String RUMPF_VERSCHLUESSELN = "byte[] nonce = new byte[12]; ZUFALL.nextBytes(nonce); "
            + "return verschluesselnMitNonce(schluessel, salt, iterationen, nonce, klartext);";
    /** Rumpf der einzigen Verschluesselungsstelle, Leerraum geglaettet, mit Zeichenketten. */
    private static final String RUMPF_MIT_NONCE = "if (schluessel == null || schluessel.length != "
            + "Schluesselableitung.SCHLUESSEL_BYTES) { throw new IllegalArgumentException(\"schluessel\"); } "
            + "if (klartext == null || klartext.length > Eintraege.MAX_KLARTEXT) { "
            + "throw new IllegalArgumentException(\"klartext\"); } "
            + "byte[] kopf = kopfBauen(iterationen, salt, nonce, klartext.length + TAG_BYTES); "
            + "byte[] chiffrat = null; try { Cipher chiffre = Cipher.getInstance(\"AES/GCM/NoPadding\"); "
            + "chiffre.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, \"AES\"), "
            + "new GCMParameterSpec(TAG_BYTES * 8, nonce)); chiffre.updateAAD(kopf); "
            + "chiffrat = chiffre.doFinal(klartext); "
            + "if (chiffrat.length != klartext.length + TAG_BYTES) { "
            + "throw new IllegalStateException(\"Verschluesselung\"); } "
            + "byte[] datei = new byte[KOPF_BYTES + chiffrat.length]; "
            + "System.arraycopy(kopf, 0, datei, 0, KOPF_BYTES); "
            + "System.arraycopy(chiffrat, 0, datei, KOPF_BYTES, chiffrat.length); return datei; "
            + "} catch (GeneralSecurityException e) { throw new IllegalStateException(\"Verschluesselung\"); } "
            + "finally { if (chiffrat != null) { Arrays.fill(chiffrat, (byte) 0); } }";
    private static final String RUMPF_VORGABEN =
            "return verschluesselnMitNonce(schluessel, salt, iterationen, nonce, klartext);";
    private static final String RUMPF_NEUER_SALT = "byte[] salt = new byte[16]; ZUFALL.nextBytes(salt); "
            + "return salt;";

    // ---------------------------------------------------------------------------------- Quellen lesen

    /** Alle {@code .java}-Dateien unter {@code ordner}, rekursiv; Schluessel ist der relative Pfad mit {@code /}. */
    static Map<String, String> lese(Path ordner) throws IOException {
        Map<String, String> quellen = new TreeMap<>();
        try (Stream<Path> dateien = Files.walk(ordner)) {
            for (Path p : (Iterable<Path>) dateien.sorted()::iterator) {
                String name = p.getFileName().toString();
                if (Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) && name.endsWith(".java")) {
                    String schluessel = ordner.relativize(p).toString().replace('\\', '/');
                    quellen.put(schluessel, Files.readString(p, StandardCharsets.UTF_8));
                }
            }
        }
        return quellen;
    }

    // ---------------------------------------------------------------------------------- Textwerkzeuge

    /**
     * Entfernt Zeilen- und Blockkommentare; Zeichen- und Zeichenkettenliterale bleiben mit Inhalt
     * ({@code literaleBehalten}) oder werden geleert (nur die Anfuehrungszeichen bleiben).
     */
    static String bereinigt(String quelle, boolean literaleBehalten) {
        StringBuilder aus = new StringBuilder();
        int i = 0;
        int n = quelle.length();
        while (i < n) {
            char c = quelle.charAt(i);
            char d = i + 1 < n ? quelle.charAt(i + 1) : '\0';
            if (c == '/' && d == '/') {
                while (i < n && quelle.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && d == '*') {
                i += 2;
                while (i + 1 < n && !(quelle.charAt(i) == '*' && quelle.charAt(i + 1) == '/')) {
                    if (quelle.charAt(i) == '\n') {
                        aus.append('\n');
                    }
                    i++;
                }
                i += 2;
            } else if (c == '"' || c == '\'') {
                aus.append(c);
                i++;
                while (i < n && quelle.charAt(i) != c) {
                    int laenge = quelle.charAt(i) == '\\' ? 2 : 1;
                    if (literaleBehalten) {
                        aus.append(quelle, i, Math.min(n, i + laenge));
                    }
                    i += laenge;
                }
                aus.append(c);
                i++;
            } else {
                aus.append(c);
                i++;
            }
        }
        return aus.toString();
    }

    static List<String> tokens(String code) {
        List<String> tokens = new ArrayList<>();
        StringBuilder t = new StringBuilder();
        for (int i = 0; i <= code.length(); i++) {
            char c = i < code.length() ? code.charAt(i) : ' ';
            if (Character.isLetterOrDigit(c) || c == '_' || c == '$') {
                t.append(c);
            } else if (t.length() > 0) {
                tokens.add(t.toString());
                t.setLength(0);
            }
        }
        return tokens;
    }

    static int zaehle(String text, String teil) {
        int anzahl = 0;
        for (int i = text.indexOf(teil); i >= 0; i = text.indexOf(teil, i + teil.length())) {
            anzahl++;
        }
        return anzahl;
    }

    static int zaehleToken(String code, String token) {
        int anzahl = 0;
        for (String t : tokens(code)) {
            if (t.equals(token)) {
                anzahl++;
            }
        }
        return anzahl;
    }

    static String leerzeichenGlatt(String text) {
        StringBuilder aus = new StringBuilder();
        boolean leer = false;
        for (char c : text.toCharArray()) {
            if (Character.isWhitespace(c)) {
                leer = aus.length() > 0;
            } else {
                if (leer) {
                    aus.append(' ');
                    leer = false;
                }
                aus.append(c);
            }
        }
        return aus.toString();
    }

    /** Rumpf der ersten Methode, deren Kopf mit {@code kopf} beginnt; leer, wenn es sie nicht gibt. */
    static String rumpf(String code, String kopf) {
        int start = code.indexOf(kopf);
        if (start < 0) {
            return "";
        }
        int offen = code.indexOf('{', start);
        if (offen < 0) {
            return "";
        }
        int tiefe = 0;
        for (int i = offen; i < code.length(); i++) {
            if (code.charAt(i) == '{') {
                tiefe++;
            } else if (code.charAt(i) == '}') {
                tiefe--;
                if (tiefe == 0) {
                    return code.substring(offen + 1, i);
                }
            }
        }
        return "";
    }

    private enum Art { TYP, BLOCK, INIT }

    private static final Set<String> TYP_SCHLUESSEL = Set.of("class", "record", "enum", "interface");

    /** Ein Rahmen des Klammerstapels; {@code enumKonstanten}: in einem Enum vor dem ersten Semikolon. */
    private static final class Rahmen {
        private final Art art;
        private boolean enumKonstanten;

        private Rahmen(Art art, boolean enumKonstanten) {
            this.art = art;
            this.enumKonstanten = enumKonstanten;
        }
    }

    /** Felder und Bauformen, die die Positivliste nicht kennt (Initialisierer, lokale Typen, Enum-Rumpfe). */
    record Scan(List<String> felder, List<String> probleme) {
    }

    /**
     * Zerlegt den Quelltext nach Klammern: sammelt alle Felder aller Klassen, Records und Enums (Leerzeichen
     * geglaettet, ohne Semikolon; auch geschachtelte Typen) und meldet statische und Instanz-Initialisierer,
     * Typdeklarationen in Methodenrumpfen, Enum-Konstanten mit Rumpf und anonyme Klassen.
     */
    static Scan scan(String code) {
        List<String> felder = new ArrayList<>();
        List<String> probleme = new ArrayList<>();
        Deque<Rahmen> stapel = new ArrayDeque<>();
        StringBuilder aktuell = new StringBuilder();
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            Rahmen oben = stapel.peek();
            Art ort = oben == null ? Art.TYP : oben.art;
            if (c == '{') {
                String kopf = leerzeichenGlatt(aktuell.toString());
                boolean typKopf = tokens(kopf).stream().anyMatch(TYP_SCHLUESSEL::contains);
                boolean anonym = kopf.contains("new ") && kopf.endsWith(")");
                Art art = Art.BLOCK;
                if (typKopf) {
                    art = Art.TYP;
                    if (ort == Art.BLOCK) {
                        probleme.add("Typdeklaration in einem Methodenrumpf: " + ausschnitt(kopf));
                    }
                } else if (ort == Art.TYP && kopf.indexOf('=') >= 0) {
                    art = Art.INIT;
                } else if (ort == Art.TYP && oben != null && (kopf.isEmpty() || kopf.equals("static"))) {
                    probleme.add("Initialisierer ('" + kopf + "{'): ein Initialisierer ist verboten");
                } else if (ort == Art.TYP && oben != null && oben.enumKonstanten) {
                    probleme.add("Enum-Konstante mit Rumpf: " + ausschnitt(kopf));
                } else if (ort != Art.INIT && anonym) {
                    probleme.add("anonyme Klasse: " + ausschnitt(kopf));
                }
                if (art != Art.INIT && ort != Art.INIT) {
                    aktuell.setLength(0);
                }
                stapel.push(new Rahmen(art, typKopf && tokens(kopf).contains("enum")));
            } else if (c == '}') {
                Rahmen r = stapel.isEmpty() ? null : stapel.pop();
                Rahmen neu = stapel.peek();
                boolean inInit = neu != null && neu.art == Art.INIT;
                if (!inInit && (r == null || r.art != Art.INIT)) {
                    aktuell.setLength(0);
                }
            } else if (c == ';') {
                if (oben != null && oben.art == Art.TYP) {
                    String feld = leerzeichenGlatt(aktuell.toString());
                    if (!feld.isEmpty()) {
                        felder.add(feld);
                    }
                    oben.enumKonstanten = false;
                }
                aktuell.setLength(0);
            } else if (ort != Art.INIT) {
                aktuell.append(c);
            }
        }
        return new Scan(felder, probleme);
    }

    static List<String> felder(String code) {
        return scan(code).felder();
    }

    private static final Map<String, String> RECORDS = Map.of(
            "Kopf", "record Kopf(int iterationen, byte[] salt, byte[] nonce, int chiffratLaenge)",
            "Entschluesselt", "record Entschluesselt(Ausgang ausgang, SortedMap<String, byte[]> eintraege)");

    /** Records nur aus der Positivliste, mit genau den bekannten Komponenten und je einem eigenen toString(). */
    private static void records(String datei, String code, List<String> v) {
        List<String> t = tokens(code);
        for (int i = 0; i + 1 < t.size(); i++) {
            if (!t.get(i).equals("record")) {
                continue;
            }
            String name = t.get(i + 1);
            String erwartet = RECORDS.get(name);
            int start = code.indexOf("record " + name);
            if (erwartet == null || start < 0) {
                v.add("FELD: Record nicht auf der Positivliste in " + datei + ": " + name);
                continue;
            }
            String ist = leerzeichenGlatt(code.substring(start, code.indexOf('{', start)));
            if (!ist.equals(erwartet)) {
                v.add("FELD: Komponenten von Record " + name + " weichen ab in " + datei + ". Ist: " + ist);
            }
            if (!rumpf(code, "record " + name).contains("String toString()")) {
                v.add("TOSTRING: Record " + name + " in " + datei + " hat kein eigenes toString()");
            }
        }
    }

    // ---------------------------------------------------------------------------------- Regeln

    private static boolean istFormat(String datei) {
        return datei.equals("TresorFormat.java");
    }

    private static boolean istAbleitung(String datei) {
        return datei.equals("Schluesselableitung.java");
    }

    /** Alle Verstoesse des Produktivcodes; jeder Eintrag beginnt mit der Regel, dann folgt die Datei. */
    static List<String> verstoesse(Map<String, String> quellen) {
        List<String> v = new ArrayList<>();
        Map<String, String> mitLiteralen = new TreeMap<>();
        Map<String, String> ohneLiterale = new TreeMap<>();
        for (Map.Entry<String, String> e : quellen.entrySet()) {
            mitLiteralen.put(e.getKey(), bereinigt(e.getValue(), true));
            ohneLiterale.put(e.getKey(), bereinigt(e.getValue(), false));
        }
        stil(quellen, v);
        importe(ohneLiterale, v);
        qualifiziert(ohneLiterale, v);
        apis(ohneLiterale, v);
        normalizer(ohneLiterale, v);
        ableitung(mitLiteralen, ohneLiterale, v);
        verschluesselung(mitLiteralen, ohneLiterale, v);
        zufall(ohneLiterale, v);
        formatVerboten(ohneLiterale, v);
        felderPruefen(ohneLiterale, v);
        vorgabe(ohneLiterale, v);
        fehlertexte(ohneLiterale, v);
        toStrings(ohneLiterale, v);
        zerleger(ohneLiterale, v);
        return v;
    }

    private static void stil(Map<String, String> roh, List<String> v) {
        for (Map.Entry<String, String> e : roh.entrySet()) {
            String text = e.getValue();
            for (String zeile : text.split("\n", -1)) {
                String ohneCr = zeile.endsWith("\r") ? zeile.substring(0, zeile.length() - 1) : zeile;
                if (ohneCr.length() > 120) {
                    v.add("STIL: Zeile ueber 120 Zeichen in " + e.getKey() + ": " + ausschnitt(ohneCr));
                }
            }
            // jedes Backslash-u (auch mit mehreren u) kann Code vor allen Regeln verstecken
            int escape = text.indexOf("\\" + "u");
            if (escape >= 0) {
                v.add("ESCAPE: Unicode-Escape in " + e.getKey() + ": " + ausschnitt(text.substring(escape)));
            }
            // ein einzelnes CR beendet einen Zeilenkommentar, ohne dass die Regeln eine neue Zeile sehen
            for (int i = text.indexOf('\r'); i >= 0; i = text.indexOf('\r', i + 1)) {
                if (i + 1 >= text.length() || text.charAt(i + 1) != '\n') {
                    v.add("ESCAPE: einzelnes CR in " + e.getKey() + ": " + ausschnitt(text.substring(0, i)
                            .substring(Math.max(0, i - 60))));
                }
            }
        }
    }

    /** Kurzer, leerzeichengeglaetteter Ausschnitt fuer Meldungen (Quelltext des Produkts, keine Testdaten). */
    static String ausschnitt(String text) {
        String glatt = leerzeichenGlatt(text);
        return glatt.length() > 100 ? glatt.substring(0, 100) + " ..." : glatt;
    }

    /** Ein Name ist erlaubt, wenn er (oder ein Praefix vor einem Punkt) auf der Positivliste steht. */
    static boolean erlaubterName(String name) {
        for (String erlaubt : ERLAUBTE_NAMEN) {
            if (name.equals(erlaubt) || name.startsWith(erlaubt + ".")) {
                return true;
            }
        }
        return name.startsWith("javax.crypto.") && !name.endsWith("*") && !name.startsWith("javax.crypto.Mac");
    }

    private static void importe(Map<String, String> code, List<String> v) {
        for (Map.Entry<String, String> e : code.entrySet()) {
            for (String zeile : e.getValue().split("\n")) {
                String z = zeile.strip();
                if (!z.startsWith("import ")) {
                    continue;
                }
                String ziel = z.substring("import ".length()).replace(";", "").strip();
                if (!erlaubterName(ziel) || ziel.startsWith("static ")) {
                    v.add("IMPORT: nicht erlaubt in " + e.getKey() + ": " + ausschnitt(ziel));
                }
            }
        }
    }

    /** Voll qualifizierte {@code java.}- und {@code javax.}-Namen im Code (ausserhalb von Importzeilen). */
    private static void qualifiziert(Map<String, String> code, List<String> v) {
        for (Map.Entry<String, String> e : code.entrySet()) {
            for (String zeile : e.getValue().split("\n")) {
                String z = zeile.strip();
                if (z.startsWith("import ") || z.startsWith("package ")) {
                    continue;
                }
                for (String start : List.of("java.", "javax.", "sun.", "jdk.", "com.")) {
                    for (int i = z.indexOf(start); i >= 0; i = z.indexOf(start, i + 1)) {
                        boolean grenze = i == 0 || !(Character.isLetterOrDigit(z.charAt(i - 1))
                                || z.charAt(i - 1) == '_' || z.charAt(i - 1) == '.' || z.charAt(i - 1) == '$');
                        if (!grenze) {
                            continue;
                        }
                        int ende = i;
                        while (ende < z.length() && (Character.isLetterOrDigit(z.charAt(ende))
                                || z.charAt(ende) == '.' || z.charAt(ende) == '_' || z.charAt(ende) == '$')) {
                            ende++;
                        }
                        String name = z.substring(i, ende);
                        if (name.endsWith(".")) {
                            name = name.substring(0, name.length() - 1);
                        }
                        if (!erlaubterName(name)) {
                            v.add("QUALIFIZIERT: Name nicht erlaubt in " + e.getKey() + ": " + name);
                        }
                    }
                }
            }
        }
    }

    private static void apis(Map<String, String> code, List<String> v) {
        for (Map.Entry<String, String> e : code.entrySet()) {
            for (String api : VERBOTENE_APIS) {
                if (e.getValue().contains(api)) {
                    v.add("API: verboten in " + e.getKey() + " (" + api + ")");
                }
            }
            for (String token : VERBOTENE_TOKEN) {
                if (zaehleToken(e.getValue(), token) > 0) {
                    v.add("API: " + token + " in " + e.getKey());
                }
            }
        }
    }

    private static void normalizer(Map<String, String> code, List<String> v) {
        int gesamt = 0;
        for (Map.Entry<String, String> e : code.entrySet()) {
            int n = zaehleToken(e.getValue(), "normalize");
            gesamt += n;
            if (n > 0 && !istAbleitung(e.getKey())) {
                v.add("NORMALIZER: ausserhalb der Ableitung in " + e.getKey());
            }
            if (zaehleToken(e.getValue(), "isNormalized") > 0) {
                v.add("NORMALIZER: isNormalized ist verboten (es ruft toString auf) in " + e.getKey());
            }
        }
        if (gesamt != 1) {
            v.add("NORMALIZER: erwartet genau ein normalize");
        }
        String a = code.getOrDefault("Schluesselableitung.java", "");
        String pruefung = rumpf(a, "boolean nurUnterU0300(");
        for (String t : List.of("Normalizer", "CharBuffer", "String", "toString", "valueOf")) {
            if (zaehleToken(pruefung, t) > 0) {
                v.add("NORMALIZER: die Vorpruefung nutzt " + t);
            }
        }
        String nfc = rumpf(a, "char[] nfc(");
        int normalizer = nfc.indexOf("Normalizer");
        String zweig = normalizer < 0 ? nfc : nfc.substring(0, normalizer);
        String glatt = leerzeichenGlatt(zweig);
        if (normalizer < 0 || !glatt.contains("if (nurUnterU0300(passwort)) { return Arrays.copyOf(passwort, "
                + "passwort.length); }")) {
            v.add("NORMALIZER: der Zweig unter U+0300 kopiert nur das Feld");
        }
        for (String t : List.of("CharBuffer", "String", "toString")) {
            if (zaehleToken(zweig, t) > 0) {
                v.add("NORMALIZER: der Zweig unter U+0300 nutzt " + t);
            }
        }
    }

    private static void ableitung(Map<String, String> mit, Map<String, String> ohne, List<String> v) {
        int fabriken = 0;
        for (Map.Entry<String, String> e : mit.entrySet()) {
            String datei = e.getKey();
            for (String wort : List.of("PBKDF2", "SecretKeyFactory", "PBEKeySpec", "generateSecret")) {
                if (!istAbleitung(datei) && e.getValue().contains(wort)) {
                    v.add("ABLEITUNG: zweite Stelle in " + datei + " (" + wort + ")");
                }
            }
            if (istAbleitung(datei)) {
                fabriken += zaehleToken(ohne.get(datei), "getInstance");
            }
            if (!istAbleitung(datei) && zaehleToken(ohne.get(datei), "ableitungen") > 0) {
                v.add("ABLEITUNG: Zaehler in " + datei);
            }
        }
        String a = ohne.getOrDefault("Schluesselableitung.java", "");
        if (fabriken != 1 || zaehleToken(a, "SecretKeyFactory") != 2) {
            v.add("ABLEITUNG: erwartet genau ein SecretKeyFactory.getInstance(");
        }
        if (zaehleToken(a, "ableitungen") != 1) {
            v.add("ABLEITUNG: der Zaehler wird nur definiert und nie aufgerufen");
        }
        if (!a.contains("clearPassword()") || !a.contains("Arrays.fill(normal") || !a.contains(".destroy()")) {
            v.add("AUFRAEUMEN: clearPassword, Ueberschreiben der NFC-Kopie und destroy fehlen");
        }
    }

    private static void verschluesselung(Map<String, String> mit, Map<String, String> ohne, List<String> v) {
        int encrypt = 0;
        int decrypt = 0;
        int instanzen = 0;
        int nextBytes = 0;
        int spec = 0;
        int mitNonce = 0;
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            String code = e.getValue();
            int en = zaehleToken(code, "ENCRYPT_MODE");
            int cipher = zaehleToken(code, "Cipher");
            encrypt += en;
            decrypt += zaehleToken(code, "DECRYPT_MODE");
            nextBytes += zaehleToken(code, "nextBytes");
            spec += zaehleToken(code, "GCMParameterSpec");
            mitNonce += zaehleToken(code, "verschluesselnMitNonce");
            if (!istFormat(e.getKey()) && (cipher > 0 || en > 0)) {
                v.add("VERSCHLUESSELUNG: ausserhalb von TresorFormat in " + e.getKey());
            }
            if (istFormat(e.getKey())) {
                instanzen += zaehleToken(code, "getInstance");
            }
            String roh = mit.get(e.getKey());
            if (zaehle(roh, "\"AES/") != zaehle(roh, "\"AES/GCM/NoPadding\"")) {
                v.add("VERSCHLUESSELUNG: anderes Verfahren in " + e.getKey());
            }
        }
        if (encrypt != 1 || decrypt != 1) {
            v.add("VERSCHLUESSELUNG: erwartet genau ein ENCRYPT_MODE und ein DECRYPT_MODE");
        }
        if (instanzen != 2) {
            v.add("VERSCHLUESSELUNG: erwartet genau zwei Cipher.getInstance(");
        }
        if (spec != 3) {
            v.add("VERSCHLUESSELUNG: erwartet GCMParameterSpec genau je einmal beim Ver- und Entschluesseln");
        }
        if (nextBytes != 2) {
            v.add("NONCE: erwartet genau zwei nextBytes (Salt und Nonce)");
        }
        if (mitNonce != 3) {
            v.add("NONCE: verschluesselnMitNonce erwartet genau dreimal (Definition und zwei Aufrufe)");
        }
        String f = ohne.getOrDefault("TresorFormat.java", "");
        String fMit = mit.getOrDefault("TresorFormat.java", "");
        festerRumpf(fMit, "byte[] verschluesselnMitNonce(", RUMPF_MIT_NONCE, "VERSCHLUESSELUNG", v);
        festerRumpf(f, "byte[] verschluesseln(", RUMPF_VERSCHLUESSELN, "NONCE", v);
        festerRumpf(f, "byte[] verschluesselnMitVorgaben(", RUMPF_VORGABEN, "NONCE", v);
        festerRumpf(f, "byte[] neuerSalt(", RUMPF_NEUER_SALT, "NONCE", v);
        nonceSchreibend(f, v);
    }

    /** Der Rumpf der Methode muss genau {@code erwartet} sein (Leerraum geglaettet); sonst Ist-Text in der Meldung. */
    private static void festerRumpf(String code, String kopf, String erwartet, String regel, List<String> v) {
        String ist = leerzeichenGlatt(rumpf(code, kopf));
        if (!ist.equals(erwartet)) {
            v.add(regel + ": Rumpf von " + kopf.substring(kopf.indexOf(' ') + 1, kopf.length() - 1)
                    + " weicht ab. Ist: " + ist);
        }
    }

    /** Ohne Leerraum: so sind Zeilenumbrueche und Leerzeichen innerhalb von Namen und Klammern bedeutungslos. */
    private static String kompakt(String code) {
        StringBuilder aus = new StringBuilder();
        for (char c : code.toCharArray()) {
            if (!Character.isWhitespace(c)) {
                aus.append(c);
            }
        }
        return aus.toString();
    }

    /** Argumenttext des Aufrufs, dessen Name bei {@code von} beginnt und mit einer Klammer folgt; sonst leer. */
    private static String argumente(String kompakt, int klammerAuf) {
        int tiefe = 0;
        for (int i = klammerAuf; i < kompakt.length(); i++) {
            if (kompakt.charAt(i) == '(') {
                tiefe++;
            } else if (kompakt.charAt(i) == ')') {
                tiefe--;
                if (tiefe == 0) {
                    return kompakt.substring(klammerAuf + 1, i);
                }
            }
        }
        return "";
    }

    /**
     * Die Nonce wird nur an einer Stelle erzeugt und sonst nie geschrieben: kein {@code nonce[}, keine weitere
     * Zuweisung, kein Zusammengesetzt-Zuweisen, kein {@code arraycopy}, {@code fill}, {@code wrap} oder
     * {@code setAll} auf die Nonce (Nachtrag zu T-3, Punkt 2 und 7).
     */
    private static void nonceSchreibend(String code, List<String> v) {
        String k = kompakt(code);
        if (k.contains("nonce[")) {
            v.add("NONCE: Indexzugriff in TresorFormat: " + ausschnitt(k.substring(k.indexOf("nonce["))));
        }
        int zuweisungen = 0;
        for (int i = k.indexOf("nonce="); i >= 0; i = k.indexOf("nonce=", i + 1)) {
            if (i + 6 >= k.length() || k.charAt(i + 6) != '=') {
                zuweisungen++;
            }
        }
        if (zuweisungen != 1) {
            v.add("NONCE: erwartet genau eine Zuweisung an nonce (die Erzeugung), gefunden " + zuweisungen);
        }
        for (String op : List.of("nonce+=", "nonce-=", "nonce|=", "nonce&=", "nonce^=", "nonce++", "nonce--",
                "++nonce", "--nonce")) {
            if (k.contains(op)) {
                v.add("NONCE: schreibender Zugriff " + op + " in TresorFormat");
            }
        }
        for (String name : List.of("arraycopy", "fill", "wrap", "setAll")) {
            for (int i = k.indexOf(name + "("); i >= 0; i = k.indexOf(name + "(", i + 1)) {
                String args = argumente(k, i + name.length());
                if (zaehleToken(args.replace(',', ' ').replace('.', ' ').replace('(', ' ').replace(')', ' '),
                        "nonce") > 0) {
                    v.add("NONCE: " + name + " mit der Nonce in TresorFormat: " + name + "(" + args + ")");
                }
            }
        }
    }

    private static void zufall(Map<String, String> ohne, List<String> v) {
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            if (zaehleToken(e.getValue(), "SecureRandom") > 0 && !istFormat(e.getKey())) {
                v.add("ZUFALL: SecureRandom ausserhalb von TresorFormat in " + e.getKey());
            }
        }
        String f = ohne.getOrDefault("TresorFormat.java", "");
        if (zaehleToken(f, "SecureRandom") != 3 || zaehle(f, "new SecureRandom(") != 1
                || zaehle(f, "new SecureRandom()") != 1) {
            v.add("ZUFALL: genau ein Feld mit new SecureRandom() ohne Argument erwartet");
        }
        int felder = 0;
        for (String feld : felder(f)) {
            if (feld.contains("SecureRandom")) {
                felder++;
                if (!(feld + ";").equals(ZUFALLSFELD)) {
                    v.add("ZUFALL: das Zufallsfeld ist nicht private static final ohne Argument");
                }
            }
        }
        if (felder != 1) {
            v.add("ZUFALL: genau ein Zufallsfeld erwartet");
        }
    }

    private static void formatVerboten(Map<String, String> ohne, List<String> v) {
        String f = ohne.getOrDefault("TresorFormat.java", "");
        for (String text : FORMAT_VERBOTEN_TEXT) {
            if (f.contains(text)) {
                v.add("FORMAT_VERBOTEN: " + text);
            }
        }
        for (String token : FORMAT_VERBOTEN_TOKEN) {
            if (zaehleToken(f, token) > 0) {
                v.add("FORMAT_VERBOTEN: " + token);
            }
        }
    }

    /** Positivliste der Felder: Konstanten einfacher Typen, KENNUNG, das Zufallsfeld, der Ableitungszaehler. */
    static boolean feldErlaubt(String datei, String feld) {
        if (istFormat(datei) && (feld + ";").equals(ZUFALLSFELD)) {
            return true;
        }
        if (istFormat(datei) && feld.equals("private static final byte[] KENNUNG =")) {
            return true;
        }
        if (istAbleitung(datei) && feld.equals("private static int zaehler")) {
            return true;
        }
        String rest = feld.startsWith("private ") ? feld.substring("private ".length()) : feld;
        if (!rest.startsWith("static final ")) {
            return false;
        }
        rest = rest.substring("static final ".length());
        String typ = rest.indexOf(' ') < 0 ? "" : rest.substring(0, rest.indexOf(' '));
        int gleich = rest.indexOf(" = ");
        if (!Set.of("int", "long", "boolean").contains(typ) || gleich < 0) {
            return false;
        }
        String name = rest.substring(typ.length() + 1, gleich);
        String init = rest.substring(gleich + 3);
        for (char c : name.toCharArray()) {
            if (!(Character.isUpperCase(c) || Character.isDigit(c) || c == '_')) {
                return false;
            }
        }
        if (zaehleToken(init, "new") > 0) {
            return false;
        }
        for (int i = 1; i < init.length(); i++) {
            char vor = init.charAt(i - 1);
            if (init.charAt(i) == '(' && (Character.isLetterOrDigit(vor) || vor == '_')) {
                return false;
            }
        }
        return true;
    }

    private static void felderPruefen(Map<String, String> ohne, List<String> v) {
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            Scan scan = scan(e.getValue());
            for (String feld : scan.felder()) {
                if (!feldErlaubt(e.getKey(), feld)) {
                    v.add("FELD: Feld nicht auf der Positivliste in " + e.getKey() + ": " + ausschnitt(feld));
                }
            }
            for (String problem : scan.probleme()) {
                v.add("FELD: " + problem + " in " + e.getKey());
            }
            records(e.getKey(), e.getValue(), v);
        }
    }

    private static void vorgabe(Map<String, String> ohne, List<String> v) {
        int vorkommen = 0;
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            vorkommen += zaehleToken(e.getValue(), "verschluesselnMitVorgaben");
        }
        if (vorkommen != 1) {
            v.add("VORGABE: der Einstieg mit vorgegebener Nonce wird nur definiert, nie benutzt");
        }
    }

    private static void fehlertexte(Map<String, String> ohne, List<String> v) {
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            String code = leerzeichenGlatt(e.getValue());
            for (int i = code.indexOf("throw"); i >= 0; i = code.indexOf("throw", i + 1)) {
                boolean links = i == 0 || !(Character.isLetterOrDigit(code.charAt(i - 1)) || code.charAt(i - 1) == '_');
                boolean rechts = i + 5 >= code.length() || !(Character.isLetterOrDigit(code.charAt(i + 5))
                        || code.charAt(i + 5) == '_');
                if (!links || !rechts) {
                    continue;
                }
                String rest = code.substring(i + 5).strip();
                boolean ok = false;
                if (rest.startsWith("new ")) {
                    int klammer = rest.indexOf('(');
                    String name = klammer < 0 ? "" : rest.substring(4, klammer).strip();
                    String nachher = klammer < 0 ? "" : rest.substring(klammer);
                    ok = !name.isEmpty() && (nachher.startsWith("();") || nachher.startsWith("(\"\");"));
                }
                if (!ok) {
                    v.add("FEHLERTEXT: Ausnahme ohne festen Text oder mit Ursache in " + e.getKey() + ": "
                            + ausschnitt("throw " + rest));
                }
            }
        }
    }

    private static void toStrings(Map<String, String> ohne, List<String> v) {
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            String code = e.getValue();
            for (int i = code.indexOf("String toString()"); i >= 0;
                    i = code.indexOf("String toString()", i + 1)) {
                String koerper = rumpf(code.substring(i), "String toString()");
                for (String t : tokens(koerper)) {
                    if (TOSTRING_VERBOTEN.contains(t)) {
                        v.add("TOSTRING: nennt " + t + " in " + e.getKey());
                    }
                }
            }
        }
    }

    private static void zerleger(Map<String, String> ohne, List<String> v) {
        String code = ohne.getOrDefault("Eintraege.java", "");
        String zerlegen = rumpf(code, "Optional<SortedMap<String, byte[]>> zerlegen(");
        if (!zerlegen.contains("loeschen(ergebnis)")
                || !rumpf(code, "void loeschen(").contains("Arrays.fill(")) {
            v.add("ZERLEGER: abgelehnte Klartexte muessen die kopierten Datenfelder ueberschreiben");
        }
    }

    /** Verstoesse der Pruefstand-Huelle: nur uebliche Einstiege, keine eigene Zufallsquelle. */
    static List<String> huelleVerstoesse(String quelle) {
        List<String> v = new ArrayList<>();
        String code = bereinigt(quelle, true);
        for (String verboten : List.of("verschluesselnMitVorgaben", "SecureRandom", "Random", "nanoTime",
                "currentTimeMillis", "Cipher", "SecretKeyFactory", "MessageDigest", "Mac")) {
            if (zaehleToken(code, verboten) > 0) {
                v.add("HUELLE: nutzt " + verboten);
            }
        }
        if (!code.contains("Schluesselableitung.ableiten(") || !code.contains("TresorFormat.verschluesseln(")) {
            v.add("HUELLE: nutzt nicht die ueblichen Einstiege");
        }
        return v;
    }

    // ---------------------------------------------------------------------------------- die echten Quellen

    @Test
    void produktivcode_verstoestNichtGegenDieRegeln() throws IOException {
        Map<String, String> quellen = lese(MAIN);

        assertEquals(List.of(), verstoesse(quellen));
        assertTrue(quellen.keySet().containsAll(Set.of("TresorFormat.java", "Kopf.java", "Eintraege.java",
                "Schluesselableitung.java", "package-info.java")), "T-3-Dateien vorhanden");
    }

    @Test
    void packageInfo_importiertNichtsUndBleibtKommentar() throws IOException {
        String code = bereinigt(Files.readString(MAIN.resolve("package-info.java"), StandardCharsets.UTF_8), true);

        assertEquals("package de.skillshield.vault;", code.strip());
    }

    @Test
    void lese_liestRekursivAuchUnterpakete(@TempDir Path ordner) throws IOException {
        Files.createDirectories(ordner.resolve("unter/paket"));
        Files.writeString(ordner.resolve("A.java"), "class A { }", StandardCharsets.UTF_8);
        Files.writeString(ordner.resolve("unter/paket/B.java"), "class B { }", StandardCharsets.UTF_8);
        Files.writeString(ordner.resolve("unter/Text.txt"), "kein Quelltext", StandardCharsets.UTF_8);

        assertEquals(Set.of("A.java", "unter/paket/B.java"), lese(ordner).keySet());
    }

    @Test
    void testbaum_ruftDenEinstiegMitVorgegebenerNonceNurInBenanntenTestsAuf() throws IOException {
        Set<String> erlaubt = Set.of("TresorFormatTest.java", "TresorReferenzGegenprobeTest.java",
                "VaultQuellenWaechterTest.java");
        for (Map.Entry<String, String> e : lese(TEST).entrySet()) {
            if (!erlaubt.contains(e.getKey())) {
                assertFalse(e.getValue().contains("verschluesselnMitVorgaben"), "Aufruf in " + e.getKey());
            }
        }
    }

    @Test
    void pruefstandHuelle_nutztNurUebelicheEinstiege() throws IOException {
        String quelle = Files.readString(TEST.resolve("TresorProduktPruefling.java"), StandardCharsets.UTF_8);

        assertEquals(List.of(), huelleVerstoesse(quelle));
    }

    // ---------------------------------------------------------------------------------- Selbsttests

    private static Map<String, String> geaendert(String datei, String alt, String neu) throws IOException {
        Map<String, String> quellen = lese(MAIN);
        String quelle = quellen.get(datei);
        assertTrue(quelle.contains(alt), "Selbsttest ist leer: Fundstelle fehlt in " + datei);
        quellen.put(datei, quelle.replace(alt, neu));
        return quellen;
    }

    /** Fuegt {@code code} vor dem privaten Konstruktor von {@code Eintraege} ein. */
    private static Map<String, String> inEintraege(String code) throws IOException {
        return geaendert("Eintraege.java", "private Eintraege() {", code + "\n    private Eintraege() {");
    }

    /** Fuegt {@code code} vor dem privaten Konstruktor von {@code TresorFormat} ein. */
    private static Map<String, String> inFormat(String code) throws IOException {
        return geaendert("TresorFormat.java", "private TresorFormat() {", code + "\n    private TresorFormat() {");
    }

    /** Fuegt {@code code} direkt nach der oeffnenden Klammer der Methode mit dem Kopf {@code kopf} ein. */
    private static Map<String, String> nachKopf(String datei, String kopf, String code) throws IOException {
        Map<String, String> quellen = lese(MAIN);
        String quelle = quellen.get(datei);
        int start = quelle.indexOf(kopf);
        assertTrue(start >= 0, "Selbsttest ist leer: Methode fehlt in " + datei);
        int klammer = quelle.indexOf('{', start);
        quellen.put(datei, quelle.substring(0, klammer + 1) + "\n        " + code + "\n"
                + quelle.substring(klammer + 1));
        return quellen;
    }

    private static boolean schlaegtAn(Map<String, String> quellen, String regel) {
        for (String s : verstoesse(quellen)) {
            if (s.startsWith(regel + ":")) {
                return true;
            }
        }
        return false;
    }

    private static void erwarteAnschlag(Map<String, String> quellen, String regel) {
        assertTrue(schlaegtAn(quellen, regel), "Regel " + regel + " schlaegt nicht an: " + verstoesse(quellen));
    }

    @Test
    void selbsttest_unveraenderteQuellen_schlagenNichtAn() throws IOException {
        assertEquals(List.of(), verstoesse(lese(MAIN)));
    }

    // (a) Methodenreferenz auf den Vorgabe-Einstieg
    @Test
    void selbsttest_a_methodenreferenzAufVorgabeEinstieg() throws IOException {
        erwarteAnschlag(inEintraege("Object r = TresorFormat::verschluesselnMitVorgaben;"), "VORGABE");
        erwarteAnschlag(inFormat("Object r = TresorFormat::verschluesselnMitVorgaben;"), "VORGABE");
    }

    // (b) Aufruf mit Leerzeichen oder Zeilenumbruch vor der Klammer
    @Test
    void selbsttest_b_aufrufMitLeerzeichenOderZeilenumbruchVorDerKlammer() throws IOException {
        erwarteAnschlag(inEintraege("Object x = TresorFormat.verschluesselnMitVorgaben (null, null, 0, null, null);"),
                "VORGABE");
        erwarteAnschlag(inEintraege("Object x = TresorFormat.verschluesselnMitVorgaben\n  (null, null, 0, 0, 0);"),
                "VORGABE");
        erwarteAnschlag(inEintraege("Object x = TresorFormat\n .verschluesselnMitNonce\n (null, null, 0, null, null);"),
                "NONCE");
    }

    // (c) zweite Methode in TresorFormat reicht eine Nonce aus einem Parameter durch
    @Test
    void selbsttest_c_zweiteMethodeReichtNonceAusParameterDurch() throws IOException {
        erwarteAnschlag(inFormat("static byte[] zweite(byte[] s, byte[] salt, int i, byte[] nonce, byte[] k) {\n"
                + "        return verschluesselnMitNonce(s, salt, i, nonce, k);\n    }"), "NONCE");
    }

    // (d) Nonce- oder Zaehlerfeld in einer anderen Klasse des Pakets
    @Test
    void selbsttest_d_nonceOderZaehlerfeldInAndererKlasse() throws IOException {
        erwarteAnschlag(inEintraege("private byte[] nonce;"), "FELD");
        erwarteAnschlag(inEintraege("private static int zaehler;"), "FELD");
        erwarteAnschlag(inEintraege("private long zaehler = 0;"), "FELD");
        erwarteAnschlag(geaendert("Kopf.java", "record Kopf(", "final class Zaehler { static int n; }\nrecord Kopf("),
                "FELD");
    }

    // (e) die Nonce wird nach nextBytes noch angefasst
    @Test
    void selbsttest_e_nonceNachNextBytesVeraendert() throws IOException {
        erwarteAnschlag(geaendert("TresorFormat.java", "ZUFALL.nextBytes(nonce);",
                "ZUFALL.nextBytes(nonce); Arrays.fill(nonce, (byte) 0);"), "NONCE");
        erwarteAnschlag(geaendert("TresorFormat.java", "ZUFALL.nextBytes(nonce);",
                "ZUFALL.nextBytes(nonce); nonce[0] = 1;"), "NONCE");
        erwarteAnschlag(geaendert("TresorFormat.java", "ZUFALL.nextBytes(nonce);",
                "nonce[0] = (byte) ++zaehler;"), "NONCE");
        erwarteAnschlag(geaendert("TresorFormat.java", "byte[] nonce = new byte[12];", ""), "NONCE");
        erwarteAnschlag(geaendert("TresorFormat.java", "byte[] salt = new byte[16];\n        ZUFALL.nextBytes(salt);",
                "byte[] salt = new byte[16];\n        ZUFALL.nextBytes(salt); salt[0] = 0;"), "NONCE");
    }

    // (f) GCMParameterSpec mit anderer Nonce-Quelle
    @Test
    void selbsttest_f_gcmParameterSpecMitAndererNonceQuelle() throws IOException {
        erwarteAnschlag(geaendert("TresorFormat.java", "new GCMParameterSpec(TAG_BYTES * 8, nonce)",
                "new GCMParameterSpec(TAG_BYTES * 8, salt, 0, 12)"), "VERSCHLUESSELUNG");
        erwarteAnschlag(geaendert("TresorFormat.java", "new GCMParameterSpec(TAG_BYTES * 8, nonce)",
                "new GCMParameterSpec(TAG_BYTES * 8, new byte[12])"), "VERSCHLUESSELUNG");
    }

    // (g) Zaehler als Methodenreferenz und Aufrufhandle voll qualifiziert
    @Test
    void selbsttest_g_zaehlerAlsMethodenreferenzUndMethodHandles() throws IOException {
        erwarteAnschlag(inFormat("Object r = Schluesselableitung::ableitungen;"), "ABLEITUNG");
        erwarteAnschlag(inFormat("Object r = Schluesselableitung.ableitungen ();"), "ABLEITUNG");
        erwarteAnschlag(inFormat("Object r = java.lang.invoke.MethodHandles.lookup();"), "QUALIFIZIERT");
        erwarteAnschlag(inFormat("Object r = java.lang.invoke.MethodHandles.lookup();"), "API");
    }

    // (h) Felder ausserhalb der Positivliste in TresorFormat
    @Test
    void selbsttest_h_feldAusserhalbDerPositivliste() throws IOException {
        erwarteAnschlag(inFormat("private static final int[] Z = new int[1];"), "FELD");
        erwarteAnschlag(inFormat("private static final ByteBuffer B = ByteBuffer.allocate(1);"), "FELD");
        erwarteAnschlag(inFormat("private static final byte[] NONCE = new byte[12];"), "FELD");
        erwarteAnschlag(inFormat("private int zaehler;"), "FELD");
        erwarteAnschlag(inFormat("private static long zaehler = 0;"), "FELD");
        erwarteAnschlag(inFormat("static final int N = Math.abs(1);"), "FELD");
        erwarteAnschlag(inFormat("static final Object O = null;"), "FELD");
        erwarteAnschlag(inFormat("enum Haken { A; int zaehler; }"), "FELD");
    }

    // (i) zweite Klasse in einem Unterpaket
    @Test
    void selbsttest_i_klasseImUnterpaket() throws IOException {
        Map<String, String> quellen = lese(MAIN);
        quellen.put("sub/Evil.java", "package de.skillshield.vault.sub;\nfinal class Evil {\n"
                + "    private byte[] nonce;\n}\n");
        erwarteAnschlag(quellen, "FELD");
        Map<String, String> zufall = lese(MAIN);
        zufall.put("sub/Evil.java", "package de.skillshield.vault.sub;\nimport java.security.SecureRandom;\n"
                + "final class Evil {\n    static void f() { new SecureRandom(); }\n}\n");
        erwarteAnschlag(zufall, "ZUFALL");
        Map<String, String> zweiteTresorFormat = lese(MAIN);
        zweiteTresorFormat.put("sub/TresorFormat.java",
                "package de.skillshield.vault.sub;\nfinal class TresorFormat {\n"
                + "    static byte[] x() { Object o = Cipher.ENCRYPT_MODE; return null; }\n}\n");
        erwarteAnschlag(zweiteTresorFormat, "VERSCHLUESSELUNG");
    }

    // (j) voll qualifizierter verbotener Typ ohne Import
    @Test
    void selbsttest_j_vollQualifizierterVerbotenerTypOhneImport() throws IOException {
        erwarteAnschlag(inEintraege("java.util.logging.Logger l = null;"), "QUALIFIZIERT");
        erwarteAnschlag(inEintraege("java.io.PrintStream p = null;"), "QUALIFIZIERT");
        erwarteAnschlag(inEintraege("Object o = new java.util.Random();"), "QUALIFIZIERT");
        erwarteAnschlag(inEintraege("javax.crypto.Mac m = null;"), "QUALIFIZIERT");
        assertFalse(schlaegtAn(inEintraege("Object o = java.util.Arrays.asList(1);"), "QUALIFIZIERT"));
    }

    // (k) throw-Umgehungen
    @Test
    void selbsttest_k_throwUmgehungen() throws IOException {
        erwarteAnschlag(inEintraege("static void w(Exception e) { throw new IllegalStateException(e); }"),
                "FEHLERTEXT");
        erwarteAnschlag(inEintraege("static void w(Exception e) { throw new\n IllegalStateException(e); }"),
                "FEHLERTEXT");
        erwarteAnschlag(inEintraege("static void w(Exception e) { throw\n new IllegalStateException(e); }"),
                "FEHLERTEXT");
        erwarteAnschlag(inEintraege("static void w(Exception e) { RuntimeException x = new IllegalStateException(e);"
                + " throw x; }"), "FEHLERTEXT");
        erwarteAnschlag(inEintraege("static void w(RuntimeException e) { throw e; }"), "FEHLERTEXT");
        erwarteAnschlag(inEintraege("static void w(Exception e) { throw fehler(e); }"), "FEHLERTEXT");
        erwarteAnschlag(geaendert("Schluesselableitung.java", "throw new IllegalStateException(\"Ableitung\");",
                "throw new IllegalStateException(\"Ableitung\", e);"), "FEHLERTEXT");
        erwarteAnschlag(geaendert("Eintraege.java", "throw new IllegalArgumentException(\"eintraege\")",
                "throw new IllegalArgumentException(\"eintraege \" + eintraege.size())"), "FEHLERTEXT");
    }

    // Normalizer und NFC-Vorpruefung (Nachtrag zu T-3, Punkt 1)
    @Test
    void selbsttest_normalizerUndVorpruefung() throws IOException {
        erwarteAnschlag(inEintraege("boolean b = java.text.Normalizer.isNormalized(\"a\", null);"), "NORMALIZER");
        erwarteAnschlag(inEintraege("boolean b = Normalizer.isNormalized(\"a\", null);"), "NORMALIZER");
        erwarteAnschlag(inEintraege("Object x = Normalizer.normalize(\"a\", null);"), "NORMALIZER");
        erwarteAnschlag(geaendert("Schluesselableitung.java",
                "Normalizer.normalize(CharBuffer.wrap(passwort), Normalizer.Form.NFC)", "passwort"), "NORMALIZER");
        erwarteAnschlag(geaendert("Schluesselableitung.java", "return Arrays.copyOf(passwort, passwort.length);",
                "return CharBuffer.wrap(passwort).toString().toCharArray();"), "NORMALIZER");
        erwarteAnschlag(geaendert("Schluesselableitung.java", "if (nurUnterU0300(passwort)) {",
                "if (Normalizer.isNormalized(CharBuffer.wrap(passwort), Normalizer.Form.NFC)) {"), "NORMALIZER");
        erwarteAnschlag(geaendert("Schluesselableitung.java", "for (char c : passwort) {",
                "String s = new String(passwort);\n        for (char c : passwort) {"), "NORMALIZER");
    }

    @Test
    void selbsttest_zerlegerRaeumtNichtAuf() throws IOException {
        erwarteAnschlag(geaendert("Eintraege.java", "loeschen(ergebnis);", ""), "ZERLEGER");
        erwarteAnschlag(geaendert("Eintraege.java", "Arrays.fill(daten, (byte) 0);", ""), "ZERLEGER");
    }

    @Test
    void selbsttest_zufallsquelleMitArgumentOderAnderesVerfahren() throws IOException {
        erwarteAnschlag(geaendert("TresorFormat.java", "new SecureRandom();", "new SecureRandom(new byte[1]);"),
                "ZUFALL");
        erwarteAnschlag(geaendert("TresorFormat.java", "new SecureRandom();",
                "SecureRandom.getInstance(\"SHA1PRNG\");"), "FORMAT_VERBOTEN");
        erwarteAnschlag(geaendert("TresorFormat.java", "private static final SecureRandom ZUFALL",
                "static SecureRandom ZUFALL"), "ZUFALL");
        erwarteAnschlag(inEintraege("private SecureRandom z = new SecureRandom();"), "ZUFALL");
        erwarteAnschlag(inFormat("static void quelle(SecureRandom z) { }"), "ZUFALL");
        erwarteAnschlag(geaendert("TresorFormat.java", "ZUFALL.nextBytes(nonce);",
                "nonce[0] = (byte) System.nanoTime();"), "FORMAT_VERBOTEN");
        erwarteAnschlag(geaendert("TresorFormat.java", "ZUFALL.nextBytes(nonce);",
                "new java.util.Random().nextBytes(nonce);"), "FORMAT_VERBOTEN");
        erwarteAnschlag(geaendert("TresorFormat.java", "ZUFALL.nextBytes(nonce);",
                "ZUFALL.setSeed(1L); ZUFALL.nextBytes(nonce);"), "FORMAT_VERBOTEN");
        erwarteAnschlag(geaendert("TresorFormat.java", "ZUFALL.nextBytes(nonce);",
                "nonce[0] = (byte) System.currentTimeMillis();"), "FORMAT_VERBOTEN");
        erwarteAnschlag(inFormat("Object x = MessageDigest.getInstance(\"SHA-256\");"), "FORMAT_VERBOTEN");
        erwarteAnschlag(inFormat("Object x = Mac.getInstance(\"HmacSHA256\");"), "FORMAT_VERBOTEN");
    }

    @Test
    void selbsttest_mehrAlsEineVerschluesselungsstelle() throws IOException {
        erwarteAnschlag(inEintraege("int x = Cipher.ENCRYPT_MODE;"), "VERSCHLUESSELUNG");
        erwarteAnschlag(inEintraege("Object x = Cipher.getInstance(\"AES/GCM/NoPadding\");"), "VERSCHLUESSELUNG");
        erwarteAnschlag(inFormat("Object x = Cipher\n .getInstance(\"AES/GCM/NoPadding\");"), "VERSCHLUESSELUNG");
        erwarteAnschlag(geaendert("TresorFormat.java", "Cipher.getInstance(\"AES/GCM/NoPadding\")",
                "Cipher.getInstance(\"AES/CTR/NoPadding\")"), "VERSCHLUESSELUNG");
        erwarteAnschlag(geaendert("TresorFormat.java", "chiffre.updateAAD(kopf);", ""), "VERSCHLUESSELUNG");
    }

    @Test
    void selbsttest_zweiteAbleitungsstelle() throws IOException {
        erwarteAnschlag(inEintraege("Object x = SecretKeyFactory.getInstance(\"PBKDF2WithHmacSHA256\");"),
                "ABLEITUNG");
        erwarteAnschlag(inFormat("int x = Schluesselableitung.ableitungen();"), "ABLEITUNG");
        erwarteAnschlag(inEintraege("Object x = \"generateSecret\";"), "ABLEITUNG");
        erwarteAnschlag(geaendert("Schluesselableitung.java", "private static int zaehler;",
                "private static int zaehler;\n    private static SecretKey halten;"), "FELD");
    }

    @Test
    void selbsttest_aufraeumenFehlt() throws IOException {
        erwarteAnschlag(geaendert("Schluesselableitung.java", "spec.clearPassword();", ""), "AUFRAEUMEN");
        erwarteAnschlag(geaendert("Schluesselableitung.java", "schluessel.destroy();", ""), "AUFRAEUMEN");
        erwarteAnschlag(geaendert("Schluesselableitung.java", "Arrays.fill(normal, '\\0');", ""), "AUFRAEUMEN");
    }

    @Test
    void selbsttest_verboteneApisUndImporte() throws IOException {
        for (String api : List.of("new String(new byte[1])", "String.valueOf(1)", "Arrays.toString(new int[0])",
                "System.out.println()", "java.nio.file.Files.list(null)", "x.getText()", "Class.forName(\"a\")",
                "java.util.regex.Pattern.compile(\"a\")", "\"a\".split(\"b\")", "System.getenv(\"a\")",
                "e.getMessage()")) {
            erwarteAnschlag(inEintraege("Object x = " + api + ";"), "API");
        }
        for (String zeile : List.of("import de.skillshield.core.Finding;", "import java.nio.file.Files;",
                "import java.util.*;", "import javax.crypto.Mac;", "import java.util.regex.Pattern;",
                "import java.util.logging.Logger;", "import java.lang.invoke.MethodHandles;")) {
            erwarteAnschlag(geaendert("Kopf.java", "record Kopf(", zeile + "\nrecord Kopf("), "IMPORT");
        }
    }

    @Test
    void selbsttest_toStringUndStil() throws IOException {
        erwarteAnschlag(geaendert("Kopf.java", "return \"Kopf\";", "return \"Kopf\" + salt;"), "TOSTRING");
        erwarteAnschlag(geaendert("Kopf.java", "return \"Kopf\";", "return \"Kopf\" + iterationen;"), "TOSTRING");
        String lang = "// " + "x".repeat(130) + "\nrecord Kopf(";
        erwarteAnschlag(geaendert("Kopf.java", "record Kopf(", lang), "STIL");
        Map<String, String> info = lese(MAIN);
        info.put("package-info.java", info.get("package-info.java") + "// " + "x".repeat(130) + "\n");
        erwarteAnschlag(info, "STIL");
    }

    /** Backslash und u, nie zusammengeschrieben: der Compiler wuerde es im Quelltext dieses Tests auswerten. */
    private static final String BU = "\\" + "u";

    // Nachtrag zu T-3, Punkt 7a: Unicode-Escapes (auch mit mehreren u) und einzelnes CR verstecken Code
    @Test
    void selbsttest_escape_kommentartrickMitMehrerenU() throws IOException {
        erwarteAnschlag(inEintraege("// text " + BU + "u000a Cipher.getInstance(\"AES/ECB/NoPadding\");"), "ESCAPE");
        erwarteAnschlag(inEintraege("// text " + BU + "000a Cipher.getInstance(\"AES/ECB/NoPadding\");"), "ESCAPE");
    }

    @Test
    void selbsttest_escape_verdeckterName() throws IOException {
        erwarteAnschlag(inEintraege("Object x = TresorFormat." + BU + "u0076erschluesselnMitVorgaben(null);"),
                "ESCAPE");
        erwarteAnschlag(inEintraege("Object x = new jav" + BU + "u0061.net.URL(null);"), "ESCAPE");
    }

    @Test
    void selbsttest_escape_zeilenkommentarNurMitCrBeendet() throws IOException {
        erwarteAnschlag(inEintraege("// kommentar\r Object x = Cipher.ENCRYPT_MODE;"), "ESCAPE");
        erwarteAnschlag(inEintraege("// kommentar\r\r"), "ESCAPE");
    }

    @Test
    void selbsttest_escape_windowsZeilenendenSindErlaubt() throws IOException {
        Map<String, String> crlf = new TreeMap<>();
        for (Map.Entry<String, String> e : lese(MAIN).entrySet()) {
            crlf.put(e.getKey(), e.getValue().replace("\n", "\r\n"));
        }

        assertEquals(List.of(), verstoesse(crlf));
    }

    // Punkt 7b: der Rumpf von verschluesselnMitNonce und verschluesselnMitVorgaben ist festgelegt
    @Test
    void selbsttest_rumpfVonVerschluesselnMitNonce_istFestgelegt() throws IOException {
        for (String code : List.of("System.arraycopy(schluessel, 0, nonce, 0, 12);", "nonce[0] = 0;",
                "Arrays.fill(nonce, (byte) 0);", "nonce = new byte[12];")) {
            Map<String, String> q = nachKopf("TresorFormat.java", "byte[] verschluesselnMitNonce(", code);

            erwarteAnschlag(q, "VERSCHLUESSELUNG");
            erwarteAnschlag(q, "NONCE");
        }
    }

    @Test
    void selbsttest_rumpfVonVerschluesselnMitVorgabenUndVerschluesseln_istFestgelegt() throws IOException {
        for (String kopf : List.of("byte[] verschluesselnMitVorgaben(", "byte[] verschluesseln(",
                "byte[] neuerSalt(")) {
            for (String code : List.of("nonce[0] = 0;", "System.arraycopy(schluessel, 0, nonce, 0, 12);")) {
                erwarteAnschlag(nachKopf("TresorFormat.java", kopf, code), "NONCE");
            }
        }
    }

    @Test
    void selbsttest_nonceInAndererMethodeGeschrieben() throws IOException {
        erwarteAnschlag(inFormat("static void x(byte[] nonce) { nonce[0] = 0; }"), "NONCE");
        erwarteAnschlag(inFormat("static void x(byte[] nonce) { nonce [0] ^= 1; }"), "NONCE");
        erwarteAnschlag(inFormat("static void x(byte[] nonce) { Arrays.fill(nonce, (byte) 0); }"), "NONCE");
        erwarteAnschlag(inFormat("static void x(byte[] nonce, byte[] k) { System.arraycopy(k, 0, nonce, 0, 12); }"),
                "NONCE");
        erwarteAnschlag(inFormat("static void x(byte[] nonce) { nonce = null; }"), "NONCE");
        erwarteAnschlag(inFormat("static void x(byte[] nonce) { ByteBuffer.wrap(nonce).put((byte) 1); }"), "NONCE");
        erwarteAnschlag(inFormat("static void x(byte[] nonce) { Arrays\n.fill\n(nonce, (byte) 0); }"), "NONCE");
    }

    // Punkt 7c: Records, Initialisierer, Typen in Rumpfen, Enum-Konstanten mit Rumpf, anonyme Klassen
    @Test
    void selbsttest_recordMitNonceKomponente_undRecordOhneToString() throws IOException {
        erwarteAnschlag(inEintraege("record Merker(byte[] nonce) { }"), "FELD");
        erwarteAnschlag(inEintraege("record Merker(byte[] nonce) { public String toString() { return \"\"; } }"),
                "FELD");
        erwarteAnschlag(geaendert("Kopf.java", "record Kopf(int iterationen,",
                "record Kopf(long zaehler, int iterationen,"), "FELD");
        erwarteAnschlag(geaendert("Kopf.java", "public String toString() {", "public String toStringX() {"),
                "TOSTRING");
        erwarteAnschlag(geaendert("TresorFormat.java", "public String toString() {", "public String toStringX() {"),
                "TOSTRING");
    }

    @Test
    void selbsttest_statischeUndInstanzInitialisierer() throws IOException {
        erwarteAnschlag(inEintraege("static { int x = 1; }"), "FELD");
        erwarteAnschlag(inEintraege("static\n{ int x = 1; }"), "FELD");
        erwarteAnschlag(inFormat("{ int x = 1; }"), "FELD");
    }

    @Test
    void selbsttest_typenInRumpfenEnumKonstantenMitRumpfUndAnonymeKlassen() throws IOException {
        erwarteAnschlag(inEintraege("static void m() { class Z { static int n; } }"), "FELD");
        erwarteAnschlag(inEintraege("static void m() { record R(int n) { } }"), "FELD");
        erwarteAnschlag(inEintraege("static void m() { enum E { A } }"), "FELD");
        erwarteAnschlag(inEintraege("enum Haken { A { }, B }"), "FELD");
        erwarteAnschlag(inEintraege("enum Haken2 { A(1) { }; Haken2(int n) { } }"), "FELD");
        erwarteAnschlag(inEintraege("static Object m() { return new Object() { }; }"), "FELD");
        erwarteAnschlag(inEintraege("static Object m() { Runnable r = new Runnable() { public void run() { } };"
                + " return r; }"), "FELD");
    }

    // Punkt 7d: sun., jdk. und com. voll qualifiziert
    @Test
    void selbsttest_sunJdkUndComQualifiziert() throws IOException {
        erwarteAnschlag(inEintraege("Object o = sun.misc.Unsafe.class;"), "QUALIFIZIERT");
        erwarteAnschlag(inEintraege("Object o = jdk.internal.misc.VM.class;"), "QUALIFIZIERT");
        erwarteAnschlag(inEintraege("Object o = com.sun.crypto.provider.AESCrypt.class;"), "QUALIFIZIERT");
    }

    // Punkt 7e: Meldungen nennen Regel, Datei und Ausschnitt bzw. den Ist-Text
    @Test
    void selbsttest_meldungenNennenRegelDateiUndAusschnitt() throws IOException {
        List<String> wurf = verstoesse(inEintraege("static void w(RuntimeException e) { throw e; }"));
        assertTrue(wurf.stream().anyMatch(s -> s.startsWith("FEHLERTEXT:") && s.contains("Eintraege.java")
                && s.contains("throw e;")), wurf.toString());

        List<String> rumpf = verstoesse(nachKopf("TresorFormat.java", "byte[] verschluesselnMitNonce(",
                "nonce[0] = 0;"));
        assertTrue(rumpf.stream().anyMatch(s -> s.startsWith("VERSCHLUESSELUNG:") && s.contains("nonce[0] = 0;")
                && s.contains("Ist:")), rumpf.toString());

        List<String> feld = verstoesse(inEintraege("private byte[] nonce;"));
        assertTrue(feld.stream().anyMatch(s -> s.startsWith("FELD:") && s.contains("Eintraege.java")
                && s.contains("byte[] nonce")), feld.toString());

        List<String> name = verstoesse(inEintraege("Object o = java.util.logging.Logger.class;"));
        assertTrue(name.stream().anyMatch(s -> s.startsWith("QUALIFIZIERT:") && s.contains("java.util.logging.Logger")),
                name.toString());
    }

    @Test
    void selbsttest_huelleMitVorgabeEigenemZufallOderMac() {
        String gut = "Schluesselableitung.ableiten(a, b, c); TresorFormat.verschluesseln(a, b, c, d);";

        assertEquals(List.of(), huelleVerstoesse(gut));
        assertFalse(huelleVerstoesse(gut + " TresorFormat.verschluesselnMitVorgaben(a);").isEmpty());
        assertFalse(huelleVerstoesse(gut + " new SecureRandom();").isEmpty());
        assertFalse(huelleVerstoesse(gut + " new Random(1);").isEmpty());
        assertFalse(huelleVerstoesse(gut + " Mac.getInstance(a);").isEmpty());
        assertFalse(huelleVerstoesse("nichts").isEmpty());
    }

    @Test
    void selbsttest_bereinigung_kommentareUndLiterale() {
        String quelle = "int a; // new String(\nString s = \"new String( // x\"; /* PBKDF2 */ char c = '\\'';\n";

        String ohne = bereinigt(quelle, false);
        String mit = bereinigt(quelle, true);

        assertFalse(ohne.contains("new String("));
        assertFalse(ohne.contains("PBKDF2"));
        assertTrue(mit.contains("new String( // x"));
        assertFalse(mit.contains("PBKDF2"));
        assertEquals(2, zaehle("abab", "ab"));
        assertEquals(List.of("a", "b1"), tokens("a.b1("));
    }

    @Test
    void selbsttest_felderUndRumpf() {
        String code = "final class K { private static final byte[] A = {1, 2}; int x; "
                + "void m() { int y; if (a == b) { z; } }\n record R(int a) { int q; } "
                + "static int f() { return 1; } int w; }";

        assertEquals(List.of("private static final byte[] A =", "int x", "int q", "int w"), felder(code));
        assertEquals(" int y; if (a == b) { z; } ", rumpf(code, "void m()"));
    }

    @Test
    void selbsttest_feldErlaubt_positivliste() {
        assertTrue(feldErlaubt("Eintraege.java", "static final int MAX_NAME = 32"));
        assertTrue(feldErlaubt("Eintraege.java", "static final int MAX_KLARTEXT = 1 + MAX_EINTRAEGE * (1 + 4)"));
        assertTrue(feldErlaubt("TresorFormat.java", "static final int X = Eintraege.MAX_KLARTEXT + TAG_BYTES"));
        assertFalse(feldErlaubt("Eintraege.java", "static final int[] X = {1}"));
        assertFalse(feldErlaubt("Eintraege.java", "static int x = 1"));
        assertFalse(feldErlaubt("Eintraege.java", "static final int x = 1"));
        assertFalse(feldErlaubt("Eintraege.java", "private static int zaehler"));
        assertTrue(feldErlaubt("Schluesselableitung.java", "private static int zaehler"));
        assertFalse(feldErlaubt("Eintraege.java", "private static final byte[] KENNUNG ="));
        assertTrue(feldErlaubt("TresorFormat.java", "private static final byte[] KENNUNG ="));
    }
}
