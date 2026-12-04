/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.btle;

public abstract class AbstractBTLEDeviceSupport {
    public static final String BASE_UUID = "0000%s-0000-1000-8000-00805f9b34fb";
}
