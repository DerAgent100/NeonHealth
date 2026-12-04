/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.deviceevents;

import nodomain.freeyourgadget.gadgetbridge.model.BatteryState;

/** Akkustand des Bands. */
public class GBDeviceEventBatteryInfo extends GBDeviceEvent {
    public int batteryIndex = 0;
    public int level = -1;
    public BatteryState state = BatteryState.UNKNOWN;
}
