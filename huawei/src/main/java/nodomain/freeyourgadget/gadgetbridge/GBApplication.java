/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge;

import android.content.Context;
import java.util.HashMap;
import java.util.Map;
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;
import nodomain.freeyourgadget.gadgetbridge.util.preferences.DevicePrefs;

/** Zugriff auf App-Kontext und Geräte-Einstellungen (wird von NeonHealth gesetzt). */
public final class GBApplication {
    private static Context context;
    private static final Map<String, DevicePrefs> prefs = new HashMap<>();

    private GBApplication() {}
    public static void init(Context ctx) { context = ctx.getApplicationContext(); }
    public static Context getContext() { return context; }

    public static nodomain.freeyourgadget.gadgetbridge.util.GBPrefs getPrefs() {
        return new nodomain.freeyourgadget.gadgetbridge.util.GBPrefs(context.getSharedPreferences("huawei_global", Context.MODE_PRIVATE));
    }

    public static android.content.SharedPreferences getDeviceSpecificSharedPrefs(String address) {
        return context.getSharedPreferences("huawei_" + address.replace(":", ""), Context.MODE_PRIVATE);
    }

    public static synchronized DevicePrefs getDevicePrefs(GBDevice device) {
        String key = device == null ? "" : device.getAddress();
        DevicePrefs p = prefs.get(key);
        if (p == null) {
            p = new DevicePrefs(getDeviceSpecificSharedPrefs(key));
            prefs.put(key, p);
        }
        return p;
    }
}
