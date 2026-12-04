/*  NeonHealth – Ersatzklasse (Shim). Klassisches Bluetooth (RFCOMM) wird vom Band 8 nicht genutzt.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.btbr;

public class TransactionBuilder {
    public TransactionBuilder write(byte[] data) { throw new UnsupportedOperationException("Bluetooth Classic wird nicht unterstützt"); }
    public TransactionBuilder sleep(int millis) { return this; }
    public void setChannel(int channel) {}
    public void queue() { throw new UnsupportedOperationException("Bluetooth Classic wird nicht unterstützt"); }
}
