/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.impl;

/** Minimale Geräte-Beschreibung (Adresse + Name). */
public class GBDevice {
    private final String address;
    private final String name;

    public GBDevice(String address, String name) { this.address = address; this.name = name; }
    public String getAddress() { return address; }
    public String getName() { return name; }
}
