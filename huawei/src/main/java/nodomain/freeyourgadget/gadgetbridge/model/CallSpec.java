/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.model;

/** Ein Anruf, der am Band angezeigt wird. */
public class CallSpec {
    public static final int CALL_UNDEFINED = 0;
    public static final int CALL_ACCEPT = 1;
    public static final int CALL_INCOMING = 2;
    public static final int CALL_OUTGOING = 3;
    public static final int CALL_REJECT = 4;
    public static final int CALL_START = 5;
    public static final int CALL_END = 6;

    public int command = CALL_INCOMING;
    public String number;
    public String name;
    public String sourceAppId;
    public String channelId;
    public String category;
    public boolean voip = false;

    public int getCommand() { return command; }
    public String getNumber() { return number; }
    public String getName() { return name; }
    public String getSourceAppId() { return sourceAppId; }
    public String getChannelId() { return channelId; }
    public String getCategory() { return category; }
    public boolean isVoip() { return voip; }
}
