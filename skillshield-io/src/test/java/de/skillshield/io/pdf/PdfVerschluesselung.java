package de.skillshield.io.pdf;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Verschluesselungsproben fuer die Pruefdateien (datei-import-pdf T-2, AK-18): Standard-Sicherheitsverfahren mit RC4
 * 40 Bit (Revision 2), RC4 128 Bit (Revision 3), AES 128 (Revision 4) und AES 256 (Revision 6) jeweils mit leerem
 * Benutzerkennwort, dazu nur Berechtigungsschutz (RC4 128 mit eingeschraenkten Rechten und gesetztem
 * Eigentuemerkennwort) und ein Zertifikatsschutz (Filter {@code Adobe.PubSec}, Inhalte nicht entschluesselbar).
 * Nur Bordmittel des JDK ({@code javax.crypto}, {@code MessageDigest}); keine neue Bibliothek. Verschluesselt werden
 * die Inhaltsstroeme der Seiten (die Zeichenfolgen der Datei bleiben unverschluesselt, deshalb hat die Info keine
 * Zeichenfolgen). Alle Schluessel und Salze sind feste, erfundene Werte; dieselbe Eingabe ergibt dieselben Bytes.
 */
final class PdfVerschluesselung {

    /** Die Arten der Verschluesselung. */
    enum Art { RC4_40, RC4_128, AES_128, AES_256, NUR_BERECHTIGUNG, ZERTIFIKAT }

    private static final byte[] PAD = HexFormat.of()
            .parseHex("28BF4E5E4E758A4164004E56FFFA01082E2E00B6D0683E802F0CA9FE6453697A");
    private static final byte[] EIGENTUEMER = "eigentuemer".getBytes(StandardCharsets.US_ASCII);

    private PdfVerschluesselung() { }

    /**
     * Richtet die Verschluesselung ein: Eintrag im Trailer (auf Wunsch mit dem Namen {@code /Encr#79pt}, also einer
     * Schreibweise mit {@code #xx}) und Umformung der Inhaltsstroeme. Der Baukasten schreibt mit Tabelle, nicht mit
     * Querverweisstrom.
     */
    static PdfBaukasten anwenden(PdfBaukasten k, Art art, boolean nameMitHex) {
        k.info("/Trapped /False");
        String schluessel = nameMitHex ? "/Encr#79pt" : "/Encrypt";
        byte[] id = HexFormat.of().parseHex(PdfBaukasten.ID_HEX);
        switch (art) {
            case RC4_40 -> standard(k, schluessel, id, 5, 2, 1, -4, false);
            case RC4_128 -> standard(k, schluessel, id, 16, 3, 2, -4, false);
            case NUR_BERECHTIGUNG -> standard(k, schluessel, id, 16, 3, 2, -3904, false);
            case AES_128 -> standard(k, schluessel, id, 16, 4, 4, -4, true);
            case AES_256 -> aes256(k, schluessel);
            case ZERTIFIKAT -> zertifikat(k, schluessel);
            default -> throw new IllegalStateException();
        }
        return k;
    }

