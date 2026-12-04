/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.model;

/** Ein Wecker am Band. */
public interface Alarm {
    int getPosition();
    boolean getEnabled();
    boolean getUnused();
    boolean getSmartWakeup();
    Integer getSmartWakeupInterval();
    int getRepetition();
    int getHour();
    int getMinute();
    String getTitle();
}
