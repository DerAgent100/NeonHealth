/*  NeonHealth – Ersatzklasse (Shim) für den Gadgetbridge-HuaweiCoordinator:
    nur die Geräteeigenschaften, die der Protokoll-Kern abfragt (Werte für das Huawei Band 8).
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.devices.huawei;

public class HuaweiCoordinator {
    /** Verbindungsart des Huawei-Geräts (Protokollwerte). */
    public enum HuaweiDeviceType {
        AW(0), BR(1), BLE(2), SMART(5);
        final int huaweiType;
        HuaweiDeviceType(int huaweiType) { this.huaweiType = huaweiType; }
        public int getHuaweiType() { return huaweiType; }
    }

    private boolean hiChainPake = false;

    /** Neues Honor-Protokoll (eigene GATT-UUIDs) – für Huawei-Geräte nie. */
    public boolean isNewHonorProtocol() { return false; }

    /** Wird nach der Sicherheitsaushandlung gesetzt, falls das Gerät PAKE verlangt. */
    public boolean supportsHiChainPake() { return hiChainPake; }
    public void setHiChainPake(boolean value) { hiChainPake = value; }
}
