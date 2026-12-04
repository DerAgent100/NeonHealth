/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.impl;

import java.util.UUID;

/** Eine auf dem Band installierte App/Zifferblatt. */
public class GBDeviceApp {
    public enum Type { APP_GENERIC, WATCHFACE }

    private final UUID uuid;
    private final String name;
    private final String creator;
    private final String version;
    private final Type type;

    public GBDeviceApp(UUID uuid, String name, String creator, String version, Type type) {
        this.uuid = uuid; this.name = name; this.creator = creator; this.version = version; this.type = type;
    }

    public UUID getUUID() { return uuid; }
    public String getName() { return name; }
    public String getCreator() { return creator; }
    public String getVersion() { return version; }
    public Type getType() { return type; }
}
