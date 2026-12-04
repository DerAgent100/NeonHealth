/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.model;

import java.util.ArrayList;
import java.util.List;

/** Eine Handy-Benachrichtigung, die ans Band geschickt wird. */
public class NotificationSpec {
    public static class Action {
        public static final int TYPE_WEARABLE_REPLY = 1;
        public static final int TYPE_SYNTHETIC_DISMISS = 2;
        public int type;
        public String title;
        public long handle;
        public boolean isReply() { return type == TYPE_WEARABLE_REPLY; }
    }

    private final int id;
    public String title;
    public String body;
    public String sender;
    public String phoneNumber;
    public String sourceName;
    public String sourceAppId;
    public String channelId;
    public String category;
    public String picturePath;
    public long when = System.currentTimeMillis();
    public NotificationType type = NotificationType.UNKNOWN;
    public final List<Action> attachedActions = new ArrayList<>();

    public NotificationSpec(int id) { this.id = id; }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public String getSender() { return sender; }
    public String getPhoneNumber() { return phoneNumber; }
    public String getSourceName() { return sourceName; }
    public String getSourceAppId() { return sourceAppId; }
    public String getChannelId() { return channelId; }
    public String getCategory() { return category; }
    public String getPicturePath() { return picturePath; }
    public long getWhen() { return when; }
    public NotificationType getType() { return type; }
    public List<Action> getAttachedActions() { return attachedActions; }
}
