/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests;

/** Nur die Aufzählung (für Kopfhörer, von NeonHealth nicht genutzt). */
public final class SetAudioModeRequest {
    private SetAudioModeRequest() {}

    public enum AudioMode {
        OFF((byte) 0),ANC((byte) 1),TRANSPARENCY((byte) 2);
        private final byte code;
        AudioMode(byte code) { this.code = code; }
        public byte getCode() { return code; }
    }
}
