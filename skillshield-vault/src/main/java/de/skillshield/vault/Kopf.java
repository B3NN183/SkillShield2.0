package de.skillshield.vault;

/**
 * Die Angaben des Dateikopfes, die der Tresor braucht (tresor-grundlage T-3, Plan 1.2): Iterationszahl, Salt, Nonce
 * und Chiffratlaenge. Ein {@code Kopf} entsteht nur aus {@link TresorFormat#pruefeStruktur(byte[])}, also nur aus
 * einem strukturell gueltigen Kopf (Iterationszahl im Bereich, Laenge passend zur Dateigroesse). Salt und Nonce werden
 * beim Anlegen und bei jeder Ausgabe kopiert.
 *
 * <p>{@link #toString()} nennt keinen Wert: weder Iterationszahl noch Salt noch Nonce noch Laenge (Plan 1.5, AK-31,
 * G-5).
 *
 * @param iterationen   Iterationszahl der Ableitung, 100 000 bis 1 000 000
 * @param salt          16 Byte
 * @param nonce         12 Byte
 * @param chiffratLaenge Laenge von Chiffretext und Tag, 16 bis 1 049 185
 */
record Kopf(int iterationen, byte[] salt, byte[] nonce, int chiffratLaenge) {

    Kopf {
        salt = salt.clone();
        nonce = nonce.clone();
    }

    /** Kopie des Salts. */
    @Override
    public byte[] salt() {
        return salt.clone();
    }

    /** Kopie der Nonce. */
    @Override
    public byte[] nonce() {
        return nonce.clone();
    }

    @Override
    public String toString() {
        return "Kopf";
    }
}
