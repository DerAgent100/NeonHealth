/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests;

/** Nur die Aufzählung (Kopfhörer-Funktion, von NeonHealth nicht genutzt). */
public final class SetANCModeRequest {
    private SetANCModeRequest() {}

    public enum ANCMode {
        NORMAL((byte) 0),COMFORT((byte) 1),ULTRA((byte) 2),DYNAMIC((byte) 3);
        private final byte code;
        ANCMode(byte code) { this.code = code; }
        public byte getCode() { return code; }
        public static ANCMode fromBoolean(boolean on) { return values()[on ? 1 : 0]; }
    }
}
