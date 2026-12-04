/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.entities;

/** Wecker-Daten (statt Datenbank-Eintrag). Reihenfolge der Konstruktor-Parameter wie bei Gadgetbridge. */
public class Alarm implements nodomain.freeyourgadget.gadgetbridge.model.Alarm {
    public final int position;
    public boolean enabled;
    public boolean smartWakeup;
    public Integer smartWakeupInterval;
    public boolean snooze;
    public int repetition;
    public int hour;
    public int minute;
    public boolean unused;
    public String title;
    public String description;

    public Alarm(long deviceId, long userId, int position, boolean enabled, boolean smartWakeup, Integer smartWakeupInterval,
                 boolean snooze, int repetition, int hour, int minute, boolean unused, String title, String description,
                 int soundCode, boolean backlight) {
        this.position = position; this.enabled = enabled; this.smartWakeup = smartWakeup;
        this.smartWakeupInterval = smartWakeupInterval; this.snooze = snooze; this.repetition = repetition;
        this.hour = hour; this.minute = minute; this.unused = unused; this.title = title; this.description = description;
    }

    @Override public int getPosition() { return position; }
    @Override public boolean getEnabled() { return enabled; }
    @Override public boolean getUnused() { return unused; }
    @Override public boolean getSmartWakeup() { return smartWakeup; }
    @Override public Integer getSmartWakeupInterval() { return smartWakeupInterval; }
    @Override public int getRepetition() { return repetition; }
    @Override public int getHour() { return hour; }
    @Override public int getMinute() { return minute; }
    @Override public String getTitle() { return title; }
}
