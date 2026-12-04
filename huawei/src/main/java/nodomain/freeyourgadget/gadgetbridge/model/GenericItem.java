/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.model;

/** Name/Wert-Paar (Geräteinfos). */
public class GenericItem {
    private final String name;
    private final String details;
    public GenericItem(String name, String details) { this.name = name; this.details = details; }
    public String getName() { return name; }
    public String getDetails() { return details; }
}