    private static void standard(PdfBaukasten k, String schluessel, byte[] id, int n, int rev, int v, int p,
            boolean aes) {
        byte[] ownerPad = pad(EIGENTUEMER);
        byte[] ok = md5(ownerPad);
        if (rev >= 3) {
            for (int i = 0; i < 50; i++) {
                ok = md5(ok);
            }
        }
        byte[] rk = Arrays.copyOf(ok, n);
        byte[] o = rc4(rk, PAD);
        if (rev >= 3) {
            for (int i = 1; i <= 19; i++) {
                o = rc4(xor(rk, i), o);
            }
        }
        byte[] pb = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(p).array();
        byte[] key = md5(PAD, o, pb, id);
        if (rev >= 3) {
            for (int i = 0; i < 50; i++) {
                key = md5(Arrays.copyOf(key, n));
            }
        }
        final byte[] dateiSchluessel = Arrays.copyOf(key, n);
        byte[] u;
        if (rev == 2) {
            u = rc4(dateiSchluessel, PAD);
        } else {
            u = rc4(dateiSchluessel, md5(PAD, id));
            for (int i = 1; i <= 19; i++) {
                u = rc4(xor(dateiSchluessel, i), u);
            }
            u = concat(u, Arrays.copyOf(PAD, 16));
        }
        String wb = "<< /Filter /Standard /V " + v + " /R " + rev + (rev >= 3 ? " /Length " + (n * 8) : "")
                + " /O <" + hex(o) + "> /U <" + hex(u) + "> /P " + p
                + (aes ? " /CF << /StdCF << /AuthEvent /DocOpen /CFM /AESV2 /Length 16 >> >> /StmF /StdCF "
                        + "/StrF /StdCF" : "") + " >>";
        k.trailerZusatz(schluessel + " " + wb);
        k.inhaltFilter((nr, bytes) -> {
            byte[] teil = new byte[] {(byte) (int) nr, (byte) (nr >> 8), (byte) (nr >> 16), 0, 0};
            byte[] objSchluessel = aes
                    ? Arrays.copyOf(md5(dateiSchluessel, teil, "sAlT".getBytes(StandardCharsets.US_ASCII)), 16)
                    : Arrays.copyOf(md5(dateiSchluessel, teil), Math.min(n + 5, 16));
            return aes ? aesCbc(objSchluessel, bytes, nr) : rc4(objSchluessel, bytes);
        });
    }

    private static void aes256(PdfBaukasten k, String schluessel) {
        byte[] dateiSchluessel = sha256("Pruefstand-Dateischluessel".getBytes(StandardCharsets.US_ASCII));
        byte[] leer = new byte[0];
        byte[] vs = Arrays.copyOf(sha256("vs".getBytes(StandardCharsets.US_ASCII)), 8);
        byte[] ks = Arrays.copyOf(sha256("ks".getBytes(StandardCharsets.US_ASCII)), 8);
        byte[] u = concat(hash2B(leer, vs, leer), vs, ks);
        byte[] ue = aesOhnePolster("AES/CBC/NoPadding", hash2B(leer, ks, leer), new byte[16], dateiSchluessel);
        byte[] ovs = Arrays.copyOf(sha256("ovs".getBytes(StandardCharsets.US_ASCII)), 8);
        byte[] oks = Arrays.copyOf(sha256("oks".getBytes(StandardCharsets.US_ASCII)), 8);
        byte[] o = concat(hash2B(EIGENTUEMER, ovs, u), ovs, oks);
        byte[] oe = aesOhnePolster("AES/CBC/NoPadding", hash2B(EIGENTUEMER, oks, u), new byte[16], dateiSchluessel);
        byte[] perms = new byte[16];
        ByteBuffer.wrap(perms).order(ByteOrder.LITTLE_ENDIAN).putInt(-4).putInt(-1);
        perms[8] = 'T';
        perms[9] = 'a';
        perms[10] = 'd';
        perms[11] = 'b';
        byte[] permsEnc = aesOhnePolster("AES/ECB/NoPadding", dateiSchluessel, null, perms);
        k.trailerZusatz(schluessel + " << /Filter /Standard /V 5 /R 6 /Length 256 /P -4 /O <" + hex(o) + "> /U <"
                + hex(u) + "> /OE <" + hex(oe) + "> /UE <" + hex(ue) + "> /Perms <" + hex(permsEnc)
                + "> /CF << /StdCF << /AuthEvent /DocOpen /CFM /AESV3 /Length 32 >> >> /StmF /StdCF /StrF /StdCF >>");
        k.inhaltFilter((nr, bytes) -> aesCbc(dateiSchluessel, bytes, nr));
    }

    private static void zertifikat(PdfBaukasten k, String schluessel) {
        byte[] fremd = Arrays.copyOf(sha256("kein-Empfaenger".getBytes(StandardCharsets.US_ASCII)), 16);
        k.trailerZusatz(schluessel + " << /Filter /Adobe.PubSec /SubFilter /adbe.pubsec.s4 /V 4 /Length 128 /CF << "
                + "/DefaultCryptFilter << /CFM /AESV2 /AuthEvent /DocOpen /Length 16 /Recipients [<00>] >> >> "
                + "/StmF /DefaultCryptFilter /StrF /DefaultCryptFilter >>");
        k.inhaltFilter((nr, bytes) -> aesCbc(fremd, bytes, nr));
    }

