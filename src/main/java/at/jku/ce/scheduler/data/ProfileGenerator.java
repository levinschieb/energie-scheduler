package at.jku.ce.scheduler.data;

import at.jku.ce.scheduler.model.DayData;
import at.jku.ce.scheduler.model.HourlyProfile;

/**
 * Verteilt Tageswerte auf 24 Stundenwerte (fiktive, aber an echten Tageswerten verankerte Profile).
 * PV: Sinus-Kurve von 6 bis 20 Uhr mit Spitze zu Mittag.
 * Preis: Energiepreis × Stundenfaktor (Mittelwert 1) + konstanter Netztarif.
 * Grundlast: Tagesverbrauch gleichmäßig verteilt (Vereinfachung).
 */
public class ProfileGenerator {

    /** Günstig nachts und zu Mittag, teuer am Abend. Wird auf Mittelwert 1 normiert. */
    private static final double[] PRICE_FACTORS = {
            0.75, 0.70, 0.70, 0.70, 0.75, 0.85,   // 0-5
            1.00, 1.20, 1.25, 1.10, 0.95, 0.80,   // 6-11
            0.75, 0.75, 0.85, 1.00, 1.15, 1.35,   // 12-17
            1.45, 1.40, 1.30, 1.15, 0.95, 0.85};  // 18-23

    private static final int PV_START = 6;
    private static final int PV_END = 20;

    public static HourlyProfile generate(DayData day) {
        double[] price = new double[24];
        double[] pv = new double[24];
        double[] base = new double[24];

        double factorMean = 0;
        for (double f : PRICE_FACTORS) {
            factorMean += f / 24;
        }
        double pvWeightSum = 0;
        double[] pvWeight = new double[24];
        for (int h = PV_START; h < PV_END; h++) {
            pvWeight[h] = Math.sin(Math.PI * (h + 0.5 - PV_START) / (PV_END - PV_START));
            pvWeightSum += pvWeight[h];
        }

        for (int h = 0; h < 24; h++) {
            price[h] = day.energyPriceCt() * PRICE_FACTORS[h] / factorMean + day.gridFeeCt();
            pv[h] = day.pvWh() / 1000.0 * pvWeight[h] / pvWeightSum;
            base[h] = day.consumptionWh() / 1000.0 / 24;
        }
        return new HourlyProfile(price, pv, base, day.feedInEurPerKwh() * 100);
    }
}
