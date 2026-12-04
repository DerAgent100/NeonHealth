/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.devices.huawei;

public final class HuaweiCoordinator {
    private HuaweiCoordinator() {}

    /** Verbindungsart des Huawei-Geräts (Protokollwerte). */
    public enum HuaweiDeviceType {
        AW(0), BR(1), BLE(2), SMART(5);
        final int huaweiType;
        HuaweiDeviceType(int huaweiType) { this.huaweiType = huaweiType; }
        public int getHuaweiType() { return huaweiType; }
    }
}
