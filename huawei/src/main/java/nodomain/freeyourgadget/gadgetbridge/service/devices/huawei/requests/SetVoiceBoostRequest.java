/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests;

/** Nur die Aufzählung (Kopfhörer-Funktion, von NeonHealth nicht genutzt). */
public final class SetVoiceBoostRequest {
    private SetVoiceBoostRequest() {}

    public enum VoiceBoostMode {
        OFF((byte) 2),ON((byte) 1);
        private final byte code;
        VoiceBoostMode(byte code) { this.code = code; }
        public byte getCode() { return code; }
        public static VoiceBoostMode fromBoolean(boolean on) { return values()[on ? 1 : 0]; }
    }
}
