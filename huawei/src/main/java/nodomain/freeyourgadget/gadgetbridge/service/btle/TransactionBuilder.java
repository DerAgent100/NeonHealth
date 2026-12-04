/*  NeonHealth – Ersatzklasse (Shim) für den Gadgetbridge-BLE-TransactionBuilder.
    Sammelt Schreib- und Warteschritte und übergibt sie beim queue() an den NeonHealth-Transport.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.btle;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import de.neonhealth.huawei.Transport;

public class TransactionBuilder {
    private final String name;
    private final Transport transport;
    private final List<Transport.Op> ops = new ArrayList<>();

    public TransactionBuilder(String name, Transport transport) { this.name = name; this.transport = transport; }

    public TransactionBuilder write(UUID characteristic, byte[] data) { ops.add(Transport.Op.write(characteristic, data)); return this; }
    public TransactionBuilder sleep(int millis) { if (millis > 0) ops.add(Transport.Op.sleep(millis)); return this; }

    public void queue() {
        List<Transport.Op> copy = new ArrayList<>(ops);
        ops.clear();
        transport.submit(name, copy);
    }
}
