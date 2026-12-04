/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur:
    Geräte-Einstellungen, gespeichert in Android-SharedPreferences.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.util.preferences;

import android.content.SharedPreferences;

public class DevicePrefs {
    private final SharedPreferences preferences;

    public DevicePrefs(SharedPreferences preferences) { this.preferences = preferences; }
    public SharedPreferences getPreferences() { return preferences; }
    /** NeonHealth fragt den Akku selbst ab. */
    public boolean getBatteryPollingEnabled() { return false; }
    public int getBatteryPollingIntervalMinutes() { return 0; }
    public int getInt(String key, int def) { return preferences.getInt(key, def); }
    public boolean getBoolean(String key, boolean def) { return preferences.getBoolean(key, def); }
    public String getString(String key, String def) { return preferences.getString(key, def); }
}
