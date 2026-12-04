/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.devices.huawei;

/** Fähigkeiten des verbundenen Geräts (aus den Geräte-Antworten befüllt). */
public class HuaweiState {
    public boolean heartRateZones = true;
    public boolean extendedHeartRateZones = false;
    public boolean track = false;

    public boolean supportsHeartRateZones() { return heartRateZones; }
    public boolean supportsExtendedHeartRateZones() { return extendedHeartRateZones; }
    public boolean supportsTrack() { return track; }
}
