package de.skillshield.io.bild;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Liste der Module (DLLs), die der laufende Prozess geladen hat, fuer die Messung "welche DLLs lud die Texterkennung"
 * (datei-import-screenshots T-2, F-17, AK-56). Windows-Funktionen {@code K32EnumProcessModules} und
 * {@code K32GetModuleFileNameExW} ueber JNA; es wird nichts geoeffnet und nichts geschrieben. Nur Testcode.
 */
public final class ProzessModule {

    /** Die benutzten Funktionen von kernel32. */
    interface Kernel32 extends Library {
        Pointer GetCurrentProcess();

        int K32EnumProcessModules(Pointer prozess, Pointer module, int bytes, IntByReference benoetigt);

        int K32GetModuleFileNameExW(Pointer prozess, Pointer modul, Pointer name, int groesse);
    }

    private ProzessModule() { }

    /** Absolute Pfade aller geladenen Module des Prozesses, in Ladereihenfolge der Liste des Systems. */
    public static List<String> pfade() {
        Kernel32 k = Native.load("kernel32", Kernel32.class);
        Pointer ich = k.GetCurrentProcess();
        IntByReference benoetigt = new IntByReference();
        Memory puffer = new Memory(8L * 4096);
        List<String> pfade = new ArrayList<>();
        if (k.K32EnumProcessModules(ich, puffer, (int) puffer.size(), benoetigt) == 0) {
            return pfade;
        }
        int n = Math.min(benoetigt.getValue(), (int) puffer.size()) / 8;
        Memory name = new Memory(2L * 4096);
        for (int i = 0; i < n; i++) {
            int len = k.K32GetModuleFileNameExW(ich, puffer.getPointer(8L * i), name, 4096);
            if (len > 0) {
                pfade.add(name.getWideString(0));
            }
        }
        return pfade;
    }
}
