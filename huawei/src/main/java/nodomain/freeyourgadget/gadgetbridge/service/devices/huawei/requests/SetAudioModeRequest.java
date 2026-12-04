/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests;

/** Nur die Aufzählung (Kopfhörer-Funktion, von NeonHealth nicht genutzt). */
public final class SetAudioModeRequest {
    private SetAudioModeRequest() {}

    public enum AudioMode {
        OFF((byte) 0),ANC((byte) 1),TRANSPARENCY((byte) 2);
        private final byte code;
        AudioMode(byte code) { this.code = code; }
        public byte getCode() { return code; }
        public static AudioMode fromBoolean(boolean on) { return values()[on ? 1 : 0]; }
    }
}
