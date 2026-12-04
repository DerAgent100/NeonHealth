/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.util;

import android.content.SharedPreferences;

import nodomain.freeyourgadget.gadgetbridge.model.DistanceUnit;
import nodomain.freeyourgadget.gadgetbridge.model.TemperatureUnit;

/** Allgemeine Einstellungen (metrisch, Celsius, Schrittziel). */
public class GBPrefs {
    private final SharedPreferences prefs;
    public GBPrefs(SharedPreferences prefs) { this.prefs = prefs; }
    public int getInt(String key, int def) { return prefs.getInt(key, def); }
    public boolean getBoolean(String key, boolean def) { return prefs.getBoolean(key, def); }
    public String getString(String key, String def) { return prefs.getString(key, def); }
    public DistanceUnit getDistanceUnit() { return DistanceUnit.METRIC; }
    public TemperatureUnit getTemperatureUnit() { return TemperatureUnit.CELSIUS; }
}
