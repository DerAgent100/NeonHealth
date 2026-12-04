/*  NeonHealth – Ersatzklasse (Shim): Doppelkanal gibt es nur bei Bluetooth Classic, beim Band 8 nie aktiv.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei;

public class HuaweiDualChannelHelper {
    public boolean isActive() { return false; }
    public int getChannel() { return -1; }
    public boolean useExtraChannel(int service, int command) { return false; }
    public boolean useExtraChannelForPackage(int service, String pkg) { return false; }
}
