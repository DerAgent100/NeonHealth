/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests;

/** Nur die Aufzählung (für Kopfhörer, von NeonHealth nicht genutzt). */
public final class SetANCModeRequest {
    private SetANCModeRequest() {}

    public enum ANCMode {
        NORMAL((byte) 0),COMFORT((byte) 1),ULTRA((byte) 2),DYNAMIC((byte) 3);
        private final byte code;
        ANCMode(byte code) { this.code = code; }
        public byte getCode() { return code; }
    }
}
