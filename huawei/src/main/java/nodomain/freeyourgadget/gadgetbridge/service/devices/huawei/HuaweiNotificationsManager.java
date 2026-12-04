/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei;

import nodomain.freeyourgadget.gadgetbridge.model.CallSpec;
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec;

/** Nur die Schlüssel-Erzeugung für Benachrichtigungen. */
public final class HuaweiNotificationsManager {
    private HuaweiNotificationsManager() {}

    public static String getNotificationKey(NotificationSpec spec) {
        return "neon|" + spec.getSourceAppId() + "|" + spec.getId();
    }

    public static String getCallSpecKey(CallSpec spec, int id) {
        return "neon|call|" + id;
    }
}
