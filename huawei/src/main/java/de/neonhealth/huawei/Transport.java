/*  NeonHealth – eigener Code (kein Gadgetbridge-Code). Lizenz: AGPL-3.0 wie das Gesamtprojekt. */
package de.neonhealth.huawei;

import java.util.List;
import java.util.UUID;

/** Bluetooth-Transport, über den die Huawei-Anfragen ihre Daten schicken. */
public interface Transport {
    /** Ein Schritt einer Übertragung: Daten schreiben oder kurz warten. */
    final class Op {
        public final UUID characteristic;
        public final byte[] data;
        public final int sleepMs;

        private Op(UUID characteristic, byte[] data, int sleepMs) {
            this.characteristic = characteristic; this.data = data; this.sleepMs = sleepMs;
        }
        public static Op write(UUID characteristic, byte[] data) { return new Op(characteristic, data, 0); }
        public static Op sleep(int ms) { return new Op(null, null, ms); }
    }

    /** Führt die Schritte in Reihenfolge aus (asynchron, eine Übertragung nach der anderen). */
    void submit(String name, List<Op> ops);
}
