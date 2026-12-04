/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.impl;

import java.util.ArrayList;
import java.util.List;

import nodomain.freeyourgadget.gadgetbridge.model.DeviceType;
import nodomain.freeyourgadget.gadgetbridge.model.GenericItem;

/** Minimale Geräte-Beschreibung (Adresse, Name, Firmware, Akku, Infos). */
public class GBDevice {
    private final String address;
    private final String name;
    private String model;
    private String firmwareVersion;
    private String firmwareVersion2;
    private int batteryLevel = -1;
    private final List<GenericItem> deviceInfos = new ArrayList<>();

    public GBDevice(String address, String name) { this.address = address; this.name = name; }
    public String getAddress() { return address; }
    public String getName() { return name; }
    public DeviceType getType() { return DeviceType.HUAWEIBAND8; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getFirmwareVersion() { return firmwareVersion; }
    public void setFirmwareVersion(String v) { this.firmwareVersion = v; }
    public String getFirmwareVersion2() { return firmwareVersion2; }
    public void setFirmwareVersion2(String v) { this.firmwareVersion2 = v; }
    public int getBatteryLevel() { return batteryLevel; }
    public void setBatteryLevel(int level, int index) { if (index == 0) batteryLevel = level; }
    public void setBatteryLevel(byte level, int index) { setBatteryLevel(level & 0xff, index); }
    public void addDeviceInfo(GenericItem item) { deviceInfos.add(item); }
    public List<GenericItem> getDeviceInfos() { return deviceInfos; }
}
