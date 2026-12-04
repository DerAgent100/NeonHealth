/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests;

/** Nur die Aufzählung (für Kopfhörer, von NeonHealth nicht genutzt). */
public final class SetBetterAudioQualityRequest {
    private SetBetterAudioQualityRequest() {}

    public enum AudioQualityMode {
        OFF((byte) 0),ON((byte) 1);
        private final byte code;
        AudioQualityMode(byte code) { this.code = code; }
        public byte getCode() { return code; }
        public static AudioQualityMode fromBoolean(boolean on) { return on ? ON : OFF; }
    }
}
