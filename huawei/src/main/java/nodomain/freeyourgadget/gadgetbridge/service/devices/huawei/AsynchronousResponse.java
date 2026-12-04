/*  NeonHealth – eigener Code (kein Gadgetbridge-Code). Lizenz: AGPL-3.0 wie das Gesamtprojekt. */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei;

import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiPacket;

/**
 * Empfängt Pakete, die das Band von sich aus schickt (keine Antwort auf eine Anfrage),
 * z. B. Akku-Änderung, Puls, Synchronisations-Hinweise. Weitergabe an NeonHealth.
 */
public class AsynchronousResponse {
    private final HuaweiSupportProvider support;

    public AsynchronousResponse(HuaweiSupportProvider support) { this.support = support; }

    public void handleResponse(HuaweiPacket response) {
        support.onAsynchronousPacket(response);
    }
}
