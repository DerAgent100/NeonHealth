/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.util;

public final class GB {
    public static final int INFO = 1;
    public static final int WARN = 2;
    public static final int ERROR = 3;

    private GB() {}

    /** Hinweise werden in NeonHealth nur geloggt. */
    public static void toast(android.content.Context context, int messageRes, int length, int severity) {}
    public static void toast(android.content.Context context, String message, int length, int severity) {}
    public static void toast(android.content.Context context, String message, int length, int severity, Throwable t) {}

    public static byte[] hexStringToByteArray(String s) {
        String h = s.replaceAll("\s", "");
        int len = h.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(h.charAt(i), 16) << 4) + Character.digit(h.charAt(i + 1), 16));
        }
        return data;
    }

    public static String hexdump(byte[] buffer) {
        return buffer == null ? "(null)" : hexdump(buffer, 0, buffer.length);
    }

    public static String hexdump(byte[] buffer, int offset, int length) {
        if (buffer == null) return "(null)";
        if (length == -1) length = buffer.length - offset;
        StringBuilder sb = new StringBuilder(length * 2);
        for (int i = offset; i < offset + length && i < buffer.length; i++) sb.append(String.format("%02x", buffer[i] & 0xff));
        return sb.toString();
    }
}
