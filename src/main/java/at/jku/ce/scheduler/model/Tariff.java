package at.jku.ce.scheduler.model;

/**
 * Stromtarif eines Tages.
 *
 * @param energyCt Energiepreis in ct/kWh (inkl. MwSt.)
 * @param gridCt   Netztarif in ct/kWh (inkl. MwSt.)
 * @param feedInCt Einspeisevergütung in ct/kWh
 */
public record Tariff(double energyCt, double gridCt, double feedInCt) {

    public Tariff {
        if (energyCt < 0 || gridCt < 0 || feedInCt < 0) {
            throw new IllegalArgumentException("Tarifwerte dürfen nicht negativ sein");
        }
    }

    /** Aus einer Zeile von tarif.csv: {Energie ct, Netz ct, Einspeisung €/kWh}. */
    public static Tariff fromCsv(double[] row) {
        return new Tariff(row[0], row[1], row[2] * 100);
    }
}
