/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.util;

public final class AlarmUtils {
    private AlarmUtils() {}

    /** Wochentage als Bitmaske: Montag = Bit 0 … Sonntag = Bit 6. */
    public static int createRepetitionMask(boolean mo, boolean tu, boolean we, boolean th, boolean fr, boolean sa, boolean su) {
        int m = 0;
        if (mo) m |= 1; if (tu) m |= 2; if (we) m |= 4; if (th) m |= 8;
        if (fr) m |= 16; if (sa) m |= 32; if (su) m |= 64;
        return m;
    }
}
