/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei;

/** Nur die Datenstruktur, die das OTA-Paket nutzt (Firmware-Updates sind nicht Teil von NeonHealth). */
public final class HuaweiOTAManager {
    private HuaweiOTAManager() {}

    public static class UploadInfo {
        public int waitTimeout;
        public int restartTimeout;
        public int maxUnitSize;
        public long interval = 0;
        public boolean ack = false;
        public boolean offset = false;
    }
}