    /** Das Hash-Verfahren der Revision 6 (ISO 32000-2, Algorithmus 2.B). */
    private static byte[] hash2B(byte[] kennwort, byte[] salz, byte[] udaten) {
        byte[] k = sha256(concat(kennwort, salz, udaten));
        byte[] e = null;
        int i = 0;
        while (i < 64 || (e[e.length - 1] & 0xFF) > i - 32) {
            byte[] einheit = concat(kennwort, k, udaten);
            byte[] k1 = new byte[einheit.length * 64];
            for (int j = 0; j < 64; j++) {
                System.arraycopy(einheit, 0, k1, j * einheit.length, einheit.length);
            }
            e = aesOhnePolster("AES/CBC/NoPadding", Arrays.copyOf(k, 16), Arrays.copyOfRange(k, 16, 32), k1);
            int summe = 0;
            for (int j = 0; j < 16; j++) {
                summe += e[j] & 0xFF;
            }
            String verfahren = switch (summe % 3) {
                case 0 -> "SHA-256";
                case 1 -> "SHA-384";
                default -> "SHA-512";
            };
            k = digest(verfahren, e);
            i++;
        }
        return Arrays.copyOf(k, 32);
    }

    private static byte[] pad(byte[] kennwort) {
        byte[] r = new byte[32];
        int n = Math.min(32, kennwort.length);
        System.arraycopy(kennwort, 0, r, 0, n);
        System.arraycopy(PAD, 0, r, n, 32 - n);
        return r;
    }

    private static byte[] xor(byte[] a, int wert) {
        byte[] r = new byte[a.length];
        for (int i = 0; i < a.length; i++) {
            r[i] = (byte) (a[i] ^ wert);
        }
        return r;
    }

    private static byte[] concat(byte[]... teile) {
        int n = 0;
        for (byte[] t : teile) {
            n += t.length;
        }
        byte[] r = new byte[n];
        int pos = 0;
        for (byte[] t : teile) {
            System.arraycopy(t, 0, r, pos, t.length);
            pos += t.length;
        }
        return r;
    }

    private static String hex(byte[] b) {
        return HexFormat.of().withUpperCase().formatHex(b);
    }

    private static byte[] md5(byte[]... teile) {
        return digest("MD5", concat(teile));
    }

    private static byte[] sha256(byte[] b) {
        return digest("SHA-256", b);
    }

    private static byte[] digest(String name, byte[] b) {
        try {
            return MessageDigest.getInstance(name).digest(b);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e.getClass().getSimpleName());
        }
    }

    private static byte[] rc4(byte[] schluessel, byte[] daten) {
        try {
            Cipher c = Cipher.getInstance("ARCFOUR");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "ARCFOUR"));
            return c.doFinal(daten);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e.getClass().getSimpleName());
        }
    }

    /** AES-CBC mit Auffuellung; der Anfangswert (16 Byte) wird aus der Objektnummer abgeleitet und vorangestellt. */
    private static byte[] aesCbc(byte[] schluessel, byte[] daten, int objektNr) {
        byte[] iv = Arrays.copyOf(md5(("iv" + objektNr).getBytes(StandardCharsets.US_ASCII)), 16);
        try {
            Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "AES"), new IvParameterSpec(iv));
            return concat(iv, c.doFinal(daten));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e.getClass().getSimpleName());
        }
    }

    private static byte[] aesOhnePolster(String verfahren, byte[] schluessel, byte[] iv, byte[] daten) {
        try {
            Cipher c = Cipher.getInstance(verfahren);
            if (iv == null) {
                c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "AES"));
            } else {
                c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(schluessel, "AES"), new IvParameterSpec(iv));
            }
            return c.doFinal(daten);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e.getClass().getSimpleName());
        }
    }
}
