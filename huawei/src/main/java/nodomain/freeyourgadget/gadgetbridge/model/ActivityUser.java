/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur.
    Eigener Code, ersetzt die gleichnamige Gadgetbridge-Klasse mit dem
    minimalen Umfang, den der übernommene Huawei-Protokoll-Kern braucht.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.model;

/** Nutzerdaten für Berechnungen (Alter, Größe, Gewicht). Wird von NeonHealth befüllt. */
public class ActivityUser {
    public static int age = 30;
    public static int heightCm = 175;
    public static int weightKg = 75;
    public static int gender = 1; // 0 = weiblich, 1 = männlich

    public int getAge() { return age; }
    public int getHeightCm() { return heightCm; }
    public int getWeightKg() { return weightKg; }
    public int getGender() { return gender; }
}
