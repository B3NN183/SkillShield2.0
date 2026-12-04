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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
 * <li>T-4: FELD mit benannten Ausnahmen fuer {@code Tresor.java} und {@code Lesung.java} (genau diese Felder, Name und
 * Typ), Schnittstellen nur {@code Leser} und {@code Schreiber}; TEXTBLOCK (kein {@code """}); TESTEINSTIEG
 * ({@code oeffnenMitIterationen} und {@code schluesselFeldFuerTests} nur definiert); SCHREIBWEG (nur
 * {@code TresorFormat.verschluesseln} mit dem Schluesselsatz, ein {@code ersetzen}); NONCE in {@code Tresor.java};
 * PASSWORT (feste Rumpfe von {@code ueberschreiben} und {@code loeschen}, vor dem try nur {@code null}-Deklarationen,
 * im finally nur unbedingte Aufrufe, keine Neuzuweisung eines Passwort-Parameters); LIVE (die Live-Pruefung der
 * Passwortregel ohne {@code Normalizer} und ohne {@code String}); NORMALIZER auch ausserhalb der Ableitung;
 * die Erkennung anonymer Klassen und lokaler Typen im Scan ({@code anonymerKopf}, {@code deklariertTyp}).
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
            "passwort", "klartext", "eintraege", "daten", "chiffratLaenge", "kopie");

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

    /**
     * Ein Rahmen des Klammerstapels; {@code enumKonstanten}: in einem Enum vor dem ersten Semikolon;
     * {@code schnittstelle}: der Rumpf einer Schnittstelle (T-4: dort sind abstrakte Methodenkoepfe keine Felder).
     */
    private static final class Rahmen {
        private final Art art;
        private boolean enumKonstanten;
        private final boolean schnittstelle;

        private Rahmen(Art art, boolean enumKonstanten, boolean schnittstelle) {
            this.art = art;
            this.enumKonstanten = enumKonstanten;
            this.schnittstelle = schnittstelle;
        }
    }

    private static boolean bezeichnerZeichen(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    /**
     * Der Kopf einer Typdeklaration: eines der Woerter {@code class}, {@code record}, {@code enum},
     * {@code interface} als ganzes Wort, nicht hinter einem Punkt (Nachtrag zu T-3, Punkt 10b: {@code Foo.class} ist
     * kein Typkopf).
     */
    static boolean deklariertTyp(String kopf) {
        for (String wort : TYP_SCHLUESSEL) {
            for (int i = kopf.indexOf(wort); i >= 0; i = kopf.indexOf(wort, i + 1)) {
                boolean links = i == 0 || !(bezeichnerZeichen(kopf.charAt(i - 1)) || kopf.charAt(i - 1) == '.');
                int ende = i + wort.length();
                boolean rechts = ende >= kopf.length() || !bezeichnerZeichen(kopf.charAt(ende));
                if (links && rechts) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Der Kopf einer anonymen Klasse: Er endet mit {@code )}; die dazu passende oeffnende Klammer steht hinter
     * {@code new <Typ>} (der Typ darf qualifiziert sein und Typargumente haben). Damit zaehlen auch
     * {@code new Foo(new Bar()) }, {@code new Foo(a, new Bar()) } und {@code new Foo(x.y(new Bar())) }, aber nicht
     * die Koepfe von Anweisungen ({@code try (var r = new X()) }, {@code if (a(new X())) }), deren passende
     * Klammer hinter {@code try} oder {@code if} steht (Nachtrag zu T-4, Punkt 2a).
     */
    static boolean anonymerKopf(String kopf) {
        String k = kopf.strip();
        if (!k.endsWith(")")) {
            return false;
        }
        int tiefe = 0;
        int offen = -1;
        for (int i = k.length() - 1; i >= 0 && offen < 0; i--) {
            if (k.charAt(i) == ')') {
                tiefe++;
            } else if (k.charAt(i) == '(') {
                tiefe--;
                if (tiefe == 0) {
                    offen = i;
                }
            }
        }
        if (offen < 0) {
            return false;
        }
        String vor = k.substring(0, offen).stripTrailing();
        if (vor.endsWith(">")) {
            int winkel = 0;
            int j = vor.length() - 1;
            for (; j >= 0; j--) {
                if (vor.charAt(j) == '>') {
                    winkel++;
                } else if (vor.charAt(j) == '<') {
                    winkel--;
                    if (winkel == 0) {
                        break;
                    }
                }
            }
            if (j < 0) {
                return false;
            }
            vor = vor.substring(0, j).stripTrailing();
        }
        int ende = vor.length();
        int start = ende;
        while (start > 0 && (bezeichnerZeichen(vor.charAt(start - 1)) || vor.charAt(start - 1) == '.')) {
            start--;
        }
        if (start == ende) {
            return false;
        }
        String davor = vor.substring(0, start).stripTrailing();
        return davor.endsWith("new") && (davor.length() == 3 || !bezeichnerZeichen(davor.charAt(davor.length() - 4)));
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
                boolean typKopf = deklariertTyp(kopf);
                boolean anonym = anonymerKopf(kopf);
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
                stapel.push(new Rahmen(art, typKopf && tokens(kopf).contains("enum"),
                        typKopf && tokens(kopf).contains("interface")));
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
                    // in einer Schnittstelle ist "Typ name(...) throws X" ein abstrakter Methodenkopf, kein Feld;
                    // eine Konstante ("int X = 1") oder ein Feld ohne Klammern bleibt ein Feld
                    boolean methodenkopf = oben.schnittstelle && feld.indexOf('(') >= 0 && feld.indexOf('=') < 0;
                    if (!feld.isEmpty() && !methodenkopf) {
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
            "Entschluesselt", "record Entschluesselt(Ausgang ausgang, SortedMap<String, byte[]> eintraege)",
            "Namensliste", "record Namensliste(TresorErgebnis ergebnis, List<String> namen)");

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
        textbloecke(quellen, v);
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
        tresorRegeln(mitLiteralen, ohneLiterale, v);
        return v;
    }

    /**
     * Kein Textblock im Produktivcode (Nachtrag zu T-3, Punkt 10a): Ein Textblock mit einem einzelnen
     * Anfuehrungszeichen laesst die Bereinigung der Zeichenketten aus dem Tritt geraten und kann Code vor allen
     * Regeln verbergen. Gesucht wird im rohen Text, auch in Kommentaren (strenger, aber einfach und lueckenlos).
     */
    private static void textbloecke(Map<String, String> roh, List<String> v) {
        for (Map.Entry<String, String> e : roh.entrySet()) {
            int stelle = e.getValue().indexOf("\"\"\"");
            if (stelle >= 0) {
                v.add("TEXTBLOCK: Textblock oder drei Anfuehrungszeichen in " + e.getKey() + ": "
                        + ausschnitt(e.getValue().substring(Math.max(0, stelle - 40), stelle)));
            }
        }
    }

    /**
     * Regeln fuer den Tresor (T-4): Testeinstiege nur definiert, nie aufgerufen; der Schreibweg nur ueber
     * {@code TresorFormat.verschluesseln} mit dem Satz aus Schluessel, Salt und Iterationszahl; kein Nonce und kein
     * Alias in {@code Tresor.java}; jede Methode mit Passwort ueberschreibt ihre Felder im {@code finally}; der
     * {@code Normalizer} nur in der Ableitung.
     */
    private static void tresorRegeln(Map<String, String> mit, Map<String, String> ohne, List<String> v) {
        for (String einstieg : List.of("oeffnenMitIterationen", "schluesselFeldFuerTests")) {
            int gesamt = 0;
            for (Map.Entry<String, String> e : ohne.entrySet()) {
                int n = zaehleToken(e.getValue(), einstieg);
                gesamt += n;
                if (n > 0 && !istTresor(e.getKey())) {
                    v.add("TESTEINSTIEG: " + einstieg + " ausserhalb von Tresor.java in " + e.getKey());
                }
            }
            if (gesamt != 1) {
                v.add("TESTEINSTIEG: " + einstieg + " wird nur definiert, nie benutzt (gefunden: " + gesamt + ")");
            }
        }
        int verschluesseln = 0;
        int ersetzen = 0;
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            String k = kompakt(e.getValue());
            verschluesseln += zaehle(k, "TresorFormat.verschluesseln(");
            ersetzen += zaehleToken(e.getValue(), "ersetzen");
            if (!e.getKey().equals("Schluesselableitung.java") && !e.getKey().equals("Passwortregel.java")
                    && !istTresor(e.getKey()) && zaehle(k, "Schluesselableitung.nfc(") > 0) {
                v.add("NORMALIZER: Schluesselableitung.nfc ausserhalb von Tresor und Passwortregel in "
                        + e.getKey());
            }
            if (!e.getKey().equals("Schluesselableitung.java") && (zaehleToken(e.getValue(), "Normalizer") > 0
                    || zaehleToken(e.getValue(), "CharBuffer") > 0)) {
                v.add("NORMALIZER: Normalizer oder CharBuffer ausserhalb der Ableitung in " + e.getKey());
            }
        }
        if (verschluesseln != 1) {
            v.add("SCHREIBWEG: TresorFormat.verschluesseln( muss genau einmal vorkommen, gefunden " + verschluesseln);
        }
        if (ersetzen != 2) {
            v.add("SCHREIBWEG: ersetzen muss genau zweimal vorkommen (Haken und ein Aufruf), gefunden " + ersetzen);
        }
        String code = ohne.getOrDefault("Tresor.java", "");
        String k = kompakt(code);
        if (zaehle(k, "TresorFormat.verschluesseln(schluessel,salt,iterationen,klartext)") != 1) {
            v.add("SCHREIBWEG: der Aufruf von verschluesseln nimmt nicht (schluessel, salt, iterationen, klartext)");
        }
        if (zaehle(k, "schreiber.ersetzen(") != 1 || zaehleToken(code, "ablegen") < 2) {
            v.add("SCHREIBWEG: schreiber.ersetzen( muss genau einmal, in ablegen, vorkommen");
        }
        for (String t : tokens(code)) {
            if (t.toLowerCase(Locale.ROOT).contains("nonce") || t.equals("iv")) {
                v.add("NONCE: Tresor.java nennt eine Nonce oder einen Alias: " + t);
            }
        }
        passwortWege(code, mit.getOrDefault("Tresor.java", ""), v);
        liveWeg(ohne.getOrDefault("Passwortregel.java", ""), v);
        if (zaehle(ohne.getOrDefault("Lesung.java", ""), "String toString()") != 1) {
            v.add("TOSTRING: Lesung.java braucht genau ein eigenes toString()");
        }
        festerRumpf(mit.getOrDefault("Lesung.java", ""), "public void ueberschreiben()", RUMPF_LESUNG_UEBERSCHREIBEN,
                "LESUNG", v);
        typen(ohne, v);
    }

    /**
     * Rumpf von {@code Lesung.ueberschreiben()} (Nachtrag zu T-4, Punkt 9a): fuellt die interne Kopie mit Nullen und
     * gibt sie frei; {@code LesungTest} belegt die Wirkung am echten Feld.
     */
    private static final String RUMPF_LESUNG_UEBERSCHREIBEN =
            "if (kopie != null) { Arrays.fill(kopie, (byte) 0); kopie = null; }";

    /** Implizit sichtbare Typen aus {@code java.lang}, die kein Typ des Moduls als Namen tragen darf. */
    private static final Set<String> JAVA_LANG_NAMEN = Set.of("String", "Object", "Math", "System", "Character",
            "Integer", "Long", "Byte", "Boolean", "Short", "Exception", "Error", "Throwable", "Thread", "Record",
            "Enum", "Class", "Runnable", "Iterable", "Comparable", "Number", "Void", "Process", "Runtime",
            "RuntimeException", "IllegalArgumentException", "IllegalStateException", "NullPointerException",
            "StringBuilder", "CharSequence", "AutoCloseable", "Override", "Deprecated", "FunctionalInterface");

    private static final Pattern IMPORT_ZEILE = Pattern.compile("(?m)^\\s*import\\s+(?:static\\s+)?([\\w.]+)\\s*;");

    /** Namen aller deklarierten Typen ({@code class}, {@code record}, {@code enum}, {@code interface}), sortiert. */
    static List<String> deklarierteTypen(String code) {
        List<String> namen = new ArrayList<>();
        for (String wort : TYP_SCHLUESSEL) {
            for (int i = code.indexOf(wort); i >= 0; i = code.indexOf(wort, i + 1)) {
                boolean links = i == 0 || !(bezeichnerZeichen(code.charAt(i - 1)) || code.charAt(i - 1) == '.');
                int ende = i + wort.length();
                boolean rechts = ende < code.length() && !bezeichnerZeichen(code.charAt(ende));
                if (!links || !rechts) {
                    continue;
                }
                int von = ende;
                while (von < code.length() && Character.isWhitespace(code.charAt(von))) {
                    von++;
                }
                int bis = von;
                while (bis < code.length() && bezeichnerZeichen(code.charAt(bis))) {
                    bis++;
                }
                if (bis > von) {
                    namen.add(code.substring(von, bis));
                }
            }
        }
        namen.sort(null);
        return namen;
    }

    /**
     * Regeln fuer Typen und Methodenkoepfe (Nachtrag zu T-4, Punkt 9b): Innere Typen in {@code Tresor.java} nur
     * {@code Leser} und {@code Schreiber}; jeder Kopf der Passwort-Methoden kommt im ganzen Modul genau einmal vor
     * (eine zweite Ueberladung entzoege sich sonst dem Rumpf-Test); kein Typ im Modul traegt den Namen eines
     * importierten JDK-Typs ({@code Arrays}, {@code Objects} ...) oder eines Typs aus {@code java.lang}.
     */
    private static void typen(Map<String, String> ohne, List<String> v) {
        Set<String> jdk = new TreeSet<>(JAVA_LANG_NAMEN);
        for (String name : ERLAUBTE_NAMEN) {
            jdk.add(name.substring(name.lastIndexOf('.') + 1));
        }
        for (String code : ohne.values()) {
            Matcher m = IMPORT_ZEILE.matcher(code);
            while (m.find()) {
                String importiert = m.group(1);
                jdk.add(importiert.substring(importiert.lastIndexOf('.') + 1));
            }
        }
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            List<String> namen = deklarierteTypen(e.getValue());
            for (String name : namen) {
                if (jdk.contains(name)) {
                    v.add("TYPNAME: der Typ " + name + " in " + e.getKey() + " traegt den Namen eines JDK-Typs");
                }
            }
            if (istTresor(e.getKey()) && !namen.equals(List.of("Leser", "Schreiber", "Tresor"))) {
                v.add("TYP: Typen in Tresor.java nur Tresor, Leser und Schreiber, gefunden: " + namen);
            }
        }
        for (String kopf : PASSWORT_METHODEN.keySet()) {
            int anzahl = 0;
            for (String code : ohne.values()) {
                anzahl += zaehle(leerzeichenGlatt(code).replace(" (", "("), kopf);
            }
            if (anzahl != 1) {
                v.add("PASSWORT: der Kopf " + kopf + " kommt " + anzahl + " mal im Modul vor, erwartet genau einmal");
            }
        }
    }

    /**
     * Der Live-Weg der Passwortregel (Nachtrag zu T-4, Punkt 4 und 9c): {@code pruefenOhneAngleichen}, sein Helfer
     * {@code nurUnterU0300} und der Helfer {@code laengeNfc} benutzen weder {@code nfc} noch {@code Normalizer},
     * {@code CharBuffer}, {@code Schluesselableitung}, noch erzeugen sie einen {@code String}; ausserdem rufen sie
     * weder {@code pruefen(} noch {@code pruefenMitNfc(} (die Wege mit Angleichen). Gezaehlt wird das Wort an jeder
     * Stelle des Rumpfes (strenger als der Aufruf mit Klammer).
     */
    private static void liveWeg(String code, List<String> v) {
        for (String kopf : List.of("pruefenOhneAngleichen(", "boolean nurUnterU0300(", "TresorErgebnis laengeNfc(")) {
            String rumpf = rumpf(code, kopf);
            if (rumpf.isEmpty()) {
                v.add("LIVE: Methode fehlt in Passwortregel.java: " + kopf);
            }
            for (String t : List.of("nfc", "Normalizer", "CharBuffer", "Schluesselableitung", "String", "toString",
                    "valueOf", "StringBuilder", "pruefen", "pruefenMitNfc")) {
                if (zaehleToken(rumpf, t) > 0) {
                    v.add("LIVE: " + kopf + " nutzt " + t);
                }
            }
        }
    }

    /**
     * Methoden des Tresors mit Passwortfeldern: vor dem try nur Deklarationen mit {@code null}, die Felder werden im
     * finally ueberschrieben.
     */
    private static final Map<String, List<String>> PASSWORT_METHODEN = Map.of(
            "TresorErgebnis einrichten(", List.of("passwort", "wiederholung"),
            "TresorErgebnis entsperren(", List.of("passwort"),
            "TresorErgebnis passwortAendern(", List.of("alt", "neu", "wiederholung"),
            "TresorErgebnis zuruecksetzen(", List.of("neu", "wiederholung"));

    private static final String RUMPF_UEBERSCHREIBEN_CHAR = "if (feld != null) { Arrays.fill(feld, '\\0'); }";
    private static final String RUMPF_UEBERSCHREIBEN_BYTE = "if (feld != null) { Arrays.fill(feld, (byte) 0); }";
    private static final String RUMPF_LOESCHEN = "if (eintraege == null) { return; } "
            + "for (byte[] daten : eintraege.values()) { ueberschreiben(daten); } eintraege.clear();";

    /** Wahr, wenn {@code name} im Rumpf neu zugewiesen wird ({@code name = ...}, nicht {@code ==}). */
    static boolean neuzuweisung(String rumpf, String name) {
        String k = kompakt(rumpf);
        for (int i = k.indexOf(name + "="); i >= 0; i = k.indexOf(name + "=", i + 1)) {
            boolean links = i == 0 || !(bezeichnerZeichen(k.charAt(i - 1)) || k.charAt(i - 1) == '.');
            int nach = i + name.length() + 1;
            boolean gleichgleich = nach < k.length() && k.charAt(nach) == '=';
            if (links && !gleichgleich) {
                return true;
            }
        }
        return false;
    }

    /**
     * Passwortwege des Tresors (Nachtrag zu T-4, Punkt 5): Rumpf von {@code ueberschreiben} und {@code loeschen} fest;
     * vor dem try nur Deklarationen mit {@code null}; das {@code finally} besteht nur aus unbedingten Aufrufen von
     * {@code ueberschreiben(...)} und {@code loeschen(...)} und nennt jedes Passwortfeld und die NFC-Kopie; kein
     * Passwort-Parameter wird neu zugewiesen.
     */
    private static void passwortWege(String code, String codeMit, List<String> v) {
        festerRumpf(codeMit, "void ueberschreiben(char[] feld)", RUMPF_UEBERSCHREIBEN_CHAR, "PASSWORT", v);
        festerRumpf(codeMit, "void ueberschreiben(byte[] feld)", RUMPF_UEBERSCHREIBEN_BYTE, "PASSWORT", v);
        festerRumpf(codeMit, "void loeschen(Map<String, byte[]> eintraege)", RUMPF_LOESCHEN, "PASSWORT", v);
        if (neuzuweisung(rumpf(code, "boolean altesPasswortStimmt("), "passwort")) {
            v.add("PASSWORT: der Parameter passwort wird in altesPasswortStimmt neu zugewiesen");
        }
        for (Map.Entry<String, List<String>> e : PASSWORT_METHODEN.entrySet()) {
            String rumpf = leerzeichenGlatt(rumpf(code, e.getKey()));
            int versuch = rumpf.indexOf("try {");
            if (rumpf.isEmpty() || versuch < 0) {
                v.add("PASSWORT: Methode oder try fehlt: " + e.getKey());
                continue;
            }
            for (String anweisung : rumpf.substring(0, versuch).split(";")) {
                String a = anweisung.strip();
                if (!a.isEmpty() && !(a.endsWith(" = null") && a.indexOf('(') < 0)) {
                    v.add("PASSWORT: vor dem try steht mehr als eine Deklaration mit null in " + e.getKey()
                            + ": " + ausschnitt(a));
                }
            }
            for (String feld : e.getValue()) {
                if (neuzuweisung(rumpf, feld)) {
                    v.add("PASSWORT: der Parameter " + feld + " wird neu zugewiesen in " + e.getKey());
                }
            }
            int ende = rumpf.lastIndexOf("} finally {");
            String block = ende < 0 ? "" : rumpf.substring(ende + "} finally {".length()).strip();
            if (block.endsWith("}")) {
                block = block.substring(0, block.length() - 1);
            }
            List<String> aufrufe = new ArrayList<>();
            for (String anweisung : block.split(";")) {
                String a = anweisung.strip();
                if (a.isEmpty()) {
                    continue;
                }
                if (a.matches("(ueberschreiben|loeschen)\\([A-Za-z0-9_]+\\)")) {
                    aufrufe.add(a);
                } else {
                    v.add("PASSWORT: im finally steht mehr als ein unbedingtes ueberschreiben/loeschen in "
                            + e.getKey() + ": " + ausschnitt(a));
                }
            }
            for (String feld : e.getValue()) {
                if (!aufrufe.contains("ueberschreiben(" + feld + ")")) {
                    v.add("PASSWORT: das finally ueberschreibt " + feld + " nicht unbedingt in " + e.getKey());
                }
            }
            if (aufrufe.stream().noneMatch(a -> a.startsWith("ueberschreiben(normal"))) {
                v.add("PASSWORT: das finally ueberschreibt die NFC-Kopie nicht in " + e.getKey());
            }
        }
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
        if (rest.startsWith("public ")) {
            // oeffentliche Konstanten (T-4: Tresor, Passwortregel); die Regeln fuer static final gelten gleich
            rest = rest.substring("public ".length());
        }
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

    /**
     * Benannte Ausnahme fuer {@code Tresor.java} (Nachtrag zu T-3, Punkt 8): genau diese Instanzfelder, jedes genau
     * einmal, mit Name und Typ. Kein Nonce-Feld, kein Alias; Schluessel, Salt und Iterationszahl des Schluessels sind
     * die einzigen Felder, die Geheimes oder Zugehoeriges halten.
     */
    static final List<String> TRESOR_FELDER = List.of("private final Leser leser", "private final Schreiber schreiber",
            "private final int iterationen", "private volatile TresorZustand sichtbar",
            "private volatile Set<TresorHandlung> erlaubt", "private TresorZustand grund",
            "private boolean fortgefahren", "private byte[] schluessel", "private byte[] salt",
            "private int schluesselIterationen");

    /**
     * Benannte Ausnahme fuer {@code Lesung.java} (Nachtrag zu T-4, Punkt 3): genau eine Kopie des Inhalts und das
     * Ergebnis, nichts sonst.
     */
    static final List<String> LESUNG_FELDER = List.of("private final TresorErgebnis ergebnis",
            "private byte[] kopie");

    /** Die benannten Ausnahmen der FELD-Positivliste: Datei, genau diese Instanzfelder (Name und Typ). */
    static final Map<String, List<String>> BENANNTE_FELDER = Map.of("Tresor.java", TRESOR_FELDER,
            "Lesung.java", LESUNG_FELDER);

    /** Schnittstellen nur diese, nur in {@code Tresor.java}: die beiden Ein-/Ausgabe-Haken. */
    private static final Set<String> SCHNITTSTELLEN = Set.of("Leser", "Schreiber");

    private static void felderPruefen(Map<String, String> ohne, List<String> v) {
        for (Map.Entry<String, String> e : ohne.entrySet()) {
            Scan scan = scan(e.getValue());
            List<String> benannt = BENANNTE_FELDER.get(e.getKey());
            List<String> gefunden = new ArrayList<>();
            for (String feld : scan.felder()) {
                if (benannt != null && benannt.contains(feld)) {
                    gefunden.add(feld);
                } else if (!feldErlaubt(e.getKey(), feld)) {
                    v.add("FELD: Feld nicht auf der Positivliste in " + e.getKey() + ": " + ausschnitt(feld));
                }
            }
            if (benannt != null) {
                List<String> ist = new ArrayList<>(gefunden);
                List<String> soll = new ArrayList<>(benannt);
                ist.sort(null);
                soll.sort(null);
                if (!ist.equals(soll)) {
                    v.add("FELD: die Felder von " + e.getKey() + " weichen von der benannten Liste ab. Ist: " + ist);
                }
            }
            for (String problem : scan.probleme()) {
                v.add("FELD: " + problem + " in " + e.getKey());
            }
            records(e.getKey(), e.getValue(), v);
            schnittstellen(e.getKey(), e.getValue(), v);
        }
    }

    private static boolean istTresor(String datei) {
        return datei.equals("Tresor.java");
    }

    /** Schnittstellen nur {@code Leser} und {@code Schreiber} in {@code Tresor.java}. */
    private static void schnittstellen(String datei, String code, List<String> v) {
        List<String> t = tokens(code);
        for (int i = 0; i + 1 < t.size(); i++) {
            if (t.get(i).equals("interface") && !(istTresor(datei) && SCHNITTSTELLEN.contains(t.get(i + 1)))) {
                v.add("FELD: Schnittstelle nicht auf der Positivliste in " + datei + ": " + t.get(i + 1));
            }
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
        List<String> v = verbotenInHuelle(bereinigt(quelle, true));
        String code = bereinigt(quelle, true);
        if (!code.contains("Schluesselableitung.ableiten(") || !code.contains("TresorFormat.verschluesseln(")) {
            v.add("HUELLE: nutzt nicht die ueblichen Einstiege");
        }
        return v;
    }

    private static List<String> verbotenInHuelle(String code) {
        List<String> v = new ArrayList<>();
        for (String verboten : List.of("verschluesselnMitVorgaben", "SecureRandom", "Random", "nanoTime",
                "currentTimeMillis", "Cipher", "SecretKeyFactory", "MessageDigest", "Mac")) {
            if (zaehleToken(code, verboten) > 0) {
                v.add("HUELLE: nutzt " + verboten);
            }
        }
        return v;
    }

    /**
     * Verstoesse der Huelle fuer den Teil "Entsperren" (T-4): nur uebliche Einstiege ({@code Tresor.oeffnen}, die
     * oeffentlichen Methoden, die Zaehlung der Ableitungen), keine eigene Zufallsquelle, keine eigene Kryptografie,
     * nicht den Testeinstieg {@code oeffnenMitIterationen}, keinen Zugriff auf das Schluesselfeld, und die Ergebnisse
     * des Produkts werden nicht umgedeutet: ein unerwartetes Ergebnis ist ein Fehler, kein "falsches Passwort".
     */
    static List<String> entsperrHuelleVerstoesse(String quelle) {
        String code = bereinigt(quelle, true);
        List<String> v = verbotenInHuelle(code);
        for (String verboten : List.of("oeffnenMitIterationen", "schluesselFeldFuerTests", "TresorFormat",
                "Passwortregel", "Eintraege")) {
            if (zaehleToken(code, verboten) > 0) {
                v.add("HUELLE: nutzt " + verboten);
            }
        }
        if (!code.contains("Tresor.oeffnen(") || !code.contains("Schluesselableitung.ableitungen()")
                || !code.contains(".entsperren(")) {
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
        assertTrue(quellen.keySet().containsAll(Set.of("Tresor.java", "Passwortregel.java", "TresorZustand.java",
                "TresorHandlung.java", "TresorErgebnis.java", "Lesung.java", "Namensliste.java")),
                "T-4-Dateien vorhanden");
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

    /**
     * Die Quellen mit vereinheitlichten Zeilenenden (LF), damit die Selbsttests nicht davon abhaengen, ob die
     * Arbeitskopie LF oder CRLF hat (Nachtrag zu T-3, Punkt 10c). Die echten Regeln lesen die Dateien unveraendert.
     */
    private static Map<String, String> quellenLf() throws IOException {
        return lfNormalisiert(lese(MAIN));
    }

    /** Ersetzt in allen Quellen CRLF durch LF; ein einzelnes CR bleibt, damit die Regel ESCAPE es weiter findet. */
    static Map<String, String> lfNormalisiert(Map<String, String> quellen) {
        Map<String, String> aus = new TreeMap<>();
        for (Map.Entry<String, String> e : quellen.entrySet()) {
            aus.put(e.getKey(), e.getValue().replace("\r\n", "\n"));
        }
        return aus;
    }

    private static Map<String, String> geaendert(String datei, String alt, String neu) throws IOException {
        Map<String, String> quellen = quellenLf();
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
        Map<String, String> quellen = quellenLf();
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
        Map<String, String> quellen = quellenLf();
        quellen.put("sub/Evil.java", "package de.skillshield.vault.sub;\nfinal class Evil {\n"
                + "    private byte[] nonce;\n}\n");
        erwarteAnschlag(quellen, "FELD");
        Map<String, String> zufall = quellenLf();
        zufall.put("sub/Evil.java", "package de.skillshield.vault.sub;\nimport java.security.SecureRandom;\n"
                + "final class Evil {\n    static void f() { new SecureRandom(); }\n}\n");
        erwarteAnschlag(zufall, "ZUFALL");
        Map<String, String> zweiteTresorFormat = quellenLf();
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
        Map<String, String> info = quellenLf();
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
        for (Map.Entry<String, String> e : quellenLf().entrySet()) {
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
        // T-4: oeffentliche Konstanten ja, oeffentliche Zustandsfelder nein
        assertTrue(feldErlaubt("Tresor.java", "public static final int MAX_NAME = Eintraege.MAX_NAME"));
        assertFalse(feldErlaubt("Eintraege.java", "public static int x = 1"));
        assertFalse(feldErlaubt("Eintraege.java", "public byte[] nonce"));
        assertFalse(feldErlaubt("Eintraege.java", "public static final byte[] X = new byte[1]"));
        assertFalse(feldErlaubt("Tresor.java", "private byte[] schluessel"));
    }

    // ---------------------------------------------------------------------------------- T-4: Tresor

    /** Fuegt {@code code} vor dem privaten Konstruktor von {@code Tresor} ein. */
    private static Map<String, String> inTresor(String code) throws IOException {
        return geaendert("Tresor.java", "private Tresor(Leser leser,", code + "\n    private Tresor(Leser leser,");
    }

    @Test
    void selbsttest_tresorFelder_ueberzaehligeDoppelteFehlendeUndAlias() throws IOException {
        erwarteAnschlag(inTresor("private byte[] nonce;"), "FELD");
        erwarteAnschlag(inTresor("private byte[] nonce;"), "NONCE");
        erwarteAnschlag(inTresor("private byte[] iv;"), "FELD");
        erwarteAnschlag(inTresor("private byte[] salt2 = null;"), "FELD");
        erwarteAnschlag(inTresor("private long zaehler;"), "FELD");
        erwarteAnschlag(inTresor("private final byte[] n = new byte[12];"), "FELD");
        erwarteAnschlag(inTresor("private static byte[] kopie;"), "FELD");
        erwarteAnschlag(inTresor("private byte[] schluessel;"), "FELD");
        erwarteAnschlag(inTresor("private int iterationen;"), "FELD");
        erwarteAnschlag(geaendert("Tresor.java", "private byte[] salt;", ""), "FELD");
        erwarteAnschlag(geaendert("Tresor.java", "private boolean fortgefahren;", "private Boolean fortgefahren;"),
                "FELD");
        erwarteAnschlag(inTresor("static void x() { byte[] initNonce = null; }"), "NONCE");
        erwarteAnschlag(inTresor("static void y() { byte[] iv = null; }"), "NONCE");
        erwarteAnschlag(inTresor("static void z() { byte[] aNoNcE = null; }"), "NONCE");
    }

    @Test
    void selbsttest_schnittstellen_nurLeserUndSchreiberInTresor() throws IOException {
        assertEquals(List.of("int X = 1", "byte[] n"), felder("interface I { void m(); int X = 1; byte[] n; }"));
        assertEquals(List.of(), felder("interface I { Optional<byte[]> lesen() throws IOException; }"));
        erwarteAnschlag(inEintraege("interface Haken { void m(); }"), "FELD");
        erwarteAnschlag(inTresor("interface Dritter { void m(); }"), "FELD");
        erwarteAnschlag(inTresor("interface Vierter { byte[] n; }"), "FELD");
    }

    @Test
    void selbsttest_lesungUndNamensliste() throws IOException {
        // Lesung: genau eine Kopie und das Ergebnis, kein weiteres Feld
        erwarteAnschlag(geaendert("Lesung.java", "private byte[] kopie;", "private byte[] kopie;\n    private byte[] zweite;"),
                "FELD");
        erwarteAnschlag(geaendert("Lesung.java", "private byte[] kopie;", ""), "FELD");
        erwarteAnschlag(geaendert("Lesung.java", "private byte[] kopie;",
                "private byte[] kopie;\n    private byte[] nonce;"), "FELD");
        erwarteAnschlag(geaendert("Lesung.java", "public String toString() {", "public String toStringX() {"),
                "TOSTRING");
        erwarteAnschlag(geaendert("Lesung.java", "return \"Lesung[\" + ergebnis + \"]\";",
                "return \"Lesung[\" + kopie + \"]\";"), "TOSTRING");
        erwarteAnschlag(geaendert("Namensliste.java", "public String toString() {", "public String toStringX() {"),
                "TOSTRING");
    }

    // Nachtrag zu T-4, Punkt 2a: anonyme Klassen mit verschachteltem new im Konstruktorargument
    @Test
    void selbsttest_anonymeKlassenMitVerschachteltemNew() throws IOException {
        for (String kopf : List.of("return new Foo(new Bar())", "x = new Foo(a, new Bar())",
                "x = new Foo(x.y(new Bar()))", "foo(a, new Foo(new Bar())", "x = new Foo<String>(a, new Bar())",
                "x = new a.b.Foo(new Bar(), new Baz())")) {
            assertTrue(anonymerKopf(kopf), kopf);
            assertFalse(scan("final class K { Object m() { " + kopf + " { } } }").probleme().isEmpty(), kopf);
        }
        erwarteAnschlag(inEintraege("static Object m() { return new Object(new Object()) { }; }"), "FELD");
        erwarteAnschlag(inEintraege("static Object m(Object a) { return new Object(a, new Object()) { }; }"), "FELD");
        erwarteAnschlag(inEintraege("static Object m(Object a) { return new Object(a.hashCode(new Object())) { }; }"),
                "FELD");
        for (String kopf : List.of("try (var r = new X())", "if (a(new X()))", "while (x.equals(new Foo(new Bar())))",
                "for (var i : f(new Foo(new Bar())))", "if (new Foo(new Bar()).ok())")) {
            assertFalse(anonymerKopf(kopf), kopf);
        }
    }

    // Nachtrag zu T-4, Punkt 4: die Live-Pruefung der Passwortregel kommt ohne Normalizer und ohne String aus
    @Test
    void selbsttest_liveWeg_ohneNormalizerOhneString() throws IOException {
        String anker = "if (!nurUnterU0300(passwort) ||";
        erwarteAnschlag(geaendert("Passwortregel.java", anker,
                "char[] n = Schluesselableitung.nfc(passwort);\n        " + anker), "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", anker,
                "Object n = Normalizer.normalize(\"a\", null);\n        " + anker), "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", anker, "Object n = new String(passwort);\n        " + anker),
                "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", anker, "Object n = String.valueOf(passwort);\n        "
                + anker), "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", "pruefenOhneAngleichen(", "pruefenOhneAngleichenX("), "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", "if (c >= 0x0300) {",
                "if (Character.toString(c).length() > 0) {"), "LIVE");
    }

    // Nachtrag zu T-4, Punkt 5: ueberschreiben nur unbedingt, feste Rumpfe, keine Neuzuweisung
    @Test
    void selbsttest_passwort_unbedingtImFinally_festeRuempfe_keineNeuzuweisung() throws IOException {
        erwarteAnschlag(geaendert("Tresor.java", "            ueberschreiben(passwort);\n            ueberschreiben(normal);\n"
                + "            ueberschreiben(abgeleitet);", "            if (false) ueberschreiben(passwort);\n"
                + "            ueberschreiben(normal);\n            ueberschreiben(abgeleitet);"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "            ueberschreiben(passwort);\n            ueberschreiben(normal);\n"
                + "            ueberschreiben(abgeleitet);", "            for (int i = 0; i < 0; i++) {\n"
                + "                ueberschreiben(passwort);\n            }\n            ueberschreiben(normal);\n"
                + "            ueberschreiben(abgeleitet);"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "byte[] datei = lesenUndZustand();\n            if (datei == null) {",
                "passwort = passwort.clone();\n            byte[] datei = lesenUndZustand();\n"
                + "            if (datei == null) {"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "normalNeu = Schluesselableitung.nfc(neu);",
                "neu = new char[0];\n            normalNeu = Schluesselableitung.nfc(neu);"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "char[] normal = Schluesselableitung.nfc(passwort);\n        byte[] abgeleitet",
                "passwort = null;\n        char[] normal = Schluesselableitung.nfc(passwort);\n        byte[] abgeleitet"),
                "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "Arrays.fill(feld, '\\0');", "Arrays.fill(feld, 'x');"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "Arrays.fill(feld, (byte) 0);", "Arrays.fill(feld, (byte) 1);"),
                "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "if (feld != null) {", "if (feld == null) {"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "if (feld != null) {\n            Arrays.fill(feld, '\\0');",
                "if (feld != null && feld.length > 3) {\n            Arrays.fill(feld, '\\0');"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "eintraege.clear();", ""), "PASSWORT");
        assertFalse(neuzuweisung("a = b; x = passwort;", "passwort"));
        assertTrue(neuzuweisung("passwort = x;", "passwort"));
        assertTrue(neuzuweisung("if (a) { passwort=x; }", "passwort"));
        assertFalse(neuzuweisung("if (passwort == null) { }", "passwort"));
        assertFalse(neuzuweisung("alsPasswort = x; this.passwort2 = y;", "passwort"));
    }

    // Nachtrag zu T-3, Punkt 10a: Textbloecke
    @Test
    void selbsttest_textblock_wirdAbgelehnt() throws IOException {
        String drei = "\"\"\"";
        erwarteAnschlag(inEintraege("String s = " + drei + "\n  x\n  " + drei + ";"), "TEXTBLOCK");
        // ein Textblock mit einzelnem Anfuehrungszeichen, der den Code dahinter verbergen soll
        erwarteAnschlag(inEintraege("String s = " + drei + "\n  \" " + drei + "; Object o = Cipher.ENCRYPT_MODE; "
                + drei + "\"" + drei + ";"), "TEXTBLOCK");
        erwarteAnschlag(inEintraege("// " + drei), "TEXTBLOCK");
        assertFalse(schlaegtAn(inEintraege("String s = \"\" + \"x\";"), "TEXTBLOCK"));
        assertFalse(schlaegtAn(quellenLf(), "TEXTBLOCK"));
    }

    // Punkt 10c: Zeilenenden werden vor dem Suchen vereinheitlicht
    @Test
    void selbsttest_zeilenenden_crlfWirdZuLf_einzelnesCrBleibt() {
        Map<String, String> q = new TreeMap<>();
        q.put("A.java", "a\r\nb\rc\n");

        assertEquals("a\nb\rc\n", lfNormalisiert(q).get("A.java"));
    }

    // Punkt 10b: die Erkennung anonymer Klassen und lokaler Typen schlaegt bei legitimem Code nicht an
    @Test
    void selbsttest_scan_legitimerCodeSchlaegtNichtAn() {
        String code = "final class K { void m() throws Exception { try (var r = new Object()) { int a = 1; } "
                + "catch (RuntimeException | Error e) { throw e; } for (var x : java.util.List.of(1)) { a(x); } "
                + "Runnable q = () -> { int b = 2; }; if (a(new Object())) { b(); } "
                + "Object c = switch (1) { default -> 2; }; if (o == String.class) { b(); } "
                + "while (x.equals(new Object())) { c(); } } }";

        assertEquals(List.of(), scan(code).probleme(), scan(code).probleme().toString());
        assertFalse(deklariertTyp("if (o == String.class)"));
        assertTrue(deklariertTyp("public record Beispiel(int a)"));
        assertTrue(deklariertTyp("@FunctionalInterface public interface Leser"));
        assertFalse(deklariertTyp("void recorded(int enumeration)"));
        assertTrue(anonymerKopf("return new Object()"));
        assertTrue(anonymerKopf("foo(new Runnable()"));
        assertFalse(anonymerKopf("try (var r = new Object())"));
        assertFalse(anonymerKopf("if (a(new Object()))"));
        assertFalse(anonymerKopf("renew (x)"));
    }

    @Test
    void selbsttest_scan_echteAnonymeKlassenSchlagenAn() {
        assertFalse(scan("final class K { Object m() { return new Object() { }; } }").probleme().isEmpty());
        assertFalse(scan("final class K { Object m() { Object o = new java.util.ArrayList<String>() { };"
                + " return o; } }").probleme().isEmpty());
    }

    // Testeinstiege: nur definiert, nie aufgerufen
    @Test
    void selbsttest_testeinstiege_wederAufrufNochMethodenreferenzNochFehlendeDefinition() throws IOException {
        erwarteAnschlag(inEintraege("Object o = Tresor.oeffnenMitIterationen(null, null, 1);"), "TESTEINSTIEG");
        erwarteAnschlag(inEintraege("Object o = Tresor.oeffnenMitIterationen\n (null, null, 1);"), "TESTEINSTIEG");
        erwarteAnschlag(inFormat("Object o = Tresor::oeffnenMitIterationen;"), "TESTEINSTIEG");
        erwarteAnschlag(inFormat("Object o = Tresor::schluesselFeldFuerTests;"), "TESTEINSTIEG");
        erwarteAnschlag(inEintraege("Object o = new Tresor().schluesselFeldFuerTests();"), "TESTEINSTIEG");
        erwarteAnschlag(geaendert("Tresor.java", "public static Tresor oeffnenMitIterationen(",
                "public static Tresor oeffnenMitIterationenX("), "TESTEINSTIEG");
    }

    // Schreibweg: ausschliesslich ueber TresorFormat.verschluesseln, mit dem Satz aus Schluessel, Salt, Iterationen
    @Test
    void selbsttest_schreibweg_nurUeberVerschluesselnMitDemSchluesselsatz() throws IOException {
        erwarteAnschlag(inEintraege("static byte[] w(byte[] k, byte[] s, byte[] n) { "
                + "return TresorFormat.verschluesseln(k, s, 100000, n); }"), "SCHREIBWEG");
        erwarteAnschlag(inTresor("static byte[] w(byte[] k, byte[] s, byte[] n) { "
                + "return TresorFormat\n .verschluesseln (k, s, 100000, n); }"), "SCHREIBWEG");
        erwarteAnschlag(geaendert("Tresor.java", "TresorFormat.verschluesseln(schluessel, salt, iterationen, klartext)",
                "TresorFormat.verschluesseln(schluessel, salt, schluesselIterationen, klartext)"), "SCHREIBWEG");
        erwarteAnschlag(geaendert("Tresor.java", "TresorFormat.verschluesseln(schluessel, salt, iterationen, klartext)",
                "TresorFormat.verschluesseln(schluessel, neuerSalt(), iterationen, klartext)"), "SCHREIBWEG");
        erwarteAnschlag(inTresor("void z(byte[] d) throws IOException { schreiber.ersetzen(d); }"), "SCHREIBWEG");
        erwarteAnschlag(inEintraege("static void z(Object s, byte[] d) { s.ersetzen(d); }"), "SCHREIBWEG");
        erwarteAnschlag(inTresor("static byte[] v(byte[] a, byte[] b, byte[] c) { "
                + "return TresorFormat.verschluesselnMitVorgaben(a, b, 100000, c, c); }"), "VORGABE");
        erwarteAnschlag(inTresor("static byte[] v(byte[] a, byte[] b, byte[] c, byte[] d) { "
                + "return TresorFormat.verschluesselnMitNonce(a, b, 100000, c, d); }"), "NONCE");
    }

    // Passwoerter: jede Methode ueberschreibt ihre Felder im finally
    @Test
    void selbsttest_passwortWege_ueberschreibenImFinally() throws IOException {
        erwarteAnschlag(geaendert("Tresor.java", "ueberschreiben(passwort);", ""), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "ueberschreiben(alt);", ""), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "ueberschreiben(wiederholung);", ""), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "ueberschreiben(neu);", ""), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "ueberschreiben(normal);", ""), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "ueberschreiben(normalNeu);", ""), "PASSWORT");
        erwarteAnschlag(nachKopf("Tresor.java", "TresorErgebnis entsperren(", "int x = passwort.length;"),
                "PASSWORT");
        erwarteAnschlag(nachKopf("Tresor.java", "TresorErgebnis einrichten(",
                "Objects.requireNonNull(passwort, \"passwort\");"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "} finally {\n            ueberschreiben(passwort);\n"
                + "            ueberschreiben(normal);\n            ueberschreiben(abgeleitet);",
                "} finally {\n            ueberschreiben(normal);\n            ueberschreiben(abgeleitet);"),
                "PASSWORT");
    }

    // Normalizer nur in der Ableitung, nfc nur fuer Tresor und Passwortregel
    @Test
    void selbsttest_normalizerUndNfcNurWoErlaubt() throws IOException {
        erwarteAnschlag(inTresor("static void n(char[] p) { Normalizer.normalize(null, null); }"), "NORMALIZER");
        erwarteAnschlag(inTresor("static Object n(char[] p) { return CharBuffer.wrap(p); }"), "NORMALIZER");
        erwarteAnschlag(inEintraege("char[] x = Schluesselableitung.nfc(null);"), "NORMALIZER");
        erwarteAnschlag(inFormat("char[] x = Schluesselableitung\n .nfc (null);"), "NORMALIZER");
        assertFalse(schlaegtAn(quellenLf(), "NORMALIZER"));
    }

    // Nachtrag zu T-4, Punkt 9a: Lesung.ueberschreiben() fuellt die interne Kopie mit Nullen (Rumpf fest)
    @Test
    void selbsttest_lesungUeberschreiben_rumpfIstFestgelegt() throws IOException {
        erwarteAnschlag(geaendert("Lesung.java", "Arrays.fill(kopie, (byte) 0);", "Arrays.fill(kopie, (byte) 1);"),
                "LESUNG");
        erwarteAnschlag(geaendert("Lesung.java", "Arrays.fill(kopie, (byte) 0);", ""), "LESUNG");
        erwarteAnschlag(geaendert("Lesung.java", "            kopie = null;\n", ""), "LESUNG");
        erwarteAnschlag(geaendert("Lesung.java", "if (kopie != null) {\n            Arrays.fill",
                "if (kopie == null) {\n            Arrays.fill"), "LESUNG");
        erwarteAnschlag(geaendert("Lesung.java", "public void ueberschreiben() {",
                "public void ueberschreiben() {\n        kopie = null;"), "LESUNG");
        erwarteAnschlag(geaendert("Lesung.java", "public void ueberschreiben() {", "public void ueberschreibenX() {"),
                "LESUNG");
        assertFalse(schlaegtAn(quellenLf(), "LESUNG"));
    }

    // Nachtrag zu T-4, Punkt 9b: innere Typen, Koepfe der Passwort-Methoden, Typnamen wie JDK-Typen
    @Test
    void selbsttest_typenUndKoepfe_innereTypenKopfNurEinmalKeinJdkName() throws IOException {
        assertEquals(List.of("A", "E", "I", "R"), deklarierteTypen(
                "class A { Object o = String.class; record R(int a) { } enum E { X } interface I { } int classe; }"));
        assertEquals(List.of(), deklarierteTypen("Object o = String.class; Class<?> c = Foo.class; int enumeration;"));

        erwarteAnschlag(inTresor("static final class Helfer { }"), "TYP");
        erwarteAnschlag(inTresor("enum Zusatz { A }"), "TYP");
        erwarteAnschlag(inTresor("record Paar(int a) { }"), "TYP");
        erwarteAnschlag(inTresor("interface Dritter { }"), "TYP");
        erwarteAnschlag(geaendert("Tresor.java", "public interface Schreiber", "public interface SchreiberX"), "TYP");
        erwarteAnschlag(geaendert("Tresor.java", "public interface Leser", "public interface LeserX"), "TYP");

        erwarteAnschlag(inTresor("TresorErgebnis einrichten(char[] a) { return null; }"), "PASSWORT");
        erwarteAnschlag(inTresor("TresorErgebnis einrichten (char[] a) { return null; }"), "PASSWORT");
        erwarteAnschlag(inTresor("TresorErgebnis   entsperren(char[] a, int b) { return null; }"), "PASSWORT");
        erwarteAnschlag(inEintraege("static TresorErgebnis passwortAendern(char[] a) { return null; }"), "PASSWORT");
        erwarteAnschlag(inEintraege("static TresorErgebnis zuruecksetzen(char[] a) { return null; }"), "PASSWORT");
        erwarteAnschlag(geaendert("Tresor.java", "TresorErgebnis zuruecksetzen(", "TresorErgebnis zuruecksetzenX("),
                "PASSWORT");

        erwarteAnschlag(inEintraege("static final class Arrays { }"), "TYPNAME");
        erwarteAnschlag(inEintraege("enum Objects { A }"), "TYPNAME");
        erwarteAnschlag(inEintraege("static final class Optional { }"), "TYPNAME");
        erwarteAnschlag(inEintraege("static final class String { }"), "TYPNAME");
        erwarteAnschlag(inFormat("interface List { }"), "TYPNAME");
        erwarteAnschlag(geaendert("Namensliste.java", "public record Namensliste(", "public record Optional("),
                "TYPNAME");
        assertFalse(schlaegtAn(quellenLf(), "TYP"));
        assertFalse(schlaegtAn(quellenLf(), "TYPNAME"));
        assertFalse(schlaegtAn(quellenLf(), "PASSWORT"));
    }

    // Nachtrag zu T-4, Punkt 9c: der Live-Weg schliesst laengeNfc ein und kennt pruefen( und pruefenMitNfc( nicht
    @Test
    void selbsttest_liveWeg_laengeNfcUndPruefenWege() throws IOException {
        String anker = "if (!nurUnterU0300(passwort) ||";
        String zeile = "int zeichen = Character.codePointCount(normal, 0, normal.length);";
        erwarteAnschlag(geaendert("Passwortregel.java", zeile,
                "Object s = Normalizer.normalize(\"a\", null);\n        " + zeile), "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", zeile,
                "char[] n = Schluesselableitung.nfc(normal);\n        " + zeile), "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", zeile, "Object s = new String(normal);\n        " + zeile),
                "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", "TresorErgebnis laengeNfc(", "TresorErgebnis laengeNfcX("),
                "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", anker, "Object x = pruefen(passwort, null);\n        " + anker),
                "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", anker,
                "Object x = pruefenMitNfc(passwort, passwort, null);\n        " + anker), "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", "if (c >= 0x0300) {",
                "if (pruefen(feld, null) != null) {\n                return false;\n            }\n"
                + "            if (c >= 0x0300) {"), "LIVE");
        erwarteAnschlag(geaendert("Passwortregel.java", "int i = 0;\n        while (i < normal.length) {",
                "int i = 0;\n        Object p = pruefen(normal, null);\n        while (i < normal.length) {"), "LIVE");
        assertFalse(schlaegtAn(quellenLf(), "LIVE"));
    }

    @Test
    void pruefstandHuelleEntsperren_nutztNurUebelicheEinstiege() throws IOException {
        String quelle = Files.readString(TEST.resolve("TresorEntsperrPruefling.java"), StandardCharsets.UTF_8);

        assertEquals(List.of(), entsperrHuelleVerstoesse(quelle));
    }

    @Test
    void selbsttest_huelleEntsperren_vorgabeZufallTestEinstiegSchluesselfeld() {
        String gut = "Tresor.oeffnen(a, b); t.entsperren(p); Schluesselableitung.ableitungen();";

        assertEquals(List.of(), entsperrHuelleVerstoesse(gut));
        for (String schlecht : List.of("TresorFormat.verschluesselnMitVorgaben(a);", "new SecureRandom();",
                "Mac.getInstance(a);", "Tresor.oeffnenMitIterationen(a, b, 1);", "t.schluesselFeldFuerTests();",
                "TresorFormat.entschluesseln(a, b);", "Passwortregel.pruefen(a, b);", "Eintraege.bauen(m);")) {
            assertFalse(entsperrHuelleVerstoesse(gut + " " + schlecht).isEmpty(), schlecht);
        }
        assertFalse(entsperrHuelleVerstoesse("nichts").isEmpty());
    }
}
